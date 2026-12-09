# Propositions de nouveaux mini-jeux (décembre 2026)

Recherche faite le 03/12/2026, à la demande du propriétaire : **proposer** d'autres mini-jeux connus (comme sur
Hypixel) pour le groupe LEQG (5 à 15 amis). Rien n'est codé : on ne commence que les jeux qu'il accepte.

> **Suite (09/12/2026)** : le propriétaire a accepté les 12 (04/12) ; **ils sont tous construits** : TNT Run (2.7.0)
> à Parkour et Dropper (2.17.0) publiés, Manhunt (2.18.0) construit (2 à 15 joueurs finalement, un monde entier par
> partie). Le suivi est dans `workflow-jeu.md`.

**Déjà au QG** : Spleef, BedWars (3 cartes), Build Battle, Loup-Garou en temps réel ; bientôt le Loup-Garou
tranquille.

## Ce que dit la recherche, en bref

- Sur Hypixel, les jeux les plus joués restent **BedWars** et **Sky Wars** (et SkyBlock, qui n'est pas un mini-jeu).
- Les listes « mini-jeux entre amis » citent souvent : **Murder Mystery**, **cache-cache** (Block Hunt / Prop Hunt),
  **Death Run**, **Draw My Thing** (dessine et devine), **capture du drapeau**, **Survival Games / Sky Wars**,
  **parkour** et **Dropper**, **TNT Run**, **Block Party**, **Hole in the Wall**, **Zombies** (en équipe contre des
  vagues de monstres) et **Manhunt** (rendu célèbre par Dream : un coureur doit tuer le dragon, les chasseurs doivent
  l'en empêcher).
- Les **règles** de ces jeux sont libres : on les écrit nous-mêmes, avec nos propres cartes dessinées par le code
  (comme le BedWars et le Build Battle). On ne copie **aucune carte** trouvée en ligne.
- Comme pour les jeux d'avant, **aucun plugin tout fait ne protège assez la survie** (voir `recherche-plugins.md`) :
  on garde notre cadre (coffre de survie, arènes jetables, salon).

## Ce qu'on a déjà sous la main (réutilisable)

- **Le cadre des mini-jeux** : salon, files d'attente, arènes jetables, spectateurs, tableau, classement, manches,
  équipes, réapparition, menus de jeu, votes de carte, coffre de survie (rien ne fuit vers la survie).
- **Spleef** : élimination quand on tombe, manches, sol remis à neuf.
- **BedWars** : équipes, bases, générateurs, boutique et améliorations, blocs posés par les joueurs seulement,
  plusieurs cartes et vote.
- **Build Battle** : thèmes votés, parcelles en créatif bien gardées, vote anonyme, podium, carte « le QG dans les
  nuages » et la boîte à outils `maquette` (îles, nuages, lettres, pièces de décor).
- **Loup-Garou** : rôles secrets, pseudos cachés, morts invisibles et muets pour les vivants, deux radios, tombes.
- **Début non testé** (branche locale `leqg19/jeux`, commit `fd860bd`, elle existe encore) : **TNT Run** presque
  écrit et **Block Party** à moitié (la danse et le dessin du sol, pas encore la partie), plus un cadre
  « jeu en manches ». Le cadre a beaucoup changé depuis (BedWars, Build Battle) : il faut le remettre à niveau,
  pas le publier tel quel. Le **Parkour** n'avait pas été commencé.

---

## Notre classement (du plus conseillé au moins conseillé)

| # | Jeu | Joueurs | Difficulté pour nous | Pourquoi à cette place |
|---|---|---|---|---|
| 1 | TNT Run | 2 à 15 | Facile | Déjà presque écrit, parties de 2 minutes, parfait pour se chauffer |
| 2 | Meurtre au QG (Murder Mystery) | 5 à 15 | Moyen | Le plus drôle entre potes, avec le vocal de proximité ; réutilise le Loup-Garou |
| 3 | Block Party | 3 à 15 | Facile | Déjà à moitié écrit, tout le monde peut gagner, ambiance musicale |
| 4 | Cache-cache déguisé (Block Hunt) | 5 à 15 | Moyen à gros | Énormes fous rires, très demandé, mais le déguisement est délicat |
| 5 | Sky Wars | 4 à 12 | Moyen | Le 2e jeu le plus joué d'Hypixel ; réutilise beaucoup le BedWars |
| 6 | Dessine et devine | 4 à 12 | Moyen | Calme et créatif, tout le monde joue même sans savoir se battre |
| 7 | Capture du drapeau | 6 à 15 | Moyen | Vrai jeu d'équipe ; réutilise les équipes et cartes du BedWars |
| 8 | Défense du QG (Zombies) | 2 à 8 | Moyen | Le seul jeu **ensemble contre l'ordinateur** : change de l'esprit « tous contre tous » |
| 9 | Death Run (le piégeur) | 4 à 12 | Moyen | Simple et très drôle, mais demande une longue carte de pièges |
| 10 | Le Mur (Hole in the Wall) | 2 à 15 | Facile à moyen | Petit jeu rigolo, idéal en complément |
| 11 | Course parkour et Dropper | 1 à 15 | Moyen (beaucoup de dessin) | Agréable mais demande surtout du travail de carte |
| 12 | Manhunt (chasse au coureur) | 3 à 8 | Gros | Très connu grâce à Dream, mais il faut un monde entier jetable à part |

**Conseil** : commencer par **TNT Run + Block Party** (une mise à jour, travail déjà avancé), puis **Meurtre au QG**
(le gros coup de cœur probable du groupe), puis **Cache-cache déguisé** et **Sky Wars**. Les autres ensuite, selon ce
qui plaît. Plus tard, quand il y aura assez de petits jeux, une **« Soirée du QG »** qui enchaîne plusieurs petits jeux
avec un classement général (comme les « Party Games » d'Hypixel) ne demandera presque rien de plus.

---

## Le détail, jeu par jeu

### 1. TNT Run
- **Le principe** : tout le monde court sur un sol de sable posé sur de la TNT ; chaque bloc sur lequel on marche
  disparaît une demi-seconde après. Il y a plusieurs étages : on tombe de l'un à l'autre, et le dernier encore debout
  gagne.
- **Joueurs** : 2 à 15 (idéal 5 à 10).
- **Pourquoi c'est drôle** : on ne peut jamais s'arrêter, on se coupe la route, on tombe en hurlant dans le vocal.
  Une partie dure 1 à 2 minutes : on enchaîne les revanches.
- **Difficulté** : **facile** (le code est presque écrit, à remettre à niveau et à tester).
- **Réutilisable** : début sur `leqg19/jeux` (`jeux/tntrun` : sol qui s'effondre, dessin de l'arène), manches et
  élimination du Spleef.

### 2. Meurtre au QG (Murder Mystery)
- **Le principe** : un joueur est secrètement le **meurtrier** (une épée qui tue d'un coup), un autre est le
  **détective** (un arc), tous les autres sont **innocents**. Le meurtrier doit éliminer tout le monde avant la fin du
  temps ; les innocents doivent survivre et trouver qui c'est (un innocent qui ramasse assez d'or obtient un arc, et le
  détective qui tue un innocent par erreur perd son arc).
- **Joueurs** : 5 à 15 (idéal 7 à 12).
- **Pourquoi c'est drôle** : avec le **vocal de proximité**, c'est génial : on soupçonne, on accuse, le meurtrier
  fait l'innocent à côté de nous puis frappe quand on est seul. C'est le cousin rapide (5 à 8 minutes) du Loup-Garou.
- **Difficulté** : **moyen**. Le plus gros travail est une jolie carte (un manoir ou un « QG » avec des pièces et des
  couloirs).
- **Réutilisable** : du Loup-Garou les rôles secrets, les **pseudos cachés**, les **morts invisibles et muets**
  pour les vivants ; du cadre les spectateurs et le tableau ; la boîte à outils `maquette` pour la carte.

### 3. Block Party
- **Le principe** : la piste de danse est faite de carrés de couleurs ; la musique s'arrête, une couleur s'affiche,
  et en quelques secondes tous les autres carrés disparaissent. Ceux qui ne sont pas sur la bonne couleur tombent ;
  chaque manche va plus vite.
- **Joueurs** : 3 à 15.
- **Pourquoi c'est drôle** : panique générale, bousculades sur le dernier carré, et même les moins bons peuvent
  gagner. Avec de la musique (disques de Minecraft), c'est une ambiance de fête.
- **Difficulté** : **facile** (moitié déjà écrite).
- **Réutilisable** : `leqg19/jeux` (`jeux/blockparty` : couleurs, danse, dessin du sol), cadre « jeu en manches ».

### 4. Cache-cache déguisé (Block Hunt / Prop Hunt)
- **Le principe** : les cacheurs se **transforment en bloc** du décor (un tonneau, une plante, une enclume…) et se
  cachent dans la carte ; quand ils restent immobiles, ils deviennent un vrai bloc parfait. Les chercheurs tapent
  tout ce qui leur paraît suspect ; un cacheur trouvé devient chercheur.
- **Joueurs** : 5 à 15 (1 ou 2 chercheurs pour le début).
- **Pourquoi c'est drôle** : se cacher en pot de fleurs à côté d'un copain qui ne voit rien, rire en silence dans le
  vocal, les chercheurs qui tapent toutes les chaises. Un des jeux les plus aimés entre amis.
- **Difficulté** : **moyen à gros** : il faut un déguisement propre (un bloc qui suit le joueur, le joueur invisible,
  bien vu par tout le monde) et une carte remplie de vrais décors pour s'y cacher.
- **Réutilisable** : invisibilité et pseudos cachés du Loup-Garou, `maquette` pour la carte, équipes et chronomètre
  du cadre.

### 5. Sky Wars
- **Le principe** : chaque joueur démarre sur sa petite île dans le ciel, avec des coffres d'équipement. On construit
  des ponts vers le centre (meilleurs coffres) et vers les autres, et le dernier en vie gagne (pas de réapparition).
- **Joueurs** : 4 à 12 (seul ou par deux).
- **Pourquoi c'est drôle** : parties courtes et nerveuses, coups de bâton dans le vide, alliances qui se trahissent.
  C'est le jeu le plus joué d'Hypixel après le BedWars.
- **Difficulté** : **moyen** (surtout les coffres équilibrés et 2 ou 3 belles cartes).
- **Réutilisable** : beaucoup de choses du **BedWars** (îles en cercle, cartes et vote, équipes, blocs posés
  seulement, fin de partie) et les îles de la `maquette` du Build Battle.

### 6. Dessine et devine (Draw My Thing)
- **Le principe** : à tour de rôle, un joueur reçoit un mot secret et le **dessine** sur un grand tableau avec des
  blocs de couleur ; les autres tapent leurs propositions dans le chat. Plus on trouve vite, plus on marque de points
  (le dessinateur aussi).
- **Joueurs** : 4 à 12.
- **Pourquoi c'est drôle** : les dessins ratés, les propositions absurdes, le « mais c'était évident ! ». Personne
  n'a besoin d'être fort au combat.
- **Difficulté** : **moyen** (tableau de dessin, pinceaux, deviner dans le chat sans montrer la réponse aux autres).
- **Réutilisable** : la liste de thèmes en français et la garde du **Build Battle**, le podium, les manches.

### 7. Capture du drapeau
- **Le principe** : deux équipes ont chacune un drapeau (une bannière) dans leur base. Il faut aller voler celui des
  autres et le ramener chez soi, tout en défendant le sien ; on réapparaît après une mort. La première équipe à 3
  captures gagne.
- **Joueurs** : 6 à 15 (deux équipes).
- **Pourquoi c'est drôle** : vraies stratégies d'équipe, le porteur du drapeau poursuivi par tout le monde, les
  sauvetages de dernière seconde.
- **Difficulté** : **moyen**.
- **Réutilisable** : équipes, bases, réapparition, boutique éventuelle et cartes du **BedWars**.

### 8. Défense du QG (Zombies / Village Defense)
- **Le principe** : tous ensemble, on défend le QG contre des **vagues de monstres** de plus en plus fortes. Entre
  deux vagues, on achète de meilleures armes et on répare les barricades ; on relève les copains tombés.
- **Joueurs** : 2 à 8.
- **Pourquoi c'est drôle** : pour une fois tout le monde est dans le même camp, on s'appelle à l'aide dans le vocal,
  on tient la porte jusqu'au dernier moment. Bien pour les soirées où on ne veut pas se battre entre amis.
- **Difficulté** : **moyen** (équilibrer les vagues, monstres qui suivent les joueurs).
- **Réutilisable** : boutique et améliorations du **BedWars**, réapparition, `maquette` pour un QG à défendre.

### 9. Death Run (le piégeur)
- **Le principe** : les coureurs traversent un long parcours plein de pièges ; un joueur, le **piégeur**, déclenche
  les pièges (trappes, flèches, lave…) au bon moment pour les faire tomber. Ceux qui arrivent au bout gagnent.
- **Joueurs** : 4 à 12.
- **Pourquoi c'est drôle** : le piégeur se moque de tout le monde, les coureurs le menacent, on rejoue en changeant
  de piégeur.
- **Difficulté** : **moyen** (beaucoup de pièges à dessiner et à rendre fiables).
- **Réutilisable** : cadre et manches, `maquette` pour le décor.

### 10. Le Mur (Hole in the Wall)
- **Le principe** : un mur avance vers les joueurs avec un trou d'une forme étrange ; il faut se placer pile dans le
  trou pour ne pas être poussé dans le vide. Les murs vont de plus en plus vite.
- **Joueurs** : 2 à 15.
- **Pourquoi c'est drôle** : comme l'émission de télé : on se pousse pour prendre la bonne case, on rate de peu.
- **Difficulté** : **facile à moyen** (déplacer un mur proprement).
- **Réutilisable** : cadre en manches, élimination par chute du Spleef.

### 11. Course parkour et Dropper
- **Le principe** : **parkour** : une course d'obstacles à sauter le plus vite possible, avec des points de
  sauvegarde. **Dropper** : on se laisse tomber dans un grand puits plein d'obstacles, il faut atterrir dans l'eau
  sans rien toucher.
- **Joueurs** : 1 à 15 (on peut jouer chacun son tour et comparer les temps).
- **Pourquoi c'est drôle** : les records à battre, les chutes bêtes au dernier saut ; on peut y jouer même seul.
- **Difficulté** : **moyen**, mais surtout du **dessin de parcours** (beaucoup de temps pour peu de règles).
- **Réutilisable** : `maquette`, chronomètre et classement du cadre.

### 12. Manhunt (chasse au coureur)
- **Le principe** : un ou deux **coureurs** doivent battre le dragon de l'End ; les **chasseurs**, guidés par une
  boussole qui pointe vers les coureurs, doivent les tuer avant. Les chasseurs réapparaissent, les coureurs non.
- **Joueurs** : 3 à 8 (1 coureur pour 2 à 5 chasseurs).
- **Pourquoi c'est drôle** : fuites spectaculaires, pièges, poursuites dans le Nether. Très connu grâce aux vidéos de
  Dream.
- **Difficulté** : **gros**. Il ne faut **jamais** le jouer dans le monde de survie (on toucherait à la survie) : il
  faut créer un **monde complet jetable** (surface, Nether et End) rien que pour la partie, puis le supprimer. Une
  partie dure longtemps (30 min à 1 h 30) et prend beaucoup de mémoire sur le MyBox 8.
- **Réutilisable** : coffre de survie et espaces (pour partir et revenir sans risque), boussole déjà utilisée au
  salon.

---

## Ce qu'on a écarté, et pourquoi

- **SkyBlock** : ce n'est pas un mini-jeu (c'est une survie sur une île, sur des semaines).
- **The Walls / Survival Games** à 24 joueurs : trop longs et trop grands pour 5 à 15 amis ; Sky Wars donne la même
  sensation en plus court.
- **Plugins tout faits** (par exemple Murder Mystery de Plugily) : ils ne protègent pas la survie comme LEQG l'exige.

## Questions à poser au propriétaire

1. Quels jeux de la liste lui plaisent (il peut en choisir plusieurs) ? On ne commence que ceux-là.
2. D'accord pour faire d'abord **TNT Run + Block Party** (déjà avancés) dans une même mise à jour ?
3. Pour le Meurtre au QG et le Cache-cache : quel genre de carte (manoir, QG, village, vaisseau…) ?

## Sources consultées

- Sportskeeda, « 5 most popular Minecraft games on Hypixel server » :
  <https://sportskeeda.com/minecraft/5-popular-minecraft-games-hypixel-server>
- Sportskeeda, « Top 5 best Minecraft minigames to play with friends » :
  <https://www.sportskeeda.com/minecraft/top-5-best-minecraft-minigames-play-friends>
- Shockbyte, « Best Minecraft Minigames » : <https://shockbyte.com/blog/minecraft-best-minigames>
- GTX Gaming, « Minecraft Minigames: The Ultimate List of the Best » : <https://gtxgaming.co.uk/?p=46444>
- Hive, liste des modes de jeu : <https://support.playhive.com/gamemodes>
- Wiki Hypixel (fan), « Game Jams » : <https://hypixel.fandom.com/wiki/Game_Jams>
- Wikipédia, « Minecraft Manhunt » : <https://en.wikipedia.org/wiki/Minecraft_Manhunt>
- Simple Wikipedia, « Hypixel » : <https://simple.wikipedia.com/wiki/Hypixel>
