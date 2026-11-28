// Remise à zéro et module monde : entre « leqg reset confirmer » et le redémarrage, les quêtes, les Coffres de Brume et
// les commandes admin du monde sont figés ; au redémarrage, la nouvelle partie repart propre.
//   node monde-remise-a-zero.js avant : chapitre 2 (« leqg requete rite » puis « leqg requete skip »), un Coffre de
//        Brume posé près du Sanctuaire, Sila en chasse (sila-marcheurs-lents), Bram en livraison (bram-souffle-forge),
//        Elya en coffres (elya-souvenirs-enfouis) ; le bot abat un zombie (husk) et remet du charbon à Bram (les quêtes
//        avancent), puis « leqg reset confirmer » et, AVANT le redémarrage :
//          - le Coffre de Brume s'ouvre comme un coffre ordinaire : butin présent, ni annonce, ni page d'Aldric, ni
//            Lueur, ni progrès de la quête d'Elya ; compteurs de « leqg coffre liste » inchangés ;
//          - un zombie abattu ne fait plus avancer la quête de Sila (ni barre d'action, ni « leqg quete sila info ») ;
//          - accroupi + clic droit sur Bram, charbon en main : rien n'est pris, réponse « …les quêtes reprendront après
//            le redémarrage du serveur. » ;
//          - les sous-commandes du monde qui changeraient la partie (pnj respawn, quete passer|terminer|definir,
//            coffre <x y z>|pages <n>, marchand venir|partir, evenement nuit|stop) répondent « Partie remise à zéro :
//            redémarre d'abord le serveur » et ne changent rien, « leqg coffre ici » aussi tapé en jeu par le bot op ;
//          - les consultations (pnj liste, quete liste, quete sila info, coffre liste, coffre pages, marchand info,
//            evenement info) répondent normalement.
//   (redémarrer le serveur)
//   node monde-remise-a-zero.js apres : « leqg diag » finit par « Tout est en ordre ✔ », chapitre 1, quêtes reparties
//        de zéro (plus rien de l'ancienne partie, Bram absent), compteurs des coffres et des pages à zéro, l'ancien
//        coffre redevenu un coffre ordinaire, Sanctuaire reconstruit au même endroit, Gardiens et affichages sans
//        doublon.
// À lancer sur un monde neuf (production : « start-test-server.sh … --fresh --prod »).
// Variables : PORT, RCON (voir brume-lib.js), BOT (pseudo, défaut BotFige), STATE (fichier d'état, sinon $TMPDIR ou
// /tmp/monde-remise-a-zero-etat.json).
const fs = require('fs');
const path = require('path');
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, waitFor, sleep, check, summary, Vec3 } = L;

const NAME = process.env.BOT || 'BotFige';
const phase = process.argv[2] || 'avant';
const STATE = process.env.STATE || path.join(process.env.TMPDIR || '/tmp', 'monde-remise-a-zero-etat.json');
const ANCH = { oracle: [-3.5, 1, -5.5], forgeron: [6.5, 1, -1.5], eclaireuse: [-5.5, 1, -1.5] };
const REFUS = /redémarre d'abord le serveur/;
const FIGE = /La partie vient d'être remise à zéro : les quêtes reprendront après le redémarrage du serveur\./;
const GARDIENS = ['pnj:oracle', 'pnj:eclaireuse', 'pnj:forgeron', 'pnj:marchand'];

/** Réponse d'une seule commande RCON (sans la ligne « > commande » de rcon.py). */
const one = (c) => rcon(c).split('\n').filter((l) => !l.startsWith('> ')).join('\n').trim();
const short = (s) => s.replace(/\s*\n\s*/g, ' ⏎ ').slice(0, 220);

function sanctuary () {
  const info = one('leqg sanctuaire info');
  const m = info.match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  return m ? { x: parseInt(m[1]), y: parseInt(m[2]), z: parseInt(m[3]), info } : { info };
}

function count (selector) {
  const m = one(`execute if entity ${selector}`).match(/count: (\d+)/i);
  return m ? parseInt(m[1]) : 0;
}

