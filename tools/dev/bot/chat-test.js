// Test en jeu du module chat de LEQG : proximité, global (! et /g), « personne ne t'entend », /ecoute
// (tout / cible / off, indicateur), filtre d'insultes, /mute /unmute (+ fin automatique), /msg et /teammsg
// copiés aux admins en écoute, transparence et messages de connexion, changement de rayon via /leqg reload.
//
// Usage : NODE_PATH=<...>/node_modules node tools/dev/bot/chat-test.js <port> <port-rcon> <dossier-serveur> [redemarrage]
// (serveur lancé avec tools/dev/start-test-server.sh ; protocole 1.20.4 obligatoire, cf. docs/dev/TESTING.md)
// Variable VERBOSE=1 : affiche tous les messages reçus par les bots.
// Persistance du mute : après la phase principale, « rcon.py mute Proche2 test-redemarrage », redémarrer le
// serveur (stop-test-server.sh puis start-test-server.sh sans --fresh), puis relancer avec « redemarrage ».
const mineflayer = require('mineflayer');
const net = require('net');
const fs = require('fs');
const path = require('path');

const PORT = parseInt(process.argv[2] || '25614');
const RCON_PORT = parseInt(process.argv[3] || '25714');
const SERVER_DIR = process.argv[4] || '.';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// ───────────────────────────── RCON minimal ─────────────────────────────
function rconConnect(port, password = 'test') {
  return new Promise((resolve, reject) => {
    const sock = net.connect(port, '127.0.0.1');
    let buf = Buffer.alloc(0);
    let nextId = 10;
    const pending = new Map();
    sock.on('data', (d) => {
      buf = Buffer.concat([buf, d]);
      while (buf.length >= 4) {
        const len = buf.readInt32LE(0);
        if (buf.length < 4 + len) break;
        const id = buf.readInt32LE(4);
        const body = buf.slice(12, 4 + len - 2).toString('utf8');
        buf = buf.slice(4 + len);
        const p = pending.get(id);
        if (p) { pending.delete(id); p(body); }
      }
    });
    const send = (type, body) => {
      const id = ++nextId;
      const b = Buffer.from(body, 'utf8');
      const pkt = Buffer.alloc(14 + b.length);
      pkt.writeInt32LE(10 + b.length, 0);
      pkt.writeInt32LE(id, 4);
      pkt.writeInt32LE(type, 8);
      b.copy(pkt, 12);
      pkt.writeInt16LE(0, 12 + b.length);
      sock.write(pkt);
      return new Promise((r) => pending.set(id, r));
    };
    sock.on('connect', async () => {
      await send(3, password);
      resolve({
        cmd: async (c) => { const out = (await send(2, c)).replace(/§./g, ''); if (process.env.VERBOSE) console.log(`  [rcon] ${c} → ${out}`); return out; },
        close: () => sock.end(),
      });
    });
    sock.on('error', reject);
  });
}

// ───────────────────────────── Bots ─────────────────────────────
const bots = {};
function makeBot(name) {
  return new Promise((resolve) => {
    const bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: '1.20.4', auth: 'offline' });
    bot.log = [];
    const record = (kind, text) => {
      bot.log.push({ t: Date.now(), kind, text });
      if (process.env.VERBOSE) console.log(`  [${name}|${kind}] ${text}`);
    };
    bot.on('message', (msg, position) => {
      // message de joueur : notre rendu (« [Proche] … ») est dans le contenu non signé
      const text = (msg.unsigned || msg).toString();
      record(position === 'game_info' ? 'actionbar' : position, text);
    });
    // Paper envoie la barre d'action avec un paquet dédié, que mineflayer ne relaie pas
    bot._client.on('action_bar', (data) => {
      try {
        const ChatMessage = require('prismarine-chat')(bot.registry);
        const raw = data.text;
        const msg = typeof raw === 'string' ? ChatMessage.fromNotch(raw) : ChatMessage.fromNotch(JSON.stringify(simplifyNbt(raw)));
        record('actionbar', msg.toString());
      } catch (e) {
        record('actionbar', JSON.stringify(data.text));
      }
    });
    bot.on('kicked', (r) => console.log(`KICKED ${name} ${JSON.stringify(r)}`));
    bot.on('error', (e) => console.log(`ERROR ${name} ${e.message}`));
    bot.once('spawn', () => { bots[name] = bot; resolve(bot); });
  });
}

