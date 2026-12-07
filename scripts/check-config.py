#!/usr/bin/env python3
"""Vérifie la cohérence de la configuration de déploiement LEQG (sans réseau, sans Docker).

Usage : python3 scripts/check-config.py        (code de sortie 0 = tout est cohérent)

Contrôles :
  • server/leqg.env : format compatible Jelastic / docker --env-file / Compose (NOM=valeur,
    sans guillemets ni commentaire en fin de ligne, sans « $ »), variables indispensables ;
  • server/docker-compose.yml : même image épinglée, ports 25565/TCP et 24454/UDP, volume /data ;
  • server/pack/ : port du vocal = port publié, enregistrement interdit, portée du vocal (chuchotement plus court
    que la voix, et la même dans README.md et les guides de docs/ qui la citent), pas de données de partie,
    scripts de sauvegarde / restauration sans erreur de syntaxe (bash -n), carte web (squaremap : une seule
    ligne « port: », bind 0.0.0.0, en français), pré-génération (Chunky : en français, reprise au redémarrage) ;
  • plugin/src/main/resources : les réglages livrés (dont loupgarou.yml) sont du YAML valide ;
  • docs/DEPLOIEMENT-JELASTIC.md : cite la même image et le même port vocal.
"""
from __future__ import annotations

import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ENV_LINE = re.compile(r"^([A-Z][A-Z0-9_]*)=(.*)$")
REQUIRED = {
    "EULA": r"TRUE",
    "TYPE": r"PAPER",
    "VERSION": r"\d+\.\d+(\.\d+)?",
    "PAPER_BUILD": r"\d+",
    "MEMORY": r"\d+[GM]",
    "USE_AIKAR_FLAGS": r"TRUE",
    "GENERIC_PACK": r"https://\S+\.zip",
    "MODRINTH_PROJECTS": r".*simple-voice-chat:[^,]+.*",
    "ENABLE_WHITELIST": r"TRUE",
    "VIEW_DISTANCE": r"\d+",
    "SIMULATION_DISTANCE": r"\d+",
    "SPAWN_PROTECTION": r"0",
    "TZ": r"[A-Za-z_]+/[A-Za-z_]+",
    # sinon, chaque sauvegarde montre aux ops les retours de save-off / save-all / save-on (« [Rcon : …] »)
    "BROADCAST_RCON_TO_OPS": r"FALSE",
}


class Report:
    def __init__(self) -> None:
        self.errors: list[str] = []
        self.oks: list[str] = []

    def ok(self, msg: str) -> None:
        self.oks.append(msg)

    def error(self, msg: str) -> None:
        self.errors.append(msg)

    def check(self, cond: bool, ok: str, err: str) -> bool:
        (self.ok if cond else self.error)(ok if cond else err)
        return cond


def parse_env(path: Path, r: Report) -> tuple[dict[str, str], str | None]:
    values: dict[str, str] = {}
    image = None
    for n, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
        line = raw.rstrip("\n")
        if not line.strip():
            continue
        if line.lstrip().startswith("#"):
            m = re.search(r"itzg/minecraft-server:[\w.\-]+", line)
            if m and image is None:
                image = m.group(0)
            continue
        m = ENV_LINE.match(line)
        if not m:
            r.error(f"leqg.env ligne {n} : format attendu NOM=valeur (reçu : {line!r})")
            continue
        key, value = m.groups()
        where = f"leqg.env ligne {n} ({key})"
        if value != value.strip():
            r.error(f"{where} : espaces au début ou à la fin de la valeur")
        if len(value) >= 2 and value[0] == value[-1] and value[0] in "\"'":
            r.error(f"{where} : pas de guillemets (Jelastic et docker --env-file les garderaient)")
        if "$" in value:
            r.error(f"{where} : le caractère « $ » serait interprété par Docker Compose")
        if " #" in value or "\t#" in value:
            r.error(f"{where} : pas de commentaire en fin de ligne (il ferait partie de la valeur)")
        if key in values:
            r.error(f"{where} : variable définie deux fois")
        values[key] = value
    return values, image


