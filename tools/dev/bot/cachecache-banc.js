// Banc du Cache-cache déguisé (2.10.0), sur la fondation des mini-jeux (voir minijeux-banc.js et blockparty-banc.js) :
//   C1 partie complète à quatre bots sur « Le Village du QG » (temps pour se cacher court) : file, arène, aventure,
//      un chercheur enfermé et aveuglé dans la salle d'attente, trois cacheurs invisibles (épée en bois, corne,
//      déguisement), menu des déguisements à l'arrivée (un clic change le déguisement), rien dans les mains des cacheurs
//      vu des autres ; immobile 4 s : le cacheur devient un vrai bloc chez le chercheur (faux bloc aligné), niveau 1 ;
//      la chasse : le chercheur sort, frappe le faux bloc : « Touché ! », le bloc redevient mobile, 4 coups : trouvé,
//      le trouvé devient chercheur (tenue rouge, épée) ; un cacheur qui bouge frappé aussi ; tous trouvés : « Les
//      chercheurs gagnent ! » ; récapitulatif (meilleur chercheur, plus longue cachette, meilleur déguisement), bilans,
//      salon (plus d'invisibilité, plus de vol permis), revanche, stats mj.cachecache.*, survie identique, aucune tombe
//   C2 deux joueurs, chasse d'une minute : la corne refusée pendant le temps pour se cacher, provocation volontaire
//      (+3 points) pendant la chasse, attente avant la suivante, barre « Les cacheurs font du bruit » à la moitié ; le
//      cacheur bouge : son faux bloc disparaît chez le chercheur ; personne trouvé : « Les cacheurs gagnent ! » au
//      temps ; bilan « Jamais trouvé ! », stats (survécu, victoire du cacheur, provocations)
//   C3 abandons à trois : le chercheur se déconnecte en pleine chasse : un cacheur devient chercheur (« Les chercheurs
//      sont partis : … ») ; reconnexion : survie identique ; le nouveau chercheur rentre par /survie : « Les cacheurs
//      gagnent ! Les chercheurs sont partis. » ; puis à deux : le cacheur part : « Les chercheurs gagnent ! Les
//      cacheurs sont partis. »
//   C4 kill -9 en pleine chasse, un cacheur figé (après une sauvegarde) : au redémarrage, l'arène restée sur le disque
//      est supprimée et chacun retrouve sa survie à la connexion (plus d'invisibilité, plus d'aveuglement)
//   C5 les trois cartes : chacune se crée sans état de bloc inconnu, annonce son nom, chercheur dans la salle d'attente,
//      cacheur sur la carte, un mur invisible ; un joueur du salon regarde (/qg regarder) ; arrêt avant la chasse :
//      « rien n'est compté »
//   C6 visite seul (lancée par l'admin) : « Visite de la carte », menu ouvert à l'arrivée, puis par clic droit sur le bloc en main, un vrai bloc,
//      « Visite terminée », aucune stat
//   C7 le maximum (15 joueurs) : deux chercheurs, points de départ distincts, arrêt par l'admin, aucune erreur
//   C8a-C8d contre-vérification sceptique : un camp vide avant la chasse (partie arrêtée, rien compté) ; cacheur promu
//      pendant le temps pour se cacher (enfermé, aveuglé, sans épée) ; « Pas ici » sur un tapis ; équipe du spectateur
//      retirée ; deux parties à la fois et leqg reload ; départs pendant les résultats
// Usage : node cachecache-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <C1 C2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de C4).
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
const OUT = path.join(DIR, 'banc-cachecache');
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
/** Lance une partie de Cache-cache sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre cachecache');
  await sleep(1200);
  rcon(`leqg minijeux lancer cachecache ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_cachecache_/.test(dim(n) || '')), 40000, 400);
  return dim(names[0]);
}
/** Attend les rôles (« Tu es chercheur. » / « Tu es cacheur. ») ; {chercheurs, cacheurs} (bots). */
async function roles (bots, since = {}, ms = 30000) {
  await waitFor(() => bots.every((b) => said(b, /Tu es (chercheur|cacheur)\./, since[b.username] || 0)), ms, 200);
  const chercheurs = bots.filter((b) => said(b, /Tu es chercheur\./, since[b.username] || 0));
  const cacheurs = bots.filter((b) => said(b, /Tu es cacheur\./, since[b.username] || 0));
  return { chercheurs, cacheurs };
}
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
/** La case où un cacheur se fige (celle de ses pieds). */
const caseDe = (n) => { const p = pos(n); return p ? { x: Math.floor(p.x), y: Math.floor(p.y + 0.01), z: Math.floor(p.z) } : null; };
/** Une place libre à 1-3 blocs d'une case, dans l'axe, d'où l'on voit la case sans obstacle. */
function placeLibre (w, c) {
  for (const d of [2, 3, 1]) {
    for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
      let ok = true;
      for (let k = 1; k <= d && ok; k++) {
        ok = air(w, c.x + dx * k, c.y, c.z + dz * k) && air(w, c.x + dx * k, c.y + 1, c.z + dz * k);
      }
      if (ok && !air(w, c.x + dx * d, c.y - 1, c.z + dz * d)) return { x: c.x + dx * d + 0.5, y: c.y, z: c.z + dz * d + 0.5 };
    }
  }
  return null;
}
/** Le chercheur vient près du cacheur, le vise et frappe (un geste du bras) ; vrai si la place a été trouvée. */
async function frapper (ch, hider, arena, viserBloc) {
  const c = caseDe(hider);
  if (!c) return false;
  const pl = placeLibre(arena, c);
  if (!pl) return false;
  const p = pos(ch.username);
  if (!p || Math.hypot(p.x - pl.x, p.z - pl.z) > 0.3 || Math.abs(p.y - pl.y) > 0.3) {
    rcon(`execute in ${arena} run tp ${ch.username} ${pl.x} ${pl.y} ${pl.z}`);
    await sleep(700);
  }
  const h = pos(hider);
  const cible = viserBloc ? new Vec3(c.x + 0.5, c.y + 0.5, c.z + 0.5) : new Vec3(h.x, h.y + 0.5, h.z);
  await ch.lookAt(cible, true);
  await sleep(250);
  ch.swingArm('right');
  await sleep(500);
  return true;
}
/** Frappe jusqu'à ce que le cacheur soit trouvé (au plus {@code max} gestes) ; le nombre de gestes. */
async function trouverCacheur (ch, hider, arena, temoin, max = 12) {
  const t = temoin.inbox.length;
  let n = 0;
  while (n < max && !said(temoin, new RegExp(`${hider} a été trouvé par`), t)) {
    if (!await frapper(ch, hider, arena, n === 0)) { await sleep(400); }
    n++;
  }
  return said(temoin, new RegExp(`${hider} a été trouvé par ${ch.username}`), t) ? n : -1;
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
/** Les compteurs mj.cachecache.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.cachecache\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  return lire();
}
const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);

/** Change des réglages de jeux.cachecache (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  cachecache:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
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
  check(!/cachecache_objet/.test(rcon(`data get entity ${n} Inventory`)), `${label} ${n} : aucun objet du Cache-cache en survie`);
  check(!aEffet(n, 'invisibility') && !aEffet(n, 'blindness'), `${label} ${n} : ni invisible ni aveuglé en survie`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} : pas de vol permis en survie`, infos(n));
}
/** Au salon après une partie : plus rien du jeu sur le joueur. */
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(!aEffet(n, 'invisibility') && !aEffet(n, 'blindness') && !aEffet(n, 'slowness'), `${label} ${n} au salon : plus d'effet du jeu`, effets(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(niveau(n) === 0, `${label} ${n} au salon : niveau 0`, String(niveau(n)));
  check(!/cachecache_objet/.test(rcon(`data get entity ${n} Inventory`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole, plus d'objet du jeu`);
}

const S = {};

S.C1 = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 15, 'duree-secondes': 240, 'bruit-toutes-les-secondes': 0 });
  try {
    const names = ['Cc1', 'Cc2', 'Cc3', 'Cc4'];
    const { bots, avant } = await preparer(names, ['Cc1']);
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), 'C1 quatre joueurs au salon');
    const tq = bots[0].inbox.length;
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'village', 41);
    check(said(bots[0], /file/i, tq), 'C1 file d\'attente du Cache-cache', bots[0].inbox.slice(tq).join(' | '));
    check(/^leqg:partie_cachecache_\d+$/.test(arena || ''), 'C1 arène du Cache-cache créée', arena);
    const { chercheurs, cacheurs } = await roles(bots, r0);
    check(chercheurs.length === 1 && cacheurs.length === 3, 'C1 un chercheur, trois cacheurs', `${chercheurs.map((b) => b.username)} / ${cacheurs.map((b) => b.username)}`);
    if (chercheurs.length !== 1 || cacheurs.length !== 3) return;
    const ch = chercheurs[0]; const C = ch.username;
    const [h1, h2, h3] = cacheurs; const H = cacheurs.map((b) => b.username);
    check(said(ch, /Carte : Le Village du QG\./, r0[C]), 'C1 carte annoncée', ch.inbox.slice(r0[C]).join(' | '));
    check(names.every((n) => mode(n) === 2), 'C1 en aventure dans l\'arène', names.map(mode).join(' '));
    // le chercheur : enfermé, aveuglé, ralenti, sans arme, en tenue rouge
    check(aEffet(C, 'blindness') && aEffet(C, 'slowness'), 'C1 le chercheur attend aveuglé et ralenti', effets(C));
    const pc = pos(C);
    check(pc && pc.y < 58, 'C1 le chercheur est dans la salle d\'attente (sous la carte)', JSON.stringify(pc));
    check(slotId(C, 0) === null && porte(C, 'chest') === 'leather_chestplate', 'C1 le chercheur : pas encore d\'épée, la tenue rouge', `${slotId(C, 0)} ${porte(C, 'chest')}`);
    // les cacheurs : invisibles, épée en bois, corne, déguisement ; menu ouvert à l'arrivée
    for (const n of H) {
      check(aEffet(n, 'invisibility'), `C1 ${n} invisible`, effets(n));
      check(slotId(n, 0) === 'wooden_sword' && slotId(n, 1) === 'goat_horn' && slotId(n, 8), `C1 ${n} : épée en bois, corne, déguisement`, `${slotId(n, 0)} ${slotId(n, 1)} ${slotId(n, 8)}`);
      check(pos(n) && pos(n).y > 55, `C1 ${n} sur la carte`, JSON.stringify(pos(n)));
    }
    check(await waitFor(() => h1.fenetres.length > 0, 4000), 'C1 le menu des déguisements s\'ouvre à l\'arrivée');
    if (h1.fenetres.length) {
      const w = h1.fenetres[h1.fenetres.length - 1];
      const icone = w.slots[9 + 1] && w.slots[9 + 1].name;
      const ta = h1.actionBars.length;
      await h1.clickWindow(9 + 1, 0, 0);
      check(await barreSoon(h1, /Te voilà déguisé en/, ta, 3000), 'C1 un clic dans le menu change le déguisement', h1.actionBars.slice(ta).join(' | '));
      await sleep(500);
      check(slotId(H[0], 8) === icone, 'C1 le nouveau déguisement est dans la main (case 9)', `${slotId(H[0], 8)} ${icone}`);
    }
    for (const b of cacheurs) { try { b.closeWindow(b.currentWindow); } catch (e) { /* déjà fermé */ } }
    // ce que les autres voient : rien dans les mains d'un cacheur
    await sleep(1500);
    const e1 = Object.values(h2.entities).find((e) => e.username === H[0]);
    check(!e1 || !e1.heldItem, 'C1 vu d\'un autre : rien dans la main d\'un cacheur', e1 && JSON.stringify(e1.heldItem));
    // immobile : chacun devient un vrai bloc (niveau 1)
    check(await waitFor(() => H.every((n) => niveau(n) === 1), 10000, 300), 'C1 immobiles 4 s : les cacheurs deviennent de vrais blocs (niveau 1)', H.map(niveau).join(' '));
    check(barre(h1, /Tu es un vrai bloc/), 'C1 barre d\'action « Tu es un vrai bloc »', h1.actionBars.slice(-4).join(' | '));
    // la chasse : le chercheur sort, avec son épée
    const tl = ch.titres.length;
    check(await waitFor(() => !aEffet(C, 'blindness') && pos(C).y > 55, 25000, 300), 'C1 la chasse : le chercheur sort de la salle, la vue rendue', JSON.stringify(pos(C)));
    check(slotId(C, 0) === 'iron_sword' || /sword/.test(slotId(C, 0) || ''), 'C1 le chercheur a son épée', slotId(C, 0));
    check(ch.titres.slice(tl).some((t) => /chercher/.test(t)), 'C1 titre « À toi de chercher ! »', ch.titres.slice(tl).join(' | '));
    // le faux bloc chez le chercheur : là où se tient le premier cacheur
    const c1 = caseDe(H[0]);
    const pl = placeLibre(arena, c1);
    check(pl, 'C1 une place libre près du premier cacheur', JSON.stringify(c1));
    rcon(`execute in ${arena} run tp ${C} ${pl.x} ${pl.y} ${pl.z}`);
    await sleep(2500);
    const vu = ch.blockAt(new Vec3(c1.x, c1.y, c1.z));
    check(vu && vu.name !== 'air' && air(arena, c1.x, c1.y, c1.z), 'C1 le chercheur voit un vrai bloc là où le serveur n\'a que de l\'air (faux bloc)', `${vu && vu.name} (main : ${slotId(H[0], 8)})`);
    check(vu && vu.name === slotId(H[0], 8), 'C1 le faux bloc est le déguisement choisi', `${vu && vu.name} / ${slotId(H[0], 8)}`);
    // frappe le faux bloc : touché, le bloc redevient mobile
    const tb = ch.actionBars.length; const th = h1.actionBars.length; const tth = h1.titres.length;
    await frapper(ch, H[0], arena, true);
    check(await barreSoon(ch, /Touché ! Encore 3 coups\./, tb, 2000), 'C1 frapper le faux bloc : « Touché ! Encore 3 coups. »', ch.actionBars.slice(tb).join(' | '));
    check(barre(h1, /Tu es touché ! Encore 3 coups et tu es trouvé\./, th), 'C1 le cacheur : « Tu es touché ! »', h1.actionBars.slice(th).join(' | '));
    check(h1.titres.slice(tth).some((t) => /Touché !/.test(t) && /Encore 3 coups/.test(t)), 'C1 le cacheur touché le voit en grand (sous-titre rouge)', h1.titres.slice(tth).join(' | '));
    check(niveau(H[0]) === 0, 'C1 touché : il n\'est plus un vrai bloc', String(niveau(H[0])));
    await sleep(1200);
    const vu2 = ch.blockAt(new Vec3(c1.x, c1.y, c1.z));
    check(!vu2 || vu2.name === 'air' || caseDe(H[0]).x === c1.x && caseDe(H[0]).z === c1.z, 'C1 le faux bloc disparaît chez le chercheur', vu2 && vu2.name);
    // trois coups encore (le cacheur bouge, repoussé) : trouvé
    const tf = h3.inbox.length;
    const n1 = await trouverCacheur(ch, H[0], arena, h3);
    check(n1 > 0, 'C1 trouvé au bout des coups', String(n1));
    check(said(h3, new RegExp(`${H[0]} a été trouvé par ${C} ! 2 cacheurs restent cachés\\.`), tf), 'C1 tout le monde l\'apprend : « … a été trouvé par … ! 2 cacheurs restent cachés. »', h3.inbox.slice(tf).join(' | '));
    await sleep(1500);
    check(!aEffet(H[0], 'invisibility') && porte(H[0], 'chest') === 'leather_chestplate' && /sword/.test(slotId(H[0], 0) || '') && slotId(H[0], 8) === null,
      'C1 le trouvé devient chercheur : visible, tenue rouge, épée, plus de déguisement', `${effets(H[0])} ${porte(H[0], 'chest')} ${slotId(H[0], 0)} ${slotId(H[0], 8)}`);
    // un cacheur qui bouge (pas figé) se fait trouver aussi ; le nouveau chercheur s'en charge
    rcon(`execute in ${arena} run tp ${H[1]} ${pos(H[1]).x} ${pos(H[1]).y + 0.01} ${pos(H[1]).z}`);
    const n2 = await trouverCacheur(h1, H[1], arena, ch);
    check(n2 > 0, 'C1 le nouveau chercheur trouve un deuxième cacheur', String(n2));
    // le dernier : tous trouvés, les chercheurs gagnent
    const tw = ch.inbox.length; const tt = ch.titres.length;
    const n3 = await trouverCacheur(ch, H[2], arena, ch);
    check(n3 > 0, 'C1 le dernier cacheur trouvé', String(n3));
    check(await saidSoon(ch, /Les chercheurs gagnent ! Tout le monde a été trouvé\./, tw, 5000), 'C1 « Les chercheurs gagnent ! Tout le monde a été trouvé. »', ch.inbox.slice(tw).join(' | '));
    check(said(ch, new RegExp(`Meilleur chercheur : ${C} \\(2 cacheurs trouvés\\)\\.`), tw), 'C1 meilleur chercheur', ch.inbox.slice(tw).join(' | '));
    check(said(ch, /Plus longue cachette : Cc\d( et Cc\d)? \(\d+:\d\d\)\./, tw), 'C1 plus longue cachette', ch.inbox.slice(tw).join(' | '));
    check(said(ch, /Meilleurs? déguisements? : Cc\d \([a-zéèêôûç' ]+\)(, Cc\d \([a-zéèêôûç' ]+\))*, \d+:\d\d en vrai bloc sans bouger\./, tw), 'C1 meilleur déguisement (sans article, avec son temps en vrai bloc)', ch.inbox.slice(tw).join(' | '));
    check(said(ch, /Ce qui s'est passé :/, tw) && ch.inbox.slice(tw).filter((m) => /a trouvé/.test(m)).length === 3, 'C1 le journal des trois prises', ch.inbox.slice(tw).join(' | '));
    check(said(ch, /Tu cherchais : 2 cacheurs trouvés · \d+ points?\./, tw), 'C1 bilan du chercheur', ch.inbox.slice(tw).join(' | '));
    check(said(h3, /Trouvé : tu as tenu \d+:\d\d · \d+ points?\./, 0), 'C1 bilan d\'un trouvé', h3.inbox.slice(-12).join(' | '));
    await sleep(800);
    check(ch.titres.slice(tt).some((t) => /Les chercheurs gagnent/.test(t)), 'C1 titre de fin', ch.titres.slice(tt).join(' | '));
    check(H.every((n) => !aEffet(n, 'invisibility')), 'C1 à la fin, tout le monde se montre');
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
    for (const n of names) propreAuSalon(n, 'C1');
    check(await saidSoon(ch, /Une revanche \? \[Rejouer au Cache-cache/, tw, 6000), 'C1 au salon : la revanche est proposée', ch.inbox.slice(-5).join(' | '));
    await sleep(2000);
    check(arenaDirs().length === 0, 'C1 arène supprimée du disque', arenaDirs().join(', '));
    const s1 = {};
    s1[C] = await compteurs(uu[C], 'mj.cachecache.role.chercheur', (s0[C]['mj.cachecache.role.chercheur'] || 0) + 1);
    for (const n of H) s1[n] = await compteurs(uu[n], 'mj.cachecache.role.cacheur', (s0[n]['mj.cachecache.role.cacheur'] || 0) + 1);
    check(dl(s0[C], s1[C], 'mj.cachecache.role.chercheur') === 1 && dl(s0[C], s1[C], 'mj.cachecache.victoires.chercheur') === 1
      && dl(s0[C], s1[C], 'mj.cachecache.trouves') === 2, `C1 stats de ${C} : chercheur, 1 victoire, 2 trouvés`, JSON.stringify(s1[C]));
    check(dl(s0[H[0]], s1[H[0]], 'mj.cachecache.role.cacheur') === 1 && dl(s0[H[0]], s1[H[0]], 'mj.cachecache.trouves') === 1
      && dl(s0[H[0]], s1[H[0]], 'mj.cachecache.survecu') === 0 && dl(s0[H[0]], s1[H[0]], 'mj.cachecache.victoires.cacheur') === 0
      && dl(s0[H[0]], s1[H[0]], 'mj.cachecache.victoires.chercheur') === 1,
    `C1 stats de ${H[0]} : cacheur, 1 trouvé ensuite, pas survécu, victoire avec les chercheurs`, JSON.stringify(s1[H[0]]));
    for (const x of bots) await retour(x);
    check(names.every((n) => dim(n) === 'minecraft:overworld'), 'C1 /survie : tous en survie');
    for (const n of names) comparerSurvie(n, avant[n], 'C1', 2400, 1500);
    check(!/Graves.*\bCc\d|tombe de Cc\d/i.test(logText()), 'C1 GravesX : aucune tombe');
    check(!/Cache-cache : .*état.* de bloc inconnu/.test(logText()), 'C1 aucun état de bloc inconnu dans la carte');
    check(!/Cache-cache : erreur|Exception[^\n]*\n[^\n]*cachecache/.test(logText()), 'C1 aucune erreur du jeu dans la console');
    check(pending().length === 0, 'C1 plus aucun coffre en cours');
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

S.C2 = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 10, 'duree-secondes': 60, 'bruit-toutes-les-secondes': 6 });
  try {
    const names = ['Duo1', 'Duo2'];
    const { bots, avant } = await preparer(names);
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'entrepot', 5);
    const { chercheurs, cacheurs } = await roles(bots, r0);
    check(chercheurs.length === 1 && cacheurs.length === 1, 'C2 un chercheur, un cacheur');
    if (chercheurs.length !== 1 || cacheurs.length !== 1) return;
    const ch = chercheurs[0]; const hd = cacheurs[0]; const C = ch.username; const H = hd.username;
    try { hd.closeWindow(hd.currentWindow); } catch (e) { /* rien */ }
    check(said(hd, /Carte : L'Entrepôt du QG\./, r0[H]), 'C2 carte « L\'Entrepôt du QG »');
    // la corne avant la chasse : refusée
    hd.setQuickBarSlot(1);
    await sleep(300);
    let ta = hd.actionBars.length;
    hd.activateItem(); await sleep(200); hd.deactivateItem();
    check(await barreSoon(hd, /Attends que la chasse commence pour provoquer\./, ta, 2000), 'C2 provoquer avant la chasse : refusé', hd.actionBars.slice(ta).join(' | '));
    hd.setQuickBarSlot(0);
    await waitFor(() => !aEffet(C, 'blindness'), 20000, 300);
    await sleep(1000);
    // provocation volontaire : +3 points, puis attente
    hd.setQuickBarSlot(1);
    await sleep(300);
    ta = hd.actionBars.length;
    const tpv = hd.titres.length;
    hd.activateItem(); await sleep(200); hd.deactivateItem();
    check(await barreSoon(hd, /Provocation ! \+3 points/, ta, 2000), 'C2 provocation volontaire : « Provocation ! +3 points »', hd.actionBars.slice(ta).join(' | '));
    check(await waitFor(() => hd.titres.slice(tpv).some((t) => /Provocation !/.test(t) && /\+3 points/.test(t)), 2000), 'C2 la provocation se voit en grand (sous-titre)', hd.titres.slice(tpv).join(' | '));
    await sleep(600);
    ta = hd.actionBars.length;
    hd.activateItem(); await sleep(200); hd.deactivateItem();
    check(await barreSoon(hd, /Encore \d+ secondes? avant de provoquer\./, ta, 2000) || !barre(hd, /Provocation !/, ta), 'C2 une deuxième tout de suite : il faut attendre', hd.actionBars.slice(ta).join(' | '));
    hd.setQuickBarSlot(0);
    // figé, puis il bouge : le faux bloc disparaît chez le chercheur
    await waitFor(() => niveau(H) === 1, 8000, 300);
    check(niveau(H) === 1, 'C2 le cacheur est un vrai bloc');
    const c = caseDe(H);
    const pl = placeLibre(arena, c);
    if (pl) rcon(`execute in ${arena} run tp ${C} ${pl.x} ${pl.y} ${pl.z}`);
    await sleep(2500);
    const vu = ch.blockAt(new Vec3(c.x, c.y, c.z));
    check(vu && vu.name !== 'air', 'C2 le chercheur voit le faux bloc', vu && vu.name);
    const tb = hd.actionBars.length;
    rcon(`execute in ${arena} run tp ${H} ${pos(H).x + (pl ? (pl.x > c.x + 0.5 ? -0.9 : 0.9) : 0.9)} ${pos(H).y} ${pos(H).z}`);
    await sleep(1500);
    // de l'autre côté : il s'est éloigné du chercheur ; s'il est tombé dans un mur, il revient sur sa case
    check(barre(hd, /Tu bouges : tu n'es plus un vrai bloc\./, tb) || niveau(H) === 0, 'C2 il bouge : « Tu bouges : tu n\'es plus un vrai bloc. »', hd.actionBars.slice(tb).join(' | '));
    const vu2 = ch.blockAt(new Vec3(c.x, c.y, c.z));
    check(!vu2 || vu2.name === 'air' || (caseDe(H).x === c.x && caseDe(H).z === c.z), 'C2 son faux bloc disparaît chez le chercheur', vu2 && vu2.name);
    // le chercheur s'éloigne ; la moitié : les cacheurs font du bruit
    rcon(`execute in ${arena} run tp ${C} ${pos(C).x} ${pos(C).y} ${pos(C).z}`);
    check(await waitFor(() => titresBarres(hd).some((t) => /font du bruit/.test(t)), 40000, 300), 'C2 à la moitié : barre « Les cacheurs font du bruit »', titresBarres(hd).join(' | '));
    // au temps : les cacheurs gagnent
    const tw = ch.inbox.length; const th = hd.inbox.length;
    check(await saidSoon(ch, new RegExp(`Les cacheurs gagnent ! ${H} n'a jamais été trouvé\\.`), tw, 45000), 'C2 au temps : « Les cacheurs gagnent ! … n\'a jamais été trouvé. »', ch.inbox.slice(tw).join(' | '));
    check(said(hd, /Jamais trouvé ! Tu as tenu 1:00, 1 provocation · \d+ points\./, th), 'C2 bilan du cacheur : jamais trouvé, 1 provocation', hd.inbox.slice(th).join(' | '));
    check(said(ch, /Tu cherchais : 0 cacheur trouvé · 0 point\./, tw), 'C2 bilan du chercheur : 0 cacheur trouvé', ch.inbox.slice(tw).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
    for (const n of names) propreAuSalon(n, 'C2');
    const s1 = await compteurs(uu[H], 'mj.cachecache.survecu', (s0[H]['mj.cachecache.survecu'] || 0) + 1);
    check(dl(s0[H], s1, 'mj.cachecache.survecu') === 1 && dl(s0[H], s1, 'mj.cachecache.victoires.cacheur') === 1
      && dl(s0[H], s1, 'mj.cachecache.provocations') === 1, `C2 stats de ${H} : survécu, victoire, 1 provocation`, JSON.stringify(s1));
    const sc = await compteurs(uu[C]);
    check(dl(s0[C], sc, 'mj.cachecache.victoires.chercheur') === 0 && dl(s0[C], sc, 'mj.cachecache.role.chercheur') === 1, `C2 stats de ${C} : chercheur sans victoire`, JSON.stringify(sc));
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'C2', 2400, 1500);
    for (const x of bots) await quit(x);
  } finally { await remettre(); }
};

S.C3 = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 10, 'duree-secondes': 240 });
  try {
    const names = ['Fuir1', 'Fuir2', 'Fuir3'];
    const { bots, avant } = await preparer(names, ['Fuir3']);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'manoir', 13);
    check(/^leqg:partie_cachecache_/.test(arena || ''), 'C3 partie lancée');
    const { chercheurs, cacheurs } = await roles(bots, r0);
    if (chercheurs.length !== 1) { check(false, 'C3 un chercheur'); return; }
    let ch = chercheurs[0]; const C = ch.username;
    for (const b of cacheurs) { try { b.closeWindow(b.currentWindow); } catch (e) { /* rien */ } }
    await waitFor(() => !aEffet(C, 'blindness'), 20000, 300);
    await sleep(1500);
    // le chercheur se déconnecte : un cacheur devient chercheur
    const t0 = reperes(cacheurs);
    await quit(ch);
    check(await waitFor(() => cacheurs.some((b) => b.titres.slice(-4).some((t) => /Les chercheurs sont partis/.test(t))), 5000), 'C3 le chercheur part : un cacheur devient chercheur (titre)');
    const elu = cacheurs.find((b) => b.titres.slice(-4).some((t) => /Les chercheurs sont partis/.test(t)));
    const autre = cacheurs.find((b) => b !== elu);
    check(elu && autre && said(autre, new RegExp(`Les chercheurs sont partis : ${elu.username} cherche maintenant\\.`), t0[autre.username]), 'C3 l\'autre l\'apprend : « Les chercheurs sont partis : … cherche maintenant. »', autre && autre.inbox.slice(t0[autre.username]).join(' | '));
    if (!elu || !autre) return;
    check(!aEffet(elu.username, 'invisibility') && /sword/.test(slotId(elu.username, 0) || '') && porte(elu.username, 'chest') === 'leather_chestplate', 'C3 le nouveau chercheur : visible, épée, tenue');
    ch = await join(C);
    await sleep(1500);
    check(dim(C) === 'minecraft:overworld', 'C3 reconnexion : le chercheur parti est en survie', dim(C));
    comparerSurvie(C, avant[C], 'C3');
    check(dim(elu.username) === arena && dim(autre.username) === arena, 'C3 la partie continue pour les deux autres');
    // le nouveau chercheur rentre en survie : le cacheur gagne (les chercheurs sont partis)
    const t2 = autre.inbox.length;
    await retour(elu);
    check(await saidSoon(autre, /Les cacheurs gagnent ! Les chercheurs sont partis\./, t2, 6000), 'C3 /survie du nouveau chercheur : « Les cacheurs gagnent ! Les chercheurs sont partis. »', autre.inbox.slice(t2).join(' | '));
    check(said(autre, new RegExp(`${elu.username} et ${C} ont quitté la partie\\.|${C} et ${elu.username} ont quitté la partie\\.`), t2), 'C3 récapitulatif : « … ont quitté la partie. »', autre.inbox.slice(t2).join(' | '));
    comparerSurvie(elu.username, avant[elu.username], 'C3');
    await waitFor(() => dim(autre.username) === 'leqg:minijeux', 25000, 500);
    propreAuSalon(autre.username, 'C3');
    await retour(autre);
    comparerSurvie(autre.username, avant[autre.username], 'C3');
    await sleep(3000);
    check(arenaDirs().length === 0, 'C3 arène supprimée');
    // à deux : le cacheur s'en va pendant la chasse
    const duo = [ch, elu];
    // leur survie a avancé depuis (effets qui s'écoulent en survie) : un nouvel état « avant »
    for (const b of duo) avant[b.username] = { etat: etat(b.username, `${b.username}-avant2`), nbt: nbt(b.username, `${b.username}-avant2`) };
    for (const x of duo) await depart(x);
    const r1 = reperes(duo);
    await lancer(duo, 'village', 77);
    const rr = await roles(duo, r1);
    if (rr.chercheurs.length !== 1 || rr.cacheurs.length !== 1) { check(false, 'C3b rôles'); return; }
    try { rr.cacheurs[0].closeWindow(rr.cacheurs[0].currentWindow); } catch (e) { /* rien */ }
    await waitFor(() => !aEffet(rr.chercheurs[0].username, 'blindness'), 20000, 300);
    const t3 = rr.chercheurs[0].inbox.length;
    await retour(rr.cacheurs[0]);
    check(await saidSoon(rr.chercheurs[0], /Les chercheurs gagnent ! Les cacheurs sont partis\./, t3, 6000), 'C3b le cacheur part : « Les chercheurs gagnent ! Les cacheurs sont partis. »', rr.chercheurs[0].inbox.slice(t3).join(' | '));
    await waitFor(() => dim(rr.chercheurs[0].username) === 'leqg:minijeux', 25000, 500);
    await retour(rr.chercheurs[0]);
    for (const b of duo) comparerSurvie(b.username, avant[b.username], 'C3b');
    await sleep(3000);
    check(arenaDirs().length === 0, 'C3b arène supprimée');
    check(pending().length === 0, 'C3 coffres rendus');
    for (const x of [ch, elu, autre]) await quit(x);
  } finally { await remettre(); }
};

