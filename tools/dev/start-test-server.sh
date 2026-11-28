#!/usr/bin/env bash
# Usage: start-test-server.sh <dir> <game-port> <rcon-port> <path/to/LEQG.jar> [options]
# Starts a throwaway Paper 26.3 test server (offline mode, RCON password "test") in the background.
# The voice chat UDP port is game-port+1000. Logs: <dir>/server.log. Waits until "Done".
# Options:
#   --fresh           delete <dir> first (brand new world)
#   --no-via          do not install ViaVersion/ViaBackwards (no mineflayer bots then)
#   --sans-voicechat  start WITHOUT Simple Voice Chat (removes its jar from <dir>/plugins)
#   --sans-gravesx    start WITHOUT GravesX (removes its jar from <dir>/plugins)
#   --prod            production view/simulation distances (8/6, like server/leqg.env) instead of 6/4, AND the
#                     production plugin configs of the server pack (server/pack/plugins: GravesX, voicechat),
#                     copied when missing (so also right after --fresh, which wipes <dir>)
# Environment: LEQG_TEST_XMX (default 2G) = Java heap, e.g. LEQG_TEST_XMX=4G like production (MEMORY=4G).
set -euo pipefail
TOOLS=$(cd "$(dirname "$0")" && pwd); CACHE="${LEQG_TEST_CACHE:?définir LEQG_TEST_CACHE (dossier avec paper.jar, libraries/, mojang-cache/, plugins/, testplugins/)}"
DIR=$1; PORT=$2; RCON=$3; JAR=$4; shift 4
FRESH=0; VIA=1; NOVC=0; NOGRAVES=0; PROD=0
for a in "$@"; do case $a in --fresh) FRESH=1;; --no-via) VIA=0;; --sans-voicechat) NOVC=1;; --sans-gravesx) NOGRAVES=1;; --prod) PROD=1;; esac; done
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
if [ "$VIA" = 1 ]; then cp "$CACHE"/testplugins/*.jar "$DIR/plugins/"; else rm -f "$DIR"/plugins/ViaVersion*.jar "$DIR"/plugins/ViaBackwards*.jar; fi
rm -f "$DIR"/plugins/LEQG*.jar; cp "$JAR" "$DIR/plugins/LEQG.jar"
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
if [ -f "$VC" ]; then sed -i "s/^port=.*/port=$((PORT+1000))/" "$VC"; else echo "port=$((PORT+1000))" > "$VC"; fi
if [ -f "$DIR/server.pid" ] && kill -0 "$(cat "$DIR/server.pid")" 2>/dev/null; then echo "already running (pid $(cat "$DIR/server.pid"))"; exit 0; fi
cd "$DIR"
XMX="${LEQG_TEST_XMX:-2G}"
nohup timeout 3600 /opt/jdk25/bin/java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Xms512M "-Xmx$XMX" -jar paper.jar --nogui > server.log 2>&1 < /dev/null &
echo $! > server.pid
for i in $(seq 1 120); do
  if grep -q "Done (" server.log; then echo "READY port=$PORT rcon=$RCON pid=$(cat server.pid)"; exit 0; fi
  if ! kill -0 "$(cat server.pid)" 2>/dev/null; then echo "SERVER DIED"; tail -40 server.log; exit 1; fi
  sleep 2
done
echo "TIMEOUT waiting for server"; tail -40 server.log; exit 1
