# Loup-Garou de LEQG : la partie en temps réel dans la survie (2.4.0)

> **2.6.0 : il existe aussi un Loup-Garou « tranquille », en rond, aux mini-jeux** (meneur automatique, assis autour
> d'un feu de camp). C'est un autre jeu, décrit au § 17 ; il reprend le cœur des règles (`fr.leqg.loupgarou.coeur`)
> sans toucher au Loup-Garou de survie décrit ici.

> Conception de référence pour les développeurs. Rien n'est encore codé. Ce document fusionne trois conceptions indépendantes : « plaisir », « technique » et « équité ». Chaque fois qu'elles se contredisaient, le choix retenu est expliqué (repère **Tranché**).
>
> Le code de départ est la 2.3.1 (commit `732b860`, `/home/user/wt-skin`), lu sans rien modifier. Les modules concernés sont `core.espace`, `core.admin.Menu`, `survie.Sidebars`, `SurvieModule`, `CouleursRepere`, `social.ProximityRouter`, `social.voice.VoiceRouter`, `VoiceContext`, `svc/SvcVoiceBackend` et `minijeux` (`MiniJeuxPorte`, `EcouteurJeux.attaquant`).

---

## 0. Ce qu'il faut retenir

1. **Ce n'est pas un mini-jeu, c'est une couche posée sur la survie.**
   - On ne change pas d'espace et on n'utilise pas de coffre de survie.
   - On ne téléporte personne, on ne change pas le mode de jeu.
   - On ne pose ni ne casse aucun bloc, on n'ajoute aucune recette et on ne touche à aucun progrès.
   - Le jeu ne donne aucun objet. Il n'en retire qu'avec l'option « objets consommés » (§ 5.0), et seulement l'objet que le joueur a choisi de donner, après confirmation.
2. **Une mort du jeu n'est jamais une vraie mort Minecraft.**
   - Elle n'existe que dans l'état du plugin. Elle n'apparaît que par des effets : titre, son, éclair sans dégât.
   - Elle ne crée aucune tombe et ne fait rien perdre.
   - Tous les dégâts de joueur à joueur dont un participant est la cible ou l'auteur sont annulés pendant la partie.
3. **Le temps du jeu, c'est l'heure du monde de survie** (`world.getTime()`).
   - Un tour de jeu = un jour Minecraft = 20 minutes réelles.
   - Une partie à 5-6 joueurs dure 3 à 5 jours Minecraft, soit environ 1 h à 1 h 40.
   - Les phases se **calculent à partir de l'heure et d'un compteur de cycles enregistré sur disque**, pas avec des minuteurs. Un `/time set`, un saut ou un redémarrage est donc rattrapé dans l'ordre, et aucune résolution n'est jamais sautée.
4. **Les lieux sont réels.**
   - Chacun déclare sa maison (`/maison`), et quelqu'un déclare la mairie (`/mairie`).
   - La nuit, on rentre chez soi, et les loups vont à pied jusqu'à la maison de leur proie.
   - Le vote a lieu **à la mairie** et nulle part ailleurs.
   - Les rôles de nuit agissent sur place.
5. **On cache** :
   - les pseudos au-dessus des têtes ;
   - les points de la barre de repérage ;
   - les joueurs sur squaremap ;
   - les canaux à longue portée : talkie-walkie, `!`, `/g`, `/msg`, groupes de Simple Voice Chat.

   Le skin et la voix restent : c'est le piège réaliste (§ 8).
6. **Le vocal réutilise le chemin de la radio** (paquets renvoyés en statique, `event.cancel()`) :
   - un canal de la meute la nuit ;
   - un canal des morts (les morts entendent les vivants, les vivants ne les entendent plus) ;
   - rien n'est enregistré.
7. **Le nouveau module s'appelle `fr.leqg.loupgarou`.**
   - Le cœur est une logique pure, testée en JUnit.
   - L'état est écrit de façon atomique dans `plugins/LEQG/loupgarou/partie.yml`.
   - Ce fichier tient aussi un **journal des choses à défaire**, rejoué au démarrage du serveur et à chaque connexion.


## 0 bis. Demandes du propriétaire arrivées pendant la conception (elles font foi sur le reste du document)

1. **Une tombe devant la maison du mort.** Un mort du jeu a une tombe « décor » devant sa maison (« Ici repose <pseudo>
   — <rôle>, mort la nuit n° … ») : les autres la découvrent en passant. Elle est faite d'**entités d'affichage**
   (BlockDisplay pour la pierre, TextDisplay pour l'épitaphe), jamais de vrais blocs, sans aucun lien avec GravesX, et
   retirée à la fin de la partie (et au démarrage si la partie a été abandonnée : journal des choses à défaire). Le
   « pas de tombe » du § 0 et du § 1 veut dire : pas de vraie tombe GravesX, rien de perdu.
2. **La survie continue** pendant la partie (bois, mine, constructions) : déjà le principe du § 0.
3. **Une zone limite**, grande, autour de la mairie (`zone-rayon`, 500 blocs par défaut, réglable à la création) : un
   participant vivant qui s'en approche est prévenu (barre d'action), et ne peut pas aller au-delà (ramené doucement
   au bord, comme le Build Battle) ; les morts du jeu sont libres.
4. **La nuit, on va dormir chez soi.** À la tombée de la nuit, les vivants qui ne sont pas des loups doivent rentrer
   dans leur maison (rappel au coucher du soleil, puis à la nuit) ; dormir dans un lit chez soi est conseillé (le lit
   ne fait pas passer la nuit). Un villageois resté dehors la nuit est une proie plus facile (à préciser dans le § 5 :
   les loups peuvent le griffer où il est).
5. **Le mort rejoint la survie, invisible pour les joueurs du jeu** (les vivants ne le voient pas, ne l'entendent pas)
   : déjà le principe du § 1.
6. Une partie dure **1 h à 1 h 30** : déjà le principe du § 0.3.


## 0 ter. Réponses du propriétaire (30/11/2026, elles font foi ; feu vert pour coder : 01/12/2026 à 7 h)

1. **Maisons séparées** pour chacun. Deux commandes : `/maison` **dans** la maison (la zone de la maison) et
   `/entree` (alias `/lg entree`) **devant la porte** : c'est là que se dressent la tombe du mort et l'endroit où les
   visiteurs « frappent ». `/lg lancer` refuse tant qu'un participant n'a pas déclaré les deux.
2. **Des objets de rôle, utilisés pour de vrai (remplace la réponse précédente « sans objet »)**. Le plugin donne à
   chacun l'objet de son rôle au lancement ; c'est **à chacun de le cacher** (le garder dans son inventaire, le sortir
   seulement pour agir) : se faire voir avec, c'est se trahir, comme dans la vraie vie. **Jamais de commande pour
   agir** (`/lg agir` retiré) : on agit en se déplaçant et en utilisant l'objet. Exemples : Loup-Garou = **épée rouge
   « Griffes du loup »** (taper la victime avec, la nuit : coup sans dégât, la victime est « griffée ») ; Voyante =
   **longue-vue** (regarder un joueur dans la longue-vue quelques secondes, la nuit) ; Sorcière = potions ; Salvateur
   = bouclier (s'en servir devant l'entrée d'une maison) ; Chasseur = arc/arbalète (tirer à sa mort)… — à détailler
   rôle par rôle au § 5. Les objets de rôle sont **des objets du jeu** (marqués, incassables, sans enchantement réel) :
   impossibles à jeter, à poser dans un coffre, un cadre, une trémie, un support d'armure ou à donner ; jamais perdus
   à une vraie mort (retirés du butin, rendus à la réapparition) ; **retirés partout à la fin** de la partie, à
   `/lg quitter`, et au démarrage si la partie a été abandonnée (journal des choses à défaire). Ils ne servent à rien
   en dehors du jeu (l'épée ne fait pas plus de dégâts qu'une épée en bois sur un monstre ? à décider : aucun dégât).
3. **Talkie-walkie, `!`, `/g`, `/msg`, groupes du vocal : coupés pendant toute la partie.**
4. **N'importe qui** crée et lance une partie (`/lg creer`, `/lg lancer`), et pose la mairie s'il n'y en a pas
   encore ; la changer pendant une partie reste réservé à l'organisateur ou à l'admin.
5. Sans réponse (valeurs par défaut retenues) : les loups tuent dès la première nuit (règle officielle) ; pas de skin
   commun la nuit pour la 2.4.0.
6. **Nombre de joueurs** : ils seront 6 ou 7. Compositions par défaut du mode « normal » : à 6, 1 loup + Voyante,
   Salvateur, Sorcière, Chasseur, Villageois ; à 7, **2 loups** + Voyante, Sorcière, Chasseur, 2 Villageois.
   Le propriétaire accepte une partie **sans simple villageois** (que des rôles à pouvoir).
7. **Le plus immersif possible** : chaque action se fait en allant sur place et avec l'objet, jamais par commande.
8. **Deux radios du jeu** (remplacent le talkie-walkie normal, coupé pendant la partie) : la **radio du village**,
   donnée à tous les participants (un canal que seuls les vivants de la partie entendent) ; la **radio des loups**,
   donnée aux seuls loups (canal de la meute : seuls les loups l'entendent ; la tenir en main trahit, comme l'épée).
   Elles réutilisent le talkie-walkie de LEQG (mêmes sons, appuyer pour parler) sur des canaux verrouillés, ce sont des
   objets du jeu (règles du point 2). **Validé par le propriétaire** : la radio du village ne marche que **le jour** (la
   nuit, le village dort), celle des loups **jour et nuit**. Comme toute radio, celui qui parle s'entend aussi autour de lui
   (vocal de proximité) : un loup qui parle à sa radio près d'un villageois se fait entendre.

---

## 1. Les règles telles que les joueurs les liront (`/lg regles`)

> **Loup-Garou au QG.** Ce soir, notre monde de survie devient Thiercelieux. Le plugin fait le meneur, donc tout le monde joue.
>
> **Avant.** Va chez toi et tape `/maison`. Quelqu'un déclare la mairie avec `/mairie`. L'organisateur crée la partie (`/lg creer`), chacun la rejoint (`/lg rejoindre`), puis on lance.
>
> **Ta carte est secrète.** Tu peux tout dire, même mentir, mais tu ne montres jamais ton écran et tu ne prouves jamais ton rôle. Pendant la partie, les pseudos au-dessus des têtes et les points de la barre de repérage disparaissent.
>
> **Le jour**, tu vis ta survie et tu enquêtes.
> - Au lever du soleil, on apprend qui est mort cette nuit et quel était son rôle.
> - **Quand la cloche de la mairie sonne, va à la mairie.** On y débat, puis on vote avec `/lg vote`. Seuls ceux qui sont à la mairie votent.
> - Le joueur qui a le plus de voix est éliminé et sa carte est retournée.
> - Tu peux voter blanc. Si le blanc arrive en tête, personne n'est éliminé.
>
> **La nuit**, le village s'endort.
> - Rentre chez toi.
> - Les loups se réveillent, se parlent entre eux à distance et vont **jusqu'à la maison** de leur proie pour la griffer.
> - Les rôles de nuit sortent eux aussi pour agir sur place.
> - Dormir ne fait pas passer la nuit pendant la partie.
>
> **Mort dans le jeu, tu restes vivant dans Minecraft.**
> - Tu gardes tout : pas de tombe, rien de perdu.
> - Les vivants ne te voient plus et ne t'entendent plus. Toi, tu les entends et tu parles avec les autres morts.
> - `/lg quitter` te rend ta survie normale : ceux qui ne jouent pas te lisent et t'entendent de nouveau. Les joueurs encore en jeu ne t'entendront pas jusqu'à la fin.
>
> **Entre joueurs de la partie, les coups ne font rien.** Les monstres, la lave et les chutes restent réels : une vraie mort de survie ne compte pas dans le jeu.
>
> **Pendant la partie** :
> - pas de talkie-walkie, ni de `!`, de `/g`, de `/msg` ou de groupes Simple Voice Chat ;
> - pas de mini-jeux ;
> - on ne casse rien, on ne pose rien et on n'ouvre aucun coffre chez un autre joueur de la partie.
>
> **Fair-play** : vocal Discord coupé, pas de partage d'écran, pas de carte web.
>
> **Victoire** :
> - Le village gagne quand le dernier loup est mort.
> - Les loups gagnent quand ils sont aussi nombreux que les autres vivants.
> - Les amoureux de deux camps différents gagnent s'ils restent seuls.
> - Si tout le monde meurt, personne ne gagne.

---

## 2. Les lieux

### 2.1 La maison

**Commande** : `/maison` (alias `/setmaison`, `/lg maison`), suivie de `voir` ou `retirer` au besoin.

**Où et comment elle se déclare**
- Uniquement à la Surface d'un monde de survie (`SurvivalWorlds`), à l'endroit où le joueur se tient.
- La zone est un cylindre de **rayon 10, de 6 blocs vers le haut et 6 blocs vers le bas**. Ces valeurs se règlent dans `loupgarou.yml`.
- **Tranché** : les trois conceptions proposaient 6, 12 et 12 blocs. 10 blocs couvre une vraie maison sans englober le voisin.

**Où elle est gardée**
- Dans `data.yml`, à la clé `modules.loupgarou.maisons.<uuid>`.
- Elle sert d'une partie à l'autre. Elle est **verrouillée pendant une partie**, sauf modification par l'organisateur ou l'admin.

**Elle est publique pour les participants**
- `/lg maisons` donne le nom, la distance et la direction de chaque maison. C'est le village : tout le monde sait où habitent les autres.
- **Tranché** : la conception 2 la voulait secrète. Or les rôles fondés sur les voisins (Ours, Renard) et le réalisme demandent qu'elle soit connue.
- Elle n'apparaît **jamais** sur squaremap.

**Écart entre deux maisons**
- 16 blocs au minimum entre deux maisons, réglable.
- Base commune : l'option `maisons-partagees: true` permet de déclarer des « chambres », avec un rayon de 4 et un écart de 6 (question 1 au propriétaire).
- Une maison ne peut pas être dans la zone de la mairie.

### 2.2 La mairie

**Commande** : `/mairie` (alias `/setmairie`, `/lg mairie`), réservée à l'organisateur ou à l'admin.

**Zone** : un cylindre de rayon **20**, plus petit que les 25 blocs du vocal. Tout le monde s'y entend.

**La cloche**
- C'est un son joué pour tous les participants, plus fort dans la zone.
- Si un vrai bloc de cloche se trouve à moins de 20 blocs, le plugin le fait sonner.
- Le plugin ne pose **aucun bloc**.

### 2.3 Les voisins

Les voisins d'un joueur sont **les 2 maisons de joueurs vivants les plus proches de la sienne**. Ils remplacent les voisins de table du jeu de société. Ils servent pour l'Ours, le Renard et le Chevalier (§ 5).

### 2.4 Contrôle au lancement

- **Distance maison-mairie** : au-delà de 300 blocs, le plugin prévient. Au-delà de `distance-max` (600 par défaut), il refuse. Raison : la nuit dure environ 8 minutes.
- **Mairie absente ou maison manquante** : le plugin le dit avec un message précis, par exemple « Il manque la maison de Max ».

---

## 3. Préparer et lancer

1. **`/lg creer`** : n'importe quel joueur peut créer la partie (permission `leqg.loupgarou.organiser`, accordée à tous par défaut ; question 6). Il devient **l'hôte**. Un menu s'ouvre (`core.admin.Menu`) :
   - le mode : **Simple, Normal, Max ou Perso** (§ 6) ;
   - les réglages essentiels :
     - Maire oui ou non ;
     - Voyante qui voit le rôle ou seulement le camp ;
     - objets requis : aucun, à tenir en main, ou consommés ;
     - « carte cachée » ;
     - première nuit avec ou sans victime ;
     - victoire des loups à égalité de nombre ou totale.
2. **`/lg rejoindre`** : l'inscription est volontaire, personne n'est inscrit d'office. Conditions pour rejoindre :
   - être en ligne et à la Surface ;
   - avoir une maison ;
   - ne pas être dans un mini-jeu (`Presence`) ;
   - ne pas être en mode écoute. Un admin en écoute qui rejoint voit son écoute coupée, et c'est annoncé à tous.
3. **`/lg lancer`** (par l'hôte) :
   - il faut **au moins 4 joueurs** et 12 au plus ;
   - le plugin vérifie la composition (au moins 1 loup, au moins 2 non-loups) ;
   - avant de rien changer, **le plugin écrit sur disque la liste de ce qu'il va changer** (§ 10).
4. **Distribution**
   - Si l'heure est avant 6 000, elle se fait tout de suite. Sinon, elle a lieu à la prochaine aube (heure 0).
   - Chaque joueur reçoit un titre privé (« Tu es… la Sorcière ») et un message cliquable qui explique son rôle. `/lg role` le rappelle.
   - Le plugin ne donne **aucun livre ni aucun objet**.
   - **Tranché** : le « carnet » de la conception 3 était un objet dans l'inventaire. On le remplace par le menu `/lg`, qui ne touche pas à l'inventaire et ne se voit pas de l'extérieur. Comme les villageois ouvrent le même menu, on peut bluffer.
   - **Le rôle n'est jamais affiché en permanence** (ni tableau de droite, ni barre d'action), à cause des partages d'écran.
5. **Jour 1**
   - Pas de vote d'élimination. On fait seulement l'élection du Maire à la cloche, en mode Normal et Max.
   - **Exception** : l'Ange (quand il est livré) impose un vote dès le jour 1.
   - Raison : à 5-6 joueurs, un premier vote au hasard décide trop.
   - **Tranché** : la conception 3 avait raison sur ce point. Les conceptions 1 et 2 votaient dès le jour 1.

---

## 4. Le déroulement : un jour Minecraft, minute par minute

1 000 ticks = 50 s. Les valeurs ci-dessous sont celles par défaut, et toutes se règlent dans `loupgarou.yml`.

| Heure (tick) | Temps depuis l'aube | Phase | Ce qui se passe |
|---|---|---|---|
| **0** | 0:00 | **Réveil** | Cloche ×3 et titre « Le village se réveille ». Les victimes sont annoncées avec leur rôle, et un éclair sans dégât (`strikeLightningEffect`) frappe leur maison. Puis, dans l'ordre : tir du Chasseur (30 s), chagrin de l'amoureux, successeur du Maire (30 s), grognement de l'Ours, plume du Corbeau. Ensuite, le plugin vérifie s'il y a une victoire. |
| 0 – 6 000 | 0:00 – 5:00 | **Journée** | Survie libre et enquête. |
| **6 000** | 5:00 | **Cloche de rassemblement** | Barre de boss « Rendez-vous à la mairie ». Le chat donne la direction et la distance de la mairie. |
| 6 000 – 9 600 | 5:00 – 8:00 | **Débat** | Il faut être dans la zone de la mairie au moment du vote. Le jour 1, l'élection du Maire se fait pendant cette phase. |
| 9 600 – 10 800 | 8:00 – 9:00 | **Vote (1 min)** | `/lg vote` ou clic droit sur la cloche ouvre un menu avec les têtes des vivants et « Blanc ». Il ne marche que dans la zone. On peut changer d'avis jusqu'à la fin. |
| **10 800** | 9:00 | **Verdict** | Les choix sont tous affichés en même temps (« Léo → Max »), comme quand on montre du doigt. Le condamné a 15 s de dernier mot (son micro seul reste ouvert aux vivants). Puis viennent, si les rôles sont en jeu : la Servante Dévouée, le Juge Bègue (second vote de 45 s sans débat), l'Idiot. Enfin, la révélation. |
| **12 000** | 10:00 | **Coucher** | « Rentre chez toi avant la nuit. » |
| **13 000** | 10:50 | **Le village s'endort** | Hurlement et titre. Le canal de la meute s'ouvre. Les loups reçoivent la vision nocturne, sans particules ni icône, avec une durée qui expire d'elle-même à 23 000. |
| 13 000 – 20 000 | 10:50 – 16:40 | **La nuit** | La chasse (§ 4.1). En même temps : Voyante, Salvateur, Renard, Corbeau, Petite Fille ; et la nuit 1 seulement, Cupidon, Enfant Sauvage, Chien-Loup et la reconnaissance des Sœurs. |
| **20 000** | 16:40 | **La meute a choisi** | Fin des griffes. Viennent alors les tours seuls : Grand-Méchant-Loup, Loup Blanc, et le choix « infecter » de l'Infect. |
| 21 500 – 23 000 | 17:55 – 19:10 | **Heure de la Sorcière** | Elle apprend qui a été griffé, en privé. Elle peut le sauver depuis chez elle. |
| **23 000** | 19:10 | **Résolution secrète** | Ordre officiel (§ 4.2). L'annonce se fait à 0. |

**Tranché sur le rythme**
- Le débat dure 3 minutes, arrivée comprise. C'est un compromis entre 1 min 15 et 2 min 30.
- Le vote dure 1 minute : 30 secondes, c'était trop court pour ouvrir un menu.
- Pour des raisons de réalisme, tous les rôles de nuit agissent en même temps. L'ordre officiel n'est pas l'ordre des actions mais **l'ordre de résolution** : une protection du Salvateur posée à 19 000 compte quand même avant la griffe.

### 4.1 La chasse

**1. Choisir la proie**
- Commande `/lg proie`, un menu réservé aux loups vivants.
- On peut changer d'avis jusqu'à 20 000.
- C'est la majorité qui décide. En cas d'égalité, tirage au sort entre les ex aequo, comme sur Wolfy.
- Pas de proie choisie : pas de victime.
- Un loup ne peut jamais choisir un loup.

**2. Y aller**
- Toutes les 10 secondes, la barre d'action des loups donne une direction et une distance approximatives : « sa maison est loin, au nord-est ».
- Si la proie n'est pas chez elle, le message dit « sa maison est vide… elle rôde ».

**3. Griffer**
- Un loup vivant reste **accroupi 5 secondes** :
  - soit à **6 blocs ou moins de la proie**, à travers les murs (la proie est dehors ou chez elle) ;
  - soit dans la zone de sa maison (la proie est hors ligne, ou hors de la Surface).
- Le loup voit une barre de progression. Il peut bouger de 2 blocs au plus pendant ce temps.
- Un **grognement sourd** se joue sur place et s'entend à 12 blocs. C'est un indice pour les villageois.
- La proie n'a **aucun message** : elle ne saura qu'au matin.

**4. Pas de griffe avant 20 000** : pas de victime. On annonce « une nuit calme ».

**5. Salvateur** : si la maison ou le joueur est protégé, le loup sent « une présence qui protège cet endroit ». L'attaque échoue sans dévoiler le Salvateur.

**Tranché : pourquoi choisir avant d'y aller**
- La conception 3 proposait de « marquer d'abord, choisir ensuite ». On garde « choisir d'abord, y aller ensuite » : c'est plus simple à comprendre, et ça oblige toute la meute à se coordonner dans le canal.
- On garde de la conception 3 la règle « accroupi » et le grognement, qui laissent des indices.
- La conception 2 proposait le « coup réel » sur une « proie facile » dehors. On l'écarte : il faudrait gérer des coups annulés, et la règle des 6 blocs autour du joueur couvre déjà le cas où la proie est dehors.

### 4.2 Ordre de résolution à 23 000 (fidèle au livret, p. 24)

1. Protection du Salvateur.
2. Griffe de la meute :
   - Ancien : il survit à la 1re attaque ;
   - Infect : s'il infecte, la victime n'est pas tuée ;
   - Petite Fille prise sur le fait : elle remplace la victime.
3. Griffe du Grand-Méchant-Loup.
4. Loup Blanc.
5. Potions de la Sorcière :
   - la guérison annule la griffe de la meute ;
   - si l'Infect a infecté, la guérison annule l'infection, mais le pouvoir de l'Infect est quand même perdu ;
   - la potion de mort s'applique ensuite.
6. Le loup contaminé par le Chevalier, la veille, meurt.
7. Chaînes de morts, appliquées le matin : chagrin des amoureux, tir du Chasseur, successeur du Maire, Bouc Émissaire.
8. Victoire.

---

## 5. Les rôles

### 5.0 Conventions

- **« Sur place »** : être à moins de **N blocs** de la cible (un joueur), ou dans la zone de sa maison. Puis valider dans `/lg agir`, qui ne montre que les cibles à portée.
- **Une action par nuit**, sauf mention contraire.
- **Objets du monde réel** (« matériaux réels », demande du propriétaire). Le réglage `objets` a trois valeurs :
  - `aucun` ;
  - `tenir` (par défaut) : l'objet doit être en main au moment de l'action, il **n'est jamais retiré** ;
  - `consommes` : l'objet est retiré, mais seulement pour les pouvoirs à usage unique, après une confirmation dans le menu (« Tu vas donner 1 œil d'araignée ») et avec une trace dans le journal.
  - **Tranché** : la conception 1 voulait des objets consommés, la 2 non. Par défaut, on n'abîme rien (exigence absolue). Le choix est posé en question 3.
- **Vraie mort Minecraft pendant une action** : l'action en cours est annulée. On peut la recommencer s'il reste du temps.

### 5.1 Camp des loups

**Loup-Garou** — Livré en 2.4.0. Chasse avec la meute (§ 4.1). Il dispose du canal de la meute et de la vision nocturne.

**Grand-Méchant-Loup** — Livré en 2.4.1.
- Tant qu'aucun loup n'est mort (Loup, Chien-Loup devenu loup, Enfant Sauvage devenu loup), il a **une 2e griffe, seul, de 20 000 à 21 500**.
- Sa cible est différente de celle de la meute. La règle physique est la même.

**Infect Père des Loups** — Livré en 2.4.1.
- Une fois dans la partie, entre 20 000 et 21 500, il choisit « infecter » sur la proie griffée.
- À l'aube, la proie reçoit en secret « Tu es devenu loup ». Elle garde son pouvoir de nuit et rejoint le canal dès la nuit suivante.
- Le Salvateur n'empêche pas l'infection, ni la 1re vie de l'Ancien.
- La guérison de la Sorcière annule l'infection.

**Loup Noir (Wolfy)** — Retiré : c'est le même rôle que l'Infect.

**Loup Bavard (Wolfy)** — Retiré : il demande de surveiller ce qui se dit au vocal, ce qui est impossible et contraire à la transparence.

### 5.2 Camp du village

**Simple Villageois** — Livré en 2.4.0. Aucun pouvoir.

**Villageois-Villageois** — Livré en 2.4.0. Son rôle est annoncé publiquement à la distribution. C'est un bon Maire.

**Voyante** — Livrée en 2.4.0.
- Sur place à 16 blocs d'un joueur, avec la cible dans sa vue pendant 5 secondes. Ou bien dans la zone de la maison de la cible.
- En mode `tenir`, il faut une **longue-vue** en main.
- Ce qu'elle apprend dépend du réglage `voyante: role|camp` : le rôle en Simple, le camp en Normal et Max.
- **Tranché** : la conception 1 voulait « floue » en Simple. Mais en Simple, la Voyante est le seul outil du village : elle doit voir le rôle.

**Salvateur** — Livré en 2.4.0.
- Il protège un joueur à 8 blocs, ou une maison en se tenant 10 secondes dans sa zone, avant 20 000.
- En mode `tenir`, il faut un **bouclier** en main.
- Il peut se protéger lui-même en restant chez lui.
- **Jamais le même joueur deux nuits de suite.**
- Il ne protège ni de l'infection, ni du charme, ni la Petite Fille.

**Sorcière** — Livrée en 2.4.0.
- **Guérison** (une fois) : de 21 500 à 23 000, **depuis chez elle**. En mode `tenir`, à moins de 3 blocs d'un chaudron.
  - Elle peut se sauver elle-même.
  - Objet : une pomme dorée ou une potion de soin.
  - **Tranché** : la conception 2 l'obligeait à aller chez la victime. Elle ne l'apprend qu'à 21 500, et la course serait impossible. On retient la conception 3 (« ses potions sont sur elle »), avec la touche de réalisme du chaudron de la conception 1.
- **Mort** (une fois) : à 8 blocs de la cible, n'importe quand entre 13 000 et 23 000. Objet : un **œil d'araignée**.
- Elle utilise **une potion au plus par nuit** (variante Wolfy, conseillée à 5-6). On peut la désactiver en mode Perso.

**Chasseur** — Livré en 2.4.0.
- À sa mort (aube, vote ou chagrin d'amour), il a **30 secondes** : un menu s'ouvre et il désigne un vivant, à n'importe quelle distance (c'est son dernier souffle).
- En mode `tenir`, il doit avoir un arc. Le menu reste le moyen de tirer.
- **Tranché** : la conception 2 proposait aussi un tir réel avec une flèche. On l'écarte : ce serait un vrai projectile dans la survie, et un raté ne serait pas réparable.
- S'il est hors ligne, le menu s'ouvre à sa reconnexion. Sans réponse dans les 2 minutes, il ne tire pas.
- **Tranché** : la conception 1 proposait un tir au hasard. Ne pas tirer est plus juste.

**Cupidon** — Livré en 2.4.0.
- Jour 1, avant 12 000 : il **touche** deux joueurs à 3 blocs (clic droit, sans dégât), ou se choisit lui-même dans le menu.
- Sans choix, les amoureux sont tirés au sort à 13 000.
- Les amoureux reçoivent un titre secret avec le nom de l'autre. Ils n'ont pas de canal secret (règle officielle).
- Si l'un meurt, l'autre meurt de chagrin.
- Un couple mixte doit éliminer tous les autres.
- Cupidon n'est jamais en Simple, et il n'apparaît qu'à partir de 7 joueurs dans les modes tout prêts.
- **Tranché** : la conception 1 utilisait des flèches. Toucher au corps à corps ne demande pas de vrai projectile.

**Petite Fille** — Livrée en 2.4.0.
- La nuit, si elle est **dehors** (hors de sa maison), accroupie et immobile pendant 10 secondes, elle « tend l'oreille ».
- Elle apprend la direction et la distance approximative du loup le plus proche à moins de 40 blocs.
- Si un loup passe à moins de 8 blocs pendant qu'elle écoute, la meute reçoit « Quelqu'un vous espionne, vers le sud ». Les loups peuvent alors changer de proie et la griffer, et la griffe la remplace.
- Le Salvateur ne la protège pas.
- **Tranché** : la conception 1 lui faisait entendre la meute, déformée. Entre 5-6 amis, une voix se reconnaît même filtrée, et la partie serait jouée. L'écoute déformée reste une option `petite-fille: ecoute` pour les grands groupes.

**Ancien** — Livré en 2.4.0.
- Il survit à la 1re griffe : « Personne n'est mort cette nuit. »
- Tué par le vote, la Sorcière ou le Chasseur : tous les villageois perdent leurs pouvoirs (réglable).
- Si la Sorcière le soigne, il récupère sa vie.

**Idiot du Village** — Livré en 2.4.0.
- Voté : il est gracié et révélé, mais il perd son droit de vote. Pas de nouveau vote ce jour-là.
- Il perd sa fonction de Maire s'il l'avait.

**Bouc Émissaire** — Livré en 2.4.0.
- En cas d'égalité, c'est lui qui meurt.
- En mourant, il choisit dans le menu, en 30 secondes, qui votera le lendemain.

**Salvateur, Voyante, Sorcière, Chasseur, Ancien** — Ce sont les rôles de base des modes Normal et Max, d'où leur livraison en 2.4.0.

**Montreur d'Ours** — Livré en 2.4.1.
- À chaque aube, si l'un de ses **2 voisins** (§ 2.3) est un loup vivant, l'annonce dit « L'ours de X grogne ! », avec un son à la mairie et chez lui.
- S'il est infecté, l'ours grogne tous les jours.

**Renard** — Livré en 2.4.1.
- La nuit, accroupi 5 secondes dans la zone d'une maison, il flaire le groupe formé du propriétaire et de ses 2 voisins.
- Réponse « ça sent le loup » : il garde son flair. Réponse « rien » : il le perd.

**Corbeau** — Livré en 2.4.1.
- La nuit, dans la zone d'une maison, il « lâche une plume ». En mode `tenir`, il faut une plume en main.
- L'habitant aura **+2 voix** au prochain vote. À l'aube : « Un corbeau s'est posé sur la maison de X. »
- Aucun objet n'est posé dans le monde.
- **Tranché** : la conception 1 proposait un objet de décor. On l'écarte : ce serait une entité de plus à nettoyer.

**Chevalier à l'Épée Rouillée** — Livré en 2.4.1. S'il est dévoré, le loup qui a **réussi la griffe** (il est connu) meurt à l'aube suivante.

**Deux Sœurs** — Livrées en 2.4.1.
- Elles se connaissent dès la distribution.
- En option, elles ont un canal vocal entre elles pendant 1 minute, au début de chaque nuit.
- Par défaut, ce canal est coupé (règle officielle : elles se concertent en silence).

**Trois Frères** — Livrés en 2.4.1. Même chose à trois. Ils ne sont proposés qu'à partir de 9 joueurs.

**Juge Bègue** — Livré en 2.4.1. Une fois dans la partie, au verdict, il clique sur « Second vote » dans `/lg agir`. Un 2e vote de 45 secondes a lieu tout de suite, sans débat.

**Servante Dévouée** — Livrée en 2.4.1.
- Au verdict, avant la révélation, elle a 15 secondes pour prendre le rôle du condamné, sauf si elle est amoureuse.
- Le condamné meurt quand même, mais sa carte n'est pas révélée.
- Le pouvoir qu'elle reprend est remis à neuf.

**Gitane et Spirite** — Livrés en 2.4.2.
- La nuit, la Gitane choisit une question oui ou non dans une liste et désigne un Spirite.
- Le jour, le 1er mort répond sans mentir : « OUIII » ou « NOOON » en titre, par menu.
- C'est le rôle qui garde les morts dans le jeu.

**Nécromancien (Wolfy)** — Livré en 2.4.2, en option. La nuit, il entend le canal des morts et peut leur répondre. Il occupe les morts.

**Garde Champêtre** — Retiré : il dépend des 36 cartes Événement, trop lourdes à 5-6.

**Pyromane** — Retiré. Le brûlage réel est interdit (ne jamais abîmer la survie), et la version virtuelle dépend des bâtiments.

**Boulanger** — Reporté (plus tard, à confirmer). Variante : « il voit passer une ombre près des maisons à l'aube ».

**Bâtiments du Village** (Fermier, Confesseur, Rebouteux, Institutrice, Barbier, Tavernier, Châtelain, Bailli) — Retirés : ils ajoutent une 2e couche de rôles publics, trop lourde à 5-6.

**Chaperon Rouge, Fossoyeur, Mentaliste, Dictateur, Héritier (Wolfy)** — Reportés, plus tard et à confirmer. Ce sont des rôles non officiels, qu'on ajoutera à la demande.

### 5.3 Ambigus

**Chien-Loup** — Livré en 2.4.1. Jour 1 : dans le menu, il choisit pour toujours d'être villageois ou loup. Sans choix, il reste villageois.

**Enfant Sauvage** — Livré en 2.4.1. Jour 1 : il touche son modèle (3 blocs). Si le modèle meurt, il devient loup dès la nuit suivante.

**Voleur** — Livré en 2.4.2.
- Il demande l'option « 2 cartes en plus ».
- Jour 1 : il voit les 2 cartes non distribuées et peut échanger la sienne. Si ce sont 2 loups, il est obligé d'en prendre un.

**Comédien** — Livré en 2.4.2.
- Au lancement, 3 cartes à pouvoir sont tirées et montrées à tous (jamais de loup).
- Chaque nuit, il en utilise une, qui est ensuite retirée.

### 5.4 Solitaires

Ils ne sont proposés qu'en mode Perso, avec l'avertissement « déconseillé à moins de 8 joueurs ».

**Loup-Garou Blanc** — Livré en 2.4.1.
- Une nuit sur deux à partir de la nuit 2, entre 20 000 et 21 500, il griffe un loup, seul.
- Il gagne seulement s'il est le dernier vivant.

**Ange** — Livré en 2.4.1.
- Il y a un vote dès le jour 1.
- S'il meurt avant la 2e aube, il gagne seul et la partie s'arrête. Sinon, il devient villageois.

**Joueur de Flûte** — Livré en 2.4.2.
- Chaque nuit, il charme 2 joueurs en restant 5 secondes à 6 blocs de chacun, ou de leur maison. En mode `tenir`, il faut une corne de chèvre.
- Les charmés se reconnaissent à l'aube.
- Il gagne quand tous les vivants sont charmés.

**Abominable Sectaire** — Livré en 2.4.2.
- Les 2 groupes sont les maisons au nord et au sud de la mairie.
- Il gagne quand l'autre groupe est éliminé.

**Rat malade, Pyromancien, Mercenaire (Wolfy)** — Retirés : ils sont non officiels et ne servent pas en petit groupe.

### 5.5 Le Maire (Capitaine)

- C'est une fonction, pas un rôle. Il existe en Normal et Max, et en option en Simple.
- Il est élu le jour 1 pendant le débat, à la majorité relative. En cas d'égalité, tirage au sort.
- Sa voix compte double et il tranche les égalités.
- À sa mort, il a 30 secondes pour désigner son successeur. Sinon, tirage au sort parmi les vivants.

### 5.6 Le vote : règles exactes

- **Qui vote** : les participants vivants présents dans la zone de la mairie au moment où le vote se clôt.
- **Ce qui modifie le compte** :
  - les votes blancs sont permis ;
  - la voix du Maire compte ×2 ;
  - le Corbeau ajoute +2 voix contre sa cible ;
  - l'Idiot gracié ne vote plus.
- **Résultat** : la tête du classement est éliminée. Si le blanc arrive en tête, ou si personne ne vote, il n'y a pas d'élimination.
- **Égalité**, dans cet ordre :
  1. le Bouc Émissaire meurt s'il est en jeu ;
  2. sinon, le Maire tranche, en 20 secondes dans un menu ;
  3. sinon, 2nd tour de 30 secondes entre les ex aequo ;
  4. si l'égalité reste, personne n'est éliminé.

### 5.7 Victoire

- **Le village** gagne quand le dernier loup est mort.
- **Les loups** gagnent quand ils sont **au moins aussi nombreux que les autres vivants**. C'est le réglage par défaut. L'option `victoire-loups: totale` applique la règle officielle (tous les autres morts).
- **Tranché** : à 5-6, la fin à égalité de nombre n'apporte rien, puisque le vote ne peut plus battre les loups.
- **Les amoureux mixtes** gagnent s'ils sont les 2 derniers. **Les solitaires** gagnent selon leur propre but.
- **Si tout le monde meurt**, personne ne gagne.
- **Plafond `jours-max`** (8 par défaut) : à l'aube suivante, si aucun camp n'a gagné, c'est une égalité (« le village est maudit »). Toutes les cartes sont révélées.

---

## 6. Modes tout prêts

Il n'existe rien d'officiel en dessous de 8 joueurs. Ces compositions sont des propositions, à valider en jeu.

**Principes**
- **1 seul loup à 4-6 joueurs.**
- Pas de solitaires dans les modes tout prêts.
- Cupidon à partir de 7 joueurs.

**Ce qui change d'un mode à l'autre**

| Mode | Maire | Voyante voit… | Objets | Pour qui |
|---|---|---|---|---|
| **Simple** | non | le rôle | aucun | 1re partie |
| **Normal** | oui | le camp | `tenir` | le mode par défaut |
| **Max** | oui | le camp | `tenir` | carte cachée conseillée |
| **Perso** | au choix | au choix | au choix | on coche chaque rôle |

En mode Perso, le plugin refuse une composition impossible et marque les rôles déconseillés pour ce nombre de joueurs.

**Compositions par nombre de joueurs**

| Joueurs | Simple | Normal | Max (2.4.0) | Max (dès la 2.4.1) |
|---|---|---|---|---|
| 4 | Loup, Voyante, 2 Villageois | Loup, Voyante, Salvateur, Villageois | Loup, Voyante, Salvateur, Sorcière | Infect, Voyante, Salvateur, Montreur d'Ours |
| 5 | Loup, Voyante, 3 Villageois | Loup, Voyante, Sorcière, Chasseur, Villageois | Loup, Voyante, Sorcière, Chasseur, Salvateur | Infect, Voyante, Sorcière, Chasseur, Salvateur |
| 6 | Loup, Voyante, Chasseur, 3 Villageois | Loup, Voyante, Sorcière, Chasseur, Salvateur, Villageois | Loup, Voyante, Sorcière, Chasseur, Salvateur, Petite Fille (ou Ancien) | Infect, Voyante, Sorcière, Chasseur, Salvateur, Renard |
| 7 | 2 Loups, Voyante, 4 Villageois | 2 Loups, Voyante, Sorcière, Chasseur, 2 Villageois | 2 Loups, Voyante, Sorcière, Chasseur, Salvateur, Cupidon | 2 Loups (dont GML), Voyante, Sorcière, Chasseur, Salvateur, Cupidon |
| 8 | 2 Loups, Voyante, 5 Villageois | 2 Loups, Voyante, Sorcière, Chasseur, Cupidon, 2 Villageois | Normal + Petite Fille, Ancien | Normal + Ancien, Corbeau |
| 9-12 | 2 Loups (3 à 12), Voyante, Villageois | + Sorcière, Chasseur, Cupidon, Salvateur, Petite Fille | + Ancien, Idiot, Bouc | + Infect ou GML, Renard, Deux Sœurs, Chien-Loup ou Enfant Sauvage |

---

## 7. Le vocal et le chat (rien n'est enregistré)

### 7.1 Le jour

- **Vocal** : la proximité de Simple Voice Chat ne change pas (25 blocs, chuchotement à 4).
- **Chat écrit** : la proximité à 48 blocs ne change pas.

### 7.2 Canal de la meute (de 13 000 à 20 000, plus le tour seul du GML ou du Loup Blanc pour le loup concerné)

- Chaque paquet micro d'un loup vivant est **aussi** renvoyé en statique aux autres loups vivants, où qu'ils soient. C'est le chemin de `RadioStatic`, sans poste ni effet radio, sur le canal `leqg-lg-meute`.
- **La proximité n'est pas annulée** : un loup qui parle près d'une maison est entendu et reconnu. Les loups doivent chuchoter.
- **Tranché** : deux conceptions sur trois gardaient la proximité. Le réalisme l'emporte. La conception 3 la coupait.
- **Chat écrit de la meute** : `/lg meute <texte>`, la nuit seulement.

### 7.3 Canal des morts

- **Vocal** : le paquet d'un mort est **annulé** pour la proximité, comme pour `mutes().isMuted`. Il est renvoyé en statique aux autres morts (`leqg-lg-morts`), et seulement à eux.
- **Ce qu'entend un mort** : il entend les vivants en proximité, normalement.
- **Chat écrit** : le chat d'un mort va seulement aux autres morts (« [Au-delà] »), à la console et à l'écoute. Il passe par un crochet dans `ProximityRouter`.
- **Ce qui reste fermé jusqu'à la fin**, y compris pour un mort qui a fait `/lg quitter` : vocal et chat vers les vivants de la partie. Un mort qui n'a pas quitté reste aussi muet pour les joueurs qui ne participent pas.
- **Réparation du sceptique 2.4.0 (point 3)** : celui qui a fait `/lg quitter` (statut `PARTI` du calque) a retrouvé sa survie pour les joueurs hors partie : chat de proximité, `!`, `/g`, `/msg` vers eux, et vocal de proximité (le paquet reste annulé pour SVC ; LEQG le renvoie en son d'entité aux joueurs hors partie à portée, `nearReceivers`). Les morts l'entendent comme avant (« au-delà »), les vivants de la partie jamais.

### 7.4 Ce qui est fermé aux participants pendant toute la partie

- **Le talkie-walkie**, en émission comme en réception.
- **Les messages à distance** : `!`, `/g` et `/msg` entre participants.
- **Les groupes de Simple Voice Chat** :
  - On annule `JoinGroupEvent` et `CreateGroupEvent` (**à vérifier** : ces événements sont-ils annulables en 2.6.27 ?).
  - Repli : sortir le joueur du groupe à chaque tick de contrôle, avec un message.
  - **Tranché** : les groupes OPEN ou ISOLATED de la conception 1 ne permettent pas « entendre sans être entendu », et ils s'affichent dans l'interface. On réutilise donc le routage statique, déjà testé.

**Tranché sur le talkie et le chat** : on ferme tout pendant toute la partie (conceptions 2 et 3), plutôt que seulement la nuit (conception 1). Sinon, la mairie ne sert à rien et les loups se parlent le jour. Question 5.

### 7.5 Joueurs qui ne participent pas

- Pas de coupure par défaut : ils parlent normalement avec tout le monde, sur la base du fair-play.
- Option `isoler-non-participants`.
- Ils n'entendent jamais la meute ni les morts (sauf un mort qui a fait `/lg quitter`, voir § 7.3).

### 7.6 Admin

- Un participant ne peut pas utiliser `/ecoute` : `SpyService` le refuse.
- Un admin qui joue ne peut pas non plus utiliser la téléportation vers les participants (`/admin`) ni `leqg lg etat` avec les rôles.
- Un admin qui ne joue pas peut écouter. Il entend alors aussi la meute et les morts, et l'écoute est **annoncée comme d'habitude**.
- Les rôles ne sont écrits dans `latest.log` **qu'à la fin de la partie**.

### 7.7 Branchement technique

- `LoupGarouModule` expose un `CalqueVoix` : la liste des loups dont la meute est ouverte, la liste des morts, et les joueurs dont le talkie est fermé.
- `VoiceContext` / `VoiceSnapshot` le lisent dans l'instantané, sans verrou dans le fil audio.
- Les tests existants de la radio et de l'écoute doivent tous passer encore.

---

## 8. Ce qu'on cache, et comment

| Ce qui trahit | Parade | Remise en état |
|---|---|---|
| **Pseudo au-dessus de la tête** | Une équipe `leqg_lg` avec `NAME_TAG_VISIBILITY=NEVER` dans le **scoreboard principal**, qui contient les participants. `Sidebars.mirrorTeams` la recopie dans le scoreboard de chaque joueur (piège § 6). On ajoute à `SurvieModule` une méthode publique `recopierEquipesMaintenant()`, appelée au lancement, à la fin et à chaque connexion. L'équipe vanilla d'origine du joueur est notée dans `partie.yml`. | À la fin, au démarrage du serveur et à la connexion : l'équipe est retirée et l'équipe d'origine rendue. |
| **Barre de repérage** (la plus grosse fuite) | Un modificateur d'attribut `leqg:loupgarou` à −100 % sur `WAYPOINT_TRANSMIT_RANGE` et `WAYPOINT_RECEIVE_RANGE` de chaque participant. On ne touche pas à la gamerule, ni aux couleurs `/couleur` de la 2.3.0. | La clé est connue : on la retire à la connexion et au démarrage s'il n'y a pas de partie. |
| **squaremap** | Les participants sont cachés **sans persistance** (`playerManager().hide(uuid, false)`, **à vérifier sur la 1.4.4** ; repli : la commande `squaremap hide`). Aucun repère de maison sur la carte. | Sans persistance, un plantage remet tout comme avant. Sinon, on les rend visibles à la fin. |
| **Liste Tab** | Elle ne change pas : être en ligne n'est pas un secret. Un « ☠ » s'ajoute devant les morts, **seulement après leur révélation**. Pour ça, `SurvieModule.appliquerCouleur` reçoit un crochet de préfixe : il ajoute le préfixe au lieu d'écraser le nom. | Le préfixe est retiré à la fin. |
| **Morts qui rôdent** | `hidePlayer(plugin, mort)` pour chaque vivant participant. Ce n'est **pas persistant** et le mode de jeu ne change pas. **Tranché** : le mode spectateur est refusé (il passe à travers les murs, apparaît dans le Tab et change le mode de jeu dans la survie). | `showPlayer` à la fin. Après un redémarrage, rien ne reste. |
| **Skin** | En 2.4.0, rien : la voix et le skin font partie du jeu réaliste. La nuit et sans pseudo, on voit une silhouette. Option 2.4.x : une « capuche » (même skin la nuit) avec SkinsRestorer, si le propriétaire la veut (question 4). **Tranché** : on écarte la « forme de loup » de la conception 2 (invisibilité et faux équipement renvoyé toutes les secondes) : elle risque de laisser voir le vrai équipement et rendrait les loups trop forts. | La capuche demanderait de noter le skin d'origine sur disque avant de le changer. |
| **Effets visibles** | Vision nocturne des loups **sans particules ni icône**, avec une durée qui finit à 23 000 : elle disparaît toute seule. Aucun objet propre à un rôle. | L'effet expire tout seul. |
| **Message de mort, tombe** | Aucun : une mort du jeu ne passe pas par la mort de Minecraft. | — |
| **Fouille et casse** | Pendant la partie, un participant ne peut ni casser, ni poser, ni ouvrir de conteneur dans la zone de maison d'un **autre** participant. Portes, trappes et portillons restent utilisables. Ça protège aussi la survie. | La règle s'arrête avec la partie. |
| **Discord, partage d'écran, carte web** | Impossible à bloquer : c'est une règle d'honneur, affichée à l'inscription. | — |

---

## 9. La survie reste intacte (vérifié point par point)

**Inventaire, vie, XP, faim, effets, mode de jeu, position**
- Le jeu n'y touche jamais.
- Seules exceptions : la vision nocturne des loups, qui expire d'elle-même, et le mode `consommes`, qui est explicite et confirmé.

**Dégâts**
- Pendant la partie, on annule tout dégât de joueur à joueur dont un participant est la cible ou l'auteur. Cela couvre :
  - la mêlée, les flèches et les tridents ;
  - les feux d'artifice d'arbalète ;
  - les potions jetées et persistantes (`PotionSplashEvent`, `AreaEffectCloudApplyEvent`) ;
  - la TNT allumée par un joueur ;
  - les animaux apprivoisés.
- Pour retrouver l'auteur, on met en commun `EcouteurJeux.attaquant()`.
- La lave et le feu posés à la main restent une règle d'honneur.

**Vraies morts** (monstre, chute)
- C'est une mort de survie normale : tombe GravesX, réapparition.
- Elle n'a **aucun effet** sur la partie.
- Les règles le disent clairement : la nuit dehors reste dangereuse pour de vrai.

**Sommeil**
- On annule `TimeSkipEvent` (raison `NIGHT_SKIP`) dans les mondes de survie tant qu'une partie est active, avec un message. Les lits restent utilisables et le point de réapparition se pose normalement.
- On ne touche pas à `playersSleepingPercentage` : `SurvieModule` la réimpose, et un plantage la laisserait fausse.
- **À vérifier sur Paper 26.3**. Repli : la gamerule, notée sur disque avant d'être changée.
- Cette règle touche aussi ceux qui ne jouent pas. On le leur annonce.

**Phantoms**
- On les garde : c'est un choix du propriétaire, qui ne veut pas toucher à `doInsomnia`.
- Sur le banc, il faut vérifier si se coucher remet le compteur à zéro même quand la nuit ne passe pas.
- Si ce n'est pas le cas, le plugin **ne fait rien** par défaut : on ne touche pas aux statistiques. Une option permettra plus tard de remettre `TIME_SINCE_REST` à zéro à l'aube pour les participants.

**Autres règles pendant la partie**
- **Gamerules, temps, recettes, progrès** : rien ne change. On n'ajoute aucune recette (piège § 6 : une recette ajoutée relit les progrès depuis le disque). `/time` n'est pas bloqué, puisque le rattrapage le gère, mais `leqg diag` prévient qu'une partie est en cours.
- **Mini-jeux** : `/minijeux` et `/qg` sont refusés à un participant (« quitte d'abord la partie : `/lg quitter` »), via `MiniJeuxPorte` et `PassageHooks`. Un joueur aux mini-jeux ne peut pas rejoindre.
- **Nether et End** : permis pendant la partie. **Tranché** : la conception 3 les interdisait, mais une partie d'1 h 30 ne doit pas bloquer la survie.
  - Les pouvoirs ne marchent qu'à la Surface.
  - La nuit, le joueur peut être griffé à sa maison.
  - Il doit revenir pour voter.

---

## 10. Déconnexions, plantages, redémarrages

### 10.1 Le fichier de partie

**Où** : `plugins/LEQG/loupgarou/partie.yml`.

**Comment il est écrit** : de façon atomique, à chaque changement, comme `GameState` (fichier temporaire, puis renommage, puis `.bak`).

**Ce qu'il contient** :
- le mode et les réglages ;
- les rôles, les vivants et les camps effectifs ;
- le cycle et la dernière phase jouée ;
- les actions de la nuit, les potions, les amoureux, le Maire, les votes en cours ;
- la file des pouvoirs qui se déclenchent à la mort ;
- **le journal à défaire** : équipes d'origine, modificateurs, squaremap, éventuel repli de gamerule.

### 10.2 Les cas

**Démarrage du serveur avec une partie en cours**
- La partie est relue et mise **en attente**.
- Le journal à défaire est **réappliqué** : équipe, attribut, calque vocal, morts cachés.
- L'hôte ou l'admin fait `/lg reprendre`. Les transitions manquées sont alors jouées dans l'ordre, avec les actions déjà enregistrées.
- **Tranché** : la conception 2 reprenait automatiquement, la conception 3 attendait. Après un plantage, les joueurs ne sont peut-être pas revenus : on attend.

**Fichier illisible**
- Le plugin essaie le `.bak`.
- Sinon, il fait un **nettoyage visible** grâce aux clés connues (équipe `leqg_lg`, modificateur `leqg:loupgarou`) et passe la partie en « suspendue », avec un message à l'admin.
- Le plugin ne plante jamais et ne passe pas en mode sécurité pour ça.

**Connexion d'un joueur**
- Si aucune partie n'est en cours, on retire tout ce qui traîne : équipe, modificateur.
- Si une partie est en cours, on réapplique tout, et on rouvre un menu de mort en attente (Chasseur, Maire, Bouc).

**Vivant déconnecté**
- Il garde son rôle. On peut le griffer à sa maison, et il ne vote pas.
- Après **1 jour Minecraft** d'absence (réglable), l'annonce dit « X a quitté le village ». Il est compté mort, sa carte est révélée, et aucun pouvoir ne se déclenche à sa mort.

**Loup déconnecté** : la meute continue. Si tous les loups sont hors ligne, il n'y a pas de victime.

**Pause**
- `/lg pause` suspend les résolutions **sans figer le temps du monde**.
- `/lg reprendre` relance à la prochaine aube.
- **Tranché** : on ne touche pas à `ADVANCE_TIME`, qui changerait la survie de tout le monde.

**`leqg redemarrer`** : prévient les participants. La partie reprend en attente.

**Fin ou abandon**
- Tout est défait.
- `partie.yml` est archivé dans `loupgarou/historique/<date>.yml`, qui sert de récit à `/lg histoire`.

**Un pseudo change** : tout est gardé par UUID.

**Une seule partie à la fois.**

---

## 11. Commandes et permissions

**Joueurs** (`leqg.loupgarou.jouer`, accordée à tous)
- `/lg` : menu principal (rôle, action de la phase, règles).
- `/maison` [voir|retirer] (alias `/setmaison`, `/lg maison`).
- `/lg maisons`.
- `/lg rejoindre`, `/lg quitter`. Selon le moment :
  - avant le début : désinscription ;
  - si on est mort : retour en survie, toujours muet pour les vivants ;
  - si on est vivant : abandon, carte révélée.
- `/lg role`, `/lg agir`, `/lg proie` (loups), `/lg meute <texte>` (loups, la nuit), `/lg vote`.
- `/lg etat` : jour, phase, vivants, prochaine cloche.
- `/lg regles`, `/lg histoire` (seulement après la partie), `/lg aide`.

**Organiser** (`leqg.loupgarou.organiser`, accordée à tous par défaut, voir question 6)
- `/mairie` (alias `/setmairie`).
- `/lg creer`, `/lg lancer`, `/lg annuler`.
- `/lg pause`, `/lg reprendre`, `/lg arreter`, `/lg exclure <joueur>`.

**Admin** (`leqg.admin`)
- `leqg lg etat` : sans les rôles si l'admin joue.
- `leqg lg retirer <joueur>`, `leqg lg arreter`.
- `leqg lg nettoyer` : défait tout ce qui reste.
- `leqg lg diag`, qui vérifie :
  - squaremap, Simple Voice Chat, le modificateur, l'équipe recopiée ;
  - les maisons trop proches, l'absence de mairie ;
  - un `/team` posé pendant la partie.
- Une ligne dans `leqg info` et dans `leqg diag`.

**Tableau de droite des participants** : la ligne « Jour 2 · Nuit · Cloche dans 3:10 ». Les coordonnées restent affichées.

**Réglages** : `loupgarou.yml`, géré par `ConfigUpdates` / `PublishedConfigs` (rayons, durées, heures, options par défaut, compositions).

---

## 12. Architecture

### 12.1 Paquet `fr.leqg.loupgarou`

**Logique pure, testée en JUnit**
- `Role` et `Camp` : le catalogue des rôles, avec leurs drapeaux (nuit, mort, usage unique).
- `Composition` et `Modes` : les tables du § 6 et la validation.
- `Habitant` : UUID, rôle, camp effectif, vivant, pouvoirs restants.
- `Lieux` : `Maison`, `Mairie`, `Zone`, `voisins()`.
- `Horloge` : tick → `Phase`, et la liste des transitions à rattraper.
- `Nuit` : actions collectées. `Aube` : résolution dans l'ordre du § 4.2.
- `Vote`, `Morts` (chaînes de morts), `Victoire`.
- `PartieLG` : l'état complet, sérialisable.

**Disque**
- `PartieStore` : écriture atomique, `.bak`, historique.

**Effets dans le jeu**
- `Deguisements` : équipe, attribut, squaremap, `hidePlayer`, préfixe Tab. C'est **le journal à défaire**.
- `Annonces` : barre de boss, titres, sons, cloche, éclairs sans dégât.
- `ActionsPhysiques` : accroupi, portée, zone, barres de progression.
- `MenusLG`, `CommandeLg`, `CommandeMaison`.

**Gardes et ponts**
- `GardeSurvie` : dégâts, saut de nuit, mini-jeux, groupes Simple Voice Chat, protection des maisons, nettoyage à la connexion.
- `CalqueVoix`, `CalqueChat` : les ponts lus par `social`.
- `LoupGarouModule` : branchement, données `modules.loupgarou` dans `data.yml`.

### 12.2 Crochets à ajouter dans les modules existants

Chaque crochet est petit et couvert par des tests :
- `SurvieModule` : `recopierEquipesMaintenant()` et préfixe Tab qui s'ajoute.
- `VoiceContext`, `VoiceRouter`, `SvcVoiceBackend` : le calque, deux canaux statiques, le talkie fermé.
- `ProximityRouter` : morts, `!` / `/g` / `/msg`.
- `SpyService` : un participant ne peut pas écouter.
- `MiniJeuxPorte` : refus des départs.
- `admin.Menu` : pas de téléportation vers les participants si l'admin joue.

---

## 13. Plan de livraison (chaque étape est testable)

| Étape | Contenu | Validation |
|---|---|---|
| **L1 — Cœur pur** | Rôles du lot 2.4.0, compositions, horloge et rattrapage, aube, vote, morts, victoire, `PartieStore` | JUnit : toutes les combinaisons Salvateur, Sorcière, Ancien, Chasseur, amoureux, Idiot, Bouc, Maire ; sauts de temps vers l'avant et vers l'arrière ; fichier abîmé |
| **L2 — Lieux et lancement** | `/maison`, `/mairie`, `/lg creer`, `rejoindre`, `lancer`, distribution, menus | Banc LG1 |
| **L3 — Cacher et protéger** | Équipe, attribut, squaremap, morts cachés, garde des dégâts, saut de nuit, protection des maisons, journal à défaire | Bancs LG2 et LG3, puis un vrai client |
| **L4 — Le jeu physique** | Griffes, actions sur place, cloche, vote à la mairie, annonces | Bancs LG4 et LG5 |
| **L5 — Vocal et chat** | Meute, morts, talkie et canaux à distance fermés, refus des groupes, écoute | Banc LG6 avec de faux clients vocaux |
| **L6 — Robustesse** | Déconnexions, `kill -9`, reprise, pause, nettoyage | Banc LG7 |
| **Sceptique puis réparation** | Contre-vérification indépendante, avec des plantages provoqués | Tout est vert |
| **2.4.0 publiée** | Ligne du pack, docs (`ADMIN.md`, `GUIDE-JOUEUR.md`, guide § 14), mise à jour 2.3.1 → 2.4.0 rejouée (« Tout est en ordre ✔ ») | — |
| **2.4.1** | Infect, Grand-Méchant-Loup, Loup Blanc, Renard, Ours, Chevalier, Corbeau, Chien-Loup, Enfant Sauvage, Sœurs et Frères, Juge, Servante, Ange, et le Max complet | — |
| **2.4.2** | Gitane, Nécromancien, Voleur, Comédien, Joueur de Flûte, Sectaire, capuche SkinsRestorer (si oui) | — |
| **2.5.0** | Mode « tranquille » aux mini-jeux | Hors sujet ici |

### 13.1 Ce qui est codé (L1 à L6) et comment les actions se font vraiment

Les sections 0 bis et 0 ter l'emportent sur le § 4.1 et le § 5 : **aucune commande pour agir**, chaque pouvoir passe par
l'objet du rôle, sur place (`JeuLG`). Réglages fixes dans le code pour l'instant (constantes de `JeuLG`).

| Rôle / moment | Comment |
|---|---|
| Loup-Garou | Frapper la proie avec les **Griffes du loup** pendant la nuit (13 000 – 20 000) : aucun dégât, aucun message à la victime, grognement à 12 blocs, la meute est prévenue. Proie absente (hors ligne ou ailleurs) : frapper un bloc de sa maison ou de son entrée. Une seule griffe par nuit pour la meute. Vision de nuit sans icône jusqu'à 23 000. |
| Voyante | Regarder un joueur dans la **longue-vue** 5 s, à 16 blocs au plus (ou se tenir dans la maison d'un absent). Une fois par nuit. |
| Salvateur | **Bouclier** levé 5 s à 4 blocs de l'entrée d'une maison (ou chez soi), avant 20 000 ; jamais le même deux nuits de suite. |
| Sorcière | **Potion de vie** : clic droit chez elle, à l'heure de la Sorcière (21 500 – 23 000), où elle apprend la victime. **Potion de mort** : clic droit en visant un joueur à 8 blocs, la nuit. Une potion par nuit ; la potion utilisée disparaît à l'aube. |
| Chasseur | À sa mort : viser un vivant avec son **arc** (clic droit, 64 blocs) ou choisir dans le menu qui s'ouvre ; 30 s (2 min s'il est hors ligne) ; il ne garde que l'arc le temps de tirer. |
| Cupidon | Jour 1, avant le coucher : clic droit sur deux joueurs avec le **cœur** (accroupi + clic droit dans le vide = lui-même) ; sinon tirage au sort à 13 000. Le cœur disparaît ensuite. |
| Petite Fille | Comme le § 5.2 (dehors, accroupie, immobile 10 s ; repérée par un loup à 8 blocs). |
| Vote | À la mairie seulement : menu des têtes (`/lg vote` ou clic droit sur une cloche), ouvert tout seul à ceux qui y sont à 9 600 ; clos à 10 800 ; seuls comptent (et sont montrés) les votes des présents. Jour 1 : élection du Maire (personne à la mairie : tirage au sort). |
| Décisions | Menus (Chasseur, successeur du Maire, Bouc qui coche les votants, Maire qui tranche en 20 s) ; `/lg choix` les rouvre. |
| Morts du jeu | Annonce, carte retournée, éclair sans dégât sur la maison, **tombe décor** (entités d'affichage étiquetées `leqg_lg_tombe`) devant l'entrée, caché aux vivants (`hidePlayer` : il disparaît aussi de leur liste Tab), objets du jeu retirés. |

| Radios (L5) | Radio du village : canal réservé 100, écouté par tout vivant qui l'a sur lui **de 0 à 13 000** ; radio des loups : canal 101, loups vivants, jour et nuit. En main = parler (chemin du talkie : effet, sons, « ignorer si proche »). La nuit, tenir la radio du village affiche « la radio du village se tait la nuit ». |
| Meute écrite (L5) | « #message » dans le chat (loup vivant) : seulement aux loups vivants et à l'écoute admin ; rien dans le journal avant la fin (le récit le garde, `finir` l'écrit). `/lg meute` existe aussi, mais Paper écrit toute commande dans la console. |
| Morts (L5) | Voix annulée pour tous, relayée aux autres morts (toute distance) et à l'écoute ; chat « ☠ [Au-delà] » aux seuls morts ; un mort entend les vivants (proximité normale). Un joueur parti en cours de partie compte comme mort jusqu'à la fin. |
| Fermé aux participants (L5) | Talkie normal (émission et écoute), `!`, `/g`, `/msg`/`/tell`/`/w`/`/teammsg`/`/me` (et `/msg` vers un participant), groupes du vocal (événements annulés + sortie du groupe), `/ecoute`, téléportation du menu admin entre participants. |
| Pause et reprise (L6) | Démarrage : partie en attente ; `/lg reprendre` rattrape dans l'ordre. `/lg pause` → `/lg reprendre` → reprise à l'aube suivante (jours de pause non comptés). Heure du monde recalée après un plantage. Absence d'un jour (`absence-jours`) = départ du village. |

**Tranché pendant L5** : le § 7.2 prévoyait un canal de meute automatique la nuit (chaque paquet d'un loup renvoyé
aux autres loups) ; le § 0 ter (point 8) le remplace par la **radio des loups** (jour et nuit, en main pour parler),
qui fait la même chose quand le loup le veut. Le chat écrit de la meute est permis jour et nuit, comme la radio.

Écart connu avec le reste du document : le Tab des vivants ne montre pas les morts (effet de `hidePlayer`).

---

## 14. Bancs de test à écrire (`tools/dev/bot/lg-*.js`)

**Les bancs, avec 6 bots, le temps accéléré par `time add` et RCON**
- **LG1** : déclarations (écarts, Surface seulement), refus de lancement avec les bons messages, distribution secrète.
- **LG2** : **les données de chaque joueur sont identiques avant et après la partie**. On compare inventaire, coffre de l'Ender, XP, vie, effets, mode de jeu et progrès. Il ne doit y avoir aucune tombe.
- **LG3** : coups annulés entre participants (épée, arc, trident, potion, loup apprivoisé, TNT) ; saut de nuit refusé ; casse, pose et coffre refusés chez autrui ; `/minijeux` refusé.
- **LG4** : partie complète jusqu'à la victoire de chaque camp : griffe réussie, griffe protégée, nuit calme, Sorcière, Chasseur, amoureux.
- **LG5** : vote hors de la mairie refusé, blanc, égalités (Bouc, Maire, 2nd tour), Idiot.
- **LG6** : avec de faux clients vocaux :
  - la meute s'entend à distance, et un loup reste audible de près ;
  - un mort est muet pour les vivants et entendu des morts ;
  - le talkie est fermé ;
  - un groupe Simple Voice Chat est refusé ;
  - l'écoute est refusée à un participant.
- **LG7** : déconnexion et reconnexion (menu du Chasseur rouvert) ; **`kill -9` en pleine nuit**, puis redémarrage, attente et reprise avec rattrapage ; `partie.yml` abîmé, puis nettoyage ; `/time set` en arrière.

**Vrai client 26.3**
- Pseudos invisibles, y compris pour un joueur qui a son propre tableau de droite.
- Barre de repérage vide, puis couleurs revenues à la fin.
- « ☠ » dans le Tab.
- Barre de boss, titres, menus.
- Morts invisibles.
- squaremap sans les participants.

**Hors jeu**
- `check-config.py` reconnaît `loupgarou.yml`.
- Empreintes `PublishedConfigs`.

---

## 15. Risques

1. **Crochets dans la voix et le chat**, du code délicat et déjà vérifié : il faut repasser tous les tests de la radio et de l'écoute.
2. **API à confirmer** : `TimeSkipEvent` sur Paper 26.3, caractère annulable des événements de groupe de Simple Voice Chat 2.6.27, `hide` non persistant de squaremap 1.4.4, attributs de la barre de repérage. Chaque point a un repli décrit.
3. **Maisons trop éloignées** (élytres, perles) ou **base commune** : la partie devient trop facile ou injouable (question 1).
4. **Vraies morts la nuit** : perte réelle d'objets pendant le jeu. Il faut le dire clairement dans les règles.
5. **Parties longues** (1 h 30) et joueurs qui partent : couverts par l'absence d'un jour, `jours-max` et `/lg exclure`.
6. **Triche hors jeu** (Discord, carte web) : couverte seulement par la règle d'honneur.
7. **Équilibre à 5-6** non éprouvé : les compositions sont réglables sans nouvelle version, dans `loupgarou.yml`.
8. **Phantoms** sur plusieurs nuits sans sommeil (§ 9).

---

## 16. Sources des règles

- Livret officiel « Le Pacte », Asmodee, 2022 (jeu de base, Nouvelle Lune, Le Village, Personnages ; ordre d'appel p. 24) : https://cdn.svc.asmodee.net/production-asmodeeca/uploads/2023/07/WerewolvesThePact_FR_Rules.pdf
- Distribution conseillée, déroulement, égalités, amoureux : https://www.regles-du-jeu.net/regles-du-jeu-du-loup-garou/
- Historique et extensions : https://fr.wikipedia.org/wiki/Les_Loups-garous_de_Thiercelieux
- Rôles Wolfy (non officiels) : https://help.wolfy.net/en/article/detailed-overview-of-roles-x8rylu
- Loup-Garou UHC Minecraft (Ph1Lou) : https://cylenosheavenly.gitbook.io/doc-loup-garou-uhc-plugin-ph1lou/master.md (avec les pages `informations/vote.md` et `informations/actions-racontables`)
- Format en temps réel « Loup-Garou XXL » : https://evenement.univ-angers.fr/document/9e9e230a-ec19-4e03-a46a-c54a5f657be8
- Thiercelieux ou Loup-Garou pour une nuit : https://www.play-in.com/article/171-loups-garous_de_thiercelieux_ou_pour_une_nuit_lequel_choisir
- Fiches des extensions : https://investcollect.com/jeux-de-societe/33018-loups-garous-de-thiercelieux-extension-nouvelle-lune-3558380085997.html et https://www.ludum.fr/jeux-d-ambiance-en-famille/les-loups-garous-de-thiercelieux-personnages-extension-3430
- Pages non lues : regles2jeux.fr (bloqué par le réseau) et fr.vikidia.org (403).

---

## 17. Le Loup-Garou tranquille : le jeu en rond des mini-jeux (2.6.0)

Demande du propriétaire (journal du 30/11, point 5) : le Loup-Garou classique, « en rond, meneur automatique », dans
les mini-jeux. C'est un **mini-jeu comme les autres** (`/minijeux`, salon `leqg:minijeux`, arène jetable, coffre de
survie, `Presence` et règle d'or) : il ne touche jamais à la survie, ni au Loup-Garou de survie (`/lg`).

### 17.1 Ce que voient les joueurs

- **L'arène** (`CarteVillage`, dessinée hors du thread principal) : une île ronde, une clairière, un **feu de camp**
  au centre (cercle de pavés), une **souche par joueur** tout autour (rayon 4,5 à 7 blocs selon le nombre, chacun
  tourné vers le feu, un lampadaire en sapin à côté), puis un petit village du QG : sept maisons à colombages tournées
  vers le feu (la première est la mairie, avec sa cloche et la bannière bleu ciel), un puits, un mât radio rouge et
  blanc avec sa lampe, des cerisiers, des azalées et des fleurs. Les morts et les visiteurs regardent d'au-dessus du
  cercle.
- **Chacun reste assis à sa place** (`EcouteurLoupGarou` : on peut tourner la tête, pas se déplacer ni sauter), en
  aventure, sans faim ni dégâts.
- **Le meneur** annonce chaque étape par un **titre**, une ligne de **chat** (« 🔥 … ») et la **barre du haut** (étape
  et temps restant, bleue la nuit, jaune le jour, rouge pendant le vote) ; le tableau de droite donne le jour, l'étape,
  ton rôle et le Maire ; la ligne au-dessus de la barre d'objets dit ce que tu as à faire (« Choisissez votre
  victime », « 💤 Tu dors… »). Les messages privés du meneur commencent par « 🔒 ».
- **Les actions passent par un menu** (le livre de la barre, clic droit ; il s'ouvre tout seul quand c'est ton tour) :
  une tête par place autour du feu (la case = le numéro de la place), et en bas ta carte de rôle, les boutons de
  l'étape (voter blanc, je suis prêt, potion de vie, ne rien faire, passer, valider, espionner) et l'horloge. Les
  voix du vote sont visibles sur les têtes ; les loups voient les voix de la meute.
- **La nuit** : chacun voit la nuit (heure propre au joueur) ; ceux qui dorment sont **aveuglés** ; les loups ont les
  yeux ouverts et voient les pseudos des autres loups **en rouge** (équipe du tableau de chaque loup).
- **Le chat et le vocal** passent par des **salons** (`fr.leqg.social.SallesJeu`, nom `lg:<partie>/<salon>`) tant que
  la partie tourne : le jour, la table entière (« [Village] ») ; la nuit, les loups entre eux (« 🐺 [Meute] »), ceux qui
  dorment n'entendent et ne disent rien ; **les morts** (et les visiteurs) entendent et lisent tout, mais seuls les
  morts les entendent (« ☠ [Morts] »). `/msg` et les autres messages privés sont refusés depuis la partie et vers
  elle. À la fin, tout le monde se reparle. Le vocal suit le même routage (`VoiceRouter.salleRoute` : paquet annulé,
  relayé tel quel aux membres du salon). L'écoute admin (annoncée comme toujours) entend et lit les salons, sauf un
  admin qui joue. Le chat des salons reste dans le journal du serveur, comme tout le chat écrit, mais celui de la meute
  et des morts n'y entre qu'à la fin de la partie (comme le Loup-Garou en temps réel) ; **le vocal n'est jamais
  enregistré**. Un joueur dans un salon a les groupes du vocal fermés (`PlayerVoiceState.gameLocked`), comme dans le
  jeu en temps réel. Un clic venu d'un menu dessiné à une autre étape (ou juste avant un redessin) est ignoré
  (`Meneur.tour`, `MenuLoupGarou.perime`).

### 17.2 Le déroulement (`Meneur`, logique pure testée)

1. **Choix du mode** (`jeux.loupgarou.mode: vote`) : chacun vote Simple, Normal ou Max dans son menu (20 s ; à égalité,
   Normal). Ou mode imposé par l'admin (`simple`, `normal`, `max`).
2. **Distribution** : les compositions du mode en temps réel de 4 à 12 joueurs (`Compositions.defaut()`), prolongées
   jusqu'à 15 (`CompositionsRond` : des villageois en plus, le Villageois-Villageois en Max, un 4e loup à 15). Chacun
   reçoit son rôle en titre et en message privé ; les loups apprennent les noms des autres loups.
3. **La nuit** : Cupidon (1re nuit) → Voyante → Salvateur → **les loups** (vote de la meute ; la Petite Fille a les
   yeux ouverts et peut espionner : 20 % repérée, elle devient la victime, sinon 50 % un nom de loup) → Sorcière
   (potion de vie sur la victime, ou de mort sur un joueur, ou rien ; sans potion, l'étape dure quand même quelques
   secondes pour ne rien trahir). Un rôle qui a agi raccourcit son étape.
4. **L'aube** (`Aube.resoudre`) : les morts sont annoncés avec leur rôle, puis les **décisions** (tir du Chasseur,
   successeur du Maire, choix du Bouc Émissaire) : le mort qui décide garde sa place jusqu'à sa décision.
5. **Le jour** : élection du Maire le premier jour (Normal et Max), **débat** avec un minuteur (`debat-secondes`,
   raccourci à 5 s quand plus de la moitié des vivants se disent prêts), **vote** (blanc permis ; clos 2 s après la
   dernière voix), second tour entre ex aequo, Maire qui tranche, Bouc Émissaire sacrifié, Idiot du village gracié.
6. **La victoire** est vérifiée à chaque étape (jamais pendant une décision). Au-delà de `jours-max`, le village est
   maudit (égalité). À la fin, les rôles de tous sont révélés.

Un joueur qui part (déconnexion, `/survie`, `/qg quitter`) **meurt dans le jeu** (cause « abandon ») et ses décisions
tombent ; il retrouve sa survie comme d'habitude (coffre de survie). S'il reste moins de 4 joueurs au départ, la
partie s'arrête tout de suite. Une partie dure en général **10 à 20 minutes** (5 à 15 joueurs) ; `dureeMax` n'est qu'un
filet de sécurité.

### 17.3 Fichiers

| Fichier | Rôle |
|---|---|
| `minijeux/jeux/loupgarou/LoupGarouTranquille` | le type de jeu (`id` = `loupgarou`, icône feu de camp, 5 à 15 joueurs) |
| `…/Meneur` | le meneur automatique (étapes, actions, résultat), sans Bukkit |
| `…/PartieLoupGarou` | le lien avec Minecraft : places, nuit, aveuglement, salons, équipe de la meute, barre, menus, chat |
| `…/MenuLoupGarou` | le menu (têtes et boutons) |
| `…/EcouteurLoupGarou` | chacun reste à sa place |
| `…/CarteVillage`, `CompositionsRond`, `ReglagesLoupGarou`, `TextesRond` | la carte, les compositions, les réglages, les textes |
| `social/SallesJeu` | les salons des mini-jeux (chat et vocal), lus par `ChatListener` et `VoiceModule` |

Réglages : `minijeux.yml`, section `jeux.loupgarou` (voir `ADMIN.md`). Stats : `mj.loupgarou.parties|victoires|
elimine|abandons` et `mj.loupgarou.role.<rôle>` (à la fin seulement, `Meneur.rolesACompter` : un compteur qui
bouge pendant la partie trahirait un rôle dans `/stat`), à part des `lg.*` de la survie. Bancs : JUnit (`MeneurTest`,
`CarteEtCompositionsTest`, `VoiceRouterTest`, réglages) et `tools/dev/bot/lg-rond-banc.js` (R1 à R5, voir
`TESTING.md`).

