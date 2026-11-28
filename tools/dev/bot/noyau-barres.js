// Priorité des barres d'action (noyau, fr.leqg.core.ActionBars) mesurée EN JEU.
// Un admin (op) en /ecoute allume et éteint son talkie-walkie (message réservé 2,5 s dans la barre d'action) pendant
// qu'un autre joueur parle au micro (faux client SVC).
//  A. sans autre message : l'indicateur montre vite qui commence / arrête de parler ;
//  B. talkie-walkie seul : l'indicateur ne revient pas avant ~2,5 s après le dernier message du talkie ;
//  C. talkie-walkie + quelqu'un qui parle (l'indicateur change de contenu) : même règle.
// Usage : PORT=25681 RCON=25781 node noyau-barres.js <fichier-trames-opus>
//   (trames : voice-e2e/build.sh puis « OpusTool gen <fichier> 100 », voir docs/dev/TESTING.md)
const fs = require('fs');
const L = require('./bot-lib');
const { SvcClient } = require('./svc-client');
const { rcon, check, createBot, waitSpawn, sleep } = L;

const FRAMES = process.argv[2];
/** Durée de réservation de la barre par un message du talkie-walkie (VoiceModule.RADIO_HOLD_MS). */
const HOLD = 2500;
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
const isRadio = (m) => /Talkie-walkie/.test(m) && !/coute/.test(m);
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

/** Pour chaque indicateur reçu : temps écoulé depuis le dernier message du talkie (null si aucun avant). */
function indicatorGaps (entries) {
  const gaps = [];
  let lastRadio = null;
  for (const e of entries) {
    if (isRadio(e.m)) lastRadio = e.t;
    else if (isIndicator(e.m) && lastRadio !== null) gaps.push({ gap: e.t - lastRadio, e });
  }
  return gaps;
}

/** Allume puis éteint le talkie-walkie (deux messages de barre d'action, à ms d'écart). */
async function toggleRadio (bot, ms) {
  bot.chat('/radio on');
  await sleep(ms);
  bot.chat('/radio off');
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
  rcon(`op ${ADMIN}`, `gamemode creative ${ADMIN}`, `gamemode creative ${TALK}`, `clear ${ADMIN}`,
    `radio donner ${ADMIN} 3`);
  await sleep(1500);
  const radio = admin.inventory.items().find((i) => i.name === 'echo_shard');
  if (radio) await admin.equip(radio, 'hand');
  await sleep(800);

  const frames = readFrames(FRAMES);
  const svc = new SvcClient(talker, { log: (m) => { if (process.env.VERBOSE) console.log('  [svc] ' + m) } });
  await svc.connect();
  await sleep(1500);
  const vinfo = rcon('leqg voix info');
  check('le bavard est connecté au vocal (faux client SVC)', /1 connecté au vocal/.test(vinfo), (vinfo.match(/Joueurs : .*/) || [''])[0]);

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

  // ── B. talkie-walkie seul ──
  t0 = Date.now();
  const b0 = log.length;
  await toggleRadio(admin, 1200);
  await sleep(6000);
  const phaseB = log.slice(b0);
  console.log('   B : ' + phaseB.map(fmt).join(' || '));
  const gapsB = indicatorGaps(phaseB);
  check('B : un message du talkie-walkie s\'affiche', phaseB.some((e) => isRadio(e.m)));
  check(`B : l'indicateur ne revient jamais avant la fin de la réservation (${HOLD} ms, à 200 ms près)`,
    gapsB.length > 0 && gapsB.every((g) => g.gap >= HOLD - 200), gapsB.map((g) => g.gap + ' ms').join(', ') || 'pas revenu');
  check('B : puis l\'indicateur revient (≤ 3,6 s après le dernier message du talkie)',
    gapsB.length > 0 && gapsB[0].gap <= 3600, gapsB.length ? gapsB[0].gap + ' ms' : 'pas revenu');

  // ── C. talkie-walkie + quelqu'un qui parle (le contenu de l'indicateur change pendant le message) ──
  await sleep(2000);
  t0 = Date.now();
  const c0 = log.length;
  const toggling = toggleRadio(admin, 1200);
  await sleep(300);
  seq = await talk(svc, frames, 2000, seq); // il commence à parler pendant que le message du talkie s'affiche
  await toggling;
  await sleep(5000);
  const phaseC = log.slice(c0);
  console.log('   C : ' + phaseC.map(fmt).join(' || '));
  const gapsC = indicatorGaps(phaseC);
  check('C : un message du talkie-walkie s\'affiche', phaseC.some((e) => isRadio(e.m)));
  check(`C : même quand l'indicateur change (🎙), il attend la fin de la réservation (${HOLD} ms, à 200 ms près)`,
    gapsC.length > 0 && gapsC.every((g) => g.gap >= HOLD - 200), gapsC.map((g) => g.gap + ' ms').join(', ') || 'pas revenu');

  admin.chat('/ecoute off');
  await sleep(500);
  rcon(`deop ${ADMIN}`);
  svc.close && svc.close();
  const failed = L.summary();
  admin.quit(); talker.quit();
  setTimeout(() => process.exit(failed ? 1 : 0), 500);
})();
setTimeout(() => { console.log('TIMEOUT GLOBAL'); L.summary(); process.exit(4) }, 3 * 60 * 1000);
