#!/usr/bin/env python3
"""Construit le pack de ressources LEQG (dist/ressources/leqg-ressources-<SHA-1>.zip) depuis client/ressources/.

Le zip est reproductible : mêmes sources → même zip, octet pour octet, donc même SHA-1 (entrées triées, date fixe
1980-01-01, droits fixes, aucun champ supplémentaire, fichiers stockés sans compression pour ne dépendre d'aucune
version de zlib). Avant d'écrire quoi que ce soit, les sources sont vérifiées : JSON valides, modèles et textures
référencés présents, format du pack accepté par Minecraft 26.3, repli de l'éclat d'écho sur le modèle vanilla.

Le nom du zip publié contient les 12 premiers caractères de son SHA-1 (dist/ressources/leqg-ressources-746bfa95780a.zip) :
une adresse GitHub vers ce fichier désigne toujours le même contenu, donc l'empreinte annoncée par le serveur reste
juste, même quand un pack plus récent est publié à côté. Les anciens zips restent dans dist/ressources/ pour les
serveurs qui les annoncent encore (config.yml modifié par l'admin).

Usage :
  python3 scripts/build-ressources.py                          # construit dist/ressources/leqg-ressources-<SHA-1>.zip
  python3 scripts/build-ressources.py --sortie AUTRE.zip       # ailleurs
  python3 scripts/build-ressources.py --verifier               # vérifie seulement les sources (code 1 si erreur)
  python3 scripts/build-ressources.py --comparer ZIP           # ce zip est-il celui des sources ?

À la fin, affiche le fichier, sa taille, son SHA-1 et l'adresse à mettre dans config.yml (pack-de-ressources :
url et sha1, avec les valeurs par défaut du plugin dans ResourcePackSettings.java) ; si l'empreinte annoncée ne
correspond pas au fichier téléchargé, le jeu refuse le pack.
Aucune dépendance hors de Python 3.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import struct
import sys
import tempfile
import zipfile
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
SOURCE = RACINE / "client" / "ressources"
DOSSIER_PUBLIE = RACINE / "dist" / "ressources"
ADRESSE_PUBLIE = "https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/ressources/"

# Format des packs de ressources de Minecraft 26.3, lu dans le jeu lui-même (version.json du client :
# "pack_version": {"resource_major": 97, "resource_minor": 1}). Depuis 1.21.9, pack.mcmeta donne "min_format" et
# "max_format" (un entier = toute la version majeure) ; "supported_formats" est refusé au-delà du format 64.
FORMAT_26_3 = (97, 1)
DERNIER_FORMAT_ANCIEN = 64
DATE_ZIP = (1980, 1, 1, 0, 0, 0)
DROITS_ZIP = 0o100644 << 16

# Ce que le pack modifie dans Minecraft : seulement l'éclat d'écho, qui doit garder son apparence vanilla
# (repli) pour tout objet qui n'est pas un talkie-walkie LEQG.
DEFINITION_ECLAT = "assets/minecraft/items/echo_shard.json"
MODELE_VANILLA_ECLAT = "minecraft:item/echo_shard"
CAS_TALKIE = {"leqg:talkie": "leqg:item/talkie_walkie", "leqg:talkie_allume": "leqg:item/talkie_walkie_allume"}
# 2.5.3 : la radio de la meute (Loup-Garou) est un colorant rouge, qui doit lui aussi garder son apparence vanilla
DEFINITION_MEUTE = "assets/minecraft/items/red_dye.json"
MODELE_VANILLA_MEUTE = "minecraft:item/red_dye"
CAS_MEUTE = {"leqg:talkie_meute": "leqg:item/talkie_walkie_meute",
             "leqg:talkie_meute_allume": "leqg:item/talkie_walkie_meute_allume"}

FACES = {"north", "south", "east", "west", "up", "down"}
CONTEXTES = {"thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand", "firstperson_lefthand",
             "head", "gui", "ground", "fixed", "on_shelf"}
TYPES_MODELES_OBJET = {"minecraft:model", "minecraft:select", "minecraft:condition", "minecraft:range_dispatch",
                       "minecraft:composite", "minecraft:special", "minecraft:empty",
                       "minecraft:bundle/selected_item"}


# ─────────────────────────────────────────────── Lecture des sources ───────────────────────────────────────────────


def fichiers_du_pack(source: Path) -> list[str]:
    """Chemins (style POSIX, triés) de tout ce qui part dans le zip : pack.mcmeta, pack.png et assets/."""
    noms = []
    for f in source.rglob("*"):
        if f.is_file():
            noms.append(f.relative_to(source).as_posix())
    return sorted(noms)


def taille_png(donnees: bytes) -> tuple[int, int] | None:
    """(largeur, hauteur) d'un PNG, ou None si ce n'en est pas un."""
    if len(donnees) < 24 or donnees[:8] != b"\x89PNG\r\n\x1a\n" or donnees[12:16] != b"IHDR":
        return None
    return struct.unpack(">II", donnees[16:24])


def identifiant(ref: str) -> tuple[str, str]:
    """« leqg:item/x » → ("leqg", "item/x") ; sans espace de noms → minecraft."""
    if ":" in ref:
        ns, chemin = ref.split(":", 1)
        return ns, chemin
    return "minecraft", ref


def lire_format(valeur, haut: bool):
    """min_format / max_format : entier (toute la version majeure) ou [majeur] ou [majeur, mineur]."""
    if isinstance(valeur, bool):
        return None
    if isinstance(valeur, int):
        return (valeur, 2 ** 31 - 1 if haut else 0)
    if isinstance(valeur, list) and 1 <= len(valeur) <= 2 and all(type(v) is int and v >= 0 for v in valeur):
        return (valeur[0], valeur[1]) if len(valeur) == 2 else (valeur[0], 2 ** 31 - 1 if haut else 0)
    return None


# ─────────────────────────────────────────────── Vérifications ───────────────────────────────────────────────


def verifier_mcmeta(contenu: dict, erreurs: list[str]) -> None:
    pack = contenu.get("pack") if isinstance(contenu, dict) else None
    if not isinstance(pack, dict):
        erreurs.append("pack.mcmeta : objet « pack » manquant")
        return
    if not pack.get("description"):
        erreurs.append("pack.mcmeta : « description » manquante")
    if "min_format" not in pack or "max_format" not in pack:
        erreurs.append("pack.mcmeta : « min_format » et « max_format » obligatoires (format 26.3 : 97)")
        return
    bas, haut = lire_format(pack["min_format"], False), lire_format(pack["max_format"], True)
    if bas is None or haut is None:
        erreurs.append("pack.mcmeta : « min_format »/« max_format » : entier ou [majeur, mineur] attendu")
        return
    if bas > haut:
        erreurs.append("pack.mcmeta : « min_format » plus grand que « max_format »")
    if not bas <= FORMAT_26_3 <= haut:
        erreurs.append(f"pack.mcmeta : le format de Minecraft 26.3 ({FORMAT_26_3[0]}.{FORMAT_26_3[1]}) n'est pas "
                       f"dans [{bas[0]}.{bas[1]}, {haut[0]}.{haut[1]}]")
    if bas[0] > DERNIER_FORMAT_ANCIEN and "supported_formats" in pack:
        erreurs.append("pack.mcmeta : « supported_formats » est refusé par Minecraft avec un format au-delà de 64")
    if "pack_format" in pack and not (type(pack["pack_format"]) is int and bas[0] <= pack["pack_format"] <= haut[0]):
        erreurs.append("pack.mcmeta : « pack_format » doit être compris entre min_format et max_format")


def modeles_references(noeud, chemin: str, erreurs: list[str], refs: list[str]) -> None:
    """Parcourt un modèle d'objet (assets/*/items/*.json) et note les modèles de blocs/objets utilisés."""
    if not isinstance(noeud, dict):
        erreurs.append(f"{chemin} : objet JSON attendu")
        return
    genre = noeud.get("type", "")
    genre = genre if ":" in genre else f"minecraft:{genre}"
    if genre not in TYPES_MODELES_OBJET:
        erreurs.append(f"{chemin} : type de modèle inconnu « {noeud.get('type')} »")
        return
    if genre == "minecraft:model":
        if not isinstance(noeud.get("model"), str):
            erreurs.append(f"{chemin} : « model » manquant")
        else:
            refs.append(noeud["model"])
    elif genre == "minecraft:special":
        if isinstance(noeud.get("base"), str):
            refs.append(noeud["base"])
    elif genre == "minecraft:select":
        if not isinstance(noeud.get("property"), str):
            erreurs.append(f"{chemin} : select sans « property »")
        cas = noeud.get("cases")
        if not isinstance(cas, list) or not cas:
            erreurs.append(f"{chemin} : select sans « cases »")
            cas = []
        for i, c in enumerate(cas):
            quand = c.get("when") if isinstance(c, dict) else None
            valeurs = quand if isinstance(quand, list) else [quand]
            if not valeurs or any(v is None for v in valeurs):
                erreurs.append(f"{chemin}.cases[{i}] : « when » manquant")
            if noeud.get("property") in ("custom_model_data", "minecraft:custom_model_data"):
                if not all(isinstance(v, str) for v in valeurs):
                    erreurs.append(f"{chemin}.cases[{i}] : custom_model_data compare des textes (« strings »)")
            modeles_references(c.get("model") if isinstance(c, dict) else None, f"{chemin}.cases[{i}].model",
                               erreurs, refs)
        if "fallback" in noeud:
            modeles_references(noeud["fallback"], f"{chemin}.fallback", erreurs, refs)
    elif genre == "minecraft:condition":
        for cle in ("on_true", "on_false"):
            modeles_references(noeud.get(cle), f"{chemin}.{cle}", erreurs, refs)
    elif genre == "minecraft:range_dispatch":
        for i, e in enumerate(noeud.get("entries", [])):
            modeles_references(e.get("model") if isinstance(e, dict) else None, f"{chemin}.entries[{i}].model",
                               erreurs, refs)
        if "fallback" in noeud:
            modeles_references(noeud["fallback"], f"{chemin}.fallback", erreurs, refs)
    elif genre == "minecraft:composite":
        for i, m in enumerate(noeud.get("models", [])):
            modeles_references(m, f"{chemin}.models[{i}]", erreurs, refs)


