// Banc du Death Run (2.15.0), sur la fondation des mini-jeux (voir minijeux-banc.js et defense-banc.js) :
//   R1 partie complète à quatre bots sur le Temple : rôles (un piégeur en cabine avec sa télécommande, les coureurs
//      derrière la herse fermée), départ, bouton du pupitre (coureur piégé, crédité au piégeur, voyants vert → orange →
//      rouge → vert, « se recharge » si l'on réappuie, sol remis), un coureur court TOUT le parcours jusqu'à l'arrivée
//      (1er, chrono), la chasse (grille ouverte, épée, piégeur attrapé dans sa cabine, pièges arrêtés), fin : titre,
//      résultat, bilan, revanche, stats mj.deathrun.*, salon propre, arène supprimée, survie identique, aucune erreur
//   R2 le piégeur gagne : coureur piégé à la télécommande sur l'Usine (« personne n'arrive »), puis temps écoulé sur
//      le Château de glace (« temps écoulé »), victoires-piegeur
//   R3 chacun son tour : trois joueurs, trois manches, trois piégeurs différents, entracte, points, `/survie` entre
//      deux manches, le piégeur de la partie d'avant évité à la suivante
//   R4 seul, chaque piège de chaque carte : il se déclenche tout seul quand on est dessus (« Raté ! », retour au
//      dernier endroit sûr), son effet se voit dans le monde, puis il est remis (blocs de la carte, voyant vert ;
//      gris pour un piège unique)
//   R5 seul, pièges endormis : un bot court chaque parcours du départ à l'arrivée (aucun piège impossible à passer,
//      aucun mur invisible : jamais renvoyé en arrière, aucune barrière à moins de 8 blocs au-dessus du chemin)
//   R6 douze bots : deux piégeurs (deux-piegeurs-des: 10), chacun dans la cabine, un coureur piégé par le second,
//      TPS tenu, arrêt par l'admin
//   R7 départs : piégeur parti pendant les rôles puis pendant la course (« les pièges se déclenchent tout seuls »),
//      coureur parti, `/survie` à chaque étape (rôles, course, spectateur, résultats), forfait du dernier ; survie
//      intacte à la reconnexion
//   R8 kill -9 après save-all pendant la course : arène supprimée, survie rendue à la connexion
//   R9 deux parties en même temps et un `leqg reload` pendant la course
//   R10a-c contre-vérification sceptique : un arrivé ne revient pas dans le couloir (fosse), deux piégeurs (le premier
//      attrapé n'arrête pas les pièges de l'autre, « Piégeurs : »), chacun son tour après un départ (pas de manche de trop)
// Usage : node deathrun-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <releve.json> <R1 R2 … | tout>
// Le relevé des cartes : mvn -o -q test -Dtest=ReleveCartesDeathRunTest -Ddeathrun.releve=<releve.json>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de R8).
const fs = require('fs');
const path = require('path');
const { execFileSync, spawnSync } = require('child_process');

const PORT = process.argv[2] || '25681';
const RCONP = process.argv[3] || '25781';
const DIR = process.argv[4];
const JAR = process.argv[5];
const RELEVE = JSON.parse(fs.readFileSync(process.argv[6], 'utf8'));
const WANT = process.argv.slice(7);
process.env.PORT = PORT;
process.env.RCON = RCONP;
const L = require('./bot-lib');
const { sleep, waitFor, Vec3 } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR, 'banc-deathrun');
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
  bot.on('bossBarCreated', (b) => { bot.barres[b.entityUUID] = b; });
  bot.on('bossBarUpdated', (b) => { bot.barres[b.entityUUID] = b; });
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
/** Lance une partie de Death Run sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre deathrun');
  await sleep(1200);
  rcon(`leqg minijeux lancer deathrun ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_deathrun_/.test(dim(n) || '')), 60000, 400);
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
/** Les compteurs mj.deathrun.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1, autres = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.deathrun\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  if (autres.length) await waitFor(() => { const x = lire(); return autres.every(([k, m]) => (x[k] || 0) >= m); }, 75000, 1000);
  return lire();
}
const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);

/** Change des réglages de jeux.deathrun (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  deathrun:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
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
/** Les objets du Death Run : rien de tout ça au salon. */
const JEU = /"minecraft:lever"|wooden_sword/;
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'slowness'), `${label} ${n} au salon : plus d'effet du jeu`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(!JEU.test(rcon(`data get entity ${n} Inventory`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole du salon, plus d'objet du jeu`, rcon(`data get entity ${n} Inventory`).slice(0, 200));
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
}
const logDepuis = (l0) => logText().slice(l0);
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/Death Run : |Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|Death Run : ).*/g) || []).slice(0, 3).join(' | ')]; };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
async function attendreDepart (bots, since, ms = 60000) {
  const ok = await waitFor(() => bots.every((b) => said(b, /Death Run (?:: (?:visite\. )?Carte|· )/, since[b.username] || 0)), ms, 200);
  // le nom du piégeur arrive dans un message à part, juste après (rien en visite)
  if (ok && bots.length > 1) await waitFor(() => bots.some((b) => piegeursAnnonces(b, since[b.username] || 0).length > 0), 3000, 100);
  return ok;
}
/** Le nom du piégeur (ou des piégeurs) annoncé depuis ce repère. */
function piegeursAnnonces (bot, since) {
  const m = bot.inbox.slice(since).reverse().map((x) => x.match(/(?:[Ll]e piégeur est|[Ll]es piégeurs sont) (.+)\.$/)).find(Boolean);
  return m ? m[1].split(/, | et /) : [];
}
const tp = (w, n, [x, y, z], yaw = 0, pitch = 0) => rcon(`execute in ${w} run tp ${n} ${x} ${y} ${z} ${yaw} ${pitch}`);
const est = (w, b, etatBloc = null) => /Test passed/.test(rcon(`execute in ${w} if block ${b.x} ${b.y} ${b.z} ${norme(etatBloc || b.etat)}`));
const norme = (e) => e.includes(':') && !e.startsWith('minecraft:') && /^[a-z_]+:/.test(e) ? e : (e.startsWith('minecraft:') ? e : `minecraft:${e}`);
/** Combien de ces blocs ont cet état (ou leur état « repos » du relevé) : une seule commande RCON. */
function combienSont (w, blocs, etatDe = (b) => b.etat) {
  if (!blocs.length) return 0;
  let n = 0;
  for (let i = 0; i < blocs.length; i += 60) {
    const out = rcon(...blocs.slice(i, i + 60).map((b) => `execute in ${w} if block ${b.x} ${b.y} ${b.z} ${norme(etatDe(b))}`));
    n += (out.match(/Test passed/g) || []).length;
  }
  return n;
}
const voyant = (w, p, couleur) => combienSont(w, p.voyants, () => `minecraft:${couleur}_concrete`) === p.voyants.length;
const nbEntites = (w, sel) => { const m = rcon(`execute in ${w} positioned 0 80 0 if entity ${sel}`).match(/count: (\d+)/i); return m ? Number(m[1]) : 0; };
/** Les barrières dans une boîte (sans rien changer : on remplace les barrières par des barrières). */
function barrieres (w, x1, y1, z1, x2, y2, z2) {
  let n = 0;
  for (let x = x1; x <= x2; x += 40) {
    const out = rcon(`execute in ${w} run fill ${x} ${y1} ${z1} ${Math.min(x + 39, x2)} ${y2} ${z2} minecraft:barrier replace minecraft:barrier`);
    const m = out.match(/(\d+) blocks?/i);
    if (m && !/No blocks/i.test(out)) n += Number(m[1]);
  }
  return n;
}
/** Le milieu d'un piège, debout sur un bloc de sa zone (z le plus proche du milieu). */
function surLePiege (carte, p) {
  const R = RELEVE[carte];
  const x = Math.floor((p.x1 + p.x2 + 1) / 2);
  const cells = R.debout[String(x)] || [];
  const best = cells.slice().sort((a, b) => Math.abs(a[0]) - Math.abs(b[0]))[0] || [0, p.sol];
  return [x + 0.5, best[1] + 1, best[0] + 0.5];
}
/** Où se tient un piégeur en face du bouton de ce piège (dans la cabine). */
const faceAuBouton = (p) => [p.bouton.x + 0.5, p.bouton.y - 1, 6.5];

