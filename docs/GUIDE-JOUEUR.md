# 🎮 Guide du joueur — LEQG « La Brume »

## 1. Installer le jeu (une seule fois, ~5 minutes)

Il te faut **Minecraft Java Edition** (version **26.3**) et **un seul mod** : *Simple Voice Chat*, pour le vocal de
proximité et les talkie-walkies. Le reste du jeu est 100 % vanilla.

> ⚠️ Les versions Bedrock (console, téléphone, Windows « Bedrock ») ne peuvent pas rejoindre le serveur.

### Méthode facile (recommandée) : Modrinth App + pack LEQG
1. Installe **Modrinth App** : <https://modrinth.com/app> (gratuit, Windows / macOS / Linux) et connecte ton compte Microsoft.
2. Télécharge le pack **[LEQG-client.mrpack](../dist/LEQG-client.mrpack)** (sur GitHub : bouton « Download raw file »,
   ou le fichier partagé sur le Discord).
3. Dans Modrinth App : **+** (Créer une instance) → **Importer depuis un fichier** → choisis `LEQG-client.mrpack`.
   Le pack installe automatiquement Minecraft 26.3, Fabric et Simple Voice Chat.
4. Lance l'instance **LEQG** → Multijoueur → Ajouter un serveur → l'adresse donnée par l'admin.

(Ça marche aussi avec **Prism Launcher** : *Ajouter une instance → Importer → le fichier .mrpack*.)

### Méthode manuelle
1. Installe **Fabric** pour Minecraft 26.3 : <https://fabricmc.net/use/installer/>.
2. Télécharge **Simple Voice Chat** (version Fabric pour 26.3) : <https://modrinth.com/plugin/simple-voice-chat>.
3. Mets le fichier `.jar` dans le dossier `mods` de Minecraft (`%appdata%\.minecraft\mods` sous Windows).
4. Lance Minecraft avec le profil **Fabric 26.3**.

Les mods visuels ou de performance (Sodium, Iris…) sont autorisés en plus. Les mods de triche, non.

### Régler le vocal
- Touche **V** (par défaut) : ouvre le menu du vocal (micro, volume, test).
- Par défaut le micro est en **push-to-talk** : maintiens **Verr. Maj** pour parler. Tu peux passer en
  « activation vocale » dans le menu.
- Dans le jeu, on entend les gens **proches** (jusqu'à environ 48 blocs). Plus on est loin, moins on entend.
- Pas de micro ? Tu peux jouer quand même avec le chat écrit.

## 2. Le principe du jeu

Le monde est recouvert par **la Brume** : tu ne peux aller que dans les zones libérées. Au début, c'est un carré de
3 × 3 chunks autour du **Sanctuaire**, là où tu apparais. Au centre, sur son socle, il y a **le Cœur**.

1. **Clic droit sur le Cœur** : le menu montre l'**offrande** demandée (une liste d'objets). Tout le monde peut
   déposer et la progression est commune.
   - **Déposer** prend dans ton inventaire tout ce qui sert. Clique sur un objet de la liste pour ne déposer
     que celui-là. Il faut être à moins de 6 blocs du Cœur.
   - **Relancer** remplace les objets que personne n'a commencés (2 fois par offrande, double-clic pour
     confirmer). C'est utile si un objet est introuvable dans votre coin.
   - `/coeur` montre l'offrande de loin (lecture seule).
2. Une offrande remplie donne des **Lueurs ✦** à toute l'équipe.
3. **1 Lueur = 1 chunk (16 × 16 blocs) libéré.** Vous choisissez ensemble où agrandir le territoire :
   - `/brume` (ou le bouton du menu du Cœur) : la **carte de la Brume**. Le haut, c'est le nord. Clique sur une
     case jaune pour la libérer : son biome est indiqué avant.
   - `/lueur` : vise le morceau de Brume que tu regardes, puis clique sur « Libérer » pour confirmer.
4. Après quelques offrandes vient le **Rite** du chapitre, une offrande spéciale qui ne se relance pas. Il ouvre le
   chapitre suivant, et chaque offrande rapporte alors encore plus de Lueurs.

