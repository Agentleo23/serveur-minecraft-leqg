// Scénarios du test de ROBUSTESSE (persistance, crash, charge) sur le plugin intégré.
// Usage :
//   node robustesse-jeu.js <port> <rcon> jouer            3 bots : dépôts au Cœur, chunk libéré (/lueur), mute,
//                                                       radios allumées, HUD masqué, quête passée, coffre posé…
//   node robustesse-jeu.js <port> <rcon> charge <minutes> 6 bots pendant N minutes près de la frontière et du
//                                                       Sanctuaire (marche, poussée de la Brume, chat, une radio)
// Le résumé (état attendu) est écrit en JSON sur la dernière ligne (« ETAT {...} »).
process.env.PORT = process.argv[2] || '25656';
process.env.RCON = process.argv[3] || '25756';
const { rcon, createBot, waitSpawn, sleep, Vec3 } = require('./brume-lib');

const mode = process.argv[4] || 'jouer';

function sanctuaire () {
  const out = rcon('leqg info');
  const m = out.match(/Sanctuaire : (\S+) (-?\d+) (-?\d+) (-?\d+)/);
  if (!m) throw new Error('Sanctuaire introuvable : ' + out);
  return { x: parseInt(m[2]), y: parseInt(m[3]), z: parseInt(m[4]) };
}

async function connect (names) {
  const bots = [];
  for (const n of names) {
    const b = createBot(n);
    await waitSpawn(b, 45000);
    bots.push(b);
    await sleep(800);
  }
  return bots;
}

const ITEMS = ['oak_log 64', 'oak_planks 64', 'cobblestone 64', 'stone 32', 'white_wool 16', 'leather 8', 'bread 16',
  'beef 16', 'cod 6', 'oak_sapling 8', 'dandelion 12', 'torch 32', 'coal 16', 'feather 8', 'string 8', 'bone 8',
  'egg 8', 'flint 6', 'sugar_cane 12', 'glass 16', 'chest 4', 'furnace 3', 'white_bed 1', 'white_bed 1', 'hay_block 3',
  'campfire 2', 'ladder 16'];

async function deposit (bot, coeur) {
  const block = bot.blockAt(coeur);
  if (!block) return 'bloc du Cœur non chargé';
  await bot.lookAt(coeur.offset(0.5, 0.5, 0.5));
  await sleep(300);
  const opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.activateBlock(block).catch(() => {});
  const w = await Promise.race([opened, sleep(4000).then(() => null)]);
  if (!w) return 'menu non ouvert';
  await sleep(400);
  await bot.clickWindow(40, 0, 0).catch(() => {});
  await sleep(800);
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  return 'ok';
}

async function jouer () {
  const s = sanctuaire();
  const coeur = new Vec3(s.x, s.y + 2, s.z - 6);
  const bots = await connect(['Rob1', 'Rob2', 'Rob3']);
  rcon('op Rob1');
  const etat = {};
  for (const b of bots) {
    rcon(`clear ${b.username}`);
    for (const it of ITEMS) rcon(`give ${b.username} ${it}`);
    rcon(`tp ${b.username} ${s.x + 0.5} ${s.y + 1} ${s.z - 3.5} 180 0`);
  }
  await sleep(1500);
  for (const b of bots) console.log('DEPOT', b.username, await deposit(b, coeur));
  await sleep(500);
  console.log(rcon('leqg diag progression').split('\n').filter((l) => /Chapitre|Offrande/.test(l)).join('\n'));

  // chunk libéré par un joueur : 2 Lueurs, /lueur vers le nord depuis le bord de la zone de départ
  rcon('leqg lueurs donner 2');
  rcon(`tp Rob1 ${s.x + 0.5} ${s.y + 1} ${Math.floor(s.z / 16) * 16 - 16 - 14} 180 0`);
  await sleep(1500);
  bots[0].chat('/lueur');
  await sleep(800);
  bots[0].chat('/lueur confirmer');
  await sleep(1000);
  console.log('LUEUR', bots[0].inbox.slice(-4).join(' | '));

  // mute (chat + vocal), radios, HUD
  rcon('mute Rob3 45 test de robustesse');
  bots[0].chat('/radio donner Rob2');
  bots[0].chat('/radio donner Rob3');
  await sleep(800);
  for (const b of [bots[1], bots[2]]) {
    const radio = b.inventory.items().find((i) => i.name === 'echo_shard');
    if (radio) {
      await b.equip(radio, 'hand');
      await sleep(300);
      b.chat('/radio on');
      await sleep(300);
      b.chat('/radio freq 7');
    }
  }
  bots[1].chat('/hud');
  await sleep(500);

  // monde : quête passée, coffre de Brume posé, Orvin, nuit
  rcon('leqg quete eclaireuse passer');
  rcon(`tp Rob1 ${s.x + 0.5} ${s.y + 1} ${s.z + 3.5}`);
  await sleep(800);
  bots[0].chat('/leqg coffre ici');
  await sleep(800);
  rcon('leqg marchand venir');
  await sleep(1500);
  etat.info = rcon('leqg info');
  etat.quetes = rcon('leqg quete eclaireuse info');
  etat.radio = rcon('leqg voix info');
  console.log(etat.info);
  console.log(etat.quetes);
  console.log(etat.radio.split('\n').slice(0, 12).join('\n'));
  rcon('leqg save');
  await sleep(1500);
  for (const b of bots) b.quit();
  await sleep(1000);
  console.log('ETAT ' + JSON.stringify({ lueurs: (etat.info.match(/Lueurs : (\d+)/) || [])[1] }));
}

