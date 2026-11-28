#!/usr/bin/env python3
"""Minimal RCON client: rcon.py [--host H] [--port P] [--password PW] [--raw] cmd1 [cmd2 ...]

Par défaut, les codes de couleur « § » sont retirés de l'affichage. --raw montre la réponse EXACTE du serveur
(ce que voit un vrai client RCON comme rcon-cli) : utile pour vérifier que les réponses console sont lisibles.
Code de sortie : 0 = commandes envoyées, 1 = serveur injoignable, 2 = mot de passe RCON refusé."""
import socket, struct, sys, argparse, re
def pkt(i, t, body): 
    b = body.encode('utf-8') + b'\x00\x00'
    return struct.pack('<iii', len(b) + 8, i, t) + b
def recv(s):
    hdr = b''
    while len(hdr) < 4:
        c = s.recv(4 - len(hdr)); 
        if not c: raise EOFError
        hdr += c
    (n,) = struct.unpack('<i', hdr); data = b''
    while len(data) < n:
        c = s.recv(n - len(data))
        if not c: raise EOFError
        data += c
    i, t = struct.unpack('<ii', data[:8]); return i, t, data[8:-2].decode('utf-8', 'replace')
ap = argparse.ArgumentParser(); ap.add_argument('--host', default='127.0.0.1'); ap.add_argument('--port', type=int, default=25575)
ap.add_argument('--password', default='test'); ap.add_argument('--raw', action='store_true')
ap.add_argument('cmds', nargs='+'); a = ap.parse_args()
try:
    s = socket.create_connection((a.host, a.port), timeout=20)
except OSError as e:
    sys.exit(f'serveur RCON injoignable ({a.host}:{a.port}) : {e}')
try:
    s.sendall(pkt(1, 3, a.password))
    auth = recv(s)
except (EOFError, OSError) as e:   # port ouvert mais serveur pas encore prêt (conteneur qui démarre…)
    sys.exit(f'serveur RCON injoignable ({a.host}:{a.port}) : connexion fermée pendant l\'authentification ({e!r})')
# Réponse à l'authentification : l'identifiant -1 veut dire « refusé » (le serveur garde pourtant la connexion
# ouverte et répondrait ensuite par des réponses vides : il faut s'arrêter là).
if auth[0] == -1:
    print(f'mot de passe RCON refusé ({a.host}:{a.port})', file=sys.stderr)
    sys.exit(2)
for k, c in enumerate(a.cmds, start=2):
    # Une longue réponse (ex. « leqg diag ») arrive en plusieurs paquets de 4096 octets : tant qu'un paquet est
    # plein, on attend la suite (0,5 s au plus). NB : le serveur ferme la connexion si deux paquets lui arrivent
    # collés, d'où un seul paquet envoyé par commande.
    s.sendall(pkt(k, 2, c))
    _, _, first = recv(s)
    parts = [first]
    while len(parts[-1].encode('utf-8')) >= 4096:
        s.settimeout(0.5)
        try:
            i, _, more = recv(s)
        except (socket.timeout, TimeoutError):
            break
        finally:
            s.settimeout(20)
        if i == k:
            parts.append(more)
    body = ''.join(parts)
    if not a.raw:
        body = re.sub(r'§.', '', body)
    print(f'> {c}\n{body}')
