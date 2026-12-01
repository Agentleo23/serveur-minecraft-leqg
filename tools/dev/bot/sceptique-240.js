// Banc du SCEPTIQUE de la 2.4.0 (Loup-Garou en temps réel) : essaie de CASSER LA SURVIE à travers la partie et de
// trouver ce qui gâche une vraie soirée entre amis. Chaque contrôle dit ce qui DEVRAIT être vrai ; un ÉCHEC est un
// problème à rapporter (voir docs/dev/TESTING.md, « Sceptique 2.4.0 »). Rien n'est réparé ici.
//
// Ce qu'il essaie (6 participants SqA…SqF, un joueur hors partie SqX, GravesX présent) :
//   S1  copies NBT de survie « avant » (inventaire, armure, main secondaire, coffre de l'Ender, XP, effets) et progrès ;
//       SqB est dans une équipe à lui (« rouge ») avant la partie ;
//   S2  pseudos : l'équipe leqg_lg (nametag « never ») est vue par le joueur hors partie ET par un participant (tableaux
//       de chacun) ;
//   S3  grille d'artisanat 2×2 : bouclier du jeu + bannière de survie, Griffes + épée de survie abîmée, radio laissée
//       dans la grille (copie redonnée ? doublon après fermeture ?) ;
//   S4  dégâts entre participants par des moyens « sans auteur » : lave posée au seau, feu au briquet, cristal de l'End
//       frappé, charge de vent (recul) ;
//   S5  vraie mort (kill) d'un participant : objets du jeu gardés, barre de repérage toujours cachée après la
//       réapparition, leqg diag ;
//   S6  /lg quitter d'un vivant : il devient invisible pour les vivants ; peut-il encore parler au joueur hors partie
//       (chat de proximité, /msg) ? fouiller la maison d'un vivant ? aller aux mini-jeux ?
//   S7  déconnexion avec un objet du jeu au curseur, puis /lg arreter pendant qu'il est hors ligne ;
//   S10 le parti va aux mini-jeux : y parle-t-il aux autres ? ;
//   S9  zone limite : sortir par un vrai aller-retour au Nether (le retour loin dehors est ramené dans la zone) ;
//   S8  fin : équipe d'origine rendue, pseudos, barre de repérage, visibilité, objets retirés partout (hors ligne
//       compris), chat rendu ; copies NBT « après » identiques, progrès identiques ; aucune erreur.
//
// Usage (serveur neuf --prod, aucun bot op, monstres coupés) :
//   PORT=25691 RCON=25791 node sceptique-240.js <dossier-serveur>
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const DIR = process.argv[2];
const RCON = process.env.RCON || '25791';
const NBT = path.join(__dirname, '..', 'minijeux-nbt.py');
const OUT = path.join(DIR, 'sceptique240');
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const NOMS = ['SqA', 'SqB', 'SqC', 'SqD', 'SqE', 'SqF'];
const DEHORS = 'SqX';
const DEC = { SqA: [40, 0], SqB: [0, 40], SqC: [-40, 0], SqD: [0, -40], SqE: [40, 40], SqF: [-40, -40] };
const bot = (n) => G.bots[n];
const soigner = () => L.rcon('effect give @a minecraft:instant_health 1 10 true', 'effect give @a minecraft:saturation 1 10 true');
// les objets du jeu d'un joueur, comptés par Minecraft (data get est tronqué par RCON au-delà de 4 Ko)
const CLES = ['griffes', 'longue-vue', 'bouclier', 'potion-vie', 'potion-mort', 'arc', 'coeur', 'radio-village', 'radio-loups'];
function compte (n, slots, cle) {
  const r = L.rcon(`execute if items entity ${n} ${slots} *[minecraft:custom_data~{PublicBukkitValues:{"leqg:lg_objet":"${cle}"}}]`);
  const m = r.match(/count: (\d+)/i);
  return m ? parseInt(m[1]) : 0;
}
const nbLg = (n, slots = 'container.*', cles = CLES) => cles.reduce((t, c) => t + compte(n, slots, c), 0);
const lgPartout = (n) => ['container.*', 'armor.*', 'weapon.offhand', 'enderchest.*', 'player.cursor', 'player.crafting.*']
  .reduce((t, s) => t + nbLg(n, s), 0);

