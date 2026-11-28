// Relevé des blocs autour d'un point (pour vérifier une construction ou un terrain à l'œil, sans client).
// Usage : node releve.js <port> <pseudo> <cx> <floorY> <cz> <sortie.json> [rayon=18]
// Écrit { "top": [[nom, dy]...], "layers": { "<dy>": [[nom...]...] } } : bloc le plus haut de chaque colonne
// et couches dy = -2..6 au-dessus du sol de la plateforme. Le bot doit être (téléporté) près du point.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const fs = require('fs');

const [port, name, cx, fy, cz, out, rad] = process.argv.slice(2);
const C = { x: parseInt(cx), y: parseInt(fy), z: parseInt(cz) };
const R = parseInt(rad || '18');
const bot = mineflayer.createBot({ host: '127.0.0.1', port: parseInt(port), username: name, version: '1.20.4', auth: 'offline' });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

bot.on('kicked', (r) => { console.log('KICKED', JSON.stringify(r)); process.exit(2); });
bot.on('error', (e) => { console.log('ERROR', e.message); process.exit(3); });
bot.once('spawn', async () => {
  await sleep(9000); // laisse le temps d'être téléporté et de recevoir les chunks
  const top = [];
  const layers = {};
  for (let dy = -2; dy <= 6; dy++) layers[dy] = [];
  for (let dz = -R; dz <= R; dz++) {
    const rowTop = [];
    for (let dx = -R; dx <= R; dx++) {
      let found = ['void', -99];
      for (let dy = 30; dy >= -15; dy--) {
        const b = bot.blockAt(new Vec3(C.x + dx, C.y + dy, C.z + dz));
        if (b && b.name !== 'air' && b.name !== 'cave_air') { found = [b.name, dy]; break; }
      }
      rowTop.push(found);
      for (let dy = -2; dy <= 6; dy++) {
        const b = bot.blockAt(new Vec3(C.x + dx, C.y + dy, C.z + dz));
        (layers[dy][dz + R] = layers[dy][dz + R] || []).push(b ? b.name : 'void');
      }
    }
    top.push(rowTop);
  }
  fs.writeFileSync(out, JSON.stringify({ radius: R, top, layers }));
  console.log('OK', out);
  bot.quit();
});
bot.on('end', () => process.exit(0));
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 60000);
