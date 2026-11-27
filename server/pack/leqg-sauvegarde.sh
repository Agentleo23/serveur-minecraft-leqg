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
# ═══════════════════════════════════════════════════════════════════════
set -euo pipefail
umask 022
cd /data
DEST=/data/sauvegardes
GARDER="${GARDER:-3}"
NOM="sauvegarde-$(date +%Y-%m-%d_%Hh%M).tar.gz"
ELEMENTS=(world plugins/LEQG plugins/GravesX/data whitelist.json ops.json banned-players.json banned-ips.json)

presents=()
for e in "${ELEMENTS[@]}"; do
  [ -e "$e" ] && presents+=("$e")
done
if [ ! -d world ]; then
  echo "✘ Pas de dossier /data/world : rien à sauvegarder (le serveur a-t-il déjà démarré une fois ?)." >&2
  exit 1
fi
mkdir -p "$DEST"

# Serveur allumé : on fige l'écriture du monde le temps de l'archive (puis on la relance).
en_marche=0
if rcon-cli "save-off" >/dev/null 2>&1; then
  en_marche=1
  trap 'rcon-cli "save-on" >/dev/null 2>&1 || true' EXIT
  rcon-cli "save-all flush" >/dev/null
  rcon-cli "leqg save" >/dev/null 2>&1 || true
  sleep 2
  echo "… serveur allumé : écritures suspendues pendant la sauvegarde"
fi

tar czf "$DEST/$NOM.tmp" "${presents[@]}"
mv "$DEST/$NOM.tmp" "$DEST/$NOM"
if [ "$en_marche" = 1 ]; then
  rcon-cli "say Sauvegarde du monde terminée ✔" >/dev/null 2>&1 || true
fi

# Ménage : on ne garde que les GARDER plus récentes.
{ ls -1t "$DEST"/sauvegarde-*.tar.gz 2>/dev/null | tail -n +"$((GARDER + 1))" | xargs -r rm -f --; } || true
echo "✔ Sauvegarde : $DEST/$NOM ($(du -h "$DEST/$NOM" | cut -f1))"
echo "  Pense à la télécharger chez toi (gestionnaire de fichiers du tableau de bord)."
