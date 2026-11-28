// Priorité des barres d'action (noyau, fr.leqg.core.ActionBars) mesurée EN JEU.
// Un admin (op) en /ecoute marche dans la Brume pendant qu'un autre joueur parle au micro (faux client SVC).
//  A. sans autre message : l'indicateur montre vite qui commence / arrête de parler ;
//  B. Brume seule : l'indicateur ne revient pas avant 2,5 s après le dernier message de la Brume ;
//  C. Brume + quelqu'un qui parle (l'indicateur change de contenu) : même règle.
// Usage : PORT=25661 RCON=25761 node noyau-barres.js <x-bord-est> <z> <y-sol> <fichier-trames-opus>
//   x-bord-est = première colonne de blocs DANS la Brume à l'est (zone libre à l'ouest), z = rangée de test.
const fs = require('fs');
const L = require('./brume-lib');
const { SvcClient } = require('./svc-client');
const { rcon, check, createBot, waitSpawn, sleep, Vec3 } = L;

const EDGE = parseInt(process.argv[2] || '-480');
const Z = parseInt(process.argv[3] || '200');
const Y = parseInt(process.argv[4] || '72');
const FRAMES = process.argv[5];
const ADMIN = 'AdminBarres';
const TALK = 'Bavard';

function readFrames (file) {
  const b = fs.readFileSync(file);
  const n = b.readInt32BE(0);
  const frames = [];
  let o = 4;
  for (let i = 0; i < n; i++) { const len = b.readInt32BE(o); o += 4; frames.push(b.subarray(o, o + len)); o += len }
  return frames;
}

const log = [];
let t0 = Date.now();
const isBrume = (m) => /Brume/.test(m) && !/coute/.test(m);
const isIndicator = (m) => /coute/.test(m);
const fmt = (e) => `+${e.t - t0}ms ${e.m.slice(0, 60)}`;

/** Parle au micro pendant ms (trames de 20 ms, en boucle sur le fichier). */
async function talk (svc, frames, ms, seq) {
  const end = Date.now() + ms;
  let i = 0;
  while (Date.now() < end) {
    svc.sendMic(frames[i % frames.length], seq++);
    i++;
    await sleep(20);
  }
  return seq;
}

/** Pour chaque indicateur reçu : temps écoulé depuis le dernier message de la Brume (null si aucun avant). */
function indicatorGaps (entries) {
  const gaps = [];
  let lastBrume = null;
  for (const e of entries) {
    if (isBrume(e.m)) lastBrume = e.t;
    else if (isIndicator(e.m) && lastBrume !== null) gaps.push({ gap: e.t - lastBrume, e });
  }
  return gaps;
}

async function walkEast (bot, ms) {
  const target = new Vec3(EDGE + 40, Y + 1.6, Z + 0.5);
  await bot.lookAt(target, true);
  bot.setControlState('forward', true);
  bot.setControlState('sprint', true);
  const end = Date.now() + ms;
  while (Date.now() < end) { await bot.lookAt(target, true); await sleep(50) }
  bot.clearControlStates();
}

