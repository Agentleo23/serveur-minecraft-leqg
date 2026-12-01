// Banc des mini-jeux (fondation 2.2.0) : scénarios B1 à B12 de docs/dev/minijeux/architecture.md § 18.
//   B1 aller-retour complet (copie NBT et relevé indépendant identiques, coffre de l'Ender compris)
//   B2 chaque refus de départ (chute, élytres, monture, bateau, laisse, perle en l'air, feu, dégâts récents, lit,
//      bouger pendant la préparation, trident en l'air ou qui revient : à la demande, à la fin de la préparation et
//      par « leqg minijeux envoyer ») : message, rien de changé, aucun fichier, le trident revient
//   B3 tentatives de fuite aux mini-jeux (coffre de l'Ender par RCON et par le bloc, ramassage, /radio donner,
//      perle puis /survie, /tp et execute in d'un espace à l'autre, chat de proximité) : au retour, l'état est A
//   B4 mort « pour de faux » dans le vide d'une arène, et vraie mort par /kill au salon : aucune tombe, inventaire
//      gardé, réapparition aux mini-jeux, point de réapparition et morts de survie inchangés
//   B5 progrès et statistiques : actions aux mini-jeux, fichiers advancements/stats identiques après le retour
//   B6 déconnexion aux mini-jeux puis reconnexion : en survie au point de départ, état A ; et un joueur sans
//      boussole qui se déconnecte au salon : à la reconnexion, aucun progrès ni recette de survie gagné (Minecraft
//      lit l'inventaire du salon dès l'entrée dans le monde, avant que le coffre soit rendu)
//   B7 kill -9 aux mini-jeux avant toute sauvegarde (orphelin, état de la dernière sauvegarde, pas de doublon) et
//      après une sauvegarde (rendu)
//   B8 arrêt brutal (Runtime.halt) à CHAQUE étape du départ et du retour (MiniJeuxTest « halte »)
//   B9 /stop avec des joueurs aux mini-jeux : tous rentrés, plus aucun coffre en cours
//   B10 mode sécurité : un op avec un coffre en cours (rendu), un joueur (expulsé, coffre gardé, rendu après)
//   B11 coffre abîmé : seconde copie utilisée ; les deux abîmées : quarantaine, puis /leqg coffre … liberer|rendre
//   B12 6 joueurs partent et reviennent dans la même seconde pendant qu'un autre marche en survie ; 50 arènes
//      créées et supprimées : aucun monde ni dossier ne reste
//   Q1-Q4 (2.4.1, « maintenance ») : la maintenance tombe au salon (Q1), en pleine partie (Q2), pendant le compte à
//      rebours de leqg redemarrer (Q3), puis kill -9 pendant la maintenance et maintenance expirée serveur éteint
//      (Q4) : à chaque fois, NBT, relevé (inventaire, coffre de l'Ender, XP…) et progrès de survie identiques
//   R1-R4 (2.4.1, « choix ») : leqg maintenance 30m redemarrer (partie, salon, survie), leqg redemarrer … maintenance
//      (serveur allumé), commandes doublées + leqg reload + annulation + « rester », nouveau LEQG.jar posé à chaud puis
//      leqg maintenance … redemarrer (JAR_NOUVEAU = jar d'une autre version ; R4 laisse le serveur sur cette version)
// Usage : node minijeux-banc.js <port> <rcon> <dossier-serveur> <jar-LEQG> <B1 B2 … | tout | maintenance | choix>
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
/** check(condition, nom, détail) (l'ordre de social-lib ; bot-lib prend le nom d'abord). */
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR, 'banc-minijeux');
fs.mkdirSync(OUT, { recursive: true });

