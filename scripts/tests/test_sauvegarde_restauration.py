"""Tests hors ligne des scripts du pack : server/pack/leqg-sauvegarde.sh et leqg-restauration.sh.

Lancer :  python3 -m unittest discover -s scripts/tests -v

Les VRAIS scripts tournent sur un faux dossier /data (variable LEQG_DATA) avec des commandes
remplacées en tête du PATH : rcon-cli (faux serveur), pgrep / pkill (visent UNIQUEMENT le faux
« java » lancé par le test, jamais un vrai processus de la machine) et, selon le test, tar ou mv.
Le faux « java » est un seul processus qui réécrit plugins/LEQG/data.yml toutes les 20 ms, comme
la sauvegarde automatique de LEQG : c'est la course que la restauration doit gagner.
"""
from __future__ import annotations

import fcntl
import json
import os
import shutil
import signal
import subprocess
import sys
import tarfile
import tempfile
import textwrap
import time
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
SAUVEGARDE = ROOT / "server" / "pack" / "leqg-sauvegarde.sh"
RESTAURATION = ROOT / "server" / "pack" / "leqg-restauration.sh"
OUTILS = all(shutil.which(c) for c in ("bash", "tar", "gzip", "flock"))

# Faux serveur : chaque appel est noté ; FAUX_SERVEUR=off → le serveur ne répond pas.
RCON_CLI = """#!/bin/bash
echo "rcon $*" >> "$JOURNAL"
[ "${FAUX_SERVEUR:-on}" = on ]
"""
# pgrep / pkill : seulement le faux java (PID dans $FAUX_JAVA_PID). pkill note aussi ce que contient
# data.yml au moment de l'appel, pour savoir si l'échange des fichiers avait déjà eu lieu.
PGREP = """#!/bin/bash
echo "pgrep $*" >> "$JOURNAL"
[ -s "$FAUX_JAVA_PID" ] || exit 1
# un processus tué mais pas encore ramassé par son parent (zombie, « Z ») ne compte pas
etat="$(sed 's/.*) //' "/proc/$(cat "$FAUX_JAVA_PID")/stat" 2>/dev/null | cut -d' ' -f1)"
[ -n "$etat" ] && [ "$etat" != Z ]
"""
PKILL = """#!/bin/bash
sig="$1"
etat="$(cat "$LEQG_DATA/plugins/LEQG/data.yml" 2>/dev/null | tr '\\n' ' ')"
echo "pkill $* | data.yml=$etat" >> "$JOURNAL"
[ -s "$FAUX_JAVA_PID" ] || exit 1
kill "$sig" "$(cat "$FAUX_JAVA_PID")" 2>/dev/null
"""
# tar qui fait le vrai travail puis répond FAUX_TAR_CODE (1 = « file changed as we read it »).
TAR = """#!/bin/bash
/usr/bin/env -u FAUX_TAR_CODE PATH=/usr/bin:/bin tar "$@"
rc=$?
if [ -n "${FAUX_TAR_PAUSE:-}" ]; then touch "$FAUX_TAR_PAUSE"; sleep 1.5; fi
exit "${FAUX_TAR_CODE:-$rc}"
"""
# mv qui échoue (ou fait une pause) sur le déplacement dont la source se termine par $FAUX_MV_CIBLE.
MV = """#!/bin/bash
src="${@: -2:1}"
case "$src" in
  *"$FAUX_MV_CIBLE")
    if [ -n "${FAUX_MV_PAUSE:-}" ]; then touch "$FAUX_MV_PAUSE"; sleep 1.5;
    else echo "mv : échec simulé" >&2; exit 1; fi ;;
esac
exec /usr/bin/env PATH=/usr/bin:/bin mv "$@"
"""
FAUX_JAVA = textwrap.dedent("""
    import os, sys, time
    cible = os.path.join(sys.argv[1], "plugins", "LEQG", "data.yml")
    while True:
        try:
            with open(cible + ".tmp", "w") as fh:
                fh.write(sys.argv[2] + "\\n")
            os.replace(cible + ".tmp", cible)
        except OSError:
            pass                       # dossier absent pendant l'échange : on réessaie
        time.sleep(0.02)
""")


