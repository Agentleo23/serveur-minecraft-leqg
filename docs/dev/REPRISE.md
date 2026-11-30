# REPRISE — à lire en premier dans une nouvelle session

> **Mise à jour du 30/11/2026 (nuit)** : la 2.3.0 est **publiée** (journal de `CLAUDE.md`). La suite est dans le
> journal de `CLAUDE.md` : 2.3.1 (skins + version, branche `leqg25/skins` dans `wip/leqg-2.3.0-en-cours.bundle`), puis
> demander l'accord du propriétaire pour le loup-garou en temps réel (`docs/dev/LOUP-GAROU.md`, 2.4.0). Le reste de ce
> fichier décrit l'état d'avant la publication.


La session précédente s'est arrêtée parce que la limite hebdomadaire du compte a été atteinte (réinitialisation
annoncée : 2 décembre, 3 h UTC). Ce fichier donne **tout le contexte** pour continuer exactement où elle s'est arrêtée.
Lis aussi `CLAUDE.md` (règles, pièges, journal) : il reste la référence.

## 1. Le propriétaire et comment lui parler

- Français, pas développeur, écrit vite depuis son téléphone (dictée vocale : mots parfois déformés, ex. « Lucky »
  = LEQG, « MyTrator » = Minestrator). Réponds **en français, simplement, avec des étapes numérotées**, préviens-le
  quand c'est fini. Ne lui donne jamais de commande git ou de terminal.
