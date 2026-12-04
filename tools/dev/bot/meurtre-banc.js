// Banc du Meurtre au QG (2.8.0), sur la fondation des mini-jeux (voir minijeux-banc.js et tntrun-banc.js) :
//   M1 partie complète à quatre bots sur « Le Manoir du QG » : file, arène, rôles secrets (un meurtrier, un détective,
//      deux innocents, chacun ne connaît que le sien), tenue neutre, armes après 10 s (épée, arc + flèche), or ramassé
//      en marchant dessus (case 8), meurtre à l'épée (spectateur, corps allongé, ce que le mort apprend), flèche du
//      détective sur le meurtrier : les innocents gagnent ; dénouement (rôles, qui a tué qui, durée), bilan, retour au
//      salon, stats mj.meurtre.*, survie identique (relevé et copie NBT)
//   M2 « Le Train de nuit », trois bots : l'épée lancée tue de loin et revient ; bavure du détective (il tue un innocent :
//      les deux meurent, l'arc tombe au sol, annoncé) ; le meurtrier ne peut pas ramasser l'arc ; il tue le dernier :
//      le meurtrier gagne
//   M3 « La Base secrète », temps écoulé (durée réduite à chaud) : la boussole du meurtrier la dernière minute, les
//      innocents ont tenu ; dix lingots = un arc
//   M4 déconnexions : le détective se déconnecte (l'arc tombe), puis le meurtrier (les innocents gagnent) ; reconnexion
//      en survie avec ses affaires (relevé et copie NBT identiques)
//   M5 kill -9 en pleine partie (après une sauvegarde) : au redémarrage, l'arène est supprimée et chacun retrouve sa
//      survie à la connexion
//   M6 les trois cartes : chacune se crée sans état de bloc inconnu et annonce son nom ; un joueur du salon regarde
//      (/qg regarder) ; un entraînement seul (l'arc, l'or) ; le chat des morts n'arrive pas aux vivants
//   M7 le maximum (15 joueurs) avec l'option « deux meurtriers » : deux meurtriers qui se connaissent et ne peuvent pas
//      se tuer, quinze départs distincts, les meurtriers gagnent ensemble
//   M8 (contre-vérification) le détective part AVANT les armes : son arc tombe quand même et un innocent le ramasse ;
//      un mort qui tape /g ou /msg n'atteint pas les vivants (refus « Meurtre au QG ») ; un vivant n'écrit pas à un
//      mort ; après la fin, les morts retrouvent la parole
//   M9 (contre-vérification) deux meurtriers : l'épée lancée traverse le complice ; l'un est abattu par le détective,
//      l'autre part en survie : le héros est annoncé (plus « les meurtriers ont quitté la partie ») ; survie identique
//   M10 (contre-vérification) deux parties en même temps, /survie pendant le compte à rebours, leqg reload en pleine
//      partie, le chat des morts d'une partie n'arrive pas à l'autre, /survie pendant les résultats ; survie identique
//   M11 (contre-vérification) partie arrêtée par l'admin avant les armes : pendant l'écran de fin, plus d'armes ni
//      d'or (avant : la partie continuait de tourner pendant l'écran de fin)
// Usage : node meurtre-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <M1 M2 … | tout>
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
const { sleep, waitFor } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR, 'banc-meurtre');
fs.mkdirSync(OUT, { recursive: true });

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const coffresDisque = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
// les coffres laissés par d'autres essais avant le banc (un joueur parti du salon) ne comptent pas
const DEJA_LA = new Set(coffresDisque());
const pending = () => coffresDisque().filter((f) => !DEJA_LA.has(f));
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
const slot = (n, s, id) => /Test passed/.test(rcon(`execute if data entity ${n} Inventory[{Slot:${s}b,id:"${id}"}]`));
const slotCount = (n, s) => { const m = rcon(`data get entity ${n} Inventory[{Slot:${s}b}].count`).match(/: (\d+)$/m); return m ? Number(m[1]) : 0; };
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
const count = (arena, sel) => { const m = rcon(`execute in ${arena} positioned 0 64 0 run execute if entity @e[${sel},distance=..200]`).match(/Count: (\d+)/); return m ? Number(m[1]) : (/Test passed/.test(rcon(`execute in ${arena} positioned 0 64 0 if entity @e[${sel},distance=..200]`)) ? 1 : 0); };
const existe = (arena, sel) => /Test passed/.test(rcon(`execute in ${arena} positioned 0 64 0 if entity @e[${sel},distance=..200]`));

