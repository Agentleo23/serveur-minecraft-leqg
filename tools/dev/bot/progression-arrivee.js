// Arrivée des joueurs (module progression) :
//  - tout premier passage au chapitre I : accueil court, puis le récit de l'Éveil (3 lignes, une toutes les 3 s),
//    APRÈS le message de transparence du chat et l'accueil ; rien au retour suivant ; rien pour qui est reparti ;
//  - joueur qui arrive en cours de partie : sa part des rites déjà accomplis, une seule fois (inventaire plein :
//    à ses pieds, réservée à lui) ; l'absent « connu » reçoit toujours les siennes ; rien de plus pour les autres.
// À lancer sur un monde NEUF (chapitre I, personne n'est encore venu). Chat horodaté (s après l'apparition du bot).
// Usage : PORT=25682 RCON=25782 node progression-arrivee.js            (puis redémarrer le serveur)
//         PORT=25682 RCON=25782 node progression-arrivee.js redemarrage (après le redémarrage : toujours rien de plus)
// SERVER_LOG=<dossier>/server.log (facultatif) : vérifie aussi qu'aucune erreur du module n'est journalisée.
const fs = require('fs');
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary } = L;

const A = 'Eveil1';
const PARTI = 'Parti';
const B = 'Retard';
const PLEIN = 'Plein';
const HEROS = 'Tardif';
const phase = process.argv[2] || 'principal';

/** Bot dont chaque message est daté (secondes après son apparition). */
async function join (name) {
  const bot = createBot(name);
  bot.timed = [];
  const t0 = Date.now();
  bot.on('messagestr', (m, pos) => {
    if (pos !== 'game_info') bot.timed.push({ t: (Date.now() - (bot.spawnAt || t0)) / 1000, m });
  });
  await waitSpawn(bot);
  bot.spawnAt = Date.now();
  for (const e of bot.timed) e.t = 0;
  return bot;
}

function show (bot, title) {
  console.log(`--- ${title} (${bot.username}) ---`);
  for (const e of bot.timed) console.log(`  +${e.t.toFixed(1).padStart(5)} s  ${e.m.slice(0, 150)}`);
}

const at = (bot, re) => { const e = bot.timed.find((x) => re.test(x.m)); return e ? e.t : null; };
const has = (bot, re) => bot.timed.some((x) => re.test(x.m));

function counts (bot) {
  const c = {};
  for (const it of bot.inventory.items()) c[it.name] = (c[it.name] || 0) + it.count;
  return c;
}

const REWARDS_I_II = { cooked_beef: 8, iron_ingot: 3, torch: 32, golden_carrot: 6 };

function sameRewards (c, want, label) {
  const got = Object.keys(want).map((k) => `${k}=${c[k] || 0}`).join(' ');
  check(label, Object.keys(want).every((k) => (c[k] || 0) === want[k]), got);
}

function chapter () {
  const m = rcon('leqg chapitre').match(/Chapitre actuel : ([IVX]+)/);
  return m ? m[1] : '?';
}

