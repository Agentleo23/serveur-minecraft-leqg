# 🎮 Guide du joueur — LEQG « La Brume »

## 1. Installer le jeu (une seule fois, ~5 minutes)

Il te faut **Minecraft Java Edition** (version **26.3**) et **un seul mod** : *Simple Voice Chat*, pour le vocal de
proximité et les talkie-walkies. Le reste du jeu est 100 % vanilla.

> ⚠️ Les versions Bedrock (console, téléphone, Windows « Bedrock ») ne peuvent pas rejoindre le serveur.

### Méthode facile (recommandée) : Modrinth App + pack LEQG
1. Installe **Modrinth App** : <https://modrinth.com/app> (gratuit, Windows / macOS / Linux) et connecte ton compte Microsoft.
2. Télécharge le pack **[LEQG-client.mrpack](../dist/LEQG-client.mrpack)** (bouton « Download raw file » sur GitHub).
3. Dans Modrinth App : **+** (Créer une instance) → **Importer depuis un fichier** → choisis `LEQG-client.mrpack`.
   Le pack installe automatiquement Minecraft 26.3, Fabric et Simple Voice Chat.
4. Lance l'instance **LEQG** → Multijoueur → Ajouter un serveur → l'adresse donnée par l'admin.

(Ça marche aussi avec **Prism Launcher** : *Ajouter une instance → Importer → le fichier .mrpack*.)

### Méthode manuelle
1. Installe **Fabric** pour Minecraft 26.3 : <https://fabricmc.net/use/installer/>.
2. Télécharge **Simple Voice Chat** (version Fabric pour 26.3) : <https://modrinth.com/plugin/simple-voice-chat>.
3. Mets le fichier `.jar` dans le dossier `mods` de Minecraft (`%appdata%\.minecraft\mods` sous Windows).
4. Lance Minecraft avec le profil **Fabric 26.3**.

### Régler le vocal
- Touche **V** (par défaut) : ouvre le menu du vocal (micro, volume, test).
- Par défaut le micro est en **push-to-talk** (maintiens **Caps Lock** pour parler) ; tu peux passer en
  « activation vocale » dans le menu.
- Dans le jeu, on entend les gens **proches** (≈ 48 blocs). Plus on est loin, moins on entend.

## 2. Le principe du jeu

Le monde est recouvert par **la Brume** : tu ne peux aller que dans les zones libérées. Au centre du **Sanctuaire**
(là où tu apparais), il y a **le Cœur**.

1. **Clic droit sur le Cœur** : tu vois l'**offrande** demandée (une liste d'objets). Tout le monde peut déposer,
   la progression est commune.
2. Une offrande remplie donne des **Lueurs ✦** à toute l'équipe.
3. **1 Lueur = 1 chunk (16×16 blocs) libéré.** Vous choisissez où agrandir le territoire :
   - `/brume` : la **carte de la Brume** (clic sur une case jaune pour la libérer, le biome est indiqué) ;
   - `/lueur` : libère le morceau de Brume que tu regardes.
4. Après quelques offrandes vient le **Rite** du chapitre. Il ouvre le chapitre suivant, et chaque offrande rapporte
   alors encore plus de Lueurs.

| Chapitre | Ce qui change |
|---|---|
| 1. L'Éveil | Survie de base autour du Sanctuaire |
| 2. La Forge | Bram le Forgeron arrive ; Orvin le marchand passe de temps en temps |
| 3. Les Profondeurs | On creuse : or, redstone, diamants… |
| 4. Les Terres Brûlées | **Le Nether s'ouvre** |
| 5. L'Œil | Le portail de l'End apparaît au Sanctuaire → **on va battre le Dragon** |

Quand le Dragon tombe, la Brume se dissipe pour de bon et vos noms sont gravés au Sanctuaire. 🐉

### Les Gardiens (PNJ du Sanctuaire)
- **Elya l'Oracle** raconte l'histoire et donne des indices.
- **Sila l'Éclaireuse** et **Bram le Forgeron** donnent des **quêtes** (chasse, exploration, livraisons…).
  Elles rapportent des Lueurs bonus. Ta progression de quête est partagée avec toute l'équipe (`/quetes`).
- **Orvin le marchand** passe certains matins. Il vend ce qui manque dans votre coin (pousses, sable, canne à sucre…).

### Bonus à découvrir
- **Coffres de Brume** : en libérant des chunks, il arrive qu'un coffre apparaisse (des particules l'indiquent).
- **Pages perdues d'Aldric** : 10 pages du journal du dernier Éveillé, cachées dans ces coffres.
- **Nuits de Brume** : certaines nuits, les monstres sont plus coriaces… mais lâchent deux fois plus de butin.
- À ta mort, ton stuff t'attend dans une **tombe** à l'endroit où tu es tombé (pas de rage !).

## 3. 📻 Le talkie-walkie

- Il se fabrique à l'établi (la recette est visible dans le livre de recettes).
- **Clic droit** : allumer / éteindre. **Accroupi + clic droit** : choisir la **fréquence** (1 à 99).
- Pour **parler** à la radio, tiens le talkie-walkie **en main** et parle normalement.
- Tu **entends** la radio si tu as un talkie-walkie **allumé** sur la même fréquence dans ton inventaire.
- `/radio` : infos et réglages (`/radio freq 7`, `/radio on`, `/radio off`).

## 4. 💬 Le chat écrit

- Par défaut, ton message n'est lu que par les joueurs **proches** (chat de proximité).
- Pour parler à **tout le monde** : commence ton message par `!` (ex. `!quelqu'un a du fer ?`) ou utilise `/g <message>`.

## 5. Commandes utiles

| Commande | Effet |
|---|---|
| `/brume` | Carte de la Brume (libérer des chunks) |
| `/lueur` | Libérer le chunk de Brume que tu regardes |
| `/coeur` | Voir l'offrande en cours à distance |
| `/quetes` | Quêtes en cours et progression |
| `/journal` | Livre de l'histoire |
| `/classement` | Qui a le plus contribué |
| `/radio` | Talkie-walkie |
| `/g <message>` | Message à tout le serveur |
| `/hud` | Masquer / afficher l'interface |

Lis aussi le [règlement](REGLEMENT.md) (notamment la partie sur la modération du vocal).
