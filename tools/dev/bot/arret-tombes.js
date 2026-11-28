// Où GravesX pose les tombes avec les réglages du pack (server/pack/plugins/GravesX/config/aa-leqg.yml).
//
// Le défaut corrigé : mourir sur le bloc d'une tombe déjà là envoyait la nouvelle tombe tout droit vers le bas, à
// travers le sol, jusqu'à la première grotte (18 et 47 blocs sous le point d'apparition, dans l'ancienne édition). Le pack coupe la « chute au sol »
// (placement.ground: false) : la nouvelle tombe va juste au-dessus de la première, ou sur un bloc voisin. Et une tombe
// de noyé remonte à la surface (water-top: true, water-bottom: false) au lieu de « couler » jusqu'à une eau trouvée bien
// plus bas.
//
// Usage : node arret-tombes.js <port-jeu> <port-rcon> [spawn] [champ] [tete] [eau] [lave] [air]   (sans argument : tous)
//   (serveur lancé par tools/dev/start-test-server.sh … --prod : GravesX avec les réglages du pack ; RCON « test »)
//   spawn : deux morts sur le bloc du point d'apparition du monde (« Spawn : » de leqg info) → la 1re tombe sur ce
//           bloc, la 2e sur un bloc voisin
//           (au plus 1 bloc plus haut ou plus bas), pas sous le sol ; les deux se récupèrent (accroupi + clic droit).
//           Pour la 2e mort, le bot est placé DANS le bloc de la 1re tombe : c'est ainsi que la tombe partait sous
//           le sol, mais un vrai joueur ne peut pas y être (voir tete)
//   champ : pareil sur un sol libre à une vingtaine de blocs du spawn
//   tete  : deux morts au même bloc sur un autre sol libre, la 2e debout SUR la tête de la 1re tombe (y + 0,5),
//           comme un vrai joueur revenu à cet endroit : où qu'il se tienne dans ce bloc, il touche la tête (un
//           demi-bloc de haut) et monte dessus → la 2e tombe juste au-dessus de la 1re (même colonne, un bloc plus
//           haut) ; récupération de la plus haute d'abord
//   eau   : bassin d'eau de 3 × 3 × 3 (fond de pierre) creusé par RCON, deux morts au milieu → la 1re tombe remonte
//           à la surface (water-top), la 2e reste dans le bassin, jamais en dessous ; récupération depuis le bord
//   lave  : fosse de lave de 3 × 3 × 2 creusée par RCON ; le bot marche au bord puis meurt dans la lave → tombe sur la
//           terre ferme au bord (dernier bloc sûr), pas dans la lave ni dessous ; récupération
//   air   : mort 4 blocs au-dessus du sol → la tombe reste là où le joueur est mort (revers de ground: false) et se
//           récupère depuis le sol, juste en dessous
// Le terrain creusé est rebouché (terre) à la fin. Dernière ligne : « VERDICT : OK (n/n) » ou « VERDICT : ÉCHEC (k/n) ».
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { rcon } = require('./rcon-client');

