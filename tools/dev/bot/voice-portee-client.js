// Portée du vocal entendue par un VRAI client : le joueur du vrai Minecraft 26.3 (Fabric + Simple Voice Chat, son du
// vocal écrit dans un fichier WAV, voir docs/dev/TESTING.md, « Avec un vrai client ») se tient sur une plate-forme de
// verre ; un bot « Parleur » (faux client vocal, svc-client.js) parle à différentes distances. Avant chaque essai, un
// repère : 1 s de voix normale à 2 blocs (toujours fort), pour retrouver les essais dans le WAV.
// Les essais (avec V la voix et C le chuchotement du pack) : voix normale à 10, V − 1 et V + 0,5 blocs, chuchotement à
// C − 1 et C + 1 blocs. Attendu : on entend à 10 et à V − 1 (faiblement), plus rien à V + 0,5 ; le chuchotement à
// C − 1, plus rien à C + 1. Le WAV s'analyse ensuite avec tools/dev/vocal-wav.py.
// Usage : node voice-portee-client.js <port-jeu> <port-rcon> <tone.opus> <essais.json> [joueur=LEQGTest] [voix=25]
//         [chuchotement=4]
const mineflayer = require('mineflayer');
const fs = require('fs');
const { rcon } = require('./rcon-client');
const { SvcClient } = require('./svc-client');

const port = parseInt(process.argv[2]);
const rconPort = parseInt(process.argv[3]);
const toneFile = process.argv[4];
const out = process.argv[5];
const player = process.argv[6] || 'LEQGTest';
const V = parseFloat(process.argv[7] || '25');
const C = parseFloat(process.argv[8] || '4');
if (!out) {
  console.log('Usage : node voice-portee-client.js <port-jeu> <port-rcon> <tone.opus> <essais.json> [joueur] [voix] [chuchotement]');
  process.exit(2);
}
const X0 = 1000.5; const Y = 200; const Z = 1000.5;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const fr = (n) => String(n).replace('.', ',');
const TESTS = [
  { name: 'voix normale à 10 blocs', d: 10, whisper: false },
  { name: `voix normale à ${fr(V - 1)} blocs`, d: V - 1, whisper: false },
  { name: `voix normale à ${fr(V + 0.5)} blocs`, d: V + 0.5, whisper: false },
  { name: `chuchotement à ${fr(C - 1)} blocs`, d: C - 1, whisper: true },
  { name: `chuchotement à ${fr(C + 1)} blocs`, d: C + 1, whisper: true },
];

function readFrames(file) {
  const b = fs.readFileSync(file);
  const n = b.readInt32BE(0);
  const frames = [];
  let o = 4;
  for (let i = 0; i < n; i++) { const len = b.readInt32BE(o); o += 4; frames.push(b.subarray(o, o + len)); o += len; }
  return frames;
}

(async () => {
  const r = await rcon(rconPort, 'test');
  const frames = readFrames(toneFile);
  // plate-forme de verre (des numéros de blocs entiers) ; /tp toujours avec des décimales (une coordonnée entière est
  // centrée sur le bloc)
  const [x1, z1, x2, z2] = [Math.floor(X0) - 3, Math.floor(Z) - 2, Math.floor(X0 + V) + 5, Math.floor(Z) + 2];
  console.log(await r.cmd(`forceload add ${x1} ${z1} ${x2} ${z2}`));
  console.log(await r.cmd(`fill ${x1} ${Y - 1} ${z1} ${x2} ${Y - 1} ${z2} minecraft:glass`));
  console.log(await r.cmd(`gamemode creative ${player}`));
  console.log(await r.cmd(`tp ${player} ${X0.toFixed(2)} ${Y}.0 ${Z.toFixed(2)} -90 0`)); // regard vers le Parleur
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: 'Parleur', version: '1.20.4', auth: 'offline' });
  bot.on('error', (e) => console.log('ERROR', e.message));
  await new Promise((res) => bot.once('spawn', res));
  await sleep(1500);
  console.log(await r.cmd('gamemode creative Parleur'));
  const place = (d) => r.cmd(`tp Parleur ${(X0 + d).toFixed(2)} ${Y}.0 ${Z.toFixed(2)} 90 0`);
  await place(2);
  await sleep(2000);
  const svc = new SvcClient(bot, { log: (m) => console.log('  [svc] ' + m) });
  await svc.connect();
  await sleep(2000);
  console.log(await r.cmd(`data get entity ${player} Pos`));
  let seq = 1;
  const speak = async (ms, whisper) => {
    for (let i = 0; i < Math.round(ms / 20); i++) { svc.sendMic(frames[i % frames.length], seq++, whisper); await sleep(20); }
    svc.sendMic(Buffer.alloc(0), seq++, whisper);
  };
  const log = [];
  for (const t of TESTS) {
    await place(2);
    await sleep(800);
    const repere = Date.now();
    await speak(1000, false);
    await sleep(1200);
    await place(t.d);
    await sleep(800);
    const pos = (await r.cmd('data get entity Parleur Pos')).trim();
    const essai = Date.now();
    await speak(2000, t.whisper);
    log.push({ ...t, repere, essai, pos });
    console.log(`${t.name} : ${pos}`);
    await sleep(1500);
  }
  fs.writeFileSync(out, JSON.stringify(log, null, 1));
  svc.close();
  bot.quit();
  await r.cmd(`forceload remove ${x1} ${z1} ${x2} ${z2}`);
  r.close();
  await sleep(500);
  process.exit(0);
})().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 120000);
