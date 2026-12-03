// Banc du Loup-Garou en rond (2.6.0, mini-jeu « loupgarou », docs/dev/LOUP-GAROU.md « Le Loup-Garou tranquille ») :
// de vraies parties jouées par des bots mineflayer, uniquement par les menus (clic droit sur le livre, clic sur une
// tête ou un bouton), pilotées par la ligne d'action de chacun (« Choisissez votre victime », « Vote : qui
// élimine-t-on ? »…).
//   R1 6 bots, mode voté dans le menu (Normal) : arène (feu de camp, places sur les souches, tournées vers le feu,
//      aventure, livre en main), vote du mode, rôles en privé, places bloquées, la nuit : ceux qui dorment sont
//      aveuglés et ne lisent pas la meute, leur chat ne part pas, /msg refusé ; Maire élu ; débat (chat du village
//      lu de tous) ; le village vote contre le loup : « Le village gagne ! », rôles révélés, retour au salon, arène
//      supprimée, stats (mj.loupgarou.*), survie identique (relevé et copie NBT)
//   R2 6 bots, mode simple (minijeux.yml) : le village se trompe, « Les loups gagnent ! » ; un mort est spectateur,
//      son chat ne va qu'aux morts, il lit le village ; pas de Maire ; survie identique
//   R3 6 bots, mode normal : un joueur se déconnecte en pleine partie (il revient en survie avec ses affaires), un
//      autre rentre par /survie ; la partie continue sans eux jusqu'au bout ; survie identique pour tous
//   R4 7 bots, vocal (faux clients Simple Voice Chat) : la nuit, un loup est entendu de l'autre loup et de personne
//      d'autre, celui qui dort n'est entendu de personne ; le jour, tout le monde s'entend ; un mort n'est entendu que
//      des morts ; arrêt par l'admin, retour au salon
//   R5 (contre-vérification sceptique) 6 bots + un op resté en survie : /msg @a de l'op refusé (sélecteur), aucun rôle
//      dans les stats pendant la partie (même après l'écriture des compteurs), kill -9 en pleine nuit : tout le monde
//      revient en survie avec ses affaires, pas aveuglé, arène supprimée, et toujours aucun rôle compté
//   (R1 vérifie aussi que le chat de la meute n'entre dans logs/latest.log qu'à la fin de la partie)
// Variable LGR_JAR : le LEQG.jar à relancer après le kill -9 de R5.
// Usage : node lg-rond-banc.js <port> <rcon> <dossier-serveur> <dossier-de-travail (tone.opus)> <R1 R2 … | tout>
// Le serveur doit tourner (--prod) avec MiniJeuxTest.jar dans plugins/ (tools/dev/bot/minijeux-test/build.sh).
const fs = require('fs');
const path = require('path');
const { execFileSync, spawnSync } = require('child_process');