const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const COFFRES = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
const uuidOf = (name) => { const m = rcon(`data get entity ${name} UUID`).match(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/); if (!m) return null; const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const s = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`; };
const pending = () => fs.existsSync(COFFRES) ? fs.readdirSync(COFFRES).filter((f) => f.endsWith('.json')) : [];
const ls = (rel) => { const d = path.join(COFFRES, rel); return fs.existsSync(d) ? fs.readdirSync(d) : []; };
const dim = (n) => { const m = rcon(`data get entity ${n} Dimension`).match(/"([a-z0-9_:]+)"/); return m ? m[1] : null; };
const nbt = (n, tag) => { const f = path.join(OUT, `${tag}.json`); execFileSync('python3', [path.join(TOOLS, 'minijeux-nbt.py'), 'dump', '--port', RCONP, '--dir', DIR, n, f]); return f; };
const nbtDiff = (a, b, ignore = [], marge = 600) => {
  const r = spawnSync('python3', [path.join(TOOLS, 'minijeux-nbt.py'), 'diff', a, b, '--ignore-defaut', '--tolerance', '1e-6', '--marge', String(marge), '--ignore', ...ignore], { encoding: 'utf8' });
  return r.stdout.trim().split('\n').filter((l) => !/différence/.test(l));
};
const etat = (n, tag) => {
  rcon(`mjtest etat ${n} ${tag}`);
  const o = JSON.parse(fs.readFileSync(path.join(DIR, 'plugins/MiniJeuxTest', `${tag}.json`), 'utf8'));
  o.__tag = tag; o.__joueur = n;
  return o;
};
// les statistiques qui avancent à chaque tick : comparées avec une marge (le reste à l'identique)
const TICKING = ['PLAY_ONE_MINUTE', 'TOTAL_WORLD_TIME', 'TIME_SINCE_REST', 'TIME_SINCE_DEATH'];
function etatDiff (a, b, { margin = 400, pos = 0.001 } = {}) {
  const out = [];
  // les objets : comparés par le plugin de test (ItemStack.equals : l'ordre des composants ne compte pas)
  if (a.__tag && b.__tag) {
    const r = rcon(`mjtest comparer ${b.__joueur} ${a.__tag} ${b.__tag}`);
    if (!/objets identiques/.test(r)) out.push(r.trim().split('\n').pop());
  }
  for (const k of Object.keys(a)) {
    if (k === 'inventaire' || k === 'ender' || k.startsWith('__')) continue;
    if (k === 'statistiques') {
      for (const s of Object.keys(a.statistiques)) {
        const x = a.statistiques[s]; const y = b.statistiques[s];
        if (TICKING.includes(s)) { if (!(y >= x && y - x <= margin)) out.push(`${s} ${x} → ${y}`); } else if (x !== y) out.push(`${s} ${x} → ${y}`);
      }
    } else if (['x', 'y', 'z'].includes(k)) {
      if (Math.abs(a[k] - b[k]) > pos) out.push(`${k} ${a[k]} → ${b[k]}`);
    } else if (JSON.stringify(a[k]) !== JSON.stringify(b[k])) out.push(`${k} ${JSON.stringify(a[k]).slice(0, 120)} → ${JSON.stringify(b[k]).slice(0, 120)}`);
  }
  return out;
}
/** Le joueur a-t-il cet objet (n'importe quelle case) ? (« data get » abrège les longues réponses : on teste.) */
const hasItem = (n, id) => /Test passed/.test(rcon(`execute if data entity ${n} Inventory[{id:"${id}"}]`));
const said = (bot, re, since) => bot.inbox.slice(since).some((m) => re.test(m));
const logText = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');

async function join (name) {
  const bot = L.createBot(name);
  await L.waitSpawn(bot, 60000);
  await sleep(1500);
  return bot;
}
async function quit (bot) { try { bot.quit(); } catch (e) { /* déjà parti */ } await sleep(1200); }
/** Le bot est posé sur la dalle de pierre du banc (une place par pseudo), en survie, sans effets. */
const SPOT = {};
async function settle (name, ms = 1500) {
  if (SPOT[name] === undefined) SPOT[name] = Object.keys(SPOT).length;
  const i = SPOT[name];
  const x = 301.5 + (i % 8) * 2; const z = 301.5 + Math.floor(i / 8) * 2;
  rcon(`effect clear ${name}`, `gamemode survival ${name}`, `execute in minecraft:overworld run tp ${name} ${x} 121 ${z} 0 0`);
  await sleep(ms);
}
async function depart (bot, wait = 7000) {
  const t = bot.inbox.length;
  bot.chat('/minijeux');
  const ok = await waitFor(() => dim(bot.username) === 'leqg:minijeux', wait, 250);
  if (!ok) console.log(`   (départ de ${bot.username} raté : ${bot.inbox.slice(t).join(' | ')})`);
  return t;
}
async function retour (bot) {
  const t = bot.inbox.length;
  bot.chat('/survie');
  await waitFor(() => dim(bot.username) !== 'leqg:minijeux', 5000, 200);
  await sleep(800);
  return t;
}
function stopServer () { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }); }
/** kill -9 de la JVM du serveur (server.pid est celui de « timeout », qui l'a lancée : on tue d'abord ses enfants). */
function kill9 () {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  for (const k of kids) spawnSync('kill', ['-9', k]);
  spawnSync('kill', ['-9', pid]);
  for (let i = 0; i < 100; i++) {
    const alive = [pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0);
    if (!alive) return;
    spawnSync('sleep', ['0.2']);
  }
}
async function waitDead () {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  for (let i = 0; i < 300; i++) {
    if (![pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0)) return true;
    await sleep(200);
  }
  return false;
}
function start () {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, JAR, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non redémarré'); }
}
async function restart () { stopServer(); await waitDead(); start(); await sleep(1500); }

// ═══════════════════════════════════════════════════════════════════════
const S = {};

S.B1 = async () => {
  const a = await join('Aller');
  await settle('Aller');
  rcon('mjtest remplir Aller');
  await sleep(1500);
  const n0 = nbt('Aller', 'b1-avant'); const e0 = etat('Aller', 'b1-avant');
  const id = uuidOf('Aller');
  await depart(a);
  check(dim('Aller') === 'leqg:minijeux', 'B1 départ : au salon (leqg:minijeux)');
  check(hasItem('Aller', 'minecraft:compass') && hasItem('Aller', 'minecraft:red_bed') && !hasItem('Aller', 'minecraft:netherite_sword')
    && /: 2$/m.test(rcon('execute store result storage mjtest:n v int 1 run data get entity Aller Inventory', 'data get storage mjtest:n v')),
  'B1 au salon : la boussole et le lit, rien d\'autre');
  check(/: \[\]/.test(rcon('data get entity Aller EnderItems')), 'B1 au salon : coffre de l\'Ender vide');
  check(/: 0$/m.test(rcon('data get entity Aller XpLevel')), 'B1 au salon : expérience à zéro');
  check(/: 2$/m.test(rcon('data get entity Aller playerGameType')), 'B1 au salon : mode aventure');
  check(fs.existsSync(path.join(COFFRES, `${id}.json`)) && fs.existsSync(path.join(COFFRES, 'secours', `${id}.json`)),
    'B1 coffre en cours et sa seconde copie sur le disque');
  check(/minijeux_session/.test(rcon('data get entity Aller BukkitValues')), 'B1 marqueur de session dans les données du joueur');
  await sleep(30000); // assez longtemps pour que des statistiques non remises se voient (600 ticks)
  await retour(a);
  check(dim('Aller') === 'minecraft:overworld', 'B1 retour : en survie');
  const n1 = nbt('Aller', 'b1-apres'); const e1 = etat('Aller', 'b1-apres');
  const d = nbtDiff(n0, n1);
  check(d.length === 0, 'B1 copie NBT complète identique (toutes les clés, sauf les volatiles)', d.join(' | '));
  const de = etatDiff(e0, e1);
  check(de.length === 0, 'B1 relevé indépendant identique (inventaire, Ender, XP, vie, faim, effets, attributs, statistiques, point de réapparition…)', de.join(' | '));
  check(!fs.existsSync(path.join(COFFRES, `${id}.json`)) && ls(`archives/${id}`).length >= 1, 'B1 coffre archivé, plus rien en cours');
  check(!/minijeux_session/.test(rcon('data get entity Aller BukkitValues')), 'B1 marqueur retiré');
  check(!/différences après la remise/.test(logText()), 'B1 aucune différence signalée par le contrôle de LEQG');
  await quit(a);
};

S.B2 = async () => {
  const b = await join('Refus');
  await settle('Refus');
  const cases = [
    ['chute', null, /terre ferme/],
    ['planer', null, /Atterris d'abord|terre ferme/],
    ['monture', 'descendre', /Descends d'abord/],
    ['bateau', 'descendre', /Descends d'abord/],
    ['laisse', null, /en laisse/],
    ['perle', null, /perle de l'Ender/],
    ['lit', 'reveil', /lit/],
    ['degats', null, /prendre des dégâts/],
    ['feu', 'eteindre', /en feu/]
  ];
  for (const [what, undo, re] of cases) {
    await settle('Refus', 300);
    rcon(`mjtest ${what} Refus`);
    await sleep(150);
    const t = b.inbox.length;
    b.chat('/minijeux');
    await sleep(900);
    const ok = said(b, re, t) && dim('Refus') === 'minecraft:overworld' && pending().length === 0;
    check(ok, `B2 refus « ${what} » : message en français, rien de changé, aucun coffre`, b.inbox.slice(t).join(' | '));
    if (undo) rcon(`mjtest ${undo} Refus`);
    rcon('kill @e[type=minecraft:pig]', 'kill @e[type=minecraft:ender_pearl]', 'kill @e[type=minecraft:horse]', 'kill @e[type=minecraft:oak_boat]');
    rcon('execute as Refus at @s run fill ~ ~ ~ ~ ~1 ~ air replace minecraft:red_bed');
    rcon('effect give Refus minecraft:slow_falling 3 0 true');
    await sleep(what === 'degats' || what === 'feu' ? 11000 : 2500);
    rcon('effect clear Refus', 'mjtest eteindre Refus', 'time set day');
  }
  // bouger pendant la préparation : départ annulé
  await settle('Refus');
  const t = b.inbox.length;
  b.chat('/minijeux');
  await sleep(1200);
  b.setControlState('forward', true); await sleep(1200); b.clearControlStates();
  await sleep(5000);
  check(said(b, /Départ annulé : tu as bougé/, t) && dim('Refus') === 'minecraft:overworld' && pending().length === 0,
    'B2 bouger pendant la préparation annule le départ', b.inbox.slice(t).join(' | '));
  await tridentsB2(b);
  await quit(b);
};

/**
 * B2, les tridents : un trident lancé est hors de l'inventaire (donc hors du coffre). Avec Loyauté, il revient vers
 * son lanceur : parti aux mini-jeux, il filerait à travers le monde de survie vers les coordonnées du salon et
 * serait perdu. Sans Loyauté, il retomberait loin du joueur parti. Refus tant qu'il est en l'air ou en chemin, à la
 * demande, à la fin des 5 secondes de préparation et pour « leqg minijeux envoyer ».
 */
async function tridentsB2 (b) {
  const n = b.username;
  const tridents = () => { const o = rcon(`clear ${n} minecraft:trident 0`); const m = o.match(/Found (\d+)/); return m ? Number(m[1]) : 0; };
  const enVol = () => /Test passed/.test(rcon('execute in minecraft:overworld if entity @e[type=minecraft:trident,nbt=!{inGround:1b}]'));
  const aucun = () => /Test failed/.test(rcon('execute in minecraft:overworld if entity @e[type=minecraft:trident]'));
  const lancer = async () => {
    b.setQuickBarSlot(0);
    await b.look(0, Math.PI / 2, true); // tout droit vers le haut : il retombe sur la dalle
    await sleep(200);
    b.activateItem();
    await sleep(1000);
    b.deactivateItem();
    await sleep(150);
  };
  const remettre = async () => {
    if (dim(n) === 'leqg:minijeux') await retour(b); // la version d'avant la réparation le laisse partir
    rcon('execute in minecraft:overworld run kill @e[type=minecraft:trident]');
    await settle(n, 300);
    rcon(`effect give ${n} minecraft:resistance 120 4 true`); // le trident qui retombe sur lui ne le blesse pas
  };
  const loyal = `give ${n} minecraft:trident[minecraft:enchantments={"minecraft:loyalty":3},minecraft:custom_name="Fourche de Léo"] 1`;
  await settle(n, 500);
  rcon(`clear ${n}`, loyal, `effect give ${n} minecraft:resistance 120 4 true`);
  await sleep(800);
  check(tridents() === 1, 'B2 trident : « Fourche de Léo » (Loyauté III) dans l\'inventaire');

  // (a) lancé, puis /minijeux
  await lancer();
  check(enVol(), 'B2 trident lancé : en l\'air');
  let t = b.inbox.length;
  b.chat('/minijeux');
  await sleep(900);
  check(said(b, /Attends que ton trident soit revenu/, t) && dim(n) === 'minecraft:overworld' && pending().length === 0,
    'B2 refus « trident (Loyauté) en l\'air » à la demande : message, rien de changé, aucun coffre', b.inbox.slice(t).join(' | '));
  check(await waitFor(() => tridents() === 1 && aucun(), 20000, 300), 'B2 le trident revient dans l\'inventaire', `${tridents()} trident(s)`);
  await remettre();

  // (b) « leqg minijeux envoyer » (sans préparation) pendant qu'il est en l'air
  await lancer();
  t = b.inbox.length;
  const env = rcon(`leqg minijeux envoyer ${n}`);
  await sleep(700);
  check(/n'a pas pu partir/.test(env) && said(b, /Attends que ton trident soit revenu/, t) && dim(n) === 'minecraft:overworld'
    && pending().length === 0, 'B2 « leqg minijeux envoyer » refusé tant que le trident est en l\'air', `${env.trim()} || ${b.inbox.slice(t).join(' | ')}`);
  check(await waitFor(() => tridents() === 1 && aucun(), 20000, 300), 'B2 le trident revient (après l\'envoi refusé)', `${tridents()} trident(s)`);
  await remettre();

  // (c) lancé pendant les 5 secondes de préparation (encore en l'air à la fin) : refusé à la fin, trident gardé
  t = b.inbox.length;
  b.chat('/minijeux');
  await sleep(3300);
  await lancer(); // relâché vers 4,5 s : il monte encore au moment du départ
  await sleep(2000);
  const parti = dim(n) === 'leqg:minijeux';
  check(!parti && said(b, /Attends que ton trident soit revenu/, t) && pending().length === 0,
    'B2 trident lancé pendant la préparation : départ refusé à la fin, rien de changé', `${dim(n)} || ${b.inbox.slice(t).join(' | ')}`);
  if (parti) await retour(b);
  check(await waitFor(() => tridents() === 1 && aucun(), 20000, 300), 'B2 le trident lancé pendant la préparation revient dans l\'inventaire',
    `${tridents()} trident(s) ; en survie : ${rcon('execute in minecraft:overworld if entity @e[type=minecraft:trident]').trim()}`);
  await remettre();

  // (d) sans Loyauté : refusé tant qu'il vole, permis une fois retombé (il est par terre, comme un objet posé)
  rcon(`clear ${n}`, `give ${n} minecraft:trident 1`);
  await sleep(500);
  await lancer();
  t = b.inbox.length;
  b.chat('/minijeux');
  await sleep(900);
  check(said(b, /Attends que ton trident soit retombé/, t) && dim(n) === 'minecraft:overworld' && pending().length === 0,
    'B2 refus « trident sans Loyauté en l\'air »', b.inbox.slice(t).join(' | '));
  if (dim(n) === 'leqg:minijeux') await retour(b);
  check(await waitFor(() => !enVol(), 20000, 300), 'B2 le trident sans Loyauté est retombé');
  await sleep(300);
  if (dim(n) === 'minecraft:overworld') {
    t = b.inbox.length;
    b.chat('/minijeux');
    await sleep(900);
    check(said(b, /Départ pour les mini-jeux dans/, t), 'B2 trident retombé : le départ redevient possible', b.inbox.slice(t).join(' | '));
    b.setControlState('forward', true); await sleep(1200); b.clearControlStates(); // annule ce départ
    await sleep(800);
  }
  await remettre();
  rcon(`clear ${n}`, `effect clear ${n}`);
}

S.B3 = async () => {
  const a = await join('Fugue');
  const w = await join('Garde');
  await settle('Fugue'); await settle('Garde');
  rcon('tp Garde Fugue');
  rcon('mjtest remplir Fugue');
  await sleep(1000);
  const e0 = etat('Fugue', 'b3-avant');
  await depart(a);
  check(dim('Fugue') === 'leqg:minijeux', 'B3 départ au salon');
  // coffre de l'Ender rempli par RCON aux mini-jeux
  rcon('item replace entity Fugue enderchest.3 with minecraft:diamond 64');
  // ramassage d'un objet posé au salon
  rcon('execute in leqg:minijeux run summon minecraft:item 0.5 65 0.5 {Item:{id:"minecraft:netherite_ingot",count:9}}');
  rcon('execute in leqg:minijeux run tp Fugue 0.5 65 0.5');
  await sleep(1500);
  // un coffre de l'Ender posé au salon : ne s'ouvre pas
  rcon('execute in leqg:minijeux run setblock 2 65 2 minecraft:ender_chest');
  await sleep(300);
  const guards = () => { const m = rcon('leqg diag coffres').match(/coffre de l'Ender (\d+)/); return m ? parseInt(m[1]) : 0; };
  const g0 = guards();
  try { const blk = a.blockAt(new L.Vec3(2, 65, 2)); if (blk) await a.activateBlock(blk); } catch (e) { /* le bot ne voit pas le bloc */ }
  await sleep(800);
  check(guards() === g0 + 1, 'B3 coffre de l\'Ender du salon : ouverture refusée par la garde', `${g0} → ${guards()}`);
  // /radio donner refusé aux mini-jeux
  const give = rcon('radio donner Fugue');
  check(/est aux mini-jeux/.test(give), 'B3 /radio donner refusé aux mini-jeux', give.trim());
  // chat : la proximité ne traverse pas, « ! » si
  const tw = w.inbox.length;
  a.chat('coucou de proximité');
  await sleep(800);
  a.chat('!coucou pour tous');
  await sleep(1200);
  check(!said(w, /coucou de proximité/, tw), 'B3 chat de proximité du salon : pas reçu en survie');
  check(said(w, /coucou pour tous/, tw), 'B3 « ! » (chat global) : reçu en survie');
  // téléportations d'un espace à l'autre : refusées
  rcon('execute in minecraft:overworld run tp Fugue 0 100 0');
  await sleep(500);
  check(dim('Fugue') === 'leqg:minijeux', 'B3 tp vers la survie sans le coffre : refusé');
  rcon('execute in leqg:minijeux run tp Garde 0.5 66 0.5');
  await sleep(500);
  check(dim('Garde') === 'minecraft:overworld', 'B3 tp d\'un joueur de survie vers les mini-jeux : refusé');
  check(/Téléportation de Fugue refusée/.test(logText()) && /Téléportation de Garde refusée/.test(logText()), 'B3 refus noté dans la console');
  // une perle en l'air, puis /survie
  rcon('mjtest perle Fugue');
  await sleep(200);
  await retour(a);
  await sleep(2500);
  check(dim('Fugue') === 'minecraft:overworld', 'B3 retour');
  const e1 = etat('Fugue', 'b3-apres');
  const de = etatDiff(e0, e1, { margin: 800 });
  check(de.length === 0, 'B3 au retour : exactement l\'état d\'avant le départ (rien des mini-jeux n\'a passé)', de.join(' | '));
  check(/No entity was found/.test(rcon('execute in leqg:minijeux run data get entity @e[type=minecraft:ender_pearl,limit=1] Pos')), 'B3 la perle a disparu');
  await quit(a); await quit(w);
};

S.B4 = async () => {
  // la plateforme d'essai est proposée aux joueurs sur le banc (minijeux.yml jeux.essai.visible)
  const a = await join('Mort1');
  const b = await join('Mort2');
  await settle('Mort1'); await settle('Mort2');
  rcon('mjtest remplir Mort1');
  rcon('give Mort2 minecraft:oak_log 7');
  await sleep(800);
  const e0 = etat('Mort1', 'b4-avant');
  const deaths0 = e0.statistiques.DEATHS;
  await depart(a); await depart(b);
  // vraie mort au salon (/kill) : inventaire gardé, réapparition aux mini-jeux, aucune tombe
  const t = a.inbox.length;
  rcon('kill Mort1');
  await sleep(1500);
  try { a.respawn(); } catch (e) { /* déjà réapparu */ }
  await sleep(2000);
  check(dim('Mort1') === 'leqg:minijeux', 'B4 /kill au salon : réapparition aux mini-jeux');
  check(!said(a, /tombe/i, t), 'B4 /kill au salon : aucune tombe', a.inbox.slice(t).join(' | '));
  check(hasItem('Mort1', 'minecraft:compass'), 'B4 /kill au salon : objets du salon gardés');
  // fausse mort dans le vide d'une arène
  a.chat('/qg rejoindre essai'); b.chat('/qg rejoindre essai');
  await sleep(1000);
  rcon('leqg minijeux lancer essai');
  await sleep(14000); // compte à rebours de l'arène
  const arena = dim('Mort1');
  check(/^leqg:partie_essai_/.test(arena || ''), 'B4 partie d\'essai lancée (arène)', arena);
  const tv = b.inbox.length;
  rcon('execute as Mort1 at @s run tp @s ~ 30 ~');
  await sleep(2500);
  check(/: 3$/m.test(rcon('data get entity Mort1 playerGameType')), 'B4 chute dans le vide : éliminé (spectateur), pas de mort');
  check(said(b, /Mort1 est tombé dans le vide/, tv), 'B4 élimination annoncée aux autres joueurs');
  await sleep(10000); // fin de partie puis retour au salon
  check(dim('Mort1') === 'leqg:minijeux' && dim('Mort2') === 'leqg:minijeux', 'B4 fin de partie : retour au salon');
  await retour(a); await retour(b);
  const e1 = etat('Mort1', 'b4-apres');
  check(e1.statistiques.DEATHS === deaths0, 'B4 statistique DEATHS de survie inchangée', `${deaths0} → ${e1.statistiques.DEATHS}`);
  check(e1.reapparition === e0.reapparition, 'B4 point de réapparition de survie inchangé', `${e0.reapparition} → ${e1.reapparition}`);
  const de = etatDiff(e0, e1, { margin: 1200 });
  check(de.length === 0, 'B4 état de survie identique', de.join(' | '));
  check(!/Graves.*Mort1|tombe de Mort1/i.test(logText()), 'B4 GravesX : aucune tombe');
  await quit(a); await quit(b);
};

S.B5 = async () => {
  const a = await join('Progres');
  await settle('Progres');
  const id = uuidOf('Progres');
  rcon('save-all flush');
  await sleep(2500);
  const adv = path.join(DIR, 'world/players/advancements', `${id}.json`);
  const st = path.join(DIR, 'world/players/stats', `${id}.json`);
  const adv0 = fs.existsSync(adv) ? fs.readFileSync(adv, 'utf8') : '{}';
  const st0 = JSON.parse(fs.existsSync(st) ? fs.readFileSync(st, 'utf8') : '{"stats":{}}');
  await depart(a);
  rcon('give Progres minecraft:diamond 3', 'give Progres minecraft:iron_ingot 5', 'give Progres minecraft:crafting_table');
  rcon('execute in leqg:minijeux run summon minecraft:zombie 3 65 3');
  rcon('execute in leqg:minijeux run kill @e[type=minecraft:zombie]');
  for (let i = 0; i < 6; i++) { a.setControlState('jump', true); await sleep(400); a.setControlState('jump', false); await sleep(200); }
  a.setControlState('forward', true); await sleep(4000); a.clearControlStates();
  await retour(a);
  rcon('save-all flush');
  await sleep(2500);
  const adv1 = fs.existsSync(adv) ? fs.readFileSync(adv, 'utf8') : '{}';
  const strip = (s) => { try { const o = JSON.parse(s); delete o.DataVersion; return JSON.stringify(o); } catch (e) { return s; } };
  check(strip(adv0) === strip(adv1), 'B5 progrès (advancements) identiques après les mini-jeux');
  const st1 = JSON.parse(fs.readFileSync(st, 'utf8'));
  const diffs = [];
  for (const cat of new Set([...Object.keys(st0.stats), ...Object.keys(st1.stats)])) {
    const x = st0.stats[cat] || {}; const y = st1.stats[cat] || {};
    for (const k of new Set([...Object.keys(x), ...Object.keys(y)])) {
      const ticking = ['minecraft:play_time', 'minecraft:total_world_time', 'minecraft:time_since_rest', 'minecraft:time_since_death'].includes(k);
      if (ticking ? Math.abs((y[k] || 0) - (x[k] || 0)) > 400 : (x[k] || 0) !== (y[k] || 0)) diffs.push(`${cat} ${k} ${x[k]} → ${y[k]}`);
    }
  }
  check(diffs.length === 0, 'B5 statistiques identiques (sauts, distances, objets, monstres tués, temps)', diffs.join(' | '));
  await quit(a);
};

S.B6 = async () => {
  let a = await join('Parti');
  await settle('Parti');
  rcon('mjtest remplir Parti');
  await sleep(800);
  const e0 = etat('Parti', 'b6-avant');
  await depart(a);
  await quit(a);
  await sleep(2000);
  a = await join('Parti');
  await sleep(2000);
  check(dim('Parti') === 'minecraft:overworld', 'B6 reconnexion après une déconnexion aux mini-jeux : en survie');
  const de = etatDiff(e0, etat('Parti', 'b6-apres'), { margin: 800 });
  check(de.length === 0, 'B6 état de survie identique, au point de départ', de.join(' | '));
  check(said(a, /Te revoilà en survie/, 0), 'B6 message de retour à la connexion');
  check(pending().length === 0, 'B6 plus aucun coffre en cours');
  await quit(a);
  await b6SansBoussole();
};

S.B7 = async () => {
  // (a) arrêt brutal juste après un départ, avant toute sauvegarde : le joueur garde l'état de la dernière sauvegarde
  let a = await join('Crash');
  await settle('Crash');
  rcon('mjtest remplir Crash');
  await sleep(800);
  rcon('save-all flush');
  await sleep(2500);
  const saved = etat('Crash', 'b7-sauve');
  rcon('give Crash minecraft:emerald 1'); // après la sauvegarde : perdu avec le monde, comme pour tout le monde
  await sleep(300);
  const id = uuidOf('Crash');
  const orphans0 = ls(`orphelins/${id}`).length;
  await depart(a);
  kill9();
  start(); await sleep(1500);
  a = await join('Crash');
  await sleep(2000);
  const e1 = etat('Crash', 'b7-a-apres');
  check(dim('Crash') === 'minecraft:overworld', 'B7a après kill -9 : en survie');
  const de = etatDiff(saved, e1, { margin: 1200, pos: 50 });
  check(de.length === 0, 'B7a état = celui de la dernière sauvegarde (cohérent avec le monde, pas de doublon)', de.join(' | '));
  check(ls(`orphelins/${id}`).length === orphans0 + 1, 'B7a le coffre du départ est rangé aux orphelins (gardé)', ls(`orphelins/${id}`).join(','));
  check(pending().length === 0, 'B7a plus de coffre en cours');
  // (b) départ, sauvegarde, kill -9 : rendu à la connexion
  const before = etat('Crash', 'b7-b-avant');
  await depart(a);
  rcon('save-all flush');
  await sleep(2500);
  kill9();
  start(); await sleep(1500);
  a = await join('Crash');
  await sleep(2500);
  check(dim('Crash') === 'minecraft:overworld', 'B7b après sauvegarde puis kill -9 : en survie');
  const de2 = etatDiff(before, etat('Crash', 'b7-b-apres'), { margin: 1500 });
  check(de2.length === 0, 'B7b coffre rendu à la connexion, état identique', de2.join(' | '));
  check(pending().length === 0 && ls(`archives/${id}`).length >= 1, 'B7b coffre archivé');
  await quit(a);
};

S.B8 = async () => {
  const steps = process.env.B8_ETAPES ? process.env.B8_ETAPES.split(',') : ['DEPART_COFFRE_ECRIT', 'DEPART_MARQUEUR', 'DEPART_VIDE', 'DEPART_TELEPORTE',
    'RETOUR_VIDE', 'RETOUR_TELEPORTE', 'RETOUR_REMIS', 'RETOUR_SAUVE', 'RETOUR_ARCHIVE'];
  const rounds = parseInt(process.env.B8_TOURS || '1');
  for (let round = 1; round <= rounds; round++) {
    for (const step of steps) {
      let a = await join('Arret9');
      await settle('Arret9');
      if (Marked('Arret9')) { await retour(a); }
      rcon('mjtest remplir Arret9');
      await sleep(800);
      rcon('save-all flush');
      await sleep(2500);
      const s0 = etat('Arret9', `b8-${step}-avant`);
      const id = uuidOf('Arret9');
      if (step.startsWith('RETOUR')) {
        await depart(a);
        rcon('save-all flush');
        await sleep(2500);
      }
      rcon(`mjtest halte ${step}`);
      if (step.startsWith('DEPART')) a.chat('/minijeux'); else a.chat('/survie');
      const died = await waitDead();
      check(died && new RegExp(`HALTE ${step}`).test(logText()), `B8 [${round}] halte à ${step} (JVM arrêtée net)`);
      start(); await sleep(1500);
      a = await join('Arret9');
      await sleep(2500);
      const e1 = etat('Arret9', `b8-${step}-apres`);
      const de = etatDiff(s0, e1, { margin: 2000 });
      check(dim('Arret9') === 'minecraft:overworld' && de.length === 0, `B8 [${round}] ${step} : en survie avec exactement son état (rien perdu, rien en double)`, de.join(' | '));
      check(pending().length === 0, `B8 [${round}] ${step} : plus aucun coffre en cours`, pending().join(','));
      const where = step.startsWith('DEPART') ? 'orphelins' : 'archives';
      check(ls(`${where}/${id}`).length >= 1, `B8 [${round}] ${step} : coffre rangé dans ${where}`);
      await quit(a);
    }
  }
};
function Marked (n) { return /minijeux_session/.test(rcon(`data get entity ${n} BukkitValues`)); }

S.B9 = async () => {
  let a = await join('Arret1'); let b = await join('Arret2');
  await settle('Arret1'); await settle('Arret2');
  rcon('mjtest remplir Arret1'); rcon('mjtest remplir Arret2'); rcon('give Arret2 minecraft:golden_carrot 9');
  await sleep(800);
  const e1 = etat('Arret1', 'b9-1'); const e2 = etat('Arret2', 'b9-2');
  await depart(a); await depart(b);
  stopServer(); await waitDead();
  check(/Arrêt : 2 joueurs ramenés des mini-jeux en survie avec leurs affaires/.test(logText()), 'B9 /stop : les 2 joueurs ramenés avant l\'arrêt');
  check(pending().length === 0, 'B9 plus aucun coffre en cours après l\'arrêt');
  start(); await sleep(1500);
  a = await join('Arret1'); b = await join('Arret2');
  await sleep(1500);
  check(dim('Arret1') === 'minecraft:overworld' && dim('Arret2') === 'minecraft:overworld', 'B9 reconnexion : en survie');
  // l'arrêt les a déconnectés (en survie, après leur retour) : LEAVE_GAME + 1, comme pour tout joueur à l'arrêt
  e1.statistiques.LEAVE_GAME += 1; e2.statistiques.LEAVE_GAME += 1;
  const d1 = etatDiff(e1, etat('Arret1', 'b9-1b'), { margin: 1500 }); const d2 = etatDiff(e2, etat('Arret2', 'b9-2b'), { margin: 1500 });
  check(d1.length === 0 && d2.length === 0, 'B9 états identiques (LEAVE_GAME + 1 : l\'arrêt les a déconnectés)', [...d1, ...d2].join(' | '));
  await quit(a); await quit(b);
};

S.B10 = async () => {
  let a = await join('Admin2'); let b = await join('Joueur2');
  await settle('Admin2'); await settle('Joueur2');
  rcon('op Admin2');
  rcon('mjtest remplir Admin2'); rcon('give Joueur2 minecraft:emerald 17');
  await sleep(800);
  const ea = etat('Admin2', 'b10-a'); const eb = etat('Joueur2', 'b10-b');
  await depart(a); await depart(b);
  rcon('save-all flush'); await sleep(2500);
  kill9();
  const data = path.join(DIR, 'plugins/LEQG/data.yml');
  const good = fs.readFileSync(data);
  fs.writeFileSync(data, 'ceci: [n\'est pas du yaml');
  fs.writeFileSync(data + '.bak', 'non plus: [');
  start(); await sleep(1500);
  check(/MODE SÉCURITÉ/.test(logText()), 'B10 mode sécurité au démarrage');
  a = await join('Admin2');
  await sleep(2500);
  check(dim('Admin2') === 'minecraft:overworld' && etatDiff(ea, etat('Admin2', 'b10-a2'), { margin: 2000 }).length === 0,
    'B10 mode sécurité : l\'op retrouve sa survie (le noyau des coffres tourne)');
  const kicked = L.createBot('Joueur2');
  let reason = '';
  kicked.on('kicked', (r) => { reason = typeof r === 'string' ? r : JSON.stringify(r); });
  await sleep(6000);
  check(/maintenance/.test(reason), 'B10 mode sécurité : le joueur est expulsé', reason.slice(0, 120));
  check(pending().length === 1, 'B10 son coffre attend, intact', pending().join(','));
  const t = a.inbox.length;
  a.chat('/minijeux');
  await sleep(1500);
  check(said(a, /fermés pour maintenance/, t), 'B10 mode sécurité : départs refusés (« fermés pour maintenance »)', a.inbox.slice(t).join(' | '));
  await quit(a);
  stopServer(); await waitDead();
  fs.writeFileSync(data, good); try { fs.unlinkSync(data + '.bak'); } catch (e) { /* rien */ }
  start(); await sleep(1500);
  b = await join('Joueur2');
  await sleep(2500);
  const d = etatDiff(eb, etat('Joueur2', 'b10-b2'), { margin: 4000 });
  check(dim('Joueur2') === 'minecraft:overworld' && d.length === 0, 'B10 après réparation : le joueur retrouve sa survie', d.join(' | '));
  rcon('deop Admin2');
  await quit(b);
};

S.B11 = async () => {
  let a = await join('Brise');
  await settle('Brise');
  rcon('mjtest remplir Brise');
  await sleep(800);
  const e0 = etat('Brise', 'b11-avant');
  const id = uuidOf('Brise');
  await depart(a);
  rcon('save-all flush'); await sleep(2500);
  kill9();
  const flip = (f) => { const b = fs.readFileSync(f); const s = b.toString('utf8'); const i = s.indexOf('"contenu": "') + 200; b[i] = b[i] === 65 ? 66 : 65; fs.writeFileSync(f, b); };
  flip(path.join(COFFRES, `${id}.json`));
  start(); await sleep(1500);
  a = await join('Brise');
  await sleep(2500);
  check(dim('Brise') === 'minecraft:overworld' && etatDiff(e0, etat('Brise', 'b11-apres'), { margin: 2000 }).length === 0,
    'B11 copie principale abîmée : la seconde copie rend tout');
  check(/seconde copie utilisée/.test(logText()), 'B11 réparation notée dans la console');
  // les deux copies abîmées : quarantaine
  await depart(a);
  rcon('save-all flush'); await sleep(2500);
  kill9();
  flip(path.join(COFFRES, `${id}.json`)); flip(path.join(COFFRES, 'secours', `${id}.json`));
  start(); await sleep(1500);
  a = await join('Brise');
  await sleep(2500);
  check(/: 3$/m.test(rcon('data get entity Brise playerGameType')) && dim('Brise') === 'minecraft:overworld', 'B11 les deux copies abîmées : quarantaine (spectateur, en survie)');
  check(fs.existsSync(path.join(COFFRES, `${id}.json`)) && fs.existsSync(path.join(COFFRES, 'secours', `${id}.json`)), 'B11 fichiers abîmés gardés');
  const list = rcon('leqg coffre Brise');
  check(/QUARANTAINE/.test(list) && /ILLISIBLE/.test(list), 'B11 /leqg coffre montre la quarantaine et les fichiers illisibles', list.slice(0, 300));
  const arch = ls(`archives/${id}`).map((f) => f.replace('.json', '')).sort().pop();
  const r = rcon(`leqg coffre Brise rendre ${arch}`);
  check(/rendu à Brise/.test(r) && /: 0$/m.test(rcon('data get entity Brise playerGameType')), 'B11 /leqg coffre … rendre <session> : rendu (état d\'avant mis de côté)', r.trim());
  check(etatDiff(e0, etat('Brise', 'b11-rendu'), { margin: 6000 }).length === 0, 'B11 le coffre rendu est bien l\'état de survie d\'avant');
  check(!fs.existsSync(path.join(COFFRES, `${id}.json`)) && ls('abimes').some((f) => f.startsWith(id)),
    'B11 après « rendre » : le coffre illisible est rangé à part (abimes/), il ne bloque plus');
  await sleep(1500); // le passage fait par l'admin se termine (drapeau « en passage » retiré 5 ticks après)
  const t = a.inbox.length;
  a.chat('/minijeux');
  await sleep(7000);
  check(dim('Brise') === 'leqg:minijeux', 'B11 il peut de nouveau partir aux mini-jeux', a.inbox.slice(t).join(' | '));
  await retour(a);
  await quit(a);
};

S.B12 = async () => {
  const names = ['Lot1', 'Lot2', 'Lot3', 'Lot4', 'Lot5', 'Lot6'];
  const bots = [];
  for (const n of names) bots.push(await join(n));
  const walker = await join('Promeneur');
  const states = {};
  for (const n of names) { await settle(n, 200); rcon(`give ${n} minecraft:diamond ${3 + names.indexOf(n)}`); }
  await sleep(1500);
  for (const n of names) states[n] = etat(n, `b12-${n}`);
  walker.setControlState('forward', true);
  rcon('leqg diag perf 10');
  for (const b of bots) b.chat('/minijeux');
  await sleep(7500);
  check(names.every((n) => dim(n) === 'leqg:minijeux'), 'B12 6 départs dans la même seconde : tous au salon');
  for (const b of bots) b.chat('/survie');
  await sleep(4000);
  walker.clearControlStates();
  check(names.every((n) => dim(n) === 'minecraft:overworld'), 'B12 6 retours dans la même seconde : tous en survie');
  const diffs = names.flatMap((n) => etatDiff(states[n], etat(n, `b12-${n}-b`), { margin: 800 }).map((d) => `${n} ${d}`));
  check(diffs.length === 0, 'B12 6 états identiques', diffs.join(' | '));
  check(pending().length === 0, 'B12 plus aucun coffre en cours');
  await sleep(4000);
  const perf = rcon('leqg diag perf dernier');
  console.log(perf.split('\n').slice(0, 6).join('\n'));
  for (const b of bots) await quit(b);
  await quit(walker);
  // 50 arènes créées puis supprimées (parties lancées sans joueur : annulées aussitôt)
  const mem0 = rcon('leqg diag serveur').match(/Mémoire (\d+)/);
  for (let k = 0; k < 5; k++) {
    for (let i = 0; i < 10; i++) rcon('leqg minijeux lancer essai');
    await sleep(11000);
  }
  await sleep(4000);
  const worlds = rcon('leqg diag serveur');
  const left = (worlds.match(/Monde leqg_partie/g) || []).length;
  const dirs = fs.readdirSync(path.join(DIR, 'world/dimensions/leqg')).filter((d) => d.startsWith('partie_'));
  check(left === 0 && dirs.length === 0, 'B12 50 arènes créées et supprimées : aucun monde chargé ni dossier restant', `${left} mondes, ${dirs.length} dossiers`);
  const mem1 = rcon('leqg diag serveur').match(/Mémoire (\d+)/);
  console.log(`   mémoire avant ${mem0 && mem0[1]} Mo, après ${mem1 && mem1[1]} Mo`);
  check(/50 créées, 50 supprimées/.test(rcon('leqg diag minijeux')), 'B12 diag : 50 arènes créées, 50 supprimées');
};

// ═══════════════════════════════════════════════════════════════════════
// Q1-Q4 : la maintenance (2.4.1) ne doit jamais abîmer la survie (lancés par « maintenance », pas par « tout »)
const enLigne = (n) => new RegExp(`\\b${n}\\b`).test(rcon('list'));
/** Kick attendu : le texte de l'écran (via l'événement « kicked » de mineflayer). */
function ecouterKick (bot) { bot.__kick = null; bot.once('kicked', (r) => { bot.__kick = typeof r === 'string' ? r : JSON.stringify(r); }); }
async function rejoindreApresMaintenance (name) {
  rcon('maintenance off');
  await sleep(800);
  return join(name);
}
async function avantMaintenance (bot, tag) {
  await settle(bot.username);
  rcon(`mjtest remplir ${bot.username}`, `advancement grant ${bot.username} only minecraft:story/mine_stone`);
  await sleep(1200);
  const id = uuidOf(bot.username);
  return { id, n: nbt(bot.username, `${tag}-avant`), e: etat(bot.username, `${tag}-avant`), adv: await progres(id) };
}
async function apresMaintenance (bot, tag, a0, label) {
  check(dim(bot.username) === 'minecraft:overworld', `${label} : de retour en survie`, dim(bot.username));
  const d = nbtDiff(a0.n, nbt(bot.username, `${tag}-apres`));
  check(d.length === 0, `${label} : copie NBT identique`, d.join(' | '));
  const de = etatDiff(a0.e, etat(bot.username, `${tag}-apres`), { margin: 3000 });
  check(de.length === 0, `${label} : inventaire, coffre de l'Ender, XP, vie… identiques`, de.join(' | '));
  const g = progresGagnes(a0.adv, await progres(a0.id));
  check(g.length === 0, `${label} : progrès identiques`, g.join(' | '));
}

