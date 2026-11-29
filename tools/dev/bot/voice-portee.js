// Portée du vocal de proximité, mesurée avec de faux clients Simple Voice Chat (svc-client.js) : la voix normale, le
// chuchotement et le talkie-walkie arrivent-ils là où le pack le dit (voicechat-server.properties) ?
//
// Ce que fait Simple Voice Chat 2.6.27 (lu dans son code) : il envoie chaque paquet de voix à tous les joueurs à moins
// de « max_voice_distance + 1 » blocs (broadcast_range=-1), voix normale comme chuchotement, avec dans le paquet la
// portée à appliquer (max_voice_distance, ou whisper_distance pour un chuchotement) : c'est le mod du joueur qui fait
// baisser le son jusqu'à zéro à cette distance. LEQG, lui, n'envoie la radio qu'à ceux qui n'entendent pas déjà de
// vive voix (ignorer-si-proche), avec les mêmes portées, lues dans Simple Voice Chat au démarrage.
//
// 6 bots sur une plate-forme de verre (même hauteur : les distances sont exactes), avec V la voix et C le
// chuchotement attendus : Parleur (talkie-walkie allumé en main, canal 7), Voisin à C − 1 blocs (sans talkie-walkie),
// Moyen à C + 1, Pres à V − 1, Lisiere à V + 0,5 et Loin à V + 2 (talkie-walkies allumés sur le canal 7, rangés).
// Vérifié : portée annoncée à la connexion (V) et dans chaque paquet (V, ou C en chuchotant) ; voix normale reçue
// jusqu'à V + 1 blocs, plus au-delà ; radio seulement à ceux qui sont au-delà de V (ou de C en chuchotant) ;
// « leqg voix info » donne la même portée.
//
// Usage : node voice-portee.js <port-jeu> <port-rcon> <fichier tone.opus> [voix=25] [chuchotement=4]
// Prérequis : serveur de test avec LEQG, Simple Voice Chat et ViaVersion/ViaBackwards (start-test-server.sh … --prod,
// qui reprend voicechat-server.properties du pack) ; tone.opus : OpusTool gen (docs/dev/TESTING.md, astuce 5).
const mineflayer = require('mineflayer');
const fs = require('fs');
const { rcon } = require('./rcon-client');
const { SvcClient, nameUuid } = require('./svc-client');

const port = parseInt(process.argv[2] || '25615');
const rconPort = parseInt(process.argv[3] || '25715');
const toneFile = process.argv[4];
const V = parseFloat(process.argv[5] || '25');
const C = parseFloat(process.argv[6] || '4');
if (!toneFile || !(C + 1 < V - 1)) {
  console.log('Usage : node voice-portee.js <port-jeu> <port-rcon> <tone.opus> [voix=25] [chuchotement=4] (C + 1 < V − 1)');
  process.exit(2);
}
const X0 = 1000.5; const Y = 200; const Z = 1000.5;
const SPOTS = { Parleur: 0, Voisin: C - 1, Moyen: C + 1, Pres: V - 1, Lisiere: V + 0.5, Loin: V + 2 };
const WITH_RADIO = ['Parleur', 'Moyen', 'Pres', 'Lisiere', 'Loin'];
const FRAMES = 40;

