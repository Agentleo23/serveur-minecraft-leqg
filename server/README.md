# `server/` — déploiement du serveur LEQG « La Brume »

Guide complet, pas à pas : [docs/DEPLOIEMENT-JELASTIC.md](../docs/DEPLOIEMENT-JELASTIC.md).

| Fichier | Rôle |
|---|---|
| `leqg.env` | **Source unique** des variables du conteneur `itzg/minecraft-server:2026.11.1-java25` (Paper 26.3 build 263, plugins Modrinth épinglés, pack LEQG, MOTD, liste blanche…). À recopier dans Jelastic ; lu tel quel par Docker Compose. |
| `docker-compose.yml` | Lancement sur un VPS / un PC : `docker compose up -d` (ports 25565/TCP et 24454/UDP, monde dans `./data`). |
| `pack/` | Contenu fixe du « server pack » (`dist/leqg-server-pack.zip`, fabriqué par `scripts/build-pack.sh`) : icône, réglages et traductions de Simple Voice Chat et GravesX, scripts de sauvegarde / restauration. |

Règles pour `pack/` (vérifiées par `scripts/build-pack.sh` et `scripts/check-config.py`) :
- jamais de données de partie (`world*`, `plugins/LEQG/`, `server.properties`, listes de joueurs…) ni de jar :
  à chaque mise à jour, l'image supprime les fichiers de l'ancien pack avant de copier le nouveau ;
- un fichier du pack **remplace** celui du serveur à chaque mise à jour du pack : n'y mettre que des réglages gérés ici ;
- l'image n'y conserve pas le droit d'exécution : les scripts se lancent avec `bash /data/<script>.sh`.

Vérifier la cohérence de l'ensemble : `python3 scripts/check-config.py`.
