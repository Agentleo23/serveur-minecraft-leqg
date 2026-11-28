"""Tests hors ligne du pack serveur : ligne « Pack construit le … » de leqg-pack.txt (scripts/build-pack.sh) et
comparaison de deux packs sans elle (scripts/compare-packs.py, utilisé par la CI et « Publier les packs »).

Lancer :  python3 -m unittest discover -s scripts/tests -v

build-pack.sh tourne pour de vrai sur une COPIE minimale du dépôt (dépôt git jetable dans un dossier temporaire,
faux jar) : le vrai dist/ n'est jamais touché.
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import re
import shutil
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
SCRIPTS = ROOT / "scripts"
BUILD_LINE = re.compile(r"^Pack construit le \d\d/\d\d/\d{4} à \d\d:\d\d \((heure de Zurich|UTC)\)"
                        r"( depuis le commit [0-9a-f]{4,40}(, avec des modifications non commitées \(hors dist/\))?"
                        r"|, hors d'un dépôt git \(commit inconnu\))$")
OUTILS = all(shutil.which(c) for c in ("bash", "git"))


def load(name: str, file: str):
    spec = importlib.util.spec_from_file_location(name, SCRIPTS / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


compare = load("compare_packs", "compare-packs.py")


def pack_txt(lines: list[str]) -> str:
    return "\n".join(lines) + "\n"


def make_zip(path: Path, leqg_pack: str, extra: bytes = b"jar") -> Path:
    with zipfile.ZipFile(path, "w") as z:
        z.writestr("leqg-pack.txt", leqg_pack)
        z.writestr("plugins/LEQG.jar", extra)
    return path


BASE = [
    "LEQG — server pack « La Brume »",
    "Généré par scripts/build-pack.sh : décrit ce que le pack a installé dans /data.",
    "Plugin LEQG : version 1.0.0 (plugins/LEQG.jar)",
]
SHAS = ["", "SHA-256                                                           fichier",
        "a" * 64 + "  plugins/LEQG.jar"]


class ComparaisonDesPacks(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self._tmp.name)

    def tearDown(self):
        self._tmp.cleanup()

    def run_compare(self, *args):
        out = io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(io.StringIO()):
            code = compare.main(list(args))
        return code, out.getvalue()

    def test_seule_la_date_de_construction_differe(self):
        a = make_zip(self.dir / "a.zip", pack_txt(BASE + ["Pack construit le 28/11/2026 à 14:05 (heure de Zurich)"
                                                          " depuis le commit 8e1ba8d"] + SHAS))
        b = make_zip(self.dir / "b.zip", pack_txt(BASE + ["Pack construit le 01/12/2026 à 09:30 (heure de Zurich)"
                                                          " depuis le commit 1234abc"] + SHAS))
        self.assertEqual(self.run_compare(str(a), str(b)), (0, ""))
        # un pack d'avant cette ligne (30462ac) a le même contenu qu'un pack neuf des mêmes fichiers
        old = make_zip(self.dir / "old.zip", pack_txt(BASE + SHAS))
        self.assertEqual(self.run_compare(str(old), str(b))[0], 0)

    def test_un_fichier_change(self):
        a = make_zip(self.dir / "a.zip", pack_txt(BASE + SHAS))
        b = make_zip(self.dir / "b.zip", pack_txt(BASE + SHAS[:-1] + ["b" * 64 + "  plugins/LEQG.jar"]))
        code, out = self.run_compare(str(a), str(b))
        self.assertEqual(code, 1)
        self.assertIn("-" + "a" * 64, out)
        self.assertIn("+" + "b" * 64, out)
        self.assertEqual(self.run_compare("--quiet", str(a), str(b)), (1, ""))

    def test_pack_illisible(self):
        bad = self.dir / "bad.zip"
        bad.write_bytes(b"pas un zip")
        a = make_zip(self.dir / "a.zip", pack_txt(BASE + SHAS))
        self.assertEqual(self.run_compare(str(a), str(bad))[0], 2)
        self.assertEqual(self.run_compare(str(a))[0], 2)


@unittest.skipUnless(OUTILS, "bash et git sont nécessaires")
class LigneDeConstruction(unittest.TestCase):
    """build-pack.sh sur une copie minimale du dépôt (dépôt git jetable, faux jar)."""

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name) / "depot"
        (self.root / "scripts" / "lib").mkdir(parents=True)
        shutil.copy2(SCRIPTS / "build-pack.sh", self.root / "scripts" / "build-pack.sh")
        shutil.copy2(SCRIPTS / "lib" / "common.sh", self.root / "scripts" / "lib" / "common.sh")
        pack = self.root / "server" / "pack"
        (pack / "plugins" / "voicechat").mkdir(parents=True)
        (pack / "plugins" / "voicechat" / "voicechat-server.properties").write_text("port=24454\n")
        (pack / "server-icon.png").write_bytes(b"\x89PNG faux")
        (pack / "leqg-restauration.sh").write_text("#!/bin/bash\n")
        (self.root / "plugin" / "target").mkdir(parents=True)
        (self.root / "plugin" / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0"><version>1.0.0</version></project>\n')
        self.jar = b"PK faux jar"
        (self.root / "plugin" / "target" / "LEQG-1.0.0.jar").write_bytes(self.jar)
        (self.root / ".gitignore").write_text("plugin/target/\n")
        (self.root / "dist").mkdir()

    def tearDown(self):
        self._tmp.cleanup()

    def git(self, *args):
        subprocess.run(["git", "-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                        "-c", "commit.gpgsign=false", *args], cwd=self.root, check=True, capture_output=True)

    def commit_all(self):
        self.git("init", "-q")
        self.git("add", "-A")
        self.git("commit", "-q", "-m", "essai")
        return subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=self.root, check=True,
                              capture_output=True, text=True).stdout.strip()

    def build(self, name="p.zip") -> list[str]:
        out = Path(self._tmp.name) / name
        r = subprocess.run(["bash", str(self.root / "scripts" / "build-pack.sh"), "--skip-build", "--output", str(out)],
                           capture_output=True, text=True, timeout=120)
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        with zipfile.ZipFile(out) as z:
            self.assertEqual(z.read("plugins/LEQG.jar"), self.jar, "rien n'est ajouté au jar")
            return z.read("leqg-pack.txt").decode("utf-8").splitlines()

    def test_commit_et_date_dans_leqg_pack(self):
        sha = self.commit_all()
        lines = self.build()
        self.assertEqual(lines[2], "Plugin LEQG : version 1.0.0 (plugins/LEQG.jar)")
        self.assertRegex(lines[3], BUILD_LINE)
        self.assertTrue(lines[3].endswith(f" depuis le commit {sha}"), lines[3])

    def test_modifications_non_commitees_signalees(self):
        sha = self.commit_all()
        (self.root / "server" / "pack" / "nouveau.txt").write_text("pas encore commité\n")
        line = self.build()[3]
        self.assertRegex(line, BUILD_LINE)
        self.assertTrue(line.endswith(f"depuis le commit {sha}, avec des modifications non commitées (hors dist/)"), line)

    def test_dist_et_caches_python_ne_comptent_pas(self):
        sha = self.commit_all()
        (self.root / "dist" / "leqg-server-pack.zip").write_bytes(b"ancien pack")       # dist/ : jamais compté
        (self.root / "scripts" / "__pycache__").mkdir()
        (self.root / "scripts" / "__pycache__" / "x.cpython-312.pyc").write_bytes(b"cache")
        line = self.build()[3]
        self.assertTrue(line.endswith(f" depuis le commit {sha}"), line)

    def test_hors_d_un_depot_git(self):
        line = self.build()[3]
        self.assertTrue(line.endswith(", hors d'un dépôt git (commit inconnu)"), line)

    def test_deux_constructions_ont_le_meme_contenu(self):
        self.commit_all()
        self.build("a.zip")
        self.build("b.zip")
        a, b = Path(self._tmp.name) / "a.zip", Path(self._tmp.name) / "b.zip"
        self.assertEqual(compare.main(["--quiet", str(a), str(b)]), 0)


if __name__ == "__main__":
    unittest.main()
