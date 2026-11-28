// Boucle du chapitre 1 avec un bot (module progression) : dépôt (avec objets usés / enchantés / renommés /
// précieux gardés), relance, offrande remplie, libération d'un chunk par la carte de la Brume, rite et
// récompenses (en ligne et hors ligne). À lancer sur un monde neuf, avec « leqg debug progression on ».
// Usage : PORT=25662 RCON=25762 node progression-boucle.js
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary, Vec3 } = L;

const NAME = process.env.BOT || 'BotProg';
const ABSENT = 'BotAbsent';

/** Un objet ordinaire pour chaque ligne possible (tags et « @nourriture » compris). */
const EXAMPLE = {
  '#logs': 'oak_log', '#planks': 'oak_planks', '#stone_tool_materials': 'cobblestone', '#wool': 'white_wool',
  '@nourriture': 'bread', '#meat': 'beef', '#fishes': 'cod', '#saplings': 'oak_sapling', '#small_flowers': 'poppy',
  '#coals': 'coal', '#eggs': 'egg', '#beds': 'red_bed', '#lanterns': 'lantern', '#rails': 'rail',
  '#stone_bricks': 'stone_bricks', '#soul_fire_base_blocks': 'soul_sand', '#crimson_stems': 'crimson_stem',
  '#warped_stems': 'warped_stem', '#glazed_terracotta': 'white_glazed_terracotta', '#concrete': 'white_concrete'
};

/** Lignes de l'offrande en cours (spec + quantités) lues par « leqg requete info ». */
function offering () {
  const out = rcon('leqg requete info');
  const lines = [];
  for (const m of out.matchAll(/(\d+)\/(\d+) \[([^\]|]+)(?:\|[^\]]*)?\]/g)) {
    lines.push({ done: parseInt(m[1]), req: parseInt(m[2]), spec: m[3].trim() });
  }
  return { out, lines };
}

function itemFor (spec) {
  return EXAMPLE[spec] || spec.toLowerCase();
}

async function openCoeur (bot, coeur) {
  await bot.lookAt(coeur.offset(0.5, 0.5, 0.5));
  await sleep(300);
  const opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.activateBlock(bot.blockAt(coeur));
  const w = await Promise.race([opened, sleep(4000).then(() => null)]);
  await sleep(400);
  return w ? bot.currentWindow : null;
}

function lore (it) {
  try {
    const nbt = it && it.nbt && it.nbt.value && it.nbt.value.display && it.nbt.value.display.value.Lore;
    if (nbt) return nbt.value.value.map((l) => { try { return flat(JSON.parse(l)); } catch (e) { return l; } }).join(' | ');
  } catch (e) { /* */ }
  return '';
}

function flat (c) {
  if (typeof c === 'string') return c;
  let s = c.text || '';
  for (const e of c.extra || []) s += flat(e);
  return s;
}

function lastMsgs (bot, n = 6) {
  return bot.inbox.slice(-n).join(' ⏎ ');
}

