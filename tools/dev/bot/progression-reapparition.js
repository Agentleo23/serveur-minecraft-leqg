// Récompenses mises de côté et écran de mort (module progression). Un joueur est tué, quitte depuis l'écran de mort,
// un Rite est accompli pendant son absence (sa part est mise de côté), puis il revient directement sur l'écran de
// mort. Sa part ne doit arriver qu'à sa réapparition, une seule fois, avec « Pendant ton absence… », après le
// message de transparence et l'accueil :
//   lent     : 3 min 30 sur l'écran de mort (plus que les 3 minutes de nouveaux essais), puis il réapparaît : sa part
//              arrive environ 1 s après la réapparition ;
//   rapide   : il réapparaît au bout de 10 s ;
//   aussitot : il réapparaît au bout d'une seconde, avant l'heure de la remise (5 s après la connexion) : elle arrive
//              à cette heure-là, après l'accueil ;
//   reparti  : il quitte encore depuis l'écran de mort, revient (toujours mort), puis réapparaît : rien n'est perdu ;
//   arret-avant / arret-apres : il attend sur l'écran de mort quand le serveur s'arrête (« stop » envoyé par le
//              script) ; après le redémarrage, il revient et réapparaît : sa part arrive, une seule fois.
// Ensuite, à chaque fois : rien de plus, ni 10 s après, ni après une nouvelle mort, ni à la reconnexion.
// Chaque scénario accomplit un Rite (leqg requete rite puis skip) : 4 au plus par partie (chapitres I à IV), sur un
// monde neuf de préférence (le script ne remet rien en place).
// Usage : PORT=25694 RCON=25794 node progression-reapparition.js [rapide|aussitot|reparti|lent|tout|arret-avant|arret-apres]
//         (tout = rapide, aussitot, reparti puis lent ; défaut : tout). SERVER_LOG=<dossier>/server.log (facultatif) :
//         vérifie aussi la ligne de débogage de la remise à la réapparition et l'absence d'erreur du module.
// Le bot est créé avec respawn: false et réapparaît lui-même (bot.respawn()), comme un vrai joueur.
const fs = require('fs');
const mineflayer = require('mineflayer');
const L = require('./brume-lib');
const { rcon, check, summary, sleep } = L;

const PORT = parseInt(process.env.PORT || '25612');
const phase = process.argv[2] || 'tout';
const NAMES = { lent: 'Lent', rapide: 'Rapide', aussitot: 'Aussitot', reparti: 'Reparti', 'arret-avant': 'Arret', 'arret-apres': 'Arret' };
const logStart = process.env.SERVER_LOG && fs.existsSync(process.env.SERVER_LOG) ? fs.statSync(process.env.SERVER_LOG).size : 0;

/** Bot qui reste sur l'écran de mort tant qu'on ne le fait pas réapparaître ; chaque message est daté (ms). */
function connect (name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: '1.20.4', auth: 'offline', respawn: false });
  bot.timed = [];
  bot.on('messagestr', (m, pos) => {
    if (pos === 'game_info') return;
    bot.timed.push({ t: Date.now(), m });
    if (process.env.VERBOSE) console.log(`   [${name}] ${m}`);
  });
  bot.on('kicked', (r) => console.log(`(${name} expulsé : ${JSON.stringify(r).slice(0, 120)})`));
  bot.on('error', (e) => console.log(`(${name} : ${e.message})`));
  return bot;
}

/**
 * Connecté et dans le monde : vivant (« spawn ») ou directement sur l'écran de mort (« death » : mineflayer n'émet
 * pas « spawn » quand la première santé reçue vaut 0).
 */
function spawned (bot, timeout = 30000) {
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => reject(new Error('pas d\'apparition')), timeout);
    const done = () => { clearTimeout(t); resolve(); };
    bot.once('spawn', done);
    bot.once('death', done);
  });
}

async function quit (bot) {
  const ended = new Promise((resolve) => bot.once('end', resolve));
  bot.quit();
  await Promise.race([ended, sleep(4000)]);
  await sleep(800);
}

const ABSENCE = /Pendant ton absence, les Gardiens t'ont mis ceci de côté/;
const REMISE = /Les Gardiens te remettent : (.*)/;
const count = (bot, re, since = 0) => bot.timed.filter((e) => e.t >= since && re.test(e.m)).length;
const first = (bot, re) => bot.timed.find((e) => re.test(e.m));
const last = (bot, n = 4) => bot.timed.slice(-n).map((e) => e.m.slice(0, 110)).join(' ⏎ ');

