// Main secondaire (module progression + livraisons de quêtes) : ce que le joueur tient dans sa seconde main est
// compté (« Sur toi ») et pris par « Déposer », après l'inventaire, sans jamais prendre ce qui est protégé
// (talkie-walkie, objet renommé, bouclier usé, trésor sur une ligne « au choix ») ; l'armure n'est jamais prise.
// « Déposer » laisse aussi ce qui ne s'empile pas en main secondaire (un bouclier neuf, sur une ligne de boucliers),
// comme le dit son bouton, et le rappelle dans le chat ; un clic sur la ligne du bouclier le prend. Aussi : une
// livraison de torches à Elya depuis la main secondaire.
// À lancer sur n'importe quel monde (le scénario change de chapitre par RCON et revient au chapitre I).
// Usage : PORT=25682 RCON=25782 node progression-mainsecondaire.js
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary, Vec3 } = L;

const NAME = process.env.BOT || 'Gaucher';
const OFF = 45; // case de la main secondaire dans l'inventaire mineflayer
const LINE_SLOTS = [19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34];

/** Un objet ordinaire (empilable par 64) pour chaque ligne possible. */
const EXAMPLE = {
  '#logs': 'oak_log', '#planks': 'oak_planks', '#stone_tool_materials': 'cobblestone', '#wool': 'white_wool',
  '@nourriture': 'bread', '#meat': 'cooked_beef', '#fishes': 'cod', '#saplings': 'oak_sapling', '#small_flowers': 'poppy',
  '#coals': 'coal', '#lanterns': 'lantern', '#rails': 'rail', '#stone_bricks': 'stone_bricks'
};
const UNSTACKABLE = /^(#beds|#eggs|IRON_PICKAXE|SHIELD|BUCKET|SHEARS|FLINT_AND_STEEL|COMPASS|IRON_CHESTPLATE|MINECART|CLOCK|SPYGLASS|DIAMOND_PICKAXE)$/;

function offering () {
  const out = rcon('leqg requete info');
  const lines = [];
  for (const m of out.matchAll(/(\d+)\/(\d+) \[([^\]|]+)(?:\|[^\]]*)?\]/g)) {
    lines.push({ done: parseInt(m[1]), req: parseInt(m[2]), spec: m[3].trim() });
  }
  return { out, lines };
}
const line = (spec) => offering().lines.find((l) => l.spec === spec);

function flat (c) {
  if (typeof c === 'string') return c;
  let s = c.text || '';
  for (const e of c.extra || []) s += flat(e);
  return s;
}
function lore (it) {
  try {
    if (it && it.customLore) return it.customLore.map((l) => flat(typeof l === 'string' ? JSON.parse(l) : l)).join(' | ');
    const nbt = it && it.nbt && it.nbt.value && it.nbt.value.display && it.nbt.value.display.value.Lore;
    if (nbt) return nbt.value.value.map((l) => { try { return flat(JSON.parse(l)); } catch (e) { return l; } }).join(' | ');
  } catch (e) { /* */ }
  return '';
}

async function openCoeur (bot, coeur) {
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  await sleep(300);
  await bot.lookAt(coeur.offset(0.5, 0.5, 0.5));
  await sleep(300);
  const opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.activateBlock(bot.blockAt(coeur));
  const w = await Promise.race([opened, sleep(4000).then(() => null)]);
  await sleep(500);
  return w ? bot.currentWindow : null;
}

/** Case du menu dont l'icône est cet objet (ligne de l'offrande). */
function slotOf (w, itemName) {
  return LINE_SLOTS.find((s) => w.slots[s] && w.slots[s].name === itemName);
}

function offHand (bot) {
  const it = bot.inventory.slots[OFF];
  return it ? { name: it.name, count: it.count } : { name: 'air', count: 0 };
}
function total (bot, name) {
  return bot.inventory.items().filter((i) => i.name === name).reduce((n, i) => n + i.count, 0) +
    (bot.inventory.slots[OFF] && bot.inventory.slots[OFF].name === name ? bot.inventory.slots[OFF].count : 0);
}
const last = (bot, n = 4) => bot.inbox.slice(-n).join(' ⏎ ');

async function deposit (bot, coeur, slot) {
  const w = await openCoeur(bot, coeur);
  if (!w) return false;
  bot.inbox.length = 0;
  await bot.clickWindow(slot, 0, 0);
  await sleep(1200);
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  await sleep(400);
  return true;
}