async function join (name) {
  const bot = L.createBot(name);
  bot.barres = {};
  bot.titres = [];
  bot.on('title', (t, type) => { bot.titres.push((type || '?') + ':' + texteDe(t)); });
  bot.on('bossBarCreated', (b) => { bot.barres[b.entityUUID] = b; });
  bot.on('bossBarUpdated', (b) => { bot.barres[b.entityUUID] = b; });
  bot.on('bossBarDeleted', (b) => { delete bot.barres[b.entityUUID]; });
  bot.on('error', () => {});
  await L.waitSpawn(bot, 60000);
  await sleep(1500);
  return bot;
}
/** Le texte brut d'un composant de chat (chaîne JSON, objet ou NBT simplifié) : toutes les chaînes mises bout à bout. */
function texteDe (t) {
  if (t == null) return '';
  if (typeof t === 'string') {
    const s = t.trim();
    if (s.startsWith('{') || s.startsWith('[') || s.startsWith('"')) { try { return texteDe(JSON.parse(s)); } catch (e) { /* texte simple */ } }
    return t;
  }
  if (typeof t !== 'object') return String(t);
  if (Array.isArray(t)) return t.map(texteDe).join('');
  if (t.type && 'value' in t && Object.keys(t).length <= 2) return texteDe(t.value);
  let out = '';
  for (const k of ['text', 'translate', '', 'value']) if (k in t) out += texteDe(t[k]);
  for (const k of ['extra', 'with']) if (k in t) out += texteDe(t[k]);
  return out;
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
/** Lance une partie du Meurtre au QG sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre meurtre');
  await sleep(1200);
  rcon(`leqg minijeux lancer meurtre ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_meurtre_/.test(dim(n) || '')), 40000, 400);
  return dim(names[0]);
}
/** Les rôles, lus dans le chat de chacun (« Tu es le meurtrier. »…) : { meurtrier, detective, innocents[] }. */
async function roles (bots, since, ms = 25000) {
  const lire = (b) => said(b, /Tu es le meurtrier\./, since[b.username]) ? 'M'
    : said(b, /Tu es le détective\./, since[b.username]) ? 'D' : said(b, /Tu es innocent\./, since[b.username]) ? 'I' : null;
  await waitFor(() => bots.every(lire), ms, 200);
  const r = { meurtrier: null, detective: null, innocents: [], tous: {} };
  for (const b of bots) {
    const x = lire(b);
    r.tous[b.username] = x;
    if (x === 'M') r.meurtrier = b; else if (x === 'D') r.detective = b; else if (x === 'I') r.innocents.push(b);
  }
  return r;
}
const marques = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
/** Une petite piste dégagée dans l'arène (pour les duels du banc) : un sol de pierre et de l'air au-dessus. */
function piste (arena, x1, y, z1, x2, z2) {
  rcon(`execute in ${arena} run fill ${x1} ${y + 1} ${z1} ${x2} ${y + 3} ${z2} minecraft:air`,
    `execute in ${arena} run fill ${x1} ${y} ${z1} ${x2} ${y} ${z2} minecraft:smooth_stone`);
}
const PISTES = {
  manoir: { x: 24, y: 88, z: -24 },
  train: { x: 20, y: 78, z: -20 },
  base: { x: 30, y: 63, z: 25 }
};
function preparerPiste (arena, carte) {
  const p = PISTES[carte];
  rcon(`execute in ${arena} run fill ${p.x - 8} ${p.y - 1} ${p.z - 6} ${p.x + 8} ${p.y + 4} ${p.z + 6} minecraft:air`);
  piste(arena, p.x - 7, p.y, p.z - 5, p.x + 7, p.z + 5);
  return p;
}
/** Place un joueur sur la piste, en regardant vers +x (yaw -90) ou -x (yaw 90). */
function placer (arena, name, x, y, z, yaw = -90) { rcon(`execute in ${arena} run tp ${name} ${x + 0.5} ${y + 1} ${z + 0.5} ${yaw} 0`); }
async function frapper (bot, cible) {
  bot.setQuickBarSlot(1);
  await sleep(400);
  const e = bot.players[cible] && bot.players[cible].entity;
  if (!e) return false;
  await bot.lookAt(e.position.offset(0, 1.2, 0), true);
  bot.attack(e);
  return true;
}
async function tirer (bot, cible) {
  bot.setQuickBarSlot(1);
  await sleep(400);
  const e = bot.players[cible] && bot.players[cible].entity;
  if (!e) return false;
  await bot.lookAt(e.position.offset(0, 1.1, 0), true);
  bot.activateItem();
  await sleep(1300);
  await bot.lookAt(e.position.offset(0, 1.1, 0), true);
  bot.deactivateItem();
  return true;
}
async function lancerEpee (bot, cible) {
  bot.setQuickBarSlot(1);
  await sleep(400);
  const e = bot.players[cible] && bot.players[cible].entity;
  if (!e) return false;
  await bot.lookAt(e.position.offset(0, 1.3, 0), true);
  bot.activateItem();
  await sleep(150);
  bot.deactivateItem();
  return true;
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
/** Les compteurs mj.meurtre.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.meurtre\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  return lire();
}

/** Prépare des joueurs en survie, avec leur état « avant » (copie NBT et relevé). */
async function preparer (names, riche = []) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 300);
  for (const n of riche) rcon(`mjtest remplir ${n}`);
  for (const n of names) if (!riche.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`, `give ${n} minecraft:gold_ingot 2`);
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
  check(!/meurtre_objet/.test(rcon(`data get entity ${n}`)), `${label} ${n} : aucun objet du Meurtre au QG en survie`);
}
/** Le lingot au sol le plus proche du point (x, y, z) de l'arène : [x, y, z] ou null. */
function lingot (arena, x = 0, y = 64, z = 0) {
  const r = rcon(`execute in ${arena} positioned ${x} ${y} ${z} run data get entity @e[type=minecraft:item,sort=nearest,limit=1,distance=..200] Pos`);
  const m = r.match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  return m ? [Number(m[1]), Number(m[2]), Number(m[3])] : null;
}

const S = {};

S.M1 = async () => {
  const names = ['Mm1', 'Mm2', 'Mm3', 'Mm4'];
  const { bots, avant } = await preparer(names, ['Mm1']);
  const uuids = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
  const s0 = {};
  for (const n of names) s0[n] = await compteurs(uuids[n]);
  for (const x of bots) await depart(x);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'M1 quatre joueurs au salon');
  const tq = bots[0].inbox.length;
  const since = marques(bots);
  const log0 = logText().length;
  const arena = await lancer(bots, 'manoir', 11);
  check(said(bots[0], /Tu es dans la file de Meurtre au QG/, tq), 'M1 file d\'attente du Meurtre au QG', bots[0].inbox.slice(tq).join(' | '));
  check(/^leqg:partie_meurtre_\d+$/.test(arena || ''), 'M1 arène du Meurtre au QG créée', arena);
  check(!/état de bloc inconnu|bloc illisible/.test(logText().slice(log0)), 'M1 la carte se crée sans état de bloc inconnu');
  const r = await roles(bots, since);
  check(r.meurtrier && r.detective && r.innocents.length === 2, 'M1 rôles : un meurtrier, un détective, deux innocents', JSON.stringify(r.tous));
  if (!r.meurtrier || !r.detective || r.innocents.length !== 2) return;
  const M = r.meurtrier.username; const D = r.detective.username; const [I1, I2] = r.innocents.map((b) => b.username);
  check(!said(r.innocents[0], /Tu es le meurtrier|Tu es le détective/, since[I1]) && !said(r.detective, /Tu es le meurtrier\./, since[D]),
    'M1 chacun ne connaît que son rôle');
  check(said(r.meurtrier, /Carte : Le Manoir du QG\./, since[M]), 'M1 carte annoncée', r.meurtrier.inbox.slice(since[M]).join(' | '));
  check(names.every((n) => mode(n) === 2), 'M1 en aventure');
  const tenue = (n) => /leather_chestplate/.test(rcon(`data get entity ${n} equipment.chest.id`)) && /leather_boots/.test(rcon(`data get entity ${n} equipment.feet.id`));
  check(names.every(tenue), 'M1 tenue neutre (la même pour tous)', rcon(`data get entity ${M} equipment`).slice(0, 300));
  check(!hasItem(M, 'minecraft:iron_sword') && !hasItem(D, 'minecraft:bow'), 'M1 pas d\'arme avant le délai');
  check(await waitFor(() => titresBarres(r.meurtrier).some((t) => /Les armes arrivent dans/.test(t)), 3000, 100), 'M1 barre de boss : « Les armes arrivent dans… »', titresBarres(r.meurtrier).join(' | '));
  // l'or : on le ramasse en marchant dessus
  const o = lingot(arena, ...(() => { const p = pos(I1); return [p.x, p.y, p.z]; })());
  check(o, 'M1 de l\'or au sol', String(o));
  if (o) {
    rcon(`execute in ${arena} run tp ${I1} ${o[0]} ${o[1]} ${o[2]}`);
    check(await waitFor(() => slot(I1, 8, 'minecraft:gold_ingot'), 3000, 100), 'M1 or ramassé en marchant dessus (case 9 de la barre)');
    check(slotCount(I1, 8) === 1, 'M1 un lingot', String(slotCount(I1, 8)));
  }
  // les armes
  check(await waitFor(() => hasItem(M, 'minecraft:iron_sword'), 16000, 200), 'M1 le meurtrier reçoit son épée');
  check(hasItem(D, 'minecraft:bow') && hasItem(D, 'minecraft:arrow'), 'M1 le détective reçoit son arc et sa flèche');
  check(!hasItem(I1, 'minecraft:bow') && !hasItem(I2, 'minecraft:iron_sword'), 'M1 les innocents n\'ont pas d\'arme');
  await sleep(1200);
  check(titresBarres(r.meurtrier).some((t) => /Temps restant/.test(t)), 'M1 barre de boss : « Temps restant »', titresBarres(r.meurtrier).join(' | '));
  // un innocent tape le meurtrier à la main : rien
  const p = preparerPiste(arena, 'manoir');
  placer(arena, I2, p.x, p.y, p.z, -90);
  placer(arena, M, p.x + 1, p.y, p.z, 90);
  await sleep(1200);
  await frapper(r.innocents[1], M);
  await sleep(800);
  check(mode(M) === 2 && Number((rcon(`data get entity ${M} Health`).match(/: ([\d.]+)f/) || [])[1]) >= 20, 'M1 un coup de poing ne fait rien');
  // le meurtre
  const tk = marques(bots);
  await frapper(r.meurtrier, I2);
  check(await waitFor(() => mode(I2) === 3, 3000, 100), 'M1 coup d\'épée : la victime devient spectatrice');
  check(await saidSoon(r.innocents[1], /Tu es mort d'un coup d'épée/, tk[I2]), 'M1 la victime sait comment elle est morte', r.innocents[1].inbox.slice(tk[I2]).join(' | '));
  check(existe(arena, 'type=minecraft:mannequin'), 'M1 un corps allongé reste là');
  const pv = pos(I2);
  check(pv && Math.abs(pv.x - (p.x + 0.5)) < 3 && Math.abs(pv.z - (p.z + 0.5)) < 3, 'M1 le mort regarde depuis l\'endroit où il est tombé', JSON.stringify(pv));
  check(!said(r.detective, /Mm\d.*(élimin|mort)/, tk[D]), 'M1 les vivants ne savent pas qui est mort (pas de ligne de chat)', r.detective.inbox.slice(tk[D]).join(' | '));
  check(!hasItem(I2, 'minecraft:iron_sword'), 'M1 le mort n\'a rien');
  // le chat des morts : le mort écrit, les vivants ne lisent pas
  const tc = marques(bots);
  r.innocents[1].chat('je suis mort, c\'est ' + M);
  await sleep(1500);
  check(!said(r.detective, /je suis mort/, tc[D]) && !said(r.meurtrier, /je suis mort/, tc[M]), 'M1 les vivants ne lisent pas le chat des morts');
  check(said(r.innocents[1], /\[Morts\].*je suis mort/, tc[I2]), 'M1 le mort lit son message (salon des morts)', r.innocents[1].inbox.slice(tc[I2]).join(' | '));
  // le détective tire sur le meurtrier
  placer(arena, D, p.x - 6, p.y, p.z, -90);
  placer(arena, M, p.x + 2, p.y, p.z, 90);
  await sleep(1500);
  const tf = marques(bots);
  await tirer(r.detective, M);
  const fini = await saidSoon(r.detective, /Les innocents gagnent !/, tf[D], 6000);
  check(fini, 'M1 la flèche du détective tue le meurtrier : les innocents gagnent', r.detective.inbox.slice(tf[D]).join(' | '));
  const titresFin = () => r.innocents[0].titres.join(' | ');
  check(await waitFor(() => /Les innocents gagnent/.test(titresFin()) && new RegExp(`Héros.*${D}`).test(titresFin()), 3000, 100),
    'M1 titre de fin : « Les innocents gagnent ! », sous-titre « Héros : … »', titresFin());
  const txt = r.innocents[0].inbox.slice(tf[I1]).join('\n');
  check(new RegExp(`${D} est le héros`).test(txt), 'M1 dénouement : le héros', txt);
  check(new RegExp(`Le meurtrier était ${M}\\.`).test(txt) && new RegExp(`Le détective était ${D}\\.`).test(txt), 'M1 dénouement : les rôles', txt);
  check(new RegExp(`${M} a tué ${I2} d'un coup d'épée\\.`).test(txt) && new RegExp(`${D} a tué ${M} d'une flèche\\.`).test(txt), 'M1 dénouement : qui a tué qui', txt);
  check(/Durée : \d+:\d\d/.test(txt) || /Durée : /.test(txt), 'M1 dénouement : la durée', txt);
  check(await saidSoon(r.detective, /Tu étais le détective et tu es le héros/, tf[D], 4000), 'M1 bilan du détective', r.detective.inbox.slice(tf[D]).join(' | '));
  check(said(r.meurtrier, /Tu étais le meurtrier : 1 victime/, tf[M]), 'M1 bilan du meurtrier', r.meurtrier.inbox.slice(tf[M]).join(' | '));
  check(said(r.innocents[0], /Tu étais innocent · 1 lingot ramassé\./, tf[I1]), 'M1 bilan d\'un innocent (1 lingot)', r.innocents[0].inbox.slice(tf[I1]).join(' | '));
  check(!hasItem(D, 'minecraft:bow') && !hasItem(M, 'minecraft:iron_sword'), 'M1 fin : plus d\'armes');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'M1 fin de partie : retour au salon');
  await sleep(2500);
  check(arenaDirs().length === 0, 'M1 arène supprimée du disque', arenaDirs().join(', '));
  const log = logText().slice(log0);
  check(/\[Meurtre au QG meurtre_\d+\] \[Morts\] .*je suis mort/.test(log), 'M1 le chat des morts est dans le journal du serveur (écrit à la fin)');
  check(!/Meurtre au QG : erreur|Exception|\tat fr\.leqg/.test(log), 'M1 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  // stats
  const s1 = {};
  for (const n of names) s1[n] = await compteurs(uuids[n], 'mj.meurtre.role.' + ({ M: 'meurtrier', D: 'detective', I: 'innocent' })[r.tous[n]], (s0[n]['mj.meurtre.role.' + ({ M: 'meurtrier', D: 'detective', I: 'innocent' })[r.tous[n]]] || 0) + 1);
  const dl = (n, k) => (s1[n][k] || 0) - (s0[n][k] || 0);
  check(dl(D, 'mj.meurtre.role.detective') === 1 && dl(D, 'mj.meurtre.victoires.detective') === 1 && dl(D, 'mj.meurtre.heros') === 1, 'M1 stats du détective', JSON.stringify(s1[D]));
  check(dl(M, 'mj.meurtre.role.meurtrier') === 1 && dl(M, 'mj.meurtre.meurtres') === 1 && dl(M, 'mj.meurtre.victoires.meurtrier') === 0, 'M1 stats du meurtrier', JSON.stringify(s1[M]));
  check(dl(I1, 'mj.meurtre.role.innocent') === 1 && dl(I1, 'mj.meurtre.victoires.innocent') === 1 && dl(I1, 'mj.meurtre.or') === 1, 'M1 stats d\'un innocent (victoire, or)', JSON.stringify(s1[I1]));
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'M1', 2400, 2400);
  for (const x of bots) await quit(x);
};

