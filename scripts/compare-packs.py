#!/usr/bin/env python3
"""Compare deux packs serveur LEQG (dist/leqg-server-pack.zip) en mettant de côté leur date de construction.

Usage :  python3 scripts/compare-packs.py [--quiet] A.zip B.zip

Le leqg-pack.txt de chaque pack donne l'empreinte SHA-256 de tous ses fichiers : deux packs dont les
leqg-pack.txt sont identiques ont le même contenu. Seule la ligne « Pack construit le … » (date et commit de
construction, écrite par scripts/build-pack.sh) change d'une construction à l'autre : elle est ignorée.

Code de sortie : 0 = même contenu, 1 = contenu différent (les lignes qui changent sont affichées, sauf avec
--quiet), 2 = pack illisible.
"""
from __future__ import annotations

import difflib
import sys
import zipfile

BUILD_PREFIX = "Pack construit le "   # même début de ligne que build-pack.sh et le plugin (PackInfo)


def content_lines(path: str) -> list[str]:
    """Lignes de leqg-pack.txt sans la ligne de construction."""
    with zipfile.ZipFile(path) as z:
        text = z.read("leqg-pack.txt").decode("utf-8")
    return [line for line in text.splitlines() if not line.startswith(BUILD_PREFIX)]


def main(argv: list[str]) -> int:
    quiet = "--quiet" in argv
    args = [a for a in argv if a != "--quiet"]
    if len(args) != 2:
        print(__doc__.strip().splitlines()[2], file=sys.stderr)
        return 2
    try:
        a, b = content_lines(args[0]), content_lines(args[1])
    except (OSError, KeyError, zipfile.BadZipFile, UnicodeDecodeError) as e:
        print(f"ERREUR : pack illisible ({e})", file=sys.stderr)
        return 2
    if a == b:
        return 0
    if not quiet:
        sys.stdout.writelines(line + "\n" for line in difflib.unified_diff(a, b, args[0], args[1], lineterm=""))
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
