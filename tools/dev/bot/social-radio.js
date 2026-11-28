// Talkie-walkie sur le build INTÉGRÉ : jamais accepté au Cœur (vrai dépôt par le menu), récupéré intact d'une
// tombe GravesX, boîte de Shulker / coffre de l'Ender, double radio.
// Usage : node social-radio.js <port-jeu> <port-rcon> <dossier-serveur>
// Le test règle temporairement radio.objet.materiau dans voix.yml sur un objet simple demandé par l'offrande en
// cours (ex. BREAD), ou, si elle n'a que des groupes (« Bûches (toutes essences) [#logs|…] »), sur un objet
// ordinaire d'un de ces groupes (OAK_LOG) : une radio de ce matériau ne doit JAMAIS partir au Cœur, les vrais objets si.
const fs = require('fs');
const path = require('path');
const { Vec3 } = require('vec3');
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
  const voix = path.join(serverDir, 'plugins/LEQG/voix.yml');
  const original = fs.readFileSync(voix, 'utf8');
  const bot = await L.makeBot(port, NAME);
  await sleep(2500);
  try {
    await r.cmd(`gamemode survival ${NAME}`);
    await r.cmd(`clear ${NAME}`);
    await r.cmd(`effect give ${NAME} minecraft:resistance 600 4 true`);
    // le Cœur : 2 blocs au-dessus du sol du Sanctuaire, 6 blocs au nord du centre (cf. progression-boucle.js)
    const m = /centre (-?\d+) (-?\d+) (-?\d+)/.exec(await r.cmd('leqg sanctuaire info'));
    const [cx, fy, cz] = [parseInt(m[1]), parseInt(m[2]), parseInt(m[3])];
    const COEUR = new Vec3(cx, fy + 2, cz - 6);
    await r.cmd(`tp ${NAME} ${cx + 0.5} ${fy + 1} ${cz - 3.5} 180 0`);

    // ═════ 1. Le Cœur refuse la radio (vrai dépôt) ═════
    // un objet simple de l'offrande en cours (« • Bread 0/6 [BREAD] ») ; sinon une ligne de groupe
    // (« • Laine (toutes couleurs) 0/6 [#wool|…] ») avec un objet ordinaire du groupe : la première offrande n'a
    // parfois que des groupes, même après une relance
    const offering = await r.cmd('leqg requete info');
    const asked = [...offering.matchAll(/• (.+?) (\d+)\/(\d+) \[([A-Z_]+)\]/g)]
      .find((x) => parseInt(x[2]) + 2 <= parseInt(x[3]));
    const GROUP = { '#meat': 'BEEF', '#wool': 'WHITE_WOOL', '#stone_tool_materials': 'COBBLESTONE', '#logs': 'OAK_LOG',
      '#planks': 'OAK_PLANKS', '#saplings': 'OAK_SAPLING', '#small_flowers': 'POPPY', '#fishes': 'COD', '#coals': 'COAL',
      '#eggs': 'EGG', '@nourriture': 'BREAD' };
    const group = asked ? null : [...offering.matchAll(/• (.+?) (\d+)\/(\d+) \[([#@][a-z_]+)\|/g)]
      .find((x) => GROUP[x[4]] && parseInt(x[2]) + 2 <= parseInt(x[3]));
    const [label, mat] = asked ? [asked[1], asked[4]] : group ? [group[1], GROUP[group[4]]] : ['Feather', 'FEATHER'];
    const askedCount = (out) => { const x = new RegExp(`• ${label.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')} (\\d+)\\/(\\d+)`).exec(out); return x ? parseInt(x[1]) : null; };
    console.log(`  offrande : ${label} [${mat}]`);
    fs.writeFileSync(voix, original.replace(/materiau: ECHO_SHARD/, `materiau: ${mat}`));
    console.log('  ' + (await r.cmd('leqg reload')).split('\n')[0]);
    await r.cmd(`radio donner ${NAME} 7`);
    await r.cmd(`give ${NAME} minecraft:${mat.toLowerCase()} 2`);
    await sleep(1000);
    const before = askedCount(await r.cmd('leqg requete info'));
    check(await radioCount(r) === 1, `radio en ${mat} dans l'inventaire`, `${await radioCount(r)}`);
    await bot.lookAt(COEUR.offset(0.5, 0.5, 0.5));
    await sleep(400);
    const opened = new Promise((res) => bot.once('windowOpen', res));
    await bot.activateBlock(bot.blockAt(COEUR));
    const win = await Promise.race([opened, sleep(4000).then(() => null)]);
    check(!!win, 'menu du Cœur ouvert', win ? JSON.stringify(win.title).slice(0, 80) : '');
    if (win) {
      await bot.clickWindow(40, 0, 0).catch((e) => console.log('CLICK ERR', e.message));
      await sleep(1200);
      bot.closeWindow(win);
    }
    await sleep(800);
    const after = askedCount(await r.cmd('leqg requete info'));
    check(before !== null && after === before + 2, `Déposer : les 2 vrais objets (${label}) sont pris`, `${before} → ${after}`);
    check(await radioCount(r) === 1, `Déposer : la radio en ${mat} n'est PAS prise (objet spécial LEQG)`, `${await radioCount(r)} radio(s)`);
    fs.writeFileSync(voix, original);
    console.log('  ' + (await r.cmd('leqg reload')).split('\n')[0]);
    await r.cmd(`clear ${NAME}`);

    // ═════ 2. Tombe GravesX : la radio revient intacte et marche encore ═════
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

    // ═════ 3. Boîte de Shulker / coffre de l'Ender : une radio rangée ne capte rien ═════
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

    // ═════ 4. Deux radios : écoute de deux canaux, émission sur celle en main ═════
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
    fs.writeFileSync(voix, original);
    await r.cmd('leqg reload');
    bot.quit();
    await sleep(500);
    r.close();
  }
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 150000);
