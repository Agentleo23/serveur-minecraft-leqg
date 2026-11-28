// Premières offrandes du chapitre I (module progression) : ni l'offrande ni ses relances (admin ou joueur, par le
// menu du Cœur) ne demandent un objet marqué « selon-biome: oui » dans chapitres.yml (sable, canne à sucre,
// fleurs…), tant que « reglages > offrandes > premieres-sans-biome » (2) offrandes ne sont pas remplies ; ensuite ces
// objets reviennent. Le scénario repasse au chapitre I (offrande 1/8) par RCON.
// Usage : PORT=25682 RCON=25782 node progression-premieres.js
const fs = require('fs');
const path = require('path');
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary, Vec3 } = L;

const NAME = process.env.BOT || 'Premier';
const YML = path.join(__dirname, '..', '..', '..', 'plugin', 'src', 'main', 'resources', 'chapitres.yml');

/** Objets du pool du chapitre I marqués « selon-biome: oui » (lus dans le chapitres.yml du dépôt). */
function flaggedChapterOne () {
  const text = fs.readFileSync(YML, 'utf8');
  const start = text.indexOf('\n  1:\n');
  const end = text.indexOf('\n  2:\n');
  const out = new Set();
  for (const l of text.slice(start, end).split('\n')) {
    const m = l.match(/objet: "?([^"|,}]+)[^}]*selon-biome: oui/);
    if (m) out.add(m[1].trim());
  }
  return out;
}

function offering () {
  const out = rcon('leqg requete info');
  const specs = [...out.matchAll(/\d+\/\d+ \[([^\]|]+)(?:\|[^\]]*)?\]/g)].map((m) => m[1].trim());
  const step = (out.match(/— (Offrande \d+\/\d+)/) || [0, '?'])[1];
  return { specs, step };
}

async function openCoeur (bot, coeur) {
  await bot.lookAt(coeur.offset(0.5, 0.5, 0.5));
  await sleep(300);
  const opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.activateBlock(bot.blockAt(coeur));
  const w = await Promise.race([opened, sleep(4000).then(() => null)]);
  await sleep(400);
  return w;
}

(async () => {
  const FLAGGED = flaggedChapterOne();
  console.log('chapitre I, objets « selon-biome » :', [...FLAGGED].join(', '));
  check('chapitres.yml : des objets du chapitre I sont marqués', FLAGGED.has('GLASS') && FLAGGED.has('SUGAR_CANE'), [...FLAGGED].join(' '));
  const bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(6500); // part éventuelle des rites déjà accomplis (nouveau venu)
  const m = rcon('leqg sanctuaire info').match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  const [cx, fy, cz] = [parseInt(m[1]), parseInt(m[2]), parseInt(m[3])];
  const coeur = new Vec3(cx, fy + 2, cz - 6);
  rcon('leqg debug progression on', 'leqg victoire annuler', `gamemode survival ${NAME}`, `clear ${NAME}`,
    'leqg chapitre 2 silencieux', 'leqg chapitre 1 silencieux', `tp ${NAME} ${cx + 0.5} ${fy + 1} ${cz - 2.5} 180 0`);
  await sleep(2500);

  const tally = (label, n, rerollFn) => {
    const seen = new Set();
    let bad = [];
    for (let i = 0; i < n; i++) {
      const o = offering();
      o.specs.forEach((s) => seen.add(s));
      bad = bad.concat(o.specs.filter((s) => FLAGGED.has(s)));
      rerollFn();
    }
    return { seen, bad };
  };

  // 1) offrande 1/8 : 40 relances admin
  let o = offering();
  check('chapitre I, offrande 1/8', o.step === 'Offrande 1/8', o.step);
  let r = tally('1/8 admin', 40, () => rcon('leqg requete reroll'));
  check('offrande 1/8 : aucun objet « selon-biome » en 40 tirages', r.bad.length === 0, `vus : ${[...r.seen].join(' ')} ; interdits : ${r.bad.join(' ')}`);

  // 2) offrande 1/8 : relances du joueur (2 par offrande, confirmées par un second clic), 10 fois
  const playerSeen = new Set();
  const playerBad = [];
  let rerolls = 0;
  for (let k = 0; k < 10; k++) {
    rcon('leqg requete reroll'); // nouvelle offrande : ses 2 relances sont disponibles
    for (let j = 0; j < 2; j++) {
      const w = await openCoeur(bot, coeur);
      if (!w) continue;
      bot.inbox.length = 0;
      await bot.clickWindow(53, 0, 0);
      await sleep(350);
      await bot.clickWindow(53, 0, 0);
      await sleep(700);
      if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
      await sleep(300);
      if (bot.inbox.some((x) => /a relancé l'offrande/.test(x))) rerolls++;
      const now = offering();
      now.specs.forEach((s) => playerSeen.add(s));
      playerBad.push(...now.specs.filter((s) => FLAGGED.has(s)));
    }
  }
  check('relances du joueur faites', rerolls >= 18, `${rerolls}/20`);
  check('offrande 1/8 : aucun objet « selon-biome » après les relances du joueur', playerBad.length === 0,
    `vus : ${[...playerSeen].join(' ')} ; interdits : ${playerBad.join(' ')}`);

  // 3) offrande 2/8 : toujours rien
  rcon('leqg requete skip sans-lueurs');
  await sleep(1000);
  o = offering();
  check('offrande 2/8', o.step === 'Offrande 2/8', o.step);
  r = tally('2/8 admin', 40, () => rcon('leqg requete reroll'));
  check('offrande 2/8 : aucun objet « selon-biome » en 40 tirages', r.bad.length === 0, `interdits : ${r.bad.join(' ')}`);

  // 4) offrande 3/8 : ces objets reviennent
  rcon('leqg requete skip sans-lueurs');
  await sleep(1000);
  o = offering();
  check('offrande 3/8', o.step === 'Offrande 3/8', o.step);
  r = tally('3/8 admin', 60, () => rcon('leqg requete reroll'));
  check('offrande 3/8 : les objets « selon-biome » reviennent', r.bad.length > 0, `vus : ${[...new Set(r.bad)].join(' ')}`);

  rcon(`clear ${NAME}`);
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 300000);
