#!/usr/bin/env bash
# Serveur de test neuf (--prod) avec le module Discord ACTIF, pour rejouer les autres bancs et prouver qu'il
# n'interfère pas (docs/dev/TESTING.md, « Le lien avec Discord »).
# Usage : serveur-actif.sh <dossier> <port-jeu> <port-rcon> <port-api> <LEQG.jar> [MiniJeuxTest.jar]
#   avec MiniJeuxTest.jar : il est posé dans plugins/ et jeux.essai.visible passe à true (bancs B, comme d'habitude).
# LEQG_TEST_CACHE doit être défini. Le serveur reste allumé.
set -euo pipefail
D=$1; P=$2; R=$3; A=$4; JAR=$5; MJ=${6:-}
TOOLS=$(cd "$(dirname "$0")/.." && pwd)
"$TOOLS/start-test-server.sh" "$D" "$P" "$R" "$JAR" --fresh --prod
"$TOOLS/stop-test-server.sh" "$D" "$R"
sed -i 's/^actif: false$/actif: true/; s/^  port: 0$/  port: '"$A"'/' "$D/plugins/LEQG/discord.yml"
if [ -n "$MJ" ]; then
  cp "$MJ" "$D/plugins/"
  python3 - "$D/plugins/LEQG/minijeux.yml" <<'PY'
import sys
p = sys.argv[1]; s = open(p, encoding='utf-8').read()
s = s.replace("  essai:\n    visible: false", "  essai:\n    visible: true", 1)
open(p, 'w', encoding='utf-8').write(s)
PY
fi
"$TOOLS/start-test-server.sh" "$D" "$P" "$R" "$JAR" --prod
python3 "$TOOLS/rcon.py" --port "$R" --password test "leqg discord diag"
