// Après un redémarrage du serveur : le talkie-walkie garde-t-il son état (PDC) ? Usage : node voice-persist.js <port>
// Se connecte en BotRadio, tape /radio info et affiche les réponses.
const mineflayer = require('mineflayer');
const port = parseInt(process.argv[2] || '25615');
const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: 'BotRadio', version: '1.20.4', auth: 'offline' });
const lines = [];
bot.on('messagestr', (m) => { lines.push(m); console.log('MSG', m); });
bot.once('spawn', () => {
  setTimeout(() => bot.chat('/radio info'), 1500);
  setTimeout(() => {
    const ok = lines.some((l) => /Canal 42 \(La Grande Question\) — ● allumé/.test(l));
    console.log(ok ? 'PASS état du talkie-walkie conservé après redémarrage' : 'FAIL état perdu');
    bot.quit();
    process.exit(ok ? 0 : 1);
  }, 4000);
});
bot.on('error', (e) => { console.log('ERROR', e.message); process.exit(3); });
setTimeout(() => process.exit(4), 30000);
