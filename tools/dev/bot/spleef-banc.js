// Banc du Spleef (2.2.0), sur la fondation des mini-jeux (voir minijeux-banc.js) :
//   S1 partie complète à trois bots : file, arène, attente immobile, pelle (neige seulement, d'un coup), mur de
//      verre incassable, boules de neige gagnées puis lancées (elles cassent la neige), éliminations « pour de
//      faux » (spectateur, annonce), manches (points, retour en jeu, étages remis à neuf, compte à rebours
//      immobile), victoire, bilan, retour au salon, arène supprimée, victoire comptée ; en survie : état identique
//      (copie NBT et relevé), ni pelle ni boule de neige, aucune mort comptée, aucune tombe
//   S2 entraînement seul (lancé par l'admin) : deux blocs, une boule de neige lancée, jusqu'en bas, « Entraînement
//      terminé. », bilan exact (6 blocs), salon, état identique
//   S3 abandons : /survie en pleine manche (état identique), puis une déconnexion : le dernier gagne par forfait ;
//      la reconnexion rend la survie
//   S4 « leqg redemarrer » pendant une partie : tous rentrés en survie avant l'arrêt, arène supprimée, états
//      identiques au redémarrage
//   S5 kill -9 pendant une partie (après une sauvegarde) : au redémarrage, l'arène restée sur le disque est
//      supprimée et chacun retrouve sa survie à la connexion
//   S6 réglages changés à chaud (une manche de 30 s) : au temps, les deux encore debout gagnent ensemble (égalité,
//      une victoire chacun) ; un joueur du salon regarde (/qg regarder), voit la fin et revient au salon
//   S7 deux parties en même temps : un joueur quitte la partie 1 (/qg quitter), entre dans la partie 2 et rentre en
//      survie (/survie) pendant son compte à rebours ; la partie 2 démarre sans lui : survie identique au départ de
//      la partie 2, sous y 60 en survie (pas spectateur), et à la manche 2 ; jamais annoncé ; arènes supprimées
//   S8 la même chose par une déconnexion pendant le compte à rebours, puis la reconnexion
//   S9 un éliminé et un joueur venu regarder volent (spectateurs), restent au-dessus du filet ; le menu des
//      spectateurs vers un joueur en survie est refusé (« des mini-jeux vers la survie ») ; plus de vol au salon
//   S10 déconnexion en pleine manche avec des boules de neige, reconnexion : aucun progrès ni recette de survie
//      (bloc et couche de neige) gagné, survie identique
// Usage : node spleef-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <S1 S2 … | tout>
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
const { sleep, waitFor, Vec3 } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR, 'banc-spleef');
fs.mkdirSync(OUT, { recursive: true });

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
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
/** Le message arrive-t-il dans les quelques secondes (il peut suivre de peu ce que RCON voit déjà) ? */
const saidSoon = (bot, re, since = 0, ms = 4000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const block = (world, x, y, z, id) => /Test passed/.test(rcon(`execute in ${world} if block ${x} ${y} ${z} ${id}`));
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };

async function join (name, opts = {}) {
  const bot = L.createBot(name, opts);
  await L.waitSpawn(bot, 60000);
  await sleep(1500);
  return bot;
}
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
/** Lance la partie de Spleef avec les joueurs de la file ; le nom du monde de l'arène. */
async function lancer (bots) {
  for (const b of bots) b.chat('/qg rejoindre spleef');
  await sleep(1200);
  rcon('leqg minijeux lancer spleef');
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_spleef_/.test(dim(n) || '')), 15000, 400);
  return dim(names[0]);
}
/** Attend le signal de départ d'une manche (la pelle en main). */
async function attendrePelle (names, ms = 20000) {
  return waitFor(() => names.every((n) => hasItem(n, 'minecraft:diamond_shovel')), ms, 400);
}
/** Le bot creuse sous ses pieds jusqu'à tomber tout en bas (éliminé : spectateur). */
async function creuserJusquEnBas (bot, tours = 8) {
  const n = bot.username;
  for (let i = 0; i < tours; i++) {
    if (mode(n) === 3) return true;
    await waitFor(() => bot.entity && bot.entity.onGround, 3000, 100);
    const p = bot.entity.position;
    const below = bot.blockAt(new Vec3(Math.floor(p.x), Math.floor(p.y) - 1, Math.floor(p.z)));
    if (below && below.name === 'snow_block') {
      try { await bot.dig(below, true); } catch (e) { console.log(`   (${n} : ${e.message})`); }
    }
    await sleep(1600);
  }
  return mode(n) === 3;
}
/** Casse un bloc de neige à côté du bot (pas sous lui) ; sa position. */
async function creuserACote (bot, dx, dz) {
  const p = bot.entity.position;
  const target = new Vec3(Math.floor(p.x) + dx, Math.floor(p.y) - 1, Math.floor(p.z) + dz);
  const b = bot.blockAt(target);
  if (!b || b.name !== 'snow_block') return null;
  try { await bot.dig(b, true); } catch (e) { console.log(`   (${bot.username} : ${e.message})`); return null; }
  await sleep(300);
  return target;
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
async function waitDead (ms = 60000) {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  const end = Date.now() + ms;
  while (Date.now() < end) {
    if (![pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0)) return true;
    await sleep(250);
  }
  return false;
}
function start () {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, JAR, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non redémarré'); }
}
function victoires (uuid) {
  rcon('leqg save');
  spawnSync('sleep', ['1.5']); // data.yml est écrit en arrière-plan
  const t = fs.readFileSync(path.join(DIR, 'plugins/LEQG/data.yml'), 'utf8');
  const m = t.match(new RegExp(`${uuid}'?: (\\d+)`));
  return m ? Number(m[1]) : 0;
}
const uuidOf = (name) => { const m = rcon(`data get entity ${name} UUID`).match(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/); if (!m) return null; const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const s = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`; };

/** Prépare des joueurs en survie, avec leur état « avant » (copie NBT et relevé). */
async function preparer (names, riche = []) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n, 300);
  for (const n of riche) rcon(`mjtest remplir ${n}`);
  for (const n of names) if (!riche.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`);
  await sleep(1500);
  const avant = {};
  for (const n of names) avant[n] = { etat: etat(n, `${n}-avant`), nbt: nbt(n, `${n}-avant`) };
  return { bots, avant };
}
/**
 * @param margeNbt écart permis (ticks) des durées qui avancent toutes seules dans la copie NBT (effets, avertissement
 *                 du Warden…) : plus grand quand le joueur a passé du temps en survie depuis son retour (S7, S8)
 */
