#!/usr/bin/env python3
"""Vérifie qu'aucune recette de l'établi (vanilla, datapacks) ne se fabrique avec la grille du talkie-walkie LEQG.

Usage : python3 -I tools/dev/recettes-conflits.py [--voix <voix.yml>] <source> [<source>...]
  source   un .jar ou un .zip : le jar du serveur (Paper : versions/<version>/paper-<version>.jar après un premier
           démarrage ; ou le jar de Mojang, même « bundler », dont le jar interne META-INF/versions/…/*.jar est lu),
           un datapack ; ou un dossier (par exemple world/datapacks, un datapack décompressé) : chaque
           data/<espace>/recipe/**.json et data/<espace>/tags/item/**.json y est lu, dans les .zip/.jar compris.
  --voix   la recette à vérifier (défaut : plugin/src/main/resources/voix.yml du dépôt) : radio.recette.forme et
           radio.recette.ingredients (objets comme STICK, tags comme "#minecraft:planks"). Il faut PyYAML.

Ce qui est cherché : une autre recette qui accepte la même grille que le talkie-walkie (n'importe où dans la grille,
et aussi en miroir, comme Minecraft compare les recettes façonnées) :
  • façonnée (crafting_shaped) : même taille une fois les lignes et colonnes vides retirées, et chaque case
    compatible (vide des deux côtés, ou un objet accepté par les deux), à l'endroit ou en miroir ;
  • sans forme (crafting_shapeless) et transmutation (crafting_transmute : objet + matière) : autant d'ingrédients
    que de cases, et chaque case associée à un ingrédient différent qui accepte un de ses objets ;
  • recettes spéciales (crafting_special_*, crafting_dye, crafting_imbue, crafting_decorated_pot…) : elles refusent
    tout objet qu'aucun de leurs ingrédients n'accepte ; si une case du talkie n'a rien en commun avec eux, la grille
    ne peut pas leur aller. Sinon : à vérifier à la main (signalé). La réparation (repair_item) demande deux objets
    abîmables du même type : jamais des bâtons ni des planches.
Les recettes des fours, du tailleur de pierre, de la table de forgeron et de l'alambic ne passent pas par l'établi.
Une recette d'un datapack qui remplace une recette vanilla (même nom) est vérifiée avec l'ancienne : on ne rate rien.

Code de sortie : 0 aucun conflit ; 1 conflit ou recette à vérifier à la main ; 2 erreur (rien lu, voix.yml…).
"""
from __future__ import annotations

import argparse
import io
import json
import re
import sys
import zipfile
from itertools import permutations
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
RECIPE = re.compile(r"(?:^|/)data/([^/]+)/recipes?/(.+)\.json$")
ITEM_TAG = re.compile(r"(?:^|/)data/([^/]+)/tags/items?/(.+)\.json$")
NESTED_JAR = re.compile(r"^META-INF/versions/.+\.jar$")
SHAPED = "minecraft:crafting_shaped"
SHAPELESS = "minecraft:crafting_shapeless"
TRANSMUTE = "minecraft:crafting_transmute"
REPAIR = "minecraft:crafting_special_repairitem"
NOT_INGREDIENTS = {"type", "result", "category", "group", "show_notification", "material_count",
                   "add_material_count_to_result"}


