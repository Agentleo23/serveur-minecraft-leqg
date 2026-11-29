"""Tests hors ligne des scripts de déploiement LEQG.

Lancer :  python3 -m unittest discover -s scripts/tests -v
(aucun accès réseau : les téléchargements sont désactivés dans ces tests)
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import shutil
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent.parent


def load(name: str, file: str):
    spec = importlib.util.spec_from_file_location(name, SCRIPTS / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


mrpack = load("build_mrpack", "build-mrpack.py")
checkcfg = load("check_config", "check-config.py")
icon = load("make_icon", "make-icon.py")


# ─── Petit lecteur NBT (pour relire servers.dat) ─────────────────────────────

def read_nbt(data: bytes):
    pos = 0

    def take(n):
        nonlocal pos
        chunk = data[pos:pos + n]
        pos += n
        return chunk

    def string():
        (n,) = struct.unpack(">H", take(2))
        return take(n).decode("utf-8")

    def payload(tag):
        if tag == 1:
            return struct.unpack(">b", take(1))[0]
        if tag == 8:
            return string()
        if tag == 9:
            inner = take(1)[0]
            (count,) = struct.unpack(">i", take(4))
            return [payload(inner) for _ in range(count)]
        if tag == 10:
            out = {}
            while True:
                t = take(1)[0]
                if t == 0:
                    return out
                key = string()          # lire le nom AVANT la valeur
                out[key] = payload(t)
        raise ValueError(f"tag NBT non géré : {tag}")

    tag = take(1)[0]
    name = string()
    return name, payload(tag)


def sample_index(**changes):
    index = {
        "formatVersion": 1, "game": "minecraft", "versionId": "1.0.0", "name": "Test",
        "files": [{
            "path": "mods/test.jar",
            "hashes": {"sha1": "a" * 40, "sha512": "b" * 128},
            "env": {"client": "required", "server": "unsupported"},
            "downloads": ["https://cdn.modrinth.com/data/x/versions/y/test.jar"],
            "fileSize": 123,
        }],
        "dependencies": {"minecraft": "26.3", "fabric-loader": "0.20.1"},
    }
    index.update(changes)
    return index


class MrpackTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def pack(self, index, extra=None) -> Path:
        out = self.dir / "p.mrpack"
        mrpack.write_mrpack(index, extra or {}, out)
        return out

    def test_valid_pack_has_no_problem(self):
        self.assertEqual(mrpack.verify(self.pack(sample_index()), download=False), [])

    def test_pack_is_reproducible(self):
        a = self.pack(sample_index()).read_bytes()
        b = self.pack(sample_index()).read_bytes()
        self.assertEqual(a, b)

    def test_forbidden_download_host_is_detected(self):
        idx = sample_index()
        idx["files"][0]["downloads"] = ["https://example.com/test.jar"]
        problems = mrpack.verify(self.pack(idx), download=False)
        self.assertTrue(any("non autorisée" in p for p in problems), problems)

    def test_path_traversal_is_detected(self):
        idx = sample_index()
        idx["files"][0]["path"] = "../../evil.jar"
        problems = mrpack.verify(self.pack(idx), download=False)
        self.assertTrue(any("dangereux" in p for p in problems), problems)

    def test_missing_sha512_is_detected(self):
        idx = sample_index()
        del idx["files"][0]["hashes"]["sha512"]
        problems = mrpack.verify(self.pack(idx), download=False)
        self.assertTrue(any("sha512" in p for p in problems), problems)

    def test_missing_loader_is_detected(self):
        problems = mrpack.verify(self.pack(sample_index(dependencies={"minecraft": "26.3"})), download=False)
        self.assertTrue(any("chargeur" in p for p in problems), problems)

    def test_not_a_zip(self):
        bad = self.dir / "bad.mrpack"
        bad.write_bytes(b"pas un zip")
        self.assertTrue(mrpack.verify(bad, download=False))

    def test_servers_dat_round_trip(self):
        name, root = read_nbt(mrpack.servers_dat("LEQG — La Brume", "203.0.113.7"))
        self.assertEqual(name, "")
        self.assertEqual(root["servers"], [{"name": "LEQG — La Brume", "ip": "203.0.113.7", "hidden": 0}])

    def test_servers_dat_goes_in_overrides(self):
        out = self.pack(sample_index(), {"overrides/servers.dat": mrpack.servers_dat("A", "b")})
        self.assertEqual(mrpack.verify(out, download=False), [])
        with zipfile.ZipFile(out) as z:
            self.assertIn("overrides/servers.dat", z.namelist())

    def fake_jar(self, depends) -> bytes:
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as z:
            z.writestr("fabric.mod.json", json.dumps({"id": "x", "version": "1", "depends": depends}))
        return buf.getvalue()

    def test_fabric_jar_without_extra_dependency_is_ok(self):
        jar = self.fake_jar({"fabricloader": ">=0.19", "minecraft": "26.3.x", "java": ">=25"})
        self.assertEqual(mrpack.check_fabric_jar("mods/x.jar", jar, sample_index()), [])

    def test_fabric_jar_needing_fabric_api_is_reported(self):
        jar = self.fake_jar({"fabricloader": "*", "fabric-api": "*"})
        problems = mrpack.check_fabric_jar("mods/x.jar", jar, sample_index())
        self.assertTrue(any("fabric-api" in p for p in problems), problems)


class EnvFileTests(unittest.TestCase):
    def parse(self, text):
        with tempfile.NamedTemporaryFile("w", suffix=".env", delete=False, encoding="utf-8") as fh:
            fh.write(text)
        report = checkcfg.Report()
        values, image = checkcfg.parse_env(Path(fh.name), report)
        Path(fh.name).unlink()
        return values, image, report.errors

    def test_good_lines(self):
        values, image, errors = self.parse("# Image : itzg/minecraft-server:2026.11.1-java25\n"
                                           "EULA=TRUE\nMOTD=§bLEQG\\n§7La Brume\n\n# OPS=Moi\n")
        self.assertEqual(errors, [])
        self.assertEqual(values, {"EULA": "TRUE", "MOTD": "§bLEQG\\n§7La Brume"})
        self.assertEqual(image, "itzg/minecraft-server:2026.11.1-java25")

    def test_quotes_dollar_inline_comment_duplicates(self):
        _, _, errors = self.parse('A="x"\nB=prix$5\nC=valeur # commentaire\nA=y\nmauvaise ligne\n')
        text = " | ".join(errors)
        for word in ("guillemets", "« $ »", "commentaire", "deux fois", "format"):
            self.assertIn(word, text)

    def test_repository_env_file_is_valid(self):
        report = checkcfg.Report()
        checkcfg.parse_env(SCRIPTS.parent / "server" / "leqg.env", report)
        self.assertEqual(report.errors, [])


class CheckConfigTests(unittest.TestCase):
    def test_repository_is_consistent(self):
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(checkcfg.main(), 0)

    def run_on_copy(self, change):
        """check-config.py sur une copie de server/, docs/ et README.md modifiée par change(copie) : (code, sortie)."""
        root = SCRIPTS.parent
        with tempfile.TemporaryDirectory() as d:
            copy = Path(d)
            for sub in ("server", "docs"):
                shutil.copytree(root / sub, copy / sub)
            shutil.copy2(root / "README.md", copy / "README.md")
            change(copy)
            old_root, checkcfg.ROOT = checkcfg.ROOT, copy
            try:
                out = io.StringIO()
                with contextlib.redirect_stdout(out):
                    rc = checkcfg.main()
            finally:
                checkcfg.ROOT = old_root
        return rc, out.getvalue()

    @unittest.skipUnless(shutil.which("bash"), "bash nécessaire")
    def test_syntax_error_in_pack_script_is_reported(self):
        rc, out = self.run_on_copy(lambda copy: (copy / "server" / "pack" / "leqg-restauration.sh").write_text(
            "if then\n", encoding="utf-8"))
        self.assertEqual(rc, 1)
        self.assertIn("erreur de syntaxe dans leqg-restauration.sh", out)

    def test_rcon_lines_hidden_from_ops_is_required(self):
        """BROADCAST_RCON_TO_OPS=FALSE : sans elle, chaque sauvegarde montre aux ops trois lignes « [Rcon : …] »."""
        def edit(new_line):
            def change(copy):
                env = copy / "server" / "leqg.env"
                text = env.read_text(encoding="utf-8")
                self.assertIn("\nBROADCAST_RCON_TO_OPS=FALSE\n", text)
                env.write_text(text.replace("\nBROADCAST_RCON_TO_OPS=FALSE\n", new_line), encoding="utf-8")
            return change
        for new_line in ("\n", "\nBROADCAST_RCON_TO_OPS=TRUE\n"):
            rc, out = self.run_on_copy(edit(new_line))
            self.assertEqual(rc, 1, new_line)
            self.assertIn("leqg.env : BROADCAST_RCON_TO_OPS manquant ou invalide", out)
            self.assertIn("✘ 1 problème (", out)    # accord, jamais « problème(s) »

    def test_voice_distance_matches_the_guides(self):
        """Portée du vocal du pack (25 blocs, chuchotement 4) : la même dans README.md et dans tous les guides qui la
        citent, chuchotement plus court que la voix."""
        def pack(voice, whisper):
            def change(copy):
                vc = copy / "server" / "pack" / "plugins" / "voicechat" / "voicechat-server.properties"
                text = vc.read_text(encoding="utf-8")
                self.assertIn("\nmax_voice_distance=25.0\n", text)
                self.assertIn("\nwhisper_distance=4.0\n", text)
                text = text.replace("\nmax_voice_distance=25.0\n", f"\nmax_voice_distance={voice}\n")
                vc.write_text(text.replace("\nwhisper_distance=4.0\n", f"\nwhisper_distance={whisper}\n"), encoding="utf-8")
            return change
        rc, out = self.run_on_copy(lambda copy: None)
        self.assertEqual(rc, 0, out)
        self.assertIn("✔ pack : voix 25 blocs, chuchotement 4 blocs", out)
        self.assertIn("✔ guides (README.md, docs/) : portée du vocal citée partout comme dans le pack (25 / 4 blocs)", out)
        # le pack change, pas les guides : chaque guide qui cite la voix est montré, avec les valeurs à taper du
        # guide § 14 et la ligne de console coupée sur deux lignes
        rc, out = self.run_on_copy(pack("24.0", "4.0"))
        self.assertEqual(rc, 1, out)
        self.assertIn("guides (README.md, docs/) : portée du vocal différente du pack (24 / 4 blocs)", out)
        for where in ("README.md:", "docs/ADMIN.md:", "docs/CONCEPT.md:", "docs/DEPLOIEMENT-JELASTIC.md:",
                      "docs/DEPLOIEMENT-MINESTRATOR.md:", "docs/GUIDE-JOUEUR.md:", "docs/dev/SPEC.md:",
                      "docs/dev/TESTING.md:"):
            self.assertIn(where, out)
        self.assertIn("« max_voice_distance=25.0 »", out)
        self.assertIn("« voix 25 blocs, chuchotement 4 blocs »", out)
        self.assertIn("« vocal à 25 blocs »", out)
        self.assertIn("« Distance vocale 25 blocs, chuchotement 4 blocs »", out)
        # même chose pour le chuchotement
        rc, out = self.run_on_copy(pack("25.0", "5.0"))
        self.assertEqual(rc, 1, out)
        self.assertIn("(25 / 5 blocs)", out)
        self.assertIn("« whisper_distance=4.0 »", out)
        self.assertIn("« 4 en chuchotant »", out)
        rc, out = self.run_on_copy(pack("16.0", "20.0"))
        self.assertEqual(rc, 1, out)
        self.assertIn("le chuchotement plus petit que la voix", out)
        # un guide qui cite encore l'ancienne portée
        def old_doc(copy):
            doc = copy / "docs" / "CONCEPT.md"
            doc.write_text(doc.read_text(encoding="utf-8") + "\nLe vocal : voix 48 blocs, chuchotement 16 blocs.\n",
                           encoding="utf-8")
        rc, out = self.run_on_copy(old_doc)
        self.assertEqual(rc, 1, out)
        self.assertIn("« voix 48 blocs, chuchotement 16 blocs »", out)
        # les rapports de recherche bruts des mini-jeux (en anglais, datés) ne sont pas relus, et le banc de test peut
        # citer d'autres distances (positions des bots) ; ses citations précises, elles, sont vérifiées
        def research(copy):
            doc = copy / "docs" / "dev" / "minijeux" / "architecture.md"
            doc.write_text(doc.read_text(encoding="utf-8") + "\nPack: max_voice_distance=48\n", encoding="utf-8")
            doc = copy / "docs" / "dev" / "TESTING.md"
            doc.write_text(doc.read_text(encoding="utf-8") + "\nLe vocal du Parleur à 10 blocs reste fort.\n",
                           encoding="utf-8")
        rc, out = self.run_on_copy(research)
        self.assertEqual(rc, 0, out)
        def bench_value(copy):
            doc = copy / "docs" / "dev" / "TESTING.md"
            doc.write_text(doc.read_text(encoding="utf-8") + "\n`max_voice_distance=16.0` dans le fichier du vocal.\n",
                           encoding="utf-8")
        rc, out = self.run_on_copy(bench_value)
        self.assertEqual(rc, 1, out)
        self.assertIn("docs/dev/TESTING.md:", out)
        self.assertIn("« max_voice_distance=16.0 »", out)

    def test_voice_citations_in_every_phrasing(self):
        """Toutes les façons de citer la portée du vocal sont vues, même coupées sur deux lignes, en gras, dans un
        tableau, un titre ou un bloc de code ; les autres distances (chat écrit, tailles, radio) et les anciennes
        valeurs écrites sans « blocs » ne le sont pas."""
        def wrong(text, voice=25.0, whisper=4.0):
            return [snippet for _, snippet in checkcfg.wrong_voice_citations(text, voice, whisper)]
        text = (
            "Le vocal de proximité porte à 25 blocs (4 en chuchotant). Pour se parler de plus loin, le talkie-walkie.\n"
            "\n"
            "- `[LEQG] Serveur vocal prêt : talkie-walkie, écoute admin et mute vocal opérationnels (voix 25\n"
            "  blocs, chuchotement 4 blocs).` (si le nombre après `voix` n'est pas 25, par exemple 48, recommence)\n"
            "\n"
            "**La portée du vocal** (Simple Voice Chat) : **25 blocs**, et **4 blocs** pour un joueur qui chuchote.\n"
            "\n"
            "```\nmax_voice_distance=25.0\nwhisper_distance=4.0\n```\n"
            "\n"
            "| `leqg voix info` | Sa portée (« Distance vocale 25 blocs, chuchotement 4 blocs ») |\n"
            "\n"
            "> Tu entends les joueurs proches, jusqu'à environ 25 blocs (4 blocs quand ils chuchotent).\n"
            "\n"
            "### Passer de la 2.0.0 à la 2.0.1 (vocal à 25 blocs, talkie-walkie tout simple)\n"
            "\n"
            "Le talkie-walkie porte là où la voix ne porte plus. Le chat écrit, lui, porte à **48 blocs**.\n"
            "Le staff peut écouter le vocal ; le chat écrit est de proximité (48 blocs), et `!` parle à tout le monde.\n"
            "\n"
            "Le vocal se règle ici. Les morceaux de 16 × 16 blocs du monde, un carré de 4 000 × 4 000 blocs.\n"
            "Elles valaient `48.0` et `16.0` dans le fichier du vocal.\n"
            "\n"
            "La voix de l'Emetteur : son talkie-walkie, à 200 blocs, porte jusqu'à l'Ecoutant.\n"
        )
        self.assertEqual(wrong(text), [])
        voice_moved = wrong(text, voice=16.0)
        self.assertEqual(len(voice_moved), 7, voice_moved)
        for snippet in ("vocal de proximité porte à 25 blocs", "voix 25 blocs, chuchotement 4 blocs",
                        "portée du vocal (Simple Voice Chat) : 25 blocs", "max_voice_distance=25.0",
                        "Distance vocale 25 blocs, chuchotement 4 blocs", "jusqu'à environ 25 blocs",
                        "vocal à 25 blocs"):
            self.assertIn(snippet, voice_moved)
        whisper_moved = wrong(text, whisper=3.0)
        self.assertEqual(len(whisper_moved), 6, whisper_moved)
        for snippet in ("4 en chuchotant", "voix 25 blocs, chuchotement 4 blocs", "whisper_distance=4.0",
                        "Distance vocale 25 blocs, chuchotement 4 blocs"):
            self.assertIn(snippet, whisper_moved)
        # la ligne de la citation, même quand elle est coupée sur deux lignes
        lines = {snippet: n for n, snippet in checkcfg.wrong_voice_citations(text, 16.0, 4.0)}
        self.assertEqual(lines["voix 25 blocs, chuchotement 4 blocs"], 3)
        self.assertEqual(lines["max_voice_distance=25.0"], 9)
        # une autre valeur, sans « chuchotement », est vue aussi : « voix 48 blocs »
        self.assertEqual(wrong("Le vocal : voix 48 blocs."), ["voix 48 blocs"])
        # documents du développeur (docs/dev/) : seulement les citations précises, car les bots du banc se tiennent à
        # d'autres distances
        bench = ("Six faux clients vocaux, à 3, 5, 24 et 27 blocs du Parleur ; la voix à 10 blocs reste forte.\n"
                 "Portée du vocal (Simple Voice Chat, `voicechat-server.properties` du pack) : 16 blocs, chuchotement 4.\n")
        self.assertEqual([s for _, s in checkcfg.wrong_voice_citations(bench, 25.0, 4.0, general=False)],
                         ["Portée du vocal (Simple Voice Chat, voicechat-server.properties du pack) : 16 blocs"])
        self.assertGreater(len(checkcfg.wrong_voice_citations(bench, 25.0, 4.0)), 1)

class IconTests(unittest.TestCase):
    def test_render_is_deterministic_and_sized(self):
        a, b = icon.render(), icon.render()
        self.assertEqual(a, b)
        self.assertEqual(len(a), 64 * 64 * 3)

    def test_hand_written_png_is_valid(self):
        with tempfile.TemporaryDirectory() as d:
            out = Path(d) / "i.png"
            icon.write_png_by_hand(out, icon.render())
            data = out.read_bytes()
        self.assertEqual(data[:8], b"\x89PNG\r\n\x1a\n")
        width, height = struct.unpack(">II", data[16:24])
        self.assertEqual((width, height), (64, 64))


if __name__ == "__main__":
    unittest.main()
