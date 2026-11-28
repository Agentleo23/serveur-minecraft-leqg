// Coffres de Brume en partie normale (hors remise à zéro) : la première ouverture raconte, récompense et fait avancer
// la quête « coffres » d'Elya ; ensuite, le coffre n'est plus qu'un coffre ordinaire.
//   Elya reçoit « elya-souvenirs-enfouis » (2 coffres à ouvrir) ; deux Coffres de Brume sont posés au sud du
//   Sanctuaire. Pour chacun : étincelles d'appel au-dessus tant qu'il est fermé, « … a ouvert un Coffre de Brume »,
//   barre d'action « Coffres de Brume : n/2 », la quête d'Elya avance, « leqg coffre liste » compte l'ouverture, plus
//   d'étincelles, puis le coffre se casse (jamais « ouvre-le d'abord ! »). Au deuxième : « ✦ Quête accomplie ! » et,
//   quelques secondes plus tard, « Elya propose une nouvelle quête ».
//   Avec SERVER_DIR=<dossier du serveur>, coffres.yml est réglé (Lueur bonus et page à chaque coffre, « leqg reload »),
//   puis remis tel quel à la fin : page d'Aldric n°1 puis n°2 dans le coffre (« Page perdue d'Aldric n°… », « leqg
//   coffre pages »), « Une Lueur s'échappe du coffre » et +1 Lueur à chaque fois. Sans SERVER_DIR, page et Lueur
//   restent au hasard (affichées pour information).
// Monde neuf ou partie en cours, hors remise à zéro et avant la victoire (production : « start-test-server.sh … --prod »).
// Variables : PORT, RCON (voir brume-lib.js), BOT (pseudo, défaut BotCoffre), SERVER_DIR (facultatif).
const fs = require('fs');
const path = require('path');
const L = require('./brume-lib');
const { rcon, createBot, waitSpawn, sleep, check, summary, Vec3 } = L;

const NAME = process.env.BOT || 'BotCoffre';
const SERVER_DIR = process.env.SERVER_DIR || '';
const END_ROD = require('minecraft-data')('1.20.4').particlesByName.end_rod.id;

const one = (c) => rcon(c).split('\n').filter((l) => !l.startsWith('> ')).join('\n').trim();
const short = (s) => s.replace(/\s*\n\s*/g, ' ⏎ ').slice(0, 240);

