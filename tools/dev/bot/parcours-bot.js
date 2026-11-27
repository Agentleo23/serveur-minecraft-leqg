// Banc de test « parcours » : un processus qui garde un ou plusieurs bots connectés et exécute
// des extraits JavaScript envoyés sur un port TCP local (pilotage pas à pas depuis un shell).
//
// Usage : PORT=25651 CTRL=25851 node parcours-bot.js
//         node parcours-ctl.js 25851 "await join('Bot1')"        (voir parcours-ctl.js)
// Dans les extraits : join(name), b(name) (le bot), quit(name), open(name, x,y,z), win(name),
// click(name, slot, mouse, mode), hud(name), inv(name), msgs(name, n), clearMsgs(name),
// clickCb(name, texte), useEntity(name, filtre), chat(name, msg), sleep(ms), Vec3, rcon(...cmds).
const net = require('net');
const path = require('path');
const { execFileSync } = require('child_process');
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');

const PORT = parseInt(process.env.PORT || '25651');
const CTRL = parseInt(process.env.CTRL || '25851');
const RCON = parseInt(process.env.RCON || '25751');
const RCON_PY = path.join(__dirname, '..', 'rcon.py');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const bots = {};

function rcon (...cmds) {
  return execFileSync('python3', [RCON_PY, '--port', String(RCON), ...cmds], { encoding: 'utf8' });
}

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
function clicks (node, acc = []) {
  if (!node || typeof node !== 'object') return acc;
  if (Array.isArray(node)) { node.forEach((n) => clicks(n, acc)); return acc; }
  const ce = node.clickEvent || node.click_event;
  if (ce) acc.push({ text: flat(node), cmd: ce.value || ce.command || ce.url });
  if (node.extra) clicks(node.extra, acc);
  if (node.with) clicks(node.with, acc);
  return acc;
}

function join (name) {
  return new Promise((resolve) => {
    const bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: '1.20.4', auth: 'offline' });
    bots[name] = bot;
    bot.log = [];
    bot.bossBars = {};
    const push = (kind, text, json) => {
      const e = { t: Date.now(), kind, text, json };
      bot.log.push(e);
      if (bot.log.length > 2000) bot.log.shift();
      console.log(`[${name} ${kind}] ${text}`);
    };
    bot.on('message', (jm, pos) => push(pos === 'game_info' ? 'AB' : 'MSG', jm.toString(), jm.json));
    bot._client.on('action_bar', (d) => {
      try {
        const ChatMessage = require('prismarine-chat')(bot.registry);
        push('AB', ChatMessage.fromNotch(d.text).toString());
      } catch (e) { push('AB', JSON.stringify(d.text)); }
    });
    bot.on('title', (t, type) => push('TITLE-' + type, typeof t === 'string' ? t : JSON.stringify(t)));
    bot.on('bossBarCreated', (bb) => { bot.bossBars[bb.entityUUID] = bb; });
    bot.on('bossBarUpdated', (bb) => { bot.bossBars[bb.entityUUID] = bb; });
    bot.on('bossBarDeleted', (bb) => { delete bot.bossBars[bb.entityUUID]; });
    bot.on('windowOpen', (w) => push('WINDOW', `${w.type} ${JSON.stringify(w.title).slice(0, 100)}`));
    bot.on('death', () => push('DEATH', 'mort'));
    bot.on('respawn', () => push('RESPAWN', bot.entity ? bot.entity.position.toString() : '?'));
    bot.on('kicked', (r) => push('KICKED', JSON.stringify(r)));
    bot.on('error', (e) => push('ERROR', e.message));
    bot.on('end', (r) => { push('END', String(r)); delete bots[name]; });
    let done = false;
    bot.once('spawn', () => {
      push('SPAWN', bot.entity.position.toString());
      if (!done) { done = true; resolve(`spawned ${name} at ${bot.entity.position}`); }
    });
    setTimeout(() => { if (!done) { done = true; resolve('spawn timeout'); } }, 30000);
  });
}

const b = (name) => { if (!bots[name]) throw new Error('bot absent : ' + name); return bots[name]; };
function quit (name) { if (bots[name]) bots[name].quit(); return 'ok'; }