// NBT (1.20.3+) → objet JSON de composant texte
function simplifyNbt(n) {
  if (n == null || typeof n !== 'object') return n;
  if ('type' in n && 'value' in n) {
    switch (n.type) {
      case 'compound': { const o = {}; for (const k of Object.keys(n.value)) o[k] = simplifyNbt(n.value[k]); return o; }
      case 'list': return (n.value.value || []).map((v) => simplifyNbt({ type: n.value.type, value: v }));
      default: return n.value;
    }
  }
  if (Array.isArray(n)) return n.map(simplifyNbt);
  const o = {}; for (const k of Object.keys(n)) o[k] = simplifyNbt(n[k]); return o;
}

// ───────────────────────────── Vérifications ─────────────────────────────
const results = [];
function check(name, cond, detail = '') {
  results.push({ name, ok: !!cond });
  console.log(`${cond ? 'PASS' : 'FAIL'}  ${name}${detail ? '  — ' + detail : ''}`);
}
// Les émojis hors du plan de base (👂 🎧 🔇…) arrivent abîmés chez mineflayer : prismarine-nbt décode mal
// l'UTF-8 « modifié » de Java (un vrai client Java les affiche correctement). On les remplace par ◆ des
// deux côtés de la comparaison.
const E = (s) => s.replace(/[\u{10000}-\u{10FFFF}]/gu, '◆').replace(/�+/g, '◆');
const has = (bot, pattern, since, kind) => bot.log.some((e) => e.t >= since && (!kind || e.kind === kind)
  && (pattern instanceof RegExp ? pattern.test(E(e.text)) : E(e.text).includes(E(pattern))));
const lines = (bot, since) => bot.log.filter((e) => e.t >= since && e.kind !== 'actionbar').map((e) => e.text);
async function say(name, text, wait = 900) { const t = Date.now(); bots[name].chat(text); await sleep(wait); return t; }

function serverLog() {
  try { return fs.readFileSync(path.join(SERVER_DIR, 'server.log'), 'utf8'); } catch (e) { return ''; }
}

// Phase 2 (après un redémarrage du serveur, cf. en-tête) : le mute permanent posé avant l'arrêt est conservé.
async function afterRestart(rcon) {
  const t0 = Date.now();
  await makeBot('Proche1');
  await makeBot('Proche2');
  await sleep(4000);
  check('redémarrage : mute conservé et rappelé à la connexion',
    has(bots.Proche2, 'Tu es muet (chat et vocal) — jusqu’à nouvel ordre. Raison : test-redemarrage', t0), lines(bots.Proche2, t0).join(' / '));
  let t = await say('Proche2', 'suis-je toujours muet ?', 1200);
  check('redémarrage : toujours muet', !has(bots.Proche1, 'toujours muet', t));
  const un = await rcon.cmd('unmute Proche2');
  t = await say('Proche2', 'libéré !', 1200);
  check('redémarrage : unmute puis parole rendue', has(bots.Proche1, '[Proche] Proche2 » libéré !', t), un);
}

