// Sceptique de la 2.3.0 : essayer de CASSER LA SURVIE à travers le BedWars et le Build Battle (réutilisable).
// Chaque victime part avec un état de survie riche (`mjtest remplir` : objets enchantés et nommés, armure, bouclier en
// main secondaire, coffre de l'Ender rempli, XP, effets, faim, statistiques…), souvent DANS LE NETHER (plateforme
// d'obsidienne fermée de verre en x 4..28, y 100, z 4..8). Avant le départ : relevé (`mjtest etat`), copie NBT
// (`minijeux-nbt.py`), fichier des progrès (`advancements/<uuid>.json`) et `mjtest infos` (heure propre, barres de boss,
// vol, tableau, météo, bordure, objets au sol, perles, curseur). Au retour (ou à la reconnexion) : tout identique, en
// survie, aucun objet des jeux, plus aucun coffre en cours, aucune tombe.
//   N1 Build Battle, fuites du créatif : pierre par le paquet du créatif, coffre rempli, boîte de Shulker pleine, cadres,
//      supports d'armure, livre, œufs, sac ; un coffre posé puis rempli (Maj+clic), un coffre de l'Ender posé (ne s'ouvre
//      pas), objets jetés (disparaissent), la grille d'artisanat 2×2 remplie par le paquet du créatif, puis /survie
//   N2 Build Battle, une déconnexion à chaque étape (thème, construction, vote, résultats) puis la reconnexion
//   N3 Build Battle, le gagnant part pendant l'écran des résultats : l'autre ne doit pas « gagner par forfait »
//   N4 Build Battle, deux parties en même temps (il quitte la 1re, entre dans la 2e et rentre en survie pendant son
//      vote du thème ; les deux parties continuent : construction, vote) et /survie tapé cinq fois très vite, puis
//      /minijeux et /survie mêlés
//   N5 Build Battle, `leqg redemarrer 5s` qui arrive à zéro en pleine construction (grille d'artisanat remplie)
//   N6 Build Battle, kill -9 (joueurs connectés, après save-all) en pleine construction, puis pendant le vote
//   W4 BedWars, deux équipes de deux : achats (laine, TNT, boule de feu, perle, œuf-pont), objet tenu au curseur puis
//      /survie ; TNT posée puis /survie aussitôt ; perle en vol puis déconnexion (reconnexion pendant la partie) ;
//      boule de feu lancée puis /survie
//   W5 BedWars, /survie pendant le compte à rebours ; mort dans le vide avec son lit (spectateur) puis déconnexion
//      pendant l'attente, reconnexion ; mort dans le vide puis /survie en spectateur ; kill -9 en pleine partie
//   MAJ mise à jour 2.2.1 → 2.3.0 : à lancer sur un serveur NEUF démarré avec le LEQG.jar 2.2.1 ; le scénario arrête
//      le serveur, le redémarre avec <jar-LEQG> (2.3.0), relève les lignes de la console, puis une partie de chaque jeu
// Usage : node sceptique-230.js <port> <rcon> <dossier-serveur> <jar-LEQG> <N1 N2 … W4 W5 | tout | MAJ>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar (avec « mjtest infos »)
// dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrages).
const fs = require('fs');
const path = require('path');
const { execFileSync, spawnSync } = require('child_process');

const PORT = process.argv[2] || '25681';
const RCONP = process.argv[3] || '25781';
const DIR = process.argv[4];
const JAR = process.argv[5];
const WANT = process.argv.slice(6);
process.env.PORT = PORT;
process.env.RCON = RCONP;
const L = require('./bot-lib');
const { sleep, waitFor, Vec3 } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR, 'banc-sceptique');
fs.mkdirSync(OUT, { recursive: true });

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const pending = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
const UUIDS = {};
const pendingDe = (names) => pending().filter((f) => names.some((n) => UUIDS[n] && f.startsWith(UUIDS[n])));
const dim = (n) => { const m = rcon(`data get entity ${n} Dimension`).match(/"([a-z0-9_:]+)"/); return m ? m[1] : null; };
const mode = (n) => { const m = rcon(`data get entity ${n} playerGameType`).match(/: (\d+)$/m); return m ? Number(m[1]) : -1; };
const pos = (n) => L.serverPos(n);
const nbt = (n, tag) => { const f = path.join(OUT, `${tag}.json`); execFileSync('python3', [path.join(TOOLS, 'minijeux-nbt.py'), 'dump', '--port', RCONP, '--dir', DIR, n, f]); return f; };
const nbtDiff = (a, b, ignore = [], marge = 600) => {
  const r = spawnSync('python3', [path.join(TOOLS, 'minijeux-nbt.py'), 'diff', a, b, '--ignore-defaut', '--tolerance', '1e-6', '--marge', String(marge), '--ignore', ...ignore], { encoding: 'utf8' });
  return r.stdout.trim().split('\n').filter((l) => l && !/différence/.test(l));
};
const etat = (n, tag) => {
  rcon(`mjtest etat ${n} ${tag}`);
  const o = JSON.parse(fs.readFileSync(path.join(DIR, 'plugins/MiniJeuxTest', `${tag}.json`), 'utf8'));
  o.__tag = tag; o.__joueur = n;
  return o;
};
const TICKING = ['PLAY_ONE_MINUTE', 'TOTAL_WORLD_TIME', 'TIME_SINCE_REST', 'TIME_SINCE_DEATH'];
function etatDiff (a, b, { margin = 400, pos: tol = 0.001 } = {}) {
  const out = [];
  const r = rcon(`mjtest comparer ${b.__joueur} ${a.__tag} ${b.__tag}`);
  if (!/objets identiques/.test(r)) out.push(r.trim().split('\n').pop());
  for (const k of Object.keys(a)) {
    if (k === 'inventaire' || k === 'ender' || k.startsWith('__')) continue;
    if (k === 'statistiques') {
      for (const s of Object.keys(a.statistiques)) {
        const x = a.statistiques[s]; const y = b.statistiques[s];
        if (TICKING.includes(s)) { if (!(y >= x && y - x <= margin)) out.push(`${s} ${x} → ${y}`); } else if (x !== y) out.push(`${s} ${x} → ${y}`);
      }
    } else if (['x', 'y', 'z'].includes(k)) {
      if (Math.abs(a[k] - b[k]) > tol) out.push(`${k} ${a[k]} → ${b[k]}`);
    } else if (JSON.stringify(a[k]) !== JSON.stringify(b[k])) out.push(`${k} ${JSON.stringify(a[k]).slice(0, 120)} → ${JSON.stringify(b[k]).slice(0, 120)}`);
  }
  return out;
}
const has = (n, id) => /Test passed/.test(rcon(`execute if items entity ${n} container.* ${id}`));
const count = (n, id) => { const m = rcon(`execute if items entity ${n} container.* ${id}`).match(/[Cc]ount: (\d+)/); return m ? Number(m[1]) : 0; };
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 5000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const block = (world, x, y, z, id) => /Test passed/.test(rcon(`execute in ${world} if block ${x} ${y} ${z} ${id}`));
const blocAt = (n, x, y, z) => { const m = rcon(`mjtest bloc ${n} ${x} ${y} ${z}`).match(/^bloc (\S+)/m); return m ? m[1] : '?'; };
const entites = (n) => rcon(`mjtest entites ${n}`).trim();
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
/** Ce que le relevé ne voit pas : heure propre, barres de boss, vol, tableau, météo, bordure, objets au sol, perles, curseur. */
const infos = (n) => { const m = rcon(`mjtest infos ${n}`).match(/^infos (.*)$/m); return m ? m[1].trim() : '?'; };
/** Les objets que seuls les jeux ont pu donner : jamais en survie. */
const JEUX = ['minecraft:stone', 'minecraft:cow_spawn_egg', 'minecraft:nether_star', 'minecraft:paper', 'minecraft:chest',
  'minecraft:item_frame', 'minecraft:armor_stand', 'minecraft:writable_book', 'minecraft:ender_chest', 'minecraft:oak_planks',
  'minecraft:red_concrete', 'minecraft:magenta_concrete', 'minecraft:red_wool', 'minecraft:blue_wool', 'minecraft:wooden_sword',
  'minecraft:stone_sword', 'minecraft:tnt', 'minecraft:fire_charge', 'minecraft:ender_pearl', 'minecraft:egg',
  'minecraft:iron_ingot', 'minecraft:gold_ingot', 'minecraft:compass', 'minecraft:leather_helmet', 'minecraft:glass'];
