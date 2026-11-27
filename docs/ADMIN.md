# 🛠 Guide de l'admin — LEQG « La Brume »

Ce guide sert pendant la partie. La mise en ligne est expliquée dans
[DEPLOIEMENT-JELASTIC.md](DEPLOIEMENT-JELASTIC.md), et ce que savent les joueurs dans
[GUIDE-JOUEUR.md](GUIDE-JOUEUR.md) et [REGLEMENT.md](REGLEMENT.md).

Toutes les commandes `/leqg …` marchent en jeu (si tu es **op**) **et** depuis la console du serveur
(console Jelastic ou `rcon-cli`), sans le `/`. Exemple en console : `leqg diag`.

---

## 1. Avant la première session

1. Le serveur tourne : dans la console, `leqg diag` doit finir par **« Tout est en ordre ✔ »**.
2. Tu es op : `rcon-cli "op TonPseudo"` (voir le guide de déploiement).
3. La **whitelist** contient le pseudo de chaque ami (voir le guide de déploiement).
4. Tes amis ont installé le pack joueur et lu le guide et le règlement. Le règlement explique
   l'écoute du vocal par les admins : c'est obligatoire de prévenir les joueurs.
5. Fais un tour au Sanctuaire avec `/leqg sanctuaire tp`. Les quatre Gardiens sont là (Bram et Orvin
   arrivent plus tard), et le Cœur flotte au-dessus de son socle.

