#!/usr/bin/env python3
"""Dessine le talkie-walkie du pack de ressources LEQG : textures, modèles 3D et icône du pack.

Tout est calculé ici, pixel par pixel et bloc par bloc (aucune texture ni aucun modèle repris d'ailleurs), et le
résultat est déterministe : relancer le script redonne exactement les mêmes fichiers.

Usage :
  python3 tools/ressources/dessiner_talkie.py                   # (ré)écrit les fichiers dans client/ressources/
  python3 tools/ressources/dessiner_talkie.py --sortie DOSSIER  # ailleurs (essais)
  python3 tools/ressources/dessiner_talkie.py --verifier        # client/ressources est-il à jour ? (code 1 sinon)
  python3 tools/ressources/dessiner_talkie.py --apercu FICHIER.png   # planche agrandie (textures + vues de face)

Fichiers écrits (chemins dans le pack) :
  assets/leqg/textures/item/talkie_walkie.png          texture du talkie éteint (64×64)
  assets/leqg/textures/item/talkie_walkie_allume.png   la même, écran et voyant allumés
  assets/leqg/models/item/talkie_walkie.json           modèle 3D (blocs « cuboïdes »), talkie éteint
  assets/leqg/models/item/talkie_walkie_allume.json    le même, écran et voyant lumineux (light_emission)
  pack.png                                              icône du pack (64×64) : le talkie allumé sur le ciel LEQG
  assets/leqg/textures/item/talkie_walkie_meute*.png    la radio de la meute (Loup-Garou) : boîtier rouge
  assets/leqg/models/item/talkie_walkie_meute*.json     ses deux modèles (éteinte, allumée)

Le reste du pack (pack.mcmeta, assets/minecraft/items/echo_shard.json et red_dye.json) est écrit à la main : voir client/README.md.

Repères du modèle (ceux de Minecraft) : 16 unités = 1 bloc ; x vers la droite quand on regarde l'avant du talkie,
y vers le haut, z vers l'avant (la face « south » est l'avant : grille, écran, touches). La texture fait 64×64
texels pour 16×16 unités UV, soit 4 texels par unité : une unité de modèle = 4 texels partout.

Nécessite Pillow (PIL).
"""
from __future__ import annotations

import argparse
import contextlib
import io
import json
import re
import sys
from pathlib import Path
from typing import NamedTuple

from PIL import Image

RACINE = Path(__file__).resolve().parent.parent.parent
SORTIE_DEFAUT = RACINE / "client" / "ressources"

TEX = 64                 # côté de la texture, en texels
TPU = TEX // 16          # texels par unité UV (= par unité de modèle) : 4

MODELE = "leqg:item/talkie_walkie"
MODELE_ALLUME = "leqg:item/talkie_walkie_allume"
FICHIER_TEXTURE = "assets/leqg/textures/item/talkie_walkie.png"
FICHIER_TEXTURE_ALLUME = "assets/leqg/textures/item/talkie_walkie_allume.png"
FICHIER_MODELE = "assets/leqg/models/item/talkie_walkie.json"
FICHIER_MODELE_ALLUME = "assets/leqg/models/item/talkie_walkie_allume.json"
FICHIER_ICONE = "pack.png"
# La radio de la meute (Loup-Garou, 2.5.3) : le même talkie, boîtier rouge
MODELE_MEUTE = "leqg:item/talkie_walkie_meute"
MODELE_MEUTE_ALLUME = "leqg:item/talkie_walkie_meute_allume"
FICHIER_TEXTURE_MEUTE = "assets/leqg/textures/item/talkie_walkie_meute.png"
FICHIER_TEXTURE_MEUTE_ALLUME = "assets/leqg/textures/item/talkie_walkie_meute_allume.png"
FICHIER_MODELE_MEUTE = "assets/leqg/models/item/talkie_walkie_meute.json"
FICHIER_MODELE_MEUTE_ALLUME = "assets/leqg/models/item/talkie_walkie_meute_allume.json"

# ─────────────────────────────────────────────── Couleurs ───────────────────────────────────────────────

