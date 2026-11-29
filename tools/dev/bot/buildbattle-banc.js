// Banc du Build Battle (2.3.0), sur la fondation des mini-jeux (voir minijeux-banc.js) :
//   BB1 partie à trois bots : file, arène « le QG dans les nuages », vote du thème (papiers), construction en créatif
//       (pose et casse sur sa parcelle ; dehors refusé ; on ne sort pas de sa zone ; objets interdits refusés par
//       l'inventaire créatif ; œuf d'animal = statue sans IA, œuf de monstre refusé ; l'eau ne déborde pas ; rien ne
//       tombe au sol ; « Ma parcelle » dans la barre), vote (six blocs, pas sur sa propre parcelle, fin plus tôt quand
//       tout le monde a voté), résultats (points exacts, podium, titres), bilans, retour au salon sans un seul objet du
//       créatif, arène supprimée, victoire comptée ; en survie : état identique (copie NBT et relevé), rien du créatif
//   BB2 entraînement seul (lancé par l'admin) : on note sa propre construction, « Entraînement terminé. », bilan
//   BB3 abandons en pleine construction (en créatif, objets en main) : /survie puis une déconnexion ; le dernier gagne
//       par forfait ; la survie de chacun est identique, sans aucun objet du créatif ; reconnexion
//   BB4 réglages changés à chaud (2 créatures au plus) et égalité : deux joueurs se donnent la même note
//   BB5 kill -9 en pleine construction (objets du créatif dans l'inventaire) : au redémarrage, l'arène est supprimée,
//       la survie est rendue à la connexion, aucun progrès ni recette gagné, rien du créatif
// Usage : node buildbattle-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <BB1 BB2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrages).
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
const OUT = path.join(DIR, 'banc-buildbattle');
fs.mkdirSync(OUT, { recursive: true });

const SOL = 100;
const MARGE = 2;
const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const pending = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
/** Les coffres encore en cours de ces joueurs (le vrai client du banc peut avoir le sien, s'il est resté aux mini-jeux). */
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
const hasItem = (n, id) => /Test passed/.test(rcon(`execute if data entity ${n} Inventory[{id:"${id}"}]`));
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
const blocAt = (n, x, y, z) => { const m = rcon(`mjtest bloc ${n} ${x} ${y} ${z}`).match(/^bloc (\S+)/m); return m ? m[1] : '?'; };
const entites = (n) => rcon(`mjtest entites ${n}`).trim();
/** Les objets que seul le créatif du Build Battle peut avoir donnés : jamais en survie, jamais au salon. */
const CREATIF = ['minecraft:stone', 'minecraft:cow_spawn_egg', 'minecraft:zombie_spawn_egg', 'minecraft:nether_star',
  'minecraft:tnt', 'minecraft:red_concrete', 'minecraft:magenta_concrete', 'minecraft:paper', 'minecraft:oak_planks'];
const sansCreatif = (n) => CREATIF.filter((id) => hasItem(n, id));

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
async function depart (bot, wait = 8000) {
  const t = bot.inbox.length;
  bot.chat('/minijeux');
  const ok = await waitFor(() => dim(bot.username) === 'leqg:minijeux', wait, 250);
  if (!ok) console.log(`   (départ de ${bot.username} raté : ${bot.inbox.slice(t).join(' | ')})`);
  await sleep(500);
  return ok;
}
async function retour (bot) {
  bot.chat('/survie');
  const ok = await waitFor(() => dim(bot.username) === 'minecraft:overworld', 6000, 200);
  await sleep(800);
  return ok;
}
/** Lance le Build Battle avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots) {
  for (const b of bots) { b.chat('/qg rejoindre buildbattle'); await sleep(300); }
  await sleep(1000);
  rcon('leqg minijeux lancer buildbattle');
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_buildbattle_/.test(dim(n) || '')), 20000, 400);
  return dim(names[0]);
}
/** La parcelle d'un joueur, d'après son point d'arrivée (le milieu de sa parcelle). */
function parcelleDe (n) {
  const p = pos(n);
  const cx = Math.floor(p.x); const cz = Math.floor(p.z);
  return { cx, cz, minX: cx - 11, maxX: cx + 11, minZ: cz - 11, maxZ: cz + 11 };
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
function start () {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, JAR, '--prod'], { encoding: 'utf8', env: process.env });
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

