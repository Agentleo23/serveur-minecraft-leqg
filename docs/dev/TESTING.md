# Tester le plugin LEQG localement

## Outils (`tools/dev/`)

| Outil | Rôle |
|---|---|
| `start-test-server.sh <dossier> <port> <port-rcon> <LEQG.jar> [options]` | Lance un serveur Paper 26.3 jetable (offline, RCON mot de passe `test`, vocal UDP = port+1000) en arrière-plan, attend « Done ». Log : `<dossier>/server.log`. Options : `--fresh` (monde neuf), `--no-via` (sans ViaVersion : pas de bots), `--sans-voicechat`, `--sans-gravesx` (tester l'absence d'un plugin tiers), `--prod` (distances de vue/simulation de production : 8/6 au lieu de 6/4). Variable `LEQG_TEST_XMX` (défaut `2G`) : mémoire Java, `4G` comme en production. |
| `stop-test-server.sh <dossier> <port-rcon>` | Arrête proprement le serveur (`stop` par RCON, sinon kill). |
| `rcon.py --port <port-rcon> [--raw] "cmd1" "cmd2"...` | Exécute des commandes console et affiche les réponses complètes (ex. `leqg info`, `leqg diag` : une longue réponse arrive en plusieurs paquets de 4 Ko). Par défaut les codes `§` sont retirés ; `--raw` montre la réponse exacte du serveur (doit être du texte brut). Le vrai `rcon-cli` de l'image itzg (`image-fs/usr-local-bin/rcon-cli` dans le scratchpad, si présent) transforme les `§` en couleurs ANSI : c'est ce que voit l'admin. |
| `robustesse-crash.sh <dossier> <port> <port-rcon> <jar> <n>` | Boucle « démarrer → modifier l'état en continu → `kill -9` au hasard » puis vérifie que `data.yml` et `data.yml.bak` restent lisibles. |
| `robustesse-config.py <dossier>/plugins/LEQG <sauver\|syntaxe\|types\|supprimer\|restaurer>` | Abîme volontairement les 10 fichiers YAML (erreur de syntaxe, mauvais types / hors limites, suppression) pour vérifier les avertissements et les valeurs par défaut. |
| `bot/` (mineflayer) | Bots joueurs scriptables. `node_modules` n'est pas versionné : `npm install` dans `tools/dev/bot`, ou dans un worktree d'agent `ln -s <dépôt principal>/tools/dev/bot/node_modules tools/dev/bot/node_modules` (ne pas committer ce lien). |

