#!/usr/bin/env python3
"""Compare deux packs serveur LEQG (dist/leqg-server-pack.zip) en mettant de côté leur date de construction.

Usage :  python3 scripts/compare-packs.py [--quiet] A.zip B.zip
         python3 scripts/compare-packs.py --check PACK.zip

1. Chaque pack est d'abord comparé à son propre leqg-pack.txt (écrit par scripts/build-pack.sh) : chaque fichier
   du zip (sauf leqg-pack.txt et les dossiers) doit y être listé avec l'empreinte SHA-256 de son contenu, et chaque
   fichier listé doit être dans le zip. --check s'arrête là (scripts/build-pack.sh le lance sur chaque pack construit).
2. Deux packs ont le même contenu si leurs leqg-pack.txt sont identiques, à la ligne « Pack construit le … » près
   (date et commit de construction, différents à chaque construction), ET si leurs entrées (dossiers compris) ont
   les mêmes noms et les mêmes droits (external_attr : un script qui perd son droit d'exécution change le pack).

Code de sortie : 0 = même contenu (ou, avec --check, pack conforme à son leqg-pack.txt) ; 1 = contenu différent
(ce qui change est affiché, sauf avec --quiet) ; 2 = pack illisible, ou qui ne correspond pas à son propre
leqg-pack.txt : le message (même avec --quiet) dit quel pack et pourquoi.
"""
from __future__ import annotations

import difflib
import hashlib
import re
import stat
import struct
import sys
import zipfile
import zlib

BUILD_PREFIX = "Pack construit le "   # même début de ligne que build-pack.sh et le plugin (PackInfo)
MANIFEST = "leqg-pack.txt"
SHA_LINE = re.compile(r"^([0-9a-f]{64})  (\S.*)$")   # « <empreinte>  <fichier> », comme l'écrit build-pack.sh
UNREADABLE = (OSError, EOFError, ValueError, RuntimeError, NotImplementedError, zipfile.BadZipFile,
              zipfile.LargeZipFile, zlib.error, struct.error)   # zip abîmé, tronqué, ou leqg-pack.txt pas en UTF-8


class PackError(Exception):
    """Pack illisible, ou qui ne correspond pas à son propre leqg-pack.txt (le message dit pourquoi)."""


class Pack:
    """Un pack lu et vérifié : lignes de leqg-pack.txt sans la ligne de construction, entrées du zip."""

    def __init__(self, path: str):
        self.path = path
        try:
            with zipfile.ZipFile(path) as z:
                self.entries = {info.filename: info for info in z.infolist()}
                names = [info.filename for info in z.infolist()]
                if MANIFEST not in self.entries:
                    raise PackError(f"{path} : pas de {MANIFEST} dans le zip")
                text = z.read(MANIFEST).decode("utf-8")
                files = {name: self._sha256(z, info) for name, info in self.entries.items()
                         if not info.is_dir() and name != MANIFEST}
        except UNREADABLE as e:
            raise PackError(f"pack illisible : {path} ({e})") from e
        self.lines = [line for line in text.splitlines() if not line.startswith(BUILD_PREFIX)]
        problems = [f"{name} : en double dans le zip" for name in sorted({n for n in names if names.count(n) > 1})]
        listed: dict[str, str] = {}
        for line in text.splitlines():
            m = SHA_LINE.match(line)
            if m:
                if m.group(2) in listed:
                    problems.append(f"{m.group(2)} : listé deux fois dans {MANIFEST}")
                listed[m.group(2)] = m.group(1)
        for name, sha in sorted(files.items()):
            if name not in listed:
                problems.append(f"{name} : dans le zip, mais pas dans {MANIFEST}")
            elif listed[name] != sha:
                problems.append(f"{name} : son contenu n'a pas l'empreinte notée dans {MANIFEST}")
        problems += [f"{name} : noté dans {MANIFEST}, mais absent du zip" for name in sorted(set(listed) - set(files))]
        if problems:
            raise PackError(f"{path} ne correspond pas à son {MANIFEST} :\n" + "\n".join("  " + p for p in problems))

    @staticmethod
    def _sha256(z: zipfile.ZipFile, info: zipfile.ZipInfo) -> str:
        h = hashlib.sha256()
        with z.open(info) as fh:   # la lecture vérifie aussi le CRC de l'entrée
            for block in iter(lambda: fh.read(1 << 16), b""):
                h.update(block)
        return h.hexdigest()


def rights(info: zipfile.ZipInfo) -> str:
    """Droits d'une entrée tels qu'un unzip Unix les appliquera (« -rwxr-xr-x »), sinon ses attributs bruts."""
    mode = info.external_attr >> 16
    if info.create_system == 3 and mode:
        return stat.filemode(mode)
    return f"attributs {info.external_attr:#x} (système {info.create_system})"


def differences(a: Pack, b: Pack) -> list[str]:
    """Ce qui distingue b de a (vide = même contenu)."""
    out = [line + "\n" for line in difflib.unified_diff(a.lines, b.lines, a.path, b.path, lineterm="")]
    only_a = sorted(set(a.entries) - set(b.entries))
    only_b = sorted(set(b.entries) - set(a.entries))
    if only_a:
        out.append(f"Entrées seulement dans {a.path} : {', '.join(only_a)}\n")
    if only_b:
        out.append(f"Entrées seulement dans {b.path} : {', '.join(only_b)}\n")
    for name in sorted(set(a.entries) & set(b.entries)):
        ia, ib = a.entries[name], b.entries[name]
        if (ia.create_system, ia.external_attr) != (ib.create_system, ib.external_attr):
            ra, rb = rights(ia), rights(ib)
            if ra == rb:   # même mode Unix, autres attributs : on montre les valeurs brutes
                ra, rb = f"{ra} ({ia.external_attr:#010x})", f"{rb} ({ib.external_attr:#010x})"
            out.append(f"Droits différents pour {name} : {ra} dans {a.path}, {rb} dans {b.path}\n")
    return out


def usage() -> None:
    print("\n".join(__doc__.strip().splitlines()[2:4]), file=sys.stderr)


def main(argv: list[str]) -> int:
    quiet, check = "--quiet" in argv, "--check" in argv
    args = [a for a in argv if a not in ("--quiet", "--check")]
    if any(a.startswith("-") for a in args) or len(args) != (1 if check else 2):
        usage()
        return 2
    packs, errors = [], []
    for path in args:
        try:
            packs.append(Pack(path))
        except PackError as e:
            errors.append(f"ERREUR : {e}")
    if errors:
        print("\n".join(errors), file=sys.stderr)
        return 2
    if check:
        return 0
    diff = differences(*packs)
    if not diff:
        return 0
    if not quiet:
        sys.stdout.writelines(diff)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
