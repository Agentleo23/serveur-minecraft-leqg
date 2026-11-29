// Client Simple Voice Chat MINIMAL pour les bots de test (banc local LEQG) — protocole SVC 2.6.x.
// Il permet à un bot mineflayer de se connecter au vocal, d'envoyer des paquets micro (Opus) et
// d'enregistrer les paquets son reçus : de quoi tester le routage réel (radio, écoute, mute).
//
// Protocole (lu dans le code de voicechat-bukkit 2.6.27) :
//  - messages de plugin : « voicechat:request_secret » (int version de compatibilité) →
//    « voicechat:secret » (secret 16 o, port, UUID, codec, mtu, distance, keepalive, groupes, hôte, enregistrement)
//  - UDP : client→serveur = [0xFF][UUID][VarInt n][chiffré], serveur→client = [0xFF][VarInt n][chiffré]
//    chiffré = AES-128-GCM (clé = secret) : IV 12 o + données + tag 16 o ; en clair = [type][paquet]
//  - types : 1 micro, 2 son joueur, 3 son de groupe (statique), 4 son localisé, 5 auth, 6 auth ok,
//    7 ping, 8 keepalive, 9 vérif. connexion, 10 vérif. ok
const dgram = require('dgram');
const crypto = require('crypto');

const COMPATIBILITY_VERSION = 20; // Voicechat.COMPATIBILITY_VERSION de SVC 2.6.27

function varint(n) {
  const out = [];
  do { let b = n & 0x7f; n >>>= 7; if (n) b |= 0x80; out.push(b); } while (n);
  return Buffer.from(out);
}
function readVarint(buf, off) {
  let n = 0; let shift = 0; let b;
  do { b = buf[off++]; n |= (b & 0x7f) << shift; shift += 7; } while (b & 0x80);
  return [n, off];
}
function uuidToBytes(s) { return Buffer.from(s.replace(/-/g, ''), 'hex'); }
function bytesToUuid(b) {
  const h = b.toString('hex');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}
/** Équivalent de java.util.UUID.nameUUIDFromBytes(texte UTF-8). */
function nameUuid(text) {
  const md5 = crypto.createHash('md5').update(Buffer.from(text, 'utf8')).digest();
  md5[6] = (md5[6] & 0x0f) | 0x30;
  md5[8] = (md5[8] & 0x3f) | 0x80;
  return bytesToUuid(md5);
}

class SvcClient {
  constructor(bot, opts = {}) {
    this.bot = bot;
    this.host = opts.host || '127.0.0.1';
    this.log = opts.log || (() => {});
    this.sounds = []; // paquets son reçus
    this.connected = false;
    this.listeners = [];
  }