@unittest.skipUnless(OUTILS, "bash, tar, gzip et flock sont nécessaires")
class ScriptsDuPack(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.base = Path(self._tmp.name)
        self.data = self.base / "data"
        self.bin = self.base / "bin"
        self.bin.mkdir()
        self.journal = self.base / "journal.txt"
        self.journal.write_text("")
        self.pid_file = self.base / "java.pid"
        self.java = None
        for name, body in (("rcon-cli", RCON_CLI), ("pgrep", PGREP), ("pkill", PKILL)):
            self.stub(name, body)
        self.env = {
            "PATH": f"{self.bin}:/usr/bin:/bin", "LEQG_DATA": str(self.data), "JOURNAL": str(self.journal),
            "FAUX_JAVA_PID": str(self.pid_file), "LANG": "C.UTF-8", "HOME": str(self.base),
        }
        # Garde-fou : pkill et pgrep DOIVENT être les faux (sinon un vrai « pkill -x java » toucherait
        # les serveurs de la machine).
        for cmd in ("pkill", "pgrep", "rcon-cli"):
            self.assertEqual(shutil.which(cmd, path=self.env["PATH"]), str(self.bin / cmd))
        self.make_world(self.data, "lueurs: 523")

    def tearDown(self):
        self.stop_java()
        self._tmp.cleanup()

    # ── outils ──
    def stub(self, name, body):
        path = self.bin / name
        path.write_text(body)
        path.chmod(0o755)

    @staticmethod
    def make_world(root: Path, state: str):
        (root / "world" / "region").mkdir(parents=True, exist_ok=True)
        (root / "world" / "level.dat").write_bytes(b"level " + state.encode())
        (root / "world" / "region" / "r.0.0.mca").write_bytes(os.urandom(4096))
        (root / "plugins" / "LEQG").mkdir(parents=True, exist_ok=True)
        (root / "plugins" / "LEQG" / "data.yml").write_text(state + "\n")
        # suivi des mises à jour des fichiers de configuration, anciennes versions et modèles : avec la partie
        (root / "plugins" / "LEQG" / "suivi-des-modeles.txt").write_text(f"chat.yml: {'a' * 64}\n# {state}\n")
        for sub in ("anciens", "modeles"):
            (root / "plugins" / "LEQG" / sub).mkdir(exist_ok=True)
        (root / "plugins" / "LEQG" / "anciens" / "chat-20261128-140512.yml").write_text(f"# ancien {state}\n")
        (root / "plugins" / "LEQG" / "modeles" / "pnj.yml").write_text(f"# modèle {state}\n")
        (root / "plugins" / "GravesX" / "data").mkdir(parents=True, exist_ok=True)
        (root / "plugins" / "GravesX" / "data" / "graves.mv.db").write_bytes(b"h2 " + state.encode())
        for f in ("whitelist.json", "ops.json", "banned-players.json", "banned-ips.json"):
            (root / f).write_text("[]")

    def make_archive(self, state: str) -> Path:
        src = self.base / "src-archive"
        self.make_world(src, state)
        archive = self.data / "sauvegardes" / "sauvegarde-2026-11-01_20h00.tar.gz"
        archive.parent.mkdir(parents=True, exist_ok=True)
        with tarfile.open(archive, "w:gz") as tar:
            for e in ("world", "plugins/LEQG", "plugins/GravesX/data", "whitelist.json", "ops.json",
                      "banned-players.json", "banned-ips.json"):
                tar.add(src / e, arcname=e)
        shutil.rmtree(src)
        return archive

    def start_java(self, state="lueurs: 523"):
        self.java = subprocess.Popen([sys.executable, "-I", "-c", FAUX_JAVA, str(self.data), state])
        self.pid_file.write_text(str(self.java.pid))
        time.sleep(0.2)

    def stop_java(self):
        if self.java and self.java.poll() is None:
            os.kill(self.java.pid, signal.SIGKILL)
            self.java.wait(5)

    def java_state(self) -> str:
        """« T » = gelé, « S »/« R » = tourne, « parti » = tué (et ramassé)."""
        if self.java.poll() is not None:
            return "parti"
        try:
            return Path(f"/proc/{self.java.pid}/stat").read_text().rsplit(")", 1)[1].split()[0]
        except OSError:
            return "parti"

    def run_in_group(self, script: Path, *args, marker: Path, signals, extra_env=None):
        """Lance le script dans son propre groupe de processus et, dès que `marker` apparaît, envoie
        `signals` à TOUT le groupe (ce que fait un terminal Web SSH qu'on ferme, ou un Ctrl+C)."""
        env = dict(self.env, **(extra_env or {}))
        p = subprocess.Popen(["bash", str(script), *args], env=env, stdout=subprocess.PIPE,
                             stderr=subprocess.PIPE, text=True, start_new_session=True)
        for _ in range(200):
            if marker.exists():
                break
            time.sleep(0.05)
        self.assertTrue(marker.exists(), "le moment visé n'est jamais arrivé")
        for sig in signals:
            os.killpg(p.pid, sig)
        out, err = p.communicate(timeout=60)
        return p.returncode, out, err

    def run_script(self, script: Path, *args, extra_env=None, timeout=60):
        env = dict(self.env, **(extra_env or {}))
        return subprocess.run(["bash", str(script), *args], env=env, capture_output=True, text=True,
                              timeout=timeout)

    def log(self) -> list[str]:
        return self.journal.read_text().splitlines()

    def data_yml(self) -> str:
        return (self.data / "plugins" / "LEQG" / "data.yml").read_text().strip()

    def archives(self) -> list[str]:
        return sorted(p.name for p in (self.data / "sauvegardes").glob("sauvegarde-*"))

    def annonces(self) -> list[str]:
        """Textes annoncés aux joueurs : toujours par « tellraw @a » en gris, jamais par « say » (« [Rcon] … »)."""
        log = self.log()
        self.assertFalse(any(l.startswith("rcon say") for l in log), log)
        out = []
        for l in log:
            if l.startswith("rcon tellraw"):
                self.assertTrue(l.startswith("rcon tellraw @a {"), l)
                component = json.loads(l[len("rcon tellraw @a "):])   # composant valide (JSON, donc SNBT aussi)
                self.assertEqual(component["color"], "gray", l)
                self.assertEqual(set(component), {"text", "color"}, l)
                out.append(component["text"])
        return out

    # ── sauvegarde ──
    def test_sauvegarde_accepte_le_code_1_de_tar(self):
        # Paper réécrit level.dat pendant l'archive → GNU tar répond 1, l'archive est pourtant complète.
        self.stub("tar", TAR)
        r = self.run_script(SAUVEGARDE, extra_env={"FAUX_TAR_CODE": "1"})
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("✔ Sauvegarde", r.stdout)
        names = self.archives()
        self.assertEqual(len(names), 1, names)
        self.assertTrue(names[0].endswith(".tar.gz"), names)
        with tarfile.open(self.data / "sauvegardes" / names[0]) as tar:
            members = set(tar.getnames())
        self.assertIn("world/level.dat", members)
        self.assertIn("plugins/LEQG/data.yml", members)
        self.assertIn("plugins/GravesX/data/graves.mv.db", members)
        for f in ("suivi-des-modeles.txt", "anciens/chat-20261128-140512.yml", "modeles/pnj.yml"):
            self.assertIn("plugins/LEQG/" + f, members)   # le suivi des fichiers de configuration est sauvegardé
        log = self.log()
        self.assertIn("rcon save-off", log)
        self.assertIn('rcon tellraw @a {"text":"Sauvegarde du monde terminée ✔","color":"gray"}', log)
        self.assertEqual(self.annonces(), ["Sauvegarde du monde terminée ✔"])
        self.assertEqual(log[-1], "rcon save-on")

    def test_sauvegarde_vraie_erreur_ne_laisse_rien(self):
        self.stub("tar", TAR)
        r = self.run_script(SAUVEGARDE, extra_env={"FAUX_TAR_CODE": "2"})
        self.assertEqual(r.returncode, 1)
        self.assertIn("La sauvegarde a échoué (tar, code 2)", r.stderr)
        self.assertEqual(self.archives(), [])          # ni archive, ni .tmp
        log = self.log()
        self.assertEqual(self.annonces(), ["Sauvegarde du monde interrompue ✘ : la partie continue normalement."])
        self.assertEqual(log[-1], "rcon save-on")

    def test_sauvegarde_coupee_en_route(self):
        # Connexion Web SSH coupée pendant l'archive : pas de .tmp gardé, et save-on quand même.
        self.stub("tar", TAR)
        marque = self.base / "tar-en-cours"
        rc, _, _ = self.run_in_group(SAUVEGARDE, marker=marque, signals=[signal.SIGHUP],
                                     extra_env={"FAUX_TAR_PAUSE": str(marque)})
        self.assertEqual(rc, 129)
        self.assertEqual(self.archives(), [])
        log = self.log()
        self.assertEqual(self.annonces(), ["Sauvegarde du monde interrompue ✘ : la partie continue normalement."])
        self.assertEqual(log[-1], "rcon save-on")

    def test_sauvegarde_supprime_un_vieux_tmp_et_garde_les_3_dernieres(self):
        dest = self.data / "sauvegardes"
        dest.mkdir(parents=True)
        (dest / "sauvegarde-2026-11-01_23h00.tar.gz.tmp").write_bytes(b"x" * 100000)   # sauvegarde avortée
        for i, name in enumerate(("2026-10-01_20h00", "2026-10-02_20h00", "2026-10-03_20h00")):
            p = dest / f"sauvegarde-{name}.tar.gz"
            p.write_bytes(b"ancienne")
            os.utime(p, (1_700_000_000 + i, 1_700_000_000 + i))
        r = self.run_script(SAUVEGARDE)
        self.assertEqual(r.returncode, 0, r.stderr)
        names = self.archives()
        self.assertEqual(len(names), 3, names)
        self.assertFalse(any(n.endswith(".tmp") for n in names), names)
        self.assertNotIn("sauvegarde-2026-10-01_20h00.tar.gz", names)   # la plus ancienne part

    def test_sauvegarde_serveur_eteint(self):
        r = self.run_script(SAUVEGARDE, extra_env={"FAUX_SERVEUR": "off"})
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertEqual(len(self.archives()), 1)
        self.assertEqual(self.annonces(), [])   # serveur éteint : personne à prévenir

    def test_sauvegarde_refusee_si_le_serveur_tourne_sans_repondre(self):
        # java tourne mais RCON ne répond pas (démarrage) : pas d'archive d'un monde en cours d'écriture.
        self.start_java()
        r = self.run_script(SAUVEGARDE, extra_env={"FAUX_SERVEUR": "off"})
        self.assertEqual(r.returncode, 1)
        self.assertIn("ne répond pas encore", r.stderr)
        self.assertEqual(self.archives(), [])

    def test_deux_sauvegardes_en_meme_temps(self):
        dest = self.data / "sauvegardes"
        dest.mkdir(parents=True)
        with open(dest / ".verrou", "w") as fh:
            fcntl.flock(fh, fcntl.LOCK_EX | fcntl.LOCK_NB)
            r = self.run_script(SAUVEGARDE)
        self.assertEqual(r.returncode, 1)
        self.assertIn("déjà en cours", r.stderr)
        self.assertEqual(self.archives(), [])
        self.assertNotIn("rcon save-off", self.log())

    # ── restauration ──
    def test_restauration_gagne_la_course_contre_la_sauvegarde_auto(self):
        # Le faux java réécrit data.yml (523) toutes les 20 ms : sans gel, il écraserait la restauration (22).
        archive = self.make_archive("lueurs: 22")
        self.start_java("lueurs: 523")
        r = self.run_script(RESTAURATION, str(archive))
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertIn("✔ Restauration faite", r.stdout)
        time.sleep(0.3)                                   # une éventuelle écriture tardive aurait eu lieu
        self.assertEqual(self.data_yml(), "lueurs: 22")
        self.assertEqual((self.data / "world" / "level.dat").read_bytes(), b"level lueurs: 22")
        leqg = self.data / "plugins" / "LEQG"             # suivi des fichiers de configuration restauré avec la partie
        self.assertIn("# lueurs: 22", (leqg / "suivi-des-modeles.txt").read_text())
        self.assertEqual((leqg / "anciens" / "chat-20261128-140512.yml").read_text(), "# ancien lueurs: 22\n")
        self.assertEqual((leqg / "modeles" / "pnj.yml").read_text(), "# modèle lueurs: 22\n")
        self.assertEqual(self.java_state(), "parti")
        log = self.log()
        stop = next(i for i, l in enumerate(log) if l.startswith("pkill -STOP -x java"))
        kill = next(i for i, l in enumerate(log) if l.startswith("pkill -9 -x java"))
        self.assertLess(log.index("rcon save-off"), stop)
        self.assertIn("data.yml=lueurs: 523", log[stop])  # gelé AVANT l'échange
        self.assertIn("data.yml=lueurs: 22", log[kill])   # tué APRÈS l'installation
        self.assertLess(stop, kill)
        # joueurs prévenus avant le gel, en gris et sans « [Rcon] »
        self.assertEqual(self.annonces(), ["Restauration d'une sauvegarde : le serveur redémarre dans quelques secondes…"])
        self.assertLess(next(i for i, l in enumerate(log) if l.startswith("rcon tellraw")), stop)
        anciens = list(self.data.glob("avant-restauration-*"))
        self.assertEqual(len(anciens), 1)
        self.assertEqual((anciens[0] / "plugins" / "LEQG" / "data.yml").read_text().strip(), "lueurs: 523")
        self.assertFalse((self.data / ".restauration-en-cours").exists())

    def assert_server_resumed_untouched(self, r):
        self.assertEqual(r.returncode, 1, r.stdout + r.stderr)
        self.assertNotIn(self.java_state(), ("T", "parti"))   # ni gelé, ni tué
        time.sleep(0.2)
        self.assertEqual(self.data_yml(), "lueurs: 523")       # la partie en cours continue
        self.assertEqual((self.data / "world" / "level.dat").read_bytes(), b"level lueurs: 523")
        self.assertFalse(any(l.startswith("pkill -9") for l in self.log()), self.log())
        self.assertIn("rcon save-on", self.log())
        self.assertFalse((self.data / ".restauration-en-cours").exists())

    def test_restauration_annulee_si_le_dossier_de_cote_echoue(self):
        # Gel réussi, mais le dossier de côté ne peut pas être créé : rien n'a bougé → le serveur repart.
        archive = self.make_archive("lueurs: 22")
        self.stub("mkdir", """#!/bin/bash
case "$*" in *avant-restauration*) echo "mkdir : échec simulé" >&2; exit 1;; esac
exec /usr/bin/env PATH=/usr/bin:/bin mkdir "$@"
""")
        self.start_java("lueurs: 523")
        r = self.run_script(RESTAURATION, str(archive))
        self.assertIn("Restauration annulée", r.stderr)
        self.assertTrue(any(l.startswith("pkill -CONT -x java") for l in self.log()), self.log())
        self.assertEqual(self.annonces(), ["Restauration d'une sauvegarde : le serveur redémarre dans quelques secondes…",
                                           "Restauration annulée : la partie continue."])
        self.assert_server_resumed_untouched(r)

    def test_restauration_annulee_si_le_premier_deplacement_echoue(self):
        archive = self.make_archive("lueurs: 22")
        self.stub("mv", MV)
        self.start_java("lueurs: 523")
        r = self.run_script(RESTAURATION, str(archive), extra_env={"FAUX_MV_CIBLE": "/data/world"})
        self.assertIn("Restauration annulée", r.stderr)
        self.assert_server_resumed_untouched(r)

    def test_restauration_sans_gel_possible_ne_touche_a_rien(self):
        # Le serveur répond mais ne peut pas être gelé : on n'échange surtout pas les fichiers sous ses pieds.
        archive = self.make_archive("lueurs: 22")
        self.start_java("lueurs: 523")
        self.pid_file.write_text("")                        # pkill ne trouve plus « java »
        r = self.run_script(RESTAURATION, str(archive))
        self.assertIn("Impossible de geler le serveur", r.stderr)
        self.pid_file.write_text(str(self.java.pid))
        self.assert_server_resumed_untouched(r)
        self.assertEqual(list(self.data.glob("avant-restauration-*")), [])

    def test_restauration_interrompue_pendant_l_echange(self):
        # Le monde actuel a déjà été mis de côté quand un déplacement échoue : le serveur gelé ne doit
        # surtout pas repartir sur des fichiers à moitié échangés → arrêt net, et le message dit quoi faire.
        archive = self.make_archive("lueurs: 22")
        self.stub("mv", MV)
        self.start_java("lueurs: 523")
        r = self.run_script(RESTAURATION, str(archive), extra_env={"FAUX_MV_CIBLE": "/data/plugins/LEQG"})
        self.assertNotEqual(r.returncode, 0)
        self.assertIn("Restauration interrompue", r.stderr)
        self.assertIn("relance la même commande", r.stderr)
        self.assertEqual(self.java_state(), "parti")
        self.assertTrue(any(l.startswith("pkill -9 -x java") for l in self.log()), self.log())
        self.assertFalse(any(l.startswith("pkill -CONT") for l in self.log()), self.log())

    def test_restauration_insensible_a_la_connexion_coupee(self):
        # SIGHUP + SIGINT à tout le groupe (Web SSH fermé, Ctrl+C) en plein échange : il va jusqu'au bout.
        archive = self.make_archive("lueurs: 22")
        self.stub("mv", MV)
        marque = self.base / "mv-en-cours"
        self.start_java("lueurs: 523")
        rc, out, err = self.run_in_group(RESTAURATION, str(archive), marker=marque,
                                         signals=[signal.SIGHUP, signal.SIGINT],
                                         extra_env={"FAUX_MV_CIBLE": "plugins/LEQG", "FAUX_MV_PAUSE": str(marque)})
        self.assertEqual(rc, 0, out + err)
        self.assertEqual(self.data_yml(), "lueurs: 22")
        self.assertEqual(self.java_state(), "parti")

    def test_restauration_serveur_eteint(self):
        archive = self.make_archive("lueurs: 22")
        r = self.run_script(RESTAURATION, str(archive), extra_env={"FAUX_SERVEUR": "off"})
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("Démarre le serveur", r.stdout)
        self.assertEqual(self.data_yml(), "lueurs: 22")
        self.assertFalse(any(l.startswith("pkill") for l in self.log()), self.log())

    def test_restauration_refuse_une_archive_etrangere(self):
        bad = self.base / "pas-une-sauvegarde.tar.gz"
        src = self.base / "x"
        src.mkdir()
        (src / "note.txt").write_text("rien")
        with tarfile.open(bad, "w:gz") as tar:
            tar.add(src / "note.txt", arcname="note.txt")
        self.start_java()
        r = self.run_script(RESTAURATION, str(bad))
        self.assertEqual(r.returncode, 1)
        self.assertIn("ne contient pas world/level.dat", r.stderr)
        self.assertEqual(self.log(), [])                  # rien envoyé au serveur, rien gelé
        self.assertEqual(self.data_yml(), "lueurs: 523")


if __name__ == "__main__":
    unittest.main()