def number(text: str | None) -> float | None:
    """« 16.0 » → 16.0 ; None si absent ou illisible."""
    try:
        return float(text) if text is not None else None
    except ValueError:
        return None


def fmt(value: float | None) -> str:
    """16.0 → « 16 », 2.5 → « 2.5 »."""
    if value is None:
        return "?"
    return str(int(value)) if value == int(value) else str(value)


# ── Portée du vocal citée dans les guides ──
# Les guides lus : README.md et docs/**.md, sauf les rapports de recherche bruts des mini-jeux (en anglais, datés du
# 28/11/2026 : ils décrivent le dépôt de ce jour-là). Une citation peut être coupée sur deux lignes : dans un
# paragraphe ou un élément de liste, un retour à la ligne compte comme un espace ; le gras (**) et les `…` sont
# ignorés. Une ligne de tableau, une ligne de code et un titre sont lus seuls.
VOICE_DOCS_SKIPPED = ("docs/dev/minijeux/",)
# Les documents du développeur (banc de test, spécification) citent aussi d'autres distances, celles des bots du
# banc par exemple : seules les citations précises (VOICE_EXACT) y sont vérifiées, pas la règle générale.
VOICE_DOCS_EXACT_ONLY = ("docs/dev/",)
_NUM = r"(\d+(?:[.,]\d+)?)"
_SPACE = "[ \u00a0\u202f]"     # espace, espace insécable, espace fine insécable
# Citations précises : pour chaque nombre capturé, ce qu'il doit valoir : la voix du pack (« voix »), son
# chuchotement (« chuchotement »), ou l'un des deux (« portée »).
VOICE_EXACT = (
    (re.compile(r"\bmax_voice_distance" + _SPACE + "*=" + _SPACE + "*" + _NUM), ("voix",)),
    (re.compile(r"\bwhisper_distance" + _SPACE + "*=" + _SPACE + "*" + _NUM), ("chuchotement",)),
    (re.compile(r"\bvoix " + _NUM + r" blocs?, chuchotement " + _NUM + r"(?: blocs?\b)?"), ("voix", "chuchotement")),
    (re.compile(r"\bDistance vocale " + _NUM + r" blocs?, chuchotement " + _NUM + r"(?: blocs?\b)?"),
     ("voix", "chuchotement")),
    (re.compile(r"\bchuchotement " + _NUM), ("chuchotement",)),
    (re.compile(r"(?<![\d.,])" + _NUM + r" (?:blocs? )?en chuchotant\b"), ("chuchotement",)),
    (re.compile(r"\bjusqu[’']à environ " + _NUM + r" blocs?\b"), ("portée",)),
    (re.compile(r"(?i:\bportée du vocal\b)[^:;]{0,80}: " + _NUM + r" blocs?\b"), ("voix",)),
)
# Toute autre distance « N blocs » dont le mot repère le plus proche dans la même phrase (celui d'avant, sinon celui
# d'après) parle du vocal doit valoir la voix ou le chuchotement du pack : « le vocal porte à 25 blocs », « vocal à
# 25 blocs », « Simple Voice Chat (25 blocs) ». « 4 000 blocs » et « 16 × 16 blocs » (des tailles, pas des portées)
# sont laissés de côté ; le chat écrit (48 blocs), la radio et le talkie-walkie ont leurs propres mots repères.
VOICE_BLOCKS = re.compile(r"(?<![\d.,×])(?<![\d×]" + _SPACE + r")(?<![\d ]x )(?<!\dx)" + _NUM + _SPACE + r"blocs?\b")
VOICE_WORDS = re.compile(r"vocal\w*|\bvoix\b|Voice Chat|chuchot\w*|\bentend\w*", re.IGNORECASE)
OTHER_WORDS = re.compile(r"(?<!voice )\bchat\b|\bradio\w*|\btalkie", re.IGNORECASE)
SENTENCE_END = re.compile(r"(?<=[.!?…;])" + _SPACE + "+")
BLOCK_START = re.compile(r"(?:[-*+] |\d+\. |\||#)")


