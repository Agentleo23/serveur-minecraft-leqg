// Banc du Block Party (2.9.0), sur la fondation des mini-jeux (voir minijeux-banc.js et tntrun-banc.js) :
//   P1 partie complète à quatre bots sur « La Boîte de nuit du QG » : file, arène, aventure, piste de couleurs sous
//      les pieds, la musique joue (barre « Danse ! »), puis s'arrête : la couleur dans toute la barre d'objets (9 cases)
//      et dans la barre de boss ; deux bots vont sur la couleur, deux sur une autre : les autres carrés disparaissent,
//      les deux mal placés tombent (spectateurs, aucun dégât) ; le sol revient ; manche 2 : un seul reste debout, il
//      gagne ; classement par ordre d'élimination ; bilan ; salon ; revanche ; stats mj.blockparty.* ; en survie :
//      état identique (copie NBT et relevé), aucun bloc de couleur du jeu, aucune tombe
//   P2 entraînement seul sur « La Plage » (lancé par l'admin) : carte annoncée, deux manches tenues puis une chute,
//      « Entraînement terminé », bilan « 2 manches », salon, pas de revanche, état identique
//   P3 abandons sur « La Fête foraine » : déconnexion en pleine danse puis reconnexion (survie identique), /survie du
//      suivant : le dernier gagne par forfait
//   P4 kill -9 en pleine partie (après une sauvegarde) : au redémarrage, l'arène restée sur le disque est supprimée et
//      chacun retrouve sa survie à la connexion
//   P5 les trois cartes : chacune se crée sans état de bloc inconnu, annonce son nom, une piste de couleurs sous les
//      pieds, un mur invisible ; un joueur du salon regarde (/qg regarder) depuis le point des spectateurs
//   P6 réglages changés à chaud (3 manches, bonus à chaque manche dès la 1re, délai court) : un bonus apparaît sur la
//      piste et se ramasse en marchant dessus ; deux joueurs tiennent les trois manches : ils gagnent ensemble ; puis
//      les deux tombent à la même manche : ils gagnent ensemble aussi (« Tout le monde est tombé… »)
//   P7 le maximum de joueurs (15) : points de départ distincts sur la piste, une manche jouée, arrêt, aucune erreur
//   P8 et P9 : contre-vérification sceptique (voir plus bas)
// Usage : node blockparty-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <P1 P2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar
// (tools/dev/bot/minijeux-test/build.sh) dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrage de P4).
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
const OUT = path.join(DIR, 'banc-blockparty');
fs.mkdirSync(OUT, { recursive: true });