class Data:
    """Recettes et tags d'objets lus dans toutes les sources."""

    def __init__(self) -> None:
        self.recipes: list[tuple[str, str, dict]] = []   # (nom, source, json)
        self.tags: dict[str, set[str]] = {}               # "ns:chemin" → entrées brutes ("minecraft:x", "#ns:t")
        self.sources: list[tuple[str, int, int]] = []     # (source, recettes, tags)
        self.errors: list[str] = []

    def add_file(self, name: str, data: bytes, source: str, counts: list[int]) -> None:
        m = RECIPE.search(name)
        t = ITEM_TAG.search(name) if not m else None
        if not m and not t:
            return
        try:
            js = json.loads(data.decode("utf-8-sig"))
        except (UnicodeDecodeError, json.JSONDecodeError) as e:
            self.errors.append(f"{source} : {name} illisible ({e})")
            return
        if m:
            if isinstance(js, dict) and "type" in js:
                self.recipes.append((f"{m.group(1)}:{m.group(2)}", source, js))
                counts[0] += 1
        else:
            key = f"{t.group(1)}:{t.group(2)}"
            values = js.get("values", []) if isinstance(js, dict) else []
            entries = self.tags.setdefault(key, set())
            for v in values:
                v = v.get("id") if isinstance(v, dict) else v
                if isinstance(v, str):
                    entries.add(v)
            counts[1] += 1

    def add_zip(self, zf: zipfile.ZipFile, source: str) -> None:
        counts = [0, 0]
        nested = False
        for info in zf.infolist():
            if info.is_dir():
                continue
            if NESTED_JAR.match(info.filename):
                nested = True
                with zipfile.ZipFile(io.BytesIO(zf.read(info))) as inner:
                    self.add_zip(inner, f"{source}!{info.filename}")
                continue
            if RECIPE.search(info.filename) or ITEM_TAG.search(info.filename):
                self.add_file(info.filename, zf.read(info), source, counts)
        if not (nested and counts == [0, 0]):   # un « bundler » vide : seul son jar interne compte
            self.sources.append((source, counts[0], counts[1]))

    def add_path(self, path: Path) -> None:
        if path.is_dir():
            counts = [0, 0]
            for p in sorted(path.rglob("*")):
                if not p.is_file():
                    continue
                if p.suffix in (".zip", ".jar"):
                    self.add_path(p)
                else:
                    self.add_file(p.relative_to(path).as_posix(), p.read_bytes(), str(path), counts)
            if counts != [0, 0]:
                self.sources.append((str(path), counts[0], counts[1]))
        elif path.suffix in (".zip", ".jar"):
            try:
                with zipfile.ZipFile(path) as zf:
                    self.add_zip(zf, str(path))
            except zipfile.BadZipFile as e:
                self.errors.append(f"{path} : archive illisible ({e})")
        else:
            self.errors.append(f"{path} : ni dossier, ni .zip, ni .jar")

    def tag_items(self, key: str, seen: frozenset = frozenset()) -> set[str]:
        """Objets d'un tag, tags inclus suivis (une entrée vers un tag absent ne donne rien)."""
        if key in seen:
            return set()
        out: set[str] = set()
        for e in self.tags.get(key, ()):
            out |= self.tag_items(e[1:], seen | {key}) if e.startswith("#") else {e}
        return out

    def ingredient(self, value) -> set[str] | None:
        """Objets acceptés par un ingrédient (26.x : "id", "#tag" ou liste ; ancien format {"item"} / {"tag"}).
        None : format inconnu (signalé)."""
        if isinstance(value, str):
            return self.tag_items(value[1:]) if value.startswith("#") else {value}
        if isinstance(value, list):
            out: set[str] = set()
            for v in value:
                items = self.ingredient(v)
                if items is None:
                    return None
                out |= items
            return out
        if isinstance(value, dict):
            if "item" in value and isinstance(value["item"], str):
                return {value["item"]}
            if "tag" in value and isinstance(value["tag"], str):
                return self.tag_items(value["tag"])
            if "id" in value and isinstance(value["id"], str):
                return {value["id"]}
        return None


def trim(pattern: list[str]) -> list[str]:
    """Forme sans lignes ni colonnes vides au bord, lignes de même longueur (comme Minecraft la compare)."""
    rows = [r for r in pattern]
    width = max((len(r) for r in rows), default=0)
    rows = [r.ljust(width) for r in rows]
    cells = [(y, x) for y, r in enumerate(rows) for x, c in enumerate(r) if c != " "]
    if not cells:
        return []
    top, bottom = min(y for y, _ in cells), max(y for y, _ in cells)
    left, right = min(x for _, x in cells), max(x for _, x in cells)
    return [r[left:right + 1] for r in rows[top:bottom + 1]]


def grid(pattern: list[str], key: dict[str, set[str]]) -> list[list[set[str] | None]]:
    return [[None if c == " " else key.get(c, set()) for c in row] for row in trim(pattern)]


def mirror(g):
    return [list(reversed(row)) for row in g]


