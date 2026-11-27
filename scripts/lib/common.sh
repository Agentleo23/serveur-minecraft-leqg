# Fonctions partagées par les scripts LEQG. À « sourcer » :  . "$(dirname "$0")/lib/common.sh"
# (Pas de « set -e » ici : c'est le script appelant qui choisit ses options.)

# Dossier racine du dépôt (là où se trouvent plugin/, server/, scripts/...).
LEQG_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
export LEQG_ROOT

# Version majeure d'un exécutable java (ex. 25), vide si illisible.
leqg_java_major() {
  "$1" -version 2>&1 | sed -n 's/.*version "\([0-9][0-9]*\).*/\1/p' | head -n 1
}

# Trouve un JDK 25 ou plus récent et l'exporte (JAVA_HOME + PATH).
# Ordre : $JAVA_HOME, /opt/jdk25, JDK Temurin des runners GitHub, puis le java du PATH.
leqg_use_jdk25() {
  local cand major
  for cand in "${JAVA_HOME:-}" /opt/jdk25 "${JAVA_HOME_25_X64:-}" /usr/lib/jvm/temurin-25-jdk-amd64; do
    [ -n "$cand" ] && [ -x "$cand/bin/java" ] && [ -x "$cand/bin/javac" ] || continue
    major="$(leqg_java_major "$cand/bin/java")"
    if [ -n "$major" ] && [ "$major" -ge 25 ]; then
      export JAVA_HOME="$cand"
      export PATH="$cand/bin:$PATH"
      return 0
    fi
  done
  if command -v java >/dev/null 2>&1 && command -v javac >/dev/null 2>&1; then
    major="$(leqg_java_major "$(command -v java)")"
    if [ -n "$major" ] && [ "$major" -ge 25 ]; then
      return 0
    fi
  fi
  echo "ERREUR : il faut un JDK 25 (ou plus récent) pour construire le plugin LEQG." >&2
  echo "         Installe Temurin 25 (https://adoptium.net) ou définis JAVA_HOME." >&2
  return 1
}

# Vérifie qu'une commande existe, sinon message clair.
leqg_require() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "ERREUR : la commande « $1 » est introuvable. $2" >&2
    return 1
  fi
}