PLASTIQUE = (51, 56, 65)            # boîtier : plastique gris anthracite
PLASTIQUE_CLAIR = (68, 74, 85)
PLASTIQUE_REFLET = (92, 99, 112)
PLASTIQUE_SOMBRE = (37, 40, 47)
PLASTIQUE_NOIR = (21, 23, 27)
CAOUTCHOUC = (30, 32, 36)           # flancs, antenne, bouton d'appel : caoutchouc noir mat
CAOUTCHOUC_CLAIR = (46, 49, 55)
CAOUTCHOUC_SOMBRE = (18, 19, 22)
METAL = (136, 144, 154)             # grille du haut-parleur : métal brossé
METAL_CLAIR = (186, 193, 201)
METAL_SOMBRE = (92, 99, 108)
TROU = (16, 17, 21)
LCD_ETEINT = (44, 53, 44)           # écran éteint : vert-gris très sombre
LCD_ETEINT_REFLET = (61, 71, 60)
LCD_ETEINT_BORD = (34, 41, 34)
LCD_FOND_CLAIR = (178, 238, 122)    # écran allumé : rétroéclairage vert, plus clair au centre
LCD_FOND_SOMBRE = (116, 184, 72)
LCD_TEXTE = (27, 57, 25)
VOYANT_ETEINT = (78, 36, 36)        # voyant éteint : rouge sombre, sans éclat
VOYANT_ETEINT_SOMBRE = (50, 24, 25)
VOYANT_ALLUME = (86, 250, 112)      # voyant allumé : vert vif
VOYANT_ALLUME_COEUR = (214, 255, 222)
VOYANT_ALLUME_BORD = (36, 176, 66)
# Boîtier de la radio de la meute : plastique rouge sang (remplace les cinq tons PLASTIQUE* le temps du dessin)
PALETTE_MEUTE = {
    "PLASTIQUE": (142, 26, 30),
    "PLASTIQUE_CLAIR": (170, 40, 42),
    "PLASTIQUE_REFLET": (202, 72, 70),
    "PLASTIQUE_SOMBRE": (104, 18, 22),
    "PLASTIQUE_NOIR": (54, 10, 12),
}
BLEU_LEQG = (142, 197, 252)         # dégradé du préfixe LEQG du chat (#8ec5fc → #e0c3fc)
MAUVE_LEQG = (224, 195, 252)
ETIQUETTE = (172, 178, 186)         # étiquette de la batterie
ETIQUETTE_TEXTE = (50, 54, 62)
CIEL_HAUT = (14, 12, 36)            # icône du pack : le ciel de l'icône du serveur
CIEL_BAS = (58, 66, 112)


def melange(c1, c2, t: float):
    t = max(0.0, min(1.0, t))
    return tuple(round(a + (b - a) * t) for a, b in zip(c1, c2))


def nuance(c, d: int):
    return tuple(max(0, min(255, v + d)) for v in c)


# Police 5 texels de haut (X = allumé) : juste ce qu'il faut pour « LEQG ».
GLYPHES = {
    "L": ["X..", "X..", "X..", "X..", "XXX"],
    "E": ["XXX", "X..", "XX.", "X..", "XXX"],
    "Q": [".XX.", "X..X", "X..X", "X.X.", ".X.X"],
    "G": [".XX", "X..", "X.X", "X.X", ".XX"],
}


def largeur_texte(texte: str) -> int:
    return sum(len(GLYPHES[c][0]) for c in texte) + len(texte) - 1


# ─────────────────────────────────────────────── Zones de la texture ───────────────────────────────────────────────


class Zone(NamedTuple):
    """Rectangle de la texture, en texels."""
    x: int
    y: int
    l: int
    h: int

    def uv(self, miroir: bool = False) -> list[float]:
        u1, v1, u2, v2 = self.x / TPU, self.y / TPU, (self.x + self.l) / TPU, (self.y + self.h) / TPU
        return [u2, v1, u1, v2] if miroir else [u1, v1, u2, v2]


# Chaque zone est dessinée « vue de face » : comme on voit la face concernée de l'extérieur.
ZONES = {
    "avant": Zone(0, 0, 24, 40),        # façade du boîtier (x 5→11, y 1,5→11,5)
    "flanc": Zone(24, 0, 8, 40),        # flancs gauche et droit (z 7→9 : arrière à gauche, avant à droite)
    "batterie": Zone(32, 0, 22, 27),    # dos de la batterie (vu de derrière)
    "clip": Zone(54, 0, 10, 24),        # clip de ceinture (vu de derrière)
    "grille": Zone(32, 27, 18, 12),     # grille du haut-parleur
    "appel": Zone(54, 24, 6, 12),       # bouton d'appel (PTT), flanc gauche
    "antenne": Zone(60, 24, 4, 10),     # tige de l'antenne (côtés)
    "ecran": Zone(0, 40, 18, 9),        # écran LCD
    "touche": Zone(18, 40, 4, 3),       # une touche du clavier
    "molette": Zone(22, 40, 7, 3),      # côtés du bouton rotatif (stries)
    "molette_dessus": Zone(29, 40, 6, 6),
    "molette_chapeau": Zone(18, 43, 6, 2),
    "antenne_pied": Zone(35, 40, 6, 4),
    "antenne_bout": Zone(41, 40, 5, 2),
    "antenne_bout_dessus": Zone(46, 40, 5, 5),
    "voyant": Zone(51, 40, 3, 3),
    "plastique": Zone(54, 40, 4, 4),    # aplats (chanfreins, dessous, dos du boîtier)
    "caoutchouc": Zone(58, 40, 3, 3),
    "metal": Zone(61, 40, 3, 3),
    "dessus": Zone(0, 49, 24, 8),       # dessus du boîtier (x 5→11, z 7→9 : arrière en haut)
    "prise": Zone(24, 49, 4, 8),        # cache de la prise (flanc droit)
    "touche_laterale": Zone(28, 49, 4, 3),
}


def verifier_zones() -> None:
    occupe: dict[tuple[int, int], str] = {}
    for nom, z in ZONES.items():
        assert z.x >= 0 and z.y >= 0 and z.x + z.l <= TEX and z.y + z.h <= TEX, f"zone hors texture : {nom}"
        for x in range(z.x, z.x + z.l):
            for y in range(z.y, z.y + z.h):
                assert (x, y) not in occupe, f"zones superposées : {nom} et {occupe[(x, y)]}"
                occupe[(x, y)] = nom


