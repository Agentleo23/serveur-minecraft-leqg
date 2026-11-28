# Tester le plugin LEQG localement

## Outils (`tools/dev/`)

| Outil | Rôle |
|---|---|
| `start-test-server.sh <dossier> <port> <port-rcon> <LEQG.jar> [options]` | Lance un serveur Paper 26.3 jetable (offline, RCON mot de passe `test`, vocal UDP = port+1000) en arrière-plan, attend « Done ». Log : `<dossier>/server.log`. Options : `--fresh` (monde neuf), `--no-via` (sans ViaVersion : pas de bots), `--sans-voicechat`, `--sans-gravesx` (tester l'absence d'un plugin tiers), `--prod` (production : distances de vue/simulation 8/6 au lieu de 6/4, **et** réglages des plugins du server pack `server/pack/plugins` — GravesX en français, Simple Voice Chat — copiés s'ils manquent, donc aussi juste après `--fresh`, qui efface le dossier). Variable `LEQG_TEST_XMX` (défaut `2G`) : mémoire Java, `4G` comme en production. |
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
`progression-boucle.js` (boucle du chapitre 1 : dépôt avec objets gardés, relance, offrande remplie, carte, rite,
récompenses hors ligne, refuge, victoire), `progression-reset.js avant|apres` (remise à zéro et reconstruction sur
place), `progression-carte.js`, `progression-donnees.js`.
`brume-portails.js` (aller-retour au Nether par son propre portail, portail dévié ; `SERVER_LOG=<dossier>/server.log`
pour le scénario b), `brume-montures.js` (cheval piloté, cheval lancé, wagonnet, élytres contre la Brume).
`brume-test.js` prépare tout seul son îlot de test (3 × 3 chunks en 5, -7) et le chapitre voulu, puis remet tout en
place : aucun prérequis.
`monde-narration.js <port> <rcon> <sortie> [2 3 4 5 victoire annuler rite !commande…]` (chat horodaté des grands
moments, avec couleurs `{#rrggbb,b}`), `monde-gardiens.js <port> <rcon> <x> <y> <z> <sortie>` (Elya, Sila, boutique
d'Orvin, `/quetes`).

Variable obligatoire : `LEQG_TEST_CACHE` = dossier contenant `paper.jar` (Paper 26.3 build 263),
`libraries/` et `mojang-cache/` (copiés d'un premier démarrage, accélère les suivants), `plugins/`
(voicechat-bukkit-2.6.27.jar, GravesX-2026.4.9.3.jar) et `testplugins/` (ViaVersion + ViaBackwards, pour les bots).

**Tester ce qui tournera vraiment** : lancer avec `--prod`, qui copie les réglages des plugins du server pack et prend
les distances de production. (À la main : `cp -r server/pack/plugins/* <dossier>/plugins/` **après** un `--fresh`,
jamais avant, puisque `--fresh` efface le dossier.) Les valeurs de `server.properties` de production sont les variables
itzg de `server/leqg.env`.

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
6. **Montures et élytres** : un cheval se pilote en envoyant soi-même des paquets `vehicle_move` ; `bot.elytraFly()`
   avec des fusées donne un vrai vol plané (réessayer s'il ne démarre pas). Voir `brume-montures.js`.
7. **Bruit « explosion »** : ViaBackwards transforme la poussée de vitesse (repoussée de la Brume) en paquet
   « explosion » que mineflayer n'arrive pas à lire (`Chunk size is 76 but only 46 was read`). Simple bruit dans le
   journal du bot, sans conséquence.
8. **Configs de production** : lancer avec `--prod` (voir plus haut).
9. **Carte de la Brume** : libérer une case demande deux clics (le second confirme).
10. **Compter par RCON** : `execute if entity …` répond `Test passed. Count: N` (utile pour vérifier qu'aucun PNJ ou
    affichage n'est en double).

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
  contributions…) et commandes de progression refusées jusqu'au redémarrage ; au redémarrage, nouvelle partie et
  Sanctuaire reconstruit à sa place (Sceau fermé, Cœur neuf, pas de PNJ ni d'affichage en double).
  `progression-reset.js avant|apres` le vérifie.
- **Configs** : `robustesse-config.py … syntaxe|types|supprimer`, puis redémarrage ou `leqg reload`, puis
  `leqg diag config` (état de chaque fichier, ligne de l'erreur) et la console (avertissements par clé).
- **Plugins tiers absents** : `--sans-voicechat`, `--sans-gravesx` → `leqg diag` explique ce qui manque.
- **Charge** : `LEQG_TEST_XMX=4G start-test-server.sh … --prod`, `node robustesse-jeu.js <port> <rcon> charge 10`,
  et un profil JFR : `jcmd <pid-jvm> JFR.start duration=480s settings=profile filename=charge.jfr`, puis
  `jfr print --events jdk.ExecutionSample charge.jfr` (ou `jfr summary`). La machine de test est partagée : les TPS
  mesurés ici sont pessimistes.

## Avec un vrai client Minecraft 26.3 (Fabric + Simple Voice Chat)

Le vrai jeu tourne sur la machine de test, sans écran ni carte graphique : rendu Vulkan logiciel (lavapipe) dans un
écran virtuel Xvfb. Il faut les paquets `mesa-vulkan-drivers`, `xdotool` (clavier/souris) et `imagemagick` (captures).

```bash
python3 -m venv venv && ./venv/bin/pip install portablemc        # lanceur en ligne de commande
mkdir -p mc/mods && curl -L -o mc/mods/voicechat.jar '<URL du mod dans dist/LEQG-client.mrpack>'
Xvfb :78 -screen 0 1280x720x24 -nolisten tcp &
DISPLAY=:78 ALSOFT_DRIVERS=null ./venv/bin/portablemc --main-dir mc start fabric:26.3:0.20.1 \
  --jvm /opt/jdk25/bin/java -u LEQGTest --resolution 1280x720 --jvm-arg=-Xmx2G \
  --join-server 127.0.0.1 --join-server-port <port>
```

- Compte hors ligne : le serveur de test doit être en `online-mode=false` (c'est le cas du banc).
- Dans `mc/options.txt` : `preferredGraphicsBackend:"vulkan"` (OpenGL ne trouve pas de visuel GLX dans Xvfb),
  `lang:fr_fr` (vérifier les traductions), `onboardAccessibility:false`, `tutorialStep:none`,
  `renderDistance:6`, `maxFps:30`, `pauseOnLostFocus:false`.
- Piloter : `xdotool key t`, `xdotool type "/coeur"`, `xdotool key Return`, `xdotool mousedown 3` / `mouseup 3`
  (clic droit), `xdotool mousemove X Y click 1` (dans un menu). Placer la caméra par RCON :
  `tp LEQGTest x y z yaw pitch`. Attention à la portée : 4,5 blocs pour un clic sur un bloc.
- Capturer : `DISPLAY=:78 import -window root capture.png`. Le journal du client est dans
  `mc/logs/latest.log` (lignes `[CHAT]`, connexion du vocal).
- Vérifié ainsi : connexion, vocal connecté (« successfully connected to voice chat » côté serveur), messages de
  transparence, Sanctuaire et PNJ, menu du Cœur et dépôt, carte de la Brume, talkie-walkie, tombe en français, mort et
  réapparition, poussée de la Brume, livre du journal, guide de configuration du vocal.

## Ce qu'on ne peut pas tester ici

- Une vraie coupure de courant (le `kill -9` ne simule qu'un plantage du processus ; l'écriture forcée sur le disque
  couvre le reste).
- Le son réel et le micro (pas de carte son : le client dit « Microphone non disponible »).
- Les écrans du tableau de bord Jelastic et le vrai réseau d'Infomaniak.
