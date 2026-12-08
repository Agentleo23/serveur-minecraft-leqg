// Banc de la Défense du QG (2.14.0), sur la fondation des mini-jeux (voir minijeux-banc.js et drapeau-banc.js) :
//   F1 partie complète à quatre bots sur « Le QG assiégé » (2 vagues courtes) : annonces, équipement, pièces, vagues
//      et monstres conduits (ils arrachent les planches, sans brûler ni casser de bloc, sans butin), on recloue
//      accroupi et on gagne des pièces, on tue, boutique (émeraude) et achat, porte payée, à terre (lenteur, lueur,
//      immunité) puis relevé par un copain accroupi, victoire : titre, meilleurs, bilan, barre de fin, salon propre,
//      revanche, arène supprimée, stats mj.defense.*, survie identique, aucune tombe, aucune erreur
//   F2 défaite : tout le monde à terre (« Plus personne n'est debout »), hors jeu en spectateur, aucune victoire
//   F3 défaite : le cœur du QG détruit par les monstres
//   F4 mode record (vagues: 0) : « Record : … », compteur record
//   F5 six bots : une déconnexion en pleine vague (survie intacte à la reconnexion), /survie à chaque étape
//      (compte à rebours, préparation, vague, à terre, hors jeu, résultats), forfait du dernier
//   F6 kill -9 après save-all pendant une vague : arène supprimée, survie rendue à la connexion, aucun monstre
//   F7 huit bots sur les trois cartes : chacun à sa place, monstres qui sortent, arrêt par l'admin
//   F8 deux parties en même temps et un `leqg reload` en pleine vague
//   F9 beaucoup de monstres (monstres-en-meme-temps: 80, difficile) : TPS tenu, aucun monstre hors de l'arène
//   F10 seul : vague douce, une seule entrée, relevé tout seul une fois par vague, la 2e chute perd
//   F11 sceptique : « Il te manque 1 pièce », ravitaillement pas repris entre deux fins de vague, « Tout le monde est
//      prêt » quand le dernier pas prêt part, reclouer tout contre la barricade, achat des barricades jamais sur
//      quelqu'un dans le trou, monstres coincés retirés sans erreur, Brute et Roi Squelette accordés, stats d'un parti
// Usage : node defense-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <F1 F2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de F6).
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
const OUT = path.join(DIR, 'banc-defense');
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
/** Lance une partie de Défense du QG sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre defense');
  await sleep(1200);
  rcon(`leqg minijeux lancer defense ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_defense_/.test(dim(n) || '')), 40000, 400);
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
/** Les compteurs mj.defense.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1, autres = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.defense\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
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

/** Change des réglages de jeux.defense (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  defense:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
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
function comparerSurvie (n, avant, label, marge = 3000, margeNbt = 3000) {
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  // last_hurt_by_mob : le dernier monstre qui l'a frappé, oublié tout seul par le jeu au bout de 5 s (aucune API pour
  // l'effacer) ; son compteur ticks_since_last_hurt_by_mob avance avec le temps
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), ['last_hurt_by_mob', 'ticks_since_last_hurt_by_mob'], margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  check(!/data: 1b/.test(rcon(`data get entity ${n} Glowing`)), `${label} ${n} : ne brille pas en survie`);
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} : pas de vol permis en survie`, infos(n));
}
/** Les objets de la Défense du QG (dans l'inventaire ou portés) : rien de tout ça au salon. */
const JEU = /_sword|_axe|"minecraft:bow"|"minecraft:arrow"|_helmet|_chestplate|_leggings|_boots|emerald|lime_dye|"minecraft:clock"|golden_apple|splash_potion|"minecraft:potion"/;
/** Au salon après une partie : plus rien du jeu sur le joueur. */
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'slowness') && !aEffet(n, 'weakness') && !aEffet(n, 'regeneration'), `${label} ${n} au salon : plus d'effet du jeu`, effets(n));
  check(!/data: 1b/.test(rcon(`data get entity ${n} Glowing`)), `${label} ${n} au salon : ne brille plus`);
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(!JEU.test(rcon(`data get entity ${n} Inventory`) + rcon(`data get entity ${n} equipment`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole du salon, plus d'objet du jeu`, rcon(`data get entity ${n} equipment`));
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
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
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/Défense du QG : |\[defense\]|Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|Défense du QG : |\[defense\]).*/g) || []).slice(0, 3).join(' | ')]; };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
async function attendreDepart (bots, since, ms = 40000) {
  return waitFor(() => bots.every((b) => said(b, /Défense du QG : carte/, since[b.username] || 0)), ms, 200);
}
const TAG = 'leqg_defense_monstre';
const nb = (w, sel) => { const m = rcon(`execute in ${w} positioned 0 64 0 if entity ${sel}`).match(/count: (\d+)/i); return m ? Number(m[1]) : 0; };
/** Les monstres de la Défense dans ce monde (distance=0.. : seulement ce monde). */
const monstres = (w, extra = '') => nb(w, `@e[tag=${TAG},distance=0..${extra}]`);
const tp = (w, n, [x, y, z], yaw = 0) => rcon(`execute in ${w} run tp ${n} ${x} ${y} ${z} ${yaw} 0`);
const vie = (n) => Number((rcon(`data get entity ${n} Health`).match(/: ([\d.]+)f/) || [])[1]);
const brille = (n) => /data: 1b/.test(rcon(`data get entity ${n} Glowing`));
/** Les planches d'une barricade du QG (de bas en haut) : Porte du Nord (z = -9) et Fenêtre de l'Ouest (x = -9). */
const PLANCHES = {
  nord: [65, 66, 67].flatMap((y) => [-1, 0].map((x) => [x, y, -9])),
  ouest: [65, 66, 67].flatMap((y) => [-2, -1].map((z) => [-9, y, z])),
  // la Réserve (ouverte en F1) : depuis les retouches, une seule entrée tirée au sort à la vague 1, deux à la vague 2
  reserveOuest: [65, 66, 67].flatMap((y) => [9, 10].map((z) => [-21, y, z])),
  reserveSud: [65, 66, 67].flatMap((y) => [-16, -15].map((x) => [x, y, 15]))
};
/** Le côté de la barricade : pour reclouer, on se met dedans en face (position, regard). */
const DEDANS = { nord: [[0.5, 65, -6.5], 180], ouest: [[-6.5, 65, -0.5], 90], reserveOuest: [[-18.5, 65, 10], 90], reserveSud: [[-15, 65, 12.5], 0] };
const entameeF1 = (w) => Object.keys(PLANCHES).find((c) => planches(w, c) < 6);
const planches = (w, b) => PLANCHES[b].filter(([x, y, z]) => !air(w, x, y, z)).length;
/** Les monstres à moins de r blocs de ce point. */
const autour = (w, [x, y, z], r) => nb(w, `@e[tag=${TAG},x=${x},y=${y},z=${z},distance=..${r}]`);
/** Le temps moyen d'un tick sur les 5 dernières secondes (ms ; 50 = limite des 20 TPS). */
const mspt = () => { const m = rcon('mspt').match(/([\d.]+)\/[\d.]+\/[\d.]+,/); return m ? Number(m[1]) : -1; };
const tps = () => { const m = rcon('tps').match(/([\d.]+),\s*([\d.]+),\s*([\d.]+)/); return m ? Number(m[1].replace(/[^\d.]/g, '')) : -1; };

const S = {};

