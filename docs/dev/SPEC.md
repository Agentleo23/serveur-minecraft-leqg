# LEQG — Spécification technique (contrat entre modules)

> Document de travail pour les développeurs (humains ou agents). Les docs joueurs/admin sont ailleurs dans `docs/`.

## 0. Vue d'ensemble

Serveur Minecraft **Java 26.3**, logiciel **Paper 26.3** (builds 263 et 264 testés), **Java 25**.
Un seul plugin maison : **LEQG** 2.4.0, édition **« LEQG — Survie »** (`plugin/`, Maven, package `fr.leqg`), plus
des plugins tiers : **Simple Voice Chat** (`voicechat`, 2.6.27, API `de.maxhenkel.voicechat:voicechat-api:2.6.27`) et
**GravesX** (tombes), et ce qu'installe le pack serveur (voir `docs/DEPLOIEMENT-MINESTRATOR.md`).
Les joueurs installent seulement Fabric + le mod Simple Voice Chat (client) : le reste du jeu est vanilla.

Concept : une **survie vanilla entre potes** (5-6 joueurs), dans un monde plus beau à explorer. Les règles de
Minecraft ne changent pas (PvP, phantoms, difficulté : ceux du serveur ; le Nether et l'End sont ouverts dès le
début). Le plugin habille la partie et l'administre :

- **survie** : tableau à droite de l'écran (coordonnées, direction, biome, jour, joueurs en ligne ; `/hud`), en-tête et
  pied de la liste des joueurs, accueil à la connexion, pourcentage de dormeurs pour passer la nuit ;
- **chat** : chat écrit de proximité (`!` ou `/g` pour tout le monde), filtre d'insultes, `/mute`, mode écoute ;
- **voice** : vocal de proximité (Simple Voice Chat), talkie-walkie, écoute admin et mute vocal ;
- **minijeux** : un monde de mini-jeux à part (§ 7) ;
- **loupgarou** : le Loup-Garou en temps réel, posé sur la survie (§ 7 bis) ;
- **noyau** : administration (`/leqg`), diagnostic, sauvegarde robuste de l'état, mode sécurité, mises à jour des
  fichiers de configuration, au revoir en français à l'arrêt.

L'ancienne édition, **« La Brume »** (survie à chunks, offrandes, chapitres, PNJ, quêtes : plugin 1.0.0), reste dans
l'historique git (commit 7af751c et avant).

## 1. Environnement de dev

- JDK 25 : `/opt/jdk25` → `export JAVA_HOME=/opt/jdk25 PATH=/opt/jdk25/bin:$PATH`
- Build : `cd plugin && mvn -q -B package` (hors ligne : `-o`) → `plugin/target/LEQG-2.2.1.jar` (tests JUnit 5 inclus).
- API : `paper-api 26.3.build.263-stable` (Adventure **5.2.0**), `voicechat-api 2.6.27`. Pour vérifier une API :
  jars dans `~/.m2/repository/...` → `javap -cp <jar> <classe>`.
- Banc de test : voir `TESTING.md` (même dossier).

### Faits vérifiés sur Paper 26.3 (builds 263 et 264)
- `plugin.yml` classique avec `api-version: '26.3'` : OK. Commandes enregistrées EN CODE via
  `plugin.registerCommand(name, description, aliases, BasicCommand)` (on étend `fr.leqg.core.command.LeqgCommand`).
  À appeler dans `enable()` (pendant onEnable). Ne PAS ajouter de commandes dans plugin.yml.
- Les trois dimensions du monde principal sont rangées sur le disque dans `world/` et `world/dimensions/minecraft/`
  (`the_nether`, `the_end`), mais leurs noms Bukkit restent **`world`, `world_nether`, `world_the_end`** (clés
  `minecraft:overworld`, `minecraft:the_nether`, `minecraft:the_end`).
- Les **règles de jeu sont par monde** : `players_sleeping_percentage` posée sur `world` ne change pas celle de
  `world_nether`. Classe `org.bukkit.GameRules` (ex. `GameRules.PLAYERS_SLEEPING_PERCENTAGE`) avec
  `world.setGameRule(rule, value)` / `world.getGameRuleValue(rule)`. Valeur par défaut de Minecraft : 100.
- Temps : horloges de monde (`World#getDefaultClock`, `getFullTime(WorldClock)`) ; `World#getFullTime()` de la surface
  donne le temps total (nuits sautées comprises) ; `time add 24000` avance d'un jour. En 26.3, `time query daytime`
  n'existe plus : `time query day` répond « Timeline minecraft:day is at N tick(s) ».
- Biomes : `World#getBiome(x, y, z)` (y borné à la hauteur du monde) ; `Biome` est une entrée de registre (biomes d'un
  pack de données compris : `<pack>:<nom>`) ; `biome.key()` donne la clé.
- `Component.translatable(clé, repli)` (Adventure 5) : le client affiche la traduction de sa langue (« Rivière »,
  « Terres désolées du Nether » en français) ou, s'il ne connaît pas la clé (biome d'un pack de données), le texte de
  repli. Les packs de données du monde de LEQG n'ajoutent aucun biome : le repli n'est vérifié que par les tests
  JUnit (`BiomeNamesTest`, `SidebarViewTest`).
- Tableau des scores par joueur (`ScoreboardManager#getNewScoreboard`, `Objective#numberFormat(NumberFormat.blank())`,
  `Score#customName(Component)`) : rendu correct dans le vrai client ; les équipes du tableau principal n'y sont pas,
  ni ce qu'il affiche dans la liste des joueurs et sous les pseudos (on recopie tout cela, §4). `Criteria.DUMMY` et
  les autres constantes de `Criteria` demandent un serveur lancé : les tests JUnit passent un faux critère.
- `ClickEvent.callback(...)` (Adventure) disponible : texte cliquable sans commande.
- `World#setTime(t)` avance l'horloge jusqu'au prochain moment `t` de la journée (de 2427 à 13000 ticks pour la nuit) ; météo : avant
  `setStorm(true)`, remettre `setClearWeatherDuration(0)` (un ancien `weather clear` arrêterait aussitôt la pluie).
  `World#setDifficulty` est gardé au redémarrage (le `difficulty` de server.properties ne le remplace pas).
- Chunky 1.5.66 enregistre son API comme service Bukkit (`org.popcraft.chunky.api.ChunkyAPI`, `isRunning(monde)`).
- À la connexion, Minecraft passe les critères « inventaire changé » sur l'inventaire chargé **dès l'entrée dans le
  monde, avant `PlayerJoinEvent`** (recette de la carte grâce à une boussole, recettes de la neige grâce à des
  boules de neige…) : `PlayerAdvancementCriterionGrantEvent` arrive alors que le joueur est déjà à son point
  d'apparition (celui choisi par `AsyncPlayerSpawnLocationEvent`).
- Un trident Loyauté lancé suit son lanceur **même dans un autre monde** : il vole à travers les blocs de son propre
  monde vers les coordonnées du joueur, puis se fige dans les chunks endormis. `Trident#getLoyaltyLevel`,
  `AbstractArrow#isInBlock`, `Projectile#getOwnerUniqueId`, `Entity#isTicking` existent.
- Le premier démarrage d'un monde prend ~30 s.

## 2. Règles communes (OBLIGATOIRES)

1. **Tout texte visible par les joueurs et l'admin est en français** (accents corrects, tutoiement, ton chaleureux,
   court ; accords justes : jamais « (s) », utiliser `fr.leqg.core.TextUtil.count/plural`). Format **MiniMessage**
   via `fr.leqg.core.Msg` (`Msg.mm`, `msg.send`, `Msg.p`). Les textes de joueurs passent TOUJOURS par `Msg.p(...)`
   (non interprétés). Un `<mot>` LITTÉRAL dans un texte (usage, aide : `/mute <joueur>`) s'échappe : `"\\<joueur>"`.
2. Noms vanilla (objets, biomes) : `Component.translatable(...)` (le client traduit).
3. **Thread principal** pour toute l'API Bukkit, sauf indication contraire. Le vocal (SVC) et le chat (`AsyncChatEvent`)
   tournent hors du thread principal : ils ne lisent que des **instantanés** (snapshots) thread-safe mis à jour
   par une tâche du thread principal.
4. Chaque module ne touche que ses fichiers ; un changement du noyau se fait avec soin (tests du noyau à jour).
5. Objets spéciaux LEQG (le talkie-walkie) : toujours `Keys.markCustom(item)`.
6. Config : chaque module a son ou ses fichiers YAML dans `src/main/resources/` (commentés en français), chargés via
   `plugin.loadModuleConfig("xxx.yml")` (lecture tolérante : avertissement français + valeur par défaut ; toute
   nouvelle clé a une valeur par défaut dans le code ET dans le fichier livré). État persistant :
   `Module.load/save(ConfigurationSection)` (section `modules.<id>` de data.yml) + `plugin.state().markDirty()`.
