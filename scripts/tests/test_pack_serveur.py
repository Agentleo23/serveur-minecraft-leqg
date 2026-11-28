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

    def test_lien_node_modules_d_un_worktree_ne_compte_pas(self):
        """Le lien symbolique tools/dev/bot/node_modules que docs/dev/TESTING.md fait créer dans un worktree est
        couvert par le vrai .gitignore du dépôt : le pack n'est pas dit « avec des modifications non commitées »."""
        shutil.copy2(ROOT / ".gitignore", self.root / ".gitignore")
        sha = self.commit_all()
        bot = self.root / "tools" / "dev" / "bot"
        bot.mkdir(parents=True)
        (bot / "node_modules").symlink_to(self._tmp.name, target_is_directory=True)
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


def run_block(workflow: Path, step: str) -> str:
    """Le script « run: | » d'une étape d'un workflow GitHub Actions, tel que le runner l'exécute."""
    text = workflow.read_text(encoding="utf-8")
    block = text.split("- name: " + step, 1)[1].split("run: |", 1)[1].split("\n      - name:", 1)[0]
    return "\n".join(l[10:] if l.startswith("          ") else l.strip() for l in block.splitlines())


@unittest.skipUnless(OUTILS and shutil.which("unzip"), "bash, git et unzip sont nécessaires")
class PublicationDesPacks(unittest.TestCase):
    """L'étape « Enregistrer dist/ » de « Publier les packs », dans un dépôt git jetable (dépôt distant local)."""
    STEP = "Enregistrer dist/ sur la branche par défaut (seulement si ça a changé)"

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        base = Path(self._tmp.name)
        self.remote = base / "distant.git"
        self.repo = base / "depot"
        subprocess.run(["git", "init", "-q", "--bare", str(self.remote)], check=True)
        (self.repo / "scripts").mkdir(parents=True)
        shutil.copy2(SCRIPTS / "compare-packs.py", self.repo / "scripts" / "compare-packs.py")
        (self.repo / "dist").mkdir()
        self.published = make_zip(self.repo / "dist" / "leqg-server-pack.zip", pack_txt(
            BASE + ["Pack construit le 28/11/2026 à 14:05 (heure de Zurich) depuis le commit 8e1ba8d"] + SHAS)).read_bytes()
        (self.repo / "dist" / "LEQG-client.mrpack").write_bytes(b"mrpack")
        self.git("init", "-q", "-b", "main")
        self.git("add", "-A")
        self.git("commit", "-q", "-m", "départ")
        self.git("remote", "add", "origin", str(self.remote))
        self.git("push", "-q", "origin", "HEAD:main")
        self.script = base / "etape.sh"
        self.script.write_text("set -e\n" + run_block(ROOT / ".github" / "workflows" / "publish-packs.yml", self.STEP))
        self.runner = base / "runner"
        self.runner.mkdir()

    def tearDown(self):
        self._tmp.cleanup()

    def git(self, *args, out=False):
        r = subprocess.run(["git", "-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                            "-c", "commit.gpgsign=false", *args], cwd=self.repo, check=True, capture_output=True, text=True)
        return r.stdout.strip() if out else None

    def run_step(self):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(self.runner), "RUNNER_TEMP": str(self.runner),
               "GITHUB_STEP_SUMMARY": str(self.runner / "resume.md"), "GITHUB_REF_NAME": "main", "LANG": "C.UTF-8"}
        return subprocess.run(["bash", str(self.script)], cwd=self.repo, env=env, capture_output=True, text=True,
                              timeout=60)

    def test_meme_contenu_le_pack_publie_est_garde(self):
        head = self.git("rev-parse", "HEAD", out=True)
        make_zip(self.repo / "dist" / "leqg-server-pack.zip", pack_txt(
            BASE + ["Pack construit le 01/12/2026 à 09:30 (heure de Zurich) depuis le commit 1234abc"] + SHAS))
        r = self.run_step()
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertIn("Rien de nouveau", r.stdout)
        self.assertEqual((self.repo / "dist" / "leqg-server-pack.zip").read_bytes(), self.published)
        self.assertEqual(self.git("rev-parse", "HEAD", out=True), head)   # aucun commit

    def test_contenu_change_le_pack_est_publie(self):
        make_zip(self.repo / "dist" / "leqg-server-pack.zip", pack_txt(
            BASE + ["Pack construit le 01/12/2026 à 09:30 (heure de Zurich) depuis le commit 1234abc"]
            + SHAS[:-1] + ["b" * 64 + "  plugins/LEQG.jar"]))
        r = self.run_step()
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertEqual(self.git("log", "-1", "--format=%s", out=True), "Publication des packs (plugin 1.0.0)")
        self.assertEqual(self.git("rev-parse", "HEAD", out=True),
                         subprocess.run(["git", "rev-parse", "main"], cwd=self.remote, capture_output=True, text=True,
                                        check=True).stdout.strip())   # poussé sur la branche
        self.assertIn("Pack construit le 01/12/2026", (self.runner / "resume.md").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
