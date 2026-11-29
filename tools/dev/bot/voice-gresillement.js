// Grésillement de la radio (LEQG 2.1.0) de bout en bout, avec de faux clients Simple Voice Chat (svc-client.js).
// 3 bots sur le canal 7 : Emetteur (radio allumée en main), Ecoutant (radio allumée rangée, à 200 blocs) et Voisin
// (radio allumée rangée, à 3 blocs : il entend l'émetteur de vive voix, donc rien par la radio, « ignorer-si-proche »).
// Vérifié : le « kshh » d'ouverture arrive juste AVANT la première trame de voix et le « kshhhh » de fin juste APRÈS
// la dernière, sur le même canal, avec des numéros de séquence qui se suivent, puis le paquet vide de fin de flux ;
// décodés : la durée (4 trames = 80 ms, 10 trames = 200 ms), le niveau (≈ −21 dBFS), la bande 300–3 400 Hz, la
// décroissance ; fin de phrase par paquet vide (bouton relâché) ou par silence ; rien quand la radio de l'émetteur
// ou de l'auditeur est éteinte ; ni bips « ding » ni grésillement chez le Voisin ; le clic discret chez l'émetteur ;
// /leqg voix test (op) : le grésillement sur un canal à part, chez lui seulement.
// Usage : node voice-gresillement.js <port-jeu> <port-rcon> <dossier-de-travail> <classpath-OpusTool>
// Prérequis : comme voice-e2e.js (tone.opus dans le dossier de travail, voir docs/dev/TESTING.md, astuce 5).
const mineflayer = require('mineflayer');
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const { rcon } = require('./rcon-client');
const { SvcClient, nameUuid } = require('./svc-client');

const port = parseInt(process.argv[2] || '25615');
const rconPort = parseInt(process.argv[3] || '25715');
const work = process.argv[4] || '/tmp';
const opusCp = process.argv[5];
const N = { E: 'Emetteur', R: 'Ecoutant', P: 'Voisin' };
const OPEN = 4; // 80 ms (voix.yml : gresillement.ouverture-ms)
const CLOSE = 10; // 200 ms (gresillement.fermeture-ms)

