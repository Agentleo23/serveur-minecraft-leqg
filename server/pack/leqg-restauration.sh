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
#    2. si le serveur tourne : prévient les joueurs puis GÈLE le serveur (plus rien n'est écrit :
#       ni le monde, ni la partie LEQG, ni les joueurs qui se déconnectent) ;
#    3. met le monde ACTUEL de côté dans /data/avant-restauration-<date>/ (rien n'est effacé) ;
#    4. installe le contenu de l'archive (monde, partie LEQG, tombes, listes) ;
#    5. arrête net le serveur gelé (sans sauvegarder, pour qu'il n'écrase pas ce qui vient d'être
#       restauré) : le conteneur redémarre tout seul (sinon : bouton Restart de Jelastic).
#  Le serveur n'est jamais laissé gelé : si quelque chose échoue avant qu'un fichier ait bougé, il
#  repart comme avant ; après, il est arrêté (le message affiché dit quoi faire). Une connexion
#  coupée ou un Ctrl+C pendant les étapes 2 à 5 n'interrompt pas l'échange.
# ═══════════════════════════════════════════════════════════════════════
set -euo pipefail
umask 022
DATA="${LEQG_DATA:-/data}"   # dossier du serveur (autre valeur : tests uniquement)

ARCHIVE="${1:-}"
if [ -z "$ARCHIVE" ]; then
  ARCHIVE="$(ls -1t "$DATA"/sauvegardes/sauvegarde-*.tar.gz 2>/dev/null | head -n 1 || true)"
fi
if [ -z "$ARCHIVE" ] || [ ! -f "$ARCHIVE" ]; then
  echo "✘ Aucune archive trouvée. Usage : bash /data/leqg-restauration.sh /chemin/vers/sauvegarde.tar.gz" >&2
  exit 1
fi

HORO="$(date +%Y-%m-%d_%Hh%M-%S)"
TMP="$DATA/.restauration-en-cours"
ANCIEN="$DATA/avant-restauration-$HORO"
ELEMENTS=(world plugins/LEQG plugins/GravesX/data whitelist.json ops.json banned-players.json banned-ips.json)

# Pas pendant une sauvegarde (même verrou que leqg-sauvegarde.sh).
mkdir -p "$DATA/sauvegardes"
if command -v flock >/dev/null 2>&1 && exec 9>"$DATA/sauvegardes/.verrou"; then
  if ! flock -n 9; then
    echo "✘ Une sauvegarde ou une restauration est déjà en cours : attends qu'elle se termine, puis relance." >&2
    exit 1
  fi
fi

echo "▶ Restauration de $ARCHIVE"
echo "  1/5 Vérification de l'archive…"
rm -rf "$TMP"
mkdir -p "$TMP"
if ! tar xzf "$ARCHIVE" -C "$TMP" 2>/dev/null; then
  rm -rf "$TMP"
  echo "✘ Archive illisible (fichier abîmé, ou disque plein : df -h /data). Rien n'a été modifié." >&2
  exit 1
fi
if [ ! -f "$TMP/world/level.dat" ]; then
  rm -rf "$TMP"
  echo "✘ L'archive ne contient pas world/level.dat : ce n'est pas une sauvegarde LEQG. Rien n'a été modifié." >&2
  exit 1
fi

# Messages qui ne peuvent pas faire échouer le script (connexion Web SSH coupée, par exemple).
dire() { printf '%s\n' "$*" 2>/dev/null || true; }
# Message aux joueurs, en gris (« say » l'aurait préfixé de « [Rcon] »). Minecraft 26.3 lit le composant en SNBT :
# les clés entre guillemets (comme en JSON) y sont valides. Ne fait jamais échouer le script.
annoncer() {
  local t="${1//\\/\\\\}"
  t="${t//\"/\\\"}"
  rcon-cli "tellraw @a {\"text\":\"$t\",\"color\":\"gray\"}" >/dev/null 2>&1
}