class Toile:
    """Dessin dans une zone de la texture, en coordonnées locales (0, 0 = coin haut-gauche de la zone)."""

    def __init__(self, image: Image.Image, zone: Zone):
        self.px = image.load()
        self.z = zone

    def point(self, x: int, y: int, c) -> None:
        if 0 <= x < self.z.l and 0 <= y < self.z.h:
            self.px[self.z.x + x, self.z.y + y] = tuple(c) + (255,)

    def rect(self, x: int, y: int, l: int, h: int, c) -> None:
        for i in range(x, x + l):
            for j in range(y, y + h):
                self.point(i, j, c)

    def remplir(self, c) -> None:
        self.rect(0, 0, self.z.l, self.z.h, c)

    def degrade_vertical(self, c_haut, c_bas, x: int = 0, y: int = 0, l: int | None = None,
                         h: int | None = None) -> None:
        l = self.z.l if l is None else l
        h = self.z.h if h is None else h
        for j in range(h):
            c = melange(c_haut, c_bas, j / max(1, h - 1))
            self.rect(x, y + j, l, 1, c)

    def cadre(self, x: int, y: int, l: int, h: int, haut, gauche, bas, droite) -> None:
        """Bord d'un pixel : haut/gauche éclairés, bas/droite dans l'ombre (lumière venant d'en haut à gauche)."""
        self.rect(x, y, l, 1, haut)
        self.rect(x, y, 1, h, gauche)
        self.rect(x, y + h - 1, l, 1, bas)
        self.rect(x + l - 1, y, 1, h, droite)

    def texte(self, texte: str, x: int, y: int, couleur) -> None:
        """couleur : une couleur, ou une fonction (indice de la lettre → couleur)."""
        for i, lettre in enumerate(texte):
            c = couleur(i) if callable(couleur) else couleur
            for j, ligne in enumerate(GLYPHES[lettre]):
                for k, car in enumerate(ligne):
                    if car == "X":
                        self.point(x + k, y + j, c)
            x += len(GLYPHES[lettre][0]) + 1


# ─────────────────────────────────────────────── Dessin des zones ───────────────────────────────────────────────


def dessiner_avant(t: Toile) -> None:
    """Façade (24×40) : la grille, l'écran et les touches sont des blocs posés dessus ; on dessine leurs ombres."""
    t.degrade_vertical(nuance(PLASTIQUE, 5), nuance(PLASTIQUE, -3))
    t.cadre(0, 0, 24, 40, PLASTIQUE_REFLET, PLASTIQUE_CLAIR, PLASTIQUE_SOMBRE, PLASTIQUE_SOMBRE)
    # Filet LEQG (bleu → mauve) au-dessus de la grille
    for i in range(3, 21):
        t.point(i, 1, melange(BLEU_LEQG, MAUVE_LEQG, (i - 3) / 17))
    # Grille (colonnes 3–20, lignes 3–14) : ombre portée en dessous et à droite
    t.rect(3, 15, 18, 1, PLASTIQUE_NOIR)
    t.rect(21, 4, 1, 12, PLASTIQUE_SOMBRE)
    t.rect(2, 3, 1, 12, PLASTIQUE_CLAIR)
    # Écran (LCD colonnes 3–20, lignes 19–27) dans son cadre noir (colonnes 2–21, lignes 18–28)
    t.rect(2, 18, 20, 11, PLASTIQUE_NOIR)
    t.rect(2, 28, 20, 1, PLASTIQUE_REFLET)          # arête basse du cadre, éclairée
    t.rect(21, 18, 1, 11, PLASTIQUE_SOMBRE)
    # Clavier : plaque un peu plus sombre (lignes 29–37), 2 rangées de 3 touches posées dessus
    t.rect(3, 29, 18, 9, nuance(PLASTIQUE, -6))
    t.rect(3, 37, 18, 1, PLASTIQUE_CLAIR)
    for rangee in (30, 34):
        for col in (4, 10, 16):
            t.rect(col, rangee + 3, 4, 1, PLASTIQUE_NOIR)     # ombre sous la touche
            t.rect(col + 4, rangee, 1, 3, PLASTIQUE_SOMBRE)   # ombre à droite


def dessiner_flanc(t: Toile) -> None:
    """Flanc (8×40, z 7→9 : arrière à gauche) : caoutchouc strié au milieu, plastique en haut et en bas."""
    t.remplir(PLASTIQUE)
    t.rect(0, 0, 8, 1, PLASTIQUE_REFLET)
    t.rect(0, 39, 8, 1, PLASTIQUE_SOMBRE)
    t.rect(1, 4, 6, 32, CAOUTCHOUC)
    t.cadre(1, 4, 6, 32, CAOUTCHOUC_SOMBRE, CAOUTCHOUC_SOMBRE, CAOUTCHOUC_CLAIR, CAOUTCHOUC_SOMBRE)
    for j in range(6, 34, 4):                  # stries de 2 texels : lisibles même en petit
        t.rect(2, j, 4, 2, CAOUTCHOUC_SOMBRE)
        t.rect(2, j + 2, 4, 1, CAOUTCHOUC_CLAIR)
    t.rect(7, 1, 1, 38, PLASTIQUE_CLAIR)   # arête avant, accroche la lumière