const fuites = (n) => JEUX.filter((id) => has(n, id));

async function join (name) {
  const bot = L.createBot(name);
  await L.waitSpawn(bot, 60000);
  await sleep(1500);
  return bot;
}
async function quit (bot) { try { bot.quit(); } catch (e) { /* déjà parti */ } await sleep(1200); }
const SPOT = {};
async function settle (name, ms = 1500) {
  if (SPOT[name] === undefined) SPOT[name] = Object.keys(SPOT).length;
  const i = SPOT[name];
  const x = 301.5 + (i % 8) * 2; const z = 301.5 + Math.floor(i / 8) * 2;
  rcon(`effect clear ${name}`, `gamemode survival ${name}`, `execute in minecraft:overworld run tp ${name} ${x} 121 ${z} 0 0`);
  await sleep(ms);
}
let NETHER = 0;
/** Au Nether, sur la plateforme fermée du banc. */
async function auNether (name) {
  const x = 5.5 + (NETHER++ % 11) * 2;
  rcon(`effect clear ${name}`, `gamemode survival ${name}`, `execute in minecraft:the_nether run tp ${name} ${x} 101 6.5 90 0`);
  await sleep(2000);
}
async function depart (bot, wait = 8000) {
  const t = bot.inbox.length;
  bot.chat('/minijeux');
  const ok = await waitFor(() => dim(bot.username) === 'leqg:minijeux', wait, 250);
  if (!ok) console.log(`   (départ de ${bot.username} raté : ${bot.inbox.slice(t).join(' | ')})`);
  await sleep(500);
  return ok;
}
const SURVIE = /^minecraft:(overworld|the_nether)$/;
async function retour (bot) {
  bot.chat('/survie');
  const ok = await waitFor(() => SURVIE.test(dim(bot.username) || ''), 6000, 200);
  await sleep(800);
  return ok;
}
function stopServer () { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }); }
function kill9 () {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  for (const k of kids) spawnSync('kill', ['-9', k]);
  spawnSync('kill', ['-9', pid]);
  for (let i = 0; i < 100; i++) {
    if (![pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0)) return;
    spawnSync('sleep', ['0.2']);
  }
}
async function waitDead (ms = 60000) {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  const end = Date.now() + ms;
  while (Date.now() < end) {
    if (![pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0)) return true;
    await sleep(250);
  }
  return false;
}
function start (jar = JAR) {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, jar, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non redémarré'); }
}
function victoires (uuid) {
  rcon('leqg save');
  spawnSync('sleep', ['1.5']);
  const t = fs.readFileSync(path.join(DIR, 'plugins/LEQG/data.yml'), 'utf8');
  const m = t.match(new RegExp(`${uuid}'?: (\\d+)`));
  return m ? Number(m[1]) : 0;
}
const uuidOf = (name) => { const m = rcon(`data get entity ${name} UUID`).match(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/); if (!m) return null; const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const s = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`; };
/** Le fichier des progrès (et recettes gagnées) d'un joueur, après une sauvegarde, sans la version des données. */
async function progres (id) {
  rcon('save-all flush');
  await sleep(2500);
  const f = path.join(DIR, 'world/players/advancements', `${id}.json`);
  if (!fs.existsSync(f)) return {};
  const o = JSON.parse(fs.readFileSync(f, 'utf8'));
  delete o.DataVersion;
  return o;
}
const progresGagnes = (a, b) => Object.keys(b).filter((k) => JSON.stringify(a[k]) !== JSON.stringify(b[k]));

/**
 * Prépare des joueurs en survie (les « riches » au Nether, avec `mjtest remplir`), avec leur état « avant » : relevé,
 * copie NBT, infos, progrès.
 */
async function preparer (names, riches = []) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) {
    if (riches.includes(n)) await auNether(n); else await settle(n, 300);
  }
  for (const n of riches) rcon(`mjtest remplir ${n}`);
  for (const n of names) if (!riches.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`);
  await sleep(1500);
  const avant = {};
  for (const n of names) {
    UUIDS[n] = uuidOf(n);
    avant[n] = { etat: etat(n, `${n}-avant`), nbt: nbt(n, `${n}-avant`), infos: infos(n), dim: dim(n) };
  }
  for (const n of names) avant[n].adv = await progres(UUIDS[n]);
  return { bots, avant };
}
/** Tout ce qu'on vérifie sur un joueur revenu en survie. */
async function comparerSurvie (n, avant, label, marge = 1200, margeNbt = 600, attendu = { etat: [], nbt: [] }) {
  check(dim(n) === avant.dim, `${label} ${n} : dans son monde de survie (${avant.dim})`, String(dim(n)));
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge })
    .filter((l) => !attendu.etat.some((k) => l.startsWith(k + ' ')));
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), attendu.nbt, margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  const f = fuites(n);
  check(f.length === 0, `${label} ${n} : aucun objet des jeux en survie`, f.join(', '));
  const i = infos(n);
  check(i === avant.infos, `${label} ${n} : heure, barres de boss, vol, tableau, météo, bordure, sol, perles, curseur comme avant`, `${avant.infos} → ${i}`);
  const adv = await progres(UUIDS[n]);
  const g = progresGagnes(avant.adv, adv);
  check(g.length === 0, `${label} ${n} : aucun progrès ni recette de survie gagné (advancements identique)`, g.join(' | '));
  check(pendingDe([n]).length === 0, `${label} ${n} : plus aucun coffre en cours`);
  check(!new RegExp(`GravesX.*${n}|${n}.*\\bgrave`, 'i').test(logText()), `${label} ${n} : aucune tombe`);
}

