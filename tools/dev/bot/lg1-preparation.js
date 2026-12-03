// Banc LG1 du Loup-Garou (2.4.0, docs/dev/LOUP-GAROU.md § 14) : déclarations des lieux (Surface seulement, écarts,
// entrée devant la porte, mairie), refus de lancement avec les bons messages, distribution secrète (chacun ne voit que
// sa carte, rien dans le journal du serveur avant la fin), objets du jeu donnés puis retirés partout (fin, /lg quitter,
// reconnexion), inventaire plein (objets en attente), distribution repoussée à l'aube.
// Usage (serveur neuf, aucun bot op) : PORT=25691 RCON=25791 node lg1-preparation.js <dossier-serveur>
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');
const DIR = process.argv[2];
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan', 'LgEli', 'LgFlo'];
// autour du point d'apparition (tronçons chargés : les téléportations lointaines désynchronisent les bots)
let MAIRIE = [0, 0];
const DECALAGES = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40], LgEli: [40, 40], LgFlo: [-40, -40] };
const MAISONS = {};
const bots = {};

const dernier = (b) => b.inbox.slice(-1)[0] || '';
const depuis = (b, n) => b.inbox.slice(n).join(' | ');
async function cmd (b, c, ms = 900) { const n = b.inbox.length; b.chat(c); await sleep(ms); return depuis(b, n); }
async function attendreTexte (b, n, re, ms = 6000) { await waitFor(() => re.test(depuis(b, n)), ms); return depuis(b, n); }
const objets = (b) => b.inventory.items().map((i) => i.name).sort();
const log = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');

async function connecter (nom) {
  const b = L.createBot(nom);
  b.titres = [];
  b.on('title', (t) => b.titres.push(typeof t === 'string' ? t : JSON.stringify(t)));
  b._client.on('set_title_subtitle', (d) => b.titres.push(JSON.stringify(d.text)));
  b._client.on('set_title_text', (d) => b.titres.push(JSON.stringify(d.text)));
  await L.waitSpawn(b);
  bots[nom] = b;
  return b;
}

// tpGround a besoin d'un tronçon chargé (« positioned over ») : on passe d'abord en hauteur au-dessus du point
async function aller (b, x, z) {
  for (let essai = 0; essai < 3; essai++) {
    await L.tpGround(b, x, z);
    const p = L.serverPos(b.username);
    if (p && Math.abs(p.x - x) < 2 && Math.abs(p.z - z) < 2) return;
    await sleep(1000);
  }
  console.log(`   (téléportation de ${b.username} vers ${x} ${z} incertaine)`);
}

async function chezSoi (nom, dx = 0, dz = 0) {
  const [x, z] = MAISONS[nom];
  await aller(bots[nom], x + dx, z + dz);
}

