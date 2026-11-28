// Clic droit sur un Gardien avec un objet en main : seul le Gardien doit réagir (dialogue, livraison accroupi,
// boutique d'Orvin), l'objet ne doit PAS servir en même temps (talkie éteint, menu des fréquences, œil de l'Ender
// ou perle lancés, pain mangé…). Le vrai client 26.3 envoie l'interaction avec le PNJ PUIS « utiliser l'objet » dans
// le même tick : le bot fait pareil (use_entity « interact_at » + « interact », puis use_item, d'un seul coup).
// Ensuite, un clic droit ordinaire dans le vide doit de nouveau utiliser l'objet (talkie, œil).
// Usage : node monde-objet-pnj.js <port> <rcon> <x> <y> <z> [pseudo]
//   x y z = centre du sol du Sanctuaire (« leqg info ») ; chapitre ≥ 2 (Orvin), le bot est op.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { rcon } = require('./rcon-client');

const [port, rconPort, sx, sy, sz] = process.argv.slice(2, 7).map(Number);
const name = process.argv[7] || 'Porteur';
const ANCH = { oracle: [-3.5, 1, -5.5], marchand: [5.5, 1, 4.5] };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const t0 = Date.now();
const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(1).padStart(6) + 's', ...a);
const results = [];
function check (label, ok, detail) {
  results.push({ label, ok });
  log((ok ? 'PASS ' : 'FAIL ') + label + (detail ? ' — ' + detail : ''));
}
const chat = [];
const windows = [];

