// Banc du Sky Wars (2.11.0), sur la fondation des mini-jeux (voir minijeux-banc.js et cachecache-banc.js) :
//   W1 partie complète à quatre bots sur « L'Archipel du QG » (remplissage à 40 s, bordure à 70 s) : file, arène,
//      chacun dans sa cage de verre teinté pendant le compte à rebours (il ne peut pas en sortir), cages ouvertes au
//      départ, carte et programme annoncés ; les trois coffres de chaque île : des blocs pour un pont, une arme, une
//      pièce d'armure ; un bot ouvre un coffre ; on pose un bloc ; on ne casse pas l'île, on casse son bloc ; TNT
//      refusée ; « Les coffres se remplissent ! » (un coffre vidé se remplit) ; la bordure rétrécit ; éliminations :
//      vide (« est tombé dans le vide »), poussé après un coup (« a été poussé dans le vide (par …) »), perle en vol
//      retirée ; spectateurs ; le dernier gagne ; bilans ; salon propre ; arène supprimée ; stats mj.skywars.* ;
//      survie identique, aucune tombe, aucune erreur
//   W2 entraînement seul sur « Le Royaume des glaces » (lancé par l'admin) : cage, puis on tombe dans le vide : retour
//      sur son île ; /qg quitter : salon, aucune stat, arène supprimée
//   W3 par deux, quatre bots sur « Les Îles volcaniques » : deux équipes de deux, annoncées ; deux coéquipiers
//      partagent une île ; pas de coup entre coéquipiers ; « L'équipe … est éliminée ! », « L'équipe … gagne ! » ;
//      victoire comptée pour les deux gagnants (même celui déjà éliminé)
//   W4 abandons : déconnexion en pleine partie puis reconnexion (survie identique), /survie du suivant : le dernier
//      gagne par forfait
//   W5 kill -9 en pleine partie (après une sauvegarde) : au redémarrage, l'arène restée sur le disque est supprimée
//      et chacun retrouve sa survie à la connexion
//   W6 les trois cartes à 12 joueurs (le maximum) : points de départ distincts, une cage chacun, arrêt par l'admin
//      (« rien n'est compté »), aucune erreur
//   W7 (contre-vérification sceptique) /survie au compte à rebours, leqg reload en pleine partie, seau d'eau dans un
//      bloc de la carte refusé (posé et repris sur le sol), chute mortelle « s'est écrasé », menu des spectateurs
//      vers le salon refusé, deux morts au même moment : égalité, /survie aux résultats ; entraînement : pas de
//      bordure, aucune stat même en abandonnant
//   W8 deux parties de Sky Wars en même temps : chacune finit de son côté
// Usage : node skywars-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <W1 W2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de W5).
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
const OUT = path.join(DIR, 'banc-skywars');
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
/** L'objet porté (26.x : les armures sont dans « equipment », plus dans l'inventaire) : chest, feet… */
const porte = (n, c) => { const m = rcon(`data get entity ${n} equipment.${c}.id`).match(/"minecraft:([a-z_]+)"/); return m ? m[1] : null; };
const niveau = (n) => Number((rcon(`data get entity ${n} XpLevel`).match(/: (\d+)$/m) || [])[1]);
const infos = (n) => rcon(`mjtest infos ${n}`);
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const barre = (bot, re, since = 0) => bot.actionBars.slice(since).some((m) => re.test(m));
const barreSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => barre(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
const air = (w, x, y, z) => /Test passed/.test(rcon(`execute in ${w} if block ${x} ${y} ${z} minecraft:air`));

async function join (name) {
  const bot = L.createBot(name);
  bot.barres = {};
  bot.titres = [];
  bot.on('bossBarCreated', (b) => { bot.barres[b.entityUUID] = b; });
  bot.on('bossBarUpdated', (b) => { bot.barres[b.entityUUID] = b; });
  bot.on('bossBarDeleted', (b) => { delete bot.barres[b.entityUUID]; });
  bot.on('title', (t) => { try { bot.titres.push(typeof t === 'string' ? t : JSON.stringify(t)); } catch (e) { /* rien */ } });
  bot.fenetres = [];
  bot.on('windowOpen', (w) => { bot.fenetres.push(w); });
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
/** Lance une partie de Sky Wars sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre skywars');
  await sleep(1200);
  rcon(`leqg minijeux lancer skywars ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_skywars_/.test(dim(n) || '')), 40000, 400);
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
/** Les compteurs mj.skywars.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1, autres = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.skywars\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  // les compteurs sont écrits chaque minute, en arrière-plan : une écriture peut tomber au milieu de la fin de partie
  // (les parties déjà comptées, pas encore les morts) ; on attend aussi les autres compteurs attendus
  if (autres.length) await waitFor(() => { const x = lire(); return autres.every(([k, m]) => (x[k] || 0) >= m); }, 75000, 1000);
  return lire();
}
const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);

/** Change des réglages de jeux.skywars (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  skywars:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
  }
  check(mod !== orig, `réglages ${JSON.stringify(vals)}`);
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
function comparerSurvie (n, avant, label, marge = 1200, margeNbt = 600) {
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), [], margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  check(!aEffet(n, 'invisibility') && !aEffet(n, 'blindness'), `${label} ${n} : ni invisible ni aveuglé en survie`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} : pas de vol permis en survie`, infos(n));
}
/** Au salon après une partie : plus rien du jeu sur le joueur. */
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'invisibility') && !aEffet(n, 'blindness') && !aEffet(n, 'slowness'), `${label} ${n} au salon : plus d'effet du jeu`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(niveau(n) === 0, `${label} ${n} au salon : niveau 0`, String(niveau(n)));
  check(!JEU.test(rcon(`data get entity ${n} Inventory`) + rcon(`data get entity ${n} equipment`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole, plus d'objet du jeu`);
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
}

/** Les objets d'un jeu de Sky Wars (dans l'inventaire ou portés) : rien de tout ça au salon. */
const JEU = /iron_sword|stone_sword|wooden_sword|diamond_sword|_planks|cobblestone|stone_bricks|andesite|_helmet|_chestplate|_leggings|_boots|ender_pearl|snowball/;
const autour = (n, r = 2) => rcon(`mjtest autour ${n} ${r}`);
const verres = (n) => { const m = (autour(n, 2).split('\n').find((l) => l.startsWith('autour')) || '').match(/\b((?:[a-z_]+_stained_)?glass)=(\d+)/g) || []; return m.reduce((a, x) => a + Number(x.split('=')[1]), 0); };
/** Les coffres près d'un joueur : [{x, y, z, objets: ['type*n', …]}]. */
function coffresPres (n, r = 10) {
  const ligne = rcon(`mjtest coffres ${n} ${r}`).split('\n').find((l) => l.startsWith('coffres')) || '';
  const t = ligne.replace(/^coffres ?/, '').trim();
  if (!t) return [];
  return t.split(' ; ').map((e) => { const [p, o] = e.split('='); const [x, y, z] = p.split(',').map(Number); return { x, y, z, objets: o === '-' ? [] : o.split('+') }; });
}
const contient = (c, re) => c.objets.some((o) => re.test(o));
const nbBlocs = (cs) => cs.flatMap((c) => c.objets).filter((o) => /_planks|cobblestone|stone_bricks|andesite/.test(o)).reduce((a, o) => a + Number(o.split('*')[1]), 0);
const tailleBordure = (w) => { const m = rcon(`execute in ${w} run worldborder get`).match(/([\d.]+) block/); return m ? Number(m[1]) : -1; };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
/** Attend le départ (l'annonce de la carte) chez tous ces bots. */
async function attendreDepart (bots, since, ms = 30000) {
  return waitFor(() => bots.every((b) => said(b, /Sky Wars : (carte|entraînement)/, since[b.username] || 0)), ms, 200);
}
/** Un bloc solide de l'île près du bot, avec de l'air au-dessus (pour poser), à 2-4 blocs. */
function socleLibre (bot) {
  const p = bot.entity.position.floored();
  for (let r = 2; r <= 4; r++) {
    for (const [dx, dz] of [[r, 0], [-r, 0], [0, r], [0, -r], [r, r], [-r, -r], [r, -r], [-r, r]]) {
      for (const dy of [-1, 0, -2]) {
        const b = bot.blockAt(p.offset(dx, dy, dz));
        const a1 = bot.blockAt(p.offset(dx, dy + 1, dz)); const a2 = bot.blockAt(p.offset(dx, dy + 2, dz));
        if (b && b.boundingBox === 'block' && !/chest|glass|lantern|fence|slab|stairs/.test(b.name) && a1 && a1.name === 'air' && a2 && a2.name === 'air') return b;
      }
    }
  }
  return null;
}
async function tenir (bot, id) {
  const it = bot.inventory.items().find((i) => i.name === id);
  if (!it) return false;
  try { await bot.equip(it, 'hand'); } catch (e) { return false; }
  await sleep(300);
  return true;
}
const est = (w, x, y, z, id) => /Test passed/.test(rcon(`execute in ${w} if block ${x} ${y} ${z} ${id}`));
const logDepuis = (l0) => logText().slice(l0);
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/Sky Wars : |\[skywars\]|Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|Sky Wars : |\[skywars\]).*/g) || []).slice(0, 3).join(' | ')]; };

