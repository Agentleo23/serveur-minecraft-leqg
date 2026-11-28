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
| Qu'est-ce que j'achète ? | **Une MyBox 8 (8 Go de RAM)** chez [Minestrator](https://minestrator.com), payée au mois (≈ 13,99 € par mois au 28/11/2026, sans engagement : vérifie le prix affiché). Rien d'autre : les plugins et le pack des joueurs sont gratuits. |
| Pourquoi 8 Go ? | Le serveur utilise environ 5 Go avec 6 joueurs (mesuré). 4 Go ne suffisent pas. |
| Et les joueurs ? | Chaque joueur (toi compris) doit avoir **Minecraft: Java Edition** et installer le pack LEQG ([guide du joueur](GUIDE-JOUEUR.md)). |
| Allumé quand ? | **En permanence** : tes amis peuvent jouer quand ils veulent, même sans toi. Le prix ne change pas. |
| Sauvegardes ? | **Automatiques** : SmartBackup™ de Minestrator, incluse dans les MyBox (une sauvegarde par heure, gardée 30 jours, restauration en un clic). |
| Mises à jour de LEQG ? | À la main (2 minutes), seulement quand je publie une nouvelle version : voir le [§ 11](#11-mettre-à-jour-leqg). |

Ce que tu vas mettre sur le serveur :

| Quoi | Version | D'où |
|---|---|---|
| Paper (le serveur Minecraft) | **26.3**, dernier build | onglet **Versions** du panneau |
| Java | **25** | réglé avec la version (ou dans les paramètres) |
| Le pack LEQG : plugin LEQG + réglages du vocal et des tombes + icône | dernier pack publié | [`dist/leqg-server-pack.zip`](https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/leqg-server-pack.zip) |
| Simple Voice Chat (vocal de proximité) | **bukkit-2.6.27** (la même que le pack des joueurs) | [lien direct Modrinth](https://cdn.modrinth.com/data/9eGKb6K1/versions/3Br8wxJY/voicechat-bukkit-2.6.27.jar) |
| GravesX (tombes) | **2026.4.9.3** | [lien direct Modrinth](https://cdn.modrinth.com/data/vCFaodCy/versions/4n77mgrV/GravesX-2026.4.9.3.jar) |

---

## 1. Commander le serveur

1. Va sur <https://minestrator.com>, choisis **Minecraft (Java)**, puis l'offre **MyBox 8** (8 Go de RAM).
2. Choisis une **localisation en France** (moins de latence pour vous) et une durée d'**un mois** (tu pourras
   renouveler, ou payer plusieurs mois d'avance pour une réduction).
3. Paie. Le serveur apparaît dans ton **panneau** Minestrator (ton espace client → ton serveur) en quelques minutes.

> Ne prends pas la MyBoxFree (gratuite) : 4 Go seulement, arrêt après 4 h sans joueur, pas de SmartBackup.

---

## 2. Mettre Paper 26.3 et Java 25

1. Si le serveur est allumé, **arrête-le** (bouton **Arrêter**).
2. Onglet **Versions** : choisis **Paper**, puis la version **26.3** (le build le plus récent proposé), puis
   **Changer de version**. LEQG a été testé avec Paper 26.3 (build 263).
3. Java : le changement de version règle normalement **Java 25** tout seul. Vérifie-le dans les paramètres
   d'hébergement du serveur (**Paramètres** → **Hébergement** → version de Java) : il faut **Java 25** (Minecraft 26.3
   ne démarre pas avec une version plus ancienne).
4. **Démarre le serveur une première fois** (bouton **Démarrer**) et regarde l'onglet **Console** : attends la
   ligne `Done (…)! For help, type "help"` (environ une minute). Cela crée les fichiers de base
   (`server.properties`, le dossier `plugins`…).
5. **Arrête le serveur** (bouton **Arrêter**) et attends qu'il soit bien arrêté.

---

## 3. Effacer le monde de test

Ce premier démarrage a créé un monde vide sans LEQG. L'aventure doit commencer sur un monde neuf, créé avec le plugin :

1. Onglet **Fichiers** (le gestionnaire de fichiers, « WebSFTP »).
2. Supprime le dossier **`world`** (et `world_nether` / `world_the_end` s'ils existent).

C'est sans risque : il n'y a encore rien dedans.

---

## 4. Envoyer le pack LEQG

1. Sur ton PC, télécharge le pack :
   **<https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/leqg-server-pack.zip>**
   (fichier `leqg-server-pack.zip`, environ 1 Mo).
2. Dans l'onglet **Fichiers**, à la **racine** du serveur (le dossier où il y a `server.properties`) : envoie
   `leqg-server-pack.zip` (bouton d'envoi / glisser-déposer).
3. Clic droit sur `leqg-server-pack.zip` → **Décompresser** → destination : **la racine** (le dossier proposé par
   défaut, celui du zip). Valide.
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
   `GravesX-2026.4.9.3.jar`, et les dossiers `GravesX` et `voicechat`.

> N'installe pas ces plugins avec un installateur automatique du panneau : il pourrait prendre une autre version.
> Le vocal du serveur doit rester en **2.6.27**, comme le mod des joueurs.

---

## 6. Le port du vocal

Le vocal de proximité utilise son propre port (UDP), différent de celui du jeu. Minestrator te donne des
**ports dédiés** pour ça :

1. Onglet **Accès** : repère un **port dédié** de ton serveur (un nombre, par exemple `25843` ; **pas** le port du
   jeu, celui qui est dans ton adresse de connexion).
2. Onglet **Fichiers** → `plugins/voicechat/voicechat-server.properties` → ouvre-le pour le modifier.
3. Change la ligne `port=24454` en `port=` suivi de ton port dédié, par exemple :
   ```
   port=25843
   ```
4. Ne touche à rien d'autre (laisse `bind_address=` et `voice_host=` vides). Enregistre.

---

## 7. Les réglages du serveur

Onglet **Fichiers** → `server.properties` (à la racine) → ouvre-le pour le modifier. Trouve chacune de ces lignes
et donne-lui **exactement** cette valeur (les autres lignes ne bougent pas ; **ne change surtout pas `server-port`**,
c'est Minestrator qui le gère) :

```
spawn-protection=0
white-list=true
enforce-whitelist=true
difficulty=normal
gamemode=survival
view-distance=8
simulation-distance=6
max-players=10
motd=§3≈ §b§lLEQG§r §8• §d§lLa Brume§r §3≈\n§7Le Cœur de Valbrume attend ses Éveillés…
```

- `spawn-protection=0` est **obligatoire** : le Cœur du Sanctuaire est à une dizaine de blocs du point
  d'apparition, et la protection de Minecraft (16 blocs par défaut) empêcherait les joueurs non-op de l'ouvrir. Le
  plugin LEQG protège lui-même le Sanctuaire.
- `white-list=true` et `enforce-whitelist=true` : seuls les joueurs que tu inscris peuvent entrer (des robots
  cherchent en permanence les serveurs ouverts).
- Laisse `online-mode=true` (comptes Minecraft officiels seulement) et `enforce-secure-profile=true`.
- La ligne `motd` est le texte affiché dans la liste des serveurs (facultatif ; garde-la sur une seule ligne).

Enregistre. Si ton panneau a aussi une page de réglages du serveur (propriétés), tu peux y mettre les mêmes valeurs :
le résultat est le même.

---

## 8. Démarrer et vérifier

1. **Démarre** le serveur et regarde la **Console**. Le premier démarrage avec LEQG prend une à deux minutes. Tu
   dois voir passer, entre autres :
   - `[LEQG] Premier démarrage : recherche d'un emplacement pour le Sanctuaire…`
   - `[LEQG] Sanctuaire construit en …` puis `[LEQG] LEQG prêt — chapitre 1, chunks libérés de la Brume : 9…`
   - `[voicechat] Voice chat server started at port 25843` (**ton** port dédié : sinon, revois le § 6)
   - `Done (…)! For help, type "help"`

   Si la console affiche des `?` à la place des lettres accentuées, ce n'est qu'un souci d'affichage de la console :
   dans le jeu, les accents sont corrects.
2. Dans la console, tape (sans « / ») :
   ```
   leqg diag
   ```
   La réponse doit se terminer par **`Tout est en ordre ✔`**. Sinon, chaque ligne ✘ ou ⚠ dit ce qui ne va pas et
   quoi faire (le [guide de l'admin](ADMIN.md) § 4 détaille chaque cas).
3. Tape `plugins` : `LEQG`, `voicechat` et `GravesX` doivent être listés en vert.
4. Tape `leqg info` : la dernière ligne donne la date du pack (« Pack serveur : construit le … »).

---

## 9. Devenir op et inscrire les joueurs

Dans la **Console** (sans « / », pseudos Minecraft Java **exacts**, majuscules comprises) :

```
op TonPseudo
whitelist add PseudoDeTonAmi1
whitelist add PseudoDeTonAmi2
whitelist list
```

- `op` te donne les commandes d'admin en jeu (`/leqg …`). Une fois op, tu peux aussi inscrire les joueurs depuis
  le jeu : `/whitelist add Pseudo`.
- `whitelist list` vérifie la liste. Un joueur non inscrit voit « You are not white-listed on this server! ».
- L'**adresse du serveur** à donner à tes amis est affichée dans le panneau (accueil du serveur ou onglet **Accès**) :
  elle ressemble à `quelquechose.minestrator.com:12345` ou à une IP suivie de `:` et du port du jeu. Donne-la en
  entier, avec le port.

---

## 10. Les joueurs, la connexion et le début de partie

### Ce que chaque joueur fait (une seule fois, 5 à 10 minutes)
Le [guide du joueur](GUIDE-JOUEUR.md) explique tout. En bref :
1. Installer **Modrinth App** (<https://modrinth.com/app>) et s'y connecter avec son compte Microsoft.
2. Télécharger le pack [**LEQG-client.mrpack**](https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/LEQG-client.mrpack)
   et l'importer dans Modrinth App (**+** → **Importer depuis un fichier**) : il installe Minecraft 26.3, Fabric
   et Simple Voice Chat 2.6.27.
3. Lancer l'instance **LEQG** → **Multijoueur** → **Ajouter un serveur** → coller l'adresse que tu as donnée.
4. Laisser désactivée l'option **« Tchat sécurisé »** (Options… → Tchat… ; elle l'est par défaut).
5. Au premier lancement, Simple Voice Chat demande de choisir son micro (touche **V** pour ses réglages).

La page de présentation pour tes amis : <https://claude.ai/artifact/MytyYWJGUxznMU47JW6BDa>.

### La première connexion
- Chacun reçoit deux lignes de **transparence** : le vocal n'est **jamais enregistré**, le chat écrit reste dans le
  journal du serveur, et un admin peut écouter les conversations pour la modération (il apparaît alors en jeu).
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
- **La console du panneau** remplace tout ce que le guide de l'admin fait avec `rcon-cli` ou le « Web SSH » : les
  commandes sont les mêmes, sans « / » (`leqg diag`, `leqg info`, `whitelist add …`).
- **Sauvegardes** : SmartBackup™ sauvegarde tout le serveur (monde, plugins, réglages) **toutes les heures** et
  garde les sauvegardes **30 jours**. Pour revenir en arrière : onglet **Sauvegardes** → choisir le moment →
  restaurer. Avant une opération risquée (remise à zéro de la partie, mise à jour), fais une **sauvegarde manuelle**
  dans le même onglet. Les scripts `leqg-sauvegarde.sh` / `leqg-restauration.sh` du guide de l'admin ne servent pas
  ici.
- **Un problème ?** `leqg diag` d'abord (console ou en jeu). Le [guide de l'admin](ADMIN.md) § 4 couvre les cas
  courants.

---

## 12. Mettre à jour LEQG

Seulement quand je publie une nouvelle version du pack (le serveur ne se met pas à jour tout seul ici) :

1. Télécharge le nouveau `leqg-server-pack.zip` (même lien qu'au § 4) et **décompresse-le sur ton PC**.
2. Dans l'onglet **Fichiers**, dossier `plugins` : envoie le nouveau **`LEQG.jar`** à la place de l'ancien
   (remplace-le).
3. Remplace aussi `leqg-pack.txt` à la racine (il sert à `leqg info`, pour voir la date du pack).
4. **Redémarre** le serveur. Les fichiers de réglages `plugins/LEQG/*.yml` que tu n'as pas modifiés se mettent à
   jour tout seuls (une copie de l'ancienne version est gardée dans `plugins/LEQG/anciens/`) ; ceux que tu as
   modifiés ne sont jamais touchés ([guide de l'admin](ADMIN.md) § 5).

> ⚠️ Ne redécompresse pas tout le zip sur le serveur pour une mise à jour : il remettrait `port=24454` dans le
> fichier du vocal. Si ça arrive, refais le § 6.

---

## 13. Dépannage

| Problème | Que faire |
|---|---|
| « You are not white-listed on this server! » | `whitelist add Pseudo` dans la console, avec le pseudo **exact**. |
| « Incompatible client » / « Outdated server » | Le joueur n'est pas en **26.3** : il doit lancer l'instance LEQG du pack. |
| Le serveur ne démarre pas, la console parle de Java ou de « class file version » | Java n'est pas en **25** : § 2, étape 3. |
| Vocal « non connecté » (icône barrée) | Vérifie la ligne `Voice chat server started at port …` dans la console : ce doit être le port dédié de l'onglet **Accès** (§ 6). Puis le joueur ouvre les réglages du vocal (touche **V**) et vérifie son micro. `leqg diag voice` dit si le vocal du serveur tourne. |
| Un plugin manque dans `plugins` (rouge ou absent) | Vérifie les noms et l'emplacement des fichiers (§ 4 et § 5), puis redémarre. |
| `leqg diag` montre une erreur | Lis la ligne ✘ : elle dit quoi faire. Le guide de l'admin § 4 détaille chaque cas. |
| Les joueurs non-op ne peuvent pas ouvrir le Cœur | `spawn-protection=0` manque dans `server.properties` (§ 7), puis redémarre. |
| Ça rame | `leqg diag perf` (TPS) et `spark tps` dans la console. Vérifie que l'offre est bien une MyBox **8 Go**. |
| Revenir en arrière après une erreur | Onglet **Sauvegardes** → restaurer un point SmartBackup™ (§ 11). |

---

## 14. Le coût et la fin de la partie

- **≈ 13,99 € par mois** pour la MyBox 8 (prix TTC affiché par Minestrator au 28/11/2026, à vérifier lors de la
  commande). La partie dure 4 à 5 semaines : compte **deux mois** au plus.
- À la fin, si vous voulez garder le monde : onglet **Fichiers** → clic droit sur le dossier `world` →
  **Compresser**, puis télécharge l'archive. Ensuite, ne renouvelle pas l'offre.

---

## Ce qui a été vérifié avant de t'envoyer ce guide

Le serveur de ce guide (Paper 26.3 avec Java 25, le pack LEQG, Simple Voice Chat 2.6.27 et GravesX 2026.4.9.3) est
exactement celui qui a été testé pendant des semaines sur des serveurs de test, avec des joueurs simulés et un vrai
client Minecraft 26.3. Ce qui est propre à Minestrator (les onglets du panneau, le port dédié du vocal) vient de sa
documentation : je ne pouvais pas me connecter à ton panneau pour le vérifier moi-même.
