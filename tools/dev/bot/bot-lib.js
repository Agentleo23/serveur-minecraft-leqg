// Outils communs des scénarios de bots (mineflayer + RCON par tools/dev/rcon.py).
// Variables d'environnement : PORT (jeu), RCON (port RCON), BOT (pseudo).
const { execFileSync } = require('child_process');
const path = require('path');
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');

const PORT = parseInt(process.env.PORT || '25612');
const RCON = parseInt(process.env.RCON || '25712');
const RCON_PY = path.join(__dirname, '..', 'rcon.py');

const results = [];
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function rcon (...cmds) {
  const out = execFileSync('python3', [RCON_PY, '--port', String(RCON), ...cmds], { encoding: 'utf8' });
  return out;
}

function check (name, ok, detail = '') {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' — ' + detail : ''}`);
  return ok;
}

function summary () {
  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} réussis ===`);
  for (const f of failed) console.log(`  ÉCHEC : ${f.name} ${f.detail}`);
  return failed.length;
}

/** Position du joueur côté SERVEUR (data get entity). */
function serverPos (name) {
  const out = rcon(`data get entity ${name} Pos`);
  const m = out.match(/\[(-?[\d.E-]+)d, (-?[\d.E-]+)d, (-?[\d.E-]+)d\]/);
  if (!m) return null;
  return new Vec3(parseFloat(m[1]), parseFloat(m[2]), parseFloat(m[3]));
}

function serverDim (name) {
  const out = rcon(`data get entity ${name} Dimension`);
  const m = out.match(/"(minecraft:[a-z_]+)"/);
  return m ? m[1] : null;
}

const chunk = (v) => Math.floor(v / 16);

function createBot (name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: '1.20.4', auth: 'offline' });
  bot.inbox = [];
  bot.actionBars = [];
  bot.on('messagestr', (m, pos) => {
    if (pos === 'game_info') bot.actionBars.push(m)
    else bot.inbox.push(m)
    if (process.env.VERBOSE) console.log(`   [${name}${pos === 'game_info' ? ' AB' : ''}] ${m}`);
  });
  bot.on('actionBar', (msg) => { bot.actionBars.push(msg.toString()) });
  // mineflayer ne traite pas le paquet « action_bar » (1.17+) : on le décode nous-mêmes
  bot._client.on('action_bar', (d) => {
    try {
      const ChatMessage = require('prismarine-chat')(bot.registry);
      const m = ChatMessage.fromNotch(d.text).toString();
      bot.actionBars.push(m);
      if (process.env.VERBOSE) console.log(`   [${name} AB] ${m}`);
    } catch (e) { bot.actionBars.push(JSON.stringify(d.text)) }
  });
  bot.on('kicked', (r) => { console.log('KICKED', JSON.stringify(r)) });
  bot.on('error', (e) => { console.log('ERROR', e.message) });
  return bot;
}

function waitSpawn (bot, timeout = 30000) {
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => reject(new Error('spawn timeout')), timeout);
    bot.once('spawn', () => { clearTimeout(t); resolve() });
  });
}

async function waitFor (pred, timeout = 5000, step = 100) {
  const end = Date.now() + timeout;
  while (Date.now() < end) {
    if (pred()) return true;
    await sleep(step);
  }
  return pred();
}

/** Téléporte le bot sur le sol à (x, z) en regardant dans la direction yaw (degrés Minecraft). */
async function tpGround (bot, x, z, yaw = 0) {
  rcon(`execute in minecraft:overworld positioned ${x} 0 ${z} positioned over motion_blocking_no_leaves run tp ${bot.username} ~ ~ ~ ${yaw} 0`);
  await sleep(700);
  await waitFor(() => bot.entity && Math.abs(bot.entity.position.x - x) < 1.5 && Math.abs(bot.entity.position.z - z) < 1.5, 3000);
  await sleep(500);
}

/** Marche (et éventuellement sprinte/saute) vers une cible pendant ms millisecondes. */
async function walkTowards (bot, target, ms, { sprint = false, jump = false } = {}) {
  await bot.lookAt(target, true);
  bot.setControlState('forward', true);
  bot.setControlState('sprint', sprint);
  bot.setControlState('jump', jump);
  const end = Date.now() + ms;
  let maxX = -Infinity; let maxZ = -Infinity; let minX = Infinity; let minZ = Infinity;
  while (Date.now() < end) {
    await bot.lookAt(target, true);
    const p = bot.entity.position;
    maxX = Math.max(maxX, p.x); maxZ = Math.max(maxZ, p.z); minX = Math.min(minX, p.x); minZ = Math.min(minZ, p.z);
    await sleep(50);
  }
  bot.clearControlStates();
  await sleep(600);
  return { maxX, maxZ, minX, minZ };
}

module.exports = { rcon, check, summary, serverPos, serverDim, chunk, createBot, waitSpawn, waitFor, tpGround, walkTowards, sleep, Vec3, results };
