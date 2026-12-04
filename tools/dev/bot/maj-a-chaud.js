// Banc « mise à jour à chaud » (2.4.1) : LEQG.jar est remplacé PENDANT que le serveur tourne, avec des joueurs en
// survie, aux mini-jeux (une partie de Spleef en cours) et dans une partie de Loup-Garou ; on se sert ensuite des
// commandes, menus, de leqg reload et de la radio, puis « leqg redemarrer 20s mise à jour ». Attendu : aucune exception
// dans le journal après le remplacement (ni LEQG, ni Simple Voice Chat), joueurs des mini-jeux rendus en survie avec
// leurs affaires, data.yml sauvé à l'arrêt, et au démarrage suivant c'est bien la nouvelle version qui tourne.
//
// Deux façons de remplacer le fichier, comme les panneaux d'hébergement :
//   sur-place  : le fichier est écrasé sur place (même fichier, contenu tronqué puis réécrit en deux fois : comme
//                « cat nouveau > LEQG.jar » ou un envoi qui écrase) ; leqg diag est lancé au milieu de la copie ;
//   remplacer  : le fichier est supprimé puis un nouveau est créé (leqg diag pendant qu'il n'y a plus de fichier).
//
// Usage (le banc démarre et arrête lui-même le serveur ; aucun serveur ne doit tourner dans <dossier>) :
//   python3 tools/dev/jar-autre-version.py plugin/target/LEQG-2.4.1.jar /tmp/nouveau.jar 2.4.2-test
//   LEQG_TEST_CACHE=<cache> PORT=25881 RCON=25981 node tools/dev/bot/maj-a-chaud.js <dossier> <avant.jar> <nouveau.jar> sur-place|remplacer
// YML=a.yml,b.yml : vérifie que ces fichiers de réglages, jamais modifiés, sont mis à jour au démarrage suivant.
// ANCIEN=1 : le jar « avant » est une version qui ne charge pas tout au démarrage (2.4.0) : les erreurs à l'arrêt sont
// comptées et affichées (pour la doc) au lieu de faire échouer le banc ; tout le reste est vérifié pareil.
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');
const { execFileSync, spawnSync } = require('child_process');

const [DIR, AVANT, NOUVEAU, MODE] = process.argv.slice(2);
if (!DIR || !AVANT || !NOUVEAU || !['sur-place', 'remplacer'].includes(MODE)) {
  console.error('usage : maj-a-chaud.js <dossier> <avant.jar> <nouveau.jar> sur-place|remplacer');
  process.exit(2);
}
const PORT = process.env.PORT || '25881';
const RCONP = process.env.RCON || '25981';
const ANCIEN = process.env.ANCIEN === '1';
const TOOLS = path.join(__dirname, '..');
const JAR = path.join(DIR, 'plugins', 'LEQG.jar');
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const versionDe = (f) => (execFileSync('unzip', ['-p', f, 'plugin.yml'], { encoding: 'utf8' }).match(/^version: '?([^'\n]+)'?/m) || [])[1];
const V_AVANT = versionDe(AVANT);
const V_NOUVEAU = versionDe(NOUVEAU);

