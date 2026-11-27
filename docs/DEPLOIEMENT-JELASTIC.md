# 🚀 Déployer le serveur LEQG « La Brume » sur Infomaniak Jelastic Cloud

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
| Qu'est-ce que je dois acheter ? | **Des crédits Jelastic Cloud chez Infomaniak** (paiement à l'usage). L'essai gratuit de 14 jours **ne suffit pas** : il n'autorise ni les images Docker, ni les IP publiques, et se limite à 1 Go de RAM ([FAQ Infomaniak](https://faq.infomaniak.com/2262)). |
| Combien ça coûte ? | ≈ **0,08 CHF par heure allumé** + ≈ **3,90 CHF par mois** pour l'adresse IP (facturée même éteint). Exemple : 70 h de jeu par mois ≈ **9 à 10 CHF/mois** hors TVA. Détails au [§ 11](#11-estimation-des-coûts). |
| Quels ports ? | **25565/TCP** (le jeu) et **24454/UDP** (le vocal). |
| Où sont les réglages ? | [`server/leqg.env`](../server/leqg.env) : LA liste des variables à recopier. |
| Comment économiser ? | **Arrêter l'environnement entre les sessions** (bouton « Stop »). Seuls le disque au-delà de 20 Go et l'IP restent facturés. |
| Les joueurs installent quoi ? | Le pack [`dist/LEQG-client.mrpack`](../dist/LEQG-client.mrpack) (Minecraft 26.3 + Fabric + Simple Voice Chat) : voir le [guide du joueur](GUIDE-JOUEUR.md). |

---

## 1. Comment ça marche

```
 GitHub (ce dépôt)                         Infomaniak Jelastic
 ─────────────────                         ─────────────────────────────────────────────
 dist/leqg-server-pack.zip ──téléchargé──► Conteneur Docker itzg/minecraft-server:2026.11.1-java25
   • plugins/LEQG.jar                        au démarrage :
   • réglages vocal + tombes                  1. télécharge Paper 26.3 (build 263)
   • icône du serveur                         2. installe le pack LEQG s'il a changé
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
| **Reserved Cloudlets** (réservés) | **40** (= 5 Go, 16 GHz) | Java réserve 4 Go dès le démarrage (`MEMORY=4G`) ; le conteneur entier consomme ≈ 4,6 à 4,8 Go (mesuré en test). Les cloudlets réservés sont moins chers que les dynamiques et facturés même inutilisés : on réserve donc ce qui sert tout le temps. |
| **Scaling Limit** (limite) | **48** (= 6 Go) | Marge de sécurité pour les pics (beaucoup de chunks chargés). Au-delà de 40, les cloudlets sont « dynamiques » : payés seulement s'ils servent. **Ne descends pas sous 40** : si le conteneur manque de mémoire, le serveur est tué net. |

> 🧮 Pour économiser un peu : `MEMORY=3G` (au lieu de 4G) avec 32 réservés / limite 40. Confortable pour 5 joueurs,
> un peu juste pour 8. Gain ≈ 1 CHF par mois (§ 11) : à toi de voir.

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
| `MOTD` | `§3≈ §b§lLEQG§r §8• §d§lLa Brume§r §3≈\n§7Le Cœur de Valbrume attend ses Éveillés…` |
| `DIFFICULTY` | `normal` |
| `MODE` | `survival` |
| `VIEW_DISTANCE` | `8` |
| `SIMULATION_DISTANCE` | `6` |
| `MAX_PLAYERS` | `10` |
| `SPAWN_PROTECTION` | `0` |
| `ENABLE_WHITELIST` | `TRUE` |
| `OPS` | **ton pseudo** (plusieurs : `Pseudo1,Pseudo2`, sans espace) — facultatif |
| `WHITELIST` | **les pseudos des joueurs**, séparés par des virgules, sans espace — facultatif (sinon `/whitelist add` en jeu) |
| `OPEN_INBOUND_PORTS` | `25565,24454` |
| `JELASTIC_EXPOSE` | `0` |

> ⚠️ **Certaines variables seront sans doute déjà là** : Jelastic reprend normalement celles déclarées par l'image
> (`TYPE=VANILLA`, `VERSION=LATEST`, `EULA` vide, `PATH`, `JAVA_HOME`, `UID`, `GID`, `LANG`…). Dans ce cas,
> **modifie** `TYPE`, `VERSION` et `EULA` (double-clic) au lieu d'en créer une deuxième, et **ne touche pas** aux
> autres (`PATH`, `JAVA_HOME`…).

Ce que font les moins évidentes :
- `GENERIC_PACK` : le pack LEQG (plugin + réglages du vocal et des tombes + icône), re-vérifié à chaque démarrage.
- `MODRINTH_PROJECTS` : télécharge Simple Voice Chat et GravesX **dans ces versions précises** ; `…_VERSION_TYPE=beta`
  est nécessaire car Simple Voice Chat 2.6.27 est publiée en « bêta » sur Modrinth.
- `OPS` / `WHITELIST` : appliqués à chaque démarrage (ils **ajoutent** des joueurs, ils n'en retirent jamais).
- `OPEN_INBOUND_PORTS` / `JELASTIC_EXPOSE` : propres à Jelastic (pare-feu et redirection web), ignorés ailleurs.

### 3.7 Volume `/data`
Dans **Volumes**, vérifie que `/data` est présent (Jelastic le crée automatiquement d'après l'image). C'est là que
vivent le monde et les données : il est conservé lors des arrêts, redémarrages et mises à jour.

### 3.8 Créer
Donne un nom à l'environnement (ex. `leqg`) puis **Create**. Patiente quelques minutes.

---

## 4. Premier démarrage : vérifier que tout va bien

Le premier démarrage prend **2 à 4 minutes** (téléchargements + création du monde + construction du Sanctuaire).

1. **Le journal** : bouton **Log** du conteneur (ou **Web SSH** puis `tail -f /data/logs/latest.log`, quitter avec
   Ctrl+C). Tu dois voir, dans l'ordre :
   - `[init] Generic pack(s) are out of date. Re-applying...` puis `Applying generic pack ...` → pack LEQG installé ;
   - `Downloaded /data/plugins/voicechat-bukkit-2.6.27.jar` et `…/GravesX-2026.4.9.3.jar` ;
   - `[LEQG] LEQG prêt — chapitre 1…` ;
   - `Done (…s)! For help, type "help"` → **le serveur est prêt** ;
   - `[voicechat] Voice chat server started at port 24454` → **le vocal est prêt**.
2. **L'adresse IP** : déplie le conteneur dans le tableau de bord, l'IPv4 publique y est affichée (bouton copier).
3. **Test depuis chez toi** : dans Minecraft → Multijoueur → Ajouter un serveur → l'IP. Tu dois voir le message
   « ≈ LEQG • La Brume ≈ » et l'icône. (Ou, si tu as Python : `python3 scripts/ping-server.py TON_IP`.)
4. **Diagnostic complet** : une fois connecté en op, tape `/leqg diag` (TPS, mémoire, plugins, Sanctuaire…).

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

## 6. Se connecter, devenir op, gérer la liste blanche

- **Les joueurs** ajoutent le serveur avec l'**IP publique** (port 25565 par défaut, rien à préciser).
- **Devenir op** : le plus simple est la variable `OPS` (§ 3.6) avant le premier démarrage. Sinon : **Web SSH** du
  conteneur puis :
  ```
  rcon-cli op TonPseudo
  ```
- **Ajouter un joueur** : en jeu (op) `/whitelist add Pseudo` (immédiat, sans redémarrer), ou bien l'ajouter à la
  variable `WHITELIST` (pris en compte au prochain démarrage). Retirer : `/whitelist remove Pseudo`.
- **Console du serveur** (Web SSH) : `rcon-cli` tout seul ouvre une console interactive (quitter : Ctrl+D), ou
  `rcon-cli "leqg info"` pour **une** commande (une seule commande par appel). Les commandes d'admin LEQG :
  `/leqg aide`.

---

## 7. Arrêter et redémarrer pour économiser

| Action | Comment | Ce qui est facturé ensuite |
|---|---|---|
| **Arrêter** après la session | Bouton **Stop** de l'environnement | Plus de RAM, CPU ni trafic. **Restent facturés : le disque (au-delà des 20 Go inclus) et l'IP publique** ([Pricing FAQ](https://www.virtuozzo.com/application-platform-docs/pricing-faq/)). |
| **Redémarrer** avant la session | Bouton **Start** | Tout repart (≈ 1 à 2 min) avec le même monde et la même IP. |
| **Redémarrer** pour une mise à jour | Bouton **Restart** du conteneur | Idem (le pack est re-vérifié). |

- À l'arrêt, l'image envoie proprement la commande `stop` au serveur (sauvegarde du monde, des tombes et des données
  LEQG). Par précaution, tu peux taper `/save-all` en jeu juste avant de cliquer sur Stop.
- **Ne supprime pas l'environnement** : supprimer = perdre le monde (fais une sauvegarde avant, § 8).
- **Garde l'IP** : si tu la détaches puis en remets une, l'adresse change et il faut la redonner aux joueurs.
- Peur d'oublier d'éteindre ? Allumé 24 h/24, le serveur coûte ≈ 1,9 CHF par jour. Si le Marketplace de ton tableau
  de bord propose un add-on de type « Env Start/Stop Scheduler » (arrêt programmé), tu peux programmer un arrêt
  chaque nuit (non testé ici : disponibilité à vérifier chez Infomaniak).

---

## 8. Sauvegardes

Ce qui est sauvegardé, dans `/data` : `world/` (le monde ; en 26.3, le Nether et l'End sont dans
`world/dimensions/`), `plugins/LEQG/` (la partie : chapitre, Lueurs, chunks libérés…), `plugins/GravesX/data/`
(les tombes), `whitelist.json`, `ops.json` et les bannissements. Deux petits scripts du pack s'occupent de tout.

**Faire une sauvegarde** (serveur allumé ou éteint), dans le **Web SSH** du conteneur :
```
bash /data/leqg-sauvegarde.sh
```
Le script suspend l'écriture du monde le temps de l'archive (le jeu continue), crée
`/data/sauvegardes/sauvegarde-AAAA-MM-JJ_HHhMM.tar.gz`, annonce « Sauvegarde du monde terminée ✔ » en jeu et ne garde
que les 3 plus récentes sur le serveur. **Télécharge-la chez toi** de temps en temps : gestionnaire de fichiers du
tableau de bord (bouton **Config** du conteneur → dossier `/data/sauvegardes` ; l'option de téléchargement peut se
trouver dans le menu du fichier). Bonne habitude : une sauvegarde à la fin de chaque soirée, avant d'arrêter.

**Restaurer une sauvegarde** (revenir en arrière après un gros problème), dans le **Web SSH** :
```
bash /data/leqg-restauration.sh
```
Sans rien de plus, il reprend la sauvegarde la plus récente de `/data/sauvegardes/` ; pour une autre archive (par
exemple une que tu as renvoyée sur le serveur) : `bash /data/leqg-restauration.sh /data/sauvegardes/le-fichier.tar.gz`.
Le script vérifie l'archive (il refuse tout fichier qui n'est pas une sauvegarde LEQG, sans rien toucher), met le
monde actuel **de côté** dans `/data/avant-restauration-<date>/` (rien n'est effacé), installe la sauvegarde puis
**arrête net** le serveur pour qu'il n'écrase pas ce qui vient d'être restauré. La connexion Web SSH se coupe alors :
c'est normal. Le conteneur redémarre ensuite ; **s'il ne redémarre pas tout seul au bout d'une minute, clique sur
Restart**. Quand tout va bien, supprime le dossier mis de côté : `rm -rf /data/avant-restauration-*`.

> ℹ️ Toujours lancer ces scripts avec `bash …` : l'image ne conserve pas le droit d'exécution des fichiers du pack.

**Copie complète de l'environnement** (avant une manipulation risquée) : bouton **Clone Environment** → Jelastic
duplique tout ([doc](https://www.virtuozzo.com/application-platform-docs/clone-environment/)). Arrête ensuite le clone :
son disque (et son IP s'il en a une) reste **facturé** tant qu'il existe, donc supprime-le quand il ne sert plus.

---

## 9. Mettre à jour le plugin LEQG (ou ses réglages)

Le serveur installe **tout seul** la dernière version publiée du pack à chaque démarrage. Pour publier :

1. Sur GitHub : onglet **Actions** → workflow **« Publier les packs »** → **Run workflow** (branche par défaut, déjà sélectionnée).
   Il recompile le plugin (avec ses tests), fabrique `dist/leqg-server-pack.zip` et le publie s'il a changé.
   *(Un développeur peut aussi lancer `scripts/build-pack.sh` puis committer `dist/`.)*
2. Attends **~5 minutes** (GitHub garde le fichier en cache 5 min).
3. Dans Jelastic : **Restart** du conteneur. Dans le journal : `Generic pack(s) are out of date. Re-applying...`.
4. Vérifier la version installée (Web SSH) : `cat /data/leqg-pack.txt` (version du plugin + empreintes).

Bon à savoir :
- L'image retire d'abord les fichiers de l'ancien pack (liste dans `/data/manifest.txt`) puis copie le nouveau.
  Le plugin garde toujours le **même nom** (`plugins/LEQG.jar`) : pas de doublon possible.
- Les **réglages du vocal et des tombes** viennent du pack : une modification faite à la main sur le serveur dans ces
  fichiers est remplacée à la prochaine mise à jour du pack. Pour un changement durable, modifier `server/pack/`.
- Les réglages du plugin LEQG (`plugins/LEQG/*.yml`) et la partie (`data.yml`) ne sont **jamais** touchés par le pack.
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
| Le serveur redémarre en boucle / est « tué » | Mémoire insuffisante : vérifie la **Scaling Limit** (48) ; `/leqg diag` affiche la mémoire. Ne pas mettre `MEMORY` plus haut que ~80 % de la limite. |
| « You are not whitelisted on this server! » | `/whitelist add Pseudo` (op) ou la variable `WHITELIST`. |
| « Failed to verify username » | Le joueur n'utilise pas un compte Minecraft officiel (le serveur est en mode en ligne, normal). |
| Impossible de se connecter du tout | Bonne IP ? Serveur démarré (`Done` dans le journal) ? Teste avec `python3 scripts/ping-server.py IP`. Pare-feu (§ 5). |
| Le vocal ne marche pas (icône barrée) | Journal : `Voice chat server started at port 24454` présent ? UDP 24454 ouvert (§ 5) ? En jeu : `/voicechat test TonPseudo`. Message « version du mod vocal pas compatible » → réinstaller le pack joueur. |
| Ça rame | `/leqg diag` (TPS) puis `/spark tps` ou `/spark profiler` (outil intégré à Paper). Vérifie que la limite de cloudlets n'est pas atteinte (graphiques **Statistics** du conteneur). |
| GitHub ou Modrinth en panne au démarrage | Le serveur peut quand même démarrer avec ce qui est déjà installé : **supprime temporairement** la variable `GENERIC_PACK` (ou `MODRINTH_PROJECTS`), démarre, puis remets-la plus tard. ⚠️ Supprimer la variable, **pas** la laisser vide (une liste `MODRINTH_PROJECTS` vide désinstalle les plugins). |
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
| **Un mois « 4 soirs × 4 h par semaine » (~70 h)** | 70 × 0,0752 + 3,93 (IP) | **≈ 9,20 CHF** |
| Un mois allumé 24 h/24 | 730 × 0,0806 | ≈ 59 CHF |
| Variante `MEMORY=3G` (32 réservés), ~70 h | 70 × 0,0602 + 3,93 | ≈ 8,15 CHF |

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
   nano leqg.env            # compléter OPS et WHITELIST (enlever le « # »)
   docker compose up -d     # démarrer
   docker compose logs -f   # suivre le démarrage (Ctrl+C pour quitter)
   ```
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

- **Sans IP publique (économie ≈ 3,90 CHF/mois, déconseillé pour débuter)** : Jelastic propose des **Endpoints**
  (Settings → Endpoints) qui redirigent un port TCP ou UDP du conteneur via le répartiteur partagé
  ([doc](https://www.virtuozzo.com/application-platform-docs/endpoints/)). Mais le port public est attribué au hasard :
  les joueurs devraient taper `adresse:port`, et le vocal demanderait de régler `voice_host=adresse:port` dans
  `server/pack/plugins/voicechat/voicechat-server.properties`. **Non testé ici.**
- **Pack joueur avec le serveur déjà ajouté** : remplir `server.address` dans [`client/modpack.json`](../client/modpack.json)
  puis relancer `python3 scripts/build-mrpack.py` : le pack ajoute « LEQG — La Brume » dans la liste Multijoueur.
  (L'adresse devient alors visible dans le dépôt public.)
- **Graine du monde** : variable `SEED` à mettre **avant** le tout premier démarrage.

---

## Annexe A — Ce que contient le dépôt (partie déploiement)

| Fichier | Rôle |
|---|---|
| `server/leqg.env` | Les variables du conteneur (source unique pour Jelastic et Docker Compose). |
| `server/docker-compose.yml` | Lancement sur un VPS / un PC avec Docker. |
| `server/pack/` | Contenu fixe du pack serveur : icône, réglages Simple Voice Chat (port 24454, voix 48 blocs, chuchotement 16 blocs, groupes, **pas d'enregistrement**, messages en français), GravesX (messages en français, **tombes sans expiration** car le serveur est souvent éteint), scripts `leqg-sauvegarde.sh` et `leqg-restauration.sh` (§ 8). |
| `dist/leqg-server-pack.zip` | Le pack serveur publié (téléchargé par `GENERIC_PACK`). |
| `dist/LEQG-client.mrpack` | Le pack joueur (Minecraft 26.3 + Fabric Loader + Simple Voice Chat). |
| `scripts/build.sh` | Compile le plugin (Maven, Java 25). |
| `scripts/build-pack.sh` | Compile + fabrique `dist/leqg-server-pack.zip` (reproductible). |
| `scripts/build-mrpack.py` | Fabrique et vérifie `dist/LEQG-client.mrpack` (empreintes SHA-1/SHA-512 contrôlées). |
| `scripts/check-config.py` | Vérifie la cohérence de tout ce qui précède (lancé par la CI). |
| `scripts/ping-server.py` | Teste qu'un serveur répond (comme la liste des serveurs du jeu). |
| `scripts/make-icon.py` | Regénère l'icône du serveur. |
| `.github/workflows/build.yml` | CI : compile, teste, fabrique les packs à chaque push / pull request. |
| `.github/workflows/publish-packs.yml` | Publication manuelle des packs dans `dist/` (§ 9). |

## Annexe B — Ce qui a été testé avant de t'envoyer ce guide

Sur une machine de test, avec **la même image** (`itzg/minecraft-server:2026.11.1-java25`), le même `leqg.env` et
le même `docker-compose.yml` : téléchargement de Paper 26.3 build 263, de Simple Voice Chat `bukkit-2.6.27` et de
GravesX `2026.4.9.3` ; installation et **mises à jour** du pack (depuis un fichier et depuis une URL : pack inchangé →
rien n'est réappliqué ; pack modifié → réappliqué ; fichier retiré du pack → supprimé du serveur ; monde, liste
blanche et données LEQG conservés) ; MOTD sur deux lignes avec accents et icône (requête de statut identique à celle de la liste des serveurs du jeu) ; vocal démarré sur
24454/UDP ; liste blanche appliquée (refus puis acceptation d'un joueur) ; messages du vocal et des tombes en
français ; tombes « Pour toujours » ; `OPS` et `WHITELIST` appliqués au démarrage ; `rcon-cli` ; arrêt propre
(`exit 0`, monde sauvegardé) ; **sauvegarde puis restauration** (la partie revient à l'état sauvegardé, le conteneur
redémarre tout seul, une archive invalide est refusée sans rien toucher). Mémoire mesurée :
≈ 4,6 Go pour le conteneur au repos avec `MEMORY=4G`.
**Non testé** (impossible hors d'Infomaniak) : les écrans exacts du tableau de bord Jelastic, le pare-feu Jelastic,
les Endpoints, et le vocal réel avec de vrais clients.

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