S.Q1 = async () => {
  // au salon des mini-jeux quand la maintenance tombe : rendu en survie, puis parti ; au retour, tout est là
  rcon('maintenance off');
  const a = await join('Maint1');
  const a0 = await avantMaintenance(a, 'q1');
  await depart(a);
  check(dim('Maint1') === 'leqg:minijeux', 'Q1 au salon des mini-jeux');
  ecouterKick(a);
  rcon('maintenance 10m q1');
  await waitFor(() => a.__kick, 20000, 250);
  check(/maintenance/i.test(a.__kick || ''), 'Q1 parti avec l\'écran de maintenance', (a.__kick || '').slice(0, 200));
  check(pending().length === 0, 'Q1 plus aucun coffre en cours (rendu avant le départ)', pending().join(','));
  const b = await rejoindreApresMaintenance('Maint1');
  await sleep(1500);
  await apresMaintenance(b, 'q1', a0, 'Q1');
  await quit(b);
};

S.Q2 = async () => {
  // en pleine partie (arène d'essai) quand la maintenance tombe
  rcon('maintenance off');
  const a = await join('Maint2a'); const b = await join('Maint2b');
  const a0 = await avantMaintenance(a, 'q2a'); const b0 = await avantMaintenance(b, 'q2b');
  await depart(a); await depart(b);
  a.chat('/qg rejoindre essai'); b.chat('/qg rejoindre essai');
  await sleep(1000);
  rcon('leqg minijeux lancer essai');
  await sleep(14000);
  check(/^leqg:partie_essai_/.test(dim('Maint2a') || ''), 'Q2 partie d\'essai lancée (dans l\'arène)', dim('Maint2a'));
  ecouterKick(a); ecouterKick(b);
  rcon('maintenance 5m q2');
  await waitFor(() => a.__kick && b.__kick, 20000, 250);
  check(/maintenance/i.test(a.__kick || '') && /maintenance/i.test(b.__kick || ''), 'Q2 les deux joueurs de la partie partent avec l\'écran de maintenance');
  check(pending().length === 0, 'Q2 plus aucun coffre en cours', pending().join(','));
  rcon('maintenance off');
  await sleep(1000);
  const a2 = await join('Maint2a'); const b2 = await join('Maint2b');
  await sleep(1500);
  await apresMaintenance(a2, 'q2a', a0, 'Q2 (joueur A)');
  await apresMaintenance(b2, 'q2b', b0, 'Q2 (joueur B)');
  await sleep(3000);
  check(!/partie_essai_/.test(rcon('leqg diag minijeux').match(/en cours[^\n]*/i)?.[0] || ''), 'Q2 diag : plus de partie en cours');
  await quit(a2); await quit(b2);
};