function comparerSurvie (n, avant, label, marge = 1200, margeNbt = 600) {
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), [], margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  check(!hasItem(n, 'minecraft:diamond_shovel') && !hasItem(n, 'minecraft:snowball'),
    `${label} ${n} : ni pelle ni boule de neige en survie`);
}

const S = {};

S.S1 = async () => {
  const names = ['Neige1', 'Neige2', 'Neige3'];
  const { bots, avant } = await preparer(names, ['Neige1']);
  const [a, b, c] = bots;
  const uA = uuidOf('Neige1');
  const v0 = victoires(uA);
  for (const x of bots) await depart(x);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'S1 trois joueurs au salon');
  const tq = a.inbox.length;
  const arena = await lancer(bots);
  check(said(a, /Tu es dans la file de Spleef/, tq), 'S1 file d\'attente de Spleef', a.inbox.slice(tq).join(' | '));
  check(/^leqg:partie_spleef_\d+$/.test(arena || ''), 'S1 arène du Spleef créée', arena);
  await sleep(1500);
  // attente immobile, en aventure, sans pelle
  check(names.every((n) => mode(n) === 2), 'S1 en aventure dans l\'arène');
  check(names.every((n) => !hasItem(n, 'minecraft:diamond_shovel')), 'S1 pas de pelle avant le départ');
  const p0 = pos('Neige1');
  a.setControlState('forward', true); await sleep(1500); a.clearControlStates();
  const p1 = pos('Neige1');
  check(p0 && p1 && Math.hypot(p1.x - p0.x, p1.z - p0.z) < 0.2, 'S1 immobile pendant le compte à rebours', `${p0} → ${p1}`);
  const tStart = a.inbox.length;
  check(await attendrePelle(names), 'S1 « C\'est parti » : une pelle chacun');
  check(await saidSoon(a, /Spleef : manche 1 sur 3/, tStart), 'S1 règles annoncées (manche 1 sur 3)', a.inbox.slice(tStart).join(' | '));
  const comp = (c) => rcon(`data get entity Neige1 Inventory[0].components."minecraft:${c}"`);
  const inv = [comp('can_break'), comp('enchantments'), comp('unbreakable')].join(' ');
  check(/snow_block/.test(inv) && /efficiency": 5/.test(inv) && !/Found no elements/.test(inv),
    'S1 pelle : ne casse que la neige, efficacité V, incassable', inv.replace(/\s+/g, ' ').slice(0, 400));
  await sleep(800);
  // le mur de verre ne se casse pas (aventure : la pelle ne casse que la neige)
  const top = Math.round(pos('Neige1').y) - 1;
  rcon(`execute in ${arena} run tp Neige1 9.5 ${top + 1} 0.5 -90 0`);
  await sleep(1500);
  const wall = a.blockAt(new Vec3(12, top + 1, 0));
  if (wall) { try { await a.dig(wall, true); } catch (e) { /* refusé */ } }
  await sleep(800);
  check(!block(arena, 12, top + 1, 0, 'minecraft:air'), 'S1 le mur de verre ne se casse pas', wall ? wall.name : 'mur non vu');
  // casser la neige à côté : d'un coup, une boule de neige tous les deux blocs
  const dug = [];
  for (const [dx, dz] of [[-1, 0], [-2, 0], [-1, 1], [-2, 1]]) {
    const t = await creuserACote(a, dx, dz);
    if (t) dug.push(t);
  }
  check(dug.length === 4 && dug.every((t) => block(arena, t.x, t.y, t.z, 'minecraft:air')), 'S1 quatre blocs de neige cassés d\'un coup', JSON.stringify(dug));
  const sb = rcon('execute if data entity Neige1 Inventory[{id:"minecraft:snowball",count:2}]');
  check(/Test passed/.test(sb), 'S1 deux boules de neige gagnées (une tous les deux blocs)', sb.trim());
  // lancer une boule de neige sur la neige : le bloc touché disparaît
  const me = a.entity.position;
  const target = new Vec3(Math.floor(me.x), top, Math.floor(me.z) - 2);
  check(block(arena, target.x, target.y, target.z, 'minecraft:snow_block'), 'S1 cible de la boule : de la neige');
  const ball = a.inventory.items().find((i) => i.name === 'snowball');
  if (ball) await a.equip(ball, 'hand');
  await a.lookAt(target.offset(0.5, 1, 0.3), true);
  await sleep(400);
  a.activateItem();
  await sleep(2500);
  check(block(arena, target.x, target.y, target.z, 'minecraft:air'), 'S1 la boule de neige casse la neige où elle tombe', `${target}`);
  check(block(arena, target.x, target.y, target.z - 1, 'minecraft:snow_block') && block(arena, target.x, target.y, target.z - 2, 'minecraft:snow_block')
    && block(arena, target.x, target.y - 8, target.z, 'minecraft:snow_block') && block(arena, target.x, target.y - 8, target.z - 1, 'minecraft:snow_block'),
  'S1 un seul bloc par boule (ni derrière, ni à l\'étage du dessous)');
  const pelle = a.inventory.items().find((i) => i.name === 'diamond_shovel');
  if (pelle) await a.equip(pelle, 'hand');
  // manche 1 : Neige2 et Neige3 creusent jusqu'en bas
  const t1 = a.inbox.length;
  const e2 = await creuserJusquEnBas(b);
  check(e2, 'S1 Neige2 tombé tout en bas : spectateur (éliminé, pas mort)');
  check(said(a, /Neige2 est tombé tout en bas\. 2 joueurs en vie\./, t1), 'S1 élimination annoncée', a.inbox.slice(t1).join(' | '));
  const e3 = await creuserJusquEnBas(c);
  check(e3, 'S1 Neige3 tombé tout en bas');
  await sleep(1000);
  check(said(a, /Neige1 gagne la manche 1 sur 3\. Points : Neige1 1, Neige[23] 0, Neige[23] 0\./, t1), 'S1 Neige1 gagne la manche 1', a.inbox.slice(t1).join(' | '));
  check(!hasItem('Neige1', 'minecraft:diamond_shovel'), 'S1 fin de manche : plus de pelle');
  // manche 2 : tout le monde revient sur l'étage du haut, étages remis à neuf, compte à rebours immobile
  await waitFor(() => mode('Neige2') === 2 && mode('Neige3') === 2, 9000, 300);
  check(names.every((n) => mode(n) === 2), 'S1 manche 2 : les éliminés reviennent en jeu');
  check(names.every((n) => { const p = pos(n); return p && Math.abs(p.y - (top + 1)) < 0.6; }), 'S1 manche 2 : tous sur l\'étage du haut');
  check(dug.every((t) => block(arena, t.x, t.y, t.z, 'minecraft:snow_block')) && block(arena, target.x, target.y, target.z, 'minecraft:snow_block'),
    'S1 manche 2 : étages remis à neuf');
  const q0 = pos('Neige2');
  b.setControlState('forward', true); await sleep(1000); b.clearControlStates();
  const q1 = pos('Neige2');
  check(q0 && q1 && Math.hypot(q1.x - q0.x, q1.z - q0.z) < 0.2, 'S1 manche 2 : immobile pendant le compte à rebours', `${q0} → ${q1}`);
  check(await attendrePelle(names, 8000), 'S1 manche 2 : nouvelles pelles');
  const t2 = a.inbox.length;
  await creuserJusquEnBas(b);
  await creuserJusquEnBas(c);
  await sleep(1500);
  check(said(a, /Neige1 gagne la manche 2 sur 3\. Points : Neige1 2, Neige[23] 0, Neige[23] 0\./, t2), 'S1 Neige1 gagne la manche 2', a.inbox.slice(t2).join(' | '));
  check(said(a, /Spleef : Neige1 gagne !/, t2), 'S1 2 à 0 : partie gagnée sans troisième manche', a.inbox.slice(t2).join(' | '));
  check(said(a, /Tu as cassé 5 blocs de neige et gagné 2 manches\./, t2), 'S1 bilan de Neige1 (4 blocs + 1 à la boule de neige)', a.inbox.slice(t2).join(' | '));
  check(said(b, /Tu as cassé 6 blocs de neige et gagné 0 manche\./, t2), 'S1 bilan de Neige2 (3 étages, deux fois)', b.inbox.slice(t2).join(' | '));
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 15000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'S1 fin de partie : retour au salon');
  check(names.every((n) => hasItem(n, 'minecraft:compass') && !hasItem(n, 'minecraft:diamond_shovel') && !hasItem(n, 'minecraft:snowball')),
    'S1 au salon : la boussole, plus de pelle ni de boule de neige');
  await sleep(3000);
  check(arenaDirs().length === 0, 'S1 arène supprimée du disque', arenaDirs().join(', '));
  check(victoires(uA) === v0 + 1, 'S1 victoire comptée aux mini-jeux (data.yml)', `${v0} → ${victoires(uA)}`);
  for (const x of bots) await retour(x);
  check(names.every((n) => dim(n) === 'minecraft:overworld'), 'S1 /survie : tous en survie');
  for (const n of names) comparerSurvie(n, avant[n], 'S1');
  check(!/Graves.*Neige|tombe de Neige/i.test(logText()), 'S1 GravesX : aucune tombe');
  check(pending().length === 0, 'S1 plus aucun coffre en cours');
  for (const x of bots) await quit(x);
};

