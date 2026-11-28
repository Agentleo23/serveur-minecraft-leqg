// Tests en jeu du module « monde » (PNJ, quêtes, coffres de Brume, marchand, Nuit de Brume).
// Usage : [SERVER_DIR=<dossier du serveur>] node monde-test.js <port-jeu> <port-rcon> <scenario> [pseudo]
//   scénarios : pnj | chasser | livrer | coffre | coffresquete | marchand | bavardage | nuit | miner
//               | pecher | explorer | doublon | reload (SERVER_DIR requis) | dechargement | sanctuaire
//               | victoire (irréversible : à lancer en dernier)
// Pré-requis (monde de test seed « leqg-test ») :
//   - serveur ARRÊTÉ : plugins/LEQG/data.yml avec un Sanctuaire déclaré en (88, 70, -104) et les 9 chunks
//     autour libérés (voir TESTING.md) ;
//   - plugin de test : tools/dev/bot/monde-testplugin/build.sh <serveur>/plugins (commande /mtest) ;
//   - une fois démarré, plateforme et chargement forcé par RCON :
//       forceload add 79 -113 97 -95 ; fill 79 71 -113 97 80 -95 air ; fill 79 70 -113 97 70 -95 polished_andesite
//   - protocole 1.20.4 (ViaVersion/ViaBackwards sur le serveur de test). Clic droit sur une entité : voir interact().
// Plugin intégré (progression comprise) : sur un monde neuf, déclarer ce Sanctuaire de test par « mtest sanctuaire
// 88 70 -104 » puis libérer ses 9 chunks (« mtest liberer 4..6 -8..-6 ») ; la plateforme est alors DANS la protection
// du Sanctuaire (le scénario miner donne le bypass au bot), et les répliques d'Elya aux grands moments viennent du
// récit du module progression, que « mtest chapitre » et « mtest victoire » ne jouent pas.
const mineflayer = require('mineflayer');
const net = require('net');
const { Vec3 } = require('vec3');

const port = parseInt(process.argv[2] || '25565');
const rconPort = parseInt(process.argv[3] || '25575');
const scenario = process.argv[4] || 'pnj';
const name = process.argv[5] || 'Eveille';

// Ancres des Gardiens (Sanctuaire en 88, 70, -104)
const C = { x: 88, y: 70, z: -104 };
const ANCHOR = {
  oracle: new Vec3(C.x - 3.5, C.y + 1, C.z - 5.5),
  eclaireuse: new Vec3(C.x - 5.5, C.y + 1, C.z - 1.5),
  forgeron: new Vec3(C.x + 6.5, C.y + 1, C.z - 1.5),
  marchand: new Vec3(C.x + 5.5, C.y + 1, C.z + 4.5),
};

// ── RCON minimal ─────────────────────────────────────────────
function rcon(cmds) {
  return new Promise((resolve, reject) => {
    const sock = net.createConnection({ host: '127.0.0.1', port: rconPort });
    let buf = Buffer.alloc(0);
    const out = [];
    let id = 1;
    const send = (type, body) => {
      const b = Buffer.from(body, 'utf8');
      const pkt = Buffer.alloc(14 + b.length);
      pkt.writeInt32LE(10 + b.length, 0); pkt.writeInt32LE(id++, 4); pkt.writeInt32LE(type, 8);
      b.copy(pkt, 12); pkt.writeInt16LE(0, 12 + b.length);
      sock.write(pkt);
    };
    let i = -1;
    const next = () => {
      i++;
      if (i >= cmds.length) { sock.end(); resolve(out); return; }
      send(2, cmds[i]);
    };
    sock.on('connect', () => send(3, 'test'));
    sock.on('data', (d) => {
      buf = Buffer.concat([buf, d]);
      while (buf.length >= 4) {
        const len = buf.readInt32LE(0);
        if (buf.length < 4 + len) break;
        const body = buf.slice(12, 4 + len - 2).toString('utf8').replace(/§./g, '');
        buf = buf.slice(4 + len);
        if (i >= 0) { out.push(body); console.log('RCON>', cmds[i], '\n      ', body.split('\n').join('\n       ')); }
        next();
      }
    });
    sock.on('error', reject);
  });
}

