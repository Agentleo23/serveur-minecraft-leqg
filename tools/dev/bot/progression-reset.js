// Remise à zéro depuis le chapitre 5 (module progression).
//   node progression-reset.js avant  : Rite IV accompli pendant l'absence d'un joueur connu (sa part est mise de côté),
//                                      chapitre 5, 12 yeux + portail allumé, « leqg reset confirmer », puis vérifie
//                                      que tout est refusé proprement jusqu'au redémarrage, que « leqg diag progression »
//                                      et « leqg requete info » ne parlent plus de l'ancienne offrande (ni compteurs, ni
//                                      récompenses promises, ni commande refusée), que le Hall n'invite plus à offrir,
//                                      et que l'ancien Sanctuaire reste protégé : clic droit sur le Cœur bûches en main
//                                      (menu « Le Cœur sommeille », dépôt refusé, aucune bûche posée), bloc cassé ou
//                                      posé, œil dans le Sceau refusés, affichages et Gardiens toujours là
//   (redémarrer le serveur)
//   node progression-reset.js apres  : un seul Sanctuaire, au même endroit, Sceau fermé, pas de portail,
//                                      chapitre 1 (offrande 1/8, compteurs à zéro, plus de récompense mise de côté),
//                                      Hall de la nouvelle partie, Gardiens et affichages sans doublon
// Seuls les affichages et les Gardiens de LEQG sont comptés (étiquette PDC « leqg:role » : affichage:coeur,
// affichage:hall, affichage:coeur-objet, pnj:…) : un hologramme de tombe GravesX laissé par un autre test ne gêne pas.
// Variables : PORT, RCON (voir brume-lib.js), STATE (fichier d'état, sinon $TMPDIR ou /tmp/progression-reset-etat.json).
const fs = require('fs');
const path = require('path');
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary, Vec3 } = L;
const { displayText } = require('./progression-lib');

const NAME = process.env.BOT || 'BotReset';
const phase = process.argv[2] || 'avant';
const STATE = process.env.STATE || path.join(process.env.TMPDIR || '/tmp', 'progression-reset-etat.json');

function sanctuary () {
  const info = rcon('leqg sanctuaire info');
  const m = info.match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  return m ? { x: parseInt(m[1]), y: parseInt(m[2]), z: parseInt(m[3]), info } : { info };
}

function count (selector) {
  const out = rcon(`execute if entity ${selector}`);
  const m = out.match(/count: (\d+)/i);
  return m ? parseInt(m[1]) : 0;
}

function isBlock (x, y, z, block) {
  return /Test passed/.test(rcon(`execute if block ${x} ${y} ${z} ${block}`));
}

function seal (s) {
  let frames = 0; let eyes = 0; let portal = 0;
  for (let dx = -2; dx <= 2; dx++) {
    for (let dz = -2; dz <= 2; dz++) {
      const edge = Math.max(Math.abs(dx), Math.abs(dz)) === 2;
      const corner = Math.abs(dx) === 2 && Math.abs(dz) === 2;
      if (edge && !corner) {
        if (isBlock(s.x + dx, s.y, s.z + dz, 'minecraft:end_portal_frame')) frames++;
        if (isBlock(s.x + dx, s.y, s.z + dz, 'minecraft:end_portal_frame[eye=true]')) eyes++;
      } else if (!edge && isBlock(s.x + dx, s.y, s.z + dz, 'minecraft:end_portal')) portal++;
    }
  }
  return { frames, eyes, portal };
}

/** Sélecteur des entités de LEQG qui portent ce rôle (PersistentDataContainer → NBT « BukkitValues »). */
const role = (r) => `nbt={BukkitValues:{"leqg:role":"${r}"}}`;
const GARDIENS = ['pnj:oracle', 'pnj:eclaireuse', 'pnj:forgeron', 'pnj:marchand'];

function entities (s, range = 'distance=..30') {
  const at = `x=${s.x},y=${s.y},z=${s.z},${range}`;
  return {
    gardiens: GARDIENS.reduce((n, r) => n + count(`@e[${at},${role(r)}]`), 0),
    textes: count(`@e[type=minecraft:text_display,${at},${role('affichage:coeur')}]`) +
      count(`@e[type=minecraft:text_display,${at},${role('affichage:hall')}]`),
    objets: count(`@e[type=minecraft:item_display,${at},${role('affichage:coeur-objet')}]`),
    // pour information : tout ce qui est affiché (tombes GravesX comprises)
    tousTextes: count(`@e[type=minecraft:text_display,${at}]`)
  };
}

