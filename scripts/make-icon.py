#!/usr/bin/env python3
"""Génère l'icône du serveur LEQG (64×64, PNG) : « LEQG » en pixel-art qui émerge de la Brume.

Usage : python3 scripts/make-icon.py [chemin-de-sortie]   (défaut : server/pack/server-icon.png)

Le dessin est calculé en Python pur (aucune dépendance) et il est déterministe : relancer le
script redonne exactement les mêmes pixels. L'enregistrement passe par Pillow (PIL) s'il est
installé, sinon le PNG est écrit « à la main » (zlib + CRC, format PNG standard).
"""
from __future__ import annotations

import math
import struct
import sys
import zlib
from pathlib import Path

W = H = 64

# Couleurs (cohérentes avec le préfixe LEQG du chat : dégradé #8ec5fc → #e0c3fc).
SKY_TOP = (14, 12, 36)        # nuit violette, en haut
SKY_BOTTOM = (58, 66, 112)    # bleu brumeux, en bas
FOG = (214, 222, 240)         # la Brume
TEXT_LEFT = (142, 197, 252)   # #8ec5fc
TEXT_RIGHT = (224, 195, 252)  # #e0c3fc
OUTLINE = (16, 12, 34)
SHADOW = (8, 6, 20)

# Police pixel 7 lignes de haut, largeur variable (X = pixel allumé). Le Q a sa queue.
GLYPHS = {
    "L": ["X...",
          "X...",
          "X...",
          "X...",
          "X...",
          "X...",
          "XXXX"],
    "E": ["XXXX",
          "X...",
          "X...",
          "XXX.",
          "X...",
          "X...",
          "XXXX"],
    "Q": [".XXX.",
          "X...X",
          "X...X",
          "X...X",
          "X.X.X",
          "X..X.",
          ".XX.X"],
    "G": [".XXX",
          "X...",
          "X...",
          "X.XX",
          "X..X",
          "X..X",
          ".XXX"],
}
SCALE = 3        # chaque pixel de la police = 3×3 pixels
SPACING = 2      # espace entre les lettres (pixels)


def lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def mix(c1, c2, t: float):
    t = max(0.0, min(1.0, t))
    return tuple(lerp(x, y, t) for x, y in zip(c1, c2))


def smooth(t: float) -> float:
    return t * t * (3 - 2 * t)


class ValueNoise:
    """Bruit de valeur 2D déterministe (générateur congruentiel, graine fixe)."""

    def __init__(self, cells: int, seed: int):
        self.cells = cells
        state = seed & 0xFFFFFFFF
        self.grid = []
        for _ in range((cells + 1) * (cells + 1)):
            state = (1103515245 * state + 12345) & 0x7FFFFFFF
            self.grid.append(state / 0x7FFFFFFF)

    def at(self, x: float, y: float) -> float:
        n = self.cells
        gx, gy = x * n, y * n
        x0, y0 = min(int(gx), n - 1), min(int(gy), n - 1)
        tx, ty = smooth(gx - x0), smooth(gy - y0)
        g = self.grid
        v00 = g[y0 * (n + 1) + x0]
        v10 = g[y0 * (n + 1) + x0 + 1]
        v01 = g[(y0 + 1) * (n + 1) + x0]
        v11 = g[(y0 + 1) * (n + 1) + x0 + 1]
        return lerp(lerp(v00, v10, tx), lerp(v01, v11, tx), ty)


def text_mask():
    """Masque booléen 64×64 du mot LEQG, centré."""
    word = "LEQG"
    widths = [len(GLYPHS[ch][0]) * SCALE for ch in word]
    glyph_h = 7 * SCALE
    total_w = sum(widths) + (len(word) - 1) * SPACING
    x0 = (W - total_w) // 2
    y0 = 19
    mask = [[False] * W for _ in range(H)]
    gx = x0
    for i, ch in enumerate(word):
        if i:
            gx += widths[i - 1] + SPACING
        for row, line in enumerate(GLYPHS[ch]):
            for col, cell in enumerate(line):
                if cell != "X":
                    continue
                for dy in range(SCALE):
                    for dx in range(SCALE):
                        mask[y0 + row * SCALE + dy][gx + col * SCALE + dx] = True
    return mask, x0, x0 + total_w, y0, y0 + glyph_h


