// Tests en jeu du module Brume.
// Usage : PORT=25612 RCON=25712 node brume-test.js <groupe...|all>
// Le script prépare lui-même son terrain, où que soit le Sanctuaire : il libère 3×3 chunks autour du chunk (5, -7)
// (îlot d'essai, en plus de la zone du Sanctuaire), garde ces chunks chargés (forceload), lit le nombre de chunks
// libérés au départ dans « leqg brume info », règle le chapitre (< 4 pour « nether1 », ≥ 4 pour « nether4 »),
// puis remet tout en place à la fin (îlot reverrouillé s'il l'a créé, forceload retiré, chapitre d'origine).
// Îlot d'essai : blocs x ∈ [64, 112[, z ∈ [-128, -80[. Bord est = x 112.
const L = require('./brume-lib');
const { rcon, check, serverPos, serverDim, chunk, createBot, waitSpawn, waitFor, tpGround, walkTowards, sleep, Vec3 } = L;

const NAME = process.env.BOT || 'BotBrume';
const FREE = { minX: 64, maxX: 112, minZ: -128, maxZ: -80 };
const inFree = (p) => p && p.x >= FREE.minX && p.x < FREE.maxX && p.z >= FREE.minZ && p.z < FREE.maxZ;
// le Sanctuaire (lu au démarrage) : un joueur ramené « au Sanctuaire » n'est pas forcément sur l'îlot d'essai
let SPAWN = null;
const atSanctuary = (p) => p && SPAWN && Math.hypot(p.x - SPAWN.x, p.z - SPAWN.z) < 4;
const inFreeAny = (p) => inFree(p) || atSanctuary(p);
// nombre de chunks libérés au départ (îlot compris), lu dans « leqg brume info »
let BASE = 0;
const unlockedRe = (n) => new RegExp(`Chunks libérés : ${n}\\b`);
const fmt = (p) => p ? `(${p.x.toFixed(2)}, ${p.y.toFixed(2)}, ${p.z.toFixed(2)})` : 'null';

let bot;

async function connect () {
  bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(1500);
}

function groundY (x, z) {
  // hauteur du sol (premier bloc non vide sous y=120) vue par le client
  for (let y = 120; y > 40; y--) {
    const b = bot.blockAt(new Vec3(x, y, z));
    if (b && b.boundingBox === 'block') return y;
  }
  return null;
}

function clearMsgs () { bot.inbox.length = 0; bot.actionBars.length = 0 }
const saw = (re) => bot.inbox.some((m) => re.test(m)) || bot.actionBars.some((m) => re.test(m));

/**
 * Terrain d'essai plat (grès à y=70, air au-dessus), de part et d'autre des frontières est/ouest
 * (bande z -112..-88) et nord/sud (bande x 84..96) : les essais de marche ne butent jamais sur le relief
 * ni sur les restes d'un essai précédent. Posé par commande (les commandes ignorent la Brume).
 */
function prepareArena () {
  rcon('fill 58 70 -112 132 70 -88 minecraft:sandstone', 'fill 58 71 -112 132 80 -88 minecraft:air',
    'fill 58 81 -112 132 95 -88 minecraft:air',
    'fill 84 70 -138 96 70 -70 minecraft:sandstone', 'fill 84 71 -138 96 95 -70 minecraft:air');
}

async function setup () {
  rcon(`gamemode survival ${NAME}`,
    `effect give ${NAME} minecraft:resistance infinite 255 true`,
    `effect give ${NAME} minecraft:saturation infinite 255 true`,
    `effect give ${NAME} minecraft:regeneration infinite 255 true`,
    `clear ${NAME}`);
}

// ─────────────────────────── déplacements ───────────────────────────
async function testMove () {
  // marche vers l'est
  await tpGround(bot, 105.5, -100.5, -90);
  clearMsgs();
  const y = bot.entity.position.y;
  let r = await walkTowards(bot, new Vec3(150, y + 1.6, -100.5), 3500);
  let sp = serverPos(NAME);
  check('marche vers la Brume (est) : reste dans la zone libre', inFree(sp) && r.maxX < 112.35, `serveur ${fmt(sp)} max client x=${r.maxX.toFixed(2)}`);
  check('marche : on reste collé au bord (pas de recul brutal)', sp.x > 109.5, `x=${sp.x.toFixed(2)}`);

  // sprint + saut vers l'est
  await tpGround(bot, 104.5, -98.5, -90);
  r = await walkTowards(bot, new Vec3(150, y + 1.6, -98.5), 3500, { sprint: true, jump: true });
  sp = serverPos(NAME);
  check('sprint + saut vers la Brume : bloqué', inFree(sp) && r.maxX < 112.5, `serveur ${fmt(sp)} max client x=${r.maxX.toFixed(2)}`);
  check('message « La Brume te repousse » en barre d\'action', saw(/Brume te repousse/));

  // nord, ouest, sud
  await tpGround(bot, 90.5, -122.5, 180);
  r = await walkTowards(bot, new Vec3(90.5, y + 1.6, -170), 3000, { sprint: true });
  sp = serverPos(NAME);
  check('marche vers le nord : bloqué', inFree(sp) && r.minZ >= -128.35, `serveur ${fmt(sp)} min z=${r.minZ.toFixed(2)}`);
  await tpGround(bot, 70.5, -100.5, 90);
  r = await walkTowards(bot, new Vec3(20, y + 1.6, -100.5), 3000, { sprint: true });
  sp = serverPos(NAME);
  check('marche vers l\'ouest : bloqué', inFree(sp) && r.minX >= 63.65, `serveur ${fmt(sp)} min x=${r.minX.toFixed(2)}`);
  await tpGround(bot, 90.5, -86.5, 0);
  r = await walkTowards(bot, new Vec3(90.5, y + 1.6, -40), 3000, { sprint: true });
  sp = serverPos(NAME);
  check('marche vers le sud : bloqué', inFree(sp) && r.maxZ < -79.65, `serveur ${fmt(sp)} max z=${r.maxZ.toFixed(2)}`);

  // glissade en diagonale le long du mur est
  await tpGround(bot, 107.5, -115.5, -90);
  const startZ = bot.entity.position.z;
  r = await walkTowards(bot, new Vec3(160, y + 1.6, -85), 3500);
  sp = serverPos(NAME);
  check('diagonale : glisse le long du mur sans entrer', inFree(sp) && sp.z > startZ + 4, `départ z=${startZ.toFixed(1)} → ${fmt(sp)}`);
}

