// Banc du Parkour et Dropper (2.17.0), sur la fondation des mini-jeux (voir minijeux-banc.js et lemur-banc.js) :
//   (les scénarios sont décrits plus bas, au-dessus de chacun)
// Usage : node parkour-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <L1 L2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de P6).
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
const OUT = path.join(DIR, 'banc-parkour');
fs.mkdirSync(OUT, { recursive: true });

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const lireCoffres = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
const DEJA = new Set(lireCoffres());
const pending = () => lireCoffres().filter((f) => !DEJA.has(f));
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
const slotId = (n, k) => { const m = rcon(`data get entity ${n} Inventory[{Slot:${k}b}].id`).match(/"minecraft:([a-z_]+)"/); return m ? m[1] : null; };
const effets = (n) => rcon(`data get entity ${n} active_effects`);
const aEffet = (n, e) => /Test passed/.test(rcon(`execute if data entity ${n} active_effects[{id:"minecraft:${e}"}]`));
const infos = (n) => rcon(`mjtest infos ${n}`);
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const barre = (bot, re, since = 0) => bot.actionBars.slice(since).some((m) => re.test(m));
const barreSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => barre(bot, re, since), ms, 100);
const titre = (bot, re, since = 0) => bot.titres.slice(since).some((t) => re.test(t));
const titreSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => titre(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
const vie = (n) => Number((rcon(`data get entity ${n} Health`).match(/: ([\d.]+)f/) || [])[1]);

async function join (name) {
  const bot = L.createBot(name);
  bot.barres = {};
  bot.titres = [];
  bot.barresVues = [];
  const vue = (b) => { try { bot.barresVues.push(b.title.toString()); } catch (e) { /* rien */ } };
  bot.on('bossBarCreated', (b) => { bot.barres[b.entityUUID] = b; vue(b); });
  bot.on('bossBarUpdated', (b) => { bot.barres[b.entityUUID] = b; vue(b); });
  bot.on('bossBarDeleted', (b) => { delete bot.barres[b.entityUUID]; });
  bot.on('title', (t) => { try { bot.titres.push(typeof t === 'string' ? t : JSON.stringify(t)); } catch (e) { /* rien */ } });
  await L.waitSpawn(bot, 60000);
  await sleep(1500);
  return bot;
}
const titresBarres = (bot) => Object.values(bot.barres).map((b) => { try { return b.title.toString(); } catch (e) { return String(b.title); } });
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
/** Lance une partie de Parkour et Dropper sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre parkour');
  await sleep(1200);
  rcon(`leqg minijeux lancer parkour ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_parkour_/.test(dim(n) || '')), 60000, 400);
  return dim(names[0]);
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
const uuidOf = (name) => { const m = rcon(`data get entity ${name} UUID`).match(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/); if (!m) return null; const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const s = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`; };
/** Les compteurs mj.parkour.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1, autres = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.parkour\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  if (autres.length) await waitFor(() => { const x = lire(); return autres.every(([k, m]) => (x[k] || 0) >= m); }, 75000, 1000);
  return lire();
}
const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);

/** Change des réglages de jeux.parkour (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  parkour:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
  }
  check(mod !== orig || Object.keys(vals).length === 0, `réglages ${JSON.stringify(vals)}`);
  fs.writeFileSync(cfg, mod);
  rcon('leqg reload');
  await sleep(1500);
  return async () => { fs.writeFileSync(cfg, orig); rcon('leqg reload'); await sleep(1500); };
}

/** Prépare des joueurs en survie, avec leur état « avant » (copie NBT et relevé). */
async function preparer (names, riche = []) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 300);
  for (const n of riche) rcon(`mjtest remplir ${n}`);
  for (const n of names) if (!riche.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`, `give ${n} minecraft:barrel 2`);
  await sleep(1500);
  const avant = {};
  for (const n of names) avant[n] = { etat: etat(n, `${n}-avant`), nbt: nbt(n, `${n}-avant`) };
  return { bots, avant };
}
function comparerSurvie (n, avant, label, marge = 3000, margeNbt = 3000) {
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), ['last_hurt_by_mob', 'ticks_since_last_hurt_by_mob'], margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} : pas de vol permis en survie`, infos(n));
}
/** Les objets du jeu : rien de tout ça au salon. */
const JEU = /lime_dye|red_dye|gray_dye/;
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'invisibility'), `${label} ${n} au salon : plus d'effet du jeu (invisibilité)`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(!JEU.test(rcon(`data get entity ${n} Inventory`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole du salon, plus d'objet du jeu`, rcon(`data get entity ${n} Inventory`).slice(0, 200));
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
}
const logDepuis = (l0) => logText().slice(l0);
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/Parkour : |Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|Parkour : ).*/g) || []).slice(0, 3).join(' | ')]; };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));

// ════════════════════════════════════════════════════════════
//  L'état de la partie (mjtest parkour : vu du serveur)
// ════════════════════════════════════════════════════════════