S.Q3 = async () => {
  // la maintenance pendant le compte à rebours de « leqg redemarrer » (qui finit par un arrêt) : elle survit à l'arrêt
  rcon('maintenance off');
  const a = await join('Maint3');
  const a0 = await avantMaintenance(a, 'q3');
  await depart(a);
  ecouterKick(a);
  rcon('leqg redemarrer 40s');
  await sleep(3000);
  rcon('maintenance 15m pendant le redemarrage');
  await waitFor(() => a.__kick, 20000, 250);
  check(/maintenance/i.test(a.__kick || ''), 'Q3 parti avec l\'écran de maintenance (pas celui du redémarrage)', (a.__kick || '').slice(0, 200));
  check(pending().length === 0, 'Q3 plus aucun coffre en cours');
  console.log('   (attente de la fin du compte à rebours : arrêt du serveur…)');
  check(await waitDead(), 'Q3 le compte à rebours va au bout (arrêt)');
  start();
  await sleep(1500);
  check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'Q3 après l\'arrêt et le redémarrage : toujours en maintenance');
  const b = await rejoindreApresMaintenance('Maint3');
  await sleep(1500);
  await apresMaintenance(b, 'q3', a0, 'Q3');
  await quit(b);
};

S.Q4 = async () => {
  // kill -9 pendant le compte à rebours de la maintenance, joueur au salon : au redémarrage, la maintenance tient,
  // puis le joueur retrouve sa survie ; et une maintenance qui expire serveur éteint est levée au démarrage
  rcon('maintenance off');
  const a = await join('Maint4');
  const a0 = await avantMaintenance(a, 'q4');
  rcon('save-all flush');
  await sleep(2000);
  await depart(a);
  rcon('maintenance 10m q4 plantage');
  await sleep(3000);
  kill9();
  start();
  await sleep(1500);
  check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'Q4 après kill -9 : toujours en maintenance');
  const t = L.createBot('Maint4');
  const refus = await new Promise((res) => { t.once('kicked', (r) => res(String(typeof r === 'string' ? r : JSON.stringify(r)))); t.once('spawn', () => res(null)); setTimeout(() => res('(rien)'), 20000); });
  check(refus && /maintenance/i.test(refus), 'Q4 refusé avec l\'écran de maintenance', (refus || 'entré !').slice(0, 200));
  if (!refus) await quit(t);
  const b = await rejoindreApresMaintenance('Maint4');
  await sleep(2000);
  await apresMaintenance(b, 'q4', a0, 'Q4');
  await quit(b);
  // expire serveur éteint
  rcon('maintenance 20s courte');
  kill9();
  await sleep(25000);
  start();
  await sleep(1000);
  check(/devait finir pendant que le serveur était arrêté/.test(logText()), 'Q4 maintenance expirée serveur éteint : levée au démarrage (console)');
  check(/Maintenance : désactivée/.test(rcon('leqg diag serveur')), 'Q4 diag : maintenance désactivée');
  const c = await join('Maint4');
  check(enLigne('Maint4'), 'Q4 on entre de nouveau');
  await quit(c);
};

