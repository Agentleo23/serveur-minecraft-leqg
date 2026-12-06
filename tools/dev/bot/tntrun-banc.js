// Banc du TNT Run (2.7.0), sur la fondation des mini-jeux (voir minijeux-banc.js et spleef-banc.js) :
//   T1 partie complète à quatre bots sur « Le QG » : file, arène, attente immobile, plume (2 doubles sauts) ; le sol
//      tient au début de la manche ; ensuite, rester immobile ne sauve pas (anti-camping : on traverse les quatre
//      étages) ; le sable et la TNT dessous disparaissent sans explosion (aucune TNT allumée, aucun dégât) ; double
//      saut à la plume (clic droit) et en appuyant deux fois sur Espace (vol annulé, bond) ; éliminations ; manche
//      gagnée par le dernier debout ; manche 2 : étages remis à neuf, tous sur l'étage du haut ; 2 à 0 : partie
//      gagnée ; bilan ; retour au salon ; revanche proposée ; stats mj.tntrun.* ; en survie : état identique (copie
//      NBT et relevé), aucune plume, aucune tombe
//   T2 entraînement seul sur « La Mine » (lancé par l'admin) : carte annoncée, on tombe tout en bas en restant
//      immobile, « Entraînement terminé. », bilan, salon, état identique
//   T3 abandons : déconnexion en pleine manche puis reconnexion (survie identique), /survie du suivant : le dernier
//      gagne par forfait
//   T4 kill -9 pendant une partie sur « Les Nuages » (après une sauvegarde) : au redémarrage, l'arène restée sur le
//      disque est supprimée et chacun retrouve sa survie à la connexion
//   T5 les trois cartes : chacune se crée sans état de bloc inconnu, annonce son nom, le bon sol sous les pieds ; un
//      joueur du salon regarde (/qg regarder) depuis le point des spectateurs
//   T6 réglages changés à chaud (sol solide 10 s, une manche de 30 s) : la barre de boss « Le sol tient encore… »,
//      pas de double saut tant que le sol tient, puis deux doubles sauts et plus rien (la plume disparaît) ; au temps,
//      les deux encore debout gagnent ensemble
//   T7 trois immobiles, une manche : jamais plusieurs gagnants d'un coup (départage au tick près, ou manche nulle)
//   T8-T10 contre-vérification sceptique : tricheries (bord accroupi, double saut par-dessus le mur, vol pendant les
//      résultats), départs au mauvais moment (désertion, résultats, compte à rebours), deux parties et reload
//   T12 le maximum de joueurs (15) : points de départ distincts, plumes, manche jugée, aucune erreur
//   T11 « joueurs-min: 1 » : l'autre part pendant le compte à rebours : un entraînement, pas une partie finie d'office
//   T13 (2.13.1) les murs invisibles : sur chaque carte, un bot court le long du bord de chaque étage (en serrant le
//      bord) et saute vers l'extérieur depuis le bord : jamais bloqué par rien d'invisible, il tombe librement ; aucune
//      barrière à moins de quatre blocs d'un étage ; depuis l'étage du bas, il tombe jusqu'à l'élimination
//   T14 (2.13.1, contre-vérification) les trois cartes à 2 et à 15 joueurs (les autres mis spectateurs, « en vie ») :
//      relevé du monde (barrière la plus proche à 5 blocs ou plus, rien d'autre que les étages et leur TNT à moins de
//      5 blocs, mur fermé à chaque hauteur), course le long du bord de chaque étage, vols vers l'extérieur avec un ou
//      deux doubles sauts à la plume (enchaînés en l'air, ou sur place puis vers l'extérieur) : on tombe librement,
//      on ne se pose que sur un étage (ou plus bas), jamais plus haut que le mur ; T14_TAILLES, T14_CARTES
// Usage : node tntrun-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <T1 T2 … | tout>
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
const OUT = path.join(DIR, 'banc-tntrun');
fs.mkdirSync(OUT, { recursive: true });

/** Le dessus de l'étage du haut avec 4 étages (Plateaux.Y_BAS + 3 × Plateaux.ECART). */
const HAUT = 124;
const ETAGES = [100, 108, 116, 124];

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const pending = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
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
const plumes = (n) => { const m = rcon(`data get entity ${n} Inventory[{id:"minecraft:feather"}].count`).match(/: (\d+)$/m); return m ? Number(m[1]) : 0; };
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const block = (world, x, y, z, id) => /Test passed/.test(rcon(`execute in ${world} if block ${x} ${y} ${z} ${id}`));
const plein = (world, x, y, z) => /Test passed/.test(rcon(`execute in ${world} unless block ${x} ${y} ${z} minecraft:air`));
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
const mayfly = (n) => /1b/.test(rcon(`data get entity ${n} abilities.mayfly`));

