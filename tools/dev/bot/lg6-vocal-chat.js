// Banc LG6 du Loup-Garou (2.4.0, docs/dev/LOUP-GAROU.md § 7 et § 0 ter point 8) : le vocal et le chat pendant une
// partie, avec de VRAIS paquets Simple Voice Chat (faux clients svc-client.js, comme voice-e2e.js).
//  - radio du village (canal réservé 100) : les vivants de la partie, le jour seulement ;
//  - radio des loups (canal 101) : les loups, jour et nuit ; un loup qui y parle reste audible de près ;
//  - talkie normal fermé aux participants (ni émission, ni réception), « ! », /g, /msg (dans les deux sens) refusés,
//    groupe du vocal refusé (création refusée, groupe d'avant le lancement quitté), écoute refusée à un participant ;
//  - un mort du jeu : muet pour les vivants (même tout près) et pour ceux qui ne jouent pas, entendu des autres morts
//    où qu'ils soient et de l'écoute admin ; son chat « [Au-delà] » ne va qu'aux morts ; un parti (/lg quitter) est
//    entendu et lu de près par ceux qui ne jouent pas, jamais par les vivants ; /lg meute entre loups ;
//  - à la fin (/lg arreter), tout revient : talkie, « ! », groupes, écoute.
// Usage (serveur neuf --prod, avec Simple Voice Chat) :
//   PORT=25691 RCON=25791 node lg6-vocal-chat.js <dossier-serveur> <dossier-de-travail (tone.opus)>
const fs = require('fs');
const path = require('path');
const L = require('./bot-lib');
const G = require('./lg-lib');
const { SvcClient, nameUuid } = require('./svc-client');
const { sleep, waitFor } = L;
const DIR = process.argv[2];
const WORK = process.argv[3];
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan', 'LgEli', 'LgFlo', 'LgGus'];
const HORS = 'LgHors';
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40], LgEli: [40, 40], LgFlo: [-40, -40], LgGus: [-40, 40] };

function readFrames (file) {
  const b = fs.readFileSync(file);
  const n = b.readInt32BE(0);
  const frames = [];
  let o = 4;
  for (let i = 0; i < n; i++) { const len = b.readInt32BE(o); o += 4; frames.push(b.subarray(o, o + len)); o += len }
  return frames;
}
const FRAMES = readFrames(path.join(WORK, 'tone.opus'));
const svc = {};
let seq = 1000;
/** Le joueur parle 25 trames (0,5 s), comme un vrai client (une trame toutes les 20 ms). */
async function parler (nom, n = 25) {
  for (let i = 0; i < n; i++) { svc[nom].sendMic(FRAMES[i % FRAMES.length], seq++); await sleep(20) }
  await sleep(900);
}
const marque = () => Object.fromEntries(Object.keys(svc).map((k) => [k, svc[k].sounds.length]));
const recu = (m, qui, de, filtre = () => true) => svc[qui].sounds.slice(m[qui]).filter((s) => s.sender === svc[de].uuid && s.data.length > 0 && filtre(s)).length;
const radio = (de) => (s) => s.type === 3 && s.channelId === nameUuid('leqg-radio:' + svc[de].uuid);
const proche = () => (s) => s.type === 2;
const audela = (de) => (s) => s.type === 3 && s.channelId === nameUuid('leqg-lg-morts:' + svc[de].uuid);
const ecoute = (de) => (s) => s.type === 3 && s.channelId === nameUuid('leqg-ecoute:' + svc[de].uuid);