def nombres(valeur, n: int) -> bool:
    return (isinstance(valeur, list) and len(valeur) == n
            and all(isinstance(v, (int, float)) and not isinstance(v, bool) for v in valeur))


def verifier_modele(nom: str, m: dict, presents: set[str], erreurs: list[str]) -> None:
    """Un modèle de bloc/objet (assets/*/models/**.json) : textures, éléments, affichages."""
    if not isinstance(m, dict):
        erreurs.append(f"{nom} : objet JSON attendu")
        return
    if "parent" in m:
        ns, chemin = identifiant(m["parent"])
        if ns != "minecraft" and f"assets/{ns}/models/{chemin}.json" not in presents:
            erreurs.append(f"{nom} : modèle parent introuvable « {m['parent']} »")
    textures = m.get("textures", {})
    for cle, ref in textures.items():
        if not isinstance(ref, str):
            erreurs.append(f"{nom} : texture « {cle} » invalide")
        elif not ref.startswith("#"):
            ns, chemin = identifiant(ref)
            if ns != "minecraft" and f"assets/{ns}/textures/{chemin}.png" not in presents:
                erreurs.append(f"{nom} : texture introuvable « {ref} » ({cle})")
    for cle in m.get("display", {}):
        t = m["display"][cle]
        if cle not in CONTEXTES:
            erreurs.append(f"{nom} : affichage inconnu « {cle} »")
            continue
        for champ in ("rotation", "translation", "scale"):
            if champ in t and not nombres(t[champ], 3):
                erreurs.append(f"{nom} : display.{cle}.{champ} : trois nombres attendus")
        if nombres(t.get("translation"), 3) and any(abs(v) > 80 for v in t["translation"]):
            erreurs.append(f"{nom} : display.{cle}.translation au-delà de ±80 (le jeu la coupe)")
        if nombres(t.get("scale"), 3) and any(abs(v) > 4 for v in t["scale"]):
            erreurs.append(f"{nom} : display.{cle}.scale au-delà de 4 (le jeu la coupe)")
    if "gui_light" in m and m["gui_light"] not in ("front", "side"):
        erreurs.append(f"{nom} : gui_light doit valoir « front » ou « side »")
    for i, e in enumerate(m.get("elements", [])):
        ou = f"{nom} : élément {i} ({e.get('name', 'sans nom')})" if isinstance(e, dict) else f"{nom} : élément {i}"
        if not isinstance(e, dict) or not nombres(e.get("from"), 3) or not nombres(e.get("to"), 3):
            erreurs.append(f"{ou} : « from » et « to » (trois nombres) obligatoires")
            continue
        if any(not -16 <= v <= 32 for v in e["from"] + e["to"]):
            erreurs.append(f"{ou} : coordonnées hors de [-16, 32] (le jeu refuse le modèle)")
        if any(a > b for a, b in zip(e["from"], e["to"])):
            erreurs.append(f"{ou} : « from » plus grand que « to »")
        if "light_emission" in e and not (type(e["light_emission"]) is int and 0 <= e["light_emission"] <= 15):
            erreurs.append(f"{ou} : light_emission doit être un entier de 0 à 15")
        if "rotation" in e:
            r = e["rotation"]
            if not isinstance(r, dict) or not nombres(r.get("origin"), 3):
                erreurs.append(f"{ou} : rotation sans « origin »")
            elif "axis" in r or "angle" in r:
                if r.get("axis") not in ("x", "y", "z") or not isinstance(r.get("angle"), (int, float)):
                    erreurs.append(f"{ou} : rotation : « axis » (x, y ou z) et « angle » attendus")
            elif not any(k in r for k in ("x", "y", "z")):
                erreurs.append(f"{ou} : rotation : « axis »/« angle » ou « x »/« y »/« z » attendus")
        faces = e.get("faces")
        if not isinstance(faces, dict) or not faces:
            erreurs.append(f"{ou} : au moins une face attendue")
            continue
        for face, f in faces.items():
            if face not in FACES:
                erreurs.append(f"{ou} : face inconnue « {face} »")
                continue
            tex = f.get("texture", "") if isinstance(f, dict) else ""
            if not tex.startswith("#") or tex[1:] not in textures:
                erreurs.append(f"{ou} : face {face} : texture « {tex} » non définie dans « textures »")
            if "uv" in f and (not nombres(f["uv"], 4) or any(not 0 <= v <= 16 for v in f["uv"])):
                erreurs.append(f"{ou} : face {face} : uv = quatre nombres entre 0 et 16")
            if f.get("rotation", 0) not in (0, 90, 180, 270):
                erreurs.append(f"{ou} : face {face} : rotation 0, 90, 180 ou 270")