const results = [];
function record(ok, name, detail) {
  results.push({ ok, name });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' — ' + detail : ''}`);
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const fmt = (n) => String(n).replace('.', ',');

function readFrames(file) {
  const b = fs.readFileSync(file);
  const n = b.readInt32BE(0);
  const frames = [];
  let o = 4;
  for (let i = 0; i < n; i++) { const len = b.readInt32BE(o); o += 4; frames.push(b.subarray(o, o + len)); o += len; }
  return frames;
}

async function makeBot(name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
  bot.on('kicked', (k) => console.log('KICKED', name, JSON.stringify(k)));
  bot.on('error', (e) => console.log('ERROR', name, e.message));
  await new Promise((res) => bot.once('spawn', res));
  return bot;
}

async function speak(svc, frames, firstSeq, whispering) {
  for (let i = 0; i < frames.length; i++) {
    svc.sendMic(frames[i], firstSeq + i, whispering);
    await sleep(20);
  }
  return firstSeq + frames.length + 1;
}

async function main() {
  const r = await rcon(rconPort, 'test');
  const frames = readFrames(toneFile).slice(0, FRAMES);
  const names = Object.keys(SPOTS);
  const bots = {};
  for (const n of names) { bots[n] = await makeBot(n); await sleep(300); }
  await sleep(1000);
  for (const n of names) {
    await r.cmd(`gamemode creative ${n}`);
    await r.cmd(`clear ${n}`);
  }
  // plate-forme de verre à Y − 1, assez longue pour tout le monde (forceload et fill : des numéros de blocs entiers)
  const [x1, z1, x2, z2] = [Math.floor(X0) - 3, Math.floor(Z) - 2, Math.floor(X0 + V) + 5, Math.floor(Z) + 2];
  console.log('  ' + (await r.cmd(`forceload add ${x1} ${z1} ${x2} ${z2}`)).trim());
  console.log('  ' + (await r.cmd(`fill ${x1} ${Y - 1} ${z1} ${x2} ${Y - 1} ${z2} minecraft:glass`)).trim());
  // toujours avec des décimales : /tp centre une coordonnée entière (« 1026 » → 1026,5)
  for (const n of names) await r.cmd(`tp ${n} ${(X0 + SPOTS[n]).toFixed(2)} ${Y}.0 ${Z.toFixed(2)} -90 0`);
  await sleep(3000);
  const placed = [];
  for (const n of names) {
    const pos = (await r.cmd(`data get entity ${n} Pos`)).trim();
    console.log('  ' + pos);
    const xyz = (pos.match(/-?\d+(?:\.\d+)?(?=d)/g) || []).map(Number);
    placed.push(xyz.length === 3 && Math.abs(xyz[0] - (X0 + SPOTS[n])) < 0.01 && Math.abs(xyz[1] - Y) < 0.01
      && Math.abs(xyz[2] - Z) < 0.01);
  }
  record(placed.every(Boolean), `les 6 bots debout sur la plate-forme (Y ${Y}), aux distances prévues du Parleur`,
    names.map((n) => `${n} ${fmt(SPOTS[n])}`).join(', '));
  for (const n of WITH_RADIO) await r.cmd(`radio donner ${n} 7`);
  await sleep(800);
  for (const n of WITH_RADIO) bots[n].chat('/radio on');
  await sleep(600);
  for (const n of WITH_RADIO.filter((x) => x !== 'Parleur')) bots[n].setQuickBarSlot(1); // radio rangée : écoute seulement
  await sleep(1500);

  const svc = {};
  for (const n of names) {
    svc[n] = new SvcClient(bots[n], { log: (m) => console.log(`  [svc ${n}] ${m}`) });
    try { await svc[n].connect(); } catch (e) { console.log('ERREUR connexion vocale', n, e.message); }
  }
  await sleep(1500);
  const announced = names.map((n) => svc[n].distance);
  record(announced.every((d) => d === V), `portée annoncée à la connexion : ${fmt(V)} blocs pour chacun`, announced.join(' / '));
  const info = await r.cmd('leqg voix info');
  console.log(info);
  record(info.includes(`Distance vocale ${fmt(V)} blocs, chuchotement ${fmt(C)} blocs.`),
    `leqg voix info : « Distance vocale ${fmt(V)} blocs, chuchotement ${fmt(C)} blocs. »`);
  record((info.match(/✔ connecté/g) || []).length === names.length, 'les 6 faux clients sont connectés au vocal');

  const P = svc.Parleur.uuid;
  const radioCh = nameUuid('leqg-radio:' + P);
  const mark = () => Object.fromEntries(names.map((n) => [n, svc[n].sounds.length]));
  const since = (m, n) => svc[n].sounds.slice(m[n]);
  const prox = (m, n) => since(m, n).filter((s) => s.type === 2 && s.sender === P && s.data.length > 0);
  const radio = (m, n) => since(m, n).filter((s) => s.type === 3 && s.channelId === radioCh && s.data.length > 0);
  const enough = (list) => list.length >= FRAMES * 0.9;
  const at = (n) => `${fmt(SPOTS[n])} blocs`;
  let seq = 1000;

  // ── 1. voix normale, talkie-walkie en main ──
  let m = mark();
  seq = await speak(svc.Parleur, frames, seq, false);
  await sleep(1200);
  for (const n of ['Voisin', 'Moyen', 'Pres', 'Lisiere']) {
    const got = prox(m, n);
    record(enough(got) && got.every((s) => s.distance === V && !s.whispering),
      `voix normale : ${n} (${at(n)}) reçoit la voix, portée ${fmt(V)} dans le paquet`,
      `${got.length}/${FRAMES}, portée ${[...new Set(got.map((s) => s.distance))].join('/')}`);
  }
  record(prox(m, 'Loin').length === 0, `voix normale : Loin (${at('Loin')}) ne reçoit rien en proximité`, `${prox(m, 'Loin').length}`);
  for (const n of ['Moyen', 'Pres']) {
    record(radio(m, n).length === 0, `voix normale : pas de radio pour ${n} (${at(n)}), qui entend de vive voix`, `${radio(m, n).length}`);
  }
  for (const n of ['Lisiere', 'Loin']) {
    record(enough(radio(m, n)), `voix normale : la radio porte jusqu'à ${n} (${at(n)}, au-delà de ${fmt(V)})`, `${radio(m, n).length}/${FRAMES}`);
  }
  await sleep(800);

  // ── 2. chuchotement, talkie-walkie en main ──
  m = mark();
  seq = await speak(svc.Parleur, frames, seq, true);
  await sleep(1200);
  const v = prox(m, 'Voisin');
  record(enough(v) && v.every((s) => s.distance === C && s.whispering),
    `chuchotement : Voisin (${at('Voisin')}) reçoit le chuchotement, portée ${fmt(C)} dans le paquet`,
    `${v.length}/${FRAMES}, portée ${[...new Set(v.map((s) => s.distance))].join('/')}`);
  const far = ['Moyen', 'Pres', 'Lisiere'].flatMap((n) => prox(m, n));
  record(far.every((s) => s.distance === C && s.whispering),
    `chuchotement : au-delà de ${fmt(C)} blocs, les paquets reçus disent portée ${fmt(C)} (le mod les rend muets)`,
    `${far.length} paquets, portée ${[...new Set(far.map((s) => s.distance))].join('/') || '—'}`);
  for (const n of ['Moyen', 'Pres', 'Lisiere', 'Loin']) {
    record(enough(radio(m, n)), `chuchotement : la radio porte jusqu'à ${n} (${at(n)}, au-delà de ${fmt(C)})`, `${radio(m, n).length}/${FRAMES}`);
  }
  record(prox(m, 'Loin').length === 0, `chuchotement : Loin (${at('Loin')}) ne reçoit rien en proximité`);

  for (const n of names) svc[n].close();
  for (const n of names) bots[n].quit();
  await sleep(500);
  await r.cmd(`forceload remove ${x1} ${z1} ${x2} ${z2}`);
  r.close();
  const failed = results.filter((x) => !x.ok).length;
  console.log(`\nRÉSULTAT : ${results.length - failed}/${results.length} réussis`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 120000);
