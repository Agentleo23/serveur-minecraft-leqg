"""Tests hors ligne du pack de ressources LEQG (le talkie-walkie en 3D) : client/ressources/ et
scripts/build-ressources.py.

Lancer :  python3 -m unittest discover -s scripts/tests -v

Vérifie : zip reproductible (deux constructions → même SHA-1, entrées triées, date et droits fixes), tous les JSON
valides, tous les modèles et textures référencés présents, format du pack accepté par Minecraft 26.3, repli de
l'éclat d'écho et du colorant rouge (radio de la meute, 2.5.3) sur leur modèle vanilla, texture de la meute bien
rouge, zip publié (dist/ressources/leqg-ressources-<SHA-1>.zip) à jour et annoncé par le
plugin (config.yml et ResourcePackSettings.java : même adresse, même SHA-1), chaque zip publié nommé d'après son
propre SHA-1, textures et modèles à jour par rapport à tools/ressources/dessiner_talkie.py (si Pillow est installé).

Avec la variable LEQG_CLIENT_JAR (chemin du jar du client 26.3, par exemple
<client>/mc/versions/fabric-26.3-0.20.1/fabric-26.3-0.20.1.jar), compare aussi au jeu lui-même : format des packs
de ressources (version.json) et définitions vanilla de l'éclat d'écho et du colorant rouge.
"""
from __future__ import annotations

import contextlib
import hashlib
import importlib.util
import io
import json
import os
import re
import shutil
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
SOURCE = ROOT / "client" / "ressources"
PUBLIES = ROOT / "dist" / "ressources"
CONFIG_PLUGIN = ROOT / "plugin" / "src" / "main" / "resources" / "config.yml"
REGLAGES_JAVA = ROOT / "plugin" / "src" / "main" / "java" / "fr" / "leqg" / "core" / "ResourcePackSettings.java"


