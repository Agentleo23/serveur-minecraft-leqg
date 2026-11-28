# LEQG — « La Brume »

Serveur Minecraft de la communauté **LEQG** : une survie en coopération pour 5-6 joueurs (solo possible),
en 4 à 5 semaines, jusqu'au Dragon de l'End.

Le monde est recouvert par la **Brume**. Au centre du **Sanctuaire**, le **Cœur** demande des offrandes
qu'on remplit ensemble. Chaque offrande rapporte des **Lueurs**, et chaque Lueur libère un chunk de plus.
L'histoire avance en cinq chapitres, avec des Gardiens (PNJ), des quêtes communes, un marchand ambulant,
des coffres cachés et des Nuits de Brume. On parle par **vocal de proximité** et par **talkie-walkie**.

## 📚 Les guides

| Pour qui | Document |
|---|---|
| Les joueurs | [Guide du joueur](docs/GUIDE-JOUEUR.md) (installer le jeu, principe, commandes) et [règlement](docs/REGLEMENT.md) |
| L'admin, pour mettre en ligne | [Installation sur Minestrator](docs/DEPLOIEMENT-MINESTRATOR.md) (serveur allumé en permanence) · ou [déploiement sur Infomaniak Jelastic](docs/DEPLOIEMENT-JELASTIC.md) (allumé pendant les sessions) |
| L'admin, pendant la partie | [Guide de l'admin](docs/ADMIN.md) (commandes, modération, `/leqg diag`, dépannage) |
| Les curieux | [Le concept et l'équilibrage](docs/CONCEPT.md) |

## Versions

| Élément | Version |
|---|---|
| Minecraft Java | 26.3 |
| Serveur | Paper 26.3 (build 263), Java 25, image Docker `itzg/minecraft-server:2026.11.1-java25` |
| Plugins | LEQG (ce dépôt), Simple Voice Chat 2.6.27, GravesX 2026.4.9.3 |
| Joueurs | Minecraft Java 26.3 + Fabric + Simple Voice Chat (pack `dist/LEQG-client.mrpack`) |

## Contenu du dépôt

| Dossier | Rôle |
|---|---|
| `plugin/` | Le plugin LEQG (Java 25, Maven) : noyau + modules `progression`, `brume`, `monde`, `chat`, `voice`. |
| `server/` | Configuration du serveur : variables Docker (`leqg.env`), `docker-compose.yml`, contenu du pack serveur. |
| `client/` | Description du pack joueur. |
| `dist/` | Ce qui est téléchargé : `leqg-server-pack.zip` (par le serveur) et `LEQG-client.mrpack` (par les joueurs). |
| `scripts/` | Fabrication et vérification des packs. |
| `docs/` | Les guides ; `docs/dev/` pour les développeurs (spécification, banc de test). |
| `tools/dev/` | Banc de test local (serveur jetable, RCON, bots). |

## Développement

```bash
cd plugin && mvn -B package        # Java 25 : compile et lance les tests unitaires
scripts/build-pack.sh --skip-build # pack serveur (dist/leqg-server-pack.zip)
python3 scripts/build-mrpack.py    # pack joueur (dist/LEQG-client.mrpack)
```

La spécification des modules est dans [docs/dev/SPEC.md](docs/dev/SPEC.md) et le banc de test dans
[docs/dev/TESTING.md](docs/dev/TESTING.md).