def dessiner_batterie(t: Toile) -> None:
    """Dos de la batterie (22×27, vu de derrière) : cadre, rainures, étiquette « LEQG » sous le clip."""
    t.degrade_vertical(nuance(PLASTIQUE, -2), nuance(PLASTIQUE, -8))
    t.cadre(0, 0, 22, 27, PLASTIQUE_CLAIR, PLASTIQUE_CLAIR, PLASTIQUE_NOIR, PLASTIQUE_NOIR)
    # Loquet en haut à gauche et à droite du clip
    for x in (2, 17):
        t.rect(x, 2, 3, 2, PLASTIQUE_SOMBRE)
        t.rect(x, 2, 3, 1, PLASTIQUE_NOIR)
    # Étiquette
    t.rect(2, 18, 18, 7, ETIQUETTE)
    t.rect(2, 24, 18, 1, nuance(ETIQUETTE, -28))
    t.texte("LEQG", 2 + (18 - largeur_texte("LEQG")) // 2, 19, ETIQUETTE_TEXTE)
    t.rect(2, 25, 18, 1, PLASTIQUE_NOIR)


def dessiner_clip(t: Toile) -> None:
    """Clip de ceinture (10×24, vu de derrière) : plaque bombée, stries en bas."""
    t.degrade_vertical(nuance(PLASTIQUE, 4), nuance(PLASTIQUE, -10))
    t.cadre(0, 0, 10, 24, PLASTIQUE_REFLET, PLASTIQUE_CLAIR, PLASTIQUE_NOIR, PLASTIQUE_SOMBRE)
    for j in range(13, 21, 2):
        t.rect(2, j, 6, 1, PLASTIQUE_NOIR)
    t.rect(1, 22, 8, 1, PLASTIQUE_SOMBRE)


def dessiner_grille(t: Toile) -> None:
    """Grille du haut-parleur (18×12) : cadre de métal et fentes horizontales avec leur lèvre éclairée."""
    t.degrade_vertical(METAL_CLAIR, METAL)
    t.cadre(0, 0, 18, 12, METAL_CLAIR, METAL_CLAIR, METAL_SOMBRE, METAL_SOMBRE)
    for j in (2, 5, 8):                        # fentes de 2 texels : lisibles même en petit
        t.rect(2, j, 14, 1, TROU)
        t.rect(2, j + 1, 14, 1, melange(TROU, METAL_SOMBRE, 0.35))
        t.rect(1, j, 1, 2, METAL_SOMBRE)
        t.rect(16, j, 1, 2, METAL_SOMBRE)


def dessiner_ecran(t: Toile, allume: bool) -> None:
    """Écran LCD (18×9). Éteint : vitre sombre avec un reflet. Allumé : rétroéclairage vert, « LEQG », vu-mètre."""
    if not allume:
        t.remplir(LCD_ETEINT)
        t.rect(0, 0, 18, 1, LCD_ETEINT_BORD)
        t.rect(0, 0, 1, 9, LCD_ETEINT_BORD)
        for i in range(5):                       # reflet de la vitre, en biais
            t.point(11 + i, 1 + i, LCD_ETEINT_REFLET)
            t.point(12 + i, 1 + i, LCD_ETEINT_REFLET)
        return
    for j in range(9):
        for i in range(18):
            d = abs(i - 8.5) / 9 + abs(j - 4) / 8
            t.point(i, j, melange(LCD_FOND_CLAIR, LCD_FOND_SOMBRE, d))
    t.rect(0, 0, 18, 1, LCD_FOND_SOMBRE)
    t.texte("LEQG", (18 - largeur_texte("LEQG")) // 2, 1, LCD_TEXTE)
    # Vu-mètre sous le texte : quatre segments allumés, deux éteints
    for k in range(6):
        t.rect(1 + 3 * k, 7, 2, 1, LCD_TEXTE if k < 4 else nuance(LCD_FOND_SOMBRE, -10))


def dessiner_touche(t: Toile) -> None:
    t.remplir(PLASTIQUE_CLAIR)
    t.rect(0, 0, 4, 1, PLASTIQUE_REFLET)
    t.point(1, 1, nuance(PLASTIQUE_REFLET, 20))   # petite marque claire
    t.point(2, 1, nuance(PLASTIQUE_REFLET, 20))


def dessiner_molette(t: Toile) -> None:
    for i in range(7):
        t.rect(i, 0, 1, 3, CAOUTCHOUC_CLAIR if i % 2 == 0 else CAOUTCHOUC_SOMBRE)


def dessiner_molette_dessus(t: Toile) -> None:
    t.remplir(CAOUTCHOUC)
    t.cadre(0, 0, 6, 6, CAOUTCHOUC_CLAIR, CAOUTCHOUC_CLAIR, CAOUTCHOUC_SOMBRE, CAOUTCHOUC_SOMBRE)
    t.rect(2, 2, 2, 2, METAL)
    t.rect(2, 4, 2, 2, (232, 232, 226))          # repère blanc, vers l'avant


def dessiner_molette_chapeau(t: Toile) -> None:
    t.remplir(METAL_SOMBRE)
    t.rect(0, 0, 6, 1, METAL)


def dessiner_antenne(t: Toile) -> None:
    """Tige (4×10) : ombrée comme un cylindre, anneaux tous les 3 texels."""
    for j in range(10):
        for i, c in enumerate((CAOUTCHOUC_SOMBRE, CAOUTCHOUC_CLAIR, CAOUTCHOUC, CAOUTCHOUC_SOMBRE)):
            t.point(i, j, c)
    for j in (3, 6):
        t.rect(0, j, 4, 1, nuance(CAOUTCHOUC_SOMBRE, -4))


def dessiner_antenne_pied(t: Toile) -> None:
    t.remplir(CAOUTCHOUC)
    t.rect(0, 0, 6, 1, CAOUTCHOUC_CLAIR)
    t.rect(0, 3, 6, 1, METAL_SOMBRE)              # bague de métal à la base
    t.rect(1, 1, 1, 2, CAOUTCHOUC_CLAIR)


def dessiner_antenne_bout(t: Toile) -> None:
    t.remplir(CAOUTCHOUC)
    t.rect(1, 0, 2, 2, CAOUTCHOUC_CLAIR)


def dessiner_antenne_bout_dessus(t: Toile) -> None:
    t.remplir(CAOUTCHOUC)
    t.rect(1, 1, 3, 3, CAOUTCHOUC_CLAIR)
    t.point(2, 2, nuance(CAOUTCHOUC_CLAIR, 12))


def dessiner_voyant(t: Toile, allume: bool) -> None:
    if allume:
        t.remplir(VOYANT_ALLUME_BORD)
        t.point(1, 1, VOYANT_ALLUME_COEUR)
        t.point(0, 1, VOYANT_ALLUME)
        t.point(2, 1, VOYANT_ALLUME)
        t.point(1, 0, VOYANT_ALLUME)
        t.point(1, 2, VOYANT_ALLUME)
    else:
        t.remplir(VOYANT_ETEINT_SOMBRE)
        t.point(1, 1, VOYANT_ETEINT)
        t.point(0, 0, nuance(VOYANT_ETEINT, 14))


def dessiner_appel(t: Toile) -> None:
    """Bouton d'appel (6×12, flanc gauche) : caoutchouc, trois nervures."""
    t.remplir(CAOUTCHOUC)
    t.cadre(0, 0, 6, 12, CAOUTCHOUC_CLAIR, CAOUTCHOUC_CLAIR, CAOUTCHOUC_SOMBRE, CAOUTCHOUC_SOMBRE)
    for j in (3, 6, 9):
        t.rect(1, j - 1, 4, 1, CAOUTCHOUC_CLAIR)
        t.rect(1, j, 4, 1, CAOUTCHOUC_SOMBRE)


def dessiner_dessus(t: Toile) -> None:
    """Dessus (24×8 : x 5→11, ligne 0 = arrière, ligne 7 = avant)."""
    t.remplir(PLASTIQUE_CLAIR)
    t.rect(0, 7, 24, 1, PLASTIQUE_REFLET)
    t.rect(0, 0, 24, 1, PLASTIQUE)


def dessiner_prise(t: Toile) -> None:
    t.remplir(CAOUTCHOUC)
    t.cadre(0, 0, 4, 8, CAOUTCHOUC_CLAIR, CAOUTCHOUC_CLAIR, CAOUTCHOUC_SOMBRE, CAOUTCHOUC_SOMBRE)
    t.rect(1, 3, 2, 2, CAOUTCHOUC_SOMBRE)


def dessiner_touche_laterale(t: Toile) -> None:
    t.remplir(CAOUTCHOUC_CLAIR)
    t.rect(0, 2, 4, 1, CAOUTCHOUC_SOMBRE)


@contextlib.contextmanager
def palette(meute: bool):
    """Le temps du dessin, les tons du boîtier deviennent ceux de la radio de la meute (rouge)."""
    if not meute:
        yield
        return
    g = globals()
    avant = {k: g[k] for k in PALETTE_MEUTE}
    g.update(PALETTE_MEUTE)
    try:
        yield
    finally:
        g.update(avant)


def dessiner_texture(allume: bool, meute: bool = False) -> Image.Image:
    with palette(meute):
        return _dessiner_texture(allume)


def _dessiner_texture(allume: bool) -> Image.Image:
    verifier_zones()
    image = Image.new("RGBA", (TEX, TEX), PLASTIQUE + (255,))   # fond opaque : rien de transparent
    z = {nom: Toile(image, zone) for nom, zone in ZONES.items()}
    dessiner_avant(z["avant"])
    dessiner_flanc(z["flanc"])
    dessiner_batterie(z["batterie"])
    dessiner_clip(z["clip"])
    dessiner_grille(z["grille"])
    dessiner_appel(z["appel"])
    dessiner_antenne(z["antenne"])
    dessiner_ecran(z["ecran"], allume)
    dessiner_touche(z["touche"])
    dessiner_molette(z["molette"])
    dessiner_molette_dessus(z["molette_dessus"])
    dessiner_molette_chapeau(z["molette_chapeau"])
    dessiner_antenne_pied(z["antenne_pied"])
    dessiner_antenne_bout(z["antenne_bout"])
    dessiner_antenne_bout_dessus(z["antenne_bout_dessus"])
    dessiner_voyant(z["voyant"], allume)
    z["plastique"].remplir(PLASTIQUE)
    z["caoutchouc"].remplir(CAOUTCHOUC)
    z["metal"].remplir(METAL)
    dessiner_dessus(z["dessus"])
    dessiner_prise(z["prise"])
    dessiner_touche_laterale(z["touche_laterale"])
    return image


# ─────────────────────────────────────────────── Le modèle 3D ───────────────────────────────────────────────

# Une face : (zone, miroir horizontal). Faces omises = cachées contre le boîtier.
P = ("plastique", False)
C = ("caoutchouc", False)
M = ("metal", False)


def cube(nom: str, de, a, faces: dict, lumineux: bool = False) -> dict:
    return {"nom": nom, "de": de, "a": a, "faces": faces, "lumineux": lumineux}


ELEMENTS = [
    # Le boîtier : trois blocs emboîtés pour casser toutes les arêtes (chanfrein d'une demi-unité)
    cube("boitier_large", [4.5, 1.5, 7], [11.5, 11.5, 9], {
        "west": ("flanc", False), "east": ("flanc", True), "north": P, "south": P, "up": P, "down": P}),
    cube("boitier_haut", [5, 1, 7], [11, 12, 9], {
        "up": ("dessus", False), "down": P, "north": P, "south": P, "west": P, "east": P}),
    cube("boitier_profond", [5, 1.5, 6.5], [11, 11.5, 9.5], {
        "south": ("avant", False), "north": P, "west": P, "east": P, "up": P, "down": P}),
    # Façade
    cube("grille", [5.75, 7.75, 9.5], [10.25, 10.75, 9.75], {
        "south": ("grille", False), "west": M, "east": M, "up": M, "down": M}),
    cube("ecran", [5.75, 4.5, 9.5], [10.25, 6.75, 9.625], {
        "south": ("ecran", False), "west": P, "east": P, "up": P, "down": P}, lumineux=True),
    *[cube(f"touche_{r}{c}", [6 + 1.5 * c, y, 9.5], [7 + 1.5 * c, y + 0.75, 9.75], {
        "south": ("touche", False), "west": P, "east": P, "up": P, "down": P})
      for r, y in enumerate((3.25, 2.25)) for c in range(3)],
    # Flanc gauche : bouton d'appel et deux petites touches ; flanc droit : cache de la prise
    cube("bouton_appel", [4.25, 6, 7.25], [4.5, 9, 8.75], {
        "west": ("appel", False), "north": C, "south": C, "up": C, "down": C}),
    cube("touche_laterale_1", [4.25, 4.75, 7.5], [4.5, 5.5, 8.5], {
        "west": ("touche_laterale", False), "north": C, "south": C, "up": C, "down": C}),
    cube("touche_laterale_2", [4.25, 3.75, 7.5], [4.5, 4.5, 8.5], {
        "west": ("touche_laterale", False), "north": C, "south": C, "up": C, "down": C}),
    cube("cache_prise", [11.5, 8, 7.5], [11.75, 10, 8.5], {
        "east": ("prise", False), "north": C, "south": C, "up": C, "down": C}),
    # Dessus : antenne à gauche, voyant au milieu, bouton rotatif à droite
    cube("antenne_pied", [5.25, 12, 7.25], [6.75, 13, 8.75], {
        "north": ("antenne_pied", False), "south": ("antenne_pied", False), "west": ("antenne_pied", False),
        "east": ("antenne_pied", False), "up": C}),
    cube("antenne", [5.5, 13, 7.5], [6.5, 15.5, 8.5], {
        "north": ("antenne", False), "south": ("antenne", False), "west": ("antenne", False),
        "east": ("antenne", False)}),
    cube("antenne_bout", [5.375, 15.5, 7.375], [6.625, 16, 8.625], {
        "north": ("antenne_bout", False), "south": ("antenne_bout", False), "west": ("antenne_bout", False),
        "east": ("antenne_bout", False), "up": ("antenne_bout_dessus", False), "down": C}),
    cube("voyant", [7.25, 12, 7.625], [8, 12.375, 8.375], {
        "north": ("voyant", False), "south": ("voyant", False), "west": ("voyant", False),
        "east": ("voyant", False), "up": ("voyant", False)}, lumineux=True),
    cube("molette", [8.75, 12, 7.125], [10.5, 12.75, 8.875], {
        "north": ("molette", False), "south": ("molette", False), "west": ("molette", False),
        "east": ("molette", False), "up": C}),
    cube("molette_chapeau", [8.875, 12.75, 7.25], [10.375, 13.25, 8.75], {
        "north": ("molette_chapeau", False), "south": ("molette_chapeau", False),
        "west": ("molette_chapeau", False), "east": ("molette_chapeau", False),
        "up": ("molette_dessus", False)}),
    # Dos : batterie, clip de ceinture et sa charnière
    cube("batterie", [5.25, 1.75, 6.25], [10.75, 8.5, 6.5], {
        "north": ("batterie", False), "west": P, "east": P, "up": P, "down": P}),
    cube("clip", [6.75, 4, 5.75], [9.25, 10, 6], {
        "north": ("clip", False), "south": P, "west": P, "east": P, "up": P, "down": P}),
    cube("clip_charniere", [6.75, 9.25, 6], [9.25, 10.25, 6.5], {
        "north": P, "west": P, "east": P, "up": P, "down": P}),
]

# Positions dans les mains, au sol, dans un cadre… (réglées en jeu avec le vrai client 26.3)
AFFICHAGE = {
    "thirdperson_righthand": {"rotation": [80, 180, 0], "translation": [0, 3, 2.5], "scale": [0.45, 0.45, 0.45]},
    "thirdperson_lefthand": {"rotation": [80, 180, 0], "translation": [0, 3, 2.5], "scale": [0.45, 0.45, 0.45]},
    "firstperson_righthand": {"rotation": [0, -20, 0], "translation": [1, 3.5, -1], "scale": [0.42, 0.42, 0.42]},
    "firstperson_lefthand": {"rotation": [0, -20, 0], "translation": [1, 3.5, -1], "scale": [0.42, 0.42, 0.42]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 11, 0], "scale": [0.6, 0.6, 0.6]},
    "gui": {"rotation": [0, 15, 0], "translation": [0, -0.5, 0], "scale": [1, 1, 1]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, -1.5], "scale": [1, 1, 1]},
    "on_shelf": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
}


