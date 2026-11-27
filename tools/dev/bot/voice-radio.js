// Scénario de test du module VOICE (talkie-walkie) avec un bot mineflayer + RCON.
// Usage : node voice-radio.js <port-jeu> <port-rcon> [avec-svc|sans-svc]
//   avec-svc : vérifie aussi le message « mod manquant » (~15 s après la connexion)
//   sans-svc : vérifie que tout marche sans Simple Voice Chat (radio muette mais utilisable)
// Protocole 1.20.4 obligatoire (ViaVersion/ViaBackwards sur le serveur de test).
const mineflayer = require('mineflayer');
const { rcon } = require('./rcon-client');

const port = parseInt(process.argv[2] || '25615');
const rconPort = parseInt(process.argv[3] || '25715');
const mode = process.argv[4] || 'avec-svc';
const NAME = 'BotRadio';

const results = [];
function record(ok, name, detail) {
  results.push({ ok, name, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' — ' + detail : ''}`);
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// ── messages reçus par le bot (texte + heure d'arrivée) ──
const messages = [];
const arrivals = [];
function waitMessage(regex, timeoutMs, since = 0) {
  return new Promise((resolve) => {
    const t0 = Date.now();
    const iv = setInterval(() => {
      const m = messages.slice(since).find((x) => regex.test(x));
      if (m) { clearInterval(iv); resolve(m); } else if (Date.now() - t0 > timeoutMs) { clearInterval(iv); resolve(null); }
    }, 100);
  });
}

// lit l'état PDC de la radio tenue en main via /data (côté serveur : la vérité).
// Seulement le PDC : la réponse RCON complète (avec la description) dépasse 4096 octets.
async function heldRadioState(r) {
  const base = `data get entity ${NAME} SelectedItem.components."minecraft:custom_data".PublicBukkitValues`;
  const out = await r.cmd(base);
  const onOut = await r.cmd(`${base}."leqg:radio_allumee"`);
  const fOut = await r.cmd(`${base}."leqg:radio_frequence"`);
  const on = /entity data: (\d)b/.exec(onOut);
  const f = /entity data: (\d+)/.exec(fOut);
  return { raw: out, isRadio: /leqg:radio"?: ?1b/.test(out), on: on ? on[1] === '1' : null, freq: f ? parseInt(f[1]) : null };
}

// texte d'un composant reçu en NBT (paquets 1.20.4)
function nbtText(node) {
  if (node == null) return '';
  if (typeof node !== 'object') return String(node);
  if (Array.isArray(node)) return node.map(nbtText).join('');
  if (node.type && 'value' in node) return nbtText(node.value);
  let s = '';
  if (node.text) s += nbtText(node.text);
  if (node.extra) s += nbtText(node.extra);
  if (node[''] !== undefined) s += nbtText(node['']);
  return s;
}

function findInWindow(window, pred, from = 0, to = window.slots.length) {
  for (let i = from; i < to; i++) { const it = window.slots[i]; if (it && pred(it)) return i; }
  return -1;
}

async function main() {
  const r = await rcon(rconPort, 'test');
  await r.cmd(`deop ${NAME}`);
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: NAME, version: '1.20.4', auth: 'offline' });
  bot.on('messagestr', (m, pos) => { messages.push(m); arrivals.push(Date.now()); console.log(`  [${pos}] ${m}`); });
  bot._client.on('packet', (data, meta) => {
    if (meta.name === 'action_bar' || meta.name === 'set_action_bar_text') {
      const m = '[barre] ' + nbtText(data.text);
      messages.push(m); arrivals.push(Date.now()); console.log('  ' + m);
    }
  });
  bot.on('kicked', (k) => { console.log('KICKED', JSON.stringify(k)); });
  bot.on('error', (e) => console.log('ERROR', e.message));
  await new Promise((res) => bot.once('spawn', res));
  const joinedAt = Date.now();
  console.log('SPAWN', bot.entity.position);
  await sleep(1500);
  await r.cmd(`op ${NAME}`);
  await r.cmd(`gamemode survival ${NAME}`);
  await r.cmd(`clear ${NAME}`);
  await sleep(500);

  // ── 1. donner une radio ──
  let mark = messages.length;
  bot.chat('/radio donner');
  record(!!(await waitMessage(/Tu reçois un talkie-walkie/, 4000, mark)), '/radio donner : message de réception');
  await sleep(500);
  const radioItem = bot.inventory.items().find((i) => i.name === 'echo_shard');
  record(!!radioItem, 'le talkie-walkie (éclat d\'écho) est dans l\'inventaire', radioItem ? `slot ${radioItem.slot}` : '');
  if (radioItem) await bot.equip(radioItem, 'hand');
  await sleep(500);
  let st = await heldRadioState(r);
  console.log('  [data] ' + st.raw);
  record(st.isRadio && st.on === false && st.freq === 1, 'état initial : éteint, canal 1', st.isRadio ? `on=${st.on} freq=${st.freq}` : st.raw.slice(0, 200));

  // ── 2. clic droit = allumer ──
  mark = messages.length;
  bot.activateItem();
  await sleep(800);
  bot.deactivateItem();
  st = await heldRadioState(r);
  record(st.on === true, 'clic droit : radio allumée', `on=${st.on}`);
  record(!!(await waitMessage(/Talkie-walkie allumé/, 2000, mark)), 'barre d\'action « Talkie-walkie allumé »');
  await sleep(400);
  const info1 = await r.cmd('leqg voix info');
  record(/BotRadio écoute \[1\] — en main : canal 1/.test(info1), '/leqg voix info voit la radio (écoute 1, émet 1)');

  // ── 3. accroupi + clic droit = menu ──
  bot.setControlState('sneak', true);
  await sleep(400);
  const winP = new Promise((res) => bot.once('windowOpen', res));
  bot.activateItem();
  const win = await Promise.race([winP, sleep(3000).then(() => null)]);
  bot.deactivateItem();
  bot.setControlState('sneak', false);
  record(!!win, 'accroupi + clic droit : menu ouvert', win ? JSON.stringify(win.title).slice(0, 120) : '');
  if (win) {
    await sleep(500);
    const dial = win.slots[13];
    record(dial && dial.name === 'clock' && dial.count === 1, 'molette : quantité = canal 1', dial ? `${dial.name} x${dial.count}` : 'vide');
    await bot.clickWindow(15, 0, 0); // +1
    await sleep(500);
    st = await heldRadioState(r);
    record(st.freq === 2, 'menu +1 → canal 2', `freq=${st.freq}`);
    await bot.clickWindow(16, 0, 0); // +10
    await sleep(500);
    st = await heldRadioState(r);
    record(st.freq === 12, 'menu +10 → canal 12', `freq=${st.freq}`);
    await bot.clickWindow(10, 0, 0); // -10
    await bot.clickWindow(11, 0, 0); // -1
    await bot.clickWindow(11, 0, 0); // -1 → 99 (la molette boucle)
    await sleep(600);
    st = await heldRadioState(r);
    record(st.freq === 99, 'menu −10, −1, −1 → canal 99 (boucle)', `freq=${st.freq}`);
    await bot.clickWindow(19 + 4, 0, 0); // 5e préréglage : canal 7 « Sanctuaire »
    await sleep(500);
    st = await heldRadioState(r);
    record(st.freq === 7, 'préréglage « Sanctuaire » → canal 7', `freq=${st.freq}`);
    const dial7 = bot.currentWindow && bot.currentWindow.slots[13];
    record(dial7 && dial7.count === 7, 'molette mise à jour (x7)', dial7 ? `x${dial7.count}` : 'vide');
    await bot.clickWindow(30, 0, 0); // éteindre
    await sleep(500);
    st = await heldRadioState(r);
    record(st.on === false, 'bouton du menu : éteindre', `on=${st.on}`);
    await bot.clickWindow(30, 0, 0); // rallumer
    await sleep(500);
    st = await heldRadioState(r);
    record(st.on === true, 'bouton du menu : rallumer', `on=${st.on}`);
    // tentative de vol : prendre l'aperçu (case 4) et le poser dans l'inventaire
    const before = bot.inventory.items().filter((i) => i.name === 'echo_shard').length;
    await bot.clickWindow(4, 0, 0);
    await sleep(300);
    const emptySlot = findInWindow(win, (it) => false) === -1 ? win.inventoryStart + 5 : win.inventoryStart + 5;
    await bot.clickWindow(emptySlot, 0, 0);
    await sleep(300);
    await bot.clickWindow(4, 0, 1); // clic maj
    await sleep(500);
    bot.closeWindow(win);
    await sleep(800);
    const after = bot.inventory.items().filter((i) => i.name === 'echo_shard').length;
    const count = await r.cmd(`clear ${NAME} echo_shard 0`);
    record(before === 1 && after === 1 && /\b1\b/.test(count), 'impossible de retirer un objet du menu', `client ${before}→${after}, serveur : ${count.trim()}`);
  }

  // ── 4. commandes ──
  mark = messages.length;
  bot.chat('/radio freq 42');
  await sleep(700);
  st = await heldRadioState(r);
  record(st.freq === 42, '/radio freq 42', `freq=${st.freq}`);
  record(!!(await waitMessage(/canal 42 \(La Grande Question\)/, 2000, mark)), 'message avec le nom du préréglage');
  bot.chat('/radio off');
  await sleep(600);
  st = await heldRadioState(r);
  record(st.on === false, '/radio off', `on=${st.on}`);
  bot.chat('/radio on');
  await sleep(600);
  st = await heldRadioState(r);
  record(st.on === true, '/radio on', `on=${st.on}`);
  mark = messages.length;
  bot.chat('/radio freq 0');
  record(!!(await waitMessage(/Fréquence invalide/, 2000, mark)), '/radio freq 0 refusé (1 à 99)');
  mark = messages.length;
  bot.chat('/radio info');
  record(!!(await waitMessage(/Canal 42 \(La Grande Question\) — ● allumé/, 2000, mark)), '/radio info décrit le poste');

  // ── 5. fabrication à l'établi ──
  const p = bot.entity.position.floored();
  await r.cmd(`setblock ${p.x + 1} ${p.y} ${p.z} crafting_table`);
  await r.cmd(`give ${NAME} lightning_rod 1`);
  await r.cmd(`give ${NAME} iron_ingot 4`);
  await r.cmd(`give ${NAME} redstone 1`);
  await r.cmd(`give ${NAME} copper_ingot 1`);
  await sleep(1000);
  const table = bot.blockAt(p.offset(1, 0, 0));
  record(table && table.name === 'crafting_table', 'établi posé', table ? table.name : 'rien');
  let craftWin = null;
  if (table) {
    const wp = new Promise((res) => bot.once('windowOpen', res));
    await bot.lookAt(table.position.offset(0.5, 0.5, 0.5));
    bot.activateBlock(table);
    craftWin = await Promise.race([wp, sleep(3000).then(() => null)]);
  }
  record(!!craftWin, 'établi ouvert');
  if (craftWin) {
    await sleep(500);
    // forme " P " / "FRF" / "FCF" → cases 1..9
    const placeOne = async (itemName, gridSlot) => {
      const src = findInWindow(craftWin, (it) => it.name === itemName, craftWin.inventoryStart);
      if (src < 0) throw new Error('objet introuvable : ' + itemName);
      await bot.clickWindow(src, 0, 0);   // prendre la pile
      await bot.clickWindow(gridSlot, 1, 0); // en poser une
      await bot.clickWindow(src, 0, 0);   // reposer le reste
      await sleep(150);
    };
    try {
      await placeOne('lightning_rod', 2);
      await placeOne('iron_ingot', 4);
      await placeOne('redstone', 5);
      await placeOne('iron_ingot', 6);
      await placeOne('iron_ingot', 7);
      await placeOne('copper_ingot', 8);
      await placeOne('iron_ingot', 9);
      await sleep(800);
      const res = craftWin.slots[0];
      record(res && res.name === 'echo_shard', 'recette : le résultat est un talkie-walkie', res ? res.name : 'vide');
      await bot.clickWindow(0, 0, 1); // clic maj sur le résultat
      await sleep(800);
    } catch (e) {
      record(false, 'remplissage de la grille', e.message);
    }
    bot.closeWindow(craftWin);
    await sleep(800);
    const radios = await r.cmd(`clear ${NAME} echo_shard 0`);
    record(/\b2\b/.test(radios), 'deux talkie-walkies dans l\'inventaire après fabrication', radios.trim());
  }

  // ── 6. la radio n'est jamais un ingrédient vanilla (boussole de récupération) ──
  await r.cmd(`give ${NAME} echo_shard 8`);
  await r.cmd(`give ${NAME} compass 1`);
  await sleep(800);
  if (table) {
    const wp = new Promise((res) => bot.once('windowOpen', res));
    bot.activateBlock(table);
    craftWin = await Promise.race([wp, sleep(3000).then(() => null)]);
    if (craftWin) {
      await sleep(400);
      const isRadioItem = (it) => it.name === 'echo_shard' && JSON.stringify(it.nbt || {}).includes('alkie');
      const isPlainShard = (it) => it.name === 'echo_shard' && !isRadioItem(it);
      const put = async (pred, gridSlot, one) => {
        const src = findInWindow(craftWin, pred, craftWin.inventoryStart);
        if (src < 0) throw new Error('objet introuvable pour la case ' + gridSlot);
        await bot.clickWindow(src, 0, 0);
        await bot.clickWindow(gridSlot, one ? 1 : 0, 0);
        if (one) await bot.clickWindow(src, 0, 0);
        await sleep(150);
      };
      try {
        // 7 éclats + 1 talkie-walkie autour, boussole au centre
        for (const g of [1, 2, 3, 4, 6, 7, 8]) await put(isPlainShard, g, true);
        await put((it) => it.name === 'compass', 5, false);
        await put(isRadioItem, 9, false);
        await sleep(800);
        const res = craftWin.slots[0];
        const nine = craftWin.slots[9];
        record(nine && isRadioItem(nine) && !res, 'radio + 7 éclats + boussole : aucun résultat (radio refusée comme ingrédient)',
          `case 9 = ${nine ? (isRadioItem(nine) ? 'radio' : nine.name) : 'vide'}, résultat = ${res ? res.name : 'vide'}`);
        // remplace la radio par un vrai éclat : la recette vanilla doit marcher
        await bot.clickWindow(9, 0, 1); // remet la radio dans l'inventaire
        await sleep(300);
        await put(isPlainShard, 9, true);
        await sleep(800);
        const res2 = craftWin.slots[0];
        record(res2 && res2.name === 'recovery_compass', '8 vrais éclats + boussole : boussole de récupération (vanilla intact)', res2 ? res2.name : 'vide');
      } catch (e) {
        record(false, 'test anti-ingrédient', e.message);
      }
      bot.closeWindow(craftWin);
      await sleep(500);
    } else {
      record(false, 'établi rouvert');
    }
  }

  // ── 7. message « mod manquant » (bot = client vanilla, sans le mod) ──
  if (mode === 'avec-svc') {
    const wait = Math.max(0, joinedAt + 19000 - Date.now());
    const m = await waitMessage(/Tu n'as pas le mod Simple Voice Chat/, wait + 2000);
    const at = m ? arrivals[messages.indexOf(m)] : 0;
    const delay = (at - joinedAt) / 1000;
    record(!!m && delay >= 14 && delay <= 19, 'message « mod manquant » ~15 s après la connexion', m ? `reçu après ${delay.toFixed(1)} s` : '');
    record(messages.some((x) => /Guide d'installation/.test(x)), 'le message contient le lien du guide');
  } else {
    await sleep(Math.max(0, joinedAt + 18000 - Date.now()));
    record(!messages.some((x) => /Tu n'as pas le mod/.test(x)), 'sans SVC : pas de message « mod manquant »');
    record(messages.some((x) => /grésille dans le vide/.test(x)), 'sans SVC : conseil « le vocal n\'est pas actif » à l\'allumage');
  }

  const vi = await r.cmd('leqg voix info');
  console.log(vi);
  if (mode === 'avec-svc') {
    record(/BotRadio ✘ sans mod/.test(vi), '/leqg voix info : BotRadio sans mod');
  } else {
    record(/Simple Voice Chat absent/.test(vi), '/leqg voix info : SVC absent');
  }
  bot.quit();
  await sleep(500);
  r.close();
  const failed = results.filter((x) => !x.ok).length;
  console.log(`\nRÉSULTAT : ${results.length - failed}/${results.length} réussis`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 120000);