S.S2 = async () => {
  const { bots, avant } = await preparer(['Seul1']);
  const [a] = bots;
  await depart(a);
  const tq = a.inbox.length;
  a.chat('/qg rejoindre spleef');
  await sleep(1000);
  check(said(a, /Il manque encore 1 joueur\./, tq), 'S2 seul dans la file : il manque 1 joueur', a.inbox.slice(tq).join(' | '));
  rcon('leqg minijeux lancer spleef');
  await waitFor(() => /^leqg:partie_spleef_/.test(dim('Seul1') || ''), 15000, 400);
  const arena = dim('Seul1');
  check(/^leqg:partie_spleef_/.test(arena || ''), 'S2 partie lancée par l\'admin avec un seul joueur', arena);
  const t0 = a.inbox.length;
  check(await attendrePelle(['Seul1']), 'S2 entraînement : la pelle (pas d\'annulation faute de joueurs)');
  check(await saidSoon(a, /Spleef : entraînement/, t0), 'S2 entraînement annoncé', a.inbox.slice(t0).join(' | '));
  await sleep(1500);
  check(dim('Seul1') === arena && mode('Seul1') === 2, 'S2 seul en jeu, la partie continue');
  // deux blocs à côté (une boule de neige), la boule lancée (un bloc), puis trois étages : 6 blocs
  await creuserACote(a, 1, 0);
  await creuserACote(a, 1, 1);
  const me = a.entity.position;
  const top = Math.floor(me.y) - 1;
  const target = new Vec3(Math.floor(me.x) - 2, top, Math.floor(me.z));
  const ball = a.inventory.items().find((i) => i.name === 'snowball');
  check(ball && ball.count === 1, 'S2 une boule de neige pour deux blocs', ball ? String(ball.count) : 'aucune');
  if (ball) await a.equip(ball, 'hand');
  await a.lookAt(target.offset(0.3, 1, 0.5), true);
  await sleep(400);
  a.activateItem();
  await sleep(2000);
  check(block(arena, target.x, target.y, target.z, 'minecraft:air'), 'S2 la boule casse la neige', `${target}`);
  const pelle = a.inventory.items().find((i) => i.name === 'diamond_shovel');
  if (pelle) await a.equip(pelle, 'hand');
  check(await creuserJusquEnBas(a), 'S2 tout en bas : spectateur');
  await sleep(1500);
  check(said(a, /Spleef : Entraînement terminé\./, t0), 'S2 « Entraînement terminé. »', a.inbox.slice(t0).join(' | '));
  check(said(a, /Entraînement : tu as tenu \d+:\d\d et cassé 6 blocs de neige\./, t0), 'S2 bilan de l\'entraînement (6 blocs)', a.inbox.slice(t0).join(' | '));
  await waitFor(() => dim('Seul1') === 'leqg:minijeux', 15000, 500);
  check(dim('Seul1') === 'leqg:minijeux', 'S2 retour au salon');
  await retour(a);
  comparerSurvie('Seul1', avant.Seul1, 'S2');
  await quit(a);
};

