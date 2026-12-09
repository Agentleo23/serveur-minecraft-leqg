# 🛠 Guide de l'admin — « LEQG — Survie »

Ce guide sert pendant la partie. La mise en ligne est expliquée dans
[DEPLOIEMENT-MINESTRATOR.md](DEPLOIEMENT-MINESTRATOR.md) (Minestrator) ou
[DEPLOIEMENT-JELASTIC.md](DEPLOIEMENT-JELASTIC.md) (Jelastic), et ce que savent les joueurs dans
[GUIDE-JOUEUR.md](GUIDE-JOUEUR.md) et [REGLEMENT.md](REGLEMENT.md). L'idée du serveur est résumée dans
[CONCEPT.md](CONCEPT.md).

LEQG — Survie, c'est une survie Minecraft normale, entre potes : les règles sont celles du jeu (PvP activé,
phantoms, Nether et End ouverts dès le début). Le plugin LEQG 2.2.1 ajoute le tableau à droite de l'écran, la liste
des joueurs aux couleurs du QG, l'accueil, le réglage du sommeil, le chat et le vocal de proximité, le talkie-walkie,
les outils de l'admin, et un salon de **mini-jeux** à part, qui ne touche jamais à la survie (§ 9). Les tombes viennent du plugin GravesX, la carte web du plugin squaremap et la pré-génération
du monde du plugin Chunky.

Les commandes `/leqg …` marchent en jeu (si tu es **op**, l'opérateur du serveur) **et** depuis la console du
serveur, sans le `/` (sauf `leqg voix test`, qui se fait en jeu). Sur Jelastic, la console, c'est le **Web SSH** du
conteneur : `rcon-cli "leqg diag"` envoie **une** commande (entre guillemets), et `rcon-cli` tout seul ouvre une
console interactive (quitter : Ctrl+D). En console, les réponses sont en texte simple, sans couleurs.

> **Sur Minestrator**, la console, c'est l'onglet **Console** du panneau : tape les commandes sans « / » ni
> `rcon-cli` (`leqg diag`, `op TonPseudo`). Il n'y a pas de Web SSH : les commandes de terminal de ce guide (`diff`,
> `bash …`) n'y existent pas. Les fichiers (`/data/…` ici) s'ouvrent dans l'onglet **Fichiers**, depuis la
> racine du serveur (`/data/plugins/LEQG/` devient `plugins/LEQG/`), et les sauvegardes sont celles de SmartBackup™
> (onglet **Sauvegardes**), sans les scripts `leqg-sauvegarde.sh` et `leqg-restauration.sh`. La console du panneau
> peut afficher « ? » à la place des accents et des symboles (✔ ✘ ⚠) : `logs/latest.log` (onglet **Fichiers**)
> montre les vrais caractères. Le serveur y reste allumé en permanence ([guide Minestrator](DEPLOIEMENT-MINESTRATOR.md)).

---

## 1. Avant la première session

1. **Le serveur va bien** : `leqg diag` doit finir par **« Tout est en ordre ✔ »**, et `leqg info` afficher
   « Édition : LEQG — Survie (plugin 2.2.1) ».
2. **Le monde a ses datapacks** (les fichiers qui changent la génération du monde : grandes montagnes et vallées,
   donjons et tavernes, nouveaux villages et tours) : `datapack list` dans la console doit citer les trois fichiers
   du guide d'installation, `file/Dungeons and Taverns v6.2.0.zip`, `file/t_and_t-datapack-26.3.zip` et
   `file/tectonic-datapack-3.0.29.zip`. S'il en manque, le monde a été créé sans eux : avant de jouer, repars d'un
   monde tout neuf (§ 6) avec les trois fichiers dans `world/datapacks`. Une fois la partie commencée, ne les retire
   plus : sans Tectonic, le terrain des endroits encore jamais visités ne raccorderait plus avec l'ancien (des
   falaises nettes).
3. **Deviens op** une fois : dans la console, `op TonPseudo` (pseudo exact ; sur Jelastic : `rcon-cli op TonPseudo`).
   Réponse : « Made TonPseudo a server operator ».
4. **Inscris tes amis** sur la liste blanche : en jeu, `/whitelist add Pseudo` pour chacun (immédiat, sans
   redémarrage ; dans la console : `whitelist add Pseudo`). Les ops entrent toujours. Sur Jelastic, ne mets
   **jamais** les variables `OPS` ou `WHITELIST` : un seul pseudo mal écrit empêche le serveur de démarrer (voir le
   guide de déploiement).
5. **Tes amis** ont installé le pack joueur et lu le guide et le règlement. Le règlement explique que les admins
   peuvent écouter le vocal : il est obligatoire de prévenir les joueurs.
6. **Pré-génère le monde** avec Chunky avant d'inviter tes amis (§ 7) : l'exploration sera plus fluide et la carte
   web déjà remplie. Donne-leur ensuite l'adresse de la carte (§ 7).

Pendant la partie, **tu n'as rien à faire** : LEQG sauvegarde tout seul (toutes les 60 s, et à l'arrêt), et
Minecraft sauvegarde le monde. Sur Minestrator, le serveur reste allumé ; sur Jelastic, allume-le avant chaque
session et éteins-le après.

