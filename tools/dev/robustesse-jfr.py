#!/usr/bin/env python3
"""Résume un enregistrement JFR du serveur de test : part du thread principal passée dans LEQG, par point d'entrée.

Usage : robustesse-jfr.py <fichier.jfr> [thread]   (thread par défaut : « Server thread »)
Lit la sortie texte de `jfr print --events jdk.ExecutionSample --stack-depth 96` en flux (pas de JSON géant).
Pour chaque échantillon du thread : le cadre fr.leqg le plus EXTÉRIEUR (point d'entrée : écouteur, tâche...) et le
plus INTÉRIEUR (là où le temps est passé), plus la méthode non-LEQG appelée en dernier (API Bukkit coûteuse...).
"""
import collections
import re
import subprocess
import sys

jfr, thread = sys.argv[1], (sys.argv[2] if len(sys.argv) > 2 else "Server thread")
proc = subprocess.Popen(["/opt/jdk25/bin/jfr", "print", "--events", "jdk.ExecutionSample", "--stack-depth", "96", jfr],
                        stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, encoding="utf-8", errors="replace")
total = 0
in_thread = 0
leqg = 0
entry = collections.Counter()
inner = collections.Counter()
callee = collections.Counter()
frame_re = re.compile(r"^\s+([\w$.<>/]+)\(")
cur_thread = None
frames = []
in_stack = False


def flush():
    global total, in_thread, leqg
    total += 1
    if cur_thread != thread:
        return
    in_thread += 1
    idx = [i for i, f in enumerate(frames) if f.startswith("fr.leqg.")]
    if not idx:
        return
    leqg += 1
    entry[frames[idx[-1]]] += 1
    inner[frames[idx[0]]] += 1
    if idx[0] > 0:
        callee[frames[idx[0]] + " → " + frames[idx[0] - 1]] += 1


for line in proc.stdout:
    if line.startswith("jdk.ExecutionSample"):
        cur_thread, frames, in_stack = None, [], False
    elif "sampledThread = " in line:
        m = re.search(r'sampledThread = "([^"]+)"', line)
        cur_thread = m.group(1) if m else None
    elif "stackTrace = [" in line:
        in_stack = True
    elif in_stack and line.strip() == "]":
        in_stack = False
    elif in_stack:
        m = frame_re.match(line)
        if m:
            frames.append(m.group(1))
    elif line.startswith("}"):
        flush()
proc.wait()
print(f"échantillons : {total} au total, {in_thread} sur « {thread} », dont {leqg} dans LEQG"
      f" ({100.0 * leqg / max(1, in_thread):.1f} % du thread)")
print("\nPoints d'entrée LEQG (cadre le plus extérieur) :")
for k, v in entry.most_common(15):
    print(f"  {v:6d}  {100.0 * v / max(1, in_thread):5.2f} %  {k}")
print("\nMéthodes LEQG où le temps est passé (cadre le plus intérieur) :")
for k, v in inner.most_common(15):
    print(f"  {v:6d}  {100.0 * v / max(1, in_thread):5.2f} %  {k}")
print("\nAppels sortants les plus coûteux (LEQG → API) :")
for k, v in callee.most_common(12):
    print(f"  {v:6d}  {100.0 * v / max(1, in_thread):5.2f} %  {k}")