S.D0 = async () => {
  const remettre = await regler({ vagues: 2, 'preparation-secondes': 5, 'repit-secondes': 5 });
  try {
    const { bots } = await preparer(['Fu1', 'Fu2']);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'qg', 3);
    console.log('monde', w, await attendreDepart(bots, r0));
    proteger(['Fu1', 'Fu2']);
    for (let i = 0; i < 25; i++) {
      await sleep(2000);
      console.log(i * 2, 'monstres', monstres(w), 'nord', planches(w, 'nord'), 'ouest', planches(w, 'ouest'), 'vie', vie('Fu1'), vie('Fu2'), 'barres', titresBarres(bots[0]).join(' / '));
      if (i > 8) console.log(tuer(w).trim());
    }
    console.log(bots[0].inbox.slice(r0.Fu1).join('\n'));
    rcon('leqg minijeux arreter tout');
    await sleep(3000);
    for (const x of bots) await retour(x);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

const tuer = (w, extra = '') => rcon(`execute in ${w} positioned 0 64 0 run kill @e[tag=${TAG},distance=0..${extra}]`);
/** Tue les monstres de la vague jusqu'à « Vague n repoussée ! » (rend vrai si la vague est repoussée). */
async function viderVague (w, bot, n, since, ms = 60000) {
  const re = new RegExp(`Vague ${n} repoussée|Le QG a tenu`);
  const fin = Date.now() + ms;
  while (Date.now() < fin) {
    if (said(bot, re, since)) return true;
    tuer(w);
    await sleep(700);
  }
  return said(bot, re, since);
}
/** Un joueur tue ce monstre (le plus proche de ce point) : un vrai coup d'un joueur, compté par le jeu. */
const abattre = (w, n, [x, y, z]) => rcon(`execute in ${w} positioned ${x} ${y} ${z} run damage @e[tag=${TAG},sort=nearest,limit=1] 500 minecraft:player_attack by ${n}`);
const aTerre = (n) => rcon(`damage ${n} 200 minecraft:generic_kill`);
/** Les bots ne se battent pas : on les protège (résistance V) tant qu'on ne veut pas les voir tomber. */
const proteger = (names) => { for (const n of names) rcon(`effect give ${n} minecraft:resistance infinite 4 true`); };
const HALL = { nord: [0.5, 65, -6.5], ouest: [-6.5, 65, -0.5], sud: [0.5, 65, 6.5], centre: [3.5, 65, 3.5] };
async function cliquer (bot, slot) {
  bot.setQuickBarSlot(slot);
  await bot.look(bot.entity.yaw, Math.PI / 2, true); // vers le ciel : pas de porte ni de barricade visée
  await sleep(250);
  bot.activateItem();
  await sleep(150);
  bot.deactivateItem();
  await sleep(500);
}
async function ouvrirBoutique (bot) {
  const n = bot.fenetres.length;
  await cliquer(bot, 8);
  await waitFor(() => bot.fenetres.length > n, 3000, 100);
  return bot.fenetres.length > n ? bot.fenetres[bot.fenetres.length - 1] : null;
}
async function acheter (bot, slot) {
  const f = await ouvrirBoutique(bot);
  if (!f) return false;
  await sleep(400);
  try { await bot.clickWindow(slot, 0, 0); } catch (e) { /* rien */ }
  await sleep(600);
  try { bot.closeWindow(bot.currentWindow || f); } catch (e) { /* rien */ }
  await sleep(300);
  return true;
}

S.F1 = async () => {
  const remettre = await regler({ vagues: 2, 'preparation-secondes': 60, 'repit-secondes': 8, 'pieces-au-depart': 600, 'a-terre-secondes': 20 });
  const l0 = logText().length;
  try {
    const names = ['Df1', 'Df2', 'Df3', 'Df4'];
    const { bots, avant } = await preparer(names, ['Df1']);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), 'F1 quatre joueurs au salon');
    const r0 = reperes(bots);
    const w = await lancer(bots, 'qg', 41);
    check(/^leqg:partie_defense_\d+$/.test(w || ''), 'F1 arène de la Défense créée', w);
    check(await attendreDepart(bots, r0), 'F1 départ : « carte Le QG assiégé »', bots[0].inbox.slice(r0.Df1).join(' | '));
    const a = B.Df1;
    check(said(a, /2 vagues à repousser/, r0.Df1), 'F1 « 2 vagues à repousser »');
    check(said(a, /Accroupis-toi près d'une barricade pour la reclouer/, r0.Df1), 'F1 règle des barricades annoncée (une ligne)');
    check(said(a, /relève les copains à terre \(accroupi à côté\)/, r0.Df1), 'F1 règle du relevé annoncée (même ligne)');
    check(await waitFor(() => a.titres.some((t) => /Recloue les planches/.test(t)) && a.titres.some((t) => /Émeraude : la boutique/.test(t)), 15000, 300), 'F1 trois titres courts pendant la préparation', a.titres.slice(-6).join(' | '));
    await sleep(1000);
    proteger(names);
    check(names.every((n) => { const p = pos(n); return Math.abs(p.x) < 8 && Math.abs(p.z) < 8; }), 'F1 chacun dans le hall du QG', names.map((n) => `${n}:${pos(n).x.toFixed(0)},${pos(n).z.toFixed(0)}`).join(' '));
    check(slotId('Df1', 0) === 'stone_sword' && slotId('Df1', 8) === 'emerald' && slotId('Df1', 7) === 'clock' && porte('Df1', 'chest') === 'leather_chestplate',
      'F1 équipement : épée en pierre, plastron en cuir, émeraude de la boutique, horloge « prêt »', `${slotId('Df1', 0)} ${slotId('Df1', 1)} ${slotId('Df1', 2)} ${porte('Df1', 'chest')} ${slotId('Df1', 7)} ${slotId('Df1', 8)}`);
    check(mode('Df1') === 0, 'F1 en survie');
    check(await waitFor(() => titresBarres(a).some((t) => /Vague 1 dans/.test(t)), 3000, 200), 'F1 barre : « Vague 1 dans … »', titresBarres(a).join(' | '));
    // le marchand et le cœur
    check(nb(w, '@e[type=minecraft:villager,distance=0..]') === 1, 'F1 le marchand du QG est là');
    check(est(w, 0, 65, 0, 'minecraft:beacon'), 'F1 le cœur du QG (balise) au milieu du hall');
    // sortir du QG : refusé
    const tx = a.actionBars.length;
    tp(w, 'Df2', [0.5, 65, -20.5]);
    await sleep(1200);
    check(Math.abs(pos('Df2').z) < 9, 'F1 dehors : ramené dans le QG', JSON.stringify(pos('Df2')));
    check(barre(B.Df2, /Reste dans le QG/, 0), 'F1 « Reste dans le QG : les monstres sont dehors ! »', B.Df2.actionBars.slice(-3).join(' | '));
    void tx;
    // la boutique : une pomme dorée (100 pièces)
    const ta = a.actionBars.length;
    check(await acheter(a, 19), 'F1 la boutique s\'ouvre (émeraude)');
    check(await barreSoon(a, /Acheté : Pomme dorée/, ta, 3000), 'F1 achat : « Acheté : Pomme dorée (-100 pièces) »', a.actionBars.slice(ta).join(' | '));
    check(hasItem('Df1', 'minecraft:golden_apple'), 'F1 la pomme dorée dans l\'inventaire');
    // une porte payée : la Réserve (500 pièces), puis plus assez pour une autre
    tp(w, 'Df1', [-7.5, 65, 6.5], 90);
    await sleep(1000);
    const t3 = a.inbox.length;
    try { await a.activateBlock(a.blockAt(new Vec3(-9, 66, 6))); } catch (e) { /* rien */ }
    check(await saidSoon(a, /Df1 ouvre la Réserve !/, t3, 3000), 'F1 « Df1 ouvre la Réserve ! »', a.inbox.slice(t3).join(' | ') + ' / ' + a.actionBars.slice(-2).join(' | '));
    check(await waitFor(() => air(w, -9, 66, 6) && air(w, -9, 65, 5), 3000, 200), 'F1 la porte de la Réserve s\'efface');
    // la Réserve : la caisse du ravitaillement (une fois par vague), les planches reclouées deux fois plus vite
    tp(w, 'Df1', [-17.5, 65, 5.5], 90);
    await sleep(900);
    const tr = a.actionBars.length;
    try { await a.activateBlock(a.blockAt(new Vec3(-19, 65, 5))); } catch (e) { /* rien */ }
    check(await barreSoon(a, /Ravitaillement : une pomme dorée et une potion de soin/, tr, 3000), 'F1 Réserve : « Ravitaillement : une pomme dorée et une potion de soin »', a.actionBars.slice(tr).join(' | '));
    check(hasItem('Df1', 'minecraft:splash_potion'), 'F1 Réserve : la potion de soin dans l\'inventaire');
    const tr2 = a.actionBars.length;
    await sleep(500);
    try { await a.activateBlock(a.blockAt(new Vec3(-19, 65, 5))); } catch (e) { /* rien */ }
    check(await barreSoon(a, /Déjà pris/, tr2, 3000), 'F1 Réserve : une seule fois par vague (« Déjà pris »)', a.actionBars.slice(tr2).join(' | '));
    tp(w, 'Df1', [6.5, 65, -1.5], -90);
    await sleep(2200); // les avis d'un même joueur sont espacés de 2 s (« Déjà pris » vient d'être montré)
    const tb = a.actionBars.length;
    try { await a.activateBlock(a.blockAt(new Vec3(9, 66, 0))); } catch (e) { /* rien */ }
    check(await barreSoon(a, /Il te manque/, tb, 3000), 'F1 porte trop chère : « Il te manque … pièces »', a.actionBars.slice(tb).join(' | '));
    check(!air(w, 9, 66, 0), 'F1 la porte de l\'Armurerie reste fermée');
    // tout le monde prêt : la vague arrive tout de suite
    const tp0 = a.inbox.length;
    for (const x of bots) await cliquer(x, 7);
    check(await saidSoon(a, /Tout le monde est prêt/, tp0, 3000), 'F1 « Tout le monde est prêt : la vague arrive ! »', a.inbox.slice(tp0).join(' | '));
    check(await saidSoon(a, /Vague 1 : \d+ monstres arrivent/, tp0, 8000), 'F1 « Vague 1 : N monstres arrivent. »', a.inbox.slice(tp0).join(' | '));
    check(a.titres.slice(-8).some((t) => /Vague 1/.test(t)), 'F1 titre « Vague 1 »', a.titres.slice(-4).join(' | '));
    check(!hasItem('Df1', 'minecraft:clock') && !hasItem('Df1', 'minecraft:lime_dye'), 'F1 en vague : plus d\'objet « prêt »');
    // les joueurs au sud du hall, loin des fenêtres : les monstres arrachent les planches
    for (const [i, n] of names.entries()) tp(w, n, [-1.5 + i, 65, 6.5], 180);
    check(await waitFor(() => monstres(w) > 0, 8000, 300), 'F1 des monstres apparaissent', String(monstres(w)));
    check(await waitFor(() => entameeF1(w) !== undefined, 60000, 300), 'F1 les monstres arrachent des planches', Object.keys(PLANCHES).map((c) => `${c} ${planches(w, c)}`).join(' '));
    const cote = entameeF1(w) || 'nord';
    // on recloue accroupi
    const t4 = B.Df2.actionBars.length;
    tp(w, 'Df2', DEDANS[cote][0], DEDANS[cote][1]);
    B.Df2.setControlState('sneak', true);
    check(await barreSoon(B.Df2, /planche reclouée/, t4, 8000), 'F1 accroupi près de la barricade : « +N pièces (planche reclouée …) »', B.Df2.actionBars.slice(t4).join(' | '));
    B.Df2.setControlState('sneak', false);
    // on abat un monstre (un vrai coup d'un joueur)
    await waitFor(() => monstres(w) > 0, 10000, 300);
    const t5 = B.Df3.actionBars.length;
    abattre(w, 'Df3', [0, 65, 0]);
    check(await barreSoon(B.Df3, /\+\d+ pièces .*(Zombie|Squelette|Araignée|Creeper)/, t5, 3000), 'F1 monstre abattu : « +N pièces (Zombie …) »', B.Df3.actionBars.slice(t5).join(' | '));
    // aucun butin, aucune expérience au sol
    await sleep(500);
    check(nb(w, '@e[type=minecraft:item,distance=0..]') === 0 && nb(w, '@e[type=minecraft:experience_orb,distance=0..]') === 0, 'F1 pas de butin ni d\'expérience au sol');
    check(nb(w, `@e[tag=${TAG},nbt={Fire:1s},distance=0..]`) === 0, 'F1 aucun monstre ne brûle');
    // à terre, puis relevé par un copain accroupi
    tuer(w);
    const t6 = a.inbox.length;
    tp(w, 'Df4', HALL.centre);
    await sleep(500);
    aTerre('Df4');
    check(await saidSoon(a, /Df4 est à terre ! Relevez-le/, t6, 3000), 'F1 « Df4 est à terre ! Relevez-le »', a.inbox.slice(t6).join(' | '));
    check(aEffet('Df4', 'slowness') && brille('Df4') && dim('Df4') === w && mode('Df4') === 0, 'F1 à terre : lent, il brille, reste dans l\'arène en survie', effets('Df4'));
    rcon('effect clear Df4 minecraft:resistance');
    const v4 = vie('Df4');
    rcon('damage Df4 5 minecraft:mob_attack');
    await sleep(400);
    check(vie('Df4') >= v4, 'F1 à terre : on ne peut plus le blesser', `${v4} → ${vie('Df4')}`);
    const t7 = B.Df1.actionBars.length;
    const p4 = pos('Df4');
    tp(w, 'Df1', [p4.x + 1, p4.y, p4.z]);
    B.Df1.setControlState('sneak', true);
    check(await barreSoon(B.Df1, /tu as relevé Df4/, t7, 9000), 'F1 relevé par Df1 accroupi : « +N pièces (tu as relevé Df4) »', B.Df1.actionBars.slice(t7).join(' | '));
    B.Df1.setControlState('sneak', false);
    await sleep(300);
    check(!aEffet('Df4', 'slowness') && !brille('Df4') && vie('Df4') >= 6, 'F1 relevé : plus lent, ne brille plus, de la vie', `${effets('Df4')} ${vie('Df4')}`);
    proteger(['Df4']);
    // fin de la vague 1
    const t8 = a.inbox.length;
    check(await viderVague(w, a, 1, t8 - 30), 'F1 « Vague 1 repoussée ! »', a.inbox.slice(t8).join(' | '));
    check(said(a, /Chacun gagne \d+ pièces/, t8 - 30) || a.inbox.slice(t8 - 30).some((m) => /repoussée/.test(m)), 'F1 prime de fin de vague');
    check(await waitFor(() => hasItem('Df1', 'minecraft:clock'), 4000, 200), 'F1 au répit : l\'horloge « prêt » revient');
    // vague 2 (la dernière) puis victoire
    const t9 = a.inbox.length;
    check(await saidSoon(a, /Vague 2 : \d+ monstres arrivent/, t9, 20000), 'F1 « Vague 2 » arrive après le répit');
    check(a.titres.slice(-10).some((t) => /Dernière vague/.test(t)), 'F1 titre « Dernière vague ! »', a.titres.slice(-5).join(' | '));
    const barresVues = new Set();
    const releve = setInterval(() => { for (const t of titresBarres(a)) barresVues.add(t); }, 200);
    await viderVague(w, a, 2, t9, 60000);
    clearInterval(releve);
    check([...barresVues].some((t) => /Le QG a tenu/.test(t) && /Le QG assiégé : 2 vagues repoussées/.test(t)), 'F1 fête : la barre « Le QG a tenu ! · Le QG assiégé : 2 vagues repoussées »', [...barresVues].slice(-4).join(' | '));
    check(a.titres.slice(-12).some((t) => /Le QG assiégé : 2 vagues repoussées/.test(t)), 'F1 fête : sous-titre « Le QG assiégé : 2 vagues repoussées »', a.titres.slice(-6).join(' | '));
    check(await saidSoon(a, /Le QG a tenu/, t9, 18000), 'F1 victoire : « Le QG a tenu … »', a.inbox.slice(t9).join(' | '));
    check(said(a, /Les meilleurs de la partie/, t9), 'F1 « Les meilleurs de la partie »');
    check(said(a, /Meilleur (chasseur|menuisier|secouriste)/, t9), 'F1 meilleur chasseur / menuisier / secouriste', a.inbox.slice(t9).join(' | '));
    check(said(B.Df2, /Tu as .*recloué \d+ planche/, t9) || said(B.Df2, /recloué/, t9), 'F1 bilan de Df2 : planches reclouées', B.Df2.inbox.slice(-6).join(' | '));
    check(said(B.Df1, /relevé 1 copain/, t9), 'F1 bilan de Df1 : « relevé 1 copain »', B.Df1.inbox.slice(-6).join(' | '));
    check(a.titres.slice(-10).some((t) => /Le QG a tenu/.test(t)), 'F1 titre de fin « Le QG a tenu ! »', a.titres.slice(-5).join(' | '));
    check(await waitFor(() => monstres(w) === 0, 5000, 200), 'F1 plus aucun monstre après la fin');
    check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500), 'F1 retour au salon');
    await sleep(1500);
    for (const n of names) propreAuSalon(n, 'F1');
    check(await saidSoon(a, /On recommence \?/, t9, 6000), 'F1 revanche proposée ([Rejouer], 2 s après le retour)');
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'F1 arène supprimée');
    // stats
    const s1 = {};
    for (const n of names) s1[n] = await compteurs(uu[n], 'mj.defense.parties', (s0[n]['mj.defense.parties'] || 0) + 1, [['mj.defense.vagues', (s0[n]['mj.defense.vagues'] || 0) + 2]]);
    check(names.every((n) => dl(s0[n], s1[n], 'mj.defense.parties') === 1 && dl(s0[n], s1[n], 'mj.defense.victoires') === 1 && dl(s0[n], s1[n], 'mj.defense.vagues') === 2), 'F1 stats : parties +1, victoires +1, vagues +2', JSON.stringify(s1.Df1));
    check(dl(s0.Df3, s1.Df3, 'mj.defense.monstres') >= 1, 'F1 stats : monstres abattus de Df3', JSON.stringify(s1.Df3));
    check(dl(s0.Df2, s1.Df2, 'mj.defense.planches') >= 1, 'F1 stats : planches reclouées de Df2', JSON.stringify(s1.Df2));
    check(dl(s0.Df1, s1.Df1, 'mj.defense.releves') === 1, 'F1 stats : un relevé pour Df1', JSON.stringify(s1.Df1));
    check((s1.Df1['mj.defense.record'] || 0) >= 2, 'F1 stats : record ≥ 2 vagues', JSON.stringify(s1.Df1));
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'F1', 6000, 6000);
    check(pending().length === 0, 'F1 coffres de survie rendus');
    check(!/GravesX|grave created/i.test(logDepuis(l0).split('\n').filter((l) => /Df\d/.test(l)).join('\n')), 'F1 aucune tombe');
    const [ok, err] = sansErreur(l0);
    check(ok, 'F1 aucune erreur', err);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

