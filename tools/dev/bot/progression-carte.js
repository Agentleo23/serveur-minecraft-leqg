// Menu du Cœur → bouton « Carte de la Brume » → double clic sur une frontière (vitre jaune) : 1 Lueur = 1 chunk.
// Usage : PORT=25662 RCON=25762 node progression-carte.js   (il faut au moins 1 Lueur : leqg lueurs donner 1)
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary } = L;

const NAME = process.env.BOT || 'BotCarte';

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  const m = rcon('leqg sanctuaire info').match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  rcon(`gamemode survival ${NAME}`, `tp ${NAME} ${parseInt(m[1]) + 0.5} ${parseInt(m[2]) + 1} ${parseInt(m[3]) - 3.5}`);
  await sleep(2000);
  const chunks = () => parseInt((rcon('leqg info').match(/Chunks libérés :\s*(\d+)/) || [0, -1])[1]);
  const lueurs = () => parseInt((rcon('leqg info').match(/Lueurs :\s*(\d+)/) || [0, -1])[1]);
  let opened = new Promise((res) => bot.once('windowOpen', res));
  bot.chat('/coeur');
  await Promise.race([opened, sleep(3000)]);
  await sleep(400);
  opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.clickWindow(45, 0, 0); // bouton « Carte de la Brume »
  const map = await Promise.race([opened, sleep(3000).then(() => null)]);
  await sleep(500);
  check('la carte s\'ouvre depuis le menu du Cœur', !!map);
  const slot = bot.currentWindow ? bot.currentWindow.slots.findIndex((it, i) => i < 45 && it && it.name === 'yellow_stained_glass_pane') : -1;
  check('une frontière libérable est affichée', slot >= 0, 'case ' + slot);
  const [c0, l0] = [chunks(), lueurs()];
  bot.inbox.length = 0;
  await bot.clickWindow(slot, 0, 0);
  await sleep(400);
  await bot.clickWindow(slot, 0, 0);
  await sleep(1500);
  const [c1, l1] = [chunks(), lueurs()];
  check('1 Lueur dépensée, 1 chunk libéré', c1 === c0 + 1 && l1 === l0 - 1, `chunks ${c0} → ${c1}, Lueurs ${l0} → ${l1} ; ${bot.inbox.slice(-2).join(' ⏎ ')}`);
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 60000);
