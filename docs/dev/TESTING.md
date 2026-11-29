# Tester le plugin LEQG localement

## Outils (`tools/dev/`)

| Outil | Rôle |
|---|---|
| `start-test-server.sh <dossier> <port> <port-rcon> <LEQG.jar> [options]` | Lance un serveur Paper 26.3 jetable (offline, RCON mot de passe `test`, vocal UDP = port+1000) en arrière-plan, et n'écrit `READY` qu'une fois que **ce** démarrage a écrit « Done » et que RCON répond : un bot ou une commande RCON peuvent suivre tout de suite, même après un redémarrage sans `--fresh`. Log : `<dossier>/server.log` (celui du démarrage précédent : `server.log.prev`). Options : `--fresh` (monde neuf), `--no-via` (sans ViaVersion : pas de bots), `--sans-voicechat`, `--sans-gravesx` (tester l'absence d'un plugin tiers), `--prod` (production : distances de vue/simulation 8/6 au lieu de 6/4, **et** réglages des plugins du server pack `server/pack/plugins` — GravesX en français, Simple Voice Chat — copiés s'ils manquent, donc aussi juste après `--fresh`, qui efface le dossier). Variable `LEQG_TEST_XMX` (défaut `2G`) : mémoire Java, `4G` comme en production. |
| `stop-test-server.sh <dossier> <port-rcon>` | Arrête proprement le serveur (`stop` par RCON, sinon kill). |
| `rcon.py --port <port-rcon> [--password <mdp>] [--host <hôte>] [--raw] "cmd1" "cmd2"...` | Exécute des commandes console et affiche les réponses complètes (ex. `leqg info`, `leqg diag` : une longue réponse arrive en plusieurs paquets de 4 Ko). Par défaut : port 25575, mot de passe `test` (celui du banc), codes `§` retirés ; `--raw` montre la réponse exacte du serveur (doit être du texte brut). Mot de passe refusé : « mot de passe RCON refusé » et code de sortie 2 ; serveur injoignable ou qui démarre encore : code 1. Le vrai `rcon-cli` de l'image itzg (`image-fs/usr-local-bin/rcon-cli` dans le scratchpad, si présent) transforme les `§` en couleurs ANSI : c'est ce que voit l'admin. |
| `robustesse-crash.sh <dossier> <port> <port-rcon> <jar> [n=5]` | Boucle « démarrer → modifier l'état en continu (mute / unmute d'un joueur déjà venu, « Fantome », qu'un bot fait passer au premier tour) → `kill -9` au hasard » (n fois) puis vérifie que `data.yml` et `data.yml.bak` restent lisibles (version, joueurs, muets, modules) et que l'état se recharge. |
| `robustesse-config.py <dossier>/plugins/LEQG <sauver\|syntaxe\|types\|supprimer\|restaurer>` | Abîme volontairement les 4 fichiers YAML (config.yml, survie.yml, chat.yml, voix.yml : erreur de syntaxe, mauvais types / hors limites, suppression) pour vérifier les avertissements et les valeurs par défaut. |
| `robustesse-jfr.py <fichier.jfr> [thread]` | Résume un enregistrement JFR du serveur de test : part du thread principal (« Server thread » par défaut) passée dans LEQG, par point d'entrée (voir « Charge » plus bas). |
| `bot/` (mineflayer) | Bots joueurs scriptables (scénarios ci-dessous). `node_modules` n'est pas versionné : `npm install` dans `tools/dev/bot`, ou dans un worktree d'agent `ln -s <dépôt principal>/tools/dev/bot/node_modules tools/dev/bot/node_modules` (ne pas committer ce lien). Aussi : `bot/rebuild-restart.sh [--skip-tests]` (recompile le plugin et redémarre le serveur de test sur le même monde ; `TS_DIR` = dossier du serveur, `PORT`, `RCON`), `bot/voice-e2e/build.sh <dossier>` (OpusTool et `LeqgTestHooks.jar`, voir l'astuce 5). |

Scénarios de bots (dans `tools/dev/bot/`, lancés avec `node`). Ceux qui s'appuient sur `bot-lib.js` lisent `PORT`
(jeu), `RCON` (port RCON) et `BOT` (pseudo) dans l'environnement, par exemple
`PORT=25681 RCON=25781 node noyau-commandes.js` ; les autres prennent les ports en arguments. Chacun finit par un
bilan « n/n réussis » (ou « VERDICT : OK (n/n) ») et un code de sortie 0 si tout passe. Le point d'apparition du monde
est lu dans `leqg info` (« Spawn : world X Y Z »).

- **Survie**
  - `survie-accueil.js <port> <rcon> <dossier-serveur>` : un tout nouveau joueur reçoit « Première venue au QG », les
    2 lignes de transparence du chat puis les 3 lignes d'accueil (proximité, « ! », talkie-walkie, `/hud`), une seule
    fois ; la liste des joueurs (`bot.tablist`) : en-tête « LEQG — le QG des potes », pied « 1 joueur en ligne », puis
    « 2 joueurs » chez les deux quand un second arrive et de nouveau « 1 joueur » après son départ ; `/hud` masque le
    tableau (`leqg info` le compte), data.yml le garde (`modules.survie.tableau-masque`), après reconnexion
    « Bon retour au QG » et toujours masqué, `/hud` le réaffiche ; `players_sleeping_percentage` = 33 dans les trois
    dimensions ; `leqg diag survie` sans avertissement.
  - `survie-sommeil.js` (`PORT`, `RCON`) : 3 bots sur une dalle au-dessus du point d'apparition ; à 33 %, 1 dormeur
    fait lever le jour ; témoin à 34 % : non ; `leqg diag survie` signale la valeur changée et `leqg reload` remet 33.
  - `survie-affichages.js <port> <rcon>` (le banc doit avoir le plugin de sonde `/sonde tableau` du vérificateur, sinon
    seule cette ligne échoue) : `/scoreboard … setdisplay list` (compteur de morts) et `below_name` (cœurs) restent
    visibles avec le tableau LEQG : objectifs recopiés `leqg_liste` et `leqg_sous_pseudo` (titre, rendu, scores des
    deux bots), un score changé arrive en ~0,2 s, aucun paquet quand rien ne change, `leqg diag survie` (✔ affichages
    recopiés, « tous les 5 ticks », « 70 ticks après la connexion », ℹ pour un objectif mis à droite), `/hud` rend le
    tableau principal, `setdisplay list` vide retire la copie. mineflayer (1.20.4) ne garde pas les scores 1.20.3+ :
    le script lit lui-même les paquets.
  - Le tableau à droite lui-même ne se lit qu'avec un vrai client (mineflayer, en 1.20.4, ne reçoit pas les noms des
    lignes) : voir plus bas ; par RCON, `leqg info` et `leqg diag survie` disent combien de joueurs le voient.
- **Noyau**
  - `noyau-commandes.js` (`PORT`, `RCON`, `BOT`) : `/lq` et `/leqg aide` d'un joueur sans permission (« Tu n'as pas
    la permission. » et ses commandes `/hud, /g, /radio`), aide complète pour un op sans les sous-commandes de La Brume,
    `leqg reset` inconnue, `leqg info` (édition Survie 2.0.0, sans chapitre ni Lueurs), `leqg diag xyz` et
    `leqg diag brume` (« Section inconnue »), `leqg diag survie`, en jeu et par RCON.
  - `noyau-securite.js` (`PORT`, `RCON`, `SERVER_DIR=<dossier>` ; serveur démarré avec data.yml ET data.yml.bak
    abîmés) : console « LEQG prêt, en MODE SÉCURITÉ », joueur non op refusé (maintenance), op admis et averti, ni accueil
    ni tableau, `leqg info`, `leqg save`, `leqg chat`, `leqg aide` et `leqg diag partie` le disent, et les deux
    fichiers ne sont jamais réécrits.
  - `noyau-barres.js <trames.opus>` (`PORT`, `RCON`) : priorité des barres d'action : un admin en `/ecoute` allume et
    éteint son talkie-walkie (message réservé 2,5 s) pendant qu'un faux client vocal parle ; l'indicateur montre vite
    qui parle et ne revient jamais avant la fin de la réservation, même quand son contenu change.
  - `noyau-mises-a-jour.js <phase>` (`PORT`, `RCON`, `SERVER_DIR=<dossier>`, `STATE=<fichier>` ; phases dans l'ordre de
    l'en-tête, qui dit quand arrêter ou relancer le serveur : `ancien`, `modifier`, `apres`, `redemarrage`, `adopter`,
    `jar <plugin.jar> <sortie.jar>`, `modifier2`, `nouvelle`) : mise à jour d'un serveur « La Brume » (le LEQG.jar
    1.0.0 de `dist/leqg-server-pack.zip` au commit 7af751c) vers la 2.0.0 : config.yml et chat.yml jamais modifiés
    mis à jour (copies dans `anciens/`), survie.yml créé et suivi, voix.yml modifié intact avec ⚠ « version plus
    récente » et son modèle, fichiers de La Brume gardés tels quels avec une ligne ℹ, data.yml copié dès le démarrage
    dans `data.yml.la-brume-<date>` puis réécrit au format 2 (joueurs et mute repris), « Bon retour au QG » ; rien de
    plus au redémarrage suivant ; adoption par suppression + `leqg reload` ; avec un plugin plus récent, fichier suivi
    mis à jour et ⚠ pour le fichier modifié.
