#!/usr/bin/env node
// Faux bot Discord du banc : il fait ce que fera le vrai bot (client.js = l'implémentation de référence), contre un
// vrai serveur de test, et joue les scénarios D de docs/dev/DISCORD.md § 10.2 (détail : docs/dev/TESTING.md, « Discord »).
//
//   LEQG_TEST_CACHE=<cache> PORT=26301 RCON=26302 API=26303 [MJTEST=<MiniJeuxTest.jar>] \
//     node tools/dev/discord/faux-bot.js <dossier-du-serveur> <LEQG.jar> <D1|…|D5|D7|D8|D9|D10|DS|DJ|tout|preparer|surveiller>
// D7 (liaison), D8 (stats survie / mini-jeux) et D9 (op stats) : 2.5.1, avec MiniJeuxTest.jar (MJTEST, « mjtest stat »).
// D11 (skin vu en jeu dans stats / stats-tous) : 2.5.2, avec MiniJeuxTest.jar (« mjtest textures »).
// D12 (inventaire), D13 (fiche), DLG (refus pendant le Loup-Garou, radio rouge) : 2.5.3, avec MiniJeuxTest.jar
// (« mjtest remplir »).
//
// « preparer » : serveur neuf (--fresh --prod --no-via), discord.yml réglé (actif: true, api.port = API), leqg reload.
// Chaque scénario part du serveur tel qu'il est (préparé et allumé), et le laisse allumé.
// « surveiller » : la boucle du vrai bot (toutes les 10 s : etat + evenements), affichée (Ctrl+C pour finir).
'use strict';
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const net = require('node:net');
const path = require('node:path');
const c = require('./client.js');

const [DIR, JAR, QUOI = 'tout'] = process.argv.slice(2);
if (!DIR || !JAR) {
  console.error('usage : faux-bot.js <dossier> <LEQG.jar> <D1|…|D13|DLG|DS|DJ|tout|preparer|surveiller>');
  process.exit(2);
}
const PORT = Number(process.env.PORT || 26301);
const RCON = Number(process.env.RCON || 26302);
const API = Number(process.env.API || 26303);
const OUTILS = path.resolve(__dirname, '..');
const DISCORD_YML = path.join(DIR, 'plugins/LEQG/discord.yml');
const SECRET = path.join(DIR, 'plugins/LEQG/discord/secret.txt');
// la version du plugin essayé (tirée du nom du jar, ou VERSION=…)
const VERSION = process.env.VERSION || ((/LEQG-([0-9][0-9A-Za-z.-]*)\.jar$/.exec(path.basename(JAR || '')) || [])[1]) || '2.5.3';
const TEST = VERSION.replace(/^(\d+)\.(\d+)\.(\d+).*$/, (x, a, b, c2) => `${a}.${b}.${Number(c2) + 1}-test`);

let ok = 0;
let ko = 0;
const rates = [];
function verifier(nom, cond, detail = '') {
  if (cond) {
    ok++;
    console.log(`  ✔ ${nom}`);
  } else {
    ko++;
    rates.push(nom);
    console.log(`  ✘ ${nom}${detail ? ' — ' + detail : ''}`);
  }
  return cond;
}
const dormir = (ms) => new Promise((r) => setTimeout(r, ms));
const court = (o) => JSON.stringify(o).slice(0, 400);

function rcon(cmd) {
  return execFileSync('python3', [path.join(OUTILS, 'rcon.py'), '--port', String(RCON), '--password', 'test', cmd],
    { encoding: 'utf8', timeout: 30000 });
}
function demarrer(options = [], jar = JAR) {
  const out = execFileSync(path.join(OUTILS, 'start-test-server.sh'), [DIR, String(PORT), String(RCON), jar, '--prod',
    ...options], { encoding: 'utf8', timeout: 400000, env: process.env });
  if (!out.includes('READY')) throw new Error('le serveur ne démarre pas :\n' + out);
}
function arreter() {
  execFileSync(path.join(OUTILS, 'stop-test-server.sh'), [DIR, String(RCON)], { encoding: 'utf8', timeout: 120000 });
}
function pid() {
  return Number(fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim());
}
/** kill -9 de la JVM (server.pid est celui de « timeout », qui l'a lancée : ses enfants d'abord). */
function tuer() {
  const p = pid();
  let enfants = [];
  try { enfants = execFileSync('pgrep', ['-P', String(p)], { encoding: 'utf8' }).trim().split(/\s+/).filter(Boolean); } catch { }
  for (const k of enfants) { try { process.kill(Number(k), 'SIGKILL'); } catch { } }
  try { process.kill(p, 'SIGKILL'); } catch { }
}
function vivant() {
  try { process.kill(pid(), 0); return true; } catch { return false; }
}
function cles() {
  return c.cles(fs.readFileSync(SECRET, 'utf8'));
}
async function api(op, args = {}, extra = {}) {
  return c.appeler({ port: API, cles: cles(), op, args, ...extra });
}
async function attendre(cond, ms, pas = 500) {
  const fin = Date.now() + ms;
  for (;;) {
    const r = await cond();
    if (r) return r;
    if (Date.now() > fin) return null;
    await dormir(pas);
  }
}
/** Le bot : tous les événements depuis `depuis` (pages de 200). */
async function evenements(depuis = 0) {
  let tout = [];
  let page;
  do {
    const r = await api('evenements', { depuis });
    if (r.statut !== 200) return { erreur: r.erreur || r.statut };
    page = r.reponse;
    tout = tout.concat(page.evenements);
    if (page.evenements.length) depuis = page.evenements[page.evenements.length - 1].n;
  } while (page.suite);
  return { journal: page.journal, dernier: page.dernier, evenements: tout };
}
/** Un joueur (bot mineflayer, via ViaVersion) se connecte ; rend le bot une fois apparu (bot.quit() pour partir). */
function joueur(nom) {
  const mineflayer = require(path.join(OUTILS, 'bot/node_modules/mineflayer'));
  return new Promise((resolve, reject) => {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: nom, version: '1.20.4', auth: 'offline' });
    const t = setTimeout(() => reject(new Error(nom + ' n\'apparaît pas')), 60000);
    b.once('spawn', () => { clearTimeout(t); resolve(b); });
    b.once('error', (e) => { clearTimeout(t); reject(e); });
    b.once('kicked', (r) => { clearTimeout(t); reject(new Error('expulsé : ' + JSON.stringify(r))); });
  });
}
function reglerDiscordYml(remplacements) {
  let s = fs.readFileSync(DISCORD_YML, 'utf8');
  for (const [re, par] of remplacements) s = s.replace(re, par);
  fs.writeFileSync(DISCORD_YML, s);
}
function lignesLog() {
  return fs.readFileSync(path.join(DIR, 'logs/latest.log'), 'utf8');
}

// ── préparation ──

async function preparer() {
  console.log('▶ Préparation : serveur neuf, discord.yml réglé, leqg reload');
  if (fs.existsSync(path.join(DIR, 'server.pid')) && vivant()) arreter();
  demarrer(['--fresh']);
  if (process.env.MJTEST) {
    fs.copyFileSync(process.env.MJTEST, path.join(DIR, 'plugins/MiniJeuxTest.jar'));
    arreter();
    demarrer();
  }
  verifier('P1 discord.yml livré désactivé', /^actif: false$/m.test(fs.readFileSync(DISCORD_YML, 'utf8')));
  verifier('P2 port de l\'API fermé tant que le module est désactivé', (await c.poster({ port: API, corps: '{}' })).erreur
    === 'ECONNREFUSED');
  reglerDiscordYml([[/^actif: false$/m, 'actif: true'], [/^ {2}port: \d+$/m, `  port: ${API}`]]);
  const r = rcon('leqg reload');
  verifier('P3 leqg reload', r.includes('rechargée'), r);
  verifier('P4 secret.txt créé (32 octets)', fs.existsSync(SECRET) && c.deb64(fs.readFileSync(SECRET, 'utf8').trim()).length
    === 32);
  const e = await api('etat');
  verifier('P5 l\'API répond après leqg reload', e.statut === 200 && e.reponse.version, court(e));
}

// ── D1 : état et événements au démarrage ──

async function D1() {
  console.log('▶ D1 — état et événements au démarrage');
  const e = await api('etat');
  const r = e.reponse || {};
  verifier(`D1-1 etat : version ${VERSION}, Minecraft 26.3`, r.version === VERSION && r.minecraft === '26.3', court(r));
  verifier('D1-2 etat : dernier tick il y a moins de 3 s', Math.abs(r.maintenant - r.dernierTick) < 3000, court(r));
  verifier('D1-3 etat : joueurs, maintenance, mode sécurité', Array.isArray(r.joueurs) && r.maintenance
    && r.maintenance.active === false && r.modeSecurite === false && typeof r.tps === 'number', court(r));
  verifier('D1-4 etat : heure du serveur à moins de 2 s de celle du bot', Math.abs(r.maintenant - Date.now()) < 2000);
  const avant = await evenements(0);
  verifier('D1-5 evenements : journal identifié', /^[A-Za-z0-9_-]{8,}$/.test(avant.journal || ''), court(avant));
  const diag = rcon('leqg diag serveur');
  verifier('D1-6 leqg diag : « Discord : relié »', /Discord : relié, le bot est passé il y a \d+ s/.test(diag), diag);
  const dd = rcon('leqg discord diag');
  const secret = fs.readFileSync(SECRET, 'utf8').trim();
  verifier('D1-7 leqg discord diag : 4 premiers caractères seulement', dd.includes(`« ${secret.slice(0, 4)} »`)
    && !dd.includes(secret.slice(0, 8)), dd);
  verifier('D1-8 leqg discord diag : IP vue, requêtes, horloge', /IP vue : 127\.0\.0\.1/.test(dd)
    && /horloge du VPS/.test(dd), dd);

  // arrêt normal (console) puis démarrage
  const tAvantStop = Date.now();
  arreter();
  verifier('D1-9 serveur arrêté : l\'API ne répond plus', (await api('etat')).erreur === 'ECONNREFUSED');
  demarrer();
  const apres = await evenements(avant.dernier);
  const types = apres.evenements.map((x) => x.type);
  verifier('D1-10 après un arrêt normal : arret puis demarrage', JSON.stringify(types) === '["arret","demarrage"]',
    JSON.stringify(types));
  const arret = apres.evenements.find((x) => x.type === 'arret') || {};
  verifier('D1-11 arret : pas prévu (console), daté', arret.donnees && arret.donnees.prevu === false
    && arret.t >= tAvantStop, court(arret));
  const dem = apres.evenements.find((x) => x.type === 'demarrage') || {};
  verifier('D1-12 demarrage : version, Minecraft, durée, pas après un plantage', dem.donnees && dem.donnees.version
    === VERSION && dem.donnees.minecraft === '26.3' && dem.donnees.duree > 0 && !dem.donnees.apresPlantage, court(dem));
  verifier('D1-13 même journal, numéros qui se suivent', apres.journal === avant.journal
    && apres.evenements[0] && apres.evenements[0].n === avant.dernier + 1, court(apres));
  verifier('D1-14 le secret n\'est jamais écrit dans le journal du serveur', !lignesLog().includes(secret)
    && !fs.readFileSync(path.join(DIR, 'server.log'), 'utf8').includes(secret));

  // mise à jour : la version mémorisée était une autre
  const etatYml = path.join(DIR, 'plugins/LEQG/discord/etat.yml');
  fs.writeFileSync(etatYml, fs.readFileSync(etatYml, 'utf8').replace(/derniere-version: .*/, 'derniere-version: 2.4.1'));
  arreter();
  demarrer();
  const maj = await evenements(apres.dernier);
  const m = maj.evenements.find((x) => x.type === 'mise-a-jour');
  verifier(`D1-15 mise-a-jour 2.4.1 → ${VERSION} après le demarrage`, m && m.donnees.de === '2.4.1'
    && m.donnees.vers === VERSION && maj.evenements.map((x) => x.type).join() === 'arret,demarrage,mise-a-jour',
  court(maj));

  // leqg reload : port changé → API rouverte sur le nouveau port
  reglerDiscordYml([[new RegExp(`^ {2}port: ${API}$`, 'm'), `  port: ${API + 1}`]]);
  rcon('leqg reload');
  const ancien = await c.poster({ port: API, corps: '{}' });
  const nouveau = await c.appeler({ port: API + 1, cles: cles(), op: 'etat' });
  verifier('D1-16 leqg reload, port changé : l\'ancien est fermé, le nouveau répond', ancien.erreur === 'ECONNREFUSED'
    && nouveau.statut === 200, court({ ancien, s: nouveau.statut }));
  verifier('D1-17 la console le dit', /Port changé \(\d+ → \d+\) : API rouverte sur le port/.test(lignesLog()));
  reglerDiscordYml([[new RegExp(`^ {2}port: ${API + 1}$`, 'm'), `  port: ${API}`]]);
  rcon('leqg reload');
  verifier('D1-18 retour au port d\'origine', (await api('etat')).statut === 200);
  // module éteint puis rallumé par leqg reload
  reglerDiscordYml([[/^actif: true$/m, 'actif: false']]);
  rcon('leqg reload');
  verifier('D1-19 actif: false + leqg reload : port fermé', (await c.poster({ port: API, corps: '{}' })).erreur
    === 'ECONNREFUSED');
  reglerDiscordYml([[/^actif: false$/m, 'actif: true']]);
  rcon('leqg reload');
  const re = await evenements(maj.dernier);
  verifier('D1-20 rallumé : l\'API répond, aucun faux « arret »/« demarrage »', re.evenements
    && re.evenements.length === 0, court(re));
}