async function join (name) {
  const bot = L.createBot(name);
  bot.barres = {};
  bot.on('bossBarCreated', (b) => { bot.barres[b.entityUUID] = b; });
  bot.on('bossBarUpdated', (b) => { bot.barres[b.entityUUID] = b; });
  bot.on('bossBarDeleted', (b) => { delete bot.barres[b.entityUUID]; });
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
/** Lance une partie de TNT Run sur cette carte avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots, carte, graine = 7) {
  for (const b of bots) b.chat('/qg rejoindre tntrun');
  await sleep(1200);
  rcon(`leqg minijeux lancer tntrun ${graine} ${carte}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_tntrun_/.test(dim(n) || '')), 25000, 400);
  return dim(names[0]);
}
/** Attend le départ d'une manche (la plume dans la barre). */
async function attendrePlume (names, ms = 25000) {
  return waitFor(() => names.every((n) => hasItem(n, 'minecraft:feather')), ms, 300);
}
/**
 * Garde un joueur debout : le téléporte toutes les {@code pas} ms sur un bloc encore là de l'étage du haut (en rond,
 * à {@code rayon} blocs du centre), jusqu'à ce que {@code fini()} soit vrai.
 */
async function garderDebout (name, arena, fini, { rayon = 5, pas = 350, max = 60000, depart = 0 } = {}) {
  const fin = Date.now() + max;
  let i = depart;
  while (!fini() && Date.now() < fin) {
    for (let k = 0; k < 40; k++) {
      const a = (i++ * 0.37) % (2 * Math.PI);
      const r = rayon + (i % 3);
      const x = Math.floor(Math.cos(a) * r);
      const z = Math.floor(Math.sin(a) * r);
      if (plein(arena, x, HAUT, z)) {
        rcon(`execute in ${arena} run tp ${name} ${x + 0.5} ${HAUT + 1} ${z + 0.5}`);
        break;
      }
    }
    await sleep(pas);
  }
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
/** Les compteurs mj.tntrun.* d'un joueur (écrits en arrière-plan : on attend qu'ils contiennent {@code cle}). */
async function compteurs (uuid, cle = null, min = 1) {
  rcon('leqg save');
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${uuid}.json`);
  const lire = () => {
    if (!fs.existsSync(f)) return {};
    const out = {};
    for (const m of fs.readFileSync(f, 'utf8').matchAll(/"(mj\.tntrun\.[a-z.-]+)"\s*:\s*(\d+)/g)) out[m[1]] = Number(m[2]);
    return out;
  };
  await sleep(1500);
  // les compteurs sont écrits en arrière-plan (et chaque minute) : attendre que la clé atteigne la valeur voulue
  if (cle) await waitFor(() => (lire()[cle] || 0) >= min, 75000, 1000);
  return lire();
}

/** Prépare des joueurs en survie, avec leur état « avant » (copie NBT et relevé). */
async function preparer (names, riche = []) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 300);
  for (const n of riche) rcon(`mjtest remplir ${n}`);
  for (const n of names) if (!riche.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`, `give ${n} minecraft:feather 5`);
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
  check(!/Test passed/.test(rcon(`execute if data entity ${n} Inventory[{components:{"minecraft:item_name":"Double saut"}}]`))
    && !/Test passed/.test(rcon(`execute if data entity ${n} Inventory[{id:"minecraft:feather",components:{"minecraft:custom_data":{}}}]`)),
  `${label} ${n} : pas de plume du TNT Run en survie`);
}
/** Le joueur tombe-t-il (pieds sous l'étage du haut) dans le temps donné ? */
const tombe = (n, ms) => waitFor(() => { const p = pos(n); return p && p.y < HAUT - 1; }, ms, 150);

const S = {};

S.T1 = async () => {
  const names = ['Tnt1', 'Tnt2', 'Tnt3', 'Tnt4'];
  const { bots, avant } = await preparer(names, ['Tnt1']);
  const [a, b, c, d] = bots;
  const uA = uuidOf('Tnt1'); const uB = uuidOf('Tnt2');
  const s0 = await compteurs(uA); const sb0 = await compteurs(uB);
  for (const x of bots) await depart(x);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'T1 quatre joueurs au salon');
  const tq = a.inbox.length;
  const arena = await lancer(bots, 'qg', 41);
  check(said(a, /Tu es dans la file de TNT Run/, tq), 'T1 file d\'attente du TNT Run', a.inbox.slice(tq).join(' | '));
  check(/^leqg:partie_tntrun_\d+$/.test(arena || ''), 'T1 arène du TNT Run créée', arena);
  await sleep(1500);
  check(names.every((n) => mode(n) === 2), 'T1 en aventure dans l\'arène');
  check(names.every((n) => { const p = pos(n); return p && Math.abs(p.y - (HAUT + 1)) < 0.6; }), 'T1 tous sur l\'étage du haut',
    names.map((n) => (pos(n) || {}).y).join(' '));
  check(names.every((n) => !hasItem(n, 'minecraft:feather')), 'T1 pas de plume avant le départ');
  const p0 = pos('Tnt1');
  a.setControlState('forward', true); await sleep(1500); a.clearControlStates();
  const p1 = pos('Tnt1');
  check(p0 && p1 && Math.hypot(p1.x - p0.x, p1.z - p0.z) < 0.2, 'T1 immobile pendant le compte à rebours', `${p0} → ${p1}`);
  const tStart = a.inbox.length;
  check(await attendrePlume(names), 'T1 « C\'est parti » : une plume chacun');
  const tDepart = Date.now();
  check(await saidSoon(a, /TNT Run : manche 1 sur 3\. Carte : Le QG\./, tStart), 'T1 règles et carte annoncées', a.inbox.slice(tStart).join(' | '));
  check(said(a, /2 doubles sauts par manche/, tStart), 'T1 la plume expliquée (2 doubles sauts)');
  check(names.every((n) => plumes(n) === 2), 'T1 la plume : deux exemplaires (deux doubles sauts)', names.map(plumes).join(' '));
  const pD = pos('Tnt4');
  const sous = { x: Math.floor(pD.x), z: Math.floor(pD.z) };
  check(block(arena, sous.x, HAUT - 1, sous.z, 'minecraft:tnt'), 'T1 de la TNT sous le sable');
  // pendant que le sol tient (3 s), le double saut ne part pas et n'est pas décompté
  const yg = pos('Tnt2').y;
  b.activateItem();
  const monteG = await waitFor(() => { const p = pos('Tnt2'); return p && p.y > yg + 1.0; }, 900, 40);
  check(!monteG && plumes('Tnt2') === 2, 'T1 pendant que le sol tient : pas de double saut (pas décompté)', `${yg} → ${(pos('Tnt2') || {}).y}, ${plumes('Tnt2')} plumes`);
  check(Math.abs(pos('Tnt4').y - (HAUT + 1)) < 0.1 && plein(arena, sous.x, HAUT, sous.z), 'T1 le sol tient au début de la manche');
  check(titresBarres(d).some((t) => /Le sol tient encore/.test(t)), 'T1 barre de boss : « Le sol tient encore… »', titresBarres(d).join(' | '));
  // fin du délai : la barre passe au rouge (« TNT Run · Manche 1 sur 3 »), puis les doubles sauts marchent
  check(await waitFor(() => titresBarres(d).some((t) => /TNT Run · Manche 1 sur 3/.test(t)), 4000, 50), 'T1 fin du délai : la barre de boss annonce la manche', titresBarres(d).join(' | '));
  const t1 = a.inbox.length;
  const keep = { done: false };
  const garde = garderDebout('Tnt1', arena, () => keep.done, { rayon: 4 });
  // double saut en appuyant deux fois sur Espace (le client demande à voler ; le vol devient un bond), puis à la
  // plume (clic droit)
  check(mayfly('Tnt3'), 'T1 au sol avec des doubles sauts : le jeu permet le « vol » (double Espace)');
  const y3 = pos('Tnt3').y;
  c._client.write('abilities', { flags: 2 });
  const monte3 = await waitFor(() => { const p = pos('Tnt3'); return p && p.y > y3 + 1.0; }, 1500, 40);
  check(monte3, 'T1 double Espace : un bond', `${y3} → ${(pos('Tnt3') || {}).y}`);
  const y0 = pos('Tnt2').y;
  b.activateItem();
  const monte = await waitFor(() => { const p = pos('Tnt2'); return p && p.y > y0 + 1.0; }, 1500, 40);
  check(monte, 'T1 double saut à la plume : un bond', `${y0} → ${(pos('Tnt2') || {}).y}`);
  check(plumes('Tnt2') === 1, 'T1 la plume : plus qu\'un exemplaire', String(plumes('Tnt2')));
  check(plumes('Tnt3') === 1 && !/flying: 1b/.test(rcon('data get entity Tnt3 abilities')), 'T1 double Espace : un double saut de moins, pas de vol',
    `${plumes('Tnt3')} ${rcon('data get entity Tnt3 abilities').trim().slice(-120)}`);
  // après le délai : rester immobile ne sauve pas, le sol tombe (sans explosion)
  check(await tombe('Tnt4', 6000), 'T1 immobile : le bloc sous les pieds tombe quand même (anti-camping)', `${Date.now() - tDepart} ms`);
  await sleep(300);
  check(!plein(arena, sous.x, HAUT, sous.z) && !plein(arena, sous.x, HAUT - 1, sous.z), 'T1 le sable et la TNT dessous ont disparu');
  check(!/Test passed/.test(rcon(`execute in ${arena} if entity @e[type=minecraft:tnt]`)), 'T1 aucune TNT allumée');
  const morts = await waitFor(() => ['Tnt2', 'Tnt3', 'Tnt4'].every((n) => mode(n) === 3), 25000, 300);
  check(morts, 'T1 les trois immobiles traversent les étages : éliminés (spectateurs)', ['Tnt2', 'Tnt3', 'Tnt4'].map(mode).join(' '));
  check(!said(a, /est tombé sous le dernier étage/, t1), 'T1 pas une ligne de chat par chute', a.inbox.slice(t1).join(' | '));
  check(names.every((n) => Number((rcon(`data get entity ${n} Health`).match(/: ([\d.]+)f/) || [])[1]) >= 20),
    'T1 aucun dégât (chute ni explosion)', names.map((n) => (rcon(`data get entity ${n} Health`).match(/: ([\d.]+)f/) || [])[1]).join(' '));
  await saidSoon(a, /Tnt1 gagne la manche 1 sur 3/, t1, 5000);
  keep.done = true;
  await garde;
  check(said(a, /Tnt1 gagne la manche 1 sur 3\. Points : Tnt1 1, Tnt\d 0, Tnt\d 0, Tnt\d 0\./, t1), 'T1 Tnt1 gagne la manche 1', a.inbox.slice(t1).join(' | '));
  check(said(a, /Ordre de chute : (Tnt[234], ){2}Tnt[234]\./, t1) && said(a, /Ordre de chute : .*Tnt4/, t1), 'T1 l\'ordre de chute dit à la fin de la manche', a.inbox.slice(t1).join(' | '));
  check(!hasItem('Tnt1', 'minecraft:feather'), 'T1 fin de manche : plus de plume');
  // manche 2 : étages remis à neuf, tout le monde sur l'étage du haut
  await waitFor(() => names.every((n) => mode(n) === 2), 9000, 300);
  check(names.every((n) => mode(n) === 2), 'T1 manche 2 : les éliminés reviennent en jeu');
  await sleep(500);
  check(names.every((n) => { const p = pos(n); return p && Math.abs(p.y - (HAUT + 1)) < 0.6; }), 'T1 manche 2 : tous sur l\'étage du haut');
  check(plein(arena, sous.x, HAUT, sous.z) && block(arena, sous.x, HAUT - 1, sous.z, 'minecraft:tnt'), 'T1 manche 2 : étages remis à neuf (sable et TNT)');
  const ok100 = [0, 1, 2, 3].every((i) => plein(arena, 0, ETAGES[i], 0));
  check(ok100, 'T1 manche 2 : les quatre étages pleins au milieu');
  check(await attendrePlume(names, 9000), 'T1 manche 2 : nouvelles plumes');
  check(await saidSoon(a, /TNT Run : Manche 2 sur 3 : c'est reparti !/, t1, 3000), 'T1 manche 2 : une seule ligne « c\'est reparti »', a.inbox.slice(t1).join(' | '));
  check(!said(a, /doubles sauts par manche/, t1), 'T1 manche 2 : les règles ne sont pas redites');
  check(names.every((n) => plumes(n) === 2), 'T1 manche 2 : deux doubles sauts chacun', names.map(plumes).join(' '));
  const t2 = a.inbox.length;
  const keep2 = { done: false };
  const garde2 = garderDebout('Tnt1', arena, () => keep2.done, { rayon: 6, depart: 17 });
  await waitFor(() => said(a, /TNT Run : Tnt1 gagne !/, t2), 30000, 300);
  keep2.done = true;
  await garde2;
  check(said(a, /Tnt1 gagne la manche 2 sur 3\. Points : Tnt1 2, Tnt\d 0, Tnt\d 0, Tnt\d 0\./, t2), 'T1 Tnt1 gagne la manche 2', a.inbox.slice(t2).join(' | '));
  check(said(a, /TNT Run : Tnt1 gagne !/, t2), 'T1 2 à 0 : partie gagnée sans troisième manche', a.inbox.slice(t2).join(' | '));
  check(said(a, /Tu as fait tomber \d+ blocs? et gagné 2 manches\./, t2), 'T1 bilan de Tnt1', a.inbox.slice(t2).join(' | '));
  check(said(b, /Tu as fait tomber \d+ blocs?, fait 1 double saut et gagné 0 manche\./, t2), 'T1 bilan de Tnt2 (1 double saut)', b.inbox.slice(t2).join(' | '));
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 15000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'T1 fin de partie : retour au salon');
  check(names.every((n) => hasItem(n, 'minecraft:compass') && !hasItem(n, 'minecraft:feather')), 'T1 au salon : la boussole, plus de plume');
  const tr = a.inbox.length - 30;
  check(await saidSoon(a, /Une revanche \? \[Rejouer au TNT Run\]/, Math.max(0, tr), 5000), 'T1 au salon : la revanche est proposée', a.inbox.slice(-5).join(' | '));
  check(!mayfly('Tnt1') && !mayfly('Tnt2'), 'T1 au salon : plus de « vol » (double saut)');
  await sleep(2000);
  check(arenaDirs().length === 0, 'T1 arène supprimée du disque', arenaDirs().join(', '));
  const s1 = await compteurs(uA, 'mj.tntrun.parties', (s0['mj.tntrun.parties'] || 0) + 1);
  const sb1 = await compteurs(uB, 'mj.tntrun.parties', (sb0['mj.tntrun.parties'] || 0) + 1);
  const dl = (s, t, k) => (t[k] || 0) - (s[k] || 0);
  check(dl(s0, s1, 'mj.tntrun.parties') === 1 && dl(s0, s1, 'mj.tntrun.victoires') === 1 && dl(s0, s1, 'mj.tntrun.manches') === 2,
    'T1 stats de Tnt1 : 1 partie, 1 victoire, 2 manches', JSON.stringify(s1));
  check(dl(s0, s1, 'mj.tntrun.blocs') > 0 && (s1['mj.tntrun.plus-longue-manche'] || 0) >= 5, 'T1 stats de Tnt1 : blocs tombés, plus longue manche', JSON.stringify(s1));
  check(dl(sb0, sb1, 'mj.tntrun.doubles-sauts') === 1 && dl(sb0, sb1, 'mj.tntrun.victoires') === 0, 'T1 stats de Tnt2 : 1 double saut, 0 victoire', JSON.stringify(sb1));
  for (const x of bots) await retour(x);
  check(names.every((n) => dim(n) === 'minecraft:overworld'), 'T1 /survie : tous en survie');
  for (const n of names) comparerSurvie(n, avant[n], 'T1', 2400, 1500);
  check(names.every((n) => !mayfly(n)), 'T1 en survie : pas de vol');
  check(!/Graves.*\bTnt\d|tombe de Tnt\d/i.test(logText()), 'T1 GravesX : aucune tombe');
  check(!/TNT Run : .*état.* de bloc inconnu/.test(logText()), 'T1 aucun état de bloc inconnu dans la carte');
  check(!/TNT Run : erreur/.test(logText()), 'T1 aucune erreur du jeu dans la console');
  check(pending().length === 0, 'T1 plus aucun coffre en cours');
  for (const x of bots) await quit(x);
};

