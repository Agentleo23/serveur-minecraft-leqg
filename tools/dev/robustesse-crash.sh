#!/usr/bin/env bash
# Test de crash (kill -9) de LEQG : boucle « démarrer → modifier l'état en continu → tuer la JVM au hasard »
# puis vérifie que data.yml (et data.yml.bak) restent lisibles et que l'état se recharge.
# Usage : robustesse-crash.sh <dossier> <port> <port-rcon> <LEQG.jar> <iterations>
# Conseil : mettre « sauvegarde-auto-secondes: 10 » dans <dossier>/plugins/LEQG/config.yml (sauvegardes fréquentes).
# L'état modifié : le mute (puis l'unmute) d'un joueur déjà venu, « Fantome », qu'un bot fait passer une fois sur le
# serveur au premier tour (tools/dev/bot/smoke.js ; node_modules du dossier bot nécessaire).
set -uo pipefail
TOOLS=$(cd "$(dirname "$0")" && pwd)
DIR=$1; PORT=$2; RCON=$3; JAR=$4; N=${5:-5}
DATA="$DIR/plugins/LEQG/data.yml"
check_yaml() { python3 -c "import sys,yaml; d=yaml.safe_load(open(sys.argv[1],encoding='utf-8')); print('version=%s joueurs=%d muets=%d modules=%s' % (d.get('version'), len(d.get('joueurs') or {}), len(d.get('mutes') or {}), ','.join(sorted((d.get('modules') or {}).keys()))))" "$1"; }
for i in $(seq 1 "$N"); do
  bash "$TOOLS/start-test-server.sh" "$DIR" "$PORT" "$RCON" "$JAR" >/dev/null 2>&1 || { echo "[$i] DÉMARRAGE IMPOSSIBLE"; tail -20 "$DIR/server.log"; exit 1; }
  grep -a "Partie chargée\|restaurée\|restauré depuis\|MODE SÉCURITÉ\|illisible" "$DIR/server.log" | tail -2 | sed "s/^/[$i] /"
  if [ "$i" = 1 ]; then
    (cd "$TOOLS/bot" && timeout 60 node smoke.js "$PORT" Fantome >/dev/null 2>&1) || echo "[$i] (bot Fantome : échec de connexion)"
  fi
  JPID=$(pgrep -P "$(cat "$DIR/server.pid")" java || true)
  # modifications continues (mute / unmute de Fantome, data.yml marqué à écrire) pendant 5 à 25 s, puis kill -9 au hasard
  DELAY=$(( (RANDOM % 200) + 50 ))
  END=$(( $(date +%s%N) / 1000000 + DELAY * 100 ))
  K=0
  while [ $(( $(date +%s%N) / 1000000 )) -lt $END ]; do
    K=$((K+1))
    if [ $((K % 2)) = 1 ]; then CMD="mute Fantome 10 crash $K"; else CMD="unmute Fantome"; fi
    python3 "$TOOLS/rcon.py" --port "$RCON" "$CMD" >/dev/null 2>&1
    sleep 0.2
  done
  BEFORE=$(python3 "$TOOLS/rcon.py" --port "$RCON" "leqg info" 2>/dev/null | grep -o "[0-9]* muets*")
  kill -9 "$JPID"; sleep 1; kill "$(cat "$DIR/server.pid")" 2>/dev/null
  echo "[$i] tué après $((DELAY / 10)) s, $K modifications ; en mémoire : $BEFORE"
  echo -n "[$i] data.yml : "; check_yaml "$DATA" || echo "ILLISIBLE"
  [ -f "$DATA.bak" ] && { echo -n "[$i] data.yml.bak : "; check_yaml "$DATA.bak" || echo "ILLISIBLE"; }
  ls "$DIR/plugins/LEQG/" | grep -v "\.yml$" | tr '\n' ' '; echo
  sleep 1
done
