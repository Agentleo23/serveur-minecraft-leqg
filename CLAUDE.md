# CLAUDE.md — reprendre le projet LEQG

Ce fichier est lu automatiquement par Claude Code au début de chaque session. Il dit **ce qu'est le projet, ce que
le propriétaire a décidé, où on en est et comment travailler**. Mets-le à jour à chaque étape importante (section
« Journal » en bas) : le propriétaire peut changer de session à tout moment, et la session suivante ne sait que ce qui
est écrit ici et dans le dépôt.

> **NOUVELLE SESSION ? Lis d'abord [`docs/dev/REPRISE.md`](docs/dev/REPRISE.md)** : état exact au 30/11/2026
> (2.2.1 publiée, 2.3.0 BedWars + Build Battle en cours, travail sauvé dans `wip/leqg-2.3.0-en-cours.bundle`) et
> la suite à faire. Certaines lignes plus bas (§ 2 : « 33 % », « Conception faite, rien n'est codé ») sont dépassées :
> le journal (§ 8) et REPRISE.md font foi.

---

## 1. Le projet en bref

- **Pour qui** : une communauté Discord française, **LEQG** (prononcé « le QG » : le serveur est leur QG), 5 à 6 amis.
  Le propriétaire n'est **pas développeur** : il suit des guides pas à pas, en français, et veut que tout marche du
  premier coup (« teste tout »). Il écrit vite, souvent depuis son téléphone : réponds-lui en français, simplement,
  et préviens-le quand quelque chose est fini.
- **Quoi** : un serveur **Minecraft Java 26.3**, Paper 26.3 (dernier build ; testé 263 et 264), Java 25, avec notre
  plugin **LEQG** (`plugin/`), Simple Voice Chat **2.6.27** (vocal de proximité) et GravesX **2026.4.9.3** (tombes).
  Les joueurs installent le pack `dist/LEQG-client.mrpack` (Minecraft 26.3 + Fabric + Simple Voice Chat) : aucun autre
  mod.
- **Hébergement choisi** : **Minestrator**, offre **MyBox 8** (8 Go, ≈ 13,99 €/mois, abonnement mensuel qui se
  renouvelle tout seul). Le propriétaire installe tout à la main dans le panneau web (onglets Console, Fichiers,
  Versions, Accès avec ports dédiés, Sauvegardes/SmartBackup, Paramètres). Guide : `docs/DEPLOIEMENT-MINESTRATOR.md`.
  Un guide Jelastic (Docker, image itzg) existe aussi (`docs/DEPLOIEMENT-JELASTIC.md`), en alternative.
- **Éditions** :
  - **« La Brume »** (histoire, chunks à débloquer par des offrandes, chapitres, PNJ, quêtes) : **abandonnée** le
    28/11/2026 par le propriétaire (« c'est stylé, mais moins marrant entre potes »). Archivée dans l'historique git :
    commit **`7af751c`** (dernier état complet et vérifié de La Brume, pack `dist/leqg-server-pack.zip` SHA-1
    `cebaa10b…` publié au commit `19f5ccd`).
  - **« LEQG — Survie »** (en cours, voir § 2) : une survie normale et simple, dans un monde plus beau et plein de
    choses à explorer, avec les outils du QG.

## 2. Feuille de route (décidée avec le propriétaire le 28/11/2026)

### Phase 1 — LEQG Survie (EN COURS)
**On garde** : le chat écrit de proximité (`!` ou `/g` pour tout le monde, filtre d'insultes, mute), le vocal de
proximité Simple Voice Chat et le **talkie-walkie** (radio, fréquences), **tout le système admin** (mode écoute
`/ecoute` annoncé aux joueurs, modération, `leqg diag/info/reload/save/debug`, sauvegarde auto, mode sécurité,
mise à jour automatique des fichiers de réglages, message d'au revoir en français, ligne du pack), les tombes,
l'identité LEQG (nom, icône, MOTD, textes en français).

**On enlève** : toute l'histoire (modules `progression`, `brume`, `monde` du plugin : Cœur, offrandes, Lueurs,
chapitres, Sanctuaire, Brume, Gardiens/PNJ, quêtes, marchand, Coffres de Brume, Pages d'Aldric, Nuits de Brume,
Hall des héros). Nether et End ouverts dès le début, comme en vanilla.

**On ajoute** :
- Module plugin **`survie`** : tableau à droite par joueur (coordonnées, direction en français, biome — nom traduit
  pour les biomes vanilla, nom lisible pour ceux des datapacks —, numéro du jour, joueurs en ligne), `/hud` pour le
  masquer (mémorisé), en-tête/pied de la liste des joueurs (Tab) aux couleurs LEQG, message de bienvenue (premier
  passage + « bon retour »), règle `playersSleepingPercentage` à 33 %. Version du plugin : **2.0.0**.
- Datapacks de génération (côté serveur, clients vanilla OK), à mettre dans `world/datapacks/` **avant la création
  du monde**, **trois seulement** (décision du propriétaire, 28/11/2026) : **Tectonic 3.0.29** (datapack, MIT,
  relief), **Dungeons and Taverns 6.2.0** (donjons, tavernes ; « All Rights Reserved » : jamais dans le dépôt) et
  **Towns and Towers 26.3-datapack** (villages, tours ; CC BY-NC-ND). Biomes et End vanilla. Liens et SHA-1 dans
  le guide Minestrator. Le propriétaire les télécharge lui-même sur Modrinth.
  **Interdit : tout ce qui vient de Stardust Labs** (Terralith, Structory, Nullscape, et Terratonic qui exige
  Terralith) : leur licence interdit tout usage dans « un projet d'IA » (« configure, test, debug… any artificial
  intelligence »). Ne jamais les proposer, les télécharger ni les tester. Incendium (Stardust aussi) : exclu.
- Plugins : **Chunky** 1.5.66 (pré-génération du monde), **squaremap** 1.4.4 pour Paper 26.3 (carte web, sur un
  2e port dédié Minestrator).
- **Choix du propriétaire** : **PvP activé** (défaut vanilla), **Phantoms gardés** (ne pas toucher `doInsomnia`),
  **carte web : oui**. Après le premier soir (28/11) : **vocal à 25 blocs, chuchotement à 4 blocs** (Simple Voice
  Chat : `max_voice_distance=25.0`, `whisper_distance=4.0` ; d'abord demandé 16, puis 25 ; le chat écrit reste à
  48 blocs) et **talkie-walkie très simple, utilisable dès le début** : 1 bâton posé sur 1 planche de n'importe quel
  bois (grille 2×2) → version 2.0.1, avec aussi **la nuit seulement si tout le monde dort** (`survie.yml`
  `sommeil.pourcentage: 100`, comme dans Minecraft de base ; 33 % ne leur plaisait pas). Ensuite (2.1.0) : **un vrai talkie-walkie en 3D** (pack de ressources LEQG
  proposé à la connexion, repli sur le cristal d'écho si refusé) et **des sons de vraie radio** (plus de « ding ding »
  de note_block : clic à l'appui, grésillement « kshhh » au début et à la fin des messages, joué dans le vocal).
  Les progrès (advancements) : le propriétaire dit ne pas les voir chez lui (gamerule `show_advancement_messages`
  vraie), non reproduit sur le banc (fenêtre, chat et menu L corrects) ; il a demandé de laisser tomber.

Travail lancé (session du 28/11/2026) : un workflow construit deux branches **locales** `leqg11/survie` (plugin) et
`leqg11/monde` (datapacks, Chunky, squaremap, `server/pack`, `build-pack.sh`), chacune contre-vérifiée puis réparée
si besoin. **Les branches locales et les worktrees disparaissent si le conteneur est recyclé** : seule la branche
poussée (§ 4) survit. Si tu reprends et que ces branches n'existent pas, refais la phase 1 à partir de ce plan.
Ensuite : fusionner, réécrire les docs utilisateur (guide Minestrator : monde neuf, datapacks, Chunky, squaremap ;
`ADMIN.md`, `GUIDE-JOUEUR.md`, `README.md`, `CONCEPT.md`, page de présentation), vérifier à la lettre sur un serveur
qui imite Minestrator avec un vrai client, reconstruire et publier le pack, prévenir le propriétaire.

### Phase 2 — mini-jeux (APRÈS la phase 1, en arrière-plan)
Demande du propriétaire : une commande (du genre `/qg minijeux`) emmène le joueur dans **un autre monde du même
serveur** avec plein de **petits mini-jeux connus** (Build Battle, BedWars, et d'autres classiques type Hypixel),
**entre amis**, puis le ramène en survie. Exigence absolue : **ne jamais interférer avec la survie en cours**.
- Avant de partir : sauvegarder **sur disque** tout l'état de survie du joueur (inventaire, armure, main secondaire,
  **coffre de l'Ender** — partagé entre mondes en vanilla —, XP, vie, faim, saturation, effets, position, mode de
  jeu, feu/chute…) ; au retour, tout restaurer à l'identique ; même après une **déconnexion ou un plantage** pendant
  un mini-jeu, le joueur revient en survie avec ses affaires.
- Dans les mini-jeux : pas de tombes GravesX, pas de progrès (advancements) de survie (Paper :
  `PlayerAdvancementCriterionGrantEvent` annulable), pas d'objets de survie qui passent d'un monde à l'autre.
- Chaque mini-jeu testé à fond (bots + vrai client), puis livré par une **simple mise à jour du plugin**, sans
  toucher au monde de survie. Le propriétaire installe la mise à jour lui-même (remplacer `LEQG.jar`, guide § 12).
- **Conception faite (rien n'est encore codé)** : lis [`docs/dev/MINIJEUX.md`](docs/dev/MINIJEUX.md) (résumé en
  français, plan de livraison 2.1.0 → 2.5.0, question ouverte Build Battle/BedWars) et ses deux rapports complets
  `docs/dev/minijeux/recherche-plugins.md` et `docs/dev/minijeux/architecture.md`. En bref : le coffre de survie
  vit dans le noyau (`fr.leqg.core.espace`), aucun plugin existant n'isole assez bien la survie, les petits jeux
  sont écrits dans LEQG avec des arènes générées par le code. **Présenter le plan au propriétaire avant de coder.**
- À intégrer dès la phase 1 si possible (sinon au début de la phase 2) : le module `survie` ne dessine son tableau
  que pour les joueurs en survie ; squaremap ne rend que les mondes de survie.

## 3. Règles de travail

- **Tout tester avant de livrer** : tests unitaires, puis banc en jeu (bots), puis un vrai client 26.3 quand un
  affichage est en jeu ; pour une procédure d'installation, la rejouer **à la lettre**. Ne jamais publier un pack non
  vérifié : le propriétaire l'installe tel quel.
- Textes joueurs/admin **en français**, naturels, accords corrects (jamais « (s) » : `TextUtil.count/plural`),
  tutoiement, style MiniMessage existant.
- Transparence : le **vocal n'est jamais enregistré** ; le chat écrit reste dans le journal du serveur ; le mode écoute
  de l'admin est annoncé aux joueurs. Ne jamais changer ça sans le dire au propriétaire.
- Git : travailler et pousser **uniquement** sur la branche `claude/peaceful-wright-kgx9pd` (c'est aussi la branche
  par défaut du dépôt public `Agentleo23/serveur-minecraft-leqg`) ; `git push -u origin claude/peaceful-wright-kgx9pd`,
  réessayer jusqu'à 4 fois en cas d'erreur réseau. **Pas de pull request** sauf demande. Pas de secrets dans le dépôt.
  Ne jamais mettre de nom ou d'identifiant de modèle dans le code, les docs ou les commits. Messages de commit en
  français, terminés par les deux lignes d'attribution demandées par la session.
- Ne jamais partager l'adresse e-mail du propriétaire avec un service extérieur.
- Le dépôt doit rester **public** : les guides donnent des liens de téléchargement « raw » vers `HEAD`.

- **À chaque publication, donner au propriétaire les liens d'installation** (demande du 01/12) : le pack serveur
  <https://github.com/Agentleo23/serveur-minecraft-leqg/raw/claude/peaceful-wright-kgx9pd/dist/leqg-server-pack.zip>
  et la section du guide pour cette version (lien vers `DEPLOIEMENT-MINESTRATOR.md` § 14).

## 4. Carte du dépôt

| Chemin | Contenu |
|---|---|
| `plugin/` | Plugin Paper LEQG (Java 25, Maven). `fr.leqg.core` (commandes admin, diag, fichiers de réglages, état `data.yml`, mode sécurité), `fr.leqg.social` (chat de proximité, filtre, mute, écoute ; `social.voice` : Simple Voice Chat, talkie-walkie). Avant la phase 1 : aussi `progression`, `brume`, `monde` (histoire). |
| `server/pack/` | Ce que le pack serveur ajoute au serveur : réglages GravesX (`aa-leqg.yml`, français), Simple Voice Chat, icône, scripts de sauvegarde Docker. |
| `server/leqg.env`, `server/docker-compose.yml` | Hébergement Docker/Jelastic (image `itzg/minecraft-server:2026.11.1-java25`). |
| `scripts/` | `build-pack.sh` (construit `dist/leqg-server-pack.zip`, avec la ligne « Pack construit le … depuis le commit … »), `build-mrpack.py` (pack joueur), `compare-packs.py`, `check-config.py`, tests Python (`scripts/tests`). |
| `dist/` | Ce que l'on télécharge : `leqg-server-pack.zip` (serveur), `LEQG-client.mrpack` (joueurs) et `ressources/leqg-ressources-<12 premiers caractères du SHA-1>.zip` (pack de ressources LEQG : talkie-walkie en 3D ; nom tiré du contenu pour que le lien raw ne soit jamais périmé ; source dans `client/ressources/`, dessiné par `tools/ressources/dessiner_talkie.py`, construit par `scripts/build-ressources.py` ; l'URL et le SHA-1 par défaut sont dans le plugin et `config.yml`, un test vérifie qu'ils correspondent). |
| `tools/dev/` | Banc de test : `start-test-server.sh`, `stop-test-server.sh`, `rcon.py`, bots mineflayer `tools/dev/bot/*.js`. `tools/dev/discord/` : client de référence du protocole Discord (`client.js`, à reprendre dans le bot), vecteurs communs, faux bot (bancs D). |
| `docs/` | `DEPLOIEMENT-MINESTRATOR.md` (guide d'installation choisi), `DEPLOIEMENT-JELASTIC.md`, `ADMIN.md` (guide de l'admin), `GUIDE-JOUEUR.md`, `CONCEPT.md`, `REGLEMENT.md`, `dev/SPEC.md`, `dev/TESTING.md` (tout le banc de test, en détail). |

## 5. Construire, tester, publier

**Construire et tests hors jeu**
```bash
export JAVA_HOME=/opt/jdk25 PATH=/opt/jdk25/bin:$PATH
cd plugin && mvn -q -o package            # plugin + tests JUnit (sans -o la première fois sur une machine neuve)
python3 -m unittest discover -s scripts/tests
python3 scripts/check-config.py
```

**Banc de test** (détails : `docs/dev/TESTING.md`). Les caches de la session précédente étaient dans le dossier
temporaire de la session et **n'existent plus** dans une nouvelle session : recrée un dossier `LEQG_TEST_CACHE` avec
- `paper.jar` : Paper 26.3, par exemple le build 264 (`curl -s https://fill.papermc.io/v3/projects/paper/versions/26.3/builds/264`
  → `downloads["server:default"].url`, vérifier le SHA-256 donné) ;
- `plugins/` : `voicechat-bukkit-2.6.27.jar` et `GravesX-2026.4.9.3.jar` (liens Modrinth exacts dans
  `docs/DEPLOIEMENT-MINESTRATOR.md`) ;
- `testplugins/` : ViaVersion et ViaBackwards compatibles 26.3 (pour les bots, qui parlent le protocole 1.20.4) ;
- `libraries/` et `mojang-cache/` : facultatifs (copiés d'un premier démarrage pour aller plus vite).

Puis `cd tools/dev/bot && npm install`, et :
```bash
LEQG_TEST_CACHE=<cache> tools/dev/start-test-server.sh <dossier> 25681 25781 plugin/target/LEQG-*.jar --fresh --prod
python3 tools/dev/rcon.py --port 25781 --password test "leqg diag"
tools/dev/stop-test-server.sh <dossier>
```
Vrai client 26.3 dans un écran virtuel (portablemc + Xvfb) : `docs/dev/TESTING.md`, « Avec un vrai client ».

**Publier une nouvelle version** (le propriétaire installe ce qui est publié) :
0. **écrire les notes de la version** en haut de `plugin/src/main/resources/patchnotes.yml` (nouveautés, corrections,
   autres ; français simple pour les joueurs) : elles partent toutes seules dans #serveur-minecraft (bot Discord) et
   s'affichent en jeu à la connexion (`docs/dev/DISCORD.md` § 15) ; `PatchNotesTest` refuse un pom sans son entrée ;
1. mettre à jour `plugin/maj-publication.properties` (`version` = celle du pom, `notes` = une phrase en français sur
   ce qui change, `auto=true`, ou `false` si la version demande une étape à la main), puis tout commiter (sinon la
   ligne du pack dit « modifications non commitées ») ;
2. `bash scripts/build-pack.sh` (construit le plugin, ses tests, `dist/leqg-server-pack.zip` **et `dist/maj/`** :
   le même jar nommé `LEQG-<version>-<12 car. du SHA-256>.jar` + `derniere.json`, vérifiés ensemble) ;
3. commiter le zip **et `dist/maj/`** ensemble (« Pack serveur reconstruit … »), pousser ;
4. vérifier que GitHub les sert (cache ≈ 5 min) :
   `curl -sL https://raw.githubusercontent.com/Agentleo23/serveur-minecraft-leqg/HEAD/dist/leqg-server-pack.zip | sha1sum`
   et `curl -sL https://raw.githubusercontent.com/Agentleo23/serveur-minecraft-leqg/claude/peaceful-wright-kgx9pd/dist/maj/derniere.json`
   (la bonne version) ;
5. dire au propriétaire ce qui change. **Depuis la 2.13.2, son serveur se met à jour tout seul** (vérification
   toutes les 3 h, redémarrage dès que plus personne ne joue ; `leqg maj installer` pour le faire tout de suite) ;
   une version `auto=false` : lui dire quoi faire à la main (guide Minestrator § 14). Ne jamais publier dans
   `dist/maj/` une version non vérifiée : elle s'installe toute seule chez lui.

## 6. Pièges connus (appris à la dure)

- Paper 26.3 : **ajouter ou retirer une recette** (RecipeManager add/remove) relit les progrès (advancements) de tous
  les joueurs connectés depuis le disque → perte des progrès récents. Le plugin ne touche à la recette du talkie
  qu'au démarrage, et au `leqg reload` seulement si elle a changé (joueurs sauvegardés d'abord).
- Un kick à l'arrêt n'appelle pas les gestionnaires de déconnexion avant « Saving players ».
- Les fichiers de réglages `plugins/LEQG/*.yml` modifiés par l'admin ne sont **jamais** remplacés ; ceux qu'il n'a pas
  touchés sont mis à jour au démarrage (copie dans `anciens/`, modèle dans `modeles/`, suivi dans
  `suivi-des-modeles.txt`). Seul `ConfigUpdates` écrit ces fichiers.
- Datapacks de génération : à installer **avant** la création du monde (ils n'agissent que sur les nouveaux chunks).
- Paper 26.3 crée seulement `world/` (Nether et End dans `world/dimensions/`).
- Console des panneaux d'hébergement sans UTF-8 : accents et symboles (✔ ✘ ⚠ — …) deviennent « ? » ;
  `logs/latest.log` reste correct.
- Simple Voice Chat a besoin de son propre port UDP : sur Minestrator, un **port dédié** (onglet Accès) dans
  `plugins/voicechat/voicechat-server.properties` (`port=`) ; le vocal se connecte ensuite tout seul.
- Message de Paper pour un joueur non inscrit : « You are not whitelisted on this server! ». Un op entre même sans
  être dans la liste blanche.
- Bots mineflayer : ils ne lisent pas le tableau latéral (scoreboard) ; pour un affichage, utiliser le vrai client.
- Jusqu'à la 2.4.0 : ne jamais remplacer `LEQG.jar` serveur allumé (NoClassDefFoundError à l'arrêt). Depuis la
  2.4.1 (`JarEnMemoire`) : remplacement à chaud possible, ou mieux `plugins/update/LEQG.jar` puis `leqg redemarrer`.
- Minestrator **relance tout seul** un serveur arrêté par le plugin (il croit à un plantage) : `redemarrage.fin:
  redemarrage` par défaut depuis la 2.4.1 ; pour un vrai arrêt, le bouton « Arrêter » du panneau.
- Si `server.properties` propose déjà un pack (Dungeons and Taverns), Minecraft ne pose qu'une question pour tous
  les packs du serveur ; celui qui a dit « Non » doit réactiver les packs du serveur (Multijoueur → Modifier).
- Paper 26.3 refuse `WorldCreator.ofNameAndKey("world_minijeux", leqg:minijeux)` (« Cannot create world with
  mismatched name and key identities ») : pour les mondes des mini-jeux, le nom et la clé doivent correspondre.
- Mini-jeux : un joueur peut figurer dans deux parties ; seule `Presence.partieDe` (parties actives) fait foi.
  `setAllowFlight(false)` après `setGameMode(SPECTATOR)` retire le vol des spectateurs (ils tombent dans l'arène).
- Mise à jour automatique (2.13.2) : au démarrage d'une version installée toute seule, LEQG compare ses modules actifs
  à ceux de la version d'avant ; **une version qui retire ou renomme un module** (son id) est prise pour une version
  qui démarre mal et **revient toute seule en arrière** chez le propriétaire : la publier en `auto=false`. Un jar
  remis à la main plus ancien que celui du démarrage d'avant = version retirée, plus réinstallée toute seule.
- Le tableau de droite donne à chaque joueur son propre scoreboard : les affichages vanilla `/scoreboard … setdisplay
  list|below_name` du scoreboard principal ne sont visibles que s'ils sont recopiés (voir la réparation P1).

## 7. Liens utiles

- Guide d'installation Minestrator :
  <https://github.com/Agentleo23/serveur-minecraft-leqg/blob/claude/peaceful-wright-kgx9pd/docs/DEPLOIEMENT-MINESTRATOR.md>
- Page de présentation pour les amis (artifact du propriétaire, partagée par lien ; à republier quand le concept
  change) : <https://claude.ai/artifact/MytyYWJGUxznMU47JW6BDa>. Il existe une copie privée en double
  (`https://claude.ai/artifact/FVgSrw3ut4gcUPqPJDDkYL`) : ne la supprimer que si le propriétaire le demande.

## 8. Journal (le plus récent en haut)

- **09/12/2026** (nuit, plus tard) — **2.18.0 publiée** (pack `3875969c…`, `dist/maj/` : `LEQG-2.18.0-1096168987cc.jar`, `auto=true`) : Manhunt (coureurs contre chasseurs, monde jetable surface + Nether + End par partie, supprimé à la fin, vrai dragon, boussole, cinq paysages au vote, Camp du QG), retouches du directeur artistique, sceptique (plateforme de l'End pour tous, totem d'immortalité, boussole rangée par touche). **Les 12 mini-jeux sont faits.** ⚠ Le dépôt GitHub est passé **privé** (pas par nous) : liens raw et mise à jour automatique en 404 tant que le propriétaire ne le remet pas public.
- **09/12/2026** (nuit) — **Contre-vérification sceptique du Manhunt (2.18.0)** (même branche `leqg47/manhunt`,
  rien de publié ni poussé). Réparé : **chasseur arrivé le premier dans l'End** sans plateforme (tombait dans le vide)
  → plateforme pour tout le monde ; **totem d'immortalité** jamais déclenché (le cadre éliminait avant) → nouveau
  crochet `Jeu.totemPossible` (non par défaut, le Manhunt dit oui avec un totem en main) ; **boussole rangée dans un
  coffre par une touche 1-9 ou F** → refusé ; par prudence, sortie du Nether ramenée dans la bordure de la Surface
  (`MondesLies.dansLaBordure`). Vérifié : l'horloge du trio ne touche pas celle de la survie (A2, mesuré avec
  `mjtest temps`), fort de l'End présent, arrêt pendant la préparation, absent revenu après la fin. Bancs : JUnit 1244,
  Python 139/140 · check-config 71, `manhunt-banc.js tout` 530/530 (nouveau M11 ; avec le jar d'avant 39/44), B1-B12
  136/137 (B10 instable connu), LG1 55/55, maj 2.17.0 → 2.18.0 41/41 et automatique 14/14 (TESTING,
  « Contre-vérification sceptique du Manhunt »). **Verdict : prêt à publier** (`auto=true` possible).
- **09/12/2026** (soir, plus tard) — **Retouches du directeur artistique du Manhunt (2.18.0)** (même branche
  `leqg47/manhunt`, rien de publié ni poussé) : toutes faites (sauf l'attente avant de réapparaître, en option, et la
  recherche de villages aux Plaines : la description ne les promet plus). Jeu : bon nombre de coureurs après une mort,
  place n° 1 dégagée (portail au sud), pseudos cachés jusqu'à l'ouverture de la cage, couleurs dans Tab (coureurs bleu
  clair, chasseurs rouges), compte à rebours (titres, tic-tac, cœur) et « Fuis ! », alertes Nether/End pour les
  chasseurs, résultats de 15 s avec feux d'artifice (`Cycle.changerFin`, `Jeu.dureeFinMs`), Victoire/Défaite, meilleur
  chasseur, boussole aimantée à la réapparition, direction en mots, barre figée ; camp : balise protégée, mât de 11 avec
  drapeau, rose des vents N/S/E/O, étiquettes séparées, talus en pente revêtu du terrain ; « la Surface » partout,
  « Entraînement », menu des cibles sans « Tête de », infobulle (`TypeDeJeu.infos`), rappel du volontariat, icône
  tête de dragon. Bancs : JUnit 1242, `manhunt-banc.js tout` 486/486, B1-B12 137/137 ; vrai client avant/après (TESTING,
  « Retouches du directeur artistique du Manhunt »). **Reste** : sceptique (A2 : l'horloge du trio ne doit jamais
  bouger celle de la survie, à vérifier), publier avec l'accord du propriétaire.
- **09/12/2026** (soir) — **2.18.0 (plugin, branche locale `leqg47/manhunt`, /home/user/wt-manhunt, rien de publié ni
  poussé)** : le **Manhunt** aux mini-jeux (jeu `manhunt`, `fr.leqg.minijeux.jeux.manhunt`), **le dernier des 12 jeux** :
  2 à 15 joueurs (seul = entraînement en coureur), 1 coureur (2 à partir de 6, volontaires d'abord), qui doivent tuer
  le **vrai dragon de l'End** avant que les chasseurs les attrapent ; boussole des chasseurs (le coureur le plus proche
  dans la même dimension, sinon son portail) ; avance de 25 s pendant que les chasseurs attendent aveuglés dans leur
  cage au Camp du QG ; chasseurs qui réapparaissent (lit ou camp), vies du coureur, temps limite 90 min ; chaque
  partie a **son propre monde entier** (surface, Nether, End jetables et liés : `fr.leqg.core.espace.MondesLies`,
  `Arenes.creerTrio`), supprimé à la fin, trio orphelin supprimé au démarrage ; **une partie à la fois** ; joueur
  déconnecté : place gardée 2 min, ramené à sa place à la reconnexion ; cinq paysages au vote (Plaines, Forêt,
  Montagnes, Grand Nord, Terres brûlées) ; pas de radio d'équipe (vocal de proximité) ; stats `mj.manhunt.*` ;
  réglages `jeux.manhunt` (empreinte 2.17.0) ; patch notes 2.18.0 ; `maj-publication.properties` **pas touché**
  (aucun module retiré ni renommé : `auto=true` possible). Réparé au banc : absent qui perdait sa place à la
  reconnexion, joueur parti pendant la préparation tiré coureur, barre du jeu en survie, point d'entrée du Nether d'un
  monde supprimé après `kill -9`, **barre « Ender Dragon » qui suivait au salon et en survie** (vue au vrai client).
  Docs : GUIDE-JOUEUR, ADMIN, guide § 14 « Passer de la 2.17.0 à la 2.18.0 », DISCORD (stats), TESTING, workflow-jeu
  et propositions (les 12 jeux faits ; à proposer : « Soirée du QG »). Bancs : JUnit 1239, Python 139/140
  (maj-publication exprès) · check-config 71, `manhunt-banc.js tout` 465/465 (M1-M10 : portails et dragon dans le
  trio, déconnexions, `/survie` à chaque étape, kill -9, une partie à la fois, seul, 8 et 15 joueurs : TPS 19,6 et
  18,8, +250 à 300 Mo), B1-B12 137/137, maj 2.17.0 → 2.18.0 sur place 41/41 et **automatique** 14/14 ; vrai client
  (cage, boussole, camp, Nether, End, dragon, fin). **Reste** : directeur artistique (bannières du camp devant la vue
  au départ), sceptique, publier avec l'accord du propriétaire.
- **09/12/2026** (nuit) — **2.17.0 publiée** (pack `66f4c8c8…`, `dist/maj/` : `LEQG-2.17.0-67cde6235631.jar`, `auto=true`) : Parkour et Dropper (jeu `parkour`, la carte votée choisit le mode ; parcours : Toits du QG, Jungle, Volcan, sauts prouvés faisables par simulation ; puits : Tour du QG, Puits de la mine, Chute dans le ciel, cinq puits de 126 blocs par carte ; records perso et du QG, `leqg minijeux records effacer`), retouches du directeur artistique (trois tracés vraiment différents, points sans bannières, podium), sceptique (« cacher les autres » gardé, flammes éteintes, titre de fin seul). Essai sur serveur neuf OK. Suite : **2.18.0 Manhunt** (`manhunt`, `leqg47`), dernier des 12 jeux.
- **09/12/2026** (nuit, encore plus tard) — **Contre-vérification sceptique du Parkour et Dropper (2.17.0)** (même
  branche `leqg46/parkour`, rien de publié ni poussé). Réparé : « Cacher les autres » défait à chaque connexion au
  serveur (le Loup-Garou remontre tout le monde) → revérifié chaque seconde ; flammes à l'écran 15 s après la lave du
  Volcan → éteintes au retour ; en partie seule, titre de fin pris sur la fiche d'un joueur parti au compte à rebours
  (« Temps écoulé » à celui qui venait d'arriver) ; « Plus qu'une seconde ». Décor vérifié sur 30 graines par carte
  (rien au-dessus des sauts, pas de décor où tenir, puits faisables). Bancs : JUnit 1226, Python 139/140 · check-config
  71, `parkour-banc.js tout` 549/549 (nouveau P10 ; avec le jar d'avant 39/42), B1-B12 137/137, LG1 55/55, maj
  2.16.0 → 2.17.0 41/41 et automatique 14/14 (TESTING, « Contre-vérification sceptique du Parkour et Dropper »).
  **Verdict : prêt à publier.**
- **09/12/2026** (nuit, plus tard) — **Retouches du directeur artistique du Parkour et Dropper (2.17.0)** (même branche
  `leqg46/parkour`, rien de publié ni poussé) : toutes faites sauf le coin de mur (saut en courbe, pas prouvable par
  la simulation). Dropper : cinq puits de 126 blocs par carte, départ dégagé, repère lumineux, « Niveau k/5 » + nom du
  puits + « Regarde en bas avant de sauter », touches ignorées au début de la chute, Tour colorée, Mine éclairée, Ciel
  à couronne de nuages. Parcours redessinés (Toits : gouttières, cordes à linge, grue ; Jungle : lianes, champignons,
  cascade ; Volcan : spirale, chaînes, cratère, heure 12 000), 60 à 80 appuis, 6-7 points sans bannières (bougies,
  plaque d'or, bord lumineux, particules), podium et balise. Jeu : une ligne pour soi, une pour les autres, « 1er ·
  temps », trois salves devant le joueur, barre et tableau plus clairs, objets dès le compte à rebours, seul : revanche
  après 4 s ; `leqg minijeux records effacer <carte|tout>`. Bancs : JUnit 1224, `parkour-banc.js tout` (nouveau P9 ;
  détails dans TESTING, « Retouches du directeur artistique du Parkour et Dropper »), vrai client avant/après.
  **Reste** : sceptique, publier avec l'accord du propriétaire ; puis Manhunt (2.18.0).
- **09/12/2026** (nuit) — **2.17.0 (plugin, branche locale `leqg46/parkour`, /home/user/wt-parkour, rien de publié ni
  poussé)** : **Parkour et Dropper** aux mini-jeux (jeu `parkour`, `fr.leqg.minijeux.jeux.parkour`) : un seul jeu,
  deux modes (la carte choisie au vote décide), 1 à 15 joueurs (seul : contre ses records). Parkour : chrono au
  centième, points de sauvegarde (plaque d'or entre deux bannières), « Retour au point », « Recommencer », ni collision
  ni coups, les autres transparents ou cachés, pas de vol, chaque saut faisable au clavier, aucun raccourci, aucun mur
  invisible (prouvé hors jeu par une simulation de la physique du jeu, `Physique`/`Trajectoire`), fin N secondes après
  le premier arrivé ou au temps limite. Dropper : 3 puits, tomber dans l'eau sans rien toucher, contact = on recommence
  le puits, ni mort ni dégâts. Records perso et du QG par carte, stats `mj.parkour.*` (`arrivees`, `chutes`, `points`,
  `meilleur-temps-<carte>`) ; barre de boss, tableau, titres, sons, feux d'artifice, bilans, revanche ; **six cartes
  dessinées par le code** : parcours les Toits du QG, la Jungle, le Volcan ; puits la Tour du QG, le Puits de la mine,
  la Chute dans le ciel ; réglages `jeux.parkour` (empreinte 2.16.0) ; patch notes 2.17.0 ;
  `maj-publication.properties` **pas touché**. Réparé au banc : herbe haute au départ des puits de la mine. Bancs :
  JUnit 1219, Python 139/140 (maj-publication exprès) · check-config 71, `parkour-banc.js tout` 474/474 (P1-P8 : 4 et
  15 bots, toutes les fins, départs, kill -9, deux parties + reload, six cartes finies, points et départs dégagés,
  TPS 3,9 ms à 15), B1-B12 135/137 en série (B10 instable connu, seul 6/6), maj 2.16.0 → 2.17.0 sur place 41/41 et
  **automatique** 14/14 ; vrai client (les six cartes, vues joueur et d'ensemble). **Reste** : directeur artistique
  (bannières des points devant la vue, Mine sombre, seulement 4 points par parcours), sceptique, publier avec l'accord
  du propriétaire ; puis Manhunt (2.18.0).
- **09/12/2026** (soir) — **2.16.0 publiée** (pack `c127aaad…`, `dist/maj/` : `LEQG-2.16.0-e7dffac588c1.jar`, `auto=true`) : Le Mur (Plateau télé, Quai des Docks, Temple dans les nuages ; murs troués à passer debout, accroupi ou en sautant, poussée dans le vide, bonus), retouches du directeur artistique (saut rendu faisable, « SAUTE ! » au bon moment, couleurs des trous), sceptique (5 réparations, dont joueur caché sur le décor). Essai sur serveur neuf OK. Suite : **2.17.0 Parkour et Dropper** (`parkour`, `leqg46`).
- **09/12/2026** (encore plus tard) — **Contre-vérification sceptique du Mur (2.16.0)** (même branche `leqg45/lemur`,
  rien de publié ni poussé). Réparé : un joueur **posé sur le décor** hors du plateau (lampe, gradin, d'un super saut)
  n'était jamais éliminé → hors de la zone dégagée, il est tombé (`Plateau.horsDeLaZone`, banc L12) ; durée maximale
  comptée sur la vraie vitesse (des murs lents coupaient la partie) ; murs à sauter jamais au-dessus de 3 blocs/s ; pas
  de vague en plus pendant que la manche se juge ; murs animés par morceaux de 20 ticks (serveur qui rame,
  spectateurs en retard) ; « L'étoile : passée ». Bancs : JUnit 1194, Python 140 · check-config 71, `lemur-banc.js
  tout` 515/519 (L4 : saut trop tard du bot à la 17e forme, rejoué 39/39 deux fois), B1-B12 137/137, LG1 55/55, maj
  2.15.0 → 2.16.0 41/41 et automatique 14/14 (TESTING, « Contre-vérification sceptique du Mur »). **Verdict : prêt à
  publier.**
- **09/12/2026** (plus tard) — **Retouches du directeur artistique du Mur (2.16.0)** (même branche `leqg45/lemur`,
  rien de publié ni poussé) : les 13 faites. Saut : « SAUTE ! » (titre + son) un peu avant le bon moment, murs à sauter
  à 3 blocs/s au plus, fenêtre plus juste et indulgence en l'air ; manche jugée une fois le mur passé, ceux poussés par
  le même dernier mur gagnent ensemble et remontent ; poussé plus tôt (caméra jamais dans le mur) ; murs lisibles
  (liseré de la couleur de la position, nom des formes en haut du mur, motif, cadre, jamais les couleurs de l'aperçu,
  aperçu en pointillés) ; entraînement (même forme rejouée après une chute, 3 essais, 2,8 blocs/s, « Forme N/17 »,
  une phrase à la fin) ; « Départ dans N s », intro courte, bilan riche (ordre des chutes, record, vitesse) ;
  `moins-de-places-des-la-vague: 6` ; Studio (« LEQG » plus jamais caché, plus clair, piscine éclairée, mannequin sans nom),
  Temple (nuages en amas, mur rouge, arches), Docks (grue reculée, bouée, aperçu discret). Trouvé au vrai client : le
  « saut raté » venait du script (`xdotool key` trop bref, jamais vu par le jeu), pas du jeu ; super saut passé de 1,08
  à 1,2 (le mur poussé plus tôt ne laissait que 2,4 ticks pour bien partir). Bancs dans TESTING (« Retouches du
  directeur artistique du Mur ») ; vrai client : 17/17 en entraînement, pile au signal et avec 2 et 3,5 ticks de retard.
  **Reste** : sceptique, publier avec l'accord du propriétaire.
- **09/12/2026** — **2.16.0 (plugin, branche locale `leqg45/lemur`, /home/user/wt-lemur, rien de publié ni poussé)** :
  **le Mur** aux mini-jeux (jeu `lemur`, `fr.leqg.minijeux.jeux.lemur`) : 2 à 15 joueurs sur un plateau au-dessus du
  vide (seul = entraînement : les 17 formes une fois), des murs troués (blocs d'affichage qui avancent en douceur,
  grondement) foncent sur eux : se mettre dans un trou dans la bonne position (vert debout, jaune accroupi, bleu en
  sautant : aperçu au sol), sinon le mur pousse dans le vide ; on peut se pousser (sans dégâts) ; murs plus rapides,
  d'autres côtés, doubles, moins de places que de joueurs vers la fin ; bonus super saut et sablier ; dernier debout
  ou survivants ensemble à la dernière vague ; manches et points ; barre de boss, tableau, titres, bilans, revanche ;
  stats `mj.lemur.*` ; **trois cartes dessinées par le code** au vote : le Plateau télé, le Quai des Docks, le Temple
  dans les nuages ; réglages `jeux.lemur` (empreinte 2.15.0) ; patch notes 2.16.0 ; `maj-publication.properties` pas
  touché. Réparé au banc : joueur déjà poussé que le mur traversait quand son jeu ne suivait pas (réseau lent) → repris
  devant le mur (`Collision.resteDansLeMur`) ; barre et heure du jeu laissées en survie pendant les résultats. Bancs :
  JUnit 1178, Python 139/140 (maj-publication exprès) · check-config 71, `lemur-banc.js tout` 415/415 (L1-L10 : 4 et 15
  bots, toutes les fins, départs, kill -9, deux parties + reload, 17 formes passées, mauvaise position poussée, bonus),
  B1-B12 137/137, maj 2.15.0 → 2.16.0 sur place 41/41 et **automatique** 14/14 ; vrai client (les trois cartes).
  **Reste** : directeur artistique (consigne sur le chat, studio sombre, nuages du Temple), sceptique, publier avec
  l'accord du propriétaire ; puis Parkour et Dropper (2.17.0).
- **09/12/2026** — **2.15.0 publiée** (pack `6ca6c7fa…`, `dist/maj/` : `LEQG-2.15.0-707fa51077b2.jar`, `auto=true`) : Death Run (Temple du QG, Usine du QG, Château de glace ; piégeur dans sa cabine, 15 pièges par carte, chasse au piégeur, deux piégeurs à partir de 10), retouches du directeur artistique (cabine basse et vitrée : le piégeur voit enfin les coureurs ; avertissement 0,4 s avant chaque piège), sceptique (arrivé bloqué dans une fosse, deux piégeurs, chacun son tour). Essai sur serveur neuf OK (`LEQG_GRAVESX_LIB` évite le 429 de Maven Central). Suite : **2.16.0 Le Mur** (`lemur`, `leqg45`).
- **08/12/2026** (nuit, encore plus tard) — **Contre-vérification sceptique du Death Run 2.15.0** (même branche
  `leqg44/deathrun`, rien de publié ni poussé). Réparé : un **arrivé revenu dans le couloir** tombait dans une fosse et
  y restait bloqué (plus éliminable) → il reste dans la salle d'arrivée (et la cabine pour la chasse) ; **deux
  piégeurs** : attraper le premier arrêtait tous les pièges → seulement quand le dernier est attrapé ; « Piégeurs : A
  et B » ; **chacun son tour** : un joueur parti avant son tour ne laisse plus une manche de trop ; « aucun coureur
  piégé ». Bancs : JUnit 1150, Python 140 · check-config 71, `deathrun-banc.js tout` 736/736 (nouveaux R10a-c ; avec
  le jar d'avant 101/121), B1-B12 137/137, LG1 55/55, maj 2.14.0 → 2.15.0 41/41 et automatique 14/14 (TESTING,
  « Contre-vérification sceptique du Death Run »). **Verdict : prêt à publier.**
- **08/12/2026** (nuit, plus tard) — **Retouches du directeur artistique du Death Run (2.15.0)** (même branche
  `leqg44/deathrun`, rien de publié ni poussé) : toutes faites sauf le balcon (il gênait les pièges d'en haut) ;
  cabine plus basse, vitre claire jusqu'au sol, pupitre dans le sol, écriteaux des pièges ; pièges visibles au repos
  (braseros, damier, chaînes, pendules garés au-dessus du mur, lame en partie cachée) ; cliquetis 0,4 s avant chaque
  piège (`avertissement-ms`, 0 = instantané : **question au propriétaire**) ; bande sûre au premier piège ; Château de
  glace moins glissant et moins bleu ; chasse de 20 s quand tous sont arrivés (`chasse-fin-secondes`) ; capture du
  piégeur fêtée ; spectateur au-dessus du couloir ; lampes du départ ; « Avancée : N % » (le repère cyan = barre de
  repérage vanilla) ; textes revus. Bancs : JUnit 1147, `deathrun-banc.js tout` 615/615 (Glace courue sans tomber ; détails dans TESTING, « Retouches du
  directeur artistique du Death Run »), vrai client avant/après. **Reste** : sceptique, publier avec l'accord du
  propriétaire ; puis Le Mur (2.16.0).
- **08/12/2026** (nuit) — **2.15.0 (plugin, branche locale `leqg44/deathrun`, /home/user/wt-deathrun, rien de publié
  ni poussé)** : le **Death Run** aux mini-jeux (jeu `deathrun`, `fr.leqg.minijeux.jeux.deathrun`) : 2 à 12 joueurs
  (seul = visite : les pièges partent tout seuls quand on passe dessus), un piégeur tiré au sort (jamais celui de la
  partie d'avant ; deux à partir de 10 joueurs, option) dans une cabine qui longe le parcours, avec un bouton par piège
  sur le pupitre et une télécommande ; 15 pièges variés par carte (17 sortes : trappes, dalles, flèches, pistons,
  vapeur, bourrasque, feu, toiles, glace, enclumes, éboulement, stalactites, murs, presse, pendule…), voyants
  vert/orange/rouge/gris, remise toute seule, certains uniques, tous justes (on les voit venir, on peut passer) ;
  coureur piégé → spectateur ; le premier arrivé gagne ; la chasse (l'arrivé entre dans la cabine avec une épée :
  piégeur attrapé, pièges arrêtés) ; le piégeur gagne si personne n'arrive ou au bout de 5 min ; manches et points
  (chacun son tour jusqu'à 4 joueurs) ; barre de boss, tableau, titres, sons, feux d'artifice, bilans, revanche ; stats
  `mj.deathrun.*` (`pieges`, `morts-piegees`, `arrivees`, `victoires-coureur`, `victoires-piegeur`,
  `meilleur-temps-<carte>`) ; anti-triche : plafond invisible loin au-dessus, pas de vol, de perles ni d'élytres,
  retour au dernier endroit sûr ; **trois parcours dessinés par le code** au vote : le Temple du QG (jungle), l'Usine
  du QG, le Château de glace ; réglages `jeux.deathrun` (remplacé tout seul s'il n'a pas été modifié, empreinte
  2.14.0) ; patch notes 2.15.0 ; `plugin/maj-publication.properties` **pas touché** (reste à faire à la publication).
  Docs : GUIDE-JOUEUR § 9, ADMIN § 9, guide § 14 « Passer de la 2.14.0 à la 2.15.0 » (mise à jour automatique),
  DISCORD (stats), TESTING. Bancs : JUnit 1144, Python 139/140 (le seul échec : maj-publication.properties encore en
  2.14.0, exprès) · check-config 71, `deathrun-banc.js tout` 615/615 (R1-R9 : 4 et 12 bots, toutes les fins, départs à
  chaque étape, kill -9, deux parties + reload, chaque piège déclenché et remis, chaque parcours couru), B1-B12
  137/137, mise à jour 2.14.0 → 2.15.0 sur place 41/41 et **automatique** (faux GitHub local) 14/14, « Tout est en
  ordre ✔ » ; vrai client (les trois cartes : départ, piège en marche, pupitre, arrivée, vues d'ensemble). Banc :
  `start-test-server.sh` recopie `LEQG_GRAVESX_LIB` (bibliothèques de GravesX) si Maven Central rame. **Reste** :
  directeur artistique (vue de côté de l'Usine, action « Piège N/15 » sur le chat, sauts de la glace), sceptique,
  publier avec l'accord du propriétaire ; puis Le Mur (2.16.0).
- **08/12/2026** (soir) — **2.14.0 publiée** (pack `4480b40e…`, `dist/maj/` : `LEQG-2.14.0-6a8df14ae8f5.jar`, `auto=true` : s'installe toute seule chez le propriétaire quand le serveur est vide) : Défense du QG (QG assiégé, Village du QG la nuit, Base enneigée ; vagues, barricades, boutique, à terre et relevés, boss), retouches du directeur artistique (début plus doux : la vague 1 était perdue à chaque fois), sceptique (9 réparations). Essai sur serveur neuf : « Tout est en ordre ✔ » (GravesX relancé avec ses bibliothèques recopiées : Maven Central en 429). Suite : **2.15.0 Death Run** (`deathrun`, `leqg44`).
- **08/12/2026** (encore plus tard) — **Contre-vérification sceptique de la Défense du QG (2.14.0)** (même branche
  `leqg43/defense`, rien de publié ni poussé). Réparé : `ConcurrentModificationException` (« erreur pendant la
  partie ») quand un monstre coincé était retiré ; joueur parti crédité de toutes les vagues (stats, record) ;
  « 1 pièces » ; boss mal accordés (« La Brute est vaincue », « Elle arrive », « dont la Brute ») ; ravitaillement pris
  deux fois entre deux fins de vague ; « Tout le monde est prêt » oublié quand le dernier pas prêt part ; joueur tout
  contre la barricade qui ne pouvait pas reclouer ; achat des barricades qui clouait des planches sur quelqu'un dans le
  trou. Nouveau banc F11 (jar d'avant : 55/69, les 14 défauts vus). Bancs : JUnit 1116, Python 140 · check-config 71,
  `defense-banc.js tout` 500/501 puis F11 69/69 ×5, B1-B12 137/137, LG1 55/55, maj 2.13.2 → 2.14.0 41/41 (détails
  dans TESTING). **Verdict : prêt à publier.**
- **08/12/2026** (plus tard) — **Retouches du directeur artistique de la Défense du QG** (même branche
  `leqg43/defense`, rien de publié ni poussé) : toutes faites. Équilibrage : deux premières vagues douces (1 puis 2
  entrées, planches arrachées lentement), cœur plus solide (+25 % par joueur, 1 à 3 points par coup, soin au répit),
  seul : relevé tout seul en 8 s une fois par vague, boss annoncé 10 s avant puis sorti de son antre, Réserve/Grange/
  Hangar = coffre de ravitaillement + clous deux fois plus vite. Lisibilité : petits panneaux au-dessus des portes,
  « À terre » en rouge vu à travers les murs, trois titres courts au départ, boutique plus claire, couleurs des boss,
  m:ss, fête de victoire (« Le QG assiégé : N vagues repoussées », feux d'artifice). Cartes : salles plus riches,
  fenêtres ≠ portes (fenêtres gardées hautes de 3 pour les costauds et boss), antres en tumulus, collines boisées ; QG
  (ardoise, verrière, tours, portail à herse), Village (calcite à colombages, clocher), Base (panneaux blancs, radar,
  sacs de sable, casiers). Réparé en route : relevé tout seul coupé par un `a-terre-secondes` court, barre de la fête.
  Bancs : JUnit 1113, `defense-banc.js tout` 432/432 (nouveau F10 : seul), vrai client avant/après (TESTING,
  « Retouches du directeur artistique de la Défense du QG »). **Reste** : sceptique (à regarder : `leqg minijeux
  lancer defense 19 village` a lancé une fois le QG), publier avec l'accord du propriétaire.
- **08/12/2026** — **2.14.0 (plugin, branche locale `leqg43/defense`, /home/user/wt-defense, rien de publié ni
  poussé)** : la **Défense du QG** aux mini-jeux (jeu `defense`, `fr.leqg.minijeux.jeux.defense`) : 1 à 8 joueurs
  ensemble contre des vagues de monstres (zombies, squelettes, araignées, creepers qui ne cassent rien, zombies costauds ;
  mini-boss toutes les 5 vagues — la Brute, le Bourreau —, le Roi Squelette à la dernière) ; monstres conduits par le
  code (jamais coincés ni sortis, pas de butin, ne brûlent pas, ne cassent aucun bloc) qui arrachent les planches des
  barricades une à une ; on les recloue (accroupi tout près ou clic droit) ; pièces (coup, abattage, planche, relevé,
  prime de vague) ; préparation puis répit avec compte à rebours, boutique (émeraude ou marchand) et portes payantes
  vers d'autres salles ; à terre → relevé par un copain accroupi, sinon hors jeu jusqu'à la fin de la vague ; perdu si
  le cœur est détruit ou plus personne debout, gagné après la dernière vague (15) ou mode record (`vagues: 0`) ;
  difficulté selon le nombre de joueurs ; barres de boss, tableau, titres, sons, feux d'artifice, meilleurs joueurs,
  bilans, revanche, stats `mj.defense.*` ; **trois cartes dessinées par le code** au vote : le QG assiégé, le Village
  du QG (la nuit), la Base enneigée ; réglages `jeux.defense` (remplacé tout seul s'il n'a pas été modifié, empreinte
  2.13.2) ; patch notes 2.14.0. Docs : GUIDE-JOUEUR § 9, ADMIN § 9, guide § 14 « Passer de la 2.13.2 à la 2.14.0 »
  (mise à jour automatique), DISCORD (stats), TESTING. Bancs : JUnit 1112, Python 140 · check-config 71,
  `defense-banc.js tout` (F1-F9 : 4, 6 et 8 bots, toutes les fins, kill -9, deux parties + reload, `/survie` à chaque
  étape, TPS : 58 monstres à 20 TPS, au pire 6 ms par tick), B1-B12 137/137, mise à jour 2.13.2 → 2.14.0 sur place
  41/41 et **automatique** (faux GitHub local) 14/14, « Tout est en ordre ✔ » ; vrai client (les trois cartes : départ,
  barricades, portes, cœur, boutique, vues d'ensemble, vague). **Reste** : directeur artistique (panneaux des portes
  très grands de près), sceptique, publier avec l'accord du propriétaire ; puis Death Run (2.15.0).
- **07/12/2026** (soir) — **2.13.2 publiée** (pack `b8d513bb…`, `dist/maj/` : `LEQG-2.13.2-c9ec2e1ed54d.jar`) : **mise à
  jour automatique** (`fr.leqg.core.maj`, manifeste `dist/maj/derniere.json`, installée quand le serveur est vide,
  retour en arrière tout seul) + **notes de mise à jour** (`patchnotes.yml`, événement `patchnote` pour le bot, écran
  « OK » en jeu, `/nouveautes`). Fusion `leqg51/integration` vérifiée (maj-auto 110/110, patch notes 26/26, B1-B12
  137/137, maj 2.13.1 → 2.13.2 41/41 + 9/9, bot 161 + 26/26). **Dernière mise à jour à faire à la main** par le
  propriétaire ; ensuite chaque version publiée dans `dist/maj/` s'installe toute seule chez lui : **ne jamais y
  publier une version non vérifiée**, et toujours écrire son entrée dans `patchnotes.yml`. Bot L6 (`minecraft-l6` :
  patch notes postés, état visible) poussé en production. Puis mardi 08/12 7 h : 2.14.0 Défense du QG.
- **07/12/2026** (soir) — **Contre-vérification sceptique de la 2.13.2** (même branche `leqg49/maj-auto`, rien de
  publié ni poussé). Réparé : téléchargement bloqué pour toujours par un site muet ; **boucle de redémarrages** si Paper
  ne met pas le jar en place ; autre LEQG sous un autre nom dans `plugins/update/` ; morceau de jar laissé (disque
  plein) ; **retour en arrière à la main** suivi d'une réinstallation toute seule (LEQG retient la version du
  démarrage d'avant) ; `maj.auto: false` + `leqg maj verifier` qui téléchargeait ; arrêt après plantage avec
  `redemarrage.fin: arret` ; textes. Bancs : JUnit 1079, Python 137 · check-config 70, `maj-auto-banc.js tout`
  110/110 (nouveaux J, K, L), B1-B12 137/137, maj 2.13.1 → 2.13.2 41/41, vrai GitHub (404 sans alerte).
  **Verdict : prêt à publier** (étapes : § 5).
- **07/12/2026** — **2.13.2 (plugin, branche locale `leqg49/maj-auto`, /home/user/wt-majauto, rien de publié ni
  poussé)** : demande du propriétaire (« rajoute le système de mise à jour… à 7 h quand tu reprendras, ça se mettra à
  jour tout seul ») : **mise à jour automatique de LEQG** (`fr.leqg.core.maj`). Toutes les 3 h, lecture de
  `dist/maj/derniere.json` (version, sha256, taille, url, notes, auto) ; jar vérifié (taille, SHA-256, plugin.yml)
  puis posé dans `plugins/update/` ; redémarrage tout seul quand le serveur est vide (jamais pendant une maintenance,
  un compte à rebours, un mini-jeu ou un Loup-Garou) ; ancienne version dans `plugins/LEQG/maj/precedente/`, retour
  en arrière tout seul si la nouvelle plante ou perd un module ; versions échouées/refusées jamais reprises toutes
  seules. `config.yml` section `maj:` (empreinte 2.13.1), `leqg maj [verifier|installer|annuler]`, ligne dans
  `leqg diag`, ligne du pack sans fausse alerte. Publication : `plugin/maj-publication.properties` + `dist/maj/` écrit
  par `build-pack.sh` (§ 5). Bancs : JUnit 1069, Python 137 · check-config 70, `maj-auto-banc.js tout` 92/92, B1-B12
  137/137, mise à jour 2.13.1 → 2.13.2 41/41, vrai GitHub (404 → « aucune version publiée »). **Reste** : publier
  (zip + `dist/maj/`) ; le propriétaire passe une dernière fois à la main à la 2.13.2 (guide § 14).
- **07/12/2026** (plus tard) — **Contre-vérification sceptique des patch notes** (plugin `leqg50/patchnotes`, bot
  `minecraft-l6`, rien de publié ni poussé) : contrat vérifié de bout en bout (vrais événements du plugin → vrai client
  et vraie surveillance du bot, `scripts/banc-patchnotes.js` du bot 26/26). Réparé : plugin (`nouveautes etat <pseudo>`
  ne fige plus le serveur, version en double dans `patchnotes.yml` annoncée une fois, limite 20 lignes par section,
  correction TNT Run retirée de la 2.13.3, déjà en 2.13.1) ; bot (note réessayée 24 h au lieu de 50 s, pas de 2e
  message d'état quand Discord ne répond pas, « … et N de plus » au-delà de 60 lignes). Bancs : JUnit 1051, PN1-PN6
  26/26, B1-B12 137/137, npm test 161. **Verdict : prêt** (détails dans TESTING).
- **07/12/2026** — **Notes de mise à jour (patch notes), pour la 2.13.3** (branche locale `leqg50/patchnotes`,
  /home/user/wt-patch, rien de publié ni poussé ; pom laissé à 2.13.1, la mise à jour automatique 2.13.2 se construit en
  parallèle sur `leqg49/maj-auto`). Demande du propriétaire : à chaque mise à jour, un patch note posté tout seul dans
  #serveur-minecraft, et un écran en jeu à la première connexion après la mise à jour, avec un bouton OK. Fait côté
  plugin (`fr.leqg.core.patchnotes`, contrat avec le bot : `docs/dev/DISCORD.md` § 15) : notes dans
  `plugin/src/main/resources/patchnotes.yml` (**chaque version DOIT y ajouter son entrée**, `PatchNotesTest` le
  vérifie), événement `patchnote` dans le journal Discord (une fois par version, au plus 3, gardé si le module est
  éteint), écran Paper (dialogue « notice ») pour les anciens joueurs, après la question du pack, jamais aux mini-jeux
  ni en partie de Loup-Garou, `/nouveautes`. Bancs : JUnit 1051, `patchnotes-banc.js` 26/26, B1-B12 137/137, vrai
  client (écran et OK vus). **Reste** : fusion avec la 2.13.2 (version 2.13.3, notes à ajuster), le bot (embed
  « 📢 Mise à jour … » dans #serveur-minecraft), publier avec l'accord du propriétaire.
- **06/12/2026** — **2.13.1 publiée** (pack `7e896227…`) : plainte des joueurs (« masse murs invisibles » au TNT Run) →
  le mur de barrières n'est plus collé au bord des étages (`Plateaux.ECART_MUR = 5`, enceinte + tour), décor reculé ;
  bancs T13/T14, `MursInvisiblesTest`, B1-B12, maj 2.13.0 → 2.13.1. Toujours **en pause jusqu'au mardi 08/12 à 7 h**,
  puis 2.14.0 Défense du QG.
- **06/12/2026** — **2.13.1 (plugin, branche locale `leqg48/tntrun-murs`, /home/user/wt-murs, rien de publié ni
  poussé)** : le propriétaire signale « masse murs invisibles » au **TNT Run**. Cause : le mur de barrières était posé
  sur chaque colonne voisine des étages, donc **collé à leur bord** (on s'y cognait en longeant le bord ou en sautant
  dehors). Réparé (`Plateaux.ECART_MUR = 5`) : le mur est à 5 blocs au moins de tout étage, toujours fermé et aussi
  haut ; échafaudage de la Mine et tours du QG reculés pour ne pas être coupés ; aucun réglage ne change. Tests :
  `MursInvisiblesTest` (aucune barrière près d'un étage ni dans l'enceinte, décor hors d'atteinte, 17 916 sauts
  simulés depuis le bord), nouveau banc **T13** (un bot court le bord de chaque étage puis saute dehors ; avec le jar
  2.13.0 : 25/58, il butait sur le mur). Docs : guide § 14 « Passer de la 2.13.0 à la 2.13.1 », GUIDE-JOUEUR, ADMIN,
  TESTING. **Reste** : publier avec l'accord du propriétaire ; puis Défense du QG.
- **06/12/2026** (plus tard) — **Contre-vérification sceptique des murs du TNT Run (2.13.1)**, même branche, rien de
  publié ni poussé : aucun autre mur invisible trouvé ; nouveau banc **T14** (2 et 15 joueurs, trois cartes : relevé
  du monde, bord couru, doubles sauts vers l'extérieur) 133/133 ; `tntrun-banc.js tout` 494/495 (T7, instable déjà en
  2.13.0), B1-B12 137/137, maj 2.13.0 → 2.13.1 40/40, vrai client (cartes belles, chute libre). Le mur ne se touche
  qu'en plein vol après un double saut vers l'extérieur. **Verdict : prêt à publier.**
- **05/12/2026** (midi) — **2.13.0 publiée** (pack `d1412771…`) : Capture du drapeau (Deux Forts, Ville du QG, Canyon ;
  Rouges contre Bleus, 4 classes, 3 captures, mort subite), retouches du directeur artistique, sceptique (porteur plus
  protégé nulle part, Éclaireur porteur ralenti, feux d'artifice sans dégâts). Liens donnés. **En pause jusqu'au mardi
  08/12 à 7 h** (rappel programmé) ; suite : 2.14.0 Défense du QG (`leqg43/defense`, ports 298).
- **05/12/2026** (matin) — Le propriétaire : « termine ta tâche en cours, arrête-toi, et reprends mardi à 7 h ». Rappel
  programmé pour le **mardi 08/12/2026 à 7 h** (heure de Paris). Après la Capture du drapeau (2.13.0), il reste : 2.14.0
  Défense du QG, 2.15.0 Death Run, 2.16.0 Le Mur, 2.17.0 Parkour et Dropper, 2.18.0 Manhunt (workflow-jeu.md).
- **05/12/2026** — **Contre-vérification sceptique de la Capture du drapeau (2.13.0)** (branche locale `leqg42/drapeau`,
  rien de publié ni poussé). Réparé : porteur caché dans une zone de départ (la sienne ou celle d'en face : intouchable) →
  les zones ne protègent plus le porteur ; Éclaireur porteur pas ralenti → vitesse retirée ; feux d'artifice qui
  blessaient → sans dégâts ; « 2 contre 2 » à un abandon ; barre de boss suivie en survie pendant les résultats ;
  entraînement plus long que le temps annoncé ; « 1 minutes » ; titre de forfait ; bilan d'une partie annulée ; toit
  possible au-dessus d'un socle. Bancs : JUnit 1038, `drapeau-banc.js tout` 584/584 (nouveaux D10-D12), B1-B12 137/137,
  LG1 55/55, mise à jour 2.12.0 → 2.13.0 41/41 (tableau dans `docs/dev/TESTING.md`). **Verdict : prêt à publier.**
- **05/12/2026** (matin) — **Retouches du directeur artistique de la Capture du drapeau** (même branche
  `leqg42/drapeau`, rien de publié ni poussé) : socle en estrade où l'on monte à pied, rayon blanc quand le drapeau est
  parti, drapeau tombé qui brille avec compte à rebours, Guerrier en cuir teint et fer garni, barre du porteur, classe
  gardée et menu ouvert au compte à rebours, métro de la Ville refait (néons, salle, station, rame, panneaux),
  lampadaires seuls, falaises des Forts, bord du Canyon fermé. Banc D9 (marche à pied), JUnit 1037, vrai client vu
  (détails dans `docs/dev/TESTING.md`). **Reste** : sceptique, puis publier avec l'accord du propriétaire.
- **05/12/2026** (nuit, encore plus tard) — **2.13.0 (plugin, branche locale `leqg42/drapeau`, /home/user/wt-drapeau, rien
  de publié ni poussé)** : la **Capture du drapeau** aux mini-jeux (jeu `drapeau`, `fr.leqg.minijeux.jeux.drapeau`) :
  Rouges contre Bleus, 2 à 16 joueurs (mieux à partir de 4 ; seul = entraînement), équipes égales et rééquilibrées
  quand quelqu'un part ; drapeau (bannière) sur un socle à balise, volé en le touchant ; porteur : bannière sur la tête,
  brille, lenteur, se soigne mal, dans la barre de boss et la boussole des défenseurs ; capture seulement si son drapeau
  est à sa place ; drapeau tombé : un défenseur le renvoie, un coéquipier le reprend, sinon retour tout seul (25 s) ;
  réapparition 5 s (8 s pour un porteur) avec la classe (Guerrier, Archer, Éclaireur, Constructeur) et 3 s de
  protection ; seuls les blocs posés se cassent ; 3 captures ou le meneur à 12 min, mort subite à égalité ; meilleurs
  joueurs, bilans, revanche, stats `mj.drapeau.*` ; **trois cartes symétriques dessinées par le code** au vote : les
  Deux Forts, la Ville du QG, le Canyon ; réglages `jeux.drapeau` (remplacé tout seul s'il n'a pas été modifié,
  empreinte 2.12.0). Docs : GUIDE-JOUEUR § 9, ADMIN § 9, guide § 14 « Passer de la 2.12.0 à la 2.13.0 », DISCORD
  (stats), TESTING. Bancs : JUnit 1034, `drapeau-banc.js tout` 386/388 puis D1 108/108 (compteurs attendus plus
  longtemps), B1-B12 137/137, mise à jour 2.12.0 → 2.13.0 41/41 (« Tout est en ordre ✔ »), vrai client (les trois
  cartes, porteur vu de face). **Reste** : directeur artistique, sceptique, publier avec l'accord du propriétaire ;
  puis Défense du QG.
- **05/12/2026** (encore plus tard) — **2.12.0 publiée** (pack `beed1f5b…`) : Dessine et devine (Atelier, Cinéma, Salle de
  classe ; tableau 32×18, pinceau à distance, 16 couleurs, pot, 372 mots dans minijeux.yml, mot jamais montré, indices,
  podium), retouches du directeur artistique, sceptique (fuites du mot bouchées : lettres déguisées, micro pendant le
  choix, spectateur qui souffle). Smoke : GravesX désactivé une fois (Maven Central refuse le téléchargement), relancé OK.
  Suite : **Capture du drapeau (2.13.0)**, `leqg42/drapeau`.
- **05/12/2026** (nuit, plus tard) — **Contre-vérification sceptique du Dessine et devine 2.12.0** (même branche
  `leqg41/dessine`, rien de publié ni poussé). Réparé : le dessinateur écrivait le mot en lettres « déguisées »
  (`ⓒⓗⓐⓣ`, `𝐜𝐡𝐚𝐭`, `🇨`…) → refusées ; pendant le **choix** du mot, il écrivait librement (« chaaat » puis ce mot) et
  tout le monde l'entendait au micro → rien que des réactions pendant tout son tour, et au micro il n'est pas entendu
  pendant le choix ; un **spectateur** qui trouvait le mot parlait ensuite à tous → il ne parle plus qu'à ceux qui
  savent ; `/survie` pendant les **résultats** emportait la barre de boss en survie → retirée ; forfait : « X gagne ! /
  Les autres sont partis » ; « Le dessinateur est parti. » sans « on passe au suivant » au dernier dessin. Bancs :
  JUnit 1006, Python 130 · check-config 69, `dessine-banc.js tout` 380/380 (nouveaux D6 66, D7 56 ; D6/D7 avec le jar
  d'avant : 112/122, toutes les réparations détectées), B1-B12 137/137, LG1 55/55, mise à jour 2.11.0 → 2.12.0
  41/41 (« Tout est en ordre ✔ ») ; détails dans TESTING (« Contre-vérification sceptique du Dessine et devine »).
  **Reste** : publier avec l'accord du propriétaire ; puis Capture du drapeau.
- **05/12/2026** (nuit) — **Retouches du directeur artistique du Dessine et devine** (même branche `leqg41/dessine`,
  rien de publié ni poussé) : tableau de droite rétréci pendant un dessin (crochets `Jeu.ligneQuitter`/`titreTableau`),
  mots cliquables dans le chat, titres plus francs, indices en or dans la barre de boss, ligne droite (accroupi, deux
  clics), trophée et feux d'artifice à la fin, trois salles embellies (Atelier meublé, Cinéma éclairé, Classe en plein
  jour avec de vrais pupitres). Bancs : JUnit 1004, `dessine-banc.js tout` 258/258, vrai client avant/après. Pas fait :
  numéros de rangée du Cinéma (voir TESTING). **Reste** : sceptique, publier avec l'accord du propriétaire.
- **05/12/2026** (soir) — **2.12.0 (plugin, branche locale `leqg41/dessine`, /home/user/wt-dessine, rien de publié ni
  poussé)** : le **Dessine et devine** aux mini-jeux (jeu `dessine`, `fr.leqg.minijeux.jeux.dessine`) : 3 à 12 joueurs
  (seul = entraînement libre), chacun son tour choisit un mot parmi trois (facile, moyen, difficile ; sans choix, le
  moyen) et le dessine sur un tableau de 32 × 18 (pinceau à distance, tailles 1/3/5, 16 couleurs, pot, gomme, annuler,
  tout effacer, traits continus) ; chat du jeu : le bon mot n'est jamais montré aux autres (« X a trouvé ! »),
  « presque » à son auteur seulement, ceux qui ont trouvé parlent entre eux, le dessinateur n'écrit que des réactions
  (menu) ; indices à partir de la moitié du temps ; points (10, 8, 7… + bonus de difficulté ; dessinateur 2 par
  trouveur) ; podium, classement, tableau, barre de boss, bilans, revanche, stats `mj.dessine.*` ; **372 mots** dans
  `minijeux.yml` ; **trois salles dessinées par le code** au vote : l'Atelier du QG, le Cinéma du QG, la Salle de
  classe ; réglages `jeux.dessine` (remplacé tout seul s'il n'a pas été modifié, empreinte 2.11.0). Docs : GUIDE-JOUEUR,
  ADMIN, guide § 14 « Passer de la 2.11.0 à la 2.12.0 », DISCORD (stats), TESTING. Bancs : JUnit 1001,
  `dessine-banc.js tout` 257/257 (D1-D5), B1-B12 137/137, mise à jour 2.11.0 → 2.12.0 41/41 (« Tout est en ordre ✔ »), vrai
  client (les trois salles, dessinateur reculé pour voir tout le tableau). **Reste** : directeur artistique,
  sceptique, publier avec l'accord du propriétaire ; puis Capture du drapeau.
- **05/12/2026** (plus tard) — **2.11.0 publiée** (pack `48e8e57b…`) : Sky Wars (Archipel du QG 12 îles, Îles volcaniques,
  Royaume des glaces ; cages, 3 coffres équilibrés, remplissage à 3 min 30, bordure, option par deux, pas de kits),
  retouches du directeur artistique, sceptique (bancs W7-W8). Bancs : JUnit, W1-W8 445/445, B1-B12 137/137, LG1 55/55,
  maj 2.10.0 → 2.11.0 41/41. Le propriétaire a demandé une explication de SkinsRestorer (donnée ; proposé : même skin
  pour tous au Loup-Garou/Meurtre, s'il le veut). Suite : **Dessine et devine (2.12.0)**, `leqg41/dessine`.
- **05/12/2026** (nuit) — **Contre-vérification sceptique du Sky Wars 2.11.0** (même branche `leqg40/skywars`, rien
  de publié ni poussé). Réparé : deux morts au même moment → « Personne ne gagne » (maintenant les derniers tombés
  ensemble gagnent ensemble, `Groupes.derniersTombes`) ; **menu des spectateurs (tous les jeux)** : un spectateur
  pouvait se téléporter au salon ou dans une autre partie en mode spectateur, sans boussole → refusé
  (`EcouteurJeux.onSpectate`) ; entraînement : plus de bordure, plus rien de compté (`Jeu.compteLesStats`) ; seau d'eau
  dans un bloc de la carte refusé ; phrase de la mort selon la cause (« s'est écrasé », « a fini dans la lave »…) ;
  grille d'artisanat lâchée à la mort ; couleurs d'équipe retirées au spectateur parti. Bancs : JUnit 976,
  `skywars-banc.js tout` 445/445 (nouveaux W7 60, W8 48 ; W7 avec l'ancien jar 45/60), maj 2.10.0 → 2.11.0 41/41,
  B1-B12 137/137, LG1 55/55 (détails dans `docs/dev/TESTING.md`, « Contre-vérification sceptique du Sky Wars »). **Reste** : publier.
- **05/12/2026** (encore plus tard) — **Retouches du directeur artistique du Sky Wars 2.11.0** (même branche
  `leqg40/skywars`, rien de publié ni poussé). Jeu : menu de la boussole à 45 cases (21 jeux, il n'y avait plus de
  place : 3 jeux étaient cachés) ; bordure invisible (1 000) jusqu'à son rétrécissement ; plantes fauchées sans message
  ni butin ; coffres lisibles (arc toujours avec flèches, pas de doublons, piles fusionnées, 32 objets à lancer au plus
  par île, centre : 4 coffres + 1 en hauteur, 1 à 2 pommes d'or, noyau 55 % maille / 45 % fer, 2 bonus par deux) ;
  coffres nommés ; étincelles vertes au remplissage ; cages en verre clair (couleur au plancher, toit, montants), éclats
  à l'ouverture ; îles peintes à la couleur du joueur ; fin en valeur (barre dorée, feux d'artifice, « Dernier debout
  sur … ») ; bilan en français naturel ; « N équipes en vie » par deux. Cartes : Archipel (flancs, QG éclairé,
  bannières, drapeau), Volcans (heure 12 050 au lieu de 11 000-11 500 demandé : au vrai client, 11 300 et 11 850 sont
  encore un plein jour ; cône plus haut, colonnes, feux de signal, arbres de basalte, plus de magma sur les dessus),
  Glaces (crépuscule, neige au lieu de glace glissante, lanternes d'âme, château à statues et trône). Bancs : JUnit 973,
  `skywars-banc.js tout` 337/337. **Reste** : sceptique (deux `kill` dans le même tick → « Personne ne gagne », vu par
  le directeur artistique, pas réparé).
- **05/12/2026** (plus tard) — **2.11.0 (plugin, branche locale `leqg40/skywars`, /home/user/wt-skywars, rien de publié
  ni poussé)** : le **Sky Wars** aux mini-jeux (jeu `skywars`, `fr.leqg.minijeux.jeux.skywars`) : 2 à 12 joueurs chacun
  pour soi (seul = entraînement, on revient sur son île), ou par deux (`joueurs-par-equipe: 2`) ; cages de verre à la
  couleur de chacun, ouvertes au départ ; **pas de kits** (exprès : tout le monde part à égalité, les coffres sont le kit) :
  trois coffres par île de départ avec le **même noyau** (≥ 40 blocs, une arme, deux pièces d'armure), mieux au milieu,
  le meilleur au centre ; « Les coffres se remplissent ! » à 3:30, la bordure rétrécit à 6:00 (2:30) ; pas de
  réapparition, le dernier coup donne l'élimination ; seuls les blocs posés se cassent, pas de TNT, ni feu, perles et
  chorus gardés dans l'arène ; tableau, barre de boss, bilans, revanche ; stats `mj.skywars.*` (`morts`, `coffres` en
  plus des communes) ; **trois cartes dessinées par le code** au vote : l'Archipel du QG (12 îles), les Îles volcaniques
  et le Royaume des glaces (8) ; réglages `minijeux.yml` `jeux.skywars` (remplacé tout seul s'il n'a pas été modifié,
  empreinte 2.10.0). Docs : GUIDE-JOUEUR § 9, ADMIN § 9, guide § 14 « Passer de la 2.10.0 à la 2.11.0 », DISCORD
  (stats), TESTING. Bancs : JUnit 969, `skywars-banc.js tout` 330/330, B1-B12 137/137, mise à jour 2.10.0 → 2.11.0 41/41
  (« Tout est en ordre ✔ »), vrai client (les trois cartes, une partie). **Reste** : directeur artistique (Volcans un
  peu sombres au coucher du soleil), sceptique, publier avec l'accord du propriétaire ; puis Dessine et devine.
- **05/12/2026** — **2.10.0 publiée** (pack `a5c3adfb…`) : Cache-cache déguisé (Village du QG, Manoir hanté, Entrepôt du QG ;
  déguisement BlockDisplay + faux bloc figé après 4 s, 4 coups pour trouver, corne de provocation, trouvé → chercheur),
  retouches du directeur artistique, sceptique (4 bugs réparés, banc C8). Bancs : JUnit 942, C1-C8, B1-B12 137/137, LG1
  55/55, maj 2.9.0 → 2.10.0 41/41. Suite : **Sky Wars (2.11.0)**, `leqg40/skywars`, `/home/user/wt-skywars`.
- **04/12/2026** (nuit) — **Contre-vérification sceptique du Cache-cache 2.10.0** (même branche `leqg39/cachecache`,
  rien de publié ni poussé). Réparé : cacheur promu chercheur pendant le temps pour se cacher → enfermé et aveuglé comme
  un chercheur (avant : libre, il voyait où les autres se cachaient) ; un camp vide avant la chasse → partie arrêtée,
  rien compté (avant : victoire comptée) ; équipe « pseudos cachés » retirée aux spectateurs ; « Pas ici » sur un tapis
  ou une dalle. Bancs : JUnit 942, C1-C2 136/136, C3-C8d 306/306 (nouveau C8a-C8d : camp vide, promu, tapis,
  spectateur, deux parties + reload, départs aux résultats), B1-B12 137/137, maj 2.9.0 → 2.10.0 41/41, LG1 55/55.
  **Reste** : publier avec l'accord du propriétaire.
- **04/12/2026** (soir, plus tard) — **Retouches du directeur artistique du Cache-cache 2.10.0** (même branche
  `leqg39/cachecache`, rien de publié ni poussé) : toutes appliquées (textes, ex æquo, « Sang-froid », titre du cacheur
  touché, provocation visible, menu centré avec bonnes cachettes, visite avec menu, départs dégagés ; Manoir éclairé
  et meublé (simulation de lumière `Eclairage` + test « aucune cachette dans le noir »), Village (ruelles, grange, moulin,
  maisons, auberge), Entrepôt (façade, quais, conteneurs), salles d'attente propres à chaque carte). Bancs : JUnit 942,
  `cachecache-banc.js` C1-C2 136/136 et C3-C7 168/168 ; vrai client avant/après vu. **Reste** : sceptique, publier.
- **04/12/2026** (soir) — **2.10.0 (plugin, branche locale `leqg39/cachecache`, /home/user/wt-cachecache, rien de
  publié ni poussé)** : le **Cache-cache déguisé** aux mini-jeux (jeu `cachecache`, `fr.leqg.minijeux.jeux.cachecache`) :
  4 à 15 joueurs (seul = visite de la carte), 1 chercheur (2 à partir de 9), menu des déguisements, 40 s pour se cacher
  pendant que les chercheurs attendent aveuglés sous la carte, cacheurs invisibles sans pseudo ni objet en main, bloc
  qui les suit, **immobiles 4 s → vrai bloc aligné** (faux bloc envoyé aux autres, son, barre d'action, niveau d'XP),
  4 coups d'épée pour trouver, épée en bois pour se défendre, provocations (corne, +3 points) et bruit automatique,
  trouvé → chercheur, chasse de 6 min, cacheurs gagnants si l'un tient ; récapitulatif (meilleur chercheur, plus longue
  cachette, meilleur déguisement), bilans, revanche, stats `mj.cachecache.*` ; **trois cartes dessinées par le code** au
  vote : le Village du QG, le Manoir hanté, l'Entrepôt du QG ; réglages `minijeux.yml` `jeux.cachecache` (remplacé tout
  seul s'il n'a pas été modifié, empreinte 2.9.0). Docs : GUIDE-JOUEUR, ADMIN, guide § 14 « Passer de la 2.9.0 à la
  2.10.0 », DISCORD (stats), TESTING. Bancs : JUnit 930, `cachecache-banc.js` C1-C4 198 + C5-C7 96/96 (dont 15 bots et
  kill -9), B1-B12 137/137, mise à jour 2.9.0 → 2.10.0 41/41 (« Tout est en ordre ✔ »), vrai client (les trois cartes,
  une chasse au Village). **Reste** : directeur artistique (Manoir sombre), sceptique, publier avec l'accord du
  propriétaire ; puis Sky Wars.
- **04/12/2026** (nuit, encore plus tard) — **2.9.0 publiée** (pack `f3a56ecf…`) : Block Party (Boîte de nuit, Fête foraine,
  Plage ; 15 motifs, airs aux blocs musicaux, 5 bonus, 25 manches), retouches du directeur artistique, sceptique (triche
  « flotter », chutes annoncées, barre de fin en survie, disques qui suivent le joueur). Bancs : JUnit 905, P1-P9 257/257,
  B1-B12 137/137, LG1 55/55, maj 2.8.0 → 2.9.0 41/41. Suite : **Cache-cache déguisé (2.10.0)**, `leqg39/cachecache`,
  `/home/user/wt-cachecache`. Penser à vider les vieux serveurs de test du scratchpad (disque plein une fois).
- **04/12/2026** (après-midi) — **Contre-vérification sceptique du Block Party 2.9.0** (même branche
  `leqg38/blockparty`, rien de publié ni poussé). Réparé : un client qui flotte au-dessus du trou (ou un serveur qui
  rame) n'était jamais éliminé → sans appui au ras du sol 10 ticks, ou encore dans le trou au retour du sol, il est
  tombé ; blocs de couleur déplaçables dans la grille d'artisanat → clic dans l'inventaire refusé ; les joueurs en jeu
  ne savaient pas qui tombait → « X est tombé » dans la barre d'action ; titre du forfait trop long → « X gagne ! » /
  « Les autres sont partis » ; barre de boss « Partie terminée » qui suivait en survie celui qui partait pendant les
  résultats ; disque de la musique `disques` qui restait sur place. Bancs (TESTING.md, « Contre-vérification sceptique
  du Block Party ») : JUnit 905, Python 130 · check-config 69, `blockparty-banc.js tout` 257/257 (nouveaux P8 et P9 :
  flotteur, `/survie` au compte à rebours et aux résultats, deux parties en même temps, reload, forfait), B1-B12
  137/137, LG1 55/55, mise à jour 2.8.0 → 2.9.0 41/41. **Reste** : publier avec l'accord du propriétaire.
- **04/12/2026** (midi) — **Block Party : les 16 retouches du directeur artistique faites** (même branche
  `leqg38/blockparty`, rien de publié ni poussé) : titres courts, vraies teintes du béton, pas de titre pour les
  spectateurs, échauffement (6 s, carrés 4×4), bonus qui tourne sous une colonne de lumière, fête finale (piste en or,
  gagnant sur la scène, fusées, verdict puis classement), son de l'arrêt ; Boîte plus petite et plus vivante (murs à
  bandes de lumière, boule qui ne cache plus l'enseigne, projecteurs, cabine du DJ), ampoules qui brillent, Fête foraine
  et Plage enrichies (allées, camion, rosace ; dos de la scène, paillote, phare sur îlot). Bancs : JUnit 903,
  `blockparty-banc.js tout` 207/207, vrai client avant/après sur les trois cartes (TESTING.md, « Retouches du directeur
  artistique du Block Party »). **Reste** : sceptique, publier avec l'accord du propriétaire ; puis Cache-cache déguisé.
- **04/12/2026** (matin) — **2.9.0 (plugin, branche locale `leqg38/blockparty`, /home/user/wt-blockparty, rien de
  publié ni poussé)** : le **Block Party** aux mini-jeux (jeu `blockparty`, `fr.leqg.minijeux.jeux.blockparty`) : 2 à 15
  joueurs (seul = entraînement), piste de carrés de couleur (béton, laine, terre cuite vers la fin), quinze motifs (dont
  cœur, étoile, note, logo du QG), musique aux blocs musicaux (cinq airs à nous ; ou les disques, ou rien), couleur en
  titre + barre de boss + 9 blocs dans la barre d'objets, délai de 5 s à 1,5 s, tic-tac, les autres carrés disparaissent,
  le sol revient ; bonus (super saut, vitesse, double saut, gel, sursis) ramassés en marchant dessus ; dernier debout,
  ou gagnants ensemble à la 25e manche ; classement par ordre de chute, feux d'artifice ; stats `mj.blockparty.*` ;
  **trois cartes dessinées par le code** au vote : la Boîte de nuit du QG, la Fête foraine, la Plage au coucher du soleil
  (lumières qui prennent la couleur demandée, DJ et foule en mannequins) ; réglages `minijeux.yml` `jeux.blockparty`
  (remplacé tout seul s'il n'a pas été modifié, empreinte 2.8.0). Docs : GUIDE-JOUEUR § 9, ADMIN § 9, guide § 14 « Passer
  de la 2.8.0 à la 2.9.0 », DISCORD (stats), TESTING. Bancs : JUnit 899, `blockparty-banc.js tout` 202/202 (P1-P7, dont 15 bots et kill -9), B1-B12 137/137, mise à jour 2.8.0 → 2.9.0 41/41 (« Tout est en ordre ✔ »), vrai client (les trois cartes ; piste de la Boîte retouchée, plus claire). **Reste** :
  directeur artistique (salle de la Boîte sombre hors de la piste), sceptique, publier avec l'accord du propriétaire ;
  puis Cache-cache déguisé.
- **04/12/2026** (nuit, plus tard) — **2.8.0 publiée** (pack `b5f24eac…`) : Meurtre au QG (Manoir, Train de nuit, Base secrète ; meurtrier,
  détective, or → arc, pseudos cachés, morts muets), retouches du directeur artistique, sceptique (6 réparations dont `/g`
  d'un mort, aussi au Loup-Garou en rond). Bancs : JUnit 874, meurtre M1-M11, B1-B12 137/137, LG1 55/55, maj 2.7.0 → 2.8.0
  41/41. Note banc : un `⚠ GravesX désactivé` au démarrage = Maven Central en 429 (téléchargement de bstats), pas nous.
  Suite : **Block Party (2.9.0)**, `leqg38/blockparty`, `/home/user/wt-blockparty`.
- **04/12/2026** (nuit, encore plus tard) — **Contre-vérification sceptique du Meurtre au QG 2.8.0** (même branche
  `leqg37/meurtre`, rien de publié ni poussé). Réparé : détective parti (ou tombé) avant les armes → plus jamais d'arc
  du détective (l'arc tombe maintenant quand même) ; deux meurtriers, l'un abattu, l'autre parti → « les meurtriers ont
  quitté la partie » au lieu du héros ; **`/g` d'un mort (Meurtre et Loup-Garou en rond) partait à tout le serveur** →
  au salon seulement ; refus de `/msg` d'un mort du Meurtre qui parlait du « Loup-Garou » ; partie arrêtée par l'admin
  qui continuait de tourner pendant l'écran de fin (armes, or) ; morts muets pendant les résultats → ils retrouvent la
  parole ; garde-fous : balayage de l'épée, épée lancée qui traverse le complice. Bancs (TESTING.md, « Contre-vérification
  sceptique du Meurtre au QG ») : JUnit 874, Python 130 · check-config 69, `meurtre-banc.js tout` 332/333 puis M8
  31/31 (nouveaux M8-M11 : deux parties en même temps, reload, /survie au compte à rebours et aux résultats, arrêt
  admin), B1-B12 137/137, LG1 55/55, mise à jour 2.7.0 → 2.8.0 41/41. **Reste** : publier avec l'accord du propriétaire.
- **04/12/2026** (nuit, plus tard) — **2.8.0 (plugin, branche locale `leqg37/meurtre`, /home/user/wt-meurtre, rien de
  publié ni poussé)** : le **Meurtre au QG** aux mini-jeux (jeu `meurtre`, `fr.leqg.minijeux.jeux.meurtre`) : 3 à 15
  joueurs, rôles secrets (meurtrier, détective, innocents ; deux meurtriers en option à partir de 12), armes au bout de
  10 s, épée lancée qui revient, bavure du détective (les deux meurent, l'arc tombe et brille, un innocent peut le
  ramasser), 10 lingots d'or = un arc, boussole du meurtrier à la fin, pseudos cachés, morts spectateurs muets pour les
  vivants (chat et vocal des morts), corps allongés, dénouement et bilans, stats `mj.meurtre.*` ; **trois cartes
  dessinées par le code** au vote : le Manoir du QG, le Train de nuit, la Base secrète ; réglages `minijeux.yml`
  `jeux.meurtre` (remplacé tout seul s'il n'a pas été modifié, empreinte 2.7.0). Docs : GUIDE-JOUEUR § 9, ADMIN § 9,
  guide § 14 « Passer de la 2.7.0 à la 2.8.0 », DISCORD (stats), TESTING. Bancs : JUnit 866, `meurtre-banc.js tout`
  226/226 (M1-M7, dont 15 bots et kill -9), B1-B12 137/137, mise à jour 2.7.0 → 2.8.0 41/41 (« Tout est en ordre ✔ »),
  vrai client (les trois cartes, rôles, corps, arc au sol ; Base retouchée après les captures). **Reste** : directeur
  artistique (Manoir sombre à minuit, salles de la Base peu meublées), sceptique, publier avec l'accord du propriétaire.
- **04/12/2026** (nuit, publication) — **2.7.0 publiée** (pack `a0382e40…`) : TNT Run aux mini-jeux (3 cartes : le QG,
  la Mine, les Nuages ; vote ; double saut ; anti-camping), contre-vérifié (10 réparations), bancs tntrun 304/304,
  B1-B12 137/137, LG1 55/55, mise à jour 2.6.0 → 2.7.0 rejouée. Liens donnés. Suite : **Meurtre au QG (2.8.0)**,
  branche `leqg37/meurtre`, worktree `/home/user/wt-meurtre`.
- **04/12/2026** (nuit) — **TNT Run 2.7.0 : contre-vérification sceptique faite et vérification finale au vert** (branche
  locale `leqg36/tntrun`, /home/user/wt-jeu, rien de publié ni poussé). Réparé (`d15dac7`, `4ae2a3a`) : bloc jamais tombé
  accroupi au bord d'un trou (et client qui se dit « en l'air »), doubles sauts par-dessus le mur invisible, vol et plume
  pendant les résultats, stats d'un entraînement abandonné, `joueurs-min: 1` (l'autre part au compte à rebours →
  entraînement), « X abandonne. » entre deux manches, étages remis la TNT d'abord, points courts à plus de six joueurs.
  Bancs (TESTING.md, « Contre-vérification sceptique du TNT Run ») : JUnit 841, Python 130 · check-config 69,
  `tntrun-banc.js tout` 304/304 (T1-T12), B1-B12 137/137, LG1 55/55, mise à jour 2.6.0 → 2.7.0 41/41 (« Tout est en
  ordre ✔ »). Le « 1 avertissement » parfois vu juste après la relance = TPS mesuré sur 4 à 12 ticks du démarrage,
  parti en 2 s : banc `maj-a-chaud.js` corrigé. **Reste** : publier avec l'accord du propriétaire (build-pack, liens).
- **04/12/2026** (plus tard) — **TNT Run : les 28 retouches du directeur artistique faites** (même branche
  `leqg36/tntrun`, rien de publié ni poussé) : manche jugée au tick près (`IssueManche` : plus jamais plusieurs gagnants
  quand tout le monde tombe ; manche nulle si tous tombent ensemble ; pas de point sans bloc tombé ; « Personne n'a
  gagné de manche »), « Le sol tombe ! », double saut refusé pendant que le sol tient, ordre de chute en fin de manche,
  nouvelles dans la barre d'action, salon en cercle (cadre commun), titre « Fini ! » pour un long résultat ; cartes : QG
  aux quatre couleurs franches + décor lointain + panneau « QG » au sud, Mine éclairée et ouverte au sud (enseigne
  entière au-dessus de l'étage du haut, limite des spectateurs), Nuages à la mer basse. Revu au vrai client (captures
  avant/après). Bancs : JUnit 836, `tntrun-banc.js tout` 176/176 (nouveau T7), B1-B12 137/137. **Reste** : sceptique,
  publier avec l'accord du propriétaire.
- **04/12/2026** — **2.7.0 (plugin, branche locale `leqg36/tntrun`, /home/user/wt-jeu, rien de publié ni poussé)** : le
  **TNT Run** aux mini-jeux (jeu `tntrun`, `fr.leqg.minijeux.jeux.tntrun`) : étages de sable posés sur la TNT, chaque bloc
  où l'on passe tombe 0,5 s après (sans explosion), anti-camping, sol solide 3 s au début de chaque manche, 3 manches,
  2 doubles sauts par manche (plume ou double Espace), barre de boss, tableau, bilan, revanche proposée, entraînement
  seul ; **trois cartes dessinées par le code** au vote : **le QG** (étages aux couleurs du QG, quatre tours, jardin,
  enseigne LEQG), **la Mine** (caverne, minerais, lac, échafaudage) et **les Nuages** (coucher de soleil, montgolfières,
  arc-en-ciel) ; stats `mj.tntrun.*` ; réglages `minijeux.yml` `jeux.tntrun` (remplacé tout seul s'il n'a pas été
  modifié). Docs : GUIDE-JOUEUR § 9, ADMIN § 9, guide § 14 « Passer de la 2.6.0 à la 2.7.0 », DISCORD (stats), TESTING.
  Bancs : JUnit 827, `tntrun-banc.js tout` 157/157, B1-B12 137/137, mise à jour 2.6.0 → 2.7.0 rejouée
  (`maj-a-chaud.js`, « Tout est en ordre ✔ »), vrai client (les trois cartes, retouchées après les captures).
  **Reste** : directeur artistique, sceptique, publier avec l'accord du propriétaire ; puis Meurtre au QG (2.8.0).
- **04/12/2026** — **Décision du propriétaire : les 12 mini-jeux proposés** (`docs/dev/minijeux/propositions-2026-12.md`),
  **un par un, sans s'arrêter**, en commençant par **TNT Run**, puis dans l'ordre de la liste : Meurtre au QG, Block Party,
  Cache-cache déguisé, Sky Wars, Dessine et devine, Capture du drapeau, Défense du QG, Death Run, Le Mur, Parkour et
  Dropper, Manhunt. « Prends vraiment ton temps », « un vrai truc qui fonctionne », **de belles cartes bien faites**.
  Méthode : un workflow par jeu (construire → directeur artistique au vrai client → embellir → sceptique), puis publier
  (une version par jeu : 2.7.0 TNT Run, 2.8.0 Meurtre au QG, …) et donner les liens. Script réutilisable :
  `docs/dev/minijeux/workflow-jeu.md` décrit la marche à suivre si la session change.
- **03/12/2026** (nuit, plus tard) — **2.6.0 publiée** (pack `7d3b7259…`) : Loup-Garou « en rond » aux mini-jeux (meneur
  automatique, contre-vérifié : 6 réparations, lg-rond-banc 201/201). **Bot L5 poussé** (adc71f5) : `/inventaire` en image
  (textures téléchargées chez Mojang sur le VPS, en cache), vue du ciel squaremap dans `/fiche`. Propositions de mini-jeux :
  `docs/dev/minijeux/propositions-2026-12.md`, **à présenter au propriétaire ; ne commencer que ceux qu'il choisit**.
- **03/12/2026** (nuit, encore plus tard) — **Contre-vérification sceptique de la 2.6.0** (même branche
  `leqg35/lg-tranquille`, rien de publié ni poussé). Réparé : rôles comptés dès la distribution (visibles dans `/stat`
  en pleine partie) → comptés à la fin ; chat de la meute et des morts écrit tout de suite dans la console → à la fin ;
  groupes du vocal ouverts dans un salon → fermés ; `/msg @a` d'un op passait → refusé ; clic de menu arrivé après un
  changement d'étape (« Prêt » devenu vote blanc) → ignoré ; menu du Chasseur-Maire fermé avant le successeur → reste
  ouvert. Bancs : JUnit 806, `lg-rond-banc.js tout` 201/201 (nouveau R5 : sélecteur, stats, kill -9 la nuit),
  B1-B12 137/137, LG1 55/55. **Reste** : publier avec l'accord du propriétaire.
- **03/12/2026** (nuit, plus tard) — **2.6.0 (plugin, branche locale `leqg35/lg-tranquille`, /home/user/wt-lgt, rien de
  publié ni poussé)** : le **Loup-Garou « tranquille »** aux mini-jeux (jeu `loupgarou`, `fr.leqg.minijeux.jeux.loupgarou`,
  conception `docs/dev/LOUP-GAROU.md` § 17) : en rond autour d'un feu de camp dans un village du QG, meneur automatique
  (`Meneur`, pur), titres + chat + bossbar, menus (livre), dormeurs aveuglés, loups en rouge, salles de chat et de vocal
  (`fr.leqg.social.SallesJeu`, `VoiceRouter.entend`), `/msg` refusé, modes simple/normal/max (ou vote), 5 à 15 joueurs,
  stats `mj.loupgarou.*` ; réglages `minijeux.yml` `jeux.loupgarou` (remplacé tout seul s'il n'a pas été modifié).
  Docs : GUIDE-JOUEUR § 9, ADMIN § 9, guide § 14 « Passer de la 2.5.3 à la 2.6.0 », TESTING. Bancs : JUnit 802,
  `lg-rond-banc.js` R1 75, R2 35, R3 25, R4 10, B1-B12 137/137, LG1 55/55, guide § 14 rejoué (« Tout est en ordre ✔ »),
  vrai client (arène, menus, nuit). **Reste** : contre-vérification sceptique, publier avec l'accord du propriétaire.
- **03/12/2026** (nuit) — **2.5.3 publiée** (pack `ca348acd…`, ressources `7322700884e6`) : ops `inventaire`/`fiche`
  (admins Discord, joueur non prévenu), radio de la meute rouge. **Bot poussé en production** (017b769, accord permanent) :
  récap Minecraft du dimanche (L3, aperçu `/minecraft admin apercu-recap`), `/inventaire` et `/fiche` (L4), 126 tests.
  Suite : L5 (images), loup-garou « tranquille », puis proposer d'autres mini-jeux.
- **03/12/2026** (soir) — **Contre-vérification sceptique de la 2.5.3 et du bot L3/L4** (rien poussé ni publié).
  Plugin (`leqg34/l4-radio`) : `stats-tous` marque `loupGarou: true` les participants d'une partie pas finie, même
  déconnectés (le récap du bot ne voyait que les connectés : « Le Traître » pouvait trahir un loup) ; la fiche d'un
  joueur aux mini-jeux donne aussi son regard de survie ; refus de `/entree` pour la hauteur : « Trop haut/bas par
  rapport à ta maison » (plus « Trop loin (6 blocs) »). Bot (`minecraft-l3`, /home/user/wt-bot4) : récap sans les
  participants marqués ; `/inventaire` jamais au-delà de 6 000 caractères (un cas réel faisait 6 082 : refusé par
  Discord) ; biomes en français dans `/fiche`. Bancs : JUnit 782, npm test 126, faux bot D12 25 + D13 17 + DLG 10,
  LG1 55/55, banc du bot M0/M13/M12 22/22, guide § 14 rejoué (« Tout est en ordre ✔ »). **À dire au propriétaire** :
  la radio rouge se voit dans la main d'un loup (voulu par LOUP-GAROU.md § 0 ter : « la tenir en main trahit, comme
  l'épée » ; avant, les deux radios se ressemblaient) ; possible de la montrer rouge au seul loup s'il préfère.
- **03/12/2026** (après-midi) — **2.5.3 (plugin, branche locale `leqg34/l4-radio`, /home/user/wt-l4, rien de publié
  ni poussé)** : décisions du propriétaire du 03/12 (DISCORD.md § 11 bis) : ops Discord **`inventaire` et `fiche`** pour
  les **Administrateurs seulement**, joueur **non prévenu**, rien de journalisé ; joueur aux mini-jeux → sa **survie**
  (coffre), hors ligne → son fichier `world/players/data/<uuid>.dat` (lecteur NBT `fr.leqg.discord.Nbt`), refus
  `loupgarou` pendant une partie même pour un admin (contrat § 14.12). **Radio de la meute rouge** (`red_dye`,
  `leqg:talkie_meute[_allume]`, pack `leqg-ressources-7322700884e6`), radios allumées selon leur canal ; vue au vrai
  client. Compteurs du récap : `lg.devorations`, `lg.premiere-nuit` (`lg.votes-recus` pas fait). Réparé en route : le
  coffre de survie garde 3 cases « extra » (main secondaire d'abord). Bancs : JUnit 782, faux bot 121/121 (D12 25, D13 16,
  DLG 8), B1-B12 137/137, LG1 55/55, LG4 48/48, maj-a-chaud 2.5.2 → 2.5.3 39/39, guide § 14 rejoué (« Tout est en ordre
  ✔ »). **Reste** : le bot (`/inventaire`, `/fiche`, éphémères, admins), publier avec l'accord du propriétaire, et lui
  dire que le **Loup-Garou en temps réel n'a pas encore été testé par lui** (à essayer avec les amis).
- **03/12/2026** (plus tard) — Le propriétaire : « continue sans t'arrêter jusqu'à la fin de ce qui est prévu ». Accord
  **permanent** pour pousser chaque étape du bot sur `base-bot-roles-perso` une fois testée et contre-vérifiée. Décisions :
  `/inventaire` et `/fiche` réservés aux admins Discord, **le joueur n'est PAS prévenu** (choix explicite) ; **radio de la
  meute rouge**. Loup-garou en temps réel : pas encore testé par eux. En cours : L3 (récap du dimanche), L4 + radio rouge
  (plugin 2.5.3, `leqg34/l4-radio`, bot `minecraft-l3`). Ensuite : L5 (images), loup-garou « tranquille », puis
  **proposer** d'autres mini-jeux (ne commencer que ceux qu'il accepte).
- **03/12/2026** — **2.5.2 publiée** (pack `536ebb87…`) : la vraie tête du skin sur la carte `/stat` (champ `skin` dans
  `stats`/`stats-tous`, skins SkinsRestorer compris, `stats/skins.json`). Bot : branche `minecraft-skin` (abd5375 + 86b2c2d,
  92 tests), **poussée en production** avec l'accord du propriétaire (a8be22c, fusion avec les nouveaux graphismes 511c501 de l'autre discussion).
- **03/12/2026** — **2.5.2 (plugin, branche locale `leqg33/skin`, /home/user/wt-tete, rien de publié ni poussé)** :
  le propriétaire voit une tête qui n'est pas son skin sur la carte de `/stat` (le bot dessinait une tête tirée de
  l'UUID). `stats` et `stats-tous` donnent maintenant `skin {url, modele}` : la propriété `textures` du profil (celle
  que SkinsRestorer remplace), gardée par joueur dans `plugins/LEQG/stats/skins.json` (`fr.leqg.core.stats.Skins`),
  seulement `textures.minecraft.net`. Aucun fichier de réglages ne change. Contrat : `docs/dev/DISCORD.md` § 14.10 ;
  guide § 14 « Passer de la 2.5.1 à la 2.5.2 ». Bancs : JUnit 774, D11 16/16, D7 35/35, B1-B12 137/137,
  `maj-a-chaud.js` 2.5.1 → 2.5.2 39/39. **Reste** : le bot (tête dessinée depuis l'URL, repli Mojang puis tête
  générée), publier les deux avec l'accord du propriétaire. Puis **contre-vérification sceptique** (bot `minecraft-skin`
  dans /home/user/wt-bot3) : skin par défaut (`/skin clear`) oublié au lieu de garder l'ancien ; bot : adresse vérifiée à
  la lettre comme le plugin, connexion fermée pour une image trop grosse. Bancs dans `docs/dev/TESTING.md`
  (« Contre-vérification sceptique de la 2.5.2 »). Rien de poussé ni publié.
- **02/12/2026** (fin d'après-midi) — **2.5.1 publiée** (pack `7279b946…`) : liaison Discord↔Minecraft (`/discord lier`,
  code tapé sur Discord, outils admin), compteurs du QG (`fr.leqg.core.stats`), `/stat`. Côté Minestrator : 2.5.0 installée,
  `discord.yml` allumé (3e port pris) par la discussion « ordinateur » ; **le `.env` du bot n'est pas encore rempli** (le Mac
  n'a pas accès au VPS : clé SSH sur le PC Windows du propriétaire). Puis (soir) : le propriétaire a rempli le `.env` depuis son PC
  Windows, **lien en marche** (IP vue = VPS), **2.5.1 installée**. Avec son accord, **bot L2 poussé** sur
  `base-bot-roles-perso` (3b2529b) ; MP au joueur lié/délié par un admin : **oui** (confirmé, passe outre `dm_disabled`).
- **02/12/2026** (nuit) — **Contre-vérification sceptique de la L2** (plugin `leqg32/discord-l2`, bot `minecraft-l2`,
  rien poussé ni publié). Réparé : délier par pseudo visait le pseudo gardé dans le lien (après un changement de
  pseudo, le mauvais joueur) ; `/me` compté comme message privé ; instantané de 20 h qui pouvait rester bloqué ;
  bot : `/minecraft compte` contre la 2.5.0, test de la vraie permission Administrateur, banc `compat-plugin-250.js`.
  Nouveau banc `sceptique-l2.js` (vraie partie de Loup-Garou, `liens.yml` abîmé, kill -9, 110 joueurs). Tous les
  bancs au vert (tableau dans `docs/dev/TESTING.md`). **Reste** : essai sur le vrai Discord, publier et fusionner le
  bot avec l'accord du propriétaire ; lui dire que, s'il a allumé `discord.yml` en 2.5.0, la mise à jour laisse un
  avertissement à enlever à la main (guide § 14), et que le MP du bot passe malgré `dm_disabled`.
- **02/12/2026** (soir, plus tard) — **Discord L2 côté plugin, 2.5.1** sur la branche locale `leqg32/discord-l2`
  (/home/user/wt-dc2, **rien de publié, rien poussé**) : liaison des comptes (`/discord lier|delier` en jeu, code à
  usage unique ; ops `lier`, `delier`, `admin-lier`, `admin-delier`, `liens` ; événements `lien`/`delien` marqués
  `equipe: true` pour le salon de l'équipe seulement ; avis au joueur en jeu, à la connexion s'il était absent) et stats
  (`fr.leqg.core.stats` : compteurs du QG, survie séparée des mini-jeux, instantanés à 20 h ; ops `stats`,
  `stats-tous`). Contrat pour le bot : `docs/dev/DISCORD.md` § 14.8-14.11. **Découverte** : le coffre de survie remet
  déjà les stats sans sous-type (morts, sauts…) au retour des mini-jeux ; seules les stats à sous-type (blocs, objets,
  créatures) sont à retirer. Paper 26.3 : le fichier des stats est dans `world/players/stats` (le dossier « monde »
  de Bukkit est `world/dimensions/…`). **Reste** : contre-vérification, le bot (L2 : `/minecraft`, `/stat`), publier
  avec l'accord du propriétaire.
- **02/12/2026** — Accord du propriétaire : **bot Minecraft L1 poussé** sur `base-bot-roles-perso` (90844af, 61 tests OK).
  Reste : le propriétaire installe la 2.5.0, réserve le 3e port, remplit le `.env` (MC_*) ; essai final ensemble, puis L2.
- **02/12/2026** (midi) — **2.5.0 publiée** (pack `2b8ad60d…`) : module `discord` (désactivé par défaut), L1 contre-vérifiée
  (attaques 55/55, maj-guide-250 42/42, B1-B12 et modération avec le module actif). **Bot** : branche locale `minecraft`
  de `/home/user/bot-leqg` (worktree `/home/user/wt-bot`, b1fd9c5 + 90844af, 61 tests, banc 39/39) **en attente de
  l'accord du propriétaire** pour être fusionnée dans `base-bot-roles-perso` (production auto en 5 min). Si le conteneur
  est recyclé, cette branche est perdue : la sauver (bundle) avant. Puis essai final sur le vrai Discord, puis L2.
- **02/12/2026** (soir) — **Contre-vérification sceptique de Discord L1** (plugin `leqg31/discord`, bot `minecraft`,
  rien poussé). Réparé : une seule IP qui envoie lentement bloquait le bot (4 connexions max par IP, lenteur = échec),
  console noyée par une attaque depuis beaucoup d'adresses (5 lignes / 10 min), rejeu possible après `leqg reload`
  avec changement de port ; bot : fausse alerte « horloge » au redémarrage (alerte à la 3e). Bancs au vert (tableau
  dans `docs/dev/TESTING.md`, « Contre-vérification sceptique de la L1 ») dont la mise à jour 2.4.1 → 2.5.0 rejouée
  (`maj-guide-250.js` 42/42). **Reste** : IP vue derrière le port dédié Minestrator, essai sur le vrai Discord,
  publier (build-pack) et fusionner le bot, avec l'accord du propriétaire.
- **02/12/2026** (plus tard) — **Discord L1 côté plugin, 2.5.0** sur la branche locale `leqg31/discord`
  (/home/user/wt-dc, **rien de publié, rien poussé**) : module `fr.leqg.discord` désactivé par défaut (`discord.yml`),
  API chiffrée `POST /leqg/v1` (serveur HTTP maison, AES-256-GCM + HKDF, anti-rejeu, anti-force brute, filtre IP),
  ops `etat` et `evenements`, journal `discord/evenements.jsonl`, plantage vu après coup, `leqg discord diag|secret
  [nouveau]|debloquer` ; contrat pour le bot : `docs/dev/DISCORD.md` § 14 ; client de référence et vecteurs communs
  dans `tools/dev/discord/`. Bancs : JUnit 716, faux bot D1-D5/D10/DS 80/80, DJ 6/6, B1-B12 137/137 et `moderation.js`
  60/60 avec le module actif. Compteurs LEQG et instantanés reportés en L2 (2.5.1). **Reste** : contre-vérification,
  le bot (branche `minecraft` de bot-leqg), puis publier avec l'accord du propriétaire.
- **02/12/2026** — **2.4.1 publiée** (pack `7b45b002…`, commit 12570bf) : BedWars (lit à découvert, 3 cartes, vote),
  mise à jour à chaud (`plugins/update/` + `leqg redemarrer`), maintenance persistante avec choix (rester / redémarrer /
  arrêter), kick / ban / warn et écrans LEQG. Liens donnés au propriétaire. **Suite : Discord L1** (logs du serveur,
  `docs/dev/DISCORD.md` § 10 et § 11 bis) : plugin **2.5.0** (module `discord`, branche locale `leqg31/discord`), bot sur
  la branche locale `minecraft` de `bot-leqg` (jamais poussée sur `base-bot-roles-perso` sans accord). Le « Loup-garou
  tranquille » prendra le numéro suivant.
- **01/12/2026** (nuit, plus tard) — **Contre-vérification de la 2.4.1 complète** sur `leqg30/integration` (rien de
  publié). Fusion vérifiée branche par branche (code Java intact). Réparé : `maintenance 1h redemarrer` (commande
  courte) faisait une maintenance immédiate avec « redemarrer » pour raison → passe à `leqg maintenance` ; « rester »
  pendant un compte à rebours de maintenance n'annonce plus « annulée : on continue de jouer » ; `maintenance off`
  prévient si un compte à rebours remettra la maintenance. Mise à jour 2.4.0 → 2.4.1 rejouée selon le guide § 14
  (`plugins/update/` serveur allumé 38/38, arrêt classique 33/33, `maj-guide-241.js`) ; nouveaux bancs R1-R4 57/57 ;
  tous les autres bancs au vert (tableau dans `docs/dev/TESTING.md`, « Contre-vérification de la 2.4.1 complète »).
  **Reste** : publier (build-pack, commit du zip, push) et donner les liens ; faire confirmer au propriétaire
  « Arrêter » (Minestrator relance) et le compte à rebours d'1 minute du menu.
- **01/12/2026** (nuit) — Sur `leqg30/integration` (2.4.1, pas encore publiée) : **choix de la maintenance et de la
  fin du compte à rebours** (demande du propriétaire). `leqg maintenance` (et ⚒ Maintenance de `/admin`) : durée
  (15 min, 30 min, 1 h, 2 h, indéterminée) puis **Rester allumé / Redémarrer / Arrêter** (compte à rebours d'1 min) ;
  texte : `leqg maintenance <durée|indeterminee> [rester|redemarrer|arreter [compte]] [raison]`. `leqg redemarrer` :
  menu en jeu, et `leqg redemarrer 10m arreter|redemarrer|maintenance [durée] …` (seul le 1er mot après la durée est
  le choix). La maintenance est écrite sur le disque avant les départs : elle tient après chaque redémarrage (et
  kill -9) jusqu'à sa fin. Banc `maintenance-choix.js` 72/72, JUnit 679, vrai client vu. **À dire au propriétaire** :
  sur Minestrator, « Arrêter » depuis LEQG est relancé tout seul (il revient en maintenance) ; pour un vrai arrêt,
  bouton Arrêter du panneau.
- **01/12/2026** (soir) — **Après la 2.4.1 : lien avec le bot Discord « le QG »** (dépôt `Agentleo23/bot-leqg`, code
  sur la branche `base-bot-roles-perso` ; le bot se **met à jour tout seul toutes les 5 min** depuis sa branche sur un VPS
  (pm2) : ne jamais y pousser sans l'accord du propriétaire ; une autre discussion travaille aussi sur le bot). Demandes :
  salon de logs du serveur Minecraft (démarré, arrêté, redémarré, maintenance, mise à jour, plantage) ; **lier son compte
  Discord à son compte Minecraft** ; statistiques (tout ce qui peut se compter) avec `/stat` (les siennes), `/inventaire` ;
  **récap Minecraft tous les dimanches à 20 h** avec les autres stats du bot (qui est mort le plus, etc., drôle) ;
  commandes réservées aux admins Discord (pas de console depuis Discord). `/screen` (voir l'écran d'un joueur) : impossible
  sans mod espion côté joueur → proposé à la place une fiche « état du joueur » (position sur la carte, vie, inventaire,
  activité), annoncée aux joueurs (transparence). Conception : `docs/dev/DISCORD.md` (écrite et contre-examinée, questions au § 11).
- **01/12/2026** (après-midi) — Demandes du propriétaire, en cours pour la **2.4.1** (trois chantiers locaux, à fusionner
  ensemble) : (a) BedWars (`leqg27/bedwars`, /home/user/wt-bw) : lit au centre à découvert, 3 cartes dont une grande
  10-15 joueurs ; (b) **mise à jour à chaud** (`leqg28/maj-a-chaud`, /home/user/wt-maj) : Minestrator **relance tout seul**
  le serveur quand le plugin l'arrête (il croit à un crash) → `redemarrage.fin: redemarrage` par défaut, et remplacer
  `LEQG.jar` serveur allumé puis `leqg redemarrer 15m mise à jour` doit marcher (classes et ressources chargées au
  démarrage) ; (c) **maintenance + sanctions** (`leqg29/moderation`, /home/user/wt-mod) : `/maintenance`, kick, ban
  temporaire, warn, beaux écrans de déconnexion LEQG. **Après la fusion, à faire** : `leqg maintenance` (et le menu
  /admin) ouvre un choix : durée (15 min, 30 min, 1 h, 2 h, indéterminée) puis action : **rester allumé** (liste blanche
  LEQG), **redémarrer** ou **arrêter** (compte à rebours) ; à la fin de `leqg redemarrer` aussi : redémarrer / arrêter /
  maintenance. **La maintenance reste active après chaque redémarrage tant que son temps n'est pas fini** (ne pas oublier).
- **01/12/2026** — **2.4.0 publiée : Loup-Garou en temps réel dans la survie** (module `loupgarou`, conception
  `docs/dev/LOUP-GAROU.md`, branche `leqg26/loupgarou` fusionnée). `/maison`, `/entree`, `/mairie`, `/lg creer|rejoindre|
  lancer|vote|pause|reprendre|quitter…`, 12 rôles, modes simple/normal/max/perso, objets de rôle (Griffes, longue-vue,
  potions, bouclier, arc, cœur de Cupidon), deux radios (village le jour, meute), pseudos/barre de repérage/squaremap
  cachés, morts invisibles et inaudibles pour les vivants, tombe décor devant l'entrée, zone limite, nuit non sautée.
  Bancs : LG1 52, LG2 18, LG3 40, LG4 47, LG5 19, LG6 51, LG7 60, sceptique-240 55/55 (après réparations : dégâts sans
  auteur, objets du jeu dans l'artisanat, zone par le Nether, joueur parti, pause oubliée), B1-B12 137/137, 609
  unitaires ; mise à jour 2.3.1 → 2.4.0 rejouée. Vrai client : pseudos cachés, barre « Jour 1 », Tab sans « ● », mort
  invisible, tombe « Ici repose … », tout rendu à la fin (couleurs, points, objets, tombe). **À confirmer avec le
  propriétaire** : les skins permettent de se reconnaître sans pseudo ; un mort reste muet pour les joueurs hors
  partie ; les deux radios ont le même modèle 3D. **Suite** : BedWars (lit au centre à découvert, plusieurs cartes dont
  une grande pour 10-15 joueurs), puis proposer d'autres mini-jeux.
- **30/11/2026** (nuit, notes du propriétaire pour le 01/12, il a testé les mini-jeux : « c'est parfait ») — **Ordre de
  travail à partir du 01/12 à 7 h** : (1) **loup-garou en temps réel (2.4.0)** ; (2) **BedWars, corrections** : le lit
  au **centre de la base, à découvert** (plus dans une alcôve protégée), rien autour : c'est aux joueurs de poser des
  blocs autour pour le protéger, comme un BedWars normal ; puis **plusieurs cartes BedWars**, dont **une plus grande
  pour 10 à 15 joueurs** (plusieurs générateurs d'émeraudes et de diamants) ; (3) **Build Battle** : rien à corriger
  pour l'instant (pas encore testé par le propriétaire) ; (4) seulement quand **tout le reste est fini** : chercher
  d'autres mini-jeux connus sur internet, les **proposer** au propriétaire, et ne commencer que ceux qu'il accepte.
- **30/11/2026** (nuit, plus tard) — **2.3.1 publiée** : version du serveur dans le MOTD (ajoutée à la volée au ping,
  `{version}` possible) et en bas de Tab (`VersionServeur`) ; **SkinsRestorer 15.12.6** ajouté par le propriétaire
  (guide § 5 et § 14) : vérifié au vrai client (`/skin set Notch` instantané, menu `/skins` en français avec les skins
  conseillés, `sr createcustom`, « ● Pseudo » et tableau gardés après un changement de skin). Prochaine étape :
  **loup-garou en temps réel (2.4.0), feu vert du propriétaire, à commencer le 01/12 à 7 h** (rappel programmé ;
  conception `docs/dev/LOUP-GAROU.md`, sections 0 bis et 0 ter font foi ; radios validées).
- **30/11/2026** (nuit) — **2.3.0 publiée** : BedWars (carte « QG ») + Build Battle (« le QG dans les nuages », retouches
  du directeur artistique vérifiées au vrai client) + couleurs de la barre de repérage (`/couleur`, « ● Pseudo » dans
  Tab). Contre-vérification (le sceptique s'est arrêté sans rapport, reprise à la main) : deux réparations (point
  d'entrée au Nether rendu après un mini-jeu, `EntreeNether` ; pas de victoire par forfait pendant les résultats du
  Build Battle). Bancs sur la version finale : sceptique N1-N6/W4-W5 331/331, B1-B12 137/137 (avec `jeux.essai.visible:
  true`, nécessaire à B4), couleurs 15/15, mise à jour 2.2.1 → 2.3.0 rejouée 24/24 (MAJ), BB1-BB5 112/112, unitaires 496.
  Suite : 2.3.1 (branche `leqg25/skins` : version dans le MOTD et Tab faite ; SkinsRestorer à tester et documenter).
- **30/11/2026** (soir) — Nouvelle session. 2.3.0 fusionnée (`leqg23/integration` : BedWars + Build Battle, carte du
  Build Battle retouchée et vérifiée au vrai client, BB1-BB5 112/112), sceptique en cours. Demandes du propriétaire,
  **dans cet ordre** : (1) **2.3.0** + correction « couleurs » (chaque joueur a une couleur fixe sur la barre de
  repérage, « ● Pseudo » de cette couleur dans Tab, `/couleur` ; branche `leqg24/couleurs`, banc
  `couleurs-repere.js` 15/15) → publier ; (2) **2.3.1** : changer de skin en jeu avec **SkinsRestorer 15.12.6**
  (GPL-3.0, Modrinth `ziIzW16f`, SHA-1 `a995f863…`, existe en français) + **version du serveur dans le MOTD et dans
  Tab** (`VersionServeur`, branche `leqg25/skins`) → publier ; (3) **demander son accord** avant de commencer le
  loup-garou ; (4) **2.4.0 = Loup-garou « en temps réel » dans la survie (PRIORITÉ)** : sur la vraie carte de survie,
  le jour de Minecraft = le jour du jeu, la nuit les loups vont vraiment attaquer ; pseudos (name tags) cachés pendant
  la partie ; chacun déclare sa maison (`/lg maison`), un lieu de rendez-vous (mairie) ; les rôles agissent en se
  déplaçant dans le monde ; vocal réaliste (la nuit, les loups ont leur groupe) ; tous les rôles des vraies règles,
  composition choisie au lancement avec des modes tout prêts (simple, normal, max) ; les morts parlent entre eux et
  peuvent quitter la partie. Proposer les règles détaillées au propriétaire avant de coder ; Précisions du propriétaire :
  c'est **toujours la survie** pendant la partie (on casse du bois, on joue normalement) ; **une zone limite** (grande,
  autour de la mairie) pour ne pas aller trop loin ; **la nuit, il faut aller dormir** (chez soi) ; un mort du jeu a
  **une tombe devant sa maison** (« ici repose… », décor retiré à la fin) et **continue sa survie, invisible et
  inaudible pour les vivants de la partie** (les morts se voient entre eux) ; une partie dure **1 h à 1 h 30**
  (conception en cours : `docs/dev/LOUP-GAROU.md`) ; (5) **2.5.0 = Loup-garou
  « tranquille » aux mini-jeux** (en rond, meneur automatique). TNT Run, Block Party, Parkour, Sky Wars, Cache-cache
  passent après.
- **30/11/2026** — Limite hebdomadaire atteinte en pleine 2.3.0. BedWars fini et carte retouchée
  (`leqg22/bedwars-carte` 02513f3), Build Battle fini mais carte pas retouchée (`leqg21/buildbattle` 82c675d), fusion
  et sceptique pas faits. Branches sauvées dans `wip/leqg-2.3.0-en-cours.bundle`, rapports dans
  `docs/dev/reprise/`, page des amis dans `docs/presentation/page-amis.html`. Suite : `docs/dev/REPRISE.md`.
- **29/11/2026** (nuit) — **2.2.1 publiée** : vrais sons de talkie-walkie CC0 (Freesound : LukaCafuka 760245,
  SEF7 701314 et 701326 ; provenance dans `plugin/src/main/resources/sons/PROVENANCE.txt`, refaits par
  `tools/ressources/sons_radio.py --verifier`), style « clic » par défaut (ou « bip »), volume 0.18 = 15 dB sous une
  voix ; grésillement coupé ; clics de l'émetteur à 0.06. Contre-vérifiée (`leqg20/son-radio-r`), mise à jour
  2.2.0 → 2.2.1 rejouée (voix.yml remplacé, « Tout est en ordre ✔ »). Pas d'écoute possible sur le banc : demander
  l'avis du propriétaire (début et fin du style « clic » se ressemblent ; `fin: bip` possible).
- **29/11/2026** (nuit) — Le propriétaire veut **BedWars et Build Battle en priorité**, écrits par nous, avec
  de **belles cartes sur le thème du QG** (« prends du temps »). Numérotation : **2.3.0 = BedWars + Build Battle**,
  2.4.0 = TNT Run, Block Party, Parkour (début mis de côté, non testé : branche locale `leqg19/jeux`, commit
  `fd860bd`), 2.5.0 = Sky Wars, Cache-cache. Workflow : construire (`leqg21/bedwars`, `leqg21/buildbattle`) →
  directeur artistique → embellir → fusion `leqg21/integration` + sceptique. La 2.2.1 (son de la radio) est à
  fusionner avant de publier la 2.3.0.
- **29/11/2026** (soir, plus tard) — Le propriétaire trouve le grésillement de la radio **beaucoup trop fort** et
  demande de vrais sons de radio trouvés sur internet (clic de début et de fin, clair, bas). En cours : 2.2.1 sur la
  branche locale `leqg20/son-radio` (sons CC0/domaine public uniquement, provenance notée, niveau ≥ 12 dB sous la
  voix). En parallèle : 2.3.0 (TNT Run, Block Party, Parkour) sur `leqg19/jeux`. Quand la 2.3.0 sera prête, y
  fusionner la 2.2.1 (version, empreintes PublishedConfigs de voix.yml 2.2.1).
- **29/11/2026** (soir) — **2.2.0 publiée** : fondation des mini-jeux (coffre de survie, espaces, gardes, salon
  `leqg:minijeux`, arènes jetables, `/minijeux`, `/survie`, `/qg`, `leqg minijeux …`, `leqg coffre …`) + **Spleef**.
  Deux contre-vérifications : bug critique (deux parties) réparé, puis recettes gagnées à la reconnexion et trident
  à Loyauté perdu au départ réparés (`leqg18/minijeux-r2`, 7d87a72). Bancs B1-B12 137/137, S1-S10 227/227 ; mise à
  jour 2.1.0 → 2.2.0 rejouée avec le pack final (« Tout est en ordre ✔ », B1+B6 24/24). Suivant : 2.3.0 (TNT Run,
  Block Party, Parkour).
- **29/11/2026** (plus tard) — 2.2.0 construite : fondation (`leqg18/fondation`, B1-B12 OK) + Spleef
  (`leqg18/spleef`). Le sceptique a trouvé un bug **critique** (deux parties en même temps : un joueur qui quittait la
  1re puis rentrait en survie pendant le compte à rebours de la 2e perdait son inventaire de survie et pouvait mourir
  en survie), réparé sur `leqg18/minijeux-r` (c155097 : `Presence`, `Partie.dansLArene`, `quitterLesParties`).
  **Règle d'or du code de jeu** : ne jamais prendre « la première partie qui contient le joueur » ; quitter toutes
  ses parties sur /survie, /qg quitter ou déconnexion ; vérifier `partie.dansLArene(p)` avant de toucher un joueur.
  Deuxième sceptique en cours avant publication (rien n'est publié : le propriétaire est en 2.1.0).
- **29/11/2026** — Le propriétaire lance la phase 2 (« continue pour les mini-jeux »). Numérotation décalée :
  **2.2.0 = fondation (coffre de survie, espaces, gardes, salon, cadre de jeu) + Spleef**, 2.3.0 TNT Run / Block
  Party / Parkour, 2.4.0 Build Battle, 2.5.0 BedWars, 2.6.0 Sky Wars / Cache-cache. Question Build Battle/BedWars
  (nos versions ou plugins) à poser au moment d'y arriver. Travail en cours sur les branches locales
  `leqg18/fondation`, `leqg18/spleef` (puis `leqg18/minijeux-r` si réparations), workflow construire → Spleef →
  sceptique (plantages injectés) → réparer.
- **29/11/2026** (matin) — **2.1.0 publiée** : talkie-walkie en 3D (pack de ressources LEQG proposé à la connexion,
  custom_model_data `leqg:talkie` / `leqg:talkie_allume`, cristal d'écho pour qui refuse), grésillement réaliste
  (« kshh » 80 ms / « kshhhh » 200 ms dans l'audio de Simple Voice Chat, clic doux pour l'émetteur, plus de
  note_block), `leqg redemarrer <durée>` (compte à rebours, barre de boss, titres ; finit par un arrêt sur
  Minestrator), menu admin `/admin` (joueurs, serveur, monde, liste blanche). Mise à jour 2.0.1 → 2.1.0 rejouée avec
  le pack final (config.yml, survie.yml, voix.yml remplacés, « Tout est en ordre ✔ »). Vérifié aussi avec un vrai
  client (menus, pack, compte à rebours). Pas de micro sur le banc : la radio est testée avec de faux clients vocaux.
- **29/11/2026** (nuit) — **2.0.1 publiée** : talkie-walkie = 1 bâton sur 1 planche (grille 2×2, tag
  `#minecraft:planks`, aucun conflit avec les 1282 recettes vanilla et des datapacks : `tools/dev/recettes-conflits.py`),
  vocal 25 / chuchotement 4 dans le pack, nuit seulement si tout le monde dort ; mise à jour depuis la 2.0.0 rejouée
  (voix.yml et survie.yml remplacés tout seuls, gamerule 33 → 100, « Tout est en ordre ✔ »). Le modèle 3D du talkie
  (pack de ressources) est fait et relu ; l'intégration dans le plugin et les sons de radio réalistes = 2.1.0.
- **28/11/2026** (nuit, plus tard) — Le propriétaire et ses amis jouent sur Minestrator (« tout fonctionne bien »).
  Demandes : vocal 16 / chuchotement 4 (il l'a modifié à la main dans `plugins/voicechat/voicechat-server.properties`)
  et recette du talkie-walkie simple → 2.0.1 en cours sur la branche locale `leqg14/radio-simple` (workflow :
  construire, contre-vérifier, réparer). La vérification complète à la lettre de la 2.0.0 a été arrêtée : la refaire
  sur la 2.0.1 publiée.
- **28/11/2026** (nuit) — **Phase 1 livrée en « express »** (choix du propriétaire, ses amis attendaient) : tout
  fusionné (`leqg11/survie-r`, `leqg11/monde-r`, `leqg12/doc-*`), plugin 2.0.0 construit proprement (`mvn clean`),
  pack serveur `47742272…` et pack joueur « LEQG » publiés, guide Minestrator réécrit (graine conseillée `leqg`).
  Vérifié : tests hors jeu, réparations testées sur banc et vrai client, et un test rapide du pack fusionné sur un
  serveur neuf monté comme sur Minestrator (4 lignes de datapacks, `leqg diag` « Tout est en ordre ✔ », graine,
  carte limitée à Surface/Nether/End, vocal, Chunky). **Reste à faire** : la répétition complète du guide à la
  lettre avec un vrai client et la relecture des docs ; corriger ce qu'elle trouve par une mise à jour (§ 12).
- **28/11/2026** (soir) — Phase 1 : `leqg11/survie` et `leqg11/monde` construites et contre-vérifiées (problèmes
  mineurs seulement, réparations en cours sur `leqg11/survie-r` et `leqg11/monde-r`). Le propriétaire retire les
  datapacks de Stardust Labs (licence anti-IA) : ensemble final Tectonic + Dungeons and Taverns + Towns and Towers.
  Docs utilisateur en réécriture (branches locales `leqg12/doc-guide`, `leqg12/doc-admin`, `leqg12/doc-joueurs`).
- **28/11/2026** — Recherche et conception des mini-jeux terminées (`docs/dev/MINIJEUX.md`) ; plan à présenter au
  propriétaire une fois la phase 1 livrée.
- **28/11/2026** — Le propriétaire abandonne l'histoire « La Brume » (archivée au commit `7af751c`) pour
  « LEQG — Survie », avec ses choix : PvP oui, Phantoms oui, carte web oui. Phase 1 lancée (branches locales
  `leqg11/survie` et `leqg11/monde`). Phase 2 (mini-jeux, isolation totale de la survie) prévue juste après.
  Hébergement : Minestrator MyBox 8 (guide écrit et testé à la lettre pour La Brume ; à adapter à la Survie).
- **28/11/2026** (plus tôt) — La Brume terminée et vérifiée : 438 tests JUnit, 65 tests de scripts, 39 contrôles de
  configuration, répétition Docker avec l'image réelle, vrai client ; pack `cebaa10b…` publié.
