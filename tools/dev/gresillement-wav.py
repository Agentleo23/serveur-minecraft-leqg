#!/usr/bin/env python3
"""Analyse le grésillement de la radio dans le son écrit par le VRAI client (OpenAL Soft, pilote « wave » : voir
docs/dev/TESTING.md, « Avec un vrai client ») pendant tools/dev/bot/voice-gresillement-client.js.

Pour chaque phrase reçue par le talkie-walkie (la voix de test : sa raie à 1 kHz domine), le script mesure par tranches
de 10 ms le bruit juste AVANT la voix (le « kshh » d'ouverture) et juste APRÈS (le « kshhhh » de fin) : durée, niveau,
décroissance, et vérifie que ce n'est pas la voix (pas de raie à 1 kHz).

Attention : le jeu et le vocal écrivent dans le même fichier ; le jeu le rouvre (depuis le début) à chaque démarrage de
son moteur de son, y compris après le chargement d'un pack de ressources : seules les dernières secondes du fichier
viennent sûrement du vocal. Faire parler le bot après le chargement du pack, et compter les phrases trouvées.

Usage : python3 -I tools/dev/gresillement-wav.py <voix.wav> [phrases-attendues-au-moins=1]
Code de sortie : 0 si chaque phrase trouvée a son « kshh » et son « kshhhh » comme attendu (et assez de phrases),
1 sinon, 2 si le fichier ne se lit pas. Prérequis : numpy.
"""
from __future__ import annotations

import importlib.util
import sys
from pathlib import Path

import numpy as np

TRANCHE = 0.01      # 10 ms
AUDIBLE = -60.0     # dBFS : au-dessus, quelque chose joue
OUVERTURE = (0.05, 0.12)   # durée attendue du « kshh » (80 ms dans voix.yml), en secondes
FIN = (0.15, 0.26)         # durée attendue du « kshhhh » (200 ms)


def lire(chemin: str):
    spec = importlib.util.spec_from_file_location("vocal_wav", Path(__file__).with_name("vocal-wav.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module.read_wav(chemin)


def tranches(x: np.ndarray, fs: int):
    """Niveau (dBFS) et part de la raie à 1 kHz de chaque tranche de 10 ms."""
    w = int(fs * TRANCHE)
    n = len(x) // w
    t = x[: n * w].reshape(n, w)
    niveau = 10 * np.log10(np.mean(t ** 2, axis=1) + 1e-20)
    spectre = np.abs(np.fft.rfft(t * np.hanning(w), axis=1)) ** 2
    freqs = np.fft.rfftfreq(w, 1 / fs)
    raie = spectre[:, (freqs > 900) & (freqs < 1100)].sum(axis=1)
    part = raie / (spectre.sum(axis=1) + 1e-30)
    return niveau, part


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print(__doc__)
        return 2
    try:
        x, fs = lire(argv[1])
    except (OSError, ValueError) as e:
        print(f"✘ {argv[1]} : {e}")
        return 2
    attendues = int(argv[2]) if len(argv) > 2 else 1
    niveau, part = tranches(x, fs)
    voix = (part > 0.5) & (niveau > -40)
    # phrases : suites de tranches de voix (trous de moins de 50 ms ignorés)
    phrases, debut, fin = [], None, None
    for i in np.flatnonzero(voix):
        if debut is None:
            debut = fin = i
        elif i - fin > 5:
            phrases.append((debut, fin))
            debut = fin = i
        else:
            fin = i
    if debut is not None:
        phrases.append((debut, fin))
    phrases = [p for p in phrases if p[1] - p[0] >= 30]   # au moins 0,3 s de voix
    ok = len(phrases) >= attendues
    print(f"{len(phrases)} phrase(s) de voix trouvée(s) (au moins {attendues} attendue(s))")
    for d, f in phrases:
        # avant la voix : tranches audibles qui ne sont pas de la voix
        a = d
        while a > 0 and niveau[a - 1] > AUDIBLE and not voix[a - 1]:
            a -= 1
        b = f
        while b + 1 < len(niveau) and niveau[b + 1] > AUDIBLE and not voix[b + 1]:
            b += 1
        ouverture, queue = niveau[a:d], niveau[f + 1:b + 1]
        duree_o, duree_q = len(ouverture) * TRANCHE, len(queue) * TRANCHE
        crete_o = float(ouverture.max()) if len(ouverture) else -200
        debut_q = float(queue[:5].max()) if len(queue) else -200
        fin_q = float(queue[-3:].mean()) if len(queue) >= 3 else -200
        bruit = float(max(part[a:d].max(initial=0), part[f + 1:b + 1].max(initial=0)))
        bon = (OUVERTURE[0] <= duree_o <= OUVERTURE[1] and FIN[0] <= duree_q <= FIN[1]
               and -40 < crete_o < -10 and -40 < debut_q < -10 and fin_q < debut_q - 20 and bruit < 0.3)
        ok &= bon
        print(f"{'✔' if bon else '✘'} phrase à {d * TRANCHE:.2f} s ({(f - d + 1) * TRANCHE:.2f} s de voix, "
              f"{float(niveau[d:f + 1].mean()):.0f} dBFS) : « kshh » {duree_o * 1000:.0f} ms avant (crête {crete_o:.0f} dBFS), "
              f"« kshhhh » {duree_q * 1000:.0f} ms après ({debut_q:.0f} → {fin_q:.0f} dBFS), part à 1 kHz du bruit {bruit:.2f}")
        print("   tranches de 10 ms : " + " ".join(f"{v:.0f}" for v in niveau[max(a - 2, 0):d + 3]) + " … "
              + " ".join(f"{v:.0f}" for v in niveau[f - 2:b + 3]))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
