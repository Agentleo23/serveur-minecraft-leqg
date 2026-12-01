// Banc « sceptique » de la mise à jour à chaud (2.4.1) : on essaie de casser le remplacement de LEQG.jar serveur
// allumé, et on vérifie à chaque redémarrage que la SURVIE de chacun est identique (inventaire, coffre de l'Ender,
// niveaux d'expérience, progrès).
//
//   C1 (version A) : une partie de BedWars et une partie de Loup-Garou en cours ; LEQG.jar écrasé À MOITIÉ (copie en
//      cours) puis « leqg redemarrer 5s » : la fin est REPOUSSÉE (l'admin et la console sont prévenus), on finit la
//      copie, le serveur s'arrête ; redémarrage : version B, survie intacte, joueurs du BedWars ramenés.
//   C2 (version B) : un jar ABÎMÉ (octets changés, fin du zip intacte) → leqg diag « ne se lit pas » ; l'ANCIENNE
//      version 2.4.0 reposée → « Version PLUS ANCIENNE » ; B reposé → plus rien ; une version C posée dans
//      plugins/update/ → « posée dans plugins/update/ » ; config.yml modifié par l'admin (fin: arret) + leqg reload →
//      diag le signale, annonces « Arrêt » ; une partie de Spleef en cours ; arrêt ; redémarrage : C (dossier update
//      vidé), config.yml de l'admin gardé, survie intacte.
//   C3 (version C) : LEQG.jar SUPPRIMÉ, « leqg redemarrer 3s » : repoussé puis ANNULÉ (serveur toujours là, personne
//      expulsé) ; jar remis, redémarrages en boucle (deux de suite, dont un avec une partie de BedWars en cours).
//
// Usage : LEQG_TEST_CACHE=<cache> PORT=25885 RCON=25985 node maj-sceptique.js <dossier> <A.jar> <B.jar> <C.jar> <2.4.0.jar>
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');
const { execFileSync, spawnSync } = require('child_process');

const [DIR, JA, JB, JC, J240] = process.argv.slice(2);
if (!J240) { console.error('usage : maj-sceptique.js <dossier> <A.jar> <B.jar> <C.jar> <2.4.0.jar>'); process.exit(2) }
const PORT = process.env.PORT || '25885';
const RCONP = process.env.RCON || '25985';
const TOOLS = path.join(__dirname, '..');
const JAR = path.join(DIR, 'plugins', 'LEQG.jar');
const UPDATE = path.join(DIR, 'plugins', 'update', 'LEQG.jar');
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const versionDe = (f) => (execFileSync('unzip', ['-p', f, 'plugin.yml'], { encoding: 'utf8' }).match(/^version: '?([^'\n]+)'?/m) || [])[1];
const [VA, VB, VC] = [JA, JB, JC].map(versionDe);

