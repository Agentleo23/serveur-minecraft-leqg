// Inventaire des ressources de la zone libre de départ (équilibrage) : bûches, eau, sable, gravier,
// argile, minerais visibles, animaux… par chunk libéré, vu par un bot spectateur.
// Usage : PORT=25652 RCON=25752 node brume-equilibre-ressources.js <cxCentre> <czCentre> [rayon=1]
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, Vec3 } = L;

const NAME = process.env.BOT || 'BotInventaire';
const [cx0, cz0] = [parseInt(process.argv[2]), parseInt(process.argv[3])];
const R = parseInt(process.argv[4] || '1');

const GROUPS = {
  bois: (n) => /_log$|_stem$|_wood$|_hyphae$/.test(n) && !/stripped/.test(n),
  feuilles: (n) => /_leaves$/.test(n),
  eau: (n) => n === 'water',
  lave: (n) => n === 'lava',
  sable: (n) => n === 'sand' || n === 'red_sand',
  gravier: (n) => n === 'gravel',
  argile: (n) => n === 'clay',
  canne: (n) => n === 'sugar_cane',
  charbon: (n) => /coal_ore$/.test(n),
  fer: (n) => /iron_ore$/.test(n),
  cuivre: (n) => /copper_ore$/.test(n),
  fleurs: (n) => ['dandelion', 'poppy', 'blue_orchid', 'allium', 'azure_bluet', 'red_tulip', 'orange_tulip', 'white_tulip', 'pink_tulip', 'oxeye_daisy', 'cornflower', 'lily_of_the_valley', 'pink_petals', 'sunflower', 'lilac', 'rose_bush', 'peony'].includes(n)
};

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  rcon(`gamemode spectator ${NAME}`);
  const bx = cx0 * 16 + 8; const bz = cz0 * 16 + 8;
  rcon(`tp ${NAME} ${bx} 100 ${bz}`);
  await sleep(9000); // laisser arriver les chunks
  const counts = {};
  const perChunk = {};
  for (let cx = cx0 - R; cx <= cx0 + R; cx++) {
    for (let cz = cz0 - R; cz <= cz0 + R; cz++) {
      const c = {};
      for (let x = cx * 16; x < cx * 16 + 16; x++) {
        for (let z = cz * 16; z < cz * 16 + 16; z++) {
          for (let y = -63; y < 140; y++) {
            const b = bot.blockAt(new Vec3(x, y, z));
            if (!b) continue;
            for (const [g, f] of Object.entries(GROUPS)) {
              if (f(b.name)) { c[g] = (c[g] || 0) + 1; counts[g] = (counts[g] || 0) + 1 }
            }
          }
        }
      }
      perChunk[`${cx},${cz}`] = c;
    }
  }
  const animals = {};
  for (const e of Object.values(bot.entities)) {
    if (!e.position || e === bot.entity) continue;
    const ecx = Math.floor(e.position.x / 16); const ecz = Math.floor(e.position.z / 16);
    if (Math.abs(ecx - cx0) <= R && Math.abs(ecz - cz0) <= R) animals[e.name] = (animals[e.name] || 0) + 1;
  }
  console.log('Par chunk :');
  for (const [k, v] of Object.entries(perChunk)) console.log(`  ${k} ${JSON.stringify(v)}`);
  console.log('TOTAL', JSON.stringify(counts));
  console.log('ENTITÉS', JSON.stringify(animals));
  bot.quit();
  setTimeout(() => process.exit(0), 300);
})();
setTimeout(() => { console.log('TIMEOUT'); process.exit(4) }, 120000);
