// Banc « mise à jour automatique » (2.13.2) : un petit serveur HTTP local joue le rôle de GitHub (dist/maj/derniere.json
// + le jar) et le banc joue le rôle de Minestrator, qui RELANCE tout seul le serveur quand LEQG l'arrête (le jar posé
// par Paper depuis plugins/update/ est gardé : start-test-server.sh --garder-jar).
//
//   A  aucune version publiée (404) : rien d'alarmant, « Tout est en ordre ✔ »
//   B  même version publiée : « est la dernière version », rien de posé
//   C  manifeste abîmé, puis site éteint : rien ne casse, rien de posé, pas d'avertissement dans leqg diag
//   D  mauvais SHA-256 : jar refusé, rien de posé
//   E  « auto: false » : les admins sont seulement prévenus (en jeu et à la connexion), rien de posé
//   F  bonne version, un admin en survie et un joueur au salon des mini-jeux : téléchargée, PAS de redémarrage tant
//      que quelqu'un joue ; tout le monde part → compte à rebours ; quelqu'un revient pendant le compte → annulé ;
//      il repart → redémarrage, relance, la 2.13.3 tourne, « Tout est en ordre ✔ », affaires de survie intactes
//   G  la 2.13.4 démarre sans un module (-Dleqg.maj.test-panne=2.13.4:module) : retour tout seul à la 2.13.3,
//      la 2.13.4 n'est plus jamais réinstallée toute seule
//   H  la 2.13.5 plante au démarrage (-Dleqg.maj.test-panne=2.13.5:demarrage) : retour tout seul à la 2.13.3
//   I  maj.auto: false dans config.yml : aucune requête, rien de posé, diag « coupée » ; leqg maj verifier regarde
//      seulement (rien n'est téléchargé), leqg maj installer installe
//   J  (sceptique) Paper ne met pas en place le jar posé (nom du plugin changé) : au redémarrage, abandon propre, pas
//      de boucle de redémarrages
//   K  (sceptique) un autre LEQG sous un autre nom dans plugins/update/ : on n'y touche pas, rien de posé
//   L  (sceptique) l'admin remet l'ancien jar à la main : la version retirée n'est plus réinstallée toute seule
//
// Usage (le banc démarre, relance et arrête lui-même le serveur ; rien ne doit tourner dans <dossier>) :
//   [PACK=dist/leqg-server-pack.zip] LEQG_TEST_CACHE=<cache> PORT=29901 RCON=29902 LEQG_VOICE_PORT=29903 HTTP=29950 \
//     node tools/dev/bot/maj-auto-banc.js <dossier> plugin/target/LEQG-2.13.2.jar [A,B,…|tout]
// Les jars 2.13.3, 2.13.4 et 2.13.5 sont fabriqués par tools/dev/jar-autre-version.py à côté du dossier.
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const mineflayerBots = {};
const fs = require('fs');
const path = require('path');
const http = require('http');
const crypto = require('crypto');
const { execFileSync, spawnSync } = require('child_process');

const [DIR, JAR0, QUOI = 'tout'] = process.argv.slice(2);
if (!DIR || !JAR0) {
  console.error('usage : maj-auto-banc.js <dossier> <LEQG-2.13.2.jar> [A,B,…|tout]');
  process.exit(2);
}
const PORT = process.env.PORT || '29901';
const RCONP = process.env.RCON || '29902';
const HTTPP = parseInt(process.env.HTTP || '29950');
const TOOLS = path.join(__dirname, '..');
const JAR = path.join(DIR, 'plugins', 'LEQG.jar');
const UPDATE = path.join(DIR, 'plugins', 'update', 'LEQG.jar');
const MAJ = path.join(DIR, 'plugins', 'LEQG', 'maj');
const URL_MANIFESTE = `http://127.0.0.1:${HTTPP}/dist/maj/derniere.json`;
const SCENARIOS = QUOI === 'tout' ? 'ABCDEFGHIJKL'.split('') : QUOI.split(',');
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const sha256 = (b) => crypto.createHash('sha256').update(b).digest('hex');
const versionDe = (f) => (execFileSync('unzip', ['-p', f, 'plugin.yml'], { encoding: 'utf8' }).match(/^version: '?([^'\n]+)'?/m) || [])[1];
const V0 = versionDe(JAR0);

// ── les jars « nouvelles versions » ──
const JARS = { [V0]: fs.readFileSync(JAR0) };
for (const v of ['2.13.3', '2.13.4', '2.13.5']) {
  const f = DIR.replace(/\/$/, '') + `-LEQG-${v}.jar`;
  execFileSync('python3', [path.join(TOOLS, 'jar-autre-version.py'), JAR0, f, v]);
  JARS[v] = fs.readFileSync(f);
}

