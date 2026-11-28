# 🎮 Guide du joueur — LEQG « La Brume »

## 1. Installer le jeu (une seule fois, ~5 minutes)

Il te faut **Minecraft Java Edition** (version **26.3**) et **un seul mod** : *Simple Voice Chat*, pour le vocal de
proximité et les talkie-walkies. Le reste du jeu est 100 % vanilla.

> ⚠️ Les versions Bedrock (console, téléphone, Windows « Bedrock ») ne peuvent pas rejoindre le serveur.
>
> Il faut un vrai compte **Minecraft: Java Edition**. Le serveur est sur liste blanche : envoie ton pseudo exact à
> l'admin pour qu'il t'inscrive avant ta première connexion.

### Méthode facile (recommandée) : Modrinth App + pack LEQG
1. Installe **Modrinth App** : <https://modrinth.com/app> (gratuit, Windows / macOS / Linux) et connecte ton compte Microsoft.
2. Télécharge le pack **[LEQG-client.mrpack](../dist/LEQG-client.mrpack)** (sur GitHub : bouton « Download raw file »,
   ou le fichier partagé sur le Discord).
3. Dans Modrinth App : **+** (Créer une instance) → **Importer depuis un fichier** → choisis `LEQG-client.mrpack`.
   Le pack installe automatiquement Minecraft 26.3, Fabric et Simple Voice Chat.
4. Lance l'instance **LEQG** → Multijoueur → Nouveau serveur → l'adresse donnée par l'admin (avec le port s'il
   y en a un).

(Ça marche aussi avec **Prism Launcher** : *Ajouter une instance → Importer → le fichier .mrpack*.)

### Méthode manuelle
1. Installe **Fabric** pour Minecraft 26.3 : <https://fabricmc.net/use/installer/>.
2. Télécharge **Simple Voice Chat** (version Fabric pour 26.3, de préférence la 2.6.27 comme le serveur) :
   <https://modrinth.com/plugin/simple-voice-chat>.
3. Mets le fichier `.jar` dans le dossier `mods` de Minecraft (`%appdata%\.minecraft\mods` sous Windows).
4. Lance Minecraft avec le profil **Fabric 26.3**.

Les mods visuels ou de performance (Sodium, Iris…) sont autorisés en plus. Les mods de triche, non.

### Régler le vocal
- Touche **V** (par défaut) : ouvre le menu du vocal (micro, volume, test). La première fois, c'est un petit
  guide de configuration en français : clique sur « Suivant » pour choisir ton micro et le tester.
- Par défaut le micro est en **push-to-talk** : maintiens **Verr. Maj** pour parler. Tu peux passer en
  « activation vocale » dans le menu.
- Dans le jeu, on entend les gens **proches** (jusqu'à environ 48 blocs). Plus on est loin, moins on entend.
- Pas de micro ? Tu peux jouer quand même avec le chat écrit.
- Si tu te connectes sans le mod, le serveur te le rappelle une fois, environ 15 s après ton arrivée.

## 2. Le principe du jeu

Le monde est recouvert par **la Brume** : tu ne peux aller que dans les zones libérées. Au début, c'est un carré de
3 × 3 chunks autour du **Sanctuaire**, là où tu apparais. Au centre, sur son socle, il y a **le Cœur**.

1. **Clic droit sur le Cœur** : le menu montre l'**offrande** demandée (une liste d'objets). Tout le monde peut
   déposer et la progression est commune.
   - **Déposer** prend tout ce qui sert dans ton inventaire, et dans ta main secondaire seulement ce qui s'empile
     (torches, pain…) : jamais ton armure, ni un bouclier, un totem, un lit ou une boussole que tu tiens en main
     secondaire (le chat te le rappelle). Clique sur un objet de la liste pour ne déposer que celui-là, même s'il est
     dans ta main secondaire. Il faut être à moins de 6 blocs du Cœur.
   - Le Cœur ne prend **jamais** un objet **usé, enchanté ou renommé** : ta pioche préférée reste avec toi. Pour
     offrir un outil, il doit être neuf. Pour une ligne « au choix » (par exemple « Nourriture »), il garde aussi
     tes objets précieux (pommes dorées, carottes dorées, totem…) : ils ne partent que si l'offrande les demande
     nommément.
   - **Relancer** remplace les objets que personne n'a commencés (2 fois par offrande, double-clic pour
     confirmer). Les objets déjà entamés restent. C'est utile si un objet est introuvable dans votre coin (sable,
     canne à sucre, spéléothèmes…). Les deux premières offrandes de la partie n'en demandent pas.
   - `/coeur` montre l'offrande de loin (lecture seule).
