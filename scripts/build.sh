#!/usr/bin/env bash
# ═══════════════════════════════════════════════════════════════
#  Construit le plugin LEQG (Maven, JDK 25), tests unitaires compris.
#  Résultat : plugin/target/LEQG-<version>.jar
#
#  Usage :  scripts/build.sh                  (build + tests)
#           scripts/build.sh -DskipTests      (sans les tests : déconseillé)
#  Les arguments sont transmis tels quels à Maven.
#  Pour fabriquer le pack du serveur (plugin + configs) : scripts/build-pack.sh
# ═══════════════════════════════════════════════════════════════
set -euo pipefail
. "$(dirname "$0")/lib/common.sh"

leqg_use_jdk25
leqg_require mvn "Installe Maven 3.9+ (https://maven.apache.org)."

echo "▶ Construction du plugin LEQG avec $(java -version 2>&1 | grep -m1 'version')"
cd "$LEQG_ROOT/plugin"
mvn -B -q clean package "$@"   # clean : jamais de classes ni de fichiers d'une ancienne version dans le jar

jar="$(ls -1 target/LEQG-*.jar 2>/dev/null | grep -v -E -- '-(sources|javadoc)\.jar$' | head -n 1 || true)"
if [ -z "$jar" ]; then
  echo "ERREUR : aucun jar produit dans plugin/target/." >&2
  exit 1
fi
echo "✔ Plugin construit : plugin/$jar ($(du -h "$jar" | cut -f1))"