function sanctuary () {
  const m = one('leqg sanctuaire info').match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  return m ? { x: parseInt(m[1]), y: parseInt(m[2]), z: parseInt(m[3]) } : null;
}
const lueurs = () => parseInt((one('leqg info').match(/Lueurs : (\d+)/) || [0, -1])[1]);
const pages = () => parseInt((one('leqg coffre pages').match(/trouvées : (\d+)\//) || [0, -1])[1]);
const opened = () => parseInt((one('leqg coffre liste').match(/ouverts (\d+)/) || [0, -1])[1]);
const elya = () => {
  const info = one('leqg quete elya info');
  const m = info.match(/• Coffres de Brume : (\d+)\/(\d+)/);
  return { id: (info.match(/Quête ([a-z0-9-]+)/) || [])[1] || null, n: m ? parseInt(m[1]) : null, t: m ? parseInt(m[2]) : null, info };
};

async function sparks (bot, c, ms) {
  let n = 0;
  const on = (p) => {
    if (p.particleId === END_ROD && Math.abs(p.x - (c.x + 0.5)) < 1 && Math.abs(p.z - (c.z + 0.5)) < 1 && p.y > c.y) n++;
  };
  bot._client.on('world_particles', on);
  await sleep(ms);
  bot._client.removeListener('world_particles', on);
  return n;
}

(async () => {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  const s = sanctuary();
  if (!s) throw new Error('Sanctuaire introuvable (leqg sanctuaire info)');
  if (/Partie remise à zéro : REDÉMARRE/.test(one('leqg diag partie'))) throw new Error('remise à zéro en attente : redémarrer le serveur d\'abord');
  rcon(`op ${NAME}`, `gamemode survival ${NAME}`, `clear ${NAME}`, `effect give ${NAME} resistance 300 4 true`,
    `tp ${NAME} ${s.x + 0.5} ${s.y + 1} ${s.z + 0.5}`);
  await sleep(5000);

  let restore = null;
  if (SERVER_DIR) {
    const f = path.join(SERVER_DIR, 'plugins', 'LEQG', 'coffres.yml');
    const orig = fs.readFileSync(f, 'utf8');
    // Lueur bonus (« ouverture.lueur-bonus.chance ») et page (« pages.chance ») à chaque coffre
    const txt = orig.replace('\n    chance: 0.15\n', '\n    chance: 1.0\n').replace('\n  chance: 0.35\n', '\n  chance: 1.0\n');
    if (txt !== orig && txt.split('chance: 1.0').length === 3) {
      fs.writeFileSync(f, txt);
      restore = { f, orig };
      console.log(one('leqg reload'));
      await sleep(1500);
    } else {
      console.log('(coffres.yml déjà modifié à la main : page et Lueur au hasard)');
    }
  }

  console.log(one('leqg quete elya definir elya-souvenirs-enfouis'));
  const q0 = elya();
  check('Elya : quête « elya-souvenirs-enfouis » à 0', q0.id === 'elya-souvenirs-enfouis' && q0.n === 0, short(q0.info));
  const total = q0.t || 2;
  const chests = [new Vec3(s.x + 2, s.y + 1, s.z + 10), new Vec3(s.x + 6, s.y + 1, s.z + 10)].slice(0, Math.max(1, Math.min(2, total)));
  for (const c of chests) {
    rcon(`setblock ${c.x} ${c.y} ${c.z} minecraft:air`);
    const placed = one(`leqg coffre ${c.x} ${c.y} ${c.z}`);
    check(`Coffre de Brume posé en ${c.x} ${c.y} ${c.z}`, /Coffre de Brume posé/.test(placed), short(placed));
  }
  rcon(`give ${NAME} minecraft:diamond_axe 1`);
  await sleep(800);

  let i = 0;
  for (const c of chests) {
    i++;
    rcon(`tp ${NAME} ${c.x + 0.5} ${c.y} ${c.z - 1.5} 0 30`);
    await sleep(1500);
    check(`coffre ${i} fermé : étincelles d'appel`, await sparks(bot, c, 2500) > 0);
    const l0 = lueurs();
    const p0 = pages();
    const o0 = opened();
    bot.inbox.length = 0;
    bot.actionBars.length = 0;
    await bot.lookAt(c.offset(0.5, 0.5, 0.5), true);
    const win = await bot.openContainer(bot.blockAt(c)).catch(() => null);
    const loot = win ? win.containerItems() : [];
    console.log(`  coffre ${i} :`, loot.map((it) => it.count + 'x' + it.name).join(', '));
    if (win) bot.closeWindow(win);
    await sleep(2500);
    check(`coffre ${i} : il s'ouvre, butin présent`, !!win && loot.length >= 1, `${loot.length} pile(s)`);
    check(`coffre ${i} : « ${NAME} a ouvert un Coffre de Brume »`, bot.inbox.some((m) => new RegExp(NAME + ' a ouvert un Coffre de Brume').test(m)), bot.inbox.join(' ⏎ '));
    check(`coffre ${i} : barre d'action « Coffres de Brume : ${i}/${total} »`, bot.actionBars.some((m) => new RegExp(`Coffres de Brume : ${i}/${total}`).test(m)),
      bot.actionBars.join(' | '));
    const q = elya();
    check(`coffre ${i} : la quête d'Elya avance (${i}/${total})`, i < total ? q.n === i : !/Quête elya-souvenirs-enfouis/.test(q.info), short(q.info));
    check(`coffre ${i} : « leqg coffre liste » compte l'ouverture`, opened() === o0 + 1, short(one('leqg coffre liste')));
    const page = loot.some((it) => it.name === 'written_book');
    const pageMsg = bot.inbox.some((m) => /a trouvé la Page perdue d'Aldric n°/.test(m));
    const lueurMsg = bot.inbox.some((m) => /Une Lueur s'échappe du coffre/.test(m));
    if (restore) {
      check(`coffre ${i} : Page perdue d'Aldric n°${p0 + 1} dans le coffre, annoncée et comptée`, page && pageMsg && pages() === p0 + 1,
        `livre : ${page}, annonce : ${pageMsg}, pages ${p0} → ${pages()}`);
      // (la quête accomplie au dernier coffre rapporte aussi ses propres Lueurs)
      const gained = lueurs() - l0;
      check(`coffre ${i} : « Une Lueur s'échappe du coffre » (+1 Lueur)`, lueurMsg && (i < total ? gained === 1 : gained >= 1),
        `annonce : ${lueurMsg}, Lueurs ${l0} → ${lueurs()}`);
    } else {
      console.log(`(info) coffre ${i} : page ${page ? 'oui' : 'non'} (${pages()}/10), Lueur bonus ${lueurMsg ? 'oui' : 'non'}`);
    }
    check(`coffre ${i} ouvert : plus d'étincelles`, await sparks(bot, c, 2500) === 0);
    await bot.equip(bot.inventory.items().find((it) => it.name === 'diamond_axe'), 'hand');
    bot.actionBars.length = 0;
    try { await bot.dig(bot.blockAt(c), true); } catch (e) { /* annulé */ }
    await sleep(1200);
    check(`coffre ${i} ouvert : il se casse comme un coffre ordinaire`, !/Test passed/.test(one(`execute if block ${c.x} ${c.y} ${c.z} minecraft:chest`)) &&
      !bot.actionBars.some((m) => /ouvre-le d'abord/.test(m)), bot.actionBars.join(' | '));
    if (i === total) {
      check('dernier coffre : « ✦ Quête accomplie ! » pour Elya', bot.inbox.some((m) => /Quête accomplie/.test(m)), bot.inbox.join(' ⏎ '));
      bot.inbox.length = 0;
      await sleep(10000); // délai avant la quête suivante (quetes.yml, delai-nouvelle-quete : 8 s)
      check('quelques secondes plus tard : « Elya propose une nouvelle quête »', bot.inbox.some((m) => /Elya propose une nouvelle quête/.test(m)),
        bot.inbox.join(' ⏎ '));
    }
  }

  if (restore) {
    fs.writeFileSync(restore.f, restore.orig);
    console.log(one('leqg reload'));
  }
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.log('EXCEPTION', e.stack); check('scénario sans exception', false, e.message); summary(); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 180000);
