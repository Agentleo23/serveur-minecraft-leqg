// Après la victoire, la Brume est vaincue : plus de Nuit de Brume (ni naturelle, ni par « leqg evenement nuit »), une
// Nuit en cours s'arrête sans bilan, les quêtes d'avant la victoire (préparatifs du combat, Coffres de Brume) sont
// remplacées (« leqg quete liste » les marque « avant la victoire seulement », sans ✔), et les Gardiens comme Orvin ne
// parlent plus de la Brume comme si elle était encore là.
// IRRÉVERSIBLE pour la partie de test (victoire) : à lancer en dernier, ou suivi de « leqg victoire annuler ».
// Usage : [SERVER_LOG=<dossier>/server.log] node monde-apres-victoire.js <port> <rcon> <x> <y> <z> [pseudo]
//   x y z = centre du sol du Sanctuaire (« leqg info »). Pour vérifier qu'aucune Nuit de Brume naturelle ne tombe,
//   mettre « probabilite: 1.0 » dans plugins/LEQG/evenements.yml (puis leqg reload) avant de lancer.
const fs = require('fs');
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { rcon } = require('./rcon-client');

const [port, rconPort, sx, sy, sz] = process.argv.slice(2, 7).map(Number);
const name = process.argv[7] || 'Heros';
const serverLog = process.env.SERVER_LOG;
const ANCH = { oracle: [-3.5, 1, -5.5], eclaireuse: [-5.5, 1, -1.5], forgeron: [6.5, 1, -1.5], marchand: [5.5, 1, 4.5] };
const NAMES = { oracle: 'Elya', eclaireuse: 'Sila', forgeron: 'Bram', marchand: 'Orvin' };
// répliques qui contrediraient la victoire (Brume encore là, combat final à venir)
const STALE = [/m'appelle/, /traverse la Brume/, /disparaît dans la Brume/, /Douze yeux pour ouvrir/, /Il en faut douze/,
  /affronter l'Ombre/, /Le Sceau s'est ouvert/, /botter les écailles/, /Garde ta force pour l'Ombre/, /Avant de partir/,
  /la Brume sent/, /Coffres de Brume/, /Brisez-les d'abord/, /Nuit de Brume/, /La Brume s'épaissit/, /La Brume retient/];
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const t0 = Date.now();
const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(1).padStart(6) + 's', ...a);
const results = [];
function check (label, ok, detail) {
  results.push({ label, ok });
  log((ok ? 'PASS ' : 'FAIL ') + label + (detail ? ' — ' + detail : ''));
}
const chat = [];
const clicks = [];
function flat (node) {
  if (node == null) return '';
  if (typeof node === 'string') return node;
  if (Array.isArray(node)) return node.map(flat).join('');
  let s = node.text || '';
  if (node.extra) s += flat(node.extra);
  return s;
}
function clicksOf (node, acc = []) {
  if (!node || typeof node !== 'object') return acc;
  if (Array.isArray(node)) { node.forEach((n) => clicksOf(n, acc)); return acc; }
  const ce = node.clickEvent || node.click_event;
  if (ce) acc.push({ text: flat(node), cmd: ce.value || ce.command });
  if (node.extra) clicksOf(node.extra, acc);
  return acc;
}

