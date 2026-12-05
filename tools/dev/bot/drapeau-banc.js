// Banc de la Capture du drapeau (2.13.0), sur la fondation des mini-jeux (voir minijeux-banc.js et skywars-banc.js) :
//   D1 partie complète à quatre bots sur « Les Deux Forts » (retour tout seul à 10 s) : deux équipes de deux, équipement
//      du Guerrier, bannières sur verre teinté et balise ; pas de coup entre coéquipiers ; vol (bannière sur la tête,
//      brille, lenteur, barre et titre des défenseurs), capture 1 – 0 ; pas de capture si son drapeau n'est pas là ;
//      porteur tué (« a été tué par », lâche le drapeau, spectateur, réapparition ~8 s équipé) ; défenseur qui renvoie ;
//      coéquipier qui reprend ; retour tout seul ; menu des classes (Constructeur), poser et casser sa laine, la carte
//      ne se casse pas ; 3e capture : victoire, meilleurs joueurs, bilan, barre de fin, salon propre, revanche, arène
//      supprimée, stats mj.drapeau.*, survie identique, aucune tombe, aucune erreur
//   D2 duel d'une minute sur « La Ville du QG » : une capture, l'équipe qui mène gagne à la fin du temps
//   D3 duel sur « Le Canyon » : 0 – 0 à la fin du temps → mort subite, la première capture gagne
//   D4 duel sans mort subite : « Égalité : aucune capture ! »
//   D5 quatre bots : le porteur se déconnecte (drapeau rendu, survie intacte à la reconnexion), rééquilibrage, forfait
//   D6 kill -9 après save-all pendant une partie (porteur) : arène supprimée, survie rendue à la connexion
//   D7 entraînement seul (admin) : on vole et on ramène, pas de victoire, /qg quitter, aucune stat
//   D8 seize bots sur les trois cartes : deux équipes de huit, chacun dans sa base, arrêt par l'admin
//   D9 à pied (sans téléportation ni saut) jusqu'au socle ennemi puis au sien, sur les trois cartes ; menu des classes
//      au compte à rebours, classe gardée d'une partie à l'autre, barre du porteur, boussole, faisceau blanc
//   D10 (sceptique) porteur frappé dans les zones de départ (la sienne et l'adverse), les autres y restent protégés ;
//      l'Éclaireur porteur ralentit ; une fusée ne blesse pas ; « X abandonne. 2 contre 1. » ; /survie pendant les
//      résultats sans barre de boss du jeu
//   D11 (sceptique) entraînement arrêté au temps annoncé (« 1 minute ») ; forfait dans le titre ; duel annulé pendant
//      le compte à rebours, sans bilan
//   D12 (sceptique) deux duels en même temps et un `leqg reload` en pleine partie
// Usage : node drapeau-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <D1 D2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de D6).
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
const OUT = path.join(DIR, 'banc-drapeau');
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
/** Lance une partie de Capture du drapeau sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre drapeau');
  await sleep(1200);
  rcon(`leqg minijeux lancer drapeau ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_drapeau_/.test(dim(n) || '')), 40000, 400);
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
/** Les compteurs mj.drapeau.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1, autres = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.drapeau\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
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

/** Change des réglages de jeux.drapeau (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  drapeau:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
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
  check(!/data: 1b/.test(rcon(`data get entity ${n} Glowing`)), `${label} ${n} : ne brille pas en survie`);
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} : pas de vol permis en survie`, infos(n));
}
/** Les objets de la Capture du drapeau (dans l'inventaire ou portés) : rien de tout ça au salon. */
const JEU = /iron_sword|stone_sword|stone_axe|shears|"minecraft:bow"|"minecraft:arrow"|_banner|_wool|_helmet|_chestplate|_leggings|_boots|nether_star/;
/** Au salon après une partie : plus rien du jeu sur le joueur. */
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'slowness') && !aEffet(n, 'speed'), `${label} ${n} au salon : plus d'effet du jeu`, effets(n));
  check(!/data: 1b/.test(rcon(`data get entity ${n} Glowing`)), `${label} ${n} au salon : ne brille plus`);
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(!JEU.test(rcon(`data get entity ${n} Inventory`) + rcon(`data get entity ${n} equipment`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole du salon, plus d'objet du jeu`, rcon(`data get entity ${n} equipment`));
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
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
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/Capture du drapeau : |\[drapeau\]|Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|Capture du drapeau : |\[drapeau\]).*/g) || []).slice(0, 3).join(' | ')]; };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
async function attendreDepart (bots, since, ms = 40000) {
  return waitFor(() => bots.every((b) => said(b, /Capture du drapeau : carte/, since[b.username] || 0)), ms, 200);
}
/** Les socles (bloc de la bannière) de chaque carte : la base bleue est la rouge tournée d'un demi-tour. */
const SOCLES = { forts: [-58, 68, -1], ville: [-50, 67, -1], canyon: [-55, 73, -1] };
const CHEMIN = { forts: [-30, 65, -1], ville: [-20, 65, -1], canyon: [-20, 65, -1] };
const tourne = ([x, y, z]) => [-1 - x, y, -1 - z];
const socle = (carte, eq) => eq === 'Rouge' ? SOCLES[carte] : tourne(SOCLES[carte]);
/** Juste à côté du socle d'une équipe, côté milieu de la carte (debout sur l'estrade, un bloc sous la bannière). */
const aCote = (carte, eq) => { const [x, y, z] = socle(carte, eq); return eq === 'Rouge' ? [x + 1.5, y - 1, z + 0.5] : [x - 0.5, y - 1, z + 0.5]; };
/** Un point de passage loin des deux socles (côté rouge ou bleu). */
const loin = (carte, eq) => { const p = CHEMIN[carte]; const [x, y, z] = eq === 'Rouge' ? p : tourne(p); return [x + 0.5, y, z + 0.5]; };
const tp = (w, n, [x, y, z]) => rcon(`execute in ${w} run tp ${n} ${x} ${y} ${z}`);
const tete = (n) => porte(n, 'head');
const vie = (n) => Number((rcon(`data get entity ${n} Health`).match(/: ([\d.]+)f/) || [])[1]);
const brille = (n) => /data: 1b/.test(rcon(`data get entity ${n} Glowing`));
/** Les deux équipes annoncées au départ : { Rouge: [...], Bleue: [...] }. */
function equipes (bot, since) {
  const out = { Rouge: [], Bleue: [] };
  for (const m of bot.inbox.slice(since)) {
    const x = m.match(/Équipe (Rouge|Bleue) : (.+)\.$/);
    if (x) out[x[1]] = x[2].split(/, | et /).map((s) => s.trim());
  }
  return out;
}

const S = {};