S.T2 = async () => {
  const { bots, avant } = await preparer(['Seul1']);
  const [a] = bots;
  await depart(a);
  const tq = a.inbox.length;
  a.chat('/qg rejoindre tntrun');
  await sleep(1000);
  check(said(a, /Il manque encore 1 joueur\./, tq), 'T2 seul dans la file : il manque 1 joueur', a.inbox.slice(tq).join(' | '));
  rcon('leqg minijeux lancer tntrun 5 mine');
  await waitFor(() => /^leqg:partie_tntrun_/.test(dim('Seul1') || ''), 25000, 400);
  const arena = dim('Seul1');
  check(/^leqg:partie_tntrun_/.test(arena || ''), 'T2 partie lancée par l\'admin avec un seul joueur', arena);
  const t0 = a.inbox.length;
  check(await attendrePlume(['Seul1']), 'T2 entraînement : la plume (pas d\'annulation faute de joueurs)');
  check(await saidSoon(a, /TNT Run : entraînement\. Carte : La Mine\./, t0), 'T2 entraînement annoncé, carte « La Mine »', a.inbox.slice(t0).join(' | '));
  const p = pos('Seul1');
  check(['sand', 'sandstone', 'smooth_sandstone'].some((id) => block(arena, Math.floor(p.x), HAUT, Math.floor(p.z), `minecraft:${id}`)),
    'T2 du sable sous les pieds (étage du haut de la Mine)');
  check(await waitFor(() => mode('Seul1') === 3 || dim('Seul1') === 'leqg:minijeux', 20000, 200), 'T2 immobile : tombé sous le dernier étage');
  await sleep(1500);
  check(said(a, /TNT Run : Entraînement terminé\./, t0), 'T2 « Entraînement terminé. »', a.inbox.slice(t0).join(' | '));
  check(said(a, /Entraînement : tu as tenu \d+:\d\d et fait tomber [4-9] blocs\./, t0), 'T2 bilan de l\'entraînement (au moins un bloc par étage)', a.inbox.slice(t0).join(' | '));
  await waitFor(() => dim('Seul1') === 'leqg:minijeux', 15000, 500);
  check(dim('Seul1') === 'leqg:minijeux', 'T2 retour au salon');
  await sleep(3000);
  check(!said(a, /Une revanche/, t0), 'T2 entraînement : pas de revanche proposée');
  await retour(a);
  comparerSurvie('Seul1', avant.Seul1, 'T2');
  await quit(a);
};

S.T3 = async () => {
  const names = ['Fuite1', 'Fuite2', 'Fuite3'];
  const { bots, avant } = await preparer(names, ['Fuite3']);
  let [a, b, c] = bots;
  for (const x of bots) await depart(x);
  const arena = await lancer(bots, 'nuages', 13);
  check(await attendrePlume(names), 'T3 partie lancée');
  await sleep(3500); // après le sol solide : ça tombe sous les pieds
  const t = a.inbox.length;
  await quit(c);
  await sleep(2000);
  check(said(a, /Fuite3 abandonne\. 2 joueurs en vie\./, t), 'T3 déconnexion en pleine manche : abandon annoncé', a.inbox.slice(t).join(' | '));
  c = await join('Fuite3');
  await sleep(1500);
  check(dim('Fuite3') === 'minecraft:overworld', 'T3 reconnexion : Fuite3 en survie', dim('Fuite3'));
  comparerSurvie('Fuite3', avant.Fuite3, 'T3');
  check(!mayfly('Fuite3'), 'T3 reconnexion : pas de vol en survie');
  const t2 = a.inbox.length;
  const ok = dim('Fuite1') === arena && dim('Fuite2') === arena;
  check(ok, 'T3 la partie continue pour les deux autres');
  await retour(b);
  await sleep(2000);
  check(said(a, /TNT Run : Fuite1 gagne !/, t2), 'T3 /survie de Fuite2 : Fuite1 gagne par forfait', a.inbox.slice(t2).join(' | '));
  comparerSurvie('Fuite2', avant.Fuite2, 'T3');
  await waitFor(() => dim('Fuite1') === 'leqg:minijeux', 15000, 500);
  check(dim('Fuite1') === 'leqg:minijeux', 'T3 Fuite1 au salon');
  await retour(a);
  comparerSurvie('Fuite1', avant.Fuite1, 'T3');
  await sleep(3000);
  check(arenaDirs().length === 0, 'T3 arène supprimée');
  for (const x of [a, b, c]) await quit(x);
};

S.T4 = async () => {
  const names = ['Crash1', 'Crash2'];
  const { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  const arena = await lancer(bots, 'nuages', 21);
  check(await attendrePlume(names), 'T4 partie lancée');
  bots[0].activateItem(); // un double saut en l'air au moment du plantage
  await sleep(4000);
  rcon('save-all flush');
  await sleep(2500);
  const dirs = arenaDirs();
  kill9();
  check(dirs.length === 1, 'T4 arène sur le disque au moment du plantage', `${arena} ${dirs.join(', ')}`);
  start();
  check(arenaDirs().length === 0, 'T4 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
  check(/ancienne arène supprimée/.test(logText()), 'T4 « 1 ancienne arène supprimée » dans la console');
  const again = [];
  for (const n of names) again.push(await join(n));
  await sleep(1500);
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `T4 ${n} en survie à la connexion`);
    comparerSurvie(n, avant[n], 'T4');
    check(!mayfly(n), `T4 ${n} : pas de vol en survie`);
  }
  check(pending().length === 0, 'T4 coffres rendus, plus aucun en cours');
  for (const x of again) await quit(x);
};

S.T5 = async () => {
  const names = ['Carte1', 'Carte2'];
  const { bots, avant } = await preparer(names);
  const v = await join('Regard1');
  await settle('Regard1', 300);
  for (const x of [...bots, v]) await depart(x);
  const sols = {
    qg: ['light_blue_concrete_powder', 'light_blue_concrete', 'white_concrete_powder'],
    mine: ['sand', 'sandstone', 'smooth_sandstone'],
    nuages: ['white_concrete_powder', 'white_concrete', 'light_blue_concrete_powder']
  };
  const noms = { qg: 'Le QG', mine: 'La Mine', nuages: 'Les Nuages' };
  for (const carte of ['qg', 'mine', 'nuages']) {
    const l0 = logText().length;
    const t = bots[0].inbox.length;
    const arena = await lancer(bots, carte, 100 + carte.length);
    check(/^leqg:partie_tntrun_/.test(arena || ''), `T5 ${carte} : arène créée`, arena);
    check(await attendrePlume(names), `T5 ${carte} : partie lancée`);
    // l'annonce suit la plume dans le même tick : elle peut arriver juste après
    await waitFor(() => said(bots[0], new RegExp(`Carte : ${noms[carte]}\\.`), t), 4000, 200);
    check(said(bots[0], new RegExp(`Carte : ${noms[carte]}\\.`), t), `T5 ${carte} : carte annoncée`, bots[0].inbox.slice(t).join(' | '));
    const p = pos('Carte1');
    const x = Math.floor(p.x); const z = Math.floor(p.z);
    const sol = sols[carte].find((id) => block(arena, x, HAUT, z, `minecraft:${id}`));
    check(sol, `T5 ${carte} : le bon sol sous les pieds`, sol || rcon(`execute in ${arena} run data get block ${x} ${HAUT} ${z}`).trim());
    check(block(arena, x, HAUT - 1, z, 'minecraft:tnt'), `T5 ${carte} : de la TNT dessous`);
    const lg = logText().slice(l0);
    check(!/état(s)? de bloc inconnu/.test(lg), `T5 ${carte} : aucun état de bloc inconnu`, (lg.match(/.*inconnu.*/g) || []).join(' || ').slice(0, 400));
    // un joueur du salon regarde : au point des spectateurs, en spectateur, avec la barre de boss
    v.chat('/qg regarder');
    await waitFor(() => dim('Regard1') === arena && mode('Regard1') === 3, 8000, 250);
    const s = pos('Regard1');
    // QG et Nuages : dans l'air au-dessus ; la Mine (fermée par sa voûte) : sur la corniche au sud, au-dessus du
    // premier étage, face à la fenêtre ouverte de l'échafaudage
    const bienPlace = s && (carte === 'mine' ? s.y > ETAGES[0] && s.z > 20 : s.y > HAUT + 8);
    check(dim('Regard1') === arena && mode('Regard1') === 3 && bienPlace, `T5 ${carte} : /qg regarder, au point des spectateurs`, `${dim('Regard1')} ${s}`);
    await sleep(1500);
    check(titresBarres(v).some((x) => /TNT Run|Le sol tient/.test(x)), `T5 ${carte} : le spectateur voit la barre de boss`, titresBarres(v).join(' | '));
    rcon('leqg minijeux arreter tout');
    await waitFor(() => [...names, 'Regard1'].every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    check([...names, 'Regard1'].every((n) => dim(n) === 'leqg:minijeux'), `T5 ${carte} : partie arrêtée, tous au salon`);
    await sleep(1200);
    check(Object.keys(v.barres).length === 0 && Object.keys(bots[0].barres).length === 0, `T5 ${carte} : plus de barre de boss au salon`,
      titresBarres(v).join(' | '));
  }
  await sleep(3000);
  check(arenaDirs().length === 0, 'T5 arènes supprimées', arenaDirs().join(', '));
  for (const x of [...bots, v]) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'T5');
  for (const x of [...bots, v]) await quit(x);
};

