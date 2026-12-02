#!/usr/bin/env node
// Faux bot Discord du banc : il fait ce que fera le vrai bot (client.js = l'implémentation de référence), contre un
// vrai serveur de test, et joue les scénarios D de docs/dev/DISCORD.md § 10.2 (détail : docs/dev/TESTING.md, « Discord »).
//
//   LEQG_TEST_CACHE=<cache> PORT=26301 RCON=26302 API=26303 [MJTEST=<MiniJeuxTest.jar>] \
//     node tools/dev/discord/faux-bot.js <dossier-du-serveur> <LEQG.jar> <D1|D2|D3|D4|D5|D10|DS|DJ|tout|preparer|surveiller>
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
  console.error('usage : faux-bot.js <dossier> <LEQG.jar> <D1|D2|D3|D4|D5|D10|DS|DJ|tout|preparer|surveiller>');
  process.exit(2);
}
const PORT = Number(process.env.PORT || 26301);
const RCON = Number(process.env.RCON || 26302);
const API = Number(process.env.API || 26303);
const OUTILS = path.resolve(__dirname, '..');
const DISCORD_YML = path.join(DIR, 'plugins/LEQG/discord.yml');
const SECRET = path.join(DIR, 'plugins/LEQG/discord/secret.txt');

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
  verifier('D1-1 etat : version 2.5.0, Minecraft 26.3', r.version === '2.5.0' && r.minecraft === '26.3', court(r));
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
    === '2.5.0' && dem.donnees.minecraft === '26.3' && dem.donnees.duree > 0 && !dem.donnees.apresPlantage, court(dem));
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
  verifier('D1-15 mise-a-jour 2.4.1 → 2.5.0 après le demarrage', m && m.donnees.de === '2.4.1'
    && m.donnees.vers === '2.5.0' && maj.evenements.map((x) => x.type).join() === 'arret,demarrage,mise-a-jour',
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
  r = await c.appeler({ port: API, cles: k, op: 'lier', args: { code: 'ABC123' } });
  verifier('D10-6 op prévue plus tard (lier) : « inconnue » en 2.5.0', r.statut === 200 && r.reponse.erreur === 'inconnue');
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
  const nouveau = path.join(path.dirname(path.resolve(DIR)), 'LEQG-2.5.1-test.jar');
  execFileSync('python3', [path.join(OUTILS, 'jar-autre-version.py'), JAR, nouveau, '2.5.1-test']);
  fs.copyFileSync(nouveau, path.join(DIR, 'plugins/LEQG.jar')); // serveur allumé (2.4.1 et plus)
  const vu = await attendre(async () => {
    const p = await evenements(avant.dernier);
    return p.evenements && p.evenements.find((x) => x.type === 'jar-en-attente') ? p : null;
  }, 330000, 5000);
  const j = vu && vu.evenements.find((x) => x.type === 'jar-en-attente');
  verifier('DJ-1 jar-en-attente (≤ 5 min) : 2.5.1-test, dans plugins, actuelle 2.5.0', j && j.donnees.version === '2.5.1-test'
    && j.donnees.ou === 'plugins' && j.donnees.actuelle === '2.5.0' && !j.donnees.plusAncienne, court(vu));
  const e = (await attendre(async () => {
    const x = (await api('etat')).reponse;
    return x && x.jarEnAttente ? x : null;
  }, 3000, 300)) || {};
  verifier('DJ-2 etat : jarEnAttente (≤ 1 s après)', e.jarEnAttente && e.jarEnAttente.version === '2.5.1-test', court(e));
  verifier('DJ-3 l\'API (chargée en mémoire) répond toujours', e.version === '2.5.0');
  rcon('leqg redemarrer 1m redemarrer mise à jour');
  await attendre(() => !vivant(), 120000, 1000);
  demarrer([], nouveau);
  const ev = await evenements(vu ? vu.dernier : avant.dernier);
  const types = ev.evenements ? ev.evenements.map((x) => x.type) : [];
  verifier('DJ-4 au retour : arret-prevu, arret, demarrage, mise-a-jour', types.join()
    === 'arret-prevu,arret,demarrage,mise-a-jour', JSON.stringify(types));
  const m = (ev.evenements || []).find((x) => x.type === 'mise-a-jour');
  verifier('DJ-5 mise-a-jour 2.5.0 → 2.5.1-test, même journal', m && m.donnees.de === '2.5.0'
    && m.donnees.vers === '2.5.1-test' && ev.journal === avant.journal, court(m));
  verifier('DJ-6 plus de jarEnAttente', !(await api('etat')).reponse.jarEnAttente);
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
  const scenarios = { D1, D2, D3, D4, D5, D10, DS, DJ };
  try {
    if (QUOI === 'surveiller') return await surveiller();
    if (QUOI === 'preparer' || QUOI === 'tout') await preparer();
    const liste = QUOI === 'tout' ? ['D1', 'D2', 'D3', 'D4', 'D5', 'D10', 'DS', 'DJ'] : QUOI === 'preparer' ? [] : QUOI.split(',');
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
