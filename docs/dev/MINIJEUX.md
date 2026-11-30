# Phase 2 — les mini-jeux (conception du 28/11/2026, fondation et Spleef le 29/11/2026, BedWars et Build Battle : 2.3.0)

Résumé en français des deux recherches faites avant d'écrire le moindre code. Les rapports complets (en anglais, avec
les noms exacts des API Paper vérifiées par `javap`, les sources et les détails) sont dans
[`minijeux/recherche-plugins.md`](minijeux/recherche-plugins.md) (plugins existants pour Paper 26.3) et
[`minijeux/architecture.md`](minijeux/architecture.md) (architecture, coffre de survie, jeux, plan de test : c'est la
spécification suivie).

## Où on en est
- **Fondation construite** (branche `leqg18/fondation`, version **2.2.0**) : le noyau `fr.leqg.core.espace` (coffre
  de survie, décision, passages, gardes, `/minijeux`, `/survie`, `/qg`, `/leqg coffre`), le module `minijeux` (salon
  `leqg:minijeux`, arènes jetables, files d'attente, cadre des parties, spectateurs, tableau, `/leqg minijeux`,
  `minijeux.yml`), le contrat « Espaces » suivi par la survie, le chat, le vocal et le menu admin. Détail du code :
  `SPEC.md` § 7 ; banc : `TESTING.md`, « Mini-jeux » (B1 à B12).