// ═══════════════════════════════════════════════════════════════════════
// R1-R4 (2.4.1, « choix ») : les nouveaux chemins de leqg maintenance / leqg redemarrer (maintenance posée par un
// compte à rebours, serveur arrêté ou resté allumé, commandes doublées, annulées, reload, nouveau LEQG.jar posé à chaud)
// ne doivent jamais abîmer la survie. R4 laisse le serveur sur la version JAR_NOUVEAU (à lancer en dernier).
/** Connexion refusée attendue : le texte de l'écran (null si le joueur est entré). */
async function refuse (name) {
  const t = L.createBot(name);
  const r = await new Promise((res) => {
    t.once('kicked', (x) => res(String(typeof x === 'string' ? x : JSON.stringify(x))));
    t.once('spawn', () => res(null));
    setTimeout(() => res('(rien)'), 25000);
  });
  if (!r) await quit(t);
  return r;
}
async function partieEssai (bots) {
  for (const b of bots) await depart(b);
  for (const b of bots) b.chat('/qg rejoindre essai');
  await sleep(1000);
  rcon('leqg minijeux lancer essai');
  await waitFor(() => bots.every((b) => /^leqg:partie_essai_/.test(dim(b.username) || '')), 25000, 500);
}

S.R1 = async () => {
  // « leqg maintenance 30m redemarrer 10s » : un joueur en pleine partie, un au salon, un en survie ; à la fin, tous
  // rendus puis partis avec l'écran de maintenance, le serveur s'arrête ; relancé : toujours en maintenance ; au retour,
  // chacun a TOUT (NBT, inventaire, coffre de l'Ender, XP, progrès)
  rcon('maintenance off', 'leqg redemarrer annuler');
  const a = await join('Choix1a'); const b = await join('Choix1b'); const c = await join('Choix1c');
  const a0 = await avantMaintenance(a, 'r1a'); const b0 = await avantMaintenance(b, 'r1b'); const c0 = await avantMaintenance(c, 'r1c');
  await partieEssai([a]);
  check(/^leqg:partie_essai_/.test(dim('Choix1a') || ''), 'R1 Choix1a en pleine partie', dim('Choix1a'));
  await depart(b);
  check(dim('Choix1b') === 'leqg:minijeux', 'R1 Choix1b au salon');
  ecouterKick(a); ecouterKick(b); ecouterKick(c);
  rcon('leqg maintenance 30m redemarrer 10s mise a jour r1');
  await waitFor(() => a.__kick && b.__kick && c.__kick, 30000, 250);
  check([a, b, c].every((x) => /maintenance/i.test(x.__kick || '')), 'R1 les trois partent avec l\'écran de maintenance',
    [a, b, c].map((x) => (x.__kick || '(rien)').slice(0, 80)).join(' | '));
  check(pending().length === 0, 'R1 plus aucun coffre en cours', pending().join(','));
  check(await waitDead(), 'R1 le serveur s\'arrête (redémarrage)');
  start();
  await sleep(1500);
  check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'R1 relancé : toujours en maintenance');
  const r = await refuse('Choix1a');
  check(r && /maintenance/i.test(r), 'R1 relancé : un joueur est refusé avec l\'écran', (r || 'entré !').slice(0, 160));
  rcon('maintenance off');
  await sleep(800);
  for (const [n, s0, t] of [['Choix1a', a0, 'r1a'], ['Choix1b', b0, 'r1b']]) {
    const x = await join(n);
    await sleep(1500);
    await apresMaintenance(x, t, s0, `R1 (${n})`);
    await quit(x);
  }
  // Choix1c est resté en survie jusqu'au départ : le temps a passé pour lui (effets qui s'écoulent, statistique
  // « parti du jeu ») ; tout le reste doit être identique
  const x = await join('Choix1c');
  await sleep(1500);
  check(dim('Choix1c') === 'minecraft:overworld', 'R1 (Choix1c) : en survie', dim('Choix1c'));
  const d = nbtDiff(c0.n, nbt('Choix1c', 'r1c-apres'), ['active_effects', 'warden_spawn_tracker']);
  check(d.length === 0, 'R1 (Choix1c) : copie NBT identique (hors effets qui s\'écoulent)', d.join(' | '));
  const de = etatDiff(c0.e, etat('Choix1c', 'r1c-apres'), { margin: 3000 }).filter((l) => !/^LEAVE_GAME /.test(l));
  check(de.length === 0, 'R1 (Choix1c) : inventaire, coffre de l\'Ender, XP, vie… identiques', de.join(' | '));
  const g = progresGagnes(c0.adv, await progres(c0.id));
  check(g.length === 0, 'R1 (Choix1c) : progrès identiques', g.join(' | '));
  await quit(x);
};

