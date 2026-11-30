#!/usr/bin/env python3
"""Copies NBT d'un joueur pour le banc des mini-jeux, et comparaison champ par champ.

« dump » enregistre les joueurs (RCON « save-all flush ») puis lit le fichier COMPLET du joueur,
world/players/data/<uuid>.dat (NBT binaire compressé) : contrairement à « data get entity », dont la réponse est
abrégée (« [{... ») dès qu'elle est longue, rien n'est tronqué.

Usage :
  minijeux-nbt.py dump --port 25781 [--password test] --dir <dossier-serveur> <joueur> <sortie.json>
  minijeux-nbt.py diff <avant.json> <apres.json> [--ignore CLE ...] [--ignore-defaut]
  minijeux-nbt.py get <fichier.json> <chemin.pointé>       (ex. Inventory, EnderItems, Dimension)

« diff » compare TOUTES les clés (une nouvelle clé de Minecraft 26.x apparaît donc comme une différence), sauf
celles de --ignore ; --ignore-defaut ajoute la liste des clés qui changent forcément d'une seconde à l'autre (mouvement,
temps de jeu interne…) ou que le passage change exprès (marqueur « rendu » dans BukkitValues, mode de jeu précédent).
Code de sortie de diff : 0 = identiques, 1 = différences (listées).
"""
from __future__ import annotations

import argparse
import gzip
import json
import re
import struct
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent

# Ce qui change forcément entre deux relevés du même joueur immobile, ou que le passage change exprès.
VOLATILE = {
    "Motion", "FallDistance", "fall_distance", "OnGround", "HurtTime", "HurtByTimestamp", "DeathTime", "Brain",
    "foodTickTimer", "Paper", "bukkit", "Bukkit.updateLevel", "previousPlayerGameType",
    "current_impulse_context_reset_grace_time", "ignore_fall_damage_from_current_explosion",
    "spawn_extra_particles_on_fall", "current_explosion_impact_pos", "UUID", "Spigot.ticksLived",
    # le point d'impact de la dernière explosion subie (ServerPlayer.currentExplosionImpactPos, comme les champs
    # « impulse » ci-dessus) : une TNT du BedWars le pose, Minecraft l'efface tout seul à la chute suivante
    # (trackStartFallingPosition) ; il ne sert qu'au déclencheur de progrès « chute après une explosion »
    "last_explosion_impact_pos",
    # le marqueur « dernière session rendue » est posé exprès au retour (le reste de BukkitValues est comparé à part)
    "BukkitValues.leqg:minijeux_rendu",
}


class Parser:
    """Lecteur de SNBT (le texte de « data get entity ») vers des valeurs Python (dict, list, str, nombres)."""

    def __init__(self, s: str):
        self.s = s
        self.i = 0

    def ws(self):
        while self.i < len(self.s) and self.s[self.i] in " \t\r\n":
            self.i += 1

    def peek(self) -> str:
        self.ws()
        return self.s[self.i] if self.i < len(self.s) else ""

    def eat(self, c: str):
        self.ws()
        if self.s[self.i] != c:
            raise ValueError(f"attendu {c!r} à {self.i} : {self.s[self.i:self.i + 40]!r}")
        self.i += 1

    def value(self):
        c = self.peek()
        if c == "{":
            return self.compound()
        if c == "[":
            return self.list()
        if c in "\"'":
            return self.string()
        return self.scalar()

    def compound(self):
        self.eat("{")
        out = {}
        if self.peek() == "}":
            self.i += 1
            return out
        while True:
            k = self.string() if self.peek() in "\"'" else self.bare()
            self.eat(":")
            out[k] = self.value()
            if self.peek() == ",":
                self.i += 1
                continue
            self.eat("}")
            return out

    def list(self):
        self.eat("[")
        self.ws()
        m = re.match(r"([BIL]);", self.s[self.i:])
        typed = None
        if m:
            typed = m.group(1)
            self.i += 2
        out = []
        if self.peek() == "]":
            self.i += 1
            return {"__array__": typed, "values": out} if typed else out
        while True:
            out.append(self.value())
            if self.peek() == ",":
                self.i += 1
                continue
            self.eat("]")
            return {"__array__": typed, "values": out} if typed else out

    def string(self):
        self.ws()
        q = self.s[self.i]
        self.i += 1
        out = []
        while True:
            c = self.s[self.i]
            if c == "\\":
                nxt = self.s[self.i + 1]
                out.append({"n": "\n", "t": "\t"}.get(nxt, nxt))
                self.i += 2
                continue
            if c == q:
                self.i += 1
                return "".join(out)
            out.append(c)
            self.i += 1

    def bare(self) -> str:
        self.ws()
        m = re.match(r"[A-Za-z0-9_.+\-]+", self.s[self.i:])
        if not m:
            raise ValueError(f"clé attendue à {self.i} : {self.s[self.i:self.i + 40]!r}")
        self.i += len(m.group(0))
        return m.group(0)

    def scalar(self):
        tok = self.bare()
        m = re.fullmatch(r"(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)([bBsSlLfFdD]?)", tok)
        if not m:
            return {"true": 1, "false": 0}.get(tok, tok)
        num, suf = m.groups()
        if suf.lower() in ("f", "d") or "." in num or "e" in num.lower():
            return {"__float__": suf.lower() or "d", "v": float(num)}
        return {"__int__": suf.lower() or "i", "v": int(num)}


