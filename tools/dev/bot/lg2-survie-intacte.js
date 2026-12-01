// Banc LG2 du Loup-Garou (2.4.0, docs/dev/LOUP-GAROU.md § 9 et § 14) : les données de survie de chaque joueur sont
// IDENTIQUES avant et après une partie complète (copies NBT du fichier du joueur : inventaire, armure, main secondaire,
// coffre de l'Ender, XP, vie, faim, effets, mode de jeu, recettes connues…), ainsi que ses progrès (fichier
// advancements) ; aucune tombe GravesX. La partie utilise les objets du jeu (longue-vue, bouclier, griffes, potions) ;
// un joueur a une vraie longue-vue en plus de celle du jeu.
// Usage (serveur neuf, aucun bot op) : PORT=25691 RCON=25791 node lg2-survie-intacte.js <dossier-serveur>
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const DIR = process.argv[2];
const RCON = process.env.RCON || '25791';
const NBT = path.join(__dirname, '..', 'minijeux-nbt.py');
const OUT = path.join(DIR, 'lg2');
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan', 'LgEli', 'LgFlo'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40], LgEli: [40, 40], LgFlo: [-40, -40] };
const bot = (n) => G.bots[n];

function uuidDe (n) {
  const m = L.rcon(`data get entity ${n} UUID`).match(/\[I; ?(-?\d+), ?(-?\d+), ?(-?\d+), ?(-?\d+)\]/);
  const hex = m.slice(1).map((x) => (parseInt(x) >>> 0).toString(16).padStart(8, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
function progres (n) {
  try { return JSON.parse(fs.readFileSync(path.join(DIR, 'world/players/advancements', uuidDe(n) + '.json'), 'utf8')) } catch (e) { return null }
}
function dump (n, quand) {
  const f = path.join(OUT, `${n}-${quand}.json`);
  execFileSync('python3', [NBT, 'dump', '--port', RCON, '--dir', DIR, n, f], { encoding: 'utf8' });
  return f;
}
function diff (n) {
  try {
    execFileSync('python3', [NBT, 'diff', path.join(OUT, `${n}-avant.json`), path.join(OUT, `${n}-apres.json`), '--ignore-defaut',
      '--ignore', 'Pos', 'Rotation', 'foodExhaustionLevel', 'foodTickTimer', 'Air', 'SleepTimer', 'LastDeathLocation',
      'ender_pearls', 'last_tick', 'entered_nether_pos', 'abilities.flying', 'warden_spawn_tracker'], { encoding: 'utf8' });
    return '';
  } catch (e) { return (e.stdout || '') + (e.stderr || '') }
}

const casques = (quand) => console.log('   casques ' + quand + ' : ' + NOMS.map((n) => n + '=' + ((L.rcon(`data get entity ${n} equipment.head.components`).match(/damage": ?(\d+)|damage: ?(\d+)/) || [])[0] || '0')).join(' '));

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  L.rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful', 'gamerule spawn_monsters false');
  for (const n of NOMS) await G.connecter(n);
  await sleep(1500);
  await G.preparerLieux(NOMS, DEC);
  // une survie bien remplie (objets enchantés, coffre de l'Ender, XP, effets sans fin)
  for (const [i, n] of NOMS.entries()) {
    L.rcon(`clear ${n}`, `give ${n} minecraft:diamond_sword[enchantments={sharpness:3}] 1`, `give ${n} minecraft:cobblestone ${10 + i}`,
      `give ${n} minecraft:bread 7`, `item replace entity ${n} armor.head with minecraft:iron_helmet`,
      `item replace entity ${n} weapon.offhand with minecraft:torch 5`, `item replace entity ${n} enderchest.0 with minecraft:diamond ${i + 1}`,
      `item replace entity ${n} enderchest.5 with minecraft:shulker_box`, `xp set ${n} ${3 + i} levels`,
      `effect give ${n} minecraft:speed infinite 0 true`);
  }
  L.rcon('give LgCam minecraft:spyglass 1'); // une vraie longue-vue, en plus de celle du jeu si elle est Voyante
  // une petite chute en allant chez soi (selon le terrain) ne doit pas fausser la copie : vie et faim pleines
  L.rcon('effect give @a minecraft:instant_health 1 10 true', 'effect give @a minecraft:saturation 1 10 true');
  await sleep(1500);
  L.rcon('save-all flush');
  await sleep(2500);
  const avantProgres = {};
  for (const n of NOMS) { dump(n, 'avant'); avantProgres[n] = progres(n) }
  check(NOMS.every((n) => fs.existsSync(path.join(OUT, `${n}-avant.json`))), 'LG2-1 copies NBT « avant » des 6 joueurs');

  // ── une partie complète ──
  const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'voyante', 'salvateur', 'sorciere', 'chasseur', 'villageois']);
  const [loup] = G.qui(roles, /Loup/); const [voy] = G.qui(roles, /Voyante/); const [salva] = G.qui(roles, /Salvateur/);
  const [vil] = G.qui(roles, /Villageois/); const [sorc] = G.qui(roles, /Sorcière/);
  check(loup && voy && salva && vil, 'LG2-2 partie lancée', JSON.stringify(roles));
  casques('après le lancement');
  for (const n of NOMS) await G.chezSoi(n);
  await G.temps(13001, 2500);
  // la Voyante regarde, le Salvateur lève son bouclier, la Sorcière jette (dans le vide) sa potion de mort
  await G.aller(bot(voy), G.MAISONS[loup][0] + 6, G.MAISONS[loup][1]);
  await sleep(700);
  const el = G.entite(bot(voy), loup);
  if (el) await bot(voy).lookAt(el.position.offset(0, 1.3, 0), true);
  await G.tenir(bot(voy), 'spyglass'); bot(voy).activateItem(); await sleep(6000); bot(voy).deactivateItem();
  const [ex, ez] = G.pointEntree(loup);
  await G.aller(bot(salva), ex, ez);
  await G.tenir(bot(salva), 'shield'); bot(salva).activateItem(); await sleep(6000); bot(salva).deactivateItem();
  await G.tenir(bot(sorc), 'potion'); bot(sorc).activateItem(); await sleep(500); bot(sorc).deactivateItem();
  casques('après longue-vue, bouclier, potion');
  await G.chezSoi(voy); await G.chezSoi(salva);
  // le loup griffe le villageois
  await G.tenir(bot(loup), 'iron_sword');
  const p = L.serverPos(vil);
  await G.aller(bot(loup), Math.floor(p.x) + 2.5, Math.floor(p.z) + 0.5);
  await sleep(700);
  const ev = G.entite(bot(loup), vil);
  if (ev) { await bot(loup).lookAt(ev.position.offset(0, 1.4, 0), true); bot(loup).attack(ev) }
  await sleep(1000);
  await G.chezSoi(loup);
  await G.temps(23001, 1500);
  let n0 = bot(voy).inbox.length;
  await G.temps(0, 3500);
  casques('à l\'aube');
  check(new RegExp(vil + ' est mort').test(G.depuis(bot(voy), n0)), 'LG2-3 nuit 1 : une victime', G.depuis(bot(voy), n0).slice(0, 200));
  // jour 2 : le village élimine le loup → victoire
  for (const n of NOMS.filter((x) => x !== vil)) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  for (const n of NOMS.filter((x) => x !== vil)) {
    const b = bot(n);
    if (!b.currentWindow) { b.chat('/lg vote'); await waitFor(() => b.currentWindow, 2500) }
    await G.cliquer(b, loup);
  }
  n0 = bot(voy).inbox.length;
  await G.temps(10801, 3500);
  // si le loup était Maire, il désigne d'abord son successeur (30 s)
  await waitFor(() => /Fin de la partie/.test(G.depuis(bot(voy), n0)), 40000, 500);
  check(/Le village a gagné/.test(G.depuis(bot(voy), n0)), 'LG2-4 partie complète : le village gagne', G.depuis(bot(voy), n0).slice(0, 300));
  await sleep(2000);
  for (const n of NOMS) { if (bot(n).currentWindow) bot(n).closeWindow(bot(n).currentWindow) }
  await G.temps(1000, 1000);

  casques('à la fin');
  // le joueur a lui-même changé d'emplacement dans sa barre (les bots prennent leurs objets en main) : on le remet
  for (const n of NOMS) bot(n).setQuickBarSlot(0);
  await sleep(500);
  // ── après : identique ──
  L.rcon('save-all flush');
  await sleep(2500);
  for (const n of NOMS) dump(n, 'apres');
  for (const n of NOMS) {
    const d = diff(n);
    check(d === '', `LG2-5 ${n} (${(roles[n] || '').replace(/^(un|la|le|l') ?/, '')}) : données de survie identiques (inventaire, armure, main secondaire, coffre de l'Ender, XP, vie, faim, effets, mode de jeu, recettes)`,
      d.split('\n').slice(0, 8).join(' | '));
  }
  for (const n of NOMS) {
    const a = avantProgres[n]; const b = progres(n);
    const ka = a ? Object.keys(a).filter((k) => k !== 'DataVersion').sort() : null;
    const kb = b ? Object.keys(b).filter((k) => k !== 'DataVersion').sort() : null;
    // « adventuring_time » (biomes visités) bouge dès qu'un joueur se déplace : c'est la survie, pas un effet du jeu
    const nouveaux = kb ? kb.filter((k) => (!ka || !ka.includes(k)) && k !== 'minecraft:adventure/adventuring_time') : [];
    const changes = kb ? kb.filter((k) => ka && ka.includes(k) && k !== 'minecraft:adventure/adventuring_time' && JSON.stringify(Object.keys(a[k].criteria || {}).sort()) !== JSON.stringify(Object.keys(b[k].criteria || {}).sort())) : [];
    check(b && nouveaux.length === 0 && changes.length === 0, `LG2-6 ${n} : progrès et recettes identiques (aucun gagné grâce aux objets du jeu)`, [...nouveaux, ...changes].join(', '));
  }
  const graves = (() => { try { return execFileSync('sh', ['-c', `ls -R ${path.join(DIR, 'plugins/GravesX')} | grep -ci grave || true`], { encoding: 'utf8' }).trim() } catch (e) { return '?' } })();
  const lg = G.log(DIR);
  check(!/grave created|Grave created|tombe créée/i.test(lg.split('Partie lancée')[1] || ''), 'LG2-7 aucune tombe GravesX pendant la partie', graves);
  check(G.erreurs(DIR).length === 0, 'LG2-8 aucune erreur dans le journal', G.erreurs(DIR).slice(0, 2).join(' | '));
  for (const n of NOMS) bot(n).quit();
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
