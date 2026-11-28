"""tools/dev/recettes-conflits.py : la vérification des recettes qui pourraient prendre la grille du talkie-walkie.

Lancer :  python3 -m unittest discover -s scripts/tests -v
Faux « jar du serveur » et faux datapacks écrits dans un dossier temporaire : le script doit trouver chaque conflit
(recette façonnée à l'endroit ou en miroir, sans forme, transmutation, spéciale à vérifier) et aucun faux.
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent.parent
spec = importlib.util.spec_from_file_location("recettes_conflits", REPO / "tools" / "dev" / "recettes-conflits.py")
rc = importlib.util.module_from_spec(spec)
_bytecode = sys.dont_write_bytecode
sys.dont_write_bytecode = True   # pas de tools/dev/__pycache__ dans le dépôt
try:
    spec.loader.exec_module(rc)
finally:
    sys.dont_write_bytecode = _bytecode

PLANKS = {"values": ["minecraft:oak_planks", "minecraft:spruce_planks"]}
VOIX = """radio:
  recette:
    forme: ["B", "P"]
    ingredients:
      B: STICK
      P: "#minecraft:planks"
"""
# recettes « vanilla » sans rapport : même taille mais une case incompatible, ou autre taille
HARMLESS = {
    "torch": {"type": "minecraft:crafting_shaped", "pattern": ["X", "#"],
              "key": {"X": ["minecraft:coal", "minecraft:charcoal"], "#": "minecraft:stick"}, "result": {"id": "minecraft:torch"}},
    "stick": {"type": "minecraft:crafting_shaped", "pattern": ["#", "#"], "key": {"#": "#minecraft:planks"},
              "result": {"id": "minecraft:stick", "count": 4}},
    "tripwire_hook": {"type": "minecraft:crafting_shaped", "pattern": ["I", "S", "#"],
                      "key": {"I": "minecraft:iron_ingot", "S": "minecraft:stick", "#": "#minecraft:planks"},
                      "result": {"id": "minecraft:tripwire_hook"}},
    "button": {"type": "minecraft:crafting_shapeless", "ingredients": ["#minecraft:planks"], "result": {"id": "minecraft:oak_button"}},
    "repair_item": {"type": "minecraft:crafting_special_repairitem"},
    "firework_rocket": {"type": "minecraft:crafting_special_firework_rocket", "fuel": "minecraft:gunpowder",
                        "shell": "minecraft:paper", "star": "minecraft:firework_star", "result": {"id": "minecraft:firework_rocket"}},
    "furnace_thing": {"type": "minecraft:smelting", "ingredient": "minecraft:stick", "result": {"id": "minecraft:charcoal"}},
}


def write_zip(path: Path, files: dict[str, object]) -> Path:
    with zipfile.ZipFile(path, "w") as z:
        for name, content in files.items():
            z.writestr(name, content if isinstance(content, (bytes, str)) else json.dumps(content))
    return path


class RecettesConflitsTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.d = Path(self.tmp.name)
        (self.d / "voix.yml").write_text(VOIX, encoding="utf-8")
        inner = io.BytesIO()
        with zipfile.ZipFile(inner, "w") as z:
            z.writestr("data/minecraft/tags/item/planks.json", json.dumps(PLANKS))
            for name, recipe in HARMLESS.items():
                z.writestr(f"data/minecraft/recipe/{name}.json", json.dumps(recipe))
        # comme le jar de Mojang : un « bundler » qui contient le vrai jar
        self.server = write_zip(self.d / "serveur.jar", {"META-INF/versions/26.3/server-26.3.jar": inner.getvalue()})

    def tearDown(self):
        self.tmp.cleanup()

    def run_script(self, *sources: Path) -> tuple[int, str]:
        out = io.StringIO()
        argv = ["recettes-conflits.py", "--voix", str(self.d / "voix.yml"), *map(str, sources)]
        old = sys.argv
        sys.argv = argv
        try:
            with contextlib.redirect_stdout(out), contextlib.redirect_stderr(out):
                code = rc.main()
        finally:
            sys.argv = old
        return code, out.getvalue()

    def pack(self, name: str, recipes: dict[str, object], tags: dict[str, object] | None = None) -> Path:
        files = {f"data/testpack/recipe/{k}.json": v for k, v in recipes.items()}
        for k, v in (tags or {}).items():
            files[f"data/testpack/tags/item/{k}.json"] = v
        return write_zip(self.d / name, files)

    def test_vanilla_sans_conflit(self):
        code, out = self.run_script(self.server)
        self.assertEqual(code, 0, out)
        self.assertIn("B = minecraft:stick (1 objet) ; P = #minecraft:planks (2 objets)", out)
        self.assertIn("server-26.3.jar : 7 recettes, 1 tag d'objets", out)
        self.assertIn("minecraft:torch charcoal, coal / stick", out)    # même taille, case du haut incompatible
        self.assertIn("minecraft:stick oak_planks, spruce_planks / oak_planks, spruce_planks", out)
        self.assertIn("; 1 autre (fours", out)
        self.assertIn("✔ Aucune autre recette", out)

    def test_conflits_trouves(self):
        cases = {
            # façonnée : la même grille, avec un objet du tag
            "faconnee": {"type": "minecraft:crafting_shaped", "pattern": [" A", " B"],
                         "key": {"A": "minecraft:stick", "B": "minecraft:spruce_planks"}, "result": {"id": "x:y"}},
            # sans forme : bâton + planche
            "sans_forme": {"type": "minecraft:crafting_shapeless", "ingredients": ["#minecraft:planks", "minecraft:stick"],
                           "result": {"id": "x:y"}},
            # transmutation : objet + matière
            "transmutation": {"type": "minecraft:crafting_transmute", "input": "minecraft:stick",
                              "material": {"tag": "minecraft:planks"}, "result": "x:y"},
        }
        code, out = self.run_script(self.server, self.pack("conflits.zip", cases))
        self.assertEqual(code, 1, out)
        for name in cases:
            self.assertIn(f"✘ CONFLIT : testpack:{name} (conflits.zip)", out)
        self.assertIn("✘ 3 conflits, 0 recette à vérifier à la main.", out)

    def test_miroir_et_tags_de_datapack(self):
        # talkie en diagonale (2 × 2) : une recette dessinée dans l'autre sens le prend aussi, en miroir
        (self.d / "voix.yml").write_text("""radio:
  recette:
    forme: ["B ", " P"]
    ingredients: { B: minecraft:stick, P: "#planks" }