| Chapitre | Ce qui change |
|---|---|
| 1. L'Éveil | Survie de base autour du Sanctuaire |
| 2. La Forge | Bram le Forgeron arrive ; Orvin le marchand passe de temps en temps |
| 3. Les Profondeurs | On creuse : or, redstone, diamants… |
| 4. Les Terres Brûlées | **Le Nether s'ouvre** (avant, les portails ne s'allument pas) |
| 5. L'Œil | Le Sceau du Sanctuaire s'ouvre sur un portail de l'End : remplissez ses 12 cadres avec des yeux de l'Ender, puis **battez le Dragon** |

Quand le Dragon tombe, la Brume se dissipe pour de bon et vos noms sont gravés au Sanctuaire. 🐉

La barre en haut de l'écran et le tableau à droite montrent le chapitre, l'offrande en cours, les Lueurs et les
chunks libérés. `/hud` les masque ou les réaffiche.

### Les Gardiens (PNJ du Sanctuaire)
- **Elya l'Oracle** raconte l'histoire et donne des indices sur le chapitre en cours.
- **Sila l'Éclaireuse**, **Bram le Forgeron** (dès le chapitre 2) et Elya donnent des **quêtes** : chasse, minage,
  exploration, pêche, livraisons… Elles rapportent des Lueurs bonus. La progression est partagée par toute
  l'équipe (`/quetes`).
- **Orvin le marchand** passe certains matins à partir du chapitre 2 et repart le soir. Il vend ce qui manque
  dans votre coin (pousses d'arbres, sable, canne à sucre…).

**Clic droit** sur un Gardien pour lui parler : des choix cliquables apparaissent dans le chat (Parler, Quête,
Histoire…). Pour une quête de **livraison**, **accroupis-toi + clic droit** sur le Gardien pour lui remettre les
objets. Chez Orvin, choisis « Échanger » pour ouvrir sa boutique.

### Bonus à découvrir
- **Coffres de Brume** : en libérant des chunks, il arrive qu'un coffre apparaisse (des particules l'indiquent).
- **Pages perdues d'Aldric** : 10 pages du journal du dernier Éveillé, cachées dans ces coffres. Toutes les
  trouver rapporte une récompense.
- **Nuits de Brume** (dès le chapitre 2) : certaines nuits, les monstres sont plus coriaces, mais ils lâchent deux
  fois plus de butin et d'XP. Si l'équipe en a battu assez, l'aube apporte une récompense.
- **Tombes** : à ta mort, ton stuff et ton XP t'attendent dans une **tombe** à l'endroit où tu es tombé. Elle ne
  disparaît jamais : prends ton temps pour aller la chercher.

## 3. 📻 Le talkie-walkie

Il se fabrique à l'**établi** (la recette est aussi dans le livre de recettes) :

|   | | |
|---|---|---|
| | Paratonnerre | |
| Lingot de fer | Redstone | Lingot de fer |
| Lingot de fer | Lingot de cuivre | Lingot de fer |

- **Clic droit** : allumer / éteindre. **Accroupi + clic droit** : choisir la **fréquence** (1 à 99, avec des
  canaux tout prêts : 1 « Canal commun », 99 « Urgence »…).
- Pour **parler** à la radio, tiens le talkie-walkie **en main** et parle normalement.
- Tu **entends** la radio si tu as un talkie-walkie **allumé** sur la même fréquence dans ton inventaire,
  même à l'autre bout du monde (pas d'une dimension à l'autre).
- `/radio` (ou `/talkie`) : infos et réglages (`/radio freq 7`, `/radio on`, `/radio off`, `/radio menu`).

## 4. 💬 Le chat écrit

- Par défaut, ton message n'est lu que par les joueurs **proches**, à moins de 48 blocs (chat de proximité).
- Pour parler à **tout le monde** : commence ton message par `!` (ex. `!quelqu'un a du fer ?`) ou utilise `/g <message>`.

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
