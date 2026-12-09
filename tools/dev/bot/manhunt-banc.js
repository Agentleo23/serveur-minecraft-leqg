// Banc du Manhunt (2.18.0), sur la fondation des mini-jeux (voir minijeux-banc.js et parkour-banc.js) :
//   M1 partie de base à deux (rôles, avance, cage, boussole, coureur attrapé, trio supprimé, survie intacte, progrès,
//   stats) ; M2 portails gardés dans le trio, boussole par le portail, chasseur qui réapparaît, End, vrai dragon ;
//   M3 temps limite ; M4 déconnexions (retour à sa place, absence trop longue, forfait) ; M5 /survie à chaque étape ;
//   M6 kill -9 (trio orphelin supprimé au démarrage) ; M7 une seule partie à la fois, deux demandes, leqg reload ;
//   M8 entraînement seul ; M9 8 joueurs, M10 15 joueurs (TPS, mémoire) ; M11 (sceptique) plateforme de l'End d'un
//   chasseur, sortie du Nether au bord, totem, boussole par touche 1-9, fort, absent après la fin, arrêt en préparation.
// Usage : node manhunt-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <M1 M2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de M6).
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
const OUT = path.join(DIR, 'banc-manhunt');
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
/** Les compteurs mj.manhunt.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1, autres = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.manhunt\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  if (autres.length) await waitFor(() => { const x = lire(); return autres.every(([k, m]) => (x[k] || 0) >= m); }, 75000, 1000);
  return lire();
}
const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);

/** Change des réglages de jeux.manhunt (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  manhunt:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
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
  const tag = label.replace(/[^A-Za-z0-9-]/g, '_');
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${tag}`), { margin: marge });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${tag}`), ['last_hurt_by_mob', 'ticks_since_last_hurt_by_mob'], margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} : pas de vol permis en survie`, infos(n));
}
/** Les objets du jeu : rien de tout ça au salon. */
const JEU = /manhunt_boussole|leather_|stone_pickaxe|stone_axe|\bbread\*|crafting_table/;
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'invisibility'), `${label} ${n} au salon : plus d'effet du jeu (invisibilité)`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(!JEU.test(rcon(`mjtest sac ${n}`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole du salon, plus d'objet du jeu`, rcon(`mjtest sac ${n}`));
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
}
const logDepuis = (l0) => logText().slice(l0);
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/Manhunt : |Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|Manhunt : ).*/g) || []).slice(0, 3).join(' | ')]; };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
// ════════════════════════════════════════════════════════════
//  L'état de la partie (mjtest manhunt : vu du serveur)
// ════════════════════════════════════════════════════════════

/** {carte, biome, camp, cage, coureurs, solo, dragon, end, absents, issue, role, vies, dim, morts, tues, lit, boussole, portails} */
function etatMh (n) {
  const r = rcon(`mjtest manhunt ${n}`);
  const m = r.match(/manhunt (carte=.*)/);
  if (!m) return null;
  const o = {};
  for (const kv of m[1].trim().split(/\s+/)) {
    const i = kv.indexOf('=');
    if (i < 0) continue;
    const k = kv.slice(0, i); const v = kv.slice(i + 1);
    o[k] = /^-?\d+$/.test(v) ? Number(v) : v === 'true' ? true : v === 'false' ? false : v;
  }
  if (typeof o.camp === 'string') o.camp = o.camp.split(',').map(Number);
  return o;
}
const sac = (n) => rcon(`mjtest sac ${n}`);
const enPartie = (n) => /^leqg:partie_manhunt_\d+(_nether|_end)?$/.test(dim(n) || '');
const surface = (w) => w.replace(/_(nether|end)$/, '');
/** Les dossiers des mondes de parties de Manhunt sur le disque. */
const trios = () => arenaDirs().filter((d) => d.startsWith('partie_manhunt_'));
const chargés = () => (rcon('mjtest mondes').match(/leqg:partie_manhunt_[a-z0-9_]+/g) || []);
/** Le Manhunt avec ces joueurs (file + lancement admin) ; rend le monde de surface de la partie. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre manhunt');
  await sleep(1200);
  const t0 = Date.now();
  const r = rcon(`leqg minijeux lancer manhunt ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  const ok = await waitFor(() => names.every(enPartie), 120000, 400);
  check(ok, `lancement (${carte}, ${names.length} joueurs) en ${((Date.now() - t0) / 1000).toFixed(1)} s`, r);
  // la partie a commencé (fin du compte à rebours : avant, les joueurs ne bougent pas)
  if (ok) await waitFor(() => { const e = etatMh(names[0]); return e && e.debut === true; }, 60000, 300);
  return ok ? surface(dim(names[0])) : null;
}
/** Les rôles d'après le serveur : {coureurs: [noms], chasseurs: [noms]}. */
function roles (names) {
  const out = { coureurs: [], chasseurs: [] };
  for (const n of names) {
    const e = etatMh(n);
    if (e && e.role === 'coureur') out.coureurs.push(n); else out.chasseurs.push(n);
  }
  return out;
}
const cageOuverte = async (n, ms = 60000) => waitFor(() => { const e = etatMh(n); return e && e.cage === true; }, ms, 400);
/** Le joueur est-il dans la cage (d'après la position du camp) ? */
function dansCage (n, camp) {
  const p = pos(n);
  const dx = p.x - camp[0]; const dz = p.z - camp[2]; const dy = p.y - camp[1];
  return dx >= -3.3 && dx <= 4.3 && dz >= -6.3 && dz <= -2.7 && dy >= 0.4 && dy <= 4;
}
const tuer = (victime, par) => rcon(par ? `damage ${victime} 1000 minecraft:player_attack by ${par}` : `damage ${victime} 1000 minecraft:fall`);
/** Attend que tous soient revenus au salon après une fin de partie. */
const auSalon = (names, ms = 40000) => waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), ms, 500);
/** Le trio n'est plus ni chargé ni sur le disque. */
async function trioSupprime (label, w) {
  const k = w.replace(/^leqg:/, '');
  const ok = await waitFor(() => !chargés().some((x) => x.startsWith(w)) && !trios().some((d) => d === k || d.startsWith(k + '_')), 30000, 500);
  check(ok, `${label} : la surface, le Nether et l'End de la partie sont déchargés et supprimés`, `chargés=${chargés().join(',')} disque=${trios().join(',')}`);
}
/** Les progrès (advancements) d'un joueur, tels qu'écrits sur le disque. */
function progres (n) {
  rcon(`save-all flush`);
  const u = uuidOf(n);
  const f = path.join(DIR, 'world/players/advancements', `${u}.json`);
  if (!fs.existsSync(f)) return '{}';
  const o = JSON.parse(fs.readFileSync(f, 'utf8'));
  delete o.DataVersion;
  return JSON.stringify(Object.keys(o).sort().map((k) => [k, o[k].done]));
}
async function finDePartie (label, names, bots, avant, l0, w, pros) {
  check(await auSalon(names), `${label} : tout le monde revient au salon`, names.map((n) => `${n}=${dim(n)}`).join(' '));
  for (const n of names) propreAuSalon(n, label);
  if (w) await trioSupprime(label, w);
  for (const b of bots) await retour(b);
  for (const n of names) comparerSurvie(n, avant[n], label);
  if (pros) for (const n of names) check(progres(n) === pros[n], `${label} ${n} : progrès de survie identiques (aucun gagné aux mini-jeux)`);
  const [ok, err] = sansErreur(l0);
  check(ok, `${label} : aucune erreur dans la console`, err);
}
async function boussole (bot) {
  const t = bot.actionBars.length;
  const slot = (() => { for (let k = 0; k < 9; k++) if (slotId(bot.username, k) === 'compass') return k; return 8; })();
  bot.setQuickBarSlot(slot);
  await sleep(300);
  bot.activateItem();
  await sleep(150);
  bot.deactivateItem();
  await waitFor(() => bot.actionBars.length > t, 3000, 100);
  return bot.actionBars.slice(t).join(' | ');
}
/**
 * Fait sortir le joueur du portail où il vient d'arriver (comme un vrai joueur qui fait un pas) : le jeu ne le renvoie
 * par un autre portail qu'une fois sorti du premier.
 */