// ════════════════════════════════════════════════════════════
//  Build Battle
// ════════════════════════════════════════════════════════════

const SOL_BB = 100;
/** Les réglages courts du Build Battle du banc, puis /leqg reload. */
function reglagesBB (extra = {}) {
  const f = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  let t = fs.readFileSync(f, 'utf8');
  const set = (k, v) => { t = t.replace(new RegExp(`(\\n    ${k}: ).*`), `$1${v}`); };
  set('construction-secondes', extra.construction || 60);
  set('vote-du-theme-secondes', 6);
  set('vote-secondes', 10);
  set('entites-max', 20);
  fs.writeFileSync(f, t);
  rcon('leqg reload');
}
async function lancerBB (bots) {
  for (const b of bots) { b.chat('/qg rejoindre buildbattle'); await sleep(300); }
  await sleep(1000);
  rcon('leqg minijeux lancer buildbattle');
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_buildbattle_/.test(dim(n) || '')), 20000, 400);
  return dim(names[0]);
}
const attendreMode = (names, m, ms = 30000) => waitFor(() => names.every((n) => mode(n) === m), ms, 400);
function parcelleDe (n) {
  const p = pos(n);
  const cx = Math.floor(p.x); const cz = Math.floor(p.z);
  return { cx, cz };
}
async function clicDroit (bot, slot) {
  bot.setQuickBarSlot(slot);
  await sleep(300);
  bot.activateItem();
  await sleep(150);
  bot.deactivateItem();
  await sleep(400);
}
async function tenir (bot, nom) {
  const it = bot.inventory.items().find((i) => i.name === nom);
  if (it) await bot.equip(it, 'hand');
  await sleep(300);
  return !!it;
}
async function poser (bot, x, y, z) {
  const ref = bot.blockAt(new Vec3(x, y, z));
  if (!ref) return false;
  try { await bot.lookAt(new Vec3(x + 0.5, y + 1, z + 0.5), true); await bot.placeBlock(ref, new Vec3(0, 1, 0)); } catch (e) { /* refus */ }
  await sleep(700);
  return true;
}
/** Le joueur vote pour chaque parcelle qui n'est pas la sienne avec la note donnée (case de la barre), jusqu'aux résultats. */
async function voter (bots, notes, ms = 150000) {
  const fin = Date.now() + ms;
  const deja = {};
  let tour = -1;
  while (Date.now() < fin) {
    const vivants = bots.filter((b) => b.entity);
    if (!vivants.length) break;
    const annonces = vivants[0].inbox.filter((m) => /Build Battle : parcelle \d+ sur \d+/.test(m)).length;
    if (vivants.some((b) => said(b, /Résultats du Build Battle/))) break;
    if (annonces > tour) {
      tour = annonces;
      await sleep(1200);
      for (const b of vivants) {
        if (deja[b.username] === tour || notes[b.username] === undefined) continue;
        deja[b.username] = tour;
        if (b.inventory.items().some((i) => i.name === 'red_concrete')) await clicDroit(b, notes[b.username]);
      }
    }
    await sleep(400);
  }
}
const Item = (bot) => require('prismarine-item')(bot.registry);
/** Une case de l'inventaire par le paquet du créatif (comme le vrai client : InventoryCreativeEvent). */
async function creatif (bot, slot, nom, n = 1) {
  const I = Item(bot);
  try { await bot.creative.setInventorySlot(slot, nom ? new I(bot.registry.itemsByName[nom].id, n) : null, 600); return true; } catch (e) { return false; }
}

const S = {};