2. Une offrande remplie donne des **Lueurs ✦** à toute l'équipe.
3. **1 Lueur = 1 chunk (16 × 16 blocs) libéré.** Vous choisissez ensemble où agrandir le territoire :
   - `/brume` (ou le bouton du menu du Cœur) : la **carte de la Brume**. Le haut, c'est le nord. Clique sur une
     case jaune, puis une seconde fois pour confirmer : son biome est indiqué avant.
   - `/lueur` : vise le morceau de Brume que tu regardes, puis clique sur « Libérer » pour confirmer.
4. Après quelques offrandes vient le **Rite** du chapitre, une offrande spéciale qui ne se relance pas, mais qui ne
   demande que des objets qu'on peut toujours obtenir. Il ouvre le chapitre suivant, et chaque offrande rapporte
   alors encore plus de Lueurs. Chaque Rite donne aussi des objets à **chaque joueur**, même absent (il les reçoit
   à sa prochaine connexion, quelques secondes après le message d'accueil, ou dès qu'il réapparaît s'il revient sur
   l'écran de mort). Un ami qui arrive en cours de partie reçoit, à sa toute première connexion, sa part des Rites
   déjà accomplis. Si ton inventaire est plein, le reste tombe à tes pieds : toi seul peux le ramasser, et il ne
   disparaît pas.

| Chapitre | Ce qui change |
|---|---|
| 1. L'Éveil | Survie de base autour du Sanctuaire |
| 2. La Forge | Bram le Forgeron arrive ; Orvin le marchand passe de temps en temps |
| 3. Les Profondeurs | On creuse : or, redstone, diamants… |
| 4. Les Terres Brûlées | **Le Nether s'ouvre** (avant, les portails ne s'allument pas) |
| 5. L'Œil | Le Sceau du Sanctuaire s'ouvre sur un portail de l'End : remplissez ses 12 cadres avec des yeux de l'Ender, puis **battez le Dragon** |

Pour le chapitre 5, il faut **12 yeux de l'Ender**, soit 12 perles de l'Ender et 6 bâtons de blaze. Pas besoin de
chercher un fort : le portail est au Sanctuaire. Les perles se trouvent sur les endermen (la nuit, ou dans la
forêt biscornue, la forêt bleue du Nether), en troc avec les Piglins, ou chez Orvin.

Quand le Dragon tombe, un feu d'artifice éclate autour des héros, la Brume se dissipe pour de bon et vos noms sont
gravés au Sanctuaire. 🐉 Après la victoire, le monde entier est à vous : la carte `/brume` montre tout Valbrume
libre, Orvin passe toujours, et les Gardiens proposent encore des quêtes pour l'XP, des objets et le classement
(plus de Lueurs : elles ne servent plus).

**Astuces**
- Pas de moutons dans le coin ? 4 ficelles (araignées) donnent 1 laine à l'établi.
- La Brume ne retient que les joueurs : les animaux et les monstres la traversent. Un cheval, un bateau ou un
  wagonnet s'arrête au bord, avec toi en selle, et un vol en élytres aussi.
- **Le Sanctuaire est un refuge** : les monstres n'y attaquent pas les joueurs, sauf si tu les frappes. Dehors, le
  danger est normal.

La barre en haut de l'écran et le tableau à droite montrent le chapitre, l'offrande en cours, les Lueurs et les
chunks libérés. `/hud` les masque ou les réaffiche. Juste après une remise à zéro par l'admin, en attendant le
redémarrage du serveur, ils disent seulement « Partie remise à zéro » et que la nouvelle aventure commence au
redémarrage.

### Les Gardiens (PNJ du Sanctuaire)
- **Elya l'Oracle** raconte l'histoire et donne des indices sur le chapitre en cours.
- **Sila l'Éclaireuse**, **Bram le Forgeron** (dès le chapitre 2) et Elya donnent des **quêtes** : chasse, minage,
  exploration, pêche, livraisons… Elles rapportent des Lueurs bonus (jusqu'à la victoire), de l'XP et parfois des
  objets. La progression est partagée par toute l'équipe (`/quetes`).
- **Orvin le marchand** passe certains matins à partir du chapitre 2 et repart le soir. Il vend ce qui manque
  dans votre coin (pousses d'arbres, sable, canne à sucre, cuir, éclats d'améthyste, spéléothèmes, blocs du
  Nether…) et achète vos surplus contre des émeraudes.

**Clic droit** sur un Gardien pour lui parler : des choix cliquables apparaissent dans le chat (Parler, Quête,
Histoire…). Pour une quête de **livraison**, **accroupis-toi + clic droit** sur le Gardien pour lui remettre les
objets. Un **clic droit sur Orvin** ouvre directement sa boutique (le choix « Échanger » du chat marche aussi, mais
seulement près de lui).

### Bonus à découvrir
- **Coffres de Brume** : en libérant des chunks, il arrive qu'un coffre apparaisse (des particules l'indiquent).
- **Pages perdues d'Aldric** : 10 pages du journal du dernier Éveillé, cachées dans ces coffres. Toutes les
  trouver rapporte une récompense.