S.R2 = async () => {
  // « leqg redemarrer 10s maintenance 5m » : le serveur reste allumé ; le joueur du salon est rendu puis part ; l'op
  // reste ; au retour : tout identique
  rcon('maintenance off', 'leqg redemarrer annuler');
  const op = await join('ChoixOp'); rcon('op ChoixOp');
  const a = await join('Choix2');
  const a0 = await avantMaintenance(a, 'r2');
  await depart(a);
  ecouterKick(a); ecouterKick(op);
  rcon('leqg redemarrer 10s maintenance 5m r2');
  await waitFor(() => a.__kick, 30000, 250);
  check(/maintenance/i.test(a.__kick || ''), 'R2 parti avec l\'écran de maintenance', (a.__kick || '').slice(0, 160));
  await sleep(2000);
  check(enLigne('ChoixOp') && !op.__kick, 'R2 l\'op reste, le serveur est toujours allumé');
  check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'R2 en maintenance');
  check(pending().length === 0, 'R2 plus aucun coffre en cours', pending().join(','));
  rcon('maintenance off');
  await sleep(800);
  const x = await join('Choix2');
  await sleep(1500);
  await apresMaintenance(x, 'r2', a0, 'R2');
  await quit(x); await quit(op);
  rcon('deop ChoixOp');
};

