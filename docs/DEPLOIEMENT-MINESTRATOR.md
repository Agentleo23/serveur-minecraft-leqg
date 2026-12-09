# 🛠️ Installer LEQG — Survie sur Minestrator, de la commande à la première soirée

Ce guide part de zéro : tu commandes le serveur, tu le prépares dans le panneau de Minestrator, tu crées le monde,
tes amis installent le jeu, et vous jouez. Compte **une heure environ** la première fois, plus **30 à 60 minutes** de
pré-génération du monde (§ 11), pendant lesquelles tu n'as rien à faire. Aucune connaissance technique n'est
nécessaire : tout se fait dans le navigateur, avec le panneau de Minestrator.

> ℹ️ Les noms des onglets et des boutons viennent de la documentation et du blog de Minestrator ; le libellé exact
> peut varier un peu dans ton panneau. Je décris toujours le but de l'étape pour que tu t'y retrouves.

> ### 🔁 Tu avais déjà installé La Brume sur ce serveur ?
>
> Garde le même serveur et le même abonnement : seuls le monde et le pack changent. Le monde de La Brume ne sert pas
> pour la survie : on en crée un neuf.
>
> 1. Facultatif, pour garder La Brume en souvenir : serveur allumé, tape `leqg save` puis `save-all` dans la
>    **Console**, puis fais un **snapshot** (une sauvegarde manuelle) dans l'onglet **Sauvegardes**.
> 2. **Arrête le serveur** (bouton **Arrêter**) et attends qu'il soit bien arrêté.
> 3. Onglet **Fichiers** : supprime le monde de La Brume, le dossier **`world`** (et `world_nether` ou
>    `world_the_end` s'ils existent). Si tu ne sais pas créer un dossier dans le panneau, fais plutôt le Plan B du
>    § 3 : vide `world` mais garde son dossier `datapacks`.
> 4. Dans `plugins/LEQG`, supprime les sept fichiers de La Brume : `brume.yml`, `chapitres.yml`, `coffres.yml`,
>    `evenements.yml`, `marchand.yml`, `pnj.yml` et `quetes.yml`. Garde tout le reste (`data.yml`, `config.yml`,
>    `chat.yml`, `voix.yml`, les dossiers `anciens` et `modeles`…). Supprime aussi l'ancien plugin,
>    `plugins/LEQG.jar` : le nouveau pack le remet.
> 5. Supprime le dossier **`plugins/GravesX/data`** : il contient les tombes de La Brume. Sinon, la liste des tombes
>    (`/graves`) les montrerait encore, à des coordonnées qui ne veulent plus rien dire dans le nouveau monde.
> 6. Reprends ce guide au **§ 3** et suis-le jusqu'au bout. Au § 4, si le panneau demande quoi faire des fichiers qui
>    existent déjà, choisis de les **remplacer**. Au § 5, Simple Voice Chat et GravesX sont déjà là : ajoute
>    seulement Chunky et squaremap. Refais le § 6 en entier : le nouveau pack remet `port=24454` dans le fichier du
>    vocal. Au § 7, remplace la ligne `motd` et vérifie les autres. La liste blanche et les ops sont gardés : au
>    § 10, vérifie seulement avec `whitelist list`.
>
> Au premier démarrage (§ 9), LEQG 2.2.1 s'occupe du reste :
> - il garde ton ancien `data.yml` dans `plugins/LEQG/data.yml.la-brume-<date>` et n'en reprend que les joueurs déjà
>   venus et les mutes (la progression de La Brume ne sert plus). La console l'écrit :
>   `Ancien data.yml de « La Brume » gardé dans data.yml.la-brume-…` ;
> - les fichiers de réglages que tu n'avais pas modifiés (`config.yml`, `chat.yml`, `voix.yml`) sont remplacés par
>   leur nouvelle version ; l'ancienne est gardée dans `plugins/LEQG/anciens/` ;
> - un fichier que tu avais modifié n'est jamais touché : `leqg diag` affiche alors un ⚠ « … version plus récente
>   (modèle : plugins/LEQG/modeles/…) » et finit par « 1 avertissement, aucune erreur. » au lieu de « Tout est en
>   ordre ✔ » (« 2 avertissements » si tu en avais modifié deux, et ainsi de suite). Un `chat.yml` modifié
>   garde aussi ses textes de La Brume (par exemple les messages d'arrivée et de départ). Pour prendre la nouvelle
>   version : supprime ce fichier (ou remplace-le par celui de `plugins/LEQG/modeles/`), tape `leqg reload`, puis
>   refais tes changements dedans.

---

## 0. Le résumé

| Question | Réponse |
|---|---|
| Qu'est-ce que j'achète ? | **Une MyBox 8 (8 Go de RAM)** chez [Minestrator](https://minestrator.com), payée au mois (13,99 € TTC par mois au 28/11/2026 : vérifie le prix affiché), sans engagement : l'abonnement se renouvelle chaque mois et s'annule à tout moment. Rien d'autre : les plugins, les datapacks, la carte web et le pack des joueurs sont gratuits. |
| Pourquoi 8 Go ? | Créer le terrain d'un monde avec des datapacks demande de la mémoire, surtout quand on explore loin et vite. Pour 5 ou 6 joueurs, 8 Go laissent de la marge ; 4 Go seraient trop justes. |
| On joue à quoi ? | Une survie Minecraft normale, entre potes, dans un monde plus beau et plein de choses à explorer. Les règles sont celles de Minecraft : PvP activé, phantoms, Nether et End ouverts dès le début. |
| Et les joueurs ? | Chaque joueur (toi compris) doit avoir **Minecraft: Java Edition** et installer le pack LEQG ([guide du joueur](GUIDE-JOUEUR.md)). |
| Allumé quand ? | **En permanence** : tes amis peuvent jouer quand ils veulent, même sans toi. Le prix ne change pas. |
| Combien de ports ? | Le port du jeu (donné par Minestrator) et **deux ports dédiés** : un pour le vocal, un pour la carte web. Minestrator en donne jusqu'à 5 par serveur (§ 6). Le vocal passe en UDP et la carte en TCP (deux façons d'échanger des données sur Internet) : un port dédié accepte les deux, tu n'as rien à choisir. |
| Sauvegardes ? | **Automatiques** : SmartBackup™ de Minestrator, incluse dans les MyBox (une par heure sur les dernières 24 h, puis de plus en plus espacées, sur 30 jours ; restauration en un clic). |
| Mises à jour de LEQG ? | À la main (2 minutes), seulement quand je publie une nouvelle version : voir le [§ 14](#14-mettre-à-jour-leqg). |

Ce que tu vas mettre sur le serveur :

| Quoi | Version | Fichier (lien direct) |
|---|---|---|
| Paper (le serveur Minecraft) | **26.3**, dernier build | onglet **Versions** du panneau (§ 2) |
| Java | **25** | **Paramètres** → **Hébergement** du panneau (§ 2) |
| Tectonic (datapack : grandes montagnes, falaises, vallées) | **3.0.29** | [`tectonic-datapack-3.0.29.zip`](https://cdn.modrinth.com/data/lWDHr9jE/versions/pxgiJaJp/tectonic-datapack-3.0.29.zip) (§ 3) |
| Dungeons and Taverns (datapack : donjons, tavernes et autres constructions) | **6.2.0** | [`Dungeons and Taverns v6.2.0.zip`](https://cdn.modrinth.com/data/tpehi7ww/versions/oEMI4EMf/Dungeons%20and%20Taverns%20v6.2.0.zip) (§ 3) |
| Towns and Towers (datapack : villages et avant-postes) | **26.3** | [`t_and_t-datapack-26.3.zip`](https://cdn.modrinth.com/data/DjLobEOy/versions/pQmAWlaS/t_and_t-datapack-26.3.zip) (§ 3) |
| Le pack LEQG : plugin LEQG 2.3.1 (édition Survie) + réglages du vocal, des tombes, de la carte et de la pré-génération + icône | dernier pack publié | [`leqg-server-pack.zip`](https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/leqg-server-pack.zip) (§ 4) |
| Simple Voice Chat (vocal de proximité) | **bukkit-2.6.27** (la même que le pack des joueurs) | [`voicechat-bukkit-2.6.27.jar`](https://cdn.modrinth.com/data/9eGKb6K1/versions/3Br8wxJY/voicechat-bukkit-2.6.27.jar) (§ 5) |
| GravesX (tombes) | **2026.4.9.3** | [`GravesX-2026.4.9.3.jar`](https://cdn.modrinth.com/data/vCFaodCy/versions/4n77mgrV/GravesX-2026.4.9.3.jar) (§ 5) |
| Chunky (pré-génération du monde) | **1.5.66** | [`Chunky-Paper-1.5.66.jar`](https://cdn.modrinth.com/data/fALzjamp/versions/RBuKjN4k/Chunky-Paper-1.5.66.jar) (§ 5) |
| squaremap (carte du monde dans le navigateur), version pour Paper 26.3 | **1.4.4** | [`squaremap-paper-mc26.3-1.4.4.jar`](https://cdn.modrinth.com/data/PFb7ZqK6/versions/YqUtyFYN/squaremap-paper-mc26.3-1.4.4.jar) (§ 5) |
| SkinsRestorer (changer de skin en jeu : `/skins`, `/skin`) | **15.12.6** | [`SkinsRestorer.jar`](https://cdn.modrinth.com/data/TsLS8Py5/versions/ziIzW16f/SkinsRestorer.jar) (§ 5) |

---

## 1. Commander le serveur

1. Va sur <https://minestrator.com>, ouvre les offres **MyBox** et choisis la **MyBox 8** (8 Go de RAM ; la MyBox
   classique, pas la MyBoxPerf, plus chère). N'ajoute pas d'option (IP dédiée, LiveMap) : elles ne servent pas ici
   (la carte web vient du plugin squaremap, gratuit).
2. Choisis une durée d'**un mois** et paie. Par carte ou PayPal, c'est un abonnement qui se renouvelle tout seul
   chaque mois : tu peux l'annuler à tout moment dans ton espace client (voir le § 16).
3. La MyBox est livrée tout de suite, et le panneau te propose d'y **créer un serveur** (bouton **Créer un
   serveur**) : choisis le jeu **Minecraft** (pas « Minecraft Bedrock »), la localisation **France** (Toulouse :
   moins de latence pour vous, et une sauvegarde par heure au lieu de toutes les 3 h à l'étranger), puis **Créer
   le serveur**.
4. **Donne les 8 Go à ce serveur.** Une MyBox est une réserve de RAM qu'on peut partager entre plusieurs serveurs :
   le tien doit tout avoir. Si l'assistant te demande la RAM, mets le maximum ; ensuite, vérifie-le dans le panneau
   de la MyBox (bouton **Réglages** du serveur : curseurs de la RAM et des cœurs au maximum, puis valide).
5. Clique sur **Gérer le serveur** : c'est le panneau du serveur, avec les onglets **Console**, **Fichiers**,
   **Versions**, **Accès**, **Sauvegardes** et **Paramètres** de la suite du guide.

> Ne prends pas la MyBoxFree (gratuite) : 4 Go seulement, arrêt après 4 h sans joueur, pas de SmartBackup.

---

## 2. Mettre Paper 26.3 et Java 25

1. Si le serveur est allumé, **arrête-le** (bouton **Arrêter**).
2. Onglet **Versions** : choisis **Paper** (Minestrator le met déjà par défaut), puis la version **26.3** (le build
   le plus récent proposé), puis **Changer de version** (pas « Réinstaller », qui efface tout). Si ton serveur est
   déjà en Paper 26.3, passe à l'étape 3. LEQG a été testé avec Paper 26.3 (builds 263 et 264).
3. Java : vérifie-le dans **Paramètres** → **Hébergement** → version de Java : il faut **Java 25** (Minecraft 26.3 ne
   démarre pas avec une version plus ancienne). S'il y a plusieurs Java 25, prends **Java 25 Performance**, celui
   que Minestrator conseille.
4. **Démarre le serveur une première fois** (bouton **Démarrer**) et regarde l'onglet **Console** : attends la
   ligne `Done (…)! For help, type "help"` (environ une minute). Cela crée les fichiers de base
   (`server.properties`, le dossier `plugins`…). Si la console parle d'**EULA** (« You need to agree to the
   EULA… »), accepte le CLUF de Minecraft si le panneau te le propose, ou mets `eula=true` dans `eula.txt` (onglet
   **Fichiers**), puis redémarre.
5. **Arrête le serveur** (bouton **Arrêter**) et attends qu'il soit bien arrêté.

---

## 3. Le monde : effacer le monde de test et mettre les datapacks

Le premier démarrage a créé un monde de test, vide, sans LEQG. Le vrai monde sera créé au § 9, avec trois
**datapacks** : de petits fichiers que Minecraft lit pour créer un monde plus beau, avec plus de choses à explorer.
Ils tournent sur le serveur : tes amis n'ont rien à installer de plus. Ils n'agissent que sur le terrain créé après
eux : ils doivent donc être en place **avant** que le monde soit créé, et c'est pour ça qu'on les met maintenant.

- **Tectonic** : le relief (grandes montagnes, falaises, vallées), avec les biomes habituels de Minecraft ;
- **Dungeons and Taverns** : des donjons, des tavernes et d'autres constructions à explorer ;
- **Towns and Towers** : de nouveaux villages et avant-postes.

Le Nether et l'End restent ceux de Minecraft.

1. Sur ton PC, télécharge ces **trois fichiers exacts** (liens directs de Modrinth) et **ne les décompresse pas** :
   - Tectonic **3.0.29** (datapack, 100 Ko) : <https://cdn.modrinth.com/data/lWDHr9jE/versions/pxgiJaJp/tectonic-datapack-3.0.29.zip>
     (page : <https://modrinth.com/datapack/tectonic/version/pxgiJaJp>)
   - Dungeons and Taverns **6.2.0** (22 Mo) : <https://cdn.modrinth.com/data/tpehi7ww/versions/oEMI4EMf/Dungeons%20and%20Taverns%20v6.2.0.zip>
     (page : <https://modrinth.com/datapack/dungeons-and-taverns/version/oEMI4EMf>)
   - Towns and Towers **26.3** (datapack, 3 Mo) : <https://cdn.modrinth.com/data/DjLobEOy/versions/pQmAWlaS/t_and_t-datapack-26.3.zip>
     (page : <https://modrinth.com/datapack/towns-and-towers/version/pQmAWlaS>)
2. Onglet **Fichiers** (le gestionnaire de fichiers, « WebSFTP ») : supprime le dossier **`world`** (coche-le puis
   **Supprimer**, ou clic droit → **Supprimer**). Avec Paper 26.3, c'est le seul dossier de monde : le Nether et
   l'End sont rangés dedans (si tu vois aussi `world_nether` ou `world_the_end`, supprime-les aussi). C'est sans
   risque : il n'y a encore rien dedans.
3. Toujours à la **racine** du serveur (le dossier où il y a `server.properties`), crée un nouveau dossier nommé
   exactement **`world`** (avec le bouton de création de dossier du gestionnaire de fichiers), ouvre-le, puis crée
   dedans un dossier nommé exactement **`datapacks`** (tout en minuscules).
4. Ouvre `world/datapacks` et envoie-y les trois fichiers `.zip` **tels quels** (bouton d'envoi / glisser-déposer) :
   sans les décompresser et sans les renommer (leur nom fixe l'ordre dans lequel le jeu les charge).
5. Vérifie que `world/datapacks` contient exactement ces trois fichiers :
   - `Dungeons and Taverns v6.2.0.zip`
   - `t_and_t-datapack-26.3.zip`
   - `tectonic-datapack-3.0.29.zip`
6. **Facultatif, conseillé : la graine du monde.** La graine est le code qui décide de la forme du monde. Sans rien
   faire, Minecraft en tire une au hasard (le point d'apparition peut alors tomber loin de tout village, voire sur
   une petite île). La graine testée avec ces trois datapacks, `leqg`, fait démarrer dans une savane, sur la terre
   ferme, avec un village à 150 blocs, une taverne à 220 blocs et la mer à 70 blocs. Pour la prendre : onglet
   **Fichiers** → `server.properties` → ouvre-le pour le modifier, trouve la ligne `level-seed=` et complète-la :
   ```
   level-seed=leqg
   ```
   Enregistre. Complète bien la ligne qui existe déjà, n'en ajoute pas une deuxième : Minecraft n'en lirait qu'une.
   Le § 9 vérifie que la graine a été prise. Aucune graine ne garantit un beau point d'apparition : si le début du
   monde ne vous plaît pas, tu peux le recommencer avant de jouer (§ 15, « Recommencer le monde »).

> Plan B, si tu ne trouves pas comment créer un dossier : à l'étape 2, ne supprime pas `world` ; ouvre-le et
> supprime tout ce qu'il contient **sauf** le dossier `datapacks` (le premier démarrage l'a créé, vide). Passe ensuite
> à l'étape 4.

> ⚠️ Une fois le monde créé (§ 9), ne touche plus à `world/datapacks` : retirer ou changer un datapack en cours de
> partie abîme le monde (le nouveau terrain ne raccorderait plus avec l'ancien).

---

## 4. Envoyer le pack LEQG

1. Sur ton PC, télécharge le pack :
   **<https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/leqg-server-pack.zip>**
   (fichier `leqg-server-pack.zip`, moins de 1 Mo).
2. Dans l'onglet **Fichiers**, à la **racine** du serveur (le dossier où il y a `server.properties`) : envoie
   `leqg-server-pack.zip` (bouton d'envoi / glisser-déposer).
3. Décompresse `leqg-server-pack.zip` dans **la racine** : clic droit sur le fichier (ou coche-le et regarde le
   menu en bas de la page) → **Décompresser** (ou **Extraire**), en gardant comme destination le dossier du zip.
   Valide.
4. Vérifie que tu as maintenant, **à la racine** :
   - `plugins/LEQG.jar`
   - `plugins/GravesX/config/aa-leqg.yml` (et `config.yml`, `language/fr-FR.yml`)
   - `plugins/voicechat/voicechat-server.properties` (et `translations.properties`)
   - `plugins/squaremap/config.yml` (la carte web)
   - `plugins/Chunky/config.yml` (la pré-génération)
   - `server-icon.png` et `leqg-pack.txt`

   Si tout est dans un sous-dossier (par exemple `leqg-server-pack/plugins/…`), c'est que la destination n'était pas
   la racine : déplace son contenu à la racine, ou supprime-le et recommence l'étape 3.
5. Supprime ensuite `leqg-server-pack.zip`, `leqg-sauvegarde.sh` et `leqg-restauration.sh` (ces deux scripts
   servent à l'hébergement Docker, pas ici).

> Plan B, si le panneau ne sait pas décompresser : décompresse le zip sur ton PC, puis envoie le dossier `plugins`
> et les fichiers `server-icon.png` et `leqg-pack.txt` à la racine du serveur.

---

## 5. Ajouter les plugins (vocal, tombes, pré-génération, carte, skins)

1. Télécharge ces **quatre fichiers exacts** sur ton PC (liens directs de Modrinth, le site officiel des plugins) :
   - Simple Voice Chat **2.6.27** : <https://cdn.modrinth.com/data/9eGKb6K1/versions/3Br8wxJY/voicechat-bukkit-2.6.27.jar>
     (page : <https://modrinth.com/plugin/simple-voice-chat/version/bukkit-2.6.27>)
   - GravesX **2026.4.9.3** : <https://cdn.modrinth.com/data/vCFaodCy/versions/4n77mgrV/GravesX-2026.4.9.3.jar>
     (page : <https://modrinth.com/plugin/gravesx/version/2026.4.9.3>)
   - Chunky **1.5.66** : <https://cdn.modrinth.com/data/fALzjamp/versions/RBuKjN4k/Chunky-Paper-1.5.66.jar>
     (page : <https://modrinth.com/plugin/chunky/version/RBuKjN4k>)
   - squaremap **1.4.4** pour Paper 26.3 : <https://cdn.modrinth.com/data/PFb7ZqK6/versions/YqUtyFYN/squaremap-paper-mc26.3-1.4.4.jar>
     (page : <https://modrinth.com/plugin/squaremap/version/YqUtyFYN>)
   - SkinsRestorer **15.12.6** (depuis la 2.3.1, pour changer de skin en jeu) :
     <https://cdn.modrinth.com/data/TsLS8Py5/versions/ziIzW16f/SkinsRestorer.jar>
     (page : <https://modrinth.com/plugin/skinsrestorer/version/ziIzW16f>)
2. Dans l'onglet **Fichiers**, ouvre le dossier **`plugins`** et envoie les cinq fichiers `.jar` à côté de
   `LEQG.jar`. Le dossier `plugins` contient alors : `LEQG.jar`, `voicechat-bukkit-2.6.27.jar`,
   `GravesX-2026.4.9.3.jar`, `Chunky-Paper-1.5.66.jar`, `squaremap-paper-mc26.3-1.4.4.jar`, `SkinsRestorer.jar`
   (il crée son dossier `SkinsRestorer` au démarrage), les dossiers `GravesX`,
   `voicechat`, `squaremap` et `Chunky` (venus du pack), et aussi `bStats` et `spark`, créés par Paper au premier
   démarrage (laisse-les).

> N'installe pas ces plugins avec un installateur automatique du panneau : il pourrait prendre une autre version.
> Le vocal du serveur doit rester en **2.6.27**, comme le mod des joueurs, et squaremap doit être la version **pour
> Paper 26.3** (`paper-mc26.3` dans le nom du fichier).

---

## 6. Les deux ports dédiés : le vocal et la carte

Un **port**, c'est le numéro de la « porte » par laquelle on entre sur ton serveur. Le jeu a le sien ; le vocal de
proximité et la carte web ont chacun besoin d'un port à eux. Minestrator te donne pour ça des **ports dédiés**
(jusqu'à 5 par serveur) : onglet **Accès**, section **Ports dédiés**, où chaque port est marqué **libre** ou utilisé.

### Le port du vocal

1. Onglet **Accès**, section **Ports dédiés** : choisis un port marqué **libre** (un nombre, par exemple `25843` ;
   **pas** le port principal du serveur, celui du jeu). Tu peux lui mettre la description « Vocal » pour t'y
   retrouver.
2. Onglet **Fichiers** → `plugins/voicechat/voicechat-server.properties` → ouvre-le pour le modifier.
3. Change la ligne `port=24454` en `port=` suivi de ton port dédié, par exemple :
   ```
   port=25843
   ```
4. Ne touche à rien d'autre (laisse `bind_address=` et `voice_host=` vides). Enregistre.

### Le port de la carte web

5. Retourne dans l'onglet **Accès**, section **Ports dédiés** : choisis un **autre** port marqué libre (ni celui du
   jeu, ni celui du vocal), par exemple `25844`, avec la description « Carte ».
6. Onglet **Fichiers** → `plugins/squaremap/config.yml` → ouvre-le pour le modifier.
7. Trouve la ligne `port: 8080` (il n'y en a qu'une) et remplace seulement `8080` par ton port de carte, sans toucher
   aux espaces du début de la ligne. Par exemple :
   ```
       port: 25844
   ```
8. Ne touche à rien d'autre (laisse `bind: 0.0.0.0`). Enregistre.

Au premier démarrage, squaremap réécrit ce fichier en entier, sans les commentaires : c'est normal, ton port est
gardé.

---

## 7. Les réglages du serveur

Onglet **Fichiers** → `server.properties` (à la racine) → ouvre-le pour le modifier. Trouve chacune de ces lignes
et donne-lui **exactement** cette valeur (les autres lignes ne bougent pas ; **ne change surtout pas `server-port`
ni `server-ip`**, c'est Minestrator qui les gère) :

```
spawn-protection=0
white-list=true
enforce-whitelist=true
difficulty=normal
gamemode=survival
view-distance=8
simulation-distance=6
max-players=10
online-mode=true
enforce-secure-profile=true
pause-when-empty-seconds=-1
motd=§3≈ §b§lLEQG§r §8• §a§lSurvie§r §3≈\n§7Un monde immense à explorer, entre potes
```

- `spawn-protection=0` est **obligatoire** : sinon, Minecraft empêche les joueurs qui ne sont pas op de casser, de
  poser ou d'ouvrir quoi que ce soit à moins de 16 blocs du point d'apparition.
- `white-list=true` et `enforce-whitelist=true` : seuls les joueurs que tu inscris peuvent entrer (des robots
  cherchent en permanence les serveurs ouverts).
- `online-mode=true` (comptes Minecraft officiels seulement) et `enforce-secure-profile=true` (chat signé) sont
  normalement déjà réglés ainsi : ils sont dans la liste par sécurité.
- `pause-when-empty-seconds=-1` (normalement déjà réglé ainsi) : le serveur continue de tourner quand personne n'est
  connecté, ce qu'il faut pour la pré-génération du § 11.
- La ligne `motd` est le texte affiché dans la liste des serveurs (facultatif ; garde-la sur une seule ligne).
- Le PvP et les phantoms restent comme dans Minecraft (activés) : il n'y a rien à régler.

Enregistre. Si l'onglet **Paramètres** propose aussi ces réglages (en formulaire), mets-y les mêmes valeurs (pour
le `motd`, passe plutôt par le fichier). Le § 9 vérifie que tout est resté en place.

**Facultatif : le pack de ressources de Dungeons and Taverns.** Le fichier de Dungeons and Taverns sert aussi de pack
de ressources (des dessins et des textes que le jeu de chaque joueur télécharge) : chacun peut l'accepter ou le
refuser en arrivant. Il donne les dessins des clés de Dungeons and Taverns et une partie de ses noms en français.
Même avec lui, une partie de ses progrès s'affichent en anglais dans le chat (« … a accompli le défi [Networking] »,
par exemple) ; sans lui, tous ses progrès, ses clés et ses enchantements restent en anglais, et la première fois
qu'un joueur entre dans une de ses constructions, un titre en anglais (« Install DnT as a Resource Pack for extra
features! ») le lui propose. Pour l'activer, trouve ces trois lignes dans `server.properties` et donne-leur
exactement ces valeurs :

```
resource-pack=https://cdn.modrinth.com/data/tpehi7ww/versions/oEMI4EMf/Dungeons%20and%20Taverns%20v6.2.0.zip
resource-pack-sha1=43af1cfc269831bf1074b489b109d8096e94c210
require-resource-pack=false
```

En arrivant, chacun voit alors « Ce serveur recommande l'utilisation d'un pack de ressources personnalisé. » :
**Oui** le télécharge (22 Mo, une seule fois), **Non** marche aussi. Au démarrage, la console écrit
`resource-pack-id missing, using default of …` : c'est normal.

Le pack de ressources **LEQG** (le talkie-walkie en 3D, moins de 40 Ko), lui, ne se règle pas ici : le plugin LEQG
le propose tout seul à chaque joueur (`plugins/LEQG/config.yml`, `pack-de-ressources`), en plus de celui de
Dungeons and Taverns. Avec les deux, Minecraft ne pose qu'une question (celle de Dungeons and Taverns) et la
réponse vaut pour les deux packs.

---

## 8. Récapitulatif avant le grand démarrage

Avant le § 9, vérifie une dernière fois, dans l'onglet **Fichiers** :

- `world/datapacks` contient les trois datapacks, **pas décompressés** (§ 3), et rien d'autre dans `world` ;
- `plugins` contient `LEQG.jar` et les quatre plugins (§ 4 et § 5) ;
- ton port du vocal est dans `plugins/voicechat/voicechat-server.properties` et ton port de carte dans
  `plugins/squaremap/config.yml` (§ 6) ;
- `server.properties` a les valeurs du § 7 (et `level-seed=leqg` si tu as choisi la graine au § 3).

C'est le démarrage suivant qui crée le monde pour de bon : si un datapack manque à ce moment-là, il faudra
recommencer le monde.

---

## 9. Démarrer et vérifier

1. **Démarre** le serveur et regarde la **Console**. Ce démarrage crée le monde avec les datapacks : il prend une à
   deux minutes. Tu dois voir passer, entre autres :
   - au début, une ligne pour chacun des trois datapacks :
     `Found new data pack file/Dungeons and Taverns v6.2.0.zip, loading it automatically`, puis la même chose pour
     `file/t_and_t-datapack-26.3.zip` et pour `file/tectonic-datapack-3.0.29.zip` (une quatrième ligne,
     `Found new data pack paper, loading it automatically`, est normale aussi). Ces lignes n'apparaissent qu'à ce
     démarrage-là, celui qui crée le monde. **Si elles manquent**, les datapacks n'étaient pas au bon endroit : ne
     laisse personne jouer et va au § 15 (« Pas de ligne `Found new data pack file/…` »).
   - `[LEQG] [minijeux] Salon prêt : monde leqg_minijeux (./world/dimensions/leqg/minijeux), 2 jeux (spleef, essai).` (le
     salon des mini-jeux, un monde à part que LEQG crée tout seul)
   - `[LEQG] LEQG 2.2.1 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux.`
   - `[squaremap] Le serveur Web interne fonctionne sur l'adresse 0.0.0.0:25844` (**ton** port de carte : sinon,
     revois le § 6)
   - `[Chunky] Aucune tâche à continuer.`
   - `Done (…)! For help, type "help"`
   - juste après, ces deux lignes, dans un ordre ou dans l'autre (ça change d'un démarrage à l'autre) :
     `[LEQG] Serveur vocal prêt : talkie-walkie, écoute admin et mute vocal opérationnels (voix 25 blocs,
     chuchotement 4 blocs).` et `[voicechat] Voice chat server started at port 25843` (**ton** port du vocal :
     sinon, revois le § 6)

   Si la console affiche des `?` à la place des lettres accentuées et des symboles (`✔`, `✘`, `⚠`, `—`, `…`), ce
   n'est qu'un souci d'affichage de la console : dans le jeu, tout est correct, et le fichier `logs/latest.log`
   (onglet **Fichiers**) montre les vrais caractères. Quelques lignes `WARN` / `WARNING` sont normales : celles de
   GravesX au démarrage (bibliothèques téléchargées, `armor-stands-tick`, `sun.misc.Unsafe`, `World "leqg_minijeux" has
   keep_inventory set to true` : pas de tombe aux mini-jeux, c'est voulu), et pendant la création
   du monde des lignes `Empty or non-existent pool: …` (une petite pièce qui manque dans une construction d'un
   datapack, sans conséquence).
2. Dans la console, tape (sans « / ») :
   ```
   leqg diag
   ```
   La réponse doit se terminer par **`Tout est en ordre ✔`** (`Tout est en ordre ?` si ta console remplace les
   symboles par des `?`). Sinon, chaque ligne ✘ ou ⚠ dit ce qui ne va pas et quoi faire (le
   [guide de l'admin](ADMIN.md) détaille chaque cas) ; si ta console n'affiche que des `?`, ouvre
   `logs/latest.log` (onglet **Fichiers**) pour distinguer les ✘ et les ⚠.
3. Tape `plugins` : `LEQG`, `voicechat`, `GravesX`, `Chunky` et `squaremap` doivent être listés (en vert si la
   console affiche les couleurs ; en rouge, le plugin n'a pas démarré).
4. Tape `datapack list` : la réponse doit citer les trois fichiers (`file/Dungeons and Taverns v6.2.0.zip`,
   `file/t_and_t-datapack-26.3.zip` et `file/tectonic-datapack-3.0.29.zip`), en plus de `vanilla` et `paper`.
5. Tape `leqg info` : tu dois lire « Édition : LEQG — Survie (plugin 2.2.1) », et la dernière ligne donne la date du
   pack (« Pack serveur : construit le … »).
6. Si tu as choisi la graine au § 3, tape `seed` : la réponse doit être `Seed: [3318095]`. Sans graine choisie,
   n'importe quel nombre est normal.
7. Rouvre `server.properties` (onglet **Fichiers**) : tes valeurs du § 7 doivent y être encore, surtout
   `spawn-protection=0` et `white-list=true`. Si une valeur a changé, c'est le panneau qui gère ce réglage : mets la
   bonne valeur dans l'onglet **Paramètres**, puis redémarre.
8. **La carte** : dans ton navigateur, ouvre `http://` suivi de l'adresse IP du serveur, de `:` et de ton port de
   carte, par exemple `http://203.0.113.25:25844/`. L'adresse IP, ce sont les chiffres que le panneau affiche pour
   ton serveur (sur son accueil ou dans l'onglet **Accès**), sans le `:` et le port du jeu qui les suivent ; et c'est
   bien `http`, pas `https`. La carte s'affiche, en français, avec trois mondes : « Surface », « Nether » et « End ».
   Pour l'instant, elle ne montre presque rien : la pré-génération du § 11 la remplira.

---

## 10. Devenir op et inscrire les joueurs

Dans la **Console** (sans « / », pseudos Minecraft Java **exacts**, majuscules comprises) :

```
op TonPseudo
whitelist on
whitelist add PseudoDeTonAmi1
whitelist add PseudoDeTonAmi2
whitelist list
```

- `op` te donne les commandes d'admin en jeu (`/leqg …`). Une fois op, tu peux aussi inscrire les joueurs depuis
  le jeu : `/whitelist add Pseudo`.
- `whitelist on` allume la liste blanche (si elle l'est déjà, la réponse est « Whitelist is already turned on ») et
  `whitelist list` vérifie la liste. Un joueur non inscrit voit « You are not whitelisted on this server! ». Toi,
  une fois op, tu entres même sans être dans la liste (c'est normal que tu n'y apparaisses pas). Si la console
  répond « That player does not exist », le pseudo est mal écrit.
- L'**adresse du serveur** à donner à tes amis est affichée dans le panneau (accueil du serveur ou onglet **Accès**) :
  c'est soit l'adresse offerte avec la MyBox (un nom en `.mine.fun` ou `.minesr.com`), soit une IP suivie de `:` et
  d'un port (par exemple `203.0.113.25:25612`). Donne-la exactement comme le panneau l'affiche, avec le port s'il
  y en a un. Le vocal se connecte tout seul à la même machine, sur le port dédié du § 6.

---

## 11. Pré-générer le monde (avant d'inviter tes amis)

Chunky crée d'avance le terrain autour du point d'apparition. Ensuite, explorer est plus fluide (surtout en
élytres) et la carte web est déjà remplie. Fais-le **quand personne ne joue** : maintenant, avant d'inviter tes amis
(ou une nuit). Une fois lancée, la pré-génération continue toute seule : tu peux fermer le panneau.

1. Dans la **Console** (sans « / »), tape ces quatre commandes, une par une :
   ```
   chunky world minecraft:overworld
   chunky spawn
   chunky radius 2000
   chunky start
   ```
   - `chunky world minecraft:overworld` : le monde à préparer, la surface ;
   - `chunky spawn` : centré sur le point d'apparition ;
   - `chunky radius 2000` : 2 000 blocs de chaque côté, donc un carré de 4 000 × 4 000 blocs ;
   - `chunky start` : c'est parti. La console répond
     `La tâche a commencé en minecraft:overworld pour la région carré centrée en …`.
2. Toutes les 15 secondes, la console donne l'avancement :
   `Tâche en cours pour minecraft:overworld. Traité: … tronçons (…%), Prévision: …` (les « tronçons » sont les
   chunks, les morceaux de 16 × 16 blocs du monde ; la prévision est le temps qui reste). Compte **30 à 60 minutes**
   et environ **600 Mo** de place sur le disque. À la fin : `Tâche terminée pour minecraft:overworld`.
3. Même un redémarrage du serveur ne perd rien : la tâche reprend toute seule au démarrage suivant (la console écrit
   `La tâche se poursuit pour minecraft:overworld.`).

Les autres commandes utiles (console, sans « / ») :
- `chunky pause` met la tâche en pause (`Tâche interrompue pour …`) ; `chunky continue` la reprend.
- `chunky progress` redonne l'avancement.
- `chunky cancel`, puis `chunky confirm`, arrête la tâche pour de bon (le terrain déjà créé reste).

> ⚠️ Si quelqu'un joue pendant la pré-génération et part loin, dans des terres jamais visitées (en élytres, à cheval,
> en bateau), le monde apparaît très lentement autour de lui : tape `chunky pause`, puis `chunky continue` quand il
> a fini (ou plus tard, quand personne ne joue).

Le Nether et l'End n'ont pas besoin de pré-génération : ils se créent au fur et à mesure, comme d'habitude.

---

## 12. Tes amis : installer, se connecter, la carte

### Ce que chaque joueur fait (une seule fois, 5 à 10 minutes)
Le [guide du joueur](GUIDE-JOUEUR.md) explique tout. En bref :
1. Installer **Modrinth App** (<https://modrinth.com/app>) et s'y connecter avec son compte Microsoft.
2. Télécharger le pack [**LEQG-client.mrpack**](https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/LEQG-client.mrpack)
   et l'importer dans Modrinth App (**+** → **Importer depuis un fichier**) : il installe Minecraft 26.3, Fabric
   et Simple Voice Chat 2.6.27.
3. Lancer l'instance **LEQG** → **Multijoueur** → **Nouveau serveur** → coller l'adresse que tu as donnée.
4. Laisser désactivée l'option **« Tchat sécurisé »** (Options… → Tchat… ; elle l'est par défaut).
5. Au premier lancement, Simple Voice Chat demande de choisir son micro (touche **V** pour ses réglages) : aller
   jusqu'au bout de ce petit guide, sinon le mod coupe le vocal et on n'entend personne.

La page de présentation pour tes amis : <https://claude.ai/artifact/MytyYWJGUxznMU47JW6BDa>.

### Ce que tu leur donnes
- l'**adresse du serveur** (§ 10) ;
- l'**adresse de la carte** : celle que tu as ouverte au § 9, étape 8 (par exemple `http://203.0.113.25:25844/`).
  Toute personne qui a cette adresse voit où sont les joueurs connectés (et le PvP est activé) : ne la donne qu'à
  tes amis.

Le vocal, lui, n'a besoin de rien : il se connecte tout seul.

### La première connexion
- À chaque connexion, chacun reçoit deux lignes de **transparence** : le vocal n'est **jamais enregistré**, le chat
  écrit reste dans le journal du serveur, et le staff peut écouter le vocal et lire le chat pour la modération
  (mode écoute) ; le chat écrit est de proximité (48 blocs), et `!` au début d'un message (ou `/g`) parle à tout le
  monde.
- La première fois, un message d'accueil (« Bienvenue au QG, … ! ») rappelle l'essentiel ; les fois suivantes,
  c'est « Bon retour au QG, … ! ».
- À droite de l'écran, le **tableau LEQG** montre les coordonnées, la direction, le biome, le numéro du jour et les
  joueurs en ligne. `/hud` le masque ou le réaffiche, et chacun garde son choix. La liste des joueurs (touche
  **Tab**) est aux couleurs de LEQG.
- C'est une survie normale : le Nether et l'End sont ouverts dès le début, le PvP est activé et les phantoms sont
  là, comme dans Minecraft. Pour passer la nuit, tout le monde doit dormir, comme dans
  Minecraft de base.
- À la mort, les affaires attendent dans une **tombe** : le chat donne sa position et sa dimension (« Ton équipement
  t'attend dans ta tombe : X …, Y …, Z … (Surface). ») et une boussole y mène.
- Le vocal de proximité porte à 25 blocs (4 en chuchotant). Pour se parler de plus loin, le **talkie-walkie** se
  fabrique dès les premières minutes : un bâton posé au-dessus d'une planche de n'importe quel bois, dans
  l'inventaire ou à l'établi (`/radio` pour l'aide).
- Minecraft propose le pack de ressources LEQG (« Le pack LEQG ajoute le vrai talkie-walkie en 3D. ») : **Oui**
  (conseillé) ou **Non**, les deux marchent. Si tu as aussi activé celui de Dungeons and Taverns (§ 7), il n'y a
  qu'une question, et la réponse vaut pour les deux packs.
- Avant la première soirée, lis le [guide de l'admin](ADMIN.md) (10 minutes) : la modération du chat et du vocal,
  et les commandes utiles.

---

## 13. Au quotidien

- **Rien à allumer ni à éteindre** : le serveur reste en ligne. Si un jour il est arrêté (maintenance, plantage),
  redémarre-le depuis le panneau (bouton **Démarrer**).
- **Redémarrer en prévenant tout le monde** (mise à jour, souci) : dans la console, tape par exemple
  `leqg redemarrer 10m mise à jour` (`30s`, `5m`, `1h`… ; la raison est facultative). Les joueurs voient un compte à
  rebours (chat, barre en haut de l'écran, dernières secondes en grand). À zéro, tout est sauvegardé, les joueurs
  sont déconnectés (« Le serveur redémarre, reviens dans une minute ! ») et le serveur s'arrête : **Minestrator le
  relance tout seul** (il croit à un plantage), tu n'as rien à faire. Pour annuler avant la fin :
  `leqg redemarrer annuler`. Le menu admin a les mêmes boutons (ci-dessous). Pour **vraiment** arrêter le serveur
  (sans qu'il reparte), utilise le bouton **Arrêter** du panneau.
- **Le menu admin** : en jeu, une fois op, tape **`/admin`** (ou `/leqg menu`) : des menus pour gérer les joueurs
  (téléporter, soigner, mode de jeu, voir l'inventaire, muter, expulser, bannir), le serveur (compte à rebours,
  sauvegarde, diagnostic), le monde (jour, nuit, météo, difficulté) et la liste blanche. Tout est expliqué dans le
  [guide de l'admin](ADMIN.md) (§ 3).
- **La console du panneau** : tu y tapes les commandes du jeu sans « / » (`leqg diag`, `leqg info`,
  `whitelist add …`). Si le guide de l'admin parle de `rcon-cli`, de « Web SSH » ou de commandes de terminal (`diff`,
  `bash …`, `rm`), c'est pour l'hébergement Docker : ici, tape la commande du jeu dans la console, sans `rcon-cli`,
  et pour lire, comparer ou supprimer un fichier, passe par l'onglet **Fichiers** (`/data/plugins/LEQG/…` y devient
  `plugins/LEQG/…`).
- **Sauvegardes** : SmartBackup™ sauvegarde tout le serveur (monde, plugins, réglages) **toutes les heures** et
  garde **30 jours** d'historique (une sauvegarde par heure sur les dernières 24 h, puis de moins en moins par
  jour). Pour revenir en arrière : onglet **Sauvegardes** → choisir le moment → **Restaurer**. Avant une opération
  risquée (mise à jour, gros changement de réglages), tape `leqg save` puis `save-all` dans la console, puis fais un
  **snapshot** (une sauvegarde manuelle) dans le même onglet. Les scripts `leqg-sauvegarde.sh` et
  `leqg-restauration.sh` du guide de l'admin ne servent pas ici.
- **La carte web** se met à jour toute seule pendant que vous jouez : elle montre ce qui a déjà été exploré ou
  pré-généré, et les joueurs connectés.
- **Les datapacks** : n'y touche plus (§ 3).
- **Un problème ?** `leqg diag` d'abord (console ou en jeu). Le [guide de l'admin](ADMIN.md) couvre les cas
  courants.

---

## 14. Mettre à jour LEQG

Seulement quand je publie une nouvelle version du pack. **Depuis la 2.13.2, LEQG se met à jour tout seul** (voir
juste après) : passe une dernière fois à la main à la 2.13.2 (« Passer de la 2.13.1 à la 2.13.2 », plus bas), et tu
n'auras plus rien à faire pour les versions suivantes, sauf celles qui demandent une étape à la main (tu es prévenu).

### La mise à jour automatique (depuis la 2.13.2)

Toutes les 3 heures, LEQG regarde s'il existe une nouvelle version (un petit fichier publié avec le pack,
`dist/maj/derniere.json`). S'il y en a une :

1. il la télécharge, vérifie qu'elle est complète et que c'est bien LEQG (empreinte SHA-256, taille, version), garde
   une copie de la version actuelle dans `plugins/LEQG/maj/precedente/`, et pose la nouvelle dans
   `plugins/update/LEQG.jar` (Paper la met en place au redémarrage suivant). Rien ne change en jeu ;
2. les admins connectés sont prévenus dans le chat : « La 2.x.y de LEQG est prête : elle s'installera toute seule dès
   que plus personne ne joue… » (et à chaque connexion d'un admin tant qu'elle attend) ;
3. **dès que le serveur est vide depuis une minute**, LEQG redémarre le serveur (compte à rebours de 10 secondes ;
   si quelqu'un se connecte pendant ce temps, c'est annulé et ça attendra le prochain moment où le serveur est vide).
   Minestrator le relance tout seul, avec la nouvelle version.

**Jamais pendant que vous jouez** : pas tant que quelqu'un est connecté, ni pendant une maintenance, un compte à
rebours (`leqg redemarrer`), une partie de mini-jeu ou une partie de Loup-Garou en cours. Une version qui demande une
étape à la main (nouveau port, nouveau plugin…) ne s'installe pas : les admins sont seulement prévenus, et ce guide
dit quoi faire.

**Si la nouvelle version démarre mal** (plantage au démarrage, ou un module qui ne démarre plus), LEQG remet tout seul
l'ancienne version et redémarre dès que le serveur est vide ; la version fautive n'est plus jamais installée toute
seule. `leqg diag` le signale (« ⚠ Mise à jour automatique : retour en arrière (2.x.y → 2.x.z) ») jusqu'à la version
suivante.

Les commandes (console ou en jeu, admins) :

- `leqg maj` : où on en est (dernière vérification, version prête, réglages) ;
- `leqg maj verifier` : regarder tout de suite s'il y a une nouvelle version ;
- `leqg maj installer` : installer maintenant (redémarrage dans 10 secondes si personne ne joue, sinon dans
  5 minutes avec le compte à rebours habituel ; `leqg maj installer 15m` pour choisir) ;
- `leqg maj annuler` : refuser la version qui attend (elle ne s'installera pas ; `leqg maj installer` la reprend).

`leqg diag` a une ligne « Mise à jour automatique… » : « en marche : LEQG 2.x.y est la dernière version », « aucune
version publiée pour l'instant » (rien d'inquiétant), « dernière vérification impossible » (GitHub injoignable un
moment : rien d'inquiétant non plus, il réessaie) ou « La 2.x.y de LEQG est prête… ».

**Les réglages** sont dans `plugins/LEQG/config.yml`, section `maj:` (puis `leqg reload`) :

```yaml
maj:
  auto: true                    # false = coupée : rien n'est téléchargé tout seul
  verifier-toutes-les-heures: 3
  redemarrer: ""                # "" = dès que le serveur est vide ; nuit = seulement à l'heure ci-dessous ; jamais
  heure-nuit: 5                 # heure de Paris, pour « nuit »
```

**Couper la mise à jour automatique** : mets `auto: false` dans la section `maj:` de `plugins/LEQG/config.yml`, puis
`leqg reload`. Tu repasses alors aux mises à jour à la main (les sections « Passer de … » ci-dessous) ;
`leqg maj verifier` dit seulement s'il existe une nouvelle version (sans rien télécharger), et `leqg maj installer`
l'installe si tu veux t'en servir une fois.

**Revenir à la version d'avant à la main** (si quelque chose ne te plaît pas dans une nouvelle version) : arrête le
serveur (bouton **Arrêter**), puis dans l'onglet **Fichiers** copie `plugins/LEQG/maj/precedente/LEQG.jar` à la place
de `plugins/LEQG.jar` (le fichier `version.txt` à côté dit quelle version c'est), et **démarre**. C'est tout : LEQG
voit que tu es revenu en arrière et ne réinstallera plus tout seul la version que tu as retirée (la console l'écrit ;
la version suivante, elle, s'installera normalement). Si LEQG ne démarre plus du tout, c'est la même chose : la copie
de `precedente/` est toujours là.

### La façon simple, sans couper le jeu (quand le serveur a déjà la 2.4.1 ou plus)

Depuis la 2.4.1, LEQG lit tout son fichier en mémoire au démarrage : tu peux poser la nouvelle version **pendant
que tes amis jouent**, elle démarre au prochain redémarrage.

1. Télécharge le nouveau `leqg-server-pack.zip` (même lien qu'au § 4) et **décompresse-le sur ton PC**.
2. **Serveur allumé**, onglet **Fichiers**, dossier `plugins` : envoie le nouveau **`LEQG.jar`** à la place de
   l'ancien (remplace-le). Remplace aussi `leqg-pack.txt` à la racine. Rien ne change en jeu : l'ancienne version
   continue de tourner, personne n'est dérangé.
3. Dans la console, tape `leqg diag` : tu dois lire
   `ℹ Nouvelle version de LEQG posée (2.x.y) : elle sera active au prochain redémarrage — leqg redemarrer 15m mise à jour`.
   - « LEQG.jar a été remplacé mais ne se lit pas encore (copie en cours ?) » : l'envoi n'est pas fini ; refais
     `leqg diag` dans un instant (s'il reste illisible, renvoie le fichier) ;
   - « LEQG.jar n'est plus dans plugins/ » : renvoie-le avant de redémarrer ;
   - « ⚠ Version PLUS ANCIENNE de LEQG posée » : tu t'es trompé de fichier ; renvoie le bon.

   Pas de panique si tu lances le redémarrage trop tôt : à zéro, LEQG vérifie le fichier. S'il est encore en train
   d'arriver (ou abîmé, ou absent), le redémarrage est **repoussé de 15 secondes** (tu es prévenu), et au bout de
   2 minutes sans fichier correct il est **annulé** : tout le monde continue de jouer, renvoie le fichier puis relance
   `leqg redemarrer`. Le serveur ne redémarre donc jamais sans LEQG.

   En jeu, quand tu te connectes, tu as le même rappel dans le chat tant que le redémarrage n'a pas eu lieu.
4. Quand ça t'arrange : `leqg redemarrer 15m mise à jour` (ou 5 minutes, ou 1 heure…). À zéro, tout est sauvegardé,
   ceux qui étaient aux mini-jeux rentrent en survie avec leurs affaires, tout le monde est déconnecté (« Le serveur
   redémarre, reviens dans une minute ! ») et **Minestrator relance le serveur tout seul** : c'est alors la
   nouvelle version qui démarre. Tes amis se reconnectent une minute plus tard.
5. Vérifie : la console écrit `[LEQG] LEQG 2.x.y prêt (édition Survie)…`, et `leqg diag` finit par
   **`Tout est en ordre ✔`** (la ligne « Nouvelle version de LEQG posée » a disparu).

Les fichiers de réglages `plugins/LEQG/*.yml` que tu n'as pas modifiés se mettent à jour tout seuls au démarrage
(une copie de l'ancienne version est gardée dans `plugins/LEQG/anciens/`) ; ceux que tu as modifiés ne sont jamais
touchés : la console le signale au démarrage par un avertissement, et la nouvelle version t'attend dans
`plugins/LEQG/modeles/` ([guide de l'admin](ADMIN.md), fichiers de configuration).

> ⚠️ Cette façon de faire vaut **seulement pour `LEQG.jar`** (et `leqg-pack.txt`). Les autres plugins (Simple Voice
> Chat, GravesX, Chunky, squaremap, SkinsRestorer) ne lisent pas tout au démarrage : pour eux, arrête d'abord le
> serveur (façon d'avant, ci-dessous).

### La façon d'avant (serveur arrêté)

Toujours possible, et **obligatoire pour passer à la 2.4.1 depuis une version plus ancienne** (voir juste après) :

1. Télécharge le nouveau `leqg-server-pack.zip` (même lien qu'au § 4) et **décompresse-le sur ton PC**.
2. **Arrête le serveur** (bouton **Arrêter**) et attends qu'il soit bien arrêté.
3. Dans l'onglet **Fichiers**, dossier `plugins` : envoie le nouveau **`LEQG.jar`** à la place de l'ancien
   (remplace-le). Remplace aussi `leqg-pack.txt` à la racine (il sert à `leqg info`, pour voir la date du pack).
4. **Démarre** le serveur (bouton **Démarrer**). Les fichiers de réglages se mettent à jour comme expliqué plus haut.

> ⚠️ Ne redécompresse pas tout le zip sur le serveur pour une mise à jour : il remettrait `port=24454` dans le
> fichier du vocal et `port: 8080` dans celui de la carte (`plugins/squaremap/config.yml`). Si ça arrive, refais le
> § 6.

Les datapacks et les plugins Simple Voice Chat, GravesX, Chunky et squaremap ne changent pas avec le pack : garde
les versions de ce guide.

### Passer de la 2.17.0 à la 2.18.0 (Manhunt aux mini-jeux)

**Rien à faire : depuis la 2.13.2, cette mise à jour s'installe toute seule.** Rien à installer chez tes amis, ta
survie n'est pas touchée (chaque partie de Manhunt a son propre monde, supprimé à la fin).

1. Au plus tard 3 heures après sa publication, les admins connectés lisent dans le chat « La 2.18.0 de LEQG est
   prête : elle s'installera toute seule dès que plus personne ne joue… » (`leqg maj verifier` pour regarder tout de
   suite, `leqg maj installer` pour l'installer sans attendre).
2. Dès que le serveur est vide depuis une minute, il redémarre tout seul ; la console écrit
   `[LEQG] LEQG 2.18.0 prêt (édition Survie)…`.
3. `leqg diag` finit par **`Tout est en ordre ✔`**, avec la ligne « Mise à jour automatique en marche : LEQG 2.18.0
   est la dernière version ».
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.manhunt`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (2 à 15 joueurs, 25 secondes d'avance, 90 minutes, une partie à la
     fois). Pour faire disparaître l'avertissement : copie la partie `manhunt:` de `plugins/LEQG/modeles/minijeux.yml`
     dans le tien (sous `jeux:`, juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis
     `leqg reload`.

Si tu as coupé la mise à jour automatique (`maj.auto: false`), fais comme avant : remplace `plugins/LEQG.jar` (serveur
allumé), puis `leqg redemarrer 1m mise à jour`.

Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, le **Manhunt** : de 2 à 15 joueurs, un
coureur (deux à partir de 6) doit tuer le dragon de l'End pendant que les autres, les chasseurs, le traquent avec une
boussole. Chaque partie se joue dans **un monde entier tout neuf** (surface, Nether, End et le vrai dragon), créé au
lancement et **supprimé à la fin**. Cinq paysages de départ au vote (Plaines, Forêt, Montagnes, Grand Nord, Terres
brûlées) avec le Camp du QG. **Une seule partie de Manhunt à la fois** (elle prend environ 300 Mo de mémoire en plus
pendant qu'elle tourne, rendus à la fin). Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi :
`ADMIN.md` § 9.

### Passer de la 2.16.0 à la 2.17.0 (Parkour et Dropper aux mini-jeux)

**Rien à faire : depuis la 2.13.2, cette mise à jour s'installe toute seule.** Rien à installer chez tes amis, ta
survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. Au plus tard 3 heures après sa publication, les admins connectés lisent dans le chat « La 2.17.0 de LEQG est
   prête : elle s'installera toute seule dès que plus personne ne joue… » (`leqg maj verifier` pour regarder tout de
   suite, `leqg maj installer` pour l'installer sans attendre).
2. Dès que le serveur est vide depuis une minute, il redémarre tout seul ; la console écrit
   `[LEQG] LEQG 2.17.0 prêt (édition Survie)…`.
3. `leqg diag` finit par **`Tout est en ordre ✔`**, avec la ligne « Mise à jour automatique en marche : LEQG 2.17.0
   est la dernière version ».
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.parkour`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (1 à 15 joueurs, 5 minutes au Parkour, 4 au Dropper, carte au vote).
     Pour faire disparaître l'avertissement : copie la partie `parkour:` de `plugins/LEQG/modeles/minijeux.yml` dans
     le tien (sous `jeux:`, juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis
     `leqg reload`.

Si tu as coupé la mise à jour automatique (`maj.auto: false`), fais comme avant : remplace `plugins/LEQG.jar` (serveur
allumé), puis `leqg redemarrer 1m mise à jour`.

Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **Parkour et Dropper** : de 1 à 15
joueurs, tous en même temps, chacun avec son chrono. Au **Parkour**, on saute d'appui en appui, avec des points de
sauvegarde (en tombant, on repart du dernier) ; au **Dropper**, on se laisse tomber dans cinq puits jusqu'à l'eau sans
rien toucher. Pas de coups ni de collisions, les autres sont transparents (ou cachés). Le premier arrivé gagne ;
records personnels et du QG pour chaque carte. Six cartes au vote : **les Toits du QG**, **la Jungle**, **le Volcan**
(Parkour), **la Tour du QG**, **le Puits de la mine**, **la Chute dans le ciel** (Dropper). Explications pour les
joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.15.0 à la 2.16.0 (le Mur aux mini-jeux)

**Rien à faire : depuis la 2.13.2, cette mise à jour s'installe toute seule.** Rien à installer chez tes amis, ta
survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. Au plus tard 3 heures après sa publication, les admins connectés lisent dans le chat « La 2.16.0 de LEQG est
   prête : elle s'installera toute seule dès que plus personne ne joue… » (`leqg maj verifier` pour regarder tout de
   suite, `leqg maj installer` pour l'installer sans attendre).
2. Dès que le serveur est vide depuis une minute, il redémarre tout seul ; la console écrit
   `[LEQG] LEQG 2.16.0 prêt (édition Survie)…`.
3. `leqg diag` finit par **`Tout est en ordre ✔`**, avec la ligne « Mise à jour automatique en marche : LEQG 2.16.0
   est la dernière version ».
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.lemur`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (2 à 15 joueurs, 20 vagues, carte au vote). Pour faire disparaître
     l'avertissement : copie la partie `lemur:` de `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`,
     juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis `leqg reload`.

Si tu as coupé la mise à jour automatique (`maj.auto: false`), fais comme avant : remplace `plugins/LEQG.jar` (serveur
allumé), puis `leqg redemarrer 1m mise à jour`.

Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **le Mur** : de 2 à 15 joueurs sur un
plateau, des murs troués foncent sur eux ; il faut se glisser dans un trou dans la bonne position (debout, accroupi,
ou en sautant), sinon le mur pousse dans le vide. Les murs accélèrent, arrivent parfois à deux ou d'un autre côté, et
vers la fin il y a moins de places que de joueurs : on peut se pousser (sans dégâts). Le dernier debout gagne. Bonus :
super saut et sablier. Seul, on s'entraîne sur les 17 formes. Trois cartes au vote : **le Plateau télé**, **le Quai
des Docks** et **le Temple dans les nuages**. Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi :
`ADMIN.md` § 9.

### Passer de la 2.14.0 à la 2.15.0 (le Death Run aux mini-jeux)

**Rien à faire : depuis la 2.13.2, cette mise à jour s'installe toute seule.** Rien à installer chez tes amis, ta
survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. Au plus tard 3 heures après sa publication, les admins connectés lisent dans le chat « La 2.15.0 de LEQG est
   prête : elle s'installera toute seule dès que plus personne ne joue… » (`leqg maj verifier` pour regarder tout de
   suite, `leqg maj installer` pour l'installer sans attendre).
2. Dès que le serveur est vide depuis une minute, il redémarre tout seul ; la console écrit
   `[LEQG] LEQG 2.15.0 prêt (édition Survie)…`.
3. `leqg diag` finit par **`Tout est en ordre ✔`**, avec la ligne « Mise à jour automatique en marche : LEQG 2.15.0
   est la dernière version ».
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.deathrun`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (2 à 12 joueurs, 5 minutes, carte au vote). Pour faire disparaître
     l'avertissement : copie la partie `deathrun:` de `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`,
     juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis `leqg reload`.

Si tu as coupé la mise à jour automatique (`maj.auto: false`), fais comme avant : remplace `plugins/LEQG.jar` (serveur
allumé), puis `leqg redemarrer 1m mise à jour`.

Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, le **Death Run** : de 2 à 12 joueurs,
un piégeur (deux à partir de 10) dans sa cabine le long d'un parcours, contre tous les autres qui courent. Le piégeur
déclenche 15 pièges (trappes, flèches, lames, presses, murs qui se referment, vapeur, glace…) avec les boutons de
ses pupitres ou sa télécommande ; les voyants disent quand un piège est prêt. Le premier arrivé gagne ; si personne
n'arrive en 5 minutes, le piégeur gagne. Les premiers arrivés peuvent monter l'attraper dans sa cabine. À quatre ou
moins, chacun est piégeur une fois et on compte les points. Seul, on visite le parcours (les pièges partent tout
seuls). Trois parcours au vote : **le Temple du QG**, **l'Usine du QG** et **le Château de glace**. Explications pour
les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.13.2 à la 2.14.0 (la Défense du QG aux mini-jeux)

**Rien à faire : depuis la 2.13.2, cette mise à jour s'installe toute seule.** Rien à installer chez tes amis, ta
survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. Au plus tard 3 heures après sa publication, les admins connectés lisent dans le chat « La 2.14.0 de LEQG est
   prête : elle s'installera toute seule dès que plus personne ne joue… » (`leqg maj verifier` pour regarder tout de
   suite, `leqg maj installer` pour l'installer sans attendre).
2. Dès que le serveur est vide depuis une minute, il redémarre tout seul ; la console écrit
   `[LEQG] LEQG 2.14.0 prêt (édition Survie)…`.
3. `leqg diag` finit par **`Tout est en ordre ✔`**, avec la ligne « Mise à jour automatique en marche : LEQG 2.14.0
   est la dernière version ».
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.defense`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (1 à 8 joueurs, 15 vagues, carte au vote). Pour faire disparaître
     l'avertissement : copie la partie `defense:` de `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`,
     juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis `leqg reload`.

Si tu as coupé la mise à jour automatique (`maj.auto: false`), fais comme avant : remplace `plugins/LEQG.jar` (serveur
allumé), puis `leqg redemarrer 1m mise à jour`.

Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, la **Défense du QG** : de 1 à 8
joueurs, tous ensemble contre des vagues de monstres (zombies, squelettes, araignées, creepers qui ne cassent rien,
zombies costauds, un mini-boss toutes les cinq vagues et le Roi Squelette à la fin). Les monstres arrachent les
planches des barricades, on les recloue (accroupi tout près, ou clic droit) ; on gagne des pièces en frappant, en
abattant, en reclouant et en relevant les copains tombés à terre ; entre deux vagues, une boutique (armes, armures,
soins, golem) et des portes à acheter vers d'autres salles. Perdu si le cœur du QG est détruit ou si plus personne
n'est debout ; gagné après la 15e vague. Trois cartes au vote : **le QG assiégé**, **le Village du QG** (la nuit) et
**la Base enneigée**. Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.13.1 à la 2.13.2 (la dernière mise à jour à faire à la main)

Rien à installer chez tes amis, ta survie n'est pas touchée. C'est la version qui **se met à jour toute seule**
ensuite (voir « La mise à jour automatique », plus haut).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.13.2) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.13.2 prêt (édition Survie)…` et
   `Mise à jour automatique : en marche (vérification dans 30 s, puis toutes les 3 heures).`
4. `leqg diag` finit par **`Tout est en ordre ✔`**, avec la ligne « Mise à jour automatique en marche : LEQG 2.13.2
   est la dernière version » (ou « aucune version publiée pour l'instant » : pareil, rien à faire).

Elle apporte aussi les **notes de mise à jour** : à chaque nouvelle version, ce qui change est posté dans
#serveur-minecraft sur le Discord (si le lien avec le bot est allumé), et chaque joueur voit en jeu, à sa première
connexion après la mise à jour, un écran avec les nouveautés et un bouton **OK** (`/nouveautes` pour le revoir).

`plugins/LEQG/config.yml` se met à jour tout seul si tu ne l'avais pas modifié (il gagne la section `maj:`). Si tu
l'avais modifié, la console le signale comme d'habitude : la mise à jour automatique marche quand même, avec ses
réglages par défaut (recopie la section `maj:` depuis `plugins/LEQG/modeles/config.yml` si tu veux la régler).

C'est tout : les prochaines versions arriveront toutes seules, dès que plus personne ne joue. Pour la
couper ou revenir en arrière : « La mise à jour automatique », plus haut.

### Passer de la 2.13.0 à la 2.13.1 (TNT Run : plus de murs invisibles au bord des étages)

Rien à installer chez tes amis, ta survie n'est pas touchée, aucun fichier de réglages ne change.

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.13.1) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.13.1 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.

C'est tout. Ce qui change : au **TNT Run**, le mur invisible qui était collé au bord des étages (on s'y cognait en
courant le long du bord, et on ne pouvait pas se laisser tomber) est maintenant loin dans le vide, à cinq blocs ou plus
de tout étage. On court le long du bord sans rien toucher et on tombe librement par n'importe quel côté ; le mur
empêche seulement d'aller se poser sur le décor. Pour faire de la place, l'échafaudage de la Mine et les tours du QG
sont un peu plus loin des étages.

### Passer de la 2.12.0 à la 2.13.0 (la Capture du drapeau aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.13.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.13.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.drapeau`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (2 à 16 joueurs, 3 captures, 12 minutes, classes, carte au vote). Pour
     faire disparaître l'avertissement : copie la partie `drapeau:` de `plugins/LEQG/modeles/minijeux.yml` dans le
     tien (sous `jeux:`, juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis
     `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, la **Capture du drapeau** :
Rouges contre Bleus, chaque équipe a son drapeau sur un socle au milieu de sa base ; on vole celui de l'ennemi en le
touchant et on le ramène chez soi (un point, seulement si son propre drapeau est à sa place). Le porteur brille et va
moins vite ; tué, il lâche le drapeau (un défenseur le renvoie chez lui, un coéquipier le reprend, sinon il revient
tout seul). Quatre classes au choix (Guerrier, Archer, Éclaireur, Constructeur), réapparition au bout de 5 secondes,
première équipe à 3 captures (ou celle qui mène au bout de 12 minutes ; à égalité, mort subite). Trois cartes au
vote : **les Deux Forts**, **la Ville du QG** et **le Canyon**. De 2 à 16 joueurs (mieux à partir de 4 ; seul : un
entraînement). Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.11.0 à la 2.12.0 (le Dessine et devine aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.12.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.12.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.dessine` (avec ses 372 mots).
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (3 à 12 joueurs, 80 secondes par dessin, les 372 mots livrés, salle au
     vote). Pour faire disparaître l'avertissement : copie la partie `dessine:` de
     `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`, juste avant `essai:`, avec les mêmes espaces au
     début des lignes), enregistre, puis `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **Dessine et devine** :
chacun son tour choisit un mot parmi trois (facile, moyen ou difficile) et le dessine sur un grand tableau, en
gardant le clic droit (pinceau, tailles, 16 couleurs, pot de peinture, gomme, annuler) ; les autres, assis sur les
gradins, devinent dans le chat. Le mot n'est jamais montré à ceux qui cherchent (« X a trouvé ! »), des lettres se
dévoilent à la moitié du temps, plus on trouve vite plus on marque, le dessinateur marque pour chaque joueur qui
trouve ; podium et classement à la fin. Trois salles au vote : **l'Atelier du QG**, **le Cinéma du QG** et **la
Salle de classe**. De 3 à 12 joueurs (seul : un entraînement), 8 à 15 minutes. Le chat de la partie reste dans la
partie (rien dans le chat de la survie). Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi :
`ADMIN.md` § 9.

### Passer de la 2.10.0 à la 2.11.0 (le Sky Wars aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.11.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.11.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.skywars`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (2 à 12 joueurs chacun pour soi, 10 minutes au plus, coffres remplis à
     3:30, bordure à 6:00, carte au vote). Pour faire disparaître l'avertissement : copie la partie `skywars:` de
     `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`, juste avant `essai:`, avec les mêmes espaces au
     début des lignes), enregistre, puis `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **Sky Wars** : chacun
commence sur son île flottante, dans une cage de verre qui s'ouvre au départ ; on pille les coffres (pas de kits :
tout le monde part à égalité), on construit des ponts vers les îles du milieu et le centre, qui ont mieux ; les
coffres se remplissent une fois, puis la bordure rétrécit vers le centre ; tomber ou mourir, c'est fini, le dernier
debout gagne. Trois cartes au vote : **l'Archipel du QG** (12 îles), **les Îles volcaniques** et **le Royaume des
glaces** (8 îles chacune). De 2 à 12 joueurs (seul : un entraînement), 10 minutes au plus ; possible **par deux**
(`joueurs-par-equipe: 2`). Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.9.0 à la 2.10.0 (le Cache-cache déguisé aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.10.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.10.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.cachecache`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (4 à 15 joueurs, 40 secondes pour se cacher, 6 minutes de chasse,
     carte au vote). Pour faire disparaître l'avertissement : copie la partie `cachecache:` de
     `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`, juste avant `essai:`, avec les mêmes espaces au
     début des lignes), enregistre, puis `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **Cache-cache déguisé** :
les cacheurs se déguisent en objets du décor (tonneau, citrouille, enclume…) et, immobiles, deviennent de vrais blocs
bien alignés ; le chercheur, qui a attendu les yeux bandés, frappe tout ce qui lui paraît louche ; un cacheur trouvé
devient chercheur ; s'il reste un cacheur à la fin, les cacheurs gagnent. Trois cartes au vote : **le Village du QG**,
**le Manoir hanté** et **l'Entrepôt du QG**. De 4 à 15 joueurs (seul : une visite de la carte), 5 à 7 minutes.
Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.8.0 à la 2.9.0 (le Block Party aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.9.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.9.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.blockparty`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (2 à 15 joueurs, 25 manches, carte au vote). Pour faire disparaître
     l'avertissement : copie la partie `blockparty:` de `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous
     `jeux:`, juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **Block Party** : on danse
sur une piste de couleurs ; quand la musique s'arrête, il faut filer sur la couleur affichée avant que les autres
carrés disparaissent ; des bonus à ramasser ; le dernier debout gagne. Trois cartes au vote : **la Boîte de nuit du
QG**, **la Fête foraine** et **la Plage au coucher du soleil**. De 2 à 15 joueurs, 3 à 5 minutes. Explications pour
les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.7.0 à la 2.8.0 (le Meurtre au QG aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.8.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.8.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.meurtre`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (3 à 15 joueurs, 5 minutes, carte au vote). Pour faire disparaître
     l'avertissement : copie la partie `meurtre:` de `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`,
     juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **Meurtre au QG** : un
meurtrier caché parmi vous (épée, qu'il peut lancer), un détective (arc), et des innocents qui ramassent de l'or pour
gagner un arc ; pseudos cachés, les morts ne parlent qu'entre eux. Trois cartes au vote : **le Manoir du QG**, **le
Train de nuit** et **la Base secrète**. De 3 à 15 joueurs, 5 à 8 minutes. Explications pour les joueurs :
`GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.6.0 à la 2.7.0 (le TNT Run aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.7.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.7.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.tntrun`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (2 à 15 joueurs, 3 manches, carte au vote). Pour faire disparaître
     l'avertissement : copie la partie `tntrun:` de `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`,
     juste avant `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **TNT Run** : des étages de
sable posés sur de la TNT, chaque bloc où tu passes tombe derrière toi (sans explosion), il faut courir sans s'arrêter ;
le dernier debout gagne la manche. Deux doubles sauts par manche (la plume). Trois cartes au vote : **le QG**, **la
Mine** et **les Nuages**. De 2 à 15 joueurs, quelques minutes. Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ;
pour toi : `ADMIN.md` § 9.

### Passer de la 2.5.3 à la 2.6.0 (le Loup-Garou « tranquille », en rond, aux mini-jeux)

Rien à installer chez tes amis, ta survie n'est pas touchée (le nouveau jeu vit dans le monde des mini-jeux).

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.6.0) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.6.0 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/minijeux.yml`, il est mis à jour tout seul (la console :
     `minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il gagne la partie
     `jeux.loupgarou`.
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Le jeu marche
     quand même, avec ses réglages par défaut (5 à 15 joueurs, mode voté). Pour faire disparaître l'avertissement :
     copie la partie `loupgarou:` de `plugins/LEQG/modeles/minijeux.yml` dans le tien (sous `jeux:`, juste avant
     `essai:`, avec les mêmes espaces au début des lignes), enregistre, puis `leqg reload`.

C'est tout. Ce qui change : dans la boussole des mini-jeux (`/minijeux`), un nouveau jeu, **Loup-Garou** : le jeu
classique, assis en rond autour d'un feu de camp, avec un **meneur automatique** (personne n'a besoin d'être meneur).
De 5 à 15 joueurs, 10 à 20 minutes. Tout se fait avec un menu (le livre de la barre) ; la nuit, ceux qui dorment ont
l'écran noir et n'entendent rien, les loups se parlent entre eux ; les morts entendent tout mais seuls les morts les
entendent. Les `/msg` sont refusés pendant la partie. Le Loup-Garou en temps réel de la survie (`/lg`) ne change pas.
Explications pour les joueurs : `GUIDE-JOUEUR.md` § 9 ; pour toi : `ADMIN.md` § 9.

### Passer de la 2.5.2 à la 2.5.3 (la radio des loups en rouge, et la fiche des joueurs pour les admins Discord)

Rien à installer chez tes amis (le pack de ressources se met à jour tout seul à leur prochaine connexion), ta survie
n'est pas touchée.

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.5.3) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.5.3 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu n'as **jamais touché** à `plugins/LEQG/config.yml`, il est mis à jour tout seul (la console :
     `config.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`) : il propose le nouveau
     pack de ressources (`leqg-ressources-7322700884e6.zip`).
   - Si tu l'avais **modifié**, il est gardé tel quel et `leqg diag` le signale par un avertissement. Tout marche, mais
     tes amis gardent l'ancien pack : la radio des loups s'affiche alors comme un simple **colorant rouge** au lieu du
     talkie rouge. Pour avoir le talkie rouge : ouvre `plugins/LEQG/config.yml`, dans la partie `pack-de-ressources`
     remplace la ligne `url:` et la ligne `sha1:` par celles de `plugins/LEQG/modeles/config.yml`, enregistre, puis
     `leqg reload`.

C'est tout. Ce qui change :
- au **Loup-Garou**, la **radio de la meute est rouge** (un talkie-walkie rouge, ou un colorant rouge pour qui a
  refusé le pack de ressources) ; la radio du village ne change pas. Les deux radios s'allument quand on peut parler
  dedans (la radio du village le jour, celle de la meute pour les loups) ;
- côté Discord, quand le bot sera à jour : les **Administrateurs** du Discord peuvent voir **l'inventaire** et **la
  fiche** d'un joueur (où il est, sa vie, ses effets…), en ligne ou non. Personne d'autre ne peut, rien n'est posté
  dans un salon, et **le joueur n'est pas prévenu** (ton choix du 03/12). Pendant une partie de Loup-Garou, c'est
  refusé pour les joueurs de la partie, même à un admin (rien ne doit trahir un rôle). Un joueur aux mini-jeux : on
  voit ses affaires **de survie** (celles gardées pendant qu'il joue), pas celles du mini-jeu.

### Passer de la 2.5.1 à la 2.5.2 (la vraie tête de chacun sur la carte de /stat)

Rien à installer chez tes amis, ta survie n'est pas touchée, **aucun fichier de réglages ne change** (ni
`discord.yml`, ni les autres) : rien à refaire si ton lien Discord est allumé.

1. **Serveur allumé**, onglet **Fichiers** : remplace `plugins/LEQG.jar` par le nouveau, et `leqg-pack.txt` à la
   racine.
2. Dans la console : `leqg diag` dit `ℹ Nouvelle version de LEQG posée (2.5.2) …`.
3. Puis : `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul ; la console écrit
   `[LEQG] LEQG 2.5.2 prêt (édition Survie)…` et `leqg diag` finit par **`Tout est en ordre ✔`**.

C'est tout. Ce qui change : le serveur garde le **skin que chacun a vraiment en jeu** (y compris un skin posé avec
`/skin set` de SkinsRestorer, que Mojang ne connaît pas) et le donne au bot avec les stats. Sur la carte image de
`/stat`, la tête à côté du pseudo est donc la vraie tête du joueur. Un joueur qui ne s'est pas encore connecté
depuis la mise à jour a sa tête Mojang (ou une tête dessinée en attendant) : sa vraie tête arrive dès sa prochaine
connexion. Un skin changé en jeu est vu dans la minute.

### Passer de la 2.5.0 à la 2.5.1 (lier son compte Discord, et les stats)

Rien à installer chez tes amis, ta survie n'est pas touchée, rien de nouveau à régler.

1. **Installe la 2.5.1 avec la façon simple** du haut de ce § 14 : serveur allumé, remplace `plugins/LEQG.jar` (et
   `leqg-pack.txt`), `leqg diag` dit « Nouvelle version de LEQG posée (2.5.1) … », puis
   `leqg redemarrer 15m mise à jour`.
2. Au redémarrage, la console écrit `[LEQG] LEQG 2.5.1 prêt (édition Survie) — modules actifs : …, discord.`
   - Si tu n'avais **jamais touché** à `discord.yml` (lien Discord pas encore allumé), il est mis à jour tout seul
     (la console : `discord.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`, copie de
     l'ancien dans `plugins/LEQG/anciens/`) et `leqg diag` finit par **`Tout est en ordre ✔`**.
   - Si tu l'avais **allumé** (`actif: true`, ton port), il est **gardé tel quel** et tout marche (les nouveaux
     réglages ont leur valeur par défaut : code de liaison valable 10 minutes, relevés des stats gardés 60 jours, mots
     censurés pas comptés). Mais `leqg diag` garde un avertissement : `⚠ discord.yml : tu l'as modifié, donc le
     plugin n'y touche pas, mais il en apporte une version plus récente…`. Pour le faire disparaître (2 minutes) :
     onglet **Fichiers**, ouvre `plugins/LEQG/discord.yml` et **note ton port** (ligne `port:`, et
     `adresses-autorisees` / `lien` si tu les avais remplis) ; **supprime** `plugins/LEQG/discord.yml` ; dans la
     console : `leqg reload` (la console : `discord.yml absent : fichier par défaut (commenté) recréé` et `Module
     désactivé` : le bot ne passe plus pendant quelques secondes) ; rouvre le nouveau `plugins/LEQG/discord.yml`,
     remets `actif: true` et ton port (et tes autres lignes), enregistre, puis de nouveau `leqg reload` (la console :
     `API ouverte sur le port …`). `leqg diag` n'a plus cet avertissement, et le bot continue de passer (même mot de passe).

C'est tout. Ce qui change :
- en jeu, **`/discord lier`** donne à chaque joueur un code à taper sur le Discord du QG (`/minecraft lier`) pour
  lier son compte ; **`/discord delier`** le délie ; `/discord` seul dit où il en est ;
- les **stats** sont comptées (même lien Discord éteint) : celles de Minecraft (morts, blocs, distance…) **en
  séparant la survie des mini-jeux**, et celles du QG (messages, radio, parties de mini-jeux et de loup-garou… : le
  nombre, jamais le contenu ; rien sur le vocal de proximité). Un relevé est pris chaque jour à 20 h pour les
  chiffres « de la semaine » ;
- côté admin : `leqg discord liens` (qui est lié à qui) et `leqg discord delier <pseudo>`. Les admins Discord
  peuvent aussi lier ou délier un compte depuis Discord (le joueur est prévenu en jeu, et c'est noté dans le salon de
  modération de l'équipe, jamais dans le salon public).

La partie Discord (`/minecraft lier`, `/stat`) arrive avec la mise à jour du bot, que je fais de mon côté : tant que
le bot n'est pas à jour, un code donné en jeu ne sert simplement à rien (il expire au bout de 10 minutes).

### Passer de la 2.4.1 à la 2.5.0 (le salon Discord des logs du serveur)

Rien à installer chez tes amis, ta survie n'est pas touchée. La 2.5.0 ajoute le lien avec le bot Discord « le QG » :
il poste dans un salon du Discord quand le serveur démarre, s'arrête, va redémarrer, passe en maintenance, change de
version ou a planté. **Aucune commande n'y est écrite** (ni celles des joueurs, ni les tiennes), et **rien ne peut
être commandé depuis Discord** : le bot ne fait que lire.

#### 1. Installer la 2.5.0 (comme d'habitude)

Ton serveur a la 2.4.1 : la **façon simple** du haut de ce § 14 marche. Serveur allumé, remplace `plugins/LEQG.jar`
(et `leqg-pack.txt` à la racine), `leqg diag` doit dire « Nouvelle version de LEQG posée (2.5.0) … », puis
`leqg redemarrer 15m mise à jour`. Au démarrage, la console écrit, entre autres :
- `[LEQG] discord.yml absent : fichier par défaut (commenté) recréé dans plugins/LEQG/.` ;
- `[LEQG] LEQG 2.5.0 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux, loupgarou, discord.`

Tant que tu n'as pas fait la suite, le lien Discord est **éteint** : rien n'est ouvert, rien n'est noté
(`leqg diag` : `ℹ Discord : module désactivé (discord.yml : actif: false)`), et `leqg diag` finit par
**`Tout est en ordre ✔`**.

#### 2. Réserver un 3e port dédié

Comme pour le vocal et la carte (§ 6) : onglet **Accès**, **réserve un 3e port dédié** (tu en as 5, tu en utilises
2). Note son numéro, par exemple `25890` : c'est le port que le bot va appeler.

#### 3. Allumer le lien dans `discord.yml`

Onglet **Fichiers**, ouvre `plugins/LEQG/discord.yml` et change deux lignes :

```yaml
actif: true

api:
  port: 25890        # ← TON 3e port dédié
```

Enregistre, puis dans la console : **`leqg reload`**. La console doit écrire
`[LEQG] [Discord] Nouveau mot de passe pour le bot créé dans plugins/LEQG/discord/secret.txt …` puis
`[LEQG] [Discord] API ouverte sur le port 25890 (adresses autorisées : toutes).`

> Si tu lis `le port 25890 ne s'ouvre pas … déjà pris par autre chose ?` : ce n'est pas le bon numéro (ou c'est
> celui du vocal ou de la carte). Le reste de LEQG marche normalement ; corrige `port:` puis `leqg reload`.

#### 4. Le mot de passe du bot

Tape **`leqg discord secret`** : la console dit **où** est le mot de passe (`plugins/LEQG/discord/secret.txt`) et
ses **4 premiers caractères**. Il n'est jamais affiché en entier (ni dans la console, ni dans les journaux) : ouvre
ce fichier dans l'onglet **Fichiers** et **copie toute la ligne**. C'est elle que tu donneras au bot (ci-dessous).
Ne la donne à personne d'autre. Si elle a fuité : `leqg discord secret nouveau` en fabrique une autre (l'ancienne
cesse aussitôt de marcher : recopie la nouvelle dans le bot).

#### 5. Le bot se règle à part

Le bot (sur ton VPS) se règle **dans son fichier `.env`**, avec son propre guide pas à pas (INSTALLATION.md du bot) :
4 lignes, `MC_SECRET=` (la ligne copiée au point 4), `MC_HOST=` (l'adresse du serveur, comme dans Minecraft, sans le
port), `MC_GAME_PORT=` (le port du jeu) et `MC_API_PORT=` (le 3e port dédié), puis `pm2 restart bot-leqg
--update-env`. Rien d'autre à ouvrir sur le VPS.

#### 6. Vérifier

Une fois le bot relancé, dans la console : **`leqg discord diag`**. Tu dois lire
`✔ Dernière requête du bot il y a 4 s (etat, IP vue : …)` ; et `leqg diag` a la ligne
`✔ Discord : relié, le bot est passé il y a 4 s`.

- `⚠ Le bot n'est pas encore passé` : le bot est éteint, ou `MC_HOST` / `MC_API_PORT` sont faux, ou le port n'est
  pas réservé dans l'onglet Accès ;
- `Requêtes refusées : mauvais mot de passe 3` : `MC_SECRET` n'est pas exactement la ligne de `secret.txt` ;
- `L'horloge du VPS a … d'écart` : remets le VPS à l'heure (`sudo timedatectl set-ntp true`).

Facultatif, une fois que tout marche : `leqg discord diag` montre l'**IP vue** du bot. Si c'est bien l'IP de ton VPS,
tu peux la mettre dans `discord.yml` (`adresses-autorisees: ["…"]`, puis `leqg reload`) : toute autre adresse est
alors ignorée. Ne le fais pas si l'IP vue n'est pas celle de ton VPS (tu couperais le bot).

### Passer de la 2.4.0 à la 2.4.1 (BedWars : le lit à découvert et trois cartes ; la mise à jour sans couper le jeu ; la modération et la maintenance)

Pas de nouveau plugin, rien à installer chez tes amis : tout est dans le nouveau `LEQG.jar`. Ta survie (le monde, les
inventaires, les coffres de l'Ender) n'est pas touchée.

#### Installer la 2.4.1

La 2.4.0 (et les versions d'avant) **ne lit pas tout son fichier au démarrage** : si tu remplaces son `LEQG.jar`
pendant qu'elle tourne, elle va chercher des morceaux dans le nouveau fichier et se trompe. Pour cette fois, deux
façons sûres :

- **la façon d'avant** (étapes 1 à 4 ci-dessus) : arrêter le serveur (et attendre l'arrêt complet), remplacer
  `plugins/LEQG.jar` et `leqg-pack.txt` (à la racine), **rien d'autre**, puis **Démarrer** ;
- **ou, sans couper le jeu**, le dossier des mises à jour de Paper : serveur allumé, onglet **Fichiers**, dans
  `plugins`, crée un dossier **`update`** (bouton « Nouveau dossier ») et envoie le nouveau `LEQG.jar` **dedans**
  (`plugins/update/LEQG.jar`, exactement ce nom) ; ne touche pas à `plugins/LEQG.jar`. Remplace `leqg-pack.txt` à
  la racine. Puis `leqg redemarrer 15m mise à jour` : au redémarrage, Paper met lui-même le nouveau fichier à la
  place de l'ancien, avant de démarrer LEQG (et vide le dossier `update`). La 2.4.0 annonce encore « Arrêt du
  serveur » : c'est normal, Minestrator le relance tout seul.

**Tu as déjà remplacé `plugins/LEQG.jar` pendant qu'une 2.4.0 tournait ?** Pas de panique, rien n'est perdu :

- laisse faire (ou lance) le redémarrage : `leqg redemarrer` marche encore (vérifié). Si une commande répond
  « An unexpected error occurred » (ça peut arriver à `leqg diag`, `leqg info`, `leqg reload` ou au menu `/admin`
  avec l'ancien plugin en marche), utilise simplement le bouton **Redémarrer** (ou **Arrêter** puis **Démarrer**) du
  panneau ;
- à l'arrêt, la console peut écrire **quelques lignes rouges** (`NoClassDefFoundError`, « Erreur au retour de … ») :
  c'est l'ancienne version qui ne retrouve plus ses morceaux. Les mondes et `data.yml` sont quand même sauvegardés,
  et un joueur qui était aux mini-jeux à ce moment-là **retrouve sa survie et toutes ses affaires à sa prochaine
  connexion** (vérifié sur le banc).

Au démarrage, la console doit écrire, entre autres :
- `[LEQG] config.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne version
  est gardée dans plugins/LEQG/anciens/config-<date>.yml.` (`redemarrage.fin: redemarrage`, voir plus bas) ;
- `[LEQG] minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; …` (les nouveaux
  réglages du BedWars : `carte`, `grande-carte-a-partir-de`, `vote-de-la-carte`, et `joueurs-max: 16`) ;
- `[LEQG] moderation.yml absent : fichier par défaut (commenté) recréé dans plugins/LEQG/.` (les réglages de la
  maintenance, des sanctions et des écrans de déconnexion, nouveaux) ;
- `[LEQG] LEQG 2.4.1 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux, loupgarou.`

Les autres fichiers de réglages (`survie.yml`, `chat.yml`, `voix.yml`, `loupgarou.yml`) ne changent pas. Si tu avais
modifié `config.yml` ou `minijeux.yml`, il n'est pas touché : la console le dit par un avertissement, et la nouvelle
version t'attend dans `plugins/LEQG/modeles/` (ce qu'il faut y recopier : voir ci-dessous). Puis `leqg diag` doit
avoir la ligne `✔ Maintenance : désactivée (tout le monde peut entrer)` et finir par **`Tout est en ordre ✔`**.

#### Le BedWars

Au BedWars, le lit est maintenant **au milieu de la base, à découvert** (à tes amis de l'entourer de blocs ; un clic
droit sur le lit avec un bloc en main pose le bloc dessus) ; **trois cartes** (le QG, le Camping, et la grande carte
du Festival pour 7 à 16 joueurs, par équipes de deux) ; pendant le compte à rebours, chacun peut **voter pour la
carte** dans le menu de la boussole (la rangée du haut). Si tu avais modifié `minijeux.yml` : sans les nouvelles
lignes, le BedWars prend leurs valeurs par défaut, mais ton ancien `joueurs-max: 6` empêche la grande carte de se
remplir : passe-le à 16. Détails : [guide du joueur](GUIDE-JOUEUR.md) (le BedWars) et [guide de l'admin](ADMIN.md)
(§ 9, et `jeux.bedwars` dans les réglages).

#### La mise à jour sans couper le jeu

- À partir de la 2.4.1, **remplace `LEQG.jar` serveur allumé**, puis `leqg redemarrer 15m mise à jour` (la façon
  simple, en haut de ce § 14) ; `leqg diag` (et un message à ta connexion) te dit qu'une nouvelle version attend le
  redémarrage.
- **Le compte à rebours dit « Redémarrage »** : Minestrator relance tout seul un serveur arrêté par LEQG, donc
  `config.yml` passe à `redemarrage.fin: redemarrage` (les joueurs lisent « Redémarrage du serveur dans … » puis
  « Le serveur redémarre, reviens dans une minute ! »). Si tu avais modifié `config.yml`, change toi-même `fin: arret`
  en `fin: redemarrage` dans la section `redemarrage`, puis `leqg reload`. Pour un vrai arrêt : bouton **Arrêter** du
  panneau.

#### La modération et la maintenance

Deux fichiers apparaissent plus tard dans `plugins/LEQG/`, écrits par le plugin : `sanctions.yml` (à la première
sanction) et `etat-maintenance.yml` (à la première maintenance). Ta liste blanche et tes bans de Minecraft ne
changent pas (les anciens bans gardent leur effet, avec le nouvel écran).

Nouveau pour toi (détails : [guide de l'admin](ADMIN.md), § 2) :
- **`maintenance 30m mise à jour`** dans la console : seuls les ops entrent, les autres voient « Le QG est en
  maintenance » avec la raison et l'heure de retour ; elle se lève toute seule au bout de 30 minutes, ou avec
  **`maintenance off`**. Elle reste active si tu redémarres entre-temps : pratique pour une mise à jour.
- **`/leqg maintenance`** en jeu ouvre un menu : tu choisis **combien de temps** (15 min, 30 min, 1 h, 2 h ou sans
  fin), puis **ce que fait le serveur** :
  - **Rester allumé** : la maintenance commence tout de suite, le serveur reste allumé et seuls les ops restent ;
  - **Redémarrer** : compte à rebours d'1 minute pour tout le monde, puis les joueurs partent avec l'écran de
    maintenance et le serveur redémarre tout seul… **toujours en maintenance** : le bon choix pour une mise à jour ;
  - **Arrêter** : pareil, mais le serveur s'arrête. Minestrator le relance quand même tout seul (en maintenance) :
    pour qu'il reste vraiment éteint, clique **Arrêter** dans le panneau.

  Dans la console, la même chose en texte : `leqg maintenance 1h redemarrer mise à jour` (la durée d'abord, puis
  `rester`, `redemarrer` ou `arreter`, puis la raison). Le bouton **⚒ Maintenance** du menu `/admin` ouvre le même
  menu.
- **La maintenance reste active à chaque redémarrage** (même après un plantage) tant que son heure de fin n'est pas
  passée ; sans fin, jusqu'à `maintenance off`.
- **`leqg redemarrer`** : tu choisis maintenant ce qui se passe à la fin. En jeu, `/leqg redemarrer` ouvre un menu
  (dans combien de temps, puis **Redémarrer**, **Arrêter** ou **Maintenance**). En texte : `leqg redemarrer 15m mise
  à jour` marche comme avant (redémarrage) ; `leqg redemarrer 10m arreter` ; `leqg redemarrer 10m maintenance 1h`
  (à la fin, le serveur reste allumé et passe en maintenance pour 1 heure). Les joueurs voient ce qui arrive :
  « Maintenance du serveur dans 0:45 ».
- **`kick`**, **`ban Pseudo 3j raison`** (ou sans durée : définitif), **`unban`**, **`warn Pseudo raison`**,
  **`sanctions Pseudo`** : de beaux écrans en français au lieu de « You have been kicked » ; les boutons Expulser et
  Bannir du menu `/admin` proposent maintenant des raisons et des durées prêtes, et il y a un bouton **⚒ Maintenance**.
- Si tu remplis `discord: "…"` dans `config.yml`, le lien s'affiche en bas de chaque écran.

### Passer de la 2.3.1 à la 2.4.0 (le Loup-Garou en temps réel, joué dans votre survie)

Fais seulement les étapes 1 à 4 ci-dessus : remplacer `plugins/LEQG.jar` et `leqg-pack.txt`, **rien d'autre**. Pas
de nouveau plugin, rien à installer chez tes amis. Ta survie (le monde, les inventaires, les coffres de l'Ender, les
effets, l'expérience) n'est pas touchée.

Au démarrage (étape 4), la console doit écrire, entre autres :
- `[LEQG] loupgarou.yml absent : fichier par défaut (commenté) recréé dans plugins/LEQG/.` (les réglages du
  Loup-Garou, nouveaux) ;
- `[LEQG] Module 'loupgarou' activé.` ;
- `[LEQG] LEQG 2.4.0 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux, loupgarou.`

Les autres fichiers de réglages (`config.yml`, `survie.yml`, `chat.yml`, `voix.yml`, `minijeux.yml`) ne changent pas
avec cette version. Puis `leqg diag` doit finir par **`Tout est en ordre ✔`** (avec, dans la partie du Loup-Garou,
`✔ Loup-Garou : aucune partie` et `ℹ Pas encore de mairie : un joueur la pose avec /mairie avant la première
partie` : ce n'est pas une erreur).

Ce que tes amis voient : rien tant que personne ne lance de partie. Pour jouer (6 ou 7 joueurs, 1 h à 1 h 30) :
chacun tape `/maison` **dans** sa maison puis `/entree` **devant sa porte**, quelqu'un pose la mairie avec `/mairie`,
puis `/lg creer`, `/lg rejoindre` pour les autres et `/lg lancer`. Les règles : [guide du joueur](GUIDE-JOUEUR.md),
§ 10, et `/lg regles` en jeu. Pour toi : [guide de l'admin](ADMIN.md), § 10 (ce qui est coupé pendant la partie,
`/lg pause` et `/lg reprendre`, ce qui se passe après un redémarrage).

> ⚠️ Pendant une partie, **le lit ne fait plus passer la nuit pour personne** (même ceux qui ne jouent pas), et le
> talkie-walkie normal, `!`, `/g`, `/msg` et les groupes du vocal sont coupés pour les joueurs de la partie. Tout
> revient à la fin de la partie. Si le serveur redémarre pendant une partie, elle attend : tape `/lg reprendre` quand
> tout le monde est revenu.

### Passer de la 2.3.0 à la 2.3.1 (changer de skin en jeu, et la version du serveur dans la liste et dans Tab)

1. Télécharge le nouveau pack (§ 4) et **SkinsRestorer 15.12.6** :
   <https://cdn.modrinth.com/data/TsLS8Py5/versions/ziIzW16f/SkinsRestorer.jar> (gratuit, très connu ; rien à installer
   chez tes amis : leur pack ne change pas).
2. Arrête le serveur (ou `leqg redemarrer 5m mise à jour`) et **attends l'arrêt complet**.
3. Onglet **Fichiers**, dossier `plugins` : remplace `LEQG.jar` (et `leqg-pack.txt` à la racine), **et ajoute
   `SkinsRestorer.jar`**. Rien d'autre.
4. Démarre. La console doit écrire, entre autres : `[SkinsRestorer] Enabling SkinsRestorer v15.12.6` et
   `[LEQG] LEQG 2.3.1 prêt (édition Survie)…` ; puis `leqg diag` → **`Tout est en ordre ✔`**. (Un avertissement
   de SkinsRestorer « Failed to get release info from api.github.com » n'est pas grave : il ne vérifie que les mises
   à jour.)

Ce que tes amis voient :
- **`/skins`** : un menu de skins (une grande liste de skins conseillés, et ceux que tu ajoutes) ; un clic, et le
  skin change **tout de suite**, sans se reconnecter. **`/skin set <pseudo>`** prend le skin de n'importe quel joueur
  Minecraft (par exemple `/skin set Dream`), **`/skin clear`** remet le sien. Les messages sont en français.
- Pour ajouter tes propres skins au menu (dans la console) : `sr createcustom <nom> <pseudo ou lien d'une image de
  skin>`, par exemple `sr createcustom pirate Notch`.
- Dans la liste des serveurs, au bout de la 1re ligne de la description : `· v2.3.1` ; en bas de Tab :
  `LEQG 2.3.1 · Minecraft 26.3`. Rien à régler (ta ligne `motd` de server.properties n'est pas modifiée ; si tu
  veux la version ailleurs dans la ligne, écris `{version}` à l'endroit voulu).

### Passer de la 2.2.1 à la 2.3.0 (deux nouveaux mini-jeux, le BedWars et le Build Battle, et la couleur de chacun dans Tab)

Fais seulement les étapes 1 à 4 ci-dessus : remplacer `plugins/LEQG.jar` et `leqg-pack.txt`, **rien d'autre**. Pas de
nouveau plugin, pas de carte à envoyer : les deux cartes (« QG » pour le BedWars, « le QG dans les nuages » pour le
Build Battle) sont dessinées par le plugin à chaque partie, dans un monde à part qui est effacé à la fin. Ta survie
(le monde, les inventaires, les coffres) n'est pas touchée.

Au démarrage (étape 4), la console doit écrire, entre autres :
- `[LEQG] minijeux.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne
  version est gardée dans plugins/LEQG/anciens/minijeux-….yml.` (les réglages des deux nouveaux jeux) ;
- `[LEQG] [minijeux] Salon prêt : monde leqg_minijeux (./world/dimensions/leqg/minijeux), 4 jeux (spleef, bedwars,
  buildbattle, essai).` ;
- `[LEQG] LEQG 2.3.0 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux.`

Les autres fichiers de réglages (`config.yml`, `survie.yml`, `chat.yml`, `voix.yml`) ne changent pas avec cette
version. Puis `leqg diag` doit finir par **`Tout est en ordre ✔`**.

Ce que tes amis voient : dans la boussole du salon, deux nouveaux jeux, **BedWars** et **Build Battle** (2 à 6
joueurs chacun ; règles : [guide du joueur](GUIDE-JOUEUR.md), § 9). Pour les essayer **seul** : prends le jeu dans la
boussole puis tape `leqg minijeux lancer bedwars` (ou `buildbattle`) : c'est un entraînement. Les réglages (équipes
de deux au BedWars, temps de construction, liste des thèmes du Build Battle…) sont dans `plugins/LEQG/minijeux.yml`
([guide de l'admin](ADMIN.md), § 9), puis `leqg reload`.

Nouveau aussi en survie : chaque joueur a **sa couleur** sur la barre de repérage (les petits points au-dessus de la
barre d'expérience qui montrent où sont les autres), et la liste des joueurs (Tab) affiche « ● Pseudo » de cette
couleur : on sait qui est qui. `/couleur` donne la couleur de chacun, `/couleur rose` (par exemple) change la sienne si
personne ne l'a. Les couleurs sont données toutes seules à la première connexion après la mise à jour.

### Passer de la 2.2.0 à la 2.2.1 (des sons de radio bien plus discrets : de vrais sons de talkie-walkie)

Fais seulement les étapes 1 à 4 ci-dessus : remplacer `plugins/LEQG.jar` et `leqg-pack.txt`, **rien d'autre**. Ta
survie et les mini-jeux ne sont pas touchés.

Au démarrage (étape 4), la console doit écrire, entre autres :
- `[LEQG] voix.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne version
  est gardée dans plugins/LEQG/anciens/voix-….yml.` (les nouveaux sons de la radio) ;
- `[LEQG] LEQG 2.2.1 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux.`

Les autres fichiers de réglages (`config.yml`, `survie.yml`, `chat.yml`, `minijeux.yml`) ne changent pas avec cette
version. Puis `leqg diag` doit finir par **`Tout est en ordre ✔`**, avec dans la partie « Module voice » la ligne
`ℹ Sons de la radio : « clic » (60 ms) au début et « clic » (285 ms) à la fin, volume 0.18 (15 dB plus bas qu'une
voix normale)`.

Ce que tes amis entendent à la radio : plus de « kshh » ni de « kshhhh » (trop forts), mais un petit **déclic** juste
avant la voix et un « déclic… déclic » quand celui qui parle lâche sa touche : de vrais sons de talkie-walkie
enregistrés, bien plus bas qu'une voix. Celui qui parle entend seulement deux tout petits clics, quand il commence
et quand il a fini. `leqg voix test` (en jeu) te fait entendre tout ça.

Pour régler (guide de l'admin, `voix.yml` → `radio.sons`) : `volume: 0.18` (plus bas : 0.1 ; plus net : 0.25), et
`debut:` / `fin:` : `clic` (le déclic), `bip` (le célèbre « bip-bip-bip » de fin des talkies-walkies Cobra) ou
`aucun`, puis `leqg reload`. Si tu avais modifié `voix.yml`, LEQG n'y touche pas (⚠ « … version plus récente » dans
`leqg diag`) : les nouveaux sons marchent quand même (ils sont dans le plugin), avec les réglages par défaut ; pour
avoir le nouveau fichier commenté, supprime `plugins/LEQG/voix.yml`, tape `leqg reload` et refais tes changements.

### Passer de la 2.1.0 à la 2.2.0 (le salon des mini-jeux et le Spleef, sans toucher à la survie)

Fais seulement les étapes 1 à 4 ci-dessus : remplacer `plugins/LEQG.jar` et `leqg-pack.txt`, **rien d'autre**. Pas de
nouveau plugin, pas de carte à envoyer, pas de port en plus, pas de réglage à changer : le salon des mini-jeux est un
autre monde du même serveur, que LEQG crée tout seul au premier démarrage (dans `world/dimensions/leqg/minijeux/`). Ta
survie (le monde, les inventaires, les coffres) n'est pas touchée.

Au démarrage (étape 4), la console doit écrire, entre autres :
- `[LEQG] minijeux.yml absent : fichier par défaut (commenté) recréé dans plugins/LEQG/.` (le nouveau fichier de
  réglages des mini-jeux, § 9 du [guide de l'admin](ADMIN.md)) ;
- `[LEQG] [minijeux] Salon prêt : monde leqg_minijeux (./world/dimensions/leqg/minijeux), 2 jeux (spleef, essai).` ;
- `[LEQG] LEQG 2.2.0 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux.` ;
- et, de GravesX, `Compatibility: World "leqg_minijeux" has keep_inventory set to true, Graves will not be created
  here…` : c'est voulu (pas de tombe aux mini-jeux).

Les autres fichiers de réglages (`config.yml`, `survie.yml`, `chat.yml`, `voix.yml`) ne changent pas avec cette
version. Puis `leqg diag` doit finir par **`Tout est en ordre ✔`**, avec une partie « Coffres de survie (mini-jeux) »
(« ✔ Coffres : dossier plugins/LEQG/minijeux/coffres accessible… ») et une partie « Module minijeux »
(« ✔ Salon : monde leqg_minijeux chargé… »).

Ce que tes amis voient :
- quelques secondes après l'accueil, une ligne grise : « 🎮 Envie d'une pause ? /minijeux : des mini-jeux entre potes
  (tes affaires de survie restent au chaud). » ;
- `/minijeux` (après 5 secondes sans bouger) les emmène au salon, une grande plateforme flottante, avec une boussole
  (le menu des jeux) et un lit (le retour) ; `/survie` les ramène exactement où ils étaient, avec exactement leurs
  affaires. Le [guide du joueur](GUIDE-JOUEUR.md) (§ 9) explique tout ;
- dans le menu, le premier jeu : le **Spleef** (2 à 6 joueurs) : des étages de neige, une pelle qui casse la neige
  d'un coup, des boules de neige ; on fait tomber les autres, le dernier debout gagne la manche, et celui qui gagne le
  plus de manches gagne la partie (règles : guide du joueur, § 9). Toi, tu y vois aussi une plateforme d'essai
  (réservée aux admins).

Pour toi (guide de l'admin, § 9) : pour essayer le Spleef **seul**, prends-le dans la boussole puis tape
`leqg minijeux lancer spleef` (une partie d'entraînement) ; `leqg minijeux fermer` (et `ouvrir`) pour fermer les
départs un moment,
`leqg minijeux renvoyer tous` pour ramener tout le monde en survie, et `leqg coffre <joueur>` pour voir les coffres de
survie d'un joueur. Au redémarrage (`leqg redemarrer`, bouton **Arrêter**), ceux qui sont aux mini-jeux rentrent
d'abord en survie avec leurs affaires. **Les sauvegardes SmartBackup™ restent à restaurer en entier** (le monde et
`plugins/LEQG` ensemble, comme elles le font) : un joueur aux mini-jeux a son coffre dans `plugins/LEQG` et son
marqueur dans `world`.

### Passer de la 2.0.1 à la 2.1.0 (talkie-walkie en 3D, vrais bruits de radio, compte à rebours, menu admin)

Fais seulement les étapes 1 à 4 ci-dessus : remplacer `plugins/LEQG.jar` et `leqg-pack.txt`, **rien d'autre à
envoyer**. Le pack de ressources du talkie-walkie en 3D n'est pas sur ton serveur : LEQG donne à chaque joueur son
adresse sur GitHub, et c'est son jeu qui le télécharge (moins de 40 Ko). Ne touche pas non plus à
`server.properties` : si tu as mis le pack de Dungeons and Taverns (§ 7), il reste, et les deux packs marchent
ensemble.

Au démarrage (étape 4), la console doit écrire, entre autres :
- `[LEQG] config.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne version
  est gardée dans plugins/LEQG/anciens/config-….yml.` : ce sont les réglages du pack de ressources et du compte à
  rebours (section `redemarrage`). La même ligne pour
  `voix.yml` (les bruits de radio) et pour `survie.yml` (l'accueil parle du talkie-walkie en 3D) ;
- `[LEQG] LEQG 2.1.0 prêt (édition Survie) — modules actifs : survie, chat, voice.`

Puis `leqg diag` doit finir par **`Tout est en ordre ✔`**, avec dans la partie « Module voice » les lignes
`✔ Pack de ressources LEQG proposé à la connexion (facultatif) — celui de cette version : https://github.com/…`
et `ℹ Grésillement de la radio : « kshh » 80 ms à l'ouverture, « kshhhh » 200 ms à la fin, volume 0.35` (avec le
pack 2.2.1 : `ℹ Sons de la radio : « clic » (60 ms) au début…`, voir plus haut).

Ce que tes amis voient à leur prochaine connexion :
- la question « Ce serveur recommande l'utilisation d'un pack de ressources personnalisé… » avec « Le pack LEQG
  ajoute le vrai talkie-walkie en 3D. » : **Oui** (conseillé) ; **Non** marche aussi (le talkie-walkie garde l'air
  d'un éclat d'écho) ;
- si tu as mis le pack de Dungeons and Taverns, ceux qui y avaient déjà répondu **Oui** reçoivent le pack LEQG sans
  question ; ceux qui avaient répondu **Non** ne le reçoivent pas : pour l'avoir, **Multijoueur** → sélectionner
  LEQG → **Modifier** → **Packs de ressources : Activés** → **Terminé**, puis se reconnecter ;
- leurs talkie-walkies déjà fabriqués prennent l'apparence 3D tout seuls (même canal, même état), et le nom dit
  « (allumé) » ou « (éteint) » ;
- à la radio, plus de « bip » : un « kshh » juste avant la voix et un « kshhhh » quand celui qui parle lâche sa
  touche, comme un vrai talkie-walkie (depuis la 2.2.1 : un petit déclic, bien plus discret). `leqg voix test` (en
  jeu) te les fait entendre.

Pour toi, deux nouveautés (§ 13 et [guide de l'admin](ADMIN.md), § 3) : `leqg redemarrer 10m mise à jour` (compte
à rebours pour tout le monde, puis sauvegarde et arrêt ; `leqg redemarrer annuler` pour l'annuler) et, en jeu, le
menu admin **`/admin`**.

Si tu avais modifié `config.yml`, `voix.yml` ou `survie.yml`, LEQG n'y touche pas (⚠ « … version plus récente » dans
`leqg diag`) : pour prendre la nouvelle version, supprime ce fichier dans `plugins/LEQG`, tape `leqg reload`, et
refais tes changements dedans. Sans la nouvelle version de `config.yml`, le pack est quand même proposé (avec les
réglages par défaut de cette version).

### Passer de la 2.0.0 à la 2.0.1 (vocal à 25 blocs, talkie-walkie tout simple, nuit pour tout le monde)

Fais les étapes 1 à 4 ci-dessus, avec en plus, **pendant que le serveur est arrêté** (après l'étape 2) :

- onglet **Fichiers** → `plugins/voicechat/voicechat-server.properties` → ouvre-le pour le modifier, et mets
  exactement ces deux lignes (avec le pack 2.0.0, elles valaient `48.0` et `16.0` ; si tu les as déjà changées à la
  main, corrige-les pour qu'elles disent bien ceci) :
  ```
  max_voice_distance=25.0
  whisper_distance=4.0
  ```
  Ne touche à rien d'autre, surtout pas à la ligne `port=` (ton port dédié du § 6). Enregistre.

Au démarrage (étape 4), la console doit écrire, entre autres :
- `[LEQG] voix.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne version
  est gardée dans plugins/LEQG/anciens/voix-….yml.` : c'est la nouvelle recette du talkie-walkie. La même ligne
  pour `survie.yml` : le message d'accueil des nouveaux joueurs donne la recette, et la nuit ne passe plus que si
  tout le monde dort ;
- `[LEQG] Sommeil : 100 % des joueurs de world doivent dormir pour passer la nuit (gamerule
  players_sleeping_percentage 33 → 100, …)`, et la même chose pour `world_nether` et `world_the_end` (pas de ligne
  pour un monde où tu avais déjà tapé `gamerule players_sleeping_percentage 100`) ; tu n'as plus à retaper cette
  commande après un redémarrage ;
- `[LEQG] LEQG 2.0.1 prêt (édition Survie) — modules actifs : survie, chat, voice.` ;
- `[LEQG] Serveur vocal prêt : talkie-walkie, écoute admin et mute vocal opérationnels (voix 25 blocs, chuchotement
  4 blocs).` (si tu lis autre chose que `voix 25 blocs`, par exemple 48 comme avec la 2.0.0, le fichier du vocal
  n'a pas été enregistré : arrête le serveur et recommence).

Puis `leqg diag` doit finir par **`Tout est en ordre ✔`**, avec les lignes `✔ Serveur vocal démarré — voix 25
blocs, chuchotement 4 blocs` et `✔ Recette du talkie-walkie enregistrée : un bâton au-dessus d'une planche de
n'importe quel bois (dans l'inventaire ou à l'établi)`. Les talkie-walkies déjà fabriqués restent tels quels (même
canal). Si tu avais modifié `voix.yml` ou `survie.yml`, LEQG n'y touche pas : `leqg diag` le signale par un ⚠ « …
version plus récente » ; pour prendre la nouvelle version, supprime ce fichier (dans `plugins/LEQG`) puis tape
`leqg reload`, et refais tes changements dedans.

---

## 15. Dépannage

| Problème | Que faire |
|---|---|
| « You are not whitelisted on this server! » | `whitelist add Pseudo` dans la console, avec le pseudo **exact**. |
| « Outdated client! Please use 26.3 » / « Outdated server! I'm still on 26.3 » | Le joueur n'est pas en **26.3** : il doit lancer l'instance LEQG du pack. |
| Le serveur ne démarre pas, la console parle de Java ou de « class file version » | Java n'est pas en **25** : § 2, étape 3. |
| Le serveur s'arrête tout de suite, la console parle d'**EULA** | Accepte le CLUF de Minecraft : `eula=true` dans `eula.txt` (onglet **Fichiers**), puis redémarre (§ 2, étape 4). |
| Pas de ligne `Found new data pack file/…` au démarrage qui a créé le monde (§ 9), ou `datapack list` ne cite pas les trois fichiers | Les datapacks n'étaient pas dans `world/datapacks` quand le monde a été créé : le monde est sans eux. Si personne n'a encore joué, recommence le monde (ligne suivante). |
| Recommencer le monde (datapacks oubliés, point d'apparition qui ne vous plaît pas…) | **Seulement avant de jouer** : tout ce qui a été construit ou ramassé serait perdu. Si une pré-génération est en cours, tape d'abord `chunky cancel` puis `chunky confirm`. Arrête le serveur, refais le § 3 (supprime `world`, remets les trois datapacks ; change ou vide la ligne `level-seed=` pour un autre monde), redémarre, vérifie (§ 9), puis refais la pré-génération (§ 11). |
| Vocal « non connecté » (icône barrée) | Vérifie la ligne `Voice chat server started at port …` dans la console : ce doit être le port dédié de l'onglet **Accès** (§ 6). Puis le joueur ouvre les réglages du vocal (touche **V**) et vérifie son micro. `leqg diag voice` dit si le vocal du serveur tourne. |
| La carte ne s'ouvre pas dans le navigateur | Cherche dans la console `Le serveur Web interne fonctionne sur l'adresse 0.0.0.0:…` : ce doit être ton port de carte de l'onglet **Accès** (§ 6). Ouvre `http://` + l'adresse **IP** du serveur + `:` + ce port (pas `https`). |
| La console écrit `[squaremap] Le serveur Web interne n'a pas démarré` et `BindException: Address already in use` | Ce port est déjà pris. Choisis un autre port libre dans l'onglet **Accès**, mets-le sur la ligne `port:` de `plugins/squaremap/config.yml`, puis tape `squaremap reload` dans la console : la carte redémarre sans redémarrer le serveur. Donne la nouvelle adresse à tes amis. |
| La carte est vide, ou ne montre qu'un petit carré | Elle ne montre que ce qui a déjà été exploré ou pré-généré : lance la pré-génération (§ 11). `squaremap fullrender minecraft:overworld` (console) redessine toute la surface déjà créée. |
| En jeu, `/squaremap link` donne une adresse en `http://localhost:8080…` | Normal, ce lien ne marche pas ici : l'adresse de la carte est celle du § 9, étape 8. |
| Pendant la pré-génération, un joueur qui explore loin voit le monde apparaître très lentement | `chunky pause` dans la console, puis `chunky continue` plus tard, quand personne ne joue (§ 11). |
| Le serveur se fige quelques secondes, la console écrit « The server has not responded for 10 seconds! » | Une recherche de construction lointaine (la commande `locate`, ou une carte d'exploration de Dungeons and Taverns qu'un joueur déplie) : ce n'est pas un plantage, ça repart tout seul. |
| Un plugin manque dans `plugins` (rouge ou absent) | Vérifie les noms et l'emplacement des fichiers (§ 4 et § 5), puis redémarre. |
| `leqg diag` montre une erreur | Lis la ligne ✘ : elle dit quoi faire. Le guide de l'admin détaille chaque cas. |
| Les joueurs non-op ne peuvent rien casser, poser ni ouvrir près du point d'apparition (« … est sous la protection de la zone d'apparition ») | Mets `spawn-protection=0` dans `server.properties` (§ 7), puis redémarre. |
| Ça rame | `spark tps` dans la console (20 = parfait), puis `leqg diag perf` : il mesure pendant 10 s et écrit le résultat (TPS, part de LEQG) dans la console. Une pré-génération en cours ralentit l'arrivée du terrain neuf : `chunky pause` (§ 11). Vérifie que l'offre est bien une MyBox **8 Go** et que ses 8 Go sont donnés à ce serveur (§ 1, étape 4). Une RAM presque pleine dans les statistiques du panneau est normale : Java garde la mémoire qu'on lui donne. |
| Revenir en arrière après une erreur | Onglet **Sauvegardes** → restaurer un point SmartBackup™ (§ 13). |

---

## 16. Le coût et comment arrêter de payer

- **≈ 13,99 € par mois** pour la MyBox 8 (prix TTC affiché par Minestrator au 28/11/2026, à vérifier lors de la
  commande). Il n'y a pas de fin de partie prévue : vous jouez aussi longtemps que vous voulez, au même prix chaque
  mois.
- L'abonnement se renouvelle tout seul chaque mois : pour arrêter, **annule le renouvellement automatique** dans ton
  espace client (sans frais ; le serveur reste à toi jusqu'à la fin du mois payé).
- Avant d'arrêter, si vous voulez garder le monde : arrête le serveur, puis onglet **Fichiers** → coche le dossier
  `world` (et `plugins`, pour garder aussi les réglages et les données de LEQG) → bouton **Compresser** en bas de la
  page → **Créer**. Ensuite, clic droit sur l'archive → **Télécharger**.

---

## Ce qui a été vérifié avant de t'envoyer ce guide

Le serveur de ce guide (Paper 26.3 avec Java 25, le pack LEQG 2.0.0, Simple Voice Chat 2.6.27, GravesX 2026.4.9.3,
Chunky 1.5.66, squaremap 1.4.4 et les trois datapacks) est exactement celui qui a été testé sur des serveurs de
test réglés comme une MyBox 8, avec des joueurs simulés et un vrai client Minecraft 26.3 : création du monde avec
les datapacks, tableau à droite, liste des joueurs, accueil, sommeil, chat et vocal, tombes dans les trois
dimensions, carte web dans un navigateur, pré-génération avec pause, reprise et redémarrage. Les étapes de ce guide
ont aussi été rejouées à la lettre sur un serveur qui imite celui de Minestrator (Paper 26.3 build 264, Java 25, un
port pour le jeu, un pour le vocal et un pour la carte), avec un vrai client. Ce qui est propre à Minestrator (les
onglets du panneau, les ports dédiés) vient de sa documentation : je ne pouvais pas me connecter à ton panneau pour
le vérifier moi-même.

La mise à jour 2.0.1 (§ 14 : talkie-walkie avec un bâton et une planche, vocal à 25 blocs) a été rejouée sur un
serveur de test parti du pack 2.0.0 avec les trois datapacks : `voix.yml` et `survie.yml` remplacés tout seuls,
`leqg diag` « Tout est en ordre ✔ », le talkie-walkie fabriqué dans l'inventaire et à l'établi avec un vrai client,
un talkie-walkie de la 2.0.0 toujours allumé sur son canal, et les recettes de Minecraft (épée et pelle en bois,
bâtons, torches, pancartes) toujours les mêmes. Le vocal a été écouté avec un vrai client après la mise à jour : un
joueur qui parle juste en deçà des 25 blocs s'entend encore (faiblement), plus du tout juste au-delà ; un joueur qui
chuchote s'entend en deçà des 4 blocs, plus du tout au-delà.

La mise à jour 2.1.0 (§ 14 : talkie-walkie en 3D, bruits de radio, compte à rebours, menu admin) a été rejouée de
la même façon, en partant du pack 2.0.1 : serveur arrêté, `plugins/LEQG.jar` et `leqg-pack.txt` remplacés,
démarrage. `config.yml`, `voix.yml` et `survie.yml` ont été remplacés tout seuls, `leqg diag` a fini par « Tout est
en ordre ✔ », et un talkie-walkie de la 2.0.1 a pris son apparence 3D. Avec un vrai client : la question du pack
(Oui puis, une autre fois, Non), le talkie-walkie éteint puis allumé, chaque partie du menu `/admin` et ses
boutons, et un compte à rebours de 2 minutes suivi jusqu'au bout (chat, barre en haut de l'écran, chiffres en
grand, puis l'écran « Le serveur s'arrête pour un moment » et l'arrêt du serveur).

La mise à jour 2.2.0 (§ 14 : le salon des mini-jeux) a été rejouée de la même façon, en partant du pack 2.1.0 avec
un joueur qui avait des diamants, une émeraude dans son coffre de l'Ender et 9 niveaux d'expérience : serveur arrêté,
`plugins/LEQG.jar` et `leqg-pack.txt` remplacés, démarrage. La console a écrit les lignes du § 14, `minijeux.yml` a
été créé, `leqg diag` a fini par « Tout est en ordre ✔ », et le joueur a tout retrouvé, avant comme après un aller-retour
au salon. Avec un vrai client : le salon, la boussole, le lit, une partie d'essai avec un ami, et `/survie` qui rend
le tableau de droite, le talkie-walkie en 3D, les objets, le coffre de l'Ender et la position. Les départs et retours
ont aussi été testés avec des joueurs simulés dans les pires cas : six joueurs en même temps, déconnexion au salon,
arrêt du serveur, plantage à chaque étape d'un passage, fichier abîmé ; les mini-jeux n'ont jamais fait perdre ni
dupliquer un objet (un plantage ramène, comme toujours, à la dernière sauvegarde du monde).

La mise à jour 2.4.1 (§ 14 : le BedWars à trois cartes) a été rejouée de la même façon, en partant du pack 2.4.0
publié, avec un joueur qui avait 12 diamants, 9 niveaux et une vision de nuit infinie : serveur arrêté,
`plugins/LEQG.jar` et `leqg-pack.txt` remplacés, démarrage. La console a écrit les lignes du § 14 (`minijeux.yml` mis
à jour, l'ancien gardé dans `anciens/`), `leqg diag` a fini par « Tout est en ordre ✔ », le joueur a tout retrouvé,
et des parties de BedWars ont été jouées jusqu'à la victoire sur ce serveur mis à jour, sur les trois cartes.

La mise à jour 2.2.1 (§ 14 : les sons de la radio) a été rejouée à partir du pack 2.2.0 publié : serveur arrêté,
`plugins/LEQG.jar` et `leqg-pack.txt` remplacés, démarrage. `voix.yml` a été remplacé tout seul (l'ancien, identique à
celui de la 2.2.0, gardé dans `plugins/LEQG/anciens/`), `leqg diag` a fini par « Tout est en ordre ✔ ». Puis des
joueurs simulés, avec de faux clients vocaux, ont parlé à la radio avec une voix artificielle de niveau normal : le
déclic arrive juste avant la voix et le « déclic… déclic » juste après, chez ceux qui écoutent seulement, 15 dB plus
bas que la voix (mesuré comme une oreille, en sonie) ; l'ancien grésillement n'était que 6 à 9 dB plus bas. Le style
« bip », l'ancien grésillement remis et les sons coupés ont été essayés avec `leqg reload`. Personne n'a pu les écouter
avec des oreilles (pas de carte son sur les serveurs de test) : dis-moi s'ils te plaisent.

Avec le **Spleef**, la mise à jour a été rejouée encore une fois avec le pack 2.2.0 final : pack 2.1.0, un joueur
avec des diamants, du pain, une émeraude dans son coffre de l'Ender et 9 niveaux ; serveur arrêté, `plugins/LEQG.jar`
et `leqg-pack.txt` remplacés, démarrage : la console a écrit les lignes du § 14 (dont « 2 jeux (spleef, essai) »),
`leqg diag` « Tout est en ordre ✔ ». Ce joueur et un vrai Minecraft en français ont fait une file d'attente
(« la partie commence dans 30 s (2 joueurs) »), puis deux parties de Spleef en deux manches (titres des manches,
compte à rebours, « LEQGTest gagne ! », bilan, « Victoires : 1 » au salon) ; au retour en survie, chacun avait
exactement ses affaires. Le Spleef a aussi été joué par des joueurs simulés dans les pires cas : abandon en pleine
manche, déconnexion, `leqg redemarrer` et plantage du serveur en pleine partie : chacun a retrouvé sa survie intacte,
et l'arène a été supprimée.