- Il veut que tout marche du premier coup (« teste tout »), mais aussi que ça avance vite. Il a demandé d'être
  **plus économe** (il est passé d'un effort « max » à « extra ») : peu d'agents en parallèle, pas de dorures.
- Il installe lui-même sur Minestrator : arrêter le serveur (attendre l'arrêt complet), remplacer
  `plugins/LEQG.jar` et `leqg-pack.txt` (pris dans `dist/leqg-server-pack.zip` décompressé sur son PC), démarrer,
  `leqg diag` → « Tout est en ordre ✔ ». Pour prévenir ses amis : `leqg redemarrer 5m mise à jour`.
- Page de présentation pour ses amis : <https://claude.ai/artifact/MytyYWJGUxznMU47JW6BDa> (source :
  `docs/presentation/page-amis.html` ; la republier avec l'outil Artifact, paramètre `url` = ce lien, après
  l'avoir lue avec `action: read`). Copie privée en double : ne pas supprimer.

## 2. Ce qui est publié (branche `claude/peaceful-wright-kgx9pd`, `dist/leqg-server-pack.zip`)

**LEQG 2.2.1** (pack SHA-1 `497729de…`). On ne sait pas si le propriétaire l'a déjà installée : demande-lui.
Contenu cumulé : survie (tableau, /hud, Tab, accueil, nuit = tout le monde dort), chat et vocal de proximité
(25 blocs, chuchotement 4), talkie-walkie (1 bâton sur 1 planche ; modèle 3D par pack de ressources ; vrais sons CC0
« clic »), menu `/admin`, `leqg redemarrer`, mini-jeux : salon, coffre de survie, **Spleef**.

Questions en attente pour lui : les nouveaux sons de radio lui plaisent-ils (style `clic` ou `bip`, volume 0.18 dans
`voix.yml`) ? Les progrès (advancements) : il a dit de laisser tomber.

## 3. Ce qui est EN COURS : la 2.3.0 = BedWars + Build Battle (sa priorité)

Demande exacte : « ajoute en priorité les BedWars, Build Battle… fais la map dans le thème du QG, une belle map,
prends du temps de faire un beau truc ». Écrits par nous (aucun code/carte copié), cartes dessinées par le code.

### Où est le travail — IMPORTANT
Les branches locales disparaissent avec le conteneur. Elles sont sauvées dans **`wip/leqg-2.3.0-en-cours.bundle`**.
Pour les récupérer dans une nouvelle session :
```bash
git fetch wip/leqg-2.3.0-en-cours.bundle 'refs/heads/*:refs/heads/*'
git branch --list 'leqg*'
```
| Branche | Commit | État |
|---|---|---|
| `leqg22/bedwars-carte` | `02513f3` | **BedWars fini + carte retouchée** (remarques 1 à 11 du directeur artistique appliquées). Contient `leqg21/bedwars` (562a1f2). Version encore 2.2.0, basé sur 72a9eeb (avant la 2.2.1). |
| `leqg21/buildbattle` | `82c675d` | **Build Battle fini mais carte PAS retouchée** (la retouche a échoué : limite atteinte). Version 2.2.0, basé sur 72a9eeb. |
| `leqg21/buildbattle-art` | voir `git log` | Build Battle + **retouches de carte 1-12 écrites mais NON vérifiées** (tests, banc, vrai client à refaire). Partir de là pour l'étape 1 ci-dessous. |
| `leqg19/jeux` | `fd860bd` | Début de TNT Run / Block Party (non testé) : pour la 2.4.0, plus tard. |

Rapports complets des agents (résumés, limites, risques, notes) : `docs/dev/reprise/rapports-2.3.0.txt`.

### Ce qu'il reste à faire, dans l'ordre
1. **Finir la retouche de la carte Build Battle** (déjà écrite sur `leqg21/buildbattle-art` : compiler, tester, vérifier au vrai client, corriger) selon les remarques du directeur artistique (section BUILDBATTLE du fichier de
   rapports, 9 points) : enlever la fumée de cheminée devant le Q de l'enseigne LEQG ; vraie queue au Q (Police) ;
   ciel de l'enseigne sans « pixels morts » ; vrais pieds en treillis pour le panneau ; îles de parcelles moins
   carrées ; nuages en boules ; talkie géant = le vrai talkie LEQG (couleurs de `tools/ressources/dessiner_talkie.py`) ;
   parabole concave ; pignon/balcon au-dessus de l'entrée du QG. Vérifier au vrai client (captures jour/crépuscule).
2. **Fusionner** sur une branche d'intégration à partir de `claude/peaceful-wright-kgx9pd` (qui a la 2.2.1) :
   `leqg22/bedwars-carte` puis `leqg21/buildbattle` (retouchée). Conflits attendus dans Jeu, Partie, EcouteurJeux,
   MiniJeuxModule, MiniJeuxSettings, PublishedConfigs, minijeux.yml, ConfigUpdatesTest et les docs. Point 12 du
   directeur artistique (facultatif) : faire utiliser au BedWars le paquet `monde/maquette` du Build Battle.
   Version **2.3.0** partout ; empreinte 2.2.0 de minijeux.yml une seule fois (`3d45b9dc…`) ; ajouter les empreintes
   2.2.1 des fichiers de réglages modifiés (voix.yml…) dans PublishedConfigs avec copies de test ; guide
   Minestrator § 14 « 2.2.1 → 2.3.0 » ; README, GUIDE-JOUEUR, ADMIN, MINIJEUX.md (2.4.0 = TNT Run, Block Party,
   Parkour ; 2.5.0 = Sky Wars, Cache-cache).
3. **Contre-vérifier (sceptique)** : rien du jeu ne passe en survie (objets créatifs du Build Battle, boutique et
   blocs du BedWars : lâchés, coffres, cadres, porte-armures, coffre de l'Ender, curseur, grille, déconnexion à chaque
   phase, deux parties en même temps, /survie répété, `leqg redemarrer` à zéro en pleine partie, kill -9) ; pas de
   vraie mort, pas de tombe, pas de progrès ni recette de survie (même à la reconnexion) ; TNT, boules de feu et
   liquides restent dans l'arène ; bancs B1-B12, S1-S10, ceux du BedWars et du Build Battle (BB1-BB5) ; mise à jour
   2.2.1 → 2.3.0 rejouée avec un état de survie riche (NBT identique après une partie de chaque) ; vrai client une
   fois par jeu. Corriger, puis publier (CLAUDE.md § 5) et prévenir le propriétaire avec les étapes d'installation
   et les règles des deux jeux ; mettre à jour la page des amis.

## 4. Après la 2.3.0
- 2.4.0 : TNT Run, Block Party (danse des couleurs), Parkour (repartir de `leqg19/jeux` ou de zéro).
- 2.5.0 : Sky Wars, Cache-cache.
- Jamais faite : la vérification complète du guide Minestrator à la lettre avec un vrai client.

## 5. Façon de travailler qui a marché
- Gros travail = l'outil Workflow (si l'utilisateur l'accepte) : constructeur dans un worktree → sceptique
  indépendant qui essaie de casser → réparateur. La survie a déjà eu un bug critique trouvé ainsi : toujours
  contre-vérifier les mini-jeux avant de publier. Économe : 2-4 agents, pas plus.
- **Ne jamais envoyer de message (SendMessage) à un agent qui tourne dans un workflow** : ça crée une deuxième copie
  qui écrit dans le même worktree. Arrêter le workflow ou attendre.
- Banc : les caches (Paper 264, plugins, vrai client portablemc) étaient dans le scratchpad et sont perdus : les
  recréer (CLAUDE.md § 5, docs/dev/TESTING.md). Machine 4 CPU : un serveur et un client à la fois.
- Toujours commiter et pousser sur `claude/peaceful-wright-kgx9pd` avant la fin d'un tour (le dépôt est public, les
  guides pointent vers `raw/HEAD`). Si la nouvelle session reçoit une autre branche de travail, c'est quand même sur
  `claude/peaceful-wright-kgx9pd` qu'il faut publier (branche par défaut, utilisée par les guides).
- Interdits : tout contenu Stardust Labs (Terralith…), noms de modèle dans le dépôt, e-mail du propriétaire.