function uuidDe (n) {
  const m = L.rcon(`data get entity ${n} UUID`).match(/\[I; ?(-?\d+), ?(-?\d+), ?(-?\d+), ?(-?\d+)\]/);
  const hex = m.slice(1).map((x) => (parseInt(x) >>> 0).toString(16).padStart(8, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
const uuidInts = (n) => (L.rcon(`data get entity ${n} UUID`).match(/\[I; ?(-?\d+), ?(-?\d+), ?(-?\d+), ?(-?\d+)\]/) || []).slice(1).join(',');
function progres (n) {
  try { return JSON.parse(fs.readFileSync(path.join(DIR, 'world/players/advancements', uuidDe(n) + '.json'), 'utf8')) } catch (e) { return null }
}
function dump (n, quand) {
  const f = path.join(OUT, `${n}-${quand}.json`);
  execFileSync('python3', [NBT, 'dump', '--port', RCON, '--dir', DIR, n, f], { encoding: 'utf8' });
  return f;
}
function diff (n, extra = []) {
  try {
    execFileSync('python3', [NBT, 'diff', path.join(OUT, `${n}-avant.json`), path.join(OUT, `${n}-apres.json`), '--ignore-defaut',
      '--ignore', 'Pos', 'Rotation', 'Motion', 'foodExhaustionLevel', 'foodTickTimer', 'foodSaturationLevel', 'foodLevel', 'Air',
      'SleepTimer', 'LastDeathLocation', 'ender_pearls', 'last_tick', 'entered_nether_pos', 'abilities.flying', 'OnGround',
      'FallDistance', 'fall_distance', 'Fire', 'HurtTime', 'HurtByTimestamp', 'warden_spawn_tracker', 'current_impulse_context_reset_grace_time',
      'ignore_fall_damage_from_current_explosion', 'XpSeed', 'SelectedItemSlot', 'spawn_extra_particles_on_fall', 'Health', 'AbsorptionAmount', 'DeathTime', ...extra], { encoding: 'utf8' });
    return '';
  } catch (e) { return ((e.stdout || '') + (e.stderr || '')).slice(0, 600) }
}
const portee = (n) => (L.rcon(`attribute ${n} minecraft:waypoint_transmit_range get`, `attribute ${n} minecraft:waypoint_receive_range get`)
  .match(/is (-?[\d.E]+)/g) || []).map((x) => parseFloat(x.slice(3)));
function equipe (b, nom) { const t = b.teams && b.teams.leqg_lg; return t ? (t.nameTagVisibility + ' ' + Object.keys(t.membersMap || {}).length) : '?' }
function voitEntite (b, nom) { const p = b.players[nom]; return !!(p && p.entity) }

/** Un coin plat et dégagé (sol de pierre) à (x, z) pour les essais de dégâts ; rend le y du sol + 1. */
function terrain (x, z) {
  const y = Math.floor(L.serverPos('SqA').y) + 30;
  L.rcon(`fill ${x - 6} ${y - 1} ${z - 6} ${x + 6} ${y - 1} ${z + 6} minecraft:stone`, `fill ${x - 6} ${y} ${z - 6} ${x + 6} ${y + 5} ${z + 6} minecraft:air`);
  return y;
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const yml = path.join(DIR, 'plugins/LEQG/loupgarou.yml');
  fs.writeFileSync(yml, fs.readFileSync(yml, 'utf8').replace('rayon-par-defaut: 500', 'rayon-par-defaut: 100'));
  L.rcon('leqg reload', 'gamerule advance_time false', 'time set 1000', 'difficulty easy', 'gamerule spawn_monsters false',
    'gamerule fire_spread_radius_around_player 0');
  for (const n of [...NOMS, DEHORS]) await G.connecter(n);
  await sleep(1500);
  await G.preparerLieux(NOMS, DEC);

  // ── S1. Une survie bien remplie, copies « avant » ──
  for (const [i, n] of [...NOMS, DEHORS].entries()) {
    L.rcon(`clear ${n}`, `give ${n} minecraft:diamond_sword[enchantments={sharpness:3}] 1`, `give ${n} minecraft:cobblestone ${10 + i}`,
      `give ${n} minecraft:bread 7`, `item replace entity ${n} armor.head with minecraft:iron_helmet`,
      `item replace entity ${n} weapon.offhand with minecraft:torch 5`, `item replace entity ${n} enderchest.0 with minecraft:diamond ${i + 1}`,
      `xp set ${n} ${3 + i} levels`, `effect give ${n} minecraft:speed infinite 0 true`,
      // selon le point d'apparition, une maison peut tomber dans l'eau : les bots ne remontent pas respirer
      `effect give ${n} minecraft:water_breathing infinite 0 true`);
  }
  L.rcon('team add rouge', 'team modify rouge color red', 'team join rouge SqB');
  await sleep(1500);
  L.rcon('save-all flush');
  await sleep(2500);
  const avantProgres = {};
  for (const n of [...NOMS, DEHORS]) { dump(n, 'avant'); avantProgres[n] = progres(n) }
  check([...NOMS, DEHORS].every((n) => fs.existsSync(path.join(OUT, `${n}-avant.json`))), 'S1-1 copies NBT « avant » (7 joueurs)');

  const { roles } = await G.lancer('SqA', NOMS, ['loup-garou', 'voyante', 'salvateur', 'sorciere', 'chasseur', 'villageois']);
  const [loup] = G.qui(roles, /Loup/); const [salva] = G.qui(roles, /Salvateur/); const [vil] = G.qui(roles, /Villageois/);
  const [voy] = G.qui(roles, /Voyante/); const [sorc] = G.qui(roles, /Sorcière/); const [chas] = G.qui(roles, /Chasseur/);
  check(loup && salva && vil && voy && sorc && chas, 'S1-2 partie lancée (6 joueurs, rôles distribués)', JSON.stringify(roles));
  await sleep(2500);
  const comptes = NOMS.map((n) => lgPartout(n));
  check(comptes.every((c) => c >= 1), 'S1-3 Minecraft compte les objets du jeu de chacun (radio + objet du rôle, ou radio seule)', comptes.join(','));

  // ── S2. Pseudos cachés dans le tableau de chacun ──
  await waitFor(() => bot(DEHORS).teams && bot(DEHORS).teams.leqg_lg, 6000);
  const tX = bot(DEHORS).teams && bot(DEHORS).teams.leqg_lg;
  const tA = bot('SqA').teams && bot('SqA').teams.leqg_lg;
  check(tX && /never/i.test(String(tX.nameTagVisibility)) && NOMS.every((n) => tX.membersMap && (n in tX.membersMap)),
    'S2-1 hors partie : il voit l\'équipe leqg_lg (pseudos « never ») avec les 6 participants', tX ? `${tX.nameTagVisibility} ${Object.keys(tX.membersMap || {})}` : 'absente');
  check(tA && /never/i.test(String(tA.nameTagVisibility)), 'S2-2 participant : même équipe dans son tableau', tA ? String(tA.nameTagVisibility) : 'absente');
  check(/leqg_lg/.test(L.rcon('team list leqg_lg')) && !/SqB/.test(L.rcon('team list rouge')), 'S2-3 SqB a quitté son équipe « rouge » pendant la partie (elle doit revenir à la fin)');

  // ── S3. La grille d'artisanat 2×2 ──
  const S = bot(salva);
  L.rcon(`give ${salva} minecraft:white_banner 1`);
  await sleep(800);
  const slotDe = (b, nom) => b.inventory.slots.findIndex((it, i) => i >= 9 && it && it.name === nom);
  let s1 = slotDe(S, 'shield'); let s2 = slotDe(S, 'white_banner');
  try {
    await S.clickWindow(s1, 0, 0); await S.clickWindow(1, 0, 0);
    await S.clickWindow(s2, 0, 0); await S.clickWindow(2, 0, 0);
  } catch (e) { console.log('   grille :', e.message) }
  await sleep(800);
  const resultat = S.inventory.slots[0];
  console.log('   résultat bouclier + bannière : ' + (resultat ? resultat.name : 'rien'));
  if (resultat) {
    try { await S.clickWindow(0, 0, 1) } catch (e) { } // maj-clic : prendre le résultat
    await sleep(800);
  }
  try { S.closeWindow(S.inventory) } catch (e) { }
  await sleep(2500);
  const banniere = /passed/.test(L.rcon(`execute if items entity ${salva} container.* minecraft:white_banner`));
  check(!resultat || banniere, 'S3-1 bouclier du jeu + bannière de survie (grille 2×2) : la bannière de survie n\'est pas consommée',
    `résultat=${resultat ? resultat.name : 'aucun'} ; bannière encore là=${banniere}`);
  check(nbLg(salva, 'container.*', ['bouclier']) === 1 && lgPartout(salva) === 2, 'S3-2 Salvateur : un seul bouclier du jeu, deux objets du jeu en tout', `bouclier=${nbLg(salva, 'container.*', ['bouclier'])} total=${lgPartout(salva)}`);
  L.rcon(`clear ${salva} minecraft:white_banner`);

  const LP = bot(loup);
  L.rcon(`give ${loup} minecraft:iron_sword[damage=200] 1`);
  await sleep(800);
  const griffes = LP.inventory.slots.findIndex((it, i) => i >= 9 && it && it.name === 'iron_sword' && JSON.stringify(it.components || it.nbt || '').includes('lg_'));
  const epee = LP.inventory.slots.findIndex((it, i) => i >= 9 && i !== griffes && it && it.name === 'iron_sword');
  try {
    await LP.clickWindow(griffes, 0, 0); await LP.clickWindow(1, 0, 0);
    await LP.clickWindow(epee, 0, 0); await LP.clickWindow(2, 0, 0);
  } catch (e) { console.log('   grille loup :', e.message) }
  await sleep(800);
  const res2 = LP.inventory.slots[0];
  check(!res2, 'S3-3 Griffes + épée de survie abîmée (grille 2×2) : aucune réparation possible', res2 ? res2.name : 'rien');
  if (res2) {
    try { await LP.clickWindow(0, 0, 1) } catch (e) { }
    await sleep(2500);
    const epees = L.rcon(`execute if items entity ${loup} container.* minecraft:iron_sword`).match(/count: (\d+)/i);
    console.log(`   après réparation : épées=${epees ? epees[1] : 0} griffes=${nbLg(loup, 'container.*', ['griffes'])}`);
    check(nbLg(loup, 'container.*', ['griffes']) === 1 && (epees ? parseInt(epees[1]) : 0) === 1,
      'S3-3b après la « réparation » : les Griffes ne sont pas devenues une épée de survie (ni l\'épée de survie un objet du jeu)',
      `épées en fer=${epees ? epees[1] : 0}, dont griffes=${nbLg(loup, 'container.*', ['griffes'])}`);
  }
  try { LP.closeWindow(LP.inventory) } catch (e) { }
  await sleep(1500);
  L.rcon(`clear ${loup} minecraft:iron_sword[!minecraft:custom_data]`);
  // Griffes + Griffes : la première est dans la grille, le contrôle de chaque seconde en redonne une, on la met aussi
  const griffesDe = () => LP.inventory.slots.findIndex((it, i) => i >= 9 && it && it.name === 'iron_sword');
  try { await LP.clickWindow(griffesDe(), 0, 0); await LP.clickWindow(1, 0, 0) } catch (e) { console.log('   griffes 1 :', e.message) }
  await waitFor(() => griffesDe() >= 0, 4000);
  try { await LP.clickWindow(griffesDe(), 0, 0); await LP.clickWindow(2, 0, 0) } catch (e) { console.log('   griffes 2 :', e.message) }
  await sleep(800);
  const res3 = LP.inventory.slots[0];
  if (res3) { try { await LP.clickWindow(0, 0, 1) } catch (e) { } }
  await sleep(800);
  try { LP.closeWindow(LP.inventory) } catch (e) { }
  await sleep(2500);
  const libres = (L.rcon(`execute if items entity ${loup} container.* minecraft:iron_sword[!minecraft:custom_data]`).match(/count: (\d+)/i) || [0, 0])[1];
  check(!res3 && parseInt(libres) === 0, 'S3-3c Griffes + Griffes (la 2e redonnée chaque seconde) : aucune épée en fer de survie fabriquée',
    `résultat=${res3 ? res3.name : 'rien'} ; épées de survie obtenues=${libres} ; griffes=${nbLg(loup, 'container.*', ['griffes'])}`);
  L.rcon(`clear ${loup} minecraft:iron_sword[!minecraft:custom_data]`);

  // une radio laissée dans la grille : redonnée ? doublon à la fermeture ?
  const V = bot(vil);
  const radiosAvant = nbLg(vil, 'container.*', ['radio-village']);
  const r1 = slotDe(V, 'echo_shard');
  try { await V.clickWindow(r1, 0, 0); await V.clickWindow(3, 0, 0) } catch (e) { console.log('   radio :', e.message) }
  await sleep(3500);
  const pendant = nbLg(vil, 'container.*', ['radio-village']); const grille = nbLg(vil, 'player.crafting.*', ['radio-village']);
  try { V.closeWindow(V.inventory) } catch (e) { }
  await sleep(3500);
  const apres = nbLg(vil, 'container.*', ['radio-village']);
  console.log(`   radio dans la grille : avant=${radiosAvant} pendant=${pendant} (+${grille} dans la grille) après fermeture=${apres}`);
  check(apres === radiosAvant, 'S3-4 radio laissée dans la grille 2×2 : ni perdue ni doublée après la fermeture', `avant=${radiosAvant} pendant=${pendant} après=${apres}`);
  check(!/passed/.test(L.rcon('execute if entity @e[type=item,nbt={Item:{id:"minecraft:echo_shard"}}]')), 'S3-5 aucune radio par terre');

  // ── S4. Dégâts « sans auteur » entre participants ──
  const [mx, mz] = G.mairie();
  const ax = Math.floor(mx) + 20; const az = Math.floor(mz) + 20;
  const A = bot(loup); const victime = vil;
  const essai = async (titre, prep) => {
    const y = terrain(ax, az);
    L.rcon(`tp ${loup} ${ax + 0.5} ${y} ${az - 2.5} 0 30`, `tp ${victime} ${ax + 0.5} ${y} ${az + 0.5}`);
    soigner(); await sleep(1500);
    const avant = G.sante(victime); const pos0 = L.serverPos(victime);
    await prep(y);
    await sleep(1800);
    const apresS = G.sante(victime); const pos1 = L.serverPos(victime);
    const bouge = pos0 && pos1 ? Math.hypot(pos1.x - pos0.x, pos1.z - pos0.z) + Math.abs(pos1.y - pos0.y) : 0;
    L.rcon(`fill ${ax - 6} ${y} ${az - 6} ${ax + 6} ${y + 5} ${az + 6} minecraft:air`, `effect give ${victime} minecraft:fire_resistance 5 0 true`);
    soigner(); await sleep(1200);
    return { avant, apres: apresS, bouge };
  };
  let r = await essai('lave', async (y) => {
    L.rcon(`give ${loup} minecraft:lava_bucket 1`); await sleep(500);
    await G.tenir(A, 'lava_bucket');
    await A.lookAt(new L.Vec3(ax + 0.5, y - 0.02, az + 0.5), true); await sleep(300);
    A.activateItem(); await sleep(200); A.deactivateItem();
  });
  check(r.apres >= r.avant, 'S4-1 lave posée au seau par un participant sur un autre : aucun dégât', `${r.avant}→${r.apres}`);
  r = await essai('feu', async (y) => {
    L.rcon(`give ${loup} minecraft:flint_and_steel 1`); await sleep(500);
    await G.tenir(A, 'flint_and_steel');
    const sol = A.blockAt(new L.Vec3(ax, y - 1, az));
    try { await A.activateBlock(sol, new L.Vec3(0, 1, 0)) } catch (e) { console.log('   briquet :', e.message) }
  });
  check(r.apres >= r.avant, 'S4-2 feu allumé au briquet sous un autre participant : aucun dégât', `${r.avant}→${r.apres}`);
  r = await essai('cristal', async (y) => {
    L.rcon(`summon minecraft:end_crystal ${ax + 9.5} ${y} ${az + 0.5} {ShowBottom:0b,Tags:["sq"]}`); await sleep(300);
    L.rcon(`damage @e[type=end_crystal,tag=sq,limit=1] 1 minecraft:player_attack by ${loup}`);
  });
  check(r.apres >= r.avant, 'S4-3 cristal de l\'End frappé par un participant près d\'un autre : aucun dégât', `${r.avant}→${r.apres}`);
  r = await essai('vent', async (y) => {
    L.rcon(`effect give ${victime} minecraft:slow_falling 15 0 true`);
    L.rcon(`summon minecraft:wind_charge ${ax + 0.5} ${y + 0.3} ${az - 0.2} {Owner:[I;${uuidInts(loup)}],Motion:[0.0,-0.5,0.4]}`);
  });
  check(r.bouge < 1.5, 'S4-4 charge de vent d\'un participant : aucun recul sur un autre (recul = chute mortelle possible)', `déplacé de ${r.bouge.toFixed(2)} bloc(s)`);
  L.rcon(`clear ${loup} minecraft:lava_bucket`, `clear ${loup} minecraft:bucket`, `clear ${loup} minecraft:flint_and_steel`, 'kill @e[type=item]');

  // ── S5. Vraie mort d'un participant ──
  const D = bot(chas);
  const objAvant = G.objetsJeu(D).length;
  L.rcon(`kill ${chas}`);
  await sleep(1200);
  let reapparu = 0;
  D.once('spawn', () => { reapparu = Date.now() });
  try { D.respawn && D.respawn() } catch (e) { }
  await waitFor(() => reapparu > 0, 6000);
  const tout = G.objetsJeu(D).length; // tout de suite (avant le contrôle de chaque seconde)
  await sleep(2500);
  check(G.objetsJeu(D).length === objAvant, 'S5-1 vraie mort : objets du jeu gardés', `${tout} tout de suite, ${G.objetsJeu(D).length} après (avant : ${objAvant})`);
  const pr = portee(chas);
  check(pr.length === 2 && pr[0] === 0 && pr[1] === 0, 'S5-2 après une vraie mort, sa barre de repérage reste cachée (émission et réception à 0)', pr.join(' / '));
  const diag = L.rcon('leqg diag');
  check(!/déguisements incomplets/.test(diag), 'S5-3 leqg diag : déguisements complets après une vraie mort', (diag.match(/Loup-Garou[^\n]*/g) || []).join(' | ').slice(0, 300));
  check(!/vivant: false/.test(G.partieYml(DIR)), 'S5-4 une vraie mort ne tue personne dans le jeu');

  // ── S6. Un vivant quitte la partie : ce que vit le joueur hors partie ──
  const quit = sorc; const Q = bot(quit); const X = bot(DEHORS);
  let rep = await G.cmd(Q, '/lg quitter', 1500);
  check(/quitté la partie/.test(rep), 'S6-0 /lg quitter d\'un vivant accepté', rep.slice(0, 160));
  await G.aller(Q, mx + 3, mz + 3); await G.aller(X, mx + 5, mz + 3); await G.aller(bot(voy), mx + 4, mz + 6);
  await sleep(1500);
  check(!voitEntite(bot(voy), quit) && voitEntite(X, quit), 'S6-1 le parti est invisible pour un vivant, visible pour le joueur hors partie',
    `vivant le voit=${voitEntite(bot(voy), quit)} hors partie le voit=${voitEntite(X, quit)}`);
  let n0 = X.inbox.length;
  Q.chat('coucou-de-sq'); await sleep(1500);
  check(X.inbox.slice(n0).join(' ').includes('coucou-de-sq'), 'S6-2 le parti (survie normale) parle au joueur hors partie à 2 blocs (chat de proximité)',
    X.inbox.slice(n0).join(' | ').slice(0, 200) || 'rien reçu');
  n0 = X.inbox.length;
  rep = await G.cmd(Q, `/msg ${DEHORS} message-prive-sq`, 1500);
  check(X.inbox.slice(n0).join(' ').includes('message-prive-sq'), 'S6-3 le parti peut écrire en privé (/msg) au joueur hors partie', rep.slice(0, 160));
  // la maison d'un vivant : un coffre
  const proprio = voy; const [hx, hz] = G.MAISONS[proprio];
  const hy = Math.floor(L.serverPos(proprio).y);
  await G.chezSoi(proprio);
  const hy2 = Math.floor(L.serverPos(proprio).y);
  L.rcon(`setblock ${Math.floor(hx) + 2} ${hy2} ${Math.floor(hz) + 2} minecraft:chest`, `item replace block ${Math.floor(hx) + 2} ${hy2} ${Math.floor(hz) + 2} container.0 with minecraft:gold_ingot 9`);
  await G.aller(Q, hx + 2, hz + 1);
  let w = null;
  try { w = await Promise.race([Q.openContainer(Q.blockAt(new L.Vec3(Math.floor(hx) + 2, hy2, Math.floor(hz) + 2))), sleep(2500).then(() => null)]) } catch (e) { }
  check(!w, 'S6-4 un parti, invisible pour les vivants, ne peut pas ouvrir les coffres dans la maison d\'un vivant de la partie', w ? 'coffre ouvert' : 'refusé');
  if (Q.currentWindow) Q.closeWindow(Q.currentWindow);
  void hy;

  // ── S10. Le parti aux mini-jeux : peut-il parler aux autres joueurs là-bas ? ──
  rep = await G.cmd(Q, '/minijeux', 500);
  if (/terre ferme/.test(rep)) { await sleep(2000); rep = await G.cmd(Q, '/minijeux', 500) } // le bot n'avait pas encore touché le sol
  await G.cmd(X, '/minijeux', 500);
  const dim = (n) => (L.rcon(`data get entity ${n} Dimension`).match(/"([a-z0-9_.-]+:[a-z0-9_/.-]+)"/) || [])[1] || null;
  await waitFor(() => dim(quit) !== 'minecraft:overworld' && dim(DEHORS) !== 'minecraft:overworld', 15000, 1000);
  const dimQ = dim(quit); const dimX = dim(DEHORS);
  check(dimQ && dimQ !== 'minecraft:overworld', 'S10-1 le parti peut aller aux mini-jeux (il ne joue plus)', `${dimQ} ${rep.slice(0, 120)}`);
  if (dimQ === dimX && dimQ !== 'minecraft:overworld') {
    const pq = L.serverPos(DEHORS);
    L.rcon(`execute in ${dimQ} run tp ${quit} ${pq.x + 1} ${pq.y} ${pq.z}`);
    await sleep(1000);
    n0 = X.inbox.length; Q.chat('salut-aux-minijeux'); await sleep(1500);
    check(X.inbox.slice(n0).join(' ').includes('salut-aux-minijeux'), 'S10-2 aux mini-jeux, le parti parle aux autres joueurs (chat)', X.inbox.slice(n0).join(' | ').slice(0, 160) || 'rien reçu');
  }
  await G.cmd(Q, '/survie', 500); await G.cmd(X, '/survie', 500);
  await waitFor(() => L.serverDim(quit) === 'minecraft:overworld' && L.serverDim(DEHORS) === 'minecraft:overworld', 15000, 1000);
  check(L.serverDim(quit) === 'minecraft:overworld' && L.serverDim(DEHORS) === 'minecraft:overworld', 'S10-3 retour en survie');

  // ── S9. Zone limite : sortir par le Nether (vrai portail aller et retour) ──
  {
    const N = bot(salva); const r0 = 100;
    const py = Math.floor(L.serverPos(salva).y) + 40; const px = Math.floor(mx) - 30; const pz = Math.floor(mz) - 30;
    L.rcon(`fill ${px - 1} ${py - 1} ${pz - 2} ${px + 2} ${py + 3} ${pz + 2} minecraft:air`, `fill ${px - 1} ${py - 1} ${pz} ${px + 2} ${py + 3} ${pz} minecraft:obsidian`,
      `fill ${px} ${py} ${pz} ${px + 1} ${py + 2} ${pz} minecraft:nether_portal[axis=x]`, `fill ${px - 1} ${py - 1} ${pz - 2} ${px + 2} ${py - 1} ${pz + 2} minecraft:obsidian`);
    L.rcon(`tp ${salva} ${px + 1} ${py} ${pz + 0.5}`);
    const allé = await waitFor(() => L.serverDim(salva) === 'minecraft:the_nether', 20000, 500);
    let fin = null; let revenu = false;
    if (allé) {
      // au Nether, pas de limite : 40 blocs plus loin (= 320 à la surface), un portail de retour
      await sleep(2000);
      console.log('   arrivée au Nether : ' + L.serverPos(salva));
      const nx = Math.floor(L.serverPos(salva).x) + 40; const nz = Math.floor(L.serverPos(salva).z); const ny = 70;
      L.rcon(`execute in minecraft:the_nether run fill ${nx - 2} ${ny - 1} ${nz - 2} ${nx + 3} ${ny + 4} ${nz + 2} minecraft:air`,
        `execute in minecraft:the_nether run fill ${nx - 2} ${ny - 1} ${nz - 2} ${nx + 3} ${ny - 1} ${nz + 2} minecraft:obsidian`,
        `execute in minecraft:the_nether run fill ${nx - 1} ${ny - 1} ${nz} ${nx + 2} ${ny + 3} ${nz} minecraft:obsidian`,
        `execute in minecraft:the_nether run fill ${nx} ${ny} ${nz} ${nx + 1} ${ny + 2} ${nz} minecraft:nether_portal[axis=x]`);
      await sleep(3000); // en vrai, il marche ; ici on le pose devant (la zone n'existe pas dans le Nether)
      L.rcon(`execute in minecraft:the_nether run tp ${salva} ${nx + 1} ${ny} ${nz + 0.5}`);
      // le bot doit « vivre » dans le portail (paquets de mouvement) : quelques petits sauts sur place
      await sleep(1500);
      for (let k = 0; k < 6 && L.serverDim(salva) !== 'minecraft:overworld'; k++) {
        N.setControlState('jump', true); await sleep(400); N.setControlState('jump', false); await sleep(1200);
      }
      revenu = await waitFor(() => L.serverDim(salva) === 'minecraft:overworld', 25000, 500);
      console.log('   retour : ' + L.serverPos(salva) + ' (mairie ' + mx + ' ' + mz + ')');
      await sleep(4000);
      console.log('   4 s plus tard : ' + L.serverPos(salva) + ' ' + bot(salva).actionBars.slice(-2).join(' | '));
      fin = L.serverPos(salva);
    }
    const d = fin ? Math.hypot(fin.x - mx, fin.z - mz) : -1;
    console.log(`   Nether : allé=${allé} retour à ${d.toFixed(0)} blocs de la mairie (zone ${r0})`);
    check(allé && revenu, 'S9-0 un vivant passe au Nether puis revient par un portail (jamais coincé là-bas)', `allé=${allé} revenu=${revenu}`);
    check(!allé || d <= r0 + 5, 'S9-1 zone limite : un vivant ne peut pas sortir de la zone par un aller-retour au Nether', `distance au retour=${d.toFixed(0)} (zone ${r0})`);
    await sleep(3000);
    const d2 = Math.hypot(L.serverPos(salva).x - mx, L.serverPos(salva).z - mz);
    check(!allé || d2 <= r0 + 5, 'S9-2 hors de la zone, il est ramené (ou poussé) vers la mairie', `encore à ${d2.toFixed(0)} blocs`);
    // loin dehors à la surface (réapparition à un lit lointain, portail qui débouche loin…) : ramené dans la zone
    L.rcon(`tp ${salva} ${mx + 160} ${L.serverPos(salva).y + 30} ${mz}`, `effect give ${salva} minecraft:slow_falling 10 0 true`);
    await sleep(3000);
    const d3 = Math.hypot(L.serverPos(salva).x - mx, L.serverPos(salva).z - mz);
    check(d3 <= r0, 'S9-3 un vivant posé à 160 blocs de la mairie (zone 100) est ramené dans la zone en moins de 3 s', `à ${d3.toFixed(0)} blocs ; ${bot(salva).actionBars.slice(-1).join('')}`);
    L.rcon(`tp ${salva} ${mx} ${L.serverPos(salva).y} ${mz}`);
    await G.chezSoi(salva);
  }

  // ── S7. Déconnexion avec un objet du jeu au curseur, puis fin pendant l'absence ──
  const C = bot(voy);
  const avantC = lgPartout(voy);
  const sl = C.inventory.slots.findIndex((it, i) => i >= 9 && it && it.name === 'echo_shard');
  try { await C.clickWindow(sl, 0, 0) } catch (e) { }
  await sleep(500);
  C.quit();
  await sleep(2500);
  check(!/passed/.test(L.rcon('execute if entity @e[type=item,nbt={Item:{id:"minecraft:echo_shard"}}]')), 'S7-1 déconnexion avec une radio au curseur : rien par terre', `objets avant=${avantC}`);
  L.rcon('leqg lg arreter');
  await sleep(3000);

  // ── S8. Fin : tout est rendu ──
  check(/SqB/.test(L.rcon('team list rouge')), 'S8-1 SqB retrouve son équipe « rouge »', L.rcon('team list rouge').trim());
  check(!/has [1-9]\d* member/.test(L.rcon('team list leqg_lg')), 'S8-2 équipe leqg_lg vide ou retirée');
  await waitFor(() => !(X.teams && X.teams.leqg_lg), 4000);
  check(!(X.teams && X.teams.leqg_lg && Object.keys(X.teams.leqg_lg.membersMap || {}).length), 'S8-3 le tableau du joueur hors partie n\'a plus l\'équipe leqg_lg', equipe(X));
  await G.aller(bot(vil), mx + 4, mz + 6); await G.aller(Q, mx + 3, mz + 3);
  await sleep(2000);
  check(voitEntite(bot(vil), quit), 'S8-4 fin : le parti redevient visible pour tous');
  n0 = X.inbox.length; Q.chat('apres-fin-sq'); await sleep(1500);
  check(X.inbox.slice(n0).join(' ').includes('apres-fin-sq'), 'S8-5 fin : le chat du parti est rendu');
  for (const n of NOMS.filter((x) => x !== voy)) {
    const pr2 = portee(n);
    check(pr2[0] > 0 && pr2[1] > 0 && lgPartout(n) === 0, `S8-6 ${n} : barre de repérage rendue, aucun objet du jeu (inventaire, coffre de l'Ender)`, `${pr2.join('/')} objets=${lgPartout(n)}`);
  }
  await G.connecter(voy);
  await sleep(3000);
  check(lgPartout(voy) === 0 && portee(voy)[0] > 0, 'S8-7 parti hors ligne à la fin (radio au curseur) : objets retirés et repérage normal à la reconnexion', `objets=${lgPartout(voy)} portée=${portee(voy).join('/')}`);

  // copies « après » : seule la mort réelle du Chasseur change sa survie (inventaire dans la tombe GravesX)
  soigner(); await sleep(1500);
  L.rcon('save-all flush'); await sleep(2500);
  for (const n of [...NOMS, DEHORS]) {
    dump(n, 'apres');
    if (n === chas) continue;
    // le loup et sa victime des essais S4 : casque abîmé par les vrais dégâts, effets et recettes des objets donnés
    const d = diff(n, n === loup || n === vil ? ['ActiveEffects', 'active_effects', 'equipment', 'recipeBook'] : []);
    check(d === '', `S8-8 ${n} (${roles[n] || 'hors partie'}) : survie identique (NBT)`, d.replace(/\s+/g, ' ').slice(0, 300));
    const p1 = progres(n);
    // le Salvateur est passé par le Nether (S9) : ses progrès du Nether sont normaux
    const k0 = Object.keys(avantProgres[n] || {}); const k1 = Object.keys(p1 || {}).filter((k) => n !== salva || !/nether/.test(k));
    if (n !== loup) check(JSON.stringify(k0.sort()) === JSON.stringify(k1.sort()), `S8-9 ${n} : progrès identiques`, k1.filter((k) => !k0.includes(k)).join(', '));
  }
  check(G.erreurs(DIR).length === 0, 'S8-10 aucune erreur dans le journal', G.erreurs(DIR).slice(0, 2).join(' | '));
  for (const n of Object.keys(G.bots)) { try { G.bots[n].quit() } catch (e) { } }
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