async function charge (minutes) {
  const s = sanctuaire();
  const names = ['Charge1', 'Charge2', 'Charge3', 'Charge4', 'Charge5', 'Charge6'];
  const bots = await connect(names);
  // zone de départ = 3×3 chunks : la frontière est à ~24 blocs du centre du chunk du Sanctuaire
  const cx = Math.floor(s.x / 16) * 16 + 8;
  const cz = Math.floor(s.z / 16) * 16 + 8;
  const spots = [
    [s.x + 0.5, s.z + 3.5], [s.x - 3.5, s.z - 2.5], // Sanctuaire
    [cx + 20, cz], [cx - 20, cz], [cx, cz + 20], [cx, cz - 20] // près de la frontière
  ];
  bots.forEach((b, i) => rcon(`execute in minecraft:overworld positioned ${spots[i][0]} 0 ${spots[i][1]} positioned over motion_blocking_no_leaves run tp ${b.username} ~ ~ ~`));
  await sleep(1500);
  // une radio allumée en main (canal 3) + un récepteur
  rcon('op Charge1');
  bots[0].chat('/radio donner Charge1');
  bots[0].chat('/radio donner Charge3');
  await sleep(800);
  for (const b of [bots[0], bots[2]]) {
    const radio = b.inventory.items().find((i) => i.name === 'echo_shard');
    if (radio) { await b.equip(radio, 'hand'); await sleep(300); b.chat('/radio on'); b.chat('/radio freq 3'); }
  }
  const end = Date.now() + minutes * 60000;
  let t = 0;
  const phrases = ['On va où ?', 'Il me faut du bois', 'La Brume est épaisse par ici', 'Qui a du pain ?', 'gg', '!Coucou tout le monde'];
  while (Date.now() < end) {
    t++;
    bots.forEach((b, i) => {
      if (!b.entity) return;
      // marche vers un point qui oscille : les bots de frontière entrent régulièrement dans la Brume (poussée)
      const ang = (t / 8 + i) % (2 * Math.PI);
      const base = spots[i];
      const r = i < 2 ? 6 : 10;
      const target = new Vec3(base[0] + Math.cos(ang) * r + (i >= 2 ? (i % 2 ? 6 : -6) : 0), b.entity.position.y, base[1] + Math.sin(ang) * r);
      b.lookAt(target, true).catch(() => {});
      b.setControlState('forward', true);
      b.setControlState('sprint', t % 5 === 0);
      b.setControlState('jump', t % 7 === i);
      if (t % (20 + i * 3) === 0) b.chat(phrases[(t + i) % phrases.length]);
    });
    await sleep(1000);
    if (t % 60 === 0) {
      const d = rcon('leqg diag serveur').split('\n').filter((l) => /TPS|Mémoire/.test(l)).join(' | ');
      console.log(`[${Math.round(t / 60)} min] ${d}`);
    }
  }
  for (const b of bots) b.quit();
  await sleep(1000);
}