S.C4 = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 10 });
  try {
    const names = ['Crash1', 'Crash2', 'Crash3'];
    const { bots, avant } = await preparer(names, names);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'manoir', 21);
    const { chercheurs, cacheurs } = await roles(bots, r0);
    for (const b of cacheurs) { try { b.closeWindow(b.currentWindow); } catch (e) { /* rien */ } }
    check(chercheurs.length === 1 && await waitFor(() => !aEffet(chercheurs[0].username, 'blindness'), 20000, 300), 'C4 la chasse a commencé');
    check(await waitFor(() => cacheurs.some((b) => niveau(b.username) === 1), 8000, 300), 'C4 un cacheur figé (vrai bloc)');
    rcon('save-all flush');
    await sleep(2500);
    const dirs = arenaDirs();
    kill9();
    check(dirs.length === 1, 'C4 arène sur le disque au moment du plantage', `${arena} ${dirs.join(', ')}`);
    start();
    check(arenaDirs().length === 0, 'C4 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
    check(/ancienne arène supprimée/.test(logText()), 'C4 « 1 ancienne arène supprimée » dans la console');
    const again = [];
    for (const n of names) again.push(await join(n));
    await sleep(1500);
    for (const n of names) {
      check(dim(n) === 'minecraft:overworld', `C4 ${n} en survie à la connexion`);
      comparerSurvie(n, avant[n], 'C4');
    }
    check(pending().length === 0, 'C4 coffres rendus, plus aucun en cours');
    for (const x of again) await quit(x);
  } finally { await remettre(); }
};