function demarrer (jar, fresh) {
  const args = [DIR, PORT, RCONP, jar, '--prod'];
  if (fresh) args.push('--fresh');
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), args, { encoding: 'utf8', env: process.env });
  return /READY/.test(r.stdout || '');
}
const enMarche = () => { try { process.kill(parseInt(fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8')), 0); return true } catch (e) { return false } };
const journal = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
const dim = (n) => L.serverDim(n) || (L.rcon(`data get entity ${n} Dimension`).match(/"([a-z_]+:[a-z_0-9]+)"/) || [])[1];
function possede (n, champ, id, nombre) {
  const t = L.rcon(`data get entity ${n} ${champ}`);
  return t.split(/\},? ?\{/).some((o) => o.includes(`"minecraft:${id}"`) && new RegExp(`count: ${nombre}\\b`).test(o));
}
const erreursDans = (txt) => txt.split('\n').filter((l) => /Exception|SEVERE|ERROR\]|NoClassDefFound/.test(l) && !/GravesX|ranull|graves|bstats/i.test(l));
const kicks = {};
async function connecter (nom) {
  const b = await G.connecter(nom);
  b.on('kicked', (r) => { kicks[nom] = typeof r === 'string' ? r : JSON.stringify(r) });
  return b;
}
const quitterTous = async () => { for (const b of Object.values(G.bots)) { try { b.quit() } catch (e) { /* parti */ } } await sleep(1000) };

const ADM = 'MsAdm';
const BW = ['MsBw1', 'MsBw2'];
const LG = ['LgAlex', 'LgBea', 'LgCam', 'LgDan'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40] };
const AFFAIRES = { MsAdm: 11, MsBw1: 12, MsBw2: 13, LgAlex: 14, LgBea: 15, LgCam: 16, LgDan: 17 };
const PROGRES = 'minecraft:story/mine_stone';

function donnerSurvie () {
  for (const [n, k] of Object.entries(AFFAIRES)) {
    L.rcon(`clear ${n}`, `give ${n} minecraft:diamond ${k}`, `item replace entity ${n} enderchest.0 with minecraft:emerald ${k}`,
      `xp set ${n} ${k} levels`, `advancement grant ${n} only ${PROGRES}`);
  }
}
function survieIntacte (tag) {
  for (const [n, k] of Object.entries(AFFAIRES)) {
    const inv = possede(n, 'Inventory', 'diamond', k);
    const ender = possede(n, 'EnderItems', 'emerald', k);
    const xp = new RegExp(`has ${k} experience levels`).test(L.rcon(`xp query ${n} levels`));
    const adv = /Test passed/.test(L.rcon(`execute if entity @a[name=${n},advancements={${PROGRES}=true}]`));
    const d = dim(n);
    check(inv && ender && xp && adv && d === 'minecraft:overworld', `${tag} ${n} : survie identique`,
      `inv=${inv} ender=${ender} xp=${xp} progrès=${adv} monde=${d}`);
  }
}
async function toutLeMonde () {
  for (const n of Object.keys(AFFAIRES)) await connecter(n);
  await sleep(2500);
}
async function bedwars () {
  for (const n of BW) { G.bots[n].chat('/minijeux'); await waitFor(() => dim(n) === 'leqg:minijeux', 8000, 250) }
  for (const n of BW) { G.bots[n].chat('/qg rejoindre bedwars'); await sleep(600) }
  await sleep(600);
  L.rcon('leqg minijeux lancer bedwars 42');
  await waitFor(() => BW.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || '')), 20000, 400);
  return BW.every((n) => /^leqg:partie_bedwars_/.test(dim(n) || ''));
}
async function spleef () {
  for (const n of BW) { G.bots[n].chat('/minijeux'); await waitFor(() => dim(n) === 'leqg:minijeux', 8000, 250) }
  for (const n of BW) { G.bots[n].chat('/qg rejoindre spleef'); await sleep(600) }
  L.rcon('leqg minijeux lancer spleef');
  await waitFor(() => BW.every((n) => /^leqg:partie_spleef/.test(dim(n) || '')), 25000, 500);
  return BW.every((n) => /^leqg:partie_spleef/.test(dim(n) || ''));
}
/** Relance le serveur avec le LEQG.jar posé dans plugins/ (tel quel ; plugins/update/ est laissé à Paper). */
function relancer () {
  const pose = DIR.replace(/\/$/, '') + '-pose.jar';
  fs.copyFileSync(JAR, pose);
  return demarrer(pose, false);
}
const diagLigne = (d, re) => (d.split('\n').find((l) => re.test(l)) || '').trim().slice(0, 220);

