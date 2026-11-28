// Filtre d'insultes hors du chat : panneau, livre, renommage à l'enclume (censurés, alerte aux modérateurs).
// Usage : node social-filter.js <port-jeu> <port-rcon>
const { Vec3 } = require('vec3');
const { rcon } = require('./rcon-client');
const L = require('./social-lib');

const { sleep, check, has, lines } = L;
const port = parseInt(process.argv[2] || '25654');
const rconPort = parseInt(process.argv[3] || '25754');
const NAME = 'Ecrivain';
const MOD = 'Moderateur';

async function main() {
  const r = await rcon(rconPort, 'test');
  const bot = await L.makeBot(port, NAME);
  const mod = await L.makeBot(port, MOD);
  await sleep(2000);
  await r.cmd(`op ${MOD}`);
  await r.cmd(`deop ${NAME}`);
  await r.cmd(`gamemode creative ${NAME}`);
  await r.cmd(`clear ${NAME}`);
  await r.cmd(`tp ${NAME} 1000.5 120 1000.5`);
  await r.cmd(`tp ${MOD} 1003.5 120 1000.5`);
  await r.cmd('fill 998 118 998 1004 118 1004 minecraft:stone');
  await sleep(2500);

  // ── panneau ──
  await r.cmd('setblock 1000 119 1002 minecraft:oak_sign');
  await sleep(800);
  const signPos = new Vec3(1000, 119, 1002);
  await bot.lookAt(signPos.offset(0.5, 0.5, 0.5));
  await sleep(300);
  let t = Date.now();
  await bot.activateBlock(bot.blockAt(signPos)).catch((e) => console.log('ACTIVATE', e.message));
  await sleep(600);
  bot.updateSign(bot.blockAt(signPos), 'Ici vit un\nconnard\nbonne journée');
  await sleep(1200);
  let out = await r.cmd('data get block 1000 119 1002 front_text.messages');
  console.log('  panneau : ' + out.trim());
  check(/\*\*\*/.test(out) && !/connard/.test(out) && /bonne journée/.test(out), 'panneau : l\'insulte est censurée, le reste intact');
  check(has(mod, /Filtre.*Ecrivain.*\[panneau\] connard/, t), 'panneau : alerte aux modérateurs', lines(mod, t).join(' | '));

  // ── livre ──
  await r.cmd(`give ${NAME} minecraft:writable_book 1`);
  await sleep(800);
  const slot = bot.inventory.items().find((i) => i.name === 'writable_book');
  t = Date.now();
  if (slot) {
    await bot.writeBook(slot.slot, ['Journal de bord', 'Le marchand est un sale connard', 'fin']).catch((e) => console.log('BOOK', e.message));
    await sleep(1200);
  }
  out = await r.cmd(`data get entity ${NAME} Inventory[{id:"minecraft:writable_book"}].components."minecraft:writable_book_content".pages`);
  console.log('  livre : ' + out.trim().slice(0, 200));
  check(/\*\*\*/.test(out) && !/connard/.test(out) && /Journal de bord/.test(out), 'livre : la page est censurée, les autres intactes');

  // ── enclume ──
  await r.cmd('setblock 1002 119 1000 minecraft:anvil');
  await r.cmd(`gamemode survival ${NAME}`);
  await r.cmd(`xp add ${NAME} 30 levels`);
  await r.cmd(`give ${NAME} minecraft:iron_sword 1`);
  await sleep(1000);
  let anvilTested = false;
  try {
    const anvilBlock = bot.findBlock({ matching: (b) => /anvil/.test(b.name), maxDistance: 6 });
    const sword = bot.inventory.items().find((i) => i.name === 'iron_sword');
    if (anvilBlock && sword) {
      await bot.lookAt(anvilBlock.position.offset(0.5, 0.5, 0.5));
      await sleep(300);
      const anvil = await bot.openAnvil(anvilBlock);
      await anvil.rename(sword, 'Épée du connard');
      await sleep(800);
      anvil.close();
      anvilTested = true;
    }
  } catch (e) { console.log('  enclume : ' + e.message); }
  await sleep(800);
  if (anvilTested) {
    out = await r.cmd(`data get entity ${NAME} Inventory[{id:"minecraft:iron_sword"}].components."minecraft:custom_name"`);
    console.log('  épée : ' + out.trim());
    check(/\*\*\*/.test(out) && !/connard/.test(out), 'enclume : le nom donné est censuré', out.trim());
  } else {
    // mineflayer (protocole 1.20.4 traduit par ViaBackwards) ne voit pas toujours l'enclume posée par RCON
    console.log('NON TESTÉ  enclume : enclume ou épée introuvable côté bot (à vérifier à la main)');
  }

  bot.quit();
  mod.quit();
  await sleep(500);
  r.close();
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 90000);
