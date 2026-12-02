#!/usr/bin/env node
// Contre-vérification sceptique de la L2 (2.5.1) : ce que faux-bot.js D7-D9 ne couvre pas, contre un vrai serveur
// préparé par serveur-actif.sh (module Discord ACTIF, ViaVersion pour les bots).
//   LEQG_TEST_CACHE=<cache> PORT=26471 RCON=26472 API=26473 \
//     node tools/dev/discord/sceptique-l2.js <dossier-serveur> <LEQG.jar> [X1,X2,X3,X4]
// X1 vraie partie de Loup-Garou : stats d'un participant refusées à tous sauf à lui, d'un non-participant données,
//    stats-tous sans plantage, plus de refus après la partie ; rien de la partie dans les événements.
// X2 fichier des liens abîmé (puis sa copie .bak aussi) : relu depuis .bak, avertissement, serveur et API vivants.
// X3 kill -9 juste après des liaisons : liens.yml lisible, liaisons gardées (ou au pire la dernière perdue, dit).
// X4 50 joueurs factices hors ligne + joueurs en ligne : stats-tous et stats en rafale sans ralentir le jeu.
'use strict';
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const [DIR, JAR, QUOI = 'X1,X2,X3,X4'] = process.argv.slice(2);
const OUTILS = path.resolve(__dirname, '..');
const L = require(path.join(OUTILS, 'bot/bot-lib'));
const G = require(path.join(OUTILS, 'bot/lg-lib'));
const c = require('./client.js');
const PORT = Number(process.env.PORT || 26471);
const RCON = Number(process.env.RCON || 26472);
const API = Number(process.env.API || 26473);
const SECRET = path.join(DIR, 'plugins/LEQG/discord/secret.txt');
const LIENS = path.join(DIR, 'plugins/LEQG/discord/liens.yml');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let ok = 0, ko = 0; const rates = [];
function verifier(nom, cond, detail = '') {
  if (cond) { ok++; console.log(`  ✔ ${nom}${detail ? ' — ' + detail : ''}`); } else { ko++; rates.push(nom); console.log(`  ✘ ${nom}${detail ? ' — ' + detail : ''}`); }
  return cond;
}
const rcon = (cmd) => execFileSync('python3', [path.join(OUTILS, 'rcon.py'), '--port', String(RCON), '--password', 'test', cmd], { encoding: 'utf8', timeout: 30000 });
const api = (op, args = {}, par) => c.appeler({ port: API, cles: c.cles(fs.readFileSync(SECRET, 'utf8')), op, args, par });
const ADMIN = { discord: '100000000000000900', nom: 'admin_test', admin: true };
const demarrer = () => {
  const out = execFileSync(path.join(OUTILS, 'start-test-server.sh'), [DIR, String(PORT), String(RCON), JAR, '--prod'], { encoding: 'utf8', timeout: 400000, env: process.env });
  if (!out.includes('READY')) throw new Error('le serveur ne démarre pas :\n' + out);
};
const arreter = () => execFileSync(path.join(OUTILS, 'stop-test-server.sh'), [DIR, String(RCON)], { encoding: 'utf8', timeout: 120000 });
function tuer() {
  const p = Number(fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim());
  let enfants = [];
  try { enfants = execFileSync('pgrep', ['-P', String(p)], { encoding: 'utf8' }).trim().split(/\s+/).filter(Boolean); } catch { }
  for (const k of enfants) { try { process.kill(Number(k), 'SIGKILL'); } catch { } }
  try { process.kill(p, 'SIGKILL'); } catch { }
}
const tps = async () => (await api('etat')).reponse?.tps;

