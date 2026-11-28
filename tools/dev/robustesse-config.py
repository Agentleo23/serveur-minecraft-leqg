#!/usr/bin/env python3
"""Abîme volontairement les fichiers de configuration LEQG d'un serveur de test (test de robustesse).

Usage : robustesse-config.py <dossier plugins/LEQG> <sauver|syntaxe|types|supprimer|restaurer>
  sauver     copie les fichiers actuels dans <dossier>/.originaux (à faire une fois, AVANT d'abîmer)
  syntaxe    ajoute une erreur de syntaxe YAML (tabulation + crochet non fermé) à la fin de CHAQUE fichier
  types      met des valeurs de mauvais type / hors limites dans chaque fichier (clés listées ci-dessous)
  supprimer  supprime les 4 fichiers
  restaurer  remet les fichiers sauvegardés
"""
import os
import re
import shutil
import sys

FILES = ["config.yml", "survie.yml", "chat.yml", "voix.yml"]

# fichier -> [(clé (dernier segment, première occurrence), nouvelle valeur)]
BAD = {
    "config.yml": [("sauvegarde-auto-secondes", '"souvent"'), ("discord", "42"), ("message-arret", '""')],
    "survie.yml": [("periode-ticks", "1"), ("actif", "peut-etre"), ("delai-ticks", '"vite"'), ("pourcentage", "150")],
    "chat.yml": [("rayon", "-48"), ("rappel-personne-secondes", '"x"'), ("delai-ticks", "-40")],
    "voix.yml": [("frequence-defaut", "500"), ("portee", '"infinie"'), ("fin-transmission-ms", "-1"),
                 ("delai-secondes", '"x"')],
}


def main():
    d, mode = sys.argv[1], sys.argv[2]
    orig = os.path.join(d, ".originaux")
    if mode == "sauver":
        os.makedirs(orig, exist_ok=True)
        for f in FILES:
            shutil.copy2(os.path.join(d, f), os.path.join(orig, f))
        print("sauvegardés dans", orig)
    elif mode == "restaurer":
        for f in FILES:
            shutil.copy2(os.path.join(orig, f), os.path.join(d, f))
        print("restaurés")
    elif mode == "supprimer":
        for f in FILES:
            p = os.path.join(d, f)
            if os.path.exists(p):
                os.remove(p)
        print("supprimés")
    elif mode == "syntaxe":
        for f in FILES:
            with open(os.path.join(d, f), "a", encoding="utf-8") as h:
                h.write("\nzz-casse:\n\tsous-cle: [pas fini\n")
        print("erreur de syntaxe ajoutée à la fin de", len(FILES), "fichiers")
    elif mode == "types":
        for f, changes in BAD.items():
            p = os.path.join(d, f)
            text = open(p, encoding="utf-8").read()
            for key, val in changes:
                pat = re.compile(r"^(\s*(?:- \{ ?)?)" + re.escape(key) + r": [^\n#,}]*", re.M)
                pat2 = re.compile(r"(\{ ?|, )" + re.escape(key) + r": [^,}\n]*")
                m = pat.search(text)
                if m:
                    text = text[:m.start()] + m.group(1) + key + ": " + val + text[m.end():]
                    print(f"{f}: {key} = {val}")
                    continue
                m = pat2.search(text)
                if m:
                    text = text[:m.start()] + m.group(1) + key + ": " + val + text[m.end():]
                    print(f"{f}: {key} = {val} (dans une liste)")
                else:
                    print(f"{f}: clé {key} introuvable")
            open(p, "w", encoding="utf-8").write(text)
    else:
        print(__doc__)


if __name__ == "__main__":
    main()
