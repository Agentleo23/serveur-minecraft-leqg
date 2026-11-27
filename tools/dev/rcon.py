#!/usr/bin/env python3
"""Minimal RCON client: rcon.py [--host H] [--port P] [--password PW] cmd1 [cmd2 ...]"""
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
ap.add_argument('--password', default='test'); ap.add_argument('cmds', nargs='+'); a = ap.parse_args()
s = socket.create_connection((a.host, a.port), timeout=20); s.sendall(pkt(1, 3, a.password)); recv(s)
for k, c in enumerate(a.cmds, start=2):
    s.sendall(pkt(k, 2, c)); _, _, body = recv(s)
    body = re.sub(r'§.', '', body)
    print(f'> {c}\n{body}')
