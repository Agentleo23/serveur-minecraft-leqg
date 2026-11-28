// Portails du Nether et Brume : aller-retour, portails reliés, déviation, Nether fermé (bot en survie + RCON).
// Usage : PORT=25663 RCON=25763 SERVER_LOG=<dossier>/server.log node brume-portails.js [e] [a] [c] [b] [f] [d]
//         (sans argument : tous ; SERVER_LOG sert au scénario b, qui lit le journal de débogage)
//   e : avant le chapitre 4, un portail ne s'allume pas (briquet du joueur) et un portail déjà allumé ne mène nulle part ;
//   a : aller-retour par son propre portail (le centre de recherche du retour tombe dans la Brume, à ~50 blocs) ;
//   c : un 2e portail du Nether dont la cible (×8) est dans la Brume mais à < 128 blocs du portail de surface → relié ;
//   b : un portail du Nether lointain (aucun portail à portée en surface) → pas de portail créé dans la Brume, dévié au
//       Sanctuaire, sans étouffer ;
//   f : le portail le plus proche du centre de recherche est dans la Brume → arrivée déviée au Sanctuaire ;
//   d : surface → Nether marche toujours et la bordure du Nether ne change pas.
// Le portail de surface est construit dans un chunk libre voisin du Sanctuaire (lu dans « leqg sanctuaire info ») :
// à +14 blocs à l'est et -16 blocs au nord du centre (hors de la zone protégée du Sanctuaire).
const L = require('./brume-lib');
const { rcon, check, serverPos, serverDim, createBot, waitSpawn, waitFor, sleep, Vec3 } = L;

const NAME = process.env.BOT || 'BotPortail';
let bot;
const fmt = (p) => p ? `(${p.x.toFixed(1)}, ${p.y.toFixed(1)}, ${p.z.toFixed(1)})` : 'null';
const dist2 = (p, x, z) => p ? Math.hypot(p.x - x, p.z - z) : Infinity;
const saw = (re) => bot.inbox.some((m) => re.test(m));
const clearMsgs = () => { bot.inbox.length = 0; bot.actionBars.length = 0 };
const ok = (out) => /passed/i.test(out) && !/failed/i.test(out);

// géométrie (calculée depuis le Sanctuaire)
const G = {};
function geometry () {
  const info = rcon('leqg sanctuaire info');
  const m = info.match(/centre (-?\d+) (-?\d+) (-?\d+) \(chunk (-?\d+), (-?\d+)\), spawn (-?\d+) (-?\d+) (-?\d+)/);
  if (!m) throw new Error('Sanctuaire introuvable : ' + info);
  const [cx, cy, cz, , , sx, sy, sz] = m.slice(1).map(Number);
  G.spawn = { x: sx + 0.5, y: sy, z: sz + 0.5 };
  G.y = cy + 1; // sol du portail (au niveau du Sanctuaire)
  G.px = cx + 14; // portail de surface : cadre x px-1..px+2, plan z = pz
  G.pz = cz - 16;
  G.portal = { x: G.px + 0.5, z: G.pz + 0.5 }; // bloc de portail du bas, côté ouest
  // portail du Nether pré-construit : décalé de +6 blocs en x par rapport à (surface ÷ 8) → retour à ~50 blocs
  G.n1 = { x: Math.floor(G.portal.x / 8) + 6, y: 100, z: Math.floor(G.portal.z / 8) };
  // 2e portail du Nether (scénario c) : cible ×8 à ~94 blocs à l'est et ~100 au sud du portail de surface
  // (dans le carré de recherche de 128 blocs), salle séparée de celle de n1
  G.n2 = { x: G.n1.x + 6, y: 100, z: G.n1.z + 12 };
  // portail lointain (scénario b)
  G.n3 = { x: 60, y: 100, z: 60 };
  console.log('géométrie', JSON.stringify(G));
}