async function principal () {
  rcon('leqg debug progression on');
  check('monde neuf : chapitre I', chapter() === 'I', rcon('leqg chapitre').trim());

  // 1) tout premier passage au chapitre I : ordre et rythme des messages
  const a = await join(A);
  await sleep(16000);
  show(a, 'premier passage');
  const tr = at(a, /Vocal de proximité actif/);
  const wel = at(a, /Bienvenue au Sanctuaire/);
  const sum = at(a, /Chapitre I — L'Éveil · Offrande 1\/8/);
  const i1 = at(a, /Une voix douce perce le silence/);
  const i2 = at(a, /Elya » Vous voilà enfin, Éveillés/);
  const i3 = at(a, /➜ Clic droit sur le Cœur pour voir l'offrande/);
  check('transparence vers 2 s', tr !== null && tr >= 1 && tr <= 3.5, String(tr));
  check('accueil après la transparence', wel !== null && wel > tr, `${tr} → ${wel}`);
  check('rappel de l\'offrande avec l\'accueil', sum !== null && Math.abs(sum - wel) < 0.5, `${wel} / ${sum}`);
  check('accueil court (le récit donne les commandes)', !a.timed.some((x) => /Bienvenue au Sanctuaire/.test(x.m) && /clic droit/.test(x.m)),
    (a.timed.find((x) => /Bienvenue/.test(x.m)) || {}).m);
  check('récit de l\'Éveil : 3 lignes dans l\'ordre, après l\'accueil', i1 !== null && i2 !== null && i3 !== null && wel < i1 && i1 < i2 && i2 < i3,
    `${wel} < ${i1} < ${i2} < ${i3}`);
  const gaps = [i1 - wel, i2 - i1, i3 - i2];
  check('une ligne toutes les 3 s (60 ticks)', gaps.every((g) => g > 2.4 && g < 3.8), gaps.map((g) => g.toFixed(1)).join(' / '));
  check('pas de cadeau de rite au chapitre I', !has(a, /Ta part|Gardiens te remettent/));
  a.quit();
  await sleep(4500); // limite de reconnexion du serveur (4 s)

  // 2) second passage : ni récit, ni accueil de nouveau venu
  const a2 = await join(A);
  await sleep(14000);
  show(a2, 'second passage');
  check('second passage : pas de récit', !has(a2, /Une voix douce|Vous voilà enfin|➜ Clic droit/));
  check('second passage : pas d\'accueil de nouveau venu', !has(a2, /Bienvenue au Sanctuaire/));
  check('second passage : rappel de l\'offrande', has(a2, /Chapitre I — L'Éveil/));

  // 3) un nouveau venu qui repart avant le récit : les lignes suivantes sont abandonnées sans erreur
  const c = await join(PARTI);
  await sleep(4000);
  c.quit();
  await sleep(10000);

  // 4) A fait passer les rites I et II (il est en ligne : il reçoit les cadeaux tout de suite)
  rcon('leqg requete rite');
  await sleep(3000);
  rcon('leqg requete skip');
  await sleep(6000);
  check('rite I accompli : chapitre II', chapter() === 'II', chapter());
  rcon('leqg requete rite');
  await sleep(3000);
  rcon('leqg requete skip');
  await sleep(6000);
  check('rite II accompli : chapitre III', chapter() === 'III', chapter());
  await sleep(14000); // fin de la mise en scène du chapitre III
  sameRewards(counts(a2), REWARDS_I_II, 'A (en ligne) a reçu les cadeaux des rites I et II');
  const aBefore = JSON.stringify(counts(a2));

  // 5) B arrive pour la première fois au chapitre III : sa part des rites I et II, après l'accueil
  const b = await join(B);
  await sleep(9000);
  show(b, 'arrivée en cours de partie');
  const bw = at(b, /Bienvenue au Sanctuaire/);
  const bp = at(b, /Ta part des Rites déjà accomplis t'attendait/);
  const bl = at(b, /Les Gardiens te remettent :/);
  check('B : accueil complet (pas de récit au chapitre III)', bw !== null && has(b, /clic droit/) && !has(b, /Une voix douce/));
  check('B : sa part des rites, après l\'accueil', bp !== null && bp > bw && bl !== null && bl >= bp, `${bw} → ${bp} → ${bl}`);
  check('B : une seule annonce', b.timed.filter((x) => /Ta part|Pendant ton absence/.test(x.m)).length === 1);
  sameRewards(counts(b), REWARDS_I_II, 'B a reçu les cadeaux des rites I et II');
  check('A ne reçoit rien de plus', JSON.stringify(counts(a2)) === aBefore, `${aBefore} → ${JSON.stringify(counts(a2))}`);
  const bBefore = JSON.stringify(counts(b));
  b.quit();
  await sleep(4500);

  // 6) B revient : rien de plus
  const b2 = await join(B);
  await sleep(8000);
  show(b2, 'retour de B');
  check('B revient : rien de plus', !has(b2, /Ta part|Pendant ton absence|Gardiens te remettent/) &&
    JSON.stringify(counts(b2)) === bBefore, JSON.stringify(counts(b2)));
  b2.quit();
  await sleep(4500);

  // 7) l'absent « connu » (venu au chapitre I) reçoit les cadeaux mis de côté, comme avant
  const c2 = await join(PARTI);
  await sleep(14000);
  show(c2, 'retour de l\'absent');
  check('absent : « Pendant ton absence… »', has(c2, /Pendant ton absence/) && !has(c2, /Ta part/));
  check('absent : pas de récit au second passage', !has(c2, /Une voix douce/));
  sameRewards(counts(c2), REWARDS_I_II, 'absent : cadeaux des rites I et II');
  c2.quit();
  await sleep(4500);

  // 8) inventaire plein : la part tombe aux pieds du joueur, réservée à lui
  const e = await join(PLEIN);
  rcon(`give ${PLEIN} minecraft:stone 2304`);
  await sleep(8000);
  show(e, 'inventaire plein');
  check('inventaire plein : prévenu', has(e, /Ton inventaire est plein/));
  const items = rcon(`execute at ${PLEIN} if entity @e[type=minecraft:item,distance=..3]`);
  check('inventaire plein : la part est à ses pieds', /count: [1-9]/i.test(items), items.trim());
  rcon(`clear ${PLEIN} minecraft:stone`);
  await sleep(3000);
  sameRewards(counts(e), REWARDS_I_II, 'inventaire plein : il ramasse sa part');
  e.quit();
  await sleep(4500);

  // 9) après la victoire : la part des quatre rites
  rcon('leqg victoire');
  await sleep(2000);
  const h = await join(HEROS);
  await sleep(9000);
  show(h, 'arrivée après la victoire');
  const c4 = counts(h);
  check('après la victoire : part des 4 rites', c4.cooked_beef === 8 && c4.torch === 32 && c4.golden_helmet === 1 &&
    c4.potion === 1 && c4.golden_apple === 2 && c4.arrow === 32, JSON.stringify(c4));
  h.quit();
  rcon('leqg victoire annuler');
  a2.quit();
  await sleep(1000);
  rcon('save-all', 'leqg save');

  if (process.env.SERVER_LOG) {
    const log = fs.readFileSync(process.env.SERVER_LOG, 'utf8');
    const errs = log.split('\n').filter((l) => /\[LEQG\].*(Erreur|ERREUR|Exception)|Exception.*fr\.leqg/.test(l));
    check('aucune erreur du module dans le journal', errs.length === 0, errs.slice(0, 3).join(' | '));
  }
}

async function redemarrage () {
  for (const name of [B, A, PARTI]) {
    const bot = await join(name);
    await sleep(1500); // inventaire reçu du serveur
    const before = JSON.stringify(counts(bot));
    await sleep(6500);
    show(bot, 'après le redémarrage');
    check(`${name} : rien de plus après le redémarrage`, !has(bot, /Ta part|Pendant ton absence|Gardiens te remettent|Une voix douce|Bienvenue au Sanctuaire/) &&
      JSON.stringify(counts(bot)) === before, JSON.stringify(counts(bot)));
    bot.quit();
    await sleep(4500);
  }
}

(async () => {
  try {
    await (phase === 'redemarrage' ? redemarrage() : principal());
  } catch (e) {
    check('scénario sans exception', false, e.stack);
  }
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 420000);
