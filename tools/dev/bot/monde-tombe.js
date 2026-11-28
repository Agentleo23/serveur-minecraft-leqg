// Tombe GravesX dans un biome des datapacks de génération (Terralith…) : le bot est posé à la surface d'un biome
// choisi, meurt avec des objets, réapparaît comme un vrai joueur ; on vérifie que le biome est bien celui demandé,
// que GravesX annonce la tombe en français, et que la tombe (hologramme « Tombe : <pseudo> ») est là où il le dit.
//
// Usage : node monde-tombe.js <port> <port-rcon> <biome> [dimension] [pseudo]
//   ex. : node monde-tombe.js 25683 25783 terralith:yellowstone
//         node monde-tombe.js 25683 25783 minecraft:soul_sand_valley minecraft:the_nether
// Le biome est cherché par « locate biome » (depuis le point d'apparition, ou depuis 0 0 dans le Nether et l'End) ;
// le bot est posé au sol par « spreadplayers » (sous y = 110 dans le Nether, pas sur le plafond de bedrock). Serveur de test avec ViaVersion/ViaBackwards (protocole 1.20.4) et GravesX (réglages du pack,
// banc tools/dev/monde-banc.sh). Sortie 0 si tous les contrôles passent.
const mineflayer = require('mineflayer');
const { rcon: rconClient } = require('./rcon-client');

const port = parseInt(process.argv[2]);
const rconPort = parseInt(process.argv[3]);
const biome = process.argv[4] || 'terralith:yellowstone';
const dim = process.argv[5] || 'minecraft:overworld';
const NAME = process.argv[6] || 'Tombeur';
const inDim = `execute in ${dim} positioned 0 64 0 run`;
const under = dim === 'minecraft:the_nether' ? 'under 110 ' : '';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let fails = 0;
function check(ok, label, detail) {
  console.log(`${ok ? 'OK  ' : 'ÉCHEC'} ${label}${detail !== undefined ? ' — ' + detail : ''}`);
  if (!ok) fails++;
}

