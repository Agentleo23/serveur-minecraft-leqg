// Test de déploiement (ops) : un bot rejoint le serveur lancé par l'image Docker itzg
// (server/docker-compose.yml + surcharge de test) et vérifie ce que le « server pack » apporte.
//
// Usage : node ops-docker-test.js <port-jeu> <port-rcon> <mot-de-passe-rcon> [pseudo] [--sans-liste-blanche]
//   --sans-liste-blanche : saute l'étape 1 (serveur de test du banc, liste blanche coupée), par exemple
//   après « tools/dev/start-test-server.sh <dossier> <port> <rcon> <jar> --fresh --prod ».
// Prérequis côté serveur (test seulement) : ONLINE_MODE=FALSE + ViaVersion/ViaBackwards
// (protocole 1.20.4, cf. docs/dev/TESTING.md).
//
// Étapes : 1) refus par la liste blanche  2) /whitelist add via RCON puis connexion
//          3) message Simple Voice Chat traduit (bot sans le mod)  4) le bot va sur un sol libre à plus de 32 blocs
//          du point d'apparition du monde (« Spawn : » de leqg info, loin de toute tombe), puis meurt tué par un squelette
//          (« damage … by ») → tombe GravesX avec messages en français (client en fr_fr), sans « Tu as péri » ni nom
//          de monstre en anglais (« Skeleton ») ; le bot réapparaît lui-même 6 s plus tard (comme un vrai joueur), au
//          spawn, et a aussitôt dans son inventaire la boussole de sa tombe (GravesX la retire dès qu'on change de
//          bloc à moins de 15 blocs de la tombe : d'où la mort loin du spawn, la réapparition se faisant jusqu'à une
//          dizaine de blocs du point d'apparition)  5) menu /graves en français
//          6) hologramme de la tombe, lu par le bot ET par RCON (« Tombe : <pseudo> », « Ne disparaît jamais »,
//          plus de « Cause : … » ni de « ✘ »)
//          7) le bot ouvre sa tombe (titre « Tombe : <pseudo> », avis de décès signé comme dans aa-leqg.yml du pack, sans
//          cause ni
//          lignes « Objets » / « Expérience », qui disaient toujours 0) puis la récupère (accroupi + clic droit) :
//          « Tombe récupérée (…) : X …, Y …, Z … », objets rendus.
// Aucun texte ne doit contenir « (e) », « (s) », « (x) » ni des coordonnées « 12.5x » à l'ancienne.
// Le nom du monde de la boussole et la signature de l'avis de décès sont lus dans les réglages GravesX du pack
// (server/pack/plugins/GravesX/config : language/fr-FR.yml, « world: … », et aa-leqg.yml, « author: … »).
const fs = require('fs');
const path = require('path');
const mineflayer = require('mineflayer');
const net = require('net');
const { Vec3 } = require('vec3');

