// Montures, véhicules et vol rapide contre la Brume (bot en survie + RCON), au bord est de la zone du Sanctuaire.
// Usage : PORT=25663 RCON=25763 node brume-montures.js [cheval] [pousse] [tp] [wagonnet] [monter] [elytres]
//   cheval   : cheval apprivoisé et sellé, piloté par le joueur (paquets vehicle_move comme un vrai client) vers la Brume ;
//   pousse   : cheval sauvage (le joueur n'est que passager) lancé vers la Brume (Motion) ;
//   tp       : cheval monté téléporté dans la Brume par commande ;
//   wagonnet : wagonnet occupé téléporté dans la Brume par commande ;
//   monter   : monter sur un cheval qui est dans la Brume ;
//   elytres  : vrai vol plané (élytres + fusées) droit sur la Brume.
// Attendu : le joueur ne reste jamais dans la Brume (repoussé tout de suite, ou ramené en 1 à 2 s) et, si possible,
// garde sa monture.
const L = require('./brume-lib');
const { rcon, check, serverPos, createBot, waitSpawn, sleep, Vec3 } = L;

const NAME = process.env.BOT || 'BotMonture';
let bot;
const G = {};
const fmt = (p) => p ? `(${p.x.toFixed(2)}, ${p.y.toFixed(2)}, ${p.z.toFixed(2)})` : 'null';
const free = (p) => p && Math.floor(p.x / 16) <= G.eastChunk && p.x >= G.minX && p.z >= G.minZ && p.z < G.maxZ;
const saw = (re) => bot.inbox.some((m) => re.test(m)) || bot.actionBars.some((m) => re.test(m));
const clearMsgs = () => { bot.inbox.length = 0; bot.actionBars.length = 0 };

function entityPos (sel) {
  const out = rcon(`data get entity @e[${sel},limit=1] Pos`);
  const m = out.match(/\[(-?[\d.E-]+)d, (-?[\d.E-]+)d, (-?[\d.E-]+)d\]/);
  return m ? new Vec3(parseFloat(m[1]), parseFloat(m[2]), parseFloat(m[3])) : null;
}
const riding = () => {
  const out = rcon(`data get entity ${NAME} RootVehicle.Entity.id`);
  const m = out.match(/"(minecraft:[a-z_]+)"/);
  return m ? m[1] : null;
};

function geometry () {
  const info = rcon('leqg sanctuaire info');
  const m = info.match(/centre (-?\d+) (-?\d+) (-?\d+) \(chunk (-?\d+), (-?\d+)\)/);
  if (!m) throw new Error('Sanctuaire introuvable : ' + info);
  const [cx, cy, cz, ccx, ccz] = m.slice(1).map(Number);
  G.eastChunk = ccx + 1; // zone de départ 3×3 : le bord est est à x = (ccx + 2) × 16
  G.edge = (ccx + 2) * 16;
  G.minX = (ccx - 1) * 16;
  G.minZ = (ccz - 1) * 16;
  G.maxZ = (ccz + 2) * 16;
  G.y = cy + 1;
  G.z = (ccz + 1) * 16 + 8; // bande d'essai au sud-est, hors de la zone protégée du Sanctuaire
  console.log('géométrie', JSON.stringify(G), 'centre', cx, cz);
}

function arena () {
  const { edge, y, z } = G;
  rcon(`forceload add ${edge - 24} ${z - 8} ${edge + 24} ${z + 8}`);
  rcon(`fill ${edge - 20} ${y - 1} ${z - 6} ${edge + 20} ${y - 1} ${z + 6} minecraft:grass_block`,
    `fill ${edge - 20} ${y} ${z - 6} ${edge + 20} ${y + 10} ${z + 6} minecraft:air`,
    'kill @e[tag=brumetest]');
}

async function setup () {
  rcon(`gamemode survival ${NAME}`, `effect give ${NAME} minecraft:resistance infinite 255 true`,
    `effect give ${NAME} minecraft:saturation infinite 255 true`, `clear ${NAME}`, `ride ${NAME} dismount`);
  await sleep(300);
}