- **Dormir** : il suffit qu'un tiers des joueurs présents dorment pour passer la nuit (un seul jusqu'à 3 joueurs,
  deux de 4 à 6).
- **Nuits de Brume** (dès le chapitre 2) : certaines nuits, les monstres sont plus coriaces, mais ils lâchent deux
  fois plus de butin et d'XP. Tout se décide à la tombée de la nuit, ou dès que quelqu'un se couche au crépuscule :
  impossible de dormir pour sauter ces nuits-là. Si l'équipe a abattu assez de monstres, l'aube apporte une
  récompense. Après la victoire, il n'y en a plus.
- **Tombes** : à ta mort, ton équipement et ton XP t'attendent dans une **tombe** à l'endroit où tu es tombé.
  Elle ne disparaît jamais : prends ton temps pour aller la chercher. Tu réapparais au Sanctuaire, ou à ton lit si
  tu as dormi dedans, avec une **boussole de la tombe** qui la montre. La boussole disparaît quand tu arrives à moins
  de 15 blocs de ta tombe : regarde autour de toi. Les coordonnées sont aussi dans le chat et dans `/graves`. Si une
  tombe occupe déjà l'endroit, la nouvelle se met juste au-dessus de la première (ou juste à côté s'il n'y a pas la
  place, dans un tunnel par exemple). Si tu t'es noyé, ta tombe remonte à la surface de l'eau ; si tu es mort en plein
  saut ou en l'air, elle reste là où tu es mort. Les messages des tombes suivent la langue de ton jeu. La tombe ne dit
  pas ce qui t'a tué : c'est le message de mort, dans le chat, qui le dit.

## 3. 📻 Le talkie-walkie

Il se fabrique à l'**établi**. La recette est aussi dans le livre de recettes, onglet Équipement, dès ta première
connexion :

|   | | |
|---|---|---|
| | Paratonnerre | |
| Lingot de fer | Poudre de redstone | Lingot de fer |
| Lingot de fer | Lingot de cuivre | Lingot de fer |

- **Clic droit** : allumer / éteindre. **Accroupi + clic droit** : choisir la **fréquence** (1 à 99, avec des
  canaux tout prêts : 1 « Canal commun », 99 « Urgence »…).
- Pour **parler** à la radio, tiens le talkie-walkie **en main** et parle normalement.
- Tu **entends** la radio si tu as un talkie-walkie **allumé** sur la même fréquence **sur toi** (inventaire,
  barre d'outils ou main secondaire), même à l'autre bout du monde (pas d'une dimension à l'autre). Rangé dans un
  coffre, une boîte de shulker, le coffre de l'Ender ou un sac, il ne capte rien.
- À ta mort, il part dans ta tombe et revient tel quel (allumé ou non, même fréquence). Le bouton « Déposer » du
  Cœur ne le prend jamais.
- `/radio` (ou `/talkie`) : infos et réglages (`/radio freq 7`, `/radio on`, `/radio off`, `/radio menu`).

## 4. 💬 Le chat écrit

- Par défaut, ton message n'est lu que par les joueurs **proches**, à moins de 48 blocs (chat de proximité).
- Pour parler à **tout le monde** : commence ton message par `!` (ex. `!quelqu'un a du fer ?`) ou utilise `/g <message>`.
- Laisse désactivée l'option « Tchat sécurisé » (Options... → Tchat... ; elle l'est par défaut) : si tu l'actives,
  les messages des joueurs proches s'affichent sans le nom de celui qui parle.

## 5. Commandes utiles

| Commande | Effet |
|---|---|
| `/brume` (ou `/carte`) | Carte de la Brume (libérer des chunks) |
| `/lueur` | Libérer le chunk de Brume que tu regardes |
| `/coeur` (ou `/offrande`) | Voir l'offrande en cours à distance |
| `/quetes` | Quêtes des Gardiens et progression |
| `/journal` | Le livre de l'histoire |
| `/classement` (ou `/top`) | Qui a le plus contribué |
| `/radio` (ou `/talkie`) | Talkie-walkie |
| `/g <message>` | Message à tout le serveur |
| `/hud` | Masquer / afficher la barre et le tableau |

Lis aussi le [règlement](REGLEMENT.md), notamment la partie sur la modération du vocal.