S.N1 = async () => {
  reglagesBB({ construction: 180 });
  const names = ['Crea1', 'Crea2'];
  const { bots, avant } = await preparer(names, ['Crea1']);
  const [a, b] = bots;
  for (const x of bots) await depart(x);
  const arena = await lancerBB(bots);
  check(/^leqg:partie_buildbattle_/.test(arena || ''), 'N1 arène du Build Battle', arena);
  check(await attendreMode(names, 1, 30000), 'N1 construction en créatif');
  await sleep(1500);
  const p = parcelleDe('Crea1');
  // 1. par le paquet du créatif (comme le vrai client) : pierre, coffre, cadre, œuf de vache
  const okC = [];
  okC.push(await creatif(a, 36, 'stone', 64));
  okC.push(await creatif(a, 37, 'chest', 4));
  okC.push(await creatif(a, 38, 'item_frame', 3));
  okC.push(await creatif(a, 39, 'cow_spawn_egg', 2));
  okC.push(await creatif(a, 40, 'ender_chest', 1));
  await sleep(800);
  check(has('Crea1', 'minecraft:stone') && has('Crea1', 'minecraft:chest'), 'N1 objets pris dans l\'inventaire créatif (paquet du créatif)', okC.join(','));
  // 2. par RCON (des objets « tout faits » qu'un vrai client tire de l'inventaire créatif ou d'un clic molette)
  rcon('give Crea1 minecraft:shulker_box[container=[{slot:0,item:{id:"minecraft:diamond_block",count:64}},{slot:1,item:{id:"minecraft:netherite_ingot",count:64}}]]',
    'give Crea1 minecraft:chest[container=[{slot:0,item:{id:"minecraft:elytra",count:1}}],custom_name=\'"Coffre du créatif"\'] 1',
    'give Crea1 minecraft:armor_stand 2', 'give Crea1 minecraft:writable_book[writable_book_content={pages:["créatif"]}]',
    'give Crea1 minecraft:bundle[bundle_contents=[{id:"minecraft:diamond",count:16}]]', 'give Crea1 minecraft:nether_star 3');
  await sleep(800);
  // 3. un coffre posé sur la parcelle, rempli de pierre (Maj+clic)
  await tenir(a, 'chest');
  await poser(a, p.cx + 2, SOL_BB, p.cz + 2);
  check(blocAt('Crea1', p.cx + 2, SOL_BB + 1, p.cz + 2).startsWith('minecraft:chest'), 'N1 un coffre posé sur sa parcelle');
  let rempli = false;
  try {
    const w = await a.openContainer(a.blockAt(new Vec3(p.cx + 2, SOL_BB + 1, p.cz + 2)));
    const pierre = w.slots.findIndex((s, i) => i >= w.inventoryStart && s && s.name === 'stone');
    if (pierre >= 0) await a.clickWindow(pierre, 0, 1);
    await sleep(600);
    a.closeWindow(w);
    rempli = /Test passed/.test(rcon(`execute in ${arena} if items block ${p.cx + 2} ${SOL_BB + 1} ${p.cz + 2} container.* minecraft:stone`));
  } catch (e) { console.log(`   (coffre : ${e.message})`); }
  check(rempli, 'N1 le coffre posé est rempli de pierre');
  // 4. un coffre de l'Ender posé : il ne s'ouvre pas
  await tenir(a, 'ender_chest');
  await poser(a, p.cx - 2, SOL_BB, p.cz + 2);
  const ec = blocAt('Crea1', p.cx - 2, SOL_BB + 1, p.cz + 2);
  let ouvert = false;
  if (ec.startsWith('minecraft:ender_chest')) {
    const o = new Promise((resolve) => { a.once('windowOpen', () => resolve(true)); setTimeout(() => resolve(false), 2500); });
    try { await a.activateBlock(a.blockAt(new Vec3(p.cx - 2, SOL_BB + 1, p.cz + 2))); } catch (e) { /* */ }
    ouvert = await o;
    if (a.currentWindow) a.closeWindow(a.currentWindow);
  }
  check(ec.startsWith('minecraft:ender_chest') && !ouvert, 'N1 coffre de l\'Ender posé : il ne s\'ouvre pas', `${ec} ouvert=${ouvert}`);
  // 5. objets jetés : ils disparaissent
  try { const it = a.inventory.items().find((i) => i.name === 'nether_star'); if (it) await a.tossStack(it); } catch (e) { /* */ }
  try { const it = a.inventory.items().find((i) => i.name === 'armor_stand'); if (it) await a.toss(it.type, null, 1); } catch (e) { /* */ }
  await sleep(1000);
  check(!/\bitem=/.test(entites('Crea1')), 'N1 objets jetés : rien au sol dans l\'arène', entites('Crea1'));
  // 6. la grille d'artisanat 2×2 remplie par le paquet du créatif, et le bouclier… en main secondaire
  const g = [];
  for (const s of [1, 2, 3, 4]) g.push(await creatif(a, s, 'oak_planks', 16));
  await creatif(a, 45, 'shield', 1);
  await sleep(600);
  console.log(`   (grille d'artisanat par le créatif : ${g.join(',')})`);
  rcon('give Crea2 minecraft:stone 64');
  await creatif(b, 1, 'stone', 1);
  await creatif(b, 2, 'chest', 1);
  const infosJeu = infos('Crea1');
  check(/barres=1/.test(infosJeu) && /mode=CREATIVE/.test(infosJeu), 'N1 en jeu : barre de boss et créatif', infosJeu);
  check(/grille=[1-9]/.test(infosJeu), 'N1 la grille d\'artisanat 2×2 est remplie (côté serveur) au moment du /survie', infosJeu);
  // 7. /survie
  check(await retour(a), 'N1 /survie depuis la construction');
  await sleep(1500);
  await comparerSurvie('Crea1', avant.Crea1, 'N1');

  // Crea2 seul : la partie s'arrête (forfait), salon, puis /survie
  await waitFor(() => dim('Crea2') === 'leqg:minijeux', 20000, 500);
  check(dim('Crea2') === 'leqg:minijeux', 'N1 Crea2 au salon (forfait)');
  await retour(b);
  await comparerSurvie('Crea2', avant.Crea2, 'N1');
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'N1 arène supprimée', arenaDirs().join(', '));
  for (const x of bots) await quit(x);
};

S.N2 = async () => {
  reglagesBB({ construction: 40 });
  const names = ['Ph1', 'Ph2', 'Ph3', 'Ph4', 'Ph5'];
  const { bots, avant } = await preparer(names, ['Ph1', 'Ph2', 'Ph3']);
  for (const x of bots) await depart(x);
  await lancerBB(bots);
  const [p1, p2, p3, p4, p5] = bots;
  const reco = async (bot, label) => {
    const n = bot.username;
    await quit(bot);
    check(pendingDe([n]).length === 1, `${label} ${n} déconnecté : son coffre attend sur le disque`);
    await sleep(2500);
    const again = await join(n);
    await sleep(2000);
    check(await saidSoon(again, /Te revoilà en survie/, 0, 3000), `${label} ${n} : « Te revoilà en survie… »`, again.inbox.slice(-3).join(' | '));
    await comparerSurvie(n, avant[n], label, 6000, 6000);
    return again;
  };
  // thème
  check(await waitFor(() => names.every((n) => has(n, 'minecraft:paper')), 20000, 400), 'N2 vote du thème');
  await clicDroit(p1, 2);
  const r1 = await reco(p1, 'N2-theme');
  // construction (pierre et œufs en main, grille d'artisanat remplie)
  check(await attendreMode(['Ph2', 'Ph3', 'Ph4', 'Ph5'], 1, 20000), 'N2 construction en créatif');
  rcon('give Ph2 minecraft:stone 64', 'give Ph2 minecraft:cow_spawn_egg 3');
  for (const s of [1, 2]) await creatif(p2, s, 'oak_planks', 8);
  await sleep(800);
  const r2 = await reco(p2, 'N2-construction');
  // vote
  check(await attendreMode(['Ph3', 'Ph4', 'Ph5'], 2, 60000), 'N2 vote (aventure)');
  await sleep(1500);
  check(/vol=true/.test(infos('Ph3')), 'N2 au vote : il vole', infos('Ph3'));
  const r3 = await reco(p3, 'N2-vote');
  // résultats
  const vot = voter([p4, p5], { Ph4: 5, Ph5: 2 });
  check(await waitFor(() => [p4, p5].some((b) => said(b, /Résultats du Build Battle/)), 120000, 500), 'N2 résultats');
  await vot;
  await sleep(1000);
  const r4 = await reco(p4, 'N2-resultats');
  await waitFor(() => dim('Ph5') === 'leqg:minijeux', 30000, 500);
  check(dim('Ph5') === 'leqg:minijeux', 'N2 Ph5 au salon à la fin');
  await retour(p5);
  await comparerSurvie('Ph5', avant.Ph5, 'N2-fin', 6000, 6000);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'N2 arène supprimée');
  check(!/n'est pas aux mini-jeux avec son coffre|n'est plus dans l'arène|différences? après la remise/.test(logText()), 'N2 console sans anomalie de coffre');
  for (const x of [r1, r2, r3, r4, p5]) await quit(x);
};