/** Cadre d'obsidienne 4×5 dans le plan z (axe x), intérieur vide. */
function frameCmds (dim, x0, y, z, light) {
  const pre = `execute in minecraft:${dim} run `;
  const cmds = [
    // salle close dans le Nether (sinon un piglin ou un hoglin pousse le bot hors de la plateforme)
    ...(dim === 'the_nether' ? [pre + `fill ${x0 - 5} ${y - 1} ${z - 5} ${x0 + 6} ${y + 7} ${z + 5} minecraft:obsidian hollow`] : []),
    pre + `fill ${x0 - 4} ${y - 1} ${z - 4} ${x0 + 5} ${y - 1} ${z + 4} minecraft:obsidian`,
    pre + `fill ${x0 - 4} ${y} ${z - 4} ${x0 + 5} ${y + 6} ${z + 4} minecraft:air`,
    pre + `fill ${x0 - 1} ${y} ${z} ${x0 + 2} ${y + 4} ${z} minecraft:obsidian`,
    pre + `fill ${x0} ${y + 1} ${z} ${x0 + 1} ${y + 3} ${z} minecraft:air`
  ];
  if (light) cmds.push(pre + `setblock ${x0} ${y + 1} ${z} minecraft:fire`);
  return cmds;
}

async function enterPortalAndWait (dim, x, y, z, wantDim, timeout = 25000) {
  rcon(`execute in minecraft:${dim} run tp ${NAME} ${x} ${y} ${z}`);
  return waitFor(() => serverDim(NAME) === wantDim, timeout, 500);
}

async function setup () {
  rcon(`gamemode survival ${NAME}`, `effect give ${NAME} minecraft:resistance infinite 255 true`,
    `effect give ${NAME} minecraft:saturation infinite 255 true`, `effect give ${NAME} minecraft:fire_resistance infinite 255 true`,
    `clear ${NAME}`);
}

async function lightWithFlint () {
  rcon(`give ${NAME} minecraft:flint_and_steel 1`, `give ${NAME} minecraft:torch 2`);
  await sleep(800);
  // le bot se tient 2 blocs au sud du cadre, face au nord
  rcon(`tp ${NAME} ${G.px + 0.5} ${G.y} ${G.pz + 2.5} 180 30`);
  await sleep(1200);
  await bot.equip(bot.inventory.items().find((i) => i.name === 'torch'), 'hand');
  try { await bot.activateBlock(bot.blockAt(new Vec3(G.px - 2, G.y - 1, G.pz + 2)), new Vec3(0, 1, 0)) } catch (e) { /* échauffement */ }
  await sleep(600);
  await bot.equip(bot.inventory.items().find((i) => i.name === 'flint_and_steel'), 'hand');
  for (let attempt = 0; attempt < 5; attempt++) {
    const target = bot.blockAt(new Vec3(G.px, G.y, G.pz));
    try { await bot.activateBlock(target, new Vec3(0, 1, 0)) } catch (e) { /* réessai */ }
    await sleep(1000);
    const out = rcon(`execute if block ${G.px} ${G.y + 1} ${G.pz} minecraft:fire`, `execute if block ${G.px} ${G.y + 1} ${G.pz} minecraft:nether_portal`);
    if (/passed/i.test(out)) return out;
  }
  return rcon(`execute if block ${G.px} ${G.y + 1} ${G.pz} minecraft:fire`, `execute if block ${G.px} ${G.y + 1} ${G.pz} minecraft:nether_portal`);
}

// ─────────────────────────── e : avant le chapitre 4 ───────────────────────────
async function testE () {
  rcon('leqg chapitre 3 silencieux');
  rcon(...frameCmds('overworld', G.px, G.y, G.pz, false));
  await sleep(500);
  clearMsgs();
  const out = await lightWithFlint();
  const lines = out.split('\n').filter((l) => /passed|failed/i.test(l));
  check('e. chapitre 3 : briquet du joueur → feu mais pas de portail', /passed/i.test(lines[0] || '') && /failed/i.test(lines[1] || ''), lines.join(' / '));
  check('e. message « Le Cœur n\'est pas encore assez fort »', saw(/pas encore assez fort/), bot.inbox.slice(-3).join(' | '));
  // un portail déjà allumé (posé par commande) ne mène nulle part avant le chapitre 4
  rcon(`fill ${G.px} ${G.y + 1} ${G.pz} ${G.px + 1} ${G.y + 3} ${G.pz} minecraft:nether_portal[axis=x]`);
  await sleep(4000); // délai anti-spam du message précédent
  clearMsgs();
  const went = await enterPortalAndWait('overworld', G.portal.x, G.y + 1, G.portal.z, 'minecraft:the_nether', 9000);
  check('e. chapitre 3 : un portail déjà allumé ne mène pas au Nether', !went, serverDim(NAME));
  check('e. message en entrant dans le portail', saw(/pas encore assez fort/), bot.inbox.slice(-3).join(' | '));
  rcon(`tp ${NAME} ${G.px + 0.5} ${G.y} ${G.pz + 2.5}`);
  rcon(`fill ${G.px} ${G.y + 1} ${G.pz} ${G.px + 1} ${G.y + 3} ${G.pz} minecraft:air`);
}

