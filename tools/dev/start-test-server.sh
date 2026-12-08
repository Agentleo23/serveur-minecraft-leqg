#!/usr/bin/env bash
# Usage: start-test-server.sh <dir> <game-port> <rcon-port> <path/to/LEQG.jar> [options]
# Starts a throwaway Paper 26.3 test server (offline mode, RCON password "test") in the background.
# The voice chat UDP port is game-port+1000 (or $LEQG_VOICE_PORT). Logs: <dir>/server.log (the previous run's log: <dir>/server.log.prev).
# Prints "READY port=… rcon=… pid=…" once THIS run has logged "Done (" and its RCON answers (exit 0); otherwise
# "SERVER DIED" or "TIMEOUT waiting for server" with the end of the log (exit 1).
# Options:
#   --fresh           delete <dir> first (brand new world)
#   --no-via          do not install ViaVersion/ViaBackwards (no mineflayer bots then)
#   --sans-voicechat  start WITHOUT Simple Voice Chat (removes its jar from <dir>/plugins)
#   --sans-gravesx    start WITHOUT GravesX (removes its jar from <dir>/plugins)
#   --garder-jar      keep <dir>/plugins/LEQG.jar if it exists (relaunch after an automatic update, like Minestrator)
#   --prod            production view/simulation distances (8/6, like server/leqg.env) instead of 6/4, AND the
#                     production plugin configs of the server pack (server/pack/plugins: GravesX, voicechat),
#                     copied when missing (so also right after --fresh, which wipes <dir>)
# Environment: LEQG_TEST_XMX (default 2G) = Java heap, e.g. LEQG_TEST_XMX=4G like production (MEMORY=4G).
#   LEQG's automatic update (2.13.2+) is switched OFF on test servers (-Dleqg.maj.auto=false), so that a bench never
#   downloads a version from GitHub nor restarts on its own; LEQG_MAJ_AUTO=1 keeps the real behaviour (config.yml,
#   real address). LEQG_JAVA_OPTS = extra JVM options (e.g. -Dleqg.maj.url=http://127.0.0.1:29950/derniere.json
#   -Dleqg.maj.delai-secondes=5, see docs/dev/TESTING.md, maj-auto-banc.js).
set -euo pipefail
TOOLS=$(cd "$(dirname "$0")" && pwd); CACHE="${LEQG_TEST_CACHE:?définir LEQG_TEST_CACHE (dossier avec paper.jar, libraries/, mojang-cache/, plugins/, testplugins/)}"
DIR=$1; PORT=$2; RCON=$3; JAR=$4; shift 4
FRESH=0; VIA=1; NOVC=0; NOGRAVES=0; PROD=0; KEEPJAR=0
for a in "$@"; do case $a in --fresh) FRESH=1;; --no-via) VIA=0;; --sans-voicechat) NOVC=1;; --sans-gravesx) NOGRAVES=1;; --prod) PROD=1;; --garder-jar) KEEPJAR=1;; esac; done
if [ "$FRESH" = 1 ]; then rm -rf "$DIR"; fi
mkdir -p "$DIR/plugins/voicechat"
if [ "$PROD" = 1 ]; then
  REPO=$(cd "$TOOLS/../.." && pwd)
  cp -r --update=none "$REPO"/server/pack/plugins/. "$DIR/plugins/"
