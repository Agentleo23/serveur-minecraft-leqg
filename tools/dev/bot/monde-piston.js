// Quêtes « miner » et pistons : un minerai POSÉ par un joueur, poussé ou tiré par un piston (même dans le chunk
// voisin), reste un bloc posé et ne compte pas quand on le casse ; un minerai naturel compte toujours.
// Usage : node monde-piston.js <port> <rcon> <x> <y> <z> [pseudo]
//   x y z = case de départ du minerai poussé, hors du Sanctuaire, dans la zone libérée, avec z au bord sud d'un chunk
//   (z ≡ 15 modulo 16) : le piston le pousse vers le sud, dans le chunk suivant. Chapitre ≥ 2 (Bram).
//   Le script pose une plateforme, impose à Bram la quête « bram-larmes-du-monde » (minerai de diamant) et lit
//   l'avancement avec « leqg quete bram info ».
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { rcon } = require('./rcon-client');

const [port, rconPort, x, y, z] = process.argv.slice(2, 7).map(Number);
const name = process.argv[7] || 'Mineur';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const t0 = Date.now();
const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(1).padStart(6) + 's', ...a);
const results = [];
function check (label, ok, detail) {
  results.push({ label, ok });
  log((ok ? 'PASS ' : 'FAIL ') + label + (detail ? ' — ' + detail : ''));
}

const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
bot.on('messagestr', (m, pos) => { if (pos !== 'game_info') log('CHAT', m); });
bot.on('kicked', (r) => { log('KICK', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => log('ERREUR', e.message));

let R;
async function cmd (c) {
  const out = (await R.cmd(c)).trim();
  log('RCON', c, '→', out.split('\n').join(' | ').slice(0, 220));
  return out;
}
async function progress () {
  const out = await cmd('leqg quete bram info');
  const m = out.match(/Minerai de diamant\s*:\s*(\d+)\s*\/\s*(\d+)/);
  return m ? parseInt(m[1]) : -1;
}
async function equip (item) {
  const it = bot.inventory.items().find((i) => i.name === item);
  if (it) await bot.equip(it, 'hand');
  await sleep(250);
}
/** Le bot pose un minerai de diamant sur le bloc en dessous de (px, py, pz). */
async function placeOre (px, py, pz) {
  await equip('diamond_ore');
  const below = bot.blockAt(new Vec3(px, py - 1, pz));
  await bot.lookAt(below.position.offset(0.5, 1, 0.5), true);
  await sleep(300);
  try {
    await bot.placeBlock(below, new Vec3(0, 1, 0));
  } catch (e) {
    log('pose :', e.message);
  }
  await sleep(600);
  const b = bot.blockAt(new Vec3(px, py, pz));
  return b && b.name === 'diamond_ore';
}
async function mine (px, py, pz) {
  await equip('diamond_pickaxe');
  const b = bot.blockAt(new Vec3(px, py, pz));
  if (!b || b.name !== 'diamond_ore') { log('pas de minerai en', px, py, pz, b && b.name); return false; }
  try { await bot.dig(b, true); } catch (e) { log('minage :', e.message); }
  await sleep(800);
  return true;
}

bot.once('spawn', async () => {
  try {
    R = await rcon(rconPort, 'test');
    await cmd(`op ${name}`);
    await cmd('difficulty peaceful');
    await cmd('leqg debug monde on');
    await cmd(`gamemode survival ${name}`);
    await cmd(`fill ${x - 3} ${y - 1} ${z - 8} ${x + 3} ${y - 1} ${z + 3} stone`);
    await cmd(`fill ${x - 3} ${y} ${z - 8} ${x + 3} ${y + 3} ${z + 3} air`);
    await cmd(`clear ${name}`);
    await cmd(`give ${name} diamond_pickaxe`);
    await cmd(`give ${name} diamond_ore 4`);
    await cmd('leqg quete bram definir bram-larmes-du-monde');
    await cmd(`tp ${name} ${x + 2.5} ${y} ${z - 2.5}`);
    await sleep(2500);
    const p0 = await progress();
    check('Quête de Bram « miner » active', p0 === 0, 'avancement ' + p0);

    // A. Minerai posé, poussé vers le sud par un piston, dans le chunk voisin
    check('A. minerai posé par le bot', await placeOre(x, y, z));
    await cmd(`setblock ${x} ${y} ${z - 1} piston[facing=south]`);
    await cmd(`setblock ${x} ${y} ${z - 2} redstone_block`);
    await sleep(1200);
    const moved = bot.blockAt(new Vec3(x, y, z + 1));
    check('A. le piston a poussé le minerai dans le chunk suivant', moved && moved.name === 'diamond_ore',
      `chunk ${z >> 4} → ${(z + 1) >> 4}`);
    await mine(x, y, z + 1);
    check('A. casser le minerai poussé ne fait PAS avancer la quête', (await progress()) === p0);

    // B. Minerai posé, poussé vers l'est puis tiré vers l'ouest par un piston collant
    const zb = z - 5;
    check('B. minerai posé par le bot', await placeOre(x, y, zb));
    await cmd(`setblock ${x - 1} ${y} ${zb} sticky_piston[facing=east]`);
    await cmd(`setblock ${x - 2} ${y} ${zb} redstone_block`);
    await sleep(1200);
    const pushed = bot.blockAt(new Vec3(x + 1, y, zb));
    check('B. poussé vers l\'est', pushed && pushed.name === 'diamond_ore');
    await cmd(`setblock ${x - 2} ${y} ${zb} air`);
    await sleep(1200);
    const back = bot.blockAt(new Vec3(x, y, zb));
    check('B. puis tiré vers l\'ouest (piston collant)', back && back.name === 'diamond_ore');
    await mine(x, y, zb);
    check('B. casser le minerai tiré ne fait PAS avancer la quête', (await progress()) === p0);

    // C. Témoin : un minerai qui n'a pas été posé par un joueur compte toujours
    await cmd(`setblock ${x + 2} ${y} ${zb} diamond_ore`);
    await sleep(500);
    await mine(x + 2, y, zb);
    check('C. un minerai « naturel » compte (+1)', (await progress()) === p0 + 1);

    await cmd(`fill ${x - 3} ${y} ${z - 8} ${x + 3} ${y + 3} ${z + 3} air`);
    await cmd('leqg debug monde off');
    await cmd('difficulty normal');
  } catch (e) {
    log('EXCEPTION', e.stack);
    check('scénario sans exception', false, e.message);
  }
  const fails = results.filter((r) => !r.ok).length;
  console.log(`\n=== pistons et quêtes « miner » : ${results.length - fails}/${results.length} vérifications OK ===`);
  if (R) R.close();
  bot.quit();
  setTimeout(() => process.exit(fails ? 1 : 0), 500);
});
setTimeout(() => { log('DÉLAI DÉPASSÉ'); process.exit(4); }, 150000);
