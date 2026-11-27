#!/usr/bin/env bash
# Usage: start-test-server.sh <dir> <game-port> <rcon-port> <path/to/LEQG.jar> [--fresh] [--no-via]
# Starts a throwaway Paper 26.3 test server (offline mode, RCON password "test") in the background.
# The voice chat UDP port is game-port+1000. Logs: <dir>/server.log. Waits until "Done".
set -euo pipefail
TOOLS=$(cd "$(dirname "$0")" && pwd); CACHE="${LEQG_TEST_CACHE:?définir LEQG_TEST_CACHE (dossier avec paper.jar, libraries/, mojang-cache/, plugins/, testplugins/)}"
DIR=$1; PORT=$2; RCON=$3; JAR=$4; shift 4
FRESH=0; VIA=1
for a in "$@"; do case $a in --fresh) FRESH=1;; --no-via) VIA=0;; esac; done
if [ "$FRESH" = 1 ]; then rm -rf "$DIR"; fi
mkdir -p "$DIR/plugins/voicechat"
cp --update=none "$CACHE/paper.jar" "$DIR/paper.jar"
[ -d "$DIR/libraries" ] || cp -r "$CACHE/libraries" "$DIR/libraries"
[ -d "$DIR/cache" ] || cp -r "$CACHE/mojang-cache" "$DIR/cache"
cp "$CACHE"/plugins/*.jar "$DIR/plugins/"
if [ "$VIA" = 1 ]; then cp "$CACHE"/testplugins/*.jar "$DIR/plugins/"; fi
rm -f "$DIR"/plugins/LEQG*.jar; cp "$JAR" "$DIR/plugins/LEQG.jar"
echo "eula=true" > "$DIR/eula.txt"
if [ ! -f "$DIR/server.properties" ]; then
cat > "$DIR/server.properties" <<P
online-mode=false
enable-rcon=true
rcon.password=test
rcon.port=$RCON
server-port=$PORT
view-distance=6
simulation-distance=4
spawn-protection=0
level-seed=leqg-test
difficulty=normal
max-players=20
white-list=false
enforce-whitelist=false
P
fi
VC="$DIR/plugins/voicechat/voicechat-server.properties"
if [ -f "$VC" ]; then sed -i "s/^port=.*/port=$((PORT+1000))/" "$VC"; else echo "port=$((PORT+1000))" > "$VC"; fi
if [ -f "$DIR/server.pid" ] && kill -0 "$(cat "$DIR/server.pid")" 2>/dev/null; then echo "already running (pid $(cat "$DIR/server.pid"))"; exit 0; fi
cd "$DIR"
nohup timeout 3600 /opt/jdk25/bin/java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Xms512M -Xmx2G -jar paper.jar --nogui > server.log 2>&1 < /dev/null &
echo $! > server.pid
for i in $(seq 1 120); do
  if grep -q "Done (" server.log; then echo "READY port=$PORT rcon=$RCON pid=$(cat server.pid)"; exit 0; fi
  if ! kill -0 "$(cat server.pid)" 2>/dev/null; then echo "SERVER DIED"; tail -40 server.log; exit 1; fi
  sleep 2
done
echo "TIMEOUT waiting for server"; tail -40 server.log; exit 1
