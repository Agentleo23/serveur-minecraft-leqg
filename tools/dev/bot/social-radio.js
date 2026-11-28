// Talkie-walkie sur le build INTÉGRÉ : récupéré intact d'une tombe GravesX (allumé, même canal, vu par le module
// vocal), une radio rangée dans une boîte de Shulker ou le coffre de l'Ender ne capte rien, et deux radios allumées
// écoutent deux canaux (émission sur celle en main).
// Usage : node social-radio.js <port-jeu> <port-rcon> <dossier-serveur>
const { rcon } = require('./rcon-client');
const L = require('./social-lib');

const { sleep, check, has, lines, waitFor } = L;
const port = parseInt(process.argv[2] || '25654');
const rconPort = parseInt(process.argv[3] || '25754');
const serverDir = process.argv[4];
const NAME = 'Porteur';

async function radioState(r, where = 'SelectedItem') {
  const base = `data get entity ${NAME} ${where}.components."minecraft:custom_data".PublicBukkitValues`;
  const onOut = await r.cmd(`${base}."leqg:radio_allumee"`);
  const fOut = await r.cmd(`${base}."leqg:radio_frequence"`);
  const on = /entity data: (\d)b/.exec(onOut);
  const f = /entity data: (\d+)/.exec(fOut);
  return { on: on ? on[1] === '1' : null, freq: f ? parseInt(f[1]) : null };
}
const radioCount = async (r) => {
  const out = await r.cmd(`clear ${NAME} *[minecraft:custom_data~{PublicBukkitValues:{"leqg:radio":1b}}] 0`);
  const m = /Found (\d+) matching/.exec(out);
  return m ? parseInt(m[1]) : 0;
};