S.S3 = async () => {
  const names = ['Fuite1', 'Fuite2', 'Fuite3'];
  const { bots, avant } = await preparer(names, ['Fuite3']);
  let [a, b, c] = bots;
  for (const x of bots) await depart(x);
  const arena = await lancer(bots);
  check(await attendrePelle(names), 'S3 partie lancée');
  await creuserACote(c, 1, 0);
  const t = a.inbox.length;
  check(await retour(c), 'S3 /survie en pleine manche : en survie');
  comparerSurvie('Fuite3', avant.Fuite3, 'S3');
  await sleep(1000);
  check(said(a, /Fuite3 abandonne\. 2 joueurs en vie\./, t), 'S3 abandon annoncé', a.inbox.slice(t).join(' | '));
  check(dim('Fuite1') === arena && dim('Fuite2') === arena, 'S3 la partie continue pour les autres');
  const t2 = a.inbox.length;
  await quit(b);
  await sleep(2000);
  check(said(a, /Spleef : Fuite1 gagne !/, t2), 'S3 déconnexion de Fuite2 : Fuite1 gagne par forfait', a.inbox.slice(t2).join(' | '));
  await waitFor(() => dim('Fuite1') === 'leqg:minijeux', 15000, 500);
  check(dim('Fuite1') === 'leqg:minijeux', 'S3 Fuite1 au salon');
  b = await join('Fuite2');
  await sleep(1500);
  check(dim('Fuite2') === 'minecraft:overworld', 'S3 reconnexion : Fuite2 en survie');
  comparerSurvie('Fuite2', avant.Fuite2, 'S3');
  await retour(a);
  comparerSurvie('Fuite1', avant.Fuite1, 'S3');
  await sleep(3000);
  check(arenaDirs().length === 0, 'S3 arène supprimée');
  for (const x of [a, b, c]) await quit(x);
};