- **Chat et vocal**
  - `chat-test.js <port> <rcon> <dossier-serveur> [redemarrage]` : proximité, global (`!` et `/g`), « personne ne
    t'entend », écoute, filtre, mute (et sa fin), `/msg` et `/teammsg` copiés, transparence, messages d'arrivée et de
    départ (« rejoint le QG », « quitte le QG »), rayon changé par `/leqg reload` ; `redemarrage` : le mute survit au
    redémarrage (voir l'en-tête).
  - `social-signe.js <port> <rcon> <dossier-serveur>` (serveur avec Simple Voice Chat ; chat signé, vérifié sur les
    paquets bruts reçus par les bots : un message censuré ou un « !message » n'arrive jamais en player_chat avec le
    texte d'origine mais en message du serveur, seule l'alerte du filtre cite l'original, la console note la ligne
    censurée ; un message ordinaire reste signé ; `/ecoute` ne promet le vocal qu'à un admin qui l'entend : sans le
    mod, mod non connecté, mod connecté, `ecoute.active: false`).
  - `social-e2e.js <port> <rcon> <dossier-de-travail> <classpath-OpusTool>` : chat et vrai vocal intégrés
    (`/ecoute`, `/mute`, radio : transmission réelle en Opus entre faux clients) ; prérequis `tone.opus`.
  - `social-filter.js <port> <rcon>` : filtre sur panneau, livre, enclume.
  - `social-join.js <port> <rcon> [sans-svc]` : transparence, détection du mod vocal, messages d'arrivée
    (« Première venue au QG »), barres d'action `/ecoute` et talkie-walkie.
  - `social-novc.js <port> <rcon>` (serveur lancé avec `--sans-voicechat`) : chat, `/ecoute` et `/mute` sans le
    vocal, fin automatique d'un mute.
  - `social-radio.js <port> <rcon> <dossier-serveur>` : talkie-walkie récupéré intact d'une tombe GravesX (allumé, même
    canal, vu par le module vocal), radio rangée dans une boîte de Shulker ou le coffre de l'Ender (ne capte rien),
    deux radios allumées.
  - `social-probe.js <port> <rcon> [secondes=6]` : ce que reçoit un admin en `/ecoute` pendant quelques secondes.
  - `voice-radio.js <port> <rcon> [avec-svc|sans-svc]` : talkie-walkie (menu, préréglage « Le QG » sur le canal 7,
    recette, jamais ingrédient ; `avec-svc` vérifie aussi le rappel du mod manquant ; `sans-svc` : radio muette mais
    utilisable).
  - `voice-e2e.js <port> <rcon> <dossier-de-travail> <classpath-OpusTool>` + `svc-client.js` : vrai vocal (voir
    l'astuce 5).
  - `voice-persist.js <port>` : après un redémarrage, le talkie-walkie garde son état (`/radio info`).
- **Robustesse, parcours, déploiement**
  - `robustesse-jeu.js <port> <rcon> jouer | charge <minutes> | rester <s>` : `jouer` : 3 bots modifient l'état (chat,
    un muet, un tableau masqué, des radios) ; `charge` : 6 bots qui marchent et sautent sans arrêt autour du point
    d'apparition (le tableau de chacun change plusieurs fois par seconde), TPS et part de LEQG (`leqg diag perf`)
    relevés chaque minute ; `rester` : un bot garde le point d'apparition chargé.
  - `parcours-bot.js` (`PORT`, `CTRL`, `RCON`) + `parcours-ctl.js <port-ctrl> "<extrait>"` (ou `-f <fichier.js>`) :
    des bots restent connectés et exécutent les extraits JavaScript envoyés, pas à pas.
  - `ops-docker-test.js <port> <rcon> <mdp> [pseudo] [--sans-liste-blanche]` (ce qu'apporte le pack serveur : refus
    par la liste blanche puis `whitelist add`, Simple Voice Chat en français, mort → tombe GravesX : messages du
    chat, menu `/graves`, boussole, hologramme lu par le bot et par RCON, récupération accroupi + clic droit, objets
    et expérience rendus ; aucun « (e) », « (s) », « ✘ » ni « 12.5x » ; `--sans-liste-blanche` sur le banc lancé avec
    `--prod`). Le bot meurt sur un sol libre à plus de 32 blocs du point d'apparition, loin de toute tombe, tué par un
    squelette, et réapparaît un instant après, comme un vrai joueur (la réapparition se fait jusqu'à une dizaine de
    blocs du point d'apparition) : sa boussole est cherchée dès la réapparition (GravesX la retire dès qu'on change de
    bloc à moins de 15 blocs de la tombe). Le nom du monde de la boussole et la signature de l'avis de décès sont lus
    dans les réglages GravesX du pack (`server/pack/plugins/GravesX/config` : `language/fr-FR.yml`, ligne
    « world: … », et `aa-leqg.yml`, « author: … ») ; ni cause de mort ni « Skeleton » sur la tombe, sans
    « Objets : 0 » ni « Expérience : 0 ».
  - `deploiement-docker-test.js <port> <rcon> <mdp> [charge-bots] [charge-secondes]` (dans le conteneur Docker, ou sur le
    banc après `whitelist on` : inconnu refusé, op non inscrit accepté, joueur inscrit non op qui reçoit l'accueil et
    casse un bloc tendre près du point d'apparition — spawn-protection=0 —, remis ensuite ; la charge facultative
    mesure la mémoire). Les deux s'arrêtent avec « mot de passe RCON refusé » si le mot de passe est faux.
  - `arret-progres.js <port> <rcon> <dossier-serveur> arret|retour|reload|graves` (banc `--prod` ; `DEUX=1` : deux
    bots ; redémarrer le serveur entre `arret` et `retour`) : les progrès (advancements) gagnés juste avant `stop`,
    `leqg reload` (voix.yml inchangé, puis recette du talkie changée) ou `graves reload` sont gardés. Le script vérifie
    le fichier de progrès après l'arrêt, qu'aucun progrès n'est annoncé de nouveau à la connexion suivante, l'au revoir
    de LEQG en français à l'arrêt, le talkie fabriqué avec la recette en place, et l'absence de recette de jeton de
    tombe. `graves reload` écrit dans la console « Error unloading IntegrationManager via unload():
    org/skriptlang/skript/addon/SkriptAddon » et une longue pile d'erreurs : message connu de GravesX 2026.4.9.3 sans
    Skript, sans conséquence. Aucun réglage ne le fait taire (`integration.skript.enabled: false` non plus : GravesX
    cherche la méthode `unload` par réflexion, ce qui charge les types de toutes les méthodes d'`IntegrationManager`,
    dont `getSkript()`). Un redémarrage applique aussi les réglages des tombes.
  - `arret-tombes.js <port> <rcon> [spawn] [champ] [tete] [eau] [lave] [air]` (banc `--prod` ; sans argument : tous) :
    où GravesX pose les tombes avec les réglages du pack. Deux morts sur le même bloc (point d'apparition, puis en
    plein champ), le bot placé dans le bloc de la première tombe : la seconde va sur un bloc voisin, pas sous le sol.
    `tete` : comme un vrai joueur revenu au même endroit, le bot se tient sur la tête de la première tombe (un joueur
    ne peut pas être dans son bloc) : la seconde va juste au-dessus. Noyade dans un bassin : à la surface. Lave : au
    bord de la fosse. Mort 4 blocs en l'air : là où le joueur est mort. Chaque tombe se récupère, et le terrain creusé
    est rebouché.
  - `outils-annonces-ops.js <port> <rcon> <dossier-serveur> [pseudo]` (banc `--prod`) : un bot op est connecté
    pendant que le vrai `server/pack/leqg-sauvegarde.sh` tourne contre le banc (`LEQG_DATA`, `rcon-cli` remplacé par
    `rcon.py`). Il reçoit l'annonce grise « Sauvegarde du monde terminée ✔ », et, avec `broadcast-rcon-to-ops=false`
    dans `server.properties` (variable `BROADCAST_RCON_TO_OPS` de `leqg.env`), aucune ligne « [Rcon: …] », ni en jeu ni
    dans la console ; avec `true` (défaut du banc, contre-épreuve) : trois (save-off, save-all, save-on).
  - `smoke.js <port> [pseudo]` : simple connexion d'un bot (`MCV` = version du protocole, 1.20.4 par défaut).
  - `releve.js <port> <pseudo> <cx> <floorY> <cz> <sortie.json> [rayon=18]` : relevé des blocs autour d'un point,
    pour vérifier une construction ou un terrain à l'œil, sans client.