def compatible(a, b) -> bool:
    """Les deux grilles (taillées) acceptent-elles une même grille d'objets ?"""
    if len(a) != len(b) or (a and len(a[0]) != len(b[0])):
        return False
    for ra, rb in zip(a, b):
        for ca, cb in zip(ra, rb):
            if (ca is None) != (cb is None):
                return False
            if ca is not None and not (ca & cb):
                return False
    return True


def matching(cells: list[set[str]], ingredients: list[set[str]]) -> bool:
    """Chaque case associée à un ingrédient différent qui accepte un de ses objets (petites tailles : permutations)."""
    if len(cells) != len(ingredients):
        return False
    return any(all(c & ingredients[i] for c, i in zip(cells, perm)) for perm in permutations(range(len(cells))))


def count(n: int, singular: str, plural: str) -> str:
    """« 0 recette », « 1 recette », « 2 recettes » (accord français : pluriel à partir de 2)."""
    return f"{n} {plural if n >= 2 else singular}"


def describe_set(items: set[str], limit: int = 4) -> str:
    names = sorted(i.removeprefix("minecraft:") for i in items)
    return ", ".join(names[:limit]) + (f"… ({len(names)})" if len(names) > limit else "")


def load_talkie(voix: Path, data: Data) -> tuple[list[str], dict[str, set[str]], dict[str, str]]:
    try:
        import yaml  # type: ignore
    except ImportError:
        raise SystemExit("ERREUR : PyYAML est nécessaire pour lire voix.yml (pip install pyyaml).")
    cfg = yaml.safe_load(voix.read_text(encoding="utf-8")) or {}
    recette = (cfg.get("radio") or {}).get("recette") or {}
    shape = recette.get("forme")
    ingredients = recette.get("ingredients")
    if not isinstance(shape, list) or not isinstance(ingredients, dict):
        raise SystemExit(f"ERREUR : {voix} : radio.recette.forme ou radio.recette.ingredients introuvable.")
    key: dict[str, set[str]] = {}
    raw: dict[str, str] = {}
    for letter, value in ingredients.items():
        v = str(value).strip() if value is not None else ""
        if v.startswith("#"):
            tag = v[1:].lower()
            tag = tag if ":" in tag else "minecraft:" + tag
            key[str(letter)] = data.tag_items(tag)
            raw[str(letter)] = "#" + tag
        else:
            item = v.lower().removeprefix("minecraft:")
            key[str(letter)] = {"minecraft:" + item}
            raw[str(letter)] = "minecraft:" + item
    return [str(r) for r in shape], key, raw


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--voix", type=Path, default=ROOT / "plugin" / "src" / "main" / "resources" / "voix.yml")
    ap.add_argument("sources", nargs="+", type=Path)
    args = ap.parse_args()

    data = Data()
    for s in args.sources:
        if not s.exists():
            print(f"ERREUR : {s} introuvable", file=sys.stderr)
            return 2
        data.add_path(s)
    for e in data.errors:
        print(f"⚠ {e}")
    if not data.recipes:
        print("ERREUR : aucune recette lue (le jar du serveur est-il dans les sources ?)", file=sys.stderr)
        return 2
    shape, key, raw = load_talkie(args.voix, data)
    talkie = grid(shape, key)
    letters = sorted({c for row in trim(shape) for c in row if c != " "})
    empty = [c for c in letters if not key.get(c)]
    if not talkie or empty:
        print(f"ERREUR : recette du talkie-walkie vide ou ingrédient sans objet connu ({', '.join(empty)})", file=sys.stderr)
        return 2
    cells = [c for row in talkie for c in row if c is not None]

    print("Talkie-walkie : forme " + " / ".join(f"« {r} »" for r in trim(shape))
          + f" ({len(talkie[0])} × {len(talkie)}) — "
          + " ; ".join(f"{c} = {raw[c]} ({count(len(key[c]), 'objet', 'objets')})" for c in letters))
    print("Sources lues :")
    for src, n_rec, n_tag in data.sources:
        print(f"  {src} : {count(n_rec, 'recette', 'recettes')}, {count(n_tag, 'tag', 'tags')} d'objets")

    conflicts: list[str] = []
    manual: list[str] = []
    near: list[str] = []
    stats = {"shaped": 0, "shapeless": 0, "transmute": 0, "special": 0, "other": 0}
    for name, src, js in sorted(data.recipes, key=lambda r: r[0]):
        rtype = str(js.get("type", ""))
        if not rtype.startswith("minecraft:crafting"):
            stats["other"] += 1
            continue
        where = f"{name} ({src.rsplit('/', 1)[-1]})"
        if rtype == SHAPED:
            stats["shaped"] += 1
            pattern = js.get("pattern")
            rkey = {}
            bad = not isinstance(pattern, list)
            for k, v in (js.get("key") or {}).items():
                items = data.ingredient(v)
                if items is None:
                    bad = True
                rkey[k] = items or set()
            if bad:
                manual.append(f"{where} : recette façonnée au format inconnu")
                continue
            g = grid([str(p) for p in pattern], rkey)
            if compatible(talkie, g) or compatible(mirror(talkie), g):
                conflicts.append(f"{where} : façonnée {pattern} accepte la même grille")
            elif g and len(g) == len(talkie) and len(g[0]) == len(talkie[0]):
                same = [cb for row in g for cb in row]
                near.append(f"{name} " + " / ".join(
                    describe_set(c) if c is not None else "vide" for c in same))
        elif rtype in (SHAPELESS, TRANSMUTE):
            stats["shapeless" if rtype == SHAPELESS else "transmute"] += 1
            values = js.get("ingredients") if rtype == SHAPELESS else [js.get("input"), js.get("material")]
            if not isinstance(values, list):
                manual.append(f"{where} : ingrédients au format inconnu")
                continue
            ings = [data.ingredient(v) for v in values]
            if any(i is None for i in ings):
                manual.append(f"{where} : ingrédient au format inconnu")
                continue
            if matching(cells, ings):
                conflicts.append(f"{where} : {rtype.removeprefix('minecraft:')} avec {len(ings)} ingrédients compatibles")
        elif rtype == REPAIR:
            stats["special"] += 1   # deux objets abîmables du même type : ni bâton ni planche
        else:
            stats["special"] += 1
            accepted: set[str] = set()
            unknown = False
            for field, v in js.items():
                if field in NOT_INGREDIENTS:
                    continue
                if isinstance(v, dict) and all(isinstance(x, (str, list)) for x in v.values()):
                    values = list(v.values())   # ex. firework_star : "shapes": { "burst": …, … }
                else:
                    values = [v]
                for one in values:
                    items = data.ingredient(one)
                    if items is None:
                        unknown = True
                    else:
                        accepted |= items
            if unknown:
                manual.append(f"{where} : {rtype} avec un ingrédient au format inconnu")
            elif all(c & accepted for c in cells):
                manual.append(f"{where} : {rtype} accepte les objets du talkie-walkie (règle codée : à vérifier à la main)")

    n_craft = stats["shaped"] + stats["shapeless"] + stats["transmute"] + stats["special"]
    print(f"Recettes de l'établi examinées : {n_craft} ({count(stats['shaped'], 'façonnée', 'façonnées')}, "
          f"{stats['shapeless']} sans forme, {count(stats['transmute'], 'transmutation', 'transmutations')}, "
          f"{count(stats['special'], 'spéciale', 'spéciales')}) ; {count(stats['other'], 'autre', 'autres')} (fours, "
          "tailleur de pierre, forge, alambic), sans rapport avec l'établi.")
    if near:
        print(f"Même taille que le talkie-walkie, mais une case au moins incompatible ({len(near)}) :")
        for n in near:
            print(f"  · {n}")
    for c in conflicts:
        print(f"✘ CONFLIT : {c}")
    for m in manual:
        print(f"⚠ À VÉRIFIER : {m}")
    if conflicts or manual:
        print(f"✘ {count(len(conflicts), 'conflit', 'conflits')}, {count(len(manual), 'recette', 'recettes')}"
              " à vérifier à la main.")
        return 1
    print("✔ Aucune autre recette de l'établi ne se fabrique avec la grille du talkie-walkie (à l'endroit ni en miroir).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