""", encoding="utf-8")
        miroir = {"type": "minecraft:crafting_shaped", "pattern": [" S", "W "],
                  "key": {"S": "#testpack:batons", "W": "minecraft:oak_planks"}, "result": {"id": "x:y"}}
        code, out = self.run_script(self.server, self.pack("miroir.zip", {"miroir": miroir},
                                                           {"batons": {"values": ["#testpack:autres", "minecraft:stick"]},
                                                            "autres": {"values": ["minecraft:bamboo"]}}))
        self.assertEqual(code, 1, out)
        self.assertIn("✘ CONFLIT : testpack:miroir (miroir.zip)", out)

    def test_speciale_a_verifier_et_format_inconnu(self):
        cases = {
            "speciale": {"type": "minecraft:crafting_special_truc", "a": "minecraft:stick", "b": "#minecraft:planks",
                         "result": {"id": "x:y"}},
            "speciale_sans_rapport": {"type": "minecraft:crafting_dye", "target": "minecraft:leather_boots",
                                      "dye": "minecraft:red_dye", "result": {"id": "x:y"}},
            "inconnue": {"type": "minecraft:crafting_shapeless", "ingredients": [{"fabric:type": "custom"}],
                         "result": {"id": "x:y"}},
        }
        code, out = self.run_script(self.server, self.pack("speciales.zip", cases))
        self.assertEqual(code, 1, out)
        self.assertIn("⚠ À VÉRIFIER : testpack:speciale (speciales.zip) : minecraft:crafting_special_truc accepte", out)
        self.assertIn("⚠ À VÉRIFIER : testpack:inconnue (speciales.zip) : ingrédient au format inconnu", out)
        flagged = [line for line in out.splitlines() if line.startswith(("✘", "⚠"))]
        self.assertFalse(any("speciale_sans_rapport" in line for line in flagged), flagged)
        self.assertIn("✘ 0 conflit, 2 recettes à vérifier à la main.", out)

    def test_dossier_de_datapacks_et_erreurs(self):
        datapacks = self.d / "world" / "datapacks"
        datapacks.mkdir(parents=True)
        self.pack("world/datapacks/vide.zip", {})
        code, out = self.run_script(self.server, datapacks)
        self.assertEqual(code, 0, out)
        self.assertIn("vide.zip : 0 recette, 0 tag d'objets", out)
        code, out = self.run_script(self.d / "absent.zip")
        self.assertEqual(code, 2, out)
        # sans le jar du serveur, le tag des planches est inconnu : rien ne peut être vérifié
        code, out = self.run_script(self.pack("seul.zip", {"x": HARMLESS["torch"]}))
        self.assertEqual(code, 2, out)
        self.assertIn("ingrédient sans objet connu (P)", out)


if __name__ == "__main__":
    unittest.main()