// ── Utilitaires ──────────────────────────────────────────────
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
function check(label, ok, detail) {
  results.push({ label, ok });
  console.log((ok ? 'PASS ' : 'FAIL ') + label + (detail ? ' — ' + detail : ''));
}
const log = [];
function flat(node) {
  if (node == null) return '';
  if (typeof node === 'string') return node;
  if (Array.isArray(node)) return node.map(flat).join('');
  let s = node.text || '';
  if (node.translate) s += node.translate;
  if (node.extra) s += flat(node.extra);
  if (node.with) s += flat(node.with);
  return s;
}
function clicks(node, acc = []) {
  if (!node || typeof node !== 'object') return acc;
  if (Array.isArray(node)) { node.forEach((n) => clicks(n, acc)); return acc; }
  const ce = node.clickEvent || node.click_event;
  if (ce) acc.push({ text: flat(node), cmd: ce.value || ce.command });
  if (node.extra) clicks(node.extra, acc);
  if (node.with) clicks(node.with, acc);
  return acc;
}
function since(t) { return log.filter((m) => m.t >= t); }
function has(t, re) { return since(t).some((m) => re.test(m.text)); }
function count(t, re) { return since(t).filter((m) => re.test(m.text)).length; }
async function click(label) {
  for (let i = log.length - 1; i >= 0; i--) {
    const c = clicks(log[i].json).find((x) => x.text.includes(label) && x.cmd);
    if (c) { console.log('CLICK', label, '->', c.cmd); bot.chat(c.cmd); return true; }
  }
  console.log('CLICK introuvable :', label);
  return false;
}
function nearestNpc(anchor, max = 2.5) {
  const list = Object.values(bot.entities)
    .filter((e) => e !== bot.entity && e.type === 'player' && e.position.distanceTo(anchor) < max)
    .sort((a, b) => a.position.distanceTo(anchor) - b.position.distanceTo(anchor));
  return list[0];
}
function nearestMob(type, max = 8) {
  return Object.values(bot.entities)
    .filter((e) => e.name === type && e.position.distanceTo(bot.entity.position) < max)
    .sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position))[0];
}
// Clic droit sur une entité. Paper 26.3 n'accepte plus que l'interaction « avec position » (interact_at) :
// bot.activateEntity (interaction sans position) est ignoré une fois traduit par ViaVersion.
async function interact(entity, sneaking = false) {
  await bot.lookAt(entity.position.offset(0, 1.6, 0), true);
  bot._client.write('use_entity', { target: entity.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking });
}
async function talkTo(anchor, sneaking = false) {
  const npc = nearestNpc(anchor);
  if (!npc) return null;
  await interact(npc, sneaking);
  return npc;
}
async function killMob(type) {
  const deadline = Date.now() + 15000;
  let mob = nearestMob(type);
  while (mob && mob.isValid && Date.now() < deadline) {
    await bot.lookAt(mob.position.offset(0, 1, 0), true);
    bot.attack(mob);
    await sleep(650);
    mob = bot.entities[mob.id];
  }
  return !mob || !mob.isValid;
}
function invCount(itemName) {
  return bot.inventory.items().filter((i) => i.name === itemName).reduce((a, i) => a + i.count, 0);
}
async function questTarget(giver, re) {
  const out = await rcon([`leqg quete ${giver} info`]);
  const m = out[0].match(re);
  return m ? parseInt(m[1]) : null;
}

