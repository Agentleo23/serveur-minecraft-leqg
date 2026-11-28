// Les Gardiens après un changement du récit : dialogue d'Elya (salutation, options, « Parler »), quête de Sila,
// boutique d'Orvin (fenêtre d'échange et ses offres), /quetes.
// Usage : node monde-gardiens.js <port-jeu> <port-rcon> <x> <y> <z> <fichier-sortie>
//   x y z = centre du sol du Sanctuaire (« leqg info »). Le bot est op et téléporté au Sanctuaire.
const fs = require('fs');
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { rcon } = require('./rcon-client');

const [port, rconPort, sx, sy, sz] = process.argv.slice(2, 7).map(Number);
const outFile = process.argv[7] || 'gardiens.txt';
fs.writeFileSync(outFile, '');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const out = (s) => fs.appendFileSync(outFile, s + '\n');
const ANCH = { oracle: [-3.5, 1, -5.5], eclaireuse: [-5.5, 1, -1.5], forgeron: [6.5, 1, -1.5], marchand: [5.5, 1, 4.5] };
const clicks = [];

function clicksOf (node, acc = []) {
  if (!node || typeof node !== 'object') return acc;
  if (Array.isArray(node)) { node.forEach((n) => clicksOf(n, acc)); return acc; }
  const ce = node.clickEvent || node.click_event;
  if (ce) acc.push({ text: (node.text || node[''] || '').toString(), cmd: ce.value || ce.command });
  if (node.extra) clicksOf(node.extra, acc);
  return acc;
}

const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: 'Gardien_Test', version: '1.20.4', auth: 'offline' });
bot.on('message', (json, pos) => {
  if (pos === 'game_info') return;
  const cl = clicksOf(json.json || json);
  cl.forEach((c) => clicks.push(c));
  out('[CHAT] ' + json.toString() + (cl.length ? '   {clics: ' + cl.map((c) => c.text).join(' | ') + '}' : ''));
});
bot.on('windowOpen', (w) => {
  out('[FENÊTRE] ' + w.type + ' « ' + (typeof w.title === 'string' ? w.title : JSON.stringify(w.title)).slice(0, 80) + ' »');
});
bot._client.on('trade_list', (d) => {
  out('[OFFRES D\'ORVIN] ' + d.trades.length + ' échanges : ' + d.trades.map((t) => {
    const name = (it) => it && (it.itemId !== undefined ? bot.registry.items[it.itemId]?.name : it.name) + ' x' + (it.itemCount || it.count || 1);
    return name(t.inputItem1) + (t.inputItem2 && (t.inputItem2.itemCount || t.inputItem2.present) ? ' + ' + name(t.inputItem2) : '') + ' → ' + name(t.outputItem);
  }).join(' ; '));
});

function npc (id) {
  const a = ANCH[id];
  const p = new Vec3(sx + a[0], sy + a[1], sz + a[2]);
  return Object.values(bot.entities).filter((e) => e !== bot.entity && e.position.distanceTo(p) < 3 && e.name !== 'item')
    .sort((x, y) => x.position.distanceTo(p) - y.position.distanceTo(p))[0];
}
let R = null; // client RCON
async function rightClick (id) {
  // se placer à 2 blocs du Gardien, côté centre (portée d'interaction et distance de la boutique)
  const a = ANCH[id];
  const len = Math.hypot(a[0], a[2]);
  const px = sx + a[0] - 2 * a[0] / len; const pz = sz + a[2] - 2 * a[2] / len;
  await R.cmd(`tp Gardien_Test ${px.toFixed(2)} ${sy + 1} ${pz.toFixed(2)}`);
  await sleep(1200);
  const e = npc(id);
  if (!e) { out('[ERREUR] Gardien introuvable : ' + id); return false; }
  await bot.lookAt(e.position.offset(0, 1.6, 0), true);
  await sleep(300);
  bot._client.write('use_entity', { target: e.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking: false });
  return true;
}
async function click (label) {
  const c = [...clicks].reverse().find((x) => x.text.includes(label));
  if (!c) { out('[ERREUR] option introuvable : ' + label); return; }
  out('[CLIC] ' + c.text);
  bot.chat(c.cmd.startsWith('/') ? c.cmd : '/' + c.cmd);
}

bot.once('spawn', async () => {
  const r = await rcon(rconPort, 'test');
  R = r;
  await r.cmd('op Gardien_Test');
  await r.cmd('gamemode survival Gardien_Test');
  await r.cmd(`tp Gardien_Test ${sx + 0.5} ${sy + 1} ${sz + 0.5}`);
  await sleep(5000);
  out('════ Elya : clic droit ════');
  await rightClick('oracle'); await sleep(2500);
  out('════ Elya : « Parler » ════');
  await click('Parler'); await sleep(6000);
  out('════ Sila : clic droit puis « Quête » ════');
  await rightClick('eclaireuse'); await sleep(2000);
  await click('Quête'); await sleep(4000);
  out('════ Orvin : /leqg marchand venir puis clic droit ════');
  out('(RCON) ' + (await r.cmd('leqg marchand venir')).trim());
  await sleep(3000);
  await rightClick('marchand'); await sleep(3000);
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  out('════ /quetes ════');
  bot.chat('/quetes'); await sleep(2500);
  out('(RCON) ' + (await r.cmd('leqg marchand partir')).trim());
  r.close();
  out('[FIN]');
  bot.quit();
  setTimeout(() => process.exit(0), 500);
});
bot.on('kicked', (k) => out('[KICK] ' + JSON.stringify(k)));
bot.on('error', (e) => out('[ERREUR] ' + e.message));