// ── le faux GitHub ──
const site = { manifeste: null, requetes: [], eteint: false };
function manifeste (v, { auto = true, sha = null, notes = 'Version de banc.' } = {}) {
  const b = JARS[v];
  const h = sha256(b);
  return JSON.stringify({ version: v, sha256: sha || h, taille: b.length, url: `LEQG-${v}-${h.slice(0, 12)}.jar`,
    publie: '2026-12-07T20:00:00+01:00', notes, auto }, null, 2);
}
let serveurHttp = null;
function allumerSite () {
  serveurHttp = http.createServer((req, res) => {
    site.requetes.push({ url: req.url, ua: req.headers['user-agent'] || '' });
    if (req.url === '/dist/maj/derniere.json' && site.manifeste != null) {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(site.manifeste);
    }
    const m = req.url.match(/^\/dist\/maj\/LEQG-([0-9.]+)-[0-9a-f]{12}\.jar$/);
    if (m && JARS[m[1]]) {
      res.writeHead(200, { 'Content-Type': 'application/java-archive', 'Content-Length': JARS[m[1]].length });
      return res.end(JARS[m[1]]);
    }
    res.writeHead(404);
    res.end('404: Not Found');
  });
  return new Promise((r) => serveurHttp.listen(HTTPP, '127.0.0.1', r));
}
const eteindreSite = () => new Promise((r) => { serveurHttp.close(() => r()); serveurHttp.closeAllConnections() });