/** Une partie courte, avec ses joueurs au salon et leur survie notée. */
async function partie (tag, names, carte, reglages, graine = 7) {
  const remettre = await regler({ 'preparation-secondes': 5, 'repit-secondes': 5, ...reglages });
  const { bots, avant } = await preparer(names);
  const B = Object.fromEntries(bots.map((b) => [b.username, b]));
  for (const x of bots) await depart(x);
  const r0 = reperes(bots);
  const w = await lancer(bots, carte, graine);
  check(await attendreDepart(bots, r0), `${tag} départ (${carte})`, bots[0].inbox.slice(r0[names[0]]).join(' | '));
  await sleep(800);
  proteger(names);
  return { remettre, bots, B, avant, r0, w };
}
async function finPropre (tag, names, bots, avant, l0, marge = 6000) {
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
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

// F2 : à terre trop longtemps → hors jeu (spectateur) jusqu'à la fin de la vague, puis de retour avec ses affaires ;
// tout le monde à terre → « Plus personne n'est debout », défaite, aucune victoire comptée
S.F2 = async () => {
  const l0 = logText().length;
  const names = ['Pe1', 'Pe2'];
  const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
  const { remettre, bots, B, avant, w } = await partie('F2', names, 'village', { vagues: 3, 'a-terre-secondes': 5 });
  try {
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uuidOf(n));
    void uu;
    const a = B.Pe1;
    check(await saidSoon(a, /Vague 1 : \d+ monstres arrivent/, 0, 15000), 'F2 vague 1');
    const t1 = a.inbox.length;
    aTerre('Pe2');
    check(await saidSoon(a, /Pe2 est à terre/, t1, 3000), 'F2 Pe2 à terre');
    check(await waitFor(() => mode('Pe2') === 3, 9000, 300), 'F2 personne ne le relève : hors jeu (spectateur) au bout de 5 s', String(mode('Pe2')));
    check(await waitFor(() => B.Pe2.titres.slice(-6).some((t) => /Hors jeu/.test(t)), 3000, 200), 'F2 titre « Hors jeu »', B.Pe2.titres.slice(-3).join(' | '));
    check(!said(a, /Plus personne/, t1), 'F2 un joueur encore debout : la partie continue');
    const t2 = a.inbox.length;
    check(await viderVague(w, a, 1, t2), 'F2 vague 1 repoussée');
    check(await waitFor(() => mode('Pe2') === 0, 5000, 300), 'F2 fin de vague : Pe2 de retour en survie dans l\'arène');
    check(B.Pe2.titres.slice(-8).some((t) => /De retour/.test(t)), 'F2 titre « De retour ! »', B.Pe2.titres.slice(-4).join(' | '));
    check(slotId('Pe2', 0) === 'stone_sword' && slotId('Pe2', 8) === 'emerald' && porte('Pe2', 'chest') === 'leather_chestplate', 'F2 il retrouve ses affaires (épée, émeraude, armure)', `${slotId('Pe2', 0)} ${slotId('Pe2', 8)} ${porte('Pe2', 'chest')}`);
    check(!aEffet('Pe2', 'slowness') && !brille('Pe2'), 'F2 de retour : plus lent ni brillant', effets('Pe2'));
    proteger(names);
    const t3 = a.inbox.length;
    check(await saidSoon(a, /Vague 2 : \d+ monstres arrivent/, t3, 15000), 'F2 vague 2');
    aTerre('Pe1');
    await sleep(300);
    aTerre('Pe2');
    check(await saidSoon(a, /Plus personne n'est debout : le QG est tombé à la vague 2/, t3, 4000), 'F2 « Plus personne n\'est debout : le QG est tombé à la vague 2. »', a.inbox.slice(t3).join(' | '));
    check(await saidSoon(a, /Défense du QG : Le QG est tombé à la vague 2/, t3, 4000), 'F2 résultat : « Le QG est tombé à la vague 2 »');
    check(a.titres.slice(-8).some((t) => /Le QG est tombé/.test(t)), 'F2 titre « Le QG est tombé… »');
    check(await waitFor(() => monstres(w) === 0, 4000, 200), 'F2 les monstres disparaissent à la fin');
    const s1 = {};
    for (const n of names) s1[n] = await compteurs(uuidOf(n), 'mj.defense.parties', (s0[n]['mj.defense.parties'] || 0) + 1);
    check(names.every((n) => dl(s0[n], s1[n], 'mj.defense.parties') === 1 && !dl(s0[n], s1[n], 'mj.defense.victoires') && dl(s0[n], s1[n], 'mj.defense.vagues') === 1),
      'F2 stats : une partie, pas de victoire, une vague tenue', JSON.stringify(s1.Pe1));
    await finPropre('F2', names, bots, avant, l0);
  } finally { await remettre(); }
};

// F3 : le cœur du QG détruit (joueurs en mode aventure : les monstres ne s'en prennent qu'au cœur), seul (1 joueur)
S.F3 = async () => {
  const l0 = logText().length;
  const names = ['Co1'];
  const { remettre, bots, B, avant, w } = await partie('F3', names, 'base', { vagues: 3, 'vie-du-coeur': 10 });
  try {
    const a = B.Co1;
    check(await saidSoon(a, /Vague 1 : \d+ monstres arrivent/, 0, 15000), 'F3 vague 1');
    rcon('gamemode adventure Co1');
    tp(w, 'Co1', [5.5, 65, 4.5]);
    check(await waitFor(() => autour(w, [0, 65, 0], 9) > 0, 90000, 500), 'F3 des monstres arrivent jusqu\'au cœur (barricades arrachées, chemin trouvé)', `${monstres(w)} monstres`);
    check(await waitFor(() => a.titres.some((t) => /Le cœur du QG est attaqué/.test(t)), 30000, 300), 'F3 titre « Le cœur du QG est attaqué ! »');
    check(await saidSoon(a, /Le cœur du QG est détruit ! Le QG tombe à la vague 1/, 0, 60000), 'F3 « Le cœur du QG est détruit ! »', a.inbox.slice(-4).join(' | '));
    check(air(w, 0, 65, 0) && !air(w, 0, 64, 0), 'F3 cœur détruit : la balise s\'éteint et disparaît, le sol reste');
    check(nb(w, '@e[type=minecraft:item,distance=0..]') === 0, 'F3 pas de butin au sol');
    await finPropre('F3', names, bots, avant, l0);
  } finally { await remettre(); }
};

// F4 : sans fin (record) : le mini-boss de la vague 5, la défaite donne « Record : 5 vagues tenues »
S.F4 = async () => {
  const l0 = logText().length;
  const names = ['Rc1', 'Rc2'];
  const { remettre, bots, B, avant, w } = await partie('F4', names, 'qg', { vagues: 0 });
  try {
    const a = B.Rc1;
    const s0 = await compteurs(uuidOf('Rc1'));
    check(said(a, /sans fin|record/i, 0), 'F4 départ : mode sans fin annoncé', a.inbox.slice(-5).join(' | '));
    for (let n = 1; n <= 4; n++) {
      const t = a.inbox.length;
      check(await saidSoon(a, new RegExp(`Vague ${n} : \\d+ monstres`), t - 3, 20000), `F4 vague ${n}`);
      check(await viderVague(w, a, n, t - 3, 90000), `F4 vague ${n} repoussée`);
    }
    const t5 = a.inbox.length;
    check(await saidSoon(a, /Vague 5 : \d+ monstres arrivent.*(Brute|Bourreau)/, t5, 20000), 'F4 vague 5 : un mini-boss annoncé', a.inbox.slice(t5).join(' | '));
    check(said(a, /(Brute|Bourreau) arrive par .+ dans 10 s/, t5), 'F4 annonce : « … arrive par … dans 10 s ! »', a.inbox.slice(t5).join(' | '));
    check(await saidSoon(a, /(Brute|Bourreau) sort de son antre par/, t5, 30000), 'F4 « … sort de son antre par … ! »', a.inbox.slice(t5).join(' | '));
    await sleep(300);
    const bp = rcon(`execute in ${w} positioned 0 64 0 run data get entity @e[tag=${TAG},distance=0..,type=!minecraft:zombie,type=!minecraft:skeleton,type=!minecraft:spider,type=!minecraft:creeper,type=!minecraft:husk,limit=1] Pos`).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
    check(bp && Math.hypot(Number(bp[1]), Number(bp[3])) > 20, 'F4 le boss sort de son antre, loin du cœur (pas dans le QG)', bp ? bp[0] : 'introuvable');
    check(await waitFor(() => titresBarres(a).some((t) => /(Brute|Bourreau)/.test(t)), 5000, 200), 'F4 barre de boss du mini-boss', titresBarres(a).join(' | '));
    const tb = a.inbox.length;
    rcon(`execute in ${w} positioned 0 64 0 as @e[tag=${TAG},distance=0..,type=!minecraft:zombie,type=!minecraft:skeleton,type=!minecraft:spider,type=!minecraft:creeper,type=!minecraft:husk] run damage @s 5000 minecraft:player_attack by Rc2`);
    check(await saidSoon(a, /Rc2 abat (la |le )?.*(Brute|Bourreau).* Chacun gagne \d+ pièces/, tb, 4000), 'F4 « Rc2 abat … ! Chacun gagne N pièces »', a.inbox.slice(tb).join(' | '));
    check(await viderVague(w, a, 5, t5, 90000), 'F4 vague 5 repoussée');
    const t6 = a.inbox.length;
    check(await saidSoon(a, /Vague 6 : \d+ monstres/, t6, 20000), 'F4 vague 6');
    aTerre('Rc1'); await sleep(300); aTerre('Rc2');
    check(await saidSoon(a, /Défense du QG : Record : 5 vagues tenues/, t6, 5000), 'F4 « Record : 5 vagues tenues »', a.inbox.slice(t6).join(' | '));
    const s1 = await compteurs(uuidOf('Rc1'), 'mj.defense.parties', (s0['mj.defense.parties'] || 0) + 1);
    check((s1['mj.defense.record'] || 0) >= 5 && dl(s0, s1, 'mj.defense.vagues') === 5, 'F4 stats : record ≥ 5, vagues +5', JSON.stringify(s1));
    const s2 = await compteurs(uuidOf('Rc2'), 'mj.defense.boss', 1);
    check((s2['mj.defense.boss'] || 0) >= 1, 'F4 stats : un boss pour Rc2', JSON.stringify(s2));
    await finPropre('F4', names, bots, avant, l0, 9000);
  } finally { await remettre(); }
};

// F5 : /survie à chaque étape (file, préparation, à terre, hors jeu, résultats) et une déconnexion en pleine vague
S.F5 = async () => {
  const remettre = await regler({ 'preparation-secondes': 10, 'repit-secondes': 5, vagues: 1, 'a-terre-secondes': 5 });
  const l0 = logText().length;
  try {
    const names = ['Sv1', 'Sv2', 'Sv3', 'Sv4', 'Sv5', 'Sv6'];
    const { bots, avant } = await preparer(names);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    // la file d'attente
    for (const x of bots) x.chat('/qg rejoindre defense');
    await sleep(1500);
    check(await retour(B.Sv1), 'F5 /survie dans la file d\'attente');
    comparerSurvie('Sv1', avant.Sv1, 'F5-file');
    const jeu = bots.slice(1);
    const r0 = reperes(jeu);
    rcon('leqg minijeux lancer defense 5 qg');
    await waitFor(() => jeu.every((b) => /^leqg:partie_defense_/.test(dim(b.username) || '')), 40000, 400);
    const w = dim('Sv2');
    check(await attendreDepart(jeu, r0), 'F5 départ à cinq');
    proteger(names.slice(1));
    const a = B.Sv2;
    // préparation
    const t1 = a.inbox.length;
    check(await retour(B.Sv3), 'F5 /survie pendant la préparation');
    check(await saidSoon(a, /Sv3 abandonne/, t1, 3000), 'F5 « Sv3 abandonne »', a.inbox.slice(t1).join(' | '));
    comparerSurvie('Sv3', avant.Sv3, 'F5-preparation');
    check(await saidSoon(a, /Vague 1 : \d+ monstres/, t1, 20000), 'F5 vague 1');
    check(await waitFor(() => monstres(w) > 0, 8000, 300), 'F5 des monstres');
    // déconnexion en pleine vague
    await quit(B.Sv4);
    const sv4 = await join('Sv4');
    check(dim('Sv4') === 'minecraft:overworld', 'F5 déconnexion en pleine vague : de retour en survie à la connexion', dim('Sv4'));
    comparerSurvie('Sv4', avant.Sv4, 'F5-deconnexion');
    // à terre puis /survie
    aTerre('Sv5');
    await waitFor(() => aEffet('Sv5', 'slowness'), 3000, 200);
    check(await retour(B.Sv5), 'F5 /survie à terre');
    comparerSurvie('Sv5', avant.Sv5, 'F5-a-terre');
    check(!aEffet('Sv5', 'slowness') && !aEffet('Sv5', 'weakness'), 'F5 en survie : plus aucun effet d\'à terre', effets('Sv5'));
    // hors jeu (spectateur) puis /survie
    aTerre('Sv6');
    check(await waitFor(() => mode('Sv6') === 3, 9000, 300), 'F5 Sv6 hors jeu (spectateur)');
    check(await retour(B.Sv6), 'F5 /survie hors jeu');
    comparerSurvie('Sv6', avant.Sv6, 'F5-hors-jeu');
    check(mode('Sv6') === 0, 'F5 en survie : mode survie', String(mode('Sv6')));
    // Sv2 finit seul : la partie continue, victoire
    const t2 = a.inbox.length;
    check(!said(a, /Plus personne|gagne : les autres/, t1), 'F5 un joueur restant : la partie continue');
    check(await viderVague(w, a, 1, t2 - 10, 90000), 'F5 Sv2 repousse la vague seul');
    check(await saidSoon(a, /Le QG a tenu/, t2, 18000), 'F5 victoire');
    // résultats : /survie
    await sleep(1500);
    check(dim('Sv2') === w, 'F5 Sv2 encore dans l\'arène aux résultats', dim('Sv2'));
    check(await retour(a), 'F5 /survie pendant les résultats');
    await sleep(1000);
    comparerSurvie('Sv2', avant.Sv2, 'F5-resultats');
    check(/barres=0/.test(infos('Sv2')), 'F5 en survie : aucune barre de boss du jeu', infos('Sv2'));
    await waitFor(() => arenaDirs().length === 0, 20000, 500);
    check(arenaDirs().length === 0, 'F5 arène supprimée');
    check(pending().length === 0, 'F5 coffres de survie rendus');
    const [ok, err] = sansErreur(l0);
    check(ok, 'F5 aucune erreur', err);
    for (const x of [B.Sv1, B.Sv2, B.Sv3, sv4, B.Sv5, B.Sv6]) await quit(x);
  } finally { await remettre(); }
};

// F6 : kill -9 après save-all en pleine vague
S.F6 = async () => {
  const remettre = await regler({ 'preparation-secondes': 5 });
  try {
    const names = ['Kd1', 'Kd2'];
    const { bots, avant } = await preparer(names, names);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'village', 21);
    check(await attendreDepart(bots, r0), 'F6 départ');
    proteger(names);
    check(await waitFor(() => monstres(w) >= 2, 20000, 300), 'F6 des monstres au moment du plantage', String(monstres(w)));
    rcon('save-all flush');
    await sleep(2500);
    const dirs = arenaDirs();
    kill9();
    check(dirs.length === 1, 'F6 arène sur le disque au moment du plantage', dirs.join(', '));
    start();
    check(arenaDirs().length === 0, 'F6 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
    const again = [];
    for (const n of names) again.push(await join(n));
    await sleep(1500);
    for (const n of names) {
      check(dim(n) === 'minecraft:overworld', `F6 ${n} en survie à la connexion`);
      comparerSurvie(n, avant[n], 'F6');
    }
    check(!/(zombie|skeleton|spider|creeper|husk)/.test(rcon(`execute in minecraft:overworld positioned ${pos('Kd1').x} ${pos('Kd1').y} ${pos('Kd1').z} run data get entity @e[type=!minecraft:player,distance=..30,limit=1] id`)), 'F6 aucun monstre de la Défense en survie');
    check(pending().length === 0, 'F6 coffres rendus, plus aucun en cours');
    for (const x of again) await quit(x);
  } finally { await remettre(); }
};

// F7 : huit joueurs sur les trois cartes : chacun dans la salle de départ, les monstres trouvent le chemin du cœur,
// aucun ne sort de l'arène ; arrêt par l'admin
S.F7 = async () => {
  const remettre = await regler({ 'preparation-secondes': 5 });
  const l0 = logText().length;
  try {
    const names = Array.from({ length: 8 }, (_, i) => `Huit${i + 1}`);
    const bots = [];
    for (const n of names) bots.push(await join(n));
    for (const n of names) await settle(n, 200);
    for (const x of bots) await depart(x, 12000);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), 'F7 huit joueurs au salon');
    for (const carte of ['qg', 'village', 'base']) {
      const r0 = reperes(bots);
      const w = await lancer(bots, carte, 9);
      check(/^leqg:partie_defense_/.test(w || '') && names.every((n) => dim(n) === w), `F7 ${carte} (8) : tous dans l'arène`, w);
      check(await attendreDepart(bots, r0), `F7 ${carte} : départ`);
      await sleep(800);
      proteger(names);
      check(names.every((n) => { const p = pos(n); return Math.abs(p.x) <= 9 && Math.abs(p.z) <= 9; }), `F7 ${carte} : chacun dans la salle du cœur`, names.map((n) => `${pos(n).x.toFixed(0)},${pos(n).z.toFixed(0)}`).join(' '));
      check(await waitFor(() => monstres(w) > 0, 20000, 300), `F7 ${carte} : des monstres`);
      check(await waitFor(() => autour(w, [0, 65, 0], 9) > 0, 90000, 500), `F7 ${carte} : des monstres entrent jusqu'au cœur`, `${monstres(w)} monstres`);
      check(monstres(w, ',x=-43,y=40,z=-43,dx=86,dy=60,dz=86') === monstres(w), `F7 ${carte} : aucun monstre hors de l'arène`);
      check(nb(w, `@e[tag=${TAG},distance=0..,y=0,dy=63]`) === 0, `F7 ${carte} : aucun monstre sous le sol`);
      const tz = reperes(bots);
      rcon('leqg minijeux arreter tout');
      check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500), `F7 ${carte} : arrêt par l'admin, retour au salon`);
      await sleep(2500);
      check(!bots.some((x) => said(x, /On recommence/, tz[x.username])), `F7 ${carte} : pas de revanche après un arrêt`);
      await waitFor(() => arenaDirs().length === 0, 15000, 500);
      check(arenaDirs().length === 0, `F7 ${carte} : arène supprimée`);
    }
    for (const n of names) propreAuSalon(n, 'F7');
    const [ok, err] = sansErreur(l0);
    check(ok, 'F7 aucune erreur', err);
    for (const x of bots) await retour(x);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

