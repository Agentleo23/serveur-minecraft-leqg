#!/usr/bin/env bash
# Vérifie un monde né avec les datapacks de génération (banc tools/dev/monde-banc.sh --datapacks) :
#   - level.dat et world/datapacks (tools/dev/monde-datapacks.py) : Tectonic, Dungeons and Taverns et Towns and Towers
#     activés, rien d'autre, aucun datapack de Stardust Labs ni Terratonic (licence : pas d'usage dans un projet fait
#     avec une IA) ;
#   - journaux du serveur (logs/) : le monde est né avec les trois datapacks (lignes « Found new data pack … » du
#     démarrage qui a créé le monde) et aucune erreur de chargement de datapack ;
#   - « locate » : constructions de Dungeons and Taverns et de Towns and Towers, village et chambre des épreuves,
#     Nether (forteresse, bastion, constructions de D&T), End de Minecraft (biomes de l'End, cité de l'End).
# Valable pour toute graine.
# Usage : monde-verifier.sh <dossier-serveur> <port-rcon>
# Sortie 0 si tout passe ; chaque contrôle est écrit « OK » ou « ÉCHEC » avec la réponse du serveur.
set -uo pipefail
TOOLS=$(cd "$(dirname "$0")" && pwd)
DIR=${1:?dossier du serveur}; RCON=${2:?port RCON}
FAILS=0
ok() { echo "OK    $1"; }
ko() { echo "ÉCHEC $1"; FAILS=$((FAILS + 1)); }
rc() { python3 "$TOOLS/rcon.py" --port "$RCON" --password test "$@" 2>&1 | tail -n +2; }

python3 "$TOOLS/rcon.py" --port "$RCON" --password test "save-all flush" >/dev/null 2>&1
# 1. Datapacks du monde (level.dat, world/datapacks)
OUT=$(python3 -I "$TOOLS/monde-datapacks.py" "$DIR"); CODE=$?
echo "$OUT"
FAILS=$((FAILS + $(echo "$OUT" | grep -c '^ÉCHEC')))
if [ "$CODE" = 2 ] && ! echo "$OUT" | grep -q '^ÉCHEC'; then FAILS=$((FAILS + 1)); fi

# 2. Journaux : tous ceux de logs/ (Paper archive les anciens en .log.gz). Le démarrage qui crée le monde choisit le
#    point d'apparition (« Selecting spawn point ») : ses lignes « Found new data pack » doivent citer les trois zips.
BORN=""
for f in "$DIR"/logs/*.log.gz "$DIR"/logs/latest.log; do
  [ -f "$f" ] || continue
  LOG=$(zcat -f "$f")
  if echo "$LOG" | grep -q "Selecting spawn point for level 'ServerLevel\[world\]'\|Selecting spawn point for level 'minecraft:overworld'"; then
    BORN="$f"
    FOUND_DP=$(echo "$LOG" | grep -o "Found new data pack file/[^,]*" | sed 's/Found new data pack //' | tr '\n' ';')
  fi
done
if [ -z "$BORN" ]; then
  ko "journal de la création du monde introuvable dans $DIR/logs (ligne « Selecting spawn point … »)"
else
  MISSING=""
  for p in "tectonic" "Dungeons and Taverns" "t_and_t"; do
    echo "$FOUND_DP" | grep -q "file/$p" || MISSING="$MISSING $p"
  done
  if [ -z "$MISSING" ]; then ok "le monde est né avec les trois datapacks ($(basename "$BORN") : $FOUND_DP)"
  else ko "le monde n'est pas né avec :$MISSING ($(basename "$BORN") : ${FOUND_DP:-aucune ligne « Found new data pack »})"; fi
fi
BAD=$(for f in "$DIR"/logs/*.log.gz "$DIR"/logs/latest.log; do [ -f "$f" ] && zcat -f "$f"; done \
  | grep -E "Failed to load datapacks|Errors in currently selected data packs|Couldn't load .*(tag|registry)|Unknown registry element|Failed to parse" | head -3)
if [ -z "$BAD" ]; then ok "aucune erreur de datapack dans les journaux"; else ko "erreurs de datapack : $BAD"; fi

# 3. Constructions et dimensions
check() {  # check <libellé> <commande> : réussit si la réponse dit « The nearest … »
  local out; out=$(rc "$2")
  if echo "$out" | grep -q "The nearest"; then ok "$1 — $(echo "$out" | head -1)"; else ko "$1 — $(echo "$out" | head -1)"; fi
}
check "Dungeons and Taverns : taverne" "locate structure #nova_structures:taverns"
check "Dungeons and Taverns : construction de la Surface" "locate structure #nova_structures:nova_structures_overworld"
check "Towns and Towers : ville" "locate structure #towns_and_towers:town"
check "village" "locate structure #minecraft:village"
check "chambre des épreuves" "locate structure minecraft:trial_chambers"
NETHER="execute in minecraft:the_nether positioned 0 64 0 run"
check "Nether : forteresse" "$NETHER locate structure minecraft:fortress"
check "Nether : bastion" "$NETHER locate structure minecraft:bastion_remnant"
check "Nether : construction de Dungeons and Taverns" "$NETHER locate structure #nova_structures:nova_structures_nether"
END="execute in minecraft:the_end positioned 0 64 0 run"
check "End : biome des hautes terres (End de Minecraft)" "$END locate biome minecraft:end_highlands"
check "End : cité de l'End" "$END locate structure minecraft:end_city"

if [ "$FAILS" = 0 ]; then echo "TOUT EST BON"; exit 0; fi
if [ "$FAILS" = 1 ]; then echo "1 échec"; else echo "$FAILS échecs"; fi; exit 1