def render():
    noise_a = ValueNoise(6, seed=1987)
    noise_b = ValueNoise(13, seed=2026)
    mask, tx0, tx1, ty0, ty1 = text_mask()

    # 1. Ciel nocturne + quelques étoiles discrètes au-dessus de la Brume.
    img = [[mix(SKY_TOP, SKY_BOTTOM, smooth(y / (H - 1))) for _ in range(W)] for y in range(H)]
    for (sx, sy, b) in [(7, 5, 0.9), (19, 9, 0.6), (33, 4, 0.8), (46, 8, 0.5), (57, 3, 0.85),
                        (52, 13, 0.45), (12, 13, 0.4), (27, 12, 0.35), (40, 14, 0.3), (61, 10, 0.5)]:
        img[sy][sx] = mix(img[sy][sx], (235, 230, 255), b)

    # 2. Halo lumineux derrière le mot (la lumière du Cœur qui perce la Brume).
    cx, cy = (tx0 + tx1) / 2, (ty0 + ty1) / 2
    for y in range(H):
        for x in range(W):
            d = math.hypot((x - cx) / 30.0, (y - cy) / 17.0)
            glow = max(0.0, 1.0 - d) ** 2 * 0.55
            img[y][x] = mix(img[y][x], (150, 140, 230), glow)

    # 3. La Brume : bancs ondulés, plus épais en bas, un voile léger en haut.
    def fog_density(x: int, y: int) -> float:
        u, v = x / (W - 1), y / (H - 1)
        n = 0.65 * noise_a.at(u, v) + 0.35 * noise_b.at(u, v)
        wave = 0.5 + 0.5 * math.sin(u * 2 * math.pi * 1.5 + v * 9.0)
        low = smooth(max(0.0, (v - 0.48) / 0.52))          # bas de l'image
        high = smooth(max(0.0, (0.30 - v) / 0.30)) * 0.35  # léger voile en haut
        return max(0.0, min(1.0, (low * (0.55 + 0.55 * n) + high * n) * (0.75 + 0.25 * wave)))

    for y in range(H):
        for x in range(W):
            img[y][x] = mix(img[y][x], FOG, fog_density(x, y) * 0.85)

    # 4. Le mot LEQG : ombre portée, contour sombre, puis dégradé bleu → violet.
    def dilated(mx, my) -> bool:
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                xx, yy = mx + dx, my + dy
                if 0 <= xx < W and 0 <= yy < H and mask[yy][xx]:
                    return True
        return False

    for y in range(H):
        for x in range(W):
            if not mask[y][x] and 0 <= x - 2 < W and 0 <= y - 2 < H and mask[y - 2][x - 2]:
                img[y][x] = mix(img[y][x], SHADOW, 0.6)
    for y in range(H):
        for x in range(W):
            if not mask[y][x] and dilated(x, y):
                img[y][x] = OUTLINE
    for y in range(H):
        for x in range(W):
            if mask[y][x]:
                t = (x - tx0) / max(1, tx1 - tx0)
                c = mix(TEXT_LEFT, TEXT_RIGHT, t)
                # reflet clair sur le haut des lettres
                if (y - ty0) < SCALE:
                    c = mix(c, (255, 255, 255), 0.35)
                img[y][x] = c

    # 5. Les lettres sortent de la Brume : voile progressif sur leur moitié basse.
    for y in range(ty0, min(H, ty1 + 2)):
        a = smooth(max(0.0, (y - (ty0 + ty1) / 2) / ((ty1 - ty0) / 2 + 2))) * 0.35
        for x in range(W):
            if mask[y][x] or dilated(x, y):
                a2 = a * (0.6 + 0.4 * noise_b.at(x / (W - 1), y / (H - 1)))
                img[y][x] = mix(img[y][x], FOG, a2)

    # Conversion en octets RGB.
    out = bytearray()
    for row in img:
        for (r, g, b) in row:
            out += bytes((int(round(r)), int(round(g)), int(round(b))))
    return bytes(out)


def write_png_by_hand(path: Path, rgb: bytes) -> None:
    def chunk(kind: bytes, data: bytes) -> bytes:
        return (struct.pack(">I", len(data)) + kind + data
                + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF))

    raw = b"".join(b"\x00" + rgb[y * W * 3:(y + 1) * W * 3] for y in range(H))  # filtre 0
    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 2, 0, 0, 0))   # 8 bits, RGB
           + chunk(b"IDAT", zlib.compress(raw, 9))
           + chunk(b"IEND", b""))
    path.write_bytes(png)


def main() -> int:
    root = Path(__file__).resolve().parent.parent
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else root / "server" / "pack" / "server-icon.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    rgb = render()
    try:
        from PIL import Image  # type: ignore
        Image.frombytes("RGB", (W, H), rgb).save(out, format="PNG", optimize=True)
        how = "Pillow"
    except ImportError:
        write_png_by_hand(out, rgb)
        how = "écriture PNG manuelle"
    print(f"Icône {W}×{H} écrite dans {out} ({how}, {out.stat().st_size} octets)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