// F8 : deux parties en même temps (le QG et la Base) et un `leqg reload` en pleine vague
S.F8 = async () => {
  const remettre = await regler({ 'preparation-secondes': 5, 'repit-secondes': 5, vagues: 1 });
  const l0 = logText().length;
  try {
    const names = ['Dx1', 'Dx2', 'Dy1', 'Dy2'];
    const { bots, avant } = await preparer(names);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    const rA = reperes([B.Dx1, B.Dx2]);
    const wA = await lancer([B.Dx1, B.Dx2], 'qg', 21);
    const rB = reperes([B.Dy1, B.Dy2]);
    const wB = await lancer([B.Dy1, B.Dy2], 'base', 22);
    check(wA && wB && wA !== wB, 'F8 deux arènes en même temps', `${wA} ${wB}`);
    check(await attendreDepart([B.Dx1, B.Dx2], rA) && await attendreDepart([B.Dy1, B.Dy2], rB), 'F8 les deux parties démarrent');
    proteger(names);
    check(await waitFor(() => monstres(wA) > 0 && monstres(wB) > 0, 20000, 300), 'F8 des monstres dans les deux arènes');
    const tB = B.Dy1.inbox.length;
    aTerre('Dx1');
    await sleep(800);
    check(!said(B.Dy1, /Dx1/, tB), 'F8 rien de la première partie chez les joueurs de la seconde');
    rcon('leqg reload');
    await sleep(2000);
    check(await waitFor(() => monstres(wA) > 0 || said(B.Dx2, /repoussée/, rA.Dx2), 15000, 300), 'F8 après le reload : la première partie continue');
    const p = pos('Dx1');
    tp(wA, 'Dx2', [p.x + 1, p.y, p.z]);
    B.Dx2.setControlState('sneak', true);
    check(await barreSoon(B.Dx2, /tu as relevé Dx1/, 0, 9000), 'F8 après le reload : on relève toujours');
    B.Dx2.setControlState('sneak', false);
    proteger(['Dx1']);
    await viderVague(wA, B.Dx1, 1, rA.Dx1, 90000);
    check(await saidSoon(B.Dx1, /Le QG a tenu/, rA.Dx1, 18000), 'F8 première partie gagnée');
    check(said(B.Dy1, /Vague 1/, rB.Dy1) && !said(B.Dy1, /Le QG a tenu/, rB.Dy1), 'F8 la seconde partie continue de son côté');
    await viderVague(wB, B.Dy1, 1, rB.Dy1, 90000);
    check(await saidSoon(B.Dy1, /Le QG a tenu/, rB.Dy1, 18000), 'F8 seconde partie gagnée');
    await finPropre('F8', names, bots, avant, l0);
  } finally { await remettre(); }
};

