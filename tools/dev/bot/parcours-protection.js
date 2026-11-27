// Extrait pour parcours-ctl.js : le bot NAME tente de casser puis de poser un bloc à des positions
// données (dedans / dehors du Sanctuaire). Variables : NAME, TARGETS = [[x, y, z, standX, standZ], ...]
const bot = b(NAME);
const res = [];
async function dig (pos) {
  const blk = bot.blockAt(pos);
  if (!blk || blk.name === 'air') return 'déjà vide';
  try {
    await Promise.race([bot.dig(blk, true), sleep(6000).then(() => { bot.stopDigging(); throw new Error('délai'); })]);
  } catch (e) { /* refusé ou délai */ }
  await sleep(900);
  return blk.name + ' → ' + bot.blockAt(pos).name;
}
for (const [x, y, z, sx, sz] of TARGETS) {
  rcon(`tp ${NAME} ${sx} ${y + 1} ${sz}`);
  await sleep(1000);
  const pick = bot.inventory.items().find((i) => i.name === 'diamond_pickaxe');
  if (pick) await bot.equip(pick, 'hand');
  const pos = new Vec3(x, y, z);
  const d = await dig(pos);
  // pose : un bloc de terre sur le dessus du bloc visé (ou du sol si cassé)
  const dirt = bot.inventory.items().find((i) => i.name === 'dirt');
  let placed = 'pas de terre';
  if (dirt) {
    await bot.equip(dirt, 'hand');
    const ref = bot.blockAt(pos).name === 'air' ? bot.blockAt(pos.offset(0, -1, 0)) : bot.blockAt(pos);
    const above = ref.position.offset(0, 1, 0);
    try { await bot.placeBlock(ref, new Vec3(0, 1, 0)); } catch (e) { /* refusé */ }
    await sleep(900);
    placed = 'pose sur ' + ref.name + ' → ' + bot.blockAt(above).name;
  }
  res.push(`[${x},${y},${z}] casse: ${d} | ${placed}`);
}
return res.join('\n') + '\n' + msgs(NAME, 4);