/** Tient en main l'objet du jeu de cette clé (radio-village, radio-loups…), d'après le serveur. */
async function tenirObjet (b, cle) {
  const items = b.inventory.items().filter((i) => i.name === 'echo_shard' || i.name === 'red_dye' || i.name === 'iron_sword');
  for (const it of items) {
    await b.equip(it, 'hand');
    await sleep(400);
    const out = L.rcon(`data get entity ${b.username} SelectedItem.components."minecraft:custom_data".PublicBukkitValues."leqg:lg_objet"`);
    if (out.includes('"' + cle + '"')) return true;
  }
  return false;
}
/** Une case vide en main (rien ne transmet). */
async function mainsVides (b) {
  for (let s = 0; s < 9; s++) if (!b.inventory.slots[36 + s]) { b.setQuickBarSlot(s); await sleep(400); return }
}
function creerGroupe (b, nom) {
  const n = Buffer.from(nom, 'utf8');
  const len = []; let x = n.length; do { let v = x & 0x7f; x >>>= 7; if (x) v |= 0x80; len.push(v) } while (x);
  const data = Buffer.concat([Buffer.from(len), n, Buffer.from([0]), Buffer.from([0, 0])]);
  b._client.write('custom_payload', { channel: 'voicechat:create_group', data });
}
const info = () => L.rcon('leqg voix info');
const groupeDe = (nom) => { const l = info().split('\n').find((x) => x.includes(nom + ' ')); return l && /groupe « ([^»]+) »/.test(l) ? /groupe « ([^»]+) »/.exec(l)[1] : null };

async function frapper (b, cible) {
  const p = L.serverPos(cible);
  await G.aller(b, Math.floor(p.x) + 2.5, Math.floor(p.z) + 0.5);
  await sleep(700);
  const e = G.entite(b, cible);
  if (!e) return false;
  await b.lookAt(e.position.offset(0, 1.4, 0), true);
  b.attack(e);
  await sleep(1000);
  return true;
}