/** Un bot reste au Sanctuaire (chunks chargés : PNJ, affichages) et affiche tout ce qu'il reçoit. */
async function rester (seconds, deposer) {
  const s = sanctuaire();
  const [b] = await connect(['Rob1']);
  b.on('messagestr', (m) => console.log('MSG', m));
  rcon(`tp Rob1 ${s.x + 0.5} ${s.y + 1} ${s.z - 3.5} 180 0`);
  await sleep(1500);
  if (deposer) {
    for (const it of ITEMS) rcon(`give Rob1 ${it}`);
    await sleep(500);
    console.log('DEPOT', await deposit(b, new Vec3(s.x, s.y + 2, s.z - 6)));
  }
  await sleep(seconds * 1000);
  b.quit();
  await sleep(500);
}

/**
 * Objets « personnels » : un objet renommé ou enchanté (ou un outil usé) n'est jamais pris par « Déposer ».
 * Donne 3 objets renommés + 3 enchantés + 2 neufs de la 1re ligne de l'offrande, dépose, et vérifie.
 */
async function perso () {
  const s = sanctuaire();
  const TAGS = { logs: 'oak_log', planks: 'oak_planks', stone_tool_materials: 'cobblestone', wool: 'white_wool',
    meat: 'beef', fishes: 'cod', saplings: 'oak_sapling', small_flowers: 'dandelion', coals: 'coal', eggs: 'egg',
    beds: 'white_bed' };
  const info = rcon('leqg requete info');
  const specs = [...info.matchAll(/(\d+)\/(\d+) \[([^\]|]+)/g)].map((m) => ({ dep: parseInt(m[1]), req: parseInt(m[2]), spec: m[3] }));
  const line = specs.find((l) => l.req - l.dep >= 3);
  if (!line) { console.log('PAS DE LIGNE UTILISABLE', info); return; }
  const id = line.spec.startsWith('#') ? TAGS[line.spec.slice(1)] : line.spec.startsWith('@') ? 'bread' : line.spec.toLowerCase();
  console.log('LIGNE', JSON.stringify(line), '→', id);
  const [b] = await connect(['Rob1']);
  rcon('clear Rob1');
  console.log(rcon(`give Rob1 ${id}[custom_name="Mon trésor"] 3`).trim().split('\n').pop());
  console.log(rcon(`give Rob1 ${id}[enchantments={"minecraft:unbreaking":1}] 3`).trim().split('\n').pop());
  rcon(`give Rob1 ${id} 2`);
  rcon(`tp Rob1 ${s.x + 0.5} ${s.y + 1} ${s.z - 3.5} 180 0`);
  await sleep(1500);
  console.log('DEPOT', await deposit(b, new Vec3(s.x, s.y + 2, s.z - 6)));
  await sleep(500);
  const after = [...rcon('leqg requete info').matchAll(/(\d+)\/(\d+) \[([^\]|]+)/g)].find((m) => m[3] === line.spec);
  const left = rcon(`clear Rob1 ${id} 0`).trim().split('\n').pop();
  console.log(`DEPOSE ${line.dep} → ${after ? after[1] : '?'} (attendu ${line.dep + 2}) ; reste dans l'inventaire : ${left} (attendu 6)`);
  console.log('MSG', b.inbox.filter((m) => /Cœur/.test(m)).slice(-2).join(' | '));
  b.quit();
  await sleep(500);
}

(async () => {
  try {
    if (mode === 'jouer') await jouer();
    else if (mode === 'perso') await perso();
    else if (mode === 'charge') await charge(parseFloat(process.argv[5] || '10'));
    else if (mode === 'rester') await rester(parseFloat(process.argv[5] || '60'), process.argv[6] === 'deposer');
    else console.log('mode inconnu');
  } catch (e) {
    console.log('ERREUR', e.stack || e.message);
  }
  process.exit(0);
})();
