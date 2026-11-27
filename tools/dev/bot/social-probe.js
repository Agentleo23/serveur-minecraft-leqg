// Sonde rapide (banc local) : ce que reçoit un admin en /ecoute pendant quelques secondes.
// Usage : node social-probe.js <port-jeu> <port-rcon> [secondes]
const L = require('./social-lib');
const { rcon } = require('./rcon-client');

(async () => {
  const port = parseInt(process.argv[2] || '25654');
  const r = await rcon(parseInt(process.argv[3] || '25754'), 'test');
  const secs = parseInt(process.argv[4] || '6');
  const a = await L.makeBot(port, 'Admin');
  await L.sleep(2000);
  await r.cmd('op Admin');
  const t = Date.now();
  a.chat('/ecoute');
  await L.sleep(secs * 1000);
  console.log(a.log.filter((e) => e.t >= t).map((e) => `${e.t - t} ms ${e.kind} ${e.text}`).join('\n'));
  a.chat('/ecoute off');
  await L.sleep(500);
  a.quit();
  r.close();
  process.exit(0);
})();