S.N3 = async () => {
  reglagesBB({ construction: 20 });
  const names = ['Res1', 'Res2'];
  const { bots, avant } = await preparer(names);
  const [a, b] = bots;
  const u1 = UUIDS.Res1; const u2 = UUIDS.Res2;
  const v1 = victoires(u1); const v2 = victoires(u2);
  for (const x of bots) await depart(x);
  await lancerBB(bots);
  check(await attendreMode(names, 1, 30000), 'N3 construction');
  check(await attendreMode(names, 2, 90000), 'N3 vote');
  const tv = b.inbox.length;
  // Res2 note Res1 « Légendaire » (case 6 = 6 points), Res1 note Res2 « Bof » (case 1 = 1 point) : Res1 gagne
  await voter(bots, { Res1: 1, Res2: 6 });
  check(await saidSoon(b, /1re Res1 — 6 points/, tv, 20000), 'N3 résultats : Res1 1er', b.inbox.slice(tv).join(' | ').slice(0, 300));
  // le gagnant part pendant l'écran des résultats
  const tr = b.inbox.length;
  await retour(a);
  await sleep(1500);
  check(!said(b, /tous les autres sont partis/, tr), 'N3 Res1 parti pendant les résultats : pas de « tous les autres sont partis »', b.inbox.slice(tr).join(' | '));
  check(!said(b, /Build Battle : Res2 gagne/, tr), 'N3 Res2 ne gagne pas par forfait', b.inbox.slice(tr).join(' | '));
  await waitFor(() => dim('Res2') === 'leqg:minijeux', 30000, 500);
  check(said(b, /Build Battle : Res1 gagne/, tr), 'N3 « Build Battle : Res1 gagne ! » à la fin', b.inbox.slice(tr).join(' | '));
  check(victoires(u2) === v2, 'N3 pas de victoire pour Res2', `${v2} → ${victoires(u2)}`);
  check(victoires(u1) === v1 + 1, 'N3 la victoire de Res1 comptée', `${v1} → ${victoires(u1)}`);
  await retour(b);
  for (const n of names) await comparerSurvie(n, avant[n], 'N3', 3000, 3000);
  for (const x of bots) await quit(x);
};

S.N4 = async () => {
  reglagesBB({ construction: 45 });
  const names = ['Duel1', 'Duel2', 'Duel3', 'Duel4', 'Duel5'];
  const { bots, avant } = await preparer(names, ['Duel1']);
  const [d1, d2, d3, d4, d5] = bots;
  for (const x of bots) await depart(x);
  // partie 1 : Duel1, Duel2, Duel3
  await lancerBB([d1, d2, d3]);
  check(await attendreMode(['Duel1', 'Duel2', 'Duel3'], 1, 30000), 'N4 partie 1 : construction');
  rcon('give Duel1 minecraft:stone 32');
  await sleep(500);
  d1.chat('/qg quitter');
  check(await waitFor(() => dim('Duel1') === 'leqg:minijeux', 8000, 300), 'N4 Duel1 quitte la partie 1 (salon)');
  await sleep(1000);
  check(mode('Duel1') === 2 && !has('Duel1', 'minecraft:stone'), 'N4 au salon : aventure, plus rien du créatif');
  // partie 2 : Duel1, Duel4, Duel5 ; Duel1 rentre pendant le vote du thème
  await lancerBB([d1, d4, d5]);
  check(await waitFor(() => has('Duel1', 'minecraft:paper'), 20000, 400), 'N4 partie 2 : vote du thème');
  await retour(d1);
  await comparerSurvie('Duel1', avant.Duel1, 'N4-retour', 3000, 3000);
  // les deux parties continuent : la 1re va au vote, la 2e en construction (créatif) ; Duel1 reste intact
  check(await attendreMode(['Duel4', 'Duel5'], 1, 20000), 'N4 partie 2 : construction (sans Duel1)');
  await sleep(3000);
  check(mode('Duel1') === 0 && SURVIE.test(dim('Duel1') || ''), 'N4 Duel1 reste en survie pendant la construction de la partie 2', `${mode('Duel1')} ${dim('Duel1')}`);
  check(await attendreMode(['Duel2', 'Duel3'], 2, 60000), 'N4 partie 1 : vote');
  await sleep(2000);
  await comparerSurvie('Duel1', avant.Duel1, 'N4-pendant', 4000, 4000);
  // /survie tapé cinq fois d'affilée en pleine construction (Duel4)
  const t4 = d4.inbox.length;
  for (let k = 0; k < 5; k++) d4.chat('/survie');
  await waitFor(() => SURVIE.test(dim('Duel4') || ''), 8000, 200);
  await sleep(3000);
  check(SURVIE.test(dim('Duel4') || ''), 'N4 /survie ×5 : en survie', d4.inbox.slice(t4).join(' | '));
  await comparerSurvie('Duel4', avant.Duel4, 'N4-x5', 4000, 4000);
  // /minijeux et /survie mêlés : il finit dans un état cohérent
  for (let k = 0; k < 3; k++) { d4.chat('/minijeux'); d4.chat('/survie'); }
  await sleep(9000);
  if (dim('Duel4') === 'leqg:minijeux') await retour(d4);
  await sleep(1500);
  await comparerSurvie('Duel4', avant.Duel4, 'N4-mele', 4000, 4000);
  // fin des deux parties
  await waitFor(() => ['Duel2', 'Duel3', 'Duel5'].every((n) => dim(n) === 'leqg:minijeux'), 150000, 1000);
  for (const x of [d2, d3, d5]) await retour(x);
  for (const n of ['Duel2', 'Duel3', 'Duel5']) await comparerSurvie(n, avant[n], 'N4-fin', 8000, 8000);
  await comparerSurvie('Duel1', avant.Duel1, 'N4-fin', 8000, 8000);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'N4 arènes supprimées', arenaDirs().join(', '));
  check(!/n'est pas aux mini-jeux avec son coffre|différences? après la remise/.test(logText()), 'N4 console sans anomalie de coffre');
  for (const x of bots) await quit(x);
};

