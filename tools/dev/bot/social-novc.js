// Serveur SANS Simple Voice Chat : le chat, /ecoute et /mute marchent, la radio explique que le vocal est
// indisponible, /leqg diag l'explique. Vérifie aussi la FIN AUTOMATIQUE d'un mute (1 min).
// Usage : node social-novc.js <port-jeu> <port-rcon>
const { rcon } = require('./rcon-client');
const L = require('./social-lib');

const { sleep, check, has, lines, waitFor } = L;
const port = parseInt(process.argv[2] || '25654');
const rconPort = parseInt(process.argv[3] || '25754');

async function main() {
  const r = await rcon(rconPort, 'test');
  const a = await L.makeBot(port, 'Admin');
  const e = await L.makeBot(port, 'Emetteur');
  await sleep(2000);
  await r.cmd('op Admin');
  await r.cmd('deop Emetteur');
  for (const n of ['Admin', 'Emetteur']) { await r.cmd(`gamemode creative ${n}`); await r.cmd(`clear ${n}`); await r.cmd(`unmute ${n}`); }
  await r.cmd('tp Admin 0.5 150 300.5');
  await r.cmd('tp Emetteur 0.5 150 0.5');
  await sleep(2500);

  let out = await r.cmd('leqg voix info');
  console.log(out);
  check(/Simple Voice Chat absent/.test(out), '/leqg voix info : SVC absent expliqué');
  out = await r.cmd('leqg diag voice');
  console.log(out);
  check(/Simple Voice Chat absent : radio et écoute vocale inactives/.test(out), '/leqg diag voice : explique l\'absence de SVC');
  out = await r.cmd('leqg diag chat');
  check(/Vocal indisponible/.test(out), '/leqg diag chat : /ecoute ne couvre que le chat écrit');

  let t = Date.now();
  a.chat('/ecoute');
  await sleep(1000);
  check(has(a, /Écoute activée : tout le serveur.*Vocal indisponible pour l’instant : seul le chat écrit est concerné/, t), '/ecoute sans SVC : prévient que seul le chat est concerné', lines(a, t).join(' | '));
  check(has(a, /Écoute : tout le serveur/, t, 'actionbar'), '/ecoute sans SVC : indicateur présent');
  t = Date.now();
  e.chat('un message lointain');
  await sleep(900);
  check(has(a, /\[Écoute\] \(\d+ m\) Emetteur » un message lointain/, t), '/ecoute sans SVC : chat hors de portée copié');

  t = Date.now();
  e.chat('/radio');
  await sleep(900);
  check(has(e, /Le vocal n'est pas actif sur le serveur : la radio reste muette/, t), '/radio sans SVC : explique que le vocal est indisponible', lines(e, t).slice(-3).join(' | '));
  await r.cmd('radio donner Emetteur 3');
  await sleep(600);
  t = Date.now();
  e.chat('/radio on');
  await sleep(900);
  check(has(e, /Le vocal n'est pas actif sur le serveur : ton poste grésille dans le vide/, t), '/radio on sans SVC : conseil « le vocal n\'est pas actif »', lines(e, t).join(' | '));

  // fin automatique d'un mute
  t = Date.now();
  out = await r.cmd('mute Emetteur 1 essai');
  check(/Emetteur est muet \(chat et vocal\) pour 1 min/.test(out), '/mute 1 (console)', out.trim());
  await sleep(800);
  e.chat('je suis muet');
  await sleep(800);
  check(!has(a, /je suis muet/, t) && has(e, /Tu es muet/, t), 'muet : bloqué');
  const ended = await waitFor(() => has(e, /Tu peux de nouveau parler/, t), 75000, 500);
  const at = e.log.find((x) => x.t >= t && /Tu peux de nouveau parler/.test(L.E(x.text)));
  check(ended, 'fin automatique du mute : le joueur est prévenu', at ? `après ${((at.t - t) / 1000).toFixed(1)} s` : 'jamais');
  t = Date.now();
  e.chat('libre à nouveau');
  await sleep(900);
  check(has(a, /libre à nouveau/, t), 'après la fin du mute : le chat repart');
  out = await r.cmd('leqg chat');
  check(/Muets : aucun|Muets :\s*aucun/.test(out) || !/Emetteur/.test(out.split('Muets')[1] || ''), '/leqg chat : plus muet', (out.split('\n').find((l) => /Muets/.test(l)) || '').trim());

  a.chat('/ecoute off');
  await sleep(400);
  a.quit();
  e.quit();
  await sleep(500);
  r.close();
  process.exit(L.summary() ? 1 : 0);
}

main().catch((err) => { console.log('ERREUR', err); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 150000);
