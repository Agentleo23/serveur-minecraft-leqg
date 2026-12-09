# 🎮 Guide du joueur — LEQG — Survie

Bienvenue au QG ! **LEQG — Survie**, c'est une survie Minecraft entre potes, dans un monde plus beau que d'habitude
et plein de choses à explorer. Les règles sont celles de Minecraft : le **PvP** (le combat entre joueurs) est
activé, les **phantoms** (les monstres volants de la nuit) sont là, et le **Nether** et l'**End** sont ouverts dès
le début. Le serveur ajoute ce qu'il faut pour jouer ensemble : un tableau avec tes coordonnées, le vocal et le chat
de proximité, un talkie-walkie, une carte du monde dans le navigateur, des tombes pour ne rien perdre à ta mort, et un
salon de mini-jeux à part, pour faire une pause sans toucher à ta survie (§ 9), et le Loup-Garou joué en vrai dans
notre monde (§ 10).

## 1. Installer le jeu (une seule fois, environ 5 minutes)

Il te faut **Minecraft Java Edition** (version **26.3**) et **un seul mod** : *Simple Voice Chat*, pour le vocal de
proximité et le talkie-walkie. Rien d'autre à installer : les nouveautés du monde (montagnes, donjons, villages)
viennent du serveur.

> ⚠️ Les versions Bedrock (console, téléphone, Windows « Bedrock ») ne peuvent pas rejoindre le serveur.
>
> Il faut un vrai compte **Minecraft: Java Edition**. Le serveur est sur liste blanche : envoie ton pseudo exact à
> l'admin pour qu'il t'inscrive avant ta première connexion. Tant qu'il ne l'a pas fait, le serveur te répond
> « You are not whitelisted on this server! ».

### Méthode facile (conseillée) : Modrinth App + pack LEQG
1. Installe **Modrinth App** : <https://modrinth.com/app> (gratuit, Windows / macOS / Linux) et connecte ton compte
   Microsoft.
2. Télécharge le pack **[LEQG-client.mrpack](../dist/LEQG-client.mrpack)** (sur GitHub : bouton « Download raw file »,
   ou le fichier partagé sur le Discord).
3. Dans Modrinth App : **+** (Créer une instance) → **Importer depuis un fichier** → choisis `LEQG-client.mrpack`.
   Le pack installe tout seul Minecraft 26.3, Fabric et Simple Voice Chat, et rien d'autre.
4. Lance l'instance **LEQG**, puis clique sur **Multijoueur**. La première fois, Minecraft affiche « Attention : jeu
   en ligne tiers » : clique sur **Continuer**.
5. Clique sur **Nouveau serveur**. Dans **Nom du serveur**, écris `LEQG`. Dans **Adresse du serveur**, colle
   l'adresse donnée par l'admin, **exactement** comme il te l'a donnée, avec le port s'il y en a un : par exemple
   `203.0.113.25:25612` (le nombre après les deux-points est le port), ou un nom qui finit par `.mine.fun`. Clique
   sur **Terminé**.
6. Double-clique sur **LEQG** dans la liste (ou sélectionne-le, puis **Rejoindre**).

(Ça marche aussi avec **Prism Launcher** : *Ajouter une instance → Importer → le fichier .mrpack*.)

### Méthode manuelle
1. Installe **Fabric** pour Minecraft 26.3 : <https://fabricmc.net/use/installer/>.
2. Télécharge **Simple Voice Chat** (version Fabric pour 26.3, de préférence la 2.6.27 comme le serveur) :
   <https://modrinth.com/plugin/simple-voice-chat>.
3. Mets le fichier `.jar` dans le dossier `mods` de Minecraft (`%appdata%\.minecraft\mods` sous Windows).
4. Lance Minecraft avec le profil **Fabric 26.3**, puis ajoute le serveur : **Multijoueur** → **Nouveau serveur**,
   comme aux étapes 4 à 6 ci-dessus.

Les mods visuels ou de performance (Sodium, Iris…) sont autorisés en plus. Les mods de triche, non (voir le
[règlement](REGLEMENT.md)).

### Régler le vocal
- Touche **V** (par défaut) : ouvre le menu du vocal (micro, volume, test). La première fois, c'est un petit
  guide de configuration en français : clique sur « Suivant » pour choisir ton micro et le tester. **Va jusqu'au
  bout de ce guide dès ta première connexion** : tant qu'il n'est pas fini, le mod coupe le vocal et tu n'entends
  personne.
- Par défaut, le micro est en **push-to-talk** : maintiens **Verr. Maj** pour parler. Tu peux passer en
  « activation vocale » dans le menu.
- Dans le jeu, tu entends les joueurs **proches**, jusqu'à environ 25 blocs (4 blocs quand ils chuchotent) : plus
  ils sont loin, moins tu les entends. Pour parler de plus loin, il y a le talkie-walkie (§ 4), qui se fabrique dès
  les premières minutes.
- Pas de micro ? Tu peux jouer quand même avec le chat écrit.
- Si tu te connectes sans le mod, le serveur te le rappelle une fois, environ 15 secondes après ton arrivée.
- **Le vocal n'est jamais enregistré.**

## 2. En arrivant

- Juste après ta connexion, le chat affiche deux lignes de **transparence** : le vocal de proximité est actif, le
  staff peut écouter le vocal et lire le chat pour la modération, **le vocal n'est jamais enregistré** et le chat
  écrit reste dans le journal du serveur ; puis un rappel sur le chat de proximité.
- La première fois, Minecraft te pose une question : « Ce serveur recommande l'utilisation d'un pack de ressources
  personnalisé. Voulez-vous le télécharger et l'installer automagiquement ? », avec en dessous « Le pack LEQG
  ajoute le vrai talkie-walkie en 3D. ». Réponds **Oui** (conseillé : c'est tout petit, moins de 40 Ko, et ton
  talkie-walkie devient un vrai poste radio en 3D). **Non** marche aussi : le talkie-walkie ressemble alors à un
  éclat d'écho, et il fonctionne pareil. Minecraft retient ta réponse pour ce serveur (pour changer d'avis : § 5,
  « Le pack de ressources »).
- Quelques secondes plus tard, le serveur t'accueille : « Bienvenue au QG ! » la toute première fois, avec deux
  lignes d'aide, puis « Bon retour au QG » les fois suivantes.
- Les autres voient ton arrivée (« … rejoint le QG. », ou « Première venue au QG pour … » la première fois) et ton
  départ (« … quitte le QG. »).
- **Quand l'admin arrête le serveur** (mise à jour, redémarrage), tu es prévenu à l'avance : un message dans le chat
  (« ⚠ Arrêt du serveur dans 10 minutes. ») avec un petit son, de nouveau à 5, 2 et 1 minutes, 30 et 10 secondes,
  une barre en haut de l'écran avec le temps qui reste, et les dernières secondes en grand au milieu de l'écran.
  Mets-toi à l'abri et range tes affaires : à zéro, le serveur sauvegarde tout et te déconnecte (« Le serveur s'arrête
  pour un moment »). Rien n'est perdu ; reconnecte-toi quand l'admin l'a relancé (en général une ou deux minutes).
  Si l'admin annule, le chat le dit : « Arrêt du serveur annulé : on continue de jouer ! ».

## 3. Le tableau à droite et la liste des joueurs

À droite de l'écran, le tableau **LEQG Survie** te donne :
- ta position : **X**, **Y** (la hauteur) et **Z**, en blocs ;
- ta **direction** : Nord, Nord-est, Est… (en abrégé : N, NE, E…) ;
- le **biome** où tu es (forêt, plaines, rivière…), en français si ton jeu est en français ;
- le **jour** : « Jour 1 » au début du monde, puis un de plus à chaque nouveau jour (dans le Nether et dans l'End,
  c'est le jour de la Surface) ;
- le nombre de joueurs en ligne.

`/hud` masque le tableau, `/hud` le réaffiche (ou `/hud off` et `/hud on`). Ton choix est gardé, même après une
déconnexion.

La **liste des joueurs** (touche **Tab**) a un en-tête et un pied aux couleurs du QG : ils rappellent `/hud` et
comment parler à tout le monde.

**Qui est qui sur la barre de repérage** (les petits points de couleur au-dessus de la barre d'expérience, qui
montrent dans quelle direction sont les autres) : chacun a **sa couleur**, toujours la même, et la liste des joueurs
(Tab) met un rond de cette couleur devant chaque pseudo (« ● Adou » en vert : le point vert, c'est Adou). `/couleur`
donne la liste des couleurs de chacun ; `/couleur jaune` (ou rouge, rose, bleu-ciel…) change la tienne, si personne
d'autre ne l'a déjà.

## 4. Parler : le chat écrit et le talkie-walkie

### 💬 Le chat écrit
- Par défaut, ton message n'est lu que par les joueurs **proches**, à moins de 48 blocs (chat de proximité). Si
  personne n'est à portée, un petit rappel te le dit (« Personne ne t'entend… »).
- Pour écrire à **tout le monde** : commence ton message par `!` (par exemple `!quelqu'un a du fer ?`) ou utilise
  `/g <message>`.
- Un **filtre** remplace les insultes par `***`, dans le chat mais aussi sur les panneaux, dans les livres et dans
  les noms donnés à l'enclume.
- Un admin peut rendre muet un joueur qui dépasse les bornes : il ne peut plus écrire ni parler au micro pendant ce
  temps.
- Les messages privés (`/msg <pseudo> <message>`) ne sont pas secrets pour la modération : ils restent dans le
  journal du serveur, et un admin en mode écoute les lit aussi.
- Laisse désactivée l'option « Tchat sécurisé » (Options... → Tchat... ; elle l'est par défaut) : si tu l'actives,
  les messages des joueurs proches s'affichent sans le nom de celui qui parle.

### 📻 Le talkie-walkie

Il se fabrique dès les premières minutes, avec **un bâton posé au-dessus d'une planche** (de n'importe quel bois :
chêne, sapin, bouleau…), directement dans la grille de ton **inventaire** (touche **E**) ou à l'établi. La recette
est aussi dans le livre de recettes, onglet Équipement, dès ta première connexion :

