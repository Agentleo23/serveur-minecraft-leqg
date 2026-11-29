"""tools/dev/minijeux-nbt.py : la comparaison champ par champ des copies NBT d'un joueur (banc des mini-jeux).

Lancer :  python3 -m unittest discover -s scripts/tests -v
Le livre de recettes est un ensemble que Minecraft écrit dans un ordre qui change d'un démarrage à l'autre : il doit
être comparé sans tenir compte de l'ordre, mais une recette en plus ou en moins reste une différence. Les inventaires
sont comparés case par case (Slot), pas dans l'ordre de la liste.
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent.parent
spec = importlib.util.spec_from_file_location("minijeux_nbt", REPO / "tools" / "dev" / "minijeux-nbt.py")
nbt = importlib.util.module_from_spec(spec)
_bytecode = sys.dont_write_bytecode
sys.dont_write_bytecode = True   # pas de tools/dev/__pycache__ dans le dépôt
try:
    spec.loader.exec_module(nbt)
finally:
    sys.dont_write_bytecode = _bytecode


def i(v):
    return {"__int__": "b", "v": v}


class FlatTest(unittest.TestCase):

    def test_livre_de_recettes_compare_comme_un_ensemble(self):
        a = nbt.flat({"recipeBook": {"recipes": ["minecraft:chest", "leqg:talkie_walkie", "minecraft:campfire"]}})
        b = nbt.flat({"recipeBook": {"recipes": ["minecraft:campfire", "minecraft:chest", "leqg:talkie_walkie"]}})
        self.assertEqual(a, b)
        c = nbt.flat({"recipeBook": {"recipes": ["minecraft:campfire", "minecraft:chest"]}})
        self.assertNotEqual(a, c, "une recette perdue reste une différence")
        self.assertIn("recipeBook.recipes[leqg:talkie_walkie]", a)
        self.assertEqual({"recipeBook.recipes": "[]"}, nbt.flat({"recipeBook": {"recipes": []}}))

    def test_autres_listes_dans_l_ordre_et_inventaire_par_case(self):
        a = nbt.flat({"Pos": [1, 2, 3]})
        b = nbt.flat({"Pos": [3, 2, 1]})
        self.assertNotEqual(a, b, "une liste ordinaire garde son ordre")
        inv1 = nbt.flat({"Inventory": [{"Slot": i(0), "id": "minecraft:dirt"}, {"Slot": i(5), "id": "minecraft:stone"}]})
        inv2 = nbt.flat({"Inventory": [{"Slot": i(5), "id": "minecraft:stone"}, {"Slot": i(0), "id": "minecraft:dirt"}]})
        self.assertEqual(inv1, inv2)

    def test_attribut_lu_par_l_api_a_sa_valeur_d_origine(self):
        def f(v):
            return {"__float__": "d", "v": v}
        avant = nbt.flat({"attributes": [{"id": "minecraft:armor", "base": f(0.0)}]})
        apres = nbt.flat({"attributes": [{"id": "minecraft:armor", "base": f(0.0)},
                                         {"id": "minecraft:gravity", "base": f(0.08)},
                                         {"id": "minecraft:scale", "base": f(1.0)}]})
        self.assertEqual({"attributes[minecraft:gravity].base", "attributes[minecraft:gravity].id",
                          "attributes[minecraft:scale].base", "attributes[minecraft:scale].id"},
                         nbt.attributs_a_l_origine(avant, apres))
        # une autre valeur, ou un modificateur : une vraie différence
        grand = nbt.flat({"attributes": [{"id": "minecraft:armor", "base": f(0.0)}, {"id": "minecraft:scale", "base": f(2.0)}]})
        self.assertEqual(set(), nbt.attributs_a_l_origine(avant, grand))
        mod = nbt.flat({"attributes": [{"id": "minecraft:armor", "base": f(0.0)},
                                       {"id": "minecraft:scale", "base": f(1.0), "modifiers": [{"id": "x:y", "amount": f(1.0)}]}]})
        self.assertEqual(set(), nbt.attributs_a_l_origine(avant, mod))

    def test_diff_en_ligne_de_commande(self):
        with tempfile.TemporaryDirectory() as d:
            pa = Path(d, "a.json")
            pb = Path(d, "b.json")
            pa.write_text(json.dumps({"recipeBook": {"recipes": ["x:a", "x:b"]}, "Motion": [0, 1, 0], "XpLevel": 3}))
            pb.write_text(json.dumps({"recipeBook": {"recipes": ["x:b", "x:a"]}, "Motion": [0, 0, 0], "XpLevel": 3}))
            out = io.StringIO()
            sys.argv = ["minijeux-nbt.py", "diff", str(pa), str(pb), "--ignore-defaut"]
            with contextlib.redirect_stdout(out):
                code = nbt.main()
            self.assertEqual(0, code, out.getvalue())
            self.assertIn("0 différence", out.getvalue())
            pb.write_text(json.dumps({"recipeBook": {"recipes": ["x:b"]}, "Motion": [0, 0, 0], "XpLevel": 4}))
            out = io.StringIO()
            with contextlib.redirect_stdout(out):
                code = nbt.main()
            self.assertEqual(1, code)
            self.assertIn("- recipeBook.recipes[x:a] = true", out.getvalue())
            self.assertIn("≠ XpLevel : 3 → 4", out.getvalue())
            self.assertIn("2 différences", out.getvalue())


if __name__ == "__main__":
    unittest.main()
