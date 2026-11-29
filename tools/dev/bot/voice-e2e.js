// Test de BOUT EN BOUT du vocal LEQG avec de faux clients Simple Voice Chat (svc-client.js).
// 4 bots : Emetteur (parle, radio en main), Ecoutant (radio sur la même fréquence, à 200 blocs),
// AdminEcoute (op, mode écoute, à 300 blocs), Voisin (radio sur la même fréquence, à 3 blocs de l'émetteur).
// AdminEcoute doit être op : le module chat coupe l'écoute de qui n'a pas la permission leqg.ecoute.
// Usage : node voice-e2e.js <port-jeu> <port-rcon> <dossier-de-travail> <classpath-OpusTool>
// Prérequis serveur : LEQG + voicechat + LeqgTestHooks.jar (voice-e2e/build.sh), ViaVersion/ViaBackwards.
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
const N = { E: 'Emetteur', R: 'Ecoutant', A: 'AdminEcoute', P: 'Voisin' };
// sons de la radio de voix.yml (2.2.1) : trames du son de début avant la voix et du son de fin après — « clic » par
// défaut : 3 et 15 trames (SONS_DEBUT / SONS_FIN pour d'autres réglages, SONS=0 : aucun ; l'ancien grésillement : 4 et 10)
const OPEN = process.env.SONS === '0' ? 0 : parseInt(process.env.SONS_DEBUT || '3');
const CLOSE = process.env.SONS === '0' ? 0 : parseInt(process.env.SONS_FIN || '15');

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
function analyze(frames, name) {
  const file = path.join(work, name + '.opus');
  writeFrames(file, frames);
  const out = execFileSync('/opt/jdk25/bin/java', ['-cp', opusCp, 'OpusTool', 'analyze', file], { encoding: 'utf8' })
    .split('\n').filter((l) => l.startsWith('TRAMES')).join('');
  const db = {};
  for (const m of out.matchAll(/(\d+)Hz=(-?[\d.]+)dBFS/g)) db[m[1]] = parseFloat(m[2]);
  return { out, db };
}

async function makeBot(name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
  bot.messages = [];
  bot.soundsHeard = [];
  bot.on('messagestr', (m) => bot.messages.push(m));
  bot._client.on('packet', (data, meta) => {
    if (meta.name === 'entity_sound_effect' || meta.name === 'sound_effect') {
      bot.soundsHeard.push({ id: data.soundId, pitch: Math.round(data.pitch * 100) / 100, volume: data.volume, at: Date.now() });
    }
    if (meta.name === 'action_bar') bot.messages.push('[barre] ' + JSON.stringify(data.text));
  });
  bot.on('kicked', (k) => console.log('KICKED', name, JSON.stringify(k)));
  bot.on('error', (e) => console.log('ERROR', name, e.message));
  await new Promise((res) => bot.once('spawn', res));
  return bot;
}

/** Plus longue pause entre deux trames envoyées par speak() (ms) : au-delà de fin-transmission-ms de voix.yml
 *  (350), le serveur clôt la transmission et en ouvre une autre, ce qui n'est pas un défaut du plugin. */
let maxSendGap = 0;

/** L'émetteur « parle » : envoie les trames à 20 ms d'intervalle (comme un vrai client). */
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

