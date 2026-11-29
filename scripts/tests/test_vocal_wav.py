"""tools/dev/vocal-wav.py : l'analyse du son du vocal écrit par le vrai client (portée de la voix et du chuchotement).

Lancer :  python3 -m unittest discover -s scripts/tests -v
Un faux enregistrement (WAV flottant 32 bits, comme celui d'OpenAL Soft) avec cinq repères et cinq essais : le script
doit retrouver les repères, dire « entendu » ou « silence » pour chaque essai, et échouer quand un essai ne va pas.
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import struct
import sys
import tempfile
import unittest
from pathlib import Path

try:
    import numpy as np
except ImportError:          # l'outil a besoin de numpy ; sans lui, ces tests sont sautés
    np = None

REPO = Path(__file__).resolve().parent.parent.parent
vw = None
if np is not None:
    spec = importlib.util.spec_from_file_location("vocal_wav", REPO / "tools" / "dev" / "vocal-wav.py")
    vw = importlib.util.module_from_spec(spec)
    _bytecode = sys.dont_write_bytecode
    sys.dont_write_bytecode = True   # pas de tools/dev/__pycache__ dans le dépôt
    try:
        spec.loader.exec_module(vw)
    finally:
        sys.dont_write_bytecode = _bytecode

RATE = 48000
# les essais du scénario (portée du pack : voix 25, chuchotement 4) et l'amplitude du son « reçu » pour chacun
TESTS = [("voix normale à 10 blocs", 10, False, 0.15), ("voix normale à 24 blocs", 24, False, 0.01),
         ("voix normale à 25,5 blocs", 25.5, False, 0.0), ("chuchotement à 3 blocs", 3, True, 0.06),
         ("chuchotement à 5 blocs", 5, True, 0.0)]


def write_wav(path: Path, amplitudes: list[float], markers: int = 5) -> list[dict]:
    """WAV stéréo flottant 32 bits : un repère d'1 s à 1 kHz toutes les 7 s, puis 3 s plus tard l'essai (2 s)."""
    total = 2 + 7 * len(amplitudes) + 3
    t = np.arange(total * RATE) / RATE
    sig = np.zeros_like(t)
    log = []
    for k, (name, d, whisper, _) in enumerate(TESTS[:len(amplitudes)]):
        start = 2 + 7 * k
        if k < markers:
            mark = (t >= start) & (t < start + 1)
            sig[mark] = 0.2 * np.sin(2 * np.pi * 1000 * t[mark])
        on = (t >= start + 3) & (t < start + 5)
        sig[on] = amplitudes[k] * np.sin(2 * np.pi * 1000 * t[on])
        log.append({"name": name, "d": d, "whisper": whisper, "repere": 1000 * start, "essai": 1000 * (start + 3)})
    frames = np.repeat(sig.astype("<f4"), 2).tobytes()
    fmt = struct.pack("<HHIIHH", 3, 2, RATE, RATE * 8, 8, 32)
    body = b"WAVE" + b"fmt " + struct.pack("<I", len(fmt)) + fmt + b"data" + struct.pack("<I", len(frames)) + frames
    path.write_bytes(b"RIFF" + struct.pack("<I", len(body)) + body)
    return log


@unittest.skipIf(np is None, "numpy nécessaire")
class VocalWavTests(unittest.TestCase):
    def run_tool(self, amplitudes, markers=5):
        with tempfile.TemporaryDirectory() as d:
            wav, essais = Path(d) / "voix.wav", Path(d) / "essais.json"
            essais.write_text(json.dumps(write_wav(wav, amplitudes, markers)), encoding="utf-8")
            out = io.StringIO()
            old = sys.argv
            sys.argv = ["vocal-wav.py", str(wav), str(essais)]
            try:
                with contextlib.redirect_stdout(out):
                    rc = vw.main()
            finally:
                sys.argv = old
        return rc, out.getvalue()

    def test_portee_comme_attendu(self):
        rc, out = self.run_tool([a for *_, a in TESTS])
        self.assertEqual(rc, 0, out)
        self.assertIn("repères à 2.00, 9.00, 16.00, 23.00, 30.00 s", out)
        self.assertIn("✔ voix normale à 24 blocs : -40.0 dBFS", out)
        self.assertIn("✔ voix normale à 25,5 blocs : silence complet", out)
        self.assertIn("— attendu : silence", out)
        self.assertNotIn("✘", out)

    def test_voix_entendue_trop_loin(self):
        """Avec l'ancienne portée (48 blocs), on s'entendrait encore à 25,5 blocs : l'outil le signale."""
        amps = [a for *_, a in TESTS]
        amps[2] = 0.01
        rc, out = self.run_tool(amps)
        self.assertEqual(rc, 1, out)
        self.assertIn("✘ voix normale à 25,5 blocs : -40.0 dBFS", out)

    def test_chuchotement_pas_entendu(self):
        amps = [a for *_, a in TESTS]
        amps[3] = 0.0
        rc, out = self.run_tool(amps)
        self.assertEqual(rc, 1, out)
        self.assertIn("✘ chuchotement à 3 blocs : silence complet", out)

    def test_repere_manquant(self):
        rc, out = self.run_tool([a for *_, a in TESTS], markers=4)
        self.assertEqual(rc, 1, out)
        self.assertIn("✘ 4 repères trouvés pour 5 essais", out)

    def test_fichier_illisible(self):
        with tempfile.TemporaryDirectory() as d:
            bad = Path(d) / "x.wav"
            bad.write_bytes(b"pas un wav")
            old = sys.argv
            sys.argv = ["vocal-wav.py", str(bad), str(bad)]
            try:
                with contextlib.redirect_stdout(io.StringIO()):
                    self.assertEqual(vw.main(), 2)
            finally:
                sys.argv = old


if __name__ == "__main__":
    unittest.main()