/** Peut-on se tenir sur cette case (carte, colonne x, rangée z) ? Sa hauteur, ou null. */
function caseDe (carte, x, z) {
  const R = RELEVE[carte];
  if (x === R.xDepart) return Math.abs(z) <= 3 ? R.sol[x - R.xMin] : null; // la herse, ouverte au départ
  const c = (R.debout[String(x)] || []).find((e) => e[0] === z);
  if (c) return c[1];
  if (x > R.xArrivee + 6 || x < R.xDepart) return Math.abs(z) <= 3 ? R.sol[Math.min(R.sol.length - 1, Math.max(0, x - R.xMin))] : null;
  return null;
}
/** Le chemin d'un coureur : pour chaque colonne, la case où marcher (la plus proche de la précédente). */
function chemin (carte) {
  const R = RELEVE[carte];
  const pts = [];
  let z = 0;
  for (let x = R.xDepart; x <= R.xArrivee + 4; x++) {
    const cells = [];
    for (let k = -3; k <= 3; k++) { const h = caseDe(carte, x, k); if (h !== null) cells.push([k, h]); }
    if (!cells.length) { pts.push({ x, vide: true }); continue; }
    const best = cells.slice().sort((a, b) => Math.abs(a[0] - z) - Math.abs(b[0] - z) || Math.abs(a[0]) - Math.abs(b[0]))[0];
    z = best[0];
    pts.push({ x, z, h: best[1] });
  }
  return pts;
}
/**
 * Fait courir un bot le long du parcours (de sa place jusqu'à xFin) : il vise la case suivante du chemin, se décale
 * d'abord sur la bonne rangée s'il le peut, saute avant un trou ou une marche. Rend {arrive, retours, chutes, bloque} :
 * retours = renvoyé en arrière de plus de 2,5 blocs (mur invisible, endroit sûr après une chute).
 */
async function courir (bot, carte, xFin, msMax = 150000) {
  const pts = chemin(carte);
  const pt = (x) => pts.find((p) => p.x === x);
  const fin = Date.now() + msMax;
  let retours = 0; let chutes = 0; let dernierX = bot.entity.position.x; let immobile = 0; let bloqueA = null;
  let enChute = false; const ou = [];
  try {
    while (Date.now() < fin) {
      const p = bot.entity.position;
      if (p.x >= xFin) return { arrive: true, retours, chutes, ou, bloque: bloqueA };
      if (p.x < dernierX - 2.5) retours++;
      if (Math.abs(p.x - dernierX) < 0.01) immobile++; else immobile = 0;
      dernierX = p.x;
      const cx = Math.floor(p.x); const cz = Math.floor(p.z);
      const hIci = caseDe(carte, cx, cz);
      if (p.y < (pt(cx) && !pt(cx).vide ? pt(cx).h : 80) - 0.5) { if (!enChute) { chutes++; ou.push(`${p.x.toFixed(1)},${p.y.toFixed(1)},${p.z.toFixed(1)}`); } enChute = true; } else enChute = false;
      // la prochaine case du chemin (au moins une colonne devant)
      let cible = null;
      for (let x = cx + 1; x <= cx + 5; x++) { const s = pt(x); if (s && !s.vide) { cible = s; break; } }
      if (!cible) cible = { x: cx + 1, z: cz, h: Math.floor(p.y) - 1 };
      // se décaler d'abord sur la rangée de la cible, si la colonne d'ici le permet
      let vise = new Vec3(cible.x + 0.5, cible.h + 1.6, cible.z + 0.5);
      let avance = true;
      if (Math.abs(p.z - (cible.z + 0.5)) > 0.6 && caseDe(carte, cx, cible.z) !== null && caseDe(carte, cx + 1, cz) === null) {
        vise = new Vec3(p.x + 0.35, cible.h + 1.6, cible.z + 0.5);
        avance = Math.abs(p.z - (cible.z + 0.5)) < 0.3;
      }
      await bot.lookAt(vise, true);
      bot.setControlState('forward', true);
      bot.setControlState('sprint', avance);
      const xD = Math.floor(p.x + 0.7);
      const hDevant = caseDe(carte, xD, Math.floor(p.z + (cible.z + 0.5 - p.z) * 0.3));
      const trou = xD > cx && hDevant === null;
      const monte = hDevant !== null && hIci !== null && hDevant > hIci;
      bot.setControlState('jump', bot.entity.onGround && (trou || monte || immobile > 8));
      if (immobile > 60 && !bloqueA) bloqueA = `${p.x.toFixed(1)},${p.y.toFixed(1)},${p.z.toFixed(1)}`;
      await sleep(50);
    }
    const q = bot.entity.position;
    return { arrive: false, retours, chutes, ou, bloque: bloqueA || `${q.x.toFixed(1)},${q.y.toFixed(1)},${q.z.toFixed(1)}` };
  } finally {
    bot.clearControlStates();
  }
}

const S = {};
/** D1 : sonde (seul sur une carte, on attend une minute pour regarder à la main). */
S.D1 = async () => {
  const remettre = await regler({ 'joueurs-min': 1, 'pieges-tout-seuls': 'false' });
  try {
    const { bots } = await preparer(['Dp1']);
    await depart(bots[0]);
    const w = await lancer(bots, process.env.CARTE || 'temple', 7);
    console.log('MONDE', w);
    await sleep(Number(process.env.ATTENTE || 60000));
    rcon('leqg minijeux arreter tout');
    await sleep(3000);
    await retour(bots[0]);
    await quit(bots[0]);
  } finally { await remettre(); }
};
const CARTE_D0 = process.env.CARTE || 'temple';

/** D0 : exploration (seul sur le Temple, on regarde ce qui se passe). */
S.D0 = async () => {
  const remettre = await regler({ 'joueurs-min': 1, 'pieges-tout-seuls': 'false', 'recharge-pourcent': 50 });
  try {
    const { bots } = await preparer(['Dz1']);
    const a = bots[0];
    await depart(a);
    const r0 = reperes(bots);
    const w = await lancer(bots, CARTE_D0, 7);
    console.log('monde', w, await attendreDepart(bots, r0));
    console.log(a.inbox.slice(r0.Dz1).join('\n'));
    await titreSoon(a, /Partez/, 0, 12000);
    await sleep(800);
    const r = await courir(a, CARTE_D0, RELEVE[CARTE_D0].xArrivee + 1.5, 150000);
    console.log('course', JSON.stringify(r), pos('Dz1'));
    const q = pos('Dz1');
    for (let y = Math.floor(q.y) - 2; y <= Math.floor(q.y) + 1; y++) {
      const l = [];
      for (let z = -4; z <= 3; z++) { const m = rcon(`execute in ${w} run data get block ${Math.floor(q.x)} ${y} ${z}`); l.push(z + ':' + (rcon(`execute in ${w} if block ${Math.floor(q.x)} ${y} ${z} minecraft:air`).includes('passed') ? '.' : '#')); void m; }
      console.log(y, l.join(' '));
    }
    console.log(a.inbox.slice(r0.Dz1).join('\n'));
    console.log(a.titres.slice(-6).join('\n'));
    rcon('leqg minijeux arreter tout');
    await sleep(3000);
    await retour(a);
    await quit(a);
  } finally { await remettre(); }
};


// ════════════════════════════════════════════════════════════
//  Outils des scénarios
// ════════════════════════════════════════════════════════════

