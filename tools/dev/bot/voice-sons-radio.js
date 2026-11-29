// Sons du talkie-walkie (LEQG 2.2.1) de bout en bout, avec de faux clients Simple Voice Chat (svc-client.js).
// 3 bots sur le canal 7 : Emetteur (radio allumée en main), Ecoutant (radio allumée rangée, à 200 blocs) et Voisin
// (radio allumée rangée, à 3 blocs : il entend l'émetteur de vive voix, donc rien par la radio, « ignorer-si-proche »).
// L'émetteur dit une phrase de VOIX ARTIFICIELLE (voix.opus : voyelles, consonnes, −20 dBFS dans le micro, comme une
// voix normale). Vérifié chez l'Ecoutant, sur le canal radio de l'émetteur : le son de début juste AVANT la première
// trame de voix, le son de fin juste APRÈS la dernière, numéros de séquence qui se suivent, puis le paquet vide de fin
// de flux ; décodés (OpusTool stats) : durées (3 et 15 trames pour « clic », 7 et 19 pour « bip »), et la SONIE
// (pondération K, BS.1770) : les sons au moins 12 dB plus bas que la voix reçue, pas plus de 18 dB (audibles),
// aucun écrêtage, dans la bande de la radio. Puis : fin par silence, radio de l'auditeur ou de l'émetteur éteinte
// (rien), les clics discrets de l'émetteur (appui et relâché), /leqg voix test (op), et voix.yml modifié + /leqg
// reload : style « bip », ancien grésillement remis (volume 0.12), tout coupé (rien), retour au fichier d'origine.
// Usage : node voice-sons-radio.js <port-jeu> <port-rcon> <dossier-de-travail> <classpath-OpusTool> <dossier-serveur>
// Prérequis : tone.opus et voix.opus dans le dossier de travail (OpusTool gen … 100 ; OpusTool voix … 4).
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
const serverDir = process.argv[6];
const N = { E: 'Emetteur', R: 'Ecoutant', P: 'Voisin' };
const VOIX_YML = path.join(serverDir || '.', 'plugins', 'LEQG', 'voix.yml');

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
/** Décode des trames Opus (OpusTool stats) : échantillons, RMS, crête, bande, sonie max (100 ms) et intégrée. */
function stats(frames, name) {
  const file = path.join(work, name + '.opus');
  writeFrames(file, frames);
  const out = execFileSync('/opt/jdk25/bin/java', ['-cp', opusCp, 'OpusTool', 'stats', file], { encoding: 'utf8' })
    .split('\n').filter((l) => l.startsWith('STATS')).join('');
  const m = /echantillons=(\d+) rms=(-?[\d.]+)dBFS crete=([\d.]+) bande=([\d.]+)% bas=([\d.]+)% haut=([\d.]+)% trames=\[([^\]]*)\] sonie=(-?[\d.]+)LUFS integree=(-?[\d.]+)LUFS/.exec(out);
  if (!m) return { out };
  return { out: out.replace(/trames=\[[^\]]*\] /, ''), samples: +m[1], rms: +m[2], peak: +m[3], band: +m[4], low: +m[5],
    high: +m[6], frames: m[7].trim().split(/\s+/).map(Number), loud: +m[8], integrated: +m[9] };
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

/**
 * Analyse une transmission reçue par l'Ecoutant : début (open trames), voix, fin (close trames), paquet vide.
 * expect.level : 'son' (enregistré, sonie ≈ −31 LUFS) — expect.voice : mesurer la sonie de la voix (voix.opus).
 */