// ─────────────────────────── perle de l'Ender ───────────────────────────
async function testPearl () {
  await tpGround(bot, 108.5, -100.5, -90);
  rcon(`give ${NAME} minecraft:ender_pearl 4`);
  await sleep(600);
  clearMsgs();
  const y = bot.entity.position.y;
  await bot.equip(bot.inventory.items().find((i) => i.name === 'ender_pearl'), 'hand');
  await bot.lookAt(new Vec3(125, y + 6, -100.5), true);
  await sleep(400);
  bot.activateItem();
  await sleep(200);
  bot.deactivateItem();
  await sleep(3300);
  let sp = serverPos(NAME);
  check('perle lancée dans la Brume : pas de téléportation', inFree(sp) && Math.abs(sp.x - 108.5) < 3, fmt(sp));
  check('message « La Brume a englouti ta perle »', saw(/englouti ta perle/));
  // témoin : une perle dans la zone libre fonctionne
  await bot.lookAt(new Vec3(92, y + 4, -100.5), true);
  await sleep(400); // laisse le paquet d'orientation partir avant le lancer
  bot.activateItem();
  await sleep(200);
  bot.deactivateItem();
  await sleep(3300);
  sp = serverPos(NAME);
  check('témoin : perle dans la zone libre → téléportation normale', inFree(sp) && sp.x < 104, fmt(sp));
}

// ─────────────────────────── blocs à travers la frontière ───────────────────────────
async function testBlocks () {
  await tpGround(bot, 110.5, -100.5, -90);
  const gy = groundY(112, -100);
  const gyFree = groundY(110, -102);
  rcon(`give ${NAME} minecraft:cobblestone 16`, `give ${NAME} minecraft:water_bucket 1`);
  await sleep(600);
  clearMsgs();

  // casser un bloc de l'autre côté
  const target = bot.blockAt(new Vec3(112, gy, -100));
  const before = target.name;
  try { await bot.dig(target, true) } catch (e) { /* le serveur annule */ }
  await sleep(800);
  let out = rcon(`execute if block 112 ${gy} -100 minecraft:${before}`);
  check(`casser un bloc dans la Brume (${before} en 112,${gy},-100) : refusé`, /passed/i.test(out), out.trim().split('\n').pop());
  check('message « La Brume enveloppe… »', saw(/enveloppe/));
  // témoin : casser dans la zone libre (un bloc de terre posé exprès)
  rcon(`setblock 110 ${gyFree + 1} -102 minecraft:dirt`);
  await waitFor(() => { const b = bot.blockAt(new Vec3(110, gyFree + 1, -102)); return b && b.name === 'dirt' }, 3000);
  const freeB = bot.blockAt(new Vec3(110, gyFree + 1, -102));
  try { await bot.dig(freeB, true) } catch (e) { console.log('dig témoin', e.message) }
  await sleep(500);
  out = rcon(`execute if block 110 ${gyFree + 1} -102 minecraft:air`);
  check('témoin : casser un bloc dans la zone libre fonctionne', /passed/i.test(out), out.trim().split('\n').pop());

  // poser un bloc dans la Brume (sur le sol verrouillé)
  await bot.equip(bot.inventory.items().find((i) => i.name === 'cobblestone'), 'hand');
  try { await bot.placeBlock(bot.blockAt(new Vec3(112, gy, -100)), new Vec3(0, 1, 0)) } catch (e) { /* annulé */ }
  await sleep(600);
  out = rcon(`execute if block 112 ${gy + 1} -100 minecraft:cobblestone`);
  check('poser un bloc dans la Brume : refusé', /failed/i.test(out), out.trim().split('\n').pop());

  // vider un seau d'eau dans la Brume
  await bot.equip(bot.inventory.items().find((i) => i.name === 'water_bucket'), 'hand');
  await bot.lookAt(new Vec3(112.5, gy + 1, -99.5), true);
  try { await bot.activateBlock(bot.blockAt(new Vec3(112, gy, -100)), new Vec3(0, 1, 0)) } catch (e) { /* annulé */ }
  bot.activateItem();
  await sleep(800);
  out = rcon(`execute if block 112 ${gy + 1} -100 minecraft:water`);
  check('vider un seau d\'eau dans la Brume : refusé', /failed/i.test(out), out.trim().split('\n').pop());
  out = rcon(`execute if block 113 ${gy + 1} -100 minecraft:water`, `execute if block 112 ${gy} -100 minecraft:water`);
  check('aucune eau de l\'autre côté du bord', !/passed/i.test(out), out.replace(/\n/g, ' '));
  rcon(`fill 104 ${gy + 1} -104 111 ${gy + 2} -96 minecraft:air`);
}