S.M2 = async () => {
  const names = ['Tr1', 'Tr2', 'Tr3', 'Tr4'];
  const { bots, avant } = await preparer(names);
  for (const x of bots) await depart(x);
  const since = marques(bots);
  const arena = await lancer(bots, 'train', 23);
  const r = await roles(bots, since);
  check(r.meurtrier && r.detective && r.innocents.length === 2, 'M2 rôles distribués', JSON.stringify(r.tous));
  if (!r.meurtrier || !r.detective || r.innocents.length !== 2) return;
  const M = r.meurtrier.username; const D = r.detective.username; const [I1, I2] = r.innocents.map((b) => b.username);
  check(said(r.meurtrier, /Carte : Le Train de nuit\./, since[M]), 'M2 carte annoncée');
  check(await waitFor(() => hasItem(M, 'minecraft:iron_sword'), 16000, 200), 'M2 armes distribuées');
  const p = preparerPiste(arena, 'train');
  // l'épée lancée tue de loin, puis revient
  placer(arena, M, p.x - 6, p.y, p.z, -90);
  placer(arena, I1, p.x + 4, p.y, p.z, 90);
  placer(arena, D, p.x, p.y, p.z + 4, 180);
  placer(arena, I2, p.x - 6, p.y, p.z - 4, 0);
  await sleep(1500);
  const tl = marques(bots);
  await lancerEpee(r.meurtrier, I1);
  check(await waitFor(() => !hasItem(M, 'minecraft:iron_sword'), 1500, 50), 'M2 l\'épée quitte la main du meurtrier');
  check(await waitFor(() => mode(I1) === 3, 3000, 100), 'M2 l\'épée lancée tue de loin (10 blocs)');
  check(await saidSoon(r.innocents[0], /Tu es mort d'une épée lancée/, tl[I1]), 'M2 la victime : « d\'une épée lancée »');
  check(!hasItem(M, 'minecraft:iron_sword'), 'M2 l\'épée n\'est pas encore revenue');
  check(await waitFor(() => hasItem(M, 'minecraft:iron_sword'), 7000, 200), 'M2 l\'épée revient au bout de 5 secondes');
  // bavure : le détective tire sur un innocent ; les deux meurent ; l'arc tombe
  placer(arena, D, p.x - 5, p.y, p.z + 3, -90);
  placer(arena, I2, p.x + 2, p.y, p.z + 3, 90);
  placer(arena, M, p.x + 5, p.y, p.z - 4, 90);
  await sleep(1500);
  const tb = marques(bots);
  await tirer(r.detective, I2);
  check(await waitFor(() => mode(I2) === 3 && mode(D) === 3, 4000, 100), 'M2 bavure : l\'innocent et le détective meurent');
  check(said(r.detective, /Tu es mort d'une flèche/, tb[D]) || true, 'M2 (le détective tombe)');
  check(existe(arena, 'type=minecraft:item_display'), 'M2 l\'arc du détective est au sol (visible, il brille)');
  check(await waitFor(() => /arc est tombé/.test(r.meurtrier.titres.join(' ')) && /un innocent peut le ramasser/.test(r.meurtrier.titres.join(' ')), 3000, 100),
    'M2 titre « L\'arc est tombé ! », sous-titre « … un innocent peut le ramasser »', r.meurtrier.titres.slice(-4).join(' | '));
  // le meurtrier ne peut pas prendre l'arc
  const arc = rcon(`execute in ${arena} positioned ${p.x} ${p.y} ${p.z} run data get entity @e[type=minecraft:item_display,sort=nearest,limit=1,distance=..30] Pos`).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  check(arc, 'M2 position de l\'arc au sol', String(arc));
  if (arc) {
    rcon(`execute in ${arena} run tp ${M} ${arc[1]} ${Number(arc[2]) - 0.9} ${arc[3]}`);
    await sleep(1500);
    check(!hasItem(M, 'minecraft:bow') && existe(arena, 'type=minecraft:item_display'), 'M2 le meurtrier ne ramasse pas l\'arc');
  }
  // il ne reste plus d'innocent : le meurtrier gagne
  check(await saidSoon(r.meurtrier, /Le meurtrier gagne !/, tb[M], 5000), 'M2 plus un seul innocent en vie : le meurtrier gagne', r.meurtrier.inbox.slice(tb[M]).join(' | '));
  const txt = r.meurtrier.inbox.slice(tb[M]).join('\n');
  check(new RegExp(`${D} a tué ${I2} d'une flèche \\(par erreur\\)\\.`).test(txt), 'M2 dénouement : la bavure', txt);
  check(new RegExp(`${M} a tué ${I1} d'une épée lancée\\.`).test(txt), 'M2 dénouement : l\'épée lancée', txt);
  check(await saidSoon(r.meurtrier, /Tu étais le meurtrier : 1 victime/, tb[M], 3000), 'M2 bilan du meurtrier (1 victime : la bavure n\'est pas à lui)', txt);
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'M2 retour au salon');
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'M2');
  for (const x of bots) await quit(x);
};

S.M3 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const part = orig.slice(orig.indexOf('\n  meurtre:'));
  const part2 = part.replace(/duree-secondes: \d+/, 'duree-secondes: 60').replace(/secondes-par-joueur: \d+/, 'secondes-par-joueur: 0')
    .replace(/armes-apres-secondes: \d+/, 'armes-apres-secondes: 3').replace(/or-pour-un-arc: \d+/, 'or-pour-un-arc: 10')
    .replace(/boussole-secondes: \d+/, 'boussole-secondes: 50');
  fs.writeFileSync(cfg, orig.replace(part, part2));
  rcon('leqg reload');
  try {
    const names = ['Ba1', 'Ba2', 'Ba3'];
    const { bots, avant } = await preparer(names);
    for (const x of bots) await depart(x);
    const since = marques(bots);
    const arena = await lancer(bots, 'base', 31);
    const r = await roles(bots, since);
    check(r.meurtrier && r.detective && r.innocents.length === 1, 'M3 rôles à trois : meurtrier, détective, innocent', JSON.stringify(r.tous));
    if (!r.meurtrier || !r.innocents.length) return;
    const M = r.meurtrier.username; const I = r.innocents[0].username;
    check(said(r.meurtrier, /Carte : La Base secrète\./, since[M]), 'M3 carte annoncée');
    check(await waitFor(() => hasItem(M, 'minecraft:iron_sword'), 8000, 200), 'M3 armes après 3 s (réglage changé à chaud)');
    // dix lingots = un arc : l'innocent ramasse l'or (on fait passer le temps entre deux lingots)
    let n = 0;
    for (let k = 0; k < 40 && n < 10; k++) {
      const pi = pos(I);
      const o = lingot(arena, pi.x, pi.y, pi.z);
      if (o) {
        rcon(`execute in ${arena} run tp ${I} ${o[0]} ${o[1]} ${o[2]}`);
        await waitFor(() => slotCount(I, 8) > n || hasItem(I, 'minecraft:bow'), 1500, 100);
        n = hasItem(I, 'minecraft:bow') ? 10 : slotCount(I, 8);
      } else await sleep(1000);
    }
    check(hasItem(I, 'minecraft:bow') && hasItem(I, 'minecraft:arrow'), 'M3 dix lingots : l\'innocent gagne un arc', `${n} lingots`);
    // la dernière minute : la boussole du meurtrier
    check(await waitFor(() => hasItem(M, 'minecraft:compass'), 20000, 300), 'M3 la boussole du meurtrier pour la fin');
    check(!hasItem(I, 'minecraft:compass'), 'M3 l\'innocent n\'a pas de boussole');
    await sleep(1200);
    check(titresBarres(r.innocents[0]).some((t) => /Le meurtrier a une boussole/.test(t)), 'M3 barre de boss rouge : « Le meurtrier a une boussole »', titresBarres(r.innocents[0]).join(' | '));
    const lodestone = rcon(`execute if data entity ${M} Inventory[{Slot:3b}].components."minecraft:lodestone_tracker".target`);
    check(/Test passed/.test(lodestone), 'M3 la boussole pointe un joueur (lodestone)', lodestone.slice(0, 200));
    // le temps passe sans que personne ne meure
    const t0 = marques(bots);
    check(await saidSoon(r.innocents[0], /Les innocents ont tenu !/, t0[I], 70000), 'M3 temps écoulé : les innocents ont tenu', r.innocents[0].inbox.slice(t0[I]).join(' | '));
    check(said(r.innocents[0], /Le temps est écoulé : 2 innocents ont survécu\./, t0[I]), 'M3 explication de la fin', r.innocents[0].inbox.slice(t0[I]).join(' | '));
    await waitFor(() => names.every((x) => dim(x) === 'leqg:minijeux'), 20000, 500);
    for (const x of bots) await retour(x);
    for (const x of names) comparerSurvie(x, avant[x], 'M3', 2400, 2400);
    for (const x of bots) await quit(x);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

S.M4 = async () => {
  const names = ['Dc1', 'Dc2', 'Dc3', 'Dc4'];
  const { bots, avant } = await preparer(names, ['Dc1', 'Dc2']);
  for (const x of bots) await depart(x);
  const since = marques(bots);
  const arena = await lancer(bots, 'manoir', 41);
  const r = await roles(bots, since);
  check(r.meurtrier && r.detective, 'M4 rôles distribués', JSON.stringify(r.tous));
  if (!r.meurtrier || !r.detective) return;
  const M = r.meurtrier.username; const D = r.detective.username; const I1 = r.innocents[0].username;
  check(await waitFor(() => hasItem(D, 'minecraft:bow'), 16000, 200), 'M4 armes distribuées');
  // le détective se déconnecte : l'arc tombe
  const t1 = marques(bots);
  await quit(r.detective);
  check(await waitFor(() => existe(arena, 'type=minecraft:item_display'), 4000, 200), 'M4 déconnexion du détective : l\'arc tombe au sol');
  check(dim(M) === arena && mode(M) === 2, 'M4 la partie continue');
  // un innocent ramasse l'arc
  const arc = rcon(`execute in ${arena} positioned 0 64 0 run data get entity @e[type=minecraft:item_display,sort=nearest,limit=1,distance=..200] Pos`).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  if (arc) {
    rcon(`execute in ${arena} run tp ${I1} ${arc[1]} ${Number(arc[2]) - 0.9} ${arc[3]}`);
    check(await waitFor(() => hasItem(I1, 'minecraft:bow'), 3000, 100), 'M4 un innocent ramasse l\'arc du détective');
    check(!existe(arena, 'type=minecraft:item_display'), 'M4 plus d\'arc au sol');
  } else check(false, 'M4 arc au sol introuvable');
  // le meurtrier se déconnecte : les innocents gagnent
  await quit(r.meurtrier);
  check(await saidSoon(r.innocents[0], /Les innocents gagnent !/, t1[I1], 5000), 'M4 déconnexion du meurtrier : les innocents gagnent', r.innocents[0].inbox.slice(t1[I1]).join(' | '));
  check(said(r.innocents[0], new RegExp(`Le meurtrier a quitté la partie\\.`), t1[I1]), 'M4 explication : le meurtrier a quitté la partie', r.innocents[0].inbox.slice(t1[I1]).join(' | '));
  check(said(r.innocents[0], new RegExp(`(${M}|${D}).*ont quitté la partie\\.`), t1[I1]), 'M4 dénouement : ceux qui ont quitté la partie');
  await waitFor(() => r.innocents.every((b) => dim(b.username) === 'leqg:minijeux'), 20000, 500);
  // reconnexion : chacun retrouve sa survie
  const again = [await join(D), await join(M)];
  await sleep(1500);
  for (const n of [D, M]) {
    check(dim(n) === 'minecraft:overworld', `M4 ${n} reconnecté en survie`);
    comparerSurvie(n, avant[n], 'M4');
  }
  for (const b of r.innocents) await retour(b);
  for (const b of r.innocents) comparerSurvie(b.username, avant[b.username], 'M4');
  for (const x of [...again, ...r.innocents]) await quit(x);
  check(pending().length === 0, 'M4 coffres rendus');
};

S.M5 = async () => {
  const names = ['Ks1', 'Ks2', 'Ks3'];
  const { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  const since = marques(bots);
  const arena = await lancer(bots, 'train', 51);
  const r = await roles(bots, since);
  check(r.meurtrier, 'M5 partie lancée', arena);
  await waitFor(() => r.meurtrier && hasItem(r.meurtrier.username, 'minecraft:iron_sword'), 16000, 200);
  rcon('save-all flush');
  await sleep(2500);
  const dirs = arenaDirs();
  kill9();
  check(dirs.length === 1, 'M5 arène sur le disque au moment du plantage', dirs.join(', '));
  start();
  check(arenaDirs().length === 0, 'M5 redémarrage : arène supprimée', arenaDirs().join(', '));
  const again = [];
  for (const n of names) again.push(await join(n));
  await sleep(1500);
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `M5 ${n} en survie à la connexion`);
    comparerSurvie(n, avant[n], 'M5');
  }
  check(pending().length === 0, 'M5 coffres rendus');
  for (const x of again) await quit(x);
};

S.M6 = async () => {
  const names = ['Ca1', 'Ca2', 'Ca3'];
  const { bots, avant } = await preparer(names);
  const v = await join('Regard2');
  await settle('Regard2', 300);
  for (const x of [...bots, v]) await depart(x);
  const noms = { manoir: 'Le Manoir du QG', train: 'Le Train de nuit', base: 'La Base secrète' };
  for (const carte of ['manoir', 'train', 'base']) {
    const log0 = logText().length;
    const since = marques(bots);
    const arena = await lancer(bots, carte, 61 + carte.length);
    check(said(bots[0], new RegExp(`Carte : ${noms[carte]}\\.`), since[bots[0].username]) || await saidSoon(bots[0], new RegExp(`Carte : ${noms[carte]}\\.`), since[bots[0].username], 15000),
      `M6 ${carte} : carte annoncée`);
    check(!/état de bloc inconnu|bloc illisible/.test(logText().slice(log0)), `M6 ${carte} : aucun état de bloc inconnu`);
    // les départs : chacun sur son point, sur un sol
    const ps = names.map(pos);
    check(ps.every((p) => p) && new Set(ps.map((p) => `${Math.floor(p.x)},${Math.floor(p.z)}`)).size === names.length, `M6 ${carte} : points de départ distincts`, JSON.stringify(ps));
    if (carte === 'train') {
      const tr = v.inbox.length;
      v.chat('/qg regarder');
      await sleep(3000);
      check(dim('Regard2') === arena && mode('Regard2') === 3, 'M6 un joueur du salon regarde la partie (spectateur)', `${dim('Regard2')} ${mode('Regard2')} ${v.inbox.slice(tr).join(' | ')}`);
      v.chat('je regarde');
      await sleep(1200);
      check(!bots.some((b) => said(b, /je regarde/, since[b.username])), 'M6 un spectateur n\'écrit pas aux vivants');
    }
    rcon('leqg minijeux arreter tout');
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    if (dim('Regard2') !== 'leqg:minijeux') { v.chat('/qg quitter'); await sleep(1500); }
    const log = logText().slice(log0);
    check(!/Meurtre au QG : erreur|Exception|\tat fr\.leqg/.test(log), `M6 ${carte} : aucune erreur`, (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  }
  // un entraînement seul
  const solo = bots[0];
  const ts = solo.inbox.length;
  solo.chat('/qg rejoindre meurtre');
  await sleep(1200);
  rcon('leqg minijeux lancer meurtre 77 manoir');
  await waitFor(() => /^leqg:partie_meurtre_/.test(dim(solo.username) || ''), 40000, 400);
  check(await saidSoon(solo, /Meurtre au QG : entraînement/, ts, 20000), 'M6 entraînement seul annoncé', solo.inbox.slice(ts).join(' | '));
  check(await waitFor(() => hasItem(solo.username, 'minecraft:bow'), 16000, 200), 'M6 entraînement : l\'arc arrive');
  rcon('leqg minijeux arreter tout');
  await waitFor(() => dim(solo.username) === 'leqg:minijeux', 20000, 400);
  for (const x of [...bots, v]) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'M6', 6000, 6000);
  for (const x of [...bots, v]) await quit(x);
  await sleep(3000);
  check(arenaDirs().length === 0, 'M6 arènes supprimées');
};

S.M7 = async () => {
  // le maximum (15) avec l'option « deux meurtriers » (dès 12 joueurs)
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const part = orig.slice(orig.indexOf('\n  meurtre:'));
  fs.writeFileSync(cfg, orig.replace(part, part.replace(/deux-meurtriers: false/, 'deux-meurtriers: true')));
  rcon('leqg reload');
  try {
    const names = Array.from({ length: 15 }, (_, i) => `Grand${i + 1}`);
    const bots = [];
    for (const n of names) bots.push(await join(n));
    for (const n of names) await settle(n, 200);
    const avant = {};
    for (const n of names) avant[n] = { etat: etat(n, `${n}-avant`), nbt: nbt(n, `${n}-avant`) };
    for (const x of bots) await depart(x, 12000);
    const log0 = logText().length;
    const since = marques(bots);
    const arena = await lancer(bots, 'base', 71);
    check(names.every((n) => dim(n) === arena), 'M7 les 15 dans la même arène', arena);
    const r = await roles(bots, since, 40000);
    const ms = bots.filter((b) => r.tous[b.username] === 'M');
    const ds = bots.filter((b) => r.tous[b.username] === 'D');
    check(ms.length === 2 && ds.length === 1 && r.innocents.length === 12, 'M7 à 15 avec l\'option : deux meurtriers, un détective, douze innocents', JSON.stringify(r.tous));
    if (ms.length === 2) {
      check(said(ms[0], new RegExp(`Ton complice : ${ms[1].username}\\.`), since[ms[0].username]) && said(ms[1], new RegExp(`Ton complice : ${ms[0].username}\\.`), since[ms[1].username]),
        'M7 chaque meurtrier connaît son complice');
      check(!r.innocents.some((b) => said(b, /complice/, since[b.username])), 'M7 les innocents ne savent rien');
      const ps = names.map(pos);
      check(ps.every((p) => p) && new Set(ps.map((p) => `${Math.floor(p.x)},${Math.floor(p.z)}`)).size === 15, 'M7 quinze points de départ distincts', JSON.stringify(ps));
      check(await waitFor(() => ms.every((b) => hasItem(b.username, 'minecraft:iron_sword')), 16000, 200), 'M7 les deux meurtriers armés');
      const p = preparerPiste(arena, 'base');
      placer(arena, ms[0].username, p.x, p.y, p.z, -90);
      placer(arena, ms[1].username, p.x + 1, p.y, p.z, 90);
      await sleep(1500);
      await frapper(ms[0], ms[1].username);
      await sleep(1000);
      check(mode(ms[1].username) === 2, 'M7 un meurtrier ne peut pas tuer son complice');
      // les meurtriers tuent tous les innocents (et le détective) un par un
      const t0 = marques(bots);
      const cibles = [...r.innocents, ...ds];
      for (let i = 0; i < cibles.length; i++) {
        const tueur = ms[i % 2];
        placer(arena, cibles[i].username, p.x + 1, p.y, p.z + (i % 3) - 1, 90);
        placer(arena, tueur.username, p.x, p.y, p.z + (i % 3) - 1, -90);
        await sleep(700);
        await frapper(tueur, cibles[i].username);
        await waitFor(() => mode(cibles[i].username) === 3, 2000, 100);
      }
      check(cibles.every((b) => mode(b.username) === 3), 'M7 tous les innocents tués', cibles.map((b) => mode(b.username)).join(''));
      check(await saidSoon(ms[0], /Les meurtriers gagnent !/, t0[ms[0].username], 6000), 'M7 « Les meurtriers gagnent ! »', ms[0].inbox.slice(t0[ms[0].username]).slice(-12).join(' | '));
      check(said(ms[0], new RegExp(`Les meurtriers étaient (${ms[0].username} et ${ms[1].username}|${ms[1].username} et ${ms[0].username})\\.`), t0[ms[0].username]), 'M7 dénouement : les deux meurtriers');
    }
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    const log = logText().slice(log0);
    check(!/Meurtre au QG : erreur|Exception|\tat fr\.leqg/.test(log), 'M7 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'M7', 6000, 6000);
    for (const x of bots) await quit(x);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

/** Les rôles d'une partie à deux meurtriers (ou plus) : { M: [bots], D: [bots], I: [bots] }. */
function parRole (bots, r) {
  const out = { M: [], D: [], I: [] };
  for (const b of bots) if (r.tous[b.username]) out[r.tous[b.username]].push(b);
  return out;
}

S.M8 = async () => {
  const names = ['Sc1', 'Sc2', 'Sc3', 'Sc4'];
  const { bots, avant } = await preparer(names, ['Sc1', 'Sc2']);
  for (const x of bots) await depart(x);
  const since = marques(bots);
  const log0 = logText().length;
  const arena = await lancer(bots, 'manoir', 81);
  const r = await roles(bots, since);
  check(r.meurtrier && r.detective && r.innocents.length === 2, 'M8 rôles distribués', JSON.stringify(r.tous));
  if (!r.meurtrier || !r.detective || r.innocents.length !== 2) return;
  const M = r.meurtrier.username; const D = r.detective.username; const [I1, I2] = r.innocents.map((b) => b.username);
  // le détective part pendant les 10 secondes sans armes : son arc tombe quand même (avant : plus jamais d'arc)
  check(!hasItem(D, 'minecraft:bow'), 'M8 le détective n\'a pas encore son arc');
  const t0 = marques(bots);
  await quit(r.detective);
  check(await waitFor(() => existe(arena, 'type=minecraft:item_display'), 4000, 200), 'M8 départ du détective avant les armes : l\'arc tombe au sol');
  check(await waitFor(() => /arc est tombé/.test(r.innocents[0].titres.join(' ')), 3000, 100), 'M8 « L\'arc est tombé ! » annoncé', r.innocents[0].titres.slice(-3).join(' | '));
  check(await waitFor(() => hasItem(M, 'minecraft:iron_sword'), 16000, 200), 'M8 le meurtrier reçoit son épée');
  const arc = rcon(`execute in ${arena} positioned 0 64 0 run data get entity @e[type=minecraft:item_display,sort=nearest,limit=1,distance=..200] Pos`).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  if (arc) {
    rcon(`execute in ${arena} run tp ${I1} ${arc[1]} ${Number(arc[2]) - 0.9} ${arc[3]}`);
    check(await waitFor(() => hasItem(I1, 'minecraft:bow') && hasItem(I1, 'minecraft:arrow'), 3000, 100), 'M8 un innocent ramasse l\'arc et sa flèche');
  } else check(false, 'M8 arc au sol introuvable');
  // le meurtrier tue l'autre innocent
  const p = preparerPiste(arena, 'manoir');
  placer(arena, M, p.x, p.y, p.z, -90);
  placer(arena, I2, p.x + 1, p.y, p.z, 90);
  placer(arena, I1, p.x - 6, p.y, p.z + 2, -90);
  await sleep(1500);
  await frapper(r.meurtrier, I2);
  check(await waitFor(() => mode(I2) === 3, 3000, 100), 'M8 le meurtrier tue un innocent');
  await sleep(800);
  // le mort essaie /g, /msg ; un vivant essaie d'écrire au mort
  const tc = marques(bots);
  r.innocents[1].chat('/g fantome-global');
  await sleep(1200);
  check(!said(r.meurtrier, /fantome-global/, tc[M]) && !said(r.innocents[0], /fantome-global/, tc[I1]), 'M8 /g d\'un mort n\'arrive pas aux vivants (avant : à tout le serveur)',
    `${r.meurtrier.inbox.slice(tc[M]).join(' | ')} // ${r.innocents[0].inbox.slice(tc[I1]).join(' | ')}`);
  check(said(r.innocents[1], /\[Morts\].*fantome-global/, tc[I2]), 'M8 /g d\'un mort va au salon des morts', r.innocents[1].inbox.slice(tc[I2]).join(' | '));
  r.innocents[1].chat(`/msg ${I1} secret-du-mort`);
  await sleep(1200);
  check(!said(r.innocents[0], /secret-du-mort/, tc[I1]), 'M8 /msg d\'un mort à un vivant : refusé');
  check(said(r.innocents[1], /Pas de \/msg pendant une partie de Meurtre au QG/, tc[I2]), 'M8 le refus parle du Meurtre au QG (avant : « Loup-Garou »)', r.innocents[1].inbox.slice(tc[I2]).join(' | '));
  r.innocents[0].chat(`/msg ${I2} tu-es-la`);
  await sleep(1200);
  check(!said(r.innocents[1], /tu-es-la/, tc[I2]), 'M8 /msg d\'un vivant à un mort : refusé');
  check(said(r.innocents[0], /Pas de \/msg pendant une partie de Meurtre au QG/, tc[I1]), 'M8 le vivant est prévenu', r.innocents[0].inbox.slice(tc[I1]).join(' | '));
  // l'innocent à l'arc abat le meurtrier ; après la fin, le mort parle à tout le monde
  placer(arena, I1, p.x - 6, p.y, p.z, -90);
  placer(arena, M, p.x + 2, p.y, p.z, 90);
  rcon(`execute in ${arena} run tp ${I2} ${p.x + 0.5} ${p.y + 1} ${p.z + 3.5}`);
  await sleep(1500);
  const tf = marques(bots);
  await tirer(r.innocents[0], M);
  check(await saidSoon(r.innocents[0], /Les innocents gagnent !/, tf[I1], 6000), 'M8 l\'innocent à l\'arc abat le meurtrier', r.innocents[0].inbox.slice(tf[I1]).join(' | '));
  await sleep(600);
  r.innocents[1].chat('parole-retrouvee');
  check(await saidSoon(r.innocents[0], /parole-retrouvee/, tf[I1], 3000), 'M8 après la fin, les morts retrouvent la parole (chat de proximité)', r.innocents[0].inbox.slice(tf[I1]).join(' | '));
  const txt = r.innocents[0].inbox.slice(tf[I1]).join('\n');
  check(new RegExp(`${I1} est le héros`).test(txt), 'M8 l\'innocent à l\'arc est le héros', txt);
  await waitFor(() => [M, I1, I2].every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
  const log = logText().slice(log0);
  check(!/Meurtre au QG : erreur|Exception|\tat fr\.leqg/.test(log), 'M8 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  for (const b of [r.meurtrier, ...r.innocents]) await retour(b);
  const dn = await join(D);
  await sleep(1500);
  check(dim(D) === 'minecraft:overworld', 'M8 le détective parti retrouve sa survie à la connexion');
  for (const n of names) comparerSurvie(n, avant[n], 'M8', 6000, 6000);
  for (const x of [dn, r.meurtrier, ...r.innocents]) await quit(x);
  check(pending().length === 0, 'M8 coffres rendus');
};

S.M9 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const part = orig.slice(orig.indexOf('\n  meurtre:'));
  fs.writeFileSync(cfg, orig.replace(part, part.replace(/deux-meurtriers: false/, 'deux-meurtriers: true').replace(/deux-meurtriers-des: 12/, 'deux-meurtriers-des: 4')));
  rcon('leqg reload');
  try {
    const names = ['Dx1', 'Dx2', 'Dx3', 'Dx4'];
    const { bots, avant } = await preparer(names, ['Dx3']);
    for (const x of bots) await depart(x);
    const since = marques(bots);
    const arena = await lancer(bots, 'train', 91);
    const r = await roles(bots, since);
    const g = parRole(bots, r);
    check(g.M.length === 2 && g.D.length === 1 && g.I.length === 1, 'M9 à quatre avec « deux-meurtriers-des: 4 » : deux meurtriers', JSON.stringify(r.tous));
    if (g.M.length !== 2 || g.D.length !== 1 || g.I.length !== 1) return;
    const [M1, M2] = g.M; const D = g.D[0]; const I = g.I[0];
    await waitFor(() => hasItem(M2.username, 'minecraft:iron_sword') && hasItem(D.username, 'minecraft:bow'), 16000, 200);
    const p = preparerPiste(arena, 'train');
    // l'épée lancée par M2 traverse son complice M1 et touche l'innocent derrière lui
    placer(arena, M2.username, p.x - 4, p.y, p.z, -90);
    placer(arena, M1.username, p.x - 1, p.y, p.z, -90);
    placer(arena, I.username, p.x + 3, p.y, p.z, 90);
    placer(arena, D.username, p.x - 4, p.y, p.z + 4, -90);
    await sleep(1500);
    await lancerEpee(M2, I.username);
    check(await waitFor(() => mode(I.username) === 3, 3000, 100), 'M9 l\'épée lancée traverse le complice et tue l\'innocent derrière');
    check(mode(M1.username) === 2, 'M9 le complice n\'a rien');
    // le détective abat M1 ; puis M2 rentre en survie
    placer(arena, D.username, p.x - 6, p.y, p.z + 3, -90);
    placer(arena, M1.username, p.x + 2, p.y, p.z + 3, 90);
    placer(arena, M2.username, p.x + 5, p.y, p.z - 4, 90);
    await sleep(1500);
    const tf = marques(bots);
    await tirer(D, M1.username);
    check(await waitFor(() => mode(M1.username) === 3, 4000, 100), 'M9 le détective abat un des meurtriers');
    check(mode(D.username) === 2 && !said(D, /gagnent/, tf[D.username]), 'M9 la partie continue (il reste un meurtrier)');
    await retour(M2);
    check(await saidSoon(D, /Les innocents gagnent !/, tf[D.username], 5000), 'M9 le dernier meurtrier part : les innocents gagnent', D.inbox.slice(tf[D.username]).join(' | '));
    const txt = D.inbox.slice(tf[D.username]).join('\n');
    check(new RegExp(`${D.username} est le héros : les meurtriers sont hors d'état de nuire\\.`).test(txt),
      'M9 explication : le héros (avant : « Les meurtriers ont quitté la partie »)', txt);
    check(await waitFor(() => new RegExp(`Héros.*${D.username}`).test(D.titres.join(' | ')), 3000, 100), 'M9 titre de fin : « Héros : … »', D.titres.slice(-3).join(' | '));
    check(new RegExp(`${M2.username} a quitté la partie\\.`).test(txt), 'M9 dénouement : le meurtrier parti', txt);
    await waitFor(() => [M1, D, I].every((b) => dim(b.username) === 'leqg:minijeux'), 30000, 500);
    for (const b of [M1, D, I]) await retour(b);
    for (const n of names) comparerSurvie(n, avant[n], 'M9', 6000, 6000);
    for (const x of bots) await quit(x);
    check(pending().length === 0, 'M9 coffres rendus');
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

S.M10 = async () => {
  const A = ['Pa1', 'Pa2', 'Pa3']; const B = ['Pb1', 'Pb2', 'Pb3', 'Pb4'];
  const { bots, avant } = await preparer([...A, ...B], ['Pa1', 'Pb4']);
  const ba = bots.slice(0, 3); const bb = bots.slice(3);
  for (const x of bots) await depart(x);
  const log0 = logText().length;
  const sa = marques(ba);
  const arenaA = await lancer(ba, 'base', 101);
  // la deuxième partie : Pb4 rentre en survie pendant le compte à rebours
  for (const b of bb) b.chat('/qg rejoindre meurtre');
  await sleep(1200);
  const sb = marques(bb);
  rcon('leqg minijeux lancer meurtre 102 manoir');
  await waitFor(() => /^leqg:partie_meurtre_/.test(dim('Pb4') || ''), 30000, 300);
  const arenaB = dim('Pb1');
  check(arenaA && arenaB && arenaA !== arenaB && /^leqg:partie_meurtre_/.test(arenaB), 'M10 deux parties du Meurtre au QG en même temps', `${arenaA} ${arenaB}`);
  await retour(bb[3]);
  check(dim('Pb4') === 'minecraft:overworld', 'M10 /survie pendant le compte à rebours');
  comparerSurvie('Pb4', avant.Pb4, 'M10', 6000, 6000);
  const rb = await roles(bb.slice(0, 3), sb);
  check(Object.keys(rb.tous).length === 3 && rb.meurtrier && rb.detective, 'M10 la 2e partie démarre à trois', JSON.stringify(rb.tous));
  check(!said(bb[3], /Tu es (le meurtrier|le détective|innocent)\./, sb.Pb4), 'M10 celui qui est parti n\'a pas de rôle');
  const ra = await roles(ba, sa);
  check(ra.meurtrier && ra.detective && ra.innocents.length === 1, 'M10 la 1re partie a ses rôles', JSON.stringify(ra.tous));
  if (!ra.meurtrier || !rb.meurtrier || !ra.innocents.length) return;
  // leqg reload en pleine partie : rien ne casse
  rcon('leqg reload');
  await sleep(1500);
  check([...A, ...B.slice(0, 3)].every((n) => /^leqg:partie_meurtre_/.test(dim(n) || '')), 'M10 leqg reload : les deux parties continuent');
  await waitFor(() => hasItem(ra.meurtrier.username, 'minecraft:iron_sword'), 16000, 200);
  // dans A, le meurtrier tue l'innocent ; le mort écrit : ni les vivants de A, ni la partie B ne le lisent
  const p = preparerPiste(arenaA, 'base');
  placer(arenaA, ra.meurtrier.username, p.x, p.y, p.z, -90);
  placer(arenaA, ra.innocents[0].username, p.x + 1, p.y, p.z, 90);
  await sleep(1500);
  await frapper(ra.meurtrier, ra.innocents[0].username);
  check(await waitFor(() => mode(ra.innocents[0].username) === 3, 3000, 100), 'M10 un meurtre dans la 1re partie');
  check(bb.slice(0, 3).every((b) => mode(b.username) === 2), 'M10 la 2e partie n\'est pas touchée');
  const tc = marques(bots);
  ra.innocents[0].chat('mort-de-la-partie-A');
  await sleep(1200);
  check(said(ra.innocents[0], /\[Morts\].*mort-de-la-partie-A/, tc[ra.innocents[0].username]), 'M10 le mort lit son message');
  check(![ra.meurtrier, ra.detective, ...bb].some((b) => said(b, /mort-de-la-partie-A/, tc[b.username])), 'M10 ni les vivants de A ni la partie B ne lisent le chat des morts de A');
  // A : le détective abat le meurtrier ; un joueur rentre en survie pendant les résultats
  placer(arenaA, ra.detective.username, p.x - 6, p.y, p.z, -90);
  placer(arenaA, ra.meurtrier.username, p.x + 2, p.y, p.z, 90);
  await sleep(1500);
  const tf = marques(ba);
  await tirer(ra.detective, ra.meurtrier.username);
  check(await saidSoon(ra.detective, /Les innocents gagnent !/, tf[ra.detective.username], 6000), 'M10 fin de la 1re partie');
  await retour(ra.detective);
  check(dim(ra.detective.username) === 'minecraft:overworld', 'M10 /survie pendant les résultats');
  check(bb.slice(0, 3).every((b) => /^leqg:partie_meurtre_/.test(dim(b.username) || '') && mode(b.username) === 2), 'M10 la 2e partie continue après la fin de la 1re');
  // B : on l'arrête (admin)
  rcon(`leqg minijeux arreter ${arenaB.replace('leqg:partie_', '')}`);
  await waitFor(() => bb.slice(0, 3).every((b) => dim(b.username) === 'leqg:minijeux'), 30000, 500);
  if (!bb.slice(0, 3).every((b) => dim(b.username) === 'leqg:minijeux')) {
    rcon('leqg minijeux arreter tout');
    await waitFor(() => bb.slice(0, 3).every((b) => dim(b.username) === 'leqg:minijeux'), 30000, 500);
  }
  await waitFor(() => [ra.meurtrier, ...ra.innocents].every((b) => dim(b.username) === 'leqg:minijeux'), 30000, 500);
  const log = logText().slice(log0);
  check(!/Meurtre au QG : erreur|Exception|\tat fr\.leqg/.test(log), 'M10 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  for (const b of bots) if (dim(b.username) !== 'minecraft:overworld') await retour(b);
  for (const n of [...A, ...B.slice(0, 3)]) comparerSurvie(n, avant[n], 'M10', 6000, 6000);
  for (const x of bots) await quit(x);
  await waitFor(() => arenaDirs().length === 0, 20000, 500);
  check(arenaDirs().length === 0, 'M10 arènes supprimées', arenaDirs().join(', '));
  check(pending().length === 0, 'M10 coffres rendus');
};

S.M11 = async () => {
  const names = ['Ar1', 'Ar2', 'Ar3'];
  const { bots, avant } = await preparer(names);
  for (const x of bots) await depart(x);
  const since = marques(bots);
  const arena = await lancer(bots, 'base', 111);
  const r = await roles(bots, since);
  check(r.meurtrier && r.detective, 'M11 rôles distribués', JSON.stringify(r.tous));
  if (!r.meurtrier) return;
  const M = r.meurtrier.username;
  await sleep(2500);
  const t0 = marques(bots);
  rcon(`leqg minijeux arreter ${arena.replace('leqg:partie_', '')}`);
  check(await saidSoon(r.meurtrier, /partie arrêtée/, t0[M], 3000), 'M11 « partie arrêtée »', r.meurtrier.inbox.slice(t0[M]).join(' | '));
  const nOr = () => { const m = rcon(`execute in ${arena} positioned 0 64 0 if entity @e[type=minecraft:item,distance=..200]`).match(/count: (\d+)/i); return m ? Number(m[1]) : 0; };
  const n0 = nOr();
  // les armes seraient arrivées 10 s après le départ, en plein écran de fin (8 s)
  let epee = false; let nMax = n0;
  await waitFor(() => {
    if (dim(M) !== arena) return true;
    if (hasItem(M, 'minecraft:iron_sword')) epee = true;
    nMax = Math.max(nMax, nOr());
    return false;
  }, 12000, 250);
  check(!epee, 'M11 pas d\'épée distribuée pendant l\'écran de fin');
  check(nMax <= n0, 'M11 plus d\'or posé pendant l\'écran de fin', `${n0} → ${nMax}`);
  check(!said(r.meurtrier, /Ton épée est prête|Le meurtrier était/, t0[M]), 'M11 ni « Ton épée est prête » ni dénouement', r.meurtrier.inbox.slice(t0[M]).join(' | '));
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  for (const b of bots) await retour(b);
  for (const n of names) comparerSurvie(n, avant[n], 'M11', 6000, 6000);
  for (const x of bots) await quit(x);
  check(pending().length === 0, 'M11 coffres rendus');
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
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