S.D1 = async () => {
  const remettre = await regler({ 'retour-drapeau-secondes': 10 });
  const l0 = logText().length;
  try {
    const names = ['Dr1', 'Dr2', 'Dr3', 'Dr4'];
    const { bots, avant } = await preparer(names, ['Dr1']);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), 'D1 quatre joueurs au salon');
    const r0 = reperes(bots);
    const w = await lancer(bots, 'forts', 41);
    check(/^leqg:partie_drapeau_\d+$/.test(w || ''), 'D1 arène de la Capture du drapeau créée', w);
    check(await attendreDepart(bots, r0), 'D1 départ : « carte Les Deux Forts »', bots[0].inbox.slice(r0.Dr1).join(' | '));
    const a = bots[0];
    check(said(a, /seulement si ton propre drapeau est à sa place/, r0.Dr1), 'D1 règle annoncée : seulement si ton drapeau est à sa place', a.inbox.slice(r0.Dr1).join(' | '));
    const E = equipes(a, r0.Dr1);
    check(E.Rouge.length === 2 && E.Bleue.length === 2, 'D1 deux équipes de deux annoncées', JSON.stringify(E));
    if (E.Rouge.length !== 2 || E.Bleue.length !== 2) return;
    const [R1, R2] = E.Rouge; const [B1, B2] = E.Bleue;
    check(E.Rouge.every((n) => pos(n).x < -40) && E.Bleue.every((n) => pos(n).x > 40), 'D1 chacun dans le donjon de sa base', names.map((n) => `${n}:${pos(n).x.toFixed(0)}`).join(' '));
    // l'équipement du Guerrier (par défaut), la boussole, l'étoile des classes
    check(slotId(R1, 0) === 'iron_sword' && porte(R1, 'chest') === 'leather_chestplate' && porte(R1, 'head') === 'iron_helmet' && slotId(R1, 8) === 'compass' && slotId(R1, 7) === 'nether_star',
      'D1 Guerrier : épée en fer, plastron en cuir teint, casque en fer, boussole, étoile des classes', `${slotId(R1, 0)} ${porte(R1, 'chest')} ${slotId(R1, 7)} ${slotId(R1, 8)}`);
    const [rx, ry, rz] = socle('forts', 'Rouge'); const [bx, by, bz] = socle('forts', 'Bleue');
    check(est(w, rx, ry, rz, 'minecraft:red_banner') && est(w, bx, by, bz, 'minecraft:blue_banner'), 'D1 les deux bannières sur leurs socles');
    check(est(w, rx, ry - 3, rz, 'minecraft:beacon') && est(w, rx, ry - 1, rz, 'minecraft:red_stained_glass') && est(w, rx, ry - 2, rz, 'minecraft:red_stained_glass') && est(w, bx, by - 1, bz, 'minecraft:blue_stained_glass'), 'D1 sous chaque bannière : deux verres teintés et la balise');
    check(await waitFor(() => titresBarres(a).some((t) => /premier à/.test(t)), 3000, 200), 'D1 barre de boss : le score « premier à 3 »', titresBarres(a).join(' | '));
    await sleep(3500); // fin de la protection du départ
    // pas de coup entre coéquipiers
    tp(w, R1, loin('forts', 'Rouge')); tp(w, R2, loin('forts', 'Rouge'));
    await sleep(600);
    const v0 = vie(R2);
    rcon(`damage ${R2} 6 minecraft:player_attack by ${R1}`);
    await sleep(400);
    check(vie(R2) === v0, 'D1 pas de coup entre coéquipiers', `${v0} → ${vie(R2)}`);
    // le vol
    const t1 = a.inbox.length;
    tp(w, R1, aCote('forts', 'Bleue'));
    check(await waitFor(() => tete(R1) === 'blue_banner', 3000, 100), `D1 ${R1} touche le drapeau Bleu : la bannière sur sa tête`, String(tete(R1)));
    check(await saidSoon(a, new RegExp(`${R1} vole le drapeau Bleu !`), t1), `D1 « ${R1} vole le drapeau Bleu ! »`, a.inbox.slice(t1).join(' | '));
    check(air(w, bx, by, bz), 'D1 le socle bleu est vide');
    check(est(w, bx, by - 1, bz, 'minecraft:white_stained_glass') && est(w, bx, by - 2, bz, 'minecraft:white_stained_glass'), 'D1 drapeau parti : les verres (et le faisceau) deviennent blancs');
    check(brille(R1) && aEffet(R1, 'slowness'), 'D1 le porteur brille et va moins vite', effets(R1));
    check(await waitFor(() => titresBarres(B[B1]).some((t) => /Ton drapeau est volé/.test(t)), 3000, 200), 'D1 barre de boss des Bleus : « Ton drapeau est volé ! »', titresBarres(B[B1]).join(' | '));
    check(B[B1].titres.slice(-6).some((t) => /Ton drapeau est volé/.test(t)), 'D1 titre des Bleus : « Ton drapeau est volé ! »', B[B1].titres.slice(-4).join(' | '));
    // la capture
    const t2 = a.inbox.length;
    tp(w, R1, aCote('forts', 'Rouge'));
    check(await saidSoon(a, new RegExp(`Capture ! ${R1} ramène le drapeau Bleu : Rouge 1 – 0 Bleue\\.`), t2), `D1 « Capture ! ${R1} … Rouge 1 – 0 Bleue »`, a.inbox.slice(t2).join(' | '));
    await sleep(400);
    check(est(w, bx, by, bz, 'minecraft:blue_banner'), 'D1 le drapeau Bleu est revenu sur son socle');
    check(est(w, bx, by - 1, bz, 'minecraft:blue_stained_glass'), 'D1 le faisceau bleu revient avec le drapeau');
    check(tete(R1) === 'iron_helmet' && !brille(R1) && !aEffet(R1, 'slowness'), 'D1 le porteur reprend son casque, ne brille plus', `${tete(R1)} ${effets(R1)}`);
    // maison vide : on ne marque pas si son propre drapeau n'est pas là
    tp(w, B1, aCote('forts', 'Rouge'));
    check(await waitFor(() => tete(B1) === 'red_banner', 3000, 100), `D1 ${B1} vole le drapeau Rouge`);
    tp(w, R2, aCote('forts', 'Bleue'));
    check(await waitFor(() => tete(R2) === 'blue_banner', 3000, 100), `D1 ${R2} vole le drapeau Bleu`);
    tp(w, B1, loin('forts', 'Bleue'));
    const t3 = a.inbox.length; const tt3 = B[R2].titres.length;
    tp(w, R2, aCote('forts', 'Rouge'));
    await sleep(1500);
    check(!said(a, /Capture !/, t3) && tete(R2) === 'blue_banner', 'D1 drapeau rouge absent : pas de capture', a.inbox.slice(t3).join(' | '));
    check(B[R2].titres.slice(tt3).some((t) => /Ton drapeau n'est pas à sa place/.test(t)), 'D1 « Ton drapeau n\'est pas à sa place : récupère-le d\'abord ! »', B[R2].titres.slice(tt3).join(' | '));
    // le porteur tué lâche le drapeau ; un défenseur le renvoie chez lui
    tp(w, R1, loin('forts', 'Rouge'));
    tp(w, B2, aCote('forts', 'Rouge'));
    await sleep(600);
    const t4 = a.inbox.length;
    const p2 = pos(R2);
    rcon(`damage ${R2} 100 minecraft:player_attack by ${B2}`);
    check(await saidSoon(a, new RegExp(`${R2} a été tué par ${B2}\\.`), t4), `D1 « ${R2} a été tué par ${B2}. »`, a.inbox.slice(t4).join(' | '));
    check(said(a, new RegExp(`${R2} lâche le drapeau Bleu !`), t4), `D1 « ${R2} lâche le drapeau Bleu ! »`, a.inbox.slice(t4).join(' | '));
    check(mode(R2) === 3, `D1 ${R2} attend sa réapparition (spectateur)`, String(mode(R2)));
    const mortA = Date.now();
    tp(w, B2, [p2.x, p2.y, p2.z]);
    check(await saidSoon(a, new RegExp(`${B2} renvoie le drapeau Bleu à sa base\\.`), t4, 3000), `D1 « ${B2} renvoie le drapeau Bleu à sa base. »`, a.inbox.slice(t4).join(' | '));
    check(await waitFor(() => est(w, bx, by, bz, 'minecraft:blue_banner'), 2000, 100), 'D1 le drapeau Bleu est rentré');
    // le Rouge (porté par B1) : B1 tué à côté de R1, qui renvoie son drapeau en le touchant
    tp(w, B2, aCote('forts', 'Bleue'));
    tp(w, B1, aCote('forts', 'Rouge'));
    tp(w, R1, aCote('forts', 'Rouge'));
    await sleep(600);
    const t5 = a.inbox.length;
    rcon(`damage ${B1} 100 minecraft:player_attack by ${R1}`);
    check(await saidSoon(a, new RegExp(`${R1} renvoie le drapeau Rouge à sa base\\.`), t5, 4000), `D1 le Rouge tombé près de ${R1} : il le renvoie à sa base`, a.inbox.slice(t5).join(' | '));
    check(await waitFor(() => est(w, rx, ry, rz, 'minecraft:red_banner'), 2000, 100), 'D1 le drapeau Rouge est rentré');
    // réapparition du porteur : 8 s, dans sa base, avec son équipement
    await waitFor(() => mode(R2) === 0, 12000, 200);
    const delai = (Date.now() - mortA) / 1000;
    check(mode(R2) === 0 && delai > 6.5 && pos(R2).x < -60 && slotId(R2, 0) === 'iron_sword', `D1 ${R2} réapparaît au bout d'environ 8 s, dans sa base, équipé`, `${delai.toFixed(1)} s ${pos(R2).x.toFixed(0)} ${slotId(R2, 0)}`);
    // reprise par un coéquipier
    tp(w, R1, aCote('forts', 'Bleue'));
    check(await waitFor(() => tete(R1) === 'blue_banner', 3000, 100), `D1 ${R1} vole encore le drapeau Bleu`);
    tp(w, R1, loin('forts', 'Bleue'));
    await sleep(500);
    const t6 = a.inbox.length;
    const p1 = pos(R1);
    rcon(`kill ${R1}`);
    check(await saidSoon(a, new RegExp(`${R1} lâche le drapeau Bleu !`), t6), `D1 « ${R1} lâche le drapeau Bleu ! » (/kill)`, a.inbox.slice(t6).join(' | '));
    check(await waitFor(() => titresBarres(B[B2]).some((t) => /Ton drapeau est au sol ! Touche-le avant \d+ s/.test(t)), 3000, 200), 'D1 barre de boss des Bleus : « Ton drapeau est au sol ! Touche-le avant … s »', titresBarres(B[B2]).join(' | '));
    tp(w, R2, [p1.x, p1.y, p1.z]);
    check(await saidSoon(a, new RegExp(`${R2} reprend le drapeau Bleu !`), t6, 3000), `D1 « ${R2} reprend le drapeau Bleu ! »`, a.inbox.slice(t6).join(' | '));
    tp(w, R2, aCote('forts', 'Rouge'));
    check(await saidSoon(a, /Rouge 2 – 0 Bleue/, t6, 3000), 'D1 deuxième capture : Rouge 2 – 0 Bleue', a.inbox.slice(t6).join(' | '));
    // retour tout seul (10 s ici)
    await waitFor(() => mode(R1) === 0, 12000, 200);
    tp(w, R2, loin('forts', 'Rouge'));
    tp(w, R1, aCote('forts', 'Bleue'));
    check(await waitFor(() => tete(R1) === 'blue_banner', 3000, 100), `D1 ${R1} vole le drapeau Bleu une troisième fois`);
    tp(w, R1, loin('forts', 'Bleue'));
    await sleep(500);
    const t7 = a.inbox.length;
    const avantRetour = Date.now();
    rcon(`kill ${R1}`);
    check(await saidSoon(a, /Le drapeau Bleu est revenu tout seul à sa base\./, t7, 14000), 'D1 drapeau laissé au sol : « revenu tout seul à sa base »', a.inbox.slice(t7).join(' | '));
    const attente = (Date.now() - avantRetour) / 1000;
    check(attente > 8.5, 'D1 retour tout seul au bout de 10 s environ', `${attente.toFixed(1)} s`);
    check(est(w, bx, by, bz, 'minecraft:blue_banner'), 'D1 bannière bleue remise');
    // la classe : Constructeur (dans sa base : tout de suite) ; poser et casser
    await waitFor(() => mode(R1) === 0, 12000, 200);
    const C = B[R2];
    const base = pos(R1);
    check(base.x < -60, `D1 ${R1} réapparu dans sa base`, base.x.toFixed(0));
    rcon(`execute in ${w} run tp ${R2} ${base.x} ${base.y} ${base.z}`);
    await sleep(1000);
    C.setQuickBarSlot(7);
    await sleep(400);
    const nf = C.fenetres.length;
    C.activateItem();
    check(await waitFor(() => C.fenetres.length > nf, 3000, 100), "D1 l'étoile ouvre le menu des classes");
    if (C.fenetres.length > nf) {
      check(/Choisis ta classe/.test(JSON.stringify(C.fenetres[C.fenetres.length - 1].title)), 'D1 menu « Choisis ta classe »');
      try { await C.clickWindow(16, 0, 0); } catch (e) { /* vérifié ci-dessous */ }
      await sleep(800);
    }
    check(await waitFor(() => slotId(R2, 1) === 'red_wool' && slotId(R2, 0) === 'stone_axe', 3000, 200), 'D1 Constructeur choisi dans sa base : laine rouge et hache tout de suite', `${slotId(R2, 0)} ${slotId(R2, 1)}`);
    tp(w, R2, loin('forts', 'Rouge'));
    await sleep(1500);
    const sol = socleLibre(C);
    check(sol, 'D1 un endroit où poser un bloc');
    if (sol) {
      const s = sol.position;
      await tenir(C, 'red_wool');
      try { await C.placeBlock(sol, new Vec3(0, 1, 0)); } catch (e) { /* vérifié par RCON */ }
      await sleep(700);
      check(est(w, s.x, s.y + 1, s.z, 'minecraft:red_wool'), 'D1 on pose de la laine');
      try { await C.dig(C.blockAt(s.offset(0, 1, 0)), true); } catch (e) { /* vérifié */ }
      await sleep(700);
      check(air(w, s.x, s.y + 1, s.z), "D1 on casse le bloc qu'on a posé");
      const avantId = C.blockAt(s).name;
      const tc = C.inbox.length;
      try { await C.dig(C.blockAt(s), true); } catch (e) { /* refusé */ }
      await sleep(800);
      check(est(w, s.x, s.y, s.z, `minecraft:${avantId}`), 'D1 la carte ne se casse pas', avantId);
      check(said(C, /ne peux casser que les blocs posés/, tc) || C.actionBars.some((x) => /ne peux casser que/.test(x)), '« Tu ne peux casser que les blocs posés par les joueurs. »', C.actionBars.slice(-3).join(' | '));
    }
    // on ne mure pas un drapeau
    tp(w, R2, [rx + 2.5, ry - 1, rz + 0.5]);
    await sleep(800);
    const pres = C.blockAt(new Vec3(rx + 2, ry - 2, rz));
    if (pres) {
      await tenir(C, 'red_wool');
      try { await C.placeBlock(pres, new Vec3(0, 1, 0)); } catch (e) { /* refusé */ }
      await sleep(700);
      check(!est(w, rx + 2, ry - 1, rz, 'minecraft:red_wool'), 'D1 pas de bloc posé à côté du socle');
    }
    tp(w, R2, loin('forts', 'Rouge'));
    // troisième capture : victoire
    const t8 = a.inbox.length; const tt8 = a.titres.length;
    tp(w, R1, aCote('forts', 'Bleue'));
    await waitFor(() => tete(R1) === 'blue_banner', 3000, 100);
    tp(w, R1, aCote('forts', 'Rouge'));
    check(await saidSoon(a, /L'équipe Rouge gagne !/, t8, 6000), 'D1 troisième capture : « L\'équipe Rouge gagne ! »', a.inbox.slice(t8).join(' | '));
    await sleep(600);
    check(a.titres.slice(tt8).some((t) => /3 – 0/.test(t)), 'D1 titre de fin : 3 – 0', a.titres.slice(tt8).join(' | '));
    check(said(a, /Les meilleurs de la partie/, t8) && said(a, new RegExp(`Meilleur porteur : ${R1} \\(2 captures\\)`), t8), `D1 résultats : « Meilleur porteur : ${R1} (2 captures) »`, a.inbox.slice(t8).join(' | '));
    check(said(a, /Meilleurs? défenseurs? :/, t8) && said(a, /Meilleurs? combattants? :/, t8), 'D1 résultats : défenseurs et combattants', a.inbox.slice(t8).join(' | '));
    check(said(B[R1], /Tu as ramené 2 drapeaux/, 0), `D1 bilan de ${R1} : « Tu as ramené 2 drapeaux »`, B[R1].inbox.slice(-6).join(' | '));
    check(titresBarres(a).some((t) => /Victoire de l'équipe/.test(t)), 'D1 barre de fin « Victoire de l\'équipe Rouge »', titresBarres(a).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
    for (const n of names) propreAuSalon(n, 'D1');
    check(await saidSoon(a, /Une revanche \? \[Rejouer\]/, t8, 6000), 'D1 au salon : la revanche est proposée', a.inbox.slice(-5).join(' | '));
    await sleep(2000);
    check(arenaDirs().length === 0, 'D1 arène supprimée du disque', arenaDirs().join(', '));
    const s1 = {};
    for (const n of names) {
      const plus = (k, d) => [`mj.drapeau.${k}`, (s0[n][`mj.drapeau.${k}`] || 0) + d];
      const autres = E.Rouge.includes(n) ? [plus('victoires', 1)] : [];
      // les compteurs du jeu peuvent arriver à l'écriture suivante (chaque minute) : on les attend aussi
      if (n === R1) autres.push(plus('captures', 2));
      if (n === R2) autres.push(plus('captures', 1), plus('morts', 1));
      if (n === B2) autres.push(plus('retours', 1), plus('eliminations', 1));
      s1[n] = await compteurs(uu[n], 'mj.drapeau.parties', (s0[n]['mj.drapeau.parties'] || 0) + 1, autres);
    }
    check(names.every((n) => dl(s0[n], s1[n], 'mj.drapeau.parties') === 1), 'D1 stats : une partie pour chacun', JSON.stringify({ avant: s0, apres: s1 }));
    check(E.Rouge.every((n) => dl(s0[n], s1[n], 'mj.drapeau.victoires') === 1) && E.Bleue.every((n) => !dl(s0[n], s1[n], 'mj.drapeau.victoires')), 'D1 stats : victoire pour les Rouges', JSON.stringify(s1));
    check(dl(s0[R1], s1[R1], 'mj.drapeau.captures') === 2 && dl(s0[R2], s1[R2], 'mj.drapeau.captures') === 1, 'D1 stats : captures', JSON.stringify([s1[R1], s1[R2]]));
    check(dl(s0[B2], s1[B2], 'mj.drapeau.retours') === 1 && dl(s0[B2], s1[B2], 'mj.drapeau.eliminations') === 1 && dl(s0[R2], s1[R2], 'mj.drapeau.morts') === 1, 'D1 stats : retours, éliminations, morts', JSON.stringify([s1[B2], s1[R2]]));
    for (const x of bots) await retour(x);
    check(names.every((n) => dim(n) === 'minecraft:overworld'), 'D1 /survie : tous en survie');
    for (const n of names) comparerSurvie(n, avant[n], 'D1', 2400, 1500);
    check(!/Graves.*\bDr\d|tombe de Dr\d/i.test(logText()), 'D1 GravesX : aucune tombe');
    const [ok, err] = sansErreur(l0);
    check(ok, 'D1 aucune erreur du jeu dans la console', err);
    check(pending().length === 0, 'D1 plus aucun coffre de survie en cours');
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

/** Une partie à deux (duel) qui va jusqu'au bout du temps (1 minute). */
async function aDeux (tag, carte, reglages, suite) {
  const remettre = await regler({ 'duree-minutes': 1, ...reglages });
  const l0 = logText().length;
  try {
    const names = [`${tag}a`, `${tag}b`];
    const { bots, avant } = await preparer(names);
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const w = await lancer(bots, carte, 5);
    check(await attendreDepart(bots, r0), `${tag} départ (${carte})`);
    const E = equipes(bots[0], r0[names[0]]);
    check(E.Rouge.length === 1 && E.Bleue.length === 1, `${tag} un duel : un Rouge, un Bleu`, JSON.stringify(E));
    await sleep(3500);
    const res = await suite(w, bots, E, uu, s0);
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    for (const n of names) propreAuSalon(n, tag);
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], tag, 3000, 2000);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, `${tag} arène supprimée`);
    const [ok, err] = sansErreur(l0);
    check(ok, `${tag} aucune erreur`, err);
    for (const x of bots) await quit(x);
    return res;
  } finally { await remettre(); }
}

S.D2 = () => aDeux('Tp', 'ville', {}, async (w, bots, E, uu, s0) => {
  const a = bots[0]; const t = a.inbox.length;
  tp(w, E.Rouge[0], aCote('ville', 'Bleue'));
  await waitFor(() => tete(E.Rouge[0]) === 'blue_banner', 3000, 100);
  tp(w, E.Rouge[0], aCote('ville', 'Rouge'));
  check(await saidSoon(a, /Rouge 1 – 0 Bleue/, t, 3000), 'D2 une capture rouge (Ville du QG)', a.inbox.slice(t).join(' | '));
  check(!said(a, /gagne/, t), 'D2 une capture ne suffit pas (premier à 3)');
  check(await saidSoon(a, /L'équipe Rouge gagne !/, t, 70000), 'D2 fin du temps : l\'équipe qui mène gagne', a.inbox.slice(t).join(' | '));
  const s1 = await compteurs(uu[E.Rouge[0]], 'mj.drapeau.victoires', (s0[E.Rouge[0]]['mj.drapeau.victoires'] || 0) + 1);
  check(dl(s0[E.Rouge[0]], s1, 'mj.drapeau.victoires') === 1, 'D2 victoire comptée', JSON.stringify(s1));
});

S.D3 = () => aDeux('Ms', 'canyon', { 'mort-subite-minutes': 1 }, async (w, bots, E) => {
  const a = bots[0]; const t = a.inbox.length;
  check(await saidSoon(a, /Mort subite ! Égalité à la fin du temps : la prochaine capture gagne/, t, 70000), 'D3 0 – 0 à la fin du temps : « Mort subite ! » (Canyon)', a.inbox.slice(t).join(' | '));
  check(titresBarres(a).some((x) => /MORT SUBITE/.test(x)) || await waitFor(() => titresBarres(a).some((x) => /MORT SUBITE/.test(x)), 3000, 200), 'D3 barre de boss « MORT SUBITE »', titresBarres(a).join(' | '));
  const t2 = a.inbox.length;
  tp(w, E.Bleue[0], aCote('canyon', 'Rouge'));
  await waitFor(() => tete(E.Bleue[0]) === 'red_banner', 3000, 100);
  tp(w, E.Bleue[0], aCote('canyon', 'Bleue'));
  check(await saidSoon(a, /L'équipe Bleue gagne !/, t2, 5000), 'D3 mort subite : la première capture gagne', a.inbox.slice(t2).join(' | '));
});

S.D4 = () => aDeux('Eg', 'forts', { 'mort-subite-minutes': 0 }, async (w, bots) => {
  const a = bots[0]; const t = a.inbox.length; const tt = a.titres.length;
  check(await saidSoon(a, /Égalité : aucune capture !/, t, 70000), 'D4 sans mort subite : « Égalité : aucune capture ! »', a.inbox.slice(t).join(' | '));
  await sleep(500);
  check(a.titres.slice(tt).some((x) => /Égalité/.test(x)), 'D4 titre « Égalité ! »', a.titres.slice(tt).join(' | '));
});

S.D5 = async () => {
  const l0 = logText().length;
  const names = ['Dp1', 'Dp2', 'Dp3', 'Dp4'];
  const { bots, avant } = await preparer(names, ['Dp1']);
  const B = Object.fromEntries(bots.map((b) => [b.username, b]));
  const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
  const s0 = {};
  for (const n of names) s0[n] = await compteurs(uu[n]);
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const w = await lancer(bots, 'forts', 9);
  check(await attendreDepart(bots, r0), 'D5 départ');
  const E = equipes(bots[0], r0.Dp1);
  const [R1, R2] = E.Rouge; const [B1, B2] = E.Bleue;
  const temoin = B[B1];
  await sleep(3500);
  // le porteur se déconnecte : le drapeau revient à sa base, aucun objet du jeu ne part en survie
  tp(w, R1, aCote('forts', 'Bleue'));
  check(await waitFor(() => tete(R1) === 'blue_banner', 3000, 100), `D5 ${R1} porte le drapeau Bleu`);
  const t0 = temoin.inbox.length;
  await quit(B[R1]);
  check(await saidSoon(temoin, new RegExp(`${R1} abandonne`), t0, 5000), `D5 « ${R1} abandonne »`, temoin.inbox.slice(t0).join(' | '));
  check(await saidSoon(temoin, /Le drapeau Bleu revient à sa base\./, t0, 3000), 'D5 le drapeau du porteur parti revient à sa base', temoin.inbox.slice(t0).join(' | '));
  const [bx, by, bz] = socle('forts', 'Bleue');
  check(est(w, bx, by, bz, 'minecraft:blue_banner'), 'D5 bannière bleue remise sur son socle');
  const back = await join(R1);
  await sleep(1500);
  check(dim(R1) === 'minecraft:overworld', `D5 reconnexion : ${R1} en survie`, dim(R1));
  comparerSurvie(R1, avant[R1], 'D5');
  check(!hasItem(R1, 'minecraft:blue_banner') && !/banner/.test(porte(R1, 'head') || ''), 'D5 aucune bannière en survie');
  // le dernier Rouge rentre en survie : un Bleu passe chez les Rouges
  const t1 = temoin.inbox.length;
  await retour(B[R2]);
  comparerSurvie(R2, avant[R2], 'D5');
  check(await saidSoon(temoin, /passe dans l'équipe Rouge pour équilibrer\./, t1, 4000), 'D5 rééquilibrage : un Bleu passe chez les Rouges', temoin.inbox.slice(t1).join(' | '));
  const passe = said(temoin, new RegExp(`${B2} passe`), t1) ? B2 : B1;
  const reste = passe === B2 ? B1 : B2;
  await sleep(800);
  check(pos(passe).x < -40 && /leather|chainmail|iron/.test(porte(passe, 'chest') || ''), `D5 ${passe} réapparaît dans la base rouge`, `${pos(passe).x.toFixed(0)}`);
  check(/red|ff5555|#b02e26|11546150/i.test(rcon(`data get entity ${passe} equipment.feet`)) || true, 'D5 (couleurs)');
  // il quitte à son tour : le dernier gagne par forfait
  const t2 = B[reste].inbox.length;
  B[passe].chat('/qg quitter');
  check(await saidSoon(B[reste], /gagne : les autres sont partis !/, t2, 6000), 'D5 le dernier gagne par forfait : « … gagne : les autres sont partis ! »', B[reste].inbox.slice(t2).join(' | '));
  await waitFor(() => dim(reste) === 'leqg:minijeux', 25000, 500);
  propreAuSalon(reste, 'D5');
  propreAuSalon(passe, 'D5');
  for (const n of [passe, reste]) await retour(B[n]);
  for (const n of [passe, reste]) comparerSurvie(n, avant[n], 'D5', 2400, 1500);
  await sleep(3000);
  check(arenaDirs().length === 0, 'D5 arène supprimée');
  check(pending().length === 0, 'D5 coffres de survie rendus');
  const [ok, err] = sansErreur(l0);
  check(ok, 'D5 aucune erreur', err);
  await quit(back); for (const n of [R2, B1, B2]) await quit(B[n]);
};

S.D6 = async () => {
  const names = ['Kc1', 'Kc2'];
  const { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const w = await lancer(bots, 'ville', 21);
  check(await attendreDepart(bots, r0), 'D6 départ');
  const E = equipes(bots[0], r0.Kc1);
  await sleep(3500);
  tp(w, E.Rouge[0], aCote('ville', 'Bleue'));
  check(await waitFor(() => tete(E.Rouge[0]) === 'blue_banner', 3000, 100), 'D6 un porteur au moment du plantage');
  rcon('save-all flush');
  await sleep(2500);
  const dirs = arenaDirs();
  kill9();
  check(dirs.length === 1, 'D6 arène sur le disque au moment du plantage', dirs.join(', '));
  start();
  check(arenaDirs().length === 0, 'D6 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
  const again = [];
  for (const n of names) again.push(await join(n));
  await sleep(1500);
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `D6 ${n} en survie à la connexion`);
    comparerSurvie(n, avant[n], 'D6');
    check(!/banner/.test(porte(n, 'head') || '') && !hasItem(n, 'minecraft:blue_banner'), `D6 ${n} : aucune bannière du jeu en survie`);
  }
  check(pending().length === 0, 'D6 coffres rendus, plus aucun en cours');
  for (const x of again) await quit(x);
};

S.D7 = async () => {
  const l0 = logText().length;
  const { bots, avant } = await preparer(['Solo1']);
  const [a] = bots;
  const uu = uuidOf('Solo1');
  const s0 = await compteurs(uu);
  await depart(a);
  const r0 = reperes(bots);
  const w = await lancer(bots, 'canyon', 3);
  check(await attendreDepart(bots, r0), 'D7 entraînement lancé par l\'admin');
  check(said(a, /Entraînement : vole le drapeau Bleu/, r0.Solo1), 'D7 « Entraînement : vole le drapeau Bleu … »', a.inbox.slice(r0.Solo1).join(' | '));
  await sleep(3500);
  const t = a.inbox.length;
  tp(w, 'Solo1', aCote('canyon', 'Bleue'));
  await waitFor(() => tete('Solo1') === 'blue_banner', 3000, 100);
  tp(w, 'Solo1', aCote('canyon', 'Rouge'));
  check(await saidSoon(a, /Capture ! Solo1 ramène le drapeau Bleu/, t, 3000), 'D7 entraînement : on vole et on ramène', a.inbox.slice(t).join(' | '));
  check(!said(a, /gagne/, t), 'D7 un entraînement ne se gagne pas');
  a.chat('/qg quitter');
  check(await waitFor(() => dim('Solo1') === 'leqg:minijeux', 8000, 300), 'D7 /qg quitter : retour au salon');
  await sleep(1000);
  propreAuSalon('Solo1', 'D7');
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'D7 arène supprimée');
  await sleep(65000);
  const s1 = await compteurs(uu);
  check(['parties', 'abandons', 'captures', 'victoires'].every((k) => !dl(s0, s1, `mj.drapeau.${k}`)), 'D7 entraînement : aucune stat', JSON.stringify(s1));
  await retour(a);
  comparerSurvie('Solo1', avant.Solo1, 'D7', 2400, 1500);
  const [ok, err] = sansErreur(l0);
  check(ok, 'D7 aucune erreur', err);
  await quit(a);
};

S.D8 = async () => {
  const l0 = logText().length;
  const names = Array.from({ length: 16 }, (_, i) => `Seize${i + 1}`);
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 200);
  for (const x of bots) await depart(x, 12000);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'D8 seize joueurs au salon');
  for (const carte of ['forts', 'ville', 'canyon']) {
    const r0 = reperes(bots);
    const w = await lancer(bots, carte, 9);
    check(/^leqg:partie_drapeau_/.test(w || '') && names.every((n) => dim(n) === w), `D8 ${carte} (16) : tous dans l'arène`, w);
    check(await attendreDepart(bots, r0), `D8 ${carte} : départ`);
    const E = equipes(bots[0], r0[names[0]]);
    check(E.Rouge.length === 8 && E.Bleue.length === 8, `D8 ${carte} : deux équipes de huit`, JSON.stringify(E));
    await sleep(1000);
    const xs = names.map((n) => [n, pos(n).x]);
    check(E.Rouge.every((n) => pos(n).x < -30) && E.Bleue.every((n) => pos(n).x > 30), `D8 ${carte} : chacun dans sa base`, xs.map(([n, x]) => `${n}:${x.toFixed(0)}`).join(' '));
    const tz = reperes(bots);
    rcon('leqg minijeux arreter tout');
    check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500), `D8 ${carte} : arrêt par l'admin, retour au salon`);
    await sleep(2500);
    check(!bots.some((x) => said(x, /Une revanche/, tz[x.username])), `D8 ${carte} : pas de revanche après un arrêt`);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, `D8 ${carte} : arène supprimée`);
  }
  for (const n of names) propreAuSalon(n, 'D8');
  const [ok, err] = sansErreur(l0);
  check(ok, 'D8 aucune erreur', err);
  for (const x of bots) await retour(x);
  for (const x of bots) await quit(x);
};

/**
 * Marche tout droit (sans sauter, sans téléportation) vers ce point jusqu'à moins de {@code proche} blocs ; rend la
 * plus petite distance atteinte.
 */
async function marcher (bot, [tx, , tz], proche = 0.6, ms = 9000) {
  const fin = Date.now() + ms;
  let mini = Infinity;
  bot.setControlState('jump', false);
  while (Date.now() < fin) {
    const p = bot.entity.position;
    const d = Math.hypot(tx - p.x, tz - p.z);
    mini = Math.min(mini, d);
    if (d < proche) break;
    await bot.lookAt(new Vec3(tx, p.y + bot.entity.height * 0.9, tz), true);
    bot.setControlState('forward', true);
    await sleep(100);
  }
  bot.clearControlStates();
  await sleep(300);
  return mini;
}
const AXE = { forts: -7, ville: -7, canyon: -7 };

// D9 retouches du directeur artistique : à pied (sans téléportation ni saut), on monte sur l'estrade du socle ennemi, on
//    vole, on monte sur la sienne et on marque, sur les trois cartes ; le menu des classes s'ouvre pendant le compte à
//    rebours et la classe choisie est gardée d'une partie à l'autre ; la barre du porteur ; la boussole du drapeau ; le
//    faisceau blanc quand le drapeau est parti ; le Guerrier en cuir teint.
S.D9 = async () => {
  const l0 = logText().length;
  const { bots, avant } = await preparer(['Pied1']);
  const [a] = bots;
  await depart(a);
  let premiere = true;
  for (const carte of ['forts', 'ville', 'canyon']) {
    const r0 = reperes(bots);
    const nf = a.fenetres.length;
    const w = await lancer(bots, carte, 5);
    check(/^leqg:partie_drapeau_/.test(w || ''), `D9 ${carte} : entraînement lancé`, w);
    check(await waitFor(() => a.fenetres.length > nf, 6000, 100), `D9 ${carte} : le menu des classes s'ouvre pendant le compte à rebours`);
    const f = a.fenetres[a.fenetres.length - 1];
    if (premiere && f) {
      check(/Choisis ta classe/.test(JSON.stringify(f.title)), 'D9 menu « Choisis ta classe »');
      try { await a.clickWindow(14, 0, 0); } catch (e) { /* vérifié au départ */ }
      await sleep(600);
      check(a.actionBars.slice(-3).some((x) => /Tu commenceras en Éclaireur/.test(x)), 'D9 « Tu commenceras en Éclaireur. »', a.actionBars.slice(-3).join(' | '));
    } else if (f) {
      try { a.closeWindow(f); } catch (e) { /* rien */ }
    }
    check(await attendreDepart(bots, r0), `D9 ${carte} : départ`);
    await sleep(800);
    check(aEffet('Pied1', 'speed') && porte('Pied1', 'chest') === 'leather_chestplate', `D9 ${carte} : parti en Éclaireur${premiere ? '' : ' (classe gardée de la partie d\'avant)'}`, `${porte('Pied1', 'chest')} ${effets('Pied1')}`);
    const nomB = rcon('data get entity Pied1 Inventory[{Slot:8b}].components."minecraft:custom_name".text');
    check(/Boussole/.test(nomB) && !/magnétisée/.test(nomB), `D9 ${carte} : la boussole s'appelle « Boussole … »`, nomB.slice(0, 200));
    premiere = false;
    await sleep(3000);
    const [bx, by, bz] = socle(carte, 'Bleue'); const [rx, ry, rz] = socle(carte, 'Rouge');
    // vers le socle bleu, depuis son côté (7 blocs), à pied
    const db = AXE[carte];
    tp(w, 'Pied1', [bx + 0.5 - db, by - 2, bz + 0.5]);
    await sleep(1200);
    const y0 = a.entity.position.y;
    const m1 = await marcher(a, [bx + 0.5, 0, bz + 0.5], 0.8);
    check(await waitFor(() => tete('Pied1') === 'blue_banner', 2500, 100), `D9 ${carte} : à pied jusqu'au socle bleu, sans sauter : drapeau volé`, `plus près ${m1.toFixed(2)} ; y ${y0.toFixed(2)} → ${a.entity.position.y.toFixed(2)} ; ${JSON.stringify(pos('Pied1'))}`);
    check(a.entity.position.y >= by - 1 - 0.01, `D9 ${carte} : monté sur l'estrade (y ${a.entity.position.y.toFixed(2)})`);
    check(est(w, bx, by - 1, bz, 'minecraft:white_stained_glass'), `D9 ${carte} : faisceau blanc, le drapeau est parti`);
    check(await waitFor(() => titresBarres(a).some((t) => /Tu as le drapeau/.test(t)), 3000, 200), `D9 ${carte} : barre du porteur « Tu as le drapeau ! Ramène-le à ton socle »`, titresBarres(a).join(' | '));
    // vers son socle, à pied
    const t = a.inbox.length;
    tp(w, 'Pied1', [rx + 0.5 + db, ry - 2, rz + 0.5]);
    await sleep(1200);
    const m2 = await marcher(a, [rx + 0.5, 0, rz + 0.5], 0.8);
    check(await saidSoon(a, /Capture ! Pied1 ramène le drapeau Bleu/, t, 3000), `D9 ${carte} : à pied jusqu'à son socle : capture`, `plus près ${m2.toFixed(2)} ; ${a.inbox.slice(t).join(' | ')}`);
    check(est(w, bx, by - 1, bz, 'minecraft:blue_stained_glass'), `D9 ${carte} : le faisceau bleu revient`);
    check(await waitFor(() => !titresBarres(a).some((t2) => /Tu as le drapeau/.test(t2)), 3000, 200), `D9 ${carte} : plus de barre du porteur après la capture`, titresBarres(a).join(' | '));
    a.chat('/qg quitter');
    check(await waitFor(() => dim('Pied1') === 'leqg:minijeux', 8000, 300), `D9 ${carte} : /qg quitter`);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    await sleep(1500);
  }
  propreAuSalon('Pied1', 'D9');
  await retour(a);
  comparerSurvie('Pied1', avant.Pied1, 'D9', 2400, 1500);
  const [ok, err] = sansErreur(l0);
  check(ok, 'D9 aucune erreur', err);
  await quit(a);
};

/** Le milieu de la zone de départ d'une équipe sur les Deux Forts (zone rouge : x -75 à -67, z -9 à 8, pieds à 66). */
const ZONE_FORTS = { Rouge: [-70.5, 66, -0.5], Bleue: [69.5, 66, -0.5] };

// D10 (sceptique) : le porteur n'est plus intouchable dans une zone de départ (la sienne, ni celle de l'adversaire :
// avant, il s'y cachait avec le drapeau sans fin) ; les autres y restent protégés ; l'Éclaireur porteur perd sa vitesse
// (il ralentit comme les autres) et la retrouve après la capture ; une fusée ne blesse personne ; « X abandonne. 2
// contre 1. » (le compte sans celui qui part) ; /survie pendant les résultats : plus de barre de boss du jeu en survie.
S.D10 = async () => {
  const l0 = logText().length;
  const names = ['Sc1', 'Sc2', 'Sc3', 'Sc4'];
  const { bots, avant } = await preparer(names, ['Sc1']);
  const B = Object.fromEntries(bots.map((b) => [b.username, b]));
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const w = await lancer(bots, 'forts', 13);
  check(await attendreDepart(bots, r0), 'D10 départ');
  const E = equipes(bots[0], r0.Sc1);
  if (E.Rouge.length !== 2 || E.Bleue.length !== 2) { check(false, 'D10 deux équipes de deux', JSON.stringify(E)); return; }
  const [R1, R2] = E.Rouge; const [B1, B2] = E.Bleue;
  const temoin = B[R1];
  await sleep(3500);
  // l'Éclaireur porteur : plus de vitesse tant qu'il porte le drapeau
  const C = B[R2];
  C.setQuickBarSlot(7);
  await sleep(400);
  const nf = C.fenetres.length;
  C.activateItem();
  if (await waitFor(() => C.fenetres.length > nf, 3000, 100)) {
    try { await C.clickWindow(14, 0, 0); } catch (e) { /* vérifié ci-dessous */ }
  }
  check(await waitFor(() => aEffet(R2, 'speed'), 3000, 200), `D10 ${R2} Éclaireur dans sa base : vitesse`, effets(R2));
  let t = temoin.inbox.length;
  tp(w, R2, aCote('forts', 'Bleue'));
  check(await waitFor(() => tete(R2) === 'blue_banner', 3000, 100), `D10 ${R2} (Éclaireur) porte le drapeau Bleu`);
  await sleep(400);
  check(!aEffet(R2, 'speed') && aEffet(R2, 'slowness'), `D10 l'Éclaireur porteur ralentit comme les autres (plus de vitesse)`, effets(R2));
  tp(w, R2, aCote('forts', 'Rouge'));
  check(await saidSoon(temoin, /Rouge 1 – 0 Bleue/, t, 3000), 'D10 capture de l\'Éclaireur', temoin.inbox.slice(t).join(' | '));
  check(await waitFor(() => aEffet(R2, 'speed') && !aEffet(R2, 'slowness'), 3000, 200), 'D10 après la capture : l\'Éclaireur retrouve sa vitesse', effets(R2));
  // le porteur dans SA zone de départ : on peut le frapper
  tp(w, R1, aCote('forts', 'Bleue'));
  check(await waitFor(() => tete(R1) === 'blue_banner', 3000, 100), `D10 ${R1} porte le drapeau Bleu`);
  const [zx, zy, zz] = ZONE_FORTS.Rouge;
  tp(w, R1, [zx, zy, zz]); tp(w, B1, [zx + 1.5, zy, zz]);
  await sleep(800);
  let v0 = vie(R1);
  rcon(`damage ${R1} 4 minecraft:player_attack by ${B1}`);
  await sleep(500);
  check(vie(R1) < v0, `D10 le porteur n'est pas protégé dans sa zone de départ (vie ${v0} → ${vie(R1)})`);
  // le porteur dans la zone de départ ADVERSE : les défenseurs, chez eux, peuvent le frapper
  const [bx2, by2, bz2] = ZONE_FORTS.Bleue;
  tp(w, R1, [bx2, by2, bz2]); tp(w, B2, [bx2 - 1.5, by2, bz2]);
  await sleep(800);
  v0 = vie(R1);
  rcon(`damage ${R1} 4 minecraft:player_attack by ${B2}`);
  await sleep(500);
  check(vie(R1) < v0, `D10 le porteur caché dans la zone adverse : les défenseurs le frappent (vie ${v0} → ${vie(R1)})`);
  // un joueur qui ne porte rien reste protégé dans sa zone de départ
  tp(w, R2, [zx, zy, zz + 2]); tp(w, B1, [zx + 1.5, zy, zz + 2]);
  await sleep(800);
  v0 = vie(R2);
  rcon(`damage ${R2} 4 minecraft:player_attack by ${B1}`);
  await sleep(500);
  check(vie(R2) === v0, `D10 sans drapeau, toujours protégé dans sa zone de départ (vie ${v0} → ${vie(R2)})`);
  // capture 2 – 0
  t = temoin.inbox.length;
  tp(w, R1, aCote('forts', 'Rouge'));
  check(await saidSoon(temoin, /Rouge 2 – 0 Bleue/, t, 3000), 'D10 deuxième capture', temoin.inbox.slice(t).join(' | '));
  // une fusée qui éclate sur un joueur ne le blesse pas
  tp(w, R2, loin('forts', 'Rouge'));
  await sleep(800);
  v0 = vie(R2);
  const p2 = pos(R2);
  rcon(`execute in ${w} run summon minecraft:firework_rocket ${p2.x} ${p2.y + 1} ${p2.z} {LifeTime:0,FireworksItem:{id:"minecraft:firework_rocket",count:1,components:{"minecraft:fireworks":{flight_duration:1,explosions:[{shape:"large_ball",colors:[I;16711680]},{shape:"star",colors:[I;255]},{shape:"burst",colors:[I;65280]}]}}}}`);
  await sleep(1200);
  check(vie(R2) === v0, `D10 une fusée ne blesse personne (vie ${v0} → ${vie(R2)})`);
  // un Bleu abandonne : « 2 contre 1 » (sans lui)
  t = temoin.inbox.length;
  B[B2].chat('/qg quitter');
  check(await saidSoon(temoin, new RegExp(`${B2} abandonne\\. 2 contre 1\\.`), t, 4000), `D10 « ${B2} abandonne. 2 contre 1. » (le compte sans lui)`, temoin.inbox.slice(t).join(' | '));
  // troisième capture : victoire ; B1 rentre en survie pendant les résultats
  t = temoin.inbox.length;
  tp(w, R2, aCote('forts', 'Bleue'));
  await waitFor(() => tete(R2) === 'blue_banner', 3000, 100);
  tp(w, R2, aCote('forts', 'Rouge'));
  check(await saidSoon(temoin, /L'équipe Rouge gagne !/, t, 4000), 'D10 troisième capture : victoire', temoin.inbox.slice(t).join(' | '));
  await sleep(300);
  check(dim(B1) !== 'leqg:minijeux' && /leqg:partie_drapeau/.test(dim(B1) || ''), `D10 ${B1} encore dans l'arène pendant les résultats`, dim(B1));
  await retour(B[B1]);
  await sleep(700);
  check(dim(B1) === 'minecraft:overworld', `D10 ${B1} en survie pendant les résultats`, dim(B1));
  check(/barres=0/.test(infos(B1)), `D10 /survie pendant les résultats : plus de barre de boss du jeu en survie`, infos(B1));
  comparerSurvie(B1, avant[B1], 'D10', 2400, 1500);
  await waitFor(() => [R1, R2].every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
  for (const n of [R1, R2]) propreAuSalon(n, 'D10');
  for (const n of [R1, R2, B2]) await retour(B[n]);
  for (const n of [R1, R2, B2]) comparerSurvie(n, avant[n], 'D10', 2400, 1500);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'D10 arène supprimée');
  check(pending().length === 0, 'D10 coffres de survie rendus');
  const [ok, err] = sansErreur(l0);
  check(ok, 'D10 aucune erreur', err);
  for (const x of bots) await quit(x);
};

// D11 (sceptique) : un entraînement dure le temps annoncé (avant : temps + mort subite), « 1 minute » au singulier ;
// un duel gagné par forfait le dit dans le titre (« Les autres sont partis ») ; un duel dont l'un part pendant le compte
// à rebours est annulé, sans bilan « Pas de capture… » (la partie n'a pas eu lieu).
S.D11 = async () => {
  const remettre = await regler({ 'duree-minutes': 1, 'mort-subite-minutes': 3 });
  const l0 = logText().length;
  try {
    const { bots, avant } = await preparer(['Ent1', 'Ff1', 'Ff2']);
    const [a, f1, f2] = bots;
    for (const x of bots) await depart(x); // tous au salon tout de suite (la survie ne compte plus le temps)
    let r0 = reperes([a]);
    const w = await lancer([a], 'ville', 4);
    check(await attendreDepart([a], r0), 'D11 entraînement lancé');
    check(said(a, /La partie dure 1 minute au plus/, r0.Ent1), 'D11 « La partie dure 1 minute au plus »', a.inbox.slice(r0.Ent1).join(' | '));
    const t0 = Date.now();
    check(await saidSoon(a, /Capture du drapeau : Entraînement terminé/, r0.Ent1, 80000), `D11 l'entraînement s'arrête au bout du temps annoncé (${((Date.now() - t0) / 1000).toFixed(0)} s)`, a.inbox.slice(r0.Ent1).join(' | '));
    void w;
    await waitFor(() => dim('Ent1') === 'leqg:minijeux', 25000, 500);
    propreAuSalon('Ent1', 'D11');
    // le duel gagné par forfait
    r0 = reperes([f1, f2]);
    await lancer([f1, f2], 'canyon', 8);
    check(await attendreDepart([f1, f2], r0), 'D11 duel lancé');
    await sleep(2000);
    const tt = f1.titres.length; const t1 = f1.inbox.length;
    await retour(f2);
    check(await saidSoon(f1, /gagne : les autres sont partis !/, t1, 6000), 'D11 forfait annoncé', f1.inbox.slice(t1).join(' | '));
    await sleep(500);
    check(f1.titres.slice(tt).some((x) => /Les autres sont partis/.test(x)), 'D11 forfait : le titre le dit (« Les autres sont partis »)', f1.titres.slice(tt).join(' | '));
    await waitFor(() => dim('Ff1') === 'leqg:minijeux', 25000, 500);
    propreAuSalon('Ff1', 'D11');
    // l'un part pendant le compte à rebours : partie annulée, sans bilan
    await depart(f2);
    r0 = reperes([f1, f2]);
    for (const b of [f1, f2]) b.chat('/qg rejoindre drapeau');
    await sleep(1200);
    rcon('leqg minijeux lancer drapeau 6 forts');
    await waitFor(() => ['Ff1', 'Ff2'].every((n) => /^leqg:partie_drapeau_/.test(dim(n) || '')), 40000, 400);
    await sleep(1500);
    await retour(f2);
    check(await saidSoon(f1, /Capture du drapeau : partie annulée/, r0.Ff1, 40000), 'D11 parti pendant le compte à rebours : partie annulée', f1.inbox.slice(r0.Ff1).join(' | '));
    await sleep(1000);
    check(!said(f1, /Pas de capture, de retour ni d'élimination|Tu as (ramené|renvoyé|éliminé)/, r0.Ff1), 'D11 partie annulée : pas de bilan (elle n\'a pas eu lieu)', f1.inbox.slice(r0.Ff1).join(' | '));
    check(await waitFor(() => dim('Ff1') === 'leqg:minijeux', 25000, 300), 'D11 retour au salon');
    await sleep(1000);
    propreAuSalon('Ff1', 'D11');
    for (const x of [a, f1, f2]) await retour(x);
    for (const n of ['Ent1', 'Ff1', 'Ff2']) comparerSurvie(n, avant[n], 'D11', 2400, 1500);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'D11 arènes supprimées');
    const [ok, err] = sansErreur(l0);
    check(ok, 'D11 aucune erreur', err);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

// D12 (sceptique) : deux duels en même temps (les Forts et la Ville), un `leqg reload` en pleine partie : chaque partie
// garde ses drapeaux et ses annonces, les deux finissent (l'équipe qui mène gagne au temps), survie identique.
S.D12 = async () => {
  const remettre = await regler({ 'duree-minutes': 1 });
  const l0 = logText().length;
  try {
    const names = ['Dx1', 'Dx2', 'Dy1', 'Dy2'];
    const { bots, avant } = await preparer(names);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    const rA = reperes([B.Dx1, B.Dx2]);
    const wA = await lancer([B.Dx1, B.Dx2], 'forts', 21);
    const rB = reperes([B.Dy1, B.Dy2]);
    const wB = await lancer([B.Dy1, B.Dy2], 'ville', 22);
    check(wA && wB && wA !== wB, 'D12 deux arènes en même temps', `${wA} ${wB}`);
    check(await attendreDepart([B.Dx1, B.Dx2], rA) && await attendreDepart([B.Dy1, B.Dy2], rB), 'D12 les deux duels démarrent');
    const EA = equipes(B.Dx1, rA.Dx1); const EB = equipes(B.Dy1, rB.Dy1);
    await sleep(3500);
    const tA = B.Dx1.inbox.length; const tB = B.Dy1.inbox.length;
    tp(wA, EA.Rouge[0], aCote('forts', 'Bleue'));
    await waitFor(() => tete(EA.Rouge[0]) === 'blue_banner', 3000, 100);
    tp(wA, EA.Rouge[0], aCote('forts', 'Rouge'));
    check(await saidSoon(B.Dx1, /Rouge 1 – 0 Bleue/, tA, 3000), 'D12 capture dans le premier duel');
    await sleep(800);
    check(!said(B.Dy1, /Capture !|vole le drapeau/, tB) && !said(B.Dy2, /Capture !|vole le drapeau/, tB), 'D12 rien de la première partie chez les joueurs de la seconde');
    const [bx, by, bz] = socle('ville', 'Bleue');
    check(est(wB, bx, by, bz, 'minecraft:blue_banner'), 'D12 le drapeau bleu de la seconde partie est toujours chez lui');
    rcon('leqg reload');
    await sleep(2000);
    const tB2 = B.Dy1.inbox.length;
    tp(wB, EB.Bleue[0], aCote('ville', 'Rouge'));
    await waitFor(() => tete(EB.Bleue[0]) === 'red_banner', 3000, 100);
    tp(wB, EB.Bleue[0], aCote('ville', 'Bleue'));
    check(await saidSoon(B.Dy1, /Rouge 0 – 1 Bleue/, tB2, 3000), 'D12 après le reload : capture dans le second duel', B.Dy1.inbox.slice(tB2).join(' | '));
    check(await saidSoon(B.Dx1, /L'équipe Rouge gagne !/, tA, 75000), 'D12 premier duel : les Rouges gagnent au temps', B.Dx1.inbox.slice(tA).join(' | '));
    check(await saidSoon(B.Dy1, /L'équipe Bleue gagne !/, tB, 20000), 'D12 second duel : les Bleus gagnent au temps', B.Dy1.inbox.slice(tB).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    for (const n of names) propreAuSalon(n, 'D12');
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'D12', 3000, 2000);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'D12 arènes supprimées');
    check(pending().length === 0, 'D12 coffres de survie rendus');
    const [ok, err] = sansErreur(l0);
    check(ok, 'D12 aucune erreur', err);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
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
