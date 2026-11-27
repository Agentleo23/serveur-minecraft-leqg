// Client RCON minimal (Node) pour les scénarios de test : const r = await rcon(25715, 'test'); await r.cmd('list');
// Attention : une réponse de plus de 4096 octets arrive en plusieurs paquets ; seul le premier est lu.
const net = require('net');

function rcon(port, password, host = '127.0.0.1') {
  return new Promise((resolve, reject) => {
    const sock = net.createConnection({ host, port });
    let buf = Buffer.alloc(0);
    let id = 0;
    const pending = new Map();
    const send = (type, body) => {
      const b = Buffer.from(body, 'utf8');
      const len = 10 + b.length;
      const pkt = Buffer.alloc(4 + len);
      pkt.writeInt32LE(len, 0);
      pkt.writeInt32LE(++id, 4);
      pkt.writeInt32LE(type, 8);
      b.copy(pkt, 12);
      pkt.writeInt16LE(0, 12 + b.length);
      sock.write(pkt);
      return id;
    };
    sock.on('data', (d) => {
      buf = Buffer.concat([buf, d]);
      while (buf.length >= 4) {
        const len = buf.readInt32LE(0);
        if (buf.length < 4 + len) break;
        const rid = buf.readInt32LE(4);
        const body = buf.slice(12, 4 + len - 2).toString('utf8');
        buf = buf.slice(4 + len);
        const cb = pending.get(rid);
        if (cb) { pending.delete(rid); cb(body); }
      }
    });
    sock.on('connect', () => {
      const aid = send(3, password);
      pending.set(aid, () => resolve({
        cmd: (c) => new Promise((r) => { const cid = send(2, c); pending.set(cid, (body) => r(body.replace(/§./g, ''))); }),
        close: () => sock.end(),
      }));
    });
    sock.on('error', reject);
  });
}

module.exports = { rcon };