// ─────────────────────────── le monde qui déborde ───────────────────────────
async function testWorld () {
  await tpGround(bot, 100.5, -104.5, -90);
  const y = groundY(108, -106) + 1;
  // eau qui coule vers la Brume (canal de pierre de x=106 à x=118)
  rcon(`fill 106 ${y - 1} -106 118 ${y + 1} -106 minecraft:air`,
    `fill 106 ${y - 2} -106 118 ${y - 2} -106 minecraft:stone`,
    `fill 106 ${y - 1} -107 118 ${y + 1} -107 minecraft:stone`,
    `fill 106 ${y - 1} -105 118 ${y + 1} -105 minecraft:stone`,
    `setblock 108 ${y - 1} -106 minecraft:water`);
  await sleep(5000);
  let out = rcon(`execute if block 111 ${y - 1} -106 minecraft:water`, `execute if block 112 ${y - 1} -106 minecraft:water`, `execute if block 113 ${y - 1} -106 minecraft:water`);
  const lines = out.split('\n').filter((l) => /passed|failed/i.test(l));
  check('eau : coule jusqu\'au bord (x=111)', /passed/i.test(lines[0] || ''), lines[0]);
  check('eau : ne coule pas dans la Brume (x=112, 113)', /failed/i.test(lines[1] || '') && /failed/i.test(lines[2] || ''), lines.slice(1).join(' / '));
  rcon(`fill 106 ${y - 1} -106 118 ${y + 1} -106 minecraft:air`);

  // piston qui pousserait un bloc dans la Brume
  rcon(`setblock 110 ${y} -109 minecraft:piston[facing=east]`, `setblock 111 ${y} -109 minecraft:gold_block`,
    `setblock 112 ${y} -109 minecraft:air`, `setblock 109 ${y} -109 minecraft:redstone_block`);
  await sleep(1500);
  out = rcon(`execute if block 111 ${y} -109 minecraft:gold_block`, `execute if block 112 ${y} -109 minecraft:gold_block`);
  const pl = out.split('\n').filter((l) => /passed|failed/i.test(l));
  check('piston : ne pousse pas de bloc dans la Brume', /passed/i.test(pl[0] || '') && /failed/i.test(pl[1] || ''), pl.join(' / '));
  rcon(`fill 109 ${y} -109 112 ${y} -109 minecraft:air`);

  // explosion au bord : les blocs de la Brume résistent
  rcon(`setblock 113 ${y} -112 minecraft:gold_block`, `setblock 113 ${y + 1} -112 minecraft:gold_block`,
    `setblock 110 ${y} -112 minecraft:gold_block`, `summon minecraft:tnt 111.5 ${y} -111.5 {fuse:1}`);
  await sleep(2000);
  out = rcon(`execute if block 113 ${y} -112 minecraft:gold_block`, `execute if block 113 ${y + 1} -112 minecraft:gold_block`, `execute if block 110 ${y} -112 minecraft:gold_block`);
  const el = out.split('\n').filter((l) => /passed|failed/i.test(l));
  check('explosion : les blocs de la Brume sont intacts', /passed/i.test(el[0] || '') && /passed/i.test(el[1] || ''), el.slice(0, 2).join(' / '));
  check('témoin : l\'explosion détruit côté zone libre', /failed/i.test(el[2] || ''), el[2]);
  rcon(`fill 113 ${y} -112 113 ${y + 1} -112 minecraft:air`);
}

// ─────────────────────────── poussé vers la Brume (explosion, piston, courant) ───────────────────────────
async function testPush () {
  // souffle d'une explosion juste à l'ouest du joueur : projeté vers l'est
  await tpGround(bot, 110.5, -96.5, -90);
  let y = Math.floor(bot.entity.position.y);
  rcon(`summon minecraft:tnt 108.6 ${y} -96.5 {fuse:1}`);
  let maxX = -Infinity;
  for (let i = 0; i < 40; i++) { maxX = Math.max(maxX, bot.entity.position.x); await sleep(50) }
  await sleep(1500);
  let sp = serverPos(NAME);
  check('soufflé par une explosion vers la Brume : reste en zone libre', inFree(sp), `${fmt(sp)} (max client x=${maxX.toFixed(2)})`);
  check('l\'explosion a bien projeté le joueur contre le mur', maxX > 111 || sp.x > 111, `max client x=${maxX.toFixed(2)}, serveur x=${sp.x.toFixed(2)}`);
  // NB : mineflayer ne simule ni les pistons ni les courants d'eau ; ces poussées sont, chez un vrai client,
  // des déplacements ordinaires (paquets de mouvement) traités exactement comme la marche ci-dessus.
}

// ─────────────────────────── téléportations ───────────────────────────
async function testTeleport () {
  await tpGround(bot, 100.5, -100.5, -90);
  clearMsgs();
  rcon(`tp ${NAME} 200 90 -100`);
  await sleep(1200);
  let sp = serverPos(NAME);
  check('/tp vers la Brume (joueur en survie) : refusé', inFree(sp), fmt(sp));
  check('message « destination perdue dans la Brume »', saw(/perdue dans la Brume/));

  // bypass : créatif
  rcon(`gamemode creative ${NAME}`);
  await sleep(500);
  rcon(`tp ${NAME} 130 90 -100`);
  await sleep(1200);
  sp = serverPos(NAME);
  check('créatif (bypass) : /tp dans la Brume autorisé', sp && chunk(sp.x) === 8, fmt(sp));
  clearMsgs();
  rcon(`gamemode survival ${NAME}`);
  await sleep(2500);
  sp = serverPos(NAME);
  check('retour en survie dans la Brume → ramené en lieu sûr', inFree(sp), fmt(sp));
  check('message « La Brume te recrache »', saw(/recrache/));

  // réapparition dans la Brume
  rcon(`spawnpoint ${NAME} 130 80 -100`);
  clearMsgs();
  rcon(`kill ${NAME}`);
  await sleep(2500);
  try { bot.respawn() } catch (e) { /* déjà fait */ }
  await sleep(2500);
  sp = serverPos(NAME);
  check('réapparition prévue dans la Brume → zone libre (îlot ou Sanctuaire)', inFreeAny(sp), fmt(sp));
  rcon(`spawnpoint ${NAME} 88 75 -104`);
  await setup();
}

