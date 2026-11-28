// Remise à zéro pendant une mise en scène (modules progression et monde) : après la ligne « La partie vient d'être
// remise à zéro par l'admin », plus rien de l'ancienne partie ne doit être raconté (récit, offrande, rite, victoire,
// héros, réactions des Gardiens, pages d'Aldric, accueil d'un nouveau venu…).
//   node progression-recit-reset.js chapitre : « leqg chapitre 4 » (avec mise en scène), « leqg reset confirmer » 2 s après
//   node progression-recit-reset.js rite     : « leqg requete rite » (annonce du rite), remise à zéro 1,5 s après
//   node progression-recit-reset.js victoire : « leqg chapitre 5 silencieux », « leqg victoire », remise à zéro 2 s après ;
//                                              le Hall annonce la nouvelle aventure et garde les héros gravés
//   node progression-recit-reset.js arrivee  : un nouveau joueur arrive (accueil + récit de l'Éveil au chapitre 1),
//                                              remise à zéro 1 s après : il ne reçoit que l'accueil « remise à zéro »
// Chaque phase fait une remise à zéro : redémarrer le serveur avant la suivante. Les témoins écoutent ensuite 25 à
// 35 s. Seuls sont admis après la remise à zéro : ses propres messages, les messages d'arrivée du chat et du vocal
// (transparence, mod Simple Voice Chat) et l'accueil « La partie vient d'être remise à zéro… ».
// Variables : PORT, RCON (voir brume-lib.js), VERBOSE=1 pour tout afficher.
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary } = L;
const { displayText } = require('./progression-lib');

const phase = process.argv[2] || 'chapitre';
const RESET_LINE = /La partie vient d'être remise à zéro par l'admin/;
// messages admis après la remise à zéro (voir l'en-tête)
const ALLOWED = [RESET_LINE, /remise à zéro/, /Vocal de proximité|chat est de proximité|Simple Voice Chat/,
  /ouvre les yeux au Sanctuaire|émerge de la Brume|rejoint|a quitté|left the game|joined the game/];

function listen (bot, log) {
  bot.on('messagestr', (m, pos) => {
    if (pos !== 'game_info') log.push({ t: Date.now(), who: bot.username, m });
  });
  bot._client.on('set_title_text', (d) => {
    let txt;
    try { txt = require('prismarine-chat')(bot.registry).fromNotch(d.text).toString(); } catch (e) { txt = JSON.stringify(d.text); }
    log.push({ t: Date.now(), who: bot.username, m: '[TITRE] ' + txt });
  });
}

/** Attend que le bot n'ait plus rien reçu depuis `quiet` ms (accueil, récit de l'Éveil, mod vocal…), au plus `max` ms. */
async function settle (log, quiet = 4000, max = 25000) {
  const end = Date.now() + max;
  while (Date.now() < end) {
    const last = log.length ? log[log.length - 1].t : 0;
    if (Date.now() - last >= quiet) return;
    await sleep(250);
  }
}

(async () => {
  const log = [];
  const temoin = createBot('Temoin');
  listen(temoin, log);
  await waitSpawn(temoin);
  rcon('gamemode survival Temoin');
  await settle(log, 4000, 25000);
  if (rcon('leqg info').match(/remise à zéro/)) {
    console.log('Une remise à zéro attend déjà : redémarre le serveur avant cette phase.');
    process.exit(3);
  }

  let resetAt = 0;
  let listenMs = 25000;
  const reset = () => { const out = rcon('leqg reset confirmer'); resetAt = Date.now(); console.log('> leqg reset confirmer\n' + out.trim()); };
  let nouveau = null;
  let heroes = null;
  if (phase === 'chapitre') {
    rcon('leqg chapitre 1 silencieux');
    await sleep(1000);
    console.log('> leqg chapitre 4\n' + rcon('leqg chapitre 4').trim());
    await sleep(2000);
    reset();
  } else if (phase === 'rite') {
    console.log('> leqg requete rite\n' + rcon('leqg requete rite').trim());
    await sleep(1500);
    reset();
  } else if (phase === 'victoire') {
    rcon('leqg chapitre 5 silencieux');
    await sleep(1500);
    const won = rcon('leqg victoire');
    console.log('> leqg victoire\n' + won.trim());
    heroes = (won.match(/Gravés? au Hall des héros : ([^\n]*)/) || [0, ''])[1].trim();
    check('leqg victoire : la réponse donne les héros gravés', heroes.length > 0, won.trim());
    await sleep(2000);
    reset();
    listenMs = 35000;
  } else if (phase === 'arrivee') {
    const name = 'Nouveau' + String(Date.now() % 10000);
    nouveau = createBot(name);
    listen(nouveau, log);
    await waitSpawn(nouveau);
    await sleep(1000);
    reset();
  } else {
    console.log('phase inconnue : ' + phase);
    process.exit(2);
  }

  await sleep(listenMs);
  const after = log.filter((e) => e.t >= resetAt);
  for (const e of log.filter((x) => x.t >= resetAt - 15000)) {
    if (process.env.VERBOSE || e.t >= resetAt) {
      console.log(`  ${e.t >= resetAt ? '+' : '-'}${(Math.abs(e.t - resetAt) / 1000).toFixed(1).padStart(5)} s [${e.who}] ${e.m}`);
    }
  }
  const leaks = after.filter((e) => !ALLOWED.some((re) => re.test(e.m)));
  check('la remise à zéro est annoncée', after.some((e) => RESET_LINE.test(e.m)));
  check(`rien de l'ancienne partie n'est raconté après la remise à zéro (${phase})`, leaks.length === 0,
    leaks.map((e) => `[${e.who}] ${e.m}`).join(' ⏎ ').slice(0, 900));
  if (heroes) {
    const hall = displayText('affichage:hall');
    check('Hall pendant la remise à zéro : la nouvelle aventure, et les héros de la partie gagnée',
      hall !== null && /Une toute nouvelle aventure commence\nau redémarrage du serveur/.test(hall) &&
        heroes.split(', ').every((h) => new RegExp('Héros de la partie précédente :[^]*' + h).test(hall)) && !/soyez les premiers/.test(hall),
      `${JSON.stringify(hall)} (héros : ${heroes})`);
  }
  if (nouveau) {
    const mine = after.filter((e) => e.who === nouveau.username);
    check('le nouveau venu reçoit l\'accueil « remise à zéro »', mine.some((e) => /La partie vient d'être remise à zéro : une toute nouvelle aventure/.test(e.m)),
      mine.map((e) => e.m).join(' ⏎ ').slice(0, 400));
    check('le nouveau venu ne reçoit ni le récit de l\'Éveil ni l\'offrande', !mine.some((e) => /offrande|Clic droit sur le Cœur|Voir l'offrande/i.test(e.m)));
  }
  temoin.quit();
  if (nouveau) nouveau.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2); });
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 150000);
