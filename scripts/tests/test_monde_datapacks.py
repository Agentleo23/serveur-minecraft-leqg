"""Tests hors ligne du jeu de datapacks du monde : tools/dev/monde-datapacks.py (lu par tools/dev/monde-verifier.sh)
et le refus de tools/dev/monde-banc.sh.

Le monde de LEQG naît avec Tectonic, Dungeons and Taverns et Towns and Towers (End de Minecraft). Rien de Stardust
Labs (Terralith, Structory, Nullscape, Incendium…) ni Terratonic : leur licence interdit tout usage dans un projet
fait avec une IA. Vérifié en jeu (Paper 26.3 build 264) : monde-verifier.sh « TOUT EST BON » sur un monde neuf.

Lancer :  python3 -m unittest discover -s scripts/tests -v
"""
from __future__ import annotations

import gzip
import importlib.util
import shutil
import struct
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
TOOL = ROOT / "tools" / "dev" / "monde-datapacks.py"
BANC = ROOT / "tools" / "dev" / "monde-banc.sh"
TROIS = ["vanilla", "file/Dungeons and Taverns v6.2.0.zip", "file/t_and_t-datapack-26.3.zip",
         "file/tectonic-datapack-3.0.29.zip", "paper"]
ZIPS = ["Dungeons and Taverns v6.2.0.zip", "t_and_t-datapack-26.3.zip", "tectonic-datapack-3.0.29.zip"]

spec = importlib.util.spec_from_file_location("monde_datapacks", TOOL)
md = importlib.util.module_from_spec(spec)
_keep, sys.dont_write_bytecode = sys.dont_write_bytecode, True    # pas de __pycache__ dans tools/dev
spec.loader.exec_module(md)
sys.dont_write_bytecode = _keep


def nbt_string(s: str) -> bytes:
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def level_dat(enabled: list[str]) -> bytes:
    """level.dat minimal (gzip) : { Data: { DataPacks: { Enabled: [..], Disabled: [] }, SpawnX: 0, LevelName: "world" } }"""
    def str_list(name: str, values: list[str]) -> bytes:
        return b"\x09" + nbt_string(name) + b"\x08" + struct.pack(">i", len(values)) + b"".join(map(nbt_string, values))
    packs = b"\x0a" + nbt_string("DataPacks") + str_list("Enabled", enabled) + str_list("Disabled", []) + b"\x00"
    data = (b"\x0a" + nbt_string("Data") + packs + b"\x03" + nbt_string("SpawnX") + struct.pack(">i", -768)
            + b"\x08" + nbt_string("LevelName") + nbt_string("world") + b"\x00")
    return gzip.compress(b"\x0a" + nbt_string("") + data + b"\x00")


class JeuDeDatapacks(unittest.TestCase):
    def run_tool(self, enabled: list[str], zips: list[str]):
        with tempfile.TemporaryDirectory() as d:
            world = Path(d) / "world"
            (world / "datapacks").mkdir(parents=True)
            (world / "level.dat").write_bytes(level_dat(enabled))
            for z in zips:
                (world / "datapacks" / z).write_bytes(b"PK")
            r = subprocess.run(["python3", "-I", str(TOOL), d], capture_output=True, text=True, timeout=30)
        return r.returncode, r.stdout

    def test_lecture_de_level_dat(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "level.dat"
            p.write_bytes(level_dat(TROIS))
            self.assertEqual(md.enabled_datapacks(p), TROIS)

    def test_les_trois_datapacks(self):
        code, out = self.run_tool(TROIS, ZIPS)
        self.assertEqual(code, 0, out)
        self.assertNotIn("ÉCHEC", out)
        for label in ("Tectonic (tectonic-datapack-3.0.29.zip)", "Dungeons and Taverns (Dungeons and Taverns v6.2.0.zip)",
                      "Towns and Towers (t_and_t-datapack-26.3.zip)"):
            self.assertIn(f"OK    datapack activé : {label}", out)

    def test_stardust_labs_refuse(self):
        """Terralith, Terratonic, Structory, Nullscape : refusés, activés ou simplement posés dans world/datapacks."""
        for name in ("Terralith_v2.6.5+26.3.zip", "terratonic-datapack-3.0.31.zip", "Structory_v1.3.18+26.3.zip",
                     "Nullscape_v2.0.1+26.3.zip", "Incendium_v6.0.0.zip"):
            code, out = self.run_tool(TROIS[:-1] + [f"file/{name}", "paper"], ZIPS + [name])
            self.assertEqual(code, 1, (name, out))
            self.assertIn("ÉCHEC aucun datapack de Stardust Labs ni Terratonic", out)
            self.assertIn(name, out)
        code, out = self.run_tool(TROIS, ZIPS + ["Terralith_v2.6.5+26.3.zip"])    # posé mais pas activé
        self.assertEqual(code, 1, out)
        self.assertIn("— trouvé : Terralith_v2.6.5+26.3.zip", out)

    def test_datapack_manquant_ou_en_plus(self):
        code, out = self.run_tool([e for e in TROIS if "tectonic" not in e], ZIPS[:2])
        self.assertEqual(code, 1, out)
        self.assertIn("ÉCHEC datapack activé : Tectonic (trouvé : aucun)", out)
        code, out = self.run_tool(TROIS[:-1] + ["file/autre.zip", "paper"], ZIPS + ["autre.zip"])
        self.assertEqual(code, 1, out)
        self.assertIn("ÉCHEC pas d'autre datapack que les trois du monde — en plus : autre.zip", out)
        code, out = self.run_tool(TROIS, ZIPS + ["oublie.zip"])     # posé après la création du monde : pas activé
        self.assertEqual(code, 1, out)
        self.assertIn("ÉCHEC chaque zip de world/datapacks est activé — pas activé : oublie.zip", out)

    def test_level_dat_illisible(self):
        with tempfile.TemporaryDirectory() as d:
            (Path(d) / "world").mkdir()
            (Path(d) / "world" / "level.dat").write_bytes(b"pas du gzip")
            r = subprocess.run(["python3", "-I", str(TOOL), d], capture_output=True, text=True, timeout=30)
        self.assertEqual(r.returncode, 2)
        self.assertIn("ÉCHEC level.dat illisible", r.stdout)


@unittest.skipUnless(shutil.which("bash"), "bash nécessaire")
class BancRefuseStardust(unittest.TestCase):
    def test_refus_avant_tout_demarrage(self):
        """monde-banc.sh refuse un dossier de datapacks qui contient un pack de Stardust Labs ou Terratonic, avant
        de créer le dossier du serveur ou de lancer Java."""
        with tempfile.TemporaryDirectory() as d:
            packs = Path(d) / "zips"
            packs.mkdir()
            for z in ZIPS + ["terratonic-datapack-3.0.31.zip"]:
                (packs / z).write_bytes(b"PK")
            srv = Path(d) / "srv"
            r = subprocess.run(["bash", str(BANC), str(srv), "25999", "26999", "--datapacks", str(packs)],
                               capture_output=True, text=True, timeout=30,
                               env={"PATH": "/usr/bin:/bin", "LEQG_TEST_CACHE": str(Path(d) / "cache-absent")})
            self.assertEqual(r.returncode, 2, r.stdout + r.stderr)
            self.assertIn("REFUSÉ : datapack interdit", r.stderr)
            self.assertIn("terratonic-datapack-3.0.31.zip", r.stderr)
            self.assertFalse(srv.exists())


if __name__ == "__main__":
    unittest.main()