def doc_pieces(text: str) -> list[list[tuple[int, str]]]:
    """Les morceaux d'un guide où chercher une citation, chacun en (numéro de ligne, texte) : paragraphes et éléments
    de liste (sur plusieurs lignes), lignes de tableau, titres, lignes de code (une par une)."""
    pieces: list[list[tuple[int, str]]] = []
    current: list[tuple[int, str]] = []
    in_code = False

    def close() -> None:
        nonlocal current
        if current:
            pieces.append(current)
        current = []

    for n, raw in enumerate(text.splitlines(), start=1):
        line = raw.strip()
        if line.startswith("```"):
            close()
            in_code = not in_code
            continue
        if in_code:
            close()
            pieces.append([(n, line)])
            continue
        if line.startswith(">"):        # citation : on lit le texte qu'elle contient
            line = line[1:].strip()
        if not line:
            close()
            continue
        if BLOCK_START.match(line):
            close()
            if line.startswith(("|", "#")):
                pieces.append([(n, line)])
                continue
        current.append((n, line))
    close()
    return pieces


def flatten(piece: list[tuple[int, str]]) -> tuple[str, list[int]]:
    """Le texte d'un morceau sur une seule ligne, sans ** ni `, et pour chaque caractère sa ligne d'origine."""
    chars: list[str] = []
    lines: list[int] = []
    for n, line in piece:
        if chars:
            chars.append(" ")
            lines.append(n)
        for ch in line.replace("**", "").replace("`", ""):
            chars.append(ch)
            lines.append(n)
    return "".join(chars), lines


def wrong_voice_citations(text: str, voice: float, whisper: float, general: bool = True) -> list[tuple[int, str]]:
    """Citations de la portée du vocal qui ne correspondent pas au pack (voix, chuchotement) : (ligne, extrait).
    general=False : seulement les citations précises (VOICE_EXACT), pas la règle générale des « N blocs »."""
    allowed = {"voix": {voice}, "chuchotement": {whisper}, "portée": {voice, whisper}}
    wrong: dict[tuple[int, int], tuple[int, str]] = {}   # (morceau, position du nombre) → (ligne, extrait)

    def value(m: re.Match, group: int) -> float | None:
        return number(m.group(group).replace(",", "."))

    for index, piece in enumerate(doc_pieces(text)):
        flat, lines = flatten(piece)
        base = 0
        for sentence in SENTENCE_END.split(flat):
            start = flat.index(sentence, base)
            base = start + len(sentence)
            for pattern, kinds in VOICE_EXACT:
                for m in pattern.finditer(sentence):
                    for group, kind in enumerate(kinds, start=1):
                        at = start + m.start(group)
                        if value(m, group) not in allowed[kind]:
                            wrong.setdefault((index, at), (lines[at], m.group(0)))
            words = [(m.start(), m.end(), True) for m in VOICE_WORDS.finditer(sentence)]
            words += [(m.start(), m.end(), False) for m in OTHER_WORDS.finditer(sentence)]
            for m in VOICE_BLOCKS.finditer(sentence) if general else ():
                before = [w for w in words if w[1] <= m.start()]
                after = [w for w in words if w[0] >= m.end()]
                if not before and not after:
                    continue
                near = max(before, key=lambda w: w[1]) if before else min(after, key=lambda w: w[0])
                if near[2] and value(m, 1) not in (voice, whisper):
                    a, b, at = min(near[0], m.start()), max(near[1], m.end()), start + m.start(1)
                    wrong.setdefault((index, at), (lines[at], sentence[a:b]))
    return sorted(set(wrong.values()))


def voice_distances_in_docs(root: Path, voice: float, whisper: float) -> list[str]:
    """Citations de la portée du vocal dans README.md et docs/**.md qui ne correspondent pas au pack :
    « fichier:ligne « extrait » »."""
    docs = [root / "README.md"] + sorted((root / "docs").rglob("*.md"))
    wrong = []
    for md in docs:
        rel = md.relative_to(root).as_posix()
        if not md.exists() or rel.startswith(VOICE_DOCS_SKIPPED):
            continue
        general = not rel.startswith(VOICE_DOCS_EXACT_ONLY)
        for n, snippet in wrong_voice_citations(md.read_text(encoding="utf-8"), voice, whisper, general):
            wrong.append(f"{rel}:{n} « {snippet} »")
    return wrong


