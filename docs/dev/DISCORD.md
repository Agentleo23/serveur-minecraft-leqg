# LEQG ↔ bot Discord « le QG » — conception

État : **conception contre-examinée le 01/12/2026 (§ 13) ; L1 côté plugin codée en 2.5.0, L2 (liaison, stats) en
2.5.1 (branche `leqg32/discord-l2`) : le contrat exact (ops, événements, champs) est au § 14, qui fait foi pour le
bot**. Écrite le 01/12/2026 après lecture de `serveur-minecraft-leqg`
(branche `claude/peaceful-wright-kgx9pd`, plugin 2.4.0, chantiers 2.4.1 dans `wt-maj`, `wt-mod`, `wt-bw`) et de
`bot-leqg` (branche `base-bot-roles-perso`, commit `bd7ce9c`). Destination prévue dans le dépôt : `docs/dev/DISCORD.md`.

---

## 0. Le résumé pour le propriétaire (français simple)

Ce que tu as demandé, et ce qu'on te propose :

| Tu veux | Ce qu'on fait | Possible ? |
|---|---|---|
| Un salon Discord qui dit quand le serveur démarre, s'arrête, redémarre, passe en maintenance, change de version ou plante | Un salon **📡・serveur-minecraft** rempli par le bot. Les sanctions (kick, ban, warn) vont dans le salon de modération existant (réservé à l'équipe). | Oui |
| Lier son compte Discord à son compte Minecraft | En jeu : `/discord lier` → un code à 6 lettres. Sur Discord : `/minecraft lier code:ABC123`. C'est fait. Un compte Discord = un seul compte Minecraft. | Oui |
| Ses statistiques (« tout ce qu'on peut compter ») | `/stat` sur Discord : morts, blocs cassés et posés, distance à pied/en bateau/en élytres, mobs tués, temps de jeu… (les **86** statistiques de Minecraft) + celles du QG : radio, chat, mini-jeux gagnés, lits cassés au BedWars, parties de loup-garou… | Oui |
| Le dimanche à 20 h, un bilan Minecraft drôle avec les autres stats | Juste après le bilan et les trophées du bot, un **bilan Minecraft** et une image **« les trophées Minecraft de la semaine »** : « 💀 L'Abonné au respawn », « 🧨 L'Ami des creepers », « 🦘 Le Kangourou »… (plus de 30 idées, § 5.5). | Oui |
| `/inventaire` pour voir son inventaire | `/inventaire` : ton inventaire de survie (armure, main secondaire, et ton coffre de l'Ender si tu veux), visible par toi seul. Quand tu es connecté (ou aux mini-jeux) ; pas quand tu es hors ligne. | Oui (en ligne) |
| `/screen` pour voir l'écran d'un joueur (admins) | **Le serveur ne voit pas l'écran des joueurs.** Il faudrait un mod espion installé chez chacun : on te le déconseille (surveillance, confiance entre potes, mod à écrire et à faire installer). À la place : **`/fiche`** (admins) = l'état complet du joueur en direct (où il est, avec un lien vers la carte, sa vie, sa faim, son inventaire, ses effets, s'il est en mini-jeu, depuis quand il ne bouge plus, sa dernière mort…). Et en jeu, un admin peut déjà « entrer dans les yeux » d'un joueur avec le mode spectateur (`/spectate`) : ça, c'est vraiment son point de vue. Et pour voir **vraiment** l'écran : le joueur le partage lui-même dans un salon vocal Discord (« Partager l'écran »), s'il est d'accord. | Fiche : oui. Écran : non (expliqué § 7) |
| Commandes réservées aux admins Discord, pas de console | Les commandes admin **lisent** seulement (fiche, inventaire, stats d'un autre, liste des liens). **Aucune commande console depuis Discord, jamais** : le serveur refuse tout ce qui n'est pas dans une petite liste fixe. | Oui |

Comment ça marche, en une image : le bot (sur ton VPS) **appelle** le serveur Minecraft (sur Minestrator) toutes les
10 secondes sur un **3e port dédié** (onglet Accès ; tu en utilises 2 sur 5). Les messages sont **chiffrés** avec un
mot de passe long que le plugin crée tout seul ; tu le recopies une fois dans le fichier `.env` du bot (avec l'adresse
et les ports du serveur : tout est au même endroit, 4 lignes). Si le bot est
éteint, le serveur garde les événements de côté et le bot les rattrape. Si le serveur est éteint ou planté, le bot le
voit (il ne répond plus) et le dit dans le salon.

Transparence (règle du QG) : quand un admin regarde ta fiche ou ton inventaire depuis Discord, **tu reçois un message
en jeu** (« 👁 Un admin a regardé ta fiche depuis Discord »), comme pour le mode écoute. Le guide des joueurs et le
message de liaison expliquent ce que les admins peuvent voir. Le vocal n'est toujours **jamais enregistré** : on compte
seulement des choses comme « combien de messages radio », jamais ce qui est dit (compter **combien de temps** chacun
parle en vocal serait nouveau : on ne le fait que si tu es d'accord et que les joueurs sont prévenus, § 11).

Ce qu'on te demandera avant de commencer : § 11.

---

## 1. Ce qui existe déjà (lu dans les dépôts)

### 1.1 Le bot `bot-leqg`
- Node.js ≥ 20.6, ES modules, `discord.js` 14, `better-sqlite3` (base `data/qg.db`, WAL), **`@napi-rs/canvas`
  déjà utilisé** pour des images (`src/lib/hud.js` : style « HUD néon » avec `trophiesCard`, `dossierCard` ;
  `src/lib/banner.js`, `voiceStats.js`, `welcome.js`), polices libres dans `assets/fonts/` (DejaVu, JetBrains Mono).
- Lancé par pm2 (`ecosystem.config.cjs`, `--env-file=.env`) ; **mise à jour automatique toutes les 5 min**
  (`scripts/auto-update.sh` : `git fetch` + `merge --ff-only` de sa propre branche, `npm ci` si le lockfile change,
  `pm2 restart`). Donc **tout ce qui est poussé sur `base-bot-roles-perso` part en production en 5 minutes**.
- Dépôt **privé** (clé de déploiement en lecture, `UNLICENSED`). `.env` : `DISCORD_TOKEN` (et options musique).
  `.gitignore` : `.env`, `data/*.db*`, `data/attachments/`, `data/backups/`, cookies.
- VPS : `ufw` n'autorise que SSH ; INSTALLATION.md dit « le bot n'a besoin d'aucun port ouvert ».
- Commandes : un fichier par commande dans `src/commands/` (export d'un objet ou d'un tableau `{ data, execute }`),
  enregistrées par serveur Discord au démarrage (`guild.commands.set`). Permissions : `setDefaultMemberPermissions(
  P.Administrator)` + garde dans `execute` avec `isAdmin(member)` (`src/lib/style.js` : permission Administrator) ;
  `isTeamStaff` (Direction + staff, `src/features/staff.js`) pour `/dossier`. Réponses privées : `EPH`.
  Boutons : `customId` préfixé, routés par `ROUTES` dans `src/index.js` (`guard()` répond tout seul si > 2 s).
- Réglages : table `settings` (clé → ID de salon), défauts dans `src/config.js` `DEFAULT_SETTINGS`
  (`log_moderation`, `log_server`, `log_bot`, `stats_channel` = 📊・Statistiques…). **Contre-examen** : il n'y a
  **pas** d'éditeur générique des réglages dans `/qg` (`adminPanel.js` ne règle que quelques interrupteurs) ; les
  salons sont créés et notés par `src/features/setup.js` (`settings.set(guild.id, key, ch.id)`). Les réglages
  `settings` sont aussi recopiés dans les sauvegardes de structure (`backup.js`, `botSettings`).
- Toute interaction passe par `src/lib/guard.js` : au-delà de 2 s sans réponse, le bot fait `deferReply`
  **éphémère** (commandes) ou `deferUpdate` (boutons). Conséquence : une réponse lente devient privée, même si elle
  devait être publique (voir § 6.1). Aucun `allowedMentions` par défaut sur le client : chaque envoi doit le préciser.
- `.env.example` existe (DISCORD_TOKEN, options musique) : y ajouter les lignes `MC_*` commentées.
  Journal : `log(guild, { kind, title, … })` dans `src/features/logs.js` ; état du bot : `botLog()` dans
  `src/features/botStatus.js` (salon 🤖・logs-bot).
- **Bilan du dimanche** : `src/features/weeklyStats.js`, `tick()` toutes les 10 min (à partir du démarrage du bot,
  donc pas aligné sur l'heure) ; le dimanche à partir de 20 h (`config.timezone` = `Europe/Zurich`), une fois par jour
  (`settings.stats_last_run`, noté **avant** l'envoi) : `weeklyReport` (embed) + `bestMedia`, puis
  `trophiesMessage` (`src/features/trophies.js` : `computeTrophies` → liste `{icon, title, member, value}` →
  image `trophiesCard`). C'est là qu'on se branche (§ 5.6).
- Commandes existantes à ne pas doubler : `/top`, `/classement`, `/dossier` (+ menu « 📋 Dossier »), `/jeux`,
  `/vocal`, `/historique`, `/ban`/`/kick`/`/warn` (Discord)… **`/stat`, `/inventaire`, `/minecraft`, `/fiche`
  sont libres.**

### 1.2 Le plugin LEQG (2.4.0, chantiers 2.4.1)
- Paper 26.3, Java 25, modules `core`, `social` (chat, `social.voice` radio), `survie`, `minijeux`, `loupgarou`.
- État partagé : `core.GameState` → `plugins/LEQG/data.yml` (thread principal, écriture atomique, `.bak`, mode
  sécurité). Réglages : `ConfigFiles` + `ConfigUpdates` (modèles mis à jour s'ils ne sont pas modifiés, `anciens/`,
  `modeles/`, `suivi-des-modeles.txt`) + `PublishedConfigs` (empreintes des versions publiées) + `check-config.py`.
- Espaces : `core.espace` (coffre de survie sur disque, `Passage`, `EspaceChangeEvent(from, to, cause)`).
- **2.4.1 (wt-maj)** : `JarEnMemoire` charge tout le jar au démarrage (on peut remplacer `LEQG.jar` serveur allumé,
  `JarEnMemoire.surDisque(File)` lit la version du jar sur le disque ; elle n'est appelée **que** par `leqg diag` et
  par `RestartCountdown` avant la fin : il n'y a **aucune** vérification périodique, le module Discord devra l'ajouter) ; `redemarrage.fin: redemarrage` par défaut (Minestrator
  relance le serveur tout seul) ; `RestartCountdown`.
- **2.4.1 (wt-mod)** : `core.moderation` : `Maintenance` (`activer`, `desactiver`, `finMillis`, `raison`, `par`,
  état persistant `EtatMaintenance`, survit aux redémarrages), `Moderation` (`expulser`, `bannir`, `debannir`,
  `avertir`), `Journal` (`sanctions.yml`, `Type` : AVERTISSEMENT, EXPULSION, BAN, DEBAN, MUTE, DEMUTE),
  `moderation.yml` (texte `discord` dans le pied des écrans, déjà prévu dans `config.yml` : `discord: ""`).
- **2.4.1 (wt-bw)** : BedWars, 3 cartes (`CarteQG`, `CarteCamping`, `CarteFestival`), `LitCouvert`, `Vies`.
- Ports Minestrator : jeu + 2 ports dédiés utilisés (vocal UDP, squaremap TCP) sur **5 possibles** (guide § 6 ; un
  port dédié accepte TCP et UDP). Ce que Minestrator fait de l'adresse IP d'origine (NAT, relais) n'est **pas** connu :
  le guide a été écrit d'après leur documentation, sans accès au panneau.
- Mini-jeux, noms réels (contre-examen) : `Partie#mortelle(Player, String cause, Player killer)` (public),
  `Partie#abandon(...)` et `Partie#terminer(Classement.Resultat)` (**privés**) ; `Classement.Resultat.gagnants()` est
  une `List<String>` (pseudos), pas des UUID. Il n'y a pas de `Partie#eliminer` ni de `Partie#quitter`.
- Messages : `core.Msg` fournit déjà `Placeholder.unparsed(...)` (texte inséré sans interprétation MiniMessage).
- `EspaceChangeEvent.Cause` : `DEPART`, `RETOUR`, `CONNEXION` (retour en survie à la connexion après une déconnexion
  ou un plantage aux mini-jeux) : c'est le bon point d'accroche pour l'isolation des stats (§ 5.1).

---

## 2. Architecture de communication

### 2.1 Les options comparées

| | (a) Le plugin appelle le bot | (b) Le bot appelle une API du plugin | (c) Webhook Discord seul | (d) Base partagée |
|---|---|---|---|---|
| Principe | Le plugin envoie (HTTP/WebSocket) au VPS | Le plugin écoute sur un port dédié Minestrator ; le bot interroge | Le plugin poste directement dans un salon via une URL de webhook | Les deux lisent/écrivent une base MySQL (Minestrator ou VPS) |
| Port à ouvrir | **Sur le VPS** (ufw + écoute Node) : nouvelle surface d'attaque sur la machine qui a le token du bot | **Un port dédié Minestrator** (3e sur 5, onglet Accès, rien à toucher sur le VPS) | Aucun | Port MySQL exposé sur Internet (VPS ou Minestrator) |
| TLS | Vrai TLS = un nom de domaine + Let's Encrypt sur le VPS (en plus à expliquer) ; sinon chiffrement applicatif | Pas de nom de domaine côté Minestrator → **chiffrement applicatif** (AES-GCM, § 2.3) | HTTPS de Discord (fait) | TLS MySQL à configurer |
| Logs démarrage/arrêt | Immédiats (push) | Rattrapés à la prochaine interrogation (≤ 10 s) | Immédiats, **même bot éteint** | Il faut quand même que le bot interroge |
| Plantage du serveur | Le plugin mort ne peut rien dire → le bot doit de toute façon surveiller | Le bot surveille naturellement (§ 2.5) | Impossible (personne pour poster) | Idem (a) |
| Bot éteint | Le plugin doit garder une file d'attente et réessayer | Les événements restent sur le disque du serveur, le bot les rattrape | Indifférent | La base garde tout |
| Serveur éteint | Le bot ne reçoit plus rien (doit deviner) | Le bot le voit tout de suite (pas de réponse) | Rien | Données figées, OK pour le récap |
| Stats, inventaire, fiche « à la demande » | Le bot doit demander → il faut **aussi** un canal bot → plugin (WebSocket persistant ouvert par le plugin, plus complexe) | Requête/réponse simple | **Impossible** (un webhook n'envoie que dans un sens) | Le plugin doit tout recopier dans la base en continu (inventaires à chaque changement = lourd) |
| Liaison de compte | Possible via WebSocket | Simple (le bot envoie le code, le plugin valide) | Impossible | Possible mais deux écrivains |
| Secret | Partagé | Partagé | URL du webhook = secret (qui l'a peut poster dans le salon) | Identifiants MySQL |
| Charge pour le propriétaire | Ouvrir un port sur le VPS, peut-être un domaine | Réserver un port dédié, copier un secret | Créer un webhook | Créer et sécuriser une base |

### 2.2 Recommandation : **(b) le bot interroge une petite API du plugin**, chiffrée, en lecture

Justification :
1. **Rien à ouvrir sur le VPS** : il reste fermé (le bot ne fait que des connexions sortantes, comme aujourd'hui).
   Le port est ouvert côté Minestrator, où le propriétaire sait déjà réserver un port dédié (§ 6 du guide).
2. **Un seul canal pour tout** : événements (logs), liaison, stats, inventaire, fiche, état.
3. **Pannes simples à raisonner** : le serveur garde ses événements sur disque ; le bot, qui interroge, sait toujours
   si le serveur répond ou non → détection de plantage gratuite.
4. **Le plugin ne fait que répondre** à une liste fermée d'opérations ; il ne reçoit aucun code, aucune commande.
5. Aucune dépendance nouvelle : JDK (`com.sun.net.httpserver.HttpServer`, `javax.crypto`) côté plugin ; `fetch` et
   `node:crypto` côté bot.

L'option (c) n'est **pas** retenue en v1 (deux chemins = doublons et confusion), mais reste un **secours possible**
plus tard : si le propriétaire veut les logs même quand le VPS est en panne, le plugin pourrait poster sur un
webhook en plus (réglage `secours-webhook`, vide par défaut). Noté en § 10 (« peut-être plus tard »).

### 2.3 Le protocole (précis)

**Transport** : HTTP/1.1, une seule route `POST /leqg/v1`, sur `0.0.0.0:<port dédié>` (Minestrator expose le port
dédié tel quel, comme pour `voicechat-server.properties` `port=`). Corps ≤ 64 Kio en entrée, réponse ≤ 2 Mio.
Toute autre route, méthode ou requête mal formée → `404` sans corps (pas de bannière « LEQG » : un scanner ne
découvre rien).

**Secret** : 32 octets aléatoires (`SecureRandom`), générés par le plugin au premier démarrage du module dans
`plugins/LEQG/discord/secret.txt` (base64url, une ligne, droits 600 si possible). **Jamais** dans `discord.yml`
(ConfigUpdates copie les modèles dans `anciens/`/`modeles/`, et l'admin pourrait partager ce fichier) ni dans le
dépôt. **Jamais affiché** dans la console ni écrit dans `latest.log` (le propriétaire copie ces journaux pour demander
de l'aide ; tout utilisateur du panneau voit la console) : `leqg discord secret` dit seulement **où** est le fichier
et ses 4 premiers caractères, pour vérifier qu'on a copié le bon. Le propriétaire le recopie dans le `.env` du bot (`MC_SECRET=`). `leqg discord secret nouveau` en fabrique un
autre (l'ancien cesse aussitôt de marcher). Deux clés dérivées (HKDF-SHA256, sel vide ; Java 25 a l'API `javax.crypto.KDF` « HKDF-SHA256 » en standard, JEP 510 ;
côté Node `crypto.hkdfSync`) : `info="leqg-discord-v1 requete"` et `info="leqg-discord-v1 reponse"` (une espace entre
les deux mots ; vérifié par les vecteurs communs).

**Enveloppe** (JSON, dans les deux sens) :
```json
{ "v": 1, "t": 1764612345678, "n": "<12 octets base64url>", "c": "<AES-256-GCM(texte JSON) base64url>" }
```
- Chiffrement **AES-256-GCM** : confidentialité (positions, inventaires ne circulent pas en clair) **et** signature
  (tag de 128 bits ; un message modifié ou fabriqué sans le secret est rejeté). Données associées (AAD) :
  `"leqg1|" + t + "|" + n` pour la requête ; `"leqg1|rep|" + t_requete + "|" + n_requete` pour la réponse (une
  réponse ne peut pas être rejouée pour une autre requête).
- **Anti-rejeu** : le plugin refuse `|t − maintenant| > 60 s` et garde les nonces vus pendant 120 s (ensemble en
  mémoire, borné à 10 000). Comme cet ensemble est perdu au redémarrage, il refuse aussi toute requête dont `t` est
  **antérieur au démarrage du module** (sinon une requête captée juste avant un redémarrage pourrait être rejouée). Un écart d'horloge est signalé clairement (`leqg discord diag` : « l'horloge du VPS a
  X s d'écart »), les deux machines étant à l'heure par NTP.
- Texte clair de la requête : `{ "op": "etat", "args": {…}, "par": { "discord": "123…", "nom": "pseudo_discord", "admin": true } }`
  (`nom` = le **nom d'utilisateur unique** Discord `user.username`, pas le pseudo d'affichage modifiable à volonté,
  ni `user.tag`, qui n'a plus de `#0000` pour les comptes migrés).
  `par` sert au journal et aux notifications de transparence ; il n'accorde **aucun** droit en plus (le plugin ne
  peut pas vérifier un rôle Discord : c'est le bot qui filtre les admins, § 9.3).
- Option : `api.adresses-autorisees: [IP du VPS]` dans `discord.yml` → toute autre IP reçoit `404` avant même le
  déchiffrement. **Contre-examen** : on ne sait pas si Minestrator transmet l'IP d'origine (NAT ou relais possibles) ;
  un filtre mal rempli couperait tout. Donc vide par défaut, et `leqg discord diag` affiche **l'IP vue** pour la
  dernière requête valide : le propriétaire la recopie seulement si c'est bien celle de son VPS. La sécurité repose
  sur le chiffrement, le filtre n'est qu'un plus.
- Résistance aux connexions lentes ou nombreuses (scanners) : `HttpServer` avec un exécuteur à **threads virtuels**
  (Java 25) limité par un sémaphore (ex. 16 requêtes en même temps), lecture du corps bornée à 64 Kio avec délai
  (5 s). Au pire, un flot de connexions ralentit le lien avec le bot ; jamais le jeu (aucun travail sur le thread
  principal avant déchiffrement réussi).
- Anti-force brute : 20 échecs (déchiffrement, horloge, op inconnue) par IP et par minute → IP ignorée 10 min,
  une ligne dans le journal du serveur (une fois).
- Vecteurs de test communs : un fichier `vecteurs-discord-v1.json` (secret de test, entrées, sorties attendues),
  copié dans les deux dépôts et joué par JUnit **et** par le test Node : les deux côtés chiffrent pareil.

**Opérations** (liste fermée, `OperationsDiscord` ; tout le reste → `{"erreur":"inconnue"}`) :

| op | Sens | Effet | Thread |
|---|---|---|---|
| `etat` | lecture | version, démarré depuis, TPS, `dernierTick` (horodatage du dernier tick serveur), joueurs en ligne (pseudo, uuid, espace : survie/mini-jeux/LG — sans position), maintenance, compte à rebours en cours, nouveau jar en attente | thread HTTP (valeurs publiées chaque seconde par une tâche du thread principal dans un `volatile`) |
| `evenements` `{depuis}` | lecture | événements dont le numéro > `depuis` (≤ 200), et `dernier` | HTTP (fichier + mémoire) |
| `liens` | lecture | liste uuid ↔ discord ↔ pseudo | HTTP (copie immuable) |
| `lier` `{code, discord, nom}` | **écriture bornée** | valide un code à usage unique (§ 4) | thread principal (`callSyncMethod`, délai 2 s) |
| `delier` `{discord}` ou `{uuid}` (admin) | **écriture bornée** | supprime un lien | thread principal |
| `stats` `{uuid, periode?}` | lecture | stats d'un joueur (vanilla survie, mini-jeux, LEQG) | en ligne : thread principal ; hors ligne : asynchrone (fichier) |
| `stats-tous` `{depuis?}` | lecture | stats de tous les joueurs connus (pour le récap), ou différence depuis un instantané | asynchrone (instantanés sur disque, § 5.4) |
| `inventaire` `{uuid, ender?}` | lecture | inventaire **de survie** (§ 6.2) | principal (en ligne) / asynchrone (coffre de survie ou `playerdata`) |
| `fiche` `{uuid}` | lecture | « état du joueur » (§ 7.3) | principal |

Aucune op n'exécute de commande, ne change un réglage, ne sanctionne, ne téléporte, ne donne d'objet. Les seules
écritures sont `lier` / `delier`, qui ne touchent qu'au fichier des liens. Ajouter une op = une nouvelle version du
plugin, relue (pas de « op générique »).

**Côté plugin** : nouveau module `fr.leqg.discord` (`DiscordModule implements Module`), désactivé par défaut
(`discord.yml` : `actif: false`). Classes : `ApiDiscord` (HttpServer, exécuteur de 2 threads, arrêt dans
`onDisable` avec `stop(0)` pour libérer le port), `Enveloppe` (crypto, testée), `OperationsDiscord`,
`JournalEvenements`, `Liens`, `CodesLiaison`, `Compteurs` (§ 5.2), `Instantanes`, `FicheJoueur`,
`InventaireDiscord`. Compatible avec `JarEnMemoire` (les classes sont chargées au démarrage comme les autres).
Nouveau fichier de réglages `discord.yml` à déclarer dans `ConfigFiles`, `PublishedConfigs`, `check-config.py`.
`leqg reload` : si `actif` ou `api.port` a changé, le module ferme et rouvre l'API (et le dit) ; sinon il relit
seulement les textes et options. Si le port est déjà pris, le module le dit dans `leqg diag` et le reste du plugin
démarre normalement. Le module JDK `jdk.httpserver` doit exister dans le Java de Minestrator (c'est le cas des JDK et
des JRE Temurin habituels) : à vérifier au premier démarrage, message clair sinon.

```yaml
# plugins/LEQG/discord.yml (modèle)
actif: false
api:
  port: 0                      # le 3e port dédié Minestrator (onglet Accès)
  adresses-autorisees: []      # l'IP du VPS du bot, ex. ["203.0.113.10"] ; vide = toutes
liaison:
  duree-code: 10m
transparence:
  prevenir-consultation: true  # message en jeu quand un admin regarde ta fiche / ton inventaire
stats:
  compter-insultes: false      # « le plus censuré » : à valider par le propriétaire (§ 11)
  compter-temps-vocal: false   # temps de parole en vocal (jamais le contenu) : à valider (§ 11)
  instantanes-jours: 60
carte:
  lien: ""                     # adresse publique de squaremap, ex. http://IP:PORT (pour les liens de la fiche)
```
Ce modèle est publié dans le dépôt **public** : il ne contient que des valeurs vides. L'IP du VPS et l'adresse de la
carte ne sont remplies que sur Minestrator. `carte.lien` n'existe qu'ici (le plugin la renvoie dans `etat`) : le bot
ne la redemande pas.

**Côté bot** : nouveau dossier `src/features/minecraft/` : `api.js` (client + crypto), `ping.js` (Server List
Ping, ~60 lignes, sans dépendance), `surveillance.js` (boucle 10 s, événements, état), `liens.js`, `stats.js`,
`recap.js`, `cartes.js` (images canvas), et `src/commands/minecraft.js`, `stat.js`, `inventaire.js`, `fiche.js`.
**Contre-examen, plus simple pour le propriétaire** : tout ce qu'il doit taper va dans **un seul endroit**, le `.env`
du bot (il l'ouvre déjà avec `nano` pour le token) :
```
MC_SECRET=...        # copié depuis plugins/LEQG/discord/secret.txt
MC_HOST=...          # l'adresse du serveur Minecraft (comme dans le jeu, sans le port)
MC_GAME_PORT=...     # le port du jeu
MC_API_PORT=...      # le 3e port dédié
```
puis `pm2 restart bot-leqg --update-env`. Rien à régler dans `/qg` (il n'y a pas d'éditeur générique, § 1.1, et on
évite de toucher `adminPanel.js`, sur lequel travaille l'autre discussion). Le salon 📡・serveur-minecraft est créé par
le bot s'il n'existe pas (comme `setup.js`), noté dans `settings` (`mc_log_channel`) ; `settings` ne garde aussi que
de l'état interne (`mc_last_seq`, `mc_journal_id`, `mc_state`, `mc_status_msg`). Le secret ne va **jamais** dans
`settings` (recopié dans les sauvegardes de structure) ni dans Discord.

### 2.4 Pannes : qui fait quoi quand l'autre est coupé

| Situation | Comportement |
|---|---|
| **Bot éteint**, serveur allumé | Le serveur continue d'écrire ses événements dans `plugins/LEQG/discord/evenements.jsonl` (numérotés, gardés 14 jours / 2 000 lignes). La liaison en jeu (`/discord lier`) donne quand même un code, valable 10 min ; s'il expire, on en redemande un. Rien d'autre ne change en jeu. |
| Bot rallumé | Il demande `evenements {depuis: mc_last_seq}` et poste ce qu'il a raté, avec l'heure réelle (« 🕒 il y a 2 h ») ; au-delà de 20 événements en retard, un seul résumé. |
| **Serveur éteint** (arrêt prévu) | Le bot avait reçu `arret-prevu` (compte à rebours) puis `arret` : il poste « 🔴 Serveur arrêté » (ou « 🔄 redémarrage en cours ») puis « 🟢 de retour » au démarrage. |
| **Serveur planté ou figé** | § 2.5. |
| Serveur éteint pendant le récap du dimanche | Le bot utilise sa dernière copie des stats (rafraîchie toutes les heures, § 5.4) et l'indique en petit (« données de 18 h 00 »). |
| Serveur éteint, `/stat` ou `/inventaire` | Stats : la copie du bot (« ⏸ serveur éteint, chiffres de 18 h 00 »). Inventaire et fiche : « Le serveur est éteint, réessaie quand il est en ligne » (pas de copie d'inventaire hors du serveur). |
| Secret différent des deux côtés | Le bot poste **une fois** dans 🤖・logs-bot : « Le mot de passe Minecraft ne correspond pas : recopie `discord/secret.txt` dans `.env` (MC_SECRET) ». `leqg discord diag` compte les refus. |
| Plugin en **mode sécurité** (data.yml illisible) | Le module Discord reste actif en lecture (état, événements, dont un événement `mode-securite`) ; `lier`/`delier` refusés. |
| Monde des mini-jeux / loup-garou en cours | Aucun effet : l'API ne touche jamais au monde ni aux joueurs. |
| **Arrêt depuis le panneau Minestrator** (bouton « Arrêter », sans compte à rebours) | Le bot ne peut pas lire l'événement `arret` à temps (l'API s'arrête avec le serveur) : il voit « injoignable ». Il écrit donc un message **neutre** (« 🔴 Serveur injoignable depuis 21:03 ») et le **corrige** au retour d'après les événements : « 🔴 Arrêté normalement à 21:03 » (`arret` trouvé) ou « 💥 Plantage » (`demarrage-apres-plantage`). |
| **Sauvegarde restaurée** (SmartBackup) | `evenements.jsonl` et sa numérotation reviennent en arrière. Chaque journal a un identifiant aléatoire (`journal`), renvoyé par `evenements` ; si l'identifiant change ou si `dernier < mc_last_seq`, le bot repart du début du journal au lieu d'attendre des numéros qui ne viendront jamais. Idem `liens.yml` : la copie du bot est resynchronisée sur celle du plugin (le plugin fait foi). |

### 2.5 Détection de plantage

Trois signaux, combinés par le bot toutes les 10 s :
1. **API** `etat` : répond ? `dernierTick` a-t-il moins de 15 s ? (Le thread HTTP répond même si le thread principal
   est bloqué : on distingue « figé » de « éteint ».)
2. **Server List Ping** sur le port du jeu (le protocole de l'écran « Multijoueur » : handshake + status) : le
   processus Java accepte-t-il les connexions ? Donne aussi le MOTD (maintenance) et le nombre de joueurs.
3. **Ce que le plugin a annoncé** : un `arret-prevu`/`arret` récent rend l'absence normale.

États : `EN_LIGNE` → `FIGE` (API répond mais `dernierTick` > 30 s) → `INJOIGNABLE` (ni API ni ping). Le bot poste
seulement après **3 échecs de suite** (≈ 30 s, pour ne pas crier au loup) :
- « 🟠 Le serveur ne répond plus depuis 30 s (figé : la dernière activité date de 21:03:12) » ;
- « 🔴 Le serveur est injoignable depuis 21:03 » si rien n'était prévu (sans crier au plantage : un arrêt depuis le
  panneau ressemble exactement à ça ; le message est corrigé au retour, § 2.4) ;
- puis « 🟢 Le serveur est revenu après 2 min 10 » à la reprise.

**Côté plugin, la preuve après coup** : un fichier `discord/battement` réécrit toutes les 30 s et un marqueur
`discord/arret-propre` écrit dans `onDisable`. Au démarrage, s'il n'y a pas de marqueur, l'événement `demarrage`
dit « après un arrêt brutal, dernière activité à 21:03:40 » (marche même si le bot était éteint pendant le
plantage). Minestrator relançant le serveur tout seul, le salon montrera en général : 🔴 injoignable → 🟢 démarré
(après un arrêt brutal). Le marqueur `arret-propre` est **effacé** au démarrage (sinon un plantage suivant passerait
pour un arrêt propre). Si le Server List Ping répond mais avec une version ou un MOTD qui ne sont pas les nôtres (page
d'attente d'un hébergeur), le bot le compte comme « éteint ».

### 2.6 Les événements (journal du serveur)

Fichier `plugins/LEQG/discord/evenements.jsonl`, une ligne JSON par événement : `{ "n": 412, "t": …, "type": …,
"donnees": {…} }`. Numérotation persistante (le dernier numéro est relu au démarrage). Écriture en ajout + `fsync`
léger (asynchrone, ordre garanti par un seul exécuteur, comme `GameState`).

| type | Déclencheur (classe) | Salon | Exemple de message |
|---|---|---|---|
| `demarrage` | `LeqgPlugin.onEnable` (fin) | 📡 serveur | 🟢 **Serveur démarré** — LEQG 2.5.0 · Paper 26.3 · démarré en 41 s |
| `mise-a-jour` | au démarrage, version ≠ `derniere-version` mémorisée | 📡 | ⬆️ **Mise à jour : 2.4.1 → 2.5.0** |
| `jar-en-attente` | `JarEnMemoire.surDisque(getFile())` (et le dossier `update/`) donne une autre version : **nouvelle tâche** du module Discord, toutes les 5 min, asynchrone (rien de tel n'existe en 2.4.1) | 📡 (staff ?) | 📦 Une nouvelle version (2.5.1) est déposée, elle s'installera au prochain redémarrage |
| `demarrage-apres-plantage` | pas de `arret-propre` | 📡 | ⚠️ Démarré après un arrêt brutal (dernière activité 21:03:40) |
| `arret-prevu` | `RestartCountdown` démarre (durée, raison, fin : redémarrage / arrêt / maintenance) | 📡 | ⏳ **Redémarrage dans 15 min** — « mise à jour » (par Léo) |
| `arret-annule` | compte à rebours annulé | 📡 | ✖️ Redémarrage annulé |
| `arret` | `onDisable` (dernier message servi : la boucle de 10 s le récupère pendant le compte à rebours final, sinon il est lu au démarrage suivant) | 📡 | 🔴 Serveur arrêté (redémarrage prévu) |
| `maintenance` / `maintenance-fin` | `Maintenance.activer` / `desactiver` / expiration (2.4.1) | 📡 | 🛠️ **Maintenance** jusqu'à 22 h 30 — « nouvelle carte BedWars » |
| `sanction` | `core.moderation.Journal` (ajout) | 🔨 modération (staff) | 🔨 **Ban 1 jour** : Pseudo, par Léo — raison : Grief |
| `mode-securite` | `GameState.isLoadFailed()` | 📡 + 🤖 logs-bot | 🛑 LEQG en mode sécurité : data.yml illisible |
| `diag` | au démarrage, si `leqg diag` trouve des avertissements | 🤖 logs-bot ou 📡 staff | ⚠️ 2 avertissements au démarrage : … |
| `lien` / `delien` | liaison | 🔨 modération (staff, discret) | 🔗 Pseudo est lié à @Ami |

**Textes venus du jeu** (raison d'une sanction, d'une maintenance, d'un compte à rebours, pseudo de l'auteur) : le bot
les passe par `escapeMarkdown` de discord.js, retire les liens masqués `[texte](url)` et coupe à 200 caractères ; tous
les envois du module ont `allowedMentions: { parse: [] }` (un `@everyone` tapé dans une raison ne notifie personne).
Les pseudos Minecraft contiennent souvent `_` (italique en Markdown) : toujours échappés.

Non envoyés par défaut (spam) : connexions et déconnexions des joueurs, résultats des mini-jeux. Possibles plus tard
dans un salon à part si le propriétaire le veut (« 🎮・qg-en-direct »).

---

## 3. Le salon des logs

- Nouveau salon **📡・serveur-minecraft** (lecture seule pour les membres, le bot écrit). Réglage `mc_log_channel`.
  Proposition : **visible par tous les membres** (savoir si le serveur est allumé sert à tout le monde), les
  sanctions et liens partant dans 🔨・Modération (`log_moderation`, déjà réservé à l'équipe). À confirmer (§ 11).
- Un **message épinglé « état »** mis à jour (édité, pas reposté) toutes les minutes : 🟢 En ligne · 3 joueurs
  (Pseudo1, Pseudo2, Pseudo3) · LEQG 2.5.0 · en ligne depuis 5 h 12. Rouge si éteint, orange si maintenance.
  (Même idée que le message d'état du bot dans ⚙️・panneau-admin.)
- Embeds aux couleurs existantes (`config.colors.ok/ko/warn/info`), `allowedMentions: { parse: [] }` (personne n'est
  notifié).

---

## 4. Lier son compte Discord et son compte Minecraft

### 4.1 Le parcours
1. En jeu : `/discord lier`. Le plugin crée un code **à usage unique** de 6 caractères (alphabet sans confusion :
   `ABCDEFGHJKMNPQRSTUVWXYZ23456789`), valable 10 min, rattaché à l'UUID ; un nouveau code annule l'ancien.
   ```
   🔗 Ton code : K7M-Q2P   (clique pour le copier)
   Sur le Discord du QG, tape :  /minecraft lier code:K7MQ2P
   Il marche 10 minutes, une seule fois.
   ```
2. Sur Discord : `/minecraft lier code:K7MQ2P` (tirets et minuscules acceptés). Le bot envoie `lier {code,
   discord: i.user.id, nom: i.user.username}`.
3. Le plugin vérifie (code connu, pas expiré, pas déjà utilisé, Discord pas déjà lié ailleurs), enregistre, efface le
   code, et prévient le joueur en jeu s'il est connecté : « ✔ Ton compte est lié à **@Ami** sur Discord. » Puis, une
   fois : ce que ça permet et **ce que les admins peuvent voir** (§ 8).
4. Réponse Discord (privée) : « ✅ Te voilà lié à **Pseudo** ! Essaie `/stat` et `/inventaire`. »

**Usurpation (contre-examen)** : le seul vrai risque est qu'un joueur donne son code à quelqu'un d'autre (« passe-moi
ton code, je vais t'aider ») : l'autre compte Discord verrait alors son inventaire. Parades : le message du code dit
« ne le donne à personne, même à un admin » ; après la liaison, le joueur reçoit en jeu le **nom d'utilisateur
unique** Discord lié (pas le pseudo d'affichage, qu'on peut copier sur n'importe qui) avec un bouton cliquable
« Ce n'est pas moi → délier » ; et le salon 🔨・Modération reçoit l'événement `lien`. Tout nom venu de Discord est
inséré en jeu avec `Placeholder.unparsed` (`core.Msg`) : un pseudo Discord du genre `<click:run_command:…>` ne
devient jamais une balise MiniMessage. Côté plugin, en plus des 5 essais par compte Discord, au plus **30 codes faux
par heure au total** (au-delà, `lier` est refusé 1 h et `leqg diag` le signale) : même un bot compromis ne peut pas
deviner un code (31⁶ ≈ 887 millions de possibilités). Le bot n'accepte `/minecraft lier` que dans le serveur Discord
du QG (pas en message privé).

Pourquoi le code va **du jeu vers Discord** : il prouve qu'on contrôle le compte Minecraft (il faut être connecté
en jeu), et Discord fournit l'identité Discord (l'interaction est authentifiée par Discord). On tape le code sur
Discord, plus facile au téléphone que dans le chat du jeu. 5 essais ratés par compte Discord et par heure maximum.

### 4.2 Stockage
- **Source de vérité : le plugin**, `plugins/LEQG/discord/liens.yml` (`uuid: {discord, nom-discord, pseudo, depuis}`),
  écriture atomique comme `Journal`, sauvegardé par SmartBackup avec le reste.
- **Copie dans le bot** : table `mc_links (discord_id TEXT PRIMARY KEY, uuid TEXT UNIQUE NOT NULL, pseudo TEXT,
  linked_at INTEGER)`, resynchronisée par `liens` au démarrage du bot, toutes les 10 min et après chaque
  `lier`/`delier` (pour que le récap et `/stat` marchent serveur éteint).
- **Un compte Discord ↔ un compte Minecraft** (unicité des deux côtés). Lier un autre compte : « délie d'abord ».
  Compte Minecraft déjà lié à quelqu'un d'autre : refus (« demande à un admin »).

### 4.3 Délier, admin
- Joueur : `/discord delier` en jeu ou `/minecraft delier` sur Discord.
- Admin : `/mc-admin delier joueur:` (Discord) ou `leqg discord delier <pseudo>` (jeu/console), `leqg discord liens`.
- Membre qui quitte le Discord : le lien reste (il peut revenir) mais il n'apparaît plus dans le récap ni dans les
  classements Discord (filtre sur `guild.members.cache`).
- Changement de pseudo Minecraft : rien à faire (UUID) ; le pseudo affiché est mis à jour à la connexion.

---

## 5. Statistiques

### 5.1 Les statistiques vanilla (lisibles)

Liste exacte relevée dans `paper-api-26.3.build.263` (`org.bukkit.Statistic`, **86** valeurs, recomptées au
contre-examen avec `javap` : 78 sans sous-type + 8 avec ; les noms ci-dessous sont tous présents ; à revérifier à
chaque nouvelle version de Paper, un test JUnit liste les noms et échoue si une valeur apparaît ou disparaît, pour
penser à la traduire).

**Sans sous-type (UNTYPED, 78)** :
- *Temps* : `PLAY_ONE_MINUTE` (en ticks malgré son nom : temps de jeu), `TOTAL_WORLD_TIME`, `TIME_SINCE_DEATH`,
  `TIME_SINCE_REST`, `SNEAK_TIME`, `LEAVE_GAME` (déconnexions).
- *Déplacements (cm)* : `WALK_ONE_CM`, `SPRINT_ONE_CM`, `CROUCH_ONE_CM`, `WALK_ON_WATER_ONE_CM`,
  `WALK_UNDER_WATER_ONE_CM`, `SWIM_ONE_CM`, `FALL_ONE_CM`, `CLIMB_ONE_CM`, `FLY_ONE_CM`, `AVIATE_ONE_CM` (élytres),
  `BOAT_ONE_CM`, `MINECART_ONE_CM`, `HORSE_ONE_CM`, `PIG_ONE_CM`, `STRIDER_ONE_CM`, `HAPPY_GHAST_ONE_CM`,
  `NAUTILUS_ONE_CM` ; `JUMP`.
- *Combat* : `DEATHS`, `MOB_KILLS`, `PLAYER_KILLS`, `DAMAGE_DEALT`, `DAMAGE_DEALT_ABSORBED`, `DAMAGE_DEALT_RESISTED`,
  `DAMAGE_TAKEN`, `DAMAGE_ABSORBED`, `DAMAGE_RESISTED`, `DAMAGE_BLOCKED_BY_SHIELD`, `TARGET_HIT`, `RAID_TRIGGER`,
  `RAID_WIN`.
- *Vie quotidienne* : `ANIMALS_BRED`, `FISH_CAUGHT`, `CAKE_SLICES_EATEN`, `SLEEP_IN_BED`, `SLEEP_IN_STRAW_BED`,
  `TALKED_TO_VILLAGER`, `TRADED_WITH_VILLAGER`, `ITEM_ENCHANTED`, `DROP_COUNT`, `BELL_RING`, `FLOWER_POTTED`,
  `RECORD_PLAYED`, `NOTEBLOCK_PLAYED`, `NOTEBLOCK_TUNED`, `ARMOR_CLEANED`, `BANNER_CLEANED`, `CLEAN_SHULKER_BOX`,
  `CAULDRON_FILLED`, `CAULDRON_USED`.
- *Coffres et blocs utiles* : `CHEST_OPENED`, `ENDERCHEST_OPENED`, `SHULKER_BOX_OPENED`, `OPEN_BARREL`,
  `TRAPPED_CHEST_TRIGGERED`, `DISPENSER_INSPECTED`, `DROPPER_INSPECTED`, `HOPPER_INSPECTED`,
  `CRAFTING_TABLE_INTERACTION`, `FURNACE_INTERACTION`, `INTERACT_WITH_BLAST_FURNACE`, `INTERACT_WITH_SMOKER`,
  `BREWINGSTAND_INTERACTION`, `BEACON_INTERACTION`, `INTERACT_WITH_ANVIL`, `INTERACT_WITH_GRINDSTONE`,
  `INTERACT_WITH_SMITHING_TABLE`, `INTERACT_WITH_STONECUTTER`, `INTERACT_WITH_LOOM`,
  `INTERACT_WITH_CARTOGRAPHY_TABLE`, `INTERACT_WITH_LECTERN`, `INTERACT_WITH_CAMPFIRE`.

**Avec sous-type (8)** : `MINE_BLOCK` (par bloc), `USE_ITEM` (par objet : blocs posés, nourriture mangée, outils
utilisés), `BREAK_ITEM` (outils cassés), `CRAFT_ITEM`, `PICKUP`, `DROP` (par objet), `KILL_ENTITY` (par créature),
`ENTITY_KILLED_BY` (tué par quelle créature).

**Lecture** :
- Joueur **en ligne** : `Player#getStatistic(...)` sur le thread principal. Pour les sous-types, on ne parcourt que
  des listes utiles (tous les `Material` blocs pour `MINE_BLOCK` serait ~1 100 appels × joueurs : acceptable une fois
  par heure, mais on préfère le fichier, ci-dessous).
- Joueur **hors ligne**, et pour les instantanés : lecture **asynchrone** du fichier JSON de stats de Minecraft
  **`world/players/stats/<uuid>.json`** (confirmé au contre-examen sur les mondes des bancs 2.4.0 : `world/players/`
  contient `advancements/`, `data/`, `stats/` ; le fichier a la forme `{"stats": {"minecraft:custom": {…}, …},
  "DataVersion": …}`). Il ne contient que les valeurs non nulles, avec toutes les sous-catégories
  (`minecraft:mined`, `minecraft:used`, `minecraft:killed_by`, `minecraft:custom`…). `OfflinePlayer#getStatistic`
  existe aussi (lit le disque) en secours.
- Pour un joueur en ligne, le fichier peut avoir jusqu'à 5 min de retard (sauvegarde automatique) : l'instantané
  prend donc l'API pour les joueurs en ligne (liste fixe des ~120 clés utiles) et le fichier pour les autres.

**⚠️ Isoler la survie (règle d'or du projet)** : les statistiques de Minecraft sont **par joueur, pas par monde**.
Une mort au BedWars ou au Spleef compte dans `DEATHS`, des blocs posés au Build Battle dans `USE_ITEM`… « Qui est
mort le plus » serait faux. Solution, sans rien toucher à la survie :
- à chaque `EspaceChangeEvent` **survie → mini-jeux**, le plugin prend une photo des stats vanilla du joueur
  (`discord/stats/<uuid>.yml`, section `depart`) ;
- à chaque retour **mini-jeux → survie** (y compris le retour après une déconnexion ou un plantage, via le
  `Passage` du coffre de survie), il ajoute la différence à `hors-survie` ;
- **stats de survie = vanilla − hors-survie** ; les stats « mini-jeux » de Minecraft (morts, distance…) sont la
  partie `hors-survie`, un bonus gratuit.
- **Contre-examen, cas limites** : (1) après un **plantage**, Minecraft relit les stats depuis le disque, qui peuvent
  être **plus anciennes** que la photo de départ (prise en mémoire) : une différence négative est ramenée à 0 (on
  perd au pire quelques minutes de mini-jeux, jamais de la survie) ; (2) un joueur qui se **déconnecte** pendant un
  mini-jeu et ne revient pas de la semaine fausserait le récap : la différence est donc aussi close à la
  déconnexion (`PlayerQuitEvent` d'un joueur en espace mini-jeux, photo mise à jour), et le retour `CONNEXION` ne
  recompte que depuis cette photo ; (3) la photo est écrite sur disque (atomique) **avant** que le joueur parte, comme
  le coffre de survie.
- Le loup-garou se joue **dans** la survie : ses morts « de jeu » ne sont pas de vraies morts Minecraft (`Cause`
  du LG), donc rien à corriger.
Tests : un joueur qui meurt 3 fois au Spleef et 1 fois en survie → `/stat` dit 1 mort en survie, 3 aux mini-jeux ;
idem si le serveur est tué pendant la partie (bancs B1-B12 existants + un nouveau scénario).

### 5.2 Les statistiques LEQG à ajouter (compteurs du plugin)

Un service `Compteurs` (dans le **noyau**, `fr.leqg.core.stats`, et non dans `fr.leqg.discord` : les modules social,
mini-jeux et loup-garou ne doivent pas dépendre du module Discord, et les compteurs tournent même module Discord
désactivé, dès sa première version, pour avoir de l'historique). **Sûr entre threads** (`ConcurrentHashMap` +
`LongAdder`) : la radio et le vocal comptent depuis le thread réseau de Simple Voice Chat : `ajouter(UUID, String cle, long n)`, `max(UUID, cle, valeur)`,
`min(...)`. Stockage `plugins/LEQG/stats/compteurs/<uuid>.yml` (écrit par l'autosave, atomique). Les modules
appellent `plugin.compteurs()` ; un module coupé (mode sécurité) n'appelle rien.

| Clé | Ce que ça compte | Où brancher |
|---|---|---|
| `survie.temps-nuit-reelle` | temps de jeu entre 0 h et 6 h (heure de Paris) | tâche chaque minute (nouvelle, `fr.leqg.discord`) |
| `survie.sessions`, `survie.plus-longue-session` | connexions, plus longue session | `PlayerJoinEvent` / `PlayerQuitEvent` |
| `survie.immobile` | temps sans bouger ni parler (> 5 min = « statue ») | tâche chaque minute (position + dernier message) |
| `survie.biomes` (ensemble) | biomes différents visités | `survie.Sidebars`/`SidebarView` (calcule déjà le biome) |
| `survie.distance-max-spawn`, `survie.y-min`, `survie.y-max` | plus loin du spawn, plus profond, plus haut | même tâche |
| `survie.temps-nether`, `survie.temps-end` | temps passé par dimension | même tâche (`SurvivalWorlds`) |
| `survie.morts.<cause>` | cause de chaque mort de survie (chute, lave, noyade, creeper, joueur…) | `PlayerDeathEvent` filtré sur les mondes de survie (`SurvivalWorlds`) |
| `survie.derniere-mort` | lieu, cause, date (pour la fiche) | idem (+ `getLastDeathLocation`) |
| `chat.messages`, `chat.global` | messages de proximité / pour tous (`!`, `/g`) | `social.ChatListener` / `ProximityRouter`, `GlobalCommand` |
| `chat.prives` | messages privés envoyés (nombre seulement) | `social.PrivateCommand` |
| `chat.censures` | mots remplacés par le filtre (**si** `compter-insultes: true`) | `social.InsultFilter` |
| `radio.transmissions`, `radio.secondes` | messages radio, temps parlé à la radio | `social.voice.TransmissionTracker` |
| `radio.frequence-preferee` | fréquence la plus utilisée | `social.voice.RadioState` / `Frequencies` |
| `radio.fabriques` | talkies fabriqués | `RadioListener` (craft) |
| `vocal.secondes-parle` | temps où le joueur parle en proximité (**jamais le contenu**) — **seulement si le propriétaire l'accepte** (nouveau type de mesure sur le vocal, à annoncer aux joueurs) ; réglage `stats.compter-temps-vocal: false` par défaut | `social.voice.SpeakerTracker` |
| `mj.<jeu>.parties`, `mj.<jeu>.victoires`, `mj.<jeu>.podiums` | par jeu (spleef, bedwars, buildbattle, loupgarou en 2.6.0) | `minijeux.jeu.Partie#terminer(Resultat)` (méthode **privée** : y ajouter l'appel ; `gagnants()` donne des **pseudos**, à convertir en UUID avec les joueurs de la partie au moment de la fin) |
| `mj.<jeu>.eliminations`, `mj.<jeu>.elimine` | qui élimine qui | `Partie#mortelle(p, cause, killer)` (il n'y a pas de `eliminer`) |
| `mj.<jeu>.abandons` | parties quittées | `Partie#abandon(...)` (privée ; pas de `quitter`) |
| `bedwars.lits-detruits`, `bedwars.kills-finaux`, `bedwars.lit-perdu` | | `jeux.bedwars.Vies` / `BaseQG` / `PartieBedWars` |
| `bedwars.achats`, `bedwars.diamants`, `bedwars.emeraudes` | | `jeux.bedwars.Boutique` / `MenuBoutique`, `Generateurs` (ramassage) |
| `buildbattle.points`, `buildbattle.meilleure-note` | votes reçus | `jeux.buildbattle.Votes` |
| `spleef.manches-gagnees`, `spleef.blocs-casses` | | `jeux.spleef.Manches`, `PartieSpleef` |
| `lg.parties`, `lg.victoires.village`, `lg.victoires.loups`, `lg.role.<role>` | | `loupgarou.JeuLG` (fin : `coeur.Victoire.verifier`), `coeur.Habitant` (rôle, camp) |
| `lg.morts.<cause>` (griffe, poison, vote, chagrin…), `lg.premiere-nuit` | | `coeur.Morts.tuer` / `Habitant.mourir(Cause, jour)` |
| `lg.votes-recus`, `lg.votes-justes` | « le suspect n° 1 », « le flair » | `coeur.Scrutin` / `Vote` |
| `lg.devorations` (loups), `lg.survies` | | `coeur.Aube`, `coeur.Victoire` |
| `moderation.avertissements` (**admins seulement**) | | `core.moderation.Journal` (2.4.1) |
| `couleur.changements`, `skin.…` | (gadgets, facultatif) | `survie.CouleurCommand` |

Règle : les compteurs mini-jeux ne sont touchés qu'après `partie.dansLArene(p)` / `Presence.partieDe` (la « règle
d'or du code de jeu »). Aucun compteur n'est écrit pour une partie d'essai (`jeux.essai`).

### 5.3 Ce que `/stat` montre (catégories)
1. **Général** : temps de jeu (survie), jours de jeu, sessions, première venue, dernière venue, morts, mobs tués.
2. **Exploration** : distance totale et par moyen (pied, course, nage, élytres, bateau, cheval, cochon, happy ghast,
   nautilus…), sauts, biomes visités, plus loin du spawn, plus profond/haut, Nether/End.
3. **Combat** : morts par cause, tué par (top 5 créatures), mobs tués (top 5), dégâts donnés/reçus/bloqués,
   joueurs tués, raids.
4. **Travail** : blocs minés (top 10 + minerais : diamant, émeraude, ancien débris…), blocs posés, objets fabriqués,
   outils cassés, poissons, animaux élevés, échanges, enchantements, coffres ouverts.
5. **Vie au QG** : messages (proximité/global), radio (messages, temps, fréquence préférée), temps de parole en
   vocal, nuits blanches, temps immobile.
6. **Mini-jeux** : par jeu (parties, victoires, % de victoires, éliminations), + stats vanilla « hors survie ».
7. **Loup-garou** : parties, victoires par camp, rôles joués, morts par cause, votes reçus.

Périodes : `toujours` (défaut) et `semaine` (différence avec l'instantané d'il y a 7 jours).

### 5.4 Historique : les instantanés
- **Le plugin** écrit un instantané par jour **à 20 h, heure de Paris** (contre-examen : à 4 h, la « semaine » du
  dimanche 20 h aurait duré 7 jours et 16 h ; à 20 h elle colle au bilan du bot ; si le serveur est éteint à 20 h,
  l'instantané est pris au démarrage suivant et daté de l'heure réelle) : `plugins/LEQG/stats/instantanes/AAAA-MM-JJ.json.gz`
  (tous les joueurs connus : clés vanilla utiles + compteurs LEQG ; ~20 Ko par joueur non compressé), gardés
  60 jours (`instantanes-jours`). Écriture asynchrone, données copiées sur le thread principal d'abord.
- `stats-tous {depuis: "2026-12-06"}` renvoie l'état actuel **et** la différence avec l'instantané de cette date
  (ou le plus proche avant). Le calcul de la semaine se fait donc côté serveur, même si le bot était éteint toute la
  semaine.
- **Le bot** garde une copie (table `mc_stats_cache (uuid, json, at)` rafraîchie toutes les heures quand le serveur
  répond, et `mc_weekly (week, json)` = le résultat du dimanche). Si le serveur est éteint le dimanche à 20 h, il
  utilise la dernière copie (« chiffres de 18 h 00 »).
- Les instantanés ne contiennent que des nombres, ni inventaire ni position.

### 5.5 Les trophées Minecraft du dimanche (idées, avec la stat derrière)

Chaque trophée a un **seuil** (pas de trophée « Le Kangourou » pour 3 sauts) et ne va qu'à quelqu'un qui a joué
cette semaine. On en tire **8 au maximum** par semaine, en variant (un même trophée pas plus de 2 semaines de suite
s'il y a d'autres candidats). Période : différence de la semaine, **survie seulement** sauf mention.

| # | Trophée | Stat | Seuil indicatif | Phrase |
|---|---|---|---|---|
| 1 | 💀 L'Abonné au respawn | `DEATHS` (survie) | ≥ 3 | « 7 morts cette semaine. Le lit, c'est sa deuxième maison. » |
| 2 | 🧨 L'Ami des creepers | `ENTITY_KILLED_BY:creeper` | ≥ 1 | « Explosé 3 fois. Il les invite à dîner. » |
| 3 | 🪂 Le Parachutiste sans parachute | `survie.morts.chute` | ≥ 2 | « Mort de chute 4 fois. » |
| 4 | 🔥 Le Barbecue | `survie.morts.lave` + `feu` | ≥ 1 | « Grillé dans la lave 2 fois. » |
| 5 | 🐟 Le Poisson rouge | `survie.morts.noyade` | ≥ 1 | « Oublie qu'il faut respirer. » |
| 6 | 😵 Le Kamikaze | morts ÷ temps de jeu | ≥ 3 morts | « Une mort toutes les 38 minutes en moyenne. » |
| 7 | ⛏️ Le Mineur de fond | `MINE_BLOCK` total | ≥ 2 000 | « 14 532 blocs cassés. Il ne voit plus le soleil. » |
| 8 | 💎 Le Chanceux | `MINE_BLOCK` diamond_ore + deepslate_diamond_ore | ≥ 5 | « 23 diamants minés. » |
| 9 | 🧱 L'Architecte | `USE_ITEM` sur des blocs (posés) | ≥ 2 000 | « 8 210 blocs posés. » |
| 10 | 🏃 Le Marathonien | somme des `*_ONE_CM` à pied/course | ≥ 20 km | « 42,1 km à pied, soit un vrai marathon. » |
| 11 | 🦘 Le Kangourou | `JUMP` | ≥ 3 000 | « 9 870 sauts. Ses genoux portent plainte. » |
| 12 | 🥷 Le Ninja | `CROUCH_ONE_CM` + `SNEAK_TIME` | ≥ 30 min | « 1 h 12 accroupi. » |
| 13 | 🛌 La Marmotte | `SLEEP_IN_BED` + `SLEEP_IN_STRAW_BED` | ≥ 5 | « A dormi 9 nuits. » |
| 14 | 🦉 Le Hibou | `survie.temps-nuit-reelle` | ≥ 1 h | « 3 h 40 de jeu entre minuit et 6 h. Il a école demain ? » |
| 15 | 🎣 Le Pêcheur du dimanche | `FISH_CAUGHT` | ≥ 10 | « 54 poissons. » |
| 16 | 🐄 Le Fermier | `ANIMALS_BRED` | ≥ 10 | « 31 bébés animaux. » |
| 17 | 🗡️ Le Boucher | `MOB_KILLS` | ≥ 100 | « 412 monstres et animaux tués. » |
| 18 | 🔪 Le Traître | `PLAYER_KILLS` (survie, PvP activé) | ≥ 1 | « A tué 2 potes. En survie. Sans prévenir. » |
| 19 | 🍰 Le Gourmand | `CAKE_SLICES_EATEN` + `USE_ITEM` nourriture | ≥ 50 | « 87 choses mangées, dont 12 parts de gâteau. » |
| 20 | 🗑️ Le Bordélique | `DROP_COUNT` | ≥ 300 | « A jeté 640 objets par terre. » |
| 21 | 💸 L'Accro au shopping | `TRADED_WITH_VILLAGER` | ≥ 20 | « 63 échanges avec les villageois. » |
| 22 | 🔨 Le Casseur d'outils | `BREAK_ITEM` total | ≥ 5 | « 11 outils cassés. Le forgeron l'adore. » |
| 23 | 🧭 L'Explorateur | `survie.biomes` (nouveaux cette semaine) / `distance-max-spawn` | ≥ 5 biomes | « 9 nouveaux biomes, jusqu'à 6 400 blocs du spawn. » |
| 24 | 🕳️ Le Spéléologue | `survie.y-min` | ≤ −50 | « Descendu jusqu'à Y = −59. » |
| 25 | 🚣 Le Capitaine | `BOAT_ONE_CM` | ≥ 2 km | « 8,3 km en bateau. » |
| 26 | 🐷 Le Cavalier de l'extrême | `PIG_ONE_CM` / `STRIDER_ONE_CM` | ≥ 100 m | « 340 m à dos de cochon. Respect. » |
| 27 | 🗿 La Statue | `survie.immobile` | ≥ 1 h | « 2 h 15 connecté sans bouger d'un bloc. » |
| 28 | 👻 Le Fantôme du serveur | temps de jeu élevé, distance et messages faibles | rapport | « 6 h en ligne, 200 m parcourus, 0 message. » |
| 29 | 📻 Le Radioamateur | `radio.transmissions` | ≥ 30 | « 112 messages radio, fréquence préférée : 7. » |
| 30 | 💬 La Commère | `chat.messages` | ≥ 100 | « 430 messages dans le chat du jeu. » |
| 31 | 🤬 Le Charretier | `chat.censures` (si activé) | ≥ 5 | « 17 mots censurés par le filtre. » |
| 32 | 🏆 Le Champion des mini-jeux | `mj.*.victoires` | ≥ 3 | « 9 victoires (dont 5 au Spleef). » |
| 33 | 🛏️ Le Casseur de lits | `bedwars.lits-detruits` | ≥ 2 | « 6 lits détruits au BedWars. » |
| 34 | 🐺 Le Grand Méchant Loup | `lg.victoires.loups` + `lg.devorations` | ≥ 1 | « Gagné avec la meute, 4 villageois dévorés. » |
| 35 | 🕵️ Le Suspect n° 1 | `lg.votes-recus` | ≥ 5 | « 14 votes contre lui au loup-garou. Tout le monde le soupçonne. » |
| 36 | ⚰️ Le Premier servi | `lg.premiere-nuit` | ≥ 1 | « Dévoré dès la première nuit. » |
| 37 | 🔁 Le Yo-yo | `LEAVE_GAME` / `survie.sessions` | ≥ 15 | « Connecté et déconnecté 23 fois. » |

Le texte « joueur » du trophée : la mention Discord si le joueur est lié (`<@id>`, sans notification), sinon son
pseudo Minecraft (§ 11 : afficher ou non les joueurs non liés).

### 5.6 Format et intégration exacte au récap du dimanche

**Messages** (dans 📊・Statistiques, juste après les trophées Discord) :
1. Un embed **« ⛏️ Le QG dans Minecraft cette semaine »** : description « **12 h 40** de jeu à **5** joueurs ·
   **31** morts · **48 210** blocs cassés · **126 km** parcourus · **14** parties de mini-jeux · **2** parties de
   loup-garou » ; champs « 🕹️ Les plus présents » (top 3 temps de jeu), « 🎮 Mini-jeux » (gagnants par jeu),
   « 🐺 Loup-garou » (parties, camp gagnant), « 📌 Record de la semaine » (une stat étonnante) ; pied « Survie
   seulement, mini-jeux comptés à part · chiffres de 20 h 02 ».
2. Une **image** « LES TROPHÉES MINECRAFT DE LA SEMAINE » : on **réutilise `trophiesCard` de `src/lib/hud.js`** (même
   style néon, déjà fait pour les trophées Discord), avec une petite adaptation : accepter une entrée sans
   `member` (pseudo Minecraft + tête générique) et un titre paramétrable. Contenu texte de secours au-dessus
   (comme `trophiesMessage`).

**Code** (minimal, pour limiter les conflits avec l'autre discussion qui travaille sur le bot) :
- nouveau `src/features/minecraft/recap.js` qui exporte `minecraftWeekly(guild)` → `null` ou
  `{ embeds, files, content }` ;
- dans `weeklyStats.js` `tick()`, **après** le bloc des trophées, 2 lignes :
  ```js
  const mc = await minecraftWeekly(guild).catch((e) => (console.error('[minecraft]', e.message), null));
  if (mc) await ch.send({ ...mc, allowedMentions: { parse: [] } }).catch((e) => console.error('[minecraft]', e.message));
  ```
  Une panne Minecraft ne bloque jamais le bilan existant (il est déjà envoyé). `minecraftWeekly` renvoie `null` si
  le module n'est pas configuré ou si personne n'a joué de la semaine.
- Pas de préparation « à 19 h 55 » (le `tick` toutes les 10 min n'est pas aligné sur l'heure, il ne passerait pas
  forcément à 19 h 55) : `minecraftWeekly` demande `stats-tous {depuis: <dimanche dernier>}` en direct avec un délai
  de 10 s, et à défaut prend la copie horaire du bot (« chiffres de 18 h 00 »). Le bilan part entre 20 h 00 et 20 h 10,
  comme aujourd'hui.
- `/top` peut gagner des types « ⛏️ Minecraft : temps de jeu / morts / blocs… » plus tard (facultatif).

### 5.7 Le bot sait-il faire des images ? Oui
`@napi-rs/canvas` est déjà installé et utilisé (`hud.js` : `trophiesCard`, `dossierCard` ; `banner.js` ;
`voiceStats.js`). Aucune dépendance à ajouter. Les cartes `/stat` reprennent le style HUD (§ 6.1).

---

## 6. `/stat` et `/inventaire`

### 6.1 `/stat`
- `/stat [categorie] [periode] [partager]` : par défaut **réponse privée** (éphémère) avec une **image HUD**
  (carte « fiche de joueur » : tête générique, pseudo, temps de jeu, 6 chiffres clés, une barre par catégorie) et un
  embed détaillé ; boutons « Général · Exploration · Combat · Travail · Vie au QG · Mini-jeux · Loup-garou »
  (préfixe `mc:`, route ajoutée dans `ROUTES` ; `mc` n'est pas déjà pris). `partager:True` poste la carte dans le
  salon (pour se vanter). **Contre-examen** : chaque commande Minecraft commence par `deferReply({ flags: Ephemeral })`
  (l'appel au serveur peut dépasser les 2 s de `guard.js`, qui rendrait de toute façon la réponse privée) ; le
  partage se fait ensuite par un `channel.send` à part, et les boutons de catégorie d'une carte partagée ne
  répondent qu'à son auteur.
- Pas lié : « 🔗 Lie d'abord ton compte : en jeu, tape `/discord lier`. »
- **Voir les stats d'un autre** : les chiffres sont de toute façon publics dans le récap ; proposition : `/stat
  joueur:@Ami` montre ses stats **générales** à tout le monde (pas d'inventaire, pas de position, pas de stats de
  modération). À valider (§ 11) ; sinon réservé aux admins. Pendant une partie de **loup-garou**, `/stat` sur un autre
  participant répond « après la partie » (des chiffres qui bougent en direct pourraient trahir un loup).
- Exemple de texte (catégorie Combat) :
  ```
  ⚔️ Combat — Pseudo (depuis le début)
  💀 Morts : 23 (chute 7 · creeper 5 · zombie 4 · lave 3 · autres 4)
  🗡️ Créatures tuées : 1 284 (zombie 412 · squelette 301 · creeper 120…)
  ❤️ Dégâts donnés 18 940 · reçus 6 210 · bloqués au bouclier 1 130
  🔪 Joueurs tués : 2   🏰 Raids gagnés : 1
  ```

### 6.2 `/inventaire`
- `/inventaire [ender:True]` : **ton inventaire de survie**, privé. Si tu es dans les mini-jeux, c'est le contenu de
  ton **coffre de survie** (`core.espace.CoffreSurvie`/`CoffreStore`), pas le kit du BedWars. **Hors ligne
  (contre-examen)** : Paper n'a **aucune** API pour lire l'inventaire d'un joueur déconnecté (il faudrait décoder à la
  main le NBT de `world/players/data/<uuid>.dat`, fragile à chaque version) : en v1, « tu es hors ligne : inventaire
  disponible quand tu es connecté » (sauf si un coffre de survie existe, lu par le plugin). Pas de copie d'inventaire
  faite à la déconnexion (ce serait une donnée de plus à garder).
- Données envoyées par le plugin : pour chaque case (`0-35`, armure, main secondaire) `{ case, id:
  "minecraft:diamond_sword", n, nom (personnalisé), enchantements: [["sharpness",5]], usure: [123, 1561], leqg:
  "talkie" }` ; contenu des boîtes de Shulker (un niveau). Pas de livre écrit (texte privé) : seulement « livre
  écrit : *titre* ». Contenu des sacs (bundles) comme les boîtes de Shulker. **Les noms personnalisés (enclume) et
  titres de livres sont du texte libre** : échappés (`escapeMarkdown`), liens retirés, coupés à 50 caractères, jamais
  de mention.
- **Rendu, en deux étapes** :
  1. **v1 : texte** (sûr, rapide) : embed par section (Armure · Main secondaire · Barre d'action · Sac), une ligne
     par pile : « ⚔️ Épée en diamant — Tranchant V, Solidité III (usure 92 %) ». Noms français tirés d'un fichier
     de traduction (voir ci-dessous) ; à défaut, l'identifiant lisible (« diamond sword »).
  2. **v2 : image** façon inventaire du jeu, si le propriétaire le veut.
- **Textures et noms de Mojang** : les icônes d'objets et la traduction française (`fr_fr.json`) appartiennent à
  Mojang. **Jamais dans un dépôt** (celui du serveur est public ; celui du bot est privé mais on ne redistribue pas
  non plus). Options :
  - (recommandé pour la v2) **téléchargement à l'installation, sur le VPS**, depuis les serveurs officiels de Mojang
    (manifeste `piston-meta` → jar client 26.3 + index des ressources pour `fr_fr.json`, empreintes SHA-1 vérifiées),
    dans `data/minecraft-assets/` (ignoré par git). Le propriétaire a acheté le jeu ; rien n'est publié ; les images
    produites ressemblent à une capture d'écran du jeu, ce que Mojang autorise. Script `scripts/assets-minecraft.js`
    lancé une fois (et à chaque nouvelle version).
  - icônes **dessinées par nous** (carré de couleur + 2 lettres) : sans risque mais moche ;
  - **texte seulement** (v1).
- La traduction française des noms d'objets suit le même chemin (`fr_fr.json` téléchargé) ; tant qu'il manque,
  l'identifiant anglais lisible.

### 6.3 Qui voit quoi (confidentialité)

| Donnée | Le joueur lui-même | Les autres joueurs | Les admins Discord | Le salon public |
|---|---|---|---|---|
| Stats générales (temps, morts, blocs…) | ✔ | ✔ (si validé, § 6.1) | ✔ | ✔ dans le récap (trophées) |
| Stats « vie au QG » (messages, radio, vocal) | ✔ | nombre seulement dans le récap | ✔ | trophées |
| Mots censurés | ✔ | trophée seulement si activé | ✔ | si activé |
| Inventaire, coffre de l'Ender | ✔ | ✘ | ✔ **le joueur est prévenu** | ✘ |
| Position, fiche « état du joueur » | ✔ (`/minecraft moi` sans position ? sa propre position oui) | ✘ | ✔ **le joueur est prévenu** | ✘ |
| Avertissements / sanctions | ✔ les siens | ✘ | ✔ | ✘ (salon modération = équipe) |
| Contenu du vocal | **personne : jamais enregistré** | | | |
| Contenu des messages privés | ✘ (non transmis à Discord) | | | |

Pendant une partie de **loup-garou**, le rôle du joueur n'est **jamais** donné (ni stats « rôle en cours », ni dans
la fiche) ; **la fiche, la position et l'inventaire d'un participant ne sont donnés à personne** depuis Discord tant
que la partie dure (contre-examen : la première idée, « pas à un admin lié à un autre participant », se contournait
avec un admin non lié ou en passant l'information à un ami ; la fiche montrerait aussi la fréquence de radio, qui
trahit la meute, et les objets de rôle). Message : « Partie de loup-garou en cours : réessaie après. » Les stats LG ne
sont mises à jour qu'à la fin de la partie.

---

## 7. `/screen` : ce qui est possible, honnêtement

### 7.1 Pourquoi le serveur ne peut pas
Le serveur Minecraft ne reçoit **jamais** l'image de l'écran d'un joueur : il envoie le monde, le client le dessine
chez lui (avec ses réglages, ses packs, ses menus ouverts, son chat). Le serveur connaît la position, la direction du
regard, l'inventaire, la vie… mais pas l'écran.

### 7.2 Ce qu'il faudrait pour un vrai `/screen`, et pourquoi on le déconseille
- Un **mod client** (Fabric) qui, sur demande du serveur, ferait une capture d'écran et l'enverrait. Il faudrait
  l'écrire, l'ajouter au pack `LEQG-client.mrpack` (que tout le monde réinstalle), et le maintenir à chaque version.
- C'est de la **surveillance** : la capture montrerait aussi ce qui est à l'écran hors du jeu dans certains cas
  (fenêtre en plein écran fenêtré, notifications), les messages privés ouverts, etc. Entre potes, ça casse la
  confiance ; en droit (RGPD), il faudrait un consentement explicite et une information claire de chacun.
- Le joueur pourrait de toute façon le retirer (c'est son ordinateur) : ça ne protège de rien.
- **Ce qui existe déjà, sans rien coder, avec consentement** : le joueur partage lui-même son écran dans un salon
  vocal Discord (« Partager l'écran » / Go Live). C'est le seul vrai « /screen » honnête : on le propose dans la
  réponse de `/fiche` (« pour voir son écran, demande-lui de le partager en vocal »).
→ **Non recommandé.** Si le propriétaire y tient malgré tout : uniquement avec l'accord écrit de chaque joueur, une
annonce à l'écran à chaque capture, et jamais en secret. Ce n'est **pas** dans le plan.

### 7.3 L'alternative : la fiche « état du joueur » (admins)
`/fiche joueur:<pseudo ou @membre>` (admins Discord), réponse privée :
```
📋 Fiche de Pseudo — en direct (21:14:03)
🟢 En ligne depuis 1 h 52 · dans : Survie (Surface)
📍 X 1 204 · Y 64 · Z −3 380 · regarde vers le Nord-Est · biome : Forêt de bouleaux
🗺️ Voir sur la carte ↗ (lien squaremap centré sur lui)
❤️ 14/20 · 🍗 9/20 · ✨ niveau 27 · 🛡️ armure 15
🧪 Effets : Vision nocturne (2 min), Rapidité I (40 s)
🎒 Inventaire : bouton « Voir l'inventaire » · 🟪 coffre de l'Ender : bouton
🕒 Activité : a bougé il y a 12 s · dernier message il y a 4 min · radio fréquence 3
⚰️ Dernière mort : il y a 2 jours, chute, X 980 Z −2 900
🎮 Mini-jeux : non · 🐺 Loup-garou : non
🔇 Mute : non · ⚠️ Avertissements : 1 (actif)
```
- Le lien de carte : `<carte.lien>/?world=minecraft_overworld&zoom=4&x=1204&z=-3380` (squaremap accepte ces
  paramètres ; à vérifier sur le banc avec squaremap 1.4.4). Masqué si le joueur est dans un monde que squaremap ne
  rend pas (mini-jeux) ou dans une partie de loup-garou (squaremap y cache déjà les joueurs).
- **v2 « vue du ciel »** (le plus proche d'un écran, sans espionner) : le bot télécharge les tuiles squaremap autour
  du joueur (images que le serveur produit lui-même, pas des textures Mojang) et dessine une petite carte avec un
  point et la direction du regard.
- **En jeu, ça existe déjà** : un admin peut passer en spectateur (`/gamemode spectator`) puis `/spectate <pseudo>`
  pour voir **exactement à travers les yeux** du joueur (sans ses menus). Proposition : une commande LEQG
  `/admin regarder <pseudo>` qui fait ça **et l'annonce** au joueur, comme `/ecoute` (règle de transparence) ; à
  valider (§ 11). Contraintes (contre-examen) : l'admin retrouve exactement sa position et son mode de jeu à la fin
  (même après une déconnexion : même mécanique que le coffre de survie), interdit sur un participant d'une partie de
  loup-garou en cours (ou si l'admin y participe), et aucun objet ne peut être pris en spectateur.
- **Transparence** : à chaque fiche ou inventaire consulté par un admin, le joueur reçoit en jeu (ou à sa prochaine
  connexion) : « 👁 Un admin (Léo) a regardé ta fiche depuis Discord. » ; chaque consultation est écrite dans le
  journal du serveur et dans 🔨・Modération. Réglage `transparence.prevenir-consultation` (vrai par défaut ; le
  désactiver demande de prévenir les joueurs autrement, à dire au propriétaire).

---

## 8. Textes pour les joueurs (transparence)

Message envoyé en jeu après la liaison (et dans `GUIDE-JOUEUR.md`, `REGLEMENT.md`) :
```
🔗 Ton compte est lié à Discord. Ce que ça change :
• Tu peux voir tes stats (/stat) et ton inventaire (/inventaire) sur Discord. Personne d'autre ne voit ton inventaire.
• Tes chiffres (morts, blocs, distance…) peuvent apparaître dans le bilan drôle du dimanche à 20 h.
• Les admins peuvent voir ta fiche (où tu es, ta vie, ton inventaire). Tu es prévenu à chaque fois.
• Le vocal n'est jamais enregistré. Les admins ne voient jamais ton écran.
• /discord delier pour tout arrêter.
```
Les stats vanilla et la fiche existent **même sans liaison** (le serveur les connaît déjà) : le guide joueur le dit
aussi (« les admins peuvent voir l'état de n'importe quel joueur, et tu es prévenu »).

---

## 9. Liste des commandes

### 9.1 Discord — joueurs
| Commande | Effet |
|---|---|
| `/minecraft lier code:` | lie ton compte (code donné en jeu par `/discord lier`) |
| `/minecraft delier` | délie |
| `/minecraft compte` | à quel compte tu es lié, depuis quand |
| `/minecraft serveur` | état du serveur : en ligne ?, joueurs connectés, version, maintenance, adresse du jeu et de la carte |
| `/stat [categorie] [periode] [joueur] [partager]` | tes stats (§ 6.1) |
| `/inventaire [ender]` | ton inventaire de survie, privé |

### 9.2 Discord — admins (permission Administrator, comme `/staff`)
| Commande | Effet |
|---|---|
| `/fiche joueur:` | fiche « état du joueur » (§ 7.3), prévient le joueur |
| `/mc-admin inventaire joueur: [ender]` | inventaire d'un joueur, prévient le joueur |
| `/mc-admin stat joueur:` | toutes les stats d'un joueur (y compris avertissements) |
| `/mc-admin liens` | liste des comptes liés |
| `/mc-admin delier joueur:` | délie quelqu'un |
| `/mc-admin test` | teste la connexion (API, ping, horloge, version, IP vue par le serveur) et dit en français ce qui manque dans `.env` |
| `/mc-admin apercu-recap` | aperçu privé du bilan Minecraft du dimanche |
| (menu « 📋 Dossier » existant) | ajoute une section « Minecraft » au `/dossier` d'un membre lié (temps de jeu, dernière venue, avertissements) — facultatif |

**Il n'y a pas et il n'y aura pas** de commande console, de `/mc-admin commande`, de kick/ban depuis Discord en v1.
(Une sanction depuis Discord pourrait venir plus tard comme **op dédiée** et relue — `expulser`, `avertir` — si le
propriétaire le demande ; jamais une commande libre.)

### 9.3 Permissions côté bot
`setDefaultMemberPermissions(P.Administrator)` + `if (!isAdmin(i.member)) return …` dans `execute` (même modèle que
`/staff`), et `par.admin: true` n'est envoyé au plugin que dans ce cas. Les réponses admin sont toujours privées.
Option : ouvrir `/fiche` à `isTeamStaff` (comme `/dossier`) si le propriétaire le veut.

### 9.4 En jeu
| Commande | Qui | Effet |
|---|---|---|
| `/discord` | tous | lien d'invitation du Discord (`config.yml discord:`), état de ta liaison, aide |
| `/discord lier` | tous | donne un code (§ 4.1) |
| `/discord delier` | tous | délie |
| `/stats` (facultatif) | tous | un petit menu en jeu avec les mêmes stats |
| `leqg discord diag` | admin | module actif ?, port, dernière requête du bot (il y a 4 s), refus (horloge, secret, IP), événements en attente |
| `leqg discord secret` / `secret nouveau` | admin (console ou jeu) | rappelle où est le secret / en crée un nouveau |
| `leqg discord liens` / `delier <pseudo>` | admin | |
| `leqg diag` | admin | une ligne « Discord : relié, le bot est passé il y a 4 s ✔ » |

---

## 10. Livraisons et tests

### 10.1 Découpage
| Livraison | Plugin | Bot | Testable par |
|---|---|---|---|
| **L1 — logs** | **2.5.0** : module `discord` (API chiffrée, `etat`, `evenements`, journal d'événements : démarrage, arrêt, mise à jour, maintenance, sanctions, plantage après coup), `discord.yml`, `leqg discord diag/secret` ; **compteurs LEQG et instantanés dès cette version** (pour avoir de l'historique au moment du récap) ; isolation des stats survie/mini-jeux | `features/minecraft/api.js`, `ping.js`, `surveillance.js` ; salon 📡 créé par le bot + message d’état épinglé ; réglages dans `.env` (`MC_*`) | faux bot Node contre le serveur de test ; faux plugin Node contre le bot |
| **L2 — liaison + /stat** | 2.5.1 : `lier`, `delier`, `liens`, `stats` ; `/discord` | `/minecraft …`, `/stat` (texte + carte HUD) | idem + vrai client pour le message en jeu |
| **L3 — récap du dimanche** | (rien, ou 2.5.3 si des compteurs manquent) | `recap.js`, trophées Minecraft, 2 lignes dans `weeklyStats.js` | `/mc-admin apercu-recap` + test hors ligne sur des instantanés figés |
| **L4 — /inventaire + fiche admin** | 2.5.3 (la 2.5.2 a servi au champ `skin`, § 14.10) : `inventaire`, `fiche`, notifications de transparence | `/inventaire` (texte), `/fiche`, `/mc-admin …` | banc + vrai client (message « 👁 ») |
| **L5 — images (facultatif)** | — | inventaire en image (textures téléchargées sur le VPS), « vue du ciel » squaremap | à la main sur un serveur Discord de test |

**Numéros de version (contre-examen)** : le journal du 30/11 réservait **2.5.0** au « Loup-garou tranquille aux
mini-jeux ». Les numéros ci-dessus sont donc indicatifs : à fixer avec le propriétaire selon l'ordre qu'il choisit
(§ 11).

Chaque livraison du plugin suit la règle du projet (bancs, contre-vérification, mise à jour rejouée, pack publié).
**Les livraisons du bot ne sont poussées sur `base-bot-roles-perso` qu'avec l'accord du propriétaire** (mise en
production automatique en 5 minutes) ; on travaille sur une branche à part (`minecraft`) et on fusionne d'un coup.

### 10.2 Plan de test
- **Unitaires plugin (JUnit)** : `Enveloppe` (chiffrer/déchiffrer, tag modifié, horloge, rejeu, vecteurs communs),
  `CodesLiaison` (expiration, usage unique, 5 essais), `Liens` (unicité, fichier illisible mis de côté),
  `JournalEvenements` (numérotation après redémarrage, purge), calcul « survie = vanilla − hors-survie », lecture du
  JSON de stats (fichiers d'exemple), liste des 86 `Statistic` figée, `discord.yml` dans `ConfigUpdatesTest`.
- **Unitaires bot** (`node --test`, sans Discord) : même vecteurs de chiffrement ; `ping.js` contre un faux
  serveur ; `computeMinecraftTrophies(fixtures)` (seuils, rotation, joueurs non liés) ; machine à états de
  surveillance (EN_LIGNE → FIGE → INJOIGNABLE → retour, pas d'alerte avant 3 échecs, arrêt prévu silencieux).
- **Banc serveur** (`tools/dev/start-test-server.sh` avec `discord.actif: true`, port 25881) +
  **faux bot** `tools/dev/discord/faux-bot.js` (Node, le vrai `api.js` copié) qui joue des scénarios **D1-D10** :
  D1 état et événements au démarrage ; D2 `leqg redemarrer 1m` → `arret-prevu`, `arret`, `demarrage` ;
  D3 `kill -9` du serveur → injoignable puis `demarrage-apres-plantage` ; D4 thread principal bloqué (plugin de
  test qui dort 40 s) → `FIGE` ; D5 maintenance (2.4.1) ; D6 sanctions ; D7 liaison avec un bot mineflayer qui tape
  `/discord lier` ; D8 Spleef/BedWars avec morts → stats survie inchangées, mini-jeux comptées ; D9 inventaire en
  ligne, en mini-jeu (coffre de survie), hors ligne ; D10 sécurité (mauvais secret, rejeu, horloge +2 min, IP non
  autorisée, op inconnue, corps géant) → aucun effet, compteurs de refus. Plus les bancs existants (B1-B12, LG,
  BedWars) avec le module actif, pour prouver qu'il **n'interfère pas**.
- **Faux plugin** `bot-leqg/scripts/faux-serveur-minecraft.js` : sert les mêmes réponses que le plugin à partir de
  fichiers, pour développer le bot sans serveur.
- **Bot de test** : idéalement une **2e application Discord** (« le QG — test ») et un petit serveur Discord de test,
  avec un 2e token dans un `.env` à part sur la machine de dev (jamais celui de production). À demander au
  propriétaire (§ 11) ; sinon, tests hors Discord seulement + essai final avec lui.
- **Vrai client 26.3** : message de code cliquable, notification « 👁 », menu `/stats` éventuel.
- **Répétition à la lettre** du nouveau paragraphe du guide Minestrator (port dédié, `discord.yml`, secret) et
  d'INSTALLATION.md du bot (`MC_SECRET`, `/qg` → Minecraft).

---

## 11. À demander au propriétaire (avant de coder) — liste finale après contre-examen

1. **Feu vert sur l'architecture** : le bot interroge le serveur sur un **3e port dédié** Minestrator (il en reste 3
   sur 5). Rien à ouvrir sur le VPS.
2. **Ordre et numéros de version** : le lien Discord passe-t-il avant ou après la 2.4.1 en cours et le « Loup-garou
   tranquille » (prévu en 2.5.0) ? Commencer par les logs (L1) ?
3. **Le salon des logs** : 📡・serveur-minecraft **visible par tous** (lecture seule) ou équipe seulement ? Sanctions
   et liaisons dans 🔨・Modération (équipe) : d'accord ?
4. **Les admins** : « admin Discord » = permission Administrateur (comme `/staff`) ? Ou aussi l'équipe (comme
   `/dossier`) pour `/fiche` ?
5. **Le `.env` du bot** : il ajoutera 4 lignes (`MC_SECRET` copié depuis `plugins/LEQG/discord/secret.txt`,
   `MC_HOST`, `MC_GAME_PORT`, `MC_API_PORT`) puis `pm2 restart bot-leqg --update-env`. Pas à pas fourni. D'accord ?
6. **Confidentialité** :
   a. `/stat joueur:@Ami` (stats générales) visible par tous, ou admins seulement ?
   b. Les joueurs **non liés** apparaissent-ils dans le bilan du dimanche (par leur pseudo Minecraft) ?
   c. Compter les **mots censurés** (trophée « Le Charretier ») ?
   d. Compter le **temps de parole en vocal** (jamais le contenu, mais c'est une mesure nouvelle sur le vocal, à
      annoncer aux joueurs) ? Par défaut : non.
   e. Prévenir le joueur à chaque consultation de sa fiche ou de son inventaire par un admin (conseillé : oui) ?
7. **`/screen`** : confirmer qu'on ne fait **pas** de mod de capture d'écran ; à la place la fiche, le partage d'écran
   volontaire dans un vocal Discord, et peut-être `/admin regarder` en jeu (spectateur, annoncé au joueur) : la
   veut-il ?
8. **`/inventaire` hors ligne** : d'accord pour « seulement quand tu es connecté » en v1 ? **Inventaire en image**
   plus tard (textures téléchargées depuis Mojang sur le VPS, jamais publiées) ou texte seulement ?
9. **Coordination avec l'autre discussion qui travaille sur le bot** : on ne touche qu'à `weeklyStats.js` (2 lignes),
   `index.js` (une route `mc`, un `register…`), `config.js` (un défaut), `hud.js` (`trophiesCard` paramétrable),
   `.env.example` ; tout le reste dans des fichiers neufs. Qui fusionne, quand ? Rien n'est poussé sur
   `base-bot-roles-perso` sans son accord (mise en production automatique en 5 min).
10. **Bot de test** : peut-il créer une 2e application Discord et un petit serveur Discord de test (on le guide, 5 min) ?
    Sinon : tests hors Discord, puis un essai final avec lui.

---

### 11 bis. Réponses du propriétaire (01/12/2026) — font foi

1. Logs du serveur : un salon **dans la catégorie 📼 Journal** du QG, **visible par tous** (lecture seule).
   **Aucune commande n'est journalisée** (ni commandes des joueurs, ni des admins) : seulement les événements du serveur.
2. Fiche, inventaire des autres, outils admin : **Administrateurs seulement**.
3. `/stat @quelqu'un` (stats générales) : visible par tous.
4. Récap du dimanche : les joueurs non liés y figurent sous leur pseudo Minecraft.
5. Temps de parole au vocal : pas compris → **non** par défaut (re-expliqué au propriétaire).
6. Personne d'autre ne travaille sur le bot en ce moment.
7. **Pas de bot ni de serveur Discord de test** : tests hors Discord (faux bot, faux plugin, vecteurs communs), puis
   essai final avec le propriétaire sur le vrai Discord.
8. **Les admins (Administrateurs Discord) peuvent eux-mêmes lier un compte Discord à un compte Minecraft et les délier**,
   sans code (ex. `/minecraft admin lier membre:@Ami pseudo:Adou`, `/minecraft admin delier membre:@Ami`), aussi
   pour un joueur hors ligne ; le joueur est prévenu (MP du bot et message en jeu à sa prochaine connexion), et
   l'action est notée dans 🔨・Modération (équipe), jamais dans le salon public des logs.

**Décision du 03/12/2026 (fait foi, remplace le § 6.3 et le § 8 sur ce point)** : `/inventaire` et `/fiche` sont
réservés aux **Administrateurs Discord** (vraie permission Administrateur) ; **le joueur n'est pas prévenu** quand
un admin regarde (ni message en jeu, ni MP) ; réponses **éphémères** (visibles par l'admin seul), rien de posté dans
un salon ; aucune commande n'est journalisée (ni dans le journal du serveur, ni dans le salon des logs, ni dans
🔨・Modération) ; toujours pas de console depuis Discord. Documenté pour l'admin dans `docs/ADMIN.md` § 11.
Même jour : la **radio de la meute est rouge** (talkie rouge du pack de ressources, colorant rouge sans le pack), celle
du village ne change pas (2.5.3).

---

## 12. Risques et pièges notés

- Les stats vanilla incluent les mini-jeux : **corrigé par les photos au passage** (§ 5.1) ; à tester avec un
  plantage pendant une partie.
- Emplacement du fichier de stats dans le monde de Paper 26.3 : à vérifier sur le banc avant de coder la lecture
  hors ligne.
- Thread principal : toute lecture Bukkit passe par `callSyncMethod` avec délai 2 s ; si le serveur est figé, l'API
  répond `{"erreur":"occupe"}` sans bloquer ses threads (et `etat` répond toujours, depuis le `volatile`).
- Le port de l'API doit être libéré à l'arrêt (`HttpServer.stop(0)`), sinon le redémarrage relancé par Minestrator
  échouerait à l'ouvrir (« Address already in use ») → message clair dans `leqg diag`, le reste du plugin démarre.
- Fuseau : le bot compte la semaine en `Europe/Zurich` ; le plugin date ses instantanés en `Europe/Paris` (même
  heure). Écrit noir sur blanc dans le code.
- Accents dans la console Minestrator (« ? ») : les messages du module en console restent lisibles sans accents
  importants ; `latest.log` est correct.
- Ne jamais mettre le secret, l'IP du VPS ni l'adresse du serveur dans le dépôt public (ils vivent dans
  `discord.yml`/`secret.txt` sur Minestrator et dans `.env`/`settings` du bot).
- `JarEnMemoire` (2.4.1) : la nouvelle classe `HttpServer` du JDK n'est pas dans le jar, rien à faire ; les classes
  du module sont chargées au démarrage comme les autres.
- Textes libres venus du jeu (noms d'objets, raisons) vers Discord, et noms Discord vers le jeu : injection de
  Markdown, de liens masqués ou de balises MiniMessage → échappement systématique des deux côtés (§ 2.6, § 4, § 6.2),
  avec des tests (`@everyone`, `[clic](http://…)`, `<click:run_command:/op x>`, `__souligné__`).
- Sauvegarde Minestrator restaurée : numéros d'événements et liens qui reculent (§ 2.4).
- Dépôt du bot : présenté comme privé ; à reconfirmer avant d'y écrire quoi que ce soit qui touche au serveur (aucune
  IP, aucun secret n'y va de toute façon : tout est dans `.env`).

---

## 13. Contre-examen (01/12/2026)

Chaque affirmation technique a été revérifiée contre le code (plugin `claude/peaceful-wright-kgx9pd` + chantiers
`wt-maj`, `wt-mod`, `wt-bw` ; bot `base-bot-roles-perso` `bd7ce9c`, discord.js `^14.28.1`, `@napi-rs/canvas` présent)
et contre `paper-api-26.3.build.263` (`javap`). Ce qui a été **confirmé** : toutes les classes citées existent
(`SurvivalWorlds`, `Sidebars`, `ChatListener`, `InsultFilter`, `SpeakerTracker`, `TransmissionTracker`, `Vies`,
`Votes`, `Manches`, `JeuLG`, `Morts.tuer`, `Scrutin`, `CoffreSurvie`, `Passage`, `EspaceChangeEvent`,
`GameState.isLoadFailed`, `RestartCountdown`, `Maintenance`, `Journal.noter`…) ; `weeklyStats.tick()` a bien un
`ch` utilisable juste après les trophées ; `isAdmin` = Administrator ; `ROUTES` n'a pas de préfixe `mc` ;
`trophiesCard(guild, trophies)` a un titre codé en dur (à paramétrer) ; `.env` et `data/*.db*` ignorés par git ;
`ufw` n'autorise que SSH ; Minestrator : 5 ports dédiés, 2 utilisés.

Ce qui a été **changé**, et pourquoi :

| # | Où | Changement | Pourquoi |
|---|---|---|---|
| 1 | § 0, § 5.1 | **86** statistiques (78 + 8), pas 81 (73 + 8) | recompté avec `javap` ; tous les noms listés existent |
| 2 | § 5.1 | Fichier de stats = `world/players/stats/<uuid>.json` (confirmé) | vu sur les mondes des bancs 2.4.0 ; question retirée |
| 3 | § 5.1 | Isolation survie/mini-jeux : différence négative ramenée à 0 après plantage ; segment clos à la déconnexion ; photo écrite avant le départ | Minecraft relit des stats plus anciennes après un plantage ; un joueur parti en plein mini-jeu faussait la semaine |
| 4 | § 6.2 | `/inventaire` hors ligne retiré de la v1 | Paper n'a aucune API pour l'inventaire d'un joueur déconnecté (NBT à décoder à la main) |
| 5 | § 1.2, § 5.2 | Points d'accroche des mini-jeux corrigés : `mortelle`, `abandon` (privée), `terminer` (privée), `gagnants()` = pseudos | `Partie#eliminer` et `Partie#quitter` n'existent pas |
| 6 | § 1.2, § 2.6 | `jar-en-attente` : vérification toutes les 5 min **à créer** | rien ne vérifie le jar périodiquement en 2.4.1 |
| 7 | § 5.2 | `Compteurs` dans le noyau (`fr.leqg.core.stats`), sûr entre threads | la doc disait « dans `fr.leqg.discord` mais actif module coupé » (contradictoire) ; le vocal compte depuis le thread réseau |
| 8 | § 2.3 | Secret jamais affiché en console/log ; `leqg discord secret` montre où il est et ses 4 premiers caractères | la console du panneau et `latest.log` sont partagés pour demander de l'aide |
| 9 | § 2.3 | Requêtes datées d'avant le démarrage du module refusées | les nonces vus sont perdus au redémarrage (rejeu possible sinon) |
| 10 | § 2.3 | Filtre IP **facultatif**, vide par défaut, IP vue affichée par `leqg discord diag` | on ne sait pas si Minestrator conserve l'IP d'origine ; un filtre faux couperait tout |
| 11 | § 2.3 | Threads virtuels + sémaphore + délai de lecture | 2 threads fixes : deux connexions lentes d'un scanner bloquaient le bot |
| 12 | § 2.3 | `par.nom` = `user.username` (unique), pas `user.tag` | `tag` n'a plus de discriminant ; un pseudo d'affichage peut imiter quelqu'un |
| 13 | § 2.3 | Tout le réglage du bot dans `.env` (4 lignes), salon créé par le bot ; plus de réglages « dans `/qg` » | `/qg` n'a pas d'éditeur générique de réglages ; un seul endroit pour un non-développeur ; le secret hors de `settings` (recopié dans les sauvegardes) ; `carte.lien` à un seul endroit |
| 14 | § 2.4, § 2.5 | Arrêt depuis le panneau : message « injoignable » **neutre**, corrigé au retour (arrêt normal / plantage) | l'événement `arret` ne peut pas être lu à temps : sinon fausse alerte de plantage à chaque arrêt manuel |
| 15 | § 2.4 | Journal d'événements avec identifiant ; bot qui repart si les numéros reculent | une sauvegarde SmartBackup restaurée bloquait les logs pour toujours |
| 16 | § 2.5 | Marqueur `arret-propre` effacé au démarrage ; ping « étranger » = éteint | sinon un 2e plantage passait pour un arrêt propre |
| 17 | § 2.6, § 6.2, § 4, § 12 | Échappement : `escapeMarkdown`, liens masqués retirés, longueur bornée, `allowedMentions: { parse: [] }` partout ; `Placeholder.unparsed` en jeu | injection Markdown/`@everyone`/liens via noms d'objets, raisons, pseudos (`_`) ; injection MiniMessage via les noms Discord |
| 18 | § 4 | Parades à l'usurpation de liaison : « ne donne ton code à personne », nom Discord unique montré en jeu + « ce n'est pas moi → délier », 30 codes faux/h au total, pas en MP | le risque réel est l'ingénierie sociale (code donné), pas la force brute |
| 19 | § 6.3, § 6.1, § 7.3 | Loup-garou : fiche, position, inventaire et `/stat` d'un participant refusés à **tous** pendant la partie ; `/admin regarder` interdit en partie LG | l'ancienne règle (« admin lié à un autre participant ») se contournait ; la fiche montrait la fréquence radio (meute) et les objets de rôle |
| 20 | § 6.1 | `deferReply` éphémère d'abord, partage par `channel.send` à part, boutons d'une carte partagée réservés à l'auteur | `guard.js` rend privée toute réponse de plus de 2 s ; n'importe qui pouvait cliquer les boutons d'une carte partagée |
| 21 | § 5.4, § 5.6 | Instantané quotidien à **20 h** (Paris) au lieu de 4 h ; plus de pré-chargement à 19 h 55 | la semaine durait 7 j 16 h ; le `tick` toutes les 10 min n'est pas aligné sur l'heure |
| 22 | § 5.2, § 0, § 11 | Temps de parole en vocal : **désactivé par défaut**, question au propriétaire | mesure nouvelle sur le vocal : règle de transparence du projet |
| 23 | § 7 | Ajout du partage d'écran **volontaire** dans un vocal Discord comme vrai « /screen » ; contraintes de `/admin regarder` (retour exact, pas d'objets, pas en LG) | seule façon honnête de voir un écran ; ne jamais interférer avec la survie |
| 24 | § 2.3 | `leqg reload`, port occupé, présence de `jdk.httpserver`, HKDF du JDK 25 précisés | robustesse au démarrage sur Minestrator |
| 25 | § 10.1, § 11 | Numéros de version marqués « indicatifs » ; questions réordonnées (10) | 2.5.0 était réservé au « Loup-garou tranquille » dans le journal |

Points **non vérifiables** ici (à tester sur le banc ou chez Minestrator avant de coder) : l'IP d'origine vue derrière
un port dédié Minestrator ; la présence de `jdk.httpserver` dans leur Java ; les paramètres d'URL de squaremap 1.4.4
(`?world=minecraft_overworld&zoom=&x=&z=`) ; la réponse du port du jeu quand le serveur est éteint (connexion refusée
ou page d'attente).


---

## 14. Ce qui est codé : L1 côté plugin (2.5.0) — le contrat pour le bot

Module `fr.leqg.discord` (branche locale `leqg31/discord`). Ce paragraphe fait foi là où il précise ou change la
conception ci-dessus ; changements notés « ≠ conception ».

### 14.1 Transport
- `POST /leqg/v1` sur `0.0.0.0:<api.port>`. **≠ conception** : pas `com.sun.net.httpserver`, mais un petit serveur
  HTTP/1.1 écrit sur `ServerSocket` (`ServeurHttp`) : délai de lecture **total** de 5 s par connexion (un
  `HttpServer` du JDK n'en a pas sans propriété système globale à la JVM), 16 connexions traitées à la fois (la 17e
  est fermée tout de suite, sans file d'attente), **4 connexions à la fois au plus par adresse IP** (la suivante est
  fermée tout de suite : une seule adresse qui envoie lentement ne prend pas toutes les places), en-têtes ≤ 8 Kio, corps ≤ 64 Kio avec `Content-Length` (pas de
  `chunked`), une requête par connexion (`Connection: close`). Plus besoin du module `jdk.httpserver`.
- Le bot doit donc ouvrir **une connexion par requête** (pas de keep-alive ; `agent: false` en Node).
- Adresse non autorisée ou bloquée : `404` écrit tout de suite, sans lire la requête. Méthode, chemin, forme,
  taille : `404` sans corps (aucun en-tête `Server`). Délai dépassé : connexion fermée sans réponse.

### 14.2 Contrôles et réponses
| Cas | Réponse | Compte pour l'anti-force brute |
|---|---|---|
| Enveloppe illisible, mauvais secret, message modifié | `404` vide | oui |
| `t` à plus de 60 s, ou `t` antérieur au démarrage du module (ou à la réouverture de l'API par `leqg reload`) | `200` chiffré `{"erreur":"horloge","maintenant":…}` | oui |
| Nonce déjà vu (rejeu) | `404` vide | non |
| Plus de 10 000 nonces en 120 s | `200` chiffré `{"erreur":"occupe"}` | non |
| Texte clair sans `op` texte | `200` chiffré `{"erreur":"forme"}` | oui |
| `op` de la liste à venir (`liens`, `lier`, `delier`, `stats`, `stats-tous`, `inventaire`, `fiche`) | `200` chiffré `{"erreur":"inconnue"}` | **non** (un bot plus récent ne se fait pas bloquer) |
| Toute autre `op` | `200` chiffré `{"erreur":"inconnue"}` | oui |

| Connexion qui n'a pas fini d'envoyer sa requête en 5 s | fermée sans réponse | **oui** (le bot n'envoie jamais lentement) |

Anti-force brute : 20 échecs en une minute par IP → IP ignorée 10 min (une ligne dans la console, une fois ; au plus
5 lignes par 10 minutes, puis une seule ligne de résumé : `leqg discord diag` liste les 10 premières adresses) ;
`leqg discord debloquer` lève les blocages. Le corps de la réponse est l'enveloppe (§ 2.3), `Content-Type:
application/json`.

### 14.3 `etat`
```json
{ "version": "2.5.0", "minecraft": "26.3", "demarreA": 1796202383322, "dernierTick": 1796202434827, "tps": 19.9,
  "maxJoueurs": 20, "joueurs": [ { "pseudo": "Adou", "uuid": "…", "espace": "survie|minijeux|loupgarou" } ],
  "maintenance": { "active": true, "fin": 1796206000000, "raison": "…", "par": "Léo" },
  "compteARebours": { "reste": 840, "fin": …, "action": "redemarrage|arret|maintenance", "raison": "…", "par": "…" },
  "jarEnAttente": { "version": "2.5.1", "ou": "plugins|update" },
  "carte": "", "modeSecurite": false, "journal": "ee_wlGUFOGog", "dernierEvenement": 12, "maintenant": 1796202435393 }
```
`compteARebours` et `jarEnAttente` sont absents quand il n'y en a pas ; `maintenance.fin` = 0 : durée indéterminée.
Tout est publié chaque seconde par une tâche du thread principal (`dernierTick` = heure de cette publication) ; le
fil de l'API ne fait que copier. Figé = `maintenant − dernierTick > 30 000` (l'API répond toujours, vérifié D4).

### 14.4 `evenements {depuis}`
Réponse : `{ "journal": "<id>", "dernier": 412, "plusAncien": 213, "suite": false, "evenements": [ {n, t, type,
donnees}, … ] }` (au plus 200 ; `suite: true` = redemander avec le dernier `n` reçu). Le journal garde 14 jours et
2 000 événements, **et toujours le dernier** (la numérotation ne repart jamais à 1 tant que le fichier existe). Si
`journal` change ou si `dernier < mc_last_seq` : repartir de `depuis: 0`.

| type | donnees | Salon (bot) |
|---|---|---|
| `demarrage` | `version`, `minecraft`, `serveur` (Paper …), `duree` (ms depuis le lancement de Java), `apresPlantage` (true si arrêt brutal), `maintenance` (true si le serveur démarre en maintenance) | 📡 |
| `demarrage-apres-plantage` | `derniereActivite` (ms, dernier battement ; absent si illisible) — toujours **juste avant** le `demarrage` correspondant : le bot peut n'afficher qu'un message | 📡 |
| `mise-a-jour` | `de`, `vers` (juste après `demarrage`) | 📡 |
| `mode-securite` | `detail` | 📡 + 🤖 |
| `arret` | `prevu` (true si fin d'un compte à rebours), `action` (`redemarrage`/`arret`, si prévu), `maintenance` (true si le serveur repart en maintenance), `serveur` (true : le serveur s'arrête ; false : seul le plugin, `/reload`) | 📡 |
| `arret-prevu` | `secondes`, `fin` (ms), `action` (`redemarrage`/`arret`/`maintenance`), `maintenance` (durée en s si une maintenance suit ; 0 = indéterminée), `raison`, `par`, `remplace` (true si un compte à rebours en cours est remplacé) | 📡 |
| `arret-annule` | `action`, `par`, `remplacePar` (quand une maintenance immédiate le remplace : pas d'annonce « annulé » en jeu) | 📡 |
| `maintenance` | `fin` (ms, 0 = indéterminée), `raison`, `par`, `miseAJour` (true si une maintenance active est prolongée/modifiée) | 📡 |
| `maintenance-fin` | `par` (levée à la main) ou `prevue: true` (heure de fin atteinte) | 📡 |
| `jar-en-attente` | `version`, `actuelle`, `ou` (`plugins`/`update`), `plusAncienne` (true : mauvais fichier posé) ; vérifié toutes les 5 min, annoncé une fois par version | 📡 |
| `sanction` | `sanction` (`avertissement`, `expulsion`, `ban`, `deban`, `mute`, `demute`), `joueur`, `uuid`, `par`, `raison`, `fin` (ms, ban/mute temporaire) | 🔨 Modération (équipe) **seulement**, jamais 📡 |

Mise à jour automatique (2.13.2) : **le contrat ne change pas**. La version téléchargée toute seule est posée dans
`plugins/update/` : le bot reçoit donc `jar-en-attente` (`ou: update`) puis, après le redémarrage automatique,
`arret-prevu` (`par: « LEQG (mise à jour automatique) »`, `action: redemarrage`), `arret` et `mise-a-jour`, comme pour
une mise à jour faite à la main. Un retour en arrière automatique donne `mise-a-jour` avec `vers` plus ancien que `de`.

Non faits en L1 : `diag` (avertissements au démarrage), `lien`/`delien` (L2). **Aucune commande n'est journalisée**
(vérifié D5-6 : `leqg info`, `list`, `say`, `time set`… n'ajoutent rien). Les textes (`raison`, `par`) sont
transmis **tels quels** (y compris `@everyone`, `[texte](url)`, `_`) : l'échappement est le travail du bot (§ 2.6).

### 14.5 Plantage après coup, version
- `discord/battement` réécrit toutes les 30 s (et au démarrage du module), `discord/arret-propre` écrit à l'arrêt du
  module et **effacé au démarrage** (vérifié D3-6 : deux plantages de suite sont vus).
- `discord/etat.yml` : `derniere-version` (pour `mise-a-jour`).
- Module allumé ou éteint par `leqg reload` : ni `demarrage` ni `arret` (vérifié D1-20) ; le marqueur d'arrêt propre
  est écrit quand il s'éteint.

### 14.6 Pas fait en L1 (fait en L2, § 14.8 à 14.11)
- Compteurs LEQG, instantanés, isolation survie/mini-jeux : faits en 2.5.1 (L2).
- Événement `diag` au démarrage : facultatif, toujours pas fait.

### 14.7 Client de référence et vecteurs
`tools/dev/discord/client.js` (Node, sans dépendance) est l'implémentation de référence du client, à reprendre dans
le bot (`src/features/minecraft/api.js`). `tools/dev/discord/vecteurs-discord-v1.json` (secret de TEST) est la copie
pour le bot ; elle est identique à `plugin/src/test/resources/vecteurs-discord-v1.json` (JUnit `EnveloppeTest`,
`node --test tools/dev/discord/client.test.js`, test Python `test_discord_vecteurs`). `node tools/dev/discord/vecteurs.js`
les refabrique (identiques octet pour octet).

---

### 14.8 L2 (2.5.1) : les nouvelles ops

Toutes compatibles avec la L1 (même enveloppe, mêmes vecteurs communs, mêmes refus) : un bot L1 continue de marcher.
`etat` a un champ de plus, **`ops`** : la liste des ops que ce plugin sert (`["etat", "evenements", "liens", "lier",
"delier", "admin-lier", "admin-delier", "stats", "stats-tous"]`, plus `"inventaire"` et `"fiche"` depuis la 2.5.3) ;
un bot plus récent s'en sert pour savoir ce qu'il peut demander. Avant la 2.5.3, `inventaire` et `fiche` (L4)
répondent `{"erreur":"inconnue"}` sans compter comme un échec (§ 14.12).

Le champ `par` de la requête (`{discord, nom, admin}`) est lu par les ops de liaison : il n'accorde aucun droit en
soi (le plugin ne voit pas les rôles Discord) ; c'est au bot de n'envoyer `admin: true` que pour un administrateur
Discord. Les ops qui touchent Bukkit passent par le thread principal avec **2 s au plus** (sinon
`{"erreur":"occupe"}`, serveur figé) ; les fichiers sont lus hors du thread principal.

Erreurs communes : `forme` (argument manquant ou mal formé), `occupe`, `securite` (mode sécurité : `lier`, `delier`,
`admin-*` refusés), `interne`. Les identifiants Discord sont des nombres de 15 à 22 chiffres en **texte**.

| op | args | Réponse (succès) | Erreurs |
|---|---|---|---|
| `liens` | — | `{"liens": [{uuid, pseudo, discord, nomDiscord, depuis, par?}], "maj": ms}` (le plugin fait foi : le bot remplace sa copie) | — |
| `lier` | `{code, discord, nom}` (`nom` = `user.username`) | `{"ok": true, uuid, pseudo, discord, nomDiscord, depuis}` | `code` (inconnu, expiré, déjà utilisé, mal écrit : une seule réponse), `trop-d-essais` (+`reessayerA` ms : 5 codes faux pour ce compte Discord dans l'heure), `bloque` (+`reessayerA` : 30 codes faux en tout dans l'heure, liaisons fermées 1 h), `deja-lie` (+`pseudo` : ce compte Discord est déjà lié à un autre compte Minecraft), `deja-lie-a-ce-compte` (+`pseudo`), `compte-deja-lie` (le compte Minecraft est lié à un autre compte Discord) |
| `delier` | `{discord}` (le joueur lui-même, depuis Discord) | `{"ok": true, …le lien retiré}` | `pas-lie` |
| `admin-lier` | `{discord, nom, joueur}` (`joueur` = pseudo ou uuid d'un joueur **déjà venu**, en ligne ou non) + `par.admin: true` | `{"ok": true, …, "par": "<par.nom> (Discord)"}` | `admin` (sans `par.admin`), `joueur-inconnu`, `deja-lie` (+`pseudo`), `deja-lie-a-ce-compte`, `compte-deja-lie` (+`discord`, `nomDiscord` : à délier d'abord) |
| `admin-delier` | `{discord}` ou `{joueur}` (uuid, ou pseudo : le pseudo **actuel** connu du serveur passe avant celui gardé dans le lien, mis à jour seulement à la connexion) + `par.admin: true` | `{"ok": true, …le lien retiré}` | `admin`, `pas-lie` |
| `stats` | `{uuid}` ou `{pseudo}` ou `{discord}` (lié), `periode?`: `"toujours"` (défaut) ou `"semaine"` | § 14.10 | `inconnu` (jamais venu), `pas-lie` (`discord` non lié), `loupgarou` (participant d'une partie en cours : refusé à tous sauf à lui-même, d'après `par.discord`), `stats-indisponibles` (mode sécurité) |
| `stats-tous` | `{depuis?: "AAAA-MM-JJ"}` | § 14.10 | `forme` (date), `occupe` (plus de 6 s), `stats-indisponibles` |

**Ce que voit le joueur en jeu** (tout de suite s'il est connecté, sinon à sa prochaine connexion, 10 s après les
messages d'accueil, précédé de « Pendant ton absence (JJ/MM/AAAA) : ») :
- `lier` : « ✔ Ton compte est lié à Discord : @nom (nom d'utilisateur Discord). » + « Ce n'est pas toi ?
  [Ce n'est pas moi → délier] » (clic = `/discord delier`) + « Ce que ça change » (§ 8, adapté à ce qui existe) ;
- `admin-lier` : « 🔗 Un admin (nom (Discord)) a lié ton compte au compte Discord @nom. » + les mêmes lignes ;
- `delier` : « 🔗 Ton compte n'est plus lié à Discord (@nom) : tu l'as délié depuis Discord. » ;
- `admin-delier` et `leqg discord delier` : « 🔗 Un admin (nom) a délié ton compte de Discord (@nom). ».
Les noms venus de Discord sont insérés sans interprétation (`Placeholder.unparsed`) ; à l'enregistrement, les
caractères de contrôle et d'orientation sont retirés et le nom coupé à 40 caractères.

**Le MP du bot** (§ 11 bis, point 8) au joueur lié ou délié par un admin est le travail du bot.

### 14.9 L2 : événements `lien` et `delien` (salon de l'équipe SEULEMENT)

| type | donnees |
|---|---|
| `lien` | `uuid`, `joueur` (pseudo), `discord`, `nomDiscord`, `admin` (true si fait par un admin), `par` (si admin : « nom (Discord) »), **`equipe: true`** |
| `delien` | `uuid`, `joueur`, `discord`, `nomDiscord`, `origine` (`jeu` : `/discord delier` ; `discord` : op `delier` ; `admin` : op `admin-delier` ou `leqg discord delier`), `par` (si admin : « nom (Discord) », « Pseudo (jeu) » ou « console »), **`equipe: true`** |

**Règle pour le bot : tout événement qui porte `equipe: true` va dans 🔨・Modération, jamais dans 📡 (salon public).**
Le bot L1 ignore déjà les types inconnus sans bruit (`textes.js`, `envoisPourEvenement` : `default`) : la 2.5.1 ne
fait donc rien fuiter dans le salon public avec un bot pas encore à jour. **Aucune commande n'est journalisée** :
ni `/discord …`, ni `leqg discord …` ; seuls le geste et son auteur (pour une action d'admin) sont notés.

### 14.10 L2 : `stats` et `stats-tous`

Clés des stats de Minecraft : celles du fichier du jeu, mises à plat **`catégorie/clé`** sans `minecraft:` :
`custom/deaths`, `custom/play_time` (en ticks), `custom/walk_one_cm`, `mined/diamond_ore`, `used/cobblestone`,
`broken/…`, `crafted/…`, `picked_up/…`, `dropped/…`, `killed/zombie`, `killed_by/creeper`. Valeurs non nulles
seulement. Les 78 stats sans sous-type ont leur identifiant de Minecraft (`custom/open_chest` = `CHEST_OPENED`,
`custom/drop` = `DROP_COUNT`, `custom/play_time` = `PLAY_ONE_MINUTE`… : la table est figée par un test JUnit,
`cles-vanilla-26.3.txt`).

Compteurs du QG (`leqg`), en nombres (secondes pour les durées) :
`sessions`, `plus-longue-session` (s, plus grande), `chat.messages` (proximité), `chat.global`, `chat.prives`,
`chat.censures` (seulement si `stats.compter-insultes: true`), `radio.transmissions`, `radio.secondes`,
`radio.frequence.<n>` (hors loup-garou), `survie.morts.<cause>` (`chute`, `lave`, `feu`, `noyade`, `vide`, `faim`,
`explosion`, `joueur`, ou la créature : `creeper`, `zombie`…), `survie.temps-nether`, `survie.temps-end`,
`survie.temps-nuit-reelle` (entre 0 h et 6 h à Paris), `survie.immobile`, `survie.biomes` (nombre de biomes
différents), `survie.distance-max-spawn`, `survie.y-max` (plus grandes), `survie.y-min` (plus petite),
`mj.<jeu>.parties|victoires|eliminations|elimine|abandons` (`spleef`, `bedwars`, `buildbattle`, et depuis la 2.6.0
`loupgarou`, le Loup-Garou en rond des mini-jeux ; jamais `essai`), `mj.loupgarou.role.<role>` (2.6.0 : le rôle reçu à
chaque partie en rond, compté **à la fin** de la partie seulement ; à part des `lg.*` du Loup-Garou de survie),
depuis la 2.7.0 `tntrun` aussi, avec `mj.tntrun.manches` (manches gagnées), `mj.tntrun.blocs` (blocs que le joueur a
fait tomber), `mj.tntrun.doubles-sauts` et `mj.tntrun.plus-longue-manche` (s, plus grande) : comptés **à la fin** d'une
partie jouée jusqu'au bout (pas pour un entraînement seul ni une partie arrêtée), depuis la 2.8.0 `meurtre` (le Meurtre
au QG) aussi, avec `mj.meurtre.role.<meurtrier|detective|innocent>`, `mj.meurtre.victoires.<rôle>`,
`mj.meurtre.meurtres` (victimes du meurtrier), `mj.meurtre.heros` (a abattu le meurtrier) et `mj.meurtre.or` (lingots
ramassés), comptés eux aussi **à la fin** seulement, depuis la 2.9.0 `blockparty` (le Block Party) aussi, avec
`mj.blockparty.manches` (manches tenues), `mj.blockparty.meilleure-manche` (plus grande) et `mj.blockparty.bonus`
(bonus ramassés), comptés **à la fin** d'une vraie partie (jamais pour un entraînement), depuis la 2.10.0 `cachecache`
(le Cache-cache déguisé) avec `mj.cachecache.role.<cacheur|chercheur>` (rôle du début), `mj.cachecache.victoires.<rôle>`,
`mj.cachecache.trouves` (cacheurs trouvés), `mj.cachecache.survecu` (jamais trouvé) et `mj.cachecache.provocations`,
comptés **à la fin** d'une vraie partie (jamais pour une visite seul), depuis la 2.11.0 `skywars` (le Sky Wars) avec
`mj.skywars.morts` (tombé ou mort, éliminé) et `mj.skywars.coffres` (coffres ouverts), depuis la 2.12.0 `dessine`
(le Dessine et devine) avec `mj.dessine.mots-trouves`, `mj.dessine.premiers` (premier à trouver un mot),
`mj.dessine.dessins-devines` (ses dessins trouvés par au moins un joueur) et `mj.dessine.points`, depuis la 2.13.0
`drapeau` (la Capture du drapeau) avec `mj.drapeau.captures`, `mj.drapeau.retours` (son drapeau renvoyé chez soi),
`mj.drapeau.vols`, `mj.drapeau.eliminations` (joueurs tués) et `mj.drapeau.morts`, depuis la 2.14.0 `defense` (la
Défense du QG, à plusieurs contre des vagues de monstres) avec `mj.defense.vagues` (vagues tenues), `mj.defense.monstres`
(monstres abattus), `mj.defense.boss`, `mj.defense.releves` (copains relevés), `mj.defense.planches` (planches
reclouées) et `mj.defense.record` (le plus de vagues tenues en une partie : un maximum, pas une somme), depuis la
2.15.0 `deathrun` (le Death Run, un piégeur contre des coureurs) avec `mj.deathrun.victoires-coureur`,
`mj.deathrun.victoires-piegeur`, `mj.deathrun.arrivees` (parcours finis), `mj.deathrun.pieges` (pièges déclenchés),
`mj.deathrun.morts-piegees` (coureurs tués par ses pièges) et `mj.deathrun.meilleur-temps-temple|usine|glace` (son
meilleur temps sur ce parcours, en millisecondes : un minimum, pas une somme ; absent tant qu'il n'est jamais arrivé),
depuis la 2.16.0 `lemur` (le Mur, des murs troués qui foncent sur un plateau) avec `mj.lemur.murs-passes`,
`mj.lemur.poussees` (joueurs qu'il a poussés dans le vide) et `mj.lemur.record-murs` (le plus de murs passés en une
partie : un maximum, pas une somme), depuis la 2.17.0 `parkour` (Parkour et Dropper, des courses au chrono) avec
`mj.parkour.arrivees` (courses finies), `mj.parkour.chutes` (chutes au Parkour, puits ratés au Dropper),
`mj.parkour.points` (points de sauvegarde passés ou puits réussis) et `mj.parkour.meilleur-temps-toits|jungle|volcan|
tour|mine|ciel` (son meilleur temps sur cette carte, en millisecondes : un minimum, pas une somme ; écrit dès
l'arrivée, même seul ; absent tant qu'il n'est jamais arrivé), depuis la 2.18.0 `manhunt` (le Manhunt, des coureurs
qui doivent tuer le dragon contre des chasseurs, dans un monde entier jetable) avec `mj.manhunt.victoires-coureur`,
`mj.manhunt.victoires-chasseur`, `mj.manhunt.dragons` (dragons tués par son équipe de coureurs, lui en course),
`mj.manhunt.kills-coureur` (coureurs tués, pour un chasseur), `mj.manhunt.morts` et
`mj.manhunt.meilleur-temps-dragon` (son temps le plus court pour tuer le dragon, en millisecondes : un minimum, pas une
somme ; absent tant qu'il n'en a jamais tué), en plus des `parties`,
`victoires`, `eliminations`, `elimine` et `abandons` de tous les jeux, comptés **à la fin** d'une vraie partie
(jamais pour un entraînement seul),
`bedwars.lits-detruits`, `bedwars.kills`, `bedwars.morts`, `lg.parties`, `lg.victoires`,
`lg.victoires.village|loups`, `lg.role.<role>`, `lg.morts.<cause>`, `lg.survies` (loup-garou : **à la fin** de la
partie seulement ; une partie arrêtée ne compte pas). Comptés depuis la 2.5.1. Depuis la 2.5.3, pour les trophées du
dimanche (§ 5.5, n° 34 et 36) : `lg.devorations` (à chaque loup : les villageois dévorés pendant la partie par la
meute) et `lg.premiere-nuit` (dévoré dès la première nuit). **Pas fait** : `lg.votes-recus` (trophée n° 35) : les
voix ne sont gardées que pour le vote du jour, il faudrait un compteur par joueur tenu toute la partie (et gardé sur
disque) ; le bot laisse ce trophée de côté.

`stats` répond :
```json
{ "uuid": "…", "pseudo": "Adou", "enLigne": true, "premiereVenue": ms, "derniereVenue": ms,
  "chiffresDe": ms,                      // en ligne : maintenant ; hors ligne : date du fichier de Minecraft
  "discord": "…", "nomDiscord": "…",     // si lié
  "survie": {"custom/deaths": 4, …}, "minijeux": {…}, "leqg": {…},
  "derniereMort": {"cause": "chute", "t": ms},   // jamais la position (réservée à la fiche des admins, L4)
  "periode": "toujours|semaine",
  "semaine": { "depuis": {"date": "2026-11-29", "t": ms} | null, "complet": false?, "survie": {…}, "minijeux": {…}, "leqg": {…} } }
```
**2.5.2 : champ facultatif `skin`** dans la réponse de `stats` et dans chaque joueur de `stats-tous` :
```json
"skin": { "url": "https://textures.minecraft.net/texture/<hex>", "modele": "classic" | "slim" }
```
Source : la propriété `textures` du profil du joueur connecté (base64 d'un JSON → `textures.SKIN.url`,
`textures.SKIN.metadata.model` = `slim`, sinon `classic`). C'est celle que **SkinsRestorer** remplace : elle donne
le skin vu en jeu, même un `/skin set` que Mojang ne connaît pas. Relue à la connexion (et 3 s après, SkinsRestorer
pouvant la poser juste après), chaque minute, à la déconnexion, et à chaque `stats` (joueur en ligne) ou
`stats-tous` (tous les joueurs en ligne). La dernière valeur vue est gardée par joueur dans
`plugins/LEQG/stats/skins.json` (écrit chaque minute et à la déconnexion) : un joueur hors ligne a son dernier skin
vu. Règle d'hôte (le bot applique la même) : seulement `textures.minecraft.net`, `http` devient `https`, chemin
`/texture/<hex de 1 à 128>`, sans port, identifiant, paramètres ni fragment ; sinon pas de champ (et le skin déjà
gardé reste). **Pas de champ** si le skin est inconnu (joueur jamais vu avec des textures depuis la 2.5.2, serveur
hors ligne, `skins.json` abîmé : mis de côté en `skins.json.illisible`, avertissement, relu à la prochaine
connexion). Un profil sans textures n'efface jamais la valeur gardée ; en revanche, des textures lisibles **sans**
`SKIN` (skin par défaut : compte sans skin, ou `/skin clear` de SkinsRestorer) effacent l'ancien skin gardé (plus de
champ : le bot passe par son repli). Le skin n'entre pas dans les instantanés. Loup-
Garou : rien ne change (les stats d'un participant sont déjà refusées pendant la partie). Bot : avec un plugin 2.5.1,
pas de champ → Mojang par UUID, puis la tête générée.

`semaine` = différence avec l'instantané d'il y a 7 jours (le plus proche avant) ; `depuis: null` et `complet: false`
s'il n'y en a pas encore (différence depuis le début). Les compteurs « plus grande / plus petite valeur » n'ont pas de
différence : ils sont omis de `semaine.leqg`.

`stats-tous {depuis}` répond `{ "t": ms, "depuis": {"date", "t"} | null, "joueurs": [ {uuid, pseudo, discord?,
survie, minijeux, leqg, difference?: {survie, minijeux, leqg}} ] }` : tous les joueurs connus (fichier de stats de
Minecraft ou compteurs), liés ou non. Pour le bilan du dimanche : `depuis` = le dimanche précédent ; l'instantané de
cette date (ou le plus proche avant) sert de base. Les joueurs en ligne sont photographiés un par tick (quelques
millisecondes chacun), le reste est lu hors du thread principal : ~150 ms en tout sur le banc.

**2.5.3 : champ `loupGarou: true`** sur chaque joueur de `stats-tous` qui participe à une partie de Loup-Garou pas
finie (vivant, mort ou parti, **même déconnecté** ; absent sinon). Le bot laisse ces joueurs de côté dans le récap du
dimanche (avant, il ne voyait que les participants connectés, par `etat`). Banc : faux bot DLG-7 et DLG-8.

### 14.11 L2 : la survie séparée des mini-jeux, telle que codée (≠ conception § 5.1)

Le coffre de survie (`core.espace.Capture`, étape 12) **remet déjà les 78 stats sans sous-type** (`custom/…` : morts,
sauts, distances, temps de jeu) à leur valeur du départ quand le joueur revient en survie. Donc :
- `custom/…` : après un retour, Minecraft n'a que la survie ; pendant un séjour, la survie est la photo du départ.
  Ce qui a été fait aux mini-jeux est relevé **juste avant** la remise (`StatsService.avantRemise`, appelé par
  `Passage.finir` et le retour à la connexion d'`EspaceService`) et va dans `minijeux` ;
- stats à sous-type (`mined/…`, `used/…`, `killed/…`…) : pas remises ; survie = Minecraft − ce qui a été fait aux
  mini-jeux.
Relevés : au départ (`EspaceChangeEvent` DEPART), à la déconnexion aux mini-jeux (la tranche est close : un joueur
parti pour la semaine ne fausse pas le bilan), avant la remise au retour (y compris à la connexion après un
plantage), puis au retour. Une différence négative (plantage : Minecraft relit des stats plus anciennes) compte 0 :
on perd au pire des stats de mini-jeux, jamais de la survie. Fichiers : `plugins/LEQG/stats/isolation/<uuid>.json`,
écrits dans l'ordre par un fil à part. Avant la 2.5.1, les blocs et objets des mini-jeux sont restés mêlés à la
survie (impossible à démêler après coup). Les vraies morts n'arrivent jamais aux mini-jeux (une mort y est une
élimination) : `custom/deaths` aux mini-jeux vient surtout des bancs.

Fichier des stats de Minecraft : `world/players/stats/<uuid>.json` ; **Paper 26.3 donne `world/dimensions/…` comme
dossier de la surface** : le plugin remonte jusqu'au dossier qui contient `players/` (vérifié D9-4).

Compteurs : écrits chaque minute et à chaque déconnexion (`plugins/LEQG/stats/compteurs/<uuid>.json`) ; un
plantage perd au plus la dernière minute. Instantanés : `stats/instantanes/AAAA-MM-JJ.json.gz`, à 20 h (Paris) ou à
la première minute après si le serveur était éteint (`t` = l'heure réelle), gardés `stats.instantanes-jours`.


### 14.12 L4 (2.5.3) : `inventaire` et `fiche` (admins Discord seulement)

Décision du 03/12 (§ 11 bis) : réservées aux Administrateurs, le joueur n'est **pas** prévenu, rien n'est journalisé
(ni événement, ni ligne dans le journal du serveur : le banc D12/D13 le vérifie), réponses éphémères côté bot.

| op | args | Réponse | Erreurs |
|---|---|---|---|
| `inventaire` | `{uuid}` ou `{pseudo}` ou `{discord}` (lié) + `par.admin: true` | ci-dessous | `admin` (sans `par.admin: true`), `forme`, `inconnu` (jamais venu), `pas-lie`, `loupgarou` (participant d'une partie en cours, **même pour un admin**), `hors-ligne` (+`detail` : fichier du joueur absent ou illisible), `coffre-illisible` (+`detail` : coffre de survie illisible), `occupe` |
| `fiche` | idem | ci-dessous | idem |

Un pseudo est cherché d'abord parmi les joueurs en ligne, puis dans le pseudo **actuel** connu du serveur (comme
`admin-delier`) ; la casse ne compte pas.

**D'où viennent les chiffres** (`source`) :
- `"joueur"` : en ligne en survie, en direct (thread principal, 2 s au plus) ;
- `"coffre-survie"` : **aux mini-jeux** (en ligne ou parti de là) : sa **survie**, telle qu'elle est gardée dans son
  coffre de survie (inventaire, armure, coffre de l'Ender, vie, effets, position de départ) ; jamais ce qu'il a sur lui
  au mini-jeu. `auxMiniJeux: true`, `chiffresDe` = l'heure du départ ;
- `"fichier"` : hors ligne en survie : son fichier de Minecraft (`world/players/data/<uuid>.dat`), lu hors du thread
  principal ; `chiffresDe` = la date du fichier (dernière sauvegarde).

**`inventaire`** répond :
```json
{ "uuid": "41467183-…", "pseudo": "Adou", "enLigne": true, "source": "joueur", "auxMiniJeux": false,
  "chiffresDe": 1796294343134, "tenue": 3,
  "inventaire": [
    {"case": 0, "id": "minecraft:netherite_sword", "n": 1, "nom": "Épée de Léo",
     "enchantements": [["sharpness", 5], ["looting", 3]], "usure": [50, 2031]},
    {"case": 1, "id": "minecraft:shulker_box", "n": 1, "contenu": [
       {"case": 0, "id": "minecraft:diamond", "n": 64}, {"case": 26, "id": "minecraft:golden_apple", "n": 3}]},
    {"case": 3, "id": "minecraft:written_book", "n": 1, "livre": "Carnet"},
    {"case": 8, "id": "minecraft:echo_shard", "n": 1, "nom": "📻 Talkie-walkie (éteint)", "leqg": "talkie"},
    {"case": 9, "id": "minecraft:elytra", "n": 1, "usure": [300, 432]},
    {"case": 12, "id": "minecraft:enchanted_book", "n": 1, "enchantements": [["mending", 1]]} ],
  "armure": { "pieds": {"id": "minecraft:netherite_boots", "n": 1, "enchantements": [["feather_falling", 4]], "usure": [0, 481]},
              "jambes": {…}, "torse": {…} },
  "mainSecondaire": {"id": "minecraft:shield", "n": 1, "usure": [0, 336]},
  "coffreEnder": [ {"case": 0, "id": "minecraft:diamond_block", "n": 64}, {"case": 13, "id": "minecraft:totem_of_undying", "n": 1} ] }
```
- `inventaire` : cases **0-35** (0-8 = barre du bas) ; `coffreEnder` : 0-26 ; seulement les cases pleines.
  `tenue` = la case de la barre tenue en main (0-8). Une pièce d'armure absente n'apparaît pas dans `armure`
  (`{}` sans armure) ; `mainSecondaire` vide vaut `null`.
- Un objet : `id`, `n` ; et seulement s'ils existent : `nom` (nom donné à l'enclume, ou nom d'un objet LEQG ; texte
  brut, caractères de contrôle retirés, 50 caractères au plus avec « … »), `enchantements` (`[clé sans
  « minecraft: », niveau]`, enchantements stockés d'un livre enchanté compris), `usure` `[dégâts, maximum]` ou
  `incassable: true`, `livre` (titre d'un livre écrit, **jamais les pages**), `leqg` (`"talkie"` pour un
  talkie-walkie LEQG, `"objet"` pour un autre objet LEQG), `contenu` (boîte de Shulker ou sac : ses cases, **un seul
  niveau** : une boîte dans un sac n'est pas ouverte).
- Hors ligne, un objet que Minecraft ne sait plus relire devient `{"id": "minecraft:barrier", "nom": "objet
  illisible"}` (jamais d'échec de toute la réponse pour un objet).

**`fiche`** répond :
```json
{ "uuid": "41467183-…", "pseudo": "Adou", "enLigne": true, "connexion": 1796294343134,
  "derniereVenue": 1796294349789, "premiereVenue": 1796294320769, "monde": "survie", "source": "joueur",
  "position": {"x": 100.5, "y": 84.0, "z": -199.5, "dimension": "surface", "cle": "minecraft:overworld",
               "nomMonde": "world", "regard": "Sud-ouest"},
  "biome": {"cle": "minecraft:badlands", "nom": "Badlands"},
  "carte": "https://carte.exemple.fr/?world=minecraft_overworld&zoom=4&x=100&z=-200",
  "vie": 13.5, "vieMax": 24.0, "faim": 15, "saturation": 2.5, "niveau": 37, "armure": 20, "modeDeJeu": "survie",
  "effets": [{"type": "night_vision", "niveau": 1, "secondes": -1}, {"type": "speed", "niveau": 3, "secondes": 292}],
  "partieMiniJeu": null, "loupGarou": false,
  "derniereMort": {"cause": "chute", "nomMonde": "world", "x": 70, "y": 84, "z": -188, "t": 1796290000000},
  "mute": {"jusqua": 1796297943134, "raison": "spam"}, "avertissements": 1 }
```
- `connexion` (depuis quand il est connecté) seulement en ligne ; `chiffresDe` pour `coffre-survie` et `fichier`.
- `monde` : `"survie"` ou `"minijeux"` ; aux mini-jeux, `position`, vie, effets… sont ceux **de survie** (son départ),
  `partieMiniJeu` = `{partie, jeu, nomJeu, etat, spectateur}` s'il est dans une partie (sinon `null`).
- `position.dimension` : `surface`, `nether`, `end` ; `regard` (8 directions) ; `nomMonde` absent hors ligne.
  `biome` seulement en ligne en survie (`nom` traduit pour les biomes vanilla, lisible pour ceux des datapacks).
- `carte` : seulement si `carte.lien` est rempli dans `discord.yml`, et seulement pour la surface, le Nether et l'End
  (les mondes que squaremap rend) : `<lien>/?world=minecraft_overworld|minecraft_the_nether|minecraft_the_end&zoom=4&x=&z=`
  (noms des mondes vérifiés dans `settings.json` de squaremap 1.4.4).
- `armure` (points d'armure) seulement en ligne ; `effets` : `niveau` = amplificateur + 1, `secondes` = −1 pour un
  effet infini ; `modeDeJeu` : `survie`, `creatif`, `aventure`, `spectateur`.
- `derniereMort` (avec la position : réservée à la fiche), `mute` (s'il est muet en ce moment), `avertissements`
  (nombre) : quand ils existent.
- `loupGarou` vaut toujours `false` : un participant d'une partie en cours est refusé avant (`loupgarou`).

**Ce que le bot doit faire** : `/inventaire joueur:` et `/fiche joueur:` (pseudo, ou membre lié) visibles et
utilisables seulement par les Administrateurs (`default_member_permissions` + vérification de la vraie permission à
chaque appel), `par.admin: true` seulement pour eux ; réponse éphémère ; ne rien écrire dans un salon ni dans ses
journaux (pas de position, pas d'objet). Messages d'erreur : `loupgarou` → « Ce joueur est dans une partie de
Loup-Garou : réessaie après la partie. » ; `hors-ligne` → « Impossible de lire ses affaires tant qu'il n'est pas
connecté. » ; `coffre-illisible` → « Son coffre de survie est illisible : regarde `leqg coffre` en jeu. »

**Radio rouge (2.5.3, rien à faire côté bot)** : la radio de la meute est un `minecraft:red_dye` avec
`custom_model_data` `leqg:talkie_meute` / `leqg:talkie_meute_allume` (pack de ressources `leqg-ressources-7322700884e6`) ;
dans un `inventaire`, elle n'apparaît jamais (refus `loupgarou` pendant la partie, objets retirés à la fin).

## 15. Patch notes (notes de mise à jour) — contrat commun plugin ↔ bot

Demande du propriétaire (07/12/2026) : « À chaque mise à jour, un patch note qui s'envoie automatiquement dans
#serveur-minecraft (corrections, nouveautés…). Et quand quelqu'un rejoint le serveur pour la première fois depuis la
mise à jour, il a un message avec les informations de la mise à jour, puis il peut cliquer sur OK pour continuer à
jouer. »

### 15.1 Les notes : `plugin/src/main/resources/patchnotes.yml`
Dans le plugin (jamais copiées dans `plugins/LEQG`), **une entrée par version, la plus récente en haut** :
`version` (exactement celle du plugin, entre guillemets), `date` (`AAAA-MM-JJ`, entre guillemets), `titre` (court),
`nouveautes` (liste), `corrections` (liste), `autres` (liste, facultative). Textes en français simple pour des
joueurs (pas de jargon), tutoiement. **Chaque nouvelle version DOIT ajouter son entrée** : le test JUnit
`PatchNotesTest` lit la version de `pom.xml` et échoue si elle n'a pas d'entrée, si une entrée ne dit rien, si l'ordre
n'est pas du plus récent au plus ancien, si une version a deux entrées, si une date n'a pas la bonne forme, ou si un
texte contient « (s) », `@everyone` ou `@here`.

**Limites communes** (le test du plugin les impose au fichier ; le bot les tient sans rien perdre) : `titre` 60
caractères au plus, **20 lignes au plus par section**, **300 caractères au plus par ligne**. Le bot, lui, accepte
plus large (500 caractères par ligne, 60 lignes par section ; au-delà, la dernière ligne devient « … et N de plus :
tape /nouveautes en jeu ») : un plugin qui les dépasserait par erreur ne fait jamais planter ni tronquer en silence.

### 15.2 Côté plugin : l'événement `patchnote` (code : `fr.leqg.core.patchnotes`)
- Au démarrage, une version **jamais annoncée** (mémoire : `plugins/LEQG/patchnotes/annonces.yml`, liste
  `annoncees`) est ajoutée au journal des événements du module Discord (`discord/evenements.jsonl`, celui de l'op
  `evenements`, § 14.4) : **un événement par version manquée, au plus les 3 dernières, de la plus ancienne à la plus
  récente**, au premier tick, donc **après** `demarrage` (et `mise-a-jour`) :
  `{"n":…, "t":…, "type":"patchnote", "donnees":{"version":"2.13.2","date":"2026-12-07","titre":"…",
  "nouveautes":[…],"corrections":[…],"autres":[…]}}` (les trois listes sont toujours là, vides si rien).
- **Toute première fois** (pas de `annonces.yml`, ou fichier abîmé mis de côté en `.illisible`) : seule la version
  en place est à annoncer (les plus anciennes sont notées « déjà annoncées »).
- **Module Discord éteint** : rien n'est écrit, la version reste « à annoncer » ; le plugin regarde toutes les 30 s,
  donc elle part dès que le module est allumé (`leqg reload`), au plus les 3 dernières. Une version n'est jamais
  annoncée deux fois (mémoire écrite tout de suite après l'ajout au journal), ni après un redémarrage, ni après un
  `leqg reload`.
- `nouveautes etat` (console, RCON, admin) : « Version 2.13.2 : notes présentes. Discord : allumé. À annoncer : rien. »
  et, pour chaque joueur connecté, « vu 2.13.2 », « en attente », « écran ouvert » ou « rien vu ».

### 15.3 Côté bot : le message dans #serveur-minecraft
Quand le bot lit un événement `patchnote`, il poste dans le salon Minecraft du Discord (celui des statuts, que le
propriétaire appelle « serveur-minecraft ») un beau message (embed) **« 📢 Mise à jour X.Y.Z — titre »**, avec les
sections **✨ Nouveautés**, **🛠️ Corrections**, **📌 Autres** (les vides sont omises ; une ligne « • … » par élément),
la date en pied ; **découpé proprement** si c'est trop long (limites des embeds : 1 024 caractères par champ,
6 000 par message ; couper entre deux lignes, jamais au milieu) ; **jamais deux fois la même version** (mémoire côté
bot, par numéro de version, en plus du `n` du journal) ; **pas de `@everyone`** ni d'autre mention (échapper le texte
comme les autres événements, § 2.6).

Précisions (bot, `src/features/minecraft/`, branche `minecraft-l6`) :
- Les champs sont lus dans `donnees` (forme réelle du journal) ; à la racine de l'événement, acceptés aussi.
- Mémoire des versions postées : `mc_patchnotes` (100 dernières). Le plugin peut redonner une version (fichier
  `annonces.yml` perdu, sauvegarde restaurée, journal neuf) : le bot ne la reposte jamais. Une note sans `version`,
  ou marquée `equipe`, n'est pas postée.
- Une note n'entre **jamais** dans le résumé « 🕒 Pendant que le bot ne regardait pas » : toujours postée en entier,
  à sa place dans l'ordre des événements (donc après « ⬆️ Nouvelle version »).
- Discord refuse (panne, salon introuvable) : réessayée au passage suivant, puis de plus en plus rarement (1, 2, 4…
  min, au plus toutes les 30 min), **abandonnée après 24 h** (`mc_patchnotes_attente`). Si le premier message passe
  et qu'un morceau « (suite) » rate, la version compte comme postée (pas de doublon du début).
- Premier contact du bot avec un journal (bot tout neuf, jamais connecté) : il part du dernier numéro, comme pour les
  autres événements ; une note écrite avant ce premier contact n'est pas postée (`/nouveautes` en jeu la montre).
- Le salon : emoji d'état dans son nom (🟢 en ligne, 🟠 maintenance ou figé, 🔴 éteint ; 2 renommages par 10 min
  au plus) et message d'état **toujours en bas** (plus épinglé), reposté 15 s après le dernier message du bot ;
  une lecture ratée du message d'état (Discord qui ne répond pas, autre chose que « message inconnu ») n'en poste
  pas un deuxième (5 ratés de suite au plus).

### 15.4 En jeu (pas de travail pour le bot)
À la connexion d'un joueur qui n'a pas vu la version en place (mémoire par UUID : `plugins/LEQG/patchnotes/vus.yml`),
un écran (dialogue « notice » de Paper) montre les notes de toutes les versions qu'il a manquées (au plus 3, la plus
récente d'abord) avec un bouton **OK** ; « vu » quand il clique OK ou ferme l'écran (Échap). Un **tout nouveau joueur**
ne le voit pas (il a déjà le message de bienvenue) ; un ancien joueur dont on ne sait rien voit la version en place.
L'écran attend la réponse au pack de ressources (au plus 90 s), ne s'ouvre ni aux mini-jeux ni pendant une partie de
Loup-Garou en temps réel (il s'ouvre au retour en survie, ou à la fin de la partie). Parti avant OK : il le reverra.
`/nouveautes` le rouvre (`/nouveautes tout` : les 3 dernières versions). Repli si l'écran ne peut pas s'ouvrir : les
notes dans le chat avec « [ OK ] » cliquable (`/nouveautes ok`).
