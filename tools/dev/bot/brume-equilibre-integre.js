// Tests en jeu complémentaires du module Brume sur le plugin INTÉGRÉ (tous modules actifs).
// Usage : PORT=25652 RCON=25752 node brume-equilibre-integre.js [groupe...]
// Prérequis (comme brume-test.js) : zone libre = 3×3 chunks autour du chunk (5, -7)
// (/leqg brume liberer 5 -7 1), chunks du terrain d'essai chargés (forceload add 48 -144 143 -64).
// Zone libre : x ∈ [64, 112[, z ∈ [-128, -80[. Bord est = x 112.
const L = require('./brume-lib');
const { rcon, check, serverPos, createBot, waitSpawn, waitFor, tpGround, walkTowards, sleep, Vec3 } = L;

const NAME = process.env.BOT || 'BotEquilibre';
let bot;

const CUSTOM = '*[minecraft:custom_data~{PublicBukkitValues:{"leqg:custom":1b}}]';
const countCustom = () => {
  const out = rcon(`clear ${NAME} ${CUSTOM} 0`);
  const m = out.match(/Found (\d+)/) || out.match(/(\d+) matching/);
  return m ? parseInt(m[1]) : 0;
};
const itemsNear = () => {
  const out = rcon(`execute at ${NAME} if entity @e[type=item,distance=..12]`);
  const m = out.match(/count: (\d+)/);
  return m ? parseInt(m[1]) : (/passed/i.test(out) ? 1 : 0);
};

function prepareArena () {
  rcon('fill 58 70 -112 132 70 -88 minecraft:sandstone', 'fill 58 71 -112 132 80 -88 minecraft:air',
    'fill 58 81 -112 132 95 -88 minecraft:air');
}

async function openMap () {
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  await sleep(300);
  const p = new Promise((resolve) => bot.once('windowOpen', resolve));
  bot.chat('/brume');
  const w = await Promise.race([p, sleep(4000).then(() => null)]);
  await sleep(400);
  return w;
}

function rawClick (win, slot, button, mode, claim) {
  bot._client.write('window_click', {
    windowId: win.id,
    stateId: win.stateId ?? bot.inventory.stateId ?? 0,
    slot,
    mouseButton: button,
    mode,
    changedSlots: claim || [],
    cursorItem: { present: false }
  });
}

// ─────────────────────────── carte : aucun vol d'objet, quel que soit le clic ───────────────────────────
async function testMapTheft () {
  await tpGround(bot, 96.5, -100.5, -90);
  rcon(`clear ${NAME}`, `give ${NAME} minecraft:stone 3`);
  await sleep(500);
  const base = countCustom();
  check('carte : aucun objet spécial dans l\'inventaire au départ', base === 0, `${base}`);
  const w = await openMap();
  check('carte ouverte', !!w, w ? w.type : 'pas de fenêtre');
  if (!w) return;
  const cells = [0, 4, 13, 22, 31, 40, 45, 49, 53];
  // 1 = Maj+clic, 2 = touche numérique (échange avec la barre rapide), 4 = jeter (Q / Ctrl+Q), 6 = double-clic,
  // 3 = clic molette (copie en créatif)
  const modes = [[1, 0, 'Maj+clic'], [2, 0, 'touche 1'], [2, 8, 'touche 9'], [2, 40, 'touche F (main gauche)'],
    [4, 0, 'Q'], [4, 1, 'Ctrl+Q'], [6, 0, 'double-clic'], [3, 2, 'clic molette']];
  for (const [mode, button, label] of modes) {
    for (const s of cells) rawClick(w, s, button, mode);
    await sleep(350);
  }
  // un client tricheur qui prétend avoir déplacé l'objet de la case 13 dans sa barre rapide
  const slotItem = w.slots[13];
  if (slotItem) {
    const it = { present: true, itemId: slotItem.type, itemCount: slotItem.count, nbtData: slotItem.nbt || undefined };
    rawClick(w, 13, 0, 0, [{ location: 13, item: { present: false } }, { location: 54 + 27, item: it }]);
  }
  await sleep(400);
  // glisser (drag) sur plusieurs cases du menu : début, cases, fin
  bot._client.write('window_click', { windowId: w.id, stateId: w.stateId ?? 0, slot: -999, mouseButton: 0, mode: 5, changedSlots: [], cursorItem: { present: false } });
  for (const s of [10, 11, 12]) bot._client.write('window_click', { windowId: w.id, stateId: w.stateId ?? 0, slot: s, mouseButton: 1, mode: 5, changedSlots: [], cursorItem: { present: false } });
  bot._client.write('window_click', { windowId: w.id, stateId: w.stateId ?? 0, slot: -999, mouseButton: 2, mode: 5, changedSlots: [], cursorItem: { present: false } });
  await sleep(400);
  // Maj+clic d'un objet de SON inventaire vers la carte (il ne doit pas y entrer… ni disparaître)
  const stoneSlot = w.slots.findIndex((it, i) => i >= 54 && it && it.name === 'stone');
  if (stoneSlot >= 0) rawClick(w, stoneSlot, 0, 1);
  await sleep(600);
  bot.closeWindow(w);
  await sleep(800);
  const after = countCustom();
  const near = itemsNear();
  const stone = rcon(`clear ${NAME} minecraft:stone 0`);
  check('carte : Maj+clic / touches numériques / Q / double-clic / molette / glisser → aucun objet volé', after === 0, `objets spéciaux dans l'inventaire : ${after}`);
  check('carte : aucun objet jeté au sol', near === 0, `${near} objet(s) au sol autour du bot`);
  check('carte : les objets du joueur restent à lui (pierre ×3)', /Found 3|3 matching/.test(stone), stone.trim().split('\n').pop());
  const w2 = await openMap();
  const intact = w2 && w2.slots[22] && w2.slots[13];
  check('carte : le menu est intact après les clics', !!intact, w2 ? `${w2.slots[22] && w2.slots[22].name} / ${w2.slots[13] && w2.slots[13].name}` : 'pas de fenêtre');
  if (w2) bot.closeWindow(w2);
}