- **Spleef construit** (branche `leqg18/spleef`, toujours la **2.2.0**) : premier vrai jeu, 2 à 6 joueurs (seul =
  entraînement, lancé par l'admin ou avec `joueurs-min: 1`), tour de verre à 3 étages de neige au-dessus d'un filet,
  pelle en diamant Efficacité V qui ne casse que la neige (d'un coup), boules de neige qui cassent la neige de loin,
  manches (3 par défaut, arrêt dès que le premier ne peut plus être rattrapé, égalités partagées), étages remis à neuf
  entre deux manches, arène jetable supprimée à la fin. Le cadre a gagné les **manches** (`entracte`,
  `nouvelleManche`), le **rang partagé** des joueurs tombés ensemble, le **minimum d'une partie lancée par l'admin**,
  les **projectiles** transmis aux jeux, le **bilan** de fin et la ligne du temps propres au jeu. Banc : `TESTING.md`,
  « Le Spleef » (S1 à S10) ; vrai client vérifié.
- **Réparé ensuite** (branche `leqg18/minijeux-r`, contre-vérification du Spleef) : avec **deux parties en même
  temps**, un joueur qui quittait la partie 1 puis rentrait en survie (ou se déconnectait) pendant le compte à rebours
  de la partie 2 restait compté dans la partie 2 : au départ, elle **vidait son inventaire de survie** pour lui donner
  la pelle, puis le rendait spectateur (et le faisait mourir dans le vide) quand il descendait sous y 60 en survie.
  Désormais un joueur quitte **toutes** les parties où il est encore, et une partie ne touche **jamais** un joueur qui
  n'est pas vraiment dans son arène (`Presence`, `Partie.dansLArene` : `SPEC.md` § 7). Aussi : les éliminés et les
  spectateurs volent (ils tombaient à travers l'arène et se faisaient remonter toutes les 3 s), et la console dit
  « des mini-jeux vers la survie » (et non « de les mini-jeux »). Banc S7 (deux parties, `/survie`), S8 (deux parties,
  déconnexion), S9 (vol des spectateurs, téléportation refusée).
- **Réparé encore** (branche `leqg18/minijeux-r2`, deuxième contre-vérification) : (1) un joueur qui se
  déconnectait aux mini-jeux puis revenait gagnait en survie des recettes (et donc, avec les futurs jeux, des
  progrès) grâce aux objets des mini-jeux : à la connexion, Minecraft passe en revue l'inventaire chargé (celui du
  salon : boussole → recette de la carte ; celui du Spleef : boules de neige → recettes de la neige) avant que LEQG
  rende le coffre. Désormais progrès, statistiques et recettes restent figés tant que le joueur porte l'état des
  mini-jeux (marqueur de session ou quarantaine), même debout en survie. (2) Un trident lancé (encore en l'air au
  moment du départ) n'était pas dans le coffre ; avec Loyauté, il filait à travers la survie vers les coordonnées
  du salon et se perdait. Désormais le départ (et `leqg minijeux envoyer`) est refusé tant qu'un trident du joueur
  vole ou revient (« Attends que ton trident soit revenu. »). Banc : B2 (tridents), B6 (joueur sans boussole), S10.
- **BedWars construit** (pour la **2.3.0** avec le Build Battle) : écrit de zéro, carte
  « QG » dessinée par le code (`SPEC.md` § 7 ; banc : `TESTING.md`, « Le BedWars »). 2 à 6 joueurs, chacun pour soi
  ou par deux (`joueurs-par-equipe`), une base par équipe en cercle autour du grand QG du centre (la carte s'adapte au
  nombre d'équipes). Lit dans une alcôve, forge (fer, or), boutique et améliorations sur chaque base, diamants sur les
  îles d'à côté, émeraudes au centre ; réapparition en 5 s tant que le lit tient, élimination finale ensuite ;
  seuls les blocs posés par les joueurs se cassent ; TNT, boules de feu, œufs-ponts ; lits détruits à 20 min, fin à
  30 min. Le cadre a gagné de quoi faire réapparaître (`Jeu.mort`), préparer l'arène (`Jeu.preparer`), filtrer les
  explosions, des menus de jeu, une victoire d'équipe et des cartes détaillées (`Toile`, `Repere`). Une découverte du
  banc : une explosion pose sur le joueur un champ de Minecraft (`last_explosion_impact_pos`) que Paper ne laisse pas
  lire ni effacer ; il reste au retour en survie (comme les champs « impulse » déjà connus), et Minecraft l'efface à
  la chute suivante : `minijeux-nbt.py` le compte parmi les champs qui bougent seuls.
- **Build Battle construit** (pour la **2.3.0** avec le BedWars) : écrit par nous, de zéro. Thème voté parmi trois (liste en français dans
  `minijeux.yml`), 5 minutes en **créatif** sur sa parcelle (garde complète : rien ne sort de la parcelle, objets et
  créatures interdits, 20 entités au plus), menu « Ma parcelle » (sol, biome, heure), vote anonyme de « Bof » à
  « Légendaire » (sans vote : « Bien » ; jamais sa propre parcelle), résultats au podium au coucher du soleil, seul =
  entraînement. **La carte « le QG dans les nuages »**, demandée par le propriétaire (« une belle map dans le thème du
  QG ») : îles flottantes autour de l'île du QG (maison au toit lilas avec pignon et balcon, mât de la radio et sa
  parabole, le talkie-walkie des joueurs en géant, enseigne LEQG lumineuse sur un ciel de nuit comme l'icône, portée
  par deux pylônes et une passerelle à projecteurs), jardins suspendus, mer de nuages en boules. Elle est dessinée par
  le code avec de **vrais états de blocs** (`monde/maquette/` : `Maquette`, `GenerateurMaquette`, `Ile`, `Nuage`,
  `Police`, pièces réutilisables pour les cartes des jeux suivants), **hors du thread principal** (`TypeDeJeu.dessin`).
  Retouchée après une revue de direction artistique (29/11/2026 : Q lisible, rien devant les lettres, ciel calme,
  îles organiques, nuages en boules, talkie fidèle au pack de ressources, parabole, pignon et balcon, podium, plus de
  pas japonais, 6 fleurs de spores au plus). Banc : `TESTING.md`, « Le Build Battle » (BB1 à BB5) ; vrai client
  vérifié (captures de jour, au crépuscule et de nuit).
- **2.2.0 publiée** (fondation + Spleef), puis **2.2.1** (vrais sons de talkie-walkie). **2.3.0** : BedWars et
  Build Battle fusionnés (branche `leqg23/integration`), contre-vérifiés avant publication.
- Écarts avec `architecture.md` (choix faits en construisant) : le départ se téléporte au salon de façon
  **synchrone** (le salon est toujours chargé : tout le départ tient en un tick) ; le retour charge le chunk d'arrivée
  en arrière-plan puis fait tout le reste en un tick ; une recherche du point de retour sûr **à côté** (4 blocs autour,
  même hauteur) avant de monter ; les copies NBT du banc lisent le fichier `.dat` complet du joueur (« data get
  entity » abrège les longues réponses) ; une `/leqg coffre … rendre` met d'abord l'état actuel du joueur dans ses
  archives ; un joueur **hors ligne** ne reçoit pas de coffre choisi par l'admin (il doit être connecté).

## La demande du propriétaire
Une commande (du genre `/qg minijeux`) emmène un joueur de la survie vers **un autre monde du même serveur** avec
plein de petits mini-jeux connus (il a cité Build Battle et BedWars, « comme sur Hypixel, mais entre potes »), puis
le ramène. **Exigence absolue : ne jamais toucher à la survie en cours** (inventaire, coffre de l'Ender, XP, position…
restaurés à l'identique, même après une déconnexion ou un plantage). Livraison par simples mises à jour de `LEQG.jar`,
chaque jeu testé à fond avant d'être livré.

## Ce que disent les recherches

### Les plugins existants (rapport `recherche-plugins.md`)
- Seuls deux jeux ont un plugin mûr, gratuit, open source et annoncé compatible 26.3 :
  **Build Battle** (Plugily Projects BuildBattle 5.1.8) et **BedWars** (ScreamingBedWars 0.2.44). La même famille
  Plugily a aussi Murder Mystery 2.1.10 (traduit en français), Village Defense 5.0.5 et The Bridge 2.1.11.
- Pour les petits classiques (TNT Run, Spleef, Block Party, Parkour, Cache-cache, Sky Wars), les plugins 26.3 sont
  jeunes, d'un seul développeur, en anglais seulement, ou absents. BedWars1058, BedWars2023 et SkyWarsReloaded ne
  tournent pas en 26.3.
- **Point décisif** (lu dans leur code) : **aucun plugin n'isole la survie au niveau exigé** (sauvegarde partielle
  écrite après la téléportation, pas de coffre de l'Ender, état gardé en mémoire seulement, retour à un point de fin
  d'arène, effets de potion rendus un niveau trop bas…). Multiverse-Inventories est complet mais agit à chaque
  changement de monde, écrit en asynchrone et de façon non atomique.
- Les cartes BedWars trouvées en ligne interdisent la republication : rien de tout ça dans le dépôt public.

### L'architecture recommandée (rapport `architecture.md`)
1. **Le « coffre » de survie appartient au noyau de LEQG** (paquet `fr.leqg.core.espace`, toujours actif, même en mode
   sécurité ou si le module mini-jeux ne démarre pas) :
   - un fichier JSON par joueur (UUID), écrit de façon durable (fichier temporaire, écriture forcée sur le disque,
     déplacement atomique, seconde copie, relecture de contrôle) ; un marqueur de session dans les données du joueur
     (PDC) pour que l'état du joueur et le coffre ne puissent jamais se contredire ;
   - tout ce qui est sauvegardé : inventaire, armure, main secondaire, coffre de l'Ender (puis vidé), XP, vie et vie
     max, faim, saturation, épuisement, effets, absorption, air, gel, feu, chute, position, mode de jeu, vol, vitesse,
     point de réapparition, dernier lieu de mort, statistiques (et `TIME_SINCE_REST`, sinon les Phantoms arrivent plus
     tôt) ;
   - ordre strict au départ : photo → écriture → marqueur → vidage → téléportation ; au retour : téléportation →
     restauration → retrait du marqueur → sauvegarde du joueur → archivage du coffre (gardé 30 jours) ;
   - **une seule fonction pure `decide()`**, testée unitairement, règle chaque situation (arrivée, démarrage du serveur,
     contrôle chaque seconde) ; un coffre orphelin n'est jamais détruit ; commande admin `/leqg coffre … voir|rendre`.
2. **Les mondes** : un salon vide persistant `leqg:minijeux` et des arènes jetables `leqg:partie_*` **générées par le
   code** (pas de cartes à télécharger, rien à envoyer sur Minestrator, remise à zéro gratuite). Seuls des réglages par
   monde ; vérifier `time.affects-all-worlds` de `paper-global.yml` au démarrage.
3. **Aucune fuite** : pas de vraie mort en mini-jeu (dégâts mortels interceptés → élimination) ; en secours :
   `keepInventory`, pas de messages de mort, et annulation de `GraveCreateEvent` de GravesX ; annulation de
   `PlayerAdvancementCriterionGrantEvent` et `PlayerSetSpawnEvent` dans les mini-jeux (progrès, statistiques et
   recettes figés aussi tant que le joueur porte l'état des mini-jeux : marqueur de session ou quarantaine, même en
   survie à sa reconnexion, quand Minecraft relit l'inventaire du salon avant que le coffre soit rendu) ; coffre de
   l'Ender bloqué ; perles de l'Ender en vol retirées ; téléportations d'un espace à l'autre refusées ; inventaire
   ouvert et objet du curseur gérés ; refus de partir si le joueur tombe, vole en élytres, est sur une monture, dort,
   brûle, vient de prendre des dégâts, a une perle ou un trident lancé encore en l'air (un trident Loyauté revient
   vers son lanceur même dans un autre monde : il se perdrait dans la survie)…
4. **Les autres modules** : le tableau et la liste des joueurs du module `survie` ne s'affichent que pour les joueurs
   en survie (contrat « Espaces » + `EspaceChangeEvent`) ; le talkie-walkie et le chat de proximité ne traversent pas
   les espaces (`!` reste global) ; squaremap ne rend que les mondes de survie (réglage par monde, désactivé par défaut
   pour les autres) ; Simple Voice Chat : groupes pour les équipes et les éliminés.

## Le plan (numéros de version décalés : la 2.1.0 a servi au talkie-walkie en 3D)
Livraisons successives, chacune une simple mise à jour de `LEQG.jar`, la survie n'étant jamais touchée :
1. **2.2.0** : la fondation (coffre, passages, gardes, salon, cadre de jeu) **+ Spleef**, livrée seulement quand tous
   les scénarios de banc B1 à B12 passent (aller-retour complet comparé champ par champ, tentatives de fuite, morts,
   déconnexion, `kill -9` et arrêt brutal injecté à chaque étape du passage, coffre abîmé, 6 joueurs en même
   temps…) et ceux du Spleef S1 à S10 (dont deux parties en même temps). **Fait : fondation et Spleef construits,
   réparés deux fois et vérifiés (B1 à B12 : 137/137, S1 à S10 : 227/227, vrai client) ; publiée.**
2. **2.3.0** (priorité du propriétaire, 29/11/2026) : **BedWars et Build Battle**, écrits par nous, sur des cartes au
   thème du QG. BedWars et Build Battle construits, fusionnés et contre-vérifiés ;
3. **2.4.0** : TNT Run, Block Party (danse des couleurs), Parkour (début mis de côté : `leqg19/jeux`) ;
4. **2.5.0** : Sky Wars et Cache-cache ; plus tard Murder Mystery, Capture du drapeau.

**La question de Build Battle et BedWars, tranchée le 29/11/2026 : on les écrit nous-mêmes**, de zéro (contrôle
total, français natif, cartes dessinées par le code). L'autre voie était d'installer Plugily BuildBattle et
ScreamingBedWars en plus du coffre LEQG (plus rapide, mais règles d'intégration strictes : leur gestion d'inventaire
coupée, leurs commandes bloquées hors du salon, leur chat séparé coupé, joueurs cachés de la liste Tab pendant leurs
parties, traductions en « vous » et partielles, téléchargement seulement sur SpigotMC). Le rapport `recherche-plugins.md` détaille les deux voies.

## Ajouter un jeu (sur la fondation)
1. Un paquet `fr.leqg.minijeux.jeux.<id>` : une classe qui implémente `TypeDeJeu` (id en minuscules, nom et
   description en français, joueurs min/max, `Regles`, `PlanArene` avec un `Dessin` pur testé, `Jeu` avec ses
   crochets) ; l'enregistrer dans `MiniJeuxModule.registrerJeux()`. Le Spleef (`jeux/spleef/`) est l'exemple complet :
   manches (`Partie.entracte`, `Partie.nouvelleManche`), objets donnés par le jeu (marqués, retirés à chaque fin de
   manche), arène remise à neuf depuis son `Dessin` (`Generateur.dessin()`), projectiles (`evenement` reçoit les
   `ProjectileHitEvent` des joueurs en jeu ; retirer soi-même le projectile si on casse le bloc touché), bilan de
   fin (`Jeu.bilan`), partie seule (`Resultat.sansGagnant`). **Règle d'or** : avant de toucher un joueur (inventaire,
   mode de jeu, effets, téléportation, objet donné), le jeu vérifie `partie.dansLArene(p)` ; pour parler à tous,
   `partie.joueursDansLArene()` (déjà filtré). Un participant d'une autre partie, rentré en survie ou en plein
   passage n'est jamais touché.
   **Une carte plus riche** (bâtiments, escaliers tournés, lanternes suspendues, barrières reliées) : dessiner dans
   une `Maquette` (`monde/maquette/`, comme `CarteQG` du Build Battle) avec `Pinceau`, `Etats`, `Ile`, `Decor`,
   `Police`, puis `maquette.relier()`, et donner `new GenerateurMaquette(maquette, carte)` au `PlanArene` (le jeu
   retrouve sa carte par `plan().generateur()`). Les crochets `Jeu.preparer()` (finitions une fois l'arène chargée :
   motifs de bannières, étiquettes), `Jeu.nettoyer()`, `Jeu.ligneVivants()` et `Jeu.accepteCreature()` sont là si le
   jeu en a besoin. Regarder la carte dans le vrai client (spectateur, `mjtest heure`) avant de la livrer.
2. Ses réglages dans `minijeux.yml` (`jeux.<id>.…`) lus par `MiniJeuxSettings` (avec un test du fichier livré), et
   enregistrer l'empreinte de l'ancien `minijeux.yml` publié dans `PublishedConfigs` (copie dans
   `src/test/resources/publies/<version>/`).
3. Tests JUnit de la carte (sol plein, points d'apparition dessus) et de la logique (gagnant, égalité), puis une partie
   scriptée avec des bots sur le banc (`tools/dev/bot/spleef-banc.js` : bots qui creusent par ViaVersion, copies NBT
   avant et après, arrêt et plantage en pleine partie, **deux parties en même temps** avec un joueur qui passe de
   l'une à l'autre puis rentre en survie : S7, S8), puis un vrai client.

## Règles pour la suite
- Ne copier **aucun code GPL** (Plugily, Despical, BattleArena…) dans LEQG : nos jeux sont écrits de zéro ; les plugins
  tiers restent des jars séparés.
- Le serveur reste en **26.3** tant que tous les plugins installés ne supportent pas la version suivante (26.4 arrive).
- Les bots mineflayer ne voient ni les objets 26.x, ni les menus, ni le tableau latéral : vérifier l'exactitude par des
  copies NBT via RCON (`data get entity`) et avec le vrai client.