function demarrer (jar, fresh) {
  const args = [DIR, PORT, RCONP, jar, '--prod'];
  if (fresh) args.push('--fresh');
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), args, { encoding: 'utf8', env: process.env });
  console.log('   ' + (r.stdout || '').trim().split('\n').pop());
  return /READY/.test(r.stdout || '');
}
const enMarche = () => { try { process.kill(parseInt(fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8')), 0); return true } catch (e) { return false } };
const journal = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const dim = (n) => L.serverDim(n) || (L.rcon(`data get entity ${n} Dimension`).match(/"([a-z_]+:[a-z_0-9]+)"/) || [])[1];
/** Un objet (id, nombre) dans l'inventaire ou le coffre de l'Ender du joueur connecté. */
function possede (n, champ, id, nombre) {
  const t = L.rcon(`data get entity ${n} ${champ}`);
  return t.split(/\},? ?\{/).some((o) => o.includes(`"minecraft:${id}"`) && new RegExp(`count: ${nombre}\\b`).test(o));
}
const kicks = {};
async function connecter (nom) {
  const b = await G.connecter(nom);
  b.on('kicked', (r) => { kicks[nom] = typeof r === 'string' ? r : JSON.stringify(r) });
  return b;
}
const quitter = async (b) => { try { b.quit() } catch (e) { /* déjà parti */ } await sleep(500) };

const SURV = 'MajSurvie';
const MJ = ['MajMj1', 'MajMj2'];
const LG = ['LgAlex', 'LgBea', 'LgCam', 'LgDan'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40] };
/** Affaires de survie de chacun : n diamants dans l'inventaire, n émeraudes dans le coffre de l'Ender. */
const AFFAIRES = { MajSurvie: 11, MajMj1: 12, MajMj2: 13, LgAlex: 14, LgBea: 15, LgCam: 16, LgDan: 17 };

(async () => {
  console.log(`== maj-a-chaud : ${MODE}, ${V_AVANT} → ${V_NOUVEAU}${ANCIEN ? ' (ANCIEN : erreurs seulement comptées)' : ''} ==`);
  check(V_AVANT && V_NOUVEAU && V_AVANT !== V_NOUVEAU, 'M0 deux versions différentes', `${V_AVANT} / ${V_NOUVEAU}`);
  check(demarrer(AVANT, true), 'M1 serveur démarré avec ' + V_AVANT);
  if (!ANCIEN) {
    check(/LEQG en mémoire : \d+ classes et \d+ fichiers .* lus en \d+ ms/.test(journal()), 'M1 tout le jar lu au démarrage',
      (journal().match(/LEQG en mémoire.*/) || [''])[0]);
  }
  L.rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful', 'gamerule spawn_monsters false', `op ${SURV}`);

  // ── tout le monde en jeu ──
  const s = await connecter(SURV);
  for (const n of [...MJ, ...LG]) await connecter(n);
  await sleep(1500);
  for (const [n, k] of Object.entries(AFFAIRES)) {
    L.rcon(`clear ${n}`, `give ${n} minecraft:diamond ${k}`, `item replace entity ${n} enderchest.0 with minecraft:emerald ${k}`);
  }
  await sleep(800);
  check(Object.entries(AFFAIRES).every(([n, k]) => possede(n, 'Inventory', 'diamond', k)), 'M2 affaires de survie données');

  // deux joueurs dans une partie de Spleef
  for (const n of MJ) {
    G.bots[n].chat('/minijeux');
    await waitFor(() => dim(n) === 'leqg:minijeux', 8000, 250);
  }
  check(MJ.every((n) => dim(n) === 'leqg:minijeux'), 'M3 deux joueurs au salon des mini-jeux');
  for (const n of MJ) { G.bots[n].chat('/qg rejoindre spleef'); await sleep(600) }
  L.rcon('leqg minijeux lancer spleef');
  await waitFor(() => MJ.every((n) => /^leqg:partie_spleef/.test(dim(n) || '')), 25000, 500);
  check(MJ.every((n) => /^leqg:partie_spleef/.test(dim(n) || '')), 'M3 partie de Spleef en cours', MJ.map(dim).join(' '));

  // une partie de Loup-Garou
  await G.preparerLieux(LG, DEC);
  const { roles } = await G.lancer('LgAlex', LG, ['loup-garou', 'voyante', 'villageois', 'villageois']);
  check(Object.values(roles).filter(Boolean).length === 4, 'M4 partie de Loup-Garou lancée', JSON.stringify(roles));

  // ── le remplacement ──
  const tailleAvant = journal().length;
  const inodeAvant = fs.statSync(JAR).ino;
  const neuf = fs.readFileSync(NOUVEAU);
  const moitie = Math.floor(neuf.length / 2);
  let diagMilieu;
  if (MODE === 'sur-place') {
    const fd = fs.openSync(JAR, 'w'); // tronqué, même fichier
    fs.writeSync(fd, neuf, 0, moitie, 0);
    fs.fsyncSync(fd);
    diagMilieu = L.rcon('leqg diag');
    fs.writeSync(fd, neuf, moitie, neuf.length - moitie, moitie);
    fs.closeSync(fd);
    check(fs.statSync(JAR).ino === inodeAvant, 'M5 écrasé sur place (même fichier)');
    if (!ANCIEN) check(/ne se lit pas encore \(copie en cours \?\)/.test(diagMilieu), 'M5 leqg diag pendant la copie : « copie en cours ? »',
      (diagMilieu.match(/.*LEQG\.jar.*/) || [''])[0]);
  } else {
    fs.unlinkSync(JAR);
    diagMilieu = L.rcon('leqg diag');
    fs.writeFileSync(JAR, neuf);
    check(fs.statSync(JAR).ino !== inodeAvant, 'M5 supprimé puis recréé (autre fichier)');
    if (!ANCIEN) check(/n'est plus dans plugins\//.test(diagMilieu), 'M5 leqg diag sans fichier : « remets-le »',
      (diagMilieu.match(/.*LEQG\.jar.*/) || [''])[0]);
  }
  if (!ANCIEN) check(!/unexpected error|Erreur dans/i.test(diagMilieu), 'M5 leqg diag répond pendant le remplacement');
  const diag = L.rcon('leqg diag');
  if (!ANCIEN) {
    check(diag.includes(`Nouvelle version de LEQG posée (${V_NOUVEAU}) : elle sera active au prochain redémarrage`),
      'M6 leqg diag : « Nouvelle version de LEQG posée »', (diag.match(/.*Nouvelle version.*/) || [diag.slice(-300)])[0]);
  }

  // ── on se sert de tout, avec l'ancien plugin en marche et le nouveau jar posé ──
  const t0 = s.inbox.length;
  for (const c of ['/hud', '/hud', '/radio info', '/couleur', '/qg', '/lg', '/leqg info']) { s.chat(c); await sleep(700) }
  s.chat('/admin'); await sleep(1500);
  const menu = !!s.currentWindow;
  if (s.currentWindow) { await G.cliquer(s, 'Serveur', 2000); await sleep(800); s.closeWindow(s.currentWindow) }
  s.chat('/radio menu'); await sleep(1200);
  if (s.currentWindow) s.closeWindow(s.currentWindow);
  const rep = L.rcon('leqg info', 'leqg reload', 'leqg diag config', `radio donner ${SURV}`, 'leqg minijeux', 'lg', 'leqg coffre');
  await sleep(1000);
  if (!ANCIEN) {
    check(menu, 'M7 menu /admin ouvert après le remplacement');
    check(/Configuration rechargée/.test(rep), 'M7 leqg reload après le remplacement', rep.slice(0, 200));
    check(!/unexpected error|Une erreur/i.test(rep + s.inbox.slice(t0).join(' ')), 'M7 commandes sans erreur',
      s.inbox.slice(t0).filter((m) => /erreur|error/i.test(m)).join(' | '));
  }
  // l'admin qui se reconnecte est prévenu
  await quitter(s);
  const s2 = await connecter(SURV);
  await waitFor(() => s2.inbox.some((m) => /Nouvelle version de LEQG posée/.test(m)), 6000, 250);
  if (!ANCIEN) check(s2.inbox.some((m) => m.includes(`Nouvelle version de LEQG posée (${V_NOUVEAU})`)), 'M8 admin prévenu à la connexion', s2.inbox.slice(-3).join(' | '));
  // le Loup-Garou et le Spleef tournent toujours (vote, menus)
  await G.cmd(G.bots.LgBea, '/lg', 800);
  check(MJ.every((n) => /^leqg:partie_spleef/.test(dim(n) || '')), 'M9 la partie de Spleef continue');

  // ── redémarrage ──
  const dataAvant = fs.statSync(path.join(DIR, 'plugins/LEQG/data.yml')).mtimeMs;
  const r = L.rcon('leqg redemarrer 20s mise à jour');
  check(/(redémarrage|arrêt) du serveur dans 20 secondes/i.test(r) && (ANCIEN || /redémarrage/i.test(r)), 'M10 compte à rebours « Redémarrage »', r.trim());
  await waitFor(() => !enMarche(), 70000, 1000);
  check(!enMarche(), 'M10 le serveur s\'est arrêté à la fin');
  const kickMj = kicks.MajMj1 || '';
  if (!ANCIEN) check(/redémarre, reviens dans une minute/.test(kickMj), 'M10 départ : « Le serveur redémarre, reviens dans une minute ! »', kickMj.slice(0, 160));
  const apres = journal().slice(tailleAvant);
  const erreurs = apres.split('\n').filter((l) => /Exception|Error|SEVERE|ERROR\]/.test(l) && !/GravesX|ranull|graves|bstats/i.test(l));
  const leqgErr = erreurs.filter((l) => /leqg|LEQG|NoClassDefFound|ClassNotFound|ZipException|voicechat/i.test(l));
  if (ANCIEN) {
    console.log(`   (ANCIEN) ${erreurs.length} lignes d'erreur après le remplacement, dont ${leqgErr.length} liées à LEQG :`);
    for (const l of leqgErr.slice(0, 15)) console.log('     ' + l.slice(0, 200));
  } else {
    check(erreurs.length === 0, 'M11 aucune exception dans le journal après le remplacement', erreurs.slice(0, 5).join(' || '));
  }
  const ramenes = /2 joueurs ramenés des mini-jeux en survie avec leurs affaires avant l'arrêt/.test(apres);
  if (ANCIEN) console.log(`   (ANCIEN) joueurs des mini-jeux ramenés avant l'arrêt : ${ramenes ? 'oui' : 'NON (ils le seront à leur prochaine connexion, M16)'}`);
  else check(ramenes,
    'M12 joueurs des mini-jeux ramenés en survie avant l\'arrêt', (apres.match(/.*ramenés? des mini-jeux.*/) || [''])[0]);
  check(fs.statSync(path.join(DIR, 'plugins/LEQG/data.yml')).mtimeMs > dataAvant, 'M13 data.yml sauvé à l\'arrêt');
  if (!ANCIEN) check(/Le serveur s'arrête pour redémarrer : Minestrator le relance tout seul/.test(apres), 'M13 console : « Minestrator le relance tout seul »');
  for (const b of Object.values(G.bots)) await quitter(b);

  // ── le démarrage suivant : la nouvelle version (le fichier posé dans plugins/, tel quel) ──
  const pose = DIR.replace(/\/$/, '') + '-LEQG-pose.jar';
  fs.copyFileSync(JAR, pose);
  check(versionDe(pose) === V_NOUVEAU, 'M14 le fichier posé est bien ' + V_NOUVEAU);
  check(demarrer(pose, false), 'M14 serveur redémarré');
  const j2 = journal();
  check(j2.includes(`Enabling LEQG v${V_NOUVEAU}`), 'M14 c\'est la nouvelle version qui démarre', (j2.match(/Enabling LEQG.*/) || [''])[0]);
  check(/LEQG en mémoire : \d+ classes/.test(j2), 'M14 la nouvelle version lit tout son jar au démarrage');
  let diag2 = L.rcon('leqg diag');
  // Juste après le démarrage, Paper mesure le TPS sur une dizaine de ticks : un seul tick lent du démarrage donne
  // « ⚠ TPS 18.4 … le serveur rame un peu » (vu une fois sur trois, aussi à la 2.6.0). Le propriétaire tape leqg diag
  // après avoir lu « prêt » : si le TPS est le seul avertissement, on redemande pendant 60 s au plus.
  const seulTps = (d) => { const w = d.split('\n').filter((l) => /⚠|✘/.test(l)); return w.length > 0 && w.every((l) => /⚠ TPS /.test(l)); };
  if (!/Tout est en ordre ✔/.test(diag2) && seulTps(diag2)) {
    const t0 = Date.now();
    console.log('   (diag juste après le démarrage : ' + diag2.split('\n').find((l) => /⚠ TPS /.test(l)).trim() + ')');
    while (Date.now() - t0 < 60000 && !/Tout est en ordre ✔/.test(diag2) && seulTps(diag2)) { await sleep(2000); diag2 = L.rcon('leqg diag'); }
    console.log(`   (TPS du démarrage : « Tout est en ordre » ${/Tout est en ordre ✔/.test(diag2) ? 'au bout de ' + Math.round((Date.now() - t0) / 1000) + ' s' : 'toujours pas après 60 s'})`);
  }
  check(!/Nouvelle version de LEQG posée/.test(diag2), 'M15 leqg diag : plus de « nouvelle version posée »');
  check(diag2.includes(`plugin LEQG ${V_NOUVEAU}`), 'M15 leqg diag : version ' + V_NOUVEAU);
  check(/Tout est en ordre ✔/.test(diag2), 'M15 leqg diag : « Tout est en ordre ✔ »',
    diag2.split('\n').filter((l) => /⚠|✘/.test(l)).concat(diag2.split('\n').slice(-2)).join(' | '));
  // YML=minijeux.yml,config.yml : ces fichiers de réglages (jamais modifiés) doivent être mis à jour au démarrage
  for (const f of (process.env.YML || '').split(',').filter(Boolean)) {
    check(j2.includes(`${f} mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié)`), `M15 ${f} mis à jour tout seul`);
  }
  for (const n of Object.keys(AFFAIRES)) await connecter(n);
  await sleep(2500);
  for (const n of MJ) {
    check(dim(n) === 'minecraft:overworld', `M16 ${n} revenu en survie`, dim(n));
  }
  for (const [n, k] of Object.entries(AFFAIRES)) {
    check(possede(n, 'Inventory', 'diamond', k) && possede(n, 'EnderItems', 'emerald', k), `M16 ${n} : affaires de survie intactes`,
      L.rcon(`data get entity ${n} Inventory`).slice(0, 160));
  }
  const j3 = journal();
  const err2 = j3.split('\n').filter((l) => /Exception|SEVERE|ERROR\]/.test(l) && !/GravesX|ranull|graves|bstats/i.test(l));
  check(err2.length === 0, 'M17 démarrage de la nouvelle version sans exception', err2.slice(0, 3).join(' || '));
  for (const b of Object.values(G.bots)) await quitter(b);
  spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' });
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => {
  console.error(e);
  try { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }) } catch (e2) { /* rien */ }
  process.exit(1);
});