def parse(snbt: str):
    p = Parser(snbt)
    v = p.value()
    if p.peek():
        raise ValueError("texte en trop après la valeur : " + p.s[p.i:p.i + 40])
    return v


def read_nbt(data: bytes):
    """NBT binaire (déjà décompressé) → mêmes valeurs que parse() (nombres typés, tableaux typés)."""
    pos = 0

    def take(n):
        nonlocal pos
        b = data[pos:pos + n]
        pos += n
        return b

    def string():
        (n,) = struct.unpack(">H", take(2))
        return take(n).decode("utf-8", "replace")

    def payload(t):
        if t == 1:
            return {"__int__": "b", "v": struct.unpack(">b", take(1))[0]}
        if t == 2:
            return {"__int__": "s", "v": struct.unpack(">h", take(2))[0]}
        if t == 3:
            return {"__int__": "i", "v": struct.unpack(">i", take(4))[0]}
        if t == 4:
            return {"__int__": "l", "v": struct.unpack(">q", take(8))[0]}
        if t == 5:
            return {"__float__": "f", "v": struct.unpack(">f", take(4))[0]}
        if t == 6:
            return {"__float__": "d", "v": struct.unpack(">d", take(8))[0]}
        if t == 7:
            (n,) = struct.unpack(">i", take(4))
            return {"__array__": "B", "values": list(struct.unpack(f">{n}b", take(n)))}
        if t == 8:
            return string()
        if t == 9:
            (inner,) = struct.unpack(">b", take(1))
            (n,) = struct.unpack(">i", take(4))
            return [payload(inner) for _ in range(n)]
        if t == 10:
            out = {}
            while True:
                (tt,) = struct.unpack(">b", take(1))
                if tt == 0:
                    return out
                k = string()
                out[k] = payload(tt)
        if t == 11:
            (n,) = struct.unpack(">i", take(4))
            return {"__array__": "I", "values": list(struct.unpack(f">{n}i", take(4 * n)))}
        if t == 12:
            (n,) = struct.unpack(">i", take(4))
            return {"__array__": "L", "values": list(struct.unpack(f">{n}q", take(8 * n)))}
        raise ValueError(f"type NBT inconnu {t} à {pos}")

    (t,) = struct.unpack(">b", take(1))
    if t != 10:
        raise ValueError("pas un compound NBT")
    string()  # nom de la racine (vide)
    return payload(10)


def uuid_of(port: int, password: str, name: str) -> str:
    text = rcon(port, password, f"data get entity {name} UUID")
    m = re.search(r"\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]", text)
    if not m:
        raise SystemExit(f"UUID de {name} illisible : {text[:200]}")
    h = "".join(f"{int(x) & 0xFFFFFFFF:08x}" for x in m.groups())
    return f"{h[0:8]}-{h[8:12]}-{h[12:16]}-{h[16:20]}-{h[20:32]}"


def dump_dat(port: int, password: str, server_dir: str, name: str):
    """Enregistre les joueurs puis lit le .dat complet du joueur."""
    uid = uuid_of(port, password, name)
    f = Path(server_dir) / "world" / "players" / "data" / f"{uid}.dat"
    before = f.stat().st_mtime_ns if f.exists() else 0
    rcon(port, password, "save-all flush")
    for _ in range(100):
        if f.exists() and f.stat().st_mtime_ns != before:
            break
        time.sleep(0.1)
    time.sleep(0.3)
    return read_nbt(gzip.decompress(f.read_bytes()))


