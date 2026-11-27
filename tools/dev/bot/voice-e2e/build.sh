#!/usr/bin/env bash
# Compile les outils du test vocal de bout en bout (banc local uniquement) :
#   - OpusTool (génère / analyse des trames Opus avec le codec embarqué dans Simple Voice Chat)
#   - LeqgTestHooks.jar (plugin de TEST : /testspy, /testmute)
# Usage : build.sh <dossier-de-sortie>   (LEQG_TEST_CACHE doit pointer vers le cache du banc)
# Prérequis : plugin/target/classes compilé (mvn package).
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/../../../.." && pwd)
OUT=${1:?dossier de sortie}
CACHE=${LEQG_TEST_CACHE:?définir LEQG_TEST_CACHE}
JAVA_HOME=${JAVA_HOME:-/opt/jdk25}
SVC_JAR=$(ls "$CACHE"/plugins/voicechat-bukkit-*.jar | head -1)
mkdir -p "$OUT/opus" "$OUT/hooks"
"$JAVA_HOME/bin/javac" -nowarn -cp "$SVC_JAR" -d "$OUT/opus" "$HERE/OpusTool.java"
CP=$(cd "$ROOT/plugin" && mvn -q -B -o dependency:build-classpath -Dmdep.outputFile=/dev/stdout 2>/dev/null)
"$JAVA_HOME/bin/javac" -nowarn -cp "$CP:$ROOT/plugin/target/classes" -d "$OUT/hooks" "$HERE/hooks/LeqgTestHooks.java"
cp "$HERE/hooks/plugin.yml" "$OUT/hooks/"
(cd "$OUT/hooks" && "$JAVA_HOME/bin/jar" cf "$OUT/LeqgTestHooks.jar" plugin.yml leqgtest)
echo "OpusTool : java -cp $SVC_JAR:$OUT/opus OpusTool ..."
echo "Plugin de test : $OUT/LeqgTestHooks.jar"