async function main() {
  const r = await rcon(rconPort, 'test');
  const bot = await L.makeBot(port, NAME);
  await sleep(2500);
  try {
    await r.cmd(`gamemode survival ${NAME}`);
    await r.cmd(`clear ${NAME}`);
    await r.cmd(`effect give ${NAME} minecraft:resistance 600 4 true`);
    // ═════ 1. Tombe GravesX : la radio revient intacte et marche encore ═════
    await r.cmd(`radio donner ${NAME} 7`);
    await r.cmd(`give ${NAME} minecraft:cobblestone 5`);
    await sleep(700);
    bot.setQuickBarSlot(0);
    await sleep(300);
    bot.chat('/radio on');
    bot.chat('/radio freq 23');
    await sleep(800);
    let st = await radioState(r);
    check(st.on === true && st.freq === 23, 'radio allumée sur 23 avant la mort', JSON.stringify(st));
    await r.cmd(`tp ${NAME} -450.5 64 258.5`);
    await sleep(1500);
    await r.cmd(`effect clear ${NAME}`);
    await sleep(300);
    const deathPos = bot.entity.position.clone();
    await r.cmd(`kill ${NAME}`);
    await sleep(1500);
    check(await radioCount(r) === 0, 'mort : la radio part dans la tombe');
    bot.respawn && bot.respawn();
    await sleep(2500);
    const gravesOut = await r.cmd('data get entity Porteur Pos');
    console.log('  après réapparition : ' + gravesOut.trim());
    // la tombe : un bloc (tête) près du lieu de la mort
    let grave = null;
    for (let dx = -2; dx <= 2 && !grave; dx++) for (let dy = -2; dy <= 2 && !grave; dy++) for (let dz = -2; dz <= 2 && !grave; dz++) {
      const b = bot.blockAt(deathPos.floored().offset(dx, dy, dz));
      if (b && /head|skull/.test(b.name)) grave = b;
    }
    await r.cmd(`tp ${NAME} ${deathPos.x} ${deathPos.y} ${deathPos.z + 1.5} 180 30`);
    await sleep(2000);
    if (!grave) {
      for (let dx = -2; dx <= 2 && !grave; dx++) for (let dy = -2; dy <= 2 && !grave; dy++) for (let dz = -2; dz <= 2 && !grave; dz++) {
        const b = bot.blockAt(deathPos.floored().offset(dx, dy, dz));
        if (b && /head|skull/.test(b.name)) grave = b;
      }
    }
    check(!!grave, 'tombe GravesX trouvée près du lieu de la mort', grave ? `${grave.name} ${grave.position}` : 'aucune');
    if (grave) {
      await bot.lookAt(grave.position.offset(0.5, 0.5, 0.5));
      await sleep(400);
      const gw = new Promise((res) => bot.once('windowOpen', res));
      await bot.activateBlock(grave).catch((e) => console.log('ACTIVATE ERR', e.message));
      const w = await Promise.race([gw, sleep(2500).then(() => null)]);
      if (w) {
        console.log('  fenêtre de la tombe : ' + JSON.stringify(w.title).slice(0, 100));
        for (let i = 0; i < w.inventoryStart; i++) {
          if (w.slots[i]) { await bot.clickWindow(i, 0, 1).catch(() => {}); await sleep(150); }
        }
        await sleep(500);
        bot.closeWindow(w);
      }
      await sleep(1500);
    }
    const count = await radioCount(r);
    check(count === 1, 'radio récupérée dans la tombe', `${count}`);
    if (count === 1) {
      await r.cmd(`item replace entity ${NAME} weapon.mainhand from entity ${NAME} hotbar.0`);
      const where = await r.cmd(`clear ${NAME} *[minecraft:custom_data~{PublicBukkitValues:{"leqg:radio":1b}}] 0`);
      console.log('  ' + where.trim());
      // la radio peut être n'importe où : on la remet en main par l'inventaire du bot
      const it = bot.inventory.items().find((i) => i.name === 'echo_shard');
      if (it) { await bot.equip(it, 'hand'); await sleep(600); }
      st = await radioState(r);
      check(st.on === true && st.freq === 23, 'radio récupérée : toujours allumée, canal 23', JSON.stringify(st));
      await sleep(600);
      const info = await r.cmd('leqg voix info');
      check(/Porteur écoute \[23\] — en main : canal 23/.test(info), 'radio récupérée : le module vocal la voit (écoute + émission)', (info.match(/Porteur[^\n]*/) || [''])[0]);
    }

    // ═════ 2. Boîte de Shulker / coffre de l'Ender : une radio rangée ne capte rien ═════
    await r.cmd(`clear ${NAME}`);
    await r.cmd(`give ${NAME} minecraft:shulker_box[minecraft:container=[{slot:0,item:{id:"minecraft:echo_shard",count:1,components:{"minecraft:custom_data":{PublicBukkitValues:{"leqg:radio":1b,"leqg:radio_allumee":1b,"leqg:radio_frequence":31},"leqg:custom":1b}}}}]] 1`);
    await sleep(800);
    let info = await r.cmd('leqg voix info');
    check(!/Porteur écoute/.test(info), 'radio allumée DANS une boîte de Shulker (inventaire) : ne capte rien', (info.match(/Porteur[^\n]*/) || ['(absent)'])[0]);
    await r.cmd(`clear ${NAME}`);
    await r.cmd(`item replace entity ${NAME} enderchest.0 with minecraft:echo_shard[minecraft:custom_data={PublicBukkitValues:{"leqg:radio":1b,"leqg:radio_allumee":1b,"leqg:radio_frequence":32},"leqg:custom":1b}]`);
    await sleep(800);
    info = await r.cmd('leqg voix info');
    check(!/Porteur écoute \[32\]/.test(info), 'radio allumée dans le coffre de l\'Ender : ne capte rien', (info.match(/Porteur[^\n]*/) || ['(absent)'])[0]);
    await r.cmd(`item replace entity ${NAME} enderchest.0 with minecraft:air`);

    // ═════ 3. Deux radios : écoute de deux canaux, émission sur celle en main ═════
    await r.cmd(`clear ${NAME}`);
    await r.cmd(`radio donner ${NAME} 5`);
    await r.cmd(`radio donner ${NAME} 9`);
    await sleep(700);
    bot.setQuickBarSlot(1);
    await sleep(300);
    await bot.activateItem(); // clic droit : allume la radio en main (canal 9)
    await sleep(400);
    bot.deactivateItem();
    bot.setQuickBarSlot(0);
    await sleep(400);
    await bot.activateItem(); // allume la 5
    await sleep(400);
    bot.deactivateItem();
    await sleep(800);
    info = await r.cmd('leqg voix info');
    check(/Porteur écoute \[5, 9\] — en main : canal 5/.test(info), 'deux radios allumées : écoute 5 et 9, émet sur 5 (en main)', (info.match(/Porteur[^\n]*/) || [''])[0]);
  } finally {
    bot.quit();
    await sleep(500);
    r.close();
  }
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 150000);
