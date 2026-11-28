# 🌫 Le concept et l'équilibrage — LEQG « La Brume »

Ce document explique **comment le jeu est pensé** : la boucle de jeu, les chapitres et leurs chiffres, l'histoire,
et pourquoi c'est réglé comme ça. Pour jouer, le [guide du joueur](GUIDE-JOUEUR.md) suffit. Pour gérer le serveur,
c'est le [guide de l'admin](ADMIN.md).

## 1. L'idée en une phrase

Une survie **en coopération** pour 5-6 amis (solo possible) : le monde est caché sous une **Brume**, et on le
reconquiert **chunk par chunk** en nourrissant ensemble un cristal, le **Cœur**, jusqu'à aller tuer le **Dragon de
l'End**. La partie dure **4 à 5 semaines** à raison de quelques soirées par semaine.

Les principes de départ :
- **Coopératif** : la progression est commune. Tout le monde dépose au même Cœur, les Lueurs et les quêtes sont
  partagées, et on décide ensemble où agrandir le territoire.
- **Pas de corvée** : des demandes variées et en quantités modestes, mises en commun et ajustées au nombre de
  joueurs. Un objet introuvable dans votre coin se **relance**.
- **Vanilla** : aucun mod de contenu. Seul le mod Simple Voice Chat est demandé, pour le vocal. Tout le reste est
  un plugin côté serveur.
- **Une vraie fin** : le Dragon. Après la victoire, le monde entier est libre et la survie peut continuer : les
  Gardiens gardent des quêtes (XP, objets, classement ; plus de Lueurs, elles ne servent plus).

## 2. La boucle de jeu

```
   récolter / miner / explorer
            │
            ▼
   ┌─► déposer au Cœur ──► offrande remplie ──► Lueurs ✦ ──► libérer des chunks ─┐
   │                                                                             │
   └───────────── nouveaux biomes, nouvelles ressources, quêtes, coffres ◄───────┘
                                   │
                 après N offrandes : le Rite ──► chapitre suivant
```

- **Le Cœur** demande une **offrande** : 2 ou 3 objets tirés au hasard dans la liste du chapitre (bûches, fer,
  nourriture, lanternes, diamants…). Chacun dépose ce qu'il a ; la progression est commune. Les deux premières
  offrandes du chapitre I ne demandent rien qui dépende du biome de départ (verre, canne à sucre, fleurs…).
- Une offrande remplie donne des **Lueurs** à l'équipe. **1 Lueur = 1 chunk libéré**, au choix, sur la carte de la
  Brume (`/brume`) ou en visant la Brume (`/lueur`). Le biome d'une case est indiqué avant de la libérer.
- **Relancer** : 2 fois par offrande, on peut remplacer les objets que personne n'a commencés. Si votre coin n'a ni
  sable ni canne à sucre, ce n'est pas bloquant.
- Après un nombre fixe d'offrandes vient le **Rite**, une offrande fixe et un peu plus grosse qui ouvre le
  chapitre suivant. Un Rite ne se relance pas, mais il ne demande que des objets qu'on peut toujours obtenir.
- Plus on avance, plus une offrande rapporte : le territoire grandit de plus en plus vite.

## 3. Les cinq chapitres

| Chapitre | Offrandes avant le Rite | Lueurs par offrande | Lueurs du Rite | Ce qui s'ouvre |
|---|---|---|---|---|
| I. L'Éveil | 8 | 1 | 3 | Survie de base autour du Sanctuaire |
| II. La Forge | 10 | 2 | 4 | Bram le Forgeron ; Orvin le marchand commence ses visites ; les Nuits de Brume |
| III. Les Profondeurs | 10 | 3 | 6 | Mines, or, redstone, diamants |
| IV. Les Terres Brûlées | 10 | 4 | 8 | **Le Nether** (portails allumables, bordure qui contient au moins une forteresse) |
| V. L'Œil | sans limite (bonus) | 6 | — | **Le Sceau** du Sanctuaire : 12 cadres de portail de l'End → **le Dragon** |

**Les Rites** (quantités pour 5 joueurs ; les objets marqués « fixe » ne changent jamais) :