(async () => {
  const r = await rconClient(rconPort, 'test');
  const cmd = (c) => r.cmd(c);
  // depuis la console, « locate » cherche autour du point d'apparition du monde (de 0 0 dans les autres dimensions)
  const spawnLocate = await cmd(dim === 'minecraft:overworld' ? `locate biome ${biome}` : `${inDim} locate biome ${biome}`);
  const m = /\[(-?\d+), (-?\d+), (-?\d+)\]/.exec(spawnLocate);
  check(!!m, `« locate biome ${biome} » trouve le biome`, spawnLocate.trim());
  if (!m) process.exit(1);
  const [bx, bz] = [parseInt(m[1]), parseInt(m[3])];

  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: NAME, version: '1.20.4', auth: 'offline',
    respawn: false });
  const messages = [];
  bot.on('messagestr', (s) => { messages.push(s); console.log('   [chat]', s); });
  bot.on('kicked', (k) => { console.log('KICKED', JSON.stringify(k)); process.exit(2); });
  await new Promise((res, rej) => { bot.once('spawn', res); setTimeout(() => rej(new Error('pas de spawn')), 60000); });
  bot.setSettings({ locale: 'fr_fr' });   // GravesX choisit la langue d'après le client, comme les joueurs en français
  await cmd(`gamemode survival ${NAME}`);
  // À la surface, dans le biome : on essaie quelques points autour de la position trouvée (le biome est en 3D :
  // « locate » répond à y = 64, la surface peut être d'un autre biome).
  let placed = null;
  for (const [ox, oz] of [[0, 0], [16, 0], [0, 16], [-16, 0], [0, -16], [32, 32], [-32, -32], [32, -32], [-32, 32]]) {
    const x = bx + ox;
    const z = bz + oz;
    const sp = await cmd(`execute in ${dim} run spreadplayers ${x} ${z} 0 1 ${under}false ${NAME}`);
    if (/Could not spread/.test(sp)) {
      // spreadplayers refuse les îles flottantes de l'End : on pose le bot au sommet de la colonne, s'il y a du sol
      await cmd(`execute in ${dim} run forceload add ${x} ${z}`);
      await cmd(`execute in ${dim} positioned ${x} 0 ${z} positioned over motion_blocking_no_leaves unless block ~ ~-1 ~ minecraft:air run tp ${NAME} ~ ~ ~`);
      await cmd(`execute in ${dim} run forceload remove ${x} ${z}`);
    }
    await sleep(1500);
    const t = await cmd(`execute at ${NAME} if biome ~ ~ ~ ${biome}`);
    if (/Test passed/.test(t)) { placed = bot.entity.position.clone(); break; }
  }
  check(!!placed, `bot posé à la surface, dans le biome ${biome}`, placed ? placed.floored().toString() : 'aucun point');
  if (!placed) { bot.quit(); r.close(); process.exit(1); }
  await cmd(`clear ${NAME}`);
  await cmd(`give ${NAME} minecraft:oak_log 16`);
  await cmd(`give ${NAME} minecraft:diamond 3`);
  await cmd(`xp set ${NAME} 5 levels`);
  await sleep(1000);
  const before = messages.length;
  const dmg = await cmd(`damage ${NAME} 100 minecraft:generic`);
  check(/Applied|damage/i.test(dmg), 'le bot meurt (damage)', dmg.trim());
  await sleep(1500);
  bot.respawn();
  await sleep(4000);
  const after = messages.slice(before).join(' | ');
  // « ☠ Ton équipement t'attend dans ta tombe : X -2175.5, Y 151.5, Z 63.5 (Surface). »
  const pos = /X (-?\d+)(?:\.\d+)?[,\s]+Y (-?\d+)(?:\.\d+)?[,\s]+Z (-?\d+)/.exec(after);
  check(/t'attend dans ta tombe/.test(after), 'GravesX annonce la tombe en français', after || '(aucun message)');
  // Nom de la dimension, comme sur la carte web : Surface, Nether, End (language/fr-FR.yml du pack)
  const label = { 'minecraft:overworld': 'Surface', 'minecraft:the_nether': 'Nether', 'minecraft:the_end': 'End' }[dim];
  check(after.includes(`(${label}).`), `message : dimension nommée « ${label} »`, after);
  // Boussole de la tombe, donnée à la réapparition (loin de la tombe) : son texte cite la même dimension
  let compass = null;
  for (let i = 0; i < 25 && !compass; i++) {
    compass = bot.inventory.items().find((it) => /compass/.test(it.name));
    if (!compass) await sleep(200);
  }
  let compassText = '';
  if (compass) {
    const parts = [compass.customName || compass.displayName || compass.name];
    try { if (compass.customLore) parts.push(...compass.customLore); } catch (e) { /* pas de lore */ }
    compassText = parts.map((x) => (typeof x === 'string' ? x : JSON.stringify(x))).join(' | ');
  }
  check(compassText.includes(`Boussole de la tombe (${NAME})`) && compassText.includes(`${label} : X `),
    `boussole : « Boussole de la tombe (${NAME}) », « ${label} : X … »`, compassText || '(aucune boussole)');
  check(!!pos, 'position de la tombe dans le message', pos ? pos.slice(1).join(' ') : '?');
  if (pos) {
    // « X -2176.5 » = centre du bloc -2177 : le bloc de la tombe est la partie entière inférieure
    const [gx, gy, gz] = /X (-?[\d.]+)[,\s]+Y (-?[\d.]+)[,\s]+Z (-?[\d.]+)/.exec(after).slice(1).map((v) => Math.floor(parseFloat(v)));
    await cmd(`execute in ${dim} run forceload add ${gx} ${gz}`);   // le bot est réapparu loin : on garde la tombe chargée pour la vérifier
    await sleep(1500);
    // le texte de l'hologramme, lu morceau par morceau (« data get » tronque les longues réponses)
    let holo = '';
    for (let i = 0; i < 8; i++) {
      const part = await cmd(`execute in ${dim} positioned ${gx + 0.5} ${gy + 0.5} ${gz + 0.5} as @e[type=minecraft:text_display,distance=..3,sort=nearest,limit=1] run data get entity @s text.extra[${i}].text`);
      const t = /: "(.*)"\s*$/.exec(part.trim());
      if (t) holo += t[1];
    }
    check(holo.includes('Tombe : ') && holo.includes(NAME), `hologramme « Tombe : ${NAME} » au-dessus de la tombe`, JSON.stringify(holo));
    const b = await cmd(`execute in ${dim} positioned ${gx} ${gy} ${gz} if biome ~ ~ ~ ${biome}`);
    check(/Test passed/.test(b), `la tombe est dans le biome ${biome}`, b.trim());
    const block = await cmd(`execute in ${dim} if block ${gx} ${gy} ${gz} minecraft:player_head`);
    const block2 = await cmd(`execute in ${dim} if block ${gx} ${gy} ${gz} minecraft:player_wall_head`);
    check(/Test passed/.test(block) || /Test passed/.test(block2), `bloc de la tombe (tête de joueur) en ${gx} ${gy} ${gz}`, `${block.trim()} / ${block2.trim()}`);
    await cmd(`execute in ${dim} run forceload remove ${gx} ${gz}`);
  }
  bot.quit();
  r.close();
  console.log(fails === 0 ? 'TOUT EST BON' : fails === 1 ? '1 échec' : `${fails} échecs`);
  setTimeout(() => process.exit(fails === 0 ? 0 : 1), 500);
})().catch((e) => { console.log('ÉCHEC', e.message); process.exit(1); });
