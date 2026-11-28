# 🛠 Guide de l'admin — LEQG « La Brume »

Ce guide sert pendant la partie. La mise en ligne est expliquée dans
[DEPLOIEMENT-MINESTRATOR.md](DEPLOIEMENT-MINESTRATOR.md) (Minestrator) ou
[DEPLOIEMENT-JELASTIC.md](DEPLOIEMENT-JELASTIC.md) (Jelastic), et ce que savent les joueurs dans
[GUIDE-JOUEUR.md](GUIDE-JOUEUR.md) et [REGLEMENT.md](REGLEMENT.md). Le pourquoi des règles et des chiffres est
dans [CONCEPT.md](CONCEPT.md).

Les commandes `/leqg …` marchent en jeu (si tu es **op**) **et** depuis la console du serveur, sans le `/` (sauf
`sanctuaire ici`, `coffre ici`, `coffre page <n>` et `voix test`, qui se font en jeu). Sur Jelastic, la console,
c'est le **Web SSH** du conteneur : `rcon-cli "leqg diag"` envoie **une** commande (entre guillemets), et
`rcon-cli` tout seul ouvre une console interactive (quitter : Ctrl+D). En console, les réponses sont en texte
simple, sans couleurs, et les noms d'objets et de biomes y restent en anglais (« Torch », « Forest ») : en jeu,
chacun les voit dans la langue de son jeu.

> **Sur Minestrator**, la console, c'est l'onglet **Console** du panneau : tape les commandes sans « / » ni
> `rcon-cli` (`leqg diag`, `op TonPseudo`). Il n'y a pas de Web SSH : les commandes de terminal de ce guide (`diff`,
> `bash …`, `rm`) n'y existent pas. Les fichiers (`/data/…` ici) s'ouvrent dans l'onglet **Fichiers**, depuis la
> racine du serveur (`/data/plugins/LEQG/` devient `plugins/LEQG/`), et les sauvegardes sont celles de SmartBackup™
> (onglet **Sauvegardes**), sans les scripts `leqg-sauvegarde.sh` et `leqg-restauration.sh`. Le serveur y reste
> allumé en permanence ([guide Minestrator](DEPLOIEMENT-MINESTRATOR.md)).

---

## 1. Avant la première session

1. **Le serveur va bien** : `rcon-cli "leqg diag"` doit finir par **« Tout est en ordre ✔ »**.
2. **Deviens op** une fois, depuis le Web SSH : `rcon-cli op TonPseudo` (pseudo exact ; réponse
   « Made TonPseudo a server operator »).
3. **Inscris tes amis** sur la liste blanche : en jeu, `/whitelist add Pseudo` pour chacun (immédiat, sans
   redémarrage). Les ops entrent toujours. Ne mets **jamais** les variables `OPS` ou `WHITELIST` dans Jelastic :
   un seul pseudo mal écrit empêche le serveur de démarrer (voir le guide de déploiement).
4. **Tes amis** ont installé le pack joueur et lu le guide et le règlement. Le règlement explique que les admins
   peuvent écouter le vocal : il est obligatoire de prévenir les joueurs.
5. **Fais un tour au Sanctuaire** avec `/leqg sanctuaire tp` : Elya et Sila t'attendent à côté du Cœur, qui flotte
   au-dessus de son socle. Bram arrive au chapitre 2, et Orvin passe de temps en temps à partir du chapitre 2.
6. **Pars d'une partie neuve.** Le Sanctuaire est construit une seule fois, au tout premier démarrage d'un monde.
   Si tu as fait des essais avant le lancement, repars d'un monde neuf (voir §6). Les comptes de test comptent aussi
   comme joueurs actifs pendant 7 jours et augmentent les quantités. Vérifie avec `leqg info` et `leqg cout`.