const ARGS = process.argv.slice(2).filter((a) => !a.startsWith('--'));
const SANS_LISTE_BLANCHE = process.argv.includes('--sans-liste-blanche');
const PORT = parseInt(ARGS[0] || '25565');
const RCON_PORT = parseInt(ARGS[1] || '25575');
const RCON_PASS = ARGS[2] || 'test';
const NAME = ARGS[3] || 'Survivant';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
// Accords à l'ancienne (« tombé(e) », « objet(s) », « niveau(x) ») ou coordonnées « 12.5x, 70.5y ».
const BAD = /\((e|s|x)\)|\d\.5[xyz]\b/;
// Nom que le serveur donne au monstre tueur (en anglais : GravesX ne sait pas le traduire).
const MOB = 'Skeleton';
const GRAVES_CFG = path.join(__dirname, '..', '..', '..', 'server', 'pack', 'plugins', 'GravesX', 'config');
const readCfg = (rel) => { try { return fs.readFileSync(path.join(GRAVES_CFG, rel), 'utf8'); } catch (e) { return ''; } };
const esc = (t) => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
// nom affiché du monde principal (« world: Le Monde » dans language/fr-FR.yml), sinon n'importe quel nom
const WORLD_NAME = ((/^\s*-\s*"world:\s*([^"]+)"/m.exec(readCfg('language/fr-FR.yml')) || [])[1] || '').trim();
// signature de l'avis de décès (« author: "…" » dans aa-leqg.yml)
const OBIT_AUTHOR = ((/^\s*author:\s*"([^"]+)"/m.exec(readCfg('aa-leqg.yml')) || [])[1] || '').trim();
const results = [];
const check = (ok, label, detail = '') => {
  results.push({ ok, label });
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${label}${detail ? ' — ' + detail : ''}`);
};

// Client RCON minimal (protocole Source).
function rcon(cmds) {
  return new Promise((resolve, reject) => {
    const sock = net.connect(RCON_PORT, '127.0.0.1');
    let buf = Buffer.alloc(0);
    const out = [];
    let id = 1;
    const send = (type, body) => {
      const b = Buffer.from(body, 'utf8');
      const p = Buffer.alloc(14 + b.length);
      p.writeInt32LE(10 + b.length, 0); p.writeInt32LE(id++, 4); p.writeInt32LE(type, 8);
      b.copy(p, 12); p.writeUInt16LE(0, 12 + b.length);
      sock.write(p);
    };
    let pending = [...cmds];
    let authed = false;
    sock.on('connect', () => send(3, RCON_PASS));
    sock.on('data', (d) => {
      buf = Buffer.concat([buf, d]);
      while (buf.length >= 4) {
        const len = buf.readInt32LE(0);
        if (buf.length < len + 4) break;
        const reqId = buf.readInt32LE(4);
        const body = buf.slice(12, 4 + len - 2).toString('utf8');
        buf = buf.slice(4 + len);
        if (!authed) {
          // identifiant -1 = mot de passe refusé (le serveur répondrait ensuite par des réponses vides)
          if (reqId === -1) { sock.destroy(); reject(new Error('mot de passe RCON refusé')); return; }
          authed = true;
        } else { out.push(body.replace(/§./g, '')); }
        if (pending.length) send(2, pending.shift()); else { sock.end(); resolve(out); }
      }
    });
    sock.on('error', reject);
    setTimeout(() => reject(new Error('RCON timeout')), 15000);
  });
}

function connect() {
  // respawn: false : le bot réapparaît lui-même, un instant après sa mort, comme un vrai joueur (voir l'étape 4)
  return mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: NAME, version: '1.20.4', auth: 'offline',
    respawn: false });
}

// Texte d'un objet (nom + lore) tel que lu par mineflayer.
function itemText(item) {
  if (!item) return '';
  const parts = [item.customName || item.displayName || item.name];
  try { if (item.customLore) parts.push(...item.customLore); } catch (e) { /* ignore */ }
  return parts.map((p) => (typeof p === 'string' ? p : JSON.stringify(p))).join(' | ');
}

// Texte d'un composant de chat (métadonnée d'entité lue par mineflayer).
function flat(v) {
  if (v == null) return '';
  if (typeof v === 'string') return v;
  if (Array.isArray(v)) return v.map(flat).join('');
  if (typeof v === 'object') {
    if ('value' in v && 'type' in v) return flat(v.value);
    return Object.entries(v).filter(([k]) => k === 'text' || k === 'extra' || k === '').map(([, x]) => flat(x)).join('');
  }
  return '';
}

// Texte de l'hologramme le plus proche de `pos` (affichage de texte à moins de 3 blocs), lu par RCON morceau par
// morceau : la réponse de « data get » est tronquée par le serveur au-delà d'une certaine longueur.
async function hologramRcon(pos) {
  const sel = `execute positioned ${pos.x + 0.5} ${pos.y + 0.5} ${pos.z + 0.5} as @e[type=minecraft:text_display,distance=..3,sort=nearest,limit=1] run data get entity @s`;
  const parts = [];
  for (let i = 0; i < 12; i++) {
    const [r] = await rcon([`${sel} text.extra[${i}].text`]);
    const q = /entity data: "(.*)"\s*$/.exec(r || '');
    if (!q) break;
    parts.push(q[1].replace(/\\n/g, '\n'));
  }
  return parts.join('');
}

// Bloc « passable » (le bot peut s'y tenir debout) pour la recherche de sol libre.
const PASSABLE = (b) => b && b.boundingBox === 'empty' && !/water|lava|fire|powder_snow|cobweb|head|skull/.test(b.name);
const GROUND = (b) => b && b.boundingBox === 'block' && !/leaves|water|lava|head|skull|ice|glass|slab|stairs|snow|fence|wall|magma|cactus/.test(b.name);

/** Hauteur des pieds sur le sol de la colonne (x, z) vue par le bot (de y0+20 à y0-20), ou null. */
function feetY(bot, x, z, y0) {
  for (let y = y0 + 20; y > y0 - 20; y--) {
    const b = bot.blockAt(new Vec3(x, y, z));
    if (!b) return null; // chunk pas chargé chez le bot
    if (PASSABLE(b)) continue;
    if (!GROUND(b)) return null;
    return PASSABLE(bot.blockAt(new Vec3(x, y + 1, z))) && PASSABLE(bot.blockAt(new Vec3(x, y + 2, z))) ? y + 1 : null;
  }
  return null;
}

/**
 * Un sol libre où mourir : à au moins `minDist` blocs du point d'apparition du monde (« Spawn : » de leqg info ; la
 * réapparition se fait autour de lui), sur un vrai sol avec la place de se tenir debout, la même hauteur sur la colonne
 * voisine (x+1, où le bot reviendra), et aucune tête de tombe à moins de 4 blocs (une mort sur une tombe envoie la
 * nouvelle ailleurs).
 */
async function freeGround(bot, minDist) {
  const info = (await rcon(['leqg info'])).join('\n');
  const m = /Spawn : \S+ (-?\d+) (-?\d+) (-?\d+)/.exec(info);
  if (!m) return { error: 'leqg info illisible (pas de ligne « Spawn : … ») : ' + info.slice(0, 200) };
  const [sx, sy, sz] = m.slice(1).map(Number);
  // depuis le spawn, le bot voit les chunks voisins (distance de vue de 8 chunks en production)
  await rcon([`tp ${NAME} ${sx + 0.5} ${sy} ${sz + 0.5}`]);
  await sleep(3000);
  for (let d = minDist; d <= minDist + 24; d += 2) {
    for (let a = 0; a < 24; a++) {
      const x = Math.round(sx + d * Math.cos(a * Math.PI / 12));
      const z = Math.round(sz + d * Math.sin(a * Math.PI / 12));
      const y = feetY(bot, x, z, sy);
      if (y == null || feetY(bot, x + 1, z, sy) !== y) continue;
      const heads = bot.findBlocks({ point: new Vec3(x, y, z), maxDistance: 4, count: 1,
        matching: (b) => b && /player_head|player_wall_head/.test(b.name) });
      if (heads.length) continue;
      return { x, y, z, d: Math.round(Math.hypot(x - sx, z - sz)), spawn: { x: sx, y: sy, z: sz } };
    }
  }
  return { error: `aucun sol libre à plus de ${minDist} blocs du spawn ${sx} ${sy} ${sz}` };
}

async function main() {
  // 1) Liste blanche : sans inscription, refus.
  if (!SANS_LISTE_BLANCHE) {
    await rcon(['whitelist remove ' + NAME]).catch(() => {});
    const refused = await new Promise((resolve) => {
      const b = connect();
      b.on('kicked', (r) => resolve(String(typeof r === 'string' ? r : JSON.stringify(r))));
      b.on('spawn', () => { b.quit(); resolve(null); });
      b.on('error', (e) => resolve('error: ' + e.message));
      setTimeout(() => resolve('timeout'), 20000);
    });
    check(refused && /white|liste/i.test(refused), 'joueur non inscrit refusé par la liste blanche', refused || 'connecté !');
    // bukkit.yml (connection-throttle: 4000) refuse une nouvelle connexion de la même adresse moins de 4 s
    // après la précédente (« Connection throttled! ») : on attend un peu plus.
    await sleep(4500);
  }

  // 2) Inscription via RCON puis connexion.
  const wl = await rcon(['whitelist add ' + NAME, 'whitelist list']);
  console.log('RCON :', wl.join(' / '));
  const bot = connect();
  const messages = [];
  bot.on('messagestr', (m) => { messages.push(m); console.log('MSG', m); });
  bot.on('kicked', (r) => console.log('KICKED', JSON.stringify(r)));
  bot.on('error', (e) => console.log('ERROR', e.message));
  await new Promise((resolve, reject) => { bot.once('spawn', resolve); setTimeout(() => reject(new Error('pas de spawn')), 30000); });
  check(true, 'connexion après /whitelist add');
  bot.setSettings({ locale: 'fr_fr' });   // GravesX choisit la langue d'après le client
  await sleep(2500);

  // 3) Simple Voice Chat : commande réservée aux joueurs qui ont le mod → message traduit.
  const before = messages.length;
  bot.chat('/voicechat join test');
  await sleep(2500);
  const svc = messages.slice(before).join(' || ');
  check(/Il te faut le mod/.test(svc), 'Simple Voice Chat parle français (translations.properties du pack)', svc || '(aucun message)');

  // 4) Mort avec des objets et de l'expérience, tué par un squelette → tombe GravesX + message en français.
  //    (GravesX nomme alors le tueur « Skeleton » : aucun de nos textes ne doit l'afficher.)
  //    Sur un sol libre à plus de 32 blocs du spawn, loin des tombes déjà là : mourir sur le bloc d'une tombe envoie
  //    la nouvelle ailleurs, et la réapparition (jusqu'à une dizaine de blocs du spawn) doit se faire à plus de 15 blocs
  //    de la tombe (boussole).
  const spot = await freeGround(bot, 32);
  if (spot.error) {
    check(false, 'sol libre pour mourir (à plus de 32 blocs du spawn, loin des tombes)', spot.error);
  } else {
    console.log(`SOL ${spot.x} ${spot.y} ${spot.z} (à ${spot.d} blocs du spawn ${spot.spawn.x} ${spot.spawn.y} ${spot.spawn.z})`);
    await rcon([`tp ${NAME} ${spot.x + 0.5} ${spot.y} ${spot.z + 0.5}`]);
    await sleep(2000);
  }
  await rcon(['clear ' + NAME, 'give ' + NAME + ' minecraft:oak_log 16', 'give ' + NAME + ' minecraft:bread 5',
    'xp set ' + NAME + ' 5 levels', 'kill @e[type=minecraft:skeleton,tag=leqg_test_tueur]',
    `execute at ${NAME} run summon minecraft:skeleton ~2 ~ ~ {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:["leqg_test_tueur"]}`]);
  await sleep(1500);
  const before2 = messages.length;
  const dmg = await rcon([`damage ${NAME} 100 minecraft:mob_attack by @e[type=minecraft:skeleton,tag=leqg_test_tueur,limit=1]`]);
  await sleep(6000);
  await rcon(['kill @e[type=minecraft:skeleton,tag=leqg_test_tueur]']);
  // Réapparition après l'écran de mort, comme un vrai joueur : GravesX ne donne la boussole qu'à une réapparition
  // qui suit la pose de la tombe (la réapparition immédiate de mineflayer la manquait parfois).
  const respawned = new Promise((resolve) => { bot.once('respawn', resolve); bot.once('spawn', resolve); });
  bot.respawn();
  await Promise.race([respawned, sleep(5000)]);
  await sleep(1000);
  const after = messages.slice(before2).join(' || ');
  // les lignes de GravesX commencent par son préfixe « ☠ » (le message de mort de Minecraft, lui, est traduit par
  // le jeu de chaque joueur : mineflayer l'écrit en anglais, on ne le regarde pas)
  const gravesLines = messages.slice(before2).filter((m) => m.startsWith('☠'));
  console.log('MORT', dmg.join(' / '), '→', after || '(aucun message)');
  check(/t'attend dans ta tombe : X -?\d/.test(after), 'GravesX annonce la tombe en français (fr-FR.yml du pack)', after || '(aucun message)');
  check(!BAD.test(after), 'message de la tombe sans « (e) / (s) » ni coordonnées « 12.5x »', after);
  check(gravesLines.length > 0 && !gravesLines.some((m) => m.includes(MOB) || /cause/i.test(m) || /Tu as péri/.test(m)),
    `messages de GravesX sans « Tu as péri », sans cause ni « ${MOB} »`, gravesLines.join(' || ') || '(aucun)');
  const m = after.match(/X (-?[\d.]+), Y (-?[\d.]+), Z (-?[\d.]+)/);
  const grave = m ? new Vec3(Math.floor(+m[1]), Math.floor(+m[2]), Math.floor(+m[3])) : null;
  console.log('TOMBE', grave ? grave.toString() : '(position inconnue)');

  // 4 bis) Boussole donnée à la réapparition, cherchée tout de suite dans l'inventaire (avant /graves). Elle arrive
  // parfois un peu après la réapparition : on l'attend jusqu'à 5 s.
  let compass = null;
  for (let i = 0; i < 25 && !compass; i++) {
    compass = bot.inventory.items().find((it) => /compass/.test(it.name));
    if (!compass) await sleep(200);
  }
  const compassText = compass ? itemText(compass) : '';
  console.log('BOUSSOLE', compassText || '(aucune)');
  check(compassText.includes('Boussole de la tombe (' + NAME + ')'), 'boussole : « Boussole de la tombe (' + NAME + ') »', compassText);
  const worldRe = WORLD_NAME ? esc(WORLD_NAME) : '[^:|]+';
  check(new RegExp(`${worldRe} : X -?\\d`).test(compassText) && !BAD.test(compassText),
    `boussole : « ${WORLD_NAME || '<monde>'} : X …, Y …, Z … »`, compassText);

  // 5) Menu /graves : titre et textes en français (aa-leqg.yml du pack).
  const win = await new Promise((resolve) => {
    bot.once('windowOpen', resolve);
    bot.chat('/graves');
    setTimeout(() => resolve(null), 8000);
  });
  if (win) {
    const title = typeof win.title === 'string' ? win.title : JSON.stringify(win.title);
    const items = win.slots.slice(0, win.inventoryStart).filter(Boolean).map(itemText);
    console.log('MENU', title, '→', items.join(' ;; '));
    check(/Tes tombes/.test(title), 'titre du menu /graves en français', title);
    check(items.some((t) => t.includes('Tombe : ' + NAME)), 'tombe listée dans le menu (« Tombe : ' + NAME + ' »)', items.join(' ;; '));
    check(!items.some((t) => BAD.test(t)), 'menu sans « (e) / (s) » ni « 12.5x »', items.join(' ;; '));
    bot.closeWindow(win);
  } else {
    check(false, 'menu /graves ouvert');
  }
  if (!grave) {
    check(false, 'position de la tombe lue dans le message');
  } else {
    // Le bot revient à côté de sa tombe (colonne voisine, vérifiée libre ; en arrivant à moins de 15 blocs,
    // GravesX lui retire la boussole : c'est voulu).
    await rcon([`tp ${NAME} ${grave.x + 1.5} ${grave.y} ${grave.z + 0.5}`]);
    await sleep(3000);

    // 6) Hologramme au-dessus de la tombe : lu par le bot (métadonnées des affichages de texte) et par RCON.
    const texts = [];
    for (const e of Object.values(bot.entities)) {
      if (!e || !e.metadata || !e.position || e.position.distanceTo(grave) > 4) continue;
      for (const md of e.metadata) {
        const t = flat(md);
        if (t.trim() && /[A-Za-zÀ-ÿ]/.test(t)) texts.push(t);
      }
    }
    const holoBot = texts.filter((t) => /Tombe/.test(t)).join(' ;; ');
    const holoRcon = await hologramRcon(grave);
    console.log('HOLOGRAMME (bot)', JSON.stringify(holoBot || '(non lu)'));
    console.log('HOLOGRAMME (RCON)', JSON.stringify(holoRcon || '(non lu)'));
    for (const [qui, holo] of [['bot', holoBot], ['RCON', holoRcon]]) {
      check(holo.includes('Tombe : ' + NAME), `hologramme (${qui}) : « Tombe : ${NAME} »`, JSON.stringify(holo));
      check(/Ne disparaît jamais/.test(holo), `hologramme (${qui}) : la tombe n'expire jamais (« Ne disparaît jamais »)`, JSON.stringify(holo));
      check(!/Cause/.test(holo) && !holo.includes(MOB), `hologramme (${qui}) sans cause ni « ${MOB} »`, JSON.stringify(holo));
      check(!BAD.test(holo) && !holo.includes('✘') && !/Tombé/.test(holo),
        `hologramme (${qui}) sans « ✘ », « Tombé(e) », « (e) » ni « (s) »`, JSON.stringify(holo));
    }

    // 7) Ouvrir la tombe (titre), puis la récupérer : accroupi + clic droit = tout reprendre d'un coup.
    const graveBlock = bot.blockAt(grave);
    console.log('BLOC DE LA TOMBE', graveBlock ? graveBlock.name : 'null');
    if (graveBlock && graveBlock.name !== 'air') {
      await bot.lookAt(grave.offset(0.5, 0.5, 0.5));
      await sleep(300);
      const opened = new Promise((resolve) => { bot.once('windowOpen', resolve); setTimeout(() => resolve(null), 5000); });
      await bot.activateBlock(graveBlock).catch((e) => console.log('ACTIVATE', e.message));
      const graveWin = await opened;
      if (graveWin) {
        const gtitle = typeof graveWin.title === 'string' ? graveWin.title : JSON.stringify(graveWin.title);
        console.log('TOMBE OUVERTE', gtitle);
        check(gtitle.includes('Tombe : ') && gtitle.includes(NAME), 'titre de la tombe : « Tombe : ' + NAME + ' »', gtitle);
        // avis de décès (livre écrit rangé dans la tombe) : signé « Valbrume », sans cause ni nom anglais
        const obit = graveWin.slots.slice(0, graveWin.inventoryStart).find((it) => it && it.name === 'written_book');
        const obitText = obit ? JSON.stringify(obit.nbt || {}) + ' ' + itemText(obit) : '';
        console.log('AVIS DE DÉCÈS', obitText.slice(0, 600) || '(aucun)');
        check((!OBIT_AUTHOR || obitText.includes(OBIT_AUTHOR)) && /Avis de décès/.test(obitText) && !obitText.includes(MOB)
          && !/Cause/.test(obitText), `avis de décès signé « ${OBIT_AUTHOR || '?'} », sans cause ni « ${MOB} »`,
          obitText.slice(0, 300) || '(pas de livre dans la tombe)');
        // GravesX écrit le livre avant de remplir la tombe : « Objets » et « Expérience » y valaient toujours 0
        check(obit && /Nom : /.test(obitText) && /Lieu/.test(obitText) && !/Objets :|Expérience :/.test(obitText),
          'avis de décès : nom, date et lieu, sans « Objets : 0 » ni « Expérience : 0 »',
          (obitText.match(/(Nom|Date|Objets|Expérience|Lieu) : ?[^"\\]{0,30}/g) || []).join(' | ') || '(pas de livre)');
        bot.closeWindow(graveWin);
      } else {
        check(false, 'la tombe s\'ouvre (clic droit)');
      }
      await sleep(1500);
      const before3 = messages.length;
      bot.setControlState('sneak', true);
      await sleep(600);
      await bot.activateBlock(bot.blockAt(grave)).catch((e) => console.log('ACTIVATE', e.message));
      await sleep(2500);
      bot.setControlState('sneak', false);
      const looted = messages.slice(before3).join(' || ');
      check(/Tombe récupérée \(.+\) : X -?\d/.test(looted), 'tombe récupérée : message en français', looted || '(aucun message)');
      check(!BAD.test(looted), 'messages de récupération sans « (e) / (s) » ni « 12.5x »', looted);
      const inv = bot.inventory.items().map((i) => `${i.count} ${i.name}`).join(', ');
      check(/oak_log/.test(inv) && /bread/.test(inv), 'objets rendus par la tombe', inv || '(inventaire vide)');
      // (GravesX 2026.4.9.3 n'envoie jamais message.experience : on vérifie l'expérience rendue elle-même.)
      const xp = (await rcon([`xp query ${NAME} levels`])).join(' ');
      check(/has [1-9]\d* experience levels/.test(xp), 'expérience rendue par la tombe', xp);
      const left = await hologramRcon(grave);
      check(!left.includes('Tombe'), 'hologramme retiré après la récupération', JSON.stringify(left || '(aucun)'));
    } else {
      check(false, 'bloc de la tombe trouvé à la position annoncée');
    }
  }

  bot.quit();
  await sleep(1000);
  const failed = results.filter((r) => !r.ok).length;
  console.log(`RÉSULTAT : ${results.length - failed}/${results.length} vérifications OK`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e.message); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT global'); process.exit(4); }, 150000);
