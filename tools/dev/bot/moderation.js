// Banc de la modération et de la maintenance (2.4.1).
//   M1  maintenance : annonce, compte à rebours, le joueur part avec l'écran (raison, retour prévu), l'op reste
//   M2  pendant la maintenance : refusé à la connexion avec le bon texte ; autorisé (/maintenance autoriser) entre
//   M3  liste des serveurs : MOTD « En maintenance », texte rouge (version) ; normale après
//   M4  joueur aux mini-jeux : rendu en survie avant de partir (au retour, il est en survie, sans coffre en cours)
//   M5  persistance : la maintenance tient après un redémarrage ; fin automatique à l'heure prévue (30 s)
//   M6  /kick (console, en jeu par un op), /minecraft:kick : écran « expulsé » en français, par qui, raison
//   M7  ban temporaire : écran (raison, durée, temps restant), refusé à la connexion, puis expire pour de vrai
//   M8  ban définitif, /unban, /pardon ; ban d'un joueur hors ligne ; /minecraft:ban traduit
//   M9  /warn en ligne (titre, message) et hors ligne (montré à la connexion) ; /sanctions ; /warns retirer
//   M10 liste blanche : écran « pas sur la liste des invités » ; refus sur soi-même ; inactivité en français
//   M11 serveur plein : écran « Le QG est plein »
//   K1-K7 (« sceptique ») : op retiré / autorisation retirée pendant la maintenance, bans (jamais venu, majuscules,
//      sélecteurs, « 2 heures » en deux mots, ban qui expire pendant les essais), bloc de commande, raisons piégées
//      (balises, « § », 300 caractères), 200 avertissements, moderation.yml modifié / cassé, reload, état abîmé
// Usage : node moderation.js <port> <rcon> <dossier-serveur> <jar-LEQG> [M1 M2 … | tout | sceptique]
// Le serveur doit tourner (tools/dev/start-test-server.sh … --prod) ; LEQG_TEST_CACHE défini (redémarrages).
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const PORT = process.argv[2] || '25900';
const RCONP = process.argv[3] || '26000';
const DIR = process.argv[4];
const JAR = process.argv[5];
const WANT = process.argv.slice(6);
process.env.PORT = PORT;
process.env.RCON = RCONP;
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const mc = require('minecraft-protocol');
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const dim = (n) => { const m = rcon(`data get entity ${n} Dimension`).match(/"([a-z0-9_:]+)"/); return m ? m[1] : null; };
const logText = () => fs.readFileSync(path.join(DIR, 'logs', 'latest.log'), 'utf8');

