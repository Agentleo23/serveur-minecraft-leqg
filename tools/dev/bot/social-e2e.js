// Test de BOUT EN BOUT du module social INTÉGRÉ (chat + vocal, vraies commandes /ecoute /mute /unmute,
// vrai Simple Voice Chat, faux clients vocaux svc-client.js).
// 6 bots : Emetteur (radio 7 en main), Ecoutant (radio 7 dans le sac, à 200 blocs), Admin (op, /ecoute,
// à 300 blocs), Voisin (radio 7 dans le sac, à 3 blocs de l'émetteur), Autre (radio 8, à 250 blocs),
// Temoin (rien, à 400 blocs).
// Usage : node social-e2e.js <port-jeu> <port-rcon> <dossier-de-travail> <classpath-OpusTool>
// Prérequis : <dossier-de-travail>/tone.opus (OpusTool gen tone.opus 100).
const path = require('path');
const { rcon } = require('./rcon-client');
const { SvcClient, nameUuid } = require('./svc-client');
const L = require('./social-lib');

const { sleep, check, has, count, lines, waitFor } = L;
const port = parseInt(process.argv[2] || '25654');
const rconPort = parseInt(process.argv[3] || '25754');
const work = process.argv[4] || '/tmp';
const opusCp = process.argv[5];
const N = { E: 'Emetteur', R: 'Ecoutant', A: 'Admin', P: 'Voisin', O: 'Autre', T: 'Temoin' };

