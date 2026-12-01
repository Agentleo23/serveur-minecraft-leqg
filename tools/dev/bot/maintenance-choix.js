// Banc « choix de la maintenance et de la fin du compte à rebours » (2.4.1).
//   C1 leqg maintenance en texte : état et aide dans la console, refus clairs (« arreter » sans durée, durée inconnue)
//   C2 menus en jeu : /leqg maintenance (durée → Redémarrer), /leqg redemarrer (durée → Maintenance → durée),
//      /admin → ⚒ Maintenance → 15 min → Rester allumé ; annulations accordées (« annulée », « annulés »)
//   C3 « rester » : joueur parti avec l'écran, op reste ; tient après un redémarrage ET après un kill -9
//   C4 « leqg redemarrer 15s maintenance 2m » : annonces « Maintenance du serveur », serveur toujours allumé à la fin,
//      joueur parti avec l'écran, op reste ; tient après un redémarrage
//   C5 « leqg maintenance 30m redemarrer 20s » : barre « Maintenance et redémarrage », écran de maintenance pour le
//      joueur, au revoir pour l'op, le serveur s'arrête ; relancé (comme Minestrator) : toujours en maintenance
//   C6 « leqg maintenance indeterminee arreter 15s » : pareil, « Maintenance et arrêt », durée indéterminée au retour
//   C7 « leqg redemarrer 15s arreter » et « leqg redemarrer 15s mise à jour » (compatibilité 2.4.0) : sans maintenance
//   C8 une maintenance qui finit pendant que le serveur est arrêté est levée au démarrage
// Usage : LEQG_TEST_CACHE=<cache> node maintenance-choix.js <port> <rcon> <dossier-serveur> <jar-LEQG> [C1 C2 … | tout]
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) ; le banc le relance lui-même quand LEQG l'arrête
// (start-test-server.sh ne relance pas tout seul : c'est ce que fait Minestrator).
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const PORT = process.argv[2] || '26110';
const RCONP = process.argv[3] || '26111';
const DIR = process.argv[4];
const JAR = process.argv[5];
const WANT = process.argv.slice(6);
process.env.PORT = PORT;
process.env.RCON = RCONP;
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const logText = () => { try { return fs.readFileSync(path.join(DIR, 'server.log'), 'utf8'); } catch (e) { return ''; } };

function plat (r) {
  if (r == null) return '';
  if (typeof r === 'string') { try { return plat(JSON.parse(r)); } catch (e) { return r; } }
  if (Array.isArray(r)) return r.map(plat).join('');
  if (typeof r === 'object') {
    if (r.type && r.value !== undefined && !r.text) return plat(r.value);
    let s = '';
    if (r.text !== undefined) s += plat(r.text);
    if (r[''] !== undefined) s += plat(r['']);
    if (r.translate !== undefined) s += `[${plat(r.translate)}]`;
    if (r.with) s += plat(r.with);
    if (r.extra) s += plat(r.extra);
    return s;
  }
  return String(r);
}

/** Connexion : { bot, kicked } (kicked = texte de l'écran, null s'il est entré). */
function tenter (name, ms = 30000) {
  return new Promise((resolve) => {
    const bot = L.createBot(name);
    bot.barres = [];
    bot.titres = [];
    const barre = (b) => { try { bot.barres.push(b.title.toString()); } catch (e) { /* ignoré */ } };
    bot.on('bossBarCreated', barre);
    bot.on('bossBarUpdated', barre);
    bot.on('title', (t) => bot.titres.push(plat(t)));
    const t = setTimeout(() => resolve({ bot, kicked: null, timeout: true }), ms);
    bot.once('kicked', (r) => { clearTimeout(t); resolve({ bot, kicked: plat(r) }); });
    bot.once('end', (r) => { setTimeout(() => { clearTimeout(t); resolve({ bot, kicked: bot.__kick || `(fin : ${r})` }); }, 300); });
    bot.once('spawn', async () => { await sleep(1500); clearTimeout(t); resolve({ bot, kicked: null }); });
  });
}
function ecouterKick (bot) { bot.__kick = null; bot.on('kicked', (r) => { bot.__kick = plat(r); }); }
async function join (name) {
  const r = await tenter(name, 60000);
  if (r.kicked) throw new Error(`${name} refusé : ${r.kicked}`);
  ecouterKick(r.bot);
  return r.bot;
}
async function quit (bot) { try { bot.quit(); } catch (e) { /* déjà parti */ } await sleep(1000); }

