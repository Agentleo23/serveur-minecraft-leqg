// Bot de test (mineflayer). Usage : node smoke.js <port> [pseudo]
// IMPORTANT : utiliser le protocole 1.20.4 (traduit par ViaVersion/ViaBackwards sur le serveur de test) :
// les protocoles 1.21.x / 26.1 de mineflayer se font expulser ("invalid_player_movement") via ViaBackwards.
const mineflayer = require('mineflayer');
const port = parseInt(process.argv[2] || '25565');
const name = process.argv[3] || 'BotTest';
const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: process.env.MCV || '1.20.4', auth: 'offline' });
bot.on('spawn', () => {
  console.log('SPAWN', bot.entity.position);
  bot.chat('bonjour');
  setTimeout(() => { bot.setControlState('forward', true); }, 1000);
  setTimeout(() => { console.log('POS', bot.entity.position); bot.quit(); }, 5000);
});
bot.on('messagestr', (m) => console.log('MSG', m));
bot.on('kicked', (r) => { console.log('KICKED', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => { console.log('ERROR', e.message); process.exit(3); });
bot.on('end', () => { console.log('END'); process.exit(0); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 60000);