async function sortir (n) {
  const w = dim(n); const p = pos(n);
  const x = Math.floor(p.x); const y = Math.floor(p.y); const z = Math.floor(p.z);
  const libre = (a, b, c) => /passed/.test(rcon(`execute in ${w} if block ${a} ${b} ${c} minecraft:air`));
  for (const [dx, dz] of [[0, 3], [0, -3], [3, 0], [-3, 0], [3, 3], [-3, -3], [0, 4], [4, 0], [0, -4], [-4, 0]]) {
    if (libre(x + dx, y, z + dz) && libre(x + dx, y + 1, z + dz) && !libre(x + dx, y - 1, z + dz)) {
      rcon(`execute in ${w} run tp ${n} ${x + dx + 0.5} ${y} ${z + dz + 0.5}`);
      await sleep(1500);
      return true;
    }
  }
  rcon(`execute in ${w} run fill ${x - 1} ${y - 1} ${z + 3} ${x + 1} ${y - 1} ${z + 5} minecraft:netherrack`,
    `execute in ${w} run fill ${x - 1} ${y} ${z + 3} ${x + 1} ${y + 2} ${z + 5} minecraft:air`,
    `execute in ${w} run tp ${n} ${x + 0.5} ${y} ${z + 4.5}`);
  await sleep(1500);
  return false;
}
/** Un vrai portail du Nether (ou de l'End) sous les pieds du joueur, une fois sorti de celui d'où il arrive. */
async function portail (n, type) {
  await sortir(n);
  return rcon(`mjtest manhunt ${n} portail ${type}`);
}
const avancer = (n, sec) => rcon(`mjtest manhunt ${n} avancer ${sec}`);

const S = {};