/** {mode, carte, etapes, arrives, depart, fin, etape, chutes, temps, ordre, points, chrono, cache, collision, invisible, recordqg} */
function etatPk (n) {
  const r = rcon(`mjtest parkour ${n}`);
  const m = r.match(/parkour (mode=.*)/);
  if (!m) return null;
  const o = {};
  for (const kv of m[1].trim().split(/\s+/)) {
    const i = kv.indexOf('=');
    const k = kv.slice(0, i); const v = kv.slice(i + 1);
    o[k] = /^-?\d+$/.test(v) ? Number(v) : v === 'true' ? true : v === 'false' ? false : v;
  }
  return o;
}
/** Les points de sauvegarde (Parkour, 0 = départ … arrivée) ou l'eau de chaque puits (Dropper) : [[x, y, z]…]. */
function cibles (n) {
  const m = rcon(`mjtest parkour ${n} cibles`).match(/cibles (\S+)/);
  return m ? m[1].split(';').map((s) => s.split(',').map(Number)) : [];
}
const tp = (w, n, [x, y, z], yaw = 0, pitch = 0) => rcon(`execute in ${w} run tp ${n} ${x} ${y} ${z} ${yaw} ${pitch}`);
const pres = (a, b, d = 1.2) => Math.hypot(a.x - b[0], a.z - b[2]) < d && Math.abs(a.y - b[1]) < 1.6;
/** Le joueur va (téléporté) à la cible k : il passe ce point (ou réussit ce puits) ; rend l'état d'après. */
async function aller (w, n, cs, k) {
  const avant = etatPk(n);
  tp(w, n, cs[k]);
  await waitFor(() => { const e = etatPk(n); return e && (e.etape !== avant.etape || e.temps >= 0); }, 5000, 100);
  await sleep(150);
  return etatPk(n);
}
/** Le parcours (ou les puits) en entier, cible après cible ; rend l'état final. */
async function toutFinir (w, n, pause = 250) {
  const cs = cibles(n);
  const e0 = etatPk(n);
  const debut = e0.mode === 'PARKOUR' ? e0.etape + 1 : e0.etape;
  for (let k = debut; k < cs.length; k++) {
    await aller(w, n, cs, k);
    await sleep(pause);
  }
  return etatPk(n);
}
/** Clic droit avec l'objet de la case k de la barre. */
async function utiliser (bot, k) {
  bot.setQuickBarSlot(k);
  await sleep(250);
  bot.activateItem();
  await sleep(120);
  bot.deactivateItem();
  await sleep(700);
}
const attendreDebut = (bots, since, ms = 60000) => waitFor(() => bots.every((b) => said(b, /(?:^|» )(?:Parkour|Dropper) : /, since[b.username] || 0)), ms, 200);

async function partie (tag, names, carte, reglages = {}, graine = 7) {
  const remettre = await regler(reglages);
  const { bots, avant } = await preparer(names);
  const B = Object.fromEntries(bots.map((b) => [b.username, b]));
  const uu = {}; const s0 = {};
  for (const n of names) { uu[n] = uuidOf(n); s0[n] = await compteurs(uu[n]); }
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const w = await lancer(bots, carte, graine);
  check(await attendreDebut(bots, r0), `${tag} départ (${carte})`, bots[0].inbox.slice(r0[names[0]]).join(' | '));
  return { remettre, bots, B, avant, r0, w, uu, s0 };
}
async function finPropre (tag, names, bots, avant, l0, marge = 6000) {
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 60000, 500);
  for (const n of names) propreAuSalon(n, tag);
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], tag, marge, marge);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, `${tag} arène supprimée`);
  check(pending().length === 0, `${tag} coffres de survie rendus`);
  const [ok, err] = sansErreur(l0);
  check(ok, `${tag} aucune erreur`, err);
  for (const x of bots) await quit(x);
}
const tps = () => Number((rcon('mspt').match(/([\d.]+)\/[\d.]+\/[\d.]+,/) || [0, -1])[1]);
/** Debout là, on n'est pas coincé : les pieds dans l'air (ou sur une plaque), la tête dans l'air. */
function libre (w, [x, y, z]) {
  const bx = Math.floor(x); const by = Math.floor(y + 0.01); const bz = Math.floor(z);
  // loin des joueurs, le tronçon peut être déchargé (« if block » y échoue toujours) : on le garde chargé le temps de lire
  rcon(`execute in ${w} run forceload add ${bx} ${bz}`);
  try { return libreCharge(w, bx, by, bz); } finally { rcon(`execute in ${w} run forceload remove ${bx} ${bz}`); }
}
function libreCharge (w, bx, by, bz) {
  const est = (yy, b) => /passed/i.test(rcon(`execute in ${w} if block ${bx} ${yy} ${bz} minecraft:${b}`));
  const pieds = ['air', 'light_weighted_pressure_plate', 'heavy_weighted_pressure_plate', 'light'].some((b) => est(by, b));
  const tete = ['air', 'light'].some((b) => est(by + 1, b));
  const sol = !['air', 'light', 'water'].some((b) => est(by - 1, b)) || !['air', 'light'].some((b) => est(by, b));
  return pieds && tete && sol;
}

const S = {};

