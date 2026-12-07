#!/usr/bin/env bash
# ═══════════════════════════════════════════════════════════════
#  Fabrique le « server pack » LEQG : dist/leqg-server-pack.zip
#
#  Contenu du zip (copié dans /data du conteneur par l'image itzg, variable GENERIC_PACK) :
#    plugins/LEQG.jar        le plugin, sous un nom FIXE (une mise à jour remplace l'ancien)
#    server/pack/**          les fichiers fixes (icône, configs du vocal, des tombes, de la carte web
#                            squaremap et de la pré-génération Chunky...)
#    leqg-pack.txt           description du pack (version, date et commit de construction,
#                            empreintes SHA-256) ; leqg diag et leqg info en affichent la date
#
#  Usage :  scripts/build-pack.sh                 build Maven (avec tests) + zip + dist/maj/
#           scripts/build-pack.sh --skip-build    zip seulement (jar déjà construit)
#           scripts/build-pack.sh --output F.zip  autre fichier de sortie (le dossier maj/ est écrit à côté)
#           scripts/build-pack.sh --sans-maj      sans le dossier maj/
#
#  Mise à jour automatique (2.13.2) : à côté du zip, maj/ reçoit le même LEQG.jar sous un nom tiré de son contenu
#  (LEQG-<version>-<sha256 court>.jar, les anciens sont retirés) et son manifeste derniere.json, lus par chaque
#  serveur LEQG. Notes et « auto » : plugin/maj-publication.properties (scripts/build-maj.py).
#
#  Le zip est reproductible (ordre des fichiers, dates et droits fixes) : mêmes sources →
#  même contenu, à la ligne « Pack construit le … » de leqg-pack.txt près (date, commit).
#  Pour comparer deux packs : scripts/compare-packs.py A.zip B.zip (cette ligne mise de côté).
#  L'image itzg ne ré-applique le pack que si son SHA-1 change.
# ═══════════════════════════════════════════════════════════════
set -euo pipefail
. "$(dirname "$0")/lib/common.sh"

SKIP_BUILD=0
SANS_MAJ=0
OUTPUT="$LEQG_ROOT/dist/leqg-server-pack.zip"
while [ $# -gt 0 ]; do
  case "$1" in
    --skip-build) SKIP_BUILD=1 ;;
    --sans-maj) SANS_MAJ=1 ;;
    --output) OUTPUT="$2"; shift ;;
    --output=*) OUTPUT="${1#--output=}" ;;
    -h|--help) sed -n '2,26p' "$0"; exit 0 ;;
    *) echo "Option inconnue : $1 (voir --help)" >&2; exit 2 ;;
  esac
  shift
done

leqg_require python3 "Python 3 sert à fabriquer le zip."
PACK_SRC="$LEQG_ROOT/server/pack"
[ -d "$PACK_SRC" ] || { echo "ERREUR : dossier $PACK_SRC introuvable." >&2; exit 1; }

# 1. Le plugin
if [ "$SKIP_BUILD" = 0 ]; then
  "$LEQG_ROOT/scripts/build.sh"
fi
VERSION="$(python3 -I - "$LEQG_ROOT/plugin/pom.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
ns = {"m": "http://maven.apache.org/POM/4.0.0"}
print(ET.parse(sys.argv[1]).getroot().find("m:version", ns).text.strip())
PY
)"
JAR="$LEQG_ROOT/plugin/target/LEQG-$VERSION.jar"
if [ ! -f "$JAR" ]; then
  echo "ERREUR : $JAR introuvable. Lance d'abord scripts/build.sh (ou retire --skip-build)." >&2
  exit 1
fi

# 2. Garde-fous : le pack ne doit JAMAIS contenir de données de partie. À chaque mise à jour,
#    l'image itzg supprime les fichiers de l'ancien pack puis copie le nouveau : un fichier
#    de partie mis dans le pack serait écrasé ou effacé.
forbidden="$(cd "$PACK_SRC" && find . -mindepth 1 \( -path './plugins/LEQG' -o -path './plugins/LEQG/*' \
  -o -name 'world*' -o -name 'eula.txt' -o -name 'server.properties' -o -name 'ops.json' \
  -o -name 'whitelist.json' -o -name 'banned-*.json' -o -name 'usercache.json' -o -name '*.jar' \) -print)"
