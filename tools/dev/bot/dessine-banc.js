// Banc du Dessine et devine (2.12.0), sur la fondation des mini-jeux (voir minijeux-banc.js et skywars-banc.js) :
//   D1 partie complète à quatre bots dans « l'Atelier du QG » (1 tour, 30 s par dessin, 5 s pour choisir) : file,
//      arène, règles annoncées ; 1er dessin : le menu des trois mots s'ouvre, le dessinateur clique le mot facile,
//      outils dans sa barre (pinceau, mot), il peint (le tableau se remplit), il ne peut ni écrire le mot ni des
//      lettres (refusé), une réaction « :) » passe, ses outils ne se jettent pas ; un devineur écrit n'importe quoi
//      (tout le monde le voit), un autre écrit presque le mot (« presque ! » pour lui seul), puis le mot en majuscules
//      sans accents : « X a trouvé ! (le premier) » pour les autres, jamais le mot ; ceux qui ont trouvé parlent entre
//      eux ; « Tout le monde a trouvé ! », « Le mot était … » ; 2e dessin : sans choix, le mot moyen ; personne ne
//      trouve : indices dans la barre d'action à partir de la moitié du temps, « Personne n'a trouvé : le mot était » ;
//      3e et 4e : trouvés ; points (10 pour le premier + bonus, 2 par trouveur pour le dessinateur) ; classement,
//      podium, titre, salon propre, arène supprimée, stats mj.dessine.* ; un joueur resté en survie ne voit rien
//      (ni le mot, ni les propositions) ; le journal du serveur ne contient le mot qu'après le dessin ; survie
//      identique, aucune erreur
//   D2 entraînement seul dans « la Salle de classe » (lancé par l'admin) : une idée de mot, on peint, on efface tout
//      (deux clics), /qg quitter : salon, aucune stat, arène supprimée
//   D3 abandons, trois bots au « Cinéma » (tours automatiques : 2 chacun) : le dessinateur se déconnecte en plein
//      dessin (« Le dessinateur est parti : on passe au suivant. »), reconnexion en survie identique ; /survie d'un
//      autre : « Il ne reste qu'un joueur : la partie s'arrête. »
//   D4 kill -9 en plein dessin (après une sauvegarde) : au redémarrage, l'arène est supprimée, chacun retrouve sa
//      survie à la connexion
//   D5 les trois salles à douze joueurs (le maximum) : douze places distinctes, arrêt par l'admin, aucune erreur
//   D6 (contre-vérification) le dessinateur n'écrit pas de mots pendant le choix, ni de lettres déguisées (ⓒⓗⓐⓣ,
//      𝐜𝐡𝐚𝐭) ; un spectateur qui trouve ne parle plus qu'à ceux qui savent ; /msg, /me et /g de celui qui a trouvé ;
//      leqg reload en plein dessin ; /survie en plein dessin ; le dessinateur part au salon (/qg quitter) ; /survie
//      pendant les résultats sans barre ni heure du jeu ; un témoin en survie ne voit rien
//   D7 (contre-vérification) deux parties en même temps (mots, chat, tableaux séparés) ; forfait de l'une : « … gagne ! /
//      Les autres sont partis », l'autre continue ; arrêt par l'admin
// Usage : node dessine-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <D1 D2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de D4).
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
const OUT = path.join(DIR, 'banc-dessine');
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
const niveau = (n) => Number((rcon(`data get entity ${n} XpLevel`).match(/: (\d+)$/m) || [])[1]);
const infos = (n) => rcon(`mjtest infos ${n}`);
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const barre = (bot, re, since = 0) => bot.actionBars.slice(since).some((m) => re.test(m));
const barreSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => barre(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };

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
/** Lance une partie de Dessine et devine dans cette salle avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre dessine');
  await sleep(1200);
  rcon(`leqg minijeux lancer dessine ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_dessine_/.test(dim(n) || '')), 40000, 400);
  return dim(names[0]);
}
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
/** Les compteurs mj.dessine.* d'un joueur (écrits en arrière-plan : on attend ceux qu'on attend). */
async function compteurs (uuid, attendus = []) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.dessine\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  if (attendus.length) await waitFor(() => { const x = lire(); return attendus.every(([k, m]) => (x[k] || 0) >= m); }, 75000, 1000);
  return lire();
}
const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);

