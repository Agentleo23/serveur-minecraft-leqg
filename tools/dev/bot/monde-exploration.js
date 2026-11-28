// Coût de la génération du monde : un bot spectateur avance en ligne droite vers des chunks jamais générés, téléporté
// par RCON par petits pas (comme un joueur qui vole ou court), pendant que le script relève toutes les 5 s :
// TPS et MSPT (commandes « tps » et « mspt » de Paper), chunks reçus par le bot, mémoire de la JVM (tas utilisé et
// tas engagé, avec le PID de la JVM : jcmd GC.heap_info et /proc/<pid>/status).
//
// Usage : node monde-exploration.js <port> <port-rcon> <x> <z> <est|ouest|nord|sud> <blocs/s> <secondes> [pid-jvm] [pseudo]
//   ex. : node monde-exploration.js 25683 25783 0 0 est 30 120 $(pgrep -P $(cat <dossier>/server.pid) java)
// Le bot vole à y = 200 en spectateur (il traverse les montagnes). Résumé à la fin : moyenne et minimum des TPS, MSPT
// maximal, chunks reçus par seconde, mémoire au plus haut. Sortie 0 si le bot est resté connecté jusqu'au bout.
// Serveur de test avec ViaVersion/ViaBackwards (protocole 1.20.4, voir docs/dev/TESTING.md).
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const fs = require('fs');
const { rcon } = require('./rcon-client');

const [port, rconPort, x0, z0, dir, speed, seconds, pid, name] = [
  parseInt(process.argv[2]), parseInt(process.argv[3]), parseFloat(process.argv[4]), parseFloat(process.argv[5]),
  process.argv[6] || 'est', parseFloat(process.argv[7] || '10'), parseFloat(process.argv[8] || '60'),
  process.argv[9] || '', process.argv[10] || 'Explorateur'];
const DIRS = { est: [1, 0], ouest: [-1, 0], nord: [0, -1], sud: [0, 1] };
if (!DIRS[dir] || !port || !rconPort) {
  console.log('usage : node monde-exploration.js <port> <port-rcon> <x> <z> <est|ouest|nord|sud> <blocs/s> <secondes> [pid-jvm] [pseudo]');
  process.exit(2);
}
const [dx, dz] = DIRS[dir];
const STEP_MS = 250;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function memory() {
  if (!pid) return null;
  const out = { heapUsedMo: null, heapTotalMo: null, rssMo: null };
  try {
    const h = execFileSync('jcmd', [pid, 'GC.heap_info'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] });
    const m = h.match(/committed (\d+)K, used (\d+)K/);
    if (m) { out.heapTotalMo = Math.round(parseInt(m[1]) / 1024); out.heapUsedMo = Math.round(parseInt(m[2]) / 1024); }
  } catch (e) { /* jcmd absent ou JVM arrêtée */ }
  try {
    const s = fs.readFileSync(`/proc/${pid}/status`, 'utf8').match(/VmRSS:\s+(\d+) kB/);
    if (s) out.rssMo = Math.round(parseInt(s[1]) / 1024);
  } catch (e) { /* pas de /proc */ }
  return out;
}

function parseTps(txt) {
  const m = txt.match(/TPS from last 1m, 5m, 15m: ([\d.*]+)/);
  return m ? parseFloat(m[1].replace('*', '')) : null;
}

function parseMspt(txt) {
  // « Server tick times (avg/min/max) from last 5s, 10s, 1m:⏎◴ 1.2/0.8/5.0, … » : moyenne et max sur les 5 dernières s
  const m = txt.match(/1m:\s*[^\d]*([\d.]+)\/([\d.]+)\/([\d.]+)/);
  return m ? { avg: parseFloat(m[1]), max: parseFloat(m[3]) } : null;
}

