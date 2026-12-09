// Banc du Mur (2.16.0), sur la fondation des mini-jeux (voir minijeux-banc.js et deathrun-banc.js) :
//   (les scénarios sont décrits plus bas, au-dessus de chacun)
// Usage : node lemur-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <L1 L2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de L7).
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
const OUT = path.join(DIR, 'banc-lemur');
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
/** Lance une partie du Mur sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre lemur');
  await sleep(1200);
  rcon(`leqg minijeux lancer lemur ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_lemur_/.test(dim(n) || '')), 60000, 400);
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
/** Les compteurs mj.lemur.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1, autres = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.lemur\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  if (autres.length) await waitFor(() => { const x = lire(); return autres.every(([k, m]) => (x[k] || 0) >= m); }, 75000, 1000);
  return lire();
}
const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);

/** Change des réglages de jeux.lemur (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  lemur:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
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
/** Les objets du Mur : rien de tout ça au salon. */
const JEU = /rabbit_foot|"minecraft:clock"/;
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'slowness'), `${label} ${n} au salon : plus d'effet du jeu`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(!JEU.test(rcon(`data get entity ${n} Inventory`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole du salon, plus d'objet du jeu`, rcon(`data get entity ${n} Inventory`).slice(0, 200));
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
}
const logDepuis = (l0) => logText().slice(l0);
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/Le Mur : |Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|Le Mur : ).*/g) || []).slice(0, 3).join(' | ')]; };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
async function attendreDepart (bots, since, ms = 60000) {
  const ok = await waitFor(() => bots.every((b) => said(b, /Le Mur (?:: (?:visite\. )?Carte|· )/, since[b.username] || 0)), ms, 200);
  // le nom du piégeur arrive dans un message à part, juste après (rien en visite)
  if (ok && bots.length > 1) await waitFor(() => bots.some((b) => piegeursAnnonces(b, since[b.username] || 0).length > 0), 3000, 100);
  return ok;
}

// ════════════════════════════════════════════════════════════
//  Les murs (mjtest mur : l'état de la partie, vu du serveur)
// ════════════════════════════════════════════════════════════

/**
 * L'état de la partie du Mur du joueur : {phase, h, vague, total, manche, passes, bonus, murs: [{num, sens, milieu, v,
 * roule, ecart, places: [{c, po}], pleins: [c…]}]} (ecart : où est le joueur par rapport au milieu du mur, positif :
 * le mur est encore devant lui ; places et pleins : coordonnées de bloc en travers du mur), ou null.
 */
function etatMur (n) {
  const r = rcon(`mjtest mur ${n}`);
  const m = r.match(/mur phase=(\S+) h=(\d+) vague=(\d+) total=(\d+) manche=(\d+) murs=(\S*) passes=(\d+) bonus=(\S+)/);
  if (!m) return null;
  const murs = m[6].split(';').filter(Boolean).map((s) => {
    const [num, sens, milieu, v, roule, ecart, places, pleins] = s.split(':');
    return {
      num: Number(num), sens, milieu: Number(milieu), v: Number(v), roule: roule === 'roule', ecart: ecart === '' ? null : Number(ecart),
      places: places ? places.split(',').map((p) => { const [c, po] = p.split('/'); return { c: Number(c), po }; }) : [],
      pleins: pleins ? pleins.split(',').map(Number) : []
    };
  });
  const b = m[8] === '-' ? null : (() => { const [k, xyz] = m[8].split('@'); const [x, y, z] = xyz.split(',').map(Number); return { k, x, y, z }; })();
  return { phase: m[1], h: Number(m[2]), vague: Number(m[3]), total: Number(m[4]), manche: Number(m[5]), passes: Number(m[7]), bonus: b, murs };
}
const tp = (w, n, [x, y, z], yaw = 0, pitch = 0) => rcon(`execute in ${w} run tp ${n} ${x} ${y} ${z} ${yaw} ${pitch}`);
const selonX = (sens) => sens === 'est' || sens === 'ouest';
const LACET = { nord: 180, sud: 0, est: -90, ouest: 90 };
/** Un point du plateau dans la colonne c du mur, à la distance t du milieu le long de son axe. */
const point = (mur, c, t = 0) => selonX(mur.sens) ? [t + 0.5, 101, c + 0.5] : [c + 0.5, 101, t + 0.5];
/** Attend un mur plus récent que {@code apres} (et qu'il soit sorti) ; le mur, ou null. */
async function attendreMur (n, apres = 0, ms = 30000) {
  let mur = null;
  await waitFor(() => { const e = etatMur(n); mur = e && e.murs.find((m) => m.num > apres); return !!mur; }, ms, 100);
  return mur;
}
/**
 * Le joueur tient sa place pendant que ce mur passe : posé dans la colonne c (à t du milieu du plateau), immobile,
 * accroupi si la place le demande, et il saute au bon moment pour une place « en sautant » (le moment du signal
 * « SAUTE ! » plus le temps de réagir : Collision.ecartDuSaut), avec {@code retard} ticks de retard. Rend l'écart
 * final, ou null si le mur a disparu avant de le dépasser.
 */
async function tenir (bot, w, mur, c, po, t = 0, ms = 40000, retard = 0) {
  const n = bot.username;
  tp(w, n, point(mur, c, t), LACET[mur.sens], 0);
  await sleep(300);
  bot.clearControlStates();
  if (po === 'accroupi') bot.setControlState('sneak', true);
  const fin = Date.now() + ms;
  let saute = false; let dernier = null; let tour = 0;
  try {
    while (Date.now() < fin) {
      const e = etatMur(n);
      const m = e && e.murs.find((x) => x.num === mur.num);
      if (!m) return dernier;
      dernier = m.ecart;
      if (po === 'saut' && !saute && m.roule && m.ecart !== null && m.ecart <= 0.05 + m.v * (5.5 - retard) && m.ecart > -0.5) {
        saute = true;
        bot.setControlState('jump', true);
        setTimeout(() => bot.setControlState('jump', false), 120);
      }
      if (m.ecart !== null && m.ecart < -1.2) return m.ecart;
      if (++tour % 8 === 0 && mode(n) === 3) return m.ecart; // éliminé
      await sleep(po === 'saut' && !saute ? 15 : 60);
    }
    return dernier;
  } finally { bot.clearControlStates(); }
}
const enJeu = (n) => mode(n) === 2 && pos(n).y > 100.5;
const attendreLeMur = (bots, since, ms = 60000) => waitFor(() => bots.every((b) => said(b, /Le Mur : (?:entraînement\. |manche 1 sur \d+\. )?Carte/, since[b.username] || 0)), ms, 200);

