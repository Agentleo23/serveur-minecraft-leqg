// Sommeil (module survie) : survie.yml règle players_sleeping_percentage à 100 sur les mondes de survie (tout le
// monde doit dormir, comme dans Minecraft de base) ; avec 3 joueurs dans le monde principal, 1 seul dormeur ne fait
// pas lever le jour. Témoin : à 33 %, ce seul dormeur suffit (le lit et le sommeil du bot marchent bien).
// Le scénario pose un lit près du point d'apparition (« Spawn : » de leqg info), passe en paisible le temps du test,
// puis remet tout en place (et la gamerule à 100, comme le ferait leqg reload).
// Usage : PORT=25681 RCON=25781 node survie-sommeil.js
const L = require('./bot-lib');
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
  const m = rcon('leqg info').match(/Spawn : \S+ (-?\d+) (-?\d+) (-?\d+)/);
  if (!m) throw new Error('leqg info : pas de ligne « Spawn : »');
  const [sx, sy, sz] = [parseInt(m[1]), parseInt(m[2]), parseInt(m[3])];
  const pct = rcon('gamerule players_sleeping_percentage').trim();
  check('gamerule réglée par survie.yml à 100', /set to:? 100\b/.test(pct), pct);
  const [d] = bots;
  // une petite dalle de pierre en l'air au-dessus du spawn : le lit et les joueurs ne dépendent pas du relief
  const fy = sy + 20;
  rcon('difficulty peaceful', 'weather clear', `fill ${sx - 4} ${fy} ${sz - 4} ${sx + 4} ${fy} ${sz + 4} minecraft:stone`,
    `fill ${sx - 4} ${fy + 1} ${sz - 4} ${sx + 4} ${fy + 3} ${sz + 4} minecraft:air`,
    `setblock ${sx + 3} ${fy + 1} ${sz + 2} minecraft:red_bed[facing=north,part=head]`,
    `setblock ${sx + 3} ${fy + 1} ${sz + 3} minecraft:red_bed[facing=north,part=foot]`,
    `tp ${d.username} ${sx + 4.5} ${fy + 1} ${sz + 3.5}`, `tp ${NAMES[1]} ${sx + 0.5} ${fy + 1} ${sz + 0.5}`,
    `tp ${NAMES[2]} ${sx - 2.5} ${fy + 1} ${sz + 0.5}`, 'time set 14000');
  await sleep(2500);
  const bed = d.blockAt(new Vec3(sx + 3, fy + 1, sz + 3));
  check('lit posé', bed && /bed/.test(bed.name), bed ? bed.name : 'null');

  // 1) 100 % : 1 dormeur sur 3 joueurs ne suffit pas (il faudrait les 3)
  let woke = false;
  d.once('wake', () => { woke = true; });
  const r1 = await sleepOnce(d, bed);
  await sleep(9000);
  const t1 = daytime();
  check('100 % : 1 dormeur sur 3 ne fait pas lever le jour', r1 === 'couché' && !woke && t1 >= 14000, `${r1}, réveillé : ${woke}, heure ${t1}`);
  try { await d.wake(); } catch (e) { /* déjà debout */ }
  await sleep(1500);

  // 2) témoin : à 33 %, ce même dormeur suffit
  rcon('gamerule players_sleeping_percentage 33', 'time set 14000');
  await sleep(1500);
  woke = false;
  d.once('wake', () => { woke = true; });
  const r2 = await sleepOnce(d, bed);
  await L.waitFor(() => woke, 15000, 250);
  const t2 = daytime();
  check('témoin 33 % : 1 dormeur sur 3 fait lever le jour', r2 === 'couché' && woke && t2 < 2000, `${r2}, réveillé : ${woke}, heure ${t2}`);

  // 3) leqg reload remet le réglage de survie.yml (et le dit dans leqg diag survie)
  const diagBefore = rcon('leqg diag survie');
  check('leqg diag survie signale la valeur changée', /players_sleeping_percentage vaut world : 33 au lieu de 100/.test(diagBefore),
    (diagBefore.match(/Sommeil[^\n]*/) || [''])[0]);
  rcon('leqg reload');
  const after = rcon('gamerule players_sleeping_percentage').trim();
  check('leqg reload : de nouveau 100', /set to:? 100\b/.test(after), after);

  rcon('difficulty normal', `fill ${sx - 4} ${fy} ${sz - 4} ${sx + 4} ${fy + 3} ${sz + 4} minecraft:air`, 'time set day');
  for (const b of bots) b.quit();
  await sleep(800);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2) });
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 120000);
