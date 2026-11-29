#!/usr/bin/env bash
# Compile le plugin de TEST du banc des mini-jeux (MiniJeuxTest.jar : /mjtest remplir|etat|halte|perle…).
# Usage : build.sh <dossier-de-sortie>
# Prérequis : plugin/target/classes compilé (mvn package).
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/../../../.." && pwd)
OUT=${1:?dossier de sortie}
JAVA_HOME=${JAVA_HOME:-/opt/jdk25}
mkdir -p "$OUT/classes"
CP=$(cd "$ROOT/plugin" && mvn -q -B -o dependency:build-classpath -Dmdep.outputFile=/dev/stdout 2>/dev/null)
"$JAVA_HOME/bin/javac" -nowarn -cp "$CP:$ROOT/plugin/target/classes" -d "$OUT/classes" "$HERE/mjtest/MiniJeuxTest.java"
cp "$HERE/plugin.yml" "$OUT/classes/"
(cd "$OUT/classes" && "$JAVA_HOME/bin/jar" cf "$OUT/MiniJeuxTest.jar" plugin.yml mjtest)
echo "Plugin de test : $OUT/MiniJeuxTest.jar"
