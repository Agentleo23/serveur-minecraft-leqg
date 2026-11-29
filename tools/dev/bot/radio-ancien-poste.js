// Mise à jour 2.0.1 → 2.1.0 : un talkie-walkie fabriqué avant la 2.1.0 (sans modèle 3D) prend son modèle 3D.
// Usage : node radio-ancien-poste.js <port> <rcon> donner   (sur le serveur en 2.0.1 : le bot reçoit un poste)
//         node radio-ancien-poste.js <port> <rcon> verifier (sur le serveur passé en 2.1.0 : son poste est à jour)
// Vérifié (avec RCON « data get entity ») : avant, pas de custom_model_data ; après la connexion en 2.1.0,
// custom_model_data « leqg:talkie », puis « leqg:talkie_allume » une fois allumé, et le nom « (allumé) ».
const mineflayer = require('mineflayer');
const { rcon } = require('./rcon-client');

const port = parseInt(process.argv[2]);
const rconPort = parseInt(process.argv[3]);
const mode = process.argv[4];
const NAME = 'AncienPoste';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
function record(ok, name, detail) {
  results.push(ok);
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' — ' + detail : ''}`);
}

async function main() {
  const r = await rcon(rconPort, 'test');
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: NAME, version: '1.20.4', auth: 'offline' });
  await new Promise((res) => bot.once('spawn', res));
  await sleep(2500);
  // un chemin précis : la réponse complète de « data get » est coupée (« ... ») au-delà d'une certaine taille
  const comp = async (c) => (await r.cmd(`data get entity ${NAME} Inventory[{Slot:0b}].components."minecraft:${c}"`)).trim();
  if (mode === 'donner') {
    await r.cmd(`clear ${NAME}`);
    console.log(await r.cmd(`radio donner ${NAME} 7`));
    await sleep(800);
    const id = (await r.cmd(`data get entity ${NAME} Inventory[{Slot:0b}].id`)).trim();
    const model = await comp('custom_model_data');
    console.log('  ' + id + '\n  ' + model);
    record(/echo_shard/.test(id) && /Found no elements/.test(model), 'poste de la 2.0.1 : éclat d\'écho sans custom_model_data');
  } else {
    const model = await comp('custom_model_data');
    const data = await comp('custom_data".PublicBukkitValues."leqg:radio_frequence');
    console.log('  ' + model + '\n  ' + data);
    record(/strings: \["leqg:talkie"\]/.test(model), 'à la connexion en 2.1.0 : modèle 3D « leqg:talkie » ajouté');
    record(/: 7$/.test(data), 'le poste garde son canal (7)');
    bot.chat('/radio on');
    await sleep(1000);
    const on = await comp('custom_model_data');
    let name = '';
    for (let i = 0; i < 8; i++) name += ' ' + (await comp(`item_name".extra[${i}]."text`)).replace(/^.*entity data: /, '');
    const glint = await comp('enchantment_glint_override');
    console.log('  ' + on + '\n  ' + name + '\n  ' + glint);
    record(/strings: \["leqg:talkie_allume"\]/.test(on), 'allumé : modèle « leqg:talkie_allume »');
    record(/\(allumé\)/.test(name), 'nom « (allumé) »');
    record(/: 1b$/.test(glint), 'sans le pack (bot) : lueur gardée quand il est allumé');
    bot.chat('/radio off');
    await sleep(800);
  }
  bot.quit();
  await sleep(1000);
  r.close();
  const failed = results.filter((x) => !x).length;
  console.log(`RÉSULTAT : ${results.length - failed}/${results.length} réussis`);
  process.exit(failed ? 1 : 0);
}
main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 60000);
