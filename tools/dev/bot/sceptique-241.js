// Sceptique de la 2.4.1 (BedWars : lit à découvert, trois cartes, grande carte jusqu'à 16 joueurs) : essayer de CASSER
// le BedWars, et surtout la SURVIE à travers lui. Chaque contrôle dit ce qui DEVRAIT être vrai ; un ÉCHEC est un
// problème à rapporter (voir docs/dev/TESTING.md, « Sceptique 2.4.1 »). Rien n'est réparé ici.
//
// Chaque victime part avec un état de survie (les « riches » au NETHER, avec `mjtest remplir` : objets enchantés et
// nommés, armure, bouclier, coffre de l'Ender, XP, effets, faim…). Avant le départ : relevé (`mjtest etat`), copie NBT
// complète (`minijeux-nbt.py`), fichier des progrès (`advancements/<uuid>.json`) et `mjtest infos`. Au retour (ou à la
// reconnexion, ou au redémarrage du serveur) : tout identique, dans son monde de survie, aucun objet des jeux, plus aucun
// coffre en cours, aucune tombe.
//   X1 lit à découvert (Le QG, deux bots) : son équipe ne le casse pas (les deux moitiés) ; on l'entoure de laine (six
//      côtés au sol, deux dessus par un clic droit sur le lit) ; la TNT d'un ennemi souffle la laine mais pas le lit ; un
//      lit couvert ne se casse pas « à travers » la laine (comme le ferait un client trafiqué) ; l'ennemi creuse la laine
//      puis casse le lit (accepté, annoncé une fois) ; le sol sous le lit ne se casse pas ; élimination finale, victoire
//   X2 grande carte à 12 bots (W5 non : ici l'admin lance sans carte, le Festival est choisi tout seul) : temps de dessin
//      et de création, TPS et ms par tick au départ et après 75 s, tas Java avant / pendant / après ; générateurs après
//      75 s : chaque objet dans l'arène et sur une île (pas tombé, pas dehors), aucun générateur en double (pas plus
//      d'objets qu'un seul générateur n'en donne en 75 s), plafonds respectés ; fin : arène déchargée (`mjtest mondes`)
//      et supprimée du disque, aucun bloc de la carte dans le salon ni dans la survie, tout le monde en survie, identique
//   X3 changement de carte : deux parties EN MÊME TEMPS (Camping pour une paire, Festival pour l'autre), une laine posée
//      dans la première ; puis Le QG pour la même paire (nouvelle arène, la laine n'y est pas) ; puis `carte: grande`
//      dans minijeux.yml + reload : la carte suit le réglage ; un lancement par l'admin avec une file VIDE
//   X4 déconnexions : un joueur expulsé pendant le dessin de la grande carte (l'autre ne doit pas attendre une équipe
//      fantôme) ; un joueur avec du fer de la forge qui se déconnecte en pleine partie puis revient (survie rendue, la
//      partie continue pour les autres, son équipe éliminée) ; reconnexion puis /minijeux : pas de retour dans la partie
//   X5 `leqg reload` pendant une partie (réglages changés : réapparition, joueurs max, carte imposée, puis un fichier
//      illisible) : la partie continue (forge, réapparition, lit, victoire) ; reload pendant le dessin de la carte
//   X6 `stop` en pleine partie de la grande carte (laine, TNT, perle en vol), redémarrage : arène supprimée, survie
//      rendue (le riche au Nether)
//   MAJ mise à jour 2.4.0 → 2.4.1 avec un minijeux.yml MODIFIÉ par l'admin : à lancer sur un serveur NEUF démarré avec
//      le LEQG.jar 2.4.0 (pack publié) ; le scénario arrête le serveur, modifie le fichier (joueurs max du BedWars),
//      redémarre avec <jar-LEQG> 2.4.1 : le fichier ne doit JAMAIS être remplacé (octet pour octet), le modèle 2.4.1 est
//      posé à côté, la console et `leqg diag` le disent, puis des parties de BedWars avec l'ancien fichier
// Usage : node sceptique-241.js <port> <rcon> <dossier-serveur> <jar-LEQG> <X1 X2 … | tout | MAJ>
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) avec MiniJeuxTest.jar (avec « mjtest objets »,
// « mjtest mondes » et « mjtest memoire ») dans plugins/ ; LEQG_TEST_CACHE doit être défini (redémarrages).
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
const OUT = path.join(DIR, 'banc-sceptique241');
fs.mkdirSync(OUT, { recursive: true });

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const pending = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
const UUIDS = {};
const pendingDe = (names) => pending().filter((f) => names.some((n) => UUIDS[n] && f.startsWith(UUIDS[n])));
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
const has = (n, id) => /Test passed/.test(rcon(`execute if items entity ${n} container.* ${id}`));
const count = (n, id) => { const m = rcon(`execute if items entity ${n} container.* ${id}`).match(/[Cc]ount: (\d+)/); return m ? Number(m[1]) : 0; };
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const saidSoon = (bot, re, since = 0, ms = 5000) => waitFor(() => said(bot, re, since), ms, 100);
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const block = (world, x, y, z, id) => /Test passed/.test(rcon(`execute in ${world} if block ${x} ${y} ${z} ${id}`));
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_')) : []; };
const infos = (n) => { const m = rcon(`mjtest infos ${n}`).match(/^infos (.*)$/m); return m ? m[1].trim() : '?'; };
const mondes = () => (rcon('mjtest mondes').match(/^mondes (.*)$/m) || ['', ''])[1].trim();
const memoire = () => { const m = rcon('mjtest memoire').match(/memoire (\d+) (\d+)/); return m ? Number(m[1]) : -1; };
/** Les objets au sol du monde de ce joueur : [{type, n, x, y, z}]. */
function objets (n) {
  const m = rcon(`mjtest objets ${n}`).match(/^objets ?(.*)$/m);
  if (!m || !m[1].trim()) return [];
  return m[1].split(' ; ').map((s) => {
    const r = s.match(/^(\w+)\*(\d+)@(-?[\d.]+),(-?[\d.]+),(-?[\d.]+)$/);
    return r ? { type: r[1], n: Number(r[2]), x: Number(r[3]), y: Number(r[4]), z: Number(r[5]) } : { type: '?', n: 0, x: 0, y: 0, z: 0, brut: s };
  });
}
/** Les objets d'un type regroupés par point de chute (même x, z à 0,7 bloc près : un générateur = un point). */
function tas (liste, type) {
  const out = [];
  for (const o of liste.filter((x) => x.type === type)) {
    const t = out.find((g) => Math.abs(g.x - o.x) < 0.7 && Math.abs(g.z - o.z) < 0.7);
    if (t) t.n += o.n; else out.push({ x: o.x, y: o.y, z: o.z, n: o.n });
  }
  return out;
}
const JEUX = ['minecraft:red_wool', 'minecraft:blue_wool', 'minecraft:lime_wool', 'minecraft:wooden_sword',
  'minecraft:stone_sword', 'minecraft:tnt', 'minecraft:fire_charge', 'minecraft:ender_pearl', 'minecraft:egg',
  'minecraft:iron_ingot', 'minecraft:gold_ingot', 'minecraft:diamond', 'minecraft:emerald', 'minecraft:compass',
  'minecraft:leather_helmet', 'minecraft:shears'];
const fuites = (n) => JEUX.filter((id) => has(n, id));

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
let NETHER = 0;
async function auNether (name) {
  const x = 5.5 + (NETHER++ % 11) * 2;
  rcon(`effect clear ${name}`, `gamemode survival ${name}`, `execute in minecraft:the_nether run tp ${name} ${x} 101 6.5 90 0`);
  await sleep(2000);
}
async function depart (bot, wait = 8000) {
  const t = bot.inbox.length;
  bot.chat('/minijeux');
  const ok = await waitFor(() => dim(bot.username) === 'leqg:minijeux', wait, 250);
  if (!ok) console.log(`   (départ de ${bot.username} raté : ${bot.inbox.slice(t).join(' | ')})`);
  await sleep(500);
  return ok;
}
const SURVIE = /^minecraft:(overworld|the_nether)$/;
async function retour (bot) {
  bot.chat('/survie');
  const ok = await waitFor(() => SURVIE.test(dim(bot.username) || ''), 8000, 200);
  await sleep(800);
  return ok;
}
function stopServer () { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }); }
async function waitDead (ms = 90000) {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  const end = Date.now() + ms;
  while (Date.now() < end) {
    if (![pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0)) return true;
    await sleep(250);
  }
  return false;
}
function start (jar = JAR) {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, jar, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non redémarré'); }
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

async function preparer (names, riches = []) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) {
    if (riches.includes(n)) await auNether(n); else await settle(n, 300);
  }
  for (const n of riches) rcon(`mjtest remplir ${n}`);
  for (const n of names) if (!riches.includes(n)) rcon(`give ${n} minecraft:oak_log 9`, `give ${n} minecraft:bread 3`);
  await sleep(1500);
  const avant = {};
  for (const n of names) {
    UUIDS[n] = uuidOf(n);
    avant[n] = { etat: etat(n, `${n}-avant`), nbt: nbt(n, `${n}-avant`), infos: infos(n), dim: dim(n) };
  }
  for (const n of names) avant[n].adv = await progres(UUIDS[n]);
  return { bots, avant };
}
/** Tout ce qu'on vérifie sur un joueur revenu en survie (attendu : statistiques ou clés NBT qui peuvent changer). */
async function comparerSurvie (n, avant, label, marge = 1200, margeNbt = 600, attendu = { etat: [], nbt: [] }) {
  check(dim(n) === avant.dim, `${label} ${n} : dans son monde de survie (${avant.dim})`, String(dim(n)));
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge })
    .filter((l) => !attendu.etat.some((k) => l.startsWith(k + ' ')));
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), attendu.nbt, margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT complète de survie identique`, d2.join(' | '));
  const f = fuites(n);
  check(f.length === 0, `${label} ${n} : aucun objet des jeux en survie`, f.join(', '));
  const i = infos(n);
  check(i === avant.infos, `${label} ${n} : heure, barres de boss, vol, tableau, météo, bordure, sol, perles, curseur comme avant`, `${avant.infos} → ${i}`);
  const adv = await progres(UUIDS[n]);
  const g = progresGagnes(avant.adv, adv);
  check(g.length === 0, `${label} ${n} : progrès et recettes identiques (advancements)`, g.join(' | '));
  check(pendingDe([n]).length === 0, `${label} ${n} : plus aucun coffre en cours`);
  check(!new RegExp(`GravesX.*\\b${n}\\b|\\b${n}\\b.*[Gg]rave`).test(logText()), `${label} ${n} : aucune tombe`); // (nom sensible à la casse : « CaC » n'est pas « Cache »)
}
// une déconnexion compte dans les statistiques (normal) ; et un joueur tout neuf a XpSeed = 0 en mémoire jusqu'à sa première
// relecture du disque, où Minecraft lui tire une graine d'enchantement (vérifié sans mini-jeux : connexion, déconnexion)
const RECO = { etat: ['LEAVE_GAME', 'enchantSeed'], nbt: ['XpSeed'] };

const SOL = 64;
// Rouge au sud, Bleue au nord (deux bases) ; r = 44 (QG, Camping) ou 68 (Festival) ; lit : pied (0, 65, ±r), tête ±(r+1)
const base = (r) => ({
  Rouge: { sp: [0.5, r - 4.5], forge: [-4.5, r + 1.5], pied: r, tete: r + 1, devant: r - 1.5 },
  Bleue: { sp: [0.5, -r + 5.5], forge: [5.5, -r - 0.5], pied: -r, tete: -r - 1, devant: -r + 2.5 }
});
async function lancer (bots, graine, carte = '') {
  for (const b of bots) { b.chat('/qg rejoindre bedwars'); await sleep(600); }
  await sleep(800);
  rcon(`leqg minijeux lancer bedwars ${graine} ${carte}`.trim());
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 20000, 400);
  return dim(names[0]);
}
const enJeu = (names, ms = 20000) => waitFor(() => names.every((n) => has(n, 'minecraft:wooden_sword')), ms, 400);
async function tenir (bot, nom) {
  const it = bot.inventory.items().find((i) => i.name === nom);
  if (it) { try { await bot.equip(it, 'hand'); } catch (e) { /* */ } }
  await sleep(250);
  return !!it;
}
async function poserSur (bot, x, y, z, face = new Vec3(0, 1, 0)) {
  const ref = bot.blockAt(new Vec3(x, y, z));
  if (!ref) return false;
  try { await bot.placeBlock(ref, face); } catch (e) { /* vérifié par RCON */ }
  await sleep(450);
  return true;
}
async function creuser (bot, x, y, z) {
  const b = bot.blockAt(new Vec3(x, y, z));
  if (!b) return;
  try { await bot.dig(b, true); } catch (e) { /* vérifié par RCON */ }
  await sleep(700);
}
function bedwarsYml (f) {
  const t = fs.readFileSync(f, 'utf8');
  const a = t.indexOf('\n  bedwars:');
  const b = t.indexOf('\n  buildbattle:', a);
  return { t, a, b };
}
/** Change des clés de la section BedWars de minijeux.yml (texte brut). */
function reglerBedWars (f, cles) {
  const { t, a, b } = bedwarsYml(f);
  let s = t.slice(a, b);
  for (const [k, v] of Object.entries(cles)) s = s.replace(new RegExp(`(\\n    ${k}: ).*`), `$1${v}`);
  fs.writeFileSync(f, t.slice(0, a) + s + t.slice(b));
}
const YML = () => path.join(DIR, 'plugins/LEQG/minijeux.yml');

const S = {};

// ════════════════════════════════════════════════════════════
//  X1 : le lit à découvert
// ════════════════════════════════════════════════════════════
S.X1 = async () => {
  const names = ['LitR', 'LitB'];
  const { bots, avant } = await preparer(names, ['LitR']);
  const [r, b] = bots;
  for (const x of bots) await depart(x);
  const arena = await lancer(bots, 4101, 'qg');
  check(await enJeu(names), 'X1 en jeu (Le QG)');
  const B = base(44);
  const zp = B.Rouge.pied; const zt = B.Rouge.tete;
  // son équipe ne casse pas son lit (les deux moitiés)
  rcon(`execute in ${arena} run tp LitR 0.5 ${SOL + 1} ${B.Rouge.devant} 0 30`);
  await sleep(1200);
  const ta = r.actionBars.length;
  await creuser(r, 0, SOL + 1, zp);
  rcon(`execute in ${arena} run tp LitR 0.5 ${SOL + 1} ${zt + 1.5} 180 30`);
  await sleep(1000);
  await creuser(r, 0, SOL + 1, zt);
  check(block(arena, 0, SOL + 1, zp, 'minecraft:red_bed') && block(arena, 0, SOL + 1, zt, 'minecraft:red_bed'),
    'X1 son équipe ne casse pas son lit (pied puis tête)', r.actionBars.slice(ta).join(' | '));
  check(r.actionBars.slice(ta).some((m) => /propre lit/.test(m)), 'X1 « Tu ne peux pas casser ton propre lit ! »', r.actionBars.slice(ta).join(' | '));
  // on l'entoure de laine : six blocs au sol autour, deux dessus (clic droit sur le lit)
  rcon('give LitR minecraft:red_wool 32');
  rcon(`execute in ${arena} run tp LitR 2.5 ${SOL + 1} ${zp + 0.5} 90 40`);
  await sleep(1200);
  await tenir(r, 'red_wool');
  const cotes = [[1, zp], [1, zt], [-1, zp], [-1, zt], [0, zp - 1], [0, zt + 1]];
  for (const [x, z] of cotes) await poserSur(r, x, SOL, z);
  await tenir(r, 'red_wool');
  await poserSur(r, 0, SOL + 1, zp);
  await poserSur(r, 0, SOL + 1, zt);
  const autour = [...cotes.map(([x, z]) => [x, SOL + 1, z]), [0, SOL + 2, zp], [0, SOL + 2, zt]];
  const poses = autour.filter(([x, y, z]) => block(arena, x, y, z, 'minecraft:red_wool'));
  check(poses.length === 8, 'X1 le lit entouré : six laines autour et deux dessus', `${poses.length}/8 : ${poses.map((p) => p.join(',')).join(' ')}`);
  // la TNT de l'ennemi : la laine saute, pas le lit
  rcon('give LitB minecraft:tnt 1');
  rcon(`execute in ${arena} run tp LitB 0.5 ${SOL + 1} ${zp - 3.5} 0 60`, `execute in ${arena} run tp LitR -6.5 ${SOL + 1} ${zp - 6.5} 0 0`);
  await sleep(1200);
  await tenir(b, 'tnt');
  const tt = b.inbox.length;
  await poserSur(b, 0, SOL, zp - 2);
  rcon(`execute in ${arena} run tp LitB 8.5 ${SOL + 1} ${zp - 8.5} 0 0`);
  await sleep(4000);
  const restants = autour.filter(([x, y, z]) => block(arena, x, y, z, 'minecraft:red_wool'));
  check(restants.length < 8, 'X1 la TNT souffle de la laine posée autour du lit', `${restants.length}/8 restent`);
  check(block(arena, 0, SOL + 1, zp, 'minecraft:red_bed') && block(arena, 0, SOL + 1, zt, 'minecraft:red_bed'), 'X1 la TNT ne casse pas le lit');
  check(!said(b, /Le lit de l'équipe Rouge/, tt), 'X1 aucun « lit détruit » annoncé par la TNT');
  // on recouvre le dessus, et l'ennemi essaie de casser le lit « à travers » la laine (client trafiqué)
  rcon(`execute in ${arena} run tp LitR 2.5 ${SOL + 1} ${zp + 0.5} 90 40`);
  await sleep(1200);
  await tenir(r, 'red_wool');
  for (const [x, z] of cotes) if (!block(arena, x, SOL + 1, z, 'minecraft:red_wool')) await poserSur(r, x, SOL, z);
  for (const z of [zp, zt]) if (!block(arena, 0, SOL + 2, z, 'minecraft:red_wool')) { await tenir(r, 'red_wool'); await poserSur(r, 0, SOL + 1, z); }
  const couvert = autour.filter(([x, y, z]) => block(arena, x, y, z, 'minecraft:red_wool')).length;
  check(couvert === 8, 'X1 lit de nouveau couvert', `${couvert}/8`);
  rcon(`execute in ${arena} run tp LitR -6.5 ${SOL + 1} ${zp - 6.5} 0 0`);
  rcon(`execute in ${arena} run tp LitB 0.5 ${SOL + 1} ${zp - 2.5} 0 50`);
  await sleep(1200);
  const tc = b.inbox.length;
  const tab = b.actionBars.length;
  await creuser(b, 0, SOL + 1, zp);
  const travers = !block(arena, 0, SOL + 1, zp, 'minecraft:red_bed');
  check(!travers, 'X1 un lit couvert ne se casse pas à travers la laine (sans la creuser d\'abord)', travers ? `cassé : ${b.inbox.slice(tc).join(' | ')}` : '');
  await sleep(500);
  check(b.actionBars.slice(tab).some((m) => /entièrement couvert : casse d'abord un bloc autour/.test(m)),
    'X1 « Ce lit est entièrement couvert : casse d\'abord un bloc autour. »', b.actionBars.slice(tab).join(' | '));
  check(!said(b, /Le lit de l'équipe Rouge/, tc), 'X1 rien d\'annoncé pour un lit couvert');
  if (!travers) {
    // l'ennemi creuse la laine posée par les joueurs, puis casse le lit
    await creuser(b, 0, SOL + 1, zp - 1);
    check(block(arena, 0, SOL + 1, zp - 1, 'minecraft:air'), 'X1 l\'ennemi creuse la laine posée devant le lit');
    rcon(`execute in ${arena} run tp LitB 0.5 ${SOL + 1} ${zp - 1.5} 0 40`);
    await sleep(1000);
    await creuser(b, 0, SOL + 1, zp);
  }
  check(block(arena, 0, SOL + 1, zp, 'minecraft:air') && block(arena, 0, SOL + 1, zt, 'minecraft:air'), 'X1 l\'ennemi casse le lit (les deux moitiés)');
  await sleep(1500);
  const annonces = b.inbox.slice(tc).filter((m) => /Le lit de l'équipe Rouge a été détruit par LitB !/.test(m)).length;
  check(annonces === 1, 'X1 « Le lit de l\'équipe Rouge a été détruit par LitB ! » annoncé une fois', `${annonces} : ${b.inbox.slice(tc).join(' | ')}`);
  // le sol sous le lit ne se casse pas (bloc de la carte)
  await creuser(b, 0, SOL, zp);
  check(!block(arena, 0, SOL, zp, 'minecraft:air'), 'X1 le sol sous le lit (la carte) ne se casse pas');
  // élimination finale de LitR, victoire de la Bleue
  const tf = b.inbox.length;
  rcon(`execute in ${arena} run tp LitR 0.5 30 0.5`);
  check(await saidSoon(b, /ÉLIMINATION FINALE/, tf, 6000), 'X1 élimination finale (lit cassé)', b.inbox.slice(tf).join(' | '));
  check(await saidSoon(b, /L'équipe Bleue gagne !/, tf, 6000), 'X1 « L\'équipe Bleue gagne ! »');
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 15000, 500);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'X1 arène supprimée', arenaDirs().join(', '));
  for (const x of bots) await retour(x);
  for (const n of names) await comparerSurvie(n, avant[n], 'X1', 3000, 3000);
  for (const x of bots) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  X2 : la grande carte à 12 bots
// ════════════════════════════════════════════════════════════
S.X2 = async () => {
  const N = Number(process.env.X2_BOTS || 12);
  const names = Array.from({ length: N }, (_, i) => `Gc${i + 1}`);
  const { bots, avant } = await preparer(names, ['Gc1', 'Gc7']);
  const mem0 = memoire();
  const mondes0 = mondes();
  for (const x of bots) { x.chat('/minijeux'); await sleep(600); }
  await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), `X2 ${N} bots au salon`);
  await sleep(5500); // (le départ demande de ne pas bouger 5 s)
  const avantLog = logText().length;
  const t0 = bots[0].inbox.length;
  for (const x of bots) { x.chat('/qg rejoindre bedwars'); await sleep(400); }
  await sleep(800);
  rcon('leqg minijeux lancer bedwars 1212');
  await waitFor(() => names.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 45000, 500);
  const arena = dim(names[0]);
  check(names.every((n) => dim(n) === arena), `X2 les ${N} bots dans la même arène`, names.filter((n) => dim(n) !== arena).join(', '));
  const ligne = (logText().slice(avantLog).match(/Partie bedwars_\d+ lancée[^\n]*/) || [''])[0];
  const ms = ligne.match(/dessinée en arrière-plan en (\d+) ms, arène créée en (\d+) ms/);
  console.log(`   ${ligne.slice(-120)}`);
  check(ms && Number(ms[1]) < 3000 && Number(ms[2]) < 3000, 'X2 grande carte dessinée en arrière-plan (< 3 s), arène créée (< 3 s)', ms ? `${ms[1]} ms + ${ms[2]} ms` : ligne);
  check(await enJeu(names, 30000), `X2 les ${N} en jeu`);
  const tdeb = Date.now();
  const mCarte = bots[0].inbox.slice(t0).join(' ').match(/carte Le Festival \((\d+) bases\)/);
  check(mCarte, 'X2 Le Festival choisi tout seul (12 joueurs ≥ 7)', bots[0].inbox.slice(t0).filter((m) => /carte/.test(m)).join(' | '));
  await sleep(3000);
  const mem1 = memoire();
  const tps1 = rcon('tps').trim().split('\n').pop();
  const mspt1 = rcon('mspt').trim().split('\n').pop();
  console.log(`   départ : ${tps1} ; ${mspt1} ; tas ${mem0} → ${mem1} Mo`);
  const m5 = mspt1.match(/([\d.]+)\/([\d.]+)\/([\d.]+), ([\d.]+)\/([\d.]+)\/([\d.]+)/);
  check(m5 && Number(m5[4]) < 25, 'X2 au départ : moins de 25 ms par tick (moyenne 10 s)', mspt1);
  // les générateurs, 75 s après le départ (diamants toutes les 30 s, émeraudes toutes les 60 s)
  while (Date.now() - tdeb < 75000) await sleep(1000);
  const obj = objets('Gc1');
  const dia = tas(obj, 'diamond'); const eme = tas(obj, 'emerald'); const fer = tas(obj, 'iron_ingot'); const or = tas(obj, 'gold_ingot');
  console.log(`   objets au sol après 75 s : ${dia.length} tas de diamants (${dia.map((t) => t.n).join(',')}), ${eme.length} d'émeraudes (${eme.map((t) => t.n).join(',')}), ${fer.length} de fer, ${or.length} d'or`);
  const nb = mCarte ? Number(mCarte[1]) : 8;
  check(dia.length >= nb && dia.every((t) => t.n >= 1 && t.n <= 3), `X2 diamants : au moins ${nb} générateurs, 2 diamants chacun en 75 s (pas de générateur en double)`, dia.map((t) => `${t.n}@${t.x},${t.z}`).join(' '));
  check(eme.length >= 1 && eme.every((t) => t.n === 1), 'X2 émeraudes : une par générateur en 75 s (pas de générateur en double)', eme.map((t) => `${t.n}@${t.x},${t.z}`).join(' '));
  check(fer.length >= 1 && fer.every((t) => t.n <= 48) && or.every((t) => t.n <= 12), 'X2 forges : plafonds (48 fer, 12 or) respectés', fer.map((t) => t.n).join(',') + ' / ' + or.map((t) => t.n).join(','));
  const dehors = obj.filter((o) => o.y < SOL - 2 || Math.hypot(o.x, o.z) > 100);
  check(dehors.length === 0, 'X2 aucun objet tombé dans le vide ou hors de l\'arène', dehors.map((o) => `${o.type}@${o.x},${o.y},${o.z}`).join(' '));
  const surIle = obj.filter((o) => !block(arena, Math.floor(o.x), Math.floor(o.y - 0.1), Math.floor(o.z), 'minecraft:air'));
  check(surIle.length === obj.length, 'X2 chaque objet posé sur un bloc (pas en l\'air)', `${surIle.length}/${obj.length}`);
  const tps2 = rcon('tps').trim().split('\n').pop();
  const mspt2 = rcon('mspt').trim().split('\n').pop();
  const mem2 = memoire();
  console.log(`   après 75 s : ${tps2} ; ${mspt2} ; tas ${mem2} Mo`);
  const tpsm = tps2.match(/: ([\d.*]+)/);
  check(tpsm && Number(tpsm[1].replace('*', '')) >= 18, 'X2 TPS de la dernière minute ≥ 18', tps2);
  // fin : tout le monde rentre en survie
  const lits = arena;
  for (const x of bots) await retour(x);
  await waitFor(() => arenaDirs().length === 0, 20000, 500);
  check(arenaDirs().length === 0, 'X2 arène supprimée du disque', arenaDirs().join(', '));
  await sleep(2000);
  const mondes1 = mondes();
  check(!/partie_bedwars/.test(mondes1), 'X2 arène déchargée (plus dans les mondes chargés)', mondes1);
  console.log(`   mondes avant : ${mondes0}\n   mondes après : ${mondes1}`);
  // aucun bloc de la carte ailleurs : les lits et la scène n'existent ni au salon ni en survie
  const ailleurs = ['leqg:minijeux', 'minecraft:overworld'].filter((w) => block(w, 0, SOL + 1, 68, 'minecraft:red_bed') || block(w, 0, SOL, 0, 'minecraft:emerald_block'));
  check(ailleurs.length === 0, 'X2 aucun bloc de la carte au salon ni dans la survie', ailleurs.join(', '));
  const mem3 = memoire();
  console.log(`   tas après la partie : ${mem3} Mo (avant ${mem0}, pendant ${mem1}/${mem2})`);
  check(mem3 >= 0 && mem3 - mem0 < 200, 'X2 tas Java revenu près de son niveau d\'avant (< 200 Mo de plus)', `${mem0} → ${mem3} Mo`);
  void lits;
  check(names.every((n) => SURVIE.test(dim(n) || '')), `X2 les ${N} en survie`);
  for (const n of names) await comparerSurvie(n, avant[n], 'X2', 4000, 4000);
  for (const x of bots) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  X3 : changement de carte, deux parties en même temps
// ════════════════════════════════════════════════════════════
S.X3 = async () => {
  const names = ['CaA', 'CaB', 'CaC', 'CaD'];
  const { bots, avant } = await preparer(names, ['CaA']);
  const [a, b, c, d] = bots;
  for (const x of bots) await depart(x);
  await sleep(5500);
  const ar1 = await lancer([a, b], 303, 'camping');
  const t1 = a.inbox.length;
  check(await enJeu(['CaA', 'CaB']), 'X3 paire 1 en jeu');
  const ar2 = await lancer([c, d], 304, 'grande');
  check(await enJeu(['CaC', 'CaD']), 'X3 paire 2 en jeu');
  check(ar1 && ar2 && ar1 !== ar2, 'X3 deux arènes différentes en même temps', `${ar1} / ${ar2}`);
  check(said(a, /carte Le Camping \(2 bases\)/) && said(c, /carte Le Festival \(2 bases\)/), 'X3 Camping pour la paire 1, Festival pour la paire 2',
    [...a.inbox.filter((m) => /carte/.test(m)), '/', ...c.inbox.filter((m) => /carte/.test(m))].join(' | '));
  check(!said(a, /Le Festival/, t1) && !said(c, /Le Camping/), 'X3 chaque paire ne voit que les annonces de sa partie');
  const B44 = base(44); const B68 = base(68);
  check(block(ar1, 0, SOL + 1, B44.Rouge.pied, 'minecraft:red_bed') && block(ar2, 0, SOL + 1, B68.Rouge.pied, 'minecraft:red_bed'), 'X3 les lits rouges à leur place sur chaque carte');
  // une laine dans la cour du Camping
  rcon('give CaA minecraft:red_wool 4');
  rcon(`execute in ${ar1} run tp CaA 3.5 ${SOL + 1} 37.5 180 30`);
  await sleep(1200);
  await tenir(a, 'red_wool');
  await poserSur(a, 3, SOL, 36);
  check(block(ar1, 3, SOL + 1, 36, 'minecraft:red_wool'), 'X3 laine posée dans la cour du Camping');
  // les deux parties finissent : Bleue dans le vide (lit cassé par l'admin, à la main)
  for (const [ar, rn, bn, rb] of [[ar1, a, 'CaB', 44], [ar2, c, 'CaD', 68]]) {
    rcon(`execute in ${ar} run setblock 0 ${SOL + 1} ${-rb} minecraft:air`, `execute in ${ar} run setblock 0 ${SOL + 1} ${-rb - 1} minecraft:air`);
    await sleep(300);
    const tf = rn.inbox.length;
    rcon(`execute in ${ar} run tp ${bn} 0.5 30 0.5`);
    await sleep(2500);
    // (le lit retiré à la main n'est pas « détruit » pour le jeu : il réapparaît ; c'est la règle — on le vérifie)
    const reap = await waitFor(() => mode(bn) === 0, 9000, 300);
    console.log(`   (${bn} : lit retiré par une commande, réapparu : ${reap})`);
    rcon(`execute in ${ar} run tp ${rn.username} 0.5 30 0.5`, `execute in ${ar} run tp ${bn} 0.5 30 0.5`);
    void tf;
  }
  // abandons : les « Bleus » rentrent en survie, les « Rouges » gagnent
  await retour(b); await retour(d);
  await waitFor(() => ['CaA', 'CaC'].every((n) => dim(n) === 'leqg:minijeux'), 20000, 500);
  check(['CaA', 'CaC'].every((n) => dim(n) === 'leqg:minijeux'), 'X3 les deux parties finies : retour au salon');
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'X3 les deux arènes supprimées', arenaDirs().join(', '));
  // la même paire, une autre carte
  await depart(b);
  await sleep(5500);
  const ar3 = await lancer([a, b], 303, 'qg');
  check(await enJeu(['CaA', 'CaB']), 'X3 nouvelle partie (Le QG) en jeu');
  check(ar3 && ar3 !== ar1, 'X3 nouvelle arène', `${ar1} → ${ar3}`);
  check(said(a, /carte Le QG \(2 bases\)/), 'X3 « carte Le QG (2 bases) »');
  check(!block(ar3, 3, SOL + 1, 36, 'minecraft:red_wool'), 'X3 la laine de la partie d\'avant n\'est pas là');
  await retour(b);
  await waitFor(() => dim('CaA') === 'leqg:minijeux', 20000, 500);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  // la carte imposée dans minijeux.yml (carte: grande), puis reload
  const f = YML();
  const y0 = fs.readFileSync(f, 'utf8');
  try {
    reglerBedWars(f, { carte: 'grande' });
    rcon('leqg reload');
    await depart(b);
    await sleep(5500);
    const t4 = a.inbox.length;
    const ar4 = await lancer([a, b], 305);
    check(await enJeu(['CaA', 'CaB']), 'X3 partie avec carte: grande en jeu');
    check(said(a, /carte Le Festival \(2 bases\)/, t4), 'X3 carte: grande dans minijeux.yml → Le Festival', a.inbox.slice(t4).filter((m) => /carte/.test(m)).join(' | '));
    void ar4;
    await retour(b);
    await waitFor(() => dim('CaA') === 'leqg:minijeux', 20000, 500);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
  } finally {
    fs.writeFileSync(f, y0);
    rcon('leqg reload');
  }
  // l'admin lance avec une file vide
  const vide = rcon('leqg minijeux lancer bedwars 9 grande');
  await sleep(4000);
  const restes = arenaDirs();
  console.log(`   (lancer avec une file vide : ${vide.trim().split('\n').join(' / ')} ; arènes : ${restes.join(', ')})`);
  check(/Personne n'attend dans la file de BedWars : rien à lancer/.test(vide), 'X3 lancer avec une file vide : refusé avec un message', vide.trim());
  check(restes.length === 0 && !/dessin/.test(vide), 'X3 lancer avec une file vide : aucune arène créée', restes.join(', '));
  await waitFor(() => arenaDirs().length === 0, 20000, 500);
  check(arenaDirs().length === 0, 'X3 lancer avec une file vide : pas d\'arène qui reste', arenaDirs().join(', '));
  check(!/partie_bedwars/.test(mondes()), 'X3 aucune arène chargée pour rien', mondes());
  await retour(a); await retour(c);
  for (const n of names) await comparerSurvie(n, avant[n], 'X3', 6000, 6000);
  for (const x of bots) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  X4 : déconnexions
// ════════════════════════════════════════════════════════════
S.X4 = async () => {
  const names = ['DeA', 'DeB', 'DeC'];
  let { bots, avant } = await preparer(names, ['DeA']);
  let [a, b, c] = bots;
  // a) DeA expulsé pendant le dessin de la grande carte
  for (const x of [a, b]) await depart(x);
  await sleep(5500);
  for (const x of [a, b]) { x.chat('/qg rejoindre bedwars'); await sleep(600); }
  await sleep(800);
  const avantLog = logText().length;
  const tb = b.inbox.length;
  rcon('leqg minijeux lancer bedwars 31 grande', 'kick DeA Banc');
  await waitFor(() => /^leqg:partie_bedwars_/.test(dim('DeB') || ''), 15000, 300);
  const log = logText().slice(avantLog);
  const iKick = log.search(/DeA lost connection|DeA left the game/); const iLance = log.search(/Partie bedwars_\d+ lancée/);
  console.log(`   (ordre : expulsion à ${iKick}, partie lancée à ${iLance} : ${(log.match(/Partie bedwars_\d+ lancée[^\n]*/) || [''])[0].slice(-100)})`);
  check(iKick >= 0 && iLance > iKick, 'X4 DeA expulsé avant la création de l\'arène (pendant le dessin)');
  check(/^leqg:partie_bedwars_/.test(dim('DeB') || ''), 'X4 DeB entre dans l\'arène');
  const fin = await waitFor(() => said(b, /entraînement|gagne|éliminée|partie annulée/, tb), 12000, 300);
  check(fin, 'X4 DeB n\'attend pas une équipe fantôme : partie annulée, entraînement ou victoire annoncés', b.inbox.slice(tb).join(' | '));
  a = await join('DeA');
  await sleep(2500);
  await comparerSurvie('DeA', avant.DeA, 'X4-dessin', 3000, 3000, RECO);
  await retour(b);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'X4 arène de la partie à un joueur supprimée', arenaDirs().join(', '));
  // b) trois équipes ; DeA ramasse du fer et se déconnecte en pleine partie, revient
  for (const x of [a, b, c]) await depart(x);
  await sleep(5500);
  const ar = await lancer([a, b, c], 32, 'qg');
  check(await enJeu(names), 'X4 trois joueurs en jeu (QG, 3 bases)');
  const tc = c.inbox.length;
  const p = pos('DeA');
  rcon(`execute in ${ar} run summon item ${p.x} ${p.y} ${p.z} {Item:{id:"minecraft:iron_ingot",count:5}}`);
  await waitFor(() => count('DeA', 'minecraft:iron_ingot') >= 5, 4000, 200);
  check(count('DeA', 'minecraft:iron_ingot') >= 5, 'X4 DeA a du fer');
  await quit(a);
  check(await saidSoon(c, /DeA/, tc, 5000), 'X4 la déconnexion de DeA est annoncée', c.inbox.slice(tc).join(' | '));
  await sleep(4000);
  check(/^leqg:partie_bedwars_/.test(dim('DeB') || '') && /^leqg:partie_bedwars_/.test(dim('DeC') || ''), 'X4 la partie continue pour DeB et DeC');
  a = await join('DeA');
  await sleep(2500);
  await comparerSurvie('DeA', avant.DeA, 'X4-partie', 4000, 4000, RECO);
  // il retourne aux mini-jeux : il ne rentre pas dans la partie
  await depart(a);
  await sleep(1500);
  check(dim('DeA') === 'leqg:minijeux', 'X4 DeA revenu aux mini-jeux : au salon, pas dans sa partie', dim('DeA'));
  const ta2 = a.inbox.length;
  a.chat('/qg rejoindre bedwars');
  await sleep(1500);
  console.log(`   (DeA rejoint la file pendant la partie : ${a.inbox.slice(ta2).join(' | ')})`);
  a.chat('/qg rejoindre bedwars'); // (re-clic : quitte la file)
  await sleep(800);
  // DeB se déconnecte à son tour : il reste DeC, qui gagne
  const tv = c.inbox.length;
  await quit(b);
  check(await saidSoon(c, /L'équipe \S+ gagne !/, tv, 8000), 'X4 le dernier présent gagne', c.inbox.slice(tv).join(' | '));
  await waitFor(() => dim('DeC') === 'leqg:minijeux', 15000, 500);
  b = await join('DeB');
  await sleep(2500);
  await comparerSurvie('DeB', avant.DeB, 'X4-partie', 4000, 4000, RECO);
  await retour(a); await retour(c);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'X4 arène supprimée', arenaDirs().join(', '));
  for (const n of ['DeA', 'DeC']) await comparerSurvie(n, avant[n], 'X4-fin', 6000, 6000, n === 'DeA' ? RECO : { etat: [], nbt: [] });
  for (const x of [a, b, c]) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  X5 : leqg reload pendant une partie
// ════════════════════════════════════════════════════════════
S.X5 = async () => {
  const names = ['ReA', 'ReB'];
  const { bots, avant } = await preparer(names, ['ReA']);
  const [a, b] = bots;
  const f = YML();
  const y0 = fs.readFileSync(f, 'utf8');
  try {
    for (const x of bots) await depart(x);
    await sleep(5500);
    const ar = await lancer(bots, 51, 'qg');
    check(await enJeu(names), 'X5 en jeu');
    const B = base(44);
    // réglages changés en pleine partie, puis reload
    reglerBedWars(f, { 'reapparition-secondes': 1, 'joueurs-max': 2, carte: 'camping', 'lits-detruits-apres-minutes': 1 });
    const r1 = rcon('leqg reload');
    console.log(`   (reload : ${r1.trim().split('\n').slice(-2).join(' / ')})`);
    await sleep(1000);
    check(/^leqg:partie_bedwars_/.test(dim('ReA') || '') && has('ReA', 'minecraft:wooden_sword'), 'X5 après reload : toujours en jeu');
    // la forge donne toujours
    rcon(`execute in ${ar} run kill @e[type=item]`, 'clear ReA minecraft:iron_ingot', `execute in ${ar} run tp ReA ${B.Rouge.forge[0]} ${SOL + 1} ${B.Rouge.forge[1]} 0 0`);
    await sleep(5000);
    check(count('ReA', 'minecraft:iron_ingot') >= 2, 'X5 après reload : la forge donne toujours du fer', `${count('ReA', 'minecraft:iron_ingot')}`);
    // réapparition (lit debout)
    const tr = Date.now();
    rcon(`execute in ${ar} run tp ReB 0.5 30 0.5`);
    await waitFor(() => mode('ReB') === 3, 6000, 200);
    await waitFor(() => mode('ReB') === 0, 10000, 200);
    const delai = (Date.now() - tr) / 1000;
    console.log(`   (réapparition de ReB en ${delai.toFixed(1)} s après le reload ; réglage avant : 5 s, après : 1 s)`);
    check(mode('ReB') === 0, 'X5 après reload : réapparition sur sa base', `${delai} s`);
    // un fichier illisible, puis reload
    fs.writeFileSync(f, y0 + '\n  : : [\n');
    const r2 = rcon('leqg reload');
    console.log(`   (reload d'un fichier illisible : ${r2.trim().split('\n').slice(-2).join(' / ')})`);
    check(/mais un fichier a un problème/.test(r2) && /minijeux\.yml : erreur de syntaxe YAML/.test(r2)
      && !/^\s*Configuration rechargée\.\s*$/m.test(r2), 'X5 reload d\'un fichier illisible : l\'admin voit l\'erreur tout de suite', r2.trim());
    await sleep(1000);
    check(/^leqg:partie_bedwars_/.test(dim('ReB') || ''), 'X5 fichier illisible + reload : la partie continue');
    fs.writeFileSync(f, y0);
    rcon('leqg reload');
    // le lit et la victoire
    rcon(`execute in ${ar} run tp ReA 0.5 ${SOL + 1} ${B.Bleue.devant} 180 30`);
    await sleep(1500);
    const tl = b.inbox.length;
    await creuser(a, 0, SOL + 1, B.Bleue.pied);
    check(await saidSoon(b, /Le lit de l'équipe Bleue a été détruit par ReA !/, tl), 'X5 après reload : le lit se casse', b.inbox.slice(tl).join(' | '));
    rcon(`execute in ${ar} run tp ReB 0.5 30 0.5`);
    check(await saidSoon(a, /L'équipe Rouge gagne !/, tl, 8000), 'X5 après reload : victoire', a.inbox.slice(tl).join(' | '));
    await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 15000, 500);
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(arenaDirs().length === 0, 'X5 arène supprimée', arenaDirs().join(', '));
    // reload pendant le dessin de la grande carte
    for (const x of bots) { x.chat('/qg rejoindre bedwars'); await sleep(600); }
    await sleep(800);
    const avantLog = logText().length;
    rcon('leqg minijeux lancer bedwars 52 grande', 'leqg reload');
    const ok = await waitFor(() => names.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 15000, 300);
    check(ok, 'X5 reload pendant le dessin : la partie se lance quand même', logText().slice(avantLog).split('\n').filter((l) => /minijeux|bedwars/i.test(l)).join(' | ').slice(0, 400));
    if (ok) {
      check(await enJeu(names), 'X5 reload pendant le dessin : en jeu');
      await retour(b);
      await waitFor(() => dim('ReA') === 'leqg:minijeux', 15000, 500);
    } else {
      const sb = a.inbox.slice(-6).join(' | ');
      console.log(`   (ReA : ${sb})`);
      a.chat('/qg rejoindre bedwars');
      await sleep(1200);
      check(!said(a, /Ta partie se prépare/, a.inbox.length - 3), 'X5 après un dessin perdu, on peut rejoindre une file', a.inbox.slice(-3).join(' | '));
    }
    await waitFor(() => arenaDirs().length === 0, 15000, 500);
    check(!/(SEVERE|Exception)/.test(logText().slice(avantLog)), 'X5 aucune erreur dans la console', (logText().slice(avantLog).match(/.*(SEVERE|Exception).*/) || [''])[0]);
  } finally {
    fs.writeFileSync(f, y0);
    rcon('leqg reload');
  }
  for (const x of bots) await retour(x);
  for (const n of names) await comparerSurvie(n, avant[n], 'X5', 6000, 6000);
  for (const x of bots) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  X6 : arrêt du serveur en pleine partie, redémarrage
// ════════════════════════════════════════════════════════════
S.X6 = async () => {
  const names = ['StA', 'StB'];
  let { bots, avant } = await preparer(names, ['StA']);
  const [a, b] = bots;
  for (const x of bots) await depart(x);
  await sleep(5500);
  const ar = await lancer(bots, 61, 'grande');
  check(await enJeu(names), 'X6 en jeu (Le Festival)');
  rcon('give StA minecraft:red_wool 8', 'give StA minecraft:ender_pearl 2', 'give StB minecraft:tnt 2', 'give StA minecraft:diamond 3');
  rcon(`execute in ${ar} run tp StA 3.5 ${SOL + 1} 61.5 180 30`);
  await sleep(1200);
  await tenir(a, 'red_wool');
  await poserSur(a, 3, SOL, 60);
  rcon('mjtest perle StA');
  await sleep(200);
  const avantLog = logText().length;
  rcon('stop');
  check(await waitDead(90000), 'X6 serveur arrêté (stop en pleine partie)');
  const logStop = logText().slice(avantLog);
  check(!/SEVERE|Exception/.test(logStop), 'X6 arrêt sans erreur', (logStop.match(/.*(SEVERE|Exception).*/) || [''])[0]);
  bots.forEach((x) => { try { x.quit(); } catch (e) { /* */ } });
  await sleep(1500);
  start();
  const logStart = logText();
  check(arenaDirs().length === 0, 'X6 au redémarrage, l\'arène restée est supprimée', arenaDirs().join(', '));
  check(/Partie bedwars_\d+ terminée/.test(logStop) || /ancienne arène supprimée|anciennes arènes supprimées/.test(logStart), 'X6 l\'arène est fermée à l\'arrêt (ou supprimée au redémarrage), et la console le dit');
  bots = [];
  for (const n of names) bots.push(await join(n));
  await sleep(3000);
  for (const n of names) await comparerSurvie(n, avant[n], 'X6', 12000, 12000, RECO);
  for (const x of bots) await quit(x);
};

// ════════════════════════════════════════════════════════════
//  MAJ : 2.4.0 → 2.4.1 avec un minijeux.yml modifié par l'admin
// ════════════════════════════════════════════════════════════
S.MAJ = async () => {
  const v = rcon('version LEQG');
  check(/2\.4\.0/.test(v), 'MAJ le serveur tourne en 2.4.0', v.trim().split('\n').pop());
  const { bots, avant } = await preparer(['Ancien'], ['Ancien']);
  await quit(bots[0]);
  stopServer();
  const f = YML();
  // l'admin a changé le BedWars (8 joueurs au plus) et ajouté une note
  reglerBedWars(f, { 'joueurs-max': 8 });
  fs.appendFileSync(f, '\n# note de l\'admin : 8 joueurs au BedWars\n');
  const admin = fs.readFileSync(f);
  const modele = path.join(DIR, 'plugins/LEQG/modeles/minijeux.yml');
  const avantLog = 0;
  start(JAR);
  await sleep(3000);
  const log = logText().slice(avantLog);
  const lignes = log.split('\n').filter((l) => /minijeux\.yml|LEQG 2\.4\.1 prêt|\[minijeux\]/.test(l));
  console.log('   ─── lignes de la console au premier démarrage en 2.4.1 ───');
  for (const l of lignes) console.log('   ' + l);
  check(/LEQG 2\.4\.1 prêt/.test(log), 'MAJ console : « LEQG 2.4.1 prêt »');
  check(Buffer.compare(admin, fs.readFileSync(f)) === 0, 'MAJ minijeux.yml modifié par l\'admin : jamais remplacé (octet pour octet)');
  check(fs.existsSync(modele) && /grande-carte-a-partir-de/.test(fs.readFileSync(modele, 'utf8')), 'MAJ le modèle 2.4.1 est posé à côté (modeles/minijeux.yml)');
  check(lignes.some((l) => /minijeux\.yml/.test(l) && /modifi/.test(l)), 'MAJ la console prévient : minijeux.yml modifié, nouvelle version à côté', lignes.filter((l) => /minijeux\.yml/.test(l)).join(' | '));
  const diag = rcon('leqg diag');
  const dl = diag.split('\n').filter((l) => /minijeux/i.test(l));
  console.log('   ─── leqg diag (lignes minijeux) ───\n   ' + dl.join('\n   '));
  check(dl.some((l) => /modifi|nouvelle version|modèle/.test(l)), 'MAJ leqg diag parle de minijeux.yml', dl.join(' | '));
  // des parties de BedWars avec l'ancien fichier (sans carte, vote, grande-carte-a-partir-de)
  const names = ['Ancien', 'Nouveau'];
  const a = await join('Ancien');
  const n = await join('Nouveau');
  await settle('Nouveau', 300);
  UUIDS.Nouveau = uuidOf('Nouveau');
  await sleep(1500);
  await comparerSurvie('Ancien', avant.Ancien, 'MAJ-connexion', 200000, 200000, { etat: ['LEAVE_GAME'], nbt: [] });
  const apres = { ...avant.Ancien, etat: etat('Ancien', 'MAJ-base'), nbt: nbt('Ancien', 'MAJ-base'), infos: infos('Ancien'), adv: await progres(UUIDS.Ancien) };
  for (const x of [a, n]) await depart(x);
  await sleep(5500);
  const t0 = a.inbox.length;
  await lancer([a, n], 71);
  check(await enJeu(names), 'MAJ BedWars avec l\'ancien fichier : en jeu');
  const carte = a.inbox.slice(t0).filter((m) => /carte/.test(m)).join(' | ');
  check(/carte Le (QG|Camping) \(2 bases\)/.test(carte), 'MAJ carte automatique (QG ou Camping à 2)', carte);
  await retour(n);
  await waitFor(() => dim('Ancien') === 'leqg:minijeux', 15000, 500);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  await depart(n);
  await sleep(5500);
  const t1 = a.inbox.length;
  await lancer([a, n], 72, 'grande');
  check(await enJeu(names), 'MAJ grande carte imposée avec l\'ancien fichier : en jeu');
  check(said(a, /carte Le Festival \(2 bases\)/, t1), 'MAJ « carte Le Festival (2 bases) »', a.inbox.slice(t1).filter((m) => /carte/.test(m)).join(' | '));
  await retour(n);
  await waitFor(() => dim('Ancien') === 'leqg:minijeux', 15000, 500);
  await retour(a);
  await waitFor(() => arenaDirs().length === 0, 15000, 500);
  check(arenaDirs().length === 0, 'MAJ arènes supprimées');
  check(Buffer.compare(admin, fs.readFileSync(f)) === 0, 'MAJ minijeux.yml toujours intact après les parties et les reloads');
  await comparerSurvie('Ancien', apres, 'MAJ-jeux', 200000, 200000);
  for (const x of [a, n]) await quit(x);
};

process.on('unhandledRejection', (e) => console.log('   (promesse rejetée : ' + (e && e.message) + ')'));

(async () => {
  rcon('time set day', 'weather clear', 'difficulty normal', 'gamerule spawn_monsters false', 'gamerule advance_time false',
    'execute in minecraft:overworld run kill @e[type=!minecraft:player,type=!minecraft:item]',
    'execute in minecraft:overworld run forceload add 296 296 324 324', 'execute in minecraft:the_nether run forceload add 0 0 31 15');
  await sleep(3000);
  rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
    'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air',
    'execute in minecraft:the_nether run fill 3 99 3 29 106 9 minecraft:glass hollow',
    'execute in minecraft:the_nether run fill 4 100 4 28 100 8 minecraft:obsidian',
    'execute in minecraft:the_nether run kill @e[type=!minecraft:player,x=16,y=100,z=6,distance=..40]');
  const list = WANT.includes('tout') ? Object.keys(S).filter((k) => k !== 'MAJ') : WANT;
  for (const k of list) {
    console.log(`\n═════ ${k} ═════`);
    try { await S[k](); } catch (e) { check(false, `${k} : exception`, e.stack); }
  }
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
