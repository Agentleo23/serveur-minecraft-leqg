# Tester le plugin LEQG localement

## Outils (`tools/dev/`)

| Outil | Rôle |
|---|---|
| `start-test-server.sh <dossier> <port> <port-rcon> <LEQG.jar> [options]` | Lance un serveur Paper 26.3 jetable (offline, RCON mot de passe `test`, vocal UDP = port+1000) en arrière-plan, et n'écrit `READY` qu'une fois que **ce** démarrage a écrit « Done » et que RCON répond : un bot ou une commande RCON peuvent suivre tout de suite, même après un redémarrage sans `--fresh`. Log : `<dossier>/server.log` (celui du démarrage précédent : `server.log.prev`). Options : `--fresh` (monde neuf), `--no-via` (sans ViaVersion : pas de bots), `--sans-voicechat`, `--sans-gravesx` (tester l'absence d'un plugin tiers), `--prod` (production : distances de vue/simulation 8/6 au lieu de 6/4, **et** réglages des plugins du server pack `server/pack/plugins` — GravesX en français, Simple Voice Chat — copiés s'ils manquent, donc aussi juste après `--fresh`, qui efface le dossier). Variable `LEQG_TEST_XMX` (défaut `2G`) : mémoire Java, `4G` comme en production. |
| `stop-test-server.sh <dossier> <port-rcon>` | Arrête proprement le serveur (`stop` par RCON, sinon kill). |
| `rcon.py --port <port-rcon> [--password <mdp>] [--host <hôte>] [--raw] "cmd1" "cmd2"...` | Exécute des commandes console et affiche les réponses complètes (ex. `leqg info`, `leqg diag` : une longue réponse arrive en plusieurs paquets de 4 Ko). Par défaut : port 25575, mot de passe `test` (celui du banc), codes `§` retirés ; `--raw` montre la réponse exacte du serveur (doit être du texte brut). Mot de passe refusé : « mot de passe RCON refusé » et code de sortie 2 ; serveur injoignable ou qui démarre encore : code 1. Le vrai `rcon-cli` de l'image itzg (`image-fs/usr-local-bin/rcon-cli` dans le scratchpad, si présent) transforme les `§` en couleurs ANSI : c'est ce que voit l'admin. |
| `robustesse-crash.sh <dossier> <port> <port-rcon> <jar> [n=5]` | Boucle « démarrer → modifier l'état en continu → `kill -9` au hasard » (n fois) puis vérifie que `data.yml` et `data.yml.bak` restent lisibles et que la partie se recharge. |
| `robustesse-config.py <dossier>/plugins/LEQG <sauver\|syntaxe\|types\|supprimer\|restaurer>` | Abîme volontairement les 10 fichiers YAML (erreur de syntaxe, mauvais types / hors limites, suppression) pour vérifier les avertissements et les valeurs par défaut. |
| `robustesse-jfr.py <fichier.jfr> [thread]` | Résume un enregistrement JFR du serveur de test : part du thread principal (« Server thread » par défaut) passée dans LEQG, par point d'entrée (voir « Charge » plus bas). |
| `bot/` (mineflayer) | Bots joueurs scriptables (scénarios ci-dessous). `node_modules` n'est pas versionné : `npm install` dans `tools/dev/bot`, ou dans un worktree d'agent `ln -s <dépôt principal>/tools/dev/bot/node_modules tools/dev/bot/node_modules` (ne pas committer ce lien). Aussi : `bot/rebuild-restart.sh [--skip-tests]` (recompile le plugin et redémarre le serveur de test sur le même monde ; `TS_DIR` = dossier du serveur, `PORT`, `RCON`), `bot/monde-testplugin/build.sh <dossier-plugins>` (plugin de test `/mtest`, voir `monde-test.js`), `bot/voice-e2e/build.sh <dossier>` (OpusTool et `LeqgTestHooks.jar`, voir l'astuce 5). |

Scénarios de bots existants (dans `tools/dev/bot/`, lancés avec `node`). Ceux qui s'appuient sur `brume-lib.js` lisent
`PORT` (jeu), `RCON` (port RCON) et `BOT` (pseudo) dans l'environnement, par exemple
`PORT=25612 RCON=25712 node brume-test.js all` ; les autres prennent les ports en arguments.

- **Noyau**
  - `noyau-barres.js <x-bord-est> <z> <y-sol> <trames.opus>` (`PORT`, `RCON`) : priorité des barres d'action : un
    admin en `/ecoute` marche dans la Brume pendant qu'un faux client vocal parle ; mesure les délais en ms.
  - `noyau-commandes.js` (`PORT`, `RCON`, `BOT`) : `/lq` et `/leqg aide` d'un joueur sans permission (« Tu n'as pas
    la permission. » et ses commandes), aide complète pour un op, `leqg diag xyz` (« Section inconnue »), en jeu et
    par RCON.
  - `noyau-mises-a-jour.js <phase>` (`PORT`, `RCON`, `SERVER_DIR=<dossier>`, `STATE=<fichier>` ; phases dans l'ordre de
    l'en-tête, qui dit quand arrêter ou relancer le serveur : `modifier`, `apres`, `redemarrage`, `adopter`,
    `jar <plugin.jar> <sortie.jar>`, `modifier2`, `nouvelle`) : mise à jour des `plugins/LEQG/*.yml` par un nouveau
    plugin. Partir d'un monde neuf avec l'ancien plugin (`git show 8185b7a:dist/leqg-server-pack.zip`). Vérifie :
    fichier jamais modifié mis à jour (copie dans `anciens/`, nouvelle transparence reçue par un bot) ; fichier modifié
    intact, avec son modèle dans `modeles/` et le ⚠ de `leqg diag config` ; rien de plus au redémarrage suivant ;
    adoption par suppression + `leqg reload` ; avec un plugin plus récent, fichier suivi mis à jour et ⚠ « version plus
    récente » pour le fichier modifié.
- **Progression** (tous avec `PORT`, `RCON`, sauf `coeur.js`)
  - `coeur.js <port> <pseudo> <x> <y> <z> [actions…]` : clic droit sur le Cœur (x y z = bloc du Cœur), lecture du
    menu, puis les actions `clic:<case>`, `attendre:<ms>`, `fermer`, `ouvrir`.
  - `progression-boucle.js` : boucle du chapitre 1 (dépôt avec objets gardés, relance, offrande remplie, carte,
    Rite, récompenses hors ligne, refuge, victoire) ; monde neuf, `leqg debug progression on`.
  - `progression-carte.js` : menu du Cœur → carte de la Brume → double clic sur une frontière : 1 Lueur = 1 chunk
    (il faut au moins 1 Lueur).
  - `progression-donnees.js` : objets qui portent toujours des données (livre enchanté, potions, carte, fusée…) :
    le Cœur les juge-t-il « personnels » ? (`leqg debug progression on`).
  - `progression-reset.js avant|apres` (`STATE=<fichier>` ; redémarrer entre les deux) : remise à zéro depuis le
    chapitre 5 et reconstruction sur place. `avant` accomplit d'abord le Rite IV pendant l'absence d'un joueur connu,
    puis vérifie que l'ancien Sanctuaire reste protégé jusqu'au redémarrage (menu « Le Cœur sommeille », dépôt refusé,
    aucune bûche prise, bloc cassé ou posé et œil dans le Sceau refusés, affichages et Gardiens toujours là), que
    `leqg diag progression` dit en une ligne ce qui est abandonné (ni ancienne offrande, ni compteurs, ni récompenses
    promises, ni commande refusée), que `leqg requete info` ne liste plus l'ancienne offrande et que le Hall annonce la
    nouvelle aventure au lieu d'inviter à offrir ; `apres` : offrande 1/8, compteurs à zéro, plus de récompense mise de
    côté, Hall de la nouvelle partie. Seuls les affichages et les Gardiens de LEQG sont comptés (étiquette `leqg:role`),
    pas l'hologramme d'une tombe GravesX.
  - `progression-recit-reset.js chapitre|rite|victoire|arrivee` (`PORT`, `RCON` ; une phase par démarrage,
    redémarrer le serveur entre deux) : une remise à zéro pendant une mise en scène. Après « La partie vient d'être
    remise à zéro par l'admin », plus rien de l'ancienne partie n'est raconté : ni récit, ni offrande, ni Rite, ni
    victoire, ni réaction des Gardiens, ni accueil d'un nouveau venu.
    Phase `victoire` : la réponse de `leqg victoire` donne les héros gravés, et le Hall les garde jusqu'au redémarrage
    en annonçant la nouvelle aventure.
  - `progression-arrivee.js [redemarrage]` (monde neuf : récit de l'Éveil au tout premier passage, après la
    transparence et l'accueil, une ligne toutes les 3 s, rien au retour ; un nouveau venu au chapitre III reçoit une
    seule fois sa part des Rites I et II, à ses pieds si son inventaire est plein, et la part des 4 Rites après la
    victoire ; phase `redemarrage` après un redémarrage : rien de plus ; `SERVER_LOG=<dossier>/server.log` vérifie
    aussi le journal).
  - `progression-reapparition.js [rapide|aussitot|reparti|lent|tout|arret-avant|arret-apres]`
    (`SERVER_LOG=<dossier>/server.log` facultatif ; un Rite par scénario, monde neuf ; `tout` = rapide, aussitot,
    reparti, lent, environ 8 min) : un joueur tué quitte depuis l'écran de mort, un Rite est accompli pendant son
    absence, il revient sur l'écran de mort. Sa part n'arrive qu'à sa réapparition (`rapide` : au bout de 10 s ;
    `lent` : 3 min 30, au-delà des nouveaux essais), environ 1 s après, une seule fois, avec « Pendant ton absence… »,
    ou à l'heure prévue de la remise s'il réapparaît avant (`aussitot`, après la transparence et l'accueil) ; rien n'est
    perdu s'il repart encore (`reparti`) ou si le serveur s'arrête (`arret-avant` envoie `stop` pendant qu'il attend ;
    redémarrer, puis `arret-apres`) ; rien de plus ensuite (10 s après, nouvelle mort, reconnexion). Même règle en test
    unitaire : `RespawnDeliveryTest`.
  - `progression-mainsecondaire.js` : main secondaire comptée et prise après l'inventaire par « Déposer » et par une
    livraison à Elya ; talkie, objet renommé, bouclier usé, pomme dorée sur une ligne « au choix » et armure jamais
    pris ; un bouclier neuf tenu en main secondaire (ligne de boucliers) est laissé par « Déposer » (son bouton dit qu'il ne
    prend dans la main secondaire que ce qui s'empile), qui le dit (« Ce que tu tiens en main secondaire… »), puis
    pris par un clic sur sa ligne.
  - `progression-premieres.js` : aucun objet `selon-biome` dans les offrandes 1/8 et 2/8 du chapitre I, relances
    admin et joueur comprises ; ils reviennent à 3/8.
  - `progression-sommeil.js` : 3 bots ; à 33 %, 1 dormeur fait lever le jour ; témoin à 34 % : non.
- **Brume** (tous avec `PORT`, `RCON`)
  - `brume-test.js <groupe…|all>` : frontière, perles, portails, carte, `/lueur`… Groupes `move`, `pearl`, `blocks`,
    `world`, `push`, `teleport`, `join`, `lueur`, `map`, `vehicles`, `elytra`, `chorus`, `toggle`, `fx`, `nether1`
    (tous lancés par `all`, le défaut), plus `victory` et `nether4` à demander. Il prépare tout seul son îlot de test
    (3 × 3 chunks en 5, -7) et le chapitre voulu, puis remet tout en place : aucun prérequis.
  - `brume-portails.js [e] [a] [c] [b] [f] [d]` (sans argument : tous ; `SERVER_LOG=<dossier>/server.log` pour le
    scénario b) : Nether fermé avant le chapitre 4, aller-retour au Nether par son propre portail, portails reliés,
    portail dévié.
  - `brume-montures.js [cheval] [pousse] [tp] [wagonnet] [monter] [elytres]` : cheval piloté, cheval lancé, wagonnet,
    élytres contre la Brume.
  - `brume-remise-a-zero.js avant|apres` (`SERVER_LOG=<dossier>/server.log`, `STATE=<fichier>` ; redémarrer entre
    les deux) : remise à zéro au chapitre 4 → bordure du Nether inchangée, Nether scellé (le portail allumé ne mène
    nulle part, le briquet ne crée pas de portail), « suspendue (remise à zéro en attente) » dans `leqg brume info`,
    `leqg diag brume`, la console, `/lueur` et `/brume`, la ligne « Partie remise à zéro : chunks libérés, frontière
    et Lueurs ci-dessous sont déjà ceux de la nouvelle partie… » en tête de `leqg brume info`, sous-commandes `leqg brume` qui changeraient la partie
    refusées ; après le redémarrage, Nether scellé au chapitre 1, puis `leqg chapitre 4 silencieux` le rouvre, sans
    annonce. `apres` vérifie aussi que la nouvelle partie reprend l'ancienne bordure (`leqg brume nether` et la
    console le disent), que `leqg brume off` la retire avant le chapitre 4 et que le chapitre 4 la recalcule. Le test
    passe en difficulté paisible (remise à normal à la fin) : la nuit, les flèches des squelettes poussaient le bot
    hors du portail.
  - `brume-equilibre-integre.js [carte] [feu] [arbre] [admin] [barres]` (sans argument : tous) : plugin intégré :
    aucun objet volé dans la carte, feu et arbres à travers la frontière, commandes d'admin en jeu et
    téléportations d'un non-admin, barres d'action Brume + `/ecoute` ; prérequis dans l'en-tête (îlot de
    `brume-test.js` libéré et chargé).
  - `brume-equilibre-perf.js [N=6] [secondes=60]` : charge : N bots au repos puis le long de la frontière ; mesure
    la durée des ticks et `leqg diag serveur` dans les deux phases.
  - `brume-equilibre-ressources.js <cx> <cz> [rayon=1]` : inventaire des ressources de la zone libre (bûches, eau,
    sable, argile, minerais visibles, animaux…) par chunk, vu par un bot spectateur.
  - `brume-debug.js [cart|chorus|particles|portal|flint|fall|elytra]` : diagnostic ponctuel sur l'îlot d'essai, qui
    affiche tout ce qui se passe (sans verdict).
