// Script de diagnostic ponctuel (wagonnet, chorus, élytres, particules) — affiche tout ce qui se passe.
const L = require('./brume-lib');
const { rcon, serverPos, createBot, waitSpawn, tpGround, sleep, Vec3 } = L;
const NAME = process.env.BOT || 'BotDebug';

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(1500);
  rcon(`gamemode survival ${NAME}`, `effect give ${NAME} minecraft:resistance infinite 255 true`);
  const what = process.argv[2] || 'cart';
  if (what === 'cart') {
    await tpGround(bot, 100.5, -94.5, -90);
    const p = bot.entity.position;
    const y = Math.floor(p.y);
    console.log(rcon(`fill 103 ${y - 1} -94 118 ${y - 1} -94 minecraft:stone`, `fill 103 ${y} -94 118 ${y + 2} -94 minecraft:air`,
      `fill 103 ${y} -94 118 ${y} -94 minecraft:powered_rail[shape=east_west,powered=true]`, `fill 103 ${y - 1} -94 118 ${y - 1} -94 minecraft:redstone_block`,
      `summon minecraft:minecart 104.5 ${y} -93.5 {Tags:["dbg"]}`));
    await sleep(500);
    console.log(rcon(`ride ${NAME} mount @e[type=minecraft:minecart,tag=dbg,limit=1]`));
    await sleep(500);
    console.log(rcon(`data merge entity @e[type=minecraft:minecart,tag=dbg,limit=1] {Motion:[0.6d,0.0d,0.0d]}`));
    for (let i = 0; i < 16; i++) {
      await sleep(250);
      const c = rcon(`data get entity @e[type=minecraft:minecart,tag=dbg,limit=1] Pos`).split('\n')[1];
      const v = rcon(`data get entity ${NAME} RootVehicle.Entity.id`).split('\n')[1];
      console.log(i, c, '| joueur', JSON.stringify(serverPos(NAME)), '|', v);
    }
    rcon(`ride ${NAME} dismount`, 'kill @e[type=minecraft:minecart,tag=dbg]', `fill 103 ${y - 1} -94 118 ${y} -94 minecraft:sand`);
  } else if (what === 'chorus') {
    rcon(`give ${NAME} minecraft:chorus_fruit 8`);
    await sleep(800);
    for (let i = 0; i < 4; i++) {
      await tpGround(bot, 100.5, -100.5, -90);
      const item = bot.inventory.items().find((it) => it.name === 'chorus_fruit');
      console.log('chorus restants', item && item.count);
      await bot.equip(item, 'hand');
      try { await bot.consume(); console.log('mangé') } catch (e) { console.log('consume', e.message) }
      await sleep(800);
      console.log('pos', JSON.stringify(serverPos(NAME)));
    }
  } else if (what === 'particles') {
    const ids = {};
    bot._client.on('world_particles', (d) => { ids[d.particleId] = (ids[d.particleId] || 0) + 1 });
    await tpGround(bot, 88.5, -104.5, -90);
    await sleep(3000);
    console.log('centre', JSON.stringify(ids));
    for (const k of Object.keys(ids)) delete ids[k];
    await tpGround(bot, 109.5, -104.5, -90);
    await sleep(2000);
    console.log('bord', JSON.stringify(ids));
  } else if (what === 'portal') {
    await tpGround(bot, 92.5, -112.5, 180);
    const y = Math.floor(bot.entity.position.y);
    console.log(rcon(`fill 93 ${y} -118 96 ${y + 4} -118 minecraft:obsidian`, `fill 94 ${y + 1} -118 95 ${y + 3} -118 minecraft:air`,
      `setblock 94 ${y + 1} -118 minecraft:fire`));
    await sleep(800);
    console.log(rcon(`execute if block 94 ${y + 1} -118 minecraft:nether_portal`, `tp ${NAME} 94.5 ${y + 1} -117.5`));
    for (let i = 0; i < 20; i++) {
      await sleep(1000);
      console.log(i, L.serverDim(NAME), JSON.stringify(serverPos(NAME)), rcon(`data get entity ${NAME} PortalCooldown`).split('\n')[1],
        rcon(`execute at ${NAME} if block ~ ~ ~ minecraft:nether_portal`).split('\n')[1]);
    }
  } else if (what === 'flint') {
    await tpGround(bot, 92.5, -114.5, 180);
    const y = 71;
    console.log(rcon(`fill 93 ${y} -118 96 ${y + 4} -118 minecraft:obsidian`, `fill 94 ${y + 1} -118 95 ${y + 3} -118 minecraft:air`,
      `give ${NAME} minecraft:flint_and_steel 1`, `give ${NAME} minecraft:torch 4`));
    await sleep(1000);
    bot.on('messagestr', (m) => console.log('MSG', m));
    if (process.argv[3] === 'message') {
      console.log(rcon('leqg brume info'), rcon(`tellraw ${NAME} "bonjour"`));
      await sleep(4500);
    }
    if (process.argv[3] === 'lueur') {
      bot.chat('/brume info');
      await sleep(4500);
    }
    if (process.argv[3] === 'attente') {
      await sleep(4500);
      await bot.lookAt(new Vec3(94.5, y + 1, -117.5), true);
      await sleep(300);
    }
    if (process.argv[3] === 'avecfeu') {
      console.log(rcon(`setblock 94 ${y + 1} -118 minecraft:fire`));
      await sleep(800);
      console.log(rcon(`setblock 94 ${y + 1} -118 minecraft:air`));
      await sleep(3500);
      await bot.lookAt(new Vec3(94.5, y + 1, -117.5), true);
      await sleep(300);
    }
    for (const it of ['torch', 'flint_and_steel']) {
      await bot.equip(bot.inventory.items().find((i) => i.name === it), 'hand');
      const target = it === 'torch' ? new Vec3(92, 70, -116) : new Vec3(94, y, -118);
      try { await bot.activateBlock(bot.blockAt(target), new Vec3(0, 1, 0)) } catch (e) { console.log('activateBlock', e.message) }
      await sleep(1000);
      console.log(it, rcon(`execute if block ${target.x} ${target.y + 1} ${target.z} minecraft:${it === 'torch' ? 'torch' : 'fire'}`).split('\n')[1]);
    }
  } else if (what === 'fall') {
    // chute de 10 blocs en appuyant contre le mur de Brume : les dégâts de chute doivent être normaux (7 PV)
    rcon(`effect clear ${NAME}`, `effect give ${NAME} minecraft:instant_health 1 10 true`);
    await sleep(1000);
    for (const press of [false, true]) {
      rcon(`effect give ${NAME} minecraft:instant_health 1 10 true`);
      await sleep(800);
      rcon(`tp ${NAME} 110.5 81 -100.5 -90 0`);
      await sleep(300);
      const h0 = rcon(`data get entity ${NAME} Health`).split('\n')[1];
      if (press) bot.setControlState('forward', true);
      await sleep(2500);
      bot.clearControlStates();
      const h1 = rcon(`data get entity ${NAME} Health`).split('\n')[1];
      console.log(press ? 'contre le mur' : 'chute libre', '|', h0, '→', h1, JSON.stringify(serverPos(NAME)));
    }
  } else if (what === 'elytra') {
    rcon(`item replace entity ${NAME} armor.chest with minecraft:elytra`, `tp ${NAME} 96.5 130 -100.5 -90 10`);
    await sleep(1500);
    console.log('pos départ', bot.entity.position, 'onGround', bot.entity.onGround);
    bot.setControlState('jump', true);
    await sleep(100);
    bot.setControlState('jump', false);
    await sleep(400);
    try { await bot.elytraFly(); console.log('elytraFly ok') } catch (e) { console.log('elytraFly', e.message) }
    for (let i = 0; i < 40; i++) {
      await bot.look(-Math.PI / 2, -0.3, true);
      if (i % 5 === 0) console.log(i, bot.entity.position.toString(), 'vol', bot.entity.elytraFlying, 'serveur', JSON.stringify(serverPos(NAME)));
      await sleep(100);
    }
  }
  bot.quit();
  setTimeout(() => process.exit(0), 500);
})();