7. Robustesse : un fichier de config erroné ne doit pas faire planter (log WARNING en français + valeur par défaut).
   Pas de `printStackTrace` ; `plugin.getLogger()` ou `plugin.debug().problem(...)`.
8. Admin : sous-commandes `/leqg <x>` via `plugin.adminCommand().register(new Subcommand(...))`, réponses lisibles
   aussi depuis la console/RCON. La console et RCON reçoivent automatiquement du **texte brut** (voir
   `core.command.PlainConsole`) ; une commande qui exige un joueur le dit.
9. Performance : pas de scan de monde en boucle ; tâches répétitives ≤ 1×/5 ticks par joueur ; ne rien renvoyer à un
   joueur quand rien n'a changé.
10. Pas de dépendance supplémentaire (pas de shade). Java 25 autorisé (records, switch, pattern matching).
11. Tests unitaires JUnit 5 pour la logique pure (calculs, parsing, textes, DSP...) dans `src/test/java`.
12. **Par monde** : rien ne suppose que tout monde est la survie (voir §7). Ce qui dépend du monde passe par
    `plugin.survie().isSurvivalWorld(world)`.

## 3. Le noyau (`fr.leqg.core`, `LeqgPlugin`)

- `LeqgPlugin` : accès `msg()`, `state()`, `spy()`, `mutes()`, `debug()`, `adminCommand()`, `configFiles()`, modules
  `survie()`, `chat()`, `voice()`, `miniJeux()`, `espaces()`, `loadModuleConfig()`. Ordre d'activation : service
  des espaces (noyau, **avant** les modules et même en mode sécurité, § 7) → survie → chat → voice → minijeux. Un
  module en erreur n'empêche pas les autres. Fin du démarrage : « LEQG 2.2.1 prêt (édition Survie) — modules actifs :
  survie, chat, voice, minijeux. » À l'arrêt, `espaces().disable()` passe **en premier** (tout le monde rentre en
  survie, avant l'au revoir et l'arrêt des modules).
- `GameState` (data.yml, **format 2**) : joueurs connus (`joueurs.<uuid>.nom`, `.vu` : `touchPlayer`, `nameOf`,
  `knownPlayerCount`), mutes (`mutes`, gérés par `MuteService`), sections `modules.<id>`. Écriture atomique + forcée
  sur le disque, copie de secours `data.yml.bak`, restauration automatique ; si tout est illisible : **mode
  sécurité** (`state().isLoadFailed()` : aucun module ne démarre, rien n'est écrit, seuls les opérateurs entrent ;
  `leqg info`, `leqg save`, `leqg diag partie`, `leqg aide` et les sous-commandes des modules le disent).
  Un data.yml de **La Brume** (format 1 avec `chapitre`, `lueurs`, `brume`, `sanctuaire`…) se lit : joueurs, mutes et
  sections des modules encore présents sont repris ; il est copié **dès son chargement**, une fois pour toutes, dans
  `data.yml.la-brume-<date>` (ℹ dans `leqg diag partie`), puis réécrit au format 2 à la première sauvegarde.
- `SpyService` (écoute admin, thread-safe), `MuteService` (mutes chat+vocal, thread-safe, persistant).
- **Barres d'action** (`ActionBars`, thread-safe) : `plugin.msg().actionBar(joueur, texte, ...)` RÉSERVE la barre de ce
  joueur 3 s (`msg.actionBar(joueur, millis, texte, ...)` pour une autre durée ; le talkie-walkie : 2,5 s) ;
  l'indicateur permanent de `/ecoute` (module chat, seul à écrire par `player.sendActionBar`) attend la fin de la
  réservation.
- `TextUtil` : `plural(n, singulier, pluriel)`, `count(n, …)` (0 et 1 au singulier).
- Robustesse : `plugin.loadModuleConfig(f)` ne lève jamais d'exception — fichier absent → recréé ; erreur de
  syntaxe, fichier vide → contenu du jar utilisé en entier + avertissement français (ligne, cause) ; fichier en
  Windows-1252 → lu quand même. État visible dans `/leqg diag config`. Les modules signalent eux-mêmes les MAUVAISES
  VALEURS (type, bornes) en nommant la clé.
- Mises à jour des fichiers de configuration (`ConfigUpdates`, appelé par `ConfigFiles.load` après une lecture sans
  erreur) : `plugins/LEQG/suivi-des-modeles.txt` note, par fichier, le SHA-256 de la version du jar dont il est issu
  (à la création, ou quand le fichier est identique à la version du jar). Fichier identique à sa version notée (ou,
  sans suivi, à une version des packs publiés avant ce mécanisme : `PublishedConfigs`, liste figée qui ne garde que
  les fichiers encore livrés : chat.yml, config.yml, survie.yml, voix.yml) alors que le jar en apporte une autre : copie dans
  `anciens/<nom>-<date>.yml`, remplacé de façon atomique, une ligne INFO. Fichier modifié : jamais touché, version du
  jar dans `modeles/<nom>`, ⚠ dans `leqg diag config` (et un WARNING au démarrage) si le jar a changé depuis la
  version notée. Fichiers suivis aujourd'hui : config.yml, survie.yml, chat.yml, voix.yml. Jamais data.yml.
  Les fichiers de La Brume restés là (brume.yml, chapitres.yml, coffres.yml, evenements.yml, marchand.yml, pnj.yml,
  quetes.yml) ne sont plus lus ni comparés : jamais supprimés, une ligne ℹ dans `leqg diag config`. La section
  `couts` d'un ancien config.yml modifié est ignorée sans avertissement.
- `PackInfo` : `leqg diag` et `leqg info` lisent la ligne « Pack construit le … » de `leqg-pack.txt` (dossier du
  serveur), écrite par `scripts/build-pack.sh`.
- Sous-commandes du noyau : `info` (édition et version, mondes de survie et point d'apparition, sommeil, tableaux,
  joueurs en ligne / déjà venus / muets, modules, pack, compte à rebours en cours), `save`, `reload`, `diag [module|serveur|partie|config|
  fichier|perf [secondes|dernier]]`, `debug [module|all] [on|off]`, `redemarrer`, `menu`, et `aide` (`/leqg`, `/lq`).
  `AdminCommand.MODULE_SUBCOMMANDS` : chaque sous-commande `/leqg` enregistrée par un module doit y figurer, avec son
  module (`chat` → chat, `voix` → voice ; `SousCommandesDesModulesTest` le vérifie sur le code). Si ce module n'a pas
  démarré, `/leqg` le dit au lieu de « Sous-commande inconnue ». Un joueur sans permission qui tape `/leqg` reçoit ses
  commandes : `/hud`, `/g`, `/radio` (celles des modules démarrés).
- À l'arrêt du serveur, chaque joueur connecté part avec l'au revoir de config.yml (`message-arret`) au lieu de
  « Server closed ».
- **Redémarrage programmé** (`fr.leqg.core.admin`, `RestartCountdown`, `RestartTime` pour la logique pure) :
  `leqg redemarrer <durée> [raison]` (aussi `redémarrer`), `leqg redemarrer` (état), `leqg redemarrer annuler`.
  Durées : `30s`, `10m`, `1h`, `1h30`, `2m30`, un nombre seul = minutes, de 1 s à 24 h. Annonces (config.yml,
  `redemarrage.annonces`, défaut 15m 10m 5m 2m 1m 30s 10s 5 4 3 2 1) : celle du départ, puis les étapes plus courtes
  que la durée ; chat de tous + console, son, barre de boss (chronomètre « 4:32 », rouge à 1 minute), titre chaque
  seconde des 10 dernières. Minuteur toutes les 5 ticks sur l'horloge réelle : une étape sautée par un ralentissement
  est annoncée avec le vrai temps restant. Un second lancement remplace le premier (« Changement : … »). À zéro :
  `state().save(true)`, départ de tous les joueurs (texte `depart-arret` ou `depart-redemarrage`), connexions
  refusées, puis une seconde plus tard `World#save()` de chaque monde et `Bukkit.shutdown()`. `redemarrage.fin` :
  `arret` (défaut : Minestrator ne relance pas un serveur arrêté, ses tâches planifiées ne tournent que serveur
  allumé ; les textes disent « Arrêt ») ou `redemarrage` (hébergeur qui relance, Docker `restart: unless-stopped` ;
  les textes disent « Redémarrage »). La commande `restart` de Spigot n'est pas utilisée.
