# Fabrication des 12 nouveaux mini-jeux (décision du 04/12/2026)

Le propriétaire a accepté les 12 jeux de `propositions-2026-12.md`. On les fait **un par un, sans s'arrêter**, et
on prend le temps de faire de **belles cartes** et un jeu qui marche vraiment.

| Ordre | Jeu | Version | Clé du jeu | Branche locale |
|---|---|---|---|---|
| 1 | TNT Run | 2.7.0 | `tntrun` | `leqg36/tntrun` |
| 2 | Meurtre au QG (Murder Mystery) | 2.8.0 | `meurtre` | `leqg37/meurtre` |
| 3 | Block Party | 2.9.0 | `blockparty` | `leqg38/blockparty` |
| 4 | Cache-cache déguisé | 2.10.0 | `cachecache` | `leqg39/cachecache` |
| 5 | Sky Wars | 2.11.0 | `skywars` | `leqg40/skywars` |
| 6 | Dessine et devine | 2.12.0 | `dessine` | `leqg41/dessine` |
| 7 | Capture du drapeau | 2.13.0 | `drapeau` | `leqg42/drapeau` |
| 8 | Défense du QG (Zombies) | 2.14.0 | `defense` | `leqg43/defense` |
| 9 | Death Run | 2.15.0 | `deathrun` | `leqg44/deathrun` |
| 10 | Le Mur | 2.16.0 | `lemur` | `leqg45/lemur` |
| 11 | Parkour et Dropper | 2.17.0 | `parkour` | `leqg46/parkour` |
| 12 | Manhunt | 2.18.0 | `manhunt` | `leqg47/manhunt` |

**État au 09/12/2026 : les 12 jeux sont construits** (2.7.0 à 2.17.0 publiées ; la 2.18.0 Manhunt est construite sur
`leqg47/manhunt`, il lui reste le directeur artistique, le sceptique et la publication). Le Manhunt est le seul jeu
dont l'arène est **un monde entier** (surface, Nether, End liés : `fr.leqg.minijeux.jeu.MondesLies`, `TypeDeJeu`
« monde complet », `Arenes.creerTrio`) : une partie à la fois, trio supprimé à la fin, orphelin supprimé au
démarrage. Pour un futur jeu du même genre, réutiliser ce cadre (et `Jeu.garderPlace`/`reprise`/`repris` pour garder
la place d'un joueur déconnecté). Ce qui pourrait suivre (à **proposer** au propriétaire, rien n'est décidé) : la
« Soirée du QG » (plusieurs petits jeux enchaînés avec un classement général).

## Les étapes pour chaque jeu (un workflow)

1. **Construire.** On part du dernier commit publié, avec le cadre des mini-jeux existant ; on respecte la règle
   d'or du journal (`Presence`, `dansLArene`, `quitterLesParties`). On fait le jeu complet : au moins deux cartes
   générées par le code, sur le thème du QG ; les stats `mj.<clé>.*` ; les réglages dans `minijeux.yml` (en passant
   par ConfigUpdates/PublishedConfigs) ; les docs (GUIDE-JOUEUR, ADMIN, guide § 14 « Passer de … à … », TESTING,
   journal) ; JUnit et un banc de bots. **Les notes de mise à jour** (depuis la 2.13.3) : chaque nouvelle version
   ajoute son entrée EN HAUT de `plugin/src/main/resources/patchnotes.yml` (version, date, titre, nouveautés,
   corrections, autres ; français simple, tutoiement, pas de jargon) : elles partent dans #serveur-minecraft et
   s'affichent en jeu à la connexion (`docs/dev/DISCORD.md` § 15). Le test `PatchNotesTest` échoue si la version du
   pom n'a pas son entrée.
2. **Directeur artistique.** Il regarde les cartes au vrai client (portablemc + Xvfb), prend des captures et dresse
   une liste précise de retouches.
3. **Embellir.** On applique les retouches, puis on les vérifie au vrai client.
4. **Sceptique.** Il cherche les bugs (survie jamais touchée, kill -9, déconnexions, deux parties à la fois…), les
   répare, et relance B1-B12 et les bancs du jeu.
5. **Publier** (session principale). On fusionne dans `claude/peaceful-wright-kgx9pd`, puis `build-pack`, un essai
   rapide (`leqg diag`), le commit du zip et le push. On donne au propriétaire les liens du pack et du guide § 14.
   **Depuis la 2.13.2 (mise à jour automatique)** : avant `build-pack`, mettre à jour `plugin/maj-publication.properties`
   (`version=` celle du pom, `notes=` une phrase en français, `auto=true` si rien n'est à faire à la main) ;
   `build-pack.sh` écrit aussi `dist/maj/` (jar nommé par son contenu + `derniere.json`) : le commiter **avec** le zip,
   puis vérifier que raw.githubusercontent.com sert le nouveau `derniere.json`. Le serveur du propriétaire s'installe
   alors la version tout seul dès que plus personne ne joue (le guide § 14 « Passer de … à … » reste écrit pour qui a
   coupé la mise à jour automatique). Les bancs (`start-test-server.sh`) coupent la mise à jour automatique
   (`-Dleqg.maj.auto=false`) : un banc ne télécharge jamais rien de GitHub.

Le script du workflow est dans `workflow-jeu.js`. Ses arguments : cle, nom, version, precedente, branche, worktree, ports, cartes, spec.
