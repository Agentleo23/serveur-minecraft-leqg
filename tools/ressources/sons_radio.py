#!/usr/bin/env python3
"""Prépare les sons du talkie-walkie (LEQG 2.2.1) à partir de vrais enregistrements de talkies-walkies.

Les sons viennent de Freesound, tous sous licence CC0 1.0 (domaine public : libres de toute utilisation, même
redistribués dans un dépôt public, sans obligation de citer l'auteur ; on les cite quand même, voir
plugin/src/main/resources/sons/PROVENANCE.txt). On télécharge l'aperçu public « HQ » (Ogg Vorbis) de chaque son :
il est accessible sans compte, contrairement au fichier d'origine. Son empreinte SHA-256 est vérifiée.

Traitement, identique pour chaque son, et déterministe :
  1. décodage en mono 48 kHz (ffmpeg), découpe [debut_ms ; fin_ms] ;
  2. bande de l'effet radio de la voix (RadioEffect, 300–3 400 Hz : passe-haut et passe-bas de Butterworth
     d'ordre 4, puis le passe-bas de lissage à 4 590 Hz), les mêmes filtres que le plugin, appliqués dans les deux
     sens (aucun décalage, aucun « pré-écho » au début ni à la fin du son) : le bruit de fond grave de
     l'enregistrement disparaît et le son a le même timbre que la voix qui passe par la radio ;
  3. fondus d'entrée et de sortie en cosinus (aucun clic de découpe) ;
  4. niveau : la tranche de 100 ms la plus forte du son, pondérée « K » comme la sonie (UIT-R BS.1770), est mise
     au niveau d'une voix normale reçue par le talkie-walkie (REFERENCE_LUFS, mesurée par le test
     RadioClipsTest sur une voix artificielle à −20 dBFS passée dans l'effet radio). C'est le « volume 1 » de
     voix.yml (radio.sons.volume) ; le volume par défaut, 0.18, le met 15 dB plus bas ;
  5. écriture en WAV PCM 16 bits, mono, 48 kHz (sans métadonnées : même fichier à chaque fois).

Usage :
  python3 tools/ressources/sons_radio.py                    # (ré)écrit plugin/src/main/resources/sons/*.wav
  python3 tools/ressources/sons_radio.py --verifier         # les fichiers du dépôt sont-ils à jour ? (code 1 sinon)
  python3 tools/ressources/sons_radio.py --apercu           # niveaux de chaque son, tranche de 10 ms par tranche
  Options : --cache DOSSIER (aperçus téléchargés, par défaut un dossier temporaire), --sortie DOSSIER.

Nécessite numpy et ffmpeg.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import math
import subprocess
import sys
import tempfile
import urllib.request
import wave
from pathlib import Path
from typing import NamedTuple

import numpy as np

RACINE = Path(__file__).resolve().parent.parent.parent
SORTIE = RACINE / 'plugin' / 'src' / 'main' / 'resources' / 'sons'
FS = 48000
# Sonie (pondération K) d'une voix normale reçue par le talkie-walkie : voir RadioClipsTest.referenceDeLaVoix.
REFERENCE_LUFS = -16.0
# Crête maximale permise au volume 1 (le plugin multiplie ensuite par le volume, ≤ 1).
CRETE_MAX_DBFS = -1.0


class Source(NamedTuple):
    page: str
    titre: str
    auteur: str
    description: str
    apercu: str
    sha256: str


class Clip(NamedTuple):
    nom: str
    source: str
    debut_ms: float
    fin_ms: float
    fondu_entree_ms: float
    fondu_sortie_ms: float
    role: str


SOURCES = {
    'elbex': Source(
        page='https://freesound.org/people/LukaCafuka/sounds/760245/',
        titre='Walkie-talkie end of transmission',
        auteur='LukaCafuka',
        description='talkie-walkie ELBEX GT 410, le déclic quand on relâche le bouton (Zoom H1n)',
        apercu='https://cdn.freesound.org/previews/760/760245_16236894-hq.ogg',
        sha256='c1198be3b265bf3b1c34a24ad3ef60ecfaa3a7d51c2b108a2fd0156fcc79a375'),
    'cobra-touche': Source(
        page='https://freesound.org/people/SEF7/sounds/701314/',
        titre='Walkie Talkie button press tone',
        auteur='SEF7',
        description='talkie-walkie Cobra, le bip quand on appuie sur le bouton (Zoom H4n)',
        apercu='https://cdn.freesound.org/previews/701/701314_15203576-hq.ogg',
        sha256='caf9b26127f3100ad6c3eb6dd48efbccfc070ff7aee8b58bf613c374be6e30ae'),
    'cobra-fin': Source(
        page='https://freesound.org/people/SEF7/sounds/701326/',
        titre='Walkie Talkie famous beep',
        auteur='SEF7',
        description='talkie-walkie Cobra, le « roger beep » de fin de transmission (Zoom H4n)',
        apercu='https://cdn.freesound.org/previews/701/701326_15203576-hq.ogg',
        sha256='f1d60da414b188e6cd0ef82f017db46e9ff909a3038ffb05b3db5257b692bbee'),
}

CLIPS = [
    Clip('clic-debut', 'elbex', 15, 75, 2, 15, 'début de transmission, style « clic » : un déclic'),
    Clip('clic-fin', 'elbex', 15, 300, 2, 25, 'fin de transmission, style « clic » : déclic… déclic'),
    Clip('bip-debut', 'cobra-touche', 0, 140, 2, 15, 'début de transmission, style « bip » : un bip court'),
    Clip('bip-fin', 'cobra-fin', 0, 380, 3, 30, 'fin de transmission, style « bip » : bip-bip-bip et déclic'),
]


# ── filtres (mêmes formules que Biquad.java : « Audio EQ Cookbook ») ──

def biquad_lp(f0: float, q: float):
    w0 = 2 * math.pi * f0 / FS
    cos, alpha = math.cos(w0), math.sin(w0) / (2 * q)
    return np.array([(1 - cos) / 2, 1 - cos, (1 - cos) / 2]), np.array([1 + alpha, -2 * cos, 1 - alpha])


def biquad_hp(f0: float, q: float):
    w0 = 2 * math.pi * f0 / FS
    cos, alpha = math.cos(w0), math.sin(w0) / (2 * q)
    return np.array([(1 + cos) / 2, -(1 + cos), (1 + cos) / 2]), np.array([1 + alpha, -2 * cos, 1 - alpha])


def filtrer(x: np.ndarray, b: np.ndarray, a: np.ndarray) -> np.ndarray:
    b = b / a[0]
    a = a / a[0]
    y = np.zeros_like(x)
    z1 = z2 = 0.0
    for i, v in enumerate(x):
        out = b[0] * v + z1
        z1 = b[1] * v - a[1] * out + z2
        z2 = b[2] * v - a[2] * out
        y[i] = out
    return y


BUTTER4 = (0.5411961, 1.3065630)
BANDE = [biquad_hp(300, BUTTER4[0]), biquad_hp(300, BUTTER4[1]), biquad_lp(3400, BUTTER4[0]),
         biquad_lp(3400, BUTTER4[1]), biquad_lp(3400 * 1.35, 0.7071)]


def bande_radio(x: np.ndarray) -> np.ndarray:
    """Bande de l'effet radio, dans les deux sens (phase nulle), avec 50 ms de marge de chaque côté."""
    marge = FS // 20
    y = np.concatenate([np.zeros(marge), x, np.zeros(marge)])
    for b, a in BANDE:
        y = filtrer(y, b, a)
    y = y[::-1]
    for b, a in BANDE:
        y = filtrer(y, b, a)
    return y[::-1][marge:marge + len(x)]


