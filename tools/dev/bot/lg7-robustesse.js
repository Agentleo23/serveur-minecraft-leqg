// Banc LG7 du Loup-Garou (2.4.0, docs/dev/LOUP-GAROU.md § 10 et § 14) : la partie survit à tout.
//  1. Déconnexion et reconnexion le jour, pendant le vote, la nuit et en pause : équipe (pseudo caché), barre de
//     repérage, objets du jeu, barre de boss, rappel de la partie.
//  2. /lg pause (organisateur seulement) : plus rien ne se joue, la nuit passe sans « le village s'endort » ;
//     /lg reprendre : la partie reprend au lever du soleil suivant, jour suivant celui de la pause.
//  3. kill -9 en pleine nuit (après une griffe) : au redémarrage, la partie relue est EN ATTENTE, l'heure du monde
//     est remise comme avant l'arrêt ; /lg reprendre (un joueur, l'organisateur étant absent) rattrape les étapes dans
//     l'ordre : la Sorcière, la résolution, puis l'aube annonce la victime.
//  4. /time set en arrière : le jeu le prend pour un saut en avant et joue chaque étape dans l'ordre.
//  5. Absence d'un jour Minecraft : le joueur « quitte le village » ; à sa reconnexion, tout lui est rendu.
//  6. /lg arreter : tout est défait (équipe, barre de repérage, objets, tombes, barres), partie archivée.
//  7. partie.yml abîmé : la sauvegarde .bak est relue ; les deux abîmés : nettoyage visible, objets retirés à la
//     connexion, fichier mis de côté. Aucune erreur dans le journal.
// Usage (serveur neuf --prod, arrêté et relancé par le banc) :
//   PORT=25691 RCON=25791 LEQG_TEST_CACHE=… node lg7-robustesse.js <dossier-serveur> <LEQG.jar>
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const DIR = process.argv[2];
const JAR = process.argv[3];
const TOOLS = path.join(__dirname, '..');
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan', 'LgEli', 'LgFlo'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40], LgEli: [40, 40], LgFlo: [-40, -40] };
const bot = (n) => G.bots[n];
const equipe = () => L.rcon('team list leqg_lg');
const repere = (n) => { const m = L.rcon(`attribute ${n} minecraft:waypoint_transmit_range get`).match(/is (-?[\d.E]+)/); return m ? parseFloat(m[1]) : -1 };
const yml = () => G.partieYml(DIR);

async function reconnecter (n, attente = 1500) {
  const b = bot(n);
  if (b) { b.quit(); delete G.bots[n] }
  await sleep(attente);
  const nb = await G.connecter(n);
  await sleep(2500);
  return nb;
}

/** Après une reconnexion : tout ce que la partie a posé est revenu. */
function remisEnPlace (n, quand) {
  const b = bot(n);
  check(equipe().includes(n), `LG7 ${quand} : ${n} retrouve l'équipe qui cache son pseudo`, equipe().trim());
  check(repere(n) === 0, `LG7 ${quand} : sa barre de repérage reste vide`, String(repere(n)));
  check(G.objetsJeu(b).includes('echo_shard'), `LG7 ${quand} : il a ses objets du jeu`, G.objetsJeu(b).join(','));
  check(Object.values(b.barres).length > 0, `LG7 ${quand} : la barre de boss de la partie revient`, JSON.stringify(Object.values(b.barres)).slice(0, 120));
}

