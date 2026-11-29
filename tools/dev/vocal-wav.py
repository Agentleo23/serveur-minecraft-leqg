#!/usr/bin/env python3
"""Analyse le son du vocal écrit par le vrai client dans un fichier WAV (OpenAL Soft, pilote « wave » : voir
docs/dev/TESTING.md, « Avec un vrai client ») pendant tools/dev/bot/voice-portee-client.js.

Le script retrouve les repères (1 s de voix forte à 2 blocs, avant chaque essai), puis mesure chaque essai à l'endroit
où il a commencé (même écart après son repère que pendant le scénario), à 1 kHz : la raie la plus forte du signal de
test (tone.opus d'OpusTool : 100 Hz + 1 kHz + 6 kHz).

Usage : python3 -I tools/dev/vocal-wav.py <voix.wav> <essais.json> [voix=25] [chuchotement=4]
Code de sortie : 0 si chaque essai est comme attendu (« entendu » dans la portée, « silence » au-delà, d'après la
distance de l'essai écrite par le scénario), 1 sinon, 2 si le fichier ne se lit pas. Prérequis : numpy.
"""
from __future__ import annotations

import json
import struct
import sys

import numpy as np

AUDIBLE_DB = -60.0      # un essai « entendu » a sa raie à 1 kHz au-dessus de ce niveau (dBFS)
SILENT_DB = -120.0      # un essai « silence » reste en dessous
WINDOW_S = 0.05


def read_wav(path: str) -> tuple[np.ndarray, int]:
    """Échantillons (mono, de -1 à 1) et fréquence d'un WAV PCM 16 bits ou flottant 32 bits (WAVE_FORMAT_EXTENSIBLE
    compris), même quand la taille du bloc « data » n'a pas été écrite (client arrêté sans fermer le son)."""
    with open(path, "rb") as f:
        data = f.read()
    if data[:4] != b"RIFF" or data[8:12] != b"WAVE":
        raise ValueError("pas un fichier WAV")
    pos, fmt, raw = 12, None, None
    while pos + 8 <= len(data):
        cid, size = data[pos:pos + 4], struct.unpack("<I", data[pos + 4:pos + 8])[0]
        if cid == b"fmt ":
            fmt = struct.unpack("<HHIIHH", data[pos + 8:pos + 24])
        elif cid == b"data":
            raw = data[pos + 8:]
            break
        pos += 8 + size + (size & 1)
    if fmt is None or raw is None:
        raise ValueError("blocs « fmt » ou « data » introuvables")
    _, channels, rate, _, _, bits = fmt
    width = channels * bits // 8
    raw = raw[: len(raw) // width * width]
    if bits == 32:
        x = np.frombuffer(raw, dtype="<f4").astype(np.float64)
    elif bits == 16:
        x = np.frombuffer(raw, dtype="<i2").astype(np.float64) / 32768.0
    else:
        raise ValueError(f"{bits} bits : format non géré")
    return x.reshape(-1, channels).mean(axis=1), rate


def level_1k(seg: np.ndarray, rate: int) -> float:
    """Niveau de la raie à 1 kHz, en dBFS (fenêtre de Hann)."""
    if len(seg) == 0:
        return -240.0
    w = np.hanning(len(seg))
    n = np.arange(len(seg))
    c = np.abs(np.sum(seg * w * np.exp(-2j * np.pi * 1000 * n / rate))) * 2 / np.sum(w)
    return float(20 * np.log10(max(c, 1e-12)))


def markers(mono: np.ndarray, rate: int) -> list[float]:
    """Début (s) de chaque passage fort de 0,8 à 1,3 s : les repères (un essai audible dure 2 s)."""
    win = int(WINDOW_S * rate)
    loud = [level_1k(mono[i * win:(i + 1) * win], rate) > -40 for i in range(len(mono) // win)]
    found, i = [], 0
    while i < len(loud):
        if not loud[i]:
            i += 1
            continue
        j = i
        while j < len(loud) and loud[j]:
            j += 1
        if 0.8 <= (j - i) * WINDOW_S <= 1.3:
            found.append(i * WINDOW_S)
        i = j
    return found


def expected(voice: float, whisper: float, d: float, whispering: bool) -> str:
    """« entendu » si le Parleur est dans la portée (voix ou chuchotement), sinon « silence »."""
    return "entendu" if d <= (whisper if whispering else voice) else "silence"


def main() -> int:
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    try:
        mono, rate = read_wav(sys.argv[1])
    except (OSError, ValueError) as e:
        print(f"✘ {sys.argv[1]} : {e}")
        return 2
    with open(sys.argv[2], encoding="utf-8") as f:
        tests = json.load(f)
    voice = float(sys.argv[3]) if len(sys.argv) > 3 else 25.0
    whisper = float(sys.argv[4]) if len(sys.argv) > 4 else 4.0
    marks = markers(mono, rate)
    print(f"{len(mono) / rate:.1f} s de son, {rate} Hz ; repères à {', '.join(f'{m:.2f}' for m in marks)} s")
    if len(marks) != len(tests):
        print(f"✘ {len(marks)} repères trouvés pour {len(tests)} essais")
        return 1
    bad = 0
    for start, t in zip(marks, tests):
        at = start + (t["essai"] - t["repere"]) / 1000.0
        heard = level_1k(mono[int((at + 0.3) * rate):int((at + 1.7) * rate)], rate)
        ref = level_1k(mono[int((start + 0.2) * rate):int((start + 0.8) * rate)], rate)
        want = expected(voice, whisper, t["d"], t["whisper"])
        ok = heard > AUDIBLE_DB if want == "entendu" else heard < SILENT_DB
        bad += not ok
        shown = "silence complet" if heard <= -200 else f"{heard:.1f} dBFS"
        print(f"{'✔' if ok else '✘'} {t['name']} : {shown} (repère à 2 blocs : {ref:.1f} dBFS) — attendu : {want}")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