const role = (r) => `nbt={BukkitValues:{"leqg:role":"${r}"}}`;
function entities (s, range = 'distance=..30') {
  const at = `x=${s.x},y=${s.y},z=${s.z},${range}`;
  return {
    gardiens: GARDIENS.reduce((n, r) => n + count(`@e[${at},${role(r)}]`), 0),
    textes: count(`@e[type=minecraft:text_display,${at},${role('affichage:coeur')}]`) +
      count(`@e[type=minecraft:text_display,${at},${role('affichage:hall')}]`),
    objets: count(`@e[type=minecraft:item_display,${at},${role('affichage:coeur-objet')}]`)
  };
}

/** Nombre d'objets d'un type dans l'inventaire du joueur (« clear … 0 » ne retire rien). */
function items (item) {
  const out = one(`clear ${NAME} ${item} 0`);
  const m = out.match(/Found (\d+) matching/);
  return m ? parseInt(m[1]) : 0;
}

/** Progression « n/t » de la première ligne d'objectif de « leqg quete <pnj> info » qui correspond. */
function progress (giver, label = '[^:\\n]+') {
  const info = one(`leqg quete ${giver} info`);
  const id = (info.match(/Quête ([a-z0-9-]+)/) || [])[1] || null;
  const m = info.match(new RegExp(`• ${label} : (\\d+)/(\\d+)`));
  return { id, n: m ? parseInt(m[1]) : null, t: m ? parseInt(m[2]) : null, info };
}

/** Quête et lignes d'objectif « • … : n/t » (la ligne « Récompense » perd ses Lueurs pendant la remise à zéro). */
const objectives = (info) => ((info.match(/Quête [a-z0-9-]+/) || [''])[0] + ' ' + (info.match(/• [^\n]+ : \d+\/\d+/g) || []).join(' ; ')).trim();

/** Le Gardien le plus proche de son ancre (entité vue par le bot). */
function npc (bot, s, id) {
  const a = ANCH[id];
  const p = new Vec3(s.x + a[0], s.y + a[1], s.z + a[2]);
  return Object.values(bot.entities).filter((e) => e !== bot.entity && e.position.distanceTo(p) < 3 && e.name !== 'item')
    .sort((x, y) => x.position.distanceTo(p) - y.position.distanceTo(p))[0];
}

/** Se place à 2 blocs du Gardien, côté centre du Sanctuaire. */
async function goNear (bot, s, id) {
  const a = ANCH[id];
  const len = Math.hypot(a[0], a[2]);
  rcon(`tp ${NAME} ${(s.x + a[0] - 2 * a[0] / len).toFixed(2)} ${s.y + 1} ${(s.z + a[2] - 2 * a[2] / len).toFixed(2)}`);
  await sleep(1500);
}

let seq = 2000;
/** Clic droit sur le Gardien comme le vrai client (interact_at + interact, puis l'objet en main, même tick). */
async function clickNpc (bot, e, sneaking) {
  await bot.lookAt(e.position.offset(0, 1.4, 0), true);
  await sleep(300);
  bot._client.write('use_entity', { target: e.id, mouse: 2, x: 0, y: 1.2, z: 0, hand: 0, sneaking });
  bot._client.write('use_entity', { target: e.id, mouse: 0, hand: 0, sneaking });
  bot._client.write('use_item', { hand: 0, sequence: seq++ });
}

/** Accroupi + clic droit sur le Gardien, l'objet en main. */
async function deliver (bot, s, id, item) {
  await goNear(bot, s, id);
  const it = bot.inventory.items().find((i) => i.name === item);
  if (it) await bot.equip(it, 'hand');
  await sleep(300);
  const e = npc(bot, s, id);
  if (!e) return false;
  bot.setControlState('sneak', true);
  await sleep(400);
  await clickNpc(bot, e, true);
  await sleep(1800);
  bot.setControlState('sneak', false);
  await sleep(300);
  return true;
}

