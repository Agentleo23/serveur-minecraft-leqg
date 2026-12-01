# LEQG — Survie

Serveur Minecraft de la communauté **LEQG** (« le QG ») : une survie Minecraft (Java 26.3, Paper) entre potes, pour
5 à 6 joueurs, dans un monde plus beau et plein de choses à explorer. Les règles restent celles de Minecraft :
PvP activé, phantoms, Nether et End ouverts dès le début.

Le plugin **LEQG 2.2.1** (ce dépôt) ajoute :
- le **tableau à droite** de l'écran (coordonnées, direction, biome, jour, joueurs en ligne ; `/hud` pour le
  masquer), la liste des joueurs aux couleurs de LEQG, l'accueil à la connexion et le sommeil comme dans Minecraft
  de base (tout le monde doit dormir pour passer la nuit) ;
- le **chat écrit de proximité** (`!` ou `/g` pour écrire à tout le monde, filtre d'insultes, mute) ;
- le **talkie-walkie** (un bâton posé au-dessus d'une planche, dès les premières minutes), par-dessus le vocal de
  proximité de Simple Voice Chat (25 blocs) : un vrai poste en 3D grâce au petit pack de ressources LEQG que le
  serveur propose à chaque joueur (`dist/ressources/`, sources dans `client/ressources/`), et les sons d'un vrai
  talkie-walkie (un déclic avant la voix, « déclic… déclic » à la fin, discrets : de vrais enregistrements) ;
- tous les **outils d'administration** : `/leqg info`, `/leqg diag`, mode écoute `/ecoute` (annoncé aux joueurs ;
  le vocal n'est jamais enregistré), `/mute`, sauvegarde automatique, mode sécurité, arrêt annoncé par un compte à
  rebours (`leqg redemarrer 10m`) et un menu admin en jeu (`/admin`) ;
- un **salon de mini-jeux** à part (`/minijeux`, `/survie`) : un autre monde du même serveur, où chaque joueur arrive
  les mains vides pendant que toute sa survie (inventaire, coffre de l'Ender, expérience, position…) l'attend dans un
  coffre sur le disque, rendu à l'identique au retour, même après une déconnexion ou un plantage. Les jeux : le
  **Spleef** (2 à 6 joueurs, des étages de neige, une pelle qui casse la neige d'un coup, des manches), le
  **BedWars** (2 à 16 joueurs, chacun pour soi ou par deux, sur trois cartes dessinées par le plugin, choisies au
  vote ou selon le nombre de joueurs : le QG, le Camping et la grande carte du Festival ; le lit au milieu de chaque
  base, à découvert) et le **Build Battle** (2 à 6 joueurs, un thème,
  quelques minutes en créatif sur son île, puis tout le monde note ; sur la carte « le QG dans les nuages » : l'île
  du QG, le mât de la radio, l'enseigne LEQG) ; d'autres arriveront avec les prochaines versions.

À côté de LEQG, le serveur utilise d'autres plugins : **Simple Voice Chat** (le vocal de proximité), **GravesX** (les
tombes), **squaremap** (une carte du monde dans le navigateur, sur son propre port) et **Chunky** (pour créer le monde
d'avance). Le monde naît avec trois **datapacks** : Tectonic (le relief), Dungeons and Taverns (donjons et tavernes)
et Towns and Towers (villages et avant-postes). Les joueurs n'installent qu'un seul mod : Simple Voice Chat.

L'ancienne édition « La Brume » (une survie avec une histoire) est abandonnée ; elle reste dans l'historique
git (commit `7af751c`).

## 📚 Les guides

| Pour qui | Document |
|---|---|
| Les joueurs | [Guide du joueur](docs/GUIDE-JOUEUR.md) (installer le jeu, le tableau, le vocal, le talkie-walkie, la carte, les tombes, les mini-jeux) et [règlement](docs/REGLEMENT.md) |
| L'admin, pour mettre en ligne | **[Installation sur Minestrator](docs/DEPLOIEMENT-MINESTRATOR.md) : le guide à suivre** |
| L'admin, pendant le jeu | [Guide de l'admin](docs/ADMIN.md) (commandes, modération, `/leqg diag`, carte, pré-génération, dépannage) |
| Les curieux | [Le concept](docs/CONCEPT.md) |
| Les développeurs | [Les mini-jeux](docs/dev/MINIJEUX.md) : le plan, ce qui est fait (fondation, Spleef, BedWars, Build Battle) et la suite |
| Ancien | [Déploiement sur Infomaniak Jelastic](docs/DEPLOIEMENT-JELASTIC.md) : écrit pour « La Brume », **pas adapté** à LEQG — Survie (ni datapacks, ni Chunky, ni squaremap) |

## Versions

| Élément | Version |
|---|---|
| Minecraft Java | 26.3 |
| Serveur | Paper 26.3 (dernier build ; testé avec les builds 263 et 264), Java 25 |
| Plugins | LEQG 2.2.1 (ce dépôt), Simple Voice Chat 2.6.27, GravesX 2026.4.9.3, Chunky 1.5.66, squaremap 1.4.4 |
| Datapacks du monde | Tectonic 3.0.29, Dungeons and Taverns 6.2.0, Towns and Towers 26.3 |
| Joueurs | Minecraft Java 26.3 + Fabric + Simple Voice Chat (pack `dist/LEQG-client.mrpack`) |

## Contenu du dépôt

| Dossier | Rôle |
|---|---|
| `plugin/` | Le plugin LEQG (Java 25, Maven) : noyau (dont le coffre de survie des mini-jeux) + modules `survie`, `chat`, `voice` et `minijeux` (salon, cadre des parties, cartes dessinées par le code, Spleef, BedWars, Build Battle). |
| `server/` | Le contenu du pack serveur (`pack/` : réglages du vocal, des tombes, de la carte et de Chunky, icône) et l'ancienne configuration Docker (`leqg.env`, `docker-compose.yml`, pas à jour pour la Survie). |
| `client/` | Description du pack joueur. |
| `dist/` | Ce qui est téléchargé : `leqg-server-pack.zip` (le pack serveur) et `LEQG-client.mrpack` (le pack des joueurs). |
| `scripts/` | Fabrication et vérification des packs. |
| `docs/` | Les guides ; `docs/dev/` pour les développeurs (spécification, banc de test, plan des mini-jeux). |
| `tools/dev/` | Banc de test local (serveur jetable, RCON, bots). |

## Développement

```bash
cd plugin && mvn -B package        # Java 25 : compile et lance les tests unitaires
scripts/build-pack.sh --skip-build # pack serveur (dist/leqg-server-pack.zip)
python3 scripts/build-mrpack.py    # pack joueur (dist/LEQG-client.mrpack)
```

La spécification des modules est dans [docs/dev/SPEC.md](docs/dev/SPEC.md) et le banc de test dans
[docs/dev/TESTING.md](docs/dev/TESTING.md).

## Crédits

LEQG s'appuie sur le travail d'autres projets, merci à eux :
- [Paper](https://papermc.io) : le serveur Minecraft ;
- [Simple Voice Chat](https://modrinth.com/plugin/simple-voice-chat) : le vocal de proximité (plugin du serveur et
  mod des joueurs), avec [Fabric](https://fabricmc.net) dans le pack des joueurs ;
- [GravesX](https://modrinth.com/plugin/gravesx) : les tombes (un plugin à part, qui ne fait pas partie de LEQG) ;
- [Chunky](https://modrinth.com/plugin/chunky) : la pré-génération du monde ;
- [squaremap](https://modrinth.com/plugin/squaremap) : la carte web ;
- [Tectonic](https://modrinth.com/datapack/tectonic),
  [Dungeons and Taverns](https://modrinth.com/datapack/dungeons-and-taverns) et
  [Towns and Towers](https://modrinth.com/datapack/towns-and-towers) : les datapacks du monde.

Ces plugins et ces datapacks ne sont pas dans ce dépôt : on les télécharge sur Modrinth (certaines licences
interdisent ou encadrent leur redistribution). Le guide d'installation donne les liens exacts.

Les **sons du talkie-walkie** (dans le plugin, `plugin/src/main/resources/sons/`) sont de vrais enregistrements
publiés sur [Freesound](https://freesound.org) sous licence **CC0 1.0** (domaine public, redistribution libre) :
« [Walkie-talkie end of transmission](https://freesound.org/people/LukaCafuka/sounds/760245/) » par LukaCafuka
(talkie ELBEX GT 410 : les sons « clic »), « [Walkie Talkie button press tone](https://freesound.org/people/SEF7/sounds/701314/) »
et « [Walkie Talkie famous beep](https://freesound.org/people/SEF7/sounds/701326/) » par SEF7 (talkie Cobra : les sons
« bip »). Merci à eux. Provenance complète (liens, empreintes SHA-256, découpe) : `plugin/src/main/resources/sons/PROVENANCE.txt` ;
préparation : `tools/ressources/sons_radio.py`.