function itemLabel (it) {
  if (!it) return '-';
  let n = '';
  try { n = it.customName ? flat(JSON.parse(it.customName)) : ''; } catch (e) { n = String(it.customName || ''); }
  return `${it.name}x${it.count}${n ? ' «' + n.slice(0, 60) + '»' : ''}`;
}
function loreOf (it) {
  if (!it) return [];
  try { return (it.customLore || []).map((l) => flat(typeof l === 'string' ? JSON.parse(l) : l)); } catch (e) { return []; }
}
function win (name, slots) {
  const w = b(name).currentWindow;
  if (!w) return 'NO WINDOW';
  const out = [`WINDOW ${w.type} ${flat(w.title && w.title.startsWith && w.title.startsWith('{') ? JSON.parse(w.title) : w.title)}`];
  const list = slots || [...Array(w.inventoryStart).keys()];
  for (const s of list) {
    const it = w.slots[s];
    if (!it || /glass_pane/.test(it.name)) continue;
    out.push(`  ${s}: ${itemLabel(it)}`);
  }
  return out.join('\n');
}
function lore (name, slot) {
  const w = b(name).currentWindow;
  return w ? loreOf(w.slots[slot]).join(' | ') : 'NO WINDOW';
}
async function open (name, x, y, z) {
  const bot = b(name);
  const target = new Vec3(x, y, z);
  const block = bot.blockAt(target);
  await bot.lookAt(target.offset(0.5, 0.5, 0.5), true);
  await sleep(300);
  const opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.activateBlock(block);
  const w = await Promise.race([opened, sleep(4000).then(() => null)]);
  if (!w) return `NO WINDOW (bloc ${block ? block.name : 'null'}, dist ${bot.entity.position.distanceTo(target).toFixed(1)})`;
  await sleep(300);
  return win(name);
}
async function click (name, slot, mouse = 0, mode = 0) {
  const bot = b(name);
  if (!bot.currentWindow) return 'NO WINDOW';
  try { await bot.clickWindow(slot, mouse, mode); } catch (e) { return 'CLICK ERR ' + e.message; }
  await sleep(500);
  return bot.currentWindow ? win(name) : 'fenêtre fermée';
}
function hud (name) {
  const bot = b(name);
  const out = [];
  const h = bot.tablist && bot.tablist.header ? bot.tablist.header.toString() : '';
  const f = bot.tablist && bot.tablist.footer ? bot.tablist.footer.toString() : '';
  out.push('TAB HEADER ' + JSON.stringify(h));
  out.push('TAB FOOTER ' + JSON.stringify(f));
  for (const bb of Object.values(bot.bossBars)) out.push(`BOSSBAR ${bb.title.toString()} health ${bb.health.toFixed(2)} color ${bb.color}`);
  const sb = bot.scoreboard && bot.scoreboard.sidebar;
  if (sb) {
    out.push("SIDEBAR " + (typeof sb.title === "string" ? sb.title : flat(sb.title.json || sb.title)));
    for (const it of sb.items) out.push(`   ${it.value} ${it.displayName ? it.displayName.toString() : it.name}`);
  } else out.push('SIDEBAR none');
  return out.join('\n');
}
function inv (name) {
  return b(name).inventory.slots.map((it, i) => it ? `${i}:${it.name}x${it.count}` : null).filter(Boolean).join(', ');
}
function msgs (name, n = 30) {
  return b(name).log.slice(-n).map((e) => `${e.kind} ${e.text}`).join('\n');
}
function clearMsgs (name) { b(name).log.length = 0; return 'ok'; }
async function clickCb (name, label) {
  const bot = b(name);
  for (let i = bot.log.length - 1; i >= 0; i--) {
    if (!bot.log[i].json) continue;
    const c = clicks(bot.log[i].json).find((x) => x.text.includes(label) && x.cmd);
    if (c) { bot.chat(c.cmd.startsWith('/') ? c.cmd : '/' + c.cmd); await sleep(800); return 'clicked ' + c.cmd; }
  }
  return 'callback introuvable : ' + label;
}
async function chat (name, m) { b(name).chat(m); await sleep(800); return 'ok'; }
function entities (name, max = 12) {
  const bot = b(name);
  return Object.values(bot.entities).filter((e) => e !== bot.entity && e.position.distanceTo(bot.entity.position) < max)
    .map((e) => `#${e.id} ${e.name || e.type} ${e.username || ''} ${e.position.x.toFixed(2)},${e.position.y.toFixed(2)},${e.position.z.toFixed(2)}`).join('\n');
}
async function useEntity (name, id, sneaking = false) {
  const bot = b(name);
  const e = bot.entities[id];
  if (!e) return 'entité absente';
  await bot.lookAt(e.position.offset(0, 1.6, 0), true);
  await sleep(300);
  bot._client.write('use_entity', { target: e.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking });
  await sleep(1500);
  return 'ok';
}
const ctx = { require, bots, b, join, quit, open, win, lore, click, hud, inv, msgs, clearMsgs, clickCb, chat, entities, useEntity, sleep, Vec3, rcon, flat, clicks, itemLabel, loreOf };

const AsyncFunction = Object.getPrototypeOf(async function () {}).constructor;
net.createServer({ allowHalfOpen: true }, (sock) => {
  let buf = '';
  sock.on('data', (d) => { buf += d.toString(); });
  sock.on('end', async () => {
    let out;
    try {
      const fn = new AsyncFunction(...Object.keys(ctx), buf.includes('return') ? buf : 'return (' + buf + ')');
      const r = await fn(...Object.values(ctx));
      out = typeof r === 'string' ? r : JSON.stringify(r, null, 1);
    } catch (e) { out = 'EXC ' + (e && e.stack ? e.stack : e); }
    try { sock.end(String(out) + '\n'); } catch (e) { /* client parti */ }
  });
}).listen(CTRL, '127.0.0.1', () => console.log('CTRL listening', CTRL));
process.on('unhandledRejection', (e) => console.log('UNHANDLED', e && e.message));