// F9 : beaucoup de monstres (huit joueurs, difficile, 80 au plus en même temps) : le serveur tient, aucun ne sort
S.F9 = async () => {
  const remettre = await regler({ 'preparation-secondes': 5, 'repit-secondes': 5, vagues: 0, difficulte: 'difficile', 'monstres-en-meme-temps': 80 });
  const l0 = logText().length;
  try {
    const names = Array.from({ length: 8 }, (_, i) => `Tps${i + 1}`);
    const bots = [];
    for (const n of names) bots.push(await join(n));
    for (const n of names) await settle(n, 200);
    for (const x of bots) await depart(x, 12000);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'qg', 13);
    check(await attendreDepart(bots, r0), 'F9 départ à huit');
    proteger(names);
    const a = bots[0];
    for (let n = 1; n <= 6; n++) {
      const t = a.inbox.length;
      await saidSoon(a, new RegExp(`Vague ${n} : \\d+ monstres`), t - 3, 20000);
      await viderVague(w, a, n, t - 3, 120000);
      proteger(names);
    }
    const t7 = a.inbox.length;
    check(await saidSoon(a, /Vague 7 : (\d+) monstres/, t7, 20000), 'F9 vague 7');
    const annonce = a.inbox.slice(t7).find((m) => /Vague 7 :/.test(m)) || '';
    let max = 0; let minTps = 99; let pire = 0; const mesures = [];
    for (let i = 0; i < 25; i++) {
      await sleep(3000);
      const m = monstres(w); max = Math.max(max, m);
      const t = tps(); if (t > 0) minTps = Math.min(minTps, t);
      const ms = mspt(); pire = Math.max(pire, ms);
      mesures.push(`${m}/${t}/${ms}`);
    }
    console.log('   mesures (monstres/TPS 1 min/ms par tick sur 5 s) :', mesures.join(' '), annonce);
    check(pire < 40, `F9 temps d'un tick (moyenne sur 5 s) toujours sous 40 ms (pire ${pire} ms)`, mesures.join(' '));
    check(max >= 30, `F9 beaucoup de monstres en même temps (${max})`, annonce);
    check(max <= 80, 'F9 jamais plus que la limite (80)', String(max));
    check(minTps >= 18, `F9 TPS tenu (${minTps})`, mesures.join(' '));
    check(monstres(w, ',x=-43,y=40,z=-43,dx=86,dy=60,dz=86') === monstres(w), 'F9 aucun monstre hors de l\'arène');
    rcon('leqg minijeux arreter tout');
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'F9 arène supprimée');
    const [ok, err] = sansErreur(l0);
    check(ok, 'F9 aucune erreur', err);
    for (const x of bots) await retour(x);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