/** Un zombie du désert (husk, de la famille #zombies, ne brûle pas au soleil) immobile, 1 PV, abattu à l'épée. */
async function killZombie (bot) {
  const p = bot.entity.position;
  rcon(`summon minecraft:husk ${p.x.toFixed(1)} ${p.y.toFixed(1)} ${(p.z + 2).toFixed(1)} {NoAI:1b,PersistenceRequired:1b,Health:1f,Tags:["leqg_test_cible"]}`);
  await sleep(800);
  const zombie = () => Object.values(bot.entities).find((e) => e.name === 'husk' && e.position.distanceTo(bot.entity.position) < 5);
  const deadline = Date.now() + 8000;
  let z = zombie();
  while (z && Date.now() < deadline) {
    await bot.lookAt(z.position.offset(0, 1, 0), true);
    bot.attack(z);
    await sleep(600);
    z = bot.entities[z.id];
  }
  await sleep(800);
  return count('@e[type=minecraft:husk,tag=leqg_test_cible]') === 0;
}

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  const s = sanctuary();
  rcon(`op ${NAME}`, `gamemode survival ${NAME}`, `clear ${NAME}`, `effect give ${NAME} resistance 600 4 true`,
    `effect give ${NAME} saturation 600 1 true`, `tp ${NAME} ${s.x + 0.5} ${s.y + 1} ${s.z + 0.5}`);
  await sleep(6000); // Sanctuaire chargé : Gardiens et affichages en place

  if (phase === 'avant') {
    // ── Préparation : chapitre 2, quêtes choisies, un Coffre de Brume ──────────────────────
    console.log(one('leqg requete rite'));
    await sleep(1500);
    console.log(one('leqg requete skip'));
    await waitFor(() => /II — /.test(one('leqg chapitre')), 20000, 1000);
    check('préparation : chapitre 2', /II — /.test(one('leqg chapitre')), short(one('leqg chapitre')));
    await waitFor(() => /Bram \[forgeron\] : présent/.test(one('leqg pnj liste')), 25000, 1000);
    const pnj0 = one('leqg pnj liste');
    check('préparation : Bram est au Sanctuaire', /Bram \[forgeron\] : présent/.test(pnj0), short(pnj0));
    await sleep(9000); // fin de la mise en scène du chapitre et des nouvelles quêtes tirées au passage
    for (const c of ['leqg quete sila definir sila-marcheurs-lents', 'leqg quete bram definir bram-souffle-forge',
      'leqg quete elya definir elya-souvenirs-enfouis']) console.log(c, '→', short(one(c)));
    const chest = new Vec3(s.x + 2, s.y + 1, s.z + 10);
    rcon(`setblock ${chest.x} ${chest.y} ${chest.z} minecraft:air`);
    const placed = one(`leqg coffre ${chest.x} ${chest.y} ${chest.z}`);
    check('préparation : Coffre de Brume posé près du Sanctuaire', /Coffre de Brume posé/.test(placed), short(placed));

    // ── Les quêtes avancent normalement avant la remise à zéro ─────────────────────────────
    rcon(`give ${NAME} minecraft:diamond_sword 1`);
    await sleep(600);
    await bot.equip(bot.inventory.items().find((i) => i.name === 'diamond_sword'), 'hand');
    rcon(`tp ${NAME} ${s.x + 0.5} ${s.y + 1} ${s.z + 2.5} 0 0`);
    await sleep(1200);
    const sila0 = progress('sila', 'Zombies');
    check('Sila : quête de chasse « sila-marcheurs-lents » active', sila0.id === 'sila-marcheurs-lents' && sila0.n === 0, short(sila0.info));
    bot.actionBars.length = 0;
    check('zombie abattu avant la remise à zéro', await killZombie(bot));
    const sila1 = progress('sila', 'Zombies');
    check('avant la remise à zéro, la chasse avance (1 zombie)', sila1.n === 1, short(sila1.info));
    check('avant la remise à zéro, barre d\'action « Zombies : 1/… »', bot.actionBars.some((m) => /Zombies : 1\//.test(m)), bot.actionBars.slice(-2).join(' | '));
    const bram0 = progress('bram');
    check('Bram : quête de livraison « bram-souffle-forge » active', bram0.id === 'bram-souffle-forge' && bram0.n === 0, short(bram0.info));
    rcon(`give ${NAME} minecraft:coal 4`);
    await sleep(600);
    bot.inbox.length = 0;
    await deliver(bot, s, 'forgeron', 'coal');
    const bram1 = progress('bram');
    check('avant la remise à zéro, la livraison avance (4 charbons remis)', bram1.n === 4 && items('minecraft:coal') === 0,
      `${short(bram1.info)} — reste ${items('minecraft:coal')} charbon(s) ; ${bot.inbox.slice(-2).join(' ⏎ ')}`);

    // ── État de référence, puis remise à zéro ─────────────────────────────────────────────
    const consult = ['leqg pnj liste', 'leqg quete liste', 'leqg quete sila info', 'leqg quete bram info', 'leqg quete elya info',
      'leqg coffre liste', 'leqg coffre pages', 'leqg marchand info', 'leqg evenement info'];
    const ref = {};
    for (const c of consult) ref[c] = one(c);
    const ent0 = entities(s);
    console.log('AVANT', JSON.stringify(ent0));
    rcon(`tp ${NAME} ${s.x + 2.5} ${s.y + 1} ${s.z + 8.5} 0 0`);
    await sleep(1200);
    bot.inbox.length = 0;
    console.log(one('leqg reset confirmer'));
    await sleep(3000);

    // ── 1. Le Coffre de Brume s'ouvre comme un coffre ordinaire ─────────────────────────────
    bot.inbox.length = 0;
    const block = bot.blockAt(chest);
    let win = null;
    if (block && block.name === 'chest') {
      await bot.lookAt(chest.offset(0.5, 0.5, 0.5), true);
      win = await bot.openContainer(block).catch(() => null);
    }
    const loot = win ? win.containerItems() : [];
    console.log('  butin :', loot.map((i) => i.count + 'x' + i.name).join(', '));
    check('coffre : il s\'ouvre pendant la remise à zéro', !!win, block && block.name);
    check('coffre : son butin est là', loot.length >= 1, loot.length + ' pile(s)');
    check('coffre : aucune page d\'Aldric dedans', !loot.some((i) => i.name === 'written_book'));
    if (win) bot.closeWindow(win);
    await sleep(2500);
    const noise = bot.inbox.filter((m) => /Coffre de Brume|Page perdue|Aldric|Lueur|Quête|Elya/.test(m));
    check('coffre : ni annonce, ni page, ni Lueur, ni quête dans le chat', noise.length === 0, noise.join(' ⏎ '));
    check('coffre : la quête d\'Elya (coffres) n\'avance pas', objectives(one('leqg quete elya info')) === objectives(ref['leqg quete elya info']) &&
      / 0\/\d+/.test(objectives(ref['leqg quete elya info'])), objectives(one('leqg quete elya info')));
    check('coffre : compteurs inchangés (leqg coffre liste)', one('leqg coffre liste') === ref['leqg coffre liste'], short(one('leqg coffre liste')));
    check('coffre : pages d\'Aldric inchangées', one('leqg coffre pages') === ref['leqg coffre pages'], one('leqg coffre pages'));

    // ── 2. Abattre un zombie ne fait plus avancer la chasse de Sila ─────────────────────────
    rcon(`tp ${NAME} ${s.x + 0.5} ${s.y + 1} ${s.z + 2.5} 0 0`);
    await sleep(1200);
    await bot.equip(bot.inventory.items().find((i) => i.name === 'diamond_sword'), 'hand');
    bot.actionBars.length = 0;
    bot.inbox.length = 0;
    check('zombie abattu pendant la remise à zéro', await killZombie(bot));
    await sleep(1000);
    check('chasse figée : toujours 1 zombie', progress('sila', 'Zombies').n === 1, short(one('leqg quete sila info')));
    check('chasse figée : aucune barre d\'action de progression', !bot.actionBars.some((m) => /Zombies : \d+\//.test(m)), bot.actionBars.join(' | '));

    // ── 3. Livraison accroupi : rien n'est pris ───────────────────────────────────────────
    rcon(`give ${NAME} minecraft:coal 8`);
    await sleep(600);
    bot.inbox.length = 0;
    check('livraison : Bram est là', await deliver(bot, s, 'forgeron', 'coal'));
    check('livraison : aucun charbon pris (8)', items('minecraft:coal') === 8, items('minecraft:coal') + ' charbon(s)');
    check('livraison : « …les quêtes reprendront après le redémarrage du serveur. »', bot.inbox.some((m) => FIGE.test(m)), bot.inbox.slice(-3).join(' ⏎ '));
    check('livraison : pas de « Tu remets à Bram »', !bot.inbox.some((m) => /Tu remets à/.test(m)));
    check('livraison figée : toujours 4 charbons', progress('bram').n === 4, short(one('leqg quete bram info')));

    // ── 4. Sous-commandes du monde qui changeraient la partie : refusées ─────────────────────
    const spot = new Vec3(s.x - 2, s.y + 1, s.z + 10);
    rcon(`setblock ${spot.x} ${spot.y} ${spot.z} minecraft:air`);
    for (const c of ['leqg pnj respawn', 'leqg quete sila passer', 'leqg quete sila terminer',
      'leqg quete sila definir sila-os-et-toiles', `leqg coffre ${spot.x} ${spot.y} ${spot.z}`, 'leqg coffre pages 3',
      'leqg marchand venir', 'leqg marchand partir', 'leqg evenement nuit', 'leqg evenement stop']) {
      const out = one(c);
      check(`refusé : ${c}`, REFUS.test(out), short(out));
    }
    const away = new Vec3(s.x - 2, s.y + 1, s.z + 12);
    rcon(`setblock ${away.x} ${away.y} ${away.z} minecraft:air`, `tp ${NAME} ${away.x + 0.5} ${away.y} ${away.z + 0.5}`);
    await sleep(1200);
    bot.inbox.length = 0;
    bot.chat('/leqg coffre ici');
    await sleep(1500);
    check('refusé en jeu (op) : /leqg coffre ici', bot.inbox.some((m) => REFUS.test(m)), bot.inbox.slice(-2).join(' ⏎ '));
    check('aucun coffre posé (coordonnées, ici)', /Test passed/.test(one(`execute if block ${spot.x} ${spot.y} ${spot.z} minecraft:air`)) &&
      /Test passed/.test(one(`execute if block ${away.x} ${away.y} ${away.z} minecraft:air`)));
    check('rien n\'a changé : quête de Sila', objectives(one('leqg quete sila info')) === objectives(ref['leqg quete sila info']), objectives(one('leqg quete sila info')));
    console.log('(info) récompense de Sila pendant la remise à zéro :', (one('leqg quete sila info').match(/Récompense[^\n]*/) || [''])[0]);
    check('rien n\'a changé : compteurs des coffres et des pages', one('leqg coffre liste') === ref['leqg coffre liste'] &&
      one('leqg coffre pages') === ref['leqg coffre pages'], short(one('leqg coffre liste')));
    check('rien n\'a changé : Orvin', one('leqg marchand info') === ref['leqg marchand info'], short(one('leqg marchand info')));
    check('rien n\'a changé : pas de Nuit de Brume', /Nuit de Brume : non/.test(one('leqg evenement info')), short(one('leqg evenement info')));
    const ent1 = entities(s);
    check('rien n\'a changé : Gardiens et affichages toujours là', JSON.stringify(ent1) === JSON.stringify(ent0), `${JSON.stringify(ent0)} → ${JSON.stringify(ent1)}`);

    // ── 5. Consultations : réponses normales ─────────────────────────────────────────────
    const expected = {
      'leqg pnj liste': /Bram \[forgeron\]/,
      'leqg quete liste': /sila-marcheurs-lents/,
      'leqg quete sila info': /Quête sila-marcheurs-lents/,
      'leqg coffre liste': /Coffres de Brume : apparus 1/,
      'leqg coffre pages': /Pages d'Aldric trouvées : 0\//,
      'leqg marchand info': /Orvin/,
      'leqg evenement info': /Nuit de Brume/
    };
    for (const [c, re] of Object.entries(expected)) {
      const out = one(c);
      check(`consultation permise : ${c}`, re.test(out) && !REFUS.test(out), short(out));
    }

    // l'ancien coffre ouvert pendant la remise à zéro peut-il être cassé ? (pour information)
    rcon(`tp ${NAME} ${s.x + 2.5} ${s.y + 1} ${s.z + 8.5} 0 30`, `give ${NAME} minecraft:diamond_axe 1`);
    await sleep(1200);
    await bot.equip(bot.inventory.items().find((i) => i.name === 'diamond_axe'), 'hand');
    bot.actionBars.length = 0;
    try { await bot.dig(bot.blockAt(chest), true); } catch (e) { /* annulé */ }
    await sleep(1000);
    console.log(`(info) coffre ouvert pendant la remise à zéro puis cassé : ${bot.blockAt(chest) ? bot.blockAt(chest).name : '?'} — barre : ${bot.actionBars.slice(-1).join('')}`);

    fs.writeFileSync(STATE, JSON.stringify({ s: { x: s.x, y: s.y, z: s.z }, chest: { x: chest.x, y: chest.y, z: chest.z }, ent: ent0 }));
  } else {
    const before = JSON.parse(fs.readFileSync(STATE, 'utf8'));
    const diag = one('leqg diag');
    const last = diag.split('\n').filter((l) => l.trim()).pop() || '';
    check('« leqg diag » finit par « Tout est en ordre ✔ »', /Tout est en ordre ✔/.test(last),
      last + ' ⏎ ' + diag.split('\n').filter((l) => /⚠|✘/.test(l)).join(' ⏎ '));
    check('chapitre 1', /I — L'Éveil/.test(one('leqg chapitre')), short(one('leqg chapitre')));
    check('Sanctuaire reconstruit au même endroit', s.x === before.s.x && s.y === before.s.y && s.z === before.s.z,
      `${JSON.stringify(before.s)} → ${JSON.stringify({ x: s.x, y: s.y, z: s.z })}`);
    const sila = progress('sila');
    check('Sila : la quête de l\'ancienne partie est oubliée (rien d\'avancé)', !(sila.id === 'sila-marcheurs-lents' && sila.n > 0) && (sila.n === null || sila.n === 0), short(sila.info));
    const bram = one('leqg quete bram info');
    check('Bram : plus de quête (il revient au chapitre 2)', /Aucune quête active/.test(bram), short(bram));
    const elya = progress('elya');
    check('Elya : rien d\'avancé', elya.n === null || elya.n === 0, short(elya.info));
    const diagMonde = one('leqg diag monde');
    check('leqg diag monde : quêtes à 0 %, aucun participant', !/Quête — [^\n]*[1-9]\d* %/.test(diagMonde), short(diagMonde.split('\n').filter((l) => /Quête/.test(l)).join('\n')));
    const coffres = one('leqg coffre liste');
    check('compteurs des coffres et des pages remis à zéro', /apparus 0, ouverts 0, en attente 0 — Pages d'Aldric : 0\//.test(coffres), short(coffres));
    check('« leqg coffre pages » : 0', /Pages d'Aldric trouvées : 0\//.test(one('leqg coffre pages')), one('leqg coffre pages'));
    check('Orvin absent, pas de Nuit de Brume', /en voyage/.test(one('leqg marchand info')) && /Nuit de Brume : non/.test(one('leqg evenement info')),
      short(one('leqg marchand info') + ' ' + one('leqg evenement info')));
    const ent = entities(s);
    console.log('APRES', JSON.stringify(ent));
    check('Gardiens sans doublon (2 au chapitre 1 : Elya et Sila)', ent.gardiens === 2, `${JSON.stringify(before.ent)} → ${JSON.stringify(ent)}`);
    check('affichages sans doublon (2 textes, 1 cœur de la mer)', ent.textes === 2 && ent.objets === 1, JSON.stringify(ent));
    const far = entities(s, 'distance=31..300');
    check('pas d\'autre Gardien ni affichage ailleurs', far.gardiens === 0 && far.textes === 0 && far.objets === 0, JSON.stringify(far));
    // l'ancien Coffre de Brume (s'il est resté) n'est plus qu'un coffre ordinaire : il se casse
    const c = new Vec3(before.chest.x, before.chest.y, before.chest.z);
    if (/Test passed/.test(one(`execute if block ${c.x} ${c.y} ${c.z} minecraft:chest`))) {
      rcon(`tp ${NAME} ${c.x + 0.5} ${c.y} ${c.z - 1.5} 0 30`, `give ${NAME} minecraft:diamond_axe 1`);
      await sleep(1500);
      await bot.equip(bot.inventory.items().find((i) => i.name === 'diamond_axe'), 'hand');
      try { await bot.dig(bot.blockAt(c), true); } catch (e) { /* annulé */ }
      await sleep(1000);
      check('l\'ancien Coffre de Brume se casse comme un coffre ordinaire', !/Test passed/.test(one(`execute if block ${c.x} ${c.y} ${c.z} minecraft:chest`)));
    } else {
      console.log('(l\'ancien coffre n\'est plus là)');
    }
  }
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.log('EXCEPTION', e.stack); check('scénario sans exception', false, e.message); summary(); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 240000);