| Rite | Demande | Récompense |
|---|---|---|
| de l'Éveil | 64 bûches, 64 pierres brutes, 16 pains, 6 laines, 32 torches | 3 Lueurs + 8 steaks et 3 lingots de fer **pour chaque joueur** |
| de la Forge | 2 blocs de fer, 3 blocs de cuivre, 64 charbons, 3 pioches en fer, 8 lanternes | 4 Lueurs + 32 torches et 6 carottes dorées chacun |
| des Profondeurs | 10 obsidiennes (fixe), 1 briquet (fixe), 5 diamants, 16 lingots d'or | 6 Lueurs + un casque en or et une potion de résistance au feu chacun |
| des Yeux | 6 bâtons de blaze, 6 perles de l'Ender, 1 œil de l'Ender (fixe), 1 larme de ghast (fixe) | 8 Lueurs + 2 pommes dorées et 32 flèches chacun |

Au chapitre V, il faut **12 yeux de l'Ender** (12 perles et 6 bâtons de blaze) pour remplir les cadres du Sceau.
Il n'y a pas de fort à chercher : le portail est au Sanctuaire. Les offrandes bonus du chapitre V rapportent
6 Lueurs chacune, pour ceux qui veulent encore explorer avant le combat.

Les récompenses d'un Rite sont données à **chaque joueur**, même absent : il les reçoit à sa prochaine connexion.
Un joueur qui arrive en cours de partie reçoit une fois, à sa première connexion, la part des Rites déjà accomplis.

### Le territoire au fil de la partie

On démarre sur **3 × 3 chunks** (48 × 48 blocs) dans un biome boisé : il y a toujours du bois pour l'établi et
les premiers outils. Avec les quêtes des Gardiens, le territoire atteint environ :

| Fin du chapitre | Chunks libérés (environ) |
|---|---|
| I | 25 à 30 |
| II | 65 à 80 |
| III | 130 à 150 |
| IV | 210 à 245 |

## 4. L'équilibrage

### Les quantités suivent le nombre de joueurs
Les quantités des offrandes sont multipliées selon le nombre de **joueurs actifs** : les comptes connectés au moins
une fois pendant les 7 derniers jours. Le calcul est automatique.

| Joueurs actifs | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|---|---|---|---|---|---|---|---|---|
| Multiplicateur | ×0,45 | ×0,6 | ×0,75 | ×0,85 | ×1,0 | ×1,1 | ×1,2 | ×1,3 |

Chaque quantité varie aussi de ±15 % pour que deux offrandes ne se ressemblent pas, avec un plafond de 192 objets
par ligne. À 6 joueurs, une ligne demande au plus 120 blocs courants (bûches, planches), ou au plus 7 objets rares.
L'admin peut tout rendre plus facile ou plus dur avec `/leqg cout <valeur>` (par exemple `0.8` = 20 % de moins).

### Rien d'impossible
- Les objets de chaque chapitre ont été vérifiés un par un. Chacun s'obtient toujours dans le territoire, ou
  dépend du biome mais peut alors être relancé, acheté à Orvin ou trouvé dans un Coffre de Brume. Les objets qui
  dépendent du biome pèsent au plus un quart des tirages d'un chapitre. Ils ne sont jamais demandés dans les deux
  premières offrandes du chapitre I.
- Les Rites ne demandent que des objets toujours obtenables (ceux du Nether seulement à partir du chapitre IV).
  Des tests automatiques le vérifient à chaque modification.
- Les quêtes ne sont proposées que si elles sont faisables : une quête qui demande une mine abandonnée ou des
  chênes n'est tirée que s'il y en a dans le territoire ou juste à côté. Le Gardien donne alors la direction.
- La bordure du Nether contient toujours au moins une forteresse (pour les blazes). Elle s'agrandit de 96 blocs à
  chaque offrande remplie à partir du chapitre IV.

### Ce qui protège les objets des joueurs
« Déposer » cherche dans l'inventaire puis dans la main secondaire, jamais dans l'armure portée ; dans la main
secondaire, il ne prend que ce qui s'empile et s'use (torches, nourriture, flèches…), jamais l'équipement qu'on y
tient (bouclier, totem, outil, boussole, carte) : un clic sur sa ligne l'offre. Il ne prend jamais un objet **usé,
enchanté ou renommé**, ni un talkie-walkie. Pour une ligne « au choix » (par exemple « Nourriture »), il garde aussi
les objets précieux comme les pommes dorées, les carottes dorées ou un totem. Ils ne sont acceptés que si l'offrande
les demande nommément.

### La durée visée
Estimations à 5-6 joueurs, en temps de jeu actif sur les objectifs :

| Chapitre | Durée estimée |
|---|---|
| I. L'Éveil | 3 à 4 h |
| II. La Forge | 4 à 5 h 30 |
| III. Les Profondeurs | 5 à 6 h |
| IV. Les Terres Brûlées | 6 h 30 à 7 h 30 |
| V. L'Œil | environ 3 h |

