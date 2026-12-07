"""Tests hors ligne du pack serveur : ligne « Pack construit le … » de leqg-pack.txt (scripts/build-pack.sh) et
comparaison de deux packs sans elle (scripts/compare-packs.py, utilisé par la CI et « Publier les packs »).

Lancer :  python3 -m unittest discover -s scripts/tests -v

build-pack.sh tourne pour de vrai sur une COPIE minimale du dépôt (dépôt git jetable dans un dossier temporaire,
faux jar) : le vrai dist/ n'est jamais touché.
"""
from __future__ import annotations

import contextlib
import hashlib
import importlib.util
import io
import re
import shutil
import subprocess
import tempfile
import unittest
import warnings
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


def faux_leqg(version: str, nom: str = "LEQG", main: bool = True) -> bytes:
    """Un petit jar qui ressemble à LEQG (plugin.yml, classe principale), reproductible."""
    import io
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr(zipfile.ZipInfo("plugin.yml", (2026, 1, 1, 0, 0, 0)),
                   f"name: {nom}\nversion: '{version}'\nmain: fr.leqg.LeqgPlugin\n")
        if main:
            z.writestr(zipfile.ZipInfo("fr/leqg/LeqgPlugin.class", (2026, 1, 1, 0, 0, 0)), b"\xca\xfe\xba\xbe")
    return buf.getvalue()

BUILD_A = "Pack construit le 28/11/2026 à 14:05 (heure de Zurich) depuis le commit 8e1ba8d"
BUILD_B = "Pack construit le 01/12/2026 à 09:30 (heure de Zurich) depuis le commit 1234abc"
FILES = {
    "plugins/LEQG.jar": b"PK faux jar",
    "plugins/voicechat/voicechat-server.properties": b"port=24454\n",
    "leqg-sauvegarde.sh": b"#!/bin/bash\n",
    "server-icon.png": b"\x89PNG faux",
}


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def manifest(files: dict[str, bytes] = FILES, build: str | None = BUILD_A, version: str = "1.0.0") -> str:
    """leqg-pack.txt comme l'écrit build-pack.sh (build=None : pack d'avant la ligne de construction, 30462ac)."""
    lines = ["LEQG — server pack",
             "Généré par scripts/build-pack.sh : décrit ce que le pack a installé dans /data.",
             f"Plugin LEQG : version {version} (plugins/LEQG.jar)"]
    lines += [build] if build else []
    lines += ["", "SHA-256                                                           fichier"]
    lines += [f"{sha(files[n])}  {n}" for n in sorted(files)]
    return "\n".join(lines) + "\n"


def make_pack(path: Path, files: dict[str, bytes] = FILES, *, leqg_pack: str | None = None,
              build: str | None = BUILD_A, modes: dict[str, int] | None = None,
              extra: dict[str, bytes] | None = None) -> Path:
    """Petit pack écrit comme par build-pack.sh : entrées de dossiers, droits 755 pour les .sh et 644 sinon (Unix),
    leqg-pack.txt qui note l'empreinte de chaque fichier. leqg_pack remplace ce leqg-pack.txt ; modes change les
    droits d'une entrée ; extra ajoute des entrées (« nom/ » = dossier) que leqg-pack.txt ne note pas."""
    entries = {**files, "leqg-pack.txt": (leqg_pack or manifest(files, build)).encode("utf-8"), **(extra or {})}
    dirs = {"/".join(n.split("/")[:i]) + "/" for n in entries for i in range(1, n.rstrip("/").count("/") + 1)}
    with zipfile.ZipFile(path, "w") as z:
        for name in sorted(dirs | set(entries)):
            info = zipfile.ZipInfo(name, date_time=(2026, 11, 27, 0, 0, 0))
            info.create_system = 3
            if name.endswith("/"):
                info.external_attr = (0o40755 << 16) | 0x10
                z.writestr(info, b"")
            else:
                mode = (modes or {}).get(name, 0o100755 if name.endswith(".sh") else 0o100644)
                info.external_attr = mode << 16
                info.compress_type = zipfile.ZIP_DEFLATED
                z.writestr(info, entries[name])
    return path