const results = [];
function record(ok, name, detail) {
  results.push({ ok, name });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' — ' + detail : ''}`);
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function readFrames(file) {
  const b = fs.readFileSync(file);
  const n = b.readInt32BE(0);
  const frames = [];
  let o = 4;
  for (let i = 0; i < n; i++) { const len = b.readInt32BE(o); o += 4; frames.push(b.subarray(o, o + len)); o += len; }
  return frames;
}
function writeFrames(file, frames) {
  const parts = [Buffer.alloc(4)];
  parts[0].writeInt32BE(frames.length);
  for (const f of frames) { const l = Buffer.alloc(4); l.writeInt32BE(f.length); parts.push(l, f); }
  fs.writeFileSync(file, Buffer.concat(parts));
}
/** Décode des trames Opus (OpusTool stats) : échantillons, RMS, crête, part dans la bande, RMS de chaque trame. */
function stats(frames, name) {
  const file = path.join(work, name + '.opus');
  writeFrames(file, frames);
  const out = execFileSync('/opt/jdk25/bin/java', ['-cp', opusCp, 'OpusTool', 'stats', file], { encoding: 'utf8' })
    .split('\n').filter((l) => l.startsWith('STATS')).join('');
  const m = /echantillons=(\d+) rms=(-?[\d.]+)dBFS crete=([\d.]+) bande=([\d.]+)% bas=([\d.]+)% haut=([\d.]+)% trames=\[([^\]]*)\]/.exec(out);
  if (!m) return { out };
  return { out, samples: +m[1], rms: +m[2], peak: +m[3], band: +m[4], low: +m[5], high: +m[6],
    frames: m[7].trim().split(/\s+/).map(Number) };
}

async function makeBot(name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
  bot.messages = [];
  bot.soundsHeard = [];
  bot.on('messagestr', (m) => bot.messages.push(m));
  bot._client.on('packet', (data, meta) => {
    if (meta.name === 'entity_sound_effect' || meta.name === 'sound_effect') {
      bot.soundsHeard.push({ id: data.soundId, pitch: Math.round(data.pitch * 100) / 100, volume: Math.round(data.volume * 100) / 100 });
    }
  });
  bot.on('kicked', (k) => console.log('KICKED', name, JSON.stringify(k)));
  bot.on('error', (e) => console.log('ERROR', name, e.message));
  await new Promise((res) => bot.once('spawn', res));
  return bot;
}

let maxSendGap = 0;
async function speak(svc, frames, firstSeq, { endWithEmpty = false } = {}) {
  let last = Date.now();
  for (let i = 0; i < frames.length; i++) {
    svc.sendMic(frames[i], firstSeq + i);
    const now = Date.now();
    if (i > 0) maxSendGap = Math.max(maxSendGap, now - last);
    last = now;
    await sleep(20);
  }
  if (endWithEmpty) svc.sendMic(Buffer.alloc(0), firstSeq + frames.length);
  return firstSeq + frames.length + 1;
}

/** Analyse une transmission reçue par l'Ecoutant : ouverture, voix, fin, paquet vide. */
function checkTransmission(label, packets, voiceSent) {
  const sorted = packets.slice().sort((a, b) => a.seq - b.seq);
  const audio = sorted.filter((s) => s.data.length > 0);
  const empty = sorted.filter((s) => s.data.length === 0);
  record(empty.length === 1 && empty[0] === sorted[sorted.length - 1], `${label} : un paquet vide de fin de flux, en dernier`,
    `${empty.length} (pause d'envoi max du bot : ${maxSendGap} ms)`);
  const seqs = sorted.map((s) => s.seq);
  const consecutive = seqs.every((v, i) => i === 0 || v === seqs[i - 1] + 1);
  record(consecutive, `${label} : numéros de séquence qui se suivent (ouverture, voix, fin, fin de flux)`,
    `${seqs[0]}…${seqs[seqs.length - 1]} (${seqs.length} paquets)`);
  const voice = audio.length - OPEN - CLOSE;
  record(audio.length >= OPEN + CLOSE + voiceSent - 2 && audio.length <= OPEN + CLOSE + voiceSent,
    `${label} : ${OPEN} trames d'ouverture + la voix + ${CLOSE} trames de fin`, `${audio.length} trames (voix ${voice}/${voiceSent})`);
  const opening = audio.slice(0, OPEN);
  const voiceFrames = audio.slice(OPEN, audio.length - CLOSE);
  const closing = audio.slice(audio.length - CLOSE);
  // ordre d'arrivée : l'ouverture avant la première voix, la fin après la dernière voix
  const firstVoiceAt = Math.min(...voiceFrames.map((s) => s.at));
  const lastVoiceAt = Math.max(...voiceFrames.map((s) => s.at));
  record(opening.every((s) => s.at <= firstVoiceAt), `${label} : « kshh » reçu avant la première trame de voix`);
  record(closing.every((s) => s.at >= lastVoiceAt) && empty.every((s) => s.at >= Math.max(...closing.map((c) => c.at))),
    `${label} : « kshhhh » reçu après la dernière trame de voix, puis la fin de flux`,
    `${Math.min(...closing.map((s) => s.at)) - lastVoiceAt} ms après la dernière voix`);
  record(audio.every((s) => s.category === 'leqg_radio' && s.sender === packets[0].sender),
    `${label} : même canal, catégorie leqg_radio (curseur « Talkie-walkie » du mod)`);
  const o = stats(opening.map((s) => s.data), label.replace(/\W+/g, '_') + '-ouverture');
  const c = stats(closing.map((s) => s.data), label.replace(/\W+/g, '_') + '-fin');
  const v = stats(voiceFrames.map((s) => s.data), label.replace(/\W+/g, '_') + '-voix');
  console.log(`  ouverture : ${o.out}\n  fin       : ${c.out}\n  voix      : ${v.out}`);
  record(o.samples === OPEN * 960 && c.samples === CLOSE * 960, `${label} : durées décodées 80 ms et 200 ms`,
    `${o.samples} et ${c.samples} échantillons à 48 kHz`);
  const plateau = c.frames.slice(0, 2).reduce((a, b) => Math.max(a, b), -999);
  record(plateau > -26 && plateau < -16, `${label} : niveau du « kshhhh » ≈ −21 dBFS (volume 0,35)`, `${plateau} dBFS`);
  record(o.rms > -28 && o.rms < -16, `${label} : niveau du « kshh » d'ouverture`, `${o.rms} dBFS`);
  record(c.frames[c.frames.length - 1] < plateau - 20, `${label} : décroissance rapide (dernière trame bien plus faible)`,
    `${c.frames.join(' / ')} dBFS`);
  record(c.band > 85 && o.band > 85, `${label} : énergie dans la bande 300–3 400 Hz (comme l'effet radio)`,
    `fin ${c.band} %, ouverture ${o.band} % (bas ${c.low} %, haut ${c.high} %)`);
  record(c.peak < 0.99 && o.peak < 0.99, `${label} : aucun écrêtage`, `crête ${c.peak} / ${o.peak}`);
  record(v.band > 85 && v.rms > -40, `${label} : la voix passe toujours (effet radio)`, `${v.rms} dBFS, bande ${v.band} %`);
}