- **Bibliothèques** (pas des scénarios) : `bot-lib.js` (bots et RCON, variables `PORT`, `RCON`, `BOT`),
  `social-lib.js`, `rcon-client.js` (une réponse de plus de 4096 octets n'est lue qu'en partie), `svc-client.js` (faux
  client Simple Voice Chat).

Les scénarios de l'ancienne édition « La Brume » (brume-*, monde-*, progression-*, coeur.js, parcours-protection.js,
parcours-yeux.js) ont été retirés avec elle ; ils restent dans l'historique git (commit 7af751c).

Variable obligatoire : `LEQG_TEST_CACHE` = dossier contenant `paper.jar` (Paper 26.3, build 263 ou 264 : un dossier par
build), `libraries/` et `mojang-cache/` (copiés d'un premier démarrage, accélère les suivants), `plugins/`
(voicechat-bukkit-2.6.27.jar, GravesX-2026.4.9.3.jar) et `testplugins/` (ViaVersion + ViaBackwards, pour les bots).

**Tester ce qui tournera vraiment** : lancer avec `--prod`, qui copie les réglages des plugins du server pack et prend
les distances de production. (À la main : `cp -r server/pack/plugins/* <dossier>/plugins/` **après** un `--fresh`,
jamais avant, puisque `--fresh` efface le dossier.) Les valeurs de `server.properties` de production sont les variables
itzg de `server/leqg.env` ; le banc garde les autres valeurs par défaut de Minecraft, par exemple
`broadcast-rcon-to-ops=true` (un op y voit les lignes « [Rcon: …] » des commandes RCON, pas en production).
Un pack de données de monde se teste en le posant dans `<dossier>/world/datapacks/` AVANT le premier
démarrage d'un monde neuf (sans `--fresh`, qui effacerait le dossier : créer le dossier, y mettre le pack, puis
lancer `start-test-server.sh` sans `--fresh`).