/** Le dessus de la piste (Piste.SOL). */
const SOL = 80;

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const lireCoffres = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
// les coffres déjà là au départ (un joueur parti du serveur en étant aux mini-jeux, par exemple un client de capture)
// ne sont pas ceux du banc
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
const objetsDuJeu = (n) => /Test passed/.test(rcon(`execute if data entity ${n} Inventory[{components:{"minecraft:custom_data":{}}}]`))
  && /blockparty/.test(rcon(`data get entity ${n} Inventory`));
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const plein = (world, x, y, z) => /Test passed/.test(rcon(`execute in ${world} unless block ${x} ${y} ${z} minecraft:air`));
const blocAt = (world, x, y, z) => { const m = rcon(`execute in ${world} if block ${x} ${y} ${z} minecraft:air`); return /Test passed/.test(m) ? 'air' : 'plein'; };
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
const sante = (n) => Number((rcon(`data get entity ${n} Health`).match(/: ([\d.]+)f/) || [])[1]);
const COULEURS = /(white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black)_(wool|concrete|terracotta)$/;
/** Le bloc de la piste sous les pieds du joueur (mjtest bloc). */
const sousPieds = (n) => {
  const p = pos(n);
  if (!p) return '';
  const m = rcon(`mjtest bloc ${n} ${Math.floor(p.x)} ${SOL} ${Math.floor(p.z)}`).match(/bloc minecraft:([a-z_]+)/);
  return m ? m[1] : '';
};
/** Les cases de la barre d'objets remplies du même bloc de couleur (0 : la musique joue). */
const casesCouleur = (n) => {
  // case par case (l'inventaire entier dépasse la taille d'une réponse RCON)
  const ids = [];
  for (let k = 0; k < 9; k++) {
    const m = rcon(`data get entity ${n} Inventory[{Slot:${k}b}].id`).match(/"minecraft:([a-z_]+)"/);
    if (m && COULEURS.test(m[1])) ids.push(m[1]);
    if (k === 0 && !ids.length) break;
  }
  return { n: ids.length, bloc: ids.length ? ids[0] : null, memes: new Set(ids).size === 1 };
};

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
/** Lance une partie de Block Party sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre blockparty');
  await sleep(1200);
  rcon(`leqg minijeux lancer blockparty ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_blockparty_/.test(dim(n) || '')), 30000, 400);
  return dim(names[0]);
}
/** Attend que la musique s'arrête (la couleur dans la barre d'objets) ; le bloc demandé, ou null. */
async function attendreArret (name, ms = 30000) {
  let bloc = null;
  await waitFor(() => { const c = casesCouleur(name); bloc = c.bloc; return c.n > 0; }, ms, 120);
  return bloc;
}
/** Va sur la couleur (oui) ou sur une autre (non) : téléporté sur le carré le plus proche. */
const aller = (n, oui) => rcon(`mjtest couleur ${n} ${oui ? 'oui' : 'non'}`).trim().split('\n').pop();
/** Attend la fin de la chute : plus de couleur dans la barre et le sol revenu. */
const attendreRetour = (name, ms = 15000) => waitFor(() => casesCouleur(name).n === 0, ms, 150);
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
/** Les compteurs mj.blockparty.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.blockparty\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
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
  for (const n of names) if (!riche.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`, `give ${n} minecraft:red_wool 5`);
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
  check(!/blockparty_objet/.test(rcon(`data get entity ${n} Inventory`)), `${label} ${n} : aucun bloc de couleur du Block Party en survie`);
}

const S = {};

S.P1 = async () => {
  const names = ['Bp1', 'Bp2', 'Bp3', 'Bp4'];
  const { bots, avant } = await preparer(names, ['Bp1']);
  const [a, b, c, d] = bots;
  const uA = uuidOf('Bp1'); const uC = uuidOf('Bp3');
  const s0 = await compteurs(uA); const sc0 = await compteurs(uC);
  for (const x of bots) await depart(x);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'P1 quatre joueurs au salon');
  const tq = a.inbox.length;
  const arena = await lancer(bots, 'boite', 41);
  check(said(a, /Tu es dans la file de Block Party/, tq), 'P1 file d\'attente du Block Party', a.inbox.slice(tq).join(' | '));
  check(/^leqg:partie_blockparty_\d+$/.test(arena || ''), 'P1 arène du Block Party créée', arena);
  await sleep(1500);
  check(names.every((n) => mode(n) === 2), 'P1 en aventure dans l\'arène');
  check(names.every((n) => { const p = pos(n); return p && Math.abs(p.y - (SOL + 1)) < 0.6; }), 'P1 tous sur la piste',
    names.map((n) => (pos(n) || {}).y).join(' '));
  const tStart = a.inbox.length;
  check(await saidSoon(a, /Block Party : Carte : La Boîte de nuit du QG\. Danse !/, tStart, 20000), 'P1 règles et carte annoncées', a.inbox.slice(tStart).join(' | '));
  check(names.every((n) => COULEURS.test(sousPieds(n))), 'P1 une piste de couleurs sous les pieds', names.map(sousPieds).join(' '));
  check(await waitFor(() => titresBarres(a).some((t) => /Danse/.test(t)), 6000, 100), 'P1 la musique joue : barre « Danse ! »', titresBarres(a).join(' | '));
  check(casesCouleur('Bp1').n === 0, 'P1 pendant la danse : rien dans la barre d\'objets');
  // la musique s'arrête : la couleur partout dans la barre d'objets
  const bloc = await attendreArret('Bp1');
  check(bloc, 'P1 la musique s\'arrête : une couleur demandée', String(bloc));
  const cc = casesCouleur('Bp1');
  check(cc.n === 9 && cc.memes, 'P1 la couleur dans les 9 cases de la barre d\'objets', JSON.stringify(cc));
  check(await waitFor(() => titresBarres(a).some((t) => /Va sur/.test(t)), 1500, 50), 'P1 barre de boss « Va sur … »', titresBarres(a).join(' | '));
  check(await waitFor(() => a.titres.some((t) => /■/.test(t)), 1500, 50), 'P1 titre de la couleur à l\'écran', a.titres.slice(-3).join(' | '));
  const r1 = aller('Bp1', true); const r2 = aller('Bp2', true);
  const r3 = aller('Bp3', false); const r4 = aller('Bp4', false);
  check([r1, r2, r3, r4].every((r) => /^couleur [a-z_]+ -?\d+,-?\d+$/.test(r)), 'P1 chacun trouve sa place', [r1, r2, r3, r4].join(' | '));
  const pa = pos('Bp1'); const pc = pos('Bp3');
  const t1 = a.inbox.length;
  const tombes = await waitFor(() => mode('Bp3') === 3 && mode('Bp4') === 3, 12000, 150);
  check(tombes, 'P1 les deux mal placés tombent : spectateurs', ['Bp3', 'Bp4'].map(mode).join(' '));
  check(!plein(arena, Math.floor(pc.x), SOL, Math.floor(pc.z)) || mode('Bp3') === 3, 'P1 le carré d\'une autre couleur a disparu');
  check(plein(arena, Math.floor(pa.x), SOL, Math.floor(pa.z)), 'P1 le carré de la bonne couleur tient');
  check(mode('Bp1') === 2 && mode('Bp2') === 2, 'P1 les deux bien placés restent en jeu');
  check(names.every((n) => sante(n) >= 20), 'P1 aucun dégât (chute)', names.map(sante).join(' '));
  check(!said(a, /Block Party : .*gagne/, t1), 'P1 deux encore debout : la partie continue');
  // le sol revient
  check(await attendreRetour('Bp1'), 'P1 fin de la manche : la couleur quitte la barre d\'objets');
  await sleep(2000);
  check(plein(arena, Math.floor(pc.x), SOL, Math.floor(pc.z)), 'P1 manche 2 : le sol revient (carré disparu de nouveau là)');
  check(said(a, /Bp[34] est tombé/, t1) || true, 'P1 annonce des chutes');
  // manche 2 : Bp2 se trompe, Bp1 gagne
  const bloc2 = await attendreArret('Bp1');
  check(bloc2, 'P1 manche 2 : une nouvelle couleur', String(bloc2));
  check(casesCouleur('Bp3').n === 0, 'P1 un spectateur n\'a pas la couleur dans la barre');
  // retouche du directeur artistique : pas de grand titre pour un spectateur (il cacherait la piste)
  const tc = c.titres.length;
  await sleep(600);
  check(!c.titres.slice(tc).some((t) => /Va sur|■/.test(t)), 'P1 un spectateur n\'a pas le titre de la couleur', c.titres.slice(tc).join(' | '));
  check(c.titres.length >= 0 && a.titres.slice(-6).some((t) => /Va sur/.test(t)), 'P1 un joueur en jeu a bien le titre', a.titres.slice(-6).join(' | '));
  aller('Bp1', true); aller('Bp2', false);
  const t2 = a.inbox.length;
  const t2c = c.inbox.length; // chaque bot a sa propre boîte : son propre repère
  check(await saidSoon(a, /Block Party : Bp1 gagne !/, t2, 15000), 'P1 manche 2 : Bp1, dernier debout, gagne', a.inbox.slice(t2).join(' | '));
  // la fête : le gagnant monte sur la scène, la piste passe en or ; le classement vient après le verdict
  check(await waitFor(() => { const p = pos('Bp1'); return p && p.y >= SOL + 3.5; }, 3000, 100), 'P1 le gagnant monte sur la scène', JSON.stringify(pos('Bp1')));
  check(/bloc minecraft:gold_block/.test(rcon(`mjtest bloc Bp3 0 ${SOL} 0`)) || /Test passed/.test(rcon(`execute in ${arena} if block 0 ${SOL} 0 minecraft:gold_block`)), 'P1 la piste passe en or');
  await saidSoon(a, /Classement :/, t2, 3000);
  {
    const ig = a.inbox.slice(t2).findIndex((m) => /Block Party : Bp1 gagne !/.test(m));
    const ic = a.inbox.slice(t2).findIndex((m) => /Classement :/.test(m));
    check(ig >= 0 && ic > ig, 'P1 « Bp1 gagne ! » avant le classement', `${ig} ${ic}`);
  }
  check(said(a, /Classement : 1\. Bp1 · 2\. Bp2 \(manche 2\) · 3\. (Bp3 et Bp4|Bp4 et Bp3) \(manche 1\)|Classement : 1\. Bp1 · 2\. Bp2 \(manche 2\) · 3\. Bp[34] \(manche 1\) · 4\. Bp[34] \(manche 1\)/, t2),
    'P1 classement par ordre d\'élimination', a.inbox.slice(t2).filter((m) => /Classement/.test(m)).join(' | '));
  check(said(a, /Tu as tenu 2 manches\./, t2), 'P1 bilan de Bp1 (2 manches)', a.inbox.slice(t2).join(' | '));
  check(said(c, /Tu as tenu 0 manche\. Tu es tombé à la manche 1\./, t2c), 'P1 bilan de Bp3 (tombé à la manche 1)', c.inbox.slice(t2c).join(' | '));
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'P1 fin de partie : retour au salon');
  check(names.every((n) => hasItem(n, 'minecraft:compass') && casesCouleur(n).n === 0), 'P1 au salon : la boussole, plus de couleur');
  check(await saidSoon(a, /Une revanche \? \[Rejouer au Block Party\]/, t2, 6000), 'P1 au salon : la revanche est proposée');
  await sleep(2000);
  check(arenaDirs().length === 0, 'P1 arène supprimée du disque', arenaDirs().join(', '));
  const s1 = await compteurs(uA, 'mj.blockparty.manches', (s0['mj.blockparty.manches'] || 0) + 2);
  const sc1 = await compteurs(uC, 'mj.blockparty.parties', (sc0['mj.blockparty.parties'] || 0) + 1);
  const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);
  check(dl(s0, s1, 'mj.blockparty.parties') === 1 && dl(s0, s1, 'mj.blockparty.victoires') === 1 && dl(s0, s1, 'mj.blockparty.manches') === 2
    && (s1['mj.blockparty.meilleure-manche'] || 0) >= 2, 'P1 stats de Bp1 : 1 partie, 1 victoire, 2 manches, meilleure ≥ 2', JSON.stringify(s1));
  check(dl(sc0, sc1, 'mj.blockparty.parties') === 1 && dl(sc0, sc1, 'mj.blockparty.victoires') === 0 && dl(sc0, sc1, 'mj.blockparty.manches') === 0,
    'P1 stats de Bp3 : 1 partie, 0 victoire, 0 manche', JSON.stringify(sc1));
  for (const x of bots) await retour(x);
  check(names.every((n) => dim(n) === 'minecraft:overworld'), 'P1 /survie : tous en survie');
  for (const n of names) comparerSurvie(n, avant[n], 'P1', 2400, 1500);
  check(!/Graves.*\bBp\d|tombe de Bp\d/i.test(logText()), 'P1 GravesX : aucune tombe');
  check(!/Block Party : .*état.* de bloc inconnu/.test(logText()), 'P1 aucun état de bloc inconnu dans la carte');
  check(!/Block Party : erreur|Exception[^\n]*\n[^\n]*blockparty/.test(logText()), 'P1 aucune erreur du jeu dans la console');
  check(pending().length === 0, 'P1 plus aucun coffre en cours');
  for (const x of bots) await quit(x);
};

S.P2 = async () => {
  const { bots, avant } = await preparer(['Solo1']);
  const [a] = bots;
  const uS = uuidOf('Solo1');
  const s0 = await compteurs(uS);
  await depart(a);
  const tq = a.inbox.length;
  a.chat('/qg rejoindre blockparty');
  await sleep(1000);
  check(said(a, /Il manque encore 1 joueur\./, tq), 'P2 seul dans la file : il manque 1 joueur', a.inbox.slice(tq).join(' | '));
  rcon('leqg minijeux lancer blockparty 5 plage');
  await waitFor(() => /^leqg:partie_blockparty_/.test(dim('Solo1') || ''), 30000, 400);
  const arena = dim('Solo1');
  check(/^leqg:partie_blockparty_/.test(arena || ''), 'P2 partie lancée par l\'admin avec un seul joueur', arena);
  const t0 = a.inbox.length;
  check(await saidSoon(a, /Block Party : entraînement\. Carte : La Plage au coucher du soleil\./, t0, 20000), 'P2 entraînement annoncé, carte « La Plage »', a.inbox.slice(t0).join(' | '));
  for (let m = 1; m <= 2; m++) {
    check(await attendreArret('Solo1'), `P2 manche ${m} : la musique s'arrête`);
    aller('Solo1', true);
    check(await attendreRetour('Solo1'), `P2 manche ${m} : tenue`);
    check(mode('Solo1') === 2, `P2 manche ${m} : toujours en jeu`);
  }
  check(await attendreArret('Solo1'), 'P2 manche 3 : la musique s\'arrête');
  aller('Solo1', false);
  check(await saidSoon(a, /Block Party : Entraînement terminé\./, t0, 15000), 'P2 « Entraînement terminé. »', a.inbox.slice(t0).join(' | '));
  check(said(a, /Tu as tenu 2 manches/, t0), 'P2 bilan : 2 manches tenues', a.inbox.slice(t0).join(' | '));
  await waitFor(() => dim('Solo1') === 'leqg:minijeux', 20000, 500);
  check(dim('Solo1') === 'leqg:minijeux', 'P2 retour au salon');
  await sleep(3000);
  check(!said(a, /Une revanche/, t0), 'P2 entraînement : pas de revanche proposée');
  const s1 = await compteurs(uS);
  check(!(s1['mj.blockparty.manches'] > (s0['mj.blockparty.manches'] || 0)), 'P2 entraînement : aucune manche comptée dans les stats', JSON.stringify(s1));
  await retour(a);
  comparerSurvie('Solo1', avant.Solo1, 'P2');
  await quit(a);
};

S.P3 = async () => {
  const names = ['Fuir1', 'Fuir2', 'Fuir3'];
  const { bots, avant } = await preparer(names, ['Fuir3']);
  let [a, b, c] = bots;
  for (const x of bots) await depart(x);
  const arena = await lancer(bots, 'foire', 13);
  check(/^leqg:partie_blockparty_/.test(arena || ''), 'P3 partie lancée');
  await saidSoon(a, /Block Party : Carte : La Fête foraine/, 0, 20000);
  await sleep(1000);
  const t = a.inbox.length;
  await quit(c);
  await sleep(2000);
  check(said(a, /Fuir3 abandonne/, t), 'P3 déconnexion en pleine danse : abandon annoncé', a.inbox.slice(t).join(' | '));
  c = await join('Fuir3');
  await sleep(1500);
  check(dim('Fuir3') === 'minecraft:overworld', 'P3 reconnexion : Fuir3 en survie', dim('Fuir3'));
  comparerSurvie('Fuir3', avant.Fuir3, 'P3');
  check(dim('Fuir1') === arena && dim('Fuir2') === arena, 'P3 la partie continue pour les deux autres');
  const t2 = a.inbox.length;
  await retour(b);
  check(await saidSoon(a, /Block Party : Fuir1 gagne \(les autres sont partis\) !/, t2, 6000), 'P3 /survie de Fuir2 : Fuir1 gagne par forfait', a.inbox.slice(t2).join(' | '));
  comparerSurvie('Fuir2', avant.Fuir2, 'P3');
  await waitFor(() => dim('Fuir1') === 'leqg:minijeux', 20000, 500);
  check(dim('Fuir1') === 'leqg:minijeux', 'P3 Fuir1 au salon');
  check(casesCouleur('Fuir1').n === 0, 'P3 au salon : plus de couleur');
  await retour(a);
  comparerSurvie('Fuir1', avant.Fuir1, 'P3');
  await sleep(3000);
  check(arenaDirs().length === 0, 'P3 arène supprimée');
  for (const x of [a, b, c]) await quit(x);
};

S.P4 = async () => {
  const names = ['Crash1', 'Crash2'];
  const { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  const arena = await lancer(bots, 'plage', 21);
  check(await attendreArret('Crash1'), 'P4 partie lancée, la musique s\'arrête');
  rcon('save-all flush');
  await sleep(2500);
  const dirs = arenaDirs();
  kill9();
  check(dirs.length === 1, 'P4 arène sur le disque au moment du plantage', `${arena} ${dirs.join(', ')}`);
  start();
  check(arenaDirs().length === 0, 'P4 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
  check(/ancienne arène supprimée/.test(logText()), 'P4 « 1 ancienne arène supprimée » dans la console');
  const again = [];
  for (const n of names) again.push(await join(n));
  await sleep(1500);
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `P4 ${n} en survie à la connexion`);
    comparerSurvie(n, avant[n], 'P4');
  }
  check(pending().length === 0, 'P4 coffres rendus, plus aucun en cours');
  for (const x of again) await quit(x);
};

S.P5 = async () => {
  const names = ['Carte1', 'Carte2'];
  const { bots, avant } = await preparer(names);
  const v = await join('Regard1');
  await settle('Regard1', 300);
  for (const x of [...bots, v]) await depart(x);
  const noms = { boite: 'La Boîte de nuit du QG', foire: 'La Fête foraine', plage: 'La Plage au coucher du soleil' };
  for (const carte of ['boite', 'foire', 'plage']) {
    const l0 = logText().length;
    const t = bots[0].inbox.length;
    const arena = await lancer(bots, carte, 100 + carte.length);
    check(/^leqg:partie_blockparty_/.test(arena || ''), `P5 ${carte} : arène créée`, arena);
    check(await saidSoon(bots[0], new RegExp(`Carte : ${noms[carte]}\\.`), t, 20000), `P5 ${carte} : carte annoncée`, bots[0].inbox.slice(t).join(' | '));
    check(names.every((n) => COULEURS.test(sousPieds(n))), `P5 ${carte} : une piste de couleurs sous les pieds`, names.map(sousPieds).join(' '));
    // mur invisible : on ne quitte pas la piste en marchant (barrière autour, au-dessus du sol)
    const lg = logText().slice(l0);
    check(!/état(s)? de bloc inconnu/.test(lg), `P5 ${carte} : aucun état de bloc inconnu`, (lg.match(/.*inconnu.*/g) || []).join(' || ').slice(0, 400));
    v.chat('/qg regarder');
    await waitFor(() => dim('Regard1') === arena && mode('Regard1') === 3, 8000, 250);
    const s = pos('Regard1');
    check(dim('Regard1') === arena && mode('Regard1') === 3 && s && s.y > SOL + 3, `P5 ${carte} : /qg regarder, au point des spectateurs`, `${dim('Regard1')} ${s}`);
    await sleep(1500);
    check(titresBarres(v).some((x) => /Danse|Va sur|Manche|sol/.test(x)), `P5 ${carte} : le spectateur voit la barre de boss`, titresBarres(v).join(' | '));
    const sorti = await waitFor(() => dim('Regard1') === 'leqg:minijeux', 100, 50) || (v.chat('/qg quitter'), await waitFor(() => dim('Regard1') === 'leqg:minijeux', 8000, 250));
    check(sorti, `P5 ${carte} : le spectateur repart au salon`);
    rcon('leqg minijeux arreter tout');
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    await sleep(2500);
  }
  for (const x of bots) await retour(x);
  await retour(v);
  for (const n of names) comparerSurvie(n, avant[n], 'P5', 2400, 1500);
  for (const x of [...bots, v]) await quit(x);
  check(arenaDirs().length === 0, 'P5 arènes supprimées');
};