def nombre(v: float):
    """7.0 → 7 (JSON plus lisible), 7.25 → 7.25."""
    return int(v) if float(v).is_integer() else v


def modele(allume: bool, meute: bool = False) -> dict:
    if meute:
        texture = MODELE_MEUTE_ALLUME if allume else MODELE_MEUTE
    else:
        texture = MODELE_ALLUME if allume else MODELE
    elements = []
    for e in ELEMENTS:
        faces = {}
        for face, (zone, miroir) in e["faces"].items():
            faces[face] = {"uv": [nombre(v) for v in ZONES[zone].uv(miroir)], "texture": "#talkie"}
        el = {"name": e["nom"], "from": [nombre(v) for v in e["de"]], "to": [nombre(v) for v in e["a"]],
              "faces": faces}
        if allume and e["lumineux"]:
            el["light_emission"] = 15
        elements.append(el)
    return {
        "textures": {"talkie": texture, "particle": texture},
        "gui_light": "front",
        "display": AFFICHAGE,
        "elements": elements,
    }


def json_texte(obj) -> str:
    """JSON indenté, mais les listes de nombres ([x, y, z], uv…) tiennent sur une ligne."""
    texte = json.dumps(obj, indent=2, ensure_ascii=False)
    texte = re.sub(r"\[\s+([-0-9.,\s]+?)\s+\]",
                   lambda m: "[" + ", ".join(v.strip() for v in m.group(1).split(",")) + "]", texte)
    return texte + "\n"


