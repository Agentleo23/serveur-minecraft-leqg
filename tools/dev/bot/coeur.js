// Bot de test du module progression : clic droit sur le Cœur, lecture du menu, clics.
// Usage : node coeur.js <port> <pseudo> <x> <y> <z> [actions...]
//   x y z  = bloc du Cœur ; actions = suite de « clic:<slot> », « attendre:<ms> », « fermer », « ouvrir »
// Exemple : node coeur.js 25611 BotTest -456 65 242 ouvrir clic:40 attendre:1000 fermer
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');

const [port, name, x, y, z, ...actions] = process.argv.slice(2);
const bot = mineflayer.createBot({ host: '127.0.0.1', port: parseInt(port), username: name || 'BotTest',
  version: '1.20.4', auth: 'offline' });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function itemLabel(it) {
  if (!it) return '-';
  let n = it.customName || '';
  try { n = n ? JSON.stringify(JSON.parse(n)).slice(0, 120) : ''; } catch (e) { /* texte brut */ }
  return `${it.name}x${it.count}${n ? ' ' + n : ''}`;
}

function dumpWindow(w, slots) {
  console.log('WINDOW', w.type, JSON.stringify(w.title).slice(0, 120));
  for (const s of slots) console.log(`  slot ${s}: ${itemLabel(w.slots[s])}`);
}

const bossBars = {};
bot.on('bossBarCreated', (b) => { bossBars[b.entityUUID] = b; });
bot.on('bossBarUpdated', (b) => { bossBars[b.entityUUID] = b; });
bot.on('bossBarDeleted', (b) => { delete bossBars[b.entityUUID]; });
bot.on('messagestr', (m) => console.log('MSG', m));
bot.on('title', (t, type) => console.log('TITLE', type, typeof t === 'string' ? t.slice(0, 160) : JSON.stringify(t).slice(0, 160)));
bot.on('kicked', (r) => { console.log('KICKED', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => { console.log('ERROR', e.message); process.exit(3); });

bot.once('spawn', async () => {
  console.log('SPAWN', bot.entity.position.toString());
  await sleep(2500);
  const target = new Vec3(parseInt(x), parseInt(y), parseInt(z));
  for (const a of actions) {
    if (a === 'ouvrir') {
      const block = bot.blockAt(target);
      console.log('BLOCK', block ? block.name : 'null', 'dist', bot.entity.position.distanceTo(target.offset(0.5, 0.5, 0.5)).toFixed(1));
      await bot.lookAt(target.offset(0.5, 0.5, 0.5));
      const opened = new Promise((res) => bot.once('windowOpen', res));
      await bot.activateBlock(block);
      const w = await Promise.race([opened, sleep(4000).then(() => null)]);
      if (!w) { console.log('NO WINDOW'); continue; }
      await sleep(300);
      dumpWindow(bot.currentWindow, [4, 13, 19, 20, 21, 22, 23, 24, 25, 40, 45, 47, 49, 51, 53]);
    } else if (a.startsWith('clic:')) {
      const slot = parseInt(a.slice(5));
      if (!bot.currentWindow) { console.log('NO WINDOW FOR CLICK'); continue; }
      await bot.clickWindow(slot, 0, 0).catch((e) => console.log('CLICK ERR', e.message));
      await sleep(600);
      if (bot.currentWindow) dumpWindow(bot.currentWindow, [13, 19, 20, 21, 22, 23, 24, 25, 40, 53]);
    } else if (a.startsWith('attendre:')) {
      await sleep(parseInt(a.slice(9)));
    } else if (a === 'fenetre') {
      if (bot.currentWindow) dumpWindow(bot.currentWindow, [4, 13, 20, 22, 24, 40, 53]);
      else console.log('NO WINDOW');
    } else if (a === 'fermer') {
      if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
    } else if (a === 'hud') {
      const h = bot.tablist && bot.tablist.header ? bot.tablist.header.toString() : '';
      const f = bot.tablist && bot.tablist.footer ? bot.tablist.footer.toString() : '';
      console.log('TAB HEADER', JSON.stringify(h));
      console.log('TAB FOOTER', JSON.stringify(f));
      for (const b of Object.values(bossBars)) console.log('BOSSBAR', b.title.toString(), 'health', b.health.toFixed(2), 'color', b.color);
      const sb = bot.scoreboard && bot.scoreboard.sidebar;
      if (sb) {
        console.log('SIDEBAR', sb.title);
        for (const it of sb.items) console.log('  ', it.value, it.displayName ? it.displayName.toString() : it.name);
      } else console.log('SIDEBAR none');
    } else if (a === 'inventaire') {
      console.log('INV', bot.inventory.items().map((i) => `${i.name}x${i.count}`).join(', '));
    } else if (a.startsWith('casser:')) {
      // casser:dx,dy,dz (relatif au Cœur) puis vérifier que le bloc est toujours là
      const [dx, dy, dz] = a.slice(7).split(',').map((n) => parseInt(n));
      const b = bot.blockAt(target.offset(dx, dy, dz));
      console.log('DIG', b ? b.name : 'null');
      // si le serveur annule la casse, mineflayer attendrait indéfiniment : délai maximal de 5 s
      try {
        await Promise.race([bot.dig(b, true), sleep(5000).then(() => { bot.stopDigging(); throw new Error('délai dépassé'); })]);
      } catch (e) { console.log('DIG ERR', e.message); }
      await sleep(800);
      const after = bot.blockAt(target.offset(dx, dy, dz));
      console.log('AFTER DIG', after ? after.name : 'null');
    } else if (a.startsWith('poser:')) {
      // poser:dx,dy,dz (bloc de référence sous la cible) avec l'objet en main
      const [dx, dy, dz] = a.slice(6).split(',').map((n) => parseInt(n));
      const ref = bot.blockAt(target.offset(dx, dy, dz));
      const item = bot.inventory.items().find((i) => i.name === 'dirt');
      if (item) await bot.equip(item, 'hand');
      try { await bot.placeBlock(ref, new Vec3(0, 1, 0)); } catch (e) { console.log('PLACE ERR', e.message); }
      await sleep(800);
      const above = bot.blockAt(target.offset(dx, dy + 1, dz));
      console.log('AFTER PLACE', above ? above.name : 'null');
    } else if (a.startsWith('oeil:')) {
      // oeil:dx,dy,dz (relatif au Cœur) : pose un œil de l'Ender dans le cadre visé
      const [dx, dy, dz] = a.slice(5).split(',').map((n) => parseInt(n));
      const frame = bot.blockAt(target.offset(dx, dy, dz));
      const eye = bot.inventory.items().find((i) => i.name === 'ender_eye');
      if (!eye) { console.log('PAS D\'ŒIL'); continue; }
      await bot.equip(eye, 'hand');
      await bot.lookAt(frame.position.offset(0.5, 0.9, 0.5));
      try { await bot.activateBlock(frame, new Vec3(0, 1, 0)); } catch (e) { console.log('EYE ERR', e.message); }
      await sleep(400);
      const after = bot.blockAt(target.offset(dx, dy, dz));
      console.log('FRAME', dx, dz, after.name, JSON.stringify(after.getProperties()));
    } else if (a.startsWith('chat:')) {
      bot.chat(a.slice(5).replace(/_/g, ' '));
      await sleep(800);
    }
  }
  await sleep(1500);
  console.log('INV', bot.inventory.items().map((i) => `${i.name}x${i.count}`).join(', '));
  bot.quit();
});
bot.on('end', () => { console.log('END'); process.exit(0); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 90000);