S.T6 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const tnt = orig.slice(orig.indexOf('\n  tntrun:'));
  const tnt2 = tnt.replace(/sol-solide-secondes: \d+/, 'sol-solide-secondes: 10').replace(/duree-manche-secondes: \d+/, 'duree-manche-secondes: 30')
    .replace(/\n {4}manches: \d+/, '\n    manches: 1');
  fs.writeFileSync(cfg, orig.replace(tnt, tnt2));
  rcon('leqg reload');
  try {
    const names = ['Temps1', 'Temps2'];
    const { bots, avant } = await preparer(names);
    const [a, b] = bots;
    for (const x of bots) await depart(x);
    const arena = await lancer(bots, 'qg', 61);
    check(await attendrePlume(names), 'T6 partie lancée');
    const t0 = a.inbox.length;
    await sleep(600);
    check(titresBarres(a).some((t) => /Le sol tient encore (9|10) secondes/.test(t)), 'T6 barre de boss : « Le sol tient encore 10 secondes » (réglage changé à chaud)', titresBarres(a).join(' | '));
    // pendant le délai : refusé, pas décompté
    await waitFor(() => a.entity && a.entity.onGround, 3000, 50);
    const yg = pos('Temps1').y;
    a.activateItem();
    const monteG = await waitFor(() => { const p = pos('Temps1'); return p && p.y > yg + 1.2; }, 900, 50);
    check(!monteG && plumes('Temps1') === 2, 'T6 le sol tient : le double saut ne part pas', `${plumes('Temps1')} plumes`);
    await waitFor(() => titresBarres(a).some((t) => /TNT Run · Manche 1 sur 1/.test(t)), 12000, 100);
    // Temps2 reste debout ; Temps1 est remis sur un bloc plein avant chaque essai (le sol tombe maintenant)
    const k0 = { done: false };
    const g0 = garderDebout('Temps2', arena, () => k0.done, { rayon: 7, pas: 400, max: 20000, depart: 9 });
    const sauts = [];
    for (let i = 0; i < 3; i++) {
      for (let j = 0; j < 40; j++) {
        const ang = (i * 13 + j) * 0.37; const x = Math.floor(Math.cos(ang) * 3); const z = Math.floor(Math.sin(ang) * 3);
        if (plein(arena, x, HAUT, z)) { rcon(`execute in ${arena} run tp Temps1 ${x + 0.5} ${HAUT + 1} ${z + 0.5}`); break; }
      }
      await sleep(150);
      await waitFor(() => a.entity && a.entity.onGround, 2000, 30);
      const y0 = pos('Temps1').y;
      a.activateItem();
      sauts.push(await waitFor(() => { const p = pos('Temps1'); return p && p.y > y0 + 1.2; }, 1000, 40));
      await sleep(700);
    }
    k0.done = true;
    await g0;
    check(sauts[0] && sauts[1] && !sauts[2], 'T6 deux doubles sauts, pas un de plus', sauts.join(' '));
    check(!hasItem('Temps1', 'minecraft:feather'), 'T6 la plume a disparu après le dernier double saut');
    check(!mayfly('Temps1'), 'T6 plus de double Espace non plus');
    // les deux restent debout jusqu'au bout de la manche (30 s) : ils la gagnent ensemble
    const k = { done: false };
    const g1 = garderDebout('Temps1', arena, () => k.done, { rayon: 3, pas: 400, max: 40000 });
    const g2 = garderDebout('Temps2', arena, () => k.done, { rayon: 7, pas: 400, max: 40000, depart: 9 });
    await waitFor(() => said(a, /TNT Run : (Égalité|.*gagnent)/, t0) || said(a, /Temps1 et Temps2/, t0), 40000, 300);
    k.done = true;
    await g1; await g2;
    check(said(a, /temps écoulé : Temps[12] et Temps[12] gagnent la manche 1 sur 1/, t0), 'T6 au temps : les deux debout gagnent la manche ensemble', a.inbox.slice(t0).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'T6');
    for (const x of bots) await quit(x);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

// T7 trois joueurs immobiles (une manche) : ils traversent les étages au même rythme ; jamais plusieurs gagnants
// d'un coup (départage au tick près, sinon « personne ne tient : manche nulle ») ; personne ne marque sans avoir
// fait tomber de bloc ; s'il n'y a aucun point, la partie finit sans gagnant
S.T7 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const tnt = orig.slice(orig.indexOf('\n  tntrun:'));
  fs.writeFileSync(cfg, orig.replace(tnt, tnt.replace(/\n {4}manches: \d+/, '\n    manches: 1')));
  rcon('leqg reload');
  try {
    const names = ['Immo1', 'Immo2', 'Immo3'];
    const { bots, avant } = await preparer(names);
    const [a] = bots;
    for (const x of bots) await depart(x);
    await lancer(bots, 'qg', 71);
    check(await attendrePlume(names), 'T7 partie lancée');
    const t0 = a.inbox.length;
    await waitFor(() => said(a, /TNT Run : (personne ne tient|Immo\d gagne|.*gagnent|personne ne gagne)/, t0), 40000, 300);
    const ligne = a.inbox.slice(t0).find((m) => /TNT Run : (personne|Immo|.*gagnent)/.test(m)) || '';
    check(/personne ne tient : manche 1 sur 1 nulle|Immo\d gagne la manche 1 sur 1/.test(ligne) && !/gagnent/.test(ligne),
      'T7 immobiles : jamais plusieurs gagnants ensemble', ligne);
    if (/nulle/.test(ligne)) {
      check(await saidSoon(a, /TNT Run : Personne n'a gagné de manche\./, t0, 6000), 'T7 aucune manche gagnée : partie sans gagnant', a.inbox.slice(t0).join(' | '));
    }
    check(said(a, /Ordre de chute : Immo\d, Immo\d, Immo\d\./, t0), 'T7 l\'ordre de chute', a.inbox.slice(t0).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
    for (const x of bots) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'T7');
    for (const x of bots) await quit(x);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

// ── Contre-vérification sceptique (avant publication de la 2.7.0) ──

/** Garde un joueur debout tant que {@code drapeau.done} est faux (garderDebout lancé en arrière-plan). */
function garder (name, arena, opts = {}) {
  const drapeau = { done: false };
  drapeau.p = garderDebout(name, arena, () => drapeau.done, { max: 120000, ...opts });
  return drapeau;
}
const fin = async (d) => { d.done = true; await d.p; };
/** Deux colonnes voisines (x, z) et (x+1, z) encore pleines de l'étage du haut, loin du centre. */
function bordLibre (arena) {
  for (const z of [0, -1, 1, -2, 2]) {
    for (const x of [-9, -8, -10, 8, 9, -7]) {
      if (plein(arena, x, HAUT, z) && plein(arena, x + 1, HAUT, z) && plein(arena, x - 1, HAUT, z)) return { x, z };
    }
  }
  return null;
}

// T8 tricherie : (a) accroupi au bord d'un trou, sur un bloc qu'on ne touche que de 0,0005 : le bloc tombe quand même
// (avant : il ne tombait jamais, on pouvait attendre là toute la manche) ; (b) le double saut ne part pas quand on est
// déjà haut au-dessus de l'étage du haut (avant : en enchaînant les doubles sauts, on passait par-dessus le mur
// invisible) ; (c) partie arrêtée par l'admin en pleine manche : plus de « vol » permis ni de plume pendant les
// résultats (avant : un joueur au sol avec un double saut en réserve pouvait voler dans l'arène)
S.T8 = async () => {
  const names = ['Bord1', 'Bord2'];
  const { bots, avant } = await preparer(names);
  const [a, b] = bots;
  for (const x of bots) await depart(x);
  const arena = await lancer(bots, 'qg', 81);
  check(await attendrePlume(names), 'T8 partie lancée');
  check(await waitFor(() => titresBarres(a).some((t) => /TNT Run · Manche 1 sur 3/.test(t)), 6000, 50), 'T8 le sol tombe');
  const gA = garder('Bord1', arena, { rayon: 3 });
  const gB = garder('Bord2', arena, { rayon: 5, depart: 9 });
  await sleep(1500);
  // (b) le plafond du double saut
  await fin(gB);
  const c = bordLibre(arena);
  check(c, 'T8 deux colonnes pleines trouvées sur l\'étage du haut', JSON.stringify(c));
  rcon(`execute in ${arena} run tp Bord2 ${c.x + 0.5} ${HAUT + 6} ${c.z + 0.5}`);
  await sleep(60);
  const avantPlafond = plumes('Bord2');
  b.activateItem();
  await sleep(500);
  check(avantPlafond === 2 && plumes('Bord2') === 2, 'T8 déjà haut au-dessus de l\'étage du haut : pas de double saut (plume gardée)', `${avantPlafond} → ${plumes('Bord2')}`);
  const gB2 = garder('Bord2', arena, { rayon: 5, depart: 3 });
  await sleep(800);
  await fin(gB2);
  const yb = pos('Bord2').y;
  b.activateItem();
  check(await waitFor(() => plumes('Bord2') === 1, 1500, 50), 'T8 près du sol : le double saut part', `${yb} ${plumes('Bord2')}`);
  const gB3 = garder('Bord2', arena, { rayon: 5, depart: 17 });
  // (a) accroupi au bord d'un trou
  await fin(gA);
  const e = bordLibre(arena) || c;
  rcon(`execute in ${arena} run setblock ${e.x + 1} ${HAUT} ${e.z} minecraft:air`, `execute in ${arena} run setblock ${e.x + 1} ${HAUT - 1} ${e.z} minecraft:air`);
  a.setControlState('sneak', true);
  rcon(`execute in ${arena} run tp Bord1 ${e.x + 1.2995} ${HAUT + 1} ${e.z + 0.5}`);
  const tombeBord = await waitFor(() => { const p = pos('Bord1'); return p && p.y < HAUT - 1; }, 4000, 100);
  check(tombeBord && !plein(arena, e.x, HAUT, e.z), 'T8 accroupi au bord d\'un trou : le bloc qui le porte tombe quand même',
    `${JSON.stringify(pos('Bord1'))} bloc ${plein(arena, e.x, HAUT, e.z) ? 'encore là' : 'tombé'}`);
  a.setControlState('sneak', false);
  const gA2 = garder('Bord1', arena, { rayon: 3, depart: 5 });
  await sleep(1500);
  // (c) partie arrêtée par l'admin : on arrête de téléporter, Bord2 reste au sol avec un double saut en réserve
  await fin(gA2); await fin(gB3);
  await waitFor(() => mayfly('Bord2'), 2000, 100);
  const volAvant = mayfly('Bord2');
  const t0 = a.inbox.length;
  const id = arena.replace(/^leqg:/, '');
  rcon(`leqg minijeux arreter tout`);
  check(await saidSoon(a, /partie arrêtée/, t0, 4000), 'T8 partie arrêtée par l\'admin', `${id} ${a.inbox.slice(t0).join(' | ')}`);
  await sleep(1000);
  check(volAvant && !mayfly('Bord2') && plumes('Bord2') === 0, 'T8 pendant les résultats : plus de vol permis, plus de plume',
    `vol avant ${volAvant}, après ${mayfly('Bord2')}, ${plumes('Bord2')} plumes`);
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'T8');
  for (const x of bots) await quit(x);
};

// T9 partir au mauvais moment : (a) entraînement seul abandonné par une déconnexion en pleine manche : partie
// désertée, aucune stat mj.tntrun.* comptée (avant : les blocs tombés étaient comptés) ; (b) /survie du gagnant de la
// manche 1 pendant les résultats : l'autre gagne par forfait ; (c) déconnexion pendant le compte à rebours de la manche
// 2 : forfait aussi ; survie identique pour tous
S.T9 = async () => {
  // (a)
  {
    const { bots, avant } = await preparer(['Deserte1']);
    const [a] = bots;
    const u = uuidOf('Deserte1');
    const s0 = await compteurs(u);
    await depart(a);
    a.chat('/qg rejoindre tntrun');
    await sleep(1200);
    rcon('leqg minijeux lancer tntrun 91 qg');
    await waitFor(() => /^leqg:partie_tntrun_/.test(dim('Deserte1') || ''), 25000, 400);
    const arena = dim('Deserte1');
    check(await attendrePlume(['Deserte1']), 'T9 entraînement lancé');
    await waitFor(() => titresBarres(a).some((t) => /TNT Run · Entraînement/.test(t)), 6000, 50);
    const g = garder('Deserte1', arena, { rayon: 4 });
    await sleep(3000);
    await fin(g);
    await quit(a);
    await waitFor(() => arenaDirs().length === 0, 20000, 500);
    await sleep(3000);
    const s1 = await compteurs(u);
    await sleep(4000);
    const s2 = await compteurs(u);
    check((s2['mj.tntrun.blocs'] || 0) === (s0['mj.tntrun.blocs'] || 0) && (s2['mj.tntrun.parties'] || 0) === (s0['mj.tntrun.parties'] || 0),
      'T9 entraînement déserté : aucune stat mj.tntrun.* comptée', `${JSON.stringify(s0)} → ${JSON.stringify(s1)} → ${JSON.stringify(s2)}`);
    const again = await join('Deserte1');
    await sleep(1500);
    check(dim('Deserte1') === 'minecraft:overworld', 'T9 Deserte1 en survie à la connexion');
    comparerSurvie('Deserte1', avant.Deserte1, 'T9');
    await quit(again);
  }
  // (b) et (c)
  for (const [k, quand] of [['b', 'resultats'], ['c', 'depart']]) {
    const names = [`Fin${k}1`, `Fin${k}2`];
    const { bots, avant } = await preparer(names);
    const [a, b] = bots;
    for (const x of bots) await depart(x);
    const arena = await lancer(bots, 'mine', 92);
    check(await attendrePlume(names), `T9${k} partie lancée`);
    await waitFor(() => titresBarres(a).some((t) => /TNT Run · Manche 1 sur 3/.test(t)), 6000, 50);
    const g = garder(names[1], arena, { rayon: 4 });
    await sleep(800);
    const t0 = a.inbox.length;
    rcon(`execute in ${arena} run tp ${names[0]} 0.5 60 0.5`);
    check(await saidSoon(a, new RegExp(`${names[1]} gagne la manche 1 sur 3`), t0, 6000), `T9${k} ${names[1]} gagne la manche 1`, a.inbox.slice(t0).join(' | '));
    await fin(g);
    const t1 = a.inbox.length;
    let partie = b;
    if (quand === 'resultats') {
      await retour(b);
      check(dim(names[1]) === 'minecraft:overworld', `T9${k} /survie de ${names[1]} pendant les résultats : en survie`);
    } else {
      await waitFor(() => titresBarres(a).some((t) => /Manche 2 sur 3 : prépare-toi/.test(t)), 8000, 50);
      await quit(b);
      partie = null;
    }
    check(await saidSoon(a, new RegExp(`TNT Run : ${names[0]} gagne !`), t1, 6000), `T9${k} ${names[0]} gagne par forfait`, a.inbox.slice(t1).join(' | '));
    check(said(a, new RegExp(`${names[1]} abandonne\\.`), t1) && !said(a, /abandonne\. \d+ joueurs? en vie/, t1),
      `T9${k} entre deux manches : « ${names[1]} abandonne. », sans « 0 joueur en vie »`, a.inbox.slice(t1).join(' | '));
    await waitFor(() => dim(names[0]) === 'leqg:minijeux', 20000, 500);
    check(dim(names[0]) === 'leqg:minijeux', `T9${k} ${names[0]} revient au salon`);
    await retour(a);
    if (!partie) {
      bots[1] = await join(names[1]);
      await sleep(1500);
    }
    for (const n of names) comparerSurvie(n, avant[n], `T9${k}`);
    for (const x of bots) await quit(x);
  }
  await sleep(3000);
  check(arenaDirs().length === 0, 'T9 arènes supprimées');
  check(pending().length === 0, 'T9 coffres rendus, plus aucun en cours', pending().join(', '));
};

// T10 deux parties de TNT Run en même temps (deux arènes), et « leqg reload » en pleine partie : chaque arène a son
// sol, chaque partie finit avec le bon gagnant, la survie de tous est identique
S.T10 = async () => {
  const names = ['Duo1', 'Duo2', 'Duo3', 'Duo4'];
  const { bots, avant } = await preparer(names);
  const [a, b, c, d] = bots;
  for (const x of bots) await depart(x);
  // chacun est gardé debout dès le départ de sa partie (immobile, il tomberait de lui-même avant le reload)
  const arena1 = await lancer([a, b], 'qg', 101);
  check(await attendrePlume(['Duo1', 'Duo2']), 'T10 partie 1 lancée');
  const g1 = garder('Duo1', arena1, { rayon: 4 });
  const g3 = garder('Duo2', arena1, { rayon: 7, depart: 11 });
  const arena2 = await lancer([c, d], 'nuages', 102);
  check(arena1 && arena2 && arena1 !== arena2, 'T10 deux arènes', `${arena1} ${arena2}`);
  check(await attendrePlume(['Duo3', 'Duo4']), 'T10 partie 2 lancée');
  const g2 = garder('Duo4', arena2, { rayon: 4 });
  const g4 = garder('Duo3', arena2, { rayon: 7, depart: 11 });
  await waitFor(() => titresBarres(a).some((t) => /TNT Run · Manche 1/.test(t)) && titresBarres(c).some((t) => /TNT Run · Manche 1/.test(t)), 8000, 50);
  await sleep(1000);
  rcon('leqg reload');
  await sleep(1500);
  await fin(g3); await fin(g4);
  const ta = a.inbox.length; const tc = c.inbox.length;
  check(!said(a, /gagne la manche \d/, 0) && !said(c, /gagne la manche \d/, 0), 'T10 personne n\'est encore tombé au moment du reload');
  rcon(`execute in ${arena1} run tp Duo2 0.5 60 0.5`, `execute in ${arena2} run tp Duo3 0.5 60 0.5`);
  check(await saidSoon(a, /Duo1 gagne la manche 1 sur 3/, ta, 6000), 'T10 arène 1 : Duo1 gagne la manche 1 (après le reload)', a.inbox.slice(ta).join(' | '));
  check(await saidSoon(c, /Duo4 gagne la manche 1 sur 3/, tc, 6000), 'T10 arène 2 : Duo4 gagne la manche 1', c.inbox.slice(tc).join(' | '));
  check(!said(a, /Duo4|Duo3/, ta) && !said(c, /Duo1|Duo2/, tc), 'T10 chaque partie ne parle que de ses joueurs');
  await fin(g1); await fin(g2);
  rcon('leqg minijeux arreter tout');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 25000, 500);
  for (const x of bots) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'T10');
  for (const x of bots) await quit(x);
  await sleep(3000);
  check(arenaDirs().length === 0, 'T10 arènes supprimées');
};

// T11 « joueurs-min: 1 » : deux joueurs lancent une partie, l'un se déconnecte pendant le compte à rebours dans
// l'arène : l'autre fait un entraînement (une manche, « Entraînement terminé. »). Avant : la partie, pas « seule »
// (deux participants), finissait dès le départ (« personne ne gagne la manche 1 sur 3 », puis « Personne n'a gagné de
// manche ») sans qu'on ait pu jouer
S.T11 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const tnt = orig.slice(orig.indexOf('\n  tntrun:'));
  fs.writeFileSync(cfg, orig.replace(tnt, tnt.replace(/joueurs-min: \d+/, 'joueurs-min: 1')));
  rcon('leqg reload');
  try {
    const names = ['Seul1', 'Seul2'];
    const { bots, avant } = await preparer(names);
    const [a, b] = bots;
    const u = uuidOf('Seul1');
    const s0 = await compteurs(u);
    for (const x of bots) await depart(x);
    for (const x of bots) x.chat('/qg rejoindre tntrun');
    await sleep(1200);
    rcon('leqg minijeux lancer tntrun 111 qg');
    await waitFor(() => names.every((n) => /^leqg:partie_tntrun_/.test(dim(n) || '')), 25000, 300);
    const arena = dim('Seul1');
    check(/^leqg:partie_tntrun_/.test(arena || ''), 'T11 les deux dans l\'arène (compte à rebours)', arena);
    const t0 = a.inbox.length;
    await quit(b);
    check(await attendrePlume(['Seul1']), 'T11 la partie part quand même pour Seul1');
    await sleep(800);
    check(!said(a, /Seul1 gagne/, t0), 'T11 pas de victoire par forfait au départ', a.inbox.slice(t0).join(' | '));
    check(said(a, /TNT Run : entraînement\./, t0) || titresBarres(a).some((t) => /Entraînement|Le sol tient/.test(t)),
      'T11 c\'est un entraînement', `${a.inbox.slice(t0).join(' | ')} / ${titresBarres(a).join(' | ')}`);
    // il se laisse tomber : « Entraînement terminé. »
    const t1 = a.inbox.length;
    rcon(`execute in ${arena} run tp Seul1 0.5 60 0.5`);
    check(await saidSoon(a, /TNT Run : Entraînement terminé\./, t1, 8000), 'T11 « Entraînement terminé. »', a.inbox.slice(t1).join(' | '));
    await waitFor(() => dim('Seul1') === 'leqg:minijeux', 20000, 500);
    const s1 = await compteurs(u, 'mj.tntrun.parties', (s0['mj.tntrun.parties'] || 0) + 1);
    check((s1['mj.tntrun.victoires'] || 0) === (s0['mj.tntrun.victoires'] || 0), 'T11 aucune victoire comptée',
      `${JSON.stringify(s0)} → ${JSON.stringify(s1)}`);
    await retour(a);
    bots[1] = await join('Seul2');
    await sleep(1500);
    check(dim('Seul2') === 'minecraft:overworld', 'T11 Seul2 en survie à la connexion');
    for (const n of names) comparerSurvie(n, avant[n], 'T11');
    for (const x of bots) await quit(x);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

// T12 le maximum de joueurs (15, joueurs-max par défaut) sur « Les Nuages » : tous entrent, chacun sur son propre point
// de départ de l'étage du haut, avec sa plume ; immobiles, tout le monde finit par tomber : une manche jugée sans
// erreur (un seul gagnant ou manche nulle), puis la partie est arrêtée ; aucune erreur du jeu dans le journal ;
// survie identique pour tous
S.T12 = async () => {
  const names = Array.from({ length: 15 }, (_, i) => `Max${i + 1}`);
  const { bots, avant } = await preparer(names);
  const a = bots[0];
  const log0 = logText().length;
  for (const x of bots) await depart(x, 12000);
  for (const b of bots) b.chat('/qg rejoindre tntrun');
  await sleep(1500);
  rcon('leqg minijeux lancer tntrun 121 nuages');
  await waitFor(() => names.every((n) => /^leqg:partie_tntrun_/.test(dim(n) || '')), 40000, 500);
  const arena = dim(names[0]);
  check(names.every((n) => dim(n) === arena), 'T12 les 15 dans la même arène', arena);
  check(await attendrePlume(names, 40000), 'T12 les 15 ont leur plume');
  const ps = names.map((n) => pos(n));
  const cles = new Set(ps.map((p) => p && `${Math.floor(p.x)},${Math.floor(p.z)}`));
  check(ps.every((p) => p && Math.abs(p.y - (HAUT + 1)) < 0.01) && cles.size === 15, 'T12 chacun sur son point de l\'étage du haut',
    ps.map((p) => p && `${p.x.toFixed(1)},${p.y.toFixed(1)},${p.z.toFixed(1)}`).join(' '));
  const t0 = a.inbox.length;
  const fini = await saidSoon(a, /(gagne la manche 1 sur 3|manche 1 sur 3 nulle|personne ne gagne la manche 1)/, t0, 90000);
  const gagnants = a.inbox.slice(t0).filter((m) => /gagnent la manche/.test(m));
  check(fini && gagnants.length === 0 && !said(a, /Points : [^.]*0, [^.]*0, /, t0) && said(a, /(les autres 0|0 pour tout le monde)\./, t0), 'T12 la manche 1 est jugée (un gagnant ou personne, jamais plusieurs), points courts (« les autres 0 »)', a.inbox.slice(t0).filter((m) => /manche|Ordre/.test(m)).join(' | '));
  rcon('leqg minijeux arreter tout');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 30000, 500);
  const log = logText().slice(log0);
  check(!/TNT Run : erreur|Exception|\tat fr\.leqg/.test(log), 'T12 aucune erreur dans le journal', (log.match(/.*(Exception|erreur).*/g) || []).slice(0, 3).join(' | '));
  for (const x of bots) await retour(x);
  // à quinze, l'aller-retour dure plusieurs minutes : les compteurs de temps avancent d'autant
  for (const n of names) comparerSurvie(n, avant[n], 'T12', 6000, 6000);
  for (const x of bots) await quit(x);
  await sleep(3000);
  check(arenaDirs().length === 0, 'T12 arène supprimée');
};

// ── 2.13.1 : les murs invisibles ──

const { Vec3 } = L;
/**
 * Les colonnes (x, z) pleines de l'étage dont le dessus est à y, lues dans le monde du bot : la zone d'un seul tenant
 * autour du milieu (le décor à la même hauteur, comme les bandes des tours du QG, n'en fait pas partie).
 */
function lireEtage (bot, y, R = 34) {
  const tous = new Set();
  for (let x = -R; x <= R; x++) {
    for (let z = -R; z <= R; z++) {
      const b = bot.blockAt(new Vec3(x, y, z));
      if (b && !['air', 'cave_air', 'void_air', 'barrier', 'light'].includes(b.name)) tous.add(`${x},${z}`);
    }
  }
  // la zone qui contient la colonne pleine la plus proche du milieu (la paroi de la Mine, plus grande, n'en est pas)
  let depart = null;
  for (let r = 0; r <= 12 && !depart; r++) {
    for (let x = -r; x <= r && !depart; x++) for (let z = -r; z <= r && !depart; z++) if (tous.has(`${x},${z}`)) depart = `${x},${z}`;
  }
  const best = new Set();
  if (!depart) return best;
  best.add(depart);
  const file = [depart];
  while (file.length) {
    const [x, z] = file.pop().split(',').map(Number);
    for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
      const k = `${x + dx},${z + dz}`;
      if (tous.has(k) && !best.has(k)) { best.add(k); file.push(k); }
    }
  }
  return best;
}
const cle = (x, z) => `${x},${z}`;
/** Les colonnes du bord (une voisine directe vide), triées par angle, avec leur direction vers l'extérieur. */
function bordDe (plein) {
  const out = [];
  for (const k of plein) {
    const [x, z] = k.split(',').map(Number);
    let nx = 0; let nz = 0;
    for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) if (!plein.has(cle(x + dx, z + dz))) { nx += dx; nz += dz; }
    if (nx === 0 && nz === 0) {
      if ([[1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dz]) => !plein.has(cle(x + dx, z + dz)))) { nx = x + 0.5; nz = z + 0.5; } else continue;
    }
    const l = Math.hypot(nx, nz);
    out.push({ x, z, nx: nx / l, nz: nz / l, a: Math.atan2(z + 0.5, x + 0.5) });
  }
  out.sort((p, q) => p.a - q.a);
  return out;
}
/** Barrières à moins de {@code d} blocs (écart de Tchebychev) d'une colonne de l'étage, de y+1 à y+3. */
function barrieresPres (bot, plein, y, d = 3) {
  const vues = new Set();
  for (const k of plein) {
    const [x, z] = k.split(',').map(Number);
    for (let dx = -d; dx <= d; dx++) {
      for (let dz = -d; dz <= d; dz++) {
        const kk = cle(x + dx, z + dz);
        if (vues.has(kk) || plein.has(kk)) continue;
        for (let yy = y + 1; yy <= y + 3; yy++) {
          const b = bot.blockAt(new Vec3(x + dx, yy, z + dz));
          if (b && b.name === 'barrier') { vues.add(kk); break; }
        }
      }
    }
  }
  return vues.size;
}
/** Le bot remis debout sur la colonne (x, z) de l'étage y, tourné vers (ox, oz). */
async function poser (bot, arena, x, y, z, ox = 0, oz = 1) {
  const yaw = Math.atan2(-ox, oz) * 180 / Math.PI;
  bot.clearControlStates();
  rcon(`execute in ${arena} run tp ${bot.username} ${x + 0.5} ${y + 1} ${z + 0.5} ${yaw.toFixed(1)} 0`);
  await waitFor(() => bot.entity && Math.abs(bot.entity.position.x - x - 0.5) < 0.6 && Math.abs(bot.entity.position.z - z - 0.5) < 0.6 && Math.abs(bot.entity.position.y - y - 1) < 0.6, 2000, 30);
  await sleep(250);
}
/**
 * Court le long du bord (en serrant le bord, 0,35 bloc vers l'extérieur du milieu de chaque colonne) ; compte les
 * ticks où le bot est arrêté par un côté alors qu'il est encore sur l'étage, et ceux où une barrière le touche presque.
 */
