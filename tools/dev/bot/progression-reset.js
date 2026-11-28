// Remise à zéro depuis le chapitre 5 (module progression).
//   node progression-reset.js avant  : chapitre 5, 12 yeux + portail allumé, « leqg reset confirmer »,
//                                      puis vérifie que tout est refusé proprement jusqu'au redémarrage
//   (redémarrer le serveur)
//   node progression-reset.js apres  : un seul Sanctuaire, au même endroit, Sceau fermé, pas de portail,
//                                      chapitre 1, Gardiens et affichages sans doublon
// Variables : PORT, RCON (voir brume-lib.js). Le résultat de « avant » est gardé dans /tmp/… (fichier d'état).
const fs = require('fs');
const path = require('path');
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary, Vec3 } = L;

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

function entities (s) {
  const at = `x=${s.x},y=${s.y},z=${s.z},distance=..30`;
  return {
    mannequins: count(`@e[type=minecraft:mannequin,${at}]`),
    villageois: count(`@e[type=minecraft:villager,${at}]`),
    textes: count(`@e[type=minecraft:text_display,${at}]`),
    objets: count(`@e[type=minecraft:item_display,${at}]`)
  };
}

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  const s = sanctuary();
  rcon(`gamemode survival ${NAME}`, `tp ${NAME} ${s.x + 0.5} ${s.y + 1} ${s.z - 3.5}`);
  await sleep(6000); // Gardiens et affichages recréés

  if (phase === 'avant') {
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
    // le joueur tente un dépôt
    const coeur = new Vec3(s.x, s.y + 2, s.z - 6);
    rcon(`give ${NAME} oak_log 16`);
    await bot.lookAt(coeur.offset(0.5, 0.5, 0.5));
    await sleep(300);
    let opened = new Promise((res) => bot.once('windowOpen', res));
    await bot.activateBlock(bot.blockAt(coeur)).catch(() => {});
    let w = await Promise.race([opened, sleep(3000).then(() => null)]);
    if (!w) {
      // Sanctuaire marqué « non construit » jusqu'au redémarrage : le clic sur le bloc n'ouvre rien, /coeur oui
      console.log('(clic sur le Cœur sans effet pendant la remise à zéro : essai par /coeur)');
      opened = new Promise((res) => bot.once('windowOpen', res));
      bot.chat('/coeur');
      w = await Promise.race([opened, sleep(3000).then(() => null)]);
    }
    if (w) {
      bot.inbox.length = 0;
      await bot.clickWindow(40, 0, 0);
      await sleep(900);
      check('dépôt refusé avec un message clair', bot.inbox.some((x) => /remise à zéro/.test(x)), bot.inbox.slice(-3).join(' ⏎ '));
      if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
      await sleep(800);
      const kept = rcon(`clear ${NAME} minecraft:oak_log 0`);
      check('les bûches restent au joueur', /Found 16 matching/.test(kept), kept.trim());
    } else {
      console.log('(menu du Cœur non ouvert pendant la remise à zéro : Sanctuaire marqué non construit)');
      check('pas de dépôt possible pendant la remise à zéro', true);
    }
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
    check('affichages sans doublon (1 texte du Cœur + 1 Hall, 1 cœur de la mer)', after.ent.textes === 2 && after.ent.objets === 1, JSON.stringify(after.ent));
    check('Gardiens sans doublon (2 au chapitre 1 : Elya et Sila)', after.ent.mannequins + after.ent.villageois <= before.ent.mannequins + before.ent.villageois &&
      after.ent.mannequins + after.ent.villageois >= 2, `${JSON.stringify(before.ent)} → ${JSON.stringify(after.ent)}`);
    // un deuxième Sanctuaire ailleurs ? (cherché dans un rayon de 200 blocs autour de l'ancien : piliers ciselés + magnétite)
    const lodestones = rcon(`execute if entity @e[type=minecraft:text_display,distance=31..300,x=${s.x},y=${s.y},z=${s.z}]`);
    check('pas d\'autre affichage du Cœur ailleurs', !/count: [1-9]/i.test(lodestones), lodestones.trim());
  }
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 120000);