(async () => {
  // un joueur « connu » qui sera absent pendant le rite
  const absent = createBot(ABSENT);
  await waitSpawn(absent);
  await sleep(1500);
  absent.quit();
  await sleep(1500);

  const bot = createBot(NAME);
  await waitSpawn(bot);
  rcon('leqg debug progression on', `gamemode survival ${NAME}`, `clear ${NAME}`);
  const info = rcon('leqg sanctuaire info');
  const m = info.match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  const [cx, fy, cz] = [parseInt(m[1]), parseInt(m[2]), parseInt(m[3])];
  const coeur = new Vec3(cx, fy + 2, cz - 6);
  rcon(`tp ${NAME} ${cx + 0.5} ${fy + 1} ${cz - 3.5}`);
  await sleep(2500);

  // 1) rien d'offrable : seulement des objets personnels / précieux
  let off = offering();
  console.log('OFFRANDE', JSON.stringify(off.lines));
  const first = off.lines[0];
  const it0 = itemFor(first.spec);
  rcon(`give ${NAME} ${it0}[custom_name="Bûche chérie"] 2`);
  if (first.spec === '@nourriture') rcon(`give ${NAME} golden_carrot 3`);
  rcon(`give ${NAME} iron_pickaxe[damage=40] 1`, `give ${NAME} iron_sword[enchantments={sharpness:2}] 1`);
  await sleep(600);
  let w = await openCoeur(bot, coeur);
  check('menu du Cœur ouvert', !!w);
  if (w) {
    for (const s of [20, 21, 22, 23, 24, 29, 30, 31, 32, 33]) if (w.slots[s] && !/pane/.test(w.slots[s].name)) console.log(`  slot ${s} ${w.slots[s].name} : ${lore(w.slots[s])}`);
    const line = [20, 21, 22, 23, 24, 29, 30, 31, 32, 33].map((s) => w.slots[s]).find((it) => it && !/pane/.test(it.name));
    check('« Sur toi » ne compte pas les objets gardés', line && /Tu n'en as pas sur toi/.test(lore(line)), lore(line));
    check('le menu explique les objets gardés exprès', line && /Gardés exprès \(pas offerts\) : 2 renommés/.test(lore(line)), lore(line));
    bot.inbox.length = 0;
    await bot.clickWindow(40, 0, 0);
    await sleep(900);
    check('dépôt vide : message « gardés exprès »', bot.inbox.some((x) => /exprès/.test(x) && /usés/.test(x)), lastMsgs(bot));
    bot.closeWindow(bot.currentWindow);
  }

  // 2) dépôt partiel de la 1re ligne
  rcon(`give ${NAME} ${it0} ${Math.max(1, Math.floor(first.req / 2))}`);
  await sleep(500);
  w = await openCoeur(bot, coeur);
  bot.inbox.length = 0;
  await bot.clickWindow(40, 0, 0);
  await sleep(900);
  check('dépôt partiel accepté', bot.inbox.some((x) => /accepte ton offrande/.test(x)), lastMsgs(bot));
  check('les objets personnels restent', bot.inventory.items().some((i) => i.name === 'iron_pickaxe') &&
    bot.inventory.items().some((i) => i.name === 'iron_sword'));
  // 3) relance (2 clics = confirmation)
  bot.inbox.length = 0;
  await bot.clickWindow(53, 0, 0);
  await sleep(400);
  await bot.clickWindow(53, 0, 0);
  await sleep(900);
  const after = offering();
  check('relance : la ligne entamée est gardée', after.lines.some((l) => l.spec === first.spec && l.done > 0), JSON.stringify(after.lines));
  check('relance annoncée', bot.inbox.some((x) => /a relancé l'offrande/.test(x)), lastMsgs(bot));
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);

  // 4) remplir l'offrande
  for (const l of after.lines) rcon(`give ${NAME} ${itemFor(l.spec)} ${l.req - l.done}`);
  await sleep(600);
  const lueursBefore = parseInt((rcon('leqg info').match(/Lueurs[^\d]*(\d+)/) || [0, 0])[1]);
  w = await openCoeur(bot, coeur);
  bot.inbox.length = 0;
  await bot.clickWindow(40, 0, 0);
  await sleep(1500);
  check('offrande remplie', bot.inbox.some((x) => /Offrande remplie/.test(x)), lastMsgs(bot, 8));
  const lueurs = parseInt((rcon('leqg info').match(/Lueurs[^\d]*(\d+)/) || [0, 0])[1]);
  check('Lueur gagnée', lueurs === lueursBefore + 1, `${lueursBefore} → ${lueurs}`);

  // 5) carte de la Brume depuis le menu, libérer un chunk de la frontière
  const opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.clickWindow(45, 0, 0);
  const map = await Promise.race([opened, sleep(3000).then(() => null)]);
  await sleep(500);
  check('carte de la Brume ouverte', !!map);
  if (map) {
    // vitre jaune = frontière libérable (vert = déjà libre, gris = Brume lointaine)
    const slot = bot.currentWindow.slots.findIndex((it, i) => i < 45 && it && it.name === 'yellow_stained_glass_pane');
    const chunks = () => parseInt((rcon('leqg info').match(/Chunks libérés :\s*(\d+)/) || [0, -1])[1]);
    const before = chunks();
    bot.inbox.length = 0;
    await bot.clickWindow(slot, 0, 0); // 1er clic : la carte demande confirmation
    await sleep(400);
    await bot.clickWindow(slot, 0, 0); // 2e clic : 1 Lueur dépensée
    await sleep(1500);
    const after = chunks();
    check('chunk libéré par la carte (1 Lueur dépensée)', after === before + 1, before + ' → ' + after + ' : ' + lastMsgs(bot));
    if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  }

  // 6) le rite, rempli : récompenses en ligne + mises de côté pour l'absent
  rcon('leqg requete rite');
  await sleep(1500);
  const rite = offering();
  for (const l of rite.lines) rcon(`give ${NAME} ${itemFor(l.spec)} ${l.req - l.done}`);
  await sleep(600);
  w = await openCoeur(bot, coeur);
  bot.inbox.length = 0;
  await bot.clickWindow(40, 0, 0);
  await sleep(2500);
  check('rite accompli', bot.inbox.some((x) => /accompli/.test(x)), lastMsgs(bot, 8));
  check('récompenses du rite reçues', bot.inbox.some((x) => /Gardiens te remettent/.test(x)), lastMsgs(bot, 8));
  check('chapitre 2', /Chapitre 2|chapitre : 2|II/.test(rcon('leqg chapitre')), rcon('leqg chapitre'));
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  await sleep(4000);

  const back = createBot(ABSENT);
  await waitSpawn(back);
  await sleep(7500); // ce qui a été mis de côté arrive 5 s après la connexion, après la transparence et l'accueil
  check('l\'absent reçoit ses récompenses à son retour', back.inbox.some((x) => /Pendant ton absence/.test(x)), back.inbox.slice(-5).join(' ⏎ '));
  back.quit();

  // 7) le refuge : un zombie à côté du joueur, la nuit, sur la plateforme
  rcon('time set midnight', `effect clear ${NAME}`, `summon minecraft:zombie ${cx + 2.5} ${fy + 1} ${cz - 3.5}`);
  await sleep(7000);
  const zombies = (rcon(`execute if entity @e[type=minecraft:zombie,x=${cx},y=${fy},z=${cz},distance=..20]`).match(/count: (\d+)/i) || [0, 0])[1];
  check('refuge : le zombie ne blesse pas le joueur sur la plateforme', bot.health >= 20, `vie ${bot.health}, zombies ${zombies}`);
  rcon(`kill @e[type=minecraft:zombie,x=${cx},y=${fy},z=${cz},distance=..30]`, 'time set day');

  // 8) victoire simulée : feu d'artifice au Sanctuaire, plus d'annonce d'offrande en retard
  bot.inbox.length = 0;
  rcon('leqg victoire');
  await sleep(6000);
  const fw = rcon(`execute if entity @e[type=minecraft:firework_rocket,x=${cx},y=${fy},z=${cz},distance=..40]`);
  check('victoire : feux d\'artifice au Sanctuaire', /count: [1-9]/i.test(fw) || bot.inbox.some((x) => /Héros/.test(x)), fw.trim());
  await sleep(13000);
  check('victoire : aucune annonce d\'offrande en retard', !bot.inbox.some((x) => /réclame une nouvelle offrande|Le Rite commence/.test(x)),
    bot.inbox.filter((x) => /offrande|Rite/.test(x)).join(' ⏎ '));
  check('victoire : héros annoncés', bot.inbox.some((x) => /Héros de Valbrume/.test(x)), lastMsgs(bot, 4));
  rcon('leqg victoire annuler');
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 200000);