async function summonHorse (x, tame) {
  const nbt = tame ? '{Tame:1b,Tags:["brumetest"],Attributes:[{id:"minecraft:movement_speed",base:0.3d}]}' : '{Tags:["brumetest"],NoAI:0b}';
  rcon(`summon minecraft:horse ${x} ${G.y} ${G.z + 0.5} ${nbt}`);
  if (tame) {
    const r = rcon('item replace entity @e[type=minecraft:horse,tag=brumetest,limit=1] saddle with minecraft:saddle');
    if (!/Replaced|remplac/i.test(r)) rcon('item replace entity @e[type=minecraft:horse,tag=brumetest,limit=1] horse.saddle with minecraft:saddle');
  }
  await sleep(500);
}

async function mount (sel) {
  rcon(`tp ${NAME} ${G.edge - 10.5} ${G.y} ${G.z + 2.5}`);
  await sleep(600);
  const r = rcon(`ride ${NAME} mount @e[${sel},limit=1]`);
  await sleep(800);
  return r;
}

/** Suit le joueur et la monture pendant ms millisecondes ; renvoie les x maximaux. */
async function follow (sel, ms) {
  let maxP = -Infinity; let maxV = -Infinity; let samples = 0;
  const end = Date.now() + ms;
  while (Date.now() < end) {
    const sp = serverPos(NAME);
    const vp = entityPos(sel);
    if (sp) maxP = Math.max(maxP, sp.x);
    if (vp) maxV = Math.max(maxV, vp.x);
    samples++;
    await sleep(100);
  }
  return { maxP, maxV, samples };
}

// ─────────────────────────── cheval piloté ───────────────────────────
async function testCheval () {
  await summonHorse(G.edge - 10.5, true);
  const r = await mount('type=minecraft:horse,tag=brumetest');
  check('cheval : le joueur est monté', riding() === 'minecraft:horse', r.trim().split('\n').pop());
  clearMsgs();
  let hp = entityPos('type=minecraft:horse,tag=brumetest');
  let hx = hp ? hp.x : G.edge - 10.5; const hy = hp ? hp.y : G.y; const hz = hp ? hp.z : G.z + 0.5;
  let maxSent = hx;
  const watch = follow('type=minecraft:horse,tag=brumetest', 4000);
  for (let i = 0; i < 50; i++) {
    hx += 0.4;
    maxSent = hx;
    try { bot._client.write('vehicle_move', { x: hx, y: hy, z: hz, yaw: -90, pitch: 0, onGround: true }) } catch (e) { console.log('vehicle_move', e.message); break }
    await sleep(50);
  }
  const w = await watch;
  await sleep(1500);
  const sp = serverPos(NAME);
  hp = entityPos('type=minecraft:horse,tag=brumetest');
  console.log(`   envoyé jusqu'à x=${maxSent.toFixed(1)} (bord x=${G.edge}) ; max serveur joueur ${w.maxP.toFixed(2)} cheval ${w.maxV.toFixed(2)} (${w.samples} relevés)`);
  check('cheval piloté vers la Brume : le joueur n\'y entre jamais (relevés serveur)', w.maxP < G.edge + 0.01 && free(sp), `max x joueur ${w.maxP.toFixed(2)} → ${fmt(sp)}`);
  check('cheval piloté : la monture ne reste pas dans la Brume', hp && hp.x < G.edge, `cheval ${fmt(hp)} (max ${w.maxV.toFixed(2)})`);
  check('cheval piloté : message « Ta monture refuse d\'avancer » ou « repousse »', saw(/monture refuse|Brume te repousse/), bot.actionBars.slice(-2).join(' | '));
  const still = riding();
  console.log(`   toujours en selle : ${still}`);
  check('cheval piloté : le joueur reste en selle (la monture recule avec lui)', still === 'minecraft:horse', `${still} ; distance cheval-joueur ${hp && sp ? hp.distanceTo(sp).toFixed(1) : '?'}`);
  rcon(`ride ${NAME} dismount`, 'kill @e[tag=brumetest]');
}

