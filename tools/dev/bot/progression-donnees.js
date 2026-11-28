// Objets qui portent TOUJOURS des données (livre enchanté, potions, flèches à effet, ragoût suspect, livre écrit,
// carte, bannière à motifs, fusée, tête de joueur, corne de chèvre…) : le noyau les juge-t-il « personnels » ?
// Le bot les reçoit, puis clique « Déposer » : avec « leqg debug progression on », la console liste son inventaire
// et marque « (usé/enchanté/renommé) » ce que le Cœur ne prendrait jamais.
// Usage : PORT=25662 RCON=25762 node progression-donnees.js
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary } = L;

const NAME = process.env.BOT || 'BotDonnees';
const ITEMS = [
  'enchanted_book[stored_enchantments={sharpness:3}]',
  'potion[potion_contents={potion:"minecraft:fire_resistance"}]',
  'splash_potion[potion_contents={potion:"minecraft:healing"}]',
  'tipped_arrow[potion_contents={potion:"minecraft:poison"}] 4',
  'suspicious_stew[suspicious_stew_effects=[{id:"minecraft:night_vision",duration:100}]]',
  'written_book[written_book_content={title:"Carnet",author:"Aldric",pages:["Bonjour"]}]',
  'filled_map[map_id=1]',
  'white_banner[banner_patterns=[{pattern:"minecraft:creeper",color:"black"}]]',
  'firework_rocket[fireworks={flight_duration:2}] 3',
  'player_head[profile={name:"Notch"}]',
  'goat_horn[instrument="minecraft:ponder_goat_horn"]',
  'iron_pickaxe[damage=5]'
];

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  const info = rcon('leqg sanctuaire info');
  const m = info.match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  rcon('leqg debug progression on', `clear ${NAME}`, `gamemode survival ${NAME}`,
    `tp ${NAME} ${parseInt(m[1]) + 0.5} ${parseInt(m[2]) + 1} ${parseInt(m[3]) - 3.5}`);
  await sleep(2000);
  for (const it of ITEMS) {
    const out = rcon(`give ${NAME} ${it}`);
    check(`donné : ${it.split('[')[0]}`, /Gave|Donné/i.test(out), out.trim().slice(0, 120));
  }
  await sleep(800);
  const opened = new Promise((res) => bot.once('windowOpen', res));
  bot.chat('/coeur');
  const w = await Promise.race([opened, sleep(3000).then(() => null)]);
  check('menu du Cœur ouvert', !!w);
  if (w) {
    await bot.clickWindow(40, 0, 0);
    await sleep(1000);
  }
  bot.quit();
  await sleep(500);
  console.log('Voir la console : « BotDonnees : rien de pris. Demandé : … — inventaire : … »');
  process.exit(summary() ? 1 : 0);
})();
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 60000);