YAML_KEY = re.compile(r"""^(\s*)(?:"([^"]+)"|'([^']+)'|([^\s#'"-][^#]*?))\s*:(?:\s+(.*?))?\s*$""")
# Les trois mondes de la survie, par leur clé (Paper 26.3) : les seuls que la carte web doit montrer.
SURVIVAL_WORLDS = ("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")


def yaml_values(text: str) -> dict[tuple[str, ...], str]:
    """Valeurs d'un YAML simple (blocs indentés « clé: valeur », clés entre guillemets ou non) : chemin des clés →
    valeur brute. Sans PyYAML, pour les quelques réglages du pack qu'il faut contrôler ; les listes sont ignorées."""
    values: dict[tuple[str, ...], str] = {}
    stack: list[tuple[int, str]] = []
    in_list = None    # indentation d'un élément de liste (« - … ») : ses lignes sont sautées
    for line in text.splitlines():
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        indent = len(line) - len(line.lstrip())
        if in_list is not None and indent > in_list:
            continue
        in_list = None
        if line.lstrip().startswith("-"):
            in_list = indent
            continue
        m = YAML_KEY.match(line)
        if not m:
            continue
        key, value = m.group(2) or m.group(3) or m.group(4), m.group(5)
        while stack and stack[-1][0] >= indent:
            stack.pop()
        stack.append((indent, key))
        if value is not None:
            values[tuple(k for _, k in stack)] = value
    return values