// ── D2 : leqg redemarrer 1m ──

async function D2() {
  console.log('▶ D2 — redémarrage programmé');
  const avant = await evenements(0);
  rcon('leqg redemarrer 1m redemarrer banc D2 « essai »');
  let ev = await evenements(avant.dernier);
  const p = ev.evenements.find((x) => x.type === 'arret-prevu');
  verifier('D2-1 arret-prevu : 60 s, redémarrage, raison, par', p && p.donnees.secondes === 60
    && p.donnees.action === 'redemarrage' && p.donnees.raison === 'banc D2 « essai »' && typeof p.donnees.par === 'string'
    && Math.abs(p.donnees.fin - (p.t + 60000)) < 2000, court(ev));
  // l'état est publié chaque seconde par le thread principal : au plus 1 s de retard
  const e = (await attendre(async () => {
    const x = (await api('etat')).reponse;
    return x && x.compteARebours ? x : null;
  }, 3000, 300)) || {};
  verifier('D2-2 etat : compte à rebours en cours (≤ 1 s après)', e.compteARebours && e.compteARebours.reste <= 60
    && e.compteARebours.action === 'redemarrage', court(e));
  rcon('leqg redemarrer annuler');
  ev = await evenements(avant.dernier);
  verifier('D2-3 arret-annule', ev.evenements.map((x) => x.type).join() === 'arret-prevu,arret-annule', court(ev));
  verifier('D2-4 etat : plus de compte à rebours', await attendre(async () => !(await api('etat')).reponse.compteARebours,
    3000, 300));

  rcon('leqg redemarrer 1m redemarrer banc D2');
  const tDebut = Date.now();
  // la boucle du bot (toutes les 2 s ici) jusqu'à ce que le serveur ne réponde plus
  let dernierVu = avant.dernier;
  let derniereReponse = null;
  for (;;) {
    const r = await api('etat');
    if (r.statut !== 200) break;
    derniereReponse = r.reponse;
    const page = await evenements(dernierVu);
    if (page.dernier) dernierVu = page.dernier;
    if (Date.now() - tDebut > 120000) break;
    await dormir(2000);
  }
  const tFin = Date.now() - tDebut;
  verifier('D2-5 le serveur s\'arrête au bout d\'environ 60 s', tFin > 55000 && tFin < 90000, `${tFin} ms`);
  verifier('D2-6 juste avant, etat montrait le compte à rebours', derniereReponse && derniereReponse.compteARebours,
    court(derniereReponse));
  await attendre(() => !vivant(), 30000);
  demarrer();
  ev = await evenements(dernierVu);
  const types = ev.evenements.map((x) => x.type);
  verifier('D2-7 au retour : arret (prévu, redémarrage) puis demarrage', types.join() === 'arret,demarrage'
    && ev.evenements[0].donnees.prevu === true && ev.evenements[0].donnees.action === 'redemarrage', court(ev));
  verifier('D2-8 pas de faux plantage', !types.includes('demarrage-apres-plantage'));
}

// ── D3 : kill -9 ──

async function D3() {
  console.log('▶ D3 — plantage (kill -9)');
  const avant = await evenements(0);
  await dormir(31000); // au moins un battement après le démarrage
  const tKill = Date.now();
  tuer();
  await attendre(() => !vivant(), 15000);
  const r = await api('etat');
  verifier('D3-1 serveur tué : injoignable (connexion refusée)', r.erreur === 'ECONNREFUSED', court(r));
  demarrer();
  let ev = await evenements(avant.dernier);
  let types = ev.evenements.map((x) => x.type);
  verifier('D3-2 au retour : demarrage-apres-plantage puis demarrage, sans « arret »',
    types.join() === 'demarrage-apres-plantage,demarrage', JSON.stringify(types));
  const pl = ev.evenements[0] || { donnees: {} };
  verifier('D3-3 dernière activité : moins de 35 s avant le kill', pl.donnees.derniereActivite <= tKill
    && tKill - pl.donnees.derniereActivite < 35000, court(pl));
  verifier('D3-4 demarrage marqué « après un plantage »', ev.evenements[1] && ev.evenements[1].donnees.apresPlantage
    === true);
  verifier('D3-5 leqg discord diag le dit', /arrêt brutal constaté/.test(rcon('leqg discord diag')));
  // un 2e plantage juste après le redémarrage : le marqueur d'arrêt propre avait bien été effacé
  const d2 = ev.dernier;
  tuer();
  await attendre(() => !vivant(), 15000);
  demarrer();
  ev = await evenements(d2);
  types = ev.evenements.map((x) => x.type);
  verifier('D3-6 2e plantage aussitôt après : encore vu', types.join() === 'demarrage-apres-plantage,demarrage',
    JSON.stringify(types));
  // puis un arrêt normal : plus de plantage
  const d3 = ev.dernier;
  arreter();
  demarrer();
  ev = await evenements(d3);
  verifier('D3-7 arrêt normal ensuite : arret, demarrage', ev.evenements.map((x) => x.type).join() === 'arret,demarrage',
    court(ev));
}

// ── D4 : thread principal figé ──

async function D4() {
  console.log('▶ D4 — serveur figé (thread principal bloqué 40 s)');
  if (!fs.existsSync(path.join(DIR, 'plugins/MiniJeuxTest.jar'))) {
    verifier('D4-0 MiniJeuxTest.jar dans plugins (MJTEST=… à la préparation)', false);
    return;
  }
  const r0 = rcon('mjtest figer 40');
  verifier('D4-1 mjtest figer 40', r0.includes('figer 40'), r0);
  await dormir(3000);
  let fige = null;
  let repondues = 0;
  const debut = Date.now();
  while (Date.now() - debut < 36000) {
    const r = await api('etat');
    if (r.statut === 200) {
      repondues++;
      const ecart = r.reponse.maintenant - r.reponse.dernierTick;
      if (ecart > 30000) fige = { ecart, r: r.reponse };
    }
    await dormir(2000);
  }
  verifier('D4-2 l\'API répond pendant que le jeu est figé', repondues >= 12, `${repondues} réponses`);
  verifier('D4-3 dernierTick a plus de 30 s : le bot peut dire « figé »', fige !== null, court(fige));
  const ok = await attendre(async () => {
    const r = await api('etat');
    return r.statut === 200 && r.reponse.maintenant - r.reponse.dernierTick < 3000 ? r : null;
  }, 30000, 1000);
  verifier('D4-4 le serveur repart : dernierTick redevient frais', ok !== null);
}

// ── D5 : maintenance et sanctions ──

async function D5() {
  console.log('▶ D5 — maintenance, sanctions, aucune commande journalisée');
  const avant = await evenements(0);
  rcon('leqg maintenance 15m rester banc D5 [clic](http://x) @everyone');
  let ev = await evenements(avant.dernier);
  const m = ev.evenements.find((x) => x.type === 'maintenance');
  verifier('D5-1 maintenance : fin dans 15 min, raison telle quelle, par', m && Math.abs(m.donnees.fin - (m.t + 900000))
    < 5000 && m.donnees.raison === 'banc D5 [clic](http://x) @everyone' && m.donnees.par, court(ev));
  const e = (await attendre(async () => {
    const x = (await api('etat')).reponse;
    return x && x.maintenance && x.maintenance.active ? x : null;
  }, 3000, 300)) || {};
  verifier('D5-2 etat : maintenance active, raison', e.maintenance && e.maintenance.active === true
    && e.maintenance.raison === 'banc D5 [clic](http://x) @everyone', court(e));
  rcon('maintenance off');
  ev = await evenements(avant.dernier);
  const fin = ev.evenements.find((x) => x.type === 'maintenance-fin');
  verifier('D5-3 maintenance-fin (levée à la main, par)', fin && fin.donnees.par && !fin.donnees.prevue, court(ev));
  rcon('leqg maintenance 20s rester fin automatique');
  const auto = await attendre(async () => {
    const p = await evenements(avant.dernier);
    return p.evenements.filter((x) => x.type === 'maintenance-fin').length >= 2 ? p : null;
  }, 40000, 2000);
  const derniere = auto && auto.evenements.filter((x) => x.type === 'maintenance-fin').pop();
  verifier('D5-4 maintenance de 20 s : maintenance-fin « prévue » toute seule', derniere && derniere.donnees.prevue === true,
    court(auto));
  // un joueur passe (il doit être déjà venu pour être banni) ; etat le montre, en survie, sans position
  const b = await joueur('Pote_D5');
  const vu = await attendre(async () => {
    const x = (await api('etat')).reponse;
    return x && x.joueurs.length === 1 ? x : null;
  }, 5000, 300);
  verifier('D5-5a etat : le joueur en ligne (pseudo, uuid, espace survie), sans position', vu && vu.joueurs[0].pseudo
    === 'Pote_D5' && vu.joueurs[0].espace === 'survie' && /^[0-9a-f-]{36}$/.test(vu.joueurs[0].uuid)
    && Object.keys(vu.joueurs[0]).sort().join() === 'espace,pseudo,uuid', court(vu));
  const d = (await evenements(0)).dernier;
  const dc = await new Promise((resolve) => { b.once('end', () => resolve(true)); rcon('ban Pote_D5 1m banc'); });
  verifier('D5-5b ban : le joueur part', dc === true);
  rcon('unban Pote_D5');
  ev = await evenements(d);
  const s = ev.evenements.filter((x) => x.type === 'sanction');
  verifier('D5-5 sanctions : ban (avec fin) puis ban levé', s.length === 2 && s[0].donnees.sanction === 'ban'
    && s[0].donnees.joueur === 'Pote_D5' && s[0].donnees.fin > s[0].t && s[1].donnees.sanction === 'deban', court(ev));
  const d2 = (await evenements(0)).dernier;
  for (const cmd of ['leqg info', 'list', 'say coucou', 'leqg diag serveur', 'leqg discord diag', 'time set day']) rcon(cmd);
  await dormir(1500);
  verifier('D5-6 aucune commande n\'est journalisée', (await evenements(0)).dernier === d2);
}