Le serveur est arrêté au bout d'une heure (`timeout 3600` dans le script). Le PID dans `<dossier>/server.pid` est celui
de `timeout` : la JVM est son enfant (`pgrep -P "$(cat <dossier>/server.pid)" java`, utile pour `kill -9` ou `jcmd`).

## Règles pour les bots

- Utiliser le protocole **1.20.4** (`version: '1.20.4'`) : ViaVersion/ViaBackwards (installés seulement sur le serveur
  de test) traduisent. Avec 1.21.x / 26.1, mineflayer est expulsé (`invalid_player_movement`).
- Les bots sont en mode hors-ligne (`auth: 'offline'`) : donner l'op via RCON (`op BotTest`) si besoin
  (ex. `/radio donner` lancé par un bot).
- Pour tester une règle : préparer l'état par RCON (`tp BotTest x y z`, `mute`, `gamerule`...), agir avec le bot, puis
  vérifier par RCON (`leqg info`, `leqg diag survie`...) et par les messages reçus par le bot.
- Plusieurs serveurs en parallèle : ports différents (ex. 25681/25781 pour le jeu/RCON), un dossier chacun.

### Astuces (Paper 26.3 + ViaVersion + mineflayer)

1. **Clic droit sur une entité** : `bot.activateEntity` est ignoré. Envoyer le paquet « interact_at » :
   `bot._client.write('use_entity', { target: entity.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking: false })`.
