// Bot pilotable pour les tests en jeu du module « monde » (version intégrée, vrai Sanctuaire).
// Usage : node monde-repl.js <port-jeu> <dossier-de-travail> [pseudo]
//   Le bot lit <dossier>/<pseudo>.cmd (une instruction JavaScript asynchrone par fichier, évaluée puis
//   supprimée) et écrit tout ce qu'il reçoit (chat, action bar, clics) dans <dossier>/<pseudo>.log.
//   Helpers disponibles dans l'instruction : bot, sleep, Vec3, npc(id), interact(entity, sneak),
//   talk(id, sneak), click(label), say(text), blocks(x, y, z), lastClicks(n), out(...).
//   Ancres : SANCT = {x, y, z} (centre du sol, à fournir via setSanct(x, y, z)).
const fs = require('fs');
const path = require('path');
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');

const port = parseInt(process.argv[2] || '25565');
const dir = process.argv[3] || '.';
const name = process.argv[4] || 'Eveille';
const cmdFile = path.join(dir, name + '.cmd');
const logFile = path.join(dir, name + '.log');
fs.writeFileSync(logFile, '');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
function out (...a) { fs.appendFileSync(logFile, a.map((x) => typeof x === 'string' ? x : JSON.stringify(x)).join(' ') + '\n'); }

function flat (node) {
  if (node == null) return '';
  if (typeof node === 'string') return node;
  if (Array.isArray(node)) return node.map(flat).join('');
  let s = node.text || '';
  if (node.translate) s += '{' + node.translate + '}';
  if (node.extra) s += flat(node.extra);
  if (node.with) s += flat(node.with);
  return s;
}
function clicksOf (node, acc = []) {
  if (!node || typeof node !== 'object') return acc;
  if (Array.isArray(node)) { node.forEach((n) => clicksOf(n, acc)); return acc; }
  const ce = node.clickEvent || node.click_event;
  if (ce) acc.push({ text: flat(node), cmd: ce.value || ce.command });
  if (node.extra) clicksOf(node.extra, acc);
  if (node.with) clicksOf(node.with, acc);
  return acc;
}

const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
const recent = [];
bot.on('message', (json, pos) => {
  const j = json.json || json;
  const text = json.toString();
  const cl = clicksOf(j);
  recent.push({ t: Date.now(), text, clicks: cl });
  if (recent.length > 400) recent.shift();
  out((pos === 'game_info' ? '[AB] ' : '[CHAT] ') + text + (cl.length ? '   {clics: ' + cl.map((c) => c.text + '=' + c.cmd).join(' | ') + '}' : ''));
});
bot._client.on('action_bar', (d) => {
  try {
    const ChatMessage = require('prismarine-chat')(bot.registry);
    out('[AB] ' + ChatMessage.fromNotch(d.text).toString());
  } catch (e) { out('[AB?] ' + JSON.stringify(d.text)); }
});
bot._client.on('set_title_text', (d) => { try { out('[TITRE] ' + JSON.stringify(d.text)); } catch (e) {} });
bot._client.on('set_title_subtitle', (d) => { try { out('[SOUS-TITRE] ' + JSON.stringify(d.text)); } catch (e) {} });
bot.on('windowOpen', (w) => { out('[FENETRE] type=' + w.type + ' titre=' + JSON.stringify(w.title) + ' slots=' + w.slots.length); });
bot.on('kicked', (r) => { out('[KICK] ' + JSON.stringify(r)); });
bot.on('error', (e) => { out('[ERREUR] ' + e.message); });
bot.on('end', () => { out('[FIN]'); setTimeout(() => process.exit(0), 200); });
bot.on('death', () => out('[MORT]'));
bot.once('spawn', () => out('[SPAWN] ' + bot.entity.position));

let SANCT = null;
function setSanct (x, y, z) { SANCT = { x, y, z }; }
const ANCH = { oracle: [-3.5, 1, -5.5], eclaireuse: [-5.5, 1, -1.5], forgeron: [6.5, 1, -1.5], marchand: [5.5, 1, 4.5] };
function anchor (id) { const a = ANCH[id]; return new Vec3(SANCT.x + a[0], SANCT.y + a[1], SANCT.z + a[2]); }
function npc (id, max = 3) {
  const a = anchor(id);
  return Object.values(bot.entities)
    .filter((e) => e !== bot.entity && e.position.distanceTo(a) < max && e.type !== 'object' && e.name !== 'item')
    .sort((x, y) => x.position.distanceTo(a) - y.position.distanceTo(a))[0];
}
async function interact (entity, sneaking = false) {
  await bot.lookAt(entity.position.offset(0, 1.6, 0), true);
  await sleep(300);
  if (sneaking) { bot.setControlState('sneak', true); await sleep(300); }
  bot._client.write('use_entity', { target: entity.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking });
  if (sneaking) { await sleep(300); bot.setControlState('sneak', false); }
}
async function talk (id, sneaking = false) {
  const e = npc(id);
  if (!e) { out('[TEST] PNJ introuvable : ' + id); return null; }
  await interact(e, sneaking);
  return e;
}
async function click (label) {
  for (let i = recent.length - 1; i >= 0; i--) {
    const c = recent[i].clicks.find((x) => x.text.includes(label) && x.cmd);
    if (c) { out('[TEST] clic ' + label + ' -> ' + c.cmd); bot.chat(c.cmd); return true; }
  }
  out('[TEST] clic introuvable : ' + label);
  return false;
}
function say (t) { bot.chat(t); }
function blockName (x, y, z) { const b = bot.blockAt(new Vec3(x, y, z)); return b ? b.name : 'null'; }
function entitiesNear (p, r = 4) {
  return Object.values(bot.entities).filter((e) => e !== bot.entity && e.position.distanceTo(p) < r)
    .map((e) => ({ id: e.id, type: e.type, name: e.name, pos: e.position.toString(), yaw: e.yaw, username: e.username }));
}
function inv () { return bot.inventory.items().map((i) => i.name + ' x' + i.count + (i.customName ? ' «' + i.customName + '»' : '')); }

async function poll () {
  for (;;) {
    await sleep(200);
    if (!fs.existsSync(cmdFile)) continue;
    const code = fs.readFileSync(cmdFile, 'utf8');
    fs.unlinkSync(cmdFile);
    out('>>> ' + code.trim());
    try {
      // eslint-disable-next-line no-new-func
      const fn = new Function('ctx', 'with (ctx) { return (async () => { ' + code + ' })(); }');
      const r = await fn({ bot, sleep, Vec3, npc, interact, talk, click, say, blockName, entitiesNear, inv, out, setSanct, anchor, recent, get SANCT () { return SANCT; } });
      if (r !== undefined) out('<<< ' + (typeof r === 'string' ? r : JSON.stringify(r)));
    } catch (e) {
      out('!!! ' + (e && e.stack ? e.stack.split('\n').slice(0, 3).join(' / ') : e));
    }
    out('=== fin');
  }
}
poll();