- **Monde**
  - `monde-test.js <port> <rcon> <scénario> [pseudo]` (`SERVER_DIR=<dossier>` pour `reload`) : PNJ, quêtes,
    coffres, marchand, Nuit de Brume. Scénarios `pnj`, `chasser`, `livrer`, `coffre`, `coffresquete`, `marchand`,
    `bavardage`, `nuit`, `miner`, `pecher`, `explorer`, `doublon`, `reload`, `dechargement`, `sanctuaire`, `victoire`
    (irréversible : en dernier). Sur le plugin complet : monde neuf, plugin de test
    (`monde-testplugin/build.sh <serveur>/plugins`), `mtest sanctuaire 88 70 -104`, `mtest liberer <cx> <cz>` pour cx
    de 4 à 6 et cz de -8 à -6, puis les commandes de plateforme de l'en-tête du script ; les 16 scénarios passent.
  - `monde-narration.js <port> <rcon> <sortie> [2 3 4 5 victoire annuler rite !commande…]` : chat horodaté des grands
    moments, avec couleurs `{#rrggbb,b}`.
  - `monde-gardiens.js <port> <rcon> <x> <y> <z> <sortie>` : Elya, Sila, boutique d'Orvin, `/quetes`. Ici, comme
    pour `monde-objet-pnj.js` et `monde-apres-victoire.js`, x y z = centre du sol du Sanctuaire (`leqg info`).
  - `monde-sommeil.js <port> <rcon> <x> <y> <z> <crepuscule|leve-tot|orage|nuit|sans-lit|combat> [pseudo]`
    (x y z = case « pied » du lit, que le script pose ; `SERVER_LOG=<dossier>/server.log` recopie les lignes de
    débogage) : lit pris dès le crépuscule ou de jour sous l'orage → l'aube vient quand même (visite d'Orvin) ; une
    seule aube à minuit ; Nuit de Brume tirée au coucher (lit refusé si elle commence, pas de second tirage à la
    tombée de la nuit) ; `combat` (avec `probabilite: 1.0`) : compteur, objectif et récompense à l'aube.
  - `monde-objet-pnj.js <port> <rcon> <x> <y> <z> [pseudo]` : clic droit sur un Gardien avec un œil de l'Ender, un
    talkie allumé, des perles, du pain, accroupi pour une livraison, ou sur Orvin : seul le Gardien réagit ; titres du
    Coffre de Brume et de la boutique lisibles.
  - `monde-piston.js <port> <rcon> <x> <y> <z> [pseudo]` (x y z = case de départ du minerai, hors du Sanctuaire, en
    zone libre, au bord sud d'un chunk ; chapitre 2 ou plus) : un minerai posé, poussé ou tiré par un piston, même
    dans le chunk voisin, ne compte pas pour une quête « miner ».
  - `monde-apres-victoire.js <port> <rcon> <x> <y> <z> [pseudo]` (`SERVER_LOG` facultatif ; irréversible : à lancer
    en dernier, sur un monde à part) : après la victoire, plus de Nuit de Brume, quêtes d'avant remplacées
    (`leqg quete liste` les marque « avant la victoire seulement », sans ✔), Gardiens et Orvin sans Brume présente.
  - `monde-remise-a-zero.js avant|apres` (`PORT`, `RCON`, `STATE=<fichier>`, `SERVER_DIR=<dossier>` conseillé ; monde
    neuf, redémarrer entre les deux) : `avant` passe au chapitre II, pose deux Coffres de Brume (A et B), donne une
    chasse à Sila, une livraison à Bram et une quête de coffres à Elya, les fait avancer, puis le bot tape `/lueur` et,
    d'une seule connexion RCON, `leqg brume liberer <cx> <cz>` suivi de « leqg reset confirmer » : après l'annonce de la
    remise à zéro, ni « La Brume recule… » ni Coffre de Brume posé ou annoncé, et le contour de `/lueur` s'éteint. Le
    coffre A s'ouvre comme un coffre ordinaire (butin là, ni annonce, ni page, ni quête) et le devient aussitôt (plus
    d'étincelles, une trémie le vide, il se casse) ; B, jamais ouvert, garde ses étincelles et refuse encore de se
    casser (« Ce coffre garde encore son secret… »). Un zombie abattu et une livraison accroupi ne comptent plus (rien
    n'est pris), Bram, `/quetes` et le bouton [Quête] de Sila répondent « …les quêtes reprendront après le redémarrage
    du serveur. » sans barre d'avancement, les sous-commandes du monde qui changeraient la partie sont refusées (aussi
    `/leqg coffre ici` en jeu), les consultations répondent et rappellent la remise à zéro, et `leqg pnj liste` ne dit
    jamais « Sanctuaire non construit » (le bot parti : « à l'ancien Sanctuaire jusqu'au redémarrage »). Avec
    `SERVER_DIR`, coffres.yml (un coffre à chaque libération) et evenements.yml (une Nuit de Brume chaque soir dès le
    chapitre 1) sont réglés juste avant la remise à zéro puis remis tels quels : ni coffre ni Nuit de Brume pendant la
    remise à zéro. `apres` : `leqg diag` sans problème (un avertissement de TPS du banc toléré), quêtes, coffres et
    pages repartis de zéro, `/quetes` et les consultations sans remise à zéro, le coffre B se casse comme un coffre
    ordinaire, Sanctuaire au même endroit, sans doublon.
  - `monde-coffre-ouverture.js` (`PORT`, `RCON`, `BOT`, `SERVER_DIR=<dossier>` facultatif ; hors remise à zéro, avant la
    victoire) : première ouverture de deux Coffres de Brume pour la quête « elya-souvenirs-enfouis » : étincelles tant
    qu'ils sont fermés, annonce, barre d'action et quête qui avancent, `leqg coffre liste`, puis plus d'étincelles et le
    coffre se casse ; au deuxième, « Quête accomplie ! » puis « Elya propose une nouvelle quête ». Avec `SERVER_DIR`
    (coffres.yml réglé puis remis), pages d'Aldric n°1 et n°2 et « Une Lueur s'échappe du coffre » à chaque fois.
  - `monde-repl.js <port> <dossier-de-travail> [pseudo]` : bot pilotable (instruction lue dans
    `<dossier>/<pseudo>.cmd`, tout ce qu'il reçoit écrit dans `<dossier>/<pseudo>.log`), sans verdict.
- **Chat et vocal**
  - `chat-test.js <port> <rcon> <dossier-serveur> [redemarrage]` : proximité, global (`!` et `/g`), « personne ne
    t'entend », écoute, filtre, mute (et sa fin), `/msg` et `/teammsg` copiés, transparence, rayon changé par
    `/leqg reload` ; `redemarrage` : le mute survit au redémarrage (voir l'en-tête).
  - `social-signe.js <port> <rcon> <dossier-serveur>` (serveur avec Simple Voice Chat ; chat signé, vérifié sur les
    paquets bruts reçus par les bots : un message censuré ou un « !message » n'arrive jamais en player_chat avec le
    texte d'origine mais en message du serveur, seule l'alerte du filtre cite l'original, la console note la ligne
    censurée ; un message ordinaire reste signé ; `/ecoute` ne promet le vocal qu'à un admin qui l'entend : sans le
    mod, mod non connecté, mod connecté, `ecoute.active: false`).
  - `social-e2e.js <port> <rcon> <dossier-de-travail> <classpath-OpusTool>` : chat et vrai vocal intégrés
    (`/ecoute`, `/mute`, radio) ; prérequis `tone.opus`.
  - `social-filter.js <port> <rcon>` : filtre sur panneau, livre, enclume.
  - `social-join.js <port> <rcon> [sans-svc]` : transparence, détection du mod vocal, messages d'arrivée, barres
    d'action `/ecoute` et talkie-walkie.
  - `social-novc.js <port> <rcon>` (serveur lancé avec `--sans-voicechat`) : chat, `/ecoute` et `/mute` sans le
    vocal, fin automatique d'un mute.
  - `social-radio.js <port> <rcon> <dossier-serveur>` : talkie-walkie refusé au Cœur, tombe GravesX, boîte de
    Shulker, coffre de l'Ender. Le talkie prend le matériau d'un objet simple de l'offrande en cours, ou, si elle n'a
    que des groupes (souvent la 1re offrande d'un monde neuf), d'un objet ordinaire d'un groupe (`#logs` → OAK_LOG…).
  - `social-probe.js <port> <rcon> [secondes=6]` : ce que reçoit un admin en `/ecoute` pendant quelques secondes.
  - `voice-radio.js <port> <rcon> [avec-svc|sans-svc]` : talkie-walkie (`avec-svc` vérifie aussi le rappel du mod
    manquant ; `sans-svc` : radio muette mais utilisable).
  - `voice-e2e.js <port> <rcon> <dossier-de-travail> <classpath-OpusTool>` + `svc-client.js` : vrai vocal (voir
    l'astuce 5).
  - `voice-persist.js <port>` : après un redémarrage, le talkie-walkie garde son état (`/radio info`).
- **Robustesse, parcours, déploiement**
  - `robustesse-jeu.js <port> <rcon> jouer | charge <minutes> | rester <s> [deposer]` : `jouer` : 3 bots modifient
    tout l'état ; `charge` : 6 bots près de la frontière et du Sanctuaire ; `rester` : un bot garde le Sanctuaire
    chargé.
  - `parcours-bot.js` (`PORT`, `CTRL`, `RCON`) + `parcours-ctl.js <port-ctrl> "<extrait>"` (ou `-f <fichier.js>`) :
    des bots restent connectés et exécutent les extraits JavaScript envoyés, pas à pas ; extraits prêts :
    `parcours-protection.js` (casser et poser dans et hors du Sanctuaire) et `parcours-yeux.js` (yeux de l'Ender dans
    les cadres du Sceau).
  - `ops-docker-test.js <port> <rcon> <mdp> [pseudo] [--sans-liste-blanche]` (ce qu'apporte le pack serveur : refus
    par la liste blanche puis `whitelist add`, Simple Voice Chat en français, mort → tombe GravesX : messages du
    chat, menu `/graves`, boussole, hologramme lu par le bot et par RCON, récupération accroupi + clic droit, objets
    et expérience rendus ; aucun « (e) », « (s) », « ✘ » ni « 12.5x » ; `--sans-liste-blanche` sur le banc lancé avec
    `--prod`). Le bot meurt sur un sol libre à plus de 18 blocs du spawn, loin de toute tombe, tué par un squelette, et
    réapparaît un instant après, comme un vrai joueur : sa boussole est cherchée dès la réapparition (GravesX la retire
    dès qu'on change de bloc à moins de 15 blocs de la tombe). Ni cause de mort ni « Skeleton » sur la tombe, avis de
    décès signé « Valbrume », sans « Objets : 0 » ni « Expérience : 0 ».
  - `deploiement-docker-test.js <port> <rcon> <mdp> <x> <y> <z> [charge-bots] [charge-secondes]` (dans le conteneur
    Docker : inconnu refusé, op non inscrit accepté, joueur inscrit non op qui ouvre le Cœur près du spawn ; x y z =
    bloc du Cœur = centre du Sanctuaire + (0, 2, -6) ; la charge facultative mesure la mémoire). Les deux s'arrêtent
    avec « mot de passe RCON refusé » si le mot de passe est faux.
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
    où GravesX pose les tombes avec les réglages du pack. Deux morts sur le même bloc (spawn du Sanctuaire, puis en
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
    pour vérifier le Sanctuaire à l'œil.
- **Bibliothèques** (pas des scénarios) : `brume-lib.js` (bots et RCON, variables `PORT`, `RCON`, `BOT`),
  `social-lib.js`, `rcon-client.js` (une réponse de plus de 4096 octets n'est lue qu'en partie), `progression-lib.js`
  (texte d'un affichage du Sanctuaire, Hall ou Cœur, lu par RCON morceau par morceau : `data get` tronque les longues
  réponses), `svc-client.js` (faux client Simple Voice Chat).

Variable obligatoire : `LEQG_TEST_CACHE` = dossier contenant `paper.jar` (Paper 26.3 build 263),
`libraries/` et `mojang-cache/` (copiés d'un premier démarrage, accélère les suivants), `plugins/`
(voicechat-bukkit-2.6.27.jar, GravesX-2026.4.9.3.jar) et `testplugins/` (ViaVersion + ViaBackwards, pour les bots).

**Tester ce qui tournera vraiment** : lancer avec `--prod`, qui copie les réglages des plugins du server pack et prend
les distances de production. (À la main : `cp -r server/pack/plugins/* <dossier>/plugins/` **après** un `--fresh`,
jamais avant, puisque `--fresh` efface le dossier.) Les valeurs de `server.properties` de production sont les variables
itzg de `server/leqg.env` ; le banc garde les autres valeurs par défaut de Minecraft, par exemple
`broadcast-rcon-to-ops=true` (un op y voit les lignes « [Rcon: …] » des commandes RCON, pas en production).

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
   `<dossier-serveur>/plugins/` : il ajoute `/testspy` et `/testmute`, pour le banc uniquement), puis les trames de
   test : `java -cp <voicechat-bukkit-2.6.27.jar>:<dossier>/opus OpusTool gen <dossier-de-travail>/tone.opus 100`
   (le fichier que lisent `voice-e2e.js`, `social-e2e.js` et `noyau-barres.js`). `voice-e2e.js` rend son admin op :
   le module chat coupe l'écoute de qui n'a pas la permission `leqg.ecoute`. Sa vérification « un paquet vide de fin
   de flux » donne la plus longue pause d'envoi du bot : au-delà de 350 ms (`fin-transmission-ms`), la transmission
   est coupée en deux par le serveur, comme prévu ; machine trop chargée, relancer.
6. **Montures et élytres** : un cheval se pilote en envoyant soi-même des paquets `vehicle_move` ; `bot.elytraFly()`
   avec des fusées donne un vrai vol plané (réessayer s'il ne démarre pas). Voir `brume-montures.js`.
7. **Bruit « explosion »** : ViaBackwards transforme la poussée de vitesse (repoussée de la Brume) en paquet
   « explosion » que mineflayer n'arrive pas à lire (`Chunk size is 76 but only 46 was read`). Simple bruit dans le
   journal du bot, sans conséquence.
8. **Configs de production** : lancer avec `--prod` (voir plus haut).
9. **Carte de la Brume** : libérer une case demande deux clics (le second confirme).
10. **Compter par RCON** : `execute if entity …` répond `Test passed. Count: N` (utile pour vérifier qu'aucun PNJ ou
    affichage n'est en double).
11. **Heure du jour en 26.3** : `time query daytime` n'existe plus ; `time query day` répond « Timeline minecraft:day
    is at N tick(s) ».
12. **Cheval sauvage** (`brume-montures.js pousse`) : un cheval non apprivoisé désarçonne le bot au hasard ; le
    contrôle « ramené avec sa monture » échoue alors environ une fois sur trois (aussi avec l'ancien plugin). Le
    contrôle « le joueur est en zone libre » doit, lui, toujours passer.
13. **Mort et réapparition** : créer le bot avec `respawn: false`, puis appeler `bot.respawn()` une ou deux secondes
    après sa mort, comme un vrai joueur. La réapparition immédiate de mineflayer arrive parfois avant la pose de la
    tombe GravesX, et il n'y a alors pas de boussole.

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
  avertissement (`ConfigFilesTest`).
- **Plantage** : `sauvegarde-auto-secondes: 10` dans `plugins/LEQG/config.yml`, puis `robustesse-crash.sh … 5`.
  data.yml est écrit en fichier temporaire, forcé sur le disque, puis renommé ; la version précédente est copiée en
  `data.yml.bak`. Perte maximale = l'intervalle de sauvegarde automatique.
- **Fichier d'état abîmé** : remplacer une ligne de `data.yml` par du YAML invalide (ou le vider) → au démarrage,
  restauration depuis `data.yml.bak` (ERREUR dans la console + avertissement dans `leqg diag partie`), le fichier abîmé
  est gardé en `data.yml.illisible-<date>`. Si les deux sont illisibles : **mode sécurité** (modules arrêtés, rien
  n'est écrit, joueurs non-op refusés avec un message de maintenance).
  `leqg info` montre alors le Sanctuaire « inconnu (mode sécurité : data.yml n'a pas été lu) », et les sous-commandes
  `/leqg` des modules arrêtés répondent « Mode sécurité : cette partie de LEQG est arrêtée » au lieu de « Sous-commande
  inconnue » ; `leqg aide` les liste à part (`SousCommandesDesModulesTest`). `leqg lueurs` et `leqg cout` précisent
  « mode sécurité : valeur par défaut, data.yml n'a pas été lu — voir leqg diag partie » (« valeurs par défaut »
  pour `leqg cout`), et la console dit « LEQG prêt, en MODE SÉCURITÉ… » au démarrage (`CommandesNoyauTest` ; au
  banc : abîmer data.yml et data.yml.bak, redémarrer, puis remettre les deux fichiers).
- **Remise à zéro** : `leqg reset confirmer` → Brume suspendue, progression figée (Lueurs, chapitre, chunks,
  contributions…) et commandes de progression refusées jusqu'au redémarrage, ainsi que
  `leqg lueurs donner|retirer|definir` et `leqg cout <x>` ; au redémarrage, nouvelle partie et Sanctuaire reconstruit
  à sa place (Sceau fermé, Cœur neuf, pas de PNJ ni d'affichage en double).
  `progression-reset.js avant|apres` le vérifie ; `RemiseEtVictoireTest` vérifie ce que disent alors
  `leqg diag progression`, `leqg requete info` et le Hall. Jusqu'au redémarrage, l'ancien Sanctuaire reste protégé et
  plus rien de l'ancienne partie n'est raconté : `progression-reset.js avant` et `progression-recit-reset.js` le
  vérifient. Le Nether reste scellé et sa bordure ne bouge pas jusqu'au redémarrage, puis la nouvelle partie la
  reprend : `brume-remise-a-zero.js avant|apres` le vérifie. Les quêtes, les Coffres de Brume et les commandes admin du
  monde (`leqg quete … passer`, `leqg evenement nuit`…) sont figés eux aussi, et ce qui était prévu juste avant (annonce
  d'un chunk libéré, Coffre de Brume à poser, quête suivante, conversation d'un Gardien, tirage d'une Nuit de Brume) ne
  vient plus (`MondeCommandsTest`, `RemiseAZeroTest`, `UnlockEffectsTest`, `monde-remise-a-zero.js avant|apres` en jeu).
  Pendant l'attente, le tableau latéral, la liste des joueurs, la première page du journal, `/classement` et le menu
  du Cœur ne montrent ni chapitre, ni Lueurs, ni chunks (`RemiseEtVictoireTest` ; le menu du Cœur, en jeu), et
  `leqg info`, `leqg brume info`, `leqg lueurs` et `leqg diag partie` disent que leurs chiffres sont déjà ceux de la
  nouvelle partie (`CommandesNoyauTest`, `BrumeTextsTest` ; `brume-remise-a-zero.js avant` pour `leqg brume info`).
  Le tableau latéral ne se vérifie qu'avec un vrai client (mineflayer le reçoit vide) ; l'en-tête et le pied de la
  liste des joueurs se lisent aussi avec un bot (`bot.tablist`).
- **Sauvegarde et restauration (scripts du pack)** : `python3 -m unittest discover -s scripts/tests -v` lance les
  vrais `server/pack/leqg-sauvegarde.sh` et `leqg-restauration.sh` sur un faux `/data` (variable `LEQG_DATA`,
  réservée aux tests), avec un faux `rcon-cli` et un faux « java » qui réécrit `data.yml` toutes les 20 ms
  (`pgrep` / `pkill` remplacés : ils ne visent que lui). Vérifié : code 1 de tar accepté, vraie erreur et coupure
  (SIGHUP) sans `.tmp` restant ni `save-off` oublié, vieux `.tmp` supprimé, deux sauvegardes en même temps, serveur
  qui démarre, restauration qui gagne la course contre la sauvegarde automatique (gel du serveur), échec avant ou
  pendant l'échange, connexion coupée pendant l'échange. Dans le vrai conteneur : sauvegarde lancée ~25 s avant la
  sauvegarde automatique de Paper (toutes les 5 min après « Done », visible à la date de `world/level.dat`) avec un
  fichier factice de 1 Go dans `world/` ; restauration lancée ~2 s avant la sauvegarde automatique de LEQG (date de
  `plugins/LEQG/data.yml`), en suivant l'état de java (`grep State /proc/$(pgrep -x java)/status` :
  `T (stopped)` = gelé).
  Les annonces aux joueurs passent par `tellraw @a` (texte gris, sans « [Rcon] ») : les tests vérifient chaque composant
  (JSON valide, gris, jamais `say`) et que `suivi-des-modeles.txt`, `anciens/` et `modeles/` sont sauvegardés et
  restaurés avec la partie. Vérifié aussi sur un banc : le vrai script avec le vrai `rcon-cli` de l'image, et un bot qui
  lit les annonces ; un op ne voit pas les commandes du script grâce à `BROADCAST_RCON_TO_OPS=FALSE`
  (`outils-annonces-ops.js`). `scripts/tests/test_pack_serveur.py` : ligne « Pack construit le … » de
  `leqg-pack.txt` (commit, modifications non commitées, hors dépôt git, lien `node_modules` d'un worktree ignoré),
  `scripts/compare-packs.py` (chaque zip comparé à son `leqg-pack.txt` : fichier en plus ou absent, contenu sans la
  bonne empreinte, entrée en double, zip abîmé → code 2 ; puis noms et droits des entrées : un script qui perd son
  droit d'exécution → code 1), la vérification de chaque pack par `build-pack.sh` (`compare-packs.py --check` ; un
  pack refusé ne remplace jamais le fichier de sortie, `dist/leqg-server-pack.zip` par défaut), l'étape
  « Enregistrer dist/ » de « Publier les packs » (un pack publié abîmé est remplacé) et l'avertissement de la CI,
  dans des dépôts git jetables. La même ligne, lue par `leqg diag` et `leqg info` : `PackInfoTest`.
- **Configs** : `robustesse-config.py … syntaxe|types|supprimer`, puis redémarrage ou `leqg reload`, puis
  `leqg diag config` (état de chaque fichier, ligne de l'erreur) et la console (avertissements par clé).
  Mises à jour des fichiers par un nouveau plugin : `ConfigUpdatesTest`, et `noyau-mises-a-jour.js` en jeu.
  Une clé de liste de chapitres.yml (récit, journal, biomes…) écrite comme un texte donne « … : une liste est
  attendue (lignes commençant par « - ») : ce texte est gardé comme une seule ligne. » ; un nombre, un texte vide ou
  une section : « … : valeur ignorée. » (`ChaptersConfigTest`).
- **Plugins tiers absents** : `--sans-voicechat`, `--sans-gravesx` → `leqg diag` explique ce qui manque.
- **Charge** : `LEQG_TEST_XMX=4G start-test-server.sh … --prod`, `node robustesse-jeu.js <port> <rcon> charge 10`,
  et un profil JFR : `jcmd <pid-jvm> JFR.start duration=480s settings=profile filename=charge.jfr`, puis
  `jfr print --events jdk.ExecutionSample charge.jfr` (ou `jfr summary`), ou
  `python3 tools/dev/robustesse-jfr.py charge.jfr` pour la part de LEQG par point d'entrée. La machine de test est
  partagée : les TPS mesurés ici sont pessimistes.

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
- Piloter : `xdotool key t`, `xdotool type "/coeur"`, `xdotool key Return`, `xdotool mousedown 3` / `mouseup 3`
  (clic droit), `xdotool mousemove X Y click 1` (dans un menu). Placer la caméra par RCON :
  `tp LEQGTest x y z yaw pitch`. Attention à la portée : 4,5 blocs pour un clic sur un bloc.
- Capturer : `DISPLAY=:78 import -window root capture.png`. Le journal du client est dans
  `mc/logs/latest.log` (lignes `[CHAT]`, connexion du vocal).
- Vérifié ainsi : connexion, vocal connecté (« successfully connected to voice chat » côté serveur), messages de
  transparence, Sanctuaire et PNJ, menu du Cœur et dépôt, carte de la Brume, talkie-walkie, tombe en français, mort et
  réapparition, poussée de la Brume, livre du journal, guide de configuration du vocal, tableau latéral et liste des
  joueurs pendant une remise à zéro (sans chiffres de la nouvelle partie) puis après le redémarrage, `/leqg aide`
  (pas de double espace avant « — »), infobulle du bouton « Déposer » du menu du Cœur, `/leqg brume info` pendant une
  remise à zéro, au revoir à l'arrêt avec une ligne `message-arret:` vide.

## Ce qu'on ne peut pas tester ici

- Une vraie coupure de courant (le `kill -9` ne simule qu'un plantage du processus ; l'écriture forcée sur le disque
  couvre le reste).
- Le son réel et le micro (pas de carte son : le client dit « Microphone non disponible »).
- Les écrans du tableau de bord Jelastic et le vrai réseau d'Infomaniak.
