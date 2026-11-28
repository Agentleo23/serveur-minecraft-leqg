#!/usr/bin/env bash
# Vérifie un monde né avec les datapacks de génération (banc tools/dev/monde-banc.sh --datapacks) :
#   - level.dat : les six datapacks activés, Terratonic chargé AU-DESSUS de Terralith (sinon le relief est faux) ;
#   - journal du démarrage : aucune erreur de chargement de datapack ;
#   - « locate » : biomes de Terralith, structures de Dungeons and Taverns, Structory, Towns and Towers et Terralith,
#     biomes de Nullscape dans l'End, Nether (forteresse, bastion).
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
ORDER=$(python3 -I - "$DIR/world/level.dat" <<'PY'
import gzip, struct, sys
data = gzip.decompress(open(sys.argv[1], "rb").read())
def tag(pos, t):
    if t in (1, 2, 3, 4, 5, 6):
        size = {1: 1, 2: 2, 3: 4, 4: 8, 5: 4, 6: 8}[t]
        return None, pos + size
    if t == 7:
        return None, pos + 4 + struct.unpack_from(">i", data, pos)[0]
    if t == 8:
        n = struct.unpack_from(">H", data, pos)[0]
        return data[pos + 2:pos + 2 + n].decode("utf-8", "replace"), pos + 2 + n
    if t == 9:
        sub, n = data[pos], struct.unpack_from(">i", data, pos + 1)[0]
        pos, out = pos + 5, []
        for _ in range(n):
            v, pos = tag(pos, sub)
            out.append(v)
        return out, pos
    if t == 10:
        out = {}
        while data[pos] != 0:
            t2 = data[pos]
            n = struct.unpack_from(">H", data, pos + 1)[0]
            name = data[pos + 3:pos + 3 + n].decode("utf-8", "replace")
            out[name], pos = tag(pos + 3 + n, t2)
        return out, pos + 1
    if t == 11:
        return None, pos + 4 + 4 * struct.unpack_from(">i", data, pos)[0]
    if t == 12:
        return None, pos + 4 + 8 * struct.unpack_from(">i", data, pos)[0]
    raise ValueError(t)
root, _ = tag(3 + struct.unpack_from(">H", data, 1)[0], 10)
print("\n".join(root.get("Data", root)["DataPacks"]["Enabled"]))
PY
)
echo "Datapacks activés (du plus bas au plus haut) : $(echo "$ORDER" | tr '\n' ';')"
for p in "Dungeons and Taverns" Nullscape Structory Terralith t_and_t terratonic; do
  if echo "$ORDER" | grep -q "^file/$p"; then ok "datapack activé : $p"; else ko "datapack activé : $p"; fi
done
LITH=$(echo "$ORDER" | grep -n "^file/Terralith" | cut -d: -f1); TONIC=$(echo "$ORDER" | grep -n "^file/terratonic" | cut -d: -f1)
if [ -n "$LITH" ] && [ -n "$TONIC" ] && [ "$TONIC" -gt "$LITH" ]; then ok "Terratonic chargé au-dessus de Terralith"
else ko "Terratonic chargé au-dessus de Terralith (ordre : Terralith=$LITH, terratonic=$TONIC)"; fi
if echo "$ORDER" | grep -q "^file/tectonic"; then ko "Tectonic seul n'est PAS installé avec Terralith (il faut Terratonic)"
else ok "pas de Tectonic seul à côté de Terralith"; fi

LOGS=$(cat "$DIR"/server.log "$DIR"/server.log.prev 2>/dev/null)
BAD=$(echo "$LOGS" | grep -E "Failed to load datapacks|Errors in currently selected data packs|Couldn't load .*(tag|registry)|Unknown registry element|Failed to parse" | head -3)
if [ -z "$BAD" ]; then ok "aucune erreur de datapack dans le journal"; else ko "erreurs de datapack : $BAD"; fi

check() {  # check <libellé> <commande> : réussit si la réponse dit « The nearest … »
  local out; out=$(rc "$2")
  if echo "$out" | grep -q "The nearest"; then ok "$1 — $(echo "$out" | head -1)"; else ko "$1 — $(echo "$out" | head -1)"; fi
}
# Biomes de Terralith : certains sont rares (selon la graine, « locate » ne les trouve pas dans son rayon de recherche) ;
# il en faut au moins 4 sur ces 8.
FOUND=0
for b in terralith:yellowstone terralith:volcanic_peaks terralith:sakura_grove terralith:desert_oasis terralith:highlands \
         terralith:moonlight_grove terralith:alpine_highlands terralith:shield; do
  out=$(rc "locate biome $b")
  if echo "$out" | grep -q "The nearest"; then FOUND=$((FOUND + 1)); echo "      $(echo "$out" | head -1)"
  else echo "      (pas trouvé près du point d'apparition : $b)"; fi
done
if [ "$FOUND" -ge 4 ]; then ok "biomes de Terralith : $FOUND sur 8 trouvés"; else ko "biomes de Terralith : $FOUND sur 8 trouvés"; fi
# Structures : par les tags de chaque pack (n'importe laquelle de ses structures)
for s in "#nova_structures:taverns" "#nova_structures:nova_structures_overworld" "#structory:all_structory_structures" \
         "#towns_and_towers:town" "#terralith:fortified_villages" "#terralith:mage_towers"; do
  check "structure $s" "locate structure $s"
done
for b in nullscape:crystal_peaks nullscape:shadowlands nullscape:void_barrens; do
  check "End : biome $b" "execute in minecraft:the_end positioned 0 64 0 run locate biome $b"
done
check "End : cité de l'End" "execute in minecraft:the_end positioned 0 64 0 run locate structure minecraft:end_city"
check "Nether : forteresse" "execute in minecraft:the_nether positioned 0 64 0 run locate structure minecraft:fortress"
check "Nether : bastion" "execute in minecraft:the_nether positioned 0 64 0 run locate structure minecraft:bastion_remnant"
if [ "$FAILS" = 0 ]; then echo "TOUT EST BON"; exit 0; fi
if [ "$FAILS" = 1 ]; then echo "1 échec"; else echo "$FAILS échecs"; fi; exit 1