function pidDe () { return fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim(); }
function vivant () {
  const pid = pidDe();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  return [pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0);
}
async function waitDead (ms = 60000) { for (let i = 0; i < ms / 200; i++) { if (!vivant()) return true; await sleep(200); } return false; }
function start () {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, JAR, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non redémarré'); }
}
function stopServer () { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }); }
async function restart () { stopServer(); await waitDead(); start(); await sleep(1500); }
async function kill9 () {
  const pid = pidDe();
  spawnSync('pkill', ['-9', '-P', pid]);
  spawnSync('kill', ['-9', pid]);
  await waitDead();
  start();
  await sleep(1500);
}
/** Le serveur s'est arrêté tout seul (fin du compte à rebours) : on le relance comme Minestrator. */
async function relancerCommeMinestrator () {
  const mort = await waitDead(60000);
  const log = logText();
  start();
  await sleep(1500);
  return { mort, log };
}
const etat = () => rcon('maintenance etat');
const active = () => /Maintenance active/.test(etat());

// ── fenêtres (menus) ──
async function prochaineFenetre (bot, action, ms = 5000) {
  const p = new Promise((res) => bot.once('windowOpen', res));
  await action();
  return Promise.race([p, sleep(ms).then(() => null)]);
}
const titre = (w) => (w ? plat(w.title) : '');
async function clic (bot, slot) { await bot.clickWindow(slot, 0, 0).catch(() => {}); await sleep(500); }

const S = {};

S.C1 = async () => {
  rcon('maintenance off', 'leqg redemarrer annuler');
  const e = rcon('leqg maintenance');
  check(/n'est pas en maintenance/.test(e) && /leqg maintenance 1h redemarrer/.test(e),
    'C1 « leqg maintenance » dans la console : état + aide (pas de menu)', e.trim());
  const r = rcon('leqg maintenance arreter');
  check(/Donne d'abord la durée/.test(r) && /leqg maintenance off/.test(r) && !active(),
    'C1 « leqg maintenance arreter » sans durée : refusé, explique off / 1h arreter', r.trim());
  const r2 = rcon('leqg maintenance bientot');
  check(/Durée non comprise/.test(r2) && !active(), 'C1 durée inconnue : refusée', r2.trim());
  const r3 = rcon('leqg maintenance aide');
  check(/rester/.test(r3) && /redemarrer/.test(r3) && /arreter/.test(r3) && /indeterminee/.test(r3), 'C1 aide claire', r3.trim());
  const r4 = rcon('leqg aide');
  check(/leqg maintenance/.test(r4) && /redemarrer\|arreter\|maintenance/.test(r4), 'C1 /leqg aide cite maintenance et le choix de redemarrer', '');
  const r5 = rcon('leqg redemarrer');
  check(/Aucun compte à rebours/.test(r5) && /leqg redemarrer 10m maintenance 1h/.test(r5), 'C1 « leqg redemarrer » (console) : état et exemples', r5.trim());
};