const PORT = process.argv[2] || '25681';
const RCONP = process.argv[3] || '25781';
const DIR = process.argv[4];
const WORK = process.argv[5];
const WANT = process.argv.slice(6);
process.env.PORT = PORT;
process.env.RCON = RCONP;
const L = require('./bot-lib');
const { SvcClient } = require('./svc-client');
const { sleep, waitFor } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR, 'banc-lg-rond');
fs.mkdirSync(OUT, { recursive: true });

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const dim = (n) => { const m = rcon(`data get entity ${n} Dimension`).match(/"([a-z0-9_:]+)"/); return m ? m[1] : null; };
const mode = (n) => { const m = rcon(`data get entity ${n} playerGameType`).match(/: (\d+)$/m); return m ? Number(m[1]) : -1; };
const pos = (n) => L.serverPos(n);
const effets = (n) => rcon(`data get entity ${n} active_effects`);
const aveugle = (n) => /minecraft:blindness/.test(effets(n));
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
function etatDiff (a, b, { margin = 400, pos: tol = 0.001, ignore = [] } = {}) {
  const out = [];
  const r = rcon(`mjtest comparer ${b.__joueur} ${a.__tag} ${b.__tag}`);
  if (!/objets identiques/.test(r)) out.push(r.trim().split('\n').pop());
  for (const k of Object.keys(a)) {
    if (k === 'inventaire' || k === 'ender' || k.startsWith('__') || ignore.includes(k)) continue;
    if (k === 'statistiques') {
      for (const s of Object.keys(a.statistiques)) {
        if (ignore.includes(s)) continue;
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
const said = (bot, re, since = 0) => bot.inbox.slice(since).some((m) => re.test(m));
const block = (world, x, y, z, id) => /Test passed/.test(rcon(`execute in ${world} if block ${x} ${y} ${z} ${id}`));
const arenaDirs = () => { const d = path.join(DIR, 'world/dimensions/leqg'); return fs.existsSync(d) ? fs.readdirSync(d).filter((x) => x.startsWith('partie_loupgarou')) : []; };
const uuidOf = (name) => { const m = rcon(`data get entity ${name} UUID`).match(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/); if (!m) return null; const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const s = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`; };
const SOL = 100;
const journal = () => { try { return fs.readFileSync(path.join(DIR, 'logs/latest.log'), 'utf8'); } catch (e) { return ''; } };
function kill9 () {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  for (const k of kids) spawnSync('kill', ['-9', k]);
  spawnSync('kill', ['-9', pid]);
  for (let i = 0; i < 100; i++) {
    if (![pid, ...kids].some((x) => spawnSync('kill', ['-0', x]).status === 0)) return;
    spawnSync('sleep', ['0.2']);
  }
}
function demarrer () {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, process.env.LGR_JAR, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non redémarré'); }
}

// ── connexion, survie, départ ──

async function join (name) {
  const bot = L.createBot(name);
  bot.ab = { t: 0, m: '' };
  bot._client.on('action_bar', () => { bot.ab = { t: Date.now(), m: bot.actionBars[bot.actionBars.length - 1] || '' }; });
  bot.on('messagestr', (m, p) => { if (p === 'game_info') bot.ab = { t: Date.now(), m }; });
  bot.fenetres = [];
  bot.on('windowOpen', (w) => { bot.fenetres.push({ t: Date.now(), titre: titre(w) }); });
  await L.waitSpawn(bot, 60000);
  await sleep(1500);
  return bot;
}
/** Le titre d'une fenêtre, en texte (mineflayer le donne en texte ou en composant JSON). */
const titre = (w) => w ? (typeof w.title === 'string' ? w.title : JSON.stringify(w.title)) : '';
async function quit (bot) { try { bot.quit(); } catch (e) { /* déjà parti */ } await sleep(1200); }
const SPOT = {};
async function settle (name, ms = 300) {
  if (SPOT[name] === undefined) SPOT[name] = Object.keys(SPOT).length;
  const i = SPOT[name];
  const x = 301.5 + (i % 8) * 2; const z = 321.5 + Math.floor(i / 8) * 2;
  rcon(`effect clear ${name}`, `gamemode survival ${name}`,
    `execute in minecraft:overworld positioned ${x} 0 ${z} positioned over motion_blocking_no_leaves run tp ${name} ~ ~ ~ 0 0`);
  await sleep(ms);
}
async function preparer (names) {
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n);
  await sleep(4000); // le temps de toucher le sol (le départ aux mini-jeux demande d'être posé)
  for (const n of names) rcon(`give ${n} minecraft:oak_log 7`, `give ${n} minecraft:bread 2`, `give ${n} minecraft:iron_pickaxe 1`,
    `effect give ${n} minecraft:saturation 1 20 true`); // faim et saturation pleines (en paisible, elles remontent seules)
  await sleep(2500);
  for (const n of names) rcon(`effect clear ${n}`);
  await sleep(500);
  const avant = {};
  for (const n of names) avant[n] = { etat: etat(n, `${n}-avant`), nbt: nbt(n, `${n}-avant`) };
  return { bots, avant };
}
function comparerSurvie (n, avant, label, marge = 2400, margeNbt = 1200, ign = { etat: [], nbt: [] }) {
  const d1 = etatDiff(avant.etat, etat(n, `${n}-${label}`), { margin: marge, ignore: ign.etat });
  check(d1.length === 0, `${label} ${n} : relevé de survie identique`, d1.join(' | '));
  const d2 = nbtDiff(avant.nbt, nbt(n, `${n}-${label}`), ign.nbt, margeNbt);
  check(d2.length === 0, `${label} ${n} : copie NBT de survie identique`, d2.join(' | '));
  check(!has(n, 'minecraft:book'), `${label} ${n} : pas de livre du jeu en survie`);
  check(!aveugle(n), `${label} ${n} : pas aveuglé en survie`);
}
async function depart (bot) {
  bot.chat('/minijeux');
  const ok = await waitFor(() => dim(bot.username) === 'leqg:minijeux', 8000, 250);
  await sleep(500);
  return ok;
}
async function retour (bot) {
  bot.chat('/survie');
  const ok = await waitFor(() => dim(bot.username) === 'minecraft:overworld', 8000, 250);
  await sleep(800);
  return ok;
}
async function lancer (bots, graine) {
  for (const b of bots) { b.chat('/qg rejoindre loupgarou'); await sleep(500); }
  await sleep(800);
  rcon(`leqg minijeux lancer loupgarou ${graine}`);
  const names = bots.map((b) => b.username);
  await waitFor(() => names.every((n) => /^leqg:partie_loupgarou_/.test(dim(n) || '')), 30000, 500);
  return dim(names[0]);
}
function reglerMode (m) {
  const f = path.join(DIR, 'plugins/LEQG/minijeux.yml');
  let t = fs.readFileSync(f, 'utf8');
  t = t.replace(/^( {4}mode: ).*$/m, `$1${m}`);
  // des temps courts pour le banc (les bots agissent tout de suite ; les minuteurs restent dans leurs limites)
  t = t.replace(/^( {4}debat-secondes: ).*$/m, '$130').replace(/^( {4}role-secondes: ).*$/m, '$110')
    .replace(/^( {4}vote-secondes: ).*$/m, '$120').replace(/^( {4}election-secondes: ).*$/m, '$120')
    .replace(/^( {4}decision-secondes: ).*$/m, '$110').replace(/^( {4}vote-du-mode-secondes: ).*$/m, '$115');
  fs.writeFileSync(f, t);
  rcon('leqg reload');
}

// ── le jeu vu des bots ──

/** Le rôle reçu en privé (« Tu es la Voyante. »). */
const role = (bot) => { for (const m of bot.inbox) { const r = m.match(/Tu es (l[ae] |l'|un |une )?([^.]+)\. /); if (r && !/file|mini-jeux|survie|QG/.test(r[2])) return r[2].trim(); } return null; };
const estLoup = (bot) => /^Loup-Garou$/.test(role(bot) || '');

/** La place (0 à n-1) d'un joueur d'après sa position autour du feu (centre 0.5, 0.5 ; place 0 au nord). */
function place (name, n) {
  const p = pos(name);
  if (!p) return -1;
  const a = Math.atan2(p.z - 0.5, p.x - 0.5);
  return ((Math.round((a + Math.PI / 2) * n / (2 * Math.PI)) % n) + n) % n;
}

/** La catégorie de la ligne d'action d'un bot (lue il y a moins de 1,6 s). */
function categorie (bot) {
  if (Date.now() - bot.ab.t > 1600) return null;
  const m = bot.ab.m;
  if (/mode de jeu|Tu as voté :/.test(m)) return 'MODE';
  if (/Choisissez votre victime/.test(m)) return 'LOUPS';
  if (/qui sonder/.test(m)) return 'VOYANTE';
  if (/qui protéger/.test(m)) return 'SALVATEUR';
  if (/Tes potions/.test(m)) return 'SORCIERE';
  if (/Ta décision/.test(m)) return 'DECISION';
  if (/qui votera demain/.test(m)) return 'BOUC';
  if (/Élis le Maire/.test(m)) return 'ELECTION';
  if (/Débattez|prêt à voter/.test(m)) return 'DEBAT';
  if (/qui élimine-t-on/.test(m)) return 'VOTE';
  if (/amoureux/.test(m)) return 'CUPIDON';
  if (/espionner/.test(m)) return 'PF';
  if (/Tu dors/.test(m)) return 'DORT';
  return null;
}

/** Ouvre le menu (déjà ouvert par le meneur, ou par un clic droit sur le livre) et clique une case. */
async function cliquer (bot, slot) {
  if (!bot.currentWindow || !/Loup-Garou/.test(titre(bot.currentWindow))) {
    try { bot.setQuickBarSlot(4); } catch (e) { /* rien */ }
    const open = new Promise((resolve) => { bot.once('windowOpen', resolve); setTimeout(resolve, 3000); });
    bot.activateItem();
    await open;
    try { bot.deactivateItem(); } catch (e) { /* rien */ }
  }
  if (!bot.currentWindow) { console.log(`   (${bot.username} : pas de menu)`); return false; }
  try { await bot.clickWindow(slot, 0, 0); } catch (e) { /* le cadre annule toujours le clic : normal */ }
  await sleep(500);
  return true;
}

/**
 * Pilote les bots pendant la partie : chacun agit une fois par étape, d'après sa ligne d'action. {@code strat} donne
 * la case à cliquer (ou null) : strat(bot, categorie, ctx).
 */
function pilote (bots, n, strat) {
  const ctx = { stop: false, vivants: new Set(bots.map((b) => b.username)), places: {}, actions: [] };
  for (const b of bots) ctx.places[b.username] = place(b.username, n);
  ctx.siege = (name) => ctx.places[name];
  (async () => {
    let tour = 0;
    while (!ctx.stop) {
      if (tour++ % 5 === 0) {
        for (const b of bots) if (ctx.vivants.has(b.username) && (mode(b.username) === 3 || !b.entity)) ctx.vivants.delete(b.username);
      }
      for (const b of bots) {
        if (ctx.stop || !ctx.vivants.has(b.username) || b.horsJeu) continue;
        const c = categorie(b);
        if (!c || c === 'DORT' || c === 'PF') { if (!c) b.derniere = null; continue; }
        if (c === b.derniere) continue;
        b.derniere = c;
        const slot = strat(b, c, ctx);
        ctx.actions.push(`${b.username}:${c}:${slot}`);
        if (slot !== null && slot !== undefined) await cliquer(b, slot);
        if (b.currentWindow) { try { bot_close(b); } catch (e) { /* rien */ } }
      }
      await sleep(350);
    }
  })();
  return ctx;
}
function bot_close (b) { b.closeWindow(b.currentWindow); }

/** Une stratégie : victime des loups et cible du village choisies par le banc ; le reste passe ou attend. */
function strategie (bots, { cible, victime, modeCase = 13 }) {
  const parNom = Object.fromEntries(bots.map((b) => [b.username, b]));
  return (b, c, ctx) => {
    const vivants = [...ctx.vivants].filter((x) => x !== b.username);
    switch (c) {
      case 'MODE': return modeCase;
      case 'LOUPS': { const v = victime(vivants.filter((x) => !estLoup(parNom[x])), ctx); return v ? ctx.siege(v) : null; }
      case 'VOYANTE': case 'SALVATEUR': return vivants.length ? ctx.siege(vivants[0]) : null;
      case 'SORCIERE': case 'DECISION': case 'BOUC': case 'DEBAT': return 22;
      case 'ELECTION': return ctx.siege([...ctx.vivants][0]);
      case 'VOTE': { const v = cible(b, vivants, ctx); return v ? ctx.siege(v) : 22; }
      default: return null;
    }
  };
}
const fin = (bots) => bots.some((b) => said(b, /(Le village gagne|Les loups gagnent|Les amoureux gagnent|maudit|Personne ne gagne)/));
const stats = (name) => {
  const id = uuidOf(name);
  const f = path.join(DIR, 'plugins/LEQG/stats/compteurs', `${id}.json`);
  return fs.existsSync(f) ? fs.readFileSync(f, 'utf8') : '';
};

const S = {};

S.R1 = async () => {
  reglerMode('vote');
  const names = ['Rond1', 'Rond2', 'Rond3', 'Rond4', 'Rond5', 'Rond6'];
  const { bots, avant } = await preparer(names);
  const partiesAvant = {};
  for (const n of names) { const m = stats(n).match(/"mj\.loupgarou\.parties":(\d+)/); partiesAvant[n] = m ? Number(m[1]) : 0; }
  for (const b of bots) check(await depart(b), `R1 ${b.username} aux mini-jeux`);
  const arena = await lancer(bots, 4242);
  check(/^leqg:partie_loupgarou_\d+$/.test(arena || ''), 'R1 arène du Loup-Garou créée', arena);
  await sleep(1500);
  // l'arène : le feu au centre, chacun debout sur sa souche, tourné vers le feu
  check(block(arena, 0, SOL + 1, 0, 'minecraft:campfire'), 'R1 le feu de camp au centre');
  const places = new Set();
  for (const n of names) {
    const p = pos(n);
    const d = p ? Math.hypot(p.x - 0.5, p.z - 0.5) : -1;
    places.add(place(n, 6));
    check(p && Math.abs(d - 4.5) < 1 && Math.abs(p.y - (SOL + 2)) < 0.6 && !block(arena, Math.floor(p.x), SOL + 1, Math.floor(p.z), 'minecraft:air'),
      `R1 ${n} assis à sa place, sur une souche`, `${p} d=${d.toFixed(2)}`);
    check(mode(n) === 2, `R1 ${n} en aventure`);
  }
  check(places.size === 6, 'R1 six places différentes', [...places].join(','));
  // le départ : le livre, le vote du mode (menu ouvert tout seul)
  check(await waitFor(() => names.every((n) => /Test passed/.test(rcon(`execute if items entity ${n} hotbar.4 minecraft:book`))), 20000, 500),
    'R1 le livre du menu dans la barre (case 5)');
  check(await waitFor(() => bots.every((b) => b.fenetres.some((f) => /Loup-Garou/.test(f.titre))), 8000, 300),
    'R1 le menu du vote du mode s\'ouvre tout seul', bots.map((b) => b.fenetres.length).join(','));
  // places bloquées : Rond1 essaie d'avancer
  const p0 = pos('Rond1');
  bots[0].setControlState('forward', true); bots[0].setControlState('jump', true);
  await sleep(1500);
  bots[0].clearControlStates();
  await sleep(500);
  const p1 = pos('Rond1');
  check(p0 && p1 && p0.distanceTo(p1) < 0.4, 'R1 impossible de quitter sa place', `${p0} → ${p1}`);

  let ctx = null;
  let loup = null;
  const strat = strategie(bots, {
    victime: (pas) => pas.find((x) => x !== 'Rond1') || pas[0],
    cible: (b, vivants) => estLoup(b) ? vivants.find((x) => !estLoup(bots.find((y) => y.username === x))) : vivants.find((x) => x === loup)
  });
  ctx = pilote(bots, 6, strat);
  check(await waitFor(() => bots.every((b) => role(b)), 40000, 500), 'R1 chacun reçoit son rôle en privé', bots.map((b) => `${b.username}=${role(b)}`).join(' '));
  check(said(bots[0], /mode Normal/), 'R1 le mode voté est Normal', bots[0].inbox.filter((m) => /mode/.test(m)).join(' | '));
  const loups = bots.filter(estLoup);
  check(loups.length === 1, 'R1 un seul loup à 6 en mode Normal', loups.map((b) => b.username).join(','));
  loup = loups[0] && loups[0].username;
  const dormeur = bots.find((b) => !estLoup(b) && role(b) !== 'Voyante' && b.username !== 'Rond1') || bots.find((b) => !estLoup(b));
  // la nuit : le tour des loups
  check(await waitFor(() => categorie(loups[0]) === 'LOUPS', 60000, 300), 'R1 la nuit, le loup doit choisir sa victime');
  check(aveugle(dormeur.username), `R1 ${dormeur.username} dort : aveuglé`);
  check(!aveugle(loup), 'R1 le loup a les yeux ouverts');
  const k0 = Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
  loups[0].chat('on mange qui ce soir');
  dormeur.chat('je fais semblant de dormir');
  await sleep(2000);
  check(said(loups[0], /\[Meute\].*on mange qui ce soir/, k0[loup]), 'R1 le loup lit son message de meute');
  check(bots.filter((b) => b !== loups[0]).every((b) => !said(b, /on mange qui ce soir/, k0[b.username])), 'R1 personne d\'autre ne lit la meute');
  check(bots.every((b) => !said(b, /je fais semblant de dormir/, k0[b.username])), 'R1 celui qui dort ne peut pas écrire');
  check(!/on mange qui ce soir/.test(journal()), 'R1 le chat de la meute n\'est pas dans le journal du serveur pendant la partie');
  const k1 = dormeur.inbox.length;
  dormeur.chat(`/msg ${loup} je sais que c'est toi`);
  await sleep(1200);
  check(said(dormeur, /Pas de \/msg pendant une partie de Loup-Garou/, k1) && !said(loups[0], /je sais que c'est toi/), 'R1 /msg refusé pendant la partie',
    dormeur.inbox.slice(k1).join(' | '));
  // le jour : élection, débat, chat du village
  check(await waitFor(() => said(bots[0], /est élu Maire/), 120000, 500), 'R1 un Maire est élu le premier jour');
  check(await waitFor(() => bots.some((b) => categorie(b) === 'DEBAT'), 60000, 300), 'R1 le débat commence');
  check(!aveugle(dormeur.username), 'R1 le jour, plus personne n\'est aveuglé');
  const parleur = bots.find((b) => ctx.vivants.has(b.username) && b !== loups[0]);
  const k2 = Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
  parleur.chat('moi je pense que c est lui');
  await sleep(1500);
  const lecteurs = bots.filter((b) => b !== parleur && said(b, /\[Village\].*moi je pense que c est lui/, k2[b.username]));
  check(lecteurs.length === 5, 'R1 le chat du village est lu de toute la table (morts compris)', lecteurs.map((b) => b.username).join(','));
  // la fin
  const fini = await waitFor(() => fin(bots), 240000, 500);
  ctx.stop = true;
  check(fini && said(bots[0], /Le village gagne/), 'R1 « Le village gagne ! »', bots[0].inbox.filter((m) => /gagne|maudit/.test(m)).join(' | '));
  check(said(bots[0], /Les rôles/) && said(bots[0], new RegExp(`${loup}.*Loup-Garou`)), 'R1 les rôles de tous sont révélés à la fin');
  check(await waitFor(() => /\[Meute\].*on mange qui ce soir/.test(journal()), 40000, 500), 'R1 à la fin, le chat de la meute entre dans le journal du serveur');
  check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 40000, 800), 'R1 tout le monde revient au salon');
  check(names.every((n) => !aveugle(n)), 'R1 plus personne n\'est aveuglé au salon');
  check(await waitFor(() => arenaDirs().length === 0, 20000, 800), 'R1 arène supprimée', arenaDirs().join(','));
  for (const b of bots) check(await retour(b), `R1 ${b.username} rentre en survie`);
  for (const n of names) comparerSurvie(n, avant[n], 'R1');
  rcon('leqg save');
  // les compteurs sont écrits chaque minute (et au départ d'un joueur), pas par leqg save : jusqu'à une minute d'attente
  const qui = names.find((n) => n !== loup);
  const parties = () => { const m = stats(qui).match(/"mj\.loupgarou\.parties":(\d+)/); return m ? Number(m[1]) : 0; };
  await waitFor(() => parties() > (partiesAvant[qui] || 0), 75000, 1000);
  const st = stats(qui);
  check(parties() === (partiesAvant[qui] || 0) + 1 && /mj\.loupgarou\.victoires/.test(st) && /mj\.loupgarou\.role\./.test(st),
    'R1 stats des mini-jeux (parties, victoires, rôle), à part de la survie', st.slice(0, 300));
  check(!/"lg\./.test(st), 'R1 aucune stat du Loup-Garou de survie (lg.*)');
  console.log(`   (actions : ${ctx.actions.length})`);
  for (const b of bots) await quit(b);
};

S.R2 = async () => {
  reglerMode('simple');
  const names = ['Simple1', 'Simple2', 'Simple3', 'Simple4', 'Simple5', 'Simple6'];
  const { bots, avant } = await preparer(names);
  for (const b of bots) await depart(b);
  const arena = await lancer(bots, 777);
  check(/^leqg:partie_loupgarou_/.test(arena || ''), 'R2 arène créée');
  const parNom = Object.fromEntries(bots.map((b) => [b.username, b]));
  // le village se trompe toujours ; le Chasseur ne tire pas (il passe)
  const ctx = pilote(bots, 6, strategie(bots, {
    victime: (pas) => pas[0],
    cible: (b, vivants) => vivants.find((x) => !estLoup(parNom[x]))
  }));
  check(await waitFor(() => bots.every((b) => role(b)), 60000, 500), 'R2 les rôles sont distribués', bots.map((b) => role(b)).join(','));
  check(said(bots[0], /mode Simple/), 'R2 mode Simple (minijeux.yml)');
  // le premier mort
  check(await waitFor(() => names.some((n) => mode(n) === 3), 120000, 700), 'R2 un premier mort, spectateur');
  const mort = bots.find((b) => mode(b.username) === 3);
  const k0 = Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
  mort.chat('coucou de l au-dela');
  await sleep(1500);
  check(said(mort, /\[Morts\].*coucou de l au-dela/, k0[mort.username]), 'R2 le mort lit son message (salon des morts)');
  check(bots.filter((b) => b !== mort && mode(b.username) !== 3).every((b) => !said(b, /coucou de l au-dela/, k0[b.username])), 'R2 les vivants ne lisent pas les morts');
  check(await waitFor(() => bots.some((b) => b !== mort && categorie(b) === 'DEBAT'), 90000, 300), 'R2 le débat');
  const vivant = bots.find((b) => b !== mort && mode(b.username) !== 3);
  const k1 = mort.inbox.length;
  vivant.chat('les morts nous entendent');
  await sleep(1500);
  check(said(mort, /\[Village\].*les morts nous entendent/, k1), 'R2 le mort lit le village');
  check(!said(bots[0], /est élu Maire/), 'R2 pas de Maire en mode Simple');
  const fini = await waitFor(() => fin(bots), 300000, 500);
  ctx.stop = true;
  check(fini && said(bots[0], /Les loups gagnent/), 'R2 « Les loups gagnent ! »', bots[0].inbox.filter((m) => /gagne|maudit/.test(m)).join(' | '));
  check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 40000, 800), 'R2 retour au salon');
  for (const b of bots) await retour(b);
  for (const n of names) comparerSurvie(n, avant[n], 'R2');
  for (const b of bots) await quit(b);
};

S.R3 = async () => {
  reglerMode('normal');
  const names = ['Parti1', 'Parti2', 'Parti3', 'Parti4', 'Parti5', 'Parti6'];
  const { bots, avant } = await preparer(names);
  for (const b of bots) await depart(b);
  const arena = await lancer(bots, 31);
  check(/^leqg:partie_loupgarou_/.test(arena || ''), 'R3 arène créée');
  const parNom = Object.fromEntries(bots.map((b) => [b.username, b]));
  let loup = null;
  const ctx = pilote(bots, 6, strategie(bots, {
    victime: (pas) => pas.find((x) => !['Parti1', 'Parti2'].includes(x)) || pas[0],
    cible: (b, vivants) => estLoup(b) ? vivants.find((x) => !estLoup(parNom[x])) : vivants.find((x) => x === loup)
  }));
  check(await waitFor(() => bots.every((b) => role(b)), 60000, 500), 'R3 les rôles sont distribués');
  loup = (bots.find(estLoup) || {}).username;
  // deux non-loups s'en vont : l'un se déconnecte, l'autre rentre en survie
  const [d, s] = bots.filter((b) => !estLoup(b)).slice(0, 2);
  d.horsJeu = true;
  await quit(d);
  await sleep(3000);
  check(bots.some((b) => b !== d && said(b, new RegExp(`${d.username}.*abandonne`), 0)), `R3 ${d.username} déconnecté : abandon annoncé`);
  const d2 = await join(d.username);
  await sleep(2000);
  check(dim(d.username) === 'minecraft:overworld' && mode(d.username) === 0, `R3 ${d.username} revient en survie à la reconnexion`, `${dim(d.username)} ${mode(d.username)}`);
  comparerSurvie(d.username, avant[d.username], 'R3-reco');
  s.horsJeu = true;
  check(await retour(s), `R3 ${s.username} rentre en survie par /survie en pleine partie`);
  comparerSurvie(s.username, avant[s.username], 'R3-survie');
  // la partie continue jusqu'au bout sans eux
  const restants = bots.filter((b) => b !== d && b !== s);
  const fini = await waitFor(() => fin(restants), 300000, 500);
  ctx.stop = true;
  check(fini, 'R3 la partie va jusqu\'au bout sans eux', restants[0].inbox.filter((m) => /gagne|maudit/.test(m)).join(' | '));
  check(await waitFor(() => restants.every((b) => dim(b.username) === 'leqg:minijeux'), 40000, 800), 'R3 retour au salon');
  for (const b of restants) await retour(b);
  for (const b of restants) comparerSurvie(b.username, avant[b.username], 'R3');
  check(dim(d.username) === 'minecraft:overworld' && dim(s.username) === 'minecraft:overworld', 'R3 les deux partis sont restés en survie');
  check(await waitFor(() => arenaDirs().length === 0, 20000, 800), 'R3 arène supprimée');
  for (const b of [...restants, s, d2]) await quit(b);
  void arena;
};

S.R4 = async () => {
  reglerMode('normal');
  const names = ['Voix1', 'Voix2', 'Voix3', 'Voix4', 'Voix5', 'Voix6', 'Voix7'];
  const bots = [];
  for (const n of names) bots.push(await join(n));
  for (const n of names) await settle(n);
  const FR = (() => { const b = fs.readFileSync(path.join(WORK, 'tone.opus')); const n = b.readInt32BE(0); const out = []; let o = 4; for (let i = 0; i < n; i++) { const len = b.readInt32BE(o); o += 4; out.push(b.subarray(o, o + len)); o += len; } return out; })();
  const svc = {};
  for (const b of bots) { svc[b.username] = new SvcClient(b); try { await svc[b.username].connect(); } catch (e) { console.log('vocal raté', b.username, e.message); } }
  let seq = 5000;
  const parler = async (n) => { for (let i = 0; i < 25; i++) { svc[n].sendMic(FR[i % FR.length], seq++); await sleep(20); } await sleep(700); };
  const marque = () => Object.fromEntries(names.map((k) => [k, svc[k].sounds.length]));
  const recu = (m, qui, de) => svc[qui].sounds.slice(m[qui]).filter((x) => x.sender === svc[de].uuid && x.data.length > 0).length;
  for (const b of bots) await depart(b);
  await lancer(bots, 99);
  const parNom = Object.fromEntries(bots.map((b) => [b.username, b]));
  let loups = [];
  const ctx = pilote(bots, 7, strategie(bots, {
    victime: (pas) => pas[pas.length - 1],
    cible: (b, vivants) => vivants.find((x) => !estLoup(parNom[x]) && x !== b.username)
  }));
  check(await waitFor(() => bots.every((b) => role(b)), 60000, 500), 'R4 rôles distribués');
  loups = bots.filter(estLoup).map((b) => b.username);
  check(loups.length === 2, 'R4 deux loups à 7', loups.join(','));
  check(await waitFor(() => categorie(parNom[loups[0]]) === 'LOUPS', 90000, 300), 'R4 le tour des loups');
  const dormeur = names.find((n) => !loups.includes(n) && aveugle(n));
  let m = marque();
  await parler(loups[0]);
  check(recu(m, loups[1], loups[0]) > 0, 'R4 la nuit, l\'autre loup entend le loup', String(recu(m, loups[1], loups[0])));
  const autres = names.filter((n) => !loups.includes(n));
  check(autres.every((n) => recu(m, n, loups[0]) === 0), 'R4 la nuit, personne d\'autre n\'entend le loup (même tout près)', autres.map((n) => recu(m, n, loups[0])).join(','));
  if (dormeur) {
    m = marque();
    await parler(dormeur);
    check(names.every((n) => recu(m, n, dormeur) === 0), `R4 ${dormeur} dort : personne ne l'entend`);
  } else check(false, 'R4 un dormeur aveuglé trouvé');
  check(await waitFor(() => bots.some((b) => categorie(b) === 'DEBAT' || categorie(b) === 'ELECTION'), 120000, 300), 'R4 le jour se lève');
  const vivants = names.filter((n) => mode(n) !== 3);
  const morts = names.filter((n) => mode(n) === 3);
  const p = vivants.find((n) => !loups.includes(n));
  m = marque();
  await parler(p);
  const entendu = names.filter((n) => n !== p && recu(m, n, p) > 0);
  check(entendu.length === 6, 'R4 le jour, toute la table entend (morts compris)', entendu.join(','));
  if (morts.length) {
    m = marque();
    await parler(morts[0]);
    check(vivants.every((n) => recu(m, n, morts[0]) === 0), `R4 le mort (${morts[0]}) n'est pas entendu des vivants`);
  } else check(false, 'R4 un mort après la première nuit');
  ctx.stop = true;
  rcon('leqg minijeux arreter tout');
  check(await waitFor(() => names.every((n) => dim(n) === 'leqg:minijeux'), 40000, 800), 'R4 arrêt par l\'admin : retour au salon');
  for (const k of names) svc[k].close();
  for (const b of bots) await retour(b);
  for (const b of bots) await quit(b);
};

S.R5 = async () => {
  reglerMode('normal');
  const names = ['Sc1', 'Sc2', 'Sc3', 'Sc4', 'Sc5', 'Sc6'];
  const { bots, avant } = await preparer(names);
  const espion = await join('Espion');
  await settle('Espion');
  rcon('op Espion');
  for (const b of bots) check(await depart(b), `R5 ${b.username} aux mini-jeux`);
  await lancer(bots, 5151);
  // le village vote blanc : la partie dure (les loups mangent un joueur par nuit)
  const ctx = pilote(bots, 6, strategie(bots, { victime: (pas) => pas[0], cible: () => null }));
  check(await waitFor(() => bots.every((b) => role(b)), 60000, 500), 'R5 rôles distribués');
  const t0 = Date.now();
  // un op resté en survie : /msg avec un sélecteur
  const ke = espion.inbox.length;
  const kb = Object.fromEntries(bots.map((b) => [b.username, b.inbox.length]));
  espion.chat('/msg @a coucou du selecteur');
  await sleep(1500);
  check(said(espion, /Pas de \/msg pendant une partie de Loup-Garou/, ke), 'R5 /msg @a refusé tant qu\'une partie tourne', espion.inbox.slice(ke).join(' | '));
  check(bots.every((b) => !said(b, /coucou du selecteur/, kb[b.username])), 'R5 personne à la table ne reçoit le /msg @a');
  // les compteurs sont écrits chaque minute : 70 s après la distribution, toujours aucun rôle
  await waitFor(() => Date.now() - t0 > 70000, 80000, 1000);
  check(!fin(bots), 'R5 la partie tourne toujours');
  const avecRole = names.filter((n) => /mj\.loupgarou\.role\./.test(stats(n)));
  check(avecRole.length === 0, 'R5 aucun rôle dans les stats pendant la partie', avecRole.join(','));
  // kill -9 en pleine nuit, un dormeur aveuglé
  const loupB = bots.find(estLoup);
  check(await waitFor(() => !ctx.vivants.has(loupB.username) || categorie(loupB) === 'LOUPS' || names.some((n) => aveugle(n)), 150000, 300), 'R5 la nuit tombe');
  const aveugles = names.filter((n) => aveugle(n));
  check(aveugles.length > 0, 'R5 quelqu\'un dort (aveuglé) au moment du kill -9', aveugles.join(','));
  ctx.stop = true;
  // le pire cas : le fichier du joueur sur le disque est celui de l'arène (livre, aveuglement), pas sa survie
  rcon('save-all flush');
  await sleep(3000);
  kill9();
  for (const b of [...bots, espion]) { try { b.end(); } catch (e) { /* déjà coupé */ } }
  await sleep(2000);
  demarrer();
  await sleep(3000);
  rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful');
  const revenus = [];
  for (const n of names) revenus.push(await join(n));
  await sleep(3000);
  for (const n of names) check(dim(n) === 'minecraft:overworld', `R5 ${n} après le kill -9 : en survie`, dim(n));
  // un joueur tout neuf a XpSeed = 0 en mémoire jusqu'à la relecture de son fichier (TESTING.md, pièges du banc) ; après
  // un kill -9, la déconnexion n'est pas comptée
  for (const n of names) comparerSurvie(n, avant[n], 'R5', 4000, 2000, { etat: ['LEAVE_GAME', 'enchantSeed'], nbt: ['XpSeed'] });
  check(await waitFor(() => arenaDirs().length === 0, 30000, 800), 'R5 arène supprimée après le kill -9', arenaDirs().join(','));
  rcon('leqg save');
  await sleep(2000);
  const apres = names.filter((n) => /mj\.loupgarou\.role\./.test(stats(n)));
  check(apres.length === 0, 'R5 une partie plantée ne compte aucun rôle', apres.join(','));
  const diag = rcon('leqg diag');
  check(!/orphelin|✘/.test(diag), 'R5 leqg diag : aucun coffre orphelin, aucune erreur', diag.split('\n').filter((l) => /⚠|✘/.test(l)).join(' | '));
  for (const b of revenus) await quit(b);
};

(async () => {
  rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful', 'gamerule spawn_monsters false',
    'execute in minecraft:overworld run forceload add 296 316 330 340');
  await sleep(3000);
  const list = WANT.includes('tout') ? Object.keys(S) : WANT;
  for (const k of list) {
    console.log(`\n── ${k} ──`);
    try { await S[k](); } catch (e) { check(false, `${k} sans erreur`, e.stack); }
    await sleep(2000);
  }
  process.exit(L.summary() ? 1 : 0);
})();
