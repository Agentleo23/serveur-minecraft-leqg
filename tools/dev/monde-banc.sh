#!/usr/bin/env bash
# Banc « monde » : serveur Paper 26.3 jetable, SANS le plugin LEQG par défaut, avec les datapacks de génération du
# monde et des plugins en plus (Chunky, squaremap…), démarré comme le propriétaire le fait sur Minestrator.
#
# Usage : monde-banc.sh <dossier> <port-jeu> <port-rcon> [options]
#   --fresh                 efface <dossier> d'abord (monde neuf)
#   --datapacks <dossier>   les .zip de ce dossier vont dans world/datapacks AVANT la création du monde, comme sur
#                           Minestrator : 1er démarrage sans eux (il crée server.properties, plugins/…), arrêt,
#                           suppression de world/, world/datapacks/ créé et rempli, 2e démarrage : le monde naît
#                           avec les datapacks. Si world/ existe déjà (pas de --fresh) : rien n'est touché.
#   --plugin <fichier.jar>  plugin en plus (option répétable)
#   --leqg <LEQG.jar>       avec le plugin LEQG (par défaut : sans)
#   --sans-tiers            sans Simple Voice Chat ni GravesX (par défaut : avec, pris dans $LEQG_TEST_CACHE/plugins)
#   --via                   avec ViaVersion + ViaBackwards (bots mineflayer, protocole 1.20.4)
#   --carte-port <port>     port du serveur web de squaremap (ligne « port: » de plugins/squaremap/config.yml)
#   --graine <graine>       level-seed (par défaut : aucune, graine au hasard comme sur Minestrator)
# Toujours : distances de production 8/6 (server/leqg.env), réglages du server pack (server/pack/plugins) copiés
# s'ils manquent, vocal UDP sur port-jeu+1000, RCON mot de passe « test », online-mode=false (bots, client de test).
# Environnement : LEQG_TEST_CACHE (obligatoire : paper.jar, libraries/, mojang-cache/, plugins/, testplugins/),
# LEQG_TEST_XMX (défaut 7G, comme une MyBox 8 de 8 Go).
# Sortie : « READY port=… rcon=… pid=… » (code 0), sinon « SERVER DIED » ou « TIMEOUT » et la fin du journal (code 1).
# Arrêt : tools/dev/stop-test-server.sh <dossier> <port-rcon> (ou « stop » par RCON). Journal : <dossier>/server.log.
set -euo pipefail
TOOLS=$(cd "$(dirname "$0")" && pwd); REPO=$(cd "$TOOLS/../.." && pwd)
CACHE="${LEQG_TEST_CACHE:?définir LEQG_TEST_CACHE (dossier avec paper.jar, libraries/, mojang-cache/, plugins/, testplugins/)}"
[ $# -ge 3 ] || { sed -n '2,22p' "$0"; exit 2; }
DIR=$1; PORT=$2; RCON=$3; shift 3
FRESH=0; DATAPACKS=""; LEQG=""; TIERS=1; VIA=0; CARTE_PORT=""; GRAINE=""; PLUGINS=()
while [ $# -gt 0 ]; do
  case "$1" in
    --fresh) FRESH=1 ;;
    --datapacks) DATAPACKS=$2; shift ;;
    --plugin) PLUGINS+=("$2"); shift ;;
    --leqg) LEQG=$2; shift ;;
    --sans-tiers) TIERS=0 ;;
    --via) VIA=1 ;;
    --carte-port) CARTE_PORT=$2; shift ;;
    --graine) GRAINE=$2; shift ;;
    *) echo "Option inconnue : $1" >&2; exit 2 ;;
  esac
  shift
done
XMX="${LEQG_TEST_XMX:-7G}"
# Jamais de datapack de Stardust Labs (Terralith, Structory, Nullscape, Incendium, Amplified Nether…) ni de Terratonic
# (fait pour Terralith) : leur licence interdit tout usage dans un projet fait avec une IA. Le monde de LEQG utilise
# Tectonic, Dungeons and Taverns et Towns and Towers (tools/dev/monde-datapacks.py).
if [ -n "$DATAPACKS" ]; then
  INTERDITS=$(ls "$DATAPACKS" 2>/dev/null | grep -i -E 'terralith|terratonic|structory|nullscape|incendium|amplified[ _-]?nether' || true)
  if [ -n "$INTERDITS" ]; then
    echo "REFUSÉ : datapack interdit (licence de Stardust Labs, ou Terratonic) dans $DATAPACKS :" >&2
    echo "$INTERDITS" >&2
    exit 2
  fi
fi

