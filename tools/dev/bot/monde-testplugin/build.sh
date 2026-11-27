#!/usr/bin/env bash
# Compile le petit plugin de TEST « MondeTest » (banc local uniquement, jamais en production).
# Il simule les événements que d'autres modules déclenchent normalement : changement de chapitre,
# libération d'un chunk par une Lueur, victoire, Sanctuaire déclaré/effacé, comptage des entités LEQG.
#
# Usage : tools/dev/bot/monde-testplugin/build.sh <dossier-plugins-du-serveur-de-test>
# Pré-requis : plugin LEQG compilé (cd plugin && mvn -q -B package), JDK 25 dans /opt/jdk25.
# Commandes en jeu / RCON : mtest chapitre <n> [silencieux] | liberer <cx> <cz> [joueur] | victoire
#                           | sanctuaire <x> <y> <z> | sanssanctuaire | compter
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/../../../.." && pwd)
DEST=${1:?dossier plugins du serveur de test}
JAVAC=/opt/jdk25/bin/javac
CP=$(find ~/.m2/repository -name "*.jar" \( -path "*paper-api*" -o -path "*adventure*" -o -path "*kyori*" \
  -o -path "*jspecify*" -o -path "*jetbrains/annotations*" -o -path "*guava*" -o -path "*bungeecord-chat*" \) | tr '\n' ':')
OUT=$(mktemp -d)
$JAVAC -d "$OUT" -cp "$CP:$ROOT/plugin/target/classes" "$HERE/MondeTestPlugin.java"
cp "$HERE/plugin.yml" "$OUT/"
(cd "$OUT" && /opt/jdk25/bin/jar cf "$DEST/MondeTest.jar" .)
rm -rf "$OUT"
echo "MondeTest.jar → $DEST"