// ─────────────────────────── chapitre 4 : portail de surface allumé par le joueur ───────────────────────────
async function openNether () {
  rcon('leqg chapitre 4 silencieux');
  await sleep(1500);
  rcon(...frameCmds('overworld', G.px, G.y, G.pz, false));
  await sleep(500);
  const out = await lightWithFlint();
  check('chapitre 4 : le joueur allume son portail de surface', /passed/i.test(out.split('\n').filter((l) => /passed|failed/i.test(l))[1] || ''), out.replace(/\n/g, ' '));
  // portails du Nether pré-construits (n1 relié au portail de surface ; n2 pour le scénario c)
  rcon(`execute in minecraft:the_nether run forceload add ${G.n1.x - 16} ${G.n1.z - 16} ${G.n2.x + 16} ${G.n2.z + 16}`,
    `execute in minecraft:the_nether run forceload add ${G.n3.x - 8} ${G.n3.z - 8} ${G.n3.x + 8} ${G.n3.z + 8}`);
  await sleep(1500);
  rcon(...frameCmds('the_nether', G.n1.x, G.n1.y, G.n1.z, true));
  rcon(...frameCmds('the_nether', G.n2.x, G.n2.y, G.n2.z, true));
  await sleep(800);
  const o1 = rcon(`execute in minecraft:the_nether if block ${G.n1.x} ${G.n1.y + 1} ${G.n1.z} minecraft:nether_portal`,
    `execute in minecraft:the_nether if block ${G.n2.x} ${G.n2.y + 1} ${G.n2.z} minecraft:nether_portal`);
  check('portails du Nether n1 et n2 allumés', ok(o1), o1.replace(/\n/g, ' '));
}

let borderBefore = null;
// ─────────────────────────── a : aller-retour ───────────────────────────
async function testA () {
  borderBefore = rcon('execute in minecraft:the_nether run worldborder get').trim().split('\n').pop();
  clearMsgs();
  const went = await enterPortalAndWait('overworld', G.portal.x, G.y + 1, G.portal.z, 'minecraft:the_nether');
  await sleep(1500);
  let sp = serverPos(NAME);
  check('a/d. surface → Nether : le joueur passe', went, `${serverDim(NAME)} ${fmt(sp)}`);
  check('a. arrivé au portail du Nether relié (n1)', went && dist2(sp, G.n1.x + 1, G.n1.z + 0.5) < 3, `${fmt(sp)} vs n1 (${G.n1.x}, ${G.n1.z})`);
  // sortir du portail, puis y revenir
  rcon(`execute in minecraft:the_nether run tp ${NAME} ${G.n1.x + 0.5} ${G.n1.y} ${G.n1.z + 3.5}`);
  await sleep(3000);
  clearMsgs();
  const back = await enterPortalAndWait('the_nether', G.n1.x + 0.5, G.n1.y + 1, G.n1.z + 0.5, 'minecraft:overworld');
  await sleep(2500);
  sp = serverPos(NAME);
  const center = { x: (G.n1.x + 0.5) * 8, z: (G.n1.z + 0.5) * 8 };
  console.log(`   centre de recherche du retour ≈ (${center.x}, ${center.z}), chunk (${Math.floor(center.x / 16)}, ${Math.floor(center.z / 16)})`);
  check('a. retour du Nether : arrivé à SON portail (pas dévié)', back && dist2(sp, G.portal.x + 0.5, G.portal.z) < 3,
    `${serverDim(NAME)} ${fmt(sp)} ; portail de surface (${G.portal.x}, ${G.portal.z}) ; Sanctuaire (${G.spawn.x}, ${G.spawn.z}) à ${dist2(sp, G.spawn.x, G.spawn.z).toFixed(0)} blocs`);
  check('a. pas de message « La Brume a dévié le portail »', !saw(/dévié le portail/), bot.inbox.slice(-3).join(' | '));
  rcon(`tp ${NAME} ${G.px + 0.5} ${G.y} ${G.pz + 3.5}`);
  await sleep(2000);
}

