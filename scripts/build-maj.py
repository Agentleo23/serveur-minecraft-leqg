#!/usr/bin/env python3
"""Mise à jour automatique de LEQG (2.13.2) : publie le jar et son manifeste dans dist/maj/.

Appelé par scripts/build-pack.sh après le pack serveur (même jar que plugins/LEQG.jar du pack) :

    build-maj.py <LEQG.jar> <dossier dist/maj> <plugin/maj-publication.properties> <version du pom>

- vérifie que le jar est bien LEQG de cette version (plugin.yml : name, version, classe principale présente) ;
- le copie sous un nom tiré de son contenu, LEQG-<version>-<12 premiers caractères du SHA-256>.jar (le cache de
  raw.githubusercontent.com ne sert donc jamais un vieux fichier sous ce nom), et retire les anciens jars du dossier
  (le dépôt ne grossit pas d'un jar par version : l'historique git les garde) ;
- écrit derniere.json : {version, sha256, taille, url (relative), publie, notes, auto}, lu par chaque serveur LEQG
  (fr.leqg.core.maj).

plugin/maj-publication.properties dit, pour CETTE version : « notes » (une phrase en français) et « auto » (true :
s'installe toute seule ; false : demande une étape à la main, les admins sont seulement prévenus). Sa ligne
« version » doit être celle du pom : on ne publie jamais les notes de la version d'avant par oubli.

    build-maj.py --verifier <dossier dist/maj> [pack.zip]

vérifie un dossier publié : derniere.json lisible, jar présent, taille, SHA-256 et version qui correspondent, un seul
jar ; avec pack.zip, son plugins/LEQG.jar est le même jar. Code de sortie 0 = bon, 1 = problème (dit lequel).
"""
from __future__ import annotations

import hashlib
import json
import re
import sys
import zipfile
from datetime import datetime, timezone
from pathlib import Path

MANIFESTE = "derniere.json"
NOM_JAR = re.compile(r"^LEQG-(\d+(?:\.\d+){1,3}(?:-[A-Za-z0-9.]+)?)-([0-9a-f]{12})\.jar$")
VERSION = re.compile(r"^\d{1,4}(\.\d{1,4}){1,3}(-[A-Za-z0-9.]{1,20})?$")


class Erreur(Exception):
    pass


def sha256(b: bytes) -> str:
    return hashlib.sha256(b).hexdigest()


def champ(yml: str, cle: str) -> str | None:
    m = re.search(r"(?m)^" + cle + r":\s*['\"]?([^'\"\r\n#]+?)['\"]?\s*(#.*)?$", yml)
    return m.group(1).strip() if m else None


def infos_jar(data: bytes) -> tuple[str | None, str | None, bool]:
    """(name, version, classe principale présente) du plugin.yml ; chaque fichier relu (sommes de contrôle)."""
    import io
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            if z.testzip() is not None:
                raise Erreur("jar abîmé")
            yml = z.read("plugin.yml").decode("utf-8")
            main = champ(yml, "main")
            noms = set(z.namelist())
            return champ(yml, "name"), champ(yml, "version"), bool(main) and main.replace(".", "/") + ".class" in noms
    except (zipfile.BadZipFile, KeyError, UnicodeDecodeError) as e:
        raise Erreur(f"jar illisible ({e.__class__.__name__})")


def verifier_jar(data: bytes, version: str) -> None:
    nom, v, main = infos_jar(data)
    if nom != "LEQG":
        raise Erreur(f"ce jar n'est pas LEQG (name: {nom})")
    if v != version:
        raise Erreur(f"le jar est la version {v}, pas la {version}")
    if not main:
        raise Erreur("jar incomplet : classe principale absente")


def lire_props(path: Path) -> dict[str, str]:
    if not path.is_file():
        raise Erreur(f"{path} introuvable : il dit les notes de la version et si elle s'installe toute seule")
    out = {}
    for ligne in path.read_text(encoding="utf-8").splitlines():
        ligne = ligne.strip()
        if not ligne or ligne.startswith("#"):
            continue
        if "=" not in ligne:
            raise Erreur(f"{path.name} : ligne sans « = » : {ligne}")
        k, v = ligne.split("=", 1)
        out[k.strip()] = v.strip()
    return out


