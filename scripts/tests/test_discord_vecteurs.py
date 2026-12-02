"""Le protocole LEQG ↔ bot Discord (docs/dev/DISCORD.md § 2.3) : les vecteurs communs sont les mêmes dans le plugin
(joués par JUnit) et dans tools/dev/discord (la copie pour le bot, jouée par node --test), et ne contiennent que le
secret de TEST.

Lancer :  python3 -m unittest discover -s scripts/tests -v
"""
from __future__ import annotations

import base64
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
PLUGIN = ROOT / "plugin" / "src" / "test" / "resources" / "vecteurs-discord-v1.json"
BOT = ROOT / "tools" / "dev" / "discord" / "vecteurs-discord-v1.json"


class VecteursDiscord(unittest.TestCase):
    def test_deux_copies_identiques(self):
        self.assertTrue(PLUGIN.is_file(), PLUGIN)
        self.assertTrue(BOT.is_file(), BOT)
        self.assertEqual(PLUGIN.read_bytes(), BOT.read_bytes(), "relancer node tools/dev/discord/vecteurs.js")

    def test_secret_de_test(self):
        v = json.loads(BOT.read_text(encoding="utf-8"))
        secret = base64.urlsafe_b64decode(v["secret"] + "=" * (-len(v["secret"]) % 4))
        self.assertEqual(bytes(range(0x10, 0x30)), secret, "le secret des vecteurs est le secret de TEST fixe")
        self.assertGreaterEqual(len(v["requetes"]), 3)
        self.assertGreaterEqual(len(v["reponses"]), 2)
        self.assertGreaterEqual(len(v["refusees"]), 10)

    def test_modele_discord_sans_secret(self):
        modele = (ROOT / "plugin" / "src" / "main" / "resources" / "discord.yml").read_text(encoding="utf-8")
        self.assertIn("actif: false", modele)
        self.assertIn("port: 0", modele)
        self.assertNotIn("secret:", modele)


if __name__ == "__main__":
    unittest.main()