S.C2 = async () => {
  rcon('maintenance off', 'leqg redemarrer annuler', 'op Chef', 'deop Pote');
  const chef = await join('Chef');
  const pote = await join('Pote');
  // /leqg maintenance → 1 heure → Redémarrer
  let w = await prochaineFenetre(chef, () => chef.chat('/leqg maintenance'));
  check(w && /Maintenance/.test(titre(w)), 'C2 /leqg maintenance ouvre le menu (durée)', titre(w));
  w = await prochaineFenetre(chef, () => clic(chef, 12));
  check(w && /Maintenance \(1 heure\)/.test(titre(w)), 'C2 1 heure → menu « et ensuite ? »', titre(w));
  const lores = w ? [11, 13, 15].map((i) => w.slots[i] && JSON.stringify(w.slots[i].nbt)) : [];
  check(lores.length === 3 && /Rester allum/.test(lores[0]) && /Red\\u00e9marrer|Redémarrer/.test(lores[1]) && /Arr\\u00eater|Arrêter/.test(lores[2]),
    'C2 trois choix : Rester allumé, Redémarrer, Arrêter', lores.map((x) => (x || '').slice(0, 60)).join(' | '));
  const t0 = pote.inbox.length;
  await clic(chef, 13);
  await sleep(800);
  let e = rcon('leqg redemarrer etat');
  check(/maintenance et redémarrage du serveur dans/.test(e), 'C2 Redémarrer : compte à rebours « maintenance et redémarrage »', e.trim());
  check(pote.inbox.slice(t0).some((m) => /Maintenance et redémarrage du serveur dans 1 minute/.test(m)), 'C2 annoncé à tous',
    pote.inbox.slice(t0).join(' | '));
  check(!active(), 'C2 la maintenance ne commence qu\'à la fin du compte à rebours');
  await waitFor(() => pote.barres.some((b) => /Maintenance et redémarrage du serveur dans/.test(b)), 3000);
  check(pote.barres.some((b) => /Maintenance et redémarrage du serveur dans 0:5\d|1:00/.test(b)), 'C2 barre en haut de l\'écran',
    pote.barres.slice(-2).join(' | '));
  const t1 = pote.inbox.length;
  rcon('leqg redemarrer annuler');
  await waitFor(() => pote.inbox.slice(t1).some((m) => /annulés/.test(m)), 3000);
  check(pote.inbox.slice(t1).some((m) => /Maintenance et redémarrage du serveur annulés : on continue de jouer/.test(m)),
    'C2 annulation accordée : « annulés »', pote.inbox.slice(t1).join(' | '));

  // /leqg redemarrer → 1 minute → Maintenance → indéterminée
  w = await prochaineFenetre(chef, () => chef.chat('/leqg redemarrer'));
  check(w && /Compte à rebours/.test(titre(w)), 'C2 /leqg redemarrer ouvre le menu (durée du compte à rebours)', titre(w));
  w = await prochaineFenetre(chef, () => clic(chef, 11));
  check(w && /Et à la fin \? \(1 minute\)/.test(titre(w)), 'C2 1 minute → « et à la fin ? »', titre(w));
  w = await prochaineFenetre(chef, () => clic(chef, 15));
  check(w && /Durée de la maintenance/.test(titre(w)), 'C2 Maintenance → choix de la durée', titre(w));
  await clic(chef, 14);
  await sleep(800);
  e = rcon('leqg redemarrer etat');
  check(/maintenance du serveur dans/.test(e) && /reste allumé en maintenance/.test(e) && /durée indéterminée/.test(e),
    'C2 compte à rebours « maintenance », serveur allumé', e.trim());
  const t2 = pote.inbox.length;
  rcon('leqg redemarrer annuler');
  await waitFor(() => pote.inbox.slice(t2).some((m) => /annulée/.test(m)), 3000);
  check(pote.inbox.slice(t2).some((m) => /Maintenance du serveur annulée/.test(m)), 'C2 annulation : « Maintenance du serveur annulée »',
    pote.inbox.slice(t2).join(' | '));

  // /admin → ⚒ Maintenance → 15 minutes → Rester allumé
  w = await prochaineFenetre(chef, () => chef.chat('/admin'));
  w = await prochaineFenetre(chef, () => clic(chef, 20));
  check(w && /Maintenance/.test(titre(w)), 'C2 /admin → bouton ⚒ Maintenance', titre(w));
  w = await prochaineFenetre(chef, () => clic(chef, 10));
  check(w && /Maintenance \(15 minutes\)/.test(titre(w)), 'C2 15 minutes → et ensuite ?', titre(w));
  await clic(chef, 11);
  await waitFor(() => pote.__kick, 16000, 200);
  check(/Le QG est en maintenance/.test(pote.__kick || ''), 'C2 Rester allumé : le joueur part avec l\'écran de maintenance', pote.__kick || '');
  check(!chef.__kick && /Chef/.test(rcon('list')), 'C2 l\'op reste');
  check(active() && /15 minutes|14 minutes/.test(etat()), 'C2 maintenance active, 15 minutes', etat().trim());
  rcon('maintenance off');
  await quit(chef);
};

