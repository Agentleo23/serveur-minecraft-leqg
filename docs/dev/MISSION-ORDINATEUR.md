# Mission « ordinateur » : brancher le lien Discord (LEQG 2.5.0)

Ce fichier s'adresse à **la discussion Claude qui contrôle l'ordinateur (Mac) du propriétaire**. Le travail est
partagé en deux :

- **Toi** (contrôle de l'ordinateur) : tout ce qui se fait **à l'écran** : le panneau web Minestrator, le Manager
  Infomaniak (VPS), le Terminal du Mac (clé SSH, connexion au VPS),
  le VPS du bot (Terminal) et Discord. **Tu ne modifies pas de code** et tu ne pousses rien sur GitHub.
- **L'autre discussion** (dans le cloud, sans écran) : tout le **code** (plugin LEQG, bot Discord), les tests et les
  publications. Si quelque chose ne marche pas à cause du code, **arrête-toi** et donne ton rapport (dernière section)
  au propriétaire : il le recopie à l'autre discussion.

Le propriétaire est français et n'est pas développeur : parle-lui en français, simplement, et préviens-le avant
chaque étape qui coupe le serveur.

## Règles de sécurité (à respecter strictement)

1. **Le mot de passe du bot** (le contenu de `plugins/LEQG/discord/secret.txt`) ne doit **jamais** apparaître dans
   une discussion, un message Discord, une capture envoyée, un fichier GitHub ou un journal. Copie-le avec le
   presse-papiers (sélectionner tout, copier) de Minestrator directement dans le fichier `.env` du VPS. Si tu dois en
   parler, cite seulement ses **4 premiers caractères**.
2. Ne tape **aucun mot de passe de compte** (Minestrator, Discord, VPS) à la place du propriétaire : s'il faut se
   connecter, demande-lui de le faire.
3. Sur Minestrator, **ne décompresse jamais le zip entier** sur le serveur : seulement `plugins/LEQG.jar` et
   `leqg-pack.txt`.
4. Ne touche à **rien d'autre** que ce qui est écrit ici : pas d'autre fichier de réglages, pas de suppression, pas
   de sauvegarde à restaurer, pas de changement de version de Minecraft ou de Paper.
5. Sur le VPS, ne fais **ni `git push`, ni `git reset`, ni `npm install`**, et ne modifie **aucun fichier sauf
   `.env`**. Le bot se met à jour tout seul depuis GitHub toutes les 5 minutes.

## Les liens

- Pack serveur LEQG 2.5.0 :
  <https://github.com/Agentleo23/serveur-minecraft-leqg/raw/claude/peaceful-wright-kgx9pd/dist/leqg-server-pack.zip>
- Guide Minestrator, § 14 « Passer de la 2.4.1 à la 2.5.0 » (il fait foi, en cas de doute) :
  <https://github.com/Agentleo23/serveur-minecraft-leqg/blob/claude/peaceful-wright-kgx9pd/docs/DEPLOIEMENT-MINESTRATOR.md>
- Guide du bot : <https://github.com/Agentleo23/bot-leqg/blob/base-bot-roles-perso/MINECRAFT.md>

## Étape 1 : installer LEQG 2.5.0 sur Minestrator

1. Dans la **console** Minestrator, tape `leqg diag` et note la version de LEQG affichée.
   - Si c'est déjà **2.5.0**, passe directement à l'étape 2.
   - Si c'est **2.4.1**, continue ci-dessous.
   - Si c'est une version **plus ancienne**, arrête-toi et demande au propriétaire : la méthode n'est pas la même
     (voir le guide § 14).
2. Télécharge le pack sur le Mac et ouvre le zip. Tu n'en utiliseras que deux fichiers : `plugins/LEQG.jar` et
   `leqg-pack.txt`.
3. Dans l'onglet **Fichiers** de Minestrator, serveur allumé, remplace `plugins/LEQG.jar` par celui du zip, puis
   `leqg-pack.txt` (à la racine).
4. Dans la console, `leqg diag` doit dire « Nouvelle version de LEQG posée (2.5.0) … ».
5. Préviens le propriétaire, puis tape `leqg redemarrer 1m mise à jour`. Minestrator relance le serveur tout seul.
6. Une fois le serveur redémarré, tape `leqg diag` :
   - la version doit être **2.5.0** ;
   - une ligne doit dire `Discord : module désactivé` ;
   - la réponse doit finir par **« Tout est en ordre ✔ »**.

## Étape 2 : réserver le 3e port dédié

1. Dans l'onglet **Accès** de Minestrator, regarde les ports dédiés déjà réservés. Il y en a normalement deux : le
   vocal (Simple Voice Chat) et la carte (squaremap).
2. **Réserve-en un 3e** et note son numéro. C'est le **port de l'API** (`MC_API_PORT`).
3. Note aussi l'**adresse du serveur** (sans le `:` et le nombre) et le **port du jeu** (le nombre après le `:`).
   Ce sont l'adresse et le port que les amis tapent dans Minecraft.

## Étape 3 : allumer le lien dans `discord.yml`

1. Dans l'onglet **Fichiers**, ouvre `plugins/LEQG/discord.yml`.
2. Change seulement ces deux valeurs :
   - `actif: false` devient `actif: true` ;
   - `port: 0` (sous `api:`) devient `port: <le 3e port>`.
3. Enregistre, puis tape `leqg reload` dans la console.
4. La console doit écrire `[Discord] API ouverte sur le port <le 3e port>`.
   - Si elle écrit « déjà pris », le numéro de port est mauvais : vérifie l'onglet Accès, corrige, puis refais
     `leqg reload`.
5. Tape `leqg discord secret` : la console montre le chemin du fichier et les 4 premiers caractères. Note ces 4
   caractères.

## Étape 4 : connecter le Mac au VPS (clé SSH)

Le Mac n'est **pas encore** connecté au VPS. Le VPS est chez **Infomaniak**, et le propriétaire est déjà connecté à
son compte Infomaniak dans le navigateur.

1. Dans le Terminal du Mac, regarde si une clé existe déjà : `ls ~/.ssh/id_ed25519.pub`. Si le fichier n'existe pas,
   crée une clé avec `ssh-keygen -t ed25519 -C "mac-leqg" -f ~/.ssh/id_ed25519`. Le propriétaire choisit s'il met une
   phrase de passe ; Entrée = sans phrase de passe.
2. La **clé privée** (`~/.ssh/id_ed25519`, sans `.pub`) ne quitte **jamais** le Mac : ne l'affiche pas, ne la copie
   nulle part. Seule la **clé publique** (`cat ~/.ssh/id_ed25519.pub`, une ligne qui commence par `ssh-ed25519`) se
   copie.
3. Dans le **Manager Infomaniak**, ouvre le VPS du bot et note :
   - son **adresse IP** ;
   - le **nom d'utilisateur** SSH (souvent `ubuntu` ou `debian` sur les VPS Infomaniak).

   Puis ajoute la clé publique, de l'une de ces deux façons :
   - **si le Manager propose de gérer les clés SSH** du VPS, colle la clé publique là. Si le Manager impose une
     réinstallation pour ajouter une clé, **refuse** : ça effacerait le bot ;
   - **sinon**, ouvre la **console web** du VPS dans le Manager (le propriétaire se connecte si on le lui demande), puis
     ajoute la clé à la fin du fichier `~/.ssh/authorized_keys` de cet utilisateur. Par exemple :
     `mkdir -p ~/.ssh && chmod 700 ~/.ssh && echo '<clé publique>' >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys`.
     Utilise `>>` (ajouter) et **jamais** `>` (remplacer), pour ne pas effacer d'autres clés.
4. Sur le Mac, teste la connexion : `ssh <utilisateur>@<IP du VPS>` (réponds `yes` à la première question).
5. **Ne change rien d'autre sur le VPS** : pas le pare-feu, pas `sshd_config`, pas les mots de passe, pas les mises à
   jour du système.
6. Si aucune des deux façons ne marche, arrête-toi et explique au propriétaire ce que montre le Manager. Il peut aussi
   faire l'étape 5 depuis la console web du Manager, sans clé.

## Étape 5 : régler le bot sur le VPS

1. Connecte-toi : `ssh <utilisateur>@<IP du VPS>`.
2. Trouve le dossier du bot : souvent `~/bot-leqg` ; sinon, `pm2 info bot-leqg` donne le dossier.
3. Vérifie que le bot a bien reçu la mise à jour : `git log --oneline -1` doit montrer **`90844af`** (ou un commit
   plus récent) et `ls src/features/minecraft` doit lister `api.js`.
   - Si ce n'est pas le cas, attends 5 minutes (la mise à jour est automatique) et vérifie de nouveau.
   - Si ce n'est toujours pas le cas, arrête-toi et fais ton rapport.
4. Ouvre `nano .env`. Tout en bas, ajoute les 4 lignes : sans espace autour du `=`, sans guillemets.
   ```
   MC_SECRET=<colle ici la ligne copiée dans plugins/LEQG/discord/secret.txt>
   MC_HOST=<adresse du serveur, sans le port>
   MC_GAME_PORT=<port du jeu>
   MC_API_PORT=<le 3e port>
   ```
   - Pour `MC_SECRET` : dans l'onglet Fichiers de Minestrator, ouvre `plugins/LEQG/discord/secret.txt`, sélectionne
     tout, copie, puis colle-le directement dans nano.
   - Vérifie que les 4 premiers caractères collés sont ceux notés à l'étape 3.
   - Enregistre avec Ctrl+O, Entrée, puis Ctrl+X.
5. Tape `pm2 restart bot-leqg --update-env` (le `--update-env` est indispensable).
6. Tape `pm2 logs bot-leqg --lines 50 --nostream`. Tu dois voir :
   - `[minecraft] surveillance du serveur … toutes les 10 s` ;
   - puis `[minecraft] premier contact …`.

## Étape 6 : vérifier

1. Dans la console Minestrator, tape `leqg discord diag` : la réponse doit contenir `✔ Dernière requête du bot il y a
   … s`. Note l'« IP vue » qui y est affichée et donne-la au propriétaire. Ne l'écris dans aucun fichier.
2. Sur Discord, dans la catégorie **📼 Journal**, le salon **📡・serveur-minecraft** doit exister, avec un message
   épinglé « 🟢 Serveur Minecraft — en ligne ».
3. Essai complet, en prévenant le propriétaire d'abord : `leqg redemarrer 1m essai`. Le salon doit afficher, dans
   l'ordre :
   - « ⏳ Redémarrage dans 1 min » ;
   - « 🔄 Redémarrage en cours… » ;
   - « 🟢 Serveur démarré ».
4. Si quelque chose ne va pas, consulte le tableau « Si ça ne marche pas » du guide du bot (`MINECRAFT.md`). Après
   chaque correction du `.env`, tape `pm2 restart bot-leqg --update-env`.

## Ton rapport (à donner au propriétaire, pour l'autre discussion)

Termine en écrivant ce petit rapport. Il ne doit contenir **aucun mot de passe** ni l'IP du VPS.

```
RAPPORT ORDINATEUR — lien Discord
- Version LEQG avant / après : …
- leqg diag (dernière ligne) : …
- 3e port réservé : oui/non (numéro : …)
- discord.yml : actif true / port … ; « API ouverte » : oui/non
- 4 premiers caractères du secret : … (identiques dans .env : oui/non)
- Clé SSH : créée/déjà là ; ajoutée par : Manager / console web ; connexion ssh depuis le Mac : oui/non
- Bot à jour (commit) : … ; logs « premier contact » : oui/non
- leqg discord diag : « Dernière requête du bot » oui/non ; IP vue = celle du VPS ? oui/non/je ne sais pas
- Salon 📡・serveur-minecraft dans 📼 Journal : oui/non ; message épinglé : oui/non
- Essai leqg redemarrer 1m : messages vus : …
- Problèmes / messages d'erreur exacts : …
```
