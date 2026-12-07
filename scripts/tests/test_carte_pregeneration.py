"""Tests hors ligne des réglages de la carte web (squaremap) et de la pré-génération (Chunky) du pack serveur, de
leur contrôle par scripts/check-config.py, et du vrai pack construit avec eux (scripts/build-pack.sh sur une copie
du dépôt, avec un faux jar : le vrai dist/ n'est jamais touché).

Lancer :  python3 -m unittest discover -s scripts/tests -v

Ces réglages ont été vérifiés sur un vrai serveur Paper 26.3 (squaremap 1.4.4, Chunky 1.5.66) : squaremap complète
lui-même les réglages absents (et réécrit le fichier sans les commentaires), d'où un fichier court.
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
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
PACK = ROOT / "server" / "pack"
SQUAREMAP = PACK / "plugins" / "squaremap" / "config.yml"
CHUNKY = PACK / "plugins" / "Chunky" / "config.yml"
try:
    import yaml  # type: ignore
except ImportError:  # PyYAML absent : seuls les contrôles par expressions régulières tournent
    yaml = None


def load(name: str, file: str):
    spec = importlib.util.spec_from_file_location(name, ROOT / "scripts" / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


checkcfg = load("check_config_carte", "check-config.py")


class ReglagesDeLaCarte(unittest.TestCase):
    def test_une_seule_ligne_port(self):
        """Le guide d'installation fait remplacer « la ligne port: » par le port dédié de la carte, et le banc
        (tools/dev/monde-banc.sh --carte-port) remplace la seule ligne qui commence par « port: » : il n'y en a
        qu'une, celle du serveur web interne."""
        text = SQUAREMAP.read_text(encoding="utf-8")
        lines = [line for line in text.splitlines() if re.match(r"^\s*port:", line)]
        self.assertEqual(len(lines), 1, lines)
        changed = re.sub(r"^(\s*port:).*$", r"\1 25698", text, flags=re.M)
        if yaml is not None:
            self.assertEqual(yaml.safe_load(changed)["settings"]["internal-webserver"]["port"], 25698)
        # le commentaire en tête dit à l'admin quoi changer, en français
        self.assertIn("remplace 8080", text)
        self.assertIn("DEUXIÈME port dédié", text)

    @unittest.skipIf(yaml is None, "PyYAML nécessaire")
    def test_valeurs(self):
        cfg = yaml.safe_load(SQUAREMAP.read_text(encoding="utf-8"))
        self.assertEqual(cfg["config-version"], 3)    # celle de squaremap 1.4.4 : pas de « mise à niveau » au démarrage
        s = cfg["settings"]
        self.assertEqual(s["language-file"], "lang-fr.yml")    # fourni par squaremap (locale/lang-fr.yml du jar)
        self.assertIs(s["update-checker"], False)
        self.assertEqual(s["internal-webserver"], {"enabled": True, "bind": "0.0.0.0", "port": 8080})
        self.assertEqual(s["render-progress-logging"], {"interval-seconds": 15})
        worlds = cfg["world-settings"]
        # Paper 26.3 : les mondes s'appellent par leur clé (dossiers squaremap minecraft_overworld, …)
        self.assertEqual(sorted(worlds), ["default", "minecraft:overworld", "minecraft:the_end", "minecraft:the_nether"])
        self.assertEqual([(worlds[w]["map"]["display-name"], worlds[w]["map"]["order"])
                          for w in ("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")],
                         [("Surface", 0), ("Nether", 1), ("End", 2)])
        nether = worlds["minecraft:the_nether"]["map"]
        self.assertIs(nether["iterate-up"], True)     # sous le plafond de bedrock
        self.assertLess(nether["max-height"], 128)

    @unittest.skipIf(yaml is None, "PyYAML nécessaire")
    def test_seuls_les_mondes_de_la_survie(self):
        """La carte est publique : un autre monde du serveur (le futur monde de mini-jeux, ou tout monde ajouté par un
        datapack) n'y apparaît pas. Vérifié sur le banc : avec une dimension de test « leqgtest:minijeux » en plus,
        /tiles/settings.json ne liste que Surface, Nether et End, et « squaremap fullrender leqgtest:minijeux » répond
        que la carte n'est pas activée pour ce monde."""
        worlds = yaml.safe_load(SQUAREMAP.read_text(encoding="utf-8"))["world-settings"]
        self.assertEqual(worlds["default"], {"map": {"enabled": False}})    # rien d'autre : le reste, par défaut
        for w in ("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"):
            self.assertIs(worlds[w]["map"]["enabled"], True, w)
        # le lecteur sans PyYAML de check-config.py lit les mêmes valeurs
        values = checkcfg.yaml_values(SQUAREMAP.read_text(encoding="utf-8"))
        self.assertEqual(values[("world-settings", "default", "map", "enabled")], "false")
        for w in ("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"):
            self.assertEqual(values[("world-settings", w, "map", "enabled")], "true", w)

    def test_lecteur_yaml_sur_le_fichier_reecrit_par_squaremap(self):
        """Au premier démarrage, squaremap réécrit le fichier (4 espaces, clés sans guillemets, listes) : le lecteur
        de check-config.py y retrouve les mêmes réglages, les éléments de liste mis de côté."""
        text = ("settings:\n    internal-webserver:\n        bind: 0.0.0.0\n        port: 25844\n"
                "    web-address: http://localhost:8080\n"
                "world-settings:\n    minecraft:overworld:\n        map:\n            enabled: true\n"
                "            display-name: Surface\n    default:\n        map:\n            enabled: false\n"
                "            visibility-limits:\n            -   type: world-border\n                enabled: 'false'\n"
                "        player-tracker:\n            enabled: true\n")
        values = checkcfg.yaml_values(text)
        self.assertEqual(values[("settings", "internal-webserver", "port")], "25844")
        self.assertEqual(values[("settings", "web-address")], "http://localhost:8080")
        self.assertEqual(values[("world-settings", "minecraft:overworld", "map", "enabled")], "true")
        self.assertEqual(values[("world-settings", "default", "map", "enabled")], "false")
        self.assertEqual(values[("world-settings", "default", "player-tracker", "enabled")], "true")
        self.assertNotIn(("world-settings", "default", "map", "visibility-limits", "enabled"), values)

    def test_chunky(self):
        text = CHUNKY.read_text(encoding="utf-8")
        for line in ("version: 2", "language: fr", "continue-on-restart: true", "silent: false",
                     "update-interval: 15"):
            self.assertRegex(text, rf"(?m)^{re.escape(line)}$")