// ─────────────────────────── connexion dans la Brume ───────────────────────────
async function testJoin () {
  await tpGround(bot, 104.5, -100.5, -90);
  await sleep(500);
  bot.quit();
  await sleep(1500);
  rcon('leqg brume verrouiller 6 -7');
  await connect();
  await sleep(2500);
  const sp = serverPos(NAME);
  check('connexion dans un chunk verrouillé → ramené en zone libre (Sanctuaire)', sp && !(chunk(sp.x) === 6 && chunk(sp.z) === -7) && inFreeAny(sp), fmt(sp));
  check('message « Elya t\'a ramené au Sanctuaire »', saw(/ramené au Sanctuaire/));
  rcon('leqg brume liberer 6 -7');
  await setup();
}

// ─────────────────────────── /lueur ───────────────────────────
function findClick (json, out = []) {
  if (!json || typeof json !== 'object') return out;
  const ce = json.clickEvent || json.click_event;
  if (ce) out.push(ce.value || ce.command || ce.url);
  for (const k of ['extra', 'with']) {
    if (Array.isArray(json[k])) json[k].forEach((c) => findClick(c, out));
  }
  return out;
}

async function testLueur () {
  rcon('leqg lueurs definir 0');
  await tpGround(bot, 108.5, -100.5, -90);
  const y = bot.entity.position.y;
  await bot.lookAt(new Vec3(140, y + 1.6, -100.5), true);
  await sleep(300);
  clearMsgs();
  bot.chat('/lueur');
  await sleep(1200);
  check('/lueur : affiche le chunk visé et son biome', saw(/la Brume recouvre/) && saw(/chunk 7, -7/), bot.inbox.join(' | '));
  check('/lueur sans Lueur : « Il vous faut 1 Lueur »', saw(/Il vous faut 1 Lueur/));
  bot.chat('/lueur confirmer');
  await sleep(800);
  check('/lueur confirmer sans Lueur : refus clair', saw(/Il vous faut une Lueur/));

  rcon('leqg lueurs donner 2');
  const jsonMsgs = [];
  const onMsg = (jm) => jsonMsgs.push(jm.json);
  bot.on('message', onMsg);
  clearMsgs();
  bot.chat('/lueur');
  await sleep(1200);
  bot.removeListener('message', onMsg);
  const clicks = jsonMsgs.flatMap((j) => findClick(j));
  // ClickEvent.callback = action « custom » (26.x), traduite par ViaVersion en commande /vv_<uuid>
  const cb = clicks.find((c) => c && /callback|^\/?vv_/i.test(c));
  check('/lueur : bouton cliquable [Libérer pour 1 Lueur] (ClickEvent.callback)', !!cb, clicks.join(' ; '));
  clearMsgs();
  if (cb) bot.chat(cb.startsWith('/') ? cb : '/' + cb);
  await sleep(1500);
  const info = rcon('leqg brume info');
  check(`clic sur le bouton : chunk 7,-7 libéré (${BASE} → ${BASE + 1} chunks)`, unlockedRe(BASE + 1).test(info), info.split('\n')[2]);
  // la direction est vue depuis le Sanctuaire : n'importe laquelle selon le monde
  check(`annonce « ${NAME} a repoussé la Brume vers … »`, saw(new RegExp(`${NAME} a repoussé la Brume vers \\S`)), bot.inbox.filter((m) => /repoussé/.test(m)).join(' | '));
  check('Lueurs dépensées (2 → 1)', /Lueurs : 1/.test(info));
  // le même bouton ne marche qu'une fois
  clearMsgs();
  if (cb) bot.chat(cb.startsWith('/') ? cb : '/' + cb);
  await sleep(800);
  const info2 = rcon('leqg brume info');
  check('bouton à usage unique', unlockedRe(BASE + 1).test(info2) && /Lueurs : 1/.test(info2), info2.split('\n')[2]);
  bot.chat('/lueur confirmer');
  await sleep(800);
  check('/lueur confirmer sans cible : message d\'aide', saw(/Aucun chunk visé/));
  // remet la frontière d'origine
  rcon('leqg brume verrouiller 7 -7');
}

