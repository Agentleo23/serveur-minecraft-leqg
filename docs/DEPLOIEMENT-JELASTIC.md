# 🚀 Déployer le serveur LEQG sur Infomaniak Jelastic Cloud

> ⚠️ **Ancien guide, pas adapté à LEQG — Survie.** Ce guide a été écrit et testé pour l'ancienne édition
> « La Brume », abandonnée. Il n'installe **ni les trois datapacks du monde** (Tectonic, Dungeons and Taverns,
> Towns and Towers), **ni Chunky** (la pré-génération du monde), **ni squaremap** (la carte web), et n'ouvre aucun
> port pour la carte. **Le guide à suivre est [DEPLOIEMENT-MINESTRATOR.md](DEPLOIEMENT-MINESTRATOR.md)**
> (Minestrator, l'hébergement choisi). Celui-ci reste là pour plus tard, en solution de rechange : ses étapes n'ont
> pas été refaites pour la Survie.

Ce guide est fait pour toi, l'admin du serveur, **sans connaissances de développeur**. Compte 30 à 45 minutes la
première fois. Tout est déjà préparé dans le dépôt : tu n'as qu'à créer l'environnement, recopier des variables,
démarrer, et jouer.

> 💡 **En une phrase** : Jelastic fait tourner un conteneur Docker tout prêt (`itzg/minecraft-server`) qui télécharge
> tout seul Paper 26.3, les plugins Simple Voice Chat et GravesX, puis notre « pack serveur » (plugin LEQG + réglages)
> publié sur GitHub. Ton monde est stocké dans le dossier `/data` du conteneur.

---

## 0. Le résumé (à lire en premier)

| Question | Réponse |
|---|---|
| Qu'est-ce que je dois acheter ? | **Une seule chose : des crédits Jelastic Cloud chez Infomaniak** (prépayés, consommés à l'heure ; une première recharge de 20 CHF suffit pour environ deux mois de soirées). Rien d'autre : pas de nom de domaine, pas de plugin payant, l'image Docker et les launchers des joueurs sont gratuits. L'essai gratuit de 14 jours **ne suffit pas** : il n'autorise ni les images Docker, ni les IP publiques, et se limite à 1 Go de RAM ([FAQ Infomaniak](https://faq.infomaniak.com/2262)). Chaque joueur (toi compris) doit posséder **Minecraft: Java Edition** (compte Microsoft officiel). |
| Combien ça coûte ? | ≈ **0,075 CHF par heure allumé** + **3,93 CHF par mois** pour l'adresse IP (facturée même éteint). **4 soirs de 4 h par semaine ≈ 9 à 10 CHF/mois** ; allumé 24 h/24 ≈ **59 CHF/mois** (hors TVA). Détails au [§ 11](#11-estimation-des-coûts). |
| Quels ports ? | **25565/TCP** (le jeu) et **24454/UDP** (le vocal). |
| Où sont les réglages ? | [`server/leqg.env`](../server/leqg.env) : LA liste des variables à recopier. |
| Comment économiser ? | **Arrêter l'environnement entre les sessions** (bouton « Stop »). Seuls le disque au-delà de 20 Go et l'IP restent facturés. |
| Qui peut entrer ? | Seulement les joueurs que tu inscris (**liste blanche**, indispensable sur une IP publique) : tu deviens op une fois par la console, puis `/whitelist add Pseudo` en jeu ([§ 6](#6-devenir-op-et-inscrire-les-joueurs-liste-blanche)). |
| Les joueurs installent quoi ? | Le pack [`dist/LEQG-client.mrpack`](../dist/LEQG-client.mrpack) (Minecraft 26.3 + Fabric + Simple Voice Chat) : voir le [guide du joueur](GUIDE-JOUEUR.md). |

---

## 1. Comment ça marche

```
 GitHub (ce dépôt)                         Infomaniak Jelastic
 ─────────────────                         ─────────────────────────────────────────────
 dist/leqg-server-pack.zip ──téléchargé──► Conteneur Docker itzg/minecraft-server:2026.11.1-java25
   • plugins/LEQG.jar                        au démarrage :
   • réglages vocal + tombes                  1. télécharge Paper 26.3 (build 263)
   • icône, scripts de sauvegarde             2. installe le pack LEQG s'il a changé
                                              3. télécharge Simple Voice Chat + GravesX (Modrinth)
 Modrinth ─────────────────téléchargé──►      4. écrit server.properties (MOTD, liste blanche…)
                                              5. lance le serveur
                                             /data = le monde, les joueurs, les données LEQG
                                                    (conservé quand on arrête / redémarre)
 Joueurs ── IP publique:25565 (TCP) ──────► jeu
         ── IP publique:24454 (UDP) ──────► vocal de proximité
```

- **Rien à installer à la main** sur le serveur : à chaque démarrage, l'image vérifie et met à jour ce qu'il faut.
- **Le monde n'est jamais écrasé** par une mise à jour : le pack ne contient que le plugin et des fichiers de réglages.

---

## 2. Avant de commencer

1. Un compte Infomaniak avec **Jelastic Cloud** activé, et des **crédits achetés** (Manager Infomaniak → Jelastic
   Cloud → bouton d'ajout de crédits ; une recharge automatique est possible, voir la
   [FAQ 1368](https://www.infomaniak.com/fr/support/faq/1368/recharger-automatiquement-les-credits-jelastic-cloud)). Le montant minimum d'achat s'affiche dans la boutique : 20 CHF
   couvrent environ 2 mois de sessions (voir § 11).
2. Ton **pseudo Minecraft Java** (et celui des autres admins), puis la liste des pseudos des joueurs.
3. Ce guide ouvert à côté du tableau de bord Jelastic.

> ℹ️ Les noms des boutons ci-dessous viennent de la documentation officielle de la plateforme
> (Virtuozzo Application Platform, l'ancien « Jelastic »). Le tableau de bord d'Infomaniak peut être en français :
> **le libellé exact peut varier** (« New Environment » ≈ « Nouvel environnement », etc.). Je décris toujours
> l'intention de l'étape pour que tu t'y retrouves.

---

## 3. Créer l'environnement (une seule fois)

### 3.1 Ouvrir l'assistant
Dans le tableau de bord Jelastic, clique **New Environment** (en haut à gauche), puis l'onglet **Custom**
(conteneurs Docker personnalisés). Choisis un bloc (une « couche ») et clique **Select Image**.

### 3.2 Choisir l'image Docker
Onglet **Search** → tape `itzg/minecraft-server` → choisis l'image **itzg/minecraft-server** (Docker Hub).
Dans la liste déroulante des **tags** (versions), choisis exactement :

```
2026.11.1-java25
```

> ⚠️ **Pas `latest`** : on fige la version pour que tout reste identique à ce qui a été testé.
> (Si la recherche ne trouve pas le tag, utilise l'onglet **Custom → Add New Image** avec le nom
> `itzg/minecraft-server`, puis choisis le tag.)

### 3.3 Mémoire et processeur (cloudlets)
Un **cloudlet** = 128 Mo de RAM + 400 MHz de processeur. Pour ce conteneur :

| Réglage | Valeur | Pourquoi |
|---|---|---|
| **Reserved Cloudlets** (réservés) | **40** (= 5 Go, 16 GHz) | Java prend ses 4 Go dès le démarrage (`MEMORY=4G`) et le conteneur entier consomme **≈ 4,7 à 4,9 Go en permanence** (mesuré avec l'image de production : 4,87 Go au repos, 4,86 Go avec 6 joueurs dont 4 qui explorent, pic 5,0 Go), soit 38 à 40 cloudlets. Les cloudlets réservés sont moins chers que les dynamiques et facturés même inutilisés : on réserve donc ce qui sert tout le temps. |
| **Scaling Limit** (limite) | **48** (= 6 Go) | Marge de sécurité (≈ 1 Go) pour les pics. Au-delà de 40, les cloudlets sont « dynamiques » : payés seulement s'ils servent. **Ne descends pas sous 40** : si le conteneur dépasse sa limite, le serveur est tué net. |

> 🧮 Pendant le test (6 joueurs, génération de terrain), Java n'utilisait que 2,3 Go de ses 4 Go et le serveur
> tournait à 20 TPS. Variante plus économe : `MEMORY=3G` avec 32 réservés / limite 40 (confortable pour 5 joueurs,
> un peu juste pour 8). Gain ≈ 1 CHF par mois (§ 11) : la configuration 4G / 40 / 48 reste conseillée.

### 3.4 Disque
Si l'assistant propose une **limite de disque** (Disk Limit), mets **20 Go** : c'est inclus dans le compte payant
([FAQ 2262](https://faq.infomaniak.com/2262)). Un monde de quelques semaines pèse 1 à 3 Go ; l'image et Paper ≈ 1,5 Go.

### 3.5 Adresse IP publique
Active **Public IPv4** (mets **1**) sur ce conteneur. C'est indispensable ici : le vocal passe en **UDP** et les
joueurs se connectent directement sur l'IP (ports 25565 et 24454). Note : activer l'IP publique coupe l'accès par le
répartiteur web partagé de Jelastic, ce qui ne nous concerne pas (on ne sert pas de site web).

### 3.6 Variables d'environnement (le plus important)
Ouvre la configuration du conteneur → **Variables**. Recopie **chaque ligne** de [`server/leqg.env`](../server/leqg.env)
(nom à gauche, valeur à droite, **sans guillemets**). Les voici :

| Nom | Valeur |
|---|---|
| `EULA` | `TRUE` *(tu acceptes le [CLUF de Minecraft](https://aka.ms/MinecraftEULA))* |
| `TYPE` | `PAPER` |
| `VERSION` | `26.3` |
| `PAPER_BUILD` | `263` |
| `TZ` | `Europe/Paris` |
| `MEMORY` | `4G` |
| `USE_AIKAR_FLAGS` | `TRUE` |
| `JVM_OPTS` | `-Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8` |
| `GENERIC_PACK` | `https://raw.githubusercontent.com/Agentleo23/serveur-minecraft-leqg/HEAD/dist/leqg-server-pack.zip` |
| `MODRINTH_PROJECTS` | `simple-voice-chat:bukkit-2.6.27,gravesx:2026.4.9.3` |
| `MODRINTH_PROJECTS_DEFAULT_VERSION_TYPE` | `beta` |
| `MOTD` | `§3≈ §b§lLEQG§r §8• §a§lSurvie§r §3≈\n§7Un monde immense à explorer, entre potes` |
| `DIFFICULTY` | `normal` |
| `MODE` | `survival` |
| `VIEW_DISTANCE` | `8` |
| `SIMULATION_DISTANCE` | `6` |
| `MAX_PLAYERS` | `10` |
| `SPAWN_PROTECTION` | `0` |
| `BROADCAST_RCON_TO_OPS` | `FALSE` |
| `ENABLE_WHITELIST` | `TRUE` |
| `OPEN_INBOUND_PORTS` | `25565,24454` |
| `JELASTIC_EXPOSE` | `0` |

> 🚫 **N'ajoute pas** `OPS` ni `WHITELIST` (en commentaire dans `leqg.env`) : à chaque démarrage, l'image vérifie
> chaque pseudo de ces variables sur un site externe (playerdb.co), et **un seul pseudo mal orthographié — ou ce
> site en panne — empêche le serveur de démarrer** (il redémarre en boucle ; testé). On devient op et on inscrit les
> joueurs autrement, sans ce risque : [§ 6](#6-devenir-op-et-inscrire-les-joueurs-liste-blanche).
> N'ajoute pas non plus `PVP` ni `ALLOW_NETHER` : en Minecraft 26.3 ces réglages ne sont plus dans
> `server.properties` (ce sont des règles du jeu, déjà actives par défaut) et ces variables n'ont plus d'effet.

> ⚠️ **Certaines variables seront sans doute déjà là** : Jelastic reprend normalement celles déclarées par l'image
> (`TYPE=VANILLA`, `VERSION=LATEST`, `EULA` vide, `PATH`, `JAVA_HOME`, `UID`, `GID`, `LANG`…). Dans ce cas,
> **modifie** `TYPE`, `VERSION` et `EULA` (double-clic) au lieu d'en créer une deuxième, et **ne touche pas** aux
> autres (`PATH`, `JAVA_HOME`…).

Ce que font les moins évidentes :
- `GENERIC_PACK` : le pack LEQG (plugin + réglages du vocal et des tombes + icône + scripts de sauvegarde et de
  restauration), re-vérifié à chaque démarrage.
- `MODRINTH_PROJECTS` : télécharge Simple Voice Chat et GravesX **dans ces versions précises** ; `…_VERSION_TYPE=beta`
  est nécessaire car Simple Voice Chat 2.6.27 est publiée en « bêta » sur Modrinth.
- `SPAWN_PROTECTION=0` : pas de zone protégée autour du point d'apparition. Avec la protection de Minecraft
  (16 blocs par défaut), seuls les ops pourraient y construire, casser des blocs ou ouvrir les portes et les
  coffres.
- `BROADCAST_RCON_TO_OPS=FALSE` : les commandes envoyées avec `rcon-cli` (dans le Web SSH, ou par les scripts de
  sauvegarde du § 8) ne s'affichent pas en jeu chez les ops, ni dans le journal du serveur. Sans elle, un op
  verrait trois lignes grises « [Rcon : …] » à chaque sauvegarde. `rcon-cli` reçoit toujours ses réponses : c'est
  là qu'il faut les lire.
- `ENABLE_WHITELIST=TRUE` : seuls les joueurs inscrits (et les ops) peuvent entrer. Sur une IP publique, des robots
  qui cherchent des serveurs Minecraft ouverts passent en quelques heures : sans liste blanche, ils entreraient.
- `OPEN_INBOUND_PORTS` / `JELASTIC_EXPOSE` : propres à Jelastic (pare-feu et redirection web), ignorés ailleurs.
- Laissés à leur valeur par défaut : `online-mode=true` (seuls les comptes Minecraft officiels peuvent entrer) et
  `enforce-secure-profile=true` (chat « signé » par Mojang ; le chat de proximité de LEQG le respecte : il choisit
  qui reçoit chaque message et ajoute `[Proche]` / `[Global]` à l'affichage). Une ligne censurée par le filtre, ou
  un message pour tout le monde tapé avec `!`, part en message du serveur, si bien que le texte d'origine n'atteint
  jamais les joueurs. Demande aux joueurs de **laisser désactivée l'option « Tchat sécurisé »** (Options... →
  Tchat... ; désactivée par défaut) : activée, elle affiche les messages des joueurs proches sans le nom de celui qui
  parle.

### 3.7 Volume `/data`
Dans **Volumes**, vérifie que `/data` est présent (Jelastic le crée automatiquement d'après l'image). C'est là que
vivent le monde et les données : il est conservé lors des arrêts, redémarrages et mises à jour.

### 3.8 Créer
Donne un nom à l'environnement (ex. `leqg`) puis **Create**. Patiente quelques minutes.

---

## 4. Premier démarrage : vérifier que tout va bien

Le premier démarrage prend **2 à 4 minutes** (téléchargements + création du monde).

1. **Le journal du conteneur** : bouton **Log** du conteneur (tout ce que le conteneur affiche, comme
   `docker logs`). Tu dois voir, dans l'ordre :
   - `[init] Generic pack(s) are out of date. Re-applying...` puis `Applying generic pack ...` → pack LEQG installé ;
   - `Downloaded /data/plugins/voicechat-bukkit-2.6.27.jar` et `…/GravesX-2026.4.9.3.jar` ;
   - `[LEQG] LEQG 2.2.1 prêt (édition Survie) — modules actifs : survie, chat, voice, minijeux.` ;
   - `Done (…s)! For help, type "help"` → **le serveur est prêt** ;
   - `[voicechat] Voice chat server started at port 24454` → **le vocal est prêt**.

   Les lignes `[init]`, `Applying generic pack` et `Downloaded` n'existent **que** dans ce journal du conteneur :
   le fichier `/data/logs/latest.log` ne contient que le journal du serveur Minecraft lui-même. **Avec le Web SSH**,
   vérifie plutôt le pack et les plugins installés :
   ```
   cat /data/leqg-pack.txt
   ls /data/plugins
   grep -E "prêt \(édition|Done \(|Voice chat server started" /data/logs/latest.log
   ```
   `leqg-pack.txt` décrit le pack LEQG installé (version du plugin, date et commit de construction, empreintes) ;
   `ls` doit montrer `LEQG.jar`, `voicechat-bukkit-2.6.27.jar` et `GravesX-2026.4.9.3.jar` ; `grep` doit trouver
   « LEQG 2.2.1 prêt (édition Survie) », « Done » et « Voice chat server started ». (Pour suivre le journal en
   direct : `tail -f /data/logs/latest.log`, quitter avec Ctrl+C.)
2. **L'adresse IP** : déplie le conteneur dans le tableau de bord, l'IPv4 publique y est affichée (bouton copier).
3. **Test depuis chez toi** : dans Minecraft → Multijoueur → Nouveau serveur → l'IP. Tu dois voir le message
   « ≈ LEQG • Survie ≈ » et l'icône. (Ou, si tu as Python : `python3 scripts/ping-server.py TON_IP`.)
4. **Deviens op** (une seule fois, [§ 6](#6-devenir-op-et-inscrire-les-joueurs-liste-blanche)) : tant que personne
   n'est op ni inscrit, la liste blanche refuse tout le monde, toi compris (« You are not whitelisted on this
   server! »). C'est normal.
5. **Diagnostic complet** : une fois connecté en op, tape `/leqg diag` (TPS, mémoire, plugins, modules…). La
   dernière ligne doit dire « Tout est en ordre ✔ ». La même commande marche dans la console : `rcon-cli "leqg diag"`.

---

## 5. Pare-feu : ouvrir 25565/TCP et 24454/UDP

D'après la documentation de la plateforme, le **pare-feu de conteneur** (Settings → **Firewall**) ne s'applique pas aux
conteneurs Docker personnalisés, et une IP publique donne un accès direct à tous les ports du conteneur
([Container Firewall](https://www.virtuozzo.com/application-platform-docs/container-firewall/),
[Ports](https://www.virtuozzo.com/application-platform-docs/docker-ports/)). En pratique, il n'y a donc normalement
**rien à faire** : les ports 25565 et 24454 répondent dès que le serveur tourne.

**Si** ton tableau de bord affiche quand même Settings → **Firewall** pour cet environnement : onglet **Inbound Rules**
→ **Add** → deux règles « Allow », source **All** : `TCP 25565` et `UDP 24454`. La variable `OPEN_INBOUND_PORTS`
(déjà mise) demande aussi l'ouverture de ces deux ports à la création du conteneur.

> 🔒 Le port RCON (25575, la console à distance) n'a pas besoin d'être joignable de l'extérieur. Il est protégé par
> un mot de passe aléatoire différent à chaque démarrage. Si tu as un pare-feu, ne l'ouvre pas.

---

## 6. Devenir op et inscrire les joueurs (liste blanche)

La liste blanche est **active dès le premier démarrage** (`ENABLE_WHITELIST=TRUE`) : seuls les joueurs inscrits, et
les ops, peuvent entrer. Les robots qui balaient Internet à la recherche de serveurs ouverts restent dehors.

1. **Te rendre op (une seule fois)** : bouton **Web SSH** du conteneur (la console du conteneur s'ouvre dans le
   navigateur), puis tape, avec ton pseudo exact :
   ```
   rcon-cli op TonPseudo
   ```
   Réponse attendue : `Made TonPseudo a server operator`. Un op entre même s'il n'est pas sur la liste blanche
   (vérifié en test). Pour un deuxième admin : même commande avec son pseudo.
2. **Inscrire tes amis** : connecte-toi, puis en jeu `/whitelist add Pseudo` pour chacun (effet immédiat, sans
   redémarrer ; en cas de faute de frappe, le jeu répond simplement que ce joueur n'existe pas). Depuis la console :
   `rcon-cli "whitelist add Pseudo"`. Vérifier : `/whitelist list` · retirer : `/whitelist remove Pseudo`.
3. **Les joueurs** ajoutent le serveur avec l'**IP publique** (port 25565 par défaut, rien à préciser).

> ⚠️ **Pourquoi pas les variables `OPS` / `WHITELIST` de l'image ?** Elles marchent, mais l'image revérifie chaque
> pseudo sur un site externe (playerdb.co) **à chaque démarrage** : un pseudo mal orthographié, ou ce site en
> panne, et le serveur ne démarre plus (journal : `Could not resolve user from Playerdb: …`, le conteneur redémarre
> en boucle ; testé). Si tu les as utilisées quand même, corrige le pseudo fautif ou **supprime la variable** : les
> ops et la liste blanche déjà enregistrés sont conservés (fichiers `/data/ops.json` et `/data/whitelist.json`).

**Console du serveur** (Web SSH) : `rcon-cli` tout seul ouvre une console interactive (quitter : Ctrl+D), ou
`rcon-cli "leqg info"` pour **une** commande (une seule commande par appel, entre guillemets si elle contient des
espaces). Les commandes d'admin LEQG : `/leqg aide` ([guide de l'admin](ADMIN.md)).
Désactiver le PvP entre amis, si vous le souhaitez : `/gamerule pvp false` (règle du jeu en 26.3).

---

## 7. Arrêter et redémarrer pour économiser

| Action | Comment | Ce qui est facturé ensuite |
|---|---|---|
| **Arrêter** après la session | Bouton **Stop** de l'environnement | Plus de RAM, CPU ni trafic. **Restent facturés : le disque (au-delà des 20 Go inclus) et l'IP publique** ([Pricing FAQ](https://www.virtuozzo.com/application-platform-docs/pricing-faq/)). |
| **Redémarrer** avant la session | Bouton **Start** | Tout repart (≈ 1 à 2 min) avec le même monde et la même IP. |
| **Redémarrer** pour une mise à jour | Bouton **Restart** du conteneur | Idem (le pack est re-vérifié). |

- À l'arrêt, l'image envoie proprement la commande `stop` au serveur (sauvegarde du monde, des tombes et des données
  LEQG). Les joueurs encore connectés voient « Le serveur s'arrête pour le moment. Tu pourras revenir dès que l'admin
  l'aura relancé. À bientôt ! » (texte réglable : `message-arret` dans `plugins/LEQG/config.yml`), et ils gardent les
  progrès Minecraft gagnés juste avant. Par précaution, tu peux taper `/save-all` en jeu juste avant de cliquer sur
  Stop.
- **Ne supprime pas l'environnement** : supprimer = perdre le monde (fais une sauvegarde avant, § 8).
- **Garde l'IP** : si tu la détaches puis en remets une, l'adresse change et il faut la redonner aux joueurs.
- Peur d'oublier d'éteindre ? Allumé 24 h/24, le serveur coûte ≈ 1,9 CHF par jour. Si le Marketplace de ton tableau
  de bord propose un add-on de type « Env Start/Stop Scheduler » (arrêt programmé), tu peux programmer un arrêt
  chaque nuit (non testé ici : disponibilité à vérifier chez Infomaniak).

---

## 8. Sauvegardes

Ce qui est sauvegardé, dans `/data` : `world/` (le monde ; en 26.3, le Nether et l'End sont dans
`world/dimensions/`), `plugins/LEQG/` (les réglages du plugin et `data.yml` : joueurs déjà venus, mutes,
choix `/hud`), `plugins/GravesX/data/` (les tombes), `whitelist.json`, `ops.json` et les bannissements. Deux petits
scripts du pack s'occupent de tout.

**Faire une sauvegarde** (une fois le serveur démarré : « Done » dans le journal), dans le **Web SSH** du conteneur :
```
bash /data/leqg-sauvegarde.sh
```
Le script suspend l'écriture des chunks le temps de l'archive (le jeu continue), crée
`/data/sauvegardes/sauvegarde-AAAA-MM-JJ_HHhMM.tar.gz`, annonce « Sauvegarde du monde terminée ✔ » en jeu (texte
gris) et ne garde que les 3 plus récentes sur le serveur. **Télécharge-la chez toi** de temps en temps : gestionnaire
de fichiers du tableau de bord (bouton **Config** du conteneur → dossier `/data/sauvegardes` ; l'option de
téléchargement peut se trouver dans le menu du fichier). Bonne habitude : une sauvegarde à la fin de chaque soirée,
avant d'arrêter.
Si elle échoue (le plus souvent : disque plein), le script le dit (« ✘ La sauvegarde a échoué… »), ne garde aucun
fichier à moitié écrit et le serveur reprend l'écriture du monde normalement : libère de la place (§ 10) puis relance
la sauvegarde.

**Restaurer une sauvegarde** (revenir en arrière après un gros problème), dans le **Web SSH** :
```
bash /data/leqg-restauration.sh
```
Sans rien de plus, il reprend la sauvegarde la plus récente de `/data/sauvegardes/` ; pour une autre archive (par
exemple une que tu as renvoyée sur le serveur) : `bash /data/leqg-restauration.sh /data/sauvegardes/le-fichier.tar.gz`.
Le script vérifie l'archive (il refuse tout fichier qui n'est pas une sauvegarde LEQG, sans rien toucher), prévient
les joueurs, **gèle** le serveur (plus rien n'est écrit, ni le monde ni les données de LEQG), met le monde actuel
**de côté** dans `/data/avant-restauration-<date>/` (rien n'est effacé), installe la sauvegarde puis **arrête net**
le serveur gelé pour qu'il n'écrase pas ce qui vient d'être restauré. La connexion Web SSH se coupe alors : c'est
normal (et si elle se coupe plus tôt, la restauration va quand même jusqu'au bout). Le conteneur redémarre ensuite ;
**s'il ne redémarre pas tout seul au bout d'une minute, clique sur Restart**. Quand tout va bien, supprime le dossier
mis de côté : `rm -rf /data/avant-restauration-*`.

> ℹ️ Toujours lancer ces scripts avec `bash …` : l'image ne conserve pas le droit d'exécution des fichiers du pack.

**Copie complète de l'environnement** (avant une manipulation risquée) : bouton **Clone Environment** → Jelastic
duplique tout ([doc](https://www.virtuozzo.com/application-platform-docs/clone-environment/)). Arrête ensuite le clone :
son disque (et son IP s'il en a une) reste **facturé** tant qu'il existe, donc supprime-le quand il ne sert plus.

---

## 9. Mettre à jour le plugin LEQG (ou ses réglages)

**D'où vient le pack ?** L'adresse de `GENERIC_PACK` contient `HEAD` :
`https://raw.githubusercontent.com/Agentleo23/serveur-minecraft-leqg/HEAD/dist/leqg-server-pack.zip`.
Pour GitHub, `HEAD` veut dire « la branche par défaut du dépôt » (aujourd'hui `claude/peaceful-wright-kgx9pd`,
visible sur la page d'accueil du dépôt ; il n'y a pas de branche `main`). Le serveur télécharge donc, à chaque
démarrage, **le fichier `dist/leqg-server-pack.zip` tel qu'il est sur la branche par défaut** : publier une mise à
jour = enregistrer un nouveau `dist/leqg-server-pack.zip` sur cette branche. Rien d'autre ne compte (les autres
branches sont ignorées). Conséquences :
- si un jour la branche par défaut change (par exemple une branche `main` créée puis choisie par défaut dans
  *Settings → General*), le serveur prendra le pack de la nouvelle branche au démarrage suivant : vérifie qu'il y est ;
- le dépôt doit rester **public** et le fichier doit exister : sinon le téléchargement échoue et **le serveur ne
  démarre plus** (le conteneur redémarre en boucle, journal : `Failed to download …` ; testé) → voir § 10 ;
- GitHub garde le fichier en cache **5 minutes** : après une publication, attends 5 minutes avant de redémarrer.

Le serveur installe **tout seul** la dernière version publiée du pack à chaque démarrage. Pour publier :

1. Sur GitHub : onglet **Actions** → workflow **« Publier les packs »** → **Run workflow** (branche par défaut, déjà sélectionnée).
   Il recompile le plugin (avec ses tests), fabrique `dist/leqg-server-pack.zip` (et le pack joueur
   `dist/LEQG-client.mrpack`) et les publie s'ils ont changé.
   *(Un développeur peut aussi lancer `scripts/build-pack.sh` puis committer `dist/`.)*
2. Attends **~5 minutes** (GitHub garde le fichier en cache 5 min).
3. Dans Jelastic : **Restart** du conteneur. Dans le journal : `Generic pack(s) are out of date. Re-applying...`.
4. **Vérifier que le serveur tourne avec le dernier pack** : dans le Web SSH, `rcon-cli "leqg diag"` (ou
   `rcon-cli "leqg info"`) affiche « Pack serveur : construit le JJ/MM/AAAA à HH:MM (heure de Zurich) depuis le
   commit abc1234 » ; la même date est dans `/data/leqg-pack.txt`, ligne « Pack construit le … »
   (`head -4 /data/leqg-pack.txt`).
   Compare-la avec la date du dernier commit du pack sur GitHub : dans le dossier `dist` de la branche par défaut, la
   ligne de `leqg-server-pack.zip` montre son dernier commit (« Pack serveur reconstruit … » ou « Publication des
   packs … ») et sa date. Le pack est construit juste avant ce commit : les deux dates sont proches. **Seule la date
   compte** : les deux numéros de commit sont **différents**, et c'est normal (la ligne du serveur donne
   le commit à partir duquel le pack a été construit, celui d'avant le commit qui l'a enregistré dans `dist`).
   - Date nettement plus ancienne : le serveur a encore l'ancien pack (cache de GitHub). Attends 5 minutes et
     redémarre de nouveau.
   - « avec des modifications non commitées » : le pack a été construit avec des fichiers qui ne sont pas sur GitHub.
     Il faut le reconstruire (étape 1).
   - « date de construction inconnue » : pack d'avant cette ligne ; « inconnu » : plugin installé à la main, sans pack.

Bon à savoir :
- L'image retire d'abord les fichiers de l'ancien pack (liste dans `/data/manifest.txt`) puis copie le nouveau.
  Le plugin garde toujours le **même nom** (`plugins/LEQG.jar`) : pas de doublon possible.
- Les **réglages du vocal et des tombes** viennent du pack : une modification faite à la main sur le serveur dans ces
  fichiers est remplacée à la prochaine mise à jour du pack. Pour un changement durable, modifier `server/pack/`.
- Les données de LEQG (`data.yml` : joueurs déjà venus, mutes, choix `/hud`) ne sont **jamais** touchées par une
  mise à jour. Les réglages du plugin (`plugins/LEQG/*.yml`) que tu n'as **jamais modifiés** suivent le plugin :
  au démarrage qui suit la mise à jour, chaque fichier dont le plugin apporte une nouvelle version est remplacé (la
  console écrit « chat.yml mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)… ») et l'ancien
  est gardé dans `plugins/LEQG/anciens/`.
- Un fichier **que tu as modifié** n'est jamais touché : si la mise à jour en apporte une autre version, la console
  et `leqg diag` affichent ⚠ « chat.yml : tu l'as modifié, donc le plugin n'y touche pas, mais il en apporte une
  version plus récente (modèle : plugins/LEQG/modeles/chat.yml) ». **Que faire d'un ⚠** : compare ton fichier avec
  le modèle, dans le Web SSH (avec le nom du fichier du ⚠) :
  ```
  diff /data/plugins/LEQG/chat.yml /data/plugins/LEQG/modeles/chat.yml
  ```
  Les lignes qui commencent par « < » sont celles de ton fichier, celles qui commencent par « > » celles de la
  nouvelle version (les lignes comme « 21c21 » ou « --- » disent seulement où). Tu peux aussi ouvrir les deux
  fichiers dans le gestionnaire de fichiers du tableau de bord (bouton **Config** du conteneur → dossier
  `/data/plugins/LEQG`). Pour adopter la nouvelle version, supprime ton fichier (ou remplace-le par le modèle), tape
  `rcon-cli "leqg reload"`, puis refais tes propres changements dans le nouveau fichier et retape
  `rcon-cli "leqg reload"` : le ⚠ disparaît. Détails : [guide de l'admin, § 5](ADMIN.md#5-les-fichiers-de-configuration).
- Forcer la réinstallation du pack : ajouter `FORCE_GENERIC_PACK_UPDATE=TRUE`, redémarrer, puis retirer la variable.
- **Changer de version de l'image** (rare) : bouton **Redeploy** du conteneur → nouveau tag → cocher
  **Keep volumes data** ([doc](https://www.virtuozzo.com/application-platform-docs/container-redeploy/)).
- **Simple Voice Chat** : la version du serveur (`MODRINTH_PROJECTS`) et celle du mod des joueurs
  (`client/modpack.json` → `dist/LEQG-client.mrpack`) doivent rester compatibles : on les change ensemble.

---

## 10. Dépannage

| Problème | Piste |
|---|---|
| Le conteneur s'arrête tout de suite | Journal : `Please accept the Minecraft EULA` → `EULA=TRUE`. `Failed to download` → GitHub ou Modrinth injoignable (voir plus bas). |
| Le serveur redémarre en boucle, journal : `Could not resolve user from Playerdb: Xxx` | Un pseudo de la variable `OPS` ou `WHITELIST` est mal écrit (ou playerdb.co est en panne). **Supprime ces variables** (les listes déjà enregistrées sont gardées) et utilise `rcon-cli op` / `/whitelist add` ([§ 6](#6-devenir-op-et-inscrire-les-joueurs-liste-blanche)). |
| Le serveur redémarre en boucle / est « tué » | Mémoire insuffisante : vérifie la **Scaling Limit** (48) ; `/leqg diag` affiche la mémoire. Ne pas mettre `MEMORY` plus haut que ~80 % de la limite. |
| « You are not whitelisted on this server! » | Pour toi : `rcon-cli op TonPseudo` dans le Web SSH. Pour un ami : `/whitelist add Pseudo` (op). Le pseudo doit être exact. |
| « Connection throttled! Please wait before reconnecting. » | Deux connexions à moins de 4 secondes depuis la même box (amis chez la même personne) : attendre 5 secondes et réessayer. |
| « Failed to verify username » | Le joueur n'utilise pas un compte Minecraft officiel (le serveur est en mode en ligne, normal). |
| Impossible de se connecter du tout | Bonne IP ? Serveur démarré (`Done` dans le journal) ? Teste avec `python3 scripts/ping-server.py IP`. Pare-feu (§ 5). |
| Le vocal ne marche pas (icône barrée) | Journal : `Voice chat server started at port 24454` présent ? UDP 24454 ouvert (§ 5) ? En jeu : `/voicechat test TonPseudo`. Message « Ta version du mod vocal n'est pas compatible avec celle du serveur » → réinstaller le pack joueur. |
| Ça rame | `/leqg diag` (TPS) puis `/spark tps` ou `/spark profiler` (outil intégré à Paper). Vérifie que la limite de cloudlets n'est pas atteinte (graphiques **Statistics** du conteneur). |
| GitHub en panne (ou dépôt devenu privé, branche renommée) : boucle avec `Failed to download …leqg-server-pack.zip` | Le dernier pack téléchargé est gardé dans le conteneur : remplace **temporairement** la valeur de `GENERIC_PACK` par `/data/packs/leqg-server-pack.zip` et redémarre (testé : le serveur démarre avec ce pack, sans Internet pour cette étape). Remets l'adresse GitHub quand tout est revenu. |
| Modrinth en panne au démarrage | **Supprime temporairement** la variable `MODRINTH_PROJECTS` (les plugins déjà installés restent), démarre, puis remets-la plus tard. ⚠️ Supprimer la variable, **pas** la laisser vide (une liste vide désinstalle les plugins). |
| La sauvegarde dit « ✘ La sauvegarde a échoué (tar, code …) » | Le plus souvent, disque plein : `df -h /data`. Libère de la place (dossiers `/data/avant-restauration-*` devenus inutiles, vieilles sauvegardes déjà téléchargées chez toi) puis relance `bash /data/leqg-sauvegarde.sh`. Rien n'est cassé : aucun fichier à moitié écrit n'est gardé et le jeu a continué. |
| Erreur de déploiement de l'image | L'image est basée sur Ubuntu 24.04, prise en charge par la plateforme depuis sa version 8.11.2 ([exigences](https://www.virtuozzo.com/application-platform-docs/container-image-requirements/)) : contacter le support Infomaniak si besoin. |

Fichiers utiles (Web SSH) : `/data/logs/latest.log` (journal), `/data/plugins/LEQG/diagnostics/` (rapports
`/leqg diag fichier`), `/data/leqg-pack.txt` (version du pack installé).

---

## 11. Estimation des coûts

Tarifs relevés le **27/11/2026** dans les données du configurateur de la
[page Jelastic Cloud d'Infomaniak](https://www.infomaniak.com/fr/jelastic) (CHF **hors TVA**, à l'heure).
**À vérifier** dans ton tableau de bord : **Balance → Quotas & Pricing**
([Pricing FAQ](https://www.virtuozzo.com/application-platform-docs/pricing-faq/)).

| Élément | Prix |
|---|---|
| Cloudlet **réservé** (prix dégressif selon le nombre réservé) | 1–3 : 0,003256 · 4–8 : 0,002541 · 9–12 : 0,002167 · 13–16 : 0,002024 · **17–64 : 0,001881** · 65–128 : 0,001672 CHF/h |
| Cloudlet **dynamique** (au-delà des réservés) | plus cher, non affiché par le configurateur : voir *Quotas & Pricing* |
| IPv4 publique | 0,00539 CHF/h (≈ 3,93 CHF/mois), **facturée même environnement arrêté** |
| Disque | 20 Go inclus, puis ≈ 0,00011 CHF/Go/h (≈ 0,08 CHF par Go et par mois) |
| Trafic | 2,8 Go/h inclus ([FAQ 2262](https://faq.infomaniak.com/2262)) : largement assez |

Règles de facturation ([Charged Resources](https://www.virtuozzo.com/application-platform-docs/chargeable-resources/)) :
chaque heure, on paie le **pic de RAM** ou la **moyenne de CPU** (le plus grand des deux, pas la somme) ; la RAM
du cache disque n'est pas comptée ; les cloudlets réservés sont payés même s'ils ne servent pas.

Avec la configuration conseillée (**40 réservés** → tranche 17–64) :

| Situation | Calcul | Coût |
|---|---|---|
| Une heure allumé | 40 × 0,001881 + 0,00539 | **≈ 0,08 CHF** |
| Une soirée de 4 h | 4 × 0,0806 | **≈ 0,32 CHF** |
| Un jour éteint | 24 × 0,00539 (IP) | ≈ 0,13 CHF |
| **(a) Un mois « 4 soirs × 4 h par semaine »** (16 h × 52 / 12 ≈ 70 h) | 70 × 0,0752 + 3,93 (IP) | **≈ 9,20 CHF** |
| (a) en comptant large (allumé ¼ h avant, heures entamées, pics « dynamiques ») ≈ 85 h | 85 × 0,0752 + 3,93 + ≈ 0,5 | ≈ 10,80 CHF |
| **(b) Un mois allumé 24 h/24** | 730 × 0,0806 | **≈ 59 CHF** |
| Variante `MEMORY=3G` (32 réservés), ~70 h | 70 × 0,0602 + 3,93 | ≈ 8,15 CHF |

En soirées (4 soirs de 4 h par semaine) : **environ 9 à 11 CHF par mois** (hors TVA). Une recharge de **20 CHF**
couvre environ deux mois ;
active une alerte ou la recharge automatique pour ne jamais tomber à zéro : crédit épuisé, la plateforme arrête
l'environnement (et peut le supprimer s'il reste longtemps impayé, avec le monde dedans).

(Le chiffre souvent cité de **~0,0033 CHF/h par cloudlet** correspond à la tranche 1–3 cloudlets : avec 40 cloudlets,
le prix unitaire tombe à 0,001881.) La TVA s'ajoute selon ton pays. L'**essai gratuit de 14 jours** permet de
découvrir le tableau de bord, mais pas de faire tourner ce serveur (pas de Docker ni d'IP publique, 1 Go de RAM).

---

## 12. Alternative : n'importe quel VPS avec Docker

Tout est prêt pour un VPS classique (Infomaniak Public Cloud, Hetzner, Scaleway, OVH…) :

1. Un VPS Linux avec **8 Go de RAM** et 2 à 4 cœurs (ou 6 Go avec `MEMORY=3G`), Docker installé
   ([docs.docker.com/engine/install](https://docs.docker.com/engine/install/)).
2. Récupérer le dépôt et lancer :
   ```
   git clone https://github.com/Agentleo23/serveur-minecraft-leqg.git
   cd serveur-minecraft-leqg/server
   docker compose up -d     # démarrer
   docker compose logs -f   # suivre le démarrage (Ctrl+C pour quitter)
   docker exec -i leqg-minecraft rcon-cli op TonPseudo    # une fois « Done » affiché (§ 6)
   ```
   Puis, en jeu, `/whitelist add Pseudo` pour chaque ami (§ 6).
3. Ouvrir les ports du VPS : 25565/TCP et 24454/UDP (ex. `ufw allow 25565/tcp && ufw allow 24454/udp`, et dans le
   pare-feu de l'hébergeur s'il en a un).
4. Console : `docker exec -i leqg-minecraft rcon-cli` · arrêt propre : `docker compose stop` · mise à jour du pack :
   `docker compose restart` · sauvegarde : `docker exec leqg-minecraft bash /data/leqg-sauvegarde.sh` (archives dans
   `server/data/sauvegardes/`) · restauration : `docker exec leqg-minecraft bash /data/leqg-restauration.sh`.

> ⚠️ Chez la plupart des hébergeurs, un VPS **éteint reste facturé** (ses ressources restent réservées) : pour ne plus
> payer entre deux périodes de jeu, il faut faire une sauvegarde (ou un *snapshot*) puis **supprimer** le VPS.
> C'est l'avantage de Jelastic : l'arrêt suffit.

---

## 13. Pour aller plus loin

- **Sans IP publique (économie ≈ 3,93 CHF/mois, déconseillé pour débuter)** : Jelastic propose des **Endpoints**
  (Settings → Endpoints) qui redirigent un port TCP ou UDP du conteneur via le répartiteur partagé
  ([doc](https://www.virtuozzo.com/application-platform-docs/endpoints/)). Mais le port public est attribué au hasard :
  les joueurs devraient taper `adresse:port`, et le vocal demanderait de régler `voice_host=adresse:port` dans
  `server/pack/plugins/voicechat/voicechat-server.properties`. **Non testé ici.**
- **Pack joueur avec le serveur déjà ajouté** : remplir `server.address` dans [`client/modpack.json`](../client/modpack.json)
  puis relancer `python3 scripts/build-mrpack.py` : le pack ajoute « LEQG » dans la liste Multijoueur.
  (L'adresse devient alors visible dans le dépôt public.)
- **Graine du monde** : variable `SEED` à mettre **avant** le tout premier démarrage.

---

## Annexe A — Ce que contient le dépôt (partie déploiement)

| Fichier | Rôle |
|---|---|
| `server/leqg.env` | Les variables du conteneur (source unique pour Jelastic et Docker Compose). |
| `server/docker-compose.yml` | Lancement sur un VPS / un PC avec Docker. |
| `server/pack/` | Contenu fixe du pack serveur : icône, réglages Simple Voice Chat (port 24454, voix 25 blocs, chuchotement 4 blocs, groupes, **pas d'enregistrement**, messages en français), GravesX (messages en français, **tombes sans expiration** car le serveur est souvent éteint, pas de recette de jeton de tombe, une seconde tombe au même endroit se pose juste au-dessus de la première (ou à côté, faute de place), la tombe d'un noyé remonte à la surface), scripts `leqg-sauvegarde.sh` et `leqg-restauration.sh` (§ 8). Le pack contient aussi les réglages de squaremap (carte web) et de Chunky (pré-génération), sans effet ici : ce chemin n'installe pas ces deux plugins. |
| `dist/leqg-server-pack.zip` | Le pack serveur publié (téléchargé par `GENERIC_PACK`). |
| `dist/LEQG-client.mrpack` | Le pack joueur (Minecraft 26.3 + Fabric Loader + Simple Voice Chat). |
| `scripts/build.sh` | Compile le plugin (Maven, Java 25). |
| `scripts/build-pack.sh` | Compile + fabrique `dist/leqg-server-pack.zip` (mêmes sources → même contenu ; seule la ligne « Pack construit le … » de `leqg-pack.txt`, avec la date et le commit, change) et vérifie que le zip correspond à la liste d'empreintes de son `leqg-pack.txt`. |
| `scripts/compare-packs.py` | Compare deux packs serveur sans leur date de construction : fichiers, noms et droits, après avoir vérifié chaque zip contre son `leqg-pack.txt` (utilisé par la CI et par « Publier les packs », qui garde le pack publié s'il ne diffère que par sa date). |
| `scripts/build-mrpack.py` | Fabrique et vérifie `dist/LEQG-client.mrpack` (empreintes SHA-1/SHA-512 contrôlées). |
| `scripts/check-config.py` | Vérifie la cohérence de tout ce qui précède (lancé par la CI). |
| `scripts/ping-server.py` | Teste qu'un serveur répond (comme la liste des serveurs du jeu). |
| `scripts/make-icon.py` | Regénère l'icône du serveur. |
| `.github/workflows/build.yml` | CI : compile, teste, fabrique les packs à chaque push / pull request. |
| `.github/workflows/publish-packs.yml` | Publication manuelle des packs dans `dist/` (§ 9). |

## Annexe B — Ce qui a été testé avant de t'envoyer ce guide

Ces essais ont été faits avec l'ancienne édition « La Brume » (plugin LEQG 1.0.0) ; ils n'ont pas été refaits pour
LEQG — Survie.

Sur une machine de test, avec **la même image** (`itzg/minecraft-server:2026.11.1-java25`), le même `leqg.env` et
le même `docker-compose.yml` (ports du conteneur 25565/TCP et 24454/UDP publiés comme sur un hébergeur, limite
mémoire de 6 Go comme 48 cloudlets), avec le pack serveur de l'époque :
- **premier démarrage sur un `/data` vide en ≈ 80 s** : Paper 26.3 build 263, Simple Voice Chat `bukkit-2.6.27` et
  GravesX `2026.4.9.3` téléchargés, pack LEQG appliqué, tous les modules LEQG actifs
  (`/leqg diag` : « Tout est en ordre ✔ »), vocal démarré sur 24454/UDP, accents corrects dans le journal ;
- `server.properties` produit : `spawn-protection=0`, `difficulty=normal`, `view-distance=8`,
  `simulation-distance=6`, `max-players=10`, `online-mode=true`, `white-list=true`, `enforce-whitelist=true`,
  `broadcast-rcon-to-ops=false` (les ops ne voient pas les commandes des sauvegardes),
  MOTD sur deux lignes avec accents et icône (requête de statut identique à celle de la liste des serveurs du jeu) ;
  règles du jeu `pvp` et `allow_entering_nether_using_portals` à `true` ;
- avec des joueurs de test : un inconnu est refusé par la liste blanche ; un op non inscrit entre ; un joueur ajouté
  par `whitelist add` entre sans redémarrage ; un joueur **non op** peut utiliser ce qui se trouve à côté du
  point d'apparition (et, contre-épreuve, **n'y arrive pas** avec `SPAWN_PROTECTION=16`) ;
- `OPS` / `WHITELIST` : appliqués, mais revérifiés en ligne à chaque démarrage ; **un pseudo inexistant → le
  serveur ne démarre plus** (d'où le § 6) ; adresse du pack introuvable → ne démarre plus non plus ; repli
  `GENERIC_PACK=/data/packs/leqg-server-pack.zip` → démarre ;
- redémarrages (pack inchangé → rien n'est réappliqué, monde et données LEQG conservés), `rcon-cli` (aussi en root
  sans mot de passe à fournir), arrêt propre (`exit 0`, mondes sauvegardés) ; **sauvegarde puis restauration** (le
  monde et les données LEQG reviennent à l'état sauvegardé, le conteneur redémarre tout seul, fichiers rendus au
  compte du serveur), y compris quand la sauvegarde automatique de Paper réécrit le monde pendant l'archive (monde
  de 1 Go) et quand celle de LEQG tombe au milieu d'une restauration ; sauvegarde coupée en route (aucun fichier à
  moitié écrit n'est gardé, le jeu continue) ou lancée deux fois en même temps (la deuxième est refusée) ;
- **mémoire du conteneur** (`MEMORY=4G`) : 4,87 Go au repos ; 4,66 → 4,86 Go pendant 2 min 30 avec 6 joueurs
  dont 4 qui génèrent du terrain loin les uns des autres (pic 5,0 Go, Java 2,3 Go utilisés sur 4, 20 TPS).
Les essais précédents ont aussi vérifié les mises à jour du pack (pack modifié → réappliqué ; fichier retiré du
pack → supprimé du serveur), les messages du vocal et des tombes en français et les tombes qui ne disparaissent
jamais.
**Non testé** (impossible hors d'Infomaniak) : les écrans exacts du tableau de bord Jelastic, le Web SSH de
Jelastic, le pare-feu Jelastic, les Endpoints, la consommation exacte mesurée par Jelastic, et le vocal réel avec de
vrais clients.

## Sources

- Image Docker `itzg/minecraft-server` : [Paper](https://docker-minecraft-server.readthedocs.io/en/latest/types-and-platforms/server-types/paper/),
  [Modrinth](https://docker-minecraft-server.readthedocs.io/en/latest/mods-and-plugins/modrinth/),
  [packs génériques](https://docker-minecraft-server.readthedocs.io/en/latest/mods-and-plugins/),
  [options Java](https://docker-minecraft-server.readthedocs.io/en/latest/configuration/jvm-options/),
  [server.properties](https://docker-minecraft-server.readthedocs.io/en/latest/configuration/server-properties/),
  [options diverses](https://docker-minecraft-server.readthedocs.io/en/latest/configuration/misc-options/),
  [commandes / rcon-cli](https://docker-minecraft-server.readthedocs.io/en/latest/sending-commands/commands/),
  et les scripts de l'image 2026.11.1 eux-mêmes (`/image/scripts/start-*`), lus pour vérifier les noms exacts.
- Plateforme Jelastic / Virtuozzo : [modèle de prix](https://www.virtuozzo.com/application-platform-docs/pricing-model/),
  [ressources facturées](https://www.virtuozzo.com/application-platform-docs/chargeable-resources/),
  [Pricing FAQ](https://www.virtuozzo.com/application-platform-docs/pricing-faq/),
  [conteneurs Docker](https://www.virtuozzo.com/application-platform-docs/custom-containers-deployment/),
  [variables](https://www.virtuozzo.com/application-platform-docs/docker-variables/),
  [volumes](https://www.virtuozzo.com/application-platform-docs/docker-volumes/),
  [ports](https://www.virtuozzo.com/application-platform-docs/docker-ports/),
  [IP publique](https://www.virtuozzo.com/application-platform-docs/public-ip/),
  [pare-feu](https://www.virtuozzo.com/application-platform-docs/container-firewall/),
  [endpoints](https://www.virtuozzo.com/application-platform-docs/endpoints/),
  [redeploy](https://www.virtuozzo.com/application-platform-docs/container-redeploy/),
  [clonage](https://www.virtuozzo.com/application-platform-docs/clone-environment/),
  [Web SSH](https://www.virtuozzo.com/application-platform-docs/web-ssh-client/),
  [exigences des images](https://www.virtuozzo.com/application-platform-docs/container-image-requirements/).
- Infomaniak : [Jelastic Cloud (prix, essai)](https://www.infomaniak.com/fr/jelastic),
  [ressources selon le type de compte](https://faq.infomaniak.com/2262),
  [recharger les crédits](https://www.infomaniak.com/fr/support/faq/1368/recharger-automatiquement-les-credits-jelastic-cloud).
- Versions : API Modrinth (Simple Voice Chat, GravesX), [meta.fabricmc.net](https://meta.fabricmc.net/v2/versions/loader/26.3) (Fabric Loader).
