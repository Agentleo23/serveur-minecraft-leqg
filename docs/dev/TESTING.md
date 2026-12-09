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
| `gresillement-wav.py <voix.wav> [phrases=1]` | Le grésillement de la radio (2.1.0 et 2.2.0) dans le son écrit par le vrai client (WAV d'OpenAL Soft, voir « Avec un vrai client ») : pour chaque phrase reçue par le talkie-walkie, durée, niveau et décroissance du « kshh » juste avant et du « kshhhh » juste après (numpy). Écrit pour le grésillement : avec les sons de la 2.2.1 (déclics de 60 et 285 ms, 15 dB sous la voix), ses seuils de durée et de niveau sont à adapter avant de s'en servir. |
| `recettes-conflits.py [--voix <voix.yml>] <source>...` | Vérifie qu'**aucune autre recette de l'établi** ne se fabrique avec la grille du talkie-walkie (celle de `voix.yml`, par défaut celle du plugin) : recettes et tags d'objets lus dans le jar du serveur et dans les datapacks (voir « Recettes » plus bas). Code 0 : aucun conflit ; 1 : conflit ou recette à vérifier à la main ; 2 : rien lu. Il faut PyYAML. |
| `minijeux-nbt.py dump --port <rcon> --dir <dossier-serveur> <joueur> <sortie.json>` | Copie NBT **complète** d'un joueur : enregistre les joueurs (`save-all flush`) puis lit son fichier `world/players/data/<uuid>.dat` (NBT binaire). « `data get entity` » ne convient pas : sa réponse est abrégée (`[{...`) dès qu'elle est longue. `diff <a.json> <b.json> --ignore-defaut [--marge 400]` compare **toutes** les clés (une nouvelle clé de Minecraft 26.x apparaît comme une différence), listes d'objets indexées par case ou par id (l'ordre des attributs ne compte pas), sauf les clés volatiles (mouvement, temps internes, `previousPlayerGameType`, le marqueur « rendu ») ; durées des effets et compteurs du Warden comparés avec une marge en ticks ; le livre de recettes comparé comme un ensemble (Minecraft l'écrit dans un ordre qui change à chaque démarrage du serveur) ; un attribut présent d'un seul côté à sa valeur d'origine et sans modificateur n'est pas une différence (un attribut jamais lu n'est pas écrit dans le `.dat`, et il y apparaît dès qu'un plugin le lit par l'API : relevé `mjtest etat`, photo du coffre). Code 0 : identiques. Testé par `scripts/tests/test_minijeux_nbt.py`. |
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
    « Bon retour au QG » et toujours masqué, `/hud` le réaffiche ; `players_sleeping_percentage` = 100 dans les trois
    dimensions ; `leqg diag survie` sans avertissement.
  - `survie-sommeil.js` (`PORT`, `RCON`) : 3 bots sur une dalle au-dessus du point d'apparition ; à 100 %, 1 dormeur
    sur 3 ne fait pas lever le jour ; témoin à 33 % : si ; `leqg diag survie` signale la valeur changée et `leqg reload`
    remet 100.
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
    `leqg reset` inconnue, `leqg info` (édition Survie 2.1.0, sans chapitre ni Lueurs), `leqg diag xyz` et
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
    1.0.0 de `dist/leqg-server-pack.zip` au commit 7af751c) vers la 2.0.x : config.yml et chat.yml jamais modifiés
    mis à jour (copies dans `anciens/`), survie.yml créé et suivi, voix.yml modifié intact avec ⚠ « version plus
    récente » et son modèle, fichiers de La Brume gardés tels quels avec une ligne ℹ, data.yml copié dès le démarrage
    dans `data.yml.la-brume-<date>` puis réécrit au format 2 (joueurs et mute repris), « Bon retour au QG » ; rien de
    plus au redémarrage suivant ; adoption par suppression + `leqg reload` ; avec un plugin plus récent, fichier suivi
    mis à jour et ⚠ pour le fichier modifié.
  - `admin-menu.js menu|redemarrage` (`PORT`, `RCON`, `SERVER_DIR=<dossier>` ; banc `--prod` avec Chunky dans
    `plugins/` du cache, pour son bouton) : `menu` (80 vérifications) : AdminBot (op) sur une dalle de verre en
    hauteur avec Ami1 et Ami2 ; `/admin` et `/leqg menu` refusés à un non-op, `leqg menu` dans la console explique
    qu'il s'ouvre en jeu ; chaque partie du menu (principal, Joueurs, menu d'un joueur, inventaire et coffre de
    l'Ender en lecture seule, Serveur, Monde, Liste blanche, confirmations) et chaque action vérifiée par RCON (mode de
    jeu, vie et faim, effets, téléportations, mute et démute par `/mute`, expulsion, bannissement puis `pardon`, écoute
    par `/ecoute`, compte à rebours de 5 minutes puis annulation, sauvegarde, `leqg reload`, `leqg diag`, jour et nuit
    par `time query day`, pluie et beau temps par le niveau de pluie reçu — les paquets « start/stop_raining » arrivent
    inversés chez mineflayer à travers ViaBackwards —, difficulté, Chunky en cours puis en pause, liste blanche :
    inscrire, activer, retirer, désactiver, `white-list=true` dans server.properties) ; aucun objet ne sort (clic,
    clic maj, touche 1) ; les lignes « [LEQG] Admin AdminBot : … » de la console. `redemarrage` (20 vérifications,
    **arrête le serveur**) : difficulté Facile par le menu juste avant (gardée au redémarrage suivant : `difficulty`),
    `leqg redemarrer 40s Test du banc` (annonce avec la raison, barre « Redémarrage du serveur dans 0:39 », état par RCON),
    remplacé par 15 s (« Changement : … », la console dit ce qu'il restait), un joueur qui arrive voit le temps restant,
    annonces 10, 5, 4, 3, 2, 1 secondes mais pas 30, titres 10 … 1 et sous-titre « Redémarrage du serveur » (2.4.1 : `fin:
    redemarrage` par défaut), départ de tous avec « Le serveur redémarre, reviens dans une minute », console « Monde
    sauvegardé. » et « Minestrator le relance tout seul », arrêt propre.
  - `maintenance-choix.js <port> <rcon> <dossier> <jar> [C1 … C8 | tout]` (`LEQG_TEST_CACHE`, serveur `--prod`
    déjà démarré ; le banc le relance lui-même quand LEQG l'arrête, comme Minestrator) : **choix de la maintenance
    et de la fin du compte à rebours** (2.4.1, voir la section plus bas).
  - `maj-a-chaud.js <dossier> <avant.jar> <nouveau.jar> sur-place|remplacer` (`PORT`, `RCON`, `LEQG_TEST_CACHE` ;
    le banc démarre et arrête lui-même son serveur, `--prod`) : **mise à jour à chaud** (2.4.1). Le « nouveau » jar se
    fabrique avec `python3 tools/dev/jar-autre-version.py plugin/target/LEQG-2.4.1.jar <nouveau.jar> 2.4.2-test`
    (autre version dans plugin.yml, fichiers dans un autre ordre et autrement compressés : rien n'est plus au même
    endroit). 7 bots : un admin en survie, deux dans une partie de Spleef, quatre dans une partie de Loup-Garou, chacun
    avec des diamants et des émeraudes dans son coffre de l'Ender. Puis LEQG.jar est remplacé serveur allumé :
    `sur-place` l'écrase (même fichier, contenu tronqué puis réécrit en deux fois, `leqg diag` au milieu : « copie en
    cours ? »), `remplacer` le supprime puis en crée un nouveau (`leqg diag` entre les deux : « remets-le »). Ensuite
    `leqg diag` (« Nouvelle version de LEQG posée (2.4.2-test) »), `/hud`, `/radio`, `/couleur`, `/qg`, `/lg`,
    `/admin` → Serveur, `/radio menu`, `leqg info`, `leqg reload`, `leqg diag config`, `radio donner`, l'admin qui se
    reconnecte est prévenu ; `leqg redemarrer 20s mise à jour` : « Redémarrage », départ « Le serveur redémarre… »,
    aucune exception dans le journal depuis le remplacement, « 2 joueurs ramenés des mini-jeux », data.yml sauvé ;
    redémarrage avec le fichier posé : « Enabling LEQG v2.4.2-test », plus de ligne « Nouvelle version », chacun en
    survie avec ses affaires, démarrage sans exception (39 à 40 vérifications selon le mode). `ANCIEN=1` avec le jar de
    la 2.4.0 en « avant » : mêmes gestes, les erreurs sont seulement comptées (pour la doc : `leqg diag`, `leqg info`,
    `leqg reload` et le menu cassés, « Erreur au retour de … » à l'arrêt, mais `leqg redemarrer` marche et chacun
    retrouve sa survie à la connexion suivante). Le dossier `plugins/update/` de Paper 26.3 marche aussi (jar posé
    dans `plugins/update/LEQG.jar` serveur allumé → mis en place au démarrage suivant, dossier vidé) : c'est la façon
    sûre de passer d'une 2.4.0 en marche à la 2.4.1.
  - `maj-sceptique.js <dossier> <A.jar> <B.jar> <C.jar> <2.4.0.jar>` (`PORT`, `RCON`, `LEQG_TEST_CACHE` ; B et C
    fabriqués par `jar-autre-version.py`, par exemple `2.4.1-b` et `2.4.2-test`) : on essaie de casser la mise à jour
    à chaud, et après chaque redémarrage on vérifie la survie des 7 joueurs (diamants, émeraudes du coffre de l'Ender,
    niveaux d'XP, progrès `story/mine_stone`, monde). C1 : BedWars et Loup-Garou en cours, jar écrasé à moitié puis
    `leqg redemarrer 5s` → « repoussé de 15 secondes » (console, admin), fin de la copie → arrêt, « 2 joueurs
    ramenés », version B au redémarrage. C2 : jar abîmé (« ne se lit pas »), 2.4.0 reposée (« PLUS ANCIENNE »), B
    reposé (rien), C dans `plugins/update/` (signalé), `fin: arret` mis par l'admin + `leqg reload` (signalé par
    `leqg diag`, annonces « Arrêt »), Spleef en cours, arrêt. C3 : C mis en place par Paper, config.yml de l'admin
    gardé ; jar supprimé + `leqg redemarrer 3s` → 8 reports puis « Arrêt annulé » (personne expulsé) ; jar remis,
    deux redémarrages de suite (dont un en plein BedWars). Environ 8 minutes.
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
    jamais ingrédient ; `avec-svc` vérifie aussi le rappel du mod manquant ; `sans-svc` : radio muette mais
    utilisable). Recette : un bâton au-dessus d'une planche dans la grille 2 × 2 de l'inventaire (sapin, puis chêne
    dans l'autre colonne) et à l'établi (chêne, puis sapin en bas à gauche) ; rien avec un bâton à côté d'une planche
    ni avec une planche au-dessus d'un bâton ; recettes vanilla intactes (épée et pelle en bois, bâtons, torches —
    aussi dans l'inventaire —, pancartes, crochets) ; la recette en français dans `/radio`, `leqg voix info`,
    `leqg diag voice`, et pour un joueur sans talkie-walkie (« Fabrique-le dans ton inventaire ou à l'établi : un
    bâton au-dessus d'une planche de n'importe quel bois… »).
  - `voice-e2e.js <port> <rcon> <dossier-de-travail> <classpath-OpusTool>` + `svc-client.js` : vrai vocal (voir
    l'astuce 5).
  - `voice-persist.js <port>` : après un redémarrage, le talkie-walkie garde son état (`/radio info`).
  - `voice-sons-radio.js <port> <rcon> <dossier-de-travail> <classpath-OpusTool> <dossier-serveur>` +
    `svc-client.js` : les sons de la radio (2.2.1 ; il remplace `voice-gresillement.js`, le banc du grésillement de
    la 2.1.0), avec 3 faux clients vocaux sur le canal 7 (Emetteur en main, Ecoutant à 200 blocs, Voisin à 3 blocs).
    Il faut dans le dossier de travail `tone.opus` (`OpusTool gen … 100`) et `voix.opus` (`OpusTool voix … 4` : une
    voix artificielle de 4 s, voyelles et consonnes, −20 dBFS dans le micro, la même recette que
    `MesureSonore.voixArtificielle` des tests). Vérifié : sur le canal radio de l'émetteur, le son de début juste
    avant la première trame de voix, le son de fin juste après la dernière, puis le paquet vide de fin de flux, avec
    des numéros de séquence qui se suivent, que la phrase finisse par un bouton relâché ou par 350 ms de silence ;
    décodés (`OpusTool stats`, qui donne aussi la **sonie** : pondération K de l'UIT-R BS.1770, tranche de 100 ms la
    plus forte et sonie intégrée) : « clic » 3 et 15 trames (60 et 300 ms), « bip » 7 et 19 trames, voix reçue
    −16,5 LUFS, sons −30,8 à −32,1 LUFS, soit 14,4 à 15,2 dB plus bas que la voix (attendu : 12 à 18), crête 0,11 au
    plus, 99,8 % de l'énergie dans 300–3 400 Hz ; rien chez le Voisin, rien quand une des deux radios est éteinte ;
    chez l'émetteur, deux clics seulement (`ui.button.click`, hauteur 2 puis 1,6, volume 0,06), plus de bips
    « ding » ; `leqg voix test` (op) : 3 + 15 trames et deux fins de flux chez lui seul, sur un canal à part, et ses
    deux clics ; voix.yml modifié par le banc puis `leqg reload` : style « bip », sons coupés et ancien grésillement
    remis (4 et 10 trames, 16 à 18 dB sous la voix au volume 0.12), tout coupé (la voix seule), puis le fichier
    d'origine remis ; `leqg voix info` et `leqg diag voice` décrivent le réglage. 87 vérifications. Pour comparer,
    le même banc de décodage sur la 2.2.0 (`voice-gresillement.js`, avec l'`OpusTool` qui donne la sonie) : « kshh »
    −25,2 LUFS et « kshhhh » −22,8 LUFS, soit seulement 6 à 9 dB sous cette voix.
  - `radio-ancien-poste.js <port> <rcon> donner|verifier` : un talkie-walkie fait avant la 2.1.0 (`donner`, serveur
    en 2.0.1 : éclat d'écho sans `custom_model_data`) prend son modèle 3D à la connexion en 2.1.0 (`verifier` :
    `leqg:talkie`, même canal, puis `leqg:talkie_allume` et le nom « (allumé) » une fois allumé ; un bot n'a pas le
    pack, donc la lueur reste).
  - `voice-portee.js <port> <rcon> <tone.opus> [voix=25] [chuchotement=4]` + `svc-client.js` : la portée du vocal
    du pack (serveur lancé avec `--prod`). Six faux clients vocaux sur une plate-forme de verre (même hauteur,
    distances exactes) : le Parleur, talkie-walkie allumé en main (canal 7), et cinq auditeurs à C − 1, C + 1, V − 1,
    V + 0,5 et V + 2 blocs de lui (V la voix, C le chuchotement), chacun avec un talkie-walkie allumé sur le canal 7,
    rangé, sauf le plus proche. Vérifié : la portée annoncée à la connexion (V) et dans chaque paquet (V, ou C en
    chuchotant) ;
    la voix reçue jusqu'à V + 1 blocs et plus au-delà (Simple Voice Chat 2.6.27 envoie la voix, chuchotement
    compris, jusqu'à « max_voice_distance + 1 » blocs, et c'est le mod du joueur qui baisse le son jusqu'à zéro à la
    portée écrite dans le paquet) ; la radio seulement pour ceux qui sont au-delà de V (ou de C en chuchotant).
    20 vérifications. Le son vraiment joué se vérifie avec le vrai client (« Avec un vrai client », plus bas).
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
    `leqg reload` (voix.yml inchangé, puis recette du talkie changée : `P: OAK_PLANKS` au lieu du tag des planches) ou `graves reload` sont gardés. Le script vérifie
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
  client Simple Voice Chat ; chaque son reçu garde la portée annoncée par le serveur, `distance`, et
  `whispering`).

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
   (le fichier que lisent `voice-e2e.js`, `social-e2e.js` et `noyau-barres.js`) et, pour `voice-sons-radio.js`,
   `… OpusTool voix <dossier-de-travail>/voix.opus 4` (une voix artificielle). `OpusTool stats` donne aussi la sonie
   (pondération K de l'UIT-R BS.1770) : `sonie=` (tranche de 100 ms la plus forte) et `integree=` (sonie intégrée de
   la norme ; −200 pour un son de moins de 400 ms). `voice-e2e.js` rend son admin op :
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
  `ConfigUpdatesTest` (versions publiées : chat.yml, config.yml, voix.yml d'avant le suivi, survie.yml et voix.yml
  de la 2.0.0 ; la vraie mise à jour 2.0.0 → 2.0.1 de voix.yml et survie.yml, avec et sans fichier de suivi, sur les
  copies de `plugin/src/test/resources/publies/2.0.0/`).
- **Mise à jour 2.0.1 → 2.1.0 (guide § 14)** : `ConfigUpdatesTest` fait la vraie mise à jour de config.yml,
  voix.yml et survie.yml de la 2.0.1 (copies dans `plugin/src/test/resources/publies/2.0.1/`, empreintes dans
  `PublishedConfigs`), avec et sans fichier de suivi. En jeu : `start-test-server.sh … <LEQG.jar du pack 2.0.1>
  --fresh --prod` (`git show 4112350:dist/leqg-server-pack.zip`), `radio-ancien-poste.js … donner`, arrêt, puis
  redémarrage avec le jar 2.1.0 (sans `--fresh`) : la console écrit « config.yml mis à jour avec la nouvelle version
  du plugin… » et la même ligne pour survie.yml et voix.yml, les trois anciennes versions sont dans
  `plugins/LEQG/anciens/`, « LEQG 2.1.0 prêt », `leqg diag config` « Tout est en ordre ✔ » ; puis
  `radio-ancien-poste.js … verifier` (5/5) et `voice-gresillement.js` (39/39, banc du grésillement de la 2.1.0,
  remplacé par `voice-sons-radio.js` en 2.2.1) sur ce serveur mis à jour.
- **Mise à jour 2.2.0 → 2.2.1 (guide § 14)** : `ConfigUpdatesTest.miseAJourDepuisLa220_voixJamaisModifieEstRemplace`
  fait la vraie mise à jour du voix.yml de la 2.2.0 (copie dans `plugin/src/test/resources/publies/2.2.0/`,
  identique à celui de la 2.1.0 ; empreinte `771365e3…` dans `PublishedConfigs`), avec et sans fichier de suivi. En
  jeu (29/11/2026) : le pack 2.2.0 publié (`git show 57a5f75:dist/leqg-server-pack.zip`) décompressé dans un
  dossier, `start-test-server.sh <dossier> … <copie du LEQG.jar 2.2.0> --prod` (« LEQG 2.2.0 prêt », voix.yml créé
  et noté dans le suivi, « Grésillement de la radio : … volume 0.35 »), arrêt ; puis le `LEQG.jar` et le
  `leqg-pack.txt` du pack 2.2.1 (`scripts/build-pack.sh --skip-build --output …`), démarrage : « voix.yml mis à jour
  avec la nouvelle version du plugin… », l'ancien dans `plugins/LEQG/anciens/` (octet pour octet celui de la
  2.2.0), le suivi à jour, « LEQG 2.2.1 prêt », `leqg diag` « Tout est en ordre ✔ » avec « ℹ Sons de la radio :
  « clic » (60 ms) au début et « clic » (285 ms) à la fin, volume 0.18 (15 dB plus bas qu'une voix normale) ». Sur
  ce serveur mis à jour : `voice-sons-radio.js` 87/87, `voice-e2e.js` 32/32 (avec `LeqgTestHooks.jar`),
  `voice-radio.js avec-svc` 50/50, `voice-portee.js` 20/20, `social-radio.js` 9/9, `voice-persist.js` ✔ ;
  `social-e2e.js` 47/48 : la vérification « Admin à 5 blocs : … aucun paquet d'écoute en double » échoue aussi sur
  la 2.2.0 (1 à 5 paquets d'écoute au début de la phrase, juste après le `tp` de l'admin), sans rapport avec les sons
  de la radio.
- **Mise à jour 2.0.0 → 2.0.1 (comme sur Minestrator, guide § 14)** : un dossier où l'on décompresse le pack 2.0.0
  (`git show aef9b1f:dist/leqg-server-pack.zip`), les trois datapacks dans `world/datapacks/`, puis
  `start-test-server.sh <dossier> … <copie du LEQG.jar 2.0.0> --prod` (sans `--fresh` ; le jar passé en argument
  doit être une copie hors de `<dossier>/plugins`, que le script vide) : LEQG 2.0.0 crée ses fichiers et les note
  dans `suivi-des-modeles.txt`, un bot passe ; arrêt. Puis, serveur arrêté : le `LEQG.jar` et le `leqg-pack.txt` du
  nouveau pack (`scripts/build-pack.sh --skip-build --output <fichier.zip>`), et `max_voice_distance=25.0` /
  `whisper_distance=4.0` dans `plugins/voicechat/voicechat-server.properties` ; redémarrage avec le nouveau jar. À
  vérifier : « voix.yml mis à jour avec la nouvelle version du plugin… » et la même ligne pour survie.yml dans la
  console, les anciennes versions dans `plugins/LEQG/anciens/` (identiques octet pour octet à celles de la 2.0.0), le
  suivi à jour, « LEQG 2.0.1 prêt », « Serveur vocal prêt : … (voix 25 blocs, chuchotement 4 blocs) »,
  `leqg diag` « Tout est en ordre ✔ » (avec deux lignes ℹ « … mis à jour … » dans la partie « Fichiers de
  configuration »), le bot revient (« Bon retour au QG ») et fabrique le talkie avec la nouvelle recette, plus avec
  l'ancienne. Un talkie-walkie fait sous la 2.0.0 (`radio donner BotRadio 42` puis `/radio on`) est intact après la
  mise à jour : `voice-persist.js` lit « Canal 42 (La Grande Question) — ● allumé ». (`voice-radio.js` finit lui aussi
  par rendre à BotRadio un poste allumé sur le canal 42, pour enchaîner redémarrage et `voice-persist.js`.) Juste
  après un démarrage, sur une machine chargée, `leqg diag` peut dire « ⚠ TPS … le serveur rame un peu (manque de
  CPU ?) » : relancer la commande une minute plus tard. Les lignes `[LEQG] Serveur vocal prêt : …` et `[voicechat]
  Voice chat server started at port …` s'écrivent juste après `Done (…)`, dans un ordre ou dans l'autre selon le
  démarrage (la première vient d'un événement de Simple Voice Chat, en même temps que son serveur vocal démarre).
  Rejoué le 29/11/2026 avec la portée de la 2.0.1 telle que décidée par le propriétaire (voix 25 blocs,
  chuchotement 4), sur un serveur installé comme le dit le guide Minestrator (§ 3 à § 7, pack 2.0.0 publié, ports
  dédiés du vocal et de la carte) puis mis à jour à la lettre (§ 14) : les deux lignes du fichier du vocal
  valaient `48.0` et `16.0` (fichier réécrit par Simple Voice Chat), seules elles ont changé ; console, `leqg
  diag`, `leqg voix info` comme au § 14 ; `voice-persist.js` PASS ; `voice-portee.js` 20/20 ; vrai client : voir
  plus bas.
- **Recettes** : le talkie-walkie ne doit prendre la place d'aucune recette de Minecraft ni des datapacks du monde.
  Après un premier démarrage du banc (Paper a écrit son jar dans `versions/`) :
  `python3 -I tools/dev/recettes-conflits.py <dossier>/versions/26.3/paper-26.3.jar <dossier>/world/datapacks`
  (ou, sans serveur, le jar de Mojang du cache : `mojang-cache/mojang_26.3.jar`, dont le jar interne est lu, plus les
  zips des datapacks). Il lit chaque recette de l'établi et chaque tag d'objets, et compare la grille du talkie (celle
  de `voix.yml`, ou `--voix <fichier>`) à chaque recette, à l'endroit et en miroir (voir l'en-tête du script). Vérifié
  le 28/11/2026 avec la recette de la 2.0.1 (un bâton au-dessus d'une planche) : Paper 26.3 build 264 + Tectonic
  3.0.29, Dungeons and Taverns 6.2.0 et Towns and Towers 26.3 → 1282 recettes de l'établi examinées, aucun conflit
  (les 34 recettes de la même taille, 1 × 2 — torche, levier, bâtons, torche de redstone… —, ont toutes une case
  incompatible). `scripts/tests/test_recettes_conflits.py` vérifie que le script trouve bien les conflits (recette
  façonnée, en miroir, sans forme, transmutation, recette spéciale à vérifier). En jeu : `voice-radio.js` (épée et
  pelle en bois, bâtons, torches, pancartes, crochets toujours fabriqués).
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
- Vérifié ainsi pour la 2.0.1 (serveur parti du pack 2.0.0 puis mis à jour comme au § 14 du guide Minestrator,
  Paper 26.3 build 264, trois datapacks, `lang:fr_fr`) : l'accueil donne la recette (« Le talkie-walkie (un bâton
  au-dessus d'une planche, /radio) porte ta voix au loin. ») ; dans la grille 2 × 2 de l'inventaire, un bâton posé à
  la main au-dessus d'une planche de sapin donne « 📻 Talkie-walkie (éteint) » ; le talkie-walkie est dans le livre de
  recettes (onglet « Tout » et onglet Équipement), et un clic dessus remplit la grille ; deux planches → 4 « Bâton » ;
  à l'établi, un bâton au-dessus d'une planche de chêne → talkie-walkie, et l'épée et la pelle en bois, 3 pancartes
  en chêne et 4 torches se fabriquent comme d'habitude ; talkie en main, clic droit en l'air → « Talkie-walkie allumé
  — canal 1 (Canal commun) », accroupi + clic droit → menu, préréglage « Le QG » → « Canal 7 — Le QG » ; avec un
  second porteur (bot, `radio donner Ami1 7` puis `/radio on`), `leqg voix info` : « LEQGTest écoute [7] — en main :
  canal 7 » et « Ami1 écoute [7] — en main : canal 7 » ; `/radio info` et l'aide de `/radio` (ligne « Fabrication :
  un bâton au-dessus d'une planche de n'importe quel bois, dans ton inventaire ou à l'établi »).
- Vérifié ainsi pour le menu admin et le redémarrage programmé (banc `--prod`, Paper 26.3 build 264, `lang:fr_fr`,
  deux bots Ami1 et Ami2 connectés, dossier du client à part : `assets`, `libraries`, `versions` et `bin` en liens
  vers celui du client de référence, `options.txt`, `config` et `mods` copiés) : `/admin` ouvre « ⚙ Menu admin —
  LEQG » (Joueurs « 3 joueurs en ligne », Serveur, Monde, Liste blanche, « 🎧 Mode écoute : désactivé », infobulles en
  français) ; Joueurs → tête d'Ami1 (mode de jeu, vie et faim, « Monde : Surface (world) », position, ping) → son menu
  (« Soigner et nourrir », « 🎧 Écouter Ami1 », trois boutons « 🔇 Muter … », expulser, bannir) ; « Inventaire de Ami1 »
  (diamants, épée, pain, bûches dans la barre, chapeau en cuir et plastron, bouclier) : un clic sur les diamants ne
  prend rien (toujours 5 chez Ami1, aucun chez l'admin) ; « Coffre de l'Ender de Ami1 » (émeraudes, pommes dorées) ;
  « Expulser Ami1 ? » (Oui / Non) ; Serveur : « État du serveur » (TPS 20,0, mémoire, joueurs, « Allumé depuis »,
  versions) et « Arrêt dans 5 minutes » (« Relance-le avec « Démarrer » dans le panneau ») ; Monde → Nuit : le ciel
  du coucher de soleil et « ✔ La nuit tombe. » dans le chat (horloge de 2427 à 13000 ticks : `World#setTime` va au
  prochain 13000) ; Liste blanche : Ami1 inscrit d'un clic (« ✔ Ami1 est inscrit dans la liste blanche. ») ;
  écoute activée depuis le menu (« Écoute activée : tout le serveur » et l'indicateur 🎧 en barre d'action).
  `leqg redemarrer 25s Mise à jour du plugin` par RCON : barre « Arrêt du serveur dans 0:23 » en haut, chat « ⚠ Arrêt
  du serveur dans 25 secondes. Raison : Mise à jour du plugin », puis 10, 5, 4, 3, 2, 1 secondes, grand « 7 » rouge et
  « Arrêt du serveur » au milieu de l'écran, et à zéro l'écran « Connexion perdue » : « Le serveur s'arrête pour un
  moment. Tu pourras revenir dès que l'admin l'aura relancé. À bientôt ! Raison : Mise à jour du plugin ».
- Vérifié ainsi pour la 2.1.0 complète (talkie-walkie en 3D + menu admin et compte à rebours), sur un serveur mis
  à jour depuis le pack 2.0.1 comme au § 14 du guide Minestrator (arrêt par `stop`, `plugins/LEQG.jar` et
  `leqg-pack.txt` du pack de `scripts/build-pack.sh --output …` remplacés, démarrage ; ne jamais remplacer le jar
  avant la fin de l'arrêt : l'ancien plugin ne trouve plus ses classes et l'arrêt du vocal plante) : trois fichiers
  mis à jour, `leqg diag` « Tout est en ordre ✔ », `radio-ancien-poste.js verifier` 5/5, `voice-gresillement.js`
  39/39 (le banc de la 2.1.0), `admin-menu.js menu` 80/80 et `redemarrage` 20/20 ; pack servi en local derrière une redirection (adresse
  changée dans config.yml) : question, Oui (« 1 avec le pack ») puis Non (« 1 l'a refusé ») ; pack obligatoire
  refusé par un bot (paquet `resource_pack_receive` résultat 1, mineflayer ne sait pas le faire seul en 1.20.4) :
  déconnecté avec « Le pack de ressources LEQG est obligatoire sur ce serveur. » ; chaque menu ouvert dans le vrai
  client, chaque action une fois sur un bot (soigner, effets, modes, aller vers, faire venir, inventaire et coffre
  de l'Ender en lecture seule, muter et rendre la parole, écouter, expulser avec Non puis Oui, jour, pluie, orage,
  beau temps, difficulté, sauvegarder, recharger, diagnostic, arrêt dans 5 minutes puis Annuler, liste blanche :
  inscrire, activer, désactiver, retirer) ; rien ne sort (clic maj, glisser, touches 2 et 3, Q, Ctrl+Q, F) et une
  touche au-dessus d'un bouton ne le déclenche pas (seuls les clics gauche et droit, `MenuClicsTest`) ; pas de
  « Dans la main principale : … » sous les épées et la pioche des boutons ; compte à rebours de 2 minutes remplacé
  par 1 minute (« Changement : … ») puis annulé, et un autre de 2 minutes suivi jusqu'au bout (annonces 2 et 1 min,
  30 et 10 s, 5 à 1 s, barre, titres, écran « Le serveur s'arrête pour un moment », data.yml réécrit, arrêt) ;
  `leqg redemarrer annuler` par RCON répond « ✔ Compte à rebours annulé. ».
- **Entendre ce que joue le vrai client** (la portée du vocal) : pas de carte son, mais OpenAL Soft (le son de
  Minecraft et de Simple Voice Chat) sait écrire ce qu'il joue dans un fichier WAV. Un fichier `alsoft.conf` :
  ```
  [general]
  drivers = wave

  [wave]
  file = <dossier>/voix.wav
  ```
  et `ALSOFT_CONF=<dossier>/alsoft.conf` dans l'environnement du lanceur, à la place de `ALSOFT_DRIVERS=null`
  (`drivers = null,wave` ne marche pas : OpenAL Soft ne joue que sur le premier pilote de la liste). Le jeu et le
  vocal ouvrent chacun ce même fichier ; le vocal l'ouvre en second, à la connexion, et ce qu'il écrit recouvre
  ce que le jeu y a mis (seules les dernières secondes du fichier viennent du jeu). Dans
  `mc/config/voicechat/voicechat-client.properties`, mettre `onboarding_finished=true` : tant que la
  présentation du mod (touche V) n'est pas finie, Simple Voice Chat jette tout le son qui arrive. Puis
  `node voice-portee-client.js <port> <rcon> <tone.opus> <essais.json>` (le bot Parleur parle à 10, V − 1 et
  V + 0,5 blocs du joueur, puis chuchote à C − 1 et C + 1 blocs ; avant chaque essai, un repère d'1 s à 2 blocs),
  arrêt du client, et `python3 -I tools/dev/vocal-wav.py <dossier>/voix.wav <essais.json>` (code 0 si chaque
  essai est entendu dans la portée et muet au-delà). Vérifié le 29/11/2026 sur le serveur mis à jour comme au § 14
  (2.0.1, portée 25 / 4), deux fois, mêmes chiffres : repère −19,2 dBFS ; voix normale à 10 blocs −22,9 dBFS, à
  24 blocs (V − 1) −46,5 dBFS (faible, mais là), à 25,5 blocs (V + 0,5) silence complet ; chuchotement à 3 blocs
  (C − 1) −30,5 dBFS, à 5 blocs (C + 1) silence complet.
- **Entendre le grésillement de la radio** (2.1.0 ; pas refait pour les sons de la 2.2.1, voir
  `gresillement-wav.py` plus haut), même installation (WAV) : le joueur du vrai client a un
  talkie-walkie allumé sur le canal 1 ; `node voice-gresillement-client.js <port> <rcon> <tone.opus>` (le bot
  Parleur, talkie-walkie allumé en main sur le canal 1, à 60 blocs, dit trois phrases d'1 s finies par un bouton
  relâché), arrêt du client, puis `python3 -I tools/dev/gresillement-wav.py <dossier>/voix.wav 2`. Attention : le jeu
  rouvre le WAV depuis le début à chaque démarrage de son moteur de son, et le chargement d'un pack de ressources le
  redémarre : seules les dernières secondes du fichier viennent sûrement du vocal (la première phrase y était
  recouverte). Vérifié le 29/11/2026 (2.1.0, client 26.3 + Simple Voice Chat 2.6.27) : deux phrases trouvées, chacune
  avec un « kshh » de 90 à 100 ms juste avant la voix (crête −18 à −22 dBFS) et un « kshhhh » de 170 ms juste après,
  de −25 à −56 dBFS (tranches de 10 ms : −29 −25 −27 −27 −28 −30 −34 −36 −38 −40 −42 −46 −48 −52 −54 −55),
  voix à −13 dBFS ; aucun trou entre le bruit et la voix.
- Clics dans les menus (1280 × 720, `guiScale:2`) : inventaire sans le livre de recettes : grille 2 × 2 aux points
  (676, 246), (712, 246), (676, 282), (712, 282), résultat (788, 266), barre d'objets (496 + 36 × n, 494), bouton du
  livre (692, 334) ; livre ouvert, tout l'inventaire se décale de +154 px en x. Établi avec le livre ouvert (il garde
  l'état du livre de l'inventaire) : case de la ligne l et de la colonne c (694 + 36 × c, 244 + 36 × l), résultat
  (882, 280), barre (650 + 36 × n, 494). Poser un objet : clic gauche sur la pile, clic droit sur la case, clic gauche
  sur la pile ; prendre le résultat : `xdotool keydown shift click 1 keyup shift`. Vérifier chaque étape par une
  capture.

## Pack de ressources : le talkie-walkie en 3D

`client/ressources/` contient les sources du pack de ressources LEQG et `dist/ressources/leqg-ressources-<SHA-1>.zip`
le zip publié (son nom porte les 12 premiers caractères de son SHA-1), que le plugin propose aux joueurs à la
connexion. Le pack ne modifie qu'un objet de Minecraft, l'éclat d'écho :
`assets/minecraft/items/echo_shard.json` choisit le modèle d'après le premier texte du composant
`custom_model_data` (`leqg:talkie` → talkie éteint, `leqg:talkie_allume` → talkie allumé) et retombe sur le modèle
vanilla `minecraft:item/echo_shard` pour tout le reste. Un joueur qui refuse le pack voit donc l'éclat d'écho normal.
Détails (fichiers, modifier le dessin) : `client/README.md`.

**Reconstruire et tester hors jeu**
```bash
python3 tools/ressources/dessiner_talkie.py      # textures, modèles 3D et pack.png (Pillow) dans client/ressources/
python3 tools/ressources/dessiner_talkie.py --apercu /tmp/apercu.png   # planche agrandie : textures et vues de face
python3 scripts/build-ressources.py              # vérifie les sources, écrit dist/ressources/leqg-ressources-<SHA-1>.zip
python3 -m unittest scripts/tests/test_ressources.py -v
# en plus, comparaison avec le vrai jeu (format des packs, modèle vanilla de l'éclat d'écho) :
LEQG_CLIENT_JAR=<client>/mc/versions/fabric-26.3-0.20.1/fabric-26.3-0.20.1.jar python3 -m unittest scripts/tests/test_ressources.py -v
```
- Le zip est reproductible : mêmes sources → même SHA-1 (entrées triées, date et droits fixes, fichiers stockés sans
  compression). À chaque changement de `client/ressources/`, le reconstruire et le commiter : `test_zip_publie_a_jour`
  échoue sinon. Le SHA-1 change alors aussi, donc le nom du fichier : reporter l'adresse et le SHA-1 affichés par le
  script dans `config.yml` (`pack-de-ressources`) et `ResourcePackSettings.java` (`test_le_plugin_annonce_le_zip_publie`
  échoue sinon ; le jeu refuse un pack dont le SHA-1 ne correspond pas), et garder les anciens zips
  (`test_chaque_zip_publie_porte_son_empreinte`).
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

**Le plugin propose le pack** (2.1.0) : `config.yml` → `pack-de-ressources` (adresse, SHA-1, facultatif). Ses
valeurs par défaut sont celles du zip publié (`test_le_plugin_annonce_le_zip_publie`), dont l'adresse
`https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/ressources/leqg-ressources-<SHA-1>.zip` répond par
une redirection vers raw.githubusercontent.com (le jeu suit les redirections : `HttpUtil.downloadFile`,
`setInstanceFollowRedirects(true)`). Le fichier n'est sur GitHub qu'une fois poussé : sur le banc, servir le zip en
local avec la même redirection et mettre cette adresse dans le `config.yml` du serveur de test, puis `leqg reload`.

**Vérifier avec le vrai client** (installation : section précédente)
1. Servir le zip : `python3 -m http.server 25771 --bind 127.0.0.1 --directory <dossier du zip>`, ou un petit serveur
   qui répond à `/raw/HEAD/…/<nom>` par une redirection 302 vers `/fichiers/<nom>` (comme GitHub).
2. Dans `plugins/LEQG/config.yml` du serveur de test : `url: "http://127.0.0.1:25771/…/leqg-ressources-<…>.zip"`
   (le SHA-1 par défaut est déjà le bon), puis `leqg reload` ; `leqg diag voice` : « Pack de ressources LEQG proposé
   à la connexion (facultatif) — adresse et empreinte personnalisées : … ». Pour tester un pack hors du plugin, les
   lignes `resource-pack=…`, `resource-pack-sha1=…`, `require-resource-pack=false` de `server.properties` marchent
   aussi (c'est ainsi que se teste la cohabitation avec le pack de Dungeons and Taverns, plus bas).
3. À la connexion, le jeu demande « Ce serveur recommande l'utilisation d'un pack de ressources personnalisé.
   Voulez-vous le télécharger et l'installer automagiquement ? » avec « Message du serveur : Le pack LEQG ajoute le
   vrai talkie-walkie en 3D. … » : cliquer sur **Oui** (`xdotool mousemove 485 435 click 1` en 1280 × 720 ; le choix
   est ensuite retenu pour ce serveur dans `servers.dat`). Pour revoir la question, effacer `servers.dat` et le
   dossier `downloads/` du client.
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

Vérifié le 29/11/2026 avec le plugin 2.1.0 (Paper 26.3 build 264, client 26.3 + Fabric + Simple Voice Chat,
`lang:fr_fr`, serveur mis à jour depuis la 2.0.1), trois connexions :
- **Oui** : la question avec le message LEQG en français ; le jeu suit la redirection (302 puis 200 dans le journal
  du petit serveur) ; `leqg diag voice` passe à « 1 avec le pack » ; un bâton au-dessus d'une planche de chêne dans
  la grille 2 × 2 donne « 📻 Talkie-walkie (éteint) », déjà en 3D dans la case du résultat ; en main et dans la barre
  d'objets, le poste éteint (écran noir), puis, après un clic droit, allumé (écran « LEQG » et voyant vert), sans
  reflet violet (`enchantment_glint_override` à 0b chez ce joueur) ; au-dessus de la barre d'objets,
  « Talkie-walkie (éteint) » puis « Talkie-walkie (allumé) · canal 1 ».
- **Non** (servers.dat effacé) : « 1 l'a refusé » ; le talkie-walkie est l'éclat d'écho de Minecraft, avec le reflet
  quand il est allumé (`enchantment_glint_override` 1b), nom « Talkie-walkie (allumé) · canal 1 », puis éteint : plus
  de reflet, « Talkie-walkie (éteint) ».
- **Cohabitation** : un autre pack dans `server.properties` (comme celui de Dungeons and Taverns ; ici un petit pack
  de test qui renomme l'éclat d'améthyste) : une seule question, celle du pack de `server.properties`, pendant la
  connexion ; **Oui** → le pack LEQG est accepté tout seul à l'arrivée (Minecraft retient « Activés » pour le
  serveur) ; le journal du client charge les deux (`server/…/2fcfc107…` et `server/…/d769a488…`), l'éclat
  d'améthyste s'appelle « Éclat du pack de server.properties » et le talkie-walkie est en 3D. (« Non » à cette
  question refuse aussi le pack LEQG, sauf pack obligatoire : vérifié dans le code du jeu,
  `ClientCommonPacketListenerImpl`.)
Captures dans le dossier de travail du banc (`d1-*.png`, `d2-*.png`, `d3-*.png`).

Pour régler les positions (dans la main, au sol, dans un cadre…) sans reconstruire à chaque fois : un pack local
dans `<mc>/resourcepacks/<nom>/`, activé dans `options.txt` (`resourcePacks:["vanilla","file/<nom>"]`), se recharge
en jeu avec F3+T. Le pack du serveur passe par-dessus les packs locaux : mettre les variantes à comparer sur un autre
objet (par exemple l'éclat d'améthyste, avec `custom_model_data` "v1", "v2"…) pour les voir côte à côte dans la
barre d'objets, puis reporter les valeurs choisies dans `AFFICHAGE` (`tools/ressources/dessiner_talkie.py`).

## Mini-jeux : le coffre de survie et les passages (2.2.0)

Les scénarios B1 à B12 de `docs/dev/minijeux/architecture.md` § 18, dans `tools/dev/bot/minijeux-banc.js`, avec un
plugin de TEST écrit à part de LEQG (oracle indépendant), `tools/dev/bot/minijeux-test/` :
- `build.sh <dossier>` → `MiniJeuxTest.jar` (après `mvn package`) ; à poser dans `plugins/` du serveur de test (il
  dépend de LEQG). **Jamais en production** (il installe des crochets d'arrêt brutal ; `leqg diag coffres` le signale
  par un ⚠ « Crochets de test des passages installés »).
- `mjtest remplir <joueur>` : un état de survie riche (armure enchantée et ornée, boîte de Shulker et sac remplis, livre
  écrit accentué, potions, bannière, carte, feux d'artifice, objet renommé avec modificateur d'attribut, élytres
  abîmées, coffre de l'Ender, vision nocturne infinie, deux vitesses dont une cachée sous l'autre, 37 niveaux, vie
  13,5 sur 24 (attribut de base), faim, statistiques, étiquette, dernier lieu de mort, point de réapparition) ;
- `mjtest etat <joueur> <nom>` : relevé JSON par l'API Bukkit (`plugins/MiniJeuxTest/<nom>.json`), et
  `mjtest comparer <joueur> <a> <b>` : objets comparés pour ce qu'ils sont (`ItemStack.equals` ; l'ordre des
  composants dans les octets peut changer d'une sérialisation à l'autre) ;
- `mjtest halte <ETAPE> [n]` : `Runtime.halt(137)` (comme `kill -9`) quand un passage atteint cette étape
  (`PassageHooks.Etape` : `DEPART_COFFRE_ECRIT`, `DEPART_MARQUEUR`, `DEPART_VIDE`, `DEPART_TELEPORTE`, `RETOUR_VIDE`,
  `RETOUR_TELEPORTE`, `RETOUR_REMIS`, `RETOUR_SAUVE`, `RETOUR_ARCHIVE`) ;
- `mjtest textures <joueur> <base64|aucune>` (2.5.2) : pose ou retire la propriété `textures` du profil, comme
  SkinsRestorer (banc D11) ; `mjtest stat <joueur> <STATISTIC> <n> [sous-type]` (2.5.1, bancs D8-D9) ;
- `mjtest perle|monture|bateau|descendre|laisse|feu|eteindre|degats|planer|chute|lit|reveil <joueur>` : les situations
  qui doivent empêcher un départ.

```bash
export LEQG_TEST_CACHE=<cache> LEQG_TEST_XMX=3G
bash tools/dev/bot/minijeux-test/build.sh /tmp/mjtest
tools/dev/start-test-server.sh <dossier> 25681 25781 plugin/target/LEQG-2.2.1.jar --fresh --prod
cp /tmp/mjtest/MiniJeuxTest.jar <dossier>/plugins/
sed -i 's/^    visible: false/    visible: true/' <dossier>/plugins/LEQG/minijeux.yml   # plateforme d'essai (B4)
tools/dev/stop-test-server.sh <dossier> 25781
tools/dev/start-test-server.sh <dossier> 25681 25781 plugin/target/LEQG-2.2.1.jar --prod
cd tools/dev/bot && node minijeux-banc.js 25681 25781 <dossier> ../../../plugin/target/LEQG-2.2.1.jar tout   # ou B1 B3 …
```

Le script prépare un banc calme (jour figé, pas de monstres : un zombie ferait refuser un départ, « tu viens de
prendre des dégâts ») et une dalle de pierre au sec (x 298 à 322, y 120, z 298 à 322) où chaque bot est posé : le
point d'apparition du monde du banc est dans l'eau (« pose-toi sur la terre ferme »). Il redémarre lui-même le serveur
(B7 à B11) : `kill -9` tue la JVM (enfant du `timeout` de `server.pid`, sinon le verrou `session.lock` reste pris).
Un bot qui garde un mauvais état d'une série précédente (noyé, en l'air) fausse le scénario suivant : chaque
scénario a ses propres pseudos. `B8_TOURS=n` refait n fois chaque arrêt brutal.

- **B1** aller-retour : au salon, rien que la boussole et le lit, coffre de l'Ender vide, expérience à zéro, aventure,
  coffre en cours et seconde copie sur le disque, marqueur dans les données du joueur ; 30 s aux mini-jeux ; au
  retour, copie NBT complète **identique** (`minijeux-nbt.py diff`) et relevé indépendant identique (objets, Ender,
  XP, vie, faim, effets **avec l'effet caché**, attributs, statistiques à 400 ticks près pour celles qui avancent
  seules, point de réapparition), coffre archivé, marqueur retiré, aucune « différence après la remise » dans la
  console (LEQG refait une photo et compare).
- **B2** refus (une phrase chacun, rien de changé, aucun fichier) : en chute, en élytres, à cheval, en bateau, un
  cochon en laisse, une perle en l'air, dans un lit, après des dégâts (« attends encore 10 s »), en feu, et bouger
  pendant les 5 secondes de préparation (« Départ annulé : tu as bougé »). Puis les **tridents** (réparation du
  29/11/2026 : un trident lancé n'est plus dans l'inventaire, donc pas dans le coffre ; avec Loyauté, il filait à
  travers la survie vers les coordonnées du salon et se perdait) : « Fourche de Léo » (Loyauté III) lancée tout droit
  vers le haut (le bot a Résistance V : le trident qui retombe sur lui ne le blesse pas), puis `/minijeux` (« Attends
  que ton trident soit revenu. ») ; lancée puis `leqg minijeux envoyer` (« n'a pas pu partir », même phrase pour le
  joueur) ; lancée vers 4,5 s de la préparation, encore en l'air à 5 s : départ refusé à la fin ; chaque fois rien de
  changé, aucun coffre, et le trident revient dans l'inventaire ; un trident sans Loyauté : « Attends que ton trident
  soit retombé et ramasse-le avant de partir. » tant qu'il vole, départ de nouveau possible une fois retombé.
- **B3** fuites : coffre de l'Ender rempli par RCON aux mini-jeux, objet ramassé au salon, coffre de l'Ender posé au
  salon (ouverture refusée : compteur de la garde dans `leqg diag coffres`), `/radio donner` refusé, chat de
  proximité du salon pas reçu en survie mais `!` oui, `execute in … run tp` dans les deux sens refusé (« Téléportation
  de … refusée » dans la console), perle lancée puis `/survie` (perle retirée) : au retour, l'état est **exactement**
  celui d'avant le départ.
- **B4** morts : `/kill` au salon (réapparition aux mini-jeux, objets du salon gardés, aucune tombe) ; plateforme
  d'essai à deux, l'un téléporté sous la plateforme : éliminé (spectateur), annoncé à l'autre, fin de partie et retour
  au salon ; en survie : `DEATHS` et point de réapparition inchangés, état identique, aucune tombe GravesX.
- **B5** progrès et statistiques : diamants, fer et établi donnés, zombie tué, sauts, marche au salon ; après le retour
  et `save-all`, `world/players/advancements/<uuid>.json` identique et `stats/<uuid>.json` identique (à 400 ticks
  près pour les temps).
- **B6** déconnexion au salon puis reconnexion : en survie, au point de départ, état identique, « Te revoilà en
  survie… », plus de coffre en cours. Puis un joueur **sans état riche** (du pain, jamais de boussole ; déjà venu une
  fois : voir la graine d'enchantement plus bas) se déconnecte au salon et revient : `advancements/<uuid>.json`
  identique, pas de recette de la carte dans `recipeBook`, copie NBT identique (réparation du 29/11/2026 : Minecraft
  passe les critères « inventaire changé » sur l'inventaire chargé, celui du salon, dès l'entrée dans le monde, avant
  que LEQG rende le coffre ; la boussole débloquait `recipes/misc/map` et le message « Nouvelles recettes ! »).
- **B7** `kill -9` juste après un départ, avant toute sauvegarde : le joueur retrouve l'état de la **dernière
  sauvegarde** (une émeraude donnée après elle est perdue, comme le reste du monde : pas de doublon), son coffre va
  aux orphelins ; puis départ, `save-all`, `kill -9` : coffre rendu à la connexion, archivé.
- **B8** arrêt brutal à chacune des 9 étapes : après redémarrage et reconnexion, le joueur est en survie avec
  **exactement** son état (sans perte ni doublon), plus aucun coffre en cours, le coffre rangé aux orphelins (étapes du
  départ) ou aux archives (étapes du retour).
- **B9** `stop` avec deux joueurs au salon : « Arrêt : 2 joueurs ramenés des mini-jeux en survie avec leurs
  affaires. », plus aucun coffre en cours, états identiques à la reconnexion.
- **B10** mode sécurité (`data.yml` et `.bak` abîmés) avec un op et un joueur aux mini-jeux (sauvegardés, `kill -9`) :
  l'op retrouve sa survie, le joueur est expulsé (« maintenance ») et son coffre attend, `/minijeux` répond « fermés
  pour maintenance » ; après réparation, le joueur retrouve sa survie.
- **B11** copie principale abîmée (un octet du contenu) : la seconde copie rend tout (« seconde copie utilisée ») ;
  les deux abîmées : quarantaine (spectateur, en survie), fichiers gardés, `leqg coffre` montre « QUARANTAINE » et
  « ILLISIBLE », `leqg coffre … rendre <archive>` rend le bon état (l'état d'avant mis de côté).
- **B12** six bots partent puis reviennent dans la même seconde pendant qu'un septième marche en survie (`leqg diag
  perf`) : tous au salon puis tous en survie, six états identiques ; 50 parties d'essai lancées sans joueur (arènes
  créées puis annulées et supprimées) : aucun monde `leqg_partie_*` chargé ni dossier `world/dimensions/leqg/partie_*`
  restant, « 50 créées, 50 supprimées » dans `leqg diag minijeux`, mémoire relevée avant et après.

Tests JUnit (hors jeu) : `CoffreCodecTest` (aller-retour de chaque champ, octets identiques, chaque octet abîmé un à
un → échec ou coffre identique, jamais d'exception ; fichiers vides, tronqués, zéros, JSON invalide ; format 99 refusé ;
champ facultatif absent → valeur par défaut et avertissement ; fixture `src/test/resources/coffres/format-1.json`, à
garder telle quelle : un nouveau format = une nouvelle fixture), `CoffreStoreTest` (faux disque en panne à chaque
étape : première écriture, seconde copie, relecture différente, rangement interrompu, deux fois, copies abîmées,
nettoyage 30 jours et 5 dernières, orphelins jamais supprimés), `DecisionTest` (la table complète, 432 cas),
`RetourSurTest`, `ConditionsDepartTest` (dont les tridents lancés), `GardeEspacesTest` (progrès figés tant que
le joueur porte l'état des mini-jeux : les 16 cas), `EspacesTest`, `CadreDesJeuxTest` (files, étapes d'une partie,
équipes, gagnants et égalités), `RegistreEtTextesTest`, `MondesEtReglagesTest` (minijeux.yml livré, salon),
`MenuEspacesTest`.

Vérifié le 29/11/2026 avec le plugin 2.2.0 (Paper 26.3 build 264, Simple Voice Chat 2.6.27, GravesX 2026.4.9.3) :
- **Banc** : B1 à B6, B9, B10 et B12 en une série (B12 : LEQG à 2,4-3,3 % du thread principal, TPS 19,9 ; 50
  arènes créées puis supprimées, aucune restante ; mémoire 650 → 721 Mo) ; B8 (les 9 étapes, une fois chacune, 36
  vérifications) et B11 en une autre ; B7 seul (7/7). Le banc compte les orphelins **en plus** de ceux d'avant
  (une série précédente en laisse). La graine d'enchantement (`XpSeed`) d'un **tout nouveau** joueur change à sa
  reconnexion même sans mini-jeux (vérifié à part : c'est Minecraft qui la tire au sort tant qu'elle vaut 0) : le
  banc la compare donc sur des joueurs déjà enregistrés.
- **Mise à jour 2.1.0 → 2.2.0** rejouée comme dans le guide Minestrator (§ 14) : pack 2.1.0 avec un joueur qui a des
  diamants, une émeraude dans son coffre de l'Ender et 9 niveaux ; serveur arrêté, `LEQG.jar` et `leqg-pack.txt`
  remplacés, démarrage : les lignes de console du guide, `minijeux.yml` recréé, `leqg diag` « Tout est en ordre ✔ » ;
  le joueur retrouve tout, part au salon et revient avec tout.
- **Vrai client** (26.3 + Fabric + Simple Voice Chat, `lang:fr_fr`) sur ce serveur mis à jour : question du pack
  (Oui) et talkie-walkie en 3D ; tableau de survie ; `/minijeux` : préparation dans la barre d'action, salon
  (plateforme, étiquettes, tableau « LEQG Mini-jeux », en-tête Tab « LEQG — mini-jeux ») ; boussole (avant le
  Spleef) : « Aucun jeu pour le moment » pour un joueur, plateforme d'essai et file d'attente pour un op ; aucun objet ne sort par
  Maj+clic ; partie d'essai avec un bot ami (compte à rebours dans la file, arène, tableau « Départ dans 7 s » puis
  « Temps : 1:57 », victoire quand l'ami quitte, retour au salon avec « Victoires : 1 », arène supprimée) ; `/survie` :
  tableau de survie, Tab, talkie-walkie en 3D, objets, coffre de l'Ender et position revenus. Les symboles 🧭 et 🛏
  s'affichaient en tout petit et peu lisibles (la boussole ressemblait à « ⊘ ») : retirés des noms et des étiquettes.
Captures dans le dossier de travail du banc (`c01-*.png` à `c20-*.png`).

## Le Spleef (2.2.0)

`tools/dev/bot/spleef-banc.js`, sur le même serveur de test que les scénarios B (avec `MiniJeuxTest.jar` dans
`plugins/`, voir plus haut) ; il redémarre lui-même le serveur (S4, S5) :

```bash
cd tools/dev/bot && node spleef-banc.js 25681 25781 <dossier> ../../../plugin/target/LEQG-2.2.1.jar tout   # ou S1 S3 …
```

Les bots (protocole 1.20.4 par ViaVersion) creusent pour de vrai : `bot.dig` sur le bloc sous leurs pieds (la pelle
du jeu casse la neige d'un coup : trois coups, trois étages, puis la fosse), `bot.activateItem` pour une boule de
neige. Avant chaque scénario, les joueurs reçoivent un état de survie (`mjtest remplir`, ou des bûches et du pain) dont
on fait un relevé (`mjtest etat`) **puis** une copie NBT ; au retour, les deux sont comparés (`comparerSurvie`).
- **S1** partie à trois bots : file, `leqg minijeux lancer spleef`, arène `leqg:partie_spleef_<n>` ; en aventure,
  sans pelle et immobile pendant le compte à rebours ; au départ, une pelle chacun (`can_break` neige, Efficacité V,
  incassable) et la règle dans le chat ; le mur de verre ne se casse pas ; quatre blocs cassés d'un coup, deux boules
  de neige ; une boule lancée casse **un seul** bloc (ni derrière, ni à l'étage du dessous) ; deux bots creusent
  jusqu'en bas : spectateurs, « Neige2 est tombé tout en bas. 2 joueurs en vie. », « Neige1 gagne la manche 1 sur 3.
  Points : … » ; plus de pelle en fin de manche ; manche 2 : éliminés revenus en jeu, tous sur l'étage du haut,
  étages remis à neuf, immobiles pendant le compte à rebours, nouvelles pelles ; 2 à 0 : « Spleef : Neige1 gagne ! »
  sans troisième manche ; bilans exacts (« Tu as cassé 5 blocs de neige et gagné 2 manches. », « … 6 blocs de neige
  et gagné 0 manche. ») ; retour au salon (boussole, ni pelle ni boule), arène supprimée du disque, victoire comptée
  dans `data.yml` ; `/survie` : relevé et copie NBT identiques, ni pelle ni boule de neige, aucune tombe, plus aucun
  coffre en cours.
- **S2** entraînement : un seul joueur dans la file (« Il manque encore 1 joueur. »), `leqg minijeux lancer spleef`
  : la partie n'est pas annulée ; deux blocs (une boule), la boule lancée, trois étages : « Spleef : Entraînement
  terminé. », « Entraînement : tu as tenu 0:08 et cassé 6 blocs de neige. », salon, survie identique.
- **S3** abandons : `/survie` en pleine manche (survie identique, « Fuite3 abandonne. 2 joueurs en vie. »), puis une
  déconnexion : le dernier gagne par forfait ; à la reconnexion, survie identique ; arène supprimée.
- **S4** `leqg redemarrer 10s` en pleine partie : « 2 joueurs ramenés des mini-jeux en survie avec leurs affaires
  avant l'arrêt. », plus aucun coffre en cours, arène supprimée à l'arrêt ; au redémarrage, survie identique.
- **S5** `save-all flush` puis `kill -9` en pleine partie : au redémarrage, l'arène restée sur le disque est supprimée
  (« 1 ancienne arène supprimée »), chacun retrouve sa survie à la connexion (coffre rendu), plus aucun coffre en cours.
- **S6** réglages changés à chaud (`leqg reload` : une manche de 30 s) et un joueur du salon qui regarde (`/qg
  regarder`) : au temps, « temps écoulé : Temps2 et Temps1 gagnent la manche 1 sur 1. », « Égalité entre … ! », une
  victoire chacun ; le spectateur voit la fin (sans bilan) et revient au salon ; survie identique.
- **S7** deux parties en même temps (réparation du 29/11/2026) : Deux1 joue la partie 1, la quitte (`/qg quitter`,
  « Te revoilà au salon. »), entre dans la partie 2 avec Deux4 et Deux5, puis tape `/survie` pendant son compte à
  rebours ; la partie 2 démarre à deux (« 2 joueurs en vie sur 3 ») : la survie de Deux1 est identique (relevé et
  copie NBT) juste après son retour, après le départ de la partie 2, sous y 60 en survie (une « mine » creusée sous la
  dalle du banc : il reste en survie, ni pelle ni vol) et pendant la manche 2 de la partie 2 (Deux4 creuse jusqu'en
  bas, Deux5 gagne la manche 1, nouvelles pelles) ; la partie 2 ne l'annonce jamais ; les deux parties arrêtées, les
  autres retrouvent leur survie, arènes supprimées, aucun « n'est pas aux mini-jeux avec son coffre » dans la console.
- **S8** la même chose par une **déconnexion** pendant le compte à rebours de la partie 2, puis la reconnexion (« Te
  revoilà en survie »).
- **S9** vol des spectateurs : en jeu, personne ne vole ; Vol3 creuse jusqu'en bas : `abilities.mayfly` et
  `abilities.flying` à `1b`, il reste au-dessus du filet ; Vol5 vient regarder (`/qg regarder`) : il vole aussi ; Vol3
  envoie le paquet du menu des spectateurs vers Vol4, resté en survie : il reste dans l'arène, et la console dit
  « Téléportation de Vol3 refusée (SPECTATE, des mini-jeux vers la survie) » ; `/qg quitter` : au salon, aventure,
  sans vol ; survie identique.
- **S10** déconnexion en pleine manche (entraînement) avec une boule de neige dans l'inventaire, puis reconnexion :
  en survie, `advancements/<uuid>.json` identique (ni `recipes/building_blocks/snow_block` ni
  `recipes/decorations/snow`, « has_snowball »), aucune recette de neige dans `recipeBook`, survie identique, arène
  supprimée.

S7, S8 et S9 ont été lancés aussi sur le plugin **d'avant** la réparation (`ce24a6f`) : 12 échecs (l'inventaire de
survie de Deux1 remplacé par la pelle de Spleef au départ de la partie 2, Deux1 spectateur en survie sous y 60, « Deux1
est tombé tout en bas » annoncé, le spectateur sans vol, « de les mini-jeux ») ; tout passe sur le plugin réparé.

Pièges vus en construisant le Spleef :
- une boule de neige dont le bloc touché est cassé **pendant** `ProjectileHitEvent` continue sa course et casse les
  blocs derrière : le jeu la retire tout de suite (S1 le vérifie) ;
- le relevé `mjtest etat` lit tous les attributs du joueur par l'API, ce qui les fait apparaître dans son `.dat` (à
  leur valeur d'origine) : sur un joueur tout neuf, une copie NBT faite **avant** le relevé en avait moins (B1 l'a
  montré sur un serveur neuf). `minijeux-nbt.py` ne compte plus un attribut à sa valeur d'origine ;
- le livre de recettes du `.dat` change d'ordre à chaque démarrage du serveur : comparé comme un ensemble (S4, S5) ;
- une graine d'enchantement à 0 (joueur tout neuf) est retirée au sort à la reconnexion **après un redémarrage** : S4
  et S5 « remplissent » tous leurs joueurs ;
- `leqg save` écrit `data.yml` en arrière-plan : attendre un peu avant de le relire ;
- B12 compte « 50 créées, 50 supprimées » depuis le démarrage : à lancer sur un serveur qui vient de démarrer (dans
  `tout`, B7 à B11 le redémarrent juste avant).
- un joueur peut être **inscrit dans deux parties** (il a quitté la première, il est dans la deuxième) : chercher « sa »
  partie en prenant la première qui le contient rendait celle qu'il avait quittée (S7, S8). Une partie ne touche un
  joueur que s'il est vraiment dans son arène (`Partie.dansLArene`) et le quitter les quitte toutes ;
- `remettreAZero(SPECTATOR)` coupait le vol que Minecraft donne aux spectateurs : ils tombaient à travers l'arène (S9) ;
- `data get entity <joueur> abilities` est abrégé par RCON (« mayfly:... ») : lire `abilities.mayfly` et
  `abilities.flying` à part ;
- S7 et S8 comparent la survie une minute après le retour (et les autres joueurs après deux minutes aux mini-jeux) :
  les effets s'écoulent en survie et `warden_spawn_tracker.ticks_since_last_warning` avance aussi aux mini-jeux,
  d'où une marge de 2400 ticks pour ces durées (le reste est comparé exactement) ;
- à la connexion, Minecraft passe les critères « inventaire changé » sur l'inventaire **chargé**, dès l'entrée dans
  le monde et avant `PlayerJoinEvent` : un joueur qui revient des mini-jeux a encore l'inventaire du salon ou du
  Spleef à ce moment-là (B6, S10 : il faut un joueur qui n'a jamais eu de boussole ni de boule de neige, sinon rien
  ne se voit) ;
- un trident Loyauté suit son lanceur **dans un autre monde** : il vole à travers les blocs vers ses coordonnées,
  puis se fige dans les chunks endormis (B2). Pour le lancer, un bot regarde en l'air (`bot.look(0, Math.PI / 2)`),
  `activateItem`, une seconde, `deactivateItem`.

Tests JUnit : `SpleefTest` (étages pleins et seuls cassables, tour fermée sans rebord, filet sous la hauteur
d'élimination, rien qui fasse mal, lumières sous chaque étage seulement, taille et couleur, points de départ sur la
neige face au centre, manches finies, gagnants de manche et égalités, partie jouée, règles, registre, textes),
`MancheEtRangsTest` (rang partagé, retour en jeu, minimum d'une partie lancée par l'admin, phrase de fin),
`MondesEtReglagesTest` (`jeux.spleef` du fichier livré et valeurs abîmées), `PresenceTest` (qui une partie peut
toucher : les 64 combinaisons ; deux parties, il quitte la première, rejoint la deuxième puis rentre en survie : plus
aucune partie ne le compte ; une partie nettoyée ne compte jamais), `EspacesTest` (« de la survie », « des
mini-jeux »).

Vérifié le 29/11/2026 avec le plugin 2.2.0 et le Spleef (Paper 26.3 build 264, Simple Voice Chat 2.6.27, GravesX
2026.4.9.3), sur un serveur **neuf** et en une seule série : les scénarios de la fondation `minijeux-banc.js tout`
(B1 à B12 : 119/119 ; B12 : LEQG à 2,5 % du thread principal, TPS 19,9, 50 arènes créées et supprimées, mémoire 632 →
762 Mo), puis `spleef-banc.js tout` (S1 à S6 : 116/116).
- **Vrai client** (26.3 + Fabric + Simple Voice Chat, `lang:fr_fr`, op) : boussole → « Spleef » (infobulle :
  description, « Joueurs : 2 à 6 », « Dans la file : 0 (encore 2 joueurs) », « Clic : rejoindre la file ») ; un clic :
  « Tu es dans la file de Spleef. Il manque encore 1 joueur. », pelle qui brille dans le menu, tableau du salon
  « File : Spleef — 1/2 » ; `leqg minijeux lancer spleef` : tour de verre, étage de neige, tableau « Spleef » /
  « Départ dans 8 s », titre « 4 » / « Spleef » ; au départ, pelle en main, tableau « Entraînement : 2:16 » /
  « Blocs cassés : 0 » ; deux blocs cassés d'un clic, une boule de neige lancée : une tranchée de trois blocs, « Blocs
  cassés : 3 » ; l'étage du dessous bien éclairé (lumières invisibles) ; trois étages creusés : titre « Entraînement
  terminé », « Entraînement : tu as tenu 1:11 et cassé 6 blocs de neige. », vue de spectateur au-dessus de la tour ;
  retour au salon. Puis une partie à deux avec un bot ami (qui creuse jusqu'en bas à chaque manche) : titre
  « Manche 1 : LEQGTest ! » / « Manche suivante dans un instant », tableau « Manche 1/3 : terminée » et « Manches
  gagnées : LEQGTest 1, Ami1 0 » ; compte à rebours « 1 » / « Manche 2 sur 3 », l'ami revenu en face sur l'étage du
  haut ; « Spleef : LEQGTest gagne ! », « Tu as cassé 0 bloc de neige et gagné 2 manches. », retour au salon avec
  « Victoires : 1 » ; `/survie` : pioche, pain, bûches, 7 niveaux, position et tableau de survie revenus.
- **Mise à jour 2.1.0 → 2.2.0 rejouée** comme au § 14 du guide Minestrator, avec le pack 2.2.0 final
  (`scripts/build-pack.sh --output …`) : pack 2.1.0 publié, joueur « Ancien » (diamants, pain, émeraude dans le
  coffre de l'Ender, 9 niveaux) ; arrêt, `LEQG.jar` et `leqg-pack.txt` remplacés, démarrage : « minijeux.yml absent :
  fichier par défaut (commenté) recréé », « Salon prêt : … 2 jeux (spleef, essai). », « LEQG 2.2.0 prêt … minijeux. »,
  la ligne `keep_inventory` de GravesX ; `leqg diag` « Tout est en ordre ✔ » (une fois passée la première minute : le
  TPS du démarrage fait un ⚠). Ancien et le vrai client dans la file sans admin (« la partie commence dans 30 s (2
  joueurs) », tableau « File : Spleef — 27 s »), deux manches, puis une autre partie avec un bot ami : « LEQGTest
  gagne ! » en grand avec « Partie terminée » et « Manches gagnées : LEQGTest 2, Ami1 0 » au tableau ; retour en survie
  du vrai client avec son épée ; Ancien en survie : copie NBT **identique** à celle prise à
  sa connexion en 2.2.0, ni pelle ni boule de neige. Seule différence avec la copie prise en 2.1.0 : `XpSeed`
  0 → tirée au sort, la graine d'enchantement d'un joueur qui n'a jamais enchanté, retirée par Minecraft à sa
  reconnexion après le redémarrage (avant tout départ aux mini-jeux).
Captures `s00-*.png` à `s22-*.png` dans le dossier de travail du banc.

Revérifié le 29/11/2026 après la réparation des deux parties en même temps (branche `leqg18/minijeux-r`), sur un
serveur **neuf** et en une seule série : `minijeux-banc.js tout` (B1 à B12, avec `kill -9` et les 9 arrêts brutaux
injectés de B8 : 119/119 ; B12 : LEQG à 1,8 % du thread principal, TPS 19,9, 50 arènes créées et supprimées,
mémoire 657 → 802 Mo), puis `spleef-banc.js tout` (S1 à S9 : 217/217). Console sans « n'est plus dans l'arène » ni
« n'est pas aux mini-jeux avec son coffre ».
- **Vrai client** (`lang:fr_fr`, Xvfb, quatre bots) : il joue la partie 1, la quitte, entre dans la partie 2 et tape
  `/survie` pendant son compte à rebours : la partie 2 démarre sans lui, son inventaire de survie (épée de Léo,
  boîte de Shulker, diamants, pommes dorées…), ses effets et ses 37 niveaux sont là (copie NBT identique, 0
  différence), puis à la « mine » (y 30) il reste en survie, affaires intactes ; éliminé dans une partie 3, il
  plane au-dessus de la tour (y 94,0 pendant 10 s, `mayfly` et `flying` à `1b`) avec « LEQGTest est tombé tout en
  bas. 2 joueurs en vie. » ; au salon : aventure, sans vol ; retour en survie. Captures `m01-*.png` à `m10-*.png`.

Revérifié le 29/11/2026 après la réparation de la reconnexion (progrès et recettes) et des tridents (branche
`leqg18/minijeux-r2`), sur un serveur **neuf** et en une seule série : `minijeux-banc.js tout` (B1 à B12, tridents de
B2 et joueur sans boussole de B6 compris : 137/137 ; B12 : LEQG à 2,2 % du thread principal, TPS 20,0, 50 arènes
créées et supprimées, mémoire relevée sans ramasse-miettes 553 → 1044 Mo), puis `spleef-banc.js tout` (S1 à S10 :
227/227). Console sans « n'est plus dans l'arène », « n'est pas aux mini-jeux avec son coffre » ni « différences
après la remise ». Les nouveaux contrôles lancés sur le plugin **d'avant** (`c155097`) : B2 et B6 23/32, S10 7/10
(le joueur part avec le trident en l'air, qui n'est plus jamais rendu ; `recipes/misc/map` « has_compass » et
`recipes/building_blocks/snow_block`, `recipes/decorations/snow` « has_snowball » gagnés à la reconnexion, avec
`recipeBook.recipes` et `toBeDisplayed` en plus dans la copie NBT).
- **Vrai client** (`lang:fr_fr`, Xvfb) : un joueur qui n'a jamais eu de boussole part au salon (boussole et lit en
  main), le client est tué, puis relancé : « Te revoilà en survie avec toutes tes affaires… », et pendant les 10
  secondes qui suivent, aucun « Nouvelle(s) recette(s) ! » (seulement « Impossible de vérifier les messages ») ;
  `advancements/<uuid>.json` identique, pas de recette de la carte, copie NBT identique (sauf le compteur du Warden
  qui avance tout seul). Trident Loyauté lancé tout droit en l'air vers 4,5 s de la préparation : « Attends que ton
  trident soit revenu. », la barre d'action « ne bouge pas » s'efface, toujours en survie, aucun coffre en cours, le
  trident revient dans la main (et « Une blague tombée à l'eau », le progrès de survie mérité, s'affiche normalement).

## Le BedWars (2.3.0)

`tools/dev/bot/bedwars-banc.js`, sur le même serveur de test que les scénarios B et S (avec `MiniJeuxTest.jar`) :

```bash
cd tools/dev/bot && node bedwars-banc.js 25681 25781 <dossier> ../../../plugin/target/LEQG-*.jar tout   # ou W1 W2 W3
```

La carte à deux équipes est connue d'avance (graine 42, carte imposée `qg`) : Rouge au sud (base en (0, 44)), Bleue
au nord (base en (0, -44)), le dessus des îles à y 64. Depuis la 2.4.1, le lit est au centre de la base, à découvert :
pied en (0, 65, ±44), tête en (0, 65, ±45), point d'apparition en (0,5, ±39,5) (`base(r)` dans le banc calcule les
positions pour des bases à `r` blocs du centre : 44 au QG et au Camping, 68 au Festival). Les bots jouent pour de vrai
quand ils le peuvent (ramasser le fer, ouvrir la boutique d'un clic droit sur le marchand et cliquer dans le menu,
poser de la laine, construire un pont, casser un lit, frapper) ; RCON les place (`tp`), leur donne de quoi payer ou
les jette dans le vide.
- **W1** partie complète Rouge contre Bleue : file, arène, immobiles en survie pendant le compte à rebours, les lits à
  leur place ; au départ l'épée en bois, le casque et le plastron en cuir **à la couleur de l'équipe**
  (`dyed_color`), les règles et les équipes dans le chat ; du fer ramassé à la forge ; la boutique (laine × 16 pour
  4 fer, épée en pierre qui remplace l'épée en bois, armure en mailles refusée tant qu'il manque du fer puis achetée) ;
  laine posée puis cassée, un bloc de la carte qui ne se casse pas, pas de bloc sur le point d'apparition, un pont de
  six blocs au-dessus du vide depuis le bord de l'île ; son propre lit ne se casse pas ; Bleue1 jeté dans le vide :
  spectateur, « Bleue1 est tombé dans le vide. », réapparu 5 s plus tard sur sa base avec son épée en bois ; le lit bleu
  cassé par Rouge1 (les deux moitiés) et « Le lit de l'équipe Bleue a été détruit par Rouge1 ! » ; un coup qui fait
  mal, puis le vide : « Bleue1 a été poussé dans le vide par Rouge1. ÉLIMINATION FINALE ! », « L'équipe Bleue est
  éliminée ! », « BedWars : L'équipe Rouge gagne ! », bilan « Tu as tué 1 joueur (dont 1 élimination finale) et
  cassé 1 lit. » ; retour au salon (la boussole, rien du BedWars), arène supprimée, victoire comptée ; en survie :
  relevé et copie NBT identiques, aucun objet du BedWars, **aucun progrès de survie** (fichier `advancements` identique
  pour les deux, alors que Rouge1 a ramassé du fer et acheté une épée), aucune tombe, plus aucun coffre en cours.
- **W2** entraînement seul : l'intendant (améliorations) ; Forge I payée 2 diamants et annoncée ; au moins 5 fer en
  6 s à la forge ; trois blocs de laine posés, une TNT posée qui s'allume toute seule : la laine casse, **le pavé de
  la carte reste** ; une boule de feu lancée ; l'œuf-pont acheté (1 émeraude) et lancé au-dessus du vide : un pont de
  laine rouge derrière lui ; pas de bloc à plus de 24 blocs au-dessus des îles ; `/qg quitter` : au salon, arène
  supprimée ; survie identique.
- **W3** équipes de deux (`joueurs-par-equipe: 2`, rechargé à chaud) : quatre bots, « Équipe Rouge : Duo1 et Duo3. »,
  « Équipe Bleue : Duo2 et Duo4. » ; un coup entre coéquipiers ne fait rien, entre adversaires si ; Duo2 puis Duo4
  rentrent en survie : « Duo2 abandonne. », « L'équipe Bleue est éliminée ! », « L'équipe Rouge gagne ! » ; les
  gagnants au salon ; les quatre survies identiques.

Pièges vus en construisant le BedWars :
- mineflayer (1.20.4, par ViaVersion) : un clic droit sur une entité doit passer par `activateEntityAt`
  (« interact_at ») ; le simple `activateEntity` n'arrive pas jusqu'à Paper 26.3 (le vrai client envoie les deux) ;
- les files d'attente gardent l'ordre d'arrivée et les équipes en dépendent : les bots rejoignent la file l'un après
  l'autre ;
- `execute if items entity … container.*` répond « Test passed. Count: N » (avec une majuscule) ;
- en difficulté paisible, la vie et la faim remontent toutes seules entre le relevé et le départ : le banc remet la
  difficulté normale ;
- une explosion (TNT du BedWars) pose `last_explosion_impact_pos` sur le joueur ; Paper ne permet ni de le lire ni de
  l'effacer, il revient donc en survie, et Minecraft l'efface tout seul à la chute suivante : `minijeux-nbt.py` le
  range avec les champs « impulse » qui bougent seuls ;
- dans une carte dessinée par le code, les blocs à contenu (lits, bannières, coffres, balises, feux de camp) sont
  reposés par le monde une fois l'arène chargée (`Jeu.preparer`) : leur contenu est créé, la balise trouve sa
  pyramide et allume son faisceau ;
- Minecraft dessine les rayures de la bordure du monde dès qu'on en est à moins de la distance d'affichage (huit
  chunks dans l'arène, 128 blocs) : avec une bordure juste autour des îles, le ciel était rayé de partout. La bordure
  du BedWars est donc 128 blocs au-delà de la limite de construction (`BedWars.MARGE_BORDURE`) ;
- l'icône d'un rayon de la boutique (pioche, épée, potion) montrait les « points d'attaque » de Minecraft dans son
  infobulle : elle cache ces composants comme les articles.

Tests JUnit : `BedWarsLogiqueTest` (boutique : prix, verdicts, outils niveau par niveau, ce qu'on garde ;
générateurs : rythmes, niveaux, calendrier, minuterie ; répartition ; améliorations ; vies : réapparition,
élimination finale, abandon, lits détruits, entraînement ; résultat d'équipe ; terrain : hauteurs, zones, bord, blocs
posés), `CarteQGTest` (chaque état est un vrai bloc ; autant de bases que d'équipes, toutes à la même distance du
centre et de leurs diamants ; on apparaît sur le sol, libre ; le lit dans son alcôve, ouvert devant, couvert dessus ;
« QG » entier sur les quatre faces, le Q à gauche, du verre devant chaque lettre, un bloc de ciel autour, rien qui
dépasse de l'écran ; une allée sans obstacle vers chaque base et chaque île aux diamants, de 1 à 6 équipes ; poteaux
sans bras accroché aux plantes et sans plante collée ; faîte coiffé d'une dalle, feux de cheminée sans signal, au fond
d'une couronne de murets ; pas d'auvent bleu ciel ; l'améthyste en poches ; balises avec leur pyramide et le ciel
libre ; la carte dans la bordure ; les îles ne se touchent pas, de 1 à 6 équipes ; chaque joueur sur la base de son
équipe ; même graine, même carte ; clôtures et vitres liées ; états tournés par le repère), `ToileTest` (une clôture
ne s'accroche ni aux plantes ni aux blocs fins, mais aux blocs pleins même quand leur nom ressemble à celui d'un bloc
fin ; les murets se lient comme dans Minecraft), `MondesEtReglagesTest` (`jeux.bedwars` livré et abîmé), `ConfigUpdatesTest` (minijeux.yml de la 2.2.0 jamais
modifié : remplacé par celui de la 2.3.0).

Avec un vrai client 26.3 en français (Xvfb, `portablemc`, comme plus haut), contre un bot : la boutique (rangée des
rayons, prix en fer, or, diamants ou émeraudes dans les infobulles, achat de laine, d'armure et d'épée, « Acheté : … »
sous le menu), le tableau de droite, le compte à rebours et le départ, le lit bleu cassé (« Le lit de l'équipe Bleue a
été détruit par … ! » dans le chat, « Lits 1 » au tableau), « … est tombé dans le vide. ÉLIMINATION FINALE ! » et le
titre « L'équipe Rouge gagne ! » ; la carte photographiée au crépuscule (l'heure par défaut), de jour et de nuit, vue
du ciel et à hauteur de joueur (QG de chaque équipe, tour centrale « QG » avec son faisceau, relais de diamants,
dessous des îles), et la carte à six équipes (vue du ciel, de dessus, depuis une base) : ciel sans rayures,
infobulles des rayons sans « points d'attaque ».

Résultats sur le banc (29/11/2026, Paper 26.3 build 264) : W1-W3 93/93, B1-B12 137/137, S1-S10 227/227 sur un serveur
neuf, puis W1-W3 de nouveau avec le plugin final (93/93).

## Le BedWars : lit à découvert et trois cartes (2.4.1)

Même banc (`bedwars-banc.js`, sur le serveur des scénarios B avec `MiniJeuxTest.jar`), adapté et complété :
- **W1** vérifie en plus que les deux lits sont **au centre de leur base, à découvert** (aucun bloc dans les 8 voisins
  de chaque moitié, au niveau du lit et sur deux blocs au-dessus), qu'on **protège son lit** (laine posée à côté, puis
  sur le lit par un **clic droit sur le lit lui-même, sans s'accroupir** : une laine en moins dans la main) ; les
  autres contrôles suivent les nouvelles positions ;
- **W4** les trois cartes, imposées par l'admin (`leqg minijeux lancer bedwars 4242 qg|camping|grande`, deux bots) :
  carte dessinée en arrière-plan et arène créée en moins de 3 s (ligne du journal), « BedWars : carte Le Camping
  (2 bases). », la règle du lit à découvert annoncée, le joueur sur son point d'apparition, les deux lits au centre
  et à découvert, le générateur d'émeraudes du centre, le lit bleu cassé, élimination finale, « L'équipe Rouge
  gagne ! », retour au salon, arène supprimée ; à la fin, survie identique (relevé et copie NBT) ;
- **W5** 16 bots (`W5_BOTS=n` pour moins ; en dessous de 16, l'admin lance) : la file pleine raccourcit le départ,
  **personne ne vote** et la grande carte est choisie toute seule (« carte Le Festival (8 bases) »), huit équipes de
  deux dans l'ordre de la file (Rouge : Fest1 et Fest9… Blanche : Fest8 et Fest16), temps de dessin et de création,
  `tps` et `mspt` juste après le départ, les huit lits au centre de leur base et à découvert, puis quatorze bots
  rentrent en survie (abandon) : sept équipes éliminées, « L'équipe Rouge gagne ! », tout le monde en survie, aucun
  coffre en cours.

Tests JUnit : `CartesBedWarsTest` (les trois cartes, de 1 base à leur maximum : chaque état est un vrai bloc ; **le lit
au centre de l'île de la base, à plat, rien dans ses 8 voisins ni au-dessus jusqu'à 30 blocs, trois blocs libres et
constructibles tout autour** (aucune zone protégée), l'apparition, la forge et les étals hors de cette zone et sur du
solide, l'apparition protégée et devant le lit ; générateurs posés, protégés, en nombre (une île aux diamants par
base ; émeraudes : 1 ou 2 au centre, plus les buvettes du Festival), bases à égale distance du centre et de leurs
diamants ; sur la grande carte à 8 bases : 8 diamants chacun entre deux bases voisines, 6 émeraudes, une buvette
aussi proche de chaque base, 16 joueurs = deux par base ; îles qui ne se touchent pas et carte dans la bordure,
chunks chargés ; une allée libre du centre vers chaque base (Camping, Festival) ; décors propres à chaque carte
(étang, portes des caravanes, feux de camp, sapins ; enceintes, « LEQG » lumineux, chapiteaux des 8 couleurs) ; même
graine, même carte ; la grande carte dessinée en moins de 4 s ; choix de la carte (tirage QG ou Camping selon la
graine, QG au-delà de 4 équipes, grande carte dès 7 joueurs, vote ou admin devant, carte imposée sans vote) ;
dépouillement du vote (égalité tirée au sort selon la graine) ; équipes selon la carte (16 joueurs : 8 × 2 au
Festival, 4 × 4 au Camping)), `BedWarsLogiqueTest` (répartition : des équipes qui grossissent quand il y a plus de
joueurs que de bases, Cyan et Blanche), `CarteQGTest` (la maison derrière la cour, porte fermée), `MondesEtReglagesTest`
(`carte`, `grande-carte-a-partir-de`, `vote-de-la-carte` livrés et abîmés), `ConfigUpdatesTest` (minijeux.yml de la
2.4.0 jamais modifié : remplacé).

Avec un vrai client 26.3 (Xvfb `:79`, `lang:fr_fr`, « Non » au pack de ressources) : les trois cartes vues du ciel et
depuis une base (le lit au milieu de la cour sur son tapis de couleur, la maison, la caravane ou le chapiteau
derrière), le centre de chacune (tour « QG » ; kiosque, mirador et étang ; scène sous le portique « LEQG », boule à
facettes, buvettes) ; le **vote** dans le menu de la boussole (rangée du haut : les trois cartes et « Pas de
préférence », infobulles, « LEQGTest vote pour la carte Le Camping (1 voix). », puis au départ « Carte choisie au
vote : Le Camping (1 voix). » et « BedWars : carte Le Camping (3 bases). » à 9 joueurs) ; un clic droit sur le lit,
laine en main, pose la laine dessus (sans s'accroupir), et contre le sol devant le lit.

Pièges : Paper ne pose **rien** quand l'usage du bloc cliqué est refusé (`setUseInteractedBlock(DENY)`, ce que fait la
garde des mini-jeux sur les lits), même accroupi et même avec `setUseItemInHand(ALLOW)` : la partie pose elle-même le
bloc contre le lit (`PartieBedWars.poserSurLeLit`, avec un `BlockPlaceEvent` qui passe par les règles du terrain) ;
sans délai après `/minijeux`, un bot n'est pas encore au salon quand il rejoint la file (le départ demande de ne pas
bouger 5 s) ; le relevé du lit (une centaine de commandes RCON) prend quelques secondes : à faire après les contrôles
du compte à rebours.

**Mise à jour 2.4.0 → 2.4.1 rejouée** (01/12/2026), comme au § 14 du guide Minestrator : le pack 2.4.0 publié
(`git show claude/peaceful-wright-kgx9pd:dist/leqg-server-pack.zip`, SHA-1 `b36ccfa9…`) décompressé, serveur neuf
`--prod` avec son `LEQG.jar`, un joueur « Ancien » (12 diamants, 9 niveaux, vision de nuit infinie sans particules ni
icône) ; `stop` ; `LEQG.jar` et `leqg-pack.txt` du pack 2.4.1 (`scripts/build-pack.sh --skip-build --output …`) ;
démarrage : « minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne
version est gardée dans plugins/LEQG/anciens/minijeux-<date>.yml. », « LEQG 2.4.1 prêt (édition Survie) — modules
actifs : survie, chat, voice, minijeux, loupgarou. », aucun autre fichier remplacé ; `leqg diag` « Tout est en ordre
✔ » ; Ancien reconnecté : diamants, niveaux et vision de nuit intacts ; puis W1 et W4 sur ce serveur mis à jour
(99/99).

**Résultats de la 2.4.1 (01/12/2026, Paper 26.3 build 264)** : JUnit 620 ; W1-W5 157/157 sur un serveur neuf avec le plugin final
(W5 à 16 bots : carte dessinée en arrière-plan en 55 ms, arène créée en 20 ms, TPS 20,0 sur la dernière minute,
2,7 ms par tick en moyenne et 33,5 ms au plus sur les 5 secondes après le départ) ; B1-B12 137/137 (B1-B6 puis B7-B12) ; mise à
jour 2.4.0 → 2.4.1 puis W1 + W4 99/99.

### Sceptique de la 2.4.1 (`tools/dev/bot/sceptique-241.js`)

Il essaie de casser le BedWars 2.4.1, et surtout la survie à travers lui. Rien n'y est réparé : un ÉCHEC est un
problème à rapporter. Les victimes partent avec une survie (les « riches » **depuis le Nether**, avec `mjtest
remplir`) ; au retour, à la reconnexion ou au redémarrage, on vérifie :
- le monde de survie, le relevé, la **copie NBT complète** et `mjtest infos` identiques ;
- les **progrès et recettes** identiques ;
- aucun objet des jeux, plus aucun coffre en cours, aucune tombe.

Trois sous-commandes ont été ajoutées à `MiniJeuxTest.jar` pour ce banc :
- `mjtest objets <joueur>` : les objets au sol du monde du joueur, avec leur type, leur nombre et leur position ;
- `mjtest mondes` : les mondes chargés et leurs chunks ;
- `mjtest memoire` : le tas Java après un ramasse-miettes.

Les scénarios (le détail est en tête du fichier) :
- **X1, le lit à découvert** :
  - son équipe ne casse ni le pied ni la tête du lit ;
  - le lit entouré de 8 laines, dont 2 posées dessus par un clic droit sur le lit ;
  - la TNT ennemie souffle la laine mais pas le lit, et rien n'est annoncé ;
  - un lit couvert cassé « à travers » la laine, comme avec un client trafiqué : refusé (« Ce lit est entièrement
    couvert : casse d'abord un bloc autour. »), rien d'annoncé ;
  - l'ennemi creuse la laine puis casse le lit, annoncé une seule fois ;
  - le sol sous le lit ne se casse pas ;
  - élimination finale et victoire.
- **X2, la grande carte à 12 bots**, lancée par l'admin sans carte :
  - temps de dessin et de création, TPS et ms par tick, tas Java avant, pendant et après la partie ;
  - après 75 s, les objets des générateurs : pas de générateur en double, plafonds respectés, aucun objet dans le vide ou
    hors de l'arène, chacun posé sur un bloc ;
  - à la fin : arène déchargée et supprimée du disque, aucun bloc de la carte au salon ni dans la survie, les 12 joueurs
    identiques à avant.
- **X3, le changement de carte** :
  - deux parties en même temps, l'une au Camping, l'autre au Festival ;
  - puis Le QG pour la même paire : nouvelle arène, sans la laine de la partie d'avant ;
  - `carte: grande` dans `minijeux.yml` suivi de `leqg reload` ;
  - l'admin qui lance avec une file vide : refusé (« Personne n'attend dans la file de BedWars : rien à lancer. »),
    aucune arène créée.
- **X4, les déconnexions** :
  - un joueur expulsé pendant le dessin de la grande carte ;
  - un joueur qui se déconnecte en pleine partie avec du fer, puis revient ;
  - une reconnexion suivie de `/minijeux` : le joueur ne rentre pas dans la partie ;
  - le dernier joueur présent gagne.
- **X5, `leqg reload` pendant une partie** :
  - réglages changés en pleine partie (réapparition, joueurs max, carte, lits détruits), puis un fichier illisible : la
    partie continue (forge, réapparition, lit cassé, victoire) ;
  - la réponse au `leqg reload` du fichier illisible le dit tout de suite (« Configuration rechargée, mais un fichier
    a un problème : », le fichier et la ligne fautive) ;
  - un reload pendant le dessin de la carte ;
  - aucune erreur dans la console.
- **X6, `stop` en pleine partie du Festival** (laine, TNT, perle en vol), puis redémarrage : l'arène est fermée, la
  survie est rendue, y compris au Nether.
- **MAJ, mise à jour 2.4.0 → 2.4.1** sur un serveur neuf démarré avec le `LEQG.jar` du pack 2.4.0 publié :
  - l'admin a modifié `minijeux.yml` (joueurs max du BedWars, une note) ;
  - au démarrage en 2.4.1, le fichier doit rester identique octet pour octet, avant et après des parties et des reloads ;
  - le modèle est posé dans `modeles/minijeux.yml`, et la console comme `leqg diag` l'expliquent ;
  - des parties en carte automatique et sur la grande carte imposée marchent avec l'ancien fichier.

```bash
export LEQG_TEST_CACHE=<cache> LEQG_TEST_XMX=4G
bash tools/dev/bot/minijeux-test/build.sh /tmp/mjtest
mkdir -p <dossier>/plugins && cp /tmp/mjtest/MiniJeuxTest.jar <dossier>/plugins/
tools/dev/start-test-server.sh <dossier> 25731 25831 plugin/target/LEQG-2.4.1.jar --prod
cd tools/dev/bot && node sceptique-241.js 25731 25831 <dossier> ../../../plugin/target/LEQG-2.4.1.jar tout   # ou X1 X2 …
# MAJ : serveur NEUF démarré avec le LEQG.jar du pack 2.4.0, puis
node sceptique-241.js 25732 25832 <dossier-maj> ../../../plugin/target/LEQG-2.4.1.jar MAJ
```

Pièges du banc :
- un joueur tout neuf a `XpSeed` (la graine d'enchantement) à 0 en mémoire jusqu'à ce que Minecraft relise son fichier
  sur le disque, puis une graine tirée au hasard. C'est le cas aussi sans les mini-jeux, après une simple
  reconnexion ; les comparaisons après une déconnexion ignorent donc `XpSeed` et `LEAVE_GAME`.
- un `stop` en pleine partie ramène les joueurs en survie et ferme l'arène pendant l'arrêt. Au redémarrage, il ne
  reste donc plus d'arène à supprimer.

**Résultats (01/12/2026, Paper 26.3 build 264)** :

| Scénarios | Résultat |
|---|---|
| X1 | 30/31 |
| X2 | 113/113 |
| X3 + X4 | 100/100 |
| X5 | 27/27 |
| X6 | 21/21 |
| MAJ | 28/28 |

- **Le seul échec (X1)** : un lit entouré de laine se casse sans creuser la laine, si un client trafiqué vise le lit
  directement. Le serveur ne vérifie pas que le lit est visible, comme dans Minecraft de base.
- **X2** : 12 joueurs donnent **6 bases** au Festival, pas 8. Carte dessinée en 75 ms, arène créée en 39 ms, TPS 19,9
  puis 20,0. Un pic de 370 ms sur un tick au moment de la création. Le tas Java passe de 514 Mo avant à 557 Mo
  pendant, puis 499 Mo après.

**Réparations, puis bilan (01/12/2026, Paper 26.3 build 264, plugin final, chaque banc sur un serveur neuf)** :
- **Lit couvert** : `PartieBedWars.casser` refuse de casser un lit dont toutes les faces des deux moitiés touchent
  une face pleine (`LitCouvert`, avec `BlockData.isFaceSturdy(face, FULL)` : laine, bois, verre… ; une dalle ou une
  échelle laissent le lit visible). Il suffit de creuser un bloc pour pouvoir le casser. Un client trafiqué peut
  encore viser le lit à travers un bloc quand une autre face est ouverte (comme dans Minecraft de base). JUnit
  `LitCouvertTest`.
- **File vide** : `leqg minijeux lancer <jeu>` refuse quand personne n'attend dans la file (le jeu d'essai, réservé
  aux tests, se lance toujours vide : B12 en a besoin). JUnit `CadreDesJeuxTest.lancerSansPersonneDansLaFileRefuse`.
- **Reload** : la réponse de `leqg reload` liste les fichiers en erreur (syntaxe YAML, illisible, pas en UTF-8).
  JUnit `CommandesNoyauTest.reloadSignaleLesFichiersEnErreur`.
- **Carte voulue par graine** : la carte du vote ou de l'admin n'est plus retenue par graine dans `BedWars` ; son
  identifiant est passé au dessin (`TypeDeJeu.dessin(graine, joueurs, carte)`). Deux lancements avec la même graine
  gardent chacun leur carte. JUnit `CartesBedWarsTest`.
- **Pas changé** : 12 joueurs donnent 6 bases au Festival (6 équipes de deux, maintenant écrit dans `ADMIN.md`) ; une
  partie commencée garde les réglages de son lancement après un `leqg reload` (écrit dans `ADMIN.md`) ; le pic d'un
  tick à la création de la grande carte (à surveiller sur Minestrator).

Le `LEQG.jar` 2.4.0 des deux mises à jour est celui du pack publié (`b36ccfa9…`, jar `9f965330…`).

| Banc (jar final) | Résultat |
|---|---|
| JUnit | 626 |
| `sceptique-241.js tout` (X1 à X6 à la suite) | 298/298 (X1 34, X2 113, X3 51, X4 11, X5 28, X6 21) |
| `sceptique-241.js MAJ` (2.4.0 → 2.4.1, `minijeux.yml` modifié) | 28/28 |
| `bedwars-banc.js tout` (W1-W5, 16 bots) | 157/157 |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.4.0 → 2.4.1, `minijeux.yml` jamais modifié | « minijeux.yml mis à jour … (tu ne l'avais pas modifié) », ancienne version dans `anciens/`, fichier identique à celui de la 2.4.1, « LEQG 2.4.1 prêt », `leqg diag` sans erreur (seul avertissement : le TPS juste après le démarrage) |

## Le Build Battle (2.3.0)

`tools/dev/bot/buildbattle-banc.js`, sur le même serveur de test que les scénarios B et S (avec `MiniJeuxTest.jar`) ;
il raccourcit lui-même les temps dans `plugins/LEQG/minijeux.yml` (construction 60 s, vote du thème 6 s, vote 10 s,
puis `leqg reload`) et redémarre le serveur pour BB5 :

```bash
cd tools/dev/bot && node buildbattle-banc.js 25681 25781 <dossier> ../../../plugin/target/LEQG-<version>.jar tout   # ou BB1 BB3 …
```

Les bots (protocole 1.20.4 par ViaVersion) jouent en **créatif pour de vrai** : `bot.placeBlock` et `bot.dig` sur leur
parcelle et sur sa bordure, `bot.creative.setInventorySlot` pour les objets interdits (le serveur annule
`InventoryCreativeEvent`), `bot.activateBlock` avec un œuf, `bot.setQuickBarSlot` + `activateItem` pour les papiers du
thème et les blocs de vote. La parcelle de chaque bot se lit à son arrivée (le milieu de sa parcelle). Avant chaque
scénario, un relevé (`mjtest etat`) et une copie NBT ; au retour, les deux sont comparés, et on vérifie qu'aucun objet
du créatif (pierre, œufs, étoile, papiers, blocs de vote…) n'est en survie et que le joueur n'est plus en créatif.
- **BB1** partie à trois bots (51 contrôles) : arène `leqg:partie_buildbattle_<n>`, **aucun état de bloc inconnu** dans
  la carte (le journal le dirait), aventure à l'arrivée, une parcelle chacun ; vote du thème (le thème choisi est celui
  du papier du milieu, voté par tous) ; créatif et étoile ; un bloc posé puis cassé chez soi ; poser et casser sur la
  bordure refusés (« Tu ne peux construire que sur ta parcelle ») ; en marchant vers le vide, retenu au bord de sa zone
  ; TNT, œuf de zombie et perle refusés par l'inventaire créatif, planches acceptées ; œuf de vache → une vache **sans
  IA**, œuf de zombie → rien ; eau posée au bord : elle s'étale dans la parcelle, jamais dehors ; un objet jeté
  disparaît ; vote : chacun note les deux autres parcelles et jamais la sienne, la règle est annoncée, aucun nom de
  bâtisseur pendant le vote ; notes 6, 1 et 4 → « 1re Bati2 — 10 points », « 2e Bati3 — 7 points », « 3e Bati1 — 5
  points », Bati2 sur la plus haute marche (y 104), « Build Battle : Bati2 gagne ! », bilans exacts (« Ta construction :
  10 points, 1re place sur 3. Tes notes : 1 « Très bien », 1 « Légendaire ». ») ; salon (boussole, aventure, rien du
  créatif), arène supprimée, victoire comptée ; `/survie` : survie identique pour les trois.
- **BB2** entraînement seul : « Il manque encore 1 joueur. », `leqg minijeux lancer buildbattle`, thème, un bloc posé,
  on note sa propre construction (« Superbe ») : « 1re Seul1 — 5 points (parcelle 1) », « Build Battle : Entraînement
  terminé. », « Entraînement sur « … » : tu l'as notée « Superbe » (5 points). », salon, survie identique.
- **BB3** abandons en pleine construction, en créatif avec de la pierre et des œufs en main : `/survie` (survie
  identique, « Fuite1 abandonne »), puis une déconnexion : « tous les autres sont partis », « Fuite3 gagne ! » ; à la
  reconnexion, survie identique ; le gagnant revient au salon sans rien du créatif ; arène supprimée.
- **BB4** `entites-max: 2` à chaud et égalité : quatre œufs de vache → 2 vaches (« Ta parcelle a déjà 2 créatures… ») ;
  les deux se donnent « Superbe » : « 1re Egal1 — 5 points », « 1re Egal2 — 5 points », « Égalité entre … ! ».
- **BB5** `save-all flush` puis `kill -9` en pleine construction, de la pierre, un établi, des œufs et des blocs de
  diamant dans l'inventaire créatif : au redémarrage, l'arène restée est supprimée, la survie est rendue à la
  connexion, identique, **aucun progrès ni recette** gagné grâce aux objets du créatif (`advancements/<uuid>.json`
  identique), plus aucun coffre en cours.

Tests JUnit : `CarteQGTest` (une parcelle par joueur sur l'anneau de 6 ou 8, réparties régulièrement ; **rien au-dessus
du sol des parcelles** jusqu'au plafond et la marge ; sol plein, île dessous ; bordure et lanternes ; sol plein à 5
pas autour de chaque parcelle, pour plusieurs graines (voir l'eau ci-dessous) ; parcelles
éloignées les unes des autres et du QG ; votants devant la parcelle, tournés vers elle, devant tourné vers le QG ;
podium et public sur des blocs pleins avec de la place (marches d'or, de béton blanc et de cuivre, plus de bloc de
fer, 1, 2 et 3 points lumineux, deux lampadaires) ; QG (pignon, œil-de-bœuf, balcon, cheminée sans feu de camp),
talkie (« QG » en pixels allumés, voyant vert), parabole creuse, enseigne lisible des deux côtés, cerisiers, nuages ;
**rien ne passe devant les lettres** : depuis la place et le point des spectateurs, un rayon vers le centre et les
quatre coins de chaque bloc des lettres ne touche aucun bloc, pour 1, 6 et 8 joueurs (la cheminée et sa fumée, le mât
à son ancienne place ou le pignon trop haut le font échouer) ; le ciel de l'enseigne (12 étoiles au plus, aucune ni
aucun nuage à moins d'un bloc d'une lettre, nuages en bas, ombre portée, queue du Q sous la ligne de base et à droite
de la boucle) ; pylônes de chêne noir sur l'île, cinq projecteurs, deux poutres sur le toit ; 6 fleurs de spores au
plus, toutes sous l'île du QG ; coins des îles des parcelles arrondis du côté du QG, lianes et mousse de la lèvre,
nuages en boules (gris clair dessous, neige dessus), plus de pas japonais entre les îles ; chaque bloc existe ; carte
dessinée en moins de 3 s, la même graine donne la même carte ; vitres reliées),
`BuildBattleTest` (bornes et zone, retour doux au bord, points, changement d'avis, pas de note pour soi, « Bien » par
défaut, votes d'un parti retirés, égalités 1-1-3, seul, thèmes tirés sans les récents, vote du thème et égalités,
lecture de la liste, objets et créatures interdits — chaque œuf d'apparition connu —, règles, textes, menu),
`MaquetteTest` (poser, lire, sections, barrières, vitres et murets reliés, blocs pleins, états, police — le Q en 7 de
large, sa queue en biais —, bruit, île, île avec lèvre et sans fleur de spores, forme `arrondie` pleine jusqu'à son
demi-côté et lobée d'un seul côté, nuage en boules à fond plat),
`MondesEtReglagesTest` (`jeux.buildbattle` livré et abîmé), `ConfigUpdatesTest` (minijeux.yml de la 2.2.0 jamais
modifié → remplacé par celui de la 2.3.0).

**Vrai client** (26.3 + Fabric + Simple Voice Chat, `lang:fr_fr`, 1920 × 1080, Xvfb, op ; captures dans le dossier de
travail du banc) : boussole → « Build Battle » (infobulle : « Un thème, 5 min en créatif sur ton île… », « Joueurs : 2
à 6 ») → file → `leqg minijeux lancer buildbattle` ; arrivée au milieu de la parcelle, face à l'île du QG ; titre « Vote
du thème », trois papiers, clic droit : « Tu votes pour « Champignon géant » », le papier brille, le tableau compte les
voix ; titre du thème en dégradé, créatif, barre de boss « Thème : … — 2:29 » (rouge sous 30 s), tableau
« Construction », « Ta parcelle : n° 1 » ; un bloc posé à la main ; l'étoile ouvre « Ma parcelle » : sol « Mousse »
et « Planches de cerisier » posés sur toute la parcelle, biome « Cerisaie », heure « Coucher du soleil » puis « Nuit
étoilée » (le ciel change pour le bâtisseur) ; au vote, la parcelle vue de devant, **à l'heure choisie par son
bâtisseur**, six blocs de couleur dans la barre, « ✔ Légendaire », « Tout le monde a voté ! », tableau « Ton vote :
Légendaire » ; résultats au coucher du soleil devant le podium, le QG et l'enseigne allumée, feux d'artifice lilas et
bleu ciel, « Entraînement terminé », « Ta construction : 6 points », « Résultats du Build Battle (thème : « … ») »,
« 1re LEQGTest — 6 points (parcelle 1) » ; retour au salon (heure normale), puis `/survie` : « Te revoilà en survie
avec toutes tes affaires », mode survie, arène supprimée. La carte, regardée en spectateur (`gamemode spectator` par
RCON : le jeu ne retient pas les spectateurs) de jour, au crépuscule et de nuit (`mjtest heure <joueur> <ticks>`) : vue
aérienne, place, parcelle depuis le point des votants, îles et dessous.

**Retouches de la carte** (revue du directeur artistique, 29/11/2026), regardées dans le vrai client (« fancy »,
distance d'affichage 10) : depuis le public des résultats au crépuscule, « LEQG » se lit avec un vrai Q, rien ne
passe devant les lettres (plus de fumée), l'ombre portée et les nuages festonnés comme sur l'icône ; le pignon et le
balcon au-dessus de la porte ; le talkie affiche « QG » en vert lisible de loin ; la parabole se lit comme une
parabole ; vue aérienne de jour et au crépuscule (îles des parcelles arrondies et lobées, lianes, nuages en boules) ;
l'enseigne de nuit (passerelle, projecteurs, pylônes, poutres sur le toit) ; le dessous de l'île du QG ; une partie
entière jusqu'au podium (« Entraînement terminé »). Journal : « carte dessinée en arrière-plan en … ms, arène créée en
… ms ». Pour itérer vite sans serveur, un aperçu hors jeu : vider la maquette (`CarteQG.pour` puis
`Maquette.pourChaque`) et la dessiner en vue isométrique ou de face (couleurs moyennes des textures du jeu).

Pièges vus en construisant le Build Battle :
- en 26.3, `time set` (même avec `execute in <arène>`) règle **l'horloge `minecraft:overworld`**, pas l'heure de
  l'arène : pour une capture au crépuscule, `mjtest heure <joueur> 12900` (heure propre au joueur) ; le jeu, lui,
  n'utilise que l'heure propre à chaque joueur ;
- la bordure du monde se voit (un mur bleuté, et un voile rouge au-delà) dès qu'elle est à portée d'affichage : celle
  des arènes du Build Battle est à ±600 blocs, les joueurs étant gardés par le jeu ;
- un bloc sans ciel au-dessus (nuages sous une île) est tout noir : la mer de nuages évite le dessous des îles ;
- `generateSurface` pose les blocs tels quels, sans mise à jour : les barrières, vitres et murets doivent être reliés
  par la maquette (`Maquette.relier`), les feuilles posées persistantes, les lanternes suspendues dites suspendues ;
- l'eau cherche une pente à 4 blocs au plus et ne coule que vers elle : avec un rebord d'herbe trop étroit autour de
  la bordure, l'eau posée au bord d'une parcelle ne coulait que vers le vide (arrêtée au bord par le jeu) et restait
  un bloc seul, selon la graine de la partie (vu par BB1 dans la série finale) ; le rebord fait maintenant au moins
  3 blocs (`CarteQG.REBORD`), vérifié par un test sur plusieurs graines ;
- RCON renvoie d'abord la commande tapée (« > mjtest bloc … ») : chercher la réponse en début de ligne
  (`/^bloc (\S+)/m`) ;
- `Material` et `EntityType` se lisent dans les tests sans serveur, mais pas `Biome` ni les registres : le menu garde
  la clé du biome (« cherry_grove ») et la lit dans le registre au clic ;
- un client réel resté aux mini-jeux quand on l'arrête garde son coffre de survie en cours jusqu'à sa reconnexion :
  le banc ne compte que les coffres de ses propres bots ;
- vu d'en bas (le public des résultats, les yeux à 1,6 bloc du sol), tout ce qui est entre la place et l'enseigne
  « monte » sur elle : la fumée d'un feu de camp sur la cheminée traversait le Q (« LEOG »), le mât à x −14 cachait
  le L depuis le point des spectateurs, la dalle sur le faîtage du pignon dépassait sur le bas du panneau. Le test
  `rienNePasseDevantLesLettres` lance des rayons vers chaque bloc des lettres ;
- sur l'écran du talkie, des lettres sombres sur un fond allumé se lisent à l'envers de loin (« 9r » au lieu de
  « QG ») : ce sont les pixels allumés qui dessinent la forme, il faut donc allumer les lettres ;
- `polished_andesite_wall` et `polished_blackstone_trapdoor` n'existent pas (le serveur les remplacerait) : le test
  `tousLesBlocsExistent` les attrape ;
- RCON ne reçoit les messages que pendant la commande : avec la carte dessinée en arrière-plan, « Partie … lancée »
  arrive plus tard et ne se lit que dans le journal du serveur (les bancs attendent l'arène, pas ce message).

## Contre-vérification de la 2.3.0 et couleurs de la barre de repérage

- `tools/dev/bot/sceptique-230.js` (en-tête : scénarios N1-N6 pour le Build Battle, W4-W5 pour le BedWars, MAJ pour la
  mise à jour 2.2.1 → 2.3.0) : chaque victime part avec une survie riche, souvent **depuis le Nether** ; copie NBT,
  progrès et relevé identiques au retour. Trouvé et réparé : le point d'entrée au Nether (`entered_nether_pos`,
  progrès « Bulle subspatiale ») revenait avec des coordonnées de l'arène (`EntreeNether`, gardé au départ et rendu) ;
  au Build Battle, le gagnant qui partait pendant les résultats faisait gagner l'autre « par forfait »
  (`PartieBuildBattle.gagneParForfait`). Série finale : **331/331** ; B1-B12, S1-S10, W1-W3, BB1-BB5 aussi rejoués.
- `tools/dev/bot/couleurs-repere.js` (serveur neuf, Coul2 op) : couleurs différentes, « ● Pseudo » dans Tab, `/couleur`
  (légende, couleur prise refusée, changement), nom normal aux mini-jeux puis de retour, couleur gardée à la
  reconnexion (`data.yml` `couleurs-repere`), point de la barre (`locator_bar_icon`), aucun « Waypoint color… » chez
  l'admin : **15/15**.

## Le Loup-Garou en temps réel (2.4.0)

Conception : `docs/dev/LOUP-GAROU.md` (les sections 0 bis et 0 ter font foi). Module `fr.leqg.loupgarou`, réglages
`plugins/LEQG/loupgarou.yml`, lieux dans `data.yml` (`modules.loupgarou`), partie dans
`plugins/LEQG/loupgarou/partie.yml` (écriture atomique, `.bak`, archive dans `loupgarou/historique/`).

**Hors jeu (JUnit, `fr.leqg.loupgarou`)** : le cœur pur (`coeur/`) : compositions des modes simple, normal et max de
4 à 12 joueurs (dont les choix du propriétaire à 6 et 7), validation (parties sans simple villageois permises),
horloge (phases, rattrapage d'un saut en avant ou en arrière, aucune résolution sautée), aube dans l'ordre officiel
(Salvateur, griffe, Ancien, Petite Fille prise sur le fait, potions), chaînes de morts (chagrin, tir du Chasseur,
successeur du Maire, Bouc), vote (présents seulement, Maire ×2, blanc, égalités : Bouc, Maire, second tour, Idiot),
victoire, sérialisation de la partie, `PartieStore` (fichier abîmé → `.bak`, les deux abîmés → mis de côté), lieux
(écarts, entrée, mairie, voisins, directions), `loupgarou.yml` livré = valeurs du code, textes sans « (s) ».

**Banc LG1 — préparation** (`tools/dev/bot/lg1-preparation.js`, 6 bots, aucun op, serveur neuf) :
```bash
LEQG_TEST_CACHE=<cache> tools/dev/start-test-server.sh <dossier> 25691 25791 plugin/target/LEQG-2.4.0.jar --fresh --prod
cd tools/dev/bot && PORT=25691 RCON=25791 node lg1-preparation.js <dossier>
```
Ce qu'il vérifie (52 contrôles) : `/maison` refusée hors de la Surface, `/entree` avant `/maison`, maison trop près
d'une autre, entrée trop loin, mairie posée par un joueur et non déplaçable par un autre ; `/lg creer` (annonce à
tous, menu de préparation, une seule partie), refus de rejoindre (sans maison, depuis les mini-jeux, deux fois) ;
refus de lancer avec le bon message (moins de 4 joueurs, pas l'organisateur, inscrit déconnecté, entrée manquante avec
le pseudo) ; `/lg maisons`, `/lg etat` ; lancement le matin : chacun reçoit **une seule carte, la sienne** (titre
privé « Tu es… »), la composition Normal à 6 du propriétaire, les bons objets (griffes et deux radios pour le loup,
potions pour la Sorcière, longue-vue, radio du village seule pour un villageois), **aucun rôle dans `latest.log`**
avant la fin, `partie.yml` écrit ; `/lg role` ; maison verrouillée ; `/lg quitter` d'un vivant (carte retournée à
tous, objets rendus) ; fin par `leqg lg arreter` (cartes retournées, objets retirés, rôles écrits dans le journal à ce
moment-là seulement, partie archivée) ; un joueur hors ligne à la fin perd ses objets du jeu à sa reconnexion ;
lancement l'après-midi : rôles **au lever du soleil** (`time add`), composition Simple à 6, inventaire plein → objets
en attente avec un message, puis donnés dès qu'une case se libère ; `leqg lg etat` et `leqg diag`.

Pièges du banc : les bots doivent rester près du point d'apparition (une téléportation lointaine avec
`positioned over` vers un tronçon non chargé échoue, puis le bot se désynchronise) ; le banc place la mairie au point
d'apparition et les maisons à 40 blocs autour. Les messages « Chunk size is 76 but only 46 was read … explosion »
de mineflayer sont sans effet (paquet mal traduit par ViaBackwards).

**Bancs LG2 à LG5 — cacher, protéger, jouer** (`tools/dev/bot/lg2-survie-intacte.js`, `lg3-protections.js`,
`lg4-partie.js`, `lg5-votes.js`, outils communs `lg-lib.js`). Chacun sur un serveur neuf `--prod`, un seul à la fois.
LG3 a besoin de **squaremap** : un cache à part avec le jar de squaremap 1.4.4 dans `plugins/` (lien du guide
Minestrator), par exemple :
```bash
mkdir -p $CACHE-sq/plugins && for f in libraries mojang-cache paper.jar testplugins; do ln -s $CACHE/$f $CACHE-sq/$f; done
ln -s $CACHE/plugins/*.jar $CACHE-sq/plugins/ && cp squaremap-paper-mc26.3-1.4.4.jar $CACHE-sq/plugins/
LEQG_TEST_CACHE=$CACHE-sq tools/dev/start-test-server.sh <dossier> 25691 25791 plugin/target/LEQG-2.4.0.jar --fresh --prod
cd tools/dev/bot && PORT=25691 RCON=25791 node lg3-protections.js <dossier>     # puis lg2, lg4, lg5, chacun sur un serveur neuf
```
- **LG2 — la survie reste intacte** (18 contrôles) : 6 joueurs avec une survie remplie (épée enchantée, casque, torches
  en main secondaire, diamants et boîte de Shulker dans le coffre de l'Ender, niveaux d'XP, effet sans fin, une vraie
  longue-vue) ; copies NBT complètes (`minijeux-nbt.py dump`, fichier `.dat`) avant et après **une partie complète**
  jouée avec les objets (longue-vue, bouclier, potion, griffes, vote) : **identiques** (on ignore seulement la position,
  l'orientation et les compteurs qui bougent tout seuls : `--ignore-defaut`, `Pos`, `Rotation`, `foodExhaustionLevel`…) ;
  fichier des progrès identique (aucun critère « has_écho », « has_longue-vue »… gagné grâce aux objets du jeu ; seul
  « adventuring_time », les biomes visités en se déplaçant, n'est pas comparé) ; aucune tombe GravesX. Avant la copie
  « après », chaque bot remet sa barre sur la case 1 (le choix de la case est le sien, pas celui du jeu). Les casques
  sont relevés à chaque étape : un bot posé par `positioned over` sur un cactus abîme son casque (la survie, pas le jeu).
- **LG3 — cacher et protéger** (40 contrôles, 4 participants et 2 joueurs hors partie, zone réglée à 100 blocs) :
  équipe `leqg_lg` (pseudos cachés), portée de la barre de repérage à 0 (émission et réception) pour les seuls
  participants, plus de « ● » devant eux dans la liste (Tab) vue par un autre joueur, retirés de squaremap
  (`/tiles/players.json` du serveur web) ; coups annulés entre un participant et n'importe quel joueur (mêlée, flèche
  à son nom, loup apprivoisé, potion de dégâts jetée, TNT allumée : commandes `damage … by … from …` et `summon` avec
  `Owner`), témoins : coup entre deux joueurs hors partie et coup d'un monstre sur un participant bien réels ; Griffes le
  jour sans effet ; chez un autre participant : casser, poser, ouvrir un coffre refusés, une porte s'ouvre, un joueur
  hors partie n'est pas concerné ; objets du jeu : jeter, ranger dans son propre coffre, dans le coffre de l'Ender, dans
  un cadre (témoin : une pomme y entre) refusés ; vraie mort (`kill`) : objets du jeu gardés à la réapparition, ni par
  terre ni dans la tombe, la vraie mort ne compte pas dans le jeu ; `/minijeux` refusé ; zone limite (retenu au bord,
  revenir est permis) ; **saut de nuit refusé** quand les 6 dorment (et, témoin, la nuit passe après la partie) ; fin :
  équipe, repérage, « ● » et squaremap rendus, objets retirés, un participant hors ligne à la fin est remis en ordre à
  sa reconnexion.
- **LG4 — trois parties** (47 contrôles) : composition du propriétaire à 6 : cloche (titre), menu de vote
  ouvert à ceux qui sont à la mairie, élection du Maire, barre de boss, « le village s'endort », vision de nuit du loup
  (finit à l'aube), bouclier du Salvateur 5 s devant une entrée (griffe protégée → nuit calme ; pas deux nuits de
  suite), longue-vue de la Voyante 5 s (le camp en Normal), griffe sans dégât et sans message à la victime, heure de la
  Sorcière, potion de vie chez elle (sauvé ; la potion disparaît), griffe réussie sur le Chasseur : carte retournée,
  **tombe décor** (entités `leqg_lg_tombe`) devant son entrée, mort caché aux vivants, il garde seulement son arc et
  tire depuis son menu → le village gagne ; tombes et objets retirés, mort de nouveau visible, rôles dans le journal à
  la fin seulement. Puis Loup, Cupidon, Sorcière, Villageois : Cupidon touche deux joueurs avec son cœur (titres
  secrets, cœur retiré), potion de mort visée, griffe et chagrin → les loups gagnent (après la décision du Maire mort). Enfin la Petite Fille :
  accroupie 10 s dehors, elle entend le loup (direction, distance) ; un loup à moins de 8 blocs pendant qu'elle écoute :
  « Quelqu'un vous espionne ».
- **LG5 — le vote** (19 contrôles) : `/lg vote` refusé hors de la mairie, élection du Maire, voix du Maire ×2, un votant
  parti de la mairie avant la clôture ne compte pas (et n'est pas montré), Idiot gracié puis sans droit de vote,
  égalité avec le Bouc en vie (il meurt, coche dans son menu qui votera demain ; un autre est refusé), égalité sans
  Bouc : le Maire ne tranche pas en 20 s → second tour (seuls les ex aequo proposés, clos après 30 s de jeu) → l'égalité
  reste ; enfin le Maire tranche dans son menu → le loup est éliminé, le village gagne.

**Banc LG6 — le vocal et le chat** (`tools/dev/bot/lg6-vocal-chat.js`, 7 joueurs et un admin hors partie, **8 faux
clients Simple Voice Chat** `svc-client.js`, serveur neuf `--prod` avec Simple Voice Chat). Il faut `tone.opus` dans
un dossier de travail (OpusTool, astuce 5 : `voice-e2e/build.sh <dossier>` puis `OpusTool gen <travail>/tone.opus
100`) ; pas besoin de `LeqgTestHooks.jar` (l'admin hors partie est op et tape `/ecoute`).
```bash
PORT=25691 RCON=25791 node lg6-vocal-chat.js <dossier-serveur> <dossier-de-travail>
```
Ce qu'il vérifie (47 contrôles) : un futur joueur crée un groupe du vocal avant le lancement (permis), puis en est
sorti au lancement, prévenu ; `leqg voix info` : le jour, tous les vivants écoutent `village`, seuls les loups
`meute`, le talkie normal d'un joueur est ignoré (celui du non-joueur marche) ; **radio du village** le jour : reçue
par les 6 autres joueurs (canal `leqg-radio:<émetteur>`), jamais par le non-joueur ; **radio des loups** le jour et la
nuit : seul l'autre loup ; talkie normal : ni émis ni reçu par un joueur ; `!`, `/g`, `/msg` refusés à un joueur,
`/msg` vers un joueur refusé, le `!` du non-joueur arrive ; création de groupe refusée à un joueur, permise au
non-joueur ; `/ecoute` refusée à un joueur op, permise à l'admin qui ne joue pas ; la nuit, plus personne n'écoute le
village et sa radio ne passe plus ; un loup qui parle à sa radio à 3 blocs d'un villageois est entendu de vive voix
(paquets de proximité), pas par la radio ; « #message » d'un loup : lu par l'autre loup, pas par le villageois à
2 blocs, et absent du journal pendant la partie ; `/lg meute` refusé à un villageois ; « # » d'un villageois : un
message de proximité normal ; une griffe tue un villageois, un autre fait `/lg quitter` : **le mort parle à 3 blocs
d'un vivant et d'un non-joueur : aucun paquet** chez eux ; l'autre mort (loin) le reçoit (canal
`leqg-lg-morts:<mort>`) ; l'écoute admin aussi (canal `leqg-ecoute:`) ; le mort entend le vivant près de lui ;
chat d'un mort : « ☠ [Au-delà] » chez l'autre mort, rien chez le vivant à 3 blocs, une ligne « [Au-delà] … » dans le
journal ; **le parti** (`/lg quitter`) parle à côté du non-joueur (en écoute) et d'un vivant : le non-joueur l'entend
en proximité (son d'entité, pas en double par l'écoute), le vivant non, le mort au-delà ; son chat est lu par le
non-joueur, pas par le vivant (LG6-39b à 39e) ; à la fin (`/lg arreter`) : messages de la meute écrits dans le journal, plus aucune radio du jeu, `!` et les
groupes remarchent, l'ancien mort est de nouveau entendu ; aucune erreur dans le journal.

Pièges : le rendu du chat signé (« [Au-delà] … ») est dans le contenu **non signé** du message, que `messagestr` de
mineflayer ne donne pas : le banc lit `msg.unsigned`. Paper écrit **toute commande** tapée dans la console avant
même `PlayerCommandPreprocessEvent` (« Pseudo issued server command: /msg … », même refusée) : c'est pourquoi la
meute s'écrit par `#` dans le chat (événement annulé, rien dans le journal) plutôt que par `/lg meute`.

**Banc LG7 — la robustesse** (`tools/dev/bot/lg7-robustesse.js`, 6 joueurs ; il arrête et relance lui-même le serveur,
donc `LEQG_TEST_CACHE` doit être défini) :
```bash
LEQG_TEST_CACHE=<cache> PORT=25691 RCON=25791 node lg7-robustesse.js <dossier-serveur> <LEQG.jar>
```
Ce qu'il vérifie (60 contrôles) : **déconnexion et reconnexion** le jour, pendant le vote, en pause et la nuit :
rappel de la partie, pseudo toujours caché (équipe `leqg_lg`), barre de repérage à 0, objets du jeu, barre de boss ;
**`/lg pause`** refusé à qui n'organise pas, annoncé, écrit dans `partie.yml`, barre « Partie en pause », la nuit tombe
sans que le jeu joue rien, « mise en pause » à la reconnexion ; **`/lg reprendre`** : « reprendra au lever du
soleil », la nuit abandonnée ne se joue pas, à l'aube « Jour 2 — la partie reprend » ; **`kill -9` en pleine nuit**
après une griffe (et un `save-all flush` à 13 001, pour que le monde reparte d'une heure plus tôt, comme après un vrai
plantage) : la griffe était sur le disque, au redémarrage la partie est « en attente de /lg reprendre », l'heure du
monde est revenue à 15 001 (pas de saut d'un jour), message « en attente depuis le redémarrage » à la connexion,
l'heure de la Sorcière ne se joue pas pendant l'attente, `/lg reprendre` par un joueur (l'organisateur étant absent)
rattrape dans l'ordre : la Sorcière apprend la victime, puis l'aube l'annonce morte ; **`/time set` en arrière**
(7 001 → 1 000) : vote, verdict « personne n'est éliminé », nuit et aube du jour 4 joués dans l'ordre ; **absence d'un
jour** : « a quitté le village (absent depuis 1 jour) », puis à sa reconnexion pseudo, repérage et objets rendus ;
**`/lg arreter`** : équipe retirée, repérage rendu à tous, objets retirés, plus aucune tombe, `partie.yml` archivé,
`leqg diag` « Tout est en ordre » ; **`partie.yml` abîmé** : `.bak` relu et la partie continue ; les deux abîmés :
partie abandonnée (message clair), fichier gardé (`partie.yml.illisible-<date>`), objets retirés à la connexion
(avec un message), équipe retirée, repérage rendu ; aucune erreur inattendue dans le journal.

Piège : `server.pid` est le `timeout` qui lance java ; pour un vrai `kill -9`, tuer d'abord son enfant
(`pkill -9 -P <pid>`), sinon java continue et le redémarrage échoue sur `session.lock`.

**Mise à jour 2.3.1 → 2.4.0 rejouée** (01/12/2026), comme au § 14 du guide Minestrator : le pack 2.3.1 publié
(`git show claude/peaceful-wright-kgx9pd:dist/leqg-server-pack.zip`) décompressé dans un dossier,
`start-test-server.sh <dossier> … <copie du LEQG.jar 2.3.1> --prod`, un joueur « Ancien » (12 diamants, 9 niveaux,
une émeraude dans le coffre de l'Ender, **vision de nuit infinie sans particules ni icône**) ; arrêt ; `leqg-pack.txt`
du pack 2.4.0 (`scripts/build-pack.sh --skip-build --output …`) et démarrage avec son `LEQG.jar` : « loupgarou.yml
absent : fichier par défaut (commenté) recréé dans plugins/LEQG/. », « Module 'loupgarou' activé. », « LEQG 2.4.0 prêt
(édition Survie) — modules actifs : survie, chat, voice, minijeux, loupgarou. », aucun autre fichier de réglages
remplacé (rien dans `anciens/`) ; `leqg diag` « Tout est en ordre ✔ » (ℹ « Pas encore de mairie … ») ; Ancien
reconnecté : vision de nuit, niveaux, diamants et émeraude intacts ; puis LG1 52/52 sur ce serveur mis à jour.

**Résultats de la 2.4.0 (L1 à L6, 01/12/2026)** : JUnit 596 ; LG1 52/52, LG2 18/18, LG3 40/40, LG4 47/47, LG5 19/19,
LG6 47/47, LG7 60/60 ; B1-B12 135/137 en une série, les deux contrôles de B10 (« son coffre attend, intact » : le
joueur expulsé par le mode sécurité ; puis sa survie retrouvée, `enchantSeed` tirée au sort) réussis en rejouant B10
seul (6/6). La première série avait trouvé un vrai défaut : à la connexion, le nettoyage du Loup-Garou retirait **toute**
vision de nuit sans particules (B6 à B11) ; réparé (marque `leqg:lg_vision`, seule la vision donnée par le jeu est
retirée), puis B1-B12 rejoués.

Pièges : en 26.3 la règle du temps s'appelle `advance_time` (plus `doDaylightCycle`) et l'heure se lit avec
`time query minecraft:day` ; sans `advance_time`, se coucher ne fait jamais passer la nuit (les bancs la remettent le
temps du test du sommeil) ; un `/time set` vers une heure plus tôt fait passer au jour suivant pour le jeu (rattrapage).
Les bots cliquent sur une entité avec `activateEntityAt` (`activateEntity` seul n'arrive pas jusqu'au serveur à travers ViaBackwards).
Les entités des tombes portent l'étiquette `leqg_lg_tombe` (le salon des mini-jeux a ses propres `text_display`).
Le contrôle « aucune erreur » ignore GravesX, qui télécharge ses bibliothèques au démarrage et échoue sans réseau.
Un joueur retenu à la limite de la zone n'est retenu qu'à plat (garder la hauteur d'avant un saut le ferait expulser
pour « vol »).

### Sceptique de la 2.4.0 (`tools/dev/bot/sceptique-240.js`)

Banc de contre-vérification : il cherche à **casser la survie** à travers le Loup-Garou. Chaque contrôle dit ce qui
*devrait* être vrai : un ÉCHEC est un problème à rapporter (le banc ne répare rien). Serveur neuf `--prod`, 6
participants (`SqA`…`SqF`, partie Perso loup / voyante / salvateur / sorcière / chasseur / villageois, zone de 100
blocs) et un joueur hors partie `SqX` :

```bash
LEQG_TEST_CACHE=<cache> tools/dev/start-test-server.sh <dossier> 25691 25791 plugin/target/LEQG-2.4.0.jar --fresh --prod
cd tools/dev/bot && PORT=25691 RCON=25791 node sceptique-240.js <dossier>
```

- **S1** copies NBT « avant » des 7 joueurs (`minijeux-nbt.py dump`, dans `<dossier>/sceptique240/`), progrès ; `SqB`
  dans une équipe « rouge » ; les objets du jeu sont comptés par Minecraft (`execute if items … custom_data~{…}` : un
  `data get … Inventory` est tronqué par RCON au-delà de 4 Ko) ;
- **S2** pseudos : l'équipe `leqg_lg` (« never ») est bien dans le tableau du joueur hors partie et des participants
  (équipes lues par mineflayer) ;
- **S3** grille d'artisanat 2×2 (seule grille permise aux objets du jeu) : bouclier + bannière, Griffes + épée de
  survie abîmée, Griffes + Griffes (la 2e redonnée par le contrôle de chaque seconde), radio laissée dans la grille ;
- **S4** dégâts « sans auteur » entre participants : lave posée au seau, feu au briquet, cristal de l'End frappé,
  charge de vent (recul) ;
- **S5** vraie mort d'un participant (`kill`, GravesX présent) : objets gardés, barre de repérage, `leqg diag` ;
- **S6** `/lg quitter` d'un vivant : invisible pour les vivants ; chat de proximité et `/msg` vers le joueur hors
  partie ; coffre dans la maison d'un vivant ; **S10** le même aux mini-jeux ;
- **S9** zone limite : un vrai aller-retour par un portail du Nether ;
- **S7/S8** déconnexion avec une radio au curseur, `/lg arreter` pendant l'absence, puis tout ce qui doit être rendu
  (équipe d'origine, pseudos, visibilité, chat, repérage, objets partout, hors ligne compris), copies NBT « après »
  comparées (le Chasseur tué en S5 est exclu ; pour le loup et sa victime des essais S4, casque abîmé, effets et
  recettes ne sont pas comparés), progrès comparés.

**Premier passage (01/12/2026, jar 2.4.0 de `da57b46`) : 40/55.** Les 15 échecs correspondent aux problèmes du
rapport du sceptique :
- Griffes réparables et transformables en épées en fer de survie (S3-3, S3-3b, S3-3c) ;
- bannière de survie consommée par le bouclier du jeu (S3-1) ;
- dégâts sans auteur qui passent (S4-1 à S4-4 : lave, de 20 à 4,3 points de vie) ;
- un joueur parti de la partie ne peut plus parler ni écrire au joueur hors partie, même aux mini-jeux (S6-2, S6-3,
  S10-2), et il ouvre les coffres d'un vivant en restant invisible (S6-4) ;
- sortie de la zone par le Nether (S9-1, S9-2).

S8-9 (Salvateur) ne compte que ses progrès du Nether, normaux après S9 ; ils sont filtrés depuis. Tout le reste
passe : rien ne reste en survie à la fin, les NBT sont identiques et le journal n'a aucune erreur.

**Réparations (01/12/2026)** — chaque point a son test JUnit (`SceptiqueReparationsTest`, `GardeLGTest`,
`ProximityRouterTest`, `VoiceRouterTest`) :
- **point 1** (S4) : mémoire des pièges `coeur/Pieges` (lave au seau, feu au briquet, lit ou ancre : 9 blocs, 2 min),
  cristal de l'End rendu à qui l'a frappé, cause des dégâts lue dans `DamageSource`, recul annulé
  (`EntityKnockbackEvent` de Paper et de Bukkit ; charge de vent : joueurs notés à l'impact, `ProjectileHitEvent`),
  chute et feu annulés 12 s après un coup ou un piège d'un autre ;
- **point 2** (S3) : `PrepareItemCraftEvent` sans résultat et `CraftItemEvent` annulé dès qu'un objet du jeu est dans la
  grille (S3-3b n'apparaît plus : il ne se joue que si une réparation a eu lieu) ;
- **point 3** (S6-2, S6-3, S10-2) : statut `PARTI` du calque (voir LG6-39b à 39e) ;
- **point 4** (S9) : un vivant à plus de 3 blocs hors de la zone dans le monde de la mairie (retour du Nether ou de
  l'End, réapparition à un lit lointain, téléportation) est ramené devant chez lui (à la mairie si sa maison est hors
  zone), chaque seconde. Pas de limite au Nether : un essai avec une zone ÷ 8 au Nether retenait le joueur dans un
  portail (il ne repartait plus). À noter : la « sortie à 114 blocs » du premier passage était une mesure faussée (le bot
  était resté au Nether, ses coordonnées du Nether comparées à la mairie) : mineflayer + ViaBackwards ne repasse jamais
  un portail du Nether. S9 fait donc l'aller par un vrai portail, et simule le retour (`execute in minecraft:overworld
  run tp` à 320 blocs) ; S9-2 pose le joueur à 160 blocs ;
- **point 5** (S6-4) : `chezUnAutre` vaut pour tout participant, même parti ;
- **point 6** (pause oubliée) : arrêt après 2 h de pause serveur allumé (`coeur/Pause`, marque `pause-secondes`).

Le banc donne aussi à chacun la respiration aquatique (selon le point d'apparition, une maison tombait dans l'eau et
les bots s'y noyaient : vraies morts sans rapport avec le jeu), et redemande `/minijeux` si le bot n'avait pas encore
touché le sol. LG2 part maintenant d'une vie et d'une faim pleines (une petite chute en allant chez soi faussait la
copie « avant »).

**Après réparation (01/12/2026, jar final des réparations)** : JUnit 609 ; sceptique **55/55** ; LG1 52/52, LG2 18/18,
LG3 40/40, LG4 47/47, LG5 19/19, LG6 51/51 (dont LG6-39b à 39e, le parti), LG7 60/60 ; B1-B12 137/137 en une série.
LG3 avait fait 38/40 une première fois (un bot n'atteint pas son lit selon le terrain : LG3-30 avec 5 dormeurs sur 6,
donc ni message ni nuit sautée, LG3-31 et LG3-38), 40/40 au passage suivant.

## Modération et maintenance (2.4.1)

Hors jeu (JUnit, `fr.leqg.core.moderation`) : `TempsTest` (durées « 30s », « 1h30 », « 3j », « definitif » ; temps
restant en toutes lettres, « 2 jours et 3 heures », jamais « 24 heures » ; date de fin à l'heure de Paris,
« aujourd'hui à 14 h 30 », « demain à 9 h 05 », « vendredi 1er janvier 2027 à 0 h 00 »), `EcranTest` (le cadre
commun, pied Discord seulement s'il est rempli, ligne retirée quand sa balise est vide, valeurs échappées en un seul
passage, aucun écran en anglais ni avec une balise oubliée), `ReglagesModerationTest` (moderation.yml livré =
valeurs du code, avertissements en français), `EtatMaintenanceTest` (persistance, fin à l'heure prévue, autorisés,
fichier illisible → maintenance gardée active par prudence), `JournalTest` (sanctions.yml, avertissements hors ligne
montrés une seule fois, retrait du dernier ou de tous), `ModerationTest`.

En jeu, `tools/dev/bot/moderation.js <port> <rcon> <dossier> <jar> [M1 … | tout | sceptique]` (serveur `--prod` neuf ; les
écrans sont lus par mineflayer dans le paquet de déconnexion) :

| Scénario | Ce qui est vérifié |
|---|---|
| M1 | `maintenance 2h test du banc` : annonce « passe en maintenance dans 10 secondes » avec la raison ; encore là à 5 s ; à 10 s, parti avec l'écran (raison, « Retour prévu aujourd'hui à … », « (dans 2 heures) ») ; l'op reste ; `leqg diag` « Maintenance ACTIVE ». |
| M2 | Refusé à la connexion ; un op entre (et en est prévenu) ; `maintenance autoriser` / `retirer`. |
| M3 | Ping : MOTD « En maintenance », « retour dans … », `v2.4.1` (VersionServeur ajoute toujours la version) ; version « ⚒ Maintenance », protocole −1 ; normal après `maintenance off`. |
| M4 | Un joueur aux mini-jeux : « 1 joueur ramené des mini-jeux en survie avant la maintenance », puis l'écran ; à la reconnexion, en survie, aucun coffre en cours. |
| M5 | Maintenance indéterminée, redémarrage : toujours active (diag, console, refus) ; `maintenance 30s` : fin automatique, on entre, liste normale. |
| M6 | `kick` dans la console (notre commande : journal « [Modération] la console a expulsé ») ; `/kick` d'un op en jeu (« Par : Chef », annonce publique sans la raison) ; refus sur soi-même ; `minecraft:kick` avec et sans raison : écran traduit. |
| M7 | `ban Pote 1m triche` : écran (raison, « Durée du ban : 1 minute », « Il te reste ») ; refus à la connexion avec la date de fin ; date de fin dans `banned-players.json` ; au bout de 62 s, il entre. |
| M8 | Ban définitif ; `pardon` (passe par notre `/unban`) ; ban d'un joueur hors ligne ; `unban` d'un joueur pas banni ; `minecraft:ban` : écran traduit, en jeu et à la connexion (« Par : l'admin »). |
| M9 | `warn` en ligne (titre « Attention ! » et la raison en sous-titre, raison et numéro dans le chat) et hors ligne (montré 3 s après la connexion) ; `/sanctions` (avertissements, expulsions, « Ban (1 minute) », « Ban levé ») ; `warns retirer` (« [retiré] » dans l'historique). |
| M10 | Liste blanche : « Tu n'es pas sur la liste des invités », « ton pseudo : Inconnu » ; `setidletimeout 1` : « Déconnecté pour inactivité ». |
| M11 | `max-players=1` : « Le QG est plein », « 1 joueur en ligne ». |

`tools/dev/bot/moderation-lg.js <dossier>` (M12, `PORT`/`RCON` dans l'environnement) : une partie de Loup-Garou à 4
en cours, `maintenance 15m …` : la partie est mise en pause (console, `partie.yml` : `pause: true`), les quatre
joueurs partent avec l'écran de maintenance ; au retour, « La partie est mise en pause » et `/lg etat`.

Résultats du 01/12/2026 (Paper 26.3 build 264, serveurs neufs `--prod`) : `moderation.js tout` 60/60, `moderation-lg.js`
6/6, B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) 137/137, LG1 52/52 (un premier passage avait raté
LG1-6 « entrée trop loin » à cause du relief au point d'apparition, puis 52/52 sur un monde neuf), `admin-menu.js menu`
77/81 (les 4 échecs sont les boutons de Chunky : Chunky n'est pas dans le cache du banc ; les nouveaux choix de raison
et de durée pour expulser et bannir passent), JUnit 635.

Vrai client 26.3 (`lang:fr_fr`, Xvfb 1280 × 720, `discord: "discord.gg/leqg-qg"` dans config.yml pour voir le pied) :
le compte à rebours (barre rouge « ⚒ Maintenance dans … », titre), l'écran « Connexion perdue » de la maintenance,
la **liste des serveurs** pendant la maintenance (« LEQG ⚒ En maintenance · v2.4.1 », « Merci de patienter :
retour dans 2 heures », « ⚒ Maintenance » en rouge avec la croix à la place du nombre de joueurs), un op qui clique
sur **Rejoindre** malgré le texte rouge (il entre directement, sans question), l'expulsion, le ban temporaire (en jeu
et « Échec de connexion au serveur » en revenant), le ban définitif, la liste blanche, la maintenance indéterminée
à la connexion, l'avertissement (grand titre et lignes du chat) et le menu `/admin maintenance` (infobulles). Les
symboles ⚒ ✖ ⛔ 🔒 ⏳ ⚠ s'affichent (police de Minecraft).

Relecture « directeur artistique » (même client, chaque écran en 1280 × 720 **et** en 854 × 480, `guiScale:2`, la
fenêtre redimensionnée par `xdotool windowsize`) : rien ne déborde ni n'est coupé. Retouches faites : « Raison »
toujours avant « Par » ; plus de gris foncé (illisible sur le fond flou) ; ce qui compte le plus en or et en gras
(« Il te reste **3 jours** », « Retour prévu **aujourd'hui à 22 h 11** », « **dès que possible** ») ; « Fin du ban :
vendredi 4 décembre à 20 h 26 » sur sa propre ligne ; ban définitif en rouge vif (« Durée du ban : **définitif** »,
le rouge foncé ne se lisait pas) ; 🔒 pour la liste blanche (✉ ressemblait à un carré), ⏳ pour le serveur plein ;
« Merci de patienter : retour dans 2 heures » dans la liste des serveurs ; compte à rebours de la maintenance en gros
chiffre (« 3 ») avec « ⚒ Maintenance » en dessous, et avertissement « Attention ! » + la raison (coupée à 24
caractères) : les anciens titres (« ⚒ Maintenance », « ⚠ Avertissement » en gras) passaient sous le tableau de droite
en 854 × 480 ; menus : titre de la maintenance en rouge foncé (l'or ne se lisait pas sur le gris), « Bannir … » en
rouge vif dans les infobulles, horloges de durée sans nombre trompeur. Glyphes vérifiés au vrai client (`tellraw`) :
⚒ ✖ ⛔ ⚠ 🔒 ⏳ ☾ ⇄ s'affichent ; ✉ et ⌛ sont trop ambigus. Après les retouches : `moderation.js tout` 60/60, `admin-menu.js menu`
77/81 (les 4 contrôles de Chunky, absent du banc), JUnit 636.

### Contre-vérification (« sceptique ») de la modération (2.4.1)

`moderation.js … sceptique` (K1-K7) et `minijeux-banc.js … maintenance` (Q1-Q4, serveur avec MiniJeuxTest.jar et
`jeux.essai.visible: true`, comme B1-B12) :

| Scénario | Ce qui est vérifié |
|---|---|
| K1 | Un op à qui on retire l'op (`deop`) pendant la maintenance, et un autorisé retiré (`maintenance retirer`) pendant qu'il joue : ils partent dans la seconde avec l'écran de maintenance (ronde de chaque seconde). |
| K2 | `ban Fantome123` (jamais venu) : « Joueur inconnu » ; `ban pOTE` bannit Pote, `unban POTE` ; `ban @a`, `kick @p`, `warn @a`, `ban @s` refusés (sélecteurs) ; `ban Pote 2 heures triche au parkour` = 2 heures, raison « triche au parkour » ; ban de 6 s qui expire pendant des essais de connexion toutes les 0,7 s : toujours le bel écran du ban, puis il entre. |
| K3 | `enable-command-block=true` : un bloc de commande `ban Chef 1h` ne bannit pas un admin ; `kick Pote bloc` expulse Pote (journal « un bloc de commande a expulsé Pote »). |
| K4 | Raison `<click:run_command:'/op Pote'><red>…</red> §kOBF§r <b>gras</b>` : montrée en texte, aucun clic ni « § » dans le paquet envoyé ; raison de 300 caractères coupée à 200 ; même chose pour la raison de la maintenance (console et écran). |
| K5 | 200 `warn` d'affilée par RCON (< 1 s) : le joueur reste (seuils désactivés), `/warns` « 200 », `sanctions.yml` lisible, `warns retirer … tout`. |
| K6 | `moderation.yml` modifié : `leqg reload` l'applique, un redémarrage ne le remplace pas ; YAML cassé : l'expulsion marche quand même (textes par défaut). |
| K7 | `leqg reload` pendant la maintenance : toujours active et refusée ; `etat-maintenance.yml` abîmé : active par prudence, la console le dit, `maintenance off` rouvre. |
| Q1 | Maintenance pendant qu'un joueur rempli (`mjtest remplir`, un progrès donné) est au salon des mini-jeux : rendu puis parti ; au retour, **copie NBT, relevé (inventaire, coffre de l'Ender, XP, vie…) et fichier des progrès identiques**. |
| Q2 | Pareil en pleine partie (arène d'essai), deux joueurs : les deux partent avec l'écran, tout identique au retour, plus de partie en cours. |
| Q3 | Maintenance pendant le compte à rebours de `leqg redemarrer 40s` : écran de maintenance (pas celui du redémarrage), le compte à rebours va au bout (arrêt), au redémarrage toujours en maintenance, survie identique. |
| Q4 | `kill -9` pendant le compte à rebours de la maintenance, joueur au salon : au redémarrage, toujours en maintenance (refus avec l'écran), puis survie identique ; `maintenance 20s` puis `kill -9`, 25 s serveur éteint : levée au démarrage, on entre. |

Problèmes trouvés et réparés : (1) un op à qui on retirait l'op pendant la maintenance (ou un autorisé retiré) restait
connecté : ronde chaque seconde (sauf pendant le compte à rebours, et pendant 60 s après `activerSansDepart`, que le
compte à rebours du redémarrage gère lui-même) ; (2) `ban Bob 3 jours triche` bannissait 3 **minutes** avec la raison
« jours triche » : la durée peut s'écrire en deux mots (`CommandesModeration.duree`) ; (3) un bloc de commande
comptait comme la console et pouvait bannir un admin : seuls la console, RCON et les admins en jeu sont admins
(`/execute as …` compte pour celui qui l'a lancée) ; (4) les codes « § » d'une raison changeaient la mise en forme
de l'écran du joueur : `Moderation.nettoyer` (aussi pour l'API de la maintenance) ; (5) `@a`/`@p` donnaient
« Joueur inconnu » : message clair. Tests JUnit : `ModerationTest` (bloc de commande, `/execute as`, nettoyage,
durées en deux mots).

Résultats (01/12/2026, serveurs neufs `--prod`, plugin réparé) : K1-K7 37/37, Q1-Q4 36/36, `moderation.js tout`
60/60, `moderation-lg.js` 6/6, B1-B12 137/137, JUnit 640, tests Python 124, `check-config.py` 66.

## Fusion de la 2.4.1 (BedWars, mise à jour à chaud, modération)

Les trois chantiers de la 2.4.1 (`leqg27/bedwars`, `leqg28/maj-a-chaud`, `leqg29/moderation`) fusionnés sur
`leqg30/integration`, puis rejoués sur le jar fusionné (Paper 26.3 build 264, chaque banc sur un serveur neuf `--prod`,
01/12/2026). Les fichiers de réglages remplacés au démarrage depuis une 2.4.0 jamais modifiée sont `config.yml`
(`redemarrage.fin: redemarrage`) et `minijeux.yml` (cartes du BedWars) ; `moderation.yml` est nouveau (créé).

| Banc | Résultat |
|---|---|
| JUnit (`mvn package`) | 670/670 |
| `python3 -m unittest discover -s scripts/tests` | 124 (2 sautés) |
| `scripts/check-config.py` | 66 contrôles OK |
| `leqg diag` sur serveur neuf | « Tout est en ordre ✔ » (`✔ Maintenance : désactivée`, LEQG en mémoire : 497 classes) |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`) | 137/137 |
| `bedwars-banc.js tout` (W1-W5) | 157/157 |
| `maj-a-chaud.js … sur-place` | 39/39 |
| `maj-a-chaud.js … remplacer` | 39/39 |
| `moderation.js tout` (M1-M11) | 60/60 |

Après l'ajout du choix de la maintenance et de la fin du compte à rebours (section suivante), même jour, serveurs neufs
`--prod` :

| Banc | Résultat |
|---|---|
| JUnit (`mvn package`) | 679/679 (dont `ChoixFinTest`) |
| `python3 -m unittest discover -s scripts/tests` · `scripts/check-config.py` | 124 OK (2 sautés) · 66 contrôles OK |
| `maintenance-choix.js tout` (C1-C8, avec redémarrages, arrêts et un kill -9) | 72/72 |
| `moderation.js tout` (M1-M11, rejoué) | 60/60 |
| `admin-menu.js menu` (rejoué, Chunky 1.5.66 dans le cache) | 81/81 |
| Vrai client 26.3 (menus de `/leqg maintenance` et de `/leqg redemarrer`, barres, écran de maintenance) | vu, captures |

## Choix de la maintenance et de la fin du compte à rebours (2.4.1)

Demande du propriétaire : `leqg maintenance` (et le bouton ⚒ Maintenance de `/admin`) fait choisir la **durée** puis
**rester allumé / redémarrer / arrêter** ; `leqg redemarrer` fait choisir **redémarrer / arrêter / maintenance** ;
une maintenance tient après chaque redémarrage tant que son heure de fin n'est pas passée.

- **Hors jeu** : `ChoixFinTest` (lecture de `leqg maintenance <durée> [rester|redemarrer|arreter [compte]] [raison]`
  et du premier mot après la durée de `leqg redemarrer` : compatibilité `leqg redemarrer 15m mise à jour`, raison qui
  commence par un mot-clé, `arreter` sans durée refusé, durées en deux mots, balises échappées) ;
  `RestartCountdownTest` (textes « Maintenance du serveur », « Maintenance et redémarrage », accords « annulé /
  annulée / annulés », note de fin pour chaque choix).
- **En jeu** : `tools/dev/bot/maintenance-choix.js <port> <rcon> <dossier> <jar> tout` (bots Chef, op, et Pote) :
  - C1 console : `leqg maintenance` (état + aide), `leqg maintenance arreter` refusé (« Donne d'abord la durée… »),
    durée inconnue refusée, `leqg aide`, `leqg redemarrer` (état et exemples) ;
  - C2 menus cliqués par un bot : `/leqg maintenance` → 1 heure → Redémarrer (compte à rebours « maintenance et
    redémarrage », annonce, barre, puis annulé : « … annulés ») ; `/leqg redemarrer` → 1 minute → Maintenance →
    indéterminée (« Maintenance du serveur annulée ») ; `/admin` → ⚒ Maintenance → 15 minutes → Rester allumé
    (joueur parti avec l'écran, op resté) ;
  - C3 `leqg maintenance 30m rester` : tient après un redémarrage **et après un kill -9** (même heure de fin) ;
  - C4 `leqg redemarrer 15s maintenance 2m` : annonce, barre et titre « Maintenance du serveur », serveur toujours
    allumé à la fin, joueur parti avec l'écran, op resté ; tient après un redémarrage ;
  - C5 `leqg maintenance 30m redemarrer 20s` et C6 `leqg maintenance indeterminee arreter 15s` : barre « Maintenance
    et redémarrage / et arrêt », écran de maintenance pour le joueur, au revoir pour l'op, LEQG arrête le serveur ;
    relancé par le banc (comme Minestrator) : toujours en maintenance, joueur refusé, op accepté ;
  - C7 `leqg redemarrer 15s mise à jour` (fin de config.yml, « mise à jour » reste la raison) et `leqg redemarrer 15s
    arreter …` (arrêt sans maintenance) ;
  - C8 une maintenance de 20 secondes qui finit serveur éteint est levée au démarrage.
- **Vrai client** (26.3, `lang:fr_fr`, captures dans le scratchpad `choix-cap/`) : menu « ⚒ Maintenance — menu
  admin » (infobulle « Se termine toute seule après 1 heure, même si le serveur redémarre entre-temps »), menu
  « ⚒ Maintenance (1 heure) » (Rester allumé, Redémarrer, Arrêter et leurs infobulles), barre « Maintenance et
  redémarrage du serveur dans 0:58 », « ✔ Maintenance et redémarrage du serveur annulés » ; menus « ⏳ Compte à
  rebours », « Et à la fin ? (1 minute) » (Redémarrer marqué « par défaut, config.yml »), « ⚒ Durée de la
  maintenance », barre « Maintenance du serveur dans 0:58 », puis l'écran « ⚒ Le QG est en maintenance … Retour prévu
  aujourd'hui à 22 h 33 (dans 15 minutes) » (joueur dé-opé avant la fin). Un premier titre « ⚒ Maintenance : 1 heure
  — et ensuite ? » débordait du coffre : titres raccourcis.

Résultats (01/12/2026, Paper 26.3 build 264, serveur neuf `--prod`) : `maintenance-choix.js tout` 72/72 (voir le
tableau de la fusion ci-dessus).

## Contre-vérification de la 2.4.1 complète (avant publication)

But : casser la fusion, le choix maintenance / redémarrer / arrêter, la survie à travers ces chemins, et la mise à
jour 2.4.0 → 2.4.1 rejouée selon le guide § 14.

- **Fusion** : pour chaque branche (`leqg27/bedwars`, `leqg28/maj-a-chaud`, `leqg29/moderation`), son diff fichier par
  fichier se ré-applique à l'envers sur le commit de fusion (`git apply -R --check`) : tout le code Java est intact ;
  seuls les fichiers en conflit (docs, `ConfigUpdatesTest`, `admin-menu.js`) diffèrent, relus à la main (tests des
  deux branches gardés, textes du guide § 14 réécrits sans perte).
- **Trouvé et réparé** :
  - `maintenance 1h redemarrer` (la commande courte, celle de la console) lançait une maintenance **immédiate** avec
    « redemarrer » pour raison, sans redémarrage : un choix (`rester`, `redemarrer`, `arreter`) juste après la durée
    passe maintenant à `leqg maintenance` (appel direct de la sous-commande : `Bukkit.dispatchCommand` avec
    l'expéditeur de la console de LEQG plantait par RCON) ; test `MaintenanceChoixTest` ;
  - `leqg maintenance 10m rester` pendant un compte à rebours « … puis maintenance » annonçait « ✔ Maintenance du
    serveur annulée : on continue de jouer ! » juste avant « ⚒ Le serveur passe en maintenance » : le compte à rebours
    est maintenant retiré sans annonce (`RestartCountdown.remplacerSansAnnonce`) ;
  - `maintenance off` pendant un compte à rebours qui finit en maintenance : l'admin est prévenu qu'elle reviendra à
    la fin (« leqg redemarrer annuler » pour l'éviter).
- **Nouveaux bancs** :
  - `minijeux-banc.js … choix` (R1-R4, serveur avec MiniJeuxTest.jar et `jeux.essai.visible: true` ;
    `JAR_NOUVEAU=<jar 2.4.2-test>` pour R4, qui laisse le serveur sur cette version) : R1 `leqg maintenance 30m
    redemarrer 10s` avec un joueur en pleine partie, un au salon, un en survie (tous rendus puis partis avec l'écran,
    arrêt, relancé : toujours en maintenance, refusé) ; R2 `leqg redemarrer 10s maintenance 5m` (serveur allumé, op
    resté) ; R3 deux commandes de suite (la seconde remplace), `leqg reload` pendant le compte à rebours,
    `maintenance off` (rappel), annulation (« … annulés »), `maintenance 1h redemarrer 30s`, `rester` pendant un compte
    à rebours de maintenance ; R4 nouveau LEQG.jar posé serveur allumé puis `leqg maintenance 10m redemarrer 10s`
    (nouvelle version au démarrage, toujours en maintenance). À chaque fois : copie NBT, relevé (inventaire, coffre
    de l'Ender, XP, vie…) et progrès identiques au retour ;
  - `maj-guide-241.js <dossier> <2.4.0.jar> <2.4.1.jar> <leqg-pack.txt 2.4.0> <leqg-pack.txt 2.4.1>
    <MiniJeuxTest.jar> update|classique` (`PORT`, `RCON`, `LEQG_TEST_CACHE`) : un serveur 2.4.0 (jar du pack publié)
    avec un monde, un admin op, un joueur en survie remplie et un au salon des mini-jeux ; `update` = `plugins/update/
    LEQG.jar` serveur allumé + `leqg redemarrer 15m mise à jour` (la 2.4.0 annonce « Arrêt », raccourci à 20 s,
    relancé comme Minestrator), `classique` = arrêt, remplacement, démarrage ; puis les quatre lignes de la console
    du guide, `config.yml` et `minijeux.yml` remplacés (copies dans `anciens/`), `moderation.yml` créé, `survie.yml`,
    `chat.yml`, `voix.yml`, `loupgarou.yml` identiques octet pour octet, `plugins/update/` vidé, `leqg diag`
    « ✔ Maintenance : désactivée » et « Tout est en ordre ✔ » (hors le ⚠ « Crochets de test » de MiniJeuxTest),
    survie identique pour les deux joueurs, puis `leqg maintenance 5m redemarrer 10s` : relancé en maintenance ;
  - `moderation-lg.js` accepte `MAINT_CMD` (ex. `leqg redemarrer 5s maintenance 15m test`) : la partie de
    Loup-Garou est aussi mise en pause quand la maintenance vient de la fin d'un compte à rebours.

Résultats (01/12/2026, Paper 26.3 build 264, serveurs neufs `--prod`, quatre bancs en parallèle ; jar final =
commit 74b73be, sauf mention) :

| Banc | Résultat |
|---|---|
| JUnit | 681/681 |
| Tests Python · `check-config.py` | 124 OK (2 sautés) · 66 contrôles |
| `maj-guide-241.js … update` (2.4.0 → 2.4.1 par `plugins/update/`, serveur allumé) | 38/38 |
| `maj-guide-241.js … classique` | 33/33 (un premier passage : ⚠ TPS 17,8 dans `leqg diag`, machine surchargée par les bancs en parallèle) |
| `minijeux-banc.js choix` (R1-R4, nouveau) | 57/57 |
| `minijeux-banc.js maintenance` (Q1-Q4) | 36/36 |
| `minijeux-banc.js tout` (B1-B12) | 137/137 (jar d'avant les réparations) |
| `bedwars-banc.js tout` (W1-W5) | 157/157 |
| `sceptique-241.js tout` (X1-X6) | 297/298 (jar d'avant les réparations ; l'échec : X3 « carte Le Festival » pas encore reçue par le bot au moment du contrôle, machine chargée) puis `X3` seul 51/51 |
| `sceptique-241.js MAJ` | 28/28 (un premier passage chargé : même retard d'annonce) |
| `maj-a-chaud.js … sur-place` · `remplacer` | 39/39 · 39/39 |
| `maj-a-chaud.js` avec `ANCIEN=1` (LEQG.jar 2.4.0 remplacé serveur allumé) | 27/27 |
| `maj-sceptique.js` (C1-C3) | 76/76 |
| `moderation.js tout` (M1-M11) · `sceptique` (K1-K7) | 60/60 · 37/37 |
| `moderation-lg.js` (M12) · avec `MAINT_CMD='leqg redemarrer 5s maintenance 15m …'` | 6/6 · 6/6 |
| `maintenance-choix.js tout` (C1-C8) | 72/72 |
| `admin-menu.js menu` · `redemarrage` | 81/81 · 20/20 |
| `lg1-preparation.js` (LG1) | 52/52 |
| `couleurs-repere.js` | 15/15 |

## Le lien avec Discord : module `discord`, livraison L1 (2.5.0)

Conception : `docs/dev/DISCORD.md` (§ 14 = ce qui est codé, le contrat pour le bot). Pas de bot ni de serveur Discord
de test (choix du propriétaire) : tout se teste **hors Discord**, avec le client de référence en Node.

**Hors jeu**
- JUnit `fr.leqg.discord.*` : `EnveloppeTest` (les **vecteurs communs** `vecteurs-discord-v1.json`, fabriqués par le
  client Node : mêmes clés HKDF, mêmes enveloppes octet pour octet, 13 enveloppes refusées avec la bonne raison),
  `ProtectionsTest` (fenêtre de 60 s, requête d'avant le démarrage, rejeu, 10 000 nonces, force brute, déblocage),
  `JournalEvenementsTest` (numérotation après redémarrage, identifiant, fichier perdu, lignes abîmées, purge 14 j /
  2 000 lignes en gardant le dernier, pages de 200), `ApiDiscordTest` (vrai port : état, événements, 404 muet, horloge,
  rejeu, ops inconnues et « à venir », routes, méthodes, tailles, connexion lente fermée à 5 s, adresses, force brute,
  nouveau secret, port libéré), `ReglagesDiscordTest` (discord.yml livré désactivé, lecture tolérante, jamais de
  résolution DNS), `EvenementsServeurTest` ; `ConfigUpdatesTest` suit `discord.yml`.
- `node --test tools/dev/discord/client.test.js` : le client de référence rejoue les mêmes vecteurs (et vérifie que
  les deux copies sont identiques) ; `node tools/dev/discord/vecteurs.js --verifier`.
- Python : `test_discord_vecteurs` ; `check-config.py` : discord.yml livré désactivé, sans port, adresse ni secret.

**Sur un vrai serveur** : `tools/dev/discord/faux-bot.js` (le faux bot : `client.js`, la boucle du vrai bot) :
```bash
LEQG_TEST_CACHE=<cache> PORT=26301 RCON=26302 API=26303 MJTEST=<dossier>/MiniJeuxTest.jar \
  node tools/dev/discord/faux-bot.js <dossier> plugin/target/LEQG-2.5.0.jar tout   # ou preparer, D1,D3…, surveiller
```
`preparer` : serveur neuf `--prod` (+ MiniJeuxTest.jar pour D4 ; ViaVersion pour le bot mineflayer de D5), discord.yml réglé comme le guide (actif,
port), `leqg reload`. `surveiller` : la boucle du bot (etat + evenements toutes les 10 s), affichée.

| Scénario | Ce qui est vérifié |
|---|---|
| P | discord.yml livré désactivé, port fermé tant qu'il l'est ; `leqg reload` l'allume ; secret.txt de 32 octets |
| D1 | `etat` (version, dernier tick, joueurs, maintenance, heure) ; `leqg diag` « Discord : relié » ; `leqg discord diag` (4 premiers caractères seulement, IP vue, horloge) ; arrêt console → `arret` (pas prévu) + `demarrage` (même journal, numéros suivis) ; le secret jamais dans les journaux ; `mise-a-jour` 2.4.1 → 2.5.0 ; `leqg reload` avec port changé (l'ancien fermé, le nouveau ouvert, la console le dit) ; module éteint puis rallumé par `leqg reload` sans faux arrêt ni démarrage |
| D2 | `leqg redemarrer 1m …` → `arret-prevu` (60 s, action, raison, par, fin) et compte à rebours dans `etat` ; `annuler` → `arret-annule` ; puis jusqu'au bout : le serveur s'arrête à ~60 s, au retour `arret` (prévu, redémarrage) puis `demarrage`, pas de faux plantage |
| D3 | `kill -9` → injoignable ; au retour `demarrage-apres-plantage` (dernière activité < 35 s avant le kill) + `demarrage` (`apresPlantage`), sans `arret` ; `leqg discord diag` le dit ; un 2e kill aussitôt après le redémarrage est encore vu (marqueur effacé au démarrage) ; un arrêt normal ensuite n'est pas un plantage |
| D4 | `mjtest figer 40` (thread principal bloqué) : l'API répond tout le temps, `maintenant − dernierTick` dépasse 30 s (« figé »), puis redevient frais |
| D5 | `leqg maintenance 15m rester …` → `maintenance` (fin, raison telle quelle avec `[clic](…)` et `@everyone`, par), `etat` ; `maintenance off` → `maintenance-fin` (par) ; maintenance de 20 s → `maintenance-fin` « prévue » ; `ban` / `unban` d'un absent → deux `sanction` ; **aucune commande journalisée** (`leqg info`, `list`, `say`, `leqg diag`, `time set`) |
| D10 | mauvais secret, message modifié, rejeu → 404 vides ; horloge +2 min → « horloge » chiffré ; op `console` → « inconnue », rien d'exécuté ; op `lier` (à venir) → « inconnue » ; corps de 70 Kio, `GET /`, autre chemin → 404 sans rien qui trahisse LEQG ; connexion lente fermée à ~5 s ; 16 connexions lentes : la suivante est fermée, le bot repasse 5 s après ; `adresses-autorisees` (refusée / acceptée sans rouvrir le port) ; 20 échecs depuis 127.0.0.2 → ignorée même avec le bon secret, 127.0.0.1 passe, une seule ligne en console, `leqg discord diag` compte tout, `leqg discord debloquer` ; `secret nouveau` (dit où, jamais le secret ; l'ancien ne marche plus) ; aucun événement ajouté par les attaques ; TPS normal |
| DJ | nouveau `LEQG.jar` (2.5.1-test, `jar-autre-version.py`) posé **serveur allumé** : `jar-en-attente` en moins de 5 min, `etat.jarEnAttente`, l'API (en mémoire) répond toujours ; `leqg redemarrer 1m …` : au retour `arret-prevu`, `arret`, `demarrage`, `mise-a-jour` 2.5.0 → 2.5.1-test, même journal |
| DS | data.yml et data.yml.bak illisibles : le module démarre quand même, `etat.modeSecurite`, événements `arret`, `demarrage`, `mode-securite` ; data.yml rendu → normal |

**Non-interférence** : les bancs existants rejoués avec le module **actif** (discord.yml : `actif: true`, un port), et
le faux bot en `surveiller` qui interroge le serveur toutes les 10 s pendant tout le banc (`tools/dev/discord/serveur-actif.sh
<dossier> <jeu> <rcon> <api> <jar> [MiniJeuxTest.jar]` : serveur neuf `--prod`, discord.yml réglé, MiniJeuxTest.jar et
`jeux.essai.visible: true` pour B), puis `RCON=… API=… node tools/dev/discord/faux-bot.js <dossier> - surveiller`.

Résultats du 02/12/2026 (Paper 26.3 build 264, serveurs neufs `--prod`, plugin 2.5.0) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 716/716 (dont 35 du module discord et des événements) |
| Tests Python · `check-config.py` | 127 OK (2 sautés) · 69 contrôles |
| `node --test tools/dev/discord/client.test.js` · `vecteurs.js --verifier` | 6/6 · 2 copies à jour |
| `faux-bot.js tout` (P, D1, D2, D3, D4, D5, D10, DS) | 80/80 (une 1re série avait trouvé des défauts **du banc** : `server.pid` est celui de `timeout`, pas de Java, pour le `kill -9` ; l'état publié chaque seconde lu trop tôt ; `ban` d'un joueur jamais venu : réparés) |
| `faux-bot.js DJ` | 6/6 |
| `faux-bot.js D10` seul, machine calme | 24/24, TPS 19,9 pendant les attaques (pendant les séries en parallèle des autres bancs, la machine chargée descendait à ~10 TPS : sans lien avec l'API, le jeu tourne à 19,9 seul) |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`), **module actif** + faux bot qui interroge toutes les 10 s | 137/137 ; le faux bot a vu 17 démarrages dont 14 après plantage (B7, B8), 2 arrêts, le mode sécurité (B10), jamais de faux « figé » |
| `moderation.js tout` (M1-M11), **module actif** + faux bot | 59/60 puis 60/60 : M3 cherchait « v2.4.1 » écrit en dur dans le MOTD (corrigé en `v2.x.y`) ; le faux bot a reçu 11 `maintenance`, 9 `maintenance-fin`, 24 `sanction`, 4 `arret`, 5 `demarrage` |


### Contre-vérification sceptique de la L1 (02/12/2026)

Nouveaux outils : `tools/dev/discord/attaques.js` (attaques en plus de D10, sur un serveur préparé par
`faux-bot.js preparer`) et `tools/dev/bot/maj-guide-250.js` (mise à jour 2.4.1 → 2.5.0 rejouée selon le guide § 14).

```bash
API=26303 RCON=26302 BOT_API=<bot-leqg>/src/features/minecraft/api.js node tools/dev/discord/attaques.js <dossier> tools/dev/discord/client.js
LEQG_TEST_CACHE=<cache> PORT=… RCON=… API=… node tools/dev/bot/maj-guide-250.js <dossier> <LEQG-2.4.1.jar> <LEQG-2.5.0.jar> \
  <leqg-pack.txt de la 2.4.1> <MiniJeuxTest.jar> <bot-leqg>/src/features/minecraft/api.js
```

Trouvé et réparé (commit « une adresse ne peut plus occuper toutes les places de l'API ») :
- **une seule adresse qui envoie lentement bloquait le bot à 100 %** (A4 : 0 requête du bot sur 30 pendant 30 s) →
  4 connexions à la fois au plus par adresse, et une connexion trop lente compte comme un échec (A4 : 30/30) ;
- une attaque depuis 800 adresses écrivait **800 lignes** dans la console → 5 lignes par 10 minutes puis un résumé
  (A5 : 4 lignes + 1) ; `leqg discord diag` n'en liste que 10 ;
- une requête captée juste avant un `leqg reload` qui change le port pouvait être **rejouée** après (A8 : 200 avec
  l'état) → requêtes datées d'avant la réouverture refusées (« horloge »).
Côté bot (branche `minecraft`) : une seule réponse « horloge » (redémarrage du serveur avec un VPS un peu en retard)
postait une fausse alerte dans 🤖・Logs-bot → alerte à la 3e de suite.

| Banc (plugin réparé) | Résultat |
|---|---|
| JUnit | 719/719 (3 de plus) |
| Tests Python · `check-config.py` · `client.test.js` · vecteurs | 127 OK (2 sautés) · 69 · 6/6 · 2 copies à jour (et identiques à celle du bot) |
| `attaques.js` (A1-A10) | 55/55 (avant réparation : 48/49 sans A8, A8 5/6) ; aucun JSON piégé (60 000 `[`, nombres géants, binaire, UTF-8 invalide…), aucune méthode, aucun chemin ni début TLS/SSH ne donne autre chose qu'un 404 vide ; flot de 219 000 requêtes à mauvais secret depuis 800 adresses : pire dernier tick 198 ms, mspt 0,4-0,6 ; flot de requêtes valides : mspt 0,4 ; secret dans aucun journal ni dans la console, aucune pile d'exception |
| Port déjà pris au démarrage | « le port … ne s'ouvre pas … Le reste de LEQG marche normalement », LEQG prêt avec tous ses modules, `leqg diag` le dit |
| `faux-bot.js tout` (P, D1-D5, D10, DS, DJ) | 86/86 |
| `maj-guide-250.js` (2.4.1 → 2.5.0, `LEQG.jar` remplacé serveur allumé, `leqg redemarrer`, puis activation) | 42/42 : `discord.yml` créé désactivé, **aucun port de plus** tant qu'il l'est, « Tout est en ordre ✔ » avant et après l'activation, lignes de la console du guide, secret en 600 jamais affiché, le client du vrai bot passe, survie identique (NBT, coffre de l'Ender, progrès) ; à l'activation le journal est vide (ni « demarrage » ni « mise-a-jour » : le module n'a jamais tourné avant) |
| `maj-a-chaud.js sur-place` (2.5.0 → 2.5.1-test, module éteint) | 39/39 |
| `minijeux-banc.js tout`, module actif + faux bot | 137/137 (faux bot : 17 démarrages dont 14 après plantage, mode sécurité) |
| `moderation.js tout`, module actif + faux bot | 60/60 (24 sanctions, 5 maintenances) |
| Tous les journaux d'événements des bancs | seulement les types prévus ; aucun champ de commande ni de chat (une raison de sanction « spam dans le chat » est la raison écrite par l'admin) |
| Bot : `npm test` | 61/61 (2 de plus : « horloge » isolée, serveur éteint 8 h = un seul message) |
| Bot : `banc-minecraft.js tout` contre le plugin réparé | 39/39 |
| Croisement des deux clients Node (référence et bot) sur 2 000 tirages | identiques octet pour octet |

## Discord L2 : liaison des comptes et stats (2.5.1)

Contrat : `docs/dev/DISCORD.md` § 14.8 à 14.11. Toujours hors Discord (faux bot).

**Hors jeu (JUnit)** : `CodesLiaisonTest` (alphabet sans confusion, saisie tolérante, 10 min, usage unique, un
nouveau code annule l'ancien, 5 essais par compte Discord et par heure, 30 en tout → fermé 1 h, déblocage),
`LiensTest` (unicité des deux côtés, relecture, doublon à la lecture = le plus ancien gardé, fichier illisible mis de
côté et `.bak` relu), `OperationsLiaisonTest` (lier, délier, admin-lier d'un joueur hors ligne, admin-délier, refus,
nom Discord nettoyé, événements `lien`/`delien` avec `equipe: true`, avis au joueur), `OperationsDiscordTest` (ops
L2 et `par`, liste `ops` dans `etat`, ops à venir sans échec), `IsolationTest` (survie / mini-jeux : passages,
déconnexion, plantage avec stats plus anciennes ou plus récentes, deux séjours, stats non cumulées),
`StatsVanillaTest` (fichier du jeu, les 86 statistiques et leurs identifiants figés dans
`stats/cles-vanilla-26.3.txt`), `CompteursTest` (sommes, max, min, ensembles, fichiers, fichier abîmé, 8 fils),
`InstantanesTest` (créneau de 20 h à Paris, heure d'été, purge, différence de la semaine, causes de mort),
`ReglagesDiscordTest` (nouveaux réglages), `ConfigUpdatesTest` (discord.yml de la 2.5.0 remplacé s'il n'a pas été
touché, gardé s'il a été allumé).

**Sur un vrai serveur** (`faux-bot.js`, avec `MJTEST=MiniJeuxTest.jar` : `mjtest stat <joueur> <STATISTIC> <n>
[sous-type]` ajoute à une stat de Minecraft) :

| Scénario | Ce qui est vérifié |
|---|---|
| D7 | `etat.ops` ; `/discord lier` (code `K7M-Q2P`, « ne le donne à personne », 10 minutes) ; `lier` en minuscules : ok, message en jeu (« lié à @… », « Ce n'est pas moi → délier », « Ce que ça change ») ; code réutilisé refusé ; « déjà lié » en jeu ; 5 codes faux → `trop-d-essais` ; `liens` ; `delier` depuis Discord + message en jeu ; `admin-lier` sans `par.admin` refusé, joueur jamais venu refusé, joueur **hors ligne** lié, `compte-deja-lie` ; à sa connexion, « Pendant ton absence … un admin a lié ton compte » ; `leqg discord delier` (console) + message en jeu ; `leqg discord liens` ; événements `lien`, `delien`, `lien` (admin), `delien` (admin), `lien`, tous `equipe: true`, aucune commande dans le journal ; 30 codes faux → `bloque`, « liaisons fermées » en jeu, `leqg discord diag`, `debloquer` ; liens relus après un redémarrage |
| D8 | survie et mini-jeux séparés : stats ajoutées en survie puis aux mini-jeux (`/minijeux`), retour (`/survie`), déconnexion aux mini-jeux (stats lues dans le fichier), retour à la connexion, `kill -9` en plein mini-jeu puis retour : la survie ne bouge jamais ; la photo du départ est sur le disque avant le plantage ; compteurs du QG (messages : le nombre seulement, sessions), fichiers des compteurs |
| D9 | `stats` par compte Discord, uuid, pseudo ; jamais de position ; joueur hors ligne (fichier, `chiffresDe`) ; jamais venu ; pas lié ; période inconnue ; instantané du jour écrit une minute après le démarrage, que des nombres ; `semaine` (avec un instantané d'il y a 8 jours) ; `stats-tous {depuis}` (tous les joueurs, liens, différence, survie séparée) ; date mal écrite ; 40 requêtes d'affilée : TPS et dernier tick normaux, photo des stats d'un joueur en quelques ms |

Résultats du 02/12/2026 (Paper 26.3 build 264, serveurs neufs `--prod`, plugin 2.5.1) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 764/764 (46 de plus que la 2.5.0 : codes, liens, ops de liaison et `OperationsDiscord`, isolation, stats du jeu, compteurs, instantanés, réglages, `discord.yml` 2.5.0 → 2.5.1) |
| Tests Python · `check-config.py` · `client.test.js` · vecteurs | 127 OK (2 sautés) · 69 · 6/6 · inchangés, identiques à la copie du bot |
| `faux-bot.js` D7 seul | 30/30 |
| `faux-bot.js` D8 + D9 (machine calme) | 25/25 ; photo des stats d'un joueur en 1,6 à 3,6 ms, `stats-tous` en ~150 ms, TPS 19,4-19,7 |
| `faux-bot.js` P + D1-D5, D7-D10, DS, DJ (serveur neuf), **en même temps** que B et M | 135/136 : seul D9-14 raté, TPS 14,5 et photo en 20,8 ms pendant que 4 serveurs tournaient sur la machine (repassé seul : 2,4 ms, TPS 19,7) |
| `minijeux-banc.js tout` (B1-B12), module actif + faux bot qui interroge | 137/137 (faux bot : 17 démarrages dont 14 après plantage, mode sécurité) |
| `moderation.js tout` (M1-M11), module actif + faux bot | 60/60 |
| `spleef-banc.js S1` (vraie partie à 3) | 45/45 ; compteurs `mj.spleef.parties` 1 chacun, `victoires` 1, `elimine` 2 |
| Mise à jour 2.5.0 → 2.5.1 (façon simple du guide § 14 : jar posé serveur allumé, `leqg redemarrer 1m`) | `discord.yml` jamais touché : remplacé (copie dans `anciens/`), « Tout est en ordre ✔ » au redémarrage suivant (au 1er, seulement un ⚠ TPS dû à la machine chargée) ; `discord.yml` allumé : gardé tel quel, modèle dans `modeles/`, ⚠ « tu l'as modifié… », l'API répond (mêmes mot de passe et port, `ops` de la L2) ; supprimer `discord.yml` + `leqg reload` + remettre `actif`/`port` + `leqg reload` : l'avertissement disparaît, l'API répond |
| Vrai client 26.3 (`lang:fr_fr`, captures `l2-cap/`) | `/discord lier` : « 🔗 Ton code : 5M5-MXP (clique pour le copier) », « Sur le Discord du QG, tape : /minecraft lier code:5M5MXP », « Il marche 10 minutes, une seule fois. Ne le donne à personne, même pas à un admin. » ; après `lier` : « ✔ Ton compte est lié à Discord : @leqg_test (nom d'utilisateur Discord). », « Ce n'est pas toi ? [Ce n'est pas moi → délier] » (rouge, souligné), « Ce que ça change » ; `/discord` : « Ton compte est lié à @leqg_test depuis le 02/12/2026. » ; hors ligne, `admin-delier` puis `admin-lier` : à la connexion, après l'accueil, « Pendant ton absence (02/12/2026) : … a délié ton compte … » et « … a lié ton compte au compte Discord @leqg_test2. » (au premier essai ces avis passaient avant « Bon retour au QG » : envoyés maintenant 10 s après la connexion) |


## La vraie tête du skin dans les stats (2.5.2)

Contrat : `docs/dev/DISCORD.md` § 14.10 (champ `skin {url, modele}` de `stats` et `stats-tous`). Le serveur du banc
est hors ligne : les bots n'ont pas de textures. Le plugin de test pose donc la propriété comme SkinsRestorer :
`mjtest textures <joueur> <base64|aucune>` (`Player#setPlayerProfile`).

**Hors jeu (JUnit, `SkinsTest`)** : décodage d'une vraie propriété (base64 → JSON → `textures.SKIN.url`, metadata
`slim` / absent → `classic`), base64 coupé ou sans `=`, règle d'hôte (seulement `textures.minecraft.net`, `http` →
`https`, refus d'un autre hôte, d'un hôte qui finit pareil, d'un port, d'un identifiant, de paramètres, d'un fragment,
de `..`, d'un hex vide, non hex ou de plus de 128 caractères, de `ftp:`, `file:`), propriété abîmée ou trop grande,
valeur gardée hors ligne et relue, profil sans textures qui n'efface rien, fichier abîmé mis de côté, entrées
douteuses ignorées à la lecture, 8 fils.

**Sur un vrai serveur** (`faux-bot.js D11`, avec `MJTEST`) :

| Scénario | Ce qui est vérifié |
|---|---|
| D11 | bot sans textures : pas de champ ; textures posées (adresse en `http`) : `stats` rend `{url en https, modele slim}` tout de suite ; `stats-tous` pareil, et pas de champ pour un joueur sans textures ; rien du skin dans les instantanés ; hôte refusé : le skin connu reste ; nouveau skin sans metadata : `classic` ; textures retirées : la dernière valeur reste ; skin changé sans demande de stats : vu dans la minute et écrit dans `stats/skins.json` ; hors ligne : gardé ; après un redémarrage : relu ; joueur jamais vu avec des textures : pas de champ ; reconnecté sans textures : gardé ; `skins.json` abîmé : avertissement, `.illisible`, `stats` répond sans skin, puis le skin revient dès qu'il est vu |

Résultats du 03/12/2026 (Paper 26.3 build 264, serveurs neufs `--prod`, plugin 2.5.2, jusqu'à 3 serveurs en même temps) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 774/774 (9 de plus : `SkinsTest`) |
| Tests Python · `check-config.py` · `client.test.js` | 127 OK (2 sautés) · 69 · 6/6 |
| `faux-bot.js` préparation + D7, D8, D9, D11 (même serveur) | 75/76 : seul D7-17 raté (l'avis « Pendant ton absence » part 10 s après la connexion, le banc attendait 10 s sur une machine chargée ; délai du banc porté à 20 s) ; D11 16/16, D8 + D9 sans raté |
| `faux-bot.js` préparation + D7 (serveur neuf, délai de 20 s) | 35/35 |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`) | 137/137 |
| `maj-a-chaud.js` 2.5.1 (jar du pack publié) → 2.5.2, `sur-place` | 39/39 ; au démarrage de la 2.5.2, aucun fichier de réglages mis à jour |
| 2.5.1 avec `discord.yml` allumé → 2.5.2 | API rouverte sur le même port, aucun avertissement sur `discord.yml` (aucun fichier de réglages ne change : pas de nouvelle empreinte dans `PublishedConfigs`) ; `leqg diag` : seulement « le bot n'est pas encore passé » et le TPS de la machine chargée |

Pas vérifié ici : un vrai skin de Mojang ou de SkinsRestorer sur un serveur en ligne (le format de la propriété est le
même que celui des tests, qui reprennent la forme exacte de Mojang) ; le dessin de la tête côté bot (banc du bot).

### Contre-vérification sceptique de la 2.5.2 (plugin `leqg33/skin` et bot `minecraft-skin`)

Réparé (un test pour chaque, qui échoue sans la réparation) :
- plugin : des textures lisibles **sans** `SKIN` (skin par défaut : compte sans skin, `/skin clear` de SkinsRestorer)
  gardaient l'ancien skin pour toujours → il est oublié (`SkinsTest.skinParDefautOublieLAncien`, banc D11-17) ;
- bot : `urlTexture` acceptait des formes que l'analyseur d'URL corrige en silence (`:443`, `?` ou `#` vides, `./`,
  `x/../`, barres inverses, retour à la ligne dans l'hôte) alors que le contrat dit « même règle que le plugin » →
  forme exacte exigée ; une image annoncée trop grosse laissait la connexion ouverte → corps annulé.

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 775/775 |
| `npm test` du bot | 92/92 |
| `faux-bot.js` préparation + D7, D8, D9, D11 (serveur neuf) | P 5/5, D7 30/30, D8 10/10, D9 15/15, D11 17/17 (D9 lancé seul doit recevoir `ISA=` le pseudo de D8 : le nom est tiré de l'heure à chaque lancement) |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`) | 137/137 |
| `maj-a-chaud.js` 2.5.1 (jar du pack publié) → 2.5.2, `sur-place` | 39/39 |
| Guide § 14 rejoué, `discord.yml` jamais touché (2.5.1 neuf → jar et `leqg-pack.txt` remplacés serveur allumé → `leqg redemarrer 1m mise à jour` → relance) | « Nouvelle version de LEQG posée (2.5.2) », puis `Tout est en ordre ✔` |
| Guide § 14 rejoué, `discord.yml` allumé en 2.5.1 | après la mise à jour : API rouverte sur le même port, seul avertissement « le bot n'est pas encore passé » (déjà là en 2.5.1), aucun sur `discord.yml` |
| Vraie propriété `textures` de Mojang (Notch, 64×32) | décodée pareil par `Skins.depuisTextures` et par le bot (`http` → `https`) ; le bot télécharge la vraie image en ≈ 0,4 s ; visage de la carte identique pixel pour pixel à l'image décodée à part (calque entièrement opaque d'un 64×32 ignoré, comme en jeu) |
| `textures.minecraft.net` qui ne répond jamais | la carte part en ≈ 5,1 s avec la tête de repli |

## Contre-vérification sceptique de la L2 (2.5.1)

Plugin `leqg32/discord-l2` (après réparations), bot `minecraft-l2`. Nouveau banc : `tools/dev/discord/sceptique-l2.js`
(X1 vraie partie de Loup-Garou, X2 `liens.yml` puis `.bak` abîmés, X3 `kill -9` juste après des liaisons, X4
`stats-tous` avec 50 joueurs factices hors ligne et 5 en ligne) ; côté bot : `scripts/compat-plugin-250.js` (bot L2
contre un vrai plugin 2.5.0).

Réparé : `admin-delier {joueur}` et `leqg discord delier <pseudo>` délient le joueur qui porte ce pseudo **aujourd'hui**
(avant : celui dont le lien gardait ce pseudo, peut-être un autre après un changement de pseudo) ; `/me` n'est plus
compté comme message privé ; l'instantané de 20 h ne peut plus rester bloqué (drapeau « en cours » levé avant le
relevé) ; bot : `/minecraft compte` contre un plugin 2.5.0 dit « pas encore la version 2.5.1 » (au lieu de « tape
/discord lier »), test des outils admin avec la vraie permission Administrateur.

| Banc | Résultat |
|---|---|
| JUnit · Python · `check-config.py` · `client.test.js` · vecteurs | 765/765 · 127 OK (2 sautés) · 69 · 6/6 · identiques (plugin, outils, bot) |
| `faux-bot.js` P, D1-D5, D7-D10, DS, DJ (3 serveurs en même temps) | 135/136 : D9-14 (TPS 14,6, photo 2,1 ms) dû à la charge ; D7-D9 repassés au calme : 55/55 (D9-14 : TPS 20, photo 3,0 ms) |
| `attaques.js` | 53/55 en même temps que les autres bancs (A8 : le port « nouveau » était pris par un autre serveur du banc) ; A8, A9 repassés : 5/5 |
| `minijeux-banc.js tout` (B1-B12), module actif + faux bot | 137/137 ; aucun compteur `mj.essai` |
| `moderation.js tout`, module actif + faux bot | 60/60 |
| `bedwars-banc.js W1`, module actif | 54/54 ; `bedwars.kills`, `bedwars.lits-detruits`, `mj.bedwars.parties|victoires|eliminations|elimine`, `bedwars.morts` justes ; rien des mini-jeux dans la survie |
| `sceptique-l2.js` X1-X4 | X1 13/13, X2 7/7, X3 2/2 (4 liaisons sur 4 gardées), X4 6/6 au calme (110 joueurs, 4 `stats-tous` en parallèle en 2,4 s, 8 Mio, TPS 19,3 → 19,6, photo 2,1 ms) |
| `maj-a-chaud.js` 2.5.0 → 2.5.1 (sur place) | 39/39 |
| Guide § 14 (jar posé serveur allumé + `leqg redemarrer`) | `discord.yml` jamais touché : 7/8 (seul ⚠ TPS de la machine chargée) ; `discord.yml` allumé : 8/9 (⚠ « tu l'as modifié », attendu et expliqué par le guide), l'API répond avec les ops de la L2 |
| Bot `npm test` | 82/82 |
| Bot L2 `banc-minecraft.js tout` contre la 2.5.1 | 76/76 |
| Bot L1 de production (`base-bot-roles-perso`) `banc-minecraft.js tout` contre la 2.5.1 | 37/39 : les 2 ratés attendent le texte « 2.5.0 » (le bot affiche bien « 2.5.1 ») ; `lien`/`delien` ignorés (aucun envoi) |
| Bot L2 contre un plugin 2.5.0 (`compat-plugin-250.js`) | 11/11 : pas d'exception, « pas encore la version 2.5.1 », bot pas bloqué |

## Ce qu'on ne peut pas tester ici

- Une vraie coupure de courant (le `kill -9` ne simule qu'un plantage du processus ; l'écriture forcée sur le disque
  couvre le reste).
- Le micro (pas de carte son : le client dit « Microphone non disponible ») : la transmission radio est vérifiée
  avec de faux clients vocaux (`social-e2e.js`, `voice-e2e.js`). Le son que joue le vrai client, lui, s'écoute
  dans un fichier WAV (« Avec un vrai client »).
- Les écrans du panneau de Minestrator et son vrai réseau.

## Inventaire et fiche pour les admins Discord, radio rouge de la meute (2.5.3)

Contrat : `docs/dev/DISCORD.md` § 14.12 (ops `inventaire` et `fiche`, admins seulement, joueur non prévenu, rien de
journalisé). Radio de la meute : `minecraft:red_dye`, modèles `leqg:talkie_meute` / `leqg:talkie_meute_allume`
(pack `leqg-ressources-7322700884e6`).

**Hors jeu** : `NbtEtVuesAdminTest` (lecteur NBT du fichier d'un joueur hors ligne : gzip, découpage d'un objet tel
quel + `DataVersion`, fichier tronqué ou trop imbriqué ; forme JSON : nettoyage des noms, enchantements, usure,
contenu à un seul niveau, dimensions, lien squaremap, effets), `OperationsDiscordTest` (ops servies), `ConfigUpdatesTest`
(`config.yml` 2.5.2 jamais modifié → remplacé), `ReglagesEtTextesTest` (radio de la meute rouge, avec ou sans pack),
`test_ressources.py` (définition `red_dye.json`, repli vanilla, texture bien rouge, comparaison au vrai client).

**Sur un vrai serveur** (`faux-bot.js D12,D13,DLG`, avec `MJTEST` : `mjtest remplir` donne l'état riche) :

| Scénario | Ce qui est vérifié |
|---|---|
| D12 (25) | sans `par` / non admin → `admin` ; jamais venu → `inconnu` ; uuid mal écrit → `forme` ; Discord non lié → `pas-lie` ; en ligne (pseudo en minuscules) : épée renommée avec Tranchant V, Butin III, usure [50, 2031] ; boîte de Shulker ouverte ; sac ; livre écrit (titre seulement, jamais les pages) ; élytres [300, 432] ; livre enchanté ; armure, main secondaire, coffre de l'Ender ; par uuid identique ; **aux mini-jeux** : `coffre-survie`, même inventaire de survie alors que le joueur n'a plus son épée sur lui ; parti aux mini-jeux (hors ligne) : toujours le coffre ; hors ligne en survie : `fichier`, même inventaire, même case tenue ; fichier du joueur abîmé → `hors-ligne` avec la raison ; le joueur n'est pas prévenu (même à sa connexion) ; rien dans le journal des événements ni dans celui du serveur |
| D13 (16) | refus `admin` ; en ligne : surface, X/Z, regard « Sud-ouest », lien squaremap exact, vie 13,5/24, niveau 37, biome, vision nocturne infinie, vitesse niveau 3, connecté depuis, pas de partie ; au Nether : `minecraft_the_nether` ; aux mini-jeux : monde `minijeux`, survie du coffre (position de départ, vie 13,5) ; hors ligne aux mini-jeux puis en survie (`fichier` : position, vie, niveau, effets, lien) ; `carte.lien` vide : pas de lien ; joueur pas prévenu ; rien dans les journaux |
| DLG (10) | vraie partie de Loup-Garou (4 bots) : `fiche` et `inventaire` d'un participant refusés (`loupgarou`) même à un admin ; joueur hors partie : donné ; radio du loup `red_dye` « leqg:talkie_meute_allume », radio du village `echo_shard` « leqg:talkie_allume », pas de radio rouge pour un villageois ; `stats-tous` marque `loupGarou: true` les 4 participants, même celui qui vient de se déconnecter, et pas les autres (DLG-7, contre-vérification) ; après `leqg lg arreter` : plus personne marqué (DLG-8), de nouveau donné, plus de radio rouge |

Pièges du banc : `data get entity … Inventory` abrège les composants (`{"minecraft:custom_model_data":...`) : lire le
modèle par un chemin précis (`Inventory[{id:"minecraft:red_dye"}].components."minecraft:custom_model_data".strings[0]`) ;
la nuit, un zombie tuait le joueur du banc (D12/D13 : jour et paisible) ; `gamerule natural_health_regeneration`
(nom en 26.3) coupée pendant D13 pour garder la vie exacte ; « attends encore N s » après des dégâts : D13 réessaie le
départ aux mini-jeux.

Noms des mondes de squaremap 1.4.4 (Paper 26.3) vérifiés dans `plugins/squaremap/web/tiles/settings.json` d'un banc :
`minecraft_overworld`, `minecraft_the_nether`, `minecraft_the_end` (paramètre `world=` du lien).

**Vrai client 26.3** (portablemc + Xvfb, pack de ressources servi en local, adresse changée dans `config.yml`) : question
du pack, Oui ; barre et main : radio du village éteinte (écran noir) et allumée (écran vert « LEQG », voyant vert),
radio de la meute **rouge** éteinte et allumée, colorant rouge vanilla à côté (ce que voit un joueur sans le pack).
Captures : `<scratchpad>/l4/cap/mains.png` et `barre-zoom.png`.

Résultats du 03/12/2026 (Paper 26.3 build 264, serveurs neufs `--prod`, plugin 2.5.3, jusqu'à 3 serveurs en même temps) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 782/782 |
| Tests Python · `check-config.py` | 130 OK (3 sautés ; avec `LEQG_CLIENT_JAR` : OK) · 69 |
| `faux-bot.js` préparation + D7, D8, D9, D11, D12, D13, DLG (même serveur) | 121/121 (P 5, D7 30, D8 10, D9 15, D11 17, D12 25, D13 16, DLG 8) |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`) | 137/137 |
| `lg1-preparation.js` (radios distribuées, modèles le jour et la nuit) | 55/55 (un premier passage : LG1-6 refusé, « Trop loin de ta maison (6 blocs) » : refus pour la hauteur, bot mal posé sur une machine chargée ; voir les limites) |
| `lg4-partie.js` (+ compteurs `lg.devorations`, `lg.premiere-nuit`) | 48/48 |
| `maj-a-chaud.js` 2.5.2 (jar du pack publié `536ebb87…`) → 2.5.3, `sur-place` | 39/39 ; `config.yml` mis à jour au démarrage de la 2.5.3 |
| Guide § 14 « Passer de la 2.5.2 à la 2.5.3 » rejoué (2.5.2 neuf → jar et `leqg-pack.txt` remplacés serveur allumé → `leqg diag` → `leqg redemarrer 1m mise à jour` → relance) | « Nouvelle version de LEQG posée (2.5.3) », arrêt « Minestrator le relance tout seul », `config.yml mis à jour…`, nouveau pack `7322700884e6` dans `config.yml`, `Tout est en ordre ✔` |

**Contre-vérification sceptique (03/12, soir)** : `stats-tous` marque `loupGarou: true` les participants d'une
partie pas finie, même déconnectés (DLG-7/DLG-8) ; regard de survie dans la fiche d'un joueur aux mini-jeux
(D13-10b) ; `LieuxTest` : refus de l'entrée pour la hauteur (« Trop haut/bas par rapport à ta maison »). Résultats :
JUnit 782/782 ; `faux-bot.js` préparation + D12, D13, DLG 5 + 25 + 17 + 10 ; `lg1-preparation.js` 55/55 ; banc du bot
(`banc-minecraft.js M0,M13,M12`, bot `minecraft-l3`) 22/22 ; guide § 14 rejoué (2.5.2 publiée → 2.5.3, `config.yml mis à
jour…`, pack `7322700884e6`, `Tout est en ordre ✔`). Non rejoués après ces réparations (sans lien avec elles) :
B1-B12, LG4, maj-a-chaud.

Réparé pendant les bancs : le coffre de survie garde **toutes** les cases « extra » de l'inventaire (3 en 26.3, la
main secondaire d'abord) ; `survieGardee` exigeait une seule case → `coffre-illisible` pour tout joueur aux mini-jeux
(D12-17).

## Le Loup-Garou « tranquille » en rond, aux mini-jeux (2.6.0)

Conception : `docs/dev/LOUP-GAROU.md` § 17. Jeu `loupgarou` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.loupgarou`) ;
la logique des rôles est celle du Loup-Garou en temps réel (`fr.leqg.loupgarou.coeur`), le meneur automatique
(`Meneur`) est pur (sans Bukkit) et parle au jeu par l'interface `Meneur.Sortie`.

**Hors jeu** : `MeneurTest` (parties entières jouées par le meneur seul, de 4 à 15 joueurs dans les trois modes : le
village gagne s'il trouve les loups, les loups gagnent si le village se trompe ; vote du mode et trop peu de joueurs ;
la nuit, les loups se parlent et les autres dorment ; un joueur qui part meurt et la partie continue, le dernier loup
qui part fait gagner le village ; le Chasseur tire avant de rejoindre les morts ; seul le camp gagnant est compté
vainqueur ; une partie « prise à son temps » dure de 8 à 25 minutes ; `LGR_TRACE=1` affiche la trace), `CarteEtCompositionsTest` (compositions de 4 à 15 sans erreur ; une souche sous chaque place, rien à
hauteur de tête, chaque place tournée vers le feu et à 2 blocs au moins des autres ; même graine = même carte ; durée
maximale large), `VoiceRouterTest` (salles `lg:<partie>/village|meute|morts|dort/<uuid>` : les morts entendent toutes
les salles de leur partie, personne n'entend un dormeur, l'écoute admin saute un admin assis à la table),
`MondesEtReglagesTest` (`jeux.loupgarou` livré et abîmé : valeurs bornées, `perso` → `vote` avec un avertissement),
`ConfigUpdatesTest` (`minijeux.yml` 2.5.3 jamais modifié → remplacé).

**Sur un vrai serveur** : `tools/dev/bot/lg-rond-banc.js <port> <rcon> <dossier> <dossier-de-travail> tout` (serveur
`--prod` avec `MiniJeuxTest.jar` dans `plugins/` ; le dossier de travail contient le `tone.opus` des faux clients
vocaux). Les bots jouent **uniquement par les menus** (clic droit sur le livre, clic sur une tête ou un bouton),
guidés par leur ligne d'action. Avant chaque partie, le banc règle `minijeux.yml` (mode, temps courts) et fait
`leqg reload`.

| Scénario | Ce qui est vérifié |
|---|---|
| R1 (6 bots, mode voté) | arène : feu de camp, chacun sur une souche, tourné vers le feu, en aventure, livre en main ; titre du menu ; vote du mode dans le menu (Normal) ; rôle en privé ; places bloquées (on ne se lève pas) ; la nuit : les dormeurs aveuglés ne lisent pas la meute, leur chat ne part pas ; `/msg` refusé ; Maire élu ; débat lu de tous ; « Le village gagne ! », rôles révélés, retour au salon, arène supprimée, stats `mj.loupgarou.*` ; survie identique (relevé et copie NBT) |
| R2 (6 bots, `mode: simple`) | le village se trompe : « Les loups gagnent ! » ; un mort est spectateur, son chat ne va qu'aux morts, il lit le village ; pas de Maire en Simple ; survie identique |
| R3 (6 bots, `mode: normal`) | un joueur se déconnecte en pleine partie (il revient en survie avec ses affaires), un autre rentre par `/survie` ; la partie continue sans eux jusqu'au bout ; survie identique pour tous |
| R4 (7 bots, faux clients Simple Voice Chat) | la nuit, un loup n'est entendu que de l'autre loup, un dormeur de personne ; le jour, tout le monde s'entend ; un mort n'est entendu que des morts ; arrêt par l'admin (`leqg minijeux arreter tout`), retour au salon |
| R5 (6 bots + un op resté en survie ; contre-vérification sceptique) | `/msg @a` de l'op refusé tant qu'une partie tourne ; aucun `mj.loupgarou.role.*` dans les stats pendant la partie (70 s après la distribution, compteurs écrits) ; `save-all` puis `kill -9` en pleine nuit (dormeurs aveuglés, fichier du joueur = l'arène) : au redémarrage, tous en survie, survie identique (hors `XpSeed`/`LEAVE_GAME`), pas aveuglés, pas de livre, arène supprimée, aucun rôle compté, `leqg diag` sans orphelin ni erreur |

R1 vérifie aussi que le chat de la meute n'entre dans `logs/latest.log` qu'à la fin de la partie. `LGR_JAR` (le jar à
relancer après le kill -9 de R5) ; `LEQG_VOICE_PORT` pour `start-test-server.sh` (port UDP du vocal, sinon port + 1000).

Pièges du banc : le point 401 du monde du banc était dans l'océan (les bots se noyaient) : les bots attendent sur la
terre ferme vers (301, 321), tronçons forcés ; en paisible, la saturation remonte toute seule : le banc la remplit
(effet) puis l'enlève avant la photo « avant » ; les emojis 🔒/🔥 arrivent abîmés chez mineflayer (ViaBackwards) : le
banc ne s'y fie pas ; le titre d'une fenêtre est un composant JSON chez mineflayer ; les têtes du menu n'ont un
profil que si le joueur a des textures (sinon Paper interroge Mojang : erreurs 429 dans le journal).

**Vrai client 26.3** (portablemc + Xvfb, `lang:fr_fr`, pack de ressources refusé, 4 bots qui ne jouent pas) : file
d'attente puis « la partie commence dans 30 s (5 joueurs) » ; l'arène : le feu de camp au centre, les souches, les
maisons, le mât rayé de la radio, la bossbar « Loup-Garou — Choix du mode — 0:18 », le tableau de droite (temps,
joueurs en vie, étape, « Ton rôle : Voyante ») ; le menu du mode (trois choix + horloge) ; « Nuit 1 / Le village
s'endort… » puis l'écran noir et « ≈ Tu dors… » ; le menu de la Voyante ouvert tout seul (cinq têtes, carte de rôle,
horloge) ; le jour : « Élection du Maire », chacun debout sur sa souche, tourné vers le feu. Captures :
`<scratchpad>/cap-lgr/arene-jour.png`, `menu-mode.png`, `menu-voyante.png`, `nuit.png`.

Résultats du 03/12/2026 (Paper 26.3 build 264, serveurs `--prod`, plugin 2.6.0, jusqu'à 3 serveurs en même temps) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 802/802 |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 |
| `lg-rond-banc.js tout` | 152/153 : la seule erreur, R1 « stats » lues trop tôt (les compteurs sont écrits chaque minute, pas par `leqg save`) : le banc attend maintenant jusqu'à 75 s et vérifie que `mj.loupgarou.parties` a bien augmenté de 1 ; R1 relancé seul : 75/75. Détail : R1 75, R2 35, R3 25, R4 10 (+ 8 vérifications communes) |
| `minijeux-banc.js tout` (B1-B12) | 137/137 |
| `lg1-preparation.js` (Loup-Garou en temps réel, rien cassé) | 55/55 |
| Guide § 14 « Passer de la 2.5.3 à la 2.6.0 » rejoué (2.5.3 du pack publié `cd2dd72` neuf → `LEQG.jar` écrasé et `leqg-pack.txt` remplacés serveur allumé → `leqg diag` → `leqg redemarrer 1m mise à jour` → relance) | « Nouvelle version de LEQG posée (2.6.0) », arrêt « Minestrator le relance tout seul », `minijeux.yml mis à jour…` (copie dans `anciens/`), « 5 jeux (spleef, bedwars, buildbattle, loupgarou, essai) », `Tout est en ordre ✔` (après la minute de démarrage : ⚠ TPS tant que la machine était chargée) |

### Contre-vérification sceptique de la 2.6.0 (03/12/2026)

Relecture du code (`Meneur`, `PartieLoupGarou`, `MenuLoupGarou`, `SallesJeu`, chat et vocal) et attaques des cas
limites. Réparé, chacun avec son test :

| Problème trouvé | Réparation | Test |
|---|---|---|
| Les rôles (`mj.loupgarou.role.<rôle>`) étaient comptés **dès la distribution** : `/stat @ami` (ou `stats-tous`) montrait le compteur `role.loup-garou` monter en pleine partie | comptés à la fin seulement (`Meneur.rolesACompter`, en même temps que parties et victoires) ; partie arrêtée ou plantée : rien | `MeneurTest.lesRolesNeSontComptesQuALaFin`, R5, R1 |
| Le chat de la **meute et des morts** entrait tout de suite dans le journal du serveur (l'admin qui joue le voyait dans la console) | gardé et écrit à la fin de la partie, comme le Loup-Garou en temps réel ; le village reste écrit tout de suite | `MeneurTest.leJournalDuServeurAttendLaFinPourLaMeuteEtLesMorts`, R1 |
| Les **groupes du vocal** restaient ouverts dans un salon : un ami en survie, dans le même groupe, pouvait parler à l'oreille d'un dormeur ou d'un vivant | un salon ferme les groupes (`gameLocked`), avec le message habituel | `VoiceRouterTest.unSalonDeMiniJeuFermeLesGroupesDuVocal` |
| `/msg @a …` (sélecteur, ops) passait vers les joueurs de la partie | refusé dès qu'un joueur en ligne est dans un salon | R5 |
| Un clic part au tick suivant : « Prêt » cliqué à la fin du débat pouvait devenir un **vote blanc** (même case), un clic sur un menu redessiné visait l'ancien | clic ignoré si l'étape (`Meneur.tour`) ou l'action a changé, ou dans les 300 ms qui suivent un redessin du menu ouvert | `MeneurTest.leTourChangeAChaqueEtape` |
| Le Chasseur qui était aussi Maire : après son tir, le menu se fermait alors que la désignation du successeur l'attendait | le menu reste ouvert tant qu'une décision attend | (relu ; le meneur est couvert par `MeneurTest`) |

Résultats (Paper 26.3 build 264, serveurs `--prod` sur les ports 28300-28360, deux serveurs en même temps) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 806/806 |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 |
| `lg-rond-banc.js tout` | **201/201** : R1 77, R2 35, R3 33, R4 10, R5 46 |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`) | 137/137 |
| `lg1-preparation.js` | 55/55 |

Pas rejoué : le vrai client (aucun affichage n'a changé), le guide § 14 (aucun fichier de réglages n'a changé).

## Le TNT Run (2.7.0)

Jeu `tntrun` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.tntrun`) : `Effondrement` (le sol qui tombe, logique pure),
`PartieTntRun` (manches, double saut, affichage, stats), `EcouteurTntRun` (double Espace), trois cartes dessinées par
le code (`DessinQG`, `DessinMine`, `DessinNuages`, outils communs `Plateaux`, `Pieces`), choix et vote de la carte
(`CarteTntRun`), réglages `minijeux.yml` `jeux.tntrun` (`ReglagesTntRun`). Le compte des manches est commun avec le
Spleef (`fr.leqg.minijeux.jeu.Manches`).

**Hors jeu** : `TntRunTest` (19 tests : le sol tombe une seule fois, après le délai, même sous un joueur immobile, et
pas en plein saut ; les blocs sous les pieds au bord d'un bloc ; lecture, choix et dépouillement du vote des cartes ;
réglages ; taille des étages selon le nombre de joueurs ; pour les trois cartes et plusieurs graines : aucun état de
bloc inconnu de Minecraft, étages dans l'ordre et d'un seul tenant, colonne de jeu vide au-dessus de chaque étage, mur
invisible autour, apparitions sur l'étage du haut et écartées, spectateurs dans l'air au-dessus, décor riche (au
moins 30 matières, plus de 20 000 blocs), caractère propre à chaque carte, dessin en moins de 8 s ; depuis les retouches du directeur artistique (28 tests) : qui gagne une manche (`IssueManche` : le dernier debout, ceux tombés au dernier tick, manche nulle si tout le monde tombe au même tick, jamais de point sans bloc tombé, ordre de chute), quatre couleurs franches aux étages du QG, décor lointain et panneau « QG » au sud, Mine éclairée et ouverte au sud, spectateurs de la Mine qui ne traversent pas la paroi, mer de nuages basse et grande, sans gris),
`MondesEtReglagesTest` (`jeux.tntrun` livré et abîmé : valeurs bornées, carte inconnue → `auto`),
`ConfigUpdatesTest` (`minijeux.yml` 2.6.0 jamais modifié → remplacé ; empreinte 2.6.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/tntrun-banc.js <port> <rcon> <dossier> <jar> tout` (serveur `--prod` avec
`MiniJeuxTest.jar` dans `plugins/`, `LEQG_TEST_CACHE` défini pour le redémarrage de T4). Les bots courent en se
téléportant sur des blocs encore pleins ; le double saut se fait comme un vrai client (paquet « je vole » du double
Espace) ou par la plume (clic droit).

| Scénario | Ce qui est vérifié |
|---|---|
| T1 (4 bots, « Le QG ») | file, arène, attente immobile, plume ; le sol tient au début de la manche (double saut refusé pendant ce temps, « Attends que le sol tombe ! », plume gardée ; barre « TNT Run · Manche 1 sur 3 ») ; ensuite rester immobile ne sauve pas (on traverse les quatre étages) ; sable et TNT disparaissent sans explosion (aucune TNT allumée, aucun dégât) ; double saut à la plume et au double Espace (vol annulé, bond) ; éliminations ; pas de ligne de chat à chaque chute (la ligne d'action l'annonce), « Ordre de chute : … » à la fin de la manche ; manche gagnée par le dernier debout ; « Manche 2 sur 3 : c'est reparti ! » sans répéter les règles ; manche 2 : étages remis à neuf ; 2 à 0 : partie gagnée ; bilan ; salon ; revanche proposée ; stats `mj.tntrun.*` ; survie identique (copie NBT et relevé), aucune plume, aucune tombe |
| T2 (1 bot, « La Mine ») | entraînement lancé par l'admin : carte annoncée, chute jusqu'en bas en restant immobile, « Entraînement terminé. », bilan, salon, pas de revanche, survie identique |
| T3 (3 bots) | déconnexion en pleine manche puis reconnexion (survie identique), `/survie` du suivant : le dernier gagne par forfait |
| T4 (2 bots, « Les Nuages ») | `save-all` puis `kill -9` en pleine partie : au redémarrage, l'arène restée sur le disque est supprimée, chacun retrouve sa survie à la connexion |
| T5 | les trois cartes : chacune se crée sans état de bloc inconnu, annonce son nom, le bon sol sous les pieds ; un joueur du salon regarde (`/qg regarder`) depuis le point des spectateurs |
| T6 | réglages changés à chaud (sol solide 10 s, une manche de 30 s) : barre de boss « Le sol tient encore… » ; deux doubles sauts puis plus rien (la plume disparaît) ; au temps, les deux encore debout gagnent ensemble ; un double saut pendant que le sol tient est refusé et ne compte pas |
| T7 (3 bots immobiles, 1 manche) | jamais plusieurs gagnants à la fois quand tout le monde tombe : un seul (le dernier tombé, au tick près) ou manche nulle ; si personne n'a de point : « Personne n'a gagné de manche » ; « Ordre de chute » |

Pièges du banc : les compteurs sont écrits en arrière-plan (et chaque minute) : le banc attend jusqu'à 75 s que
`mj.tntrun.parties` ait augmenté de 1 avant de lire les autres ; un bot « riche » (`mjtest remplir`) a plus de 20 de
vie (bonus de vie max de ses affaires de survie) : le banc vérifie « au moins 20 » ; les deux doubles sauts de T1 se
font pendant que le sol tient (sinon le bot tombe déjà).

**Vrai client 26.3** (portablemc + Xvfb, `lang:fr_fr`, distance d'affichage 10, réglages du banc : `joueurs-min: 1`,
`sol-solide-secondes: 10`, `duree-manche-secondes: 600`) : un bot lance un entraînement et attend sur un bloc de
barrière au-dessus de l'arène pendant que le client regarde (`/qg regarder`), puis le client joue lui-même un
entraînement. Vu : la barre de boss (« Le sol tient encore 4 secondes : écarte-toi des autres ! », puis « TNT Run ·
Entraînement · 9:45 »), la ligne d'action (« Étage Sable · Doubles sauts ✦✦ »), la plume dans la main, le tableau
(« Entraînement : 9:54 », « 1 joueur en vie », sol restant de chaque étage, « Blocs tombés »), le titre « C'est
parti ! », la chute jusqu'en bas en restant immobile (« LEQGTest est tombé sous le dernier étage. », « Entraînement
terminé », « Entraînement : tu as tenu 0:15 et fait tomber 4 blocs. »), le retour au salon. Retouches faites après ces
captures (le directeur artistique, c'était nous) : enseigne du QG plus grande et au-dessus des toits, consoles et
lanternes sur les tours à la place des chaînes en marches (qui faisaient des pointillés), alcôve devant l'enseigne de
la Mine (la paroi cachait le L et le G), reflets blancs aux Nuages (les bleus ressemblaient à des trous), nuages hauts
abaissés (vus d'en dessous ils paraissaient gris d'orage), points des spectateurs du QG et des Nuages reculés.
Captures finales : `<scratchpad>/tntrun/qg-ensemble.png`, `qg-joueur.png`, `qg-jardin.png`, `mine-ensemble.png`,
`mine-joueur.png`, `mine-joueur-manche.png`, `mine-joueur-chute.png`, `nuages-ensemble.png`, `nuages-joueur.png`.

À savoir : en arrivant au point des spectateurs (loin au sud), le client n'a pas toujours reçu les chunks les plus
lointains du décor (le L de l'enseigne du QG, l'arc-en-ciel des Nuages) ; ils arrivent dès qu'il s'est approché du
centre (ce qui est le cas de tout joueur éliminé). Les captures « ensemble » ont été prises après un aller-retour.

**Retouches du directeur artistique (second passage, 28 points)** : un directeur artistique a joué les trois cartes
au vrai client (captures « avant » dans `<scratchpad>/tntrun/da/`) ; tout a été repris, puis revu au vrai client
(captures « après » dans `<scratchpad>/tntrun/apres/`, planches `avant-apres-qg.png`, `avant-apres-mine.png`,
`avant-apres-nuages.png`, `avant-apres-vote.png`). Vu au vrai client après les retouches : infobulle du menu (« Cartes :
le QG, la Mine et les Nuages (au vote) »), « Pas de préférence : la carte sera tirée au sort parmi les trois. », plume
sans nom qui s'affiche, « Attends que le sol tombe ! » (double saut refusé pendant que le sol tient, plume gardée),
« Le sol tombe ! », « Ami4 est tombé · 2 joueurs en vie », « Éliminé ! », « Manche 1 : Ami1 ! » puis « Ordre de
chute : … » et « Manche 2 sur 3 : c'est reparti ! », « Ami1 gagne ! » sans nouvelle périmée dans la barre d'action, salon
en cercle (à l'arrivée de la survie et au retour d'une partie, chacun face au centre). Le QG : quatre couleurs franches
(bleu ciel, jaune, rose, violet), bandes de couleur sur les tours, enseigne entière au-dessus des toits, îles au loin,
dirigeable à l'ouest (au nord-ouest, il doublait l'enseigne). La Mine : éclairée (lichen, fissures, géodes), fenêtre
ouverte au sud, enseigne remontée et avancée (l'étage du haut cachait le milieu des lettres) et alcôve refermée (elle
s'ouvrait sur le ciel), plus de poutre du haut au nord, spectateurs juste au-dessus de l'étage du haut. Les Nuages : mer
basse, étoiles et bord bleu à l'étage du haut, montgolfière bleue à l'est-nord-est (au sud-est, elle cachait les
étages). Captures de jeu prises avec `ffmpeg -f x11grab` (2 à 4 images par seconde) : `import` est trop lent pour un
titre de 1,6 s.

Résultats du 03/12/2026 (Paper 26.3 build 264, serveurs `--prod`, plugin 2.7.0) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 827/827 |
| JUnit après les retouches du directeur artistique | 836/836 |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 |
| `tntrun-banc.js tout` (jar final, après les retouches des cartes) | 155/157 : les deux erreurs, « plus aucun coffre en cours » (T1, T4), venaient des deux joueurs des captures au vrai client, partis du serveur en étant aux mini-jeux (leur coffre attendait leur retour, comme prévu) ; après leur reconnexion (rentrés en survie, coffres rendus), T1 + T4 relancés : 78/78. Détail : T1 63, T2 13, T3 17, T4 15, T5 37, T6 12 = **157/157**. Premier passage (avant les retouches) : 155/157, les deux erreurs étaient les stats lues trop tôt (le banc attend maintenant) |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`, jar d'avant les retouches des cartes : seul le décor a changé depuis) | 137/137 |
| `tntrun-banc.js tout` après les retouches du directeur artistique (jar final) | **176/176** : T1 68, T2 13, T3 17, T4 15, T5 37, T6 13, T7 13. Premier passage : 171/176, les cinq erreurs venaient du banc (le chemin du dossier contenait « tntrun », pris pour une tombe de joueur ; l'annonce de la carte lue avant d'arriver ; le point des spectateurs de la Mine est maintenant sous la voûte, sur la corniche du sud) |
| `minijeux-banc.js tout` (B1-B12) après les retouches (salon en cercle, titre court, tableau, menu) | 137/137 |
| Mise à jour 2.6.0 → 2.7.0 comme au guide § 14 (`maj-a-chaud.js`, jar 2.6.0 du pack publié `3d6aa2b`, `LEQG.jar` écrasé sur place serveur allumé, avec une partie de Spleef et une de Loup-Garou en cours, `YML=minijeux.yml`) | 40/41 : « Nouvelle version de LEQG posée (2.7.0) », relance, `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)` (copie dans `anciens/`), « 6 jeux (spleef, bedwars, buildbattle, loupgarou, tntrun, essai) », survie de chacun intacte. La seule erreur : le `leqg diag` lancé juste après la relance disait « 1 avertissement » (la machine faisait tourner un autre serveur et ses bots en même temps : TPS, comme à la 2.6.0) ; relancé sur le même dossier : `Tout est en ordre ✔` |

### Contre-vérification sceptique du TNT Run, puis vérification finale (04/12/2026)

Relecture du code et attaques des cas limites (commits `d15dac7` et `4ae2a3a`). Réparé, chacun avec son test :

| Problème trouvé | Réparation | Test |
|---|---|---|
| Accroupi au bord d'un trou, sur un bloc touché de moins d'un millième de bloc, un joueur ne faisait jamais tomber son bloc (on pouvait attendre là toute la manche) | si aucun bloc sous la boîte n'est encore là, on cherche avec la vraie largeur du joueur (`Effondrement.porteurs`, `DEMI_LARGE`) | `TntRunTest.accroupiAuBordDUnTrouLeBlocQuiLePorteTombeQuandMeme`, T8 |
| Un client trafiqué, toujours « en l'air », gardait son bloc au bord d'un trou | des pieds pile sur le dessus d'un bloc comptent comme posés (`Effondrement.pose`) | `TntRunTest.unClientQuiSeDitEnLAirAuBordDUnTrouFaitQuandMemeTomberSonBloc`, T8 |
| En enchaînant les doubles sauts en l'air, on passait par-dessus le mur invisible pour se poser sur le décor | plus de double saut à plus de 2 blocs au-dessus de l'étage du haut (`Arene.sautPermis`) | `TntRunTest.leDoubleSautNeFaitPasPasserParDessusLeMurInvisible`, T8 |
| Partie arrêtée en pleine manche : « vol » permis et plume gardés pendant les résultats | plumes et vol retirés à la fin | T8 |
| Entraînement abandonné (déconnexion) : les blocs tombés étaient comptés dans `mj.tntrun.*` | partie désertée : aucune stat | T9 |
| `joueurs-min: 1` : l'autre part pendant le compte à rebours, la partie finissait d'office (« personne ne gagne ») | elle devient un entraînement | T11 |
| « X abandonne. 0 joueur en vie. » entre deux manches | « X abandonne. » seul entre deux manches (cadre commun, `Partie.texteAbandon`) | `MancheEtRangsTest.unAbandonEntreDeuxManchesNeCompteSansRienVouloirDire`, T9 |
| Étages remis à neuf le sable d'abord (sable un instant au-dessus du vide) | la TNT d'abord | (relu ; T1 manche 2) |
| À quinze, la ligne des points prenait trois lignes du chat | au-delà de six joueurs : « Alice 1, les autres 0 » | `TntRunTest.lesPointsRestentCourtsAQuinze`, T12 |
| Bilan de l'entraînement avec doubles sauts mal tourné | « tu as tenu 0:15, fait tomber 4 blocs et fait 2 doubles sauts. » | (relu) |

Nouveaux scénarios de `tntrun-banc.js` : T8 (tricheries), T9 (partir au mauvais moment), T10 (deux parties en même
temps et `leqg reload`), T11 (`joueurs-min: 1`), T12 (quinze joueurs).

**Vérification finale** (après un redémarrage du conteneur qui avait coupé les bancs du sceptique ; jar construit
depuis `4ae2a3a`, Paper 26.3 build 264, serveurs `--prod` sur les ports 29101/29111, vocal 29150, un seul serveur à la
fois) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 841/841 |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 |
| `tntrun-banc.js tout` | **304/304** : T1 68, T2 13, T3 17, T4 15, T5 37, T6 13, T7 12, T8 14, T9 31, T10 20, T11 13, T12 51 |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`) | 137/137 |
| `lg1-preparation.js` | 55/55 |
| Mise à jour 2.6.0 → 2.7.0 comme au guide § 14 (`maj-a-chaud.js … sur-place`, jar 2.6.0 publié, `YML=minijeux.yml`) | 7 passages : 41/41 ×5, 40/41 ×2 avant la correction du banc (voir ci-dessous) ; à chaque fois « Nouvelle version de LEQG posée (2.7.0) », `minijeux.yml mis à jour …`, survie intacte, `Tout est en ordre ✔` |

**Banc corrigé** (`maj-a-chaud.js`, M15) : le « 1 avertissement » déjà vu à la 2.6.0 et au premier passage de la
2.7.0 n'était pas la charge de la machine mais le **TPS du démarrage** : le banc lance `leqg diag` dans la première
seconde, quand Paper n'a mesuré que 4 à 12 ticks, dont un tick lent du démarrage (« ⚠ TPS 18.5 … pire tick récent
108 ms (1 tick > 50 ms sur les 12 derniers) — le serveur rame un peu »). Il disparaît en 2 secondes. Le banc montre
maintenant les lignes ⚠ quand M15 échoue, et si le TPS est le **seul** avertissement il redemande `leqg diag` pendant
60 s au plus (le propriétaire le tape après avoir lu « prêt »), en notant le délai. Tout autre avertissement fait
toujours échouer M15.

## Le Meurtre au QG (2.8.0)

Jeu `meurtre` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.meurtre`) : `Enquete` (rôles, or, arcs, coups, fin :
logique pure), `PartieMeurtre` (armes, épée lancée, flèche qui revient, or posé et ramassé en marchant dessus, corps,
arc du détective au sol, boussole, pseudos cachés, salon des morts, affichage, dénouement, stats), `EcouteurMeurtre`
(pas d'autre main, pas de flèche ni d'objet ramassé à la main), trois cartes dessinées par le code (`DessinManoir`,
`DessinTrain`, `DessinBase`, outils communs `Bati`), choix et vote de la carte (`CarteMeurtre`), réglages
`minijeux.yml` `jeux.meurtre` (`ReglagesMeurtre`).

**Hors jeu** : `EnqueteTest` (16 tests : distribution des rôles selon la graine, un ou deux meurtriers, coups permis
et refusés, bavure du détective (les deux meurent, l'arc tombe), arc gagné avec l'or, arc du détective ramassé par un
innocent et jamais par le meurtrier, départs, toutes les fins et leurs phrases, réglages, lecture, choix et
dépouillement du vote des cartes), `CartesMeurtreTest` (6 tests : pour les trois cartes et plusieurs graines, aucun
état de bloc inconnu ; au moins 16 départs bien écartés (6 blocs, ou un étage d'écart) et au moins 30 points d'or ;
un **marcheur** (`Parcours`) qui part du premier départ, ne sort jamais du pavé du jeu et doit atteindre tous les
départs et tous les lingots, et revenir de partout (escaliers, échelles, portes ; aucun cul-de-sac ni piège) ; décor
riche et varié ; chaque carte a son caractère ; dessin en moins de 3 s), `ImagesCartesTest` (plans
PNG de chaque étage, avec `-Dmeurtre.images=<dossier>`), `MondesEtReglagesTest` (`jeux.meurtre` livré et abîmé :
valeurs bornées, carte inconnue → `auto`), `ConfigUpdatesTest` (`minijeux.yml` 2.7.0 jamais modifié → remplacé ;
empreinte 2.7.0 dans `PublishedConfigs`). Total JUnit : **866**.

**Sur un vrai serveur** : `tools/dev/bot/meurtre-banc.js <port> <rcon> <dossier> <jar> tout` (serveur `--prod` avec
`MiniJeuxTest.jar` dans `plugins/`, `LEQG_TEST_CACHE` défini pour le redémarrage de M5). Les rôles sont lus dans le
chat de chaque bot ; pour les duels, le banc dégage une petite piste dans l'arène et y place les joueurs
(`frapper` : coup d'épée, `tirer` : arc bandé 1,3 s, `lancerEpee` : clic droit).

| Scénario | Ce qui est vérifié |
|---|---|
| M1 (4 bots, « Le Manoir du QG ») | file, arène, carte sans état de bloc inconnu ; un meurtrier, un détective, deux innocents, chacun ne connaît que son rôle ; carte annoncée ; aventure ; tenue grise ; pas d'arme avant 10 s, barre « Les armes arrivent dans… » ; or ramassé en marchant dessus (case 9) ; épée et arc + flèche distribués, rien aux innocents ; barre « Temps restant » ; un coup de poing ne fait rien ; coup d'épée : la victime devient spectatrice, « Tu es mort d'un coup d'épée », corps allongé (mannequin), elle regarde depuis là où elle est tombée, aucune ligne de chat pour les vivants ; le chat du mort n'arrive qu'aux morts ; la flèche du détective tue le meurtrier : « Les innocents gagnent ! », dénouement (héros, rôles, qui a tué qui, durée), bilans ; plus d'armes ; salon ; arène supprimée ; chat des morts dans la console à la fin ; aucune erreur ; stats `mj.meurtre.*` ; survie identique (relevé et copie NBT), aucun objet du jeu en survie |
| M2 (4 bots, « Le Train de nuit ») | épée lancée : elle quitte la main, tue à 10 blocs (« d'une épée lancée »), revient au bout de 5 s ; bavure : le détective tire sur un innocent, les deux meurent, l'arc tombe au sol (entité qui brille) ; le meurtrier ne le ramasse pas ; plus d'innocent : « Le meurtrier gagne ! » ; dénouement : « (par erreur) », l'épée lancée ; bilan du meurtrier (1 victime : la bavure n'est pas à lui) ; survie identique |
| M3 (3 bots, « La Base secrète », réglages changés à chaud) | armes après 3 s ; dix lingots = un arc et sa flèche ; la boussole du meurtrier pour la fin (pas pour l'innocent), barre rouge « Le meurtrier a une boussole », la boussole pointe un joueur ; au temps : « Les innocents ont tenu ! », « Le temps est écoulé : 2 innocents ont survécu. » ; survie identique |
| M4 (4 bots, déconnexions) | le détective se déconnecte : son arc tombe, la partie continue ; un innocent le ramasse ; le meurtrier se déconnecte : « Les innocents gagnent ! », « Le meurtrier a quitté la partie. », dénouement avec ceux qui sont partis ; reconnexion des deux en survie, survie identique ; coffres rendus |
| M5 (3 bots, « Le Train de nuit ») | `save-all` puis `kill -9` en pleine partie : au redémarrage, l'arène est supprimée, chacun retrouve sa survie à la connexion, coffres rendus |
| M6 | les trois cartes : chacune annoncée, sans état de bloc inconnu, départs distincts ; un joueur du salon regarde (`/qg regarder`, spectateur) et n'écrit pas aux vivants ; aucune erreur ; entraînement seul (annoncé, l'arc arrive) |
| M7 (15 bots, « La Base secrète », `deux-meurtriers: true`) | les 15 dans l'arène ; deux meurtriers, un détective, douze innocents ; chaque meurtrier connaît son complice, les innocents rien ; quinze départs distincts ; un meurtrier ne peut pas tuer son complice ; les meurtriers tuent tout le monde : « Les meurtriers gagnent ! », « Les meurtriers étaient … et … » ; aucune erreur ; survie identique |

Pièges du banc : les bots (protocole 1.20.4 par ViaBackwards) voient le corps (mannequin de Minecraft 26) sans
problème ; « `data get entity … Inventory[{Slot:3b}]` » ne répond rien quand l'objet a beaucoup de composants : la
boussole se vérifie par « `execute if data entity … components."minecraft:lodestone_tracker".target` » ; la tenue est
dans `equipment` (plus dans `Inventory`) ; le chat d'un mort est écrit dans la console sous l'id de la partie
(`meurtre_1`), pas sous le nom du monde.

**Vrai client 26.3** (portablemc + Xvfb `:292`, `lang:fr_fr`, distance d'affichage 6, « Non » au pack de ressources ;
trois bots avec lui ; script de capture : le client tape `/minijeux` et `/qg rejoindre meurtre`, l'admin lance la
carte, un bot meurtrier tue un bot innocent devant lui, le détective est tué par `/kill` pour faire tomber l'arc).
Vu : « Tu es dans la file de Meurtre au QG », compte à rebours, titre « Tu es innocent » / « Survis, et ramasse de
l'or », la ligne du chat du rôle, « Carte : Le Manoir du QG », barre jaune « Les armes arrivent dans 6 s » puis bleue
« Temps restant · 5:18 », tableau (« Ton rôle : Innocent », « Innocents en vie : 3 », « Or : 0/10 », « Arc du
détective : en main » puis « au sol ! », « Carte : … »), ligne d'action « Or : 0/10 » puis « 1/10 » après être passé
sur un lingot, la tenue grise (points d'armure), **aucun pseudo au-dessus des joueurs**, le meurtrier épée en main,
le **corps allongé** de la victime (son skin), « L'arc du détective est tombé ! », l'arc qui brille en bleu avec son
rayon de lumière. Les trois cartes vues de l'intérieur (manoir : hall, bibliothèque, salle de bal, cave, étage,
grenier, jardin, terrasse ; train : locomotive, voiture-restaurant, bar, voiture-lits, panoramique, quai, gare, bureau
du chef de gare, plaine ; base : salle de contrôle, bureau, labo, entrepôt, serveurs, dortoir, cantine, serre,
hangar, passerelle) et d'en haut (manoir et train), et l'atrium du réacteur. Retouches faites après ces captures :
la Base était trop sombre (lumières au plafond tous les 3 blocs dans les salles, 4 dans les couloirs, une couronne
de lumières au-dessus de la passerelle) et ses spectateurs arrivaient dans un couloir (maintenant sur la passerelle,
face au réacteur) ; un joueur tombé dans le vide laisse aussi un corps. Captures :
`<scratchpad>/meurtre/captures/` et planches `manoir-*.png`, `train-*.png`, `base-*.png`.

**Pour le directeur artistique** : le Manoir est à minuit (heure 18000) : les pièces sont sombres en dehors des
bougies et lanternes ; plusieurs salles de la Base sont encore peu meublées (cantine, dortoir, salle des serveurs) et
le hangar reste sombre.

| Banc (jar final 2.8.0) | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **866**, 0 échec |
| `meurtre-banc.js tout` | **226/226** : M1 55, M2 30, M3 19, M4 24, M5 16, M6 26, M7 56 (M4 et M5 relancés après une correction du banc : un coffre laissé au salon par un bot de capture avant le banc était compté ; le banc ignore maintenant les coffres déjà là au départ) |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`, jar d'avant la retouche de la Base et du corps tombé dans le vide : rien de commun avec B) | **137/137** |
| Mise à jour 2.7.0 → 2.8.0 comme au guide § 14 (`maj-a-chaud.js … sur-place`, jar 2.7.0 du pack publié `56fe3c6`, `YML=minijeux.yml`) | **41/41** : « Nouvelle version de LEQG posée (2.8.0) », relance, `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`, « 7 jeux (spleef, bedwars, buildbattle, loupgarou, tntrun, meurtre, essai) », survie de chacun intacte, `Tout est en ordre ✔` |

### Retouches du directeur artistique (Meurtre au QG)

Toutes les retouches de la relecture au vrai client, sauf trois remplacées (voir plus bas). **Départs** : chacun est
tourné vers la plus longue vue dégagée (`Bati.orienter`, huit directions, à hauteur des yeux ; une porte fermée ou un
coin de mur en diagonale arrêtent la vue), test `chaqueDepartRegardeLaPiece` (au moins 4 blocs d'air devant chaque
départ, trois cartes, quatre graines) ; le départ de la cabine de la locomotive (trop petite) est passé sur le quai.
**Décor posé à la préparation** (`Ornement`, `Ornements` : pancartes écrites et cirées, tableaux, cadres, mannequins ;
cassés ou manipulés : annulé par `EcouteurMeurtre`). **Base** : une couleur par salle (bandes, bordure de sol),
pancarte lumineuse au nom de chaque salle à chaque porte, couloirs éclairés (grenouillères au plafond, veilleuses au
pied des murs) avec trois recoins sombres à lampe rouge, meubles par salle (écrans, armoires, plantes, caisses,
bureaux), hangar (bande jaune et noire, quatre projecteurs), salle de sport (ring, tapis, sac de frappe, panier),
salle des serveurs (sol sombre, allée, voyants, lumière bleue), salle des cartes (cartes au mur), atrium (alarmes
rouges, pancartes « RÉACTEUR / NIVEAU 2 »). **Manoir** : grenier éclairé (parquet, malles, mannequins, cheval à
bascule, toiles d'araignée, lucarnes), étage (lambris, papiers peints de couleur, lampes, commodes, tableaux, vrai
billard avec boules et queues au mur), hall (cloisons de calcite, lustre au-dessus de l'escalier, portraits), salle de
bal (estrade, piano, chaises, deuxième lustre, tableaux), kiosque (toit en pyramide, bancs, table), bords du jardin
(lampadaires, lichen lumineux sur les haies), couronne de forêt et talus autour du jardin ; le départ du hall n'est
plus sous la lanterne. **Train** : voitures bleues à bande crème, plafond de sapin, porte-bagages, plaque « Voiture N
· Nom » à chaque porte, couloir de la voiture-lits sur deux blocs, locomotive (phare, dôme de cuivre, sifflet), gare
(horloge du hall au-dessus de la passerelle, éclairée ; tableau des départs ; lustre ; plantes ; pilastres et
lanternes de la façade), bureau du chef de gare, maisons du village (pignons, fenêtres allumées, cheminées qui
fument), lampadaires dans la plaine, « voitures-lits » dans la description. **Jeu** : les lingots éclairent leur case
(bloc de lumière invisible, retiré au ramassage) et lâchent des étincelles ; épée lancée : son de trident, traînée ;
titre « L'arc est tombé ! » / « L'arc du détective : un innocent peut le ramasser » ; titre de fin propre au jeu
(`Jeu.titreDeFin`) : « Les innocents gagnent ! » / « Héros : … » ; tableau : « Lingots sur la carte » au lieu du
temps (déjà dans la barre) ; joueurs sans collision.

**Remplacées** : le contour lumineux des lingots (il se voit à travers les murs : chasse au trésor, et guide le
meurtrier) → lumière et étincelles ; les miroirs de la salle de bal (une vitre ouvre une fenêtre sur la cuisine) →
tableaux ; le brouillard autour du jardin (impossible côté serveur) → couronne de forêt et talus.

**Vrai client** (planches dans `<scratchpad>/meurtre/ap/`) : avant/après `pl-avant-apres-manoir1.jpg` (grenier,
hall, salle de bal), `pl-avant-apres-2.jpg` (voiture-lits, hall de la gare, billard) ; Manoir `pl-mn1..4.jpg` ;
Train `pl-tr1..5.jpg` ; Base `pl-b1..4.jpg` ; arc tombé et fin `pl-arc.jpg`, `pl-fin.jpg`. Réparé en route : le
tableau des départs se lisait de droite à gauche ; l'horloge du hall était cachée par la passerelle et dans l'ombre ;
le départ de la cabine de la locomotive regardait un mur à 2 blocs. Non vu : la traînée de l'épée lancée (la capture
était mal placée ; le banc vérifie le lancer).

| Banc (jar 2.8.0 avec les retouches) | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **867**, 0 échec (dont `chaqueDepartRegardeLaPiece`) |
| `meurtre-banc.js tout` | **226/228** puis M1 + M2 relancés **87/87** : les deux nouveaux contrôles de titres (« L'arc est tombé ! » et sous-titre ; « Héros : … » en fin de partie) échouaient seulement parce que le banc lisait mal le texte des titres (objet NBT) ; lecteur `texteDe` corrigé. M3 19, M4 24, M5 16, M6 26, M7 56 au premier passage |

### Contre-vérification sceptique du Meurtre au QG (04/12/2026)

Relecture de tout le code du jeu, puis attaques en jeu. **Réparé** (chaque réparation a son test) :

- **Le détective qui part (ou tombe dans le vide) pendant les 10 secondes sans armes** : son arc n'existait pas
  encore, et la partie n'avait plus jamais d'arc du détective. Maintenant l'arc tombe quand même là où il était et un
  innocent peut le ramasser (`Enquete.mourir`, JUnit `leDetectiveQuiPartAvantLesArmesLaisseQuandMemeLArc`,
  `leDetectiveTombeDansLeVideAvantLesArmes` ; banc M8).
- **Deux meurtriers : l'un abattu par le détective, l'autre qui part** : la fin disait « Les meurtriers ont quitté la
  partie » sans le héros (`Enquete.partir` décidait seul de la raison). C'est maintenant `juger` qui décide : « X est le
  héros : les meurtriers sont hors d'état de nuire. », titre « Héros : X » (JUnit
  `deuxMeurtriersLUnAbattuLAutrePartLeHerosEstAnnonce`, `deuxMeurtriersQuiPartentTousLesDeux` ; banc M9).
- **`/g` d'un mort** (et d'un mort du Loup-Garou en rond, même défaut depuis la 2.6.0) : le message partait à tout le
  serveur, vivants de la partie compris. Dans un salon de jeu, `/g` ne va plus qu'au salon, comme le chat (banc M8).
- **Refus de `/msg` d'un mort du Meurtre au QG** : le texte parlait du « Loup-Garou ». Il dit maintenant « Pas de /msg
  pendant une partie de Meurtre au QG : les morts ne parlent qu'entre eux jusqu'à la fin, et personne n'écrit aux
  morts. » (`ChatModule.texteRefusSalle`, JUnit `RefusSalleTest` ; banc M8).
- **Partie arrêtée par l'admin (ou désertée)** : pendant l'écran de fin, la partie continuait de tourner (les armes
  arrivaient, l'or tombait, une épée lancée pouvait encore tuer). Plus rien ne bouge dès que la partie n'est plus « en
  cours » (banc M11 : échouait sur l'ancien jar, « 7 → 10 lingots » et épée distribuée).
- **Après la fin** : les morts restaient muets pour les vivants pendant l'écran des résultats ; leurs salons sont
  maintenant retirés dès le dénouement, tout le monde se reparle (banc M8).
- **Garde-fous** : seul un coup d'épée direct tue (pas les dégâts de balayage sur les voisins de la cible ; Paper ne
  balaie pas quand le coup principal est annulé, mais on ne dépend plus de ce détail : JUnit
  `leBalayageDeLEpeeNeTuePas`) ; l'épée lancée traverse le complice au lieu de s'arrêter sur lui (banc M9).

**Vérifié sans défaut** : déconnexion à chaque étape (compte à rebours, avant les armes, en jeu, pendant les
résultats), `kill -9`, deux parties du Meurtre au QG en même temps (chat des morts de l'une jamais lu par l'autre),
`/survie` pendant le compte à rebours et pendant les résultats, `leqg reload` en pleine partie (les deux parties
continuent), réglages abîmés (`MondesEtReglagesTest`), un seul joueur, quinze joueurs, aucun objet du jeu en survie
(relevé et copie NBT identiques partout), pseudos cachés, tableaux, cadres et mannequins du décor intouchables.

Nouveaux scénarios de `meurtre-banc.js` :

| Scénario | Ce qui est vérifié |
|---|---|
| M8 (4 bots, Manoir) | le détective part avant les armes : l'arc tombe, « L'arc est tombé ! », un innocent le ramasse (arc + flèche) ; un mort : `/g` n'arrive qu'au salon des morts, `/msg` vers un vivant refusé (« … Meurtre au QG »), un vivant ne peut pas écrire au mort ; l'innocent à l'arc abat le meurtrier (héros) ; après la fin, le mort parle en proximité et les vivants le lisent ; reconnexion du détective en survie ; survie identique |
| M9 (4 bots, Train, `deux-meurtriers: true`, `deux-meurtriers-des: 4`) | deux meurtriers ; l'épée lancée traverse le complice et tue l'innocent derrière lui ; le détective abat un meurtrier, la partie continue ; l'autre rentre en survie : « Les innocents gagnent ! », « X est le héros : les meurtriers sont hors d'état de nuire. », titre « Héros : X », dénouement ; survie identique |
| M10 (7 bots) | deux parties en même temps (Base et Manoir) ; `/survie` pendant le compte à rebours (survie identique, pas de rôle, la partie démarre à trois) ; `leqg reload` en pleine partie : les deux continuent ; un meurtre dans l'une ne touche pas l'autre ; le chat du mort n'arrive ni aux vivants ni à l'autre partie ; `/survie` pendant les résultats ; arrêt admin de la 2e ; aucune erreur ; arènes supprimées, coffres rendus, survie identique |
| M11 (3 bots, Base) | arrêt admin 2,5 s après le départ : « partie arrêtée », pas d'épée distribuée ni d'or posé pendant l'écran de fin, pas de dénouement ; survie identique |

Pièges du banc : la copie NBT et le relevé comparent l'état d'avant le DÉPART ; entre le relevé « avant » et le départ
(plusieurs bots partent l'un après l'autre), la survie continue de vivre (durée des effets, compteur du gardien) :
marges de 6 000 ticks dans M8-M11 (comme M7), les objets et l'inventaire restent comparés à l'identique.

| Banc (jar 2.8.0 contre-vérifié, SHA-1 `dea0507d…`) | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **874**, 0 échec |
| Python (`scripts/tests`) · `check-config.py` | 130 OK (3 ignorés) · 69 contrôles OK |
| `meurtre-banc.js tout` (M1-M11, une série) | **332/333** : M1 56, M2 31, M3 19, M4 24, M5 16, M6 26, M7 56, M8 30/31, M9 22, M10 37, M11 15 ; le seul échec, dans M8, était la marge de temps du banc (compteur du gardien, survie vécue avant le départ) : marge élargie, M8 relancé **31/31** |
| M11 sur le jar d'avant la réparation | 13/15 (épée distribuée et « 7 → 10 lingots » pendant l'écran de fin) : le banc voit bien le défaut |
| `minijeux-banc.js tout` (B1-B12, serveur neuf, `jeux.essai.visible: true`) | **137/137** |
| `lg1-preparation.js` (LG1, serveur neuf) | **55/55** |
| Mise à jour 2.7.0 → 2.8.0 comme au guide § 14 (`maj-a-chaud.js … sur-place`, jar 2.7.0 du pack publié, `YML=minijeux.yml`) | **41/41** : « Nouvelle version de LEQG posée (2.8.0) », `minijeux.yml` mis à jour tout seul, `Tout est en ordre ✔` |

## Le Block Party (2.9.0)

Jeu `blockparty` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.blockparty`) : logique pure (`Couleur`, `Matiere`,
`Motif` : quinze motifs dont cœur, étoile, note, sourire et logo du QG ; `Sols` : la piste de chaque manche, toujours
au moins un carré de la couleur demandée à portée de chacun ; `Danse` : manches, délai qui raccourcit de 5 s à
1,5 s, nombre de couleurs, terre cuite vers la fin ; `Melodies` : cinq airs aux blocs musicaux, notre composition ;
`Bonus` ; `Podium` : qui gagne et le classement par ordre de chute), `PartieBlockParty` (musique, lumières qui
tournent puis prennent la couleur demandée, figurants qui dansent (mannequins), couleur dans les 9 cases de la barre,
tic-tac, barre de boss, chute des autres carrés sans physique, sol qui revient, bonus à ramasser en marchant dessus,
feux d'artifice, affichage, bilans, stats), `EcouteurBlockParty` (double saut : le vol demandé par le double Espace
devient un bond), trois cartes dessinées par le code (`DessinBoite`, `DessinFoire`, `DessinPlage`, outils communs
`Fete` et `Piste`), choix et vote de la carte (`CarteBlockParty`), réglages `minijeux.yml` `jeux.blockparty`
(`ReglagesBlockParty`).

**Hors jeu** : `BlockPartyTest` (15 tests : couleurs, leurs noms et leurs blocs ; chaque motif donne un sol valide
et varié, le logo écrit « LEQG » ; délai de 5 s à 1,5 s ; de plus en plus de couleurs ; à chaque manche, assez de
carrés de la bonne couleur pour tout le monde ; la couleur change souvent et les motifs varient ; mêmes manches pour
la même graine ; sans bonus ni terre cuite quand on les coupe ; les airs tiennent dans la portée d'un bloc musical ;
verdicts (dernier debout, gagnants ensemble à la dernière manche ou tombés ensemble, entraînement, départs) ;
classement dans l'ordre des chutes ; noms, lecture et vote des cartes ; bonus et musique lus dans les réglages ;
départs sur la piste), `CartesBlockPartyTest` (8 tests : pour les trois cartes et plusieurs tailles de piste, aucun
état de bloc inconnu ; piste libre au-dessus (sauf les lumières invisibles) et fosse vide dessous ; mur invisible
autour ; départs, DJ, foule et spectateurs à leur place, hors de la piste ; décor riche et lumières nombreuses ;
caractère propre à chaque carte ; dessin rapide ; plans en images avec `-Dblockparty.images=<dossier>`), `MondesEtReglagesTest` (`jeux.blockparty` livré = valeurs du code ; abîmé :
bornes, temps de fin plus grand que celui du début, musique et carte inconnues), `ConfigUpdatesTest` (`minijeux.yml`
2.8.0 jamais modifié → remplacé ; empreinte 2.8.0 dans `PublishedConfigs`). Total JUnit : **899**.

**Sur un vrai serveur** : `tools/dev/bot/blockparty-banc.js <port> <rcon> <dossier> <jar> tout` (serveur `--prod`
avec `MiniJeuxTest.jar` dans `plugins/`, `LEQG_TEST_CACHE` défini pour le redémarrage de P4). Les bots ne savent pas
lire la couleur : `mjtest couleur <joueur> oui|non` (nouveau, plugin de test) lit le bloc de la barre d'objets et
téléporte le joueur sur le carré le plus proche de cette couleur (`oui`) ou d'une autre (`non`) ; il répond
`couleur aucune` tant que la musique joue.

| Scénario | Ce qui est vérifié |
|---|---|
| P1 (4 bots, « La Boîte de nuit du QG ») | file, arène, aventure, tous sur la piste ; règles et carte annoncées ; une piste de couleurs sous les pieds ; barre « Danse ! » et rien dans la barre d'objets pendant la musique ; la musique s'arrête : le même bloc de couleur dans les 9 cases, barre « Va sur … », titre « ■ JAUNE ■ » ; deux bots sur la couleur, deux à côté : les deux mal placés tombent (spectateurs), leur carré a disparu, celui de la bonne couleur tient, aucun dégât ; la partie continue ; le sol revient ; manche 2 : un spectateur n'a pas la couleur ; le dernier debout gagne ; barre « Partie terminée » ; classement par ordre de chute ; bilans ; salon, boussole ; revanche ; arène supprimée ; stats `mj.blockparty.*` ; survie identique (relevé et copie NBT), aucun bloc du jeu en survie, aucune tombe, aucune erreur |
| P2 (1 bot, « La Plage au coucher du soleil ») | entraînement lancé par l'admin : annoncé avec la carte, deux manches tenues puis une chute : « Entraînement terminé. », « Tu as tenu 2 manches », salon, pas de revanche, rien dans les stats, survie identique |
| P3 (3 bots, « La Fête foraine ») | déconnexion en pleine danse : abandon annoncé, reconnexion en survie (identique), la partie continue ; `/survie` du suivant : « Fuir1 gagne (les autres sont partis) ! » ; plus de couleur au salon ; arène supprimée |
| P4 (2 bots) | `save-all` puis `kill -9` pendant le compte à rebours de la couleur : au redémarrage, l'arène est supprimée, chacun retrouve sa survie à la connexion, coffres rendus |
| P5 | les trois cartes : arène, carte annoncée, piste de couleurs sous les pieds, aucun état de bloc inconnu ; un joueur du salon regarde (`/qg regarder`) depuis le point des spectateurs et voit la barre de boss, puis repart au salon |
| P6 (2 bots, réglages changés à chaud : 3 manches, délai de 3 s, bonus à chaque manche dès la 1re) | bonus annoncés ; un bonus apparaît sur la piste et se ramasse en marchant dessus ; les deux tiennent les trois manches : « Après 3 manches, … et … gagnent ensemble ! » ; deuxième partie : les deux tombent à la même manche : « Tout le monde est tombé à la manche 1 : … gagnent ensemble ! » ; aucun effet de bonus en survie |
| P7 (15 bots, « La Plage ») | les 15 dans l'arène, chacun sur son propre point de la piste ; huit sur la couleur, sept à côté : les sept tombent, les huit restent ; arrêt par l'admin ; aucune erreur ; survie identique |

Pièges du banc : `data get entity … Inventory` d'un joueur « riche » dépasse la taille d'une réponse RCON (la liste
est coupée) : le banc lit la barre case par case (`Inventory[{Slot:Nb}].id`) ; la barre de boss et le titre arrivent
un tick après la couleur dans la barre d'objets : le banc les attend un instant ; les stats de la partie s'écrivent
au nettoyage (après les résultats) : le banc attend `mj.blockparty.manches`.

**Vrai client 26.3** (portablemc + Xvfb `:293`, `lang:fr_fr`, distance d'affichage 10, « Non » au pack de
ressources ; trois bots figurants, `tools/dev/bot/blockparty-figurants.js`, qui vont toujours sur la bonne couleur ;
le client aussi, par `mjtest couleur`, puis il tombe pour regarder en spectateur). Vu sur les trois cartes : « Tu es
dans la file de Block Party », « Départ dans 10 s » au tableau, la carte annoncée, le titre « ♫ Manche 4/25 » et
« Danse ! Temps pour trouver la couleur : 4,4 s », la barre rose « ♫ Danse ! · la musique peut s'arrêter à tout
moment », puis « Va sur Jaune · 4,7 s » (la barre prend la couleur et se vide), le titre « ■ JAUNE ■ » / « Va sur le
jaune ! », **neuf blocs jaunes dans la barre d'objets**, les lumières de la salle (guirlandes, enseigne LEQG, soleil
de lumières de la plage) qui prennent toutes la couleur demandée, les figurants qui la tiennent en main, la barre
rouge « Le sol tombe ! » et la piste qui s'ouvre sur la fosse (seuls les carrés de la bonne couleur restent), le
tableau (« Manche : 7/25 », « 3 joueurs en jeu », « Vitesse : 3,8 s », « Couleurs : 10 (laine) », « Motif : La
mosaïque », « Manches tenues »), un bonus « Sursis » qui flotte sur la piste, et la fin : « LEQGTest gagne ! »,
« Classement : 1. LEQGTest · 2. Danseur2 et Danseur3 (manche 3) · 4. Danseur1 (manche 3) », « Tu as tenu 3
manches. », les feux d'artifice. **Retouches faites après ces captures** : la piste de la Boîte de nuit était trop
sombre (couleurs ternes, rouge et rose difficiles à distinguer) : lumières invisibles plus basses (2 blocs au-dessus
du sol, à hauteur de tête, sans collision) et plus serrées (tous les 3 blocs) sur les trois cartes ; la barre de boss
restait sur « Le sol tombe ! » pendant les résultats (maintenant « Partie terminée », aussi après un arrêt par
l'admin). Captures : `<scratchpad>/blockparty/captures/` (`0x`-`0x` la Boîte avant la retouche, `1x` la Fête foraine,
`2x` la Plage, `3x` la Boîte après) et plans vus d'en haut dans `<scratchpad>/blockparty/plans/`.

**Pour le directeur artistique** : la salle de la Boîte de nuit reste sombre hors de la piste (murs en damier noir et
gris, sol de pierre noire, gradins sombres) ; à la Plage, les grandes lettres de la paillote se lisent à l'envers
depuis la plage (elles regardent la piste) ; le titre « ■ BLEU CLAIR ■ » est large et passe sous le tableau à droite.

| Banc (jar final 2.9.0, Paper 26.3 build 264, serveurs `--prod` sur les ports 29301-29313, vocal 29350-29352) | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **899**, 0 échec |
| Python (`scripts/tests`) · `check-config.py` | OK · 69 contrôles |
| `blockparty-banc.js tout` | **202/202** : P1 52, P2 18, P3 17, P4 13, P5 28, P6 21, P7 53. Premier passage complet (jar d'avant la retouche de l'éclairage) : 201/201 ; sur le jar final, P1 et P4 ont d'abord échoué sur « plus aucun coffre en cours » : le client des captures et ses trois figurants étaient partis du serveur en étant aux mini-jeux (leurs coffres attendaient leur retour, comme prévu) ; le banc ignore maintenant les coffres déjà là au départ, P1 + P4 relancés : 65/65 |
| `minijeux-banc.js tout` (B1-B12, serveur neuf, `jeux.essai.visible: true`) | **137/137** |
| Mise à jour 2.8.0 → 2.9.0 comme au guide § 14 (`maj-a-chaud.js … sur-place`, jar 2.8.0 du pack publié `63c229e`, `YML=minijeux.yml`) | **41/41** : « Nouvelle version de LEQG posée (2.9.0) », relance, `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`, « 8 jeux (spleef, bedwars, buildbattle, loupgarou, tntrun, meurtre, blockparty, essai) », survie de chacun intacte, `Tout est en ordre ✔` |

### Retouches du directeur artistique du Block Party (2.9.0)

Même branche `leqg38/blockparty`. Les 16 retouches demandées après les premières captures : titre court « ♫ Manche N »
/ « Danse ! » ; couleur en grand sans ■, dans la vraie teinte du béton (`Couleur.vraie()`, noir, gris et marron écrits
en blanc) ; pas de titre pour un spectateur (barre d'action « ♫ Manche N · N joueurs debout », puis « ■ Rose ■ · … ») ;
échauffement (manches 1 et 2 : au moins 6 s, carrés 4×4) ; bonus visibles (objet qui tourne et monte à l'échelle 1,4,
colonne de lumière, « ✦ Bonus : … ✦ » en grand, annonce dans la barre d'action) ; boule à facettes ronde, brillante,
qui ne cache plus l'enseigne ; Boîte plus petite (murs de béton noir à bandes de lumière, projecteurs à faisceaux,
cabine du DJ sur estrade, lasers, danseurs et tables) ; ampoules qui brillent sur les guirlandes ; Fête foraine (allées
bordées, ballons, bancs, pique-nique, camion à frites, rosace, roue éclairée, une quinzaine de visiteurs) ; Plage (sable
et grès, serviettes et parasols, dos de la scène fermé avec lampions, enseigne à deux faces, toit de paillote, phare
sur un îlot à faisceau tournant) ; son de l'arrêt (clic et basse, plus de didgeridoo) ; fête finale (piste en or,
gagnant sur la scène, 12 fusées sur 5 s aux couleurs de la piste et en or, verdict puis classement) ; tableau de la
partie dès l'arrivée et en même temps que le compte à rebours ; console : « arrêtée par un admin. ».

**Hors jeu** : `BlockPartyTest` + 2 (échauffement : délai et carrés ; couleurs des textes = celles du béton),
`CartesBlockPartyTest` + 2 (le podium est libre sur la scène ; depuis le point des spectateurs, aucun bloc ne cache les
lettres de l'enseigne de la Boîte). Total JUnit : **903**.

**Banc** : `blockparty-banc.js` P1 vérifie en plus qu'un spectateur n'a pas le titre de la couleur (un joueur en jeu
l'a), que le gagnant monte sur la scène, que la piste passe en or et que « Bp1 gagne ! » arrive avant le classement.
Réparé dans le banc : le bilan de Bp3 était cherché dans sa boîte de messages à partir de l'index de celle de Bp1 (le
test passait par chance avant).

**Vrai client 26.3** (Xvfb `:293`, trois figurants, mêmes points de vue que le directeur artistique) : vu le tableau
dès l'arrivée (« Départ dans 10 s » avec le titre « 10 »), « ♫ Manche 1 » / « Danse ! », « ROUGE » en rouge béton et
« ■ Va sur le rouge ! ■ », les bandes des murs qui prennent la couleur, le spectateur sans titre avec l'enseigne LEQG
entière derrière la piste, les rayures de 4 à la manche 2, la boule claire avec ses reflets (d'abord grise dans le
noir : lumières invisibles ajoutées autour), un bonus « Sursis » qui tourne sous sa colonne de lumière, la fête finale
sur les trois cartes (piste en or, gagnant devant la cabine du DJ, fusées violettes, bleues et dorées, « Danseur1
gagne ! » puis « Classement »), les allées, le camion et la rosace de la Fête foraine, le dos de la scène, la paillote
et le phare de la Plage. Captures : avant `<scratchpad>/blockparty/da/`, après `<scratchpad>/blockparty/captures-apres/`
(`cmp-*.jpg` : avant à gauche, après à droite).

| Banc (jar final 2.9.0, serveurs `--prod` sur les ports 29302-29313, vocal 29352-29353) | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **903**, 0 échec |
| `blockparty-banc.js tout` | **207/207** : P1 57, P2 18, P3 17, P4 13, P5 28, P6 21, P7 53 (premier passage : 206/207, le bilan de Bp3 cherché au mauvais index, réparé dans le banc) |

### Contre-vérification sceptique du Block Party (04/12/2026)

Relecture de tout le code du jeu, puis attaques en jeu. **Réparé** (chaque réparation a son test) :

| Problème trouvé | Réparation | Test |
|---|---|---|
| Un client qui « flotte » au-dessus du trou (client trafiqué, ou bot à la physique coupée : il reste « debout » sur le vide à la hauteur de la piste) n'était jamais éliminé : seuls ceux passés sous la piste tombaient ; sur l'ancien jar, P8 : « mode 2 y 81 » | sans aucun carré sous sa boîte au ras du sol pendant 10 ticks de la chute, il est tombé (`Piste.porte`, `Piste.auRasDuSol`, `PartieBlockParty.SANS_APPUI_TICKS` ; un saut dépasse cette hauteur dès le premier tick) | JUnit `unJoueurAuDessusDuTrouNEstPasPorte`, `auRasDuSolOnTombeEnSautantOnMonte` ; banc P8 |
| Serveur qui rame : le sol pouvait revenir pendant qu'un joueur était encore dans l'épaisseur de la piste (enfermé dans les blocs, ou resté en jeu sans avoir trouvé la couleur) | juste avant le retour du sol, qui est encore dans le trou (pieds sous le dessus de la piste, rien sous lui) ou flotte au-dessus est éliminé | JUnit `auRasDuSolOnTombeEnSautantOnMonte` ; banc P8 |
| Les blocs de couleur pouvaient être déplacés dans l'inventaire (grille d'artisanat) : ils échappaient au retrait de la chute et revenaient plus tard avec une couleur périmée | clic dans l'inventaire refusé pendant la partie (rien à y ranger au Block Party) | banc P8 (échoue sur l'ancien jar : 0 bloc dans la barre) |
| Personne d'autre que les spectateurs ne savait qui venait de tomber (ni chat ni barre d'action pour les joueurs en jeu) ; le banc P1 avait un test toujours vrai à cet endroit | « X est tombé · N joueurs en vie » dans la barre d'action de tous (sauf lui) | banc P8 |
| Victoire par forfait : le titre « X gagne (les autres sont partis) ! » passait sous le tableau | titre « X gagne ! », sous-titre « Les autres sont partis » (le chat garde la phrase entière) | banc P9 (échoue sur l'ancien jar) |
| Départ (`/survie`, `/qg quitter`) pendant les résultats : la barre de boss « Partie terminée » suivait le joueur en survie jusqu'au nettoyage | la barre n'est montrée qu'aux joueurs encore dans l'arène, résultats compris | banc P8 |
| Musique `disques` : le disque était joué à l'endroit où se tenait le joueur au début de la danse, et s'éteignait à 16 blocs de là | le son suit le joueur | banc P9 (partie en `disques` sans erreur ; pas d'écoute possible) |

**Vérifié sans défaut** : déconnexion pendant la danse, le compte à rebours et les résultats ; `kill -9` (P4) ;
`/survie` en plein compte à rebours la couleur en main (survie identique, aucun bloc du jeu) ; deux parties en même
temps (P9 : un forfait dans l'une, l'autre ne voit rien et continue) ; `leqg reload` en pleine partie (les deux
continuent) ; réglages abîmés (`MondesEtReglagesTest`) ; un seul joueur (P2) ; quinze (P7) ; mur invisible à 10 blocs
(relu : super saut puis double saut, 7 blocs environ au plus) ; dégâts, PvP, pose et jet d'objets refusés par les
règles du cadre (relu) ; feux d'artifice sans dégâts (aucun dégât quand la partie n'est plus en cours) ; stats jamais comptées pour un entraînement (le cadre
compte quand même `mj.blockparty.parties`, comme pour les autres jeux).

Nouveaux scénarios de `blockparty-banc.js` :

| Scénario | Ce qui est vérifié |
|---|---|
| P8 (4 bots, Boîte) | clic d'un bloc de couleur vers la grille d'artisanat refusé (toujours 9 blocs dans la barre) ; `/survie` en plein compte à rebours (survie identique) ; un bot qui flotte au-dessus du trou est éliminé ; un bot qui tombe : « Sc3 est tombé » dans la barre d'action des joueurs en jeu ; le dernier debout gagne ; `/survie` pendant les résultats : plus de barre de boss en survie ; survie identique pour tous, aucune erreur |
| P9 (4 bots, `musique: disques`) | deux parties en même temps (Plage et Fête foraine) ; `leqg reload` en pleine partie ; un départ dans la 1re : forfait, titre court ; la 2e n'en sait rien et joue encore 12 s plus tard ; arrêt par l'admin ; survie identique, aucune erreur |

| Banc (jar 2.9.0 contre-vérifié, Paper 26.3 build 264, serveurs `--prod` sur les ports 29301-29314, vocal 29350-29353) | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **905**, 0 échec |
| Python (`scripts/tests`) · `check-config.py` | 130 OK (3 ignorés) · 69 contrôles OK |
| `blockparty-banc.js tout` (P1-P9, une série) | **257/257** : P1 57, P2 18, P3 17, P4 13, P5 28, P6 21, P7 53, P8 26, P9 24 |
| P8 + P9 sur le jar d'avant les réparations | 44/50 : le flotteur reste en jeu (« mode 2 y 81 »), le bloc quitte la barre, pas de « … est tombé » pour les joueurs en jeu, titre long du forfait : le banc voit bien les défauts |
| `minijeux-banc.js tout` (B1-B12, serveur neuf, `jeux.essai.visible: true`) | **137/137** |
| `lg1-preparation.js` (LG1, serveur neuf) | **55/55** |
| Mise à jour 2.8.0 → 2.9.0 comme au guide § 14 (`maj-a-chaud.js … sur-place`, jar 2.8.0 du pack publié `63c229e`, `YML=minijeux.yml`) | **41/41** : `minijeux.yml` mis à jour tout seul, `Tout est en ordre ✔` |

## Le Cache-cache déguisé (2.10.0)

Jeu `cachecache` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.cachecache`) : logique pure (`Traque` : rôles tirés au
sort, temps pour se cacher puis chasse, prises, trouvé → chercheur, départs, provocations volontaires et automatiques,
verdicts et récompenses : meilleur chercheur, plus longue cachette, meilleur déguisement, points ; `Camouflage` : immobile
N secondes sur une case libre → vrai bloc aligné, rayon d'un coup d'épée contre une boîte), `PartieCacheCache`
(chercheurs enfermés et aveuglés dans une salle sous la carte, cacheurs invisibles et sans pseudo, bloc d'affichage qui
les suit, faux bloc envoyé aux autres seulement quand ils sont figés, mains vides vues des autres, coups vus par le
geste du bras, défense à l'épée en bois, corne pour provoquer, barre de boss, tableau, récapitulatif, bilans, stats,
revanche), `MenuDeguisement`, `EcouteurCacheCache`, trois cartes dessinées par le code (`DessinVillage`,
`DessinManoirHante`, `DessinEntrepot`, outils `Atelier`), choix et vote de la carte (`CarteCacheCache`), réglages
`minijeux.yml` `jeux.cachecache` (`ReglagesCacheCache`).

**Hors jeu** : `TraqueTest` (15 tests : tirage des chercheurs ; temps pour se cacher puis chasse ; un trouvé devient
chercheur ; au temps les cacheurs gagnent ; un seul survivant ; les chercheurs partent (un cacheur est promu, ou le
dernier gagne) ; les cacheurs partent ; trouvé sans devenir chercheur ; provocations (pas avant la chasse, attente,
points) ; seul c'est une visite ; meilleur déguisement ; camouflage ; rayon ; lecture des cartes ; titres des
déguisements), `CartesCacheCacheTest` (7 tests : chaque état est un vrai bloc, **sans propriétés sur un bloc qui n'en a
pas** ; départs et sorties ; tout se rejoint sans sortir de la carte ni se coincer (parcours à pied : marches, échelles,
chutes de 6 blocs au plus), la salle d'attente fermée ; **chaque déguisement a au moins 12 exemplaires et 8 cachettes**
(cases libres sur un vrai sol, à côté d'un objet pareil) ; décor riche (≥ 70 sortes de blocs, > 40 000 blocs, ≥ 40
lumières) ; caractère propre à chaque carte ; dessin rapide), `ImagesCartesTest` (plans en images avec
`-Dcachecache.images=<dossier>`), `MondesEtReglagesTest` (`jeux.cachecache` livré = valeurs du code ; abîmé : bornes,
carte inconnue), `ConfigUpdatesTest` (`minijeux.yml` 2.9.0 jamais modifié → remplacé ; empreinte 2.9.0 dans
`PublishedConfigs`), `RetouchesCacheCacheTest` (10 tests, retouches du directeur artistique : aucune cachette
dans le noir (simulation de la lumière `Eclairage`, ≥ 7 sur chaque case abritée atteignable, graines 7 et 2026) ; la
lumière se calcule comme dans Minecraft ; les pancartes se lisent sans balise (largeur en pixels ≤ 90) ; départs
dégagés ; chaque déguisement dit où se cacher ; zones par étage ; menu centré ; égalités toutes citées ; frôlements
comptés pendant la chasse seulement ; déguisements nommés sans article). Total JUnit : **942**.

**Sur un vrai serveur** : `tools/dev/bot/cachecache-banc.js <port> <rcon> <dossier> <jar> tout` (serveur `--prod` avec
`MiniJeuxTest.jar` dans `plugins/`, `LEQG_TEST_CACHE` défini pour le redémarrage de C4). Les bots frappent comme un
joueur : le chercheur est posé à 1-3 blocs du cacheur, dans l'axe, sans obstacle, vise la case (ou le cacheur qui
bouge) et fait le geste du bras. Le faux bloc est lu dans le monde **du bot chercheur** (`bot.blockAt`) : il y voit
un bloc là où le serveur n'a que de l'air. Nouveau dans le plugin de test : `mjtest cachette <joueur>` pose le joueur
sur la case libre la plus proche d'un objet pareil à son déguisement (captures).

| Scénario | Ce qui est vérifié |
|---|---|
| C1 (4 bots, « Le Village du QG », 15 s pour se cacher) | file, arène, aventure ; un chercheur, trois cacheurs ; carte annoncée ; le chercheur dans la salle sous la carte, aveuglé et ralenti, sans épée, en tenue rouge ; les cacheurs invisibles, épée en bois, corne, déguisement ; le menu des déguisements s'ouvre à l'arrivée et un clic change le déguisement (et le bloc en main) ; vu d'un autre bot : rien dans la main d'un cacheur ; immobiles : niveau 1 et « Tu es un vrai bloc » ; la chasse : le chercheur sort avec son épée, titre ; **le chercheur voit le faux bloc du déguisement choisi là où le serveur a de l'air** ; un coup : « Touché ! Encore 3 coups. » / « Tu es touché ! … », le cacheur n'est plus un bloc, le faux bloc disparaît ; trouvé au bout des coups, annoncé à tous (« 2 cacheurs restent cachés. ») ; le trouvé devient chercheur (visible, tenue, épée, plus de déguisement) et en trouve un autre, qui bougeait ; le dernier : « Les chercheurs gagnent ! Tout le monde a été trouvé. », meilleur chercheur, plus longue cachette, meilleur déguisement, journal des trois prises, bilans, titre de fin, tout le monde visible ; au salon : plus d'effet, plus de vol permis, niveau 0, la boussole ; revanche ; arène supprimée ; stats `mj.cachecache.*` (victoire du trouvé comptée avec les chercheurs) ; survie identique (relevé et copie NBT), ni invisible ni aveuglé, pas de vol, aucune tombe, aucune erreur |
| C2 (2 bots, « L'Entrepôt du QG », chasse d'une minute, bruit toutes les 6 s) | corne refusée avant la chasse ; « Provocation ! +3 points », la suivante attend ; le cacheur figé bouge : « Tu bouges… », **son faux bloc disparaît chez le chercheur** ; barre violette « Les cacheurs font du bruit » à la moitié ; « Les cacheurs gagnent ! Duo1 n'a jamais été trouvé. » au temps ; bilans (« Jamais trouvé ! tu as tenu 1:00, 1 provocation · … points. », « Tu cherchais : 0 cacheur trouvé · 0 point. ») ; stats (survécu, victoire du cacheur, provocation) ; survie identique |
| C3 (3 bots, « Le Manoir hanté ») | le chercheur se déconnecte en pleine chasse : un cacheur devient chercheur (titre, « Les chercheurs sont partis : … cherche maintenant. », épée, tenue) ; reconnexion en survie identique ; le nouveau chercheur rentre par `/survie` : « Les cacheurs gagnent ! Les chercheurs sont partis. », « … et … ont quitté la partie. » ; puis à deux (C3b) : le cacheur part : « Les chercheurs gagnent ! Les cacheurs sont partis. » ; survies identiques, arènes supprimées, coffres rendus |
| C4 (3 bots) | `save-all` puis `kill -9` en pleine chasse, un cacheur figé : au redémarrage, l'arène est supprimée, chacun retrouve sa survie à la connexion (ni invisible, ni aveuglé, pas de vol), coffres rendus |
| C5 | les trois cartes : arène, « Carte : … », aucun état de bloc inconnu ni ornement raté, chercheur dans la salle sous le cacheur, mur invisible tout autour ; un joueur du salon regarde (`/qg regarder`) ; arrêt par l'admin : retour au salon sans rien du jeu |
| C6 (1 bot) | « Il manque encore 3 joueurs. » ; visite lancée par l'admin : « Visite de la carte », pas de corne ; clic droit sur le bloc en main : le menu, nouveau déguisement ; un vrai bloc ; « Visite terminée : … en vrai bloc. » ; salon sans rien du jeu ; pas de revanche ; aucune stat |
| C7 (15 bots, Village) | deux chercheurs et treize cacheurs, départs distincts, la plupart se figent, la chasse commence ; arrêt par l'admin : tous au salon, plus personne d'invisible ; aucune erreur ; arène supprimée, coffres rendus |

**Retouches du directeur artistique (2.10.0, avant publication)** : textes (pancartes qui affichaient « <bold> »,
déguisements sans article, majuscule après « ! », « Partie arrêtée avant la chasse : rien n'est compté. », ex æquo
tous cités, « Jusqu'au bout », meilleur déguisement avec son temps, « Sang-froid » pour les frôlements), le cacheur
touché le voit (titre « Touché ! », coups restants, son), la provocation aussi (sous-titre, notes), menu centré avec le
nombre d'exemplaires et les bonnes cachettes, ouvert à l'arrivée même en visite, départs dégagés ; cartes : Manoir
éclairé (lanternes accrochées là où la simulation trouve du noir), chambres et grenier meublés, tourelles, balcon,
lierre, fenêtres allumées ; Village : ruelles, intérieurs, grange, moulin pointu aux ailes en croix, maisons et auberge
(volets, jardinières, enseigne lisible des deux côtés : `Ornements` écrit les deux faces d'une pancarte suspendue) ;
Entrepôt : façade « ENTREPÔT DU QG », quais à rideaux de fer, toit, château d'eau, palettes, conteneurs nervurés dont
un ouvert ; salle d'attente propre à chaque carte (cave, bureau, grange). Banc mis à jour (C1 : sous-titre du cacheur
touché ; C2 : « Jamais trouvé ! Tu as tenu… », sous-titre de provocation ; C5 : partie arrêtée avant la chasse ; C6 :
menu ouvert à l'arrivée). Résultats : JUnit 942/942 ; `cachecache-banc.js` C1 C2 136/136 (C1 99, C2 37), C3-C7
168/168 (C3 43, C4 25, C5 68, C6 22, C7 10). Le banc C1 a échoué une fois quand le vrai client tournait en même temps
sur la machine (charge) : relancé seul, tout passe. Au vrai client, captures avant (directeur artistique) et après
pour les trois cartes, plus une partie en cacheur à l'Entrepôt (menu centré, « Touché ! Encore 3 coups »,
« Provocation ! +3 points ») et une en chercheur au Manoir (récapitulatif sans article, avec le temps du meilleur déguisement).

Pièges du banc : la réponse de `data get entity … active_effects` est abrégée (`...`) dès qu'elle est longue : le banc
demande `execute if data entity … active_effects[{id:"minecraft:blindness"}]` ; en 26.x, l'armure n'est plus dans
`Inventory` (cases 100-103) mais dans `equipment` (`equipment.chest.id`) ; les effets de survie s'écoulent pendant
qu'un joueur est en survie entre deux parties : l'état « avant » est repris avant la deuxième (C3b).

**Résultats sur la version finale (2.10.0)** :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 930 tests, 0 échec (942 après les retouches du directeur artistique) |
| `cachecache-banc.js` C1-C4 | C1 97, C2 35, C3 42, C4 24 : 198 réussis, aucun échec |
| `cachecache-banc.js` C5 C6 C7 | 96/96 (C5 65, C6 20, C7 10) |
| B1-B12 (cadre des mini-jeux, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.9.0 → 2.10.0 sur place (`maj-a-chaud.js`, `minijeux.yml`) | 41/41, « Tout est en ordre ✔ » |

Réparé grâce au banc : la revanche n'était pas proposée (elle est propre à chaque jeu : ajoutée dans `nettoyer()`) ;
un cacheur trouvé gagnait comme cacheur (il gagne maintenant avec son camp final, les chercheurs) ; **le faux bloc
d'un cacheur figé restait chez les autres quand il se remettait à marcher** ; le toit de la chapelle du Manoir posait
`blackstone[type=bottom]` (dalle demandée pour un bloc plein sans dalle : `Atelier.dalleDe`, et le test des cartes
refuse maintenant toute propriété sur un bloc qui n'en a pas).

**Au vrai client** (écran virtuel, portablemc, pack de ressources refusé) : pour chaque carte, le compte à rebours, la
visite (tableau, barre de boss, « Tu es un vrai bloc »), la vue de dos, le menu des déguisements, trois vues d'ensemble
et huit à dix vues à hauteur de joueur ; une partie au Village avec le client en chercheur et trois bots cacheurs posés
près d'un objet pareil à leur déguisement (`mjtest cachette`) : salle d'attente aveugle, « À toi de chercher ! »,
lanterne, composteur et four cachés parmi les vrais, « Touché ! Encore 3 coups. », puis le cacheur trouvé devient
chercheur (tenue rouge, « Cacheurs : 2 · Chercheurs : 2 »). Le Manoir est volontairement sombre (minuit) : à revoir
par le directeur artistique ; quelques vues tombent dans un mur ou une haie (auberge, cave, labyrinthe, atelier).

**Contre-vérification sceptique (2.10.0, avant publication)**. Relecture de tout le code du jeu, puis attaques. Trouvé
et réparé :

- un cacheur **promu chercheur pendant le temps pour se cacher** (le chercheur est parti, il reste au moins deux
  cacheurs) sortait tout de suite, sans aveuglement et avec son épée : il voyait où les autres se cachaient. Il attend
  maintenant dans la salle, aveuglé et ralenti, sans épée, et sort avec les autres à la chasse ;
- **un camp vide avant la chasse** (à deux, le chercheur part ; ou tous les cacheurs partent) : « Les cacheurs
  gagnent ! », une partie et une victoire comptées, alors que le bilan disait « rien n'est compté ». La partie est
  maintenant arrêtée (« Plus aucun chercheur avant la chasse : la partie s'arrête, rien n'est compté. »), sans stat
  (`Traque.injouableAvantLaChasse`) ;
- l'équipe « pseudos cachés » restait dans le tableau d'un **spectateur** (`/qg regarder`) reparti au salon : il ne
  voyait plus les pseudos de ces joueurs. Elle est retirée dès qu'il quitte l'arène, et à la fin ;
- immobile sur **un tapis ou une dalle**, la barre d'expérience se remplissait mais on ne devenait jamais un bloc (on se
  croyait caché) : la barre reste vide et la barre d'action dit « Pas ici : il faut une case vide, sur un sol plein… »
  (`Camouflage.coince`) ;
- visite sans aucun joueur : le récapitulatif ne plante plus.

Hors jeu : `TraqueTest` +2 (`unCampVideAvantLaChasse`, `coinceSurUneCaseImpossible`). Nouveau banc
`cachecache-banc.js` **C8a-C8d** :

| Scénario | Ce qui est vérifié |
|---|---|
| C8a (2 bots) | le chercheur se déconnecte pendant le temps pour se cacher : message, « partie arrêtée », bilan « rien n'est compté », pas de « Les cacheurs gagnent ! », aucune stat (ni partie, ni victoire), journal du serveur, salon propre, arène supprimée ; reconnexion : survie identique |
| C8b (3 bots + 1 spectateur) | le spectateur reçoit l'équipe des pseudos cachés, puis la perd en repartant au salon ; un cacheur sur un tapis : « Pas ici », niveau 0, barre d'expérience vide ; tapis retiré : vrai bloc ; le chercheur rentre par `/survie` pendant le temps pour se cacher : un cacheur promu, aveuglé, ralenti, dans la salle, sans épée, tenue rouge, plus déguisé ; les autres prévenus ; à la chasse il sort avec son épée ; survies identiques, coffres rendus |
| C8c (4 bots) | deux parties en même temps (Village et Entrepôt) : chacun n'entend que la sienne ; un vrai bloc dans chacune ; `leqg reload` au milieu : les deux continuent ; `leqg minijeux arreter <partie A>` : A au salon, B intacte ; puis B ; aucune erreur, arènes supprimées, survies identiques |
| C8d (2 bots, chasse d'une minute) | « Les cacheurs gagnent ! » au temps, puis pendant les résultats le cacheur se déconnecte et le chercheur rentre en survie : aucune erreur, arène supprimée, survies identiques, la victoire du cacheur et « survécu » comptés |

Attaques déjà couvertes par C1-C7 et rejouées : `/survie` et déconnexion en pleine chasse (C3), `kill -9` (C4),
regarder et arrêt (C5), seul (C6), 15 joueurs (C7) ; réglages abîmés (`MondesEtReglagesTest`). Vu en relisant, sans
réparation : le vol est permis (pour tenir debout sur un faux bloc) mais refusé dès qu'il commence ; la salle d'attente
se vérifie fermée (`CartesCacheCacheTest`, portes comprises) ; les blocs qui suivent ne sont jamais sauvegardés
(`setPersistent(false)`) et l'arène est supprimée au démarrage après un `kill -9` ; un spectateur voit les cacheurs en
transparence (comme dans Minecraft) : sans importance, il ne joue pas.

Résultats sur la version finale : JUnit **942/942** (dont `TraqueTest` 17), tests Python 130 OK, `check-config` 69/69 ;
`cachecache-banc.js` C1 C2 **136/136**, C3-C8d **306/306** (C3 à C7 168, C8a-C8d 138) ; B1-B12 **137/137** ; mise à
jour 2.9.0 → 2.10.0 (`maj-a-chaud.js`) **41/41** ; LG1 **55/55** (un premier passage à 54/55 : LG1-50b, la radio rouge
du loup restée en attente quand le loup tiré au sort est LgBea, dont l'inventaire est plein ; rien à voir avec le
Cache-cache, relancé : 55/55).

## Le Sky Wars (2.11.0)

Jeu `skywars` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.skywars`) : logique pure (`Butin` : tables pondérées des
îles de départ, du milieu et du centre, **noyau** commun à toutes les îles de départ, remplissage ; `Calendrier` :
remplissage des coffres, bordure qui rétrécit, fin ; `Groupes` : chacun pour soi ou par deux, îles et couleurs ;
`ReglagesSkyWars`), `PartieSkyWars` (cages de verre teinté posées puis ouvertes, coffres remplis au départ et une fois
en cours de partie, bordure, morts et éliminations avec le dernier coup (10 s), équipes de deux sans coups entre
coéquipiers, blocs : seuls ceux posés par les joueurs se cassent, TNT refusée, lave et eau des seaux suivies, perles
et chorus gardés dans l'arène, tableau, barre de boss, bilans, stats, revanche), `EcouteurSkyWars` (seaux, fluides,
feu, téléportations), trois cartes dessinées par le code (`DessinArchipel`, `DessinVolcans`, `DessinGlaces`, outils
`Socle`, `Assemblage`, `Rep`), choix et vote de la carte (`CarteSkyWars`), réglages `minijeux.yml` `jeux.skywars`.

**Hors jeu** : `LogiqueSkyWarsTest` (16 tests : noyau identique sur chaque île, au moins 40 blocs, une arme et deux
pièces d'armure ; garanties des îles et du centre ; remplissage ; poids des tables ; calendrier ; groupes et îles ;
choix de la carte selon le nombre d'îles ; vote), `CartesSkyWarsTest` (8 tests, graines 7, 42, 1234, -99, 20261205 :
chaque état est un vrai bloc ; ni glace, ni eau, ni neige poudreuse, ni feu, ni TNT ; nombre d'îles ; cages (3 × 3
vides, sol plein dessous, tournées vers le centre) ; coffres (devant libre, rien de plein au-dessus, exactement trois
par île de départ, assez au milieu et au centre) ; lave seulement dans le cratère des Volcans, loin des départs ; vide
le plus long entre une île de départ et le milieu ≤ 20 blocs, entre le milieu et le centre ≤ 20 ; bordure, spectateurs,
hauteur d'élimination ; dessin déterministe), `ImagesSkyWarsTest` (plans en images), `MondesEtReglagesTest`
(`jeux.skywars` livré = valeurs du code ; abîmé : joueurs-max ramené à 12 îles, carte inconnue, bornes ; par deux),
`ConfigUpdatesTest` (`minijeux.yml` 2.10.0 jamais modifié → remplacé ; empreinte 2.10.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/skywars-banc.js <port> <rcon> <dossier> <jar> tout` (serveur `--prod` avec
`MiniJeuxTest.jar` dans `plugins/`, `LEQG_TEST_CACHE` défini pour le redémarrage de W5). Nouveau dans le plugin de
test : `mjtest coffres <joueur> <rayon>` (chaque coffre proche et son contenu) et `mjtest autour <joueur> <rayon>` (les
blocs autour des pieds, par type : les cages).

| Scénario | Ce qui est vérifié |
|---|---|
| W1 (4 bots, « L'Archipel du QG », remplissage à 40 s, bordure à 70 s) | arène ; une cage de verre chacun, quatre couleurs, on n'en sort pas ; quatre îles distinctes ; trois coffres par île, ≥ 24 blocs, une arme, une pièce d'armure ; **le même noyau sur chaque île** ; annonce de la carte et du programme ; cages ouvertes au départ ; barre « Remplissage des coffres dans … » ; un bot ouvre un coffre ; poser un bloc ; l'île ne se casse pas (barre d'action), son propre bloc oui et revient dans l'inventaire ; TNT refusée ; « Les coffres se remplissent dans 30 secondes. » puis « Les coffres se remplissent ! » : un coffre vidé a un nouveau butin ; perle en vol puis chute : « Sw2 est tombé dans le vide. 3 joueurs en vie. », spectateur, perle retirée ; frappé puis poussé : « Sw3 a été poussé dans le vide (par Sw1). » ; « La bordure rétrécit ! » et elle rétrécit ; `kill` : « Sw4 est mort. » ; « Sw1 gagne ! », bilans, titre ; salon propre (boussole, rien du jeu, ni barre ni heure) ; revanche ; arène supprimée ; stats (parties, victoire, élimination, coffre, morts) ; survie identique (relevé et copie NBT), aucune tombe, aucune erreur |
| W2 (seul, « Le Royaume des glaces ») | entraînement lancé par l'admin, cage puis départ, trois coffres pleins ; chute dans le vide : de retour sur son île, toujours en jeu, titre « Oups ! » ; `/qg quitter` : salon propre, arène supprimée, aucune stat ; survie identique |
| W3 (4 bots par deux, « Les Îles volcaniques ») | deux équipes de deux annoncées, coéquipiers sur la même île ; pas de coup entre coéquipiers ; une équipe à moitié tombée n'est pas éliminée ; « L'équipe … est éliminée ! », « L'équipe … gagne ! » ; victoire comptée pour les deux gagnants (même celui tombé), aucune pour les perdants ; survies identiques |
| W4 (3 bots, Archipel) | déconnexion en pleine partie avec des objets du jeu : « Part1 abandonne. 2 joueurs en vie. », reconnexion en survie identique ; `/survie` du suivant : « Part3 gagne ! » ; abandon compté, pas une mort ; arène supprimée, coffres rendus |
| W5 (2 bots, Glaces) | `kill -9` en pleine partie après `save-all` : arène supprimée au redémarrage, chacun en survie identique à la connexion |
| W6 (12 bots) | Archipel à 12 : douze îles distinctes, douze cages ; Volcans demandé à 12 : l'Archipel à la place ; Volcans et Glaces à 8 : huit îles distinctes ; arrêt par l'admin : retour au salon, pas de revanche, arène supprimée ; aucune erreur, aucun état de bloc inconnu |

**Résultats (2.11.0)** :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 969 tests, 0 échec |
| `skywars-banc.js tout` (W1 102, W2 23, W3 53, W4 28, W5 15, W6 107) | 330/330 |
| Après les retouches du directeur artistique : JUnit | 973 tests, 0 échec (nouveaux : `MenuJeuxTest`, coffres lisibles, bilan, plantes) |
| Après les retouches : `skywars-banc.js tout` (W1 109, W2 23, W3 53, W4 28, W5 15, W6 107 ; nouveau dans W1 : bordure invisible au départ, nom du coffre, plante fauchée sans message ni butin, barre dorée « Victoire de Sw1 ! », sous-titre « Dernier debout sur l'Archipel du QG », bilan « Tu n'as éliminé personne… » ; W3 : « 2 équipes en vie. » ; les cages comptent le verre clair et teinté) | 337/337 |
| B1-B12 (cadre des mini-jeux, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.10.0 → 2.11.0 sur place (`maj-a-chaud.js`, jar 2.10.0 du pack publié `1620281`, `YML=minijeux.yml`) | 41/41 : « Nouvelle version de LEQG posée (2.11.0) », `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`, « 10 jeux (… cachecache, skywars, essai) », `Tout est en ordre ✔` |

Réparé grâce au banc et au vrai client : la revanche n'était pas proposée (ajoutée dans `nettoyer()`, une vraie
partie seulement) ; le tableau disait « Coffres remplis : 3:30 » avant le remplissage (maintenant « Remplissage dans :
3:29 », « Bordure dans : … », puis « Bordure : encore … » pendant qu'elle rétrécit).

**Au vrai client** (écran virtuel, portablemc, pack de ressources refusé, `renderDistance:16` pour les vues d'ensemble
sans brouillard) : pour chaque carte, la cage pendant le compte à rebours, le départ (titre « Sky Wars / Entraînement »,
tableau, barre de boss), l'île vue de dos, quatre vues d'ensemble (dessus, sud, ouest, nord-est, prises à l'intérieur
de la bordure : dehors, l'écran est rouge et rayé) et cinq vues joueur (son île, vers le centre, le milieu, le centre,
le centre vu d'en haut) ; une partie sur l'Archipel avec trois bots (cage jaune, « Sois le dernier debout ! », coffre
ouvert, chute annoncée, « Coffres remplis ! », bordure qui arrive, « LEQGTest gagne ! », revanche au salon).

### Contre-vérification sceptique du Sky Wars (2.11.0)

Relecture complète du jeu (`PartieSkyWars`, `EcouteurSkyWars`, `SkyWars`, réglages, cadre) et attaques sur un vrai
serveur. Réparé (chaque réparation a son contrôle, et **le même banc rejoué avec le jar d'avant échoue sur chacun**) :

| Trouvé | Réparation | Vérifié par |
|---|---|---|
| Deux morts au même moment (deux `kill`, deux chutes) : « Personne ne gagne cette fois. », aucune victoire | les derniers tombés ensemble (même passage de la boucle, `Rangs`) gagnent ensemble ; personne si le dernier debout est parti (`Groupes.derniersTombes`) | `lesDerniersTombesEnsembleGagnentEnsemble`, W7 « Égalité entre Sc2 et Sc3 ! », victoires comptées |
| **Menu des spectateurs** (touches 1 à 9, tous les jeux) : un spectateur d'une arène se téléportait vers un joueur du salon (ou d'une autre partie) et y restait **en mode spectateur, en vol, sans la boussole** | téléportation `SPECTATE` qui change de monde depuis le monde des mini-jeux refusée (`EcouteurJeux.onSpectate`) | W7 (paquet `spectate` vers un bot du salon) |
| Entraînement : la bordure rétrécissait quand même ; dehors, on « mourait », on revenait sur son île… dehors, en boucle | un entraînement n'a pas de bordure (`Calendrier.sansBordure`) | `lEntrainementNaPasDeBordure`, W7 (bordure ≥ 999, barre sans bordure) |
| Entraînement : `/qg quitter` comptait un abandon (et une partie finie au temps comptait `parties`), alors que la doc dit « jamais pour un entraînement » | nouveau `Jeu.compteLesStats()` (le cadre ne compte rien quand il dit non) ; Sky Wars : pas en entraînement | W7 (après une écriture complète des compteurs, 65 s) |
| Un seau d'eau vidé dans un bloc de la carte (dalle, barrière, feu de camp) le rendait « posé » : on pouvait ensuite le casser ; et reprendre l'eau d'un bloc posé l'oubliait | refusé (« Pas dans un bloc de la carte. ») ; reprendre l'eau n'oublie que la source | W7 (dalle refusée et intacte, eau posée puis reprise au seau) |
| Une chute mortelle disait « est mort » : le coup mortel annulé par le cadre n'est pas gardé par Minecraft | la cause des derniers dégâts est retenue par l'écouteur avant le cadre (`PartieSkyWars.pourquoi`) : « s'est écrasé », « a fini dans la lave », « a brûlé », « a été abattu » (à l'arc) | `laPhraseDeLaMortSuitLaCause`, W7 « Sc1 s'est écrasé. » |
| Les objets de la petite grille d'artisanat ne tombaient pas à la mort | ils tombent avec le reste | relecture |
| Un spectateur venu regarder gardait les couleurs des équipes (par deux) au salon | retirées quand il quitte l'arène | relecture |

Nouveaux scénarios du banc : **W7** (5 bots) `/survie` pendant le compte à rebours (la partie continue à trois),
`leqg reload` en pleine partie, seau d'eau, chute mortelle, menu des spectateurs, deux `kill` dans la même commande,
`/survie` pendant les résultats, puis un entraînement (pas de bordure, aucune stat même en abandonnant) ; **W8** deux
parties de Sky Wars en même temps (Archipel et Glaces) : chacune finit de son côté, rien ne passe de l'une à l'autre.

Relu sans défaut : règle d'or (`dansLArene` avant de toucher un joueur, `Presence`, `quitterLesParties` du cadre),
perles et chorus (jamais hors de l'arène, retirées à l'élimination et à la fin), feu (rien ne s'allume), lave et eau
(jamais sous `yPoseMin` ni au-delà du bord), TNT, coffres (remplis au départ et une fois, comptés une fois par
remplissage), stats (une vraie partie seulement), réglages abîmés (bornes, avertissements), textes et accords.

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 976 tests, 0 échec (3 nouveaux) |
| Tests Python · `check-config.py` | 130 OK · 69 OK |
| `skywars-banc.js tout` (W1 110, W2 23, W3 54, W4 28, W5 15, W6 107, W7 60, W8 48) | 445/445 |
| W7 seul, banc final (attente de l'écriture des compteurs) | 60/60 ; avec le jar d'avant : 45/60 (toutes les réparations détectées) |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) | 137/137 |
| LG1 (`lg1-preparation.js`, serveur neuf `--prod`) | 55/55 |
| Mise à jour 2.10.0 → 2.11.0 sur place (`maj-a-chaud.js`, jar 2.10.0 du pack publié `1620281`, `YML=minijeux.yml`) | 41/41 : « Nouvelle version de LEQG posée (2.11.0) », `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`, « 10 jeux », `Tout est en ordre ✔` |

Note pour les bancs : un bot mineflayer ne prend pas de dégâts de chute fiables (le serveur les calcule d'après le
client) : la chute mortelle est donnée par `damage <joueur> 100 minecraft:fall` ; un seau se vide par « utiliser
l'objet » (`activateItem` en regardant le bloc), pas par `activateBlock`.

## Le Dessine et devine (2.12.0)

Jeu `dessine` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.dessine`) : logique pure (`Devinette` : propositions
comparées sans accents, majuscules, espaces ni petits mots, pluriels simples, « presque » à une lettre près, réactions
du dessinateur, masque et indices ; `Points` ; `Mots` : 372 mots en trois listes, trois mots proposés un par
difficulté, sans répétition ; `Planche` : le tableau 32 × 18, traits continus, tailles 1/3/5, pot de peinture, annuler,
historique ; `Couleur` : 16 couleurs ; `ReglagesDessine`), `PartieDessine` (tours, choix du mot, pinceau à distance,
chat du jeu : le mot n'est jamais montré aux autres, ceux qui ont trouvé parlent entre eux, le dessinateur n'écrit que
des réactions ; indices, points, podium, classement, tableau à droite, barre de boss, bilans, stats, revanche),
`MenuDessine` (choix du mot, palette, réactions), `EcouteurDessine` (molette accroupi, touche main secondaire),
`PorteDessine` (salle du chat, sonde du banc), trois salles dessinées par le code (`DessinAtelier`, `DessinCinema`,
`DessinClasse`, communes : `Salle`, `PlanDessine`, `Lettres`), choix et vote de la salle (`CarteDessine`), réglages
`minijeux.yml` `jeux.dessine`.

**Hors jeu** : `LogiqueDessineTest` (17 tests : accents, majuscules, espaces et petits mots ignorés ; pluriels ;
« presque » ; mot dans une phrase trouvé et jamais montré ; réactions du dessinateur ; masque et longueur ; indices
progressifs, jamais tout le mot ; points des trouveurs et du dessinateur ; tours et classement ; mots livrés nombreux,
variés et sans doublon ; trois mots, un par difficulté, sans répétition ; mots lus dans les réglages ; trait sans trou
et tailles ; pot de peinture et annuler ; historique limité ; palette ; réglages par défaut), `CartesDessineTest`
(6 tests : chaque état est un vrai bloc ; tableau blanc, éclairé, sans ombre ; chaque place tient debout ; **de chaque
place on voit tout le tableau** ; le dessinateur voit et vise tout le tableau, sa tête ne cache rien à personne ; les
trois salles sont différentes), `MondesEtReglagesTest` (`jeux.dessine` livré = valeurs du code ; abîmé : bornes,
salle inconnue, listes de mots trop courtes ou pas des listes), `ConfigUpdatesTest` (`minijeux.yml` 2.11.0 jamais
modifié → remplacé ; empreinte 2.11.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/dessine-banc.js <port> <rcon> <dossier> <jar> tout` (serveur déjà allumé,
`--prod`, avec `MiniJeuxTest.jar` dans `plugins/` ; `LEQG_TEST_CACHE` défini pour le redémarrage de D4). Nouveau dans
le plugin de test : `mjtest dessine <joueur>` (état de la partie : phase, dessinateur, mot, tableau, `tableau=x0,y0,z`)
et `mjtest dessine <joueur> peindre <ms> [gomme]` (tient le clic du pinceau pendant ce temps).

| Scénario | Ce qui est vérifié |
|---|---|
| D1 (4 bots dans l'Atelier, un témoin resté en survie) | arène ; menu des trois mots ; mot facile choisi ; outils dans la barre ; le pinceau peint (≥ 5 cases en balayant) et ne se jette pas ; le dessinateur ne peut écrire ni le mot, ni des lettres, ni par `/g`, ni par `!` ; une réaction passe ; proposition fausse ; « presque » montré à son seul auteur ; mot trouvé en majuscules sans accents (+10) ; « X a trouvé ! (le premier) » ; le mot n'est jamais montré à ceux qui cherchent, le journal du serveur ne l'a qu'à la fin du dessin ; ceux qui savent parlent entre eux ; « Tout le monde a trouvé ! » ; révélation exacte (« Le mot était … +10, +8, +7. … gagne +6 pour son dessin. ») ; le dessinateur quitte la scène ; mot moyen sans choix ; pas d'indice avant la moitié du temps, puis un indice ; « Personne n'a trouvé » sans points ; chacun dessine une fois ; classement de quatre lignes ; gagnant sur le bloc d'or, titre ; salon propre ; revanche ; bilan ; le témoin ne voit rien ; stats ; survie identique ; arène supprimée ; aucune erreur |
| D2 (seul, Salle de classe) | entraînement : une idée de mot, peinture, double clic « tout effacer », `/qg quitter`, aucune stat, survie identique |
| D3 (3 bots, Cinéma, 2 tours) | « Chacun dessine 2 fois. », « Dessin 1 sur 6 » ; le dessinateur part : « Le dessinateur est parti… », dessin suivant ; reconnexion en survie identique ; « Il ne reste qu'un joueur… » |
| D4 (2 bots) | `kill -9` en plein dessin après `save-all` : arène supprimée au redémarrage, chacun en survie identique |
| D5 (12 bots) | les trois salles à 12 : douze places distinctes, « Dessin 1 sur 12 » ; arrêt par l'admin : « Dessine et devine : partie arrêtée. », ni place ni points, pas de revanche, arène supprimée |

**Résultats (2.12.0)** :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1001 tests, 0 échec |
| `dessine-banc.js tout` (première version : D1 105, D2 20, D3 30, D4 23, D5 77) | 255/255 |
| `dessine-banc.js tout` (version finale : dessinateur reculé, contrôles `/g` et `!`) | 257/257 (D1 107 dont les réglages, D2 20, D3 30, D4 23, D5 77) |
| B1-B12 (cadre des mini-jeux, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.11.0 → 2.12.0 sur place (`maj-a-chaud.js`, jar 2.11.0 du pack publié `8764d4f`, `YML=minijeux.yml`) | 41/41 : « Nouvelle version de LEQG posée (2.12.0) », `minijeux.yml` mis à jour tout seul, `Tout est en ordre ✔` |

Réparé grâce au banc et au vrai client : le premier qui trouvait recevait 3 points au lieu de 10 (rang compté à
partir de 0) ; après un arrêt par l'admin, le bilan disait « 0 point, 1re place » (plus de bilan) ; au vrai client, le
dessinateur était trop près et trop bas (il levait la tête de 60° et ne voyait pas tout le tableau) : il est reculé
(z = 13,5, regard à -30°) et le test `leDessinateurVoitEtVise` vérifie que sa tête ne cache rien ; « Noir » écrit en
noir ne se lisait pas dans la palette (carré gris foncé, nom en blanc).

**Au vrai client** (écran virtuel, portablemc, pack de ressources refusé, chat vidé par F3+D avant chaque capture) :
pour chaque salle, l'estrade, le dessin vu par le dessinateur, le dessinateur de dos, cinq vues d'ensemble (gradins
face au tableau, haut du fond, côté, tableau vers les gradins, dessus) et trois vues joueur (premier rang, dernier
rang, bout de rang) ; un essai de traits à la souris (17, 17, 17, 11 et 8 cases peintes, traits continus). Le script
qui dessine en se téléportant rate parfois une case (défaut de l'automatisation, pas du jeu) ; les traits « courbes »
vus de loin viennent de la géométrie (regard à pitch constant sur un plan vertical).

**Pas testé ici** : le vocal réel (`vocal-des-devineurs`), la molette accroupie et le pot de peinture au vrai client
(testés hors jeu et par la sonde du banc), l'avis des joueurs sur la longueur des mots difficiles.

### Retouches du directeur artistique (Dessine et devine, 2.12.0)

**Jeu** : tableau de droite rétréci pendant un dessin (titre « Dessine », les cinq premiers et toi, noms coupés à 10
lettres, « – » au lieu des rangs tant que tout le monde a 0 point, pas de ligne `/qg quitter` ; le dessinateur ne voit
que le temps, le dessin et son mot) grâce à deux crochets du cadre (`Jeu.ligneQuitter`, `Jeu.titreTableau`) ; les trois
mots aussi dans le chat du dessinateur, cliquables (`ClickEvent.callback`, un clic, valable pour ce choix seulement),
menu des mots sur fond gris ; « Trouvé ! » vert foncé gras et « +10 · mot » en or (1,5 s) ; le mot en titre à la
révélation ; masque des devineurs en gras, lettres dévoilées en or, masque dans la barre de boss, carillon à chaque
indice ; **ligne droite** (accroupi : clic au début, clic à la fin ; un seul geste pour « annuler » ; repère cyan au
début ; annulée si on se relève) ; plus de barre d'action par-dessus le nom de l'objet quand on change de couleur ;
fin : trophée et nom du gagnant (ou « BRAVO ») au tableau, feux d'artifice, estrade en quartz et bannières au podium ;
regard du dessinateur à -25° ; premières places aux rangs 3 et 4 (au milieu des gradins). Lettres C, G, O, Q à coins
carrés. **Cartes** : Atelier (enseigne au-dessus du tableau, sur un panneau en bouleau ; tapis blancs à liserés ;
coins meublés : toiles, chevalets, établis, plantes, un îlot de travail de chaque côté ; mur du fond : bibliothèques,
toiles, lanternes) ; Cinéma (plafond relevé, enseigne entière dans un cadre doré, rampe de lumière au bord de la
scène, fauteuils rouges à accoudoirs, appliques, plus clair) ; Classe (en plein jour, bandes lumineuses au plafond,
vrais pupitres en trappes de bouleau sur des chaises en dalles, cadre en chêne noir, rebord à craie, objets sur les
pupitres sans jamais cacher le tableau). Nouveaux tests : `lettresACoinsCarresEtTropheeDeFin`,
`masqueEnCouleurEtNomsCourts`, `lesPremieresPlacesSontAuxRangs3Et4` ; banc D1 : « les trois mots aussi dans le chat du
dessinateur, cliquables » (et l'annonce du dessin attendue 4 s : elle peut arriver juste après le changement de phase).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1004 tests, 0 échec |
| `dessine-banc.js tout` | 258/258 (D1 à D5 ; une course réparée dans le banc) |
| Vrai client, avant/après | les trois salles (gradins, premier rang, tableau vers les gradins, dessinateur de dos), coins de l'Atelier, partie entière à 4 dans l'Atelier (choix au chat cliqué à la souris, « Trouvé ! », révélation, indices, tableau étroit, trophée et feux d'artifice), lignes droites (diagonale, verticale, horizontale) |

**Pas fait, et pourquoi** : les numéros de rangée du Cinéma (la police 3 × 5 ne tient pas sur des rangées de deux
blocs de profondeur, et la maquette n'écrit pas de texte de panneau) ; le rectangle et le cercle (facultatifs). Le
« premier clic perdu » vu par le directeur artistique venait de son script (le serveur n'avait pas encore vu
l'accroupissement, ou l'œil plus bas visait hors du tableau) : aucun délai dans le jeu. Les chaises de la Classe
restent des dalles (des escaliers feraient glisser les joueurs posés dessus).


### Contre-vérification sceptique du Dessine et devine (2.12.0)

Relecture complète du jeu (`PartieDessine`, `Devinette`, `Mots`, `Points`, `Planche`, `MenuDessine`, `Outils`,
`EcouteurDessine`, `PorteDessine`, réglages, routage du chat et du vocal par `SallesJeu`, cadre) et attaques sur un
vrai serveur. Réparé (chaque réparation a son contrôle, et **D6/D7 rejoués avec le jar d'avant échouent sur chacune**) :

| Trouvé | Réparation | Vérifié par |
|---|---|---|
| **Le dessinateur pouvait écrire le mot** avec des lettres « déguisées » qui ne sont pas des lettres pour Java : entourées (`ⓒⓗⓐⓣ`, `🅒`), gras mathématique (`𝐜𝐡𝐚𝐭`), lettres régionales (`🇨`), exposants, chiffres romains… | `Devinette.reaction` normalise (NFKD) et refuse lettres, chiffres, nombres et les blocs « alphanumériques entourés » et « symboles de lettres » (les emojis passent toujours) | `leDessinateurNePeutPasEcrireDeLettresDeguisees`, D6 (`ⓒⓗⓐⓣ`, `𝐜𝐡𝐚𝐭` refusés, personne ne les voit) |
| **Pendant le choix du mot**, le dessinateur écrivait librement (seuls les trois mots exacts étaient refusés) : « chaaat » ou « je prends le premier » puis ce mot-là ; au micro, tout le monde l'entendait lire ses mots | pendant tout son tour (choix compris), rien que des réactions (`PartieDessine.reactionPermise`) ; au micro, pendant le choix, il entend tout le monde sans être entendu (salon « …/morts ») | `pendantSonTourLeDessinateurNeDitQueDesReactions`, D6 (« C'est ton tour : pas de mots », personne ne lit « zqx », « :) » passe) |
| **Un spectateur** (`/qg regarder`) qui trouvait le mot (« Bien vu ! ») parlait ensuite à tout le monde (« chaaat », lettres déguisées…) et au micro aux devineurs | il rejoint ceux qui savent pour ce dessin : chat et vocal avec eux seulement | D6 (« psst … » lu par le dessinateur, par aucun devineur) |
| `/survie` (ou `/qg quitter`) **pendant l'écran des résultats** : la barre de boss « Victoire de … » suivait le joueur en survie jusqu'au nettoyage (le jeu ne reçoit plus de tick) | le pinceau (tâche de chaque tick) retire barre, heure et salon de chat à qui n'est plus dans l'arène pendant les résultats | D6 (`mjtest infos` en survie : `barres=0`) ; jar d'avant : `barres=1` |
| Forfait (il ne reste qu'un joueur) : « X gagne ! · 0 point · meilleur artiste du QG » | « X gagne ! / Les autres sont partis » ; l'annonce « Il ne reste qu'un joueur » aussi quand ça arrive pendant la révélation | D7 |
| « Le dessinateur est parti : on passe au suivant. » même quand c'était le dernier dessin | « Le dessinateur est parti. » s'il n'y a plus de dessin | relecture (D3 et D6 gardent la phrase complète) |

Nouveaux scénarios du banc : **D6** (4 joueurs, un spectateur, un témoin en survie) chat du dessinateur pendant le
choix et le dessin, lettres déguisées, spectateur qui trouve, `/msg` et `/me` de celui qui a trouvé (refusés), `/g`
de celui qui a trouvé (à ceux qui savent seulement), `leqg reload` en plein dessin (la partie continue, « !mot »
trouve sans rien montrer), `/survie` en plein dessin (survie identique, ni barre ni heure du jeu), le dessinateur part
au salon (`/qg quitter`, sans outil), partie jusqu'au classement, `/survie` pendant les résultats, le témoin ne voit
rien, le chat est dans le journal ; **D7** deux parties en même temps (Cinéma et Classe) : le mot de l'une ne compte
pas dans l'autre, « a trouvé » et le chat restent chez eux, peindre dans l'une ne touche pas le tableau de l'autre ;
forfait de l'une (l'autre continue), arrêt par l'admin.

Relu sans défaut : règle d'or (`dansLArene` avant chaque geste, `Presence`, `quitterLesParties` du cadre), le mot
dans le chat (une phrase qui le contient, collé, pluriel, `/g`, `!` : jamais montré), `/msg` et `/me` refusés dans un
salon, le chat de la survie ne reçoit rien (salon posé à chaque tick, chat d'un joueur dans un salon jamais routé
vers la proximité), outils (marqués, ni jetés, ni déplacés, ni gardés : barre vidée à chaque fin de tour et au
salon, coffre de survie au retour), clics de menu ou de chat arrivés trop tard (phase et dessinateur vérifiés),
tableau borné (pot, ligne, gomme), deux parties (salons de chat préfixés par la partie), réglages abîmés (bornes,
listes de mots trop courtes ou sans lettre, avertissements), stats (une vraie partie seulement, pas après un arrêt),
textes et accords.

**Pas réparé (à savoir)** : un mot très court de la liste (« lag », « main ») peut être « trouvé » par hasard dans
une phrase (« ça lag ») : c'est voulu (une phrase qui contient le mot le trouve, pour qu'il ne s'affiche jamais) ;
un joueur peut toujours dessiner des lettres au tableau (comme à Hypixel, c'est une règle entre amis).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1006 tests, 0 échec (2 nouveaux) |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 OK |
| `dessine-banc.js tout` (D1 108, D2 20, D3 30, D4 23, D5 77, D6 66, D7 56) | 380/380 |
| D6 + D7 avec le jar d'avant (commit `0746ed5`) | 112/122 : les 9 réparations détectées (+ 1 compteur de survie qui avance tout seul, marge élargie depuis) |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) | 137/137 |
| LG1 (`lg1-preparation.js`, serveur neuf `--prod`) | 55/55 (un premier passage 54/55 sur LG1-50b, radio lue avant la distribution des objets, sans lien avec le Dessine ; rejoué : 55/55) |
| Mise à jour 2.11.0 → 2.12.0 sur place (`maj-a-chaud.js`, jar 2.11.0 du pack publié `8764d4f`, `YML=minijeux.yml`) | 41/41 : « Nouvelle version de LEQG posée (2.12.0) », `minijeux.yml` mis à jour tout seul, `Tout est en ordre ✔` |

## La Capture du drapeau (2.13.0)

Jeu `drapeau` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.drapeau`) : logique pure (`Arbitre` : drapeaux à la base,
portés ou au sol, vols, reprises, retours, captures seulement si son drapeau est à sa place, retour tout seul,
objectif, fin du temps, mort subite, fiches des joueurs ; `Repartir` : équipes égales, rééquilibrage ; `Chantier` : où
l'on pose et ce que l'on casse ; `Symetrie` ; `ReglagesDrapeau` ; `Classe`), `PartieDrapeau` (départ, touches des
drapeaux, porteur, morts et réapparitions, classes, blocs, barres de boss par équipe, tableau, boussole, titres, sons,
particules, meilleurs joueurs, bilans, stats, revanche), `Objets`, `MenuClasse`, `EcouteurDrapeau` (soins du porteur,
feu, perles), trois cartes dessinées par le code (`DessinForts`, `DessinVille`, `DessinCanyon` ; communes : `Paysage`,
`Rep`, `PlanDrapeau`), choix et vote de la carte (`CarteDrapeau`), réglages `minijeux.yml` `jeux.drapeau`.

**Hors jeu** : `LogiqueDrapeauTest` (17 tests : vol puis capture ; pas de point sans son drapeau à la maison ; reprise
d'un drapeau tombé ; retour tout seul ; le porteur qui part rend le drapeau ; objectif ; fin du temps, meneur ou mort
subite ; morts et éliminations ; un seul drapeau à la fois ; équipes égales et amis ensemble ; rééquilibrage ;
symétrie ; bases ; où l'on pose ; cartes ; réglages ; classes), `CartesDrapeauTest` (8 tests : vrais blocs ; les deux
moitiés sont la même carte tournée d'un demi-tour ; couleurs de chaque côté ; les balises voient le ciel ; points de
réapparition libres et dans la zone de départ ; l'eau ne coule pas ; un mur invisible fait le tour ; **on va à pied
d'un drapeau à l'autre, et par chaque chemin**), `ImagesDrapeauTest` (plans vus du dessus, pour relire les cartes),
`MondesEtReglagesTest` (`jeux.drapeau` livré = valeurs du code ; abîmé : bornes, carte inconnue), `ConfigUpdatesTest`
(`minijeux.yml` 2.12.0 jamais modifié → remplacé ; empreinte 2.12.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/drapeau-banc.js <port> <rcon> <dossier> <jar> tout` (serveur déjà allumé,
`--prod`, avec `MiniJeuxTest.jar` dans `plugins/` ; `LEQG_TEST_CACHE` défini pour le redémarrage de D6). Les morts
sont provoquées par `damage <joueur> 100 minecraft:player_attack by <tueur>` (le jeu voit un vrai coup d'un joueur).

| Scénario | Ce qui est vérifié |
|---|---|
| D1 (4 bots, les Deux Forts, retour tout seul à 10 s) | deux équipes de deux annoncées, chacun dans sa base ; équipement du Guerrier, boussole, étoile ; bannières sur verre teinté et balise ; barre « premier à 3 » ; pas de coup entre coéquipiers ; vol (« X vole le drapeau Bleu ! », bannière sur la tête, brille, lenteur, socle vide, barre et titre « Ton drapeau est volé ! » chez les Bleus) ; capture « Rouge 1 – 0 Bleue », drapeau remis, casque rendu ; drapeau rouge volé : pas de capture, titre « Ton drapeau n'est pas à sa place » ; porteur tué (« a été tué par », « lâche le drapeau », spectateur) ; un défenseur le renvoie ; réapparition au bout de 8 s, dans sa base, équipé ; reprise par un coéquipier puis 2 – 0 ; barre « Ton drapeau est au sol ! Touche-le avant … s » ; retour tout seul au bout de 10 s ; menu des classes → Constructeur dans sa base (laine et hache tout de suite) ; poser et casser sa laine, la carte ne se casse pas (message), rien posé à côté d'un socle ; 3e capture : « L'équipe Rouge gagne ! », titre 3 – 0, meilleurs joueurs, bilan, barre de fin ; salon propre (ni effet, ni lueur, ni objet du jeu, ni barre) ; revanche ; arène supprimée ; stats `mj.drapeau.*` (parties, victoires, captures, retours, éliminations, morts) ; survie identique ; aucune tombe ; aucune erreur |
| D2 (duel d'une minute, la Ville) | une capture ne suffit pas ; à la fin du temps, l'équipe qui mène gagne ; victoire comptée |
| D3 (duel, le Canyon, mort subite d'une minute) | 0 – 0 : « Mort subite ! », barre « MORT SUBITE » ; la première capture gagne |
| D4 (duel, mort subite à 0) | « Égalité : aucune capture ! », titre « Égalité ! » |
| D5 (4 bots) | le porteur se déconnecte : « abandonne », « Le drapeau Bleu revient à sa base. », bannière remise ; à la reconnexion, survie identique, aucune bannière ; le dernier Rouge rentre en survie : un Bleu passe chez les Rouges (« … pour équilibrer. ») et réapparaît dans la base rouge ; il quitte : « … gagne : les autres sont partis ! » ; salon propre ; coffres rendus |
| D6 (2 bots) | `kill -9` après `save-all` pendant qu'un porteur tient le drapeau : arène supprimée au redémarrage, chacun en survie identique, aucune bannière |
| D7 (seul, le Canyon) | entraînement lancé par l'admin : « Entraînement : vole le drapeau Bleu … », vol et capture, pas de victoire ; `/qg quitter` ; aucune stat (après une écriture des compteurs) |
| D8 (16 bots) | les trois cartes à seize : deux équipes de huit, chacun dans sa base ; arrêt par l'admin : retour au salon, pas de revanche, arène supprimée |

**Résultats (2.13.0)** :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1034 tests, 0 échec |
| `drapeau-banc.js tout` | 386/388 (D1 106/108 : les compteurs du jeu, écrits à la fin du nettoyage, arrivent une écriture plus tard que `parties` ; le banc les attend maintenant), puis D1 seul **108/108** ; D2 29, D3 28, D4 27, D5 42, D6 17, D7 18, D8 119 |
| B1-B12 (cadre des mini-jeux, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.12.0 → 2.13.0 sur place (`maj-a-chaud.js`, jar 2.12.0 du pack publié `7eb8ea6`, `YML=minijeux.yml`) | 41/41 : « Nouvelle version de LEQG posée (2.13.0) », `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`, « 12 jeux (… dessine, drapeau, essai) », `Tout est en ordre ✔` |

Réparé grâce au banc : les bannières murales de la Ville étaient reposées avec un nom de bloc doublé
(« minecraft:minecraft:blue_wall_banner », avertissement « bloc illisible » dans la console).

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720, pack de ressources refusé, entraînement seul lancé
par l'admin, chat vidé par F3+D avant chaque capture) : pour chaque carte, le départ (titre « Équipe Rouge », barre
« Entraînement », tableau), le joueur devant son socle, le milieu vers les Bleus, quatre vues d'ensemble (du ciel, côté
rouge, côté bleu, de côté), le socle bleu de près (étiquette « Drapeau Bleu / à sa place », rayon de la balise), le
porteur à la première personne (« Ramène le drapeau à ton socle ! ») et de face (bannière sur la tête, contour
lumineux). Réparé après les captures : le tableau d'un entraînement écrivait « volé (à voler) ».

### Retouches du directeur artistique (Capture du drapeau 2.13.0)

Appliquées : socle en **estrade** où l'on monte à pied (anneau de dalles au niveau du sol, estrade d'une marche, pilier
de verre, bannière à hauteur des yeux, `RAYON_SOCLE` 2,4) sur les trois cartes ; rayon de la balise **blanc** quand le
drapeau n'est pas chez lui (verres changés) ; étiquette du socle décalée à côté du rayon (« volé par X ! ») et cachée
quand le drapeau tombé est à moins de 8 blocs ; drapeau tombé qui **brille** à la couleur de son équipe, colonne
d'étincelles, « Drapeau X tombé / retour à sa base dans N s » ; Guerrier en plastron de cuir teint (Protection II), casque
et jambières en fer garnis (ornement des sentinelles, redstone ou lapis) ; barre de boss du **porteur** (« Tu as le drapeau
X ! Ramène-le à ton socle », ou « … tiens bon » si son drapeau n'est pas chez lui) ; barre d'action vidée à la capture, à
la mort et à la fin ; titre du compte à rebours tenu jusqu'au chiffre suivant (même nombre que le tableau) ; points de
départ en éventail ; classe **gardée** d'une partie à l'autre ; menu des classes ouvert **pendant le compte à rebours** ;
icône du Constructeur en laine de l'équipe ; boussole nommée (« Boussole du drapeau », puis « Boussole : le drapeau X »
selon ce qu'elle montre). Cartes : lampadaires de la Ville posés seuls (plus de barrière reliée à un mur) ; métro de la
Ville refait (escalier à 8 blocs du socle, palier, couloir aux néons tous les 4 blocs et frise, salle de correspondance,
station blanche, rails en contrebas, rame, panneaux « M Métro / Station de l'Horloge », bancs) ; fanions de la place plus
hauts ; sorties des départs plus loin ; Canyon : départ bleu en béton, bord fermé tout autour, rivière élargie (5 blocs
sous les ponts) et chutes annoncées dans le menu ; Forts : falaises en strates (andésite, tuf, pierre, ardoise des
abîmes, mousse en haut) et chicane dans la cour. Le porteur brillait déjà (R12 : rien à faire).

**Hors jeu** : `CartesDrapeauTest` + `onMonteSurLEstradeDuDrapeauEnMarchant` (4 directions, marches de 0,5 au plus, sur
les trois cartes), `lesLampadairesNeSeRelientARien`, `leMetroDeLaVilleSeTraverse` (de la rue à la station, puis à la base
bleue, 6 panneaux).

**Banc** : nouveau **D9** (Pied1 seul, entraînement sur les trois cartes) : menu des classes ouvert pendant le compte à
rebours, choix de l'Éclaireur gardé aux cartes suivantes, boussole nommée, **à pied sans sauter** jusqu'au socle bleu
(vol, sur l'estrade, rayon blanc, barre du porteur), puis à pied jusqu'à son socle (capture, rayon rendu, barre du porteur
enlevée), salon propre, survie identique.

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1037 tests, 0 échec |
| `drapeau-banc.js tout` (machine chargée : vrai client en même temps) | 437/442 : `réglages` (valeur déjà posée par un passage interrompu), D5 1 compteur de survie du Warden avancé de 602 ticks (marge 600, joueur resté en survie), D9 × 3 (le banc lisait la boussole par une ligne tronquée) ; rejoués seuls : D1 110/110, D5 42/42, D9 52/52 |
| B1-B12 (`jeux.essai.visible: true`) | 137/137 |

**Au vrai client** (avant : captures du directeur artistique ; après : nouvelles captures) : compte à rebours avec le menu
des classes ouvert et « Départ dans 3 s » au tableau ; socle rouge à pied (anneau, estrade, pilier, bannière) et son
étiquette à côté du rayon ; montée à pied sur le socle bleu, vol, rayon blanc, barre du porteur ; porteur de face (cuir
rouge, jambières garnies) ; drapeau tombé (contour, étincelles, « retour à sa base dans 14 s ») ; infobulles de la
boussole et des jambières ; falaises des Forts, chicane ; place de la Ville, entrée du métro, couloir, salle, station
(rame, rails, panneau, bancs) ; bord du Canyon, rivière, départ bleu, socle rouge.


### Contre-vérification sceptique de la Capture du drapeau (2.13.0)

Relecture complète du jeu (`PartieDrapeau`, `EcouteurDrapeau`, `Chantier`, logique pure, réglages, cadre) et attaques
sur un vrai serveur. Réparé (chaque réparation a son contrôle, et **D10/D11 rejoués avec le jar d'avant échouent sur
chacune** : 66/81) :

| Trouvé | Réparation | Vérifié par |
|---|---|---|
| **Le porteur se cachait dans une zone de départ** : dans la sienne (on ne pouvait plus le frapper, il attendait que son drapeau revienne) comme dans celle d'en face (les défenseurs ne pouvaient rien contre lui) | les zones de départ protègent tout le monde **sauf le porteur** | D10 (vie 20 → 20 avant, frappé après, dans les deux zones ; un non-porteur reste protégé) |
| **L'Éclaireur porteur gardait sa vitesse** : sa lenteur de porteur et sa vitesse s'annulaient | la vitesse est retirée quand il prend le drapeau, rendue quand il le lâche ou le ramène | D10 (effets lus par `data get`) |
| **Les feux d'artifice blessaient** : la fusée d'une capture enlevait jusqu'à quatre cœurs autour du socle (et pouvait tuer le porteur suivant) | `EcouteurDrapeau.onFusee` : aucune fusée ne fait de dégâts dans une arène du drapeau | D10 (vie 24 → 16,5 avant, inchangée après) |
| « X abandonne. **2 contre 2.** » : le compte d'abandon comptait encore celui qui partait | `ligneVivants` et `compteVivants` ne comptent que les présents | D10 (« Sc4 abandonne. 2 contre 1. ») |
| `/survie` **pendant l'écran des résultats** : la barre de boss du jeu suivait le joueur en survie (le jeu ne reçoit plus de tick) | une tâche retire barre et heure à qui n'est plus dans l'arène hors partie | D10 (`mjtest infos` en survie : `barres=0` ; avant : `barres=1`) |
| **L'entraînement durait plus que le temps annoncé** (temps + mort subite) | seul, la partie s'arrête au bout de `duree-minutes`, « Entraînement terminé », sans mort subite | D11 (arrêté à 1 min, encore en jeu après 80 s avant) |
| « 1 minutes » (annonce de l'entraînement, règle « au bout de ») | `TextUtil.count` | D11 (« La partie dure 1 minute au plus ») |
| Forfait : titre « X gagne ! » avec le score, sans dire pourquoi | sous-titre « Les autres sont partis » | D11 |
| Partie **annulée** (un des deux part pendant le compte à rebours) : l'autre recevait le bilan « Pas de capture… » | pas de bilan pour une partie qui n'a pas commencé | D11 (« partie annulée », pas de bilan) |
| Un toit pouvait être posé au-dessus d'un socle (la zone SOCLE s'arrêtait 5 blocs plus haut) : il cachait le rayon et le drapeau | rien ne se pose au-dessus d'un socle, jusqu'à la hauteur de pose maximale | `rienAuDessusDUnSocleJusquAuCiel` (trois cartes, deux bases) |

Nouveaux scénarios du banc : **D10** (4 joueurs, Forts) Éclaireur porteur ralenti puis vitesse rendue, porteur frappé
dans sa zone et dans la zone adverse, non-porteur protégé, fusée invoquée sans dégâts, abandon et compte, `/survie`
pendant les résultats, salon propre et survie identique ; **D11** entraînement d'une minute arrêté au temps annoncé,
forfait et son titre, duel annulé pendant le compte à rebours (sans bilan) ; **D12** deux duels en même temps (Forts et
Ville) avec `leqg reload` en pleine partie : chacun reste chez lui, chacun gagné au temps.

Relu sans défaut : règle d'or (`dansLArene`, `Presence`, `quitterLesParties` du cadre), objets du jeu (ni jetés, ni
déplacés, ni dans l'artisanat, armure non retirable, rendus au coffre de survie au retour), drapeau qui retourne à sa
base (mort, déconnexion, vide, eau, `/survie`), deux parties (blocs et drapeaux par partie), réglages abîmés (bornes de
`MiniJeuxSettings`, avertissements), stats (une vraie partie seulement), textes et accords.

**Pas réparé (à savoir, hors du jeu)** : la santé maximale (attribut) d'un joueur qui en a plus en survie (24) le suit
dans les mini-jeux (cadre commun) ; il retrouve sa survie à l'identique au retour.

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1038 tests, 0 échec (1 nouveau) |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 OK |
| `drapeau-banc.js tout` (D1-D12, réglages) | 584/584 |
| D10 + D11 avec le jar d'avant (commit `cd04342`) | 66/81 : les réparations détectées (les deux relevés de survie de D11 dérivaient parce que le banc d'avant laissait attendre Ff1 et Ff2 en survie, corrigé depuis) |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) | 137/137 |
| LG1 (`lg1-preparation.js`, serveur neuf `--prod`) | 55/55 |
| Mise à jour 2.12.0 → 2.13.0 sur place (`maj-a-chaud.js`, jar 2.12.0 du pack publié, SHA-256 `6033d139…`, `YML=minijeux.yml`) | 41/41 : « Nouvelle version de LEQG posée (2.13.0) », `minijeux.yml` mis à jour tout seul, `Tout est en ordre ✔` |

## TNT Run : plus de murs invisibles au bord des étages (2.13.1)

**Signalé par le propriétaire** (06/12/2026) : « dans le TNT Run, il y a masse murs invisibles que l'on peut se
prendre ». **Cause** : `Plateaux.mur` posait des barrières sur **chaque colonne voisine** (8 directions) de l'union des
étages, de `bas − 7` à `haut + 11`. Le mur était donc **collé au bord** de chaque étage : on butait dessus en courant
le long d'un bord, en sautant vers l'extérieur ou en tombant d'un étage du haut, surtout aux bords bosselés (étoiles
des Nuages, bord en dents de la Mine).

**Réparation** (`Plateaux`, commit `a6fb0a6`) : le mur est posé **à 5 blocs au moins** de tout étage
(`ECART_MUR = 5`, distance de centre à centre). `enceinte` = tout ce qui est à moins de 5 blocs d'un étage (et ce qui
y est enfermé) ; `mur` = le tour de l'enceinte ; rien d'autre que les étages, leur TNT et les lumières dans l'enceinte.
Le mur reste aussi haut (on ne peut pas sauter par-dessus avec les doubles sauts) et fermé (les îles du décor restent
hors d'atteinte). L'échafaudage de la Mine (`rayonEchafaudage = r + 15`) et les tours du QG (`r + 14`) ont reculé pour
ne pas être coupés par l'enceinte. Aucun réglage ne change (`minijeux.yml` identique, empreintes inchangées).

**Mesures** (graine 7, 4 étages ; colonnes de mur pour 2 / 6 / 10 / 15 joueurs) :

| Carte | Avant (2.13.0) | Après (2.13.1) |
|---|---|---|
| QG | 100 / 124 / 148 / 172 colonnes, **toutes à ≤ 1 bloc** d'un étage ; étage du bas collé au mur sur tout son tour | 132 / 156 / 180 / 204 colonnes, **la plus proche à 5,0 blocs**, aucune colonne d'étage collée |
| Mine | 106 / 131 / 156 / 178, toutes à ≤ 1 bloc ; étage du bas collé sur 57 à 104 colonnes | 134 / 160 / 186 / 206, la plus proche à 5,0 blocs |
| Nuages | 90 / 114 / 140 / 164, toutes à ≤ 1 bloc ; 25 à 45 colonnes collées à chaque étage | 124 / 148 / 172 / 196, la plus proche à 5,0 blocs |

Aucune poche (zone fermée hors du jeu) ni avant ni après.

**Tests JUnit** (`MursInvisiblesTest`, trois cartes × 2, 6, 10, 15 joueurs × 2 à 4 étages) : aucune barrière à moins
de 5 blocs (euclidien) ni à moins de 4 (Tchebychev) d'un étage ; aucune barrière dans l'enceinte ; enceinte d'un seul
tenant avec tous les étages ; mur fermé et plus haut que le sommet d'un double saut ; décor (sans étages,
`CarteTntRun.decorSeul`) jamais dans l'enceinte ; **17 916 sauts et chutes simulés** depuis le bord (boîte du joueur,
gravité et frottement de Minecraft, trois élans) : tous finissent éliminés ou sur un étage, et une barrière n'est
touchée qu'en pleine chute, à plus de 2,5 blocs des étages. `TntRunTest.lEnceinteNeContientQueLesEtages` remplace les
deux anciens tests du mur collé.

**Nouveau scénario du banc : T13** (`tntrun-banc.js T13`, `T13_CARTES="qg mine nuages"`, `T13_DEBUG=1` pour le
détail) : un bot seul (entraînement, manche de 10 min, chute à 2 s) lit chaque étage, vérifie qu'aucune barrière
n'est à moins de 4 blocs, **court tout le tour du bord** en sprint (0,35 bloc vers l'extérieur) en comptant les heurts,
puis **saute vers l'extérieur** depuis au moins 8 points du bord : il doit tomber, et ne heurter une barrière (s'il en
heurte une) qu'à plus de 2,5 blocs du bord. Enfin il saute de l'étage du bas (« Entraînement terminé ») et sa survie
est comparée.

**Captures au vrai client** (26.3, créatif sans gravité, barrière en main pour voir les barrières), dans
`/tmp/claude-0/-home-user/25227c42-db1f-55fd-8b6c-55ee2d524dee/scratchpad/murs/captures/` : `avant-<carte>-*.png`
(2.13.0 : barrières collées au bord, grosses à l'écran au pied du joueur) et `apres-<carte>-*.png` (2.13.1 : la
première rangée de barrières à quelques blocs dans le vide ; `apres-qg-7-dessus-barrieres.png` : vue de dessus, un
anneau de vide autour de l'étage avant le mur). Vues normales : les trois cartes intactes (tours, échafaudage,
arc-en-ciel).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1044 tests, 0 échec (`MursInvisiblesTest` nouveau) |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 OK |
| `tntrun-banc.js tout` (T1-T13), serveur neuf `--prod` | 360/362 : T13 au vert sur les trois cartes ; les 2 échecs (T7 et T12 « jamais plusieurs gagnants » quand les joueurs immobiles ne tombent pas tous au même tick) existent aussi avec le jar 2.13.0 (T7 1 fois sur 4, T12 2 fois sur 3) : ils ne viennent pas de cette réparation. Rejoués avec la 2.13.1 : T7 2 fois sur 3, T12 1 fois sur 2 au vert |
| T13 dans cette passe complète, jar 2.13.1 | 58/58 (QG, Mine, Nuages : bord couru sans heurt, chaque saut tombe librement) |
| T13 avec le jar 2.13.0 | 25/58 : le bot bute sur le mur dès qu'il longe un bord (82 à 839 ticks de heurt par étage), sauts arrêtés net (0 à 8 sur 10 retombent sur l'étage) |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.13.0 → 2.13.1 sur place (`maj-a-chaud.js`, jar 2.13.0 du pack publié au commit `45fd5ba`, SHA-256 `939ed028…`, sans `YML` : aucun réglage ne change) | 40/40 : « Nouvelle version de LEQG posée (2.13.1) », `LEQG 2.13.1 prêt`, aucun fichier de réglages remplacé, `Tout est en ordre ✔` |

**Pas fait** : rien de publié (pas de `build-pack.sh`, pas de zip). T7/T12 (joueurs immobiles qui ne tombent pas
tous au même tick) restent instables comme avant : à regarder à part (le jeu ou le banc), sans rapport avec les murs.

### Contre-vérification sceptique des murs du TNT Run (2.13.1)

Relu : le diff depuis `45fd5ba` (`Plateaux.dehors/enceinte/mur`, décor reculé, tests). Autres sources possibles de
murs invisibles cherchées dans le TNT Run : aucune (pas d'autre `barrier` dans le jeu ni ses cartes, pas d'entité qui
bloque, lumières `light` sans collision, pas de limite horizontale pour les joueurs ; la limite de la Mine ne vise que
les spectateurs, en mode spectateur). Le salon commun des mini-jeux a sa propre barrière au bord de sa plateforme
(voulu, hors du TNT Run). Décor dans l'enceinte : 0 sur 1 728 cartes (3 cartes × 1 à 16 joueurs × 2 à 4 étages × 12
graines, de `bas − 3` à `haut + 3` ; essai jetable, trop lent pour rester dans JUnit).

**Nouveau scénario T14** (`tntrun-banc.js T14`, `T14_TAILLES="2 15"`, `T14_CARTES="qg mine nuages"`) : vraie partie à 2
et à 15 joueurs (les autres mis en spectateur, toujours « en vie » pour le jeu ; manche de 10 min, chute à 2 s, sol
solide 10 s, 5 doubles sauts) ; relevé du monde par le bot (barrière la plus proche à 5,00 blocs, rien d'autre que les
étages et leur TNT à moins de 5 blocs, mur fermé à chaque hauteur), course le long du bord de chaque étage, et vols vers
l'extérieur avec doubles sauts à la plume (un, deux enchaînés en l'air, deux sur place puis vers l'extérieur ; depuis
le haut, le milieu et le bas). Résultat : aucun heurt en courant ; chaque vol tombe librement sous l'étage du bas ;
pieds au plus 5,95 blocs au-dessus de l'étage du haut (le mur monte à 11) ; le mur n'est touché qu'en plein vol, après
un double saut vers l'extérieur, à 3,2 à 4,1 blocs du bord (jamais en courant ni en se laissant tomber).

**Vrai client 26.3** (adventure puis créatif sans gravité ; captures dans
`/tmp/claude-0/-home-user/25227c42-db1f-55fd-8b6c-55ee2d524dee/scratchpad/murs/sc-captures/`, planches
`<carte>-planche-a.png` et `-b.png`) : vues normales des trois cartes (QG, Mine, Nuages) intactes et belles ; barrières
visibles seulement loin dans le vide (anneau vide autour des étages vu de dessus) ; saut réel en sprint vers l'extérieur
depuis l'étage du haut : chute libre jusqu'à l'élimination (« Entraînement terminé ») ; vue de spectateur correcte.

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1043 tests, 0 échec |
| Tests Python · `check-config.py` | 130 OK (3 sautés) · 69 OK |
| `tntrun-banc.js tout` (T1-T14), serveur neuf `--prod` | 494/495 : T1 68, T2 13, T3 17, T4 15, T5 37, T6 13, T7 11/12, T8 14, T9 31, T10 20, T11 13, T12 51, T13 58, **T14 133** ; l'échec est T7 « jamais plusieurs gagnants ensemble » (deux immobiles tombés au même tick gagnent ensemble, comme le prévoit `IssueManche`), déjà instable en 2.13.0 |
| B1-B12 (`minijeux-banc.js tout`) | 137/137 |
| Mise à jour 2.13.0 → 2.13.1 sur place (`maj-a-chaud.js`, jar 2.13.0 SHA-256 `939ed028…`) | 40/40 : « Nouvelle version de LEQG posée (2.13.1) », `Tout est en ordre ✔` |

## La mise à jour automatique (2.13.2)

**Ce qui est testé.** Le plugin lit toutes les 3 h `dist/maj/derniere.json` (version, sha256, taille, url relative,
publie, notes, auto), télécharge le jar (HTTPS, délais, taille bornée, redirections seulement vers le même site ou
GitHub), le vérifie (taille, SHA-256, `plugin.yml` name LEQG + version exacte + classe principale), garde le jar en
place dans `plugins/LEQG/maj/precedente/` et pose le nouveau d'un coup dans `plugins/update/LEQG.jar` ; redémarrage
quand le serveur est vide (5 s de délai sur le banc, 60 s en vrai), jamais pendant une maintenance, un compte à
rebours, une partie de mini-jeu ou de Loup-Garou ; retour en arrière tout seul si la nouvelle version plante au
démarrage ou perd un module.

**Bancs et options du serveur de test.** `start-test-server.sh` coupe la mise à jour automatique
(`-Dleqg.maj.auto=false`) : aucun banc ne télécharge ni ne redémarre tout seul. `LEQG_MAJ_AUTO=1` garde le vrai
comportement (config.yml, adresse GitHub), `LEQG_JAVA_OPTS` ajoute des options Java, `--garder-jar` garde
`plugins/LEQG.jar` (relance après une mise à jour, comme Minestrator). Propriétés de banc : `-Dleqg.maj.url=…`
(http:// seulement vers 127.0.0.1/localhost), `-Dleqg.maj.delai-secondes=5`, `-Dleqg.maj.test-panne=<version>:demarrage|module`
(cette version plante à la fin du démarrage, ou démarre sans le module survie).

**`maj-auto-banc.js`** : un petit serveur HTTP local joue GitHub (manifeste + jars 2.13.3, 2.13.4, 2.13.5 fabriqués
par `jar-autre-version.py`), le banc relance le serveur quand LEQG l'arrête (comme Minestrator).

```bash
PACK=<leqg-server-pack.zip> LEQG_TEST_CACHE=<cache> PORT=29901 RCON=29902 LEQG_VOICE_PORT=29903 HTTP=29950 \
  node tools/dev/bot/maj-auto-banc.js <dossier> plugin/target/LEQG-2.13.2.jar tout
```

| Scénario | Ce qui est vérifié |
|---|---|
| A | Rien de publié (404) : vérification toute seule 5 s après le démarrage, User-Agent `LEQG-maj/2.13.2`, diag « aucune version publiée pour l'instant », `Tout est en ordre ✔`, aucun avertissement. |
| B | Même version publiée : « LEQG 2.13.2 est la dernière version », aucun jar demandé. |
| C | Manifeste abîmé, page HTML, site éteint : ERREUR / RESEAU, diag « dernière vérification impossible » sans alerte, rien de posé, aucune exception. |
| D | SHA-256 faux : « ⚠ … refusé : empreinte SHA-256 différente », rien de posé, pas de fichier temporaire. |
| E | `auto: false` : l'admin en jeu est prévenu une fois (avec la phrase des notes), rappel à sa connexion, console sans répétition, diag en information, rien de posé ni redémarré. |
| F | Bonne version, un admin et un joueur au salon des mini-jeux : posée octet pour octet, ancienne gardée dans `precedente/`, admin prévenu, pas de redémarrage tant qu'il y a du monde ; tout le monde part → compte de 10 s ; un joueur revient → annulé ; il repart → redémarrage, relance, 2.13.3 en marche, « ✔ Mise à jour automatique réussie », `Tout est en ordre ✔`, ligne du pack « LEQG mis à jour depuis : la 2.13.3 tourne (le pack donnait la 2.13.2) » sans alerte, joueur des mini-jeux revenu en survie avec ses affaires, pas de boucle. |
| G | 2.13.4 sans le module survie : « démarre mal … l'ancienne version (2.13.3) est remise en place », redémarrage tout seul, 2.13.3 de nouveau, diag ⚠ « retour en arrière (2.13.4 → 2.13.3) », 2.13.4 plus jamais réinstallée, pas de boucle. |
| H | 2.13.5 qui plante au démarrage : LEQG arrêté, le serveur redémarre tout seul une minute après (vide), 2.13.3 de nouveau, 2.13.5 ignorée ; `leqg maj installer` puis `leqg maj annuler`. |
| I | `maj.auto: false` dans config.yml : aucune requête, diag « coupée (config.yml, maj.auto: false) » sans alerte ; `leqg maj verifier` regarde seulement (« DISPONIBLE », rien de téléchargé, diag « la 2.13.3 est sortie ») ; `leqg maj installer` télécharge ; pas de redémarrage tout seul. |
| J | (sceptique) Paper ne met pas en place le jar posé (plugin renommé `LEQGX`, attente notée avant le démarrage) : « n'a pas été mise en place au redémarrage », fichier retiré, version notée échouée, aucun redémarrage en 25 s. Avec le jar d'avant la contre-vérification : 3/7, le serveur repartait dans un redémarrage (boucle). |
| K | (sceptique) un autre LEQG sous un autre nom dans `plugins/update/` : BLOQUEE, rien de posé, le fichier de l'admin intact. |
| L | (sceptique) l'admin remet l'ancien jar à la main : « revenu à la main de la 2.13.3 », 2.13.3 ignorée, 2.13.4 installée. |

Vérifié le 07/12/2026 (branche `leqg49/maj-auto`, Paper 26.3, pack construit dans le scratchpad, non commité) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`, dont `MajPurTest` et `VerificationTest` avec un serveur HTTP local) | 1069 tests, 0 échec |
| Tests Python (dont `test_maj.py`) · `check-config.py` | 137 OK (4 sautés) · 70 OK |
| `build-pack.sh` (vers le scratchpad) | pack + `maj/` (`LEQG-2.13.2-<sha12>.jar`, `derniere.json`), `--verifier` OK |
| `maj-auto-banc.js tout` (A-I, avec `PACK`) | 92/92 |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.13.1 → 2.13.2 sur place selon le guide (`maj-a-chaud.js`, `YML=config.yml`, `LEQG_MAJ_AUTO=1`, jar 2.13.1 du pack de `b9d220d`) | 41/41 : config.yml remplacé tout seul, `Tout est en ordre ✔` |
| Vrai GitHub (`LEQG_MAJ_AUTO=1`, adresse par défaut, `dist/maj/` pas encore publié) | 404 → ABSENT, diag « aucune version publiée pour l'instant », `Tout est en ordre ✔` |

#### Contre-vérification sceptique de la mise à jour automatique (07/12/2026, soir)

Relecture de tout le diff depuis `b9d220d` et attaques. Réparé (chaque fois avec un test) :

- **Téléchargement bloqué pour toujours** : le délai de `HttpRequest` ne couvre que l'arrivée des en-têtes ; un site
  qui se tait en plein envoi bloquait la lecture, et plus aucune vérification n'avait lieu jusqu'au redémarrage (et
  `HttpClient.close()` aurait attendu). Délai total surveillé, `shutdownNow()` (`SceptiqueMajTest`, site muet).
- **Boucle de redémarrages** : si Paper ne met pas en place le jar posé (le fichier reste dans `plugins/update/`), le
  plugin croyait à un simple rechargement et redémarrait le serveur vide toutes les ~70 s. Maintenant : machine Java
  démarrée après la pose → abandon, fichier retiré, version notée échouée (JUnit + banc J).
- **Autre LEQG dans `plugins/update/` sous un autre nom** : Paper prend le premier LEQG trouvé, quel que soit son nom
  → BLOQUEE (JUnit + banc K).
- **Disque plein** : un morceau de jar restait dans `plugins/LEQG/maj/` ; retiré, message clair (JUnit).
- **Retour en arrière à la main** : la version retirée se réinstallait toute seule 30 s après le démarrage (le guide
  demandait un `leqg maj annuler` au bon moment). LEQG retient la version du démarrage d'avant (`tourne.version`) :
  une version plus ancienne = retour à la main, la version retirée n'est plus installée toute seule (JUnit + banc L).
- **Coupée** (`maj.auto: false`) : `leqg maj verifier` téléchargeait, et le prochain redémarrage installait une
  version que l'admin voulait peut-être éviter. Il regarde seulement (`DISPONIBLE`) ; `leqg maj installer` installe.
- **Retour après un plantage avec `redemarrage.fin: arret`** : le serveur s'arrêtait et ne repartait pas ; il reste
  allumé, l'ancienne version sera en place au prochain démarrage (JUnit).
- Horloge qui recule (vérification repoussée de jours) ; refus (`leqg maj annuler`) pendant un téléchargement ;
  textes (« elle s'installera toute seule », « l'ancienne version sera remise… », pas de « .. » après les notes).

Vérifié ensuite (jar final SHA-256 `f8ce3cfe…`, pack construit dans le scratchpad, non commité) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`, dont `SceptiqueMajTest`) | 1079 tests, 0 échec |
| Tests Python · `check-config.py` | 137 OK (4 sautés) · 70 OK |
| `build-pack.sh --output` (scratchpad) + `build-maj.py --verifier` | manifeste et jar de `maj/` = `plugins/LEQG.jar` du pack |
| `maj-auto-banc.js tout` (A-L, avec `PACK`) | 110/110 (J avec le jar d'avant : 3/7, boucle) |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) | 137/137 |
| Mise à jour 2.13.1 → 2.13.2 sur place selon le guide (`maj-a-chaud.js`, `YML=config.yml`, `LEQG_MAJ_AUTO=1`, jar 2.13.1 du pack de `b9d220d`, SHA-256 `89b1c8a8…`) | 41/41 |
| Vrai GitHub (adresse par défaut, `dist/maj/` pas encore publié) | ABSENT, « aucune version publiée pour l'instant », `Tout est en ordre ✔` |

**Pas testé** : le vrai Minestrator (relance après un arrêt du plugin, vue sur ce banc comme une relance par le
banc) ; un jar que Paper ne peut pas charger du tout (`plugin.yml` cassé : LEQG ne démarre pas, rien ne revient en
arrière tout seul, retour à la main par `precedente/`) ; le choix `redemarrer: nuit` en vrai (logique testée en JUnit).
## Les notes de mise à jour (patch notes, 2.13.3)

Contrat plugin ↔ bot : `docs/dev/DISCORD.md` § 15. Code : `fr.leqg.core.patchnotes` ; notes :
`plugin/src/main/resources/patchnotes.yml`.

**JUnit** (`PatchNotesTest`) : la version de `pom.xml` a son entrée et elle dit quelque chose ; le fichier est propre
(du plus récent au plus ancien, pas de doublon, dates `AAAA-MM-JJ`, titres courts, pas de « (s) » ni de mention) ;
lecture tolérante (date sans guillemets, ligne seule, entrée sans version ignorée) ; Discord : premier démarrage =
seulement la version en place, versions manquées de la plus ancienne à la plus récente, au plus 3, jamais une version
pas encore en place ; joueurs : rien vu → version en place, déjà vue, retour en arrière, 3 au plus (la plus récente
d'abord) ; mémoire relue du disque, jamais en arrière ; fichier abîmé mis de côté (comme une première fois).

**Banc** `tools/dev/bot/patchnotes-banc.js` (le jar du pom = version A, puis le même jar en version B = 2.13.3 par
`jar-autre-version.py`) :
```bash
LEQG_TEST_CACHE=<cache> PORT=29801 RCON=29802 API=29803 LEQG_VOICE_PORT=29804 \
  node tools/dev/bot/patchnotes-banc.js <dossier> plugin/target/LEQG-2.13.1.jar [2.13.3]
```
- PN1 : premier démarrage, module Discord éteint : « À annoncer : 2.13.1 », `annonces.yml` créé vide ; trois bots
  tout nouveaux → « vu 2.13.1 », pas d'écran.
- PN2 : `discord.yml` allumé puis `leqg reload` → un seul événement `patchnote` 2.13.1 (≤ 30 s), toujours un seul
  après un 2e reload et 35 s ; « À annoncer : rien ».
- PN3 : mise à jour 2.13.1 → 2.13.3 : un seul `patchnote` 2.13.3 avec tous ses champs, après `demarrage` et
  `mise-a-jour` ; 2.13.1 pas renvoyée ; rien de renvoyé au redémarrage suivant.
- PN4 : un ancien joueur qui n'a pas répondu à la question du pack reste « en attente » (pas d'écran par-dessus la
  question) ; « écran ouvert » ≤ 10 s après sa réponse ; un tout nouveau joueur jamais ; `/nouveautes ok` → « vu
  2.13.3 », plus d'écran à la reconnexion ; `/nouveautes` le rouvre ; un joueur qui refuse le pack a l'écran aussi ;
  parti écran ouvert → pas noté vu. (Refus du pack écrit à la main : `denyResourcePack` de mineflayer oublie
  l'identifiant du pack en 1.20.4.)
- PN5 : un ancien joueur parti aux mini-jeux avant sa réponse au pack : « en attente » au salon, l'écran s'ouvre à son
  retour en survie. PN6 : aucune exception.
- Les bots (1.20.4 par ViaVersion) ne voient pas les dialogues : l'état se lit par `nouveautes etat` (RCON).

Résultats (07/12/2026, branche `leqg50/patchnotes`, jar 2.13.1, Paper 26.3) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 1051/1051 (dont `PatchNotesTest` 8) |
| Python `scripts/tests` · `check-config.py` | 130 OK · 69 contrôles OK |
| `patchnotes-banc.js` PN1-PN6 | 26/26 |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |

**Vrai client** (portablemc + Xvfb, `lang:fr_fr`, joueur LEQGTest dont `vus.yml` disait 2.13.0, jar en 2.13.3) :
écran « Les nouveautés du QG » avec « Tu as manqué 2 mises à jour : voici ce qui a changé. », les blocs « Mise à jour
2.13.3 · 07/12/2026 » (titre, ✦ Nouveautés, ⚒ Corrections) puis 2.13.1, bouton **OK** en bas ; Minecraft ajoute de
lui-même un petit ⚠ à côté du titre (écran venu d'un serveur). Clic sur OK → « vu 2.13.3 ». `/nouveautes` → « Nouveautés
de la 2.13.3 » (une version), fermé par Échap → aussi noté vu (Échap déclenche le bouton du dialogue « notice »).

**Pas testé ici** : l'écran retenu pendant une partie de Loup-Garou en temps réel (le code demande
`LoupGarouModule.enJeu`, comme les autres garde-fous) ; le repli dans le chat (il ne sert que si Paper refuse
d'ouvrir l'écran) ; le message du bot dans #serveur-minecraft (côté bot).

### Contre-vérification sceptique des patch notes (plugin `leqg50/patchnotes` + bot `minecraft-l6`)

Le contrat plugin ↔ bot (DISCORD.md § 15) passé de bout en bout : **vrais événements écrits par le plugin** (serveur
de test Paper 26.3, module Discord allumé) → **vrai client de l'API du bot** (`api.js`) → **vraie surveillance du bot**
(`surveillance.js`, `textes.js`) → fausse sortie Discord. Banc côté bot : `scripts/banc-patchnotes.js` (dépôt du bot),
avec des copies du jar en 2.13.3 (notes normales), 2.13.4 (40 + 40 lignes de 430 caractères, Markdown et `@everyone`
dedans, titre de 200 caractères), 2.13.5 (`patchnotes.yml` abîmé) et 2.13.6 (vide) :

- PN-B0 premier démarrage : un `patchnote` avec exactement `donnees.{version, date, titre, nouveautes, corrections,
  autres}`, après `demarrage` ; PN-B1 mise à jour 2.13.1 → 2.13.3 : « ⬆️ » puis « 📢 Mise à jour 2.13.3 — Mises à
  jour automatiques et patch notes », une fois, sections vides omises, date « 7 décembre 2026 » ; PN-B2 redémarrage,
  deux `leqg reload`, bot redémarré : aucun doublon ; PN-B3 `annonces.yml` effacé puis vidé : le plugin renvoie
  (2.13.1 puis 2.13.3, la plus ancienne d'abord), le bot ne poste que celle qu'il n'avait pas ; PN-B4 module Discord
  éteint à la mise à jour puis allumé par `leqg reload` : la note arrive ; PN-B5 notes très longues : plusieurs
  messages « (suite) », chacun ≤ 6 000 caractères, champs ≤ 1 024, ≤ 25 champs, les 80 lignes entières et dans
  l'ordre ; PN-B6 `patchnotes.yml` abîmé ou vide : serveur en marche, avertissement, `nouveautes etat` « ABSENTES »,
  rien de posté ; PN-B7 journal sans `patchnote` (plugin plus ancien) : le bot tourne normalement.

Réparé :
- Plugin : `nouveautes etat <pseudo>` appelait `Bukkit.getOfflinePlayer(nom)`, qui interroge Mojang pour un pseudo
  inconnu et fige le serveur → joueur connecté ou en cache seulement (« joueur inconnu ») ; deux entrées pour la même
  version dans `patchnotes.yml` donnaient deux annonces → seule la première compte (avertissement) ; limite « 20
  lignes par section » ajoutée au test (contrat) ; l'entrée 2.13.3 redisait la correction du TNT Run, déjà publiée
  en 2.13.1 (deux fois dans l'écran d'un joueur qui a manqué les deux) → retirée de la 2.13.3.
- Bot : une note refusée par Discord était abandonnée après 5 passages (≈ 50 s : une panne d'une minute, ou le
  salon en cours de recréation, la perdait pour toujours) → réessayée de plus en plus rarement, abandonnée après
  24 h ; une lecture ratée du message d'état (Discord qui répond 5xx, ≠ « message inconnu ») postait un 2e message
  d'état qui restait dans le salon → on attend (5 ratés de suite au plus) ; au-delà de 60 lignes par section, la
  fin était tue → « … et N de plus : tape /nouveautes en jeu ».

Résultats (07/12/2026) :

| Banc | Résultat |
|---|---|
| JUnit (tout le plugin) | 1051/1051 |
| Python `scripts/tests` · `check-config.py` | 130 OK · 69 contrôles OK |
| `patchnotes-banc.js` PN1-PN6 (plugin) | 26/26 |
| `banc-patchnotes.js` PN-B0-PN-B7 (bot ↔ vrai plugin) | 26/26 (27/27 avec le code d'avant les réparations : le contrat était déjà respecté) |
| `npm test` (bot) | 161/161 |
| `minijeux-banc.js tout` (B1-B12, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |

Vrai client : la capture de l'écran (2 versions manquées, bouton OK) a été regardée ; non refaite (le code de
l'écran n'a pas changé). Le ⚠ à côté du titre est ajouté par Minecraft lui-même.

## Vérification de la 2.13.2 fusionnée (mise à jour automatique + notes de mise à jour)

Branche locale `leqg51/integration` (fusion de `leqg49/maj-auto` et `leqg50/patchnotes` : `LeqgPlugin` fusionné à la
main, mise à jour automatique puis notes de mise à jour après la boucle des modules ; entrée `patchnotes.yml` 2.13.3
renommée 2.13.2), jar SHA-256 `c9ec2e1e…`, Paper 26.3, pack construit dans le scratchpad (non commité).

Réparé (les bancs, pas le plugin) :
- `jar-autre-version.py` : la « version suivante » de banc (2.13.3, 2.13.4…) n'avait plus d'entrée dans
  `patchnotes.yml` (l'entrée 2.13.3 est devenue la 2.13.2) → la plus récente est recopiée sous ce numéro, comme une
  vraie nouvelle version (`test_jar_autre_version.py`).
- `patchnotes-banc.js` PN1-2 attendait un `annonces.yml` vide au premier démarrage : vrai seulement quand la version
  du pom est la plus ancienne du catalogue. Avec la 2.13.2, la 2.13.1 (publiée avant les notes) est notée « faite »
  sans être envoyée, comme prévu (`PatchNotesTest`) ; le banc vérifie maintenant que seules des versions plus anciennes
  y sont et que la version en place reste à annoncer.
- `CLAUDE.md` § 5 : les deux listes « Publier une nouvelle version » s'étaient mises bout à bout ; une seule (0 à 5).

| Banc | Résultat |
|---|---|
| JUnit (`build-pack.sh`, tout le plugin) | 1087 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 140 OK (4 sautés) · 70 OK |
| `build-pack.sh --output` (scratchpad) | pack + `maj/LEQG-2.13.2-c9ec2e1ed54d.jar`, `derniere.json` (auto: true) |
| `patchnotes-banc.js` PN1-PN6 (jar fusionné = A, 2.13.3 = B) | 26/26 (1er passage 25/26 : PN1-2, attente du banc, voir plus haut) |
| `maj-auto-banc.js tout` (A-L, avec `PACK`) | 110/110 |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |
| Mise à jour 2.13.1 → 2.13.2 sur place selon le guide (`maj-a-chaud.js`, `YML=config.yml`, `LEQG_MAJ_AUTO=1`, jar 2.13.1 du pack de `b9d220d`, SHA-256 `89b1c8a8…`) | 41/41, `Tout est en ordre ✔` |
| Après cette mise à jour (même serveur) : `nouveautes etat` « À annoncer : 2.13.2 » (module Discord éteint) ; allumé → un seul `patchnote`, la 2.13.2 (pas la 2.13.1) ; `leqg reload` + redémarrage → toujours un ; `Tout est en ordre ✔` ; MajSurvie (venu en 2.13.1) → « écran ouvert » ; joueur tout neuf → « vu 2.13.2 », pas d'écran ; aucune exception | 9/9 (LgAlex, encore dans la partie de Loup-Garou lancée par le banc en 2.13.1 : « en attente », écran retenu comme prévu) |
| Bot (`minecraft-l6`) : `npm test` | 161/161 |
| Bot : `scripts/banc-patchnotes.js` PN-B0-PN-B7 (jars : le fusionné en 2.13.2, 2.13.3 par `jar-autre-version.py`, 2.13.4 long / 2.13.5 abîmé / 2.13.6 vide) | 26/26 (un 1er lancement n'a pas démarré : dossier du serveur créé après le lancement, erreur de manipulation) |

**Verdict : prêt à publier** (étapes : `CLAUDE.md` § 5). Pas refait : le vrai client (le code de l'écran n'a pas changé
depuis la capture de `leqg50/patchnotes`).

## La Défense du QG (2.14.0)

Jeu `defense` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.defense`) : logique pure (`Vagues` : taille des vagues
selon le numéro, les joueurs et la difficulté, mélange des monstres, boss ; `Siege` : la partie de vague en vague,
le cœur, victoire, défaite, mode record ; `Barricade` ; `Secours` : à terre, relevé, hors jeu ; `Bourse` : les pièces ;
`Boutique` ; `Monstre` ; `ReglagesDefense`), `PartieDefense` (départ, préparation, vagues, monstres conduits vers les
barricades puis le cœur, planches arrachées et reclouées, portes payées, boutique, à terre et relevés, barres de boss,
tableau, titres, sons, feux d'artifice, meilleurs joueurs, bilans, stats, revanche), `MenuBoutique`, `ObjetsDefense`,
`EcouteurDefense`, trois cartes dessinées par le code (`DessinQG`, `DessinVillage`, `DessinBase` ; communes :
`Atelier`, `PlanDefense`), choix et vote de la carte (`CarteDefense`), réglages `minijeux.yml` `jeux.defense`.

**Hors jeu** : `LogiqueDefenseTest` (15 tests : vagues qui grossissent avec le numéro et les joueurs ; zombies seuls au
début ; boss toutes les 5 vagues et à la fin ; force des monstres ; une partie gagnée de bout en bout ; le boss tombe au
début de sa vague ; monstres retirés qui reviennent, plafond respecté ; cœur et défaite ; le cœur se répare un peu entre
deux vagues ; mode record sans fin ; barricade ; à terre, relevé ou hors jeu ; pièces et bilan ; boutique ; cartes et
réglages), `CartesDefenseTest` (8 tests : vrais blocs ; quatre salles et huit entrées ; **les monstres vont à pied de
leur antre à leur barricade** ; barricades et portes fermées : le QG est clos ; une barricade cassée mène au cœur et une
porte ouverte à sa salle ; le faisceau du cœur monte au ciel ; points d'apparition libres ; ce que le joueur peut
toucher), `MondesEtReglagesTest` (`jeux.defense` livré = valeurs du code ; abîmé : bornes, carte inconnue),
`ConfigUpdatesTest` (`minijeux.yml` 2.13.2 jamais modifié → remplacé ; empreinte 2.13.2 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/defense-banc.js <port> <rcon> <dossier> <jar> tout` (serveur déjà allumé,
`--prod`, avec `MiniJeuxTest.jar` dans `plugins/` ; `LEQG_TEST_CACHE` défini pour le redémarrage de F6). Les bots sont
protégés (résistance) pour que les monstres ne décident pas de la partie ; « à terre » est provoqué par
`damage <bot> 200 minecraft:generic_kill`, les monstres tués par `kill` (le jeu compte le `/kill` de l'admin). Le
banc compare la survie de chaque bot avant/après (inventaire, coffre de l'Ender, copie NBT ; les champs vanilla
`last_hurt_by_mob` et `ticks_since_last_hurt_by_mob`, oubliés par le jeu au bout de 5 s, sont ignorés).

| Scénario | Ce qui est vérifié |
|---|---|
| F1 (4 bots, le QG assiégé, 2 vagues) | annonces ; équipement (épée, horloge « prêt », émeraude) ; marchand, balise du cœur ; sortie de l'arène refusée ; boutique : achat d'une pomme (pièces retirées), porte de la Réserve payée et ouverte, porte de l'Armurerie trop chère refusée ; tous prêts → « la vague arrive » ; monstres conduits qui arrachent les planches, sans casser de bloc, sans brûler, sans butin ; recloué accroupi (+10 pièces) ; prime d'abattage ; à terre (immunisé, lueur) puis relevé par un copain accroupi ; victoire : titre, meilleurs joueurs, bilan, barre de fin ; salon propre ; revanche ; arène supprimée ; stats `mj.defense.*` ; survie identique ; aucune tombe ; aucune erreur |
| F2 (2 bots, le Village) | à terre trop longtemps → hors jeu en spectateur, revient à la fin de la vague ; tout le monde à terre → « Plus personne n'est debout », défaite à la vague 2 ; stats |
| F3 (seul, la Base, `vie-du-coeur: 10`) | entraînement seul ; le cœur détruit par les monstres → défaite ; la balise s'éteint, le sol reste |
| F4 (2 bots, mode record `vagues: 0`) | 5 vagues tenues ; mini-boss à la 5e, abattu par un bot ; « Record : 5 vagues tenues » ; stats `record` et `boss` |
| F5 (6 bots) | `/survie` dans la file, pendant la préparation, à terre, hors jeu et aux résultats (survie identique chaque fois) ; une déconnexion en pleine vague (survie intacte à la reconnexion) ; le dernier joueur gagne seul |
| F6 (2 bots) | `kill -9` après `save-all` pendant une vague : arène supprimée au redémarrage, aucun monstre, survie rendue à la connexion |
| F7 (8 bots, les trois cartes) | chacun à sa place ; les monstres vont jusqu'au cœur sur chaque carte ; aucun hors de l'arène ; arrêt par l'admin : retour au salon, pas de revanche, arène supprimée |
| F8 (deux parties de deux bots) | deux parties en même temps, chacune ses monstres ; `leqg reload` en pleine vague ; les deux finissent proprement |
| F9 (8 bots, difficile, `monstres-en-meme-temps: 80`, mode record jusqu'à la vague 7) | monstres comptés toutes les 6 s : plafond de 58 pour huit joueurs atteint ; TPS 20 ; temps d'un tick (moyenne sur 5 s, `mspt`) toujours sous 40 ms ; aucun monstre hors de l'arène |

**Résultats (2.14.0)** (jar SHA-256 `c4e45a99…`, Paper 26.3) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1112 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 140 OK (3 sautés) · 71 OK |
| `defense-banc.js tout` (1er passage) | 406/411 : cinq erreurs du banc, réparées (balise du cœur qu'on croyait gardée alors qu'elle s'éteint exprès à la défaite ; champs vanilla `last_hurt_by_mob` et compteur du Warden dans la copie NBT ; dernière vague sans « repoussée ») |
| `defense-banc.js tout` (final) | 411/412 : F1 99, F2 40, F3 20, F4 41/42, F5 45, F6 16, F7 80, F8 52, F9 9 ; F4 attendait le compteur `record`, déjà à 5 depuis le passage d'avant (les compteurs de la partie arrivaient une écriture plus tard) → le banc attend maintenant `parties` + 1 ; F4 seul **43/43** |
| F9 (8 bots, difficile, 80 au plus) | 58 monstres en même temps (le plafond de huit joueurs), TPS 20, au pire 6,3 ms par tick |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |
| Mise à jour 2.13.2 → 2.14.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.13.2 publié `LEQG-2.13.2-c9ec2e1ed54d.jar`) | 41/41 : « Nouvelle version de LEQG posée (2.14.0) », `minijeux.yml mis à jour tout seul`, joueurs des mini-jeux ramenés en survie avec leurs affaires, `Tout est en ordre ✔` |
| Mise à jour **automatique** 2.13.2 → 2.14.0 (faux GitHub local : `derniere.json` + jar, `-Dleqg.maj.url`, serveur relancé comme Minestrator) | 14/14 : manifeste lu, jar téléchargé, « redémarrage dans 10 secondes pour mettre en place LEQG 2.14.0 », arrêt tout seul, relance, `✔ Mise à jour automatique réussie : LEQG 2.13.2 → 2.14.0.`, `minijeux.yml mis à jour…` (`jeux.defense`, ancienne copie dans `anciens/`), « 13 jeux (… drapeau, defense, essai) », `Tout est en ordre ✔`, aucune erreur |

Réparé grâce au banc (plugin) : clic droit sur une porte ou une barricade l'émeraude en main ouvrait la boutique au lieu
d'acheter la porte (les blocs de la carte passent maintenant avant l'objet tenu) ; le `/kill` de l'admin ne tuait pas
nos monstres (dégâts annulés par le cadre) ; « Le QG a tenu les 1 vague » → « Le QG a tenu 1 vague ! ».

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720, pack de ressources refusé, partie seule, préparation
de 60 s, chat vidé par F3+D) : pour chaque carte, le compte à rebours, le départ (« Défends le QG ! », barre « Vague 1
dans … · boutique ouverte », tableau), une barricade vue de l'intérieur (planches et étiquette), une porte à acheter
(panneau « 750 pièces · clic droit… »), le cœur (balise sous verre, faisceau, barre « Cœur du QG ❤ 100/100 »), la
boutique (armes, armures, soins, golem ; « Tes pièces : 50 »), trois vues d'ensemble (du ciel, deux coins), puis la
vague : la vue du joueur (barre « Vague 1/15 · 5 monstres · cœur ❤ 100 »), des zombies devant une barricade vue du
dehors, et l'arène d'en haut. Vu : les trois cartes sont lisibles et fermées, les monstres viennent bien aux
barricades. À revoir par le directeur artistique : les panneaux des portes sont très grands vus de près (texte coupé
au bord de l'écran) ; le Village est sombre (nuit voulue, lanternes).

### Retouches du directeur artistique de la Défense du QG (2.14.0)

Branche locale `leqg43/defense`, rien de publié ni poussé. Toutes les retouches demandées sont faites (équilibrage A1-A4,
lisibilité B5-B16, éléments communs aux cartes C17-C21, cartes D22-D24) ; une seule ne l'est qu'en partie : **les
fenêtres restent hautes de 3 blocs** (une rangée de planches, deux dalles en travers qui laissent une fente, des volets),
au lieu du cadre 2 × 2 demandé : les zombies costauds et les boss (taille 1,4) doivent pouvoir passer par une brèche.

En route, réparé : seul, le **relevé tout seul** (8 s) était coupé par `a-terre-secondes` s'il était plus court (le
joueur passait hors jeu avant) → un joueur qu'une trousse ou le relevé tout seul va remettre debout n'est jamais mis
hors jeu avant (`Secours.horsJeu(now, seRelevent)`) ; seul, l'annonce disait « Relevez-le (accroupi à côté de lui) » →
« Il se relève tout seul dans 8 s. » ; pendant la fête de la victoire, la barre du haut restait sur « Vague 1/1 · 1
monstre » → « Le QG a tenu ! · Le QG assiégé : N vagues repoussées ».

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o test`) | 1113 tests, 0 échec (nouveaux : premières vagues douces, cœur selon le nombre de joueurs, soin du répit, boss annoncé 10 s avant, Réserve, panneaux au-dessus des portes, hors jeu qui attend une trousse) |
| Python `scripts/tests` · `check-config.py` | 140 OK (3 sautés) · 71 OK |
| `defense-banc.js tout` (1er passage, jar d'avant les réparations) | 429/430 : F2 « Hors jeu » lu avant que le titre arrive (banc : il attend maintenant 3 s) ; avant, F10 (nouveau) 8/11 → réparation du relevé tout seul, et F1 104/114 sur des attentes du banc d'avant les retouches (règles en une ligne + trois titres, une seule entrée tirée au sort à la vague 1, deux avis espacés de 2 s, revanche proposée 2 s après le retour) |
| `defense-banc.js tout` (final, jar `300001385d6a…`) | **432/432** : F1 105 (Réserve : ravitaillement, « Déjà pris » ; barre et sous-titre de la fête), F2 40, F3 20, F4 44 (« la Brute arrive par … dans 10 s », « sort de son antre », à plus de 20 blocs du cœur), F5 21, F6 16, F7 80, F8 52, F9 9 (58 monstres, TPS 20, pire 5,5 ms par tick), F10 11 (nouveau, seul : 3 monstres, ❤ 125, une seule entrée, relevé tout seul en 8 s une fois par vague, la 2e chute perd) |

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720, mêmes scripts et mêmes points de vue qu'avant les
retouches ; captures avant dans `…/scratchpad/defense/da/`, après dans `…/scratchpad/defense/da-apres/`) : les trois
cartes, du départ à la première vague, puis une partie à deux (boutique, copain à terre, boss, victoire). Vu :
- **le QG assiégé** : hall plus haut sans piliers (on voit le cœur et le marchand de partout), verrière, faisceau de la
  balise, toits d'ardoise, quatre tours, portail à herse et grande enseigne « QG », collines boisées et rochers, cryptes
  en tumulus ; panneaux des portes petits et lisibles au-dessus du linteau (« 🔒 l'Armurerie · 750 pièces / Armes et
  armure en diamant »), plus coupés au bord de l'écran ; fenêtres (barreaux, fente) et portes (tapis rouge) différentes ;
  enseigne « BOUTIQUE » et chaîne au-dessus du marchand ; vague 1 : 3 monstres par une seule entrée, cœur ❤ 113/125
  au lieu de 66/100 ;
- **le Village** : murs de calcite à colombages de chêne noir, clocher (cloche, horloge, drapeau) derrière la Mairie,
  lisière d'arbres morts et citrouilles, antres en tumulus ;
- **la Base** : panneaux blancs à bande grise, bannière « BASE DU QG » éclairée, sacs de sable, radar, rochers et sapins
  sur les pentes, casiers et caisses dans le Poste ;
- trois titres courts au départ (« Défends le QG ! », « Recloue les planches », « Protège le cœur », « Émeraude : la
  boutique ») au lieu du pavé ; boutique : rangée du bas sombre, prix en rouge quand il manque des pièces ;
- copain à terre : couché, « ⚠ À terre — 29 s » en rouge, vu aussi à travers un mur ;
- dernière vague : « Dernière vague ! / Le Roi Squelette arrive par la Porte du Nord », compte à rebours dans la barre
  d'action, barre de boss dorée, le Roi sort de la crypte devant la Porte du Nord ;
- victoire : « Le QG a tenu ! / Le QG assiégé : 1 vague repoussée », barre dorée, feux d'artifice au-dessus du toit et
  autour du fort.

Pas vu au vrai client : le menu des meilleurs joueurs pendant la fête (les monstres étaient tués par la console, sans
joueur à créditer ; vu par les bots en F1), le Bourreau (violet) et la Brute (rouge) au vrai client (vus par les bots
en F4 : couleurs dans le code et le test). Les vues « horizon » du Village sont prises depuis l'intérieur du toit de la
Mairie, plus haute maintenant (point de vue du script, pas un défaut de la carte).

### Contre-vérification sceptique de la Défense du QG (2.14.0)

Relecture de tout le code du jeu (`fr.leqg.minijeux.jeux.defense`, l'écouteur, le cadre des mini-jeux qu'il touche)
puis attaques sur le banc : départs à chaque étape, deux parties, `/survie`, réglages abîmés, monstres coincés, achats
au mauvais moment, textes. Réparé (chaque réparation a son test JUnit ou sa vérification dans le nouveau banc **F11**) :

- **erreur en pleine partie** quand un monstre coincé était retiré (au 4e essai) : il était enlevé de la liste pendant
  qu'on la parcourait (`ConcurrentModificationException`, « Jeu defense : erreur pendant la partie ») → on parcourt une
  copie ;
- un joueur **parti** était crédité de toutes les vagues de la partie (vagues tenues, record) → compté jusqu'à son
  départ (Sk3, parti pendant la préparation : 0 vague, pas de record) ;
- « Il te manque 1 pièces » (boutique et portes) → « 1 pièce » (`TextUtil.count`) ;
- boss mal accordés : « La Brute est vaincu », « Il arrive » pour la Brute, « dont La Brute » → « La Brute est
  vaincue ! », « Elle arrive par … », « dont la Brute », « Sk1 abat la Brute ! » (et « le Roi Squelette ») ; une balise
  `</white>` en trop dans l'annonce du boss ;
- le **ravitaillement** (Réserve, Grange, Hangar) se prenait deux fois entre deux fins de vague (au répit, puis pendant
  la vague suivante) → celui du répit compte pour la vague qui suit (« Déjà pris ») ;
- quand le **dernier joueur pas prêt partait**, les autres (tous prêts) attendaient la fin de la préparation → « Tout le
  monde est prêt » tout de suite ;
- un joueur **tout contre la barricade** ne pouvait pas reclouer (« Quelqu'un est dans le trou » : il se gênait
  lui-même) → seul celui qui est dans le trou de la prochaine planche gêne ;
- l'achat « Reclouer toutes les barricades » **clouait des planches sur un joueur ou un monstre** debout dans le trou
  (le joueur s'étouffait dedans) → jamais sur quelqu'un : on s'arrête à sa planche.

Vu et laissé (sans danger) : la boutique marche aussi pendant les vagues (le guide du joueur le dit maintenant) ; l'effet
de flétrissement reste après un relevé ; un joueur à terre sous le vide continue de tomber (impossible sur nos cartes).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1116 tests, 0 échec (nouveaux : boss accordés, « Il te manque 1 pièce », ravitaillement entre deux fins de vague) |
| Python `scripts/tests` · `check-config.py` | 140 OK (3 sautés) · 71 OK |
| F11 avec le jar d'avant (`300001385d6a…`) | 55/69 : les 14 échecs sont les défauts ci-dessus (« 1 pièces », pas de « Tout le monde est prêt », « Quelqu'un est dans le trou », planche clouée sur Sk2, `ConcurrentModificationException`, « dont La Brute », « La Brute est vaincu », « Il arrive par » pour la Brute, stats de Sk3 : 6 vagues et record 6) |
| `defense-banc.js tout` (jar final) | 500/501 : F1 105, F2 40, F3 20, F4 44, F5 21, F6 16, F7 80, F8 52, F9 9, F10 11, F11 67/68 (la planche d'à côté pas reclouée : un monstre se tenait dedans, à raison ; le banc retire maintenant les monstres de ce trou avant l'achat) |
| F11 seul, répété (jar final) | 9 passages sur le même serveur : 69/69 les cinq derniers (réglages remis à neuf) ; avant, trois fois « 1 monstre gelé encore là » au bout de 80 s (voir plus bas), trois échecs « réglages » et une fois les stats de Sk1 lues trop tôt, tous après un passage arrêté en route qui avait laissé ses réglages et une partie à moitié comptée |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |
| LG1 (`lg1-preparation.js`, serveur neuf) | 55/55 |
| Mise à jour 2.13.2 → 2.14.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.13.2 publié) | 41/41 : « Nouvelle version de LEQG posée (2.14.0) », `minijeux.yml` mis à jour tout seul, `Tout est en ordre ✔` (1er essai 40/41 : GravesX désactivé, Maven Central en 429 pour bstats ; rejoué avec les bibliothèques de GravesX recopiées d'un autre serveur du banc) |

Pas expliqué à fond : dans F11, les monstres sont gelés par le banc (lenteur 255) ; trois fois sur neuf (jamais sur les cinq
derniers passages), un des dix n'a pas été retiré en 80 s. Le code ne retire un monstre coincé que s'il « devrait avancer » ; un monstre à moins de 3 blocs
d'un joueur debout, ou tout près du cœur, est considéré comme en train de frapper et n'est jamais retiré. En vraie partie,
un monstre n'est jamais gelé : il frappe ou se fait abattre. Le relevé de sa position est maintenant écrit par le banc
s'il recommence.

## Le Death Run (2.15.0)

Jeu `deathrun` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.deathrun`) : logique pure (`DeathRun` : la partie de
manche en manche, arrivées, points, vainqueur ; `Roles` : tirage du piégeur, celui de la partie d'avant évité, chacun
son tour, deux piégeurs à partir de 10 ; `EtatPieges` et `Piege` : prêt → en marche → recharge → prêt, pièges
uniques ; `TypePiege` : 17 pièges (trappes, dalles, effondrement, flèches, pistons, vapeur, bourrasque, feu, toiles,
congère, glace, enclumes, éboulement, stalactites, murs, presse, pendule) ; `Robot` : pièges qui partent tout seuls
quand un coureur est dessus ; `Bareme` ; `ReglagesDeathRun`), `PartieDeathRun` (rôles, cabine, boutons du pupitre et
télécommande, mécaniques des pièges et remise de la carte, voyants vert/orange/rouge/gris, chasse, manches et
entracte, retour au dernier endroit sûr, plafond invisible, barres de boss, tableau, titres, sons, feux d'artifice,
bilans, stats, revanche), `Mecanique`, `EcouteurDeathRun`, trois parcours dessinés par le code (`DessinTemple`,
`DessinUsine`, `DessinGlace` ; communs : `Parcours`, `Circuit`, `Paysage`, `Theme`), choix et vote de la carte
(`CarteDeathRun`), réglages `minijeux.yml` `jeux.deathrun`.

**Hors jeu** : `DeathRunTest` (17 tests : un piège agit, se recharge puis redevient prêt ; un piège unique s'épuise ;
recharge bornée ; arrêt ; **chaque piège est juste** (on voit venir, on peut passer) ; voyants ; piégeur d'avant
évité ; chacun son tour puis tout le monde ; toujours un coureur ; tirage stable avec la même graine ; points ; le
premier arrivé gagne, sinon le piégeur ; chrono et rang ; le robot ne déclenche que quand un coureur est dessus ;
manches ; lecture et choix des cartes), `CartesDeathRunTest` (8 tests : 12 à 20 pièges variés par carte (15) ; les
zones ne se touchent pas et l'on peut s'arrêter avant chacune ; chaque bouton est dans la cabine, en face de son
piège ; les coureurs n'entrent pas dans la cabine ; le plafond invisible est hors de portée ; **on va du départ à
l'arrivée quand les pièges dorment** ; la fosse sous les pièges et les sauts ; même dessin avec la même graine),
`ReleveCartesDeathRunTest` (écrit le relevé des cartes lu par le banc : `-Ddeathrun.releve=<fichier>`),
`MondesEtReglagesTest` (`jeux.deathrun` livré = valeurs du code), `ConfigUpdatesTest` (`minijeux.yml` 2.14.0 jamais
modifié → remplacé ; empreinte 2.14.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/deathrun-banc.js <port> <rcon> <dossier> <jar> <releve.json> tout` (serveur
déjà allumé, `--prod`, avec `MiniJeuxTest.jar` dans `plugins/` ; `LEQG_TEST_CACHE` défini pour le redémarrage de R8).
Le relevé des cartes vient de `mvn -o -q test -Dtest=ReleveCartesDeathRunTest -Ddeathrun.releve=<releve.json>`. Le
banc compare la survie de chaque bot avant/après (inventaire, coffre de l'Ender, copie NBT). Les pièges « de chute »
(enclumes, éboulement, stalactites) lâchent leurs blocs au hasard : le banc les vérifie dans le monde (blocs qui
tombent) sans exiger qu'ils touchent ; le coureur piégé de R1/R6 l'est sur des trappes. Nouveau :
`start-test-server.sh` recopie `LEQG_GRAVESX_LIB` (un dossier `plugins/GravesX/lib` d'un autre serveur du banc) quand
il manque, pour ne pas dépendre de Maven Central (429, lenteur) au démarrage.

| Scénario | Ce qui est vérifié |
|---|---|
| R1 (4 bots, le Temple) | rôles (piégeur en cabine avec sa télécommande, coureurs derrière la herse fermée qui les retient) ; bouton avant le départ refusé ; « Partez ! », herse ouverte, barre de boss ; bouton du pupitre : coureur piégé, crédité au piégeur, voyants vert → orange → rouge → vert, « se recharge (N s) », sol remis ; un coureur court **tout** le parcours jusqu'à l'arrivée (1er, chrono) ; la chasse (grille ouverte, épée, piégeur attrapé d'un coup dans sa cabine, pièges arrêtés) ; titre, bilan, revanche ; stats `mj.deathrun.*` ; salon propre, arène supprimée ; survie identique ; aucune erreur |
| R2 (l'Usine puis le Château de glace) | le piégeur gagne : coureur piégé à la télécommande (« personne n'arrive »), puis temps écoulé ; `victoires-piegeur` |
| R3 (3 bots) | chacun son tour : trois manches, trois piégeurs différents, entracte, points, `/survie` entre deux manches ; le piégeur de la partie d'avant évité à la suivante |
| R4 (seul, les trois cartes) | chaque piège de chaque carte : il part tout seul quand on est dessus (« Raté ! », retour au dernier endroit sûr), son effet se voit dans le monde, puis il est remis (blocs de la carte, voyant vert ; gris pour un piège unique) |
| R5 (seul, pièges endormis) | un bot court chaque parcours du départ à l'arrivée : aucun piège impossible, aucun mur invisible (jamais renvoyé en arrière, aucune barrière à moins de 8 blocs au-dessus du chemin) |
| R6 (12 bots) | deux piégeurs (`deux-piegeurs-des: 10`), chacun dans la cabine, un coureur piégé par le second ; TPS et temps d'un tick ; arrêt par l'admin |
| R7 (départs) | piégeur parti pendant les rôles puis pendant la course (« les pièges se déclenchent tout seuls »), coureur parti, `/survie` à chaque étape (file, rôles, course, spectateur, entracte, résultats), forfait du dernier ; survie intacte à la reconnexion |
| R8 | `kill -9` après `save-all` pendant la course : arène supprimée au redémarrage, survie rendue à la connexion |
| R9 | deux parties en même temps et un `leqg reload` pendant la course : les deux finissent proprement |

**Résultats (2.15.0)** (jar SHA-256 `1192c6fc…`, Paper 26.3) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1144 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés) · 71 OK ; le seul échec est `test_notes_de_la_version_du_pom` : `plugin/maj-publication.properties` dit encore 2.14.0, exprès (il ne change qu'à la publication, § 5 de CLAUDE.md) |
| `deathrun-banc.js tout` (1er passage, serveur neuf) | 574/578 : trois erreurs du banc en R1 (l'appui « trop tôt » et l'appui « pendant la recharge » réessayaient jusqu'à ce que le voyant passe à l'orange, donc le piège finissait par partir après le départ ou après la recharge → un seul appui pour ces deux vérifications) ; R9 lisait le nom du piégeur avant son annonce (message à part, juste après la carte → le banc l'attend) |
| `deathrun-banc.js tout` (final) | **615/615** : R1 78, R2 57, R3 69, R4 169 (les 45 pièges des trois cartes déclenchés et remis), R5 32 (Temple 0:48.1 et Usine 0:47.6 sans tomber, Glace 0:54.1 après 2 chutes du bot, reparti du dernier endroit sûr), R6 74 (12 bots, deux piégeurs, 1,8 ms par tick), R7 79, R8 14, R9 43 |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |
| Mise à jour 2.14.0 → 2.15.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.14.0 publié `LEQG-2.14.0-6a8df14ae8f5.jar`) | 41/41 : « Nouvelle version de LEQG posée (2.15.0) », `minijeux.yml` mis à jour tout seul, joueurs des mini-jeux ramenés en survie avec leurs affaires, `Tout est en ordre ✔` (1er essai : serveur pas prêt à temps, GravesX qui téléchargeait ses bibliothèques lentement → rejoué avec `LEQG_GRAVESX_LIB`) |
| Mise à jour **automatique** 2.14.0 → 2.15.0 (faux GitHub local : `derniere.json` + jar, serveur relancé comme Minestrator) | 14/14 : manifeste lu, jar téléchargé, « redémarrage dans 10 secondes pour mettre en place LEQG 2.15.0 », relance, `Mise à jour automatique réussie : LEQG 2.14.0 → 2.15.0`, `minijeux.yml mis à jour…` (`jeux.deathrun`, ancienne copie dans `anciens/`), `plugins/update/` vide, `Tout est en ordre ✔`, aucune erreur |

Réparé grâce au banc (plugin) : la barre de boss et l'heure du jeu suivaient en survie celui qui faisait `/survie`
pendant les résultats (elles ne restent qu'aux joueurs encore dans l'arène) ; rien n'était annoncé quand le piégeur
partait avant le départ (« Le piégeur est parti : les pièges se déclenchent tout seuls ») ; `pieges-tout-seuls: false`
n'était pas respecté en partie (voie libre si le piégeur part) ; le piégeur attrapé pendant la chasse tombe d'un
seul coup d'épée ; chaînes de fer au nom de 26.3 (`iron_chain`) ; bilan de la visite (« arrivée en m:ss.d, sans
tomber / après N chutes »).

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720, pack de ressources refusé, partie seule = visite ;
captures prises par un petit script xdotool + `import`) : pour chaque carte, le joueur derrière la herse (« Départ dans 8 s »,
tableau « Pièges prêts : 15/15 »), « Partez ! / Fonce vers l'arrivée », un couloir avec ses voyants verts et le nom du
piège (« Piège 3/15 : Les dalles maudites »), un piège en marche vu de côté (voyants orange : les lames du Temple, les
crochets de la grue de l'Usine, les pendules de glace), l'arrivée (ligne dorée sous l'enseigne QG), le pupitre du
piégeur (bloc vert et son bouton derrière la vitre), la vue de la cabine sur le couloir, la cabine en long, puis
quatre vues d'ensemble (de côté, le départ, l'arrivée, du ciel). Vu : les trois parcours sont lisibles, les voyants
se voient de loin, la cabine longe tout le parcours ; le Temple dans une jungle, l'Usine au milieu de hangars et de
cheminées, le Château de glace au coucher du soleil entre les sapins. À revoir par le directeur artistique : la vue
d'ensemble « de côté » de l'Usine est masquée par une cheminée ; l'action « Piège N/15 » s'affiche par-dessus le
chat ; le bot rate deux sauts sur la glace en courant (le parcours reste faisable : arrivé, reparti du dernier
endroit sûr).

### Retouches du directeur artistique du Death Run (2.15.0)

Même branche `leqg44/deathrun`, rien de publié ni poussé. Toutes les retouches faites, sauf deux expliquées plus bas.

**Jeu** : cliquetis et petite fumée **0,4 s avant** chaque piège (`avertissement-ms: 400`, `0` = instantané, comme
avant : la question est laissée au propriétaire) ; **chasse de 20 s** quand tous les coureurs sont arrivés (ou piégés)
alors que le piégeur peut encore être attrapé (`chasse-fin-secondes: 20`, barre « Chasse au piégeur : m:ss »), fin
3 s après la capture ; capture fêtée (« Piégeur attrapé ! / par X », son de défi, feux d'artifice) ; spectateur placé
au-dessus du couloir, un peu en arrière, avec « clic gauche … Maj pour le lâcher » ; lampes du départ (éteintes, puis
rouge, orange, jaune, et vertes à « Partez ! ») ; écriteaux (au pupitre : numéro et nom à la couleur du voyant ; dans
le couloir : numéro au-dessus du voyant ; « DÉPART » et « ARRIVÉE ») ; barre d'action courte (3 s, seulement quand
elle change : plus par-dessus le chat) ; tableau « Tu es piégeur / coureur / arrivé », « Tu es éliminé » en gris,
« Avancée : N % » ; textes revus (annonces, fin de manche sur une ligne, « X, le piégeur, est parti. », « X abandonne.
N coureurs en course. », bilan « Ton Death Run : … », jamais « 0 seconde » ni « 0 piège déclenché ») ; icône du menu :
crochet de fil (piège). **Cabine** plus basse, pupitre dans le sol, vitre claire jusqu'en bas. **Pièges visibles au
repos** : braseros, bandes d'alerte, plafond en damier, chaînes, pendules garés au-dessus du mur. **Château de glace**
moins glissant et moins bleu ; **bande sûre** le long du mur au premier piège (trappes et glissade). Cartes : hall du
départ (bannières, lampes), lettres de l'arrivée lumineuses, salles par section, grilles, tapis et ateliers de
l'Usine.

**Pas fait (et pourquoi)** : le **balcon** au-dessus du couloir (il retirait de la hauteur sous plafond et gênait les
pièges qui tombent d'en haut) ; les **pendules** restent garés à +58° au-dessus du mur de gauche : chaîne et poutre se
voient, la lame est en partie cachée (plus bas, elle gênerait le saut). **D2** : le repère cyan est la barre de
repérage de 26.3 (vanilla), pas un objet du jeu ; on a ajouté « Avancée : N % » au tableau.

Banc : `deathrun-banc.js` attend les nouveaux textes ; R4 ne compte plus comme « qui traîne » les affichages marqués
`leqg_deathrun_decor` (écriteaux et pendules garés, qui restent toute la partie exprès ; retirés à la fin).
Nouveaux tests JUnit : `lePremierPiegeLaisseUneBandeSureLeLongDuMur`, `lesLampesDuDepartSontEteintesAuDessin`.

**Résultats** :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1147 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés ; le seul échec : `maj-publication.properties` encore en 2.14.0, exprès) · 71 OK |
| `deathrun-banc.js tout` (1er passage) | R1-R3 au vert ; R4 : 12 échecs « plus rien qui traîne » = les écriteaux et pendules garés (voulus) → marqués `leqg_deathrun_decor` |
| `deathrun-banc.js tout` (2e passage) | 500 réussis : « les trappes s'ouvrent » regardé tout de suite après l'appui (l'avertissement de 0,4 s passe avant → attendu jusqu'à 1,5 s) ; R6 « Les piégeurs sont » avec une majuscule (une seule manche) pas reconnu, et R7/R8 en cascade (bots de R6 restés en partie) → banc corrigé |
| `deathrun-banc.js tout` (final, serveur neuf) | **615/615** (jar SHA-256 `f8cc38368b04…`) : R1 78, R2 57, R3 69, R4 169 (les 45 pièges déclenchés et remis), R5 32 (Temple 0:48.9, Usine 0:48.1, **Glace 0:49.8 sans tomber**, contre 2 chutes avant les retouches), R6 74 (12 bots, deux piégeurs, 2,2 ms par tick), R7 79, R8 14, R9 43 |

**Au vrai client** (mêmes réglages qu'avant ; captures avant/après côte à côte dans le dossier de travail
`apres/cmp/`) : vue du piégeur et pupitre (vitre claire jusqu'au sol, écriteaux lisibles), cabine vue du couloir,
départ (herse, lampes, « DÉPART »), arrivée (lettres lumineuses), pièges au repos (braseros, damier, chaînes, pendules
garés), Glace moins bleue, Usine (grilles, tapis), spectateur au-dessus du couloir, « Piégeur attrapé ! », barre de la
chasse « 0:18 » puis la fin, lampes rouge → orange → jaune → vert (le rendu logiciel du client a ~1 s de retard sur
la barre de boss ; l'état du serveur est juste), icône du menu. Pas vérifiable sur le banc : les sons (cliquetis,
défi), le rendu des lampes sur une vraie carte graphique.

### Contre-vérification sceptique du Death Run (2.15.0)

Relecture de tout le code du jeu (`PartieDeathRun`, `Mecanique`, `EtatPieges`, `Circuit`, `Roles`, `Bareme`,
`EcouteurDeathRun`, réglages) en cherchant ce qui casse : départs à chaque étape, deux parties, `/survie`, objets qui
fuient, triche (sortir du parcours, vol, cabine), un seul joueur, douze joueurs, réglages abîmés, `leqg reload`.
Réparé (chaque réparation a son test) :

- **Un arrivé revenu dans le couloir restait bloqué au fond d'une fosse** : la salle d'arrivée s'ouvre sur le
  couloir ; un arrivé qui revenait en arrière (ou se trouvait sur un piège qui s'ouvre) tombait dans la fosse, n'y
  était plus éliminé (« jamais une fois arrivé ») et y restait, soigné sans fin, jusqu'à la fin de la manche. Un
  arrivé reste maintenant dans la salle d'arrivée (et la cabine pour la chasse, grille ouverte) : sinon il y est remis
  (`Circuit.permisArrive`, dernier endroit sûr oublié à l'arrivée). Tests : `CartesDeathRunTest.unArriveNeRevientPasDansLeCouloir`, banc R10a.
- **Deux piégeurs : attraper le premier arrêtait tous les pièges** (« Plus de piégeur : les pièges sont arrêtés »)
  alors que le second était encore dans la cabine, et il ne pouvait plus être attrapé. Maintenant : « Un piégeur de
  moins ! Il reste X dans la cabine. », ses pièges marchent encore et il peut être attrapé ; tout s'arrête quand le
  dernier est attrapé. Un piégeur attrapé n'est jamais remplacé par les pièges automatiques. Banc R10b.
- **Accords à deux piégeurs** : « Piégeur : A et B » (titre des coureurs, barre de boss, tableau) → « Piégeurs : A et
  B » ; « Tu es le piégeur ! » → « Tu es piégeur ! » et « Tu es l'un des deux piégeurs. ». Tests :
  `DeathRunTest.lesPiegeursSAccordent`, banc R10b.
- **Chacun son tour après un départ** : un joueur parti avant son tour de piégeur laissait une manche de trop, où
  quelqu'un était piégeur pour la deuxième fois (plus de points de piégeur que les autres). Le nombre de manches suit
  les joueurs encore là qui n'ont pas été piégeurs (`ReglagesDeathRun.manchesApresDeparts`, jamais moins que
  `manches`). Tests : `DeathRunTest.chacunSonTourApresUnDepart`, banc R10c (« Manche 2 sur 2 », pas de 3e manche).
- Texte : bilan du piégeur « personne de piégé » → « aucun coureur piégé ».

Vérifié sans rien trouver : objets du jeu (télécommande, épée de la chasse) jamais en survie ; coups entre joueurs
tous refusés sauf ceux des arrivés sur le piégeur ; piégeur tenu dans sa cabine, coureurs hors de la cabine ;
flèches, blocs qui tombent, pendules et écriteaux retirés ; réglages bornés (`MondesEtReglagesTest`) ; deux parties
en même temps et `leqg reload` (R9) ; `kill -9` (R8).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1150 tests, 0 échec (3 nouveaux) |
| Python `scripts/tests` · `check-config.py` | 140 lancés (3 sautés), 1 échec attendu (`maj-publication.properties` encore en 2.14.0, exprès) · 71 OK |
| `deathrun-banc.js R10a R10b R10c` avec le jar d'avant | 101/121 : les 4 défauts détectés (arrivé bloqué dans la fosse en y=75, pièges arrêtés au premier piégeur attrapé, « Piégeur : » à deux, « Manche 2 sur 3 » puis une 3e manche) |
| `deathrun-banc.js tout` (jar SHA-256 `707fa51077b2…`) | **736/736** : R1 78, R2 57, R3 69, R4 169, R5 32, R6 74 (12 bots, 1,7 ms par tick), R7 79, R8 14, R9 43, R10a 36, R10b 53, R10c 32 |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`) | 137/137 |
| LG1 (`lg1-preparation.js`, serveur neuf) | 55/55 (1er passage 54/55 sur LG1-50b, la radio lue avant la distribution, déjà connu ; rejoué 55/55) |
| Mise à jour 2.14.0 → 2.15.0 sur place selon le guide (`maj-a-chaud.js`, jar 2.14.0 publié) | 41/41, « Tout est en ordre ✔ » |
| Mise à jour **automatique** 2.14.0 → 2.15.0 (faux GitHub local) | 14/14, « Mise à jour automatique réussie : LEQG 2.14.0 → 2.15.0 » |

Pas vérifiable sur le banc : les sons ; une vraie partie entre amis (justesse ressentie des pièges).

## Le Mur (2.16.0)

Jeu `lemur` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.lemur`) : logique pure (`Forme` : 17 formes de trous —
silhouettes debout, accroupi, en sautant, et formes pour rire : cœur, étoile, lettres, logo du QG… ; `Paroi` : un mur
tiré au sort avec juste les places voulues, jamais de trou dans les colonnes du bord ; `Collision` : le mur touche-t-il
le joueur, avec un peu d'indulgence ; `Vagues` : rythme, accélération, sens qui changent, murs doubles, moins de places
que de joueurs ; `Sens`, `Posture`, `Cellule`, `ReglagesLeMur`), `PartieLeMur` (murs en blocs d'affichage qui avancent
en douceur, grondement, aperçu des places au sol, poussée vers le vide, joueurs qui se poussent sans dégâts, bonus
super saut et sablier, manches et points, entraînement seul, barre de boss, tableau, titres, sons, feux d'artifice,
bilans, stats, revanche), trois plateaux dessinés par le code (`DessinStudio`, `DessinDocks`, `DessinTemple` ; communs :
`Plateau`, `Arene`, `CarteLeMur`), choix et vote de la carte, réglages `minijeux.yml` `jeux.lemur`.

**Hors jeu** : `LeMurTest` (14 tests : formes et identifiants uniques ; ouvertures ; **chaque place se passe dans sa
position et pas dans une autre** ; entre deux colonnes d'un trou étroit on est touché ; un saut passe une vraie fenêtre
à la vitesse maximale ; au-dessus du mur rien ne touche ; fenêtre de contact ; **un joueur déjà poussé que son jeu n'a
pas suivi ne traverse pas le mur** ; un mur a juste les places voulues ; les débutants commencent debout ; rythme des
vagues ; sens ; choix des cartes ; réglages), `CartesLeMurTest` (11 tests : chaque état est un vrai bloc ; plateau plein
et libre au-dessus ; couloirs des murs vides ; **rien autour du plateau où se rattraper** ; départs sur le plateau et
tous différents ; spectateurs dans le vide qui voient le plateau ; décor dans la carte ; figurants hors des blocs ; même
dessin avec la même graine ; trois cartes bien différentes), `ImagesLeMurTest` (vues de dessus, de côté et en
perspective : `-Dlemur.images=<dossier>`), `MondesEtReglagesTest` (`jeux.lemur` livré = valeurs du code),
`ConfigUpdatesTest` (`minijeux.yml` 2.15.0 jamais modifié → remplacé ; empreinte 2.15.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/lemur-banc.js <port> <rcon> <dossier> <jar> tout` (serveur déjà allumé,
`--prod`, avec `MiniJeuxTest.jar` dans `plugins/` ; `LEQG_TEST_CACHE` défini pour le redémarrage de L8). Le banc lit
l'état des murs par `mjtest mur <joueur>` (phase, demi-largeur du plateau, vague, et pour chaque mur : sens, milieu,
vitesse, écart au joueur, places et colonnes pleines), place les bots par RCON dans une place ou dans le plein du mur
et les laisse immobiles (accroupis ou sautant au bon moment pour les places qui le demandent). Il compare la survie de
chaque bot avant/après (inventaire, coffre de l'Ender, copie NBT).

| Scénario | Ce qui est vérifié |
|---|---|
| L1 (4 bots, le Plateau télé) | départ, consignes (couleurs au sol, poussée), mode aventure, barre de boss, plateau de 11 blocs pour 4 ; un joueur poussé dans le vide par un autre, sans dégâts (« La4 est tombé dans la piscine (par La1). 3 joueurs en vie. »), spectateur ; titre « Vague 1 » ; 1er mur avec une place de plus que de joueurs ; **immobiles dans les trous : toujours sur le plateau** ; **hors du trou : poussé dans la piscine** ; « mur passé » compté ; « dernier debout à la vague 2 », une seule ligne « Le Mur : La1 gagne ! », bilans, revanche ; stats `mj.lemur.*` (parties, victoires, murs passés, record, poussées, éliminations, éliminé) ; salon propre, arène supprimée ; survie identique ; aucune erreur |
| L2 (3 bots, le Quai des Docks, 2 manches) | « Manche 1 sur 2 » ; vague 1 : 4 places, les trois passent ; vague 2 : 2 places pour 3 joueurs, « moins de places que de joueurs » annoncé ; vague 3 : 1 place pour 2 ; fin de manche et points ; manche 2 : tout le monde revient, plus aucun mur de la manche 1 ; égalité aux points |
| L3 (2 bots, le Temple dans les nuages, 3 vagues) | toutes les vagues passées : « les 3 vagues sont passées, 2 survivants », égalité, stats (3 murs passés) |
| L4 (seul, entraînement) | **les 17 formes passées dans leur position** (11 debout, 3 accroupi, 3 en sautant) sans être poussé ; « Bravo, toutes les formes passées ! » |
| L5 (seul, les trois cartes) | debout sous une place « accroupi » : poussé, tombe (piscine, eau, nuages) sans rester coincé ; « Entraînement terminé : 10 murs passés » |
| L6 (15 bots) | plateau de 17 blocs, quinze départs différents ; 16 places ; douze bots dans les trous passent, trois dans le plein du mur éliminés, « 12 joueurs en vie » ; temps d'un tick ; arrêt par l'admin (pas de revanche), salon propre pour chacun |
| L7 (départs) | `/survie` pendant le compte à rebours, départ en pleine partie (« Lf3 abandonne »), déconnexion et reconnexion, `/survie` en spectateur et pendant les résultats (plus de barre ni d'heure du jeu en survie), forfait du dernier entre deux manches ; survie intacte |
| L8 | `kill -9` après `save-all` pendant un mur : arène supprimée au redémarrage, survie rendue à la connexion |
| L9 | deux parties en même temps (deux arènes) et un `leqg reload` pendant un mur : chacune finit proprement et n'entend que la sienne |
| L10 | bonus : le sablier ralentit les murs (× 0,6), le super saut fait passer par-dessus ; « Lh2 a retourné le Sablier » |

**Résultats (2.16.0)** (jar SHA-256 `457d2aa7…`, Paper 26.3) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1178 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés) · 71 OK ; le seul échec est `test_notes_de_la_version_du_pom` : `plugin/maj-publication.properties` dit encore 2.15.0, exprès (il ne change qu'à la publication) |
| `lemur-banc.js tout` (avant les dernières réparations) | 151/153 puis 412/415 : la barre de boss restait en survie à qui partait pendant les résultats (L7a) ; L9 lançait la 2e partie trop tard (la 1re était déjà finie) ; L3 lisait les compteurs avant les murs passés (écrits un instant après la victoire) ; **L6 : deux bots dans le plein du mur, l'un derrière l'autre, traversés par le mur** (voir plus bas) |
| `lemur-banc.js tout` (final, serveur neuf) | **415/415** : L1 56, L2 42, L3 24, L4 33, L5 42, L6 89 (15 bots, 2,2 ms par tick), L7 46, L8 14, L9 43, L10 26 ; L6 seul rejoué deux fois : 89/89 et 89/89 |
| B1-B12 (`minijeux-banc.js tout`, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |
| Mise à jour 2.15.0 → 2.16.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.15.0 publié `LEQG-2.15.0-707fa51077b2.jar`) | 41/41 : `minijeux.yml` mis à jour tout seul, joueurs des mini-jeux ramenés en survie avec leurs affaires, `Tout est en ordre ✔` |
| Mise à jour **automatique** 2.15.0 → 2.16.0 (faux GitHub local : `derniere.json` + jar, serveur relancé comme Minestrator) | 14/14 : manifeste lu, jar téléchargé, « redémarrage dans 10 secondes pour mettre en place LEQG 2.16.0 », relance, `Mise à jour automatique réussie : LEQG 2.15.0 → 2.16.0`, `minijeux.yml mis à jour…` (`jeux.lemur`, ancienne copie dans `anciens/`), `plugins/update/` vide, `Tout est en ordre ✔`, aucune erreur |

Réparé grâce au banc (plugin) : la barre de boss et l'heure du jeu suivaient en survie celui qui faisait `/survie`
pendant les résultats ; **un joueur déjà poussé dont le jeu ne suit pas la poussée à temps** (réseau lent ; sur le banc,
15 bots dans un seul programme) **était traversé par le mur** et restait en jeu : le mur est fait de blocs d'affichage
(rien de solide), et le serveur ne regardait que la fenêtre de contact (de 0,6 bloc devant à 0,2 derrière) ; il le
reprend maintenant juste devant lui (seulement s'il est encore devant un bloc plein du mur, jusqu'à 3 blocs derrière :
`Collision.resteDansLeMur`) et le pousse encore. Le couloir du mur étant vide (`lesCouloirsDesMursSontVides`), il ne
peut pas être remis dans un bloc.

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720, pack de ressources refusé, partie seule =
entraînement ; captures par un petit script xdotool + `import`) : pour chaque carte, le départ, le premier mur qui
arrive (« Le Mur · Vague 1/17 · 2,5 blocs/s », tableau « Entraînement : forme 1/17 », « Reste debout dans le trou ! »,
bande verte au sol), dans le trou, le mur passé, puis quatre vues d'ensemble (nord-ouest, sud-est, du ciel, au ras du
plateau). Vu : le Plateau télé (studio sombre à damier, enseignes lumineuses « QG » et « LEQG », gradins, projecteurs,
mur bleu cadré de blanc), le Quai des Docks (ponton sur l'eau, grues jaunes, entrepôts « QG », conteneurs, mur de
planches cadré de jaune), le Temple dans les nuages (au coucher du soleil, arches blanches, îles fleuries, mur de
quartz cadré d'or) ; les murs se voient de loin et le trou se lit bien. À revoir par le directeur artistique : la
consigne de la barre d'action passe par-dessus les dernières lignes du chat ; le studio est très sombre hors du
plateau ; la couche de nuages du Temple paraît un sol plein vue d'en haut.

Pas vérifiable sur le banc : les sons (grondement, coups) ; une vraie partie entre amis (justesse ressentie des trous,
force de la poussée).

### Retouches du directeur artistique du Mur (2.16.0)

Même branche `leqg45/lemur`, rien de publié ni poussé. Les 13 retouches sont faites.

**Jeu** : (1) **saut** : « SAUTE ! » en titre (et un son) un peu avant le bon moment, murs à sauter à 3 blocs/s au
plus (`VITESSE_SAUT`), fenêtre plus juste pour les demi-dalles (`DEVANT_BAS` 0,15, `DERRIERE_BAS` −0,05) et un peu
d'indulgence en l'air (`MARGE_SAUT` 0,3) ; (2) **faux gagnant** : la manche n'est jugée qu'une fois le mur passé
(`Chutes.enSuspens`) ; ceux poussés par le même dernier mur gagnent ensemble (`Chutes.gagnants`) et remontent sur le
plateau pour la fête ; (3) poussé plus tôt (`DEVANT` 1,0 au lieu de 0,6) : la caméra n'entre plus dans le mur ;
(6) **entraînement** : chaque forme dans l'ordre, une chute fait revenir et rejoue la même forme (3 essais au plus),
vitesse fixe de 2,8 blocs/s, barre « Forme N/17 · nom », jamais « 1 joueur en vie », une seule phrase à la fin
(« entraînement fini, tu as passé N formes sur 17 ») ; (12) barre « Le Mur · Départ dans N s », présentation en deux
lignes, bilan de fin plus riche (ordre des chutes par vague, meilleur nombre de murs passés, vitesse la plus haute) ;
(13) `moins-de-places-des-la-vague: 6` (une vague sur deux, une place de moins que de joueurs ; l'autre, juste autant).
**Murs** : (4) liseré de la couleur de la position autour de chaque trou, nom des formes écrit en haut du mur
(TextDisplay), motif en bandes sur le mur, cadre ; (5) couleurs des murs jamais celles de l'aperçu au sol (ni vert, ni
jaune, ni bleu clair, ni cyan ; test `lesMursNOntJamaisLesCouleursDeLApercu`) ; l'aperçu au sol est en pointillés.
**Cartes** : (7) Studio : la croix violette ne cache plus le E de « LEQG », et les flèches de néon au-dessus des
portes sont retirées (vues du plateau, elles cachaient le L et le G) ; (8) studio plus éclairé (gradins, murs, fond de
la piscine en lanternes de mer), plus de nom au-dessus du mannequin ; (9) Temple : nuages en amas séparés, plus bas
(ils ne font plus un sol plein) ; (10) mur du Temple en terre cuite rouge cadrée d'or, frontons en arc ; (11) Docks :
grue du nord-ouest reculée (plus devant la vue), le « bloc blanc » sous le plateau était une bouée (remontée),
aperçu plus discret.

**Trouvé au vrai client** : en entraînement, le client « ratait » tous les murs à sauter. Une trace côté serveur
(écart, hauteur des pieds, au sol ou non, à chaque tick) a montré que **le saut n'arrivait jamais au serveur** : le
script tapait Espace avec `xdotool key` (appui et relâche en un instant), que Minecraft ne voit pas toujours (il lit
la touche une fois par tick). Avec un appui tenu 180 ms (comme un vrai joueur), le saut part au tick suivant et passe
largement. Aucun changement du jeu pour ça ; le script a été corrigé. **Super saut** : avec le mur poussé plus tôt
(retouche 3), le bond de 1,08 ne laissait plus que 2,4 ticks pour bien partir à 2,8 blocs/s (le banc L10 le ratait) ;
il passe à 1,2 (environ 8 blocs de haut) : 7 ticks au plus lent, plus à grande vitesse (test
`leSuperSautPasseParDessusUnMurPleinAvecUnPeuDeMarge` : au moins 6 ticks à 2,8, 4 et 6 blocs/s ; un saut normal ne
passe jamais). Consigne du saut : « Saute quand « Saute ! » s'affiche ! » (avant : « … « Saute ! » ! »).

Nouveaux tests JUnit : `auSignalSauteOnPasseMemeAvecDeuxTicksDeRetardOuDAvance`,
`ceuxPoussesParLeMemeDernierMurGagnentEnsemble`, `ceuxEncoreDeboutGagnent`, `sansMurSeulsCeuxTombesAuMemeTickGagnent`,
`leTourDesTrousEstALaCouleurDeLeurPosture`, `leNomDesFormesEstEcritEnHautDuMur`, `lesMursNOntJamaisLesCouleursDeLApercu`,
`leSuperSautPasseParDessusUnMurPleinAvecUnPeuDeMarge`. Banc : nouveau **L11** (les deux derniers poussés par le même
mur gagnent ensemble et remontent sur le plateau) ; L4 saute avec 2 ticks de retard ; L1/L2/L5/L7 attendent les
nouveaux textes (ordre des chutes, « Forme N/17 », phrase de fin) ; L7b accepte les deux ordres des noms ; L10 saute au
milieu de la nouvelle fenêtre du super saut.

**Résultats** :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1186 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés ; le seul échec : `maj-publication.properties` encore en 2.15.0, exprès) · 71 OK |
| `lemur-banc.js tout` (avant les dernières réparations, jar de la reprise) | 481/483 : L10, le super saut ne passait plus par-dessus le mur (voir plus haut) |
| `lemur-banc.js tout` (final, jar SHA-256 `bbb10ad00cc8…`) | **485/485** : L1 61, L2 41, L3 23, L4 38 (17 formes, sauts avec 2 ticks de retard), L5 72, L6 88 (15 bots), L7 44, L8 13, L9 42, L10 25, L11 24, réglages 14 |
| B1-B12 (`minijeux-banc.js tout`, serveur neuf, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |
| Vrai client, entraînement seul au Plateau télé (Espace tenu 180 ms) | 17/17 pile au signal ; 17/17 avec 2 ticks de retard ; 17/17 avec 3,5 ticks de retard |

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720 ; une partie avec 6 bots par carte, puis
l'entraînement seul au Plateau télé ; captures avant/après côte à côte dans le dossier de travail `da3/cmp/`) :
barre « Le Mur · Départ dans N s », « LEQG » du studio entier, piscine éclairée, mur à cadre blanc, liseré vert autour
du trou, nom de la forme en haut du mur, aperçu en pointillés ; égalité avec feux d'artifice et gagnants remontés sur
le plateau (Docks, Temple) ; grue des Docks reculée, plus de bloc blanc, mur en chêne noir cadré de rouge ; nuages du
Temple en amas (teintés lavande au coucher du soleil), arches arrondies, mur rouge cadré d'or ; bilan avec l'ordre des
chutes, le meilleur nombre de murs passés et la vitesse la plus haute. **Entraînement seul** : « SAUTE ! » au bon
moment, **17 formes sur 17** en sautant pile au signal, avec 2 ticks de retard, et encore avec 3,5 ticks de retard ;
« Entraînement fini ! / 17 formes sur 17 ». Pas vérifiable sur le banc : les sons (signal, grondement), le ressenti
d'une vraie partie entre amis.

### Contre-vérification sceptique du Mur (2.16.0)

Relecture de tout le code du jeu (`PartieLeMur`, `Vagues`, `Collision`, `Paroi`, `Forme`, `Plateau`, `ReglagesLeMur`,
`LeMur`, réglages `jeux.lemur` dans `MiniJeuxSettings`) en cherchant ce qui casse : départs à chaque étape, `kill -9`,
deux parties, `/survie`, objets qui fuient, triche (sortir du plateau, vol, commandes), serveur qui rame, un seul
joueur, quinze joueurs, réglages abîmés, `leqg reload`, textes. Réparé (chaque réparation a son test) :

- **Se cacher sur le décor** : un joueur posé sur le décor hors du plateau (une lampe du studio, un gradin, atteint
  d'un super saut en se dirigeant en l'air) n'était **jamais éliminé** : le mur passait à côté, il restait en jeu
  jusqu'à la fin. Hors de la zone dégagée autour du plateau (5 blocs), un joueur posé (ou resté plus de 1,5 s en
  l'air) est maintenant tombé (`Plateau.horsDeLaZone`). Tests : `LeMurSceptiqueTest.laZoneAutourDuPlateau`,
  `aucunePlaceSureHorsDuPlateau` (chaque bloc où l'on peut se poser hors du plateau, sur les trois cartes, est hors de
  la zone) ; nouveau banc **L12** (avec le jar d'avant : le bot posé sur la lampe reste en jeu, mode aventure, en
  (-10,5 ; 100,67 ; -8,3)).
- **Partie coupée au temps avec des murs lents** : la durée maximale comptait 20 s par vague ; avec
  `vitesse-pourcent: 50` et `acceleration-pourcent: 0`, une vague dure bien plus (mur à sauter, sablier, deux murs à la
  suite) et la partie s'arrêtait au milieu. Elle est maintenant calculée vague par vague sur la vraie vitesse
  (`ReglagesLeMur.dureeMaxSec`). Test : `laDureeMaxTientAvecDesMursLents`.
- **Murs à sauter trop rapides** : avec `vitesse-pourcent` au-dessus de 120, un mur à sauter dépassait 3 blocs/s (le
  saut devient presque impossible) ; il ne dépasse plus jamais 3 blocs/s (`Vagues.vitesse`). Test :
  `unMurASauterResteLentAvecDesMursRapides`.
- **Une vague de trop pendant le suspense** : pendant qu'on attendait la chute du dernier poussé pour juger la manche,
  la vague suivante pouvait partir, et la fin disait « à la vague N+1 ». Plus de nouvelle vague quand la manche va être
  jugée (`Vagues.lancerLaSuivante`). Test : `pasDeVagueEnPlusQuandLaMancheSeJuge`.
- **Serveur qui rame, spectateurs arrivés en retard** : le mur était animé d'un seul mouvement de bout en bout ; si le
  serveur ralentissait, le mur vu par les joueurs prenait de l'avance sur le vrai mur, et qui arrivait en cours de
  route le voyait déjà arrivé au bout. Il est maintenant animé par morceaux de 20 ticks, recalés sur sa vraie place
  (`Vagues.segment`). Test : `lAnimationParMorceaux`.
- Textes : « L'étoile : passé » → « passée » (`Forme.feminin`, test `lesFormesFemininesSontAccordees`) ;
  « carte du TNT Run introuvable » dans le code du Mur → « carte du Mur introuvable » ; apostrophe de la consigne du
  saut. Docs : ADMIN (le décor n'est pas un abri ; mur à sauter plafonné), GUIDE-JOUEUR (pas la peine de se cacher sur
  le décor).

Vérifié sans rien trouver : objets du jeu (bonus) jamais en survie ; barre de boss et heure du jeu retirées à qui
repart pendant les résultats ; stats et meilleur score sans les joueurs partis ; forfait du dernier ; reprise devant
le mur (`resteDansLeMur`) jamais dans un bloc ; réglages bornés ; deux parties isolées (L9) ; `kill -9` (L8). Laissé
tel quel (mineur) : à l'entraînement, la forme reprise après une chute peut repartir alors que le mur suivant est déjà
proche.

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1194 tests, 0 échec (7 nouveaux : `LeMurSceptiqueTest`) |
| Python `scripts/tests` · `check-config.py` | 140 lancés (3 sautés), 1 échec attendu (`maj-publication.properties` encore en 2.15.0, exprès) · 71 OK |
| `lemur-banc.js L12` avec le jar d'avant (SHA-256 `bbb10ad00cc8…`) | échec : le bot posé sur la lampe reste en jeu |
| `lemur-banc.js tout` (jar SHA-256 `2f33345c80f7…`) | 515/519 : L1 62, L2 42, L3 24, L4 35/39, L5 75, L6 89 (15 bots), L7 46, L8 14, L9 43, L10 26, L11 25, L12 34 ; L4 : le bot a sauté trop tard devant la 17e forme (déjà vu avec la charge du banc : il saute exprès 2 ticks après le signal), puis l'entraînement attendait sa reprise ; **L4 rejoué deux fois : 39/39 et 39/39** |
| B1-B12 (`minijeux-banc.js tout`, serveur neuf, `jeux.essai.visible: true`, MiniJeuxTest) | 137/137 |
| LG1 (`lg1-preparation.js`, serveur neuf) | 55/55 |
| Mise à jour 2.15.0 → 2.16.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.15.0 publié) | 41/41, « Tout est en ordre ✔ » |
| Mise à jour **automatique** 2.15.0 → 2.16.0 (faux GitHub local) | 14/14, « Mise à jour automatique réussie : LEQG 2.15.0 → 2.16.0 » |

Pas vérifiable sur le banc : les sons ; le rendu des murs animés par morceaux au vrai client quand le serveur rame
(raisonné, pas mesuré) ; une vraie partie entre amis.

## Parkour et Dropper (2.17.0)

Jeu `parkour` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.parkour`), un seul jeu à deux modes (la carte décide) :
logique pure (`Physique` : la portée d'un saut de Minecraft au clavier — marche, course, saut, chute — ; `Trajectoire`
et `Traceur` : chaque saut d'un parcours et chaque chute d'un puits simulés avec cette physique ; `Plateforme`, `Zone`,
`Parcours`, `Niveau`, `Chute`, `Course` : classement, `Chrono` : ticks du jeu → centièmes, `Records`,
`ReglagesParkour`), `PartieParkour` (chrono par joueur, points de sauvegarde, retour au dernier point en tombant ou
loin du parcours, puits : eau = niveau suivant, contact = on recommence le puits ; objets « Retour au point » /
« Recommencer le niveau », « Recommencer », « Cacher / Montrer les autres » ; ni collision ni coups, transparents par
une équipe par joueur ou cachés ; fin quand tous sont arrivés, N secondes après le premier ou au temps limite ;
barres de boss, tableau, titres, sons, feux d'artifice, records perso et du QG, bilans, revanche, stats ;
`EcouteurParkour` : aucun dégât dans une arène du parkour), six cartes dessinées par le code (`DessinToits`,
`DessinJungle`, `DessinVolcan` ; `DessinTour`, `DessinMine`, `DessinCiel` ; communs : `Atelier`, `Paysage`, `Puits`,
`Chutes`, `CarteParkour`), choix et vote de la carte, réglages `minijeux.yml` `jeux.parkour`.

**Hors jeu** : `ParkourTest` (9 tests : portées du saut de Minecraft ; écart entre deux appuis ; chrono ; classement
d'une course ; records ; cartes ; réglages par défaut ; retour au point ; puits), `CartesParkourTest` (12 tests :
chaque état est un vrai bloc, aucun mur invisible ; **chaque saut faisable au clavier** et le début facile ; sections
de difficulté croissante ; **rien au-dessus des sauts** (on ne s'y cogne pas la tête) ; **aucun raccourci** ; le
décor ne sert pas d'appui ; points larges, retours dessus ; chaque appui dans le parcours ; même tracé à chaque
graine ; **chaque puits faisable**, les derniers demandent de viser ; **départ de chaque puits dégagé (40 graines)** ;
eau grande et éclairée), `TraceParkourTest`, `TracePuitsTest`, `ImagesParkourTest` (vues des cartes),
`MondesEtReglagesTest` (`jeux.parkour` livré = valeurs du code, réglages abîmés), `ConfigUpdatesTest`
(`minijeux.yml` 2.16.0 jamais modifié → remplacé ; empreinte 2.16.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/parkour-banc.js <port> <rcon> <dossier> <jar> tout` (serveur déjà allumé,
`--prod`, avec `MiniJeuxTest.jar` dans `plugins/` ; `LEQG_TEST_CACHE` défini pour le redémarrage de P6). Le banc lit
l'état d'un joueur par `mjtest parkour <joueur>` (mode, carte, étapes, arrivés, départ donné, fin, étape, chutes,
temps, ordre, points, chrono, caché, collision, invisible, record du QG) et les cibles par `mjtest parkour <joueur>
cibles` (le retour de chaque point au Parkour, le milieu de l'eau de chaque puits au Dropper) ; il fait avancer les
bots en les téléportant sur ces cibles (les sauts eux-mêmes sont vérifiés hors jeu, par la simulation). Il compare la
survie de chaque bot avant/après (inventaire, coffre de l'Ender, copie NBT).

| Scénario | Ce qui est vérifié |
|---|---|
| P1 (4 bots, les Toits du QG, fin 15 s après le premier) | consigne, barre « Parkour · Les Toits du QG · Départ dans N s », mode aventure, objets (Retour au point, Recommencer, Cacher les autres), pas de collision, transparents ; chrono au centième ; une chute → retour au départ, **sans dégâts** ; point passé (« ✔ Point 1/N ») ; posé loin du parcours → retour au point ; « Retour au point », « Recommencer » (chrono à zéro) ; cacher / montrer les autres ; arrivée, ordre, « Plus que 15 secondes » ; fin, une seule ligne « Parkour et Dropper : Pa1 gagne ! », classement, bilans, revanche ; stats `mj.parkour.*` (parties, victoires, arrivées, chutes, points, meilleur temps) ; salon propre (plus d'invisibilité, de barre ni d'objet du jeu), arène supprimée ; survie identique ; aucune erreur |
| P2 (4 bots, la Tour du QG) | puits réussi (dans l'eau) → niveau suivant (« Niveau 2/3 ») ; une paroi touchée → « Touché ! On recommence ce puits. », remonté en haut, aucun dégât ; sorti du puits → un essai raté ; tous arrivés : fin tout de suite, le premier gagne |
| P3 (seul, les six cartes) | « Seul : bats ton record ! » ; **chaque point de chaque parcours et le départ de chaque puits dégagés** (personne n'y est coincé) ; chaque carte finie ; « Arrivé en … ! Nouveau record du QG ! » ; la partie finit à l'arrivée ; record gardé même seul, aucune partie comptée ; « Ton record » au départ suivant |
| P4 (15 bots, le Volcan, fin 10 s) | quinze joueurs dans l'arène, départ ; temps d'un tick à quinze (2,2 ms au départ, 3,9 ms pendant la course) ; « Plus que 10 secondes » puis la fin ; arène supprimée |
| P5 (départs) | `/survie` pendant le compte à rebours de la file ; déconnexion en pleine course (« Pf3 abandonne. 2 joueurs en course. », en survie à la connexion, plus invisible) ; `/survie` en pleine course ; le dernier en course arrive et gagne ; `/survie` pendant les résultats ; survie intacte, coffres rendus |
| P6 | `kill -9` après `save-all` en pleine course (la Mine) : arène supprimée au redémarrage, coffres rendus à la connexion |
| P7 | deux parties en même temps (le Volcan, la Chute dans le ciel) et un `leqg reload` en pleine course : chacune finit proprement, chacune n'entend que la sienne |
| P8 (temps limite 60 s) | seul au Dropper : « Temps écoulé : niveau 1 sur 3. » et son titre ; à deux au Parkour : le plus avancé gagne ; bilan « Tu t'es arrêté au point … » |

**Résultats (2.17.0)** (jar SHA-256 `a597049a…`, Paper 26.3) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1219 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés) · 71 OK ; le seul échec est `test_notes_de_la_version_du_pom` : `plugin/maj-publication.properties` dit encore 2.16.0, exprès (il ne change qu'à la publication) |
| `parkour-banc.js` (premières séries) | P1 70/71 (le banc attendait la consigne sans le « LEQG » devant) ; P2-P8 402/403 : **le départ du 3e puits de la Mine était dans une touffe d'herbe** (posée par la colline avant le rebord ; on pouvait y tenir, mais pas propre) → plus d'herbe sur le rebord des puits, et un test JUnit sur 40 graines |
| `parkour-banc.js tout` (final, serveur neuf) | **474/474** : P1 70, P2 51, P3 143, P4 83, P5 27, P6 14, P7 40, P8 32 |
| B1-B12 (`minijeux-banc.js tout`, serveur neuf, `jeux.essai.visible: true`, MiniJeuxTest) | 135/137 en une série : les deux contrôles de B10 déjà connus pour être instables (mode sécurité : selon l'ordre, le noyau des coffres rend la survie du joueur avant qu'il soit expulsé) ; B10 seul rejoué : 5/6, 5/6 (ECONNRESET du bot expulsé), puis **6/6** ; rien du parkour ne tourne en mode sécurité |
| Mise à jour 2.16.0 → 2.17.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.16.0 publié `LEQG-2.16.0-e7dffac588c1.jar`) | 41/41 : `minijeux.yml` mis à jour tout seul, joueurs des mini-jeux ramenés en survie avec leurs affaires, `Tout est en ordre ✔` |
| Mise à jour **automatique** 2.16.0 → 2.17.0 (faux GitHub local : `derniere.json` + jar, serveur relancé comme Minestrator) | 14/14 : manifeste lu, jar téléchargé, « redémarrage dans 10 secondes pour mettre en place LEQG 2.17.0 », relance, `Mise à jour automatique réussie : LEQG 2.16.0 → 2.17.0`, `minijeux.yml mis à jour…` (`jeux.parkour`, ancienne copie dans `anciens/`), `Tout est en ordre ✔`, aucune erreur |

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720, pack de ressources refusé, partie seule ; captures
par un petit script xdotool + `import`, commandes vérifiées dans le journal du serveur et retapées au besoin) : pour
chaque carte, le départ (« C'est parti ! », barre « Point 0/4 · 0:01.30 » ou « Niveau 1/3 · 0:01.25 », tableau
« Temps restant », carte, « Chutes ») et deux vues de joueur (Parkour : au premier point, à mi-parcours ; Dropper : au
bord du puits, dans le 3e puits vu d'en haut), puis trois vues d'ensemble (nord-ouest, sud-est, du ciel). Vu : les Toits
du QG (immeubles éclairés, cheminées de brique, antennes, au coucher du soleil), la Jungle (troncs, plateformes de
bois, lianes, rivière), le Volcan (colonnes de basalte, chaînes, cratère, mer de lave), la Tour du QG (trois tours
blanches et vertes, cerisiers, puits vitrés), le Puits de la mine (colline, chevalements de bois, poutres, minerais),
la Chute dans le ciel (îles, nuages, arc-en-ciel, cadres de quartz). Les vues du ciel sont lointaines (distance
d'affichage 12). À revoir par le directeur artistique : les bannières des points de sauvegarde bouchent un peu la vue
quand on est dessus ; le Puits de la mine est sombre autour (heure du soir) ; l'intérieur des puits de la Tour.

Pas vérifiable sur le banc : les sons ; une vraie course au clavier entre amis (les sauts sont prouvés faisables par
la simulation de la physique du jeu, pas joués par un bot) ; la sensation du Dropper (viser en tombant).

### Retouches du directeur artistique du Parkour et Dropper (2.17.0)

Même branche `leqg46/parkour`, rien de publié ni poussé. Toutes les retouches faites, sauf le **coin de mur (neo)** :
un saut en courbe autour d'un mur ne se prouve pas avec notre simulation (portée en ligne droite) ; les autres sauts
« pro » sont là (saut de 4, saut sous plafond, échelle à contourner).

- **Dropper** : cinq puits de 126 blocs par carte (tracé propre à chaque puits, 6 à 10 obstacles dont une pièce à
  thème), rien de solide devant le départ (la vitre de la Tour bloquait), rien à moins de 10 blocs sous le rebord,
  repère lumineux autour du trou, « Niveau k/5 » avec le nom du puits et « Regarde en bas avant de sauter », les
  touches ignorées pendant les premiers blocs de chute ; Tour sans blanc sur blanc, Mine éclairée (glowstone autour des
  trous), Ciel à couronne de nuages et obstacles rose et jaune.
- **Parcours** : Toits (vrais toits, gouttières, plongeon, cordes à linge, grue, échafaudage, enseigne, château
  d'eau), Jungle (lianes, champignons, troncs couchés, branche basse, cascade, dense), Volcan (spirale autour du cône,
  dalles aux chaînes, cratère, fumées, lave, appuis éclairés, heure 12 000) ; 60 à 80 appuis, 6 ou 7 points ; points
  sans bannières (bougies, plaque d'or, bord lumineux, particules au-dessus du point suivant, visibles du seul joueur) ;
  podium à trois marches et balise à l'arrivée ; bords naturels.
- **Jeu** : textes (« avant le premier point », « sans chute »), une seule ligne pour soi et une pour les autres à
  l'arrivée, titre « 1er · 1:42.35 » (seul : le temps), trois salves de feux d'artifice **devant** le joueur (au vrai
  client, la fusée passait dans la caméra), barre « Point k/N » puis « Cap sur l'arrivée », tableau « 1. Ami · point
  2 » trié, « Essais ratés » au Dropper, sous-titre du compte à rebours « Parkour · La Jungle », objets donnés dès le
  compte à rebours, seul : fin en 4 s puis « Rejouer pour battre ton record ? » ; seul, la ligne de fin dit
  « Parkour et Dropper : X est arrivé en … » (avant : « Arrivé en … ! », la même chose que la ligne du joueur) ;
  `leqg minijeux records effacer <carte|tout>` (écrit sur le disque tout de suite).

Réparé en route : un raccourci 18→21 des Toits (point élargi), une chaîne de trappe au-dessus d'un saut, l'effacement
des records qui n'était écrit qu'à la sauvegarde suivante (`StatsService.sauverBientot`). Banc : la lecture d'un bloc
loin des joueurs se faisait dans un tronçon déchargé (« point 7 dégagé » faux : `forceload` le temps de lire) ; les
stats lues sur un serveur déjà utilisé attendaient une valeur déjà atteinte (attendre la valeur d'avant + 1).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1224 tests, 0 échec (dont `CartesParkourTest` : aucun raccourci, rien au-dessus des sauts, départ des puits dégagé, puits faisables ; `CompteursTest` : effacer une clé pour tous et sur le disque) |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés) · 71 OK ; seul échec voulu : `maj-publication.properties` encore en 2.16.0 |
| `parkour-banc.js tout` (premières séries) | 504/507 puis 503/507 : P1 regex (« Nouveau record du QG ! » d'un ancien passage), P3 point 7 des Toits (tronçon déchargé), P9 fichier (effacement pas encore écrit), puis stats lues trop tôt sur un serveur déjà utilisé ; tout réparé, P3+P9 181/181, P1+P2 125/125 |
| `parkour-banc.js tout` (final, jar `fbe836ef4ddf…`) | P2-P9 435/435 (P2 53, P3 159, P4 84, P5 28, P6 15, P7 41, P8 33, P9 22) ; P1 69/72 dans cette série (réglage laissé à 15 s par une série arrêtée à la main avant : banc, pas jeu), rejoué seul après remise du réglage : **72/72** ; total **507/507** |

Nouveau **P9** : compte à rebours (objets déjà en main, sous-titre « Parkour · La Jungle »), `records effacer` (carte
inconnue refusée, record retiré du fichier, une deuxième fois « Aucun record à effacer. »). P2 attend cinq puits et
« Niveau 2/5 » avec l'astuce, P3 la revanche seule et une fin courte.

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb, partie seule ; script de captures xdotool + `import`) : avant
(`captures2`) et après, pour les six cartes : compte à rebours, départ, point, mi-parcours, point de près, arrivée au
loin (Parkour) ou plongeoir, dans le puits, niveau 2 (Dropper), arrivée, feux, revanche, vues d'ensemble. Vu : Toits
(ville dense, grue jaune, cheminées, château d'eau), Jungle dense (départ sur un champignon, lianes, cascade), Volcan
(cône en spirale, fumées, mer de lave), Tour (cinq tours « QG »), Mine éclairée, Ciel (couronne de nuages, obstacles
rose et jaune) ; points : bougies et plaque d'or sur un bord lumineux ; « Niveau 1/5 · Le Hall · Regarde en bas avant
de sauter » ; « Arrivé ! · 0:46.90 · record du QG ! » avec les feux devant ; « Rejouer pour battre ton record ?
[Rejouer] ». Les vues d'ensemble lointaines sont dans le brouillard (distance d'affichage 12) : les vues hors jeu
(`ImagesParkourTest`) les remplacent.

Pas vérifiable sur le banc : les sons ; une vraie course au clavier (sauts prouvés par la simulation) ; la sensation
du Dropper (touches ignorées au début de la chute). **Avant de publier** : `leqg minijeux records effacer tout` sur le
serveur de test n'a pas d'effet chez le propriétaire (ses records sont les siens) ; rien à vider dans le dépôt.

### Contre-vérification sceptique du Parkour et Dropper (2.17.0)

Tout le code du jeu relu (`PartieParkour`, `Parcours`, `Niveau`, `Course`, `Records`, réglages, écouteur), puis
attaqué sur un serveur neuf (ports 30110/30111). Trouvé et réparé (chaque réparation a son contrôle ; le nouveau banc
**P10** passé avec le jar d'avant `fbe836ef…` : **39/42**, les trois défauts vus) :

- **« Cacher les autres » défait par n'importe quelle connexion au serveur** : le Loup-Garou remontre tous les joueurs
  cachés à chaque connexion (`Deguisements.visibilite`), et le Parkour ne recachait jamais (il ne cachait qu'une
  fois). Le choix du joueur est maintenant revérifié chaque seconde (`canSee`). P10b.
- **Flammes à l'écran après la lave du Volcan** : les dégâts étaient annulés, pas le feu (15 s de flammes après le
  retour au point). `retour()` éteint le joueur. P10c (avant : `Fire=271` après « Retour au point »).
- **Titre de fin faux en partie seule** quand un autre joueur était parti pendant le compte à rebours : le titre
  prenait la fiche du premier joueur trouvé (parfois celui qui était parti) → « Temps écoulé · Arrêté avant le premier
  point » à celui qui venait d'arriver. Maintenant la fiche de celui qui est resté (`seulCoureur`). P10d.
- « Plus que 1 seconde » → « Plus qu'une seconde » (`plusQue`, JUnit).

Vérifié sans défaut : un joueur parti **pendant les résultats** est bien revu ensuite par celui qui le cachait (Paper
oublie le « caché » à la déconnexion ; P10a gardé contre un retour en arrière) ; aucune lave ni feu de camp où l'on
reste sans être ramené (JUnit, 5 graines) ; le décor change avec la graine de chaque partie, et les contrôles « rien
au-dessus des sauts », « aucun décor où tenir debout près du parcours » et « chaque puits faisable » ne tournaient que
sur une graine : maintenant aussi sur **30 graines par carte** (`SceptiqueParkourTest`), tous justes ; réglages abîmés
(bornes, mode/carte inconnus : valeur sûre et avertissement) ; deux parties, reload, kill -9, 15 joueurs, `/survie` à
chaque étape (P4-P8, inchangés).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **1226 tests, 0 échec** (nouveaux : `SceptiqueParkourTest` — lave et feux, décor sur 30 graines, « plus qu'une seconde ») |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés) · 71 OK ; seul échec voulu : `maj-publication.properties` encore en 2.16.0 |
| `parkour-banc.js P10` avec le jar d'avant (`fbe836ef…`) | 39/42 : P10b, P10c, P10d échouent (les trois défauts) |
| `parkour-banc.js tout` (serveur neuf, jar `67cde623…`) | **549/549** : P1 72, P2 53, P3 159, P4 84, P5 28, P6 15, P7 41, P8 33, P9 22, P10 42 |
| B1-B12 (`minijeux-banc.js tout`, serveur neuf, `jeux.essai.visible: true`, MiniJeuxTest) | **137/137** |
| LG1 (`lg1-preparation.js`, serveur neuf) | **55/55** |
| Mise à jour 2.16.0 → 2.17.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.16.0 publié) | **41/41**, « Tout est en ordre ✔ » |
| Mise à jour automatique 2.16.0 → 2.17.0 (faux GitHub local, manifeste `derniere.json`, comme `maj-auto-banc.js` F) | **14/14** |

**Verdict : prêt à publier.** Pas vérifiable sur le banc (inchangé) : les sons, une vraie course au clavier (sauts
prouvés par la simulation), la sensation du Dropper.

## Manhunt (2.18.0)

Jeu `manhunt` du cadre des mini-jeux (`fr.leqg.minijeux.jeux.manhunt`), le seul joué dans **un monde entier** : un
trio jetable surface + Nether + End (`Arenes.creerTrio`, mondes liés par `fr.leqg.core.espace.MondesLies` : les
portails mènent toujours dans le trio de la partie, jamais dans la survie), supprimé à la fin, et un trio orphelin
(plantage) supprimé au démarrage. Logique pure (`Roles` : nombre de coureurs, volontaires d'abord ; `Issue` ; `Traqueur` :
la boussole vise le coureur le plus proche dans la même dimension, sinon le portail par lequel il est parti ;
`Morts` : phrases de mort ; `Spirale` et `RechercheDepart` : un bon paysage pour le départ ; `Camp` : le Camp du QG et
la cage des chasseurs ; `ReglagesManhunt`), `PartieManhunt` (rôles revus à l'entrée, avance des coureurs pendant que
les chasseurs attendent aveuglés dans leur cage, boussole, chasseurs qui réapparaissent à leur lit ou au camp, vies du
coureur, alertes « X entre dans le Nether / l'End », vrai dragon de l'End du trio, temps limite, place gardée 2 min à
un joueur déconnecté et retour à sa place à la reconnexion, barres de boss, tableau, bilans, stats), `EcouteurManhunt`,
`PorteManhunt` (pour le banc), réglages `minijeux.yml` `jeux.manhunt`.

**Hors jeu** : `ManhuntLogiqueTest` (11 tests : nombre de coureurs ; volontaires d'abord ; issues ; boussole : le plus
proche dans la même dimension, sinon par le portail ; cartes ; phrases de mort ; spirale ; camp et places ; portails
qui restent dans le trio ; durées), `MondesEtReglagesTest` (`jeux.manhunt` livré = valeurs du code, réglages abîmés),
`ConfigUpdatesTest` (`minijeux.yml` 2.17.0 jamais modifié → remplacé ; empreinte 2.17.0 dans `PublishedConfigs`).

**Sur un vrai serveur** : `tools/dev/bot/manhunt-banc.js <port> <rcon> <dossier> <jar> tout` (serveur déjà allumé,
`--prod`, avec `MiniJeuxTest.jar` dans `plugins/` ; `LEQG_TEST_CACHE` défini pour le redémarrage de M6). Le banc lit
l'état par `mjtest manhunt <joueur>` (carte, biome, camp, cage, coureurs, seul, dragon, End, absents, issue, rôle, vies,
dimension, morts, tués, lit, cible de la boussole, portails), pose de vrais portails sous les pieds d'un bot
(`mjtest manhunt <joueur> portail nether|end`), tue le vrai dragon d'un vrai coup (`… dragon`) et avance l'horloge de
la partie (`… avancer <s>`). Il compare la survie de chaque bot avant/après (inventaire, coffre de l'Ender, copie NBT,
progrès).

| Scénario | Ce qui est vérifié |
|---|---|
| M1 (2 bots) | rôles (un coureur, un chasseur), consigne, compte à rebours sans bouger ; avance : chasseur aveuglé dans sa cage, coureur libre ; cage ouverte ; boussole (« Coureur à environ N blocs ») ; coureur tué → « Les chasseurs gagnent », bilans ; trio supprimé du disque ; salon propre ; survie et progrès identiques ; stats `mj.manhunt.*` ; aucune erreur |
| M2 (3 bots) | chasseur tué par le coureur → réapparaît dans le trio ; vrai portail du Nether → **Nether de la partie** (jamais celui de la survie), alerte « X entre dans le Nether », boussole qui montre son portail, le chasseur le suit ; retour par le portail → surface de la partie ; portail de l'End → **End de la partie**, plateforme d'obsidienne ; vrai dragon tué → « Le coureur gagne » ; barre « Ender Dragon » vue dans l'End puis **plus là** de retour au salon et en survie ; stats du coureur (victoire, dragon, meilleur temps) |
| M3 | temps limite (horloge avancée) : « Le dragon a tenu : les chasseurs gagnent », victoire du chasseur comptée ; le Grand Nord |
| M4 | coureur déconnecté : il garde sa place (« absent »), reconnecté → **ramené à sa place** avec ses affaires ; absence trop longue → il abandonne ; le dernier coureur parti → forfait ; Terres brûlées |
| M5 | `/survie` au compte à rebours, pendant l'avance, en pleine partie, pendant les résultats ; un joueur parti pendant la préparation n'est jamais tiré coureur ; plus de barre du jeu en survie |
| M6 | `kill -9` en pleine partie (le coureur dans le Nether de la partie) : les trois mondes restés sur le disque sont supprimés au redémarrage, aucun chargé ; survie rendue à la connexion (copie NBT identique : aucun point d'entrée du Nether d'un monde supprimé), rien de la partie en survie |
| M7 | deux demandes en même temps : une seule partie et un seul trio ; une deuxième partie refusée tant que la première tourne ; `leqg reload` en pleine partie (elle continue telle quelle) ; arrêt par l'admin |
| M8 | seul : entraînement en coureur, dragon vaincu, rien de compté |
| M9 (8 bots dispersés) | TPS **19,6** ; mémoire 414 Mo → 631 Mo pendant la partie → 420 Mo après |
| M10 (15 bots dispersés) | TPS **18,8** ; mémoire 437 Mo → 688 Mo pendant → 722 Mo juste après (le ramasse-miettes n'est pas encore passé) |

Réparé au banc :

- **joueur déconnecté** : il gardait sa place, mais à la reconnexion `quitterLesParties`/`oublier` l'en sortaient ;
  maintenant un absent est ramené à sa place (8 ticks après son arrivée au salon, une fois le transfert fini) ;
- **coureur parti pendant la préparation** : il pouvait encore être tiré coureur (la partie commençait sans coureur
  présent) → les rôles sont revus à l'entrée dans l'arène (`revoirLesRoles`, `Partie.changerPlan`) ;
- **barre de boss** du jeu qui suivait en survie un joueur parti pendant les résultats → retirée à tout joueur hors du
  trio ;
- **`kill -9` dans le Nether de la partie** : la survie gardait le point d'entrée du Nether (vanilla
  `entered_nether_pos`) d'un monde supprimé → effacé au retour (`EntreeNether.rendre`) ;
- **barre « Ender Dragon »** (vue au vrai client) : le dragon tué, l'End de la partie supprimé juste après, la barre
  du dragon restait affichée au salon puis en survie (le jeu ne la retire qu'au tick suivant du combat) → retirée dès
  qu'on quitte l'End de la partie ; nouveau contrôle M2 (avec le jar d'avant : « FAIL M2 de retour en survie : plus de
  barre « Ender Dragon » »).

**Résultats (2.18.0)** (jar SHA-256 `c7b6aea1…`, Paper 26.3) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1239 tests, 0 échec |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés) · 71 OK ; le seul échec est `test_notes_de_la_version_du_pom` : `plugin/maj-publication.properties` dit encore 2.17.0, exprès (il ne change qu'à la publication) |
| `manhunt-banc.js tout` (serveur neuf) | **465/465** : M1 48, M2 52, M3 26, M4 50, M5 26, M6 16, M7 20, M8 19, M9 76, M10 132 ; puis M2 rejoué avec la barre du dragon réparée : **54/54** |
| B1-B12 (`minijeux-banc.js tout`, serveur neuf, `jeux.essai.visible: true`, MiniJeuxTest) | **137/137** (jar avant la réparation de la barre du dragon), puis **137/137** avec le jar final |
| Mise à jour 2.17.0 → 2.18.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.17.0 publié `LEQG-2.17.0-67cde6235631.jar`) | **41/41** (avec le jar d'avant la réparation de la barre puis avec le jar final) : `minijeux.yml` mis à jour tout seul, joueurs des mini-jeux ramenés en survie avec leurs affaires, `Tout est en ordre ✔` |
| Mise à jour **automatique** 2.17.0 → 2.18.0 (faux GitHub local : `derniere.json` + jar, serveur relancé comme Minestrator) | **14/14** (deux fois, jar final compris) : manifeste lu, jar téléchargé, « redémarrage dans 10 secondes pour mettre en place LEQG 2.18.0 », relance, `Mise à jour automatique réussie : LEQG 2.17.0 → 2.18.0`, `minijeux.yml mis à jour…` (`jeux.manhunt`, ancienne copie dans `anciens/`), `Tout est en ordre ✔`, aucune erreur |

Aucun module n'est retiré ni renommé : la 2.18.0 peut être publiée en `auto=true`.

**Au vrai client** (26.3 + Fabric, `lang:fr_fr`, Xvfb 1280 × 720, pack de ressources refusé, le vrai client en
chasseur contre un bot coureur ; captures par un petit script xdotool + `import`) : compte à rebours dans la cage
(« 10 », « Manhunt · Les Plaines du QG », « Tu es chasseur. Attrape Coureur avant qu'il tue le dragon… ») ; l'avance,
aveuglé dans la cage (barre « La cage s'ouvre dans 23 s », tableau « Avance : 23 s ») ; la boussole en main (« ➜
Coureur tout près », barre « Attrape le coureur ! Plus que 1:29:52 ») ; le Camp du QG vu d'en haut et de près (Plaines,
Montagnes : dalle de pierre, lanternes, bannières, établi, four) ; le Nether de la partie par un vrai portail ; l'End
de la partie (piliers, plateforme) avec la barre « Ender Dragon » et « Dragon : 100 % » au tableau ; « Le coureur gagne
! / Le dragon est mort en 1:12 », « Ta partie (chasseur) : aucune mort. » ; retour au salon **sans** la barre du dragon
(elle y restait avant la réparation). Note pour le banc : un `tp` par RCON vers un autre monde en mode spectateur laisse
le vrai client sur un écran bleu nuit (rien d'affiché) ; par un vrai portail, ou en survie, tout s'affiche.

Pas vérifiable sur le banc : une vraie chasse entre amis (vitesse, ruses, ponts de blocs, combat) ; le combat contre le
dragon au clavier (le banc le tue d'un coup) ; les sons ; la durée réelle d'une partie (le temps limite est vérifié en
avançant l'horloge). Pas de radio d'équipe pour les coureurs (le talkie-walkie de la survie n'est pas dans le jeu) :
ils se parlent au vocal de proximité.

### Retouches du directeur artistique du Manhunt (2.18.0)

Toutes les retouches demandées (A1-A4, B5-B10, C11-C16, D17-D23 ; E : rien, c'est du vanilla), sauf deux choix
assumés : l'attente de 3 à 5 s avant de réapparaître (C14, « en option ») n'est pas ajoutée (la boussole est déjà
aimantée à la réapparition, le rythme reste celui du Manhunt classique) ; aux Plaines, on ne cherche pas de village
(`locate` fige le serveur) : la description ne promet plus de villages. A2 (l'horloge du trio ne bouge jamais celle de
la survie) est laissé au sceptique, comme demandé : le jeu ne règle aucune heure (`setTime` jamais appelé par le Manhunt).

- **Jeu** : bon nombre de coureurs après une mort (« Plus aucun coureur en course », A1) ; plus de poteau sur la place
  du coureur n° 1 (portail au sud, A3) ; **pseudos cachés** dès l'arrivée au camp jusqu'à l'ouverture de la cage (A4,
  équipes `mh_coureurs` bleu clair / `mh_chasseurs` rouge sur le tableau de chaque joueur, aussi dans Tab : D23) ;
  compte à rebours des chasseurs (titres à 20, 15, 10 puis 5…1, tic-tac, battement de cœur) et « Fuis ! N s d'avance »
  pour les coureurs (C11) ; titre et son pour les chasseurs quand un coureur entre dans le Nether ou l'End, « Le
  dragon t'attend » pour le coureur (C12) ; résultats 15 s (12 s seul), feux d'artifice pendant les résultats (ils
  partaient au nettoyage, donc jamais vus : `Cycle.changerFin`, `Jeu.dureeFinMs`), « Victoire ! / Défaite. », temps
  de course du coureur, meilleur chasseur (C13) ; boussole réaimantée à la réapparition (et +2 / +10 ticks, C14) ;
  direction en mots (« au nord-est, à environ 150 blocs, en dessous », `Traqueur.ou`, C15) ; barre de boss figée sur
  le verdict pendant les résultats (C16).
- **Camp** : bannières du mât au-dessus de la cage (B5) ; étiquettes « Camp du QG » (en haut du mât) et « Cage des
  chasseurs » séparées (B6) ; **balise** au centre (pyramide de fer, rayon teinté par le verre magenta, protégée :
  casse, explosions, pistons, clic droit) et mât de 11 blocs avec drapeau de laine (B7) ; **rose des vents** (bras
  rouge au nord, lettres N, S, E, O à plat, blanches) (B8) ; talus en pente douce taillé dans le terrain et revêtu de
  ses propres blocs (herbe, sable, neige…), fondations habillées (B9, `PartieManhunt.terrasser`) ; descriptions des
  cartes qui disent vrai, Terres brûlées sans savane (sauf en secours) (B10, `CarteManhunt.secours`).
- **Textes et menus** : « Entraînement · seul » au tableau (D17) ; « la Surface » partout (D18) ; menu des cibles :
  le pseudo seul, la dimension, la direction et la distance (D19) ; infobulle du jeu : « Un monde tout neuf à chaque
  partie », « Durée : environ 1 h (90 min au plus) », « Mieux à 3 à 8 joueurs » (`TypeDeJeu.infos`, D20) ; rappel
  dans le chat en entrant dans la file (« Tu veux être coureur ? … [clique ici] »), bottes en diamant « ✔ Tu te proposes
  comme coureur » une fois choisies (D21) ; icône : tête de dragon (D22).

Trouvé et réparé au vrai client pendant la vérification : la lettre N (rouge) se perdait sur le plancher → blanche ;
les couleurs des équipes n'arrivaient qu'au départ (pseudos blancs pendant le compte à rebours) → dès l'arrivée au
camp, et pseudos cachés dès ce moment (le banc avait vu un pseudo visible 250 ms au tout début de l'avance).

**Résultats** (jar final SHA-256 `5aa9c984…`) :

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | 1242 tests, 0 échec (nouveaux : `directionEnMots`, `campLisible`, `paysagesDeSecours`) |
| `manhunt-banc.js tout` (serveur neuf) | jar intermédiaire : 485/486 (pseudo encore visible au tout début de l'avance, avant le premier tour du jeu) ; jar final : **486/486** : M1 60, M2 60, M3 26, M4 50, M5 26, M6 16, M7 20, M8 20, M9 76, M10 132 |
| B1-B12 (`minijeux-banc.js tout`, serveur neuf, `jeux.essai.visible: true`, MiniJeuxTest ; le cadre a changé : `Cycle.changerFin`, `TypeDeJeu.infos`, menu) | **137/137** (un premier essai sur le serveur du vrai client : 107/137, faux échecs « aucun coffre » dus au coffre en attente du client parti des mini-jeux, comportement voulu) |

Nouveaux contrôles du banc : équipes et couleurs, pseudos cachés puis visibles, balise incassable, titres du compte à
rebours, « Fuis ! », « Plus aucun coureur en course » au bon moment, bilan Victoire/Défaite et meilleur chasseur, barre
de fin, boussole aimantée juste après la réapparition, titres « Nether ! » et « L'End ! », résultats d'au moins 12 s,
« Entraînement » au tableau en solo (`mjtest tableau <joueur>`).

**Au vrai client** (avant : captures du directeur artistique ; après : `scratchpad/manhunt/r/cap/`) : menu (tête de
dragon, infobulle, bottes en diamant), chat de la file ; départ en coureur au Grand Nord (portail, lettre S,
« Fuis ! 15 s d'avance », cage vue de dehors : aucun pseudo pendant l'avance, puis pseudos rouges « Les chasseurs sont
lâchés ! ») ; départ en chasseur aux Terres brûlées (désert, pas de savane ; aveuglé, « Attends… / La cage s'ouvre dans
25 s ») ; boussole « ➜ Ami1 tout près » ; rose des vents vue d'en haut (O et E lisibles depuis le centre), rayon de la
balise et drapeau vus de 45 blocs au-dessus de la forêt ; talus : Grand Nord (terrasses enneigées), Terres brûlées
(sable), Plaines (herbe) ; fin en chasseur (« Les chasseurs gagnent ! », feux d'artifice, barre « Victoire des
chasseurs · bravo ! », « Victoire ! ») et en coureur (« perdu, cette fois », « Défaite. … attrapé au bout de 0:59 ») ;
« Entraînement · seul ». Pas vu au vrai client : les titres Nether/End des chasseurs (vus au banc), le menu des cibles
(il faut deux coureurs vivants, donc six joueurs : ni au vrai client ni au banc), la balise de nuit, le meilleur
chasseur (aucun coureur tué par un chasseur pendant la vérification ; vu au banc).

### Contre-vérification sceptique du Manhunt (2.18.0)

Tout le code du jeu relu (`PartieManhunt`, `EcouteurManhunt`, `RechercheDepart`, `Traqueur`, `Roles`, `Issue`,
`Morts`, réglages) et ce qu'il a changé au cadre (`MondesLies`, `GardeEspaces`, `Arenes.creerTrio`, `ReglesMonde`,
`Partie`, `MiniJeuxModule`, `EntreeNether`), puis attaqué sur un serveur neuf (ports 30201/30202, vocal 30210).
Trouvé et réparé (chaque réparation a son contrôle ; le nouveau banc **M11** passé avec le jar d'avant `5aa9c984…` :
**39/44**, les trois défauts vus) :

- **Chasseur arrivé le premier dans l'End : pas de plateforme**, il tombait dans le vide (le jeu ne posait la
  plateforme d'obsidienne que pour les coureurs ; Minecraft ne la pose pas pour l'End d'un trio). Maintenant pour tout
  participant actif (`PartieManhunt.portail`). M11.
- **Totem d'immortalité inutile** : le cadre élimine dès qu'un coup est mortel, avant que Minecraft ne regarde le
  totem (avant : « Mk2 est tombé de trop haut », partie perdue, totem en main). Nouveau crochet
  `Jeu.totemPossible` (non par défaut : aucun autre jeu ne change), le Manhunt laisse faire Minecraft quand un totem est
  en main, sauf contre le vide, `/kill` et la bordure (`Morts.totemSauve`, JUnit). M11 : totem consommé, aucune vie
  perdue, pas de message de mort ; sans totem, la mort compte.
- **Boussole des chasseurs rangée dans un coffre par une touche 1-9 (ou F)** : seule la case cliquée et le curseur
  étaient regardés. Maintenant aussi l'objet de la case de la barre visée (`getHotbarButton`) et la main secondaire.
  M11 (avant : la boussole dans le coffre, plus dans le sac).
- Par prudence (pas un défaut vu : Paper ramène déjà l'arrivée dans la bordure) : la sortie d'un portail du Nether
  est ramenée à 16 blocs au moins de la bordure du monde d'arrivée (la bordure du Nether × 8 = 6 752 dépasse celle de
  la Surface, 6 500 ; la bordure élimine) : `MondesLies.dansLaBordure` (JUnit), M11 (sortie à x = 833 du Nether →
  x = 6 489,5 sur la Surface, coureur toujours en course).

Vérifié sans défaut : **l'horloge du trio ne touche jamais celle de la survie** (A2 du directeur artistique) : mesuré
avec `mjtest temps` (nouvelle sous-commande de MiniJeuxTest : l'heure de chaque monde chargé) : l'heure est propre à
chaque monde (`setTime(0)` du trio laisse la survie et le salon à leur heure ; la survie avance de ~40 ticks en 2 s
pendant une partie) ; on ne peut ni dormir ni changer de point de réapparition aux mini-jeux (`GardeEspaces.onBed`,
`onSetSpawn`) : aucune nuit sautée possible depuis le trio. Un **fort de l'End existe** dans le monde de la partie
(`locate structure minecraft:stronghold`, M11 : la partie est gagnable). **Partie arrêtée pendant sa préparation**
(recherche du départ en arrière-plan) : rien ne reste, ni monde chargé ni dossier 30 s après, tout le monde au salon,
aucune erreur (M11). **Coureur déconnecté puis partie arrêtée** : à sa reconnexion, il retrouve sa survie à l'identique
(M11). Coffre de l'Ender fermé, progrès, stats et recettes annulés, squaremap ne rend que les mondes de survie
(`world-settings` par défaut `enabled: false`), feux d'artifice sans danger (dégâts coupés pendant les résultats),
réglages abîmés (`MondesEtReglagesTest`), une seule partie à la fois, `kill -9`, reload, `/survie` à chaque étape,
15 joueurs (M1-M10, inchangés).

| Banc | Résultat |
|---|---|
| JUnit (`mvn -o package`) | **1244 tests, 0 échec** (nouveaux : `portailRameneDansLaBordure`, `totem`) |
| Python `scripts/tests` · `check-config.py` | 139/140 (3 sautés) · 71 OK ; seul échec voulu : `maj-publication.properties` encore en 2.17.0 |
| `manhunt-banc.js M11` avec le jar d'avant (`5aa9c984…`) | 39/44 : plateforme de l'End, totem (2), boussole (2) |
| `manhunt-banc.js tout` (serveur neuf ; jar des réparations, le jar final n'a de plus que la ligne des notes de version) | **530/530** : M1 60, M2 60, M3 26, M4 50, M5 26, M6 16, M7 20, M8 20, M9 76 (TPS 19,7), M10 132 (TPS 19,3), M11 44 |
| B1-B12 (`minijeux-banc.js tout`, serveur neuf, `jeux.essai.visible: true`, MiniJeuxTest, jar final `10961689…`) | 136/137 en série : B10 « le joueur est expulsé » (le bot voit une connexion coupée, `ECONNRESET`, au lieu du message d'expulsion : instable connu) ; B10 seul : 6/6 puis 5/6 (même cause) |
| LG1 (`lg1-preparation.js`, serveur neuf, jar final) | **55/55** |
| Mise à jour 2.17.0 → 2.18.0 sur place selon le guide (`maj-a-chaud.js`, `YML=minijeux.yml`, `LEQG_MAJ_AUTO=1`, jar 2.17.0 publié `67cde6235631`, jar final) | **41/41**, « Tout est en ordre ✔ » |
| Mise à jour automatique 2.17.0 → 2.18.0 (faux GitHub local, manifeste `derniere.json`, jar final) | **14/14** |

**Verdict : prêt à publier.** Aucun module retiré ni renommé : `auto=true` possible. Pas vérifiable sur le banc
(inchangé) : les sons, le menu des cibles à deux coureurs vivants au vrai client, la balise de nuit, une vraie partie
d'une heure jusqu'au dragon avec de vrais joueurs (le dragon est tué au banc par `mjtest manhunt <joueur> dragon`).