S.N5 = async () => {
  reglagesBB({ construction: 90 });
  const names = ['Redem1', 'Redem2'];
  const { bots, avant } = await preparer(names, names);
  const [a, b] = bots;
  for (const x of bots) await depart(x);
  await lancerBB(bots);
  check(await attendreMode(names, 1, 30000), 'N5 construction');
  rcon('give Redem1 minecraft:stone 64', 'give Redem2 minecraft:chest[container=[{slot:0,item:{id:"minecraft:diamond",count:64}}]] 2');
  for (const s of [1, 2, 3]) await creatif(a, s, 'oak_planks', 4);
  await creatif(b, 4, 'stone', 7);
  await sleep(800);
  rcon('leqg redemarrer 5s Banc du sceptique');
  check(await waitDead(60000), 'N5 leqg redemarrer 5s : serveur arrêté');
  check(/2 joueurs ramenés des mini-jeux en survie avec leurs affaires avant l'arrêt/.test(logText()), 'N5 tous ramenés en survie avant l\'arrêt');
  check(pending().length === 0, 'N5 plus aucun coffre en cours après l\'arrêt', pending().join(', '));
  check(arenaDirs().length === 0, 'N5 arène supprimée à l\'arrêt', arenaDirs().join(', '));
  start();
  const again = [];
  for (const n of names) again.push(await join(n));
  for (const n of names) await comparerSurvie(n, avant[n], 'N5', 3000, 3000);
  for (const x of again) await quit(x);
};