const S = {};
/** L0 : sonde (seul sur une carte : chaque mur, le bot tient la place ; on regarde ce qui se passe). */
S.L0 = async () => {
  const remettre = await regler({ 'joueurs-min': 1 });
  try {
    const { bots } = await preparer(['Lz1']);
    const a = bots[0];
    await depart(a);
    const r0 = reperes(bots);
    const w = await lancer(bots, process.env.CARTE || 'studio', 7);
    console.log('monde', w, await attendreLeMur(bots, r0));
    console.log(a.inbox.slice(r0.Lz1).join('\n'));
    console.log(JSON.stringify(etatMur('Lz1')));
    let apres = 0;
    for (let i = 0; i < Number(process.env.N || 4); i++) {
      const m = await attendreMur('Lz1', apres);
      if (!m) { console.log('plus de mur'); break; }
      apres = m.num;
      const pl = m.places[0];
      console.log('mur', JSON.stringify(m));
      const e = await tenir(a, w, m, pl.c, pl.po);
      const st = etatMur('Lz1');
      console.log('  après', e, 'passes', st && st.passes, 'pos', pos('Lz1'), 'mode', mode('Lz1'));
    }
    console.log(a.inbox.slice(r0.Lz1).join('\n'));
    console.log(a.titres.slice(-8).join('\n'));
    rcon('leqg minijeux arreter tout');
    await sleep(3000);
    await retour(a);
    await quit(a);
  } finally { await remettre(); }
};


// ════════════════════════════════════════════════════════════
//  Outils des scénarios
// ════════════════════════════════════════════════════════════

/**
 * Le prochain mur (après le numéro {@code apres}) : chaque joueur prend la place que lui donne {@code choix(mur)}
 * ({nom: {c, po, t}} ; « dehors » : une colonne pleine du mur), puis la tient pendant que le mur passe. Rend le mur.
 */
async function jouerMur (bots, w, apres, choix, regard = null) {
  const qui = regard || bots[0].username;
  const mur = await attendreMur(qui, apres);
  if (!mur) return null;
  const c = choix(mur);
  let k = 0;
  await Promise.all(bots.map((b) => {
    const x = c[b.username];
    if (!x) return null;
    if (x === 'dehors') {
      const col = mur.pleins[(k * 3) % mur.pleins.length];
      const t = -2 + (k++ % 3) * 2;
      return tenir(b, w, mur, col, 'debout', t);
    }
    return tenir(b, w, mur, x.c, x.po, x.t || 0);
  }));
  return mur;
}
/** Les joueurs dans les places du mur, dans l'ordre ; les autres dehors. */
const dansLesPlaces = (noms, dehors = []) => (mur) => {
  const out = {};
  let i = 0;
  for (const n of noms) {
    if (dehors.includes(n)) { out[n] = 'dehors'; continue; }
    const p = mur.places[i++ % mur.places.length];
    out[n] = { c: p.c, po: p.po, t: Math.floor((i - 1) / mur.places.length) * 2 };
  }
  return out;
};
const chuteDe = { studio: 'est tombé dans la piscine', docks: 'est tombé à l\'eau', temple: 'est tombé dans les nuages' };

async function partie (tag, names, carte, reglages = {}, graine = 7) {
  const remettre = await regler({ bonus: 'false', ...reglages });
  const { bots, avant } = await preparer(names);
  const B = Object.fromEntries(bots.map((b) => [b.username, b]));
  const uu = {}; const s0 = {};
  for (const n of names) { uu[n] = uuidOf(n); s0[n] = await compteurs(uu[n]); }
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const w = await lancer(bots, carte, graine);
  check(await attendreLeMur(bots, r0), `${tag} départ (${carte})`, bots[0].inbox.slice(r0[names[0]]).join(' | '));
  return { remettre, bots, B, avant, r0, w, uu, s0 };
}
async function finPropre (tag, names, bots, avant, l0, marge = 6000) {
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 40000, 500);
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
/** Un joueur frappe l'autre (de près) : la poussée du Mur, sans dégâts. */
async function frapper (a, cible, fois = 1) {
  for (let i = 0; i < fois; i++) {
    const e = a.players[cible] && a.players[cible].entity;
    if (!e) { await sleep(300); continue; }
    await a.lookAt(e.position.offset(0, 1.4, 0), true);
    a.attack(e);
    await sleep(500);
  }
}
const tps = () => Number((rcon('mspt').match(/([\d.]+)\/[\d.]+\/[\d.]+,/) || [0, -1])[1]);

