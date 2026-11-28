// Parcours de connexion (module social intégré) : message de transparence (texte exact + lien du guide),
// détection du mod vocal ~15 s après l'arrivée (une seule fois, jamais pour qui a le mod), messages d'arrivée,
// et cohabitation des barres d'action (indicateur /ecoute ↔ messages du talkie-walkie).
// Usage : node social-join.js <port-jeu> <port-rcon> [sans-svc]
const { rcon } = require('./rcon-client');
const { SvcClient } = require('./svc-client');
const L = require('./social-lib');

const { sleep, check, has, count, lines, waitFor } = L;
const port = parseInt(process.argv[2] || '25654');
const rconPort = parseInt(process.argv[3] || '25754');
const noSvc = process.argv[4] === 'sans-svc';
const GUIDE = 'https://github.com/Agentleo23/serveur-minecraft-leqg/blob/HEAD/docs/GUIDE-JOUEUR.md';
const TRANSPARENCE = '◆ Vocal de proximité actif (mod Simple Voice Chat). Pour la modération, le staff peut écouter le vocal et lire le chat. Le vocal n’est jamais enregistré ; le chat écrit reste dans le journal du serveur. [Guide du joueur]';

function rawCapture(bot) {
  bot.raw = [];
  const push = (d) => bot.raw.push({ t: Date.now(), json: JSON.stringify(d) });
  bot._client.on('system_chat', (d) => push(d.content));
}

async function main() {
  const r = await rcon(rconPort, 'test');
  const stamp = Date.now() % 100000;
  const names = { S: 'SansMod' + stamp, A: 'AvecMod' + stamp, W: 'Ancien' };
  const w = await L.makeBot(port, names.W); // un joueur déjà là, qui voit les arrivées
  await sleep(1500);

  const t0 = Date.now();
  const s = await L.makeBot(port, names.S);
  rawCapture(s);
  const a = await L.makeBot(port, names.A);
  rawCapture(a);
  let svcA = null;
  if (!noSvc) {
    svcA = new SvcClient(a);
    try { await svcA.connect(); } catch (e) { console.log('connexion vocale AvecMod : ' + e.message); }
  }
  check(has(w, new RegExp(`Première venue au QG pour ${names.S} : bienvenue parmi nous !`), t0), 'première arrivée annoncée (« Première venue au QG »)', lines(w, t0).join(' | '));

  await sleep(4000);
  const tr = lines(s, t0).filter((x) => L.E(x).includes('Vocal de proximité actif'));
  check(tr.length === 1 && L.E(tr[0]).trim() === TRANSPARENCE, 'transparence : texte exact, une seule fois', tr.map((x) => L.E(x)).join(' || '));
  check(has(s, /◆ Ici, le chat est de proximité : seuls les joueurs à moins de 48 blocs te lisent\. Commence par ! \(ou \/g\) pour parler à tout le monde\./, t0),
    'transparence : ligne du chat de proximité');
  const rawTr = s.raw.find((x) => x.json.includes('jamais enregistr'));
  check(rawTr && rawTr.json.includes('open_url') && rawTr.json.includes(GUIDE), 'transparence : [Guide du joueur] ouvre le guide', rawTr ? '' : 'message brut introuvable');

  // détection du mod (~15 s)
  const got = await waitFor(() => has(s, /Tu n'as pas le mod Simple Voice Chat/, t0), 20000, 200);
  const at = s.log.find((e) => e.t >= t0 && /Tu n'as pas le mod Simple Voice Chat/.test(L.E(e.text)));
  if (noSvc) {
    check(!got, 'sans SVC : aucun message « mod manquant »');
  } else {
    check(got && at.t - t0 > 13000 && at.t - t0 < 19000, 'mod absent : message ~15 s après l\'arrivée', at ? `${((at.t - t0) / 1000).toFixed(1)} s` : 'jamais');
    const rawMod = s.raw.find((x) => x.json.includes('Simple Voice Chat') && x.json.includes('open_url'));
    check(!!rawMod && rawMod.json.includes(GUIDE), 'mod absent : bouton vers le guide');
  }
  await sleep(8000);
  check(count(s, /pas le mod Simple Voice Chat/, t0) <= 1, 'mod absent : au plus UN message (pas de doublon)', `${count(s, /pas le mod Simple Voice Chat/, t0)}`);
  check(!has(a, /pas le mod Simple Voice Chat|n'arrive pas à se connecter au serveur vocal/, t0), 'joueur AVEC le mod connecté : aucun avertissement');
  check(count(s, /Vocal de proximité actif/, t0) === 1, 'transparence toujours unique après 25 s');

  // ── barres d'action : l'indicateur /ecoute ne doit pas écraser aussitôt le message du talkie-walkie ──
  await r.cmd(`op ${names.W}`);
  await r.cmd(`gamemode creative ${names.W}`);
  await r.cmd(`clear ${names.W}`);
  await r.cmd(`radio donner ${names.W} 7`);
  await sleep(600);
  w.chat('/ecoute');
  await sleep(1500);
  const it = w.inventory.items().find((i) => i.name === 'echo_shard');
  if (it) await w.equip(it, 'hand');
  await sleep(1300); // juste avant un rafraîchissement de l'indicateur
  const tRadio = Date.now();
  w.activateItem();
  await sleep(200);
  w.deactivateItem();
  await sleep(2600);
  const ab = w.log.filter((e) => e.t >= tRadio && e.kind === 'actionbar').map((e) => ({ dt: e.t - tRadio, text: L.E(e.text) }));
  console.log('  barres d\'action : ' + ab.map((x) => `${x.dt} ms ${x.text}`).join(' | '));
  const radioMsg = ab.find((x) => /Talkie-walkie allumé/.test(x.text));
  const overwrite = radioMsg && ab.find((x) => x.dt > radioMsg.dt && /Écoute/.test(x.text));
  check(!!radioMsg, 'message « Talkie-walkie allumé » reçu');
  check(!overwrite || overwrite.dt - radioMsg.dt >= 1900, 'l\'indicateur /ecoute laisse le message du talkie-walkie visible ~2 s',
    overwrite ? `écrasé après ${overwrite.dt - radioMsg.dt} ms` : 'jamais écrasé pendant 2,6 s');
  w.chat('/ecoute off');
  await sleep(500);

  if (svcA) svcA.close();
  for (const b of [s, a, w]) b.quit();
  await sleep(500);
  r.close();
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 90000);