// ── X1 : vraie partie de Loup-Garou ──
async function X1() {
  console.log('X1 : stats pendant une vraie partie de Loup-Garou');
  const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan'];
  const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40] };
  rcon('gamerule advance_time false'); rcon('time set 1000'); rcon('difficulty peaceful');
  for (const n of NOMS) await G.connecter(n);
  const temoin = await G.connecter('Temoin');
  await G.preparerLieux(NOMS, DEC);
  const ids = {};
  NOMS.forEach((n, i) => { ids[n] = `10000000000000071${i}`; });
  for (const n of NOMS) await api('admin-lier', { discord: ids[n], nom: n.toLowerCase(), joueur: n }, ADMIN);
  await api('admin-lier', { discord: '100000000000000719', nom: 'temoin', joueur: 'Temoin' }, ADMIN);
  const avant = (await api('evenements', { depuis: 0 })).reponse.dernier;
  const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'voyante', 'villageois', 'villageois']);
  verifier('la partie est lancée (cartes reçues)', Object.values(roles).filter(Boolean).length === 4, JSON.stringify(roles));
  await sleep(2500); // l'état publié chaque seconde
  const parAutre = await api('stats', { pseudo: 'LgBea' }, { discord: ids.LgAlex, nom: 'lgalex' });
  verifier('stats d\'un participant demandées par un autre participant : refusées', parAutre.reponse?.erreur === 'loupgarou', JSON.stringify(parAutre.reponse).slice(0, 120));
  const parTemoin = await api('stats', { discord: ids.LgCam }, { discord: '100000000000000719', nom: 'temoin' });
  verifier('… par un joueur hors partie (lié) : refusées', parTemoin.reponse?.erreur === 'loupgarou');
  const sansPar = await api('stats', { pseudo: 'LgDan' });
  verifier('… sans « par » (admin, bot) : refusées', sansPar.reponse?.erreur === 'loupgarou');
  const parUuid = await api('stats', { uuid: (await api('liens')).reponse.liens.find((l) => l.pseudo === 'LgDan').uuid }, ADMIN);
  verifier('… par uuid (bouton de carte), même par un admin : refusées', parUuid.reponse?.erreur === 'loupgarou');
  const soi = await api('stats', { discord: ids.LgBea }, { discord: ids.LgBea, nom: 'lgbea' });
  verifier('ses propres stats : données', soi.reponse && !soi.reponse.erreur && soi.reponse.pseudo === 'LgBea');
  verifier('ses propres stats : rien du loup-garou en direct (pas de lg.*)', !Object.keys(soi.reponse?.leqg ?? {}).some((k) => k.startsWith('lg.')));
  const t = await api('stats', { pseudo: 'Temoin' }, { discord: ids.LgAlex, nom: 'lgalex' });
  verifier('stats d\'un joueur hors partie : données', t.reponse && !t.reponse.erreur);
  const tous = await api('stats-tous', {});
  verifier('stats-tous pendant la partie : répond', Array.isArray(tous.reponse?.joueurs));
  verifier('stats-tous : aucun compteur lg.* pendant la partie', !JSON.stringify(tous.reponse).includes('"lg.'));
  const evs = (await api('evenements', { depuis: avant })).reponse.evenements;
  verifier('aucun événement de la partie ni commande dans le journal', evs.every((e) => !/lg|loup|commande/i.test(e.type)), evs.map((e) => e.type).join(','));
  rcon('leqg lg arreter');
  await sleep(3000);
  const apres = await api('stats', { pseudo: 'LgBea' }, { discord: ids.LgAlex, nom: 'lgalex' });
  verifier('après la partie : de nouveau données', apres.reponse && !apres.reponse.erreur);
  verifier('partie arrêtée par un admin : pas comptée (lg.parties absent)', !('lg.parties' in (apres.reponse?.leqg ?? {})));
  for (const n of [...NOMS]) { try { G.bots[n].quit(); } catch { } }
  try { temoin.quit(); } catch { }
  await sleep(2000);
}