async function courirLeBord (bot, arena, y, bord, { max = 70, bas = false } = {}) {
  const pas = Math.max(1, Math.floor(bord.length / max));
  const route = bord.filter((_, i) => i % pas === 0);
  const r = { cibles: 0, atteintes: 0, heurts: 0, barrieres: 0, chutes: 0 };
  let i = 0;
  const debut = route.find((c) => bot.blockAt(new Vec3(c.x, y, c.z))?.name !== 'air');
  if (!debut) return r;
  i = route.indexOf(debut);
  await poser(bot, arena, debut.x, y, debut.z, debut.nz, -debut.nx);
  let cible = null; let depuis = Date.now(); let fini = false; let enChute = false;
  const suivante = () => {
    i++;
    if (i >= route.length || r.cibles >= route.length) { fini = true; return; }
    cible = route[i]; depuis = Date.now(); r.cibles++;
  };
  suivante();
  const tick = () => {
    if (fini || enChute || !cible) return;
    const p = bot.entity.position;
    if (p.y < y - 0.5) { enChute = true; return; }
    const tx = cible.x + 0.5 + cible.nx * 0.35; const tz = cible.z + 0.5 + cible.nz * 0.35;
    bot.lookAt(new Vec3(tx, p.y + 1.62, tz), true);
    bot.setControlState('forward', true); bot.setControlState('sprint', true);
    if (bot.entity.isCollidedHorizontally && p.y >= y + 0.9) {
      r.heurts++;
      if (process.env.T13_DEBUG && r.heurts < 8) {
        const autour = [];
        for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) for (let dy = 0; dy <= 1; dy++) {
          const b = bot.blockAt(new Vec3(Math.floor(p.x) + dx, Math.floor(p.y) + dy, Math.floor(p.z) + dz));
          if (b && b.name !== 'air') autour.push(`${dx},${dy},${dz}:${b.name}`);
        }
        console.log(`   heurt en ${p.x.toFixed(2)},${p.y.toFixed(2)},${p.z.toFixed(2)} vers ${tx.toFixed(2)},${tz.toFixed(2)} : ${autour.join(' ')}`);
      }
      for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) {
        const b = bot.blockAt(new Vec3(Math.floor(p.x) + dx, Math.floor(p.y), Math.floor(p.z) + dz));
        if (b && b.name === 'barrier') { r.barrieres++; dx = 2; break; }
      }
    }
    if (Math.hypot(p.x - tx, p.z - tz) < 0.7) { r.atteintes++; suivante(); } else if (Date.now() - depuis > 1500) suivante();
  };
  bot.on('physicsTick', tick);
  const fin = Date.now() + 90000;
  while (!fini && Date.now() < fin) {
    if (enChute) {
      // tombé du bord (il est bosselé, ou le sable est tombé sous lui) : ce n'est pas un mur ; on le remet plus loin
      r.chutes++;
      bot.clearControlStates();
      let k = i;
      while (k < route.length && bot.blockAt(new Vec3(route[k].x, y, route[k].z))?.name === 'air') k++;
      if (k >= route.length) { fini = true; break; }
      i = k; cible = route[i];
      await poser(bot, arena, cible.x, y, cible.z, cible.nz, -cible.nx);
      suivante();
      enChute = false;
    }
    await sleep(50);
  }
  bot.removeListener('physicsTick', tick);
  bot.clearControlStates();
  return r;
}
/**
 * Saute vers l'extérieur depuis une colonne du bord (élan du sprint) : renvoie s'il est parti dans le vide et la
 * distance parcourue avant le premier heurt d'un côté (Infinity : aucun heurt).
 */