| Talkie-walkie |
|---|
| Bâton (l'antenne) |
| Planche, n'importe quel bois (le boîtier) |

Avec le pack LEQG (§ 2), c'est un vrai poste en 3D : antenne, haut-parleur, touches, et un **écran qui s'allume**
(« LEQG ») avec un voyant vert quand il est allumé. Sans le pack, il a l'air d'un éclat d'écho qui brille quand il
est allumé. Dans tous les cas, son nom dit où il en est : « Talkie-walkie **(éteint)** » ou « Talkie-walkie
**(allumé)** · canal 7 » (il s'affiche au-dessus de ta barre d'objets quand tu le prends en main).

- **Clic droit** (talkie-walkie en main) : allumer / éteindre.
- **Accroupi + clic droit** : choisir la **fréquence**, de 1 à 99. Un talkie-walkie tout neuf est sur la
  fréquence 1. Des canaux tout prêts ont un nom : 1 « Canal commun », 2 « Bâtisseurs », 3 « Mineurs »,
  4 « Éclaireurs », 7 « Le QG », 42 « La Grande Question » et 99 « Urgence ».
- Pour **parler** à la radio, tiens le talkie-walkie **allumé en main** (main principale ou main secondaire) et
  parle normalement. Un tout petit clic te dit que tu passes à l'antenne, et un autre, un peu plus grave, quand tu
  as fini (touche relâchée).
- Comme un vrai talkie-walkie, ceux qui t'écoutent entendent un petit **déclic** juste avant ta voix, et un
  « déclic… déclic » quand tu lâches ta touche pour parler : ils savent que c'est à eux. Ce sont de vrais sons de
  talkie-walkie, enregistrés, et **discrets** (bien plus bas qu'une voix). Ils arrivent avec la voix, par le vocal :
  leur volume se règle avec le curseur « Talkie-walkie » du mod (touche V), comme celui des voix de la radio.
- Tu **entends** la radio si tu as un talkie-walkie **allumé** sur la même fréquence **sur toi** (inventaire,
  barre d'objets ou main secondaire), même à l'autre bout du monde, mais pas d'une dimension à l'autre (de la
  Surface au Nether, par exemple). Rangé dans un coffre, une boîte de shulker, le coffre de l'Ender ou un sac, il ne
  capte rien.
- À ta mort, il part dans ta tombe et revient tel quel (allumé ou non, même fréquence).
- `/radio` (ou `/talkie`) : l'aide et les réglages (`/radio freq 7`, `/radio on`, `/radio off`, `/radio menu`).

## 5. Le monde à explorer

Le monde de LEQG est fabriqué par trois **datapacks** (des fichiers que le serveur utilise pour créer le monde) :
rien à installer chez toi.

- **Tectonic** : le relief. Des montagnes bien plus hautes, des falaises et des vallées. Les biomes restent ceux de
  Minecraft : le tableau à droite les nomme en français.
- **Dungeons and Taverns** : des donjons et d'autres constructions à fouiller, et des **tavernes** ; le cartographe
  d'une taverne échange des cartes qui mènent aux donjons. Il y en a aussi dans le Nether.
- **Towns and Towers** : de nouveaux villages, de nouveaux avant-postes de pillards et même des bateaux.

Le **Nether** et l'**End** sont ouverts dès le début, comme dans Minecraft : construis un portail quand tu veux.
Leur terrain est celui de Minecraft, et l'End a toujours son dragon.

**Le pack de ressources.** Le serveur te propose le pack LEQG (le talkie-walkie en 3D, § 2 et § 4). Si l'admin l'a
aussi activé, il te propose en plus celui de Dungeons and Taverns (22 Mo, téléchargés une seule fois) : avec lui,
les clés des donjons ont leur propre dessin, et une partie des noms de Dungeons and Taverns s'affichent en
français. Dans ce cas, Minecraft ne pose la question qu'**une fois** (sans le texte sur le talkie-walkie), et ta
réponse vaut pour les deux packs : **Oui**, tu as les deux ; **Non**, aucun des deux. Les deux réponses marchent.
Pour changer d'avis plus tard : **Multijoueur** → sélectionne **LEQG** → **Modifier** → **Packs de ressources**
(clique dessus pour choisir **Activés**, **Désactivés** ou **Demander**) → **Terminé**, puis reconnecte-toi.

Bon à savoir :
- Même avec ce pack, certains noms restent en anglais, par exemple des progrès de Dungeons and Taverns annoncés dans
  le chat (comme « [Networking] »). Sans le pack, la première fois que tu entres dans une de ses constructions, un
  titre en anglais te propose de l'installer (« Install DnT as a Resource Pack for extra features! ») : tu peux
  l'ignorer.
- Rarement, le serveur se fige quelques secondes quand le jeu cherche une construction très lointaine (par exemple
  pour une carte de taverne) : ce n'est pas un plantage, ça repart tout seul.

## 6. La carte du monde (dans le navigateur)

L'admin te donne l'adresse de la carte, de la forme `http://…:…/`. Ouvre-la dans ton navigateur, sur ton PC ou ton
téléphone :
- dans la liste **Mondes**, choisis **Surface**, **Nether** ou **End** ;
- tu vois le terrain déjà exploré (ou préparé d'avance par l'admin) : le reste du monde reste caché ;
- tu vois les joueurs connectés, **en direct** (liste **Joueurs**).

⚠️ Toute personne qui a l'adresse voit où sont les joueurs (et le PvP est activé) : ne la donne pas en dehors du
groupe. Si tu ne veux pas apparaître sur la carte, demande à l'admin : il peut te cacher.

## 7. La nuit, les phantoms et le PvP

- **Dormir** : pour passer la nuit, tous les joueurs de la Surface doivent dormir, comme dans Minecraft de base.
  Ceux qui sont dans le Nether ou dans l'End ne comptent pas.
- **Les phantoms** : comme dans Minecraft, ils viennent t'attaquer la nuit, en plein air, si tu n'as pas dormi
  depuis trois jours ou plus. Dormir remet le compteur à zéro.
- **Le PvP est activé** : comme dans Minecraft, tu peux blesser un autre joueur, et lui aussi. Entre potes, on
  joue fair-play : lis le [règlement](REGLEMENT.md). Si le groupe préfère jouer sans PvP, demandez à l'admin : il
  peut le couper.

## 8. La mort et les tombes

À ta mort, ton équipement et ton expérience t'attendent dans une **tombe**, à l'endroit où tu es tombé. Elle ne
disparaît jamais : prends ton temps pour aller la chercher.
- Le chat te donne sa position, par exemple : « Ton équipement t'attend dans ta tombe : X …, Y …, Z … (Surface). »
  (ou Nether, ou End).
- Tu réapparais au point d'apparition du monde, ou à ton lit si tu as dormi dedans, avec une **boussole de la
  tombe** qui la montre. La boussole disparaît quand tu arrives à moins de 15 blocs de ta tombe : regarde autour
  de toi.
- `/graves` ouvre la liste de tes tombes : leur position y est aussi.
- Si une tombe occupe déjà l'endroit, la nouvelle se met juste au-dessus de la première (ou juste à côté s'il n'y a
  pas la place, dans un tunnel par exemple). Si tu t'es noyé, ta tombe remonte à la surface de l'eau ; si tu es mort
  en plein saut ou en l'air, elle reste là où tu es mort.
- Les messages des tombes suivent la langue de ton jeu. La tombe ne dit pas ce qui t'a tué : c'est le message de
  mort, dans le chat, qui le dit.

## 9. Les mini-jeux (une pause, sans toucher à ta survie)

Envie d'une petite partie entre potes ? Tape **`/minijeux`** (ou `/qg minijeux`) : tu pars au **salon des
mini-jeux**, une grande plateforme flottante dans un autre monde du serveur. **Ta survie n'y est jamais mélangée.**

- **Partir** : tape `/minijeux` et **ne bouge plus pendant 5 secondes** (le compte à rebours s'affiche en bas de
  l'écran). Pour pouvoir partir, il faut être debout sur la terre ferme, ni en feu, ni sur une monture, ni en vol en
  élytres, ni dans un lit, sans perle de l'Ender ni trident en l'air (attends que ton trident soit revenu ou
  retombé) ni animal en laisse, et ne pas avoir pris de dégâts depuis 10 secondes (pas de fuite en plein combat !).
  Sinon, une phrase te dit quoi faire.
- **Tes affaires restent au chaud** : à ton départ, LEQG range **tout** dans un coffre de survie sur le disque du
  serveur : inventaire, armure, main secondaire, **coffre de l'Ender**, expérience, vie, faim, effets de potion,
  position, mode de jeu… Tu arrives au salon les mains vides, en pleine forme.
- **Au salon** : la **boussole** (clic droit) ouvre le menu des jeux : un clic pour entrer dans la file d'attente
  d'un jeu (ou en sortir). Dès qu'il y a assez de joueurs, la partie démarre après un compte à rebours. Le **lit**
  (clic droit) te ramène en survie.
- **Rentrer** : tape **`/survie`** (ou `/qg survie`), à tout moment, même en pleine partie (ça compte comme un
  abandon). Tu reviens **exactement là où tu étais**, avec **exactement tes affaires** (si quelqu'un a construit à
  cet endroit entre-temps, ou s'il y a de la lave, tu es posé juste à côté, en sécurité).
- **Déconnexion ou panne du serveur** pendant les mini-jeux : pas de panique. À ta prochaine connexion, tu
  réapparais directement en survie, avec tes affaires.
- **Rien ne passe d'un monde à l'autre** : ce que tu gagnes ou ramasses aux mini-jeux y reste (les objets des parties
  disparaissent au retour), et aux mini-jeux tu ne peux pas utiliser ton coffre de l'Ender, ni changer ton point de
  réapparition, ni gagner de progrès ou de statistiques de survie. On n'y meurt jamais pour de vrai : un joueur
  « tué » ou tombé dans le vide est éliminé et regarde la fin de la partie (au BedWars, il réapparaît tant que le lit
  de son équipe tient), sans tombe ni perte.
- **Le chat et le vocal** : au salon et dans les parties, le chat et le vocal de proximité ne parlent qu'aux joueurs
  du même endroit ; un message qui commence par `!` (ou `/g`) arrive toujours à tout le monde, survie comprise. Le
  talkie-walkie ne marche pas aux mini-jeux (il reste rangé dans ton coffre de survie).
- **Les commandes du salon** : `/qg jeux` (le menu), `/qg rejoindre <jeu>`, `/qg quitter` (quitter sa partie ou de
  regarder, pour revenir au salon), `/qg regarder` (regarder une partie en cours, en spectateur).

### ❄ Le Spleef (2 à 6 joueurs)

Le premier jeu. L'arène est une tour aux murs de verre avec **trois étages de neige**, l'un au-dessus de l'autre, et
tout en bas un filet (pas de vide, pas de lave : on ne se fait jamais mal).
- **Rejoindre** : au salon, boussole → Spleef (ou `/qg rejoindre spleef`). Dès que vous êtes deux, la partie démarre
  après 30 secondes (10 secondes si la file est pleine). Dans l'arène, tout le monde attend immobile sur l'étage du
  haut pendant le compte à rebours.
- **Le but** : casser la neige **sous les pieds des autres** pour les faire tomber. Au signal, chacun reçoit une
  **pelle de Spleef** : elle casse la neige **d'un seul coup** (même en sautant), et rien d'autre. On ne peut pas se
  taper dessus.
- **Les boules de neige** : tous les 2 blocs de neige cassés, tu gagnes une boule de neige (16 au plus). Lance-la
  (clic droit) sur la neige : le bloc touché disparaît. Pratique pour creuser sous quelqu'un de loin !
- **Tomber** : un trou te fait descendre à l'étage du dessous ; tu peux continuer à jouer. Tu n'es **éliminé de la
  manche** que si tu passes sous l'étage du bas : tu deviens spectateur et tu regardes la fin de la manche.
- **Les manches** : le **dernier debout gagne la manche** (un point, au tableau à droite : « Manches gagnées »). Entre
  deux manches, les étages sont remis à neuf et tout le monde revient en haut. Il y a **3 manches** ; celui qui en
  gagne le plus gagne la partie (elle s'arrête plus tôt si le premier ne peut plus être rattrapé). Une manche dure
  au plus 2 min 30 s : au bout, ceux encore debout la gagnent ensemble. À égalité de points, la victoire est
  partagée.
- **À la fin** : le gagnant s'affiche en grand, le chat te donne ton bilan (« Tu as cassé 37 blocs de neige et gagné
  2 manches. ») et tout le monde revient au salon, où tes victoires s'affichent. La pelle et les boules de neige
  disparaissent : elles ne vont jamais en survie.
- **Partir** : `/qg quitter` (retour au salon) ou `/survie` en pleine partie, c'est un abandon. S'il ne reste qu'un
  joueur, il gagne.

### 🛏 Le BedWars (2 à 16 joueurs, trois cartes)

Chaque équipe a son **île**. Au milieu de sa cour, **ton lit, posé à plat et à découvert** : rien autour, rien
dessus. **C'est à toi de le protéger** en l'entourant de blocs (laine, bois, pierre de l'End, verre trempé,
obsidienne…), dessus compris : un clic droit sur le lit avec un bloc en main pose le bloc. Devant le lit, ton point
d'apparition ; à gauche la **forge** (fer et or) ; de chaque côté, le **marchand** (la boutique, une émeraude sur son
auvent) et l'**intendant** (les améliorations, un livre enchanté sur son auvent). Trois cartes :
- **Le QG** (2 à 6 équipes) : derrière chaque cour, un petit QG à la couleur de l'équipe et un mât radio qui envoie un
  faisceau de lumière à sa couleur (on voit de loin où est chaque base) ; des **îles aux diamants** entre les bases ;
  au centre, le **grand QG** : une tour au ciel de nuit avec « QG » en lettres lumineuses, et les **émeraudes** dans la
  salle du bas.
- **Le Camping** (2 à 4 équipes) : les vacances entre potes. Chaque base a sa **caravane** à sa couleur, son auvent
  rayé, sa table, son feu de camp et ses sapins ; à côté, l'îlot du pêcheur (les diamants) ; au centre, le **kiosque**
  (les émeraudes sous son toit), le grand feu de camp, l'étang aux nénuphars et le mirador.
- **Le Festival**, la grande carte (jusqu'à 8 équipes, pour 10 à 16 joueurs **par deux**) : chaque base a son
  **chapiteau** rayé à sa couleur ; entre deux bases voisines, une **régie** aux diamants ; à mi-chemin du centre,
  quatre **buvettes** avec des émeraudes ; au centre, la **scène** sous un portique avec « LEQG » en grandes lettres
  lumineuses, la boule à facettes et deux générateurs d'émeraudes sur la scène.

Une allée part du centre vers chaque base (et une plus fine vers les îles aux diamants ou les buvettes) : elle montre
le chemin.
- **Quelle carte ?** Elle se choisit toute seule : la grande carte quand on est **7 ou plus**, sinon le QG ou le
  Camping au hasard. Pendant le compte à rebours, tu peux **voter** : boussole → la rangée du haut du menu (une case
  par carte, et « Pas de préférence »). La carte la plus votée gagne (« Carte choisie au vote : Le Camping (2 voix). »).
- **Rejoindre** : au salon, boussole → BedWars (ou `/qg rejoindre bedwars`). Chacun joue pour son équipe : Rouge,
  Bleue, Verte, Jaune, Violette, Orange, et sur la grande carte Cyan et Blanche (le 1er de la file est Rouge, le 2e
  Bleu…). Quand on est plus nombreux que les bases, on joue **par deux** (16 joueurs : 8 équipes de deux) ; l'admin
  peut aussi choisir des équipes de deux. Seul (lancé par l'admin), c'est un entraînement : la boutique, la forge et les ponts, sans
  adversaire.
- **Le but** : **protège ton lit et casse celui des autres**. Tant que le lit de ton équipe tient, quand tu meurs (un
  coup de trop, une chute dans le vide), tu deviens spectateur **5 secondes** puis tu **réapparais** sur ton île.
  Quand ton lit est cassé (« Le lit de l'équipe Bleue a été détruit par … ! »), la prochaine mort est la dernière :
  **élimination finale**. La **dernière équipe** qui a encore un joueur **gagne**.
- **Les ressources** : le **fer** et l'**or** tombent à la forge de ta base (marche dessus pour les ramasser), les
  **diamants** sur les îles d'à côté, les **émeraudes** au centre (et aux buvettes du Festival ; une étiquette dit
  quand tombe le prochain).
  Les diamants et les émeraudes vont plus vite au fil de la partie (niveau II à 6 et 9 minutes, III à 12 et 15
  minutes ; le tableau à droite dit ce qui arrive ensuite). Celui qui tue un joueur récupère ses ressources.
- **La boutique** (clic droit sur le marchand) : en haut, les rayons ; un clic sur un article l'achète (il dit son
  prix, et ce qui te manque). On paie avec ce qu'on a dans l'inventaire.
  - **Blocs** : laine de ton équipe (16 pour 4 fer), terre cuite, **verre trempé** (les explosions ne le cassent pas),
    planches, pierre de l'End, échelles, obsidienne (4 émeraudes).
  - **Armes** : épée en pierre, en fer, en diamant (elle remplace ton épée en bois), bâton de recul.
  - **Armures** : mailles, fer, diamant (jambières et bottes ; le casque et le plastron sont en cuir de ton équipe).
    **L'armure est gardée** quand tu réapparais.
  - **Outils** : pioche et hache, niveau après niveau (tu perds un niveau en mourant), cisailles (gardées).
  - **Arcs** : arc, arc puissant, flèches. **Potions** : vitesse, saut, invisibilité (ton armure se voit !).
  - **Utilitaires** : pomme dorée, **TNT** (elle s'allume toute seule une fois posée), **boule de feu** (clic droit :
    elle part tout droit, explose et repousse), perle de l'Ender, **œuf-pont** (lance-le : il pose un pont de laine
    derrière lui).
- **Les améliorations** (clic droit sur l'intendant), payées en **diamants**, pour **toute ton équipe** : épées
  aiguisées (Tranchant), armure renforcée (Protection, 4 niveaux), mineur acharné (Hâte), **forge** (le fer et l'or
  tombent plus vite ; au niveau 3, des émeraudes aussi), source de soins (tu te soignes sur ton île).
- **Construire** : on pose des blocs partout (sauf sur les points d'apparition, la forge et les marchands), entre un
  peu sous les îles et 24 blocs au-dessus. **On ne casse que les blocs posés par les joueurs** (et les lits des
  autres) : la carte ne s'abîme jamais, ni à la pioche ni à la TNT. Pour protéger ton lit, entoure-le de blocs sur
  tous les côtés et dessus (trois couches au plus près du lit : il reste de la place pour ça), en mélangeant laine,
  bois, pierre de l'End et verre trempé : chacun se casse avec un autre outil.
- **Pas de coups entre coéquipiers.** La faim ne descend pas, mais les chutes font mal.
- **La fin** : au bout de 20 minutes, **tous les lits sont détruits** (plus personne ne réapparaît) ; au bout de 30
  minutes, les équipes encore en vie finissent à égalité. Le chat donne ton bilan (« Tu as tué 3 joueurs (dont 1
  élimination finale) et cassé 1 lit. »), puis tout le monde revient au salon. Rien du BedWars ne va en survie.
- **Le tableau à droite** : chaque équipe avec ✔ (son lit tient), le nombre de joueurs qui lui restent (lit
  cassé) ou ✘ (éliminée), la prochaine étape de la partie, et tes tués, éliminations finales et lits cassés.

### 🧱 Le Build Battle (2 à 6 joueurs)

Un concours de construction entre potes, dans **« le QG dans les nuages »** : des îles flottantes autour de l'île du
QG (la maison au toit lilas avec son balcon fleuri, le mât de la radio et sa parabole, notre talkie-walkie en géant
qui affiche « QG » en vert, et la grande enseigne **LEQG** sur un ciel de nuit, comme l'icône du serveur), au-dessus
d'une mer de nuages. Chacun a **son île** et, dessus, **sa parcelle** : un carré de 23 × 23 blocs, bordé de blanc et
de lilas, avec une lanterne à chaque coin.
- **Rejoindre** : au salon, boussole → Build Battle (ou `/qg rejoindre buildbattle`). Dès que vous êtes deux, la partie
  démarre après 30 secondes. Tu arrives au milieu de ta parcelle.
- **Le thème** : trois thèmes sont tirés au sort (« Château », « Fusée », « Le QG »…) ; tu as trois papiers dans ta
  barre : **clic droit sur ton préféré**. Le plus voté l'emporte (à égalité : au hasard entre eux).
- **Construire** : tu passes en **créatif** pendant **5 minutes** (le temps qui reste est en haut de l'écran et au
  tableau ; rappels à 1 minute, 30 secondes, puis les 10 dernières secondes). Tu ne peux poser et casser que **sur ta
  parcelle** (son sol compris), jusqu'à 30 blocs de haut, et tu ne peux pas t'en éloigner. Ce qui est interdit : TNT
  et cristaux de l'End, perles et yeux de l'Ender, fruits de chorus, œuf de dragon, blocs de commande et outils des
  admins, **œufs de monstres** (les œufs d'**animaux** marchent : l'animal devient une statue immobile et silencieuse ;
  20 créatures, supports d'armure, cadres… au plus par parcelle). Rien ne tombe ni ne sort de ta parcelle : l'eau et
  la lave y restent, le sable ne tombe pas (pratique !), le feu ne se propage pas, rien n'explose, et les objets jetés
  disparaissent.
- **« Ma parcelle »** : l'**étoile** de ta barre (case 9, clic droit) ouvre un menu pour changer **le sol** de toute ta
  parcelle (herbe, sable, neige, planches, quartz, eau, lave…), **son biome** (la couleur de l'herbe, des feuilles et de
  l'eau : jungle, cerisaie, désert…) et **son heure** (matin, midi, coucher du soleil, nuit étoilée) : les autres la
  verront aussi pendant le vote. Si tu perds l'étoile, elle revient toute seule dans ta barre.
- **Le vote** : tout le monde est emmené devant chaque parcelle, l'une après l'autre (« Parcelle 2 sur 4 »), **sans
  savoir à qui elle est**. Tu voles autour pour bien voir, et tu notes avec les **six blocs de ta barre** (clic
  droit) : **Bof** (1 point), **Pas mal** (2), **Bien** (3), **Très bien** (4), **Superbe** (5), **Légendaire** (6).
  Tu peux changer d'avis tant que la parcelle est notée ; sans vote, c'est « Bien ». Devant ta propre construction,
  tu n'as rien à faire : « C'est ta construction ! ». Quand tout le monde a voté, on passe plus vite à la suivante.
- **Les résultats** : au **podium devant le QG**, au coucher du soleil, avec des feux d'artifice. Les trois premiers
  montent sur les marches (or, blanc, cuivre), le classement s'affiche dans le chat avec les points de chacun, et les
  noms apparaissent enfin au-dessus des parcelles. À points égaux, même place (égalité). Ton bilan : « Ta
  construction : 21 points, 2e place sur 4. Tes notes : 2 « Superbe », 1 « Bien ». »
- **Seul** (une partie lancée par l'admin pour s'entraîner) : tout pareil, et tu notes ta propre construction.
- **Rien du créatif ne va en survie** : à la fin (ou si tu pars avant), ton inventaire du créatif est vidé, et l'île
  est effacée avec tout ce qu'il y avait dessus (coffres, cadres, animaux…). Ta survie revient telle qu'elle était.
- **Partir** : `/qg quitter` ou `/survie`, c'est un abandon ; s'il ne reste qu'un joueur, il gagne.

### 🐺 Le Loup-Garou « tranquille » (5 à 15 joueurs, en rond)

Le Loup-Garou de Thiercelieux **classique**, comme autour d'une table, mais avec un **meneur automatique** : pas
besoin que quelqu'un reste meneur. (Rien à voir avec le Loup-Garou en temps réel de ta survie, plus bas : celui-ci se
joue aux mini-jeux, en 10 à 20 minutes.)
- **Rejoindre** : au salon, boussole → Loup-Garou (ou `/qg rejoindre loupgarou`). Dès que vous êtes cinq, la partie
  démarre après le compte à rebours. Tu arrives **assis sur une souche, autour d'un feu de camp**, au milieu d'un
  petit village du QG (la mairie et sa cloche, le puits, le mât de la radio). Tu peux tourner la tête, mais **tu
  restes à ta place** jusqu'à la fin.
- **Ton menu** : le **livre** de ta barre (clic droit). Il s'ouvre tout seul quand c'est à toi d'agir. Une tête par
  joueur, à sa place autour du feu : tu cliques sur la tête de celui que tu choisis. En bas : **ta carte de rôle** (à
  garder secrète !), les boutons de l'étape (voter blanc, « je suis prêt à voter », potions de la Sorcière, passer…)
  et le temps qui reste. La ligne au-dessus de ta barre te dit toujours quoi faire.
- **Le mode** : au début, chacun vote dans son menu : **Simple** (première partie : peu de rôles, la Voyante voit le
  rôle, pas de Maire), **Normal** (conseillé) ou **Max** (tous les rôles). L'admin peut aussi choisir le mode pour
  tout le monde.
- **La nuit** : tout le monde s'endort (écran noir), sauf ceux dont c'est le tour : Cupidon (la 1re nuit), la
  Voyante, le Salvateur, **les loups** (ils se voient : leurs pseudos sont en rouge, et ils se parlent), la Petite
  Fille (elle ne dort pas : elle peut espionner les loups, à ses risques), puis la Sorcière.
- **Le jour** : le meneur annonce les morts et leur rôle. Le premier jour, on élit un **Maire** (sa voix compte
  double). Puis **on débat** (2 minutes ; quand la plupart se disent prêts dans le menu, on vote plus tôt) et **on vote**
  pour éliminer quelqu'un (les voix s'affichent sur les têtes ; vote blanc possible ; en cas d'égalité, le Maire
  tranche ou on refait un tour).
- **Qui parle à qui** (chat et vocal) : le jour, toute la table ; la nuit, **les loups entre eux seulement**, et ceux
  qui dorment ne disent rien et n'entendent rien ; **les morts** deviennent spectateurs, entendent tout, mais **seuls
  les morts les entendent** (pas un mot aux vivants !). Pas de `/msg` pendant la partie. À la fin, tout le monde se
  reparle. Comme partout, le vocal n'est jamais enregistré.
- **Gagner** : le village gagne quand tous les loups sont morts ; les loups, quand ils sont aussi nombreux que les
  autres. (Et les amoureux de Cupidon, s'ils restent seuls tous les deux.) À la fin, tous les rôles sont révélés.
- **Partir** : `/qg quitter` ou `/survie` (ou une déconnexion), c'est un abandon : tu meurs dans le jeu, la partie
  continue sans toi, et tu retrouves ta survie avec tes affaires.

### 💥 Le TNT Run (2 à 15 joueurs, trois cartes)

**Le sol tombe derrière toi !** Quatre étages de sable posés sur de la TNT, l'un au-dessus de l'autre. **Chaque bloc
où tu poses le pied tombe une demi-seconde après** (sans explosion : on ne se fait jamais mal). Il faut **courir sans
t'arrêter** : rester immobile ne sauve pas, le bloc sous tes pieds tombe quand même.
- **Rejoindre** : au salon, boussole → TNT Run (ou `/qg rejoindre tntrun`). Dès que vous êtes deux, la partie démarre
  après le compte à rebours. Tout le monde attend immobile sur l'étage du haut.
- **Le départ** : au signal, **le sol tient encore 3 secondes** (la barre en haut de l'écran te le dit, en jaune) : le
  temps de t'écarter des autres. Pendant ce temps, pas de double saut (il ne part pas et ne compte pas). Puis
  « **Le sol tombe !** » s'affiche, avec un petit sifflement de mèche, et la barre passe au rouge.
- **Tomber** : un trou te fait descendre à l'étage du dessous ; tu continues à courir. Tu n'es **éliminé de la manche**
  que si tu passes sous le **dernier étage** : tu deviens spectateur et tu regardes la fin. La ligne au-dessus de ta
  barre te dit à quel étage tu es (chaque étage a sa couleur) ; le tableau à droite montre ce qu'il reste de chaque
  étage.
- **Les bords** : rien d'invisible autour des étages. Tu peux courir le long du bord, sauter ou te laisser tomber par
  n'importe quel côté (pour rejoindre l'étage du dessous, par exemple). Un mur invisible, loin dans le vide (à cinq
  blocs ou plus des étages), empêche seulement d'aller se poser sur le décor : on ne le touche qu'en s'élançant loin
  dans le vide (un double saut vers l'extérieur, par exemple).
- **La plume : 2 doubles sauts par manche.** Appuie **deux fois sur Espace** (ou clic droit avec la plume) : un bond en
  avant, pour sauter par-dessus un trou ou rattraper un bloc. Une plume = un double saut : quand il n'y en a plus, la
  plume disparaît.
- **Les manches** : le **dernier debout gagne la manche** (un point). Si les derniers tombent ensemble, c'est celui
  qui tombe le plus tard qui gagne (au vingtième de seconde près) ; si **tout le monde tombe au même instant** (des
  joueurs qui n'ont pas bougé, par exemple), personne ne tient : **manche nulle**. Pour marquer un point, il faut
  avoir fait tomber au moins un bloc. Qui tombe s'affiche au-dessus de la barre, et l'**ordre de chute** est dit dans
  le chat à la fin de la manche. Entre deux manches, les étages se reconstruisent et tout le monde revient en haut. Il y a **3 manches** (la partie s'arrête plus tôt si le premier ne peut plus être
  rattrapé) ; une manche dure au plus 2 minutes : au bout, ceux encore debout la gagnent ensemble.
- **Trois cartes**, au vote dans le menu (comme au BedWars) :
  - **Le QG** : des étages aux couleurs du QG (bleu ciel avec « QG » écrit en blanc, jaune en fleur, rose, violet),
    entre quatre tours blanches aux toits lilas ; sur les tours, une bande de la couleur de chaque étage, à sa
    hauteur : tu vois tout de suite où tu es. Tout en bas, le jardin du QG flotte sur une île (fontaine, cerisiers,
    le mât de la radio) ; au nord, l'enseigne « LEQG » sur un nuage, au sud un panneau « QG » ; au loin, des petites
    îles (maisons du QG, éolienne, ponton), une montgolfière et un dirigeable LEQG.
  - **La Mine** : au fond d'une immense caverne éclairée (lichen luisant, cristaux d'améthyste, fissures de lumière,
    lanternes pendues à la voûte, une voie de wagonnets qui en fait le tour), des étages de sable, de sable rouge, de
    gravier et de terre battue entre six poteaux de mine et leurs braseros ; un lac souterrain, et « LEQG » en lettres
    de lumière dorée sur la paroi.
  - **Les Nuages** : au coucher du soleil, des étages en forme de nuages (blanc aux étoiles dorées, jaune, orange,
    rose) loin au-dessus d'une immense mer de nuages, entre des îles fleuries, trois montgolfières et un arc-en-ciel.
- **À la fin** : ton bilan (« Tu as fait tomber 84 blocs, fait 2 doubles sauts et gagné 1 manche. »), retour au salon,
  et une **revanche** est proposée dans le chat : un clic sur **[Rejouer au TNT Run]** te remet dans la file.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie, c'est un abandon. S'il ne reste qu'un joueur, il gagne.

### 🗡️ Le Meurtre au QG (3 à 15 joueurs, trois cartes)

**Un meurtrier se cache parmi vous.** Au début, chacun reçoit un **rôle secret** (un titre au milieu de l'écran, et
une ligne dans le chat que toi seul vois) :
- **le meurtrier** (un seul) : il reçoit une **épée** ; un coup suffit. **Clic droit** : il la **lance** (elle file
  droit devant et tue le premier qu'elle touche), puis elle lui revient au bout de 5 secondes. Il gagne s'il ne reste
  plus aucun innocent. Il doit se cacher : s'il frappe devant tout le monde, on le saura !
- **le détective** (un seul) : il reçoit un **arc** et **une flèche qui revient toute seule** (4 secondes après le
  tir). Une flèche tue d'un coup. **Attention** : s'il tue un innocent, **il meurt avec lui** et son arc tombe par
  terre.
- **les innocents** : tous les autres. Ils doivent **survivre** et ouvrir l'œil. Ils ramassent l'**or** qui apparaît
  un peu partout (il suffit de marcher dessus) : **10 lingots = un arc** (avec la même règle que le détective).

Comment ça se passe :
- **Rejoindre** : au salon, boussole → Meurtre au QG (ou `/qg rejoindre meurtre`). À partir de trois, la partie
  démarre après le compte à rebours. Tout le monde porte **la même tenue grise** et **les pseudos ne s'affichent pas**
  au-dessus des têtes : on se reconnaît à son skin… et à sa façon de se comporter.
- **Le départ** : 10 secondes pour se disperser (« Les armes arrivent dans… » en haut de l'écran), puis le meurtrier
  et le détective reçoivent leur arme.
- **Mourir** : un corps reste allongé par terre, là où tu es tombé (sans nom). Tu deviens **spectateur invisible** :
  tu regardes la fin depuis cet endroit. **Les vivants ne te voient pas et ne t'entendent pas** : ni au vocal, ni dans
  le chat, ni avec `/g` (les morts parlent entre eux). Pas de `/msg` entre un mort et un vivant. Le titre te dit qui
  t'a tué. Dès que la partie est finie, tout le monde se reparle normalement.
- **L'arc du détective au sol** : quand le détective meurt (ou se déconnecte, même avant d'avoir reçu son arc), son
  arc tombe, **brille** et un rayon de
  lumière monte au-dessus ; tout le monde est prévenu. **Un innocent** qui marche dessus le ramasse (le meurtrier, non).
- **Le temps** : 5 minutes (un peu plus quand vous êtes nombreux), affiché dans la barre en haut. **Pendant la dernière
  minute**, le meurtrier reçoit une **boussole** qui montre l'innocent le plus proche (la barre passe au rouge pour
  prévenir tout le monde).
- **Gagner** : les **innocents** (et le détective) gagnent si le meurtrier meurt, s'il quitte la partie, ou s'ils
  tiennent **jusqu'à la fin du temps**. Le **meurtrier** gagne s'il ne reste plus un seul innocent en vie.
- **Le tableau à droite** : ton rôle, les innocents encore en vie, ton or, et où est l'arc du détective (« en main »,
  « au sol ! », « perdu »).
- **À la fin**, tout est révélé dans le chat : qui était le meurtrier, qui était le détective, **qui a tué qui** (et
  quand), la durée ; puis ton bilan (« Tu étais innocent · 4 lingots ramassés. ») et retour au salon.
- **Trois cartes**, au vote dans le menu :
  - **Le Manoir du QG** : un grand manoir, la nuit, au milieu d'un jardin. Une cave (cave à vin, chaufferie), un
    rez-de-chaussée (grand hall et son escalier d'honneur, bibliothèque, salle à manger, salle de bal, cuisine), un
    étage (chambres, salle de bain, bureau, salle de billard), un grenier par deux échelles, et dehors une fontaine,
    un labyrinthe de haies, une serre, un kiosque et un potager.
  - **Le Train de nuit** : un train de luxe arrêté une nuit de neige dans la petite gare du QG. Neuf voitures
    (locomotive, fourgon, voiture-restaurant, bar, voitures-lits, première classe, salon de jeux, voiture
    panoramique) ; le quai et la gare (guichets, café, bureau du chef de gare à l'étage) ; la plaine enneigée de
    l'autre côté (sapins, poste d'aiguillage, château d'eau) ; et **le toit du train**, par trois échelles.
  - **La Base secrète** : le QG caché sous la montagne. Deux niveaux de couloirs et de salles (salle de contrôle,
    laboratoire, salle des serveurs, dortoir, cantine, coffre-fort, salle radio, serre…), un hangar avec son
    véhicule, et au milieu l'atrium du réacteur avec ses passerelles.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion), c'est un abandon : tu sors de la
  partie et retrouves ta survie avec tes affaires. Si c'est le meurtrier qui part, les innocents gagnent.

### 🪩 Le Block Party (2 à 15 joueurs, trois cartes)

**Danse, et file sur la bonne couleur !** Tout le monde est sur une grande piste de carrés de couleur. La musique
joue… puis s'arrête d'un coup : une couleur s'affiche (en grand au milieu de l'écran, et un bloc de cette couleur
dans **toute ta barre d'objets**). Tu as quelques secondes (la barre en haut se vide) pour courir sur **un carré de
cette couleur**. Ensuite, **tous les autres carrés disparaissent** : si tu n'es pas sur la bonne couleur, tu tombes
et tu es éliminé (tu regardes la suite en spectateur). Le sol revient, la musique repart, et ainsi de suite.

- **Rejoindre** : au salon, boussole → Block Party (ou `/qg rejoindre blockparty`). Dès que vous êtes deux, la partie
  démarre après le compte à rebours. Seul, l'admin peut te lancer un **entraînement**.
- **On s'échauffe** : les deux premières manches, les carrés sont grands et tu as 6 secondes.
- **De plus en plus dur** : ensuite tu as 5 secondes, puis un peu moins à chaque manche, jusqu'à
  1,5 seconde. La piste change de **motif** à chaque manche (carrés, rayures, damier, cible, spirale, cœur, étoile,
  note de musique, le logo du QG…), en béton ou en laine, et vers la fin en **terre cuite**, aux couleurs qui se
  ressemblent : ouvre l'œil ! Un tic-tac de plus en plus rapide annonce la chute.
- **Les bonus** : de temps en temps, un objet qui tourne flotte au-dessus de la piste, sous une colonne de lumière
  (« ✦ Un bonus est apparu sur la piste ! ») ; **marche dessus** pour le ramasser :
  **Super saut** (10 s), **Vitesse** (10 s), **Double saut** (appuie deux fois sur Espace pour bondir, même en
  tombant !), **Gel** (les autres sont ralentis 4 s) et **Sursis** (à la prochaine chute, les carrés autour de toi
  tiennent 2 secondes de plus).
- **Pas de coups, pas de dégâts** : on ne peut pas se taper, et tomber ne fait pas mal.
- **Gagner** : le **dernier debout** gagne. Si plusieurs tiennent jusqu'à la **dernière manche** (la 25e), ils
  gagnent ensemble ; si les derniers tombent tous en même temps, ils gagnent ensemble aussi. À la fin, le ou les
  gagnants montent **sur la scène**, la piste passe **en or**, des feux d'artifice éclatent au-dessus de la salle,
  puis le **classement** (dans l'ordre où chacun est tombé), ton bilan (« Tu as tenu 12 manches et
  ramassé 2 bonus. Tu es tombé à la manche 13. »), retour au salon et une **revanche** proposée
  (**[Rejouer au Block Party]**).
- **Le tableau à droite** : la manche, les joueurs encore en jeu, le temps pour trouver la couleur, le motif, et
  tes manches tenues. Une fois tombé, plus de grand titre au milieu de l'écran (il te cacherait la piste) : la
  couleur et le nombre de joueurs debout s'écrivent juste au-dessus de ta barre.
- **Le son** : la musique, le tic-tac et le « disque qui s'arrête » passent par le volume **Juke-box/Blocs
  musicaux** (Options → Musique et sons). Si tu ne les entends pas, monte ce volume.
- **Trois cartes**, au vote dans le menu :
  - **La Boîte de nuit du QG** : une piste lumineuse au milieu des danseurs, la scène du DJ et ses enceintes, des
    gradins où danse la foule, une boule à facettes et des lumières qui changent de couleur en rythme.
  - **La Fête foraine** : à la tombée de la nuit, sur une place pavée au milieu des stands, d'une grande roue, d'un
    manège, d'un chapiteau, d'une piscine à balles et du kiosque du DJ, sous les guirlandes.
  - **La Plage au coucher du soleil** : une piste sur un ponton au-dessus de la mer, la scène du DJ et son soleil de
    lumières, une paillote, des palmiers et des parasols, un phare et un voilier au loin.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion), c'est un abandon : tu retrouves ta
  survie avec tes affaires. S'il ne reste qu'un joueur, il gagne.

### 🛢️ Le Cache-cache déguisé (4 à 15 joueurs, trois cartes)

**Deviens un tonneau, une citrouille ou une enclume… et ne bouge plus !** Au début, un joueur est **chercheur** (deux
à partir de 9 joueurs) ; les autres sont **cacheurs**. Le chercheur attend **40 secondes** dans une salle fermée, les
yeux bandés, pendant que les cacheurs filent se cacher. Puis la **chasse** dure **6 minutes**.

- **Rejoindre** : au salon, boussole → Cache-cache déguisé (ou `/qg rejoindre cachecache`). Dès que vous êtes
  quatre, la partie démarre après le compte à rebours. Seul, l'admin peut te lancer une **visite** de la carte pour
  essayer les déguisements.
- **Cacheur** : tu es **invisible**, sans pseudo au-dessus de la tête, et un bloc te suit partout : ton
  **déguisement**. Un menu s'ouvre à l'arrivée pour le choisir parmi les objets de la carte (il dit combien il y en a
  dans le décor, plus il y en a, mieux on se fond, et les bonnes cachettes de chacun) ; pendant les 40 secondes,
  **clic droit sur le bloc dans ta main** (case 9) pour en changer. Ensuite, on ne change plus. Touché, tu le vois
  tout de suite (« Touché ! », le nombre de coups qui restent, un son) ; une provocation s'affiche aussi à l'écran.
- **Devenir un vrai bloc** : mets-toi à côté d'objets pareils et **ne bouge plus pendant 4 secondes** (la barre
  d'expérience se remplit). Tu deviens **un vrai bloc, bien aligné** sur la grille, comme ceux du décor (« ■ Tu es
  un vrai bloc »). Il faut une case vide sur un sol plein : sur un tapis ou une dalle, ça ne marche pas (« Pas
  ici »). Au moindre pas, tu redeviens un bloc qui bouge (« Tu bouges… »). Ta **vie** montre les coups reçus.
- **Chercheur** : tu sors avec une **épée**, en tenue rouge. **Frappe tout ce qui te paraît louche** : un objet en
  trop, mal placé, qui bouge… Un cacheur touché redevient un bloc qui bouge et recule un peu ; **4 coups** et il est
  **trouvé**. Un cacheur trouvé **devient chercheur** à son tour.
- **Se défendre** : les cacheurs ont une **épée en bois** qui repousse un chercheur (sans lui faire de mal).
- **Provoquer** : clic droit avec la **corne** (case 2) : tu fais un bruit qui te trahit… mais rapporte
  **3 points**. Une fois toutes les 8 secondes, seulement pendant la chasse. Dans la **seconde moitié** de la chasse,
  chaque cacheur fait aussi un petit bruit tout seul de temps en temps (la barre en haut devient violette : « Les
  cacheurs font du bruit »).
- **Gagner** : s'il reste **au moins un cacheur jamais trouvé** à la fin du temps, **les cacheurs gagnent** ; si tout
  le monde est trouvé avant, **les chercheurs gagnent**. À la fin, tout le monde se montre et le récapitulatif dit le
  **meilleur chercheur**, la **plus longue cachette** (« Jusqu'au bout » pour ceux qui ont tenu toute la chasse), le
  **meilleur déguisement** avec son temps en vrai bloc, le **Sang-froid** (celui qu'un chercheur a frôlé le plus
  souvent sans le trouver) et qui a trouvé qui ; en cas d'égalité, tous les ex æquo sont cités. Puis ton bilan et tes
  points (le temps tenu caché, les provocations, les cacheurs trouvés) ; retour au salon et une **revanche** proposée
  (**[Rejouer au Cache-cache déguisé]**). Si l'admin arrête la partie avant la chasse, ou si tous les chercheurs
  (ou tous les cacheurs) s'en vont avant la chasse, la partie s'arrête et rien n'est compté. Si le chercheur s'en va
  alors qu'il reste au moins deux cacheurs, l'un d'eux le remplace (il attend dans la salle, comme lui).
- **Pas de vraie mort** : personne ne perd de vie pour de bon ; une chute te ramène où tu étais.
- **Le tableau à droite** : ton rôle, ton déguisement, si tu es un vrai bloc, le nombre de cacheurs et de chercheurs,
  le temps qui reste.
- **Trois cartes**, au vote dans le menu :
  - **Le Village du QG** : un village en fête, avec son marché plein de tonneaux, sa ferme et sa grange à foin, la
    forge, l'auberge à étage, le moulin et la mare.
  - **Le Manoir hanté** : un manoir à citrouilles une nuit d'Halloween : bibliothèque sur deux étages, cuisine, cave,
    chambres, grenier, et dehors le champ de citrouilles, le cimetière et sa crypte, la serre, la chapelle et un
    labyrinthe de haies.
  - **L'Entrepôt du QG** : un immense entrepôt : rayonnages de caisses avec leurs échelles, mezzanine, conteneurs,
    atelier, bureaux, salle de pause, stand de tir, et le quai de chargement avec ses camions.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion), c'est un abandon : tu retrouves ta
  survie avec tes affaires. Si tous les chercheurs partent, un cacheur devient chercheur à leur place (ou, s'il n'en
  reste qu'un, il gagne) ; si tous les cacheurs partent, les chercheurs gagnent.

### 🪶 Le Sky Wars (2 à 12 joueurs, trois cartes)

**Chacun sur son île, au-dessus du vide : le dernier debout gagne.** Une partie dure **10 minutes au plus**.

- **Rejoindre** : au salon, boussole → Sky Wars (ou `/qg rejoindre skywars`). Dès que vous êtes deux, la partie
  démarre après le compte à rebours. Seul, l'admin peut te lancer un **entraînement** (si tu tombes, tu reviens sur
  ton île ; pas de bordure, et rien n'est compté dans tes stats).
- **Le départ** : chacun attend dans une **cage de verre** (plancher, toit et montants à sa couleur), sur son île,
  elle-même peinte à sa couleur (toits, bannières, tapis). À la fin du compte à rebours, la cage vole en éclats :
  c'est parti !
- **Les coffres, c'est ton kit** : pas de kits à choisir, **tout le monde part à égalité**. Les **trois coffres de
  ton île** te donnent la même base que les autres : des blocs pour faire un pont, une arme et deux pièces d'armure
  (plus quelques petits bonus ; un arc vient toujours avec ses flèches). Chaque coffre porte un nom (« Coffre de
  l'île bleue », « Coffre du milieu », « Coffre du centre »). Les **îles du milieu** ont mieux (fer, arc, potions, perles de l'Ender…) et **l'île
  du centre** a le meilleur (diamant, enchantements, une ou deux pommes d'or) : quatre coffres dans la cour et un
  cinquième en hauteur.
- **Construire** : pose des blocs pour aller d'île en île. Tu ne peux casser **que les blocs posés par les joueurs**
  (pas les îles ; l'herbe et les fleurs se fauchent). Pas de TNT. Les seaux d'eau et de lave des coffres se vident et se reprennent comme d'habitude
  (mais pas dans un bloc de l'île, une dalle ou une barrière par exemple).
- **Les événements** (le tableau à droite et la barre en haut disent ce qui arrive et dans combien de temps) :
  - à **3:30**, **« Les coffres se remplissent ! »** : tous les coffres de la carte ont un nouveau butin (prévenu
    30 secondes avant ; les coffres pétillent de vert quelques secondes) ;
  - à **6:00**, **« La bordure rétrécit ! »** : en 2 minutes 30, elle se resserre autour de l'île du centre. Dehors,
    elle fait mal (un cœur par seconde) : rejoins le centre !
- **Pas de réapparition** : tomber dans le vide ou mourir, c'est fini, tu regardes la fin de la partie en
  spectateur. Si quelqu'un t'a frappé juste avant ta chute, c'est lui qui a l'élimination (« … a été poussé dans le
  vide (par …) »). À ta mort, tes objets tombent sur place.
- **Gagner** : le **dernier debout** gagne (barre dorée « Victoire de … ! » et feux d'artifice). Si plusieurs joueurs
  tiennent jusqu'au bout des 10 minutes, ils gagnent ensemble ; si les derniers tombent au même moment, ils gagnent
  ensemble aussi. Puis ton bilan (joueurs éliminés, coffres ouverts), retour au salon et une **revanche** proposée
  (**[Rejouer au Sky Wars]**).
- **Par deux** (si l'admin le règle) : deux coéquipiers sur la même île, la même couleur, et on ne peut pas se taper
  entre coéquipiers ; la **dernière équipe debout** gagne.
- **Le tableau à droite** : les joueurs (ou équipes) en vie, le prochain événement et son compte à rebours, tes
  éliminations, ton équipe, la carte.
- **Trois cartes**, au vote dans le menu :
  - **L'Archipel du QG** (12 îles) : des îles en fleurs avec leurs maisonnettes, des ruines sur les îles du milieu
    et, au centre, le petit QG fortifié.
  - **Les Îles volcaniques** (8 îles) : basalte, magma et obsidienne dans la lumière du soir, des cabanes en pierre
    noire, des arbres de basalte et, au centre, un volcan qui fume, entouré de colonnes (attention à la lave du
    cratère !).
  - **Le Royaume des glaces** (8 îles) : au crépuscule, neige, sapins, igloos, traîneaux et bonshommes de neige ;
    au centre, le château de glace, ses statues et son trône.
  Avec plus de joueurs que d'îles, c'est l'Archipel.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion), c'est un abandon : tu retrouves ta
  survie avec tes affaires (rien du Sky Wars ne passe en survie). S'il ne reste qu'un joueur, il gagne.

### 🎨 Dessine et devine (3 à 12 joueurs, trois salles)

**Chacun son tour dessine un mot au tableau ; les autres le devinent dans le chat.** Une partie dure **8 à 15
minutes** (chacun dessine une fois ; deux fois si vous êtes 5 ou moins).

- **Rejoindre** : au salon, boussole → Dessine et devine (ou `/qg rejoindre dessine`). Dès que vous êtes trois, la
  partie démarre après le compte à rebours. Seul, l'admin peut te lancer un **entraînement** (tu dessines ce que tu
  veux pendant 10 minutes, une idée t'est proposée, rien n'est compté).
- **À toi de dessiner** : tu montes sur l'estrade devant le **grand tableau blanc** et un menu te propose **trois
  mots** : **facile** (vert), **moyen** (jaune) ou **difficile** (rouge, il rapporte plus). Clique celui que tu
  veux, dans le menu ou dans le chat (les trois mots y sont aussi, cliquables) : 15 secondes ; sans choix, c'est le
  moyen. Tu as ensuite **80 secondes** pour le faire deviner.
- **Tes outils** (dans ta barre) :
  - le **pinceau** (la teinture de ta couleur) : vise le tableau et **garde le clic droit** pour peindre, même de
    loin ; les traits sont continus ; **ligne droite** : accroupis-toi, clique au début de la ligne, vise la fin et
    clique encore (toujours accroupi) ; tu te relèves avant le 2e clic ? la ligne est annulée ;
  - la **taille** (boule de slime) : 1, 3 ou 5 cases ;
  - le **pot de peinture** : remplit une zone de ta couleur ;
  - la **gomme** : efface (à la taille du pinceau) ;
  - la **palette** : les 16 couleurs (ou **accroupis-toi et tourne la molette** avec le pinceau en main) ;
  - **annuler** (flèche) : défait le dernier trait ; **tout effacer** (barrière) : deux clics ;
  - les **réactions** (livre) : « Oui ! », « Tu chauffes ! », « C'est un animal »… ; et ton **mot** (étiquette),
    pour le relire.
  Tu ne peux **rien écrire** pendant ton tour (le choix du mot compris), sauf de petites réactions sans lettre
  (« ?! », « :) », « <3 ») ; au micro, pendant ton tour, tu entends tout le monde mais personne ne t'entend.
- **Deviner** : assis sur les gradins, écris tes idées **dans le chat**. Les accents, les majuscules, les espaces et
  les pluriels ne comptent pas (« ÉPOUVANTAILS » = « épouvantail »). Si c'est le mot, **personne ne le voit** : les
  autres lisent seulement « ✔ Toi a trouvé ! ». Une seule lettre de travers ? « **presque !** », pour toi seul.
  Ceux qui ont trouvé parlent entre eux (les autres ne les lisent pas) ; au micro, ils entendent tout le monde sans
  être entendus de ceux qui cherchent. Un spectateur (`/qg regarder`) qui trouve le mot ne parle plus, lui aussi,
  qu'à ceux qui savent.
- **Les indices** : le nombre de lettres dès le début (`_ _ _ _ _ _`, en bas de l'écran et dans la barre du haut) ;
  à partir de la moitié du temps, des lettres se dévoilent une à une, en or, avec un petit carillon (jamais tout le
  mot).
- **Les points** : le **premier** qui trouve marque **10 points**, puis 8, 7, 6… (+2 pour un mot moyen, +4 pour un
  difficile). Le **dessinateur** marque **2 points par joueur qui trouve** (plus le même bonus). Si personne ne
  trouve, le mot est révélé à la fin du temps. Quand tout le monde a trouvé, on passe tout de suite au suivant.
- **Gagner** : le plus de points à la fin. **Podium** pour les trois premiers (or, fer, cuivre), un trophée et le
  nom du gagnant (ou « BRAVO ») au tableau, des feux d'artifice, le classement complet dans le chat, ton bilan (mots trouvés, points, place), puis retour au salon et une
  revanche (**[Rejouer au Dessine et devine]**).
- **Le tableau à droite** : le classement en direct, le dessin en cours (2/6) et qui dessine ; pendant un dessin, il
  se fait tout petit (les cinq premiers, et toi) pour ne pas cacher le tableau ; la barre en haut, le mot à trouver
  et le temps qui reste.
- **Trois salles**, au vote dans le menu :
  - **L'Atelier du QG** : un atelier d'artiste sous une grande verrière, chevalets et pots de peinture, gradins en
    bois autour de la toile géante.
  - **Le Cinéma du QG** : fauteuils rouges, rideaux de velours, plafond étoilé : le grand écran devient le tableau.
  - **La Salle de classe** : un amphi lumineux, des pupitres en gradins et le grand tableau du professeur.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion) : tu retrouves ta survie avec tes
  affaires (aucun outil de dessin ne passe en survie). Si le dessinateur part, on passe au suivant ; s'il ne reste
  qu'un joueur, la partie s'arrête. Ce que tu écris pendant la partie reste dans la partie : le chat de la survie ne
  voit ni les propositions ni le mot.

### 🚩 Capture du drapeau (4 à 16 joueurs, trois cartes)

**Rouges contre Bleus : vole le drapeau ennemi et ramène-le chez toi, sans te faire voler le tien.** Une partie dure
**12 minutes** au plus ; la **première équipe à 3 captures** gagne tout de suite.

- **Rejoindre** : au salon, boussole → Capture du drapeau (ou `/qg rejoindre drapeau`). Dès que vous êtes deux, la
  partie démarre après le compte à rebours (à deux, c'est un duel ; c'est mieux à partir de quatre). Les équipes
  sont faites toutes seules, à parts égales (une de plus au plus). Seul, l'admin peut te lancer un **entraînement**
  (tu visites la carte et tu t'entraînes à voler le drapeau Bleu, rien n'est compté).
- **Les drapeaux** : chaque base a son drapeau, une bannière posée sur un **socle** (une petite estrade où l'on monte
  à pied, un pilier de verre de sa couleur et une balise : le rayon se voit de loin ; il devient **blanc** quand le
  drapeau n'est pas chez lui). Pour voler le drapeau ennemi, **touche-le** (monte sur l'estrade). Tu le portes alors **sur la
  tête** : tu **brilles** (tout le monde te voit à travers les murs), tu vas **un peu moins vite** (l'Éclaireur aussi : il
  perd sa vitesse tant qu'il porte le drapeau) et tu te soignes mal ; une barre en haut te rappelle ce que tu dois faire. Ramène-le à **ton socle** : **un point**, mais **seulement si ton propre drapeau est à sa place** (« Ton drapeau
  n'est pas à sa place : récupère-le d'abord ! »).
- **Le porteur tué lâche le drapeau** au sol (il tourne, brille, fait une colonne d'étincelles et dit « retour à sa
  base dans 18 s »). Un **défenseur** qui le touche le
  **renvoie à sa base** ; un **attaquant** le **reprend** ; personne ? il revient **tout seul** au bout de 25 secondes.
  Tombé dans le vide ou dans la lave avec le drapeau : il rentre tout de suite chez lui.
- **La boussole du drapeau** (case 9) montre le drapeau qui compte : **le tien** s'il est volé ou tombé, sinon celui de
  l'ennemi. La barre du haut dit le score et prévient (« Ton drapeau est volé ! Porté par … », « Ton drapeau est au
  sol ! Touche-le avant 18 s », « Léa a le drapeau ennemi : escorte-le ! »).
- **Mourir** : tu regardes la partie pendant **5 secondes** (8 si tu portais le drapeau), puis tu réapparais dans ta
  base avec ton équipement, protégé 3 secondes. Pas de coup entre coéquipiers ; personne ne se bat dans les zones de
  départ, **sauf contre le porteur d'un drapeau** : il n'est protégé nulle part (pas question d'aller s'y cacher avec).
- **Les classes** (l'**étoile**, clic droit ; le menu s'ouvre tout seul pendant le compte à rebours, et ta classe
  est gardée pour la partie suivante) : **Guerrier** (épée en fer, casque et jambières en fer, plastron de cuir à la
  couleur de l'équipe, renforcé : il défend et escorte),
  **Archer** (arc, 24 flèches, épée en pierre : il arrête le porteur de loin), **Éclaireur** (rapide, peu d'armure :
  il court voler le drapeau), **Constructeur** (48 blocs de laine, hache, cisailles : il bouche les passages et bâtit
  des murs). Dans ta base, ta nouvelle classe compte tout de suite ; ailleurs, à ta prochaine réapparition.
- **Les blocs** : tu ne peux **casser que les blocs posés par les joueurs** (la carte ne se casse pas). On ne pose
  rien **autour d'un drapeau** (on ne l'enferme pas, et rien au-dessus non plus : son rayon doit se voir) ni dans les
  zones de départ.
- **Gagner** : 3 captures, ou l'équipe qui mène à la fin du temps. À égalité, **mort subite** (3 minutes au plus) :
  la prochaine capture gagne ; toujours rien ? égalité. À la fin, « **Les meilleurs de la partie** » (meilleur
  porteur, défenseur, combattant), ton bilan (« Tu as ramené 2 drapeaux, renvoyé 1 fois ton drapeau chez toi et
  éliminé 3 joueurs. »), des feux d'artifice, puis retour au salon et une revanche (**[Rejouer]**).
- **Si quelqu'un part**, les équipes se rééquilibrent toutes seules (« X passe dans l'équipe Bleue pour
  équilibrer. ») ; le drapeau qu'il portait rentre chez lui. S'il ne reste qu'une équipe, elle gagne.
- **Le tableau à droite** : le score et l'état de chaque drapeau (⚑ à sa place, volé, au sol), ta classe, tes
  captures, retours et éliminations, la carte.
- **Trois cartes**, au vote dans le menu :
  - **Les Deux Forts** : deux châteaux face à face, une rivière, trois ponts et la forêt au milieu.
  - **La Ville du QG** : une avenue, des ruelles, des toits reliés et un métro, au coucher du soleil.
  - **Le Canyon** : des mesas rouges, des ponts de corde au-dessus du ravin et une rivière tout au fond (seule l'eau
    amortit une chute !).
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion) : tu retrouves ta survie avec tes
  affaires (rien du jeu, ni bannière ni épée, ne passe en survie).

### 🏰 Défense du QG (1 à 8 joueurs, trois cartes)

**Tous ensemble contre des vagues de monstres : tenez le QG jusqu'à la dernière vague.** Pas de camp, pas de
traître : on gagne ou on perd ensemble. Une partie normale compte **15 vagues** (l'admin peut changer ce nombre, ou
lancer une partie **sans fin** où l'on bat son record).

- **Rejoindre** : au salon, boussole → Défense du QG (ou `/qg rejoindre defense`). On peut jouer **seul** ou jusqu'à
  huit ; plus vous êtes nombreux, plus il y a de monstres (et plus ils sont pressés), mais le cœur a aussi plus de
  vie. Les **deux premières vagues sont douces** (peu de monstres, une seule entrée attaquée à la première, deux à la
  deuxième, planches arrachées lentement) : le temps d'apprendre.
- **Le QG** : vous commencez dans la salle du **cœur du QG** (une balise). Les monstres sortent de leurs antres,
  dehors, et viennent **arracher une à une les planches des barricades** (portes et fenêtres). Pour **reclouer**,
  **accroupis-toi tout près** de la barricade (une planche toutes les ¾ de seconde) ou fais **clic droit** dessus :
  chaque planche reclouée rapporte **10 pièces**. Une barricade sans planche, c'est une **brèche** : les monstres
  entrent. Tu ne peux pas sortir du QG (« Reste dans le QG : les monstres sont dehors ! »).
- **Le cœur du QG** : les monstres entrés s'en prennent à vous, sinon au cœur (les creepers s'y font sauter, sans
  rien casser). Chaque coup lui retire peu de vie (1 point au début, 3 au plus pour un costaud ou un boss) ; sa vie est
  affichée au-dessus de lui et dans la barre du haut, et il reprend un peu de vie à chaque répit. **Cœur détruit =
  partie perdue.**
- **Les pièces** : **5** par coup donné à un monstre, une **prime** quand tu l'abats (plus pour les gros), **10** par
  planche reclouée, **75** quand tu relèves un copain, et une prime pour tout le monde à la fin de chaque vague.
  Chacun a ses pièces (le tableau à droite les montre).
- **Entre deux vagues** (le répit, 20 secondes ; 25 avant la première) : le moment de passer à la **boutique** (elle
  reste ouverte pendant les vagues, si tu as le temps). Clic droit sur
  l'**émeraude** (case 9) ou sur le **Marchand du QG** : armes (épée en fer, en diamant, hache, arc et flèches),
  armures (mailles, fer, diamant), soins (pomme dorée, potion de soin à lancer, régénération, **trousse de secours** :
  à terre, tu te relèves tout seul au bout de 3 secondes), améliorations (Tranchant, Protection, Puissance) et, pour le
  QG : reclouer toutes les barricades d'un coup, soigner le cœur, ou appeler le **Golem du QG** (il se bat avec vous
  jusqu'à la fin de la vague suivante). Pressés ? Clic droit sur l'**horloge** (case 8) : quand tout le monde est
  **prêt**, la vague arrive tout de suite.
- **Les portes** : un petit panneau au-dessus de chaque porte fermée donne la salle, son prix et ce qu'elle apporte
  (« 🔒 l'Armurerie · 750 pièces »). Clic droit sur la porte pour l'ouvrir
  avec tes pièces : plus de place, mais aussi plus de barricades à tenir. L'**Armurerie** (ou la Forge, l'Arsenal)
  donne accès aux meilleures armes et armures, l'**Infirmerie** (ou la Maison du guérisseur) à la régénération, à la
  trousse et à un **coin des soins** où l'on reprend des forces, la **Réserve** (ou la Grange, le Hangar) à un **coffre
  de ravitaillement** (clic droit : une pomme dorée, une potion de soin et des flèches si tu as un arc, une fois par
  vague : celui pris pendant un répit compte pour la vague qui suit) et à des planches reclouées **deux fois plus
  vite**. Les fenêtres (barreaux au-dessus) et les portes (tapis
  rouge devant) se tiennent pareil.
- **À terre** : quand tu n'as plus de vie, tu tombes **à terre** (tu brilles, tu ne bouges presque plus, plus aucun monstre ne te
  frappe ; les autres voient « À terre ! » en rouge au-dessus de toi, même à travers les murs). Un copain **accroupi
  juste à côté de toi** te relève en 3 secondes. Personne ? Au bout de 30 secondes, tu es **hors jeu** : tu regardes
  la partie et tu reviens, avec toutes tes affaires, **à la fin de la vague**. **Seul**, tu te relèves tout seul au
  bout de 8 secondes, **une fois par vague** ; la deuxième chute de la vague, c'est perdu.
- **Les boss** : toutes les cinq vagues, un mini-boss (**la Brute** ou **le Bourreau**) ; à la dernière vague, **le Roi
  Squelette**. Il est annoncé 10 secondes à l'avance (« … arrive par … dans 10 s », colonne de fumée à son antre),
  puis **sort de son antre** et vient vers le QG comme les autres. Leur vie est dans une seconde barre en haut ; celui qui l'abat gagne une grosse
  prime, et chacun des autres 75 pièces.
- **Gagner, perdre** : la dernière vague repoussée, **le QG a tenu** ! Perdu si **plus personne n'est debout** ou si
  **le cœur est détruit**. À la fin : « **Les meilleurs de la partie** » (meilleur chasseur, menuisier, secouriste),
  ton bilan (« Tu as abattu 23 monstres, recloué 14 planches et relevé 2 copains. »), des feux d'artifice, puis retour
  au salon et une revanche (**[Rejouer]**).
- **Les monstres** : zombies, squelettes (ils tirent par les fenêtres !), araignées, creepers (ils explosent sans rien
  casser) et zombies costauds. Ils ne brûlent pas au soleil et ne laissent rien tomber.
- **Trois cartes**, au vote dans le menu :
  - **Le QG assiégé** : le grand hall du QG, ses ailes et sa cour fermée par un rempart ; les morts sortent des
    portes et des cryptes.
  - **Le Village du QG** : la place du village, la nuit ; les monstres arrivent par les rues, les champs et le
    cimetière.
  - **La Base enneigée** : une base de recherche dans la montagne ; les monstres sortent des grottes de glace.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion) : tu retrouves ta survie avec tes
  affaires (rien du jeu, ni épée ni pièce, ne passe en survie). Les autres continuent sans toi.

### 💀 Death Run (2 à 12 joueurs, trois parcours)

**Un piégeur contre tous les autres.** Les **coureurs** foncent sur un long parcours plein de pièges ; le
**piégeur**, dans sa cabine le long du parcours, les déclenche au bon moment. **Le premier arrivé au bout gagne** ;
si personne n'arrive (tout le monde est tombé, ou les 5 minutes sont passées), c'est **le piégeur qui gagne**.

- **Rejoindre** : au salon, boussole → Death Run (ou `/qg rejoindre deathrun`). Il faut être au moins deux.
  **Seul**, tu fais une **visite** du parcours : personne dans la cabine, les pièges partent tout seuls quand tu
  passes dessus, et si tu tombes tu repars du dernier endroit sûr (rien n'est compté).
- **Le piégeur** est tiré au sort (jamais celui de la partie d'avant, si possible) ; à partir de 10 joueurs, il y en a
  **deux**. Il longe sa cabine, au-dessus du parcours, et **clique le bouton** en face d'un piège quand un coureur
  passe dessus, ou fait **clic droit avec sa télécommande** (le levier rouge) en regardant le piège (5 blocs au plus).
  La vitre de la cabine descend jusqu'au plancher : colle-toi contre elle pour voir passer les coureurs. Chaque
  bouton porte une étiquette « numéro · nom du piège ». Le **voyant** de chaque piège (sur le pupitre et au mur, avec
  son numéro) dit où il en est : **vert** = prêt, **orange** = en marche, **rouge** = il se recharge, **gris** = déjà
  utilisé (quelques pièges ne servent qu'une fois). Les pièges se remettent en place tout seuls.
- **Les coureurs** partent ensemble quand la **herse** s'ouvre (les trois lampes au-dessus s'allument rouge, orange,
  jaune, puis tout passe au vert). Trappes, flèches, dalles qui cèdent, lames qui balancent, braseros, toiles
  d'araignée, éboulements, pistons, murs qui se referment, presses qui écrasent, jets de vapeur, sol glissant,
  bourrasques, stalactites… **Chaque piège se voit avant** : une bande de couleur au sol marque son début et sa fin,
  les braseros, le plafond percé (ce qui tombe), les lames garées au-dessus du mur sont là dès le départ. Et juste
  avant qu'il parte, **un cliquetis et un peu de fumée** te laissent une fraction de seconde. Le premier piège garde
  une **bande sûre le long du mur de gauche**. Chaque piège laisse toujours une chance : regarde le voyant au mur,
  attends ou fonce. À droite, « Avancée : N % » dit où tu en es du parcours. Un coureur qui meurt **regarde la
  suite** en spectateur, au-dessus du couloir : **clic gauche** sur un coureur pour le suivre, **Maj** pour le
  lâcher. (Le petit repère de couleur sur la barre d'expérience, c'est la barre de repérage de Minecraft : elle
  montre où sont les autres joueurs.)
- **La chasse** : les coureurs arrivés reçoivent une épée ; ils peuvent **monter l'escalier au fond de la salle
  d'arrivée** et entrer dans la cabine : **un seul coup d'épée attrape le piégeur** : il est éliminé et ses pièges
  s'arrêtent, la voie est libre pour les autres coureurs (« Piégeur attrapé ! », feux d'artifice). Quand **plus
  personne ne court** (tous arrivés ou tombés), les arrivés ont encore **20 secondes** pour l'attraper (barre
  « Chasse au piégeur »), puis la manche s'arrête. Quand ils sont **deux piégeurs**, il faut attraper les deux :
  tant que l'un tient encore la cabine, ses pièges marchent. Une fois arrivé, tu restes dans la salle d'arrivée (et
  la cabine, pour la chasse) : impossible de revenir dans le couloir.
- **Les manches et les points** : avec **4 joueurs ou moins**, chacun est piégeur une fois (une manche chacun) et on
  compte les points (si quelqu'un part avant son tour de piégeur, il y a une manche de moins). Coureur : **5** points pour le premier arrivé, 3 pour le deuxième, 2 pour le troisième, 1 pour
  les suivants. Piégeur : **1** point par coureur piégé, **3** de plus si personne n'arrive. Le plus de points gagne.
- **À la fin** : le gagnant, « meilleur piégeur » et « le plus rapide » (avec son temps), ton bilan, des feux
  d'artifice, puis retour au salon et une revanche (**[Rejouer]**). Ton meilleur temps sur chaque parcours est gardé.
- **Pas de triche** : pas de vol, de perle de l'Ender ni d'élytres, et on ne passe pas par-dessus les murs du
  parcours.
- **Trois parcours**, au vote dans le menu :
  - **Le Temple du QG** : des couloirs de grès et d'or, une crypte et un jardin, au cœur de la jungle.
  - **L'Usine du QG** : tapis, presses, pistons et vapeur, une chaufferie et un entrepôt de tonneaux.
  - **Le Château de glace** : une grotte gelée, un hall de quartz et un pont, stalactites et bourrasques, au
    coucher du soleil. Le sol est de neige et de pierre (seuls les pièges glissent).
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion) : tu retrouves ta survie avec tes
  affaires (rien du jeu ne passe en survie). Si le piégeur part, les pièges se déclenchent tout seuls.

### 🧱 Le Mur (2 à 15 joueurs, trois cartes)

**Des murs troués foncent sur le plateau.** Mets-toi dans un trou, dans la bonne position, sinon le mur te pousse
dans le vide (la piscine, la mer ou les nuages). **Le dernier debout gagne** ; si plusieurs tiennent jusqu'à la
dernière vague (20 en tout), ils gagnent ensemble.

- **Rejoindre** : au salon, boussole → Le Mur (ou `/qg rejoindre lemur`). Il faut être au moins deux. **Seul**, tu
  t'entraînes : les 17 formes arrivent une à une, toujours à la même vitesse ; si tu tombes, tu remontes sur le
  plateau et la même forme revient (trois essais, puis la suivante). Rien n'est compté.
- **Les trous** : un bonhomme, une porte, un cœur, une étoile, des lettres, le logo du QG, une niche, un tunnel, une
  haie… (le nom de la forme est écrit en grand au-dessus du mur). Avant que le mur arrive, les places sont **peintes
  au sol** en pointillés, et le tour de chaque trou a la même couleur : **vert** = reste debout, **jaune** =
  accroupis-toi (**Maj**) dans le trou, **bleu** = **saute** quand le mur passe (il y a une marche en bas du trou) :
  « **SAUTE !** » s'affiche au bon moment. La barre d'action te le dit aussi (« Reste debout dans le trou ! », « Pas
  de trou ici : trouve une place ! »).
- **Ça se corse** : les murs vont un peu plus vite à chaque vague ; à partir de la 6e vague, une vague sur deux a
  **une place de moins que de joueurs** ; à partir de la 5e, parfois **deux murs à la suite** ; à partir de la 7e, un mur peut
  arriver **d'un autre côté** (le titre te prévient : « Attention : il arrive par la porte bleue ! »). Les murs
  grondent en sortant de leur porte.
- **Se pousser** : un coup sur un autre joueur le **pousse** (sans dégâts). S'il tombe dans les 4 secondes, c'est
  compté pour toi (« … est tombé dans la piscine (par toi) »).
- **Les bonus** (de temps en temps, à partir de la 3e vague) : marche dessus pour les prendre. Le **Super saut**
  (patte de lapin) : **clic droit** pour bondir par-dessus le mur, une seule fois. Le **Sablier** : tous les murs
  ralentissent. Pas la peine de bondir jusqu'au décor (gradins, lampes…) pour t'y cacher : qui s'y pose est éliminé.
- **Éliminé** : tu regardes la fin en spectateur. Si les derniers tombent ensemble, poussés par le même mur, ils
  gagnent ensemble et remontent sur le plateau. À la fin : le gagnant, l'ordre des chutes, qui a passé le plus de
  murs, la vitesse atteinte, ton bilan (« Tu as passé 7 murs et poussé
  1 joueur dans le vide. »), des feux d'artifice, puis retour au salon et une revanche (**[Rejouer au Mur]**).
- **Trois cartes**, au vote dans le menu :
  - **Le Plateau télé** : le studio de l'émission du QG, ses gradins pleins de public, ses projecteurs et sa
    piscine en dessous.
  - **Le Quai des Docks** : un ponton au-dessus de la mer, entre les grues, les conteneurs et les bateaux, au coucher
    du soleil.
  - **Le Temple dans les nuages** : un temple de quartz et d'or qui flotte au-dessus d'une mer de nuages, avec ses
    îles autour.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion) : tu retrouves ta survie avec tes
  affaires (rien du jeu ne passe en survie).

### 🪶 Parkour et Dropper (1 à 15 joueurs, six cartes)

**Un seul jeu, deux façons de jouer** : la carte choisie au vote décide. Tout le monde part en même temps, chacun avec
son chrono (au centième de seconde). **Le premier arrivé gagne.** Personne ne se bouscule : pas de coups, pas de
collisions, et les autres sont transparents (ou cachés, si tu préfères).

- **Rejoindre** : au salon, boussole → Parkour et Dropper (ou `/qg rejoindre parkour`). **Seul**, tu joues contre
  ton record et celui du QG.
- **Le Parkour** : saute d'appui en appui jusqu'à l'arrivée. Tous les sauts se font au clavier (pas besoin d'être un
  pro), et il n'y a ni raccourci ni mur invisible : le parcours, c'est tout. Les **points de sauvegarde** (une plaque
  d'or entourée de bougies, au bord lumineux ; des étincelles montrent le suivant) se passent en marchant dessus
  (« ✔ Point 3/7 ») ; si tu tombes, tu repars du dernier. Vers la fin, quelques sauts « de pro » : un saut de quatre
  blocs avec de l'élan, un saut sous une poutre basse, une échelle à contourner. L'arrivée a une balise qu'on voit de
  loin et un podium.
- **Le Dropper** : saute dans le puits et **tombe jusqu'à l'eau sans rien toucher**. Cinq puits, du plus facile au
  plus dur, chacun avec ses obstacles (regarde en bas avant de sauter !). Si tu touches une poutre, une paroi ou n'importe quoi (« Touché ! »), tu recommences ce puits. Pas de mort,
  pas de dégâts : tu remontes simplement en haut.
- **Dans ta main** (dès le compte à rebours) : **Retour au point** (Parkour) ou **Recommencer le niveau** (Dropper), **Recommencer** (tout depuis
  le début, chrono à zéro) et **Cacher les autres / Montrer les autres**. Clic droit pour t'en servir.
- **La fin** : dès que le premier arrive, les autres ont **une minute** pour finir (compte à rebours des 10 dernières
  secondes). Sinon, la course s'arrête au temps limite (5 minutes au Parkour, 4 au Dropper). Puis le classement, ton
  bilan (« Tu es arrivé 2e en 1:23.45, avec 4 chutes. »), tes records, des feux d'artifice et une revanche
  (**[Rejouer]**). Seul, la fin est courte et tu peux tout de suite rejouer pour battre ton record.
- **Records** : ton meilleur temps et celui du QG, pour chaque carte, sont dans le tableau de droite. Un nouveau
  record est annoncé.
- **Six cartes**, au vote dans le menu :
  - Parkour : **Les Toits du QG** (toits, cheminées, échafaudage, antennes, la grue et la grande tour), **La Jungle**
    (champignons géants, troncs couchés, lianes, la cascade et le temple), **Le Volcan** (colonnes en spirale autour
    du cône, dalles pendues à des chaînes, jusqu'au bord du cratère).
  - Dropper : **La Tour du QG** (cinq puits dans les tours, jusqu'à la fontaine), **Le Puits de la mine** (poutres,
    rails et lanternes), **La Chute dans le ciel** (à travers les nuages et les îles, jusqu'au lac).
- **Partir** : `/qg quitter` ou `/survie` en pleine partie (ou une déconnexion) : tu retrouves ta survie avec tes
  affaires (rien du jeu ne passe en survie).

### 🧭 Manhunt (2 à 15 joueurs, un monde entier rien que pour la partie)

Le classique des vidéos : **les coureurs doivent tuer le dragon de l'End, les chasseurs doivent les attraper avant.**
Chaque partie a **son propre monde tout neuf** (la Surface, le Nether et l'End, avec le vrai dragon), supprimé à la fin :
rien ne passe dans ta survie, et ta survie n'est jamais touchée.

- **Rejoindre** : au salon, boussole → Manhunt (ou `/qg rejoindre manhunt`). Dans le menu, tu peux **te proposer comme
  coureur** ; sinon, le tirage au sort décide. **Un coureur**, **deux à partir de 6 joueurs**, les autres sont
  chasseurs. **Seul**, c'est un entraînement : personne ne te poursuit, va tuer le dragon à ton rythme.
- **Le départ** : tout le monde arrive au **Camp du QG**, construit dans le paysage choisi (une rose des vents au sol,
  un mât à drapeau et une **balise** dont le rayon se voit de loin : pratique pour revenir). Les coureurs partent tout
  de suite (« Fuis ! ») ; les chasseurs attendent **25 secondes** dans leur cage, aveuglés (« La cage s'ouvre dans… »),
  et les pseudos restent cachés tant que la cage est fermée. Dans la liste des joueurs (Tab), les coureurs sont en
  bleu clair et les chasseurs en rouge. Le monde est
  une vraie survie : tu casses du bois, tu fabriques tes outils, tu vas au Nether, tu trouves l'End.
- **La boussole des chasseurs** : elle montre **le coureur le plus proche**. S'il est passé dans une autre dimension,
  elle montre **le portail qu'il a pris** (« Il est passé par un portail ici »). Clic droit : ce qu'elle montre dans
  la barre du bas, en mots (« au nord-est, à environ 150 blocs, en dessous ») ; **accroupi + clic droit** : choisir le coureur à suivre (à partir de deux coureurs).
- **La mort** : comme en survie, tes affaires tombent là où tu meurs. Un chasseur **réapparaît** à son lit (clic droit sur un
  lit à la Surface : « Lit noté ») ou au camp, avec une nouvelle boussole. Un coureur a
  **une vie** (l'admin peut en donner plus) : mort, il devient spectateur et regarde la fin. Seuls les coureurs peuvent
  blesser le dragon.
- **La fin** : **le dragon meurt → les coureurs gagnent** (même si le coureur qui l'a tué est mort juste après). Tous
  les coureurs morts → les chasseurs gagnent. Au bout de **90 minutes**, le dragon encore en vie : les chasseurs
  gagnent. Les chasseurs sont prévenus quand un coureur entre dans le Nether ou dans l'End. À la fin : feux d'artifice, ton
  bilan (« Victoire ! Ta partie (chasseur) : 1 mort, 2 coureurs tués », le temps de course du coureur, le meilleur
  chasseur) et une revanche (**[Rejouer]**).
- **Une seule partie de Manhunt à la fois** (chacune a un monde entier : le serveur ne peut pas en porter beaucoup) :
  si une partie tourne, attends la fin ou va jouer à autre chose.
- **Déconnecté ?** Ta place est **gardée deux minutes** : les autres voient « (déconnecté) » et la boussole montre
  l'endroit où tu étais. Reconnecte-toi : on te **ramène tout seul à ta place**, avec tes affaires de la partie (si tu
  bouges pendant le retour, tu restes en survie ; **[Reprendre ma partie]** ou `/minijeux` pour y retourner).
- **Cinq paysages de départ**, au vote dans le menu : **les Plaines**, **la Forêt**, **les Montagnes**, **le Grand
  Nord** (neige et glace) et **les Terres brûlées** (désert, savane, badlands).
- **Pas de radio d'équipe** : les chasseurs se parlent au vocal de proximité (ou au chat), comme dans la survie.
- **Partir** : `/qg quitter` ou `/survie` en pleine partie : tu retrouves ta survie avec tes affaires (rien du jeu ne
  passe en survie).

Ce sont les 12 jeux prévus. L'admin peut fermer les mini-jeux pour un moment : `/minijeux` te le dit.

## 10. Le Loup-Garou en temps réel (dans ta survie)

Le Loup-Garou de Thiercelieux, mais **en vrai, dans notre monde de survie** : le jour de Minecraft est le jour du
jeu, la nuit les loups vont vraiment chez leur proie. Tu continues ta survie pendant la partie (couper du bois,
miner, construire). Une partie dure **1 h à 1 h 30** (3 à 5 jours Minecraft), pour 6 ou 7 joueurs. Le plugin fait
le meneur : tout le monde joue. `/lg regles` redonne les règles en jeu.

**Avant la partie (une seule fois)**
1. Va **dans ta maison** et tape **`/maison`**, puis **devant ta porte** et tape **`/entree`** (c'est là que les
   visiteurs « frappent », et là que se dresse ta tombe si tu meurs dans le jeu). Chacun a sa maison, pas trop près
   des autres.
2. Quelqu'un pose la **mairie** (là où l'on vote) avec **`/mairie`**.
3. Quelqu'un crée la partie : **`/lg creer`** (il choisit le mode : simple, normal ou max). Les autres tapent
   **`/lg rejoindre`**, puis l'organisateur tape **`/lg lancer`**.

**Ta carte est secrète.** Au lever du soleil, chacun reçoit son rôle (un titre « Tu es… », que toi seul vois) et
**les objets de son rôle**, de vrais objets : les **Griffes du loup** (une épée rouge), la **longue-vue** de la
Voyante, le **bouclier** du Salvateur, les **potions** de la Sorcière, l'**arc** du Chasseur, le **cœur** de Cupidon…
On n'agit **jamais par une commande** : on va sur place et on se sert de son objet. **Cache-les** : si quelqu'un te
voit avec, il sait. Ces objets ne se jettent pas, ne se rangent pas dans un coffre, ne se perdent pas, et
disparaissent à la fin. Pendant la partie, les pseudos au-dessus des têtes, la barre de repérage et les joueurs sur la
carte web sont cachés : tu reconnais les autres à leur skin et à leur voix.

**Le jour** ☀ : tu vis ta survie et tu enquêtes. Au lever du soleil, on apprend qui est mort cette nuit. **Quand la
cloche sonne, va à la mairie** : on débat, puis on vote sur place (le menu s'ouvre tout seul, ou `/lg vote`, ou clic
droit sur une cloche). Seuls ceux qui sont à la mairie votent. Le plus désigné est éliminé et sa carte est retournée.
Le premier jour, on élit le Maire (sa voix compte double).

**La nuit** ☾ : **rentre dormir chez toi** (le lit ne fait pas passer la nuit pendant une partie). Les loups vont
jusqu'à leur proie et la frappent avec leurs griffes (aucun dégât : elle est « griffée »). Les rôles de nuit sortent
agir sur place. Rester dehors, c'est risqué.

**Les radios** 📻 : tout le monde reçoit la **radio du village**, un talkie-walkie normal (elle marche **le jour
seulement** : la nuit, le village dort) ; les loups ont en plus la **radio des loups**, un talkie-walkie **rouge**
(jour et nuit, seuls les loups l'entendent ; sans le pack LEQG, c'est un colorant rouge). Une radio dont l'écran est
allumé marche en ce moment ; éteinte, elle se tait (la radio du village la nuit). Tiens la
radio en main pour parler, comme le talkie-walkie ; ailleurs dans ton inventaire, tu écoutes. Attention : celui qui
parle dans sa radio s'entend aussi autour de lui. Les loups peuvent aussi s'écrire : un message qui commence par
**`#`** ne va qu'aux autres loups. **Pendant toute la partie**, le talkie-walkie normal, `!`, `/g`, `/msg` et les
groupes du vocal sont coupés pour les joueurs de la partie : on se parle de près, ou à la radio du jeu.

**Mort dans le jeu** ☠ : tu restes vivant dans Minecraft, tu **gardes tout**. Une tombe de décor se dresse devant ta
maison (« Ici repose… »). Tu continues ta survie, mais **invisible et muet pour les vivants de la partie** : tu vois
et entends les autres morts, et ils t'entendent (vocal et chat « [Au-delà] »). `/lg quitter` te rend ta survie
normale : les joueurs qui ne jouent pas te lisent et t'entendent de nouveau (proximité, `!`, `/g`, `/msg`), mais tu
restes invisible et muet pour les vivants de la partie jusqu'à la fin.

**Les vraies règles de survie continuent** : entre joueurs de la partie, les coups ne font rien (ni la lave ou le
feu posés par un autre, ni un cristal de l'End, ni le recul d'une charge de vent), mais les monstres, la lave et les
chutes restent réels (une vraie mort de survie ne compte pas dans le jeu : tombe GravesX habituelle).
Pas de mini-jeux pendant la partie, et on ne casse rien, ne pose rien et n'ouvre aucun coffre **chez un autre
joueur** de la partie (les portes, oui). La partie se joue dans une **zone** autour de la mairie (500 blocs en
général) : tu ne peux pas en sortir. Fair-play : pas d'appel Discord ni de partage d'écran pendant la partie.

**Qui gagne ?** Le village, quand le dernier loup est mort ; les loups, quand ils sont aussi nombreux que les autres
vivants ; deux amoureux de camps différents, s'ils restent seuls.

**Déconnexion, panne** : si tu te déconnectes, tu gardes ton rôle (les loups peuvent quand même te griffer chez toi,
et tu ne votes pas). Absent plus d'un jour Minecraft (20 minutes), tu « quittes le village ». Après un redémarrage du
serveur, la partie attend : l'organisateur (ou un admin) tape **`/lg reprendre`**. L'organisateur peut aussi faire
une pause (`/lg pause`) : la partie reprend alors au lever du soleil suivant.

| Commande | Effet |
|---|---|
| `/maison`, `/entree`, `/mairie` | Déclarer ta maison (dedans), ton entrée (devant la porte), la mairie |
| `/lg creer`, `/lg rejoindre`, `/lg lancer` | Créer, rejoindre, lancer une partie |
| `/lg role` | Revoir ta carte (en privé) |
| `/lg etat` | Où en est la partie (jour, phase, vivants) |
| `/lg vote`, `/lg choix` | Voter (à la mairie), rouvrir une décision (tir du Chasseur…) |
| `/lg quitter` | Quitter la partie (si tu es vivant, ta carte est retournée) |
| `/lg regles` | Les règles en jeu |

## 11. Commandes utiles

| Commande | Effet |
|---|---|
| `/minijeux` (ou `/qg minijeux`) | Partir au salon des mini-jeux (tes affaires de survie restent au chaud, § 9) |
| `/survie` (ou `/qg survie`) | Rentrer en survie avec toutes tes affaires |
| `/lg` | Le Loup-Garou en temps réel (§ 10) |
| `/hud` | Masquer ou réafficher le tableau à droite (aussi `/hud on`, `/hud off`) |
| `/couleur` | Qui est qui sur la barre de repérage ; `/couleur <couleur>` change la tienne |
| `/nouveautes` | Revoir ce qui a changé à la dernière mise à jour (après chaque mise à jour, un écran te le montre une fois à ta connexion : clique sur **OK** pour continuer à jouer ; c'est aussi posté dans #serveur-minecraft sur le Discord) |
| `/skins` | Le menu des skins : un clic, et ton skin change tout de suite (`/skin set <pseudo>` prend le skin d'un joueur Minecraft, `/skin clear` remet le tien) |
| `/g <message>` (ou `/global`, `/crier`) | Message à tout le serveur, comme un message qui commence par `!` |
| `/radio` (ou `/talkie`) | Le talkie-walkie : aide, `/radio on`, `/radio off`, `/radio freq 7`, `/radio menu` |
| `/msg <pseudo> <message>` | Message privé (lu aussi par un admin en mode écoute, § 12) |
| `/graves` | Tes tombes |
| `/discord` | Ton compte Discord : `/discord lier` (un code à taper sur le Discord du QG), `/discord delier` (§ 12 bis) |

## 12. Le règlement et la transparence

Lis le [règlement](REGLEMENT.md) avant de jouer. Ce qui est écouté ou gardé, en bref :
- **Le vocal n'est jamais enregistré.**
- Le chat écrit (messages privés `/msg` compris) est noté dans le **journal du serveur**, comme sur tout serveur
  Minecraft. Seul l'admin peut lire ce journal.
- Pour la modération, un admin peut **écouter le vocal et lire tout le chat**, même loin de toi (mode écoute,
  `/ecoute`), messages privés compris. Ce n'est pas caché : c'est écrit dans le règlement et rappelé à chaque
  connexion.

## 12 bis. Lier ton compte Discord, et tes stats

Sur le Discord du QG, le bot « le QG » peut te montrer **tes stats Minecraft** (`/stat`) et, le dimanche à 20 h, un
bilan drôle de la semaine. Pour qu'il sache qui tu es, lie ton compte (une fois) :
1. En jeu, tape **`/discord lier`** : tu reçois un code comme `K7M-Q2P` (clique dessus pour le copier). Il marche
   10 minutes, une seule fois. **Ne le donne à personne**, même pas à un admin : avec lui, quelqu'un d'autre se
   ferait passer pour toi.
2. Sur le Discord du QG, tape **`/minecraft lier code:K7MQ2P`** (avec ou sans le tiret).
3. En jeu, tu vois « ✔ Ton compte est lié à Discord : @ton_nom ». Si ce n'est pas ton nom Discord, clique sur
   **« Ce n'est pas moi → délier »**.

`/discord` seul te dit à quel compte tu es lié ; **`/discord delier`** (ou `/minecraft delier` sur Discord) délie.
Un admin peut aussi lier ou délier ton compte lui-même : tu en es prévenu en jeu (tout de suite, ou à ta prochaine
connexion) et par un message privé du bot.

**Ce qui est visible** :
- tes **stats générales** (temps de jeu, morts, blocs, distance, mobs tués, mini-jeux…) : par toi, et par tout le
  monde sur le Discord (`/stat` avec ton nom), lié ou pas ; tes chiffres peuvent aussi apparaître dans le bilan du
  dimanche (sous ton pseudo Minecraft si tu n'es pas lié) ;
- **jamais ta position ni ton inventaire** dans les stats ;
- pendant une partie de loup-garou, tes stats ne sont montrées qu'à toi (elles trahiraient ton rôle), et celles du
  loup-garou ne bougent qu'à la fin de la partie ;
- ce qui est compté au QG : le **nombre** de messages (jamais ce que tu écris), le nombre de messages radio et leur
  durée (jamais ce que tu dis), tes parties de mini-jeux et de loup-garou… **Rien sur le vocal de proximité, et il
  n'est jamais enregistré.** Personne ne voit ton écran.

Les stats de la survie et celles des mini-jeux sont **séparées** : la neige cassée au Spleef ou la laine posée au BedWars ne compte pas dans tes blocs
de survie.

## 13. Maintenance, avertissements, expulsions et bans

Ce que tu peux voir de la part de l'admin, toujours en français et avec la raison :
- **Maintenance** : quand l'admin travaille sur le serveur, il le ferme un moment. Tu le vois dans la liste des
  serveurs (« ⚒ En maintenance — retour dans 25 minutes », et « ⚒ Maintenance » en rouge à la place du nombre de
  joueurs). Si tu es en train de jouer, une annonce te prévient quelques secondes avant (barre rouge en haut de
  l'écran) : mets-toi à l'abri. L'admin peut aussi annoncer un compte à rebours plus long : la barre dit alors ce
  qui va se passer (« Maintenance du serveur dans 0:45 », « Maintenance et redémarrage du serveur dans … »). Si tu étais aux mini-jeux, tu rentres d'abord en survie avec toutes tes affaires ;
  une partie de Loup-Garou est mise en pause. En essayant d'entrer, tu vois « Le QG est en maintenance », la raison
  et l'heure de retour prévue (heure de Paris), ou « durée indéterminée ». Reviens plus tard, rien n'est perdu.
- **Avertissement** : un titre « Attention ! » au milieu de l'écran avec la raison, un son, et un message
  « ⚠ Avertissement » avec la raison et le numéro de l'avertissement. Si tu n'étais pas connecté, tu le vois à ta prochaine connexion.
- **Expulsion** : tu es déconnecté avec « Tu as été expulsé du QG », qui t'a expulsé et pourquoi. Tu peux revenir
  tout de suite.
- **Ban** : « Tu es banni du QG », la raison, la durée et le temps qu'il te reste (« Il te reste 2 jours et 3
  heures », « Fin du ban : jeudi 3 décembre à 14 h 30 »). Tu retrouves l'écran si tu essaies de revenir avant la fin ; ensuite tu
  peux revenir normalement. Un ban définitif le dit aussi.

Les autres joueurs lisent seulement « Bob a été expulsé du QG » ou « Bob a été banni du QG pour 3 jours », **sans la
raison**. L'admin garde un historique des sanctions (avertissements, expulsions, bans, mutes).

Autres écrans que tu peux croiser : « Tu n'es pas sur la liste des invités » (le serveur est privé : demande à
l'admin de t'ajouter), « Le QG est plein » (réessaie dans un moment), « Déconnecté pour inactivité » et « Connecté
ailleurs » (ton compte vient d'entrer depuis un autre jeu ouvert).