// ─────────────────────────── feu & croissance d'arbres à travers la frontière ───────────────────────────
async function testFire () {
  // bande de planches (3 de large) de x=100 à x=124 (frontière en x=112), feu allumé côté libre
  rcon('fill 100 71 -111 124 71 -109 minecraft:oak_planks', 'fill 100 72 -111 124 75 -109 minecraft:air');
  await tpGround(bot, 104.5, -104.5, 180);
  rcon('setblock 101 72 -110 minecraft:fire', 'setblock 103 72 -110 minecraft:fire', 'setblock 106 72 -110 minecraft:fire', 'setblock 109 72 -110 minecraft:fire', 'setblock 111 72 -110 minecraft:fire');
  await sleep(45000);
  // NB : « fill … replace » ne compte que les blocs qui CHANGENT : on compte en remplaçant par de l'air
  const fireIn = rcon('fill 112 71 -111 124 74 -109 minecraft:air replace minecraft:fire');
  const planksLocked = rcon('fill 112 71 -111 124 72 -109 minecraft:air replace minecraft:oak_planks');
  const planksFree = rcon('fill 100 71 -111 111 72 -109 minecraft:air replace minecraft:oak_planks');
  const nIn = (fireIn.match(/filled (\d+)/i) || [0, 0])[1];
  const nLocked = (planksLocked.match(/filled (\d+)/i) || [0, 0])[1];
  const nFree = (planksFree.match(/filled (\d+)/i) || [0, 0])[1];
  check('feu : ne se propage pas dans la Brume', parseInt(nIn) === 0, `feu côté Brume : ${nIn} (${fireIn.trim().split('\n').pop()})`);
  check('feu : les planches de la Brume ne brûlent pas (39 attendues)', parseInt(nLocked) === 39, `planches restantes côté Brume : ${nLocked}`);
  check('témoin : le feu brûle côté libre', parseInt(nFree) < 36, `planches restantes côté libre : ${nFree}/36`);
  rcon('fill 98 70 -112 126 75 -108 minecraft:air', 'fill 98 70 -112 126 70 -108 minecraft:sandstone');
}

async function testTree () {
  // pousse de chêne à 1 bloc du bord : le feuillage déborderait dans la Brume
  rcon('setblock 110 70 -96 minecraft:dirt', 'setblock 110 71 -96 minecraft:oak_sapling', `give ${NAME} minecraft:bone_meal 64`);
  await tpGround(bot, 106.5, -96.5, -90);
  await sleep(800);
  await bot.equip(bot.inventory.items().find((i) => i.name === 'bone_meal'), 'hand');
  let grown = false;
  for (let i = 0; i < 25 && !grown; i++) {
    const b = bot.blockAt(new Vec3(110, 71, -96));
    if (b && b.name === 'oak_sapling') {
      try { await bot.activateBlock(b) } catch (e) { /* réessai */ }
    }
    await sleep(500);
    grown = /passed/i.test(rcon('execute if block 110 71 -96 minecraft:oak_log'));
  }
  check('arbre : la pousse a grandi (engrais)', grown, rcon('execute if block 110 71 -96 minecraft:oak_log').trim().split('\n').pop());
  const leavesLocked = rcon('fill 112 71 -101 118 85 -91 minecraft:air replace #minecraft:leaves');
  const logLocked = rcon('fill 112 71 -101 118 85 -91 minecraft:air replace #minecraft:logs');
  const leavesFree = rcon('fill 104 71 -101 111 85 -91 minecraft:air replace #minecraft:leaves');
  const n = (s) => parseInt((s.match(/filled (\d+)/i) || [0, 0])[1]);
  check('arbre : aucun feuillage ni tronc dans la Brume', n(leavesLocked) === 0 && n(logLocked) === 0, `feuilles ${n(leavesLocked)}, bûches ${n(logLocked)} côté Brume`);
  check('témoin : feuillage présent côté libre', n(leavesFree) > 0, `${n(leavesFree)} feuilles côté libre`);
  rcon('fill 104 70 -101 118 86 -91 minecraft:air', 'fill 104 70 -101 118 70 -91 minecraft:sandstone');
}