// ════════════════════════════════════════════════════════════
//  L1 : partie complète à quatre (Plateau télé)
// ════════════════════════════════════════════════════════════
// Départ, titre « Vague 1 », barre de boss ; un joueur poussé dans le vide par un autre (éliminé « par » lui, sans
// dégâts) ; au 1er mur, deux joueurs immobiles dans les trous passent, un joueur hors des trous est poussé dans la
// piscine ; au 2e mur, le dernier hors du trou tombe : le dernier debout gagne ; bilan, revanche, stats mj.lemur.*,
// salon propre, arène supprimée, survie identique, aucune erreur.
S.L1 = async () => {
  const l0 = logText().length;
  const names = ['La1', 'La2', 'La3', 'La4'];
  const { remettre, bots, B, avant, w, uu, s0, r0 } = await partie('L1', names, 'studio', { vagues: 6 });
  try {
    const [A, Bb, C, D] = bots;
    check(said(A, /Le Mur : Carte : Le Plateau télé\. Glisse-toi dans un trou, dans la bonne position, ou le mur te pousse dans le vide !/, r0.La1), 'L1 introduction courte', A.inbox.slice(r0.La1).join(' | '));
    check(!said(A, /Au sol, les couleurs/, r0.La1), 'L1 plus de longue consigne dans le chat');
    check(A.barresVues.some((x) => /Le Mur · Départ dans \d+ s/.test(x)), 'L1 barre de boss « Le Mur · Départ dans N s » pendant le compte à rebours', A.barresVues.slice(0, 6).join(' | '));
    check(mode('La1') === 2 && names.every((n) => Math.abs(pos(n).y - 101) < 0.6), 'L1 mode aventure, tous sur le plateau');
    check(await waitFor(() => /Le Mur/.test(titresBarres(A).join(' ')), 5000, 200), 'L1 barre de boss', titresBarres(A).join(' | '));
    const e0 = etatMur('La1');
    check(e0 && e0.h === 5, 'L1 plateau de 11 blocs pour 4 joueurs', JSON.stringify(e0));
    // A pousse D dans le vide (D au bord est, A juste à côté)
    tp(w, 'La4', [5.75, 101, 3.5], 90, 0);
    tp(w, 'La1', [4.6, 101, 3.5], -90, 0);
    await sleep(1200);
    const vie0 = vie('La4');
    const t0 = Bb.inbox.length;
    await frapper(A, 'La4', 3);
    check(await saidSoon(Bb, /La4 est tombé dans la piscine \(par La1\)\. 3 joueurs en vie\./, t0, 5000), 'L1 poussé dans le vide par un autre : « La4 est tombé dans la piscine (par La1). 3 joueurs en vie. »', Bb.inbox.slice(t0).join(' | '));
    check(vie0 === 20 && await waitFor(() => mode('La4') === 3, 3000, 200), 'L1 poussé sans dégâts, puis spectateur', `${vie0}`);
    // 1er mur : A et B dans les trous, C dehors
    const t1 = A.inbox.length;
    const m1 = await jouerMur([A, Bb, C], w, 0, dansLesPlaces(['La1', 'La2', 'La3'], ['La3']));
    check(m1 && m1.sens === 'nord' && m1.places.length >= 3, 'L1 1er mur du nord, une place de plus que de joueurs', JSON.stringify(m1));
    check(titre(A, /Vague 1/), 'L1 titre « Vague 1 »');
    check(titre(A, /Vert.*debout.*jaune.*accroupi.*bleu.*saute/), 'L1 vague 1 : les couleurs en sous-titre', A.titres.slice(-6).join(' | '));
    check(await saidSoon(A, /La3 est tombé dans la piscine\. 2 joueurs en vie\./, t1, 8000), 'L1 hors du trou : poussé dans la piscine', A.inbox.slice(t1).join(' | '));
    check(enJeu('La1') && enJeu('La2'), 'L1 immobiles dans les trous : toujours sur le plateau', `${pos('La1')} ${pos('La2')}`);
    check(etatMur('La1').passes === 1 && etatMur('La2').passes === 1, 'L1 « mur passé » compté');
    check(mode('La3') === 3, 'L1 éliminé : spectateur');
    // 2e mur : A dans un trou, B dehors → A gagne
    const t2 = A.inbox.length;
    await jouerMur([A, Bb], w, m1.num, dansLesPlaces(['La1', 'La2'], ['La2']));
    check(titre(A, /pousser les autres/, 0), 'L1 vague 2 : « Tu peux pousser les autres » en sous-titre', A.titres.slice(-6).join(' | '));
    check(await saidSoon(A, /Le Mur · dernier debout à la vague 2\./, t2, 8000), 'L1 « Le Mur · dernier debout à la vague 2 »', A.inbox.slice(t2).join(' | '));
    check(await saidSoon(A, /Ordre des chutes : 1\. La4, 2\. La3 \(vague 1\), 3\. La2 \(vague 2\)\./, t2, 8000), 'L1 récapitulatif : ordre des chutes', A.inbox.slice(t2).join(' | '));
    check(await saidSoon(A, /Le plus de murs passés : La1 \(2\) · vitesse atteinte : 2,8 blocs\/s\./, t2, 8000), 'L1 récapitulatif : le plus de murs passés, vitesse atteinte', A.inbox.slice(t2).join(' | '));
    check(await saidSoon(A, /Le Mur : La1 gagne !/, t2, 8000) && A.inbox.slice(t2).filter((m) => /La1 gagne/.test(m)).length === 1, 'L1 une seule ligne « Le Mur : La1 gagne ! »', A.inbox.slice(t2).join(' | '));
    check(await saidSoon(A, /Tu as passé 2 murs et poussé 1 joueur dans le vide\./, t2, 8000), 'L1 bilan du gagnant', A.inbox.slice(t2).join(' | '));
    check(await saidSoon(C, /Tu as passé 0 mur\./, t2, 8000), 'L1 bilan d\'un éliminé', C.inbox.slice(t2).join(' | '));
    check(await saidSoon(A, /Rejouer au Mur/, t2, 30000), 'L1 revanche proposée');
    const sA = await compteurs(uu.La1, 'mj.lemur.victoires', (s0.La1['mj.lemur.victoires'] || 0) + 1);
    check(dl(s0.La1, sA, 'mj.lemur.parties') === 1 && dl(s0.La1, sA, 'mj.lemur.murs-passes') === 2 && (sA['mj.lemur.record-murs'] || 0) >= 2 && dl(s0.La1, sA, 'mj.lemur.poussees') === 1 && dl(s0.La1, sA, 'mj.lemur.eliminations') === 1,
      'L1 stats du gagnant : partie, victoire, 2 murs passés, record, 1 poussée, 1 élimination', JSON.stringify(sA));
    const sD = await compteurs(uu.La4, 'mj.lemur.parties', (s0.La4['mj.lemur.parties'] || 0) + 1);
    check(!dl(s0.La4, sD, 'mj.lemur.victoires') && !dl(s0.La4, sD, 'mj.lemur.murs-passes'), 'L1 stats du poussé', JSON.stringify(sD));
    await finPropre('L1', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L2 : deux manches au Quai des Docks, moins de places que de joueurs
// ════════════════════════════════════════════════════════════
S.L2 = async () => {
  const l0 = logText().length;
  const names = ['Lb1', 'Lb2', 'Lb3'];
  const { remettre, bots, avant, w, r0 } = await partie('L2', names, 'docks', { vagues: 5, manches: 2, 'moins-de-places-des-la-vague': 2 });
  try {
    const [A, Bb, C] = bots;
    check(said(A, /Le Mur : manche 1 sur 2\. Carte : Le Quai des Docks/, r0.Lb1), 'L2 annonce « Manche 1 sur 2 »', A.inbox.slice(r0.Lb1).join(' | '));
    const m1 = await jouerMur(bots, w, 0, dansLesPlaces(names));
    check(m1.places.length === 4 && names.every(enJeu), 'L2 vague 1 : 4 places, les trois passent', JSON.stringify(m1.places));
    const t2 = A.inbox.length;
    const m2 = await jouerMur(bots, w, m1.num, dansLesPlaces(names, ['Lb3']));
    check(m2.places.length === 2, 'L2 vague 2 : 2 places pour 3 joueurs', JSON.stringify(m2.places));
    check(said(A, /moins de places que de joueurs/, t2), 'L2 « moins de places que de joueurs » annoncé');
    check(await saidSoon(A, /Lb3 est tombé à l'eau\./, t2, 6000), 'L2 tombé à l\'eau', A.inbox.slice(t2).join(' | '));
    const t3 = A.inbox.length;
    const m3 = await jouerMur([A, Bb], w, m2.num, dansLesPlaces(['Lb1', 'Lb2'], ['Lb2']));
    check(m3.places.length === 2, 'L2 vague 3 : 2 places pour 2 (une vague sur deux, juste autant)', JSON.stringify(m3.places));
    check(await saidSoon(A, /Le Mur : Lb1 gagne la manche 1 sur 2 à la vague 3\. Points : Lb1 1, /, t3, 8000), 'L2 « Lb1 gagne la manche 1 sur 2 à la vague 3. Points : … »', A.inbox.slice(t3).join(' | '));
    check(await titreSoon(A, /Manche 1 : Lb1/, t3, 5000), 'L2 titre de fin de manche');
    check(await saidSoon(A, /Manche 2 sur 2 : c'est reparti/, t3, 15000), 'L2 manche 2 : c\'est reparti', A.inbox.slice(t3).join(' | '));
    check(names.every((n) => mode(n) === 2 && Math.abs(pos(n).y - 101) < 0.6), 'L2 manche 2 : tout le monde revient sur le plateau', names.map((n) => `${mode(n)} ${pos(n)}`).join(' '));
    const e = etatMur('Lb1');
    check(e.manche === 2 && e.murs.length === 0, 'L2 plus aucun mur de la manche 1', JSON.stringify(e));
    const n1 = await jouerMur(bots, w, m3.num, dansLesPlaces(names));
    const n2 = await jouerMur(bots, w, n1.num, dansLesPlaces(['Lb2', 'Lb1', 'Lb3'], ['Lb3']));
    const t4 = A.inbox.length;
    await jouerMur([A, Bb], w, n2.num, dansLesPlaces(['Lb2', 'Lb1'], ['Lb1']));
    check(await saidSoon(A, /Lb2 gagne la manche 2 sur 2 à la vague 3/, t4, 8000), 'L2 Lb2 gagne la manche 2', A.inbox.slice(t4).join(' | '));
    check(await saidSoon(A, /Le Mur : Égalité entre (Lb1 et Lb2|Lb2 et Lb1)/, t4, 8000), 'L2 fin : égalité aux points', A.inbox.slice(t4).join(' | '));
    void C;
    await finPropre('L2', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L3 : toutes les vagues passées, ensemble (Temple dans les nuages)
// ════════════════════════════════════════════════════════════
S.L3 = async () => {
  const l0 = logText().length;
  const names = ['Lc1', 'Lc2'];
  const { remettre, bots, avant, w, uu, s0 } = await partie('L3', names, 'temple', { vagues: 3, 'moins-de-places-des-la-vague': 10 });
  try {
    const [A] = bots;
    const m1 = await jouerMur(bots, w, 0, dansLesPlaces(names));
    const m2 = await jouerMur(bots, w, m1.num, dansLesPlaces(names));
    const t = A.inbox.length;
    await jouerMur(bots, w, m2.num, dansLesPlaces(names));
    check(await saidSoon(A, /Le Mur · les 3 vagues sont passées, 2 survivants\./, t, 10000), 'L3 « les 3 vagues sont passées, 2 survivants »', A.inbox.slice(t).join(' | '));
    check(await saidSoon(A, /Le Mur : Égalité entre (Lc1 et Lc2|Lc2 et Lc1)/, t, 8000), 'L3 les survivants gagnent ensemble', A.inbox.slice(t).join(' | '));
    const s = await compteurs(uu.Lc2, 'mj.lemur.victoires', (s0.Lc2['mj.lemur.victoires'] || 0) + 1, [['mj.lemur.murs-passes', (s0.Lc2['mj.lemur.murs-passes'] || 0) + 3]]);
    check(dl(s0.Lc2, s, 'mj.lemur.murs-passes') === 3, 'L3 stats : victoire et 3 murs passés', JSON.stringify(s));
    await finPropre('L3', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L4 : entraînement, chaque forme passée dans la bonne position (debout, accroupi, en sautant)
// ════════════════════════════════════════════════════════════
S.L4 = async () => {
  const l0 = logText().length;
  const { remettre, bots, avant, w, r0 } = await partie('L4', ['Ld1'], process.env.CARTE || 'studio', { 'joueurs-min': 1 });
  try {
    const [A] = bots;
    check(said(A, /entraînement\. Carte : .*Passe les 17 formes une à une/, r0.Ld1), 'L4 entraînement : 17 formes à passer', A.inbox.slice(r0.Ld1).join(' | '));
    const vues = {};
    let apres = 0;
    for (let i = 0; i < 17; i++) {
      const m = await attendreMur('Ld1', apres);
      if (!m) { check(false, `L4 mur ${i + 1} : il arrive`); break; }
      apres = m.num;
      const titreForme = A.titres.slice(-3).join(' ');
      // la place la plus exigeante de la forme (en sautant, sinon accroupi, sinon debout)
      const pl = m.places.find((p) => p.po === 'saut') || m.places.find((p) => p.po === 'accroupi') || m.places[0];
      const t0 = A.titres.length;
      // les sauts : deux ticks après le bon moment (un joueur qui réagit un peu tard passe quand même)
      const ecart = await tenir(A, w, m, pl.c, pl.po, 0, 40000, pl.po === 'saut' ? 2 : 0);
      if (pl.po === 'saut') check(titre(A, /SAUTE !/, t0), `L4 forme ${i + 1} : signal « SAUTE ! »`, A.titres.slice(t0).join(' | '));
      vues[pl.po] = (vues[pl.po] || 0) + 1;
      const e = etatMur('Ld1');
      const ok = enJeu('Ld1') && e && e.passes === i + 1;
      check(ok, `L4 forme ${i + 1} (${pl.po}) passée sans être poussé`, `${titreForme} écart=${ecart} passes=${e && e.passes} ${pos('Ld1')}`);
      if (!ok) break;
    }
    check(vues.debout && vues.accroupi && vues.saut, 'L4 les trois positions essayées', JSON.stringify(vues));
    check(A.barresVues.some((x) => /Forme 1\/17/.test(x)) && A.barresVues.some((x) => /Forme 17\/17/.test(x)) && !A.barresVues.some((x) => /en vie/.test(x)), 'L4 barre « Forme N/17 », jamais « 1 joueur en vie »', [...new Set(A.barresVues)].slice(0, 8).join(' | '));
    const tf = A.inbox.length - 8;
    check(await saidSoon(A, /Le Mur : entraînement fini, tu as passé 17 formes sur 17\./, Math.max(0, tf), 15000), 'L4 « entraînement fini, tu as passé 17 formes sur 17 »', A.inbox.slice(-6).join(' | '));
    await sleep(1500);
    check(A.inbox.filter((x) => /formes? sur 17|murs? sur 17/.test(x)).length === 1, 'L4 une seule phrase de fin', A.inbox.slice(-6).join(' | '));
    check(titre(A, /Entraînement fini/), 'L4 titre « Entraînement fini ! »');
    await finPropre('L4', ['Ld1'], bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L5 : la mauvaise position ne passe pas (entraînement), et on la refait
// ════════════════════════════════════════════════════════════
// Debout dans une place « accroupi » : le mur le pousse, il tombe (piscine, eau, nuages) puis revient sur le plateau,
// sans rester coincé nulle part ; la même forme revient (« on refait ») ; au 3e raté, on passe à la suivante.
S.L5 = async () => {
  for (const carte of ['studio', 'docks', 'temple']) {
    const l0 = logText().length;
    const n = `Le${carte.slice(0, 2)}`;
    const { remettre, bots, avant, w } = await partie(`L5-${carte}`, [n], carte, { 'joueurs-min': 1 });
    try {
      const [A] = bots;
      let apres = 0;
      let rate = null;
      for (let i = 0; i < 17 && !rate; i++) {
        const m = await attendreMur(n, apres);
        apres = m.num;
        const acc = m.places.find((p) => p.po === 'accroupi');
        if (!acc) { await tenir(A, w, m, m.places[0].c, m.places[0].po); continue; }
        rate = m;
      }
      check(rate, `L5 ${carte} : une forme « accroupi »`);
      if (rate) {
        const acc = rate.places.find((p) => p.po === 'accroupi');
        const formes = [];
        let m = rate;
        for (let essai = 1; essai <= 3; essai++) {
          const ab = A.actionBars.length;
          const t = A.titres.length;
          await tenir(A, w, m, acc.c, 'debout'); // debout là où il faut s'accroupir
          check(await titreSoon(A, /Raté !/, t, 6000), `L5 ${carte} essai ${essai} : poussé, « Raté ! »`, A.titres.slice(t).join(' | '));
          check(await waitFor(() => enJeu(n), 6000, 200), `L5 ${carte} essai ${essai} : revenu sur le plateau, toujours en jeu`, `${mode(n)} ${JSON.stringify(pos(n))}`);
          const attendu = essai < 3 ? new RegExp(`on refait .* \\(essai ${essai + 1} sur 3\\)`) : /on passe à la forme suivante/;
          check(await barreSoon(A, attendu, ab, 15000), `L5 ${carte} essai ${essai} : ${essai < 3 ? '« on refait »' : '« on passe à la forme suivante »'}`, A.actionBars.slice(ab).join(' | '));
          formes.push(JSON.stringify(m.places));
          m = await attendreMur(n, m.num);
          if (!m) break;
        }
        check(formes.length === 3 && new Set(formes).size === 1, `L5 ${carte} : trois fois la même forme`, formes.join(' / '));
        check(m && JSON.stringify(m.places) !== formes[0], `L5 ${carte} : puis la forme suivante`, m && JSON.stringify(m.places));
      }
      rcon('leqg minijeux arreter tout');
      await finPropre(`L5-${carte}`, [n], bots, avant, l0);
    } finally { await remettre(); }
  }
};

// ════════════════════════════════════════════════════════════
//  L11 : les deux derniers poussés par le même mur gagnent ensemble, et remontent sur le plateau
// ════════════════════════════════════════════════════════════
S.L11 = async () => {
  const l0 = logText().length;
  const names = ['Ll1', 'Ll2'];
  const { remettre, bots, avant, w } = await partie('L11', names, 'studio', { vagues: 4 });
  try {
    const [A] = bots;
    const t = A.inbox.length;
    await jouerMur(bots, w, 0, () => ({ Ll1: 'dehors', Ll2: 'dehors' }));
    check(await saidSoon(A, /Le Mur · les derniers sont tombés en même temps, à la vague 1\./, t, 10000), 'L11 « les derniers sont tombés en même temps »', A.inbox.slice(t).join(' | '));
    check(await saidSoon(A, /Le Mur : Égalité entre (Ll1 et Ll2|Ll2 et Ll1)/, t, 8000), 'L11 les deux gagnent ensemble (pas de faux gagnant)', A.inbox.slice(t).join(' | '));
    check(!said(A, /Le Mur : Ll[12] gagne !/, t), 'L11 jamais un seul gagnant');
    check(await waitFor(() => names.every((x) => mode(x) === 2 && pos(x).y > 100.5 && pos(x).y < 102), 4000, 200), 'L11 les gagnants remontent sur le plateau pour la fête', names.map((x) => `${mode(x)} ${JSON.stringify(pos(x))}`).join(' ; '));
    await finPropre('L11', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L6 : quinze joueurs (Plateau télé), TPS, puis arrêt par l'admin
// ════════════════════════════════════════════════════════════
S.L6 = async () => {
  const l0 = logText().length;
  const names = Array.from({ length: 15 }, (_, i) => `Quinze${i + 1}`);
  const remettre = await regler({ bonus: 'false', vagues: 4 });
  try {
    const bots = [];
    for (const n of names) bots.push(await join(n));
    for (const n of names) await settle(n, 200);
    for (const x of bots) await depart(x, 12000);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'studio', 11);
    check(/^leqg:partie_lemur_/.test(w || '') && names.every((n) => dim(n) === w), 'L6 quinze joueurs dans l\'arène', w);
    check(await attendreLeMur(bots, r0), 'L6 départ');
    const e = etatMur(names[0]);
    check(e.h === 8, 'L6 plateau de 17 blocs pour 15 joueurs', `h=${e.h}`);
    const ps = names.map(pos);
    check(new Set(ps.map((p) => `${p.x},${p.z}`)).size === 15 && ps.every((p) => Math.abs(p.y - 101) < 0.6), 'L6 quinze places de départ différentes, sur le plateau');
    const garde = names.slice(0, 12); const dehors = names.slice(12);
    const t = bots[0].inbox.length;
    const m1 = await jouerMur(bots, w, 0, dansLesPlaces(names, dehors));
    check(m1.places.length === 16, 'L6 16 places (une de plus que de joueurs)', JSON.stringify(m1.places));
    check(garde.every(enJeu), 'L6 douze joueurs dans les trous passent', garde.filter((n) => !enJeu(n)).join(', '));
    check(await waitFor(() => dehors.every((n) => mode(n) === 3), 6000, 300), 'L6 trois joueurs hors des trous éliminés', dehors.map((n) => `${n} mode=${mode(n)} ${JSON.stringify(pos(n))}`).join(' ; ') + ` pleins=${JSON.stringify(m1.pleins)} sens=${m1.sens}`);
    check(said(bots[0], /12 joueurs en vie/, t), 'L6 « 12 joueurs en vie »', bots[0].inbox.slice(t).join(' | ').slice(0, 1500));
    const m = tps();
    check(m >= 0 && m < 45, 'L6 le serveur tient (temps moyen d\'un tick)', `${m} ms`);
    const tz = reperes(bots);
    rcon('leqg minijeux arreter tout');
    check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500), 'L6 arrêt par l\'admin, retour au salon');
    await sleep(3000);
    check(!bots.some((x) => said(x, /Rejouer au Mur/, tz[x.username])), 'L6 pas de revanche après un arrêt');
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'L6 arène supprimée');
    for (const n of names) propreAuSalon(n, 'L6');
    const [ok, err] = sansErreur(l0);
    check(ok, 'L6 aucune erreur', err);
    for (const x of bots) await retour(x);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L7 : départs et /survie à chaque étape, déconnexion, forfait
// ════════════════════════════════════════════════════════════
S.L7 = async () => {
  let l0 = logText().length;
  // a) /survie pendant le compte à rebours de la file ; déconnexion pendant un mur ; /survie en spectateur ; forfait ;
  //    /survie pendant les résultats
  {
    const names = ['Lf1', 'Lf2', 'Lf3', 'Lf4'];
    const remettre = await regler({ bonus: 'false', vagues: 6 });
    try {
      const { bots, avant } = await preparer(names);
      const [A, Bb, C, D] = bots;
      for (const x of bots) await depart(x);
      const r0 = reperes(bots);
      for (const b of bots) b.chat('/qg rejoindre lemur');
      check(await saidSoon(A, /Le Mur : la partie commence dans/, r0.Lf1, 8000), 'L7a compte à rebours de la file', A.inbox.slice(r0.Lf1).join(' | '));
      check(await retour(D), 'L7a /survie pendant le compte à rebours de la file');
      comparerSurvie('Lf4', avant.Lf4, 'L7a-file');
      rcon('leqg minijeux lancer lemur 41 temple');
      await waitFor(() => [A, Bb, C].every((b) => /^leqg:partie_lemur_/.test(dim(b.username) || '')), 60000, 400);
      const w = dim('Lf1');
      check(await attendreLeMur([A, Bb, C], r0), 'L7a départ à trois');
      // C se déconnecte pendant qu'un mur arrive
      const m1 = await attendreMur('Lf1');
      const t = A.inbox.length;
      await quit(C);
      const C2 = await join('Lf3');
      check(dim('Lf3') === 'minecraft:overworld', 'L7a déconnecté en plein mur : en survie à la connexion');
      comparerSurvie('Lf3', avant.Lf3, 'L7a-deconnexion');
      check(await saidSoon(A, /Lf3 (?:abandonne|est parti)/, t, 4000), 'L7a « Lf3 est parti »', A.inbox.slice(t).join(' | '));
      // B hors du trou : éliminé, puis /survie en spectateur
      await Promise.all([tenir(A, w, m1, m1.places[0].c, m1.places[0].po), tenir(Bb, w, m1, m1.pleins[0], 'debout')]);
      check(await waitFor(() => mode('Lf2') === 3, 5000, 200), 'L7a Lf2 poussé : spectateur');
      // un seul en vie : fin
      check(await saidSoon(A, /Le Mur : Lf1 gagne !/, t, 10000), 'L7a le dernier debout gagne', A.inbox.slice(t).join(' | '));
      check(await retour(Bb), 'L7a /survie en spectateur (pendant les résultats)');
      comparerSurvie('Lf2', avant.Lf2, 'L7a-spectateur');
      await sleep(1000);
      check(dim('Lf1').startsWith('leqg:partie_lemur_'), 'L7a les résultats, dans l\'arène');
      check(await retour(A), 'L7a /survie pendant les résultats');
      check(/barres=0/.test(infos('Lf1')), 'L7a en survie : aucune barre de boss du jeu', infos('Lf1'));
      comparerSurvie('Lf1', avant.Lf1, 'L7a-resultats');
      await waitFor(() => arenaDirs().length === 0, 20000, 500);
      check(arenaDirs().length === 0, 'L7a arène supprimée');
      check(pending().length === 0, 'L7a coffres de survie rendus');
      const [ok, err] = sansErreur(l0);
      check(ok, 'L7a aucune erreur', err);
      for (const x of [A, Bb, C2, D]) await quit(x);
    } finally { await remettre(); }
  }
  // b) forfait : l'autre fait /survie en plein mur ; /survie pendant l'entracte d'une partie en deux manches
  l0 = logText().length;
  {
    const names = ['Lg1', 'Lg2'];
    const { remettre, bots, avant, w } = await partie('L7b', names, 'studio', { vagues: 3, manches: 2, 'moins-de-places-des-la-vague': 10 });
    try {
      const [A, Bb] = bots;
      const m1 = await jouerMur(bots, w, 0, dansLesPlaces(names));
      await jouerMur(bots, w, m1.num, dansLesPlaces(names));
      const m2 = await attendreMur('Lg1', m1.num + 1);
      await Promise.all([tenir(A, w, m2, m2.places[0].c, m2.places[0].po), tenir(Bb, w, m2, m2.places[1].c, m2.places[1].po)]);
      check(await saidSoon(A, /toutes les vagues sont passées : (Lg1 et Lg2|Lg2 et Lg1) gagnent la manche 1 sur 2 ensemble/, 0, 8000), 'L7b manche 1 : ensemble', A.inbox.slice(-4).join(' | '));
      const t = A.inbox.length;
      check(await retour(Bb), 'L7b /survie pendant l\'entracte');
      comparerSurvie('Lg2', avant.Lg2, 'L7b-entracte');
      check(await saidSoon(A, /Le Mur : Lg1 gagne/, t, 12000) || await waitFor(() => /terminée : Lg1 gagne/.test(logText().slice(l0)), 10000, 300), 'L7b le dernier gagne par forfait', A.inbox.slice(t).join(' | '));
      await finPropre('L7b', ['Lg1'], [A], avant, l0);
      await quit(Bb);
    } finally { await remettre(); }
  }
};

// ════════════════════════════════════════════════════════════
//  L8 : kill -9 après save-all pendant un mur
// ════════════════════════════════════════════════════════════
S.L8 = async () => {
  const names = ['Lk1', 'Lk2'];
  const remettre = await regler({});
  try {
    const { bots, avant } = await preparer(names, names);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    await lancer(bots, 'docks', 21);
    check(await attendreLeMur(bots, r0), 'L8 départ');
    check(!!await attendreMur('Lk1'), 'L8 un mur est sorti');
    rcon('save-all flush');
    await sleep(2500);
    const dirs = arenaDirs();
    kill9();
    check(dirs.length === 1, 'L8 arène sur le disque au moment du plantage', dirs.join(', '));
    start();
    check(arenaDirs().length === 0, 'L8 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
    const again = [];
    for (const n of names) again.push(await join(n));
    await sleep(1500);
    for (const n of names) {
      check(dim(n) === 'minecraft:overworld', `L8 ${n} en survie à la connexion`);
      comparerSurvie(n, avant[n], 'L8');
    }
    check(pending().length === 0, 'L8 coffres rendus, plus aucun en cours');
    for (const x of again) await quit(x);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L9 : deux parties en même temps, `leqg reload` pendant un mur
// ════════════════════════════════════════════════════════════
S.L9 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ bonus: 'false', vagues: 3, 'moins-de-places-des-la-vague': 10 });
  try {
    const { bots, avant } = await preparer(['Lx1', 'Lx2', 'Lx3', 'Lx4']);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    // les deux parties partent l'une juste après l'autre (sinon le premier mur de la première la finit déjà)
    const rA = reperes(bots);
    const wA = await lancer([B.Lx1, B.Lx2], 'studio', 31);
    const rB = reperes(bots);
    const wB = await lancer([B.Lx3, B.Lx4], 'temple', 32);
    check(await attendreLeMur([B.Lx1, B.Lx2], rA), 'L9 première partie');
    check(wA !== wB && await attendreLeMur([B.Lx3, B.Lx4], rB), 'L9 deuxième partie, dans une autre arène', `${wA} ${wB}`);
    rcon('leqg reload');
    await sleep(500);
    const tA = B.Lx1.inbox.length; const tB = B.Lx3.inbox.length;
    const jouer = async (a, b, w) => {
      const m = await attendreMur(a.username);
      check(m, `L9 un mur arrive dans ${w} après le reload`);
      if (m) await Promise.all([tenir(a, w, m, m.places[0].c, m.places[0].po), tenir(b, w, m, m.pleins[0], 'debout')]);
    };
    await Promise.all([jouer(B.Lx1, B.Lx2, wA), jouer(B.Lx3, B.Lx4, wB)]);
    check(await saidSoon(B.Lx1, /Le Mur : Lx1 gagne !/, tA, 8000), 'L9 après le reload, partie 1 : le mur pousse, Lx1 gagne', B.Lx1.inbox.slice(tA).join(' | '));
    check(await saidSoon(B.Lx3, /Le Mur : Lx3 gagne !/, tB, 8000), 'L9 après le reload, partie 2 : Lx3 gagne', B.Lx3.inbox.slice(tB).join(' | '));
    check(!said(B.Lx3, /Lx1|Lx2 est tombé/, rB.Lx3) && !said(B.Lx1, /Lx4 est tombé|Lx3 gagne/, rA.Lx1), 'L9 chaque partie n\'entend que la sienne');
    await finPropre('L9', ['Lx1', 'Lx2', 'Lx3', 'Lx4'], bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L10 : les bonus (sablier : les murs ralentissent ; super saut : par-dessus le mur)
// ════════════════════════════════════════════════════════════
S.L10 = async () => {
  const l0 = logText().length;
  const names = ['Lh1', 'Lh2'];
  const { remettre, bots, avant, w } = await partie('L10', names, 'studio', { bonus: 'true', vagues: 30, 'moins-de-places-des-la-vague': 40 }, 5);
  try {
    const [A, Bb] = bots;
    let apres = 0; let sablier = false; let saut = false;
    for (let i = 0; i < 30 && !(sablier && saut); i++) {
      const m = await attendreMur('Lh1', apres);
      if (!m) break;
      apres = m.num;
      const e = etatMur('Lh1');
      const taches = [tenir(A, w, m, m.places[0].c, m.places[0].po)];
      if (e.bonus && !sablier && e.bonus.k === 'sablier') {
        sablier = true;
        const v0 = m.v;
        const ab = A.actionBars.length;
        tp(w, 'Lh2', [e.bonus.x, 101, e.bonus.z], 0, 0);
        await sleep(800);
        const v1 = etatMur('Lh1').murs.find((x) => x.num === m.num);
        check(v1 && Math.abs(v1.v - v0 * 0.6) < 1e-3, 'L10 sablier : le mur ralentit (× 0,6)', `${v0} → ${v1 && v1.v}`);
        check(await barreSoon(A, /Lh2 a retourné le Sablier/, ab, 3000), 'L10 « Lh2 a retourné le Sablier » (barre d\'action)', A.actionBars.slice(ab).join(' | '));
        taches.push(tenir(Bb, w, m, m.places[1].c, m.places[1].po));
      } else if (e.bonus && !saut && e.bonus.k === 'saut') {
        saut = true;
        tp(w, 'Lh2', [e.bonus.x, 101, e.bonus.z], 0, 0);
        check(await waitFor(() => hasItem('Lh2', 'minecraft:rabbit_foot'), 3000, 200), 'L10 super saut ramassé (patte de lapin)');
        // Lh2 dans une colonne pleine : il saute par-dessus le mur avec le super saut
        taches.push((async () => {
          tp(w, 'Lh2', point(m, m.pleins[0], 0), LACET[m.sens], 0);
          await sleep(300);
          Bb.setQuickBarSlot(4);
          await waitFor(() => { const x = etatMur('Lh2').murs.find((y) => y.num === m.num); return !x || (x.roule && x.ecart < 0.4 + x.v * 14); }, 40000, 15);
          Bb.activateItem();
          await sleep(200);
          Bb.deactivateItem();
          await waitFor(() => { const x = etatMur('Lh2').murs.find((y) => y.num === m.num); return !x || x.ecart < -1.5; }, 20000, 100);
          await sleep(1500);
          check(mode('Lh2') === 2 && pos('Lh2').y > 100.5 && !hasItem('Lh2', 'minecraft:rabbit_foot'), 'L10 super saut : par-dessus le mur, toujours en jeu, objet utilisé', `${pos('Lh2')} mode ${mode('Lh2')}`);
        })());
      } else {
        taches.push(tenir(Bb, w, m, m.places[1].c, m.places[1].po));
      }
      await Promise.all(taches);
      if (mode('Lh1') !== 2 || mode('Lh2') !== 2) break;
    }
    check(sablier && saut, 'L10 les deux bonus sont apparus et ont été pris', `sablier=${sablier} saut=${saut}`);
    rcon('leqg minijeux arreter tout');
    await finPropre('L10', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  L12 (sceptique) : debout sur le décor, hors de la zone autour du plateau → éliminé
// ════════════════════════════════════════════════════════════
// Avant la réparation, un joueur qui atteignait le décor (une lampe du Plateau télé, à 6 blocs en biais du coin, par
// un super saut et quelques pas en l'air) y restait à l'abri de tous les murs jusqu'à la fin : il gagnait.
S.L12 = async () => {
  const l0 = logText().length;
  const names = ['Lw1', 'Lw2', 'Lw3'];
  const { remettre, bots, avant, w } = await partie('L12', names, 'studio', { vagues: 6 });
  try {
    const Bb = bots[1];
    const mur = await attendreMur('Lw2', 0);
    check(!!mur, 'L12 un mur sort');
    const h = etatMur('Lw2').h;
    const k = -(h + 6);
    const sous = rcon(`execute in ${w} if block ${k} 99 ${k} minecraft:end_rod`);
    check(/passed/i.test(sous), `L12 une lampe du décor en ${k} 99 ${k}`, sous);
    const t = Bb.inbox.length;
    tp(w, 'Lw1', [k + 0.5, 100, k + 0.5], 0, 0);
    check(await waitFor(() => mode('Lw1') === 3, 5000, 200), 'L12 debout sur le décor : éliminé', `mode=${mode('Lw1')} ${JSON.stringify(pos('Lw1'))}`);
    check(await saidSoon(Bb, /Lw1 est tombé dans la piscine\. 2 joueurs en vie\./, t, 5000), 'L12 « Lw1 est tombé dans la piscine »', Bb.inbox.slice(t).join(' | '));
    check(['Lw2', 'Lw3'].every(enJeu), 'L12 les autres, sur le plateau, restent en jeu');
    rcon('leqg minijeux arreter tout');
    await finPropre('L12', names, bots, avant, l0);
  } finally { await remettre(); }
};

(async () => {
  rcon('time set day', 'weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
    'execute in minecraft:overworld run kill @e[type=!minecraft:player,type=!minecraft:item]',
    'execute in minecraft:overworld run forceload add 296 296 324 324');
  await sleep(3000);
  rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
    'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air');
  const list = WANT.includes('tout') ? Object.keys(S).filter((k) => /^L[1-9]/.test(k)) : WANT;
  for (const k of list) {
    console.log(`\n═════ ${k} ═════`);
    try { await S[k](); } catch (e) { check(false, `${k} : exception`, e.stack); }
  }
  void stopServer;
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