S.N6 = async () => {
  reglagesBB({ construction: 40 });
  const names = ['Brut1', 'Brut2'];
  let { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  await lancerBB(bots);
  check(await attendreMode(names, 1, 30000), 'N6 construction');
  rcon('give Brut1 minecraft:stone 64', 'give Brut1 minecraft:crafting_table', 'give Brut2 minecraft:diamond_block 9');
  await creatif(bots[0], 1, 'oak_planks', 4);
  await sleep(800);
  rcon('save-all flush');
  await sleep(2500);
  kill9();
  check(arenaDirs().length >= 1, 'N6 kill -9 en construction : l\'arène est restée');
  await sleep(1500);
  start();
  check(arenaDirs().length === 0, 'N6 au redémarrage, l\'arène restée est supprimée');
  bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await comparerSurvie(n, avant[n], 'N6-construction', 3000, 3000);
  // pendant le vote
  for (const x of bots) await depart(x);
  await lancerBB(bots);
  check(await attendreMode(names, 2, 90000), 'N6 vote');
  await sleep(1500);
  rcon('save-all flush');
  await sleep(2500);
  kill9();
  await sleep(1500);
  start();
  const again = [];
  for (const n of names) again.push(await join(n));
  for (const n of names) {
    await comparerSurvie(n, avant[n], 'N6-vote', 6000, 6000);
    check(!/vol=true/.test(infos(n)), `N6-vote ${n} : ne vole plus`, infos(n));
  }
  for (const x of again) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  BedWars
// ════════════════════════════════════════════════════════════

const SOL_BW = 64;
const BASE = {
  Rouge: { sp: [0.5, 42.5], forge: [-3.5, 45.5], marchand: [6.5, 41.5] },
  Bleue: { sp: [0.5, -41.5], forge: [4.5, -44.5], marchand: [-5.5, -40.5] }
};
const enJeuBW = (names, ms = 20000) => waitFor(() => names.every((n) => has(n, 'minecraft:wooden_sword')), ms, 400);
async function boutique (bot, arena, base) {
  const [x, z] = BASE[base].marchand;
  const dx = base === 'Rouge' ? -2 : 2;
  rcon(`execute in ${arena} run tp ${bot.username} ${x + dx} ${SOL_BW + 1} ${z} ${dx > 0 ? 90 : -90} 10`);
  await sleep(1500);
  const near = () => Object.values(bot.entities).find((e) => e.name === 'villager' && e.position.distanceTo(new Vec3(x, SOL_BW + 1, z)) < 1.5);
  await waitFor(() => !!near(), 4000, 200);
  const v = near();
  if (!v) return null;
  for (let essai = 0; essai < 3 && !bot.currentWindow; essai++) {
    const open = new Promise((resolve) => { bot.once('windowOpen', resolve); setTimeout(() => resolve(null), 2500); });
    try { await bot.lookAt(v.position.offset(0, 1.6, 0), true); await bot.activateEntityAt(v, v.position.offset(0, 1, 0)); } catch (e) { /* */ }
    await open;
  }
  return bot.currentWindow;
}
async function cliquer (bot, slot) {
  try { await bot.clickWindow(slot, 0, 0); } catch (e) { /* annulé par le serveur : normal */ }
  await sleep(700);
}
function equipesDeDeux (on) {
  const f = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const t = fs.readFileSync(f, 'utf8');
  fs.writeFileSync(f, on ? t.replace(/joueurs-par-equipe: 1/, 'joueurs-par-equipe: 2') : t.replace(/joueurs-par-equipe: 2/, 'joueurs-par-equipe: 1'));
  rcon('leqg reload');
}

S.W4 = async () => {
  equipesDeDeux(true);
  const names = ['Bw1', 'Bw2', 'Bw3', 'Bw4'];
  let bots; let avant;
  try {
    ({ bots, avant } = await preparer(names, ['Bw1', 'Bw2']));
    const [b1, b2, b3, b4] = bots;
    for (const x of bots) await depart(x);
    for (const x of bots) { x.chat('/qg rejoindre bedwars'); await sleep(500); }
    await sleep(800);
    rcon('leqg minijeux lancer bedwars 42');
    await waitFor(() => names.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 400);
    const arena = dim('Bw1');
    check(await enJeuBW(names), 'W4 quatre joueurs en jeu (Rouge : Bw1, Bw3 ; Bleue : Bw2, Bw4)');
    // Bw1 (Rouge) achète de tout
    rcon('give Bw1 minecraft:iron_ingot 64', 'give Bw1 minecraft:gold_ingot 16', 'give Bw1 minecraft:emerald 16');
    await sleep(500);
    const w = await boutique(b1, arena, 'Rouge');
    check(!!w, 'W4 boutique ouverte');
    await cliquer(b1, 19); // laine
    await cliquer(b1, 7); // Utilitaires
    for (const s of [20, 21, 22, 23]) await cliquer(b1, s); // TNT, boule de feu, perle, œuf-pont
    const achats = ['minecraft:red_wool', 'minecraft:tnt', 'minecraft:fire_charge', 'minecraft:ender_pearl', 'minecraft:egg'].filter((id) => has('Bw1', id));
    check(achats.length === 5, 'W4 achats : laine, TNT, boule de feu, perle, œuf-pont', achats.join(', '));
    if (b1.currentWindow) b1.closeWindow(b1.currentWindow);
    await sleep(600);
    // la perle prise au curseur (clic dans son inventaire), puis /survie
    const perle = b1.inventory.slots.findIndex((s) => s && s.name === 'ender_pearl');
    try { await b1.clickWindow(perle, 0, 0); } catch (e) { /* */ }
    await sleep(600);
    check(/curseur=ENDER_PEARL/.test(infos('Bw1')), 'W4 Bw1 tient la perle au curseur', infos('Bw1'));
    check(await retour(b1), 'W4 Bw1 /survie avec la perle au curseur');
    await sleep(1000);
    await comparerSurvie('Bw1', avant.Bw1, 'W4', 3000, 3000);
    // Bw2 (Bleue) : une perle en vol, puis il se déconnecte ; il revient pendant que la partie continue
    rcon(`execute in ${arena} run tp Bw2 ${BASE.Bleue.sp[0]} ${SOL_BW + 1} ${BASE.Bleue.sp[1]} 0 0`);
    await sleep(800);
    rcon('mjtest perle Bw2');
    await sleep(150);
    await quit(b2);
    await sleep(3000);
    check(arenaDirs().length >= 1, 'W4 la partie continue (Bw3 contre Bw4)');
    const b2b = await join('Bw2');
    await sleep(4000);
    check(!said(b2b, /Téléportation refusée/), 'W4 Bw2 reconnecté : sa perle ne l\'a pas ramené (ni tenté de le ramener) à l\'arène', b2b.inbox.join(' | '));
    check(!/Téléportation de Bw2 refusée/.test(logText()), 'W4 aucune téléportation de Bw2 refusée dans la console');
    await comparerSurvie('Bw2', avant.Bw2, 'W4', 3000, 3000);
    // Bw3 (Rouge) : une TNT posée, puis /survie aussitôt
    rcon(`execute in ${arena} run tp Bw3 -2.5 ${SOL_BW + 1} 33.5 0 40`, 'give Bw3 minecraft:tnt 1');
    await sleep(1200);
    await tenir(b3, 'tnt');
    try { await b3.placeBlock(b3.blockAt(new Vec3(0, SOL_BW, 35)), new Vec3(0, 1, 0)); } catch (e) { /* */ }
    await sleep(150);
    await retour(b3);
    await sleep(3500);
    await comparerSurvie('Bw3', avant.Bw3, 'W4', 3000, 3000);
    // Bw4 (Bleue, seul en jeu) : une boule de feu lancée, puis /survie
    rcon('give Bw4 minecraft:fire_charge 2');
    await sleep(500);
    await tenir(b4, 'fire_charge');
    await b4.look(0, -0.1, true);
    b4.activateItem();
    await sleep(100);
    b4.deactivateItem();
    await retour(b4);
    await sleep(3000);
    await comparerSurvie('Bw4', avant.Bw4, 'W4', 3000, 3000);
    await waitFor(() => arenaDirs().length === 0, 20000, 500);
    check(arenaDirs().length === 0, 'W4 arène supprimée', arenaDirs().join(', '));
    bots[1] = b2b;
  } finally {
    equipesDeDeux(false);
    for (const x of bots || []) await quit(x);
  }
};

S.W5 = async () => {
  const names = ['Mo1', 'Mo2', 'Mo3'];
  let { bots, avant } = await preparer(names, ['Mo1', 'Mo3']);
  let [m1, m2, m3] = bots;
  // /survie pendant le compte à rebours
  for (const x of [m1, m2]) await depart(x);
  for (const x of [m1, m2]) { x.chat('/qg rejoindre bedwars'); await sleep(500); }
  rcon('leqg minijeux lancer bedwars 42');
  await waitFor(() => ['Mo1', 'Mo2'].every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 300);
  check(!has('Mo1', 'minecraft:wooden_sword'), 'W5 compte à rebours (pas encore d\'épée)');
  await retour(m1);
  await comparerSurvie('Mo1', avant.Mo1, 'W5-rebours', 3000, 3000);
  await waitFor(() => dim('Mo2') === 'leqg:minijeux', 20000, 500);
  check(dim('Mo2') === 'leqg:minijeux', 'W5 Mo2 de retour au salon (partie annulée ou gagnée)');
  // Mo3 tombe dans le vide avec son lit (spectateur), se déconnecte pendant l'attente, revient
  await depart(m3);
  for (const x of [m2, m3]) { x.chat('/qg rejoindre bedwars'); await sleep(500); }
  rcon('leqg minijeux lancer bedwars 42');
  await waitFor(() => ['Mo2', 'Mo3'].every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 300);
  let arena = dim('Mo3');
  check(await enJeuBW(['Mo2', 'Mo3']), 'W5 partie 2 en jeu');
  rcon(`execute in ${arena} run tp Mo3 0.5 30 0.5`);
  check(await waitFor(() => mode('Mo3') === 3, 6000, 200), 'W5 Mo3 dans le vide avec son lit : spectateur en attente');
  await quit(m3);
  await sleep(6000); // la réapparition aurait eu lieu
  m3 = await join('Mo3');
  await sleep(2000);
  await comparerSurvie('Mo3', avant.Mo3, 'W5-spectateur', 3000, 3000);
  check(!/vol=true/.test(infos('Mo3')), 'W5 Mo3 ne vole pas en survie', infos('Mo3'));
  await waitFor(() => dim('Mo2') === 'leqg:minijeux', 20000, 500);
  // Mo1 tombe dans le vide, puis /survie en spectateur ; Mo2 reste
  await depart(m1);
  for (const x of [m1, m2]) { x.chat('/qg rejoindre bedwars'); await sleep(500); }
  rcon('leqg minijeux lancer bedwars 42');
  await waitFor(() => ['Mo1', 'Mo2'].every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 300);
  arena = dim('Mo1');
  check(await enJeuBW(['Mo1', 'Mo2']), 'W5 partie 3 en jeu');
  rcon(`execute in ${arena} run tp Mo1 0.5 30 0.5`);
  check(await waitFor(() => mode('Mo1') === 3, 6000, 200), 'W5 Mo1 spectateur en attente');
  await retour(m1);
  await comparerSurvie('Mo1', avant.Mo1, 'W5-spectateur-survie', 3000, 3000);
  await waitFor(() => dim('Mo2') === 'leqg:minijeux', 20000, 500);
  // kill -9 en pleine partie (après save-all), joueurs connectés
  await depart(m1);
  for (const x of [m1, m2]) { x.chat('/qg rejoindre bedwars'); await sleep(500); }
  rcon('leqg minijeux lancer bedwars 42');
  await waitFor(() => ['Mo1', 'Mo2'].every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 300);
  check(await enJeuBW(['Mo1', 'Mo2']), 'W5 partie 4 en jeu');
  rcon('give Mo1 minecraft:red_wool 16', 'give Mo1 minecraft:ender_pearl 2');
  rcon('mjtest perle Mo1');
  await sleep(300);
  rcon('save-all flush');
  await sleep(2500);
  kill9();
  await sleep(1500);
  start();
  check(arenaDirs().length === 0, 'W5 kill -9 : au redémarrage, l\'arène restée est supprimée');
  bots = [];
  for (const n of ['Mo1', 'Mo2']) bots.push(await join(n));
  await sleep(3000);
  await comparerSurvie('Mo1', avant.Mo1, 'W5-kill9', 6000, 6000);
  await comparerSurvie('Mo2', avant.Mo2, 'W5-kill9', 12000, 12000);
  for (const x of [...bots, m3]) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  Mise à jour 2.2.1 → 2.3.0
// ════════════════════════════════════════════════════════════

S.MAJ = async () => {
  const v = rcon('version LEQG');
  check(/2\.2\.1/.test(v), 'MAJ le serveur tourne en 2.2.1', v.trim().split('\n').pop());
  const { bots, avant } = await preparer(['Ancien'], ['Ancien']);
  await quit(bots[0]);
  stopServer();
  const avantLog = fs.existsSync(path.join(DIR, 'server.log')) ? fs.readFileSync(path.join(DIR, 'server.log'), 'utf8').length : 0;
  start(JAR); // remplace plugins/LEQG.jar par la 2.3.0
  await sleep(2000);
  const log = logText();
  const lignes = log.split('\n').filter((l) => /\[LEQG\]|GravesX.*keep|minijeux\.yml/.test(l));
  console.log('   ─── lignes LEQG de la console au premier démarrage en 2.3.0 ───');
  for (const l of lignes) console.log('   ' + l);
  console.log('   ─────────────────────────────────────────────────────────────');
  check(/minijeux\.yml.*(mis à jour|remplacé)/.test(log), 'MAJ console : minijeux.yml mis à jour', lignes.filter((l) => /minijeux\.yml/.test(l)).join(' | '));
  check(/LEQG 2\.3\.0 prêt/.test(log), 'MAJ console : « LEQG 2.3.0 prêt »');
  await sleep(60000); // le TPS du démarrage
  const diag = rcon('leqg diag');
  // seul avertissement permis : le plugin de test du banc (MiniJeuxTest), absent chez le propriétaire
  const alertes = diag.split('\n').filter((l) => /⚠|✘/.test(l) && !/Crochets de test des passages/.test(l));
  check(alertes.length === 0, 'MAJ leqg diag : aucune alerte (hors plugin de test du banc)', alertes.join(' | '));
  const a = await join('Ancien');
  await sleep(1500);
  // attendus : la déconnexion pour la mise à jour (LEAVE_GAME + 1) et la couleur de la barre de repérage (2.3.0)
  await comparerSurvie('Ancien', avant.Ancien, 'MAJ-connexion', 200000, 200000,
    { etat: ['LEAVE_GAME'], nbt: ['locator_bar_icon'] });
  const apres = { ...avant.Ancien, etat: etat('Ancien', 'MAJ-base'), nbt: nbt('Ancien', 'MAJ-base'), infos: infos('Ancien'),
    adv: await progres(UUIDS.Ancien) };
  // une partie de chaque jeu (entraînement seul)
  reglagesBB({ construction: 60 }); // 60 s : le minimum de construction-secondes
  rcon('leqg reload');
  await depart(a);
  a.chat('/qg rejoindre buildbattle');
  await sleep(1000);
  rcon('leqg minijeux lancer buildbattle');
  check(await attendreMode(['Ancien'], 1, 40000), 'MAJ Build Battle : construction');
  rcon('give Ancien minecraft:stone 8');
  check(await attendreMode(['Ancien'], 2, 100000), 'MAJ Build Battle : vote');
  await sleep(1500);
  await clicDroit(a, 5);
  await waitFor(() => dim('Ancien') === 'leqg:minijeux', 40000, 500);
  check(dim('Ancien') === 'leqg:minijeux', 'MAJ Build Battle fini : salon');
  a.chat('/qg rejoindre bedwars');
  await sleep(1000);
  rcon('leqg minijeux lancer bedwars 42');
  check(await enJeuBW(['Ancien']), 'MAJ BedWars : entraînement');
  rcon('give Ancien minecraft:iron_ingot 10');
  await sleep(1500);
  a.chat('/qg quitter');
  await waitFor(() => dim('Ancien') === 'leqg:minijeux', 10000, 300);
  await retour(a);
  // après une partie de chaque jeu : identique à la survie de la 2.3.0 au retour de la mise à jour
  await comparerSurvie('Ancien', apres, 'MAJ-jeux', 200000, 200000);
  void avantLog;
  await quit(a);
};

process.on('unhandledRejection', (e) => console.log('   (promesse rejetée : ' + (e && e.message) + ')'));

(async () => {
  rcon('time set day', 'weather clear', 'difficulty normal', 'gamerule spawn_monsters false', 'gamerule advance_time false',
    'execute in minecraft:overworld run kill @e[type=!minecraft:player,type=!minecraft:item]',
    'execute in minecraft:overworld run forceload add 296 296 324 324', 'execute in minecraft:the_nether run forceload add 0 0 31 15');
  await sleep(3000);
  rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
    'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air',
    'execute in minecraft:the_nether run fill 3 99 3 29 106 9 minecraft:glass hollow',
    'execute in minecraft:the_nether run fill 4 100 4 28 100 8 minecraft:obsidian',
    'execute in minecraft:the_nether run kill @e[type=!minecraft:player,x=16,y=100,z=6,distance=..40]');
  const list = WANT.includes('tout') ? Object.keys(S).filter((k) => k !== 'MAJ') : WANT;
  for (const k of list) {
    console.log(`\n═════ ${k} ═════`);
    try { await S[k](); } catch (e) { check(false, `${k} : exception`, e.stack); }
  }
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
