// Répétition du déploiement (zone « deploiement ») : des bots rejoignent le serveur lancé par l'image
// Docker itzg avec server/leqg.env + server/docker-compose.yml (+ surcharge de TEST : ONLINE_MODE=FALSE
// et ViaVersion/ViaBackwards pour le protocole 1.20.4 des bots — jamais en production).
//
// Usage : node deploiement-docker-test.js <port-jeu> <port-rcon> <mdp-rcon> [charge-bots] [charge-secondes]
// Étapes :
//   1) un inconnu est refusé par la liste blanche ;
//   2) un op NON inscrit sur la liste blanche entre quand même (les ops passent la liste blanche) ;
//   3) un joueur inscrit, NON op, reçoit l'accueil de LEQG et casse un bloc à côté du point d'apparition
//      (« Spawn : » de leqg info) alors qu'un op existe (vérifie spawn-protection=0 : avec la protection vanilla, le
//      bloc ne casserait pas) ; le bloc est remis par RCON ensuite ;
//   4) charge : N bots en spectateur téléportés loin les uns des autres (génération de chunks),
//      pour mesurer la mémoire du conteneur pendant ce temps (docker stats, à côté).
const mineflayer = require('mineflayer');
const net = require('net');

const [PORT, RCON_PORT, RCON_PASS, LOAD = '0', LOAD_SECONDS = '0'] = process.argv.slice(2);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
const check = (ok, label, detail = '') => {
  results.push({ ok, label });
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${label}${detail ? ' — ' + detail : ''}`);
};

function rcon(cmds) {
  return new Promise((resolve, reject) => {
    const sock = net.connect(parseInt(RCON_PORT), '127.0.0.1');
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
    const pending = [...cmds];
    let authed = false;
    sock.on('connect', () => send(3, RCON_PASS));
    sock.on('data', (d) => {
      buf = Buffer.concat([buf, d]);
      while (buf.length >= 4) {
        const len = buf.readInt32LE(0);
        if (buf.length < len + 4) break;
        const reqId = buf.readInt32LE(4);
        const body = buf.slice(12, 4 + len - 2).toString('utf8');
        buf = buf.slice(4 + len);
        if (!authed) {
          // identifiant -1 = mot de passe refusé (le serveur répondrait ensuite par des réponses vides)
          if (reqId === -1) { sock.destroy(); reject(new Error('mot de passe RCON refusé')); return; }
          authed = true;
        } else out.push(body.replace(/§./g, ''));
        if (pending.length) send(2, pending.shift()); else { sock.end(); resolve(out); }
      }
    });
    sock.on('error', reject);
    setTimeout(() => reject(new Error('RCON timeout')), 20000);
  });
}

// Connexion : résout 'spawn' ou 'kicked' (avec la raison), ou 'timeout'.
// (Toutes les connexions de test viennent de la même adresse : bukkit.yml refuse deux connexions
// à moins de 4 s d'intervalle depuis une même IP, d'où la pause.)
async function join(name) {
  await sleep(4500);
  return new Promise((resolve) => {
    const bot = mineflayer.createBot({ host: '127.0.0.1', port: parseInt(PORT), username: name,
      version: '1.20.4', auth: 'offline' });
    let done = false;
    const finish = (r) => { if (!done) { done = true; resolve(r); } };
    bot.once('spawn', () => finish({ status: 'spawn', bot }));
    bot.once('kicked', (reason) => finish({ status: 'kicked', reason: JSON.stringify(reason), bot }));
    bot.once('error', (e) => finish({ status: 'error', reason: e.message, bot }));
    bot.once('end', (reason) => finish({ status: 'end', reason: String(reason), bot }));
    setTimeout(() => finish({ status: 'timeout', bot }), 30000);
  });
}

(async () => {
  // 1) inconnu refusé
  const intrus = await join('Intrus');
  check(intrus.status === 'kicked' && /whitelist|not_whitelisted/i.test(intrus.reason || ''),
    'un pseudo absent de la liste blanche est refusé', `${intrus.status} ${String(intrus.reason || '').slice(0, 120)}`);
  intrus.bot.end();

  // 2) op non inscrit sur la liste blanche
  console.log('RCON', (await rcon(['op AdminLeqg'])).join(' | '));
  const admin = await join('AdminLeqg');
  check(admin.status === 'spawn', 'un op absent de la liste blanche peut entrer (OPS suffit pour l\'admin)',
    `${admin.status} ${String(admin.reason || '').slice(0, 120)}`);

  // 3) joueur inscrit, non op : accueil de LEQG, puis un bloc cassé à côté du point d'apparition
  console.log('RCON', (await rcon(['whitelist add Joueur1', 'deop Joueur1'])).join(' | '));
  const j1 = await join('Joueur1');
  check(j1.status === 'spawn', 'un joueur ajouté par « whitelist add » (sans redémarrer) entre',
    `${j1.status} ${String(j1.reason || '').slice(0, 120)}`);
  if (j1.status === 'spawn') {
    const p = j1.bot;
    const msgs = [];
    p.on('messagestr', (m) => msgs.push(m));
    await sleep(5000); // transparence (40 ticks) puis accueil (70 ticks)
    check(msgs.some((m) => /Bienvenue au QG, Joueur1 !|Bon retour au QG, Joueur1 !/.test(m)), 'accueil de LEQG reçu',
      msgs.slice(-4).join(' / '));
    const info = (await rcon(['leqg info'])).join('\n');
    const m = /Spawn : \S+ (-?\d+) (-?\d+) (-?\d+)/.exec(info);
    if (!m) {
      check(false, 'point d\'apparition lu dans leqg info', info.slice(0, 200));
    } else {
      const [sx, sy, sz] = m.slice(1).map(Number);
      await rcon([`gamemode survival Joueur1`, `tp Joueur1 ${sx + 0.5} ${sy} ${sz + 0.5}`]);
      await sleep(2500);
      const SOFT = ['grass_block', 'dirt', 'coarse_dirt', 'podzol', 'sand', 'red_sand', 'gravel', 'snow_block', 'mud', 'moss_block'];
      const block = p.findBlock({ matching: (b) => b && SOFT.includes(b.name), maxDistance: 4 });
      if (!block) {
        check(false, 'un bloc tendre (terre, sable…) à moins de 4 blocs du point d\'apparition', 'aucun');
      } else {
        const pos = block.position;
        const name = block.name;
        console.log('BLOC', name, pos.toString(), 'distance au spawn', Math.hypot(pos.x - sx, pos.z - sz).toFixed(1));
        await p.lookAt(pos.offset(0.5, 0.5, 0.5));
        await sleep(300);
        await p.dig(block).catch((e) => console.log('DIG ERR', e.message));
        await sleep(1200);
        const after = (await rcon([`execute if block ${pos.x} ${pos.y} ${pos.z} minecraft:${name}`])).join(' ');
        const d = Math.round(Math.hypot(pos.x - sx, pos.z - sz));
        check(!/Test passed/.test(after), `un joueur NON op casse un bloc à ${d} ${d >= 2 ? 'blocs' : 'bloc'} du point`
          + ' d\'apparition (spawn-protection=0)', after);
        await rcon([`setblock ${pos.x} ${pos.y} ${pos.z} minecraft:${name}`]);
      }
    }
    const ops = await rcon(['whitelist list']);
    console.log('RCON', ops.join(' | '));
  }

  // 4) charge
  const n = parseInt(LOAD);
  const loadBots = [];
  if (n > 0) {
    const names = Array.from({ length: n }, (_, i) => `Charge${i + 1}`);
    await rcon(names.map((nm) => `whitelist add ${nm}`));
    for (const nm of names) {
      const r = await join(nm);
      console.log('CHARGE', nm, r.status);
      if (r.status === 'spawn') loadBots.push(r.bot);
      await sleep(1500);
    }
    await rcon(names.map((nm) => `gamemode spectator ${nm}`));
    const t0 = Date.now();
    let step = 0;
    while (Date.now() - t0 < parseInt(LOAD_SECONDS) * 1000) {
      // chaque bot « explore » : un nouveau point toutes les 15 s, loin des autres (chunks neufs)
      const cmds = names.map((nm, i) => {
        const angle = (i / names.length) * 2 * Math.PI;
        const r = 400 + step * 120;
        return `tp ${nm} ${Math.round(Math.cos(angle) * r)} 110 ${Math.round(Math.sin(angle) * r)}`;
      });
      await rcon(cmds).catch((e) => console.log('RCON ERR', e.message));
      step++;
      console.log('CHARGE étape', step, new Date().toISOString().slice(11, 19));
      await sleep(15000);
    }
  }

  for (const b of [admin.bot, j1.bot, ...loadBots]) { try { b.end(); } catch (e) { /* déjà parti */ } }
  const failed = results.filter((r) => !r.ok).length;
  console.log(`RÉSULTAT : ${results.length - failed}/${results.length} vérifications OK`);
  await sleep(1000);
  process.exit(failed ? 1 : 0);
})().catch((e) => { console.log('ERREUR', e.stack); process.exit(4); });
