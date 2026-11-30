// Banc des couleurs de la barre de repérage (2.3.0) : chaque joueur reçoit une couleur différente, son pseudo dans
// la liste (Tab) devient « ● Pseudo » à cette couleur, /couleur donne la légende et change sa couleur si elle est
// libre ; aux mini-jeux, le nom redevient normal, et revient en survie ; la couleur est gardée à la reconnexion.
// Usage (serveur neuf, Coul2 op) : PORT=25701 RCON=25801 node couleurs-repere.js <dossier-serveur>
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const fs = require('fs');
const DIR = process.argv[2];
const plain = (c) => { if (!c) return null; try { return typeof c === 'string' ? c : (c.toString ? c.toString() : JSON.stringify(c)); } catch (e) { return String(c); } };
const listName = (bot, n) => { const p = bot.players[n]; return p && p.displayName ? plain(p.displayName) : null; };
const colorOf = (bot, n) => { const p = bot.players[n]; if (!p || !p.displayName) return null; const d = p.displayName; const j = d.json || d; return JSON.stringify(j); };
(async () => {
  const chats = { Coul1: [], Coul2: [] };
  const a = L.createBot('Coul1'); await L.waitSpawn(a);
  a.on('message', (m) => chats.Coul1.push(m.toString()));
  const b = L.createBot('Coul2'); await L.waitSpawn(b);
  b.on('message', (m) => chats.Coul2.push(m.toString()));
  await waitFor(() => listName(a, 'Coul2') && listName(a, 'Coul2').includes('●'), 8000);
  const n1 = listName(b, 'Coul1'); const n2 = listName(a, 'Coul2');
  check(n1 === '● Coul1', 'Coul1 : « ● Coul1 » dans la liste', n1);
  check(n2 === '● Coul2', 'Coul2 : « ● Coul2 » dans la liste', n2);
  const c1 = colorOf(b, 'Coul1'); const c2 = colorOf(a, 'Coul2');
  check(c1 && /green|55ff55/i.test(c1), 'Coul1 en vert', c1);
  check(c2 && /yellow|ffff55/i.test(c2), 'Coul2 en jaune', c2);
  const log = fs.readFileSync(DIR + '/server.log', 'utf8');
  check(!/Unknown or incomplete command|Incorrect argument/.test(log), 'la commande /waypoint est acceptée');
  a.chat('/couleur'); await sleep(1500);
  const leg = chats.Coul1.join(' | ');
  check(leg.includes('Les couleurs sur la barre de repérage') && leg.includes('● Coul1 — vert (toi)') && leg.includes('● Coul2 — jaune'), '/couleur : la légende', leg.slice(-400));
  a.chat('/couleur jaune'); await sleep(1000);
  check(chats.Coul1.join(' | ').includes('Le jaune est déjà pris par Coul2'), '/couleur jaune refusé (pris)', chats.Coul1.slice(-1)[0]);
  a.chat('/couleur bleu-ciel'); await sleep(1500);
  check(chats.Coul1.join(' | ').includes('Ta couleur est maintenant le ● bleu ciel'), '/couleur bleu-ciel accepté', chats.Coul1.slice(-1)[0]);
  check(/aqua|55ffff/i.test(colorOf(b, 'Coul1') || ''), 'Coul1 en bleu ciel dans la liste de Coul2', colorOf(b, 'Coul1'));
  const icon = L.rcon('data get entity Coul1 locator_bar_icon');
  check(/color: -11141121/.test(icon), 'barre de repérage : Coul1 en bleu ciel (#55FFFF)', icon.trim());
  // mini-jeux : nom normal, puis retour
  a.chat('/minijeux');
  await waitFor(() => L.serverDim('Coul1') === 'leqg:minijeux', 15000, 300);
  await sleep(1000);
  check(listName(b, 'Coul1') === 'Coul1', 'aux mini-jeux : nom normal dans la liste', listName(b, 'Coul1'));
  a.chat('/survie');
  await waitFor(() => L.serverDim('Coul1') === 'minecraft:overworld', 15000, 300);
  await sleep(1500);
  check(listName(b, 'Coul1') === '● Coul1', 'de retour en survie : « ● Coul1 »', listName(b, 'Coul1'));
  // reconnexion : même couleur
  a.quit(); await sleep(1500);
  L.rcon('leqg save');
  const a2 = L.createBot('Coul1'); await L.waitSpawn(a2);
  await waitFor(() => /aqua|55ffff/i.test(colorOf(b, 'Coul1') || ''), 8000);
  check(/aqua|55ffff/i.test(colorOf(b, 'Coul1') || ''), 'reconnexion : toujours bleu ciel', colorOf(b, 'Coul1'));
  const data = fs.readFileSync(DIR + '/plugins/LEQG/data.yml', 'utf8');
  check(/couleurs-repere:/.test(data) && /bleu ciel/.test(data) && /jaune/.test(data), 'data.yml : couleurs-repere', (data.match(/couleurs-repere:[\s\S]{0,200}/) || [''])[0]);
  check(!chats.Coul2.join(' ').includes('Waypoint'), 'l\'admin (Coul2, op) ne reçoit aucun « Waypoint color… »');
  a2.quit(); b.quit();
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