def verifier_sources(source: Path = SOURCE) -> list[str]:
    """Liste des erreurs des sources du pack (vide = tout va bien)."""
    erreurs: list[str] = []
    if not source.is_dir():
        return [f"dossier introuvable : {source}"]
    noms = fichiers_du_pack(source)
    presents = set(noms)
    for n in noms:
        if n not in ("pack.mcmeta", "pack.png") and not n.startswith("assets/"):
            erreurs.append(f"{n} : fichier inattendu (le pack ne contient que pack.mcmeta, pack.png et assets/)")
    if "pack.mcmeta" not in presents:
        erreurs.append("pack.mcmeta manquant")
    if "pack.png" not in presents:
        erreurs.append("pack.png manquant")
    for definition in (DEFINITION_ECLAT, DEFINITION_MEUTE):
        if definition not in presents:
            erreurs.append(f"{definition} manquant")
    contenus: dict[str, object] = {}
    for n in noms:
        donnees = (source / n).read_bytes()
        if n.endswith((".json", ".mcmeta")):
            try:
                contenus[n] = json.loads(donnees.decode("utf-8"))
            except (UnicodeDecodeError, json.JSONDecodeError) as e:
                erreurs.append(f"{n} : JSON invalide ({e})")
        elif n.endswith(".png"):
            taille = taille_png(donnees)
            if taille is None:
                erreurs.append(f"{n} : ce n'est pas une image PNG")
            elif n == "pack.png" and taille != (64, 64):
                erreurs.append(f"pack.png : 64×64 attendu (trouvé {taille[0]}×{taille[1]})")
        elif n.startswith("assets/"):
            erreurs.append(f"{n} : type de fichier inattendu dans assets/")
    if "pack.mcmeta" in contenus:
        verifier_mcmeta(contenus["pack.mcmeta"], erreurs)
    for n, c in contenus.items():
        parties = n.split("/")
        if len(parties) >= 4 and parties[0] == "assets" and parties[2] == "items":
            refs: list[str] = []
            modeles_references(c.get("model") if isinstance(c, dict) else None, f"{n}:model", erreurs, refs)
            for ref in refs:
                ns, chemin = identifiant(ref)
                if ns != "minecraft" and f"assets/{ns}/models/{chemin}.json" not in presents:
                    erreurs.append(f"{n} : modèle introuvable « {ref} »")
        elif len(parties) >= 4 and parties[0] == "assets" and parties[2] == "models":
            verifier_modele(n, c, presents, erreurs)
    eclat = contenus.get(DEFINITION_ECLAT)
    if isinstance(eclat, dict):
        verifier_eclat(eclat, erreurs)
    meute = contenus.get(DEFINITION_MEUTE)
    if isinstance(meute, dict):
        verifier_eclat(meute, erreurs, DEFINITION_MEUTE, CAS_MEUTE, MODELE_VANILLA_MEUTE)
    return erreurs