const S = {};

S.W1 = async () => {
  const remettre = await regler({ 'remplissage-secondes': 40, 'bordure-secondes': 70, 'bordure-duree-secondes': 20 });
  const l0 = logText().length;
  try {
    const names = ['Sw1', 'Sw2', 'Sw3', 'Sw4'];
    const { bots, avant } = await preparer(names, ['Sw1']);
    const [a, b, c, d] = bots;
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), 'W1 quatre joueurs au salon');
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'archipel', 41);
    check(/^leqg:partie_skywars_\d+$/.test(arena || ''), 'W1 arène du Sky Wars créée', arena);
    // le compte à rebours : chacun dans sa cage
    await sleep(1000);
    const cages = names.map((n) => verres(n));
    check(cages.every((v) => v >= 16), 'W1 compte à rebours : chacun dans une cage de verre teinté', cages.join(' '));
    const couleurs = new Set(names.map((n) => (autour(n).match(/([a-z_]+)_stained_glass/) || [])[1]));
    check(couleurs.size === 4, 'W1 quatre cages de couleurs différentes', [...couleurs].join(' '));
    const p0 = pos('Sw2');
    b.setControlState('forward', true); b.setControlState('jump', true);
    await sleep(1500);
    b.clearControlStates();
    const p1 = pos('Sw2');
    check(Math.hypot(p1.x - p0.x, p1.z - p0.z) < 0.8, 'W1 on ne sort pas de sa cage', `${p0} → ${p1}`);
    const departs = names.map((n) => pos(n));
    let distinct = true;
    for (let i = 0; i < 4; i++) for (let j = i + 1; j < 4; j++) if (Math.hypot(departs[i].x - departs[j].x, departs[i].z - departs[j].z) < 20) distinct = false;
    check(distinct, 'W1 quatre îles de départ distinctes (à plus de 20 blocs)', departs.map((p) => `${p.x.toFixed(0)},${p.z.toFixed(0)}`).join(' '));
    check(names.every((n) => mode(n) === 0), 'W1 en mode survie', names.map(mode).join(' '));
    // les coffres de chaque île
    for (const n of names) {
      const cs = coffresPres(n, 10);
      check(cs.length === 3, `W1 ${n} : trois coffres sur son île`, JSON.stringify(cs));
      check(nbBlocs(cs) >= 24, `W1 ${n} : de quoi faire un pont (au moins 24 blocs)`, String(nbBlocs(cs)));
      check(cs.some((x) => contient(x, /_sword|_axe/)), `W1 ${n} : une arme`, cs.map((x) => x.objets.join('+')).join(' / '));
      check(cs.some((x) => contient(x, /_helmet|_chestplate|_leggings|_boots/)), `W1 ${n} : une pièce d'armure`);
    }
    // le noyau (le même pour toutes les îles) : ce qu'on retrouve sur chacune
    const sac = (n) => coffresPres(n, 10).flatMap((x) => x.objets).sort();
    let commun = sac(names[0]);
    for (const n of names.slice(1)) { const r = sac(n); commun = commun.filter((o) => { const i = r.indexOf(o); if (i < 0) return false; r.splice(i, 1); return true; }); }
    check(nbBlocs([{ objets: commun }]) >= 40 && commun.some((o) => /_sword|_axe/.test(o)) && commun.filter((o) => /_helmet|_chestplate|_leggings|_boots/.test(o)).length >= 2,
      'W1 le même noyau sur chaque île (40 blocs, une arme, deux pièces d\'armure)', commun.join(' '));
    // le départ : cages ouvertes
    check(await attendreDepart(bots, r0), 'W1 départ : la carte est annoncée', a.inbox.slice(r0.Sw1).join(' | '));
    check(said(a, /Sky Wars : carte L'Archipel du QG\. Les trois coffres de ton île/, r0.Sw1), 'W1 annonce : la carte et les coffres', a.inbox.slice(r0.Sw1).join(' | '));
    check(said(a, /Au programme : les coffres se remplissent à 0:40 et la bordure rétrécit vers le centre à 1:10\./, r0.Sw1), 'W1 annonce : le programme', a.inbox.slice(r0.Sw1).join(' | '));
    await sleep(1500);
    check(names.every((n) => verres(n) === 0), 'W1 départ : les cages sont ouvertes', names.map(verres).join(' '));
    check(tailleBordure(arena) >= 999, 'W1 au départ, la bordure est loin (invisible)', String(tailleBordure(arena)));
    check(Object.values(a.barres).length >= 1 && titresBarres(a).some((t) => /Remplissage des coffres dans/.test(t)), 'W1 barre de boss : « Remplissage des coffres dans … »', titresBarres(a).join(' | '));
    // un bot ouvre un coffre de son île (posé devant lui)
    // (un coffre de l'île dont le devant est libre : certains sont adossés à un décor)
    let ca = null; let devant = null;
    for (const c of coffresPres('Sw1', 10)) {
      for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
        if (!devant && est(arena, c.x + dx, c.y, c.z + dz, 'minecraft:air') && est(arena, c.x + dx, c.y + 1, c.z + dz, 'minecraft:air')) { devant = [c.x + dx, c.z + dz]; ca = c; }
      }
    }
    check(devant, 'W1 un coffre de l\'île a le devant libre', JSON.stringify(coffresPres('Sw1', 10)));
    if (devant) {
      rcon(`execute in ${arena} run tp Sw1 ${devant[0] + 0.5} ${ca.y} ${devant[1] + 0.5}`);
      await sleep(1500);
      try {
        const blk = a.blockAt(new Vec3(ca.x, ca.y, ca.z));
        await a.lookAt(new Vec3(ca.x + 0.5, ca.y + 0.5, ca.z + 0.5), true);
        const w = blk ? await Promise.race([a.openContainer(blk), sleep(4000).then(() => null)]) : null;
        check(w, 'W1 Sw1 ouvre un coffre de son île', `${ca.x},${ca.y},${ca.z} ${blk && blk.name}`);
        if (w) check(/Coffre de l'île /.test(JSON.stringify(w.title)), 'W1 le coffre porte un nom (« Coffre de l\'île … »)', JSON.stringify(w.title));
        if (w) { await sleep(400); w.close(); }
      } catch (e) { check(false, 'W1 Sw1 ouvre un coffre de son île', e.message); }
    }
    // poser et casser : seulement ce qu'on a posé
    rcon('give Sw1 minecraft:cobblestone 8', 'give Sw1 minecraft:tnt 1');
    await sleep(600);
    const socle = socleLibre(a);
    check(socle, 'W1 un endroit où poser un bloc sur l\'île');
    if (socle) {
      const s = socle.position;
      await tenir(a, 'cobblestone');
      try { await a.placeBlock(socle, new Vec3(0, 1, 0)); } catch (e) { /* vérifié par RCON */ }
      await sleep(600);
      check(est(arena, s.x, s.y + 1, s.z, 'minecraft:cobblestone'), 'W1 on pose un bloc', `${s.x},${s.y + 1},${s.z}`);
      const avantSocle = socle.name;
      try { await a.dig(a.blockAt(s), true); } catch (e) { /* refusé */ }
      await sleep(800);
      check(est(arena, s.x, s.y, s.z, `minecraft:${avantSocle}`), 'W1 on ne casse pas l\'île (bloc de la carte)', avantSocle);
      check(barre(a, /Tu ne peux casser que les blocs posés par les joueurs/), 'W1 barre d\'action : seuls les blocs posés se cassent', a.actionBars.slice(-3).join(' | '));
      const nPierre = (a.inventory.items().find((i) => i.name === 'cobblestone') || { count: 0 }).count;
      try { await a.dig(a.blockAt(s.offset(0, 1, 0)), true); } catch (e) { /* vérifié par RCON */ }
      await sleep(800);
      check(est(arena, s.x, s.y + 1, s.z, 'minecraft:air'), 'W1 on casse son propre bloc');
      check(await waitFor(() => (a.inventory.items().find((i) => i.name === 'cobblestone') || { count: 0 }).count === nPierre + 1, 3000, 200), 'W1 le bloc cassé revient dans l\'inventaire');
      await tenir(a, 'tnt');
      try { await a.placeBlock(socle, new Vec3(0, 1, 0)); } catch (e) { /* refusé */ }
      await sleep(600);
      check(!est(arena, s.x, s.y + 1, s.z, 'minecraft:tnt'), 'W1 la TNT ne se pose pas');
      // une plante de la carte se fauche, sans message ni butin
      rcon(`execute in ${arena} run setblock ${s.x} ${s.y + 1} ${s.z} minecraft:short_grass`);
      await sleep(400);
      const nb0 = a.actionBars.length; const inv0 = a.inventory.items().length;
      try { await a.dig(a.blockAt(s.offset(0, 1, 0)), true); } catch (e) { /* vérifié par RCON */ }
      await sleep(900);
      check(est(arena, s.x, s.y + 1, s.z, 'minecraft:air'), 'W1 une plante de la carte se casse');
      check(!a.actionBars.slice(nb0).some((t) => /Tu ne peux casser/.test(t)), 'W1 plante : pas de message', a.actionBars.slice(nb0).join(' | '));
      check(a.inventory.items().length === inv0 && !/short_grass|wheat_seeds/.test(rcon(`execute in ${arena} run kill @e[type=item,x=${s.x},y=${s.y},z=${s.z},distance=..3]`) + a.inventory.items().map((i) => i.name).join(' ')), 'W1 plante : aucun butin', a.inventory.items().map((i) => i.name).join(' '));
    }
    // le remplissage : un coffre vidé se remplit
    const cd = coffresPres('Sw4', 10)[0];
    const rv = rcon(`execute in ${arena} run data remove block ${cd.x} ${cd.y} ${cd.z} Items`);
    await sleep(300);
    check(coffresPres('Sw4', 10).some((x) => x.x === cd.x && x.y === cd.y && x.z === cd.z && x.objets.length === 0), 'W1 un coffre de Sw4 vidé', `${rv} ${JSON.stringify(cd)} → ${JSON.stringify(coffresPres('Sw4', 10))}`);
    const tr = a.inbox.length;
    check(await saidSoon(a, /Les coffres se remplissent dans 30 secondes\./, r0.Sw1, 20000), 'W1 « Les coffres se remplissent dans 30 secondes. »', a.inbox.slice(tr).join(' | '));
    check(await saidSoon(a, /Les coffres se remplissent ! Tous les coffres de la carte ont un nouveau butin\./, tr, 35000), 'W1 « Les coffres se remplissent ! »', a.inbox.slice(tr).join(' | '));
    await sleep(500);
    check(coffresPres('Sw4', 10).some((x) => x.x === cd.x && x.y === cd.y && x.z === cd.z && x.objets.length > 0), 'W1 le coffre vidé a un nouveau butin');
    // une perle en vol, puis Sw2 tombe dans le vide (avec la perle encore en l'air)
    const tv = a.inbox.length;
    rcon('mjtest perle Sw2');
    await sleep(150);
    const q2 = pos('Sw2');
    rcon(`execute in ${arena} run tp Sw2 ${q2.x} -10 ${q2.z}`);
    check(await saidSoon(a, /Sw2 est tombé dans le vide\. 3 joueurs en vie\./, tv, 6000), 'W1 « Sw2 est tombé dans le vide. 3 joueurs en vie. »', a.inbox.slice(tv).join(' | '));
    await sleep(800);
    check(mode('Sw2') === 3 && dim('Sw2') === arena, 'W1 Sw2 spectateur dans l\'arène', `${mode('Sw2')} ${dim('Sw2')}`);
    check(/perles=0/.test(infos('Sw2')), 'W1 la perle de Sw2 retirée', infos('Sw2'));
    // Sw1 frappe Sw3, qui tombe ensuite : poussé dans le vide, par Sw1
    const q3 = pos('Sw3');
    rcon(`execute in ${arena} run tp Sw1 ${q3.x + 1.5} ${q3.y} ${q3.z}`);
    await sleep(1200);
    const e3 = a.nearestEntity((e) => e.username === 'Sw3');
    if (e3) { await a.lookAt(e3.position.offset(0, 1.5, 0), true); a.attack(e3); }
    await sleep(500);
    const tp3 = a.inbox.length;
    rcon(`execute in ${arena} run tp Sw3 ${q3.x} -10 ${q3.z}`);
    check(await saidSoon(a, /Sw3 a été poussé dans le vide \(par Sw1\)\. 2 joueurs en vie\./, tp3, 6000), 'W1 « Sw3 a été poussé dans le vide (par Sw1). »', a.inbox.slice(tp3).join(' | '));
    // la bordure rétrécit
    const tb = a.inbox.length;
    const b0 = tailleBordure(arena);
    check(await saidSoon(a, /La bordure rétrécit ! Elle se resserre autour de l'île du centre en 0:20/, tb, 40000), 'W1 « La bordure rétrécit ! »', a.inbox.slice(tb).join(' | '));
    await sleep(3000);
    const b1 = tailleBordure(arena);
    check(b1 > 0 && b1 < b0, 'W1 la bordure rétrécit vraiment', `${b0} → ${b1}`);
    // Sw4 meurt (tué par la console) : Sw1 gagne
    const tw = a.inbox.length; const tt = a.titres.length;
    rcon('kill Sw4');
    check(await saidSoon(a, /Sw4 est mort\. 1 joueur en vie\./, tw, 5000), 'W1 « Sw4 est mort. »', a.inbox.slice(tw).join(' | '));
    check(await saidSoon(a, /Sw1 gagne !/, tw, 5000), 'W1 « Sw1 gagne ! »', a.inbox.slice(tw).join(' | '));
    check(said(a, /Tu as éliminé 1 joueur et ouvert 1 coffre\./, tw), 'W1 bilan de Sw1 : 1 joueur éliminé, 1 coffre', a.inbox.slice(tw).join(' | '));
    check(said(b, /Tu n'as éliminé personne et tu n'as ouvert aucun coffre\./, 0), 'W1 bilan de Sw2', b.inbox.slice(-8).join(' | '));
    check(titresBarres(a).some((t) => /Victoire de Sw1 !/.test(t)), 'W1 barre de boss dorée « Victoire de Sw1 ! »', titresBarres(a).join(' | '));
    await sleep(500);
    check(a.titres.slice(tt).some((t) => /Dernier debout sur l'Archipel du QG/.test(t)), 'W1 sous-titre « Dernier debout sur l\'Archipel du QG »', a.titres.slice(tt).join(' | '));
    check(a.titres.slice(tt).some((t) => /Sw1 gagne/.test(t) || /Victoire/.test(t)), 'W1 titre de fin', a.titres.slice(tt).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
    for (const n of names) propreAuSalon(n, 'W1');
    check(await saidSoon(a, /Une revanche \? \[Rejouer au Sky Wars/, tw, 6000), 'W1 au salon : la revanche est proposée', a.inbox.slice(-5).join(' | '));
    await sleep(2000);
    check(arenaDirs().length === 0, 'W1 arène supprimée du disque', arenaDirs().join(', '));
    const s1 = {};
    const plus1 = (n, k) => [k, (s0[n][k] || 0) + 1];
    for (const n of names) {
      s1[n] = await compteurs(uu[n], 'mj.skywars.parties', (s0[n]['mj.skywars.parties'] || 0) + 1,
        n === 'Sw1' ? [plus1(n, 'mj.skywars.victoires'), plus1(n, 'mj.skywars.coffres')] : [plus1(n, 'mj.skywars.morts')]);
    }
    check(names.every((n) => dl(s0[n], s1[n], 'mj.skywars.parties') === 1), 'W1 stats : une partie pour chacun', JSON.stringify(s1));
    check(dl(s0.Sw1, s1.Sw1, 'mj.skywars.victoires') === 1 && dl(s0.Sw1, s1.Sw1, 'mj.skywars.eliminations') === 1 && dl(s0.Sw1, s1.Sw1, 'mj.skywars.coffres') === 1 && dl(s0.Sw1, s1.Sw1, 'mj.skywars.morts') === 0,
      'W1 stats de Sw1 : victoire, 1 élimination, 1 coffre, aucune mort', JSON.stringify(s1.Sw1));
    check(['Sw2', 'Sw3', 'Sw4'].every((n) => dl(s0[n], s1[n], 'mj.skywars.morts') === 1 && dl(s0[n], s1[n], 'mj.skywars.victoires') === 0), 'W1 stats des autres : une mort, pas de victoire', JSON.stringify(s1));
    for (const x of bots) await retour(x);
    check(names.every((n) => dim(n) === 'minecraft:overworld'), 'W1 /survie : tous en survie');
    for (const n of names) comparerSurvie(n, avant[n], 'W1', 2400, 1500);
    check(!/Graves.*\bSw\d|tombe de Sw\d/i.test(logText()), 'W1 GravesX : aucune tombe');
    const [ok, err] = sansErreur(l0);
    check(ok, 'W1 aucune erreur du jeu dans la console', err);
    check(pending().length === 0, 'W1 plus aucun coffre de survie en cours');
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

S.W2 = async () => {
  const l0 = logText().length;
  const names = ['Seul1'];
  const { bots, avant } = await preparer(names);
  const [a] = bots;
  const uu = uuidOf('Seul1');
  const s0 = await compteurs(uu);
  await depart(a);
  const r0 = reperes(bots);
  const arena = await lancer(bots, 'glaces', 5);
  check(/^leqg:partie_skywars_/.test(arena || ''), 'W2 entraînement lancé par l\'admin', arena);
  await sleep(800);
  check(verres('Seul1') >= 16, 'W2 dans sa cage pendant le compte à rebours', String(verres('Seul1')));
  check(await attendreDepart(bots, r0), 'W2 départ');
  check(said(a, /Sky Wars : entraînement sur Le Royaume des glaces\. Ouvre les coffres, construis des ponts, visite les îles : si tu tombes, tu reviens sur ton île\./, r0.Seul1), 'W2 « entraînement sur Le Royaume des glaces »', a.inbox.slice(r0.Seul1).join(' | '));
  await sleep(1500);
  check(verres('Seul1') === 0, 'W2 la cage s\'ouvre');
  const ile = pos('Seul1');
  const cs = coffresPres('Seul1', 10);
  check(cs.length === 3 && cs.every((x) => x.objets.length > 0), 'W2 trois coffres pleins sur son île', JSON.stringify(cs));
  // tomber dans le vide : retour sur son île
  const tt = a.titres.length;
  rcon(`execute in ${arena} run tp Seul1 ${ile.x + 30} -10 ${ile.z}`);
  check(await waitFor(() => { const q = pos('Seul1'); return q && q.y > 60 && Math.hypot(q.x - ile.x, q.z - ile.z) < 10; }, 6000, 200), 'W2 tombé dans le vide : de retour sur son île', JSON.stringify(pos('Seul1')));
  check(mode('Seul1') === 0, 'W2 toujours en jeu (survie)', String(mode('Seul1')));
  await sleep(300);
  check(a.titres.slice(tt).some((t) => /Oups/.test(t)), 'W2 titre « Oups ! »', a.titres.slice(tt).join(' | '));
  // /qg quitter : salon, rien de compté
  a.chat('/qg quitter');
  check(await waitFor(() => dim('Seul1') === 'leqg:minijeux', 8000, 300), 'W2 /qg quitter : retour au salon');
  await sleep(1000);
  propreAuSalon('Seul1', 'W2');
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'W2 arène supprimée');
  const s1 = await compteurs(uu);
  check(!dl(s0, s1, 'mj.skywars.parties') && !dl(s0, s1, 'mj.skywars.coffres') && !dl(s0, s1, 'mj.skywars.morts'), 'W2 entraînement : aucune stat', JSON.stringify(s1));
  await retour(a);
  comparerSurvie('Seul1', avant.Seul1, 'W2', 2400, 1500);
  const [ok, err] = sansErreur(l0);
  check(ok, 'W2 aucune erreur', err);
  await quit(a);
};

S.W3 = async () => {
  const remettre = await regler({ 'joueurs-par-equipe': 2 });
  const l0 = logText().length;
  try {
    const names = ['Duo1', 'Duo2', 'Duo3', 'Duo4'];
    const { bots, avant } = await preparer(names);
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'volcans', 77);
    check(/^leqg:partie_skywars_/.test(arena || ''), 'W3 partie par deux lancée', arena);
    check(await attendreDepart(bots, r0), 'W3 départ');
    const a = bots[0];
    const lignes = a.inbox.slice(r0.Duo1).filter((m) => /Équipe [A-Za-zéèêôû]+ : Duo\d et Duo\d/.test(m));
    check(lignes.length === 2, 'W3 deux équipes de deux annoncées', a.inbox.slice(r0.Duo1).join(' | '));
    check(said(a, /la dernière équipe debout gagne\./, r0.Duo1), 'W3 « la dernière équipe debout gagne. »');
    const equipes = lignes.map((m) => { const x = m.match(/Équipe ([A-Za-zéèêôû]+) : (Duo\d) et (Duo\d)/); return { nom: x[1], j: [x[2], x[3]] }; });
    if (equipes.length !== 2) return;
    const [E1, E2] = equipes;
    const d = (x, y) => { const p = pos(x); const q = pos(y); return Math.hypot(p.x - q.x, p.z - q.z); };
    check(d(E1.j[0], E1.j[1]) < 8 && d(E2.j[0], E2.j[1]) < 8 && d(E1.j[0], E2.j[0]) > 20, 'W3 deux coéquipiers sur la même île, les équipes sur des îles différentes', `${d(E1.j[0], E1.j[1]).toFixed(1)} ${d(E2.j[0], E2.j[1]).toFixed(1)} ${d(E1.j[0], E2.j[0]).toFixed(1)}`);
    await sleep(1500);
    // pas de coup entre coéquipiers
    const A = bots.find((b) => b.username === E1.j[0]);
    const vie0 = Number((rcon(`data get entity ${E1.j[1]} Health`).match(/: ([\d.]+)f/) || [])[1]);
    const e = A.nearestEntity((x) => x.username === E1.j[1]);
    if (e) { await A.lookAt(e.position.offset(0, 1.5, 0), true); A.attack(e); await sleep(300); A.attack(e); }
    await sleep(600);
    const vie1 = Number((rcon(`data get entity ${E1.j[1]} Health`).match(/: ([\d.]+)f/) || [])[1]);
    check(e && vie1 === vie0, 'W3 pas de coup entre coéquipiers', `${vie0} → ${vie1}`);
    // un gagnant tombe d'abord ; puis les deux de l'autre équipe
    const vide = (n) => { const q = pos(n); rcon(`execute in ${arena} run tp ${n} ${q.x} -10 ${q.z}`); };
    const t0 = a.inbox.length;
    vide(E1.j[1]);
    check(await saidSoon(a, new RegExp(`${E1.j[1]} est tombé dans le vide\\. 2 équipes en vie\\.`), t0, 5000), `W3 ${E1.j[1]} tombe (son équipe continue) : « 2 équipes en vie. »`, a.inbox.slice(t0).join(' | '));
    check(!said(a, /est éliminée/, t0), 'W3 une équipe à moitié debout n\'est pas éliminée');
    vide(E2.j[0]);
    await sleep(1200);
    const t1 = a.inbox.length;
    vide(E2.j[1]);
    check(await saidSoon(a, new RegExp(`L'équipe ${E2.nom} est éliminée !`), t1, 5000), `W3 « L'équipe ${E2.nom} est éliminée ! »`, a.inbox.slice(t1).join(' | '));
    check(await saidSoon(a, new RegExp(`L'équipe ${E1.nom} gagne !`), t1, 5000), `W3 « L'équipe ${E1.nom} gagne ! »`, a.inbox.slice(t1).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
    for (const n of names) propreAuSalon(n, 'W3');
    const s1 = {};
    for (const n of names) {
      const k = E1.j.includes(n) ? 'mj.skywars.victoires' : 'mj.skywars.morts';
      s1[n] = await compteurs(uu[n], 'mj.skywars.parties', (s0[n]['mj.skywars.parties'] || 0) + 1, [[k, (s0[n][k] || 0) + 1]]);
    }
    check(E1.j.every((n) => dl(s0[n], s1[n], 'mj.skywars.victoires') === 1), 'W3 la victoire comptée pour les deux gagnants (même celui tombé)', JSON.stringify(s1));
    check(E2.j.every((n) => dl(s0[n], s1[n], 'mj.skywars.victoires') === 0 && dl(s0[n], s1[n], 'mj.skywars.morts') === 1), 'W3 pas de victoire pour les perdants', JSON.stringify(s1));
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'W3', 2400, 1500);
    const [ok, err] = sansErreur(l0);
    check(ok, 'W3 aucune erreur', err);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

S.W4 = async () => {
  const l0 = logText().length;
  const names = ['Part1', 'Part2', 'Part3'];
  const { bots, avant } = await preparer(names, ['Part1']);
  const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
  const s0 = {};
  for (const n of names) s0[n] = await compteurs(uu[n]);
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const arena = await lancer(bots, 'archipel', 3);
  check(await attendreDepart(bots, r0), 'W4 départ');
  await sleep(1500);
  // Part1 se déconnecte en pleine partie (avec des objets du jeu)
  rcon('give Part1 minecraft:iron_sword 1', 'give Part1 minecraft:cobblestone 32');
  await sleep(500);
  const [p1, p2, p3] = bots;
  const t0 = p3.inbox.length;
  await quit(p1);
  check(await saidSoon(p3, /Part1 abandonne\. 2 joueurs en vie\./, t0, 5000), 'W4 « Part1 abandonne. 2 joueurs en vie. »', p3.inbox.slice(t0).join(' | '));
  const back = await join('Part1');
  await sleep(1500);
  check(dim('Part1') === 'minecraft:overworld', 'W4 reconnexion : Part1 en survie', dim('Part1'));
  comparerSurvie('Part1', avant.Part1, 'W4');
  check(dim('Part2') === arena && dim('Part3') === arena, 'W4 la partie continue pour les deux autres');
  // Part2 rentre en survie : Part3 gagne par forfait
  const t1 = p3.inbox.length;
  await retour(p2);
  check(await saidSoon(p3, /Part3 gagne !/, t1, 6000), 'W4 /survie de Part2 : « Part3 gagne ! »', p3.inbox.slice(t1).join(' | '));
  comparerSurvie('Part2', avant.Part2, 'W4');
  await waitFor(() => dim('Part3') === 'leqg:minijeux', 25000, 500);
  propreAuSalon('Part3', 'W4');
  const s1 = await compteurs(uu.Part3, 'mj.skywars.victoires', (s0.Part3['mj.skywars.victoires'] || 0) + 1);
  check(dl(s0.Part3, s1, 'mj.skywars.victoires') === 1, 'W4 la victoire de Part3 comptée', JSON.stringify(s1));
  const sp1 = await compteurs(uu.Part1);
  check(dl(s0.Part1, sp1, 'mj.skywars.abandons') === 1 && !dl(s0.Part1, sp1, 'mj.skywars.morts'), 'W4 Part1 : un abandon, pas une mort', JSON.stringify(sp1));
  await retour(p3);
  comparerSurvie('Part3', avant.Part3, 'W4');
  await sleep(3000);
  check(arenaDirs().length === 0, 'W4 arène supprimée');
  check(pending().length === 0, 'W4 coffres de survie rendus');
  const [ok, err] = sansErreur(l0);
  check(ok, 'W4 aucune erreur', err);
  await quit(back); await quit(p2); await quit(p3);
};

S.W5 = async () => {
  const names = ['Crash1', 'Crash2'];
  const { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const arena = await lancer(bots, 'glaces', 21);
  check(await attendreDepart(bots, r0), 'W5 départ');
  await sleep(1500);
  rcon('give Crash1 minecraft:diamond_sword 1', 'give Crash2 minecraft:ender_pearl 2');
  rcon('save-all flush');
  await sleep(2500);
  const dirs = arenaDirs();
  kill9();
  check(dirs.length === 1, 'W5 arène sur le disque au moment du plantage', `${arena} ${dirs.join(', ')}`);
  start();
  check(arenaDirs().length === 0, 'W5 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
  check(/ancienne arène supprimée/.test(logText()), 'W5 « 1 ancienne arène supprimée » dans la console');
  const again = [];
  for (const n of names) again.push(await join(n));
  await sleep(1500);
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `W5 ${n} en survie à la connexion`);
    comparerSurvie(n, avant[n], 'W5');
  }
  check(pending().length === 0, 'W5 coffres rendus, plus aucun en cours');
  for (const x of again) await quit(x);
};

S.W6 = async () => {
  const l0 = logText().length;
  const names = Array.from({ length: 12 }, (_, i) => `Max${i + 1}`);
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 200);
  for (const x of bots) await depart(x, 12000);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'W6 douze joueurs au salon');
  const essai = async (carte, joueurs, annonce) => {
    const nb = joueurs.map((n) => bots.find((x) => x.username === n));
    const r0 = reperes(nb);
    const arena = await lancer(nb, carte, 9);
    check(/^leqg:partie_skywars_/.test(arena || '') && joueurs.every((n) => dim(n) === arena), `W6 ${carte} (${joueurs.length}) : tous dans l'arène`, arena);
    await sleep(1200);
    const ps = joueurs.map((n) => pos(n));
    let proches = 0;
    for (let i = 0; i < ps.length; i++) for (let j = i + 1; j < ps.length; j++) if (Math.hypot(ps[i].x - ps[j].x, ps[i].z - ps[j].z) < 15) proches++;
    check(proches === 0, `W6 ${carte} (${joueurs.length}) : une île chacun, toutes distinctes`, ps.map((q) => `${q.x.toFixed(0)},${q.z.toFixed(0)}`).join(' '));
    const vs = joueurs.map(verres);
    check(vs.every((v) => v >= 16), `W6 ${carte} (${joueurs.length}) : chacun dans une cage`, vs.join(' '));
    check(await attendreDepart(nb, r0), `W6 ${carte} (${joueurs.length}) : départ`);
    check(said(nb[0], new RegExp(`Sky Wars : carte ${annonce}\\.`), r0[joueurs[0]]), `W6 ${carte} (${joueurs.length}) : carte « ${annonce} »`, nb[0].inbox.slice(r0[joueurs[0]]).join(' | '));
    await sleep(1500);
    const tz = reperes(nb);
    rcon('leqg minijeux arreter tout');
    check(await waitFor(() => joueurs.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500), `W6 ${carte} (${joueurs.length}) : arrêt par l'admin, retour au salon`);
    await sleep(2500);
    check(!nb.some((x) => said(x, /Une revanche/, tz[x.username])), `W6 ${carte} : pas de revanche après un arrêt`);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, `W6 ${carte} : arène supprimée`);
  };
  await essai('archipel', names, 'L\'Archipel du QG');
  // trop de joueurs pour une carte de 8 îles : la plus grande carte à la place
  await essai('volcans', names, 'L\'Archipel du QG');
  await essai('volcans', names.slice(0, 8), 'Les Îles volcaniques');
  await essai('glaces', names.slice(0, 8), 'Le Royaume des glaces');
  for (const n of names) propreAuSalon(n, 'W6');
  const [ok, err] = sansErreur(l0);
  check(ok, 'W6 aucune erreur', err);
  check(!/(état|etat).* de bloc inconnu/.test(logText().slice(l0)), 'W6 aucun état de bloc inconnu');
  for (const x of bots) await retour(x);
  for (const x of bots) await quit(x);
};

// ── contre-vérification sceptique ──

S.W7 = async () => {
  const l0 = logText().length;
  const names = ['Sc1', 'Sc2', 'Sc3', 'Sc4', 'Sc5'];
  const { bots, avant } = await preparer(names, ['Sc2']);
  const [a, b, c, d, e] = bots;
  const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
  const s0 = {};
  for (const n of names) s0[n] = await compteurs(uu[n]);
  for (const x of bots) await depart(x);
  const joueurs = [a, b, c, d];
  const r0 = reperes(joueurs);
  const arena = await lancer(joueurs, 'archipel', 13);
  check(/^leqg:partie_skywars_/.test(arena || ''), 'W7 partie lancée (4 joueurs)', arena);
  // Sc4 rentre en survie pendant le compte à rebours : la partie continue à trois (pas un entraînement)
  await sleep(800);
  await retour(d);
  check(dim('Sc4') === 'minecraft:overworld', 'W7 /survie pendant le compte à rebours : Sc4 en survie', dim('Sc4'));
  comparerSurvie('Sc4', avant.Sc4, 'W7-compte', 2400, 1500);
  check(await attendreDepart([a, b, c], r0), 'W7 départ à trois');
  check(said(a, /Sky Wars : carte L'Archipel du QG/, r0.Sc1) && !said(a, /entraînement/, r0.Sc1), 'W7 une vraie partie (pas un entraînement)', a.inbox.slice(r0.Sc1).join(' | '));
  await sleep(1500);
  // leqg reload en pleine partie : rien ne casse
  rcon('leqg reload');
  await sleep(1500);
  check(['Sc1', 'Sc2', 'Sc3'].every((n) => dim(n) === arena && mode(n) === 0), 'W7 leqg reload en pleine partie : tout le monde encore en jeu');
  // un seau d'eau dans un bloc de la carte (une dalle) : refusé ; sur le sol : posé, puis repris
  const socle = socleLibre(a);
  check(socle, 'W7 un endroit libre sur l\'île de Sc1');
  if (socle) {
    const s = socle.position;
    rcon(`execute in ${arena} run setblock ${s.x} ${s.y + 1} ${s.z} minecraft:oak_slab`, 'give Sc1 minecraft:water_bucket 1');
    await sleep(800);
    await tenir(a, 'water_bucket');
    const nb = a.actionBars.length;
    // un seau se vide par « utiliser l'objet » (le serveur vise lui-même le bloc regardé)
    await a.lookAt(new Vec3(s.x + 0.5, s.y + 1.5, s.z + 0.5), true);
    await sleep(300);
    a.activateItem();
    await sleep(800);
    check(est(arena, s.x, s.y + 1, s.z, 'minecraft:oak_slab[waterlogged=false]'), 'W7 seau d\'eau dans une dalle de la carte : refusé', rcon(`execute in ${arena} run data get block ${s.x} ${s.y + 1} ${s.z}`));
    check(barre(a, /Pas dans un bloc de la carte/, nb), 'W7 barre d\'action « Pas dans un bloc de la carte. »', a.actionBars.slice(nb).join(' | '));
    check(hasItem('Sc1', 'minecraft:water_bucket'), 'W7 le seau reste plein');
    try { await a.dig(a.blockAt(s.offset(0, 1, 0)), true); } catch (x) { /* refusé */ }
    await sleep(600);
    check(est(arena, s.x, s.y + 1, s.z, 'minecraft:oak_slab'), 'W7 la dalle de la carte ne se casse toujours pas');
    rcon(`execute in ${arena} run setblock ${s.x} ${s.y + 1} ${s.z} minecraft:air`);
    await sleep(600);
    await tenir(a, 'water_bucket');
    await a.lookAt(new Vec3(s.x + 0.5, s.y + 1.0, s.z + 0.5), true);
    await sleep(300);
    a.activateItem();
    await sleep(800);
    check(est(arena, s.x, s.y + 1, s.z, 'minecraft:water[level=0]'), 'W7 seau d\'eau sur le sol : l\'eau est posée', rcon(`execute in ${arena} run data get block ${s.x} ${s.y + 1} ${s.z}`));
    await a.lookAt(new Vec3(s.x + 0.5, s.y + 1.2, s.z + 0.5), true);
    await sleep(300);
    a.activateItem();
    await sleep(800);
    check(!est(arena, s.x, s.y + 1, s.z, 'minecraft:water[level=0]') && hasItem('Sc1', 'minecraft:water_bucket'), 'W7 l\'eau posée se reprend au seau');
  }
  // une chute mortelle sur son île : « s'est écrasé » (plus « est mort »)
  const t1 = b.inbox.length;
  // (un bot ne prend pas de dégâts de chute fiables : le coup de chute est donné par la commande damage)
  rcon('damage Sc1 100 minecraft:fall');
  check(await saidSoon(b, /Sc1 s'est écrasé\. 2 joueurs en vie\./, t1, 12000), 'W7 « Sc1 s\'est écrasé. 2 joueurs en vie. »', b.inbox.slice(t1).join(' | '));
  await sleep(800);
  check(mode('Sc1') === 3 && dim('Sc1') === arena, 'W7 Sc1 spectateur dans l\'arène');
  // un spectateur ne se téléporte pas vers un joueur du salon (menu des spectateurs)
  try { a._client.write('spectate', { target: uu.Sc5 }); } catch (x) { console.log('   (paquet spectate : ' + x.message + ')'); }
  await sleep(1500);
  check(dim('Sc1') === arena && dim('Sc5') === 'leqg:minijeux', 'W7 menu des spectateurs : pas de téléportation vers le salon', `${dim('Sc1')} ${dim('Sc5')}`);
  // les deux derniers tombent ensemble : égalité (plus « Personne ne gagne »)
  const t2 = b.inbox.length; const t2c = c.inbox.length;
  rcon('tag Sc2 add swx', 'tag Sc3 add swx');
  rcon(`execute in ${arena} run kill @a[tag=swx]`);
  rcon('tag Sc2 remove swx', 'tag Sc3 remove swx');
  check(await saidSoon(b, /Sky Wars : Égalité entre Sc[23] et Sc[23] !/, t2, 6000), 'W7 deux morts au même moment : « Égalité entre Sc2 et Sc3 ! »', b.inbox.slice(t2).join(' | '));
  check(!said(b, /Personne ne gagne/, t2) && !said(c, /Personne ne gagne/, t2c), 'W7 plus de « Personne ne gagne »');
  // Sc2 rentre en survie pendant les résultats
  await retour(b);
  check(dim('Sc2') === 'minecraft:overworld', 'W7 /survie pendant les résultats : Sc2 en survie');
  comparerSurvie('Sc2', avant.Sc2, 'W7-resultats', 2400, 1500);
  await waitFor(() => ['Sc1', 'Sc3'].every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
  for (const n of ['Sc1', 'Sc3']) propreAuSalon(n, 'W7');
  const s1 = {};
  for (const n of ['Sc1', 'Sc2', 'Sc3']) {
    s1[n] = await compteurs(uu[n], 'mj.skywars.parties', (s0[n]['mj.skywars.parties'] || 0) + 1, [['mj.skywars.morts', (s0[n]['mj.skywars.morts'] || 0) + 1]]);
  }
  check(['Sc2', 'Sc3'].every((n) => dl(s0[n], s1[n], 'mj.skywars.victoires') === 1) && dl(s0.Sc1, s1.Sc1, 'mj.skywars.victoires') === 0,
    'W7 stats : une victoire pour chacun des deux derniers, pas pour Sc1', JSON.stringify(s1));
  // l'entraînement (Sc1 seul) : pas de bordure, aucune stat même en abandonnant
  const remettre = await regler({ 'bordure-secondes': 12, 'bordure-duree-secondes': 10 });
  try {
    const se = await compteurs(uu.Sc1);
    const re = reperes([a]);
    const ar2 = await lancer([a], 'glaces', 4);
    check(await attendreDepart([a], re), 'W7 entraînement de Sc1');
    await sleep(17000);
    check(tailleBordure(ar2) >= 999 && !said(a, /La bordure rétrécit/, re.Sc1), 'W7 entraînement : la bordure ne rétrécit pas', String(tailleBordure(ar2)));
    check(!titresBarres(a).some((t) => /bordure/i.test(t)), 'W7 entraînement : la barre ne parle pas de bordure', titresBarres(a).join(' | '));
    a.chat('/qg quitter');
    check(await waitFor(() => dim('Sc1') === 'leqg:minijeux', 8000, 300), 'W7 entraînement : /qg quitter');
    // les compteurs sont écrits sur le disque chaque minute : on attend une écriture complète
    await sleep(65000);
    const sf = await compteurs(uu.Sc1);
    check(['parties', 'abandons', 'elimine', 'victoires', 'morts', 'coffres'].every((k) => !dl(se, sf, `mj.skywars.${k}`)), 'W7 entraînement abandonné : aucune stat (pas même un abandon)', JSON.stringify(sf));
  } finally { await remettre(); }
  for (const x of [a, c, e]) await retour(x);
  for (const n of ['Sc1', 'Sc3', 'Sc5']) comparerSurvie(n, avant[n], 'W7', 2400, 1500);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'W7 arènes supprimées');
  check(pending().length === 0, 'W7 coffres de survie rendus');
  const [ok, err] = sansErreur(l0);
  check(ok, 'W7 aucune erreur', err);
  for (const x of bots) await quit(x);
};

S.W8 = async () => {
  const l0 = logText().length;
  const names = ['Dx1', 'Dx2', 'Dx3', 'Dx4'];
  const { bots, avant } = await preparer(names);
  const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
  const s0 = {};
  for (const n of names) s0[n] = await compteurs(uu[n]);
  for (const x of bots) await depart(x);
  const [p1, p2, p3, p4] = bots;
  const ra = reperes([p1, p2]);
  const A = await lancer([p1, p2], 'archipel', 31);
  const rb = reperes([p3, p4]);
  const B = await lancer([p3, p4], 'glaces', 32);
  check(A && B && A !== B && /^leqg:partie_skywars_/.test(A) && /^leqg:partie_skywars_/.test(B), 'W8 deux parties de Sky Wars en même temps, deux arènes', `${A} ${B}`);
  check(await attendreDepart([p1, p2], ra) && await attendreDepart([p3, p4], rb), 'W8 départ des deux parties');
  await sleep(1500);
  const t = p3.inbox.length;
  rcon('kill Dx1');
  check(await saidSoon(p2, /Dx2 gagne !/, ra.Dx2, 6000), 'W8 partie A : « Dx2 gagne ! »', p2.inbox.slice(ra.Dx2).join(' | '));
  await sleep(1500);
  check(!said(p3, /Dx1|Dx2 gagne/, t) && dim('Dx3') === B && dim('Dx4') === B && mode('Dx3') === 0 && mode('Dx4') === 0, 'W8 partie B : rien vu, toujours en jeu', p3.inbox.slice(t).join(' | '));
  const q4 = pos('Dx4');
  rcon(`execute in ${B} run tp Dx4 ${q4.x} -10 ${q4.z}`);
  check(await saidSoon(p3, /Dx3 gagne !/, t, 6000), 'W8 partie B : « Dx3 gagne ! »', p3.inbox.slice(t).join(' | '));
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
  for (const n of names) propreAuSalon(n, 'W8');
  const s1 = {};
  for (const n of names) {
    const k = ['Dx2', 'Dx3'].includes(n) ? 'mj.skywars.victoires' : 'mj.skywars.morts';
    s1[n] = await compteurs(uu[n], 'mj.skywars.parties', (s0[n]['mj.skywars.parties'] || 0) + 1, [[k, (s0[n][k] || 0) + 1]]);
  }
  check(dl(s0.Dx2, s1.Dx2, 'mj.skywars.victoires') === 1 && dl(s0.Dx3, s1.Dx3, 'mj.skywars.victoires') === 1
    && !dl(s0.Dx1, s1.Dx1, 'mj.skywars.victoires') && !dl(s0.Dx4, s1.Dx4, 'mj.skywars.victoires'), 'W8 une victoire dans chaque partie', JSON.stringify(s1));
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'W8', 2400, 1500);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'W8 arènes supprimées');
  const [ok, err] = sansErreur(l0);
  check(ok, 'W8 aucune erreur', err);
  for (const x of bots) await quit(x);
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