class ComparaisonDesPacks(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self._tmp.name)
        self.a = str(make_pack(self.dir / "a.zip"))

    def tearDown(self):
        self._tmp.cleanup()

    def pack(self, name: str, *args, **kwargs) -> str:
        return str(make_pack(self.dir / name, *args, **kwargs))

    def run_compare(self, *args):
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = compare.main(list(args))
        return code, out.getvalue(), err.getvalue()

    def assert_code(self, b: str, code: int, *expected: str):
        """compare a.zip b.zip donne ce code, avec ces textes dans sa sortie (stdout pour 1, stderr pour 2) ; avec
        --quiet, même code, rien sur stdout, et le message d'erreur d'un code 2 est toujours là."""
        c, out, err = self.run_compare(self.a, b)
        self.assertEqual(c, code, out + err)
        for text in expected:
            self.assertIn(text, out if code == 1 else err)
        c, out, err_quiet = self.run_compare("--quiet", self.a, b)
        self.assertEqual((c, out), (code, ""))
        self.assertEqual(err_quiet, err)

    def test_seule_la_date_de_construction_differe(self):
        self.assertEqual(self.run_compare(self.a, self.pack("b.zip", build=BUILD_B)), (0, "", ""))
        # un pack d'avant cette ligne (30462ac) a le même contenu qu'un pack neuf des mêmes fichiers
        self.assertEqual(self.run_compare(self.pack("old.zip", build=None), self.a)[0], 0)

    def test_un_fichier_change(self):
        b = self.pack("b.zip", {**FILES, "plugins/LEQG.jar": b"PK autre jar"}, build=BUILD_B)
        self.assert_code(b, 1, "-" + sha(b"PK faux jar") + "  plugins/LEQG.jar",
                         "+" + sha(b"PK autre jar") + "  plugins/LEQG.jar")

    def test_une_ligne_d_en_tete_change(self):
        b = self.pack("b.zip", leqg_pack=manifest(version="1.0.1"))
        self.assert_code(b, 1, "+Plugin LEQG : version 1.0.1 (plugins/LEQG.jar)")

    def test_fichier_en_plus_que_leqg_pack_ne_note_pas(self):
        # ce que l'image copierait par-dessus le fichier de l'admin
        b = self.pack("b.zip", extra={"plugins/LEQG/config.yml": b"prefix: 'pirate'\n"})
        self.assert_code(b, 2, f"ERREUR : {b} ne correspond pas à son leqg-pack.txt",
                         "plugins/LEQG/config.yml : dans le zip, mais pas dans leqg-pack.txt")

    def test_fichier_en_plus_note_dans_leqg_pack(self):
        files = {**FILES, "plugins/GravesX/config/zz.yml": b"a: 1\n"}
        self.assert_code(self.pack("b.zip", files), 1, "+" + sha(b"a: 1\n") + "  plugins/GravesX/config/zz.yml",
                         "Entrées seulement dans")

    def test_fichier_absent_du_zip(self):
        without_icon = {n: d for n, d in FILES.items() if n != "server-icon.png"}
        b = self.pack("b.zip", without_icon, leqg_pack=manifest(FILES))
        self.assert_code(b, 2, "server-icon.png : noté dans leqg-pack.txt, mais absent du zip")
        # retiré du zip ET de leqg-pack.txt : un autre pack, cohérent
        self.assert_code(self.pack("c.zip", without_icon), 1, "-" + sha(FILES["server-icon.png"]) + "  server-icon.png",
                         "Entrées seulement dans " + self.a + " : server-icon.png")

    def test_script_qui_perd_son_droit_d_execution(self):
        b = self.pack("b.zip", modes={"leqg-sauvegarde.sh": 0o100644})
        self.assert_code(b, 1, f"Droits différents pour leqg-sauvegarde.sh : -rwxr-xr-x dans {self.a}, -rw-r--r-- dans {b}")

    def test_dossier_en_plus(self):
        self.assert_code(self.pack("b.zip", extra={"plugins/Vide/": b""}), 1, "plugins/Vide/")

    def test_octets_changes_sans_toucher_a_leqg_pack(self):
        b = self.pack("b.zip", {**FILES, "plugins/LEQG.jar": b"PK jar modifie"}, leqg_pack=manifest(FILES))
        self.assert_code(b, 2, "plugins/LEQG.jar : son contenu n'a pas l'empreinte notée dans leqg-pack.txt")

    def test_empreinte_changee_dans_leqg_pack_seule(self):
        edited = manifest().replace(sha(FILES["server-icon.png"]), "0" * 64)
        self.assert_code(self.pack("b.zip", leqg_pack=edited), 2,
                         "server-icon.png : son contenu n'a pas l'empreinte notée dans leqg-pack.txt")

    def test_entree_en_double(self):
        b = self.dir / "b.zip"
        shutil.copy(self.a, b)
        with warnings.catch_warnings(), zipfile.ZipFile(b, "a") as z:
            warnings.simplefilter("ignore")      # zipfile prévient : « Duplicate name »
            z.writestr("server-icon.png", FILES["server-icon.png"])
        self.assert_code(str(b), 2, "server-icon.png : en double dans le zip")

    def test_pack_illisible(self):
        bad = self.dir / "bad.zip"
        bad.write_bytes(b"pas un zip")
        self.assert_code(str(bad), 2, f"ERREUR : pack illisible : {bad}")
        # contenu abîmé (CRC faux)
        broken = bytearray(Path(self.a).read_bytes())
        with zipfile.ZipFile(self.a) as z:
            info = z.getinfo("plugins/LEQG.jar")
            start = info.header_offset + 30 + len(info.filename) + len(info.extra)
        broken[start + info.compress_size // 2] ^= 0xFF
        (self.dir / "crc.zip").write_bytes(bytes(broken))
        self.assert_code(str(self.dir / "crc.zip"), 2, "pack illisible", "Bad CRC-32")
        # sans leqg-pack.txt
        no_txt = self.dir / "sans.zip"
        with zipfile.ZipFile(no_txt, "w") as z:
            z.writestr("plugins/LEQG.jar", b"PK faux jar")
        self.assert_code(str(no_txt), 2, f"ERREUR : {no_txt} : pas de leqg-pack.txt dans le zip")

    def test_les_deux_packs_abimes_sont_nommes(self):
        bad = self.pack("bad.zip", extra={"x.txt": b"x"})
        code, _, err = self.run_compare(bad, str(self.dir / "absent.zip"))
        self.assertEqual(code, 2)
        self.assertIn(f"ERREUR : {bad} ne correspond pas", err)
        self.assertIn(f"ERREUR : pack illisible : {self.dir / 'absent.zip'}", err)

    def test_arguments(self):
        for args in ([self.a], [self.a, self.a, self.a], ["--quite", self.a, self.a], ["--check", self.a, self.a], []):
            code, out, err = self.run_compare(*args)
            self.assertEqual((code, out), (2, ""), args)
            self.assertIn("Usage :", err)

    def test_check_d_un_seul_pack(self):
        self.assertEqual(self.run_compare("--check", self.a), (0, "", ""))
        bad = self.pack("b.zip", extra={"plugins/LEQG/config.yml": b"x"})
        code, out, err = self.run_compare("--check", bad)
        self.assertEqual((code, out), (2, ""))
        self.assertIn("plugins/LEQG/config.yml : dans le zip, mais pas dans leqg-pack.txt", err)



@unittest.skipUnless(OUTILS, "bash et git sont nécessaires")
class LigneDeConstruction(unittest.TestCase):
    """build-pack.sh sur une copie minimale du dépôt (dépôt git jetable, faux jar)."""

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name) / "depot"
        (self.root / "scripts" / "lib").mkdir(parents=True)
        for script in ("build-pack.sh", "compare-packs.py", "build-maj.py", "lib/common.sh"):
            shutil.copy2(SCRIPTS / script, self.root / "scripts" / script)
        pack = self.root / "server" / "pack"
        (pack / "plugins" / "voicechat").mkdir(parents=True)
        (pack / "plugins" / "voicechat" / "voicechat-server.properties").write_text("port=24454\n")
        for plugin in ("squaremap", "Chunky"):      # fichiers exigés par build-pack.sh (carte web, pré-génération)
            (pack / "plugins" / plugin).mkdir()
            (pack / "plugins" / plugin / "config.yml").write_text("a: 1\n")
        (pack / "server-icon.png").write_bytes(b"\x89PNG faux")
        (pack / "leqg-restauration.sh").write_text("#!/bin/bash\n")
        (self.root / "plugin" / "target").mkdir(parents=True)
        (self.root / "plugin" / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0"><version>1.0.0</version></project>\n')
        self.jar = faux_leqg("1.0.0")
        (self.root / "plugin" / "maj-publication.properties").write_text(
            "version=1.0.0\nnotes=Essai.\nauto=true\n", encoding="utf-8")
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

    def sabotage(self):
        """Copie de build-pack.sh qui oublie un fichier (le premier) dans leqg-pack.txt."""
        script = self.root / "scripts" / "build-pack.sh"
        text = script.read_text(encoding="utf-8")
        sabotage = text.replace("for f in files]\nwith open", "for f in files[1:]]\nwith open")
        self.assertNotEqual(sabotage, text)
        script.write_text(sabotage, encoding="utf-8")

    def refused(self, *args: str) -> str:
        """build-pack.sh échoue (code 1) sans annoncer de pack ni laisser de zip « .tmp » ; rend sa sortie d'erreur."""
        r = subprocess.run(["bash", str(self.root / "scripts" / "build-pack.sh"), "--skip-build", *args],
                           capture_output=True, text=True, timeout=120)
        self.assertEqual(r.returncode, 1, r.stdout + r.stderr)
        self.assertNotIn("✔ Pack serveur", r.stdout)
        tmp = [str(p) for p in Path(self._tmp.name).rglob("*.tmp")]
        self.assertEqual(tmp, [], "zip temporaire laissé")
        return r.stderr

    def test_pack_qui_ne_correspond_pas_a_son_leqg_pack_refuse(self):
        """build-pack.sh vérifie chaque pack construit (compare-packs.py --check) : une copie sabotée qui oublie un
        fichier dans leqg-pack.txt échoue, le dit, et ne laisse aucun zip à la sortie."""
        self.sabotage()
        out = Path(self._tmp.name) / "p.zip"
        err = self.refused("--output", str(out))
        self.assertIn("ne correspond pas à son leqg-pack.txt", err)
        self.assertIn("leqg-restauration.sh : dans le zip, mais pas dans leqg-pack.txt", err)
        self.assertIn(f"ERREUR : pack refusé, {out} n'a pas été créé.", err)
        self.assertFalse(out.exists())

    def test_pack_refuse_le_pack_de_dist_reste_tel_quel(self):
        """Sortie par défaut, dist/leqg-server-pack.zip : un pack refusé (fichier obligatoire absent, ou zip qui ne
        correspond pas à son leqg-pack.txt) ne remplace jamais le pack qui y est déjà, celui qu'un « git commit -a »
        publierait."""
        build = ["bash", str(self.root / "scripts" / "build-pack.sh"), "--skip-build"]
        r = subprocess.run(build, capture_output=True, text=True, timeout=120)
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertIn("✔ Pack serveur : dist/leqg-server-pack.zip", r.stdout)
        dist = self.root / "dist" / "leqg-server-pack.zip"
        before = dist.read_bytes()
        kept = "ERREUR : pack refusé, dist/leqg-server-pack.zip est resté tel quel."
        icon = self.root / "server" / "pack" / "server-icon.png"
        icon.unlink()
        err = self.refused()
        self.assertIn("ERREUR : server-icon.png manque dans le pack", err)
        self.assertIn(kept, err)
        self.assertEqual(dist.read_bytes(), before)
        icon.write_bytes(b"\x89PNG faux")
        self.sabotage()
        err = self.refused()
        self.assertIn("leqg-restauration.sh : dans le zip, mais pas dans leqg-pack.txt", err)
        self.assertIn(kept, err)
        self.assertEqual(dist.read_bytes(), before)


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
        self.pack = self.repo / "dist" / "leqg-server-pack.zip"
        self.published = make_pack(self.pack, build=BUILD_A).read_bytes()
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

    def assert_published(self, r):
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertEqual(self.git("log", "-1", "--format=%s", out=True), "Publication des packs (plugin 1.0.0)")
        self.assertEqual(self.git("rev-parse", "HEAD", out=True),
                         subprocess.run(["git", "rev-parse", "main"], cwd=self.remote, capture_output=True, text=True,
                                        check=True).stdout.strip())   # poussé sur la branche
        self.assertIn("Pack construit le 01/12/2026", (self.runner / "resume.md").read_text(encoding="utf-8"))

    def test_meme_contenu_le_pack_publie_est_garde(self):
        head = self.git("rev-parse", "HEAD", out=True)
        make_pack(self.pack, build=BUILD_B)
        r = self.run_step()
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertIn("Rien de nouveau", r.stdout)
        self.assertEqual(self.pack.read_bytes(), self.published)
        self.assertEqual(self.git("rev-parse", "HEAD", out=True), head)   # aucun commit

    def test_contenu_change_le_pack_est_publie(self):
        make_pack(self.pack, {**FILES, "plugins/LEQG.jar": b"PK autre jar"}, build=BUILD_B)
        self.assert_published(self.run_step())

    def test_droits_changes_le_pack_est_publie(self):
        make_pack(self.pack, build=BUILD_B, modes={"leqg-sauvegarde.sh": 0o100644})
        self.assert_published(self.run_step())

    def test_pack_publie_abime_est_remplace(self):
        """Pack publié qui ne correspond pas à son leqg-pack.txt (zip retouché à la main) : compare-packs.py répond 2
        en le nommant, et le nouveau pack le remplace, même avec les mêmes fichiers que lui."""
        make_pack(self.pack, extra={"plugins/LEQG/config.yml": b"prefix: 'pirate'\n"})
        self.git("commit", "-q", "-am", "pack retouché à la main")
        make_pack(self.pack, build=BUILD_B)
        r = self.run_step()
        self.assertIn("pack-publie.zip ne correspond pas à son leqg-pack.txt", r.stderr)
        self.assert_published(r)
        with zipfile.ZipFile(self.pack) as z:
            self.assertNotIn("plugins/LEQG/config.yml", z.namelist())


@unittest.skipUnless(shutil.which("bash"), "bash est nécessaire")
class VerificationDeLaCI(unittest.TestCase):
    """L'étape « Le pack serveur publié est-il à jour ? » de la CI (build.yml) : un avertissement, jamais un échec ;
    il dit ce qui diffère, ou quel pack ne correspond pas à son leqg-pack.txt."""
    STEP = "Le pack serveur publié est-il à jour ?"

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.repo = Path(self._tmp.name)
        (self.repo / "scripts").mkdir()
        shutil.copy2(SCRIPTS / "compare-packs.py", self.repo / "scripts" / "compare-packs.py")
        (self.repo / "dist").mkdir()
        (self.repo / "plugin" / "target").mkdir(parents=True)
        make_pack(self.repo / "plugin" / "target" / "leqg-server-pack.zip", build=BUILD_B)
        self.published = self.repo / "dist" / "leqg-server-pack.zip"
        self.script = self.repo / "etape.sh"
        self.script.write_text("set -e\n" + run_block(ROOT / ".github" / "workflows" / "build.yml", self.STEP))

    def tearDown(self):
        self._tmp.cleanup()

    def run_step(self) -> str:
        r = subprocess.run(["bash", str(self.script)], cwd=self.repo, env={"PATH": "/usr/bin:/bin", "LANG": "C.UTF-8"},
                           capture_output=True, text=True, timeout=60)
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        return r.stdout + r.stderr

    def test_pack_publie_a_jour(self):
        make_pack(self.published, build=BUILD_A)
        out = self.run_step()
        self.assertIn("Le pack serveur publié est à jour", out)
        self.assertNotIn("::warning::", out)

    def test_pack_publie_different(self):
        make_pack(self.published, modes={"leqg-sauvegarde.sh": 0o100644})
        out = self.run_step()
        self.assertIn("::warning::Le pack serveur publié (dist/) diffère de celui construit ici.", out)
        self.assertIn("Droits différents pour leqg-sauvegarde.sh", out)

    def test_pack_publie_abime(self):
        make_pack(self.published, extra={"plugins/LEQG/config.yml": b"x"})
        out = self.run_step()
        self.assertIn("::warning::Le pack serveur publié (dist/) diffère", out)
        self.assertIn("ERREUR : dist/leqg-server-pack.zip ne correspond pas à son leqg-pack.txt", out)

    def test_pas_de_pack_publie(self):
        self.assertIn("::warning::dist/leqg-server-pack.zip absent", self.run_step())


if __name__ == "__main__":
    unittest.main()