S.S4 = async () => {
  const names = ['Arret1', 'Arret2'];
  const { bots, avant } = await preparer(names, names); // « remplir » fixe aussi la graine d'enchantement (une graine à 0 est retirée au sort à la reconnexion)
  for (const x of bots) await depart(x);
  await lancer(bots);
  check(await attendrePelle(names), 'S4 partie lancée');
  await creuserACote(bots[0], 1, 0);
  rcon('leqg redemarrer 10s Banc du Spleef');
  check(await waitDead(60000), 'S4 leqg redemarrer : serveur arrêté');
  check(/2 joueurs ramenés des mini-jeux en survie avec leurs affaires avant l'arrêt/.test(logText()), 'S4 tous ramenés en survie avant l\'arrêt');
  check(pending().length === 0, 'S4 plus aucun coffre en cours après l\'arrêt');
  check(arenaDirs().length === 0, 'S4 arène supprimée à l\'arrêt', arenaDirs().join(', '));
  start();
  const again = [];
  for (const n of names) again.push(await join(n));
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `S4 ${n} en survie au redémarrage`);
    comparerSurvie(n, avant[n], 'S4');
  }
  for (const x of again) await quit(x);
};

S.S5 = async () => {
  const names = ['Crash1', 'Crash2'];
  const { bots, avant } = await preparer(names, names);
  for (const x of bots) await depart(x);
  const arena = await lancer(bots);
  check(await attendrePelle(names), 'S5 partie lancée');
  await creuserACote(bots[0], 1, 0);
  rcon('save-all flush');
  await sleep(2500);
  const dirs = arenaDirs();
  kill9();
  check(dirs.length === 1, 'S5 arène sur le disque au moment du plantage', `${arena} ${dirs.join(', ')}`);
  start();
  check(arenaDirs().length === 0, 'S5 redémarrage : arène restée sur le disque supprimée', arenaDirs().join(', '));
  check(/ancienne arène supprimée/.test(logText()), 'S5 « 1 ancienne arène supprimée » dans la console');
  const again = [];
  for (const n of names) again.push(await join(n));
  await sleep(1500);
  for (const n of names) {
    check(dim(n) === 'minecraft:overworld', `S5 ${n} en survie à la connexion`);
    comparerSurvie(n, avant[n], 'S5');
  }
  check(pending().length === 0, 'S5 coffres rendus, plus aucun en cours');
  for (const x of again) await quit(x);
};

S.S6 = async () => {
  // réglages changés à chaud (leqg reload) : une seule manche de 30 s ; au temps, les deux joueurs encore debout la
  // gagnent ensemble (égalité, une victoire chacun) ; un joueur du salon regarde la partie
  const cfg = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const orig = fs.readFileSync(cfg, 'utf8');
  fs.writeFileSync(cfg, orig.replace(/duree-manche-secondes: \d+/, 'duree-manche-secondes: 30').replace(/\n {4}manches: \d+/, '\n    manches: 1'));
  rcon('leqg reload');
  try {
    const names = ['Temps1', 'Temps2'];
    const { bots, avant } = await preparer(names);
    const v = await join('Regard1');
    await settle('Regard1', 300);
    const u1 = uuidOf('Temps1'); const u2 = uuidOf('Temps2');
    const w0 = [victoires(u1), victoires(u2)];
    for (const x of [...bots, v]) await depart(x);
    const arena = await lancer(bots);
    check(await attendrePelle(names), 'S6 partie lancée (une manche de 30 s)');
    const t0 = bots[0].inbox.length;
    const tv = v.inbox.length;
    v.chat('/qg regarder');
    await sleep(1500);
    check(dim('Regard1') === arena && mode('Regard1') === 3, 'S6 /qg regarder : spectateur dans l\'arène', `${dim('Regard1')} ${mode('Regard1')}`);
    check(said(v, /Tu regardes la partie de Spleef/, tv), 'S6 message au spectateur', v.inbox.slice(tv).join(' | '));
    await waitFor(() => said(bots[0], /Spleef : Égalité/, t0), 40000, 500);
    check(said(bots[0], /temps écoulé : Temps[12] et Temps[12] gagnent la manche 1 sur 1\./, t0), 'S6 temps écoulé : manche gagnée ensemble', bots[0].inbox.slice(t0).join(' | '));
    check(said(bots[0], /Spleef : Égalité entre Temps[12] et Temps[12] !/, t0), 'S6 égalité', bots[0].inbox.slice(t0).join(' | '));
    check(said(v, /Spleef : Égalité entre/, tv) && !said(v, /Tu as cassé/, tv), 'S6 le spectateur voit la fin (sans bilan)', v.inbox.slice(tv).join(' | '));
    await waitFor(() => [...names, 'Regard1'].every((n) => dim(n) === 'leqg:minijeux'), 15000, 500);
    check([...names, 'Regard1'].every((n) => dim(n) === 'leqg:minijeux'), 'S6 tous au salon, spectateur compris');
    check(victoires(u1) === w0[0] + 1 && victoires(u2) === w0[1] + 1, 'S6 égalité : une victoire chacun');
    for (const x of [...bots, v]) await retour(x);
    for (const n of names) comparerSurvie(n, avant[n], 'S6');
    for (const x of [...bots, v]) await quit(x);
  } finally {
    fs.writeFileSync(cfg, orig);
    rcon('leqg reload');
  }
};