/** Prépare des joueurs en survie, avec leur état « avant » (copie NBT et relevé). */
async function preparer (names, riche = []) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 300);
  for (const n of riche) rcon(`mjtest remplir ${n}`);
  for (const n of names) if (!riche.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`);
  await sleep(1500);
  const avant = {};
  for (const n of names) {
    UUIDS[n] = uuidOf(n);
    avant[n] = { etat: etat(n, `${n}-avant`), nbt: nbt(n, `${n}-avant`) };
  }
  return { bots, avant };
}
function comparerSurvie (n, avant, label, marge = 1200, margeNbt = 600) {
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), [], margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  const c = sansCreatif(n);
  check(c.length === 0, `${label} ${n} : aucun objet du créatif en survie`, c.join(', '));
  check(mode(n) === 0, `${label} ${n} : en survie (pas en créatif)`, String(mode(n)));
}

/** Les réglages du Build Battle du banc (courts), puis /leqg reload. */
function reglagesDuBanc (extra = {}) {
  const f = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  let t = fs.readFileSync(f, 'utf8');
  const set = (k, v) => { t = t.replace(new RegExp(`(\\n    ${k}: ).*`), `$1${v}`); };
  set('construction-secondes', 60);
  set('vote-du-theme-secondes', 6);
  set('vote-secondes', 10);
  set('entites-max', extra.entites || 20);
  fs.writeFileSync(f, t);
  rcon('leqg reload');
}

async function attendreMode (names, m, ms = 30000) {
  return waitFor(() => names.every((n) => mode(n) === m), ms, 400);
}
/** Le bot tient l'objet de cette case de sa barre et fait un clic droit en l'air. */
async function clicDroit (bot, slot) {
  bot.setQuickBarSlot(slot);
  await sleep(300);
  bot.activateItem();
  await sleep(150);
  bot.deactivateItem();
  await sleep(400);
}
/** Pose le bloc tenu sur le dessus de (x, y, z) ; vrai si le serveur l'a gardé. */
async function poser (bot, x, y, z) {
  const ref = bot.blockAt(new Vec3(x, y, z));
  if (!ref) return false;
  try { await bot.lookAt(new Vec3(x + 0.5, y + 1, z + 0.5), true); await bot.placeBlock(ref, new Vec3(0, 1, 0)); } catch (e) { /* refus */ }
  await sleep(700);
  return true;
}
async function tenir (bot, nom) {
  const it = bot.inventory.items().find((i) => i.name === nom);
  if (it) await bot.equip(it, 'hand');
  await sleep(300);
  return !!it;
}

/**
 * Pendant le vote : chaque bot donne sa note (case de la barre, 1 = Bof … 6 = Légendaire) à chaque parcelle qui n'est
 * pas la sienne ; jusqu'aux résultats. Le nombre de parcelles où chacun a vu ses blocs de vote, et celles sans.
 */
async function voter (bots, notes, ms = 120000) {
  const fin = Date.now() + ms;
  const vus = {};
  const sans = {};
  const deja = {};
  for (const b of bots) { vus[b.username] = 0; sans[b.username] = 0; deja[b.username] = -1; }
  let tour = -1;
  while (Date.now() < fin) {
    const annonces = bots[0].inbox.filter((m) => /Build Battle : parcelle \d+ sur \d+/.test(m)).length;
    if (bots.some((b) => said(b, /Résultats du Build Battle/))) break;
    if (annonces > tour) {
      tour = annonces;
      await sleep(1200);
      for (const b of bots) {
        if (deja[b.username] === tour) continue;
        deja[b.username] = tour;
        const items = b.inventory.items().map((i) => i.name);
        if (items.includes('red_concrete')) {
          vus[b.username]++;
          await clicDroit(b, notes[b.username]);
        } else {
          sans[b.username]++;
        }
      }
    }
    await sleep(400);
  }
  return { vus, sans };
}

const S = {};

S.BB1 = async () => {
  reglagesDuBanc();
  const names = ['Bati1', 'Bati2', 'Bati3'];
  const { bots, avant } = await preparer(names, ['Bati1']);
  const [a, b, c] = bots;
  const u2 = uuidOf('Bati2');
  const v0 = victoires(u2);
  for (const x of bots) await depart(x);
  const tq = a.inbox.length;
  const arena = await lancer(bots);
  check(said(a, /Tu es dans la file de Build Battle/, tq), 'BB1 file d\'attente du Build Battle', a.inbox.slice(tq).join(' | '));
  check(/^leqg:partie_buildbattle_\d+$/.test(arena || ''), 'BB1 arène créée', arena);
  check(!/états? de bloc inconnus?/.test(logText()), 'BB1 tous les états de blocs de la carte sont connus du serveur');
  await sleep(1500);
  check(names.every((n) => mode(n) === 2), 'BB1 en aventure dans l\'arène (pas encore de créatif)');
  const parc = {};
  for (const n of names) parc[n] = parcelleDe(n);
  check(new Set(names.map((n) => `${parc[n].cx},${parc[n].cz}`)).size === 3, 'BB1 une parcelle chacun', JSON.stringify(parc));
  check(names.every((n) => blocAt(n, parc[n].cx, SOL, parc[n].cz) === 'minecraft:grass_block[snowy=false]'),
    'BB1 chacun au milieu de sa parcelle (sol d\'herbe)');
  // vote du thème : tout le monde choisit le papier du milieu (case 4)
  check(await waitFor(() => names.every((n) => hasItem(n, 'minecraft:paper')), 20000, 400), 'BB1 vote du thème : trois papiers');
  const nomTheme = (rcon('data get entity Bati1 Inventory[{Slot:4b}].components."minecraft:item_name"').match(/entity data: (.*)$/m) || [])[1];
  const t1 = a.inbox.length;
  for (const x of bots) await clicDroit(x, 4);
  check(await saidSoon(a, /le thème est « [^»]+ »/, t1, 8000), 'BB1 thème choisi', a.inbox.slice(t1).join(' | '));
  const theme = (a.inbox.slice(t1).join(' ').match(/le thème est « ([^»]+) »/) || [])[1];
  check(theme && nomTheme && nomTheme.includes(theme), 'BB1 le thème choisi est celui que tout le monde a voté', `${nomTheme} → ${theme}`);
  check(await attendreMode(names, 1, 10000), 'BB1 construction : tout le monde en créatif');
  check(names.every((n) => hasItem(n, 'minecraft:nether_star')), 'BB1 « Ma parcelle » (étoile) dans la barre');
  // poser et casser chez soi
  rcon('give Bati1 minecraft:stone 64', 'give Bati2 minecraft:oak_planks 64', 'give Bati3 minecraft:stone 64');
  await sleep(800);
  const p1 = parc.Bati1;
  await tenir(a, 'stone');
  await poser(a, p1.cx, SOL, p1.cz + 2);
  check(blocAt('Bati1', p1.cx, SOL + 1, p1.cz + 2) === 'minecraft:stone', 'BB1 un bloc posé sur sa parcelle');
  await tenir(b, 'oak_planks');
  await poser(b, parc.Bati2.cx + 1, SOL, parc.Bati2.cz);
  await tenir(c, 'stone');
  await poser(c, parc.Bati3.cx, SOL, parc.Bati3.cz - 2);
  try { await a.dig(a.blockAt(new Vec3(p1.cx, SOL + 1, p1.cz + 2)), true); } catch (e) { /* */ }
  await sleep(700);
  check(blocAt('Bati1', p1.cx, SOL + 1, p1.cz + 2) === 'minecraft:air', 'BB1 un bloc cassé sur sa parcelle');
  // au bord : poser ou casser dehors est refusé
  rcon(`execute in ${arena} run tp Bati1 ${p1.minX + 0.5} ${SOL + 1} ${p1.cz + 0.5} 90 40`);
  await sleep(1500);
  await poser(a, p1.minX - 1, SOL, p1.cz);
  check(blocAt('Bati1', p1.minX - 1, SOL + 1, p1.cz) === 'minecraft:air', 'BB1 poser sur la bordure (hors de la parcelle) : refusé');
  try { await a.dig(a.blockAt(new Vec3(p1.minX - 1, SOL, p1.cz)), true); } catch (e) { /* */ }
  await sleep(700);
  check(/calcite/.test(blocAt('Bati1', p1.minX - 1, SOL, p1.cz)), 'BB1 casser la bordure : refusé', blocAt('Bati1', p1.minX - 1, SOL, p1.cz));
  check(a.actionBars.some((m) => /Tu ne peux construire que sur ta parcelle/.test(m)), 'BB1 rappel : seulement sur ta parcelle');
  // on ne sort pas de sa zone
  a.setControlState('forward', true); await sleep(2500); a.clearControlStates();
  await sleep(500);
  const q = pos('Bati1');
  check(q && q.x >= p1.minX - MARGE - 0.01 && q.y >= SOL - 0.01, 'BB1 en marchant vers le vide : retenu au bord de sa zone', JSON.stringify(q));
  rcon(`execute in ${arena} run tp Bati1 ${p1.cx + 0.5} ${SOL + 1} ${p1.cz + 0.5} 0 60`);
  await sleep(1000);
  // l'inventaire créatif refuse les objets interdits
  const Item = require('prismarine-item')(a.registry);
  for (const [nom, slot] of [['tnt', 38], ['zombie_spawn_egg', 39], ['ender_pearl', 40]]) {
    await Promise.race([a.creative.setInventorySlot(slot, new Item(a.registry.itemsByName[nom].id, 1)).catch(() => {}), sleep(2500)]);
  }
  await sleep(1000);
  check(!hasItem('Bati1', 'minecraft:tnt') && !hasItem('Bati1', 'minecraft:zombie_spawn_egg') && !hasItem('Bati1', 'minecraft:ender_pearl'),
    'BB1 créatif : TNT, œuf de zombie et perle de l\'Ender refusés');
  await Promise.race([a.creative.setInventorySlot(41, new Item(a.registry.itemsByName.oak_planks.id, 16)).catch(() => {}), sleep(2500)]);
  await sleep(800);
  check(hasItem('Bati1', 'minecraft:oak_planks'), 'BB1 créatif : un bloc ordinaire, oui');
  // œufs : un animal devient une statue (sans IA), un monstre ne vient pas
  rcon('give Bati1 minecraft:cow_spawn_egg 2', 'give Bati1 minecraft:zombie_spawn_egg 1');
  await sleep(800);
  await tenir(a, 'cow_spawn_egg');
  try { await a.activateBlock(a.blockAt(new Vec3(p1.cx + 3, SOL, p1.cz)), new Vec3(0, 1, 0)); } catch (e) { /* */ }
  await sleep(1000);
  await tenir(a, 'zombie_spawn_egg');
  try { await a.activateBlock(a.blockAt(new Vec3(p1.cx - 3, SOL, p1.cz)), new Vec3(0, 1, 0)); } catch (e) { /* */ }
  await sleep(1000);
  const ent = entites('Bati1');
  check(/cow\(sans IA\)=1/.test(ent), 'BB1 œuf de vache : une vache immobile (sans IA)', ent);
  check(!/zombie/.test(ent), 'BB1 œuf de zombie : refusé', ent);
  // l'eau ne déborde pas de la parcelle
  rcon(`execute in ${arena} run setblock ${p1.minX} ${SOL + 1} ${p1.cz + 6} minecraft:water`);
  await sleep(4000);
  check(blocAt('Bati1', p1.minX - 1, SOL + 1, p1.cz + 6) === 'minecraft:air' && blocAt('Bati1', p1.minX - 2, SOL + 1, p1.cz + 6) === 'minecraft:air',
    'BB1 l\'eau ne coule pas hors de la parcelle', blocAt('Bati1', p1.minX - 1, SOL + 1, p1.cz + 6));
  // (le rebord d'herbe autour de la bordure est assez large : l'eau ne « voit » pas le vide et s'étale dedans)
  const dedans = [blocAt('Bati1', p1.minX + 1, SOL + 1, p1.cz + 6), blocAt('Bati1', p1.minX + 2, SOL + 1, p1.cz + 6),
    blocAt('Bati1', p1.minX, SOL + 1, p1.cz + 7)];
  check(dedans.every((x) => /water/.test(x)), 'BB1 l\'eau s\'étale dans la parcelle', dedans.join(' '));
  // rien ne tombe au sol
  await tenir(a, 'stone');
  try { await a.tossStack(a.heldItem); } catch (e) { /* */ }
  await sleep(1200);
  check(!/(^|[ {,])item=/.test(entites('Bati1')), 'BB1 rien ne tombe au sol (objet jeté : disparu)', entites('Bati1'));
  // le vote
  const tv = a.inbox.length;
  check(await attendreMode(names, 2, 70000), 'BB1 fin de la construction : en aventure, plus de créatif');
  await sleep(1500);
  const notes = { Bati1: 6, Bati2: 1, Bati3: 4 }; // Légendaire, Bof, Très bien
  const r = await voter(bots, notes);
  check(Object.values(r.vus).every((v) => v === 2) && Object.values(r.sans).every((v) => v === 1),
    'BB1 chacun note les deux autres parcelles, jamais la sienne', JSON.stringify(r));
  check(said(a, /Build Battle : parcelle \d+ sur 3\. Clic droit/, tv), 'BB1 règle du vote annoncée (1re parcelle)');
  check(!bots.some((x) => x.inbox.slice(tv).some((m) => /parcelle \d+ sur 3/.test(m) && /Bati\d/.test(m))),
    'BB1 pendant le vote, le nom du bâtisseur n\'est jamais dit');
  await saidSoon(a, /Résultats du Build Battle/, tv, 20000);
  const res = a.inbox.slice(tv).join(' | ');
  check(/1re Bati2 — 10 points/.test(res) && /2e Bati3 — 7 points/.test(res) && /3e Bati1 — 5 points/.test(res),
    'BB1 résultats exacts (Bati2 10, Bati3 7, Bati1 5)', res.slice(0, 500));
  await sleep(1500);
  const pp = pos('Bati2');
  check(pp && Math.abs(pp.y - (SOL + 4)) < 0.6 && Math.abs(pp.x - 0.5) < 1 && Math.abs(pp.z + 0.5) < 1, 'BB1 le gagnant sur la plus haute marche du podium', JSON.stringify(pp));
  check(await saidSoon(b, /Build Battle : Bati2 gagne !/, tv, 15000), 'BB1 « Bati2 gagne ! »', b.inbox.slice(tv).join(' | ').slice(-300));
  check(said(b, /Ta construction : 10 points, 1re place sur 3\. Tes notes : 1 « Très bien », 1 « Légendaire »\./, tv), 'BB1 bilan de Bati2', b.inbox.slice(tv).join(' | ').slice(-300));
  check(said(a, /Ta construction : 5 points, 3e place sur 3\. Tes notes : 1 « Bof », 1 « Très bien »\./, tv), 'BB1 bilan de Bati1');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'BB1 fin : retour au salon');
  const restes = names.map((n) => [n, sansCreatif(n)]).filter(([, l]) => l.length);
  check(restes.length === 0 && names.every((n) => hasItem(n, 'minecraft:compass') && mode(n) === 2),
    'BB1 au salon : la boussole, en aventure, plus rien du créatif', JSON.stringify(restes));
  await sleep(3000);
  check(arenaDirs().length === 0, 'BB1 arène supprimée du disque', arenaDirs().join(', '));
  check(victoires(u2) === v0 + 1, 'BB1 victoire de Bati2 comptée aux mini-jeux', `${v0} → ${victoires(u2)}`);
  for (const x of bots) await retour(x);
  check(names.every((n) => dim(n) === 'minecraft:overworld'), 'BB1 /survie : tous en survie');
  for (const n of names) comparerSurvie(n, avant[n], 'BB1');
  check(pendingDe(names).length === 0, 'BB1 plus aucun coffre en cours');
  for (const x of bots) await quit(x);
};

S.BB2 = async () => {
  reglagesDuBanc();
  const { bots, avant } = await preparer(['Seul1']);
  const [a] = bots;
  await depart(a);
  const tq = a.inbox.length;
  a.chat('/qg rejoindre buildbattle');
  await sleep(1000);
  check(said(a, /Il manque encore 1 joueur\./, tq), 'BB2 seul dans la file : il manque 1 joueur', a.inbox.slice(tq).join(' | '));
  rcon('leqg minijeux lancer buildbattle');
  await waitFor(() => /^leqg:partie_buildbattle_/.test(dim('Seul1') || ''), 20000, 400);
  check(await waitFor(() => hasItem('Seul1', 'minecraft:paper'), 20000, 400), 'BB2 entraînement : vote du thème');
  await clicDroit(a, 2);
  check(await attendreMode(['Seul1'], 1, 12000), 'BB2 construction en créatif');
  const p = parcelleDe('Seul1');
  rcon('give Seul1 minecraft:stone 16');
  await sleep(600);
  await tenir(a, 'stone');
  await poser(a, p.cx, SOL, p.cz + 2);
  check(blocAt('Seul1', p.cx, SOL + 1, p.cz + 2) === 'minecraft:stone', 'BB2 un bloc posé');
  check(await attendreMode(['Seul1'], 2, 70000), 'BB2 vote');
  const tv = a.inbox.length;
  await waitFor(() => hasItem('Seul1', 'minecraft:red_concrete'), 8000, 300);
  check(hasItem('Seul1', 'minecraft:red_concrete'), 'BB2 seul : on note sa propre construction (blocs de vote)');
  await clicDroit(a, 5); // Superbe
  await saidSoon(a, /Build Battle : Entraînement terminé\./, tv, 30000);
  check(said(a, /Résultats du Build Battle/, tv) && said(a, /1re Seul1 — 5 points \(parcelle 1\)/, tv), 'BB2 résultats : 5 points', a.inbox.slice(tv).join(' | '));
  check(said(a, /Build Battle : Entraînement terminé\./, tv), 'BB2 « Entraînement terminé. »');
  check(said(a, /Entraînement sur « [^»]+ » : tu l'as notée « Superbe » \(5 points\)\./, tv), 'BB2 bilan', a.inbox.slice(tv).join(' | ').slice(-200));
  await waitFor(() => dim('Seul1') === 'leqg:minijeux', 20000, 500);
  check(dim('Seul1') === 'leqg:minijeux' && sansCreatif('Seul1').length === 0, 'BB2 salon, plus rien du créatif');
  await retour(a);
  comparerSurvie('Seul1', avant.Seul1, 'BB2');
  await quit(a);
};

S.BB3 = async () => {
  reglagesDuBanc();
  const names = ['Fuite1', 'Fuite2', 'Fuite3'];
  const { bots, avant } = await preparer(names, ['Fuite1']);
  let [a, b, c] = bots;
  for (const x of bots) await depart(x);
  await lancer(bots);
  check(await waitFor(() => names.every((n) => hasItem(n, 'minecraft:paper')), 20000, 400), 'BB3 vote du thème');
  check(await attendreMode(names, 1, 20000), 'BB3 construction en créatif');
  rcon('give Fuite1 minecraft:stone 64', 'give Fuite1 minecraft:cow_spawn_egg 3', 'give Fuite2 minecraft:stone 64');
  await sleep(1000);
  check(hasItem('Fuite1', 'minecraft:stone') && hasItem('Fuite2', 'minecraft:stone'), 'BB3 des objets du créatif en main');
  // /survie en pleine construction
  const t0 = c.inbox.length;
  await retour(a);
  check(dim('Fuite1') === 'minecraft:overworld', 'BB3 /survie en créatif : en survie');
  comparerSurvie('Fuite1', avant.Fuite1, 'BB3');
  check(await saidSoon(c, /Fuite1 abandonne/, t0), 'BB3 abandon annoncé');
  // déconnexion en pleine construction, puis le dernier gagne par forfait
  const t1 = c.inbox.length;
  await quit(b);
  check(await saidSoon(c, /tous les autres sont partis/, t1, 6000), 'BB3 tous les autres sont partis', c.inbox.slice(t1).join(' | '));
  check(await saidSoon(c, /Build Battle : Fuite3 gagne !/, t1, 6000), 'BB3 Fuite3 gagne par forfait');
  b = await join('Fuite2');
  await sleep(2500);
  check(dim('Fuite2') === 'minecraft:overworld', 'BB3 reconnexion : en survie');
  comparerSurvie('Fuite2', avant.Fuite2, 'BB3');
  await waitFor(() => dim('Fuite3') === 'leqg:minijeux', 20000, 500);
  check(dim('Fuite3') === 'leqg:minijeux' && sansCreatif('Fuite3').length === 0, 'BB3 le gagnant revient au salon, sans rien du créatif');
  await retour(c);
  comparerSurvie('Fuite3', avant.Fuite3, 'BB3');
  await sleep(3000);
  check(arenaDirs().length === 0, 'BB3 arène supprimée');
  for (const x of [a, b, c]) await quit(x);
};

S.BB4 = async () => {
  reglagesDuBanc({ entites: 2 });
  const names = ['Egal1', 'Egal2'];
  const { bots, avant } = await preparer(names);
  const [a, b] = bots;
  for (const x of bots) await depart(x);
  await lancer(bots);
  await waitFor(() => names.every((n) => hasItem(n, 'minecraft:paper')), 20000, 400);
  await clicDroit(a, 2);
  await clicDroit(b, 6);
  check(await attendreMode(names, 1, 20000), 'BB4 construction');
  const p = parcelleDe('Egal1');
  rcon('give Egal1 minecraft:cow_spawn_egg 4');
  await sleep(800);
  await tenir(a, 'cow_spawn_egg');
  for (let i = 0; i < 4; i++) {
    try { await a.activateBlock(a.blockAt(new Vec3(p.cx - 4 + 2 * i, SOL, p.cz + 3)), new Vec3(0, 1, 0)); } catch (e) { /* */ }
    await sleep(700);
  }
  const ent = entites('Egal1');
  check(/cow\(sans IA\)=2/.test(ent), 'BB4 réglage à chaud : 2 créatures au plus sur la parcelle', ent);
  check(a.actionBars.some((m) => /Ta parcelle a déjà 2 créatures/.test(m)), 'BB4 rappel de la limite');
  check(await attendreMode(names, 2, 70000), 'BB4 vote');
  const tv = a.inbox.length;
  await voter(bots, { Egal1: 5, Egal2: 5 });
  await saidSoon(a, /Égalité entre Egal1 et Egal2 !|Égalité entre Egal2 et Egal1 !/, tv, 20000);
  const res = a.inbox.slice(tv).join(' | ');
  check(/1re Egal1 — 5 points/.test(res) && /1re Egal2 — 5 points/.test(res), 'BB4 même note : même place (1re)', res.slice(0, 400));
  check(/Égalité entre Egal[12] et Egal[12] !/.test(res), 'BB4 « Égalité entre … ! »');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'BB4');
  for (const x of bots) await quit(x);
  reglagesDuBanc({ entites: 20 });
};

/** Le fichier des progrès d'un joueur (après une sauvegarde), sans la version des données. */
async function progres (id) {
  rcon('save-all flush');
  await sleep(2500);
  const f = path.join(DIR, 'world/players/advancements', `${id}.json`);
  if (!fs.existsSync(f)) return {};
  const o = JSON.parse(fs.readFileSync(f, 'utf8'));
  delete o.DataVersion;
  return o;
}

S.BB5 = async () => {
  reglagesDuBanc();
  const { bots, avant } = await preparer(['Crash1'], ['Crash1']);
  let [a] = bots;
  const id = uuidOf('Crash1');
  const adv0 = await progres(id);
  await depart(a);
  a.chat('/qg rejoindre buildbattle');
  await sleep(1000);
  rcon('leqg minijeux lancer buildbattle');
  await waitFor(() => /^leqg:partie_buildbattle_/.test(dim('Crash1') || ''), 20000, 400);
  check(await attendreMode(['Crash1'], 1, 30000), 'BB5 construction en créatif');
  rcon('give Crash1 minecraft:stone 64', 'give Crash1 minecraft:crafting_table 1', 'give Crash1 minecraft:cow_spawn_egg 2',
    'give Crash1 minecraft:diamond_block 5');
  await sleep(1000);
  rcon('save-all flush');
  await sleep(2500);
  await quit(a);
  kill9();
  check(arenaDirs().length >= 1, 'BB5 kill -9 : l\'arène est restée sur le disque', arenaDirs().join(', '));
  start();
  await sleep(2000);
  check(/ancienne arène supprimée|anciennes arènes supprimées/.test(logText()), 'BB5 au redémarrage : l\'arène restée est supprimée');
  check(arenaDirs().length === 0, 'BB5 plus d\'arène sur le disque');
  a = await join('Crash1');
  await sleep(2500);
  check(dim('Crash1') === 'minecraft:overworld', 'BB5 reconnexion : en survie');
  comparerSurvie('Crash1', avant.Crash1, 'BB5');
  const adv1 = await progres(id);
  const gagnes = Object.keys(adv1).filter((k) => JSON.stringify(adv0[k]) !== JSON.stringify(adv1[k]));
  check(gagnes.length === 0, 'BB5 aucun progrès ni recette gagné grâce aux objets du créatif', gagnes.join(' | '));
  check(pendingDe(['Crash1']).length === 0, 'BB5 plus aucun coffre en cours');
  await quit(a);
};

process.on('unhandledRejection', (e) => console.log('   (promesse rejetée : ' + (e && e.message) + ')'));

(async () => {
  rcon('weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
    'execute in minecraft:overworld run kill @e[type=!minecraft:player,type=!minecraft:item]',
    'execute in minecraft:overworld run forceload add 296 296 324 324');
  await sleep(3000);
  rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
    'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air');
  const list = WANT.includes('tout') ? Object.keys(S) : WANT;
  for (const k of list) {
    console.log(`\n═════ ${k} ═════`);
    try { await S[k](); } catch (e) { check(false, `${k} : exception`, e.stack); }
  }
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
