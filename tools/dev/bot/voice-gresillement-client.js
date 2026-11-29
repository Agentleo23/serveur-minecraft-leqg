// Grésillement de la radio entendu par un VRAI client (son du vocal écrit dans un WAV : docs/dev/TESTING.md, « Avec un
// vrai client »). Le joueur du vrai Minecraft a un talkie-walkie allumé sur le canal 1 ; le bot « Parleur » (faux client
// vocal), talkie-walkie allumé en main sur le canal 1, à 60 blocs (trop loin pour la voix de proximité), dit trois
// phrases d'1 s (tone.opus), finies par le paquet vide d'un bouton relâché, à 3 s d'écart. Le WAV s'analyse ensuite
// avec tools/dev/gresillement-wav.py (le « kshh » juste avant chaque phrase, le « kshhhh » juste après).
// Usage : node voice-gresillement-client.js <port-jeu> <port-rcon> <tone.opus> [joueur=LEQGTest]
const mineflayer = require('mineflayer');
const fs = require('fs');
const { rcon } = require('./rcon-client');
const { SvcClient } = require('./svc-client');

const port = parseInt(process.argv[2]);
const rconPort = parseInt(process.argv[3]);
const toneFile = process.argv[4];
const player = process.argv[5] || 'LEQGTest';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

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
  const frames = readFrames(toneFile).slice(0, 50);
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: 'Parleur', version: '1.20.4', auth: 'offline' });
  bot.on('error', (e) => console.log('ERROR', e.message));
  await new Promise((res) => bot.once('spawn', res));
  await sleep(1500);
  const pos = (await r.cmd(`data get entity ${player} Pos`)).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/);
  const [x, y, z] = [parseFloat(pos[1]), parseFloat(pos[2]), parseFloat(pos[3])];
  console.log(await r.cmd(`forceload add ${Math.floor(x + 60)} ${Math.floor(z)}`));
  console.log(await r.cmd('gamemode creative Parleur'));
  console.log(await r.cmd(`tp Parleur ${(x + 60).toFixed(1)} ${(y + 30).toFixed(1)} ${z.toFixed(1)}`));
  console.log(await r.cmd('clear Parleur'));
  console.log(await r.cmd('radio donner Parleur 1'));
  await sleep(1000);
  bot.chat('/radio on');
  await sleep(800);
  const svc = new SvcClient(bot, { log: (m) => console.log('  [svc] ' + m) });
  await svc.connect();
  await sleep(2000);
  console.log(await r.cmd('leqg voix info'));
  let seq = 1;
  for (let k = 0; k < 3; k++) {
    console.log(`phrase ${k + 1} à ${new Date().toISOString()}`);
    for (const f of frames) { svc.sendMic(f, seq++); await sleep(20); }
    svc.sendMic(Buffer.alloc(0), seq++);
    await sleep(3000);
  }
  console.log(await r.cmd('leqg voix info'));
  svc.close();
  bot.quit();
  await r.cmd(`forceload remove ${Math.floor(x + 60)} ${Math.floor(z)}`);
  r.close();
  process.exit(0);
})().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 60000);