/** Change des réglages de jeux.dessine (minijeux.yml) et recharge ; rend la fonction qui remet l'original. */
async function regler (vals) {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  let mod = orig;
  for (const [k, v] of Object.entries(vals)) {
    mod = mod.replace(new RegExp(`(\\n  dessine:[\\s\\S]*?\\n    ${k}: )[^\\n]*`), `$1${v}`);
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
  for (const n of names) if (!riche.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`, `give ${n} minecraft:red_dye 2`);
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
/** Les objets du Dessine et devine (outils du dessinateur) : jamais au salon ni en survie. */
const JEU = /"minecraft:([a-z]+_dye|slime_ball|bucket|sponge|painting|arrow|barrier|book|writable_book|name_tag)"/;
function propreAuSalon (n, label) {
  check(dim(n) === 'leqg:minijeux', `${label} ${n} au salon`, dim(n));
  check(/vol=false\/false/.test(infos(n)), `${label} ${n} au salon : plus de vol permis`, infos(n));
  check(niveau(n) === 0, `${label} ${n} au salon : niveau 0`, String(niveau(n)));
  check(!JEU.test(rcon(`data get entity ${n} Inventory`)) && hasItem(n, 'minecraft:compass'), `${label} ${n} au salon : la boussole, plus d'outil du jeu`, rcon(`data get entity ${n} Inventory`).slice(0, 200));
  check(/barres=0/.test(infos(n)) && /temps=relatif\/0/.test(infos(n)), `${label} ${n} au salon : plus de barre ni d'heure du jeu`, infos(n));
}
/** L'état de la partie de ce joueur : {phase, dessinateur, mot, difficulte, trouveurs, peintes, points}. */
function partieDe (n) {
  const l = rcon(`mjtest dessine ${n}`).split('\n').find((x) => x.startsWith('dessine')) || '';
  const o = {};
  for (const m of l.matchAll(/(\w+)=(\S*)/g)) o[m[1]] = m[2];
  o.mot = (o.mot || '-').replace(/_/g, ' ');
  o.peintes = Number(o.peintes || 0);
  o.pts = {};
  for (const x of (o.points || '').split(',').filter(Boolean)) { const [k, v] = x.split(':'); o.pts[k] = Number(v); }
  o.trouves = (o.trouveurs || '').replace(/^\[|\]$/g, '').split(/[, ]+/).filter((x) => x && x !== '-');
  return o;
}
const peindre = (n, ms, gomme = false) => /dessine peindre true/.test(rcon(`mjtest dessine ${n} peindre ${ms}${gomme ? ' gomme' : ''}`));
/** Le mot comme le taperait un joueur pressé : sans accents, en majuscules. */
const brut = (m) => m.normalize('NFD').replace(/[̀-ͯ]/g, '').toUpperCase();
/** Le mot avec une lettre changée (distance 1 : « presque »). */
function presque (m) {
  const s = m.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  let i = Math.max(1, Math.floor(s.length / 2));
  while (i < s.length && !/[a-z]/.test(s[i])) i++;
  const c = s[i] === 'x' ? 'y' : 'x';
  return s.slice(0, i) + c + s.slice(i + 1);
}
const sansAccents = (m) => m.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
/** Le mot apparaît-il dans ces lignes ? (en mot entier, sans tenir compte des accents) */
const voitLeMot = (lignes, m) => { const w = sansAccents(m).replace(/[.*+?^${}()|[\]\\]/g, '\\$&'); const re = new RegExp(`(^|[^a-z])${w}([^a-z]|$)`); return lignes.some((x) => re.test(sansAccents(x))); };
const reperes = (bots) => Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
const logDepuis = (l0) => logText().slice(l0);
const sansErreur = (l0) => { const log = logDepuis(l0); return [!/\[dessine\]|Exception|\tat fr\.leqg/.test(log), (log.match(/.*(Exception|\[dessine\]).*/g) || []).slice(0, 3).join(' | ')]; };
/** Attend la phase voulue (et ce dessinateur s'il est donné). */
const attendrePhase = (n, phase, ms = 20000, qui = null) => waitFor(() => { const e = partieDe(n); return e.phase === phase && (!qui || e.dessinateur === qui); }, ms, 250);

const S = {};

S.D1 = async () => {
  const remettre = await regler({ tours: 1, 'dessin-secondes': 30, 'choix-secondes': 5 });
  const l0 = logText().length;
  try {
    const names = ['Dw1', 'Dw2', 'Dw3', 'Dw4'];
    const { bots, avant } = await preparer(names, ['Dw1']);
    const byName = Object.fromEntries(bots.map((b) => [b.username, b]));
    const temoin = await join('DwSurvie');
    await settle('DwSurvie', 300);
    const uu = Object.fromEntries(names.map((n) => [n, uuidOf(n)]));
    const s0 = {};
    for (const n of names) s0[n] = await compteurs(uu[n]);
    for (const x of bots) await depart(x);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), 'D1 quatre joueurs au salon');
    const r0 = reperes(bots);
    const t0 = temoin.inbox.length;
    const arena = await lancer(bots, 'atelier', 41);
    check(/^leqg:partie_dessine_\d+$/.test(arena || ''), 'D1 arène du Dessine et devine créée', arena);
    check(await saidSoon(bots[0], /Dessine et devine : chacun son tour dessine un mot au tableau/, r0.Dw1, 30000), 'D1 règles annoncées', bots[0].inbox.slice(r0.Dw1).join(' | '));
    check(said(bots[0], /Chacun dessine une fois\./, r0.Dw1), 'D1 « Chacun dessine une fois. » (tours: 1)');
    check(names.every((n) => mode(n) === 2), 'D1 en mode aventure', names.map(mode).join(' '));
    const places = names.map((n) => pos(n));

    const vus = {}; // les lignes vues par chacun pendant les dessins, avant d'avoir trouvé
    const ordre = [];
    // ── dessin 1 : choix au menu, peinture, chat ──
    check(await attendrePhase('Dw1', 'CHOIX', 15000), 'D1 dessin 1 : choix du mot');
    let e = partieDe('Dw1');
    const d1 = byName[e.dessinateur];
    ordre.push(e.dessinateur);
    check(d1 && await saidSoon(d1, /Dessin 1 sur 4 : c'est à \w+ de dessiner\./, r0[d1.username], 4000), 'D1 « Dessin 1 sur 4 : c\'est à … de dessiner. »', d1 && d1.inbox.slice(-3).join(' | '));
    check(d1 && await saidSoon(d1, /Choisis ton mot \(clique\) : \[Facile\] .+ \[Moyen\] .+ \[Difficile\] /, r0[d1.username], 4000), 'D1 les trois mots aussi dans le chat du dessinateur, cliquables', d1 && d1.inbox.slice(-3).join(' | '));
    check(await waitFor(() => d1.fenetres.length > 0, 4000, 100), 'D1 le menu des trois mots s\'ouvre chez le dessinateur');
    const menu = d1.fenetres[d1.fenetres.length - 1];
    const noms = [11, 13, 15].map((s) => menu.slots[s] && menu.slots[s].name);
    check(noms.join() === 'lime_concrete,yellow_concrete,red_concrete', 'D1 menu : facile, moyen, difficile', noms.join());
    await d1.clickWindow(11, 0, 0);
    check(await attendrePhase('Dw1', 'DESSIN', 4000), 'D1 clic sur le mot facile : on dessine');
    e = partieDe('Dw1');
    const mot1 = e.mot;
    check(e.difficulte === 'FACILE', 'D1 le mot facile est pris', `${e.difficulte} ${mot1}`);
    await sleep(800);
    const dn = d1.username;
    check(slotId(dn, 0) && /_dye$/.test(slotId(dn, 0)) && slotId(dn, 8) === 'name_tag', 'D1 outils du dessinateur : le pinceau et son mot', `${slotId(dn, 0)} ${slotId(dn, 8)}`);
    check(said(d1, new RegExp(`Ton mot : ${mot1}`), r0[dn]), 'D1 le dessinateur lit son mot');
    const autres = bots.filter((b) => b !== d1);
    check(await waitFor(() => autres.every((b) => said(b, /dessine : [_ ]+ \(\d+ lettres?|dessine : [_ ]+ \(\d+ mots/, r0[b.username])), 4000, 100), 'D1 les autres voient le masque et la longueur', autres[0].inbox.slice(-2).join(' | '));
    check(await barreSoon(autres[0], /^[_ ]+ +\d+ lettres?|mots :/, 0, 3000), 'D1 barre d\'action des devineurs : _ _ _ et la longueur', autres[0].actionBars.slice(-1).join(''));
    // peindre (en balayant le tableau du regard)
    const scene = pos(dn);
    check(peindre(dn, 2000), 'D1 le dessinateur garde le clic droit');
    const yaw0 = d1.entity.yaw; const pitch0 = d1.entity.pitch;
    for (let i = 0; i < 10; i++) { await d1.look(yaw0 + (i - 5) * 0.04, pitch0 + (i % 2 ? 0.03 : -0.03), true); await sleep(180); }
    await sleep(500);
    const p1 = partieDe('Dw1').peintes;
    check(p1 >= 5, 'D1 le tableau se remplit (un trait)', String(p1));
    // le dessinateur ne peut pas jeter ses outils
    d1.setQuickBarSlot(0);
    await sleep(300);
    try { await d1.tossStack(d1.heldItem); } catch (err) { /* refusé */ }
    await sleep(800);
    check(/_dye$/.test(slotId(dn, 0) || '') && !/Test passed/.test(rcon(`execute in ${arena} if entity @e[type=item,nbt={Item:{id:"minecraft:black_dye"}}]`)), 'D1 le pinceau ne se jette pas', `${slotId(dn, 0)} ${rcon(`execute in ${arena} run data get entity @e[type=item,limit=1] Item`)}`);
    // le dessinateur écrit le mot : refusé
    const [g1, g2, g3] = autres;
    let rr = reperes(bots);
    d1.chat(mot1);
    check(await saidSoon(d1, /Tu dessines : pas de mots/, rr[dn], 3000), 'D1 le dessinateur ne peut pas écrire le mot', d1.inbox.slice(rr[dn]).join(' | '));
    d1.chat('indice a');
    check(await saidSoon(d1, /Tu dessines : pas de mots/, rr[dn] + 1, 3000), 'D1 ni des lettres');
    d1.chat(`/g ${mot1}`);
    check(await saidSoon(d1, /Tu dessines : pas de mots/, rr[dn] + 2, 3000), 'D1 ni par /g', d1.inbox.slice(rr[dn]).join(' | '));
    d1.chat(`!${mot1}`);
    check(await saidSoon(d1, /Tu dessines : pas de mots/, rr[dn] + 3, 3000), 'D1 ni par « ! »', d1.inbox.slice(rr[dn]).join(' | '));
    d1.chat(':)');
    check(await saidSoon(g1, new RegExp(`${dn} : :\\)`), rr[g1.username], 3000), 'D1 une réaction « :) » passe', g1.inbox.slice(rr[g1.username]).join(' | '));
    // un devineur écrit n'importe quoi : tout le monde le voit
    g1.chat('zzzz vraiment pas');
    check(await saidSoon(g2, new RegExp(`${g1.username} : zzzz vraiment pas`), rr[g2.username], 3000) && said(d1, /zzzz vraiment pas/, rr[dn]), 'D1 une proposition fausse : tout le monde la voit');
    // presque
    rr = reperes(bots);
    g2.chat(presque(mot1));
    check(await saidSoon(g2, /presque ! \(une lettre de différence\)/, rr[g2.username], 3000), `D1 « ${presque(mot1)} » : presque ! (pour lui)`, g2.inbox.slice(rr[g2.username]).join(' | '));
    await sleep(800);
    check(!said(g1, new RegExp(presque(mot1)), rr[g1.username]) && !said(d1, new RegExp(presque(mot1)), rr[dn]), 'D1 le « presque » n\'est montré qu\'à son auteur');
    // trouvé (majuscules, sans accents)
    rr = reperes(bots);
    g2.chat(`  ${brut(mot1)} `);
    check(await saidSoon(g2, /Tu as trouvé : .* \(\+10\)/, rr[g2.username], 3000), 'D1 trouvé en majuscules sans accents : « Tu as trouvé … (+10) »', g2.inbox.slice(rr[g2.username]).join(' | '));
    check(await saidSoon(g1, new RegExp(`✔ ${g2.username} a trouvé ! \\(le premier\\)`), rr[g1.username], 3000), 'D1 les autres : « X a trouvé ! (le premier) »', g1.inbox.slice(rr[g1.username]).join(' | '));
    check(!voitLeMot(g1.inbox.slice(rr[g1.username]), mot1) && !voitLeMot(g3.inbox.slice(rr[g3.username]), mot1), 'D1 le mot n\'est pas montré à ceux qui cherchent');
    check(!new RegExp(`${sansAccents(mot1)} \\(trouve\\)`).test(sansAccents(logDepuis(l0))), 'D1 le journal du serveur n\'a pas encore le mot');
    // entre ceux qui savent
    rr = reperes(bots);
    g2.chat('trop facile celui-la');
    check(await saidSoon(d1, /trop facile celui-la/, rr[dn], 3000), 'D1 celui qui a trouvé parle au dessinateur');
    await sleep(800);
    check(!said(g1, /trop facile/, rr[g1.username]) && !said(g3, /trop facile/, rr[g3.username]), 'D1 … mais pas à ceux qui cherchent');
    // les deux autres trouvent
    rr = reperes(bots);
    g1.chat(mot1);
    await saidSoon(g1, /Tu as trouvé : .* \(\+8\)/, rr[g1.username], 3000);
    g3.chat(mot1.toLowerCase());
    check(await saidSoon(g3, /Tout le monde a trouvé !/, rr[g3.username], 3000), 'D1 « Tout le monde a trouvé ! »', g3.inbox.slice(rr[g3.username]).join(' | '));
    check(await saidSoon(g3, new RegExp(`Le mot était ${mot1.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\. Trouvé par ${g2.username} \\+10, ${g1.username} \\+8, ${g3.username} \\+7\\. ${dn} gagne \\+6 pour son dessin\\.`), rr[g3.username], 4000),
      'D1 « Le mot était … Trouvé par … +10, +8, +7. … gagne +6 pour son dessin. »', g3.inbox.slice(rr[g3.username]).join(' | '));
    await sleep(500);
    check(new RegExp(`${sansAccents(mot1)} \\(trouve\\)`).test(sansAccents(logDepuis(l0))) && /presque\)/.test(logDepuis(l0)) && /zzzz vraiment pas/.test(logDepuis(l0)), 'D1 le journal du serveur a les propositions après le dessin');
    check(Math.hypot(pos(dn).x - scene.x, pos(dn).y - scene.y, pos(dn).z - scene.z) > 3, 'D1 le dessinateur quitte la scène pour sa place', `${JSON.stringify(scene)} → ${JSON.stringify(pos(dn))}`);
    check(!JEU.test(rcon(`data get entity ${dn} Inventory`)), 'D1 plus d\'outil pour l\'ancien dessinateur');
    e = partieDe('Dw1');
    check(e.pts[g2.username] === 10 && e.pts[g1.username] === 8 && e.pts[g3.username] === 7 && e.pts[dn] === 6, 'D1 points après le dessin 1', e.points);

    // ── dessin 2 : sans choix, le mot moyen ; personne ne trouve ; indices ──
    check(await attendrePhase('Dw1', 'CHOIX', 12000), 'D1 dessin 2 : choix');
    e = partieDe('Dw1');
    const d2 = byName[e.dessinateur];
    ordre.push(e.dessinateur);
    check(d2 && d2 !== d1, 'D1 un autre dessinateur', e.dessinateur);
    check(await attendrePhase('Dw1', 'DESSIN', 9000), 'D1 sans choix au bout de 5 s : on dessine');
    e = partieDe('Dw1');
    const mot2 = e.mot;
    const avant2 = e.pts;
    check(e.difficulte === 'MOYEN', 'D1 sans choix : le mot moyen', `${e.difficulte} ${mot2}`);
    peindre(d2.username, 3000);
    const cherche = bots.find((b) => b !== d2);
    const a0 = cherche.actionBars.length;
    await sleep(9000);
    const lettreVue = () => cherche.actionBars.slice(a0).some((x) => /^(?:[_ ]|[^ \d] )*[a-zà-ÿœ](?: |$)/.test(x.split('   ')[0]) && /_/.test(x));
    check(!lettreVue(), 'D1 pas d\'indice avant la moitié du temps', cherche.actionBars.slice(-1).join(''));
    check(await waitFor(lettreVue, 15000, 200), 'D1 indice : une lettre se dévoile après la moitié du temps', cherche.actionBars.slice(-1).join(''));
    rr = reperes(bots);
    check(await saidSoon(cherche, /Personne n'a trouvé : le mot était/, rr[cherche.username], 20000), 'D1 personne ne trouve : « Personne n\'a trouvé : le mot était … »', cherche.inbox.slice(rr[cherche.username]).join(' | '));
    e = partieDe('Dw1');
    check(e.pts[d2.username] === avant2[d2.username] && JSON.stringify(e.pts) === JSON.stringify(avant2), 'D1 personne n\'a trouvé : aucun point', `${JSON.stringify(avant2)} → ${e.points}`);
    for (const b of bots) vus[b.username] = b.inbox.slice(r0[b.username]);

    // ── dessins 3 et 4 : trouvés ──
    for (const k of [3, 4]) {
      check(await attendrePhase('Dw1', 'DESSIN', 20000), `D1 dessin ${k}`);
      e = partieDe('Dw1');
      ordre.push(e.dessinateur);
      const m = e.mot;
      const rk = reperes(bots);
      for (const b of bots) if (b.username !== e.dessinateur) { b.chat(m); await sleep(300); }
      const un = bots.find((b) => b.username !== e.dessinateur);
      check(await saidSoon(un, /Le mot était .* Trouvé par/, rk[un.username], 8000), `D1 dessin ${k} trouvé par tous`, un.inbox.slice(rk[un.username]).join(' | '));
    }
    check(new Set(ordre).size === 4, 'D1 chacun a dessiné une fois', ordre.join(' '));
    // fin : classement, podium, salon
    const tFin = bots[0].inbox.length;
    check(await saidSoon(bots[0], /Classement/, r0.Dw1, 15000), 'D1 « Classement »', bots[0].inbox.slice(-6).join(' | '));
    await sleep(800);
    const fin = bots[0].inbox.slice(tFin - 2);
    const lignes = fin.filter((x) => /\S \w+ · \d+ points?$/.test(x));
    check(lignes.length === 4, 'D1 classement complet (4 lignes)', fin.join(' | '));
    const premierNom = (lignes[0] || '').match(/(\w+) · \d+ points?$/)[1];
    const pf = partieDe('Dw1').pts;
    check(Object.keys(pf).every((k) => pf[k] <= pf[premierNom]), `D1 ${premierNom} a le plus de points`, JSON.stringify(pf));
    await sleep(500);
    const surPodium = /Test passed/.test(rcon(`execute in ${arena} positioned ${pos(premierNom).x} ${pos(premierNom).y - 1} ${pos(premierNom).z} if block ~ ~ ~ minecraft:gold_block`));
    check(surPodium, `D1 ${premierNom} sur la marche en or du podium`, JSON.stringify(pos(premierNom)));
    check(bots.some((b) => b.titres.slice(-12).some((t) => /gagne|Égalité/.test(t))), 'D1 titre de fin « … gagne ! »', bots[0].titres.slice(-4).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    for (const n of names) propreAuSalon(n, 'D1');
    check(await saidSoon(bots[0], /Une autre \? \[Rejouer au Dessine et devine\]/, tFin, 6000), 'D1 revanche proposée');
    check(said(bots[0], /Tu as trouvé \d+ mots? sur \d+|Tu n'as trouvé aucun mot/, tFin) || bots.some((b) => said(b, /Tu as trouvé/, tFin)), 'D1 bilan personnel', bots[0].inbox.slice(tFin).join(' | '));
    // le témoin resté en survie : rien vu
    const tem = temoin.inbox.slice(t0);
    check(!voitLeMot(tem, mot1) && !voitLeMot(tem, mot2) && !tem.some((x) => /zzzz|a trouvé|presque|Dessin \d sur/.test(x)), 'D1 le joueur en survie ne voit rien de la partie', tem.slice(-4).join(' | '));
    // les mots ne sont jamais vus par un devineur avant la fin de son dessin
    check(!voitLeMot(vus[g1.username].slice(0, vus[g1.username].findIndex((x) => /Tu as trouvé/.test(x))), mot1), 'D1 le mot 1 jamais vu par un devineur avant de le trouver');
    const avantRev2 = (b) => { const v = vus[b.username]; const i = v.findIndex((x) => /Personne n'a trouvé/.test(x)); const j = v.findIndex((x) => /dessine : /.test(x) && v.indexOf(x) > v.findIndex((y) => /Dessin 2 sur/.test(y))); return v.slice(j, i); };
    check(bots.filter((b) => b !== d2).every((b) => !voitLeMot(avantRev2(b), mot2)), 'D1 le mot 2 jamais vu avant la révélation');
    // stats
    const s1 = {};
    for (const n of names) s1[n] = await compteurs(uu[n], [['mj.dessine.parties', (s0[n]['mj.dessine.parties'] || 0) + 1]]);
    check(names.every((n) => dl(s0[n], s1[n], 'mj.dessine.parties') === 1), 'D1 une partie comptée pour chacun', JSON.stringify(s1));
    check(dl(s0[premierNom], s1[premierNom], 'mj.dessine.victoires') === 1, `D1 la victoire de ${premierNom} comptée`);
    check(dl(s0[g2.username], s1[g2.username], 'mj.dessine.premiers') >= 1 && dl(s0[g2.username], s1[g2.username], 'mj.dessine.mots-trouves') >= 1, 'D1 mots trouvés et premières trouvailles comptés', JSON.stringify(s1[g2.username]));
    check(dl(s0[dn], s1[dn], 'mj.dessine.dessins-devines') === 1, 'D1 dessin deviné compté pour le 1er dessinateur', JSON.stringify(s1[dn]));
    check(dl(s0[d2.username], s1[d2.username], 'mj.dessine.dessins-devines') === 0 || d2 === d1, 'D1 le dessin 2 (personne) n\'est pas compté', JSON.stringify(s1[d2.username]));
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'D1', 2400, 1500);
    check(names.every((n) => !JEU.test(rcon(`data get entity ${n} Inventory`).replace(/red_dye/g, ''))), 'D1 aucun outil du jeu en survie');
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'D1 arène supprimée');
    check(pending().length === 0, 'D1 coffres de survie rendus');
    const [ok, err] = sansErreur(l0);
    check(ok, 'D1 aucune erreur', err);
    for (const x of bots) await quit(x);
    await quit(temoin);
  } finally {
    await remettre();
  }
};

S.D2 = async () => {
  const l0 = logText().length;
  const names = ['Solo1'];
  const { bots, avant } = await preparer(names);
  const [a] = bots;
  const uu = uuidOf('Solo1');
  const s0 = await compteurs(uu);
  await depart(a);
  const r0 = a.inbox.length;
  a.chat('/qg rejoindre dessine');
  await sleep(1000);
  rcon('leqg minijeux lancer dessine 5 classe');
  await waitFor(() => /^leqg:partie_dessine_/.test(dim('Solo1') || ''), 40000, 400);
  check(await saidSoon(a, /entraînement dans la Salle de classe/i, r0, 30000), 'D2 entraînement annoncé (Salle de classe)', a.inbox.slice(r0).join(' | '));
  check(await attendrePhase('Solo1', 'DESSIN', 5000), 'D2 on dessine tout de suite');
  check(await barreSoon(a, /Une idée : /, 0, 4000), 'D2 une idée de mot dans la barre d\'action', a.actionBars.slice(-1).join(''));
  check(slotId('Solo1', 8) === null, 'D2 pas de carte « Ton mot » à l\'entraînement', slotId('Solo1', 8));
  peindre('Solo1', 1500);
  await sleep(2000);
  const p = partieDe('Solo1').peintes;
  check(p > 0, 'D2 on peint', String(p));
  // tout effacer : deux clics droits avec l'outil
  a.setQuickBarSlot(6);
  await sleep(400);
  const t = a.actionBars.length;
  a.activateItem(); await sleep(150); a.deactivateItem();
  check(await barreSoon(a, /Clique encore pour tout effacer/, t, 3000), 'D2 « Clique encore pour tout effacer. »', a.actionBars.slice(t).join(' | '));
  await sleep(300);
  a.activateItem(); await sleep(150); a.deactivateItem();
  check(await waitFor(() => partieDe('Solo1').peintes === 0, 3000, 200), 'D2 tableau effacé', String(partieDe('Solo1').peintes));
  a.chat('/qg quitter');
  check(await waitFor(() => dim('Solo1') === 'leqg:minijeux', 15000, 300), 'D2 /qg quitter : au salon');
  propreAuSalon('Solo1', 'D2');
  await sleep(2000);
  const s1 = await compteurs(uu);
  check(!dl(s0, s1, 'mj.dessine.parties') && !dl(s0, s1, 'mj.dessine.points'), 'D2 entraînement : aucune stat', JSON.stringify(s1));
  await retour(a);
  comparerSurvie('Solo1', avant.Solo1, 'D2');
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'D2 arène supprimée');
  const [ok, err] = sansErreur(l0);
  check(ok, 'D2 aucune erreur', err);
  await quit(a);
};

S.D3 = async () => {
  const remettre = await regler({ 'dessin-secondes': 30, 'choix-secondes': 5 });
  const l0 = logText().length;
  try {
    const names = ['Ab1', 'Ab2', 'Ab3'];
    const { bots, avant } = await preparer(names, ['Ab1']);
    const byName = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    const r0 = reperes(bots);
    const arena = await lancer(bots, 'cinema', 9);
    check(await saidSoon(bots[0], /Chacun dessine 2 fois\./, r0.Ab1, 30000), 'D3 tours automatiques : « Chacun dessine 2 fois. »', bots[0].inbox.slice(r0.Ab1).join(' | '));
    check(await saidSoon(bots[0], /Dessin 1 sur 6/, r0.Ab1, 5000), 'D3 « Dessin 1 sur 6 »');
    check(await attendrePhase('Ab1', 'DESSIN', 12000), 'D3 un dessin commence');
    const e = partieDe('Ab1');
    const parti = byName[e.dessinateur];
    peindre(parti.username, 1500);
    await sleep(1000);
    const restants = bots.filter((b) => b !== parti);
    const rr = reperes(restants);
    await quit(parti);
    check(await saidSoon(restants[0], /Le dessinateur est parti : on passe au suivant\./, rr[restants[0].username], 5000), 'D3 « Le dessinateur est parti : on passe au suivant. »', restants[0].inbox.slice(rr[restants[0].username]).join(' | '));
    check(said(restants[0], /Le mot était/, rr[restants[0].username]) || said(restants[0], /Personne n'a trouvé/, rr[restants[0].username]), 'D3 le mot est révélé');
    const back = await join(parti.username);
    await sleep(1500);
    check(dim(parti.username) === 'minecraft:overworld', 'D3 reconnexion : en survie', dim(parti.username));
    comparerSurvie(parti.username, avant[parti.username], 'D3');
    check(!JEU.test(rcon(`data get entity ${parti.username} Inventory`).replace(/red_dye/g, '')), 'D3 aucun outil du jeu ramené en survie');
    check(restants.every((b) => dim(b.username) === arena), 'D3 la partie continue pour les deux autres');
    // un autre rentre en survie : il ne reste qu'un joueur
    const [q, last] = restants;
    const t1 = last.inbox.length;
    await retour(q);
    check(await saidSoon(last, /Il ne reste qu'un joueur : la partie s'arrête\./, t1, 5000), 'D3 « Il ne reste qu\'un joueur : la partie s\'arrête. »', last.inbox.slice(t1).join(' | '));
    comparerSurvie(q.username, avant[q.username], 'D3');
    await waitFor(() => dim(last.username) === 'leqg:minijeux', 30000, 500);
    propreAuSalon(last.username, 'D3');
    await retour(last);
    comparerSurvie(last.username, avant[last.username], 'D3');
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'D3 arène supprimée');
    check(pending().length === 0, 'D3 coffres de survie rendus');
    const [ok, err] = sansErreur(l0);
    check(ok, 'D3 aucune erreur', err);
    await quit(back); await quit(q); await quit(last);
  } finally {
    await remettre();
  }
};

S.D4 = async () => {
  const names = ['Crash1', 'Crash2', 'Crash3'];
  const { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  await lancer(bots, 'atelier', 21);
  check(await attendrePhase('Crash1', 'DESSIN', 30000), 'D4 un dessin commence');
  const e = partieDe('Crash1');
  peindre(e.dessinateur, 1500);
  await sleep(1500);
  rcon('save-all flush');
  await sleep(2500);
  const dirs = arenaDirs();
  kill9();
  check(dirs.length === 1, 'D4 arène sur le disque au moment du plantage', dirs.join(', '));
  start();
  check(arenaDirs().length === 0, 'D4 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
  check(/ancienne arène supprimée/.test(logText()), 'D4 « 1 ancienne arène supprimée » dans la console');
  const again = [];
  for (const n of names) again.push(await join(n));
  await sleep(1500);
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `D4 ${n} en survie à la connexion`);
    comparerSurvie(n, avant[n], 'D4');
    check(!JEU.test(rcon(`data get entity ${n} Inventory`).replace(/red_dye/g, '')), `D4 ${n} : aucun outil du jeu`);
  }
  check(pending().length === 0, 'D4 coffres rendus, plus aucun en cours');
  for (const x of again) await quit(x);
};

S.D5 = async () => {
  const l0 = logText().length;
  const names = Array.from({ length: 12 }, (_, i) => `Dz${i + 1}`);
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 200);
  for (const x of bots) await depart(x);
  for (const carte of ['atelier', 'cinema', 'classe']) {
    const r0 = reperes(bots);
    const arena = await lancer(bots, carte, 77);
    check(/^leqg:partie_dessine_/.test(arena || ''), `D5 ${carte} : arène créée pour 12`, arena);
    await saidSoon(bots[0], /chacun son tour dessine/, r0.Dz1, 30000);
    await sleep(1500);
    const ps = names.map((n) => pos(n));
    let distinct = true;
    for (let i = 0; i < ps.length; i++) for (let j = i + 1; j < ps.length; j++) if (Math.hypot(ps[i].x - ps[j].x, ps[i].y - ps[j].y, ps[i].z - ps[j].z) < 0.9) distinct = false;
    check(distinct, `D5 ${carte} : douze places distinctes`, ps.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)},${p.z.toFixed(1)}`).join(' '));
    check(said(bots[0], /Dessin 1 sur 12/, r0.Dz1), `D5 ${carte} : « Dessin 1 sur 12 » (une fois chacun)`);
    const t = bots[0].inbox.length;
    rcon('leqg minijeux arreter tout');
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    check(names.every((n) => dim(n) === 'leqg:minijeux'), `D5 ${carte} : arrêt par l'admin, tout le monde au salon`, bots[0].inbox.slice(t).join(' | '));
    check(said(bots[0], /Dessine et devine : partie arrêtée\./, t) && !said(bots[0], /place\./, t), `D5 ${carte} : « partie arrêtée. », sans place ni points`, bots[0].inbox.slice(t).join(' | '));
    await sleep(1500);
  }
  for (const n of names) propreAuSalon(n, 'D5');
  for (const x of bots) await retour(x);
  await waitFor(() => arenaDirs().length === 0, 20000, 500);
  check(arenaDirs().length === 0, 'D5 arènes supprimées');
  const [ok, err] = sansErreur(l0);
  check(ok, 'D5 aucune erreur', err);
  for (const x of bots) await quit(x);
};

// ═════ Contre-vérification sceptique (2.12.0) ═════

/** Les lignes reçues par ce bot depuis ce repère contiennent-elles ce texte (sans accents ni majuscules) ? */
const recu = (bot, txt, since) => bot.inbox.slice(since).some((l) => sansAccents(l).includes(sansAccents(txt)));

S.D6 = async () => {
  // le chat pendant son tour, un spectateur qui trouve, /msg, /me, /g, leqg reload, /survie et /qg quitter en plein
  // dessin, /survie pendant les résultats (ni barre ni heure du jeu en survie)
  const remettre = await regler({ tours: 1, 'dessin-secondes': 40, 'choix-secondes': 6 });
  const l0 = logText().length;
  try {
    const names = ['Sk1', 'Sk2', 'Sk3', 'Sk4'];
    const { bots, avant } = await preparer([...names, 'SkVue'], ['Sk2']);
    const byName = Object.fromEntries(bots.map((b) => [b.username, b]));
    const vue = byName.SkVue;
    const temoin = await join('SkSurvie');
    await settle('SkSurvie', 300);
    for (const x of bots) await depart(x);
    const joueurs = names.map((n) => byName[n]);
    const rt = temoin.inbox.length;
    const arena = await lancer(joueurs, 'atelier', 21);
    check(/^leqg:partie_dessine_/.test(arena || ''), 'D6 partie lancée à quatre', arena);
    check(await attendrePhase('Sk1', 'CHOIX', 30000), 'D6 choix du premier mot');
    let e = partieDe('Sk1');
    const d = byName[e.dessinateur];
    const autres = joueurs.filter((b) => b !== d);
    await sleep(600);
    // pendant le choix, le dessinateur ne peut pas écrire de mots (« chaaat » puis ce mot-là)
    let rr = reperes(joueurs);
    d.chat('je prends le premier zqx');
    check(await saidSoon(d, /C'est ton tour : pas de mots/, rr[d.username], 3000), 'D6 choix : le dessinateur ne peut pas écrire de mots', d.inbox.slice(rr[d.username]).join(' | '));
    d.chat(':)');
    check(await saidSoon(autres[0], new RegExp(`${d.username} : :\\)`), rr[autres[0].username], 3000), 'D6 choix : une réaction passe');
    check(!autres.some((b) => said(b, /zqx/, rr[b.username])), 'D6 choix : ses mots ne sont montrés à personne');
    // un joueur du salon vient regarder
    vue.chat('/qg regarder');
    check(await waitFor(() => dim('SkVue') === arena, 10000, 300), 'D6 SkVue regarde la partie', dim('SkVue'));
    check(await attendrePhase('Sk1', 'DESSIN', 15000), 'D6 le dessin commence');
    e = partieDe('Sk1');
    const mot = e.mot;
    peindre(d.username, 1200);
    rr = reperes([...joueurs, vue]);
    // des lettres déguisées : refusées
    d.chat('ⓒⓗⓐⓣ');
    check(await saidSoon(d, /Tu dessines : pas de mots/, rr[d.username], 3000), 'D6 lettres entourées (ⓒⓗⓐⓣ) refusées au dessinateur', d.inbox.slice(rr[d.username]).join(' | '));
    d.chat('𝐜𝐡𝐚𝐭');
    check(await saidSoon(d, /Tu dessines : pas de mots/, rr[d.username] + 1, 3000), 'D6 lettres en gras mathématique refusées');
    check(!autres.some((b) => said(b, /ⓒ|𝐜/, rr[b.username])), 'D6 personne ne les voit');
    // le spectateur trouve : « Bien vu », puis il ne parle plus qu'à ceux qui savent
    vue.chat(brut(mot));
    check(await saidSoon(vue, /Bien vu/, rr.SkVue, 3000), 'D6 le spectateur trouve : « Bien vu ! »', vue.inbox.slice(rr.SkVue).join(' | '));
    vue.chat(`psst zqzq ${brut(mot)}aa`);
    check(await saidSoon(d, /psst zqzq/, rr[d.username], 3000), 'D6 le spectateur qui sait parle au dessinateur', d.inbox.slice(rr[d.username]).join(' | '));
    await sleep(500);
    check(!autres.some((b) => said(b, /psst zqzq/, rr[b.username])), 'D6 … mais pas à ceux qui cherchent', autres.map((b) => b.inbox.slice(rr[b.username]).join(' | ')).join(' || '));
    check(!autres.some((b) => voitLeMot(b.inbox.slice(rr[b.username]), mot)), 'D6 le mot n\'est montré à aucun joueur qui cherche');
    // un joueur trouve : /msg et /me refusés, /g ne va qu'à ceux qui savent
    const [g1, g2, g3] = autres;
    g1.chat(brut(mot));
    check(await saidSoon(g1, /Tu as trouvé/, rr[g1.username], 3000), `D6 ${g1.username} trouve`);
    const r2 = reperes([...joueurs, vue]);
    g1.chat(`/msg ${g2.username} ${sansAccents(mot)}`);
    g1.chat(`/me ${sansAccents(mot)} zzme`);
    g1.chat('/g secret qqq');
    await sleep(1500);
    check(!said(g2, /zzme/, r2[g2.username]) && !voitLeMot(g2.inbox.slice(r2[g2.username]), mot), 'D6 /msg et /me de celui qui a trouvé : refusés', g2.inbox.slice(r2[g2.username]).join(' | '));
    check(said(d, /secret qqq/, r2[d.username]) && !said(g2, /secret qqq/, r2[g2.username]) && !said(g3, /secret qqq/, r2[g3.username]), 'D6 /g de celui qui a trouvé : à ceux qui savent seulement', d.inbox.slice(r2[d.username]).join(' | '));
    // leqg reload en plein dessin : rien ne casse, le mot reste caché
    rcon('leqg reload');
    await sleep(1500);
    check(partieDe('Sk1').phase === 'DESSIN' && joueurs.every((b) => dim(b.username) === arena), 'D6 leqg reload en plein dessin : la partie continue', JSON.stringify(partieDe('Sk1')));
    const r3 = reperes([g2, g3]);
    g2.chat(`!${brut(mot)}`);
    check(await saidSoon(g2, /Tu as trouvé/, r3[g2.username], 3000), `D6 après le reload, « !mot » : ${g2.username} trouve`, g2.inbox.slice(r3[g2.username]).join(' | '));
    check(!voitLeMot(g3.inbox.slice(r3[g3.username]), mot), 'D6 … sans le montrer à celui qui cherche');
    // /survie de celui qui cherche encore, en plein dessin : sa survie, sans barre ni heure du jeu
    await retour(g3);
    check(dim(g3.username) === 'minecraft:overworld', `D6 /survie en plein dessin : ${g3.username} en survie`);
    await sleep(1000);
    check(/barres=0/.test(infos(g3.username)) && /temps=relatif\/0/.test(infos(g3.username)), 'D6 en survie : ni barre ni heure du jeu', infos(g3.username));
    comparerSurvie(g3.username, avant[g3.username], 'D6-dessin');
    check(await saidSoon(g1, /Tout le monde a trouvé/, rr[g1.username], 6000), 'D6 les autres ont tous trouvé : fin du dessin');
    // dessin 2 : le dessinateur part au salon (/qg quitter) en plein dessin
    check(await waitFor(() => { const x = partieDe('Sk1'); return x.phase === 'DESSIN' && x.dessinateur !== d.username; }, 25000, 250), 'D6 dessin 2');
    e = partieDe('Sk1');
    const d2 = byName[e.dessinateur];
    const restent = [d, g1, g2].filter((b) => b !== d2);
    const r4 = reperes(restent);
    d2.chat('/qg quitter');
    check(await waitFor(() => dim(d2.username) === 'leqg:minijeux', 10000, 250), `D6 le dessinateur ${d2.username} part au salon`);
    await sleep(800);
    propreAuSalon(d2.username, 'D6');
    check(await saidSoon(restent[0], /Le dessinateur est parti/, r4[restent[0].username], 4000), 'D6 « Le dessinateur est parti »', restent[0].inbox.slice(r4[restent[0].username]).join(' | '));
    // la suite : chacun devine vite jusqu'à la fin
    const t0 = Date.now();
    let fini = false;
    while (Date.now() - t0 < 150000) {
      const x = partieDe(restent[0].username);
      if (!x.phase || x.phase === 'FINIE' || dim(restent[0].username) !== arena) { fini = true; break; }
      if (x.phase === 'DESSIN' && x.mot && x.mot !== '-') {
        for (const b of restent) if (b.username !== x.dessinateur && !x.trouves.includes(b.username)) b.chat(brut(x.mot));
      }
      if (restent.some((b) => said(b, /Classement/, r4[b.username]))) { fini = true; break; }
      await sleep(700);
    }
    const r5 = reperes(restent);
    check(await waitFor(() => restent.some((b) => said(b, /Classement/, r4[b.username])), 20000, 100) || fini, 'D6 la partie va jusqu\'au classement');
    // pendant les résultats, l'un rentre en survie : il n'emporte ni la barre de boss ni l'heure de la salle
    const [x1, x2] = restent;
    await retour(x1);
    check(dim(x1.username) === 'minecraft:overworld', `D6 /survie pendant les résultats : ${x1.username} en survie`);
    await sleep(700);
    const inf = infos(x1.username);
    check(/barres=0/.test(inf) && /temps=relatif\/0/.test(inf), 'D6 /survie pendant les résultats : ni barre ni heure du jeu en survie', inf);
    check(dim(x2.username) === arena || dim(x2.username) === 'leqg:minijeux', `D6 ${x2.username} toujours aux résultats ou au salon`);
    await waitFor(() => dim(x2.username) === 'leqg:minijeux', 30000, 500);
    propreAuSalon(x2.username, 'D6');
    void r5;
    // le témoin resté en survie n'a rien vu ; le journal a le mot après le dessin
    const vuT = temoin.inbox.slice(rt);
    check(!voitLeMot(vuT, mot) && !vuT.some((l) => /psst|secret qqq|zzme|zqx/.test(l)), 'D6 le témoin en survie ne voit rien de la partie', vuT.slice(-5).join(' | '));
    check(/secret qqq/.test(logDepuis(l0)), 'D6 le chat de la partie est dans le journal du serveur');
    // retour de tout le monde en survie, à l'identique
    for (const b of [d, g1, g2, vue]) if (dim(b.username) !== 'minecraft:overworld') await retour(b);
    // (le spectateur est resté longtemps : les compteurs qui avancent tout seuls ont plus de marge)
    for (const n of [d.username, g1.username, g2.username, 'SkVue']) comparerSurvie(n, avant[n], 'D6', 3600, 3000);
    await waitFor(() => arenaDirs().length === 0, 20000, 500);
    check(arenaDirs().length === 0, 'D6 arène supprimée');
    check(pending().length === 0, 'D6 coffres de survie rendus');
    const [ok, err] = sansErreur(l0);
    check(ok, 'D6 aucune erreur', err);
    for (const b of [...bots, temoin]) await quit(b);
  } finally {
    await remettre();
  }
};

S.D7 = async () => {
  // deux parties en même temps : chacune son mot, son chat et son tableau ; forfait de l'une (« Les autres sont partis »)
  const remettre = await regler({ tours: 1, 'dessin-secondes': 60, 'choix-secondes': 5 });
  const l0 = logText().length;
  try {
    const na = ['Pa1', 'Pa2', 'Pa3'];
    const nb = ['Pb1', 'Pb2'];
    const { bots, avant } = await preparer([...na, ...nb]);
    const byName = Object.fromEntries(bots.map((b) => [b.username, b]));
    for (const x of bots) await depart(x);
    const A = na.map((n) => byName[n]);
    const B = nb.map((n) => byName[n]);
    const arenaA = await lancer(A, 'cinema', 31);
    const arenaB = await lancer(B, 'classe', 32);
    check(arenaA && arenaB && arenaA !== arenaB, 'D7 deux parties en même temps', `${arenaA} ${arenaB}`);
    check(await attendrePhase('Pa1', 'DESSIN', 30000) && await attendrePhase('Pb1', 'DESSIN', 30000), 'D7 les deux dessinent');
    const ea = partieDe('Pa1');
    const eb = partieDe('Pb1');
    check(ea.tableau !== undefined && ea.mot !== '-' && eb.mot !== '-', 'D7 deux mots', `${ea.mot} / ${eb.mot}`);
    const gA = A.find((b) => b.username !== ea.dessinateur);
    const gB = B.find((b) => b.username !== eb.dessinateur);
    const rr = reperes(bots);
    if (sansAccents(ea.mot) !== sansAccents(eb.mot)) {
      gB.chat(brut(ea.mot));
      await sleep(1200);
      check(!said(gB, /Tu as trouvé/, rr[gB.username]) && partieDe('Pb1').trouves.length === 0, 'D7 le mot de l\'autre partie ne compte pas', JSON.stringify(partieDe('Pb1')));
      check(!A.some((b) => recu(b, brut(ea.mot), rr[b.username])), 'D7 ce que l\'on écrit dans une partie n\'arrive pas dans l\'autre');
    }
    gA.chat(brut(ea.mot));
    check(await saidSoon(gA, /Tu as trouvé/, rr[gA.username], 3000), 'D7 trouvé dans la partie A');
    await sleep(800);
    check(!B.some((b) => said(b, new RegExp(`${gA.username} a trouvé`), rr[b.username])), 'D7 « a trouvé » reste dans la partie A');
    const pA = partieDe('Pa1').peintes;
    peindre(eb.dessinateur, 1500);
    await sleep(1800);
    check(partieDe('Pa1').peintes === pA, 'D7 peindre dans B ne touche pas au tableau de A', `${pA} → ${partieDe('Pa1').peintes}`);
    // forfait de B : il ne reste qu'un joueur
    const [p1, p2] = B;
    const t = p1.inbox.length;
    const nt = p1.titres.length;
    await retour(p2);
    check(await saidSoon(p1, /Il ne reste qu'un joueur : la partie s'arrête\./, t, 6000), 'D7 B : « Il ne reste qu\'un joueur »', p1.inbox.slice(t).join(' | '));
    check(await waitFor(() => p1.titres.slice(nt).some((x) => /Les autres sont partis/.test(x)), 6000, 200), 'D7 B : titre « … gagne ! / Les autres sont partis »', p1.titres.slice(nt).join(' | '));
    check(!p1.titres.slice(nt).some((x) => /meilleur artiste/.test(x)), 'D7 B : pas de « meilleur artiste » pour un forfait');
    check(A.every((b) => dim(b.username) === arenaA) && partieDe('Pa1').phase !== 'FINIE', 'D7 la partie A continue');
    comparerSurvie('Pb2', avant.Pb2, 'D7', 3600, 3000);
    await waitFor(() => dim('Pb1') === 'leqg:minijeux', 30000, 500);
    propreAuSalon('Pb1', 'D7');
    rcon('leqg minijeux arreter tout');
    await waitFor(() => na.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    for (const n of na) propreAuSalon(n, 'D7');
    for (const b of [...A, p1]) await retour(b);
    for (const n of [...na, 'Pb1']) comparerSurvie(n, avant[n], 'D7', 3600, 3000);
    await waitFor(() => arenaDirs().length === 0, 20000, 500);
    check(arenaDirs().length === 0, 'D7 arènes supprimées');
    check(pending().length === 0, 'D7 coffres de survie rendus');
    const [ok, err] = sansErreur(l0);
    check(ok, 'D7 aucune erreur', err);
    for (const b of bots) await quit(b);
  } finally {
    await remettre();
  }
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