(async () => {
  const r = await rcon(rconPort, 'test');
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
  let chunks = 0;
  let ended = false;
  bot.on('chunkColumnLoad', () => { chunks++; });
  bot.on('kicked', (reason) => { console.log('KICKED', JSON.stringify(reason)); ended = true; });
  bot.on('end', () => { ended = true; });
  bot.on('error', (e) => console.log('ERREUR bot', e.message));
  await new Promise((res, rej) => { bot.once('spawn', res); setTimeout(() => rej(new Error('pas de spawn en 60 s')), 60000); });
  await r.cmd(`gamemode spectator ${name}`);
  await r.cmd(`tp ${name} ${x0} 200 ${z0}`);
  await sleep(5000); // chunks de départ
  const start = Date.now();
  const samples = [];
  let lastChunks = chunks;
  let lastSample = Date.now();
  let x = x0;
  let z = z0;
  const perStep = speed * STEP_MS / 1000;
  const label = { est: "vers l'est", ouest: "vers l'ouest", nord: 'vers le nord', sud: 'vers le sud' }[dir];
  console.log(`départ (${x0}, ${z0}) ${label}, ${speed} blocs/s pendant ${seconds} s`);
  while (!ended && Date.now() - start < seconds * 1000) {
    x += dx * perStep;
    z += dz * perStep;
    r.cmd(`tp ${name} ${x.toFixed(2)} 200 ${z.toFixed(2)}`);
    await sleep(STEP_MS);
    if (Date.now() - lastSample >= 5000) {
      const tps = parseTps(await r.cmd('tps'));
      const mspt = parseMspt(await r.cmd('mspt'));
      const now = Date.now();
      const cps = (chunks - lastChunks) * 1000 / (now - lastSample);
      const mem = memory();
      samples.push({ t: Math.round((now - start) / 1000), x: Math.round(x), z: Math.round(z), tps, mspt, cps, mem });
      console.log(`t=${String(Math.round((now - start) / 1000)).padStart(4)} s  x=${Math.round(x)} z=${Math.round(z)}  ` +
        `TPS ${tps}  MSPT moy ${mspt ? mspt.avg : '?'} max ${mspt ? mspt.max : '?'}  chunks reçus ${cps.toFixed(1)}/s` +
        (mem ? `  tas ${mem.heapUsedMo}/${mem.heapTotalMo} Mo  RSS ${mem.rssMo} Mo` : ''));
      lastChunks = chunks;
      lastSample = now;
    }
  }
  const ok = !ended;
  const tpsv = samples.map((s) => s.tps).filter((v) => v !== null);
  const msptMax = Math.max(...samples.map((s) => (s.mspt ? s.mspt.max : 0)));
  const msptAvg = samples.map((s) => (s.mspt ? s.mspt.avg : 0));
  const cpsAvg = samples.reduce((a, s) => a + s.cps, 0) / Math.max(1, samples.length);
  const heapMax = Math.max(0, ...samples.map((s) => (s.mem && s.mem.heapUsedMo) || 0));
  const rssMax = Math.max(0, ...samples.map((s) => (s.mem && s.mem.rssMo) || 0));
  console.log(`RÉSUMÉ ${speed} blocs/s, ${samples.length} relevés : TPS moyen ${(tpsv.reduce((a, b) => a + b, 0) / Math.max(1, tpsv.length)).toFixed(2)}` +
    ` (min ${Math.min(...tpsv)}), MSPT moyen ${(msptAvg.reduce((a, b) => a + b, 0) / Math.max(1, msptAvg.length)).toFixed(1)} ms` +
    ` (max ${msptMax} ms), chunks reçus ${cpsAvg.toFixed(1)}/s, tas max ${heapMax} Mo, RSS max ${rssMax} Mo,` +
    ` distance ${Math.round(Math.abs(x - x0) + Math.abs(z - z0))} blocs, bot ${ok ? 'resté connecté' : 'DÉCONNECTÉ'}`);
  bot.quit();
  r.close();
  setTimeout(() => process.exit(ok ? 0 : 1), 500);
})().catch((e) => { console.log('ÉCHEC', e.message); process.exit(1); });