(async () => {
  const admin = createBot(ADMIN);
  await waitSpawn(admin);
  const talker = createBot(TALK);
  await waitSpawn(talker);
  await sleep(1500);
  admin._client.on('action_bar', (d) => {
    try {
      const ChatMessage = require('prismarine-chat')(admin.registry);
      log.push({ t: Date.now(), m: ChatMessage.fromNotch(d.text).toString() });
    } catch (e) { log.push({ t: Date.now(), m: '?' }) }
  });
  // piste d'essai : sol de grès de part et d'autre du bord est, air au-dessus
  rcon(`fill ${EDGE - 14} ${Y} ${Z - 2} ${EDGE + 12} ${Y} ${Z + 2} minecraft:sandstone`,
    `fill ${EDGE - 14} ${Y + 1} ${Z - 2} ${EDGE + 12} ${Y + 6} ${Z + 2} minecraft:air`,
    `op ${ADMIN}`, `gamemode survival ${ADMIN}`, `gamemode survival ${TALK}`,
    `effect give ${ADMIN} minecraft:resistance infinite 255 true`, `effect give ${ADMIN} minecraft:saturation infinite 255 true`,
    `tp ${TALK} ${EDGE - 20} ${Y + 1} ${Z + 6}`);
  const startX = EDGE - 10.5;
  rcon(`tp ${ADMIN} ${startX} ${Y + 1} ${Z + 0.5} -90 0`);
  await sleep(1500);

  const frames = readFrames(FRAMES);
  const svc = new SvcClient(talker, { log: (m) => { if (process.env.VERBOSE) console.log('  [svc] ' + m) } });
  await svc.connect();
  await sleep(1500);
  const vinfo = rcon('leqg voix info');
  check('le bavard est connecté au vocal (faux client SVC)', /1 connecté\(s\) au vocal/.test(vinfo), (vinfo.match(/Joueurs : .*/) || [''])[0]);

  admin.chat('/ecoute');
  await sleep(3000);
  check('écoute : l\'indicateur 🎧 est affiché', log.some((e) => isIndicator(e.m)), log.slice(-1).map(fmt).join(''));

  // ── A. sans autre message : qui parle, tout de suite ──
  t0 = Date.now();
  let seq = 1;
  const a0 = log.length;
  seq = await talk(svc, frames, 2500, seq);
  const tStop = Date.now();
  await sleep(2500);
  const phaseA = log.slice(a0);
  const firstTalk = phaseA.find((e) => isIndicator(e.m) && e.m.includes(TALK));
  const backQuiet = phaseA.find((e) => e.t > tStop && isIndicator(e.m) && !e.m.includes(TALK));
  console.log('   A : ' + phaseA.map(fmt).join(' || '));
  check('A : « 🎙 Bavard » apparaît vite quand il parle (≤ 800 ms)', firstTalk && firstTalk.t - t0 <= 800,
    firstTalk ? `${firstTalk.t - t0} ms` : 'jamais');
  check('A : son nom disparaît vite quand il se tait (≤ 1200 ms)', backQuiet && backQuiet.t - tStop <= 1200,
    backQuiet ? `${backQuiet.t - tStop} ms` : 'jamais');

  // ── B. Brume seule ──
  t0 = Date.now();
  const b0 = log.length;
  await walkEast(admin, 2500);
  await sleep(6000);
  const phaseB = log.slice(b0);
  console.log('   B : ' + phaseB.map(fmt).join(' || '));
  const gapsB = indicatorGaps(phaseB);
  check('B : un message de la Brume s\'affiche', phaseB.some((e) => isBrume(e.m)));
  check('B : l\'indicateur ne revient jamais moins de 2,5 s après un message de la Brume',
    gapsB.length > 0 && gapsB.every((g) => g.gap >= 2500), gapsB.map((g) => g.gap + ' ms').join(', ') || 'pas revenu');
  check('B : puis l\'indicateur revient (≤ 3,6 s après le dernier message de la Brume)',
    gapsB.length > 0 && gapsB[0].gap <= 3600, gapsB.length ? gapsB[0].gap + ' ms' : 'pas revenu');

  // ── C. Brume + quelqu'un qui parle (le contenu de l'indicateur change pendant le message) ──
  rcon(`tp ${ADMIN} ${startX} ${Y + 1} ${Z + 0.5} -90 0`);
  await sleep(4000);
  t0 = Date.now();
  const c0 = log.length;
  const walking = walkEast(admin, 2500);
  await sleep(600);
  seq = await talk(svc, frames, 2000, seq); // il commence à parler pendant que la Brume s'affiche
  await walking;
  await sleep(5000);
  const phaseC = log.slice(c0);
  console.log('   C : ' + phaseC.map(fmt).join(' || '));
  const gapsC = indicatorGaps(phaseC);
  check('C : un message de la Brume s\'affiche', phaseC.some((e) => isBrume(e.m)));
  check('C : même quand l\'indicateur change (🎙), il attend 2,5 s après la Brume',
    gapsC.length > 0 && gapsC.every((g) => g.gap >= 2500), gapsC.map((g) => g.gap + ' ms').join(', ') || 'pas revenu');

  admin.chat('/ecoute off');
  await sleep(500);
  rcon(`deop ${ADMIN}`);
  svc.close && svc.close();
  const failed = L.summary();
  admin.quit(); talker.quit();
  setTimeout(() => process.exit(failed ? 1 : 0), 500);
})();
setTimeout(() => { console.log('TIMEOUT GLOBAL'); L.summary(); process.exit(4) }, 3 * 60 * 1000);
