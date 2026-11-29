// Banc du BedWars (2.3.0), sur la fondation des mini-jeux (voir minijeux-banc.js et spleef-banc.js) :
//   W1 partie complète Rouge contre Bleue (deux bots) : file, arène « QG » (deux bases), immobiles en survie pendant
//      le compte à rebours, équipement de départ (épée en bois, casque et plastron en cuir de l'équipe), fer et or à
//      la forge, achats à la boutique par le marchand (laine de l'équipe, épée en pierre, armure en mailles),
//      prix payés exacts, pont de laine posé depuis le bord de l'île, un bloc de la carte ne se casse pas (un bloc
//      posé, si), pas de bloc sur le point d'apparition, son propre lit ne se casse pas, mort dans le vide puis
//      réapparition (spectateur, puis de retour sur sa base avec l'armure gardée et l'épée en bois), le lit Bleu
//      cassé (« Le lit de l'équipe Bleue a été détruit par Rouge1 ! »), coup puis vide : élimination finale, « L'équipe
//      Bleue est éliminée ! », « L'équipe Rouge gagne ! », bilan, retour au salon, arène supprimée, victoire comptée ;
//      en survie : états identiques (relevé et copie NBT), ni laine ni épée du jeu, aucun progrès de survie gagné
//      (fer ramassé, achats), aucune tombe
//   W2 entraînement seul : améliorations (Forge : le fer tombe plus vite), TNT posée qui s'allume seule et ne casse
//      que les blocs posés (la carte reste), boule de feu lancée, limites de hauteur, /qg quitter : retour au salon
//   W3 équipes de deux (joueurs-par-equipe: 2) : quatre bots, deux équipes (Rouge : 1er et 3e, Bleue : 2e et 4e), pas
//      de coups entre coéquipiers, des coups entre adversaires ; un abandon (/survie) puis le dernier de son équipe
//      qui part : l'autre équipe gagne ; survie identique
// Usage : node bedwars-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <W1 W2 … | tout>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar dans plugins/.
const fs = require('fs');
const path = require('path');
const { execFileSync, spawnSync } = require('child_process');

const PORT = process.argv[2] || '25681';
const RCONP = process.argv[3] || '25781';
const DIR = process.argv[4];
const WANT = process.argv.slice(6);
process.env.PORT = PORT;
process.env.RCON = RCONP;
const L = require('./bot-lib');
const { sleep, waitFor, Vec3 } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR, 'banc-bedwars');
fs.mkdirSync(OUT, { recursive: true });

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const pending = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
const dim = (n) => { const m = rcon(`data get entity ${n} Dimension`).match(/"([a-z0-9_:]+)"/); return m ? m[1] : null; };
const mode = (n) => { const m = rcon(`data get entity ${n} playerGameType`).match(/: (\d+)$/m); return m ? Number(m[1]) : -1; };
const pos = (n) => L.serverPos(n);
const health = (n) => { const m = rcon(`data get entity ${n} Health`).match(/: ([\d.]+)f/); return m ? Number(m[1]) : -1; };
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
const has = (n, id) => /Test passed/.test(rcon(`execute if items entity ${n} container.* ${id}`));
const count = (n, id) => { const m = rcon(`execute if items entity ${n} container.* ${id}`).match(/[Cc]ount: (\d+)/); return m ? Number(m[1]) : 0; };
const wears = (n, slot, id) => /Test passed/.test(rcon(`execute if items entity ${n} armor.${slot} ${id}`));
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 5000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const block = (world, x, y, z, id) => /Test passed/.test(rcon(`execute in ${world} if block ${x} ${y} ${z} ${id}`));
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };

// La carte à deux équipes : Rouge au sud (0, 44), Bleue au nord (0, -44) ; le dessus des îles à y 64.
const SOL = 64;
const BASE = {
  Rouge: { sp: [0.5, 42.5], forge: [-3.5, 45.5], marchand: [6.5, 41.5], intendant: [-5.5, 41.5], tete: [0, 50], pied: [0, 49], devant: 46.5, dir: 1 },
  Bleue: { sp: [0.5, -41.5], forge: [4.5, -44.5], marchand: [-5.5, -40.5], intendant: [6.5, -40.5], tete: [0, -50], pied: [0, -49], devant: -45.5, dir: -1 }
};