const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
bot.on('messagestr', (m, pos) => { if (pos !== 'game_info') { chat.push({ t: Date.now(), m }); log('CHAT', m); } });
bot.once('login', () => {
  const ChatMessage = require('prismarine-chat')(bot.registry);
  bot._client.on('action_bar', (p) => {
    let text;
    try { text = ChatMessage.fromNotch(p.text).toString(); } catch (e) { text = JSON.stringify(p.text); }
    chat.push({ t: Date.now(), m: '[barre] ' + text });
    log('BARRE', text);
  });
});
bot.on('windowOpen', (w) => {
  const title = typeof w.title === 'string' ? w.title : JSON.stringify(w.title);
  windows.push({ t: Date.now(), type: w.type, title });
  log('FENÊTRE', w.type, title.slice(0, 160));
});
bot.on('kicked', (r) => { log('KICK', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => log('ERREUR', e.message));

let R;
async function cmd (c) {
  const out = (await R.cmd(c)).trim();
  log('RCON', c, '→', out.split('\n').join(' | ').slice(0, 200));
  return out;
}
const since = (t, re) => chat.filter((c) => c.t >= t && re.test(c.m));
async function count (item) {
  const out = await cmd(`clear ${name} ${item} 0`);
  const m = out.match(/(\d+)/);
  return /No items were found/i.test(out) ? 0 : (m ? parseInt(m[1]) : -1);
}
async function entities (type) {
  const out = await cmd(`execute if entity @e[type=${type}]`);
  const m = out.match(/Count: (\d+)/);
  return m ? parseInt(m[1]) : 0;
}
function npc (id) {
  const a = ANCH[id];
  const p = new Vec3(sx + a[0], sy + a[1], sz + a[2]);
  return Object.values(bot.entities).filter((e) => e !== bot.entity && e.position.distanceTo(p) < 3 && e.name !== 'item')
    .sort((x, y) => x.position.distanceTo(p) - y.position.distanceTo(p))[0];
}
async function goNear (id) {
  const a = ANCH[id];
  const len = Math.hypot(a[0], a[2]);
  const px = sx + a[0] - 2 * a[0] / len;
  const pz = sz + a[2] - 2 * a[2] / len;
  await cmd(`tp ${name} ${px.toFixed(2)} ${sy + 1} ${pz.toFixed(2)}`);
  await sleep(1500);
}
async function hold (item) {
  const it = bot.inventory.items().find((i) => i.name === item);
  if (!it) { log('OBJET ABSENT', item); return false; }
  await bot.equip(it, 'hand');
  await sleep(300);
  return true;
}
let seq = 1000;
/** Clic droit sur le Gardien comme le vrai client : interaction avec l'entité, puis l'objet en main, même tick. */
async function clickNpc (id, sneaking = false) {
  const e = npc(id);
  if (!e) { log('GARDIEN INTROUVABLE', id); return false; }
  await bot.lookAt(e.position.offset(0, 1.4, 0), true);
  await sleep(300);
  bot._client.write('use_entity', { target: e.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking });
  bot._client.write('use_entity', { target: e.id, mouse: 0, hand: 0, sneaking });
  bot._client.write('use_item', { hand: 0, sequence: seq++ });
  return true;
}
/** Clic droit ordinaire dans le vide (vers le ciel, loin des Gardiens). */
async function useInAir () {
  await bot.look(bot.entity.yaw, -Math.PI / 2.5, true);
  await sleep(300);
  bot._client.write('use_item', { hand: 0, sequence: seq++ });
}
async function radioState () {
  const t = Date.now();
  bot.chat('/radio info');
  await sleep(1200);
  // la ligne d'état : « 📻 Canal 1 (Canal commun) — ● allumé » ou « … — ○ éteint »
  const l = since(t, /Canal \d+.*(● allumé|○ éteint)/);
  return l.length ? (/● allumé/.test(l[l.length - 1].m) ? 'allumé' : 'éteint') : '?';
}

bot.once('spawn', async () => {
  try {
    R = await rcon(rconPort, 'test');
    await cmd(`op ${name}`);
    await cmd('difficulty peaceful');
    await cmd(`gamemode survival ${name}`);
    await cmd('leqg debug monde on');
    await sleep(2000);

    // ── 1. Œils de l'Ender ─────────────────────────────────────
    await cmd(`clear ${name}`);
    await cmd('kill @e[type=eye_of_ender]');
    await cmd(`give ${name} ender_eye 5`);
    await goNear('oracle');
    await sleep(500);
    await hold('ender_eye');
    let t = Date.now();
    await clickNpc('oracle');
    await sleep(1500);
    check('Œils : le dialogue d\'Elya s\'ouvre', since(t, /Elya » /).length > 0);
    check('Œils : aucun œil lancé (5 en main)', (await count('ender_eye')) === 5);
    check('Œils : aucune entité eye_of_ender', (await entities('eye_of_ender')) === 0);
    await sleep(2000);
    await useInAir();
    await sleep(800);
    const eyes = await entities('eye_of_ender');
    const left = await count('ender_eye');
    check('Œils : 2 s plus tard, un clic dans le vide lance bien l\'œil', eyes >= 1 || left === 4, `entités ${eyes}, reste ${left}`);
    await cmd('kill @e[type=eye_of_ender]');

    // ── 2. Talkie-walkie allumé ────────────────────────────────
    await cmd(`clear ${name}`);
    await cmd(`radio donner ${name}`);
    await sleep(800);
    await hold('echo_shard'); // le talkie-walkie (voix.yml : objet ECHO_SHARD)
    if ((await radioState()) !== 'allumé') {
      bot.chat('/radio on');
      await sleep(800);
    }
    check('Talkie : allumé avant le clic', (await radioState()) === 'allumé');
    t = Date.now();
    await clickNpc('oracle');
    await sleep(1500);
    check('Talkie : le dialogue d\'Elya s\'ouvre', since(t, /Elya » /).length > 0);
    check('Talkie : toujours allumé après le clic sur Elya', (await radioState()) === 'allumé');
    check('Talkie : pas de « Talkie-walkie éteint »', since(t, /Talkie-walkie éteint/).length === 0);
    await sleep(2000);
    t = Date.now();
    await useInAir();
    await sleep(1000);
    check('Talkie : 2 s plus tard, un clic dans le vide l\'éteint bien', (await radioState()) === 'éteint');
    bot.chat('/radio on');
    await sleep(800);

    // ── 3. Livraison accroupi avec le talkie en main ──────────
    await cmd('leqg quete elya definir elya-lanternes');
    await cmd(`give ${name} lantern 3`);
    await sleep(800);
    await hold('echo_shard');
    const lanterns = await count('lantern');
    bot.setControlState('sneak', true);
    await sleep(400);
    t = Date.now();
    const winsBefore = windows.length;
    await clickNpc('oracle', true);
    await sleep(2000);
    bot.setControlState('sneak', false);
    check('Livraison : les lanternes sont remises à Elya', since(t, /Tu remets à Elya/).length > 0, `lanternes ${lanterns} → ${await count('lantern')}`);
    check('Livraison : le menu des fréquences ne s\'ouvre PAS', windows.length === winsBefore && !bot.currentWindow);
    check('Livraison : le talkie reste allumé', (await radioState()) === 'allumé');
    if (bot.currentWindow) bot.closeWindow(bot.currentWindow);

    // ── 4. Perles de l'Ender ──────────────────────────────────
    await cmd(`clear ${name}`);
    await cmd(`give ${name} ender_pearl 4`);
    await sleep(600);
    await hold('ender_pearl');
    t = Date.now();
    await clickNpc('oracle');
    await sleep(1500);
    check('Perles : le dialogue d\'Elya s\'ouvre', since(t, /Elya » /).length > 0);
    check('Perles : aucune perle lancée (4 en main)', (await count('ender_pearl')) === 4);
    check('Perles : aucune entité ender_pearl', (await entities('ender_pearl')) === 0);

    // ── 5. Pain, avec faim ────────────────────────────────────
    await cmd(`clear ${name}`);
    await cmd(`effect give ${name} hunger 20 255 true`);
    for (let i = 0; i < 20 && bot.food >= 18; i++) await sleep(500);
    await cmd(`effect clear ${name} hunger`);
    await cmd(`give ${name} bread 5`);
    await sleep(800);
    await hold('bread');
    const food = bot.food;
    t = Date.now();
    await clickNpc('oracle');
    await sleep(3000);
    check('Pain : le dialogue d\'Elya s\'ouvre', since(t, /Elya » /).length > 0);
    check('Pain : pas mangé (5 en main)', (await count('bread')) === 5, `faim ${food} → ${bot.food}`);

    // ── 6. Boutique d'Orvin avec un œil en main ───────────────
    await cmd(`clear ${name}`);
    await cmd('kill @e[type=eye_of_ender]');
    await cmd('leqg marchand venir');
    await cmd(`give ${name} ender_eye 5`);
    await goNear('marchand');
    await sleep(800);
    await hold('ender_eye');
    const before = windows.length;
    t = Date.now();
    await clickNpc('marchand');
    await sleep(2000);
    const shop = windows.slice(before).find((w) => /merchant|villager/.test(w.type));
    check('Orvin : la boutique s\'ouvre', !!shop, shop && shop.title);
    check('Orvin : titre de la boutique en vert sombre lisible (#1e5a28)', !!shop && /1e5a28/i.test(shop.title), shop && shop.title);
    check('Orvin : aucun œil lancé (5 en main)', (await count('ender_eye')) === 5);
    check('Orvin : aucune entité eye_of_ender', (await entities('eye_of_ender')) === 0);
    if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
    await cmd('leqg marchand partir');

    // ── 7. Titre d'un Coffre de Brume ─────────────────────────
    await cmd(`tp ${name} ${sx + 2.5} ${sy + 1} ${sz + 8.5}`);
    await sleep(1500);
    await cmd(`leqg coffre ${sx + 2} ${sy + 1} ${sz + 10}`);
    await sleep(800);
    const chest = bot.blockAt(new Vec3(sx + 2, sy + 1, sz + 10));
    const b2 = windows.length;
    if (chest && chest.name === 'chest') {
      await bot.lookAt(chest.position.offset(0.5, 0.5, 0.5), true);
      await sleep(300);
      await bot.activateBlock(chest).catch(() => {});
      await sleep(1500);
    }
    const cw = windows.slice(b2)[0];
    check('Coffre de Brume : titre sombre lisible (#3a4a66)', !!cw && /3a4a66/i.test(cw.title), cw && cw.title);
    if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
    await cmd(`setblock ${sx + 2} ${sy + 1} ${sz + 10} air`);
    await cmd('leqg debug monde off');
    await cmd('difficulty normal');
  } catch (e) {
    log('EXCEPTION', e.stack);
    check('scénario sans exception', false, e.message);
  }
  const fails = results.filter((r) => !r.ok).length;
  console.log(`\n=== objets en main sur les Gardiens : ${results.length - fails}/${results.length} vérifications OK ===`);
  if (R) R.close();
  bot.quit();
  setTimeout(() => process.exit(fails ? 1 : 0), 500);
});
setTimeout(() => { log('DÉLAI DÉPASSÉ'); process.exit(4); }, 240000);
