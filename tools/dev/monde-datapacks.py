#!/usr/bin/env python3
"""Datapacks d'un monde LEQG : ceux que level.dat active (du plus bas au plus haut) et ceux de world/datapacks.

Le monde de LEQG naît avec exactement trois datapacks de génération, posés dans world/datapacks avant sa création :
Tectonic (relief), Dungeons and Taverns et Towns and Towers (constructions) ; l'End reste celui de Minecraft. Aucun
datapack de Stardust Labs (Terralith, Structory, Nullscape, Incendium, Amplified Nether…), ni Terratonic, qui a besoin
de Terralith : leur licence interdit tout usage dans un projet fait avec une IA (décision du propriétaire).

Usage : python3 tools/dev/monde-datapacks.py <dossier-serveur>
Sortie : une ligne « OK » ou « ÉCHEC » par contrôle ; code 0 si tout passe, 1 sinon (2 : level.dat illisible).
Utilisé par tools/dev/monde-verifier.sh ; testé hors ligne par scripts/tests/test_monde_datapacks.py.
"""
from __future__ import annotations

import gzip
import re
import struct
import sys
from pathlib import Path

# Les trois datapacks du monde : début du nom du fichier → nom affiché. Les noms des fichiers restent ceux de Modrinth.
REQUIS = {
    "tectonic": "Tectonic",
    "Dungeons and Taverns": "Dungeons and Taverns",
    "t_and_t": "Towns and Towers",
}
# Interdits : Stardust Labs, et Terratonic (fait pour Terralith).
INTERDITS = re.compile(r"terralith|terratonic|structory|nullscape|incendium|amplified[ _-]?nether", re.I)


def read_nbt(data: bytes):
    """Lecteur NBT minimal (Java, non compressé) : compounds en dict, listes en list, chaînes en str, le reste en None."""
    def tag(pos: int, t: int):
        if t in (1, 2, 3, 4, 5, 6):
            return None, pos + {1: 1, 2: 2, 3: 4, 4: 8, 5: 4, 6: 8}[t]
        if t == 7:
            return None, pos + 4 + struct.unpack_from(">i", data, pos)[0]
        if t == 8:
            n = struct.unpack_from(">H", data, pos)[0]
            return data[pos + 2:pos + 2 + n].decode("utf-8", "replace"), pos + 2 + n
        if t == 9:
            sub, n = data[pos], struct.unpack_from(">i", data, pos + 1)[0]
            pos, out = pos + 5, []
            for _ in range(n):
                v, pos = tag(pos, sub)
                out.append(v)
            return out, pos
        if t == 10:
            out = {}
            while data[pos] != 0:
                t2 = data[pos]
                n = struct.unpack_from(">H", data, pos + 1)[0]
                name = data[pos + 3:pos + 3 + n].decode("utf-8", "replace")
                out[name], pos = tag(pos + 3 + n, t2)
            return out, pos + 1
        if t == 11:
            return None, pos + 4 + 4 * struct.unpack_from(">i", data, pos)[0]
        if t == 12:
            return None, pos + 4 + 8 * struct.unpack_from(">i", data, pos)[0]
        raise ValueError(f"type NBT inconnu : {t}")
    if data[0] != 10:
        raise ValueError("level.dat ne commence pas par un compound")
    root, _ = tag(3 + struct.unpack_from(">H", data, 1)[0], 10)
    return root


def enabled_datapacks(level_dat: Path) -> list[str]:
    """Datapacks activés d'après level.dat (Data → DataPacks → Enabled), du plus bas au plus haut."""
    root = read_nbt(gzip.decompress(level_dat.read_bytes()))
    return list(root.get("Data", root)["DataPacks"]["Enabled"])


def checks(enabled: list[str], files: list[str]) -> list[tuple[bool, str]]:
    """Contrôles du jeu de datapacks (logique pure) : enabled = liste de level.dat, files = fichiers de world/datapacks."""
    out = []
    names = [e[len("file/"):] for e in enabled if e.startswith("file/")]
    for prefix, label in REQUIS.items():
        found = [n for n in names if n.startswith(prefix)]
        out.append((len(found) == 1, f"datapack activé : {label}" + (f" ({found[0]})" if len(found) == 1 else
                                                                      f" (trouvé : {found or 'aucun'})")))
    bad = sorted({n for n in names + files if INTERDITS.search(n)})
    out.append((not bad, "aucun datapack de Stardust Labs ni Terratonic (licence : pas d'usage dans un projet fait "
                         "avec une IA)" + (f" — trouvé : {', '.join(bad)}" if bad else "")))
    others = [n for n in names if not any(n.startswith(p) for p in REQUIS) and not INTERDITS.search(n)]
    out.append((not others, "pas d'autre datapack que les trois du monde" + (f" — en plus : {', '.join(others)}"
                                                                             if others else "")))
    missing = [f for f in files if f.endswith(".zip") and f"file/{f}" not in enabled]
    out.append((not missing, "chaque zip de world/datapacks est activé" + (f" — pas activé : {', '.join(missing)}"
                                                                          if missing else "")))
    return out


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print(__doc__.strip().splitlines()[0])
        print("Usage : python3 tools/dev/monde-datapacks.py <dossier-serveur>")
        return 2
    server = Path(argv[1])
    try:
        enabled = enabled_datapacks(server / "world" / "level.dat")
    except (OSError, ValueError, KeyError, EOFError, struct.error) as e:
        print(f"ÉCHEC level.dat illisible ({server / 'world' / 'level.dat'}) : {e}")
        return 2
    folder = server / "world" / "datapacks"
    files = sorted(p.name for p in folder.iterdir()) if folder.is_dir() else []
    print("Datapacks activés (du plus bas au plus haut) : " + " ; ".join(enabled))
    fails = 0
    for ok, label in checks(enabled, files):
        print(f"{'OK   ' if ok else 'ÉCHEC'} {label}")
        fails += not ok
    return 0 if fails == 0 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