// ─────────────────────────── cheval sauvage lancé (le joueur n'est que passager) ───────────────────────────
async function testPousse () {
  await summonHorse(G.edge - 6.5, false);
  await mount('type=minecraft:horse,tag=brumetest');
  check('cheval sauvage : le joueur est passager', riding() === 'minecraft:horse');
  clearMsgs();
  const watch = follow('type=minecraft:horse,tag=brumetest', 5000);
  for (let i = 0; i < 6; i++) {
    rcon('data merge entity @e[type=minecraft:horse,tag=brumetest,limit=1] {Motion:[1.2d,0.1d,0.0d]}');
    await sleep(150);
  }
  const w = await watch;
  const sp = serverPos(NAME);
  const hp = entityPos('type=minecraft:horse,tag=brumetest');
  console.log(`   max x joueur ${w.maxP.toFixed(2)} cheval ${w.maxV.toFixed(2)} ; fin joueur ${fmt(sp)} cheval ${fmt(hp)} en selle ${riding()}`);
  check('cheval lancé vers la Brume : le joueur est en zone libre au bout de 5 s', free(sp), fmt(sp));
  check('cheval lancé : ramené avec sa monture (cheval en zone libre)', hp && hp.x < G.edge, `cheval ${fmt(hp)} ; en selle : ${riding()}`);
  rcon(`ride ${NAME} dismount`, 'kill @e[tag=brumetest]');
}

// ─────────────────────────── cheval monté téléporté dans la Brume ───────────────────────────
async function testTp () {
  await summonHorse(G.edge - 6.5, true);
  await mount('type=minecraft:horse,tag=brumetest');
  clearMsgs();
  rcon(`tp @e[type=minecraft:horse,tag=brumetest,limit=1] ${G.edge + 12.5} ${G.y} ${G.z + 0.5}`);
  await sleep(300);
  const mid = serverPos(NAME);
  await sleep(2500);
  const sp = serverPos(NAME);
  const hp = entityPos('type=minecraft:horse,tag=brumetest');
  const still = riding();
  console.log(`   juste après /tp : joueur ${fmt(mid)} ; 2,5 s après : joueur ${fmt(sp)} cheval ${fmt(hp)} en selle ${still}`);
  check('cheval monté téléporté dans la Brume : joueur ramené en zone libre en < 3 s', free(sp), fmt(sp));
  check('… avec sa monture (cheval ramené aussi, toujours en selle)', hp && hp.x < G.edge && still === 'minecraft:horse', `cheval ${fmt(hp)} en selle ${still}`);
  check('… message « La Brume te recrache »', saw(/recrache/), bot.inbox.slice(-2).join(' | '));
  rcon(`ride ${NAME} dismount`, 'kill @e[tag=brumetest]');
}

// ─────────────────────────── wagonnet occupé téléporté dans la Brume ───────────────────────────
async function testWagonnet () {
  rcon(`summon minecraft:minecart ${G.edge - 6.5} ${G.y} ${G.z + 0.5} {Tags:["brumetest"]}`);
  await sleep(400);
  await mount('type=minecraft:minecart,tag=brumetest');
  check('wagonnet : le joueur est à bord', riding() === 'minecraft:minecart');
  rcon(`tp @e[type=minecraft:minecart,tag=brumetest,limit=1] ${G.edge + 10.5} ${G.y} ${G.z + 0.5}`);
  await sleep(2800);
  const sp = serverPos(NAME);
  const cp = entityPos('type=minecraft:minecart,tag=brumetest');
  console.log(`   joueur ${fmt(sp)} wagonnet ${fmt(cp)} à bord ${riding()}`);
  check('wagonnet téléporté dans la Brume : joueur ramené en zone libre', free(sp), fmt(sp));
  check('… avec le wagonnet', cp && cp.x < G.edge, fmt(cp));
  rcon(`ride ${NAME} dismount`, 'kill @e[tag=brumetest]');
}