// ─────────────────────────── carte de la Brume ───────────────────────────
async function testMap () {
  rcon('leqg lueurs definir 3');
  await tpGround(bot, 100.5, -100.5, -90);
  const opened = new Promise((resolve) => bot.once('windowOpen', resolve));
  bot.chat('/brume');
  const win = await Promise.race([opened, sleep(4000).then(() => null)]);
  check('/brume ouvre la carte', !!win, win ? String(win.title) : 'pas de fenêtre');
  if (!win) return;
  const slotName = (s) => win.slots[s] ? win.slots[s].name : 'vide';
  const nameOf = (s) => {
    const it = win.slots[s];
    if (!it) return '';
    try { return JSON.stringify(it.nbt || it.components || '') } catch (e) { return '' }
  };
  check('case centrale = tête du joueur', slotName(22) === 'player_head', slotName(22));
  // chunk du joueur = (6, -7) ; frontière est = (7, -7) → case 23
  check('case est = vitre jaune (frontière libérable)', slotName(23) === 'yellow_stained_glass_pane', slotName(23));
  // à l'ouest : le chunk (5, -7), libéré — c'est aussi celui du Sanctuaire s'il est construit (balise)
  check('case ouest = vitre verte (libéré) ou balise (Sanctuaire)', ['lime_stained_glass_pane', 'beacon'].includes(slotName(21)), slotName(21));
  check('case nord-ouest = vitre verte (libéré)', slotName(12) === 'lime_stained_glass_pane', slotName(12));
  check('case lointaine = vitre grise (Brume épaisse)', slotName(26) === 'gray_stained_glass_pane', slotName(26));
  check('lore de frontière : biome traduisible', /biome\.minecraft\.|translate/.test(nameOf(23)), nameOf(23).slice(0, 200));
  // tentative de vol d'un objet (clic Maj) : rien ne doit arriver dans l'inventaire
  const before = bot.inventory.items().length;
  try { await bot.clickWindow(21, 0, 1) } catch (e) { /* refusé */ }
  await sleep(500);
  const after = bot.inventory.items().filter((i) => /glass_pane|player_head|arrow|compass|barrier|glowstone/.test(i.name)).length;
  check('impossible de prendre un objet du menu', after === 0, `objets avant ${before}, objets du menu dans l'inventaire : ${after}`);
  // premier clic : confirmation
  try { await bot.clickWindow(23, 0, 0) } catch (e) { /* ok */ }
  await sleep(600);
  check('1er clic sur la frontière → demande de confirmation', slotName(23) === 'lime_dye', slotName(23));
  try { await bot.clickWindow(23, 0, 0) } catch (e) { /* ok */ }
  await sleep(1200);
  const info = rcon('leqg brume info');
  check(`2e clic → chunk libéré (${BASE + 1} chunks, 2 Lueurs)`, unlockedRe(BASE + 1).test(info) && /Lueurs : 2/.test(info), info.split('\n')[2]);
  check('la carte se met à jour (case devenue verte)', slotName(23) === 'lime_stained_glass_pane', slotName(23));
  // navigation : flèche est → le centre se décale de 3 chunks
  try { await bot.clickWindow(51, 0, 0) } catch (e) { /* ok */ }
  await sleep(600);
  check('flèche est : la carte se décale (tête hors du centre)', slotName(22) !== 'player_head' && slotName(19) === 'player_head', `22=${slotName(22)} 19=${slotName(19)}`);
  try { await bot.clickWindow(53, 0, 0) } catch (e) { /* ok */ }
  await sleep(500);
  check('bouton fermer', !bot.currentWindow);
  rcon('leqg brume verrouiller 7 -7');
}

// ─────────────────────────── véhicules ───────────────────────────
async function testVehicles () {
  await tpGround(bot, 100.5, -94.5, -90);
  const y = groundY(104, -94) + 1;
  // wagonnet sur rails propulseurs de x=103 à x=118 (posés par commande, aussi dans la Brume)
  rcon(`fill 103 ${y - 1} -94 118 ${y - 1} -94 minecraft:redstone_block`, `fill 103 ${y} -94 118 ${y + 2} -94 minecraft:air`,
    `fill 103 ${y} -94 118 ${y} -94 minecraft:powered_rail[shape=east_west,powered=true]`,
    `summon minecraft:minecart 104.5 ${y} -93.5 {Tags:["brumetest"]}`);
  await sleep(500);
  rcon(`ride ${NAME} mount @e[type=minecraft:minecart,tag=brumetest,limit=1]`);
  await sleep(500);
  rcon(`data merge entity @e[type=minecraft:minecart,tag=brumetest,limit=1] {Motion:[0.6d,0.0d,0.0d]}`);
  let maxCart = -Infinity; let maxRider = -Infinity; let stillRiding = false;
  for (let i = 0; i < 10; i++) {
    await sleep(200);
    const cart = rcon(`data get entity @e[type=minecraft:minecart,tag=brumetest,limit=1] Pos`);
    const m = cart.match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
    if (m) maxCart = Math.max(maxCart, parseFloat(m[1]));
    const sp = serverPos(NAME);
    if (sp) maxRider = Math.max(maxRider, sp.x);
    if (i === 3) stillRiding = /minecraft:minecart/.test(rcon(`data get entity ${NAME} RootVehicle.Entity.id`));
  }
  check('wagonnet lancé à pleine vitesse vers la Brume : arrêté avant le bord', maxCart < 112, `x max du wagonnet = ${maxCart.toFixed(2)}`);
  check('passager du wagonnet : jamais dans la Brume', maxRider < 112, `x max du joueur = ${maxRider.toFixed(2)}`);
  check('le joueur est resté à bord du wagonnet (renvoyé en arrière)', stillRiding);
  rcon(`ride ${NAME} dismount`, 'kill @e[type=minecraft:minecart,tag=brumetest]', `fill 103 ${y - 1} -94 118 ${y} -94 minecraft:sand`);

  // bateau piloté (paquets vehicle_move envoyés à la main comme un vrai client)
  rcon(`fill 102 ${y - 1} -90 118 ${y - 1} -89 minecraft:water`, `fill 102 ${y} -90 118 ${y + 2} -89 minecraft:air`,
    `summon minecraft:oak_boat 104.5 ${y - 0.4} -89.5 {Tags:["brumetest"]}`);
  await sleep(800);
  rcon(`ride ${NAME} mount @e[type=minecraft:oak_boat,tag=brumetest,limit=1]`);
  await sleep(1000);
  const boatStart = rcon(`data get entity @e[type=minecraft:oak_boat,tag=brumetest,limit=1] Pos`);
  const bm = boatStart.match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  let bx = bm ? parseFloat(bm[1]) : 104.5; const by = bm ? parseFloat(bm[2]) : y - 0.4; const bz = bm ? parseFloat(bm[3]) : -89.5;
  for (let i = 0; i < 40; i++) {
    bx += 0.35;
    try { bot._client.write('vehicle_move', { x: bx, y: by, z: bz, yaw: -90, pitch: 0 }) } catch (e) { console.log('vehicle_move', e.message); break }
    await sleep(50);
  }
  await sleep(1500);
  const boat = rcon(`data get entity @e[type=minecraft:oak_boat,tag=brumetest,limit=1] Pos`);
  const bm2 = boat.match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  const sp2 = serverPos(NAME);
  check('bateau piloté vers la Brume : le joueur reste en zone libre', inFree(sp2), fmt(sp2));
  check('bateau : l\'embarcation n\'est pas perdue dans la Brume', bm2 && parseFloat(bm2[1]) < 112, bm2 ? `bateau x=${bm2[1]}` : boat);
  rcon(`ride ${NAME} dismount`, 'kill @e[type=minecraft:oak_boat,tag=brumetest]', `fill 102 ${y - 1} -90 118 ${y - 1} -89 minecraft:sand`);
}