if [ -n "$forbidden" ]; then
  echo "ERREUR : ces fichiers n'ont rien à faire dans server/pack/ (données de partie ou jars) :" >&2
  echo "$forbidden" >&2
  exit 1
fi
if [ ! -d "$PACK_SRC/plugins" ]; then
  echo "ERREUR : server/pack/plugins/ doit exister (l'image itzg repère le pack grâce à ce dossier)." >&2
  exit 1
fi

# 3. Assemblage dans un dossier temporaire
STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT
cp -R "$PACK_SRC/." "$STAGE/"
find "$STAGE" \( -name '.DS_Store' -o -name '*~' -o -name '*.swp' -o -name '.gitkeep' \) -delete
mkdir -p "$STAGE/plugins"
cp "$JAR" "$STAGE/plugins/LEQG.jar"

# 4. Commit de construction (pour la ligne « Pack construit le … » de leqg-pack.txt ; jamais dans le jar).
#    Modifications non commitées hors dist/ (fichiers suivis ou nouveaux, sauf les caches de Python) :
#    le pack ne correspond alors pas exactement au commit, la ligne le dit.
COMMIT=""
DIRTY=0
if command -v git >/dev/null 2>&1 && git -C "$LEQG_ROOT" rev-parse --git-dir >/dev/null 2>&1; then
  COMMIT="$(git -C "$LEQG_ROOT" rev-parse --short HEAD 2>/dev/null || true)"
  changes="$(git -C "$LEQG_ROOT" status --porcelain --untracked-files=normal -- . ':(exclude)dist' 2>/dev/null || true)"
  changes="$(printf '%s\n' "$changes" | grep -v -e '__pycache__/' -e '^$' || true)"
  if [ -n "$changes" ]; then
    DIRTY=1
  fi
fi

# 5. Description du pack + zip reproductible, écrit d'abord à côté de la sortie (« .tmp ») : le fichier de sortie
#    n'est remplacé qu'à la fin, par un zip qui a passé toutes les vérifications de l'étape 6.
mkdir -p "$(dirname "$OUTPUT")"
TMP_OUTPUT="$OUTPUT.tmp"
trap 'rm -rf "$STAGE"; rm -f "$TMP_OUTPUT"' EXIT
python3 -I - "$STAGE" "$TMP_OUTPUT" "$VERSION" "$COMMIT" "$DIRTY" <<'PY'
import hashlib, os, sys, zipfile
from datetime import datetime, timezone

stage, tmp, version, commit, dirty = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4], sys.argv[5] == "1"
FIXED_DATE = (2026, 11, 27, 0, 0, 0)   # date fixe = zip reproductible

def build_line():
    """« Pack construit le JJ/MM/AAAA à HH:MM (heure de Zurich) depuis le commit abc1234 » : leqg diag l'affiche,
    scripts/compare-packs.py la met de côté (même début de ligne : « Pack construit le »)."""
    try:
        from zoneinfo import ZoneInfo
        now, zone = datetime.now(ZoneInfo("Europe/Zurich")), "heure de Zurich"
    except Exception:  # pas de base des fuseaux horaires sur cette machine
        now, zone = datetime.now(timezone.utc), "UTC"
    line = f"Pack construit le {now:%d/%m/%Y} à {now:%H:%M} ({zone})"
    if not commit:
        return line + ", hors d'un dépôt git (commit inconnu)"
    line += f" depuis le commit {commit}"
    if dirty:
        line += ", avec des modifications non commitées (hors dist/)"
    return line

def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for block in iter(lambda: fh.read(1 << 16), b""):
            h.update(block)
    return h.hexdigest()

files = []
for dirpath, dirnames, filenames in os.walk(stage):
    dirnames.sort()
    for name in sorted(filenames):
        full = os.path.join(dirpath, name)
        files.append(os.path.relpath(full, stage).replace(os.sep, "/"))
files.sort()

lines = [
    "LEQG — server pack",
    "Généré par scripts/build-pack.sh : décrit ce que le pack a installé dans /data.",
    f"Plugin LEQG : version {version} (plugins/LEQG.jar)",
    build_line(),
]
source = os.environ.get("LEQG_PACK_SOURCE", "").strip()
if source:
    lines.append(f"Source : {source}")