// ── M1 : deux joueurs, la partie de base : rôles, avance (cage, aveuglés), boussole, coureur attrapé → chasseurs ──
S.M1 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 15 });
  try {
    const { bots, avant } = await preparer(['Ma1', 'Ma2'], ['Ma1']);
    const pros = { Ma1: progres('Ma1'), Ma2: progres('Ma2') };
    for (const b of bots) await depart(b);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'plaines', 11);
    if (!w) return;
    const mondes = chargés();
    check(mondes.includes(w) && mondes.includes(`${w}_nether`) && mondes.includes(`${w}_end`), 'M1 trio créé : surface, Nether, End', mondes.join(','));
    check(trios().length === 3, 'M1 trois dossiers de monde pour la partie', trios().join(','));
    const ro = roles(['Ma1', 'Ma2']);
    check(ro.coureurs.length === 1 && ro.chasseurs.length === 1, 'M1 un coureur, un chasseur', JSON.stringify(ro));
    const C = ro.coureurs[0]; const H = ro.chasseurs[0];
    const BC = bots.find((b) => b.username === C); const BH = bots.find((b) => b.username === H);
    const e = etatMh(H);
    check(e.carte === 'plaines' && e.bonpaysage === true, 'M1 paysage des Plaines trouvé', JSON.stringify(e));
    check(await saidSoon(BC, /Tu es coureur\./, r0[C], 8000), 'M1 le coureur sait qu\'il court', BC.inbox.slice(r0[C]).join(' | '));
    check(await saidSoon(BH, new RegExp(`Tu es chasseur\\. Attrape ${C}`), r0[H], 8000), 'M1 le chasseur sait qui attraper', BH.inbox.slice(r0[H]).join(' | '));
    check(await waitFor(() => aEffet(H, 'blindness'), 15000, 300), 'M1 chasseur aveuglé pendant l\'avance', effets(H));
    check(!aEffet(C, 'blindness'), 'M1 coureur pas aveuglé');
    check(dansCage(H, e.camp), 'M1 chasseur dans sa cage', `${JSON.stringify(pos(H))} camp=${e.camp}`);
    check(!hasItem(H, 'minecraft:compass'), 'M1 pas de boussole pendant l\'avance');
    // retouches du directeur artistique : pseudos cachés pendant l'avance, couleurs des équipes (Tab), compte à rebours
    const tm = () => BH.teamMap && BH.teamMap[C];
    check(await waitFor(() => tm() && tm().team === 'mh_coureurs', 4000, 200), 'M1 le coureur est dans l\'équipe des coureurs (couleur dans Tab)', JSON.stringify(tm() && { t: tm().team, c: tm().color }));
    check(tm() && tm().nameTagVisibility === 'never', 'M1 pendant l\'avance, pas de pseudo au-dessus des têtes', tm() && tm().nameTagVisibility);
    check(BH.teamMap[H] && BH.teamMap[H].team === 'mh_chasseurs', 'M1 le chasseur dans l\'équipe des chasseurs');
    // la balise du camp : on ne la casse pas
    const balise = () => /Test passed/.test(rcon(`execute in ${w} if block ${e.camp[0]} ${e.camp[1]} ${e.camp[2]} minecraft:beacon`));
    const fer = () => /Test passed/.test(rcon(`execute in ${w} if block ${e.camp[0]} ${e.camp[1] - 1} ${e.camp[2]} minecraft:iron_block`));
    check(balise() && fer(), 'M1 la balise du camp et son fer sont là');
    rcon(`execute in ${w} run tp ${C} ${e.camp[0] + 0.5} ${e.camp[1] + 1} ${e.camp[2] + 2.5} 180 60`);
    await sleep(1200);
    try { await Promise.race([BC.dig(BC.blockAt(new Vec3(e.camp[0], e.camp[1], e.camp[2]))), sleep(9000)]); } catch (err) { /* refusé */ }
    await sleep(800);
    check(balise() && fer(), 'M1 le coureur ne casse pas la balise du camp', `balise=${balise()} fer=${fer()}`);
    // il essaie de sortir : il reste dans la cage
    BH.setControlState('forward', true); BH.setControlState('sprint', true); BH.setControlState('jump', true);
    await sleep(2500);
    BH.clearControlStates();
    await sleep(500);
    check(dansCage(H, e.camp) && enPartie(H), 'M1 le chasseur ne sort pas de la cage avant l\'heure', JSON.stringify(pos(H)));
    check(mode(C) === 0 && mode(H) === 0, 'M1 tout le monde en survie', `${mode(C)} ${mode(H)}`);
    // le coureur fuit (200 blocs à l'est)
    const pc = pos(C);
    rcon(`execute in ${w} run spreadplayers ${Math.round(pc.x + 200)} ${Math.round(pc.z)} 0 5 false ${C}`);
    check(await cageOuverte(H, 40000), 'M1 la cage s\'ouvre à la fin de l\'avance');
    check(titre(BH, /La cage s'ouvre/, 0) && titre(BH, /"text":"3"|\b3\b/, 0), 'M1 compte à rebours en grand pour les chasseurs', BH.titres.slice(-8).join(' | '));
    check(titre(BC, /Fuis/, 0), 'M1 « Fuis ! N s d\'avance » pour le coureur', BC.titres.slice(-8).join(' | '));
    check(await waitFor(() => tm() && tm().nameTagVisibility === 'always', 3000, 200), 'M1 cage ouverte : les pseudos reviennent', tm() && tm().nameTagVisibility);
    check(await saidSoon(BH, /Les chasseurs sont lâchés|À la chasse/, r0[H], 5000) || titre(BH, /chasse|lâchés/i, 0), 'M1 annonce de l\'ouverture');
    check(await waitFor(() => hasItem(H, 'minecraft:compass'), 5000, 200), 'M1 boussole du chasseur donnée');
    check(/compass\*1\[[^\]]*manhunt_boussole/.test(sac(H)), 'M1 c\'est la boussole du chasseur (marquée)', sac(H));
    check(!aEffet(H, 'blindness'), 'M1 le chasseur y voit de nouveau', effets(H));
    const ab = await boussole(BH);
    check(new RegExp(`${C}.*(à environ \\d+ blocs|tout près)`).test(ab), 'M1 clic droit : la boussole montre le coureur et sa distance', ab);
    const eb = etatMh(H);
    check(typeof eb.boussole === 'string' && eb.boussole.startsWith(w.replace(/^leqg:/, 'leqg_') + ':'), 'M1 l\'aiguille vise le coureur (aimant posé dans le monde de la partie)', eb.boussole);
    const [bx, , bz] = eb.boussole.split(':')[1].split(',').map(Number);
    const p2 = pos(C);
    check(Math.hypot(bx - p2.x, bz - p2.z) < 4, 'M1 l\'aiguille pointe sur la position du coureur', `${eb.boussole} vs ${p2.x},${p2.z}`);
    // jeter la boussole : refusé
    rcon(`execute as ${H} run clear ${H} minecraft:dirt`);
    // le chasseur attrape le coureur
    const t = BH.inbox.length;
    tuer(C, H);
    check(await waitFor(() => { const x = etatMh(H); return x && x.issue && x.issue !== '-'; }, 8000, 200) || dim(H) === 'leqg:minijeux', 'M1 coureur attrapé : la partie est jouée');
    check(await saidSoon(BH, /chasseurs gagnent|Le coureur est attrapé/i, t, 8000) || titre(BH, /chasseurs gagnent/i, 0), 'M1 « Les chasseurs gagnent »', BH.inbox.slice(t).join(' | ') + ' // ' + BH.titres.slice(-4).join(' | '));
    check(said(BH, /Plus aucun coureur en course/, t) && !said(BH, /1 coureur en course/, t), 'M1 le compte des coureurs est juste après l\'élimination', BH.inbox.slice(t).join(' | '));
    check(await saidSoon(BH, /Victoire !.*Ta partie \(chasseur\)/, t, 6000) && said(BC, /Défaite\..*Ta partie \(coureur\).*attrapé au bout de/, t - 50), 'M1 bilan : victoire ou défaite selon le rôle, temps du coureur', BH.inbox.slice(t).concat(BC.inbox.slice(-4)).join(' | '));
    check(said(BH, new RegExp(`Meilleur chasseur : ${H}`), t), 'M1 bilan : le meilleur chasseur', BH.inbox.slice(t).join(' | '));
    check(await waitFor(() => BH.barresVues.some((x) => /Victoire des chasseurs/.test(x)), 4000, 200), 'M1 pendant les résultats, la barre passe au message de fin', BH.barresVues.slice(-3).join(' | '));
    check(mode(C) === 3 || dim(C) === 'leqg:minijeux', 'M1 le coureur attrapé regarde la fin en spectateur', String(mode(C)));
    const uH = uuidOf(H); const uC = uuidOf(C);
    await finDePartie('M1', ['Ma1', 'Ma2'], bots, avant, l0, w, pros);
    const sh = await compteurs(uH, 'mj.manhunt.victoires-chasseur');
    check(sh['mj.manhunt.victoires-chasseur'] >= 1 && sh['mj.manhunt.kills-coureur'] >= 1 && sh['mj.manhunt.parties'] >= 1, 'M1 stats du chasseur (victoire, coureur attrapé, partie)', JSON.stringify(sh));
    const sc = await compteurs(uC, 'mj.manhunt.morts');
    check(sc['mj.manhunt.morts'] >= 1 && !sc['mj.manhunt.victoires-coureur'], 'M1 stats du coureur (une mort, pas de victoire)', JSON.stringify(sc));
    for (const b of bots) await quit(b);
  } finally { await remettre(); }
};