Pendant la partie, **tu n'as rien à faire** : le jeu avance tout seul, et la sauvegarde est automatique
(toutes les 60 s, et à l'arrêt). Sur Jelastic, allume le serveur avant chaque session et éteins-le après ; sur
Minestrator, il reste allumé.

Le PvP est actif par défaut (règle de jeu de Minecraft 26.3). Pour le couper : `/gamerule pvp false`.

---

## 2. Modération (chat et vocal)

| Commande | Effet |
|---|---|
| `/ecoute` | Bascule l'écoute de **tout le serveur** ↔ désactivée. Tu lis tout le chat (même loin) et tu **entends tout le vocal**. |
| `/ecoute <joueur>` | N'écouter qu'un joueur. |
| `/ecoute off` · `/ecoute info` | Arrêter l'écoute · voir l'état. |
| `/mute <joueur> [durée] [raison]` | Coupe le **chat ET le micro** du joueur. Durées : `10` (minutes), `30m`, `2h`, `1j`, `1h30` (en minutes entières, un an au plus). Sans durée, ou avec `0` ou `perm` : permanent. Alias `/muet`. |
| `/unmute <joueur>` | Rend la parole. Alias `/demute`. |
| `/leqg chat` | État du chat : proximité, filtre, admins en écoute, et **tous** les mutes en cours. |
| `/leqg chat filtre <texte>` | Teste le filtre d'insultes sans rien envoyer. |

**L'écoute**
- Pendant l'écoute, la barre d'action affiche **🎧 Écoute** et le nom de ceux qui parlent au micro (🎙), à une
  demi-seconde près. Elle passe après les autres messages (Brume, radio, quêtes, mute…), qui restent lisibles
  environ 3 s avant qu'elle revienne.
- Tu entends une seule fois chaque voix : à moins de 48 blocs, c'est la proximité normale, sans doublon. Pour
  entendre, il te faut le mod Simple Voice Chat sur ton jeu, connecté au vocal : sinon `/ecoute` ne couvre que le
  chat écrit, et la commande te le dit (« Tu n'as pas le mod vocal : seul le chat écrit te parvient. », ou « Ton
  mod vocal n'est pas connecté… »).
- Les messages privés (`/msg`, `/tell`, `/w`) te sont aussi copiés pendant l'écoute.
- **Le vocal n'est jamais enregistré** : l'écoute se fait en direct. C'est écrit dans le règlement et rappelé à
  chaque connexion. Le chat écrit et les commandes (`/msg` compris) sont, eux, notés dans le journal du serveur
  (`logs/latest.log`), comme sur tout serveur Minecraft : le règlement le dit aussi. N'utilise l'écoute que pour la
  modération.

**Les mutes**
- On peut muter un joueur **hors ligne** s'il est déjà venu une fois. La réponse se termine alors par
  « hors ligne : effet dès sa prochaine connexion ».
- Les mutes survivent aux redémarrages. `/leqg chat` les liste tous, hors ligne compris, avec le temps restant, la
  raison et qui a muté. `/unmute` complète aussi les pseudos des joueurs hors ligne.
- À la fin d'un mute, le joueur est prévenu : « Tu peux de nouveau parler (chat et vocal) ».

**Le filtre d'insultes**
- Il masque les insultes courantes (`***`) dans le chat, sur les **panneaux**, dans les **livres** (pages et titre)
  et dans les noms donnés à l'**enclume**. Il ne bloque jamais le texte : il le censure et le note dans la console.
- Une ligne censurée part en **message du serveur**, comme tout message global tapé avec `!` : le texte d'origine
  n'atteint jamais les joueurs, ni au survol de la ligne, ni avec l'option « Tchat sécurisé ». Il reste seulement
  dans le journal du serveur (ligne `[Filtre] …` de `logs/latest.log`) et dans l'alerte aux modérateurs. Les autres
  messages partent tels quels, signés par leur auteur.
- Les admins reçoivent une alerte, par exemple « ⚠ Filtre » Pseudo : « [panneau] … » (sauf pour l'enclume).
- La liste se modifie dans `chat.yml`. Faux positifs connus, sans gravité : « pain bâtard » et « bouffon » sont
  masqués.

---

## 3. Toutes les commandes `/leqg`

Tape `/leqg` (ou `/lq`) pour l'aide. La touche Tab propose la suite de chaque commande.

### La partie
| Commande | Effet |
|---|---|
| `leqg info` | Chapitre, Lueurs, chunks libérés, joueurs actifs, état des modules, date de construction du pack installé. |
| `leqg save` | Sauvegarde immédiate. |
| `leqg reload` | Relit les fichiers de configuration (voir §5). |
| `leqg cout [x]` | Voir / régler le **multiplicateur manuel** des quantités, appliqué en plus de l'ajustement automatique au nombre de joueurs actifs (ex. `leqg cout 0.8` = 20 % de moins). Vaut pour les offrandes suivantes. |
| `leqg lueurs <donner\|retirer\|definir> <n>` | Gérer la réserve de Lueurs de l'équipe. |
| `leqg chapitre [1-5\|suivant] [silencieux]` | Voir / changer de chapitre (avec la mise en scène, sauf `silencieux`). |
| `leqg requete info` | Détail de l'offrande en cours. |
| `leqg requete reroll` | Tirer une autre offrande (sans limite pour l'admin). |
| `leqg requete skip [sans-lueurs]` | Valider l'offrande en cours (avec ou sans ses Lueurs). |
| `leqg requete rite` | Aller directement au Rite du chapitre. |
| `leqg victoire [annuler]` | Simuler la victoire, ou l'annuler. |
| `leqg reset confirmer` | ⚠ Remet la partie à zéro (voir §6). |

Pour passer un chapitre « proprement », avec la cérémonie et les récompenses : `leqg requete rite` puis
`leqg requete skip`.

### Le Sanctuaire
| Commande | Effet |
|---|---|
| `leqg sanctuaire info` | Position, biome, état du Sceau et du Cœur. |
| `leqg sanctuaire tp [joueur]` | T'y téléporte, ou y ramène le joueur donné (aussi depuis la console). |
| `leqg sanctuaire rebuild` | Reconstruit le Sanctuaire à sa place, si quelque chose a été abîmé. |
| `leqg sanctuaire ici confirmer` | Bâtit un nouveau Sanctuaire sous tes pieds et y déplace le point d'apparition (l'ancien reste). |
| `leqg sanctuaire sceau <ouvrir\|fermer>` | Ouvre ou ferme les 12 cadres du portail de l'End. |
| `leqg sanctuaire affichages` | Recrée les textes flottants (Cœur, Hall des héros). |
| `leqg sanctuaire diagnostic` | Relief détaillé autour du Sanctuaire et bois dans les 9 chunks de départ (pour vérifier le terrain). |

### La Brume et le Nether
| Commande | Effet |
|---|---|
| `leqg brume info` | Chunks libérés, frontière, Lueurs, Nether. |
| `leqg brume on` / `off` | Remettre / dissiper la Brume pour tout le monde. |
| `leqg brume liberer [rayon]` | Libérer le chunk où tu es (et autour). En console : `leqg brume liberer <cx> <cz> [rayon]`. |
| `leqg brume verrouiller [cx cz]` | Remettre un chunk dans la Brume. |
| `leqg brume frontiere` | Montrer la frontière autour de toi. |
| `leqg brume nether [info\|recalculer\|agrandir <blocs>]` | Bordure du Nether (Terres Brûlées). |
| `leqg bypass [joueur]` | Ignorer la Brume et la protection du Sanctuaire : toi, ou le joueur donné (il doit être connecté ; obligatoire depuis la console). Le bypass s'arrête à la déconnexion. En créatif ou en spectateur, c'est automatique. |

Les coordonnées de chunk valent les coordonnées de bloc divisées par 16 (touche F3 : « Chunk »).

**Le Nether** s'ouvre au chapitre 4. Avant, les portails ne s'allument pas. Sa bordure est centrée sur 0, 0 et
assez grande pour contenir la forteresse la plus proche. Elle grandit de 96 blocs à chaque offrande remplie, jusqu'à
4096 blocs au plus. Au retour du Nether, on ressort par le portail relié (le plus proche, dans un rayon de 128
blocs) s'il est en zone libre. Le joueur n'est ramené au Sanctuaire que si Minecraft devait créer un nouveau portail
touchant la Brume, ou si le portail relié est lui-même dans la Brume.

Les montures (cheval, bateau, wagonnet) s'arrêtent au bord de la Brume, cavalier en selle, et un vol en élytres est
stoppé au bord. Un joueur ramené hors de la Brume revient avec sa monture quand c'est possible.

### Les Gardiens, quêtes et événements
| Commande | Effet |
|---|---|
| `leqg pnj liste` · `leqg pnj respawn` | Voir / faire réapparaître les Gardiens. |
| `leqg quete liste [pnj]` | Quêtes connues : ✔ si le tirage peut la proposer maintenant ; après la victoire, « (avant la victoire seulement) » pour les préparatifs du combat et les Coffres de Brume. |
| `leqg quete <sila\|bram\|elya> <info\|passer\|terminer\|definir <id>>` | Gérer la quête d'un Gardien (`terminer` donne les récompenses). |
| `leqg marchand <venir\|partir\|info>` | Faire venir / partir Orvin le marchand. |
| `leqg coffre ici` | Faire apparaître un Coffre de Brume à tes pieds (aussi : `leqg coffre <x> <y> <z>`, `liste`, `pages`, `page <n>`). |
| `leqg evenement <nuit\|stop\|info>` | Lancer une Nuit de Brume (refusé après la victoire : la Brume est vaincue) ou l'arrêter tout de suite, avec son bilan. Le tirage du soir a lieu à la tombée de la nuit, ou dès qu'un joueur se couche avant (crépuscule, orage en plein jour), une seule fois par jour ; `info` donne le jour du dernier tirage. |

### Vocal et radio
| Commande | Effet |
|---|---|
| `leqg voix info` | État de Simple Voice Chat : joueurs connectés au vocal (avec ou sans le mod), radios allumées, transmissions. |
| `leqg voix test` | Te joue les bips du talkie-walkie. |
| `/radio donner [joueur] [fréquence]` | Donner un talkie-walkie. |

---

## 4. Diagnostic et dépannage

### Les outils
- **`leqg diag`** : bilan de santé complet (serveur, partie, configuration, chaque module). Chaque ligne est
  ✔ (OK), ℹ (info), ⚠ (à surveiller) ou ✘ (problème), avec la commande qui répare quand il y en a une.
  - `leqg diag serveur` : TPS sur 1, 5 et 15 min, pire tick récent, mémoire, chunks et entités, le pack installé
    (« Pack serveur : construit le … »).
  - `leqg diag partie` : chapitre, sauvegarde (âge de la copie de secours, taille), remise à zéro en attente, mode
    sécurité.
  - `leqg diag config` : l'état de chaque fichier YAML (OK, recréé, vide, pas en UTF-8, erreur de syntaxe avec la
    ligne et la colonne), et ce que les mises à jour du plugin ont fait de chaque fichier (mis à jour, modifié par
    toi, version plus récente à adopter, voir §5).
  - `leqg diag progression`, `brume`, `monde`, `chat`, `voice` : un seul module. Un nom mal tapé répond
    « Section inconnue », avec la liste des sections et des modules.
  - `leqg diag perf [secondes]` (3 à 60, 10 par défaut) : mesure ce qui occupe le serveur et la part de LEQG. En
    jeu, le résultat s'affiche dans ton chat. Depuis `rcon-cli`, tape `leqg diag perf dernier` quelques secondes
    après pour le lire (si le profil n'est pas fini, la réponse dit dans combien de secondes). Si LEQG prend moins
    de 5 %, les ralentissements viennent d'ailleurs. Paper fournit aussi spark : `/spark tps`, `/spark health`,
    `/spark profiler`.
  - `leqg diag fichier` : écrit le bilan dans `plugins/LEQG/diagnostics/diag-<date>.txt`. Envoie ce fichier
    à la personne qui t'aide.
- **`leqg debug <module> on`** (`progression`, `brume`, `monde`, `chat`, `voice` ou `all`) : journal détaillé
  du module, dans la console et chez toi en jeu. `leqg debug <module> off` pour arrêter, `leqg debug`
  pour voir ce qui est actif. Exemples :
  - `progression` : chaque dépôt (ce qui est demandé, ce que le joueur a sur lui, ce qui est pris et pourquoi
    certains objets sont gardés), les relances, les nouvelles offrandes, les offrandes remplies, les Rites et leurs
    récompenses (joueurs en ligne et absents), les changements de chapitre, les clics dans le menu du Cœur.
  - `brume` : pourquoi un joueur est repoussé ou ramené (et vers où), les téléportations refusées, les perles, les
    portails déviés, les actions refusées au bord de la Brume, les libérations refusées et leur raison, la bordure
    du Nether. Les lignes répétées sont regroupées (« +N fois »).
  - `monde` : les quêtes écartées parce qu'impossibles, et le temps de chaque recherche de biome ou de structure.

### Problèmes courants
| Problème | Que faire |
|---|---|
| Un joueur dit qu'il est bloqué dans la Brume | Le plugin ramène tout seul en zone libre un joueur qui s'y retrouve. Sinon : `leqg sanctuaire tp <joueur>` le ramène au Sanctuaire (marche aussi depuis la console). `leqg debug brume on` montre pourquoi un déplacement est refusé. |
| Une offrande demande un objet introuvable | Bouton **Relancer** dans le menu du Cœur (2 fois par offrande), ou `leqg requete reroll`. Pour un Rite : `leqg requete skip`. |
| Les offrandes sont trop longues / trop courtes | `leqg cout 0.7` (plus facile) ou `leqg cout 1.2` (plus dur). `leqg cout` seul montre la valeur actuelle. |
| « Le Cœur n'a pas pris mes objets » | Il faut être à moins de 6 blocs du Cœur, avec les objets dans l'inventaire ou dans la main secondaire (pas dans un sac ou une boîte ; l'armure portée n'est jamais prise). Dans la main secondaire, le bouton **Déposer** ne prend que ce qui s'empile (torches, pain…) : il y laisse un bouclier, un totem, un outil, un lit, un wagonnet, un ragoût, une boussole ou une carte, et le chat le dit au joueur ; un clic sur la ligne de l'objet dans le menu l'offre. Le Cœur ne prend **jamais** un objet usé, enchanté ou renommé, ni un objet spécial LEQG (talkie-walkie…). Pour une ligne « au choix », il garde aussi les objets précieux (pommes et carottes dorées, totem, livre enchanté…). Le joueur en est prévenu dans le chat, et le menu affiche « Gardés exprès (pas offerts) ». `leqg debug progression on` détaille chaque dépôt. |
| Un Gardien a disparu | `leqg pnj respawn` (il réapparaît aussi tout seul quand on revient au Sanctuaire). |
| En spectateur, le clic droit sur le Cœur n'ouvre rien | Normal : Minecraft refuse ce clic aux spectateurs. Tape `/coeur`. |
| Le vocal ne marche pas pour un joueur | Il lui faut le mod (touche **V** en jeu). Sans le mod, il reçoit un rappel 15 s après sa connexion. `leqg voix info` montre qui l'a. Si personne n'entend rien, vérifier le port **UDP** du vocal : 24454 ouvert sur Jelastic, ou, sur Minestrator, le port dédié de l'onglet **Accès** dans `plugins/voicechat/voicechat-server.properties` (guide de déploiement). |
| Le talkie-walkie ne transmet pas | Il doit être **allumé** (clic droit) et **tenu en main** pour parler. Ceux qui écoutent doivent avoir un talkie allumé sur la **même fréquence** sur eux (inventaire, barre, main secondaire ; pas dans un coffre ou un sac). `leqg debug voice on` pour voir les transmissions. |
| Un joueur ne retrouve pas sa tombe | Ses coordonnées sont dans son chat (« ☠ Ton équipement t'attend dans ta tombe : X …, Y …, Z … ») et dans `/graves`. Si une tombe occupait déjà l'endroit, la nouvelle est juste au-dessus de la première, ou sur un bloc voisin s'il n'y avait pas la place. Un noyé la trouve à la surface de l'eau. S'il a été tué en l'air, elle reste là où il est mort. La boussole de la tombe disparaît à moins de 15 blocs de la tombe : c'est normal. Pour aller voir : `tp <toi> <x> <y> <z>`. |
| Ça rame | `leqg diag serveur`, puis `leqg diag perf`. Au-dessus de 50 ms par tick, le serveur ne suit plus : baisser la distance de vue (guide de déploiement). |
| Deux amis de la même maison : « Connection throttled! » | Le second s'est connecté moins de 4 s après le premier : attendre 5 s et recommencer. |
| Le Sanctuaire a été abîmé | `leqg sanctuaire rebuild`. |
| Un module a planté au démarrage | `leqg diag` affiche l'erreur. Une config mal écrite ne bloque pas le serveur (voir §5). |
| Les joueurs voient « LEQG est en maintenance » | Le **mode sécurité** est actif (voir §6) : `data.yml` et sa copie de secours sont illisibles. |

---

## 5. Les fichiers de configuration

Ils sont dans `plugins/LEQG/` sur le serveur. Après une modification : `leqg reload`.

- **Une erreur n'empêche jamais le serveur de démarrer.** Pour une erreur de syntaxe, un avertissement en français
  donne le fichier, la ligne, la colonne et la cause probable (tabulation, guillemet ou crochet non fermé,
  indentation…), et le fichier d'origine du plugin est utilisé en attendant. Une valeur du mauvais type ou hors
  limites est remplacée par une valeur raisonnable, avec un avertissement qui nomme le fichier, la clé et la valeur
  utilisée (dans la console, dans `leqg diag` du module et dans `leqg diag config`). Les virgules décimales et
  oui/non sont acceptés. Un fichier vide prend les valeurs par défaut. Un fichier enregistré en Windows-1252 est lu
  avec ses accents (et un avertissement). Après correction, `leqg reload` efface les avertissements.
- **`chapitres.yml` est vérifié** à chaque démarrage et `leqg reload` : chaque ligne d'offrande ou de Rite doit
  pouvoir être remplie avec un objet neuf. Sinon, la console et `leqg diag` le signalent.
- **Un fichier supprimé est recréé** avec le contenu d'origine au prochain `leqg reload` ou redémarrage.
- **Les mises à jour du plugin.** Un fichier que tu n'as jamais modifié suit le plugin : quand une mise à jour en
  apporte une nouvelle version, il est remplacé au démarrage (une ligne dans la console) et l'ancien est gardé dans
  `plugins/LEQG/anciens/` (par exemple `anciens/chat-20261128-140512.yml`). **Un fichier que tu modifies n'est plus
  jamais mis à jour automatiquement** : le plugin pose sa propre version à côté, dans `plugins/LEQG/modeles/` (même
  nom), pour que tu puisses comparer. Dans le Web SSH, par exemple pour `chat.yml` :
  `diff /data/plugins/LEQG/chat.yml /data/plugins/LEQG/modeles/chat.yml` ; les lignes qui commencent par « < »
  sont les tiennes, celles qui commencent par « > » celles du plugin (ou ouvre les deux fichiers dans le
  gestionnaire de fichiers du tableau de bord). `leqg diag config` le dit : ℹ « modifié par toi » tant que le
  plugin n'a rien de neuf pour ce fichier, ⚠ « version plus récente » après une mise à jour qui le change (et ⚠ « diffère de la
  version de ce plugin » pour un fichier que tu avais modifié avant cette version de LEQG). Pour adopter la
  nouvelle version : supprime ton fichier (ou remplace-le par le modèle), tape `leqg reload`, puis refais tes
  changements dans le nouveau fichier et retape `leqg reload` : le ⚠ disparaît. Aucune commande du plugin n'écrit
  dans ces fichiers : une différence vient toujours de toi. Un fichier en erreur de syntaxe n'est jamais remplacé.
  `plugins/LEQG/suivi-des-modeles.txt` note la version d'origine de chaque fichier : ne le modifie pas et ne le
  supprime pas, sauf si `leqg diag config` te le demande (il est sauvegardé avec la partie).

| Fichier | Contenu |
|---|---|
| `config.yml` | Préfixe des messages, sauvegarde auto, multiplicateur des coûts selon le nombre de joueurs, au revoir à l'arrêt du serveur, lien du guide, Discord. |
| `chapitres.yml` | Les 5 chapitres : textes, objets des offrandes, quantités, Rites, récompenses, HUD, choix de l'emplacement du Sanctuaire. |
| `brume.yml` | Règles et effets de la Brume, carte, ouverture et bordure du Nether, messages. |
| `pnj.yml` | Gardiens : apparence, dialogues, indices par chapitre, réactions (chacun parle une fois après le récit d'un chapitre ; `delai-reactions` = la pause après le récit). |
| `quetes.yml` | Quêtes des Gardiens. |
| `marchand.yml` | Orvin : fréquence de passage, offres par chapitre. |
| `coffres.yml` | Coffres de Brume : probabilité, butin, Pages perdues d'Aldric. |
| `evenements.yml` | Nuits de Brume. |
| `chat.yml` | Chat de proximité, préfixe global, filtre d'insultes, message de transparence, indicateur d'écoute. |
| `voix.yml` | Talkie-walkie (recette, fréquences, effet radio), écoute admin, mute vocal. |
| `data.yml` | **L'état de la partie.** Ne pas modifier à la main pendant que le serveur tourne. |

Quelques réglages à connaître :
- `config.yml` → `couts.fenetre-jours: 7` : un « joueur actif » est un compte venu dans les 7 derniers jours.
  `couts.table` donne le multiplicateur pour chaque nombre de joueurs actifs.
- `config.yml` → `sauvegarde-auto-secondes` : entre 10 et 3600 s, pris en compte dès `leqg reload` (la réponse
  donne la nouvelle période, `leqg diag partie` celle en place). Après un plantage, on perd au plus cet intervalle
  de progression LEQG (le monde lui-même est sauvegardé par Minecraft toutes les 5 minutes).
- `config.yml` → `message-arret` : l'au revoir affiché aux joueurs encore connectés quand tu arrêtes le serveur
  (sinon Minecraft affiche « Server closed », en anglais). Format MiniMessage, `<newline>` = retour à la ligne ;
  un texte vide (`""`) ou autre chose qu'un texte entre guillemets (une liste, un nombre) : l'au revoir par
  défaut est utilisé, et la console comme `leqg diag config` le signalent ; une ligne `message-arret:` sans rien
  derrière compte comme absente (au revoir par défaut, sans avertissement). Pris en compte après `leqg reload`.
- `chapitres.yml` → `reglages.sanctuaire.biomes-depart` : seulement des biomes boisés. `plains`,
  `sunflower_plains` et `meadow` sont refusés (avec un avertissement) : on démarre sur 3 × 3 chunks, et sans arbres
  la première offrande est impossible. Le Sanctuaire est aussi placé là où il y a des arbres autour de lui : au
  moins 8 % de bois ou de feuilles en surface sur la couronne formée par les 8 chunks voisins. L'un de ces chunks
  peut donc être sans arbre. Au premier démarrage, la console (comme `leqg sanctuaire diagnostic`) donne le nombre
  de bûches dans les 9 chunks de départ, et celui du moins boisé des 8 chunks autour du Sanctuaire (il peut être de
  0 ; le chunk du Sanctuaire est vidé par la plateforme) ; en dessous de 20 bûches au total, `leqg diag` le
  signale. Ce réglage ne sert qu'au tout premier
  démarrage d'un monde.
- `chapitres.yml` → `reglages.offrandes.premieres-sans-biome: 2` : les deux premières offrandes du chapitre I, et
  leurs relances, ne demandent aucun objet marqué `selon-biome: oui` dans les listes `pool` (verre, canne à sucre,
  fleurs, cuir, plumes, œufs, poissons) : la zone de départ n'en a pas toujours. 0 = aucune offrande concernée. Un
  objet qu'on ne trouve pas partout, ajouté à un `pool`, doit porter `selon-biome: oui`.
- `chapitres.yml` → `reglages.sanctuaire.pourcentage-sommeil: 33` : un tiers des joueurs du monde principal
  doivent dormir pour passer la nuit (1 jusqu'à 3 joueurs, 2 de 4 à 6). La valeur est posée sur le monde principal
  à chaque démarrage et à chaque `leqg reload` (la console l'écrit quand elle change) : pour la changer, modifie
  `chapitres.yml` puis `leqg reload`. Un `/gamerule players_sleeping_percentage` tapé à la main est remplacé au
  démarrage suivant (ou au prochain `leqg reload`).
- `quetes.yml` → `necessite: { biomes: [...], structures: [...] }` : une quête qui en a besoin n'est proposée que
  si l'un d'eux est dans la zone libre ou tout près, avec une indication de direction. Par exemple, « Toiles dans
  les mines » demande une mine abandonnée.
- `voix.yml` → `radio.recette` et `radio.objet` : `leqg reload` ne touche à la recette du talkie-walkie que si elle a
  changé. Quand elle change avec des joueurs connectés, LEQG les sauvegarde d'abord, sinon Minecraft leur ferait
  perdre leurs progrès récents. La console écrit alors « Recette du talkie-walkie modifiée : sauvegarde des joueurs
  connectés d'abord… », puis, une fois par démarrage, l'avertissement anglais de Paper « A manual (plugin-induced)
  save has been detected… » : il est sans conséquence.

Les réglages des tombes (GravesX) et du vocal (Simple Voice Chat) viennent du pack serveur : voir le guide
de déploiement.

---

## 6. Sauvegardes et remise à zéro

- **Sauvegardes** : sur Minestrator, SmartBackup™ sauvegarde tout seul (onglet **Sauvegardes**) ; sur Jelastic,
  les scripts de sauvegarde et de restauration sont expliqués dans le guide de déploiement. Fais-en une à la main
  avant chaque grosse étape (Nether, Dragon) : un snapshot sur Minestrator.
- **La copie de secours** : à chaque sauvegarde, la version précédente de `data.yml` est gardée dans
  `data.yml.bak`. Si `data.yml` est illisible ou vide au démarrage (après une coupure de courant, par exemple),
  LEQG reprend automatiquement la copie. Un message rouge apparaît dans la console et un avertissement dans
  `leqg diag partie`. Le fichier abîmé est gardé sous le nom `data.yml.illisible-<date>`.
- **Le mode sécurité** : si `data.yml` **et** `data.yml.bak` sont illisibles, LEQG arrête ses modules et ne
  sauvegarde plus rien, pour ne pas écraser la partie. Seuls les ops peuvent entrer ; les autres voient
  « LEQG est en maintenance ». `leqg save`, `leqg reset confirmer`, `leqg lueurs donner|retirer|definir` et
  `leqg cout <x>` refusent alors (rien n'est écrit), et `leqg diag partie` dit si la copie de secours était illisible
  elle aussi. Les commandes des modules arrêtés (`leqg brume`, `leqg chapitre`, `leqg quete`, `leqg voix`…)
  répondent « Mode sécurité : cette partie de LEQG est arrêtée (module …) », et `leqg aide` les liste. `leqg info`
  signale le mode sécurité (« Mode sécurité : data.yml n'a pas été lu »), et `leqg info` comme `leqg diag partie`
  affichent « Brume : arrêtée (mode sécurité) » et « Sanctuaire : inconnu (mode sécurité : data.yml n'a pas été lu) »
  (il est pourtant toujours debout) : les chiffres affichés sont alors des valeurs par défaut, pas ceux de ta partie.
  `leqg lueurs` et `leqg cout` le précisent eux aussi (« mode sécurité : valeur par défaut, data.yml n'a pas été
  lu — voir leqg diag partie » ; « valeurs par défaut » pour `leqg cout`), et au démarrage la console écrit « LEQG
  prêt, en MODE SÉCURITÉ : data.yml n'a pas été lu (chapitre, chunks libérés et Lueurs inconnus, voir leqg diag
  partie). » au lieu d'un chapitre 1 et de 0 Lueur.
  Répare `data.yml` (la copie abîmée est dans `data.yml.illisible-<date>`) ou restaure une sauvegarde
  (SmartBackup™ sur Minestrator, `bash /data/leqg-restauration.sh` sur Jelastic), puis redémarre.
  Un `data.yml.bak` lisible remis en place pendant que le serveur tourne est repris au prochain démarrage. Pour
  repartir de zéro sans réparer : arrête le serveur, renomme `data.yml` et `data.yml.bak` (par exemple en
  `data.yml.ancien` et `data.yml.bak.ancien`), puis redémarre : une nouvelle partie commence. LEQG ne connaît plus
  l'emplacement du Sanctuaire : il en cherche un et le construit (souvent au même endroit ; sinon, l'ancien reste
  dans le monde, sans protection).
- **Remettre la partie à zéro** (garder le monde) : `leqg reset confirmer`, puis **redémarrer tout de suite**.
  - Jusqu'au redémarrage, la partie est gelée : la Brume est suspendue, le Nether est scellé (aucun portail ne
    s'allume ni n'y mène), et les changements de Lueurs, de chapitre, de chunks ou de contributions sont ignorés.
    `leqg lueurs donner|retirer|definir <n>`, `leqg cout <x>`, `leqg chapitre <n>`, `leqg requete …`,
    `leqg victoire`, `leqg sanctuaire …`, `leqg brume on|off|liberer|verrouiller|nether recalculer|nether agrandir`,
    `leqg pnj respawn`, `leqg quete <pnj> passer|terminer|definir`, `leqg coffre ici|<x> <y> <z>|pages <n>`,
    `leqg marchand venir|partir` et `leqg evenement nuit|stop` refusent avec « Partie remise à zéro : redémarre
    d'abord le serveur » (`leqg lueurs` et `leqg cout` sans valeur, `leqg requete info`, `leqg chapitre` sans
    argument, `leqg brume info`, `leqg brume nether` et les `liste` et `info` du monde restent lisibles). Les joueurs
    ne peuvent plus déposer ni relancer ; `/brume` et `/lueur` répondent que la Brume est suspendue. Les quêtes sont
    figées : rien n'avance, et un Gardien ne prend aucune livraison (rien n'est retiré de l'inventaire). Un Coffre de
    Brume ouvert d'ici là devient aussitôt un coffre ordinaire (plus d'étincelles, il se casse, une trémie le vide),
    sans annonce, page, Lueur ni quête ; aucun nouveau coffre n'apparaît, même pour un chunk libéré juste avant la
    remise à zéro, et aucune Nuit de Brume ne commence. `/quetes` et le bouton [Quête] des Gardiens disent que les
    quêtes reprendront après le redémarrage ; `leqg pnj liste` montre les Gardiens « à l'ancien Sanctuaire jusqu'au
    redémarrage » (quand leur chunk n'est pas chargé), et `leqg requete info`, `leqg quete`, `leqg coffre liste`,
    `leqg marchand info` et `leqg evenement info` rappellent la remise à zéro.
  - L'ancien Sanctuaire reste debout et protégé jusqu'au redémarrage : on ne peut ni le casser ni rien y poser, le
    refuge contre les monstres marche toujours, les affichages et les Gardiens restent à leur place. Un clic droit
    sur le Cœur ouvre un menu « Le Cœur sommeille » (aucun dépôt), et le Sceau refuse les yeux de l'Ender (ils
    seraient perdus à la reconstruction). Les récits en cours s'arrêtent net (chapitre, Rite, victoire, réactions
    et conversations des Gardiens) ; une Nuit de Brume en cours s'arrête sans bilan, et Orvin repart sans un mot au
    crépuscule. La barre de boss, le tableau à droite et la liste des joueurs (touche Tab) affichent « Partie remise
    à zéro » et que la nouvelle aventure commence au redémarrage, sans chapitre, Lueurs ni chunks : ce seraient déjà
    ceux de la nouvelle partie (à zéro), alors que l'ancien monde est toujours là. Le journal, `/classement` et le
    menu du Cœur n'en montrent pas non plus. Le Hall des Éveillés annonce la nouvelle aventure (les noms des héros
    d'une partie gagnée y restent jusqu'au redémarrage). `leqg info` commence par « Partie remise à zéro :
    chapitre, Lueurs, chunks libérés et victoire ci-dessous sont déjà ceux de la nouvelle partie, qui commence au
    redémarrage du serveur. » et montre l'ancien Sanctuaire « (reconstruit à sa place au redémarrage) » ;
    `leqg brume info`, `leqg lueurs` et `leqg diag partie` le précisent aussi (`leqg cout` ne change pas : la remise
    à zéro garde le multiplicateur). `leqg chapitre` et `leqg requete info` affichent déjà le chapitre I de la
    nouvelle partie, « En attente du redémarrage ». Seul un portail de l'End déjà allumé mène
    encore au Dragon : un Dragon tué avant le redémarrage ne compte pas, et il ne reviendra pas tout seul (voir plus
    bas).
  - Au redémarrage : chapitre 1, 0 Lueur, Brume partout sauf les 3 × 3 chunks du départ. Le Sanctuaire est
    reconstruit **à la même place** (Sceau fermé, portail de l'End éteint, Cœur neuf, sans PNJ en double), et les
    Gardiens repartent de zéro. Si le monde a été régénéré entre-temps, un nouvel emplacement est cherché. Les
    récompenses de Rite mises de côté pour les absents sont abandonnées, comme l'offrande en cours et les compteurs
    d'offrandes : `leqg diag progression` le rappelle pendant l'attente.
  - Ce qui reste du monde : les constructions et les inventaires des joueurs (talkies, Pages d'Aldric, butin), les
    Coffres de Brume déjà posés, les portails du Nether déjà allumés et la bordure du Nether : la nouvelle partie
    la reprend à son compte (`leqg brume nether` affiche « bordure de la partie précédente reprise »). Elle est
    recalculée quand le chapitre 4 rouvre le Nether, et retirée si la Brume se dissipe avant (`leqg brume off` ou
    victoire). Les mutes sont gardés.
  - L'End aussi reste tel quel : si le Dragon a déjà été tué (partie gagnée), il ne revient pas tout seul. Au
    chapitre 5 de la nouvelle partie, les joueurs le rappellent comme dans Minecraft normal : 4 cristaux de l'End
    posés autour du portail de sortie, au centre de l'île. Sa mort compte bien pour la victoire. Sinon, repars d'un
    monde tout neuf (ci-dessous).
- **Repartir d'un monde tout neuf** : fais d'abord une sauvegarde, puis arrête le serveur. Supprime le dossier
  `world` (en 26.3, le Nether et l'End sont dedans, dans `world/dimensions/`) et les fichiers
  `plugins/LEQG/data.yml` et `plugins/LEQG/data.yml.bak`, puis redémarre. Les tombes en cours sont dans
  `plugins/GravesX/data/` : supprime-les aussi. Le premier démarrage d'un monde neuf prend environ une minute
  (recherche de l'emplacement et construction du Sanctuaire).
  Les fichiers `.yml` que tu n'as pas modifiés suivent déjà la version du plugin (voir §5) ; pour revenir aux
  réglages d'origine d'un fichier que tu as modifié, supprime-le avant de redémarrer.

---

## 7. La fin de la partie

- **Le chapitre 5** ouvre le Sceau du Sanctuaire : 12 cadres de portail de l'End. Les joueurs y posent 12 yeux de
  l'Ender, et le portail mène au Dragon.
- **Quand le Dragon tombe**, un feu d'artifice éclate autour des héros dans l'End, puis au Sanctuaire quand l'un
  d'eux revient (dans les 20 minutes). La Brume disparaît pour de bon : le monde entier est libre, la bordure du
  Nether est retirée et les noms des héros sont gravés au Sanctuaire. Le serveur peut continuer en survie libre
  aussi longtemps que vous voulez.
- **Qui est gravé au Hall des héros** : ceux qui ont fait des offrandes au Cœur (le classement) et les joueurs
  présents dans l'End. Être spectateur ne compte pas, ni dans l'End ni ailleurs : tu peux regarder le combat en
  spectateur sans être gravé pour ça (si tu as fait des offrandes, tu restes dans la liste). `leqg victoire` (le
  secours si le combat contre le Dragon tourne mal) grave la même liste ; si personne n'a encore rien offert ni
  n'est en jeu dans l'End, ce sont les joueurs connectés (sauf les spectateurs). La réponse de la commande donne les
  noms gravés. S'il n'y a aucun joueur en jeu non plus, aucun nom n'est gravé : la réponse le dit (« personne n'a
  fait d'offrande et aucun joueur n'est en jeu (les spectateurs ne comptent pas) »), et ni le récit d'Elya, ni
  l'accueil des joueurs, ni le journal ne parlent de noms gravés (récit : `chapitres.yml` →
  `reglages.victoire.messages-sans-heros` ; un `chapitres.yml` modifié avant cette version n'a pas cette clé : le
  récit habituel est alors raconté, avec « Vos noms sont gravés… »).
- `leqg victoire annuler` remet la Brume et la bordure du Nether, et arrête le reste de la mise en scène (récit,
  feu d'artifice, réactions des Gardiens). Mais s'il manquait des Pages d'Aldric, elles sont révélées environ 16 s
  après `leqg victoire` : passé ce délai, les 10 pages restent trouvées et chaque joueur garde le Carnet d'Aldric.
  **Ne simule donc pas la victoire sur le vrai monde** avant la vraie fin (ou fais `leqg reset confirmer` ensuite).
- Après la victoire : plus aucune Nuit de Brume (une Nuit en cours s'arrête sans bilan), les répliques d'Elya, Sila,
  Bram et Orvin parlent de la Brume au passé (clé « victoire » de `pnj.yml`), et les quêtes d'avant la victoire
  (préparatifs du combat, Coffres de Brume : `apres-victoire: false` dans `quetes.yml`) sont remplacées par
  d'autres. `leqg victoire annuler` ne remet pas ces quêtes.
- **Après la victoire**, les Lueurs ne servent plus : les quêtes n'en donnent plus (l'XP, les objets et les points
  de classement restent), les Coffres de Brume non plus. Les deux quêtes de perles de Sila (« Les grandes
  silhouettes », « La forêt bleue ») ne sont plus proposées. Un joueur qui arrive pour la première fois est
  accueilli par un message court : la Brume s'est dissipée, le monde est libre, `/journal` raconte l'histoire et,
  s'il y a des héros gravés, leurs noms sont au Sanctuaire. Il reçoit ensuite sa part de tous les Rites.