S.R3 = async () => {
  // commandes doublées, leqg reload, annulation : au salon pendant tout ça ; rien ne doit partir ni se perdre
  rcon('maintenance off', 'leqg redemarrer annuler');
  const a = await join('Choix3');
  const a0 = await avantMaintenance(a, 'r3');
  await depart(a);
  ecouterKick(a);
  let r = rcon('leqg maintenance 1h redemarrer 40s r3 premier');
  check(/Compte à rebours lancé/.test(r), 'R3 premier compte à rebours', r);
  r = rcon('leqg maintenance 2h arreter 30s r3 second');
  check(/remplace le précédent/i.test(r), 'R3 le second remplace le premier', r);
  check(/maintenance et arrêt du serveur/i.test(rcon('leqg redemarrer etat')), 'R3 état : maintenance et arrêt', rcon('leqg redemarrer etat'));
  r = rcon('leqg reload');
  check(/rechargée/i.test(r), 'R3 leqg reload pendant le compte à rebours', r.slice(0, 200));
  check(/maintenance et arrêt du serveur/i.test(rcon('leqg redemarrer etat')), 'R3 après reload : le compte à rebours continue');
  r = rcon('maintenance off');
  check(/compte à rebours est encore en cours/.test(r), 'R3 « maintenance off » rappelle le compte à rebours qui remettra la maintenance', r);
  r = rcon('leqg redemarrer annuler');
  await sleep(1500);
  check(!/Compte à rebours en cours/.test(rcon('leqg redemarrer etat')), 'R3 annulé');
  check(/Maintenance : désactivée/.test(rcon('leqg diag serveur')), 'R3 annulé : pas de maintenance');
  check(a.inbox.some((m) => /Maintenance et arrêt du serveur annulés/.test(m)), 'R3 annonce « … annulés »', a.inbox.slice(-5).join(' | '));
  check(!a.__kick && dim('Choix3') === 'leqg:minijeux', 'R3 le joueur est toujours au salon', dim('Choix3'));
  // « /maintenance 1h redemarrer » (la commande courte) : passée à leqg maintenance, pas de maintenance immédiate
  r = rcon('maintenance 1h redemarrer 30s r3 courte');
  check(/Compte à rebours lancé/.test(r) && /Maintenance : désactivée/.test(rcon('leqg diag serveur')),
    'R3 « maintenance 1h redemarrer 30s » : compte à rebours (pas de maintenance immédiate)', r);
  rcon('leqg redemarrer annuler');
  await sleep(1000);
  // « rester » pendant un compte à rebours « … maintenance » : le compte à rebours est retiré, la maintenance commence
  rcon('leqg redemarrer 40s maintenance 1h r3');
  await sleep(1000);
  const vu = a.inbox.length;
  r = rcon('leqg maintenance 10m rester r3 tout de suite');
  check(/Maintenance activée/.test(r), 'R3 « rester » pendant un compte à rebours de maintenance', r);
  await sleep(1000);
  check(!a.inbox.slice(vu).some((m) => /annulée : on continue de jouer/.test(m)),
    'R3 pas d\'annonce « annulée : on continue de jouer » juste avant la maintenance', a.inbox.slice(vu).join(' | '));
  await waitFor(() => a.__kick, 25000, 250);
  check(/maintenance/i.test(a.__kick || ''), 'R3 parti avec l\'écran de maintenance', (a.__kick || '').slice(0, 160));
  check(!/Compte à rebours en cours/.test(rcon('leqg redemarrer etat')), 'R3 le compte à rebours « … maintenance » est retiré');
  rcon('maintenance off');
  await sleep(800);
  const x = await join('Choix3');
  await sleep(1500);
  await apresMaintenance(x, 'r3', a0, 'R3');
  await quit(x);
};