// ── M2 : trois joueurs : portails dans le trio, boussole par le portail, chasseur tué qui réapparaît, End, dragon ──
S.M2 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 5, coureurs: 1 });
  try {
    const names = ['Mb1', 'Mb2', 'Mb3'];
    const { bots, avant } = await preparer(names);
    for (const b of bots) await depart(b);
    const w = await lancer(bots, 'foret', 12);
    if (!w) return;
    const ro = roles(names);
    check(ro.coureurs.length === 1 && ro.chasseurs.length === 2, 'M2 un coureur, deux chasseurs', JSON.stringify(ro));
    const C = ro.coureurs[0]; const [H1, H2] = ro.chasseurs;
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    check(await cageOuverte(H1, 40000), 'M2 cage ouverte');
    // un chasseur tué par le coureur réapparaît au camp avec sa boussole
    const e0 = etatMh(H1);
    tuer(H1, C);
    check(await waitFor(() => { const e = etatMh(H1); return e && e.morts === 1; }, 6000, 200), 'M2 mort du chasseur comptée', JSON.stringify(etatMh(H1)));
    const bRea = etatMh(H1).boussole;
    check(typeof bRea === 'string' && bRea !== 'rien' && bRea !== '-', 'M2 réapparu : la boussole est déjà pointée (aimantée)', bRea);
    await sleep(1500);
    check(mode(H1) === 0 && dim(H1) === w, 'M2 le chasseur réapparaît (survie, même monde)', `${mode(H1)} ${dim(H1)}`);
    const p1 = pos(H1);
    check(Math.hypot(p1.x - e0.camp[0], p1.z - e0.camp[2]) < 12, 'M2 réapparu au camp (pas de lit)', JSON.stringify(p1));
    check(/manhunt_boussole/.test(sac(H1)), 'M2 il garde sa boussole', sac(H1));
    check(etatMh(C).tues === 1, 'M2 le coureur a tué un chasseur', JSON.stringify(etatMh(C)));
    // le coureur prend un vrai portail du Nether
    await portail(C, 'nether');
    check(await waitFor(() => dim(C) === `${w}_nether`, 20000, 300), 'M2 portail du Nether : le coureur arrive dans le Nether DE LA PARTIE', dim(C));
    check(dim(C) !== 'minecraft:the_nether', 'M2 jamais dans le Nether de la survie');
    await sleep(1000);
    const eC = etatMh(C);
    check(eC.portails >= 1, 'M2 portail du coureur noté', JSON.stringify(eC));
    check(await saidSoon(B[H2], new RegExp(`${C} entre dans le Nether`), 0, 4000), 'M2 alerte : « X entre dans le Nether »', B[H2].inbox.slice(-5).join(' | '));
    check(titre(B[H2], /Nether !/, 0), 'M2 alerte en grand pour les chasseurs (titre « Nether ! »)', B[H2].titres.slice(-4).join(' | '));
    const ab = await boussole(B[H2]);
    check(/dans le Nether : la boussole montre son portail/.test(ab), 'M2 boussole : le coureur est dans le Nether, elle montre son portail', ab);
    // le chasseur le suit par le même chemin : un portail dans la surface de la partie
    await portail(H2, 'nether');
    check(await waitFor(() => dim(H2) === `${w}_nether`, 20000, 300), 'M2 le chasseur le suit dans le Nether de la partie', dim(H2));
    await sleep(800);
    const ab2 = await boussole(B[H2]);
    check(new RegExp(`${C}.*(à environ|tout près)`).test(ab2), 'M2 même dimension : la boussole montre le coureur', ab2);
    // retour par le portail du Nether : la surface de la partie
    await portail(C, 'nether');
    check(await waitFor(() => dim(C) === w, 20000, 300), 'M2 retour du Nether : la surface DE LA PARTIE', dim(C));
    // l'End : un vrai portail de l'End
    await portail(C, 'end');
    check(await waitFor(() => dim(C) === `${w}_end`, 20000, 300), 'M2 portail de l\'End : l\'End DE LA PARTIE', dim(C));
    check(dim(C) !== 'minecraft:the_end', 'M2 jamais dans l\'End de la survie');
    await sleep(2000);
    const pe = pos(C);
    check(/obsidian/.test(rcon(`execute in ${w}_end run data get block ${Math.floor(pe.x)} ${Math.floor(pe.y) - 1} ${Math.floor(pe.z)}`)) || /Test passed/.test(rcon(`execute in ${w}_end if block ${Math.floor(pe.x)} ${Math.floor(pe.y) - 1} ${Math.floor(pe.z)} minecraft:obsidian`)), 'M2 arrivée sur la plateforme d\'obsidienne', JSON.stringify(pe));
    check(etatMh(C).end === true, 'M2 « quelqu\'un dans l\'End » noté');
    check(await titreSoon(B[H1], /L'End !/, 0, 3000), 'M2 alerte en grand : « L\'End ! » pour les chasseurs', B[H1].titres.slice(-4).join(' | '));
    check(titre(B[C], /Le dragon t'attend/, 0), 'M2 le coureur : « L\'End / Le dragon t\'attend »');
    // le vrai dragon
    let dr = '';
    await waitFor(() => /dragon tue/.test(dr = rcon(`mjtest manhunt ${C} dragon`)) || /present=true/.test(dr), 30000, 2000);
    check(/dragon tue/.test(dr), 'M2 le vrai dragon de l\'End de la partie est là et meurt sous les coups du coureur', dr);
    const t = B[H1].inbox.length;
    check(await waitFor(() => { const e = etatMh(C); return (e && e.issue === 'COUREURS') || dim(C) === 'leqg:minijeux'; }, 15000, 300), 'M2 dragon mort : les coureurs gagnent', JSON.stringify(etatMh(C)));
    check(await saidSoon(B[H1], /dragon est mort|coureurs? gagnen?t?/i, t, 8000) || titre(B[H1], /Dragon|gagne/i, 0), 'M2 annonce de la victoire du coureur', B[H1].inbox.slice(t).join(' | '));
    const uC = uuidOf(C);
    const tFin = Date.now();
    check(await auSalon(names), 'M2 retour au salon');
    check(Date.now() - tFin >= 12000, 'M2 les résultats durent assez pour voir mourir le dragon (15 s)', `${Date.now() - tFin} ms`);
    await finDePartie('M2', names, bots, avant, l0, w);
    // la barre « Ender Dragon » vue dans l'End ne suit pas le coureur au salon puis en survie
    check(B[C].barresVues.some((x) => /dragon/i.test(x)), 'M2 barre du dragon vue dans l\'End', B[C].barresVues.slice(-6).join(' | '));
    check(!titresBarres(B[C]).some((x) => /dragon/i.test(x)), 'M2 de retour en survie : plus de barre « Ender Dragon »', titresBarres(B[C]).join(' | '));
    const sc = await compteurs(uC, 'mj.manhunt.dragons');
    check(sc['mj.manhunt.victoires-coureur'] >= 1 && sc['mj.manhunt.dragons'] >= 1 && sc['mj.manhunt.meilleur-temps-dragon'] > 0, 'M2 stats du coureur (victoire, dragon, meilleur temps)', JSON.stringify(sc));
    for (const b of bots) await quit(b);
  } finally { await remettre(); }
};

// ── M3 : le temps limite : le dragon a tenu, les chasseurs gagnent ──
S.M3 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 5, 'temps-limite-minutes': 10 });
  try {
    const names = ['Mc1', 'Mc2'];
    const { bots, avant } = await preparer(names);
    for (const b of bots) await depart(b);
    const w = await lancer(bots, 'nord', 13);
    if (!w) return;
    const ro = roles(names);
    const H = ro.chasseurs[0];
    check(await cageOuverte(H, 40000), 'M3 cage ouverte');
    check(etatMh(H).carte === 'nord', 'M3 Grand Nord', JSON.stringify(etatMh(H)));
    const t = bots[0].inbox.length;
    avancer(H, 600);
    check(await waitFor(() => dim(H) === 'leqg:minijeux' || /TEMPS|CHASSEURS/.test(String(etatMh(H) && etatMh(H).issue)) || said(bots[0], /dragon a tenu|chasseurs gagnent/i, t), 12000, 300), 'M3 au bout du temps limite, la partie s\'arrête');
    check(await saidSoon(bots[0], /dragon a tenu|chasseurs gagnent/i, t, 8000) || titre(bots[0], /chasseurs gagnent/i, 0), 'M3 « Le dragon a tenu : les chasseurs gagnent »', bots[0].inbox.slice(t).join(' | '));
    const uH = uuidOf(H);
    await finDePartie('M3', names, bots, avant, l0, w);
    const sh = await compteurs(uH, 'mj.manhunt.victoires-chasseur');
    check(sh['mj.manhunt.victoires-chasseur'] >= 1, 'M3 victoire du chasseur comptée', JSON.stringify(sh));
    for (const b of bots) await quit(b);
  } finally { await remettre(); }
};

