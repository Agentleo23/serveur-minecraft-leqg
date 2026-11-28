#!/usr/bin/env bash
# Test de crash (kill -9) de LEQG : boucle « démarrer → modifier l'état en continu → tuer la JVM au hasard »
# puis vérifie que data.yml (et data.yml.bak) restent lisibles et que la partie se recharge.
# Usage : robustesse-crash.sh <dossier> <port> <port-rcon> <LEQG.jar> <iterations>
# Conseil : mettre « sauvegarde-auto-secondes: 10 » dans <dossier>/plugins/LEQG/config.yml (sauvegardes fréquentes).
set -uo pipefail
TOOLS=$(cd "$(dirname "$0")" && pwd)
DIR=$1; PORT=$2; RCON=$3; JAR=$4; N=${5:-5}
DATA="$DIR/plugins/LEQG/data.yml"
check_yaml() { python3 -c "import sys,yaml; d=yaml.safe_load(open(sys.argv[1],encoding='utf-8')); print('lueurs=%s chunks=%d modules=%s' % (d['lueurs'], len(d['brume']['chunks']), ','.join(sorted(d.get('modules',{}).keys()))))" "$1"; }
for i in $(seq 1 "$N"); do
  bash "$TOOLS/start-test-server.sh" "$DIR" "$PORT" "$RCON" "$JAR" >/dev/null 2>&1 || { echo "[$i] DÉMARRAGE IMPOSSIBLE"; tail -20 "$DIR/server.log"; exit 1; }
  grep -a "Partie chargée\|restaurée\|MODE SÉCURITÉ\|illisible" "$DIR/server.log" | tail -2 | sed "s/^/[$i] /"
  JPID=$(pgrep -P "$(cat "$DIR/server.pid")" java || true)
  # modifications continues (Lueurs + 1, chunk libéré) pendant 5 à 25 s, puis kill -9 au hasard
  DELAY=$(( (RANDOM % 200) + 50 ))
  END=$(( $(date +%s%N) / 1000000 + DELAY * 100 ))
  K=0
  while [ $(( $(date +%s%N) / 1000000 )) -lt $END ]; do
    K=$((K+1))
    python3 "$TOOLS/rcon.py" --port "$RCON" "leqg lueurs donner 1" "leqg brume liberer $((K % 50 + 300)) $i 0" >/dev/null 2>&1
    sleep 0.2
  done
  BEFORE=$(python3 "$TOOLS/rcon.py" --port "$RCON" "leqg info" 2>/dev/null | grep -o "Lueurs : [0-9]*")
  kill -9 "$JPID"; sleep 1; kill "$(cat "$DIR/server.pid")" 2>/dev/null
  echo "[$i] tué après $((DELAY / 10)) s, $K modifications ; en mémoire : $BEFORE"
  echo -n "[$i] data.yml : "; check_yaml "$DATA" || echo "ILLISIBLE"
  [ -f "$DATA.bak" ] && { echo -n "[$i] data.yml.bak : "; check_yaml "$DATA.bak" || echo "ILLISIBLE"; }
  ls "$DIR/plugins/LEQG/" | grep -v "\.yml$" | tr '\n' ' '; echo
  sleep 1
done