// ── X2 : fichier des liens abîmé ──
async function X2() {
  console.log('X2 : liens.yml abîmé');
  await api('admin-lier', { discord: '100000000000000801', nom: 'a', joueur: 'Temoin' }, ADMIN).catch(() => null);
  const n0 = (await api('liens')).reponse.liens.length;
  await sleep(1500);
  arreter();
  const sain = fs.readFileSync(LIENS, 'utf8');
  fs.writeFileSync(LIENS + '.bak', sain);
  fs.writeFileSync(LIENS, 'liens:\n  - [ceci n\'est : pas du yaml\n\t\0');
  demarrer();
  let r = await api('liens');
  verifier('fichier illisible : liens relus depuis .bak', r.reponse?.liens?.length === n0, `${r.reponse?.liens?.length} / ${n0}`);
  verifier('le fichier illisible est mis de côté', fs.readdirSync(path.dirname(LIENS)).some((f) => f.startsWith('liens-illisible-')));
  const diag = rcon('leqg discord diag');
  verifier('leqg discord diag le signale', /illisible/.test(diag));
  verifier('liens.yml réécrit lisible', /liens:/.test(fs.readFileSync(LIENS, 'utf8')) && !fs.readFileSync(LIENS, 'utf8').includes('pas du yaml'));
  arreter();
  fs.writeFileSync(LIENS, '\0\0\0: : :');
  fs.writeFileSync(LIENS + '.bak', '\0: [');
  demarrer();
  r = await api('liens');
  verifier('fichier et .bak illisibles : le serveur démarre, l\'API répond (aucun lien)', Array.isArray(r.reponse?.liens) && r.reponse.liens.length === 0);
  const etat = await api('etat');
  verifier('le module tourne (etat)', etat.reponse?.version === '2.5.1');
  const re = await api('admin-lier', { discord: '100000000000000802', nom: 'b', joueur: 'Temoin' }, ADMIN);
  verifier('on peut relier ensuite', re.reponse?.ok === true, JSON.stringify(re.reponse).slice(0, 120));
  // on remet les liens d'avant pour la suite
  arreter();
  fs.writeFileSync(LIENS, sain);
  demarrer();
}

// ── X3 : kill -9 juste après des liaisons ──
async function X3() {
  console.log('X3 : kill -9 juste après des liaisons');
  const ids = [];
  const avant = (await api('liens')).reponse.liens.length;
  for (const p of ['LgAlex', 'LgBea', 'LgCam', 'LgDan']) {
    await api('admin-delier', { joueur: p }, ADMIN);
  }
  for (const [i, p] of ['LgAlex', 'LgBea', 'LgCam', 'LgDan'].entries()) {
    const id = `10000000000000090${i}`;
    ids.push(id);
    const r = await api('admin-lier', { discord: id, nom: 'k' + i, joueur: p }, ADMIN);
    if (!r.reponse?.ok) console.log('   ', JSON.stringify(r.reponse));
  }
  tuer(); // tout de suite après la dernière réponse
  await sleep(2000);
  const tmp = fs.existsSync(LIENS + '.tmp');
  demarrer();
  const l = (await api('liens')).reponse?.liens ?? [];
  const gardes = ids.filter((id) => l.some((x) => x.discord === id)).length;
  verifier('liens.yml lisible après kill -9', !/illisible/.test(rcon('leqg discord diag')));
  verifier('liaisons gardées après kill -9 (au pire la dernière perdue)', gardes >= ids.length - 1, `${gardes}/${ids.length}, .tmp restant : ${tmp}, total avant ${avant}`);
}