// ── D10 : sécurité ──

async function D10() {
  console.log('▶ D10 — sécurité');
  const k = cles();
  const avant = await evenements(0);
  const faux = c.cles(c.b64(require('node:crypto').randomBytes(32)));
  let r = await c.appeler({ port: API, cles: faux, op: 'etat' });
  verifier('D10-1 mauvais secret : 404 sans corps', r.statut === 404 && r.corps === '', court(r));
  const bon = c.scellerRequete(k, Date.now(), require('node:crypto').randomBytes(12), '{"op":"etat","args":{}}');
  const o = JSON.parse(bon);
  const modif = c.deb64(o.c);
  modif[3] ^= 1;
  r = await c.poster({ port: API, corps: JSON.stringify({ ...o, c: c.b64(modif) }) });
  verifier('D10-2 message modifié : 404', r.statut === 404);
  const t = Date.now();
  const n = require('node:crypto').randomBytes(12);
  r = await c.appeler({ port: API, cles: k, op: 'etat', t, nonce: n });
  const r2 = await c.appeler({ port: API, cles: k, op: 'etat', t, nonce: n });
  verifier('D10-3 rejeu : 1re 200, 2e 404', r.statut === 200 && r2.statut === 404, `${r.statut} ${r2.statut}`);
  r = await c.appeler({ port: API, cles: k, op: 'etat', t: Date.now() + 120000 });
  verifier('D10-4 horloge +2 min : réponse chiffrée « horloge »', r.statut === 200 && r.reponse.erreur === 'horloge', court(r));
  r = await c.appeler({ port: API, cles: k, op: 'console', args: { commande: 'op Pirate' } });
  verifier('D10-5 op inconnue : « inconnue », rien d\'exécuté', r.statut === 200 && r.reponse.erreur === 'inconnue'
    && !/Pirate/.test(lignesLog()), court(r));
  r = await c.appeler({ port: API, cles: k, op: 'inventaire', args: { uuid: 'x' } });
  verifier('D10-6 op prévue plus tard (inventaire) : « inconnue »', r.statut === 200 && r.reponse.erreur === 'inconnue');
  r = await c.poster({ port: API, corps: Buffer.alloc(70 * 1024, 0x41) });
  verifier('D10-7 corps géant (70 Kio) : 404', r.statut === 404 || r.erreur === 'EPIPE' || r.erreur === 'ECONNRESET', court(r));
  r = await c.poster({ port: API, methode: 'GET', chemin: '/' });
  verifier('D10-8 GET / : 404 sans rien qui trahisse LEQG', r.statut === 404 && r.corps === ''
    && !JSON.stringify(r.entetes).toLowerCase().includes('leqg'), court(r));
  r = await c.poster({ port: API, chemin: '/leqg/v2', corps: '{}' });
  verifier('D10-9 autre chemin : 404', r.statut === 404);
  // connexion lente
  const t0 = Date.now();
  const lente = await new Promise((resolve) => {
    const s = net.connect(API, '127.0.0.1', () => s.write('POST /leqg/v1 HTTP/1.1\r\nContent-Length: 10\r\n'));
    s.on('close', () => resolve(Date.now() - t0));
    s.on('error', () => {});
  });
  verifier('D10-10 connexion lente fermée après ~5 s', lente >= 4500 && lente < 9000, `${lente} ms`);
  // 16 connexions lentes : la 17e est fermée tout de suite ; le bot repasse 5 s plus tard
  const lentes = [];
  for (let i = 0; i < 16; i++) {
    lentes.push(net.connect(API, '127.0.0.1', function () { this.write('POST /leqg/v1 HTTP/1.1\r\n'); }));
    lentes[i].on('error', () => {});
  }
  await dormir(500);
  r = await api('etat');
  verifier('D10-11 16 connexions occupées : la suivante est fermée (pas de file d\'attente)', r.statut !== 200, court(r));
  await dormir(5500);
  r = await api('etat');
  verifier('D10-12 5 s plus tard, le bot passe de nouveau', r.statut === 200);
  lentes.forEach((s) => s.destroy());
  // adresses autorisées
  reglerDiscordYml([[/^ {2}adresses-autorisees: \[\]$/m, '  adresses-autorisees: ["203.0.113.10"]']]);
  rcon('leqg reload');
  r = await api('etat');
  verifier('D10-13 IP non autorisée : refusée avant toute lecture', r.statut !== 200, court(r));
  reglerDiscordYml([[/^ {2}adresses-autorisees: .*$/m, '  adresses-autorisees: ["127.0.0.1"]']]);
  rcon('leqg reload');
  verifier('D10-14 IP autorisée : acceptée (sans rouvrir le port)', (await api('etat')).statut === 200);
  reglerDiscordYml([[/^ {2}adresses-autorisees: .*$/m, '  adresses-autorisees: []']]);
  rcon('leqg reload');
  // force brute depuis 127.0.0.2
  for (let i = 0; i < 20; i++) await c.appeler({ port: API, cles: faux, op: 'etat', localAddress: '127.0.0.2' });
  r = await c.appeler({ port: API, cles: k, op: 'etat', localAddress: '127.0.0.2' });
  verifier('D10-15 20 échecs en 1 min : 127.0.0.2 ignorée, même avec le bon secret', r.statut !== 200, court(r));
  verifier('D10-16 127.0.0.1 passe toujours', (await api('etat')).statut === 200);
  verifier('D10-17 une seule ligne dans le journal du serveur', (lignesLog().match(/L'adresse 127\.0\.0\.2 a raté/g) || [])
    .length === 1);
  const dd = rcon('leqg discord diag');
  verifier('D10-18 leqg discord diag : refus comptés et adresse ignorée', /mauvais mot de passe \d+/.test(dd)
    && /horloge \d+/.test(dd) && /rejouées \d+/.test(dd) && /op inconnue \d+/.test(dd) && /Adresse 127\.0\.0\.2 ignorée/.test(dd),
  dd);
  rcon('leqg discord debloquer');
  r = await c.appeler({ port: API, cles: k, op: 'etat', localAddress: '127.0.0.2' });
  verifier('D10-19 leqg discord debloquer', r.statut === 200);
  // nouveau secret : l'ancien cesse aussitôt de marcher
  const ancien = cles();
  const sec = rcon('leqg discord secret nouveau');
  verifier('D10-20 secret nouveau : dit où, jamais le secret', sec.includes('secret.txt')
    && !sec.includes(fs.readFileSync(SECRET, 'utf8').trim()), sec);
  r = await c.appeler({ port: API, cles: ancien, op: 'etat' });
  verifier('D10-21 l\'ancien secret ne marche plus', r.statut === 404);
  verifier('D10-22 le nouveau marche', (await api('etat')).statut === 200);
  const apres = await evenements(avant.dernier);
  verifier('D10-23 aucune attaque n\'a ajouté d\'événement', apres.evenements.length === 0, court(apres));
  const e = (await api('etat')).reponse;
  verifier('D10-24 le jeu tourne toujours (dernier tick frais)', e.maintenant - e.dernierTick < 3000,
    `tps ${e.tps} ; ` + court(e));
  console.log(`    (TPS moyen sur 1 min pendant D10 : ${e.tps})`);
}

// ── DS : mode sécurité (data.yml et data.yml.bak illisibles) ──

async function DS() {
  console.log('▶ DS — mode sécurité : le module Discord reste actif et le dit');
  const avant = await evenements(0);
  arreter();
  const data = path.join(DIR, 'plugins/LEQG/data.yml');
  const bak = data + '.bak';
  const garde = {};
  for (const f of [data, bak]) {
    if (fs.existsSync(f)) garde[f] = fs.readFileSync(f);
    fs.writeFileSync(f, 'joueurs: [ : pas du yaml\n');
  }
  demarrer();
  const e = (await api('etat')).reponse || {};
  verifier('DS-1 etat répond, modeSecurite: true', e.modeSecurite === true, court(e));
  const ev = await evenements(avant.dernier);
  const types = ev.evenements ? ev.evenements.map((x) => x.type) : [];
  verifier('DS-2 événements : arret, demarrage, mode-securite', types.join() === 'arret,demarrage,mode-securite',
    JSON.stringify(types));
  verifier('DS-3 leqg diag : module discord démarré malgré le mode sécurité', /Module discord ══[\s\S]*?Module démarré/
    .test(rcon('leqg diag discord')));
  arreter();
  for (const f of [data, bak]) {
    if (garde[f]) fs.writeFileSync(f, garde[f]); else fs.rmSync(f, { force: true });
  }
  demarrer();
  verifier('DS-4 data.yml rendu : plus de mode sécurité', (await attendre(async () => {
    const x = (await api('etat')).reponse;
    return x && x.modeSecurite === false ? x : null;
  }, 5000, 500)) !== null);
}

// ── DJ : nouvelle version posée serveur allumé (JarEnMemoire), puis redémarrage ──

async function DJ() {
  console.log('▶ DJ — nouveau LEQG.jar posé à chaud, puis redémarrage (jusqu\'à 6 min)');
  const avant = await evenements(0);
  const nouveau = path.join(path.dirname(path.resolve(DIR)), `LEQG-${TEST}.jar`);
  execFileSync('python3', [path.join(OUTILS, 'jar-autre-version.py'), JAR, nouveau, TEST]);
  fs.copyFileSync(nouveau, path.join(DIR, 'plugins/LEQG.jar')); // serveur allumé (2.4.1 et plus)
  const vu = await attendre(async () => {
    const p = await evenements(avant.dernier);
    return p.evenements && p.evenements.find((x) => x.type === 'jar-en-attente') ? p : null;
  }, 330000, 5000);
  const j = vu && vu.evenements.find((x) => x.type === 'jar-en-attente');
  verifier(`DJ-1 jar-en-attente (≤ 5 min) : ${TEST}, dans plugins, actuelle ${VERSION}`, j && j.donnees.version === TEST
    && j.donnees.ou === 'plugins' && j.donnees.actuelle === VERSION && !j.donnees.plusAncienne, court(vu));
  const e = (await attendre(async () => {
    const x = (await api('etat')).reponse;
    return x && x.jarEnAttente ? x : null;
  }, 3000, 300)) || {};
  verifier('DJ-2 etat : jarEnAttente (≤ 1 s après)', e.jarEnAttente && e.jarEnAttente.version === TEST, court(e));
  verifier('DJ-3 l\'API (chargée en mémoire) répond toujours', e.version === VERSION);
  rcon('leqg redemarrer 1m redemarrer mise à jour');
  await attendre(() => !vivant(), 120000, 1000);
  demarrer([], nouveau);
  const ev = await evenements(vu ? vu.dernier : avant.dernier);
  const types = ev.evenements ? ev.evenements.map((x) => x.type) : [];
  verifier('DJ-4 au retour : arret-prevu, arret, demarrage, mise-a-jour', types.join()
    === 'arret-prevu,arret,demarrage,mise-a-jour', JSON.stringify(types));
  const m = (ev.evenements || []).find((x) => x.type === 'mise-a-jour');
  verifier(`DJ-5 mise-a-jour ${VERSION} → ${TEST}, même journal`, m && m.donnees.de === VERSION
    && m.donnees.vers === TEST && ev.journal === avant.journal, court(m));
  verifier('DJ-6 plus de jarEnAttente', !(await api('etat')).reponse.jarEnAttente);
}

// ── D7 : liaison des comptes (L2) ──

const DLIA = '100000000000000071';
const DBOB = '100000000000000072';
const ADMIN = { discord: '100000000000000079', nom: 'leo_admin', admin: true };

/** Un joueur qui garde ses messages (texte brut) ; b.attendreMessage(re, ms). */
async function joueurQuiLit(nom) {
  const b = await joueur(nom);
  b.messages = [];
  b.on('messagestr', (m) => b.messages.push(m));
  b.attendreMessage = (re, ms = 8000) => attendre(() => b.messages.find((m) => re.test(m)) || null, ms, 200);
  return b;
}
async function codeEnJeu(b) {
  b.messages.length = 0;
  b.chat('/discord lier');
  const m = await b.attendreMessage(/Ton code : ([A-Z0-9]{3}-[A-Z0-9]{3})/);
  return m ? /Ton code : ([A-Z0-9]{3}-[A-Z0-9]{3})/.exec(m)[1] : null;
}

async function D7() {
  console.log('▶ D7 — liaison des comptes (codes, admins, joueur hors ligne, avis en jeu, équipe seulement)');
  const avant = await evenements(0);
  // Bob passe une fois puis s'en va (il sera lié hors ligne par un admin)
  const bob0 = await joueur('Bob');
  await dormir(1500);
  bob0.quit();
  await dormir(1500);
  const lia = await joueurQuiLit('Lia');
  await dormir(1000);
  const e0 = (await api('etat')).reponse || {};
  verifier('D7-1 etat annonce les ops de la L2', Array.isArray(e0.ops) && ['lier', 'stats', 'stats-tous', 'admin-lier']
    .every((x) => e0.ops.includes(x)), court(e0.ops));
  const code = await codeEnJeu(lia);
  verifier('D7-2 /discord lier donne un code K7M-Q2P (alphabet sans confusion)', code && /^[A-HJ-KM-NP-Z2-9]{3}-[A-HJ-KM-NP-Z2-9]{3}$/
    .test(code), code);
  verifier('D7-3 le message dit de ne le donner à personne, et combien de temps il marche', lia.messages.some((m) =>
    /Ne le donne à personne/.test(m)) && lia.messages.some((m) => /10 minutes, une seule fois/.test(m)),
  JSON.stringify(lia.messages));
  let r = await api('lier', { code: code.toLowerCase(), discord: DLIA, nom: 'lia_discord' }, { par: { discord: DLIA, nom: 'lia_discord' } });
  verifier('D7-4 lier (minuscules et tiret acceptés) : ok, pseudo Lia', r.reponse && r.reponse.ok === true
    && r.reponse.pseudo === 'Lia', court(r));
  const msgLie = await lia.attendreMessage(/Ton compte est lié à Discord : @lia_discord/);
  verifier('D7-5 en jeu : « Ton compte est lié à Discord : @lia_discord » + « ce n\'est pas moi » + ce que ça change',
    msgLie && lia.messages.some((m) => /Ce n'est pas moi/.test(m)) && lia.messages.some((m) => /Ce que ça change/.test(m)),
    JSON.stringify(lia.messages.slice(-8)));
  r = await api('lier', { code, discord: DBOB, nom: 'autre' });
  verifier('D7-6 le même code une 2e fois : refusé (« code »)', r.reponse && r.reponse.erreur === 'code', court(r));
  lia.messages.length = 0;
  lia.chat('/discord lier');
  verifier('D7-7 /discord lier déjà lié : « délie d\'abord »', await lia.attendreMessage(/déjà lié à @lia_discord/));
  // 5 codes faux pour un même compte Discord : même le bon code est refusé ensuite
  for (let i = 0; i < 5; i++) await api('lier', { code: 'AAAAAA', discord: '100000000000000073', nom: 'x' });
  r = await api('lier', { code: 'BBBBBB', discord: '100000000000000073', nom: 'x' });
  verifier('D7-8 5 codes faux : « trop-d-essais » avec l\'heure où réessayer', r.reponse && r.reponse.erreur === 'trop-d-essais'
    && r.reponse.reessayerA > Date.now(), court(r));
  // liens
  r = await api('liens');
  verifier('D7-9 liens : Lia ↔ lia_discord', r.reponse && r.reponse.liens.length === 1 && r.reponse.liens[0].discord === DLIA
    && r.reponse.liens[0].pseudo === 'Lia' && r.reponse.maj > 0, court(r));
  // délier depuis Discord
  lia.messages.length = 0;
  r = await api('delier', { discord: DLIA }, { par: { discord: DLIA, nom: 'lia_discord' } });
  verifier('D7-10 delier depuis Discord : ok', r.reponse && r.reponse.ok, court(r));
  verifier('D7-11 en jeu : « tu l\'as délié depuis Discord »', await lia.attendreMessage(/délié depuis Discord/));
  r = await api('delier', { discord: DLIA });
  verifier('D7-12 délier deux fois : « pas-lie »', r.reponse && r.reponse.erreur === 'pas-lie');
  // admin : lier un joueur HORS LIGNE (déjà venu), sans code
  r = await api('admin-lier', { discord: DBOB, nom: 'bob_d', joueur: 'Bob' }, { par: { discord: DLIA, nom: 'lia', admin: false } });
  verifier('D7-13 admin-lier sans par.admin : refusé (« admin »)', r.reponse && r.reponse.erreur === 'admin', court(r));
  r = await api('admin-lier', { discord: DBOB, nom: 'bob_d', joueur: 'Personne' }, { par: ADMIN });
  verifier('D7-14 admin-lier d\'un joueur jamais venu : « joueur-inconnu »', r.reponse && r.reponse.erreur === 'joueur-inconnu', court(r));
  r = await api('admin-lier', { discord: DBOB, nom: 'bob_d', joueur: 'bob' }, { par: ADMIN });
  verifier('D7-15 admin-lier de Bob hors ligne : ok, par « leo_admin (Discord) »', r.reponse && r.reponse.ok
    && r.reponse.pseudo === 'Bob' && r.reponse.par === 'leo_admin (Discord)', court(r));
  r = await api('admin-lier', { discord: '100000000000000074', nom: 'x', joueur: 'Bob' }, { par: ADMIN });
  verifier('D7-16 Bob déjà lié : « compte-deja-lie » (avec le compte Discord)', r.reponse && r.reponse.erreur === 'compte-deja-lie'
    && r.reponse.discord === DBOB, court(r));
  const bob = await joueurQuiLit('Bob');
  const avisBob = await bob.attendreMessage(/Pendant ton absence .*Un admin \(leo_admin \(Discord\)\) a lié ton compte au compte Discord @bob_d/, 20000); // envoyé 10 s après la connexion : marge pour une machine chargée
  verifier('D7-17 Bob à sa connexion : « Pendant ton absence … un admin a lié ton compte »', avisBob, JSON.stringify(bob.messages));
  // console : délier Bob (il est en ligne : prévenu tout de suite)
  bob.messages.length = 0;
  const dl = rcon('leqg discord delier Bob');
  verifier('D7-18 leqg discord delier Bob (console)', /n'est plus lié à @bob_d/.test(dl), dl);
  verifier('D7-19 Bob prévenu en jeu : « Un admin (console) a délié ton compte »', await bob.attendreMessage(/Un admin \(console\) a délié ton compte/));
  // de nouveau avec un code, pour la suite (D8, D9)
  const code2 = await codeEnJeu(lia);
  r = await api('lier', { code: code2, discord: DLIA, nom: 'lia_discord' });
  verifier('D7-20 Lia relie son compte', r.reponse && r.reponse.ok, court(r));
  const liste = rcon('leqg discord liens');
  verifier('D7-21 leqg discord liens : 1 compte, Lia ↔ @lia_discord', /1 compte/.test(liste) && /Lia ↔ @lia_discord/.test(liste), liste);
  // événements : lien / delien pour l'équipe seulement
  const ev = await evenements(avant.dernier);
  const l = ev.evenements.filter((x) => x.type === 'lien' || x.type === 'delien');
  verifier('D7-22 événements lien, delien, lien (admin), delien (admin), lien', l.map((x) => x.type + (x.donnees.admin ? '+admin'
    : '') + (x.donnees.origine ? ':' + x.donnees.origine : '')).join() === 'lien,delien:discord,lien+admin,delien:admin,lien',
  JSON.stringify(l.map((x) => [x.type, x.donnees.origine, x.donnees.admin])));
  verifier('D7-23 tous marqués « equipe » (jamais le salon public), avec joueur, uuid, compte Discord', l.every((x) =>
    x.donnees.equipe === true && x.donnees.joueur && x.donnees.uuid && x.donnees.discord && x.donnees.nomDiscord), court(l));
  verifier('D7-24 aucune commande dans le journal (ni /discord, ni leqg discord)', ev.evenements.every((x) =>
    ['lien', 'delien'].includes(x.type)) && !JSON.stringify(ev).includes('/discord'), JSON.stringify(ev.evenements.map((x) => x.type)));
  // 30 codes faux en tout : liaisons fermées une heure
  for (let i = 0; i < 30; i++) await api('lier', { code: 'CCCCCC', discord: String(200000000000000000n + BigInt(i)), nom: 'x' });
  r = await api('lier', { code: 'CCCCCC', discord: '300000000000000000', nom: 'x' });
  verifier('D7-25 30 codes faux en tout : « bloque »', r.reponse && r.reponse.erreur === 'bloque', court(r));
  bob.messages.length = 0;
  bob.chat('/discord lier');
  verifier('D7-26 en jeu : « les liaisons sont fermées pour un moment »', await bob.attendreMessage(/liaisons sont fermées/));
  verifier('D7-27 leqg discord diag le signale', /Liaisons fermées jusqu'à/.test(rcon('leqg discord diag')));
  rcon('leqg discord debloquer');
  const c3 = await codeEnJeu(bob);
  r = await api('lier', { code: c3, discord: DBOB, nom: 'bob_d' });
  verifier('D7-28 leqg discord debloquer : de nouveau possible', r.reponse && r.reponse.ok, court(r));
  // relu après un redémarrage
  lia.quit();
  bob.quit();
  arreter();
  demarrer();
  r = await api('liens');
  verifier('D7-29 après un redémarrage : les 2 liens sont toujours là', r.reponse && r.reponse.liens.length === 2, court(r));
  const yml = fs.readFileSync(path.join(DIR, 'plugins/LEQG/discord/liens.yml'), 'utf8');
  verifier('D7-30 liens.yml lisible (uuid, discord, nom-discord, pseudo)', /nom-discord: lia_discord/.test(yml) && /pseudo: Bob/.test(yml));
}

// ── D8 : stats de survie séparées des mini-jeux (EspaceChangeEvent, déconnexion, plantage) ──

async function statsDe(pseudo, extra = {}) {
  const r = await api('stats', { pseudo, ...extra });
  return r.reponse || {};
}
const n = (o, k) => (o && o[k]) || 0;
/** Attend que le joueur soit dans cet espace (d'après etat, publié chaque seconde). */
async function espace(pseudo, quoi, ms = 15000) {
  return attendre(async () => {
    const e = (await api('etat')).reponse;
    const j = e && e.joueurs.find((x) => x.pseudo === pseudo);
    return j && j.espace === quoi ? j : null;
  }, ms, 300);
}

// un nom neuf à chaque série (les stats de Minecraft d'un joueur ne repartent jamais de zéro)
const ISA = process.env.ISA || ('Isa' + String(Date.now() % 100000));

async function D8() {
  console.log('▶ D8 — stats : survie et mini-jeux séparées (passages, déconnexion, plantage)');
  const isa = await joueurQuiLit(ISA);
  await dormir(1500);
  rcon(`mjtest stat ${ISA} DEATHS 1`);
  rcon(`mjtest stat ${ISA} MINE_BLOCK 5 STONE`);
  let s = await statsDe(ISA);
  verifier('D8-1 en survie : 1 mort, 5 pierres, rien aux mini-jeux', n(s.survie, 'custom/deaths') === 1
    && n(s.survie, 'mined/stone') === 5 && !n(s.minijeux, 'custom/deaths') && s.enLigne === true, court(s));
  isa.chat('/minijeux');
  verifier('D8-2 Isa part aux mini-jeux', await espace(ISA, 'minijeux'));
  await dormir(1000);
  rcon(`mjtest stat ${ISA} DEATHS 3`);
  rcon(`mjtest stat ${ISA} MINE_BLOCK 20 SNOW_BLOCK`);
  s = await statsDe(ISA);
  verifier('D8-3 aux mini-jeux : survie 1 mort ; mini-jeux 3 morts, 20 blocs de neige', n(s.survie, 'custom/deaths') === 1
    && n(s.minijeux, 'custom/deaths') === 3 && n(s.minijeux, 'mined/snow_block') === 20 && !n(s.survie, 'mined/snow_block'),
  court({ survie: s.survie && s.survie['custom/deaths'], mj: s.minijeux }));
  isa.chat('/survie');
  await espace(ISA, 'survie');
  await dormir(1000);
  rcon(`mjtest stat ${ISA} DEATHS 1`);
  s = await statsDe(ISA);
  verifier('D8-4 de retour : survie 2 morts, mini-jeux 3', n(s.survie, 'custom/deaths') === 2 && n(s.minijeux, 'custom/deaths') === 3,
    court({ s: s.survie && s.survie['custom/deaths'], m: s.minijeux }));
  // déconnexion en plein mini-jeu
  isa.chat('/minijeux');
  await espace(ISA, 'minijeux');
  await dormir(1000);
  rcon(`mjtest stat ${ISA} DEATHS 2`);
  isa.quit();
  await dormir(2500);
  s = await statsDe(ISA);
  verifier('D8-5 parti aux mini-jeux (hors ligne, lu dans le fichier) : survie 2, mini-jeux 5', s.enLigne === false
    && n(s.survie, 'custom/deaths') === 2 && n(s.minijeux, 'custom/deaths') === 5, court({ e: s.enLigne, s: s.survie, m: s.minijeux }));
  const isa2 = await joueurQuiLit(ISA);
  await espace(ISA, 'survie');
  await dormir(2000);
  s = await statsDe(ISA);
  verifier('D8-6 revenu (retour en survie à la connexion) : survie 2, mini-jeux 5', n(s.survie, 'custom/deaths') === 2
    && n(s.minijeux, 'custom/deaths') === 5, court({ s: s.survie && s.survie['custom/deaths'], m: s.minijeux }));
  // plantage pendant un mini-jeu
  isa2.chat('/minijeux');
  await espace(ISA, 'minijeux');
  await dormir(1000);
  rcon(`mjtest stat ${ISA} DEATHS 4`);
  const iso = path.join(DIR, 'plugins/LEQG/stats/isolation');
  const fIso = fs.readdirSync(iso).map((f) => JSON.parse(fs.readFileSync(path.join(iso, f), 'utf8')))
    .filter((x) => x.depart).sort((a, b) => b.maj - a.maj)[0];
  verifier('D8-7 la photo du départ est sur le disque avant le plantage (2 morts de survie, 3+2 aux mini-jeux)', fIso
    && fIso.depart['custom/deaths'] === 2 && fIso.horsSurvie['custom/deaths'] === 5 && fIso.horsSurvie['mined/snow_block'] === 20,
  court(fIso));
  tuer();
  await attendre(() => !vivant(), 20000, 500);
  demarrer();
  const isa3 = await joueurQuiLit(ISA);
  await espace(ISA, 'survie');
  await dormir(2000);
  s = await statsDe(ISA);
  verifier('D8-8 après le plantage : la survie n\'a pas bougé (2 morts), mini-jeux ≥ 5', n(s.survie, 'custom/deaths') === 2
    && n(s.minijeux, 'custom/deaths') >= 5, court({ s: s.survie && s.survie['custom/deaths'], m: s.minijeux }));
  // compteurs du QG
  isa3.chat('bonjour tout le monde');
  isa3.chat('!coucou');
  await dormir(1500);
  s = await statsDe(ISA);
  verifier('D8-9 compteurs du QG : messages (nombre seulement), sessions (écrites à chaque départ ; le plantage perd au plus la dernière minute)', n(s.leqg, 'chat.messages') >= 1
    && n(s.leqg, 'chat.global') >= 1 && n(s.leqg, 'sessions') >= 2 && !JSON.stringify(s).includes('bonjour'), court(s.leqg));
  isa3.quit();
  await dormir(1500);
  const cpt = path.join(DIR, 'plugins/LEQG/stats/compteurs');
  verifier('D8-10 compteurs écrits dans stats/compteurs/<uuid>.json', fs.existsSync(cpt) && fs.readdirSync(cpt).some((f) => f.endsWith('.json')));
}

// ── D9 : l'op stats (par pseudo, compte Discord, uuid ; semaine ; stats-tous ; rien ne coûte au jeu) ──

async function D9() {
  console.log('▶ D9 — stats et stats-tous (périodes, instantanés, joueurs hors ligne, TPS)');
  const lia = await joueurQuiLit('Lia');
  await dormir(1000);
  let r = await api('stats', { discord: DLIA }, { par: { discord: DLIA, nom: 'lia_discord' } });
  const s = r.reponse || {};
  verifier('D9-1 stats par compte Discord : Lia, en ligne, lien, chiffres du moment', s.pseudo === 'Lia' && s.enLigne === true
    && s.discord === DLIA && s.nomDiscord === 'lia_discord' && Math.abs(s.chiffresDe - Date.now()) < 5000 && s.survie
    && s.survie['custom/play_time'] > 0 && s.premiereVenue > 0, court(s));
  verifier('D9-2 jamais de position (ni dernière mort avec coordonnées)', !/"x"|"z"|world\|/.test(JSON.stringify(s)), court(s));
  r = await api('stats', { uuid: s.uuid });
  verifier('D9-3 stats par uuid', r.reponse && r.reponse.pseudo === 'Lia');
  r = await api('stats', { pseudo: 'Bob' });
  verifier('D9-4 Bob hors ligne : lu dans le fichier (chiffresDe = date du fichier)', r.reponse && r.reponse.enLigne === false
    && r.reponse.chiffresDe > 0 && r.reponse.chiffresDe <= Date.now() && r.reponse.survie, court(r.reponse));
  r = await api('stats', { pseudo: 'Personne' });
  verifier('D9-5 joueur jamais venu : « inconnu »', r.reponse && r.reponse.erreur === 'inconnu', court(r));
  r = await api('stats', { discord: '100000000000000099' });
  verifier('D9-6 compte Discord pas lié : « pas-lie »', r.reponse && r.reponse.erreur === 'pas-lie', court(r));
  r = await api('stats', { pseudo: 'Lia', periode: 'mois' });
  verifier('D9-7 période inconnue : « forme »', r.reponse && r.reponse.erreur === 'forme');
  // instantané : pris une minute après le démarrage (celui du dernier 20 h manquait)
  const inst = path.join(DIR, 'plugins/LEQG/stats/instantanes');
  const pris = await attendre(() => fs.existsSync(inst) && fs.readdirSync(inst).some((f) => f.endsWith('.json.gz')), 90000, 2000);
  verifier('D9-8 instantané du jour écrit (stats/instantanes/AAAA-MM-JJ.json.gz)', pris);
  const fichier = pris ? fs.readdirSync(inst).find((f) => f.endsWith('.json.gz')) : null;
  const contenu = fichier ? JSON.parse(require('node:zlib').gunzipSync(fs.readFileSync(path.join(inst, fichier))).toString()) : {};
  verifier('D9-9 l\'instantané ne contient que des nombres (aucune position, aucun inventaire)', contenu.joueurs
    && Object.values(contenu.joueurs).every((j) => ['survie', 'minijeux', 'leqg'].every((k) => Object.values(j[k] || {})
      .every((v) => typeof v === 'number'))) && !/"x"|inventaire/.test(JSON.stringify(contenu)), court(contenu));
  // un instantané « d'il y a 8 jours » (copie de celui du jour) : la semaine se compte à partir de lui
  if (fichier) {
    const d = new Date(Date.parse(fichier.slice(0, 10) + 'T12:00:00Z') - 8 * 86400000).toISOString().slice(0, 10);
    fs.copyFileSync(path.join(inst, fichier), path.join(inst, d + '.json.gz'));
  }
  rcon('mjtest stat Lia JUMP 7');
  r = await api('stats', { pseudo: 'Lia', periode: 'semaine' });
  const sem = r.reponse && r.reponse.semaine;
  verifier('D9-10 période « semaine » : différence avec l\'instantané (7 sauts de plus)', sem && sem.depuis
    && n(sem.survie, 'custom/jump') >= 7, court(sem));
  const dateInst = fichier ? fichier.slice(0, 10) : '2026-01-01';
  const t0 = Date.now();
  r = await api('stats-tous', { depuis: dateInst });
  const tous = r.reponse || {};
  verifier(`D9-11 stats-tous {depuis} : tous les joueurs connus (Lia, Bob, Isa), différence et lien Discord (${Date.now() - t0} ms)`,
    Array.isArray(tous.joueurs) && ['Lia', 'Bob', ISA].every((p) => tous.joueurs.some((j) => j.pseudo === p))
    && tous.depuis && tous.depuis.date === dateInst && tous.joueurs.find((j) => j.pseudo === 'Lia').discord === DLIA
    && tous.joueurs.every((j) => j.difference), court(tous));
  verifier('D9-12 Isa : survie et mini-jeux séparés dans stats-tous aussi', (() => {
    const i = tous.joueurs && tous.joueurs.find((j) => j.pseudo === ISA);
    return i && n(i.survie, 'custom/deaths') === 2 && n(i.minijeux, 'custom/deaths') >= 5;
  })(), court(tous.joueurs && tous.joueurs.find((j) => j.pseudo === ISA)));
  r = await api('stats-tous', { depuis: 'hier' });
  verifier('D9-13 stats-tous avec une date mal écrite : « forme »', r.reponse && r.reponse.erreur === 'forme');
  // rien ne coûte au jeu : 40 requêtes stats et stats-tous d'affilée
  for (let i = 0; i < 20; i++) {
    await api('stats', { pseudo: 'Lia' });
    await api('stats-tous', {});
  }
  const e = (await api('etat')).reponse;
  const dd = rcon('leqg discord diag');
  const ms = /photo des stats en ([\d,]+) ms/.exec(dd);
  verifier(`D9-14 le jeu tourne (dernier tick frais, TPS ${e.tps}) ; photo des stats d'un joueur en ${ms ? ms[1] : '?'} ms`,
    e.maintenant - e.dernierTick < 3000 && e.tps > 18 && ms && parseFloat(ms[1].replace(',', '.')) < 25, dd);
  verifier('D9-15 leqg discord diag : liaison et stats', /Liaison : 2 comptes liés/.test(dd) && /Stats : \d+ joueurs? compté/.test(dd), dd);
  lia.quit();
}

// ── D11 : le skin vu en jeu dans stats et stats-tous (2.5.2) ──

const HEX1 = '1a4af718455d4aab528e7a61f86fa25e6a369d1768dcb13f7df319a713eb810b';
const HEX2 = '31f477eb1a7beee631c2ca64d06f8f68fa93a3386d04452ab27f43acdf1b60cb';
const URL1 = 'https://textures.minecraft.net/texture/' + HEX1;
const URL2 = 'https://textures.minecraft.net/texture/' + HEX2;
/** Une propriété « textures » comme celle de Mojang ou de SkinsRestorer (base64 d'un JSON). */
function textures(url, modele) {
  const skin = { url };
  if (modele) skin.metadata = { model: modele };
  return Buffer.from(JSON.stringify({ timestamp: Date.now(), profileId: '0', profileName: 'x', textures: { SKIN: skin } }))
    .toString('base64');
}
const ZED = process.env.ZED || ('Zed' + String(Date.now() % 100000));
const YAN = process.env.YAN || ('Yan' + String(Date.now() % 100000));

async function D11() {
  console.log('▶ D11 — skin vu en jeu (propriété textures) dans stats et stats-tous');
  const skinsJson = path.join(DIR, 'plugins/LEQG/stats/skins.json');
  let zed = await joueur(ZED);
  const yan = await joueur(YAN);
  await dormir(1500);
  let s = await statsDe(ZED);
  verifier('D11-1 joueur sans textures (bot hors ligne) : pas de champ skin', s.pseudo === ZED && !('skin' in s), court(s));
  let r = rcon(`mjtest textures ${ZED} ${textures('http://textures.minecraft.net/texture/' + HEX1, 'slim')}`);
  verifier('D11-2 textures posées sur le profil (comme SkinsRestorer)', /posees/.test(r), r);
  s = await statsDe(ZED);
  verifier('D11-3 stats : skin {url en https, modele slim}, relu tout de suite', s.skin && s.skin.url === URL1
    && s.skin.modele === 'slim' && Object.keys(s.skin).length === 2, court(s.skin));
  let t = (await api('stats-tous', {})).reponse || {};
  let z = t.joueurs && t.joueurs.find((j) => j.pseudo === ZED);
  let y = t.joueurs && t.joueurs.find((j) => j.pseudo === YAN);
  verifier('D11-4 stats-tous : même skin pour lui, pas de champ pour un joueur sans textures', z && z.skin
    && z.skin.url === URL1 && z.skin.modele === 'slim' && y && !('skin' in y), court([z, y]));
  verifier('D11-5 rien du skin dans les instantanés (bilan seulement)', (() => {
    const inst = path.join(DIR, 'plugins/LEQG/stats/instantanes');
    if (!fs.existsSync(inst)) return true;
    return fs.readdirSync(inst).filter((f) => f.endsWith('.json.gz')).every((f) => !/textures\.minecraft/.test(
      require('node:zlib').gunzipSync(fs.readFileSync(path.join(inst, f))).toString()));
  })());
  rcon(`mjtest textures ${ZED} ${textures('https://evil.example/texture/' + HEX2, 'classic')}`);
  s = await statsDe(ZED);
  verifier('D11-6 hôte refusé (evil.example) : le skin connu reste', s.skin && s.skin.url === URL1, court(s.skin));
  rcon(`mjtest textures ${ZED} ${textures(URL2)}`);
  s = await statsDe(ZED);
  verifier('D11-7 nouveau skin (sans metadata) : classic', s.skin && s.skin.url === URL2 && s.skin.modele === 'classic',
    court(s.skin));
  rcon(`mjtest textures ${ZED} aucune`);
  s = await statsDe(ZED);
  verifier('D11-8 textures retirées du profil : la dernière valeur vue reste', s.skin && s.skin.url === URL2, court(s.skin));
  // vu sans aucune demande de stats : relu chaque minute, écrit sur le disque
  rcon(`mjtest textures ${ZED} ${textures(URL1, 'slim')}`);
  const surDisque = await attendre(() => {
    try {
      const j = JSON.parse(fs.readFileSync(skinsJson, 'utf8'));
      const x = j.joueurs && Object.values(j.joueurs).find((v) => v.url === URL1 && v.modele === 'slim');
      return x || null;
    } catch { return null; }
  }, 150000, 2000);
  verifier('D11-9 skin changé en jeu vu sans demande (chaque minute) et écrit dans stats/skins.json', surDisque);
  zed.quit();
  yan.quit();
  await dormir(2000);
  s = await statsDe(ZED);
  verifier('D11-10 hors ligne : le dernier skin vu est gardé', s.enLigne === false && s.skin && s.skin.url === URL1
    && s.skin.modele === 'slim', court(s));
  arreter();
  demarrer();
  s = await statsDe(ZED);
  verifier('D11-11 après un redémarrage : toujours là (relu de skins.json)', s.skin && s.skin.url === URL1, court(s.skin));
  s = await statsDe(YAN);
  verifier('D11-12 joueur jamais vu avec des textures : pas de champ', s.pseudo === YAN && !('skin' in s), court(s));
  zed = await joueur(ZED);
  await dormir(4000);
  s = await statsDe(ZED);
  verifier('D11-13 reconnecté sans textures (hors ligne) : le skin gardé reste', s.enLigne === true && s.skin
    && s.skin.url === URL1, court(s.skin));
  zed.quit();
  await dormir(1500);
  // fichier abîmé : mis de côté, avertissement, le reste marche
  arreter();
  fs.writeFileSync(skinsJson, '{ abîmé');
  demarrer();
  const log = lignesLog();
  verifier('D11-14 skins.json abîmé : avertissement et mis de côté (.illisible)', /skins\.json illisible/.test(log)
    && fs.existsSync(skinsJson + '.illisible'), log.split('\n').filter((l) => /skins/.test(l)).join('\n'));
  s = await statsDe(ZED);
  verifier('D11-15 après le fichier abîmé : stats répond, sans skin (relu à la prochaine connexion)', s.pseudo === ZED
    && !('skin' in s), court(s));
  zed = await joueur(ZED);
  rcon(`mjtest textures ${ZED} ${textures(URL2, 'slim')}`);
  s = await statsDe(ZED);
  verifier('D11-16 puis le skin revient dès qu\'il est vu', s.skin && s.skin.url === URL2 && s.skin.modele === 'slim',
    court(s.skin));
  // contre-vérification : « /skin clear » de SkinsRestorer (ou un compte sans skin) = textures lisibles sans SKIN
  const parDefaut = Buffer.from(JSON.stringify({ timestamp: Date.now(), profileId: '0', profileName: ZED, textures: {} }))
    .toString('base64');
  rcon(`mjtest textures ${ZED} ${parDefaut}`);
  s = await statsDe(ZED);
  verifier('D11-17 skin par défaut (textures sans SKIN, comme /skin clear) : l\'ancien skin est oublié', s.pseudo === ZED
    && !('skin' in s), court(s));
  zed.quit();
  await dormir(1500);
}

// ── D12 : inventaire (L4, 2.5.3 : admins seulement, survie même aux mini-jeux, hors ligne) ──

const IVY = process.env.IVY || ('Ivy' + String(Date.now() % 100000));
const PAR_ADMIN = { par: ADMIN };
const contenu = (x) => JSON.stringify({ i: x.inventaire, a: x.armure, m: x.mainSecondaire, e: x.coffreEnder });
const caseDe = (liste, n) => (liste || []).find((o) => o.case === n) || {};
const aEnch = (o, nom, niv) => (o.enchantements || []).some(([k, v]) => k === nom && v === niv);
/** Ce que le joueur a lu en jeu qui ressemble à un avis de consultation (il ne doit jamais rien lire de tel). */
const avisConsultation = (b) => b.messages.filter((m) => /consult|👁|ta fiche|admin.*(regard|ouvert|vu)|depuis Discord/i.test(m));

async function D12() {
  console.log('▶ D12 — inventaire (admins seulement ; survie même aux mini-jeux ; hors ligne ; joueur non prévenu)');
  rcon('time set 1000'); rcon('difficulty peaceful'); // ni nuit ni monstres (un zombie tuait Ivy)
  const depuisEv = (await api('evenements', { depuis: 0 })).reponse.dernier;
  let ivy = await joueurQuiLit(IVY);
  await dormir(1500);
  rcon(`mjtest remplir ${IVY}`);
  await dormir(800);
  const logAvant = lignesLog().length; // après « remplir » (les commandes de remplissage parlent dans le journal)
  let r = await api('inventaire', { pseudo: IVY });
  verifier('D12-1 sans « par » : refusé (« admin »)', r.reponse && r.reponse.erreur === 'admin', court(r));
  r = await api('inventaire', { pseudo: IVY }, { par: { discord: DLIA, nom: 'lia_discord', admin: false } });
  verifier('D12-2 par un membre non admin : refusé (« admin »)', r.reponse && r.reponse.erreur === 'admin', court(r));
  r = await api('inventaire', { pseudo: 'Personne' + IVY.slice(-4) }, PAR_ADMIN);
  verifier('D12-3 joueur jamais venu : « inconnu »', r.reponse && r.reponse.erreur === 'inconnu', court(r));
  r = await api('inventaire', { uuid: 'pas-un-uuid' }, PAR_ADMIN);
  verifier('D12-4 uuid mal écrit : « forme »', r.reponse && r.reponse.erreur === 'forme', court(r));
  r = await api('inventaire', { discord: '100000000000000099' }, PAR_ADMIN);
  verifier('D12-5 compte Discord non lié : « pas-lie »', r.reponse && r.reponse.erreur === 'pas-lie', court(r));
  const enLigne = (await api('inventaire', { pseudo: IVY.toLowerCase() }, PAR_ADMIN)).reponse || {};
  verifier('D12-6 en ligne (pseudo en minuscules) : source joueur, pas aux mini-jeux', enLigne.source === 'joueur'
    && enLigne.enLigne === true && enLigne.auxMiniJeux === false && enLigne.pseudo === IVY, court(enLigne));
  const epee = caseDe(enLigne.inventaire, 0);
  verifier('D12-7 épée : nom donné à l\'enclume, Tranchant V, Butin III, usure [50, 2031]', epee.id === 'minecraft:netherite_sword'
    && /Épée de Léo/.test(epee.nom || '') && aEnch(epee, 'sharpness', 5) && aEnch(epee, 'looting', 3)
    && JSON.stringify(epee.usure) === '[50,2031]', court(epee));
  const boite = caseDe(enLigne.inventaire, 1);
  verifier('D12-8 boîte de Shulker ouverte (un niveau) : 64 diamants case 0, 3 pommes d\'or case 26', boite.id === 'minecraft:shulker_box'
    && caseDe(boite.contenu, 0).id === 'minecraft:diamond' && caseDe(boite.contenu, 0).n === 64
    && caseDe(boite.contenu, 26).id === 'minecraft:golden_apple', court(boite));
  const sac = caseDe(enLigne.inventaire, 2);
  verifier('D12-9 sac : son contenu', sac.id === 'minecraft:bundle' && (sac.contenu || []).some((o) => o.id === 'minecraft:arrow'
    && o.n === 10), court(sac));
  const livre = caseDe(enLigne.inventaire, 3);
  verifier('D12-10 livre écrit : le titre seulement, jamais les pages', livre.livre === 'Carnet'
    && !JSON.stringify(enLigne).includes('Page une'), court(livre));
  verifier('D12-11 élytres abîmées : usure [300, 432]', JSON.stringify(caseDe(enLigne.inventaire, 9).usure) === '[300,432]',
    court(caseDe(enLigne.inventaire, 9)));
  verifier('D12-12 livre enchanté : Raccommodage (enchantement stocké)', aEnch(caseDe(enLigne.inventaire, 12), 'mending', 1));
  verifier('D12-13 armure (tête, torse, jambes, pieds) et main secondaire', enLigne.armure && enLigne.armure.tete
    && enLigne.armure.tete.id === 'minecraft:turtle_helmet' && aEnch(enLigne.armure.tete, 'respiration', 3)
    && enLigne.armure.torse.id === 'minecraft:diamond_chestplate' && /Jambières/.test(enLigne.armure.jambes.nom || '')
    && enLigne.armure.pieds.id === 'minecraft:netherite_boots' && enLigne.mainSecondaire
    && enLigne.mainSecondaire.id === 'minecraft:shield', court({ a: enLigne.armure, m: enLigne.mainSecondaire }));
  verifier('D12-14 coffre de l\'Ender : 64 blocs de diamant (0), totem (13), 12 émeraudes (26)',
    caseDe(enLigne.coffreEnder, 0).id === 'minecraft:diamond_block' && caseDe(enLigne.coffreEnder, 13).id === 'minecraft:totem_of_undying'
    && caseDe(enLigne.coffreEnder, 26).n === 12, court(enLigne.coffreEnder));
  const parUuid = (await api('inventaire', { uuid: enLigne.uuid }, PAR_ADMIN)).reponse || {};
  verifier('D12-15 par uuid : le même inventaire', contenu(parUuid) === contenu(enLigne));
  // aux mini-jeux : la SURVIE (coffre), jamais ce qu'il a sur lui dans le salon
  ivy.chat('/minijeux');
  verifier('D12-16 Ivy part aux mini-jeux', await espace(IVY, 'minijeux'));
  await dormir(1000);
  const surLui = rcon(`data get entity ${IVY} Inventory`);
  const mj = (await api('inventaire', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D12-17 aux mini-jeux : source « coffre-survie », auxMiniJeux, le même inventaire de survie',
    mj.source === 'coffre-survie' && mj.auxMiniJeux === true && mj.enLigne === true && contenu(mj) === contenu(enLigne),
    court({ s: mj.source, e: mj.erreur }));
  verifier('D12-18 … alors que sur lui, il n\'a plus son épée (inventaire du salon)', !/netherite_sword/.test(surLui),
    surLui.slice(0, 160));
  ivy.quit();
  await dormir(2500);
  const mjHL = (await api('inventaire', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D12-19 parti aux mini-jeux (hors ligne) : toujours le coffre de survie', mjHL.source === 'coffre-survie'
    && mjHL.enLigne === false && contenu(mjHL) === contenu(enLigne), court({ s: mjHL.source, e: mjHL.erreur, d: mjHL.detail }));
  ivy = await joueurQuiLit(IVY);
  await espace(IVY, 'survie');
  await dormir(2000);
  ivy.quit();
  await dormir(2500);
  const hl = (await api('inventaire', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D12-20 hors ligne en survie : lu dans son fichier (world/players/data), le même inventaire', hl.source === 'fichier'
    && hl.enLigne === false && contenu(hl) === contenu(enLigne) && typeof hl.chiffresDe === 'number',
  court({ s: hl.source, e: hl.erreur, d: hl.detail, diff: contenu(hl) === contenu(enLigne) ? '' : contenu(hl).slice(0, 300) }));
  verifier('D12-21 case tenue en main donnée', typeof hl.tenue === 'number' && hl.tenue === enLigne.tenue, `${hl.tenue}/${enLigne.tenue}`);
  // fichier du joueur abîmé : erreur claire, jamais de plantage
  const dat = path.join(DIR, 'world/players/data', enLigne.uuid + '.dat');
  const sauve = fs.readFileSync(dat);
  fs.writeFileSync(dat, Buffer.from('pas du NBT'));
  r = await api('inventaire', { pseudo: IVY }, PAR_ADMIN);
  verifier('D12-22 fichier du joueur illisible : « hors-ligne » (avec la raison)', r.reponse && r.reponse.erreur === 'hors-ligne'
    && /illisible/.test(r.reponse.detail || ''), court(r));
  fs.writeFileSync(dat, sauve);
  // rien n'est dit au joueur ni écrit nulle part
  ivy = await joueurQuiLit(IVY);
  await dormir(3000);
  verifier('D12-23 le joueur n\'est pas prévenu (aucun message de consultation, même à sa connexion)',
    avisConsultation(ivy).length === 0, avisConsultation(ivy).join(' | '));
  ivy.quit();
  await dormir(1500);
  const ev = (await api('evenements', { depuis: depuisEv })).reponse.evenements;
  verifier('D12-24 rien dans le journal des événements', ev.every((e) => !/inventaire|fiche|consult/i.test(e.type + JSON.stringify(e.donnees))),
    ev.map((e) => e.type).join(','));
  const lignes = lignesLog().slice(logAvant);
  verifier('D12-25 rien dans le journal du serveur (ni l\'op, ni le contenu)', !/inventaire|Épée de Léo|totem/i.test(lignes),
    lignes.split('\n').filter((l) => /inventaire|Épée|totem/i.test(l)).slice(0, 3).join(' | '));
}

// ── D13 : fiche (L4, 2.5.3) ──

async function D13() {
  console.log('▶ D13 — fiche (position, carte, vie, effets, mini-jeux, hors ligne ; admins seulement)');
  rcon('time set 1000'); rcon('difficulty peaceful'); // ni nuit ni monstres (un zombie tuait Ivy)
  const depuisEv = (await api('evenements', { depuis: 0 })).reponse.dernier;
  rcon('gamerule natural_health_regeneration false'); // la vie reste celle de « remplir » (13,5)
  reglerDiscordYml([[/^ {2}lien: ".*"$/m, '  lien: "https://carte.exemple.fr"']]);
  rcon('leqg reload');
  let ivy = await joueurQuiLit(IVY);
  await dormir(1500);
  rcon(`tp ${IVY} 100 90 -200 45 0`);
  await dormir(4000); // il tombe jusqu'au sol (les dégâts de chute passent avant « remplir », qui fixe la vie)
  rcon(`mjtest remplir ${IVY}`);
  await dormir(1000);
  const logAvant = lignesLog().length;
  let r = await api('fiche', { pseudo: IVY });
  verifier('D13-1 sans « par » : refusé (« admin »)', r.reponse && r.reponse.erreur === 'admin', court(r));
  r = await api('fiche', { pseudo: IVY }, { par: { discord: DLIA, nom: 'lia', admin: false } });
  verifier('D13-2 non admin : refusé (« admin »)', r.reponse && r.reponse.erreur === 'admin', court(r));
  const f = (await api('fiche', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  const p = f.position || {};
  verifier('D13-3 en ligne : survie, surface, X 100 Z −200, regard Sud-ouest', f.enLigne === true && f.monde === 'survie'
    && p.dimension === 'surface' && Math.floor(p.x) === 100 && Math.floor(p.z) === -200 && p.regard === 'Sud-ouest', court(f));
  verifier('D13-4 lien squaremap centré sur lui (carte.lien rempli)',
    f.carte === 'https://carte.exemple.fr/?world=minecraft_overworld&zoom=4&x=100&z=-200', f.carte);
  verifier('D13-5 vie 13,5 / 24, niveau 37, survie, biome', f.vie === 13.5 && f.vieMax === 24 && f.niveau === 37
    && f.modeDeJeu === 'survie' && f.biome && /^minecraft:/.test(f.biome.cle) && typeof f.faim === 'number',
  court({ vie: f.vie, vieMax: f.vieMax, niveau: f.niveau, mode: f.modeDeJeu, faim: f.faim, biome: f.biome }));
  verifier('D13-6 effets : vision nocturne infinie, vitesse niveau 3', (f.effets || []).some((e) => e.type === 'night_vision'
    && e.secondes === -1) && (f.effets || []).some((e) => e.type === 'speed' && e.niveau === 3), court(f.effets));
  verifier('D13-7 connecté depuis, pas de partie, pas de loup-garou, avertissements', typeof f.connexion === 'number'
    && f.connexion <= Date.now() && f.partieMiniJeu === null && f.loupGarou === false && f.avertissements === 0, court(f));
  // une boîte de verre au Nether (ni lave ni feu : il doit pouvoir partir aux mini-jeux ensuite)
  rcon('execute in minecraft:the_nether run fill 7 68 -23 13 74 -17 minecraft:glass hollow');
  rcon(`execute in minecraft:the_nether run tp ${IVY} 10 69 -20`);
  await dormir(1500);
  const n = (await api('fiche', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D13-8 au Nether : dimension nether, lien vers le monde du Nether', n.position && n.position.dimension === 'nether'
    && /world=minecraft_the_nether&zoom=4&x=10&z=-20$/.test(n.carte || ''), court({ p: n.position, c: n.carte }));
  // retour au même endroit, en tombant de haut comme au début (la physique du bot le pose bien sur le sol)
  rcon(`execute in minecraft:overworld run tp ${IVY} 100.5 90 -199.5 45 0`);
  await dormir(5000);
  rcon(`mjtest remplir ${IVY}`); // la vie exacte (13,5) avant le départ
  await dormir(1000);
  // (« attends encore N s » après des dégâts : on réessaie)
  let parti = null;
  for (let essai = 0; essai < 5 && !parti; essai++) {
    ivy.messages.length = 0;
    ivy.chat('/minijeux');
    parti = await espace(IVY, 'minijeux', 6000);
  }
  verifier('D13-9 Ivy part aux mini-jeux', parti, ivy.messages.slice(-3).join(' | '));
  await dormir(1000);
  const m = (await api('fiche', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D13-10 aux mini-jeux : monde « minijeux », sa SURVIE (coffre) : position de départ, vie 13,5',
    m.monde === 'minijeux' && m.source === 'coffre-survie' && m.position && m.position.dimension === 'surface'
    && Math.floor(m.position.x) === 100 && m.vie === 13.5 && m.niveau === 37, court(m));
  verifier('D13-10b aux mini-jeux : le regard de survie aussi (coffre, contre-vérification 2.5.3)', m.position
    && ['Sud', 'Sud-ouest', 'Ouest', 'Nord-ouest', 'Nord', 'Nord-est', 'Est', 'Sud-est'].includes(m.position.regard), court(m.position));
  ivy.quit();
  await dormir(2500);
  const mhl = (await api('fiche', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D13-11 parti aux mini-jeux : hors ligne, monde « minijeux », survie du coffre', mhl.enLigne === false
    && mhl.monde === 'minijeux' && mhl.source === 'coffre-survie' && typeof mhl.derniereVenue === 'number', court(mhl));
  ivy = await joueurQuiLit(IVY);
  await espace(IVY, 'survie');
  await dormir(2000);
  ivy.quit();
  await dormir(2500);
  const hl = (await api('fiche', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D13-12 hors ligne en survie : lu dans son fichier (position, vie, niveau, effets, carte)', hl.enLigne === false
    && hl.source === 'fichier' && hl.position && Math.floor(hl.position.x) === 100 && Math.floor(hl.position.z) === -200
    && hl.position.dimension === 'surface' && hl.vie === 13.5 && hl.vieMax === 24 && hl.niveau === 37
    && (hl.effets || []).some((e) => e.type === 'night_vision' && e.secondes === -1) && /x=100&z=-200$/.test(hl.carte || '')
    && typeof hl.derniereVenue === 'number' && !('connexion' in hl), court(hl));
  rcon('gamerule natural_health_regeneration true');
  reglerDiscordYml([[/^ {2}lien: ".*"$/m, '  lien: ""']]);
  rcon('leqg reload');
  const sans = (await api('fiche', { pseudo: IVY }, PAR_ADMIN)).reponse || {};
  verifier('D13-13 carte.lien vide : pas de lien', sans.position && !('carte' in sans), court(sans));
  ivy = await joueurQuiLit(IVY);
  await dormir(3000);
  verifier('D13-14 le joueur n\'est pas prévenu', avisConsultation(ivy).length === 0, avisConsultation(ivy).join(' | '));
  ivy.quit();
  await dormir(1500);
  const ev = (await api('evenements', { depuis: depuisEv })).reponse.evenements;
  verifier('D13-15 rien dans le journal des événements', ev.every((e) => !/fiche|consult/i.test(e.type + JSON.stringify(e.donnees))),
    ev.map((e) => e.type).join(','));
  const lignes = lignesLog().slice(logAvant);
  // (seules les lignes de la fiche comptent : les « tp » du banc et la ligne de départ aux mini-jeux, qui existe
  // depuis la 2.2.0, donnent déjà une position)
  const suspectes = lignes.split('\n').filter((l) => /fiche|carte\.exemple|x=100&|Discord.*(-200|100)/i.test(l));
  verifier('D13-16 rien de la fiche dans le journal du serveur (ni l\'op, ni le lien, ni la position)', suspectes.length === 0,
    suspectes.slice(0, 3).join(' | '));
}

// ── DLG : fiche et inventaire refusés pour un participant d'une partie de Loup-Garou en cours (même un admin) ──

async function DLG() {
  console.log('▶ DLG — fiche et inventaire pendant une vraie partie de Loup-Garou');
  process.env.PORT = String(PORT);
  process.env.RCON = String(RCON);
  const G = require(path.join(OUTILS, 'bot/lg-lib'));
  const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan'];
  const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40] };
  rcon('gamerule advance_time false'); rcon('time set 1000'); rcon('difficulty peaceful');
  for (const x of NOMS) await G.connecter(x);
  await G.preparerLieux(NOMS, DEC);
  const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'voyante', 'villageois', 'villageois']);
  verifier('DLG-1 la partie est lancée', Object.values(roles).filter(Boolean).length === 4, JSON.stringify(roles));
  await dormir(2500);
  const [loup] = G.qui(roles, /Loup/);
  const [villageois] = G.qui(roles, /Villageois|Voyante/);
  const modele = (qui, id) => (rcon(`data get entity ${qui} Inventory[{id:"minecraft:${id}"}].components."minecraft:custom_model_data".strings[0]`)
    .match(/"(leqg:[a-z_]+)"/) || [])[1] || null;
  for (const op of ['fiche', 'inventaire']) {
    const a = await api(op, { pseudo: villageois }, PAR_ADMIN);
    verifier(`DLG-2 ${op} d'un participant, par un admin : refusé (« loupgarou »)`, a.reponse && a.reponse.erreur === 'loupgarou', court(a));
  }
  const horsPartie = await api('fiche', { pseudo: IVY }, PAR_ADMIN);
  verifier('DLG-3 un joueur hors partie (hors ligne) : fiche donnée', horsPartie.reponse && horsPartie.reponse.pseudo === IVY, court(horsPartie));
  // la radio de la meute : rouge (colorant rouge sans le pack, talkie rouge avec), allumée pour le loup le jour
  verifier('DLG-4 la radio du loup est rouge (red_dye, « leqg:talkie_meute_allume »)',
    modele(loup, 'red_dye') === 'leqg:talkie_meute_allume', `${loup} : ${modele(loup, 'red_dye')}`);
  verifier('DLG-4b la radio du village reste normale (echo_shard, « leqg:talkie_allume »), pas de radio rouge pour un villageois',
    modele(villageois, 'echo_shard') === 'leqg:talkie_allume' && modele(villageois, 'red_dye') === null,
    `${villageois} : ${modele(villageois, 'echo_shard')} / ${modele(villageois, 'red_dye')}`);
  // stats-tous marque les participants (même déconnectés) : le bot les laisse de côté dans le récap du dimanche
  const parti = NOMS.find((x) => x !== loup && x !== 'LgAlex');
  try { G.bots[parti].quit(); } catch { }
  await dormir(2500);
  const marques = (r) => new Set(((r.reponse || {}).joueurs || []).filter((j) => j.loupGarou === true).map((j) => j.pseudo));
  const pendant = marques(await api('stats-tous', {}));
  verifier(`DLG-7 stats-tous pendant la partie : les 4 participants marqués « loupGarou », ${parti} (déconnecté) compris, ${IVY} non`,
    NOMS.every((x) => pendant.has(x)) && !pendant.has(IVY) && pendant.size === 4, [...pendant].join(', '));
  rcon('leqg lg arreter');
  await dormir(3000);
  const apresTous = marques(await api('stats-tous', {}));
  verifier('DLG-8 stats-tous après la partie : plus personne marqué', apresTous.size === 0, [...apresTous].join(', '));
  const apres = await api('fiche', { pseudo: 'LgBea' }, PAR_ADMIN);
  verifier('DLG-5 après la partie : de nouveau donnée', apres.reponse && apres.reponse.pseudo === 'LgBea', court(apres));
  verifier('DLG-6 après la partie : plus de radio rouge', modele(loup, 'red_dye') === null && !/red_dye/.test(rcon(`data get entity ${loup} Inventory`)));
  for (const x of NOMS) { try { G.bots[x].quit(); } catch { } }
  await dormir(2000);
}

async function surveiller() {
  let depuis = 0;
  for (;;) {
    const e = await api('etat');
    if (e.statut !== 200) {
      console.log(new Date().toISOString(), 'INJOIGNABLE', e.erreur || e.statut);
    } else {
      const fige = e.reponse.maintenant - e.reponse.dernierTick > 30000;
      console.log(new Date().toISOString(), fige ? 'FIGÉ' : 'EN LIGNE', `${e.reponse.joueurs.length} joueur(s)`);
      const p = await evenements(depuis);
      for (const x of p.evenements || []) console.log('   ', x.n, x.type, JSON.stringify(x.donnees));
      if (p.dernier !== undefined) depuis = p.dernier;
    }
    await dormir(10000);
  }
}

(async () => {
  const scenarios = { D1, D2, D3, D4, D5, D7, D8, D9, D10, D11, D12, D13, DLG, DS, DJ };
  try {
    if (QUOI === 'surveiller') return await surveiller();
    if (QUOI === 'preparer' || QUOI === 'tout') await preparer();
    const liste = QUOI === 'tout' ? ['D1', 'D2', 'D3', 'D4', 'D5', 'D7', 'D8', 'D9', 'D10', 'D11', 'D12', 'D13', 'DLG', 'DS', 'DJ'] : QUOI === 'preparer' ? [] : QUOI.split(',');
    for (const s of liste) {
      if (!scenarios[s]) throw new Error('scénario inconnu : ' + s);
      await scenarios[s]();
    }
  } catch (e) {
    ko++;
    rates.push('exception');
    console.log('  ✘ exception :', e.stack || e);
  }
  console.log(`\nRésultat : ${ok}/${ok + ko}${rates.length ? ' — ratés : ' + rates.join(', ') : ''}`);
  process.exit(ko ? 1 : 0);
})();
