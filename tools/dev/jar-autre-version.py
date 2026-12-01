#!/usr/bin/env python3
"""Fabrique une « nouvelle version » de LEQG.jar pour le banc des mises à jour à chaud (tools/dev/bot/maj-a-chaud.js).

Usage : jar-autre-version.py <LEQG.jar> <sortie.jar> <version>   (ex. 2.4.2-test : un numéro PLUS GRAND que celui du jar d'origine, sinon leqg diag parle de « la même version »)

Recopie le jar avec une autre version dans plugin.yml, en changeant l'ordre des fichiers et la compression : aucun
fichier n'est plus au même endroit dans le jar, comme pour une vraie nouvelle version (le plugin en marche qui
relirait l'ancien jar tomberait sur n'importe quoi).
"""
import re
import sys
import zipfile


def main():
    src, dst, version = sys.argv[1], sys.argv[2], sys.argv[3]
    with zipfile.ZipFile(src) as zin:
        items = [(i, zin.read(i.filename)) for i in zin.infolist()]
    # un fichier de remplissage en tête décale tout le reste
    with zipfile.ZipFile(dst, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=1) as zout:
        zout.writestr("META-INF/LEQG-banc.txt", ("nouvelle version de banc " + version + "\n") * 400)
        for info, data in reversed(items):
            if info.filename == "plugin.yml":
                text = data.decode("utf-8")
                text, n = re.subn(r"(?m)^version: .*$", "version: '" + version + "'", text, count=1)
                if n != 1:
                    sys.exit("plugin.yml sans ligne version")
                data = text.encode("utf-8")
            zi = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            zi.external_attr = info.external_attr
            zi.compress_type = zipfile.ZIP_STORED if info.filename.endswith("/") else zipfile.ZIP_DEFLATED
            zout.writestr(zi, data, compresslevel=1)
    print(dst)


if __name__ == "__main__":
    main()