function arreterBrutalement () {
  // server.pid est le « timeout » qui lance java : on tue java (son enfant) d'abord, sans lui laisser le temps de rien
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  try { execFileSync('pkill', ['-9', '-P', pid]) } catch (e) { /* déjà mort */ }
  try { execFileSync('kill', ['-9', pid]) } catch (e) { /* déjà mort */ }
}
async function demarrer () {
  for (const n of Object.keys(G.bots)) { try { G.bots[n].quit() } catch (e) { /* déjà parti */ } delete G.bots[n] }
  await sleep(2000);
  const out = execFileSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, String(process.env.PORT), String(process.env.RCON), JAR, '--prod'],
    { encoding: 'utf8', env: process.env, timeout: 240000 });
  console.log('   ' + out.trim().split('\n').pop());
}
async function arreterProprement () {
  for (const n of Object.keys(G.bots)) { try { G.bots[n].quit() } catch (e) { /* déjà parti */ } delete G.bots[n] }
  await sleep(1500);
  execFileSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, String(process.env.RCON)], { encoding: 'utf8' });
}
async function toutConnecter () {
  for (const n of NOMS) await G.connecter(n);
  await sleep(2500);
}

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
  await toutConnecter();
  await G.preparerLieux(NOMS, DEC);
  const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'voyante', 'salvateur', 'sorciere', 'chasseur', 'villageois']);
  const [loup] = G.qui(roles, /Loup/); const [sorc] = G.qui(roles, /Sorcière/); const [vil] = G.qui(roles, /Villageois/);
  const [voy] = G.qui(roles, /Voyante/); const [salva] = G.qui(roles, /Salvateur/); const [chass] = G.qui(roles, /Chasseur/);
  check(loup && sorc && vil && voy && salva && chass, 'LG7-1 partie lancée', JSON.stringify(roles));
  for (const n of NOMS) await G.chezSoi(n);

  // ════════ 1. reconnexions ════════
  await G.temps(2001, 2500);
  await reconnecter(voy);
  check(/Une partie de Loup-Garou est en cours/.test(bot(voy).inbox.join(' ')), 'LG7-2 jour : à la reconnexion, le rappel de la partie');
  remisEnPlace(voy, 'jour');
  await G.aLaMairie(voy);
  await G.temps(9601, 3000);
  await reconnecter(salva);
  remisEnPlace(salva, 'vote');
  await G.chezSoi(voy); await G.chezSoi(salva);

  // ════════ 2. pause et reprise ════════
  let r = await G.cmd(bot(vil === 'LgAlex' ? voy : vil), '/lg pause');
  check(/Seul l'organisateur/.test(r), 'LG7-3 /lg pause refusé à qui n\'organise pas', r);
  let n0 = bot(vil).inbox.length;
  r = await G.cmd(bot('LgAlex'), '/lg pause');
  check(/La partie est en pause/.test(G.depuis(bot(vil), n0)), 'LG7-4 /lg pause : annoncé à tous', G.depuis(bot(vil), n0));
  check(/pause: true/.test(yml()) && /pause: manuelle/.test(yml()), 'LG7-5 la pause est écrite dans partie.yml');
  await sleep(1500);
  check(Object.values(bot(vil).barres).some((t) => /Partie en pause/.test(t)), 'LG7-6 barre de boss « Partie en pause »', JSON.stringify(Object.values(bot(vil).barres)).slice(0, 160));
  n0 = bot(vil).inbox.length;
  await G.temps(14001, 3000);
  check(!/s'endort|Jour 2/.test(G.depuis(bot(vil), n0) + bot(vil).titres.slice(-3).join(' ')), 'LG7-7 en pause, la nuit tombe sans que le jeu ne joue rien', G.depuis(bot(vil), n0));
  await reconnecter(vil);
  check(/mise en pause/.test(bot(vil).inbox.join(' ')), 'LG7-8 en pause : à la reconnexion, « la partie est mise en pause »');
  remisEnPlace(vil, 'pause');
  n0 = bot(vil).inbox.length;
  r = await G.cmd(bot('LgAlex'), '/lg reprendre');
  check(/reprendra au lever du soleil/.test(G.depuis(bot(vil), n0)), 'LG7-9 /lg reprendre (après /lg pause) : reprise au prochain lever du soleil', G.depuis(bot(vil), n0));
  const nso = bot(sorc).inbox.length;
  await G.temps(20001, 2500);
  check(!/Sorcière|s'endort/.test(G.depuis(bot(sorc), nso)), 'LG7-10 la nuit abandonnée ne se joue pas', G.depuis(bot(sorc), nso));
  n0 = bot(vil).inbox.length;
  await G.temps(0, 4000);
  const rep = G.depuis(bot(vil), n0);
  check(/Jour 2.*la partie reprend/.test(rep) && !/est mort/.test(rep), 'LG7-11 au lever du soleil : « Jour 2 — la partie reprend » (le jour de la pause compte pour 1)', rep);

  // ════════ 3. kill -9 en pleine nuit ════════
  await G.temps(13001, 2500);
  L.rcon('save-all flush'); // la dernière sauvegarde du monde : 13 001 (le plantage la fera relire)
  await sleep(1500);
  await G.chezSoi(vil);
  await reconnecter(loup);
  remisEnPlace(loup, 'nuit');
  await G.tenir(bot(loup), 'iron_sword');
  await frapper(bot(loup), vil);
  check(/a griffé/.test(G.depuis(bot(loup), bot(loup).inbox.length - 2)), 'LG7-12 nuit : le loup griffe le villageois', G.depuis(bot(loup), bot(loup).inbox.length - 2));
  await G.chezSoi(loup);
  await G.temps(15001, 3500); // la partie a écrit son heure (et la griffe) sur le disque
  check(/griffe|proie/.test(yml()), 'LG7-13 la griffe est dans partie.yml avant le plantage');
  arreterBrutalement();
  await sleep(3000);
  await demarrer(); // le monde repart de sa dernière sauvegarde (13 001), comme après un vrai plantage
  const logApres = G.log(DIR).split('Partie relue')[1] || '';
  check(/en attente de \/lg reprendre/.test(logApres), 'LG7-14 au redémarrage, la partie relue est en attente de /lg reprendre', logApres.split('\n')[0]);
  const h = G.heure();
  check(h >= 15000 && h < 16000, 'LG7-15 l\'heure du monde est celle d\'avant l\'arrêt (pas de saut d\'un jour)', String(h));
  await toutConnecter();
  check(/en attente depuis le redémarrage/.test(bot(vil).inbox.join(' ')), 'LG7-16 à la connexion : « la partie est en attente depuis le redémarrage »');
  remisEnPlace(sorc, 'après le plantage');
  const T = NOMS.find((n) => !['LgAlex', vil, chass, sorc].includes(n)); // un joueur témoin (pas l'organisateur)
  // l'organisateur n'est pas là (sauf s'il est la Sorcière, qu'il faut garder : on reprend alors depuis la console)
  const hoteSorciere = sorc === 'LgAlex';
  if (!hoteSorciere) { bot('LgAlex').quit(); delete G.bots.LgAlex }
  await sleep(1500);
  let ns = bot(sorc).inbox.length;
  await G.temps(23501, 3000);
  check(!/griffé/.test(G.depuis(bot(sorc), ns)), 'LG7-17 en attente : l\'heure de la Sorcière ne se joue pas encore');
  n0 = bot(T).inbox.length;
  if (hoteSorciere) { L.rcon('lg reprendre'); await sleep(3500) } else r = await G.cmd(bot(T), '/lg reprendre', 3500);
  check(/La partie reprend/.test(G.depuis(bot(T), n0)), 'LG7-18 /lg reprendre ' + (hoteSorciere ? 'depuis la console' : 'par un joueur (organisateur absent)') + ' : la partie reprend', G.depuis(bot(T), n0));
  check(new RegExp('les loups ont griffé ' + vil).test(G.depuis(bot(sorc), ns)), 'LG7-19 rattrapage dans l\'ordre : la Sorcière apprend la victime', G.depuis(bot(sorc), ns));
  n0 = bot(T).inbox.length;
  await G.temps(0, 4500);
  check(new RegExp(vil + ' est mort').test(G.depuis(bot(T), n0)), 'LG7-20 à l\'aube, la victime de la nuit du plantage est annoncée', G.depuis(bot(T), n0));
  if (!hoteSorciere) { await G.connecter('LgAlex'); await sleep(2000) }

  // ════════ 4. /time set en arrière ════════
  await G.temps(7001, 2500);
  n0 = bot(voy).inbox.length;
  await G.temps(1000, 9000); // en arrière : pour le jeu, un saut jusqu'au lendemain 1 000
  const saut = G.depuis(bot(voy), n0);
  const ordre = ['Le vote est ouvert', 'Le village n\'élimine personne', 'Jour 4'].map((x) => saut.indexOf(x));
  check(ordre.every((i) => i >= 0) && ordre[0] < ordre[1] && ordre[1] < ordre[2], 'LG7-21 /time set en arrière : vote, verdict, nuit et aube du lendemain joués dans l\'ordre', saut.slice(0, 400));
  check(/jour 4/.test(L.rcon('leqg lg etat')), 'LG7-22 la partie est au jour 4', L.rcon('leqg lg etat').split('\n').slice(0, 2).join(' '));

  // ════════ 5. absence d'un jour ════════
  bot(chass).quit(); delete G.bots[chass];
  await sleep(2500);
  n0 = bot(voy).inbox.length;
  L.rcon('time add 12000'); await sleep(2500);
  L.rcon('time add 12000'); await sleep(2500);
  L.rcon('time add 1000'); await sleep(3500);
  check(new RegExp(chass + ' a quitté le village \\(absent depuis 1 jour\\)').test(G.depuis(bot(voy), n0)), 'LG7-23 un joueur absent un jour quitte le village (carte retournée)', G.depuis(bot(voy), n0).slice(0, 300));
  await G.connecter(chass); await sleep(3000);
  check(!equipe().includes(chass) && repere(chass) > 0 && G.objetsJeu(bot(chass)).length === 0, 'LG7-24 à sa reconnexion : pseudo, barre de repérage et objets rendus', `${repere(chass)} ${G.objetsJeu(bot(chass))}`);

  // ════════ 6. /lg arreter : tout est défait ════════
  n0 = bot(voy).inbox.length;
  await G.cmd(bot('LgAlex'), '/lg arreter', 3000);
  check(/Fin de la partie/.test(G.depuis(bot(voy), n0)), 'LG7-25 /lg arreter : fin de la partie', G.depuis(bot(voy), n0).slice(0, 200));
  r = equipe();
  check(!/has [1-9]\d* member/.test(r), 'LG7-26 l\'équipe qui cachait les pseudos est retirée', r.trim());
  check(NOMS.filter((n) => bot(n)).every((n) => repere(n) > 0), 'LG7-27 barres de repérage rendues à tous', NOMS.filter((n) => bot(n)).map((n) => repere(n)).join(','));
  check(NOMS.filter((n) => bot(n)).every((n) => G.objetsJeu(bot(n)).length === 0), 'LG7-28 objets du jeu retirés partout');
  const tb = L.rcon('execute if entity @e[tag=leqg_lg_tombe]');
  check(!/Test passed/.test(tb), 'LG7-29 plus aucune tombe du jeu', tb.trim());
  await sleep(1500);
  check(!fs.existsSync(path.join(DIR, 'plugins/LEQG/loupgarou/partie.yml')) && fs.readdirSync(path.join(DIR, 'plugins/LEQG/loupgarou/historique')).length >= 1,
    'LG7-30 partie.yml archivé dans loupgarou/historique');
  const diag = L.rcon('leqg diag');
  check(/Tout est en ordre/.test(diag), 'LG7-32 leqg diag : « Tout est en ordre »', diag.split('\n').filter((l) => /⚠|✘/.test(l)).join(' | ').slice(0, 300));

  // ════════ 7. partie.yml abîmé ════════
  await G.cmd(bot('LgAlex'), '/lg creer simple', 1200);
  if (bot('LgAlex').currentWindow) bot('LgAlex').closeWindow(bot('LgAlex').currentWindow);
  for (const n of NOMS) if (n !== 'LgAlex') await G.cmd(bot(n), '/lg rejoindre', 400);
  await G.temps(1000, 1500);
  await G.cmd(bot('LgAlex'), '/lg lancer', 3000);
  check(G.objetsJeu(bot(voy)).length > 0, 'LG7-33 deuxième partie lancée (objets donnés)');
  await sleep(2000);
  await arreterProprement();
  const fichier = path.join(DIR, 'plugins/LEQG/loupgarou/partie.yml');
  fs.writeFileSync(fichier, 'etat: [[[ abîmé\n  : : :');
  await demarrer();
  check(/partie.yml abîmé, version précédente relue/.test(G.log(DIR)), 'LG7-34 partie.yml abîmé : la sauvegarde .bak est relue');
  await toutConnecter();
  check(G.objetsJeu(bot(voy)).length > 0 && equipe().includes(voy), 'LG7-35 … la partie continue (objets, pseudo caché)');
  await arreterProprement();
  fs.writeFileSync(fichier, 'etat: [[[ abîmé');
  fs.writeFileSync(fichier + '.bak', 'aussi : [ abîmé');
  await demarrer();
  check(/illisibles .* partie abandonnée/.test(G.log(DIR)), 'LG7-36 les deux abîmés : partie abandonnée (message clair dans la console)', (G.log(DIR).match(/\[loupgarou\].*illisibles.*/) || [''])[0].slice(0, 200));
  const cote = fs.readdirSync(path.join(DIR, 'plugins/LEQG/loupgarou')).filter((f) => /abime|illisible|cote|\d{8}/.test(f));
  check(cote.length > 0, 'LG7-37 le fichier abîmé est mis de côté', cote.join(','));
  await toutConnecter();
  check(/objets du jeu ont été rendus/.test(bot(voy).inbox.join(' ')) && G.objetsJeu(bot(voy)).length === 0, 'LG7-38 à la connexion, les objets du jeu sont retirés (et il est prévenu)');
  r = equipe();
  check(!/has [1-9]\d* member/.test(r), 'LG7-39 nettoyage visible : l\'équipe leqg_lg est retirée', r.trim());
  check(NOMS.every((n) => repere(n) > 0), 'LG7-40 nettoyage visible : barres de repérage rendues');
  const errs = G.erreurs(DIR).filter((l) => !/partie.yml|illisible|abîmé|Partie non/.test(l));
  check(errs.length === 0, 'LG7-41 aucune erreur inattendue dans le journal du serveur', errs.slice(0, 3).join(' | '));
  for (const b of Object.values(G.bots)) b.quit();
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.log('ERREUR', e); process.exit(3) });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4) }, 900000);