def publier(jar: Path, dossier: Path, props_path: Path, version_pom: str) -> dict:
    props = lire_props(props_path)
    if props.get("version") != version_pom:
        raise Erreur(f"{props_path.name} parle de la version {props.get('version')} mais le plugin est la {version_pom} :"
                     " mets à jour version, notes et auto pour cette version")
    auto = props.get("auto", "").lower()
    if auto not in ("true", "false"):
        raise Erreur(f"{props_path.name} : auto doit valoir true ou false")
    notes = props.get("notes", "")
    if not notes or len(notes) > 300 or "<" in notes or ">" in notes:
        raise Erreur(f"{props_path.name} : notes = une phrase en français, sans < ni >, 300 caractères au plus")
    if not VERSION.match(version_pom):
        raise Erreur(f"version invalide : {version_pom}")
    data = jar.read_bytes()
    verifier_jar(data, version_pom)
    h = sha256(data)
    nom = f"LEQG-{version_pom}-{h[:12]}.jar"
    dossier.mkdir(parents=True, exist_ok=True)
    for vieux in dossier.glob("LEQG-*.jar"):
        if vieux.name != nom:
            vieux.unlink()
    cible = dossier / nom
    if not cible.exists() or cible.read_bytes() != data:
        tmp = dossier / (nom + ".tmp")
        tmp.write_bytes(data)
        tmp.replace(cible)
    try:
        from zoneinfo import ZoneInfo
        maintenant = datetime.now(ZoneInfo("Europe/Paris"))
    except Exception:  # pas de base des fuseaux horaires
        maintenant = datetime.now(timezone.utc)
    m = {
        "version": version_pom,
        "sha256": h,
        "taille": len(data),
        "url": nom,
        "publie": maintenant.replace(microsecond=0).isoformat(),
        "notes": notes,
        "auto": auto == "true",
    }
    tmp = dossier / (MANIFESTE + ".tmp")
    tmp.write_text(json.dumps(m, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    tmp.replace(dossier / MANIFESTE)
    verifier_dossier(dossier)
    return m


def verifier_dossier(dossier: Path, pack: Path | None = None) -> dict:
    f = dossier / MANIFESTE
    if not f.is_file():
        raise Erreur(f"{f} absent")
    try:
        m = json.loads(f.read_text(encoding="utf-8"))
    except (ValueError, UnicodeDecodeError) as e:
        raise Erreur(f"{MANIFESTE} illisible ({e.__class__.__name__})")
    for k, t in (("version", str), ("sha256", str), ("taille", int), ("url", str), ("publie", str), ("notes", str),
                 ("auto", bool)):
        if not isinstance(m.get(k), t) or isinstance(m.get(k), bool) != (t is bool):
            raise Erreur(f"{MANIFESTE} : « {k} » manquant ou du mauvais type")
    if not VERSION.match(m["version"]):
        raise Erreur(f"{MANIFESTE} : version invalide")
    jars = sorted(p.name for p in dossier.glob("LEQG-*.jar"))
    if jars != [m["url"]]:
        raise Erreur(f"dist/maj/ doit contenir un seul jar, celui du manifeste ({m['url']}) ; trouvé : {jars}")
    nm = NOM_JAR.match(m["url"])
    if not nm or nm.group(1) != m["version"] or nm.group(2) != m["sha256"][:12]:
        raise Erreur(f"nom du jar {m['url']} sans rapport avec la version ou l'empreinte du manifeste")
    data = (dossier / m["url"]).read_bytes()
    if len(data) != m["taille"]:
        raise Erreur(f"taille du jar {len(data)} ≠ {m['taille']} annoncée")
    if sha256(data) != m["sha256"]:
        raise Erreur("SHA-256 du jar différent de celui du manifeste")
    verifier_jar(data, m["version"])
    if pack is not None:
        with zipfile.ZipFile(pack) as z:
            if sha256(z.read("plugins/LEQG.jar")) != m["sha256"]:
                raise Erreur(f"plugins/LEQG.jar de {pack.name} n'est pas le jar de dist/maj/ : reconstruis les deux"
                             " (scripts/build-pack.sh)")
    return m


def main(argv: list[str]) -> int:
    try:
        if argv[:1] == ["--verifier"] and len(argv) in (2, 3):
            m = verifier_dossier(Path(argv[1]), Path(argv[2]) if len(argv) == 3 else None)
            print(f"✔ dist/maj : LEQG {m['version']} ({m['url']}, auto: {str(m['auto']).lower()})")
            return 0
        if len(argv) != 4:
            print(__doc__, file=sys.stderr)
            return 2
        m = publier(Path(argv[0]), Path(argv[1]), Path(argv[2]), argv[3])
        print(f"✔ Mise à jour automatique : {Path(argv[1]).name}/{MANIFESTE} → LEQG {m['version']} ({m['url']},"
              f" auto: {str(m['auto']).lower()})")
        return 0
    except Erreur as e:
        print(f"ERREUR (mise à jour automatique) : {e}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