/** Le texte d'un composant de chat (JSON, objet, NBT simplifié) : tous les « text » et « translate » mis bout à bout. */
function plat (r) {
  if (r == null) return '';
  if (typeof r === 'string') {
    try { return plat(JSON.parse(r)); } catch (e) { return r; }
  }
  if (Array.isArray(r)) return r.map(plat).join('');
  if (typeof r === 'object') {
    if (r.type && r.value !== undefined && !r.text) return plat(r.value); // NBT de prismarine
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

/** Connexion d'un bot : { bot, kicked } (kicked = texte de l'écran de déconnexion, null s'il est entré). */
function tenter (name, ms = 15000) {
  return new Promise((resolve) => {
    const bot = L.createBot(name);
    const t = setTimeout(() => resolve({ bot, kicked: null, timeout: true }), ms);
    bot.once('kicked', (r) => { clearTimeout(t); resolve({ bot, kicked: plat(r) }); });
    bot.once('end', (r) => { setTimeout(() => { clearTimeout(t); resolve({ bot, kicked: bot.__kick || `(fin : ${r})` }); }, 300); });
    bot.once('spawn', async () => { await sleep(1500); clearTimeout(t); resolve({ bot, kicked: null }); });
  });
}
/** Garde le texte du prochain écran de déconnexion d'un bot déjà connecté. */
function ecouterKick (bot) {
  bot.__kick = null;
  bot.once('kicked', (r) => { bot.__kick = plat(r); });
}
async function join (name) {
  const r = await tenter(name, 60000);
  if (r.kicked) throw new Error(`${name} refusé : ${r.kicked}`);
  ecouterKick(r.bot);
  return r.bot;
}
async function quit (bot) { try { bot.quit(); } catch (e) { /* déjà parti */ } await sleep(1200); }
const ping = () => mc.ping({ host: '127.0.0.1', port: parseInt(PORT), version: '1.20.4' });

function stopServer () { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }); }
async function waitDead () {
  const pid = fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim();
  const kids = spawnSync('pgrep', ['-P', pid], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  for (let i = 0; i < 300; i++) {
    if (![pid, ...kids].some((p) => spawnSync('kill', ['-0', p]).status === 0)) return true;
    await sleep(200);
  }
  return false;
}
function start () {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, JAR, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non redémarré'); }
}
async function restart () { stopServer(); await waitDead(); start(); await sleep(1500); }
function propriete (cle, valeur) {
  const f = path.join(DIR, 'server.properties');
  const s = fs.readFileSync(f, 'utf8').replace(new RegExp(`^${cle}=.*$`, 'm'), `${cle}=${valeur}`);
  fs.writeFileSync(f, s);
}

const S = {};

S.M1 = async () => {
  rcon('op Chef', 'deop Pote', 'maintenance off');
  const chef = await join('Chef');
  const pote = await join('Pote');
  const t0 = pote.inbox.length;
  const out = rcon('maintenance 2h test du banc');
  check(/Maintenance activée/.test(out), 'M1 « maintenance 2h test du banc » : confirmé à la console', out.trim());
  await waitFor(() => pote.inbox.slice(t0).some((m) => /passe en maintenance dans 10 secondes/.test(m)), 3000);
  check(pote.inbox.slice(t0).some((m) => /passe en maintenance dans 10 secondes/.test(m) && /raison : test du banc/.test(m)),
    'M1 annonce à tous : « passe en maintenance dans 10 secondes », avec la raison', pote.inbox.slice(t0).join(' | '));
  await sleep(5000);
  check(!pote.__kick, 'M1 au bout de 5 s, le joueur est encore là (compte à rebours)');
  await waitFor(() => pote.__kick, 9000, 200);
  const k = pote.__kick || '';
  check(/LEQG — le QG des potes/.test(k) && /Le QG est en maintenance/.test(k) && /Raison : test du banc/.test(k)
    && /Retour prévu (aujourd'hui|demain) à/.test(k) && /\(dans (2 heures|1 heure et 59 minutes)\)/.test(k)
    && /Merci de patienter/.test(k), 'M1 parti au bout de 10 s avec le bel écran (raison, retour prévu, date)', k);
  check(!chef.__kick && rcon('list').includes('Chef'), 'M1 l\'op reste connecté', rcon('list').trim());
  check(/MAINTENANCE ACTIVE|Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'M1 leqg diag : une ligne « Maintenance ACTIVE »');
  await quit(chef);
};

S.M2 = async () => {
  const r = await tenter('Pote');
  check(r.kicked && /Le QG est en maintenance/.test(r.kicked) && /Raison : test du banc/.test(r.kicked),
    'M2 refusé à la connexion avec l\'écran de maintenance', r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  const op = await tenter('Chef');
  check(!op.kicked, 'M2 un op entre pendant la maintenance', op.kicked || '');
  if (!op.kicked) {
    await sleep(1000);
    check(op.bot.inbox.some((m) => /Le serveur est en maintenance/.test(m) && /Tu peux entrer/.test(m)),
      'M2 l\'op est prévenu qu\'il entre pendant la maintenance', op.bot.inbox.join(' | '));
    await quit(op.bot);
  }
  check(/pourra entrer/.test(rcon('maintenance autoriser Pote')), 'M2 « maintenance autoriser Pote »');
  const a = await tenter('Pote');
  check(!a.kicked, 'M2 un joueur autorisé entre', a.kicked || '');
  if (!a.kicked) await quit(a.bot);
  check(/n'est plus autorisé/.test(rcon('maintenance retirer Pote')), 'M2 « maintenance retirer Pote »');
  const b = await tenter('Pote');
  check(!!b.kicked, 'M2 retiré : de nouveau refusé', b.kicked || 'entré !');
  if (!b.kicked) await quit(b.bot);
};

S.M3 = async () => {
  if (!/Maintenance active|maintenance active/i.test(rcon('maintenance'))) rcon('maintenance 2h test du banc');
  const p = await ping();
  const motd = plat(p.description);
  check(/En maintenance/.test(motd) && /retour dans/.test(motd) && /v2\.\d+\.\d+/.test(motd),
    'M3 liste des serveurs : « En maintenance », « retour dans … » et la version de LEQG', motd);
  check(p.version && /Maintenance/.test(p.version.name) && p.version.protocol === -1,
    'M3 texte rouge « ⚒ Maintenance » à la place du nombre de joueurs (protocole -1)', JSON.stringify(p.version));
  rcon('maintenance off');
  const q = await ping();
  check(!/maintenance/i.test(plat(q.description)) && q.version.protocol !== -1, 'M3 après « maintenance off » : liste normale',
    plat(q.description) + ' ' + JSON.stringify(q.version));
};

S.M4 = async () => {
  rcon('maintenance off', 'deop Joueur');
  const b = await join('Joueur');
  // d'abord y aller (le chunk doit être chargé pour poser la dalle), puis la dalle de pierre sous ses pieds
  rcon('gamemode survival Joueur', 'execute in minecraft:overworld run tp Joueur 301.5 125 301.5');
  await sleep(2500);
  rcon('execute in minecraft:overworld run fill 300 119 300 310 119 310 minecraft:stone',
    'execute in minecraft:overworld run fill 300 120 300 310 124 310 minecraft:air');
  await sleep(1500);
  let ok = false;
  for (let essai = 0; essai < 3 && !ok; essai++) { // (un tout premier arrivant reçoit d'abord l'accueil : on réessaie)
    rcon('execute in minecraft:overworld run tp Joueur 301.5 120 301.5');
    await sleep(1500);
    b.chat('/minijeux');
    ok = await waitFor(() => dim('Joueur') === 'leqg:minijeux', 12000, 250);
  }
  check(ok, 'M4 le joueur est aux mini-jeux', dim('Joueur') + ' ' + b.inbox.slice(-4).join(' | '));
  const avant = logText().length;
  rcon('maintenance 10m mini-jeux');
  await waitFor(() => b.__kick, 15000, 200);
  const log = logText().slice(avant);
  check(/1 joueur ramené des mini-jeux en survie avant la maintenance/.test(log), 'M4 ramené en survie avant de partir',
    log.split('\n').filter((l) => /ramen|Retour|maintenance/i.test(l)).join(' / '));
  check(/maintenance/.test(b.__kick || ''), 'M4 puis parti avec l\'écran de maintenance', b.__kick || '');
  rcon('maintenance off');
  await sleep(1000);
  const c = await join('Joueur');
  await sleep(1500);
  check(dim('Joueur') === 'minecraft:overworld', 'M4 à la reconnexion : en survie', dim('Joueur'));
  const coffres = path.join(DIR, 'plugins/LEQG/minijeux/coffres');
  const enCours = fs.existsSync(coffres) ? fs.readdirSync(coffres).filter((f) => f.endsWith('.json')) : [];
  check(enCours.length === 0, 'M4 aucun coffre de survie en cours', enCours.join(','));
  await quit(c);
};

S.M5 = async () => {
  rcon('maintenance indeterminee persistance');
  await restart();
  const d = rcon('leqg diag serveur');
  check(/Maintenance ACTIVE/.test(d) && /persistance/.test(d), 'M5 après un redémarrage : maintenance toujours active', d);
  check(/EN MAINTENANCE/.test(logText()), 'M5 la console le dit au démarrage');
  const r = await tenter('Pote');
  check(r.kicked && /indéterminée/.test(r.kicked), 'M5 refusé après le redémarrage (durée indéterminée)', r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  rcon('maintenance 30s fin auto');
  const avant = logText().length;
  const r2 = await tenter('Pote');
  check(r2.kicked && /\(dans \d+ secondes\)/.test(r2.kicked), 'M5 « 30s » : retour prévu dans quelques secondes', r2.kicked || '');
  if (!r2.kicked) await quit(r2.bot);
  await waitFor(() => /Fin prévue de la maintenance atteinte/.test(logText().slice(avant)), 40000, 500);
  check(/Fin prévue de la maintenance atteinte/.test(logText().slice(avant)), 'M5 fin automatique à l\'heure prévue (console)');
  const r3 = await tenter('Pote');
  check(!r3.kicked, 'M5 après la fin automatique : on entre', r3.kicked || '');
  const p = await ping();
  check(!/maintenance/i.test(plat(p.description)), 'M5 et la liste des serveurs est redevenue normale', plat(p.description));
  if (!r3.kicked) await quit(r3.bot);
};

S.M6 = async () => {
  rcon('maintenance off', 'op Chef', 'deop Pote');
  let pote = await join('Pote');
  const out = rcon('kick Pote spam dans le chat');
  await waitFor(() => pote.__kick, 3000);
  check(/Tu as été expulsé du QG/.test(pote.__kick || '') && /Par : l'admin/.test(pote.__kick || '')
    && /Raison : spam dans le chat/.test(pote.__kick || ''), 'M6 « kick » dans la console : notre écran (par l\'admin, raison)', `${out.trim()} || ${pote.__kick}`);
  check(/\[Modération\] la console a expulsé Pote/.test(logText()), 'M6 la console passe par notre /kick (journal)');
  const chef = await join('Chef');
  pote = await join('Pote');
  const t = chef.inbox.length;
  chef.chat('/kick Pote arrête');
  await waitFor(() => pote.__kick, 3000);
  check(/Par : Chef/.test(pote.__kick || '') && /Raison : arrête/.test(pote.__kick || ''), 'M6 /kick en jeu par un op : « Par : Chef »', pote.__kick || '');
  check(chef.inbox.slice(t).some((m) => /Pote a été expulsé du QG/.test(m)) && !chef.inbox.slice(t).some((m) => /expulsé du QG.*arrête/.test(m)),
    'M6 annonce publique sans la raison', chef.inbox.slice(t).join(' | '));
  chef.chat('/kick Chef test');
  await sleep(800);
  check(chef.inbox.some((m) => /toi-même/.test(m)) && !chef.__kick, 'M6 pas de sanction sur soi-même');
  pote = await join('Pote');
  rcon('minecraft:kick Pote');
  await waitFor(() => pote.__kick, 3000);
  check(/Tu as été expulsé du QG/.test(pote.__kick || '') && !/Kicked/.test(pote.__kick || ''),
    'M6 /minecraft:kick : écran traduit (plus de « Kicked by an operator »)', pote.__kick || '');
  pote = await join('Pote');
  rcon('minecraft:kick Pote tu triches');
  await waitFor(() => pote.__kick, 3000);
  check(/Raison : tu triches/.test(pote.__kick || ''), 'M6 /minecraft:kick avec raison : la raison est gardée', pote.__kick || '');
  await quit(chef);
};

S.M7 = async () => {
  rcon('unban Pote', 'setidletimeout 0');
  const pote = await join('Pote');
  const out = rcon('ban Pote 1m triche');
  await waitFor(() => pote.__kick, 3000);
  const k = pote.__kick || '';
  check(/Tu es banni du QG/.test(k) && /Raison : triche/.test(k) && /Durée du ban : 1 minute/.test(k) && /Il te reste/.test(k),
    'M7 « ban Pote 1m triche » : écran du ban (raison, durée, temps restant)', `${out.trim()} || ${k}`);
  const r = await tenter('Pote');
  check(r.kicked && /Il te reste (1 minute|\d+ secondes)/.test(r.kicked) && /Fin du ban : (aujourd'hui|demain) à/.test(r.kicked),
    'M7 refusé à la connexion : temps restant et date de fin', r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  check(/"expires": "(?!forever)/.test(fs.readFileSync(path.join(DIR, 'banned-players.json'), 'utf8')),
    'M7 dans banned-players.json de Minecraft, avec une date de fin');
  console.log('   (attente de la fin du ban, 60 s…)');
  await sleep(62000);
  const r2 = await tenter('Pote');
  check(!r2.kicked, 'M7 le ban temporaire expire pour de vrai', r2.kicked || '');
  if (!r2.kicked) await quit(r2.bot);
};

S.M8 = async () => {
  const pote = await join('Pote');
  rcon('ban Pote grief');
  await waitFor(() => pote.__kick, 3000);
  check(/banni du QG/.test(pote.__kick || '') && /Durée du ban : définitif/.test(pote.__kick || '') && /Raison : grief/.test(pote.__kick || ''), 'M8 ban définitif', pote.__kick || '');
  const r = await tenter('Pote');
  check(r.kicked && /Durée du ban : définitif/.test(r.kicked), 'M8 refusé à la connexion (définitif)', r.kicked || '');
  check(/est levé/.test(rcon('pardon Pote')), 'M8 « pardon » (comme dans Minecraft) passe par notre /unban');
  const r2 = await tenter('Pote');
  check(!r2.kicked, 'M8 débanni : il entre', r2.kicked || '');
  if (!r2.kicked) await quit(r2.bot);
  // hors ligne
  const out = rcon('ban Pote 2h hors ligne');
  check(/est banni pour 2 heures/.test(out) && /Hors ligne/.test(out), 'M8 ban d\'un joueur hors ligne', out.trim());
  const r3 = await tenter('Pote');
  check(r3.kicked && /Il te reste (2 heures|1 heure et 59 minutes)/.test(r3.kicked), 'M8 il voit l\'écran en essayant d\'entrer', r3.kicked || '');
  check(/est levé/.test(rcon('unban Pote')), 'M8 « unban »');
  check(/n'est pas banni/.test(rcon('unban Pote')), 'M8 « unban » d\'un joueur pas banni');
  // /minecraft:ban : écran traduit
  const p2 = await join('Pote');
  rcon('minecraft:ban Pote');
  await waitFor(() => p2.__kick, 3000);
  check(/Durée du ban : définitif/.test(p2.__kick || '') && !/Banned by an operator/.test(p2.__kick || ''),
    'M8 /minecraft:ban : écran traduit', p2.__kick || '');
  const r4 = await tenter('Pote');
  check(r4.kicked && /Durée du ban : définitif/.test(r4.kicked) && /Par : l'admin/.test(r4.kicked), 'M8 refus traduit à la connexion', r4.kicked || '');
  rcon('unban Pote');
};

S.M9 = async () => {
  rcon('warns retirer Pote tout');
  const pote = await join('Pote');
  let titre = '';
  let sousTitre = '';
  pote._client.on('set_title_text', (d) => { titre += plat(d.text); });
  pote._client.on('set_title_subtitle', (d) => { sousTitre += plat(d.text); });
  const t = pote.inbox.length;
  const out = rcon('warn Pote spam');
  await sleep(1500);
  check(/est averti/.test(out) && /1 avertissement en tout/.test(out), 'M9 « warn Pote spam »', out.trim());
  check(/Attention/.test(titre) && /spam/.test(sousTitre), 'M9 titre « Attention ! » et la raison en sous-titre', titre + ' / ' + sousTitre);
  check(pote.inbox.slice(t).some((m) => /Raison : spam/.test(m)) && pote.inbox.slice(t).some((m) => /avertissement n° 1/.test(m)),
    'M9 message dans son chat (raison, numéro)', pote.inbox.slice(t).join(' | '));
  await quit(pote);
  const o = rcon('warn Pote insultes');
  check(/hors ligne/.test(o) && /2 avertissements/.test(o), 'M9 averti hors ligne', o.trim());
  const p2 = await join('Pote');
  await sleep(4500);
  check(p2.inbox.some((m) => /Raison : insultes/.test(m)) && p2.inbox.some((m) => /avertissement n° 2/.test(m)),
    'M9 montré à sa connexion suivante', p2.inbox.join(' | '));
  const s = rcon('sanctions Pote');
  check(/Avertissement par la console : spam/.test(s) && /Avertissement par la console : insultes/.test(s) && /Expulsion/.test(s)
    && /Ban \(1 minute\)/.test(s) && /Ban levé/.test(s), 'M9 /sanctions : avertissements, expulsions, bans', s);
  const w = rcon('warns retirer Pote');
  check(/1 avertissement retiré/.test(w) && /Il en reste 1/.test(w), 'M9 /warns retirer', w.trim());
  check(/\[retiré\]/.test(rcon('sanctions Pote')), 'M9 gardé dans l\'historique, marqué [retiré]');
  await quit(p2);
};

S.M10 = async () => {
  rcon('whitelist on', 'whitelist remove Inconnu');
  const r = await tenter('Inconnu');
  check(r.kicked && /pas sur la liste des invités/.test(r.kicked) && /ton pseudo : Inconnu/i.test(r.kicked)
    && !/whitelisted/.test(r.kicked), 'M10 liste blanche : écran « pas sur la liste des invités »', r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  rcon('whitelist off');
  // inactivité
  rcon('setidletimeout 1');
  const b = await join('Dormeur');
  console.log('   (attente de l\'inactivité, 60 s…)');
  await waitFor(() => b.__kick, 80000, 500);
  check(/Déconnecté pour inactivité/.test(b.__kick || ''), 'M10 inactivité : écran en français', b.__kick || '(pas parti)');
  rcon('setidletimeout 0');
};

S.M11 = async () => {
  propriete('max-players', '1');
  await restart();
  const a = await join('Premier');
  const r = await tenter('Second');
  check(r.kicked && /Le QG est plein/.test(r.kicked) && /1 joueur en ligne/.test(r.kicked), 'M11 serveur plein : « Le QG est plein »', r.kicked || 'entré !');
  if (!r.kicked) await quit(r.bot);
  await quit(a);
  propriete('max-players', '20');
  await restart();
};

// ═══════════════════════════════════════════════════════════════════════
// K1-K7 : contre-vérification (« sceptique ») de la 2.4.1
const enLigneK = (n) => new RegExp(`\\b${n}\\b`).test(rcon('list'));
/** Comme ecouterKick, en gardant aussi le JSON brut de l'écran (pour vérifier qu'aucun clic ni code n'y passe). */
function ecouterKickBrut (bot) {
  bot.__kick = null; bot.__brut = null;
  bot.once('kicked', (r) => { bot.__kick = plat(r); bot.__brut = typeof r === 'string' ? r : JSON.stringify(r); });
}

S.K1 = async () => {
  // un op qui perd son op pendant la maintenance, un autorisé retiré pendant qu'il joue : ils partent (ronde)
  rcon('maintenance off', 'op Chef', 'maintenance retirer Pote');
  const chef = await join('Chef');
  rcon('maintenance 30m ronde');
  await sleep(11500); // après le compte à rebours de 10 s : la ronde seule fait partir
  check(enLigneK('Chef'), 'K1 l\'op reste pendant la maintenance');
  ecouterKick(chef);
  rcon('deop Chef');
  await waitFor(() => chef.__kick, 5000, 200);
  check(/maintenance/i.test(chef.__kick || ''), 'K1 op retiré pendant la maintenance : il part avec l\'écran de maintenance', chef.__kick || '(resté)');
  rcon('maintenance autoriser Pote');
  const pote = await join('Pote');
  await sleep(2000);
  check(enLigneK('Pote'), 'K1 un autorisé entre et reste');
  ecouterKick(pote);
  rcon('maintenance retirer Pote');
  await waitFor(() => pote.__kick, 5000, 200);
  check(/maintenance/i.test(pote.__kick || ''), 'K1 autorisation retirée : il part', pote.__kick || '(resté)');
  rcon('maintenance off', 'op Chef');
};

S.K2 = async () => {
  // bans : pseudo jamais venu, majuscules différentes, sélecteurs, durée en deux mots, ban qui expire pendant les essais
  rcon('maintenance off', 'unban Pote');
  const pote = await join('Pote'); await quit(pote);
  const f = rcon('ban Fantome123 1h');
  check(/Joueur inconnu/.test(f) && !/est banni/.test(f), 'K2 pseudo jamais venu : refusé proprement', f.trim());
  const m = rcon('ban pOTE 1h casse');
  check(/Pote/.test(m) && /est banni pour 1 heure/.test(m), 'K2 majuscules différentes : le bon joueur est banni', m.trim());
  check(/est levé/.test(rcon('unban POTE')), 'K2 unban en majuscules');
  for (const c of ['ban @a 1h', 'kick @p', 'warn @a spam', 'ban @s']) {
    const o = rcon(c);
    check(/sélecteurs/.test(o) && !/est banni|est expulsé|est averti/.test(o), `K2 « ${c} » : refusé (sélecteur)`, o.trim());
  }
  const d = rcon('ban Pote 2 heures triche au parkour');
  check(/est banni pour 2 heures/.test(d) && /raison : triche au parkour/.test(d), 'K2 « ban Pote 2 heures triche… » : 2 heures, raison « triche au parkour »', d.trim());
  rcon('unban Pote');
  rcon('ban Pote 6s expire');
  const vus = [];
  let entre = false;
  for (let i = 0; i < 12 && !entre; i++) {
    const r = await tenter('Pote', 8000);
    if (r.kicked) vus.push(r.kicked); else { entre = true; await quit(r.bot); }
    await sleep(700);
  }
  check(entre, 'K2 le ban de 6 s expire : il finit par entrer');
  check(vus.every((k) => /Tu es banni du QG/.test(k) && !/Connexion refusée|You are banned/.test(k)),
    'K2 pendant les essais : toujours le bel écran du ban (jamais un écran générique)', vus.join(' || ').slice(0, 600));
};

S.K3 = async () => {
  // bloc de commande : il peut expulser un pote, jamais un admin
  const props = path.join(DIR, 'server.properties');
  if (!/^enable-command-block=true/m.test(fs.readFileSync(props, 'utf8'))) {
    fs.appendFileSync(props, '\nenable-command-block=true\n');
    await restart();
  }
  rcon('op Chef', 'maintenance off');
  const chef = await join('Chef'); const pote = await join('Pote');
  ecouterKick(chef); ecouterKick(pote);
  const bloc = (cmd) => {
    rcon('execute in minecraft:overworld run forceload add 0 0',
      'execute in minecraft:overworld run setblock 0 200 0 minecraft:air',
      'execute in minecraft:overworld run setblock 0 201 0 minecraft:air',
      `execute in minecraft:overworld run setblock 0 200 0 minecraft:command_block{Command:"${cmd}"}`,
      'execute in minecraft:overworld run setblock 0 201 0 minecraft:redstone_block');
  };
  bloc('ban Chef 1h piege');
  await sleep(2000);
  check(!chef.__kick && enLigneK('Chef') && !/Chef/.test(rcon('banlist players')), 'K3 un bloc de commande ne peut pas bannir un admin', chef.__kick || rcon('banlist players').trim());
  bloc('kick Pote bloc');
  await waitFor(() => pote.__kick, 4000, 200);
  check(/expulsé du QG/.test(pote.__kick || '') && /Raison : bloc/.test(pote.__kick || ''), 'K3 un bloc de commande peut expulser un pote', pote.__kick || '(resté)');
  check(/un bloc de commande a expulsé Pote/.test(logText()), 'K3 journal : « un bloc de commande a expulsé Pote »');
  rcon('execute in minecraft:overworld run setblock 0 201 0 minecraft:air', 'execute in minecraft:overworld run setblock 0 200 0 minecraft:air');
  // /execute as Chef run … par la console : la console reste l'admin
  await quit(chef);
};

S.K4 = async () => {
  // raisons piégées : balises MiniMessage, codes « § », très longues
  rcon('maintenance off');
  let pote = await join('Pote');
  ecouterKickBrut(pote);
  rcon("kick Pote <click:run_command:'/op Pote'><red>CLIQUE</red> §kOBF§r <b>gras</b>");
  await waitFor(() => pote.__kick, 4000, 200);
  const k = pote.__kick || ''; const b = pote.__brut || '';
  check(/<click:run_command:'\/op Pote'><red>CLIQUE<\/red>/.test(k) && /<b>gras<\/b>/.test(k), 'K4 balises montrées telles quelles (texte)', k.slice(0, 300));
  check(!/clickEvent|click_event|run_command"/.test(b) && !/§/.test(b), 'K4 aucun clic ni code « § » dans l\'écran envoyé', b.slice(0, 300));
  pote = await join('Pote');
  ecouterKick(pote);
  const longue = 'x'.repeat(300);
  rcon(`kick Pote ${longue}`);
  await waitFor(() => pote.__kick, 4000, 200);
  const n = ((pote.__kick || '').match(/x{10,}/) || [''])[0].length;
  check(n === 200, 'K4 raison très longue : coupée à 200 caractères', String(n));
  const mt = rcon("maintenance 5m <click:run_command:'/op Pote'>travaux§c").split('\n').filter((l) => !l.startsWith('>')).join('\n');
  check(/<click:run_command/.test(mt) && !/§/.test(mt), 'K4 raison de maintenance piégée : texte, sans « § »', mt.trim());
  const r = await tenter('Pote');
  check(r.kicked && /Raison : <click:run_command:'\/op Pote'>travaux/.test(r.kicked), 'K4 écran de maintenance : raison en texte', (r.kicked || '').slice(0, 300));
  rcon('maintenance off');
};

S.K5 = async () => {
  // 200 avertissements d'affilée : le serveur tient, le journal reste lisible, on peut tout retirer
  rcon('maintenance off', 'warns retirer Pote tout');
  const pote = await join('Pote');
  const cmds = []; for (let i = 0; i < 200; i++) cmds.push(`warn Pote spam ${i}`);
  const t0 = Date.now();
  rcon(...cmds);
  const ms = Date.now() - t0;
  check(ms < 30000, 'K5 200 avertissements en moins de 30 s', `${ms} ms`);
  check(enLigneK('Pote'), 'K5 le joueur averti est toujours là (seuils désactivés par défaut)');
  const w = rcon('warns Pote');
  check(/Avertissements de Pote : 200/.test(w), 'K5 /warns : 200', w.split('\n').slice(0, 2).join(' / '));
  const tps = rcon('tps');
  check(/TPS/.test(tps), 'K5 le serveur répond', tps.trim().slice(0, 120));
  const yml = fs.readFileSync(path.join(DIR, 'plugins/LEQG/sanctions.yml'), 'utf8');
  check((yml.match(/type: avertissement/g) || []).length >= 200, 'K5 sanctions.yml contient les 200');
  check(/200 avertissements retirés/.test(rcon('warns retirer Pote tout')), 'K5 /warns retirer Pote tout');
  await quit(pote);
};

S.K6 = async () => {
  // moderation.yml modifié par l'admin : leqg reload l'applique, un redémarrage ne le remplace jamais
  const f = path.join(DIR, 'plugins/LEQG/moderation.yml');
  const avant = fs.readFileSync(f, 'utf8');
  fs.writeFileSync(f, avant.replace('✖ Tu as été expulsé du QG', '✖ Dehors, mon pote !'));
  const rl = rcon('leqg reload');
  check(!/erreur|error/i.test(rl), 'K6 leqg reload', rl.trim().slice(0, 200));
  let pote = await join('Pote');
  rcon('kick Pote test');
  await waitFor(() => pote.__kick, 4000, 200);
  check(/Dehors, mon pote/.test(pote.__kick || ''), 'K6 après leqg reload : le texte modifié est utilisé', pote.__kick || '');
  await restart();
  const apres = fs.readFileSync(f, 'utf8');
  check(/Dehors, mon pote/.test(apres), 'K6 après un redémarrage : moderation.yml modifié n\'est pas remplacé');
  // YAML cassé : avertissement, textes par défaut, pas de plantage
  fs.writeFileSync(f, apres + '\n  : : [cassé\n');
  const rl2 = rcon('leqg reload');
  pote = await join('Pote');
  rcon('kick Pote yaml');
  await waitFor(() => pote.__kick, 4000, 200);
  check(/expulsé|Dehors/.test(pote.__kick || ''), 'K6 moderation.yml cassé : l\'expulsion marche quand même', (pote.__kick || '') + ' / ' + rl2.trim().slice(0, 200));
  fs.writeFileSync(f, avant);
  rcon('leqg reload');
};

S.K7 = async () => {
  // reload pendant la maintenance : elle reste ; une seule annonce, pas d'écouteurs en double
  rcon('maintenance 10m reload');
  rcon('leqg reload');
  check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'K7 après leqg reload : toujours en maintenance');
  const r = await tenter('Pote');
  check(r.kicked && /maintenance/i.test(r.kicked), 'K7 refusé après le reload', r.kicked || 'entré !');
  // etat-maintenance.yml abîmé : par prudence, la maintenance reste active
  rcon('maintenance off');
  await restart();
  fs.writeFileSync(path.join(DIR, 'plugins/LEQG/etat-maintenance.yml'), 'active: [cassé\n');
  await restart();
  check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), 'K7 etat-maintenance.yml abîmé : maintenance active par prudence');
  check(/illisible/.test(logText()), 'K7 la console le dit');
  rcon('maintenance off');
  const r2 = await tenter('Pote');
  check(!r2.kicked, 'K7 « maintenance off » : on entre', r2.kicked || '');
  if (!r2.kicked) await quit(r2.bot);
};

(async () => {
  const ordre = ['M1', 'M2', 'M3', 'M4', 'M5', 'M6', 'M7', 'M8', 'M9', 'M10', 'M11'];
  const sceptique = ['K1', 'K2', 'K3', 'K4', 'K5', 'K6', 'K7'];
  const liste = WANT.length === 0 || WANT.includes('tout') ? ordre : WANT.includes('sceptique') ? sceptique : WANT;
  for (const k of liste) {
    console.log(`\n── ${k} ──`);
    try { await S[k](); } catch (e) { check(false, `${k} a planté`, e.stack); }
  }
  rcon('maintenance off');
  process.exit(L.summary() ? 1 : 0);
})();
