#!/usr/bin/env python3
"""Interroge un serveur Minecraft comme le fait la liste des serveurs du jeu (« Server List Ping »).

Usage : python3 scripts/ping-server.py <adresse> [port]      (port par défaut : 25565)
Exemple : python3 scripts/ping-server.py 203.0.113.42

Affiche la version, le nombre de joueurs, le message (MOTD) et si l'icône est présente.
Pratique pour vérifier depuis chez soi que le serveur répond (pare-feu, IP publique...).
Code de sortie : 0 si le serveur répond, 1 sinon.
"""
import json
import socket
import struct
import sys


def varint(n: int) -> bytes:
    out = b""
    n &= 0xFFFFFFFF
    while True:
        b = n & 0x7F
        n >>= 7
        out += bytes([b | (0x80 if n else 0)])
        if not n:
            return out


def read_varint(sock) -> int:
    n = shift = 0
    while True:
        b = sock.recv(1)
        if not b:
            raise ConnectionError("connexion fermée")
        n |= (b[0] & 0x7F) << shift
        if not b[0] & 0x80:
            return n
        shift += 7


def recv_exact(sock, size: int) -> bytes:
    data = b""
    while len(data) < size:
        chunk = sock.recv(size - len(data))
        if not chunk:
            raise ConnectionError("connexion fermée")
        data += chunk
    return data


def flatten(component) -> str:
    """Texte brut d'un composant de chat JSON (pour l'affichage du MOTD)."""
    if isinstance(component, str):
        return component
    if isinstance(component, list):
        return "".join(flatten(c) for c in component)
    if isinstance(component, dict):
        return component.get("text", "") + "".join(flatten(c) for c in component.get("extra", []))
    return ""


def ping(host: str, port: int, timeout: float = 8.0) -> dict:
    with socket.create_connection((host, port), timeout=timeout) as s:
        host_b = host.encode("utf-8")
        handshake = varint(0) + varint(-1) + varint(len(host_b)) + host_b + struct.pack(">H", port) + varint(1)
        s.sendall(varint(len(handshake)) + handshake)
        s.sendall(varint(1) + varint(0))           # requête de statut
        read_varint(s)                              # longueur du paquet
        if read_varint(s) != 0:
            raise ConnectionError("réponse inattendue")
        size = read_varint(s)
        return json.loads(recv_exact(s, size).decode("utf-8"))


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    host = sys.argv[1]
    port = int(sys.argv[2]) if len(sys.argv) > 2 else 25565
    try:
        st = ping(host, port)
    except OSError as e:
        print(f"✘ Pas de réponse de {host}:{port} ({e}). Serveur éteint, mauvaise adresse ou port fermé ?")
        return 1
    players = st.get("players", {})
    print(f"✔ {host}:{port} répond")
    print(f"  Version  : {st.get('version', {}).get('name', '?')}")
    print(f"  Joueurs  : {players.get('online', '?')}/{players.get('max', '?')}")
    print("  Message  : " + flatten(st.get("description", "")).replace("\n", "\n             "))
    print(f"  Icône    : {'oui' if str(st.get('favicon', '')).startswith('data:image/png') else 'non'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
