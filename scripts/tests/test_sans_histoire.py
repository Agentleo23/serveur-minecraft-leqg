"""Tests hors ligne : plus aucun reste de l'histoire « La Brume » (abandonnée pour « LEQG — Survie ») dans ce que le
propriétaire, les joueurs et l'hébergement Docker reçoivent : fichiers du server pack (copiés tels quels sur le
serveur), description du pack (leqg-pack.txt, écrite par build-pack.sh), pack joueur (client/modpack.json) et
réglages Docker (server/leqg.env, docker-compose.yml, server/README.md).

Lancer :  python3 -m unittest discover -s scripts/tests -v
"""
from __future__ import annotations

import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
PACK = ROOT / "server" / "pack"
# Mots de l'histoire : son nom, ses lieux, ses objets, ses étapes.
HISTOIRE = re.compile(r"Brume|Valbrume|Sanctuaire|Cœur|Coeur|Éveillé|Eveillé|chapitre|Lueur|offrande|Terres Brûlées")
AUTRES = ["scripts/build-pack.sh", "client/modpack.json", "server/leqg.env", "server/docker-compose.yml",
          "server/README.md"]


class SansHistoire(unittest.TestCase):
    def assert_sans_histoire(self, path: Path):
        for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
            self.assertIsNone(HISTOIRE.search(line), f"{path.relative_to(ROOT)}:{n} : {line.strip()}")

    def test_fichiers_du_pack(self):
        files = [p for p in PACK.rglob("*") if p.is_file() and p.suffix in (".yml", ".properties", ".sh", ".txt")]
        self.assertGreaterEqual(len(files), 8, files)    # GravesX (3), vocal (2), carte, Chunky, sauvegarde (2)
        for p in files:
            self.assert_sans_histoire(p)

    def test_description_du_pack_et_hebergement(self):
        for rel in AUTRES:
            self.assert_sans_histoire(ROOT / rel)
        # la première ligne de leqg-pack.txt, que le propriétaire envoie sur le serveur (guide, mise à jour)
        self.assertIn('    "LEQG — server pack",\n', (ROOT / "scripts" / "build-pack.sh").read_text(encoding="utf-8"))

    def test_nom_du_pack_joueur(self):
        """Nom de l'instance dans Modrinth App et du serveur dans « Multijoueur » (servers.dat) : « LEQG », le même
        pour la survie et, plus tard, les mini-jeux."""
        cfg = json.loads((ROOT / "client" / "modpack.json").read_text(encoding="utf-8"))
        self.assertEqual(cfg["name"], "LEQG")
        self.assertEqual(cfg["server"]["name"], "LEQG")
        self.assertTrue(cfg["summary"].endswith("pour rejoindre le serveur LEQG."), cfg["summary"])

    def test_chemin_docker_signale_pas_a_jour(self):
        """Le chemin Docker / Jelastic n'installe ni les datapacks ni Chunky ni squaremap : il le dit en tête."""
        for rel in ("server/leqg.env", "server/docker-compose.yml", "server/README.md"):
            head = "\n".join((ROOT / rel).read_text(encoding="utf-8").splitlines()[:12])
            self.assertRegex(head, r"(?is)pas à jour.*LEQG — Survie.*DEPLOIEMENT-MINESTRATOR\.md", rel)


if __name__ == "__main__":
    unittest.main()
