// Sommeil et cycle du jour du module « monde » : un Éveillé se couche au plus tôt (crépuscule, orage en plein jour)
// ou en pleine nuit ; on vérifie l'aube (visite d'Orvin), le tirage de la Nuit de Brume au coucher et le refus du lit.
// Usage : [SERVER_LOG=<dossier>/server.log] node monde-sommeil.js <port> <rcon> <x> <y> <z> <scénario> [pseudo]
//   x y z = case « pied » du lit (le script pose une petite plateforme, le lit tourné vers le nord, et y emmène le bot)
//   scénarios :
//     crepuscule  temps clair, depuis ~12450 : le bot essaie de se coucher toutes les 0,5 s (lits possibles dès ~12542)
//                 et reste couché jusqu'au réveil (nuit sautée) ; si une Nuit de Brume commence à son coucher, le lit
//                 est refusé et l'on attend la tombée de la nuit (pas de second tirage)
//     leve-tot    pareil, mais il se relève 1 s après s'être couché : la nuit n'est pas sautée, on attend 13100
//                 (la tombée de la nuit ne doit pas tirer une seconde fois la Nuit de Brume)
//     orage       orage en plein jour (vers 6000), Orvin appelé au Sanctuaire : le bot se couche dès que l'orage
//                 le permet (Orvin doit repartir au « crépuscule » sauté, puis l'aube tire sa prochaine visite)
//     nuit        témoin : il se couche vers 13600, en pleine nuit
//     sans-lit    personne ne dort, de 22700 à 300 le lendemain : une seule aube (pas de deuxième à minuit)
//     combat      (avec « probabilite: 1.0 » dans evenements.yml) la Nuit de Brume commence au coucher du crépuscule ;
//                 le bot abat 3 monstres (compteur, objectif) puis on avance à l'aube (bilan, Lueurs)
//   Le temps avance avec « time add » (jamais « time set », qui remet le compteur des jours à 0).
//   Avec SERVER_LOG, les lignes de débogage du module monde écrites pendant le scénario sont recopiées à la fin
//   (« leqg debug monde on » est activé par le script).
const fs = require('fs');
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { rcon } = require('./rcon-client');

const [port, rconPort, bx, by, bz] = process.argv.slice(2, 7).map(Number);
const scenario = process.argv[7] || 'crepuscule';
const name = process.argv[8] || 'Dormeur';
const serverLog = process.env.SERVER_LOG;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const t0 = Date.now();
const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(1).padStart(6) + 's', ...a);
const logStart = serverLog && fs.existsSync(serverLog) ? fs.statSync(serverLog).size : 0;