// ── Scénarios ────────────────────────────────────────────────
const scenarios = {
  async pnj() {
    await rcon([`tp ${name} ${ANCHOR.oracle.x} 71 ${ANCHOR.oracle.z + 2} 180 0`, `gamemode survival ${name}`]);
    await sleep(3000);
    let t = Date.now();
    const elya = await talkTo(ANCHOR.oracle);
    check('Elya est visible près de son ancre', !!elya);
    if (!elya) return;
    await sleep(1500);
    check('Salutation d\'Elya reçue', has(t, /Elya » /));
    check('Options cliquables proposées', since(t).some((m) => clicks(m.json).some((c) => c.text.includes('[Parler]'))));
    t = Date.now(); await click('[Parler]'); await sleep(5000);
    check('« Parler » : Elya répond (≥ 2 répliques espacées)', count(t, /Elya » /) >= 2);
    t = Date.now(); await click('[Histoire]'); await sleep(9000);
    check('« Histoire » : Elya raconte le chapitre', count(t, /Elya » /) >= 3);
    t = Date.now(); await click('[Indice]'); await sleep(3000);
    check('« Indice » : un conseil', count(t, /Elya » /) >= 1);
    t = Date.now(); await click('[Quête]'); await sleep(4000);
    check('« Quête » : la quête d\'Elya est présentée', has(t, /Récompense/));
    t = Date.now(); await click('[Pages d\'Aldric]'); await sleep(2500);
    check('« Pages d\'Aldric » : Elya répond (aucune page ou relecture)', has(t, /aucune page/i) || has(t, /page\(s\) sur 10|Pages retrouvées : \d+ sur 10/));
    // Sila et son histoire en plusieurs parties
    await rcon([`tp ${name} ${ANCHOR.eclaireuse.x + 2} 71 ${ANCHOR.eclaireuse.z} 90 0`]);
    await sleep(2000);
    t = Date.now();
    const sila = await talkTo(ANCHOR.eclaireuse);
    check('Sila répond au clic', !!sila && (await sleep(1500), has(t, /Sila » /)));
    t = Date.now(); await click('[Histoire]'); await sleep(6000);
    const part1 = since(t).filter((m) => /Sila » /.test(m.text)).map((m) => m.text).join(' | ');
    check('Histoire de Sila, partie 1', /village/.test(part1), part1.slice(0, 90));
    t = Date.now(); await click('[Histoire]'); await sleep(6000);
    const part2 = since(t).filter((m) => /Sila » /.test(m.text)).map((m) => m.text).join(' | ');
    check('Histoire de Sila, partie 2 (suite et pas répétition)', /Brume/.test(part2) && part2 !== part1, part2.slice(0, 90));
    // un coup : réaction, aucun dégât
    t = Date.now();
    await bot.lookAt(sila.position.offset(0, 1.4, 0), true);
    bot.attack(sila); await sleep(1500);
    check('Frapper Sila : elle réagit', has(t, /Sila » /));
    const out = await rcon(['leqg pnj liste']);
    check('Sila toujours là après le coup', /Sila \[eclaireuse\] : présent/.test(out[0]));
  },

  async chasser() {
    await rcon([`leqg quete sila definir sila-marcheurs-lents`, `clear ${name}`, `give ${name} diamond_sword`,
      `effect give ${name} resistance 600 4 true`, `effect give ${name} strength 600 2 true`, `gamemode survival ${name}`,
      `tp ${name} 88 71 -99 0 0`]);
    const target = await questTarget('sila', /• Zombies : 0\/(\d+)/);
    check('Quête de chasse active (cible lue)', target != null, 'cible = ' + target);
    if (target == null) return;
    await sleep(1500);
    const t = Date.now();
    const lueurs0 = parseInt((await rcon(['leqg lueurs']))[0].match(/Lueurs : (\d+)/)[1]);
    for (let i = 0; i < target; i++) {
      await rcon(['summon husk 88 71 -97 {NoAI:1b,PersistenceRequired:1b}']);
      await sleep(700);
      const ok = await killMob('husk');
      check(`Husk n°${i + 1} abattu`, ok);
      await sleep(400);
    }
    await sleep(1500);
    check('Progression affichée (barre d\'action)', has(t, /Zombies : \d+\/\d+/));
    check('Quête accomplie annoncée', has(t, /Quête accomplie/));
    check('Réplique de fin de Sila', has(t, /Sila » .*zombie/i));
    const lueurs1 = parseInt((await rcon(['leqg lueurs']))[0].match(/Lueurs : (\d+)/)[1]);
    check('Lueurs gagnées (+1 ou plus)', lueurs1 >= lueurs0 + 1, `${lueurs0} → ${lueurs1}`);
    check('Récompense en objets (pain)', invCount('bread') >= 4, 'pain : ' + invCount('bread'));
    await sleep(9000);
    check('Nouvelle quête de Sila annoncée', has(t, /propose une nouvelle quête/));
  },

  async livrer() {
    await rcon([`leqg quete elya definir elya-veilleurs`, `clear ${name}`, `gamemode survival ${name}`,
      `give ${name} torch 5`, `tp ${name} ${ANCHOR.oracle.x} 71 ${ANCHOR.oracle.z + 2} 180 0`]);
    const target = await questTarget('elya', /• [^:\n]+ : 0\/(\d+)/);
    check('Quête de livraison active (cible lue)', target != null, 'cible = ' + target);
    await sleep(2500);
    let t = Date.now();
    await talkTo(ANCHOR.oracle); await sleep(1200);
    await click('[Quête]'); await sleep(4000);
    check('Bouton « Donner les objets » proposé', since(t).some((m) => clicks(m.json).some((c) => c.text.includes('[Donner les objets]'))));
    t = Date.now(); await click('[Donner les objets]'); await sleep(2500);
    check('Livraison partielle acceptée (5 torches)', has(t, /Tu remets à Elya : 5 × /), since(t).map((m) => m.text).join(' | ').slice(0, 160));
    check('Les torches ont quitté l\'inventaire', invCount('torch') === 0);
    const left = await questTarget('elya', /• [^:\n]+ : (\d+)\/\d+/);
    check('Progression enregistrée', left === 5, 'progression = ' + left);
    // le reste : accroupi + clic droit (raccourci)
    await rcon([`give ${name} torch 64`]);
    await sleep(1000);
    t = Date.now();
    bot.setControlState('sneak', true); await sleep(400);
    await talkTo(ANCHOR.oracle, true);
    await sleep(800); bot.setControlState('sneak', false); await sleep(1500);
    check('Livraison accroupi + clic droit', has(t, /Tu remets à Elya/));
    check('Quête de livraison accomplie', has(t, /Quête accomplie/));
    check('Seul le nécessaire est pris', invCount('torch') === 64 - (target - 5), 'torches restantes : ' + invCount('torch'));
    // trop loin : refus poli
    await sleep(9000);
    await rcon([`leqg quete elya definir elya-veilleurs`, `tp ${name} 88 71 -96 0 0`]);
    await sleep(1500);
    t = Date.now();
    await bot.chat('/quetes'); await sleep(1500);
    check('/quetes liste les quêtes', has(t, /Quêtes des Gardiens/) && has(t, /Torch/i) && has(t, /Sila/));
  },

  async coffre() {
    await rcon(['fill 83 71 -97 94 71 -97 air', `leqg coffre pages 0`, `gamemode survival ${name}`, `clear ${name}`, `tp ${name} 88 71 -99 0 0`,
      'leqg coffre 84 71 -97', 'leqg coffre 86 71 -97', 'leqg coffre 88 71 -97', 'leqg coffre 90 71 -97', 'leqg coffre 93 71 -97']);
    await sleep(2500);
    let t = Date.now();
    let opened = 0;
    for (const x of [84, 86, 88, 90]) {
      const block = bot.blockAt(new Vec3(x, 71, -97));
      if (!block || block.name !== 'chest') { check(`Coffre en ${x} présent`, false, block && block.name); continue; }
      await bot.lookAt(block.position.offset(0.5, 0.5, 0.5), true);
      const win = await bot.openContainer(block).catch((e) => null);
      if (win) {
        const items = win.containerItems();
        console.log('  coffre', x, ':', items.map((i) => i.count + 'x' + i.name).join(', '));
        check(`Coffre ${x} : butin présent`, items.length >= 3, items.length + ' objets');
        if (items.some((i) => i.name === 'written_book')) console.log('  → contient une page !');
        bot.closeWindow(win); opened++;
      }
      await sleep(900);
    }
    check('4 coffres ouverts et annoncés', count(t, /a ouvert un Coffre de Brume/) === 4, 'annonces : ' + count(t, /a ouvert un Coffre de Brume/));
    check('Page perdue d\'Aldric trouvée (pitié au 4e coffre au plus tard)', has(t, /Page perdue d'Aldric n°1/));
    // un coffre jamais ouvert ne se casse pas
    await rcon([`tp ${name} 93 71 -99 0 30`]);
    let sparks = 0;
    const onParticle = (p) => {
      if (Math.abs(p.x - 93.5) < 1 && Math.abs(p.z + 96.5) < 1 && p.y > 71) sparks++;
    };
    bot._client.on('world_particles', onParticle);
    await sleep(3000);
    bot._client.removeListener('world_particles', onParticle);
    check('Étincelles d\'appel au-dessus du coffre fermé', sparks > 0, sparks + ' paquet(s) de particules');
    t = Date.now();
    const b5 = bot.blockAt(new Vec3(93, 71, -97));
    await bot.lookAt(b5.position.offset(0.5, 0.5, 0.5), true);
    try { await bot.dig(b5, true); } catch (e) { /* annulé */ }
    await sleep(1000);
    // (dans la protection du Sanctuaire, c'est elle qui répond la première : « Les Gardiens protègent le Sanctuaire »)
    check('Coffre fermé incassable', bot.blockAt(new Vec3(93, 71, -97)).name === 'chest'
      && has(t, /ouvre-le d'abord|protègent le Sanctuaire/));
    // apparition naturelle à la libération d'un chunk par une Lueur
    t = Date.now();
    await rcon(['mtest liberer 7 -7 ' + name]);
    await sleep(4000);
    const appeared = has(t, /Coffre de Brume/);
    console.log('  (apparition à la libération : ' + (appeared ? 'oui' : 'non, tirage à 25 %') + ')');
    // Elya relit les pages
    await rcon([`tp ${name} ${ANCHOR.oracle.x} 71 ${ANCHOR.oracle.z + 2} 180 0`]);
    await sleep(2000);
    t = Date.now();
    await talkTo(ANCHOR.oracle); await sleep(1200);
    await click('[Pages d\'Aldric]'); await sleep(2500);
    check('Elya relit les pages trouvées', has(t, /page\(s\) sur 10|Pages retrouvées : \d+ sur 10/));
  },

  async marchand() {
    await rcon(['mtest chapitre 1 silencieux']);
    await sleep(6000);
    let t = Date.now();
    await rcon(['mtest chapitre 2']);
    await sleep(19000); // les réactions suivent le récit du chapitre (≈ 12 s), une toutes les 3,5 s
    check('Réactions des Gardiens au chapitre 2', has(t, /Bram » /) && has(t, /Sila » /));
    let out = await rcon(['leqg pnj liste']);
    check('Bram est arrivé au Sanctuaire', /Bram \[forgeron\] : présent/.test(out[0]));
    t = Date.now();
    await rcon(['leqg marchand venir', `clear ${name}`, `give ${name} wheat 64`, `give ${name} emerald 10`,
      `give ${name} coal 32`, `gamemode survival ${name}`, `tp ${name} ${ANCHOR.marchand.x - 2} 71 ${ANCHOR.marchand.z} -90 0`]);
    await sleep(2500);
    check('Arrivée d\'Orvin annoncée', has(t, /Orvin/));
    out = await rcon(['leqg pnj liste', 'leqg marchand info']);
    check('Orvin présent au Sanctuaire', /Orvin \[marchand\] : présent/.test(out[0]));
    let trades = null;
    bot._client.on('trade_list', (p) => { trades = p.trades; });
    const winP = new Promise((res) => bot.once('windowOpen', res));
    t = Date.now();
    const orvin = await talkTo(ANCHOR.marchand);
    const win = await Promise.race([winP, sleep(4000).then(() => null)]);
    check('Clic sur Orvin : fenêtre d\'échange ouverte', !!win && /merchant/.test(win.type), win && win.type);
    await sleep(1000);
    check('Liste des échanges reçue', !!trades && trades.length >= 5, trades && trades.length + ' échanges');
    check('Orvin salue en même temps', has(t, /Orvin » /));
    if (win && trades) {
      const Item = require('prismarine-item')(bot.registry);
      win.trades = trades.map((tr) => {
        tr.inputItem1 = Item.fromNotch(tr.inputItem1); tr.inputs = [tr.inputItem1];
        tr.hasItem2 = !!(tr.inputItem2 && tr.inputItem2.itemCount);
        if (tr.hasItem2) { tr.inputItem2 = Item.fromNotch(tr.inputItem2); tr.inputs.push(tr.inputItem2); }
        tr.outputItem = Item.fromNotch(tr.outputItem); tr.outputs = [tr.outputItem];
        tr.realPrice = tr.inputItem1.count;
        return tr;
      });
      win.trades.forEach((tr, i) => console.log('  échange', i, ':', tr.inputItem1.count + 'x' + tr.inputItem1.name,
        tr.hasItem2 ? '+ ' + tr.inputItem2.count + 'x' + tr.inputItem2.name : '', '→', tr.outputItem.count + 'x' + tr.outputItem.name,
        `(${tr.nbTradeUses}/${tr.maximumNbTradeUses})`));
      const idx = win.trades.findIndex((tr) => !tr.hasItem2 && ['wheat', 'emerald', 'coal'].includes(tr.inputItem1.name)
        && invCount(tr.inputItem1.name) >= tr.inputItem1.count);
      check('Un échange payable trouvé', idx >= 0);
      if (idx >= 0) {
        const outName = win.trades[idx].outputItem.name;
        try { await bot.trade(win, idx, 1); } catch (e) { console.log('  trade:', e.message); }
        await sleep(1000);
        bot.closeWindow(win);
        await sleep(1000);
        // inventaire vu par le serveur (fiable) : « clear <joueur> <objet> 0 » ne retire rien et compte
        out = await rcon([`clear ${name} ${outName} 0`]);
        check('Achat effectué (objet reçu)', /Found [1-9]/.test(out[0]), out[0]);
        out = await rcon(['leqg marchand info']);
        check('Stock commun décompté', / : 1\/\d+ échangé/.test(out[0]));
      } else {
        bot.closeWindow(win);
      }
    }
    t = Date.now();
    await rcon(['leqg marchand partir']);
    await sleep(2000);
    check('Départ d\'Orvin annoncé', has(t, /Orvin/));
    out = await rcon(['leqg pnj liste']);
    check('Orvin retiré', /Orvin \[marchand\] : absent/.test(out[0]));
    // cycle du jour : crépuscule et aube détectés
    t = Date.now();
    await rcon(['leqg marchand venir', 'time set 12100']);
    await sleep(7000);
    check('Au crépuscule, Orvin repart', has(t, /disparaît dans la Brume/));
  },

  async nuit() {
    await rcon([`clear ${name}`, `give ${name} diamond_sword`, `effect give ${name} resistance 600 4 true`,
      `effect give ${name} strength 600 2 true`, `gamemode survival ${name}`, `tp ${name} 88 71 -99 0 0`]);
    let t = Date.now();
    await rcon(['leqg evenement nuit']);
    await sleep(1500);
    check('Annonce de la Nuit de Brume', has(t, /Brume s'épaissit/));
    await rcon(['summon husk 88 71 -97 {NoAI:1b,PersistenceRequired:1b}']);
    await sleep(500);
    const out = await rcon(['data get entity @e[type=husk,limit=1,sort=nearest] Health']);
    const hp = parseFloat((out[0].match(/([\d.]+)f/) || [])[1]);
    check('Monstre renforcé (+50 % de vie)', hp >= 29.9, 'vie = ' + hp);
    t = Date.now();
    await rcon(['leqg debug monde on']);
    await killMob('husk'); await sleep(1500);
    check('Compteur de la nuit', has(t, /Nuit de Brume · 1\/\d+/));
    for (let i = 0; i < 3; i++) {
      await rcon(['summon skeleton 88 71 -97 {NoAI:1b,PersistenceRequired:1b}']);
      await sleep(600);
      await killMob('skeleton'); await sleep(500);
    }
    await rcon(['leqg debug monde off']);
    const drops = Object.values(bot.entities).filter((e) => e.name === 'item' || e.name === 'experience_orb');
    console.log('  objets / orbes au sol :', drops.length);
    // impossible de dormir
    await rcon(['kill @e[type=!player,type=!mannequin]', `tp ${name} 87.5 71 -98.5 90 20`,
      'setblock 86 71 -99 red_bed[facing=north,part=foot]', 'setblock 86 71 -100 red_bed[facing=north,part=head]']);
    await sleep(3000);
    await rcon(['kill @e[type=!player,type=!mannequin]']);
    await sleep(1500);
    t = Date.now();
    try { await bot.sleep(bot.blockAt(new Vec3(86, 71, -99))); } catch (e) { console.log('  sleep:', e.message); }
    await sleep(1200);
    check('Sommeil refusé pendant la Nuit de Brume', has(t, /fermer l'œil/));
    t = Date.now();
    await rcon(['leqg evenement stop']);
    await sleep(1500);
    check('Bilan de l\'aube', has(t, /aube/i));
  },
};

// ── Scénarios supplémentaires ───────────────────────────────
scenarios.miner = async function () {
  await rcon([`leqg quete bram definir bram-chant-du-fer`, `clear ${name}`, `give ${name} iron_pickaxe`,
    `give ${name} iron_ore 1`, `gamemode survival ${name}`, `leqg bypass ${name}`, `tp ${name} 88 71 -99 0 0`,
    'fill 88 71 -100 88 71 -100 air', 'fill 83 71 -97 93 71 -97 iron_ore']);
  const target = await questTarget('bram', /• [^:\n]+ : 0\/(\d+)/);
  check('Quête de minage active', target != null, 'cible = ' + target);
  await sleep(2000);
  // 1) un minerai posé par le joueur puis recassé ne compte pas
  const ore = bot.inventory.items().find((i) => i.name === 'iron_ore');
  await bot.equip(ore, 'hand');
  await sleep(1200);
  const ref = bot.blockAt(new Vec3(88, 70, -100));
  try { await bot.placeBlock(ref, new Vec3(0, 1, 0)); } catch (e) { console.log('  pose :', e.message); }
  await sleep(800);
  const placed = bot.blockAt(new Vec3(88, 71, -100));
  check('Minerai posé par le joueur', placed && placed.name === 'iron_ore', placed && placed.name);
  await bot.equip(bot.inventory.items().find((i) => i.name === 'iron_pickaxe'), 'hand');
  if (placed && placed.name === 'iron_ore') { await bot.dig(placed, true); await sleep(800); }
  let prog = await questTarget('bram', /• [^:\n]+ : (\d+)\/\d+/);
  check('Bloc posé puis cassé : ne compte pas', prog === 0, 'progression = ' + prog);
  // 2) les vrais minerais comptent
  const t = Date.now();
  for (let x = 83; x <= 93; x++) {
    if (has(t, /Quête accomplie/)) break;
    const b = bot.blockAt(new Vec3(x, 71, -97));
    if (!b || b.name !== 'iron_ore') continue;
    if (bot.entity.position.distanceTo(b.position) > 4) {
      await rcon([`tp ${name} ${x} 71 -99 0 30`]);
      await sleep(600);
    }
    try { await bot.dig(bot.blockAt(new Vec3(x, 71, -97)), true); } catch (e) { console.log('  dig :', e.message); }
    await sleep(300);
  }
  await sleep(1500);
  check('Progression de minage affichée', has(t, /Minerai de fer : \d+\/\d+/));
  check('Quête de minage accomplie', has(t, /Quête accomplie/) && has(t, /Bram » /));
};

scenarios.pecher = async function () {
  await rcon([`leqg quete sila definir sila-diner`, `clear ${name}`, `gamemode survival ${name}`,
    `give ${name} fishing_rod[enchantments={"minecraft:lure":3}]`, 'fill 80 70 -98 82 70 -96 water',
    `tp ${name} 81.5 71 -100 0 40`]);
  const target = await questTarget('sila', /• Prises : 0\/(\d+)/);
  check('Quête de pêche active', target != null, 'cible = ' + target);
  await sleep(2000);
  await bot.equip(bot.inventory.items().find((i) => i.name === 'fishing_rod'), 'hand');
  await bot.lookAt(new Vec3(81.5, 70.6, -97), true);
  const t = Date.now();
  let caught = 0;
  for (let attempt = 0; attempt < 12 && caught < (target || 0); attempt++) {
    try {
      await bot.lookAt(new Vec3(81.5, 70.6, -97), true);
      await Promise.race([bot.fish(), sleep(30000).then(() => { throw new Error('rien ne mord'); })]);
      caught++;
      console.log('  prise', caught);
    } catch (e) {
      console.log('  pêche :', e.message);
      bot.activateItem(); // on remonte la ligne et on relance
    }
    await sleep(2000);
  }
  await sleep(1500);
  check('Progression de pêche', has(t, /Prises : \d+\/\d+/));
  check('Quête de pêche accomplie', has(t, /Quête accomplie/));
};

scenarios.explorer = async function () {
  await rcon([`gamemode survival ${name}`, 'leqg debug monde on']);
  let out = await rcon([`execute positioned ${C.x} ${C.y} ${C.z} run locate biome minecraft:forest`]);
  const m = out[0].match(/\[(-?\d+), [^,]+, (-?\d+)\]/);
  check('Une forêt existe à proximité', !!m, out[0]);
  if (!m) return;
  const dist = parseInt((out[0].match(/\((\d+) blocks away\)/) || [])[1] || '0');
  out = await rcon([`leqg quete sila definir sila-foret-souvenirs`, 'leqg quete sila info']);
  // indice seulement si le biome est à portée (≤ 6 chunks de Brume autour de la zone libérée)
  const hint = /Indice : vers le/.test(out[1]);
  check('Indice d\'exploration cohérent avec la distance', dist > 200 ? !hint : hint,
    'distance ' + dist + ' blocs, indice : ' + ((out[1].match(/Indice : ([^\n]+)/) || [])[1] || 'aucun'));
  const t = Date.now();
  await rcon([`spreadplayers ${m[1]} ${m[2]} 0 1 false ${name}`]);
  await sleep(6000);
  check('Quête d\'exploration accomplie en entrant dans le biome', has(t, /Quête accomplie/));
  await rcon([`tp ${name} 88 71 -99 0 0`]);
  // tirages successifs : les quêtes d'exploration impossibles sont écartées
  out = await rcon(['leqg quete sila passer', 'leqg quete sila passer', 'leqg quete sila passer', 'leqg quete sila passer']);
  out = await rcon(['leqg debug monde off']);
};

scenarios.coffresquete = async function () {
  await rcon(['fill 86 71 -99 90 71 -99 air', `leqg quete elya definir elya-souvenirs-enfouis`, `gamemode survival ${name}`,
    `tp ${name} 88 71 -101 0 0`, 'leqg coffre 86 71 -99', 'leqg coffre 90 71 -99']);
  await sleep(2000);
  const t = Date.now();
  for (const x of [86, 90]) {
    const block = bot.blockAt(new Vec3(x, 71, -99));
    await bot.lookAt(block.position.offset(0.5, 0.5, 0.5), true);
    const win = await bot.openContainer(block).catch(() => null);
    if (win) bot.closeWindow(win);
    await sleep(900);
  }
  await sleep(1000);
  check('Quête « coffres » accomplie', has(t, /Quête accomplie/) && has(t, /souvenirs enfouis/));
};

// ── Robustesse ──────────────────────────────────────────────
function roles(out) {
  const m = out.match(/roles: \{([^}]*)\}/);
  const res = {};
  if (m) m[1].split(', ').filter(Boolean).forEach((kv) => { const [k, v] = kv.split('='); res[k] = parseInt(v); });
  return res;
}

scenarios.doublon = async function () {
  await rcon([`tp ${name} 88 71 -99 0 0`]);
  await sleep(2000);
  await rcon(['summon mannequin 84.5 71 -109.5 {BukkitValues:{"leqg:role":"pnj:oracle"},CustomName:"Intrus"}']);
  let r = roles((await rcon(['mtest compter']))[0]);
  check('Doublon injecté (2 Elya)', r['pnj:oracle(mannequin)'] === 2, JSON.stringify(r));
  await sleep(6500);
  r = roles((await rcon(['mtest compter']))[0]);
  check('Doublon supprimé par l\'entretien', r['pnj:oracle(mannequin)'] === 1, JSON.stringify(r));
  // un Gardien tué (/kill) revient tout seul
  await rcon(['kill @e[type=mannequin,x=82.5,y=71,z=-105.5,distance=..1]']);
  await sleep(6500);
  r = roles((await rcon(['mtest compter']))[0]);
  check('Sila tuée par /kill : réapparue', r['pnj:eclaireuse(mannequin)'] === 1, JSON.stringify(r));
};

scenarios.reload = async function () {
  const fs = require('fs');
  const file = process.env.SERVER_DIR + '/plugins/LEQG/pnj.yml';
  const orig = fs.readFileSync(file, 'utf8');
  fs.writeFileSync(file, orig.replace('nom: "Elya"', 'nom: "Elya la Sage"'));
  await rcon(['leqg reload']);
  await sleep(6500);
  let out = await rcon(['data get entity @e[type=mannequin,limit=1,sort=nearest,x=84.5,y=71,z=-109.5] CustomName']);
  check('Après /leqg reload : nouveau nom appliqué', /Elya la Sage/.test(out[0]), out[0]);
  fs.writeFileSync(file, orig);
  await rcon(['leqg reload']);
  await sleep(6500);
  out = await rcon(['data get entity @e[type=mannequin,limit=1,sort=nearest,x=84.5,y=71,z=-109.5] CustomName', 'mtest compter']);
  check('Nom d\'origine rétabli, aucun doublon', /"Elya"|text: "Elya"|Elya"/.test(out[0]) && !/Sage/.test(out[0]), out[0]);
  // fichier illisible : le module reste debout avec les valeurs par défaut
  fs.writeFileSync(file, 'gardiens: [ceci: n\'est pas: du yaml\n');
  out = await rcon(['leqg reload', 'leqg diag config', 'leqg pnj liste']);
  // erreur de syntaxe : signalée par le noyau (leqg diag config), et les Gardiens restent là avec le contenu du jar
  const broken = (out[1].match(/[^\n]*pnj\.yml[^\n]*/) || [''])[0];
  check('pnj.yml cassé : avertissement et valeurs par défaut', broken !== '' && !/sans erreur/.test(broken)
    && /Elya \[oracle\] : présent/.test(out[2]), broken);
  fs.writeFileSync(file, orig);
  out = await rcon(['leqg reload', 'leqg diag monde']);
  check('pnj.yml réparé : plus d\'avertissement', /lus sans erreur/.test(out[1]));
};

scenarios.dechargement = async function () {
  await rcon(['forceload remove all', `gamemode spectator ${name}`, `tp ${name} 88 71 -99 0 0`, 'leqg marchand venir']);
  await sleep(7000);
  let out = await rcon(['leqg pnj liste']);
  check('Orvin présent (chunk chargé par le joueur)', /Orvin \[marchand\] : présent/.test(out[0]));
  await rcon([`tp ${name} 88 120 900 0 0`]);
  await sleep(30000);
  out = await rcon(['leqg pnj liste']);
  check('Sanctuaire déchargé (plus personne)', /chunk non chargé/.test(out[0]), out[0].split('\n')[1]);
  await rcon(['leqg marchand partir']);
  await sleep(1000);
  await rcon([`tp ${name} 88 71 -99 0 0`]);
  await sleep(8000);
  const r = roles((await rcon(['mtest compter']))[0]);
  check('Au retour : Orvin parti (entité retirée au chargement)', !r['pnj:marchand(mannequin)'], JSON.stringify(r));
  check('Au retour : Elya, Sila, Bram uniques', r['pnj:oracle(mannequin)'] === 1 && r['pnj:eclaireuse(mannequin)'] === 1
    && r['pnj:forgeron(mannequin)'] === 1, JSON.stringify(r));
  await rcon(['forceload add 79 -113 97 -95', `gamemode survival ${name}`]);
};

scenarios.sanctuaire = async function () {
  await rcon([`tp ${name} 88 71 -99 0 0`, 'mtest sanssanctuaire']);
  let out = await rcon(['leqg diag monde']);
  check('Sans Sanctuaire : le module attend sans erreur', /Sanctuaire pas encore construit/.test(out[0]) && !/✘/.test(out[0]));
  // Sanctuaire déclaré ailleurs (20 blocs au sud) : les Gardiens s'y rendent
  await rcon(['mtest sanctuaire 88 70 -84']);
  await sleep(6500);
  out = await rcon(['leqg pnj liste']);
  check('Gardiens déplacés vers le nouveau Sanctuaire', /Elya \[oracle\] : présent \([^)]*\) en 84 71 -90/.test(out[0]), out[0].split('\n')[1]);
  await rcon(['mtest sanctuaire 88 70 -104']);
  await sleep(6500);
  out = await rcon(['leqg pnj liste', 'mtest compter']);
  check('Retour au Sanctuaire d\'origine', /Elya \[oracle\] : présent \([^)]*\) en 84 71 -110/.test(out[0]));
  const r = roles(out[1]);
  check('Toujours aucun doublon', Object.values(r).every((v) => v === 1), JSON.stringify(r));
};

scenarios.victoire = async function () {
  await rcon([`tp ${name} 88 71 -99 0 0`, 'leqg coffre pages 4', `clear ${name}`]);
  const t = Date.now();
  await rcon(['mtest victoire']);
  await sleep(36000);
  check('Révélation des dernières pages', has(t, /derniers mots d'Aldric/));
  check('Journal d\'Aldric complet annoncé', has(t, /journal d'Aldric est complet/));
  check('Réactions des Gardiens à la victoire', has(t, /Sila » /) && has(t, /Bram » /) && has(t, /Orvin » /));
  const out = await rcon([`clear ${name} written_book 0`, 'leqg coffre pages']);
  check('Carnet d\'Aldric reçu', /Found 1/.test(out[0]), out[0]);
  check('10 pages sur 10', /10<\/yellow>|: 10\/10|10\/10/.test(out[1]), out[1]);
};

scenarios.bavardage = async function () {
  await rcon([`gamemode survival ${name}`, `tp ${name} ${ANCHOR.forgeron.x - 2} 71 ${ANCHOR.forgeron.z} -90 0`]);
  await sleep(2500);
  let t = Date.now();
  await talkTo(ANCHOR.forgeron); await sleep(1500);
  check('Bram salue', has(t, /Bram » /));
  t = Date.now(); await click('[Quête]'); await sleep(4000);
  check('Bram présente sa quête', has(t, /Bram — /) && has(t, /Récompense/));
  t = Date.now(); await click('[Parler]'); await sleep(6000);
  check('Bram parle (bourru)', count(t, /Bram » /) >= 1);
  t = Date.now(); await click('[Histoire]'); await sleep(6000);
  check('Histoire de Bram', has(t, /forgeron du Sanctuaire/));
  await rcon(['leqg marchand venir', `tp ${name} ${ANCHOR.marchand.x - 2} 71 ${ANCHOR.marchand.z} -90 0`]);
  await sleep(3000);
  const winP = new Promise((res) => bot.once('windowOpen', res));
  t = Date.now();
  await talkTo(ANCHOR.marchand);
  const win = await Promise.race([winP, sleep(4000).then(() => null)]);
  if (win) bot.closeWindow(win);
  await sleep(1000);
  t = Date.now(); await click('[Parler]'); await sleep(6000);
  check('Orvin bavarde', count(t, /Orvin » /) >= 1);
  t = Date.now(); await click('[Histoire]'); await sleep(7000);
  check('Histoire d\'Orvin', has(t, /Orvin » .*(histoire|marchand)/i));
  t = Date.now(); await click('[Échanger]'); await sleep(2000);
  check('Option « Échanger » rouvre la boutique', !!bot.currentWindow);
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  await rcon(['leqg marchand partir']);
};

// ── Lancement ────────────────────────────────────────────────
const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
bot.on('message', (jsonMsg, position) => {
  const text = jsonMsg.toString();
  log.push({ t: Date.now(), text, json: jsonMsg.json, position });
  console.log(position === 'game_info' ? 'ACTION' : 'MSG   ', text);
});
bot.on('actionBar', (jsonMsg) => {
  const text = jsonMsg.toString();
  log.push({ t: Date.now(), text, json: jsonMsg.json, position: 'game_info' });
  console.log('ACTION', text);
});
// la barre d'action arrive (via ViaBackwards) en paquet « action_bar », que mineflayer n'expose pas
bot.once('login', () => {
  const ChatMessage = require('prismarine-chat')(bot.registry);
  bot._client.on('action_bar', (packet) => {
    let text;
    try { text = ChatMessage.fromNotch(packet.text).toString(); } catch (e) { text = JSON.stringify(packet.text); }
    log.push({ t: Date.now(), text, json: null, position: 'game_info' });
    console.log('ACTION', text);
  });
});
bot.on('title', (text, type) => {
  log.push({ t: Date.now(), text: String(text), json: null, position: 'title' });
  console.log('TITLE ', type, String(text));
});
bot.on('kicked', (r) => { console.log('KICKED', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => { console.log('ERROR', e.message); });
bot.once('spawn', async () => {
  try {
    await rcon([`op ${name}`]);
    await sleep(1500);
    await scenarios[scenario]();
  } catch (e) {
    console.log('EXCEPTION', e.stack);
    check('scénario sans exception', false, e.message);
  }
  const fails = results.filter((r) => !r.ok).length;
  console.log(`\n=== ${scenario} : ${results.length - fails}/${results.length} vérifications OK ===`);
  bot.quit();
  setTimeout(() => process.exit(fails ? 1 : 0), 500);
});
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 180000);