save_off=0   # 1 = « save-off » envoyé
gele=0       # 1 = java gelé par ce script
deplace=0    # 1 = au moins un fichier a déjà été déplacé
termine=0    # 1 = sauvegarde installée
liberer() {
  # À la sortie, quelle qu'en soit la raison : jamais de serveur laissé gelé.
  local rc=$?
  set +e
  if [ "$gele" = 1 ] && [ "$deplace" = 0 ]; then
    # Rien n'a bougé : le serveur repart comme avant.
    pkill -CONT -x java
    rcon-cli "save-on" >/dev/null 2>&1
    annoncer "Restauration annulée : la partie continue."
    dire "✘ Restauration annulée avant tout changement : le serveur repart comme avant." >&2
  elif [ "$gele" = 1 ]; then
    # Jamais de serveur qui repart sur des fichiers à moitié échangés : arrêt net (message d'abord, le
    # conteneur s'arrête avec le serveur).
    if [ "$termine" != 1 ]; then
      dire "✘ Restauration interrompue pendant l'échange des fichiers : le serveur va être arrêté." >&2
      dire "  Le monde d'avant est gardé dans $ANCIEN. Dès que le serveur a redémarré, relance la même commande." >&2
      sleep 1
    fi
    pkill -9 -x java
  elif [ "$save_off" = 1 ]; then
    rcon-cli "save-on" >/dev/null 2>&1   # serveur pas gelé (ou éteint) : l'écriture du monde reprend
  fi
  rm -rf "$TMP"   # archive extraite : inutile désormais (une nouvelle tentative l'extrait de nouveau)
  exit "$rc"
}
# Désormais, ni une connexion coupée ni un Ctrl+C ne laissent une restauration à moitié faite.
trap '' HUP INT PIPE
trap liberer EXIT

en_marche=0
save_off=1
if rcon-cli "save-off" >/dev/null 2>&1; then
  en_marche=1
  annoncer "Restauration d'une sauvegarde : le serveur redémarre dans quelques secondes…" || true
  sleep 1   # le temps que le message parte vers les joueurs
fi
if [ "$en_marche" = 1 ] || pgrep -x java >/dev/null 2>&1; then
  # Gel AVANT de toucher aux fichiers : la sauvegarde automatique de LEQG (data.yml), un joueur qui se
  # déconnecte ou Paper ne peuvent plus rien écrire par-dessus la restauration.
  if ! pkill -STOP -x java; then
    dire "✘ Impossible de geler le serveur : restauration annulée, rien n'a été modifié." >&2
    exit 1
  fi
  gele=1
  dire "  2/5 Serveur gelé : plus rien n'est écrit pendant l'échange des fichiers"
else
  dire "  2/5 Serveur éteint (ou injoignable) : on continue"
fi

dire "  3/5 Monde actuel mis de côté dans $ANCIEN"
mkdir -p "$ANCIEN"
for e in "${ELEMENTS[@]}"; do
  [ -e "$TMP/$e" ] || continue
  if [ -e "$DATA/$e" ]; then
    mkdir -p "$ANCIEN/$(dirname "$e")"
    mv "$DATA/$e" "$ANCIEN/$e"
    deplace=1   # au moins un fichier a bougé : le serveur ne doit plus repartir tel quel
  fi
done

dire "  4/5 Installation de la sauvegarde"
for e in "${ELEMENTS[@]}"; do
  [ -e "$TMP/$e" ] || continue
  mkdir -p "$DATA/$(dirname "$e")"
  mv "$TMP/$e" "$DATA/$e"
  deplace=1
  dire "      ✔ $e"
done
termine=1
rm -rf "$TMP" || true
if [ "$(id -u)" = 0 ]; then
  # les fichiers doivent appartenir au compte du serveur (uid 1000), pas à root
  chown -R 1000:1000 "$DATA/world" "$DATA/plugins" "$ANCIEN" 2>/dev/null || true
  for f in whitelist.json ops.json banned-players.json banned-ips.json; do
    if [ -e "$DATA/$f" ]; then chown 1000:1000 "$DATA/$f" || true; fi
  done
fi

dire "  L'ancien monde est gardé dans $ANCIEN : supprime-le quand tout va bien (rm -rf \"$ANCIEN\")."
if [ "$gele" = 1 ]; then
  # Messages AVANT l'arrêt : le conteneur s'arrête avec le serveur (et cette session avec lui).
  dire "  5/5 Arrêt immédiat du serveur (sans sauvegarde, c'est voulu pour ne pas écraser la restauration)."
  dire "✔ Restauration faite. Le conteneur redémarre tout seul ; sinon, clique sur Restart (Jelastic)"
  dire "  ou lance « docker compose up -d » (Docker). La connexion SSH va se couper : c'est normal."
  sleep 1   # java est gelé : rien ne peut s'écrire ; ce temps laisse juste les messages s'afficher
  pkill -9 -x java || true
  sleep 3
  if pgrep -x java >/dev/null 2>&1; then
    dire "⚠ Le serveur tourne encore ! Redémarre le conteneur TOUT DE SUITE (Restart), sans « stop »." >&2
    exit 1
  fi
else
  dire "  5/5 Démarre le serveur (Start / Restart) : il utilisera la sauvegarde."
  dire "✔ Restauration faite."
fi
