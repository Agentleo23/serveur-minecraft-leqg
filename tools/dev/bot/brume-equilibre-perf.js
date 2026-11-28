// Charge : N bots (6 par défaut) au repos puis marchant le long de la frontière de la Brume (et dedans).
// Mesure la durée des ticks (Paper /mspt) et « leqg diag serveur » dans les deux phases.
// Usage : PORT=25652 RCON=25752 node brume-equilibre-perf.js [N=6] [secondes=60]
// Prérequis : zone libre 3×3 autour du chunk (5, -7), terrain d'essai chargé (voir brume-test.js).
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, Vec3, serverPos } = L;

const N = parseInt(process.argv[2] || '6');
const SECONDS = parseInt(process.argv[3] || '60');
const bots = [];

function mspt () {
  const out = rcon('mspt');
  const diag = rcon('leqg diag serveur').split('\n').filter((l) => /TPS|Mémoire|Monde world \(/.test(l)).join(' | ');
  return `${out.replace(/\n/g, ' ').replace(/\s+/g, ' ').trim()} || ${diag}`;
}

(async () => {
  for (let i = 0; i < N; i++) {
    const b = createBot(`BotCharge${i + 1}`);
    await waitSpawn(b);
    bots.push(b);
    await sleep(800);
  }
  for (const [i, b] of bots.entries()) {
    rcon(`gamemode survival ${b.username}`, `effect give ${b.username} minecraft:resistance infinite 255 true`,
      `effect give ${b.username} minecraft:saturation infinite 255 true`,
      `tp ${b.username} ${86.5 + i} 71 ${-104.5 + i * 2}`);
  }
  await sleep(5000);
  await sleep(25000);
  console.log(`REPOS (${N} bots au centre de la zone) : ${mspt()}`);

  // marche : chacun fait des allers-retours entre le centre et le mur est (x=112), parfois en sprint+saut,
  // et glisse le long du mur nord (z=-128) ou sud (z=-80)
  const end = Date.now() + SECONDS * 1000;
  let pushes = 0;
  const loops = bots.map(async (b, i) => {
    const targets = [new Vec3(140, 72, -104 + i * 3), new Vec3(90, 72, -150), new Vec3(150, 72, -60), new Vec3(40, 72, -100 + i)];
    let k = i % targets.length;
    while (Date.now() < end) {
      const t = targets[k % targets.length];
      k++;
      b.setControlState('forward', true);
      b.setControlState('sprint', (k + i) % 2 === 0);
      b.setControlState('jump', (k + i) % 3 === 0);
      const stop = Date.now() + 4000;
      while (Date.now() < stop && Date.now() < end) {
        try { await b.lookAt(t, true) } catch (e) { /* ignore */ }
        await sleep(100);
      }
      b.clearControlStates();
      pushes++;
      await sleep(300);
    }
  });
  const mid = sleep(Math.max(5000, SECONDS * 1000 - 15000)).then(() => console.log(`MARCHE (${N} bots contre la Brume, en cours) : ${mspt()}`));
  await Promise.all([...loops, mid]);
  console.log(`MARCHE (fin, ${pushes} trajets) : ${mspt()}`);
  // (pendant ce test, la seule zone libre doit être la zone d'essai : Sanctuaire verrouillé au préalable)
  let inside = 0;
  for (const b of bots) {
    const p = serverPos(b.username);
    if (p && (p.x < 64 || p.x >= 112 || p.z < -128 || p.z >= -80)) {
      inside++;
      console.log(`  ${b.username} hors de la zone libre : (${p.x.toFixed(1)}, ${p.z.toFixed(1)})`);
    }
  }
  console.log(`Bots retrouvés dans la Brume : ${inside}`);
  for (const b of bots) b.quit();
  setTimeout(() => process.exit(0), 800);
})();
setTimeout(() => { console.log('TIMEOUT'); process.exit(4) }, (SECONDS + 180) * 1000);
