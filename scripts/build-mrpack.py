#!/usr/bin/env python3
"""Fabrique le pack joueur LEQG au format Modrinth (.mrpack) : dist/LEQG-client.mrpack

Le pack installe Minecraft + Fabric Loader + les mods listés dans client/modpack.json
(aujourd'hui : Simple Voice Chat). Il s'importe dans Modrinth App ou Prism Launcher.

Usage :
  python3 scripts/build-mrpack.py                    construit puis vérifie dist/LEQG-client.mrpack
  python3 scripts/build-mrpack.py --verify-only F    vérifie un .mrpack existant (rien n'est écrit)
  python3 scripts/build-mrpack.py --no-download      ne télécharge pas les mods pour vérifier les empreintes

Sources consultées (réseau nécessaire) :
  • https://meta.fabricmc.net/v2/versions/loader/<mc>  (dernière version STABLE du Fabric Loader)
  • https://api.modrinth.com/v2/project/<projet>/version  (fichier, taille, SHA-1, SHA-512)
Format : https://support.modrinth.com/en/articles/8802351-modrinth-modpack-format-mrpack
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import struct
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
USER_AGENT = "mrpack-builder/1.0 (python-urllib)"
MODRINTH_API = "https://api.modrinth.com/v2"
FABRIC_META = "https://meta.fabricmc.net/v2"
# Hôtes de téléchargement acceptés par Modrinth App pour un .mrpack (spécification du format).
ALLOWED_HOSTS = {"cdn.modrinth.com", "github.com", "raw.githubusercontent.com", "gitlab.com"}
ENV_VALUES = {"required", "optional", "unsupported"}
FIXED_DATE = (2026, 11, 27, 0, 0, 0)   # date fixe dans le zip = fichier reproductible


class PackError(Exception):
    """Erreur lisible (en français) qui arrête la construction."""


# ─── Réseau ──────────────────────────────────────────────────────────────────

def http_get(url: str, timeout: int = 60, tries: int = 3) -> bytes:
    last = None
    for attempt in range(1, tries + 1):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return resp.read()
        except urllib.error.HTTPError as e:
            if e.code == 404:
                raise PackError(f"introuvable (404) : {url}") from e
            last = e
        except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
            last = e
        time.sleep(2 * attempt)
    raise PackError(f"téléchargement impossible : {url} ({last})")


def get_json(url: str):
    return json.loads(http_get(url).decode("utf-8"))


# ─── Résolution des versions ─────────────────────────────────────────────────

def resolve_fabric_loader(minecraft: str, wanted: str) -> str:
    data = get_json(f"{FABRIC_META}/versions/loader/{urllib.parse.quote(minecraft)}")
    if not data:
        raise PackError(f"Fabric ne prend pas (encore) en charge Minecraft {minecraft}.")
    versions = [entry["loader"] for entry in data]
    if wanted in ("", "latest-stable", None):
        stable = [v["version"] for v in versions if v.get("stable")]
        if not stable:
            raise PackError(f"aucune version stable du Fabric Loader pour Minecraft {minecraft}.")
        return stable[0]                       # la liste est triée de la plus récente à la plus ancienne
    if wanted not in {v["version"] for v in versions}:
        raise PackError(f"Fabric Loader {wanted} n'existe pas pour Minecraft {minecraft}.")
    return wanted


def resolve_mod(mod: dict, minecraft: str) -> tuple[dict, dict]:
    """Retourne (entrée « files » du modrinth.index.json, informations pour le résumé)."""
    project, wanted = mod["project"], mod["version"]
    query = urllib.parse.urlencode({"loaders": json.dumps(["fabric"]),
                                    "game_versions": json.dumps([minecraft])})
    versions = get_json(f"{MODRINTH_API}/project/{urllib.parse.quote(project)}/version?{query}")
    match = [v for v in versions if wanted in (v["version_number"], v["id"])]
    if not match:
        known = ", ".join(v["version_number"] for v in versions[:8]) or "aucune"
        raise PackError(f"{project} {wanted} introuvable pour Fabric {minecraft} (versions : {known}).")
    version = match[0]
    files = [f for f in version["files"] if f.get("primary")] or version["files"]
    file = files[0]
    env = mod.get("env", {"client": "required", "server": "unsupported"})
    entry = {
        "path": f"mods/{file['filename']}",
        "hashes": {"sha1": file["hashes"]["sha1"], "sha512": file["hashes"]["sha512"]},
        "env": {"client": env["client"], "server": env["server"]},
        "downloads": [file["url"]],
        "fileSize": file["size"],
    }
    required = [d for d in version.get("dependencies", []) if d.get("dependency_type") == "required"]
    info = {"project": project, "version": version["version_number"], "type": version["version_type"],
            "required_deps": required}
    return entry, info


# ─── Fichier servers.dat (NBT non compressé) ─────────────────────────────────

def _nbt_string(value: str) -> bytes:
    raw = value.encode("utf-8")              # identique au « modified UTF-8 » pour ces caractères
    return struct.pack(">H", len(raw)) + raw


def servers_dat(name: str, address: str) -> bytes:
    entry = (b"\x08" + _nbt_string("name") + _nbt_string(name)
             + b"\x08" + _nbt_string("ip") + _nbt_string(address)
             + b"\x01" + _nbt_string("hidden") + b"\x00"
             + b"\x00")                                     # fin du compound du serveur
    servers = b"\x09" + _nbt_string("servers") + b"\x0a" + struct.pack(">i", 1) + entry
    return b"\x0a" + _nbt_string("") + servers + b"\x00"   # compound racine


# ─── Construction ────────────────────────────────────────────────────────────

def build(config_path: Path) -> tuple[dict, dict[str, bytes], list[dict]]:
    cfg = json.loads(config_path.read_text(encoding="utf-8"))
    minecraft = cfg["minecraft"]
    loader = resolve_fabric_loader(minecraft, cfg.get("fabric_loader", "latest-stable"))
    files, infos = [], []
    for mod in cfg.get("mods", []):
        entry, info = resolve_mod(mod, minecraft)
        files.append(entry)
        infos.append(info)
    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": cfg["versionId"],
        "name": cfg["name"],
        "summary": cfg.get("summary", ""),
        "files": sorted(files, key=lambda f: f["path"]),
        "dependencies": {"minecraft": minecraft, "fabric-loader": loader},
    }
    overrides: dict[str, bytes] = {}
    server = cfg.get("server") or {}
    if str(server.get("address", "")).strip():
        overrides["overrides/servers.dat"] = servers_dat(server.get("name") or cfg["name"],
                                                         server["address"].strip())
    return index, overrides, infos


def write_mrpack(index: dict, overrides: dict[str, bytes], out: Path) -> None:
    out.parent.mkdir(parents=True, exist_ok=True)
    content = {"modrinth.index.json": (json.dumps(index, ensure_ascii=False, indent=2) + "\n").encode("utf-8")}
    content.update(overrides)
    tmp = out.with_suffix(out.suffix + ".tmp")
    with zipfile.ZipFile(tmp, "w") as z:
        for name in sorted(content):
            info = zipfile.ZipInfo(name, date_time=FIXED_DATE)
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, content[name], compresslevel=9)
    tmp.replace(out)


# ─── Vérification ────────────────────────────────────────────────────────────

def verify(path: Path, download: bool = True) -> list[str]:
    """Vérifie un .mrpack. Retourne la liste des problèmes (vide = tout va bien)."""
    problems: list[str] = []
    try:
        z = zipfile.ZipFile(path)
    except zipfile.BadZipFile as e:
        return [f"le fichier n'est pas un zip valide : {e}"]
    with z:
        if z.testzip() is not None:
            problems.append("zip corrompu")
        try:
            index = json.loads(z.read("modrinth.index.json").decode("utf-8"))
        except KeyError:
            return problems + ["modrinth.index.json absent"]
        except (UnicodeDecodeError, json.JSONDecodeError) as e:
            return problems + [f"modrinth.index.json illisible : {e}"]
        for name in z.namelist():
            if name != "modrinth.index.json" and not name.startswith(("overrides/", "client-overrides/",
                                                                         "server-overrides/")):
                problems.append(f"fichier inattendu dans le pack : {name}")
    if index.get("formatVersion") != 1 or index.get("game") != "minecraft":
        problems.append("formatVersion doit valoir 1 et game « minecraft »")
    for key in ("versionId", "name"):
        if not index.get(key):
            problems.append(f"champ « {key} » manquant")
    deps = index.get("dependencies", {})
    if "minecraft" not in deps or not ({"fabric-loader", "quilt-loader", "forge", "neoforge"} & deps.keys()):
        problems.append("dependencies doit contenir minecraft et un chargeur de mods")
    unknown = set(deps) - {"minecraft", "fabric-loader", "quilt-loader", "forge", "neoforge"}
    if unknown:
        problems.append(f"dépendances inconnues : {sorted(unknown)}")
    if not index.get("files"):
        problems.append("aucun fichier dans « files »")
    for f in index.get("files", []):
        p = f.get("path", "")
        if not p or p.startswith(("/", "\\")) or ".." in Path(p).parts or ":" in p:
            problems.append(f"chemin dangereux ou vide : {p!r}")
        hashes = f.get("hashes", {})
        if len(hashes.get("sha1", "")) != 40 or len(hashes.get("sha512", "")) != 128:
            problems.append(f"{p} : empreintes sha1/sha512 manquantes ou invalides")
        env = f.get("env", {})
        if env and not (env.get("client") in ENV_VALUES and env.get("server") in ENV_VALUES):
            problems.append(f"{p} : champ env invalide {env}")
        urls = f.get("downloads", [])
        if not urls:
            problems.append(f"{p} : aucune adresse de téléchargement")
        for url in urls:
            u = urllib.parse.urlparse(url)
            if u.scheme != "https" or u.hostname not in ALLOWED_HOSTS:
                problems.append(f"{p} : adresse non autorisée par Modrinth App : {url}")
        if not isinstance(f.get("fileSize"), int) or f["fileSize"] <= 0:
            problems.append(f"{p} : fileSize invalide")
        if download and urls:
            try:
                data = http_get(urls[0], timeout=120)
            except PackError as e:
                problems.append(f"{p} : {e}")
                continue
            if len(data) != f.get("fileSize"):
                problems.append(f"{p} : taille {len(data)} ≠ fileSize {f.get('fileSize')}")
            if hashlib.sha1(data).hexdigest() != hashes.get("sha1"):
                problems.append(f"{p} : SHA-1 différent du fichier téléchargé")
            if hashlib.sha512(data).hexdigest() != hashes.get("sha512"):
                problems.append(f"{p} : SHA-512 différent du fichier téléchargé")
            if p.endswith(".jar"):
                problems += check_fabric_jar(p, data, index)
    return problems


def check_fabric_jar(path: str, data: bytes, index: dict) -> list[str]:
    """Le mod déclare-t-il des dépendances obligatoires absentes du pack (ex. Fabric API) ?"""
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as jar:
            meta = json.loads(jar.read("fabric.mod.json").decode("utf-8"))
    except (KeyError, zipfile.BadZipFile, json.JSONDecodeError, UnicodeDecodeError) as e:
        return [f"{path} : fabric.mod.json illisible ({e})"]
    provided = {"fabricloader", "minecraft", "java"}
    missing = [dep for dep in meta.get("depends", {}) if dep not in provided]
    if missing:
        return [f"{path} : dépend de {missing}, absent(s) du pack"]
    mc_req = meta.get("depends", {}).get("minecraft", "*")
    print(f"   {path} : mod « {meta.get('id')} » {meta.get('version')}, dépend de "
          f"{sorted(meta.get('depends', {}))} (minecraft {mc_req}) — OK")
    return []


# ─── Programme principal ─────────────────────────────────────────────────────

def main() -> int:
    ap = argparse.ArgumentParser(description="Fabrique / vérifie le pack joueur LEQG (.mrpack).")
    ap.add_argument("--config", type=Path, default=ROOT / "client" / "modpack.json")
    ap.add_argument("--output", type=Path, default=ROOT / "dist" / "LEQG-client.mrpack")
    ap.add_argument("--verify-only", type=Path, metavar="FICHIER")
    ap.add_argument("--no-download", action="store_true",
                    help="ne pas télécharger les mods pour comparer les empreintes")
    args = ap.parse_args()
    try:
        if args.verify_only:
            target = args.verify_only
        else:
            index, overrides, infos = build(args.config)
            write_mrpack(index, overrides, args.output)
            target = args.output
            deps = index["dependencies"]
            print(f"▶ {index['name']} {index['versionId']} : Minecraft {deps['minecraft']}, "
                  f"Fabric Loader {deps['fabric-loader']}")
            for info in infos:
                note = " (version bêta sur Modrinth)" if info["type"] != "release" else ""
                print(f"   + {info['project']} {info['version']}{note}")
                for d in info["required_deps"]:
                    print(f"   ! dépendance obligatoire déclarée sur Modrinth : {d}")
            for name in overrides:
                print(f"   + {name}")
        problems = verify(target, download=not args.no_download)
    except PackError as e:
        print(f"ERREUR : {e}", file=sys.stderr)
        return 1
    if problems:
        print(f"✘ {target} : {len(problems)} problème(s) :", file=sys.stderr)
        for p in problems:
            print(f"   - {p}", file=sys.stderr)
        return 1
    sha1 = hashlib.sha1(target.read_bytes()).hexdigest()
    print(f"✔ {target} vérifié ({target.stat().st_size} octets, SHA-1 {sha1})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