lines += ["", "SHA-256                                                           fichier"]
lines += [f"{sha256(os.path.join(stage, f))}  {f}" for f in files]
with open(os.path.join(stage, "leqg-pack.txt"), "w", encoding="utf-8", newline="\n") as fh:
    fh.write("\n".join(lines) + "\n")
files = sorted(files + ["leqg-pack.txt"])

dirs = set()
for f in files:
    parts = f.split("/")[:-1]
    for i in range(1, len(parts) + 1):
        dirs.add("/".join(parts[:i]) + "/")

with zipfile.ZipFile(tmp, "w") as z:
    for name in sorted(dirs | set(files)):
        info = zipfile.ZipInfo(name, date_time=FIXED_DATE)
        info.create_system = 3   # Unix
        if name.endswith("/"):
            info.external_attr = (0o40755 << 16) | 0x10
            z.writestr(info, b"")
        else:
            # les scripts (.sh) doivent rester exécutables une fois extraits par l'image
            info.external_attr = (0o100755 if name.endswith(".sh") else 0o100644) << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            with open(os.path.join(stage, name), "rb") as fh:
                z.writestr(info, fh.read(), compresslevel=9)
PY

# 6. Vérification et résumé, sur le zip « .tmp ». Un pack refusé n'est jamais enregistré : le fichier de sortie
#    reste tel qu'il était (par exemple le pack publié de dist/), et le « .tmp » est effacé.
refuse() {
  local state="n'a pas été créé"
  if [ -e "$OUTPUT" ]; then state="est resté tel quel"; fi
  echo "ERREUR : pack refusé, ${OUTPUT#"$LEQG_ROOT"/} $state." >&2
  exit 1
}
python3 -I - "$TMP_OUTPUT" <<'PY' || refuse
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    bad = z.testzip()
    if bad:
        sys.exit(f"ERREUR : fichier corrompu dans le zip : {bad}")
    names = z.namelist()
    for required in ("plugins/LEQG.jar", "plugins/voicechat/voicechat-server.properties", "server-icon.png",
                     "leqg-restauration.sh", "plugins/squaremap/config.yml", "plugins/Chunky/config.yml"):
        if required not in names:
            sys.exit(f"ERREUR : {required} manque dans le pack")
    for n in names:
        # PRE_START_SCRIPT doit être exécutable, sinon l'image refuse de démarrer le serveur
        if n.endswith(".sh") and not (z.getinfo(n).external_attr >> 16) & 0o111:
            sys.exit(f"ERREUR : {n} n'est pas exécutable dans le zip")
    for n in names:
        if not n.endswith("/"):
            print(f"   {z.getinfo(n).file_size:>9}  {n}")
PY
# Le zip doit correspondre à son leqg-pack.txt (chaque fichier noté, avec son empreinte). Sinon, il ne doit pas
# être publié : scripts/compare-packs.py ne pourrait plus le comparer au pack publié (code 2).
python3 -I "$LEQG_ROOT/scripts/compare-packs.py" --check "$TMP_OUTPUT" || refuse
mv -f "$TMP_OUTPUT" "$OUTPUT"
SHA1="$(sha1sum "$OUTPUT" | cut -d' ' -f1)"
echo "✔ Pack serveur : ${OUTPUT#"$LEQG_ROOT"/} ($(du -h "$OUTPUT" | cut -f1), SHA-1 $SHA1)"

# 7. Mise à jour automatique : le même jar et son manifeste dans maj/, à côté du zip, puis vérification croisée
#    (le plugins/LEQG.jar du pack est exactement le jar annoncé).
if [ "$SANS_MAJ" = 0 ]; then
  MAJ_DIR="$(dirname "$OUTPUT")/maj"
  python3 -I "$LEQG_ROOT/scripts/build-maj.py" "$JAR" "$MAJ_DIR" "$LEQG_ROOT/plugin/maj-publication.properties" "$VERSION"
  python3 -I "$LEQG_ROOT/scripts/build-maj.py" --verifier "$MAJ_DIR" "$OUTPUT" >/dev/null
fi