2. **Barre d'action** : mineflayer ne traite pas le paquet 1.17+ ; écouter `bot._client.on('action_bar', d => …)`
   (voir `bot-lib.js`, qui le décode avec prismarine-chat).
3. **Textes cliquables `ClickEvent.callback`** (Adventure) : ils arrivent chez le bot comme une commande
   `/vv_<uuid>` (traduction ViaVersion) ; pour « cliquer », l'envoyer avec `bot.chat('/vv_<uuid>')`.
4. **Utiliser un objet après avoir visé** (perle de l'Ender...) : attendre ~300 ms après `bot.lookAt(...)` avant
   `bot.activateItem()`, sinon l'objet part dans l'ancienne direction.
5. **Vrai vocal testable** : `voice-e2e.js` + `svc-client.js` (faux client Simple Voice Chat scriptable). Construire les
   outils avec `tools/dev/bot/voice-e2e/build.sh <dossier>` (OpusTool + `LeqgTestHooks.jar`, à copier dans
   `<dossier-serveur>/plugins/` : il ajoute `/testspy` et `/testmute`, pour le banc uniquement), puis les trames de
   test : `java -cp <voicechat-bukkit-2.6.27.jar>:<dossier>/opus OpusTool gen <dossier-de-travail>/tone.opus 100`
   (le fichier que lisent `voice-e2e.js`, `social-e2e.js` et `noyau-barres.js`). `voice-e2e.js` rend son admin op :
   le module chat coupe l'écoute de qui n'a pas la permission `leqg.ecoute`. Sa vérification « un paquet vide de fin
   de flux » donne la plus longue pause d'envoi du bot : au-delà de 350 ms (`fin-transmission-ms`), la transmission
   est coupée en deux par le serveur, comme prévu ; machine trop chargée, relancer.
6. **Bruit « explosion »** : ViaBackwards transforme certaines poussées de vitesse en paquet « explosion » que
   mineflayer n'arrive pas à lire (`Chunk size is 76 but only 46 was read`). Simple bruit dans le journal du bot, sans
   conséquence.
7. **Configs de production** : lancer avec `--prod` (voir plus haut).
8. **Compter par RCON** : `execute if entity …` répond `Test passed. Count: N`.
9. **Heure du jour en 26.3** : `time query daytime` n'existe plus ; `time query day` répond « Timeline minecraft:day
   is at N tick(s) » ; `time add 24000` passe au jour suivant (« Jour 2 » dans le tableau).
10. **Mort et réapparition** : créer le bot avec `respawn: false`, puis appeler `bot.respawn()` une ou deux secondes
    après sa mort, comme un vrai joueur. La réapparition immédiate de mineflayer arrive parfois avant la pose de la
    tombe GravesX, et il n'y a alors pas de boussole.
11. **Règles de jeu par monde** : `gamerule …` par RCON vise le monde principal ; pour le Nether ou l'End :
    `execute in minecraft:the_nether run gamerule …`.

## Robustesse : ce qui est vérifié et comment le refaire

- **Persistance** : `node robustesse-jeu.js <port> <rcon> jouer`, puis arrêt propre et redémarrage → `leqg info`,
  `leqg diag`, `diff` de `data.yml` (seuls les champs `vu:` changent).
- **Arrêt et rechargements** : dans Paper 26.3, ajouter ou retirer une recette relit depuis le disque les progrès des
  joueurs connectés. LEQG ne touche plus à la recette du talkie à l'arrêt, et au `leqg reload` seulement si elle a
  changé (`RecipeSpecTest`), joueurs sauvegardés d'abord. Le pack coupe la recette du jeton de tombe de GravesX.
  `arret-progres.js arret|retour|reload|graves` le vérifie (arrêt avec deux joueurs, rechargements de LEQG et de
  GravesX). L'au revoir en français aux joueurs encore connectés à l'arrêt (`message-arret` de config.yml) :
  `ArretServeurTest` ; un `message-arret` vide (`""`) ou qui n'est pas un texte donne un avertissement dans la
  console et dans `leqg diag config`, et une ligne `message-arret:` sans rien derrière compte comme absente, sans
  avertissement (`ConfigFilesTest`). `leqg reload` avec des joueurs connectés : les tableaux sont redessinés sur place,
  jamais en double (vérifié avec le vrai client).
- **Plantage** : `sauvegarde-auto-secondes: 10` dans `plugins/LEQG/config.yml`, puis `robustesse-crash.sh … 5`.
  data.yml est écrit en fichier temporaire, forcé sur le disque, puis renommé ; la version précédente est copiée en
  `data.yml.bak`. Perte maximale = l'intervalle de sauvegarde automatique.
- **Fichier d'état abîmé** : remplacer une ligne de `data.yml` par du YAML invalide (ou le vider) → au démarrage,
  restauration depuis `data.yml.bak` (ERREUR dans la console + avertissement dans `leqg diag partie`), le fichier abîmé
  est gardé en `data.yml.illisible-<date>`. Si les deux sont illisibles : **mode sécurité** (modules arrêtés, rien
  n'est écrit, joueurs non-op refusés avec un message de maintenance, op admis et averti) : `noyau-securite.js` le
  vérifie en jeu, `CommandesNoyauTest` et `SousCommandesDesModulesTest` les réponses (`leqg info` : « Mode sécurité :
  data.yml n'a pas été lu », `leqg save` refusé, sous-commandes des modules arrêtés : « Mode sécurité : cette partie
  de LEQG est arrêtée », `leqg aide` les liste à part). La console dit « LEQG prêt, en MODE SÉCURITÉ… » au démarrage.
- **Ancien serveur « La Brume »** : `noyau-mises-a-jour.js` (voir plus haut) et `GameStateTest` (data.yml de La Brume
  reconnu), `DiagSubcommandsTest` (fichiers de La Brume restés là : une ligne ℹ, jamais supprimés),
  `ConfigUpdatesTest` (liste figée des versions publiées : chat.yml, config.yml, voix.yml).
- **Sauvegarde et restauration (scripts du pack)** : `python3 -m unittest discover -s scripts/tests -v` lance les
  vrais `server/pack/leqg-sauvegarde.sh` et `leqg-restauration.sh` sur un faux `/data` (variable `LEQG_DATA`,
  réservée aux tests), avec un faux `rcon-cli` et un faux « java » qui réécrit `data.yml` toutes les 20 ms
  (`pgrep` / `pkill` remplacés : ils ne visent que lui). Vérifié : code 1 de tar accepté, vraie erreur et coupure
  (SIGHUP) sans `.tmp` restant ni `save-off` oublié, vieux `.tmp` supprimé, deux sauvegardes en même temps, serveur
  qui démarre, restauration qui gagne la course contre la sauvegarde automatique (gel du serveur), échec avant ou
  pendant l'échange, connexion coupée pendant l'échange. Les annonces aux joueurs passent par `tellraw @a` (texte
  gris, sans « [Rcon] ») ; `suivi-des-modeles.txt`, `anciens/` et `modeles/` sont sauvegardés et restaurés avec le
  reste. `scripts/tests/test_pack_serveur.py` : ligne « Pack construit le … » de `leqg-pack.txt` (commit,
  modifications non commitées, hors dépôt git, lien `node_modules` d'un worktree ignoré), `scripts/compare-packs.py`,
  la vérification de chaque pack par `build-pack.sh` et l'étape « Enregistrer dist/ » de « Publier les packs », dans des
  dépôts git jetables. La même ligne, lue par `leqg diag` et `leqg info` : `PackInfoTest`.
- **Configs** : `robustesse-config.py … syntaxe|types|supprimer`, puis redémarrage ou `leqg reload`, puis
  `leqg diag config` (état de chaque fichier, ligne de l'erreur) et la console (avertissements par clé ; survie.yml :
  « survie.yml : tableau.periode-ticks = 1 hors limites (5 à 100) : 5 utilisé »…). Mises à jour des fichiers par un
  nouveau plugin : `ConfigUpdatesTest`, et `noyau-mises-a-jour.js` en jeu. La lecture tolérante de survie.yml :
  `SurvieSettingsTest`.
- **Plugins tiers absents** : `--sans-voicechat`, `--sans-gravesx` → `leqg diag` explique ce qui manque.
- **Charge** : `LEQG_TEST_XMX=4G start-test-server.sh … --prod`, `node robustesse-jeu.js <port> <rcon> charge 10`,
  et un profil JFR : `jcmd <pid-jvm> JFR.start duration=480s settings=profile filename=charge.jfr`, puis
  `jfr print --events jdk.ExecutionSample charge.jfr` (ou `jfr summary`), ou
  `python3 tools/dev/robustesse-jfr.py charge.jfr` pour la part de LEQG par point d'entrée. Mesuré avec 6 bots qui
  bougent sans arrêt (tableaux mis à jour en continu) : TPS 20, LEQG ≈ 0,4 % du thread principal (dont ≈ 0,3 % pour la
  tâche du tableau). La machine de test est partagée : les TPS mesurés ici sont pessimistes.

## Répétition avec la vraie image Docker (pack servi en local)

Pour essayer un pack pas encore publié avec l'image de production : `server/docker-compose.yml` plus une surcharge
de test (autres ports publiés, `ONLINE_MODE=FALSE` et ViaVersion/ViaBackwards pour les bots, proxy de la machine),
avec `GENERIC_PACK` qui vise un serveur http local (`python3 -m http.server`) au lieu de GitHub. Les commandes
d'admin passent par `docker exec leqg-minecraft rcon-cli "…"`, comme dans le Web SSH.

- **Après avoir copié un nouveau pack dans le dossier servi, faire `touch` sur le fichier.** L'image ne le
  télécharge qu'avec « If-Modified-Since » (date du pack déjà dans `/data/packs/`) : le serveur de Python répond 304
  si le fichier servi n'est pas plus récent, et l'image garde l'ancien pack sans rien dire (le journal n'a que
  « Checking if generic packs are up to date », pas « Generic pack(s) are out of date. Re-applying… »). GitHub
  (raw) répond 200 pour toute date passée : la production n'est pas concernée.
- Vérifier ensuite le pack vraiment installé : `docker exec leqg-minecraft sha1sum /data/packs/*.zip` doit donner
  le SHA-1 du zip servi (`sha1sum`), et `docker exec leqg-minecraft head -4 /data/leqg-pack.txt` sa ligne « Pack
  construit le … ».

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
- Piloter : `xdotool key t`, `xdotool type "/hud"`, `xdotool key Return`, `xdotool keydown Tab` / `keyup Tab` (liste
  des joueurs), `xdotool mousedown 3` / `mouseup 3` (clic droit), `xdotool mousemove X Y click 1` (dans un menu).
  Placer la caméra par RCON : `tp LEQGTest x y z yaw pitch`.
- Capturer : `DISPLAY=:78 import -window root capture.png`. Le journal du client est dans
  `mc/logs/latest.log` (lignes `[CHAT]`, connexion du vocal).
- Vérifié ainsi (édition Survie, Paper 26.3 build 264) :
  connexion et vocal connecté ; « Première venue au QG », transparence et accueil dans le chat ; **tableau à droite** :
  titre « LEQG Survie », « X Y Z », « Direction : Nord-est (NE) », biome vanilla traduit (« Rivière », « Terres
  désolées du Nether »), « Jour 1 » puis « Jour 2 »
  après `time add 24000` (aussi dans le Nether), « 1 joueur en ligne » ; liste des joueurs (en-tête et pied LEQG ;
  couleur d'une équipe `/team` bien affichée malgré le tableau à part ; compteur de morts de
  `/scoreboard objectives setdisplay list` visible avec le tableau à droite) ; `/hud` masque puis réaffiche ; `leqg reload`
  (couleurs du tableau changées) sans tableau en double ; chat de proximité (« Personne ne t'entend… »), « ! » global,
  talkie-walkie (« Talkie-walkie allumé — canal 7 (Le QG) ») ; au revoir en français à l'arrêt, puis « Bon retour au
  QG » après le redémarrage, un seul tableau.

## Pack de ressources : le talkie-walkie en 3D

`client/ressources/` contient les sources du pack de ressources LEQG et `dist/leqg-ressources.zip` le zip publié
(fait pour être proposé par le serveur aux joueurs à la connexion). Le pack ne modifie qu'un objet de Minecraft, l'éclat d'écho :
`assets/minecraft/items/echo_shard.json` choisit le modèle d'après le premier texte du composant
`custom_model_data` (`leqg:talkie` → talkie éteint, `leqg:talkie_allume` → talkie allumé) et retombe sur le modèle
vanilla `minecraft:item/echo_shard` pour tout le reste. Un joueur qui refuse le pack voit donc l'éclat d'écho normal.
Détails (fichiers, modifier le dessin) : `client/README.md`.

**Reconstruire et tester hors jeu**
```bash
python3 tools/ressources/dessiner_talkie.py      # textures, modèles 3D et pack.png (Pillow) dans client/ressources/
python3 tools/ressources/dessiner_talkie.py --apercu /tmp/apercu.png   # planche agrandie : textures et vues de face
python3 scripts/build-ressources.py              # vérifie les sources, écrit dist/leqg-ressources.zip, affiche taille et SHA-1
python3 -m unittest scripts/tests/test_ressources.py -v
# en plus, comparaison avec le vrai jeu (format des packs, modèle vanilla de l'éclat d'écho) :
LEQG_CLIENT_JAR=<client>/mc/versions/fabric-26.3-0.20.1/fabric-26.3-0.20.1.jar python3 -m unittest scripts/tests/test_ressources.py -v
```
- Le zip est reproductible : mêmes sources → même SHA-1 (entrées triées, date et droits fixes, fichiers stockés sans
  compression). À chaque changement de `client/ressources/`, le reconstruire et le commiter : `test_zip_publie_a_jour`
  échoue sinon. Le SHA-1 change alors aussi : c'est celui que le serveur annonce aux joueurs (le jeu refuse un pack
  dont le SHA-1 ne correspond pas).
- `build-ressources.py` refuse d'écrire le zip si un JSON est invalide, si un modèle ou une texture cités manquent,
  si le format du pack n'inclut pas celui de 26.3 ou si le repli de l'éclat d'écho n'est plus le modèle vanilla.
- Vérifié dans le jeu 26.3 lui-même (classes du client, lisibles avec `javap`) : packs de ressources au format 97.1
  (`version.json` : `resource_major` 97, `resource_minor` 1) ; `pack.mcmeta` avec `min_format` et `max_format` (un
  entier = toute la version majeure ; `supported_formats` est refusé au-delà du format 64) ; éléments des modèles :
  `from`/`to` entre -16 et 32, rotation `axis` + `angle` (n'importe quel angle) ou `x`/`y`/`z`, `light_emission`
  de 0 à 15, `shade_direction_override` (il n'y a plus de `shade`) ; affichages `thirdperson_righthand`/`lefthand`,
  `firstperson_righthand`/`lefthand`, `head`, `gui`, `ground`, `fixed`, `on_shelf` (le jeu met lui-même en miroir
  les réglages « main gauche » : ils ont les mêmes valeurs que la main droite) ; propriété `select`
  `minecraft:custom_model_data` avec `index` (défaut 0) qui compare des textes.

**Vérifier avec le vrai client** (installation : section précédente)
1. Servir le zip : `python3 -m http.server 25771 --bind 127.0.0.1 --directory <dossier du zip>`.
2. Dans le `server.properties` du serveur de test : `resource-pack=http\://127.0.0.1\:25771/leqg-ressources.zip`,
   `resource-pack-sha1=<SHA-1 affiché par build-ressources.py>`, `require-resource-pack=false`, `online-mode=false`.
3. À la connexion, le jeu demande « Ce serveur recommande l'utilisation d'un pack de ressources personnalisé.
   Voulez-vous le télécharger et l'installer automagiquement ? » : cliquer sur **Oui** (`xdotool mousemove X Y click 1`
   sur le bouton ; le choix est ensuite retenu pour ce serveur dans `servers.dat`). Pour revoir la question, effacer
   `servers.dat` et le dossier `downloads/` du client.
4. Donner les objets (console ou RCON) :
   ```
   give LEQGTest minecraft:echo_shard[minecraft:custom_model_data={strings:["leqg:talkie"]}]
   give LEQGTest minecraft:echo_shard[minecraft:custom_model_data={strings:["leqg:talkie_allume"]}]
   give LEQGTest minecraft:echo_shard[minecraft:custom_model_data={strings:["leqg:talkie_allume"]},minecraft:enchantment_glint_override=true]
   give LEQGTest minecraft:echo_shard
   ```
   (`item replace entity LEQGTest weapon.offhand with …` pour la main gauche ; au sol : `summon minecraft:item … {Item:{id:"minecraft:echo_shard",count:1,components:{"minecraft:custom_model_data":{strings:["leqg:talkie"]}}}}` ;
   dans un cadre : `summon minecraft:item_frame … {Facing:2b,Item:{…}}`.)
5. Regarder chaque vue : barre d'objets et inventaire (E), main droite, main gauche, troisième personne (F5, deux
   fois pour se voir de face), au sol, dans un cadre, sur une étagère, la nuit (l'écran et le voyant du talkie allumé
   brillent : `light_emission`). L'éclat d'écho sans `custom_model_data` doit rester celui de Minecraft.
6. Journal du client (`mc/logs/latest.log`) : « Reloading ResourceManager: … server/… » et aucune erreur de modèle
   ou de texture (`Unable to load`, `Missing`, `Couldn't`, exception). Au premier téléchargement, « Existing file
   …/downloads/… not found or had mismatched hash » est normal (le pack n'était pas encore en cache).

Pour régler les positions (dans la main, au sol, dans un cadre…) sans reconstruire à chaque fois : un pack local
dans `<mc>/resourcepacks/<nom>/`, activé dans `options.txt` (`resourcePacks:["vanilla","file/<nom>"]`), se recharge
en jeu avec F3+T. Le pack du serveur passe par-dessus les packs locaux : mettre les variantes à comparer sur un autre
objet (par exemple l'éclat d'améthyste, avec `custom_model_data` "v1", "v2"…) pour les voir côte à côte dans la
barre d'objets, puis reporter les valeurs choisies dans `AFFICHAGE` (`tools/ressources/dessiner_talkie.py`).

## Ce qu'on ne peut pas tester ici

- Une vraie coupure de courant (le `kill -9` ne simule qu'un plantage du processus ; l'écriture forcée sur le disque
  couvre le reste).
- Le son réel et le micro (pas de carte son : le client dit « Microphone non disponible ») : la transmission radio
  est vérifiée avec de faux clients vocaux (`social-e2e.js`, `voice-e2e.js`).
- Les écrans du panneau de Minestrator et son vrai réseau.