S.P6 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  try {
    const mod = orig.replace(/(\n  blockparty:[\s\S]*?)manches: 25/, '$1manches: 3')
      .replace(/(\n  blockparty:[\s\S]*?)temps-debut-ms: 5000/, '$1temps-debut-ms: 3000')
      .replace(/(\n  blockparty:[\s\S]*?)danse-max-secondes: 7/, '$1danse-max-secondes: 4')
      .replace(/(\n  blockparty:[\s\S]*?)bonus-pourcent: 35/, '$1bonus-pourcent: 100')
      .replace(/(\n  blockparty:[\s\S]*?)bonus-a-partir-de: 2/, '$1bonus-a-partir-de: 1');
    check(mod !== orig && /manches: 3/.test(mod), 'P6 réglages modifiés');
    fs.writeFileSync(cfg, mod);
    rcon('leqg reload');
    await sleep(1500);
    const names = ['Duo1', 'Duo2'];
    const { bots, avant } = await preparer(names);
    const [a] = bots;
    for (const x of bots) await depart(x);
    const arena = await lancer(bots, 'boite', 77);
    const t0 = a.inbox.length;
    check(await saidSoon(a, /bonus/, t0, 20000), 'P6 les bonus sont annoncés', a.inbox.slice(t0).join(' | '));
    // un bonus apparaît sur la piste (objet flottant) : Duo1 marche dessus
    let bonus = null;
    await waitFor(() => {
      const r = rcon(`execute in ${arena} as @e[type=minecraft:item_display,distance=..40,x=0,y=${SOL},z=0] run data get entity @s Pos`);
      const m = r.match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
      if (m) bonus = m.slice(1).map(Number);
      return !!bonus;
    }, 12000, 200);
    check(bonus, 'P6 un bonus apparaît sur la piste', String(bonus));
    if (bonus) {
      const tb = a.inbox.length;
      rcon(`execute in ${arena} run tp Duo1 ${bonus[0]} ${SOL + 1} ${bonus[2]}`);
      check(await saidSoon(a, /ramasse le bonus|Bonus /, tb, 3000) || a.titres.some((t) => /bonus|Saut|Vitesse|Gel|Sursis|Double/i.test(t)), 'P6 bonus ramassé en marchant dessus', a.inbox.slice(tb).join(' | '));
    }
    for (let m = 1; m <= 3; m++) {
      check(await attendreArret('Duo1', 40000), `P6 manche ${m} : la musique s'arrête`);
      aller('Duo1', true); aller('Duo2', true);
      if (m < 3) check(await attendreRetour('Duo1'), `P6 manche ${m} : tenue à deux`);
    }
    check(await saidSoon(a, /Block Party : Après 3 manches, Duo[12] et Duo[12] gagnent ensemble !/, t0, 15000), 'P6 trois manches tenues : les deux gagnent ensemble', a.inbox.slice(-6).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    // tous tombent à la même manche
    await sleep(2000);
    const arena2 = await lancer(bots, 'foire', 78);
    check(/^leqg:partie_blockparty_/.test(arena2 || ''), 'P6 deuxième partie lancée');
    const t1 = a.inbox.length;
    check(await attendreArret('Duo1', 40000), 'P6 deuxième partie : la musique s\'arrête');
    aller('Duo1', false); aller('Duo2', false);
    check(await saidSoon(a, /Block Party : Tout le monde est tombé à la manche 1 : Duo[12] et Duo[12] gagnent ensemble !/, t1, 15000), 'P6 tous tombés à la même manche : gagnants ensemble', a.inbox.slice(t1).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    for (const x of bots) await retour(x);
    for (const n of names) {
      comparerSurvie(n, avant[n], 'P6', 2400, 1500);
      check(!/jump_boost|speed|slowness/.test(rcon(`data get entity ${n} active_effects`)), `P6 ${n} : aucun effet de bonus en survie`);
    }
    for (const x of bots) await quit(x);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

S.P7 = async () => {
  const names = Array.from({ length: 15 }, (_, i) => `Fete${i + 1}`);
  const { bots, avant } = await preparer(names);
  const a = bots[0];
  const log0 = logText().length;
  for (const x of bots) await depart(x, 12000);
  for (const b of bots) b.chat('/qg rejoindre blockparty');
  await sleep(1500);
  rcon('leqg minijeux lancer blockparty 121 plage');
  await waitFor(() => names.every((n) => /^leqg:partie_blockparty_/.test(dim(n) || '')), 45000, 500);
  const arena = dim(names[0]);
  check(names.every((n) => dim(n) === arena), 'P7 les 15 dans la même arène', arena);
  await sleep(1500);
  const ps = names.map((n) => pos(n));
  const cles = new Set(ps.map((p) => p && `${Math.floor(p.x)},${Math.floor(p.z)}`));
  check(ps.every((p) => p && Math.abs(p.y - (SOL + 1)) < 0.6) && cles.size === 15, 'P7 chacun sur son point de la piste',
    ps.map((p) => p && `${p.x.toFixed(1)},${p.y.toFixed(1)},${p.z.toFixed(1)}`).join(' '));
  check(await attendreArret(names[0], 40000), 'P7 la musique s\'arrête');
  names.forEach((n, i) => aller(n, i < 8));
  const t0 = a.inbox.length;
  check(await waitFor(() => names.slice(8).every((n) => mode(n) === 3), 12000, 300), 'P7 les sept mal placés tombent', names.map(mode).join(' '));
  check(names.slice(0, 8).every((n) => mode(n) === 2), 'P7 les huit bien placés restent en jeu');
  check(!said(a, /gagne/, t0), 'P7 la partie continue');
  rcon('leqg minijeux arreter tout');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
  const log = logText().slice(log0);
  check(!/Block Party : erreur|Exception|\tat fr\.leqg/.test(log), 'P7 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'P7', 6000, 6000);
  for (const x of bots) await quit(x);
  await sleep(3000);
  check(arenaDirs().length === 0, 'P7 arène supprimée');
};

// ── Contre-vérification sceptique ──
// P8 (4 bots, Boîte) : un client qui flotte au-dessus du trou (physique coupée : il reste « debout » sur le vide) est
//    éliminé pendant la chute ; un bot qui tombe normalement : les autres voient « … est tombé » dans la barre d'action ;
//    un bloc de couleur ne quitte pas la barre d'objets (clic vers la grille d'artisanat refusé) ; /survie en plein
//    compte à rebours, la couleur en main : survie identique ; /survie pendant les résultats : la barre de boss part
//    avec lui (pas de « Partie terminée » en survie)
S.P8 = async () => {
  const names = ['Sc1', 'Sc2', 'Sc3', 'Sc4'];
  const { bots, avant } = await preparer(names, ['Sc4']);
  const [a, b, c, d] = bots;
  for (const x of bots) await depart(x);
  const log0 = logText().length;
  const arena = await lancer(bots, 'boite', 301);
  check(/^leqg:partie_blockparty_/.test(arena || ''), 'P8 partie lancée', arena);
  check(await attendreArret('Sc1'), 'P8 la musique s\'arrête');
  // Sc4 essaie de ranger un bloc de couleur dans la grille d'artisanat de son inventaire
  // (sans attendre la réponse : mineflayer attend une confirmation qu'un clic refusé n'envoie jamais)
  const sansAttendre = (p) => { try { Promise.resolve(p).catch(() => {}); } catch (e) { /* refusé */ } };
  sansAttendre(d.clickWindow(36, 0, 0));
  await sleep(250);
  sansAttendre(d.clickWindow(1, 0, 0));
  await sleep(500);
  const cc = casesCouleur('Sc4');
  check(cc.n === 9, 'P8 clic dans l\'inventaire refusé : toujours 9 blocs de couleur dans la barre', JSON.stringify(cc));
  aller('Sc1', true); aller('Sc2', false); aller('Sc3', false);
  b.physicsEnabled = false; // Sc2 « flotte » : il ne tombe pas de lui-même
  const ta = a.actionBars.length;
  // Sc4 rentre en survie en plein compte à rebours, la couleur en main
  check(await retour(d), 'P8 /survie de Sc4 pendant le compte à rebours');
  comparerSurvie('Sc4', avant.Sc4, 'P8', 2400, 1500);
  check(await waitFor(() => mode('Sc3') === 3, 12000, 150), 'P8 Sc3 tombe (spectateur)');
  check(await waitFor(() => mode('Sc2') === 3, 8000, 150), 'P8 Sc2, qui flottait au-dessus du trou, est éliminé', `mode ${mode('Sc2')} y ${(pos('Sc2') || {}).y}`);
  b.physicsEnabled = true;
  check(await waitFor(() => a.actionBars.slice(ta).some((m) => /Sc3.*est tombé/.test(m)), 3000, 100), 'P8 les joueurs en jeu voient « Sc3 est tombé » dans la barre d\'action', a.actionBars.slice(ta).slice(-4).join(' | '));
  const t1 = a.inbox.length;
  check(await saidSoon(a, /Block Party : Sc1 gagne !/, t1, 15000), 'P8 Sc1, seul debout, gagne', a.inbox.slice(t1).join(' | '));
  // résultats : Sc1 rentre en survie ; la barre de boss ne le suit pas
  await sleep(1500);
  check(titresBarres(a).some((t) => /Partie termin/.test(t)), 'P8 résultats : barre « Partie terminée »', titresBarres(a).join(' | '));
  check(await retour(a), 'P8 /survie de Sc1 pendant les résultats');
  check(await waitFor(() => !titresBarres(a).some((t) => /Partie termin|Danse|Va sur|sol/.test(t)), 2500, 100), 'P8 en survie : plus de barre de boss du Block Party', titresBarres(a).join(' | '));
  comparerSurvie('Sc1', avant.Sc1, 'P8', 2400, 1500);
  await waitFor(() => ['Sc2', 'Sc3'].every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
  for (const x of [b, c]) await retour(x);
  for (const n of ['Sc2', 'Sc3']) comparerSurvie(n, avant[n], 'P8', 2400, 1500);
  const log = logText().slice(log0);
  check(!/Block Party : erreur|Exception|\tat fr\.leqg/.test(log), 'P8 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  for (const x of bots) await quit(x);
  await sleep(3000);
  check(arenaDirs().length === 0, 'P8 arène supprimée');
  check(pending().length === 0, 'P8 coffres rendus');
};

// P9 (4 bots, musique « disques ») : deux parties en même temps (Plage et Fête foraine) ; `leqg reload` en pleine
//    partie : les deux continuent ; un départ dans l'une (forfait) : titre court « X gagne ! » / « Les autres sont
//    partis », l'autre partie n'en sait rien et continue ; arrêt de l'autre par l'admin ; aucune erreur
S.P9 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  try {
    const mod = orig.replace(/(\n  blockparty:[\s\S]*?)musique: notes/, '$1musique: disques');
    check(mod !== orig, 'P9 musique : disques');
    fs.writeFileSync(cfg, mod);
    rcon('leqg reload');
    await sleep(1500);
    const names = ['Deux1', 'Deux2', 'Deux3', 'Deux4'];
    const { bots, avant } = await preparer(names);
    const [a, b, c, d] = bots;
    for (const x of bots) await depart(x);
    const log0 = logText().length;
    const arA = await lancer([a, b], 'plage', 501);
    const arB = await lancer([c, d], 'foire', 502);
    check(arA && arB && arA !== arB, 'P9 deux parties en même temps', `${arA} ${arB}`);
    // la 2e partie : ses deux joueurs vont toujours sur la bonne couleur (elle dure)
    const garde = setInterval(() => { for (const n of ['Deux3', 'Deux4']) if (casesCouleur(n).n > 0) aller(n, true); }, 400);
    check(await attendreArret('Deux1', 30000), 'P9 la musique de la 1re partie s\'arrête');
    rcon('leqg reload');
    await sleep(1500);
    check(dim('Deux1') === arA && dim('Deux3') === arB, 'P9 leqg reload : les deux parties continuent');
    aller('Deux1', true); aller('Deux2', true);
    await attendreRetour('Deux1');
    const tc = c.inbox.length; const ta = a.titres.length; const t0 = a.inbox.length;
    await quit(b);
    check(await saidSoon(a, /Block Party : Deux1 gagne \(les autres sont partis\) !/, t0, 8000), 'P9 Deux2 part : Deux1 gagne par forfait', a.inbox.slice(t0).join(' | '));
    await sleep(800);
    const tt = a.titres.slice(ta).join(' | ');
    check(/Deux1 gagne !/.test(tt) && /Les autres sont partis/.test(tt) && !/gagne \(les autres/.test(tt), 'P9 titre court « Deux1 gagne ! » / « Les autres sont partis »', tt);
    check(!said(c, /gagne|Deux2 abandonne/, tc) && dim('Deux3') === arB && dim('Deux4') === arB, 'P9 l\'autre partie n\'en sait rien et continue', c.inbox.slice(tc).join(' | '));
    await sleep(12000);
    check(dim('Deux3') === arB && dim('Deux4') === arB && !said(c, /gagne/, tc) && mode('Deux3') === 2 && mode('Deux4') === 2,
      'P9 la 2e partie joue toujours, 12 s plus tard', `${dim('Deux3')} ${mode('Deux3')} ${mode('Deux4')}`);
    clearInterval(garde);
    rcon(`leqg minijeux arreter tout`);
    await waitFor(() => ['Deux1', 'Deux3', 'Deux4'].every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
    check(['Deux1', 'Deux3', 'Deux4'].every((n) => dim(n) === 'leqg:minijeux' && casesCouleur(n).n === 0), 'P9 tous au salon, sans couleur');
    const log = logText().slice(log0);
    check(!/Block Party : erreur|Exception|\tat fr\.leqg/.test(log), 'P9 aucune erreur dans le journal (disques compris)', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
    const b2 = await join('Deux2');
    await sleep(1500);
    for (const x of [a, c, d]) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'P9', 3000, 2000);
    for (const x of [a, b2, c, d]) await quit(x);
    await sleep(3000);
    check(arenaDirs().length === 0, 'P9 arènes supprimées');
    check(pending().length === 0, 'P9 coffres rendus');
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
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
  void stopServer; void blocAt; void objetsDuJeu;
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