S.R4 = async () => {
  // nouveau LEQG.jar posé serveur allumé, puis « leqg maintenance 10m redemarrer 10s » : au redémarrage, la nouvelle
  // version, toujours en maintenance, et la survie identique (joueur au salon pendant tout ça)
  const NOUVEAU = process.env.JAR_NOUVEAU;
  if (!NOUVEAU) { check(false, 'R4 : JAR_NOUVEAU manquant'); return; }
  rcon('maintenance off', 'leqg redemarrer annuler');
  const a = await join('Choix4');
  const a0 = await avantMaintenance(a, 'r4');
  await depart(a);
  ecouterKick(a);
  fs.copyFileSync(NOUVEAU, path.join(DIR, 'plugins/LEQG.jar'));
  await sleep(1000);
  check(/Nouvelle version de LEQG posée/.test(rcon('leqg diag')), 'R4 leqg diag voit la nouvelle version');
  rcon('leqg maintenance 10m redemarrer 10s r4');
  await waitFor(() => a.__kick, 30000, 250);
  check(/maintenance/i.test(a.__kick || ''), 'R4 parti avec l\'écran de maintenance', (a.__kick || '').slice(0, 160));
  check(await waitDead(), 'R4 le serveur s\'arrête');
  const rr = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, NOUVEAU, '--prod'], { encoding: 'utf8', env: process.env });
  check(/READY/.test(rr.stdout), 'R4 redémarré');
  await sleep(1500);
  const log = logText();
  check(/Enabling LEQG v2\.4\.2-test/.test(log), 'R4 nouvelle version active');
  check(!/Exception|NoClassDefFound/.test(log), 'R4 démarrage sans exception (server.log neuf)');
  check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'R4 toujours en maintenance');
  rcon('maintenance off');
  await sleep(800);
  const x = await join('Choix4');
  await sleep(1500);
  await apresMaintenance(x, 'r4', a0, 'R4');
  await quit(x);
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

async function b6SansBoussole () {
  // Un joueur qui n'a jamais eu de boussole se déconnecte au salon (boussole et lit dans son inventaire), puis
  // revient : Minecraft passe en revue l'inventaire chargé dès la connexion, avant que le coffre soit rendu. Aucun
  // progrès ni recette de survie ne doit venir des objets du salon (ici : la recette de la carte, « has_compass »).
  let a = await join('Reco1');
  await settle('Reco1');
  rcon('clear Reco1', 'give Reco1 minecraft:bread 2');
  await quit(a); // une première visite : un joueur déjà enregistré (voir XpSeed dans TESTING.md)
  a = await join('Reco1');
  await settle('Reco1');
  const id = uuidOf('Reco1');
  const adv0 = await progres(id);
  const n0 = nbt('Reco1', 'b6-reco-avant');
  check(!recetteConnue('Reco1', 'minecraft:map'), 'B6 sans boussole, avant : la recette de la carte n\'est pas connue');
  await depart(a);
  check(dim('Reco1') === 'leqg:minijeux' && hasItem('Reco1', 'minecraft:compass'), 'B6 sans boussole : au salon, la boussole en main');
  await quit(a);
  await sleep(2000);
  a = await join('Reco1');
  await sleep(2500);
  check(dim('Reco1') === 'minecraft:overworld', 'B6 sans boussole : reconnexion en survie', dim('Reco1'));
  const gagnes = progresGagnes(adv0, await progres(id));
  check(gagnes.length === 0, 'B6 sans boussole : aucun progrès de survie gagné à la reconnexion (fichier advancements identique)', gagnes.join(' | '));
  check(!recetteConnue('Reco1', 'minecraft:map'), 'B6 sans boussole : aucune recette débloquée par la boussole du salon (pas de « Nouvelles recettes »)');
  const d = nbtDiff(n0, nbt('Reco1', 'b6-reco-apres'));
  check(d.length === 0, 'B6 sans boussole : copie NBT identique (livre de recettes compris)', d.join(' | '));
  check(pending().length === 0, 'B6 sans boussole : plus aucun coffre en cours');
  await quit(a);
}

(async () => {
  // un banc calme : le jour, pas de monstres (un zombie ferait rater un départ : « tu viens de prendre des dégâts »)
  rcon('time set day', 'weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
    'execute in minecraft:overworld run kill @e[type=!minecraft:player,type=!minecraft:item]',
    // une dalle de pierre au sec, loin de l'eau du point d'apparition (chunks chargés d'abord)
    'execute in minecraft:overworld run forceload add 296 296 324 324');
  await sleep(3000);
  const filled = rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
    'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air');
  if (!/Successfully filled|No blocks were filled|filled/.test(filled)) console.log('   (dalle du banc : ' + filled.trim() + ')');
  const list = WANT.includes('tout') ? Object.keys(S).filter((k) => k.startsWith('B'))
    : WANT.includes('maintenance') ? Object.keys(S).filter((k) => k.startsWith('Q'))
      : WANT.includes('choix') ? Object.keys(S).filter((k) => k.startsWith('R')) : WANT;
  for (const k of list) {
    console.log(`\n═════ ${k} ═════`);
    try { await S[k](); } catch (e) { check(false, `${k} : exception`, e.stack); }
  }
  const failed = L.summary();
  process.exit(failed ? 1 : 0);
})();