/** Nom (minecraft:…) du bloc, lu par le bot. */
function blockName (bot, v) {
  const b = bot.blockAt(v);
  return b ? 'minecraft:' + b.name : null;
}

/** Prend en main l'objet de l'inventaire (false s'il n'y est pas). */
async function hold (bot, name) {
  const it = bot.inventory.items().find((i) => i.name === name);
  if (!it) {
    console.log(`(pas de ${name} dans l'inventaire du bot)`);
    return false;
  }
  await bot.equip(it, 'hand');
  return true;
}

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  const s = sanctuary();
  rcon(`gamemode survival ${NAME}`, `clear ${NAME}`, `tp ${NAME} ${s.x + 0.5} ${s.y + 1} ${s.z - 3.5}`);
  await sleep(6000); // Gardiens et affichages recréés

  if (phase === 'avant') {
    // un joueur connu, absent pendant le Rite IV : sa part est mise de côté (abandonnée par la remise à zéro)
    const absent = createBot('Absent');
    await waitSpawn(absent);
    await sleep(6500);
    absent.quit();
    await sleep(1500);
    rcon('leqg chapitre 4 silencieux');
    await sleep(800);
    rcon('leqg requete rite');
    await sleep(800);
    rcon('leqg requete skip'); // Rite IV accompli : chapitre 5
    await sleep(2000);
    const pending = rcon('leqg diag progression');
    check('avant la remise à zéro : récompenses de Rite mises de côté pour l\'absent', /Récompenses de Rite mises de côté pour \d+ joueurs? : remises à (son|leur) retour/.test(pending),
      (pending.match(/Récompenses de Rite[^\n]*/) || ['(ligne absente)'])[0]);
    rcon('leqg chapitre 5 silencieux');
    await sleep(1000);
    // 12 yeux posés et portail allumé, comme après un vrai remplissage
    const faces = { '-2': 'south', '2': 'north' };
    for (let i = -1; i <= 1; i++) {
      rcon(`setblock ${s.x + i} ${s.y} ${s.z - 2} minecraft:end_portal_frame[eye=true,facing=south]`,
        `setblock ${s.x + i} ${s.y} ${s.z + 2} minecraft:end_portal_frame[eye=true,facing=north]`,
        `setblock ${s.x - 2} ${s.y} ${s.z + i} minecraft:end_portal_frame[eye=true,facing=east]`,
        `setblock ${s.x + 2} ${s.y} ${s.z + i} minecraft:end_portal_frame[eye=true,facing=west]`);
    }
    void faces;
    rcon(`fill ${s.x - 1} ${s.y} ${s.z - 1} ${s.x + 1} ${s.y} ${s.z + 1} minecraft:end_portal`);
    const before = { s: { x: s.x, y: s.y, z: s.z }, seal: seal(s), ent: entities(s) };
    console.log('AVANT', JSON.stringify(before));
    check('chapitre 5 : Sceau ouvert, 12 yeux, portail allumé', before.seal.frames === 12 && before.seal.eyes === 12 && before.seal.portal === 9, JSON.stringify(before.seal));
    fs.writeFileSync(STATE, JSON.stringify(before));

    console.log(rcon('leqg reset confirmer'));
    const refused = (out) => /redémarre d'abord le serveur/.test(out);
    for (const cmd of ['leqg chapitre 2', 'leqg chapitre suivant silencieux', 'leqg requete skip', 'leqg requete reroll',
      'leqg requete rite', 'leqg victoire', 'leqg victoire annuler', 'leqg sanctuaire rebuild', 'leqg sanctuaire sceau ouvrir']) {
      const out = rcon(cmd);
      check(`refusé pendant la remise à zéro : ${cmd}`, refused(out), out.trim().slice(0, 160));
    }
    const infoOut = rcon('leqg requete info');
    check('« leqg requete info » reste lisible', /figé jusqu'au redémarrage/.test(infoOut), infoOut.trim().slice(0, 200));
    check('« leqg requete info » : la partie repart du chapitre I, plus les lignes de l\'ancienne offrande',
      /repartira alors du chapitre I, sans l'offrande en cours/.test(infoOut) && !/\d+\/\d+ \[/.test(infoOut) && !/relances|récompense :/.test(infoOut),
      infoOut.trim().slice(0, 300));
    const diag = rcon('leqg diag progression');
    check('« leqg diag progression » : une ligne claire sur ce qui est abandonné', /Au redémarrage, la partie repart du chapitre I ; l'offrande en cours, les récompenses mises de côté et les compteurs d'offrandes sont abandonnés/.test(diag),
      (diag.match(/[^\n]*remise à zéro[^\n]*/) || ['(ligne absente)'])[0]);
    const misleading = diag.split('\n').filter((l) => /date du chapitre|requete reroll|Offrande \d+\/\d+|Rite du chapitre :|depuis le début|Récompenses de Rite mises de côté|\(s\)/.test(l));
    check('« leqg diag progression » : ni ancienne offrande, ni commande refusée, ni récompenses promises', misleading.length === 0,
      misleading.join(' ⏎ '));
    await sleep(2500); // tâche périodique des affichages
    const hall = displayText('affichage:hall');
    check('Hall : « Une toute nouvelle aventure commence au redémarrage du serveur », plus d\'invitation à offrir',
      hall !== null && /Une toute nouvelle aventure commence\nau redémarrage du serveur/.test(hall) && !/soyez les premiers|Les plus généreux/.test(hall),
      JSON.stringify(hall));
    const during = entities(s);
    console.log('PENDANT', JSON.stringify(during));
    check('affichages toujours là pendant la remise à zéro (2 textes, 1 cœur de la mer)', during.textes === 2 && during.objets === 1, JSON.stringify(during));
    check('Gardiens toujours là pendant la remise à zéro', during.gardiens === before.ent.gardiens, `${before.ent.gardiens} → ${during.gardiens}`);

    // clic droit sur le Cœur, bûches en main : le menu s'ouvre (« Le Cœur sommeille »), rien n'est posé ni pris
    const coeur = new Vec3(s.x, s.y + 2, s.z - 6);
    rcon(`give ${NAME} oak_log 16`);
    await sleep(600);
    await hold(bot, 'oak_log');
    await bot.lookAt(coeur.offset(0.5, 0.5, 0.5));
    await sleep(300);
    const opened = new Promise((res) => bot.once('windowOpen', res));
    await bot.activateBlock(bot.blockAt(coeur)).catch(() => {});
    const w = await Promise.race([opened, sleep(3000).then(() => null)]);
    check('clic sur le Cœur : le menu s\'ouvre encore', !!w);
    if (w) {
      const center = w.slots[22];
      const centerText = center ? JSON.stringify(center.customName || center.displayName || '') : '';
      check('menu : « Le Cœur sommeille », plus d\'offrande de l\'ancienne partie', /Le Cœur sommeille/.test(centerText), centerText);
      bot.inbox.length = 0;
      await bot.clickWindow(40, 0, 0);
      await sleep(900);
      check('dépôt refusé avec un message clair', bot.inbox.some((x) => /remise à zéro/.test(x)), bot.inbox.slice(-3).join(' ⏎ '));
      if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
      await sleep(800);
    }
    const kept = rcon(`clear ${NAME} minecraft:oak_log 0`);
    check('les bûches restent au joueur (aucune posée contre le Cœur)', /Found 16 matching/.test(kept), kept.trim());

    // casser un bloc du Sanctuaire, en poser un : refusé
    const floor = new Vec3(s.x + 1, s.y, s.z - 4);
    const floorBlock = blockName(bot, floor);
    rcon(`give ${NAME} minecraft:diamond_pickaxe 1`, `give ${NAME} minecraft:cobblestone 4`);
    await sleep(600);
    await hold(bot, 'diamond_pickaxe');
    await bot.lookAt(floor.offset(0.5, 0.5, 0.5));
    await bot.dig(bot.blockAt(floor), true).catch((e) => console.log('(dig : ' + e.message + ')'));
    await sleep(1000);
    check(`bloc du Sanctuaire cassé : refusé (${floorBlock})`, isBlock(floor.x, floor.y, floor.z, floorBlock), blockName(bot, floor));
    const above = floor.offset(0, 1, 0);
    await hold(bot, 'cobblestone');
    await bot.placeBlock(bot.blockAt(floor), new Vec3(0, 1, 0)).catch((e) => console.log('(pose : ' + e.message + ')'));
    await sleep(1000);
    check('bloc posé sur le Sanctuaire : refusé', isBlock(above.x, above.y, above.z, 'minecraft:air'), blockName(bot, above));

    // un œil dans le Sceau de l'ancienne partie : refusé, l'œil reste au joueur
    const frame = new Vec3(s.x, s.y, s.z - 2);
    rcon(`setblock ${frame.x} ${frame.y} ${frame.z} minecraft:end_portal_frame[eye=false,facing=south]`, `give ${NAME} minecraft:ender_eye 1`);
    await sleep(800);
    await hold(bot, 'ender_eye');
    await bot.lookAt(frame.offset(0.5, 0.9, 0.5));
    bot.inbox.length = 0;
    await bot.activateBlock(bot.blockAt(frame), new Vec3(0, 1, 0)).catch(() => {});
    await sleep(1200);
    check('œil posé dans le Sceau : refusé', isBlock(frame.x, frame.y, frame.z, 'minecraft:end_portal_frame[eye=false]'));
    check('l\'œil reste au joueur', /Found 1 matching/.test(rcon(`clear ${NAME} minecraft:ender_eye 0`)));
    check('message « le Sceau ne se remplit plus »', bot.inbox.some((x) => /le Sceau ne se remplit plus/.test(x)), bot.inbox.slice(-2).join(' ⏎ '));
  } else {
    const before = JSON.parse(fs.readFileSync(STATE, 'utf8'));
    const after = { s: { x: s.x, y: s.y, z: s.z }, seal: seal(s), ent: entities(s) };
    console.log('APRES', JSON.stringify(after));
    console.log(s.info.trim());
    check('Sanctuaire reconstruit au même endroit', after.s.x === before.s.x && after.s.y === before.s.y && after.s.z === before.s.z,
      `${JSON.stringify(before.s)} → ${JSON.stringify(after.s)}`);
    check('Sceau fermé, plus de cadres ni de portail', after.seal.frames === 0 && after.seal.portal === 0, JSON.stringify(after.seal));
    check('Cœur neuf en place', /Cœur : crying_obsidian/.test(s.info), s.info.trim().slice(-80));
    const ch = rcon('leqg chapitre');
    check('chapitre 1', /I — L'Éveil/.test(ch), ch.trim().slice(0, 120));
    const diag = rcon('leqg diag progression');
    check('nouvelle partie : offrande 1/8, compteurs à zéro, récompenses de l\'ancienne partie abandonnées',
      /Chapitre 1 \(L'Éveil\) — Offrande 1\/8 : 0 %/.test(diag) && /— 0 offrande remplie depuis le début/.test(diag)
        && !/Récompenses de Rite mises de côté|remise à zéro/.test(diag),
      (diag.match(/[^\n]*Chapitre 1[^\n]*/) || ['(ligne absente)'])[0]);
    const hall = displayText('affichage:hall');
    check('Hall de la nouvelle partie : personne n\'a encore rien offert', hall !== null && /Personne n'a encore rien offert/.test(hall),
      JSON.stringify(hall));
    check('affichages sans doublon (1 texte du Cœur + 1 Hall, 1 cœur de la mer)', after.ent.textes === 2 && after.ent.objets === 1, JSON.stringify(after.ent));
    check('Gardiens sans doublon (2 au chapitre 1 : Elya et Sila)', after.ent.gardiens === 2, `${JSON.stringify(before.ent)} → ${JSON.stringify(after.ent)}`);
    // un deuxième Sanctuaire ailleurs ? (affichages de LEQG entre 31 et 300 blocs de l'ancien)
    const far = entities(s, 'distance=31..300');
    check('pas d\'autre affichage du Cœur ailleurs', far.textes === 0 && far.objets === 0, JSON.stringify(far));
  }
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 120000);