class ControlesDeCheckConfig(unittest.TestCase):
    def run_on_copy(self, change):
        """check-config.py sur une copie de server/ et docs/ modifiée par change(copie) : (code, sortie)."""
        with tempfile.TemporaryDirectory() as d:
            copy = Path(d)
            for sub in ("server", "docs"):
                shutil.copytree(ROOT / sub, copy / sub)
            change(copy)
            old_root, checkcfg.ROOT = checkcfg.ROOT, copy
            try:
                out = io.StringIO()
                with contextlib.redirect_stdout(out):
                    rc = checkcfg.main()
            finally:
                checkcfg.ROOT = old_root
        return rc, out.getvalue()

    def edit_squaremap(self, old, new):
        def change(copy):
            f = copy / "server" / "pack" / "plugins" / "squaremap" / "config.yml"
            text = f.read_text(encoding="utf-8")
            self.assertIn(old, text)
            f.write_text(text.replace(old, new, 1), encoding="utf-8")
        return change

    def test_depot_coherent(self):
        rc, out = self.run_on_copy(lambda copy: None)
        self.assertEqual(rc, 0, out)
        self.assertIn("✔ pack : carte web sur le port 8080 (une seule ligne « port: »)", out)
        self.assertIn("✔ pack : carte web limitée aux trois mondes de la survie (Surface, Nether, End)", out)
        self.assertIn("✔ pack : Chunky en français, reprise après un redémarrage", out)

    def test_carte_de_tous_les_mondes_refusee(self):
        """Sans « enabled: false » par défaut, tout nouveau monde (mini-jeux…) serait sur la carte publique ; sans
        « enabled: true » pour un monde de la survie, il en disparaîtrait."""
        cases = [
            ("  default:\n    map:\n      enabled: false\n", "  default:\n    map:\n      enabled: true\n"),
            ("  default:\n    map:\n      enabled: false\n", ""),
            ("    map:\n      enabled: true\n      display-name: Surface\n", "    map:\n      display-name: Surface\n"),
            ("    map:\n      enabled: true\n      display-name: End\n", "    map:\n      enabled: false\n      display-name: End\n"),
        ]
        for old, new in cases:
            rc, out = self.run_on_copy(self.edit_squaremap(old, new))
            self.assertEqual(rc, 1, (old, new, out))
            self.assertIn("squaremap/config.yml doit avoir « enabled: false » sous world-settings → default → map", out)

    def test_seconde_ligne_port(self):
        rc, out = self.run_on_copy(self.edit_squaremap("    port: 8080\n", "    port: 8080\n    port: 8081\n"))
        self.assertEqual(rc, 1)
        self.assertIn("squaremap/config.yml doit avoir UNE ligne « port: »", out)

    def test_port_du_jeu_ou_du_vocal_refuse(self):
        for port in ("25565", "24454", "80"):
            rc, out = self.run_on_copy(self.edit_squaremap("    port: 8080\n", f"    port: {port}\n"))
            self.assertEqual(rc, 1, port)
            self.assertIn("squaremap/config.yml doit avoir UNE ligne « port: » avec un port libre", out)

    def test_carte_seulement_en_local_refusee(self):
        rc, out = self.run_on_copy(self.edit_squaremap("    bind: 0.0.0.0\n", "    bind: 127.0.0.1\n"))
        self.assertEqual(rc, 1)
        self.assertIn("squaremap/config.yml doit avoir « bind: 0.0.0.0 »", out)

    def test_reglages_absents(self):
        def remove(copy):
            (copy / "server" / "pack" / "plugins" / "squaremap" / "config.yml").unlink()
            (copy / "server" / "pack" / "plugins" / "Chunky" / "config.yml").unlink()
        rc, out = self.run_on_copy(remove)
        self.assertEqual(rc, 1)
        self.assertIn("pack : plugins/squaremap/config.yml manquant (carte web)", out)
        self.assertIn("pack : plugins/Chunky/config.yml manquant", out)
        self.assertIn("✘ 2 problèmes (", out)    # accord, jamais « problème(s) »

    def test_chunky_sans_reprise(self):
        def change(copy):
            f = copy / "server" / "pack" / "plugins" / "Chunky" / "config.yml"
            f.write_text(f.read_text(encoding="utf-8").replace("continue-on-restart: true", "continue-on-restart: false"),
                         encoding="utf-8")
        rc, out = self.run_on_copy(change)
        self.assertEqual(rc, 1)
        self.assertIn("Chunky/config.yml doit avoir « language: fr » et « continue-on-restart: true »", out)


