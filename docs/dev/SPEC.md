# LEQG — Spécification technique (contrat entre modules)

> Document de travail pour les développeurs (humains ou agents). Les docs joueurs/admin sont ailleurs dans `docs/`.

## 0. Vue d'ensemble

Serveur Minecraft **Java 26.3**, logiciel **Paper 26.3** (build 263), **Java 25**.
Un seul plugin maison : **LEQG** (`plugin/`, Maven, package `fr.leqg`), + plugins tiers :
**Simple Voice Chat** (`voicechat`, 2.6.27, API `de.maxhenkel.voicechat:voicechat-api:2.6.27`) et **GravesX** (tombes).
Les joueurs installent seulement Fabric + le mod Simple Voice Chat (client) — le reste du jeu est vanilla.

Concept : **« La Brume »**. Le monde (Overworld) est couvert d'une Brume : on ne peut aller que dans les
chunks libérés. On démarre sur 3×3 chunks autour du **Sanctuaire** (spawn). Au centre : **le Cœur**.
On lui fait des **offrandes** (requêtes d'objets variés, remplies en commun). Chaque offrande remplie
donne des **Lueurs** (monnaie d'équipe partagée). **1 Lueur = 1 chunk libéré**, choisi par les joueurs
(carte de la Brume ou `/lueur`). Plus on avance, plus une offrande rapporte de Lueurs.
5 chapitres ; chaque chapitre se termine par un **Rite** (offrande finale fixe) qui ouvre le suivant :

| Ch. | Nom | Ouvre / particularité | Lueurs / offrande (défaut) |
|---|---|---|---|
| 1 | L'Éveil | survie de base | 1 |
| 2 | La Forge | Bram le Forgeron + Orvin le marchand ambulant | 2 |
| 3 | Les Profondeurs | (mines, diamants) | 3 |
| 4 | Les Terres Brûlées | **le Nether s'ouvre** (portails allumables) | 4 |
| 5 | L'Œil | **12 cadres du portail de l'End apparaissent au Sanctuaire** → Dragon | 6 |

Victoire = Dragon de l'End tué → la Brume se dissipe (monde entier libre), feu d'artifice, Hall des héros.

Durée visée : 4 à 5 semaines à 5-6 joueurs, 3-4 soirs/semaine (~30-38 h, voir `docs/CONCEPT.md` §4). Pas de
corvée : quantités modestes et variées, mises en commun, ajustées au nombre de joueurs actifs.

## 1. Environnement de dev

- JDK 25 : `/opt/jdk25` → `export JAVA_HOME=/opt/jdk25 PATH=/opt/jdk25/bin:$PATH`
- Build : `cd plugin && mvn -q -B package` → `plugin/target/LEQG-1.0.0.jar` (tests JUnit 5 inclus).
- API : `paper-api 26.3.build.263-stable` (Adventure **5.2.0**), `voicechat-api 2.6.27`. Pour vérifier une API :
  jars dans `~/.m2/repository/...` → `javap -cp <jar> <classe>`.
- Banc de test (scratchpad de la session) : voir `TESTING.md` (même dossier).

### Faits vérifiés sur Paper 26.3
- `plugin.yml` classique avec `api-version: '26.3'` : OK. Commandes enregistrées EN CODE via
  `plugin.registerCommand(name, description, aliases, BasicCommand)` (on étend `fr.leqg.core.command.LeqgCommand`).
  À appeler dans `enable()` (pendant onEnable). Ne PAS ajouter de commandes dans plugin.yml.
- `org.bukkit.entity.Mannequin` existe (PNJ à apparence de joueur) : `setImmovable`, `setDescription(Component)`,
  `setProfile(ResolvableProfile)`, `getEquipment()`.
- `World#getComputedBiome(x,y,z)` : biome calculé sans charger/générer le chunk (pour les indices de biome).
- `World#locateNearestStructure(Location, org.bukkit.generator.structure.Structure, int, boolean)` → `StructureSearchResult`.
- GameRules : classe `org.bukkit.GameRules` (ex. `GameRules.PLAYERS_SLEEPING_PERCENTAGE`, `GameRules.RESPAWN_RADIUS`,
  `GameRules.KEEP_INVENTORY`) avec `world.setGameRule(rule, value)`.
- `ClickEvent.callback(...)` (Adventure) disponible : texte cliquable sans commande.
- Tags d'objets : `Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class)` ; nouvelle essence `POPLAR` (peuplier).
- `Bukkit.createMerchant(Component)` existe (marchand).
- Le premier démarrage d'un monde prend ~30 s.

## 2. Règles communes (OBLIGATOIRES)

1. **Tout texte visible par les joueurs est en français** (accents corrects, tutoiement, ton chaleureux un peu
   épique, une pointe d'humour). Format **MiniMessage** via `fr.leqg.core.Msg` (`Msg.mm`, `msg.send`, `Msg.p`).
   Les textes de joueurs passent TOUJOURS par `Msg.p(...)` (non interprétés). Un `<mot>` LITTÉRAL dans un texte
   (usage, aide : `/mute <joueur>`) s'échappe : `"\\<joueur>"` — sinon un placeholder ou une balise du même nom
   le remplace (ex. `<n>` dans `/leqg lueurs ... <n>` affichait le nombre de Lueurs).
2. Noms d'objets vanilla : `Component.translatable(material.translationKey())` (le client traduit en français).
3. **Thread principal** pour toute l'API Bukkit, sauf indication contraire. Le vocal (SVC) et le chat (`AsyncChatEvent`)
   tournent hors du thread principal : ils ne lisent que des **instantanés** (snapshots) thread-safe mis à jour
   par une tâche du thread principal.
4. Chaque module ne touche QUE ses fichiers (voir §8). Le noyau `fr.leqg.core` et `LeqgPlugin` sont figés :
   si un module a besoin d'un changement du noyau, il le signale dans son rapport au lieu de le faire.
   Exception : chaque module peut ajouter des méthodes PUBLIQUES à SA propre classe `XxxModule`.
5. Objets spéciaux LEQG : toujours `Keys.markCustom(item)` (jamais acceptés en offrande/ingrédient).
   Entités gérées : PDC `Keys.ENTITY_ROLE` (String) pour les retrouver/nettoyer (ex. "pnj:oracle", "affichage:coeur").
6. Config : chaque module a son ou ses fichiers YAML dans `src/main/resources/` (commentés en français),
   chargés via `plugin.loadModuleConfig("xxx.yml")`. État persistant : `Module.load/save(ConfigurationSection)`
   (section `modules.<id>` de data.yml) + `plugin.state().markDirty()` après modification.
7. Robustesse : un fichier de config erroné ne doit pas faire planter (log WARNING en français + valeur par défaut).
   Pas de `printStackTrace` ; utiliser `plugin.getLogger()`.
8. Admin : sous-commandes `/leqg <x>` via `plugin.adminCommand().register(new Subcommand(...))`, réponses lisibles
   aussi depuis la console/RCON (pas seulement des actions bar). La console et RCON reçoivent automatiquement du
   **texte brut** (ni `§`, ni couleurs : `Msg.send/raw/broadcast` et toute commande `LeqgCommand`, voir
   `core.command.PlainConsole`) ; une commande qui exige un joueur le dit et donne l'équivalent console
   (`leqg bypass <joueur>`, `leqg brume liberer <cx> <cz>`...). Joueurs en **créatif/spectateur** ou avec
   `/leqg bypass` : `plugin.bypass().isBypassing(p)` → ignorent Brume et protections.
9. Performance : pas de scan de monde lourd en boucle ; tâches répétitives ≤ 1×/5 ticks par joueur ; caches.
10. Pas de dépendance supplémentaire (pas de shade). Java 25 autorisé (records, switch, pattern matching).
11. Tests unitaires JUnit 5 pour la logique pure (calculs, génération, parsing, DSP...) dans `src/test/java`.

## 3. Le noyau (déjà écrit — lire le code)

- `LeqgPlugin` : accès `msg()`, `state()`, `brume()`, `sanctuary()`, `spy()`, `mutes()`, `bypass()`,
  `adminCommand()`, modules `progression()`, `brumeModule()`, `monde()`, `chat()`, `voice()`, `loadModuleConfig()`.
  Ordre d'activation : progression → brume → monde → chat → voice. Un module en erreur n'empêche pas les autres.
- `GameState` : chapitre, Lueurs (`addLueurs`, `spendLueurs`), victoire/héros, Sanctuaire, contributions
  (`addContribution(uuid, nom, points)`, `leaderboard()`), joueurs actifs, multiplicateur de coût
  (`effectiveCostMultiplier()`), sauvegarde.
- `BrumeService` : `isLocked(Location)`, `isLockedChunk(world,cx,cz)`, `isUnlocked`, `isFrontier`,
  `unlock(cx,cz,player,cause)`, `unlockSquare`, `lock`, `tryUnlockWithLueur(player,cx,cz)` → `UnlockResult`,
  `setEnabled`, `isEnabled` (false après victoire). Seul l'Overworld est verrouillé.
- `Sanctuary` : géométrie (voir javadoc) : `spawn()`, `coeurBlock()`, `isCoeur(block)`, `npcAnchor(id)`,
  `isInside(loc)`, `block(dx,dy,dz)`, `at(dx,dy,dz)`.
- `SpyService` (écoute admin, thread-safe), `MuteService` (mutes chat+vocal, thread-safe, persistant), `Bypass`.
- **Barres d'action** (`ActionBars`, thread-safe) : `plugin.msg().actionBar(joueur, texte, ...)` RÉSERVE la barre de ce
  joueur 3 s (`msg.actionBar(joueur, millis, texte, ...)` pour une autre durée) ; l'indicateur permanent de `/ecoute`
  (module chat, seul à écrire par `player.sendActionBar`) attend la fin de la réservation. Aucun module n'a rien à
  faire de plus : avertissements de la Brume, quêtes, Nuit de Brume, coffres, protection, radio restent lisibles.
- `ItemSpec` : "OAK_LOG", "#logs", "@nourriture", suffixe "|Nom affiché" ; `matches`, `count`, `take`, `displayName`, `icon`.
  `count` et `take` regardent les 36 cases de l'inventaire puis la main secondaire (`carriedSlots`), jamais
  l'armure ; `takePlan` (logique pure) répartit le prélèvement, `applyTakePlan` le réécrit (`setStorageContents`,
  `setItemInOffHand`).
  Les objets « personnels » (`ItemSpec.isPersonal` : usés, enchantés ou renommés) ne correspondent JAMAIS : « Déposer »
  n'avale pas la pioche avec laquelle on mine.
- Robustesse (noyau) : `plugin.loadModuleConfig(f)` ne lève jamais d'exception — fichier absent → recréé ; erreur de
  syntaxe, fichier vide → contenu du jar utilisé en entier + avertissement français (ligne, cause) ; fichier en
  Windows-1252 → lu quand même. État visible dans `/leqg diag config`. Les modules signalent eux-mêmes les MAUVAISES
  VALEURS (type, bornes) en nommant la clé, via `plugin.debug().problem(...)`.
- Mises à jour des fichiers de configuration (`ConfigUpdates`, appelé par `ConfigFiles.load` après une lecture sans
  erreur) : `plugins/LEQG/suivi-des-modeles.txt` note, par fichier, le SHA-256 de la version du jar dont il est issu
  (à la création, ou quand le fichier est identique à la version du jar). Fichier identique à sa version notée (ou,
  sans suivi, à une version des packs publiés avant ce mécanisme : `PublishedConfigs`, liste figée) alors que le jar
  en apporte une autre : copie dans `anciens/<nom>-<date>.yml`, remplacé de façon atomique, une ligne INFO. Fichier
  modifié : jamais touché, version du jar dans `modeles/<nom>`, ⚠ dans `leqg diag config` (et un WARNING au
  démarrage) si le jar a changé depuis la version notée (sans suivi ni version publiée reconnue : ⚠ dans le diag et
  une ligne INFO). Suivi illisible ou écriture impossible : rien n'est remplacé, avec un avertissement. Jamais
  data.yml, jamais un fichier vide ou en erreur ; un fichier lu en Windows-1252 n'est jamais remplacé. Un module ne
  doit jamais écrire dans ses fichiers de configuration (il passerait pour « modifié par l'admin »).
- `PackInfo` : `leqg diag` et `leqg info` lisent la ligne « Pack construit le … » de `leqg-pack.txt` (dossier du
  serveur), écrite par `scripts/build-pack.sh`.
- data.yml : écriture atomique + forcée sur le disque, copie de secours `data.yml.bak`, restauration automatique ;
  si tout est illisible : mode sécurité (`state().isLoadFailed()` : aucun module ne démarre). Après
  `/leqg reset confirmer` (`state().isResetPending()`) : les mutateurs de `GameState` et `BrumeService.unlock/lock`
  sont ignorés jusqu'au redémarrage — un module ne doit pas jouer de mise en scène (titres, événements) pour un
  changement que le noyau a refusé. Pendant ce temps, `Sanctuary.isStanding()` reste vrai (l'ancien Sanctuaire est
  debout, `isBuilt()` est faux) : `isCoeur()`, `isInside()`, la protection, le refuge et les affichages s'en servent.
  Toute mise en scène différée doit retester `isResetPending()` avant de parler (progression : `stageStill(étape)` ;
  brume : `UnlockEffects.staged` ; monde : le `BooleanSupplier still` des réactions, `BrumeChestManager.spawnStillWanted`,
  `QuestManager.announceNextQuest`, `DialogueService.conversationGoesOn` et `NightRules.shouldStart`, qui retestent
  aussi la victoire là où elle compte). Le module monde gèle aussi les quêtes (`advance` et `deliver` ne font rien),
  les Coffres de Brume (un coffre ouvert devient aussitôt un coffre ordinaire : `BrumeChestManager.opening`) et ses
  sous-commandes admin qui changeraient la partie (`MondeCommands.changesState`, comme `BrumeAdmin.changesState`).
  À la connexion d'un joueur : message de transparence à 40 ticks, accueil à 70, récompenses mises de côté à 100
  (sur l'écran de mort : nouvel essai toutes les 2 s pendant 3 minutes, et de toute façon 1 s après sa réapparition,
  `PlayerPostRespawnEvent` et `RespawnDelivery`, jamais avant les 100 ticks ni deux fois ; data.yml est écrit juste
  après la remise). Après la victoire et pendant une remise à zéro, `QuestManager.lueursReward` donne 0 Lueur.
  Les réponses en lecture seule le disent : en mode sécurité, `leqg info`, `leqg diag partie`, `leqg lueurs` et
  `leqg cout` (sans valeur) précisent que leurs chiffres sont des valeurs par défaut, et la console ne donne pas de
  chapitre au démarrage ; pendant une remise à zéro en attente, `leqg info`, `leqg brume info`, `leqg diag partie` et
  `leqg lueurs` que ce sont déjà ceux de la nouvelle partie (`leqg cout` : la remise à zéro garde le multiplicateur et
  les joueurs actifs).
  Nether : une partie neuve qui trouve une bordure centrée en 0, 0 et plus petite que celle de Minecraft la reprend
  (`bordure-posee: true`).
- `Msg.RESET_REFUSED` : la réponse commune de toute sous-commande `/leqg` refusée entre « leqg reset confirmer » et
  le redémarrage (parfois suivie d'une précision). Le noyau s'en sert (`leqg lueurs` et `leqg cout` avec une valeur),
  et les constantes `RESET_REFUSED` de la progression, de la brume et du monde y renvoient : un nouveau refus
  l'utilise aussi, au lieu d'un texte à lui. (Côté joueurs, `/lueur` et `/brume` disent que la Brume est suspendue :
  `BrumeModule.SUSPENDED`.)
- `AdminCommand.MODULE_SUBCOMMANDS` : chaque sous-commande `/leqg` enregistrée par un module doit y figurer, avec son
  module (`SousCommandesDesModulesTest` le vérifie sur le code). Si ce module n'a pas démarré (mode sécurité,
  erreur), `/leqg` le dit au lieu de « Sous-commande inconnue ».
- `/leqg diag perf [secondes]` : profil du thread principal (part de LEQG par point d'entrée), sans outil externe.
- Événements (`fr.leqg.core.event`) : `ChunkUnlockEvent(cause START|LUEUR|ADMIN|REWARD)`, `ChapterChangeEvent(old,new,silent)`,
  `RequestCompleteEvent(chapter, rite, lueurs, player)`, `VictoryEvent(heroes)`.
- Commandes : `LeqgCommand` (base de commande joueur), `Subcommand` (sous-commande /leqg).

## 4. Lore (bible commune — rester cohérent)

- La terre s'appelle **Valbrume**. Jadis prospère autour du **Cœur** (un cristal de lumière vivante).
- Le **Dragon de l'End**, « l'Ombre Ailée », a jeté la **Brume** sur le monde pour éteindre le Cœur. La Brume dévore
  les terres, les souvenirs et les voix.
- Les derniers **Gardiens** se sont réfugiés au **Sanctuaire** et ont attendu les **Éveillés** : les joueurs,
  qui se réveillent là au début. Chaque offrande ravive le Cœur ; sa lumière (les Lueurs) repousse la Brume.
- Les Gardiens (PNJ) : **Elya l'Oracle** (gardienne du Cœur, narratrice, sage et un peu mystérieuse) ;
  **Sila l'Éclaireuse** (exploratrice qui s'est perdue dans la Brume et en est revenue, vive, taquine) ;
  **Bram le Forgeron** (bourru, bon cœur, apparaît au chapitre 2) ; **Orvin le marchand ambulant**
  (bavard, roublard, passe de temps en temps à partir du chapitre 2).
- **Aldric** : le dernier Éveillé avant les joueurs, qui a échoué. Ses **Pages perdues** (10) sont dispersées dans
  les **Coffres de Brume** : elles racontent son voyage et donnent des indices (Nether, yeux de l'Ender...).
- Chapitre 4 : le Nether = **les Terres Brûlées**, où l'Ombre Ailée a caché les « Flammes captives » (blazes).
  Les perles de l'Ender = « Yeux de l'Ombre ». Chapitre 5 : le **Sceau** du Sanctuaire s'ouvre sur l'ancien portail.
- Fin : la Brume se dissipe, Valbrume renaît, les noms des Éveillés sont gravés au Sanctuaire.
- Le serveur s'appelle **LEQG** (communauté Discord). Les joueurs = « les Éveillés de LEQG ».

## 5. Module PROGRESSION (`fr.leqg.progression`) — Sanctuaire, Cœur, offrandes, chapitres, HUD, victoire

Fichiers : `progression/**`, `src/main/resources/chapitres.yml`, tests `src/test/java/fr/leqg/progression/**`.

1. **Premier démarrage** (si `!state.isSanctuaryBuilt()`) : choisir l'emplacement : en spirale autour du spawn du monde
   (pas de 16 blocs, rayon max configurable ~1500), premier chunk dont le biome calculé (`getComputedBiome` au centre,
   y=64) est dans une liste « bon départ » de biomes BOISÉS (`chapitres.yml` > `reglages.sanctuaire.biomes-depart` :
   forest, birch_forest, flower_forest, taiga, old_growth_*_taiga, dark_forest, cherry_grove, savanna, ... ; plains,
   sunflower_plains et meadow sont refusés, faute d'arbres) ET dont la surface n'est pas liquide, avec du bois dans les
   8 chunks voisins (note de l'emplacement : voir les commentaires de `chapitres.yml`).
   Centre = milieu du chunk (cx*16+8, cz*16+8). Construire le Sanctuaire (géométrie de `Sanctuary`) : aplanir/vider
   l'air au-dessus (≈10 blocs), fondations jusqu'au sol, plateforme jolie (pierre taillée, mousse, variations),
   4 piliers + lanternes, Sceau décoratif 5×5, socle + Cœur (bloc `CRYING_OBSIDIAN` conseillé),
   bancs/décor léger. Puis `state.setSanctuary(...)`, spawn du monde = `sanctuary.spawn()`, gamerule
   `RESPAWN_RADIUS`=0, `PLAYERS_SLEEPING_PERCENTAGE` (config `pourcentage-sommeil`, défaut 33 : 1 dormeur jusqu'à
   3 joueurs, 2 de 4 à 6), reposé sur le monde principal à chaque démarrage et à chaque `/leqg reload` s'il a changé
   (une ligne dans la console), et `brume().unlockSquare(centre, rayon 1, null, START)`.
   Commande admin pour reconstruire / déplacer (`/leqg sanctuaire rebuild|ici|tp`).
2. **Le Cœur** : clic droit sur le bloc → menu (inventaire 54 cases) : offrande en cours (une case par objet avec
   progression « 12 / 32 » en lore), bouton **Déposer** (prend dans l'inventaire, puis dans la main secondaire, tout ce
   qui sert, jamais l'armure, avec les règles de `DepositRules` ; dans la main secondaire, seulement une pile qui
   n'est pas de l'équipement, `DepositRules.depositAllTakesOffHand` : ni bouclier, totem, outil, ni boussole, horloge
   ou carte, qu'un clic sur leur ligne prend ; répartition par `ItemSpec.takePlan`, case de la main secondaire
   `ItemSpec.offHandIndex`), **Carte de la Brume** (`plugin.brumeModule().openMap(p)`), **Classement**, **Journal**,
   **Relancer l'offrande** (nombre limité par offrande, config), infos chapitre + Lueurs. Le dépôt n'est possible
   qu'au Cœur (≤ 6 blocs).
   Au-dessus du Cœur : `TextDisplay` (titre chapitre + progression de l'offrande, mis à jour) et `ItemDisplay`
   qui tourne lentement (ex. HEART_OF_THE_SEA) ; recréés si absents (rôle PDC). Le bloc du Cœur est indestructible.
   Chaque objet déposé donne des points de contribution (`state.addContribution`).
3. **Offrandes** (`chapitres.yml`) : par chapitre : nom, sous-titre, textes d'intro (pour titres/chat), pages de
   journal, `offrandes` (nombre à remplir avant le Rite), `lueurs-par-offrande`, `pool` d'objets
   (ItemSpec + quantité de base + poids), nombre d'objets par offrande (`objets-par-offrande`, 2 à 3 dans le
   `chapitres.yml` livré), `rite` (`objets` : liste fixe ; `recompense` : Lueurs + objets éventuels).
   Quantité finale = base × `state.effectiveCostMultiplier()` ± `variation` (15 %, pas pour un Rite), arrondie
   joliment (`roundNice`, ≥ 1), plafonnée par le `max` de l'entrée, sinon par `quantite-max` (192) ; une entrée
   `fixe` de Rite garde sa quantité. Génération sans doublon dans une même offrande. Une entrée de pool marquée
   `selon-biome: oui` (objet qui dépend d'un biome, d'une structure ou d'Orvin) n'est jamais tirée, ni à la
   relance, dans les `reglages.offrandes.premieres-sans-biome` (2) premières offrandes du chapitre 1. Remplir une
   offrande → Lueurs, son, message à tous, `RequestCompleteEvent`, nouvelle offrande (ou le Rite quand le quota est
   atteint). Rite rempli → chapitre suivant.
   Chapitre 5 : pas de Rite ; offrandes « bonus » illimitées (6 Lueurs) ; objectif affiché : vaincre le Dragon.
   Contenu à écrire avec soin (équilibrage : une offrande ≈ 10-20 min de jeu à plusieurs au chapitre concerné,
   jamais 64 fois le même objet rare ; ch.1 bois/pierre/nourriture/laine/cuir ; ch.2 fer/charbon/cuivre/outils ;
   ch.3 or/redstone/lapis/diamant/obsidienne (Rite : de quoi faire un portail du Nether + diamants) ;
   ch.4 bâtons de blaze, verrues du Nether, quartz, perles de l'Ender, etc. ; Rite ch.4 : ce qu'il faut
   pour les yeux de l'Ender). Utiliser des tags (#logs, #wool, #planks...) pour éviter la loterie des biomes.
4. **Chapitres** : `advanceChapter()` (public) : titres à tous, sons, lore dans le chat, récompense,
   `state.setChapterRaw(n)`, puis `ChapterChangeEvent(old, new, silent=false)`. Admin : `/leqg chapitre <n>` (silencieux possible).
   Tout premier passage d'un joueur au chapitre 1 (sans victoire) : il reçoit les lignes d'`intro` du chapitre 1, à
   60 ticks d'écart, après l'accueil (70 ticks). Tout premier passage en cours de partie : sa part des Rites déjà
   accomplis (chapitres précédents, les quatre après la victoire) passe par les récompenses en attente et lui est
   remise 100 ticks après son arrivée.
   Chapitre 5 : ouvrir le Sceau : 12 `END_PORTAL_FRAME` (orientés vers l'intérieur, sans œil) sur le pourtour 5×5
   sans les coins, intérieur 3×3 = AIR au niveau floorY, fond floorY-1 solide (ex. obsidienne). (Aussi à l'activation
   du module si chapitre ≥ 5 et cadres absents.) La protection du Sanctuaire DOIT autoriser la pose d'yeux de l'Ender
   dans les cadres et l'entrée dans le portail.
5. **HUD** : BossBar (chapitre + progression de l'offrande), tableau latéral (Lueurs, chapitre, offrande %, chunks
   libérés, joueurs en ligne), en-tête/pied de la liste des joueurs. `/hud` pour masquer/afficher (par joueur).
   `refreshHud()` public, appelé par les autres modules. Entre « leqg reset confirmer » et le redémarrage, le chapitre,
   les Lueurs et les chunks sont déjà ceux de la nouvelle partie (à zéro) alors que l'ancien monde est toujours là :
   ni la BossBar, ni le tableau (« ❖ Partie remise à zéro », « Nouvelle partie au redémarrage », joueurs en ligne,
   commandes), ni la liste des joueurs (`resetSidebarLines`, `resetTabHeader`, `resetTabFooter`), ni le menu du Cœur
   (chapitre, Lueurs, classement) n'en montrent aucun.
6. **Commandes joueurs** : `/journal` (livre écrit : pages des chapitres atteints), `/classement`, `/coeur` (infos de
   l'offrande à distance, lecture seule). Pendant une remise à zéro en attente, la première page du journal et
   `/classement` disent la remise à zéro au lieu des chiffres de la nouvelle partie.
7. **Protection du Sanctuaire** (`sanctuary.isInside`) pour qui ne contourne pas : casser/poser, seaux, explosions
   (retirer les blocs protégés des listes), feu, pistons entrant/sortant, endermen, piétinement. Exceptions : yeux de
   l'Ender dans les cadres, portail de l'End.
8. **Victoire** : mort de l'EnderDragon (monde de l'End) la première fois → héros = contributeurs + joueurs présents
   dans l'End (`ProgressionModule.victoryHeroes` ; liste vide, cas de `/leqg victoire` sans offrande ni joueur dans
   l'End : joueurs connectés ; sans eux, aucun nom, sans ligne « Héros de Valbrume », Hall « Valbrume est libérée de
   la Brume », réponse et console « personne n'a fait d'offrande et aucun joueur n'est en jeu (les spectateurs ne
   comptent pas) », récit `reglages.victoire.messages-sans-heros` de `chapitres.yml` (ou `reglages.victoire.messages`
   s'il est absent ou vide), où Elya ne parle pas de noms gravés ; l'accueil d'après la victoire et l'épilogue du
   journal n'en parlent pas non plus). Un spectateur ne compte jamais : ni dans l'End (ni gravé, ni gerbe
   de fusées, ni retour attendu pour le feu d'artifice du Sanctuaire), ni parmi les connectés ; celui qui a fait des
   offrandes reste un héros. `state.setHeroes`, `state.setVictory(true)`, `brume().setEnabled(false)`,
   `VictoryEvent`, titres, feux d'artifice au Sanctuaire pour les joueurs présents, Hall des héros (`TextDisplay` au
   sud de la plateforme). Avant la victoire, le Hall affiche le classement des contributions ; pendant une remise à
   zéro en attente : « Une toute nouvelle aventure commence au redémarrage du serveur », avec les héros d'une partie
   gagnée. Admin : `/leqg victoire` (simulation).
9. `chapterName(int)` et `openCoeurMenu(Player)` publics (déjà en stub).

## 6. Module BRUME (`fr.leqg.brume`) — faire respecter la Brume

Fichiers : `brume/**`, `src/main/resources/brume.yml`, tests `src/test/java/fr/leqg/brume/**`.

1. **Empêcher d'entrer** dans un chunk verrouillé (sauf bypass) : `PlayerMoveEvent` (seulement si on change de chunk
   ou si la destination est verrouillée : repousser vers `from`, petit recul, son + message action bar avec délai),
   véhicules (`VehicleMoveEvent` → repousser/éjecter), téléportations (`PlayerTeleportEvent` : perle, chorus, commande
   non-admin... → annuler si destination verrouillée), arrivée par portail (`PlayerPortalEvent`/`EntityPortalEvent`
   vers l'Overworld dont la destination est verrouillée → annuler puis téléporter au `sanctuary.spawn()` avec message
   « La Brume a dévié le portail… »), connexion dans un chunk verrouillé → Sanctuaire, vérification périodique (~2 s)
   de sécurité. Élytres : idem move.
2. **Interactions à travers la frontière** : annuler casse/pose/seau/interaction de bloc dans un chunk verrouillé ;
   liquides qui coulent vers un chunk verrouillé (`BlockFromToEvent`) ; pistons ; explosions (retirer les blocs
   verrouillés) ; croissance d'arbres/structures (`StructureGrowEvent`) ; feu.
3. **Visuel** : mur de particules (DUST gris-blanc + un peu de WHITE_ASH, configurable) le long des bords entre zone
   libre et Brume, **uniquement près de chaque joueur** (rayon ~20 blocs, autour de sa hauteur), envoyé à lui seul
   (`player.spawnParticle`), toutes les ~10 ticks, avec un plafond de particules par joueur. Action bar quand on
   s'approche (< 3 blocs) : « 🌫 La Brume est épaisse ici… Lueurs : N — /brume ».
4. **Effet de libération** (écoute `ChunkUnlockEvent`, cause LUEUR/ADMIN/REWARD) : message à tous
   (« Pseudo a repoussé la Brume vers le nord-est (biome Forêt de bouleaux) »), son, particules/éclat au centre du
   chunk pour les joueurs proches. `refreshHud()`.
5. **Carte de la Brume** (`openMap(Player)`, commande `/brume`) : inventaire 54 cases = grille 9×5 de chunks
   (rangées 1-5) centrée sur le joueur (ou le Sanctuaire), rangée du bas = navigation (flèches N/S/E/O, recentrer,
   fermer) et infos (Lueurs). Haut = nord. Cases : libéré (vitre verte ; tête/étoile = position du joueur ;
   Sanctuaire marqué), **frontière libérable** (vitre jaune/lime, lore : coordonnées, biome calculé
   (`getComputedBiome`, nom en français via `Component.translatable(biome.translationKey())`), « Clic : dépenser 1 Lueur »),
   Brume lointaine (vitre grise). Clic sur une frontière → `brume().tryUnlockWithLueur` + message selon `UnlockResult`,
   rafraîchir la carte. Empêcher toute prise d'objet du menu.
6. **`/lueur`** : vise le chunk de Brume adjacent dans la direction du regard (rayon de recherche de quelques chunks
   devant soi) ; affiche biome + coordonnées + texte cliquable « [Libérer pour 1 Lueur] » (`ClickEvent.callback`)
   ou `/lueur confirmer`.
7. **Nether** (chapitre ≥ 4, `ChapterChangeEvent`) : avant → `PortalCreateEvent` (cause FIRE) annulé + message
   (« Le Cœur n'est pas encore assez fort pour ouvrir les Terres Brûlées »). À l'ouverture : bordure du monde du Nether
   centrée en (0,0), taille = max(config, 2×max(|x|,|z|) de la forteresse la plus proche de (0,0) + marge) plafonnée,
   via `locateNearestStructure(..., Structure.FORTRESS, ...)` ; agrandie à chaque `RequestCompleteEvent` du chapitre 4+.
   Taille mémorisée dans les données du module. Retour du Nether vers une zone de Brume → règle du point 1.
   Le verrou et la bordure changent tout de suite ; l'annonce d'ouverture (`nether-ouvert`) attend la fin du récit
   du chapitre (`Narration.chapterNarrationEnd` + 1 s, Rite compris), avant les réactions des Gardiens. Elle est
   abandonnée si la partie change entre-temps (remise à zéro, victoire, Brume dissipée, autre chapitre).
8. **Victoire / Brume désactivée** : plus aucune restriction ni particule ; bordure du Nether retirée (taille max).
   Remise à zéro en attente (`isResetPending()`) : la Brume est suspendue, ce n'est pas une Brume dissipée. Nether
   scellé, bordure gardée, carte fermée jusqu'au redémarrage.
9. Admin `/leqg brume <info|on|off|liberer [rayon]|verrouiller|frontiere|nether [info|recalculer|agrandir <blocs>]>`
   (liberer = le chunk où l'on est et ceux du rayon donné, cause ADMIN ; en console : `liberer <cx> <cz> [rayon]`).

## 7. Module MONDE (`fr.leqg.monde`) — PNJ, quêtes, marchand, Coffres de Brume, Nuits de Brume

Fichiers : `monde/**`, `src/main/resources/{pnj.yml,quetes.yml,marchand.yml,coffres.yml,evenements.yml}`,
tests `src/test/java/fr/leqg/monde/**`.

1. **PNJ Gardiens** : `Mannequin` (repli `Villager` sans IA si besoin) aux `sanctuary.npcAnchor(id)` : immobiles,
   invulnérables, silencieux, persistants, nom + description visibles, équipement thématique (Elya : livre/lanterne,
   Sila : arc + cape de cuir, Bram : pioche/tablier, Orvin : sac/chapeau). Rôle PDC `pnj:<id>` ; recréés si absents,
   doublons supprimés. Bram n'apparaît qu'au chapitre ≥ 2 ; Orvin seulement pendant ses visites.
   Clic droit → dialogue dans le chat (lignes avec petit délai, options cliquables via `ClickEvent.callback` :
   « Parler », « Quête », « Histoire »). Elya raconte le chapitre courant et donne des indices (textes `pnj.yml`,
   par chapitre). Réactions aux grands moments (`ChapterChangeEvent`, `VictoryEvent`). Le clic droit sur un Gardien
   n'utilise pas l'objet en main (même tick ou le suivant : `NpcManager.sameClick`). Après la victoire, la clé
   « victoire » d'une rubrique de `pnj.yml` remplace toutes ses autres répliques.
2. **Quêtes** (`quetes.yml`) : chaque PNJ (Sila, Bram, Elya éventuellement) propose UNE quête active à la fois tirée de
   son pool (filtré par chapitre min). Types : `livrer` (objets ItemSpec, rendus au PNJ), `chasser` (tuer N mobs de
   types donnés), `miner` (casser N blocs de types donnés — ignorer les blocs posés par des joueurs si simple :
   métadonnée/PDC de chunk ou liste récente), `explorer` (un joueur entre dans un biome de la liste), `coffres`
   (ouvrir N Coffres de Brume), `pecher` (N prises). Progression **commune à l'équipe**. Récompenses : Lueurs,
   objets, XP, contribution. Annonce à tous, nouvelle quête ensuite. Commande `/quetes` (liste + progression).
   Un bloc posé par un joueur reste suivi quand un piston le déplace. `apres-victoire: false` : quête plus proposée
   après la victoire (et remplacée si elle est en cours).
3. **Orvin le marchand ambulant** (`marchand.yml`) : à partir du chapitre 2, à l'aube (temps du monde), avec une
   probabilité (défaut 50 %), apparaît au Sanctuaire jusqu'au crépuscule ; annonce à tous. Échanges via
   `Bukkit.createMerchant` (`MerchantRecipe`), offre tirée au hasard dans une liste par chapitre (pousses de toutes
   essences, canne à sucre, cactus, bambou, cacao, baies, sable, argile, citrouille/pastèque, selle, étiquette,
   fioles d'XP, perles de l'Ender (cher, ch≥4), etc. — ce qui manque si on n'a pas le bon biome). Paiement en
   émeraudes ET en objets courants (fer, charbon, blé...). Admin : `/leqg marchand venir|partir`.
4. **Coffres de Brume** (`coffres.yml`) : à chaque `ChunkUnlockEvent` de cause LUEUR, probabilité (défaut 25 %)
   de faire apparaître un coffre (bloc CHEST, nom « Coffre de Brume », PDC) à la surface du chunk libéré, rempli
   selon une table de butin par chapitre ; particules d'appel (END_ROD) visibles jusqu'à ouverture ; à la première
   ouverture : annonce, progression de quête `coffres`, et chance de contenir une **Page perdue d'Aldric**
   (livre écrit spécial, `Keys.markCustom`, pages 1→10 dans l'ordre de découverte, textes dans `pnj.yml` ou
   `coffres.yml`). Les 10 pages trouvées → récompense spéciale + annonce.
5. **Nuit de Brume** (`evenements.yml`) : un tirage par soir, à la tombée de la nuit — ou au premier coucher s'il
   vient avant (lit dès le crépuscule, ou de jour sous l'orage) —, à partir du chapitre 2, probabilité (défaut 15 %),
   pas deux nuits de suite, jamais après la victoire : titre à tous, monstres plus résistants (+50 % de vie, retirés
   à l'aube, y compris au rechargement d'un chunk), butin et XP doublés pour les monstres tués pendant la nuit, et à
   l'aube de son jour, si l'équipe a tué au moins N monstres : récompense (Lueurs). Le cycle du jour suit le temps
   absolu du monde : une nuit sautée au lit dès le crépuscule donne quand même l'aube (visite d'Orvin).
   `isNuitDeBrume()` public. Admin : `/leqg evenement nuit|stop|info` (`nuit` refusé après la victoire).
6. Admin : `/leqg pnj respawn|liste`, `/leqg quete <pnj> info|passer|terminer|definir <id>`, `/leqg quete liste [pnj]`,
   `/leqg coffre ici` (fait apparaître un coffre aux pieds de l'admin), `/leqg marchand venir|partir|info`,
   `/leqg evenement nuit|stop|info`.

## 8. Module CHAT (`fr.leqg.social`, hors `voice`) — chat de proximité, écoute, filtre, mute

Fichiers : `social/*.java` (et sous-packages hors `voice`), `src/main/resources/chat.yml`, tests `src/test/java/fr/leqg/social/**` (hors voice).

1. **Chat de proximité** (`AsyncChatEvent`, Paper) : par défaut, un message n'est vu que par les joueurs du même monde
   à ≤ `rayon` blocs (défaut 48) + la console. Positions via un instantané mis à jour sur le thread principal
   (toutes les 5 ticks). Si personne n'entend : « Personne ne t'entend… (commence par ! pour parler à tout le monde) ».
   **Global** : message commençant par `!` (configurable) ou `/g <message>` (alias `/global`, `/crier`).
   Format via `event.renderer(...)` : `[Proche]` / `[Global]` + nom + message (couleurs sobres).
2. **Écoute admin** : les joueurs en mode écoute (`plugin.spy()`) reçoivent AUSSI les messages hors de portée, avec un
   préfixe distinct (« 👂 [Écoute] (123 m) Pseudo » ). En mode cible, seulement ceux de la cible.
   Messages privés vanilla (`/msg`, `/tell`, `/w`, `/teammsg`, `/tm`) : copiés aux admins en écoute
   (`PlayerCommandPreprocessEvent`, lecture seule) ; `/me`, que tout le monde lit déjà, est filtré et bloqué si le
   joueur est muet, mais pas copié (`chat.yml` > `commandes-privees`).
3. **`/ecoute`** (permission `leqg.ecoute`) : `/ecoute` bascule tout le serveur ↔ désactivé ; `/ecoute <joueur>` = cible ;
   `/ecoute off`. Message clair de l'état. Indicateur en action bar pour les admins en écoute, vérifié toutes les
   5 ticks (un orateur qui commence ou s'arrête s'affiche aussitôt) et rafraîchi toutes les `periode-ticks` (40) :
   « 🎧 Écoute : tout le serveur » + « 🎙 Pseudo1, Pseudo2 » (joueurs qui parlent au micro :
   `plugin.voice().currentSpeakers()`). Le mode écoute couvre aussi le vocal (lu par le module voice via `SpyService`).
   La confirmation ne promet le vocal qu'à un admin qui l'entend (`ChatModule.spyVoice` : sans le mod, mod non
   connecté, vocal indisponible ou `ecoute.active: false` dans `voix.yml` → note « seul le chat écrit… »).
4. **Filtre d'insultes** (`chat.yml`, liste éditable de mots/expressions FR courants, sans faux positifs évidents) :
   normalisation (minuscules, accents retirés, leetspeak 0→o 1→i 3→e 4→a 5→s 7→t @→a $→s, lettres répétées réduites,
   séparateurs . _ - retirés à l'intérieur des mots), comparaison par mot entier/expression. Action configurable :
   `censurer` (remplacer par ***) ou `bloquer`. Alerte aux joueurs `leqg.moderation` + log console avec le message
   original. Tests unitaires sur la normalisation et les faux positifs.
   Chat signé (production) : quand le texte livré n'est pas mot pour mot celui que le joueur a tapé (censure, préfixe
   `!` retiré ; `ChatInput.canStaySigned`), l'événement est annulé et la ligne part en messages du serveur (lecteurs,
   admins en écoute, console) ; sinon Paper enverrait le message signé d'origine, que le client montre (marque
   « Message modifié par le serveur », option « Tchat sécurisé »).
5. **`/mute <joueur> [durée] [raison]`** (alias `/muet`), **`/unmute <joueur>`** (alias `/demute`) (permission
   `leqg.moderation`) via `plugin.mutes()` : bloque chat ET vocal. Message au joueur concerné. Durée : `10` (minutes),
   `30m`, `2h`, `1j`, `1h30`, un an au plus (`Durations`) ; sans durée, `0` ou `perm` = permanent.
6. **Transparence** (obligatoire) : à chaque connexion, message (config) : « 🎙 Vocal de proximité actif (mod Simple
   Voice Chat). Pour la modération, le staff peut écouter le vocal et lire le chat. Le vocal n'est jamais enregistré ;
   le chat écrit reste dans le journal du serveur. » + lien guide. (Le chat et les commandes, `/msg` compris, sont
   écrits dans `logs/latest.log` comme sur tout serveur : ne jamais promettre que « rien » n'est gardé.)
7. Messages de connexion/déconnexion sobres et dans le thème (optionnel, config).

## 9. Module VOICE (`fr.leqg.social.voice`) — Simple Voice Chat : radio, écoute admin, mute vocal

Fichiers : `social/voice/**`, `src/main/resources/voix.yml`, tests `src/test/java/fr/leqg/social/voice/**`.

1. `VoiceModule` ne référence aucune classe `de.maxhenkel.*` dans ses champs/signatures. Si le plugin `voicechat` est
   chargé : `getServer().getServicesManager().load(BukkitVoicechatService.class)` → `registerPlugin(new LeqgVoicechatPlugin(...))`
   (classe séparée, id "leqg"). Sinon : log « Simple Voice Chat absent : radio et écoute vocale désactivées » ;
   la radio (objet) existe quand même mais ne transmet rien.
2. **Instantané** (thread principal, toutes les ~4 ticks) : pour chaque joueur en ligne : monde, position, état radio
   (tient une radio allumée en main ? fréquence ; a une radio allumée n'importe où dans l'inventaire → fréquences
   écoutées). Stocké dans une structure immuable publiée via un champ `volatile` / ConcurrentHashMap.
3. **`MicrophonePacketEvent`** (thread réseau SVC) :
   a. émetteur muet (`plugin.mutes().isMuted`) → `event.cancel()` et rien d'autre ;
   b. **écoute admin** : pour chaque admin `spy().shouldHear(admin, émetteur)`, connecté au vocal, qui n'entend pas déjà
      l'émetteur normalement (même monde et distance ≤ distance vocale SVC, ou même groupe) : lui envoyer le son en
      **statique** (non positionnel) ;
   c. **radio** : si l'émetteur TIENT une radio allumée sur la fréquence F : envoyer à chaque autre joueur ayant une radio
      allumée sur F dans son inventaire (même monde si `inter-dimension: false`), hors portée vocale normale si
      `ignorer-si-proche`. Le son passe par un **effet radio** : décodage Opus (`api.createDecoder()`), filtre passe-bande
      (~300–3400 Hz, biquads), légère saturation + souffle discret, ré-encodage (`api.createEncoder()`), un codec par
      émetteur (thread-safe), nettoyé à la déconnexion/inactivité. Envoi statique avec un canal stable par émetteur.
      Bips d'ouverture/fermeture de transmission (sons vanilla via tâche du thread principal) pour les récepteurs.
   d. tenir à jour `currentSpeakers()` (horodatage du dernier paquet par joueur, < 500 ms).
4. **Objet radio « Talkie-walkie »** : matériau de base sans action au clic droit (ex. `ECHO_SHARD` ou autre, à justifier),
   nom + lore (fréquence, ON/OFF), lueur, PDC (radio, allumée, fréquence), `Keys.markCustom`. Recette façonnée
   (ex. paratonnerre en antenne + fer + redstone + cuivre). Clic droit = allumer/éteindre ; accroupi + clic droit =
   menu de fréquence (1–99 : −10 −1 +1 +10, préréglages) ; `/radio [on|off|freq <n>|menu|info]` (alias `/talkie`) ;
   admin `/radio donner [joueur] [fréquence]`.
   Empêcher l'utilisation comme ingrédient vanilla.
5. **Détection du mod** : ~15 s après la connexion, si le joueur n'a pas le mod vocal (`VoicechatConnection.isInstalled()`
   faux ou pas de connexion) → message aimable + lien du guide (config `lien-guide`). `hasVoiceMod(Player)` public.
6. `isAvailable()`, `currentSpeakers()` publics (déjà en stub), ainsi que `isVoiceConnected(Player)` (même délai de
   détection que `hasVoiceMod`) et `isSpyVoiceEnabled()` (`ecoute.active`), lus par `ChatModule.spyVoice` pour
   `/ecoute`. Admin `/leqg voix info` (état SVC, joueurs connectés au vocal, radios actives, codecs).

## 10. Déploiement (ops) — voir `docs/DEPLOIEMENT-JELASTIC.md`

Image Docker `itzg/minecraft-server:2026.11.1-java25`, `TYPE=PAPER`, `VERSION=26.3`, plugins tiers via Modrinth,
plugin LEQG + configs via un « server pack » zip versionné dans le dépôt (`dist/`). Ports : 25565/TCP (jeu),
24454/UDP (vocal). Hébergement : Infomaniak Jelastic (conteneur Docker personnalisé + IP publique).