def main() -> int:
    r = Report()
    env_path = ROOT / "server" / "leqg.env"
    compose_path = ROOT / "server" / "docker-compose.yml"
    pack = ROOT / "server" / "pack"
    doc_path = ROOT / "docs" / "DEPLOIEMENT-JELASTIC.md"

    # ── leqg.env ──
    env, env_image = parse_env(env_path, r)
    for key, pattern in REQUIRED.items():
        val = env.get(key)
        r.check(val is not None and re.fullmatch(pattern, val) is not None,
                f"leqg.env : {key}={val}", f"leqg.env : {key} manquant ou invalide ({val!r}, attendu /{pattern}/)")
    jvm = env.get("JVM_OPTS", "")
    r.check("-Dfile.encoding=UTF-8" in jvm and "-Dstdout.encoding=UTF-8" in jvm,
            "leqg.env : JVM_OPTS force l'UTF-8", "leqg.env : JVM_OPTS doit contenir -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8")
    for entry in env.get("MODRINTH_PROJECTS", "").split(","):
        parts = entry.strip().split(":")
        r.check(len(parts) >= 2 and all(parts), f"leqg.env : projet Modrinth épinglé {entry.strip()}",
                f"leqg.env : projet Modrinth sans version épinglée : {entry.strip()!r}")
    r.check(env_image is not None, f"leqg.env : image documentée {env_image}",
            "leqg.env : l'image itzg/minecraft-server:<tag> doit être indiquée en commentaire")
    pre = env.get("PRE_START_SCRIPT")
    # Vérifié en test : l'image extrait le pack SANS le droit d'exécution, et elle refuse de
    # démarrer le serveur si PRE_START_SCRIPT n'est pas exécutable → ne jamais viser /data/.
    r.check(not (pre or "").startswith("/data/"), "leqg.env : pas de PRE_START_SCRIPT venant du pack",
            f"leqg.env : PRE_START_SCRIPT={pre} : les fichiers du pack ne sont pas exécutables, "
            "le serveur ne démarrerait pas")

    # ── docker-compose.yml ──
    compose = compose_path.read_text(encoding="utf-8")
    m = re.search(r"^\s*image:\s*(\S+)", compose, re.M)
    compose_image = m.group(1) if m else None
    r.check(compose_image is not None and ":latest" not in compose_image and ":" in compose_image,
            f"compose : image épinglée {compose_image}", f"compose : image non épinglée ({compose_image})")
    r.check(compose_image == env_image, "compose et leqg.env citent la même image",
            f"image différente : compose={compose_image} / leqg.env={env_image}")
    for needle, label in (('"25565:25565/tcp"', "port jeu 25565/TCP"), ('"24454:24454/udp"', "port vocal 24454/UDP"),
                          ("./data:/data", "volume ./data:/data"), ("restart: unless-stopped", "redémarrage automatique"),
                          ("leqg.env", "lit leqg.env")):
        r.check(needle in compose, f"compose : {label}", f"compose : {label} absent ({needle})")

    # ── server pack ──
    vc = pack / "plugins" / "voicechat" / "voicechat-server.properties"
    props = {}
    if vc.exists():
        for line in vc.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                k, v = line.split("=", 1)
                props[k.strip()] = v.strip()
    r.check(props.get("port") == "24454", "pack : vocal sur le port 24454",
            f"pack : port du vocal = {props.get('port')!r} (24454 attendu, comme dans le compose)")
    r.check(props.get("allow_recording") == "false", "pack : enregistrement du vocal interdit",
            "pack : allow_recording doit valoir false (règlement : le vocal n'est jamais enregistré)")
    # Portée du vocal : un nombre de blocs, le chuchotement plus court que la voix, et les guides qui la citent
    # (README.md et docs/ : « voix 25 blocs, chuchotement 4 blocs », « max_voice_distance=25.0 », « le vocal porte à
    # 25 blocs »…) d'accord avec le pack.
    voice, whisper = number(props.get("max_voice_distance")), number(props.get("whisper_distance"))
    if r.check(voice is not None and whisper is not None and 0 < whisper < voice,
               f"pack : voix {fmt(voice)} blocs, chuchotement {fmt(whisper)} blocs",
               "pack : max_voice_distance et whisper_distance doivent être des nombres, le chuchotement plus petit"
               f" que la voix (trouvé : {props.get('max_voice_distance')!r} / {props.get('whisper_distance')!r})"):
        wrong = voice_distances_in_docs(ROOT, voice, whisper)
        r.check(not wrong, "guides (README.md, docs/) : portée du vocal citée partout comme dans le pack"
                f" ({fmt(voice)} / {fmt(whisper)} blocs)",
                "guides (README.md, docs/) : portée du vocal différente du pack (" + fmt(voice) + " / " + fmt(whisper)
                + " blocs) : " + " ; ".join(wrong))
    # Carte web (squaremap) : une seule ligne « port: » (celle que l'admin remplace par son port dédié), un port
    # valide qui n'est ni celui du jeu ni celui du vocal, joignable de partout, textes en français.
    sq = pack / "plugins" / "squaremap" / "config.yml"
    if r.check(sq.exists(), "pack : réglages de la carte web présents",
               "pack : plugins/squaremap/config.yml manquant (carte web)"):
        text = sq.read_text(encoding="utf-8")
        ports = re.findall(r"^\s*port:\s*(\S+)\s*$", text, re.M)
        web = int(ports[0]) if len(ports) == 1 and ports[0].isdigit() else None
        r.check(web is not None and 1024 <= web <= 65535 and str(web) not in ("25565", props.get("port")),
                f"pack : carte web sur le port {web} (une seule ligne « port: »)",
                f"pack : squaremap/config.yml doit avoir UNE ligne « port: » avec un port libre (trouvé : {ports})")
        r.check(re.search(r"^\s*bind:\s*0\.0\.0\.0\s*$", text, re.M) is not None,
                "pack : carte web joignable de partout (bind 0.0.0.0)",
                "pack : squaremap/config.yml doit avoir « bind: 0.0.0.0 »")
        r.check(re.search(r"^\s*language-file:\s*lang-fr\.yml\s*$", text, re.M) is not None,
                "pack : carte web en français", "pack : squaremap/config.yml doit avoir « language-file: lang-fr.yml »")
        # La carte est publique : un autre monde du serveur (par exemple un futur monde de mini-jeux) ne doit pas y
        # apparaître. Carte coupée par défaut, rallumée pour les trois mondes de la survie seulement.
        values = yaml_values(text)
        enabled = {w: values.get(("world-settings", w, "map", "enabled")) for w in SURVIVAL_WORLDS}
        r.check(values.get(("world-settings", "default", "map", "enabled")) == "false"
                and all(v == "true" for v in enabled.values()),
                "pack : carte web limitée aux trois mondes de la survie (Surface, Nether, End)",
                "pack : squaremap/config.yml doit avoir « enabled: false » sous world-settings → default → map, et "
                "« enabled: true » sous map pour " + ", ".join(SURVIVAL_WORLDS)
                + f" (trouvé : default={values.get(('world-settings', 'default', 'map', 'enabled'))}, {enabled})")
    # Pré-génération (Chunky) : en français, et une tâche interrompue par un redémarrage reprend toute seule.
    ch = pack / "plugins" / "Chunky" / "config.yml"
    if r.check(ch.exists(), "pack : réglages de Chunky présents", "pack : plugins/Chunky/config.yml manquant"):
        text = ch.read_text(encoding="utf-8")
        r.check(re.search(r"^continue-on-restart:\s*true\s*$", text, re.M) is not None
                and re.search(r"^language:\s*fr\s*$", text, re.M) is not None,
                "pack : Chunky en français, reprise après un redémarrage",
                "pack : Chunky/config.yml doit avoir « language: fr » et « continue-on-restart: true »")
    r.check((pack / "server-icon.png").exists(), "pack : icône présente", "pack : server-icon.png manquant")
    icon = (pack / "server-icon.png").read_bytes()[:24] if (pack / "server-icon.png").exists() else b""
    r.check(icon[:8] == b"\x89PNG\r\n\x1a\n" and icon[16:24] == b"\x00\x00\x00\x40\x00\x00\x00\x40",
            "pack : icône PNG 64×64", "pack : server-icon.png doit être un PNG de 64×64")
    bad = [p for p in pack.rglob("*") if p.is_file() and (p.suffix == ".jar" or "plugins/LEQG" in p.as_posix()
                                                         or p.name in ("server.properties", "eula.txt"))]
    r.check(not bad, "pack : aucune donnée de partie ni jar", f"pack : fichiers interdits {bad}")
    try:
        import yaml  # type: ignore
        for y in pack.rglob("*.yml"):
            try:
                yaml.safe_load(y.read_text(encoding="utf-8"))
                r.ok(f"pack : YAML valide {y.relative_to(pack)}")
            except yaml.YAMLError as e:
                r.error(f"pack : YAML invalide {y.relative_to(pack)} : {e}")
    except ImportError:
        r.ok("pack : PyYAML absent, syntaxe YAML non vérifiée")
    # Les scripts du pack sont lancés à la main dans le Web SSH (bash /data/…) : une faute de syntaxe ne se
    # verrait qu'au pire moment, le jour où il faut restaurer.
    scripts = sorted(pack.glob("*.sh"))
    names = {p.name for p in scripts}
    r.check({"leqg-sauvegarde.sh", "leqg-restauration.sh"} <= names,
            "pack : scripts de sauvegarde et de restauration présents",
            "pack : leqg-sauvegarde.sh ou leqg-restauration.sh manquant")
    bash = shutil.which("bash")
    for sh in scripts:
        if bash is None:
            r.ok(f"pack : bash absent, syntaxe de {sh.name} non vérifiée")
            continue
        res = subprocess.run([bash, "-n", str(sh)], capture_output=True, text=True)
        r.check(res.returncode == 0, f"pack : syntaxe bash valide {sh.name}",
                f"pack : erreur de syntaxe dans {sh.name} : {res.stderr.strip()}")

    # ── réglages livrés par le plugin (plugins/LEQG/*.yml, suivis par ConfigUpdates) ──
    res = ROOT / "plugin" / "src" / "main" / "resources"
    livres = ("chat.yml", "config.yml", "discord.yml", "loupgarou.yml", "minijeux.yml", "moderation.yml", "survie.yml",
              "voix.yml")
    for name in livres if res.is_dir() else ():  # (copie partielle du dépôt dans les tests : rien à vérifier)
        f = res / name
        if not r.check(f.exists(), f"plugin : {name} livré", f"plugin : {name} manquant dans les ressources"):
            continue
        try:
            import yaml  # type: ignore
            try:
                data = yaml.safe_load(f.read_text(encoding="utf-8"))
                r.check(isinstance(data, dict), f"plugin : YAML valide {name}", f"plugin : {name} n'est pas une liste de réglages")
            except yaml.YAMLError as e:
                r.error(f"plugin : YAML invalide {name} : {e}")
                continue
            if name == "discord.yml" and isinstance(data, dict):
                # dépôt public : le modèle livré est désactivé et ne contient ni port, ni adresse, ni mot de passe
                api = data.get("api") or {}
                carte = data.get("carte") or {}
                r.check(data.get("actif") is False and api.get("port") == 0 and api.get("adresses-autorisees") == []
                        and carte.get("lien") == "" and "secret" not in data,
                        "plugin : discord.yml livré désactivé, sans port, adresse ni mot de passe",
                        "plugin : discord.yml doit être livré avec actif: false, api.port: 0, adresses-autorisees: [],"
                        " carte.lien vide et sans secret")
            if name == "loupgarou.yml" and isinstance(data, dict):
                comp = data.get("compositions") or {}
                modes_ok = all(isinstance(comp.get(m), dict) and sorted(int(k) for k in comp[m]) == list(range(4, 13))
                               for m in ("simple", "normal", "max"))
                r.check(modes_ok, "plugin : loupgarou.yml donne les compositions simple, normal et max de 4 à 12 joueurs",
                        "plugin : loupgarou.yml doit donner les compositions simple, normal et max de 4 à 12 joueurs")
                zone = (data.get("zone") or {}).get("rayon-par-defaut")
                r.check(zone == 500, "plugin : zone du Loup-Garou de 500 blocs par défaut",
                        f"plugin : loupgarou.yml zone.rayon-par-defaut doit valoir 500 (trouvé : {zone})")
        except ImportError:
            r.ok(f"plugin : PyYAML absent, syntaxe de {name} non vérifiée")

    # ── mise à jour automatique (2.13.2) : dist/maj/ correspond au jar du pack, et config.yml lit la bonne adresse ──
    cfg_livre = ROOT / "plugin" / "src" / "main" / "resources" / "config.yml"
    if cfg_livre.exists():
        r.check('/dist/maj/derniere.json"' in cfg_livre.read_text(encoding="utf-8"),
                "plugin : config.yml lit le manifeste de la mise à jour automatique (dist/maj/derniere.json)",
                "plugin : config.yml doit donner maj.url vers dist/maj/derniere.json")
    maj_dir = ROOT / "dist" / "maj"
    if (maj_dir / "derniere.json").exists():
        import importlib.util
        spec = importlib.util.spec_from_file_location("build_maj", ROOT / "scripts" / "build-maj.py")
        bm = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(bm)
        try:
            m = bm.verifier_dossier(maj_dir, ROOT / "dist" / "leqg-server-pack.zip")
            r.ok(f"dist/maj : LEQG {m['version']}, même jar que le pack serveur")
        except bm.Erreur as e:
            r.error(f"dist/maj : {e}")

    # ── documentation ──
    if doc_path.exists():
        doc = doc_path.read_text(encoding="utf-8")
        r.check(env_image is not None and env_image in doc, "doc : même image que leqg.env",
                f"doc : l'image {env_image} n'est pas citée dans {doc_path.name}")
        r.check("24454" in doc and "25565" in doc, "doc : ports 25565 et 24454 cités", "doc : ports manquants")
    else:
        r.error(f"{doc_path.relative_to(ROOT)} manquant")

    for msg in r.oks:
        print(f"  ✔ {msg}")
    for msg in r.errors:
        print(f"  ✘ {msg}")
    n = len(r.errors)
    print(f"{'✔ Configuration cohérente' if not n else f'✘ {n} problème' + ('s' if n > 1 else '')}"
          f" ({len(r.oks)} contrôles OK)")
    return 1 if r.errors else 0


if __name__ == "__main__":
    sys.exit(main())