/** Relance (admin) jusqu'à ce qu'une ligne vérifie {@code pred} ; null si rien en {@code tries} essais. */
function rerollUntil (pred, tries = 60) {
  for (let i = 0; i < tries; i++) {
    const o = offering();
    const l = o.lines.find(pred);
    if (l) return l;
    rcon('leqg requete reroll');
  }
  return null;
}

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  const m = rcon('leqg sanctuaire info').match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  const [cx, fy, cz] = [parseInt(m[1]), parseInt(m[2]), parseInt(m[3])];
  const coeur = new Vec3(cx, fy + 2, cz - 6);
  // un nouveau venu reçoit sa part des rites déjà accomplis 5 s après son arrivée : l'attendre avant de vider
  await sleep(6500);
  rcon('leqg debug progression on', `gamemode survival ${NAME}`, `clear ${NAME}`, 'leqg victoire annuler',
    'leqg chapitre 1 silencieux', `tp ${NAME} ${cx + 0.5} ${fy + 1} ${cz - 2.5} 180 0`);
  await sleep(2500);
  console.log('distance au Cœur', bot.entity.position.distanceTo(coeur.offset(0.5, 0.5, 0.5)).toFixed(1));

  // 1) le rite de l'Éveil : 64 torches tenues dans la main secondaire, rien d'autre
  rcon('leqg requete rite');
  await sleep(1500);
  let torch = line('TORCH');
  check('rite I : une ligne de torches', !!torch, offering().out.trim());
  rcon(`item replace entity ${NAME} weapon.offhand with minecraft:torch 64`);
  await sleep(800);
  let w = await openCoeur(bot, coeur);
  let s = w ? slotOf(w, 'torch') : undefined;
  check('menu : « Sur toi : 64 » compte la main secondaire', s !== undefined && /Sur toi : 64/.test(lore(w.slots[s])), s !== undefined ? lore(w.slots[s]) : 'pas de ligne torche');
  if (w) bot.closeWindow(w);
  await deposit(bot, coeur, 40);
  const after = line('TORCH');
  check('« Déposer » prend les torches de la main secondaire', after && after.done === torch.req,
    `${after ? after.done : '?'}/${torch.req} ; ${last(bot)}`);
  check('le reste reste dans la main secondaire', offHand(bot).name === 'torch' && offHand(bot).count === 64 - torch.req,
    JSON.stringify(offHand(bot)));
  check('message : offrande acceptée', bot.inbox.some((x) => /accepte ton offrande/.test(x) && /Torch|Torche/.test(x)), last(bot));

  // 2) objet renommé dans la main secondaire (ligne de torches d'un rite neuf) : gardé exprès
  rcon(`clear ${NAME}`, 'leqg requete rite');
  await sleep(1500);
  torch = line('TORCH');
  rcon(`item replace entity ${NAME} weapon.offhand with minecraft:torch[custom_name="Torche porte-bonheur"] 10`);
  await sleep(800);
  w = await openCoeur(bot, coeur);
  s = w ? slotOf(w, 'torch') : undefined;
  check('menu : la torche renommée ne compte pas, et c\'est expliqué', s !== undefined && /Tu n'en as pas sur toi/.test(lore(w.slots[s])) &&
    /Gardés exprès \(pas offerts\) : 10 renommés/.test(lore(w.slots[s])), s !== undefined ? lore(w.slots[s]) : '');
  if (w) bot.closeWindow(w);
  await deposit(bot, coeur, 40);
  check('renommée en main secondaire : rien de pris', line('TORCH').done === 0 && offHand(bot).count === 10, JSON.stringify(offHand(bot)));
  check('message : « laissé exprès … 10 renommés »', bot.inbox.some((x) => /laissé exprès/.test(x) && /10 renommés/.test(x)), last(bot));

  // 3) talkie-walkie en main secondaire, casque porté : jamais pris
  rcon(`clear ${NAME}`, `radio donner ${NAME}`);
  await sleep(800);
  rcon(`item replace entity ${NAME} weapon.offhand from entity ${NAME} hotbar.0`, `item replace entity ${NAME} hotbar.0 with minecraft:air`,
    `item replace entity ${NAME} armor.head with minecraft:leather_helmet`, `give ${NAME} minecraft:torch 5`);
  await sleep(800);
  const radio = offHand(bot);
  await deposit(bot, coeur, 40);
  check('talkie en main secondaire : il reste', radio.name !== 'air' && offHand(bot).name === radio.name && offHand(bot).count === 1,
    `${JSON.stringify(radio)} → ${JSON.stringify(offHand(bot))}`);
  check('armure portée : jamais prise', bot.inventory.slots[5] && bot.inventory.slots[5].name === 'leather_helmet');
  check('les 5 torches de l\'inventaire sont prises', line('TORCH').done === 5 && total(bot, 'torch') === 0, last(bot));

  // 4) ligne ordinaire : l'inventaire d'abord, puis la main secondaire
  rcon(`clear ${NAME}`, 'leqg chapitre 2 silencieux', 'leqg chapitre 1 silencieux');
  await sleep(800);
  const ordinary = rerollUntil((l) => !UNSTACKABLE.test(l.spec) && l.req >= 6 && l.req <= 56 && (EXAMPLE[l.spec] || !l.spec.startsWith('#')));
  check('offrande ordinaire avec une ligne empilable', !!ordinary, offering().out.trim());
  if (ordinary) {
    const item = EXAMPLE[ordinary.spec] || ordinary.spec.toLowerCase();
    rcon(`give ${NAME} minecraft:${item} 3`, `item replace entity ${NAME} weapon.offhand with minecraft:${item} ${ordinary.req + 5}`);
    await sleep(800);
    w = await openCoeur(bot, coeur);
    s = w ? LINE_SLOTS.find((x) => w.slots[x] && w.slots[x].name === item) : undefined;
    check(`menu : « Sur toi : ${ordinary.req + 8} » (inventaire + main secondaire)`, s !== undefined &&
      new RegExp(`Sur toi : ${ordinary.req + 8}`).test(lore(w.slots[s])), s !== undefined ? lore(w.slots[s]) : 'ligne introuvable');
    if (w && s !== undefined) {
      bot.inbox.length = 0;
      await bot.clickWindow(s, 0, 0); // « déposer seulement cet objet »
      await sleep(1200);
      bot.closeWindow(bot.currentWindow);
      await sleep(400);
    }
    const l2 = line(ordinary.spec);
    check('ligne ordinaire remplie (clic sur la ligne)', l2 && l2.done === ordinary.req, `${l2 ? l2.done : '?'}/${ordinary.req} ; ${last(bot)}`);
    check('inventaire vidé d\'abord, 8 restent en main secondaire', total(bot, item) === 8 && offHand(bot).name === item && offHand(bot).count === 8,
      `main secondaire ${JSON.stringify(offHand(bot))}, total ${total(bot, item)}`);
  }

  // 5) bouclier usé en main secondaire (ligne SHIELD du chapitre II) : gardé ; un bouclier neuf est pris
  rcon(`clear ${NAME}`, 'leqg chapitre 2 silencieux');
  await sleep(800);
  const shield = rerollUntil((l) => l.spec === 'SHIELD', 150);
  check('chapitre II : une ligne de boucliers', !!shield);
  if (shield) {
    rcon(`item replace entity ${NAME} weapon.offhand with minecraft:shield[damage=50]`, `give ${NAME} minecraft:shield 1`);
    await sleep(800);
    await deposit(bot, coeur, 40);
    const l3 = line('SHIELD');
    check('bouclier usé en main secondaire : il reste', offHand(bot).name === 'shield' && l3.done === 1, `${l3.done}/${l3.req}, ${last(bot)}`);
    check('le bouclier neuf de l\'inventaire est pris', bot.inventory.items().filter((i) => i.name === 'shield').length === 0);
    check('message : « Gardés exprès … 1 usé »', bot.inbox.some((x) => /Gardés exprès/.test(x) && /1 usé/.test(x)), last(bot));
  }

  // 5 bis) bouclier NEUF tenu en main secondaire (ligne SHIELD) : c'est l'équipement du joueur, « Déposer » le laisse
  //        (et le dit) ; un clic sur la ligne du bouclier, lui, le prend
  rcon(`clear ${NAME}`);
  const freshShield = rerollUntil((l) => l.spec === 'SHIELD' && l.done === 0, 150);
  check('chapitre II : une ligne de boucliers pas encore entamée', !!freshShield);
  if (freshShield) {
    rcon(`item replace entity ${NAME} weapon.offhand with minecraft:shield`);
    await sleep(800);
    w = await openCoeur(bot, coeur);
    s = w ? slotOf(w, 'shield') : undefined;
    check('menu : « Sur toi : 1 » (le bouclier tenu compte pour sa ligne)', s !== undefined && /Sur toi : 1\b/.test(lore(w.slots[s])) &&
      /Clic : déposer seulement cet objet/.test(lore(w.slots[s])), s !== undefined ? lore(w.slots[s]) : 'pas de ligne bouclier');
    const button = w ? lore(w.slots[40]) : '';
    check('bouton « Déposer » : dans la main secondaire, seulement ce qui s\'empile', /dans ton inventaire, et seulement \| ce qui s'empile dans ta main \| secondaire \(torches, pain…\)\./.test(button) &&
      !/équipement/.test(button), button);
    if (w) bot.closeWindow(w);
    await deposit(bot, coeur, 40);
    let l4 = line('SHIELD');
    check('« Déposer » laisse le bouclier neuf de la main secondaire', l4.done === 0 && offHand(bot).name === 'shield',
      `${l4.done}/${l4.req}, main secondaire ${JSON.stringify(offHand(bot))} ; ${last(bot)}`);
    check('message : ce que tu tiens en main secondaire reste, clic sur sa ligne pour l\'offrir', bot.inbox.some((x) => /Ce que tu tiens en main secondaire/.test(x) &&
      /Shield|Bouclier/.test(x) && /clique sur sa ligne/.test(x)), last(bot));
    check('pas de « Tu n\'as rien sur toi » (il a bien un bouclier)', !bot.inbox.some((x) => /Tu n'as rien sur toi/.test(x)), last(bot));
    w = await openCoeur(bot, coeur);
    s = w ? slotOf(w, 'shield') : undefined;
    if (w && s !== undefined) {
      bot.inbox.length = 0;
      await bot.clickWindow(s, 0, 0); // « déposer seulement cet objet »
      await sleep(1200);
      if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
      await sleep(400);
    }
    l4 = line('SHIELD');
    check('clic sur la ligne du bouclier : le bouclier de la main secondaire est pris', l4.done === 1 && offHand(bot).name === 'air',
      `${l4.done}/${l4.req}, main secondaire ${JSON.stringify(offHand(bot))} ; ${last(bot)}`);
    check('message : offrande acceptée (1 bouclier)', bot.inbox.some((x) => /accepte ton offrande/.test(x) && /1 × (Shield|Bouclier)/.test(x)), last(bot));
  }

  // 6) trésor sur une ligne « au choix » : pomme dorée en main secondaire, jamais offerte comme « nourriture »
  rcon(`clear ${NAME}`);
  const food = rerollUntil((l) => l.spec === '@nourriture', 150);
  if (food) {
    rcon(`item replace entity ${NAME} weapon.offhand with minecraft:golden_apple 3`, `give ${NAME} minecraft:bread 2`);
    await sleep(800);
    await deposit(bot, coeur, 40);
    check('pomme dorée en main secondaire : gardée (ligne « au choix »)', offHand(bot).name === 'golden_apple' && offHand(bot).count === 3 &&
      line('@nourriture').done === 2, `${JSON.stringify(offHand(bot))} ; ${last(bot)}`);
  } else {
    console.log('(pas de ligne « Nourriture » obtenue : vérification sautée)');
  }

  // 7) livraison à Elya (ItemSpec.take) : torches tenues dans la main secondaire
  rcon(`clear ${NAME}`, 'leqg chapitre 1 silencieux', 'leqg quete elya definir elya-veilleurs');
  await sleep(1000);
  rcon(`item replace entity ${NAME} weapon.offhand with minecraft:torch 64`, `tp ${NAME} ${cx - 3.5} ${fy + 1} ${cz - 3.5} 180 0`);
  await sleep(1500);
  const anchor = new Vec3(cx - 3.5, fy + 1, cz - 5.5);
  const elya = Object.values(bot.entities).filter((e) => e !== bot.entity && e.position.distanceTo(anchor) < 3 && e.name !== 'item')
    .sort((a, b) => a.position.distanceTo(anchor) - b.position.distanceTo(anchor))[0];
  check('Elya trouvée', !!elya);
  if (elya) {
    bot.inbox.length = 0;
    await bot.lookAt(elya.position.offset(0, 1.6, 0), true);
    await sleep(300);
    bot.setControlState('sneak', true);
    await sleep(400);
    bot._client.write('use_entity', { target: elya.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking: true });
    await sleep(600);
    bot.setControlState('sneak', false);
    await sleep(1500);
    const given = bot.inbox.find((x) => /Tu remets à Elya/.test(x));
    const n = given ? parseInt((given.match(/(\d+) × /) || [0, 0])[1]) : 0;
    check('livraison à Elya depuis la main secondaire', n > 0 && offHand(bot).name === 'torch' && offHand(bot).count === 64 - n,
      `${given || last(bot, 6)} ; main secondaire ${JSON.stringify(offHand(bot))}`);
  }
  rcon(`clear ${NAME}`);
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 300000);