(async () => {
  L.rcon('gamerule doDaylightCycle false', 'time set 1000', 'difficulty peaceful', 'gamerule doMobSpawning false');
  for (const n of NOMS) { await connecter(n); }
  const sp = L.serverPos('LgAlex');
  MAIRIE = [Math.round(sp.x) + 0.5, Math.round(sp.z) + 0.5];
  for (const n of NOMS) MAISONS[n] = [MAIRIE[0] + DECALAGES[n][0], MAIRIE[1] + DECALAGES[n][1]];
  await sleep(1500);
  const A = bots.LgAlex; const B = bots.LgBea; const C = bots.LgCam; const D = bots.LgDan; const E = bots.LgEli; const F = bots.LgFlo;

  // ── 1. Déclarations ──
  L.rcon('execute in minecraft:the_nether run tp LgAlex 0 100 0');
  await sleep(1500);
  let r = await cmd(A, '/maison');
  check(/Ta maison se déclare à la Surface/.test(r), 'LG1-1 /maison refusée dans le Nether', r);
  await chezSoi('LgAlex');
  r = await cmd(A, '/entree');
  check(/Déclare d'abord ta maison/.test(r), 'LG1-2 /entree avant /maison : refusée', r);
  r = await cmd(A, '/maison');
  check(/Ta maison est ici/.test(r) && /devant ta porte/.test(r), 'LG1-3 /maison acceptée (puis rappel de /entree)', r);
  await aller(B, MAISONS.LgAlex[0] + 10, MAISONS.LgAlex[1]);
  r = await cmd(B, '/maison');
  check(/Trop près de la maison de LgAlex \(1\d blocs\) : il faut au moins 16 blocs/.test(r), 'LG1-4 maison trop près d\'une autre : refusée', r);
  await chezSoi('LgAlex', 30, 0);
  r = await cmd(A, '/entree');
  check(/Trop loin de ta maison \(30 blocs\)/.test(r), 'LG1-5 entrée à 30 blocs : refusée', r);
  await chezSoi('LgAlex', 6, 0);
  r = await cmd(A, '/entree');
  check(/L'entrée de ta maison est ici/.test(r), 'LG1-6 /entree devant la porte : acceptée', r);
  // la mairie : posée par un joueur (pas op) ; un autre ne peut pas la déplacer
  await aller(B, MAIRIE[0], MAIRIE[1]);
  r = await cmd(B, '/mairie');
  check(/La mairie est ici/.test(r), 'LG1-7 /mairie posée par un joueur', r);
  await chezSoi('LgCam');
  r = await cmd(C, '/mairie');
  check(/La mairie existe déjà/.test(r), 'LG1-8 /mairie déjà posée : un autre joueur ne la déplace pas', r);
  r = await cmd(C, '/lg rejoindre');
  check(/Aucune partie en préparation/.test(r), 'LG1-9 /lg rejoindre sans partie : refus clair', r);

  // ── 2. Création et inscriptions ──
  let nB = B.inbox.length;
  r = await cmd(A, '/lg creer normal', 1500);
  check(/Tu es inscrit à la partie/.test(r), 'LG1-10 /lg creer : l\'hôte (qui a sa maison) est inscrit', r);
  check(/prépare une partie de Loup-Garou \(mode Normal\)/.test(depuis(B, nB)), 'LG1-11 annonce à tout le serveur', depuis(B, nB));
  await waitFor(() => A.currentWindow, 3000);
  check(A.currentWindow && /préparation/.test(JSON.stringify(A.currentWindow.title)), 'LG1-12 le menu de préparation s\'ouvre', A.currentWindow && JSON.stringify(A.currentWindow.title));
  if (A.currentWindow) A.closeWindow(A.currentWindow);
  r = await cmd(A, '/lg creer');
  check(/Une partie existe déjà/.test(r), 'LG1-13 une seule partie à la fois', r);
  await chezSoi('LgBea');
  r = await cmd(B, '/lg rejoindre');
  check(/Il te faut une maison/.test(r), 'LG1-14 rejoindre sans maison : refusé', r);
  r = await cmd(B, '/maison');
  await chezSoi('LgBea', 0, 7);
  r += await cmd(B, '/entree');
  r += await cmd(B, '/lg rejoindre');
  check(/Tu es inscrit/.test(r), 'LG1-15 rejoindre avec maison et entrée', r);
  r = await cmd(A, '/lg lancer');
  check(/Il faut au moins 4 joueurs \(2 joueurs inscrits\)/.test(r), 'LG1-16 lancer à 2 : refusé (au moins 4 joueurs)', r);
  r = await cmd(B, '/lg lancer');
  check(/Seul l'organisateur de la partie \(LgAlex\)/.test(r), 'LG1-17 lancer par un autre que l\'organisateur : refusé', r);
  // Cam, Dan, Eli, Flo : maison et entrée (Flo oublie son entrée)
  for (const n of ['LgCam', 'LgDan', 'LgEli', 'LgFlo']) {
    await chezSoi(n);
    await cmd(bots[n], '/maison', 600);
    if (n !== 'LgFlo') { await chezSoi(n, -6, 0); await cmd(bots[n], '/entree', 600); }
  }
  // Eli part aux mini-jeux avant de rejoindre : refusé
  E.chat('/minijeux');
  await waitFor(() => L.serverDim('LgEli') === 'leqg:minijeux', 20000, 300);
  r = await cmd(E, '/lg rejoindre');
  check(/Reviens d'abord en survie/.test(r), 'LG1-18 rejoindre depuis les mini-jeux : refusé', r);
  E.chat('/survie');
  await waitFor(() => L.serverDim('LgEli') === 'minecraft:overworld', 20000, 300);
  await sleep(1500);
  for (const n of ['LgCam', 'LgDan', 'LgEli', 'LgFlo']) await cmd(bots[n], '/lg rejoindre', 600);
  r = await cmd(F, '/lg rejoindre');
  check(/déjà inscrit/.test(r), 'LG1-19 rejoindre deux fois : « déjà inscrit »', r);
  // Dan se déconnecte
  D.quit(); await sleep(1500);
  r = await cmd(A, '/lg lancer', 1200);
  check(/LgDan n'est pas connecté/.test(r), 'LG1-20 refus : un inscrit déconnecté', r);
  check(/Il manque l'entrée de LgFlo/.test(r), 'LG1-21 refus : entrée manquante, avec le pseudo', r);
  await connecter('LgDan');
  const D2 = bots.LgDan;
  await chezSoi('LgFlo', 0, -6); await cmd(F, '/entree');
  r = await cmd(A, '/lg maisons');
  check(/LgBea/.test(r) && /Mairie/.test(r) && /blocs/.test(r), 'LG1-22 /lg maisons : distances et directions', r);
  r = await cmd(A, '/lg etat');
  check(/en préparation, mode Normal \(6 joueurs inscrits\)/.test(r) && /Loup-Garou, Voyante, Salvateur, Sorcière, Chasseur, Villageois/.test(r),
    'LG1-23 /lg etat : 6 inscrits, composition Normal à 6 (choix du propriétaire)', r);

  // ── 3. Lancement le matin : distribution tout de suite ──
  for (const n of NOMS) bots[n].titres = [];
  const avant = Object.fromEntries(NOMS.map((n) => [n, bots[n].inbox.length]));
  r = await cmd(A, '/lg lancer', 3000);
  const cartes = {};
  for (const n of NOMS) {
    const t = depuis(bots[n], avant[n]);
    const m = t.match(/Tu es (un Loup-Garou|la Voyante|le Salvateur|la Sorcière|le Chasseur|un Villageois)\./g) || [];
    cartes[n] = m;
  }
  check(NOMS.every((n) => cartes[n].length === 1), 'LG1-24 chacun reçoit exactement une carte (la sienne)', JSON.stringify(cartes));
  const roles = NOMS.map((n) => (cartes[n][0] || '').replace(/^Tu es /, '').replace(/\.$/, '')).sort();
  check(JSON.stringify(roles) === JSON.stringify(['la Sorcière', 'la Voyante', 'le Chasseur', 'le Salvateur', 'un Loup-Garou', 'un Villageois']),
    'LG1-25 la composition distribuée est celle du mode Normal à 6', roles.join(', '));
  check(NOMS.every((n) => bots[n].titres.some((t) => /Tu es/.test(t))), 'LG1-26 titre privé « Tu es… » pour chacun', NOMS.map((n) => bots[n].titres.length).join(','));
  await sleep(1500);
  const roleDe = Object.fromEntries(NOMS.map((n) => [n, (cartes[n][0] || '')]));
  const loup = NOMS.find((n) => /Loup-Garou/.test(roleDe[n]));
  const sorciere = NOMS.find((n) => /Sorcière/.test(roleDe[n]));
  const voyante = NOMS.find((n) => /Voyante/.test(roleDe[n]));
  const villageois = NOMS.find((n) => /Villageois/.test(roleDe[n]));
  check(/Tu es le seul loup/.test(depuis(bots[loup], avant[loup])), 'LG1-27 le loup (seul) le sait', loup);
  check(JSON.stringify(objets(bots[loup])) === JSON.stringify(['echo_shard', 'iron_sword', 'red_dye']), 'LG1-28 le loup reçoit ses griffes, la radio du village et celle des loups (rouge)', objets(bots[loup]).join(','));
  check(JSON.stringify(objets(bots[sorciere])) === JSON.stringify(['echo_shard', 'potion', 'potion']), 'LG1-29 la Sorcière reçoit ses deux potions et la radio', objets(bots[sorciere]).join(','));
  check(objets(bots[voyante]).includes('spyglass'), 'LG1-30 la Voyante reçoit sa longue-vue', objets(bots[voyante]).join(','));
  check(JSON.stringify(objets(bots[villageois])) === JSON.stringify(['echo_shard']), 'LG1-31 le villageois reçoit seulement la radio du village', objets(bots[villageois]).join(','));
  // 2.5.3 : la radio de la meute est rouge (colorant rouge, talkie rouge du pack) ; le voyant s'allume quand le canal
  // marche (le jour : les deux radios du loup ; celle du village pour tous)
  // (« data get … Inventory » abrège les composants : on lit le modèle de chaque radio directement)
  const modele = (n, id) => (L.rcon(`data get entity ${n} Inventory[{id:"minecraft:${id}"}].components."minecraft:custom_model_data".strings[0]`)
    .match(/"(leqg:[a-z_]+)"/) || [])[1] || null;
  await waitFor(() => modele(loup, 'red_dye') === 'leqg:talkie_meute_allume' && modele(villageois, 'echo_shard') === 'leqg:talkie_allume', 5000);
  check(modele(loup, 'red_dye') === 'leqg:talkie_meute_allume',
    'LG1-31b radio des loups : colorant rouge, modèle « leqg:talkie_meute_allume » (talkie rouge allumé)', String(modele(loup, 'red_dye')));
  check(modele(loup, 'echo_shard') === 'leqg:talkie_allume' && modele(villageois, 'echo_shard') === 'leqg:talkie_allume'
    && modele(villageois, 'red_dye') === null,
  'LG1-31c radio du village : talkie normal allumé le jour ; le villageois n\'a pas de radio rouge',
  `${modele(loup, 'echo_shard')} / ${modele(villageois, 'echo_shard')} / ${modele(villageois, 'red_dye')}`);
  const lg = log();
  check(!/Tu es (un|la|le) /.test(lg) && !/Rôles :/.test(lg), 'LG1-32 aucun rôle dans le journal du serveur avant la fin');
  const partieYml = fs.readFileSync(path.join(DIR, 'plugins/LEQG/loupgarou/partie.yml'), 'utf8');
  check(/etat: EN_COURS/.test(partieYml) && /role: /.test(partieYml) && /type: objets/.test(partieYml), 'LG1-33 partie.yml écrit (en cours, rôles, journal des objets)');
  r = await cmd(bots[voyante], '/lg role');
  check(/Tu es la Voyante/.test(r) && /seulement son camp/.test(r), 'LG1-34 /lg role rappelle la carte (Voyante : le camp en Normal)', r);
  r = await cmd(bots[villageois], '/lg rejoindre');
  check(/déjà commencé|déjà inscrit/.test(r), 'LG1-35 rejoindre une partie lancée : refusé', r);
  r = await cmd(bots[villageois], '/maison');
  check(/Pendant la partie, les maisons ne bougent plus/.test(r), 'LG1-36 maison verrouillée pendant la partie', r);
  // un vivant abandonne : carte retournée à tous, objets rendus
  const quitte = NOMS.find((n) => n !== loup && n !== 'LgAlex');
  const nA = A.inbox.length;
  r = await cmd(bots[quitte], '/lg quitter', 1500);
  check(/Tu as quitté la partie/.test(r) && objets(bots[quitte]).length === 0, 'LG1-37 /lg quitter : objets du jeu rendus', objets(bots[quitte]).join(','));
  check(new RegExp(quitte + ' a quitté le village\\. C\'était ').test(depuis(A, nA)), 'LG1-38 les autres apprennent qui est parti et son rôle', depuis(A, nA));
  // Dan se déconnecte, la partie s'arrête : ses objets lui sont retirés à la reconnexion
  const horsLigne = NOMS.find((n) => n !== quitte && n !== 'LgAlex' && objets(bots[n]).length > 0);
  bots[horsLigne].quit(); await sleep(1500);
  const nFin = A.inbox.length;
  r = L.rcon('leqg lg arreter');
  await sleep(1500);
  check(/Fin de la partie/.test(depuis(A, nFin)) && /était/.test(depuis(A, nFin)), 'LG1-39 fin : les cartes sont retournées à tous', depuis(A, nFin).slice(0, 300));
  check(NOMS.filter((n) => n !== horsLigne).every((n) => objets(bots[n]).length === 0), 'LG1-40 fin : objets du jeu retirés aux connectés',
    NOMS.filter((n) => n !== horsLigne).map((n) => n + ':' + objets(bots[n]).join('/')).join(' '));
  check(/Rôles : /.test(log()), 'LG1-41 les rôles entrent dans le journal du serveur à la fin seulement');
  const hist = fs.readdirSync(path.join(DIR, 'plugins/LEQG/loupgarou/historique'));
  check(hist.length === 1 && !fs.existsSync(path.join(DIR, 'plugins/LEQG/loupgarou/partie.yml')), 'LG1-42 partie archivée dans loupgarou/historique', hist.join(','));
  await connecter(horsLigne);
  const nH = bots[horsLigne].inbox.length;
  await waitFor(() => objets(bots[horsLigne]).length === 0, 4000);
  check(objets(bots[horsLigne]).length === 0 && /tes objets du jeu ont été rendus/.test(depuis(bots[horsLigne], nH)), 'LG1-43 reconnexion après la fin : objets retirés', objets(bots[horsLigne]).join(','));

  // ── 4. Lancement l'après-midi : distribution à l'aube ; inventaire plein ──
  L.rcon('time set 8000');
  await cmd(A, '/lg creer simple', 1200);
  if (A.currentWindow) A.closeWindow(A.currentWindow);
  for (const n of NOMS.filter((x) => x !== 'LgAlex')) await cmd(bots[n], '/lg rejoindre', 500);
  // Bea a l'inventaire plein
  for (let i = 0; i < 36; i++) L.rcon(`item replace entity LgBea container.${i} with dirt 64`);
  await sleep(800);
  for (const n of NOMS) bots[n].titres = [];
  const av2 = Object.fromEntries(NOMS.map((n) => [n, bots[n].inbox.length]));
  r = await cmd(A, '/lg lancer', 1500);
  check(/La partie est lancée/.test(r) && /au lever du soleil/.test(r), 'LG1-44 lancée l\'après-midi : rôles au lever du soleil', r);
  check(NOMS.every((n) => !/Tu es (un|la|le) /.test(depuis(bots[n], av2[n]))), 'LG1-45 pas de carte avant l\'aube');
  L.rcon('time add 16100');
  await sleep(4000);
  const roles2 = NOMS.map((n) => ((depuis(bots[n], av2[n]).match(/Tu es (un Loup-Garou|la Voyante|le Chasseur|un Villageois)\./) || [])[1] || '?')).sort();
  check(JSON.stringify(roles2) === JSON.stringify(['la Voyante', 'le Chasseur', 'un Loup-Garou', 'un Villageois', 'un Villageois', 'un Villageois']),
    'LG1-46 à l\'aube : distribution du mode Simple à 6', roles2.join(', '));
  const B2 = bots.LgBea;
  const tB = depuis(B2, av2.LgBea);
  check(/objets? du jeu t.attend/.test(tB) && !objets(B2).some((x) => x !== 'dirt'), 'LG1-47 inventaire plein : objets mis en attente, avec un message', tB.slice(-200));
  L.rcon('item replace entity LgBea container.5 with air');
  await waitFor(() => objets(B2).includes('echo_shard'), 5000);
  check(objets(B2).includes('echo_shard'), 'LG1-48 une case libérée : les objets arrivent tout seuls', objets(B2).filter((x) => x !== 'dirt').join(','));
  r = L.rcon('leqg lg etat');
  check(/jour 1/.test(r) && /6 vivants/.test(r), 'LG1-49 /leqg lg etat (console) : jour 1, 6 vivants', r.trim().slice(0, 200));
  r = L.rcon('leqg diag');
  check(/Loup-Garou : jour 1/.test(r) && /Mairie : /.test(r), 'LG1-50 leqg diag : ligne du Loup-Garou', '');
  // 2.5.3 : la nuit, la radio du village s'éteint (le village dort), celle de la meute reste allumée
  const loup2 = NOMS.find((n) => objets(bots[n]).includes('red_dye'));
  const vill2 = NOMS.find((n) => !objets(bots[n]).includes('red_dye') && objets(bots[n]).includes('echo_shard'));
  L.rcon('time set 18000');
  const modele2 = (n, id) => (L.rcon(`data get entity ${n} Inventory[{id:"minecraft:${id}"}].components."minecraft:custom_model_data".strings[0]`)
    .match(/"(leqg:[a-z_]+)"/) || [])[1] || null;
  await waitFor(() => modele2(vill2, 'echo_shard') === 'leqg:talkie', 6000, 500);
  const nuit = [modele2(vill2, 'echo_shard'), modele2(loup2, 'echo_shard'), modele2(loup2, 'red_dye')];
  check(nuit[0] === 'leqg:talkie' && nuit[1] === 'leqg:talkie' && nuit[2] === 'leqg:talkie_meute_allume',
    'LG1-50b la nuit : radio du village éteinte (villageois et loup), radio rouge de la meute allumée', nuit.join(' / '));
  L.rcon('leqg lg arreter');
  await sleep(1500);
  check(NOMS.every((n) => !objets(bots[n]).some((x) => ['echo_shard', 'red_dye', 'iron_sword', 'spyglass', 'bow', 'potion', 'shield', 'heart_of_the_sea'].includes(x))), 'LG1-51 deuxième fin : plus aucun objet du jeu');
  const erreurs = require('./lg-lib').erreurs(DIR);
  check(erreurs.length === 0, 'LG1-52 aucune erreur dans le journal', erreurs.slice(0, 2).join(' | '));
  for (const n of NOMS) bots[n].quit();
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