async function sauterDehors (bot, arena, y, c, { remonter = true } = {}) {
  await poser(bot, arena, c.x, y, c.z, c.nx, c.nz);
  const x0 = c.x + 0.5; const z0 = c.z + 0.5;
  await bot.lookAt(new Vec3(x0 + c.nx * 20, y + 2.62, z0 + c.nz * 20), true);
  let heurt = Infinity; let tombe = false; let loin = 0;
  const tick = () => {
    const p = bot.entity.position;
    const d = (p.x - x0) * c.nx + (p.z - z0) * c.nz;
    loin = Math.max(loin, d);
    if (bot.entity.isCollidedHorizontally && heurt === Infinity) heurt = d;
    if (p.y < y - 1.5) tombe = true;
  };
  bot.on('physicsTick', tick);
  bot.setControlState('forward', true); bot.setControlState('sprint', true);
  await sleep(120);
  bot.setControlState('jump', true);
  await waitFor(() => tombe, 2500, 20);
  bot.removeListener('physicsTick', tick);
  bot.clearControlStates();
  if (!tombe && process.env.T13_DEBUG) {
    const p = bot.entity.position; const autour = [];
    for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) for (let dy = -1; dy <= 2; dy++) {
      const b = bot.blockAt(new Vec3(Math.floor(p.x) + dx, Math.floor(p.y) + dy, Math.floor(p.z) + dz));
      if (b && b.name !== 'air') autour.push(`${dx},${dy},${dz}:${b.name}`);
    }
    console.log(`   resté en ${p.x.toFixed(2)},${p.y.toFixed(2)},${p.z.toFixed(2)} (départ ${c.x},${c.z} vers ${c.nx.toFixed(2)},${c.nz.toFixed(2)}) : ${autour.join(' ')}`);
  }
  if (tombe && remonter) {
    // remonté tout de suite (sinon il serait éliminé et l'entraînement s'arrêterait)
    rcon(`execute in ${arena} run tp ${bot.username} 0.5 ${HAUT + 6} 0.5`);
    await sleep(400);
  }
  return { tombe, heurt, loin };
}

