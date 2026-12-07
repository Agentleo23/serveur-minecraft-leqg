#!/usr/bin/env node
// Banc des notes de mise à jour (patch notes, docs/dev/DISCORD.md « Patch notes », docs/dev/TESTING.md).
//
//   LEQG_TEST_CACHE=<cache> PORT=29801 RCON=29802 API=29803 LEQG_VOICE_PORT=29804 \
//     node tools/dev/bot/patchnotes-banc.js <dossier-du-serveur> <LEQG.jar> [VERSION_B]
//
// Le jar donné (version A, celle du pom) puis le même jar en version B (2.13.3 par défaut, plus grande que A ;
// jar-autre-version.py lui donne ses notes : celles de A recopiées sous ce numéro) :
// PN1 premier démarrage module Discord éteint ; PN2 allumé par leqg reload → un seul événement,
// même après un 2e reload ; PN3 mise à jour A → B : un seul événement « patchnote » B, après « demarrage » et
// « mise-a-jour », jamais renvoyé au redémarrage ; PN4 un ancien joueur voit l'écran (après sa réponse au pack de
// ressources), un nouveau jamais ; « /nouveautes ok » → vu, plus d'écran ; PN5 un ancien joueur passé aux mini-jeux :
// pas d'écran là-bas, il l'a à son retour en survie. Les bots (protocole 1.20.4) ne voient pas les dialogues : l'état
// est lu par « nouveautes etat » (RCON) ; l'écran lui-même se vérifie au vrai client.
'use strict';
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const c = require('../discord/client.js');

const [DIR, JAR, VB = '2.13.3'] = process.argv.slice(2);
if (!DIR || !JAR) {
  console.error('usage : patchnotes-banc.js <dossier> <LEQG.jar> [version B]');
  process.exit(2);
}
const PORT = Number(process.env.PORT || 29801);
const RCON = Number(process.env.RCON || 29802);
const API = Number(process.env.API || 29803);
const OUTILS = path.resolve(__dirname, '..');
const VA = ((/LEQG-([0-9][0-9A-Za-z.-]*)\.jar$/.exec(path.basename(JAR)) || [])[1]) || process.env.VERSION;
const JAR_B = path.join(path.dirname(path.resolve(DIR)), `LEQG-${VB}.jar`);
const DISCORD_YML = path.join(DIR, 'plugins/LEQG/discord.yml');
const SECRET = path.join(DIR, 'plugins/LEQG/discord/secret.txt');
const ANNONCES = path.join(DIR, 'plugins/LEQG/patchnotes/annonces.yml');

let ok = 0;
let ko = 0;
const rates = [];
function verifier(nom, cond, detail = '') {
  if (cond) { ok++; console.log(`  ✔ ${nom}`); } else { ko++; rates.push(nom); console.log(`  ✘ ${nom}${detail ? ' — ' + detail : ''}`); }
  return cond;
}
const plusAncienne = (a, b) => {
  const x = a.split('.').map(Number); const y = b.split('.').map(Number);
  for (let i = 0; i < Math.max(x.length, y.length); i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) < (y[i] || 0);
  return false;
};
const dormir = (ms) => new Promise((r) => setTimeout(r, ms));
const court = (o) => JSON.stringify(o).slice(0, 500);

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
async function api(op, args = {}) {
  return c.appeler({ port: API, cles: c.cles(fs.readFileSync(SECRET, 'utf8')), op, args });
}
async function evenements() {
  let depuis = 0; let tout = []; let page;
  do {
    const r = await api('evenements', { depuis });
    if (r.statut !== 200) return { erreur: r.erreur || r.statut, evenements: [] };
    page = r.reponse;
    tout = tout.concat(page.evenements);
    if (page.evenements.length) depuis = page.evenements[page.evenements.length - 1].n;
  } while (page.suite);
  return { journal: page.journal, evenements: tout };
}
const patchnotes = (ev) => ev.evenements.filter((e) => e.type === 'patchnote');
async function attendre(cond, ms, pas = 500) {
  const fin = Date.now() + ms;
  for (;;) {
    const r = await cond();
    if (r) return r;
    if (Date.now() > fin) return null;
    await dormir(pas);
  }
}
/** Un joueur (bot mineflayer via ViaVersion). pack : 'oui' | 'non' | 'rien' (ne répond pas à la question). */
function joueur(nom, pack = 'oui') {
  const mineflayer = require(path.join(__dirname, 'node_modules/mineflayer'));
  return new Promise((resolve, reject) => {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: nom, version: '1.20.4', auth: 'offline' });
    b.packsDemandes = 0;
    let uuid = null;
    b._client.on('add_resource_pack', (paquet) => { uuid = paquet.uuid; });
    b.on('resourcePack', () => {
      b.packsDemandes++;
      if (pack === 'oui') b.acceptResourcePack();
      // (denyResourcePack de mineflayer oublie l'identifiant du pack en 1.20.4 : réponse « refusé » écrite à la main)
      else if (pack === 'non') b._client.write('resource_pack_receive', { uuid, result: 1 });
    });
    const t = setTimeout(() => reject(new Error(nom + ' n\'apparaît pas')), 60000);
    b.once('spawn', () => { clearTimeout(t); resolve(b); });
    b.once('error', (e) => { clearTimeout(t); reject(e); });
    b.once('kicked', (r) => { clearTimeout(t); reject(new Error('expulsé : ' + JSON.stringify(r))); });
  });
}
function partir(b) {
  return new Promise((r) => { b.once('end', r); b.quit(); setTimeout(r, 3000); });
}
function etat(nom) {
  return rcon('nouveautes etat ' + nom).replace(/\s+/g, ' ').trim();
}
function allumerDiscord() {
  let s = fs.readFileSync(DISCORD_YML, 'utf8');
  s = s.replace(/^actif: false$/m, 'actif: true').replace(/^  port: 0$/m, '  port: ' + API);
  fs.writeFileSync(DISCORD_YML, s);
}

