// Module survie (bots) : ce que /scoreboard affiche dans la liste des joueurs et sous les pseudos reste visible pour
// ceux qui voient le tableau LEQG à droite (tableau de scores à part par joueur, survie/Sidebars.mirrorDisplays).
//  1. « setdisplay list morts » (compteur de morts) et « setdisplay below_name vie » (vie en cœurs) : chaque bot reçoit
//     les objectifs recopiés leqg_liste et leqg_sous_pseudo, avec les scores des deux joueurs, le titre et le rendu ;
//     à droite, toujours le tableau LEQG (leqg_survie) ;
//  2. un score qui change arrive en moins d'une seconde ; rien n'est renvoyé quand rien ne change (3 s sans paquet) ;
//  3. leqg diag survie : ✔ « Affichages de /scoreboard recopiés… », « tous les 5 ticks », « 70 ticks après la
//     connexion » ; un objectif mis à droite par /scoreboard : ℹ « Le tableau LEQG cache l'objectif… » ;
//  4. /hud : le joueur retrouve le tableau principal (son compteur de morts aussi) ; « setdisplay list » sans objectif :
//     l'objectif recopié disparaît.
// Usage : node survie-affichages.js <port-jeu> <port-rcon>
const { rcon } = require('./rcon-client');
const L = require('./social-lib');

const { sleep, check, waitFor } = L;
const port = parseInt(process.argv[2] || '25681');
const rconPort = parseInt(process.argv[3] || '25781');

// mineflayer (protocole 1.20.4) ne garde pas les scores des paquets 1.20.3+ : on suit les paquets nous-mêmes.
const POS = { list: 0, sidebar: 1, belowName: 2 };
function track (bot) {
  const sc = { objectives: {}, display: {}, packets: [] };
  bot.sc = sc;
  // ce qui est arrivé avant l'apparition du bot (le tableau LEQG à droite) : objectifs et emplacements de mineflayer
  for (const [name, sb] of Object.entries(bot.scoreboards || {})) {
    sc.objectives[name] = { name, title: JSON.stringify(sb.title), scores: {} };
  }
  for (const pos of [0, 1, 2]) {
    if (bot.scoreboard && bot.scoreboard[pos]) sc.display[pos] = bot.scoreboard[pos].name;
  }
  bot._client.on('scoreboard_objective', (d) => {
    if (d.action === 1) {
      delete sc.objectives[d.name];
      for (const k of Object.keys(sc.display)) if (sc.display[k] === d.name) delete sc.display[k];
      return;
    }
    const o = sc.objectives[d.name] || (sc.objectives[d.name] = { name: d.name, scores: {} });
    o.title = JSON.stringify(d.displayText);
    o.type = d.type;
  });
  bot._client.on('scoreboard_display_objective', (d) => {
    if (d.name) sc.display[d.position] = d.name; else delete sc.display[d.position];
  });
  bot._client.on('scoreboard_score', (d) => {
    sc.packets.push(`${d.scoreName} ${d.itemName} ${d.value}`);
    const o = sc.objectives[d.scoreName];
    if (o) o.scores[d.itemName] = d.value;
  });
  bot._client.on('reset_score', (d) => {
    sc.packets.push(`reset ${d.objective_name} ${d.entity_name}`);
    for (const o of Object.values(sc.objectives)) {
      if (!d.objective_name || o.name === d.objective_name) delete o.scores[d.entity_name];
    }
  });
}
const at = (bot, pos) => { const n = bot.sc.display[POS[pos]]; return n ? bot.sc.objectives[n] : undefined; };
const scoreOf = (o, entry) => (o ? o.scores[entry] : undefined);
const title = (o) => (o ? o.title : '');