const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
bot.on('messagestr', (m, pos) => { if (pos !== 'game_info') log('CHAT', m); });
// la barre d'action arrive (via ViaBackwards) en paquet « action_bar », que mineflayer n'expose pas
bot.once('login', () => {
  const ChatMessage = require('prismarine-chat')(bot.registry);
  bot._client.on('action_bar', (p) => {
    let text;
    try { text = ChatMessage.fromNotch(p.text).toString(); } catch (e) { text = JSON.stringify(p.text); }
    log('BARRE', text);
  });
});
bot.on('title', (text, type) => log('TITRE', type, String(text)));
bot.on('kicked', (r) => { log('KICK', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => log('ERREUR', e.message));
bot.on('sleep', () => log('COUCHÉ, heure', bot.time.timeOfDay));
bot.on('wake', () => log('RÉVEIL, heure', bot.time.timeOfDay));

let R;
async function cmd (c) {
  const out = (await R.cmd(c)).trim();
  log('RCON', c, '→', out.split('\n').join(' | ').slice(0, 300));
  return out;
}
/** Avance le temps (time add) jusqu'à l'heure voulue de la journée en cours ou de la suivante. */
async function advanceTo (target) {
  const now = bot.time.timeOfDay;
  const delta = ((target - now) % 24000 + 24000) % 24000;
  if (delta > 0) await cmd(`time add ${delta}`);
  await sleep(800);
}
async function tryToSleep (deadlineMs) {
  const bed = bot.blockAt(new Vec3(bx, by, bz));
  log('LIT', bed ? bed.name : 'absent', 'heure', bot.time.timeOfDay);
  const end = Date.now() + deadlineMs;
  while (Date.now() < end) {
    try {
      await bot.sleep(bed);
      return true;
    } catch (e) {
      log('LIT REFUSÉ à', bot.time.timeOfDay, ':', e.message);
      if (/thunderstorm/.test(e.message)) {
        // mineflayer ne voit pas l'orage traduit par ViaVersion : on clique le lit nous-mêmes, le serveur décide
        await bot.activateBlock(bed).catch(() => {});
        await sleep(1000);
        if (bot.isSleeping) return true;
      }
    }
    await sleep(500);
  }
  return false;
}

bot.once('spawn', async () => {
  try {
    R = await rcon(rconPort, 'test');
    await cmd(`op ${name}`);
    await cmd('leqg debug monde on');
    await cmd('difficulty peaceful'); // aucun monstre ne doit empêcher de dormir
    await cmd(`fill ${bx - 2} ${by - 1} ${bz - 3} ${bx + 2} ${by - 1} ${bz + 2} stone`);
    await cmd(`fill ${bx - 2} ${by} ${bz - 3} ${bx + 2} ${by + 3} ${bz + 2} air`);
    await cmd(`setblock ${bx} ${by} ${bz - 1} red_bed[facing=north,part=head]`);
    await cmd(`setblock ${bx} ${by} ${bz} red_bed[facing=north,part=foot]`);
    await cmd(`gamemode survival ${name}`);
    await cmd(`tp ${name} ${bx + 0.5} ${by} ${bz + 1.5} 180 30`);
    await sleep(3000);
    await cmd('leqg marchand info');
    await cmd('leqg evenement info');
    if (scenario === 'orage') {
      await cmd('weather thunder 600');
      await advanceTo(6000);
      // Orvin est là : en sautant la nuit sous l'orage, il doit repartir (crépuscule) avant la nouvelle aube
      await cmd('leqg marchand venir');
      await sleep(6000); // l'orage monte en quelques secondes avant que les lits marchent
      await tryToSleep(8000);
    } else if (scenario === 'nuit') {
      await cmd('weather clear 600');
      await advanceTo(13600);
      await tryToSleep(5000);
    } else if (scenario === 'combat') {
      // (à lancer avec « probabilite: 1.0 » dans evenements.yml) la Nuit de Brume commence au coucher du crépuscule :
      // compteur, objectif, puis bilan et récompense à l'aube
      await cmd('weather clear 600');
      await advanceTo(12450);
      await tryToSleep(4000);
      await cmd('difficulty normal');
      await cmd(`give ${name} diamond_sword`);
      await cmd(`effect give ${name} strength 120 4 true`);
      await cmd(`effect give ${name} resistance 120 4 true`);
      await cmd('leqg info');
      for (let i = 0; i < 3; i++) {
        await cmd(`summon husk ${bx + 0.5} ${by} ${bz + 3.5} {NoAI:1b,PersistenceRequired:1b,Tags:["nuit-combat"]}`);
        await sleep(600);
        const mob = Object.values(bot.entities).find((e) => e.name === 'husk' && e.position.distanceTo(bot.entity.position) < 6);
        for (let k = 0; mob && k < 12 && bot.entities[mob.id]; k++) {
          await bot.lookAt(mob.position.offset(0, 1, 0), true);
          bot.attack(mob);
          await sleep(650);
        }
      }
      await sleep(1500);
      await cmd('leqg evenement info');
      await advanceTo(23050);
      await sleep(6000);
      await cmd('leqg info');
      await cmd('kill @e[tag=nuit-combat]');
    } else if (scenario === 'sans-lit') {
      // personne ne dort : la nuit finit d'elle-même, puis minuit passe ; une seule aube attendue
      await cmd('weather clear 600');
      await advanceTo(22700);
      while (bot.time.timeOfDay > 20000 || bot.time.timeOfDay < 300) await sleep(1000);
    } else {
      await cmd('weather clear 600');
      await advanceTo(12450);
      const slept = await tryToSleep(scenario === 'leve-tot' ? 20000 : 12000);
      if (slept && scenario === 'leve-tot') {
        await sleep(1000);
        bot.wake();
        log('LEVÉ (exprès), heure', bot.time.timeOfDay);
      }
      if (!slept || scenario === 'leve-tot') {
        // la nuit n'est pas sautée (lit refusé ou levé exprès) : la tombée de la nuit ne doit rien tirer de plus
        while (bot.time.timeOfDay < 13150 && bot.time.timeOfDay > 12000) await sleep(500);
        await sleep(6000); // un relevé du cycle (toutes les 5 s) après la tombée de la nuit
      }
    }
    await sleep(9000); // réveil, relevé de l'aube, arrivée d'Orvin
    log('FIN, heure', bot.time.timeOfDay);
    await cmd('leqg marchand info');
    await cmd('leqg evenement info');
    await cmd('leqg debug monde off');
    await cmd('difficulty normal');
    await cmd('weather clear 600');
  } catch (e) {
    log('EXCEPTION', e.stack);
  }
  if (serverLog && fs.existsSync(serverLog)) {
    const fd = fs.openSync(serverLog, 'r');
    const size = fs.statSync(serverLog).size;
    const buf = Buffer.alloc(size - logStart);
    fs.readSync(fd, buf, 0, buf.length, logStart);
    fs.closeSync(fd);
    buf.toString('utf8').split('\n')
      .filter((l) => /Cycle du jour|Aube :|Tombée de la nuit|Coucher de|Nuit de Brume|Orvin|Fin de la Nuit/.test(l))
      .forEach((l) => console.log('  [journal] ' + l.replace(/^\[[^\]]*\] \[[^\]]*\]: /, '')));
  }
  if (R) R.close();
  bot.quit();
  setTimeout(() => process.exit(0), 500);
});
setTimeout(() => { log('DÉLAI DÉPASSÉ'); process.exit(4); }, 180000);