async function main(rcon) {
  await rcon.cmd('time set day');
  await rcon.cmd('gamerule doDaylightCycle false');
  await rcon.cmd('gamerule doMobSpawning false');
  await rcon.cmd('weather clear');
  await rcon.cmd('deop Admin'); // état propre si le test est relancé
  await rcon.cmd('unmute Proche2');
  await rcon.cmd('unmute Loin');

  // ── Connexions : transparence + messages d'arrivée ──
  const t0 = Date.now();
  await makeBot('Proche1');
  await sleep(1500);
  const tJoin2 = Date.now();
  await makeBot('Proche2');
  await makeBot('Loin');
  await makeBot('Admin');
  await sleep(3500);
  for (const n of ['Proche1', 'Proche2', 'Loin', 'Admin']) {
    check(`transparence reçue par ${n}`, has(bots[n], 'Le vocal n’est jamais enregistré', t0) && has(bots[n], 'Commence par !', t0),
      lines(bots[n], t0).filter((l) => l.includes('🎙') || l.includes('💬')).join(' / '));
  }
  check('message d\'arrivée de Proche2 vu par Proche1',
    has(bots.Proche1, /(ouvre les yeux au Sanctuaire : Proche2|Proche2 émerge de la Brume)/, tJoin2), lines(bots.Proche1, tJoin2).slice(0, 3).join(' / '));
  check('message vanilla « a rejoint la partie » remplacé', !has(bots.Proche1, /joined the game|a rejoint/, tJoin2));

  // ── Placement : deux proches au spawn, deux loin (créatif pour éviter les chutes) ──
  await rcon.cmd('op Admin');
  await rcon.cmd('gamemode creative Loin');
  await rcon.cmd('gamemode creative Admin');
  await rcon.cmd('tp Loin 600 120 -104');
  await rcon.cmd('tp Admin -400 120 -104');
  await sleep(3000);
  const p1 = bots.Proche1.entity.position, p2 = bots.Proche2.entity.position;
  check('Proche1 et Proche2 à moins de 48 blocs', p1.distanceTo(p2) < 48, `distance ${p1.distanceTo(p2).toFixed(1)}`);
  check('Loin et Admin à plus de 48 blocs', p1.distanceTo(bots.Loin.entity.position) > 100 && p1.distanceTo(bots.Admin.entity.position) > 100);

  // ── Chat de proximité ──
  let t = await say('Proche1', 'bonjour les proches');
  check('proche : Proche2 reçoit [Proche]', has(bots.Proche2, '[Proche] Proche1 » bonjour les proches', t), lines(bots.Proche2, t).join(' / '));
  check('proche : l\'auteur voit son message', has(bots.Proche1, '[Proche] Proche1 » bonjour les proches', t));
  check('proche : Loin ne reçoit rien', !has(bots.Loin, 'bonjour les proches', t));
  check('proche : Admin (sans écoute) ne reçoit rien', !has(bots.Admin, 'bonjour les proches', t));
  check('proche : console « [Proche → 1] »', serverLog().includes('[Proche → 1] Proche1 » bonjour les proches'));
  check('proche : pas de rappel « personne » quand quelqu\'un entend', !has(bots.Proche1, 'Personne ne t’entend', t));

  t = await say('Loin', 'y a quelqu\'un ?', 1200);
  check('seul : rappel « Personne ne t’entend… »', has(bots.Loin, 'Personne ne t’entend', t), lines(bots.Loin, t).join(' / '));
  check('seul : personne d\'autre ne reçoit', !['Proche1', 'Proche2', 'Admin'].some((n) => has(bots[n], 'y a quelqu', t)));
  t = await say('Loin', 'toujours seul', 1200);
  check('seul : pas de 2e rappel avant 20 s', !has(bots.Loin, 'Personne ne t’entend', t));

  t = await say('Proche1', '<red>rouge</red> <click:run_command:/op Proche1>clic</click>');
  check('MiniMessage des joueurs non interprété', has(bots.Proche2, '<red>rouge</red> <click:run_command:/op Proche1>clic</click>', t));

  // ── Global ──
  t = await say('Loin', '!salut tout le monde', 1200);
  for (const n of ['Proche1', 'Proche2', 'Admin', 'Loin']) {
    check(`global (!) reçu par ${n}`, has(bots[n], '[Global] Loin » salut tout le monde', t));
  }
  check('global : pas de rappel « personne »', !has(bots.Loin, 'Personne ne t’entend', t));
  t = await say('Proche2', '/g coucou du serveur', 1200);
  check('/g reçu par Loin et Admin', has(bots.Loin, '[Global] Proche2 » coucou du serveur', t) && has(bots.Admin, '[Global] Proche2 » coucou du serveur', t));
  t = await say('Proche2', '/crier ALERTE CREEPER', 1200);
  check('/crier (alias) reçu par Loin', has(bots.Loin, '[Global] Proche2 » ALERTE CREEPER', t));
  t = await say('Loin', '!', 1000);
  check('« ! » seul reste un message de proximité', has(bots.Loin, '[Proche] Loin » !', t) && !has(bots.Proche1, 'Loin » !', t));

  // ── Écoute : tout le serveur ──
  t = await say('Admin', '/ecoute', 1500);
  check('/ecoute : activée (tout le serveur)', has(bots.Admin, 'Écoute activée : tout le serveur', t), lines(bots.Admin, t).join(' / '));
  check('/ecoute : indicateur en barre d\'action', has(bots.Admin, '🎧 Écoute : tout le serveur', t, 'actionbar'),
    bots.Admin.log.filter((e) => e.t >= t && e.kind === 'actionbar').map((e) => e.text).slice(-1).join(''));
  t = await say('Proche1', 'secret entre nous');
  check('écoute : Admin reçoit 👂 [Écoute] avec distance', has(bots.Admin, /◆ \[Écoute\] \(\d+ m\) Proche1 » secret entre nous/, t), lines(bots.Admin, t).join(' / '));
  check('écoute : Loin ne reçoit toujours rien', !has(bots.Loin, 'secret entre nous', t));
  check('écoute : Proche2 le lit normalement', has(bots.Proche2, '[Proche] Proche1 » secret entre nous', t));
  check('écoute : console « +1 écoute »', serverLog().includes('[Proche → 1 +1 écoute] Proche1 » secret entre nous'));

  // ── Messages privés copiés ──
  t = await say('Proche1', '/msg Proche2 message privé test', 1200);
  check('/msg : Proche2 reçoit le message', has(bots.Proche2, 'message privé test', t), lines(bots.Proche2, t).join(' / '));
  check('/msg : copie 👂 [Privé] pour Admin', has(bots.Admin, '👂 [Privé] Proche1 → Proche2 » message privé test', t), lines(bots.Admin, t).join(' / '));
  check('/msg : Loin ne voit rien', !has(bots.Loin, 'message privé test', t));
  await rcon.cmd('team add bleus');
  await rcon.cmd('team join bleus Proche1');
  t = await say('Proche1', '/teammsg on attaque à l\'aube', 1200);
  check('/teammsg : copie 👂 [Équipe] pour Admin', has(bots.Admin, '👂 [Équipe] Proche1 » on attaque à l\'aube', t), lines(bots.Admin, t).join(' / '));
  check('/teammsg : Proche2 (autre équipe) ne voit rien', !has(bots.Proche2, 'on attaque', t));

  // ── Écoute ciblée ──
  t = await say('Admin', '/ecoute Proche2', 1200);
  check('/ecoute <joueur> : confirmation', has(bots.Admin, 'Écoute ciblée : Proche2', t), lines(bots.Admin, t).join(' / '));
  await sleep(1200);
  check('/ecoute <joueur> : indicateur ciblé', has(bots.Admin, '🎧 Écoute : Proche2', t, 'actionbar'));
  t = await say('Proche1', 'message de Proche1');
  check('cible : Admin ne reçoit pas les autres joueurs', !has(bots.Admin, 'message de Proche1', t));
  t = await say('Proche2', 'message de Proche2');
  check('cible : Admin reçoit la cible', has(bots.Admin, /◆ \[Écoute\] \(\d+ m\) Proche2 » message de Proche2/, t), lines(bots.Admin, t).join(' / '));
  t = await say('Admin', '/ecoute off', 1000);
  check('/ecoute off : confirmation', has(bots.Admin, 'Écoute désactivée', t));
  t = await say('Proche2', 'plus personne n\'écoute');
  check('après /ecoute off : Admin ne reçoit plus', !has(bots.Admin, 'plus personne', t));

  // ── Filtre d'insultes ──
  await say('Admin', '/ecoute', 800);
  t = await say('Proche1', 't\'es un connard', 1200);
  check('filtre : censuré pour Proche2', has(bots.Proche2, '[Proche] Proche1 » t\'es un ***', t), lines(bots.Proche2, t).join(' / '));
  check('filtre : alerte au modérateur avec l\'original', has(bots.Admin, /⚠ Filtre » Proche1 : « t'es un connard » \(connard\)/, t), lines(bots.Admin, t).join(' / '));
  check('filtre : journal console', serverLog().includes('[Filtre] Proche1 (proche, censuré) : t\'es un connard'));
  t = await say('Proche1', 'je suis contre ce conseil, ce bascon est confiant, un cône');
  check('filtre : « contre », « conseil », « bascon », « cône » intacts',
    has(bots.Proche2, '[Proche] Proche1 » je suis contre ce conseil, ce bascon est confiant, un cône', t), lines(bots.Proche2, t).join(' / '));
  t = await say('Proche1', 'C0NN4RD et f.d.p et fils de pute');
  check('filtre : leetspeak, séparateurs, expressions', has(bots.Proche2, '[Proche] Proche1 » *** et *** et ***', t), lines(bots.Proche2, t).join(' / '));
  check('filtre : pas d\'avalanche d\'alertes (1 alerte / 3 s par joueur)', !has(bots.Admin, '« C0NN4RD', t));
  check('filtre : mais la console note tout', serverLog().includes('[Filtre] Proche1 (proche, censuré) : C0NN4RD et f.d.p et fils de pute'));
  await sleep(3200);
  t = await say('Proche1', '/msg Proche2 sale connard', 1200);
  check('filtre /msg : censuré pour le destinataire', has(bots.Proche2, /sale \*\*\*/, t) && !has(bots.Proche2, 'connard', t), lines(bots.Proche2, t).join(' / '));
  check('filtre /msg : alerte modérateur', has(bots.Admin, /⚠ Filtre » Proche1 : « sale connard »/, t));
  t = await say('Proche1', '/me est un connard', 1200);
  check('filtre /me : censuré', has(bots.Loin, /Proche1 est un \*\*\*/, t), lines(bots.Loin, t).join(' / '));
  const filt = await rcon.cmd('leqg chat filtre Espèce de c o n n a r d');
  check('/leqg chat filtre (RCON)', filt.includes('Trouvé') && filt.includes('Espèce de ***'), filt.replace(/\n/g, ' | '));

  // ── Mute ──
  t = await say('Admin', '/mute Proche2 5 test du mute', 1200);
  check('/mute : Proche2 est prévenu', has(bots.Proche2, /Admin t’a rendu muet \(chat et vocal\) pour 5 min/, t), lines(bots.Proche2, t).join(' / '));
  check('/mute : confirmation au modérateur', has(bots.Admin, 'Proche2 est muet (chat et vocal) pour 5 min', t), lines(bots.Admin, t).join(' / '));
  t = await say('Proche2', 'est-ce que je parle ?', 1200);
  check('muet : Proche1 ne reçoit rien', !has(bots.Proche1, 'est-ce que je parle', t));
  check('muet : Admin en écoute ne reçoit rien', !has(bots.Admin, 'est-ce que je parle', t));
  check('muet : Proche2 voit « Tu es muet… encore 5 min… Raison »', has(bots.Proche2, /Tu es muet \(chat et vocal\) — encore 5 min\. Raison : test du mute/, t), lines(bots.Proche2, t).join(' / '));
  t = await say('Proche2', '!hello global', 1000);
  check('muet : pas de global (!)', !has(bots.Loin, 'hello global', t));
  t = await say('Proche2', '/g hello /g', 1000);
  check('muet : pas de /g', !has(bots.Loin, 'hello /g', t));
  t = await say('Proche2', '/msg Proche1 psst', 1000);
  check('muet : pas de /msg', !has(bots.Proche1, 'psst', t) && has(bots.Proche2, 'Tu es muet', t));
  const info = await rcon.cmd('leqg chat');
  check('/leqg chat : liste les muets et l\'écoute', /Proche2 — encore \d+ min/.test(info) && info.includes('Admin : tout le serveur'), info.replace(/\n/g, ' | '));
  t = Date.now();
  const un = await rcon.cmd('unmute Proche2');
  await sleep(1000);
  check('/unmute (console) : confirmation', un.includes('Proche2 peut de nouveau parler'), un);
  check('/unmute : Proche2 est prévenu', has(bots.Proche2, 'Tu peux de nouveau parler', t));
  t = await say('Proche2', 'me revoilà');
  check('après unmute : Proche1 reçoit', has(bots.Proche1, '[Proche] Proche2 » me revoilà', t));

  // fin automatique d'un mute (1 minute)
  const tMute = Date.now();
  const m1 = await rcon.cmd('mute Loin 1 flood');
  check('/mute (console) hors joueur cible : ok', m1.includes('Loin est muet'), m1);
  await sleep(800);
  check('/mute (console) : Loin prévenu « La console »', has(bots.Loin, 'La console t’a rendu muet (chat et vocal) pour 1 min', tMute), lines(bots.Loin, tMute).join(' / '));

  // ── Rayon modifié + /leqg reload ──
  const cfgPath = path.join(SERVER_DIR, 'plugins', 'LEQG', 'chat.yml');
  const original = fs.readFileSync(cfgPath, 'utf8');
  await rcon.cmd('gamemode creative Proche2');
  await rcon.cmd(`tp Proche2 ${(p1.x + 30).toFixed(1)} ${(p1.y + 0.5).toFixed(1)} ${p1.z.toFixed(1)}`);
  await sleep(1500);
  const d12 = bots.Proche1.entity.position.distanceTo(bots.Proche2.entity.position);
  t = await say('Proche1', 'à 30 blocs tu m\'entends ?');
  check(`rayon 48 : reçu à ${d12.toFixed(0)} blocs`, has(bots.Proche2, 'à 30 blocs tu m', t));
  fs.writeFileSync(cfgPath, original.replace(/\n  rayon: 48\n/, '\n  rayon: 20\n'));
  const rel = await rcon.cmd('leqg reload');
  t = await say('Proche1', 'et maintenant avec 20 blocs ?');
  check('rayon 20 après /leqg reload : plus reçu', !has(bots.Proche2, 'maintenant avec 20', t), rel);
  fs.writeFileSync(cfgPath, original);
  await rcon.cmd('leqg reload');
  t = await say('Proche1', 'retour à 48');
  check('rayon 48 restauré', has(bots.Proche2, 'retour à 48', t));

  // ── Diagnostic ──
  const diag = await rcon.cmd('leqg diag chat');
  check('/leqg diag chat sans erreur', diag.includes('Filtre :') && !diag.includes('✘'), diag.replace(/\n/g, ' | '));

  // ── Fin automatique du mute de Loin ──
  const remaining = 63000 - (Date.now() - tMute);
  if (remaining > 0) { console.log(`(attente de la fin du mute de Loin : ${Math.ceil(remaining / 1000)} s)`); await sleep(remaining); }
  check('fin automatique du mute annoncée', has(bots.Loin, 'Tu peux de nouveau parler', tMute), lines(bots.Loin, tMute).slice(-3).join(' / '));
  t = await say('Loin', '!je peux reparler', 1000);
  check('après expiration : Loin peut parler', has(bots.Proche1, '[Global] Loin » je peux reparler', t));

  // ── Déconnexion : message + écoute coupée ──
  t = Date.now();
  bots.Admin.quit();
  await sleep(1500);
  check('message de départ vu par Proche1', has(bots.Proche1, 'Admin s’efface dans la Brume', t), lines(bots.Proche1, t).join(' / '));
  await makeBot('Admin');
  await sleep(1500);
  check('retour : message d\'arrivée « émerge de la Brume »', has(bots.Proche1, 'Admin émerge de la Brume', t));
  const info2 = await rcon.cmd('leqg chat');
  check('écoute coupée à la déconnexion', info2.includes('En écoute : personne'), info2.replace(/\n/g, ' | '));

  // ── Permissions : un joueur normal n'a ni /ecoute ni /mute ──
  t = await say('Proche1', '/ecoute', 1000);
  check('/ecoute refusée sans permission', !has(bots.Proche1, 'Écoute activée', t)
    && (await rcon.cmd('leqg chat')).includes('En écoute : personne'), lines(bots.Proche1, t).join(' / '));
  t = await say('Proche1', '/mute Loin', 1000);
  check('/mute refusé sans permission', !has(bots.Loin, 'rendu muet', t), lines(bots.Proche1, t).join(' / '));

  // ── Écoute d'un joueur dans un autre monde ──
  await say('Admin', '/ecoute', 1000);
  await rcon.cmd('execute in minecraft:the_nether run tp Loin 8 100 8');
  await sleep(2500);
  t = await say('Loin', 'coucou depuis le Nether', 1200);
  check('écoute : auteur dans le Nether → « (Nether) »', has(bots.Admin, '◆ [Écoute] (Nether) Loin » coucou depuis le Nether', t), lines(bots.Admin, t).join(' / '));
  await rcon.cmd('execute in minecraft:overworld run tp Loin 600 120 -104');

  // ── Permission retirée pendant l'écoute ──
  t = Date.now();
  await rcon.cmd('deop Admin');
  await sleep(2000);
  check('deop pendant l\'écoute : coupée + prévenu', has(bots.Admin, 'Ton mode écoute a été coupé', t)
    && (await rcon.cmd('leqg chat')).includes('En écoute : personne'), lines(bots.Admin, t).join(' / '));
  await rcon.cmd('op Admin');

  // ── Filtre en mode « bloquer » ──
  const cfg = fs.readFileSync(cfgPath, 'utf8');
  fs.writeFileSync(cfgPath, cfg.replace('\n  action: censurer\n', '\n  action: bloquer\n'));
  await rcon.cmd('leqg reload');
  t = await say('Proche1', 'espèce de connard', 1200);
  check('bloquer : le message ne part pas', !has(bots.Proche2, 'espèce de', t));
  check('bloquer : l\'auteur est prévenu', has(bots.Proche1, 'Ton message n’est pas parti', t), lines(bots.Proche1, t).join(' / '));
  check('bloquer : alerte modérateur', has(bots.Admin, '⚠ Filtre » Proche1 : « espèce de connard »', t));
  t = await say('Proche1', 'message tout à fait normal');
  check('bloquer : les messages normaux passent', has(bots.Proche2, '[Proche] Proche1 » message tout à fait normal', t));
  fs.writeFileSync(cfgPath, cfg);
  await rcon.cmd('leqg reload');
}

(async () => {
  const rcon = await rconConnect(RCON_PORT);
  if (process.argv[5] === 'redemarrage') {
    await afterRestart(rcon);
  } else {
    await main(rcon);
  }
  for (const b of Object.values(bots)) b.quit();
  rcon.close();
  const failed = results.filter((r) => !r.ok);
  console.log(`\n${results.length - failed.length}/${results.length} vérifications réussies`);
  if (failed.length) console.log('ÉCHECS : ' + failed.map((f) => f.name).join(' ; '));
  setTimeout(() => process.exit(failed.length ? 1 : 0), 500);
})().catch((e) => { console.log('ERREUR', e); process.exit(2); });

setTimeout(() => { console.log('TIMEOUT global'); process.exit(3); }, 240000);
