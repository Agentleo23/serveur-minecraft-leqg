# Tester le plugin LEQG localement

## Outils (`tools/dev/`)

| Outil | Rôle |
|---|---|
| `start-test-server.sh <dossier> <port> <port-rcon> <LEQG.jar> [--fresh] [--no-via]` | Lance un serveur Paper 26.3 jetable (offline, RCON mot de passe `test`, vocal UDP = port+1000) en arrière-plan, attend « Done ». Log : `<dossier>/server.log`. `--fresh` = repart d'un monde neuf. |
| `stop-test-server.sh <dossier> <port-rcon>` | Arrête proprement le serveur. |
| `rcon.py --port <port-rcon> "cmd1" "cmd2"...` | Exécute des commandes console et affiche les réponses (ex. `leqg info`). |
| `bot/` (mineflayer) | Bots joueurs scriptables : `cd tools/dev/bot && npm install` puis `node smoke.js <port> [pseudo]`. |

Variable obligatoire : `LEQG_TEST_CACHE` = dossier contenant `paper.jar` (Paper 26.3 build 263),
`libraries/` et `mojang-cache/` (copiés d'un premier démarrage, accélère les suivants), `plugins/`
(voicechat-bukkit-2.6.27.jar, GravesX-2026.4.9.3.jar) et `testplugins/` (ViaVersion + ViaBackwards, pour les bots).

## Règles pour les bots

- Utiliser le protocole **1.20.4** (`version: '1.20.4'`) : ViaVersion/ViaBackwards (installés seulement sur le serveur
  de test) traduisent. Avec 1.21.x / 26.1, mineflayer est expulsé (`invalid_player_movement`).
- Les bots sont en mode hors-ligne (`auth: 'offline'`) : donner l'op via RCON (`op BotTest`) si besoin.
- Pour tester une règle : préparer l'état par RCON (`leqg lueurs donner 5`, `tp BotTest x y z`, `leqg chapitre 4`...),
  agir avec le bot, puis vérifier par RCON (`leqg info`, `leqg brume info`...) et par les messages reçus par le bot.
- Plusieurs serveurs en parallèle : ports différents (ex. 25601/25701 pour le jeu/RCON), un dossier chacun.

## Ce qu'on ne peut pas tester ici

Le vocal réel (pas de client Simple Voice Chat scriptable) : on teste la logique (instantanés, DSP, routage)
par tests unitaires et on vérifie que l'extension s'enregistre auprès de Simple Voice Chat (log au démarrage).
