"""tools/dev/jar-autre-version.py : la « nouvelle version » de banc a ses notes de mise à jour (patchnotes.yml)."""
from __future__ import annotations

import importlib.util
import re
import tempfile
import unittest
import zipfile
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("jar_autre_version", REPO / "tools" / "dev" / "jar-autre-version.py")
jav = importlib.util.module_from_spec(spec)
spec.loader.exec_module(jav)

NOTES = REPO / "plugin" / "src" / "main" / "resources" / "patchnotes.yml"


def entrees(text):
    return re.findall(r'(?m)^  - version: "([^"]*)"', text)


class JarAutreVersionTest(unittest.TestCase):
    def test_copie_la_plus_recente_en_tete(self):
        text = NOTES.read_text(encoding="utf-8")
        avant = entrees(text)
        apres = jav.ajouter_notes(text, "9.9.9")
        self.assertEqual(entrees(apres), ["9.9.9"] + avant)
        # même contenu que la plus récente, sous le nouveau numéro
        bloc = lambda t, v: t.split('  - version: "' + v + '"', 1)[1].split("\n  - version: ", 1)[0].strip()
        self.assertEqual(bloc(apres, "9.9.9"), bloc(text, avant[0]))
        self.assertTrue(apres.startswith(text.split('  - version: "', 1)[0]))  # en-tête gardé

    def test_rien_si_deja_la(self):
        text = NOTES.read_text(encoding="utf-8")
        self.assertEqual(jav.ajouter_notes(text, entrees(text)[1]), text)
        self.assertEqual(jav.ajouter_notes("", "9.9.9"), "")

    def test_jar_entier(self):
        with tempfile.TemporaryDirectory() as d:
            src, dst = Path(d) / "a.jar", Path(d) / "b.jar"
            with zipfile.ZipFile(src, "w") as z:
                z.writestr("plugin.yml", "name: LEQG\nversion: '2.13.2'\nmain: x\n")
                z.writestr("patchnotes.yml", NOTES.read_text(encoding="utf-8"))
            import sys
            argv = sys.argv
            sys.argv = ["jar-autre-version.py", str(src), str(dst), "2.13.3"]
            try:
                import contextlib, io
                with contextlib.redirect_stdout(io.StringIO()):
                    jav.main()
            finally:
                sys.argv = argv
            with zipfile.ZipFile(dst) as z:
                self.assertIn("version: '2.13.3'", z.read("plugin.yml").decode())
                self.assertEqual(entrees(z.read("patchnotes.yml").decode())[0], "2.13.3")


if __name__ == "__main__":
    unittest.main()
