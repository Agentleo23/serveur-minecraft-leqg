#!/bin/bash
# ═══════════════════════════════════════════════════════════════════════
#  LEQG « La Brume » — restaurer une sauvegarde (fichier du server pack)
#
#  À lancer (en root) quand il faut revenir à une sauvegarde faite par leqg-sauvegarde.sh :
#    • Jelastic : Web SSH du conteneur →  bash /data/leqg-restauration.sh [archive]
#    • Docker Compose :  docker exec leqg-minecraft bash /data/leqg-restauration.sh [archive]
#  Sans argument : la sauvegarde la plus récente de /data/sauvegardes/.
#  (Toujours lancer avec « bash » : l'image ne garde pas le droit d'exécution des fichiers du pack.)
#
#  Ce que fait le script :
#    1. vérifie l'archive (elle doit contenir world/level.dat) ;
#    2. si le serveur tourne : suspend l'écriture du monde ;
#    3. met le monde ACTUEL de côté dans /data/avant-restauration-<date>/ (rien n'est effacé) ;
#    4. installe le contenu de l'archive (monde, partie LEQG, tombes, listes) ;
#    5. arrête net le serveur (sans sauvegarder, pour qu'il n'écrase pas ce qui vient d'être
#       restauré) : le conteneur redémarre tout seul (sinon : bouton Restart de Jelastic).
# ═══════════════════════════════════════════════════════════════════════
set -euo pipefail
umask 022

ARCHIVE="${1:-}"
if [ -z "$ARCHIVE" ]; then
  ARCHIVE="$(ls -1t /data/sauvegardes/sauvegarde-*.tar.gz 2>/dev/null | head -n 1 || true)"
fi
if [ -z "$ARCHIVE" ] || [ ! -f "$ARCHIVE" ]; then
  echo "✘ Aucune archive trouvée. Usage : bash /data/leqg-restauration.sh /chemin/vers/sauvegarde.tar.gz" >&2
  exit 1
fi

HORO="$(date +%Y-%m-%d_%Hh%M-%S)"
TMP=/data/.restauration-en-cours
ANCIEN="/data/avant-restauration-$HORO"
ELEMENTS=(world plugins/LEQG plugins/GravesX/data whitelist.json ops.json banned-players.json banned-ips.json)

echo "▶ Restauration de $ARCHIVE"
echo "  1/5 Vérification de l'archive…"
rm -rf "$TMP"
mkdir -p "$TMP"
if ! tar xzf "$ARCHIVE" -C "$TMP" 2>/dev/null; then
  rm -rf "$TMP"
  echo "✘ Archive illisible : rien n'a été modifié." >&2
  exit 1
fi
if [ ! -f "$TMP/world/level.dat" ]; then
  rm -rf "$TMP"
  echo "✘ L'archive ne contient pas world/level.dat : ce n'est pas une sauvegarde LEQG. Rien n'a été modifié." >&2
  exit 1
fi

en_marche=0
if rcon-cli "save-off" >/dev/null 2>&1; then
  en_marche=1
  rcon-cli "say Restauration d'une sauvegarde : le serveur redémarre dans quelques secondes…" >/dev/null 2>&1 || true
  echo "  2/5 Serveur allumé : écriture du monde suspendue"
else
  echo "  2/5 Serveur éteint (ou injoignable) : on continue"
fi

echo "  3/5 Monde actuel mis de côté dans $ANCIEN"
mkdir -p "$ANCIEN"
for e in "${ELEMENTS[@]}"; do
  [ -e "$TMP/$e" ] || continue
  if [ -e "/data/$e" ]; then
    mkdir -p "$ANCIEN/$(dirname "$e")"
    mv "/data/$e" "$ANCIEN/$e"
  fi
done

echo "  4/5 Installation de la sauvegarde"
for e in "${ELEMENTS[@]}"; do
  [ -e "$TMP/$e" ] || continue
  mkdir -p "/data/$(dirname "$e")"
  mv "$TMP/$e" "/data/$e"
  echo "      ✔ $e"
done
rm -rf "$TMP"
if [ "$(id -u)" = 0 ]; then
  # les fichiers doivent appartenir au compte du serveur (uid 1000), pas à root
  chown -R 1000:1000 /data/world /data/plugins "$ANCIEN" 2>/dev/null || true
  for f in whitelist.json ops.json banned-players.json banned-ips.json; do
    [ -e "/data/$f" ] && chown 1000:1000 "/data/$f"
  done
fi

echo "  L'ancien monde est gardé dans $ANCIEN : supprime-le quand tout va bien (rm -rf \"$ANCIEN\")."
if [ "$en_marche" = 1 ] || pgrep -x java >/dev/null 2>&1; then
  # Messages AVANT l'arrêt : le conteneur s'arrête avec le serveur (et cette session avec lui).
  echo "  5/5 Arrêt immédiat du serveur (sans sauvegarde, c'est voulu pour ne pas écraser la restauration)."
  echo "✔ Restauration faite. Le conteneur redémarre tout seul ; sinon, clique sur Restart (Jelastic)"
  echo "  ou lance « docker compose up -d » (Docker). La connexion SSH va se couper : c'est normal."
  sleep 2
  pkill -9 -x java || true
  sleep 3
  if pgrep -x java >/dev/null 2>&1; then
    echo "⚠ Le serveur tourne encore ! Redémarre le conteneur TOUT DE SUITE (Restart), sans « stop »." >&2
    exit 1
  fi
else
  echo "  5/5 Démarre le serveur (Start / Restart) : il utilisera la sauvegarde."
  echo "✔ Restauration faite."
fi
