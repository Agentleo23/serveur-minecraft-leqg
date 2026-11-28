// Chat signé : le texte d'origine ne doit JAMAIS partir quand le serveur change un message (mot censuré,
// préfixe « ! » retiré). En production (online-mode + enforce-secure-profile), un paquet player_chat transporte
// le texte SIGNÉ tel que tapé (corps « signé ») et notre ligne n'en est que l'habillage (contenu non signé) : le
// vrai jeu montre alors l'original au survol de la marque « Message modifié par le serveur », et à la place de
// notre ligne avec l'option « Tchat sécurisé ». Le banc est hors ligne (pas de signature), mais le paquet a la
// même forme : on vérifie donc les PAQUETS bruts reçus par les bots.
//  1. message ordinaire : reste un player_chat (corps = texte tapé, contenu non signé = « [Proche] … »), copie
//     « 👂 [Écoute] » pour l'admin en écoute, ligne console ;
//  2. message censuré, « !message », « !message » censuré, censuré sans personne à portée : aucun player_chat ne
//     contient le texte d'origine, la ligne finale arrive en system_chat (auteur, proche, admin en écoute), seule
//     l'alerte aux modérateurs cite l'original, la console note la ligne censurée ;
//  3. « ! » seul et joueur muet : comportement inchangé ;
//  4. /ecoute : « tu entends tout le vocal » seulement pour un admin qui l'entend (sans le mod, mod non connecté,
//     mod connecté via svc-client.js).
// Usage : node social-signe.js <port-jeu> <port-rcon> <dossier-serveur>   (serveur AVEC Simple Voice Chat)
// Variable VERBOSE=1 : affiche les paquets de chat reçus.
const fs = require('fs');
const path = require('path');
const { rcon } = require('./rcon-client');
const { SvcClient } = require('./svc-client');
const L = require('./social-lib');

const { sleep, check, has, lines, waitFor, E } = L;
const port = parseInt(process.argv[2] || '25654');
const rconPort = parseInt(process.argv[3] || '25754');
const serverDir = process.argv[4] || '.';
const N = { A: 'Alice', B: 'Bob', C: 'Carole', M: 'Modo' };
const SVC_COMPAT = 20; // Voicechat.COMPATIBILITY_VERSION de SVC 2.6.27 (cf. svc-client.js)

// NBT (1.20.3+) → objet JSON de composant texte
function simplifyNbt(n) {
  if (n == null || typeof n !== 'object') return n;
  if ('type' in n && 'value' in n) {
    switch (n.type) {
      case 'compound': { const o = {}; for (const k of Object.keys(n.value)) o[k] = simplifyNbt(n.value[k]); return o; }
      case 'list': return (n.value.value || []).map((v) => simplifyNbt({ type: n.value.type, value: v }));
      default: return n.value;
    }
  }
  if (Array.isArray(n)) return n.map(simplifyNbt);
  const o = {}; for (const k of Object.keys(n)) o[k] = simplifyNbt(n[k]); return o;
}
function decode(bot, raw) {
  if (raw == null) return null;
  try {
    const CM = require('prismarine-chat')(bot.registry);
    return E(CM.fromNotch(typeof raw === 'string' ? raw : JSON.stringify(simplifyNbt(raw))).toString());
  } catch (e) { return JSON.stringify(raw); }
}

/** Note TOUS les paquets de chat reçus (bruts + décodés). */
function capture(bot, name) {
  bot.packets = [];
  bot._client.on('packet', (data, meta) => {
    if (!['player_chat', 'system_chat', 'profileless_chat'].includes(meta.name)) return;
    const p = { t: Date.now(), name: meta.name, json: JSON.stringify(data) };
    if (meta.name === 'player_chat') {
      p.signed = data.plainMessage;
      p.text = decode(bot, data.unsignedChatContent) ?? data.plainMessage;
    } else if (meta.name === 'system_chat') {
      if (data.isActionBar) return; // barre d'action (indicateur d'écoute…)
      p.text = decode(bot, data.content);
    } else {
      p.text = decode(bot, data.message);
    }
    bot.packets.push(p);
    if (process.env.VERBOSE) console.log(`   [${name}|${meta.name}] ${p.signed !== undefined ? `signé « ${p.signed} » / ` : ''}${p.text}`);
  });
}
const since = (bot, t) => bot.packets.filter((p) => p.t >= t);
const leaks = (bot, t, needle) => since(bot, t).filter((p) => p.json.includes(needle));
const sys = (bot, t, re) => since(bot, t).some((p) => p.name === 'system_chat' && re.test(p.text));
const show = (bot, t) => since(bot, t).map((p) => `${p.name}: ${p.signed !== undefined ? `« ${p.signed} » → ` : ''}${p.text}`).join(' | ') || '(rien)';
const serverLog = () => { try { return fs.readFileSync(path.join(serverDir, 'server.log'), 'utf8'); } catch (e) { return ''; } };