// ─────────────────────────── monter sur une monture située dans la Brume ───────────────────────────
async function testMonter () {
  await summonHorse(G.edge + 2.5, true); // juste de l'autre côté du bord
  rcon(`tp ${NAME} ${G.edge - 1.5} ${G.y} ${G.z + 0.5}`);
  await sleep(800);
  clearMsgs();
  const horse = Object.values(bot.entities).find((e) => e.name === 'horse' && e.position.distanceTo(bot.entity.position) < 8);
  if (horse) {
    bot._client.write('use_entity', { target: horse.id, mouse: 0, hand: 0, sneaking: false });
    await sleep(800);
  }
  const r = rcon(`ride ${NAME} mount @e[type=minecraft:horse,tag=brumetest,limit=1]`);
  await sleep(1000);
  const sp = serverPos(NAME);
  check('monter sur un cheval dans la Brume : refusé, le joueur reste en zone libre', riding() !== 'minecraft:horse' && free(sp), `${fmt(sp)} ; en selle ${riding()} ; /ride : ${r.trim().split('\n').pop()}`);
  check('… message « Ce véhicule est perdu dans la Brume »', saw(/perdu dans la Brume/), bot.actionBars.slice(-2).join(' | '));
  rcon('kill @e[tag=brumetest]');
}

// ─────────────────────────── vrai vol plané (élytres + fusées) ───────────────────────────
async function testElytres () {
  rcon(`item replace entity ${NAME} armor.chest with minecraft:elytra`, `give ${NAME} minecraft:firework_rocket 16`);
  let started = false;
  for (let attempt = 0; attempt < 4 && !bot.entity.elytraFlying; attempt++) {
    rcon(`tp ${NAME} ${G.edge - 30.5} ${G.y + 40} ${G.z + 0.5} -90 -10`);
    await sleep(900); // le temps de commencer à tomber
    await bot.look(-Math.PI / 2, 0.15, true); // yaw mineflayer : -π/2 = est
    try { await bot.elytraFly(); started = true } catch (e) { console.log('   elytraFly :', e.message) }
    await sleep(400);
  }
  const rocket = bot.inventory.items().find((i) => i.name === 'firework_rocket');
  if (rocket) await bot.equip(rocket, 'hand');
  let maxX = -Infinity; let glided = false;
  for (let i = 0; i < 60; i++) {
    if (i % 15 === 0) { bot.activateItem(); await sleep(50); bot.deactivateItem() }
    await sleep(100);
    const sp = serverPos(NAME);
    if (sp) maxX = Math.max(maxX, sp.x);
    if (bot.entity.elytraFlying) glided = true;
  }
  await sleep(2000);
  const sp = serverPos(NAME);
  console.log(`   vol plané lancé : ${started}, plané : ${glided}, max x serveur ${maxX.toFixed(2)} (bord ${G.edge}), fin ${fmt(sp)}`);
  check('élytres + fusées vers la Brume : jamais dans la Brume (relevés serveur)', maxX < G.edge + 0.01 && free(sp), `max x ${maxX.toFixed(2)} → ${fmt(sp)}`);
  check('élytres : le vol plané a vraiment eu lieu (sinon test non concluant)', glided && maxX > G.edge - 20, `plané ${glided}, max x ${maxX.toFixed(1)}`);
  rcon(`clear ${NAME}`, `tp ${NAME} ${G.edge - 10.5} ${G.y} ${G.z + 0.5}`);
}

(async () => {
  let wanted = process.argv.slice(2);
  if (wanted.length === 0) wanted = ['cheval', 'pousse', 'tp', 'wagonnet', 'monter', 'elytres'];
  bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(1500);
  geometry();
  arena();
  const groups = { cheval: testCheval, pousse: testPousse, tp: testTp, wagonnet: testWagonnet, monter: testMonter, elytres: testElytres };
  for (const g of wanted) {
    console.log(`\n── ${g} ──`);
    await setup();
    try { await groups[g]() } catch (e) { check(`${g} : exception`, false, e.stack) }
    bot.clearControlStates();
  }
  rcon('kill @e[tag=brumetest]', 'forceload remove all');
  const failed = L.summary();
  bot.quit();
  setTimeout(() => process.exit(failed ? 1 : 0), 500);
})();
setTimeout(() => { console.log('TIMEOUT GLOBAL'); L.summary(); process.exit(4) }, 8 * 60 * 1000);