// ── M4 : déconnexions : reconnexion à sa place, absence trop longue, chasseur parti (forfait) ──
S.M4 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 5, 'absence-secondes': 20, coureurs: 1 });
  try {
    const names = ['Md1', 'Md2', 'Md3'];
    const { bots, avant } = await preparer(names);
    for (const b of bots) await depart(b);
    const w = await lancer(bots, 'montagnes', 14);
    if (!w) return;
    const ro = roles(names);
    const C = ro.coureurs[0]; const [H1, H2] = ro.chasseurs;
    let B = Object.fromEntries(bots.map((b) => [b.username, b]));
    check(await cageOuverte(H1, 40000), 'M4 cage ouverte');
    // le coureur ramasse des choses, puis se déconnecte
    rcon(`give ${C} minecraft:oak_log 7`, `give ${C} minecraft:iron_ingot 3`);
    await sleep(800);
    const pAvant = pos(C);
    await quit(B[C]);
    check(await waitFor(() => etatMh(H1) && etatMh(H1).absents === 1, 5000, 200), 'M4 coureur déconnecté : il garde sa place (absent)', JSON.stringify(etatMh(H1)));
    const ab = await boussole(B[H1]);
    check(/déconnecté/.test(ab), 'M4 boussole : « (déconnecté) »', ab);
    await sleep(3000);
    B[C] = await join(C);
    check(await saidSoon(B[C], /Ta partie .*Manhunt t'attend/, 0, 8000), 'M4 à la connexion : « Ta partie de Manhunt t\'attend »', B[C].inbox.join(' | '));
    check(await waitFor(() => dim(C) === w, 25000, 300), 'M4 reconnecté : ramené tout seul dans la partie', dim(C));
    check(await saidSoon(B[C], /Te revoilà/, 0, 5000), 'M4 « Te revoilà »');
    const pApres = pos(C);
    check(Math.hypot(pApres.x - pAvant.x, pApres.z - pAvant.z) < 2, 'M4 à sa place', `${JSON.stringify(pAvant)} → ${JSON.stringify(pApres)}`);
    check(hasItem(C, 'minecraft:oak_log') && hasItem(C, 'minecraft:iron_ingot'), 'M4 avec ses affaires de la partie');
    check(etatMh(C).role === 'coureur' && etatMh(H1).absents === 0, 'M4 toujours coureur, plus absent');
    // un chasseur part pour de bon : la partie continue
    await quit(B[H2]);
    await sleep(23000);
    check(enPartie(C) && enPartie(H1), 'M4 un chasseur parti : la partie continue', `${dim(C)} ${dim(H1)}`);
    // le coureur part trop longtemps : les chasseurs gagnent
    const t = B[H1].inbox.length;
    await quit(B[C]);
    check(await saidSoon(B[H1], new RegExp(`${C} n'est pas revenu à temps`), t, 30000), 'M4 « X n\'est pas revenu à temps »', B[H1].inbox.slice(t).join(' | '));
    check(await saidSoon(B[H1], /chasseurs gagnent|attrapé/i, t, 8000) || titre(B[H1], /chasseurs gagnent/i, 0), 'M4 les chasseurs gagnent');
    check(await auSalon([H1]), 'M4 retour au salon');
    await trioSupprime('M4', w);
    for (const n of [C, H2]) {
      B[n] = await join(n);
      check(await waitFor(() => ['leqg:minijeux', 'minecraft:overworld'].includes(dim(n)), 15000, 300), `M4 ${n}, revenu après la fin : hors de la partie`, dim(n));
    }
    for (const n of names) { if (dim(n) !== 'minecraft:overworld') await retour(B[n]); }
    for (const n of names) comparerSurvie(n, avant[n], 'M4');
    for (const n of names) check(!/oak_log 7|iron_ingot/.test(rcon(`data get entity ${n} Inventory`)) || n !== C, `M4 ${n} : rien de la partie n'est revenu en survie`);
    const [ok, err] = sansErreur(l0); check(ok, 'M4 aucune erreur', err);
    for (const n of names) await quit(B[n]);
  } finally { await remettre(); }
  // forfait : le seul chasseur part
  const l1 = logText().length;
  const remettre2 = await regler({ 'avance-secondes': 5, 'absence-secondes': 0 });
  try {
    const names = ['Md4', 'Md5'];
    const { bots, avant } = await preparer(names);
    for (const b of bots) await depart(b);
    const w = await lancer(bots, 'desert', 15);
    if (!w) return;
    const ro = roles(names);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    const C = ro.coureurs[0]; const H = ro.chasseurs[0];
    check(etatMh(C).carte === 'desert', 'M4 Terres brûlées');
    // pendant l'avance (la partie a commencé ; avant, au compte à rebours, elle serait annulée)
    check(await waitFor(() => etatMh(C) && etatMh(C).debut === true && etatMh(C).cage === false, 20000, 200), 'M4 l\'avance a commencé');
    const t = B[C].inbox.length;
    await retour(B[H]);
    comparerSurvie(H, avant[H], 'M4 forfait (le chasseur rentre en survie pendant l\'avance)');
    check(await saidSoon(B[C], /chasseurs sont partis|coureur gagne/i, t, 10000) || titre(B[C], /gagne/i, 0), 'M4 forfait des chasseurs : le coureur gagne', B[C].inbox.slice(t).join(' | '));
    await finDePartie('M4 forfait', [C], [B[C]], avant, l1, w);
    for (const b of bots) await quit(b);
  } finally { await remettre2(); }
};

