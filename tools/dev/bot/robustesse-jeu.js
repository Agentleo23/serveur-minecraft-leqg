// Scénarios du test de ROBUSTESSE (persistance, charge) sur le plugin intégré.
// Usage :
//   node robustesse-jeu.js <port> <rcon> jouer            3 bots : chat (proche, « ! »), un joueur rendu muet, un
//                                                       tableau masqué (/hud), des radios données et allumées
//   node robustesse-jeu.js <port> <rcon> charge <minutes> 6 bots pendant N minutes autour du point d'apparition
//                                                       (marche et saute sans arrêt : le tableau à droite de chacun
//                                                       change plusieurs fois par seconde ; chat, une radio) ; TPS et
//                                                       part de LEQG (leqg diag perf) relevés à chaque minute
//   node robustesse-jeu.js <port> <rcon> rester <s>       un bot reste près du point d'apparition et affiche tout
//                                                       ce qu'il reçoit
// Le résumé (état attendu) est écrit en JSON sur la dernière ligne (« ETAT {...} »).
process.env.PORT = process.argv[2] || '25681';
process.env.RCON = process.argv[3] || '25781';
const { rcon, createBot, waitSpawn, sleep, Vec3 } = require('./bot-lib');

const mode = process.argv[4] || 'jouer';

/** Le point d'apparition du monde principal (« Spawn : world X Y Z » de leqg info). */
function spawn () {
  const out = rcon('leqg info');
  const m = out.match(/Spawn : (\S+) (-?\d+) (-?\d+) (-?\d+)/);
  if (!m) throw new Error('Spawn introuvable dans leqg info : ' + out);
  return { world: m[1], x: parseInt(m[2]), y: parseInt(m[3]), z: parseInt(m[4]) };
}

async function connect (names) {
  const bots = [];
  for (const n of names) {
    const b = createBot(n);
    await waitSpawn(b);
    bots.push(b);
    await sleep(4500); // limite de reconnexion du serveur (connection-throttle)
  }
  return bots;
}

async function jouer () {
  const s = spawn();
  const bots = await connect(['Robu1', 'Robu2', 'Robu3']);
  bots.forEach((b, i) => rcon(`execute in minecraft:overworld positioned ${s.x + i * 3} 0 ${s.z} positioned over motion_blocking_no_leaves run tp ${b.username} ~ ~ ~`));
  await sleep(1500);
  bots[0].chat('Salut la compagnie');
  bots[1].chat('!Coucou tout le monde');
  await sleep(800);
  rcon('mute Robu3 2h test de robustesse');
  bots[1].chat('/hud');
  rcon('op Robu1');
  bots[0].chat('/radio donner Robu1 5');
  bots[0].chat('/radio donner Robu2 9');
  await sleep(1200);
  for (const b of [bots[0], bots[1]]) {
    const radio = b.inventory.items().find((i) => i.name === 'echo_shard');
    if (radio) { await b.equip(radio, 'hand'); await sleep(300); b.chat('/radio on'); }
  }
  rcon('deop Robu1');
  await sleep(1500);
  const etat = { info: rcon('leqg info') };
  console.log(etat.info);
  rcon('leqg save');
  await sleep(1500);
  for (const b of bots) b.quit();
  await sleep(1000);
  console.log('ETAT ' + JSON.stringify({ muets: (etat.info.match(/(\d+) muets?/) || [])[1],
    tableau: (etat.info.match(/Tableau : ([^\n]*)/) || [])[1] }));
}

async function charge (minutes) {
  const s = spawn();
  const names = ['Charge1', 'Charge2', 'Charge3', 'Charge4', 'Charge5', 'Charge6'];
  const bots = await connect(names);
  const spots = names.map((n, i) => [s.x + 0.5 + Math.cos(i) * 12, s.z + 0.5 + Math.sin(i) * 12]);
  bots.forEach((b, i) => rcon(`execute in minecraft:overworld positioned ${spots[i][0]} 0 ${spots[i][1]} positioned over motion_blocking_no_leaves run tp ${b.username} ~ ~ ~`));
  await sleep(1500);
  // une radio allumée en main (canal 3) + un récepteur
  rcon('op Charge1');
  bots[0].chat('/radio donner Charge1');
  bots[0].chat('/radio donner Charge3');
  await sleep(800);
  rcon('deop Charge1');
  for (const b of [bots[0], bots[2]]) {
    const radio = b.inventory.items().find((i) => i.name === 'echo_shard');
    if (radio) { await b.equip(radio, 'hand'); await sleep(300); b.chat('/radio on'); b.chat('/radio freq 3'); }
  }
  const end = Date.now() + minutes * 60000;
  let t = 0;
  const phrases = ['On va où ?', 'Il me faut du bois', 'Qui a du pain ?', 'gg', '!Coucou tout le monde', 'Regardez ce biome'];
  rcon('leqg diag perf 50');
  while (Date.now() < end) {
    t++;
    bots.forEach((b, i) => {
      if (!b.entity) return;
      // marche en rond (le tableau change : position, direction, parfois le biome), saute de temps en temps
      const ang = (t / 6 + i) % (2 * Math.PI);
      const target = new Vec3(spots[i][0] + Math.cos(ang) * 10, b.entity.position.y, spots[i][1] + Math.sin(ang) * 10);
      b.lookAt(target, true).catch(() => {});
      b.setControlState('forward', true);
      b.setControlState('sprint', t % 5 === 0);
      b.setControlState('jump', t % 7 === i);
      if (t % (20 + i * 3) === 0) b.chat(phrases[(t + i) % phrases.length]);
    });
    await sleep(1000);
    if (t % 60 === 0) {
      const d = rcon('leqg diag serveur').split('\n').filter((l) => /TPS|Mémoire/.test(l)).join(' | ');
      const perf = rcon('leqg diag perf dernier').split('\n').filter((l) => /Profil du thread principal|survie\./.test(l)).slice(0, 4)
        .join(' | ');
      console.log(`[${Math.round(t / 60)} min] ${d}\n   ${perf}`);
      rcon('leqg diag perf 50');
    }
  }
  for (const b of bots) b.quit();
  await sleep(1000);
}

/** Un bot reste près du point d'apparition (chunks chargés) et affiche tout ce qu'il reçoit. */
async function rester (seconds) {
  const s = spawn();
  const [b] = await connect(['Reste1']);
  rcon(`execute in minecraft:overworld positioned ${s.x} 0 ${s.z} positioned over motion_blocking_no_leaves run tp Reste1 ~ ~ ~`);
  b.on('messagestr', (m) => console.log('MSG', m));
  await sleep(seconds * 1000);
  b.quit();
  await sleep(500);
}

(async () => {
  if (mode === 'jouer') await jouer();
  else if (mode === 'charge') await charge(parseFloat(process.argv[5] || '5'));
  else if (mode === 'rester') await rester(parseInt(process.argv[5] || '60'));
  else { console.error('Mode inconnu : ' + mode); process.exit(2); }
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(2); });