async function main() {
  console.log(`▶ PN1 premier démarrage ${VA}, module Discord éteint`);
  execFileSync('python3', [path.join(OUTILS, 'jar-autre-version.py'), JAR, JAR_B, VB]);
  demarrer(['--fresh']);
  let e = rcon('nouveautes etat');
  verifier(`PN1-1 état : Discord éteint, ${VA} à annoncer`, /Discord : éteint/.test(e) && new RegExp(`À annoncer : ${VA.replace(/\./g, '\\.')}\\b`).test(e), e);
  // toute première fois : les versions plus anciennes du catalogue sont notées « faites » (jamais envoyées), la
  // version en place reste à annoncer
  const annonceesPN1 = fs.existsSync(ANNONCES) ? [...fs.readFileSync(ANNONCES, 'utf8').matchAll(/^- (\S+)$/gm)].map((m) => m[1]) : null;
  verifier(`PN1-2 annonces.yml créé, ${VA} pas encore annoncée (seulement les plus anciennes)`, annonceesPN1 !== null
    && !annonceesPN1.includes(VA) && annonceesPN1.every((v) => plusAncienne(v, VA)), JSON.stringify(annonceesPN1));
  verifier('PN1-3 pas d\'erreur des notes dans le journal', !/patchnotes|nouveautés/i.test(
    fs.readFileSync(path.join(DIR, 'logs/latest.log'), 'utf8').split('\n').filter((l) => /WARN|ERROR/.test(l)).join('\n')));
  // trois joueurs passent en version A : ils deviennent « anciens » (tout nouveaux : rien à voir)
  for (const nom of ['Ancien', 'Voyageur', 'Refus']) {
    const b = await joueur(nom, 'oui');
    await dormir(1500);
    verifier(`PN1-4 ${nom} tout nouveau : rien à voir, noté « vu ${VA} »`, etat(nom).includes(`vu ${VA}`), etat(nom));
    await partir(b);
  }

  console.log('▶ PN2 module Discord allumé par leqg reload : un seul événement');
  arreter();
  demarrer();
  allumerDiscord();
  rcon('leqg reload');
  let ev = await attendre(async () => { const x = await evenements(); return patchnotes(x).length ? x : null; }, 45000, 1000);
  verifier(`PN2-1 événement patchnote ${VA} (≤ 30 s après le reload)`, ev && patchnotes(ev).length === 1
    && patchnotes(ev)[0].donnees.version === VA, ev ? court(patchnotes(ev)) : 'rien');
  rcon('leqg reload');
  await dormir(35000);
  ev = await evenements();
  verifier('PN2-2 toujours un seul après un 2e reload et 35 s', patchnotes(ev).length === 1, court(patchnotes(ev)));
  verifier(`PN2-3 annonces.yml : ${VA}`, fs.readFileSync(ANNONCES, 'utf8').includes(`- ${VA}`));
  e = rcon('nouveautes etat');
  verifier('PN2-4 état : Discord allumé, rien à annoncer', /Discord : allumé/.test(e) && /À annoncer : rien/.test(e), e);

  console.log(`▶ PN3 mise à jour ${VA} → ${VB}`);
  arreter();
  demarrer([], JAR_B);
  ev = await attendre(async () => { const x = await evenements(); return patchnotes(x).length >= 2 ? x : null; }, 15000);
  ev = ev || await evenements();
  const pn = patchnotes(ev);
  const b = pn.find((x) => x.donnees.version === VB);
  verifier(`PN3-1 un seul événement patchnote ${VB}`, pn.filter((x) => x.donnees.version === VB).length === 1, court(pn));
  const d = b ? b.donnees : {};
  verifier('PN3-2 champs : version, date AAAA-MM-JJ, titre, nouveautes/corrections/autres (listes)',
    d.version === VB && /^\d{4}-\d{2}-\d{2}$/.test(d.date || '') && typeof d.titre === 'string' && d.titre.length > 0
    && Array.isArray(d.nouveautes) && d.nouveautes.length > 0 && Array.isArray(d.corrections) && Array.isArray(d.autres), court(d));
  const ordre = ev.evenements.map((x) => x.type);
  const iDem = ordre.lastIndexOf('demarrage');
  const iMaj = ordre.lastIndexOf('mise-a-jour');
  const iPn = ev.evenements.findIndex((x) => x.type === 'patchnote' && x.donnees.version === VB);
  verifier('PN3-3 après « demarrage » et « mise-a-jour »', iDem >= 0 && iMaj > iDem && iPn > iMaj, ordre.slice(-6).join(','));
  verifier(`PN3-4 la ${VA} pas renvoyée`, pn.filter((x) => x.donnees.version === VA).length === 1);
  arreter();
  demarrer([], JAR_B);
  await dormir(5000);
  ev = await evenements();
  verifier('PN3-5 redémarrage : rien de renvoyé', patchnotes(ev).length === pn.length, court(patchnotes(ev)));

  console.log('▶ PN4 écran en jeu : ancien joueur oui, nouveau non');
  const anc = await joueur('Ancien', 'rien');
  await dormir(6000);
  verifier('PN4-1 Ancien attend tant qu\'il n\'a pas répondu au pack (pas d\'écran par-dessus la question)',
    anc.packsDemandes > 0 ? etat('Ancien').includes('en attente') : etat('Ancien').includes('écran ouvert'),
    `${anc.packsDemandes} pack(s) ; ${etat('Ancien')}`);
  anc.acceptResourcePack();
  const ouvert = await attendre(() => etat('Ancien').includes('écran ouvert'), 10000);
  verifier('PN4-2 Ancien : écran ouvert ≤ 10 s après sa réponse', !!ouvert, etat('Ancien'));
  const nouv = await joueur('Nouveau', 'oui');
  await dormir(8000);
  verifier(`PN4-3 Nouveau : jamais d'écran, noté « vu ${VB} »`, etat('Nouveau').includes(`vu ${VB}`), etat('Nouveau'));
  anc.chat('/nouveautes ok');
  await dormir(1500);
  verifier(`PN4-4 /nouveautes ok → vu ${VB}`, etat('Ancien').includes(`vu ${VB}`), etat('Ancien'));
  await partir(anc);
  const anc2 = await joueur('Ancien', 'oui');
  await dormir(8000);
  verifier('PN4-5 reconnexion : plus d\'écran', etat('Ancien').includes(`vu ${VB}`), etat('Ancien'));
  anc2.chat('/nouveautes');
  await dormir(1500);
  verifier('PN4-6 /nouveautes rouvre l\'écran à la demande', etat('Ancien').includes('écran ouvert'), etat('Ancien'));
  const ref = await joueur('Refus', 'non');
  const vuRef = await attendre(() => etat('Refus').includes('écran ouvert'), 12000);
  verifier('PN4-7 un joueur qui refuse le pack a quand même l\'écran', !!vuRef, etat('Refus'));
  await partir(ref);
  verifier('PN4-8 parti écran ouvert : pas noté vu (il le reverra)', !etat('Refus').includes(`vu ${VB}`), etat('Refus'));
  await partir(anc2);
  await partir(nouv);

  console.log('▶ PN5 mini-jeux : l\'écran attend le retour en survie');
  const voy = await joueur('Voyageur', 'rien');
  voy.chat('/minijeux');
  await dormir(4000);
  voy.acceptResourcePack();
  await dormir(8000);
  verifier('PN5-1 aux mini-jeux : en attente, pas d\'écran', etat('Voyageur').includes('en attente'), etat('Voyageur'));
  voy.chat('/survie');
  const retour = await attendre(() => etat('Voyageur').includes('écran ouvert'), 15000);
  verifier('PN5-2 de retour en survie : l\'écran s\'ouvre', !!retour, etat('Voyageur'));
  await partir(voy);

  const log = fs.readFileSync(path.join(DIR, 'logs/latest.log'), 'utf8');
  verifier('PN6 aucune exception des notes dans le journal', !/patchnotes\.|Écran des nouveautés impossible/.test(log));
  arreter();
  console.log(`\n${ok}/${ok + ko} vérifications OK${ko ? ' — ratées : ' + rates.join(' ; ') : ''}`);
  process.exit(ko ? 1 : 0);
}
main().catch((err) => { console.error(err); try { arreter(); } catch { } process.exit(1); });