// ─────────────────────────── commandes admin en jeu, téléportations par un non-admin ───────────────────────────
async function testAdminInGame () {
  rcon(`op ${NAME}`);
  await sleep(500);
  await tpGround(bot, 96.5, -100.5, -90);
  bot.inbox.length = 0;
  bot.chat('/leqg brume info');
  await sleep(1200);
  check('/leqg brume info en jeu : ligne « Ton chunk »', bot.inbox.some((m) => /Ton chunk : 6, -7/.test(m)), bot.inbox.filter((m) => /chunk/i.test(m)).join(' | '));
  bot.inbox.length = 0;
  bot.chat('/leqg brume frontiere');
  await sleep(1200);
  check('/leqg brume frontiere en jeu : réponse lisible', bot.inbox.length > 0, bot.inbox.slice(0, 2).join(' | ').slice(0, 200));
  rcon(`deop ${NAME}`, `gamemode survival ${NAME}`);
  await sleep(600);
  bot.inbox.length = 0;
  const before = serverPos(NAME);
  for (const c of ['/tp 150 80 -100', '/tp @s 150 80 -100', '/teleport 150 80 -100', '/minecraft:tp 150 80 -100',
    '/leqg sanctuaire tp', '/leqg brume off', '/leqg bypass', '/spawn', '/home']) {
    bot.chat(c);
    await sleep(500);
  }
  await sleep(800);
  const after = serverPos(NAME);
  check('non-admin : aucune commande ne le téléporte', after && before && after.distanceTo(before) < 1.5, `${before} → ${after}`);
  const st = rcon('leqg brume info');
  check('non-admin : la Brume reste active (pas d\'accès aux commandes /leqg)', /État : active/.test(st), st.split('\n')[2]);
}

// ─────────────────────────── barres d'action : Brume + indicateur /ecoute ───────────────────────────
async function testActionBars () {
  rcon(`op ${NAME}`);
  await sleep(500);
  await tpGround(bot, 104.5, -100.5, -90);
  const log = [];
  const onAb = (d) => {
    try {
      const ChatMessage = require('prismarine-chat')(bot.registry);
      log.push({ t: Date.now(), m: ChatMessage.fromNotch(d.text).toString() });
    } catch (e) { log.push({ t: Date.now(), m: '?' }) }
  };
  bot._client.on('action_bar', onAb);
  bot.chat('/ecoute');
  await sleep(2500);
  const y = bot.entity.position.y;
  await walkTowards(bot, new Vec3(150, y + 1.6, -100.5), 3000, { sprint: true });
  await sleep(1500);
  bot._client.removeListener('action_bar', onAb);
  bot.chat('/ecoute off');
  await sleep(500);
  rcon(`deop ${NAME}`);
  const iRep = log.findIndex((e) => /Brume te repousse|Brume est épaisse/.test(e.m));
  const spy = log.filter((e) => /coute/.test(e.m)).length;
  let visibleMs = null;
  if (iRep >= 0) {
    const next = log.slice(iRep + 1).find((e) => !/Brume/.test(e.m));
    visibleMs = next ? next.t - log[iRep].t : null;
  }
  console.log(`   barres d'action reçues : ${log.map((e) => e.m.slice(0, 40)).join(' || ')}`);
  check('écoute : l\'indicateur 🎧 est bien envoyé', spy > 0, `${spy} indicateur(s)`);
  check('Brume + écoute : le message de la Brume s\'affiche', iRep >= 0, '');
  check('Brume + écoute : le message de la Brume reste lisible ≥ 1,5 s avant d\'être remplacé', visibleMs === null || visibleMs >= 1500,
    visibleMs === null ? 'pas remplacé' : `remplacé par l'indicateur d'écoute au bout de ${visibleMs} ms`);
}

const GROUPS = { carte: testMapTheft, feu: testFire, arbre: testTree, admin: testAdminInGame, barres: testActionBars };

(async () => {
  let wanted = process.argv.slice(2);
  if (wanted.length === 0 || wanted[0] === 'all') wanted = Object.keys(GROUPS);
  bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(1500);
  prepareArena();
  rcon(`gamemode survival ${NAME}`, `effect give ${NAME} minecraft:resistance infinite 255 true`,
    `effect give ${NAME} minecraft:saturation infinite 255 true`, `effect give ${NAME} minecraft:fire_resistance infinite 0 true`);
  for (const g of wanted) {
    console.log(`\n── ${g} ──`);
    try { await GROUPS[g]() } catch (e) { check(`${g} : exception`, false, e.stack) }
    bot.clearControlStates();
    if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  }
  const failed = L.summary();
  bot.quit();
  setTimeout(() => process.exit(failed ? 1 : 0), 500);
})();
setTimeout(() => { console.log('TIMEOUT GLOBAL'); L.summary(); process.exit(4) }, 10 * 60 * 1000);
