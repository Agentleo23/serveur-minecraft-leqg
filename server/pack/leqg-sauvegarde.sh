#!/bin/bash
# ═══════════════════════════════════════════════════════════════════════
#  LEQG « La Brume » — sauvegarde du monde et de la partie (fichier du server pack)
#
#  À lancer, serveur allumé ou éteint (toujours avec « bash » : l'image ne garde pas le
#  droit d'exécution des fichiers du pack) :
#    • Jelastic : Web SSH du conteneur →   bash /data/leqg-sauvegarde.sh
#    • Docker Compose :   docker exec leqg-minecraft bash /data/leqg-sauvegarde.sh
#
#  Crée /data/sauvegardes/sauvegarde-AAAA-MM-JJ_HHhMM.tar.gz avec : le monde (world/),
#  la partie LEQG (plugins/LEQG/), les tombes (plugins/GravesX/data/), la liste blanche,
#  les ops et les bannissements. Garde les 3 plus récentes (variable GARDER pour changer).
#  Pour restaurer : bash /data/leqg-restauration.sh [archive]  (voir ce script).
#  En cas d'échec ou d'interruption : aucun fichier à moitié écrit n'est gardé, et le
#  serveur reprend l'écriture du monde (save-on).
# ═══════════════════════════════════════════════════════════════════════
set -euo pipefail
umask 022
DATA="${LEQG_DATA:-/data}"   # dossier du serveur (autre valeur : tests uniquement)
cd "$DATA"
DEST="$DATA/sauvegardes"
GARDER="${GARDER:-3}"
NOM="sauvegarde-$(date +%Y-%m-%d_%Hh%M).tar.gz"
ELEMENTS=(world plugins/LEQG plugins/GravesX/data whitelist.json ops.json banned-players.json banned-ips.json)

presents=()
for e in "${ELEMENTS[@]}"; do
  [ -e "$e" ] && presents+=("$e")
done
if [ ! -d world ]; then
  echo "✘ Pas de dossier $DATA/world : rien à sauvegarder (le serveur a-t-il déjà démarré une fois ?)." >&2
  exit 1
fi
mkdir -p "$DEST"

# Une seule sauvegarde (ou restauration) à la fois, par exemple avec deux onglets Web SSH.
if command -v flock >/dev/null 2>&1 && exec 9>"$DEST/.verrou"; then
  if ! flock -n 9; then
    echo "✘ Une sauvegarde ou une restauration est déjà en cours : attends qu'elle se termine." >&2
    exit 1
  fi
fi
# Restes d'une sauvegarde interrompue (conteneur redémarré pendant l'archive…) : place libérée.
rm -f "$DEST"/sauvegarde-*.tar.gz.tmp

en_marche=0   # 1 = le serveur a répondu : chunks figés pendant l'archive
reussi=0
# Message aux joueurs, en gris (« say » l'aurait préfixé de « [Rcon] »). Minecraft 26.3 lit le composant en SNBT :
# les clés entre guillemets (comme en JSON) y sont valides. Ne fait jamais échouer le script.
annoncer() {
  local t="${1//\\/\\\\}"
  t="${t//\"/\\\"}"
  rcon-cli "tellraw @a {\"text\":\"$t\",\"color\":\"gray\"}" >/dev/null 2>&1
}
fin() {
  # À la sortie, quelle qu'en soit la raison (réussite, erreur, Ctrl+C, connexion coupée) :
  # jamais de fichier .tmp laissé derrière soi, et le serveur réécrit de nouveau le monde.
  local rc=$?
  set +e
  if [ "$reussi" != 1 ]; then
    rm -f "$DEST/$NOM.tmp"
    if [ "$en_marche" = 1 ]; then
      annoncer "Sauvegarde du monde interrompue ✘ : la partie continue normalement."
    fi
  fi
  # Toujours, même si « save-off » n'a pas répondu (sans effet si l'écriture n'était pas coupée).
  rcon-cli "save-on" >/dev/null 2>&1
  exit "$rc"
}
trap fin EXIT
trap 'exit 129' HUP
trap 'exit 130' INT
trap 'exit 143' TERM

# Serveur allumé : on fige l'écriture des chunks le temps de l'archive (le jeu continue).
if rcon-cli "save-off" >/dev/null 2>&1; then
  en_marche=1
  rcon-cli "save-all flush" >/dev/null
  rcon-cli "leqg save" >/dev/null 2>&1 || true
  sleep 2
  echo "… serveur allumé : écriture des chunks suspendue pendant la sauvegarde"
elif pgrep -x java >/dev/null 2>&1; then
  # Serveur lancé mais muet (il démarre encore ?) : archiver un monde que Paper écrit en même temps pourrait
  # garder des chunks à moitié écrits.
  echo "✘ Le serveur tourne mais ne répond pas encore (démarrage en cours ?) : attends « Done » dans le journal, puis relance la sauvegarde." >&2
  exit 1
fi

# Même chunks figés, Paper réécrit level.dat et quelques fichiers de données (sauvegarde automatique toutes les
# 5 min), et les données d'un joueur qui se déconnecte. GNU tar répond alors 1 (« file changed as we read it »)
# alors que l'archive est complète et utilisable : ces fichiers sont remplacés d'un coup, jamais à moitié.
# Seul un code ≥ 2 est une vraie erreur (disque plein, fichier illisible…).
rc=0
tar --warning=no-file-changed --warning=no-file-removed -czf "$DEST/$NOM.tmp" "${presents[@]}" || rc=$?
if [ "$rc" -ge 2 ]; then
  echo "✘ La sauvegarde a échoué (tar, code $rc) : rien n'a été gardé. Vérifie la place libre (df -h /data), puis réessaie dans une minute." >&2
  exit 1
fi
mv "$DEST/$NOM.tmp" "$DEST/$NOM"
reussi=1
if [ "$en_marche" = 1 ]; then
  annoncer "Sauvegarde du monde terminée ✔" || true
fi

# Ménage : on ne garde que les GARDER plus récentes.
{ ls -1t "$DEST"/sauvegarde-*.tar.gz 2>/dev/null | tail -n +"$((GARDER + 1))" | xargs -r rm -f --; } || true
echo "✔ Sauvegarde : $DEST/$NOM ($(du -h "$DEST/$NOM" | cut -f1))"
echo "  Pense à la télécharger chez toi (gestionnaire de fichiers du tableau de bord)."
