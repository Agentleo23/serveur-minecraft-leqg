// Menu admin (/leqg menu, /admin) et redémarrage programmé (leqg redemarrer), en jeu.
//   PORT=… RCON=… node admin-menu.js menu          → tous les menus et leurs actions (le serveur reste allumé)
//   PORT=… RCON=… node admin-menu.js redemarrage   → compte à rebours jusqu'au bout : LE SERVEUR S'ARRÊTE
// Bots : AdminBot (op), Ami1 (joueur ordinaire), Ami2 (banni puis gracié). Chaque action est vérifiée par RCON et
// par les messages reçus ; aucun objet ne sort d'un menu (clic, clic maj, touche de la barre d'objets).
const { rcon, check, summary, createBot, waitSpawn, waitFor, sleep, serverPos } = require('./bot-lib');

const phase = process.argv[2] || 'menu';
const txt = (o) => JSON.stringify(o || {});
/** Le texte d'un écran de déconnexion (2.4.1) : tous les « text » bout à bout. */
function plat (o) {
  if (o == null) return '';
  if (typeof o === 'string') { try { return plat(JSON.parse(o)); } catch (e) { return o; } }
  if (Array.isArray(o)) return o.map(plat).join('');
  if (typeof o === 'object') {
    if (o.type && o.value !== undefined && o.text === undefined) return plat(o.value);
    return (o.text !== undefined ? plat(o.text) : '') + (o[''] !== undefined ? plat(o['']) : '')
      + (o.translate !== undefined ? `[${o.translate}]` : '') + (o.extra ? plat(o.extra) : '');
  }
  return String(o);
}
const has = (bot, re) => bot.inbox.some((m) => re.test(m));
const clearInbox = (...bots) => bots.forEach((b) => { b.inbox.length = 0 });

/** Attend la prochaine fenêtre ouverte après action(). */
async function nextWindow (bot, action, timeout = 4000) {
  const p = new Promise((res) => bot.once('windowOpen', res));
  await action();
  return Promise.race([p, sleep(timeout).then(() => null)]);
}

const slotText = (w, i) => (w && w.slots[i] ? w.slots[i].name + ' ' + txt(w.slots[i].nbt) : '');
const title = (w) => (w ? txt(w.title) : '');

async function click (bot, slot, button = 0, mode = 0) {
  await bot.clickWindow(slot, button, mode).catch(() => {});
  await sleep(450);
}