async function partie (tag, names, carte, reglages = {}, graine = 7) {
  const remettre = await regler({ 'recharge-pourcent': 50, ...reglages });
  const { bots, avant } = await preparer(names);
  const B = Object.fromEntries(bots.map((b) => [b.username, b]));
  const uu = {}; const s0 = {};
  for (const n of names) { uu[n] = uuidOf(n); s0[n] = await compteurs(uu[n]); }
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const w = await lancer(bots, carte, graine);
  check(await attendreDepart(bots, r0), `${tag} départ (${carte})`, bots[0].inbox.slice(r0[names[0]]).join(' | '));
  await waitFor(() => piegeursAnnonces(bots[0], r0[names[0]]).length > 0, 4000, 100);
  const pieg = piegeursAnnonces(bots[0], r0[names[0]]);
  return { remettre, bots, B, avant, r0, w, pieg, uu, s0, coureurs: names.filter((n) => !pieg.includes(n)) };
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
const attendrePartez = (bot, ms = 12000) => titreSoon(bot, /Partez/, Math.max(0, bot.titres.length - 6), ms);
/** Le piégeur appuie sur le bouton du pupitre de ce piège (il se met en face, dans sa cabine). */
async function appuyer (bot, w, p, essais = 3) {
  // avec beaucoup de joueurs, le bot peut ne pas avoir encore reçu le morceau de la cabine : on attend le bouton,
  // et on réessaie tant que le voyant du pupitre ne passe pas à l'orange (ou au gris pour un piège unique)
  const v = p.voyants[0];
  const parti = () => /passed/.test(rcon(`execute in ${w} if block ${v.x} ${v.y} ${v.z} minecraft:orange_concrete`)) ||
    /passed/.test(rcon(`execute in ${w} if block ${v.x} ${v.y} ${v.z} minecraft:gray_concrete`));
  for (let essai = 0; essai < essais; essai++) {
    tp(w, bot.username, faceAuBouton(p), 180, 35);
    await sleep(900);
    await waitFor(() => /button/.test((bot.blockAt(new Vec3(p.bouton.x, p.bouton.y, p.bouton.z)) || {}).name || ''), 5000, 200);
    const b = bot.blockAt(new Vec3(p.bouton.x, p.bouton.y, p.bouton.z));
    if (!b) continue;
    try { await bot.activateBlock(b); } catch (e) { continue; }
    if (await waitFor(parti, 1500, 100)) { await sleep(300); return true; }
  }
  return false;
}
/** Le piégeur déclenche ce piège à la télécommande (clic droit, en face, sans viser de bouton). */
async function telecommande (bot, w, p) {
  tp(w, bot.username, [p.bouton.x + 0.5, p.bouton.y - 1, 7.5], 0, -60);
  await sleep(900);
  bot.setQuickBarSlot(4);
  await sleep(200);
  bot.activateItem();
  await sleep(150);
  bot.deactivateItem();
  await sleep(300);
}
const piege = (carte, i) => RELEVE[carte].pieges[i];
const tuer = (n) => rcon(`damage ${n} 500 minecraft:generic_kill`);

// ════════════════════════════════════════════════════════════
//  R1 : la partie complète à quatre
// ════════════════════════════════════════════════════════════
S.R1 = async () => {
  const l0 = logText().length;
  const names = ['Ra1', 'Ra2', 'Ra3', 'Ra4'];
  const { remettre, bots, B, avant, w, pieg, coureurs, uu, s0 } = await partie('R1', names, 'temple', { 'chacun-son-tour-jusqua': 0 });
  try {
    check(pieg.length === 1, 'R1 un seul piégeur annoncé', pieg.join(', '));
    const T = B[pieg[0]]; const [A, C, D] = coureurs.map((n) => B[n]);
    const tn = T.username;
    check(titre(T, /Tu es le piégeur/) && coureurs.every((n) => titre(B[n], /Tu es coureur/)), 'R1 titres des rôles');
    check(slotId(tn, 4) === 'lever', 'R1 le piégeur a sa télécommande (case 5)', String(slotId(tn, 4)));
    const pT = pos(tn);
    check(pT.z > 4.8 && pT.z < 8.2 && pT.y > 83, 'R1 le piégeur est dans sa cabine', `${pT}`);
    check(coureurs.every((n) => pos(n).x < 0), 'R1 les coureurs sont dans la salle de départ');
    check(mode(coureurs[0]) === 2 && mode(tn) === 2, 'R1 mode aventure', `${mode(coureurs[0])} ${mode(tn)}`);
    const H = RELEVE.temple.herseDepart;
    check(combienSont(w, H) === H.length, 'R1 la herse du départ est fermée pendant les rôles');
    // un coureur fonce sur la herse : il ne passe pas
    await L.walkTowards(A, new Vec3(10, 81.6, 0.5), 2500, { sprint: true });
    check(pos(A.username).x < 0.2, 'R1 la herse fermée retient les coureurs', `${pos(A.username)}`);
    // le piégeur appuie trop tôt
    const p1 = piege('temple', 0);
    const ab0 = T.actionBars.length;
    await appuyer(T, w, p1, 1); // un seul appui : un nouvel essai pourrait tomber après le départ
    check(await barreSoon(T, /Attends le départ/, ab0, 3000), 'R1 bouton avant le départ : « Attends le départ des coureurs ! »', T.actionBars.slice(ab0).join(' | '));
    check(voyant(w, p1, 'lime'), 'R1 voyants verts au départ');
    check(await attendrePartez(A), 'R1 « Partez ! »');
    await sleep(500);
    check(combienSont(w, H, () => 'minecraft:air') === H.length, 'R1 la herse s\'ouvre');
    check(/Death Run/.test(titresBarres(A).join(' ')), 'R1 barre de boss', titresBarres(A).join(' | '));
    // A sur les trappes, le piégeur appuie
    tp(w, A.username, surLePiege('temple', p1), -90);
    await sleep(700);
    const tA = C.inbox.length;
    check(await appuyer(T, w, p1), 'R1 le piégeur clique le bouton');
    check(await waitFor(() => voyant(w, p1, 'orange'), 1500, 100), 'R1 voyants orange : le piège est en marche');
    // l'avertissement (avertissement-ms : 0,4 s) passe avant que les trappes s'ouvrent
    check(await waitFor(() => combienSont(w, p1.blocs) < p1.blocs.length, 1500, 50), 'R1 les trappes s\'ouvrent (après l\'avertissement)');
    check(await saidSoon(C, new RegExp(`${A.username} s'est fait piéger : « ${p1.nom} » \\(par ${tn}\\)`), tA, 5000), 'R1 coureur piégé, crédité au piégeur', C.inbox.slice(tA).join(' | '));
    check(await waitFor(() => mode(A.username) === 3, 3000, 200), 'R1 le coureur piégé regarde en spectateur');
    check(await waitFor(() => voyant(w, p1, 'red'), 4000, 100), 'R1 voyants rouges : le piège se recharge');
    check(combienSont(w, p1.blocs) === p1.blocs.length, 'R1 les trappes se referment après le coup');
    const ab1 = T.actionBars.length;
    await appuyer(T, w, p1, 1); // un seul appui : un nouvel essai tomberait après la recharge
    check(await barreSoon(T, /se recharge \(\d+ s\)/, ab1, 3000), 'R1 réappuyer pendant la recharge : « se recharge (N s) »', T.actionBars.slice(ab1).join(' | '));
    check(await waitFor(() => voyant(w, p1, 'lime'), 9000, 200), 'R1 voyants verts : le piège est de nouveau prêt');
    // C court tout le parcours jusqu'à l'arrivée
    const tC = D.inbox.length;
    const r = await courir(C, 'temple', RELEVE.temple.xArrivee + 1.5);
    check(r.arrive, 'R1 un coureur court tout le Temple jusqu\'à l\'arrivée', JSON.stringify(r));
    check(await saidSoon(D, new RegExp(`${C.username} arrive 1er en \\d:\\d\\d\\.\\d !`), tC, 5000), 'R1 « … arrive 1er en m:ss.d ! »', D.inbox.slice(tC).join(' | '));
    check(await titreSoon(C, /Premier/, 0, 3000), 'R1 titre « Premier ! »');
    check(await waitFor(() => slotId(C.username, 0) === 'wooden_sword', 3000, 200), 'R1 la chasse : l\'arrivé a son épée');
    const G = RELEVE.temple.herseCabine;
    check(combienSont(w, G, () => 'minecraft:air') === G.length, 'R1 la grille de la cabine s\'ouvre');
    check(titre(T, /arrivés viennent te chercher/), 'R1 le piégeur est prévenu');
    // C monte dans la cabine et attrape le piégeur
    const q = pos(tn);
    tp(w, C.username, [q.x + 1.2, q.y, 6.5], 90);
    await sleep(800);
    const tP = D.inbox.length;
    for (let i = 0; i < 20 && mode(tn) !== 3; i++) {
      const e = C.players[tn] && C.players[tn].entity;
      if (e) { await C.lookAt(e.position.offset(0, 1.5, 0), true); C.attack(e); }
      if (i % 5 === 0) console.log(`   chasse : entité=${!!e} C=${pos(C.username)} T=${pos(tn)} vie=${vie(tn)}`);
      await sleep(650);
    }
    check(mode(tn) === 3, 'R1 le piégeur attrapé dans sa cabine (spectateur)');
    check(await saidSoon(D, new RegExp(`${tn} s'est fait attraper dans sa cabine \\(par ${C.username}\\)`), tP, 3000), 'R1 « … s\'est fait attraper dans sa cabine (par …) »', D.inbox.slice(tP).join(' | '));
    check(said(D, /les pièges sont arrêtés/, tP), 'R1 « les pièges sont arrêtés »');
    check(await waitFor(() => voyant(w, piege('temple', 3), 'gray'), 2000, 100), 'R1 voyants gris : plus de piège');
    // D arrive deuxième : fin de la manche
    tp(w, D.username, [RELEVE.temple.xArrivee - 3.5, RELEVE.temple.sol[RELEVE.temple.xArrivee - 4 - RELEVE.temple.xMin] + 1, 0.5], -90);
    await sleep(600);
    const tF = A.inbox.length;
    const r2 = await courir(D, 'temple', RELEVE.temple.xArrivee + 1.5, 20000);
    check(r2.arrive, 'R1 un deuxième coureur arrive', JSON.stringify(r2));
    check(await saidSoon(A, new RegExp(`${D.username} arrive 2e en`), tF, 4000), 'R1 « … arrive 2e en … »', A.inbox.slice(tF).join(' | '));
    check(await saidSoon(A, /Death Run · arrivée en \d:\d\d\.\d · 1 coureur éliminé\./, tF, 6000)
      && await saidSoon(A, new RegExp(`Death Run : ${C.username} gagne !`), tF, 6000)
      && A.inbox.slice(tF).filter((m) => new RegExp(`${C.username} gagne`).test(m)).length === 1,
    'R1 fin : « arrivée en … · 1 coureur éliminé », une seule ligne « C gagne ! »', A.inbox.slice(tF).join(' | '));
    check(await saidSoon(A, new RegExp(`Meilleur piégeur : ${tn} \\(1 coureur piégé\\) · le plus rapide : ${C.username}`), tF, 8000), 'R1 bilan : meilleur piégeur, le plus rapide', A.inbox.slice(tF).join(' | '));
    check(await saidSoon(C, /Ton Death Run : 1 arrivée \(meilleur temps \d:\d\d\.\d\)\./, tF, 8000), 'R1 bilan personnel « Ton Death Run : 1 arrivée (meilleur temps …) »', C.inbox.slice(tF).filter((m) => /Ton Death Run/.test(m)).join(' | '));
    check(await saidSoon(C, /Rejouer au Death Run/, tF, 30000), 'R1 revanche proposée');
    const s1 = {};
    s1[C.username] = await compteurs(uu[C.username], 'mj.deathrun.victoires-coureur', (s0[C.username]['mj.deathrun.victoires-coureur'] || 0) + 1);
    s1[tn] = await compteurs(uu[tn], 'mj.deathrun.morts-piegees', (s0[tn]['mj.deathrun.morts-piegees'] || 0) + 1);
    s1[A.username] = await compteurs(uu[A.username], 'mj.deathrun.parties', (s0[A.username]['mj.deathrun.parties'] || 0) + 1);
    const c = C.username;
    check(dl(s0[c], s1[c], 'mj.deathrun.parties') === 1 && dl(s0[c], s1[c], 'mj.deathrun.victoires') === 1 && dl(s0[c], s1[c], 'mj.deathrun.arrivees') === 1 && (s1[c]['mj.deathrun.meilleur-temps-temple'] || 0) > 10000,
      'R1 stats du gagnant : partie, victoire, victoire de coureur, arrivée, meilleur temps', JSON.stringify(s1[c]));
    check(dl(s0[tn], s1[tn], 'mj.deathrun.pieges') === 1 && dl(s0[tn], s1[tn], 'mj.deathrun.morts-piegees') === 1 && !dl(s0[tn], s1[tn], 'mj.deathrun.victoires'),
      'R1 stats du piégeur : 1 piège, 1 coureur piégé, pas de victoire', JSON.stringify(s1[tn]));
    check(dl(s0[A.username], s1[A.username], 'mj.deathrun.parties') === 1 && !dl(s0[A.username], s1[A.username], 'mj.deathrun.arrivees'), 'R1 stats du coureur piégé', JSON.stringify(s1[A.username]));
    await finPropre('R1', names, bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  R2 : le piégeur gagne (coureur piégé, puis temps écoulé)
// ════════════════════════════════════════════════════════════
S.R2 = async () => {
  let l0 = logText().length;
  {
    const names = ['Rb1', 'Rb2'];
    const { remettre, bots, B, avant, w, pieg, coureurs, s0: s00 } = await partie('R2a', names, 'usine', { 'chacun-son-tour-jusqua': 0 });
    try {
      const T = B[pieg[0]]; const A = B[coureurs[0]];
      const s0 = s00[T.username];
      check(await attendrePartez(A), 'R2a « Partez ! »');
      // le premier piège à pistons de l'Usine (ou la presse), à la télécommande
      const i = RELEVE.usine.pieges.findIndex((p) => p.type === 'PRESSE');
      const p = piege('usine', i);
      tp(w, A.username, surLePiege('usine', p), -90);
      await sleep(600);
      const t0 = T.inbox.length;
      await telecommande(T, w, p);
      check(await waitFor(() => voyant(w, p, 'orange'), 1500, 100), `R2a télécommande : « ${p.nom} » en marche`);
      check(await saidSoon(T, new RegExp(`${A.username} s'est fait (piéger : « ${p.nom} »|écraser)`), t0, 5000), 'R2a coureur écrasé par la presse', T.inbox.slice(t0).join(' | '));
      check(await saidSoon(T, /Death Run · personne n'arrive au bout · 1 coureur éliminé\./, t0, 5000)
        && await saidSoon(T, new RegExp(`Death Run : ${T.username} gagne !`), t0, 5000), 'R2a « personne n\'arrive au bout · 1 coureur éliminé », « T gagne ! »', T.inbox.slice(t0).join(' | '));
      check(await titreSoon(T, /gagne/, 0, 5000), 'R2a titre de la victoire');
      const s1 = await compteurs(uuidOf(T.username), 'mj.deathrun.victoires-piegeur', (s0['mj.deathrun.victoires-piegeur'] || 0) + 1);
      check(dl(s0, s1, 'mj.deathrun.victoires') === 1 && dl(s0, s1, 'mj.deathrun.victoires-piegeur') === 1, 'R2a stats : victoire de piégeur', JSON.stringify(s1));
      await finPropre('R2a', names, bots, avant, l0);
    } finally { await remettre(); }
  }
  l0 = logText().length;
  {
    const names = ['Rc1', 'Rc2', 'Rc3'];
    const { remettre, bots, B, avant, pieg } = await partie('R2b', names, 'glace', { 'duree-manche-secondes': 60, 'chacun-son-tour-jusqua': 0 });
    try {
      const T = B[pieg[0]];
      const t0 = T.inbox.length;
      check(await saidSoon(T, /Death Run · temps écoulé\.$/, t0, 80000)
        && await saidSoon(T, new RegExp(`Death Run : ${T.username} gagne !`), t0, 5000), 'R2b « temps écoulé. » (sans « 0 coureur »), « T gagne ! »', T.inbox.slice(t0).join(' | '));
      await finPropre('R2b', names, bots, avant, l0);
    } finally { await remettre(); }
  }
};

// ════════════════════════════════════════════════════════════
//  R3 : chacun son tour (trois manches, trois piégeurs), puis le piégeur d'avant évité
// ════════════════════════════════════════════════════════════
S.R3 = async () => {
  const l0 = logText().length;
  const names = ['Rd1', 'Rd2', 'Rd3'];
  const { remettre, bots, B, avant, r0, pieg } = await partie('R3', names, 'usine', { manches: 1, 'chacun-son-tour-jusqua': 4 });
  try {
    const a = B.Rd1;
    check(said(a, /3 manches, chacun sera piégeur une fois/, r0.Rd1), 'R3 annonce : 3 manches, chacun piégeur une fois');
    const piegeurs = [pieg[0]];
    let ti = 0;
    for (let m = 1; m <= 3; m++) {
      const t = a.inbox.length;
      check(await titreSoon(a, /Partez/, ti, 15000), `R3 manche ${m} : départ`);
      const tm = B[piegeurs[m - 1]];
      void tm;
      for (const n of names.filter((x) => x !== piegeurs[m - 1])) tuer(n);
      check(await saidSoon(a, /Death Run · personne n'arrive, .+ gagne la manche/, t, 6000), `R3 manche ${m} : le piégeur gagne la manche`, a.inbox.slice(t).join(' | '));
      check(said(a, /Points : /, t), `R3 manche ${m} : les points`);
      if (m < 3) {
        check(await titreSoon(a, /Manche suivante/, 0, 4000), `R3 manche ${m} : entracte`);
        const t2 = a.inbox.length;
        check(await saidSoon(a, new RegExp(`Manche ${m + 1} sur 3 : le piégeur est`), t2, 12000), `R3 manche ${m + 1} annoncée`, a.inbox.slice(t2).join(' | '));
        ti = a.titres.length;
        const p = piegeursAnnonces(a, t2);
        piegeurs.push(p[0]);
        check(names.every((n) => mode(n) === 2), `R3 manche ${m + 1} : tout le monde revient (aventure)`);
      }
    }
    check(new Set(piegeurs).size === 3, 'R3 trois piégeurs différents', piegeurs.join(', '));
    check(await waitFor(() => /Partie deathrun_\d+ terminée : (?!arrêtée)/.test(logText().slice(l0)), 10000, 200), 'R3 fin de la partie (après la 3e manche)', (logText().slice(l0).match(/Partie deathrun_\d+ terminée : .*/) || [''])[0]);
    await finPropre('R3', names, bots, avant, l0);
    // une nouvelle partie à deux : le piégeur n'est pas le dernier piégeur de la partie d'avant… s'il y a le choix
    const l1 = logText().length;
    const { remettre: rem2, bots: b2, avant: av2, pieg: p2 } = await partie('R3b', ['Rd3', 'Rd4'], 'temple', { 'chacun-son-tour-jusqua': 0 });
    try {
      check(p2[0] === 'Rd4', 'R3b le piégeur de la partie d\'avant est évité', p2.join(', '));
      rcon('leqg minijeux arreter tout');
      await finPropre('R3b', ['Rd3', 'Rd4'], b2, av2, l1);
    } finally { await rem2(); }
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  R4 : seul, chaque piège de chaque carte se déclenche, agit, puis est remis
// ════════════════════════════════════════════════════════════
S.R4 = async () => {
  const remettre = await regler({ 'joueurs-min': 1, 'pieges-tout-seuls': 'true', 'recharge-pourcent': 50, 'duree-manche-secondes': 900 });
  try {
    const l0 = logText().length;
    const { bots, avant } = await preparer(['Rv1']);
    const a = bots[0];
    for (const carte of ['temple', 'usine', 'glace']) {
      await depart(a);
      const r0 = reperes(bots);
      const w = await lancer(bots, carte, 7);
      check(await attendreDepart(bots, r0), `R4 ${carte} : visite`);
      check(said(a, /visite\. .*les pièges se déclenchent tout seuls/, r0.Rv1), `R4 ${carte} : annonce de la visite`);
      check(await attendrePartez(a), `R4 ${carte} : départ`);
      const R = RELEVE[carte];
      for (const p of R.pieges) {
        const ou = surLePiege(carte, p);
        const ti = a.titres.length;
        let parti = false; let effet = false;
        const fin = Date.now() + 12000;
        tp(w, 'Rv1', ou, -90);
        while (Date.now() < fin && !parti) {
          if (voyant(w, p, 'orange')) parti = true; else { await sleep(150); if (Math.abs(pos('Rv1').x - ou[0]) > 1.5 && !parti) tp(w, 'Rv1', ou, -90); }
        }
        // l'effet du piège dans le monde
        const t1 = Date.now();
        while (Date.now() - t1 < Math.min(p.actifMs, 2500) && !effet) {
          if (p.blocs.length && combienSont(w, p.blocs) < p.blocs.length) effet = true;
          else if (p.mecanisme === 'PROJECTILES' && nbEntites(w, `@e[type=minecraft:arrow,x=${p.x1 - 2},y=${p.sol},z=-5,dx=${p.x2 - p.x1 + 4},dy=6,dz=10]`) > 0) effet = true;
          else if (p.mecanisme === 'CHUTE' && nbEntites(w, `@e[type=minecraft:falling_block,x=${p.x1 - 2},y=${p.sol},z=-5,dx=${p.x2 - p.x1 + 4},dy=12,dz=10]`) > 0) effet = true;
          else if (p.mecanisme === 'PENDULE' && nbEntites(w, `@e[type=minecraft:block_display,x=${p.x1 - 3},y=${p.sol},z=-6,dx=${p.x2 - p.x1 + 6},dy=14,dz=12]`) > 0) effet = true;
          else if (p.mecanisme === 'POUSSEE' && !p.blocs.length && Math.abs(pos('Rv1').z - ou[2]) > 0.8) effet = true;
          else await sleep(120);
        }
        const rate = await titreSoon(a, /Raté/, ti, p.mecanisme === 'REMPLISSAGE' ? 3500 : 2500);
        console.log(`   ${carte} ${p.numero} ${p.type} « ${p.nom} » : parti=${parti} effet=${effet} raté=${rate}`);
        check(parti, `R4 ${carte} ${p.numero} « ${p.nom} » se déclenche tout seul quand on est dessus`);
        check(effet || p.mecanisme === 'POUSSEE' || p.mecanisme === 'REMPLISSAGE' && !p.blocs.length, `R4 ${carte} ${p.numero} « ${p.nom} » : son effet se voit (${p.mecanisme})`);
        // on sort de la zone, puis il doit être remis
        const R0 = R.debout[String(p.x1 - 2)] || [[0, p.sol]];
        tp(w, 'Rv1', [p.x1 - 1.5, R0[0][1] + 1, (R0.find((c) => c[0] === 0) || R0[0])[0] + 0.5], -90);
        const attente = p.actifMs + (p.unique ? 500 : p.rechargeMs / 2) + 2500;
        const ok = await waitFor(() => combienSont(w, p.blocs) === p.blocs.length && voyant(w, p, p.unique ? 'gray' : 'lime'), attente, 300);
        check(ok, `R4 ${carte} ${p.numero} « ${p.nom} » remis (blocs de la carte, voyant ${p.unique ? 'gris : unique' : 'vert'})`, `${combienSont(w, p.blocs)}/${p.blocs.length}`);
        if (p.mecanisme === 'CHUTE' || p.mecanisme === 'PENDULE' || p.mecanisme === 'PROJECTILES') {
          check(await waitFor(() => nbEntites(w, `@e[type=!minecraft:player,type=!minecraft:firework_rocket,tag=!leqg_deathrun_decor,x=${p.x1 - 3},y=${p.sol - 8},z=-6,dx=${p.x2 - p.x1 + 6},dy=24,dz=12]`) === 0, 4000, 300),
            `R4 ${carte} ${p.numero} : plus rien qui traîne (flèches, blocs, lames)`);
        }
      }
      check(mode('Rv1') === 2, `R4 ${carte} : jamais éliminé en visite`);
      rcon('leqg minijeux arreter tout');
      await waitFor(() => dim('Rv1') === 'leqg:minijeux', 15000, 300);
      await waitFor(() => arenaDirs().length === 0, 15000, 500);
    }
    propreAuSalon('Rv1', 'R4');
    await retour(a);
    comparerSurvie('Rv1', avant.Rv1, 'R4');
    const [ok, err] = sansErreur(l0);
    check(ok, 'R4 aucune erreur', err);
    await quit(a);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  R5 : seul, pièges endormis : chaque parcours de bout en bout, aucun mur invisible
// ════════════════════════════════════════════════════════════
S.R5 = async () => {
  const remettre = await regler({ 'joueurs-min': 1, 'pieges-tout-seuls': 'false', 'duree-manche-secondes': 900 });
  try {
    const l0 = logText().length;
    const { bots, avant } = await preparer(['Rw1']);
    const a = bots[0];
    const uu = uuidOf('Rw1');
    const s0 = await compteurs(uu);
    for (const carte of ['temple', 'usine', 'glace']) {
      await depart(a);
      const r0 = reperes(bots);
      const w = await lancer(bots, carte, 7);
      check(await attendreDepart(bots, r0), `R5 ${carte} : visite`);
      check(said(a, /les pièges dorment/, r0.Rw1), `R5 ${carte} : « les pièges dorment »`);
      const R = RELEVE[carte];
      // aucune barrière à moins de 8 blocs au-dessus des pieds, sur tout le chemin (départ → arrivée)
      let n = 0;
      for (let x = R.xDepart; x <= R.xArrivee + 17; x += 12) {
        const x2 = Math.min(x + 11, R.xArrivee + 17);
        const hMin = Math.min(...R.sol.slice(Math.max(0, x - R.xMin), Math.min(R.sol.length, x2 - R.xMin + 1)));
        const hMax = Math.max(...R.sol.slice(Math.max(0, x - R.xMin), Math.min(R.sol.length, x2 - R.xMin + 1)));
        n += barrieres(w, x, hMin + 1, -3, x2, hMin + 8, 3);
        void hMax;
      }
      check(n === 0, `R5 ${carte} : aucune barrière à moins de 8 blocs au-dessus du chemin`, String(n));
      check(await attendrePartez(a), `R5 ${carte} : départ`);
      await sleep(400);
      const t = a.inbox.length;
      const r = await courir(a, carte, R.xArrivee + 1.5, 180000);
      console.log(`   ${carte} : ${JSON.stringify(r)}`);
      check(r.arrive, `R5 ${carte} : le bot court du départ à l'arrivée (aucun piège impossible, aucun mur)`, JSON.stringify(r));
      check(await saidSoon(a, /Visite : arrivée en \d:\d\d\.\d/, t, 15000), `R5 ${carte} : « Visite : arrivée en … »`, a.inbox.slice(t).join(' | '));
      const chutes = (a.inbox.slice(t).join(' ').match(/après (\d+) chutes?/) || [0, 0])[1];
      console.log(`   ${carte} : ${chutes} chute(s) du bot (sauts ratés)`);
      check(r.retours <= Number(chutes), `R5 ${carte} : jamais renvoyé en arrière sans être tombé (mur invisible)`, `${r.retours} retours, ${chutes} chutes`);
      await waitFor(() => dim('Rw1') === 'leqg:minijeux', 20000, 300);
      await waitFor(() => arenaDirs().length === 0, 15000, 500);
    }
    propreAuSalon('Rw1', 'R5');
    const s1 = await compteurs(uu);
    check(!dl(s0, s1, 'mj.deathrun.parties') && !dl(s0, s1, 'mj.deathrun.arrivees'), 'R5 une visite ne compte rien', JSON.stringify(s1));
    await retour(a);
    comparerSurvie('Rw1', avant.Rw1, 'R5');
    const [ok, err] = sansErreur(l0);
    check(ok, 'R5 aucune erreur', err);
    await quit(a);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  R6 : douze joueurs, deux piégeurs
// ════════════════════════════════════════════════════════════
S.R6 = async () => {
  const l0 = logText().length;
  const names = Array.from({ length: 12 }, (_, i) => `Douze${i + 1}`);
  const remettre = await regler({ 'recharge-pourcent': 50, 'deux-piegeurs-des': 10 });
  try {
    const bots = [];
    for (const n of names) bots.push(await join(n));
    for (const n of names) await settle(n, 200);
    for (const x of bots) await depart(x, 12000);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    const r0 = reperes(bots);
    const w = await lancer(bots, 'glace', 11);
    check(/^leqg:partie_deathrun_/.test(w || '') && names.every((n) => dim(n) === w), 'R6 douze joueurs dans l\'arène', w);
    check(await attendreDepart(bots, r0), 'R6 départ');
    await waitFor(() => piegeursAnnonces(bots[0], r0[names[0]]).length > 0, 4000, 100);
    const pieg = piegeursAnnonces(bots[0], r0[names[0]]);
    check(pieg.length === 2 && said(bots[0], /[Ll]es piégeurs sont/, r0[names[0]]), 'R6 deux piégeurs annoncés', pieg.join(', '));
    check(pieg.every((n) => { const p = pos(n); return p.z > 4.8 && p.z < 8.2; }), 'R6 les deux piégeurs sont dans la cabine');
    const coureurs = names.filter((n) => !pieg.includes(n));
    check(coureurs.every((n) => pos(n).x < 0), 'R6 dix coureurs dans la salle de départ');
    check(await attendrePartez(B[coureurs[0]]), 'R6 « Partez ! »');
    // les trappes du rempart (sûres : la trappe s'ouvre sous les pieds ; les glaçons, eux, tombent au hasard)
    const p = RELEVE.glace.pieges.find((x) => x.type === 'TRAPPES');
    tp(w, coureurs[0], surLePiege('glace', p), -90);
    await sleep(600);
    const t = B[coureurs[1]].inbox.length;
    await appuyer(B[pieg[1]], w, p);
    check(await saidSoon(B[coureurs[1]], new RegExp(`${coureurs[0]} s'est fait piéger : « ${p.nom} » \\(par ${pieg[1]}\\)`), t, 6000), 'R6 un coureur piégé par le second piégeur', B[coureurs[1]].inbox.slice(t).join(' | '));
    check(said(B[coureurs[1]], /9 coureurs en course/, t), 'R6 « 9 coureurs en course »');
    await sleep(3000);
    const m = Number((rcon('mspt').match(/([\d.]+)\/[\d.]+\/[\d.]+,/) || [0, -1])[1]);
    check(m >= 0 && m < 45, 'R6 le serveur tient (temps moyen d\'un tick)', `${m} ms`);
    const tz = reperes(bots);
    rcon('leqg minijeux arreter tout');
    check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500), 'R6 arrêt par l\'admin, retour au salon');
    await sleep(3000);
    check(!bots.some((x) => said(x, /Rejouer au Death Run/, tz[x.username])), 'R6 pas de revanche après un arrêt');
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'R6 arène supprimée');
    for (const n of names) propreAuSalon(n, 'R6');
    const [ok, err] = sansErreur(l0);
    check(ok, 'R6 aucune erreur', err);
    for (const x of bots) await retour(x);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  R7 : départs et /survie à chaque étape
// ════════════════════════════════════════════════════════════
S.R7 = async () => {
  let l0 = logText().length;
  // a) le piégeur part pendant les rôles, un coureur fait /survie pendant les rôles
  {
    const names = ['Re1', 'Re2', 'Re3', 'Re4'];
    const { remettre, bots, B, avant, pieg, coureurs } = await partie('R7a', names, 'temple');
    try {
      const T = B[pieg[0]]; const [A, C, D] = coureurs.map((n) => B[n]);
      const t0 = A.inbox.length;
      check(await retour(D), 'R7a /survie pendant les rôles');
      comparerSurvie(D.username, avant[D.username], 'R7a-roles');
      check(await saidSoon(A, new RegExp(`${D.username} (?:abandonne|est parti)`), t0, 3000), 'R7a « … abandonne »', A.inbox.slice(t0).join(' | '));
      await quit(T);
      const T2 = await join(T.username);
      check(dim(T.username) === 'minecraft:overworld', 'R7a piégeur parti pendant les rôles : en survie à la connexion');
      comparerSurvie(T.username, avant[T.username], 'R7a-piegeur');
      check(await attendrePartez(A), 'R7a la manche part quand même');
      check(await saidSoon(A, /les pièges se déclenchent tout seuls/, t0, 4000), 'R7a « Le piégeur est parti : les pièges se déclenchent tout seuls »', A.inbox.slice(t0).join(' | '));
      // le robot piège un coureur posé sur un piège
      const p = piege('temple', 0);
      const t1 = A.inbox.length;
      tp(dim(C.username), C.username, surLePiege('temple', p), -90);
      check(await saidSoon(A, new RegExp(`${C.username} s'est fait piéger : « ${p.nom} »\\.`), t1, 12000), 'R7a le robot piège (sans crédit à personne)', A.inbox.slice(t1).join(' | '));
      // le spectateur fait /survie
      check(await retour(C), 'R7a /survie en spectateur');
      comparerSurvie(C.username, avant[C.username], 'R7a-spectateur');
      check(mode(C.username) === 0, 'R7a en survie : mode survie');
      // le dernier coureur part : forfait ? non, il reste seul (personne) : la partie s'arrête
      const t2 = A.inbox.length;
      await sleep(500);
      void t2;
      rcon('leqg minijeux arreter tout');
      await waitFor(() => dim(A.username) === 'leqg:minijeux', 15000, 300);
      await finPropre('R7a', [A.username], [A], avant, l0);
      for (const x of [T2, C, D]) await quit(x);
    } finally { await remettre(); }
  }
  // b) le piégeur part pendant la course ; un coureur se déconnecte ; forfait du dernier ; /survie aux résultats
  l0 = logText().length;
  {
    const names = ['Rf1', 'Rf2', 'Rf3'];
    const { remettre, bots, B, avant, pieg, coureurs } = await partie('R7b', names, 'usine');
    try {
      const T = B[pieg[0]]; const [A, C] = coureurs.map((n) => B[n]);
      check(await attendrePartez(A), 'R7b départ');
      await sleep(1000);
      const t0 = A.inbox.length;
      check(await retour(T), 'R7b /survie du piégeur pendant la course');
      comparerSurvie(T.username, avant[T.username], 'R7b-piegeur');
      check(await saidSoon(A, /les pièges se déclenchent tout seuls/, t0, 4000), 'R7b pièges automatiques après le départ du piégeur', A.inbox.slice(t0).join(' | '));
      await quit(C);
      const C2 = await join(C.username);
      check(dim(C.username) === 'minecraft:overworld', 'R7b coureur déconnecté en pleine course : en survie à la connexion');
      comparerSurvie(C.username, avant[C.username], 'R7b-deconnexion');
      check(await saidSoon(A, new RegExp(`Death Run : ${A.username} gagne`), t0, 8000), 'R7b le dernier gagne par forfait', A.inbox.slice(t0).join(' | '));
      await sleep(1500);
      check(dim(A.username).startsWith('leqg:partie_deathrun_'), 'R7b les résultats, dans l\'arène');
      check(await retour(A), 'R7b /survie pendant les résultats');
      check(/barres=0/.test(infos(A.username)), 'R7b en survie : aucune barre de boss du jeu', infos(A.username));
      comparerSurvie(A.username, avant[A.username], 'R7b-resultats');
      await waitFor(() => arenaDirs().length === 0, 20000, 500);
      check(arenaDirs().length === 0, 'R7b arène supprimée');
      check(pending().length === 0, 'R7b coffres de survie rendus');
      const [ok, err] = sansErreur(l0);
      check(ok, 'R7b aucune erreur', err);
      for (const x of [A, T, C2]) await quit(x);
    } finally { await remettre(); }
  }
  // c) /survie dans la file (compte à rebours), puis le piégeur se déconnecte pendant l'entracte entre deux manches
  l0 = logText().length;
  {
    const names = ['Rg1', 'Rg2', 'Rg3'];
    const remettre = await regler({ 'recharge-pourcent': 50, manches: 1, 'chacun-son-tour-jusqua': 4 });
    try {
      const { bots, avant } = await preparer(names);
      const [A, C, D] = bots;
      for (const x of bots) await depart(x);
      const r0 = reperes(bots);
      for (const b of bots) b.chat('/qg rejoindre deathrun');
      check(await saidSoon(A, /Death Run : la partie commence dans/, r0.Rg1, 8000), 'R7c compte à rebours de la file', A.inbox.slice(r0.Rg1).join(' | '));
      check(await retour(D), 'R7c /survie pendant le compte à rebours de la file');
      comparerSurvie(D.username, avant[D.username], 'R7c-file');
      rcon('leqg minijeux lancer deathrun 41 glace');
      await waitFor(() => [A, C].every((b) => /^leqg:partie_deathrun_/.test(dim(b.username) || '')), 60000, 400);
      check(await attendreDepart([A, C], r0), 'R7c départ à deux (deux manches, chacun son tour)');
      check(said(A, /2 manches, chacun sera piégeur une fois/, r0.Rg1), 'R7c « 2 manches, chacun sera piégeur une fois »');
      const pg = piegeursAnnonces(A, r0.Rg1)[0];
      const T = pg === A.username ? A : C; const R = T === A ? C : A;
      check(await titreSoon(R, /Partez/, 0, 15000), 'R7c manche 1 : départ');
      const t1 = R.inbox.length;
      tuer(R.username);
      check(await saidSoon(R, /Death Run · personne n'arrive, .+ gagne la manche/, t1, 6000), 'R7c manche 1 finie', R.inbox.slice(t1).join(' | '));
      check(await titreSoon(R, /Manche suivante/, 0, 5000), 'R7c entracte');
      const t2 = R.inbox.length;
      await quit(T);
      const T2 = await join(T.username);
      check(dim(T.username) === 'minecraft:overworld', 'R7c piégeur déconnecté pendant l\'entracte : en survie à la connexion');
      comparerSurvie(T.username, avant[T.username], 'R7c-entracte', 6000, 6000);
      check(await saidSoon(R, new RegExp(`Death Run : ${R.username} gagne`), t2, 10000) || await waitFor(() => new RegExp(`terminée : ${R.username} gagne`).test(logText().slice(l0)), 10000, 300), 'R7c le dernier gagne par forfait', R.inbox.slice(t2).join(' | '));
      await finPropre('R7c', [R.username], [R], avant, l0);
      for (const x of [T2, D]) await quit(x);
    } finally { await remettre(); }
  }
};

// ════════════════════════════════════════════════════════════
//  R8 : kill -9 après save-all pendant la course
// ════════════════════════════════════════════════════════════
S.R8 = async () => {
  const names = ['Rk1', 'Rk2'];
  const remettre = await regler({});
  try {
    const { bots, avant } = await preparer(names, names);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'glace', 21);
    check(await attendreDepart(bots, r0), 'R8 départ');
    check(await attendrePartez(bots[0]), 'R8 la course a commencé');
    void w;
    rcon('save-all flush');
    await sleep(2500);
    const dirs = arenaDirs();
    kill9();
    check(dirs.length === 1, 'R8 arène sur le disque au moment du plantage', dirs.join(', '));
    start();
    check(arenaDirs().length === 0, 'R8 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
    const again = [];
    for (const n of names) again.push(await join(n));
    await sleep(1500);
    for (const n of names) {
      check(dim(n) === 'minecraft:overworld', `R8 ${n} en survie à la connexion`);
      comparerSurvie(n, avant[n], 'R8');
    }
    check(pending().length === 0, 'R8 coffres rendus, plus aucun en cours');
    for (const x of again) await quit(x);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  R9 : deux parties en même temps et un `leqg reload` pendant la course
// ════════════════════════════════════════════════════════════
S.R9 = async () => {
  const l0 = logText().length;
  const remettre = await regler({ 'recharge-pourcent': 50, 'chacun-son-tour-jusqua': 0 });
  try {
    const { bots, avant } = await preparer(['Rx1', 'Rx2', 'Rx3', 'Rx4']);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    const rA = reperes(bots);
    const wA = await lancer([B.Rx1, B.Rx2], 'temple', 31);
    check(await attendreDepart([B.Rx1, B.Rx2], rA), 'R9 première partie');
    await waitFor(() => piegeursAnnonces(B.Rx1, rA.Rx1).length > 0, 8000, 100); // l'annonce peut suivre le départ
    const pA = piegeursAnnonces(B.Rx1, rA.Rx1);
    const rB = reperes(bots);
    const wB = await lancer([B.Rx3, B.Rx4], 'usine', 32);
    check(wA !== wB && await attendreDepart([B.Rx3, B.Rx4], rB), 'R9 deuxième partie, dans une autre arène', `${wA} ${wB}`);
    await waitFor(() => piegeursAnnonces(B.Rx3, rB.Rx3).length > 0, 8000, 100);
    const pB = piegeursAnnonces(B.Rx3, rB.Rx3);
    await attendrePartez(B.Rx3);
    rcon('leqg reload');
    await sleep(1500);
    // dans chacune, le piégeur piège son coureur
    for (const [w, carte, pg, autres] of [[wA, 'temple', pA[0], ['Rx1', 'Rx2']], [wB, 'usine', pB[0], ['Rx3', 'Rx4']]]) {
      const c = autres.find((n) => n !== pg);
      const p = piege(carte, 0);
      tp(w, c, surLePiege(carte, p), -90);
      await sleep(600);
      const t = B[pg].inbox.length;
      await appuyer(B[pg], w, p);
      check(await saidSoon(B[pg], new RegExp(`${c} s'est fait piéger : « ${p.nom} » \\(par ${pg}\\)`), t, 6000), `R9 après le reload, ${carte} : le piège marche`, B[pg].inbox.slice(t).join(' | '));
      check(await saidSoon(B[pg], new RegExp(`(?:Death Run : ${pg} gagne|personne n'arrive, ${pg} gagne)`), t, 6000), `R9 ${carte} : le piégeur gagne`);
    }
    check(!said(B.Rx3, /Rx1 s'est fait|Rx2 s'est fait/, 0) && !said(B.Rx1, /Rx3 s'est fait|Rx4 s'est fait/, 0), 'R9 chaque partie n\'entend que la sienne');
    await finPropre('R9', ['Rx1', 'Rx2', 'Rx3', 'Rx4'], bots, avant, l0);
  } finally { await remettre(); }
};

// ════════════════════════════════════════════════════════════
//  R10 : contre-vérification sceptique
// ════════════════════════════════════════════════════════════
/** Un arrivé (dans la cabine, grille ouverte) attrape ce piégeur d'un coup d'épée. */
async function attraper (C, tn) {
  const q = pos(tn);
  tp(C._w, C.username, [q.x + 1.2, q.y, 6.5], 90);
  await sleep(800);
  for (let i = 0; i < 20 && mode(tn) !== 3; i++) {
    const e = C.players[tn] && C.players[tn].entity;
    if (e) { await C.lookAt(e.position.offset(0, 1.5, 0), true); C.attack(e); }
    await sleep(650);
  }
  return mode(tn) === 3;
}
const solDe = (carte, x) => RELEVE[carte].sol[Math.max(0, Math.min(RELEVE[carte].sol.length - 1, x - RELEVE[carte].xMin))];
/** Un coureur passe tout de suite la ligne d'arrivée (on le pose juste devant). */
async function arriverVite (w, carte, n) {
  const R = RELEVE[carte];
  tp(w, n, [R.xArrivee + 2.5, solDe(carte, R.xArrivee + 2) + 1, -2.5], -90);
  await sleep(700);
}

// R10a : un arrivé qui revient dans le couloir (ou dans sa fosse) est remis dans la salle d'arrivée ; la cabine lui
// reste ouverte pour la chasse. Avant : revenu dans le couloir, il pouvait tomber dans une fosse et y rester bloqué
// (plus éliminable, soigné sans fin) jusqu'à la fin de la manche.
S.R10a = async () => {
  const l0 = logText().length;
  const names = ['Rs1', 'Rs2', 'Rs3'];
  const { remettre, bots, B, avant, w, pieg, coureurs } = await partie('R10a', names, 'temple', { 'chacun-son-tour-jusqua': 0 });
  try {
    const R = RELEVE.temple;
    const A = B[coureurs[0]];
    A._w = w;
    check(await attendrePartez(A), 'R10a « Partez ! »');
    await arriverVite(w, 'temple', A.username);
    check(await saidSoon(A, new RegExp(`${A.username} arrive 1er`), 0, 4000), 'R10a un coureur arrive');
    await sleep(800);
    // retour dans le couloir, juste avant la ligne
    tp(w, A.username, [R.xArrivee - 6.5, solDe('temple', R.xArrivee - 7) + 1, 0.5], -90);
    check(await waitFor(() => pos(A.username).x >= R.xArrivee - 0.6, 2500, 100), 'R10a un arrivé revenu dans le couloir est remis dans la salle d\'arrivée', `${JSON.stringify(pos(A.username))}`);
    // au fond de la fosse d'un piège
    const p = piege('temple', 5);
    const xf = Math.floor((p.x1 + p.x2) / 2);
    tp(w, A.username, [xf + 0.5, solDe('temple', xf) - 5, 0.5], -90);
    check(await waitFor(() => { const q = pos(A.username); return q.x >= R.xArrivee - 0.6 && q.y >= R.sol[R.sol.length - 1]; }, 2500, 100), 'R10a un arrivé dans une fosse en est sorti (salle d\'arrivée)', `${JSON.stringify(pos(A.username))}`);
    check(mode(A.username) === 2, 'R10a il est toujours en jeu (aventure)');
    // la cabine reste ouverte pour la chasse
    const q = pos(pieg[0]);
    tp(w, A.username, [q.x + 4.5, q.y, 6.5], 90);
    await sleep(1200);
    check(pos(A.username).x < R.xArrivee - 3 && pos(A.username).z > 4.8, 'R10a dans la cabine pendant la chasse : pas renvoyé', `${JSON.stringify(pos(A.username))}`);
    check(await attraper(A, pieg[0]), 'R10a et il attrape le piégeur');
    rcon('leqg minijeux arreter tout');
    await finPropre('R10a', names, bots, avant, l0);
  } finally { await remettre(); }
};

// R10b : deux piégeurs (deux-piegeurs-des: 4) : « Piégeurs : X et Y » ; attraper le premier n'arrête pas les pièges de
// l'autre (avant : « Plus de piégeur : les pièges sont arrêtés » et plus rien) ; le second attrapé, tout s'arrête.
S.R10b = async () => {
  const l0 = logText().length;
  const names = ['Rt1', 'Rt2', 'Rt3', 'Rt4'];
  const { remettre, bots, B, avant, w, pieg, coureurs, r0 } = await partie('R10b', names, 'usine', { 'chacun-son-tour-jusqua': 0, 'deux-piegeurs-des': 4 });
  try {
    check(pieg.length === 2, 'R10b deux piégeurs', pieg.join(', '));
    const A = B[coureurs[0]]; const D = B[coureurs[1]];
    A._w = w;
    check(titre(A, /Piégeurs : /) && !titre(A, /Piégeur : /), 'R10b titre du coureur : « Piégeurs : X et Y »', A.titres.slice(-4).join(' | '));
    check(titre(B[pieg[0]], /Tu es piégeur/) && !titre(B[pieg[0]], /Tu es le piégeur/), 'R10b titre : « Tu es piégeur ! » (ils sont deux)');
    check(said(B[pieg[0]], /Tu es l'un des deux piégeurs/, r0[pieg[0]]), 'R10b « Tu es l\'un des deux piégeurs. »');
    check(await attendrePartez(A), 'R10b « Partez ! »');
    await arriverVite(w, 'usine', A.username);
    check(await saidSoon(A, new RegExp(`${A.username} arrive 1er`), 0, 4000), 'R10b un coureur arrive');
    const t1 = D.inbox.length;
    check(await attraper(A, pieg[0]), 'R10b le premier piégeur attrapé');
    check(await saidSoon(D, new RegExp(`Un piégeur de moins ! Il reste ${pieg[1]} dans la cabine`), t1, 3000), 'R10b « Un piégeur de moins ! Il reste … dans la cabine. »', D.inbox.slice(t1).join(' | '));
    check(!said(D, /les pièges sont arrêtés/, t1), 'R10b les pièges ne sont PAS arrêtés');
    const p = piege('usine', 4);
    check(await waitFor(() => voyant(w, p, 'lime'), 2000, 100), 'R10b les voyants restent verts');
    check(await appuyer(B[pieg[1]], w, p), 'R10b le second piégeur déclenche encore un piège');
    check(voyant(w, p, 'orange') || voyant(w, p, 'gray'), 'R10b le piège part (voyant orange)');
    const t2 = D.inbox.length;
    check(await attraper(A, pieg[1]), 'R10b le second piégeur attrapé');
    check(await saidSoon(D, /Plus de piégeur : les pièges sont arrêtés/, t2, 3000), 'R10b le dernier attrapé : « les pièges sont arrêtés »', D.inbox.slice(t2).join(' | '));
    check(await waitFor(() => voyant(w, piege('usine', 8), 'gray'), 2000, 100), 'R10b voyants gris');
    const t3 = D.inbox.length;
    tuer(D.username);
    check(await saidSoon(D, new RegExp(`Death Run : ${A.username} gagne`), t3, 8000), 'R10b fin : l\'arrivé gagne', D.inbox.slice(t3).join(' | '));
    await finPropre('R10b', names, bots, avant, l0);
  } finally { await remettre(); }
};

// R10c : chacun son tour (3 joueurs, 3 manches) : un coureur part avant d'avoir été piégeur → plus que 2 manches
// (avant : une 3e manche où quelqu'un était piégeur pour la deuxième fois).
S.R10c = async () => {
  const l0 = logText().length;
  const names = ['Ru1', 'Ru2', 'Ru3'];
  const { remettre, bots, B, avant, pieg, coureurs, r0 } = await partie('R10c', names, 'temple', { manches: 1, 'chacun-son-tour-jusqua': 4 });
  try {
    const P = B[pieg[0]];
    check(said(P, /3 manches, chacun sera piégeur une fois/, r0[pieg[0]]), 'R10c annonce : 3 manches');
    check(await attendrePartez(P), 'R10c manche 1 : départ');
    const X = B[coureurs[0]];
    const Y = coureurs[1];
    check(await retour(X), 'R10c un coureur rentre en survie avant d\'avoir été piégeur');
    comparerSurvie(X.username, avant[X.username], 'R10c');
    const t = P.inbox.length;
    tuer(Y);
    check(await saidSoon(P, /personne n'arrive, .+ gagne la manche/, t, 6000), 'R10c manche 1 finie', P.inbox.slice(t).join(' | '));
    check(await saidSoon(P, new RegExp(`Manche 2 sur 2 : le piégeur est ${Y}`), t, 12000), 'R10c « Manche 2 sur 2 » : le dernier qui n\'a pas été piégeur', P.inbox.slice(t).join(' | '));
    check(await titreSoon(P, /Partez/, P.titres.length, 15000), 'R10c manche 2 : départ');
    const t2 = P.inbox.length;
    tuer(P.username);
    check(await saidSoon(P, /Death Run : .*(gagne|Égalité)/, t2, 8000), 'R10c fin de la partie après la 2e manche', P.inbox.slice(t2).join(' | '));
    await sleep(8000);
    check(!said(P, /Manche 3/, t), 'R10c pas de 3e manche');
    await finPropre('R10c', names.filter((n) => n !== X.username), bots.filter((b) => b !== X), avant, l0);
    await quit(X);
  } finally { await remettre(); }
};

(async () => {
  rcon('time set day', 'weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
    'execute in minecraft:overworld run kill @e[type=!minecraft:player,type=!minecraft:item]',
    'execute in minecraft:overworld run forceload add 296 296 324 324');
  await sleep(3000);
  rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
    'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air');
  const list = WANT.includes('tout') ? Object.keys(S).filter((k) => /^R/.test(k)) : WANT;
  for (const k of list) {
    console.log(`\n═════ ${k} ═════`);
    try { await S[k](); } catch (e) { check(false, `${k} : exception`, e.stack); }
  }
  void stopServer;
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
