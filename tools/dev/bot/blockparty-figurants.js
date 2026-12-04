// Des bots pour les captures au vrai client du Block Party : ils rejoignent le salon, la file du Block Party, et
// (si DANSE=1) vont toujours sur la bonne couleur (mjtest couleur) pour que la partie dure.
// Usage : PORT=… RCON=… node blockparty-figurants.js <nombre> [prefixe]
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const N = Number(process.argv[2] || 3);
const P = process.argv[3] || 'Danseur';
const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return ''; } };
(async () => {
  const bots = [];
  for (let i = 1; i <= N; i++) {
    const b = L.createBot(`${P}${i}`);
    await L.waitSpawn(b, 60000);
    bots.push(b);
    await sleep(800);
  }
  for (const b of bots) {
    b.chat('/minijeux');
    await waitFor(() => /leqg:minijeux/.test(rcon(`data get entity ${b.username} Dimension`)), 10000, 300);
    b.chat('/qg rejoindre blockparty');
    await sleep(500);
  }
  console.log('PRETS');
  for (;;) {
    if (process.env.DANSE === '1') {
      for (const b of bots) rcon(`mjtest couleur ${b.username} oui`);
    }
    await sleep(300);
  }
})();