@unittest.skipUnless(all(shutil.which(c) for c in ("bash", "git")), "bash et git sont nécessaires")
class VraiPack(unittest.TestCase):
    """build-pack.sh avec le VRAI server/pack (copie du dépôt, faux jar) : les réglages de la carte et de Chunky sont
    dans le zip, tels quels, notés dans leqg-pack.txt ; sans eux, le pack est refusé."""

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name) / "depot"
        (self.root / "scripts" / "lib").mkdir(parents=True)
        for script in ("build-pack.sh", "compare-packs.py", "lib/common.sh"):
            shutil.copy2(ROOT / "scripts" / script, self.root / "scripts" / script)
        shutil.copytree(PACK, self.root / "server" / "pack")
        (self.root / "plugin" / "target").mkdir(parents=True)
        (self.root / "plugin" / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0"><version>1.0.0</version></project>\n')
        (self.root / "plugin" / "target" / "LEQG-1.0.0.jar").write_bytes(b"PK faux jar")

    def tearDown(self):
        self._tmp.cleanup()

    def build(self):
        out = Path(self._tmp.name) / "p.zip"
        r = subprocess.run(["bash", str(self.root / "scripts" / "build-pack.sh"), "--skip-build", "--sans-maj", "--output", str(out)],
                           capture_output=True, text=True, timeout=120)
        return r, out

    def test_reglages_dans_le_pack(self):
        r, out = self.build()
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        with zipfile.ZipFile(out) as z:
            manifest = z.read("leqg-pack.txt").decode("utf-8")
            self.assertEqual(manifest.splitlines()[0], "LEQG — server pack")    # plus de « La Brume »
            for rel in ("plugins/squaremap/config.yml", "plugins/Chunky/config.yml"):
                data = (PACK / rel).read_bytes()
                self.assertEqual(z.read(rel), data, rel)
                self.assertIn(f"{hashlib.sha256(data).hexdigest()}  {rel}", manifest)
            jars = [n for n in z.namelist() if n.endswith(".jar")]
            self.assertEqual(jars, ["plugins/LEQG.jar"])     # squaremap et Chunky viennent de Modrinth, pas du pack

    def test_pack_sans_reglages_de_la_carte_refuse(self):
        (self.root / "server" / "pack" / "plugins" / "squaremap" / "config.yml").unlink()
        r, out = self.build()
        self.assertEqual(r.returncode, 1, r.stdout + r.stderr)
        self.assertIn("ERREUR : plugins/squaremap/config.yml manque dans le pack", r.stderr + r.stdout)
        self.assertFalse(out.exists())


if __name__ == "__main__":
    unittest.main()