// ─────────────────────────── vol rapide (élytres / trident) ───────────────────────────
// mineflayer ne simule pas le vol plané : on envoie à la main des paquets de position rapides
// (≈ 18 blocs/s, en l'air) comme le ferait un client en élytres qui fonce vers la Brume.
async function testElytra () {
  await tpGround(bot, 100.5, -100.5, -90);
  const y0 = bot.entity.position.y + 6;
  bot.physicsEnabled = false;
  let x = 100.5;
  for (let i = 0; i < 26; i++) {
    x += 0.9;
    bot._client.write('position', { x, y: y0, z: -100.5, onGround: false });
    await sleep(50);
  }
  await sleep(300);
  const mid = serverPos(NAME);
  bot.physicsEnabled = true;
  await sleep(2000);
  const sp = serverPos(NAME);
  check('vol rapide en l\'air vers la Brume : arrêté au bord', mid && mid.x < 112 && inFree(sp), `pendant ${fmt(mid)} → après ${fmt(sp)}`);
}

// ─────────────────────────── chorus ───────────────────────────
async function testChorus () {
  await tpGround(bot, 110.5, -100.5, -90);
  // mineflayer refuse de manger quand la faim est pleine : on la vide un peu
  rcon(`effect clear ${NAME} minecraft:saturation`, `effect give ${NAME} minecraft:hunger 8 255 true`,
    `give ${NAME} minecraft:chorus_fruit 12`);
  await sleep(8500);
  let bad = 0; let moved = 0;
  for (let i = 0; i < 10; i++) {
    await tpGround(bot, 110.5, -100.5, -90);
    const item = bot.inventory.items().find((it) => it.name === 'chorus_fruit');
    if (!item) break;
    await bot.equip(item, 'hand');
    try { await bot.consume() } catch (e) { /* ok */ }
    await sleep(700);
    const sp = serverPos(NAME);
    if (!inFree(sp)) bad++;
    if (sp && Math.abs(sp.x - 110.5) + Math.abs(sp.z + 100.5) > 1) moved++;
  }
  check('fruit de chorus au bord (10 essais) : jamais dans la Brume', bad === 0, `${bad} sortie(s), ${moved} téléportation(s) autorisée(s)`);
  check('fruit de chorus : les sauts vers la zone libre restent possibles', moved > 0, `${moved}`);
  rcon(`effect give ${NAME} minecraft:saturation infinite 255 true`);
}

// ─────────────────────────── /leqg brume off / on ───────────────────────────
async function testToggle () {
  rcon('leqg brume off');
  await tpGround(bot, 108.5, -100.5, -90);
  const y = bot.entity.position.y;
  await walkTowards(bot, new Vec3(150, y + 1.6, -100.5), 2500, { sprint: true });
  let sp = serverPos(NAME);
  check('Brume désactivée : on passe librement', sp && sp.x > 113, fmt(sp));
  clearMsgs();
  rcon('leqg brume on');
  await sleep(2500);
  sp = serverPos(NAME);
  check('Brume réactivée : le joueur est ramené en zone libre', inFree(sp), fmt(sp));
}

// ─────────────────────────── après la victoire (victoire: true dans data.yml) ───────────────────────────
async function testVictory () {
  const info = rcon('leqg brume info');
  check('victoire : la Brume est dissipée', /dissipée \(victoire\)/.test(info), info.split('\n')[2]);
  const nb = rcon('execute in minecraft:the_nether run worldborder get');
  check('victoire : plus de bordure dans le Nether', /59999968/.test(nb), nb.trim().split('\n').pop());
  let count = 0;
  const reg = require('minecraft-data')('1.20.4');
  const onP = (d) => { const pt = reg.particles[d.particleId]; if (pt && ['dust', 'white_ash', 'white_smoke'].includes(pt.name)) count++ };
  bot._client.on('world_particles', onP);
  await tpGround(bot, 108.5, -100.5, -90);
  count = 0;
  const y = bot.entity.position.y;
  await walkTowards(bot, new Vec3(150, y + 1.6, -100.5), 2500, { sprint: true });
  bot._client.removeListener('world_particles', onP);
  const sp = serverPos(NAME);
  check('victoire : on marche librement dans l\'ancienne Brume', sp && sp.x > 113, fmt(sp));
  check('victoire : plus de mur de particules', count < 5, `${count} paquets`);
  rcon(`tp ${NAME} 150 90 -100`);
  await sleep(1000);
  const sp2 = serverPos(NAME);
  check('victoire : /tp n\'importe où', sp2 && Math.abs(sp2.x - 150) < 1, fmt(sp2));
}