# ── mesures ──

def ponderation_k(x: np.ndarray) -> np.ndarray:
    y = filtrer(x, np.array([1.53512485958697, -2.69169618940638, 1.19839281085285]),
                np.array([1.0, -1.69065929318241, 0.73248077421585]))
    return filtrer(y, np.array([1.0, -2.0, 1.0]), np.array([1.0, -1.99004745483398, 0.99007225036621]))


def sonie_max(x: np.ndarray, ms: int = 100) -> float:
    """Sonie de la tranche de {ms} ms la plus forte (pas de 5 ms), comme MesureSonore.sonieMax (Java)."""
    k = ponderation_k(x)
    win = FS * ms // 1000
    step = FS * 5 // 1000
    if len(k) <= win:
        return -0.691 + 10 * math.log10(max(float(np.sum(k ** 2)) / win, 1e-24))
    best = -200.0
    for start in range(0, len(k) - win + 1, step):
        best = max(best, -0.691 + 10 * math.log10(max(float(np.mean(k[start:start + win] ** 2)), 1e-24)))
    return best


def db(v: float) -> float:
    return 20 * math.log10(max(v, 1e-12))


# ── chaîne complète ──

def telecharger(source: Source, cache: Path) -> bytes:
    fichier = cache / source.apercu.rsplit('/', 1)[-1]
    if not fichier.exists():
        with urllib.request.urlopen(source.apercu, timeout=60) as r:
            fichier.write_bytes(r.read())
    data = fichier.read_bytes()
    empreinte = hashlib.sha256(data).hexdigest()
    if empreinte != source.sha256:
        raise SystemExit(f'{fichier.name} : SHA-256 {empreinte}, attendu {source.sha256} (fichier changé ?)')
    return data