Pendant la partie, **tu n'as rien à faire** : le jeu avance tout seul, et la sauvegarde est automatique
(toutes les 60 s, et à l'arrêt). Allume le serveur avant chaque session et éteins-le après.

---

## 2. Modération (chat et vocal)

| Commande | Effet |
|---|---|
| `/ecoute` | Bascule l'écoute de **tout le serveur** ↔ désactivée. Tu lis tout le chat (même loin) et tu **entends tout le vocal**. |
| `/ecoute <joueur>` | N'écouter qu'un joueur. |
| `/ecoute off` · `/ecoute info` | Arrêter l'écoute · voir l'état. |
| `/mute <joueur> [durée] [raison]` | Coupe le **chat ET le micro** du joueur. Durées : `10` (minutes), `30m`, `2h`, `1j`, `1h30`. Sans durée : permanent. Alias `/muet`. |
| `/unmute <joueur>` | Rend la parole. Alias `/demute`. |
| `/leqg chat` | État du chat : proximité, filtre, admins en écoute, joueurs muets. |
| `/leqg chat filtre <texte>` | Teste le filtre d'insultes sans rien envoyer. |

- Pendant l'écoute, la barre d'action affiche **🎧 Écoute** et le nom de ceux qui parlent au micro (🎙).
- Les messages privés (`/msg`, `/tell`, `/w`) te sont aussi copiés pendant l'écoute.
- **Rien n'est enregistré** : c'est de l'écoute en direct. C'est écrit dans le règlement et rappelé à
  chaque connexion. N'utilise l'écoute que pour la modération.
- Le filtre masque les insultes courantes dans le chat (`***`) et prévient les admins. La liste se modifie
  dans `chat.yml`.

---

## 3. Toutes les commandes `/leqg`

Tape `/leqg` (ou `/lq`) pour l'aide. La touche Tab propose la suite de chaque commande.

### La partie
| Commande | Effet |
|---|---|
| `leqg info` | Chapitre, Lueurs, chunks libérés, état des modules. |
| `leqg save` | Sauvegarde immédiate. |
| `leqg reload` | Relit les fichiers de configuration (voir §5). |
| `leqg cout [x]` | Voir / régler le **multiplicateur des quantités** des offrandes (ex. `leqg cout 0.8` = 20 % de moins). Par défaut il s'adapte tout seul au nombre de joueurs actifs sur 7 jours. |
| `leqg lueurs <donner\|retirer\|definir> <n>` | Gérer la réserve de Lueurs de l'équipe. |
| `leqg chapitre [1-5\|suivant] [silencieux]` | Voir / changer de chapitre (avec la mise en scène, sauf `silencieux`). |
| `leqg requete info` | Détail de l'offrande en cours. |
| `leqg requete reroll` | Tirer une autre offrande (sans limite pour l'admin). |
| `leqg requete skip [sans-lueurs]` | Valider l'offrande en cours (avec ou sans ses Lueurs). |
| `leqg requete rite` | Aller directement au Rite du chapitre. |
| `leqg victoire [annuler]` | Simuler la victoire, ou l'annuler. |
| `leqg reset confirmer` | ⚠ Remet la partie à zéro (voir §6). |

### Le Sanctuaire
| Commande | Effet |
|---|---|
| `leqg sanctuaire info` | Position, biome, état du Sceau et du Cœur. |
| `leqg sanctuaire tp` | T'y téléporte. |
| `leqg sanctuaire rebuild` | Reconstruit le Sanctuaire à sa place, si quelque chose a été abîmé. |
| `leqg sanctuaire ici confirmer` | Bâtit un nouveau Sanctuaire sous tes pieds et y déplace le spawn (l'ancien reste). |
| `leqg sanctuaire sceau <ouvrir\|fermer>` | Ouvre ou ferme les 12 cadres du portail de l'End. |
| `leqg sanctuaire affichages` | Recrée les textes flottants (Cœur, Hall des héros). |
| `leqg sanctuaire diagnostic` | Relief détaillé autour du Sanctuaire (pour vérifier le terrain). |

### La Brume
| Commande | Effet |
|---|---|
| `leqg brume info` | Chunks libérés, frontière, Lueurs, Nether. |
| `leqg brume on` / `off` | Remettre / dissiper la Brume pour tout le monde. |
| `leqg brume liberer [rayon]` | Libérer le chunk où tu es (et autour). En console : `leqg brume liberer <cx> <cz> [rayon]`. |
| `leqg brume verrouiller [cx cz]` | Remettre un chunk dans la Brume. |
| `leqg brume frontiere` | Montrer la frontière autour de toi. |
| `leqg brume nether [info\|recalculer\|agrandir <blocs>]` | Bordure du Nether (Terres Brûlées). |
| `leqg bypass` | Toi seul : ignorer la Brume et la protection du Sanctuaire (en créatif/spectateur c'est automatique). |

Les coordonnées de chunk valent les coordonnées de bloc divisées par 16 (touche F3 : « Chunk »).

### Les Gardiens, quêtes et événements
| Commande | Effet |
|---|---|
| `leqg pnj liste` · `leqg pnj respawn` | Voir / faire réapparaître les Gardiens. |
| `leqg quete liste [pnj]` | Quêtes connues. |
| `leqg quete <sila\|bram\|elya> <info\|passer\|terminer\|definir <id>>` | Gérer la quête d'un Gardien. |
| `leqg marchand <venir\|partir\|info>` | Faire venir / partir Orvin le marchand. |
| `leqg coffre ici` | Faire apparaître un Coffre de Brume là où tu regardes (aussi : `leqg coffre <x> <y> <z>`, `liste`, `pages`). |
| `leqg evenement <nuit\|stop\|info>` | Lancer / arrêter une Nuit de Brume. |

### Vocal et radio
| Commande | Effet |
|---|---|
| `leqg voix info` | État de Simple Voice Chat : joueurs connectés au vocal (avec ou sans le mod), radios allumées, transmissions. |
| `leqg voix test` | Te joue les bips du talkie-walkie. |
| `/radio donner [joueur] [fréquence]` | Donner un talkie-walkie. |

---

## 4. Diagnostic et dépannage

### Les deux outils
- **`/leqg diag`** : bilan de santé complet (serveur, partie, chaque module). Chaque ligne est
  ✔ (OK), ℹ (info), ⚠ (à surveiller) ou ✖ (problème), avec la commande qui répare quand il y en a une.
  - `/leqg diag serveur`, `/leqg diag partie`, `/leqg diag brume` … : une seule partie.
  - `/leqg diag fichier` : écrit le bilan dans `plugins/LEQG/diagnostics/diag-<date>.txt`. Envoie ce fichier
    à la personne qui t'aide.
- **`/leqg debug <module> on`** (`progression`, `brume`, `monde`, `chat`, `voice` ou `all`) : journal détaillé
  du module, dans la console et chez toi en jeu. `/leqg debug <module> off` pour arrêter, `/leqg debug`
  pour voir ce qui est actif.

### Problèmes courants
| Problème | Que faire |
|---|---|
| Un joueur dit qu'il est bloqué dans la Brume | Le plugin ramène tout seul en zone libre un joueur qui s'y retrouve. Sinon : `/tp` vers lui, ou `/leqg sanctuaire tp` pour lui. `/leqg debug brume on` montre pourquoi un déplacement est refusé. |
| Une offrande demande un objet introuvable | Bouton **Relancer** dans le menu du Cœur (2 fois par offrande), ou `leqg requete reroll`. Pour un Rite : `leqg requete skip`. |
| Les offrandes sont trop longues / trop courtes | `leqg cout 0.7` (plus facile) ou `leqg cout 1.2` (plus dur). `leqg cout` seul montre la valeur actuelle. |
| « Le Cœur n'a pas pris mes objets » | Il faut être à moins de 6 blocs du Cœur, avoir les objets dans l'inventaire (pas dans un sac ou une boîte). Les objets spéciaux LEQG (talkie-walkie…) ne sont jamais acceptés. `/leqg debug progression on` détaille chaque dépôt. |
| Un Gardien a disparu | `leqg pnj respawn` (il réapparaît aussi tout seul quand on revient au Sanctuaire). |
| Le vocal ne marche pas pour un joueur | Il lui faut le mod (touche **V** en jeu). `leqg voix info` montre qui l'a. Si personne n'entend rien, vérifier que le port **UDP 24454** est ouvert (guide de déploiement). |
| Le talkie-walkie ne transmet pas | Il doit être **allumé** (clic droit) et **tenu en main** pour parler ; ceux qui écoutent doivent avoir un talkie allumé sur la **même fréquence** dans leur inventaire. `/leqg debug voice on` pour voir les transmissions. |
| Ça lag | `leqg diag serveur` (TPS, ms/tick, mémoire, chunks chargés). Au-dessus de 50 ms/tick, le serveur rame : baisser la distance de vue (guide de déploiement). |
| Le Sanctuaire a été abîmé | `leqg sanctuaire rebuild`. |
| Un module a planté au démarrage | `leqg diag` affiche l'erreur. Une config mal écrite ne bloque pas le serveur : le plugin prend la valeur par défaut et l'écrit dans la console (lignes `[LEQG]` en jaune). |

---

## 5. Les fichiers de configuration

Ils sont dans `plugins/LEQG/` sur le serveur. Après une modification : `leqg reload`.
Une valeur invalide n'empêche jamais le serveur de démarrer : la valeur par défaut est utilisée et un
avertissement en français dit quoi corriger.

| Fichier | Contenu |
|---|---|
| `config.yml` | Préfixe des messages, sauvegarde auto, multiplicateur des coûts selon le nombre de joueurs, lien du guide, Discord. |
| `chapitres.yml` | Les 5 chapitres : textes, objets des offrandes, quantités, Rites, récompenses, HUD. |
| `brume.yml` | Règles et effets de la Brume, carte, ouverture et bordure du Nether, messages. |
| `pnj.yml` | Gardiens : apparence, dialogues, indices par chapitre. |
| `quetes.yml` | Quêtes des Gardiens. |
| `marchand.yml` | Orvin : fréquence de passage, offres par chapitre. |
| `coffres.yml` | Coffres de Brume : probabilité, butin, Pages perdues d'Aldric. |
| `evenements.yml` | Nuits de Brume. |
| `chat.yml` | Chat de proximité, préfixe global, filtre d'insultes, message de transparence. |
| `voix.yml` | Talkie-walkie (recette, fréquences, effet radio), écoute admin, mute vocal. |
| `data.yml` | **L'état de la partie.** Ne pas modifier à la main pendant que le serveur tourne. |

Les réglages des tombes (GravesX) et du vocal (Simple Voice Chat) viennent du pack serveur : voir le guide
de déploiement.

---

## 6. Sauvegardes et remise à zéro

- **Sauvegardes** : les scripts de sauvegarde et de restauration sont expliqués dans le guide de
  déploiement. Fais-en une avant chaque grosse étape (Nether, Dragon).
- **Remettre la partie à zéro** (garder le monde) : `leqg reset confirmer`, puis **redémarrer** le serveur.
  Chapitre 1, 0 Lueur, Brume partout ; le Sanctuaire est reconstruit au démarrage et les Gardiens repartent
  de zéro. Les constructions des joueurs restent dans le monde.
- **Repartir d'un monde tout neuf** : arrêter le serveur, supprimer les dossiers `world`, `world_nether`,
  `world_the_end` et le fichier `plugins/LEQG/data.yml`, puis redémarrer. Le premier démarrage d'un monde
  neuf prend environ une minute (recherche de l'emplacement et construction du Sanctuaire).

---

## 7. Après la victoire

Quand le Dragon tombe, la Brume disparaît pour de bon : le monde entier est libre, la bordure du Nether
est retirée et les noms des héros sont gravés au Sanctuaire. Le serveur peut continuer en survie libre
aussi longtemps que vous voulez.