// ── le serveur, et « Minestrator » qui le relance ──
let opts = '';
function demarrer (fresh = false) {
  const args = [DIR, PORT, RCONP, JAR0, '--prod', '--garder-jar'];
  if (fresh) args.push('--fresh');
  const env = { ...process.env, LEQG_MAJ_AUTO: '1', LEQG_JAVA_OPTS: opts };
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), args, { encoding: 'utf8', env });
  console.log('   ' + (r.stdout || '').trim().split('\n').pop());
  return /READY/.test(r.stdout || '');
}
const enMarche = () => { try { process.kill(parseInt(fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8')), 0); return true } catch (e) { return false } };
const journal = () => { try { return fs.readFileSync(path.join(DIR, 'server.log'), 'utf8') } catch (e) { return '' } };
const arreter = () => spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'ignore' });
/** Attend que LEQG arrête le serveur tout seul, puis le relance comme Minestrator ; rend le journal de l'arrêt. */
async function attendreRelance (delai, nom) {
  await waitFor(() => !enMarche(), delai, 1000);
  check(!enMarche(), `${nom} : le serveur s'arrête tout seul`);
  const avant = journal();
  check(demarrer(), `${nom} : relancé (comme Minestrator)`);
  return avant;
}
async function attendreLog (re, delai) {
  await waitFor(() => re.test(journal()), delai, 500);
  return re.test(journal());
}
const version = () => (journal().match(/Enabling LEQG v(\S+)/) || [])[1];
const posee = () => fs.existsSync(UPDATE);
const etatMaj = () => { try { return fs.readFileSync(path.join(MAJ, 'etat.properties'), 'utf8') } catch (e) { return '' } };
const ligneMaj = (d) => (d.split('\n').find((l) => /Mise à jour automatique|de LEQG (est prête|demande|revient)|LEQG revient/.test(l)) || '').trim();
const seulTps = (d) => { const w = d.split('\n').filter((l) => /⚠|✘/.test(l)); return w.length > 0 && w.every((l) => /⚠ TPS /.test(l)); };
async function diag () {
  let d = L.rcon('leqg diag');
  const t0 = Date.now();
  while (Date.now() - t0 < 60000 && !/Tout est en ordre ✔/.test(d) && seulTps(d)) { await sleep(2000); d = L.rcon('leqg diag') }
  return d;
}
const toutEnOrdre = (d) => /Tout est en ordre ✔/.test(d);
const alertes = (d) => d.split('\n').filter((l) => /⚠|✘/.test(l)).join(' | ');
const erreursDepuis = (j) => j.split('\n').filter((l) => /Exception|SEVERE|ERROR\]/.test(l) && !/GravesX|ranull|graves|bstats/i.test(l)
  && !/démarre mal|test-panne|Panne de banc|plantage au démarrage|\[LEQG\] (⚠ )?Mise à jour automatique : /.test(l));
/** leqg maj verifier par la console, puis attend le résultat écrit dans etat.properties. */
async function verifier () {
  const avant = etatMaj().match(/verifie\.le=(\d+)/);
  L.rcon('leqg maj verifier');
  await waitFor(() => { const m = etatMaj().match(/verifie\.le=(\d+)/); return m && (!avant || m[1] !== avant[1]) }, 30000, 300);
  return (etatMaj().match(/verifie\.resultat=(\w+)/) || [])[1];
}
/** Remet le serveur à zéro côté mise à jour : arrêté, jar de départ, plus d'état ni de fichier en attente. */
function remettre (jar = JAR0) {
  arreter();
  fs.mkdirSync(path.dirname(JAR), { recursive: true });
  fs.copyFileSync(jar, JAR);
  fs.rmSync(MAJ, { recursive: true, force: true });
  fs.rmSync(path.dirname(UPDATE), { recursive: true, force: true });
}

async function connecter (nom) {
  const b = L.createBot(nom);
  b.inbox = b.inbox || [];
  await L.waitSpawn(b);
  mineflayerBots[nom] = b;
  return b;
}
const quitter = async (b) => { try { b.quit() } catch (e) { /* déjà parti */ } await sleep(800) };
function possede (n, champ, id, nombre) {
  const t = L.rcon(`data get entity ${n} ${champ}`);
  return t.split(/\},? ?\{/).some((o) => o.includes(`"minecraft:${id}"`) && new RegExp(`count: ${nombre}\\b`).test(o));
}
const dim = (n) => L.serverDim(n) || (L.rcon(`data get entity ${n} Dimension`).match(/"([a-z_]+:[a-z_0-9]+)"/) || [])[1];
const ADMIN = 'MajAdmin';
const JOUEUR = 'MajJoueur';

(async () => {
  console.log(`== maj-auto-banc : ${V0} → 2.13.3 / 2.13.4 / 2.13.5, site local ${URL_MANIFESTE} ==`);
  await allumerSite();
  opts = `-Dleqg.maj.url=${URL_MANIFESTE} -Dleqg.maj.delai-secondes=5`;
  remettre();
  check(demarrer(true), 'A0 serveur neuf démarré avec ' + V0);
  L.rcon(`op ${ADMIN}`, 'difficulty peaceful', 'gamerule spawn_monsters false');
  // PACK=<leqg-server-pack.zip> : son leqg-pack.txt est posé comme chez le propriétaire (la ligne du pack est vérifiée en F11)
  if (process.env.PACK) fs.writeFileSync(path.join(DIR, 'leqg-pack.txt'), execFileSync('unzip', ['-p', process.env.PACK, 'leqg-pack.txt']));

  if (SCENARIOS.includes('A')) {
    console.log('-- A : rien de publié (404) --');
    check(/Mise à jour automatique : en marche \(vérification dans 5 s, puis toutes les 3 heures\)/.test(journal()),
      'A1 console : « en marche (vérification dans 5 s, puis toutes les 3 heures) »', (journal().match(/.*Mise à jour automatique.*/) || [''])[0]);
    await waitFor(() => /verifie\.resultat=\w/.test(etatMaj()), 30000, 500);
    check((etatMaj().match(/verifie\.resultat=(\w+)/) || [])[1] === 'ABSENT', 'A2 première vérification toute seule : 404 → ABSENT', etatMaj().slice(0, 200));
    check(site.requetes.some((r) => r.url === '/dist/maj/derniere.json' && r.ua === `LEQG-maj/${V0}`), 'A2 requête du manifeste, User-Agent LEQG-maj/' + V0,
      JSON.stringify(site.requetes.slice(-2)));
    const d = await diag();
    check(/aucune version publiée pour l'instant/.test(d), 'A3 leqg diag : « aucune version publiée pour l\'instant »', ligneMaj(d));
    check(toutEnOrdre(d), 'A3 leqg diag : « Tout est en ordre ✔ »', alertes(d));
    check(!/⚠.*Mise à jour automatique/.test(journal()), 'A4 aucun avertissement de la mise à jour dans la console');
    const e = L.rcon('leqg maj');
    check(/Mise à jour automatique de LEQG/.test(e) && /aucune version publiée/i.test(e), 'A5 leqg maj : état lisible', e.slice(0, 300));
    check(!posee(), 'A6 rien dans plugins/update/');
  }

  if (SCENARIOS.includes('B')) {
    console.log('-- B : même version publiée --');
    site.manifeste = manifeste(V0);
    check(await verifier() === 'A_JOUR', 'B1 leqg maj verifier → à jour');
    const d = await diag();
    check(new RegExp(`LEQG ${V0.replace(/\./g, '\\.')} est la dernière version`).test(d), 'B2 leqg diag : « est la dernière version »', ligneMaj(d));
    check(toutEnOrdre(d), 'B2 « Tout est en ordre ✔ »', alertes(d));
    check(!posee() && !site.requetes.some((r) => /\.jar$/.test(r.url)), 'B3 aucun jar demandé ni posé');
  }

  if (SCENARIOS.includes('C')) {
    console.log('-- C : manifeste abîmé, site éteint, page HTML --');
    site.manifeste = '{pas du json';
    check(await verifier() === 'ERREUR', 'C1 manifeste abîmé → ERREUR');
    let d = await diag();
    check(toutEnOrdre(d) && /dernière vérification impossible/.test(d), 'C1 diag sans alerte : « dernière vérification impossible »', ligneMaj(d) + ' / ' + alertes(d));
    site.manifeste = '<html><body>Une page</body></html>';
    check(await verifier() === 'ERREUR', 'C2 page HTML à la place → ERREUR');
    site.manifeste = manifeste('2.13.3');
    await eteindreSite();
    check(await verifier() === 'RESEAU', 'C3 site éteint → RESEAU (nouvel essai plus tard)');
    d = await diag();
    check(toutEnOrdre(d), 'C3 diag : toujours « Tout est en ordre ✔ » (une panne de GitHub n\'est pas notre affaire)', alertes(d));
    check(!posee(), 'C4 rien de posé');
    check(erreursDepuis(journal()).length === 0, 'C5 aucune exception dans la console', erreursDepuis(journal()).slice(0, 3).join(' || '));
    await allumerSite();
  }

  if (SCENARIOS.includes('D')) {
    console.log('-- D : SHA-256 faux --');
    site.manifeste = manifeste('2.13.3', { sha: 'a'.repeat(64) });
    check(await verifier() === 'REFUSEE', 'D1 jar téléchargé mais refusé (SHA-256)');
    check(/⚠ Mise à jour automatique : jar de la 2\.13\.3 refusé : empreinte SHA-256 différente/.test(journal()), 'D2 console : « ⚠ … refusé : SHA-256 … »',
      (journal().match(/.*refusé.*/) || [''])[0]);
    check(!posee() && !fs.existsSync(path.join(MAJ, 'telechargement.tmp')), 'D3 rien de posé, rien qui traîne');
    site.manifeste = manifeste('2.13.3', { notes: '<red>pirate</red>' });
    const r = await verifier();
    check(r === 'ERREUR' || r === 'TELECHARGEE', 'D4 notes avec < > : manifeste lu sans balises', r);
    if (r === 'TELECHARGEE') { L.rcon('leqg maj annuler') }
  }

  if (SCENARIOS.includes('E')) {
    console.log('-- E : auto: false --');
    remettre(); check(demarrer(), 'E0 relancé, état remis à zéro');
    site.manifeste = manifeste(V0);
    await waitFor(() => /verifie\.resultat=\w/.test(etatMaj()), 30000, 500);
    const a = await connecter(ADMIN);
    await sleep(4000);
    site.manifeste = manifeste('2.13.3', { auto: false, notes: 'Il faut un nouveau port.' });
    const n0 = a.inbox.length;
    check(await verifier() === 'MANUELLE', 'E1 auto: false → MANUELLE');
    await waitFor(() => a.inbox.slice(n0).some((m) => /2\.13\.3 de LEQG est sortie, mais elle demande une étape à la main/.test(m)), 5000, 200);
    check(a.inbox.slice(n0).some((m) => /La 2\.13\.3 de LEQG est sortie, mais elle demande une étape à la main : suis le guide Minestrator, partie 14 \(Il faut un nouveau port\.\)/.test(m)),
      'E2 admin en jeu prévenu', a.inbox.slice(n0).join(' | ').slice(0, 300));
    check(!posee(), 'E3 rien de posé');
    await quitter(a);
    const a2 = await connecter(ADMIN);
    await waitFor(() => a2.inbox.some((m) => /demande une étape à la main/.test(m)), 8000, 250);
    check(a2.inbox.some((m) => /La 2\.13\.3 de LEQG est sortie, mais elle demande une étape à la main/.test(m)), 'E4 rappel à la connexion de l\'admin');
    check(await verifier() === 'MANUELLE' && journal().split('demande une étape à la main (guide').length === 2, 'E5 la console ne le répète pas à chaque vérification');
    const d = await diag();
    check(/La 2\.13\.3 de LEQG demande une étape à la main/.test(d) && toutEnOrdre(d), 'E6 leqg diag : information, pas d\'alerte', ligneMaj(d) + ' / ' + alertes(d));
    await quitter(a2);
    await sleep(15000);
    check(enMarche() && version() === V0, 'E7 aucun redémarrage');
  }

  if (SCENARIOS.includes('F')) {
    console.log('-- F : une vraie mise à jour, avec des joueurs --');
    remettre();
    site.manifeste = manifeste(V0);
    opts = `-Dleqg.maj.url=${URL_MANIFESTE} -Dleqg.maj.delai-secondes=5 -Dleqg.maj.test-panne=2.13.4:module`;
    check(demarrer(), 'F0 relancé (' + V0 + ')');
    await waitFor(() => /verifie\.resultat=\w/.test(etatMaj()), 30000, 500);
    const a = await connecter(ADMIN);
    const j = await connecter(JOUEUR);
    await sleep(1500);
    L.rcon(`clear ${JOUEUR}`, `give ${JOUEUR} minecraft:diamond 23`, `item replace entity ${JOUEUR} enderchest.0 with minecraft:emerald 24`);
    j.chat('/minijeux');
    await waitFor(() => dim(JOUEUR) === 'leqg:minijeux', 10000, 250);
    check(dim(JOUEUR) === 'leqg:minijeux', 'F1 un joueur au salon des mini-jeux', dim(JOUEUR));
    site.manifeste = manifeste('2.13.3', { notes: 'Version de banc 2.13.3.' });
    const n0 = a.inbox.length;
    check(await verifier() === 'TELECHARGEE', 'F2 2.13.3 téléchargée');
    check(posee() && sha256(fs.readFileSync(UPDATE)) === sha256(JARS['2.13.3']), 'F3 posée dans plugins/update/LEQG.jar, octet pour octet');
    check(fs.existsSync(path.join(MAJ, 'precedente', 'LEQG.jar')) && sha256(fs.readFileSync(path.join(MAJ, 'precedente', 'LEQG.jar'))) === sha256(JARS[V0])
      && fs.readFileSync(path.join(MAJ, 'precedente', 'version.txt'), 'utf8').trim() === V0, 'F3 ancienne version gardée dans plugins/LEQG/maj/precedente/');
    await waitFor(() => a.inbox.slice(n0).some((m) => /2\.13\.3 de LEQG est prête/.test(m)), 5000, 200);
    check(a.inbox.slice(n0).some((m) => /La 2\.13\.3 de LEQG est prête : elle s'installera toute seule dès que plus personne ne joue/.test(m)),
      'F4 admin prévenu : « prête, tout seul dès que plus personne ne joue »', a.inbox.slice(n0).join(' | ').slice(0, 300));
    const d = await diag();
    check(/La 2\.13\.3 de LEQG est prête/.test(d) && !/Nouvelle version de LEQG posée/.test(d), 'F5 leqg diag : une seule ligne, celle de la mise à jour', ligneMaj(d));
    check(toutEnOrdre(d), 'F5 « Tout est en ordre ✔ »', alertes(d));
    await sleep(20000);
    check(enMarche() && !/redémarrage dans/.test(journal()), 'F6 pas de redémarrage tant que des joueurs sont là (20 s)');
    // tout le monde part ; quelqu'un revient pendant le compte à rebours
    await quitter(a); await quitter(j);
    check(await attendreLog(/Mise à jour automatique : le serveur est vide, redémarrage dans 10 secondes pour mettre en place LEQG 2\.13\.3/, 30000),
      'F7 serveur vide → « redémarrage dans 10 secondes »');
    const j2 = await connecter(JOUEUR);
    check(await attendreLog(/MajJoueur arrive, le redémarrage attendra que le serveur soit de nouveau vide/, 8000), 'F8 un joueur arrive : compte annulé');
    await sleep(15000);
    check(enMarche() && version() === V0, 'F8 toujours en ' + V0 + ' 15 s après');
    check(dim(JOUEUR) === 'leqg:minijeux' || dim(JOUEUR) === 'minecraft:overworld', 'F8 le joueur est là', dim(JOUEUR));
    if (dim(JOUEUR) !== 'leqg:minijeux') { j2.chat('/minijeux'); await waitFor(() => dim(JOUEUR) === 'leqg:minijeux', 10000, 250) }
    await quitter(j2);
    const avant = await attendreRelance(90000, 'F9');
    check(/Le serveur s'arrête pour redémarrer/.test(avant) || /redémarr/.test(avant), 'F9 arrêt « pour redémarrer »');
    check(version() === '2.13.3', 'F10 la 2.13.3 tourne', version());
    check(/✔ Mise à jour automatique réussie : LEQG 2\.13\.2 → 2\.13\.3\./.test(journal()), 'F10 console : « ✔ Mise à jour automatique réussie »');
    check(!posee(), 'F10 plus rien dans plugins/update/');
    const d2 = await diag();
    check(toutEnOrdre(d2), 'F11 leqg diag : « Tout est en ordre ✔ »', alertes(d2));
    if (process.env.PACK) {
      const lp = (d2.split('\n').find((l) => /Pack serveur/.test(l)) || '').trim();
      check(new RegExp(`LEQG mis à jour depuis : la 2\\.13\\.3 tourne \\(le pack donnait la ${V0.replace(/\./g, '\\.')}\\)`).test(lp) && !/⚠|✘/.test(lp),
        'F11 ligne du pack : « LEQG mis à jour depuis … », sans alerte', lp);
    }
    const j3 = await connecter(JOUEUR);
    await sleep(2500);
    check(dim(JOUEUR) === 'minecraft:overworld', 'F12 le joueur des mini-jeux revient en survie', dim(JOUEUR));
    check(possede(JOUEUR, 'Inventory', 'diamond', 23) && possede(JOUEUR, 'EnderItems', 'emerald', 24), 'F12 ses affaires de survie sont intactes',
      L.rcon(`data get entity ${JOUEUR} Inventory`).slice(0, 160));
    await quitter(j3);
    check(erreursDepuis(journal()).length === 0, 'F13 démarrage de la 2.13.3 sans exception', erreursDepuis(journal()).slice(0, 3).join(' || '));
    await sleep(8000);
    check(enMarche() && version() === '2.13.3', 'F14 pas de nouveau redémarrage (aucune boucle)');
  }

  if (SCENARIOS.includes('G')) {
    console.log('-- G : la 2.13.4 démarre sans un module → retour à la 2.13.3 --');
    if (version() !== '2.13.3') { remettre(DIR.replace(/\/$/, '') + '-LEQG-2.13.3.jar'); demarrer() }
    site.manifeste = manifeste('2.13.4');
    check(await verifier() === 'TELECHARGEE', 'G1 2.13.4 téléchargée');
    let avant = await attendreRelance(90000, 'G2');
    check(/redémarrage dans 10 secondes pour mettre en place LEQG 2\.13\.4/.test(avant), 'G2 redémarrage tout seul (serveur vide)');
    check(version() === '2.13.4', 'G3 la 2.13.4 démarre', version());
    check(/La 2\.13\.4 de LEQG démarre mal \(le module survie ne démarre plus\) : l'ancienne version \(2\.13\.3\) est remise en place/.test(journal()),
      'G3 console : « démarre mal … l\'ancienne version (2.13.3) est remise en place »', (journal().match(/.*démarre mal.*/) || [''])[0]);
    avant = await attendreRelance(90000, 'G4');
    check(/retour à LEQG 2\.13\.3|redémarrage dans 10 secondes pour mettre en place LEQG 2\.13\.3/.test(avant), 'G4 redémarrage tout seul pour revenir');
    check(version() === '2.13.3', 'G5 la 2.13.3 tourne de nouveau', version());
    check(/LEQG est revenu à la 2\.13\.3 \(la 2\.13\.4 démarrait mal/.test(journal()), 'G5 console : « LEQG est revenu à la 2.13.3 »');
    const d = await diag();
    check(/retour en arrière \(2\.13\.4 → 2\.13\.3\)/.test(d), 'G6 leqg diag : le retour en arrière est signalé (⚠)', ligneMaj(d));
    check(await verifier() === 'IGNOREE' && !posee(), 'G7 la 2.13.4 n\'est plus réinstallée toute seule');
    await sleep(12000);
    check(enMarche() && version() === '2.13.3', 'G8 pas de boucle de redémarrages');
  }

  if (SCENARIOS.includes('H')) {
    console.log('-- H : la 2.13.5 plante au démarrage → retour à la 2.13.3 --');
    arreter();
    opts = `-Dleqg.maj.url=${URL_MANIFESTE} -Dleqg.maj.delai-secondes=5 -Dleqg.maj.test-panne=2.13.5:demarrage`;
    check(demarrer(), 'H0 relancé (' + version() + ')');
    const de = version();
    site.manifeste = manifeste('2.13.5');
    check(await verifier() === 'TELECHARGEE', 'H1 2.13.5 téléchargée');
    let avant = await attendreRelance(90000, 'H2');
    check(version() === '2.13.5', 'H3 la 2.13.5 démarre', version());
    check(await attendreLog(/La 2\.13\.5 de LEQG démarre mal \(plantage au démarrage/, 20000), 'H3 console : « démarre mal (plantage au démarrage …) »');
    avant = await attendreRelance(150000, 'H4');
    check(/Redémarrage pour remettre l'ancienne version de LEQG \(le serveur est vide\)/.test(avant), 'H4 redémarrage tout seul, LEQG arrêté');
    check(version() === de, 'H5 la ' + de + ' tourne de nouveau', version());
    check(/LEQG est revenu à la/.test(journal()), 'H5 console : « LEQG est revenu »');
    check(await verifier() === 'IGNOREE' && !posee(), 'H6 la 2.13.5 n\'est plus réinstallée toute seule');
    const e = L.rcon('leqg maj installer');
    check(/Redémarrage|2\.13\.5|Rien à installer|Recherche/.test(e), 'H7 leqg maj installer reste possible (force)', e.slice(0, 200));
    await sleep(4000);
    L.rcon('leqg maj annuler');
    await sleep(1000);
    check(!posee() && enMarche(), 'H7 leqg maj annuler : retiré, pas de redémarrage');
  }

  if (SCENARIOS.includes('I')) {
    console.log('-- I : maj.auto: false dans config.yml --');
    remettre();
    opts = `-Dleqg.maj.url=${URL_MANIFESTE} -Dleqg.maj.delai-secondes=5`;
    const cfg = path.join(DIR, 'plugins', 'LEQG', 'config.yml');
    fs.writeFileSync(cfg, fs.readFileSync(cfg, 'utf8').replace(/^(maj:\n(?:.*\n)*?\s+auto:) true/m, '$1 false'));
    check(/^maj:\n(?:.*\n)*?\s+auto: false/m.test(fs.readFileSync(cfg, 'utf8')), 'I0 config.yml : maj.auto: false');
    site.manifeste = manifeste('2.13.3');
    const n = site.requetes.length;
    check(demarrer(), 'I1 relancé');
    await sleep(15000);
    check(site.requetes.length === n, 'I2 aucune requête vers le site', `${site.requetes.length - n} requêtes`);
    check(!posee() && version() === V0, 'I2 rien de posé, rien redémarré');
    const d = await diag();
    check(/Mise à jour automatique coupée \(config\.yml, maj\.auto: false\)/.test(d) && toutEnOrdre(d), 'I3 leqg diag : « coupée », sans alerte', ligneMaj(d));
    check(await verifier() === 'DISPONIBLE' && !posee(), 'I4 leqg maj verifier regarde seulement : « DISPONIBLE », rien de téléchargé');
    const d4 = await diag();
    check(/coupée .*la 2\.13\.3 est sortie, leqg maj installer pour l'installer/.test(d4) && toutEnOrdre(d4), 'I4 leqg diag : « la 2.13.3 est sortie »', ligneMaj(d4));
    const r4 = L.rcon('leqg maj installer 10m');
    await waitFor(() => posee(), 20000, 300);
    check(posee(), 'I5 leqg maj installer télécharge quand même', r4.slice(0, 160));
    await sleep(2000);
    L.rcon('leqg redemarrer annuler');
    L.rcon('leqg maj annuler');
    await sleep(8000);
    check(enMarche() && version() === V0 && !posee(), 'I6 coupée : pas de redémarrage tout seul, annulé proprement');
    fs.writeFileSync(cfg, fs.readFileSync(cfg, 'utf8').replace(/^(maj:\n(?:.*\n)*?\s+auto:) false/m, '$1 true'));
  }

  if (SCENARIOS.includes('J')) {
    console.log('-- J : Paper ne met pas en place le jar posé → pas de boucle --');
    remettre();
    opts = `-Dleqg.maj.url=${URL_MANIFESTE} -Dleqg.maj.delai-secondes=5`;
    // un LEQG 2.13.9 que Paper ne reconnaît pas (name: LEQGX), présenté comme posé par nous il y a une minute
    const bizarre = DIR.replace(/\/$/, '') + '-LEQG-2.13.9-x.jar';
    execFileSync('python3', [path.join(TOOLS, 'jar-autre-version.py'), JAR0, bizarre, '2.13.9']);
    execFileSync('python3', ['-c', `import zipfile,sys
src,dst=sys.argv[1],sys.argv[2]
zi=zipfile.ZipFile(src); zo=zipfile.ZipFile(dst,'w',zipfile.ZIP_DEFLATED)
for i in zi.infolist():
    b=zi.read(i.filename)
    if i.filename=='plugin.yml': b=b.replace(b'name: LEQG',b'name: LEQGX',1)
    zo.writestr(i,b)
zo.close()`, bizarre, bizarre + '.2']);
    const jb = fs.readFileSync(bizarre + '.2');
    fs.mkdirSync(path.dirname(UPDATE), { recursive: true });
    fs.writeFileSync(UPDATE, jb);
    fs.mkdirSync(MAJ, { recursive: true });
    fs.writeFileSync(path.join(MAJ, 'etat.properties'), `attente.de=${V0}\nattente.vers=2.13.9\nattente.sha256=${sha256(jb)}\n`
      + `attente.modules=survie\nattente.date=${Date.now() - 60000}\nattente.retour=false\ntourne.version=${V0}\n`);
    site.manifeste = manifeste(V0);
    check(demarrer(), 'J0 démarré (' + V0 + ') avec un jar 2.13.9 que Paper ne prend pas');
    check(version() === V0, 'J1 Paper ne l\'a pas mis en place', version());
    check(/la 2\.13\.9 n'a pas été mise en place au redémarrage \(LEQG tourne toujours en/.test(journal()), 'J2 console : « n\'a pas été mise en place au redémarrage »',
      (journal().match(/.*2\.13\.9.*/) || [''])[0]);
    check(!posee(), 'J3 notre fichier est retiré de plugins/update/');
    check(/echouees=.*2\.13\.9/.test(etatMaj()), 'J3 la 2.13.9 est notée échouée');
    await sleep(25000);
    check(enMarche() && !/redémarrage dans 10 secondes/.test(journal()), 'J4 aucun redémarrage (pas de boucle) en 25 s, serveur vide');
  }

  if (SCENARIOS.includes('K')) {
    console.log('-- K : un autre LEQG sous un autre nom dans plugins/update/ --');
    remettre();
    opts = `-Dleqg.maj.url=${URL_MANIFESTE} -Dleqg.maj.delai-secondes=5`;
    site.manifeste = manifeste(V0);
    check(demarrer(), 'K0 démarré');
    await waitFor(() => /verifie\.resultat=\w/.test(etatMaj()), 30000, 500);
    const autre = path.join(path.dirname(UPDATE), 'LEQG-copie.jar');
    fs.mkdirSync(path.dirname(UPDATE), { recursive: true });
    fs.writeFileSync(autre, JARS['2.13.3']);
    site.manifeste = manifeste('2.13.4');
    check(await verifier() === 'BLOQUEE', 'K1 → BLOQUEE');
    check(/un autre LEQG est déjà posé dans plugins\/update\/ \(LEQG-copie\.jar\)/.test(journal()), 'K2 console : « un autre LEQG est déjà posé … (LEQG-copie.jar) »');
    check(!posee() && fs.existsSync(autre), 'K3 rien de posé, le fichier de l\'admin n\'est pas touché');
    fs.rmSync(autre);
  }

  if (SCENARIOS.includes('L')) {
    console.log('-- L : retour en arrière à la main --');
    remettre(DIR.replace(/\/$/, '') + '-LEQG-2.13.3.jar');
    opts = `-Dleqg.maj.url=${URL_MANIFESTE} -Dleqg.maj.delai-secondes=5`;
    site.manifeste = manifeste('2.13.3');
    check(demarrer() && version() === '2.13.3', 'L0 la 2.13.3 tourne');
    await waitFor(() => /tourne\.version=2\.13\.3/.test(etatMaj()), 30000, 500);
    arreter();
    fs.copyFileSync(JAR0, JAR); // l'admin remet l'ancien jar (plugins/LEQG/maj/precedente/LEQG.jar)
    check(demarrer() && version() === V0, 'L1 la ' + V0 + ' remise à la main tourne');
    check(/LEQG est revenu à la main de la 2\.13\.3 à la /.test(journal()), 'L2 console : « revenu à la main de la 2.13.3 »');
    await waitFor(() => /verifie\.resultat=IGNOREE/.test(etatMaj()), 30000, 500);
    check(await verifier() === 'IGNOREE' && !posee(), 'L3 la 2.13.3 n\'est pas réinstallée toute seule');
    site.manifeste = manifeste('2.13.4');
    check(await verifier() === 'TELECHARGEE', 'L4 la version suivante (2.13.4), elle, est installée');
    L.rcon('leqg maj annuler');
    await sleep(1000);
    check(enMarche() && version() === V0 && !posee(), 'L5 annulée, pas de redémarrage');
  }

  for (const b of Object.values(mineflayerBots)) await quitter(b);
  arreter();
  await eteindreSite();
  process.exit(L.summary() ? 1 : 0);
})().catch(async (e) => {
  console.error(e);
  try { arreter() } catch (e2) { /* rien */ }
  process.exit(1);
});
