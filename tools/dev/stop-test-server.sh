#!/usr/bin/env bash
# Usage: stop-test-server.sh <dir> <rcon-port>
DIR=$1; RCON=$2; TOOLS=$(cd "$(dirname "$0")" && pwd)
python3 "$TOOLS/rcon.py" --port "$RCON" stop >/dev/null 2>&1 || true
for i in $(seq 1 30); do [ -f "$DIR/server.pid" ] && kill -0 "$(cat "$DIR/server.pid")" 2>/dev/null || { echo stopped; exit 0; }; sleep 1; done
kill "$(cat "$DIR/server.pid")" 2>/dev/null; echo killed