S.T13 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const tnt = orig.slice(orig.indexOf('\n  tntrun:'));
  fs.writeFileSync(cfg, orig.replace(tnt, tnt.replace(/\n {4}manches: \d+/, '\n    manches: 1')
    .replace(/duree-manche-secondes: \d+/, 'duree-manche-secondes: 600').replace(/delai-chute-ms: \d+/, 'delai-chute-ms: 2000')));
  rcon('leqg reload');
  try {
    const { bots, avant } = await preparer(['Bordure1']);
    const [a] = bots;
    for (const carte of (process.env.T13_CARTES || 'qg mine nuages').split(' ')) {
      await depart(a);
      a.chat('/qg rejoindre tntrun');
      await sleep(1200);
      rcon(`leqg minijeux lancer tntrun 13 ${carte}`);
      await waitFor(() => /^leqg:partie_tntrun_/.test(dim('Bordure1') || ''), 25000, 400);
      const arena = dim('Bordure1');
      check(await attendrePlume(['Bordure1']), `T13 ${carte} : entraînement lancé`);
      // la plume retirée : un clic droit par mégarde ne doit pas lancer de double saut
      rcon('clear Bordure1 minecraft:feather');
      await waitFor(() => a.blockAt(new Vec3(0, HAUT, 0)) && a.blockAt(new Vec3(0, 100, 0)), 10000, 200);
      const fixes = [];
      for (const y of [...ETAGES].reverse()) {
        const plein = lireEtage(a, y);
        const bord = bordDe(plein);
        const pres = barrieresPres(a, plein, y, 3);
        check(plein.size > 250 && bord.length > 40, `T13 ${carte} étage ${y} lu (${plein.size} colonnes, ${bord.length} au bord)`);
        check(pres === 0, `T13 ${carte} étage ${y} : aucune barrière à moins de 4 blocs d'une colonne de l'étage`, `${pres} colonnes de barrière`);
        const course = await courirLeBord(a, arena, y, bord);
        check(course.atteintes >= course.cibles * 0.6 && course.barrieres === 0,
          `T13 ${carte} étage ${y} : il court le long du bord sans buter sur une barrière`, JSON.stringify(course));
        // dix sauts vers l'extérieur, répartis tout autour (sur des colonnes encore pleines)
        const encore = bordDe(lireEtage(a, y));
        const sauts = [];
        for (let k = 0; k < 10 && encore.length; k++) {
          const c = encore[Math.floor(k * encore.length / 10)];
          if (y === 100 && k === 9) break; // le dernier, plus bas
          sauts.push(await sauterDehors(a, arena, y, c));
        }
        const libres = sauts.filter((s) => s.tombe && s.heurt > 2.5);
        check(sauts.length >= 8 && libres.length === sauts.length,
          `T13 ${carte} étage ${y} : sauté du bord vers l'extérieur, il tombe librement (${libres.length}/${sauts.length})`,
          sauts.map((s) => `${s.tombe ? 'tombé' : 'RESTÉ'} heurt ${s.heurt === Infinity ? '-' : s.heurt.toFixed(2)} loin ${s.loin.toFixed(1)}`).join(' | '));
        fixes.push(...sauts);
      }
      // depuis l'étage du bas : il tombe jusqu'à l'élimination (fin de l'entraînement)
      const t0 = a.inbox.length;
      const bas = bordDe(lireEtage(a, 100));
      const dernier = bas.length ? await sauterDehors(a, arena, 100, bas[Math.floor(bas.length / 3)], { remonter: false }) : { tombe: false };
      check(dernier.tombe && await waitFor(() => said(a, /TNT Run : Entraînement terminé\./, t0), 8000, 200),
        `T13 ${carte} : sauté de l'étage du bas, il tombe jusqu'à l'élimination`, `${JSON.stringify(dernier)} ${a.inbox.slice(t0).join(' | ')}`);
      await waitFor(() => dim('Bordure1') === 'leqg:minijeux', 20000, 500);
      await retour(a);
    }
    comparerSurvie('Bordure1', avant.Bordure1, 'T13', 6000, 6000);
    const log = logText();
    check(!/TNT Run : erreur|\tat fr\.leqg/.test(log), 'T13 aucune erreur dans le journal');
    await quit(a);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

// ── 2.13.1, contre-vérification : 2 et 15 joueurs, doubles sauts, rien d'invisible dans l'air autour des étages ──

/** Les colonnes de tous les étages (Set « x,z »), lues dans le monde du bot. */
function unionLue (bot) {
  const u = new Set();
  for (const y of ETAGES) for (const k of lireEtage(bot, y, 40)) u.add(k);
  return u;
}
/** Distance du point (x, z) au carré de la colonne d'étage la plus proche. */
function distUnion (u, x, z) {
  let best = Infinity;
  const cx = Math.floor(x); const cz = Math.floor(z);
  for (let ux = cx - 14; ux <= cx + 14; ux++) {
    for (let uz = cz - 14; uz <= cz + 14; uz++) {
      if (!u.has(cle(ux, uz))) continue;
      const ex = Math.max(ux - x, x - (ux + 1), 0); const ez = Math.max(uz - z, z - (uz + 1), 0);
      best = Math.min(best, Math.hypot(ex, ez));
    }
  }
  return best;
}
/**
 * Relevé du monde autour des étages : les barrières (la plus proche, de centre à centre), tout ce qui n'est ni de
 * l'air, ni une lumière, ni un étage (ou sa TNT) à moins de 5 blocs d'un étage, et le mur fermé (on ne sort pas du
 * milieu en passant d'une colonne libre à sa voisine, à hauteur de chaque étage et au-dessus de celui du haut).
 */
function releveMonde (bot, u) {
  const R = 46; const y0 = ETAGES[0] - 7; const y1 = HAUT + 11;
  let barrieres = 0; let plusProche = Infinity; const intrus = [];
  const murCol = new Set();
  const dc = (x, z) => { let b = Infinity; for (const k of u) { const [a, c] = k.split(',').map(Number); b = Math.min(b, Math.hypot(x - a, z - c)); } return b; };
  // colonnes à moins de 5 blocs (centre à centre) d'un étage
  const pres = new Set();
  for (const k of u) {
    const [a, c] = k.split(',').map(Number);
    for (let dx = -5; dx <= 5; dx++) for (let dz = -5; dz <= 5; dz++) if (dx * dx + dz * dz < 25) pres.add(cle(a + dx, c + dz));
  }
  const etage = new Set(ETAGES);
  for (let x = -R; x <= R; x++) {
    for (let z = -R; z <= R; z++) {
      const k = cle(x, z);
      for (let y = y0 - 2; y <= y1 + 3; y++) {
        const b = bot.blockAt(new Vec3(x, y, z));
        if (!b || ['air', 'cave_air', 'void_air', 'light'].includes(b.name)) continue;
        if (b.name === 'barrier') {
          barrieres++; murCol.add(k);
          if (u.size < 4000) plusProche = Math.min(plusProche, dc(x, z));
          continue;
        }
        if (!pres.has(k)) continue;
        if (u.has(k) && ((etage.has(y)) || (etage.has(y + 1) && b.name === 'tnt'))) continue;
        if (intrus.length < 12) intrus.push(`${x},${y},${z}:${b.name}`); else intrus.push('…');
      }
    }
  }
  // fermeture : à chaque hauteur de jeu, du milieu, sans traverser de barrière (voisines directes), on ne sort pas
  const ouvert = [];
  for (const y of [...ETAGES.map((e) => e + 1), ...ETAGES.map((e) => e + 4), HAUT + 6, HAUT + 10]) {
    const vu = new Set(['0,0']); const file = [[0, 0]]; let sorti = null;
    while (file.length && !sorti) {
      const [x, z] = file.pop();
      for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
        const nx = x + dx; const nz = z + dz; const k = cle(nx, nz);
        if (vu.has(k)) continue;
        if (Math.abs(nx) > R || Math.abs(nz) > R) { sorti = `${nx},${nz}`; break; }
        const b = bot.blockAt(new Vec3(nx, y, nz));
        if (b && b.name === 'barrier') continue;
        vu.add(k); file.push([nx, nz]);
      }
    }
    if (sorti) ouvert.push(`y=${y} par ${sorti}`);
  }
  return { barrieres, colonnes: murCol.size, plusProche, intrus, ouvert };
}
/**
 * Un vol depuis une colonne du bord, tourné vers l'extérieur : élan du sprint (à partir du tick {@code avance}),
 * saut au tick {@code saut}, doubles sauts à la plume aux ticks {@code djs}. Renvoie le plus haut atteint, le premier
 * heurt d'un côté (distance aux étages), et où il se pose (ou s'il est rattrapé sous l'étage du bas).
 */