/** Côté serveur : santé du joueur (0 = écran de mort) et objets de son inventaire. */
function health (name) {
  const m = rcon(`data get entity ${name} Health`).match(/: (-?[\d.]+)f/);
  return m ? parseFloat(m[1]) : NaN;
}
function inventory (name) {
  // une case à la fois : la réponse de « data get » est tronquée (« ... ») quand elle est longue
  const cmds = [];
  for (let i = 0; i < 41; i++) cmds.push(`data get entity ${name} Inventory[${i}]`);
  const out = rcon(...cmds);
  let total = 0;
  const items = [];
  for (const line of out.split('\n').filter((l) => /entity data: \{/.test(l))) {
    const id = (line.match(/id: "minecraft:([a-z_]+)"/) || [0, '?'])[1];
    const n = parseInt((line.match(/count: (\d+)/) || [0, '1'])[1]);
    total += n;
    items.push(`${id} ×${n}`);
  }
  return { total, raw: items.length ? items.join(', ') : 'vide' };
}
/** Somme des quantités annoncées dans « Les Gardiens te remettent : 8 × …, 3 × … ». */
function announced (msg) {
  let n = 0;
  for (const m of msg.matchAll(/(\d+) × /g)) n += parseInt(m[1]);
  return n;
}

/** Le joueur est connu (premier passage), puis il meurt et quitte depuis l'écran de mort ; un Rite est accompli. */
async function prepare (name) {
  rcon('leqg debug progression on');
  let bot = connect(name);
  await spawned(bot);
  await sleep(7000); // accueil, et part des Rites déjà accomplis pour un nouveau venu
  rcon(`gamemode survival ${name}`, `clear ${name}`, `xp set ${name} 0 points`, `effect clear ${name}`);
  await sleep(500);
  rcon(`kill ${name}`); // inventaire vide : pas de tombe ni de boussole GravesX
  await sleep(2000);
  check(`${name} : sur l'écran de mort`, bot.health === 0 || health(name) === 0, `santé ${health(name)}`);
  await quit(bot);
  const ch = (rcon('leqg chapitre').match(/Chapitre actuel : ([IVX]+)/) || [0, '?'])[1];
  rcon('leqg requete rite');
  await sleep(1500);
  const skip = rcon('leqg requete skip');
  await sleep(2500);
  const ch2 = (rcon('leqg chapitre').match(/Chapitre actuel : ([IVX]+)/) || [0, '?'])[1];
  check(`Rite du chapitre ${ch} accompli pendant son absence (→ chapitre ${ch2})`, ch2 !== ch && /validée/.test(skip), skip.trim());
  const diag = rcon('leqg diag progression');
  check('leqg diag : récompenses de Rite mises de côté', /Récompenses de Rite mises de côté pour \d+ joueurs? : remises à (son|leur) retour/.test(diag),
    (diag.match(/Récompenses de Rite[^\n]*/) || ['(ligne absente)'])[0]);
  check('leqg diag : sans « (s) »', !/\(s\)/.test(diag), (diag.match(/[^\n]*\(s\)[^\n]*/) || [''])[0]);
  // retour, directement sur l'écran de mort
  bot = connect(name);
  await spawned(bot);
  bot.joinedAt = Date.now();
  await sleep(1500);
  check(`${name} revient sur l'écran de mort`, health(name) === 0, `santé ${health(name)}`);
  return bot;
}

/** Il réapparaît ; sa part doit arriver une fois. {@code expectDelay} = délai attendu après la réapparition (ms). */
async function respawnAndCheck (bot, label, { minDelay, maxDelay, joinSlot = false }) {
  const name = bot.username;
  const before = count(bot, ABSENCE);
  check(`${label} : rien de remis sur l'écran de mort`, before === 0 && inventory(name).total === 0, `${before} message(s) ; ${inventory(name).raw}`);
  const t0 = Date.now();
  const back = new Promise((resolve) => { bot.once('respawn', resolve); bot.once('spawn', resolve); });
  bot.respawn();
  await Promise.race([back, sleep(5000)]);
  await sleep(joinSlot ? 7000 : 5000);
  const absence = first(bot, ABSENCE);
  const remise = first(bot, REMISE);
  const delay = absence ? absence.t - t0 : null;
  check(`${label} : « Pendant ton absence… » une seule fois`, count(bot, ABSENCE) === 1 && count(bot, REMISE) === 1, last(bot, 6));
  if (joinSlot) {
    const sinceJoin = absence ? (absence.t - bot.joinedAt) / 1000 : null;
    const welcome = bot.timed.find((e) => /Chapitre [IVX]+ — /.test(e.m));
    const transp = bot.timed.find((e) => /Vocal de proximité actif/.test(e.m));
    check(`${label} : remise à l'heure prévue (≈ 5 s après la connexion), pas à la réapparition`, sinceJoin !== null && sinceJoin >= 4 && sinceJoin <= 8,
      `${sinceJoin} s après la connexion, ${delay} ms après la réapparition`);
    check(`${label} : après le message de transparence et l'accueil`, absence && welcome && transp && transp.t < absence.t && welcome.t < absence.t,
      `transparence ${transp ? transp.t - bot.joinedAt : '?'} ms, accueil ${welcome ? welcome.t - bot.joinedAt : '?'} ms, remise ${absence ? absence.t - bot.joinedAt : '?'} ms`);
  } else {
    check(`${label} : remise juste après la réapparition`, delay !== null && delay >= minDelay && delay <= maxDelay, `${delay} ms`);
  }
  const inv = inventory(name);
  const want = remise ? announced(remise.m) : -1;
  check(`${label} : objets bien reçus (${want})`, want > 0 && inv.total === want, `${remise ? remise.m : '?'} ; inventaire ${inv.total} : ${inv.raw}`);
  // rien de plus : ni plus tard, ni après une nouvelle mort, ni à la reconnexion
  await sleep(10000);
  check(`${label} : rien de plus 10 s après`, count(bot, ABSENCE) === 1 && count(bot, REMISE) === 1);
  rcon(`kill ${name}`);
  await sleep(2000);
  bot.respawn();
  await sleep(4000);
  check(`${label} : rien de plus après une nouvelle mort`, count(bot, ABSENCE) === 1 && count(bot, REMISE) === 1, last(bot, 3));
  await quit(bot);
  const again = connect(name);
  await spawned(again);
  await sleep(8000);
  check(`${label} : rien de plus à la reconnexion`, count(again, ABSENCE) === 0 && count(again, REMISE) === 0, last(again, 3));
  await quit(again);
}

async function lent () {
  const bot = await prepare(NAMES.lent);
  console.log('… 3 min 30 sur l\'écran de mort');
  for (let i = 0; i < 7; i++) {
    await sleep(30000);
    if (count(bot, ABSENCE) > 0) break;
  }
  await respawnAndCheck(bot, 'lent (3 min 30)', { minDelay: 300, maxDelay: 4000 });
}

async function rapide () {
  const bot = await prepare(NAMES.rapide);
  await sleep(8500); // ≈ 10 s après la connexion
  await respawnAndCheck(bot, 'rapide (10 s)', { minDelay: 0, maxDelay: 4000 });
}

async function aussitot () {
  rcon('leqg debug progression on');
  const bot = await prepare(NAMES.aussitot); // (déjà 1,5 s depuis la connexion)
  await respawnAndCheck(bot, 'aussitôt (1,5 s)', { joinSlot: true });
}

async function reparti () {
  let bot = await prepare(NAMES.reparti);
  await sleep(8000);
  check('reparti : rien de remis sur l\'écran de mort', count(bot, ABSENCE) === 0 && inventory(bot.username).total === 0);
  await quit(bot); // il repart encore depuis l'écran de mort : sa part attend sa prochaine connexion
  await sleep(2000);
  bot = connect(NAMES.reparti);
  await spawned(bot);
  bot.joinedAt = Date.now();
  await sleep(7000);
  check('reparti : toujours sur l\'écran de mort au retour', health(bot.username) === 0, `santé ${health(bot.username)}`);
  await respawnAndCheck(bot, 'reparti puis revenu', { minDelay: 0, maxDelay: 4000 });
}

async function arretAvant () {
  const bot = await prepare(NAMES['arret-avant']);
  await sleep(8000);
  check('arrêt : rien de remis sur l\'écran de mort', count(bot, ABSENCE) === 0 && inventory(bot.username).total === 0);
  rcon('leqg save');
  console.log('arrêt du serveur, le joueur sur l\'écran de mort ; redémarre-le puis lance « arret-apres »');
  const ended = new Promise((resolve) => bot.once('end', resolve));
  try { rcon('stop'); } catch (e) { /* le serveur coupe la connexion RCON en s'arrêtant */ }
  await Promise.race([ended, sleep(20000)]);
}

async function arretApres () {
  rcon('leqg debug progression on'); // (le débogage ne survit pas au redémarrage)
  const bot = connect(NAMES['arret-apres']);
  await spawned(bot);
  bot.joinedAt = Date.now();
  await sleep(7000);
  check('après le redémarrage : toujours sur l\'écran de mort', health(bot.username) === 0, `santé ${health(bot.username)}`);
  await respawnAndCheck(bot, 'après un arrêt du serveur', { minDelay: 0, maxDelay: 4000 });
}

function serverLog () {
  if (!process.env.SERVER_LOG) return;
  const log = fs.readFileSync(process.env.SERVER_LOG, 'utf8').slice(logStart);
  if (phase !== 'arret-avant' && phase !== 'aussitot') {
    check('journal : remise à la réapparition', /réapparaît : ses récompenses mises de côté lui sont remises dans 1\.0 s/.test(log));
  }
  const errors = log.split('\n').filter((l) => /\[LEQG\]/.test(l) && /(ERROR|Exception|Erreur \()/.test(l));
  check('journal : aucune erreur de LEQG', errors.length === 0, errors.slice(0, 3).join(' | '));
}

(async () => {
  try {
    if (phase === 'tout') {
      await rapide();
      await aussitot();
      await reparti();
      await lent();
    } else if (phase === 'rapide') await rapide();
    else if (phase === 'aussitot') await aussitot();
    else if (phase === 'reparti') await reparti();
    else if (phase === 'lent') await lent();
    else if (phase === 'arret-avant') await arretAvant();
    else if (phase === 'arret-apres') await arretApres();
    else throw new Error('phase inconnue : ' + phase);
    if (phase !== 'arret-avant') serverLog();
  } catch (e) {
    check('scénario sans erreur', false, e.stack);
  }
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 900000);
