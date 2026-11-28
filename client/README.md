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