// ── M5 : /survie à chaque étape (préparation, avance, jeu, résultats) ──
S.M5 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 8, coureurs: 1 });
  try {
    const names = ['Me1', 'Me2', 'Me3', 'Me4'];
    const { bots, avant } = await preparer(names, ['Me1']);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const b of bots) await depart(b);
    for (const b of bots) b.chat('/qg rejoindre manhunt');
    await sleep(1200);
    rcon('leqg minijeux lancer manhunt 16 plaines');
    // pendant la préparation (le monde se crée, on cherche le départ)
    await sleep(300);
    check(await retour(B.Me4), 'M5 /survie pendant la préparation');
    comparerSurvie('Me4', avant.Me4, 'M5 préparation');
    check(await waitFor(() => ['Me1', 'Me2', 'Me3'].every((n) => enPartie(n) && etatMh(n) && etatMh(n).role !== '-'), 120000, 400), 'M5 la partie est lancée sans Me4', rcon('mjtest manhunt Me1'));
    const w = surface(dim('Me1'));
    const ro = roles(['Me1', 'Me2', 'Me3']);
    check(ro.coureurs.length === 1, 'M5 un coureur', JSON.stringify(ro) + ' ' + rcon('mjtest manhunt Me1') + ' ' + rcon('mjtest manhunt Me2'));
    // pendant l'avance : un chasseur
    const Ha = ro.chasseurs[0];
    check(await retour(B[Ha]), 'M5 /survie pendant l\'avance (chasseur)');
    comparerSurvie(Ha, avant[Ha], 'M5 avance');
    const Hb = ro.chasseurs[1]; const C = ro.coureurs[0];
    check(await cageOuverte(Hb, 30000), 'M5 cage ouverte', JSON.stringify({ Ha, Hb, C, e: etatMh(Hb), ro }));
    // pendant le jeu : le coureur prend un portail puis rentre en survie depuis le Nether
    await portail(C, 'nether');
    await waitFor(() => dim(C) === `${w}_nether`, 20000, 300);
    check(dim(C) === `${w}_nether`, 'M5 coureur dans le Nether de la partie');
    rcon(`give ${C} minecraft:diamond 5`);
    const t = B[Hb].inbox.length;
    check(await retour(B[C]), 'M5 /survie depuis le Nether de la partie');
    comparerSurvie(C, avant[C], 'M5 jeu (depuis le Nether)');
    check(!hasItem(C, 'minecraft:diamond'), 'M5 les diamants de la partie ne viennent pas en survie');
    check(await saidSoon(B[Hb], /chasseurs gagnent|attrapé|abandonne|quitte/i, t, 8000), 'M5 le seul coureur parti : la partie se termine', B[Hb].inbox.slice(t).join(' | '));
    // pendant les résultats
    await sleep(1000);
    if (enPartie(Hb)) { check(await retour(B[Hb]), 'M5 /survie pendant les résultats'); } else check(true, 'M5 (résultats déjà finis)');
    comparerSurvie(Hb, avant[Hb], 'M5 résultats');
    check(/barres=0/.test(infos(Hb)), 'M5 plus de barre du jeu en survie', infos(Hb));
    await trioSupprime('M5', w);
    const [ok, err] = sansErreur(l0); check(ok, 'M5 aucune erreur', err);
    for (const b of bots) await quit(b);
  } finally { await remettre(); }
};

// ── M6 : kill -9 en pleine partie : le trio orphelin est supprimé au démarrage, la survie est intacte ──
S.M6 = async () => {
  const remettre = await regler({ 'avance-secondes': 5 });
  const names = ['Mf1', 'Mf2'];
  const { bots, avant } = await preparer(names, ['Mf1']);
  for (const b of bots) await depart(b);
  const w = await lancer(bots, 'foret', 17);
  await remettre();
  if (!w) return;
  const C = roles(names).coureurs[0];
  await cageOuverte(names[0], 30000);
  await portail(C, 'nether');
  await waitFor(() => dim(C) === `${w}_nether`, 20000, 300);
  rcon(`give ${C} minecraft:diamond 9`, 'save-all flush');
  await sleep(1500);
  check(trios().length === 3, 'M6 trois mondes de la partie sur le disque avant le plantage', trios().join(','));
  for (const b of bots) b.end && b.end();
  kill9();
  await sleep(1500);
  check(trios().length === 3, 'M6 après kill -9 : les mondes sont restés sur le disque (orphelins)', trios().join(','));
  start();
  rcon('execute in minecraft:overworld run forceload add 296 296 324 324');
  check(trios().length === 0, 'M6 au redémarrage : le trio orphelin est supprimé', trios().join(','));
  check(!chargés().length, 'M6 aucun monde de partie chargé', chargés().join(','));
  const l0 = logText().length;
  const B = {};
  for (const n of names) {
    B[n] = await join(n);
    check(await waitFor(() => dim(n) === 'minecraft:overworld', 15000, 300), `M6 ${n} reconnecté : retour en survie`, dim(n));
  }
  for (const n of names) comparerSurvie(n, avant[n], 'M6');
  check(!hasItem(C, 'minecraft:diamond'), 'M6 rien de la partie en survie');
  const [ok, err] = sansErreur(l0); check(ok, 'M6 aucune erreur', err);
  for (const n of names) await quit(B[n]);
};

// ── M7 : une seule partie à la fois, deux demandes en même temps, leqg reload pendant la partie ──
S.M7 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 5 });
  try {
    const names = ['Mg1', 'Mg2', 'Mg3', 'Mg4'];
    const { bots, avant } = await preparer(names);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const b of bots) await depart(b);
    for (const b of bots) b.chat('/qg rejoindre manhunt');
    await sleep(1200);
    // deux lancements demandés en même temps
    const r1 = rcon('leqg minijeux lancer manhunt 18 plaines', 'leqg minijeux lancer manhunt 19 nord');
    await sleep(8000);
    const parties = new Set(names.filter(enPartie).map((n) => surface(dim(n))));
    check(parties.size === 1, 'M7 deux demandes en même temps : une seule partie de Manhunt', `${[...parties].join(',')} // ${r1}`);
    check(trios().length === 3, 'M7 un seul trio de mondes', trios().join(','));
    const w = [...parties][0];
    const dedans = names.filter(enPartie);
    const dehors = names.filter((n) => !enPartie(n));
    if (dehors.length) {
      const t = B[dehors[0]].inbox.length;
      B[dehors[0]].chat('/qg rejoindre manhunt');
      rcon('leqg minijeux lancer manhunt 20 nord');
      await sleep(3000);
      check(!enPartie(dehors[0]) && trios().length === 3, 'M7 une deuxième partie est refusée tant que la première tourne', B[dehors[0]].inbox.slice(t).join(' | '));
    } else check(true, 'M7 (tout le monde est dans la même partie)');
    await cageOuverte(dedans[0], 30000);
    const e1 = etatMh(dedans[0]);
    rcon('leqg reload');
    await sleep(3000);
    const e2 = etatMh(dedans[0]);
    check(e2 && e2.carte === e1.carte && e2.coureurs === e1.coureurs && dedans.every(enPartie), 'M7 leqg reload : la partie continue telle quelle', `${JSON.stringify(e1)} → ${JSON.stringify(e2)}`);
    rcon('leqg minijeux arreter tout');
    check(await auSalon(dedans), 'M7 arrêt par l\'admin : retour au salon');
    await trioSupprime('M7', w);
    for (const b of bots) await retour(b);
    for (const n of names) comparerSurvie(n, avant[n], 'M7');
    const [ok, err] = sansErreur(l0); check(ok, 'M7 aucune erreur', err);
    for (const b of bots) await quit(b);
  } finally { await remettre(); }
};