fi
cp --update=none "$CACHE/paper.jar" "$DIR/paper.jar"
[ -d "$DIR/libraries" ] || cp -r "$CACHE/libraries" "$DIR/libraries"
[ -d "$DIR/cache" ] || cp -r "$CACHE/mojang-cache" "$DIR/cache"
cp "$CACHE"/plugins/*.jar "$DIR/plugins/"
if [ "$NOVC" = 1 ]; then rm -f "$DIR"/plugins/voicechat-*.jar; fi
if [ "$NOGRAVES" = 1 ]; then rm -f "$DIR"/plugins/GravesX-*.jar; fi
# LEQG_GRAVESX_LIB=<dossier> : bibliothèques de GravesX déjà téléchargées (plugins/GravesX/lib d'un autre serveur du
# banc), recopiées si elles manquent : GravesX ne les retélécharge pas (Maven Central répond parfois 429 ou lentement)
if [ -n "${LEQG_GRAVESX_LIB:-}" ] && [ -d "$LEQG_GRAVESX_LIB" ] && [ ! -d "$DIR/plugins/GravesX/lib" ]; then
  mkdir -p "$DIR/plugins/GravesX"; cp -r "$LEQG_GRAVESX_LIB" "$DIR/plugins/GravesX/lib"
fi
if [ "$VIA" = 1 ]; then cp "$CACHE"/testplugins/*.jar "$DIR/plugins/"; else rm -f "$DIR"/plugins/ViaVersion*.jar "$DIR"/plugins/ViaBackwards*.jar; fi
if [ "$KEEPJAR" = 1 ] && [ -f "$DIR/plugins/LEQG.jar" ]; then :; else rm -f "$DIR"/plugins/LEQG*.jar; cp "$JAR" "$DIR/plugins/LEQG.jar"; fi
echo "eula=true" > "$DIR/eula.txt"
if [ "$PROD" = 1 ]; then VIEW=8; SIM=6; else VIEW=6; SIM=4; fi
if [ ! -f "$DIR/server.properties" ]; then
cat > "$DIR/server.properties" <<P
online-mode=false
enable-rcon=true
rcon.password=test
rcon.port=$RCON
server-port=$PORT
view-distance=$VIEW
simulation-distance=$SIM
spawn-protection=0
level-seed=leqg-test
difficulty=normal
max-players=20
white-list=false
enforce-whitelist=false
P
else
sed -i "s/^view-distance=.*/view-distance=$VIEW/; s/^simulation-distance=.*/simulation-distance=$SIM/" "$DIR/server.properties"
fi
VC="$DIR/plugins/voicechat/voicechat-server.properties"
VPORT=${LEQG_VOICE_PORT:-$((PORT+1000))}
if [ -f "$VC" ]; then sed -i "s/^port=.*/port=$VPORT/" "$VC"; else echo "port=$VPORT" > "$VC"; fi
if [ -f "$DIR/server.pid" ] && kill -0 "$(cat "$DIR/server.pid")" 2>/dev/null; then echo "already running (pid $(cat "$DIR/server.pid"))"; exit 0; fi
cd "$DIR"
XMX="${LEQG_TEST_XMX:-2G}"
# Keep the previous log and empty server.log HERE, before starting: the "> server.log" below only happens in the
# background child, so the "Done (" check could otherwise still read the previous run's log (READY too early).
if [ -f server.log ]; then mv -f server.log server.log.prev; fi
: > server.log
MAJOPT="-Dleqg.maj.auto=false"; if [ "${LEQG_MAJ_AUTO:-0}" = 1 ]; then MAJOPT=""; fi
# shellcheck disable=SC2086
nohup timeout 3600 /opt/jdk25/bin/java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Xms512M "-Xmx$XMX" $MAJOPT ${LEQG_JAVA_OPTS:-} -jar paper.jar --nogui > server.log 2>&1 < /dev/null &
echo $! > server.pid
# READY = "Done (" in this run's log, then RCON answers (port and password of server.properties; rcon.py exit
# code 1 = not reachable yet, 2 = password refused, which still means RCON is up).
RPORT=$(sed -n 's/^rcon\.port=//p' server.properties | tail -1); RPASS=$(sed -n 's/^rcon\.password=//p' server.properties | tail -1)
RCON_ON=0; if grep -q '^enable-rcon=true' server.properties; then RCON_ON=1; fi
DONE=0
for i in $(seq 1 240); do
  if [ "$DONE" = 0 ] && grep -q "Done (" server.log; then DONE=1; fi
  if [ "$DONE" = 1 ]; then
    RC=0; [ "$RCON_ON" = 0 ] || python3 "$TOOLS/rcon.py" --port "${RPORT:-$RCON}" --password "$RPASS" list >/dev/null 2>&1 || RC=$?
    if [ "$RC" != 1 ]; then echo "READY port=$PORT rcon=$RCON pid=$(cat server.pid)"; exit 0; fi
  fi
  if ! kill -0 "$(cat server.pid)" 2>/dev/null; then echo "SERVER DIED"; tail -40 server.log; exit 1; fi
  sleep 1
done
echo "TIMEOUT waiting for server"; tail -40 server.log; exit 1