async function vol (bot, arena, u, y, c, { avance = 0, saut = 3, djs = [], ms = 6000 } = {}) {
  await poser(bot, arena, c.x, y, c.z, c.nx, c.nz);
  const plume = bot.inventory.items().find((i) => i.name === 'feather');
  if (plume) { try { await bot.equip(plume, 'hand'); } catch (e) { /* tant pis */ } }
  const x0 = c.x + 0.5; const z0 = c.z + 0.5;
  await bot.lookAt(new Vec3(x0 + c.nx * 30, y + 1.62, z0 + c.nz * 30), true);
  let t = 0; let maxY = -Infinity; let heurt = null; let parti = false; let pose = null; let bas = false; let loin = 0;
  const tick = () => {
    t++;
    const p = bot.entity.position;
    maxY = Math.max(maxY, p.y);
    loin = Math.max(loin, (p.x - x0) * c.nx + (p.z - z0) * c.nz);
    if (t === avance + 1) { bot.setControlState('forward', true); bot.setControlState('sprint', true); }
    if (t === saut) bot.setControlState('jump', true);
    if (t === saut + 2) bot.setControlState('jump', false);
    if (djs.includes(t)) bot.activateItem();
    if (bot.entity.isCollidedHorizontally && !heurt && parti) {
      const autour = [];
      for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) for (let dy = 0; dy <= 1; dy++) {
        const b = bot.blockAt(new Vec3(Math.floor(p.x) + dx, Math.floor(p.y) + dy, Math.floor(p.z) + dz));
        if (b && b.name !== 'air') autour.push(b.name);
      }
      heurt = { d: distUnion(u, p.x, p.z), y: p.y, quoi: [...new Set(autour)].join('+') };
    }
    if (!bot.entity.onGround) parti = true; else if (parti && !pose && t > saut + 3) pose = { x: p.x, y: p.y, z: p.z };
    if (p.y < ETAGES[0] - 1.5) bas = true;
  };
  bot.on('physicsTick', tick);
  await waitFor(() => pose || bas, ms, 20);
  bot.removeListener('physicsTick', tick);
  bot.clearControlStates();
  if (bas) { rcon(`execute in ${arena} run tp ${bot.username} 0.5 ${HAUT + 6} 0.5`); await sleep(500); }
  const surEtage = pose && ETAGES.includes(Math.round(pose.y) - 1) && Math.abs(pose.y - Math.round(pose.y)) < 0.01;
  return { maxY, heurt, pose, bas, surEtage, loin, t };
}
const montrerVol = (v) => `${v.bas ? 'tombé sous le bas' : v.pose ? `posé ${v.pose.x.toFixed(1)},${v.pose.y.toFixed(2)},${v.pose.z.toFixed(1)}${v.surEtage ? ' (étage)' : ' (PAS UN ÉTAGE)'}` : 'EN L\'AIR'} haut ${(v.maxY - HAUT - 1).toFixed(2)} loin ${v.loin.toFixed(1)}${v.heurt ? ` heurt ${v.heurt.quoi} à ${v.heurt.d.toFixed(2)} du bord y ${v.heurt.y.toFixed(1)}` : ''}`;

S.T14 = async () => {
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  const tnt = orig.slice(orig.indexOf('\n  tntrun:'));
  fs.writeFileSync(cfg, orig.replace(tnt, tnt.replace(/\n {4}manches: \d+/, '\n    manches: 9')
    .replace(/duree-manche-secondes: \d+/, 'duree-manche-secondes: 600').replace(/delai-chute-ms: \d+/, 'delai-chute-ms: 2000')
    .replace(/sol-solide-secondes: \d+/, 'sol-solide-secondes: 10').replace(/doubles-sauts: \d+/, 'doubles-sauts: 5')));
  rcon('leqg reload');
  const tailles = (process.env.T14_TAILLES || '2 15').split(' ').map(Number);
  const cartes = (process.env.T14_CARTES || 'qg mine nuages').split(' ');
  const names = Array.from({ length: Math.max(...tailles) }, (_, i) => `Mur${i + 1}`);
  try {
    const { bots, avant } = await preparer(names);
    const a = bots[0];
    for (const n of tailles) {
      for (const carte of cartes) {
        const grp = bots.slice(0, n);
        const nm = grp.map((b) => b.username);
        for (const b of grp) await depart(b, 12000);
        const graine = 1000 + n * 17 + carte.length;
        const arena = await lancer(grp, carte, graine);
        const tag = `T14 ${carte} à ${n}`;
        check(/^leqg:partie_tntrun_/.test(arena || ''), `${tag} : partie lancée`, arena);
        await waitFor(() => nm.every((x) => mode(x) === 2), 30000, 300);
        // les autres : spectateurs (encore « en vie » pour le jeu), loin au-dessus ; le coureur seul joue
        const figer = () => { for (const x of nm.slice(1)) rcon(`gamemode spectator ${x}`, `execute in ${arena} run tp ${x} 0.5 ${HAUT + 14} 0.5`); };
        figer();
        check(await attendrePlume(['Mur1'], 40000), `${tag} : manche lancée`);
        await waitFor(() => a.blockAt(new Vec3(0, HAUT, 0)) && a.blockAt(new Vec3(0, 100, 0)), 10000, 200);
        await sleep(1500);
        const u = unionLue(a);
        const rel = releveMonde(a, u);
        check(u.size > 300 && rel.barrieres > 0, `${tag} : étages et mur lus (${u.size} colonnes d'étage, ${rel.colonnes} colonnes de mur)`);
        check(rel.plusProche >= 5, `${tag} : la barrière la plus proche est à ${rel.plusProche.toFixed(2)} blocs (centre à centre) d'un étage`);
        check(rel.intrus.length === 0, `${tag} : rien d'autre que les étages, leur TNT et l'air à moins de 5 blocs d'un étage`, rel.intrus.join(' '));
        check(rel.ouvert.length === 0, `${tag} : le mur est fermé à toutes les hauteurs`, rel.ouvert.join(' '));
        // course le long du bord, chaque étage
        for (const y of [...ETAGES].reverse()) {
          const bord = bordDe(lireEtage(a, y, 40));
          const course = await courirLeBord(a, arena, y, bord, { max: 60 });
          check(course.atteintes >= course.cibles * 0.6 && course.barrieres === 0,
            `${tag} étage ${y} : il court le long du bord sans buter sur rien d'invisible`, JSON.stringify(course));
        }
        // vols : du haut et du milieu, vers l'extérieur, avec doubles sauts (à la plume : enchaînés en l'air)
        const essais = [
          { y: HAUT, o: { djs: [8] } },
          { y: HAUT, o: { djs: [8, 14] } },
          { y: HAUT, o: { avance: 30, saut: 2, djs: [6, 12] } }, // deux doubles sauts sur place, puis vers l'extérieur
          { y: ETAGES[1], o: { djs: [8, 16] } },
          { y: ETAGES[0], o: { djs: [6] } }
        ];
        let reste = 5; let manche = 1;
        const vols = [];
        for (let i = 0; i < essais.length; i++) {
          const e = essais[i];
          const besoin = e.o.djs.length;
          if (besoin > reste) {
            if (n > 2) break; // à 15 : une manche seulement (les spectateurs « en vie » la font durer)
            // à 2 : le coureur se laisse éliminer, l'autre gagne la manche ; la suivante redonne 5 doubles sauts
            const t0 = a.inbox.length;
            rcon(`execute in ${arena} run tp Mur1 0.5 ${ETAGES[0] - 20} 0.5`);
            await saidSoon(a, /gagne la manche|manche \d+ sur \d+ nulle|Personne/, t0, 15000);
            await waitFor(() => nm.every((x) => mode(x) === 2), 20000, 200);
            figer();
            check(await attendrePlume(['Mur1'], 30000), `${tag} : manche ${++manche}`);
            await sleep(500);
            reste = 5;
          }
          const bord = bordDe(lireEtage(a, e.y, 40));
          if (!bord.length) continue;
          const c = bord[Math.floor((i * 0.37 % 1) * bord.length)];
          const v = await vol(a, arena, u, e.y, c, e.o);
          reste -= besoin;
          vols.push(v);
          const ok = (v.bas || v.surEtage) && v.maxY < HAUT + 1 + 11 && (!v.heurt || v.heurt.d >= 3);
          check(ok, `${tag} : vol ${i + 1} depuis l'étage ${e.y} (${besoin} double${besoin > 1 ? 's' : ''} saut${besoin > 1 ? 's' : ''}) : tombe librement, se pose sur un étage ou plus bas, jamais au-dessus du mur`, montrerVol(v));
        }
        console.log(`   ${tag} : ${vols.map(montrerVol).join(' || ')}`);
        rcon('leqg minijeux arreter tout');
        await waitFor(() => nm.every((x) => dim(x) === 'leqg:minijeux'), 30000, 500);
        for (const b of grp) { rcon(`gamemode adventure ${b.username}`); await retour(b); }
      }
    }
    for (const n of names) comparerSurvie(n, avant[n], 'T14', 30000, 30000);
    const log = logText();
    check(!/TNT Run : erreur|\tat fr\.leqg/.test(log), 'T14 aucune erreur dans le journal');
    for (const b of bots) await quit(b);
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
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