if [ "$FRESH" = 1 ]; then rm -rf "$DIR"; fi
mkdir -p "$DIR/plugins"
cp --update=none "$CACHE/paper.jar" "$DIR/paper.jar"
[ -d "$DIR/libraries" ] || cp -r "$CACHE/libraries" "$DIR/libraries"
[ -d "$DIR/cache" ] || cp -r "$CACHE/mojang-cache" "$DIR/cache"
rm -f "$DIR"/plugins/*.jar
if [ "$TIERS" = 1 ]; then cp "$CACHE"/plugins/*.jar "$DIR/plugins/"; fi
if [ "$VIA" = 1 ]; then cp "$CACHE"/testplugins/*.jar "$DIR/plugins/"; fi
for p in "${PLUGINS[@]}"; do cp "$p" "$DIR/plugins/"; done
if [ -n "$LEQG" ]; then cp "$LEQG" "$DIR/plugins/LEQG.jar"; fi
cp -r --update=none "$REPO"/server/pack/plugins/. "$DIR/plugins/"
echo "eula=true" > "$DIR/eula.txt"
if [ ! -f "$DIR/server.properties" ]; then
  {
    echo "online-mode=false"
    echo "enable-rcon=true"
    echo "rcon.password=test"
    echo "rcon.port=$RCON"
    echo "server-port=$PORT"
    echo "view-distance=8"
    echo "simulation-distance=6"
    echo "spawn-protection=0"
    echo "difficulty=normal"
    echo "max-players=20"
    echo "white-list=false"
    echo "enforce-whitelist=false"
    if [ -n "$GRAINE" ]; then echo "level-seed=$GRAINE"; fi
  } > "$DIR/server.properties"
fi
VC="$DIR/plugins/voicechat/voicechat-server.properties"
if [ -f "$VC" ]; then sed -i "s/^port=.*/port=$((PORT+1000))/" "$VC"; fi
SQ="$DIR/plugins/squaremap/config.yml"
if [ -n "$CARTE_PORT" ] && [ -f "$SQ" ]; then
  # seule ligne « port: » du fichier : celle du serveur web interne (vérifié par scripts/tests)
  sed -i "s/^\(\s*port:\).*/\1 $CARTE_PORT/" "$SQ"
fi

# Démarre le serveur en arrière-plan et attend « Done ( » dans le journal de CE démarrage, puis une réponse RCON.
start_and_wait() {
  if [ -f "$DIR/server.pid" ] && kill -0 "$(cat "$DIR/server.pid")" 2>/dev/null; then
    echo "already running (pid $(cat "$DIR/server.pid"))"; return 0
  fi
  ( cd "$DIR"
    if [ -f server.log ]; then mv -f server.log server.log.prev; fi
    : > server.log
    nohup timeout 7200 /opt/jdk25/bin/java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Xms1G "-Xmx$XMX" \
      -jar paper.jar --nogui > server.log 2>&1 < /dev/null &
    echo $! > server.pid )
  local i
  for i in $(seq 1 600); do
    if grep -q "Done (" "$DIR/server.log"; then
      local rc=0
      python3 "$TOOLS/rcon.py" --port "$RCON" --password test list >/dev/null 2>&1 || rc=$?
      if [ "$rc" != 1 ]; then echo "READY port=$PORT rcon=$RCON pid=$(cat "$DIR/server.pid") (${i} s)"; return 0; fi
    fi
    if ! kill -0 "$(cat "$DIR/server.pid")" 2>/dev/null; then echo "SERVER DIED"; tail -40 "$DIR/server.log"; return 1; fi
    sleep 1
  done
  echo "TIMEOUT waiting for server"; tail -40 "$DIR/server.log"; return 1
}

stop_and_wait() {
  python3 "$TOOLS/rcon.py" --port "$RCON" --password test stop >/dev/null 2>&1 || true
  local i
  for i in $(seq 1 180); do
    kill -0 "$(cat "$DIR/server.pid")" 2>/dev/null || return 0
    sleep 1
  done
  echo "le serveur ne s'arrête pas : kill"; kill "$(cat "$DIR/server.pid")" 2>/dev/null || true; sleep 5
}

if [ -n "$DATAPACKS" ] && [ ! -d "$DIR/world" ]; then
  # Comme sur Minestrator : un premier démarrage crée les fichiers de base et un monde sans datapacks…
  echo "1er démarrage (sans datapacks)…"
  start_and_wait || exit 1
  stop_and_wait
  cp "$DIR/server.log" "$DIR/server.log.premier-demarrage"
  # … puis on supprime ce monde, on crée world/datapacks et on y envoie les zips, avant le démarrage suivant.
  rm -rf "$DIR/world"
  mkdir -p "$DIR/world/datapacks"
  cp "$DATAPACKS"/*.zip "$DIR/world/datapacks/"
  echo "datapacks : $(cd "$DIR/world/datapacks" && ls | tr '\n' ';')"
  if [ -n "$CARTE_PORT" ] && [ -f "$SQ" ]; then sed -i "s/^\(\s*port:\).*/\1 $CARTE_PORT/" "$SQ"; fi
  echo "2e démarrage (le monde naît avec les datapacks)…"
fi
start_and_wait
