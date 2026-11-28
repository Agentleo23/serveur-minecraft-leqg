#!/usr/bin/env bash
# Recompile le plugin et redémarre le serveur de test (même monde).
# Usage : rebuild-restart.sh [--skip-tests]
set -e
ROOT=$(cd "$(dirname "$0")/../../.." && pwd)
DIR=${TS_DIR:?définir TS_DIR (dossier du serveur de test)}
PORT=${PORT:-25612}
RCON=${RCON:-25712}
export JAVA_HOME=/opt/jdk25 PATH=/opt/jdk25/bin:$PATH
cd "$ROOT/plugin"
if [ "$1" = "--skip-tests" ]; then
  mvn -q -B -o package -DskipTests 2>&1 | grep -v -e "Picked up" -e "Unsafe" -e HiddenClass -e "will be removed" || true
else
  mvn -q -B -o package 2>&1 | grep -v -e "Picked up" -e "Unsafe" -e HiddenClass -e "will be removed" || true
fi
bash "$ROOT/tools/dev/stop-test-server.sh" "$DIR" "$RCON"
JAR=$(ls -1 "$ROOT"/plugin/target/LEQG-*.jar | grep -v -E -- '-(sources|javadoc)\.jar$' | head -n 1)
bash "$ROOT/tools/dev/start-test-server.sh" "$DIR" "$PORT" "$RCON" "$JAR" | tail -1