async function join (name) {
  const bot = L.createBot(name);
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
async function lancer (bots, graine = 42) {
  // l'un après l'autre : l'ordre de la file fait les équipes (le 1er Rouge, le 2e Bleue…)
  for (const b of bots) { b.chat('/qg rejoindre bedwars'); await sleep(600); }
  await sleep(800);
  rcon(`leqg minijeux lancer bedwars ${graine}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 400);
  return dim(names[0]);
}
const enJeu = (names, ms = 20000) => waitFor(() => names.every((n) => has(n, 'minecraft:wooden_sword')), ms, 400);
function victoires (uuid) {
  rcon('leqg save');
  spawnSync('sleep', ['1.5']);
  const t = fs.readFileSync(path.join(DIR, 'plugins/LEQG/data.yml'), 'utf8');
  const m = t.match(new RegExp(`${uuid}'?: (\\d+)`));
  return m ? Number(m[1]) : 0;
}
const uuidOf = (name) => { const m = rcon(`data get entity ${name} UUID`).match(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/); if (!m) return null; const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const s = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`; };
async function progres (id) {
  rcon('save-all flush');
  await sleep(2500);
  const f = path.join(DIR, 'world/players/advancements', `${id}.json`);
  if (!fs.existsSync(f)) return {};
  const o = JSON.parse(fs.readFileSync(f, 'utf8'));
  delete o.DataVersion;
  return o;
}
const progresGagnes = (a, b) => Object.keys(b).filter((k) => JSON.stringify(a[k]) !== JSON.stringify(b[k]));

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
function comparerSurvie (n, avant, label, marge = 1200, margeNbt = 600) {
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), [], margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  const jeu = ['minecraft:red_wool', 'minecraft:blue_wool', 'minecraft:wooden_sword', 'minecraft:stone_sword',
    'minecraft:chainmail_boots', 'minecraft:tnt', 'minecraft:fire_charge'];
  const fuites = jeu.filter((id) => has(n, id));
  check(fuites.length === 0, `${label} ${n} : aucun objet du BedWars en survie`, fuites.join(', '));
}

/** Va au marchand (téléporté devant lui) et ouvre la boutique ; la fenêtre, ou null. */
async function boutique (bot, arena, base, quoi = 'marchand') {
  const [x, z] = BASE[base][quoi];
  const dx = base === 'Rouge' ? (quoi === 'marchand' ? -2 : 2) : (quoi === 'marchand' ? 2 : -2);
  rcon(`execute in ${arena} run tp ${bot.username} ${x + dx} ${SOL + 1} ${z} ${dx > 0 ? 90 : -90} 10`);
  await sleep(1500);
  const near = () => Object.values(bot.entities).find((e) => e.name === 'villager' && e.position.distanceTo(new Vec3(x, SOL + 1, z)) < 1.5);
  await waitFor(() => !!near(), 4000, 200);
  const v = near();
  if (!v) { console.log(`   (${bot.username} : pas de ${quoi} en vue)`); return null; }
  for (let essai = 0; essai < 3 && !bot.currentWindow; essai++) {
    const open = new Promise((resolve) => { bot.once('windowOpen', resolve); setTimeout(() => resolve(null), 2500); });
    // (« interact_at » : le simple « interact » de mineflayer en 1.20.4 ne passe pas ViaVersion jusqu'à Paper 26.3)
    try { await bot.lookAt(v.position.offset(0, 1.6, 0), true); await bot.activateEntityAt(v, v.position.offset(0, 1, 0)); } catch (e) { console.log(`   (${bot.username} : ${e.message})`); }
    await open;
  }
  return bot.currentWindow;
}
async function cliquer (bot, slot) {
  try { await bot.clickWindow(slot, 0, 0); } catch (e) { /* le serveur annule toujours le clic : normal */ }
  await sleep(700);
}
/** Le bord avant de l'île (vers le centre) sur l'allée (x = 0) : le dernier bloc plein de y 64. */
function bordAvant (arena, base) {
  const d = BASE[base].dir; // vers le centre : z décroissant pour Rouge (dir 1), croissant pour Bleue
  let z = BASE[base].sp[1] - 0.5 * d;
  for (let k = 0; k < 20; k++) {
    const nz = Math.round(z - d);
    if (block(arena, 0, SOL, nz, 'minecraft:air')) return Math.round(z);
    z = nz;
  }
  return null;
}

const S = {};

S.W1 = async () => {
  const names = ['Rouge1', 'Bleue1'];
  const { bots, avant } = await preparer(names, ['Rouge1']);
  const [r, b] = bots;
  const uR = uuidOf('Rouge1');
  const uB = uuidOf('Bleue1');
  const adv0 = await progres(uB);
  const advR0 = await progres(uR);
  const v0 = victoires(uR);
  for (const x of bots) await depart(x);
  const tq = r.inbox.length;
  const arena = await lancer(bots);
  check(said(r, /Tu es dans la file de BedWars/, tq), 'W1 file d\'attente du BedWars', r.inbox.slice(tq).join(' | '));
  check(/^leqg:partie_bedwars_\d+$/.test(arena || ''), 'W1 arène du BedWars créée', arena);
  await sleep(1500);
  check(names.every((n) => mode(n) === 0), 'W1 en survie dans l\'arène');
  const pr = pos('Rouge1');
  const pb = pos('Bleue1');
  check(pr && Math.abs(pr.x - 0.5) < 0.6 && Math.abs(pr.z - 42.5) < 0.6 && Math.abs(pr.y - (SOL + 1)) < 0.6, 'W1 Rouge1 sur sa base (sud)', `${pr}`);
  check(pb && Math.abs(pb.x - 0.5) < 0.6 && Math.abs(pb.z + 41.5) < 0.6, 'W1 Bleue1 sur sa base (nord)', `${pb}`);
  check(block(arena, 0, SOL + 1, 50, 'minecraft:red_bed') && block(arena, 0, SOL + 1, -50, 'minecraft:blue_bed'), 'W1 les deux lits dans leur alcôve');
  check(names.every((n) => !has(n, 'minecraft:wooden_sword')), 'W1 rien en main avant le départ');
  const t0 = r.inbox.length;
  check(await enJeu(names), 'W1 départ : l\'épée en bois');
  check(wears('Rouge1', 'head', 'minecraft:leather_helmet[minecraft:dyed_color=11546150]') && wears('Bleue1', 'chest', 'minecraft:leather_chestplate[minecraft:dyed_color=3949738]'),
    'W1 casque et plastron en cuir à la couleur de l\'équipe');
  check(await saidSoon(r, /protège ton lit, casse celui des autres/, t0), 'W1 règles annoncées', r.inbox.slice(t0).join(' | '));
  check(said(r, /Équipe Rouge : Rouge1\./, t0) && said(r, /Équipe Bleue : Bleue1\./, t0), 'W1 équipes annoncées');
  // le fer et l'or tombent à la forge
  const [fx, fz] = BASE.Rouge.forge;
  rcon(`execute in ${arena} run tp Rouge1 ${fx} ${SOL + 1} ${fz} 0 0`);
  await waitFor(() => count('Rouge1', 'minecraft:iron_ingot') >= 6, 15000, 500);
  const fer = count('Rouge1', 'minecraft:iron_ingot');
  check(fer >= 6, 'W1 du fer ramassé à la forge', `${fer}`);
  rcon(`give Rouge1 minecraft:iron_ingot ${34 - fer}`); // de quoi tout acheter (34 au total)
  await sleep(500);
  // la boutique : laine (4 fer), épée en pierre (10 fer), armure en mailles (24 fer) — 38 > 34 : la dernière manque
  const w = await boutique(r, arena, 'Rouge');
  check(w && /Boutique/.test(JSON.stringify(w.title)), 'W1 clic droit sur le marchand : la boutique', w ? JSON.stringify(w.title) : 'pas de fenêtre');
  const ferAvant = count('Rouge1', 'minecraft:iron_ingot');
  await cliquer(r, 19); // Blocs → laine
  check(count('Rouge1', 'minecraft:red_wool') === 16, 'W1 laine achetée : 16 blocs de laine rouge', `${count('Rouge1', 'minecraft:red_wool')}`);
  check(count('Rouge1', 'minecraft:iron_ingot') === ferAvant - 4, 'W1 laine payée 4 fer', `${ferAvant} → ${count('Rouge1', 'minecraft:iron_ingot')}`);
  await cliquer(r, 2); // rayon Armes
  await cliquer(r, 19); // épée en pierre
  check(has('Rouge1', 'minecraft:stone_sword') && !has('Rouge1', 'minecraft:wooden_sword'), 'W1 épée en pierre : elle remplace l\'épée en bois');
  await cliquer(r, 3); // rayon Armures
  const ferAvantArmure = count('Rouge1', 'minecraft:iron_ingot');
  await cliquer(r, 19); // mailles (24 fer) : il reste 20 fer
  check(!wears('Rouge1', 'feet', 'minecraft:chainmail_boots') && count('Rouge1', 'minecraft:iron_ingot') === ferAvantArmure,
    'W1 pas assez de fer : rien n\'est pris', `${ferAvantArmure} → ${count('Rouge1', 'minecraft:iron_ingot')}`);
  rcon('give Rouge1 minecraft:iron_ingot 4');
  await sleep(400);
  await cliquer(r, 19);
  check(wears('Rouge1', 'feet', 'minecraft:chainmail_boots') && wears('Rouge1', 'legs', 'minecraft:chainmail_leggings'),
    'W1 armure en mailles achetée (jambières et bottes)');
  check(count('Rouge1', 'minecraft:iron_ingot') === 0, 'W1 armure payée 24 fer', `${count('Rouge1', 'minecraft:iron_ingot')}`);
  if (r.currentWindow) r.closeWindow(r.currentWindow);
  await sleep(500);
  // un bloc posé se casse, un bloc de la carte non ; pas de bloc sur le point d'apparition
  const wool = r.inventory.items().find((i) => i.name === 'red_wool');
  rcon(`execute in ${arena} run tp Rouge1 3.5 ${SOL + 1} 37.5 180 30`);
  await sleep(1200);
  if (wool) await r.equip(wool, 'hand');
  try { await r.placeBlock(r.blockAt(new Vec3(3, SOL, 36)), new Vec3(0, 1, 0)); } catch (e) { /* vérifié par RCON */ }
  await sleep(600);
  check(block(arena, 3, SOL + 1, 36, 'minecraft:red_wool'), 'W1 laine posée dans la cour');
  try { await r.dig(r.blockAt(new Vec3(3, SOL + 1, 36)), true); } catch (e) { /* vérifié par RCON */ }
  await sleep(600);
  check(block(arena, 3, SOL + 1, 36, 'minecraft:air'), 'W1 un bloc posé se casse');
  const sous = r.blockAt(new Vec3(3, SOL, 36));
  try { await r.dig(sous, true); } catch (e) { /* refusé */ }
  await sleep(600);
  check(!block(arena, 3, SOL, 36, 'minecraft:air'), 'W1 un bloc de la carte ne se casse pas', sous ? sous.name : '');
  rcon(`execute in ${arena} run tp Rouge1 0.5 ${SOL + 1} 40.5 0 60`);
  await sleep(1000);
  const ta = r.actionBars.length;
  try { await r.placeBlock(r.blockAt(new Vec3(0, SOL, 42)), new Vec3(0, 1, 0)); } catch (e) { /* refusé */ }
  await sleep(600);
  check(block(arena, 0, SOL + 1, 42, 'minecraft:air'), 'W1 pas de bloc sur le point d\'apparition', r.actionBars.slice(ta).join(' | '));
  // un pont de laine depuis le bord de l'île, vers le centre
  const bord = bordAvant(arena, 'Rouge');
  check(bord !== null, 'W1 le bord avant de l\'île trouvé', `${bord}`);
  let pont = 0;
  if (bord !== null) {
    for (let k = 0; k < 6; k++) {
      const zb = bord - k; // la dernière dalle sous les pieds
      rcon(`execute in ${arena} run tp Rouge1 0.5 ${SOL + 1} ${zb + 0.5} 180 75`);
      await sleep(700);
      const w2 = r.inventory.items().find((i) => i.name === 'red_wool');
      if (w2) await r.equip(w2, 'hand');
      try { await r.placeBlock(r.blockAt(new Vec3(0, SOL, zb)), new Vec3(0, 0, -1)); } catch (e) { /* vérifié par RCON */ }
      await sleep(500);
      if (block(arena, 0, SOL, zb - 1, 'minecraft:red_wool')) pont++;
    }
  }
  check(pont === 6, 'W1 un pont de six blocs de laine au-dessus du vide', `${pont}`);
  // son propre lit ne se casse pas
  rcon(`execute in ${arena} run tp Rouge1 0.5 ${SOL + 1} ${BASE.Rouge.devant} 0 30`);
  await sleep(1200);
  const tl = r.actionBars.length;
  try { await r.dig(r.blockAt(new Vec3(0, SOL + 1, 49)), true); } catch (e) { /* refusé */ }
  await sleep(800);
  check(block(arena, 0, SOL + 1, 49, 'minecraft:red_bed'), 'W1 son propre lit ne se casse pas', r.actionBars.slice(tl).join(' | '));
  // mort dans le vide avec son lit : réapparition
  const tm = r.inbox.length;
  rcon(`execute in ${arena} run tp Bleue1 0.5 30 0.5`);
  await waitFor(() => mode('Bleue1') === 3, 6000, 200);
  check(mode('Bleue1') === 3, 'W1 Bleue1 tombé dans le vide : en attente (spectateur), pas mort');
  check(await saidSoon(r, /Bleue1 est tombé dans le vide\./, tm), 'W1 la chute annoncée', r.inbox.slice(tm).join(' | '));
  await waitFor(() => mode('Bleue1') === 0, 9000, 300);
  const pb2 = pos('Bleue1');
  check(mode('Bleue1') === 0 && pb2 && Math.abs(pb2.z + 41.5) < 1, 'W1 réapparition sur sa base après 5 s', `${pb2}`);
  check(has('Bleue1', 'minecraft:wooden_sword'), 'W1 réapparu avec son épée en bois');
  // le lit bleu cassé par Rouge1
  rcon(`execute in ${arena} run tp Rouge1 0.5 ${SOL + 1} ${BASE.Bleue.devant} 180 30`);
  await sleep(1500);
  const tlit = b.inbox.length;
  const lit = r.blockAt(new Vec3(0, SOL + 1, -49));
  try { await r.dig(lit, true); } catch (e) { console.log(`   (lit : ${e.message})`); }
  await sleep(1000);
  check(block(arena, 0, SOL + 1, -49, 'minecraft:air') && block(arena, 0, SOL + 1, -50, 'minecraft:air'), 'W1 le lit bleu est cassé (les deux moitiés)');
  check(await saidSoon(b, /Le lit de l'équipe Bleue a été détruit par Rouge1 !/, tlit), 'W1 « Le lit de l\'équipe Bleue a été détruit par Rouge1 ! »', b.inbox.slice(tlit).join(' | '));
  // un coup, puis le vide : élimination finale
  rcon(`execute in ${arena} run tp Bleue1 0.5 ${SOL + 1} -38.5 0 0`, `execute in ${arena} run tp Rouge1 0.5 ${SOL + 1} -36.5 180 0`);
  await sleep(1500);
  const hp0 = health('Bleue1');
  for (let k = 0; k < 5 && health('Bleue1') >= hp0; k++) {
    rcon(`execute in ${arena} run tp Rouge1 0.5 ${SOL + 1} -36.5 180 10`);
    await sleep(400);
    const cible = Object.values(r.entities).find((e) => e.username === 'Bleue1');
    if (cible) { await r.lookAt(cible.position.offset(0, 1.5, 0), true); r.attack(cible); }
    await sleep(1000);
  }
  check(health('Bleue1') < hp0, 'W1 un coup de Rouge1 fait mal à Bleue1', `${hp0} → ${health('Bleue1')}`);
  const tf = r.inbox.length;
  rcon(`execute in ${arena} run tp Bleue1 0.5 30 0.5`);
  check(await saidSoon(r, /Bleue1 a été poussé dans le vide par Rouge1\. ÉLIMINATION FINALE !/, tf, 6000), 'W1 élimination finale (le dernier coup compte)', r.inbox.slice(tf).join(' | '));
  check(said(r, /L'équipe Bleue est éliminée !/, tf), 'W1 « L\'équipe Bleue est éliminée ! »');
  check(await saidSoon(r, /BedWars : L'équipe Rouge gagne !/, tf, 6000), 'W1 « L\'équipe Rouge gagne ! »', r.inbox.slice(tf).join(' | '));
  check(said(r, /Tu as tué 1 joueur \(dont 1 élimination finale\) et cassé 1 lit\./, tf), 'W1 bilan de Rouge1', r.inbox.slice(tf).join(' | '));
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 15000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'W1 fin de partie : retour au salon');
  check(names.every((n) => has(n, 'minecraft:compass') && !has(n, 'minecraft:red_wool') && !has(n, 'minecraft:stone_sword')),
    'W1 au salon : la boussole, plus rien du BedWars');
  await sleep(3000);
  check(arenaDirs().length === 0, 'W1 arène supprimée du disque', arenaDirs().join(', '));
  check(victoires(uR) === v0 + 1, 'W1 victoire comptée aux mini-jeux (data.yml)', `${v0} → ${victoires(uR)}`);
  for (const x of bots) await retour(x);
  check(names.every((n) => dim(n) === 'minecraft:overworld'), 'W1 /survie : tous en survie');
  for (const n of names) comparerSurvie(n, avant[n], 'W1');
  const gagnes = progresGagnes(adv0, await progres(uB));
  check(gagnes.length === 0, 'W1 Bleue1 : aucun progrès de survie gagné (épée, armure du BedWars)', gagnes.join(' | '));
  const gagnesR = progresGagnes(advR0, await progres(uR));
  check(gagnesR.length === 0, 'W1 Rouge1 : aucun progrès de survie gagné (fer ramassé, achats)', gagnesR.join(' | '));
  check(!/Graves.*(Rouge1|Bleue1)/i.test(logText()), 'W1 GravesX : aucune tombe');
  check(pending().length === 0, 'W1 plus aucun coffre en cours');
  for (const x of bots) await quit(x);
};

S.W2 = async () => {
  const { bots, avant } = await preparer(['Seul2']);
  const [a] = bots;
  await depart(a);
  const arena = await lancer([a], 7);
  check(await enJeu(['Seul2']), 'W2 entraînement : l\'épée en bois');
  check(await saidSoon(a, /entraînement/), 'W2 entraînement annoncé');
  // la forge du niveau 1 : le fer tombe plus vite
  rcon('give Seul2 minecraft:diamond 2');
  await sleep(500);
  const w = await boutique(a, arena, 'Rouge', 'intendant');
  check(w && /Améliorations/.test(JSON.stringify(w.title)), 'W2 clic droit sur l\'intendant : les améliorations', w ? JSON.stringify(w.title) : '');
  const t0 = a.inbox.length;
  await cliquer(a, 14); // Forge
  check(count('Seul2', 'minecraft:diamond') === 0, 'W2 Forge I payée 2 diamants');
  check(await saidSoon(a, /Seul2 a acheté Forge I pour l'équipe\./, t0), 'W2 amélioration annoncée', a.inbox.slice(t0).join(' | '));
  if (a.currentWindow) a.closeWindow(a.currentWindow);
  const [fx, fz] = BASE.Rouge.forge;
  rcon(`execute in ${arena} run kill @e[type=item]`, `execute in ${arena} run tp Seul2 ${fx} ${SOL + 1} ${fz} 0 0`, 'clear Seul2 minecraft:iron_ingot');
  await sleep(6200);
  const fer = count('Seul2', 'minecraft:iron_ingot');
  check(fer >= 5, 'W2 Forge I : au moins 5 fer en 6 s (1 par seconde)', `${fer}`);
  // TNT : posée contre un mur de laine, elle s'allume seule ; seule la laine casse
  rcon(`execute in ${arena} run tp Seul2 -2.5 ${SOL + 1} 33.5 0 40`, 'give Seul2 minecraft:red_wool 8', 'give Seul2 minecraft:tnt 1');
  await sleep(1200);
  rcon(`execute in ${arena} run fill -1 ${SOL + 1} 36 1 ${SOL + 1} 36 minecraft:air`);
  const laine = a.inventory.items().find((i) => i.name === 'red_wool');
  if (laine) await a.equip(laine, 'hand');
  for (const x of [-1, 0, 1]) {
    try { await a.placeBlock(a.blockAt(new Vec3(x, SOL, 36)), new Vec3(0, 1, 0)); } catch (e) { /* vérifié */ }
    await sleep(300);
  }
  const poses = [-1, 0, 1].filter((x) => block(arena, x, SOL + 1, 36, 'minecraft:red_wool')).length;
  check(poses === 3, 'W2 trois blocs de laine posés', `${poses}`);
  const tnt = a.inventory.items().find((i) => i.name === 'tnt');
  if (tnt) await a.equip(tnt, 'hand');
  try { await a.placeBlock(a.blockAt(new Vec3(0, SOL, 35)), new Vec3(0, 1, 0)); } catch (e) { /* la TNT s'allume */ }
  await sleep(500);
  check(block(arena, 0, SOL + 1, 35, 'minecraft:air'), 'W2 la TNT posée s\'allume (le bloc devient de la TNT allumée)');
  rcon(`execute in ${arena} run tp Seul2 2.5 ${SOL + 1} 44.5 0 0`);
  await sleep(3500);
  check([-1, 0, 1].every((x) => block(arena, x, SOL + 1, 36, 'minecraft:air')), 'W2 la TNT casse la laine posée');
  check(!block(arena, 0, SOL, 35, 'minecraft:air') && !block(arena, 0, SOL, 36, 'minecraft:air') && !block(arena, -1, SOL, 35, 'minecraft:air'),
    'W2 la TNT ne casse pas la carte (le pavé reste)');
  // boule de feu : lancée d'un clic droit
  rcon('give Seul2 minecraft:fire_charge 1');
  await sleep(500);
  const feu = a.inventory.items().find((i) => i.name === 'fire_charge');
  if (feu) await a.equip(feu, 'hand');
  await a.look(0, -0.2, true);
  a.activateItem();
  await sleep(300);
  a.deactivateItem();
  const balle = /fireball/.test(rcon(`execute in ${arena} run data get entity @e[type=fireball,limit=1] id`)) || /Test passed/.test(rcon(`execute in ${arena} if entity @e[type=fireball]`));
  check(balle || count('Seul2', 'minecraft:fire_charge') === 0, 'W2 boule de feu lancée', rcon(`execute in ${arena} if entity @e[type=fireball]`).trim());
  // l'œuf-pont, acheté à la boutique (1 émeraude) puis lancé au-dessus du vide : un pont de laine derrière lui
  rcon('give Seul2 minecraft:emerald 1');
  await sleep(400);
  const wb = await boutique(a, arena, 'Rouge');
  check(!!wb, 'W2 boutique ouverte');
  await cliquer(a, 7); // Utilitaires
  await cliquer(a, 23); // œuf-pont
  check(count('Seul2', 'minecraft:egg') === 1 && count('Seul2', 'minecraft:emerald') === 0, 'W2 œuf-pont acheté (1 émeraude)');
  if (a.currentWindow) a.closeWindow(a.currentWindow);
  const bord = bordAvant(arena, 'Rouge');
  rcon(`execute in ${arena} run tp Seul2 0.5 ${SOL + 1} ${bord + 0.5} 180 0`);
  await sleep(1200);
  const oeuf = a.inventory.items().find((i) => i.name === 'egg');
  if (oeuf) await a.equip(oeuf, 'hand');
  await a.lookAt(new Vec3(0.5, SOL + 2.2, bord - 12), true); // vers le centre (le nord), presque à l'horizontale
  a.activateItem();
  a.deactivateItem();
  await sleep(2500);
  let laines = 0;
  for (let k = 2; k <= 14; k++) {
    for (const x of [-1, 0, 1]) {
      for (const y of [SOL - 2, SOL - 1, SOL, SOL + 1]) {
        if (block(arena, x, y, bord - k, 'minecraft:red_wool')) laines++;
      }
    }
  }
  check(laines >= 8, 'W2 l\'œuf-pont pose un pont de laine rouge au-dessus du vide', `${laines} blocs`);
  // limites : trop haut
  rcon(`execute in ${arena} run fill 20 ${SOL + 25} 40 20 ${SOL + 25} 40 minecraft:glass`, `execute in ${arena} run tp Seul2 20.5 ${SOL + 26} 40.5 0 60`, 'give Seul2 minecraft:red_wool 4');
  await sleep(1200);
  const laine2 = a.inventory.items().find((i) => i.name === 'red_wool');
  if (laine2) await a.equip(laine2, 'hand');
  const tb = a.actionBars.length;
  try { await a.placeBlock(a.blockAt(new Vec3(20, SOL + 25, 40)), new Vec3(0, 0, 1)); } catch (e) { /* refusé */ }
  await sleep(600);
  check(block(arena, 20, SOL + 25, 41, 'minecraft:air'), 'W2 on ne construit pas trop haut', a.actionBars.slice(tb).join(' | '));
  // /qg quitter : au salon
  a.chat('/qg quitter');
  await waitFor(() => dim('Seul2') === 'leqg:minijeux', 8000, 300);
  check(dim('Seul2') === 'leqg:minijeux' && has('Seul2', 'minecraft:compass') && !has('Seul2', 'minecraft:red_wool'), 'W2 /qg quitter : au salon, plus rien du BedWars');
  await waitFor(() => arenaDirs().length === 0, 15000, 500); // la partie désertée finit (écran de fin), puis l'arène part
  check(arenaDirs().length === 0, 'W2 arène supprimée', arenaDirs().join(', '));
  await retour(a);
  comparerSurvie('Seul2', avant.Seul2, 'W2');
  await quit(a);
};

S.W3 = async () => {
  rcon('leqg reload');
  const f = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  const yml0 = fs.readFileSync(f, 'utf8');
  fs.writeFileSync(f, yml0.replace(/joueurs-par-equipe: 1/, 'joueurs-par-equipe: 2'));
  rcon('leqg reload');
  const names = ['Duo1', 'Duo2', 'Duo3', 'Duo4'];
  const { bots, avant } = await preparer(names);
  try {
    for (const x of bots) await depart(x);
    for (const x of bots) { x.chat('/qg rejoindre bedwars'); await sleep(400); }
    await sleep(800);
    rcon('leqg minijeux lancer bedwars 9');
    await waitFor(() => names.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 400);
    const arena = dim('Duo1');
    check(await enJeu(names), 'W3 quatre joueurs en jeu');
    const t0 = bots[0].inbox.length;
    check(await saidSoon(bots[0], /Équipe Rouge : Duo1 et Duo3\./, 0) && said(bots[0], /Équipe Bleue : Duo2 et Duo4\./, 0),
      'W3 deux équipes de deux, dans l\'ordre de la file', bots[0].inbox.slice(-8).join(' | '));
    // coéquipiers : pas de coups
    rcon(`execute in ${arena} run tp Duo3 0.5 ${SOL + 1} 38.5 180 0`, `execute in ${arena} run tp Duo1 0.5 ${SOL + 1} 36.5 0 0`);
    await sleep(1500);
    const hp = health('Duo3');
    for (let k = 0; k < 3; k++) {
      const e3 = Object.values(bots[0].entities).find((e) => e.username === 'Duo3');
      if (e3) { await bots[0].lookAt(e3.position.offset(0, 1.5, 0), true); bots[0].attack(e3); }
      await sleep(900);
    }
    check(health('Duo3') === hp, 'W3 pas de coups entre coéquipiers', `${hp} → ${health('Duo3')}`);
    // adversaires : des coups
    rcon(`execute in ${arena} run tp Duo2 0.5 ${SOL + 1} 38.5 180 0`);
    await sleep(1500);
    const hp2 = health('Duo2');
    for (let k = 0; k < 3 && health('Duo2') >= hp2; k++) {
      const e2 = Object.values(bots[0].entities).find((e) => e.username === 'Duo2');
      if (e2) { await bots[0].lookAt(e2.position.offset(0, 1.5, 0), true); bots[0].attack(e2); }
      await sleep(900);
    }
    check(health('Duo2') < hp2, 'W3 des coups entre adversaires', `${hp2} → ${health('Duo2')}`);
    // Duo2 rentre en survie (abandon), puis Duo4 aussi : la Bleue n'a plus personne, la Rouge gagne
    const ta = bots[0].inbox.length;
    await retour(bots[1]);
    check(await saidSoon(bots[0], /Duo2 abandonne\./, ta), 'W3 abandon annoncé', bots[0].inbox.slice(ta).join(' | '));
    await retour(bots[3]);
    check(await saidSoon(bots[0], /L'équipe Bleue est éliminée !/, ta, 6000), 'W3 l\'équipe Bleue éliminée (plus personne)', bots[0].inbox.slice(ta).join(' | '));
    check(await saidSoon(bots[0], /BedWars : L'équipe Rouge gagne !/, ta, 6000), 'W3 l\'équipe Rouge gagne', bots[0].inbox.slice(ta).join(' | '));
    await waitFor(() => ['Duo1', 'Duo3'].every((n) => dim(n) === 'leqg:minijeux'), 15000, 500);
    check(['Duo1', 'Duo3'].every((n) => dim(n) === 'leqg:minijeux'), 'W3 les gagnants reviennent au salon');
    for (const i of [0, 2]) await retour(bots[i]);
    for (const n of names) comparerSurvie(n, avant[n], 'W3', 2400, 2400); // (plus d'une minute aux mini-jeux)
    await sleep(2000);
    check(arenaDirs().length === 0, 'W3 arène supprimée', arenaDirs().join(', '));
  } finally {
    fs.writeFileSync(f, yml0);
    rcon('leqg reload');
    for (const x of bots) await quit(x);
  }
};

(async () => {
  // (difficulté normale : en paisible, la vie et la faim remontent toutes seules et fausseraient les relevés de survie)
  rcon('time set day', 'weather clear', 'difficulty normal', 'gamerule spawn_monsters false', 'gamerule advance_time false',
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