// ── M8 : seul : l'entraînement (pas de cage, pas de chasseur, rien de compté) ──
S.M8 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'joueurs-min': 1 });
  try {
    const { bots, avant } = await preparer(['Mh1']);
    const [A] = bots;
    await depart(A);
    const u = uuidOf('Mh1');
    const s0 = await compteurs(u);
    const r0 = A.inbox.length;
    const w = await lancer(bots, 'desert', 21);
    if (!w) return;
    const e = etatMh('Mh1');
    check(e.solo === true && e.role === 'coureur', 'M8 seul : coureur, entraînement', JSON.stringify(e));
    check(await saidSoon(A, /entraînement/, r0, 10000), 'M8 « Manhunt · entraînement »', A.inbox.slice(r0).join(' | '));
    await sleep(1500);
    const tab = rcon('mjtest tableau Mh1');
    check(/Entraînement/.test(tab) && !/coureur en course|Tu es coureur/.test(tab), 'M8 le tableau dit « Entraînement » (pas « 1 coureur en course »)', tab);
    await portail('Mh1', 'end');
    check(await waitFor(() => dim('Mh1') === `${w}_end`, 20000, 300), 'M8 l\'End de la partie');
    let dr = '';
    await waitFor(() => /dragon tue/.test(dr = rcon('mjtest manhunt Mh1 dragon')), 30000, 2000);
    check(/dragon tue/.test(dr), 'M8 le dragon tombe', dr);
    check(await saidSoon(A, /dragon est mort|Dragon vaincu/i, r0, 10000) || titre(A, /Dragon vaincu/i, 0), 'M8 « Dragon vaincu »');
    await finDePartie('M8', ['Mh1'], bots, avant, l0, w);
    const s1 = await compteurs(u);
    check(dl(s0, s1, 'mj.manhunt.dragons') === 0 && dl(s0, s1, 'mj.manhunt.victoires-coureur') === 0, 'M8 entraînement : rien de compté', JSON.stringify(s1));
    await quit(A);
  } finally { await remettre(); }
};

