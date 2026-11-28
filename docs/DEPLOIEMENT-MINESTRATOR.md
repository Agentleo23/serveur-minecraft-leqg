# 🛠️ Installer LEQG « La Brume » sur Minestrator, de la commande au début de la partie

Ce guide part de zéro : tu commandes le serveur, tu le prépares dans le panneau de Minestrator, tes amis
installent le jeu, et la partie commence. Compte **30 à 45 minutes** la première fois. Aucune connaissance
technique n'est nécessaire : tout se fait dans le navigateur, avec le panneau de Minestrator.

> ℹ️ Les noms des onglets et des boutons viennent de la documentation et du blog de Minestrator ; le libellé exact
> peut varier un peu dans ton panneau. Je décris toujours le but de l'étape pour que tu t'y retrouves.

---

## 0. Le résumé

| Question | Réponse |
|---|---|
| Qu'est-ce que j'achète ? | **Une MyBox 8 (8 Go de RAM)** chez [Minestrator](https://minestrator.com), payée au mois (13,99 € TTC par mois au 28/11/2026 : vérifie le prix affiché), sans engagement : l'abonnement se renouvelle chaque mois et s'annule à tout moment. Rien d'autre : les plugins et le pack des joueurs sont gratuits. |
| Pourquoi 8 Go ? | Le serveur utilise environ 5 Go avec 6 joueurs (mesuré). 4 Go ne suffisent pas. |
| Et les joueurs ? | Chaque joueur (toi compris) doit avoir **Minecraft: Java Edition** et installer le pack LEQG ([guide du joueur](GUIDE-JOUEUR.md)). |
| Allumé quand ? | **En permanence** : tes amis peuvent jouer quand ils veulent, même sans toi. Le prix ne change pas. |
| Sauvegardes ? | **Automatiques** : SmartBackup™ de Minestrator, incluse dans les MyBox (une par heure sur les dernières 24 h, puis de plus en plus espacées, sur 30 jours ; restauration en un clic). |
| Mises à jour de LEQG ? | À la main (2 minutes), seulement quand je publie une nouvelle version : voir le [§ 12](#12-mettre-à-jour-leqg). |

Ce que tu vas mettre sur le serveur :

| Quoi | Version | D'où |
|---|---|---|
| Paper (le serveur Minecraft) | **26.3**, dernier build | onglet **Versions** du panneau |
| Java | **25** | **Paramètres** → **Hébergement** du panneau (§ 2) |
| Le pack LEQG : plugin LEQG + réglages du vocal et des tombes + icône | dernier pack publié | [`dist/leqg-server-pack.zip`](https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/leqg-server-pack.zip) |
| Simple Voice Chat (vocal de proximité) | **bukkit-2.6.27** (la même que le pack des joueurs) | [lien direct Modrinth](https://cdn.modrinth.com/data/9eGKb6K1/versions/3Br8wxJY/voicechat-bukkit-2.6.27.jar) |
| GravesX (tombes) | **2026.4.9.3** | [lien direct Modrinth](https://cdn.modrinth.com/data/vCFaodCy/versions/4n77mgrV/GravesX-2026.4.9.3.jar) |

---

## 1. Commander le serveur

1. Va sur <https://minestrator.com>, ouvre les offres **MyBox** et choisis la **MyBox 8** (8 Go de RAM ; la MyBox
   classique, pas la MyBoxPerf, plus chère). N'ajoute pas d'option (IP dédiée, LiveMap) : elles ne servent pas ici.
2. Choisis une durée d'**un mois** et paie. Par carte ou PayPal, c'est un abonnement qui se renouvelle tout seul
   chaque mois : tu peux l'annuler à tout moment dans ton espace client (voir le § 14).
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

## 3. Effacer le monde de test

Ce premier démarrage a créé un monde vide sans LEQG. L'aventure doit commencer sur un monde neuf, créé avec le plugin :

1. Onglet **Fichiers** (le gestionnaire de fichiers, « WebSFTP »).
2. Supprime le dossier **`world`** (coche-le puis **Supprimer**, ou clic droit → **Supprimer**). Avec Paper 26.3,
   c'est le seul dossier de monde : le Nether et l'End sont rangés dedans (si tu vois aussi `world_nether` ou
   `world_the_end`, supprime-les aussi).

C'est sans risque : il n'y a encore rien dedans.

---

## 4. Envoyer le pack LEQG

1. Sur ton PC, télécharge le pack :
   **<https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/leqg-server-pack.zip>**
   (fichier `leqg-server-pack.zip`, environ 1 Mo).
2. Dans l'onglet **Fichiers**, à la **racine** du serveur (le dossier où il y a `server.properties`) : envoie
   `leqg-server-pack.zip` (bouton d'envoi / glisser-déposer).
3. Décompresse `leqg-server-pack.zip` dans **la racine** : clic droit sur le fichier (ou coche-le et regarde le
   menu en bas de la page) → **Décompresser** (ou **Extraire**), en gardant comme destination le dossier du zip.
   Valide.
4. Vérifie que tu as maintenant, **à la racine** :
   - `plugins/LEQG.jar`
   - `plugins/GravesX/config/aa-leqg.yml` (et `config.yml`, `language/fr-FR.yml`)
   - `plugins/voicechat/voicechat-server.properties` (et `translations.properties`)
   - `server-icon.png` et `leqg-pack.txt`

   Si tout est dans un sous-dossier (par exemple `leqg-server-pack/plugins/…`), c'est que la destination n'était pas
   la racine : déplace son contenu à la racine, ou supprime-le et recommence l'étape 3.
5. Supprime ensuite `leqg-server-pack.zip`, `leqg-sauvegarde.sh` et `leqg-restauration.sh` (ces deux scripts
   servent à l'hébergement Docker, pas ici).

> Plan B, si le panneau ne sait pas décompresser : décompresse le zip sur ton PC, puis envoie le dossier `plugins`
> et les fichiers `server-icon.png` et `leqg-pack.txt` à la racine du serveur.

---

## 5. Ajouter les deux plugins (vocal et tombes)

1. Télécharge ces **deux fichiers exacts** sur ton PC (liens directs de Modrinth, le site officiel des plugins) :
   - Simple Voice Chat **2.6.27** : <https://cdn.modrinth.com/data/9eGKb6K1/versions/3Br8wxJY/voicechat-bukkit-2.6.27.jar>
     (page : <https://modrinth.com/plugin/simple-voice-chat/version/bukkit-2.6.27>)
   - GravesX **2026.4.9.3** : <https://cdn.modrinth.com/data/vCFaodCy/versions/4n77mgrV/GravesX-2026.4.9.3.jar>
     (page : <https://modrinth.com/plugin/gravesx/version/2026.4.9.3>)
2. Dans l'onglet **Fichiers**, ouvre le dossier **`plugins`** et envoie les deux fichiers `.jar` à côté de
   `LEQG.jar`. Le dossier `plugins` contient alors : `LEQG.jar`, `voicechat-bukkit-2.6.27.jar`,
   `GravesX-2026.4.9.3.jar`, les dossiers `GravesX` et `voicechat`, et aussi `bStats` et `spark`, créés par Paper
   au premier démarrage (laisse-les).

> N'installe pas ces plugins avec un installateur automatique du panneau : il pourrait prendre une autre version.
> Le vocal du serveur doit rester en **2.6.27**, comme le mod des joueurs.

---

## 6. Le port du vocal

Le vocal de proximité utilise son propre port (UDP), différent de celui du jeu. Minestrator te donne des
**ports dédiés** pour ça :

1. Onglet **Accès**, section **Ports dédiés** : choisis un port marqué **libre** (un nombre, par exemple `25843` ;
   **pas** le port principal du serveur, celui du jeu). Tu peux lui mettre la description « Vocal » pour t'y
   retrouver.
2. Onglet **Fichiers** → `plugins/voicechat/voicechat-server.properties` → ouvre-le pour le modifier.
3. Change la ligne `port=24454` en `port=` suivi de ton port dédié, par exemple :
   ```
   port=25843
   ```
4. Ne touche à rien d'autre (laisse `bind_address=` et `voice_host=` vides). Enregistre.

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
motd=§3≈ §b§lLEQG§r §8• §d§lLa Brume§r §3≈\n§7Le Cœur de Valbrume attend ses Éveillés…
```

- `spawn-protection=0` est **obligatoire** : le Cœur du Sanctuaire est à une dizaine de blocs du point
  d'apparition, et la protection de Minecraft (16 blocs par défaut) empêcherait les joueurs non-op de l'ouvrir. Le
  plugin LEQG protège lui-même le Sanctuaire.
- `white-list=true` et `enforce-whitelist=true` : seuls les joueurs que tu inscris peuvent entrer (des robots
  cherchent en permanence les serveurs ouverts).
- `online-mode=true` (comptes Minecraft officiels seulement) et `enforce-secure-profile=true` (chat signé) sont
  normalement déjà réglés ainsi : ils sont dans la liste par sécurité.
- La ligne `motd` est le texte affiché dans la liste des serveurs (facultatif ; garde-la sur une seule ligne).

Enregistre. Si l'onglet **Paramètres** propose aussi ces réglages (en formulaire), mets-y les mêmes valeurs (pour
le `motd`, passe plutôt par le fichier). Le § 8 vérifie que tout est resté en place.

---

## 8. Démarrer et vérifier

1. **Démarre** le serveur et regarde la **Console**. Le premier démarrage avec LEQG prend une à deux minutes. Tu
   dois voir passer, entre autres :
   - `[LEQG] Premier démarrage : recherche d'un emplacement pour le Sanctuaire…`
   - `[LEQG] Sanctuaire construit en …` puis `[LEQG] LEQG prêt — chapitre 1, chunks libérés de la Brume : 9…`
   - `Done (…)! For help, type "help"`
   - juste après : `[voicechat] Voice chat server started at port 25843` (**ton** port dédié : sinon, revois le § 6)

   Si la console affiche des `?` à la place des lettres accentuées et des symboles (`✔`, `✘`, `⚠`, `—`, `…`), ce
   n'est qu'un souci d'affichage de la console : dans le jeu, tout est correct, et le fichier `logs/latest.log`
   (onglet **Fichiers**) montre les vrais caractères. Quelques lignes `WARN` / `WARNING` de GravesX au démarrage
   sont normales (bibliothèques téléchargées, `armor-stands-tick`, `sun.misc.Unsafe`).
2. Dans la console, tape (sans « / ») :
   ```
   leqg diag
   ```
   La réponse doit se terminer par **`Tout est en ordre ✔`** (`Tout est en ordre ?` si ta console remplace les
   symboles par des `?`). Sinon, chaque ligne ✘ ou ⚠ dit ce qui ne va pas et quoi faire (le
   [guide de l'admin](ADMIN.md) § 4 détaille chaque cas) ; si ta console n'affiche que des `?`, ouvre
   `logs/latest.log` (onglet **Fichiers**) pour distinguer les ✘ et les ⚠.
3. Tape `plugins` : `LEQG`, `voicechat` et `GravesX` doivent être listés (en vert si la console affiche les
   couleurs ; en rouge, le plugin n'a pas démarré).
4. Tape `leqg info` : la dernière ligne donne la date du pack (« Pack serveur : construit le … »).
5. Rouvre `server.properties` (onglet **Fichiers**) : tes valeurs du § 7 doivent y être encore, surtout
   `spawn-protection=0` et `white-list=true`. Si une valeur a changé, c'est le panneau qui gère ce réglage : mets la
   bonne valeur dans l'onglet **Paramètres**, puis redémarre.

---

## 9. Devenir op et inscrire les joueurs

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

## 10. Les joueurs, la connexion et le début de partie

### Ce que chaque joueur fait (une seule fois, 5 à 10 minutes)
Le [guide du joueur](GUIDE-JOUEUR.md) explique tout. En bref :
1. Installer **Modrinth App** (<https://modrinth.com/app>) et s'y connecter avec son compte Microsoft.
2. Télécharger le pack [**LEQG-client.mrpack**](https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/LEQG-client.mrpack)
   et l'importer dans Modrinth App (**+** → **Importer depuis un fichier**) : il installe Minecraft 26.3, Fabric
   et Simple Voice Chat 2.6.27.
3. Lancer l'instance **LEQG** → **Multijoueur** → **Nouveau serveur** → coller l'adresse que tu as donnée.
4. Laisser désactivée l'option **« Tchat sécurisé »** (Options… → Tchat… ; elle l'est par défaut).
5. Au premier lancement, Simple Voice Chat demande de choisir son micro (touche **V** pour ses réglages).

La page de présentation pour tes amis : <https://claude.ai/artifact/MytyYWJGUxznMU47JW6BDa>.

### La première connexion
- Chacun reçoit deux lignes de **transparence** : le vocal n'est **jamais enregistré**, le chat écrit reste dans le
  journal du serveur, et un admin peut écouter les conversations pour la modération (il apparaît alors en jeu) ;
  le chat écrit est de proximité (48 blocs) et `!` au début d'un message parle à tout le monde.
- On apparaît au **Sanctuaire de Valbrume**, au milieu des 9 chunks libres ; tout autour, la **Brume**.
- Les **Gardiens** (Elya l'Oracle et les autres) accueillent les Éveillés et racontent l'histoire.
- Le **Cœur** (clic droit, ou `/coeur`) montre la première offrande : déposer les objets demandés fait gagner des
  **Lueurs**, qui libèrent des chunks. `/journal` raconte l'histoire, `/hud` masque ou réaffiche l'affichage.
- Avant la première session, lis le [guide de l'admin](ADMIN.md) § 1 « Avant la première session » (5 minutes) : la
  modération du chat et du vocal, et les commandes utiles.

---

## 11. Au quotidien

- **Rien à allumer ni à éteindre** : le serveur reste en ligne. Si un jour il est arrêté (maintenance, plantage),
  redémarre-le depuis le panneau (bouton **Démarrer**).
- **La console du panneau** remplace `rcon-cli` et le « Web SSH » du guide de l'admin : les commandes du jeu sont
  les mêmes, sans « / » ni `rcon-cli` (`leqg diag`, `leqg info`, `whitelist add …`). Les commandes de terminal de
  ce guide (`diff`, `bash …`, `rm`) n'existent pas ici : pour lire, comparer ou supprimer un fichier, passe par
  l'onglet **Fichiers** (`/data/plugins/LEQG/…` y devient `plugins/LEQG/…`).
- **Sauvegardes** : SmartBackup™ sauvegarde tout le serveur (monde, plugins, réglages) **toutes les heures** et
  garde **30 jours** d'historique (une sauvegarde par heure sur les dernières 24 h, puis de moins en moins par
  jour). Pour revenir en arrière : onglet **Sauvegardes** → choisir le moment → **Restaurer**. Avant une opération
  risquée (remise à zéro de la partie, mise à jour), tape `leqg save` puis `save-all` dans la console, puis fais un
  **snapshot** (une sauvegarde manuelle) dans le même onglet. Les scripts `leqg-sauvegarde.sh` et
  `leqg-restauration.sh` du guide de l'admin ne servent pas ici.
- **Un problème ?** `leqg diag` d'abord (console ou en jeu). Le [guide de l'admin](ADMIN.md) § 4 couvre les cas
  courants.

---

## 12. Mettre à jour LEQG

Seulement quand je publie une nouvelle version du pack (le serveur ne se met pas à jour tout seul ici) :

1. Télécharge le nouveau `leqg-server-pack.zip` (même lien qu'au § 4) et **décompresse-le sur ton PC**.
2. **Arrête le serveur** (bouton **Arrêter**) et attends qu'il soit bien arrêté : remplacer le plugin pendant que
   le serveur tourne peut le faire planter à l'arrêt, avant qu'il enregistre la partie.
3. Dans l'onglet **Fichiers**, dossier `plugins` : envoie le nouveau **`LEQG.jar`** à la place de l'ancien
   (remplace-le). Remplace aussi `leqg-pack.txt` à la racine (il sert à `leqg info`, pour voir la date du pack).
4. **Démarre** le serveur. Les fichiers de réglages `plugins/LEQG/*.yml` que tu n'as pas modifiés se mettent à
   jour tout seuls (une copie de l'ancienne version est gardée dans `plugins/LEQG/anciens/`) ; ceux que tu as
   modifiés ne sont jamais touchés : la console le signale au démarrage par un avertissement, et la nouvelle version
   t'attend dans `plugins/LEQG/modeles/` ([guide de l'admin](ADMIN.md) § 5).

> ⚠️ Ne redécompresse pas tout le zip sur le serveur pour une mise à jour : il remettrait `port=24454` dans le
> fichier du vocal. Si ça arrive, refais le § 6.

---

## 13. Dépannage

| Problème | Que faire |
|---|---|
| « You are not whitelisted on this server! » | `whitelist add Pseudo` dans la console, avec le pseudo **exact**. |
| « Outdated client! Please use 26.3 » / « Outdated server! I'm still on 26.3 » | Le joueur n'est pas en **26.3** : il doit lancer l'instance LEQG du pack. |
| Le serveur ne démarre pas, la console parle de Java ou de « class file version » | Java n'est pas en **25** : § 2, étape 3. |
| Le serveur s'arrête tout de suite, la console parle d'**EULA** | Accepte le CLUF de Minecraft : `eula=true` dans `eula.txt` (onglet **Fichiers**), puis redémarre (§ 2, étape 4). |
| Vocal « non connecté » (icône barrée) | Vérifie la ligne `Voice chat server started at port …` dans la console : ce doit être le port dédié de l'onglet **Accès** (§ 6). Puis le joueur ouvre les réglages du vocal (touche **V**) et vérifie son micro. `leqg diag voice` dit si le vocal du serveur tourne. |
| Un plugin manque dans `plugins` (rouge ou absent) | Vérifie les noms et l'emplacement des fichiers (§ 4 et § 5), puis redémarre. |
| `leqg diag` montre une erreur | Lis la ligne ✘ : elle dit quoi faire. Le guide de l'admin § 4 détaille chaque cas. |
| Les joueurs non-op ne peuvent pas ouvrir le Cœur (« … est sous la protection de la zone d'apparition ») | Mets `spawn-protection=0` dans `server.properties` (§ 7), puis redémarre. |
| Ça rame | `spark tps` dans la console (20 = parfait), puis `leqg diag perf` : il mesure pendant 10 s et écrit le résultat (TPS, part de LEQG) dans la console. Vérifie que l'offre est bien une MyBox **8 Go** et que ses 8 Go sont donnés à ce serveur (§ 1, étape 4). Une RAM presque pleine dans les statistiques du panneau est normale : Java garde la mémoire qu'on lui donne. |
| Revenir en arrière après une erreur | Onglet **Sauvegardes** → restaurer un point SmartBackup™ (§ 11). |

---

## 14. Le coût et la fin de la partie

- **≈ 13,99 € par mois** pour la MyBox 8 (prix TTC affiché par Minestrator au 28/11/2026, à vérifier lors de la
  commande). La partie dure 4 à 5 semaines : compte **deux mois** au plus.
- L'abonnement se renouvelle tout seul chaque mois : pour arrêter, **annule le renouvellement automatique** dans ton
  espace client (sans frais ; le serveur reste à toi jusqu'à la fin du mois payé).
- À la fin, si vous voulez garder le monde : arrête le serveur, puis onglet **Fichiers** → coche le dossier `world`
  (et `plugins`, pour garder aussi la partie LEQG) → bouton **Compresser** en bas de la page → **Créer**. Ensuite,
  clic droit sur l'archive → **Télécharger**.

---

## Ce qui a été vérifié avant de t'envoyer ce guide

Le serveur de ce guide (Paper 26.3 avec Java 25, le pack LEQG, Simple Voice Chat 2.6.27 et GravesX 2026.4.9.3) est
exactement celui qui a été testé en profondeur sur des serveurs de test, avec des joueurs simulés et un vrai client
Minecraft 26.3. Les étapes de ce guide ont aussi été rejouées à la lettre sur un serveur qui imite celui de
Minestrator (Paper 26.3 build 264, Java 25, un port pour le jeu et un autre pour le vocal), avec un vrai client.
Ce qui est propre à Minestrator (les onglets du panneau, le port dédié du vocal) vient de sa documentation : je ne
pouvais pas me connecter à ton panneau pour le vérifier moi-même.