(async () => {
  console.log(`== maj-sceptique : ${VA} → ${VB} → ${VC} (ancienne : ${versionDe(J240)}) ==`);
  // ════════ C1 ════════
  check(demarrer(JA, true), 'C1 serveur démarré avec ' + VA);
  L.rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful', 'gamerule spawn_monsters false', 'gamerule drowning_damage false', `op ${ADM}`);
  await toutLeMonde();
  donnerSurvie();
  await sleep(800);
  survieIntacte('C1a');
  check(await bedwars(), 'C1 partie de BedWars en cours', BW.map(dim).join(' '));
  await G.preparerLieux(LG, DEC);
  const { roles } = await G.lancer('LgAlex', LG, ['loup-garou', 'voyante', 'villageois', 'villageois']);
  check(Object.values(roles).filter(Boolean).length === 4, 'C1 partie de Loup-Garou lancée');

  let taille = journal().length;
  const b = fs.readFileSync(JB);
  const moitie = Math.floor(b.length / 2);
  const fd = fs.openSync(JAR, 'w');
  fs.writeSync(fd, b, 0, moitie, 0); fs.fsyncSync(fd);
  const r1 = L.rcon('leqg redemarrer 5s copie à moitié');
  check(/redémarrage du serveur dans 5 secondes/i.test(r1), 'C1 compte à rebours lancé', r1.trim());
  await waitFor(() => /repoussé de 15 secondes/.test(journal().slice(taille)), 15000, 500);
  const rep = journal().slice(taille);
  check(/LEQG\.jar ne se lit pas \(copie en cours ou fichier abîmé\) : redémarrage repoussé de 15 secondes/.test(rep),
    'C1 jar à moitié écrit : redémarrage repoussé (console)', diagLigne(rep, /repoussé/));
  check(enMarche() && !kicks[ADM], 'C1 serveur toujours en marche, personne expulsé');
  check(G.bots[ADM].inbox.some((m) => /repoussé de 15 secondes/.test(m)), 'C1 admin prévenu du report');
  fs.writeSync(fd, b, moitie, b.length - moitie, moitie); fs.closeSync(fd);
  await waitFor(() => !enMarche(), 60000, 1000);
  check(!enMarche(), 'C1 copie finie : le serveur s\'arrête');
  let apres = journal().slice(taille);
  check(/2 joueurs ramenés des mini-jeux en survie/.test(apres), 'C1 joueurs du BedWars ramenés avant l\'arrêt');
  check(/redémarre, reviens dans une minute/.test(kicks[BW[0]] || ''), 'C1 départ « redémarre »', (kicks[BW[0]] || '').slice(0, 120));
  check(erreursDans(apres).length === 0, 'C1 aucune exception', erreursDans(apres).slice(0, 3).join(' || '));
  await quitterTous();

  // ════════ C2 ════════
  check(relancer(), 'C2 serveur relancé');
  check(journal().includes(`Enabling LEQG v${VB}`), 'C2 c\'est la version ' + VB + ' qui tourne');
  await toutLeMonde();
  survieIntacte('C2a');
  // jar abîmé : quelques octets changés au milieu, fin du zip intacte
  const abime = Buffer.from(fs.readFileSync(JC));
  for (let i = Math.floor(abime.length / 3); i < Math.floor(abime.length / 3) + 16; i++) abime[i] ^= 0x5a;
  fs.writeFileSync(JAR, abime);
  let d = L.rcon('leqg diag');
  check(/LEQG\.jar a été remplacé mais ne se lit pas encore/.test(d), 'C2 jar abîmé : leqg diag « ne se lit pas »', diagLigne(d, /LEQG\.jar/));
  check(!/Nouvelle version/.test(d), 'C2 jar abîmé : jamais « Nouvelle version »');
  // l'ancienne version reposée par erreur
  fs.copyFileSync(J240, JAR);
  d = L.rcon('leqg diag');
  check(/Version PLUS ANCIENNE de LEQG posée \(2\.4\.0, celle qui tourne est la /.test(d), 'C2 ancienne version : « PLUS ANCIENNE »', diagLigne(d, /LEQG/));
  // la bonne reposée (même contenu que celle qui tourne)
  fs.copyFileSync(JB, JAR);
  d = L.rcon('leqg diag');
  check(!/LEQG posée|ne se lit pas|PLUS ANCIENNE/.test(d), 'C2 même jar reposé : rien à signaler');
  // une nouvelle version dans plugins/update/
  fs.mkdirSync(path.dirname(UPDATE), { recursive: true });
  fs.copyFileSync(JC, UPDATE);
  d = L.rcon('leqg diag');
  check(d.includes(`Nouvelle version de LEQG posée dans plugins/update/ (${VC}) : Paper la mettra en place`), 'C2 plugins/update/ signalé', diagLigne(d, /update/));
  // config.yml modifié par l'admin : fin: arret gardé
  const cfg = path.join(DIR, 'plugins/LEQG/config.yml');
  const texte = fs.readFileSync(cfg, 'utf8');
  check(/^\s+fin: redemarrage/m.test(texte), 'C2 config.yml livré : fin: redemarrage');
  fs.writeFileSync(cfg, texte.replace(/^(\s+)fin: redemarrage/m, '$1fin: arret'));
  const rl = L.rcon('leqg reload');
  d = L.rcon('leqg diag');
  check(/Fin de leqg redemarrer : arrêt/.test(d) && !/unexpected error/i.test(rl), 'C2 fin: arret signalé par leqg diag', diagLigne(d, /Fin de leqg/));
  check(await spleef(), 'C2 partie de Spleef en cours');
  taille = journal().length;
  for (const k of Object.keys(kicks)) delete kicks[k];
  const r2 = L.rcon('leqg redemarrer 5s');
  check(/arrêt du serveur dans 5 secondes/i.test(r2), 'C2 annonce « Arrêt » (choix de l\'admin)', r2.trim());
  await waitFor(() => !enMarche(), 40000, 1000);
  apres = journal().slice(taille);
  check(!enMarche() && /2 joueurs ramenés des mini-jeux/.test(apres), 'C2 arrêt, joueurs du Spleef ramenés');
  check(/s'arrête pour un moment/.test(kicks[BW[0]] || ''), 'C2 départ « s\'arrête pour un moment »');
  check(erreursDans(apres).length === 0, 'C2 aucune exception', erreursDans(apres).slice(0, 3).join(' || '));
  await quitterTous();

  // ════════ C3 ════════
  check(relancer(), 'C3 serveur relancé');
  check(journal().includes(`Enabling LEQG v${VC}`), 'C3 Paper a mis en place la version de plugins/update/ : ' + VC);
  check(!fs.existsSync(UPDATE), 'C3 plugins/update/ vidé');
  check(/^\s+fin: arret/m.test(fs.readFileSync(cfg, 'utf8')), 'C3 config.yml de l\'admin gardé (fin: arret)');
  check(erreursDans(journal()).length === 0, 'C3 démarrage sans exception', erreursDans(journal()).slice(0, 3).join(' || '));
  await toutLeMonde();
  survieIntacte('C3a');
  // jar supprimé, compte à rebours : repoussé puis annulé (2 minutes)
  const jarC = fs.readFileSync(JAR);
  fs.unlinkSync(JAR);
  taille = journal().length;
  for (const k of Object.keys(kicks)) delete kicks[k];
  L.rcon('leqg redemarrer 3s');
  await waitFor(() => /annulé/.test(journal().slice(taille)), 160000, 2000);
  apres = journal().slice(taille);
  check(/Arrêt annulé : LEQG\.jar n'est plus dans plugins\//.test(apres), 'C3 jar absent : arrêt annulé après les reports', diagLigne(apres, /annulé/));
  check((apres.match(/repoussé de 15 secondes/g) || []).length === 8, 'C3 8 reports de 15 s avant d\'abandonner', String((apres.match(/repoussé/g) || []).length));
  check(enMarche() && Object.keys(kicks).length === 0, 'C3 serveur toujours en marche, personne expulsé');
  check(!/unexpected error/i.test(L.rcon('leqg info')), 'C3 leqg info répond');
  fs.writeFileSync(JAR, jarC);
  check(!/LEQG posée|ne se lit pas|n'est plus/.test(L.rcon('leqg diag')), 'C3 jar remis : rien à signaler');
  // redémarrages en boucle
  for (let tour = 1; tour <= 2; tour++) {
    if (tour === 2) check(await bedwars(), 'C3 boucle 2 : partie de BedWars en cours');
    taille = journal().length;
    L.rcon('leqg redemarrer 2s boucle ' + tour);
    await waitFor(() => !enMarche(), 40000, 1000);
    apres = journal().slice(taille);
    check(!enMarche() && erreursDans(apres).length === 0, `C3 boucle ${tour} : arrêt sans exception`, erreursDans(apres).slice(0, 2).join(' || '));
    await quitterTous();
    check(relancer(), `C3 boucle ${tour} : relancé`);
    await toutLeMonde();
    survieIntacte(`C3 boucle ${tour}`);
  }
  check(erreursDans(journal()).length === 0, 'C3 dernier démarrage sans exception');
  await quitterTous();
  spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' });
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => {
  console.error(e);
  try { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }) } catch (e2) { /* rien */ }
  process.exit(1);
});