async function menuPhase () {
  rcon('op AdminBot', 'deop Ami1', 'deop Ami2', 'whitelist off', 'whitelist remove Ami1', 'whitelist remove Ami2',
    'difficulty normal', 'weather clear');
  const admin = createBot('AdminBot'); await waitSpawn(admin);
  const ami = createBot('Ami1'); await waitSpawn(ami);
  const ami2 = createBot('Ami2'); await waitSpawn(ami2);
  await sleep(1500);
  // une dalle de verre en hauteur (ni eau, ni monstres) ; l'admin ne peut pas mourir
  rcon('fill -12 200 -12 12 200 12 minecraft:glass', 'tp AdminBot 0 201 0', 'tp Ami1 6 201 6', 'tp Ami2 -6 201 -6',
    'effect give AdminBot minecraft:resistance 900 4 true', 'effect give @a minecraft:slow_falling 900 0 true');
  await sleep(1500);

  // ── console et joueur sans permission ──
  check('console : leqg menu explique qu\'il s\'ouvre en jeu', /s'ouvre en jeu : \/leqg menu \(ou \/admin\)/.test(rcon('leqg menu')));
  clearInbox(ami);
  ami.chat('/leqg menu'); await sleep(800);
  check('/leqg menu (non op) : pas la permission', has(ami, /Tu n'as pas la permission/), ami.inbox.join(' | '));
  const wNo = await nextWindow(ami, () => ami.chat('/admin'), 1500);
  check('/admin (non op) : aucun menu', !wNo);

  // ── menu principal ──
  let w = await nextWindow(admin, () => admin.chat('/admin'));
  check('/admin (op) : menu principal', /Menu admin/.test(title(w)), title(w));
  check('principal : Joueurs, Serveur, Monde, Liste blanche, écoute, fermer',
    /Joueurs/.test(slotText(w, 10)) && /Serveur/.test(slotText(w, 12)) && /Monde/.test(slotText(w, 14)) &&
    /Liste blanche/.test(slotText(w, 16)) && /Mode écoute/.test(slotText(w, 22)) && /Fermer/.test(slotText(w, 26)),
    [10, 12, 14, 16, 22, 26].map((i) => slotText(w, i).slice(0, 60)).join(' / '));
  check('principal : « 3 joueurs en ligne »', /3 joueurs en ligne/.test(slotText(w, 10)), slotText(w, 10));
  check('principal : Chunky présent → « pré-génération (Chunky) »', /pré-génération \(Chunky\)/.test(slotText(w, 14)));

  // rien ne sort du menu : clic, clic maj, touche 1
  const before = admin.inventory.items().length;
  await click(admin, 0, 0, 1); // clic maj (case vide)
  await click(admin, 0, 0, 2); // touche de la barre d'objets
  await sleep(500);
  check('principal : clic maj et touche 1 ne prennent rien', admin.inventory.items().length === before && !admin.inventory.selectedItem,
    admin.inventory.items().map((i) => i.name).join(','));

  // écoute (passe par /ecoute)
  clearInbox(admin);
  await click(admin, 22);
  await waitFor(() => has(admin, /Écoute activée : tout le serveur/), 3000);
  check('écoute : bouton → « Écoute activée : tout le serveur »', has(admin, /Écoute activée : tout le serveur/), admin.inbox.join(' | '));
  check('écoute : le bouton brille et dit « tout le serveur »', /tout le serveur/.test(slotText(admin.currentWindow, 22)));
  clearInbox(admin);
  await click(admin, 22);
  await waitFor(() => has(admin, /Écoute désactivée/), 3000);
  check('écoute : second clic → désactivée', has(admin, /Écoute désactivée/), admin.inbox.join(' | '));

  // ── joueurs ──
  w = await nextWindow(admin, () => click(admin, 10));
  check('Joueurs : menu ouvert', /Joueurs/.test(title(w)), title(w));
  let amiSlot = -1;
  for (let i = 0; i < 45; i++) if (/Ami1/.test(slotText(w, i))) amiSlot = i;
  check('Joueurs : tête d\'Ami1 avec mode de jeu, vie, position', amiSlot >= 0 && /Mode de jeu/.test(slotText(w, amiSlot)) &&
    /Position/.test(slotText(w, amiSlot)), slotText(w, amiSlot).slice(0, 200));
  w = await nextWindow(admin, () => click(admin, amiSlot));
  check('menu d\'Ami1 ouvert', /Ami1/.test(title(w)), title(w));

  // mode de jeu
  clearInbox(ami, admin);
  await click(admin, 20);
  await sleep(500);
  check('mode Créatif : appliqué', /playerGameType: 1|: 1$/.test(rcon('data get entity Ami1 playerGameType').trim()), rcon('data get entity Ami1 playerGameType'));
  check('mode Créatif : Ami1 prévenu, admin confirmé', has(ami, /t'a mis en mode Créatif/) && has(admin, /Ami1 est en mode Créatif/),
    ami.inbox.concat(admin.inbox).join(' | '));
  await click(admin, 19);
  check('mode Survie : de retour', /: 0$/.test(rcon('data get entity Ami1 playerGameType').trim()));

  // soigner et nourrir
  rcon('damage Ami1 7 minecraft:generic', 'effect give Ami1 minecraft:hunger 3 200 true');
  await sleep(3500);
  clearInbox(ami, admin);
  await click(admin, 13);
  const hp = parseFloat((rcon('data get entity Ami1 Health').match(/: ([\d.]+)f/) || [])[1]);
  const food = parseInt((rcon('data get entity Ami1 foodLevel').match(/: (\d+)/) || [])[1]);
  check('soigner et nourrir : vie 20, faim 20', hp === 20 && food === 20, `vie ${hp}, faim ${food}`);
  check('soigner : Ami1 prévenu', has(ami, /t'a soigné et nourri/), ami.inbox.join(' | '));

  // effets
  rcon('effect give Ami1 minecraft:speed 120 1', 'effect give Ami1 minecraft:jump_boost 120 1');
  await sleep(500);
  w = admin.currentWindow;
  await click(admin, 44); // actualiser
  check('effets : « 3 effets en cours » (chute lente du banc, vitesse, saut)', /3 effets en cours/.test(slotText(admin.currentWindow, 14)), slotText(admin.currentWindow, 14).slice(0, 160));
  clearInbox(admin);
  await click(admin, 14);
  check('effets : retirés (« 3 effets retirés »)', has(admin, /3 effets retirés/) && !/speed/.test(rcon('data get entity Ami1 active_effects')),
    admin.inbox.join(' | '));

  // inventaire en lecture seule
  rcon('clear Ami1', 'give Ami1 minecraft:diamond 5', 'item replace entity Ami1 armor.head with minecraft:iron_helmet',
    'item replace entity Ami1 weapon.offhand with minecraft:shield');
  await sleep(500);
  w = await nextWindow(admin, () => click(admin, 15));
  check('inventaire : vue ouverte', /Inventaire de Ami1/.test(title(w)) && /Lecture seule/.test(slotText(w, 44)), title(w));
  check('inventaire : diamants (barre), casque, bouclier', w && w.slots[27] && w.slots[27].name === 'diamond' && w.slots[27].count === 5 &&
    w.slots[36] && w.slots[36].name === 'iron_helmet' && w.slots[40] && w.slots[40].name === 'shield',
    [27, 36, 40].map((i) => slotText(w, i).slice(0, 30)).join(' / '));
  check('inventaire : armure vide affichée « Plastron : rien »', /Plastron : rien/.test(slotText(w, 37)));
  await click(admin, 27, 0, 0); // prendre
  await click(admin, 27, 0, 1); // clic maj
  await click(admin, 27, 0, 2); // touche 1
  await sleep(800);
  const adminDiamonds = admin.inventory.items().filter((i) => i.name === 'diamond').length;
  check('inventaire : rien n\'est pris (clic, clic maj, touche 1)', adminDiamonds === 0 && !admin.inventory.selectedItem &&
    /Found 5 matching/.test(rcon('clear Ami1 minecraft:diamond 0')), `admin : ${adminDiamonds} ; Ami1 : ${rcon('clear Ami1 minecraft:diamond 0').trim()}`);
  w = await nextWindow(admin, () => click(admin, 45));
  check('inventaire : Retour → menu d\'Ami1', /Ami1/.test(title(w)) && !/Inventaire/.test(title(w)), title(w));

  // coffre de l'Ender
  rcon('item replace entity Ami1 enderchest.0 with minecraft:emerald 3');
  w = await nextWindow(admin, () => click(admin, 16));
  check('coffre de l\'Ender : vue avec les émeraudes', /Coffre de l'Ender de Ami1/.test(title(w)) && w.slots[0] && w.slots[0].name === 'emerald' &&
    w.slots[0].count === 3, title(w) + ' ' + slotText(w, 0).slice(0, 40));
  await click(admin, 0, 0, 1);
  await sleep(500);
  check('coffre de l\'Ender : rien n\'est pris', admin.inventory.items().filter((i) => i.name === 'emerald').length === 0 &&
    /emerald/.test(rcon('data get entity Ami1 EnderItems')) && /count: 3/.test(rcon('data get entity Ami1 EnderItems')), rcon('data get entity Ami1 EnderItems'));
  w = await nextWindow(admin, () => click(admin, 27));

  // téléportations
  clearInbox(ami, admin);
  await click(admin, 10);
  await sleep(800);
  let pa = serverPos('AdminBot'); let pb = serverPos('Ami1');
  check('aller vers Ami1 : à côté de lui', pa && pb && pa.distanceTo(pb) < 2, `${pa} / ${pb}`);
  rcon('tp Ami1 -8 201 8');
  await sleep(800);
  await click(admin, 11);
  await sleep(800);
  pa = serverPos('AdminBot'); pb = serverPos('Ami1');
  check('faire venir Ami1 : près de l\'admin, et prévenu', pa && pb && pa.distanceTo(pb) < 2 && has(ami, /t'a fait venir/), `${pa} / ${pb}`);

  // mute (passe par /mute) puis démute
  clearInbox(ami, admin);
  await click(admin, 28);
  await sleep(800);
  check('muter 10 minutes : Ami1 muet', /1 muet/.test(rcon('leqg info')) && has(ami, /muet/i), ami.inbox.join(' | '));
  check('muter : le bouton devient « Rendre la parole »', /Rendre la parole/.test(slotText(admin.currentWindow, 28)));
  clearInbox(ami, admin);
  await click(admin, 28);
  await sleep(800);
  check('rendre la parole : plus muet', /0 muet/.test(rcon('leqg info')), rcon('leqg info'));

  // sur soi-même : refusé
  w = await nextWindow(admin, () => click(admin, 36));
  let selfSlot = -1;
  for (let i = 0; i < 45; i++) if (/AdminBot/.test(slotText(w, i))) selfSlot = i;
  w = await nextWindow(admin, () => click(admin, selfSlot));
  clearInbox(admin);
  await click(admin, 32);
  check('expulser soi-même : refusé', has(admin, /C'est toi/), admin.inbox.join(' | '));
  w = await nextWindow(admin, () => click(admin, 36));

  // expulser Ami1 (2.4.1 : choix de la raison, écran aux couleurs du QG)
  for (let i = 0; i < 45; i++) if (/Ami1/.test(slotText(w, i))) amiSlot = i;
  w = await nextWindow(admin, () => click(admin, amiSlot));
  w = await nextWindow(admin, () => click(admin, 32));
  check('expulser : choix de la raison', /Expulser Ami1/.test(title(w)) && /Insultes/.test(slotText(w, 9)) && /Sans raison/.test(slotText(w, 17)), title(w));
  w = await nextWindow(admin, () => click(admin, 18));
  check('expulser → Retour : menu d\'Ami1, rien de fait', /Ami1/.test(title(w)) && ami.entity && !!ami.player, title(w));
  let kickReason = null;
  ami.once('kicked', (r) => { kickReason = plat(r) });
  w = await nextWindow(admin, () => click(admin, 32));
  await click(admin, 9);
  await waitFor(() => kickReason !== null, 3000);
  check('expulser → « Insultes » : Ami1 expulsé avec l\'écran du QG et la raison', /Tu as été expulsé du QG/.test(kickReason || '')
    && /Raison : Insultes/.test(kickReason || '') && /Par : AdminBot/.test(kickReason || ''), kickReason);

  // bannir Ami2 (durée puis raison), puis grâce par la console
  w = await nextWindow(admin, () => admin.chat('/leqg menu Ami2'));
  check('/leqg menu Ami2 : menu du joueur directement', /Ami2/.test(title(w)), title(w));
  let banReason = null;
  ami2.once('kicked', (r) => { banReason = plat(r) });
  w = await nextWindow(admin, () => click(admin, 33));
  check('bannir : choix de la durée', /Bannir Ami2/.test(title(w)) && /1 heure/.test(slotText(w, 9)) && /définitivement/.test(slotText(w, 13)), title(w));
  w = await nextWindow(admin, () => click(admin, 9));
  check('bannir 1 heure : choix de la raison', /Bannir Ami2 \(1 heure\)/.test(title(w)), title(w));
  await click(admin, 17);
  await waitFor(() => banReason !== null, 3000);
  check('bannir → sans raison : Ami2 banni (banlist) et l\'écran du ban', /Tu es banni du QG/.test(banReason || '') && /Il te reste/.test(banReason || '')
    && /Ami2/.test(rcon('banlist players')), banReason + ' / ' + rcon('banlist players'));
  rcon('pardon Ami2');
  check('pardon Ami2 : levé', !/Ami2 was banned/.test(rcon('banlist players')));

  // ── serveur ──
  if (admin.currentWindow) admin.closeWindow(admin.currentWindow); // (le ban depuis le menu le ferme déjà)
  await sleep(300);
  w = await nextWindow(admin, () => admin.chat('/leqg menu serveur'));
  check('Serveur : menu ouvert, état (TPS, mémoire)', /Serveur/.test(title(w)) && /TPS/.test(slotText(w, 4)) && /Mémoire/.test(slotText(w, 4)),
    slotText(w, 4).slice(0, 300));
  check('Serveur : boutons « Redémarrage dans 1, 5, 10, 15 minutes »', /Redémarrage dans 1 minute[^s]/.test(slotText(w, 10)) &&
    /Redémarrage dans 15 minutes/.test(slotText(w, 13)) && w.slots[13].count === 15, slotText(w, 10).slice(0, 80));
  clearInbox(admin);
  let bars = 0;
  admin._client.on('boss_bar', (d) => { if (d.action === 0) bars++ });
  await click(admin, 11); // 5 minutes
  await sleep(800);
  check('5 minutes : annonce à tous, barre en haut', has(admin, /⚠ Redémarrage du serveur dans 5 minutes\./) && bars >= 1,
    admin.inbox.join(' | ') + ` barres=${bars}`);
  check('5 minutes : leqg info le dit', /Compte à rebours : redémarrage du serveur dans 4 minutes et 5\d secondes/.test(rcon('leqg info')));
  clearInbox(admin);
  await click(admin, 15);
  await sleep(600);
  check('annuler : « Redémarrage du serveur annulé »', has(admin, /Redémarrage du serveur annulé : on continue de jouer/), admin.inbox.join(' | '));
  check('annuler : plus de compte à rebours', /Aucun compte à rebours en cours/.test(rcon('leqg redemarrer')));
  clearInbox(admin);
  await click(admin, 19);
  await sleep(800);
  check('sauvegarder maintenant : confirmé', has(admin, /Monde et état de LEQG sauvegardés/), admin.inbox.join(' | '));
  clearInbox(admin);
  await click(admin, 23);
  await sleep(800);
  check('recharger LEQG : « Configuration rechargée »', has(admin, /Configuration rechargée/), admin.inbox.join(' | '));
  clearInbox(admin);
  await click(admin, 21);
  await sleep(1500);
  check('diagnostic : menu fermé, bilan dans le chat', !admin.currentWindow && admin.inbox.some((m) => /══/.test(m)),
    admin.inbox.slice(0, 3).join(' | '));

  // ── monde ──
  rcon('time set 1000');
  w = await nextWindow(admin, () => admin.chat('/leqg menu monde'));
  check('Monde : menu ouvert', /Monde/.test(title(w)), title(w));
  await click(admin, 11);
  const dayTick = () => parseInt((rcon('time query day').match(/is at (\d+) tick/) || [])[1]);
  let t = dayTick();
  check('nuit : 13000 (à quelques ticks près)', t >= 13000 && t < 13100, String(t));
  await click(admin, 10);
  t = dayTick();
  check('jour : 1000 (le lendemain matin, à quelques ticks près)', t >= 1000 && t < 1100, String(t));
  // la pluie se lit au niveau de pluie reçu (rain_level_change) : les paquets « start/stop_raining » arrivent
  // inversés chez mineflayer à travers ViaBackwards
  const weatherLore = () => (slotText(admin.currentWindow, 4).match(/m\u00e9t\u00e9o.{0,80}/) || [''])[0];
  await click(admin, 14);
  await waitFor(() => admin.rainState > 0.3, 6000);
  check('pluie : il pleut chez le joueur, le menu dit « pluie »', admin.rainState > 0.3 && /pluie/.test(weatherLore()),
    `niveau ${admin.rainState} ; ${weatherLore()}`);
  await click(admin, 15);
  await sleep(500);
  check('orage : le menu dit « orage »', /orage/.test(weatherLore()), weatherLore());
  await click(admin, 13);
  await waitFor(() => admin.rainState < 0.05, 8000);
  check('beau temps : la pluie s\'arrête, le menu dit « beau temps »', admin.rainState < 0.05 && /beau temps/.test(weatherLore()),
    `niveau ${admin.rainState} ; ${weatherLore()}`);
  await click(admin, 20);
  check('difficulté Facile', /Easy/.test(rcon('difficulty')), rcon('difficulty'));
  check('difficulté : le bouton Facile brille, « Difficulté actuelle »', /Difficulté actuelle/.test(slotText(admin.currentWindow, 20)));
  await click(admin, 21);
  check('difficulté Normale', /Normal/.test(rcon('difficulty')));
  check('Chunky : bouton « Pré-génération : arrêtée »', /Pré-génération : arrêtée/.test(slotText(admin.currentWindow, 24)), slotText(admin.currentWindow, 24).slice(0, 100));
  rcon('chunky world world', 'chunky radius 400', 'chunky start');
  await sleep(2500);
  await click(admin, 31); await sleep(300);
  w = await nextWindow(admin, () => admin.chat('/leqg menu monde'));
  check('Chunky : « en cours » pendant une pré-génération', /Pré-génération : en cours/.test(slotText(w, 24)), slotText(w, 24).slice(0, 100));
  clearInbox(admin);
  await click(admin, 24);
  await sleep(1500);
  check('Chunky : pause depuis le menu', /arrêtée/.test(slotText(admin.currentWindow, 24)) || admin.inbox.some((m) => /interrompue|pause/i.test(m)), admin.inbox.join(' | '));
  rcon('chunky cancel', 'chunky confirm');

  // ── liste blanche ──
  const amiB = createBot('Ami1'); await waitSpawn(amiB); await sleep(800);
  admin.closeWindow(admin.currentWindow); await sleep(300);
  w = await nextWindow(admin, () => admin.chat('/leqg menu liste'));
  check('Liste blanche : désactivée, 0 inscrit', /Liste blanche désactivée/.test(slotText(w, 4)) && /0 joueur inscrit/.test(slotText(w, 4)), slotText(w, 4).slice(0, 120));
  let outSlot = -1;
  for (let i = 36; i < 45; i++) if (/Ami1/.test(slotText(w, i))) outSlot = i;
  await click(admin, outSlot);
  check('inscrire Ami1 (joueur connecté)', /Ami1/.test(rcon('whitelist list')), rcon('whitelist list'));
  w = await nextWindow(admin, () => click(admin, 4));
  check('activer : confirmation', /Activer la liste blanche/.test(title(w)), title(w));
  w = await nextWindow(admin, () => click(admin, 11));
  check('activer → Oui : activée', /Liste blanche activée/.test(slotText(w, 4)) && /white-list=true/.test(require('fs').readFileSync(process.env.SERVER_DIR + '/server.properties', 'utf8')));
  let listedSlot = -1;
  for (let i = 9; i < 36; i++) if (/Ami1/.test(slotText(w, i))) listedSlot = i;
  w = await nextWindow(admin, () => click(admin, listedSlot));
  check('retirer Ami1 : confirmation', /Retirer Ami1/.test(title(w)), title(w));
  w = await nextWindow(admin, () => click(admin, 11));
  check('retirer → Oui : plus dans la liste', !/Ami1/.test(rcon('whitelist list')), rcon('whitelist list'));
  w = await nextWindow(admin, () => click(admin, 4));
  w = await nextWindow(admin, () => click(admin, 11));
  check('désactiver → Oui : désactivée', /Liste blanche désactivée/.test(slotText(w, 4)));

  // ── journal de la console ──
  const log = require('fs').readFileSync(process.env.SERVER_DIR + '/logs/latest.log', 'utf8');
  for (const line of ['Admin AdminBot : a mis Ami1 en mode Créatif', 'Admin AdminBot : a soigné et nourri Ami1',
    'Admin AdminBot : regarde l\'inventaire de Ami1', 'Admin AdminBot : expulse Ami1 (Insultes) (menu admin)',
    'Admin AdminBot : bannit Ami2 (1 heure) (menu admin)',
    'Admin AdminBot : met la nuit', 'Admin AdminBot : met la difficulté Facile', 'Admin AdminBot : active la liste blanche',
    'Admin AdminBot : inscrit Ami1 dans la liste blanche', 'Admin AdminBot : rend muet Ami1 (10 minutes) depuis le menu',
    'Admin AdminBot : lance le compte à rebours : redémarrage du serveur dans 5 minutes']) {
    check('console : « [LEQG] ' + line + ' »', log.includes('[LEQG] ' + line), '');
  }
  admin.quit(); amiB.quit(); ami2.quit();
}

async function restartPhase () {
  rcon('op AdminBot', 'whitelist off');
  const admin = createBot('AdminBot'); await waitSpawn(admin);
  const ami = createBot('Ami1'); await waitSpawn(ami);
  await sleep(1500);
  const titles = [];
  ami._client.on('set_title_text', (d) => titles.push(txt(d.text)));
  ami._client.on('set_title_subtitle', (d) => titles.push(txt(d.text)));
  let barName = '';
  ami._client.on('boss_bar', (d) => { if (d.title) barName = txt(d.title) });
  let kick = null;
  ami.once('kicked', (r) => { kick = txt(r) });
  admin.once('kicked', () => {});

  // difficulté changée par le menu juste avant l'arrêt (au redémarrage : celle de server.properties, voir TESTING)
  const wm = await nextWindow(admin, () => admin.chat('/leqg menu monde'));
  if (wm) { await click(admin, 20); admin.closeWindow(admin.currentWindow); }
  check('difficulté Facile par le menu avant l\'arrêt', /Easy/.test(rcon('difficulty')));

  rcon('leqg redemarrer 40s Test du banc');
  await sleep(1200);
  check('départ : « Redémarrage du serveur dans 40 secondes. Raison : Test du banc »', has(ami, /⚠ Redémarrage du serveur dans 40 secondes\. Raison : Test du banc/), ami.inbox.join(' | '));
  check('barre en haut : « Redémarrage du serveur dans 0:40 » (puis 0:39…)', /Redémarrage du serveur dans 0:(3\d|40)/.test(barName), barName);
  check('leqg redemarrer : état, demandé par la console', /Compte à rebours en cours : redémarrage du serveur dans 3\d secondes\..*Demandé par la console, raison : Test du banc/.test(rcon('leqg redemarrer')), rcon('leqg redemarrer'));
  clearInbox(ami);
  rcon('leqg redemarrer 15s');
  await sleep(800);
  check('relancé à 15 s : « Changement : Redémarrage du serveur dans 15 secondes »', has(ami, /Changement : Redémarrage du serveur dans 15 secondes/), ami.inbox.join(' | '));
  check('relancé : la console dit qu\'il remplace le précédent', /remplace le précédent/.test(require('fs').readFileSync(process.env.SERVER_DIR + '/logs/latest.log', 'utf8')));
  // un joueur qui arrive pendant le compte à rebours voit le temps restant
  const late = createBot('Ami2'); await waitSpawn(late);
  await sleep(800);
  check('arrivée pendant le compte à rebours : temps restant annoncé', has(late, /Redémarrage du serveur dans \d+ secondes/), late.inbox.join(' | '));
  await waitFor(() => kick !== null, 25000, 200);
  const all = ami.inbox.join(' | ');
  for (const s of ['10 secondes', '5 secondes', '4 secondes', '3 secondes', '2 secondes', '1 seconde']) {
    check('annonce « dans ' + s + ' »', new RegExp('Redémarrage du serveur dans ' + s + '\\.').test(all), '');
  }
  check('pas d\'annonce « 30 secondes » (après la durée demandée)', !/dans 30 secondes/.test(all));
  const titleText = titles.join(' ');
  check('titres des dernières secondes : 10 … 1 et « Redémarrage du serveur »', /"10"/.test(titleText) && /"1"/.test(titleText) && /Redémarrage du serveur/.test(titleText),
    titleText.slice(0, 300));
  check('à zéro : déconnecté avec « Le serveur redémarre, reviens dans une minute »', /Le serveur redémarre, reviens dans une minute/.test(kick || ''), kick);
  await sleep(6000);
  const log = require('fs').readFileSync(process.env.SERVER_DIR + '/logs/latest.log', 'utf8');
  check('console : « Compte à rebours terminé : sauvegarde de LEQG, départ des joueurs… »', /Compte à rebours terminé : sauvegarde de LEQG/.test(log));
  check('console : « Monde sauvegardé. »', /\[LEQG\] Monde sauvegardé\./.test(log));
  check('console : « Minestrator le relance tout seul »', /Minestrator le relance tout seul/.test(log));
  check('serveur arrêté proprement (« Saving worlds » puis fin)', /Saving worlds/.test(log) && /All RegionFile I\/O tasks to complete|Halted I\/O scheduler/.test(log));
  late.quit();
}

(async () => {
  try {
    if (phase === 'redemarrage') await restartPhase(); else await menuPhase();
  } catch (e) {
    check('exception', false, e.stack);
  }
  const failed = summary();
  process.exit(failed ? 1 : 0);
})();