/** Le joueur descend en survie sous la hauteur d'élimination du Spleef (y 60) : il doit rester en survie. */
async function descendreALaMine (n, x, z) {
  rcon(`execute in minecraft:overworld run fill ${x - 2} 39 ${z - 2} ${x + 2} 39 ${z + 2} minecraft:stone`,
    `execute in minecraft:overworld run fill ${x - 2} 40 ${z - 2} ${x + 2} 42 ${z + 2} minecraft:air`,
    `execute in minecraft:overworld run tp ${n} ${x + 0.5} 40 ${z + 0.5}`);
  await sleep(3000);
}
/** Remet le joueur exactement où il était dans son relevé « avant » (pour comparer toute sa survie ensuite). */
async function remettreEnPlace (n, avant) {
  const e = avant.etat;
  rcon(`execute in ${e.monde} run tp ${n} ${e.x} ${e.y} ${e.z} ${e.yaw} ${e.pitch}`);
  await sleep(1500);
}
/** « peut voler 1b, vole 1b » (RCON abrège la réponse entière : chaque champ à part). */
const abilities = (n) => ['mayfly', 'flying'].map((k) => `${k} ${(rcon(`data get entity ${n} abilities.${k}`).match(/: (\d+b)\s*$/m) || [])[1]}`).join(', ');
const vole = (n) => abilities(n) === 'mayfly 1b, flying 1b';

/**
 * Deux parties en même temps (réparation P1) : le joueur quitte la partie 1 (/qg quitter), entre dans une partie 2,
 * puis la quitte pendant son compte à rebours (/survie, ou déconnexion). La partie 2 démarre sans lui et ne le touche
 * plus jamais : ni pelle, ni inventaire vidé, ni élimination quand il descend sous y 60 en survie, ni manche suivante.
 */