(async () => {
  L.rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful', 'gamerule spawn_monsters false');
  for (const n of NOMS) await G.connecter(n);
  const hors = await G.connecter(HORS);
  // le chat signé : notre rendu (« [Au-delà] … ») est dans le contenu non signé
  for (const b of Object.values(G.bots)) { b.rendus = []; b.on('message', (msg) => b.rendus.push((msg.unsigned || msg).toString())) }
  await sleep(1500);
  L.rcon(`op ${HORS}`);
  for (const n of [...NOMS, HORS]) {
    svc[n] = new SvcClient(G.bots[n]);
    try { await svc[n].connect() } catch (e) { console.log('connexion vocale ratée', n, e.message) }
  }
  await sleep(1500);
  const connectes = (info().match(/✔ connecté/g) || []).length;
  check(connectes === 8, 'LG6-1 les 8 faux clients sont connectés au vocal', `${connectes}/8`);
  await G.preparerLieux(NOMS, DEC);
  await G.aLaMairie(HORS);
  // avant le lancement : LgDan crée un groupe du vocal (permis : la partie n'a pas commencé)
  creerGroupe(G.bots.LgDan, 'AvantPartie');
  await sleep(1500);
  check(groupeDe('LgDan') === 'AvantPartie', 'LG6-2 avant le lancement, un futur joueur peut créer un groupe', String(groupeDe('LgDan')));
  // un talkie normal sur le canal 7 pour LgDan (joueur) et LgHors (hors partie)
  L.rcon('radio donner LgDan 7', `radio donner ${HORS} 7`);
  await sleep(600);
  for (const n of ['LgDan', HORS]) { G.bots[n].chat('/radio on'); await sleep(300) }

  const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'loup-garou', 'voyante', 'sorciere', 'chasseur', 'villageois', 'villageois']);
  const loups = G.qui(roles, /Loup/);
  const vill = NOMS.filter((n) => !loups.includes(n));
  check(loups.length === 2 && vill.length === 5, 'LG6-3 partie lancée (7 joueurs) : 2 loups, 5 du village', JSON.stringify(roles));
  const [W1, W2] = loups;
  // V1 (la victime) : un simple villageois (pas le Chasseur, dont le dernier tir changerait les comptes)
  const nonDan = vill.filter((n) => n !== 'LgDan');
  const V1 = nonDan.find((n) => roles[n] === 'un Villageois') || nonDan[0];
  const [V2, V3] = nonDan.filter((n) => n !== V1 && roles[n] !== 'le Chasseur').concat(nonDan.filter((n) => n !== V1)).slice(0, 2);
  const DAN = vill.includes('LgDan') ? 'LgDan' : null;
  console.log(`   loups ${W1}, ${W2} ; V1 ${V1}, V2 ${V2}, V3 ${V3}`);
  for (const n of NOMS) await G.chezSoi(n);
  await sleep(2500);
  check(groupeDe('LgDan') === null, 'LG6-4 un participant déjà dans un groupe en est sorti au lancement', String(groupeDe('LgDan')));
  check(/Pas de groupe du vocal/.test(G.bots.LgDan.actionBars.join(' ')) || /groupes du vocal sont fermés/.test(G.bots.LgDan.inbox.join(' ')), 'LG6-5 … et il est prévenu');
  let inf = info();
  check(NOMS.every((n) => new RegExp(n + ' écoute \\[[^\\]]*village').test(inf)), 'LG6-6 le jour, tous les vivants écoutent la radio du village', inf.split('\n').filter((l) => /écoute/.test(l)).join(' / '));
  check(loups.every((n) => new RegExp(n + ' écoute \\[[^\\]]*meute').test(inf)) && vill.every((n) => !new RegExp(n + ' écoute \\[[^\\]]*meute').test(inf)),
    'LG6-7 seuls les loups écoutent la radio des loups');
  check(!/LgDan écoute \[7/.test(inf) && new RegExp(HORS + ' écoute \\[7\\]').test(inf), 'LG6-8 le talkie normal du joueur est ignoré, celui du non-joueur marche');

  // ── radio du village, le jour ──
  await tenirObjet(G.bots[V1], 'radio-village');
  await sleep(500);
  let m = marque();
  await parler(V1);
  const autres = NOMS.filter((n) => n !== V1);
  check(autres.every((n) => recu(m, n, V1, radio(V1)) >= 20), 'LG6-9 radio du village (jour) : tous les autres joueurs la reçoivent', autres.map((n) => recu(m, n, V1, radio(V1))).join(','));
  check(recu(m, HORS, V1, radio(V1)) === 0, 'LG6-10 … mais pas celui qui ne joue pas');
  await mainsVides(G.bots[V1]);

  // ── radio des loups, le jour ──
  await tenirObjet(G.bots[W1], 'radio-loups');
  await sleep(500);
  m = marque();
  await parler(W1);
  check(recu(m, W2, W1, radio(W1)) >= 20, 'LG6-11 radio des loups (jour) : l\'autre loup la reçoit', String(recu(m, W2, W1, radio(W1))));
  check(vill.every((n) => recu(m, n, W1, radio(W1)) === 0) && recu(m, HORS, W1, radio(W1)) === 0, 'LG6-12 … personne d\'autre');

  // ── talkie normal fermé ──
  if (DAN) {
    // le talkie normal de LgDan : celui qui n'est pas un objet du jeu
    for (const it of G.bots.LgDan.inventory.items().filter((i) => i.name === 'echo_shard')) {
      await G.bots.LgDan.equip(it, 'hand'); await sleep(400);
      if (/leqg:radio"?: ?1b/.test(L.rcon('data get entity LgDan SelectedItem.components."minecraft:custom_data".PublicBukkitValues'))) break;
    }
    m = marque();
    await parler('LgDan');
    check(recu(m, HORS, 'LgDan', radio('LgDan')) === 0, 'LG6-13 talkie normal d\'un joueur : il n\'émet plus (canal 7)');
    await mainsVides(G.bots.LgDan);
  } else {
    check(true, 'LG6-13 (LgDan est un loup : talkie normal vérifié par LG6-8)');
  }
  await G.bots[HORS].equip(G.bots[HORS].inventory.items().find((i) => i.name === 'echo_shard'), 'hand');
  await sleep(500);
  m = marque();
  await parler(HORS);
  check(NOMS.every((n) => recu(m, n, HORS, radio(HORS)) === 0), 'LG6-14 … et aucun joueur ne reçoit le talkie normal');

  // ── chat ──
  let n0 = G.bots[V2].inbox.length;
  G.bots[V2].chat('!coucou tout le monde'); await sleep(900);
  check(/Pas de « ! » pendant la partie/.test(G.depuis(G.bots[V2], n0)) && !/coucou tout le monde/.test(G.bots[HORS].inbox.join(' ')), 'LG6-15 « ! » refusé à un joueur (personne ne le lit)', G.depuis(G.bots[V2], n0));
  n0 = G.bots[V2].inbox.length;
  G.bots[V2].chat('/g bonjour'); await sleep(900);
  check(/Pas de \/g pendant la partie/.test(G.depuis(G.bots[V2], n0)), 'LG6-16 /g refusé à un joueur', G.depuis(G.bots[V2], n0));
  n0 = G.bots[V2].inbox.length;
  G.bots[V2].chat(`/msg ${HORS} psst`); await sleep(900);
  check(/Pas de \/msg pendant la partie/.test(G.depuis(G.bots[V2], n0)) && !/psst/.test(G.bots[HORS].inbox.join(' ')), 'LG6-17 /msg refusé à un joueur', G.depuis(G.bots[V2], n0));
  n0 = G.bots[HORS].inbox.length;
  G.bots[HORS].chat(`/msg ${V2} psst2`); await sleep(900);
  check(new RegExp(V2 + ' joue au Loup-Garou').test(G.depuis(G.bots[HORS], n0)) && !/psst2/.test(G.bots[V2].inbox.join(' ')), 'LG6-18 /msg vers un joueur refusé', G.depuis(G.bots[HORS], n0));
  n0 = G.bots[V2].inbox.length;
  G.bots[HORS].chat('!annonce du QG'); await sleep(900);
  check(/annonce du QG/.test(G.depuis(G.bots[V2], n0)), 'LG6-19 le « ! » de qui ne joue pas arrive (fair-play)');

  // ── groupes et écoute ──
  creerGroupe(G.bots[V3], 'Triche');
  await sleep(1500);
  check(groupeDe(V3) === null, 'LG6-20 un joueur ne peut pas créer de groupe du vocal', String(groupeDe(V3)));
  creerGroupe(hors, 'Hors');
  await sleep(1500);
  check(groupeDe(HORS) === 'Hors', 'LG6-21 qui ne joue pas crée son groupe normalement', String(groupeDe(HORS)));
  G.bots[HORS].chat('/voicechat leave'); await sleep(800);
  L.rcon(`op ${V2}`);
  await sleep(500);
  n0 = G.bots[V2].inbox.length;
  G.bots[V2].chat('/ecoute'); await sleep(900);
  check(/Tu joues au Loup-Garou :.*pas d'écoute/.test(G.depuis(G.bots[V2], n0)), 'LG6-22 /ecoute refusée à un joueur (même op)', G.depuis(G.bots[V2], n0));
  L.rcon(`deop ${V2}`);
  n0 = G.bots[HORS].inbox.length;
  G.bots[HORS].chat('/ecoute'); await sleep(900);
  check(/Écoute activée/.test(G.depuis(G.bots[HORS], n0)), 'LG6-23 l\'admin qui ne joue pas peut écouter', G.depuis(G.bots[HORS], n0));

  // ── la nuit ──
  await G.temps(14001, 3000);
  inf = info();
  check(NOMS.every((n) => !new RegExp(n + ' écoute \\[[^\\]]*village').test(inf)), 'LG6-24 la nuit, plus personne n\'écoute la radio du village');
  await tenirObjet(G.bots[V1], 'radio-village');
  await sleep(800);
  m = marque();
  await parler(V1);
  check(autres.every((n) => recu(m, n, V1, radio(V1)) === 0), 'LG6-25 radio du village la nuit : personne ne la reçoit');
  await mainsVides(G.bots[V1]);
  // un loup à 3 blocs d'un villageois parle dans sa radio : la meute l'entend, le villageois aussi (de vive voix)
  const pv = L.serverPos(V1);
  await G.aller(G.bots[W1], Math.floor(pv.x) + 3.5, Math.floor(pv.z) + 0.5);
  await tenirObjet(G.bots[W1], 'radio-loups');
  await sleep(800);
  m = marque();
  await parler(W1);
  check(recu(m, W2, W1, radio(W1)) >= 20, 'LG6-26 radio des loups la nuit : l\'autre loup la reçoit', String(recu(m, W2, W1, radio(W1))));
  check(recu(m, V1, W1, proche()) >= 20 && recu(m, V1, W1, radio(W1)) === 0, 'LG6-27 … et le villageois à 3 blocs l\'entend de vive voix (pas par la radio)', `${recu(m, V1, W1, proche())} / radio ${recu(m, V1, W1, radio(W1))}`);
  // le chat écrit de la meute
  n0 = G.bots[W2].inbox.length;
  const pw = L.serverPos(W1);
  await G.aller(G.bots[V2], Math.floor(pw.x) + 2.5, Math.floor(pw.z) + 0.5); // un villageois tout près du loup
  await sleep(600);
  const nV = G.bots[V2].inbox.length;
  G.bots[W1].chat('#on y va ce soir'); await sleep(1200);
  check(/\[Meute\].*on y va ce soir/.test(G.depuis(G.bots[W2], n0)) && !/on y va ce soir/.test(G.depuis(G.bots[V2], nV)), 'LG6-28 « #message » : lu par l\'autre loup, pas par le villageois à 2 blocs', G.depuis(G.bots[W2], n0));
  n0 = G.bots[V2].inbox.length;
  G.bots[V2].chat('/lg meute je suis un loup'); await sleep(900);
  check(/Seuls les loups vivants/.test(G.depuis(G.bots[V2], n0)), 'LG6-29 /lg meute refusé à un villageois');
  const nW = G.bots[W1].rendus.length;
  G.bots[V2].chat('#hashtag du village'); await sleep(1200);
  check(G.bots[W1].rendus.slice(nW).some((x) => /hashtag du village/.test(x)), 'LG6-29b « # » d\'un villageois : un message de proximité normal');
  check(!/on y va ce soir/.test(G.log(DIR)), 'LG6-30 le chat de la meute n\'est pas dans le journal pendant la partie');

  // ── un mort : le loup griffe V1 chez lui ──
  await G.chezSoi(V1);
  await tenirObjet(G.bots[W1], 'griffes');
  await frapper(G.bots[W1], V1);
  await G.chezSoi(W1);
  await G.temps(23001, 1500);
  await G.temps(0, 4000);
  const mortOk = /est mort/.test(G.bots[V2].inbox.slice(-30).join(' '));
  check(mortOk, 'LG6-31 à l\'aube, la victime est morte dans le jeu', G.bots[V2].inbox.slice(-6).join(' | '));
  // V3 abandonne : lui aussi est « mort » pour le vocal (§ 7.3)
  G.bots[V3].chat('/lg quitter'); await sleep(1500);
  await sleep(1000);
  // le mort parle à 3 blocs d'un vivant et de qui ne joue pas
  const p2 = L.serverPos(V2);
  await G.aller(G.bots[V1], Math.floor(p2.x) + 3.5, Math.floor(p2.z) + 0.5);
  await G.aller(G.bots[HORS], Math.floor(p2.x) + 1.5, Math.floor(p2.z) + 2.5);
  await sleep(1000);
  m = marque();
  await parler(V1);
  check(recu(m, V2, V1) === 0, 'LG6-32 un mort est muet pour un vivant, même à 3 blocs', String(recu(m, V2, V1)));
  check(recu(m, HORS, V1, proche()) === 0, 'LG6-33 … et pour qui ne joue pas (tout près)');
  check(recu(m, V3, V1, audela(V1)) >= 20, 'LG6-34 un autre mort (loin, parti de la partie) l\'entend', String(recu(m, V3, V1, audela(V1))));
  check(recu(m, HORS, V1, ecoute(V1)) >= 20, 'LG6-35 l\'écoute admin l\'entend (annoncée comme toujours)', String(recu(m, HORS, V1, ecoute(V1))));
  // le mort entend les vivants
  m = marque();
  await parler(V2);
  check(recu(m, V1, V2, proche()) >= 20, 'LG6-36 un mort entend les vivants près de lui', String(recu(m, V1, V2, proche())));
  // chat au-delà
  const nm = G.bots[V3].rendus.length; const nv = G.bots[V2].rendus.length; const nh = G.bots[HORS].rendus.length;
  G.bots[V1].chat('je suis mort ici'); await sleep(1200);
  check(G.bots[V3].rendus.slice(nm).some((x) => /Au-delà.*je suis mort ici/.test(x)), 'LG6-37 chat d\'un mort : « [Au-delà] » chez les autres morts, où qu\'ils soient', G.bots[V3].rendus.slice(nm).join(' | '));
  check(!G.bots[V2].rendus.slice(nv).some((x) => /je suis mort ici/.test(x)) && !G.bots[HORS].rendus.slice(nh).some((x) => /je suis mort ici/.test(x) && !/Écoute/.test(x)),
    'LG6-38 … le vivant à 3 blocs ne le lit pas, ni celui qui ne joue pas (sauf en écoute)');
  check(/Au-delà.*je suis mort ici/.test(G.log(DIR)), 'LG6-39 … et il reste dans le journal du serveur (transparence)');
  // V3 a fait /lg quitter (parti) : ceux qui ne jouent pas l'entendent de nouveau de près, les vivants jamais (sceptique 2.4.0, point 3)
  await G.aller(G.bots[V3], Math.floor(p2.x) + 2.5, Math.floor(p2.z) - 1.5);
  await sleep(1000);
  m = marque();
  await parler(V3);
  check(recu(m, HORS, V3, proche()) >= 20 && recu(m, HORS, V3, ecoute(V3)) === 0, 'LG6-39b un parti (/lg quitter) : celui qui ne joue pas l\'entend de près, normalement (pas en double par l\'écoute)',
    `proche=${recu(m, HORS, V3, proche())} écoute=${recu(m, HORS, V3, ecoute(V3))}`);
  check(recu(m, V2, V3) === 0, 'LG6-39c … le vivant à côté ne l\'entend toujours pas', String(recu(m, V2, V3)));
  check(recu(m, V1, V3, audela(V3)) >= 20, 'LG6-39d … le mort l\'entend (au-delà)', String(recu(m, V1, V3, audela(V3))));
  const nh2 = G.bots[HORS].rendus.length; const nv2 = G.bots[V2].rendus.length;
  G.bots[V3].chat('le parti parle'); await sleep(1200);
  check(G.bots[HORS].rendus.slice(nh2).some((x) => /le parti parle/.test(x) && !/Écoute/.test(x)) && !G.bots[V2].rendus.slice(nv2).some((x) => /le parti parle/.test(x)),
    'LG6-39e chat d\'un parti : lu par celui qui ne joue pas, pas par le vivant', G.bots[HORS].rendus.slice(nh2).join(' | ').slice(0, 200));

  // ── fin : tout revient ──
  G.bots[HORS].chat('/ecoute off'); await sleep(600);
  G.bots.LgAlex.chat('/lg arreter'); await sleep(3000);
  check(/on y va ce soir/.test(G.log(DIR)), 'LG6-40 à la fin, le chat de la meute entre dans le journal');
  inf = info();
  check(NOMS.every((n) => !new RegExp(n + ' écoute \\[[^\\]]*(village|meute)').test(inf)), 'LG6-41 plus aucune radio du jeu');
  if (DAN) {
    for (const it of G.bots.LgDan.inventory.items().filter((i) => i.name === 'echo_shard')) { await G.bots.LgDan.equip(it, 'hand'); await sleep(300) }
    await sleep(800);
    check(/LgDan écoute \[7\]/.test(info()), 'LG6-42 le talkie normal du joueur remarche', info().split('\n').filter((l) => /LgDan/.test(l)).join(' / '));
  } else check(true, 'LG6-42 (talkie : LgDan était loup)');
  n0 = G.bots[HORS].inbox.length;
  G.bots[V2].chat('!la partie est finie'); await sleep(900);
  check(/la partie est finie/.test(G.depuis(G.bots[HORS], n0)), 'LG6-43 « ! » remarche après la partie');
  creerGroupe(G.bots[V3], 'Apres');
  await sleep(1500);
  check(groupeDe(V3) === 'Apres', 'LG6-44 les groupes du vocal remarchent', String(groupeDe(V3)));
  m = marque();
  await G.aller(G.bots[V1], Math.floor(p2.x) + 3.5, Math.floor(p2.z) + 0.5);
  await sleep(600);
  await parler(V1);
  check(recu(m, V2, V1, proche()) >= 20, 'LG6-45 l\'ancien mort est de nouveau entendu', String(recu(m, V2, V1, proche())));
  const errs = G.erreurs(DIR);
  check(errs.length === 0, 'LG6-46 aucune erreur dans le journal du serveur', errs.slice(0, 3).join(' | '));
  for (const k of Object.keys(svc)) svc[k].close();
  for (const b of Object.values(G.bots)) b.quit();
  L.rcon(`deop ${HORS}`);
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.log('ERREUR', e); process.exit(3) });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4) }, 420000);