function checkTransmission(label, packets, voiceSent, open, close, expect = {}) {
  const sorted = packets.slice().sort((a, b) => a.seq - b.seq);
  const audio = sorted.filter((s) => s.data.length > 0);
  const empty = sorted.filter((s) => s.data.length === 0);
  record(empty.length === 1 && empty[0] === sorted[sorted.length - 1], `${label} : un paquet vide de fin de flux, en dernier`,
    `${empty.length} (pause d'envoi max du bot : ${maxSendGap} ms)`);
  const seqs = sorted.map((s) => s.seq);
  const consecutive = seqs.every((v, i) => i === 0 || v === seqs[i - 1] + 1);
  record(consecutive, `${label} : numéros de séquence qui se suivent (début, voix, fin, fin de flux)`,
    `${seqs[0]}…${seqs[seqs.length - 1]} (${seqs.length} paquets)`);
  const voice = audio.length - open - close;
  record(audio.length >= open + close + voiceSent - 2 && audio.length <= open + close + voiceSent,
    `${label} : ${open} trames de début + la voix + ${close} trames de fin`, `${audio.length} trames (voix ${voice}/${voiceSent})`);
  const opening = audio.slice(0, open);
  const voiceFrames = audio.slice(open, audio.length - close);
  const closing = audio.slice(audio.length - close);
  const firstVoiceAt = Math.min(...voiceFrames.map((s) => s.at));
  const lastVoiceAt = Math.max(...voiceFrames.map((s) => s.at));
  if (open > 0) record(opening.every((s) => s.at <= firstVoiceAt), `${label} : son de début reçu avant la première trame de voix`);
  if (close > 0) {
    record(closing.every((s) => s.at >= lastVoiceAt) && empty.every((s) => s.at >= Math.max(...closing.map((c) => c.at))),
      `${label} : son de fin reçu après la dernière trame de voix, puis la fin de flux`,
      `${Math.min(...closing.map((s) => s.at)) - lastVoiceAt} ms après la dernière voix`);
  }
  record(audio.every((s) => s.category === 'leqg_radio' && s.sender === packets[0].sender),
    `${label} : même canal, catégorie leqg_radio (curseur « Talkie-walkie » du mod)`);
  const tag = label.replace(/\W+/g, '_');
  const v = stats(voiceFrames.map((s) => s.data), tag + '-voix');
  console.log(`  voix      : ${v.out}`);
  // (la voix artificielle a sa fondamentale vers 125 Hz : la saturation de l'effet radio, après le passe-haut,
  // recrée un peu d'énergie sous 300 Hz, ≈ 19 % ; le signal test tone.opus, lui, reste à 99 % dans la bande)
  record(v.band > 75 && v.rms > -40, `${label} : la voix passe toujours (effet radio)`, `${v.rms} dBFS, bande ${v.band} %`);
  const out = { voice: v };
  for (const [name, frames, n] of [['début', opening, open], ['fin', closing, close]]) {
    if (n === 0) continue;
    const s = stats(frames.map((x) => x.data), tag + '-' + (name === 'début' ? 'debut' : 'fin'));
    console.log(`  ${name.padEnd(9)} : ${s.out}`);
    record(s.samples === n * 960, `${label} : ${name}, ${n * 20} ms décodées`, `${s.samples} échantillons à 48 kHz`);
    record(s.peak < 0.25, `${label} : ${name}, aucun écrêtage et crête basse`, `crête ${s.peak}`);
    record(s.band > 80, `${label} : ${name}, dans la bande de la radio`, `bande ${s.band} % (bas ${s.low} %, haut ${s.high} %)`);
    if (expect.level !== undefined) {
      record(Math.abs(s.loud - expect.level) <= 2.5, `${label} : ${name}, sonie ≈ ${expect.level} LUFS (volume de voix.yml)`, `${s.loud} LUFS`);
    }
    if (expect.voice) {
      const gap = v.integrated - s.loud;
      const max = expect.maxGap ?? 18;
      record(gap >= 12 && gap <= max, `${label} : ${name}, 12 à ${max} dB plus bas que la voix reçue`,
        `voix ${v.integrated} LUFS, ${name} ${s.loud} LUFS : ${gap.toFixed(1)} dB plus bas`);
    }
    out[name] = s;
  }
  return out;
}