def rcon(port: int, password: str, cmd: str) -> str:
    out = subprocess.run([sys.executable, str(HERE / "rcon.py"), "--port", str(port), "--password", password, cmd],
                         capture_output=True, text=True, check=True).stdout
    return out.split("\n", 1)[1] if out.startswith(">") else out


def dump(port: int, password: str, name: str):
    text = rcon(port, password, f"data get entity {name}").strip()
    m = re.match(r"^\S+ has the following entity data: (.*)$", text, re.S)
    if not m:
        raise SystemExit(f"réponse inattendue : {text[:200]}")
    return parse(m.group(1))


# Valeur de base d'origine des attributs d'un joueur (Minecraft 26.3). Un attribut jamais lu n'est pas écrit dans le
# .dat ; dès qu'un plugin le lit par l'API Bukkit (le relevé « mjtest etat », la photo du coffre…), il y apparaît avec
# cette valeur. Un attribut présent d'un seul côté, à sa valeur d'origine et sans modificateur, n'est donc pas une
# différence.
ATTRIBUTS_DEFAUT = {
    "minecraft:air_drag_modifier": 1.0, "minecraft:armor": 0.0, "minecraft:armor_toughness": 0.0,
    "minecraft:attack_damage": 1.0, "minecraft:attack_knockback": 0.0, "minecraft:attack_speed": 4.0,
    "minecraft:below_name_distance": 10.0, "minecraft:block_break_speed": 1.0,
    "minecraft:block_interaction_range": 4.5, "minecraft:bounciness": 0.0, "minecraft:burning_time": 1.0,
    "minecraft:camera_distance": 4.0, "minecraft:entity_interaction_range": 3.0,
    "minecraft:explosion_knockback_resistance": 0.0, "minecraft:fall_damage_multiplier": 1.0,
    "minecraft:friction_modifier": 1.0, "minecraft:gravity": 0.08, "minecraft:jump_strength": 0.41999998688697815,
    "minecraft:knockback_resistance": 0.0, "minecraft:luck": 0.0, "minecraft:max_absorption": 0.0,
    "minecraft:max_health": 20.0, "minecraft:mining_efficiency": 0.0, "minecraft:movement_efficiency": 0.0,
    "minecraft:movement_speed": 0.10000000149011612, "minecraft:name_tag_distance": 64.0,
    "minecraft:oxygen_bonus": 0.0, "minecraft:safe_fall_distance": 3.0, "minecraft:scale": 1.0,
    "minecraft:sneaking_speed": 0.3, "minecraft:step_height": 0.6, "minecraft:submerged_mining_speed": 0.2,
    "minecraft:sweeping_damage_ratio": 0.0, "minecraft:water_movement_efficiency": 0.0,
    "minecraft:waypoint_receive_range": 60000000.0, "minecraft:waypoint_transmit_range": 60000000.0,
}


def attributs_a_l_origine(fa: dict, fb: dict) -> set[str]:
    """Les clés des attributs présents d'un seul côté à leur valeur d'origine, sans modificateur (à ne pas compter)."""
    out = set()
    for one, other in ((fa, fb), (fb, fa)):
        for k, v in one.items():
            m = re.match(r"^attributes\[([^]]+)\]\.base$", k)
            if not m or f"attributes[{m.group(1)}].id" in other:
                continue
            name = m.group(1)
            keys = [x for x in one if x.startswith(f"attributes[{name}].")]
            base = v["v"] if isinstance(v, dict) and "v" in v else v
            if name in ATTRIBUTS_DEFAUT and abs(base - ATTRIBUTS_DEFAUT[name]) < 1e-9 \
                    and set(keys) == {f"attributes[{name}].base", f"attributes[{name}].id"}:
                out.update(keys)
    return out


# Des listes qui sont des ensembles : Minecraft les écrit dans l'ordre de son tableau de hachage, qui change d'un
# démarrage du serveur à l'autre (livre de recettes). Comparées sans tenir compte de l'ordre.
ENSEMBLES = {"recipeBook.recipes", "recipeBook.toBeDisplayed"}