// F10 : seul (retouches du directeur artistique) : trois zombies à la première vague, par une seule entrée ; le cœur à
// 125 ; à terre, on se relève tout seul en 8 s une fois par vague ; la deuxième fois, hors jeu → le QG tombe
S.F10 = async () => {
  const l0 = logText().length;
  const names = ['Se1'];
  const { remettre, bots, B, w } = await partie('F10', names, 'qg', { vagues: 3, 'a-terre-secondes': 4 });
  try {
    const a = B.Se1;
    proteger(names);
    const t1 = a.inbox.length;
    check(await saidSoon(a, /Vague 1 : 3 monstres arrivent/, 0, 90000), 'F10 seul : « Vague 1 : 3 monstres arrivent »', a.inbox.slice(-4).join(' | '));
    check(await waitFor(() => titresBarres(a).some((t) => /❤ 125/.test(t)), 5000, 200), 'F10 le cœur : 125 (100 + 25 par joueur)', titresBarres(a).join(' | '));
    // une seule entrée : chaque monstre vient du même côté (même antre)
    const cotes = new Set();
    const fin = Date.now() + 25000;
    while (Date.now() < fin && cotes.size < 3) {
      const r = rcon(`execute in ${w} positioned 0 64 0 run data get entity @e[tag=${TAG},distance=25..,limit=1,sort=nearest] Pos`).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
      if (r) cotes.add(Math.abs(Number(r[1])) > Math.abs(Number(r[3])) ? (Number(r[1]) > 0 ? 'est' : 'ouest') : (Number(r[3]) > 0 ? 'sud' : 'nord'));
      await sleep(400);
    }
    check(cotes.size === 1, 'F10 première vague : une seule entrée', [...cotes].join(','));
    tp(w, 'Se1', HALL.centre);
    await sleep(400);
    const t2 = a.inbox.length;
    aTerre('Se1');
    check(await waitFor(() => a.titres.slice(-4).some((t) => /Tu te relèves tout seul dans 8 s/.test(t)), 3000, 200), 'F10 à terre seul : « Tu te relèves tout seul dans 8 s »', a.titres.slice(-3).join(' | '));
    check(await saidSoon(a, /Se1 se relève tout seul/, t2, 12000), 'F10 relevé tout seul (8 s), même si a-terre-secondes est plus court', a.inbox.slice(t2).join(' | '));
    check(said(a, /Se1 est à terre ! Il se relève tout seul dans 8 s/, t2) && !said(a, /Relevez-le/, t2), 'F10 seul : « Il se relève tout seul dans 8 s » (pas « Relevez-le »)', a.inbox.slice(t2).join(' | '));
    check(!aEffet('Se1', 'slowness') && mode('Se1') === 0, 'F10 relevé : plus lent, en survie', effets('Se1'));
    await sleep(500);
    const t3 = a.inbox.length;
    aTerre('Se1');
    check(await saidSoon(a, /Plus personne n'est debout/, t3, 12000), 'F10 deuxième fois : pas de relevé tout seul, le QG tombe', a.inbox.slice(t3).join(' | '));
    check(!said(a, /se relève tout seul/, t3), 'F10 une seule fois par vague');
    await waitFor(() => dim('Se1') === 'leqg:minijeux', 30000, 500);
    const [ok, err] = sansErreur(l0);
    check(ok, 'F10 aucune erreur', err);
    void t1;
    for (const x of bots) await retour(x);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

// F11 (contre-vérification sceptique) : trois bots sur le QG, 6 vagues. « Il te manque 1 pièce » (pièces au départ
// impaires) ; le ravitaillement pris pendant la préparation ne se reprend pas pendant la vague 1 ; deux prêts, le
// troisième part : la vague arrive tout de suite ; reclouer tout contre la barricade (le joueur ne se gêne pas
// lui-même) ; « Reclouer toutes les barricades » ne cloue jamais sur un joueur debout dans le trou ; des monstres
// coincés trop longtemps sont retirés sans erreur (ConcurrentModificationException) et reviennent ; les boss
// s'accordent (« Elle arrive », « la Brute est vaincue », « dont la Brute ») ; les stats du joueur parti s'arrêtent à
// son départ (ni record ni vagues tenues après)
const HUG = { nord: [[0.5, 65, -7.69], 180], ouest: [[-7.69, 65, -0.5], 90], reserveOuest: [[-19.69, 65, 10], 90], reserveSud: [[-15, 65, 14.69], 0] };
/** Debout dans le trou d'une barricade, dans la colonne de sa deuxième planche (indice 1). */
const TROU = { nord: [[0.5, 65, -8.5], [0, 65, -9], [-1, 65, -9]], ouest: [[-8.5, 65, -0.5], [-9, 65, -1], [-9, 65, -2]], reserveOuest: [[-20.5, 65, 10.5], [-21, 65, 10], [-21, 65, 9]], reserveSud: [[-14.5, 65, 15.5], [-15, 65, 15], [-16, 65, 15]] };
const BOSS = `@e[tag=${TAG},distance=0..,nbt={CustomNameVisible:1b}]`;
S.F11 = async () => {
  const l0 = logText().length;
  const names = ['Sk1', 'Sk2', 'Sk3'];
  const remettre = await regler({ vagues: 6, 'preparation-secondes': 60, 'repit-secondes': 6, 'pieces-au-depart': 1249, 'a-terre-secondes': 60 });
  try {
    const { bots, avant } = await preparer(names);
    const B = Object.fromEntries(bots.map((b) => [b.username, b]));
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const w = await lancer(bots, 'qg', 51);
    check(await attendreDepart(bots, r0), 'F11 départ à trois (le QG assiégé)', bots[0].inbox.slice(r0.Sk1).join(' | '));
    await sleep(800);
    proteger(names);
    const a = B.Sk1;
    // la Réserve (500), puis l'Armurerie (750) : il manque exactement 1 pièce
    tp(w, 'Sk1', [-7.5, 65, 6.5], 90);
    await sleep(1000);
    const t1 = a.inbox.length;
    try { await a.activateBlock(a.blockAt(new Vec3(-9, 66, 6))); } catch (e) { /* rien */ }
    check(await saidSoon(a, /Sk1 ouvre la Réserve !/, t1, 3000), 'F11 la Réserve ouverte (500 pièces)', a.actionBars.slice(-2).join(' | '));
    tp(w, 'Sk1', [6.5, 65, -1.5], -90);
    await sleep(2300);
    const tb = a.actionBars.length;
    try { await a.activateBlock(a.blockAt(new Vec3(9, 66, 0))); } catch (e) { /* rien */ }
    check(await barreSoon(a, /Il te manque 1 pièce pour ouvrir l'Armurerie/, tb, 3000), 'F11 « Il te manque 1 pièce pour ouvrir l\'Armurerie » (pas « 1 pièces »)', a.actionBars.slice(tb).join(' | '));
    // le ravitaillement : pris pendant la préparation
    tp(w, 'Sk1', [-17.5, 65, 5.5], 90);
    await sleep(2300);
    const tr = a.actionBars.length;
    try { await a.activateBlock(a.blockAt(new Vec3(-19, 65, 5))); } catch (e) { /* rien */ }
    check(await barreSoon(a, /Ravitaillement : une pomme dorée/, tr, 3000), 'F11 ravitaillement pendant la préparation', a.actionBars.slice(tr).join(' | '));
    // deux prêts ; le troisième part (il n'était pas prêt) : la vague arrive tout de suite
    tp(w, 'Sk1', HALL.centre);
    await sleep(500);
    const tp0 = a.inbox.length;
    await cliquer(B.Sk1, 7);
    await cliquer(B.Sk2, 7);
    check(await saidSoon(a, /Sk2 est prêt \(2\/3\)/, tp0, 3000), 'F11 « Sk2 est prêt (2/3) »', a.inbox.slice(tp0).join(' | '));
    check(!said(a, /Tout le monde est prêt/, tp0), 'F11 pas encore tout le monde');
    check(await retour(B.Sk3), 'F11 Sk3 rentre en survie pendant la préparation');
    check(await saidSoon(a, /Tout le monde est prêt/, tp0, 4000), 'F11 Sk3 parti : les deux autres sont prêts → « Tout le monde est prêt » tout de suite', a.inbox.slice(tp0).join(' | '));
    check(await saidSoon(a, /Vague 1 : \d+ monstres arrivent/, tp0, 9000), 'F11 la vague 1 arrive sans attendre la fin de la préparation', a.inbox.slice(tp0).join(' | '));
    comparerSurvie('Sk3', avant.Sk3, 'F11');
    // pendant la vague 1 : la caisse ne se reprend pas (« Déjà pris »)
    tp(w, 'Sk1', [-17.5, 65, 5.5], 90);
    await sleep(2300);
    const tr2 = a.actionBars.length;
    try { await a.activateBlock(a.blockAt(new Vec3(-19, 65, 5))); } catch (e) { /* rien */ }
    check(await barreSoon(a, /Déjà pris/, tr2, 3000) && !barre(a, /Ravitaillement :/, tr2), 'F11 vague 1 : le ravitaillement de la préparation compte (« Déjà pris »)', a.actionBars.slice(tr2).join(' | '));
    // les monstres arrachent des planches ; Sk2 recloue tout contre la barricade
    for (const [i, n] of ['Sk1', 'Sk2'].entries()) tp(w, n, [-1.5 + i, 65, 6.5], 180);
    check(await waitFor(() => entameeF1(w) !== undefined, 60000, 300), 'F11 une barricade entamée', Object.keys(PLANCHES).map((c) => `${c} ${planches(w, c)}`).join(' '));
    const cote = entameeF1(w) || 'nord';
    const t4 = B.Sk2.actionBars.length;
    tp(w, 'Sk2', HUG[cote][0], HUG[cote][1]);
    await sleep(300);
    B.Sk2.setControlState('sneak', true);
    check(await barreSoon(B.Sk2, /planche reclouée/, t4, 8000), `F11 tout contre la barricade (${cote}) : on recloue (le joueur ne se gêne pas lui-même)`, B.Sk2.actionBars.slice(t4).join(' | ') + ' ' + JSON.stringify(pos('Sk2')));
    B.Sk2.setControlState('sneak', false);
    check(await viderVague(w, a, 1, tp0, 60000), 'F11 vague 1 repoussée');
    const t2 = a.inbox.length;
    check(await saidSoon(a, /Vague 2 : \d+ monstres/, t2, 20000), 'F11 vague 2');
    check(await viderVague(w, a, 2, t2, 60000), 'F11 vague 2 repoussée');
    // vague 3 : toutes les entrées ; une barricade grande ouverte, Sk2 debout dans son trou, Sk1 fait tout reclouer
    const t3 = a.inbox.length;
    check(await saidSoon(a, /Vague 3 : \d+ monstres/, t3, 20000), 'F11 vague 3');
    for (const [i, n] of ['Sk1', 'Sk2'].entries()) tp(w, n, [-1.5 + i, 65, 6.5], 180);
    const ouverte = () => Object.keys(PLANCHES).find((c) => planches(w, c) === 0);
    check(await waitFor(() => ouverte() !== undefined, 90000, 300), 'F11 une barricade grande ouverte', Object.keys(PLANCHES).map((c) => `${c} ${planches(w, c)}`).join(' '));
    const cb = ouverte() || 'nord';
    tp(w, 'Sk2', TROU[cb][0], 0);
    await sleep(600);
    // pas de monstre dans le trou d'à côté (sinon, à raison, la planche n'y est pas clouée non plus)
    { const [nx, ny, nz] = TROU[cb][2]; rcon(`execute in ${w} positioned ${nx + 0.5} ${ny} ${nz + 0.5} run kill @e[tag=${TAG},distance=..3]`); }
    await sleep(150);
    const ta = a.actionBars.length;
    check(await acheter(a, 37), 'F11 boutique : « Reclouer toutes les barricades »');
    check(await barreSoon(a, /Acheté : Reclouer toutes les barricades/, ta, 3000), 'F11 achat des barricades', a.actionBars.slice(ta).join(' | '));
    await sleep(300);
    const [cx, cy, cz] = TROU[cb][1];
    const [ox, oy, oz] = TROU[cb][2];
    check(air(w, cx, cy, cz), `F11 (${cb}) jamais de planche clouée sur Sk2, debout dans le trou`, `${cx} ${cy} ${cz}`);
    check(!air(w, ox, oy, oz), `F11 (${cb}) la planche d'à côté (libre) est reclouée`, `${ox} ${oy} ${oz} Sk2 ${JSON.stringify(pos('Sk2'))}`);
    check(!/data: 1b/.test(rcon(`data get entity Sk2 Glowing`)) && vie('Sk2') > 10, 'F11 Sk2 ne s\'étouffe pas dans les planches', String(vie('Sk2')));
    // des monstres coincés (ils ne peuvent plus bouger) dans le hall : retirés au bout d'un moment, sans erreur
    tp(w, 'Sk1', [-6.5, 65, -6.5]); tp(w, 'Sk2', [-5.5, 65, -6.5]);
    await waitFor(() => monstres(w) >= 3, 20000, 300);
    const lc = logText().length;
    rcon(`execute in ${w} positioned 0 64 0 run tp @e[tag=${TAG},distance=0..] 5.5 65 5.5`);
    rcon(`execute in ${w} positioned 0 64 0 run effect give @e[tag=${TAG},distance=0..] minecraft:slowness infinite 255 true`);
    const ids = [...rcon(`execute in ${w} positioned 0 64 0 as @e[tag=${TAG},distance=0..] run data get entity @s UUID`).matchAll(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/g)]
      .map((m) => { const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const x = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${x.slice(0, 8)}-${x.slice(8, 12)}-${x.slice(12, 16)}-${x.slice(16, 20)}-${x.slice(20)}`; });
    console.log(`   ${ids.length} monstres gelés dans le hall`);
    const restants = () => ids.filter((u) => /Test passed/.test(rcon(`execute in ${w} if entity ${u}`))).length;
    check(ids.length >= 2, 'F11 au moins deux monstres gelés', String(ids.length));
    check(await waitFor(() => restants() === 0, 80000, 1000), `F11 les ${ids.length} monstres coincés sont retirés (au bout de quatre essais)`, `${restants()} encore là : ` + ids.filter((u) => /Test passed/.test(rcon(`execute in ${w} if entity ${u}`))).map((u) => rcon(`execute in ${w} as ${u} run data get entity @s Pos`, `execute in ${w} as ${u} run data get entity @s id`, `execute in ${w} as ${u} run data get entity @s Tags`).split('\n').filter((x) => !x.startsWith('>')).join(' ').replace(/\S+ has the following entity data: /g, '')).join(' ; ') + ' Sk1 ' + JSON.stringify(pos('Sk1')));
    await sleep(1000);
    const log = logText().slice(lc);
    check(!/ConcurrentModification|erreur pendant la partie/.test(log), 'F11 retirés sans erreur pendant la partie', (log.match(/.*(Exception|erreur pendant).*/g) || []).slice(0, 2).join(' | '));
    check(await waitFor(() => monstres(w) > 0, 15000, 300), 'F11 les monstres retirés reviennent', String(monstres(w)));
    check(await viderVague(w, a, 3, t3, 90000), 'F11 vague 3 repoussée (les monstres retirés sont revenus, puis abattus)');
    const t4b = a.inbox.length;
    check(await saidSoon(a, /Vague 4 : \d+ monstres/, t4b, 20000), 'F11 vague 4');
    check(await viderVague(w, a, 4, t4b, 60000), 'F11 vague 4 repoussée');
    // vague 5 : la Brute
    const t5 = a.inbox.length;
    check(await saidSoon(a, /Vague 5 : \d+ monstres arrivent, dont la Brute\./, t5, 20000), 'F11 « Vague 5 : N monstres arrivent, dont la Brute. »', a.inbox.slice(t5).join(' | '));
    check(await waitFor(() => a.titres.slice(-12).some((t) => /Elle arrive par/.test(t)), 25000, 200), 'F11 titre : « La Brute · Elle arrive par … »', a.titres.slice(-4).join(' | '));
    await waitFor(() => nb(w, BOSS) > 0, 10000, 200);
    const tk = a.inbox.length;
    rcon(`execute in ${w} positioned 0 64 0 as ${BOSS} run damage @s 5000 minecraft:player_attack by Sk1`);
    check(await saidSoon(a, /Sk1 abat la Brute ! Chacun gagne/, tk, 4000), 'F11 « Sk1 abat la Brute ! »', a.inbox.slice(tk).join(' | '));
    check(await waitFor(() => a.titres.slice(-6).some((t) => /La Brute est vaincue !/.test(t)), 3000, 200), 'F11 titre « La Brute est vaincue ! »', a.titres.slice(-3).join(' | '));
    check(await viderVague(w, a, 5, t5, 60000), 'F11 vague 5 repoussée');
    // vague 6, la dernière : le Roi Squelette
    const t6 = a.inbox.length;
    check(await saidSoon(a, /Vague 6 : \d+ monstres arrivent, dont le Roi Squelette\./, t6, 20000), 'F11 « … dont le Roi Squelette. »', a.inbox.slice(t6).join(' | '));
    check(await waitFor(() => a.titres.slice(-12).some((t) => /Il arrive par/.test(t)), 25000, 200), 'F11 titre : « Le Roi Squelette · Il arrive par … »', a.titres.slice(-4).join(' | '));
    await waitFor(() => nb(w, BOSS) > 0, 10000, 200);
    const tk2 = a.inbox.length;
    rcon(`execute in ${w} positioned 0 64 0 as ${BOSS} run damage @s 9000 minecraft:player_attack by Sk2`);
    check(await saidSoon(a, /Sk2 abat le Roi Squelette !/, tk2, 4000), 'F11 « Sk2 abat le Roi Squelette ! »', a.inbox.slice(tk2).join(' | '));
    check(await waitFor(() => a.titres.slice(-6).some((t) => /Le Roi Squelette est vaincu !/.test(t)), 3000, 200), 'F11 titre « Le Roi Squelette est vaincu ! »', a.titres.slice(-3).join(' | '));
    await viderVague(w, a, 6, t6, 60000);
    check(await saidSoon(a, /Le QG a tenu/, t6, 15000), 'F11 victoire après le Roi Squelette', a.inbox.slice(t6).join(' | '));
    // les stats : Sk3 est parti avant la première vague (ni vague tenue, ni record) ; les autres : 6
    const s1 = await compteurs(uu.Sk1, 'mj.defense.parties', (s0.Sk1['mj.defense.parties'] || 0) + 1);
    check(dl(s0.Sk1, s1, 'mj.defense.vagues') === 6 && (s1['mj.defense.record'] || 0) >= 6, 'F11 stats de Sk1 : 6 vagues, record ≥ 6', JSON.stringify(s1));
    const s3 = await compteurs(uu.Sk3, 'mj.defense.parties', (s0.Sk3['mj.defense.parties'] || 0) + 1);
    check(dl(s0.Sk3, s3, 'mj.defense.vagues') === 0 && dl(s0.Sk3, s3, 'mj.defense.record') === 0, 'F11 stats de Sk3 (parti avant la vague 1) : aucune vague tenue, pas de record', JSON.stringify(s3));
    await finPropre('F11', ['Sk1', 'Sk2'], [B.Sk1, B.Sk2], avant, l0, 9000);
    await quit(B.Sk3);
  } finally { await remettre(); }
};

(async () => {
  rcon('time set day', 'weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
    'execute in minecraft:overworld run kill @e[type=!minecraft:player,type=!minecraft:item]',
    'execute in minecraft:overworld run forceload add 296 296 324 324');
  await sleep(3000);
  rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
    'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air');
  const list = WANT.includes('tout') ? Object.keys(S).filter((k) => k !== 'D0') : WANT;
  for (const k of list) {
    console.log(`\n═════ ${k} ═════`);
    try { await S[k](); } catch (e) { check(false, `${k} : exception`, e.stack); }
  }
  void stopServer;
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