# ─────────────────────────────────────────────── Vue de face (icône, aperçu) ───────────────────────────────────────────────

# Assombrissement des faces selon leur direction (comme Minecraft) : vue de face = faces « south ».
OMBRE = {"south": 0.8, "north": 0.8, "west": 0.6, "east": 0.6, "up": 1.0, "down": 0.5}


def vue(texture: Image.Image, face: str = "south", echelle: int = 1, ombre: bool = True) -> Image.Image:
    """Projection orthogonale du modèle vu depuis une face (south = de face, north = de dos, west/east = de profil,
    up = de dessus), sur fond transparent, à 4 texels par unité (× echelle)."""
    axes = {  # (axe horizontal, sens, axe vertical, sens, axe de profondeur, sens vers l'œil)
        "south": (0, 1, 1, -1, 2, 1), "north": (0, -1, 1, -1, 2, -1),
        "west": (2, 1, 1, -1, 0, -1), "east": (2, -1, 1, -1, 0, 1), "up": (0, 1, 2, 1, 1, 1),
    }
    ah, sh, av, sv, ap, sp = axes[face]
    tex = texture.load()
    rendu = Image.new("RGBA", (16 * TPU * echelle, 16 * TPU * echelle), (0, 0, 0, 0))
    px = rendu.load()
    profondeur = {}
    for e in ELEMENTS:
        if face not in e["faces"]:
            continue
        zone, miroir = e["faces"][face]
        z = ZONES[zone]
        h1, h2 = sorted((e["de"][ah] * sh, e["a"][ah] * sh))
        v1, v2 = sorted((e["de"][av] * sv, e["a"][av] * sv))
        p = max(e["de"][ap] * sp, e["a"][ap] * sp)
        # coordonnées écran : horizontal de 0 à 16 (ou -16 à 0 si sens négatif), vertical idem
        x0 = round((h1 + (16 if sh < 0 else 0)) * TPU * echelle)
        x1 = round((h2 + (16 if sh < 0 else 0)) * TPU * echelle)
        y0 = round((v1 + (16 if sv < 0 else 0)) * TPU * echelle)
        y1 = round((v2 + (16 if sv < 0 else 0)) * TPU * echelle)
        f = OMBRE[face] if ombre else 1.0
        for X in range(x0, x1):
            for Y in range(y0, y1):
                if (X, Y) in profondeur and profondeur[(X, Y)] > p:
                    continue
                u = (X - x0 + 0.5) / (x1 - x0)
                v = (Y - y0 + 0.5) / (y1 - y0)
                if miroir:
                    u = 1 - u
                tx = z.x + min(z.l - 1, int(u * z.l))
                ty = z.y + min(z.h - 1, int(v * z.h))
                r, g, b, _ = tex[tx, ty]
                px[X, Y] = (round(r * f), round(g * f), round(b * f), 255)
                profondeur[(X, Y)] = p
    return rendu


