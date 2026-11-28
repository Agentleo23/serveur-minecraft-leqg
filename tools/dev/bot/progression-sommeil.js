// Sommeil (module progression) : le Sanctuaire règle players_sleeping_percentage à 33 (chapitres.yml) ; avec
// 3 joueurs dans le monde principal, 1 seul dormeur fait lever le jour. Témoin : à 34 %, il en faudrait 2.
// Le scénario pose un lit sur la plateforme, passe en paisible le temps du test, puis remet tout en place.
// Usage : PORT=25682 RCON=25782 node progression-sommeil.js
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary, Vec3 } = L;

const NAMES = ['Dormeur', 'Veilleur1', 'Veilleur2'];

/** Heure du jour (0 à 23999) : en 26.3, « time query day » donne la frise « minecraft:day ». */
const daytime = () => {
  const m = rcon('time query day').match(/is at (\d+) tick/i);
  return m ? parseInt(m[1]) % 24000 : -1;
};

async function sleepOnce (bot, bed) {
  await bot.lookAt(bed.position.offset(0.5, 0.5, 0.5));
  await sleep(300);
  try {
    await bot.sleep(bed);
  } catch (e) {
    return 'refusé : ' + e.message;
  }
  return 'couché';
}

(async () => {
  const bots = [];
  for (const n of NAMES) {
    const b = createBot(n);
    await waitSpawn(b);
    bots.push(b);
    await sleep(4500); // limite de reconnexion du serveur
  }
  await sleep(3000);
  const m = rcon('leqg sanctuaire info').match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  const [cx, fy, cz] = [parseInt(m[1]), parseInt(m[2]), parseInt(m[3])];
  const pct = rcon('gamerule players_sleeping_percentage').trim();
  check('gamerule réglée par le Sanctuaire à 33', /set to:? 33\b/.test(pct), pct);
  const [d] = bots;
  const fx = cx + 3; const fz = cz + 3;
  rcon('difficulty peaceful', 'weather clear', `setblock ${fx} ${fy + 1} ${fz - 1} minecraft:red_bed[facing=north,part=head]`,
    `setblock ${fx} ${fy + 1} ${fz} minecraft:red_bed[facing=north,part=foot]`, `tp ${d.username} ${fx + 1.5} ${fy + 1} ${fz + 0.5}`,
    `tp ${NAMES[1]} ${cx + 0.5} ${fy + 1} ${cz + 0.5}`, `tp ${NAMES[2]} ${cx - 2.5} ${fy + 1} ${cz + 0.5}`, 'time set 14000');
  await sleep(2500);
  const bed = d.blockAt(new Vec3(fx, fy + 1, fz));
  check('lit posé', bed && /bed/.test(bed.name), bed ? bed.name : 'null');

  // 1) 33 % : 1 dormeur sur 3 joueurs suffit
  let woke = false;
  d.once('wake', () => { woke = true; });
  const r1 = await sleepOnce(d, bed);
  await L.waitFor(() => woke, 15000, 250);
  const t1 = daytime();
  check('33 % : 1 dormeur sur 3 fait lever le jour', r1 === 'couché' && woke && t1 < 2000, `${r1}, réveillé : ${woke}, heure ${t1}`);

  // 2) témoin : à 34 %, il faut 2 dormeurs sur 3
  rcon('gamerule players_sleeping_percentage 34', 'time set 14000');
  await sleep(1500);
  woke = false;
  d.once('wake', () => { woke = true; });
  const r2 = await sleepOnce(d, bed);
  await sleep(9000);
  const t2 = daytime();
  check('témoin 34 % : 1 dormeur sur 3 ne suffit pas', r2 === 'couché' && !woke && t2 >= 14000, `${r2}, réveillé : ${woke}, heure ${t2}`);
  try { await d.wake(); } catch (e) { /* déjà debout */ }

  rcon('gamerule players_sleeping_percentage 33', 'difficulty normal', `setblock ${fx} ${fy + 1} ${fz} minecraft:air`,
    `setblock ${fx} ${fy + 1} ${fz - 1} minecraft:air`, 'time set day');
  for (const b of bots) b.quit();
  await sleep(800);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 120000);