S.C5 = async () => {
  const names = ['Carte1', 'Carte2'];
  const { bots, avant } = await preparer(names);
  const v = await join('Regard1');
  await settle('Regard1', 300);
  for (const x of [...bots, v]) await depart(x);
  const noms = { village: 'Le Village du QG', manoir: 'Le Manoir hanté', entrepot: "L'Entrepôt du QG" };
  for (const carte of ['village', 'manoir', 'entrepot']) {
    const l0 = logText().length;
    const r0 = reperes(bots);
    const arena = await lancer(bots, carte, 100 + carte.length);
    check(/^leqg:partie_cachecache_/.test(arena || ''), `C5 ${carte} : arène créée`, arena);
    const { chercheurs, cacheurs } = await roles(bots, r0);
    for (const b of cacheurs) { try { b.closeWindow(b.currentWindow); } catch (e) { /* rien */ } }
    check(chercheurs.length === 1 && cacheurs.length === 1, `C5 ${carte} : un chercheur, un cacheur`);
    check(said(bots[0], new RegExp(`Carte : ${noms[carte]}\\.`), r0[bots[0].username]), `C5 ${carte} : « ${noms[carte]} » annoncée`, bots[0].inbox.slice(r0[bots[0].username]).join(' | '));
    const log = logText().slice(l0);
    check(!/état.* de bloc inconnu|bloc illisible|ornement non posé/.test(log), `C5 ${carte} : aucun bloc inconnu, illisible ou ornement raté`, (log.match(/.*(inconnu|illisible|non posé).*/g) || []).slice(0, 3).join(' | '));
    if (chercheurs.length === 1) {
      const pc = pos(chercheurs[0].username); const ph = pos(cacheurs[0].username);
      check(pc && ph && pc.y < ph.y - 10, `C5 ${carte} : chercheur dans la salle d'attente, sous le cacheur`, `${pc && pc.y} ${ph && ph.y}`);
      // le mur invisible : des barrières tout autour de la carte (à 42 ou 44 blocs du centre), au-dessus du décor
      const mur = (x, z) => [72, 78, 84].some((y) => /Test passed/.test(rcon(`execute in ${arena} if block ${x} ${y} ${z} minecraft:barrier`)));
      const g = [42, 44].find((n) => mur(n, 0));
      check(g && mur(-g, 0) && mur(0, g) && mur(0, -g) && mur(g, g - 3), `C5 ${carte} : un mur invisible tout autour`, String(g));
    }
    v.chat('/qg regarder');
    await waitFor(() => dim('Regard1') === arena, 8000, 300);
    check(dim('Regard1') === arena && mode('Regard1') === 3, `C5 ${carte} : /qg regarder`, `${dim('Regard1')} ${mode('Regard1')}`);
    const tz = bots.map((b) => b.inbox.length);
    rcon('leqg minijeux arreter tout');
    await waitFor(() => [...names, 'Regard1'].every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), `C5 ${carte} : arrêt par l'admin, retour au salon`);
    check(bots.every((b, i) => said(b, /Partie arrêtée avant la chasse : rien n'est compté\./, tz[i])), `C5 ${carte} : arrêtée avant la chasse, « rien n'est compté »`, bots.map((b, i) => b.inbox.slice(tz[i]).join(' | ')).join(' || '));
    for (const n of names) propreAuSalon(n, `C5 ${carte}`);
    await sleep(2500);
  }
  check(arenaDirs().length === 0, 'C5 arènes supprimées');
  for (const x of [...bots, v]) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'C5', 3000, 2000);
  for (const x of [...bots, v]) await quit(x);
};

S.C6 = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 10, 'duree-secondes': 60 });
  try {
    const { bots, avant } = await preparer(['Solo1']);
    const [a] = bots;
    const u = uuidOf('Solo1');
    const s0 = await compteurs(u);
    await depart(a);
    const tq = a.inbox.length;
    a.chat('/qg rejoindre cachecache');
    await sleep(1000);
    check(said(a, /Il manque encore 3 joueurs\./, tq), 'C6 seul dans la file : il manque 3 joueurs', a.inbox.slice(tq).join(' | '));
    rcon('leqg minijeux lancer cachecache 5 entrepot');
    await waitFor(() => /^leqg:partie_cachecache_/.test(dim('Solo1') || ''), 40000, 400);
    const t0 = a.inbox.length;
    check(await saidSoon(a, /visite de la carte\. Essaie les déguisements/, t0, 20000), 'C6 « visite de la carte »', a.inbox.slice(t0).join(' | '));
    check(a.titres.some((t) => /Visite de la carte/.test(t)), 'C6 titre « Visite de la carte »');
    check(await waitFor(() => a.fenetres.length > 0, 4000), 'C6 seul aussi : le menu des déguisements s\'ouvre à l\'arrivée');
    try { a.closeWindow(a.currentWindow); } catch (e) { /* rien */ }
    await sleep(300);
    check(slotId('Solo1', 1) === null && slotId('Solo1', 8), 'C6 en visite : pas de corne, le déguisement en main', `${slotId('Solo1', 1)} ${slotId('Solo1', 8)}`);
    // clic droit sur le bloc en main : le menu
    a.setQuickBarSlot(8);
    await sleep(400);
    const nf = a.fenetres.length;
    a.activateItem(); await sleep(200); a.deactivateItem();
    check(await waitFor(() => a.fenetres.length > nf, 3000), 'C6 clic droit sur le déguisement : le menu s\'ouvre');
    if (a.fenetres.length > nf) {
      const ta = a.actionBars.length;
      await a.clickWindow(9 + 2, 0, 0);
      check(await barreSoon(a, /Te voilà déguisé en/, ta, 3000), 'C6 nouveau déguisement choisi');
      try { a.closeWindow(a.currentWindow); } catch (e) { /* rien */ }
    }
    a.setQuickBarSlot(0);
    check(await waitFor(() => niveau('Solo1') === 1, 8000, 300), 'C6 immobile : un vrai bloc');
    check(await saidSoon(a, /Visite terminée : \d+ secondes? passées? en vrai bloc\./, t0, 90000), 'C6 « Visite terminée : … en vrai bloc. »', a.inbox.slice(t0).join(' | '));
    await waitFor(() => dim('Solo1') === 'leqg:minijeux', 25000, 500);
    propreAuSalon('Solo1', 'C6');
    await sleep(3000);
    check(!said(a, /Une revanche/, t0), 'C6 visite : pas de revanche proposée');
    const s1 = await compteurs(u);
    check(!(s1['mj.cachecache.role.cacheur'] > (s0['mj.cachecache.role.cacheur'] || 0)), 'C6 visite : aucune stat', JSON.stringify(s1));
    await retour(a);
    comparerSurvie('Solo1', avant.Solo1, 'C6');
    await quit(a);
  } finally { await remettre(); }
};

S.C7 = async () => {
  const names = Array.from({ length: 15 }, (_, i) => `Foule${i + 1}`);
  const bots = [];
  for (const n of names) { bots.push(await join(n)); await settle(n, 200); }
  for (const x of bots) await depart(x, 12000);
  const r0 = reperes(bots);
  const l0 = logText().length;
  const arena = await lancer(bots, 'village', 999);
  check(/^leqg:partie_cachecache_/.test(arena || ''), 'C7 arène à 15 joueurs', arena);
  const { chercheurs, cacheurs } = await roles(bots, r0, 40000);
  check(chercheurs.length === 2 && cacheurs.length === 13, 'C7 deux chercheurs, treize cacheurs', `${chercheurs.length} ${cacheurs.length}`);
  for (const b of cacheurs) { try { b.closeWindow(b.currentWindow); } catch (e) { /* rien */ } }
  const cases = new Set(cacheurs.map((b) => { const p = pos(b.username); return p ? `${Math.floor(p.x)},${Math.floor(p.z)}` : '?'; }));
  check(cases.size === 13, 'C7 des départs distincts', [...cases].join(' '));
  check(await waitFor(() => cacheurs.filter((b) => niveau(b.username) === 1).length >= 10, 12000, 500), 'C7 la plupart des cacheurs se figent', cacheurs.map((b) => niveau(b.username)).join(''));
  check(await waitFor(() => chercheurs.every((b) => !aEffet(b.username, 'blindness')), 60000, 500), 'C7 la chasse commence');
  await sleep(3000);
  rcon('leqg minijeux arreter tout');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 40000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'C7 arrêt : tous au salon');
  check(names.every((n) => !aEffet(n, 'invisibility')), 'C7 plus personne d\'invisible');
  const log = logText().slice(l0);
  check(!/Cache-cache : erreur|Exception|\tat fr\.leqg/.test(log), 'C7 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  for (const x of bots) await retour(x);
  await sleep(3000);
  check(arenaDirs().length === 0, 'C7 arène supprimée');
  check(pending().length === 0, 'C7 coffres rendus');
  for (const x of bots) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  C8 : contre-vérification sceptique (2.10.0)
// ════════════════════════════════════════════════════════════
const idPartie = (arena) => { const m = (arena || '').match(/partie_(cachecache_\d+)$/); return m ? m[1] : null; };
const finVraie = /Les cacheurs gagnent|Les chercheurs gagnent/;

/** C8a : à deux, le chercheur se déconnecte pendant le temps pour se cacher : partie arrêtée, rien n'est compté. */
S.C8a = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 30 });
  try {
    const names = ['ScA1', 'ScA2'];
    const { bots, avant } = await preparer(names);
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const l0 = logText().length;
    await lancer(bots, 'village', 81);
    const { chercheurs, cacheurs } = await roles(bots, r0);
    check(chercheurs.length === 1 && cacheurs.length === 1, 'C8a un chercheur, un cacheur');
    if (chercheurs.length !== 1 || cacheurs.length !== 1) return;
    const ch = chercheurs[0]; const ca = cacheurs[0];
    try { ca.closeWindow(ca.currentWindow); } catch (e) { /* rien */ }
    await sleep(2000);
    const t = ca.inbox.length; const tt = ca.titres.length;
    await quit(ch);
    check(await saidSoon(ca, /Plus aucun chercheur avant la chasse : la partie s'arrête, rien n'est compté\./, t, 6000), 'C8a « Plus aucun chercheur avant la chasse : … rien n\'est compté. »', ca.inbox.slice(t).join(' | '));
    check(await saidSoon(ca, /partie arrêtée\./, t, 6000), 'C8a la partie est arrêtée', ca.inbox.slice(t).join(' | '));
    check(await saidSoon(ca, /Partie arrêtée avant la chasse : rien n'est compté\./, t, 4000), 'C8a bilan « rien n\'est compté »');
    check(!said(ca, finVraie, t) && !ca.titres.slice(tt).some((x) => finVraie.test(x)), 'C8a pas de « Les cacheurs gagnent ! » (pas une vraie partie)', ca.inbox.slice(t).join(' | '));
    await waitFor(() => dim(ca.username) === 'leqg:minijeux', 25000, 500);
    propreAuSalon(ca.username, 'C8a');
    const s1 = await compteurs(uu[ca.username]);
    check(dl(s0[ca.username], s1, 'mj.cachecache.parties') === 0 && dl(s0[ca.username], s1, 'mj.cachecache.victoires') === 0
      && dl(s0[ca.username], s1, 'mj.cachecache.victoires.cacheur') === 0 && dl(s0[ca.username], s1, 'mj.cachecache.role.cacheur') === 0,
    'C8a aucune stat (ni partie, ni victoire)', JSON.stringify(s1));
    const log = logText().slice(l0);
    check(/Cache-cache arrêté avant la chasse \(plus aucun chercheur\)/.test(log), 'C8a journal du serveur : arrêté avant la chasse');
    check(!/Cache-cache : erreur|Exception|\tat fr\.leqg/.test(log), 'C8a aucune erreur', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
    await sleep(3000);
    check(arenaDirs().length === 0, 'C8a arène supprimée');
    // le chercheur revient : sa survie, identique
    const back = await join(ch.username);
    await waitFor(() => dim(ch.username) === 'minecraft:overworld', 8000, 300);
    comparerSurvie(ch.username, avant[ch.username], 'C8a', 3000, 2000);
    await retour(ca);
    comparerSurvie(ca.username, avant[ca.username], 'C8a', 3000, 2000);
    check(pending().length === 0, 'C8a coffres rendus');
    await quit(back); await quit(ca);
  } finally { await remettre(); }
};

/**
 * C8b : à trois (et un spectateur), le chercheur rentre en survie pendant le temps pour se cacher : le cacheur promu
 * attend dans la salle, aveuglé, sans épée (il ne voit pas où les autres se cachent) ; à la chasse, il sort avec son
 * épée. Un cacheur sur un tapis : « Pas ici ». Le spectateur reparti au salon revoit les pseudos (équipe retirée).
 */
S.C8b = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 45 });
  try {
    const names = ['ScB1', 'ScB2', 'ScB3'];
    const { bots, avant } = await preparer(names);
    const v = await join('ScVue');
    await settle('ScVue', 300);
    for (const x of [...bots, v]) await depart(x);
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'manoir', 82);
    const { chercheurs, cacheurs } = await roles(bots, r0);
    check(chercheurs.length === 1 && cacheurs.length === 2, 'C8b un chercheur, deux cacheurs');
    if (chercheurs.length !== 1 || cacheurs.length !== 2) return;
    for (const b of cacheurs) { try { b.closeWindow(b.currentWindow); } catch (e) { /* rien */ } }
    const ch = chercheurs[0];
    // le spectateur reçoit l'équipe des pseudos cachés
    v.chat('/qg regarder');
    await waitFor(() => dim('ScVue') === arena, 8000, 300);
    check(await waitFor(() => v.teams && v.teams.cc_cache, 5000, 200), 'C8b le spectateur : pseudos cachés pendant la partie');
    // un cacheur sur un tapis : il ne peut pas devenir un bloc, on le lui dit
    const tap = cacheurs[0]; const T = tap.username;
    await waitFor(() => niveau(T) === 1, 8000, 300);
    const c = caseDe(T);
    // il bouge d'abord (sinon, posé à 1/16 de bloc au-dessus, il n'a « pas bougé » et reste un vrai bloc)
    const ailleurs = placeLibre(arena, c) || { x: c.x + 0.5, y: c.y + 3, z: c.z + 0.5 };
    rcon(`execute in ${arena} run tp ${T} ${ailleurs.x} ${ailleurs.y} ${ailleurs.z}`);
    await waitFor(() => niveau(T) === 0, 4000, 200);
    rcon(`execute in ${arena} run setblock ${c.x} ${c.y} ${c.z} minecraft:red_carpet`,
      `execute in ${arena} run tp ${T} ${c.x + 0.5} ${c.y + 0.0625} ${c.z + 0.5}`);
    const ta = tap.actionBars.length;
    check(await barreSoon(tap, /Pas ici : il faut une case vide, sur un sol plein/, ta, 9000), 'C8b sur un tapis : « Pas ici : il faut une case vide, sur un sol plein… »', tap.actionBars.slice(ta).join(' | '));
    check(niveau(T) === 0, 'C8b sur un tapis : pas un vrai bloc (niveau 0)', String(niveau(T)));
    const xp = Number((rcon(`data get entity ${T} XpP`).match(/: ([\d.]+)f?$/m) || [])[1]);
    check(xp < 0.05, 'C8b sur un tapis : la barre d\'expérience ne se remplit pas', String(xp));
    rcon(`execute in ${arena} run setblock ${c.x} ${c.y} ${c.z} minecraft:air`, `execute in ${arena} run tp ${T} ${c.x + 0.5} ${c.y} ${c.z + 0.5}`);
    check(await waitFor(() => niveau(T) === 1, 8000, 300), 'C8b le tapis retiré : il devient un vrai bloc');
    // le chercheur rentre en survie pendant le temps pour se cacher
    const autre = cacheurs[1];
    const ti = autre.inbox.length;
    const tp = cacheurs.map((b) => b.inbox.length);
    check(await retour(ch), 'C8b le chercheur rentre en survie (/survie) pendant le temps pour se cacher');
    check(await waitFor(() => cacheurs.some((b, i) => said(b, /Tu es chercheur\./, tp[i])), 6000, 200), 'C8b un cacheur est promu chercheur');
    const promu = cacheurs.find((b, i) => said(b, /Tu es chercheur\./, tp[i]));
    if (promu) {
      const P = promu.username;
      const resteCacheur = cacheurs.find((b) => b !== promu);
      await sleep(1000);
      check(aEffet(P, 'blindness') && aEffet(P, 'slowness'), 'C8b le promu attend aveuglé et ralenti, comme un chercheur', effets(P));
      const pp = pos(P); const pr = pos(resteCacheur.username);
      check(pp && pr && pp.y < pr.y - 10, 'C8b le promu est dans la salle d\'attente (sous la carte)', `${pp && pp.y} ${pr && pr.y}`);
      check(slotId(P, 0) === null && porte(P, 'chest') === 'leather_chestplate', 'C8b le promu : pas d\'épée avant la chasse, la tenue rouge', `${slotId(P, 0)} ${porte(P, 'chest')}`);
      check(!aEffet(P, 'invisibility') && !hasItem(P, 'minecraft:goat_horn'), 'C8b le promu n\'est plus déguisé (visible, plus de corne)', effets(P));
      check(said(resteCacheur, new RegExp(`Les chercheurs sont partis : ${P} cherche maintenant\\.`), resteCacheur === autre ? ti : tp[cacheurs.indexOf(resteCacheur)]), 'C8b les autres sont prévenus');
      // la chasse : il sort, avec son épée
      check(await waitFor(() => !aEffet(P, 'blindness'), 40000, 500), 'C8b à la chasse, le promu sort de la salle');
      await sleep(1000);
      check(slotId(P, 0) === 'iron_sword' && pos(P) && pos(P).y > 55, 'C8b le promu a son épée, sur la carte', `${slotId(P, 0)} ${JSON.stringify(pos(P))}`);
    }
    // le spectateur part : il revoit les pseudos (l'équipe est retirée de son tableau)
    v.chat('/qg quitter');
    await waitFor(() => dim('ScVue') === 'leqg:minijeux', 8000, 300);
    check(await waitFor(() => !(v.teams && v.teams.cc_cache), 5000, 200), 'C8b le spectateur reparti au salon : plus d\'équipe « pseudos cachés »');
    rcon('leqg minijeux arreter tout');
    await waitFor(() => cacheurs.every((b) => dim(b.username) === 'leqg:minijeux'), 30000, 500);
    for (const b of cacheurs) propreAuSalon(b.username, 'C8b');
    await sleep(3000);
    check(arenaDirs().length === 0, 'C8b arène supprimée');
    comparerSurvie(ch.username, avant[ch.username], 'C8b', 3000, 2000);
    for (const b of cacheurs) { await retour(b); comparerSurvie(b.username, avant[b.username], 'C8b', 3000, 2000); }
    await retour(v);
    check(pending().length === 0, 'C8b coffres rendus (spectateur compris)');
    for (const x of [...bots, v]) await quit(x);
  } finally { await remettre(); }
};

/** C8c : deux parties en même temps, un `leqg reload` au milieu, l'une arrêtée : l'autre continue, intacte. */
S.C8c = async () => {
  const names = ['ScC1', 'ScC2', 'ScC3', 'ScC4'];
  const { bots, avant } = await preparer(names);
  for (const x of bots) await depart(x);
  const l0 = logText().length;
  const A = bots.slice(0, 2); const B = bots.slice(2);
  const rA = reperes(A);
  const arenaA = await lancer(A, 'village', 83);
  const rB = reperes(B);
  const arenaB = await lancer(B, 'entrepot', 84);
  check(arenaA && arenaB && arenaA !== arenaB, 'C8c deux arènes distinctes', `${arenaA} ${arenaB}`);
  const ra = await roles(A, rA); const rb = await roles(B, rB);
  check(ra.chercheurs.length === 1 && rb.chercheurs.length === 1, 'C8c chaque partie a son chercheur');
  for (const b of [...ra.cacheurs, ...rb.cacheurs]) { try { b.closeWindow(b.currentWindow); } catch (e) { /* rien */ } }
  check(said(A[0], /Carte : Le Village du QG\./, rA[A[0].username]) && !said(A[0], /Entrepôt/, rA[A[0].username]), 'C8c les joueurs de A n\'entendent que leur partie');
  const hA = ra.cacheurs[0].username; const hB = rb.cacheurs[0].username;
  check(await waitFor(() => niveau(hA) === 1 && niveau(hB) === 1, 10000, 300), 'C8c un vrai bloc dans chaque partie');
  rcon('leqg reload');
  await sleep(2500);
  check(niveau(hA) === 1 && niveau(hB) === 1 && aEffet(hA, 'invisibility') && aEffet(hB, 'invisibility'), 'C8c après leqg reload : les deux parties continuent (cacheurs figés, invisibles)');
  const id = idPartie(arenaA);
  check(/1 partie arrêtée/.test(rcon(`leqg minijeux arreter ${id}`)), `C8c arrêt de la seule partie A (${id})`);
  await waitFor(() => A.every((b) => dim(b.username) === 'leqg:minijeux'), 30000, 500);
  for (const b of A) propreAuSalon(b.username, 'C8c A');
  check(B.every((b) => dim(b.username) === arenaB) && aEffet(hB, 'invisibility') && niveau(hB) === 1, 'C8c la partie B continue, intacte (cacheur invisible et figé)');
  check(rb.chercheurs.every((b) => aEffet(b.username, 'blindness')) || rb.chercheurs.every((b) => slotId(b.username, 0) === 'iron_sword'), 'C8c le chercheur de B est toujours dans son état');
  rcon('leqg minijeux arreter tout');
  await waitFor(() => B.every((b) => dim(b.username) === 'leqg:minijeux'), 30000, 500);
  for (const b of B) propreAuSalon(b.username, 'C8c B');
  await sleep(3000);
  check(arenaDirs().length === 0, 'C8c arènes supprimées');
  const log = logText().slice(l0);
  check(!/Cache-cache : erreur|Exception|\tat fr\.leqg/.test(log), 'C8c aucune erreur', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  for (const x of bots) { await retour(x); comparerSurvie(x.username, avant[x.username], 'C8c', 3000, 2000); }
  check(pending().length === 0, 'C8c coffres rendus');
  for (const x of bots) await quit(x);
};

/** C8d : départs pendant les résultats (déconnexion, /survie) : rien ne casse, la victoire est comptée, survies intactes. */
S.C8d = async () => {
  const remettre = await regler({ 'temps-pour-se-cacher-secondes': 10, 'duree-secondes': 60, 'bruit-toutes-les-secondes': 0 });
  try {
    const names = ['ScD1', 'ScD2'];
    const { bots, avant } = await preparer(names);
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const l0 = logText().length;
    await lancer(bots, 'entrepot', 85);
    const { chercheurs, cacheurs } = await roles(bots, r0);
    if (chercheurs.length !== 1 || cacheurs.length !== 1) { check(false, 'C8d un chercheur, un cacheur'); return; }
    const ch = chercheurs[0]; const ca = cacheurs[0];
    try { ca.closeWindow(ca.currentWindow); } catch (e) { /* rien */ }
    const t = ca.inbox.length;
    check(await saidSoon(ca, /Les cacheurs gagnent !/, t, 95000), 'C8d au temps : « Les cacheurs gagnent ! »');
    await sleep(500);
    // pendant les résultats : le cacheur se déconnecte, le chercheur rentre en survie
    await quit(ca);
    check(await retour(ch), 'C8d le chercheur rentre en survie pendant les résultats');
    comparerSurvie(ch.username, avant[ch.username], 'C8d', 3000, 2000);
    await sleep(8000);
    const log = logText().slice(l0);
    check(!/Cache-cache : erreur|Exception|\tat fr\.leqg/.test(log), 'C8d aucune erreur', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
    check(arenaDirs().length === 0, 'C8d arène supprimée');
    const back = await join(ca.username);
    await waitFor(() => dim(ca.username) === 'minecraft:overworld', 8000, 300);
    comparerSurvie(ca.username, avant[ca.username], 'C8d', 3000, 2000);
    const s1 = await compteurs(uu[ca.username], 'mj.cachecache.victoires.cacheur', (s0[ca.username]['mj.cachecache.victoires.cacheur'] || 0) + 1);
    check(dl(s0[ca.username], s1, 'mj.cachecache.victoires.cacheur') === 1 && dl(s0[ca.username], s1, 'mj.cachecache.survecu') === 1, 'C8d la victoire du cacheur est comptée (parti pendant les résultats)', JSON.stringify(s1));
    check(pending().length === 0, 'C8d coffres rendus');
    await quit(back); await quit(ch);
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