def dessiner_icone(texture_allumee: Image.Image) -> Image.Image:
    """pack.png (64×64) : le talkie allumé, vu de face, sur le ciel de nuit de l'icône du serveur."""
    icone = Image.new("RGBA", (64, 64))
    px = icone.load()
    for y in range(64):
        for x in range(64):
            px[x, y] = melange(CIEL_HAUT, CIEL_BAS, y / 63) + (255,)
    graine = 1234567
    for _ in range(26):                        # étoiles, toujours les mêmes (générateur congruentiel)
        graine = (graine * 1103515245 + 12345) % 2 ** 31
        x, y = graine % 64, (graine >> 8) % 40
        px[x, y] = melange(MAUVE_LEQG, (255, 255, 255), (graine >> 16) % 2 / 2) + (255,)
    face = vue(texture_allumee, "south", ombre=False)
    # le modèle occupe x 4,25→11,75 (centré) et y 1→16 (lignes 0 à 59) : 2 texels de marge en haut
    icone.alpha_composite(face.crop((0, 0, 64, 62)), (0, 2))
    return icone


# ─────────────────────────────────────────────── Écriture ───────────────────────────────────────────────


def png_octets(image: Image.Image) -> bytes:
    tampon = io.BytesIO()
    image.save(tampon, format="PNG", optimize=False)
    return tampon.getvalue()


