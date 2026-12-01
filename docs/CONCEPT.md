# 🏕 Le concept — LEQG — Survie

Ce document explique **comment le serveur est pensé** : ce qu'on garde de Minecraft, ce que LEQG ajoute, et
pourquoi. Pour jouer, le [guide du joueur](GUIDE-JOUEUR.md) suffit. Pour gérer le serveur, c'est le
[guide de l'admin](ADMIN.md).

## 1. L'idée en une phrase

Une **survie vanilla entre potes** (5 à 6 joueurs) dans un **monde plus beau à explorer** : pas d'histoire, pas de
progression imposée, pas de fin fixée. Le Nether et l'End sont ouverts dès le début, le PvP et les phantoms sont là
comme dans Minecraft. Chacun joue à son rythme : le serveur reste allumé, et on se retrouve quand on veut.

## 2. Les principes

- **Minecraft d'abord** : les règles du jeu ne changent pas, le sommeil compris : tout le monde doit dormir pour
  passer la nuit.
- **Rien de plus à installer** : les joueurs n'ajoutent qu'un mod, Simple Voice Chat, pour le vocal. Tout le reste
  vient du serveur : le plugin LEQG, les autres plugins et les datapacks qui fabriquent le monde.
- **Jouer ensemble** : le vocal et le chat de proximité donnent envie de se retrouver, et le talkie-walkie permet de
  se parler de loin.
- **Ne rien perdre** : les tombes gardent l'équipement sans limite de temps, et tout est sauvegardé automatiquement.
- **Transparence** : le vocal n'est jamais enregistré, le chat écrit reste dans le journal du serveur, et la
  possibilité pour un admin d'écouter (pour la modération) est annoncée à tous.

## 3. Les outils du QG

| Outil | Ce qu'il fait |
|---|---|
| Le tableau à droite | Coordonnées, direction en français, biome, numéro du jour et joueurs en ligne. Chacun le masque ou le réaffiche avec `/hud`, et ce choix est gardé. |
| La liste des joueurs | En-tête et pied aux couleurs de LEQG (touche Tab). |
| L'accueil | Deux lignes de transparence sur le vocal et le chat, puis un message de bienvenue la première fois et « Bon retour au QG » ensuite. |
| Le sommeil | Comme dans Minecraft de base : tout le monde doit dormir pour passer la nuit. |
| Le chat écrit de proximité | Lu par les joueurs à moins de 48 blocs ; `!` ou `/g` pour écrire à tout le monde ; filtre d'insultes. |
| Le vocal de proximité | Simple Voice Chat : on entend les joueurs proches, de plus en plus faiblement jusqu'à environ 25 blocs (4 blocs en chuchotant). |
| Le talkie-walkie | Se fabrique dès les premières minutes : un bâton posé au-dessus d'une planche de n'importe quel bois, dans l'inventaire ou à l'établi. Fréquences de 1 à 99 (le canal 7 s'appelle « Le QG »). On parle en le tenant en main ; tous ceux qui ont un talkie-walkie allumé sur la même fréquence entendent, avec un effet radio, même à l'autre bout du monde (mais pas d'une dimension à l'autre). |
| Les tombes | Plugin GravesX : l'équipement et l'expérience restent à l'endroit de la mort, sans limite de temps, et une boussole y mène. |
| La modération | Mode écoute (`/ecoute`), filtre d'insultes, mute du chat et du micro (`/mute`). |
| L'administration | `/leqg info`, `/leqg diag` (bilan de santé), sauvegarde automatique, mode sécurité si les données du plugin sont abîmées, mise à jour automatique des fichiers de réglages que l'admin n'a pas modifiés, message d'au revoir en français à l'arrêt du serveur. |

## 4. Un monde à explorer

Le monde est créé une seule fois, avec trois **datapacks** (des fichiers qui changent la façon dont le jeu fabrique
le monde). Ils sont posés **avant** la création du monde, car ils n'agissent que sur les endroits encore jamais
visités :
- **Tectonic** : un relief plus spectaculaire (grandes montagnes, falaises, vallées), avec les biomes de Minecraft ;
- **Dungeons and Taverns** : des donjons, des tavernes et d'autres constructions à découvrir, à la Surface et dans
  le Nether ;
- **Towns and Towers** : de nouveaux villages, de nouveaux avant-postes de pillards et même des bateaux.

Les joueurs n'ont rien à installer pour en profiter : un client Minecraft normal suffit. Un pack de ressources
facultatif, celui de Dungeons and Taverns, peut être proposé à l'arrivée : chacun l'accepte ou le refuse.

Pour que l'exploration reste fluide, l'admin **pré-génère** le monde avec le plugin Chunky avant d'inviter tout le
monde : le terrain autour du point d'apparition est créé d'avance (conseillé : un carré de 4 000 × 4 000 blocs).

Le Nether et l'End gardent le terrain de Minecraft, et ils sont ouverts dès le début.

## 5. La carte du monde

Le plugin squaremap affiche une carte du monde dans le navigateur, sur un port à part : la Surface, le Nether et
l'End, mais seulement là où quelqu'un est déjà passé (ou là où le monde a été pré-généré), avec les joueurs
connectés en direct. Comme le PvP est activé, l'adresse reste entre nous, et l'admin peut cacher un joueur qui ne
veut pas apparaître. Seuls les mondes de la survie sont sur la carte : les mondes des mini-jeux n'y apparaissent
pas.

## 6. La transparence

Un admin peut écouter tout le vocal et lire tout le chat (`/ecoute`), messages privés compris, pour arrêter les
insultes, et couper le chat et le micro d'un joueur (`/mute`). **Le vocal n'est jamais enregistré** : l'écoute se
fait en direct. Le chat écrit, lui, reste dans le journal du serveur, comme sur tout serveur Minecraft. Les joueurs
en sont prévenus dans le règlement et à chaque connexion. C'est obligatoire : on n'écoute pas les gens à leur insu.

## 7. Les mini-jeux

`/minijeux` (ou `/qg minijeux`) emmène un joueur dans **un autre monde du même serveur**, un salon flottant d'où
partent des petits jeux connus à faire entre amis ; `/survie` le ramène en survie. Le premier jeu est le **Spleef**
(2 à 6 joueurs) : des étages de neige au-dessus d'un filet, une pelle qui casse la neige d'un coup, des boules de neige
pour creuser de loin ; on fait tomber les autres, le dernier debout gagne la manche, et celui qui gagne le plus de
manches gagne la partie. Puis le **BedWars** (2 à 16 joueurs, chacun pour soi ou par deux), sur trois cartes : le « QG »
(chaque équipe a son île et son petit QG à sa couleur autour de la tour « QG » du centre), le « Camping » (caravanes,
kiosque, feu de camp, étang) et la grande carte du « Festival » (huit bases et leurs chapiteaux autour de la scène
« LEQG », des buvettes à mi-chemin) ; le lit est à découvert au milieu de la base : on l'entoure de blocs pour le
protéger, on casse celui des autres, et la dernière équipe debout gagne.
manches gagne la partie. Et le **Build Battle** (2 à 6 joueurs) : un thème voté parmi trois, quelques
minutes en créatif sur son île flottante, puis tout le monde note les constructions des autres sans savoir à qui elles
sont, de « Bof » à « Légendaire » ; la carte est « le QG dans les nuages » (l'île du QG avec sa maison au toit lilas,
le mât de la radio, notre talkie-walkie en géant et l'enseigne LEQG sur un ciel de nuit, comme l'icône du serveur).

La règle absolue : **ne jamais toucher à la survie en cours**. Avant le départ, tout l'état de survie du joueur
(inventaire, coffre de l'Ender, expérience, vie, position…) est mis de côté sur le disque, puis rendu à l'identique
au retour, même après une déconnexion ou un plantage. Dans les mini-jeux : pas de tombes, pas de progrès de survie,
pas de vraie mort, et aucun objet ne passe d'un monde à l'autre. Les autres jeux (TNT Run, Block Party, Parkour,
Build Battle, BedWars, Sky Wars, Cache-cache…) arriveront un par un, par de simples mises à jour du plugin, chacun
testé à fond avant d'être livré. Le plan est dans [docs/dev/MINIJEUX.md](dev/MINIJEUX.md).

## 8. Et « La Brume » ?

La première édition de LEQG, « La Brume », était une survie avec une histoire. Elle a été mise de côté au profit
d'une survie simple, plus marrante entre potes. Elle reste dans l'historique git du dépôt (commit `7af751c`).