- **Menu admin** (`AdminMenus`, `Menu`, `MenuTexts`) : `/leqg menu [joueurs|serveur|monde|liste|pseudo]` et
  `/admin` (permission `leqg.admin`). Menus coffre reconnus par leur `InventoryHolder` (`Menu`) ; tout clic et tout
  glissé y est annulé (priorité LOWEST), l'action part au tick suivant (jamais d'ouverture d'inventaire pendant
  l'événement), double-clic ignoré et 250 ms entre deux clics ; permission revérifiée à chaque clic ; menus fermés à la
  déconnexion et à l'arrêt du plugin. Vues d'inventaire et de coffre de l'Ender : copies (`clone()`). Ce qui existe
  en commande passe par elle (`performCommand` : `mute`, `unmute`, `ecoute`, `leqg diag`, `leqg reload`, `chunky
  pause|continue` ; console : `save-all`, `whitelist on|off|add|remove`). Chaque action : `[LEQG] Admin Pseudo : …`
  dans la console et « ✔ … » dans le chat de l'admin. Confirmation (Oui / Non) avant expulser, bannir, retirer de la
  liste blanche, l'activer ou la désactiver. Pas d'op/deop dans le menu.
- Commandes : `LeqgCommand` (base de commande joueur), `Subcommand` (sous-commande /leqg).

## 4. Module SURVIE (`fr.leqg.survie`) — tableau, liste des joueurs, accueil, sommeil

Fichiers : `survie/**`, `src/main/resources/survie.yml`, tests `src/test/java/fr/leqg/survie/**`.

1. **Mondes de survie** (`SurvivalWorlds`) : `mondes: []` (défaut) = automatique : les trois dimensions du monde
   principal (clés `minecraft:overworld`, `minecraft:the_nether`, `minecraft:the_end`, ou à défaut les noms
   `<monde>`, `<monde>_nether`, `<monde>_the_end`) ; sinon la liste des noms. Un monde créé par un plugin (futur monde
   de mini-jeux) n'en fait jamais partie. API : `isSurvivalWorld(World)`.
