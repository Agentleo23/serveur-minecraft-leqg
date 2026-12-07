"""Mise à jour automatique (2.13.2) : scripts/build-maj.py publie dist/maj/ (jar nommé par son contenu + manifeste
derniere.json), et le manifeste publié correspond toujours au jar et au pack.

Lancer :  python3 -m unittest discover -s scripts/tests -v
"""
from __future__ import annotations

import hashlib
import importlib.util
import io
import json
import re
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
SCRIPTS = ROOT / "scripts"


def load(name: str, file: str):
    spec = importlib.util.spec_from_file_location(name, SCRIPTS / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


maj = load("build_maj", "build-maj.py")


def jar(version: str, nom: str = "LEQG", main: bool = True, extra: bytes = b"") -> bytes:
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("plugin.yml", f"name: {nom}\nversion: '{version}'\nmain: fr.leqg.LeqgPlugin\n")
        if main:
            z.writestr("fr/leqg/LeqgPlugin.class", b"\xca\xfe\xba\xbe" + extra)
    return buf.getvalue()


class Publication(unittest.TestCase):

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.d = Path(self._tmp.name)
        self.out = self.d / "dist" / "maj"
        self.props = self.d / "maj-publication.properties"
        self.props.write_text("# commentaire\nversion=2.13.3\nnotes=Une phrase, avec des accents : é à ç.\nauto=true\n",
                              encoding="utf-8")

    def tearDown(self):
        self._tmp.cleanup()

    def ecrire_jar(self, data: bytes) -> Path:
        p = self.d / "LEQG.jar"
        p.write_bytes(data)
        return p

    def test_manifeste_et_jar_nomme_par_son_contenu(self):
        data = jar("2.13.3")
        m = maj.publier(self.ecrire_jar(data), self.out, self.props, "2.13.3")
        h = hashlib.sha256(data).hexdigest()
        self.assertEqual(m["url"], f"LEQG-2.13.3-{h[:12]}.jar")
        self.assertEqual((self.out / m["url"]).read_bytes(), data)
        lu = json.loads((self.out / "derniere.json").read_text(encoding="utf-8"))
        self.assertEqual(lu, m)
        self.assertEqual(lu["sha256"], h)
        self.assertEqual(lu["taille"], len(data))
        self.assertIs(lu["auto"], True)
        self.assertEqual(lu["notes"], "Une phrase, avec des accents : é à ç.")
        self.assertRegex(lu["publie"], r"^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d[+-]\d\d:\d\d$")
        self.assertEqual(maj.verifier_dossier(self.out)["version"], "2.13.3")

    def test_les_anciens_jars_sont_retires(self):
        maj.publier(self.ecrire_jar(jar("2.13.3")), self.out, self.props, "2.13.3")
        (self.out / "LEQG-2.13.1-aaaaaaaaaaaa.jar").write_bytes(b"vieux")
        self.props.write_text("version=2.13.4\nnotes=Suite.\nauto=false\n", encoding="utf-8")
        m = maj.publier(self.ecrire_jar(jar("2.13.4")), self.out, self.props, "2.13.4")
        self.assertEqual(sorted(p.name for p in self.out.glob("*.jar")), [m["url"]])
        self.assertIs(m["auto"], False)

    def test_refus(self):
        bon = self.ecrire_jar(jar("2.13.3"))
        with self.assertRaisesRegex(maj.Erreur, "parle de la version 2.13.3"):
            maj.publier(bon, self.out, self.props, "2.13.4")
        with self.assertRaisesRegex(maj.Erreur, "version 2.13.2, pas la 2.13.3"):
            maj.publier(self.ecrire_jar(jar("2.13.2")), self.out, self.props, "2.13.3")
        with self.assertRaisesRegex(maj.Erreur, "pas LEQG"):
            maj.publier(self.ecrire_jar(jar("2.13.3", nom="Autre")), self.out, self.props, "2.13.3")
        with self.assertRaisesRegex(maj.Erreur, "incomplet"):
            maj.publier(self.ecrire_jar(jar("2.13.3", main=False)), self.out, self.props, "2.13.3")
        with self.assertRaisesRegex(maj.Erreur, "illisible"):
            maj.publier(self.ecrire_jar(b"pas un jar"), self.out, self.props, "2.13.3")
        self.props.write_text("version=2.13.3\nnotes=<red>non</red>\nauto=true\n", encoding="utf-8")
        with self.assertRaisesRegex(maj.Erreur, "notes"):
            maj.publier(bon, self.out, self.props, "2.13.3")
        self.props.write_text("version=2.13.3\nnotes=Ok.\nauto=oui\n", encoding="utf-8")
        with self.assertRaisesRegex(maj.Erreur, "auto"):
            maj.publier(bon, self.out, self.props, "2.13.3")
        self.assertFalse((self.out / "derniere.json").exists(), "rien de publié")

    def test_verification_d_un_dossier_abime(self):
        data = jar("2.13.3")
        m = maj.publier(self.ecrire_jar(data), self.out, self.props, "2.13.3")
        j = self.out / m["url"]
        j.write_bytes(jar("2.13.3", extra=b"!"))   # autre contenu sous le même nom
        with self.assertRaisesRegex(maj.Erreur, "taille|SHA-256"):
            maj.verifier_dossier(self.out)
        j.write_bytes(data)
        (self.out / "LEQG-2.13.2-bbbbbbbbbbbb.jar").write_bytes(b"x")
        with self.assertRaisesRegex(maj.Erreur, "un seul jar"):
            maj.verifier_dossier(self.out)
        (self.out / "LEQG-2.13.2-bbbbbbbbbbbb.jar").unlink()
        (self.out / "derniere.json").write_text("{pas du json", encoding="utf-8")
        with self.assertRaisesRegex(maj.Erreur, "illisible"):
            maj.verifier_dossier(self.out)
        # le pack doit contenir le même jar
        maj.publier(self.ecrire_jar(data), self.out, self.props, "2.13.3")
        pack = self.d / "pack.zip"
        with zipfile.ZipFile(pack, "w") as z:
            z.writestr("plugins/LEQG.jar", jar("2.13.2"))
        with self.assertRaisesRegex(maj.Erreur, "n'est pas le jar"):
            maj.verifier_dossier(self.out, pack)
        with zipfile.ZipFile(pack, "w") as z:
            z.writestr("plugins/LEQG.jar", data)
        maj.verifier_dossier(self.out, pack)


class DepotPublie(unittest.TestCase):
    """Ce qui est (ou sera) publié dans le dépôt."""

    def test_adresse_du_manifeste_partout_la_meme(self):
        java = (ROOT / "plugin/src/main/java/fr/leqg/core/maj/ReglagesMaj.java").read_text(encoding="utf-8")
        url = re.search(r'URL_DEFAUT =\s*"([^"]+)"', java).group(1)
        self.assertTrue(url.startswith("https://raw.githubusercontent.com/Agentleo23/serveur-minecraft-leqg/"))
        self.assertTrue(url.endswith("/dist/maj/derniere.json"))
        cfg = (ROOT / "plugin/src/main/resources/config.yml").read_text(encoding="utf-8")
        self.assertIn(f'  url: "{url}"', cfg)

    def test_notes_de_la_version_du_pom(self):
        pom = (ROOT / "plugin/pom.xml").read_text(encoding="utf-8")
        version = re.search(r"<version>([^<]+)</version>", pom).group(1)
        props = maj.lire_props(ROOT / "plugin/maj-publication.properties")
        self.assertEqual(props.get("version"), version,
                         "plugin/maj-publication.properties doit parler de la version du pom (notes, auto)")

    @unittest.skipUnless((ROOT / "dist/maj/derniere.json").exists(), "dist/maj/ pas encore publié")
    def test_dist_maj_correspond_au_jar_et_au_pack(self):
        m = maj.verifier_dossier(ROOT / "dist/maj", ROOT / "dist/leqg-server-pack.zip")
        with zipfile.ZipFile(ROOT / "dist/leqg-server-pack.zip") as z:
            txt = z.read("leqg-pack.txt").decode("utf-8")
        self.assertIn(f"Plugin LEQG : version {m['version']} ", txt)


if __name__ == "__main__":
    unittest.main()