def verifier_eclat(definition: dict, erreurs: list[str], DEFINITION_ECLAT: str = DEFINITION_ECLAT,
                   CAS_TALKIE: dict = CAS_TALKIE, MODELE_VANILLA_ECLAT: str = MODELE_VANILLA_ECLAT) -> None:
    """L'éclat d'écho (ou le colorant rouge de la meute) : le talkie-walkie pour nos deux textes custom_model_data,
    le modèle vanilla sinon."""
    m = definition.get("model")
    if not isinstance(m, dict) or m.get("type") not in ("select", "minecraft:select") \
            or m.get("property") not in ("custom_model_data", "minecraft:custom_model_data"):
        erreurs.append(f"{DEFINITION_ECLAT} : « select » sur « minecraft:custom_model_data » attendu")
        return
    if m.get("index", 0) != 0:
        erreurs.append(f"{DEFINITION_ECLAT} : le plugin écrit le premier texte (index 0)")
    trouves = {}
    for c in m.get("cases", []):
        quand = c.get("when") if isinstance(c, dict) else None
        for v in quand if isinstance(quand, list) else [quand]:
            modele = c.get("model", {})
            trouves[v] = modele.get("model") if isinstance(modele, dict) else None
    if trouves != CAS_TALKIE:
        erreurs.append(f"{DEFINITION_ECLAT} : cas attendus {CAS_TALKIE}, trouvés {trouves}")
    repli = m.get("fallback")
    if repli not in ({"type": "minecraft:model", "model": MODELE_VANILLA_ECLAT},
                     {"type": "model", "model": MODELE_VANILLA_ECLAT}):
        erreurs.append(f"{DEFINITION_ECLAT} : le repli doit être le modèle vanilla « {MODELE_VANILLA_ECLAT} » "
                       f"(sans tint ni transformation), trouvé {repli}")