async function main() {
  const r = await rcon(rconPort, 'test');
  const frames = readFrames(path.join(work, 'tone.opus'));
  const bots = {};
  for (const k of ['E', 'R', 'A', 'P']) {
    bots[k] = await makeBot(N[k]);
    await sleep(300);
  }
  await sleep(1000);
  for (const k of Object.keys(N)) {
    await r.cmd(`gamemode creative ${N[k]}`);
    await r.cmd(`clear ${N[k]}`);
  }
  // positions : en créatif, ils tombent sans dommage jusqu'au sol
  const spot = { E: [0.5, 0.5], P: [3.5, 0.5], R: [200.5, 0.5], A: [0.5, 300.5] };
  for (const k of Object.keys(spot)) console.log('  ' + (await r.cmd(`tp ${N[k]} ${spot[k][0]} 140 ${spot[k][1]}`)).trim());
  await sleep(4000);
  for (const k of Object.keys(spot)) console.log('  ' + (await r.cmd(`data get entity ${N[k]} Pos`)).trim());
  for (const k of ['E', 'R', 'P']) await r.cmd(`radio donner ${N[k]} 7`);
  await sleep(800);
  for (const k of ['E', 'R', 'P']) bots[k].chat('/radio on');
  await sleep(500);
  bots.P.setQuickBarSlot(1); // Voisin et Ecoutant gardent la radio dans le sac : ils écoutent sans émettre
  bots.R.setQuickBarSlot(1);
  console.log(await r.cmd(`op ${N.A}`));   // sinon « écoute coupée (permission retirée) » au tour suivant
  console.log(await r.cmd(`testspy ${N.A} all`));
  await sleep(1500);

  // ── connexion vocale des 4 bots ──
  const svc = {};
  for (const k of Object.keys(N)) {
    svc[k] = new SvcClient(bots[k], { log: (m) => console.log(`  [svc ${N[k]}] ${m}`) });
    try { await svc[k].connect(); } catch (e) { console.log('ERREUR connexion vocale', N[k], e.message); }
  }
  await sleep(1500);
  let info = await r.cmd('leqg voix info');
  console.log(info);
  const connectedCount = (info.match(/✔ connecté/g) || []).length;
  record(connectedCount === 4, 'les 4 faux clients sont connectés au vocal', `${connectedCount}/4`);
  record(/Emetteur écoute \[7\] — en main : canal 7/.test(info), 'l\'émetteur tient une radio allumée sur 7');

  const E = svc.E.uuid;
  const radioCh = nameUuid('leqg-radio:' + E);
  const spyCh = nameUuid('leqg-ecoute:' + E);
  const fromE = (s) => s.sender === E;
  const mark = () => Object.fromEntries(Object.keys(svc).map((k) => [k, svc[k].sounds.length]));
  const since = (m, k) => svc[k].sounds.slice(m[k]);

  // ── 1. transmission radio de 60 trames (1,2 s), fin par silence ──
  let m0 = mark();
  const soundMark = Object.fromEntries(Object.keys(bots).map((k) => [k, bots[k].soundsHeard.length]));
  let seq = 1000;
  const speaking = speak(svc.E, frames.slice(0, 60), seq);
  await sleep(500);
  info = await r.cmd('leqg voix info');
  record(/Parlent en ce moment : Emetteur/.test(info), 'currentSpeakers() voit l\'émetteur pendant qu\'il parle');
  record(/Transmissions en cours : Emetteur → 7 \(1 auditeur\)/.test(info), 'transmission en cours : canal 7, 1 auditeur (Voisin ignoré car proche)');
  seq = await speaking;
  await sleep(1200);

  const rRadio = since(m0, 'R').filter((s) => s.type === 3 && s.channelId === radioCh);
  const rAll = rRadio.filter((s) => s.data.length > 0).sort((a, b) => a.seq - b.seq);
  record(rAll.length >= 55 + OPEN + CLOSE, `sons de la radio : ${OPEN} trames avant la voix et ${CLOSE} après`, `${rAll.length} trames`);
  const rAudio = rAll.slice(OPEN, rAll.length - CLOSE); // la voix seule
  const rEnd = rRadio.filter((s) => s.data.length === 0);
  record(rAudio.length >= 55, 'Ecoutant (200 blocs) reçoit la radio', `${rAudio.length}/60 trames, catégorie ${rAudio[0] && rAudio[0].category}`);
  record(rAudio.every((s) => s.category === 'leqg_radio' && s.sender === E), 'paquets radio : catégorie leqg_radio, émetteur correct');
  record(rEnd.length === 1, 'fin de transmission : un paquet vide de fin de flux',
    `${rEnd.length} (plus longue pause d'envoi du bot : ${maxSendGap} ms${maxSendGap > 350 ? ', plus que fin-transmission-ms : machine trop chargée, relancer' : ''})`);
  const seqs = rAudio.map((s) => s.seq);
  record(seqs.every((v, i) => i === 0 || v > seqs[i - 1]), 'numéros de séquence radio strictement croissants');
  record(since(m0, 'R').filter((s) => s.type === 2 && fromE(s)).length === 0, 'Ecoutant n\'entend PAS l\'émetteur en proximité (trop loin)');

  const aSpy = since(m0, 'A').filter((s) => s.type === 3 && s.channelId === spyCh);
  record(aSpy.length >= 55, 'AdminEcoute (300 blocs) reçoit l\'écoute', `${aSpy.length}/60, catégorie ${aSpy[0] && aSpy[0].category}`);
  const sentBySeq = new Map(frames.slice(0, 60).map((f, i) => [1000 + i, f]));
  record(aSpy.length > 0 && aSpy.every((s) => s.category === 'leqg_ecoute' && sentBySeq.get(s.seq) && sentBySeq.get(s.seq).equals(s.data)),
    'écoute : paquet brut relayé tel quel (mêmes octets, même séquence)');
  record(since(m0, 'A').filter((s) => s.channelId === radioCh).length === 0, 'AdminEcoute (sans radio) ne reçoit pas la radio');

  const pProx = since(m0, 'P').filter((s) => s.type === 2 && fromE(s));
  const pRadio = since(m0, 'P').filter((s) => s.channelId === radioCh);
  record(pProx.length >= 55, 'Voisin (3 blocs) entend l\'émetteur en proximité (SVC normal)', `${pProx.length}`);
  record(pRadio.length === 0, 'Voisin (radio allumée) ne reçoit PAS la radio : ignorer-si-proche, pas d\'écho', `${pRadio.length}`);
  record(since(m0, 'E').length === 0, 'l\'émetteur ne reçoit rien de lui-même');

  // effet radio mesuré de bout en bout : client → serveur (décodage + effet + encodage) → client
  const radioAn = analyze(rAudio.sort((a, b) => a.seq - b.seq).map((s) => s.data), 'recu-radio');
  const sentFrames = frames.slice(0, 60);
  const sentBySeqRadio = (s, i) => sentFrames[i] && sentFrames[i].equals(s.data);
  const spyAn = analyze(aSpy.sort((a, b) => a.seq - b.seq).map((s) => s.data), 'recu-ecoute');
  console.log('  radio  : ' + radioAn.out);
  console.log('  écoute : ' + spyAn.out);
  const d = radioAn.db;
  if (process.env.EXPECT_EFFECT === '0') {
    // effet désactivé (voix.yml + /leqg reload) : la radio relaie la voix brute
    record(rAudio.every((s, i) => sentBySeqRadio(s, i)), 'effet désactivé à chaud : radio = voix brute (mêmes octets)');
    record(Math.abs(d['1000'] - d['100']) < 4 && Math.abs(d['1000'] - d['6000']) < 4, 'effet désactivé : spectre intact',
      `100 Hz ${d['100']}, 1 kHz ${d['1000']}, 6 kHz ${d['6000']} dBFS`);
  } else {
    record(d['1000'] - d['100'] >= 15 && d['1000'] - d['6000'] >= 15, 'effet radio réel : 100 Hz et 6 kHz atténués ≥ 15 dB par rapport à 1 kHz',
      `1k−100 = ${(d['1000'] - d['100']).toFixed(1)} dB, 1k−6k = ${(d['1000'] - d['6000']).toFixed(1)} dB`);
  }
  const s2 = spyAn.db;
  record(Math.abs(s2['1000'] - s2['100']) < 4 && Math.abs(s2['1000'] - s2['6000']) < 4, 'écoute : son intact (pas d\'effet)',
    `100 Hz ${s2['100']}, 1 kHz ${s2['1000']}, 6 kHz ${s2['6000']} dBFS`);

  // sons du jeu joués par le serveur : depuis la 2.1.0, plus de bips (voix.yml : bips.actif: false), les clics seulement
  const rSounds = bots.R.soundsHeard.slice(soundMark.R).map((s) => s.pitch);
  const eSounds = bots.E.soundsHeard.slice(soundMark.E).map((s) => s.pitch);
  console.log(`  sons Ecoutant : ${JSON.stringify(rSounds)} / sons Emetteur : ${JSON.stringify(eSounds)}`);
  // (anciens bips : volume 0,35 exactement ; un son du décor peut avoir la même hauteur, à un autre volume)
  record(!bots.R.soundsHeard.slice(soundMark.R).some((s) => Math.abs(s.volume - 0.35) < 0.011 && [1.6, 1.25, 0.95].includes(s.pitch)),
    'plus de bips « ding » chez Ecoutant (les sons de la radio les remplacent)');
  record(eSounds.includes(2), 'clic côté émetteur au début de la transmission (hauteur 2)');
  record(eSounds.includes(1.6), 'clic côté émetteur à la fin de la transmission (hauteur 1,6, 2.2.1)');
  record(!bots.P.soundsHeard.slice(soundMark.P).some((s) => s.pitch === 1.6), 'pas de bip chez Voisin (il n\'est pas auditeur)');

  // ── 2. fin explicite (paquet micro vide) : fermeture immédiate ──
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 20), seq, { endWithEmpty: true });
  const tEnd = Date.now();
  await sleep(250);
  const end2 = since(m0, 'R').filter((s) => s.channelId === radioCh && s.data.length === 0);
  record(end2.length === 1 && end2[0].at - tEnd < 200, 'paquet vide du client → fin de flux relayée aussitôt', end2.length ? `${end2[0].at - tEnd} ms` : 'aucun');
  await sleep(800);

  // ── 3. émetteur muet : plus rien ne passe (ni proximité, ni radio, ni écoute) ──
  console.log(await r.cmd(`testmute ${N.E} on`));
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 25), seq);
  await sleep(800);
  const leak = ['R', 'A', 'P'].map((k) => since(m0, k).filter(fromE).length);
  record(leak.every((n) => n === 0), 'émetteur muet : personne ne reçoit rien', `Ecoutant ${leak[0]}, Admin ${leak[1]}, Voisin ${leak[2]}`);
  record(bots.E.messages.some((x) => x.includes('silence')), 'rappel discret au joueur muet (barre d\'action)');
  info = await r.cmd('leqg voix info');
  record(/annulés \(muets\) (\d+)/.test(info) && parseInt(/annulés \(muets\) (\d+)/.exec(info)[1]) >= 25, 'compteur de paquets annulés', /annulés \(muets\) \d+/.exec(info)?.[0]);
  console.log(await r.cmd(`testmute ${N.E} off`));
  await sleep(500);

  // ── 4. autre fréquence : rien ──
  bots.R.chat('/radio freq 8');
  await sleep(700);
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 20), seq);
  await sleep(800);
  record(since(m0, 'R').filter((s) => s.channelId === radioCh).length === 0, 'Ecoutant sur le canal 8 : ne reçoit pas le canal 7');
  bots.R.chat('/radio freq 7');
  await sleep(700);

  // ── 5. écoute ciblée : seulement la cible ──
  console.log(await r.cmd(`testspy ${N.A} ${N.P}`));
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 20), seq);
  await sleep(600);
  record(since(m0, 'A').filter((s) => s.channelId === spyCh).length === 0, 'écoute ciblée sur Voisin : l\'émetteur n\'est plus relayé');
  m0 = mark();
  await speak(svc.P, frames.slice(0, 20), 5000);
  await sleep(600);
  const spyP = since(m0, 'A').filter((s) => s.channelId === nameUuid('leqg-ecoute:' + svc.P.uuid));
  record(spyP.length >= 18, 'écoute ciblée : la cible (Voisin) est relayée', `${spyP.length}/20`);
  const rFromP = since(m0, 'R').filter((s) => s.channelId === nameUuid('leqg-radio:' + svc.P.uuid));
  record(rFromP.length === 0, 'Voisin parle sans radio en main : rien à la radio', `${rFromP.length}`);

  // ── 6. radio éteinte en main : pas de transmission ──
  bots.E.chat('/radio off');
  await sleep(700);
  m0 = mark();
  seq = await speak(svc.E, frames.slice(0, 20), seq);
  await sleep(600);
  record(since(m0, 'R').filter((s) => s.channelId === radioCh).length === 0, 'radio éteinte : plus de transmission');
  record(since(m0, 'P').filter((s) => s.type === 2 && fromE(s)).length >= 18, 'la proximité normale continue (SVC)');

  console.log(await r.cmd('leqg voix info'));
  console.log(await r.cmd('leqg diag voice'));
  for (const k of Object.keys(svc)) svc[k].close();
  for (const k of Object.keys(bots)) bots[k].quit();
  await r.cmd(`deop ${N.A}`);
  await sleep(500);
  r.close();
  const failed = results.filter((x) => !x.ok).length;
  console.log(`\nRÉSULTAT : ${results.length - failed}/${results.length} réussis`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 150000);