// ─────────────────────────── c : un 2e portail du Nether relié au même portail de surface ───────────────────────────
async function testC () {
  const went = await enterPortalAndWait('overworld', G.portal.x, G.y + 1, G.portal.z, 'minecraft:the_nether');
  await sleep(1500);
  rcon(`execute in minecraft:the_nether run tp ${NAME} ${G.n2.x + 0.5} ${G.n2.y} ${G.n2.z + 3.5}`);
  await sleep(3000);
  clearMsgs();
  const back = went && await enterPortalAndWait('the_nether', G.n2.x + 0.5, G.n2.y + 1, G.n2.z + 0.5, 'minecraft:overworld');
  await sleep(2500);
  const sp = serverPos(NAME);
  const target = { x: (G.n2.x + 0.5) * 8, z: (G.n2.z + 0.5) * 8 };
  check('c. 2e portail du Nether (cible ×8 dans la Brume, portail de surface à portée) → relié au portail de surface',
    back && dist2(sp, G.portal.x + 0.5, G.portal.z) < 3,
    `${serverDim(NAME)} ${fmt(sp)} ; cible ×8 (${target.x}, ${target.z}) ; portail (${G.portal.x}, ${G.portal.z})`);
  check('c. pas de message « dévié »', !saw(/dévié le portail/), bot.inbox.slice(-3).join(' | '));
  rcon(`tp ${NAME} ${G.px + 0.5} ${G.y} ${G.pz + 3.5}`);
  await sleep(2000);
}

// ─────────────────────────── b : portail du Nether lointain ───────────────────────────
async function testB () {
  const went = await enterPortalAndWait('overworld', G.portal.x, G.y + 1, G.portal.z, 'minecraft:the_nether');
  await sleep(1500);
  rcon(...frameCmds('the_nether', G.n3.x, G.n3.y, G.n3.z, true));
  await sleep(800);
  const lit = rcon(`execute in minecraft:the_nether if block ${G.n3.x} ${G.n3.y + 1} ${G.n3.z} minecraft:nether_portal`);
  check('b. portail lointain allumé dans le Nether', ok(lit), lit.trim().split('\n').pop());
  rcon(`execute in minecraft:the_nether run tp ${NAME} ${G.n3.x + 0.5} ${G.n3.y} ${G.n3.z + 3.5}`);
  await sleep(2000);
  clearMsgs();
  const back = went && await enterPortalAndWait('the_nether', G.n3.x + 0.5, G.n3.y + 1, G.n3.z + 0.5, 'minecraft:overworld', 60000);
  await sleep(3000);
  const sp = serverPos(NAME);
  check('b. portail lointain (sortie dans la Brume) → dévié au Sanctuaire', back && dist2(sp, G.spawn.x, G.spawn.z) < 3,
    `${serverDim(NAME)} ${fmt(sp)} ; Sanctuaire (${G.spawn.x}, ${G.spawn.z})`);
  check('b. message « La Brume a dévié le portail »', saw(/dévié le portail/), bot.inbox.slice(-3).join(' | '));
  const h = rcon(`data get entity ${NAME} Health`);
  const health = parseFloat((h.match(/: ([\d.]+)f/) || [])[1] || '0');
  check('b. sans étouffer (pas enfermé, vie intacte)', health >= 19.9 && !/suffocat|In Wall/i.test(bot.inbox.join(' ')), `vie ${health}`);
  // aucun portail créé dans la Brume : le journal de débogage donne l'endroit refusé
  const log = require('fs').readFileSync(process.env.SERVER_LOG || '/dev/null', 'utf8');
  const m = [...log.matchAll(/Portail de sortie que Minecraft voulait créer en (-?[\d.]+), (-?[\d.]+), (-?[\d.]+) \(chunk (-?\d+), (-?\d+), Brume\) refusé/g)].pop();
  if (m) {
    const [x, y, z] = [m[1], m[2], m[3]].map((v) => Math.floor(parseFloat(v)));
    rcon(`execute in minecraft:overworld run forceload add ${x} ${z}`);
    await sleep(1500);
    const o = rcon(`execute in minecraft:overworld if block ${x} ${y} ${z} minecraft:nether_portal`,
      `execute in minecraft:overworld if block ${x} ${y} ${z} minecraft:obsidian`);
    check('b. aucun portail ni cadre créé dans la Brume (endroit refusé, lu dans le journal)', !/passed/i.test(o) && /failed/i.test(o), `${x} ${y} ${z} : ${o.replace(/\n/g, ' ')}`);
  } else {
    check('b. ligne de débogage « Portail de sortie … refusé » (SERVER_LOG + /leqg debug brume on)', false, 'absente');
  }
}

