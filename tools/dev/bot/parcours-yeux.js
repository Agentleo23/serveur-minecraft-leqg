// Extrait pour parcours-ctl.js : le bot NAME pose des yeux de l'Ender dans les cadres du Sceau.
// Variables attendues (préfixe) : NAME, Y (niveau des cadres = sol de la plateforme),
// FRAMES = [[fx, fz, sx, sz], ...] (cadre visé, position où se tenir).
const bot = b(NAME);
const res = [];
for (const [fx, fz, sx, sz] of FRAMES) {
  rcon(`tp ${NAME} ${sx} ${Y + 1} ${sz}`);
  await sleep(900);
  const eye = bot.inventory.items().find((i) => i.name === 'ender_eye');
  if (!eye) { res.push('pas d\'œil'); break; }
  await bot.equip(eye, 'hand');
  const frame = bot.blockAt(new Vec3(fx, Y, fz));
  await bot.lookAt(new Vec3(fx + 0.5, Y + 0.9, fz + 0.5), true);
  await sleep(350);
  try { await bot.activateBlock(frame, new Vec3(0, 1, 0)); } catch (e) { res.push('err ' + e.message); }
  await sleep(700);
  const after = bot.blockAt(new Vec3(fx, Y, fz));
  res.push(`${fx},${fz}:${after.name === 'end_portal_frame' ? after.getProperties().eye : after.name}`);
}
return res.join(' ') + '\n' + msgs(NAME, 4);