async function deuxParties (tag, names, partir) {
  const { bots, avant } = await preparer(names, [names[0]]);
  let [a, b, c, d, e] = bots;
  const [A, B, C, D, E] = names;
  for (const x of bots) await depart(x);
  const g1 = await lancer([a, b, c]);
  check(/^leqg:partie_spleef_\d+$/.test(g1 || '') && [A, B, C].every((n) => dim(n) === g1), `${tag} partie 1 : ${A}, ${B} et ${C} dans l'arène`, g1);
  await sleep(1500);
  const tq = a.inbox.length;
  a.chat('/qg quitter');
  check(await waitFor(() => dim(A) === 'leqg:minijeux', 6000, 250), `${tag} ${A} quitte la partie 1 pour le salon (elle continue)`);
  check(await saidSoon(a, /Te revoilà au salon/, tq), `${tag} « Te revoilà au salon. »`, a.inbox.slice(tq).join(' | '));
  await sleep(800);
  const g2 = await lancer([a, d, e]);
  check(g2 && g2 !== g1 && [A, D, E].every((n) => dim(n) === g2), `${tag} partie 2 : ${A}, ${D} et ${E} dans une autre arène`, `${g1} ${g2}`);
  console.log(rcon('leqg minijeux info').trim());
  await sleep(1500);
  check(!hasItem(D, 'minecraft:diamond_shovel'), `${tag} partie 2 : encore le compte à rebours`);
  // il quitte la partie 2 pendant son compte à rebours
  a = await partir(a);
  check(dim(A) === 'minecraft:overworld' && mode(A) === 0, `${tag} ${A} en survie`, `${dim(A)} ${mode(A)}`);
  comparerSurvie(A, avant[A], `${tag}-retour`);
  // la partie 2 démarre sans lui : sa survie n'est pas touchée
  const t2 = d.inbox.length;
  check(await attendrePelle([D, E]), `${tag} la partie 2 démarre (une pelle pour ${D} et ${E})`);
  check(await saidSoon(d, /Spleef : manche 1 sur 3/, t2), `${tag} partie 2 à deux (${A} n'y est plus)`, d.inbox.slice(t2).join(' | '));
  await sleep(1500);
  comparerSurvie(A, avant[A], `${tag}-depart-p2`);
  const info = rcon('leqg minijeux info');
  check(new RegExp(`${g2.split('_').slice(-2).join('_')} \\(Spleef\\) : en cours, 2 joueurs en vie sur 3`).test(info), `${tag} partie 2 : 2 joueurs en vie sur 3`, info.trim());
  // sous y 60 en survie (la hauteur d'élimination du Spleef) : toujours en survie, rien de changé
  await descendreALaMine(A, 311, 317); // sous la dalle du banc (zone déjà chargée)
  check(mode(A) === 0 && dim(A) === 'minecraft:overworld', `${tag} ${A} sous y 60 en survie : toujours en survie (pas spectateur)`, `mode ${mode(A)}`);
  check(!hasItem(A, 'minecraft:diamond_shovel') && !vole(A), `${tag} ${A} à la mine : ni pelle ni vol`);
  // la manche 1 de la partie 2 se finit, la manche 2 commence (nouvelles pelles) : toujours rien pour lui
  const t3 = d.inbox.length;
  await creuserJusquEnBas(bots[3]);
  check(await waitFor(() => said(d, new RegExp(`${E} gagne la manche 1 sur 3`), t3), 8000, 300), `${tag} partie 2 : ${E} gagne la manche 1`, d.inbox.slice(t3).join(' | '));
  check(await attendrePelle([D, E], 15000), `${tag} partie 2 : manche 2 (nouvelles pelles)`);
  await sleep(1000);
  check(mode(A) === 0 && dim(A) === 'minecraft:overworld', `${tag} manche 2 de la partie 2 : ${A} toujours en survie`, `${dim(A)} ${mode(A)}`);
  await remettreEnPlace(A, avant[A]);
  comparerSurvie(A, avant[A], `${tag}-manche2`, 2400, 2400); // revenu en survie depuis une minute : ses effets s'écoulent
  check(![d, e].some((x) => said(x, new RegExp(`${A} (est tombé|abandonne)`), t2)), `${tag} la partie 2 n'annonce jamais ${A}`);
  // fin : les deux parties arrêtées, tout le monde en survie, états identiques
  rcon('leqg minijeux arreter tout');
  await waitFor(() => [B, C, D, E].every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  check([B, C, D, E].every((n) => dim(n) === 'leqg:minijeux'), `${tag} parties arrêtées : les autres au salon`);
  for (const x of [b, c, d, e]) await retour(x);
  for (const n of [B, C, D, E]) comparerSurvie(n, avant[n], tag, 2400, 2400); // deux minutes aux mini-jeux
  await sleep(3000);
  check(arenaDirs().length === 0, `${tag} les deux arènes supprimées`, arenaDirs().join(', '));
  check(!/n'est pas aux mini-jeux avec son coffre/.test(logText()), `${tag} aucune tentative de remettre au salon un joueur de la survie`);
  check(pending().length === 0, `${tag} plus aucun coffre en cours`);
  for (const x of [a, b, c, d, e]) await quit(x);
}

S.S7 = async () => {
  await deuxParties('S7', ['Deux1', 'Deux2', 'Deux3', 'Deux4', 'Deux5'], async (a) => {
    check(await retour(a), 'S7 /survie pendant le compte à rebours de la partie 2');
    return a;
  });
};

S.S8 = async () => {
  await deuxParties('S8', ['Coupe1', 'Coupe2', 'Coupe3', 'Coupe4', 'Coupe5'], async (a) => {
    await quit(a);
    await sleep(1500);
    const again = await join('Coupe1');
    await sleep(1500);
    check(await saidSoon(again, /Te revoilà en survie/), 'S8 déconnexion pendant le compte à rebours, reconnexion : « Te revoilà en survie »',
      again.inbox.join(' | '));
    return again;
  });
};

S.S9 = async () => {
  // réparations P2 et P3 : un éliminé et un joueur venu regarder volent (ils ne tombent pas à travers l'arène) ; un
  // spectateur qui essaie de se téléporter vers un joueur en survie (menu des spectateurs) est refusé, en bon français
  const names = ['Vol1', 'Vol2', 'Vol3'];
  const { bots, avant } = await preparer(names);
  const s = await join('Vol4');
  await settle('Vol4', 300);
  const v = await join('Vol5');
  await settle('Vol5', 300);
  for (const x of [...bots, v]) await depart(x);
  const arena = await lancer(bots);
  check(await attendrePelle(names), 'S9 partie lancée');
  check(!vole('Vol1') && !vole('Vol3'), 'S9 en jeu : personne ne vole', abilities('Vol3').trim());
  check(await creuserJusquEnBas(bots[2]), 'S9 Vol3 tombé tout en bas : spectateur');
  await sleep(800);
  check(vole('Vol3'), 'S9 l\'éliminé vole (spectateur)', abilities('Vol3').trim());
  const ys = [];
  for (let i = 0; i < 6; i++) { const p = pos('Vol3'); ys.push(p ? p.y : NaN); await sleep(500); }
  check(ys.every((y) => y > 56), 'S9 l\'éliminé reste dans l\'arène, au-dessus du filet', ys.map((y) => y.toFixed(1)).join(' '));
  v.chat('/qg regarder');
  await waitFor(() => dim('Vol5') === arena && mode('Vol5') === 3, 6000, 250);
  check(dim('Vol5') === arena && vole('Vol5'), 'S9 /qg regarder : le spectateur du salon vole', abilities('Vol5').trim());
  // le menu des spectateurs vers un joueur en survie : refusé (« des mini-jeux vers la survie »)
  const t0 = logText().length;
  const target = s.player && s.player.uuid ? s.player.uuid : s._client.uuid;
  bots[2]._client.write('spectate', { target });
  await sleep(2500);
  const lg = logText().slice(t0);
  check(dim('Vol3') === arena, 'S9 spectateur → joueur en survie : il reste dans l\'arène', dim('Vol3'));
  check(/Téléportation de Vol3 refusée \(SPECTATE, des mini-jeux vers la survie\)/.test(lg) && !/de les mini-jeux/.test(lg),
    'S9 console : « … refusée (SPECTATE, des mini-jeux vers la survie) »', (lg.match(/.*Vol3.*/g) || []).join(' || ').slice(0, 300));
  // retour au salon : plus de vol
  bots[2].chat('/qg quitter');
  await waitFor(() => dim('Vol3') === 'leqg:minijeux', 6000, 250);
  check(dim('Vol3') === 'leqg:minijeux' && mode('Vol3') === 2 && !vole('Vol3'), 'S9 /qg quitter : au salon, en aventure, sans vol', abilities('Vol3').trim());
  rcon('leqg minijeux arreter tout');
  await waitFor(() => [...names, 'Vol5'].every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  for (const x of [...bots, v]) await retour(x);
  for (const n of names) comparerSurvie(n, avant[n], 'S9');
  check(mode('Vol5') === 0 && !vole('Vol5'), 'S9 le spectateur rentré en survie : en survie, sans vol', `${mode('Vol5')} ${abilities('Vol5').trim()}`);
  for (const x of [...bots, s, v]) await quit(x);
};

/** Le fichier des progrès d'un joueur (après une sauvegarde), sans la version des données. */
async function progres (id) {
  rcon('save-all flush');
  await sleep(2500);
  const f = path.join(DIR, 'world/players/advancements', `${id}.json`);
  if (!fs.existsSync(f)) return {};
  const o = JSON.parse(fs.readFileSync(f, 'utf8'));
  delete o.DataVersion;
  return o;
}
const progresGagnes = (a, b) => Object.keys(b).filter((k) => JSON.stringify(a[k]) !== JSON.stringify(b[k]))
  .map((k) => `${k} ${JSON.stringify((b[k] || {}).criteria)}`);
const recetteConnue = (n, r) => /Test passed/.test(rcon(`execute if data entity ${n} recipeBook{recipes:["${r}"]}`));

S.S10 = async () => {
  // déconnexion en pleine manche avec des boules de neige, puis reconnexion : Minecraft passe en revue l'inventaire
  // chargé (celui du Spleef) dès la connexion, avant que le coffre soit rendu ; rien ne doit en venir en survie
  const { bots, avant } = await preparer(['Boule1']);
  let [a] = bots;
  const id = uuidOf('Boule1');
  const adv0 = await progres(id);
  const recettes = ['minecraft:snow_block', 'minecraft:snow'];
  check(recettes.every((r) => !recetteConnue('Boule1', r)), 'S10 avant : ni bloc de neige ni couche de neige dans le livre de recettes');
  await depart(a);
  a.chat('/qg rejoindre spleef');
  await sleep(1000);
  rcon('leqg minijeux lancer spleef');
  await waitFor(() => /^leqg:partie_spleef_/.test(dim('Boule1') || ''), 15000, 400);
  check(await attendrePelle(['Boule1']), 'S10 manche lancée (entraînement) : la pelle');
  await creuserACote(a, 1, 0);
  await creuserACote(a, 1, 1);
  await sleep(500);
  check(hasItem('Boule1', 'minecraft:snowball'), 'S10 une boule de neige dans l\'inventaire');
  await quit(a);
  await sleep(2000);
  a = await join('Boule1');
  await sleep(2500);
  check(dim('Boule1') === 'minecraft:overworld', 'S10 reconnexion : en survie', dim('Boule1'));
  const gagnes = progresGagnes(adv0, await progres(id));
  check(gagnes.length === 0, 'S10 aucun progrès de survie gagné par les boules de neige (fichier advancements identique)', gagnes.join(' | '));
  check(recettes.every((r) => !recetteConnue('Boule1', r)), 'S10 aucune recette de neige débloquée en survie');
  comparerSurvie('Boule1', avant.Boule1, 'S10');
  await sleep(3000);
  check(arenaDirs().length === 0, 'S10 arène supprimée');
  await quit(a);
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