// ─────────── f : le portail le plus proche du centre de recherche est DANS la Brume → dévié à l'arrivée ───────────
async function testF () {
  // portail allumé par commande dans un chunk de Brume, à 4 blocs du centre de recherche du retour depuis n1
  const fx = (G.n1.x + 0.5) * 8 + 4; const fz = (G.n1.z + 0.5) * 8 - 4;
  rcon(`forceload add ${fx - 8} ${fz - 8} ${fx + 8} ${fz + 8}`);
  await sleep(1500);
  rcon(...frameCmds('overworld', fx, G.y, fz, false), `fill ${fx} ${G.y + 1} ${fz} ${fx + 1} ${G.y + 3} ${fz} minecraft:nether_portal[axis=x]`);
  const went = await enterPortalAndWait('overworld', G.portal.x, G.y + 1, G.portal.z, 'minecraft:the_nether');
  await sleep(1500);
  rcon(`execute in minecraft:the_nether run tp ${NAME} ${G.n1.x + 0.5} ${G.n1.y} ${G.n1.z + 3.5}`);
  await sleep(3000);
  clearMsgs();
  const back = went && await enterPortalAndWait('the_nether', G.n1.x + 0.5, G.n1.y + 1, G.n1.z + 0.5, 'minecraft:overworld');
  await sleep(3000);
  const sp = serverPos(NAME);
  check('f. portail existant dans la Brume (le plus proche) → arrivée déviée au Sanctuaire', back && dist2(sp, G.spawn.x, G.spawn.z) < 3,
    `${serverDim(NAME)} ${fmt(sp)} ; portail de Brume (${fx}, ${fz}) chunk (${Math.floor(fx / 16)}, ${Math.floor(fz / 16)})`);
  check('f. message « La Brume a dévié le portail »', saw(/dévié le portail/), bot.inbox.slice(-3).join(' | '));
  rcon(`fill ${fx - 4} ${G.y - 1} ${fz - 4} ${fx + 5} ${G.y + 6} ${fz + 4} minecraft:air`);
}

// ─────────────────────────── d : bordure du Nether inchangée ───────────────────────────
async function testD () {
  const after = rcon('execute in minecraft:the_nether run worldborder get').trim().split('\n').pop();
  check('d. bordure du Nether inchangée par les voyages', borderBefore === null || after === borderBefore, `${borderBefore} → ${after}`);
  const info = rcon('leqg brume nether');
  check('d. « leqg brume nether » : ouvert avec bordure', /ouvert/.test(info) && /bordure \d+ blocs/.test(info), info.trim());
}

(async () => {
  let wanted = process.argv.slice(2);
  if (wanted.length === 0) wanted = ['e', 'a', 'c', 'b', 'f', 'd'];
  bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(1500);
  geometry();
  rcon(`forceload add ${G.px - 16} ${G.pz - 16} ${G.px + 16} ${G.pz + 16}`, 'leqg debug brume on');
  await setup();
  const groups = { e: testE, a: testA, c: testC, b: testB, f: testF, d: testD };
  let opened = false;
  for (const g of wanted) {
    console.log(`\n── ${g} ──`);
    try {
      if (g !== 'e' && !opened) { await openNether(); opened = true }
      await groups[g]();
    } catch (e) {
      check(`${g} : exception`, false, e.stack);
    }
  }
  rcon('forceload remove all', 'execute in minecraft:the_nether run forceload remove all', 'leqg debug brume off');
  const failed = L.summary();
  bot.quit();
  setTimeout(() => process.exit(failed ? 1 : 0), 500);
})();
setTimeout(() => { console.log('TIMEOUT GLOBAL'); L.summary(); process.exit(4) }, 10 * 60 * 1000);