async function main() {
  const r = await rcon(rconPort, 'test');
  const frames = L.readFrames(path.join(work, 'tone.opus'));
  const bots = {};
  for (const k of Object.keys(N)) {
    bots[k] = await L.makeBot(port, N[k]);
    await sleep(400);
  }
  await sleep(1500);
  await r.cmd(`op ${N.A}`);
  for (const k of Object.keys(N)) {
    await r.cmd(`gamemode creative ${N[k]}`);
    await r.cmd(`clear ${N[k]}`);
    await r.cmd(`unmute ${N[k]}`);
  }
  const spot = { E: [0.5, 0.5], P: [3.5, 0.5], R: [200.5, 0.5], A: [0.5, 300.5], O: [-250.5, 0.5], T: [0.5, -400.5] };
  const tpAll = async () => {
    for (const k of Object.keys(spot)) await r.cmd(`tp ${N[k]} ${spot[k][0]} 150 ${spot[k][1]}`);
  };
  await tpAll();
  await sleep(3000);
  await r.cmd(`radio donner ${N.E} 7`);
  await r.cmd(`radio donner ${N.R} 7`);
  await r.cmd(`radio donner ${N.P} 7`);
  await r.cmd(`radio donner ${N.O} 8`);
  await sleep(800);
  for (const k of ['E', 'R', 'P', 'O']) bots[k].chat('/radio on');
  await sleep(600);
  for (const k of ['R', 'P', 'O']) bots[k].setQuickBarSlot(1); // radio dans le sac : écoute sans émettre
  await sleep(600);

  // ── connexion vocale ──
  const svc = {};
  for (const k of Object.keys(N)) {
    svc[k] = new SvcClient(bots[k], { log: (m) => process.env.VERBOSE && console.log(`  [svc ${N[k]}] ${m}`) });
    try { await svc[k].connect(); } catch (e) { console.log('ERREUR connexion vocale', N[k], e.message); }
  }
  await sleep(1500);
  let info = await r.cmd('leqg voix info');
  console.log(info);
  const connected = (info.match(/✔ connecté/g) || []).length;
  check(connected === 6, 'les 6 faux clients sont connectés au vocal', `${connected}/6`);

  const E = svc.E.uuid;
  const radioCh = nameUuid('leqg-radio:' + E);
  const spyCh = (u) => nameUuid('leqg-ecoute:' + u);
  const fromE = (s) => s.sender === E;
  const mark = () => Object.fromEntries(Object.keys(svc).map((k) => [k, svc[k].sounds.length]));
  const since = (m, k) => svc[k].sounds.slice(m[k]);
  let seq = 1000;

  // ═════ 1. /ecoute (tout le serveur) ═════
  let t = Date.now();
  bots.A.chat('/ecoute');
  await sleep(800);
  check(has(bots.A, /Écoute activée : tout le serveur/, t), '/ecoute : message d\'activation', lines(bots.A, t).join(' | '));
  check(has(bots.A, /Écoute : tout le serveur/, t, 'actionbar'), '/ecoute : indicateur dans la barre d\'action');

  // la voix : l'émetteur parle 60 trames (1,2 s)
  let m0 = mark();
  const soundMark = Object.fromEntries(Object.keys(bots).map((k) => [k, bots[k].soundsHeard.length]));
  t = Date.now();
  const speaking = L.speak(svc.E, frames.slice(0, 60), seq);
  const sawSpeaker = await waitFor(() => has(bots.A, /Écoute : tout le serveur.*◆ Emetteur/, t, 'actionbar'), 1500, 50);
  check(sawSpeaker, 'indicateur : « 🎙 Emetteur » pendant qu\'il parle (vrais orateurs du module vocal)',
    lines(bots.A, t, 'actionbar').slice(-2).join(' | '));
  seq = await speaking;
  await sleep(1300);
  const after = Date.now();
  const rAudio = since(m0, 'R').filter((s) => s.type === 3 && s.channelId === radioCh && s.data.length > 0);
  check(rAudio.length >= 55, 'Ecoutant (200 blocs, radio 7) reçoit la radio', `${rAudio.length}/60`);
  const aSpy = since(m0, 'A').filter((s) => s.channelId === spyCh(E));
  const sentBySeq = new Map(frames.slice(0, 60).map((f, i) => [1000 + i, f]));
  check(aSpy.length >= 55 && aSpy.every((s) => s.type === 3 && s.category === 'leqg_ecoute' && sentBySeq.get(s.seq)?.equals(s.data)),
    'Admin en écoute (300 blocs) ENTEND l\'émetteur : flux statique brut, catégorie leqg_ecoute', `${aSpy.length}/60`);
  check(since(m0, 'A').filter((s) => s.channelId === radioCh || (s.type === 2 && fromE(s))).length === 0,
    'Admin : ni radio ni proximité en plus (pas de double audio)');
  check(since(m0, 'P').filter((s) => s.type === 2 && fromE(s)).length >= 55 && since(m0, 'P').filter((s) => s.channelId === radioCh || s.channelId === spyCh(E)).length === 0,
    'Voisin : proximité seulement (ni radio en écho, ni écoute)');
  check(since(m0, 'O').filter(fromE).length === 0, 'Autre (radio sur 8) : rien du canal 7');
  check(since(m0, 'T').filter(fromE).length === 0, 'Temoin (ni radio ni écoute) : rien');
  check(since(m0, 'E').length === 0, 'l\'émetteur ne reçoit rien de lui-même');
  // depuis la 2.1.0 : plus de bips (sons du jeu) mais les sons de la radio, sur le canal radio (2.2.1 : le « clic »,
  // 3 trames avant la voix, 15 après ; 2.1.0 et 2.2.0 : le grésillement, 4 et 10)
  const rPitches = bots.R.soundsHeard.slice(soundMark.R).map((s) => s.pitch);
  // (le monde joue aussi ses propres sons, de hauteur quelconque : on regarde seulement le bip d'ouverture, 1.6)
  check(!rPitches.includes(1.6) && rAudio.length >= 55 + 18,
    'sons de début et de fin de la radio chez Ecoutant, plus de bips', `${rAudio.length} trames radio, sons ${JSON.stringify(rPitches)}`);
  check(!bots.T.soundsHeard.slice(soundMark.T).some((s) => s.pitch === 1.6) && !bots.A.soundsHeard.slice(soundMark.A).some((s) => s.pitch === 1.6),
    'pas de bip radio chez Temoin ni Admin');
  await sleep(1200);
  const abAfter = bots.A.log.filter((e) => e.kind === 'actionbar' && e.t >= after - 1300);
  const lastAb = abAfter.length ? L.E(abAfter[abAfter.length - 1].text) : '';
  check(/Écoute : tout le serveur/.test(lastAb) && !/Emetteur/.test(lastAb), 'indicateur : l\'émetteur disparaît (aussitôt) quand il se tait',
    abAfter.map((e) => `${e.t - (after - 1300)} ms ${L.E(e.text)}`).join(' | '));

  // admin tout près : il entend en proximité, PAS une deuxième fois par l'écoute
  await r.cmd(`tp ${N.A} 5.5 150 0.5`);
  await sleep(2500);
  m0 = mark();
  seq = await L.speak(svc.E, frames.slice(0, 30), seq);
  await sleep(800);
  const aProx = since(m0, 'A').filter((s) => s.type === 2 && fromE(s)).length;
  const aSpyNear = since(m0, 'A').filter((s) => s.channelId === spyCh(E)).length;
  check(aProx >= 25 && aSpyNear === 0, 'Admin à 5 blocs : proximité normale, aucun paquet d\'écoute en double', `proximité ${aProx}, écoute ${aSpyNear}`);
  await r.cmd(`tp ${N.A} ${spot.A[0]} 150 ${spot.A[1]}`);
  await sleep(2500);

  // ═════ 2. le chat avec l'écoute ═════
  t = Date.now();
  bots.E.chat('bonjour les amis');
  await sleep(900);
  check(has(bots.A, /◆ \[Écoute\] \(\d+ m\) Emetteur » bonjour les amis/, t), 'chat hors de portée copié à l\'admin avec « 👂 [Écoute] (300 m) »', lines(bots.A, t).join(' | '));
  check(has(bots.P, /\[Proche\] Emetteur » bonjour les amis/, t), 'Voisin lit le message de proximité');
  check(!has(bots.T, /bonjour les amis/, t) && !has(bots.R, /bonjour les amis/, t), 'Temoin et Ecoutant (loin) ne le lisent pas');
  t = Date.now();
  bots.E.chat('/msg Voisin un petit secret');
  await sleep(900);
  check(has(bots.A, /◆ \[Privé\] Emetteur → Voisin » un petit secret/, t), '/msg copié à l\'admin en écoute', lines(bots.A, t).join(' | '));
  check(!has(bots.T, /un petit secret/, t), '/msg : pas chez Temoin');
  t = Date.now();
  bots.E.chat('/w Voisin chuchotis');
  bots.E.chat('/tell Voisin dit tout bas');
  await sleep(900);
  check(has(bots.A, /\[Privé\] Emetteur → Voisin » chuchotis/, t) && has(bots.A, /\[Privé\] Emetteur → Voisin » dit tout bas/, t), '/w et /tell copiés aussi');
  t = Date.now();
  bots.E.chat('!salut tout le monde');
  await sleep(900);
  check(count(bots.A, /salut tout le monde/, t) === 1 && has(bots.A, /\[Global\] Emetteur » salut tout le monde/, t), 'global : l\'admin le lit UNE fois, en [Global]', lines(bots.A, t).join(' | '));
  check(has(bots.T, /\[Global\] Emetteur » salut tout le monde/, t), 'global : Temoin le lit');

  // ═════ 3. /ecoute <joueur> ═════
  t = Date.now();
  bots.A.chat('/ecoute Voisin');
  await sleep(800);
  check(has(bots.A, /Écoute ciblée : Voisin/, t), '/ecoute Voisin : message', lines(bots.A, t).join(' | '));
  check(has(bots.A, /Écoute : Voisin/, t, 'actionbar'), '/ecoute Voisin : indicateur ciblé');
  t = Date.now();
  bots.E.chat('hors de la cible');
  bots.P.chat('dans la cible');
  await sleep(900);
  check(!has(bots.A, /hors de la cible/, t) && has(bots.A, /\[Écoute\] \(\d+ m\) Voisin » dans la cible/, t), 'écoute ciblée (chat) : seulement Voisin', lines(bots.A, t).join(' | '));
  m0 = mark();
  t = Date.now();
  seq = await L.speak(svc.E, frames.slice(0, 20), seq);
  const sp = L.speak(svc.P, frames.slice(0, 40), 5000);
  const sawP = await waitFor(() => has(bots.A, /Écoute : Voisin.*◆ Voisin/, t, 'actionbar'), 1500, 50);
  await sp;
  await sleep(700);
  check(since(m0, 'A').filter((s) => s.channelId === spyCh(E)).length === 0, 'écoute ciblée (voix) : l\'émetteur n\'est plus relayé');
  check(since(m0, 'A').filter((s) => s.channelId === spyCh(svc.P.uuid)).length >= 36, 'écoute ciblée (voix) : Voisin relayé',
    `${since(m0, 'A').filter((s) => s.channelId === spyCh(svc.P.uuid)).length}/40`);
  check(sawP, 'indicateur ciblé : « 🎙 Voisin » quand il parle');

  // ═════ 4. /ecoute off ═════
  t = Date.now();
  bots.A.chat('/ecoute off');
  await sleep(800);
  check(has(bots.A, /Écoute désactivée/, t), '/ecoute off : message');
  m0 = mark();
  t = Date.now();
  bots.P.chat('plus personne n ecoute');
  seq = await L.speak(svc.E, frames.slice(0, 20), seq);
  await L.speak(svc.P, frames.slice(0, 20), 6000);
  await sleep(1500);
  check(!has(bots.A, /plus personne n ecoute/, t) && since(m0, 'A').length === 0, 'après /ecoute off : ni chat ni voix', `${since(m0, 'A').length} paquets`);
  check(!has(bots.A, /Écoute/, t + 300, 'actionbar'), 'après /ecoute off : plus d\'indicateur', lines(bots.A, t, 'actionbar').join(' | '));

  // ═════ 5. /mute (chat ET vocal) ═════
  bots.A.chat('/ecoute'); // pour vérifier que l'écoute ne reçoit rien non plus
  await sleep(600);
  t = Date.now();
  bots.A.chat('/mute Emetteur 10m Test du banc');
  await sleep(900);
  check(has(bots.A, /Emetteur est muet \(chat et vocal\) pour 10 min/, t), '/mute : confirmation au modérateur', lines(bots.A, t).join(' | '));
  check(has(bots.E, /Admin t’a rendu muet \(chat et vocal\) pour 10 min.*Raison : Test du banc/, t), '/mute : le joueur est prévenu (durée + raison)', lines(bots.E, t).join(' | '));
  t = Date.now();
  bots.E.chat('je parle quand même');
  bots.E.chat('!et en global');
  bots.E.chat('/msg Voisin et en privé');
  bots.E.chat('/g et avec /g');
  await sleep(1000);
  check(!['P', 'A', 'T', 'R'].some((k) => has(bots[k], /je parle quand même|et en global|et en privé|et avec \/g/, t)), 'muet : rien ne part (proche, !, /msg, /g)');
  check(count(bots.E, /Tu es muet \(chat et vocal\)/, t) >= 3, 'muet : rappel « Tu es muet » à l\'auteur', `${count(bots.E, /Tu es muet/, t)}`);
  m0 = mark();
  t = Date.now();
  seq = await L.speak(svc.E, frames.slice(0, 30), seq);
  await sleep(800);
  const leak = ['R', 'A', 'P', 'O', 'T'].map((k) => since(m0, k).filter(fromE).length);
  check(leak.every((n) => n === 0), 'muet : AUCUN paquet vocal relayé (proximité, radio, écoute)', `R ${leak[0]} A ${leak[1]} P ${leak[2]} O ${leak[3]} T ${leak[4]}`);
  check(has(bots.E, /réduit au silence/, t, 'actionbar'), 'muet : rappel discret dans la barre d\'action quand il parle');
  check(!has(bots.A, /◆ Emetteur/, t, 'actionbar'), 'muet : l\'indicateur d\'écoute ne le montre pas comme orateur');
  t = Date.now();
  bots.A.chat('/unmute Emetteur');
  await sleep(900);
  check(has(bots.E, /Tu peux de nouveau parler/, t), '/unmute : le joueur est prévenu');
  check(has(bots.A, /Emetteur peut de nouveau parler/, t), '/unmute : confirmation');
  m0 = mark();
  t = Date.now();
  bots.E.chat('me revoilà');
  seq = await L.speak(svc.E, frames.slice(0, 30), seq);
  await sleep(1000);
  check(has(bots.P, /me revoilà/, t), 'après /unmute : chat OK');
  check(since(m0, 'P').filter((s) => s.type === 2 && fromE(s)).length >= 25 && since(m0, 'R').filter((s) => s.channelId === radioCh).length >= 25,
    'après /unmute : proximité et radio OK');
  bots.A.chat('/ecoute off');
  await sleep(500);

  // ═════ 6. mute d'un joueur HORS LIGNE + liste ═════
  svc.T.close();
  bots.T.quit();
  await sleep(1500);
  let out = await r.cmd('mute Temoin 30m spam au spawn');
  console.log('  ' + out.trim());
  check(/Temoin est muet.*hors ligne/.test(out), 'mute d\'un joueur hors ligne (console) : accepté, « hors ligne » signalé');
  out = await r.cmd('mute Inconnu123 10');
  check(/Joueur inconnu/.test(out), 'mute d\'un pseudo jamais venu : refusé proprement', out.trim());
  out = await r.cmd('leqg chat');
  console.log(out);
  check(/Temoin/.test(out), '/leqg chat liste les muets HORS LIGNE (MuteService.all())');
  bots.T = await L.makeBot(port, N.T);
  await sleep(3500);
  t = Date.now();
  bots.T.chat('coucou je suis là');
  await sleep(900);
  check(has(bots.T, /Tu es muet.*encore \d+ min.*Raison : spam au spawn/, 0), 'reconnexion : le joueur muet hors ligne est prévenu et reste muet', lines(bots.T, 0).slice(-4).join(' | '));
  check(!has(bots.P, /coucou je suis là/, t) && !has(bots.A, /coucou je suis là/, t), 'reconnexion : son chat est bloqué');

  console.log(await r.cmd('leqg diag chat'));
  for (const k of Object.keys(svc)) svc[k].close();
  for (const k of Object.keys(bots)) bots[k].quit();
  await sleep(800);
  r.close();
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 240000);