def flat(v, prefix=""):
    """Aplatit en {chemin: valeur} ; les listes d'objets sont indexées par Slot (inventaires) ou par id (attributs,
    effets…) quand ils en ont un : l'ordre d'une liste sans importance (attributs) ne compte pas."""
    out = {}
    if isinstance(v, dict) and "__int__" not in v and "__float__" not in v and "__array__" not in v:
        for k, x in v.items():
            out.update(flat(x, f"{prefix}.{k}" if prefix else k))
    elif isinstance(v, list) and prefix in ENSEMBLES and all(isinstance(x, str) for x in v):
        for x in sorted(v):
            out[f"{prefix}[{x}]"] = True
        if not v:
            out[prefix] = "[]"
    elif isinstance(v, list):
        for i, x in enumerate(v):
            key = i
            if isinstance(x, dict) and "Slot" in x and isinstance(x["Slot"], dict):
                key = f"slot{x['Slot']['v']}"
            elif isinstance(x, dict) and isinstance(x.get("id"), str):
                key = x["id"]
            out.update(flat(x, f"{prefix}[{key}]"))
        if not v:
            out[prefix] = "[]"
    else:
        out[prefix] = v
    return out


# Ce qui avance (ou diminue) à chaque tick : comparé avec une marge (--marge ticks), le reste à l'identique.
TICKING = (re.compile(r"^active_effects\[[^]]+\](\.hidden_effect)*\.duration$"),
           re.compile(r"^warden_spawn_tracker\.ticks_since_last_warning$"),
           re.compile(r"^warden_spawn_tracker\.cooldown_ticks$"))


def ticking(path: str) -> bool:
    return any(r.match(path) for r in TICKING)


def ignored(path: str, ignore: set[str]) -> bool:
    for k in ignore:
        if path == k or path.startswith(k + ".") or path.startswith(k + "["):
            return True
    return False


def same(a, b, tol: float) -> bool:
    if isinstance(a, dict) and isinstance(b, dict) and "__float__" in a and "__float__" in b:
        return abs(a["v"] - b["v"]) <= tol
    return a == b


def show(v) -> str:
    if isinstance(v, dict) and ("__int__" in v or "__float__" in v):
        return str(v["v"])
    return json.dumps(v, ensure_ascii=False)


def main():
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    d = sub.add_parser("dump")
    d.add_argument("--port", type=int, default=25781)
    d.add_argument("--password", default="test")
    d.add_argument("--dir", help="dossier du serveur : lit le .dat complet (sinon « data get entity », abrégé)")
    d.add_argument("name")
    d.add_argument("out")
    f = sub.add_parser("diff")
    f.add_argument("a")
    f.add_argument("b")
    f.add_argument("--ignore", nargs="*", default=[])
    f.add_argument("--ignore-defaut", action="store_true")
    f.add_argument("--tolerance", type=float, default=1e-9)
    f.add_argument("--marge", type=int, default=400, help="écart permis (ticks) des durées qui avancent toutes seules")
    g = sub.add_parser("get")
    g.add_argument("file")
    g.add_argument("path")
    a = ap.parse_args()
    if a.cmd == "dump":
        value = dump_dat(a.port, a.password, a.dir, a.name) if a.dir else dump(a.port, a.password, a.name)
        Path(a.out).write_text(json.dumps(value, ensure_ascii=False, indent=1), "utf-8")
        print(f"copie NBT de {a.name} : {a.out}")
        return 0
    if a.cmd == "get":
        fa = flat(json.loads(Path(a.file).read_text("utf-8")))
        for k, v in fa.items():
            if k == a.path or k.startswith(a.path + ".") or k.startswith(a.path + "["):
                print(k, "=", show(v))
        return 0
    ignore = set(a.ignore) | (VOLATILE if a.ignore_defaut else set())
    fa = flat(json.loads(Path(a.a).read_text("utf-8")))
    fb = flat(json.loads(Path(a.b).read_text("utf-8")))
    diffs = []
    origine = attributs_a_l_origine(fa, fb)
    for k in sorted(set(fa) | set(fb)):
        if ignored(k, ignore) or k in origine:
            continue
        if k not in fa:
            diffs.append(f"+ {k} = {show(fb[k])}")
        elif k not in fb:
            diffs.append(f"- {k} = {show(fa[k])}")
        elif ticking(k) and isinstance(fa[k], dict) and isinstance(fb[k], dict) and "v" in fa[k] and "v" in fb[k]:
            if abs(fa[k]["v"] - fb[k]["v"]) > a.marge:
                diffs.append(f"≠ {k} : {show(fa[k])} → {show(fb[k])} (plus de {a.marge} ticks d'écart)")
        elif not same(fa[k], fb[k], a.tolerance):
            diffs.append(f"≠ {k} : {show(fa[k])} → {show(fb[k])}")
    for x in diffs:
        print(x)
    n = len(diffs)
    print(f"{n} différence{'s' if n >= 2 else ''} sur {len(set(fa) | set(fb))} champs")
    return 1 if diffs else 0


if __name__ == "__main__":
    sys.exit(main())