// ── X4 : 50 joueurs factices ──
async function X4() {
  console.log('X4 : stats-tous avec 50 joueurs factices hors ligne + 5 en ligne');
  const dossier = path.join(DIR, 'world/players/stats');
  const modele = fs.readdirSync(dossier).find((f) => f.endsWith('.json'));
  const base = JSON.parse(fs.readFileSync(path.join(dossier, modele), 'utf8'));
  // un fichier « gros » (beaucoup de blocs, objets, créatures différents) pour être prudent
  const gros = JSON.parse(JSON.stringify(base));
  gros.stats = gros.stats || {};
  for (const cat of ['minecraft:mined', 'minecraft:used', 'minecraft:picked_up', 'minecraft:crafted', 'minecraft:broken', 'minecraft:dropped']) {
    gros.stats[cat] = gros.stats[cat] || {};
    for (let i = 0; i < 300; i++) gros.stats[cat][`minecraft:objet_${i}`] = 1 + i;
  }
  gros.stats['minecraft:killed'] = Object.fromEntries(Array.from({ length: 60 }, (_, i) => [`minecraft:bete_${i}`, i + 1]));
  const comp = path.join(DIR, 'plugins/LEQG/stats/compteurs');
  fs.mkdirSync(comp, { recursive: true });
  for (let i = 0; i < 50; i++) {
    const u = crypto.randomUUID();
    fs.writeFileSync(path.join(dossier, u + '.json'), JSON.stringify(gros));
    fs.writeFileSync(path.join(comp, u + '.json'), JSON.stringify({ pseudo: `Factice${i}`, valeurs: { sessions: 3, 'chat.messages': i } }));
  }
  arreter();
  demarrer();
  const bots = [];
  for (let i = 0; i < 5; i++) bots.push(await G.connecter(`EnLigne${i}`));
  await sleep(3000);
  const t0 = await tps();
  const debut = Date.now();
  const reps = await Promise.all(Array.from({ length: 4 }, () => api('stats-tous', { depuis: '2026-11-25' })));
  const ms = Date.now() - debut;
  const n = reps[0].reponse?.joueurs?.length ?? 0;
  verifier('4 stats-tous en même temps : tous répondent', reps.every((r) => Array.isArray(r.reponse?.joueurs)), reps.map((r) => r.reponse?.erreur ?? 'ok').join(','));
  verifier('au moins 55 joueurs dans stats-tous', n >= 55, `${n} joueurs en ${ms} ms (4 en parallèle)`);
  const taille = JSON.stringify(reps[0].reponse ?? {}).length;
  verifier('réponse sous 64 Mio (le bot la lit)', taille < 64 * 1024 * 1024, `${Math.round(taille / 1024)} Kio`);
  const t1 = Date.now();
  for (let i = 0; i < 40; i++) await api('stats', { pseudo: `EnLigne${i % 5}` });
  const msStats = (Date.now() - t1) / 40;
  await sleep(2000);
  const t2 = await tps();
  const e = (await api('etat')).reponse;
  verifier('le jeu ne ralentit pas (TPS ≥ 18, ou pas plus bas qu\'avant si la machine est déjà chargée)', t2 >= Math.min(18, t0 - 0.5), `TPS avant ${t0}, après ${t2}`);
  verifier('dernier tick récent', e && e.maintenant - e.dernierTick < 3000);
  const diag = rcon('leqg discord diag');
  const m = diag.match(/photo des stats en ([\d,]+) ms/);
  verifier('photo d\'un joueur en ligne en quelques ms', m && parseFloat(m[1].replace(',', '.')) < 15, `${m ? m[1] : '?'} ms ; stats : ${msStats.toFixed(0)} ms par requête`);
  for (const b of bots) { try { b.quit(); } catch { } }
}

(async () => {
  const quoi = QUOI.split(',');
  try {
    if (quoi.includes('X1')) await X1();
    if (quoi.includes('X2')) await X2();
    if (quoi.includes('X3')) await X3();
    if (quoi.includes('X4')) await X4();
  } catch (e) {
    ko++; rates.push('exception : ' + e.message); console.log('  ✘ exception', e.stack);
  }
  console.log(`\nRésultat sceptique-l2 : ${ok}/${ok + ko}${rates.length ? ' — ratés : ' + rates.join(' ; ') : ''}`);
  process.exit(ko ? 1 : 0);
})();
