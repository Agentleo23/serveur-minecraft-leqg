// Test de déploiement (ops) : un bot rejoint le serveur lancé par l'image Docker itzg
// (server/docker-compose.yml + surcharge de test) et vérifie ce que le « server pack » apporte.
//
// Usage : node ops-docker-test.js <port-jeu> <port-rcon> <mot-de-passe-rcon> [pseudo]
// Prérequis côté serveur (test seulement) : ONLINE_MODE=FALSE + ViaVersion/ViaBackwards
// (protocole 1.20.4, cf. docs/dev/TESTING.md).
//
// Étapes : 1) refus par la liste blanche  2) /whitelist add via RCON puis connexion
//          3) message Simple Voice Chat traduit (bot sans le mod)  4) mort → tombe GravesX
//          avec messages en français (client en fr_fr)  5) menu /graves en français.
const mineflayer = require('mineflayer');
const net = require('net');

const PORT = parseInt(process.argv[2] || '25565');
const RCON_PORT = parseInt(process.argv[3] || '25575');
const RCON_PASS = process.argv[4] || 'test';
const NAME = process.argv[5] || 'Eveille';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
const check = (ok, label, detail = '') => {
  results.push({ ok, label });
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${label}${detail ? ' — ' + detail : ''}`);
};

// Client RCON minimal (protocole Source).
function rcon(cmds) {
  return new Promise((resolve, reject) => {
    const sock = net.connect(RCON_PORT, '127.0.0.1');
    let buf = Buffer.alloc(0);
    const out = [];
    let id = 1;
    const send = (type, body) => {
      const b = Buffer.from(body, 'utf8');
      const p = Buffer.alloc(14 + b.length);
      p.writeInt32LE(10 + b.length, 0); p.writeInt32LE(id++, 4); p.writeInt32LE(type, 8);
      b.copy(p, 12); p.writeUInt16LE(0, 12 + b.length);
      sock.write(p);
    };
    let pending = [...cmds];
    let authed = false;
    sock.on('connect', () => send(3, RCON_PASS));
    sock.on('data', (d) => {
      buf = Buffer.concat([buf, d]);
      while (buf.length >= 4) {
        const len = buf.readInt32LE(0);
        if (buf.length < len + 4) break;
        const body = buf.slice(12, 4 + len - 2).toString('utf8');
        buf = buf.slice(4 + len);
        if (!authed) { authed = true; } else { out.push(body.replace(/§./g, '')); }
        if (pending.length) send(2, pending.shift()); else { sock.end(); resolve(out); }
      }
    });
    sock.on('error', reject);
    setTimeout(() => reject(new Error('RCON timeout')), 15000);
  });
}

function connect() {
  return mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: NAME, version: '1.20.4', auth: 'offline' });
}

// Texte d'un objet (nom + lore) tel que lu par mineflayer.
function itemText(item) {
  if (!item) return '';
  const parts = [item.customName || item.displayName || item.name];
  try { if (item.customLore) parts.push(...item.customLore); } catch (e) { /* ignore */ }
  return parts.map((p) => (typeof p === 'string' ? p : JSON.stringify(p))).join(' | ');
}

async function main() {
  // 1) Liste blanche : sans inscription, refus.
  await rcon(['whitelist remove ' + NAME]).catch(() => {});
  const refused = await new Promise((resolve) => {
    const b = connect();
    b.on('kicked', (r) => resolve(String(typeof r === 'string' ? r : JSON.stringify(r))));
    b.on('spawn', () => { b.quit(); resolve(null); });
    b.on('error', (e) => resolve('error: ' + e.message));
    setTimeout(() => resolve('timeout'), 20000);
  });
  check(refused && /white|liste/i.test(refused), 'joueur non inscrit refusé par la liste blanche', refused || 'connecté !');
  await sleep(1500);

  // 2) Inscription via RCON puis connexion.
  const wl = await rcon(['whitelist add ' + NAME, 'whitelist list']);
  console.log('RCON :', wl.join(' / '));
  const bot = connect();
  const messages = [];
  bot.on('messagestr', (m) => { messages.push(m); console.log('MSG', m); });
  bot.on('kicked', (r) => console.log('KICKED', JSON.stringify(r)));
  bot.on('error', (e) => console.log('ERROR', e.message));
  await new Promise((resolve, reject) => { bot.once('spawn', resolve); setTimeout(() => reject(new Error('pas de spawn')), 30000); });
  check(true, 'connexion après /whitelist add');
  bot.setSettings({ locale: 'fr_fr' });   // GravesX choisit la langue d'après le client
  await sleep(2500);

  // 3) Simple Voice Chat : commande réservée aux joueurs qui ont le mod → message traduit.
  const before = messages.length;
  bot.chat('/voicechat join test');
  await sleep(2500);
  const svc = messages.slice(before).join(' || ');
  check(/Il te faut le mod/.test(svc), 'Simple Voice Chat parle français (translations.properties du pack)', svc || '(aucun message)');

  // 4) Mort avec des objets → tombe GravesX + message en français.
  await rcon(['give ' + NAME + ' minecraft:oak_log 16', 'give ' + NAME + ' minecraft:bread 5']);
  await sleep(1500);
  const before2 = messages.length;
  await rcon(['kill ' + NAME]);
  await sleep(6000);
  const after = messages.slice(before2).join(' || ');
  check(/tombe/i.test(after), 'GravesX annonce la tombe en français (fr-FR.yml du pack)', after || '(aucun message)');

  // 5) Menu /graves : titre et textes en français (zz-leqg.yml du pack).
  const win = await new Promise((resolve) => {
    bot.once('windowOpen', resolve);
    bot.chat('/graves');
    setTimeout(() => resolve(null), 8000);
  });
  if (win) {
    const title = typeof win.title === 'string' ? win.title : JSON.stringify(win.title);
    const items = win.slots.slice(0, win.inventoryStart).filter(Boolean).map(itemText);
    console.log('MENU', title, '→', items.join(' ;; '));
    check(/Tes tombes/.test(title), 'titre du menu /graves en français', title);
    check(items.some((t) => /Tombe de/.test(t)), 'tombe listée dans le menu', items.join(' ;; '));
    bot.closeWindow(win);
  } else {
    check(false, 'menu /graves ouvert');
  }

  // Hologramme au-dessus de la tombe (affichages de texte) : la durée restante doit être
  // « Pour toujours » (aa-leqg.yml : grave.time = -1, les tombes n'expirent jamais).
  const flat = (v) => {
    if (v == null) return '';
    if (typeof v === 'string') return v;
    if (Array.isArray(v)) return v.map(flat).join('');
    if (typeof v === 'object') {
      if ('value' in v && 'type' in v) return flat(v.value);
      return Object.entries(v).filter(([k]) => k === 'text' || k === 'extra' || k === '').map(([, x]) => flat(x)).join('');
    }
    return '';
  };
  const texts = [];
  for (const e of Object.values(bot.entities)) {
    if (!e || !e.metadata) continue;
    for (const m of e.metadata) {
      const s = flat(m);
      if (/Tombe|toujours|Tombé/i.test(s)) texts.push(s);
    }
  }
  console.log('HOLOGRAMMES', texts.length ? texts.join(' ;; ') : '(non lus)');
  check(texts.some((t) => /Pour toujours/.test(t)), 'hologramme : la tombe n\'expire jamais (« Pour toujours »)', texts.join(' ;; '));

  bot.quit();
  await sleep(1000);
  const failed = results.filter((r) => !r.ok).length;
  console.log(`RÉSULTAT : ${results.length - failed}/${results.length} vérifications OK`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e.message); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT global'); process.exit(4); }, 120000);