async function main() {
  const r = await rcon(rconPort, 'test');
  const frames = readFrames(path.join(work, 'tone.opus'));
  const bots = {};
  for (const k of Object.keys(N)) {
    bots[k] = await makeBot(N[k]);
    await sleep(300);
  }
  await sleep(1000);
  for (const k of Object.keys(N)) {
    await r.cmd(`gamemode creative ${N[k]}`);
    await r.cmd(`clear ${N[k]}`);
  }
  const spot = { E: [0.5, 0.5], P: [3.5, 0.5], R: [200.5, 0.5] };
  for (const k of Object.keys(spot)) await r.cmd(`tp ${N[k]} ${spot[k][0]} 140 ${spot[k][1]}`);
  await sleep(4000);
  for (const k of Object.keys(N)) await r.cmd(`radio donner ${N[k]} 7`);
  await sleep(800);
  for (const k of Object.keys(N)) bots[k].chat('/radio on');
  await sleep(500);
  bots.P.setQuickBarSlot(1);
  bots.R.setQuickBarSlot(1);
  await sleep(800);

  const svc = {};
  for (const k of Object.keys(N)) {
    svc[k] = new SvcClient(bots[k], { log: (m) => console.log(`  [svc ${N[k]}] ${m}`) });
    try { await svc[k].connect(); } catch (e) { console.log('ERREUR connexion vocale', N[k], e.message); }
  }
  await sleep(1500);
  let info = await r.cmd('leqg voix info');
  record((info.match(/✔ connecté/g) || []).length === 3, 'les 3 faux clients sont connectés au vocal');
  record(/Grésillement : ouverture 80 ms, fin 200 ms, volume 0\.35/.test(info), 'leqg voix info : grésillement réglé comme voix.yml',
    /Grésillement[^\n]*/.exec(info)?.[0]);

  const E = svc.E.uuid;
  const radioCh = nameUuid('leqg-radio:' + E);
  const mark = () => Object.fromEntries(Object.keys(svc).map((k) => [k, svc[k].sounds.length]));
  const since = (m, k) => svc[k].sounds.slice(m[k]);
  const soundMark = () => Object.fromEntries(Object.keys(bots).map((k) => [k, bots[k].soundsHeard.length]));

  // ── 1. une phrase de 40 trames, bouton relâché (paquet vide du client, comme un vrai push-to-talk) ──
  let m0 = mark();
  let s0 = soundMark();
  let seq = await speak(svc.E, frames.slice(0, 40), 1000, { endWithEmpty: true });
  await sleep(800);
  checkTransmission('bouton relâché', since(m0, 'R').filter((s) => s.channelId === radioCh), 40);
  record(since(m0, 'P').filter((s) => s.channelId === radioCh).length === 0,
    'Voisin (3 blocs, l\'entend de vive voix) : ni voix ni grésillement par la radio');
  record(since(m0, 'E').length === 0, 'l\'émetteur ne reçoit rien de lui-même');
  const eSounds = bots.E.soundsHeard.slice(s0.E);
  const rSounds = bots.R.soundsHeard.slice(s0.R);
  console.log(`  sons Emetteur : ${JSON.stringify(eSounds)} / sons Ecoutant : ${JSON.stringify(rSounds)}`);
  record(eSounds.some((s) => s.pitch === 2 && s.volume <= 0.2), 'clic discret de l\'émetteur (ui.button.click, hauteur 2, volume 0,15)');
  record(!rSounds.some((s) => [1.6, 1.25, 0.95].includes(s.pitch)), 'plus de bips « ding » chez l\'Ecoutant (bips.actif: false)');

  // ── 2. une phrase finie par un silence (fin-transmission-ms : 350 ms) ──
  await sleep(500);
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 30), seq);
  await sleep(1200);
  checkTransmission('fin par silence', since(m0, 'R').filter((s) => s.channelId === radioCh), 30);

  // ── 3. radio de l'auditeur éteinte : rien du tout ──
  bots.R.setQuickBarSlot(0);
  await sleep(300);
  bots.R.chat('/radio off');
  await sleep(300);
  bots.R.setQuickBarSlot(1);
  await sleep(700);
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 20), seq, { endWithEmpty: true });
  await sleep(800);
  record(since(m0, 'R').filter((s) => s.channelId === radioCh).length === 0, 'radio de l\'Ecoutant éteinte : aucun grésillement');
  bots.R.setQuickBarSlot(0);
  await sleep(300);
  bots.R.chat('/radio on');
  await sleep(300);
  bots.R.setQuickBarSlot(1);
  await sleep(700);

  // ── 4. radio de l'émetteur éteinte : rien du tout ──
  bots.E.chat('/radio off');
  await sleep(700);
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 20), seq, { endWithEmpty: true });
  await sleep(800);
  record(since(m0, 'R').filter((s) => s.channelId === radioCh).length === 0, 'radio de l\'émetteur éteinte : aucun grésillement');
  bots.E.chat('/radio on');
  await sleep(700);

  // ── 5. /leqg voix test (op) : le grésillement chez lui, sur un canal à part ──
  await r.cmd(`op ${N.E}`);
  await sleep(500);
  m0 = mark();
  bots.E.chat('/leqg voix test');
  await sleep(1800);
  const testCh = nameUuid('leqg-radio-test:' + E);
  const test = since(m0, 'E').filter((s) => s.channelId === testCh);
  const testAudio = test.filter((s) => s.data.length > 0).length;
  record(testAudio === OPEN + CLOSE && test.length === OPEN + CLOSE + 2, '/leqg voix test : « kshh » puis « kshhhh » chez l\'admin',
    `${testAudio} trames + ${test.length - testAudio} fins de flux`);
  record(['R', 'P'].every((k) => since(m0, k).filter((s) => s.channelId === testCh).length === 0), '/leqg voix test : personne d\'autre ne l\'entend');
  record(bots.E.messages.some((x) => x.includes('kshh')), '/leqg voix test : message en français', bots.E.messages.filter((x) => x.includes('kshh'))[0]);
  await r.cmd(`deop ${N.E}`);

  info = await r.cmd('leqg voix info');
  console.log(info);
  const sent = /Grésillement[^\n]*trames envoyées (\d+)/.exec(info);
  record(sent && +sent[1] >= 2 * (OPEN + CLOSE), 'leqg voix info : compteur des trames de grésillement', sent && sent[0]);
  const diag = await r.cmd('leqg diag voice');
  console.log(diag);
  record(/Grésillement de la radio : « kshh » 80 ms/.test(diag), 'leqg diag voice : grésillement décrit');
  for (const k of Object.keys(svc)) svc[k].close();
  for (const k of Object.keys(bots)) bots[k].quit();
  await sleep(500);
  r.close();
  const failed = results.filter((x) => !x.ok).length;
  console.log(`\nRÉSULTAT : ${results.length - failed}/${results.length} réussis`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 150000);