# ─────────────────────────────────────────────── Construction ───────────────────────────────────────────────


def contenu_zip(source: Path = SOURCE) -> bytes:
    """Le zip du pack, en mémoire, toujours identique pour les mêmes sources."""
    tampon = io.BytesIO()
    with zipfile.ZipFile(tampon, "w", compression=zipfile.ZIP_STORED) as z:
        for nom in fichiers_du_pack(source):
            info = zipfile.ZipInfo(nom, date_time=DATE_ZIP)
            info.compress_type = zipfile.ZIP_STORED
            info.create_system = 3
            info.external_attr = DROITS_ZIP
            z.writestr(info, (source / nom).read_bytes())
    return tampon.getvalue()


def nom_publie(sha1: str) -> str:
    """Nom du zip publié : les 12 premiers caractères du SHA-1 suffisent à le distinguer de tous les autres."""
    return f"leqg-ressources-{sha1[:12]}.zip"


def chemin_publie(donnees: bytes) -> Path:
    return DOSSIER_PUBLIE / nom_publie(hashlib.sha1(donnees).hexdigest())


def ecrire(donnees: bytes, sortie: Path) -> None:
    sortie.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=sortie.parent, delete=False, suffix=".tmp") as f:
        f.write(donnees)
        temporaire = Path(f.name)
    temporaire.replace(sortie)