const PORT = parseInt(process.argv[2] || '25690');
const RCON_PORT = parseInt(process.argv[3] || '25790');
const ASKED = process.argv.slice(4);
const RUN = (k) => ASKED.length === 0 || ASKED.includes(k);
const NAME = process.env.BOT || 'Tombes1';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const results = [];
function check(ok, label, detail = '') {
  results.push({ ok, label });
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${label}${detail ? ' — ' + detail : ''}`);
  return ok;
}
function verdict() {
  const failed = results.filter((r) => !r.ok).length;
  console.log(`VERDICT : ${failed ? 'ÉCHEC' : 'OK'} (${results.length - failed}/${results.length})`);
  process.exit(failed ? 1 : 0);
}

let r; let bot;
const messages = [];
const fmt = (v) => `${v.x} ${v.y} ${v.z}`;

async function isBlock(v, block) {
  return /Test passed/.test(await r.cmd(`execute if block ${v.x} ${v.y} ${v.z} ${block}`));
}

/** Hauteur des pieds sur le sol de la colonne (x, z), feuilles ignorées (par RCON, avec un marqueur). */
async function surface(x, z) {
  await r.cmd(`execute positioned ${x + 0.5} 0 ${z + 0.5} positioned over motion_blocking_no_leaves run summon minecraft:marker ~ ~ ~ {Tags:["leqg_sonde"]}`);
  const out = await r.cmd('data get entity @e[type=minecraft:marker,tag=leqg_sonde,limit=1] Pos');
  await r.cmd('kill @e[type=minecraft:marker,tag=leqg_sonde]');
  const m = /\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/.exec(out);
  return m ? Math.round(parseFloat(m[2])) : null;
}

/** Bloc de sol ordinaire (pas d'eau, de lave, de feuilles ni de tête) sous les pieds, et de la place au-dessus. */
async function plainGround(x, y, z) {
  const below = { x, y: y - 1, z };
  for (const bad of ['#minecraft:leaves', 'minecraft:water', 'minecraft:lava', 'minecraft:player_head', 'minecraft:player_wall_head']) {
    if (await isBlock(below, bad)) return false;
  }
  return (await isBlock({ x, y, z }, 'minecraft:air')) && (await isBlock({ x, y: y + 1, z }, 'minecraft:air'));
}

/** Sols libres et plats (5 × 5 à la même hauteur), à `d1`..`d2` blocs du spawn, dans les 9 chunks de départ. */
async function freeSpots(sp, box, d1, d2, n) {
  const out = [];
  for (let d = d1; d <= d2 && out.length < n; d += 3) {
    for (let a = 0; a < 24 && out.length < n; a++) {
      const x = Math.round(sp.x + d * Math.cos(a * Math.PI / 12));
      const z = Math.round(sp.z + d * Math.sin(a * Math.PI / 12));
      if (x - 3 < box.x1 || x + 3 > box.x2 || z - 3 < box.z1 || z + 3 > box.z2) continue;
      if (out.some((o) => Math.abs(o.x - x) < 8 && Math.abs(o.z - z) < 8)) continue;
      const y = await surface(x, z);
      if (y == null || !(await plainGround(x, y, z))) continue;
      let flat = true;
      for (let dx = -2; dx <= 2 && flat; dx++) {
        for (let dz = -2; dz <= 2 && flat; dz++) {
          if ((dx || dz) && (await surface(x + dx, z + dz)) !== y) flat = false;
        }
      }
      if (flat && (await plainGround(x + 2, y, z)) && (await surface(x + 3, z)) === y && (await plainGround(x + 3, y, z))) {
        out.push({ x, y, z });
      }
    }
  }
  return out;
}

/** Tue le bot là où il est (après une téléportation éventuelle) et rend la position de sa tombe (message du chat). */
async function die(label, tp, wait = 1500) {
  await r.cmd(`gamemode survival ${NAME}`);
  await r.cmd(`clear ${NAME}`);
  await r.cmd(`give ${NAME} minecraft:oak_log 3`);
  if (tp) await r.cmd(`tp ${NAME} ${tp.x + 0.5} ${tp.y} ${tp.z + 0.5}`);
  if (wait) await sleep(wait);
  const before = messages.length;
  await r.cmd(`damage ${NAME} 100 minecraft:generic`);
  let grave = null;
  for (let i = 0; i < 30 && !grave; i++) {
    await sleep(150);
    const m = /t'attend dans ta tombe : X (-?[\d.]+), Y (-?[\d.]+), Z (-?[\d.]+)/.exec(messages.slice(before).join(' '));
    if (m) grave = new Vec3(Math.floor(+m[1]), Math.floor(+m[2]), Math.floor(+m[3]));
  }
  await sleep(1500);
  bot.respawn();
  await sleep(2500);
  console.log(`   ${label} : tombe ${grave ? fmt(grave) : '(aucun message)'}`);
  return grave;
}

/** Récupère une tombe (accroupi + clic droit) depuis `from` (pieds), et dit si GravesX l'a rendue. */
async function loot(grave, from) {
  const before = messages.length;
  await r.cmd(`gamemode survival ${NAME}`);
  await r.cmd(`tp ${NAME} ${from.x + 0.5} ${from.y} ${from.z + 0.5}`);
  await sleep(2000);
  const block = bot.blockAt(grave);
  if (!block || !/head/.test(block.name)) return `pas de tête vue par le bot en ${fmt(grave)} (${block ? block.name : 'null'})`;
  await bot.lookAt(grave.offset(0.5, 0.3, 0.5));
  await sleep(300);
  bot.setControlState('sneak', true);
  await sleep(500);
  await bot.activateBlock(block).catch(() => {});
  await sleep(2000);
  bot.setControlState('sneak', false);
  const ok = messages.slice(before).some((m) => /Tombe récupérée/.test(m)) && !(await isBlock(grave, 'minecraft:player_head'));
  return ok ? null : `pas de « Tombe récupérée » pour ${fmt(grave)}`;
}

const near = (a, b, h = 1, v = 1) => a && b && Math.abs(a.x - b.x) <= h && Math.abs(a.z - b.z) <= h && Math.abs(a.y - b.y) <= v;

/** Deux morts sur le même bloc. onHead : pour la 2e, le bot se tient SUR la tête de la 1re tombe (y + 0,5), sinon
 *  DANS son bloc. Chaque tombe se récupère depuis le bloc au-dessus d'elle (debout sur la tête), la plus haute d'abord. */
async function twoDeaths(label, spot, { onHead = false } = {}) {
  const g1 = await die(`${label}, 1re mort`, spot);
  const g2 = await die(`${label}, 2e mort au même bloc${onHead ? ', debout sur la tête de la 1re tombe' : ''}`,
    onHead ? { x: spot.x, y: spot.y + 0.5, z: spot.z } : spot);
  check(!!g1 && g1.equals(new Vec3(spot.x, spot.y, spot.z)), `${label} : 1re tombe sur le bloc de la mort`, g1 ? fmt(g1) : 'aucune');
  const gap = g2 ? `${fmt(g2)} (écart ${g2.x - spot.x} ${g2.y - spot.y} ${g2.z - spot.z})` : 'aucune';
  if (onHead) {
    check(!!g2 && g2.equals(new Vec3(spot.x, spot.y + 1, spot.z)), `${label} : 2e tombe juste au-dessus de la 1re`, gap);
  } else {
    check(!!g2 && !g2.equals(g1 || new Vec3(0, -999, 0)) && near(g2, spot), `${label} : 2e tombe sur un bloc voisin (pas sous le sol)`, gap);
  }
  for (const [i, g] of [[1, g1], [2, g2]].filter(([, g]) => g).sort((a, b) => b[1].y - a[1].y)) {
    const err = await loot(g, { x: g.x, y: g.y + 1, z: g.z });
    check(!err, `${label} : tombe ${i} récupérée`, err || fmt(g));
  }
}

async function main() {
  r = await rcon(RCON_PORT, 'test');
  bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: NAME, version: '1.20.4', auth: 'offline', respawn: false });
  bot.on('messagestr', (m) => { messages.push(m); if (process.env.VERBOSE) console.log('   [chat] ' + m); });
  bot.on('kicked', (k) => console.log('KICKED', JSON.stringify(k)));
  bot.on('error', (e) => console.log('ERROR', e.message));
  await new Promise((res, rej) => { bot.once('spawn', res); setTimeout(() => rej(new Error('pas de spawn')), 30000); });
  bot.setSettings({ locale: 'fr_fr' });
  await sleep(4000);

  // le point d'apparition du monde principal, d'après « leqg info » (« Spawn : world 80 69 -112 »)
  const info = await r.cmd('leqg info');
  const m = /Spawn : \S+ (-?\d+) (-?\d+) (-?\d+)/.exec(info);
  if (!m) throw new Error('leqg info illisible (pas de ligne « Spawn : … ») : ' + info.slice(0, 200));
  const [sx, sy, sz] = m.slice(1).map(Number);
  const [cx, cz] = [Math.floor(sx / 16), Math.floor(sz / 16)];
  const sp = { x: sx, y: sy, z: sz };
  const box = { x1: (cx - 1) * 16, x2: (cx + 2) * 16 - 1, z1: (cz - 1) * 16, z2: (cz + 2) * 16 - 1 };
  await r.cmd(`forceload add ${box.x1} ${box.z1} ${box.x2} ${box.z2}`);
  const spots = await freeSpots(sp, box, 10, 30, 5);
  console.log(`SPAWN ${fmt(sp)} ; sols libres : ${spots.map(fmt).join(' ; ') || 'aucun'}`);
  const fill = [];

  try {
    if (RUN('spawn')) {
      await twoDeaths('spawn', sp);
    }
    if (RUN('champ')) {
      if (!check(spots.length >= 1, 'sol libre pour le champ', `${spots.length} trouvés`)) throw new Error('pas de sol libre');
      await twoDeaths('champ', spots[0]);
    }
    // (la tête, l'eau, la lave et la mort en l'air reprennent le sol du champ, nettoyé, s'il n'y en a pas d'autre)
    if (RUN('tete') && check(spots.length >= 1, 'sol libre pour la mort debout sur une tête', `${spots.length} trouvés`)) {
      await twoDeaths('debout sur la tête', spots[4] || spots[0], { onHead: true });
    }
    if (RUN('eau') && check(spots.length >= 1, 'sol libre pour le bassin', `${spots.length} trouvés`)) {
      const w = spots[1] || spots[0];
      fill.push(`${w.x - 1} ${w.y - 3} ${w.z - 1} ${w.x + 1} ${w.y - 1} ${w.z + 1}`);
      // fond de pierre : l'eau ne fuit pas dans une grotte en dessous
      await r.cmd(`fill ${w.x - 2} ${w.y - 4} ${w.z - 2} ${w.x + 2} ${w.y - 4} ${w.z + 2} minecraft:stone`);
      await r.cmd(`fill ${w.x - 1} ${w.y - 3} ${w.z - 1} ${w.x + 1} ${w.y - 1} ${w.z + 1} minecraft:water`);
      await sleep(1000);
      const inPool = (g) => g && Math.abs(g.x - w.x) <= 1 && Math.abs(g.z - w.z) <= 1 && g.y >= w.y - 3 && g.y <= w.y;
      const g1 = await die('eau, 1re mort', { x: w.x, y: w.y - 2, z: w.z }, 800);
      const g2 = await die('eau, 2e mort au même endroit', { x: w.x, y: w.y - 2, z: w.z }, 800);
      check(inPool(g1) && g1.y === w.y, 'eau : 1re tombe remontée à la surface du bassin', g1 ? fmt(g1) : 'aucune');
      check(inPool(g2) && !g2.equals(g1), 'eau : 2e tombe dans le bassin aussi (jamais en dessous)', g2 ? fmt(g2) : 'aucune');
      for (const [i, g] of [[1, g1], [2, g2]]) {
        if (!g) continue;
        const err = await loot(g, { x: w.x + 2, y: w.y, z: w.z });
        check(!err, `eau : tombe ${i} récupérée (depuis le bord)`, err || fmt(g));
      }
      await r.cmd(`fill ${fill.pop()} minecraft:dirt`); // bassin rebouché
    }
    if (RUN('lave') && check(spots.length >= 1, 'sol libre pour la fosse de lave', `${spots.length} trouvés`)) {
      const l = spots[2] || spots[0];
      fill.push(`${l.x - 1} ${l.y - 2} ${l.z - 1} ${l.x + 1} ${l.y - 1} ${l.z + 1}`);
      await r.cmd(`fill ${l.x - 1} ${l.y - 2} ${l.z - 1} ${l.x + 1} ${l.y - 1} ${l.z + 1} minecraft:lava`);
      await r.cmd(`gamemode survival ${NAME}`);
      await r.cmd(`tp ${NAME} ${l.x + 3.5} ${l.y} ${l.z + 0.5} 90 0`);
      await sleep(1500);
      // un pas vers la fosse : GravesX note le dernier bloc sûr où le joueur a marché
      bot.setControlState('forward', true);
      await sleep(350);
      bot.setControlState('forward', false);
      await sleep(800);
      const edge = bot.entity.position.floored();
      const g = await die('lave', { x: l.x, y: l.y - 1, z: l.z }, 300);
      const onGround = g && !(await isBlock(g, 'minecraft:lava')) && Math.abs(g.x - l.x) <= 4 && Math.abs(g.z - l.z) <= 4 && g.y >= l.y - 1;
      check(!!onGround && !(Math.abs(g.x - l.x) <= 1 && Math.abs(g.z - l.z) <= 1 && g.y < l.y),
        'lave : tombe hors de la lave, au bord de la fosse', g ? `${fmt(g)} (bot au bord en ${fmt(edge)})` : 'aucune');
      await r.cmd(`fill ${fill[fill.length - 1]} minecraft:dirt`); // la lave part avant de récupérer
      fill.pop();
      if (g) {
        const err = await loot(g, { x: g.x, y: g.y + 1, z: g.z });
        check(!err, 'lave : tombe récupérée', err || fmt(g));
      }
    }
    if (RUN('air') && check(spots.length >= 1, 'sol libre pour la mort en l\'air', `${spots.length} trouvés`)) {
      const a = spots[3] || spots[0];
      const g = await die('air (4 blocs au-dessus du sol)', { x: a.x, y: a.y + 4, z: a.z }, 0);
      check(!!g && g.x === a.x && g.z === a.z && g.y >= a.y && g.y <= a.y + 4,
        'air : tombe là où le joueur est mort (au-dessus du sol, pas dessous)', g ? `${fmt(g)} (sol à ${a.y})` : 'aucune');
      if (g) {
        const err = await loot(g, { x: a.x, y: a.y, z: a.z });
        check(!err, 'air : tombe récupérée depuis le sol, juste en dessous', err || fmt(g));
      }
    }
  } finally {
    for (const f of fill) await r.cmd(`fill ${f} minecraft:dirt`);
    await r.cmd(`forceload remove ${box.x1} ${box.z1} ${box.x2} ${box.z2}`);
  }
  bot.quit();
  r.close();
  await sleep(800);
  verdict();
}

main().catch((e) => { console.log('ERREUR', e.message); check(false, 'déroulé du test', e.message); verdict(); });
setTimeout(() => { console.log('TIMEOUT global'); check(false, 'durée du test'); verdict(); }, 420000);