2. **Tableau à droite** (`Sidebars`, `SidebarView`) : un tableau des scores À PART par joueur, un objectif `leqg_survie`
   en `SIDEBAR` sans nombres, seulement dans les mondes de survie et pour qui ne l'a pas masqué. Titre et lignes de
   survie.yml (MiniMessage, 15 lignes au plus) ; balises `<x> <y> <z>`, `<direction>` (« Nord-est »), `<dir>` (« NE »),
   `<biome>` (traduisible avec repli, `BiomeNames`), `<jour>` (« Jour 1 » au premier jour : temps total de la surface
   / 24000 + 1, aussi dans le Nether et l'End), `<en-ligne>`, `<joueurs>` (« 3 joueurs »). Direction depuis le lacet
   (`Directions` : 0 = sud, 90 = ouest, 180 = nord, 270 = est ; huit secteurs de 45°, abréviations N NE E SE S SO O NO).
   Mise à jour selon `tableau.periode-ticks` (de 5 à 100 ticks, défaut 5 : 4 fois par seconde au plus) ; rien n'est
   renvoyé si l'instantané (position au bloc, secteur, biome, jour, joueurs) n'a pas changé, sinon seulement les lignes
   qui changent. Ne lève jamais d'exception (problème signalé au plus une fois par minute dans `leqg diag survie`).
   Un joueur dont un AUTRE plugin a changé le tableau n'est jamais forcé : son tableau LEQG est oublié et revient quand
   il retrouve le tableau principal dans un monde de survie ; en quittant les mondes de survie, il retrouve le tableau
   principal. Les **équipes du tableau principal** (`/team` : couleurs, préfixes, règles, membres) sont recopiées
   dans chaque tableau (au plus une fois par seconde, seulement ce qui diffère) ; le chat, lui, lit les équipes du
   tableau principal (`/teammsg` copié aux admins en écoute). Ce que le tableau principal affiche dans la **liste des
   joueurs** et **sous les pseudos** (`/scoreboard objectives setdisplay list|below_name`, par exemple un compteur de
   morts ou la vie) est recopié aussi, à chaque mise à jour et dès la création du tableau (`Sidebars.mirrorDisplays` :
   objectifs `leqg_liste` et `leqg_sous_pseudo` de critère `dummy`, avec le titre, le rendu nombres ou cœurs, le
   format des nombres et les scores des joueurs connectés ; seulement ce qui diffère ; retirés quand le tableau
   principal n'affiche plus rien là). À droite de l'écran, le tableau LEQG passe devant un objectif de `/scoreboard`
   (`sidebar` ou `sidebar.team.<couleur>`) : `leqg diag survie` le dit (ℹ, avec `/hud` et `tableau.actif: false`).
   Mesuré : 6 bots qui bougent sans arrêt → LEQG ≈ 0,4 % du thread principal.
3. **`/hud [on|off]`** : affiche ou masque le tableau du joueur ; choix gardé dans data.yml
   (`modules.survie.tableau-masque` : liste d'UUID). Hors des mondes de survie, le choix est noté.
4. **Liste des joueurs** (touche Tab) : en-tête et pied de survie.yml (`<en-ligne>`, `<joueurs>`, `<max>`,
   `<prefixe>` : préfixe du chat global de chat.yml, « ! », ou « /g » s'il n'y en a pas), envoyés à tous à chaque
   arrivée et départ (au tick suivant), au démarrage et à `leqg reload` (au tick suivant, une fois chat.yml relu) ;
   désactivés → effacés.
5. **Accueil** : `accueil.delai-ticks` (70) après la connexion, donc après la transparence du chat (40) : la toute
   première fois (`!hasPlayedBefore()`) les lignes `premiere-venue` (proximité, `<prefixe>`, talkie-walkie, `/hud`),
   sinon `retour` (« Bon retour au QG »). Balises `<joueur>`, `<prefixe>` (chat.yml, « ! », ou « /g »), `<rayon>` (48).
6. **Sommeil** : `sommeil.pourcentage` (défaut 100 : tout le monde, comme dans Minecraft de base, à la demande des joueurs ; -1 = ne pas y toucher)
   posé sur chaque monde de survie (gamerule `players_sleeping_percentage`) au démarrage, à chaque `leqg reload` et au
   chargement d'un monde de survie, s'il a changé (une ligne dans la console par monde) ; `leqg diag survie` le
   vérifie (⚠ si un `/gamerule` l'a changé : `leqg reload` le remet).
7. PvP et `doInsomnia` (phantoms) ne sont jamais touchés (Minecraft de base).
8. `leqg diag survie` : mondes de survie, tableau (« mis à jour tous les 5 ticks », lignes, joueurs qui le voient /
   l'ont masqué), affichages de `/scoreboard` recopiés ou cachés, liste des joueurs, accueil (« 70 ticks après la
   connexion » ; nombres accordés par `TextUtil`), sommeil par monde, avertissements de survie.yml. `leqg info` : mondes de survie, point
   d'apparition du monde principal (« Spawn : world X Y Z », lu aussi par les bancs), sommeil, tableaux.

## 5. Module CHAT (`fr.leqg.social`, hors `voice`) — chat de proximité, écoute, filtre, mute

Fichiers : `social/*.java`, `src/main/resources/chat.yml`, tests `src/test/java/fr/leqg/social/**` (hors voice).

1. **Chat de proximité** (`AsyncChatEvent`, Paper) : par défaut, un message n'est vu que par les joueurs du même monde
   à ≤ `rayon` blocs (défaut 48) + la console. Positions via un instantané mis à jour sur le thread principal
   (tous les 5 ticks). Si personne n'entend : « Personne ne t'entend… (commence par ! pour parler à tout le monde) ».
   **Global** : message commençant par `!` (configurable) ou `/g <message>` (alias `/global`, `/crier`).
   Format via `event.renderer(...)` : `[Proche]` / `[Global]` + nom + message (couleurs sobres).
2. **Écoute admin** : les joueurs en mode écoute (`plugin.spy()`) reçoivent AUSSI les messages hors de portée, avec un
   préfixe distinct (« 👂 [Écoute] (123 m) Pseudo »). En mode cible, seulement ceux de la cible.
   Messages privés vanilla (`/msg`, `/tell`, `/w`, `/teammsg`, `/tm`) : copiés aux admins en écoute
   (`PlayerCommandPreprocessEvent`, lecture seule ; équipe lue sur le tableau principal) ; `/me` est filtré et bloqué
   si le joueur est muet, mais pas copié (`chat.yml` > `commandes-privees`).
3. **`/ecoute`** (permission `leqg.ecoute`) : `/ecoute` bascule tout le serveur ↔ désactivé ; `/ecoute <joueur>` = cible ;
   `/ecoute off`. Indicateur en action bar (vérifié tous les 5 ticks, rafraîchi selon `periode-ticks`) :
   « 🎧 Écoute : tout le serveur » + « 🎙 Pseudo1, Pseudo2 » (joueurs qui parlent au micro). La confirmation ne promet le
   vocal qu'à un admin qui l'entend (`ChatModule.spyVoice`).
4. **Filtre d'insultes** (liste éditable de mots/expressions FR courants, sans faux positifs évidents) : normalisation
   (minuscules, accents, leetspeak, lettres répétées, séparateurs), comparaison par mot entier/expression. Action
   `censurer` ou `bloquer`. Alerte aux joueurs `leqg.moderation` + log console avec le message original. Chat signé :
   quand le texte livré n'est pas mot pour mot celui tapé (`ChatInput.canStaySigned`), la ligne part en messages du
   serveur (pas de marque « Message modifié par le serveur »).
5. **`/mute <joueur> [durée] [raison]`** (alias `/muet`), **`/unmute <joueur>`** (alias `/demute`) (permission
   `leqg.moderation`) via `plugin.mutes()` : bloque chat ET vocal. Durée : `10` (minutes), `30m`, `2h`, `1j`, `1h30`.
6. **Transparence** (obligatoire) : à chaque connexion, 40 ticks après l'arrivée : « 🎙 Vocal de proximité actif (mod
   Simple Voice Chat). Pour la modération, le staff peut écouter le vocal et lire le chat. Le vocal n'est jamais
   enregistré ; le chat écrit reste dans le journal du serveur. » + lien guide, puis la ligne du chat de proximité.
7. **Loup-Garou** (2.4.0, § 7 bis) : `!`, `/g`, `/msg` fermés aux participants, chat des morts « [Au-delà] », `#`
   pour la meute, écoute refusée à un participant (`CalqueJeu`).
8. Messages d'arrivée et de départ (chat.yml) : « [+] Pseudo rejoint le QG. », « [✦] Première venue au QG pour
   Pseudo : bienvenue parmi nous ! », « [-] Pseudo quitte le QG. ».

## 6. Module VOICE (`fr.leqg.social.voice`) — Simple Voice Chat : radio, écoute admin, mute vocal

Fichiers : `social/voice/**`, `src/main/resources/voix.yml`, tests `src/test/java/fr/leqg/social/voice/**`.

1. `VoiceModule` ne référence aucune classe `de.maxhenkel.*` dans ses champs/signatures. Si le plugin `voicechat` est
   chargé : `BukkitVoicechatService` → `registerPlugin(new LeqgVoicechatPlugin(...))` (id "leqg"). Sinon : log
   « Simple Voice Chat absent : radio et écoute vocale désactivées » ; la radio existe quand même mais ne transmet rien.
2. **Instantané** (thread principal, tous les ~4 ticks) : monde, position, état radio de chaque joueur.
3. **`MicrophonePacketEvent`** (thread réseau SVC) : émetteur muet → annulé ; écoute admin (son statique aux admins
   qui n'entendent pas déjà l'émetteur) ; **radio** : l'émetteur TIENT une radio allumée sur F → envoi aux autres
   radios allumées sur F (même monde si `inter-dimension: false`), avec l'effet radio (décodage Opus, passe-bande
   300–3400 Hz, saturation, souffle, ré-encodage) ; `currentSpeakers()`. **Sons de la radio** (2.2.1,
   `RadioClips`, Java pur et testé) : de vrais enregistrements de talkies-walkies (Freesound, CC0 ; provenance et
   SHA-256 dans `sons/PROVENANCE.txt` du jar), préparés par `tools/ressources/sons_radio.py` (mono 48 kHz 16 bits,
   bande 300–3 400 Hz de l'effet radio appliquée dans les deux sens, fondus, tranche de 100 ms la plus forte en
   pondération K (BS.1770) au niveau d'une voix normale reçue par la radio, −16 LUFS = « volume 1 »), rangés en WAV
   dans `plugin/src/main/resources/sons/` : `clic-debut.wav` (60 ms) et `clic-fin.wav` (285 ms, talkie ELBEX),
   `bip-debut.wav` (140 ms) et `bip-fin.wav` (380 ms, talkie Cobra). Lus une fois (`RadioClips.Library`), multipliés
   par `radio.sons.volume` (0,18 par défaut : 15 dB sous la voix), découpés en trames de 20 ms ; `RadioClips.Cue` =
   nombre de trames (réservées sur le thread SVC) + calcul des trames (sur le fil radio). Envoyés sur le canal radio
   de l'émetteur, encodés par son `RadioCodec`, avec des numéros de séquence réservés dans l'ordre sur le thread
   SVC : le son de début juste avant la première trame de voix d'une transmission (la voix est retardée de sa
   durée), le son de fin juste après la dernière, avant le paquet vide de fin de flux, aux auditeurs de la dernière
   trame (donc pas à ceux qui entendent déjà l'émetteur, `ignorer-si-proche`) qui écoutent encore ce canal. Règle
   (`RadioClips.cue`) : `radio.sons.actif` → le son enregistré (s'il est illisible : le grésillement calculé, au même
   niveau, `STATIC_PER_CLIP_VOLUME`) ; sinon le **grésillement** de la 2.1.0 (`RadioStatic` : bruit blanc dans les
   filtres de l'effet radio, enveloppe attaque / plateau / décroissance / fondu, limiteur) s'il est remis
   (`radio.gresillement.actif`, coupé par défaut, volume 0,12) ; sinon rien. Chez l'émetteur, deux sons du jeu très
   discrets (volume 0,06) : `radio.clic-emetteur` quand la transmission commence (`OpenBeep`) et
   `radio.clic-emetteur-fin` quand elle finit (`CloseBeep.senderClick`, toujours, même sans auditeur) ; les anciens
   bips (`radio.bips`) sont coupés par défaut. Niveaux mesurés (tests `RadioClipsTest`, banc `voice-sons-radio.js`) :
   voix normale reçue −16 LUFS ; sons au volume 0,18 : −31 LUFS ; ancien grésillement à 0,35 : −23 à −25 LUFS.
4. **Talkie-walkie** : `ECHO_SHARD` (aucune action au clic droit), nom + lore (« Une voix qui porte loin. »), PDC,
   `Keys.markCustom`, jamais ingrédient vanilla. **Modèle 3D** (2.1.0) : composant `custom_model_data` texte
   `leqg:talkie` / `leqg:talkie_allume` (`RadioItems.render`), lu par le pack de ressources LEQG
   (`client/ressources/`, zip `dist/ressources/leqg-ressources-<SHA-1>.zip`). Le pack est proposé à la connexion
   (`ResourcePackOffer`, API plusieurs packs de Paper, `replace(false)` : il s'ajoute au pack de `server.properties`),
   identifiant fixe `ResourcePackSettings.PACK_ID`, réglages `config.yml` → `pack-de-ressources` (actif, url, sha1,
   obligatoire, message ; valeurs par défaut du code = config.yml = zip publié, vérifié par
   `scripts/tests/test_ressources.py`) ; réponse suivie par `PlayerResourcePackStatusEvent`. Reflet (lueur) seulement
   pour un porteur qui n'a pas chargé le pack (`RadioItems.glint`) ; le nom dit « (allumé) » / « (éteint) ». Un poste
   d'avant la 2.1.0 reçoit son modèle à la connexion, à la réponse au pack, au ramassage, à la fermeture d'un
   inventaire ou à l'usage (`VoiceModule.refreshRadios`, seulement les cases qui changent).
   Recette façonnée de 2 cases (depuis la 2.0.1) :
   un bâton au-dessus d'une planche de n'importe quel bois (`forme: ["B", "P"]`, `B: STICK`,
   `P: "#minecraft:planks"`), dans la grille 2 × 2 de l'inventaire comme à l'établi, n'importe où dans la grille.
   Ingrédient = un objet (`STICK`, l'ancienne syntaxe) ou un tag d'objets (`#espace:chemin`, résolu par
   `Bukkit.getTag(REGISTRY_ITEMS, …)` en `RecipeChoice.MaterialChoice` au moment de poser la recette), écrit une seule
   façon (`VoiceConfig.normalizeIngredient`) ; validation pure (`VoiceConfig.validateRecipe` : tag mal écrit, lettre
   sans ingrédient, par exemple un tag sans guillemets mangé par YAML), puis Bukkit (`VoiceModule.unknownIngredient` :
   objet ou tag inconnu) → recette par défaut et ⚠. `RecipeText` la raconte en français pour `/radio`, `leqg diag
   voice` et `leqg voix info`. Aucune recette vanilla 26.3 ni des trois datapacks ne prend cette grille
   (`tools/dev/recettes-conflits.py`). Clic droit = allumer/éteindre ; accroupi + clic droit = menu de fréquence
   (1–99, préréglages dont « Le QG » sur le canal 7) ; `/radio [on|off|freq <n>|menu|info]` (alias `/talkie`) ;
   admin `/radio donner`. Portée du vocal (Simple Voice Chat, `voicechat-server.properties` du pack) : 25 blocs,
   chuchotement 4 ; la radio, elle, n'a pas de limite (`radio.portee: 0`).
5. **Détection du mod** : ~15 s après la connexion, message aimable + lien du guide si le joueur n'a pas le mod.
6. **Loup-Garou** (2.4.0, § 7 bis) : radios du jeu sur les canaux réservés 100 et 101, talkie normal et groupes
   fermés aux participants, voix des morts annulée et relayée aux autres morts (`CalqueJeu`, `VoiceRouter`).
7. `isAvailable()`, `currentSpeakers()`, `isVoiceConnected(Player)`, `isSpyVoiceEnabled()` publics. Admin
   `/leqg voix info|test`.

## 7. Module MINIJEUX et noyau « espace » (2.2.0 : la fondation et le Spleef ; 2.3.0 : le BedWars et le Build Battle)

Conception complète : `docs/dev/MINIJEUX.md` (résumé, plan de livraison) et `docs/dev/minijeux/architecture.md`.

**Le noyau `fr.leqg.core.espace`** (toujours actif, même en mode sécurité ou si le module ne démarre pas) :
- `Espace` (SURVIE, MINIJEUX) et **`Espaces`**, le contrat pour tous les modules : `of(World|Entity|Location)`
  (clé de monde dans l'espace de noms `leqg` → MINIJEUX ; tout le reste, inconnu compris → SURVIE), `ofKey(String)`,
  `isMiniJeux(…)`, `isInTransfer(UUID)`. **Les modules utilisent ceci, jamais des noms de mondes.**
- `fr.leqg.core.event.EspaceChangeEvent(player, from, to, cause DEPART|RETOUR|CONNEXION)` : lancé après un passage
  terminé.
- `CoffreSurvie` (record pur : méta, lieu, objets en base64 de `ItemStack.serializeItemsAsBytes`, corps, attributs,
  effets avec leur chaîne cachée, 78 statistiques sans type, dernier lieu de mort, point de réapparition pour le
  diagnostic, étiquettes) ; `CoffreCodec` (JSON Gson : en-tête lisible + `contenu` base64 d'un JSON canonique +
  SHA-256 ; format 1 ; `decode` ne lève jamais d'exception : `Ok`/`Echec(CHECKSUM|ILLISIBLE|TROP_RECENT)`) ;
  `CoffreStore` (fichiers `plugins/LEQG/minijeux/coffres/` : en cours, `secours/`, `archives/` 30 jours et 5 derniers,
  `orphelins/` jamais supprimés, `abimes/`, `journal.log` ; écriture durable relue ; derrière l'interface `Disque`).
- `Marqueurs` (PDC du joueur : `leqg:minijeux_session`, `leqg:minijeux_rendu`, `leqg:minijeux_quarantaine`).
- **`Decision.decide(Entree)`**, la seule règle (pure, testée case par case) : RENDRE, QUARANTAINE, ARCHIVER, ORPHELIN,
  ANOMALIE ou RIEN, à la connexion (`onJoin` LOW, après l'expulsion du mode sécurité), au démarrage (coffres de joueurs
  hors ligne, d'après le PDC de leur .dat) et au contrôle de chaque seconde (et à chaque changement de monde).
- `Passage` : départ (contrôles `ConditionsDepart`, refaits à la fin de la préparation et pour `leqg minijeux
  envoyer` ; dont « trident lancé encore en mouvement » : `Passage.tridentsLances`, tridents du joueur dans son monde,
  avec Loyauté tant qu'ils existent, sans Loyauté tant qu'ils ne sont pas plantés, seulement s'ils bougent encore
  (`Entity#isTicking`) → préparation immobile → libération inventaire/curseur/hameçon/
  perroquets → photo `Capture` → écriture durable → marqueur → vidage → téléportation **synchrone** au salon) ;
  retour (sortie de partie → monture, perles, hameçon → coffre du marqueur → chunk chargé en arrière-plan → même tick :
  vidage, téléportation au point sûr `RetourSur`, remise, marqueur retiré + « rendu », `Player#saveData()`,
  archivage, contrôle par une nouvelle photo). Jetons de téléportation à usage unique ; drapeau « en passage » retiré
  5 ticks après. `toutRamener()` à l'arrêt du plugin et à la fin de `leqg redemarrer`. Crochets `PassageHooks`
  (ServicesManager) pour le banc seulement.
- `GardeEspaces` : téléportations d'un espace à l'autre sans jeton annulées (LOWEST et HIGHEST), portails coupés dans
  les mondes leqg, coffre de l'Ender, lits et ancres bloqués, `PlayerSetSpawnEvent` annulé, progrès
  (`PlayerAdvancementCriterionGrantEvent`), statistiques et recettes figés aux mini-jeux, pendant un passage **et
  tant que le joueur porte l'état des mini-jeux** (marqueur de session ou quarantaine, même debout en survie :
  `GardeEspaces.progresFiges`, pur et testé ; réparation du 29/11/2026, voir les faits vérifiés § 1), plus
  aucun ramassage/clic/dégât pendant un passage, filet de sécurité des morts (keepInventory, pas de message),
  réapparition redirigée, `GraveCreateEvent` de GravesX annulé (branché par réflexion), objets LEQG non fabricables.
- Commandes du noyau : `/minijeux` (`/mj`), `/survie`, `/qg …` (délèguent au module par `MiniJeuxPorte` s'il tourne),
  `/leqg coffre <joueur> [liste|voir|rendre|liberer]`. Diagnostic : `leqg diag coffres`.

**Le module `fr.leqg.minijeux`** (id `minijeux`, dernier de la liste ; arrêté en mode sécurité) :
- `monde/` : `Salon` (monde persistant `WorldCreator.ofKey(leqg:minijeux)`, nom Bukkit `leqg_minijeux`, dossier
  `world/dimensions/leqg/minijeux/`, plateforme `DessinSalon` dessinée une fois, tickets de chunks, étiquettes
  `TextDisplay` non enregistrées), `Arenes` (mondes jetables `leqg:partie_<jeu>_<n>`, autosave coupé, déchargés sans
  sauvegarde puis supprimés en arrière-plan ; restes supprimés au démarrage), `Generateur` (vide + `Dessin`),
  `ReglesMonde` (game rules, difficulté, météo, temps par monde ; refuse tout monde hors des mini-jeux).
- `jeu/` : `TypeDeJeu`, `Jeu` (crochets : démarrer, tick, élimine, fin, fin au temps, lignes du tableau, ligne du
  temps, bilan de fin par joueur, phrase de chute, événements : bloc cassé ou posé, projectile qui touche), `Regles`,
  `PlanArene`, `Partie` (préparation → attente immobile → jeu → fin → nettoyage, `Cycle` pur), `FileAttente` (pure),
  `Participant`, `Classement` (dernier debout, meilleur score, égalités ; `Resultat` peut porter une phrase du jeu
  quand il n'y a pas de gagnant), `Rangs` (pur : les éliminés d'un même passage de la boucle ont le même rang, donc
  tombés ensemble = égalité ; minimum d'une partie lancée par un admin avec moins de joueurs), `Equipes` (pure),
  `Tableau` (un tableau de scores par joueur), `RegistreJeux`, `Cadre`.
  - **Carte dessinée en arrière-plan** (2.3.0, pour le Build Battle) : un jeu dont la carte est longue à dessiner
    (`TypeDeJeu.dessinLong()`) la dessine dans `dessin(graine, joueurs)`, logique pure appelée **hors du thread
    principal** ; `plan(graine, joueurs, dessin)` reçoit ensuite le dessin sur le thread principal (lecture des états
    de blocs, création de l'arène). En attendant (quelques dixièmes de seconde), les joueurs de la partie sont « en
    préparation » (`MiniJeuxModule.enPreparation` : ni file, ni « regarder », tableau « Ta partie se prépare… ») ;
    celui qui part entre-temps (survie, déconnexion) n'entre simplement pas dans l'arène (`entrer` exige le salon) ;
    un dessin fini après un arrêt ou un rechargement du module est oublié. Le journal dit « carte dessinée en
    arrière-plan en … ms, arène créée en … ms ». Les autres jeux (Spleef, essai) restent synchrones.
  - **Manches** (ajoutées pour le Spleef, utiles aux jeux suivants) : `Partie.entracte(true)` coupe les éliminations
    (chute, dégâts, blocs) entre deux manches ; `Partie.nouvelleManche(gelMs)` remet en jeu chaque joueur encore là
    (`Participant.ranimer`, jamais un joueur parti), le pose à son point de départ, inventaire vidé, immobile pendant
    `gelMs` (même garde que l'attente du départ).
  - **Qui une partie peut toucher** (`Presence`, pur et testé ; réparation du 29/11/2026) : une partie et son jeu ne
    vident un inventaire, ne changent un mode de jeu, n'éliminent, ne donnent un objet ou ne téléportent **que** les
    joueurs pour qui `Partie.dansLArene(p)` est vrai : connecté, dans le monde de cette arène, aux mini-jeux, marqué
    (coffre de survie en cours), pas en quarantaine, pas en plein passage. `entrer` exige le salon, téléporte
    **d'abord** puis remet à zéro dans l'arène ; la boucle (attente et jeu) compte comme un abandon tout participant
    qui n'est plus là, sans le toucher ; `eliminer`, `nouvelleManche`, `regarder`, les spectateurs gardés dans
    l'arène, `joueursDansLArene` (titres, messages, tableau, retour au salon) et les objets du Spleef suivent la même
    règle ; `MiniJeuxModule.auSalon` refuse un joueur qui n'est pas aux mini-jeux avec son coffre ; une arène encore
    occupée à la fin (joueur en plein retour) est supprimée un peu plus tard (essais tous les 10 ticks). Un joueur
    appartient à une partie tant qu'il y est en jeu, éliminé ou spectateur (`Presence.actif`), **jamais** une fois
    parti : `partieDe` ne rend plus une partie quittée, et `/survie`, `/qg quitter`, la déconnexion et la quarantaine
    le font quitter **toutes** les parties où il est encore (`quitterLesParties`). Un éliminé ou un spectateur vole
    (`remettreAZero` laisse le vol en spectateur).
- `jeux/spleef/` : le **Spleef** (2.2.0). `DessinSpleef` (pur : tour ronde de verre, 1 à 4 étages de neige tous les 8
  blocs, filet de verre 8 blocs sous l'étage du bas, élimination 4 blocs sous lui, blocs `LIGHT` invisibles à
  mi-hauteur sous chaque étage, rayon 9/11/13/15 selon les joueurs, couleur du verre tirée de la graine), `Spleef`
  (`TypeDeJeu` : aventure, pas de combat ni de chute ; points de départ en cercle sur l'étage du haut, face au centre),
  `Manches` (pur : manche finie, gagnants de manche, partie jouée quand le premier ne peut plus être rattrapé),
  `PartieSpleef` (`Jeu` : phases MANCHE → ENTRE (4 s) → DEPART (3 s, compte à rebours) → MANCHE… → FINIE ; pelle en
  diamant Efficacité V incassable avec `CAN_BREAK` neige seulement, donc instantanée même en l'air ; boules de neige
  tous les `blocs-par-boule` blocs, 16 au plus, qui cassent un bloc de neige des étages et disparaissent tout de suite
  (sinon la boule continue sa course après le bloc cassé) ; étages remis à neuf sans physique entre deux manches ;
  seul = entraînement d'une manche, « Entraînement terminé », temps tenu), `ReglagesSpleef` (`minijeux.yml`
  `jeux.spleef`).
- **Ajouts au cadre pour le BedWars (2.3.0)** : `Jeu.preparer()` (l'arène est chargée, juste avant l'entrée des
  joueurs : personnages, étiquettes, blocs à contenu), `Jeu.mort(p, cause, tueur)` (un coup mortel ou une chute sous
  la carte passe par `Partie.mortelle` : le jeu peut faire réapparaître au lieu d'éliminer), `Jeu.finir()` (une fois,
  au nettoyage), `Jeu.explosion(blocs)` (les blocs qu'une explosion a le droit de casser ; aucun par défaut),
  `Jeu.evenementArene(e)` (une entité qui n'est pas un joueur touchée dans l'arène ; personnages et objets au sol ne
  prennent jamais de dégâts). `Jeu.evenement` reçoit aussi le clic droit, le clic sur une entité, les coups entre
  joueurs (quand le combat est permis), les projectiles lancés, les objets consommés ou jetés et les clics dans son
  inventaire, toujours d'un joueur **en jeu dans l'arène** (`EcouteurJeux.enJeu`). `MenuDeJeu` : un menu de jeu dont
  le cadre annule tous les clics et passe les clics gauche/droit au jeu au tick suivant. `Regles.explosions` (TNT et
  `mobGriefing` dans l'arène seulement), `Partie.eliminer(p, null, tueur)` (élimination déjà annoncée par le jeu),
  `Partie.remettreAZero` public, `Tableau.scoreboard(uuid)` (le tableau à part du joueur, pour les équipes),
  `Classement.Resultat.equipe(joueurs, égalité, phrase)` (« L'équipe Bleue gagne ! » en titre et dans le chat).
  `monde/Toile` : une carte détaillée (l'état complet de chaque bloc, rangé par chunk : escaliers orientés,
  lanternes suspendues, lits…), remplie chunk par chunk par `Generateur` (états lus d'avance au thread principal,
  `Generateur.prechauffer`), avec `relier()` pour les liaisons des clôtures, vitres, barreaux et murets, comme
  Minecraft (`plein` : jamais aux herbes, fleurs, feuilles ou lanternes ; un muret a un poteau aux bouts, aux coins
  et sous un bloc) ; `monde/Repere` :
  dessiner une pièce une fois dans un repère (droite, avant, haut) et la poser dans les quatre orientations
  (`{avant}`, `{droite}`, `{axeU}`, `{banniere}`… dans les états). `GardeEspaces` : un clic droit sur un lit, une
  ancre ou un coffre de l'Ender aux mini-jeux ne s'en sert pas, mais l'objet en main sert encore (poser un bloc
  contre son lit).
- `jeux/bedwars/` : le **BedWars** (2.3.0). Logique pure et testée : `Boutique` (rayons, articles, prix,
  `verdict` d'un achat, ce qu'on garde en réapparaissant), `Generateurs` (rythme de la forge selon l'amélioration,
  diamants et émeraudes de niveau I à III, calendrier, lits détruits, `Minuterie`), `Ameliorations` (Tranchant,
  Protection, Hâte, Forge, Source de soins, prix en diamants), `Vies` (en jeu, en attente de réapparition, éliminé ;
  lits ; équipe gagnante ; tués, éliminations finales, lits cassés), `Repartition` (nombre d'équipes, équipe du
  n-ième joueur de la file), `Terrain` (blocs posés par les joueurs, hauteurs, zones protégées, bord), `Equipe`,
  `Ressource`, `ReglagesBedWars`. La carte « QG » : `CarteQG` (bases en cercle, distance 44 ou 48, îles aux diamants
  à 33 blocs, décalées de 36° au plus, centre ; points d'apparition, d'attente, lits, forges, marchands, générateurs,
  zones, bordure ; pièces communes : cerisier, lampadaire, police 6 × 8 des enseignes `lettre`, `degagerPoteaux`),
  `BaseQG` (l'île, la cour, la maison à colombages à la couleur de l'équipe — pignons à entrait et jambes de force,
  volets, faîte coiffé, bas des pans à la couleur de l'équipe, cheminée sur le faîte au feu enfoncé — avec l'alcôve du
  lit, la forge, les étals (boutique à la couleur de l'équipe, améliorations en rayures neutres), les mâts, le mât
  radio et sa balise), `Relais` (île aux diamants), `Centre` (une allée par base et une plus fine par île aux diamants,
  la place, la tour à contreforts : salle aux quatre arches, bandeau, écrans « ciel de nuit » tramés avec « QG »
  `lettreQG` sous du verre en dégradé `degrade`, projecteurs, corniche, salle radio aux fenêtres éclairées, l'antenne
  et sa balise bleu ciel puis lilas ; les cerisiers loin des allées), `Ile` (contour irrégulier, dessous en couches de
  bruit lisse `Bruit` : terre, roche veinée de calcite, pointe de tuf ; calcite, tuf, basalte et poches d'améthyste
  pour les îles aux diamants ; racines, stalactites, lianes lumineuses). Le jeu : `BedWars` (`TypeDeJeu` ; survie,
  combat, chute, explosions ; la carte
  retrouvée par sa `Toile` ; bordure du monde 128 blocs au-delà de la limite de construction, pour que ses rayures ne
  se voient jamais), `PartieBedWars` (`Jeu` : décor et villageois immobiles et invulnérables, leurs étiquettes et
  leurs enseignes (émeraude, livre enchanté) au-dessus des auvents, équipes,
  équipement, générateurs avec plafond au sol, étiquettes et blocs qui tournent, morts et réapparitions, butin, lits,
  éliminations finales, TNT qui s'allume, boules de feu, œufs-ponts, améliorations, source de soins, couleurs des
  pseudos dans le tableau à part de chaque joueur, barre de repérage coupée, distance de vue 8 et chunks retenus),
  `MenuBoutique`, `MenuAmeliorations` (`MenuDeJeu`), `Objets` (objets marqués `bedwars_objet`, incassables).
- **Crochets du cadre ajoutés pour le Build Battle** (2.3.0, tous facultatifs) : `Jeu.preparer()` (l'arène est chargée,
  juste avant l'entrée des joueurs : motifs de bannières, étiquettes `TextDisplay`), `Jeu.nettoyer()` (juste avant le
  retour au salon : barre de boss, heure propre au joueur), `Jeu.ligneVivants(n)` (la ligne « ● 3 joueurs en vie » du
  tableau, ou null), `Jeu.accepteCreature(CreatureSpawnEvent)` (`EcouteurJeux.onSpawn` demande au jeu, pendant le
  jeu et hors entracte, s'il garde une créature posée par un joueur : par défaut, non).
- `monde/maquette/` : **les cartes dessinées avec de vrais états de blocs** (réutilisable par les jeux suivants).
  `Maquette` (pur : états complets « minecraft:spruce_stairs[facing=north,half=bottom,…] » rangés par sections de
  16 × 16 × 16 et une palette ; `relier()` relie barrières, vitres, barreaux et murets à leurs voisins, comme les
  mises à jour d'un joueur, par `Connexions`), `Pinceau` (pavés, murs, disques, cylindres, boules, lignes), `Etats`
  (escaliers, dalles, bûches, lanternes, feuilles persistantes, portes, trappes, bougies, bannières…), `Bruit` (bruit
  lisse reproductible), `Ile` (île flottante : dessous rocheux en pointe, terre, mousse, racines, stalactites,
  lianes à baies lumineuses ; en option une **lèvre** : le bord du dessus déborde d'un bloc, mousse au ras du bord,
  rideaux de lianes le long des falaises ; formes ronde, carrée et `arrondie` — carré aux coins de rayon 7, toujours
  plein jusqu'à son demi-côté, grands lobes d'un seul côté ; jamais de fleur de spores, leurs particules coûtent cher
  aux petits PC), `Nuage` (nuage en boules : demi-ellipsoïdes à fond plat, laine gris clair dessous, blanche dessus,
  dessus arrondi par des couches de neige), `Decor` (cerisier, buisson d'azalée, lampadaire, potence, banc, fleurs),
  `Police` (lettres grasses 6 × 8 pour « LEQG », le Q en 7 de large avec une vraie queue en biais qui descend de deux
  lignes sous la ligne de base), `GenerateurMaquette` (le `ChunkGenerator` : les états sont lus une fois sur le thread
  principal ; un état inconnu du serveur est remplacé par son bloc de base et signalé — le banc vérifie qu'il n'y en
  a aucun ; il porte aussi un objet du jeu, la carte, que le jeu retrouve par `plan().generateur()`).
- `jeux/buildbattle/` : le **Build Battle** (2.3.0).
  - `CarteQG` (pur, testé) : « le QG dans les nuages ». Sol à y 100. Une île centrale (rayon 28, centre (0,5 ; −4,5),
    deux avancées à l'arrière sous les pylônes de l'enseigne, lèvre et rideaux de lianes, six fleurs de spores au plus,
    dessous) : la place dallée (rose des vents purpur et lilas, centre lumineux), le QG (`BatimentQG` : maison à
    colombages de 15 × 11, deux étages, toit en purpur, un pignon en avancée au-dessus de l'entrée avec son
    œil-de-bœuf bleu ciel, un balcon fleuri qui abrite la porte, fenêtres bleu ciel, jardinières, bannières au dégradé
    du logo, intérieur éclairé ; la cheminée, sans feu ni fumée, est sur le pan arrière, cachée derrière le faîtage
    depuis la place), la radio (`RadioQG` : le mât en treillis rayé rouge et blanc à x −17, sa parabole — un bol rond
    de 7 en trois gradins, la source tenue par deux barreaux — et son feu ; le talkie-walkie géant, celui du pack de
    ressources : boîtier anthracite, flancs en caoutchouc, filet LEQG, grille en barreaux de fer, écran vert qui
    affiche « QG » en pixels allumés, clavier, voyant vert, molette, antenne, batterie et clip), l'enseigne LEQG
    (`EnseigneQG` : z −20 à −24, y 120 à 135 ; verre teinté du bleu ciel au lilas devant des lanternes de mer ; ciel de
    nuit tramé obsidienne → bleu-violet → lavande ; ombre portée sous les lettres comme sur l'icône ; douze étoiles au
    plus, jamais à moins d'un bloc d'une lettre ; nuages festonnés en bas ; lisible des deux côtés ; deux pylônes en
    treillis de chêne noir avec une bannière chacun, une passerelle et cinq projecteurs dans les espaces entre les
    lettres, deux poutres posées sur le toit du QG), le podium (marches de 5 : or, béton blanc, cuivre ciré, cœur lilas,
    1, 2 et 3 points lumineux sur le bord avant, marche d'escaliers devant, deux lampadaires), des cerisiers, buissons,
    bancs, lampadaires, chemins et lanternes pendues sous l'île. **Rien ne passe devant les lettres** vu de la place et
    du point des spectateurs (testé par lancer de rayons). Un anneau de 6 places (rayon 58 ; 8 places, rayon 64,
    au-delà de 6 joueurs) : `places(n, 6|8)` répartit les parcelles régulièrement (2 joueurs face à face…), les autres
    places sont des jardins (cerisier, étang, banc, lilas). Chaque parcelle (23 × 23, 30 de haut, `Parcelle`) : sol
    d'herbe, bordure calcite puis terre cuite bleu clair, lumière nacrée au milieu de chaque côté, pilier de purpur et
    lanterne aux coins, île `arrondie` en dessous (pleine jusqu'à 3 blocs au moins au-delà de la bordure, coins de rayon
    7, lobes vers l'extérieur de l'anneau seulement, dessous profond), rebord de fleurs basses ; **rien au-dessus du
    sol** (testé). Une mer de nuages en boules (des amas de `Nuage`, jamais sous une île : sans ciel au-dessus, ils
    seraient noirs ; un amas passé en bonne partie sous une île n'est pas posé) et quelques gros nuages hauts. La
    bordure du monde est à ±600 (au-delà de toute distance d'affichage : son mur bleuté ne se voit jamais ; les joueurs
    sont gardés par le jeu, pas par elle). Environ 210 000 blocs, dessinés **hors du thread principal** (≈ 300 à
    600 ms : `TypeDeJeu.dessinLong`/`dessin`, voir le lancement d'une partie) ; la même graine donne la même carte.
  - `Parcelle` (pur) : bornes (sol compris), zone du bâtisseur (`MARGE` 2) et des votants (`MARGE_VOTE` 12),
    `ramener` (le point le plus proche dans la zone : un mur invisible sans à-coup), arrivée au milieu (tourné vers le
    QG), vue des votants (devant, côté QG, 9 blocs en retrait, 9 de haut).
  - `Votes` (pur) : six notes (`Bof` 1 … `Légendaire` 6) ; seuls comptent les votants encore là à la fin (les votes
    d'un parti disparaissent partout) ; un votant sans note donne « Bien » (3) : chaque parcelle reçoit autant de
    notes ; jamais sa propre parcelle (sauf seul) ; places partagées à points égaux (1, 1, 3).
  - `Themes` (pur) : lecture tolérante de la liste de `minijeux.yml` (texte, 28 caractères, sans `<>`, sans doublon,
    au moins 3, sinon ceux du code), tirage de 3 en évitant les 12 derniers (`Recents`, en mémoire), choix du plus voté
    (égalité ou aucune voix : au hasard parmi les premiers).
  - `Interdits` (pur) : objets refusés par l'inventaire créatif (explosifs, téléportation, blocs de commande et outils
    d'admin, œufs de monstres : `Enemy`, `Boss`, Warden, Wither, dragon) et créatures refusées.
  - `PartieBuildBattle` (`Jeu`) : phases THEME (aventure, papiers, entracte) → CONSTRUCTION (créatif, étoile « Ma
    parcelle » en case 9, rendue si perdue ; barre de boss du thème et du temps, rouge sous 30 s ; rappels à 60 et
    30 s puis les 10 dernières) → VOTE (pour chaque parcelle dans un ordre tiré au sort, qui est aussi le numéro
    affiché : téléportation devant, vol permis, heure de la parcelle, six blocs de vote sauf pour le bâtisseur, fin
    3 s après le dernier vote ; parcelle d'un bâtisseur parti sautée) → RESULTATS (9 s : classement, podium, coucher
    du soleil, feux d'artifice, noms révélés sur les étiquettes) → FINIE (le cadre affiche le gagnant). Seul : on note
    sa propre parcelle, « Entraînement terminé ». À plusieurs, s'il n'en reste qu'un, il gagne. L'heure d'une parcelle
    est **propre à chaque joueur** (`setPlayerTime`, jamais l'horloge du monde), remise à zéro au départ et au
    nettoyage. Un joueur parti : on ne touche qu'à ce que le jeu lui montre (barre de boss, heure), jamais à son état.
  - `EcouteurBuildBattle` (enregistré par le module, seulement pour les arènes du Build Battle) : zone (déplacements
    ramenés au bord ; THEME et CONSTRUCTION : sa parcelle, VOTE : la parcelle notée, RESULTATS : la place `PLACE`),
    téléportations par perle, chorus et menu des spectateurs annulées, inventaire créatif (objets interdits refusés ;
    créatif seulement pour les bâtisseurs en construction), objets du jeu (papiers, notes, étoile), clics sur les blocs
    hors de chez soi, œufs (monstre refusé, limite), coffres et fours ouverts seulement en construction, eau et lave
    (`BlockFromToEvent` : même parcelle), pistons, seaux, poudre d'os, arbres, éponges, formation de blocs hors
    parcelle, distributeurs, explosions, TNT, feu (seulement le briquet du bâtisseur chez lui), brûlure, fonte, pousse,
    feuilles, blocs qui tombent, toute apparition (objets, orbes, projectiles sauf feux d'artifice des résultats ;
    autres entités dans une parcelle, sous la limite), cadres, supports d'armure, véhicules (on n'y monte pas), dégâts
    (jamais pour les joueurs ; décor : seulement le bâtisseur chez lui).
  - `MenuParcelle` (54 cases) : 27 sols, 9 biomes (clé lue dans le registre au clic ; `refreshChunk` des chunks de la
    parcelle), 4 heures. `ReglagesBuildBattle` (`minijeux.yml` `jeux.buildbattle`).
- `jeux/essai/JeuEssai` : la plateforme d'essai (cachée par défaut), qui sert au banc du cadre (B4, B12).
- `MiniJeuxModule` (implémente `MiniJeuxPorte` et `Cadre`), `EcouteurJeux` (dégâts : jamais de vraie mort, salon
  sans dégâts ni faim, vide du salon, attente immobile, blocs, objets, menu), `MenuJeux`, `ObjetsSalon`
  (boussole, lit, porte), `MiniJeuxAdmin` (`/leqg minijeux …`), `MiniJeuxSettings` (`minijeux.yml`, suivi par
  `ConfigUpdates`). État dans `data.yml` `modules.minijeux` (fermé par l'admin, parties jouées, victoires) : rien ne
  repart vers la survie.

**Ce que font les autres modules** : survie (tableau et liste des joueurs seulement pour les joueurs en survie et
pas en passage, remis tout de suite sur `EspaceChangeEvent`), chat (`worldLabel` « Mini-jeux » ; la proximité est déjà
par monde, `!` reste global), voice (`radioCapable` faux aux mini-jeux : ni émettre ni recevoir ; `/radio donner`
refuse un joueur aux mini-jeux), menu admin (« Aller vers » / « Faire venir » refusés d'un espace à l'autre).

## 7 bis. Module LOUPGAROU (`fr.leqg.loupgarou`, 2.4.0) — le Loup-Garou en temps réel dans la survie

Conception de référence : `docs/dev/LOUP-GAROU.md` (les sections 0 bis et 0 ter font foi ; § 13.1 : ce qui est codé).
Fichiers : `loupgarou/*.java`, `loupgarou/coeur/*.java` (logique pure, sans Bukkit, JUnit), `loupgarou.yml`, tests
`src/test/java/fr/leqg/loupgarou/**`. Enregistré après `minijeux`. Bancs : LG1 à LG7 (`docs/dev/TESTING.md`).

1. **Une couche sur la survie**, pas un espace : personne ne change de monde ni de mode de jeu, aucun bloc posé,
   aucune recette, aucun progrès. Lieux dans `data.yml` (`modules.loupgarou` : maisons, entrées, mairie,
   `squaremap-a-rendre`). La partie : `plugins/LEQG/loupgarou/partie.yml` (`PartieStore` : écriture atomique, `.bak`,
   fichier illisible mis de côté, archive dans `historique/`), avec le **journal des choses à défaire** (équipe
   d'origine, squaremap, tombes, objets donnés) rejoué à la fin, au démarrage et à la connexion.
2. **Le temps du jeu = l'heure du monde de survie** (`Horloge` : compteur sur disque, rattrapage dans l'ordre, un
   recul devient un saut en avant ; aucune résolution sautée). L'heure du monde est écrite dans `partie.yml` dès
   qu'elle a bougé de 1 200 ticks ; au démarrage, si le monde a reculé (dernière sauvegarde après un plantage, ≤ 2
   jours), on lui rend l'heure d'avant (`recalerHeure`).
3. **Objets du jeu** (`ObjetsLG`) : PDC `leqg:lg_objet` + `leqg:lg_partie` + `Keys.markCustom`, incassables, sans
   dégâts, non consommables ; ni jetés, ni rangés, ni perdus (`GardeLG`) ; réconciliés chaque seconde ; retirés
   partout à la fin, à `/lg quitter` et à la connexion de qui n'est plus dans la partie. Les pouvoirs passent par les
   objets, sur place (`JeuLG`) : aucune commande pour agir.
4. **Cacher et protéger** (`Deguisements`, `GardeLG`, `Tombes`) : équipe `leqg_lg` (pseudos), modificateur
   `leqg:loupgarou` sur la portée de la barre de repérage, « ● » de Tab retiré (`SurvieModule.crochetNomListe`),
   squaremap (sans persistance), morts cachés aux vivants (`hidePlayer`), coups entre participants annulés, nuit non
   sautée (`ClockTimeSkipEvent`), maisons protégées, zone limite, `/minijeux` refusé. Tombe décor : entités
   d'affichage étiquetées `leqg_lg_tombe`.
5. **Pont vers le chat et le vocal : `fr.leqg.social.CalqueJeu`**, posé par le module (`plugin.calqueJeu(...)`,
   `CalqueLG`) et lu sur le thread principal par le chat et le vocal, qui le recopient dans leurs instantanés :
   `statut(uuid)` = `AUCUN` / `VIVANT` / `MORT` (mort du jeu, ou parti en cours de partie), `radios(player)` = canal
   d'émission et canaux écoutés des radios du jeu, `meute(uuid)` / `ecrireMeute(...)` = chat écrit des loups.
   - **Vocal** (`VoiceModule.rebuildSnapshot`, `PlayerVoiceState.gameLocked/ghost`) : pour un participant, le
     talkie normal est ignoré (ni émission ni écoute) ; ses radios du jeu sont des fréquences réservées
     (`Frequencies.CANAL_VILLAGE` 100, le jour seulement ; `CANAL_MEUTE` 101, loups vivants) qu'aucune molette ne
     règle (`isValid` 1–99, `isChannel` 1–101) et qui passent par le chemin radio habituel (effet, sons, ignorer si
     proche). `VoiceRouter` : la voix d'un mort est **annulée** (`event.cancel()`) et relayée telle quelle, en son
     statique sur le canal `leqg-lg-morts:<uuid>`, aux autres morts (toute distance) et à l'écoute admin ; un
     participant n'est jamais destinataire de l'écoute. `JoinGroupEvent` / `CreateGroupEvent` annulés pour un
     participant (annulables en SVC 2.6.27), et `SvcVoiceBackend.tick` sort d'un groupe un participant qui y était
     déjà (`connection.setGroup(null)`), avec un message (`VoiceContext.GroupRefused`).
   - **Chat** (`ChatSnapshot.PlayerSnap.jeu/meute`, `ProximityRouter.Kind.AU_DELA`) : `!`, `/g` refusés à un
     participant ; `/msg` (et toute commande privée de `chat.yml`) refusée à un participant et vers lui (sélecteur
     `@…` compris si un participant est en ligne) ; un mort écrit seulement aux autres morts (« ☠ [Au-delà] »,
     console, écoute) ; un loup vivant qui commence son message par `#` écrit à la meute (événement annulé : rien
     dans le journal avant la fin, où `finir` recopie ces lignes du récit). `EcouteCommand` refuse l'écoute à un
     participant ; `AdminMenus` refuse la téléportation entre participants.
6. **Robustesse** : au démarrage, une partie lancée est mise **en pause** (`marque pause = redemarrage`) ;
   `/lg reprendre` (organisateur, admin, ou un participant si l'organisateur est absent) rattrape les étapes dans
   l'ordre. `/lg pause` (`marque pause = manuelle`) : rien ne se joue ; `/lg reprendre` pose `reprise-aube` et
   l'étape `REVEIL` suivante reprend la partie (nuit et vote oubliés, `jourZero` décalé : les jours de pause ne
   comptent pas). En pause, `JeuLG.enCours()` vaut null (aucune action), l'horloge suit le monde, les objets sont
   réconciliés, barre « ⏸ Partie en pause ». Absence d'un vivant (`absence-jours`, 1 jour Minecraft par défaut) :
   il quitte le village (mort `ABANDON`, sans pouvoir).
7. **Commandes** : `/maison [voir|retirer]`, `/entree`, `/mairie`, `/lg creer|rejoindre|quitter|lancer|annuler|
   arreter|pause|reprendre|role|etat|maisons|regles|compo|menu|vote|choix|meute` (permissions `leqg.loupgarou.jouer` et
   `leqg.loupgarou.organiser`, accordées à tous), `leqg lg etat|arreter|nettoyer` (admin) et une ligne dans
   `leqg diag`.

## 8. Déploiement (ops)

- **Minestrator** (MyBox 8, Paper 26.3, Java 25) : voir `docs/DEPLOIEMENT-MINESTRATOR.md`. Le pack serveur
  (`dist/leqg-server-pack.zip`) apporte le plugin LEQG et les réglages des plugins tiers ; les plugins tiers viennent
  de liens Modrinth exacts.
- Docker (image `itzg/minecraft-server`, `TYPE=PAPER`, `VERSION=26.3`, `GENERIC_PACK`) : voir
  `docs/DEPLOIEMENT-JELASTIC.md` et `server/`. Ports : 25565/TCP (jeu), 24454/UDP (vocal).