async function main() {
  const r = await rcon(rconPort, 'test');
  const bots = {};
  for (const k of Object.keys(N)) {
    bots[k] = await L.makeBot(port, N[k]);
    capture(bots[k], N[k]);
    await sleep(300);
  }
  const tJoinM = Date.now();
  await sleep(1500);
  for (const k of Object.keys(N)) {
    await r.cmd(`unmute ${N[k]}`);
    await r.cmd(`gamemode creative ${N[k]}`); // créatif : la Brume ne les repousse pas
  }
  for (const k of ['A', 'B', 'C']) await r.cmd(`deop ${N[k]}`);
  await r.cmd(`op ${N.M}`);
  await r.cmd('leqg debug chat on');
  await r.cmd(`tp ${N.A} 2000.5 150 2000.5`);
  await r.cmd(`tp ${N.B} 2003.5 150 2000.5`); // à 3 blocs d'Alice
  await r.cmd(`tp ${N.C} 1700.5 150 2000.5`); // seule, à 300 blocs
  await r.cmd(`tp ${N.M} 2000.5 150 2300.5`); // admin, à 300 blocs
  await sleep(3500);
  let t = Date.now();
  bots.M.chat('/ecoute');
  await sleep(1000);
  check(has(bots.M, /Écoute activée : tout le serveur/, t), 'préparation : Modo en /ecoute', lines(bots.M, t).join(' | '));

  // ── 1. message ordinaire : chemin signé inchangé ──
  const normal = 'bonjour Bob, tout va bien ?';
  t = Date.now();
  bots.A.chat(normal);
  await sleep(1300);
  const bobN = since(bots.B, t).filter((p) => p.json.includes('tout va bien'));
  check(bobN.length === 1 && bobN[0].name === 'player_chat' && bobN[0].signed === normal && bobN[0].text === `[Proche] Alice » ${normal}`,
    'ordinaire : Bob reçoit un player_chat (corps = texte tapé, rendu « [Proche] Alice » … »)', show(bots.B, t));
  const modN = since(bots.M, t).filter((p) => p.json.includes('tout va bien'));
  check(modN.length === 1 && modN[0].name === 'player_chat' && modN[0].signed === normal
    && /^◆ \[Écoute\] \(\d+ m\) Alice » bonjour Bob, tout va bien \?$/.test(modN[0].text),
  'ordinaire : l\'admin en écoute reçoit sa copie « 👂 [Écoute] (300 m) » (player_chat)', show(bots.M, t));
  check(leaks(bots.C, t, 'tout va bien').length === 0, 'ordinaire : Carole (loin) ne reçoit rien');
  check(serverLog().includes(`[Proche → 1 +1 écoute] Alice » ${normal}`), 'ordinaire : ligne console « [Proche → 1 +1 écoute] »');
  check(/\[debug:chat\] Alice \[proche\] → 1 lecteur\(s\), 1 en écoute\n/.test(serverLog()), 'ordinaire : journal de débogage (message signé)');

  // ── 2a. message censuré (proximité) ──
  t = Date.now();
  bots.A.chat('t\'es vraiment un connard');
  await sleep(1300);
  for (const k of ['A', 'B', 'C']) {
    check(leaks(bots[k], t, 'connard').length === 0, `censuré : AUCUN paquet de ${N[k]} ne contient l'original`, show(bots[k], t));
  }
  check(since(bots.B, t).every((p) => p.name !== 'player_chat'), 'censuré : aucun player_chat (rien de signé) chez Bob', show(bots.B, t));
  check(sys(bots.B, t, /^\[Proche\] Alice » t'es vraiment un \*\*\*$/), 'censuré : Bob reçoit « [Proche] Alice » t\'es vraiment un *** » (system_chat)', show(bots.B, t));
  check(sys(bots.A, t, /^\[Proche\] Alice » t'es vraiment un \*\*\*$/), 'censuré : Alice voit sa ligne censurée', show(bots.A, t));
  check(sys(bots.M, t, /^◆ \[Écoute\] \(\d+ m\) Alice » t'es vraiment un \*\*\*$/), 'censuré : l\'admin en écoute reçoit sa copie 👂 censurée (system_chat)', show(bots.M, t));
  const modLeak = leaks(bots.M, t, 'connard');
  check(modLeak.length === 1 && modLeak[0].name === 'system_chat' && /⚠ Filtre » Alice : « t'es vraiment un connard » \(connard\)/.test(modLeak[0].text),
    'censuré : chez l\'admin, seule l\'alerte du filtre cite l\'original', modLeak.map((p) => `${p.name}: ${p.text}`).join(' | '));
  let log = serverLog();
  check(log.includes('[Proche → 1 +1 écoute] Alice » t\'es vraiment un ***'), 'censuré : la console note la ligne censurée');
  check(log.includes('[Filtre] Alice (proche, censuré) : t\'es vraiment un connard'), 'censuré : le journal du filtre garde l\'original');
  check(!log.split('\n').some((l) => l.includes('» t\'es vraiment un connard')), 'censuré : aucune ligne de chat non censurée dans la console');
  check(log.includes('[debug:chat] Alice [proche] → 1 lecteur(s), 1 en écoute (ligne du serveur)'), 'censuré : journal de débogage « (ligne du serveur) »');

  // ── 2b. « !message » (global, rien de censuré) ──
  t = Date.now();
  bots.A.chat('!salut tout le monde');
  await sleep(1300);
  for (const k of Object.keys(N)) {
    check(since(bots[k], t).every((p) => p.name !== 'player_chat' || !p.json.includes('salut tout le monde')),
      `« ! » : aucun player_chat chez ${N[k]} (ni « !salut… » signé, ni marque « modifié »)`, show(bots[k], t));
    check(sys(bots[k], t, /^\[Global\] Alice » salut tout le monde$/), `« ! » : ${N[k]} reçoit « [Global] Alice » salut tout le monde »`, show(bots[k], t));
  }
  check(serverLog().includes('[Global] Alice » salut tout le monde'), '« ! » : ligne console « [Global] »');
  check(serverLog().includes('[debug:chat] Alice [global] → 3 lecteur(s), 0 en écoute (ligne du serveur)'), '« ! » : journal de débogage « (ligne du serveur) »');
  check(!has(bots.A, 'Personne ne t’entend', t), '« ! » : pas de rappel « Personne ne t’entend »');

  // ── 2c. « !message » censuré (après le délai anti-avalanche des alertes) ──
  await sleep(3200);
  t = Date.now();
  bots.A.chat('!bande de connards');
  await sleep(1300);
  for (const k of ['A', 'B', 'C']) {
    check(leaks(bots[k], t, 'connard').length === 0, `« ! » censuré : aucun paquet de ${N[k]} ne contient l'original`, show(bots[k], t));
  }
  for (const k of Object.keys(N)) {
    check(sys(bots[k], t, /^\[Global\] Alice » bande de \*\*\*$/), `« ! » censuré : ${N[k]} reçoit « [Global] Alice » bande de *** »`, show(bots[k], t));
  }
  check(leaks(bots.M, t, 'connard').every((p) => p.name === 'system_chat' && /Filtre/.test(p.text)), '« ! » censuré : chez l\'admin, seule l\'alerte cite l\'original', show(bots.M, t));
  log = serverLog();
  check(log.includes('[Global] Alice » bande de ***') && log.includes('[Filtre] Alice (global, censuré) : bande de connards'),
    '« ! » censuré : console = ligne censurée + journal du filtre');

  // ── 2d. censuré, personne à portée (seul l'admin en écoute) ──
  t = Date.now();
  bots.C.chat('espèce de connard');
  await sleep(1600);
  check(sys(bots.C, t, /^\[Proche\] Carole » espèce de \*\*\*$/), 'seule et censurée : Carole voit sa ligne censurée', show(bots.C, t));
  check(has(bots.C, 'Personne ne t’entend', t), 'seule et censurée : rappel « Personne ne t’entend… »', lines(bots.C, t).join(' | '));
  check(sys(bots.M, t, /^◆ \[Écoute\] \(\d+ m\) Carole » espèce de \*\*\*$/), 'seule et censurée : copie 👂 censurée pour l\'admin', show(bots.M, t));
  check(['A', 'B'].every((k) => leaks(bots[k], t, 'espèce de').length === 0), 'seule et censurée : Alice et Bob ne reçoivent rien');
  check(leaks(bots.C, t, 'connard').length === 0 && leaks(bots.M, t, 'connard').every((p) => /Filtre/.test(p.text)),
    'seule et censurée : l\'original n\'apparaît que dans l\'alerte', show(bots.M, t));
  check(serverLog().includes('[Proche → 0 +1 écoute] Carole » espèce de ***'), 'seule et censurée : console « [Proche → 0 +1 écoute] »');

  // ── 3. « ! » seul et joueur muet : inchangés ──
  t = Date.now();
  bots.A.chat('!');
  await sleep(1200);
  const bang = since(bots.B, t).filter((p) => p.name === 'player_chat' && p.signed === '!');
  check(bang.length === 1 && bang[0].text === '[Proche] Alice » !', '« ! » seul : message de proximité signé, comme avant', show(bots.B, t));
  const mu = await r.cmd(`mute ${N.B} 1 test du banc`);
  await sleep(600);
  t = Date.now();
  bots.B.chat('je parle alors que je suis muet, connard');
  bots.B.chat('!et en global');
  await sleep(1300);
  check(['A', 'C', 'M'].every((k) => leaks(bots[k], t, 'je parle alors').length === 0 && leaks(bots[k], t, 'et en global').length === 0),
    'muet : rien ne part (ni proche, ni « ! »)', mu.trim());
  check(has(bots.B, /Tu es muet \(chat et vocal\)/, t), 'muet : l\'auteur est prévenu', lines(bots.B, t).join(' | '));
  await r.cmd(`unmute ${N.B}`);
  await sleep(600);
  t = Date.now();
  bots.B.chat('me revoilà');
  await sleep(1200);
  check(since(bots.A, t).some((p) => p.name === 'player_chat' && p.signed === 'me revoilà'), 'après unmute : message signé normal', show(bots.A, t));

  // ── 4. /ecoute : promesse du vocal ──
  bots.M.chat('/ecoute off');
  const wait = 16500 - (Date.now() - tJoinM); // délai de détection du mod (voix.yml : 15 s)
  if (wait > 0) await sleep(wait);
  t = Date.now();
  bots.M.chat('/ecoute');
  await sleep(1000);
  check(has(bots.M, /Écoute activée : tout le serveur\. Tu lis tout le chat \(hors de portée : ◆ \[Écoute\], messages privés compris\)\. \(Tu n’as pas le mod vocal : seul le chat écrit te parvient\.\)/, t)
    && !has(bots.M, 'tu entends tout le vocal', t), '/ecoute sans le mod : « seul le chat écrit te parvient », pas de promesse du vocal', lines(bots.M, t).join(' | '));
  t = Date.now();
  bots.M.chat(`/ecoute ${N.B}`);
  await sleep(1000);
  check(has(bots.M, /Écoute ciblée : Bob\. Tu lis ses messages, où qu’il soit\. \(Tu n’as pas le mod vocal : seul le chat écrit te parvient\.\)/, t)
    && !has(bots.M, 'tu entends sa voix', t), '/ecoute <joueur> sans le mod : idem', lines(bots.M, t).join(' | '));
  bots.M.chat('/ecoute off');
  await sleep(500);

  // admin AVEC le mod, connecté au vocal (faux client SVC)
  const v = await L.makeBot(port, 'ModoVocal');
  capture(v, 'ModoVocal');
  const svc = new SvcClient(v);
  let svcOk = true;
  try { await svc.connect(); } catch (e) { svcOk = false; console.log('connexion vocale ModoVocal : ' + e.message); }
  await r.cmd('op ModoVocal');
  await sleep(1500);
  t = Date.now();
  v.chat('/ecoute');
  await sleep(1000);
  check(svcOk && has(v, /Écoute activée : tout le serveur\. Tu lis tout le chat \(hors de portée : ◆ \[Écoute\], messages privés compris\) et tu entends tout le vocal\./, t)
    && !has(v, 'seul le chat écrit', t), '/ecoute avec le mod connecté : « et tu entends tout le vocal », sans note', lines(v, t).join(' | '));
  v.chat('/ecoute off');
  // écoute du vocal coupée dans voix.yml (ecoute.active: false) : plus de promesse non plus
  const voixPath = path.join(serverDir, 'plugins', 'LEQG', 'voix.yml');
  const voix = fs.readFileSync(voixPath, 'utf8');
  const voixOff = voix.replace(/(\necoute:\n(?: {2}#.*\n)*) {2}active: true\n/, '$1  active: false\n');
  check(voixOff !== voix, 'préparation : ecoute.active passé à false dans voix.yml');
  fs.writeFileSync(voixPath, voixOff);
  await r.cmd('leqg reload');
  await sleep(500);
  t = Date.now();
  v.chat('/ecoute');
  await sleep(1000);
  check(has(v, /messages privés compris\)\. \(Vocal indisponible pour l’instant : seul le chat écrit est concerné\.\)/, t)
    && !has(v, 'tu entends tout le vocal', t), '/ecoute avec ecoute.active: false (voix.yml) : pas de promesse du vocal', lines(v, t).join(' | '));
  v.chat('/ecoute off');
  fs.writeFileSync(voixPath, voix);
  await r.cmd('leqg reload');

  // admin avec le mod qui ne se connecte pas au vocal (secret demandé, jamais d'UDP)
  const u = await L.makeBot(port, 'ModoSansUdp');
  capture(u, 'ModoSansUdp');
  const tJoinU = Date.now();
  u._client.write('custom_payload', { channel: 'minecraft:register', data: Buffer.from('voicechat:secret', 'utf8') });
  const req = Buffer.alloc(4); req.writeInt32BE(SVC_COMPAT);
  await sleep(300);
  u._client.write('custom_payload', { channel: 'voicechat:request_secret', data: req });
  await r.cmd('op ModoSansUdp');
  await sleep(1500);
  t = Date.now();
  u.chat('/ecoute');
  await sleep(1000);
  check(has(u, /Écoute activée : tout le serveur/, t) && !has(u, 'seul le chat écrit', t),
    '/ecoute juste après l\'arrivée (mod pas encore vérifié) : pas de note', lines(u, t).join(' | '));
  u.chat('/ecoute off');
  await sleep(Math.max(0, 16500 - (Date.now() - tJoinU)));
  const info = await r.cmd('leqg voix info');
  const line = (info.split('\n').find((l) => l.includes('ModoSansUdp')) || '').trim();
  t = Date.now();
  u.chat('/ecoute');
  await sleep(1000);
  check(has(u, /Tu lis tout le chat \(hors de portée : ◆ \[Écoute\], messages privés compris\)\. \(Ton mod vocal n’est pas connecté : seul le chat écrit te parvient pour l’instant\.\)/, t)
    && !has(u, 'tu entends tout le vocal', t), '/ecoute avec le mod NON connecté : « Ton mod vocal n’est pas connecté »', `${line} || ${lines(u, t).join(' | ')}`);
  u.chat('/ecoute off');
  await sleep(500);

  await r.cmd('leqg debug chat off');
  svc.close();
  for (const b of [...Object.values(bots), v, u]) b.quit();
  await sleep(800);
  r.close();
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 150000);