S.C3 = async () => {
  rcon('maintenance off', 'leqg redemarrer annuler', 'op Chef', 'deop Pote');
  const chef = await join('Chef');
  const pote = await join('Pote');
  const out = rcon('leqg maintenance 30m rester test C3');
  check(/Maintenance activée/.test(out) && /reste allumé/.test(out), 'C3 « leqg maintenance 30m rester test C3 »', out.trim());
  await waitFor(() => pote.__kick, 16000, 200);
  check(/Le QG est en maintenance/.test(pote.__kick || '') && /test C3/.test(pote.__kick || ''), 'C3 le joueur part avec l\'écran (raison)', pote.__kick || '');
  check(!chef.__kick, 'C3 l\'op reste');
  await quit(chef);
  await restart();
  check(active() && /test C3/.test(etat()), 'C3 après un redémarrage : toujours en maintenance', etat().trim());
  let r = await tenter('Pote');
  check(r.kicked && /Le QG est en maintenance/.test(r.kicked), 'C3 joueur refusé après le redémarrage', r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  await kill9();
  check(active() && /test C3/.test(etat()) && /(29|30) minutes/.test(etat()), 'C3 après un kill -9 : toujours en maintenance, même fin', etat().trim());
  r = await tenter('Pote');
  check(r.kicked && /Le QG est en maintenance/.test(r.kicked), 'C3 joueur refusé après le kill -9', r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  rcon('maintenance off');
};

S.C4 = async () => {
  rcon('maintenance off', 'leqg redemarrer annuler', 'op Chef', 'deop Pote');
  const chef = await join('Chef');
  const pote = await join('Pote');
  const t0 = pote.inbox.length;
  const out = rcon('leqg redemarrer 15s maintenance 2m test C4');
  check(/maintenance du serveur dans 15 secondes/.test(out), 'C4 « leqg redemarrer 15s maintenance 2m test C4 »', out.trim());
  await waitFor(() => pote.inbox.slice(t0).some((m) => /Maintenance du serveur dans/.test(m)), 3000);
  check(pote.inbox.slice(t0).some((m) => /Maintenance du serveur dans 15 secondes/.test(m) && /test C4/.test(m)),
    'C4 annonce « Maintenance du serveur dans 15 secondes » (raison)', pote.inbox.slice(t0).join(' | '));
  await waitFor(() => pote.barres.some((b) => /^Maintenance du serveur dans/.test(b)), 3000);
  check(pote.barres.some((b) => /^Maintenance du serveur dans 0:1\d/.test(b)), 'C4 barre « Maintenance du serveur dans 0:1x »', pote.barres.slice(-1).join(''));
  await waitFor(() => pote.__kick, 25000, 200);
  check(pote.titres.some((t) => /Maintenance du serveur/.test(t)), 'C4 titre des dernières secondes : « Maintenance du serveur »', pote.titres.slice(-3).join(' | '));
  check(/Le QG est en maintenance/.test(pote.__kick || '') && /test C4/.test(pote.__kick || '') && /\(dans (2 minutes|1 minute|\d+ secondes)\)/.test(pote.__kick || ''),
    'C4 à la fin : le joueur part avec l\'écran de maintenance (2 minutes)', pote.__kick || '');
  await sleep(1500);
  check(vivant() && /Chef/.test(rcon('list')) && !chef.__kick, 'C4 le serveur reste allumé, l\'op reste');
  check(active(), 'C4 maintenance active', etat().trim());
  await quit(chef);
  await restart();
  check(active() && /test C4/.test(etat()), 'C4 après un redémarrage : toujours en maintenance', etat().trim());
  rcon('maintenance off');
};

async function cheminArret (nom, cmd, motBarre, attenduLog, attenduEtat) {
  rcon('maintenance off', 'leqg redemarrer annuler', 'op Chef', 'deop Pote');
  const chef = await join('Chef');
  const pote = await join('Pote');
  const out = rcon(cmd);
  check(/Compte à rebours lancé/.test(out), `${nom} « ${cmd} »`, out.trim());
  await waitFor(() => pote.barres.some((b) => b.startsWith(motBarre)), 4000);
  check(pote.barres.some((b) => b.startsWith(motBarre + ' du serveur dans')), `${nom} barre « ${motBarre} du serveur dans … »`, pote.barres.slice(-1).join(''));
  check(!active(), `${nom} pas encore en maintenance pendant le compte à rebours`);
  await waitFor(() => pote.__kick && chef.__kick, 40000, 200);
  check(/Le QG est en maintenance/.test(pote.__kick || ''), `${nom} le joueur part avec l'écran de maintenance`, pote.__kick || '');
  check(chef.__kick && !/Le QG est en maintenance/.test(chef.__kick), `${nom} l'op part avec l'au revoir`, chef.__kick || '');
  const { mort, log } = await relancerCommeMinestrator();
  check(mort, `${nom} LEQG a arrêté le serveur`);
  check(attenduLog.test(log) && /Au démarrage, le serveur sera encore en maintenance/.test(log), `${nom} console : arrêt annoncé, maintenance au démarrage`,
    log.split('\n').filter((l) => /s'arrête|maintenance/i.test(l)).slice(-4).join(' / '));
  check(active() && attenduEtat.test(etat()), `${nom} relancé (comme Minestrator) : toujours en maintenance`, etat().trim());
  check(/EN MAINTENANCE/.test(logText()), `${nom} la console le dit au démarrage`);
  const r = await tenter('Pote');
  check(r.kicked && /Le QG est en maintenance/.test(r.kicked), `${nom} joueur refusé au retour`, r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  const o = await tenter('Chef');
  check(!o.kicked, `${nom} l'op entre`, o.kicked || '');
  if (!o.kicked) await quit(o.bot);
  rcon('maintenance off');
}

S.C5 = () => cheminArret('C5', 'leqg maintenance 30m redemarrer 20s mise à jour C5', 'Maintenance et redémarrage',
  /Le serveur s'arrête pour redémarrer/, /mise à jour C5/);
S.C6 = () => cheminArret('C6', 'leqg maintenance indeterminee arreter 15s C6', 'Maintenance et arrêt',
  /Le serveur s'arrête\. S'il ne repart pas/, /durée indéterminée/);

S.C7 = async () => {
  rcon('maintenance off', 'leqg redemarrer annuler', 'deop Pote');
  let pote = await join('Pote');
  const t0 = pote.inbox.length;
  const out = rcon('leqg redemarrer 15s mise à jour');
  check(/redémarrage du serveur dans 15 secondes/.test(out), 'C7 « leqg redemarrer 15s mise à jour » : fin par défaut (config.yml)', out.trim());
  await waitFor(() => pote.inbox.slice(t0).length > 0, 3000);
  check(pote.inbox.slice(t0).some((m) => /Redémarrage du serveur dans 15 secondes\. Raison : mise à jour/.test(m)),
    'C7 compatibilité : « mise à jour » reste la raison', pote.inbox.slice(t0).join(' | '));
  rcon('leqg redemarrer annuler');
  const out2 = rcon('leqg redemarrer 15s arreter fin de soirée');
  check(/arrêt du serveur dans 15 secondes/.test(out2), 'C7 « leqg redemarrer 15s arreter fin de soirée »', out2.trim());
  await waitFor(() => pote.__kick, 30000, 200);
  check(/s'arrête pour un moment/.test(pote.__kick || '') && /fin de soirée/.test(pote.__kick || ''), 'C7 au revoir « arrêt » (raison)', pote.__kick || '');
  const { mort, log } = await relancerCommeMinestrator();
  check(mort && /Le serveur s'arrête\. S'il ne repart pas/.test(log) && !/sera encore en maintenance/.test(log), 'C7 arrêt sans maintenance');
  check(!active(), 'C7 au retour : pas de maintenance', etat().trim());
  pote = await join('Pote');
  check(true, 'C7 le joueur entre');
  await quit(pote);
};

S.C8 = async () => {
  rcon('maintenance off', 'leqg redemarrer annuler');
  rcon('leqg maintenance 20s rester courte');
  check(active(), 'C8 maintenance de 20 secondes');
  stopServer();
  await waitDead();
  await sleep(22000);
  start();
  await sleep(1500);
  check(/devait finir pendant que le serveur était arrêté/.test(logText()), 'C8 levée au démarrage (console)');
  check(!active(), 'C8 plus de maintenance', etat().trim());
  const r = await tenter('Pote');
  check(!r.kicked, 'C8 le joueur entre', r.kicked || '');
  if (!r.kicked) await quit(r.bot);
};

(async () => {
  const ordre = ['C1', 'C2', 'C3', 'C4', 'C5', 'C6', 'C7', 'C8'];
  const liste = WANT.length === 0 || WANT.includes('tout') ? ordre : WANT;
  for (const n of liste) {
    console.log(`── ${n} ──`);
    try { await S[n](); } catch (e) { check(false, `${n} plantage du banc`, e.stack); }
  }
  L.summary();
  process.exit(0);
})();