Scénarios de bots existants : `coeur.js` (menu du Cœur, dépôts), `brume-test.js` + `brume-lib.js` (frontière, perles,
portails, carte, `/lueur`), `monde-test.js` (PNJ, quêtes, coffres), `chat-test.js` (proximité, global, écoute, filtre,
mute), `voice-radio.js` (talkie-walkie), `voice-e2e.js` + `svc-client.js` (vrai vocal, voir plus bas),
`robustesse-jeu.js` (`jouer` : 3 bots modifient tout l'état ; `charge <minutes>` : 6 bots près de la frontière et du
Sanctuaire ; `rester <s> [deposer]` : un bot garde le Sanctuaire chargé).
`noyau-barres.js <x-bord-est> <z> <y-sol> <trames.opus>` (priorité des barres d'action : un admin en `/ecoute` marche
dans la Brume pendant qu'un faux client vocal parle ; mesure les délais en ms).

Variable obligatoire : `LEQG_TEST_CACHE` = dossier contenant `paper.jar` (Paper 26.3 build 263),
`libraries/` et `mojang-cache/` (copiés d'un premier démarrage, accélère les suivants), `plugins/`
(voicechat-bukkit-2.6.27.jar, GravesX-2026.4.9.3.jar) et `testplugins/` (ViaVersion + ViaBackwards, pour les bots).

**Tester ce qui tournera vraiment** : avant le PREMIER démarrage d'un serveur de test, copier les réglages des plugins
du server pack : `mkdir -p <dossier>/plugins && cp -r server/pack/plugins/* <dossier>/plugins/`. Les valeurs de
`server.properties` de production sont les variables itzg de `server/leqg.env` (`--prod` reprend les distances).

Le serveur est arrêté au bout d'une heure (`timeout 3600` dans le script). Le PID dans `<dossier>/server.pid` est celui
de `timeout` : la JVM est son enfant (`pgrep -P "$(cat <dossier>/server.pid)" java`, utile pour `kill -9` ou `jcmd`).

## Règles pour les bots

- Utiliser le protocole **1.20.4** (`version: '1.20.4'`) : ViaVersion/ViaBackwards (installés seulement sur le serveur
  de test) traduisent. Avec 1.21.x / 26.1, mineflayer est expulsé (`invalid_player_movement`).
- Les bots sont en mode hors-ligne (`auth: 'offline'`) : donner l'op via RCON (`op BotTest`) si besoin
  (ex. `/radio donner`, `/leqg coffre ici` lancés par un bot).
- Pour tester une règle : préparer l'état par RCON (`leqg lueurs donner 5`, `tp BotTest x y z`, `leqg chapitre 4`...),
  agir avec le bot, puis vérifier par RCON (`leqg info`, `leqg brume info`...) et par les messages reçus par le bot.
- Plusieurs serveurs en parallèle : ports différents (ex. 25601/25701 pour le jeu/RCON), un dossier chacun.

### Astuces (Paper 26.3 + ViaVersion + mineflayer)

1. **Clic droit sur une entité (PNJ)** : `bot.activateEntity` est ignoré. Envoyer le paquet « interact_at » :
   `bot._client.write('use_entity', { target: entity.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking: false })`.
2. **Barre d'action** : mineflayer ne traite pas le paquet 1.17+ ; écouter `bot._client.on('action_bar', d => …)`
   (voir `brume-lib.js`, qui le décode avec prismarine-chat).
3. **Textes cliquables `ClickEvent.callback`** (Adventure) : ils arrivent chez le bot comme une commande
   `/vv_<uuid>` (traduction ViaVersion) ; pour « cliquer », l'envoyer avec `bot.chat('/vv_<uuid>')`.
4. **Utiliser un objet après avoir visé** (perle de l'Ender...) : attendre ~300 ms après `bot.lookAt(...)` avant
   `bot.activateItem()`, sinon l'objet part dans l'ancienne direction.
5. **Vrai vocal testable** : `voice-e2e.js` + `svc-client.js` (faux client Simple Voice Chat scriptable). Construire les
   outils avec `tools/dev/bot/voice-e2e/build.sh <dossier>` (OpusTool + `LeqgTestHooks.jar`, à copier dans
   `<dossier-serveur>/plugins/` : il ajoute `/testspy` et `/testmute`, pour le banc uniquement).
6. **Montures et élytres** : mineflayer ne sait ni monter un cheval / un bateau ni planer ; tester ces cas
   (véhicules, vol plané contre la Brume) à la main ou par le code.
7. **Bruit « explosion »** : ViaBackwards transforme la poussée de vitesse (repoussée de la Brume) en paquet
   « explosion » que mineflayer n'arrive pas à lire (`Chunk size is 76 but only 46 was read`). Simple bruit dans le
   journal du bot, sans conséquence.
8. **Configs de production** : copier `server/pack/plugins/*` dans le serveur de test (voir plus haut).

## Robustesse : ce qui est vérifié et comment le refaire

- **Persistance** : `node robustesse-jeu.js <port> <rcon> jouer`, puis arrêt propre et redémarrage → `leqg info`,
  `leqg diag`, `diff` de `data.yml` (seuls les champs `vu:` changent).
- **Plantage** : `sauvegarde-auto-secondes: 10` dans `plugins/LEQG/config.yml`, puis `robustesse-crash.sh … 5`.
  data.yml est écrit en fichier temporaire, forcé sur le disque, puis renommé ; la version précédente est copiée en
  `data.yml.bak`. Perte maximale = l'intervalle de sauvegarde automatique.
- **Fichier d'état abîmé** : remplacer une ligne de `data.yml` par du YAML invalide (ou le vider) → au démarrage,
  restauration depuis `data.yml.bak` (ERREUR dans la console + avertissement dans `leqg diag partie`), le fichier abîmé
  est gardé en `data.yml.illisible-<date>`. Si les deux sont illisibles : **mode sécurité** (modules arrêtés, rien
  n'est écrit, joueurs non-op refusés avec un message de maintenance).
- **Remise à zéro** : `leqg reset confirmer` → Brume suspendue, progression figée (Lueurs, chapitre, chunks,
  contributions…) jusqu'au redémarrage ; au redémarrage, nouvelle partie et nouveau Sanctuaire.
- **Configs** : `robustesse-config.py … syntaxe|types|supprimer`, puis redémarrage ou `leqg reload`, puis
  `leqg diag config` (état de chaque fichier, ligne de l'erreur) et la console (avertissements par clé).
- **Plugins tiers absents** : `--sans-voicechat`, `--sans-gravesx` → `leqg diag` explique ce qui manque.
- **Charge** : `LEQG_TEST_XMX=4G start-test-server.sh … --prod`, `node robustesse-jeu.js <port> <rcon> charge 10`,
  et un profil JFR : `jcmd <pid-jvm> JFR.start duration=480s settings=profile filename=charge.jfr`, puis
  `jfr print --events jdk.ExecutionSample charge.jfr` (ou `jfr summary`). La machine de test est partagée : les TPS
  mesurés ici sont pessimistes.

## Ce qu'on ne peut pas tester ici

- Les montures et le vol plané (limites de mineflayer, voir plus haut).
- Une vraie coupure de courant (le `kill -9` ne simule qu'un plantage du processus ; l'écriture forcée sur le disque
  couvre le reste).
- Le vrai client Fabric + mod Simple Voice Chat (le faux client `svc-client.js` couvre le protocole, pas le son réel
  ni le micro).