def produire() -> dict[str, bytes]:
    """Tous les fichiers générés : chemin dans le pack → contenu."""
    eteint = dessiner_texture(False)
    allume = dessiner_texture(True)
    return {
        FICHIER_TEXTURE: png_octets(eteint),
        FICHIER_TEXTURE_ALLUME: png_octets(allume),
        FICHIER_MODELE: json_texte(modele(False)).encode("utf-8"),
        FICHIER_MODELE_ALLUME: json_texte(modele(True)).encode("utf-8"),
        FICHIER_ICONE: png_octets(dessiner_icone(allume)),
        FICHIER_TEXTURE_MEUTE: png_octets(dessiner_texture(False, True)),
        FICHIER_TEXTURE_MEUTE_ALLUME: png_octets(dessiner_texture(True, True)),
        FICHIER_MODELE_MEUTE: json_texte(modele(False, True)).encode("utf-8"),
        FICHIER_MODELE_MEUTE_ALLUME: json_texte(modele(True, True)).encode("utf-8"),
    }


def memes_pixels(a: bytes, b: bytes) -> bool:
    with Image.open(io.BytesIO(a)) as ia, Image.open(io.BytesIO(b)) as ib:
        return ia.size == ib.size and ia.convert("RGBA").tobytes() == ib.convert("RGBA").tobytes()


def differences(dossier: Path) -> list[str]:
    """Fichiers de `dossier` qui ne correspondent pas au dessin actuel (images : pixels comparés)."""
    ecarts = []
    for chemin, contenu in produire().items():
        f = dossier / chemin
        if not f.is_file():
            ecarts.append(f"{chemin} : absent")
        elif chemin.endswith(".png"):
            if not memes_pixels(f.read_bytes(), contenu):
                ecarts.append(f"{chemin} : pixels différents")
        elif f.read_bytes() != contenu:
            ecarts.append(f"{chemin} : contenu différent")
    return ecarts


def apercu(chemin: Path) -> None:
    """Planche agrandie : les deux textures (×6) puis les vues de face, de dos, de profil et de dessus (×4)."""
    textures = [dessiner_texture(False), dessiner_texture(True), dessiner_texture(False, True),
                dessiner_texture(True, True)]
    vues = [vue(t, f, echelle=4).crop((58, 0, 198, 256))
            for t in textures for f in ("south", "north", "west", "east", "up")]
    planche = Image.new("RGBA", (4 * TEX * 6 + 50, TEX * 6 + 20 + 4 * 256 + 20), (90, 90, 100, 255))
    for i, t in enumerate(textures):
        planche.paste(t.resize((TEX * 6, TEX * 6), Image.NEAREST), (10 + i * (TEX * 6 + 10), 10))
    for i, v in enumerate(vues):
        planche.alpha_composite(v, (10 + (i % 5) * 150, TEX * 6 + 20 + (i // 5) * 256))
    planche.save(chemin)


def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(description="Dessine le talkie-walkie du pack de ressources LEQG.")
    p.add_argument("--sortie", type=Path, default=SORTIE_DEFAUT, help="dossier du pack (défaut : client/ressources)")
    p.add_argument("--verifier", action="store_true", help="vérifie seulement que les fichiers sont à jour")
    p.add_argument("--apercu", type=Path, help="écrit une planche agrandie (PNG) pour regarder le dessin")
    a = p.parse_args(argv)
    if a.apercu:
        apercu(a.apercu)
        print(f"Aperçu : {a.apercu}")
        return 0
    if a.verifier:
        ecarts = differences(a.sortie)
        for e in ecarts:
            print(f"✘ {e}")
        if ecarts:
            print("→ relancer : python3 tools/ressources/dessiner_talkie.py")
            return 1
        print("✔ textures, modèles et icône à jour")
        return 0
    for chemin, contenu in produire().items():
        f = a.sortie / chemin
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_bytes(contenu)
        print(f"écrit : {f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