// ─────────────────────────── particules & approche ───────────────────────────
async function testFx () {
  let count = 0;
  const reg = require('minecraft-data')('1.20.4');
  const MIST = new Set(['dust', 'white_ash', 'white_smoke']);
  const onP = (d) => { const pt = reg.particles[d.particleId]; if (pt && MIST.has(pt.name)) count++ };
  bot._client.on('world_particles', onP);
  await tpGround(bot, 88.5, -104.5, -90);
  await sleep(500);
  count = 0;
  await sleep(2000);
  const far = count;
  clearMsgs(); // le message d'approche s'affiche dès l'arrivée près du bord
  await tpGround(bot, 109.5, -104.5, -90);
  await sleep(500);
  count = 0;
  await sleep(2000);
  const near = count;
  bot._client.removeListener('world_particles', onP);
  check('particules : aucune loin de la frontière (centre de la zone)', far === 0, `${far} paquets en 2 s`);
  check('particules : mur visible près de la frontière', near > 20, `${near} paquets en 2 s`);
  check('particules : plafond respecté (≤ 70 par passage, 4 passages)', near <= 4 * 70 + 20, `${near}`);
  check('approche : « La Brume est épaisse ici… »', saw(/Brume est épaisse/), bot.actionBars.slice(-3).join(' | '));
}

// ─────────────────────────── Nether (chapitre < 4) ───────────────────────────
async function testNether1 () {
  await tpGround(bot, 92.5, -114.5, 180);
  const y = Math.floor(bot.entity.position.y); // sol du terrain d'essai (bande nord-sud)
  console.log(`   (cadre à y=${y}, sol vu par le client : ${groundY(94, -118)})`);
  // cadre d'obsidienne 4×5 (intérieur 2×3) en x 93..96, z -118
  rcon(`fill 93 ${y} -118 96 ${y + 4} -118 minecraft:obsidian`, `fill 94 ${y + 1} -118 95 ${y + 3} -118 minecraft:air`,
    `give ${NAME} minecraft:flint_and_steel 1`, `give ${NAME} minecraft:torch 1`);
  await sleep(1000);
  // « échauffement » : une première pose de bloc ordinaire (le premier clic de bloc du bot se perd parfois)
  await bot.equip(bot.inventory.items().find((i) => i.name === 'torch'), 'hand');
  try { await bot.activateBlock(bot.blockAt(new Vec3(92, y - 1, -116)), new Vec3(0, 1, 0)) } catch (e) { /* ok */ }
  await sleep(800);
  clearMsgs();
  await bot.equip(bot.inventory.items().find((i) => i.name === 'flint_and_steel'), 'hand');
  // d'abord avec un briquet, par le joueur. NB : sur ce banc, les clics de bloc de mineflayer (via ViaVersion)
  // se perdent parfois, surtout après un « setblock » de feu par commande : on fait donc ce test en premier
  // et on réessaie jusqu'à voir le feu.
  let out;
  let nl = [];
  for (let attempt = 0; attempt < 4; attempt++) {
    try { await bot.activateBlock(bot.blockAt(new Vec3(94, y, -118)), new Vec3(0, 1, 0)) } catch (e) { /* réessai */ }
    await sleep(1000);
    out = rcon(`execute if block 94 ${y + 1} -118 minecraft:fire`, `execute if block 94 ${y + 1} -118 minecraft:nether_portal`);
    nl = out.split('\n').filter((l) => /passed|failed/i.test(l));
    if (/passed/i.test(nl[0] || '') || /passed/i.test(nl[1] || '')) break;
  }
  check('chapitre < 4 : briquet → feu allumé mais pas de portail', /passed/i.test(nl[0] || '') && /failed/i.test(nl[1] || ''), `feu : ${nl[0]} / portail : ${nl[1]}`);
  check('message au joueur « Le Cœur n\'est pas encore assez fort »', saw(/pas encore assez fort/));
  // puis un feu posé par commande (cause « FIRE » sans joueur : distributeur, flèche…), après le délai anti-spam
  rcon(`setblock 94 ${y + 1} -118 minecraft:air`);
  await sleep(3500);
  clearMsgs();
  rcon(`setblock 94 ${y + 1} -118 minecraft:fire`);
  await sleep(800);
  out = rcon(`execute if block 94 ${y + 1} -118 minecraft:nether_portal`);
  check('chapitre < 4 : feu dans un cadre d\'obsidienne → pas de portail', /failed/i.test(out), out.trim().split('\n').pop());
  check('message aux joueurs proches « Le Cœur n\'est pas encore assez fort »', saw(/pas encore assez fort/));
  rcon(`fill 93 ${y} -118 96 ${y + 4} -118 minecraft:air`);
}