async function main() {
  const r = await rcon(rconPort, 'test');
  const tone = readFrames(path.join(work, 'tone.opus'));
  const voix = readFrames(path.join(work, 'voix.opus'));
  const originalYml = fs.readFileSync(VOIX_YML, 'utf8');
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
  record(/Sons de la radio : « clic » \(60 ms\) au début et « clic » \(285 ms\) à la fin, volume 0\.18 \(15 dB plus bas qu'une voix normale\)/.test(info),
    'leqg voix info : sons de la radio réglés comme voix.yml', /Sons de la radio[^\n]*/.exec(info)?.[0]);

  const E = svc.E.uuid;
  const radioCh = nameUuid('leqg-radio:' + E);
  const mark = () => Object.fromEntries(Object.keys(svc).map((k) => [k, svc[k].sounds.length]));
  const since = (m, k) => svc[k].sounds.slice(m[k]);
  const soundMark = () => Object.fromEntries(Object.keys(bots).map((k) => [k, bots[k].soundsHeard.length]));
  const reload = async (yml, label) => {
    fs.writeFileSync(VOIX_YML, yml);
    const out = await r.cmd('leqg reload');
    await sleep(1500);
    console.log(`  (voix.yml : ${label})`);
    return out;
  };

  // ── 1. une phrase de voix artificielle (4 s), bouton relâché (paquet vide du client, comme un vrai push-to-talk) ──
  let m0 = mark();
  let s0 = soundMark();
  let seq = await speak(svc.E, voix, 1000, { endWithEmpty: true });
  await sleep(1000);
  checkTransmission('clic, bouton relâché', since(m0, 'R').filter((s) => s.channelId === radioCh), voix.length, 3, 15,
    { level: -30.9, voice: true });
  record(since(m0, 'P').filter((s) => s.channelId === radioCh).length === 0,
    'Voisin (3 blocs, l\'entend de vive voix) : ni voix ni son de la radio');
  record(since(m0, 'E').length === 0, 'l\'émetteur ne reçoit rien de lui-même par le vocal');
  const eSounds = bots.E.soundsHeard.slice(s0.E);
  const rSounds = bots.R.soundsHeard.slice(s0.R);
  console.log(`  sons du jeu — Emetteur : ${JSON.stringify(eSounds)} / Ecoutant : ${JSON.stringify(rSounds)}`);
  record(eSounds.some((s) => s.pitch === 2 && s.volume <= 0.07), 'clic d\'appui de l\'émetteur (ui.button.click, hauteur 2, volume 0,06)');
  record(eSounds.some((s) => s.pitch === 1.6 && s.volume <= 0.07), 'clic du bouton relâché (hauteur 1,6, volume 0,06)');
  // (les autres sons entendus sont ceux du décor : animaux, eau… à hauteur et volume quelconques)
  const clicks = eSounds.filter((s) => s.pitch === 2 || s.pitch === 1.6);
  record(clicks.length === 2 && clicks.every((s) => s.volume <= 0.07), 'deux clics seulement, tous les deux très discrets',
    JSON.stringify(clicks));
  // (les anciens bips : note_block.bit au volume 0,35 exactement, hauteurs 1,6 / 1,25 / 0,95 ; un son du décor peut
  // tomber sur une de ces hauteurs, au volume 1 ou très bas : on regarde donc aussi le volume)
  record(!rSounds.some((s) => Math.abs(s.volume - 0.35) < 0.011 && [1.6, 1.25, 0.95].includes(s.pitch)),
    'aucun bip « ding » chez l\'Ecoutant (bips.actif: false)', JSON.stringify(rSounds));

  // ── 2. une phrase finie par un silence (fin-transmission-ms : 350 ms) ──
  await sleep(500);
  m0 = mark();
  s0 = soundMark();
  seq = await speak(svc.E, tone.slice(0, 30), seq);
  await sleep(1300);
  checkTransmission('clic, fin par silence', since(m0, 'R').filter((s) => s.channelId === radioCh), 30, 3, 15, { level: -30.9 });
  record(bots.E.soundsHeard.slice(s0.E).some((s) => s.pitch === 1.6), 'fin par silence : clic de fin chez l\'émetteur aussi');

  // ── 3. radio de l'auditeur éteinte : rien du tout ──
  bots.R.setQuickBarSlot(0);
  await sleep(300);
  bots.R.chat('/radio off');
  await sleep(300);
  bots.R.setQuickBarSlot(1);
  await sleep(700);
  m0 = mark();
  seq = await speak(svc.E, tone.slice(0, 20), seq, { endWithEmpty: true });
  await sleep(900);
  record(since(m0, 'R').filter((s) => s.channelId === radioCh).length === 0, 'radio de l\'Ecoutant éteinte : aucun son');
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
  seq = await speak(svc.E, tone.slice(0, 20), seq, { endWithEmpty: true });
  await sleep(900);
  record(since(m0, 'R').filter((s) => s.channelId === radioCh).length === 0, 'radio de l\'émetteur éteinte : aucun son');
  bots.E.chat('/radio on');
  await sleep(700);

  // ── 5. /leqg voix test (op) : les sons chez lui, sur un canal à part, et ses deux clics ──
  await r.cmd(`op ${N.E}`);
  await sleep(500);
  m0 = mark();
  s0 = soundMark();
  bots.E.messages.length = 0;
  bots.E.chat('/leqg voix test');
  await sleep(2000);
  const testCh = nameUuid('leqg-radio-test:' + E);
  const test = since(m0, 'E').filter((s) => s.channelId === testCh);
  const testAudio = test.filter((s) => s.data.length > 0);
  record(testAudio.length === 3 + 15 && test.length === 3 + 15 + 2, '/leqg voix test : son de début puis son de fin chez l\'admin',
    `${testAudio.length} trames + ${test.length - testAudio.length} fins de flux`);
  record(['R', 'P'].every((k) => since(m0, k).filter((s) => s.channelId === testCh).length === 0), '/leqg voix test : personne d\'autre ne l\'entend');
  const tSounds = bots.E.soundsHeard.slice(s0.E);
  record(tSounds.some((s) => s.pitch === 2) && tSounds.some((s) => s.pitch === 1.6), '/leqg voix test : clic d\'appui et clic relâché',
    JSON.stringify(tSounds));
  const testMsg = bots.E.messages.find((x) => x.includes('son de début'));
  record(!!testMsg, '/leqg voix test : message en français', testMsg);
  await r.cmd(`deop ${N.E}`);

  // ── 6. style « bip » (le talkie Cobra) ──
  await reload(originalYml.replace(/(\n  sons:\n    actif: true\n(?:    #[^\n]*\n)*)    debut: clic\n((?:    #[^\n]*\n)*)    fin: clic\n/,
    '$1    debut: bip\n$2    fin: bip\n'), 'debut: bip, fin: bip');
  info = await r.cmd('leqg voix info');
  record(/Sons de la radio : « bip » \(140 ms\) au début et « bip » \(380 ms\) à la fin/.test(info), 'leqg reload : style « bip » pris en compte',
    /Sons de la radio[^\n]*/.exec(info)?.[0]);
  m0 = mark();
  seq = await speak(svc.E, voix, seq, { endWithEmpty: true });
  await sleep(1200);
  checkTransmission('bip', since(m0, 'R').filter((s) => s.channelId === radioCh), voix.length, 7, 19, { level: -30.9, voice: true });

  // ── 7. sons coupés, ancien grésillement remis (volume 0.12 : lui aussi bien plus bas que la voix) ──
  await reload(originalYml.replace('\n  sons:\n    actif: true\n', '\n  sons:\n    actif: false\n')
    .replace('\n  gresillement:\n    actif: false\n', '\n  gresillement:\n    actif: true\n'), 'sons coupés, grésillement remis');
  info = await r.cmd('leqg voix info');
  record(/Sons de la radio : ancien grésillement : « kshh » 80 ms au début, « kshhhh » 200 ms à la fin, volume 0\.12/.test(info),
    'leqg reload : ancien grésillement décrit', /Sons de la radio[^\n]*/.exec(info)?.[0]);
  m0 = mark();
  seq = await speak(svc.E, voix, seq, { endWithEmpty: true });
  await sleep(1200);
  checkTransmission('grésillement remis', since(m0, 'R').filter((s) => s.channelId === radioCh), voix.length, 4, 10, { voice: true, maxGap: 21 });

  // ── 8. tout coupé : la voix seule, et sa fin de flux ──
  await reload(originalYml.replace('\n  sons:\n    actif: true\n', '\n  sons:\n    actif: false\n'), 'sons coupés');
  info = await r.cmd('leqg voix info');
  record(/Sons de la radio : aucun \(radio\.sons et radio\.gresillement désactivés\)/.test(info), 'leqg reload : aucun son décrit',
    /Sons de la radio[^\n]*/.exec(info)?.[0]);
  m0 = mark();
  seq = await speak(svc.E, tone.slice(0, 25), seq, { endWithEmpty: true });
  await sleep(1000);
  const bare = since(m0, 'R').filter((s) => s.channelId === radioCh);
  record(bare.filter((s) => s.data.length > 0).length >= 23 && bare.filter((s) => s.data.length > 0).length <= 25
    && bare.filter((s) => s.data.length === 0).length === 1, 'tout coupé : la voix seule (aucune trame de plus), puis la fin de flux',
  `${bare.length} paquets`);

  // ── 9. retour au fichier d'origine ──
  await reload(originalYml, 'fichier d\'origine');
  info = await r.cmd('leqg voix info');
  console.log(info);
  record(/Sons de la radio : « clic » \(60 ms\)/.test(info), 'fichier d\'origine remis : sons « clic »');
  const sent = /Sons de la radio[^\n]*trames envoyées (\d+)/.exec(info);
  record(sent && +sent[1] >= 2 * (3 + 15) + 7 + 19 + 4 + 10, 'leqg voix info : compteur des trames des sons de la radio', sent && sent[0]);
  const diag = await r.cmd('leqg diag voice');
  console.log(diag);
  record(/Sons de la radio : « clic » \(60 ms\) au début et « clic » \(285 ms\) à la fin, volume 0\.18/.test(diag), 'leqg diag voice : sons décrits');
  record(!/Son de la radio sons\//.test(diag), 'leqg diag voice : aucun fichier son illisible');
  for (const k of Object.keys(svc)) svc[k].close();
  for (const k of Object.keys(bots)) bots[k].quit();
  await sleep(500);
  r.close();
  const failed = results.filter((x) => !x.ok).length;
  console.log(`\nRÉSULTAT : ${results.length - failed}/${results.length} réussis`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 240000);