def octets(n: int) -> str:
    return f"{n:,}".replace(",", " ") + " octets"


def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(description="Construit le pack de ressources LEQG (zip reproductible).")
    p.add_argument("--source", type=Path, default=SOURCE, help="dossier des sources (défaut : client/ressources)")
    p.add_argument("--sortie", type=Path, help="zip à écrire (défaut : dist/ressources/leqg-ressources-<SHA-1>.zip)")
    p.add_argument("--verifier", action="store_true", help="vérifie les sources sans rien écrire")
    p.add_argument("--comparer", type=Path, metavar="ZIP", help="compare ce zip à celui des sources (code 1 si différent)")
    a = p.parse_args(argv)

    erreurs = verifier_sources(a.source)
    for e in erreurs:
        print(f"✘ {e}", file=sys.stderr)
    if erreurs:
        print(f"Sources du pack invalides ({len(erreurs)} erreur{'s' if len(erreurs) > 1 else ''}) : rien n'est écrit.",
              file=sys.stderr)
        return 1
    donnees = contenu_zip(a.source)
    sha1 = hashlib.sha1(donnees).hexdigest()
    if a.verifier:
        print(f"✔ sources valides ({len(fichiers_du_pack(a.source))} fichiers) ; zip attendu : {octets(len(donnees))}, "
              f"SHA-1 {sha1}")
        return 0
    if a.comparer:
        if not a.comparer.is_file():
            print(f"✘ {a.comparer} : introuvable", file=sys.stderr)
            return 1
        publie = a.comparer.read_bytes()
        if publie == donnees:
            print(f"✔ {a.comparer} est à jour (SHA-1 {sha1})")
            return 0
        print(f"✘ {a.comparer} n'est pas à jour : SHA-1 {hashlib.sha1(publie).hexdigest()}, attendu {sha1}. "
              f"Relancer : python3 scripts/build-ressources.py", file=sys.stderr)
        return 1
    sortie = a.sortie or chemin_publie(donnees)
    ecrire(donnees, sortie)
    print(f"Pack de ressources : {sortie}")
    print(f"  {len(fichiers_du_pack(a.source))} fichiers, {octets(len(donnees))}")
    print(f"  SHA-1 : {sha1}")
    if a.sortie is None:
        print(f"  config.yml (pack-de-ressources) : url \"{ADRESSE_PUBLIE}{nom_publie(sha1)}\", sha1 \"{sha1}\"")
    return 0


if __name__ == "__main__":
    sys.exit(main())