// ─────────────────────────── Nether (chapitre ≥ 4) ───────────────────────────
async function testNether4 () {
  let info = rcon('leqg brume nether');
  check('chapitre 4 : Nether ouvert et bordure posée', /ouvert/.test(info) && /bordure \d+ blocs/.test(info), info.trim());
  await tpGround(bot, 92.5, -112.5, 180);
  const y = Math.floor(bot.entity.position.y);
  rcon(`fill 93 ${y} -118 96 ${y + 4} -118 minecraft:obsidian`, `fill 94 ${y + 1} -118 95 ${y + 3} -118 minecraft:air`,
    `setblock 94 ${y + 1} -118 minecraft:fire`);
  await sleep(1000);
  let out = rcon(`execute if block 94 ${y + 1} -118 minecraft:nether_portal`);
  check('chapitre 4 : le portail s\'allume', /passed/i.test(out), out.trim().split('\n').pop());
  // aller dans le Nether
  rcon(`tp ${NAME} 94.5 ${y + 1} -117.5`);
  await sleep(1000);
  const inPortal = rcon(`execute at ${NAME} if block ~ ~ ~ minecraft:nether_portal`).split('\n')[1];
  const okNether = await waitFor(() => serverDim(NAME) === 'minecraft:the_nether', 20000, 700);
  check('le joueur passe dans le Nether', okNether, `${serverDim(NAME)} ${fmt(serverPos(NAME))} dans le portail : ${inPortal}`);
  if (!okNether) return;
  await sleep(3000);
  // portail du Nether dont la sortie (x8) tombe dans la Brume : nether (40, -13) → overworld (320, -104)
  rcon('execute in minecraft:the_nether run fill 36 100 -16 44 106 -10 minecraft:air',
    'execute in minecraft:the_nether run fill 36 99 -16 44 99 -10 minecraft:obsidian',
    'execute in minecraft:the_nether run fill 39 100 -13 42 104 -13 minecraft:obsidian',
    'execute in minecraft:the_nether run fill 40 101 -13 41 103 -13 minecraft:air',
    'execute in minecraft:the_nether run setblock 40 101 -13 minecraft:fire');
  await sleep(1000);
  out = rcon('execute in minecraft:the_nether if block 40 101 -13 minecraft:nether_portal');
  check('portail du Nether (sortie dans la Brume) construit', /passed/i.test(out), out.trim().split('\n').pop());
  rcon(`execute in minecraft:the_nether run tp ${NAME} 37.5 100 -11.5`);
  await sleep(3000);
  clearMsgs();
  rcon(`execute in minecraft:the_nether run tp ${NAME} 40.5 101 -12.5`);
  const back = await waitFor(() => serverDim(NAME) === 'minecraft:overworld', 20000, 500);
  await sleep(2500);
  const sp = serverPos(NAME);
  check('retour du Nether vers une zone de Brume → dévié vers le Sanctuaire', back && inFreeAny(sp), `${serverDim(NAME)} ${fmt(sp)}`);
  check('message « La Brume a dévié le portail »', saw(/dévié le portail/), bot.inbox.slice(-4).join(' | '));
  rcon('execute in minecraft:the_nether run fill 36 99 -16 44 106 -10 minecraft:air', `fill 93 ${y} -118 96 ${y + 4} -118 minecraft:air`);
  // agrandissement de la bordure
  const before = (rcon('leqg brume nether').match(/bordure (\d+) blocs/) || [])[1];
  rcon('leqg brume nether agrandir 64');
  info = rcon('leqg brume nether');
  const after = (info.match(/bordure (\d+) blocs/) || [])[1];
  check('agrandissement de la bordure du Nether (+64)', before && after && parseInt(after) === parseInt(before) + 64, `${before} → ${after}`);
}

const GROUPS = { move: testMove, pearl: testPearl, blocks: testBlocks, world: testWorld, push: testPush, teleport: testTeleport, join: testJoin, lueur: testLueur, map: testMap, vehicles: testVehicles, elytra: testElytra, chorus: testChorus, toggle: testToggle, victory: testVictory, fx: testFx, nether1: testNether1, nether4: testNether4 };
const CH1 = ['move', 'pearl', 'blocks', 'world', 'push', 'teleport', 'join', 'lueur', 'map', 'vehicles', 'elytra', 'chorus', 'toggle', 'fx', 'nether1'];

/** Îlot d'essai libéré et chargé, chapitre adapté aux groupes demandés. @return ce qu'il faut défaire à la fin */
function prepareWorld (wanted) {
  const undo = { relock: false, chapter: null };
  const lib = rcon('leqg brume liberer 5 -7 1');
  // réponse : « Chunks libérés autour du chunk 5, -7 : 9 (rayon 1, 18 au total) »
  const freed = parseInt((lib.match(/autour du chunk -?\d+, -?\d+ : (\d+)/) || [])[1] || '0');
  undo.relock = freed === 9; // l'îlot n'existait pas : on le reverrouille à la fin
  rcon('forceload add 48 -144 143 -64');
  const info = rcon('leqg brume info');
  BASE = parseInt((info.match(/Chunks libérés : (\d+)/) || [])[1] || '0');
  const sanct = rcon('leqg sanctuaire info').match(/spawn (-?\d+) (-?\d+) (-?\d+)/);
  SPAWN = sanct ? { x: parseInt(sanct[1]) + 0.5, z: parseInt(sanct[3]) + 0.5 } : null;
  const chapter = parseInt((rcon('leqg info').match(/Chapitre : (\d)/) || [])[1] || '1');
  const want = wanted.includes('nether4') ? 4 : (wanted.includes('nether1') ? 1 : null);
  if (want !== null && (want >= 4) !== (chapter >= 4)) {
    rcon(`leqg chapitre ${want} silencieux`);
    undo.chapter = chapter;
  }
  console.log(`   îlot d'essai : ${freed} chunk(s) libéré(s) à l'instant ; ${BASE} chunks libérés au total ; Sanctuaire ${JSON.stringify(SPAWN)} ; chapitre ${chapter}${undo.chapter ? ' → ' + want : ''}`);
  return undo;
}

function restoreWorld (undo) {
  if (undo.relock) {
    for (let x = 4; x <= 6; x++) for (let z = -8; z <= -6; z++) rcon(`leqg brume verrouiller ${x} ${z}`);
  }
  if (undo.chapter) rcon(`leqg chapitre ${undo.chapter} silencieux`);
  rcon('forceload remove all');
}

(async () => {
  let wanted = process.argv.slice(2);
  if (wanted.length === 0 || wanted[0] === 'all') wanted = CH1;
  await connect();
  const undo = prepareWorld(wanted);
  prepareArena();
  await setup();
  for (const g of wanted) {
    console.log(`\n── ${g} ──`);
    try {
      await GROUPS[g]();
    } catch (e) {
      check(`${g} : exception`, false, e.stack);
    }
    bot.clearControlStates();
    if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  }
  restoreWorld(undo);
  const failed = L.summary();
  bot.quit();
  setTimeout(() => process.exit(failed ? 1 : 0), 500);
})();
setTimeout(() => { console.log('TIMEOUT GLOBAL'); L.summary(); process.exit(4) }, 15 * 60 * 1000);