// ── M9 : beaucoup de joueurs (8 puis 15) : deux coureurs, chacun sa place, TPS et mémoire ──
async function grande (tag, n, carte, graine) {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 10 });
  try {
    const names = Array.from({ length: n }, (_, i) => `${tag}${String(i + 1).padStart(2, '0')}`);
    const { bots, avant } = await preparer(names);
    for (const b of bots) await depart(b, 12000);
    const memAvant = rcon('mjtest memoire');
    const w = await lancer(bots, carte, graine);
    if (!w) return;
    const ro = roles(names);
    check(ro.coureurs.length === 2 && ro.chasseurs.length === n - 2, `${tag} ${n} joueurs : deux coureurs`, JSON.stringify(ro));
    const e = etatMh(ro.chasseurs[0]);
    check(ro.chasseurs.every((h) => dansCage(h, e.camp)), `${tag} tous les chasseurs dans la cage`, ro.chasseurs.filter((h) => !dansCage(h, e.camp)).join(','));
    const ps = ro.coureurs.map(pos);
    check(ps.every((p) => Math.hypot(p.x - e.camp[0], p.z - e.camp[2]) < 9), `${tag} coureurs sur le camp`);
    check(await cageOuverte(ro.chasseurs[0], 40000), `${tag} cage ouverte`);
    // tout le monde court dans tous les sens 20 s : chargement de chunks
    for (const [i, nm] of names.entries()) rcon(`execute in ${w} run spreadplayers ${e.camp[0] + (i % 4) * 150 - 225} ${e.camp[2] + Math.floor(i / 4) * 150 - 225} 0 10 false ${nm}`);
    await sleep(20000);
    const tps = rcon('tps');
    const m = tps.match(/: ([\d.*]+), /);
    const v = m ? Number(m[1].replace('*', '')) : 0;
    const memPendant = rcon('mjtest memoire');
    check(v >= 18, `${tag} TPS pendant la partie (${n} joueurs dispersés) : ${v}`, tps);
    console.log(`   mémoire avant : ${memAvant} · pendant : ${memPendant}`);
    // un coureur attrapé : l'autre court encore
    tuer(ro.coureurs[0], ro.chasseurs[0]);
    await sleep(1500);
    check(enPartie(ro.coureurs[1]) && !(etatMh(ro.chasseurs[0]).issue || '-').match(/CHASSEURS/), `${tag} un coureur attrapé sur deux : la partie continue`);
    tuer(ro.coureurs[1], ro.chasseurs[1]);
    const t = bots[0].inbox.length;
    check(await saidSoon(bots[0], /chasseurs gagnent|coureurs sont attrapés/i, t, 10000) || titre(bots[0], /chasseurs gagnent/i, 0), `${tag} les deux coureurs attrapés : les chasseurs gagnent`);
    await finDePartie(tag, names, bots, avant, l0, w);
    const memApres = rcon('mjtest memoire');
    console.log(`   mémoire après : ${memApres}`);
    for (const b of bots) await quit(b);
  } finally { await remettre(); }
}
// ── M11 (sceptique 2.18.0) : un chasseur arrivé le premier dans l'End (plateforme), sortie du Nether près de sa
//    bordure (jamais hors de la surface), totem d'immortalité, boussole rangée par une touche 1-9, fort de l'End
//    présent, absent revenu après la fin, partie arrêtée pendant sa préparation ──
S.M11 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'avance-secondes': 5, 'vies-coureur': 2 });
  try {
    const { bots, avant } = await preparer(['Mk1', 'Mk2']);
    for (const b of bots) await depart(b);
    const w = await lancer(bots, 'plaines', 31);
    if (!w) return;
    const ro = roles(['Mk1', 'Mk2']);
    const C = ro.coureurs[0]; const H = ro.chasseurs[0];
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    check(await cageOuverte(H, 30000), 'M11 cage ouverte');
    // le fort (et ses yeux de l'Ender) existe dans le monde de la partie : la partie est gagnable
    const fort = rcon(`execute in ${w} run locate structure minecraft:stronghold`);
    check(/nearest|plus proche|\[-?\d+, ?~?-?\d*/i.test(fort) && !/could not|impossible|no structure/i.test(fort), 'M11 un fort de l\'End existe dans le monde de la partie', fort);

    // 1. le chasseur prend le premier un portail de l'End : plateforme d'obsidienne sous ses pieds, pas dans le vide
    const E = `${w}_end`;
    rcon(`execute in ${E} run forceload add 96 -4 104 4`);
    await sleep(1500);
    rcon(`execute in ${E} run fill 97 47 -3 103 52 3 minecraft:air`);
    check(/passed/.test(rcon(`execute in ${E} if block 100 48 0 minecraft:air`)), 'M11 (avant) pas de plateforme dans l\'End');
    await portail(H, 'end');
    check(await waitFor(() => dim(H) === E, 10000, 250), 'M11 chasseur passé dans l\'End', dim(H));
    await sleep(2500);
    check(/passed/.test(rcon(`execute in ${E} if block 100 48 0 minecraft:obsidian`)), 'M11 chasseur arrivé le premier dans l\'End : plateforme d\'obsidienne', rcon(`execute in ${E} run data get block 100 48 0`));
    const ph = pos(H);
    check(dim(H) === E && ph.y > 45 && enPartie(H), 'M11 chasseur debout sur la plateforme (pas tombé dans le vide)', JSON.stringify(ph));
    rcon(`execute in ${E} run forceload remove 96 -4 104 4`);
    tuer(H);
    await waitFor(() => dim(H) === w, 15000, 300);
    await sleep(2000);

    // 2. coureur au Nether, tout au bord de sa bordure : sa sortie ne tombe jamais hors de la surface
    await portail(C, 'nether');
    const N = `${w}_nether`;
    check(await waitFor(() => dim(C) === N, 10000, 250), 'M11 coureur au Nether', dim(C));
    await sleep(2000);
    const v0 = etatMh(C).vies;
    rcon(`execute in ${N} run forceload add 820 -16 860 16`);
    await sleep(1500);
    rcon(`execute in ${N} run fill 826 69 -4 842 69 4 minecraft:netherrack`, `execute in ${N} run fill 826 70 -4 842 76 4 minecraft:air`,
      `execute in ${N} run tp ${C} 830.5 70 0.5`);
    await sleep(1500);
    rcon(`mjtest manhunt ${C} portail nether`);
    check(await waitFor(() => dim(C) === w, 10000, 250), 'M11 coureur sorti du Nether à x≈833', dim(C));
    await sleep(3000);
    const pc = pos(C);
    const e1 = etatMh(C);
    check(Math.abs(pc.x) <= 6500 && Math.abs(pc.z) <= 6500, `M11 sortie du Nether dans la bordure de la surface (x=${pc.x.toFixed(1)})`, JSON.stringify(pc));
    check(e1 && e1.role === 'coureur' && e1.vies === v0 && mode(C) === 0 && enPartie(C), 'M11 coureur pas éliminé par la bordure', JSON.stringify(e1));
    rcon(`execute in ${N} run forceload remove 820 -16 860 16`);
    rcon(`execute in ${w} run tp ${C} ${e1.camp[0] + 0.5} ${e1.camp[1] + 1} ${e1.camp[2] + 12.5}`);
    await sleep(1500);

    // 3. totem d'immortalité en main : il sauve le coureur comme en survie
    rcon(`item replace entity ${C} weapon.offhand with minecraft:totem_of_undying`);
    await sleep(500);
    const v1 = etatMh(C).vies;
    const t = B[H].inbox.length;
    rcon(`damage ${C} 1000 minecraft:fall`);
    await sleep(2000);
    const e2 = etatMh(C);
    check(!/totem_of_undying/.test(rcon(`data get entity ${C} equipment`)), 'M11 totem utilisé', rcon(`data get entity ${C} equipment`));
    check(e2.role === 'coureur' && e2.vies === v1 && mode(C) === 0 && enPartie(C), 'M11 totem : le coureur reste en vie, sans perdre de vie', JSON.stringify(e2));
    check(!said(B[H], new RegExp(`${C} (est|a été)`), t), 'M11 totem : pas de message de mort', B[H].inbox.slice(t).join(' | '));
    // sans totem : le coup tue (le cadre reprend la main)
    rcon(`damage ${C} 1000 minecraft:fall`);
    await sleep(2000);
    check(await waitFor(() => (etatMh(C) || {}).vies === v1 - 1, 5000, 250), 'M11 sans totem : la mort compte (une vie en moins)', JSON.stringify(etatMh(C)));
    await sleep(3000);

    // 4. la boussole du chasseur ne part pas dans un coffre par une touche 1-9
    const ph2 = pos(H);
    const cx = Math.floor(ph2.x) + 1; const cy = Math.floor(ph2.y); const cz = Math.floor(ph2.z);
    rcon(`execute in ${w} run setblock ${cx} ${cy} ${cz} minecraft:chest`);
    await sleep(800);
    let k = -1;
    for (let i = 0; i < 9; i++) if (slotId(H, i) === 'compass') k = i;
    check(k >= 0, 'M11 le chasseur a sa boussole', sac(H));
    try {
      const win = await B[H].openContainer(B[H].blockAt(new Vec3(cx, cy, cz)));
      await sleep(500);
      await B[H].clickWindow(0, k, 2).catch(() => {});
      await sleep(800);
      win.close();
    } catch (e) { console.log('   (coffre : ' + e.message + ')'); }
    await sleep(800);
    const dans = rcon(`execute in ${w} run data get block ${cx} ${cy} ${cz} Items`);
    check(!/compass/.test(dans), 'M11 touche 1-9 : la boussole ne part pas dans le coffre', dans);
    check(hasItem(H, 'minecraft:compass'), 'M11 touche 1-9 : le chasseur garde sa boussole', sac(H));
    rcon(`execute in ${w} run setblock ${cx} ${cy} ${cz} minecraft:air`);

    // 5. le coureur se déconnecte, la partie s'arrête pendant son absence : il revient en survie avec ses affaires
    await quit(B[C]);
    await sleep(1500);
    rcon('leqg minijeux arreter tout');
    check(await waitFor(() => dim(H) === 'leqg:minijeux', 30000, 500), 'M11 partie arrêtée : le chasseur au salon', dim(H));
    await trioSupprime('M11', w);
    B[C] = await join(C);
    await sleep(2500);
    if (dim(C) !== 'minecraft:overworld') await retour(B[C]);
    check(dim(C) === 'minecraft:overworld', 'M11 absent revenu après la fin : en survie', dim(C));
    comparerSurvie(C, avant[C], 'M11 absent revenu');

    // 6. une partie arrêtée pendant sa préparation (recherche du départ) : rien ne reste
    await depart(B[C]);
    for (const b of Object.values(B)) b.chat('/qg rejoindre manhunt');
    await sleep(1200);
    rcon('leqg minijeux lancer manhunt 32 foret');
    await sleep(1500);
    rcon('leqg minijeux arreter tout');
    await sleep(30000);
    check(trios().length === 0 && chargés().length === 0, 'M11 arrêtée pendant la préparation : aucun monde chargé ni sur le disque', `chargés=${chargés().join(',')} disque=${trios().join(',')}`);
    check(['Mk1', 'Mk2'].every((n) => dim(n) === 'leqg:minijeux'), 'M11 arrêtée pendant la préparation : tout le monde au salon', ['Mk1', 'Mk2'].map((n) => `${n}=${dim(n)}`).join(' '));
    for (const n of ['Mk1', 'Mk2']) propreAuSalon(n, 'M11');
    for (const b of Object.values(B)) await retour(b);
    for (const n of ['Mk1', 'Mk2']) comparerSurvie(n, avant[n], 'M11 fin');
    const [ok, err] = sansErreur(l0);
    check(ok, 'M11 aucune erreur dans la console', err);
    for (const b of Object.values(B)) await quit(b);
  } finally { await remettre(); }
};
S.M9 = async () => grande('Mi', 8, 'montagnes', 22);
S.M10 = async () => grande('Mj', 15, 'plaines', 23);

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