def decoder(data: bytes) -> np.ndarray:
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', 'pipe:0', '-ac', '1', '-ar', str(FS), '-f', 'f64le', 'pipe:1'],
                         input=data, check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype='<f8').copy()


def fondu(n: int, ms: float) -> np.ndarray:
    k = max(1, int(round(ms * FS / 1000)))
    return 0.5 - 0.5 * np.cos(np.pi * np.arange(min(k, n)) / k)


def preparer(clip: Clip, signal: np.ndarray) -> tuple[np.ndarray, dict]:
    a = int(round(clip.debut_ms * FS / 1000))
    b = int(round(clip.fin_ms * FS / 1000))
    x = signal[a:b].copy()
    x = bande_radio(x)
    fe = fondu(len(x), clip.fondu_entree_ms)
    x[:len(fe)] *= fe
    fs_ = fondu(len(x), clip.fondu_sortie_ms)
    x[len(x) - len(fs_):] *= fs_[::-1]
    x[-1] = 0.0
    avant = sonie_max(x)
    gain = 10 ** ((REFERENCE_LUFS - avant) / 20)
    crete = float(np.max(np.abs(x))) * gain
    limite = 10 ** (CRETE_MAX_DBFS / 20)
    if crete > limite:
        gain *= limite / crete
    y = x * gain
    pcm = np.clip(np.round(y * 32768), -32767, 32767).astype('<i2')
    info = {'duree_ms': len(pcm) * 1000 / FS, 'sonie': sonie_max(pcm / 32768.0),
            'crete': db(float(np.max(np.abs(pcm))) / 32768.0), 'gain_db': db(gain)}
    return pcm, info


def wav(pcm: np.ndarray) -> bytes:
    buf = io.BytesIO()
    with wave.open(buf, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(FS)
        w.writeframes(pcm.tobytes())
    return buf.getvalue()


def main() -> int:
    p = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    p.add_argument('--cache', type=Path)
    p.add_argument('--sortie', type=Path, default=SORTIE)
    p.add_argument('--verifier', action='store_true')
    p.add_argument('--apercu', action='store_true')
    args = p.parse_args()
    cache = args.cache or Path(tempfile.mkdtemp(prefix='leqg-sons-'))
    cache.mkdir(parents=True, exist_ok=True)
    signaux = {nom: decoder(telecharger(s, cache)) for nom, s in SOURCES.items()}
    differents = 0
    for clip in CLIPS:
        pcm, info = preparer(clip, signaux[clip.source])
        data = wav(pcm)
        cible = args.sortie / f'{clip.nom}.wav'
        print(f'{clip.nom}.wav : {info["duree_ms"]:.0f} ms, sonie max (100 ms) {info["sonie"]:.1f} LUFS au volume 1,'
              f' crête {info["crete"]:.1f} dBFS, gain {info["gain_db"]:+.1f} dB, SHA-256 {hashlib.sha256(data).hexdigest()}')
        if args.apercu:
            y = pcm / 32768.0
            print('   10 ms :', ' '.join(f'{db(math.sqrt(float(np.mean(y[i:i + 480] ** 2)))):.0f}'
                                       for i in range(0, len(y) - 479, 480)))
        if args.verifier:
            if not cible.exists() or cible.read_bytes() != data:
                print(f'   ✘ {cible} n\'est pas à jour')
                differents += 1
        elif not args.apercu:
            args.sortie.mkdir(parents=True, exist_ok=True)
            cible.write_bytes(data)
    return 1 if differents else 0


if __name__ == '__main__':
    sys.exit(main())