  /** Poignée de main complète : secret par message de plugin, puis authentification UDP. */
  connect(timeoutMs = 10000) {
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('délai dépassé (secret / connexion vocale)')), timeoutMs);
      const client = this.bot._client;
      client.on('custom_payload', (p) => {
        if (p.channel !== 'voicechat:secret') return;
        try {
          this._onSecret(p.data);
          this._startUdp(() => { clearTimeout(timer); resolve(this); });
        } catch (e) { clearTimeout(timer); reject(e); }
      });
      const channels = ['voicechat:secret', 'voicechat:player_state', 'voicechat:player_states', 'voicechat:add_group',
        'voicechat:remove_group', 'voicechat:joined_group', 'voicechat:add_category', 'voicechat:remove_category',
        'voicechat:remove_player_state'];
      client.write('custom_payload', { channel: 'minecraft:register', data: Buffer.from(channels.join('\0'), 'utf8') });
      const req = Buffer.alloc(4); req.writeInt32BE(COMPATIBILITY_VERSION);
      setTimeout(() => client.write('custom_payload', { channel: 'voicechat:request_secret', data: req }), 300);
    });
  }

  _onSecret(d) {
    let o = 0;
    this.secret = d.subarray(o, o + 16); o += 16;
    this.port = d.readInt32BE(o); o += 4;
    this.uuid = bytesToUuid(d.subarray(o, o + 16)); o += 16;
    this.codec = d.readInt8(o); o += 1;
    this.mtu = d.readInt32BE(o); o += 4;
    this.distance = d.readDoubleBE(o); o += 8;
    this.keepAlive = d.readInt32BE(o); o += 4;
    this.log(`secret reçu : port ${this.port}, uuid ${this.uuid}, distance ${this.distance}`);
  }

  _encrypt(plain) {
    const iv = crypto.randomBytes(12);
    const c = crypto.createCipheriv('aes-128-gcm', this.secret, iv);
    const body = Buffer.concat([c.update(plain), c.final()]);
    return Buffer.concat([iv, body, c.getAuthTag()]);
  }

  _decrypt(enc) {
    const iv = enc.subarray(0, 12);
    const tag = enc.subarray(enc.length - 16);
    const d = crypto.createDecipheriv('aes-128-gcm', this.secret, iv);
    d.setAuthTag(tag);
    return Buffer.concat([d.update(enc.subarray(12, enc.length - 16)), d.final()]);
  }

  _send(plain) {
    const enc = this._encrypt(plain);
    const msg = Buffer.concat([Buffer.from([0xff]), uuidToBytes(this.uuid), varint(enc.length), enc]);
    this.sock.send(msg, this.port, this.host);
  }

  _startUdp(onConnected) {
    this.sock = dgram.createSocket('udp4');
    this.sock.on('message', (msg) => {
      try {
        if (msg[0] !== 0xff) return;
        const [len, off] = readVarint(msg, 1);
        const plain = this._decrypt(msg.subarray(off, off + len));
        this._onPacket(plain, onConnected);
      } catch (e) { this.log('paquet illisible : ' + e.message); }
    });
    this.sock.bind(0, () => {
      this._send(Buffer.concat([Buffer.from([5]), uuidToBytes(this.uuid), this.secret])); // auth
    });
  }

  _onPacket(p, onConnected) {
    const type = p[0];
    if (type === 6) { // auth ok → vérification de la connexion
      this._send(Buffer.from([9]));
    } else if (type === 10) {
      if (!this.connected) { this.connected = true; this.log('connecté au vocal'); onConnected(); }
    } else if (type === 8) {
      this._send(Buffer.from([8])); // keepalive
    } else if (type === 2 || type === 3 || type === 4) {
      let o = 1;
      const channelId = bytesToUuid(p.subarray(o, o + 16)); o += 16;
      const sender = bytesToUuid(p.subarray(o, o + 16)); o += 16;
      if (type === 4) o += 24; // position (3 doubles) des sons localisés
      const [n, o2] = readVarint(p, o); o = o2;
      const data = Buffer.from(p.subarray(o, o + n)); o += n;
      const seq = Number(p.readBigInt64BE(o)); o += 8;
      let category = null;
      let distance = null; // son de joueur : la portée annoncée par le serveur (voix ou chuchotement), en blocs
      if (type === 2) { distance = p.readFloatBE(o); o += 4; }
      const flags = p[o]; o += 1;
      if (flags & 2) { const [cl, o3] = readVarint(p, o); category = p.subarray(o3, o3 + cl).toString('utf8'); }
      const s = { type, channelId, sender, data, seq, category, distance, whispering: (flags & 1) === 1, at: Date.now() };
      this.sounds.push(s);
      this.listeners.forEach((l) => l(s));
    }
  }

  /** Envoie un paquet micro (données Opus, vide = fin de phrase). */
  sendMic(opus, sequence, whispering = false) {
    const seq = Buffer.alloc(8); seq.writeBigInt64BE(BigInt(sequence));
    this._send(Buffer.concat([Buffer.from([1]), varint(opus.length), opus, seq, Buffer.from([whispering ? 1 : 0])]));
  }

  onSound(cb) { this.listeners.push(cb); }

  close() { try { this.sock && this.sock.close(); } catch (e) { /* déjà fermé */ } }
}

module.exports = { SvcClient, nameUuid };