// ════════════════════════════════════════════════════════════
//  P1 : course de parkour à quatre (les Toits du QG)
// ════════════════════════════════════════════════════════════
// Départ, objets, barre de boss ; pas de collision, transparents ; une chute → retour au point, sans dégâts ; un point
// passé ; posé loin du parcours → retour ; « Retour au point », « Recommencer » (chrono à zéro), « Cacher les
// autres » ; le premier arrive (1er, il gagne), le deuxième aussi, les autres ont 15 s : fin, classement, bilan,
// revanche, stats mj.parkour.*, salon propre, survie identique.
S.P1 = async () => {
  const l0 = logText().length;
  const names = ['Pa1', 'Pa2', 'Pa3', 'Pa4'];
  rcon('leqg minijeux records effacer toits'); // un record d'un autre passage du banc fausserait le meilleur temps
  const { remettre, bots, avant, w, uu, s0, r0 } = await partie('P1', names, 'toits', { 'fin-apres-le-premier-secondes': 15 });
  try {
    const [A, Bb, C] = bots;
    check(said(A, /Parkour : Les Toits du QG\. Saute d'appui en appui jusqu'à l'arrivée\. En tombant, tu repars de ton dernier point\. Le premier arrivé gagne\. Temps limite : 5:00\./, r0.Pa1), 'P1 consigne du Parkour', A.inbox.slice(r0.Pa1).join(' | '));
    check(titre(A, /Parkour · Les Toits du QG/), 'P1 sous-titre du compte à rebours « Parkour · Les Toits du QG »', A.titres.slice(0, 8).join(' | '));
    check(A.barresVues.some((x) => /Parkour · Les Toits du QG · Départ dans \d+ s/.test(x)), 'P1 barre « Parkour · Les Toits du QG · Départ dans N s »', A.barresVues.slice(0, 5).join(' | '));
    check(names.every((n) => mode(n) === 2), 'P1 tous en aventure');
    check(slotId('Pa1', 3) === 'lime_dye' && slotId('Pa1', 5) === 'red_dye' && slotId('Pa1', 8) === 'light_gray_dye', 'P1 objets : Retour au point, Recommencer, Cacher les autres', rcon('data get entity Pa1 Inventory'));
    const e0 = etatPk('Pa1');
    check(e0 && e0.mode === 'PARKOUR' && e0.carte === 'toits' && e0.etapes >= 4, 'P1 l\'état de la partie', JSON.stringify(e0));
    check(e0.collision === false && e0.invisible === true && e0.cache === false, 'P1 pas de collision, transparents', JSON.stringify(e0));
    check(await waitFor(() => A.barresVues.some((x) => /Point 0\/\d+ · 0:0\d\.\d\d/.test(x)), 4000, 200), 'P1 barre « Point 0/N · 0:0x.xx » (chrono au centième)', A.barresVues.slice(-3).join(' | '));
    const cs = cibles('Pa1');
    check(cs.length === e0.etapes + 1, 'P1 une cible par point, du départ à l\'arrivée', JSON.stringify(cs));
    // une chute : retour au départ, sans dégâts
    const v0 = vie('Pa1');
    tp(w, 'Pa1', [cs[0][0], cs[0][1] - 12, cs[0][2]]);
    check(await waitFor(() => etatPk('Pa1').chutes === 1, 4000, 100), 'P1 une chute comptée', JSON.stringify(etatPk('Pa1')));
    await sleep(400);
    check(pres(pos('Pa1'), cs[0], 1.5), 'P1 tombé : revenu au départ', JSON.stringify(pos('Pa1')));
    check(vie('Pa1') === 20 && v0 === 20, 'P1 aucun dégât', `${v0} → ${vie('Pa1')}`);
    // un point passé
    const t1 = A.titres.length;
    const e1 = await aller(w, 'Pa1', cs, 1);
    check(e1.etape === 1 && e1.points === 1, 'P1 point 1 passé', JSON.stringify(e1));
    check(await titreSoon(A, /Point 1\//, t1, 3000), 'P1 titre « ✔ Point 1/N »', A.titres.slice(t1).join(' | '));
    // posé loin du parcours (sur le départ, hors de sa section) : retour au point 1
    tp(w, 'Pa1', cs[0]);
    check(await waitFor(() => etatPk('Pa1').chutes === 2 && pres(pos('Pa1'), cs[1], 1.5), 4000, 100), 'P1 posé loin de sa section : retour au point 1', JSON.stringify(pos('Pa1')));
    // « Retour au point »
    tp(w, 'Pa1', [cs[1][0], cs[1][1] + 0.2, cs[1][2] + 0.9]);
    await sleep(500);
    const ab = A.actionBars.length;
    await utiliser(A, 3);
    check(await barreSoon(A, /Retour au point 1/, ab, 3000), 'P1 « Retour au point 1 »', A.actionBars.slice(ab).join(' | '));
    check(pres(pos('Pa1'), cs[1], 0.5), 'P1 revenu sur le point 1', JSON.stringify(pos('Pa1')));
    // « Recommencer » (Pa2) : au départ, chrono à zéro
    await aller(w, 'Pa2', cs, 1);
    await sleep(1500);
    const c2 = etatPk('Pa2').chrono;
    await utiliser(Bb, 5);
    const e2 = etatPk('Pa2');
    check(e2.etape === 0 && e2.chrono < c2 && pres(pos('Pa2'), cs[0], 1.5), 'P1 « Recommencer » : au départ, chrono à zéro', `${c2} → ${JSON.stringify(e2)}`);
    // « Cacher les autres » (Pa3)
    await utiliser(C, 8);
    check(etatPk('Pa3').cache === true && slotId('Pa3', 8) === 'gray_dye', 'P1 « Cacher les autres » : cachés, l\'objet devient « Montrer les autres »', JSON.stringify(etatPk('Pa3')));
    await sleep(1500);
    check(!C.players.Pa1 || !C.players.Pa1.entity, 'P1 Pa3 ne voit plus Pa1', Object.keys(C.players).join(','));
    await utiliser(C, 8);
    check(etatPk('Pa3').cache === false, 'P1 « Montrer les autres » : de nouveau transparents');
    // le premier arrive
    const t3 = Bb.inbox.length; const ta = A.titres.length;
    const fa = await toutFinir(w, 'Pa1');
    check(fa.temps > 0 && fa.ordre === 1, 'P1 Pa1 arrivé le premier', JSON.stringify(fa));
    check(await saidSoon(Bb, /Pa1 est arrivé 1er en \d:\d\d\.\d\d et gagne la course !( Nouveau record du QG !)? Plus que 15 secondes pour arriver !/, t3, 3000), 'P1 une seule ligne pour les autres : « Pa1 est arrivé 1er en … et gagne la course ! Plus que 15 secondes… »', Bb.inbox.slice(t3).join(' | '));
    check(said(A, /Tu arrives 1er en \d:\d\d\.\d\d : tu gagnes la course !/, t3) && !said(A, /Pa1 est arrivé/, t3), 'P1 une seule ligne pour soi : « Tu arrives 1er en … : tu gagnes la course ! »', A.inbox.slice(t3).join(' | '));
        check(await titreSoon(A, /1er · \d:\d\d\.\d\d/, ta, 3000), 'P1 titre « 1er · m:ss.cc » en grand', A.titres.slice(ta).join(' | '));
    check(slotId('Pa1', 3) === null && slotId('Pa1', 8) !== null, 'P1 arrivé : plus d\'objets de course', rcon('data get entity Pa1 Inventory'));
    const fb = await toutFinir(w, 'Pa2');
    check(fb.ordre === 2, 'P1 Pa2 arrivé deuxième', JSON.stringify(fb));
    // la fin, 15 s après le premier
    check(await saidSoon(A, /Parkour et Dropper : Pa1 gagne !/, t3, 25000), 'P1 15 s après le premier : Pa1 gagne', A.inbox.slice(t3).join(' | '));
    check(said(A, /Classement — Les Toits du QG/, t3), 'P1 classement', A.inbox.slice(t3).join(' | '));
    check(said(A, /Tu es arrivé 1er en \d:\d\d\.\d\d, avec 2 chutes\./, t3), 'P1 bilan de Pa1', A.inbox.slice(t3).join(' | '));
    check(said(C, /Tu t'es arrêté (avant le premier point|au point \d+ sur \d+), (sans chute|avec \d+ chutes?)\./, t3) && !said(C, /pas encore de point|avec 0 chute/, t3), 'P1 bilan de Pa3 (pas arrivé) en bon français', C.inbox.slice(t3).join(' | '));
    check(await saidSoon(A, /Une revanche \?/, t3, 25000), 'P1 revanche proposée', A.inbox.slice(-3).join(' | '));
    const sa = await compteurs(uu.Pa1, 'mj.parkour.victoires', (s0.Pa1['mj.parkour.victoires'] || 0) + 1, [['mj.parkour.meilleur-temps-toits', 1]]);
    check(dl(s0.Pa1, sa, 'mj.parkour.victoires') === 1 && dl(s0.Pa1, sa, 'mj.parkour.parties') === 1 && dl(s0.Pa1, sa, 'mj.parkour.arrivees') === 1, 'P1 stats de Pa1 : partie, victoire, arrivée', JSON.stringify(sa));
    check(sa['mj.parkour.meilleur-temps-toits'] === fa.temps && dl(s0.Pa1, sa, 'mj.parkour.chutes') === 2, 'P1 Pa1 : meilleur temps (ms) et chutes', JSON.stringify(sa));
    const sc = await compteurs(uu.Pa3, 'mj.parkour.parties', (s0.Pa3['mj.parkour.parties'] || 0) + 1);
    check(dl(s0.Pa3, sc, 'mj.parkour.parties') === 1 && !sc['mj.parkour.meilleur-temps-toits'], 'P1 Pa3 : une partie, pas de temps', JSON.stringify(sc));
    await finPropre('P1', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  P2 : Dropper à quatre (la Tour du QG)
// ════════════════════════════════════════════════════════════
// Un puits réussi (dans l'eau) → le suivant ; une paroi touchée → on recommence ce puits (sans dégâts) ; sorti du
// puits → pareil ; tout le monde arrive : fin tout de suite, le premier arrivé gagne.
S.P2 = async () => {
  const l0 = logText().length;
  const names = ['Pd1', 'Pd2', 'Pd3', 'Pd4'];
  const { remettre, bots, avant, w, uu, s0, r0 } = await partie('P2', names, 'tour', {});
  try {
    const [A, Bb] = bots;
    check(said(A, /Dropper : La Tour du QG\. Laisse-toi tomber jusqu'à l'eau du fond, sans rien toucher\. 5 puits à la suite\./, r0.Pd1), 'P2 consigne du Dropper', A.inbox.slice(r0.Pd1).join(' | '));
    check(slotId('Pd1', 3) === 'lime_dye' && slotId('Pd1', 5) === 'red_dye', 'P2 objets du Dropper');
    const cs = cibles('Pd1');
    check(cs.length === 5, 'P2 cinq puits', JSON.stringify(cs));
    const d0 = pos('Pd1');
    // le premier puits réussi
    const t = A.titres.length;
    const e1 = await aller(w, 'Pd1', cs, 0);
    check(e1.etape === 1, 'P2 dans l\'eau : niveau 2', JSON.stringify(e1));
    check(await titreSoon(A, /Niveau 2\/5/, t, 3000), 'P2 titre « Niveau 2/5 »', A.titres.slice(t).join(' | '));
    check(A.titres.slice(t).some((x) => /Regarde en bas avant de sauter/.test(x)), 'P2 l\'astuce « Regarde en bas avant de sauter » sous le niveau', A.titres.slice(t).join(' | '));
    check(pos('Pd1').y > cs[0][1] + 40, 'P2 en haut du puits suivant', JSON.stringify(pos('Pd1')));
    // une paroi touchée (au milieu du puits, collé au mur ouest)
    const cx = Math.floor(d0.x);
    const ab = Bb.actionBars.length;
    tp(w, 'Pd2', [cx - 4 + 0.31, d0.y - 10, d0.z - 6.5]);
    check(await waitFor(() => etatPk('Pd2').chutes === 1, 4000, 100), 'P2 paroi touchée : un essai raté', JSON.stringify(etatPk('Pd2')));
    await sleep(300);
    check(pres(pos('Pd2'), [d0.x, d0.y, d0.z], 1.5) && etatPk('Pd2').etape === 0, 'P2 on recommence ce puits (en haut)', JSON.stringify(pos('Pd2')));
    check(await barreSoon(Bb, /Touché ! On recommence ce puits\./, ab, 3000), 'P2 « Touché ! On recommence ce puits. »', Bb.actionBars.slice(ab).join(' | '));
    check(vie('Pd2') === 20, 'P2 aucun dégât');
    // sorti du puits
    tp(w, 'Pd3', [d0.x + 20, d0.y - 5, d0.z]);
    check(await waitFor(() => etatPk('Pd3').chutes === 1, 4000, 100), 'P2 sorti du puits : un essai raté', JSON.stringify(etatPk('Pd3')));
    // une vraie chute, sans rien toucher, au milieu du premier puits (le puits facile a de l'eau partout)
    // tout le monde arrive
    const t2 = A.inbox.length;
    const fa = await toutFinir(w, 'Pd1');
    check(fa.temps > 0 && fa.ordre === 1, 'P2 Pd1 arrivé le premier', JSON.stringify(fa));
    for (const n of ['Pd2', 'Pd3', 'Pd4']) await toutFinir(w, n, 150);
    check(await saidSoon(A, /Parkour et Dropper : Pd1 gagne !/, t2, 8000), 'P2 tous arrivés : fin tout de suite, Pd1 gagne', A.inbox.slice(t2).join(' | '));
    check(said(A, /Classement — La Tour du QG/, t2) && said(A, /2e .*Pd2|2e <white>Pd2/, t2) || said(A, /Pd2/, t2), 'P2 classement', A.inbox.slice(t2).join(' | '));
    const sb = await compteurs(uu.Pd2, 'mj.parkour.arrivees', (s0.Pd2['mj.parkour.arrivees'] || 0) + 1, [['mj.parkour.meilleur-temps-tour', 1]]);
    check(dl(s0.Pd2, sb, 'mj.parkour.chutes') === 1 && dl(s0.Pd2, sb, 'mj.parkour.points') === 5 && sb['mj.parkour.meilleur-temps-tour'] > 0, 'P2 stats de Pd2 (essai raté, 5 puits, temps)', JSON.stringify(sb));
    await finPropre('P2', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  P3 : seul, chaque carte finie (les trois parcours, les trois tours) ; personne n'est jamais coincé
// ════════════════════════════════════════════════════════════
S.P3 = async () => {
  // des records d'un autre passage du banc fausseraient « ton premier temps » : on repart de zéro
  check(/effacé|Aucun record/.test(rcon('leqg minijeux records effacer tout')), 'P3 records du banc effacés');
  for (const carte of ['toits', 'jungle', 'volcan', 'tour', 'mine', 'ciel']) {
    const l0 = logText().length;
    const n = `Ps${carte}`.slice(0, 16);
    const { remettre, bots, avant, w, uu, s0, r0 } = await partie(`P3-${carte}`, [n], carte, {});
    try {
      const [A] = bots;
      check(said(A, /Seul : bats ton record !/, r0[n]), `P3 ${carte} : seul, contre son record`);
      const cs = cibles(n);
      const e = etatPk(n);
      // personne n'est coincé : chaque point (ou chaque départ de puits) laisse la place de se tenir debout
      if (e.mode === 'PARKOUR') {
        for (let k = 0; k < cs.length; k++) check(libre(w, cs[k]), `P3 ${carte} : point ${k} dégagé`, JSON.stringify(cs[k]));
      } else {
        const p0 = pos(n);
        check(libre(w, [p0.x, p0.y, p0.z]), `P3 ${carte} : départ du puits dégagé`, JSON.stringify(p0));
      }
      const t = A.inbox.length;
      const f = await toutFinir(w, n);
      check(f.temps > 0, `P3 ${carte} : fini`, JSON.stringify(f));
      check(await saidSoon(A, /Arrivé en \d:\d\d\.\d\d !/, t, 4000), `P3 ${carte} : « Arrivé en … ! »`, A.inbox.slice(t).join(' | '));
      check(await saidSoon(A, /Parkour et Dropper : \S+ est arrivé en \d:\d\d\.\d\d\./, t, 8000), `P3 ${carte} : seul, la partie finit à l'arrivée`, A.inbox.slice(t).join(' | '));
      const s = await compteurs(uu[n], `mj.parkour.meilleur-temps-${carte}`);
      check(s[`mj.parkour.meilleur-temps-${carte}`] === f.temps, `P3 ${carte} : record gardé, même seul`, JSON.stringify(s));
      check(!dl(s0[n], s, 'mj.parkour.parties') && !dl(s0[n], s, 'mj.parkour.arrivees'), `P3 ${carte} : seul, pas de partie comptée`, JSON.stringify(s));
      await finPropre(`P3-${carte}`, [n], bots, avant, l0);
    } finally { await remettre(); }
  }
  // une deuxième fois les Toits, plus lentement : le record est rappelé, pas battu
  {
    const l0 = logText().length;
    const n = 'Pstoits';
    const { remettre, bots, avant, w, r0 } = await partie('P3-record', [n], 'toits', {});
    try {
      const [A] = bots;
      check(said(A, /Record du QG : \d:\d\d\.\d\d par Pstoits\./, r0[n]), 'P3 record du QG annoncé au départ', A.inbox.slice(r0[n]).join(' | '));
      const t = A.inbox.length;
      await sleep(3000);
      await toutFinir(w, n, 600);
      check(await saidSoon(A, /Arrivé en \d:\d\d\.\d\d ! Ton record : \d:\d\d\.\d\d\./, t, 4000), 'P3 plus lent : « Ton record : … »', A.inbox.slice(t).join(' | '));
      const tf = Date.now();
      check(await saidSoon(A, /Rejouer pour battre ton record \? \[Rejouer\]/, t, 15000), 'P3 seul : « Rejouer pour battre ton record ? [Rejouer] »', A.inbox.slice(t).join(' | '));
      check(Date.now() - tf < 9000, `P3 seul : la fin est courte (${Date.now() - tf} ms jusqu'à la revanche)`);
      await finPropre('P3-record', [n], bots, avant, l0);
    } finally { await remettre(); }
  }
};

// ════════════════════════════════════════════════════════════
//  P4 : quinze joueurs (le Volcan), TPS, fin 10 s après le premier
// ════════════════════════════════════════════════════════════
S.P4 = async () => {
  const l0 = logText().length;
  const names = Array.from({ length: 15 }, (_, i) => `PQ${i + 1}`);
  const remettre = await regler({ 'fin-apres-le-premier-secondes': 10 });
  try {
    const bots = [];
    for (const n of names) bots.push(await join(n));
    for (const n of names) await settle(n, 200);
    for (const x of bots) await depart(x, 12000);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'volcan', 11);
    check(/^leqg:partie_parkour_/.test(w || '') && names.every((n) => dim(n) === w), 'P4 quinze joueurs dans l\'arène', w);
    check(await attendreDebut(bots, r0), 'P4 départ');
    await sleep(3000);
    const m = tps();
    check(m >= 0 && m < 45, 'P4 le serveur tient à quinze (temps moyen d\'un tick)', `${m} ms`);
    const t = bots[0].inbox.length;
    await Promise.all(names.slice(0, 5).map((n, i) => sleep(i * 300).then(() => toutFinir(w, n, 200))));
    const ordres = names.slice(0, 5).map((n) => etatPk(n).ordre).sort();
    check(JSON.stringify(ordres) === '[1,2,3,4,5]', 'P4 cinq arrivés, de 1 à 5', JSON.stringify(ordres));
    const m2 = tps();
    check(m2 >= 0 && m2 < 45, 'P4 le serveur tient pendant la course', `${m2} ms`);
    check(await saidSoon(bots[0], /Parkour et Dropper : PQ\d+ gagne !/, t, 25000), 'P4 10 s après le premier : la fin', bots[0].inbox.slice(t).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 60000, 500);
    for (const n of names) propreAuSalon(n, 'P4');
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'P4 arène supprimée');
    const [ok, err] = sansErreur(l0);
    check(ok, 'P4 aucune erreur', err);
    for (const x of bots) await retour(x);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  P5 : départs et /survie à chaque étape, déconnexion en pleine course
// ════════════════════════════════════════════════════════════
S.P5 = async () => {
  const l0 = logText().length;
  const names = ['Pf1', 'Pf2', 'Pf3', 'Pf4'];
  const remettre = await regler({ 'joueurs-min': 2 });
  try {
    const { bots, avant } = await preparer(names);
    const [A, Bb, C, D] = bots;
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    for (const b of bots) b.chat('/qg rejoindre parkour');
    check(await saidSoon(A, /la partie commence dans/, r0.Pf1, 10000), 'P5 compte à rebours de la file', A.inbox.slice(r0.Pf1).join(' | '));
    check(await retour(D), 'P5 /survie pendant le compte à rebours de la file');
    comparerSurvie('Pf4', avant.Pf4, 'P5-file');
    rcon('leqg minijeux lancer parkour 41 jungle');
    await waitFor(() => [A, Bb, C].every((b) => /^leqg:partie_parkour_/.test(dim(b.username) || '')), 60000, 400);
    const w = dim('Pf1');
    check(await attendreDebut([A, Bb, C], r0), 'P5 départ à trois');
    const cs = cibles('Pf1');
    await aller(w, 'Pf3', cs, 1);
    // Pf3 se déconnecte en pleine course
    const t = A.inbox.length;
    await quit(C);
    check(await saidSoon(A, /Pf3 abandonne\. 2 joueurs en course\./, t, 4000), 'P5 « Pf3 abandonne. 2 joueurs en course. »', A.inbox.slice(t).join(' | '));
    const C2 = await join('Pf3');
    check(dim('Pf3') === 'minecraft:overworld', 'P5 déconnecté en pleine course : en survie à la connexion');
    comparerSurvie('Pf3', avant.Pf3, 'P5-deconnexion');
    check(!aEffet('Pf3', 'invisibility'), 'P5 Pf3 en survie : plus invisible', effets('Pf3'));
    // Pf2 part en pleine course (/survie) : Pf1 reste seul et finit
    check(await retour(Bb), 'P5 /survie en pleine course');
    comparerSurvie('Pf2', avant.Pf2, 'P5-course');
    check(!aEffet('Pf2', 'invisibility'), 'P5 Pf2 en survie : plus invisible', effets('Pf2'));
    const t2 = A.inbox.length;
    await toutFinir(w, 'Pf1');
    check(await saidSoon(A, /Parkour et Dropper : Pf1 gagne !/, t2, 8000), 'P5 le dernier en course arrive : il gagne', A.inbox.slice(t2).join(' | '));
    await sleep(1000);
    check(dim('Pf1').startsWith('leqg:partie_parkour_'), 'P5 les résultats, dans l\'arène');
    check(await retour(A), 'P5 /survie pendant les résultats');
    check(/barres=0/.test(infos('Pf1')), 'P5 en survie : aucune barre de boss du jeu', infos('Pf1'));
    comparerSurvie('Pf1', avant.Pf1, 'P5-resultats');
    await waitFor(() => arenaDirs().length === 0, 20000, 500);
    check(arenaDirs().length === 0, 'P5 arène supprimée');
    check(pending().length === 0, 'P5 coffres de survie rendus');
    const [ok, err] = sansErreur(l0);
    check(ok, 'P5 aucune erreur', err);
    for (const x of [A, Bb, C2, D]) await quit(x);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  P6 : kill -9 après save-all en pleine course
// ════════════════════════════════════════════════════════════
S.P6 = async () => {
  const names = ['Pk1', 'Pk2'];
  const remettre = await regler({});
  try {
    const { bots, avant } = await preparer(names, names);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'mine', 21);
    check(await attendreDebut(bots, r0), 'P6 départ');
    await aller(w, 'Pk1', cibles('Pk1'), 0);
    rcon('save-all flush');
    await sleep(2500);
    const dirs = arenaDirs();
    kill9();
    check(dirs.length === 1, 'P6 arène sur le disque au moment du plantage', dirs.join(', '));
    start();
    check(arenaDirs().length === 0, 'P6 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
    const again = [];
    for (const n of names) again.push(await join(n));
    await sleep(1500);
    for (const n of names) {
      check(dim(n) === 'minecraft:overworld', `P6 ${n} en survie à la connexion`);
      comparerSurvie(n, avant[n], 'P6');
      check(!aEffet(n, 'invisibility'), `P6 ${n} : pas invisible en survie`, effets(n));
    }
    check(pending().length === 0, 'P6 coffres rendus, plus aucun en cours');
    for (const x of again) await quit(x);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  P7 : deux parties en même temps, `leqg reload` en pleine course
// ════════════════════════════════════════════════════════════
S.P7 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'fin-apres-le-premier-secondes': 5 });
  try {
    const { bots, avant } = await preparer(['Px1', 'Px2', 'Px3', 'Px4']);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    const rA = reperes(bots);
    const wA = await lancer([B.Px1, B.Px2], 'volcan', 31);
    const rB = reperes(bots);
    const wB = await lancer([B.Px3, B.Px4], 'ciel', 32);
    check(await attendreDebut([B.Px1, B.Px2], rA), 'P7 première partie');
    check(wA !== wB && await attendreDebut([B.Px3, B.Px4], rB), 'P7 deuxième partie, dans une autre arène', `${wA} ${wB}`);
    rcon('leqg reload');
    await sleep(800);
    const tA = B.Px1.inbox.length; const tB = B.Px3.inbox.length;
    await Promise.all([toutFinir(wA, 'Px1'), toutFinir(wB, 'Px3')]);
    check(await saidSoon(B.Px1, /Parkour et Dropper : Px1 gagne !/, tA, 15000), 'P7 après le reload, partie 1 : Px1 gagne', B.Px1.inbox.slice(tA).join(' | '));
    check(await saidSoon(B.Px3, /Parkour et Dropper : Px3 gagne !/, tB, 15000), 'P7 après le reload, partie 2 : Px3 gagne', B.Px3.inbox.slice(tB).join(' | '));
    check(!said(B.Px3, /Px1 est arrivé|Px1 gagne/, rB.Px3) && !said(B.Px1, /Px3 est arrivé|Px3 gagne/, rA.Px1), 'P7 chaque partie n\'entend que la sienne');
    await finPropre('P7', ['Px1', 'Px2', 'Px3', 'Px4'], bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  P8 : le temps limite (seul au Dropper ; à deux au Parkour : le plus avancé gagne)
// ════════════════════════════════════════════════════════════
S.P8 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'temps-parkour-secondes': 60, 'temps-dropper-secondes': 60 });
  try {
    const { bots, avant } = await preparer(['Pt1', 'Pt2', 'Pt3']);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    const rA = reperes(bots);
    const wA = await lancer([B.Pt1], 'ciel', 51);
    const rB = reperes(bots);
    const wB = await lancer([B.Pt2, B.Pt3], 'toits', 52);
    check(await attendreDebut([B.Pt1], rA) && await attendreDebut([B.Pt2, B.Pt3], rB), 'P8 deux parties');
    await aller(wB, 'Pt3', cibles('Pt3'), 1);
    const ta = B.Pt1.titres.length;
    check(await saidSoon(B.Pt1, /Parkour et Dropper : Temps écoulé : arrêté au niveau 1 sur 5\./, rA.Pt1, 75000), 'P8 seul, temps écoulé : « Temps écoulé : arrêté au niveau 1 sur 5. »', B.Pt1.inbox.slice(rA.Pt1).join(' | '));
    check(titre(B.Pt1, /Temps écoulé/, ta), 'P8 titre « Temps écoulé »', B.Pt1.titres.slice(ta).join(' | '));
    check(await saidSoon(B.Pt2, /Parkour et Dropper : Pt3 gagne !/, rB.Pt2, 15000), 'P8 à deux, temps écoulé : le plus avancé gagne', B.Pt2.inbox.slice(rB.Pt2).join(' | '));
    check(said(B.Pt3, /Tu t'es arrêté au point 1 sur \d+, sans chute\./, rB.Pt3), 'P8 bilan « Tu t\'es arrêté au point 1 sur N, sans chute. »', B.Pt3.inbox.slice(rB.Pt3).join(' | '));
    void wA;
    await finPropre('P8', ['Pt1', 'Pt2', 'Pt3'], bots, avant, l0);
  } finally { await remettre(); }
};


// ════════════════════════════════════════════════════════════
//  P9 : retouches du directeur artistique : le compte à rebours (sous-titre, objets), les records effacés
// ════════════════════════════════════════════════════════════
S.P9 = async () => {
  const l0 = logText().length;
  const remettre = await regler({});
  try {
    const { bots, avant } = await preparer(['Pr1']);
    const [A] = bots;
    await depart(A);
    const r = reperes(bots);
    const t0 = A.titres.length;
    const w = await lancer([A], 'jungle', 71);
    await sleep(700);
    const e = etatPk('Pr1');
    check(e && e.depart === false, 'P9 encore au compte à rebours', JSON.stringify(e));
    check(slotId('Pr1', 3) === 'lime_dye' && slotId('Pr1', 5) === 'red_dye' && slotId('Pr1', 8) === 'light_gray_dye', 'P9 objets donnés dès le compte à rebours', rcon('data get entity Pr1 Inventory'));
    check(await titreSoon(A, /Parkour · La Jungle/, t0, 12000), 'P9 sous-titre du compte à rebours « Parkour · La Jungle »', A.titres.slice(t0).join(' | '));
    check(await attendreDebut([A], r), 'P9 départ');
    const f = await toutFinir(w, 'Pr1');
    check(f.temps > 0, 'P9 jungle finie', JSON.stringify(f));
    const uu = uuidOf('Pr1');
    const s = await compteurs(uu, 'mj.parkour.meilleur-temps-jungle');
    check(s['mj.parkour.meilleur-temps-jungle'] === f.temps, 'P9 record de la jungle gardé', JSON.stringify(s));
    check(/Carte inconnue/.test(rcon('leqg minijeux records effacer lune')), 'P9 carte inconnue refusée');
    const rep = rcon('leqg minijeux records effacer jungle');
    check(/record(s)? effacé/.test(rep) || /records effacés/.test(rep), 'P9 « leqg minijeux records effacer jungle »', rep);
    const s2 = await compteurs(uu);
    check(!s2['mj.parkour.meilleur-temps-jungle'], 'P9 record de la jungle effacé (fichier)', JSON.stringify(s2));
    check(/Aucun record/.test(rcon('leqg minijeux records effacer jungle')), 'P9 deuxième fois : « Aucun record à effacer. »');
    await finPropre('P9', ['Pr1'], bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  P10 : contre-vérification sceptique
// ════════════════════════════════════════════════════════════
// a. « Cacher les autres » : déconnecté pendant les résultats (le jeu n'est plus prévenu) → revu partout ensuite (vérifié :
//    Paper oublie le « caché » d'un joueur qui se déconnecte ; gardé contre un retour en arrière) ;
// b. quelqu'un qui se connecte au serveur (le Loup-Garou remontre alors tout le monde) ne défait pas le choix ;
// c. tombé dans la lave : « Retour au point » éteint les flammes (les dégâts étaient annulés, pas le feu) ;
// d. seul après un départ pendant le compte à rebours : le titre de fin parle de celui qui est resté.
const voit = (bot, nom) => !!bot.players[nom];
S.P10 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'autres-caches': 'true', 'fin-apres-le-premier-secondes': 60 });
  try {
    // ── a : déconnexion pendant les résultats ──
    const { bots, avant } = await preparer(['Ph1', 'Ph2']);
    const [A, Bb] = bots;
    for (const x of bots) await depart(x);
    let r = reperes(bots);
    let w = await lancer(bots, 'toits', 81);
    check(await attendreDebut(bots, r), 'P10a départ (autres cachés)');
    check(await waitFor(() => !voit(A, 'Ph2') && !voit(Bb, 'Ph1'), 5000, 200), 'P10a les autres cachés (hors de la liste des joueurs)', Object.keys(A.players).join(','));
    await Promise.all([toutFinir(w, 'Ph1'), toutFinir(w, 'Ph2')]);
    check(await waitFor(() => /fin=(?!-)/.test(rcon('mjtest parkour Ph1')), 8000, 200), 'P10a tout le monde arrivé : les résultats', rcon('mjtest parkour Ph1'));
    check(dim('Ph1').startsWith('leqg:partie_parkour_') && !voit(A, 'Ph2'), 'P10a résultats : Ph2 encore caché pour Ph1');
    await quit(Bb);
    await waitFor(() => dim('Ph1') === 'leqg:minijeux', 30000, 500);
    await retour(A);
    const B2 = await join('Ph2');
    check(await waitFor(() => voit(A, 'Ph2') && voit(B2, 'Ph1'), 6000, 200), 'P10a Ph2, parti pendant les résultats, revu par Ph1 en survie', `Ph1 voit : ${Object.keys(A.players).join(',')}`);
    comparerSurvie('Ph2', avant.Ph2, 'P10a');
    comparerSurvie('Ph1', avant.Ph1, 'P10a');
    // ── b, c : une connexion au serveur ne remontre pas les autres ; la lave ──
    for (const x of [A, B2]) await depart(x);
    r = reperes([A, B2]);
    w = await lancer([A, B2], 'volcan', 82);
    check(await attendreDebut([A, B2], r), 'P10b départ');
    check(await waitFor(() => !voit(A, 'Ph2'), 5000, 200), 'P10b Ph2 caché pour Ph1');
    const C = await join('Ph3');
    await sleep(2500);
    check(!voit(A, 'Ph2') && !voit(B2, 'Ph1'), 'P10b quelqu\'un se connecte au serveur : les autres restent cachés', `Ph1 voit : ${Object.keys(A.players).join(',')}`);
    check(/cache=true/.test(rcon('mjtest parkour Ph1')), 'P10b le choix du joueur n\'a pas bougé');
    await quit(C);
    // c : la lave
    const cs = cibles('Ph1');
    await aller(w, 'Ph1', cs, 1);
    const p = pos('Ph1');
    const lx = Math.floor(p.x) + 1; const ly = Math.floor(p.y + 0.01); const lz = Math.floor(p.z);
    rcon(`execute in ${w} run setblock ${lx} ${ly} ${lz} minecraft:lava`, `execute in ${w} run setblock ${lx} ${ly + 1} ${lz} minecraft:air`);
    tp(w, 'Ph1', [lx + 0.5, ly, lz + 0.5]);
    const feu = () => Number((rcon('data get entity Ph1 Fire').match(/: (-?\d+)s/) || [])[1]);
    check(await waitFor(() => feu() > 0, 4000, 100), 'P10c dans la lave : en feu (sans dégâts)', `Fire=${feu()} vie=${vie('Ph1')}`);
    check(vie('Ph1') >= 20, 'P10c aucune blessure dans la lave', String(vie('Ph1')));
    rcon(`execute in ${w} run setblock ${lx} ${ly} ${lz} minecraft:air`);
    await utiliser(A, 3);
    await sleep(300);
    check(feu() <= 0, 'P10c « Retour au point » : plus de flammes', `Fire=${feu()}`);
    rcon(`leqg minijeux arreter tout`);
    await waitFor(() => ['Ph1', 'Ph2'].every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    for (const x of [A, B2]) await retour(x);
    comparerSurvie('Ph1', avant.Ph1, 'P10c');
    for (const x of [A, B2]) await quit(x);
  } finally { await remettre(); }
  // ── d : seul après un départ au compte à rebours ──
  const remettre2 = await regler({});
  try {
    // (Pd1 part, Pd2 reste : avec ces deux pseudos, l'ancien code prenait toujours la fiche de Pd1)
    const { bots, avant } = await preparer(['Pd2', 'Pd1']);
    const [A, Bb] = bots;
    for (const x of bots) await depart(x);
    const r = reperes(bots);
    for (const b of bots) b.chat('/qg rejoindre parkour');
    await sleep(1200);
    rcon('leqg minijeux lancer parkour 83 jungle');
    await waitFor(() => ['Pd1', 'Pd2'].every((n) => /^leqg:partie_parkour_/.test(dim(n) || '')), 60000, 400);
    const w = dim('Pd2');
    check(await retour(Bb), 'P10d Pd1 part pendant le compte à rebours (/survie)');
    comparerSurvie('Pd1', avant.Pd1, 'P10d');
    check(await attendreDebut([A], r), 'P10d départ, seul');
    const t = A.titres.length;
    const f = await toutFinir(w, 'Pd2');
    check(f.temps > 0, 'P10d Pd2 arrivé', JSON.stringify(f));
    check(await saidSoon(A, /Parkour et Dropper : Pd2 est arrivé en \d:\d\d\.\d\d\./, r.Pd2, 8000), 'P10d « Pd2 est arrivé en … »', A.inbox.slice(r.Pd2).join(' | '));
    await sleep(800);
    check(!titre(A, /Temps écoulé/, t) && titre(A, /Arrivé !/, t), 'P10d titre de fin « Arrivé ! » (pas « Temps écoulé » du joueur parti)', A.titres.slice(t).join(' | '));
    await finPropre('P10d', ['Pd2'], [A], avant, l0);
    await quit(Bb);
  } finally { await remettre2(); }
};

(async () => {
  rcon('time set day', 'weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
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
  void stopServer;
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