def load(name: str, file: Path):
    spec = importlib.util.spec_from_file_location(name, file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


build = load("build_ressources", ROOT / "scripts" / "build-ressources.py")

try:
    import PIL  # noqa: F401
    dessin = load("dessiner_talkie", ROOT / "tools" / "ressources" / "dessiner_talkie.py")
except ImportError:  # Pillow absent : le test du dessin est sauté
    dessin = None


def lire_json(chemin: Path):
    return json.loads(chemin.read_text(encoding="utf-8"))


def lancer(*args: str) -> int:
    """scripts/build-ressources.py avec ces arguments, sans rien afficher ; renvoie le code de sortie."""
    with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
        return build.main(list(args))


class SourcesDuPack(unittest.TestCase):

    def test_aucune_erreur(self):
        self.assertEqual(build.verifier_sources(SOURCE), [])

    def test_tous_les_json_valides(self):
        fichiers = sorted(SOURCE.rglob("*.json")) + [SOURCE / "pack.mcmeta"]
        self.assertGreaterEqual(len(fichiers), 4)
        for f in fichiers:
            with self.subTest(fichier=f.relative_to(SOURCE).as_posix()):
                self.assertIsInstance(lire_json(f), dict)

    def test_seulement_le_contenu_du_pack(self):
        for nom in build.fichiers_du_pack(SOURCE):
            with self.subTest(fichier=nom):
                self.assertTrue(nom in ("pack.mcmeta", "pack.png") or nom.startswith("assets/"))
                self.assertFalse(any(partie.startswith(".") for partie in nom.split("/")))

    def test_modeles_et_textures_references_presents(self):
        """Vérification indépendante de celle du script : chaque modèle et chaque texture cités existent."""
        definition = lire_json(SOURCE / "assets/minecraft/items/echo_shard.json")["model"]
        modeles = [c["model"]["model"] for c in definition["cases"]]
        self.assertEqual(len(modeles), 2)
        for ref in modeles:
            ns, chemin = ref.split(":", 1)
            fichier = SOURCE / "assets" / ns / "models" / f"{chemin}.json"
            with self.subTest(modele=ref):
                self.assertTrue(fichier.is_file(), fichier)
                modele = lire_json(fichier)
                textures = modele["textures"]
                for t in textures.values():
                    tns, tchemin = t.split(":", 1)
                    self.assertTrue((SOURCE / "assets" / tns / "textures" / f"{tchemin}.png").is_file(), t)
                for e in modele["elements"]:
                    for face in e["faces"].values():
                        self.assertIn(face["texture"].lstrip("#"), textures)
                        self.assertTrue(all(0 <= v <= 16 for v in face["uv"]))

    def test_format_26_3(self):
        """Minecraft 26.3 : packs de ressources au format 97.1 ; min_format/max_format, sans supported_formats."""
        self.assertEqual(build.FORMAT_26_3, (97, 1))
        pack = lire_json(SOURCE / "pack.mcmeta")["pack"]
        bas = build.lire_format(pack["min_format"], haut=False)
        haut = build.lire_format(pack["max_format"], haut=True)
        self.assertTrue(bas <= (97, 1) <= haut, (bas, haut))
        self.assertNotIn("supported_formats", pack)
        self.assertEqual(pack["description"], "LEQG — le talkie-walkie du QG")

    def test_repli_sur_l_eclat_d_echo_vanilla(self):
        definition = lire_json(SOURCE / "assets/minecraft/items/echo_shard.json")
        m = definition["model"]
        self.assertEqual(m["type"], "minecraft:select")
        self.assertEqual(m["property"], "minecraft:custom_model_data")
        self.assertEqual(m.get("index", 0), 0)
        self.assertEqual(m["fallback"], {"type": "minecraft:model", "model": "minecraft:item/echo_shard"})
        self.assertEqual({c["when"]: c["model"]["model"] for c in m["cases"]},
                         {"leqg:talkie": "leqg:item/talkie_walkie",
                          "leqg:talkie_allume": "leqg:item/talkie_walkie_allume"})
        # Rien d'autre que l'éclat d'écho et le colorant rouge (radio de la meute, 2.5.3) n'est modifié dans Minecraft
        self.assertEqual(sorted(p.relative_to(SOURCE).as_posix()
                                for p in (SOURCE / "assets" / "minecraft").rglob("*") if p.is_file()),
                         ["assets/minecraft/items/echo_shard.json", "assets/minecraft/items/red_dye.json"])

    def test_radio_de_la_meute_repli_sur_le_colorant_rouge_vanilla(self):
        m = lire_json(SOURCE / "assets/minecraft/items/red_dye.json")["model"]
        self.assertEqual(m["type"], "minecraft:select")
        self.assertEqual(m["property"], "minecraft:custom_model_data")
        self.assertEqual(m.get("index", 0), 0)
        self.assertEqual(m["fallback"], {"type": "minecraft:model", "model": "minecraft:item/red_dye"})
        self.assertEqual({c["when"]: c["model"]["model"] for c in m["cases"]},
                         {"leqg:talkie_meute": "leqg:item/talkie_walkie_meute",
                          "leqg:talkie_meute_allume": "leqg:item/talkie_walkie_meute_allume"})
        # même modèle 3D que le talkie, seule la texture change (boîtier rouge)
        for suffixe in ("", "_allume"):
            normal = lire_json(SOURCE / f"assets/leqg/models/item/talkie_walkie{suffixe}.json")
            rouge = lire_json(SOURCE / f"assets/leqg/models/item/talkie_walkie_meute{suffixe}.json")
            self.assertEqual(normal["elements"], rouge["elements"])
            self.assertEqual(rouge["textures"]["talkie"], f"leqg:item/talkie_walkie_meute{suffixe}")
        # le texte custom_model_data écrit par le plugin est celui du pack
        java = (ROOT / "plugin/src/main/java/fr/leqg/social/voice/RadioItems.java").read_text(encoding="utf-8")
        self.assertIn('MODEL_MEUTE_OFF = "leqg:talkie_meute"', java)
        self.assertIn('MODEL_MEUTE_ON = "leqg:talkie_meute_allume"', java)

    @unittest.skipIf(dessin is None, "Pillow absent")
    def test_radio_de_la_meute_est_rouge(self):
        from PIL import Image
        for suffixe in ("", "_allume"):
            with Image.open(SOURCE / f"assets/leqg/textures/item/talkie_walkie_meute{suffixe}.png") as im:
                r, g, b, _ = im.convert("RGBA").getpixel((63, 63))   # coin du plastique du boîtier
            self.assertTrue(r > 120 and g < 60 and b < 60, (r, g, b))
            with Image.open(SOURCE / f"assets/leqg/textures/item/talkie_walkie{suffixe}.png") as im:
                r2, g2, b2, _ = im.convert("RGBA").getpixel((63, 63))
            self.assertTrue(abs(r2 - g2) < 30, "le talkie du village reste gris")

    def test_modele_allume_lumineux(self):
        eteint = lire_json(SOURCE / "assets/leqg/models/item/talkie_walkie.json")
        allume = lire_json(SOURCE / "assets/leqg/models/item/talkie_walkie_allume.json")
        self.assertEqual(len(eteint["elements"]), len(allume["elements"]))
        self.assertFalse(any("light_emission" in e for e in eteint["elements"]))
        lumineux = {e["name"] for e in allume["elements"] if e.get("light_emission")}
        self.assertEqual(lumineux, {"ecran", "voyant"})
        self.assertEqual(eteint["display"], allume["display"])
        self.assertEqual(set(eteint["display"]), build.CONTEXTES)


class ConstructionDuZip(unittest.TestCase):

    def test_deux_constructions_identiques(self):
        with tempfile.TemporaryDirectory() as d:
            a, b = Path(d) / "a.zip", Path(d) / "b.zip"
            for sortie in (a, b):
                self.assertEqual(lancer("--sortie", str(sortie)), 0)
            self.assertEqual(hashlib.sha1(a.read_bytes()).hexdigest(), hashlib.sha1(b.read_bytes()).hexdigest())
            self.assertEqual(a.read_bytes(), b.read_bytes())

    def test_meme_zip_depuis_une_copie(self):
        """Le zip ne dépend que du contenu des fichiers (pas des dates ni des droits sur le disque)."""
        with tempfile.TemporaryDirectory() as d:
            copie = Path(d) / "ressources"
            shutil.copytree(SOURCE, copie)
            for f in copie.rglob("*"):
                if f.is_file():
                    os.utime(f, (1_000_000_000, 1_000_000_000))
                    f.chmod(0o600)
            self.assertEqual(build.contenu_zip(copie), build.contenu_zip(SOURCE))

    def test_entrees_triees_date_et_droits_fixes(self):
        with tempfile.TemporaryDirectory() as d:
            sortie = Path(d) / "pack.zip"
            self.assertEqual(lancer("--sortie", str(sortie)), 0)
            with zipfile.ZipFile(sortie) as z:
                infos = z.infolist()
                self.assertEqual([i.filename for i in infos], sorted(i.filename for i in infos))
                self.assertEqual({i.filename for i in infos}, set(build.fichiers_du_pack(SOURCE)))
                for i in infos:
                    with self.subTest(entree=i.filename):
                        self.assertEqual(i.date_time, (1980, 1, 1, 0, 0, 0))
                        self.assertEqual(i.compress_type, zipfile.ZIP_STORED)
                        self.assertEqual(i.external_attr, 0o100644 << 16)
                        self.assertEqual(i.extra, b"")
                        self.assertEqual(z.read(i), (SOURCE / i.filename).read_bytes())
                self.assertIn("pack.mcmeta", z.namelist())   # à la racine du zip, pas dans un sous-dossier

    def test_zip_publie_a_jour(self):
        attendu = build.chemin_publie(build.contenu_zip(SOURCE))
        self.assertTrue(attendu.is_file(), f"{attendu.relative_to(ROOT)} absent : relancer python3 "
                        "scripts/build-ressources.py et commiter le zip")
        self.assertEqual(lancer("--comparer", str(attendu)), 0)

    def test_chaque_zip_publie_porte_son_empreinte(self):
        """Une adresse vers dist/ressources/ ne désigne qu'un seul contenu (les anciens zips restent valables)."""
        zips = sorted(PUBLIES.glob("*.zip"))
        self.assertGreaterEqual(len(zips), 1)
        for z in zips:
            with self.subTest(zip=z.name):
                self.assertEqual(z.name, build.nom_publie(hashlib.sha1(z.read_bytes()).hexdigest()))
        self.assertEqual(sorted(p.name for p in PUBLIES.iterdir()), [z.name for z in zips], "seulement des zips")

    def test_le_plugin_annonce_le_zip_publie(self):
        """config.yml (pack-de-ressources) et les valeurs de secours du code : l'adresse et le SHA-1 du zip publié."""
        donnees = build.contenu_zip(SOURCE)
        sha1 = hashlib.sha1(donnees).hexdigest()
        adresse = build.ADRESSE_PUBLIE + build.nom_publie(sha1)
        self.assertEqual(adresse, "https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/ressources/"
                         f"leqg-ressources-{sha1[:12]}.zip")
        config = CONFIG_PLUGIN.read_text(encoding="utf-8")
        section = config[config.index("\npack-de-ressources:\n"):]
        section = section[:re.search(r"\n\S", section[1:]).start() + 1]   # jusqu'à la clé suivante de premier niveau
        self.assertIn(f'\n  url: "{adresse}"\n', section)
        self.assertIn(f'\n  sha1: "{sha1}"\n', section)
        self.assertIn("\n  actif: true\n", section)
        self.assertIn("\n  obligatoire: false\n", section)
        java = REGLAGES_JAVA.read_text(encoding="utf-8")
        self.assertIn(f'DEFAULT_SHA1 = "{sha1}";', java)
        self.assertIn('"https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/ressources/"', java)
        self.assertEqual((PUBLIES / build.nom_publie(sha1)).read_bytes(), donnees)

    def test_sources_invalides_refusees(self):
        """Le script refuse un pack cassé et n'écrit rien."""
        cas = {
            "texture manquante": lambda d: (d / "assets/leqg/textures/item/talkie_walkie.png").unlink(),
            "JSON invalide": lambda d: (d / "assets/leqg/models/item/talkie_walkie.json").write_text("{", "utf-8"),
            "mauvais format": lambda d: (d / "pack.mcmeta").write_text(
                json.dumps({"pack": {"description": "x", "min_format": 64, "max_format": 64}}), "utf-8"),
            "repli modifié": lambda d: (d / "assets/minecraft/items/echo_shard.json").write_text(
                json.dumps({"model": {"type": "minecraft:model", "model": "leqg:item/talkie_walkie"}}), "utf-8"),
            "fichier en trop": lambda d: (d / "notes.txt").write_text("x", "utf-8"),
        }
        for nom, casser in cas.items():
            with self.subTest(cas=nom), tempfile.TemporaryDirectory() as d:
                copie = Path(d) / "ressources"
                shutil.copytree(SOURCE, copie)
                casser(copie)
                self.assertNotEqual(build.verifier_sources(copie), [])
                sortie = Path(d) / "pack.zip"
                self.assertEqual(lancer("--source", str(copie), "--sortie", str(sortie)), 1)
                self.assertFalse(sortie.exists())


@unittest.skipIf(dessin is None, "Pillow (PIL) n'est pas installé")
class DessinAJour(unittest.TestCase):

    def test_fichiers_generes_a_jour(self):
        self.assertEqual(dessin.differences(SOURCE), [],
                         "relancer python3 tools/ressources/dessiner_talkie.py puis scripts/build-ressources.py")

    def test_dessin_deterministe(self):
        self.assertEqual(dessin.produire(), dessin.produire())

    def test_textures_opaques_et_de_bonne_taille(self):
        from PIL import Image
        for nom in ("talkie_walkie.png", "talkie_walkie_allume.png"):
            with self.subTest(texture=nom), Image.open(SOURCE / "assets/leqg/textures/item" / nom) as image:
                self.assertEqual(image.size, (64, 64))
                self.assertEqual(image.convert("RGBA").getextrema()[3], (255, 255))   # aucun pixel transparent
        with Image.open(SOURCE / "pack.png") as icone:
            self.assertEqual(icone.size, (64, 64))


@unittest.skipUnless(os.environ.get("LEQG_CLIENT_JAR"), "LEQG_CLIENT_JAR non défini (jar du client 26.3)")
class CompareAuVraiClient(unittest.TestCase):

    def setUp(self):
        self.jar = zipfile.ZipFile(os.environ["LEQG_CLIENT_JAR"])

    def tearDown(self):
        self.jar.close()

    def test_format_du_jeu(self):
        version = json.loads(self.jar.read("version.json"))
        self.assertEqual(version["id"], "26.3")
        pv = version["pack_version"]
        self.assertEqual((pv["resource_major"], pv["resource_minor"]), build.FORMAT_26_3)

    def test_eclat_vanilla_identique_au_repli(self):
        vanilla = json.loads(self.jar.read("assets/minecraft/items/echo_shard.json"))
        notre = lire_json(SOURCE / "assets/minecraft/items/echo_shard.json")
        self.assertEqual(vanilla["model"], notre["model"]["fallback"])
        self.assertIn("assets/minecraft/models/item/echo_shard.json", self.jar.namelist())

    def test_colorant_rouge_vanilla_identique_au_repli(self):
        vanilla = json.loads(self.jar.read("assets/minecraft/items/red_dye.json"))
        notre = lire_json(SOURCE / "assets/minecraft/items/red_dye.json")
        self.assertEqual(vanilla["model"], notre["model"]["fallback"])
        self.assertIn("assets/minecraft/models/item/red_dye.json", self.jar.namelist())


if __name__ == "__main__":
    unittest.main()
