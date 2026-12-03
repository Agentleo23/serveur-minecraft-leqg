# `client/` — le pack joueur LEQG

`modpack.json` décrit le pack que les joueurs importent dans Modrinth App ou Prism Launcher
([guide du joueur](../docs/GUIDE-JOUEUR.md)) : Minecraft 26.3 + Fabric Loader + Simple Voice Chat.

Fabriquer / vérifier `dist/LEQG-client.mrpack` :
```
python3 scripts/build-mrpack.py                                     # construit puis vérifie
python3 scripts/build-mrpack.py --verify-only dist/LEQG-client.mrpack
```
Le script utilise la version du Fabric Loader épinglée dans `modpack.json` (`fabric_loader` : 0.20.1, testée) après
avoir vérifié sur meta.fabricmc.net qu'elle existe pour cette version de Minecraft (`"latest-stable"` prendrait la
dernière version stable publiée). Il lit ensuite sur l'API Modrinth le fichier exact du mod (adresse, taille, SHA-1,
SHA-512), écrit un `.mrpack` reproductible, puis le vérifie en retéléchargeant le mod (taille et empreintes) et en
lisant son `fabric.mod.json` (aucune dépendance obligatoire ne doit manquer : Simple Voice Chat n'a pas besoin de
Fabric API).

- Changer de version de Simple Voice Chat : modifier `mods[].version` **et** la version côté serveur
  (`MODRINTH_PROJECTS` dans `server/leqg.env`) pour qu'elles restent compatibles.
- `server.address` (facultatif) : ajoute le serveur dans la liste Multijoueur de l'instance (fichier `servers.dat`).
  L'adresse devient alors visible dans le dépôt public.

## `ressources/` — le pack de ressources LEQG (talkie-walkie en 3D)

Le plugin LEQG propose ce pack à chaque joueur à la connexion (`config.yml` → `pack-de-ressources`), sous la forme du
zip `dist/ressources/leqg-ressources-<12 premiers caractères du SHA-1>.zip`, construit depuis ce dossier. Il ne
change qu'un objet : l'éclat d'écho. Un éclat d'écho qui porte le texte `leqg:talkie` (talkie éteint) ou
`leqg:talkie_allume` (talkie allumé) en premier dans son composant `custom_model_data` devient un vrai talkie-walkie
en 3D (antenne, voyant, bouton rotatif, grille de haut-parleur, écran, touches, bouton d'appel, batterie et clip) ;
tous les autres éclats d'écho gardent le modèle de Minecraft. Un joueur qui refuse le pack voit l'éclat d'écho normal.

Depuis la 2.5.3, il change aussi le **colorant rouge** : la radio de la meute du Loup-Garou (un colorant rouge qui porte
`leqg:talkie_meute` ou `leqg:talkie_meute_allume`) devient le même talkie-walkie, au boîtier **rouge** ; les autres
colorants rouges gardent le modèle de Minecraft. Sans le pack, la radio de la meute reste un colorant rouge (nom en
rouge « Radio des loups ») : rouge dans les deux cas.

| Fichier | Fait comment |
|---|---|
| `pack.mcmeta` | À la main : description et format (97 = Minecraft 26.3). |
| `assets/minecraft/items/echo_shard.json` | À la main : choix du modèle d'après `custom_model_data`, repli sur le modèle vanilla. |
| `assets/minecraft/items/red_dye.json` | À la main : pareil pour la radio de la meute (talkie rouge), repli sur le colorant rouge vanilla. |
| `assets/leqg/models/item/talkie_walkie*.json` | Générés par `tools/ressources/dessiner_talkie.py` (blocs du modèle et positions d'affichage). |
| `assets/leqg/textures/item/talkie_walkie*.png` | Générés par le même script (64×64, dessinés pixel par pixel en Python). |
| `pack.png` | Généré par le même script : le talkie allumé sur le ciel de l'icône du serveur. |

Modifier le dessin, le modèle ou les positions (`AFFICHAGE`) : changer `tools/ressources/dessiner_talkie.py`, puis
```
python3 tools/ressources/dessiner_talkie.py      # réécrit les fichiers générés (Pillow nécessaire)
python3 scripts/build-ressources.py              # écrit dist/ressources/leqg-ressources-<SHA-1>.zip, affiche son SHA-1
```
et commiter le tout. Le zip est reproductible (même contenu → même SHA-1). Un nouveau contenu donne un nouveau
fichier (son nom porte son empreinte) : garder les anciens dans `dist/ressources/` (des serveurs les annoncent encore),
et reporter la nouvelle adresse et le nouveau SHA-1 (affichés par le script) dans `plugin/src/main/resources/config.yml`
et `ResourcePackSettings.java` (`DEFAULT_SHA1`) : `scripts/tests/test_ressources.py` échoue tant que ce n'est pas fait,
et le jeu refuse un pack dont l'empreinte annoncée ne correspond pas. Comme `config.yml` change alors, ajouter son
ancienne empreinte à `PublishedConfigs` (mise à jour automatique chez l'admin). Vérifier en jeu : `docs/dev/TESTING.md`,
« Pack de ressources ».