async function main () {
  const r = await rcon(rconPort, 'test');
  const stamp = Date.now() % 10000;
  const A = 'Aff' + stamp;
  const B = 'Bff' + stamp;
  const a = await L.makeBot(port, A);
  track(a);
  await sleep(4500); // limite de reconnexion du serveur (4 s)
  const b = await L.makeBot(port, B);
  track(b);
  await sleep(3000); // accueil, tableau à droite, chute éventuelle au point d'apparition
  await r.cmd('scoreboard objectives remove morts');
  await r.cmd('scoreboard objectives remove vie');
  await r.cmd('scoreboard objectives remove kills');

  // ═════ 1. Liste des joueurs et dessous des pseudos ═════
  await r.cmd('scoreboard objectives add morts deathCount "Morts"');
  await r.cmd('scoreboard objectives setdisplay list morts');
  await r.cmd(`scoreboard players set ${A} morts 3`);
  await r.cmd(`scoreboard players set ${B} morts 1`);
  // sous les pseudos : un objectif dummy rendu en cœurs (une vraie « health » ne change qu'avec la vie des joueurs)
  await r.cmd('scoreboard objectives add vie dummy "Vie"');
  await r.cmd('scoreboard objectives modify vie rendertype hearts');
  await r.cmd(`scoreboard players set ${A} vie 20`);
  await r.cmd(`scoreboard players set ${B} vie 7`);
  await r.cmd('scoreboard objectives setdisplay below_name vie');
  const got = await waitFor(() => scoreOf(at(a, 'list'), A) === 3 && scoreOf(at(a, 'list'), B) === 1
    && scoreOf(at(a, 'belowName'), B) === 7, 4000, 100);
  const list = at(a, 'list');
  const below = at(a, 'belowName');
  check(got && list && list.name === 'leqg_liste', 'liste des joueurs : objectif recopié « leqg_liste » avec les scores (3 et 1)',
    JSON.stringify(list));
  check(/Morts/.test(title(list)), 'liste des joueurs : titre « Morts » recopié', title(list));
  check(below && below.name === 'leqg_sous_pseudo' && scoreOf(below, B) === 7 && scoreOf(below, A) === 20,
    'sous les pseudos : objectif recopié « leqg_sous_pseudo » (20 et 7)', JSON.stringify(below));
  check(below && below.type === 1, 'sous les pseudos : rendu en cœurs recopié (comme la vie de /scoreboard)', String(below && below.type));
  check(at(a, 'sidebar') && at(a, 'sidebar').name === 'leqg_survie', 'à droite : toujours le tableau LEQG', at(a, 'sidebar') && at(a, 'sidebar').name);
  check(scoreOf(at(b, 'list'), A) === 3 && at(b, 'list').name === 'leqg_liste', 'le second joueur voit aussi le compteur dans sa liste');
  const probe = await r.cmd('sonde tableau');
  const rows = probe.split('\n').filter((l) => l.startsWith('JOUEUR'));
  check(rows.length === 2 && rows.every((l) => /principal=false/.test(l) && /LIST=leqg_liste/.test(l) && /BELOW=leqg_sous_pseudo/.test(l)
    && /SIDEBAR=leqg_survie/.test(l)), 'sonde : tableaux LEQG avec LIST=leqg_liste et BELOW=leqg_sous_pseudo',
  rows.map((l) => l.replace(/ \|.*?(?= LIST=)/, ' …')).join(' / '));

  // ═════ 2. Un score qui change ; rien quand rien ne change ═════
  await sleep(1500);
  a.sc.packets = [];
  await sleep(3000);
  const scorePackets = a.sc.packets;
  check(scorePackets.length === 0, 'rien n\'a changé pendant 3 s : aucun paquet de score envoyé', scorePackets.slice(0, 5).join(' | '));
  const t = Date.now();
  await r.cmd(`scoreboard players set ${A} morts 4`);
  const four = await waitFor(() => scoreOf(at(a, 'list'), A) === 4, 2000, 50);
  check(four, `un score qui change arrive vite (${Date.now() - t} ms)`);
  check(a.sc.packets.length === 1 && a.sc.packets[0] === `leqg_liste ${A} 4`, 'seul ce score est renvoyé', a.sc.packets.join(' | '));

  // ═════ 3. Diagnostic ═════
  let diag = await r.cmd('leqg diag survie');
  check(/Affichages de \/scoreboard recopiés dans les tableaux LEQG : liste des joueurs \(« morts »\) et sous les pseudos \(« vie »\)/.test(diag),
    'leqg diag survie : ✔ affichages recopiés', (diag.match(/Affichages[^\n]*/) || [''])[0]);
  check(/mis à jour tous les 5 ticks, 9 lignes/.test(diag) && !/toutes les/.test(diag), 'leqg diag survie : « tous les 5 ticks »', (diag.match(/Tableau à droite[^\n]*/) || [''])[0]);
  check(/, 70 ticks après la connexion/.test(diag), 'leqg diag survie : « 70 ticks après la connexion »', (diag.match(/Accueil[^\n]*/) || [''])[0]);
  check(/Tout est en ordre/.test(diag), 'leqg diag survie : tout est en ordre', diag.trim().split('\n').slice(-1)[0]);
  await r.cmd('scoreboard objectives add kills playerKillCount "Victimes"');
  await r.cmd('scoreboard objectives setdisplay sidebar kills');
  await sleep(600);
  diag = await r.cmd('leqg diag survie');
  check(/Le tableau LEQG cache l'objectif « kills » affiché à droite par \/scoreboard : un joueur le revoit en masquant le tableau LEQG \(\/hud\)/.test(diag),
    'objectif de /scoreboard à droite : ℹ dans leqg diag survie', (diag.match(/Le tableau LEQG cache[^\n]*/) || [''])[0]);
  check(/Tout est en ordre/.test(diag), '… sans avertissement (une information)');
  check(at(a, 'sidebar') && at(a, 'sidebar').name === 'leqg_survie', 'à droite : le tableau LEQG passe devant');

  // ═════ 4. /hud et retrait ═════
  a.chat('/hud');
  const main = await waitFor(() => at(a, 'list') && at(a, 'list').name === 'morts' && at(a, 'sidebar') && at(a, 'sidebar').name === 'kills', 3000, 100);
  check(main && scoreOf(at(a, 'list'), A) === 4, '/hud : tableau principal (liste « morts », à droite « kills »)',
    `${at(a, 'list') && at(a, 'list').name} ${at(a, 'sidebar') && at(a, 'sidebar').name}`);
  a.chat('/hud');
  const back = await waitFor(() => at(a, 'list') && at(a, 'list').name === 'leqg_liste' && at(a, 'sidebar') && at(a, 'sidebar').name === 'leqg_survie', 3000, 100);
  check(back && scoreOf(at(a, 'list'), A) === 4, '/hud de nouveau : tableau LEQG, compteur recopié tout de suite');
  await r.cmd('scoreboard objectives setdisplay list');
  await r.cmd('scoreboard objectives setdisplay sidebar');
  const gone = await waitFor(() => !at(a, 'list') && !at(b, 'list'), 3000, 100);
  check(gone, '« setdisplay list » sans objectif : plus rien dans la liste', JSON.stringify(at(a, 'list') && at(a, 'list').name));
  diag = await r.cmd('leqg diag survie');
  check(/sous les pseudos \(« vie »\)/.test(diag) && !/liste des joueurs \(« morts »\)/.test(diag) && !/cache l'objectif/.test(diag),
    'leqg diag survie suit (seul le dessous des pseudos reste)', (diag.match(/Affichages[^\n]*/) || ['(aucune ligne)'])[0]);

  await r.cmd('scoreboard objectives remove morts');
  await r.cmd('scoreboard objectives remove vie');
  await r.cmd('scoreboard objectives remove kills');
  a.quit();
  b.quit();
  await sleep(500);
  r.close();
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 90000);