const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
bot.on('message', (json, pos) => {
  if (pos === 'game_info') return;
  const text = json.toString();
  chat.push({ t: Date.now(), m: text });
  clicksOf(json.json || json).forEach((c) => clicks.push(c));
  log('CHAT', text);
});
bot.on('title', (text, type) => { chat.push({ t: Date.now(), m: '[titre] ' + String(text) }); log('TITRE', type, String(text)); });
bot.on('kicked', (r) => { log('KICK', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => log('ERREUR', e.message));

let R;
async function cmd (c) {
  const out = (await R.cmd(c)).trim();
  log('RCON', c, '→', out.split('\n').join(' | ').slice(0, 260));
  return out;
}
const since = (t, re) => chat.filter((c) => c.t >= t && re.test(c.m));
function npc (id) {
  const a = ANCH[id];
  const p = new Vec3(sx + a[0], sy + a[1], sz + a[2]);
  return Object.values(bot.entities).filter((e) => e !== bot.entity && e.position.distanceTo(p) < 3 && e.name !== 'item')
    .sort((x, y) => x.position.distanceTo(p) - y.position.distanceTo(p))[0];
}
async function talk (id) {
  const a = ANCH[id];
  const len = Math.hypot(a[0], a[2]);
  await cmd(`tp ${name} ${(sx + a[0] - 2 * a[0] / len).toFixed(2)} ${sy + 1} ${(sz + a[2] - 2 * a[2] / len).toFixed(2)}`);
  await sleep(1500);
  const e = npc(id);
  if (!e) { log('GARDIEN INTROUVABLE', id); return; }
  await bot.lookAt(e.position.offset(0, 1.4, 0), true);
  await sleep(300);
  bot._client.write('use_entity', { target: e.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking: false });
  await sleep(1500);
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
}
async function option (label, wait) {
  const c = [...clicks].reverse().find((x) => x.text.includes('[' + label + ']'));
  if (!c) { log('OPTION INTROUVABLE', label); return; }
  bot.chat(c.cmd.startsWith('/') ? c.cmd : '/' + c.cmd);
  await sleep(wait);
}
function staleLines (t) {
  return chat.filter((c) => c.t >= t && STALE.some((re) => re.test(c.m)));
}

bot.once('spawn', async () => {
  const logStart = serverLog && fs.existsSync(serverLog) ? fs.statSync(serverLog).size : 0;
  try {
    R = await rcon(rconPort, 'test');
    await cmd(`op ${name}`);
    await cmd('difficulty peaceful');
    await cmd(`gamemode survival ${name}`);
    await cmd('leqg debug monde on');
    await cmd('leqg chapitre 5 silencieux');
    await sleep(1500);
    // avant la victoire : des quêtes de préparatifs, une Nuit de Brume en cours, Orvin au Sanctuaire
    await cmd('leqg quete elya definir elya-souvenirs-enfouis');
    await cmd('leqg quete bram definir bram-blindage');
    await cmd('leqg quete sila definir sila-pays-de-l-ombre');
    await cmd('leqg evenement nuit');
    // sur un monde neuf, « leqg evenement nuit » fait tomber la nuit : le crépuscule, vu au prochain passage du cycle
    // du jour (toutes les 5 s), ferait repartir Orvin aussitôt arrivé. Il arrive donc après.
    await sleep(6000);
    await cmd('leqg marchand venir');
    await sleep(2000);
    let t = Date.now();
    await cmd('leqg victoire');
    await sleep(45000); // récit de la victoire, héros, réactions des Gardiens
    check('Victoire : aucune Nuit de Brume en cours', /Nuit de Brume : non/.test(await cmd('leqg evenement info')));
    check('Victoire : la Nuit s\'arrête sans bilan ni message', since(t, /L'aube chasse la Brume|La Brume se retire/).length === 0);
    const q = await cmd('leqg quete');
    check('Victoire : les quêtes d\'avant la victoire sont remplacées',
      !/elya-souvenirs-enfouis|bram-blindage|sila-pays-de-l-ombre/.test(q), q.replace(/\n/g, ' | '));
    // « leqg quete liste » : même règle que le tirage (une quête « apres-victoire: false » n'est plus proposée)
    const liste = await cmd('leqg quete liste sila');
    const lineOf = (id) => liste.split('\n').find((l) => l.includes(id + ' ')) || '';
    for (const id of ['sila-foret-bleue', 'sila-grandes-silhouettes', 'sila-pays-de-l-ombre']) {
      check(`« leqg quete liste » après la victoire : ${id} « avant la victoire seulement », sans ✔`,
        /\(avant la victoire seulement\)/.test(lineOf(id)) && !/✔/.test(lineOf(id)), lineOf(id) || '(ligne absente)');
    }
    check('« leqg quete liste » après la victoire : d\'autres quêtes de Sila restent proposées (✔)',
      liste.split('\n').some((l) => /✔/.test(l) && !/avant la victoire/.test(l)), liste.replace(/\n/g, ' | ').slice(0, 300));
    check('« leqg evenement nuit » : la Brume est vaincue',
      /La Brume est vaincue/.test(await cmd('leqg evenement nuit')));
    check('« leqg evenement info » le dit aussi', /plus aucune depuis la victoire/.test(await cmd('leqg evenement info')));

    // les Gardiens et Orvin après la victoire
    t = Date.now();
    await talk('oracle');
    await option('Parler', 5000);
    await option('Histoire', 8000);
    await option('Histoire', 8000);
    await option('Indice', 2500);
    await talk('eclaireuse');
    await option('Parler', 6000);
    await talk('forgeron');
    await option('Parler', 6000);
    await talk('marchand');
    await option('Parler', 5000);
    await option('Histoire', 6000);
    for (const id of Object.keys(NAMES)) {
      check(`${NAMES[id]} parle après la victoire`, since(t, new RegExp('^' + NAMES[id] + ' » ')).length >= 2);
    }
    await cmd('leqg marchand partir');
    await sleep(2000);
    check('Orvin repart « sur la route » (pas dans la Brume)', since(t, /reprend la route/).length === 1);
    const bad = staleLines(t);
    check('Aucune réplique ne parle de la Brume comme présente', bad.length === 0, bad.map((b) => b.m).join(' | '));

    // une tombée de la nuit naturelle après la victoire : aucune Nuit de Brume
    const tod = bot.time.timeOfDay;
    await cmd(`time add ${((12900 - tod) % 24000 + 24000) % 24000}`);
    await sleep(9000);
    check('Tombée de la nuit après la victoire : pas de Nuit de Brume', /Nuit de Brume : non/.test(await cmd('leqg evenement info')));
    await cmd('leqg debug monde off');
    await cmd('difficulty normal');
  } catch (e) {
    log('EXCEPTION', e.stack);
    check('scénario sans exception', false, e.message);
  }
  if (serverLog && fs.existsSync(serverLog)) {
    const size = fs.statSync(serverLog).size;
    const buf = Buffer.alloc(size - logStart);
    const fd = fs.openSync(serverLog, 'r');
    fs.readSync(fd, buf, 0, buf.length, logStart);
    fs.closeSync(fd);
    buf.toString('utf8').split('\n').filter((l) => /Victoire :|Tombée de la nuit|Coucher de|Cycle du jour/.test(l))
      .forEach((l) => console.log('  [journal] ' + l.replace(/^\[[^\]]*\] \[[^\]]*\]: /, '')));
  }
  const fails = results.filter((r) => !r.ok).length;
  console.log(`\n=== après la victoire : ${results.length - fails}/${results.length} vérifications OK ===`);
  if (R) R.close();
  bot.quit();
  setTimeout(() => process.exit(fails ? 1 : 0), 500);
});
setTimeout(() => { log('DÉLAI DÉPASSÉ'); process.exit(4); }, 240000);