Les règles sont celles de Minecraft 26.3 : PvP activé (pour le couper : `/gamerule pvp false`), phantoms comme
d'habitude, Nether et End ouverts dès le début. Le sommeil aussi : tout le monde doit dormir pour passer la nuit
(LEQG le repose à chaque démarrage ; c'est réglable dans `survie.yml`, § 5).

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

`/ecoute` se fait en jeu (la console lit déjà tout le chat) ; `/mute` et `/unmute` marchent aussi depuis la console.

**L'écoute**
- Pendant l'écoute, la barre d'action (le texte au-dessus de la barre d'objets) affiche **🎧 Écoute** et le nom de
  ceux qui parlent au micro (🎙), à une demi-seconde près. Elle passe après les autres messages (talkie-walkie,
  mute…), qui restent lisibles environ 3 s avant qu'elle revienne.
- Tu entends une seule fois chaque voix : à moins de 25 blocs (la portée du vocal, 4 blocs pour un joueur qui
  chuchote), c'est la proximité normale, sans doublon ; plus loin, c'est l'écoute qui te l'apporte. Pour
  entendre, il te faut le mod Simple Voice Chat sur ton jeu, connecté au vocal : sinon `/ecoute` ne couvre que le
  chat écrit, et la commande te le dit (« Tu n'as pas le mod vocal : seul le chat écrit te parvient. », ou « Ton
  mod vocal n'est pas connecté… »).
- Les messages privés (`/msg`, `/tell`, `/w`) et les messages d'équipe (`/teammsg`) te sont aussi copiés pendant
  l'écoute.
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

### Expulser, bannir, avertir (depuis la 2.4.1)

En jeu (si tu es op) ou dans la console Minestrator (sans « / ») :

| Commande | Effet |
|---|---|
| `/kick <joueur> [raison]` | Il est déconnecté avec un écran « ✖ Tu as été expulsé du QG », qui dit par qui et pourquoi. Il peut revenir tout de suite. Alias `/expulser`. |
| `/ban <joueur> [durée] [raison]` | Ban **temporaire** avec une durée (`30m`, `2h`, `3j`, `1j12h`…), **définitif** sans durée (ou avec `definitif`). Marche aussi sur un joueur **hors ligne** (déjà venu une fois). Alias `/bannir`. |
| `/unban <joueur>` | Lève le ban (aussi `/pardon`, comme dans Minecraft, `/deban`). |
| `/warn <joueur> <raison>` | Un **avertissement** : un titre « Attention ! » au milieu de son écran avec la raison en dessous, un son et un message « ⚠ Avertissement de … » (raison, numéro de l'avertissement). Hors ligne, il le voit à sa prochaine connexion. Alias `/avertir`. |
| `/sanctions <joueur>` | Son historique : avertissements, expulsions, bans, mutes (date, par qui, raison), et ce qui est en cours (« ⛔ Banni encore 2 jours et 3 heures »). |
| `/warns <joueur>` · `/warns retirer <joueur> [tout]` | Ses avertissements valables · retirer le dernier (ou tous). Un avertissement retiré reste dans l'historique, marqué « [retiré] ». |

Exemples : `kick Bob arrête de spammer`, `ban Bob 3j grief de la base de Léa`, `ban Bob 3 jours grief` (la durée
peut aussi s'écrire en deux mots), `ban Bob triche` (définitif), `unban Bob`, `warn Bob insultes dans le chat`.

- Donne toujours **un pseudo** : les sélecteurs de Minecraft (`@a`, `@p`…) sont refusés par ces commandes, pour
  qu'on ne sanctionne jamais tout le monde (ni soi-même) par erreur. Un pseudo jamais venu sur le serveur est refusé
  aussi (« Joueur inconnu ») ; les majuscules ne comptent pas (`ban bob` bannit Bob).
- La raison est gardée telle quelle, en texte : les codes de couleur `§` sont retirés et elle est coupée à
  200 caractères.

- **Ce que voit le joueur banni** : « ⛔ Tu es banni du QG », la raison, qui l'a banni, la durée du ban, « Il te reste
  2 jours et 3 heures » en gros, « Fin du ban : jeudi 3 décembre à 14 h 30 » (heure de Paris), et le même écran s'il
  essaie de revenir. À la fin, il peut revenir tout seul : rien à faire. Un ban définitif dit « Durée du ban : définitif ».
- **Annonce** : tout le monde lit « ✖ Bob a été expulsé du QG. » ou « ⛔ Bob a été banni du QG pour 3 jours. »,
  **sans la raison** (elle n'est montrée qu'au joueur concerné, et à toi) : on reste entre potes, personne n'est
  humilié en public. Les avertissements ne sont pas annoncés. Tout se règle dans `moderation.yml` (`sanctions.annonces`).
- **Les bans vont dans la liste de bans de Minecraft** (`banned-players.json`), avec leur date de fin : ils tiennent
  même si LEQG est retiré. L'historique est dans `plugins/LEQG/sanctions.yml` (ne le modifie pas pendant que le
  serveur tourne).
- `/kick` et `/ban` **remplacent ceux de Minecraft**, en jeu comme dans la console. Ceux de Minecraft restent
  (`minecraft:kick`, `minecraft:ban`) et leurs écrans sont, eux aussi, traduits aux couleurs du QG.
- On ne peut pas se sanctionner soi-même, et **un admin (op) ne peut être sanctionné que par un autre admin** (ou la
  console). Un **bloc de commande** peut expulser ou bannir un pote, mais jamais un admin (pas de piège sur une
  plaque de pression).
- **Sanctions automatiques** (désactivées au départ) : dans `moderation.yml`, `sanctions.seuils.actif: true`, puis par
  exemple 3 avertissements → expulsion, 5 → ban d'un jour. `leqg reload` pour appliquer.
- Les mutes (`/mute`) apparaissent aussi dans `/sanctions`.

### La maintenance (depuis la 2.4.1)

Pour travailler tranquille sur le serveur sans que personne n'entre (mise à jour, réglages, réparation) : le
serveur reste allumé, mais **seuls les ops** (et les joueurs que tu autorises) peuvent entrer. Les autres voient un
bel écran « ⚒ Le QG est en maintenance », avec la raison et l'heure de retour, et la liste des serveurs l'annonce.
**La liste blanche de Minecraft n'est pas touchée.**

| Tu tapes | Ce qui se passe |
|---|---|
| `maintenance 30m mise à jour` | Maintenance de 30 minutes, raison « mise à jour ». À la fin, elle se lève **toute seule** (« ✔ Fin de la maintenance : le QG est rouvert à tout le monde ! »). Durées : `30s`, `15m`, `1h`, `2h30`, `1j`… |
| `maintenance indeterminee travaux` (ou `maintenance` + une raison, ou `maintenance on`) | Sans heure de fin : jusqu'à `maintenance off`. |
| `maintenance off` | Rouvre le serveur à tout le monde (annoncé). |
| `maintenance` (ou `maintenance etat`) | Où en est la maintenance : depuis quand, par qui, la raison, qui peut entrer. |
| `maintenance autoriser Bob` · `maintenance retirer Bob` | Laisser entrer un ami pendant la maintenance (pour t'aider à tester) · ne plus le laisser entrer. |

**Choisir aussi ce que fait le serveur : `leqg maintenance`** (en jeu : `/leqg maintenance` ; `maintenance` continue
de marcher comme avant). En jeu, sans rien après, un **menu** s'ouvre : d'abord la **durée** (15 minutes, 30 minutes,
1 heure, 2 heures, durée indéterminée), puis **ce que fait le serveur** :

| Choix (menu) | En texte (console ou chat) | Ce qui se passe |
|---|---|---|
| **Rester allumé** (porte) | `leqg maintenance 1h` ou `leqg maintenance 1h rester travaux` | Comme `maintenance 1h` : le serveur reste allumé, c'est le mode « liste blanche » : annonce, 10 secondes, puis seuls les ops et les autorisés restent. |
| **Redémarrer** (répéteur) | `leqg maintenance 1h redemarrer mise à jour` | Compte à rebours d'**1 minute** annoncé à tous (« Maintenance et redémarrage du serveur dans 1 minute »). À zéro, la maintenance commence, les joueurs partent avec l'écran de maintenance (les ops avec « Le serveur redémarre… »), puis le serveur s'arrête et Minestrator le relance tout seul : **il redémarre en maintenance**, jusqu'à la fin prévue. Le bon choix pour une mise à jour de LEQG. |
| **Arrêter** (bloc de redstone) | `leqg maintenance indeterminee arreter` | Pareil, mais « Maintenance et arrêt » : le serveur s'arrête. **Attention, sur Minestrator** : il relance tout seul un serveur arrêté par LEQG, donc le serveur revient… en maintenance. Pour qu'il reste vraiment éteint : bouton **Arrêter** du panneau. |

- **Le compte à rebours** de « redémarrer » ou « arrêter » dure 1 minute ; en texte, tu peux en donner un autre juste
  après le mot : `leqg maintenance 1h redemarrer 10m mise à jour` (10 minutes ; il faut l'unité : `30s`, `5m`, `1h`).
  Il s'annule comme les autres : `leqg redemarrer annuler` (« ✔ Maintenance et redémarrage du serveur annulés »).
- **La durée vient toujours en premier** (`30m`, `1h`, `2h30`, `2 heures`, `indeterminee`), puis le choix, puis la
  raison. `leqg maintenance arreter` tout seul est refusé exprès (on le confondrait avec « lever la maintenance ») :
  pour rouvrir, c'est `leqg maintenance off`.
- **La maintenance tient après chaque redémarrage tant que son heure de fin n'est pas passée**, quel que soit le
  chemin (rester allumé, redémarrer, arrêter, `leqg redemarrer … maintenance`), et même après un plantage : elle
  est écrite sur le disque (`etat-maintenance.yml`) avant que quiconque parte. Si sa fin tombe pendant que le
  serveur est éteint, elle est levée au démarrage (« La maintenance devait finir pendant que le serveur était
  arrêté : elle est levée »). Indéterminée : jusqu'à `maintenance off`.
- `leqg maintenance off`, `etat`, `autoriser Bob`, `retirer Bob`, `aide` : comme `maintenance …`. Dans l'autre sens,
  `maintenance 1h redemarrer …` (ou `arreter`, `rester` juste après la durée) fait la même chose que
  `leqg maintenance 1h redemarrer …` : le mot n'est pas pris pour la raison.
- Si tu choisis « rester allumé » pendant un compte à rebours qui devait finir en maintenance, ce compte à rebours
  est retiré sans annonce « annulée » : les joueurs lisent seulement que le serveur passe en maintenance.

- **Quand tu l'actives** : tout le monde lit « ⚒ Le serveur passe en maintenance dans 10 secondes » (avec la durée et
  la raison) et un compte à rebours s'affiche (barre rouge en haut, titre au milieu). À zéro, les joueurs qui ne
  sont ni ops ni autorisés sont déconnectés avec l'écran de maintenance. Ceux qui étaient **aux mini-jeux rentrent
  d'abord en survie** avec leurs affaires, et une **partie de Loup-Garou est mise en pause** (l'organisateur la
  relance avec `/lg reprendre` après). Le délai se règle dans `moderation.yml` (`maintenance.compte-a-rebours`, 0 =
  tout de suite).
- **La maintenance tient après un redémarrage** (elle est gardée dans `plugins/LEQG/etat-maintenance.yml`) : tu peux
  arrêter, mettre à jour, redémarrer, vérifier tranquillement, puis `maintenance off`. Au démarrage, la console le
  rappelle : « ⚒ Le serveur est EN MAINTENANCE … Pour rouvrir : maintenance off ». `leqg diag` a une ligne
  « Maintenance ACTIVE » (ce n'est pas une erreur).
- **Dans la liste des serveurs** (Multijoueur) : « LEQG ⚒ En maintenance » et « Merci de patienter : retour dans 25
  minutes » (ou « durée indéterminée »), et un texte rouge « ⚒ Maintenance » à la place du nombre de joueurs. Ce
  texte rouge veut dire « version différente » pour Minecraft : un op qui clique quand même sur **Rejoindre** entre
  normalement. (Pour le garder caché : `maintenance.version-rouge: false`.)
- Le **menu admin** a un bouton **⚒ Maintenance** (menu principal et partie Serveur) : le même menu que
  `/leqg maintenance` (la durée, puis Rester allumé, Redémarrer ou Arrêter), et **Rouvrir le serveur**.
- **Pendant la maintenance, seuls ceux qui en ont le droit restent** : si tu retires l'op à quelqu'un (`deop Bob`) ou
  son autorisation (`maintenance retirer Bob`) pendant qu'il joue, il part dans la seconde avec l'écran de
  maintenance (rendu en survie d'abord s'il était aux mini-jeux).
- Pour autoriser un ami en permanence, sans commande : sa ligne dans `moderation.yml`
  (`maintenance.autorises: [Bob]`), puis `leqg reload`.

### Les écrans de déconnexion

Tous les écrans qu'un joueur peut voir en étant refusé ou déconnecté sont en français, aux couleurs du QG : un
en-tête « LEQG — le QG des potes », un trait, le message, et en bas le lien Discord si tu l'as mis dans `config.yml`
(`discord: "…"`). Il y en a pour la maintenance, l'expulsion, le ban temporaire et définitif, la **liste blanche**
(« 🔒 Tu n'es pas sur la liste des invités », au lieu de « You are not whitelisted on this server! »), le **serveur
plein**, l'**inactivité** (si `player-idle-timeout` est réglé), une connexion **ailleurs** avec le même compte, et
l'arrêt du serveur. Tous les textes se modifient dans `moderation.yml` (section `ecrans`) ; l'au revoir de l'arrêt
reste dans `config.yml` (`message-arret`), placé dans le même cadre.

---

## 3. Toutes les commandes

Tape `/leqg` (ou `/lq`, ou `/leqg aide`) pour l'aide : elle liste les commandes que tu as le droit d'utiliser. La
touche Tab propose la suite de chaque commande.

### L'administration (`/leqg`)
| Commande | Effet |
|---|---|
| `leqg info` | État du serveur : édition et version du plugin, mondes de survie et point d'apparition (« Spawn : world X Y Z »), sommeil, nombre de joueurs qui voient le tableau à droite ou l'ont masqué, joueurs en ligne, déjà venus et muets, modules, date de construction du pack installé. |
| `leqg diag [section]` | Bilan de santé, qui doit finir par « Tout est en ordre ✔ » (§ 4). |
| `leqg debug [module] [on\|off]` | Journal détaillé d'un module (§ 4). |
| `leqg reload` | Relit `config.yml`, `survie.yml`, `chat.yml`, `voix.yml`, `minijeux.yml`, `loupgarou.yml`, `moderation.yml` et `discord.yml` (§ 5, § 11) et repose le pourcentage de dormeurs sur les mondes de survie. Réponse : « Configuration rechargée. » ; si un fichier a une erreur (syntaxe YAML, fichier illisible), la réponse le dit tout de suite : « Configuration rechargée, mais un fichier a un problème : » suivi du fichier, de la ligne fautive et de ce qui est utilisé à la place (les valeurs par défaut). Une partie de mini-jeu déjà commencée garde les réglages de son lancement ; les nouveaux valent pour les parties suivantes. |
| `leqg save` | Écrit tout de suite `data.yml` (joueurs déjà venus, mutes, choix `/hud` de chacun). Le monde, lui, est sauvegardé par Minecraft (`save-all`). |
| `leqg redemarrer <durée> [redemarrer\|arreter\|maintenance [durée]] [raison]` | Compte à rebours annoncé à tous, puis sauvegarde et redémarrage, arrêt ou maintenance (voir « Redémarrer le serveur » plus bas). `leqg redemarrer` seul : en jeu, le menu ; dans la console, où en est le compte à rebours. `leqg redemarrer annuler` : l'annuler. |
| `leqg maintenance [durée] [rester\|redemarrer\|arreter] [raison]` | La maintenance, en choisissant si le serveur reste allumé, redémarre ou s'arrête (§ 2) ; en jeu sans rien après : le menu. `leqg maintenance off` pour rouvrir. |
| `leqg maj [verifier\|installer [durée]\|annuler]` | La mise à jour automatique de LEQG (depuis la 2.13.2, voir « La mise à jour automatique » plus bas) : où on en est ; regarder tout de suite s'il y a une nouvelle version ; l'installer maintenant (10 secondes si personne ne joue, sinon 5 minutes de compte à rebours, ou la durée donnée) ; refuser celle qui attend. |
| `leqg menu` (ou `/admin`) | Le menu admin en jeu (voir « Le menu admin » plus bas). `leqg menu joueurs`, `serveur`, `monde`, `liste`, `maintenance`, `redemarrer` ou `leqg menu Pseudo` ouvrent directement une partie. |
| `maintenance …`, `kick`, `ban`, `unban`, `warn`, `sanctions`, `warns` | La maintenance et les sanctions (§ 2). |
| `leqg chat [info\|filtre <texte>]` | État du chat et test du filtre (§ 2). |
| `leqg minijeux <info\|jeux\|lancer\|arreter\|envoyer\|renvoyer\|ouvrir\|fermer\|salon regenerer>` | Les mini-jeux (§ 9) : qui est où, les parties et les files, ouvrir ou fermer les départs, envoyer un joueur au salon ou le renvoyer en survie (`renvoyer tous`). |
| `leqg lg [etat\|arreter\|nettoyer]` | Le Loup-Garou (§ 10) : où en est la partie (avec les rôles, sauf si tu joues), l'arrêter, retirer les objets du jeu oubliés et les tombes de décor d'une partie finie. |
| `leqg coffre <joueur> [liste\|voir <session> [ender]\|rendre <session>\|liberer]` | Les coffres de survie d'un joueur (§ 9) : la liste, une copie en lecture seule, rendre un coffre choisi, sortir de quarantaine. Marche aussi en mode sécurité. |
| `leqg discord [diag\|secret [nouveau]\|debloquer\|liens\|delier <pseudo>]` | Le lien avec le bot Discord (§ 11) : est-il allumé, le bot passe-t-il, requêtes refusées, comptes liés et stats ; où est le mot de passe du bot (jamais affiché en entier) ; en fabriquer un nouveau ; lever le blocage d'une adresse (et des liaisons après trop de codes faux) ; qui est lié à qui ; délier un joueur (il est prévenu en jeu). |
| `leqg voix [info\|test]` | État du vocal : Simple Voice Chat et sa portée (« Distance vocale 25 blocs, chuchotement 4 blocs »), recette du talkie-walkie en place, joueurs connectés au vocal (avec ou sans le mod), radios allumées, transmissions, sons de la radio (« Sons de la radio : « clic » (60 ms) au début et « clic » (285 ms) à la fin, volume 0.18 (15 dB plus bas qu'une voix normale) »). `test` te joue les sons du talkie-walkie (en jeu) : ton clic d'appui et le son de début, puis, une seconde après, le son de fin et ton clic de fin — ce qu'entendent ceux qui t'écoutent. |

Les commandes de l'ancienne édition « La Brume » n'existent plus, remise à zéro de la partie comprise :
`leqg reset` répond « Sous-commande inconnue ».

### Les commandes des joueurs
| Commande | Effet |
|---|---|
| `/hud` | Masque ou réaffiche le tableau à droite de l'écran (aussi `/hud on`, `/hud off`). Le choix est gardé d'une connexion à l'autre. |
| `/skins`, `/skin` | (plugin SkinsRestorer, depuis la 2.3.1) Changer de skin en jeu : `/skins` ouvre le menu (skins conseillés, et ceux que tu ajoutes avec `sr createcustom <nom> <pseudo ou lien>` dans la console), `/skin set <pseudo>`, `/skin clear`. Réglages : `plugins/SkinsRestorer/config.yml` puis `sr reload`. |
| `/nouveautes` (ou `/patchnote`) | Les notes de la dernière mise à jour (depuis la 2.13.2) : après chaque mise à jour, chaque ancien joueur voit une fois, à sa connexion, un écran avec ce qui a changé et un bouton **OK** (pas un tout nouveau joueur, qui a la bienvenue ; jamais aux mini-jeux ni pendant une partie de Loup-Garou : à son retour en survie). Les mêmes notes partent toutes seules dans #serveur-minecraft sur le Discord, une fois par version, si le lien avec le bot est allumé (§ 11). `/nouveautes` rouvre l'écran, `/nouveautes tout` montre les 3 dernières versions. Admin, console : `nouveautes etat [joueur]` dit si la version a ses notes, si elles sont envoyées au Discord, et qui les a vues. Mémoire : `plugins/LEQG/patchnotes/` (`annonces.yml`, `vus.yml`, écrits par le plugin). Les notes elles-mêmes sont dans le plugin : rien à régler. |
| `/couleur` | La couleur de chacun sur la barre de repérage (les points au-dessus de la barre d'expérience) ; la même couleur est devant chaque pseudo dans la liste (Tab). `/couleur <couleur>` change la sienne si elle est libre. Chaque joueur reçoit une couleur libre à sa première venue (gardée dans `data.yml`, `couleurs-repere`). |
| `/g <message>` | Parler à tout le serveur, comme un message qui commence par `!`. Alias `/global`, `/crier`. |
| `/radio` | Le talkie-walkie : `/radio on`, `off`, `freq <1–99>`, `menu`, `info` ; `/radio` seul donne l'aide, avec la recette (un bâton au-dessus d'une planche de n'importe quel bois, dans l'inventaire ou à l'établi). Alias `/talkie`. |
| `/radio donner [joueur] [fréquence]` | (Admin) Donner un talkie-walkie. Depuis la console, le joueur est obligatoire. |
| `/msg`, `/tell`, `/w` | Les messages privés de Minecraft (copiés aux admins en écoute, § 2). |
| `/minijeux` (ou `/qg minijeux`, `/mj`) | Partir au salon des mini-jeux, après 5 secondes sans bouger (§ 9). Au salon : ouvre le menu des jeux. |
| `/survie` (ou `/qg survie`) | Rentrer en survie avec toutes ses affaires, là où on était. |
| `/lg`, `/maison`, `/entree`, `/mairie` | Le Loup-Garou en temps réel (§ 10) : déclarer sa maison, son entrée, la mairie ; `/lg creer\|rejoindre\|lancer\|quitter\|role\|etat\|vote\|choix\|regles`, et pour l'organisateur `/lg pause\|reprendre\|annuler\|arreter`. |
| `/qg jeux\|rejoindre <jeu>\|quitter\|regarder` | Au salon : le menu, entrer dans la file d'un jeu, quitter sa partie, regarder une partie en spectateur. |

Un joueur qui n'est pas op et tape `/leqg` reçoit la liste de ses commandes : `/hud`, `/couleur`, `/g`, `/radio`, `/minijeux`.

### La carte et la pré-génération
Les commandes `squaremap …` (carte web) et `chunky …` (pré-génération) sont au § 7.

### Redémarrer le serveur (compte à rebours)
Pour une mise à jour ou un redémarrage, préviens tout le monde avec un compte à rebours, depuis la console (sans
« / ») ou en jeu (`/leqg redemarrer …`, si tu es op) :

| Tu tapes | Ce qui se passe |
|---|---|
| `leqg redemarrer 10m mise à jour` | Compte à rebours de 10 minutes, avec la raison « mise à jour » (facultative). |
| `leqg redemarrer 30s` · `leqg redemarrer 1h` · `leqg redemarrer 1h30` · `leqg redemarrer 2m30` | 30 secondes · 1 heure · 1 h 30 · 2 min 30 s. Un nombre seul compte en minutes (`leqg redemarrer 10` = 10 minutes). 24 heures au plus. |
| `leqg redemarrer 10m arreter` | À la fin, le serveur **s'arrête** (« Arrêt du serveur dans … »). Sur Minestrator, il le relance quand même tout seul : pour qu'il reste éteint, bouton **Arrêter** du panneau. |
| `leqg redemarrer 10m redemarrer` | À la fin, le serveur **redémarre** (même sans le mot, c'est le choix par défaut). |
| `leqg redemarrer 10m maintenance 1h travaux` | À la fin, le serveur **reste allumé et passe en maintenance** pour 1 heure (« Maintenance du serveur dans … ») : les joueurs partent avec l'écran de maintenance, les ops restent. Sans durée après `maintenance` : durée indéterminée (jusqu'à `maintenance off`). La maintenance tient si le serveur redémarre ensuite. |
| `leqg redemarrer` | En jeu : le **menu** (durée du compte à rebours : 30 secondes à 30 minutes, puis **Redémarrer**, **Arrêter** ou **⚒ Maintenance** et sa durée ; il montre aussi le compte à rebours en cours et **Annuler**). Dans la console (ou `leqg redemarrer etat`) : où en est le compte à rebours (temps restant, qui l'a lancé, raison, ce qui se passe à la fin). |
| `leqg redemarrer annuler` | L'annule ; tout le monde lit « ✔ Redémarrage du serveur annulé : on continue de jouer ! » (ou « Maintenance du serveur annulée », « Maintenance et redémarrage du serveur annulés »). |

**La règle des mots** : seul le **premier mot après la durée** est lu comme le choix (`redemarrer`, `arreter`,
`maintenance` ; avec ou sans accents) ; tout le reste est la raison. `leqg redemarrer 15m mise à jour` marche donc
comme avant. Si ta raison commence justement par l'un de ces mots, écris d'abord le choix :
`leqg redemarrer 10m redemarrer arrêt des fermes` (raison « arrêt des fermes »), sinon `arrêt` serait pris pour le
choix. Pour un redémarrage ou un arrêt **en maintenance** (le serveur revient fermé), c'est `leqg maintenance 1h
redemarrer` (§ 2).

- **Ce que voient les joueurs** : un message dans le chat au départ (« ⚠ Redémarrage du serveur dans 10 minutes. Raison :
  mise à jour »), puis à 15, 10, 5, 2 et 1 minutes, 30 et 10 secondes, et 5, 4, 3, 2, 1 (seulement les moments
  plus courts que la durée choisie), avec un petit son. Une barre en haut de l'écran montre le temps qui reste
  (« Redémarrage du serveur dans 4:32 »), et les 10 dernières secondes s'affichent en grand au milieu de l'écran. Un joueur
  qui arrive pendant le compte à rebours voit la barre et le temps restant. Chaque annonce s'écrit aussi dans la
  console.
- **Deux fois de suite** : un nouveau `leqg redemarrer …` remplace le compte à rebours en cours (« ⚠ Changement :
  Redémarrage du serveur dans 2 minutes. ») ; la réponse te dit combien il restait à l'ancien.
- **À zéro** : LEQG sauvegarde ses données (`data.yml`), ceux qui sont aux mini-jeux rentrent en survie avec leurs
  affaires, chaque joueur est déconnecté avec « Le serveur redémarre, reviens dans une minute ! », le monde est
  sauvegardé, puis le serveur s'arrête.
- **Sur Minestrator, il repart tout seul** : Minestrator relance un serveur que le plugin a arrêté (il croit à un
  plantage), en une minute environ, sans que tu touches à rien. C'est pour ça que les annonces disent
  « Redémarrage » (`fin: redemarrage` dans la section `redemarrage` de `config.yml`, la valeur par défaut depuis la
  2.4.1). La console le rappelle : « Le serveur s'arrête pour redémarrer : Minestrator le relance tout seul dans un
  instant ». Pour **vraiment** arrêter le serveur (maintenance, fin de l'abonnement), c'est le bouton **Arrêter** du
  panneau, pas `leqg redemarrer`.
- **Si ton hébergeur ne relance pas le serveur tout seul** (par exemple Docker sans `restart: unless-stopped`), mets
  `fin: arret` dans la section `redemarrage` de `config.yml` (§ 5), puis `leqg reload` : les annonces disent alors
  « Arrêt du serveur dans … », les joueurs partent avec « Le serveur s'arrête pour un moment… » et tu relances le
  serveur toi-même. Pour savoir si c'est ton cas, essaie une fois `leqg redemarrer 10s` quand personne ne joue : si
  le serveur revient sans que tu touches à rien, garde `redemarrage`.
- **Mettre LEQG à jour sans couper le jeu** (depuis la 2.4.1) : remplace `plugins/LEQG.jar` (et `leqg-pack.txt`)
  **serveur allumé**, puis `leqg redemarrer 15m mise à jour` : la nouvelle version démarre au redémarrage. Ça marche
  parce que LEQG lit tout son fichier en mémoire au démarrage (la console l'écrit : « LEQG en mémoire : … classes et
  … fichiers lus en … ms : LEQG.jar peut être remplacé serveur allumé ») ; il ne relit plus jamais le jar ensuite,
  ni pour `leqg reload`, ni à l'arrêt. Tant que le redémarrage n'a pas eu lieu, `leqg diag` affiche
  « ℹ Nouvelle version de LEQG posée (x.y.z) : elle sera active au prochain redémarrage » (et tu le lis aussi en
  te connectant, si tu es op) ; « ne se lit pas encore (copie en cours ?) » veut dire que l'envoi n'est pas fini (ou que le fichier est abîmé :
  chaque fichier du jar est vérifié), « Version PLUS ANCIENNE » que tu t'es trompé de fichier ; un jar posé dans
  `plugins/update/` est signalé aussi. À la fin du compte à rebours, si `LEQG.jar` est absent ou illisible, le
  redémarrage est repoussé de 15 secondes (admins et console prévenus), puis annulé au bout de 2 minutes : le serveur
  ne redémarre jamais sans LEQG.
  **Seulement pour `LEQG.jar`** : les autres plugins se remplacent serveur arrêté. Pour passer d'une 2.4.0 (ou plus
  ancienne) à la 2.4.1, voir le guide d'installation, § 14 (dossier `plugins/update/` de Paper, ou serveur arrêté).
- Les annonces, la barre et le titre disent **ce qui va se passer** : « Redémarrage », « Arrêt », « Maintenance »,
  « Maintenance et redémarrage » ou « Maintenance et arrêt » du serveur dans …
- Le menu admin a les mêmes boutons (1, 5, 10 et 15 minutes, et Annuler) dans sa partie **Serveur**, et un bouton
  **Choisir : redémarrer, arrêter, maintenance** (boussole) qui ouvre le menu de `/leqg redemarrer`.

### La mise à jour automatique (depuis la 2.13.2)

LEQG regarde toutes les 3 heures s'il existe une nouvelle version (le fichier `dist/maj/derniere.json` publié avec le
pack). S'il y en a une qui s'installe toute seule, il la télécharge, la vérifie (empreinte SHA-256, taille, nom et
version du plugin), garde la version actuelle dans `plugins/LEQG/maj/precedente/` (avec `version.txt`) et pose la
nouvelle dans `plugins/update/LEQG.jar`. Les admins connectés sont prévenus (« La 2.x.y de LEQG est prête : elle
s'installera toute seule dès que plus personne ne joue… »), et de nouveau à chaque connexion tant qu'elle attend.

- **Quand le serveur redémarre** : dès qu'il est vide depuis une minute, avec un compte à rebours de 10 secondes
  (annulé si quelqu'un se connecte). Jamais pendant une maintenance, un compte à rebours déjà lancé, une partie de
  mini-jeu ou une partie de Loup-Garou. Avec `redemarrage.fin: arret` (§ 5), pas de redémarrage tout seul : la
  version attend le prochain redémarrage.
- **Les versions « à la main »** (nouveau port, nouveau plugin…) ne sont pas téléchargées : les admins sont prévenus
  une fois en jeu, puis à chaque connexion, avec la phrase qui dit ce qui change ; le guide Minestrator § 14 dit quoi
  faire.
- **Retour en arrière tout seul** : si la nouvelle version plante au démarrage ou qu'un module qui marchait ne
  démarre plus, l'ancienne est remise dans `plugins/update/` et le serveur redémarre dès qu'il est vide. La version
  fautive n'est plus jamais installée toute seule (`leqg maj installer` pour réessayer). `leqg diag` affiche
  « ⚠ Mise à jour automatique : retour en arrière (… → …) » tant qu'elle est la dernière publiée.
- **Jamais de boucle** : une version refusée (`leqg maj annuler`, ou fichier retiré à la main de `plugins/update/`)
  ou qui a mal démarré n'est plus reprise toute seule ; un `LEQG.jar` posé à la main (dans `plugins/` ou
  `plugins/update/`) n'est jamais écrasé.
- **Ce qui part sur internet** : une requête vers `raw.githubusercontent.com` toutes les 3 heures (le jar seulement
  quand il y a une nouvelle version), avec pour seule information « LEQG-maj/<version> ». Rien d'autre.
- **Réglages** (`config.yml`, section `maj:`, puis `leqg reload`) : `auto` (false = coupée), `url` (ne pas toucher),
  `verifier-toutes-les-heures` (1 à 168), `redemarrer` (`""` dès que le serveur est vide, `nuit` seulement à
  `heure-nuit` (heure de Paris), `jamais` : seulement à la main) et `heure-nuit`.
- **Revenir à la main à la version d'avant** : serveur arrêté, copier `plugins/LEQG/maj/precedente/LEQG.jar` à la place
  de `plugins/LEQG.jar`, démarrer. LEQG voit qu'il tourne dans une version plus ancienne qu'au démarrage d'avant : la
  version retirée n'est plus installée toute seule (la suivante, si). Guide Minestrator § 14.
- **Coupée** (`auto: false`) : rien n'est téléchargé tout seul ; `leqg maj verifier` dit seulement s'il existe une
  nouvelle version, `leqg maj installer` l'installe.
- La ligne du pack dans `leqg diag` et `leqg info` ajoute « LEQG mis à jour depuis : la 2.x.y tourne (le pack donnait
  la …) » : c'est normal, `leqg-pack.txt` décrit le pack installé à la main la dernière fois.
- Le bot Discord voit passer les mises à jour comme avant (« jar en attente », puis « mise à jour » au démarrage).

### Le menu admin (`/admin`)
En jeu, si tu es op, **`/admin`** (ou `/leqg menu`) ouvre un menu coffre : clique sur les objets (clic gauche ou
droit ; une touche du clavier au-dessus d'un bouton ne fait rien). Rien ne peut en être retiré (les objets montrés
sont des images), et chaque action est écrite dans la console (`[LEQG] Admin
TonPseudo : …`) et confirmée dans ton chat. Raccourcis : `/admin joueurs`, `/admin serveur`, `/admin monde`,
`/admin liste` (liste blanche) ou `/admin Pseudo` (un joueur connecté). Dans chaque menu : **← Retour** (en bas à
gauche) et **Fermer**.

**Menu principal** : Joueurs, Serveur, Monde, Liste blanche, **⚒ Maintenance** (§ 2) et **🎧 Mode écoute** (le même que `/ecoute` : un clic
pour écouter tout le serveur, un autre pour arrêter ; les joueurs en sont toujours prévenus à leur connexion, comme
avant).

**Joueurs** : une tête par joueur connecté, avec son mode de jeu, sa vie et sa faim, son monde, sa position, son
ping, et s'il est muet ou op. Un clic ouvre son menu :

| Bouton | Effet |
|---|---|
| Aller vers lui (perle de l'Ender) | Tu es téléporté à côté de lui. |
| Faire venir (laisse) | Il est téléporté près de toi (il en est prévenu). |
| Soigner et nourrir (pomme dorée) | Vie, faim et air au maximum, feu éteint (il en est prévenu). |
| Retirer ses effets (seau de lait) | Retire les effets en cours (potions, poison…). |
| Voir son inventaire (coffre) | Son inventaire, sa barre d'objets, son armure et sa main secondaire, **en lecture seule**. **Actualiser** (horloge) les relit. |
| Voir son coffre de l'Ender | Son coffre de l'Ender, en lecture seule. |
| Mode Survie, Créatif, Aventure, Spectateur | Change son mode de jeu (le mode actuel brille ; il en est prévenu). |
| 🎧 Écouter (capteur sculk) | Le même que `/ecoute Pseudo` : tu lis ses messages et entends sa voix, où qu'il soit. Un second clic arrête l'écoute. |
| 🔇 Muter 10 minutes · 1 heure · jusqu'à nouvel ordre | Le même que `/mute` (chat écrit et vocal). Quand il est muet : **Rendre la parole** (`/unmute`). |
| Expulser (porte en fer) | Choisis la raison (les raisons prêtes de `moderation.yml`, ou « Sans raison ») : il est déconnecté avec l'écran « Tu as été expulsé du QG » (§ 2). |
| Bannir (enclume) | Choisis la durée (1 heure, 1 jour, 3 jours, 7 jours, définitivement), puis la raison. Pour lever : `/unban Pseudo`. |
| Avertir (colorant jaune) | Choisis la raison : titre, son et message chez lui, noté dans ses sanctions. |
| Ses sanctions (livre) | Affiche `/sanctions Pseudo` dans ton chat. |

Sur toi-même, se téléporter, expulser, bannir, muter et écouter répondent « C'est toi 😉 ». Donner ou retirer l'op
n'est pas dans le menu, exprès : c'est dans la console (`op` / `deop`).

**Serveur** : l'**état du serveur** (TPS, mémoire, joueurs, depuis quand il est allumé, versions ; un clic
l'actualise), le **compte à rebours** (Redémarrage dans 1, 5, 10 ou 15 minutes, Annuler ; **Choisir : redémarrer,
arrêter, maintenance** ouvre le menu de `/leqg redemarrer` ; pour une raison : `leqg redemarrer 30m mise à jour`), **Sauvegarder maintenant** (le monde avec `save-all`, et l'état de LEQG),
**Diagnostic** (lance `leqg diag` ; le menu se ferme pour que tu lises le bilan dans le chat) et **Recharger LEQG**
(`leqg reload`).

**Monde** (la Surface où tu es) : **Jour**, **Nuit**, **Beau temps**, **Pluie**, **Orage**, la **difficulté**
(Paisible, Facile, Normale, Difficile ; pour la Surface, le Nether et l'End, et gardée quand le serveur redémarre),
et, si Chunky est installé, la **pré-génération** : en pause d'un clic (`chunky pause`) ou reprise (`chunky
continue`).

**Liste blanche** : activée ou désactivée (un clic, puis confirmation), les joueurs inscrits (un clic pour en
retirer un, avec confirmation) et, en bas, les joueurs connectés qui ne sont pas inscrits (un clic les inscrit).
Pour un ami qui n'est jamais venu : `whitelist add Pseudo` dans la console.

---

## 4. Diagnostic et dépannage

### Les outils
- **`leqg diag`** : bilan de santé complet (serveur, partie, configuration, chaque module). Chaque ligne est
  ✔ (OK), ℹ (info), ⚠ (à surveiller) ou ✘ (problème), et dit quoi faire quand il y a quelque chose à réparer. La
  dernière ligne dit « Tout est en ordre ✔ », ou compte les erreurs et les avertissements.
  - `leqg diag serveur` : versions de Minecraft, de Java et du plugin, le pack installé (« Pack serveur : construit
    le … »), TPS sur 1, 5 et 15 min (20 = parfait), pire tick récent (un tick = un vingtième de seconde de jeu),
    mémoire, plugins (Simple Voice Chat, GravesX, les autres), et pour chaque monde ses chunks chargés (les morceaux
    de 16 × 16 blocs du monde), entités et joueurs.
  - `leqg diag partie` : joueurs déjà venus, muets et en ligne, `data.yml` (taille, dernière sauvegarde, période de
    la sauvegarde automatique), sa copie de secours, mode sécurité (§ 6).
  - `leqg diag coffres` : les coffres de survie des mini-jeux (§ 9) : dossier accessible et place libre, joueurs en
    survie et aux mini-jeux, coffres en cours, orphelins, quarantaines, passages depuis le démarrage, GravesX
    branché. Marche aussi en mode sécurité.
  - `leqg diag minijeux` : le salon (son monde et son dossier), départs ouverts ou fermés, jeux, parties en cours,
    arènes créées et supprimées, temps des mondes, squaremap et Simple Voice Chat.
  - `leqg diag config` : l'état de chaque fichier de réglages `.yml` (OK, recréé, pas en UTF-8, erreur de syntaxe
    avec la ligne et la colonne), ce que les mises à jour du plugin ont fait de chaque fichier (mis à jour, modifié par toi, version
    plus récente à adopter, voir § 5), et les fichiers de La Brume restés là (§ 8).
  - `leqg diag survie`, `chat`, `voice` : un seul module. `survie` montre les mondes de survie, le tableau à droite
    (combien de joueurs le voient ou l'ont masqué), la liste des joueurs, l'accueil et le pourcentage de dormeurs de
    chaque monde. Un nom mal tapé répond « Section inconnue », avec la liste des sections et des modules.
  - `leqg diag perf [secondes]` (3 à 60, 10 par défaut) : mesure ce qui occupe le serveur et la part de LEQG. En
    jeu, le résultat s'affiche dans ton chat ; depuis la console, il s'écrit dans la console à la fin de la mesure.
    Depuis `rcon-cli`, tape `leqg diag perf dernier` quelques secondes après pour le lire (si le profil n'est pas
    fini, la réponse dit dans combien de secondes). Si LEQG prend moins de 5 %, les ralentissements viennent
    d'ailleurs. Paper fournit aussi spark : `/spark tps`, `/spark health`, `/spark profiler`.
  - `leqg diag fichier` : écrit le bilan dans `plugins/LEQG/diagnostics/diag-<date>.txt`. Envoie ce fichier
    à la personne qui t'aide.
- **`leqg debug <module> on`** (`chat`, `voice`, `survie` ou `all`) : journal détaillé du module, dans la console et
  chez toi en jeu. `leqg debug <module> off` pour arrêter, `leqg debug` pour voir ce qui est actif.
  - `chat` : chaque message (proche ou global), avec le nombre de joueurs qui l'ont lu et d'admins en écoute.
  - `voice` : les clics sur le talkie-walkie, les radios allumées et éteintes, chaque transmission (canal, nombre
    d'auditeurs), et les joueurs qui n'ont pas le mod vocal ou ne sont pas connectés au vocal.
  - `survie` n'écrit rien de plus : ses problèmes éventuels apparaissent dans `leqg diag survie`.

### Problèmes courants
| Problème | Que faire |
|---|---|
| Un joueur ne voit pas le tableau à droite | Il l'a peut-être masqué : `/hud` le réaffiche (`leqg info` compte ceux qui l'ont masqué). Le tableau n'apparaît que dans les mondes de survie (la Surface, le Nether et l'End). `leqg diag survie` dit s'il est désactivé pour tout le monde (`tableau.actif` dans `survie.yml`, § 5). |
| La nuit ne passe pas alors que quelqu'un dort | Il faut que **tous** les joueurs de la Surface dorment, comme dans Minecraft de base (ceux qui sont dans le Nether ou l'End ne comptent pas). `leqg diag survie` donne la valeur de chaque monde ; si un `/gamerule` l'a changée, `leqg reload` la remet. |
| Le vocal ne marche pas pour un joueur | Il lui faut le mod (touche **V** en jeu), et avoir fini le petit guide de configuration que la touche **V** ouvre la première fois : tant qu'il n'est pas fini, le mod coupe le vocal et le joueur n'entend personne. Sans le mod, il reçoit un rappel 15 s après sa connexion. `leqg voix info` montre qui l'a. Si personne n'entend rien, vérifier le port **UDP** du vocal : 24454 ouvert sur Jelastic, ou, sur Minestrator, le port dédié de l'onglet **Accès** dans `plugins/voicechat/voicechat-server.properties` (guide de déploiement). |
| Le talkie-walkie ne transmet pas | Il doit être **allumé** (clic droit) et **tenu en main** pour parler. Ceux qui écoutent doivent avoir un talkie allumé sur la **même fréquence** sur eux (inventaire, barre, main secondaire ; pas dans un coffre ou un sac). `leqg debug voice on` pour voir les transmissions. |
| Un joueur ne retrouve pas sa tombe | Ses coordonnées et sa dimension sont dans son chat (« ☠ Ton équipement t'attend dans ta tombe : X …, Y …, Z … (Surface). », ou Nether, ou End) et dans `/graves`. Si une tombe occupait déjà l'endroit, la nouvelle est juste au-dessus de la première, ou sur un bloc voisin s'il n'y avait pas la place. Un noyé la trouve à la surface de l'eau. S'il a été tué en l'air, elle reste là où il est mort. Les tombes ne disparaissent jamais (« Ne disparaît jamais » sur la tombe). La boussole de la tombe disparaît à moins de 15 blocs de la tombe : c'est normal. Pour aller voir : `tp <toi> <x> <y> <z>` (dans le monde où tu es) ; pour une tombe du Nether, `execute in minecraft:the_nether run tp <toi> <x> <y> <z>` (End : `minecraft:the_end`). |
| La carte web ne s'ouvre pas, ou elle est vide | Voir § 7. |
| Pas de grandes montagnes ni de nouvelles constructions (tavernes, nouveaux villages) | Les datapacks n'étaient pas dans `world/datapacks` quand le monde a été créé : vérifie avec `datapack list` (§ 1). Avant de jouer seulement : repars d'un monde tout neuf (§ 6). |
| Ça rame | `leqg diag serveur`, puis `leqg diag perf`. Au-dessus de 50 ms par tick, le serveur ne suit plus : baisser la distance de vue (guide de déploiement). Une pré-génération Chunky en cours occupe aussi le serveur : `chunky pause` (§ 7). |
| Le serveur se fige quelques secondes, la console écrit « The server has not responded for 10 seconds! Creating thread dump » | Une recherche de structure lointaine : un `locate` tapé par un admin, ou une carte d'exploration (vendue par le cartographe d'une taverne) qu'un joueur déplie. Ce n'est pas un plantage : ça repart tout seul. |
| Deux amis de la même maison : « Connection throttled! » | Le second s'est connecté moins de 4 s après le premier : attendre 5 s et recommencer. |
| Un module a planté au démarrage | `leqg diag` affiche l'erreur. Une config mal écrite ne bloque pas le serveur (voir § 5). |
| Les joueurs voient « LEQG est en maintenance » | Le **mode sécurité** est actif (voir § 6) : `data.yml` et sa copie de secours sont illisibles. |
| Un joueur dit avoir perdu ses affaires après les mini-jeux | `leqg coffre <joueur>` : son coffre en cours, ses archives (gardées 30 jours) et ses orphelins. Voir § 9, « Après un plantage ». |
| Un joueur est en spectateur en survie et ne peut plus rien faire | Il est en **quarantaine** : son coffre de survie n'a pas pu être relu. `leqg coffre <joueur>` puis `rendre` ou `liberer` (§ 9). |
| « Téléportation refusée » dans la console | Une téléportation (`/tp`, `execute in …`, un plugin) aurait fait passer quelqu'un de la survie aux mini-jeux (ou l'inverse) sans le coffre : LEQG l'a annulée. Utilise `leqg minijeux envoyer` ou `renvoyer` (§ 9). |

---

## 5. Les fichiers de configuration

Ils sont dans `plugins/LEQG/` sur le serveur. Après une modification : `leqg reload`. Les textes sont au format
MiniMessage : des balises entre `<` et `>` pour les couleurs (`<gray>`), les retours à la ligne (`<newline>`) ou ce
que le plugin remplace (`<joueur>`). Chaque fichier explique ses réglages dans ses commentaires (les lignes qui
commencent par `#`).

- **Une erreur n'empêche jamais le serveur de démarrer.** Pour une erreur de syntaxe, un avertissement en français
  donne le fichier, la ligne, la colonne et la cause probable (tabulation, guillemet ou crochet non fermé,
  indentation…), et le fichier d'origine du plugin est utilisé en attendant. Une valeur du mauvais type ou hors
  limites est remplacée par une valeur raisonnable, avec un avertissement qui nomme le fichier, la clé et la valeur
  utilisée (dans la console, dans `leqg diag` du module et dans `leqg diag config`). Les virgules décimales et
  oui/non sont acceptés. Un fichier vide prend les valeurs par défaut. Un fichier enregistré en Windows-1252 est lu
  avec ses accents (et un avertissement). Après correction, `leqg reload` efface les avertissements.
- **Un fichier supprimé est recréé** avec le contenu d'origine au prochain `leqg reload` ou redémarrage.
- **Les mises à jour du plugin.** Un fichier que tu n'as jamais modifié suit le plugin : quand une mise à jour en
  apporte une nouvelle version, il est remplacé au démarrage (une ligne dans la console) et l'ancien est gardé dans
  `plugins/LEQG/anciens/` (par exemple `anciens/chat-20261128-140512.yml`). **Un fichier que tu modifies n'est plus
  jamais mis à jour automatiquement** : le plugin pose sa propre version à côté, dans `plugins/LEQG/modeles/` (même
  nom), pour que tu puisses comparer. Sur Minestrator, ouvre les deux fichiers dans l'onglet **Fichiers**. Dans le
  Web SSH de Jelastic, par exemple pour `chat.yml` :
  `diff /data/plugins/LEQG/chat.yml /data/plugins/LEQG/modeles/chat.yml` ; les lignes qui commencent par « < »
  sont les tiennes, celles qui commencent par « > » celles du plugin. `leqg diag config` le dit : ℹ « modifié par
  toi » tant que le plugin n'a rien de neuf pour ce fichier, ⚠ « version plus récente » après une mise à jour qui le
  change (et ⚠ « diffère de la version de ce plugin » pour un fichier que tu avais modifié avant que LEQG suive ses
  fichiers). Pour adopter la nouvelle version : supprime ton fichier (ou remplace-le par le modèle), tape
  `leqg reload`, puis refais tes changements dans le nouveau fichier et retape `leqg reload` : le ⚠ disparaît.
  Aucune commande du plugin n'écrit dans ces fichiers : une différence vient toujours de toi. Un fichier en erreur
  de syntaxe n'est jamais remplacé. `plugins/LEQG/suivi-des-modeles.txt` note la version d'origine de chaque
  fichier : ne le modifie pas et ne le supprime pas, sauf si `leqg diag config` te le demande.

| Fichier | Contenu |
|---|---|
| `config.yml` | Préfixe des messages, sauvegarde automatique, au revoir à l'arrêt du serveur, pack de ressources LEQG (talkie-walkie en 3D), redémarrage programmé (section `redemarrage` : `fin: redemarrage` (défaut) ou `arret`, moments des annonces, son, textes ; § 3), lien du guide joueur, Discord. |
| `survie.yml` | Le tableau à droite, l'en-tête et le pied de la liste des joueurs (touche Tab), l'accueil et le sommeil. |
| `chat.yml` | Chat de proximité, préfixe global, filtre d'insultes, message de transparence, indicateur d'écoute, messages d'arrivée et de départ. |
| `voix.yml` | Talkie-walkie (recette, fréquences, effet radio), écoute admin, mute vocal, rappel aux joueurs sans le mod. |
| `moderation.yml` | (2.4.1) La maintenance (compte à rebours, joueurs autorisés, texte de la liste des serveurs), les sanctions (annonces, raisons et durées prêtes du menu, sanctions automatiques, désactivées au départ) et tous les **écrans de déconnexion** (section `ecrans` : une liste de lignes par écran ; une ligne dont une balise est vide, comme `<raison>` sans raison, n'est pas affichée). |
| `sanctions.yml`, `etat-maintenance.yml` | Écrits par le plugin : l'historique des sanctions et l'état de la maintenance. Ne pas les modifier pendant que le serveur tourne. |
| `data.yml` | **L'état du serveur** : joueurs déjà venus, mutes, choix `/hud` de chacun. Ne pas le modifier à la main pendant que le serveur tourne (§ 6). |

Les fichiers de l'ancienne édition « La Brume » (`brume.yml`, `chapitres.yml`, `coffres.yml`, `evenements.yml`,
`marchand.yml`, `pnj.yml`, `quetes.yml`) ne servent plus : LEQG ne les lit pas et ne les supprime pas (une ligne ℹ
dans `leqg diag config`). Tu peux les effacer.

**`minijeux.yml`, réglage par réglage** (entre parenthèses, la valeur de départ)
- `ouvert` (true) : l'interrupteur des mini-jeux. `false` : plus aucun départ ; ceux qui y sont peuvent toujours rentrer
  avec `/survie`. Pour fermer un moment sans toucher au fichier : `leqg minijeux fermer` (et `ouvrir`).
- `preparation-secondes` (5) : le temps pendant lequel un joueur reste immobile avant de partir (0 à 30).
- `combat-secondes` (10) : il faut ne pas avoir pris de dégâts depuis ce temps pour partir (0 à 60).
- `annonce-connexion` : une ligne grise à la connexion qui fait connaître `/minijeux` (`actif`, `texte`).
- `annonces-en-survie` (false) : annoncer en survie le début de chaque partie.
- `file-attente.delai-secondes` (30) et `delai-complet-secondes` (10) : le compte à rebours d'une file quand le
  minimum de joueurs est atteint, et quand elle est pleine.
- `partie.compte-a-rebours-secondes` (10) et `partie.fin-secondes` (8) : le départ dans l'arène et l'écran de fin.
- `jeux.spleef` : le Spleef (§ 9).
  - `visible` (true) : `false` le retire du menu des jeux.
  - `joueurs-min` (2) et `joueurs-max` (6) : joueurs pour lancer une partie (1 à 8 ; `1` permet à chacun de
    s'entraîner seul) et joueurs au plus (2 à 8 ; l'arène grandit avec eux).
  - `manches` (3) : manches par partie (1 à 9) ; la partie s'arrête plus tôt quand le premier ne peut plus être
    rattrapé.
  - `duree-manche-secondes` (150) : durée maximale d'une manche (30 à 600) ; au bout, ceux encore debout la gagnent
    ensemble.
  - `etages` (3) : étages de neige (1 à 4).
  - `boules-de-neige` (true) et `blocs-par-boule` (2) : une boule de neige tous les 2 blocs cassés (16 au plus) ;
    lancée sur la neige, elle la casse de loin.
- `jeux.bedwars` : le BedWars (§ 9).
  - `visible` (true) : `false` le retire du menu des jeux.
  - `joueurs-min` (2) et `joueurs-max` (16) : joueurs pour lancer une partie (1 à 12) et joueurs au plus (2 à 24).
    Avec 16, la file se remplit jusqu'à la grande carte (8 équipes de deux).
  - `joueurs-par-equipe` (1) : 1 = chacun pour soi, 2 = par équipes de deux (1 à 4). Les équipes se forment dans
    l'ordre de la file d'attente (le 1er Rouge, le 2e Bleu, le 3e Vert…, puis on recommence). S'il y a plus de
    joueurs que de bases sur la carte, les équipes grossissent toutes seules : 16 joueurs sur la grande carte (8
    bases) font 8 équipes de deux, 12 joueurs 6 équipes de deux (6 bases sur les 8 du Festival), 10 joueurs 5 équipes de deux, 7 joueurs sur le QG (6 bases) 4 équipes.
  - `equipes` (0) : nombre de bases sur la carte ; 0 = automatique (autant que d'équipes), 2 à 8 = toujours ce
    nombre, au plus ce que la carte en a (6 au QG, 4 au Camping, 8 au Festival) ; les bases sans joueur n'ont pas
    de lit à défendre.
  - `carte` (auto) : la carte du BedWars. `auto` : la grande carte (Le Festival) quand on est nombreux, sinon le QG
    ou le Camping tiré au sort (le QG s'il faut plus de 4 bases), ou la carte votée par la file ; `qg`, `camping`
    ou `grande` : toujours cette carte (le vote est alors fermé).
  - `grande-carte-a-partir-de` (7) : en automatique, la grande carte à partir de ce nombre de joueurs (2 à 24).
  - `vote-de-la-carte` (true) : en automatique, les joueurs de la file votent pour la carte dans le menu des jeux
    (rangée du haut de la boussole) ; la carte la plus votée par les joueurs qui partent l'emporte (à égalité, tirée
    au sort) ; sans vote, la règle d'`auto`. `false` : pas de vote.
  - `duree-max-minutes` (30) : durée maximale d'une partie (5 à 120) ; au bout, les équipes encore en vie finissent
    à égalité.
  - `lits-detruits-apres-minutes` (20) : tous les lits sont détruits à ce moment (0 à 120 ; 0 = jamais), pour que la
    partie se termine.
  - `reapparition-secondes` (5) : le temps avant de réapparaître tant que son lit tient (1 à 30).
  - `ambiance` (crepuscule) : l'heure dans l'arène, où le temps est arrêté : `jour`, `crepuscule` ou `nuit`.
- `jeux.buildbattle` : le Build Battle (§ 9).
  - `visible` (true), `joueurs-min` (2) et `joueurs-max` (6) : comme pour le Spleef (8 joueurs au plus : une parcelle
    chacun ; `joueurs-min: 1` pour que chacun puisse s'entraîner seul).
  - `construction-secondes` (300) : le temps de construction (60 à 1800).
  - `vote-du-theme` (true) et `vote-du-theme-secondes` (12) : on vote pour le thème parmi trois tirés au sort (5 à 60
    secondes) ; `false` : il est tiré au sort directement.
  - `vote-secondes` (20) : le temps pour noter chaque construction (8 à 90) ; on passe à la suivante 3 secondes après
    que tout le monde a voté.
- `jeux.loupgarou` : le Loup-Garou « tranquille » en rond (§ 9, depuis la 2.6.0).
  - `visible` (true), `joueurs-min` (5) et `joueurs-max` (15) : de 4 à 15 (4 seulement pour une partie d'essai ; les
    vraies règles commencent à 5).
  - `mode` (vote) : `vote` (les joueurs votent au début : Simple, Normal ou Max), ou `simple`, `normal`, `max` pour
    l'imposer. `perso` n'existe pas en rond (il est remplacé par `vote`, avec un avertissement).
  - `vote-du-mode-secondes` (20, de 10 à 60), `role-secondes` (25 : le temps d'un rôle la nuit, Voyante, Salvateur,
    Sorcière, Cupidon… de 10 à 90), `loups-secondes` (45 : les loups choisissent leur victime, 15 à 120),
    `decision-secondes` (25 : Chasseur, Maire qui tranche, 10 à 90), `election-secondes` (45 : élection du Maire, 15 à
    180), `debat-secondes` (120 : le débat du jour, 30 à 600), `vote-secondes` (45 : le vote du village, 15 à 180).
  - `jours-max` (12, de 3 à 30) : au-delà, la partie s'arrête sans gagnant (elle ne finit jamais en boucle).
  - `entites-max` (20) : animaux des œufs, supports d'armure, cadres, véhicules… au plus sur une parcelle (0 à 60).
  - `themes` : la liste des thèmes (au moins 3, 28 caractères au plus chacun ; sans `<` ni `>`). Ajoute les tiens,
    enlève ceux qui ne te plaisent pas, puis `leqg reload`. Les thèmes des 12 dernières parties ne sont pas reproposés
    tant qu'il en reste d'autres.
- `jeux.essai` : la plateforme d'essai (`visible: false` : seuls les admins la voient dans le menu ;
  `duree-secondes`). D'autres jeux arriveront avec les prochaines mises à jour, chacun avec ses réglages ici.

**`survie.yml`, réglage par réglage** (entre parenthèses, la valeur de départ)
- `mondes` (`[]`) : la liste vide veut dire « automatique » : les mondes de survie sont le monde principal, son
  Nether et son End (`world`, `world_nether` et `world_the_end`). Le tableau à droite et le sommeil ne concernent
  qu'eux. Tu peux aussi les nommer, par exemple `mondes: [world, world_nether, world_the_end]` : un nom introuvable
  donne un ⚠ dans `leqg diag survie`.
- `tableau.actif` (`true`) : le tableau à droite pour tout le monde ; `false` le retire à tous (chacun peut aussi le
  masquer pour lui avec `/hud`).
- `tableau.periode-ticks` (`5`, de 5 à 100 ; 20 ticks = 1 seconde) : la fréquence de mise à jour. Rien n'est envoyé
  à un joueur qui ne bouge pas.
- `tableau.titre` et `tableau.lignes` (15 lignes au plus) : le texte du tableau, avec les balises `<x>` `<y>` `<z>`
  (position), `<direction>` (« Nord-est ») et `<dir>` (« NE »), `<biome>` (traduit par le jeu de chaque joueur),
  `<jour>` (1 le premier jour du monde), `<en-ligne>` (nombre de joueurs connectés) et `<joueurs>` (« 3 joueurs »).
- `liste-des-joueurs.actif` (`true`), `liste-des-joueurs.entete` et `liste-des-joueurs.pied` : le haut et le bas de
  la liste des joueurs (touche Tab), mis à jour à chaque arrivée et départ.
- `accueil.actif` (`true`), `accueil.delai-ticks` (`70`, de 0 à 1200), `accueil.premiere-venue` et `accueil.retour` :
  le message de bienvenue, envoyé quelques secondes après la connexion (après le message de transparence du chat) :
  « Bienvenue au QG… » la toute première fois, puis « Bon retour au QG… ».
- `sommeil.pourcentage` (`100`) : la part des joueurs d'un monde qui doivent dormir pour passer la nuit (règle de jeu
  `players_sleeping_percentage`) : `100`, tout le monde, comme dans Minecraft de base (`50` : la moitié des joueurs ;
  `33` : un tiers, un seul dormeur suffit alors jusqu'à 3 joueurs). LEQG la pose sur les mondes de
  survie à chaque démarrage et à chaque `leqg reload` ; quand elle change, la console l'écrit, par exemple
  « Sommeil : 100 % des joueurs de world doivent dormir pour passer la nuit (gamerule players_sleeping_percentage
  33 → 100, réglage sommeil.pourcentage de survie.yml). ». Un `/gamerule players_sleeping_percentage` tapé à la main
  est donc remplacé au prochain `leqg reload` ou redémarrage : pour changer la valeur, modifie `survie.yml`. `-1` : LEQG n'y touche pas (la valeur du monde reste,
  celle d'un `/gamerule` comprise).
- Le tableau à droite est un tableau des scores à part pour chaque joueur : les équipes de `/team` (couleurs,
  préfixes) y sont recopiées, mais pas ce que `/scoreboard objectives setdisplay` affiche dans la liste des joueurs
  (`list`) ou sous les pseudos (`below_name`), par exemple un compteur de morts : ceux qui voient le tableau LEQG ne
  le voient pas. Pour le montrer : `/hud` (pour un joueur), ou `tableau.actif: false` dans `survie.yml` puis
  `leqg reload` (pour tout le monde).

**Quelques autres réglages à connaître**
- `config.yml` → `sauvegarde-auto-secondes` (`60`, de 10 à 3600 s) : pris en compte dès `leqg reload` (la réponse
  donne la nouvelle période, `leqg diag partie` celle en place). Après un plantage, on perd au plus cet intervalle
  des changements de LEQG (mutes, choix `/hud`) ; le monde lui-même est sauvegardé par Minecraft toutes les
  5 minutes.
- `config.yml` → `message-arret` : l'au revoir affiché aux joueurs encore connectés quand tu arrêtes le serveur
  (sinon Minecraft affiche « Server closed », en anglais). `<newline>` = retour à la ligne ; un texte vide (`""`) ou
  autre chose qu'un texte entre guillemets (une liste, un nombre) : l'au revoir par défaut est utilisé, et la
  console comme `leqg diag config` le signalent ; une ligne `message-arret:` sans rien derrière compte comme absente
  (au revoir par défaut, sans avertissement). Pris en compte après `leqg reload`.
- `config.yml` → `pack-de-ressources` : le pack de ressources LEQG, qui fait du talkie-walkie un vrai poste en 3D
  (sans lui, c'est un éclat d'écho). LEQG le propose à chaque joueur à la connexion ; chacun l'accepte ou le refuse
  (« Le pack LEQG ajoute le vrai talkie-walkie en 3D. »). Il **s'ajoute** au pack de `server.properties` (celui de
  Dungeons and Taverns, si tu l'as mis) sans le remplacer ; dans ce cas, Minecraft ne pose qu'une question et la
  réponse vaut pour les deux packs.
  ```yaml
  pack-de-ressources:
    actif: true
    url: "https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/ressources/leqg-ressources-7322700884e6.zip"
    sha1: "7322700884e68cdee45bb3f31da6565cec0076e9"
    obligatoire: false
    message: "<gold>Le pack LEQG ajoute le vrai talkie-walkie en 3D.</gold> <gray>Sans lui, …"
  ```
  `url` et `sha1` vont ensemble : n'y touche pas (le nom du fichier contient le début de son empreinte, il ne change
  donc jamais de contenu ; une nouvelle version de LEQG qui change le pack apporte une nouvelle paire, mise en place
  toute seule si tu n'as pas modifié `config.yml`). `actif: false` : plus de pack (le talkie-walkie reste un éclat
  d'écho) ; `obligatoire: true` : un joueur qui refuse est déconnecté avec un message en français (déconseillé).
  Un changement s'applique aux joueurs qui se connectent ensuite. `leqg diag voice` donne l'état : « Pack de
  ressources LEQG proposé à la connexion (facultatif) — celui de cette version… » puis, pour les joueurs connectés,
  combien l'ont chargé, refusé ou n'ont pas pu le télécharger. Un joueur dont le téléchargement échoue reçoit un mot
  en français (« Le pack LEQG n'a pas pu se télécharger… ») ; les détails (refus, échecs) vont dans la console avec
  `leqg debug voice on`. Une adresse ou une empreinte mal écrite : un ⚠ dans `leqg diag config` et le pack n'est
  pas proposé.
- `voix.yml` → `radio.recette` : la recette du talkie-walkie. Au départ, **un bâton au-dessus d'une planche de
  n'importe quel bois**, de quoi en fabriquer un dès les premières minutes, dans la grille de l'inventaire comme à
  l'établi :
  ```yaml
  recette:
    active: true
    forme:
      - "B"
      - "P"
    ingredients:
      B: STICK                 # l'antenne : un bâton
      P: "#minecraft:planks"   # le boîtier : une planche de n'importe quel bois
  ```
  `forme` : 1 à 3 lignes de 1 à 3 caractères, une lettre par case (espace = case vide) ; une forme de 2 × 2 cases au
  plus se fabrique aussi dans l'inventaire, sinon seulement à l'établi. `ingredients` : pour chaque lettre, un objet
  de Minecraft par son nom anglais (`STICK`, `IRON_INGOT`, `COPPER_INGOT`…) ou un **tag d'objets** qui commence par
  `#` : `"#minecraft:planks"` (toutes les planches), `"#minecraft:logs"` (toutes les bûches), `"#minecraft:wool"`
  (toutes les laines). Un tag s'écrit **entre guillemets** : sans eux, le `#` commence un commentaire, la lettre n'a
  plus d'ingrédient, et LEQG reprend la recette par défaut avec un ⚠ dans `leqg diag` (« aucun ingrédient pour la
  lettre « P » (un tag comme "#minecraft:planks" s'écrit entre guillemets…) »). Un nom d'objet ou de tag inconnu
  donne aussi un ⚠ (« ingrédient inconnu », « tag d'objets inconnu ») et la recette par défaut. `leqg diag voice`
  et `leqg voix info` disent la recette en place, en français (« Recette du talkie-walkie enregistrée : un bâton
  au-dessus d'une planche de n'importe quel bois (dans l'inventaire ou à l'établi) ») ; elle est dans le livre de
  recettes de chaque joueur, onglet Équipement. Avant de choisir une autre recette, vérifie qu'elle ne prend pas la
  place d'une recette de Minecraft (le banc de test a un outil pour ça : `tools/dev/recettes-conflits.py`, voir
  `docs/dev/TESTING.md`).
- `voix.yml` → `radio.sons` (depuis la 2.2.1) : les sons d'un vrai talkie-walkie, chez ceux qui écoutent : un son
  juste avant la voix (l'émetteur appuie sur son bouton) et un autre juste après (il le relâche). Ce sont de vrais
  enregistrements de talkies-walkies, dans le domaine public (licence CC0, voir les crédits du `README.md`), rangés
  dans le plugin. Ils passent par Simple Voice Chat, sur le même canal que la voix (curseur « Talkie-walkie » du
  mod), et la voix n'attend que la durée du son de début (60 ms pour « clic »).
  ```yaml
  sons:
    actif: true
    debut: clic     # clic (un déclic, 60 ms), bip (le bip court d'un talkie Cobra, 140 ms) ou aucun
    fin: clic       # clic (déclic… déclic, 285 ms), bip (le « bip-bip-bip » Cobra, 380 ms) ou aucun
    volume: 0.18    # 0 (muet) à 1 (aussi fort qu'une voix normale) : 0.18 = 15 dB plus bas qu'une voix
  ```
  Le volume est mesuré comme une oreille (sonie, norme UIT-R BS.1770) : au volume 1, la tranche de 100 ms la plus
  forte du son est aussi forte qu'une voix normale reçue par la radio ; 0.18 le met 15 dB plus bas (≈ 3 fois moins
  fort à l'oreille), soit 6 dB (début) à 9 dB (fin) plus bas que le grésillement de la 2.1.0 et de la 2.2.0, que
  les joueurs trouvaient bien trop fort. Pour plus discret encore : 0.1 (20 dB plus bas) ; pour plus net : 0.25
  (12 dB plus bas). Un mot inconnu pour `debut` ou `fin` donne un ⚠ dans `leqg diag` et la valeur par défaut
  (`clic`). Un volume hors de 0 à 1 donne aussi un ⚠, et il est ramené à 0 ou à 1 : écris bien `0.18` (ou `0,18`),
  jamais `18` (ce n'est pas un pourcentage : `18` devient 1, aussi fort qu'une voix).

  `radio.gresillement` : l'ancien grésillement calculé (« kshh » au début, « kshhhh » à la fin), le son de la
  radio jusqu'à la 2.2.0. Coupé depuis la 2.2.1 (`actif: false`) ; il ne revient que si on coupe les sons
  (`sons: actif: false`) et qu'on le remet (`gresillement: actif: true`), au volume 0.12 (15 dB sous une voix,
  0.35 avant). Il sert aussi de secours, au même niveau discret que les sons, si un fichier son manquait dans le
  plugin (un ⚠ « Son de la radio … : le grésillement calculé le remplace » dans `leqg diag` ; ça ne doit jamais
  arriver avec le LEQG.jar du pack).

  `radio.clic-emetteur` et `radio.clic-emetteur-fin` : les deux tout petits clics de celui qui parle (sons du jeu,
  chez lui seul) : quand il passe à l'antenne, puis quand il a fini (bouton relâché, ou silence de
  `fin-transmission-ms`). Volume 0.06 depuis la 2.2.1 (0.15 avant) ; `[]` = aucun clic.
  `radio.bips` : les anciens bips « ding » (sons du jeu) de la 2.0, coupés depuis la 2.1.0 (`actif: false`) ;
  `true` pour les remettre. `leqg voix test` (en jeu) te joue ton clic et le son de début puis, une seconde après,
  le son de fin et ton clic de fin ; `leqg voix info` dit le réglage en place (« Sons de la radio : « clic » (60 ms)
  au début et « clic » (285 ms) à la fin, volume 0.18 (15 dB plus bas qu'une voix normale) ») et compte les trames
  envoyées ; `leqg diag voice` en a la même ligne ℹ.
- `voix.yml` → `radio.objet.lueur` (`allumee`) : le reflet enchanté (violet) d'un talkie-walkie allumé, seulement
  pour les joueurs **sans** le pack de ressources (avec lui, l'écran allumé du poste en 3D montre l'état, et le
  reflet colorerait tout le poste en violet). Le nom dit toujours « (allumé) » ou « (éteint) ».
- `voix.yml` → `radio.recette` et `radio.objet` : `leqg reload` ne touche à la recette du talkie-walkie que si elle a
  changé. Quand elle change avec des joueurs connectés, LEQG les sauvegarde d'abord, sinon Minecraft leur ferait
  perdre leurs progrès récents. La console écrit alors « Recette du talkie-walkie modifiée : sauvegarde des joueurs
  connectés d'abord… », puis, une fois par démarrage, l'avertissement anglais de Paper « A manual (plugin-induced)
  save has been detected… » : il est sans conséquence. Les talkie-walkies déjà fabriqués ne changent pas.

Les réglages des tombes (GravesX), du vocal (Simple Voice Chat), de la carte (squaremap) et de la pré-génération
(Chunky) viennent du pack serveur : voir le guide de déploiement, et le § 7 pour la carte.

**La portée du vocal de proximité** (Simple Voice Chat) : **25 blocs**, et **4 blocs** pour un joueur qui
chuchote. Elle se règle dans `plugins/voicechat/voicechat-server.properties` (sur Minestrator : onglet
**Fichiers**), pas dans les fichiers de LEQG :
1. **Arrête le serveur** : Simple Voice Chat ne lit ce fichier qu'au démarrage (et le réécrit, avec ses commentaires
   en anglais).
2. Change seulement ces deux lignes, par exemple :
   ```
   max_voice_distance=25.0
   whisper_distance=4.0
   ```
   Le chuchotement doit rester plus petit que la voix. Ne touche pas à la ligne `port=` (le port du vocal).
3. **Démarre le serveur** : la console écrit « Serveur vocal prêt : talkie-walkie, écoute admin et mute vocal
   opérationnels (voix 25 blocs, chuchotement 4 blocs). », et `leqg voix info` donne « Distance vocale 25 blocs,
   chuchotement 4 blocs. ».

Le talkie-walkie n'a pas de limite de portée (`radio.portee: 0` dans `voix.yml`) : il porte là où la voix ne porte
plus. Le chat écrit de proximité a sa propre portée, **48 blocs** (`chat.yml`).

---

## 6. Sauvegardes

- **Les mini-jeux et les sauvegardes** : le coffre de survie d'un joueur aux mini-jeux est dans
  `plugins/LEQG/minijeux/coffres/`, et le marqueur qui dit « il est aux mini-jeux » est dans son fichier de joueur, dans
  `world/`. **Restaure toujours `world/` et `plugins/LEQG/` ensemble, de la même sauvegarde** (c'est ce que font
  SmartBackup™ et `leqg-restauration.sh`) : un `world/` d'un moment avec un `plugins/LEQG/` d'un autre peut séparer
  un joueur de son coffre (LEQG ne supprime alors rien : le joueur est mis en quarantaine ou son coffre va aux
  orphelins, et tu tranches avec `leqg coffre`, § 9).

- **Les sauvegardes du serveur** : sur Minestrator, SmartBackup™ sauvegarde tout le serveur (monde, plugins,
  réglages) tout seul (onglet **Sauvegardes**) ; sur Jelastic, les scripts de sauvegarde et de restauration sont
  expliqués dans le guide de déploiement. Avant une opération risquée (mise à jour, nouveau monde), tape `leqg save`
  puis `save-all` dans la console, puis fais un snapshot (une sauvegarde manuelle) dans l'onglet **Sauvegardes** de
  Minestrator.
- **Ce que garde LEQG** : `plugins/LEQG/data.yml` note les joueurs déjà venus, les mutes et le choix `/hud` de
  chacun. Le monde (constructions, coffres, inventaires des joueurs) est dans le dossier `world`, sauvegardé par
  Minecraft.
- **La copie de secours** : à chaque sauvegarde, la version précédente de `data.yml` est gardée dans
  `data.yml.bak`. Si `data.yml` est illisible au démarrage (après une coupure de courant, par exemple), LEQG reprend
  automatiquement la copie : un message rouge apparaît dans la console et un avertissement dans `leqg diag partie`.
  Le fichier abîmé est gardé sous le nom `data.yml.illisible-<date>`.
- **Le mode sécurité** : si `data.yml` **et** `data.yml.bak` sont illisibles, LEQG n'arrive pas à lire l'état du
  serveur. Pour ne rien écraser, il ne démarre pas ses modules (pas de tableau à droite, ni de chat de proximité, ni
  de talkie-walkie) et n'écrit plus rien. Seuls les ops peuvent entrer ; les autres voient « LEQG est en
  maintenance ». Au démarrage, la console écrit « LEQG prêt, en MODE SÉCURITÉ : data.yml n'a pas été lu (mutes et
  réglages des joueurs inconnus, modules arrêtés, voir leqg diag partie). ». `leqg save` refuse (« Mode sécurité :
  rien n'a été sauvegardé. ») ; `leqg chat` et `leqg voix` répondent « Mode sécurité : cette partie de LEQG est
  arrêtée (module …) », et `leqg aide` les liste ; `leqg info` le signale, et `leqg diag partie` dit si la copie de
  secours était illisible elle aussi.
  - **Pour réparer** : répare `data.yml` (la copie abîmée est dans `data.yml.illisible-<date>`) ou restaure une
    sauvegarde (SmartBackup™ sur Minestrator, `bash /data/leqg-restauration.sh` sur Jelastic), puis redémarre. Un
    `data.yml.bak` lisible remis en place pendant que le serveur tourne est repris au prochain démarrage.
  - **Pour repartir de zéro sans réparer** : arrête le serveur, renomme `data.yml` et `data.yml.bak` (par exemple en
    `data.yml.ancien` et `data.yml.bak.ancien`), puis redémarre. Les mutes et les choix `/hud` sont alors perdus ;
    le monde n'est pas touché.
- **Repartir d'un monde tout neuf** (LEQG garde ses mutes et ses réglages) :
  1. Fais une sauvegarde (ci-dessus), puis **arrête le serveur**.
  2. Onglet **Fichiers** : ouvre le dossier `world`, coche tout **sauf** le dossier `datapacks`, puis
     **Supprimer**. Les trois datapacks restent ainsi en place pour le nouveau monde. (En 26.3, le Nether et l'End
     sont rangés dans `world/dimensions/` : ils partent avec le reste.) S'il n'y a pas de dossier `datapacks` (monde
     créé sans eux), supprime tout le dossier `world`, puis recrée `world` et, dedans, `datapacks`, et envoies-y les
     trois fichiers, comme dans le guide d'installation.
  3. Supprime aussi le dossier `plugins/GravesX/data` : ce sont les tombes de l'ancien monde.
  4. Si `server.properties` donne une graine au monde (la ligne `level-seed=` suivie d'un texte), le nouveau monde
     sera le même que l'ancien : change la graine, ou vide-la (`level-seed=`) pour un monde tiré au hasard.
  5. Démarre le serveur. Pendant la création du monde, la console écrit une ligne « Found new data pack file/…,
     loading it automatically » pour chacun des trois datapacks.
  6. Refais la pré-génération (§ 7).

  Chaque joueur reçoit de nouveau l'accueil de première venue (le nouveau monde ne le connaît pas encore). Les
  fichiers `.yml` que tu n'as pas modifiés suivent déjà la version du plugin (§ 5) ; pour revenir aux réglages
  d'origine d'un fichier que tu as modifié, supprime-le avant de redémarrer.

---

## 7. La carte web et la pré-génération

Le guide d'installation Minestrator ajoute deux plugins : **squaremap**, la carte du monde dans le navigateur (sur un
deuxième port dédié, à côté de celui du vocal), et **Chunky**, qui crée le monde d'avance. Leurs réglages viennent du
pack serveur (`plugins/squaremap/config.yml` et `plugins/Chunky/config.yml`).

### La carte (squaremap)
- **L'adresse** : `http://<adresse IP du serveur>:<port de la carte>/`, avec l'adresse IP de l'onglet **Accès** et
  le port dédié choisi pour la carte (la ligne `port:` de `plugins/squaremap/config.yml`). C'est bien `http`, pas
  `https`. Donne cette adresse à tes amis : `/squaremap link` donne un lien faux (`http://localhost:8080…`), ne t'en
  sers pas.
- **Ce qu'elle montre** : seulement les trois dimensions de la survie, Surface, Nether (le sol, sous le plafond de
  bedrock) et End, en français, avec les joueurs connectés en direct. Elle ne dévoile que ce qui a déjà été chargé
  (exploré ou pré-généré) et se met à jour toute seule.
- **Les positions des joueurs** : toute personne qui a l'adresse voit où sont les joueurs connectés (et le PvP est
  activé). Dans la console, `squaremap hide <pseudo>` retire un joueur de la carte, `squaremap show <pseudo>` le
  remet. Pour ne plus montrer personne : dans `plugins/squaremap/config.yml`, sous `world-settings:` → `default:` →
  `player-tracker:`, mets `enabled: false`, puis redémarre.
- **Redessiner** : `squaremap fullrender minecraft:overworld` (console) redessine toute la surface déjà générée ;
  pendant un long rendu, la console donne l'avancement toutes les 15 secondes.
- **Relancer la carte** : `squaremap reload` relit `plugins/squaremap/config.yml` et redémarre la carte, sans
  redémarrer le serveur.
- **La carte ne s'ouvre pas** : cherche dans la console la ligne
  `[squaremap] Le serveur Web interne fonctionne sur l'adresse 0.0.0.0:<port>` : ce doit être le port de la carte
  de l'onglet **Accès**. Si la console écrit plutôt « Le serveur Web interne n'a pas démarré », avec
  « BindException: Address already in use », ce port est déjà pris : choisis un autre port dédié libre (onglet
  **Accès**), mets-le sur la ligne `port:` de `plugins/squaremap/config.yml`, puis tape `squaremap reload`.
- **La carte est vide ou ne montre qu'une petite zone** : elle ne montre que les endroits déjà visités ou
  pré-générés. Lance la pré-génération (ci-dessous).
- Au premier démarrage, squaremap réécrit son fichier de réglages en entier, sans les commentaires : c'est normal,
  ton port est gardé. Mais si tu redécompresses le pack serveur en entier, il remet `port: 8080` : refais alors le
  réglage du port de la carte (guide d'installation).

### La pré-génération (Chunky)
Chunky crée d'avance le terrain autour du point d'apparition : l'exploration est ensuite plus fluide (surtout en
élytres) et la carte est remplie tout de suite. Le Nether et l'End n'en ont pas besoin. On compte en chunks : un
chunk est un carré de 16 × 16 blocs.

- **Le bon moment** : quand personne ne joue (avant d'inviter tes amis, ou la nuit). Pour le rayon conseillé, compte de
  30 à 60 minutes et environ 600 Mo de place. Pendant ce temps, quelqu'un qui file loin en élytres, à cheval ou en
  bateau, vers des endroits jamais visités, ne voit presque pas le terrain apparaître devant lui : tape alors
  `chunky pause`, et `chunky continue` plus tard. À pied, le terrain suit.
- **Lancer** (dans la console, sans « / ») :
  ```
  chunky world minecraft:overworld
  chunky spawn
  chunky radius 2000
  chunky start
  ```
  `radius 2000` = un carré de 4 000 × 4 000 blocs centré sur le point d'apparition (62 500 chunks). La console écrit
  « La tâche a commencé en minecraft:overworld … », puis, toutes les 15 secondes, « Tâche en cours pour
  minecraft:overworld. Traité: … tronçons (…%), Prévision: … », et à la fin « Tâche terminée pour
  minecraft:overworld. … ». `chunky progress` redonne l'avancement quand tu veux.
- `chunky pause` met en pause (« Tâche interrompue … »), `chunky continue` reprend. Un redémarrage du serveur ne
  perd rien : la tâche reprend toute seule (« La tâche se poursuit pour minecraft:overworld. »).
- `chunky cancel`, puis `chunky confirm` : arrête la tâche et l'oublie.

---

## 8. Passer de La Brume à LEQG — Survie

Seulement si ton serveur a déjà fait tourner l'ancienne édition « La Brume » (plugin LEQG 1.0.0). Sur un serveur
neuf, cette partie ne sert pas.

La survie se joue sur un **monde neuf** : le monde de La Brume n'est pas transformé, et les datapacks n'agissent que
sur un monde créé avec eux. Sur Minestrator :

1. Fais une sauvegarde (§ 6), puis **arrête le serveur**.
2. Onglet **Fichiers** : supprime le dossier `world` (le monde de La Brume, Nether et End compris) et le dossier
   `plugins/GravesX/data` (les tombes de La Brume : sans ça, `/graves` les listerait encore, avec leurs objets et des
   coordonnées qui tombent n'importe où dans le nouveau monde).
3. Suis ensuite le guide d'installation Minestrator comme pour un serveur neuf, à partir de l'étape des datapacks
   (tout ce qui suit l'effacement du monde de test) : les trois datapacks dans `world/datapacks`, le nouveau pack
   LEQG, Chunky et squaremap, le port de la carte, les réglages du serveur. Décompresser le pack entier remet le
   port du vocal à 24454 : refais aussi le réglage du port du vocal.
4. Au démarrage, LEQG 2.1.0 fait le reste tout seul :
   - il garde l'ancien `data.yml` dans `plugins/LEQG/data.yml.la-brume-<date>` (jamais effacé) et n'en reprend que
     les joueurs et les mutes ; `leqg diag partie` le rappelle par une ligne ℹ ;
   - il remplace les fichiers de réglages que tu n'avais jamais modifiés (`config.yml`, `chat.yml`, `voix.yml` ;
     l'ancienne version est gardée dans `plugins/LEQG/anciens/`) et crée `survie.yml` ;
   - il ne lit plus les fichiers de La Brume (`brume.yml`, `chapitres.yml`…) : il les laisse en place, avec une
     ligne ℹ dans `leqg diag config`. Tu peux les supprimer.
5. Si tu avais modifié `config.yml`, `chat.yml` ou `voix.yml`, LEQG n'y touche pas : `leqg diag config` affiche un
   ⚠ (« … tu l'as modifié, donc le plugin n'y touche pas, mais il en apporte une version plus récente (modèle :
   plugins/LEQG/modeles/…) »). Adopte la nouvelle version (§ 5) : tant que tu ne l'as pas fait, ton ancien fichier
   garde les textes de La Brume. Par exemple, un `chat.yml` modifié garde les messages d'arrivée et de départ de
   La Brume (« … s'efface dans la Brume. »).

La liste blanche et les ops sont gardés. Chaque joueur reçoit l'accueil de première venue, puisque le monde est
neuf ; ses mutes, eux, restent.

---

## 9. Les mini-jeux

### Ce que c'est
`/minijeux` emmène un joueur au **salon des mini-jeux** : un monde vide à part (`leqg:minijeux`, rangé dans
`world/dimensions/leqg/minijeux/`), avec une grande plateforme flottante. Chaque partie se joue dans une **arène**
créée par le plugin pour l'occasion (`leqg:partie_<jeu>_<n>`) et supprimée à la fin : il n'y a aucune carte à
télécharger ni à envoyer sur le serveur. `/survie` ramène le joueur exactement là où il était, avec exactement ses
affaires. Les jeux : le **Spleef** (2 à 6 joueurs), le **BedWars** (2 à 16 joueurs, trois cartes), le **Build Battle** (2 à 6
joueurs), le **Loup-Garou « tranquille »** (5 à 15 joueurs), le **TNT Run** (2 à 15 joueurs, trois cartes), le
**Meurtre au QG** (3 à 15 joueurs, trois cartes), le **Block Party** (2 à 15 joueurs, trois cartes), le **Cache-cache
déguisé** (4 à 15 joueurs, trois cartes), le **Sky Wars** (2 à 12 joueurs, trois cartes) et le **Dessine et
devine** (3 à 12 joueurs, trois salles), la **Capture du drapeau** (2 à 16 joueurs, trois cartes) et la **Défense du
QG** (1 à 8 joueurs, trois cartes), détails plus bas ;
d'autres arriveront avec les prochaines mises à jour. Une **plateforme d'essai** (le dernier debout gagne) est réservée aux admins
(`minijeux.yml`, `jeux.essai.visible`).

**La règle d'or : rien ne passe d'un monde à l'autre.** Au départ, LEQG range **tout** l'état de survie du joueur
dans un **coffre de survie**, un fichier sur le disque : inventaire, armure, main secondaire, coffre de l'Ender (vidé
ensuite), expérience, vie, faim, effets, position, mode de jeu, vol, statistiques (dont le temps depuis le dernier
sommeil, pour que les Phantoms ne viennent pas plus tôt), dernier lieu de mort… Le joueur arrive au salon les mains
vides. Au retour, tout est remis **à l'identique** (chaque case est réécrite : rien ne peut se dédoubler) et ce
qu'il avait aux mini-jeux disparaît.

Aux mini-jeux : pas de vraie mort (un joueur « tué » ou tombé dans le vide est éliminé et regarde la fin, sans tombe
GravesX ni perte), pas de progrès ni de statistiques de survie, le coffre de l'Ender et les lits sont fermés, le point
de réapparition de survie ne bouge jamais, les portails ne marchent pas, le talkie-walkie non plus. Le chat et le
vocal de proximité restent à l'intérieur de chaque monde ; `!` (le chat global) et le mode écoute marchent partout.
Le tableau à droite et la liste des joueurs de la survie sont remplacés par ceux des mini-jeux, et reviennent au
retour.

### Les commandes de l'admin
| Commande | Effet |
|---|---|
| `leqg minijeux info` | Ouverts ou fermés, qui est en survie et aux mini-jeux, les parties en cours et les files d'attente. |
| `leqg minijeux fermer` / `ouvrir` | Fermer les départs pour un moment (gardé au redémarrage), puis les rouvrir. Ceux qui y sont peuvent toujours rentrer. `ouvert: false` dans `minijeux.yml` les ferme aussi. |
| `leqg minijeux envoyer <joueur>` | Envoyer un joueur au salon tout de suite (sans les 5 secondes, mais avec les mêmes conditions : pas en l'air, pas en combat…). |
| `leqg minijeux renvoyer <joueur\|tous>` | Ramener en survie un joueur, ou tous ceux qui sont aux mini-jeux. |
| `leqg minijeux lancer <jeu> [graine]` | Lancer tout de suite une partie avec les joueurs de la file de ce jeu, même s'il en manque (seul dans la file : une partie d'entraînement). Personne dans la file : la commande refuse (« Personne n'attend dans la file de … : rien à lancer. ») au lieu de créer une arène pour rien. |
| `leqg minijeux arreter <partie\|tout>` | Arrêter une partie (retour au salon dans quelques secondes). |
| `leqg minijeux jeux` | Les jeux connus, leurs joueurs minimum et maximum, cachés ou proposés. |
| `leqg minijeux salon regenerer` | Redessiner la plateforme du salon (les décorations faites dessus sont remplacées). |

### Le Spleef
De 2 à 6 joueurs (réglable : `jeux.spleef` dans `minijeux.yml`). L'arène est une tour ronde aux murs de verre, avec
trois étages de neige l'un au-dessus de l'autre et, tout en bas, un filet de verre : pas de vide, pas de lave. Le jeu
donne à chacun une **pelle de Spleef** (pelle en diamant Efficacité V, incassable, qui ne casse **que** la neige, d'un
coup, même en sautant) ; en cassant la neige, on gagne des **boules de neige** (une tous les 2 blocs, 16 au plus) qui
cassent la neige là où elles tombent. On ne peut pas se taper dessus. Qui passe sous l'étage du bas est **éliminé de
la manche** (spectateur, pas de mort) ; le dernier debout gagne la manche (un point). Entre deux manches, les étages
sont remis à neuf et tout le monde revient en haut, immobile pendant un compte à rebours. Celui qui gagne le plus de
manches (3 par défaut, la partie s'arrête plus tôt si le premier ne peut plus être rattrapé) gagne la partie : sa
victoire compte au tableau du salon (`data.yml`, jamais en survie). Une manche dure au plus 2 min 30 s : au bout,
ceux encore debout la gagnent ensemble. Celui qui part (`/survie`, `/qg quitter`, déconnexion) abandonne ; s'il ne
reste qu'un joueur, il gagne. Les pelles et les boules de neige viennent du jeu et disparaissent à la fin de chaque
manche : rien de la survie n'entre dans l'arène, rien de l'arène n'en sort.

**Essayer seul** : au salon, prends Spleef dans la boussole (tu es seul dans la file), puis `leqg minijeux lancer
spleef` : c'est une partie d'**entraînement** (une manche, jusqu'à ce que tu tombes tout en bas, puis « Entraînement
terminé » et ton temps). Pour que tout le monde puisse s'entraîner seul : `joueurs-min: 1`.

### Le BedWars
De 2 à 16 joueurs (réglable : `jeux.bedwars` dans `minijeux.yml`), chacun pour soi ou par équipes, sur **trois
cartes** dessinées par le plugin à chaque partie (rien à télécharger), en arrière-plan (le journal dit « carte
dessinée en arrière-plan en … ms ») : le serveur ne saccade pas au lancement. Sur les trois, une base par équipe en
cercle autour du centre, toutes à la même distance, et la même **cour** sur chaque base : le **lit au centre de la
base, posé à plat, à découvert** (ni murs ni toit : c'est aux joueurs de l'entourer de blocs, comme dans un BedWars
normal ; trois blocs tout autour restent libres pour ça), le point d'apparition devant lui, la forge (fer et or) à
gauche, le marchand (la boutique, une émeraude sur son auvent) et l'intendant (les améliorations, en diamants ; un
livre enchanté sur son auvent) de part et d'autre.
- **Le QG** (2 à 6 bases) : derrière chaque cour, un petit QG à la couleur de l'équipe (porte fermée), un cerisier et
  un mât radio dont le faisceau de lumière est à la couleur de l'équipe ; une île aux diamants à côté de chaque base ;
  au centre, le grand QG : une tour à contreforts avec **QG** en lettres lumineuses sur ses quatre écrans « ciel de
  nuit », la salle radio et sa grande antenne, et les émeraudes dans la salle du bas.
- **Le Camping** (2 à 4 bases) : chaque base est un emplacement de camping (terre battue, la caravane de l'équipe à sa
  couleur avec son auvent rayé, une table et des chaises pliantes, un feu de camp, des sapins, une guirlande
  lumineuse) ; à côté, l'îlot du pêcheur aux diamants et sa petite tente ; au centre, le kiosque du camping (les
  émeraudes sous son toit), le grand feu de camp et ses bancs, l'étang aux nénuphars et son ponton, le mirador.
- **Le Festival**, la grande carte (2 à 8 bases, pour 10 à 16 joueurs par équipes de deux) : chaque base a son grand
  chapiteau rayé à sa couleur, ses enceintes et ses bottes de foin ; entre deux bases voisines, une régie lumière
  (diamants) ; à mi-chemin du centre, **quatre buvettes** avec chacune un générateur d'émeraudes ; au centre, la scène
  ronde sous un portique de projecteurs avec **LEQG** en grandes lettres lumineuses sur ses quatre côtés, une boule à
  facettes, et deux générateurs d'émeraudes sur la scène. Deux nouvelles équipes y jouent : Cyan et Blanche.

**Quelle carte ?** En automatique (`carte: auto`), la grande carte à partir de 7 joueurs, sinon le QG ou le Camping
tiré au sort ; pendant le compte à rebours, les joueurs de la file peuvent **voter** dans le menu des jeux (la
rangée du haut : une case par carte et « Pas de préférence ») : la carte la plus votée l'emporte et le chat le dit
(« Carte choisie au vote : Le Camping (2 voix). »). L'admin impose une carte avec `carte: qg` (ou `camping`,
`grande`) dans `minijeux.yml`, ou pour une seule partie : `leqg minijeux lancer bedwars <graine> <carte>`. Au
départ, le chat annonce la carte (« BedWars : carte Le Festival (8 bases). »).

Les règles : tant que le lit d'une équipe tient, ses joueurs réapparaissent 5 secondes après une mort (coup mortel,
chute dans le vide : jamais de vraie mort, jamais de tombe) ; sans lit, la mort suivante est une **élimination
finale**. La dernière équipe qui a encore un joueur gagne (sa victoire compte pour chacun de ses joueurs). Au bout de
20 minutes, tous les lits sont détruits ; au bout de 30, les équipes restantes finissent à égalité. On ne casse que
les blocs posés par les joueurs (la carte reste intacte, même à la TNT), on ne pose rien sur les points d'apparition,
la forge, les marchands et les générateurs, ni plus de 24 blocs au-dessus des îles ; autour du lit et dessus, si (un
clic droit sur le lit avec un bloc en main pose le bloc, sans s'accroupir). Un lit entièrement couvert (toutes ses faces collées à un bloc plein) ne se casse pas « à travers » les blocs : il faut d'abord en creuser un. Pas de coups entre coéquipiers. Tout ce qui
s'achète vient du jeu et disparaît au retour au salon : rien ne va en survie.

**Essayer seul** : au salon, prends BedWars dans la boussole, puis `leqg minijeux lancer bedwars` : c'est un
**entraînement** (la boutique, la forge, les améliorations, les ponts ; ni victoire ni défaite), qui dure jusqu'à
`duree-max-minutes` ou `/qg quitter`. Pour voir une carte en entier seul : `equipes: 8` (au plus ce que la carte a de
bases), puis `leqg reload` et `leqg minijeux lancer bedwars 1 grande` (ou `qg`, `camping`) ; seule ta base a un lit.

### Le Build Battle
De 2 à 6 joueurs (réglable : `jeux.buildbattle` dans `minijeux.yml`). La carte, **« le QG dans les nuages »**, est
dessinée par le plugin à chaque partie : l'île du QG au centre (la maison du QG au toit lilas, le mât de la radio rayé
rouge et blanc et sa parabole, le talkie-walkie des joueurs en géant, l'enseigne **LEQG** en lettres lumineuses sur un
ciel de nuit comme l'icône du serveur, la place et le podium), et autour, sur un anneau, une île par joueur avec sa
**parcelle** de 23 × 23 blocs (30 de haut) ; les places libres de l'anneau sont des jardins suspendus. La carte se
dessine en arrière-plan au lancement (le journal dit « carte dessinée en arrière-plan en … ms ») : le serveur ne
saccade pas. Le déroulement :
1. **le thème** : trois thèmes tirés au sort, chacun vote avec les papiers de sa barre (12 secondes) ;
2. **la construction** : chacun passe en **créatif** sur sa parcelle (5 minutes) ; l'étoile « Ma parcelle » change le
   sol, le biome et l'heure de la parcelle ;
3. **le vote** : tout le monde vole devant chaque parcelle tour à tour, sans savoir à qui elle est, et la note avec six
   blocs, de « Bof » (1 point) à « Légendaire » (6 points) ; sans vote, c'est « Bien » (3) ; on ne note jamais sa
   propre construction ;
4. **les résultats** : le podium devant le QG au coucher du soleil, le classement dans le chat (à points égaux, même
   place ; si deux joueurs sont premiers, ils gagnent ensemble), puis le retour au salon.

**Ce que le créatif ne permet pas**, pour qu'aucune parcelle ne déborde sur les autres ni ne fasse ramer le serveur :
poser ou casser hors de sa parcelle, s'en éloigner (on est retenu au bord), TNT, cristaux de l'End, perles et yeux de
l'Ender, chorus, œuf de dragon, blocs de commande et de structure, bâton de débogage, **œufs de monstres** (un œuf
d'animal donne une statue sans IA, 20 entités au plus par parcelle) ; aucun projectile ne part (sauf les feux
d'artifice des résultats), rien n'explose ni ne brûle, l'eau et la lave ne sortent pas de la parcelle, les pistons
non plus, le sable ne tombe pas, les plantes ne poussent pas hors de la parcelle, les distributeurs ne marchent pas,
les objets jetés disparaissent. **Rien du créatif ne revient en survie** : l'inventaire est vidé à chaque étape et au
retour au salon, l'arène (coffres, cadres, animaux compris) est supprimée à la fin, et le coffre de survie rend
l'inventaire de survie tel qu'il était, même après une déconnexion ou un plantage en pleine construction.

**Essayer seul** : au salon, prends Build Battle dans la boussole, puis `leqg minijeux lancer buildbattle` : tu
construis, puis tu notes ta propre construction (« Entraînement terminé »). Pour une partie de démonstration plus
courte, baisse `construction-secondes` (60 au moins) et fais `leqg reload`. Le journal du serveur suit chaque étape
(« thème « Château », construction (5 min) », « vote de la parcelle 2 sur 4 », « résultats : 1re Alice 23, … »).

### Le Loup-Garou « tranquille » (en rond)
De 5 à 15 joueurs (réglable : `jeux.loupgarou` dans `minijeux.yml`), 10 à 20 minutes. C'est le jeu classique, **assis
en rond autour d'un feu de camp**, dans un petit village du QG dessiné à chaque partie (mairie et cloche, puits, mât de
la radio, maisons, lanternes). Rien à voir avec le Loup-Garou en temps réel de la survie (§ 10, `/lg`) : celui-ci ne
touche jamais au monde de survie, et les deux ne partagent que les rôles et leurs règles.
- **Le meneur est automatique** : il annonce chaque étape par un titre, dans le chat (lignes 🔥) et dans la barre de
  boss (avec le temps qui reste). Les informations secrètes (ton rôle, ce que voit la Voyante…) arrivent en privé
  (lignes 🔒). Chaque action passe par un **menu** (le livre de la barre, ouvert tout seul quand c'est son tour) : une
  tête par joueur, à sa place autour du feu.
- **Les joueurs restent assis** (on peut tourner la tête, pas se lever). Les morts passent spectateurs.
- **La nuit** : ceux qui dorment sont aveuglés ; les loups se voient (pseudos rouges) ; la Petite Fille peut espionner.
- **Chat et vocal** : salles de la partie (Simple Voice Chat). Le jour, toute la table ; la nuit, les loups entre eux,
  les dormeurs ne parlent ni n'entendent ; les morts entendent tout et ne sont entendus que des morts. Les messages
  privés (`/msg`, `/tell`, `/r`…) sont refusés pendant la partie, vers ou depuis un joueur de la partie. Le chat de la
  partie va dans le journal du serveur comme tout le chat (celui des loups et des morts seulement **à la fin** de la
  partie : il trahirait les loups si tu jetais un œil à la console en jouant) ; les groupes du vocal sont fermés
  pendant la partie ; **ton mode écoute** (`/ecoute`) entend aussi la partie,
  mais un admin assis à la table entend seulement ce que son rôle lui permet (pas de triche).
- **Partir** (`/qg quitter`, `/survie`, déconnexion) : c'est un abandon, le joueur meurt dans le jeu (rôle révélé),
  la partie continue (et se termine tout de suite si un camp a gagné).
- **Le journal** suit la partie : « distribution… », chaque mort et son rôle, la fin (« le village gagne », « les loups
  gagnent », « les amoureux gagnent »). Les stats vont dans `mj.loupgarou.*` (parties, victoires) et
  `mj.loupgarou.role.<rôle>` (rôles tirés, comptés **à la fin** seulement : une partie arrêtée ou plantée ne compte
  pas) : jamais dans les stats de survie.

**Essayer** : il faut au moins 4 joueurs (`joueurs-min: 4`). Pour une partie plus courte, baisse les temps
(`debat-secondes: 30`…), puis `leqg reload`.

### Le TNT Run
De 2 à 15 joueurs (réglable : `jeux.tntrun` dans `minijeux.yml`), quelques minutes. Quatre étages (2 à 4 : `etages`)
de sable, de gravier ou de poudre de béton, chacun posé sur une couche de **TNT** ; **chaque bloc où passe un joueur
tombe 0,5 s après** (`delai-chute-ms`), avec la TNT dessous, **sans explosion ni physique** : rien d'autre ne bouge, rien
n'est abîmé (la TNT ne s'allume jamais). Rester immobile ne sauve pas : le bloc sous les pieds tombe quand même (pas de
camping). Au début de chaque manche, le sol tient 3 s (`sol-solide-secondes`). Qui passe sous le dernier étage est
**éliminé de la manche** (spectateur) ; le dernier debout la gagne. Manches enchaînées comme au Spleef (3 par défaut,
une manche dure au plus 2 min : au bout, ceux encore debout la gagnent ensemble), étages remis à neuf entre deux
manches. **Doubles sauts** : 2 par manche (`doubles-sauts`), avec la **plume** que donne le jeu (double Espace ou clic
droit) ; elle disparaît à la fin de chaque manche et ne va jamais en survie.
- **Trois cartes** dessinées par le plugin à chaque partie (en arrière-plan), au **vote** dans le menu des jeux comme au
  BedWars (`carte: auto` et `vote-de-la-carte: true`), ou imposées (`carte: qg|mine|nuages`, ou `leqg minijeux lancer
  tntrun <graine> <carte>`) : **le QG** (en plein jour, étages aux couleurs du QG tenus par quatre tours, jardin du QG
  en dessous, enseigne « LEQG »), **la Mine** (une caverne fermée : minerais, améthyste, stalactites, lac souterrain,
  échafaudage de mine) et **les Nuages** (au coucher du soleil, étages en nuages, montgolfières, arc-en-ciel). Les
  étages grandissent avec le nombre de joueurs. Autour des étages, rien que du vide jusqu'à un mur invisible, à cinq
  blocs ou plus de tout étage (depuis la 2.13.1 ; avant, il était collé au bord et les joueurs s'y cognaient) : on
  court le long du bord et on se laisse tomber librement, mais on ne peut ni atteindre le décor ni s'y cacher.
- **Affichage** : barre de boss (le temps de la manche, « Le sol tient encore… »), ligne au-dessus de la barre (l'étage
  et les doubles sauts restants), tableau à droite (ce qu'il reste de chaque étage, les manches gagnées).
- **À la fin** : bilan de chacun, retour au salon, et une **revanche** proposée dans le chat (un clic remet dans la
  file). Stats : `mj.tntrun.parties`, `victoires`, `manches`, `blocs` (blocs que le joueur a fait tomber),
  `doubles-sauts`, `plus-longue-manche` (en secondes, le maximum) ; comptées **à la fin** d'une partie jouée jusqu'au
  bout, jamais dans les stats de survie.
- **Partir** (`/qg quitter`, `/survie`, déconnexion) : abandon ; s'il ne reste qu'un joueur, il gagne.

**Essayer seul** : au salon, `/qg rejoindre tntrun`, puis `leqg minijeux lancer tntrun` : un **entraînement** (une manche,
jusqu'à ce que tu tombes sous le dernier étage, puis ton temps et tes blocs). Pour que tout le monde puisse s'entraîner
seul : `joueurs-min: 1`.

### Le Meurtre au QG
De 3 à 15 joueurs (réglable : `jeux.meurtre` dans `minijeux.yml`), 5 à 8 minutes. Le « Murder Mystery » : des rôles
secrets annoncés à chacun (titre + chat) : **un meurtrier** (épée : un coup tue ; clic droit : il la **lance**, elle
revient au bout de 5 s, `lancer-l-epee`, `retour-epee-secondes`), **un détective** (arc et une flèche qui revient en
4 s, `recharge-fleche-secondes` ; s'il tue un innocent, il meurt avec lui et l'arc tombe) et **des innocents**, qui
ramassent l'or posé un peu partout (en marchant dessus) : **10 lingots = un arc** (`or-pour-un-arc`, un lingot toutes
les 3 s, `or-toutes-les-secondes`). Les armes arrivent 10 s après le départ (`armes-apres-secondes`). Option **deux
meurtriers** (`deux-meurtriers: true`, dès `deux-meurtriers-des: 12` joueurs ; désactivée de base) : ils se
connaissent et ne peuvent pas se tuer.
- **La fin** : les innocents gagnent si le meurtrier meurt, s'il **quitte la partie** (déconnexion comprise), ou au
  bout du temps (`duree-secondes: 300` + `secondes-par-joueur: 5`) ; le meurtrier gagne s'il ne reste plus d'innocent.
  La dernière minute (`boussole-secondes: 60`), le meurtrier a une **boussole** vers l'innocent le plus proche.
  À la fin, le **dénouement** dans le chat de tous (et dans la console) : qui était qui, qui a tué qui et quand, la
  durée ; puis le bilan de chacun.
- **Ce qui se cache** : tenue grise pour tous, **pseudos cachés** au-dessus des têtes (pour les vivants), barre de
  repérage coupée, aucune ligne « X est mort » (les vivants voient seulement « Quelqu'un est mort… » et le nombre
  d'innocents en vie). Un mort laisse un **corps allongé** (sans nom) et devient spectateur à l'endroit où il est
  tombé : les vivants ne le voient pas et **ne l'entendent pas** (vocal et chat : les morts et les visiteurs ont leur
  salon, comme au Loup-Garou en rond ; `/msg` refusé). Le chat des morts est écrit dans la console **à la fin** de la
  partie (rien ne se lit pendant), et l'écoute admin (`/ecoute`) l'entend.
- **Trois cartes** dessinées par le plugin (en arrière-plan), au **vote** dans le menu des jeux (`carte: auto`,
  `vote-de-la-carte: true`) ou imposées (`carte: manoir|train|base`, ou `leqg minijeux lancer meurtre <graine>
  <carte>`) : **le Manoir du QG** (la nuit : cave, rez-de-chaussée, étage, grenier et jardin à labyrinthe),
  **le Train de nuit** (neuf voitures arrêtées dans une gare sous la neige, la gare et son étage, la plaine, le toit du
  train) et **la Base secrète** (deux niveaux sous la montagne autour de l'atrium du réacteur). Chaque étage a au
  moins deux accès (pas de cul-de-sac) ; on n'ouvre que les portes (rien d'autre ne se casse ni ne s'utilise).
- **Affichage** : barre de boss (« Les armes arrivent dans… », puis le temps restant, rouge la dernière minute),
  ligne au-dessus de la barre (épée prête, flèche dans…, or), tableau à droite (rôle, innocents en vie, or, arc du
  détective en main / au sol / perdu).
- **Stats** (comptées **à la fin** d'une vraie partie, jamais pendant : rien ne trahit un rôle ; jamais pour un
  entraînement) : `mj.meurtre.parties`, `victoires`, `elimine`, `abandons`, `role.meurtrier|detective|innocent`,
  `victoires.meurtrier|detective|innocent`, `meurtres` (victimes du meurtrier), `heros` (a abattu le meurtrier),
  `or` (lingots ramassés).

**Essayer seul** : au salon, `/qg rejoindre meurtre`, puis `leqg minijeux lancer meurtre` : un **entraînement** (l'arc
du détective et l'or, pour visiter la carte ; `leqg minijeux arreter tout` pour finir).

### Le Block Party
De 2 à 15 joueurs (réglable : `jeux.blockparty` dans `minijeux.yml`, au plus 16), 3 à 5 minutes. Une piste de carrés
de couleur (béton, laine, puis terre cuite vers la fin : `terre-cuite: true`), un motif différent à chaque manche ;
la musique joue entre `danse-min-secondes: 3` et `danse-max-secondes: 7`, puis s'arrête : une couleur s'affiche
(titre, ligne au-dessus de la barre, un bloc de la couleur dans les 9 cases de la barre d'objets, barre de boss qui se
vide). Le temps pour la trouver va de `temps-debut-ms: 5000` à `temps-fin-ms: 1500` (il raccourcit à chaque manche).
Ensuite tous les autres carrés disparaissent : qui tombe est éliminé (spectateur). Pas de coups, pas de dégâts de
chute.
- **Musique** : `musique: notes` (des airs joués aux blocs musicaux, notre composition), `disques` (les disques de
  Minecraft) ou `aucune`.
- **Bonus** (`bonus: true`, `bonus-pourcent: 35` de chance à chaque manche, dès la manche `bonus-a-partir-de: 2`) :
  Super saut, Vitesse, Double saut, Gel (ralentit les autres), Sursis (les carrés autour du joueur tiennent 2 s de
  plus à la chute suivante) ; ramassés en marchant dessus.
- **La fin** : le dernier debout gagne ; ceux encore debout après la dernière manche (`manches: 25`) gagnent
  ensemble ; si les derniers tombent à la même manche, ils gagnent ensemble aussi. Classement dans l'ordre des chutes,
  feux d'artifice, bilan, revanche. S'il ne reste qu'un joueur (les autres partis), il gagne.
- **Trois cartes** dessinées par le plugin (taille de la piste selon le nombre de joueurs), au **vote** dans le menu
  (`carte: auto`, `vote-de-la-carte: true`) ou imposées (`carte: boite|foire|plage`, ou `leqg minijeux lancer
  blockparty <graine> <carte>`) : **la Boîte de nuit du QG**, **la Fête foraine** et **la Plage au coucher du
  soleil**. Le DJ et la foule sont des mannequins (sans IA, retirés avec l'arène).
- **Stats** (comptées **à la fin** d'une vraie partie, jamais pour un entraînement) : `mj.blockparty.parties`,
  `victoires`, `elimine`, `abandons`, `manches` (manches tenues), `meilleure-manche` (la plus grande) et `bonus`
  (ramassés).

**Essayer seul** : au salon, `/qg rejoindre blockparty`, puis `leqg minijeux lancer blockparty` : un
**entraînement** (on joue jusqu'à tomber).

### Le Cache-cache déguisé
De 4 à 15 joueurs (réglable : `jeux.cachecache` dans `minijeux.yml`, au plus 16 ; `joueurs-min: 1` permet une
visite seul), 5 à 7 minutes. Un chercheur (deux à partir de `deux-chercheurs-a-partir-de: 9` joueurs) attend
`temps-pour-se-cacher-secondes: 40` dans une salle fermée sous la carte, aveuglé ; les cacheurs, invisibles, sans
pseudo ni objet visible en main, se déguisent en un objet de la carte (menu ; un bloc qui les suit). Immobiles
`secondes-pour-se-figer: 4` sur une case libre posée sur un vrai sol, ils deviennent un **vrai bloc aligné** (un
faux bloc envoyé aux autres joueurs seulement : le monde n'est jamais modifié). La chasse dure `duree-secondes: 360` ;
`coups-pour-trouver: 4` coups d'épée trouvent un cacheur (figé ou non), qui devient chercheur
(`trouve-devient-chercheur: true` ; `false` : il regarde la fin). Les cacheurs ont une épée en bois qui repousse
(`epee-en-bois: true`) et une corne pour **provoquer** (+3 points, toutes les 8 s) ; dans la seconde moitié, chacun
fait un bruit tout seul toutes les `bruit-toutes-les-secondes: 20` (0 : jamais).
- **La fin** : un cacheur jamais trouvé au bout du temps → les cacheurs gagnent ; tout le monde trouvé → les
  chercheurs gagnent. Si tous les chercheurs partent, un cacheur pris au hasard devient chercheur (s'il ne reste
  qu'un cacheur, il gagne) ; si tous les cacheurs partent, les chercheurs gagnent. Récapitulatif (meilleur
  chercheur, plus longue cachette, meilleur déguisement, qui a trouvé qui), bilans, revanche. Personne ne meurt :
  une chute ramène le joueur à sa dernière place.
- **Trois cartes** dessinées par le plugin, au **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true`) ou
  imposées (`carte: village|manoir|entrepot`, ou `leqg minijeux lancer cachecache <graine> <carte>`) : **le Village
  du QG** (13 déguisements), **le Manoir hanté** (11) et **l'Entrepôt du QG** (12), chacun avec beaucoup d'exemplaires
  dans le décor.
- **Rien ne reste** : le bloc qui suit un cacheur n'est jamais enregistré (il disparaît avec un plantage), les faux
  blocs n'existent que chez les joueurs, l'invisibilité, l'aveuglement et le vol permis sont retirés à la fin et le
  coffre de survie remet tout au retour (même après un `kill -9`).
- **Stats** (comptées **à la fin** d'une vraie partie, jamais pour une visite) : `mj.cachecache.role.cacheur`,
  `role.chercheur` (rôle du début), `victoires.cacheur`, `victoires.chercheur`, `trouves` (cacheurs trouvés),
  `survecu` (jamais trouvé) et `provocations`.

**Essayer seul** : au salon, `/qg rejoindre cachecache`, puis `leqg minijeux lancer cachecache` : une **visite** de
la carte (déguisements par clic droit sur le bloc en main, jusqu'à la fin du temps, ou `leqg minijeux arreter
tout`).

### Le Sky Wars
De 2 à 12 joueurs chacun pour soi (réglable : `jeux.skywars` dans `minijeux.yml` ; `joueurs-min: 1` permet un
entraînement seul), ou **par deux** (`joueurs-par-equipe: 2` : 24 joueurs au plus, deux par île, pas de coups entre
coéquipiers, la dernière équipe debout gagne). Une partie dure `duree-minutes: 10` au plus. Chacun commence sur son
île (peinte à sa couleur) dans une **cage de verre** à sa couleur, ouverte à la fin du compte à rebours. La bordure
reste invisible (1 000 blocs) jusqu'à son rétrécissement. **Pas de kits** (exprès : tout le
monde part à égalité, les coffres sont le kit) : les trois coffres de chaque île de départ ont le **même noyau**
(au moins 40 blocs, une arme, deux pièces d'armure, de la nourriture, tirés une fois par partie) et le même nombre de
petits bonus (trois, deux par deux ; 32 objets à lancer au plus par île, un arc toujours avec ses flèches, pas de
doublons) ; les îles du milieu ont mieux, le centre le meilleur (diamant, une ou deux pommes d'or ; quatre coffres
dans la cour et un en hauteur). Les coffres portent un nom (« Coffre de l'île … », « du milieu », « du centre »).
- **Les événements** : `remplissage-secondes: 210` (3:30) → « Les coffres se remplissent ! » (annoncé 30 s avant ;
  0 : jamais) ; `bordure-secondes: 360` (6:00) → la bordure rétrécit autour de l'île du centre en
  `bordure-duree-secondes: 150` ; dehors, elle retire un cœur par seconde (0 : jamais). Au bout de la durée, les
  joueurs encore debout gagnent ensemble (et les derniers tombés au même moment aussi). Un entraînement n'a pas de
  bordure.
- **Les règles du terrain** : on ne casse que les blocs posés par les joueurs (et les plantes, sans butin) ; pas de TNT ; pas de feu qui se
  propage ; la lave et l'eau des seaux se posent et se reprennent (la lave de la carte ne se prend pas ;
  pas d'eau dans un bloc de la carte, une dalle par exemple : il deviendrait cassable) ; une perle
  ou un fruit de chorus ne fait jamais sortir de l'arène. Pas de réapparition : vide, bordure ou mort → spectateur ;
  le dernier à avoir frappé (10 s) a l'élimination. À la mort (hors vide), les objets tombent sur place.
- **Trois cartes** dessinées par le plugin, au **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true`) ou
  imposées (`carte: archipel|volcans|glaces`, ou `leqg minijeux lancer skywars <graine> <carte>`) : **l'Archipel du
  QG** (12 îles), **les Îles volcaniques** (8) et **le Royaume des glaces** (8). Avec plus de joueurs (ou d'équipes)
  que d'îles, c'est l'Archipel.
- **Rien ne reste** : l'arène (îles, blocs posés, lave, eau) est supprimée à la fin ; les objets du Sky Wars ne
  passent jamais en survie (le coffre de survie remet tout au retour, même après un `kill -9`).
- **Stats** (comptées **à la fin** d'une vraie partie, jamais pour un entraînement, pas même un abandon) : `mj.skywars.parties`,
  `victoires`, `eliminations` (joueurs éliminés), `elimine`, `morts`, `abandons` et `coffres` (coffres ouverts).

**Essayer seul** : au salon, `/qg rejoindre skywars`, puis `leqg minijeux lancer skywars` : un **entraînement**
(tomber ramène sur son île ; `/qg quitter` pour arrêter).

### Le Dessine et devine
De 3 à 12 joueurs (réglable : `jeux.dessine` dans `minijeux.yml` ; `joueurs-min: 1` permet un entraînement seul :
10 minutes de dessin libre, rien de compté). Chacun son tour dessine ; chacun dessine `tours: 0` fois (automatique :
2 fois jusqu'à 5 joueurs, 1 fois au-delà ; de 1 à 5 sinon). Le dessinateur choisit un mot parmi trois (facile, moyen,
difficile) en `choix-secondes: 15` (sans choix : le moyen), puis dessine pendant `dessin-secondes: 80` sur un tableau
de 32 × 18 cases (béton) face aux gradins. Les autres devinent dans le chat ; dès la moitié du temps, des lettres se
dévoilent (`indices: true`).
- **Le chat pendant la partie** reste dans la partie : rien ne part vers le chat de la survie ni vers les autres
  parties (même `!` ou `/g`). Le mot trouvé n'est jamais montré à ceux qui cherchent (« X a trouvé ! ») ; « presque »
  (une lettre de différence) seulement à son auteur ; ceux qui ont trouvé et le dessinateur parlent entre eux ; le
  dessinateur ne peut écrire que de petites réactions sans lettre ni chiffre. Le **filtre d'insultes** et le
  **mute** s'appliquent. Ton **mode écoute** (`/ecoute`) voit tout, avec « [Trouvé] » devant les lignes de ceux qui
  savent. Le **journal du serveur** reçoit les lignes de la partie **à la fin de chaque dessin** (sinon le mot
  serait lisible dans la console pendant qu'on le cherche, par exemple sur l'écran partagé de l'admin).
- **Le vocal** : pendant un dessin, ceux qui cherchent encore s'entendent entre eux ; le dessinateur et ceux qui ont
  trouvé les entendent sans être entendus (pour ne rien souffler). `vocal-des-devineurs: false` : chacun cherche
  seul, sans entendre les autres. Entre deux dessins, tout le monde s'entend.
- **Les points** : le premier qui trouve 10, puis 8, 7, 6, 5, 4, puis 3 ; +2 pour un mot moyen, +4 pour un difficile.
  Le dessinateur : 2 par joueur qui trouve, plus le bonus si au moins un a trouvé. Podium (or, fer, cuivre) et
  classement à la fin ; ex æquo à la première place : ils gagnent ensemble.
- **Les mots** (`mots.facile`, `mots.moyen`, `mots.difficile` : 372 mots en français, Minecraft, objets, animaux,
  métiers, actions et mots du QG ; au moins 6 par liste, 28 caractères au plus). Tu peux en ajouter ou en retirer ;
  un mot mal écrit (trop long, vide) est ignoré avec un avertissement dans `leqg diag`. Dans une partie, un mot ne
  revient pas deux fois.
- **Trois salles** dessinées par le plugin, au **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true`) ou
  imposées (`carte: atelier|cinema|classe`, ou `leqg minijeux lancer dessine <graine> <salle>`) : **l'Atelier du QG**,
  **le Cinéma du QG** et **la Salle de classe**, 12 places assises chacune, tableau éclairé sans ombre.
- **Départs** : si le dessinateur part, le mot est révélé et on passe au suivant ; s'il ne reste qu'un joueur, la
  partie s'arrête (il gagne). Rien du jeu (pinceau, palette…) ne passe en survie ; l'arène est supprimée à la fin.
- **Stats** (comptées **à la fin** d'une vraie partie, jamais pour un entraînement) : `mj.dessine.parties`,
  `victoires`, `abandons`, `mots-trouves`, `premiers` (premier à trouver), `dessins-devines` (dessins trouvés par au
  moins un joueur) et `points`.

**Essayer seul** : au salon, `/qg rejoindre dessine`, puis `leqg minijeux lancer dessine` : un **entraînement**
(`/qg quitter` pour arrêter).

### La Capture du drapeau
De 2 à 16 joueurs (réglable : `jeux.drapeau` dans `minijeux.yml` ; à deux, c'est un duel, et `joueurs-min: 1` permet
un entraînement seul : la carte, les drapeaux, rien de compté). Deux équipes, Rouge et Bleue, faites toutes seules à
parts égales ; si quelqu'un part, un joueur change d'équipe pour rééquilibrer, et s'il ne reste qu'une équipe, elle
gagne (« les autres sont partis »).
- **Les règles** : on vole le drapeau ennemi en le touchant ; on marque en le ramenant à son socle, seulement si son
  propre drapeau est à sa place. Le porteur a la bannière sur la tête, brille, va un peu moins vite et se soigne
  quatre fois moins vite. Tué, il lâche le drapeau : un défenseur le renvoie chez lui en le touchant, un attaquant le
  reprend, sinon il revient tout seul (`retour-drapeau-secondes: 25`). Tombé dans le vide ou la lave, il rentre tout
  de suite. Le socle est une petite estrade où l'on monte à pied ; son rayon devient blanc quand le drapeau n'y est
  pas, et un drapeau tombé brille et fait une colonne d'étincelles avec son compte à rebours.
- **Le temps** : `captures: 3` pour gagner tout de suite, sinon l'équipe qui mène au bout de `duree-minutes: 12` ; à
  égalité, mort subite pendant `mort-subite-minutes: 3` au plus (la prochaine capture gagne ; 0 : égalité tout de
  suite).
- **Les morts** : réapparition dans sa base au bout de `reapparition-secondes: 5` (`reapparition-porteur-secondes: 8`
  pour un porteur), protégé `protection-secondes: 3`. Pas de coup entre coéquipiers ni dans les zones de départ (sauf
  contre un porteur : il n'y est jamais protégé).
- **Les classes** (`classes: true`) : Guerrier, Archer, Éclaireur, Constructeur, au choix (l'étoile ; le menu s'ouvre
  tout seul pendant le compte à rebours, et la classe de chacun est gardée d'une partie à l'autre jusqu'au prochain
  redémarrage) ; `false` : tout le monde a l'équipement du Guerrier. Armes et armures sont incassables.
- **Les blocs** : seuls ceux posés par les joueurs se cassent ; on ne pose rien autour d'un drapeau ni dans les zones
  de départ. Pas de feu, pas de perle de l'Ender, pas de faim.
- **Trois cartes** dessinées par le plugin, symétriques (la base bleue est la rouge tournée d'un demi-tour), au
  **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true`) ou imposées (`carte: forts|ville|canyon`, ou
  `leqg minijeux lancer drapeau <graine> <carte>`) : **les Deux Forts**, **la Ville du QG** et **le Canyon**.
- **Stats** (comptées **à la fin** d'une vraie partie, jamais pour un entraînement) : `mj.drapeau.parties`,
  `victoires`, `abandons`, `captures`, `retours` (son drapeau renvoyé chez soi), `vols`, `eliminations` et `morts`.

**Essayer seul** : au salon, `/qg rejoindre drapeau`, puis `leqg minijeux lancer drapeau` : un **entraînement**
(il s'arrête au bout de `duree-minutes`, sans mort subite ; `/qg quitter` pour arrêter avant).

### La Défense du QG
De 1 à 8 joueurs, tous ensemble (réglable : `jeux.defense` dans `minijeux.yml` ; seul, c'est une vraie partie,
comptée). Les joueurs tiennent le QG contre des **vagues de monstres** conduits par le plugin : ils sortent de leurs
antres, vont aux barricades, en arrachent les planches une à une, entrent par les brèches, s'en prennent aux joueurs
debout ou, sinon, au **cœur du QG** (la balise).
- **Les vagues** : `vagues: 15` (0 : **sans fin**, on bat son record), `preparation-secondes: 25` avant la première,
  `repit-secondes: 20` entre deux (boutique ouverte ; l'horloge « prêt » de tous les joueurs fait partir la vague tout
  de suite). Le nombre de monstres grandit à chaque vague et avec le nombre de joueurs, jamais plus de
  `monstres-en-meme-temps: 40` à la fois (80 au plus) ; `difficulte: facile|normale|difficile` change leur nombre,
  leur vie et leurs coups. Les deux premières vagues sont douces (une puis deux entrées attaquées, planches
  arrachées lentement). Un mini-boss (la Brute, le Bourreau) toutes les cinq vagues, le Roi Squelette à la dernière :
  annoncé 10 s avant, il sort d'une antre.
- **Le cœur** : `vie-du-coeur: 100`, plus un quart par joueur (2 joueurs : 150) ; 1 à 3 points par coup, 15 % du
  réglage rendus à chaque répit. Détruit, la partie est perdue ; elle l'est aussi quand plus personne n'est debout.
- **À terre** : un joueur sans vie tombe à terre (lenteur, il brille, plus aucun coup ne le touche) ; un copain
  accroupi à côté le relève en `relever-secondes: 3`, sinon il est hors jeu (spectateur) au bout de
  `a-terre-secondes: 30` et revient avec ses affaires à la fin de la vague. Seul, il se relève tout seul en 8 s, une
  fois par vague.
- **Les pièces** : `pieces-au-depart: 50`, puis 5 par coup, une prime par monstre abattu, 10 par planche reclouée,
  75 par copain relevé et une prime de fin de vague. La boutique (émeraude ou Marchand du QG) vend armes, armures,
  soins, améliorations, et pour le QG : reclouer toutes les barricades, soigner le cœur, un golem de fer. Les
  **portes** vers les autres salles s'achètent (prix × `prix-des-portes: 100` %) ; certaines salles débloquent les
  meilleurs articles (Armurerie), la régénération, la trousse et un coin des soins (Infirmerie), un coffre de
  ravitaillement par vague et des planches reclouées deux fois plus vite (Réserve, Grange, Hangar).
- **Les monstres** ne brûlent pas au soleil, ne cassent aucun bloc (creepers compris : leur explosion abîme seulement
  le cœur), ne laissent rien tomber, ne sortent jamais de l'arène (un monstre coincé est replacé à son antre). Un
  `/kill` de l'admin les emporte comme s'ils étaient abattus. Les joueurs ne peuvent pas sortir du QG.
- **Trois cartes** dessinées par le plugin, au **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true`) ou
  imposées (`carte: qg|village|base`, ou `leqg minijeux lancer defense <graine> <carte>`) : **le QG assiégé**, **le
  Village du QG** (la nuit) et **la Base enneigée**.
- **Stats** (comptées **à la fin** d'une partie jouée jusqu'au bout) : `mj.defense.parties`, `victoires`,
  `abandons`, `vagues` (vagues tenues), `monstres` (abattus), `boss`, `releves`, `planches` (reclouées) et `record`
  (le plus de vagues tenues en une partie).

**Essayer seul** : au salon, `/qg rejoindre defense`, puis `leqg minijeux lancer defense` (`/qg quitter` pour
arrêter).

### Le Death Run
De 2 à 12 joueurs (réglable : `jeux.deathrun` dans `minijeux.yml`). Un **piégeur** (deux à partir de
`deux-piegeurs-des: 10` joueurs ; 0 : toujours un seul) contre des **coureurs** sur un long parcours : le premier
arrivé gagne ; si personne n'arrive avant `duree-manche-secondes: 300`, le piégeur gagne. Le piégeur est tiré au
sort, en évitant celui de la partie d'avant.
- **Les pièges** (15 par parcours) : le piégeur les déclenche avec le bouton de son pupitre ou sa télécommande (un
  levier). Ils se remettent tout seuls ; les voyants (pupitre et mur) disent vert = prêt, orange = en marche, rouge =
  en recharge, gris = déjà utilisé (quelques pièges ne servent qu'une fois). `recharge-pourcent: 100` règle la
  recharge (50 = deux fois plus vite, 300 = trois fois plus lent). Aucun piège ne laisse le coureur sans chance (un
  test le vérifie pour chaque piège de chaque carte). Un piège déclenché prévient d'abord (cliquetis, fumée) :
  `avertissement-ms: 400` (de 0 à 1000 ; **0 = les pièges partent sans prévenir**, plus dur).
- **La chasse** (`chasse: true`) : les coureurs arrivés reçoivent une épée et peuvent monter dans la cabine ; un coup
  attrape le piégeur (ses pièges s'arrêtent alors ; à deux piégeurs, quand les deux sont attrapés). Un arrivé ne
  peut plus revenir dans le couloir (il est remis dans la salle d'arrivée). Quand plus personne ne court, les arrivés ont encore
  `chasse-fin-secondes: 20` pour l'attraper (0 : la manche s'arrête tout de suite). Si le piégeur part, les pièges
  partent tout seuls quand on passe dessus (`pieges-tout-seuls: true` ; `false` : la voie est libre).
- **Les manches** : `manches: 1` ; jusqu'à `chacun-son-tour-jusqua: 4` joueurs, chacun est piégeur une fois (autant
  de manches que de joueurs, 0 : jamais ; un joueur parti avant son tour de piégeur retire sa manche). En plusieurs manches, des points : 5, 3, 2 puis 1 aux arrivés, 1 au
  piégeur par coureur piégé et 3 de plus si personne n'arrive.
- **Pas de triche** : vol, perles, élytres refusés ; un plafond invisible bien au-dessus du couloir (jamais à portée
  de saut) ; on ne peut pas casser ni poser de blocs.
- **Seul** (`joueurs-min: 1`, ou `leqg minijeux lancer deathrun` avec un seul joueur) : une **visite** ; les pièges
  partent tout seuls, une chute ramène au dernier endroit sûr, rien n'est compté.
- **Trois cartes** dessinées par le plugin, au **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true`) ou
  imposées (`carte: temple|usine|glace`, ou `leqg minijeux lancer deathrun <graine> <carte>`) : **le Temple du QG**,
  **l'Usine du QG** et **le Château de glace**.
- **Stats** (comptées **à la fin** d'une partie jouée jusqu'au bout) : `mj.deathrun.parties`, `victoires`,
  `victoires-coureur`, `victoires-piegeur`, `arrivees`, `pieges` (pièges déclenchés), `morts-piegees` (coureurs
  tués par ses pièges) et `meilleur-temps-temple|usine|glace` (en millisecondes, le plus petit gardé).

**Essayer seul** : au salon, `/qg rejoindre deathrun`, puis `leqg minijeux lancer deathrun` (`/qg quitter` pour
arrêter).

### Le Mur
De 2 à 15 joueurs (réglable : `jeux.lemur` dans `minijeux.yml`, jusqu'à 16). Des murs troués (dessinés en blocs
d'affichage, sans vrais blocs) foncent sur un plateau carré : il faut se mettre dans un trou, dans la bonne position
(debout, accroupi ou en sautant par-dessus une marche), sinon le mur pousse dans le vide (éliminé). Le dernier debout
gagne la manche ; ceux encore debout après la dernière vague (`vagues: 20`, de 3 à 60) gagnent ensemble.
- **Le plateau** grandit avec les joueurs (11 blocs de côté jusqu'à 4 joueurs, 13, 15, puis 17 à partir de 13).
  Autour, rien où se cogner : ni barrière ni mur invisible, on tombe librement. Le décor plus loin (gradins,
  lampes, quais) n'est pas un abri : un joueur qui s'y pose est éliminé comme s'il était tombé.
- **Les vagues** : 17 formes (bonhomme, porte, T, cœur, étoile, U, H, L, Y, éclair, niche, tunnel, chat,
  saute-mouton, haie, grenouille, logo du QG) et de grandes ouvertures, avec le nom de la forme écrit en grand
  au-dessus du mur. Au début, une place de plus que de joueurs ; à partir de `moins-de-places-des-la-vague: 6`, une
  vague sur deux a une place de moins (il faut se pousser), l'autre juste autant. Les murs accélèrent à chaque vague
  (2,5 blocs/s au départ, 0,3 de plus par vague, 7 au plus ; un mur à sauter ne dépasse jamais 3, même avec
  `vitesse-pourcent` au-dessus de 100 : « SAUTE ! » s'affiche au bon moment) :
  `vitesse-pourcent: 100` (50 à 200) et `acceleration-pourcent: 100` (0 à 300). Deux murs à la suite à partir de la
  vague 5, d'autres côtés à partir de la vague 7.
- **L'aperçu au sol** (`apercu-au-sol: true`) : les places sont peintes en pointillés sur le plateau avant que le mur
  arrive (vert, jaune, bleu ; le tour de chaque trou du mur a la même couleur). `false` : plus dur.
- **La poussée** : `poussee-pourcent: 100` (30 à 200) règle la force du mur ; `se-pousser: true` : un coup pousse un
  autre joueur, sans dégâts (s'il tombe dans les 4 secondes, l'élimination est comptée au pousseur).
- **Les bonus** (`bonus: true`) : à partir de la vague 3, parfois, un **Super saut** (un bond par-dessus le mur, une
  fois) ou un **Sablier** (tous les murs ralentissent de 40 %), à ramasser en marchant dessus.
- **Les manches** : `manches: 1` (jusqu'à 5) ; en plusieurs manches, un point au(x) gagnant(s) de chaque manche.
- **Seul** (`joueurs-min: 1`, ou `leqg minijeux lancer lemur` avec un seul joueur) : un **entraînement**, les 17 formes
  une à une, à vitesse fixe (2,8 blocs/s) ; une chute ramène sur le plateau et la même forme revient (3 essais, puis
  la suivante) ; rien n'est compté.
- **Fin de manche** : elle n'est jugée qu'une fois le mur passé ; ceux qu'un même mur a fait tomber ensemble en
  dernier gagnent ensemble (« Égalité »). À la fin : l'ordre des chutes, le plus de murs passés et la vitesse atteinte.
- **Trois cartes** dessinées par le plugin, au **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true`) ou
  imposées (`carte: studio|docks|temple`, ou `leqg minijeux lancer lemur <graine> <carte>`) : **le Plateau télé**,
  **le Quai des Docks** et **le Temple dans les nuages**.
- **Stats** (comptées **à la fin** d'une partie jouée jusqu'au bout) : `mj.lemur.parties`, `victoires`,
  `eliminations` (joueurs poussés dans le vide), `elimine`, `abandons`, `murs-passes`, `poussees` (joueurs poussés
  dans le vide) et `record-murs` (le plus de murs passés en une partie : un maximum, pas une somme).
- **Dans la console** : chaque mur est écrit avec ses places (`[minijeux] Le Mur lemur_3 : mur 2 (vague 2, nord,
  2.80 blocs/s, le L, le bonhomme, le Y) : places x=-5 debout, x=0 debout, x=4 debout.`).

**Essayer seul** : au salon, `/qg rejoindre lemur`, puis `leqg minijeux lancer lemur` (`/qg quitter` pour arrêter).

### Parkour et Dropper
De 1 à 15 joueurs (réglable : `jeux.parkour` dans `minijeux.yml`). **Un seul jeu, deux modes** : la carte choisie
décide. Tout le monde part en même temps, chacun avec son chrono (compté en ticks du jeu, affiché au centième) ; le
premier arrivé gagne. Seul, on joue contre ses records.
- **Parkour** : des sauts tous faisables au clavier (vérifiés par le code : chaque saut est simulé avec la physique
  du jeu), des **points de sauvegarde** (plaque d'or, bougies, bord lumineux) ; une chute ramène au dernier point
  passé. 60 à 80 appuis et 7 points par parcours, dont des sauts « de pro » à la fin (saut de 4 avec élan, saut sous
  un plafond, échelle à contourner), tous prouvés par la simulation.
  Ni vol, ni raccourci, ni mur invisible : on peut sortir du parcours, on retombe simplement au dernier point.
- **Dropper** : cinq puits à la suite (du facile au dur, 100 à 150 blocs de chute, 6 à 10 obstacles chacun), il faut tomber jusqu'à l'eau sans rien toucher ;
  toucher quoi que ce soit (ou sortir du puits) fait recommencer ce puits. Ni mort ni dégâts dans ce jeu.
- **Les autres** : jamais de collision ni de coups ; transparents (`autres-caches: false`) ou cachés (`true`) au
  départ, chacun change avec l'objet « Cacher les autres ».
- **Objets** : « Retour au point » / « Recommencer le niveau », « Recommencer » (tout depuis le début, chrono à zéro),
  « Cacher / Montrer les autres ».
- **La fin** : tous arrivés, ou `fin-apres-le-premier-secondes: 60` après le premier (0 = jusqu'au temps limite), ou
  le temps limite (`temps-parkour-secondes: 300`, `temps-dropper-secondes: 240`, de 60 à 1800). Classement : les
  arrivés par temps, puis les autres par points passés.
- **Six cartes** dessinées par le plugin, au **vote** dans le menu (`carte: auto`, `vote-de-la-carte: true` ; `mode:
  les-deux|parkour|dropper` quand personne ne vote) ou imposées (`carte: toits|jungle|volcan|tour|mine|ciel`, ou
  `leqg minijeux lancer parkour <graine> <carte>`) : Parkour **les Toits du QG**, **la Jungle**, **le Volcan** ;
  Dropper **la Tour du QG**, **le Puits de la mine**, **la Chute dans le ciel**.
- **Stats** : le record `mj.parkour.meilleur-temps-<carte>` (en millisecondes, le plus petit gardé) est écrit dès
  l'arrivée, même seul ; les autres sont comptées **à la fin** d'une partie à plusieurs jouée jusqu'au bout :
  `mj.parkour.parties`, `victoires`, `abandons`, `arrivees`, `chutes` (chutes au Parkour, puits ratés au Dropper) et
  `points` (points de sauvegarde passés ou puits réussis).

**Effacer des records** (ex. ceux d'un essai) : `leqg minijeux records effacer <carte|tout>` (pour tout le monde ;
`toits`, `jungle`, `volcan`, `tour`, `mine` ou `ciel`).

**Essayer seul** : au salon, `/qg rejoindre parkour`, puis `leqg minijeux lancer parkour` (`/qg quitter` pour
arrêter).

### Manhunt
De 2 à 15 joueurs (réglable : `jeux.manhunt` dans `minijeux.yml` ; `joueurs-min: 1` permet l'entraînement seul). Les
**coureurs** doivent tuer le dragon de l'End, les **chasseurs** les attraper avant. **Chaque partie a son monde
entier** : une surface, un Nether et un End neufs (`partie_manhunt_N`, `_nether`, `_end`, à côté des autres arènes),
liés entre eux (les portails restent dans la partie), **déchargés et supprimés à la fin** ; un trio oublié par un
plantage est supprimé au démarrage suivant. La survie n'est jamais touchée (coffre de survie comme pour tous les jeux).
- **Rôles** : `coureurs: auto` (1, puis 2 à partir de `deux-coureurs-des: 6` joueurs) ou un nombre de 1 à 5 (il reste
  toujours un chasseur) ; `volontaires: true` : on se propose dans le menu des jeux, sinon tirage au sort. Un coureur
  parti pendant la préparation est remplacé avant le départ.
- **Départ** : un paysage cherché autour du centre (`carte: auto|plaines|foret|montagnes|nord|desert`, au vote avec
  `vote-de-la-carte: true`) ; le plugin y construit le **Camp du QG** et la cage des chasseurs. **Avance**
  `avance-secondes: 25` (0 à 120) : les chasseurs attendent, aveuglés, dans la cage.
- **Boussole des chasseurs** : le coureur le plus proche, ou son portail s'il a changé de dimension ; accroupi + clic
  droit pour choisir le coureur suivi.
- **Morts** : les chasseurs réapparaissent (à leur lit noté ou au camp) ; un coureur a `vies-coureur: 1` (1 à 5), puis
  regarde la fin. Seuls les coureurs blessent le dragon.
- **Fin** : dragon tué → les coureurs gagnent ; plus de coureur → les chasseurs ; `temps-limite-minutes: 90` (10 à 240)
  → les chasseurs ; plus de chasseur → forfait, les coureurs gagnent.
- **Déconnexion** : la place est gardée `absence-secondes: 120` (0 à 600 ; 0 = abandon tout de suite) ; à la
  reconnexion, le joueur est ramené tout seul à sa place, avec ses affaires de la partie.
- **Autres réglages** : `depart-rapide: false` (outils en pierre, pain, bois pour tous), `difficulte: normale`
  (`facile`, `normale`, `difficile`), `parties-en-meme-temps: 1` (1 à 3).
- **Mémoire** : une partie charge un monde entier. Au banc, une partie à 15 joueurs dispersés tient 19 TPS et prend
  environ **300 Mo de plus** pendant qu'elle tourne (tout est rendu à la fin). Sur la MyBox 8, garde **une partie à la
  fois** (`parties-en-meme-temps: 1`) : une 2e partie demandée attend la fin de la première.
- **Pas de radio d'équipe** : les chasseurs parlent au vocal de proximité (ou au chat).
- **Stats** (comptées à la fin d'une partie à plusieurs jouée jusqu'au bout) : `mj.manhunt.parties`, `victoires`,
  `abandons`, `victoires-coureur`, `victoires-chasseur`, `dragons`, `kills-coureur` (coureurs tués par un chasseur),
  `morts` et `meilleur-temps-dragon` (le plus court, en millisecondes).

**Essayer seul** : mets `joueurs-min: 1` sous `jeux.manhunt` dans `minijeux.yml`, `leqg reload`, puis au salon
`/qg rejoindre manhunt` et `leqg minijeux lancer manhunt` (`/qg quitter` pour arrêter).

**Décorer le salon** : va au salon (`/minijeux`), passe en créatif (`/gamemode creative`) : un op en créatif peut y
poser et casser des blocs ; le salon est gardé d'un redémarrage à l'autre.

**Aller voir un joueur aux mini-jeux** : le menu admin (`/admin`) refuse « Aller vers » et « Faire venir » d'un monde à
l'autre, avec la marche à suivre : pour le rejoindre, passe par `/minijeux` comme tout le monde ; pour le faire
venir, renvoie-le d'abord en survie (`leqg minijeux renvoyer <joueur>`). De même, un `/tp` ou un `execute in …` qui
ferait passer quelqu'un d'un monde à l'autre est annulé (« Téléportation refusée » dans la console).

### Les coffres de survie
Ils sont dans `plugins/LEQG/minijeux/coffres/`, hors de `data.yml` :
- `<uuid>.json` : le coffre en cours d'un joueur aux mini-jeux, et `secours/<uuid>.json`, sa seconde copie ;
- `archives/<uuid>/<session>.json` : les coffres rendus, gardés 30 jours (et toujours les 5 derniers) ;
- `orphelins/<uuid>/<session>.json` : les coffres jamais appliqués (voir ci-dessous), **jamais supprimés** ;
- `abimes/` : les fichiers abîmés mis de côté (une copie principale remplacée par sa seconde copie, ou un coffre
  illisible réglé par `rendre` ou `liberer`), jamais supprimés ;
- `journal.log` : une ligne par passage (départ, retour, réparation, orphelin, quarantaine).

Chaque fichier commence par un résumé lisible (« 23 objets, 4 dans le coffre de l'Ender, niveau 12… »). **Ne les
modifie pas** : une empreinte SHA-256 vérifie le contenu ; un fichier modifié à la main est refusé (puis la seconde
copie est utilisée).

`leqg coffre <joueur>` les liste (en cours, seconde copie, archives, orphelins, avec leur état et leur résumé) et dit
où en est le joueur (en survie, aux mini-jeux, en quarantaine). Ensuite :
- `leqg coffre <joueur> voir <session>` ouvre une **copie en lecture seule** de ce coffre (inventaire, barre,
  armure, main secondaire ; ajoute `ender` pour le coffre de l'Ender) ; rien ne peut en être pris. Depuis la console,
  la liste des objets ;
- `leqg coffre <joueur> rendre <session>` (joueur connecté) : lui remet ce coffre, à sa position. Son état actuel est
  d'abord mis de côté dans ses archives (rien n'est perdu) ;
- `leqg coffre <joueur> liberer` : sort un joueur de quarantaine en lui laissant son état actuel ; le coffre illisible
  est rangé dans `abimes/` (gardé). Cela sert aussi pour un joueur dont un ancien coffre illisible bloque les départs
  (« Un ancien coffre de survie t'attend encore »).

Après `rendre` d'un joueur en quarantaine, son coffre illisible est lui aussi rangé dans `abimes/`.

### Après un plantage, une coupure, un arrêt
- **Arrêt normal** (`stop`, bouton Arrêter, fin de `leqg redemarrer`) : tous les joueurs aux mini-jeux sont ramenés
  en survie avant l'arrêt (la console écrit « Arrêt : 2 joueurs ramenés des mini-jeux en survie avec leurs
  affaires. »).
- **Déconnexion** aux mini-jeux : à sa prochaine connexion, le joueur réapparaît directement en survie avec ses
  affaires (« Te revoilà en survie avec toutes tes affaires (tu étais aux mini-jeux à ta dernière visite). »).
- **Plantage** (ou coupure de courant) : au redémarrage, chaque coffre en cours est réglé tout seul. Si le joueur
  avait été enregistré par Minecraft depuis son départ, son coffre lui est rendu à sa connexion. S'il ne l'avait
  pas encore été (plantage juste après son départ), il retrouve l'état de survie de la **dernière sauvegarde du
  monde**, comme tout le reste du monde, et son coffre (plus récent de quelques instants) est rangé aux
  **orphelins** : une ligne ⚠ dans `leqg diag coffres`, un message aux admins. Rien n'est perdu ni dédoublé : si le
  joueur réclame ce qu'il avait juste avant de partir, `leqg coffre <joueur> voir <session>` le montre, et `rendre`
  le lui remet.
- **Coffre abîmé** (disque, fichier modifié) : la seconde copie est utilisée et la principale réparée (une ligne dans la
  console). Si les deux sont abîmées, le joueur est mis en **quarantaine** : spectateur en survie, inventaire non
  touché, fichiers gardés, admins prévenus (« ⚠ Coffre de survie illisible pour … »). Règle-le avec
  `leqg coffre <joueur>` : `rendre` une archive ou un orphelin, ou `liberer`.
- **Mode sécurité** (§ 6) : les mini-jeux sont fermés (« fermés pour maintenance »), mais les coffres marchent : un op
  qui était aux mini-jeux retrouve sa survie en se connectant ; un joueur expulsé garde son coffre intact, qui lui est
  rendu une fois `data.yml` réparé.
- **Disque plein** (moins de 50 Mo) ou dossier des coffres en lecture seule : plus aucun départ (« tes affaires ne
  pourraient pas être mises de côté en sécurité »), les retours marchent toujours.

### Ce que l'admin peut contourner (à éviter)
Les admins sont de confiance : certaines commandes d'op traversent quand même les mondes, par exemple `/clone … to
<dimension>`, `/data modify` sur un joueur, `/item replace` sur le coffre de l'Ender d'un joueur aux mini-jeux (ce
qui est donné là-bas disparaît au retour), `/attribute` (un modificateur ajouté aux mini-jeux reste après le retour :
seuls ceux de LEQG sont retirés), ou un éditeur d'inventaire hors ligne qui modifierait le fichier d'un joueur dont le
coffre est en cours. Ne t'en sers pas sur un joueur aux mini-jeux.

## 10. Le Loup-Garou en temps réel

### Ce que c'est
Depuis la 2.4.0 : une partie de Loup-Garou jouée **dans le monde de survie**, en temps réel (le jour de Minecraft est
le jour du jeu, une partie dure 1 h à 1 h 30 pour 6 ou 7 joueurs). Ce n'est pas un mini-jeu : personne ne change de
monde, on continue sa survie. Les règles pour les joueurs sont dans le guide du joueur (§ 10) et en jeu
(`/lg regles`). **N'importe qui** crée et lance une partie ; une seule à la fois.

**Ce que la partie ne touche jamais** : inventaires (sauf les objets du jeu, marqués, retirés partout à la fin),
coffre de l'Ender, expérience, progrès, recettes, vraies morts et tombes GravesX. Une mort du jeu n'est pas une vraie
mort : rien n'est perdu.

**Pendant une partie, pour les joueurs de la partie** (les autres ne voient presque aucune différence) :
- pseudos au-dessus des têtes, barre de repérage, « ● » de la liste (Tab) et carte squaremap : cachés ;
- coups entre un joueur de la partie et n'importe qui : annulés ; rien à casser, poser ou ouvrir chez un autre joueur
  de la partie ; une zone autour de la mairie (500 blocs par défaut) ; pas de mini-jeux ;
- **le lit ne fait plus passer la nuit, pour tout le serveur** (un message le dit à ceux qui dorment) ;
- **talkie-walkie normal, `!`, `/g`, `/msg` (dans les deux sens), `/me`, groupes du vocal : coupés** (« 🐺 Pas de
  /msg pendant la partie de Loup-Garou… ») ; à la place, deux radios du jeu sur des canaux réservés : la radio du
  village (le jour, talkie-walkie normal) et la radio des loups (**rouge** depuis la 2.5.3 : talkie-walkie rouge avec
  le pack de ressources, colorant rouge sans lui). Chacune s'allume quand on peut parler dedans. `leqg voix info` (depuis la console, ou par un admin qui ne joue pas) les
  montre comme « écoute [village, meute] » ;
- un **mort du jeu** n'est plus vu ni entendu par les vivants de la partie, ni par ceux qui ne jouent pas ; il parle
  aux autres morts (vocal relayé, chat « ☠ [Au-delà] », qui reste dans le journal du serveur).

### L'admin et la partie
- **L'écoute (`/ecoute`) est refusée à un joueur de la partie**, même admin (« pas d'écoute pendant la partie (ce
  serait tricher) »), et son écoute est coupée quand il rejoint (annoncé à tous). Un admin qui **ne joue pas** écoute
  comme d'habitude, toujours annoncé : il entend aussi les radios du jeu et les morts, et lit le chat de la meute.
- Un admin qui joue ne peut pas se téléporter vers un autre joueur de la partie ni le faire venir (menu `/admin`),
  et `leqg lg etat` ne lui montre pas les rôles.
- **Le journal du serveur** : les rôles n'y sont écrits **qu'à la fin** (« [loupgarou] Fin de la partie … Rôles :
  … »), avec les messages que les loups se sont écrits en commençant par `#` (« [loupgarou] Meute, jour 2, Pseudo :
  … »). `/lg meute <message>` marche aussi, mais Minecraft écrit chaque commande tapée dans la console (« Pseudo issued
  server command: /lg meute … ») : les loups ont intérêt à utiliser `#`.

### Pause, plantage, redémarrage
- **`/lg pause`** (l'organisateur ou un admin) : plus rien ne se joue (ni vote, ni nuit), une barre « ⏸ Partie en
  pause » s'affiche ; le temps du monde continue pour la survie. **`/lg reprendre`** : la partie reprend au **lever du
  soleil suivant** ; la journée de la pause est oubliée et ne compte pas.
- **Une pause oubliée** ne dure pas toujours : après **2 heures** de pause (serveur allumé ; un serveur éteint ne
  compte pas) sans `/lg reprendre`, la partie est **arrêtée** toute seule (rappel 10 minutes avant), et tout redevient
  normal (pseudos, repérage, carte, chat, talkie, mini-jeux, sommeil).
- **Après un redémarrage ou un plantage**, la partie relue est **en attente** (console : « [loupgarou] Partie relue :
  jour 2, la nuit, 6 vivants, en pause — en attente de /lg reprendre (organisateur ou admin). »). Quand tout le monde
  est revenu, l'organisateur (ou un admin, ou n'importe quel joueur de la partie si l'organisateur n'est pas
  connecté) tape `/lg reprendre` : ce qui aurait dû se passer pendant l'attente est joué dans l'ordre. Après un
  plantage, le monde repart de sa dernière sauvegarde : la partie lui rend l'heure qu'il avait (« L'heure du monde
  avait reculé au redémarrage … »).
- **Un joueur déconnecté** garde son rôle ; absent plus d'un jour Minecraft (`absence-jours`), il « quitte le
  village » (carte retournée). À sa reconnexion, tout ce qui avait été caché ou donné lui est rendu ou retiré.
- **`/time set` vers une heure plus tôt** : pour le jeu, c'est un saut en avant jusqu'à cette heure le lendemain ;
  chaque étape manquée est jouée dans l'ordre. Mieux vaut ne pas toucher à l'heure pendant une partie.
- **`partie.yml` abîmé** (`plugins/LEQG/loupgarou/`) : la sauvegarde `partie.yml.bak` est relue (une ligne ⚠ dans la
  console). Si les deux sont illisibles, la partie est abandonnée (message dans la console, fichier gardé à côté sous
  le nom `partie.yml.illisible-<date>`) et tout ce que la partie avait posé est défait : objets du jeu retirés à la
  connexion de chacun, pseudos et barre de repérage rendus, tombes de décor retirées.
- **`/lg arreter`** (organisateur ou admin) ou `leqg lg arreter` : fin sans vainqueur, cartes retournées, tout est
  défait, la partie est rangée dans `plugins/LEQG/loupgarou/historique/`. `leqg lg nettoyer` retire ce qui
  traînerait encore chez les joueurs connectés (objets du jeu, tombes de décor).

### Les réglages (`loupgarou.yml`)
Commenté en français : le mode proposé à la création, le nombre de joueurs (4 à 12), `jours-max` (le village est
« maudit » après 8 jours sans vainqueur), `absence-jours` (1), la taille des maisons et leurs écarts, la mairie, la
zone (`zone.rayon-par-defaut: 500`), les heures du jour de jeu (cloche à 6 000, vote à 9 600, nuit à 13 000…) et les
compositions des modes simple, normal et max. Les choix du propriétaire : à 6 joueurs, 1 loup, Voyante, Salvateur,
Sorcière, Chasseur et Villageois ; à 7, 2 loups, Voyante, Sorcière, Chasseur et 2 Villageois. `leqg reload` le relit.

## 11. Le lien avec Discord (depuis la 2.5.0 ; comptes liés et stats depuis la 2.5.1 ; inventaire et fiche depuis la 2.5.3)

### Ce que c'est
Le bot Discord du QG (« le QG ») peut poster dans un salon du Discord (catégorie 📼 Journal, visible par tous en
lecture seule) ce qui arrive au serveur : **démarré**, **arrêté**, **redémarrage prévu** (et annulé), **maintenance**
(et sa fin), **nouvelle version** posée puis installée, **plantage** (vu après coup, au démarrage suivant), serveur
**figé** ou **injoignable** puis revenu. Les sanctions (expulsion, ban, avertissement) ne vont **jamais** dans ce
salon public : seulement, si le bot le fait, dans le salon de modération de l'équipe. **Aucune commande n'est
écrite**, ni celles des joueurs ni les tiennes, et **rien ne peut être commandé depuis Discord** : le bot ne peut que
lire l'état du serveur et ces événements (liste fermée, une nouvelle version du plugin pour en ajouter).

Comment : c'est le bot qui appelle le serveur, toutes les 10 secondes, sur un **3e port dédié** de Minestrator ;
les messages sont chiffrés avec un mot de passe long que le plugin crée tout seul. Si le bot est éteint, le serveur
garde ses événements de côté (14 jours, 2 000 au plus) et le bot les rattrape. Installation pas à pas : [guide
Minestrator](DEPLOIEMENT-MINESTRATOR.md), § 14, « Passer de la 2.4.1 à la 2.5.0 ».

### Les réglages (`discord.yml`)
- `actif` : `false` par défaut (rien n'est ouvert, rien n'est noté) ; `true` pour allumer.
- `api.port` : le 3e port dédié (onglet Accès), le même que `MC_API_PORT` dans le `.env` du bot.
- `api.adresses-autorisees` : facultatif, l'IP du VPS du bot (`["203.0.113.10"]`) ; vide = toutes. Ne la remplis
  que si `leqg discord diag` montre bien cette IP comme « IP vue ».
- `carte.lien` : facultatif, l'adresse publique de la carte (`http://IP:PORT`), donnée au bot pour ses liens.
- `liaison.duree-code` (2.5.1) : durée d'un code de liaison (`10m`) ; `stats.compter-insultes` (2.5.1) : `false` ;
  `stats.instantanes-jours` (2.5.1) : `60`.

`leqg reload` relit le fichier : si tu as allumé ou éteint le lien, ou changé le port, il ferme et rouvre l'API (la
console le dit : « API ouverte sur le port … », « Port changé (… → …) : API rouverte … »). Si le port ne s'ouvre pas
(déjà pris), la console et `leqg diag` le disent et le reste de LEQG marche normalement.

### Le mot de passe du bot
Il est dans `plugins/LEQG/discord/secret.txt`, **jamais dans `discord.yml`** (ce fichier peut être partagé pour
demander de l'aide) et **jamais affiché** : `leqg discord secret` dit où il est et ses 4 premiers caractères (pour
vérifier que le bot a le bon). Copie toute la ligne du fichier dans le `.env` du bot (`MC_SECRET=`).
`leqg discord secret nouveau` en fabrique un autre : l'ancien cesse aussitôt de marcher, recopie le nouveau dans le bot.

### `leqg discord diag`
- `✔ Dernière requête du bot il y a 4 s (etat, IP vue : …, 120 requêtes depuis le démarrage) — horloge du VPS : 0,1 s` :
  tout va bien. `leqg diag` résume : `✔ Discord : relié, le bot est passé il y a 4 s`.
- `⚠ Le bot n'est pas encore passé depuis le démarrage` / `le bot ne passe plus` : bot éteint, ou `MC_HOST`,
  `MC_API_PORT` faux, ou port pas réservé.
- `Requêtes refusées : mauvais mot de passe 3, …` : `MC_SECRET` n'est pas la bonne ligne. Les autres refus (« pas
  pour nous (404) », « trop lentes ») viennent en général de robots qui essaient tous les ports d'Internet : rien à
  faire, ils ne reçoivent qu'une réponse vide.
- `L'horloge du VPS a 75 s d'écart` : les requêtes de plus de 60 s d'écart sont refusées ; remets le VPS à l'heure.
- `Adresse … ignorée jusqu'à …` : 20 essais ratés (ou connexions trop lentes) en une minute depuis cette adresse ; elle est ignorée 10 minutes
  (une ligne dans la console). `leqg discord debloquer` lève le blocage tout de suite (par exemple après avoir corrigé
  le mot de passe du bot).
- `Journal : 37 événements gardés, dernier n° 412 — 0 événement en attente du bot`.
- `Au démarrage : arrêt brutal constaté (dernière activité à …)` : le serveur s'était arrêté sans passer par un arrêt
  normal (plantage, ou arrêt forcé) ; le bot l'a dit dans le salon.

### Lier les comptes Discord et Minecraft (depuis la 2.5.1)
- **Le joueur lui-même** : en jeu, `/discord lier` lui donne un code de 6 caractères (cliquable pour le copier),
  valable 10 minutes et une seule fois ; il le tape sur le Discord du QG (`/minecraft lier code:…`). En jeu, il voit
  aussitôt « ✔ Ton compte est lié à Discord : @son_nom », un lien « Ce n'est pas moi → délier » et ce que la liaison
  change. `/discord delier` (en jeu) ou `/minecraft delier` (sur Discord) délie. `/discord` seul dit où il en est
  (et donne le lien d'invitation de `config.yml`, `discord:`).
- Un compte Discord ↔ un seul compte Minecraft, et inversement. Un nouveau code annule le précédent.
- Sécurité : 5 codes faux par compte Discord et par heure ; **30 codes faux en tout dans l'heure ferment les
  liaisons pendant 1 h** (`leqg discord diag` le dit ; `leqg discord debloquer` les rouvre). Le seul vrai risque est
  qu'un joueur donne son code : le message lui dit de ne le donner à personne, même pas à un admin.
- **Les administrateurs Discord** peuvent lier ou délier un compte eux-mêmes, sans code, même pour un joueur hors
  ligne (s'il est déjà venu sur le serveur) : le joueur reçoit un message privé du bot, et un message en jeu (tout de
  suite, ou à sa prochaine connexion : « Pendant ton absence (date) : un admin (nom) a lié ton compte … »).
- `leqg discord liens` : qui est lié à qui (pseudo ↔ @nom Discord, depuis quand, par qui). `leqg discord delier
  <pseudo>` : délie (le joueur est prévenu en jeu).
- Chaque liaison ou déliaison est envoyée au bot comme événement « équipe » : il la met dans le salon de modération
  de l'équipe, **jamais** dans le salon public des logs. Aucune commande n'est écrite pour autant (ni `/discord`, ni
  `leqg discord`).
- `discord.yml`, `liaison.duree-code` : la durée d'un code (2 à 60 minutes, `10m` par défaut).

### Les stats (depuis la 2.5.1)
Elles tournent **même lien Discord éteint** (pour avoir de l'historique), et ne démarrent pas en mode sécurité.
- **Celles de Minecraft** (morts, blocs cassés et posés, distances, créatures tuées, temps de jeu…), **la survie
  séparée des mini-jeux** : ce qui est fait aux mini-jeux ne compte pas dans la survie (relevés à chaque passage
  survie ↔ mini-jeux, à la déconnexion aux mini-jeux, et même après un plantage). Elles sont comptées depuis la 2.5.1 :
  ce qui avait été fait aux mini-jeux avant (blocs, objets) reste mêlé à la survie.
- **Celles du QG** : messages écrits (le nombre, jamais le contenu), messages privés (le nombre), messages radio et
  leur durée, parties, victoires, éliminations et abandons de mini-jeux (jamais les parties d'essai), lits cassés au
  BedWars, parties et rôles de loup-garou (comptés **à la fin** de la partie seulement), sessions, causes de mort en
  survie, temps au Nether et dans l'End, plus profond et plus haut, biomes visités, temps de jeu entre minuit et 6 h,
  temps immobile. **Rien sur le vocal de proximité.** Les mots censurés ne sont comptés que si tu mets
  `stats.compter-insultes: true` dans `discord.yml` (préviens alors les joueurs).
- Un **relevé par jour à 20 h** (heure de Paris) dans `plugins/LEQG/stats/instantanes/` (des nombres seulement), gardé
  `stats.instantanes-jours` jours (60 par défaut) : il sert aux chiffres « de la semaine » du bilan du dimanche.
- Sur Discord, `/stat` : ses stats, ou celles d'un autre (stats générales, visibles par tous) ; **jamais de
  position ni d'inventaire**. Pendant une partie de loup-garou, les stats d'un participant ne sont données qu'à
  lui-même.
- Rien ne coûte au jeu : les fichiers sont lus et écrits hors du fil principal ; lire les stats d'un joueur
  connecté prend quelques millisecondes (`leqg discord diag` : « dernière photo des stats en … ms »).
- Fichiers : `plugins/LEQG/stats/compteurs/<uuid>.json` (compteurs du QG), `stats/isolation/<uuid>.json` (relevés
  survie / mini-jeux), `stats/instantanes/AAAA-MM-JJ.json.gz`. Un fichier abîmé est mis de côté (`.illisible`) avec
  un avertissement, les autres continuent.

### L'inventaire et la fiche d'un joueur (depuis la 2.5.3)
Ton choix du 03/12/2026 : sur Discord, **seuls les Administrateurs** (la vraie permission Administrateur du serveur
Discord) peuvent voir **l'inventaire** d'un joueur (inventaire, armure, main secondaire, coffre de l'Ender, avec les
noms donnés à l'enclume, les enchantements, l'usure, le contenu des boîtes de Shulker et des sacs ; d'un livre écrit,
le titre seulement) et **sa fiche** (en ligne ou non, depuis quand, survie ou mini-jeux, position et lien vers la
carte web, biome, vie, faim, niveau, mode de jeu, effets, partie de mini-jeu en cours, dernière mort, mute,
avertissements). Le bot répond **en privé** (message visible par toi seul), rien n'est posté dans un salon.
- **Le joueur n'est pas prévenu** et rien n'est écrit nulle part : ni dans le journal du serveur, ni dans le salon
  des logs, ni dans celui de la modération. C'est un outil d'admin, à utiliser comme `/ecoute` : pour aider ou
  modérer, pas pour fouiller. Si tu veux être transparent, dis-le une fois à tes amis.
- Marche aussi pour un joueur **hors ligne** (lu dans son fichier de Minecraft) ; un joueur **aux mini-jeux** : on
  voit ses affaires et sa position **de survie** (celles gardées dans son coffre de survie), jamais celles du
  mini-jeu.
- **Pendant une partie de Loup-Garou**, refusé pour les joueurs de la partie, même à un admin (rien ne doit trahir un
  rôle) ; de nouveau possible à la fin.
- Le lien vers la carte n'apparaît que si `carte.lien` est rempli dans `discord.yml` (adresse de ta carte web).

### Les fichiers
Dans `plugins/LEQG/discord/` (écrits par le plugin, à ne pas modifier) : `liens.yml` (comptes liés ; l'ancienne
version en `liens.yml.bak` ; un fichier illisible est mis de côté en `liens-illisible-<date>.yml` et la copie
`.bak` relue), `avis.json` (messages qui attendent un joueur hors ligne), `secret.txt`, `evenements.jsonl` (le journal
des événements, une ligne par événement), `journal.txt` (son identifiant), `etat.yml` (la dernière version vue, pour
annoncer les mises à jour), `battement` (réécrit toutes les 30 s) et `arret-propre` (écrit à l'arrêt) : c'est avec
eux que LEQG voit, au démarrage, si le serveur avait planté. Une sauvegarde SmartBackup restaurée remet le journal en
arrière : le bot s'en rend compte et repart du bon endroit.

Le module marche aussi en **mode sécurité** (data.yml illisible) : il ne fait que lire, et il annonce le mode
sécurité au bot.