Cela fait **22 à 26 h d'objectifs**, soit 30 à 38 h de jeu réel en comptant la construction et l'exploration
libre : **4 à 5 semaines** à 3-4 soirées par semaine. En solo (×0,45), compter environ 40 h d'objectifs.
Ce sont des estimations calculées à partir des quantités et des vitesses de récolte, pas des mesures sur une
vraie partie. Si le rythme ne convient pas, l'admin ajuste avec `/leqg cout`.

## 5. Le monde autour de la boucle

- **Les Gardiens** (PNJ) vivent au Sanctuaire : Elya l'Oracle (la narratrice), Sila l'Éclaireuse, Bram le
  Forgeron (dès le chapitre II) et Orvin le marchand ambulant (des visites à partir du chapitre II). Ils parlent,
  réagissent aux chapitres et donnent des **quêtes** communes (chasse, minage, exploration, pêche, livraisons)
  qui rapportent des Lueurs bonus.
- **Orvin** vend ce qui peut manquer dans votre coin (pousses, sable, argile, verrues du Nether…) et achète vos
  surplus contre des émeraudes.
- **Les Coffres de Brume** apparaissent parfois quand on libère un chunk. Ils cachent du butin et les **10 Pages
  perdues d'Aldric**, le journal du dernier Éveillé. Les trouver toutes rapporte une récompense.
- **Les Nuits de Brume** (dès le chapitre II) : certaines nuits, les monstres sont plus coriaces mais lâchent deux
  fois plus de butin et d'XP. Le tirage se fait à la tombée de la nuit, ou au premier coucher du soir : on ne peut
  pas y échapper en dormant tôt. Si l'équipe en bat assez, l'aube apporte une récompense. Plus aucune après la
  victoire.
- **Le Sanctuaire est un refuge** : les monstres n'y attaquent pas les joueurs, sauf si on les provoque. On peut
  réapparaître la nuit sans se faire tuer aussitôt.
- **Les tombes** gardent l'équipement et l'XP à l'endroit de la mort, sans limite de temps.

## 6. L'histoire

La terre s'appelle **Valbrume**. Elle prospérait autour du **Cœur**, un cristal de lumière vivante. Puis
**l'Ombre Ailée**, le Dragon de l'End, a jeté la **Brume** sur le monde pour éteindre le Cœur. La Brume dévore les
terres, les souvenirs et les voix.

Les derniers **Gardiens** se sont réfugiés au **Sanctuaire** et ont attendu les **Éveillés** : les joueurs, qui se
réveillent là au début de la partie. Chaque offrande ravive le Cœur, et sa lumière, les Lueurs, repousse la Brume.

Avant eux, **Aldric** a essayé et a échoué. Ses pages, dispersées dans les Coffres de Brume, racontent son voyage et
donnent des indices. Au chapitre IV, il faut descendre dans **les Terres Brûlées** (le Nether), où l'Ombre Ailée a
caché les « Flammes captives » (les blazes). Les perles de l'Ender sont les « Yeux de l'Ombre ». Unis, ils forment
les clés du **Sceau** : au chapitre V, il s'ouvre sur l'ancien portail du Sanctuaire.

Quand le Dragon tombe, la Brume se dissipe pour de bon, Valbrume renaît et les noms des Éveillés de LEQG sont
gravés au Sanctuaire. Les Gardiens et Orvin parlent alors de la Brume au passé, et les quêtes de préparatifs
laissent la place à d'autres.

## 7. La communication

- **Vocal de proximité** (Simple Voice Chat) : on entend les joueurs proches, de plus en plus faiblement jusqu'à
  environ 48 blocs.
- **Talkie-walkie** : il se fabrique en jeu. On choisit une fréquence de 1 à 99, et on parle en le tenant en main.
  Tous ceux qui ont un talkie allumé sur la même fréquence entendent, avec un effet radio, même à l'autre bout du
  monde (mais pas d'une dimension à l'autre).
- **Chat écrit de proximité** (48 blocs), et `!` ou `/g` pour écrire à tout le monde.
- **Modération** : un admin peut écouter tout le vocal et lire tout le chat (`/ecoute`) pour arrêter les insultes,
  et couper le chat et le micro d'un joueur (`/mute`). **Le vocal n'est jamais enregistré** (le chat écrit, lui,
  reste dans le journal du serveur, comme sur tout serveur Minecraft). Les joueurs en sont prévenus dans le
  règlement et à chaque connexion. C'est obligatoire : on n'écoute pas les gens à leur insu.
