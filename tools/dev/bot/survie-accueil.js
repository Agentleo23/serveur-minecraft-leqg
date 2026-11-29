// Module survie (bots) : accueil, liste des joueurs, /hud gardé d'une connexion à l'autre, sommeil réglé.
//  1. un tout nouveau joueur : message d'arrivée « Première venue au QG », les 2 lignes de transparence du chat (à
//     40 ticks) PUIS les 3 lignes d'accueil (à 70 ticks : proximité, « ! », talkie-walkie, /hud), une seule fois ;
//  2. la liste des joueurs (touche Tab, bot.tablist) : en-tête « LEQG — le QG des potes », pied « 1 joueur en ligne »,
//     puis « 2 joueurs en ligne » quand un second arrive (chez les deux), et de nouveau « 1 joueur » après son départ ;
//  3. /hud : « Tableau masqué. », leqg info le compte (« 1 l'a masqué »), data.yml le garde (modules.survie
//     .tableau-masque) ; reconnexion : « Bon retour au QG », toujours masqué ; /hud → « Tableau affiché. » ;
//  4. players_sleeping_percentage = 100 dans les mondes de survie (gamerule), « Tout est en ordre » dans leqg diag survie.
// Usage : node survie-accueil.js <port-jeu> <port-rcon> <dossier-serveur>
const fs = require('fs');
const path = require('path');
const { rcon } = require('./rcon-client');
const L = require('./social-lib');

const { sleep, check, has, count, lines, waitFor } = L;
const port = parseInt(process.argv[2] || '25681');
const rconPort = parseInt(process.argv[3] || '25781');
const serverDir = process.argv[4];

const tabText = (bot, part) => {
  const t = bot.tablist && bot.tablist[part];
  if (!t) return '';
  try { return t.toString(); } catch (e) { return JSON.stringify(t); }
};

async function main () {
  const r = await rcon(rconPort, 'test');
  const stamp = Date.now() % 100000;
  const NEW = 'Nouveau' + stamp;
  const OTHER = 'Second' + stamp;

  // ═════ 1. Première venue ═════
  const t0 = Date.now();
  const a = await L.makeBot(port, NEW);
  await sleep(5500); // transparence à 40 ticks, accueil à 70
  check(has(a, new RegExp(`Première venue au QG pour ${NEW} : bienvenue parmi nous !`), t0), 'arrivée : « Première venue au QG »',
    lines(a, t0).slice(0, 3).join(' | '));
  const all = lines(a, t0).map(L.E);
  const iTr = all.findIndex((x) => x.includes('Vocal de proximité actif'));
  const iChat = all.findIndex((x) => x.includes('Ici, le chat est de proximité'));
  const iW1 = all.findIndex((x) => x.includes(`Bienvenue au QG, ${NEW} !`) && x.includes('survie entre potes'));
  const iW2 = all.findIndex((x) => x.includes('le chat est de proximité (les joueurs à moins de 48 blocs te lisent)')
    && x.includes('commence par ! pour que tout le monde te lise') && x.includes('talkie-walkie') && x.includes('/radio'));
  const iW3 = all.findIndex((x) => x.includes('se masque avec /hud') && x.includes('Bonne aventure'));
  check(iTr >= 0 && iChat > iTr, 'transparence : les deux lignes du chat', `${iTr} ${iChat}`);
  check(iW1 > iChat && iW2 > iW1 && iW3 > iW2, 'accueil : 3 lignes après la transparence (proximité, « ! », talkie-walkie, /hud)',
    all.join(' || '));
  check(count(a, /Bienvenue au QG/, t0) === 1 && !has(a, /Bon retour au QG/, t0), 'accueil : une seule fois, pas de « Bon retour »');
  check(!all.some((x) => /Brume|Sanctuaire|Éveillé|Lueur|\((e|s)\)/.test(x)), 'aucun texte de « La Brume » ni accord à l\'ancienne');

  // ═════ 2. Liste des joueurs ═════
  await waitFor(() => /1 joueur en ligne/.test(tabText(a, 'footer')), 3000, 100);
  const h1 = tabText(a, 'header');
  const f1 = tabText(a, 'footer');
  check(/LEQG — le QG des potes/.test(h1), 'liste des joueurs : en-tête LEQG', JSON.stringify(h1));
  check(/1 joueur en ligne · survie entre potes/.test(f1) && /\/hud : tableau à droite/.test(f1), 'liste des joueurs : pied « 1 joueur en ligne »', JSON.stringify(f1));
  const b = await L.makeBot(port, OTHER);
  const two = await waitFor(() => /2 joueurs en ligne/.test(tabText(a, 'footer')) && /2 joueurs en ligne/.test(tabText(b, 'footer')), 4000, 100);
  check(two, 'second joueur : « 2 joueurs en ligne » chez les deux', `${tabText(a, 'footer')} / ${tabText(b, 'footer')}`);
  b.quit();
  const back1 = await waitFor(() => /1 joueur en ligne/.test(tabText(a, 'footer')), 4000, 100);
  check(back1, 'départ du second : de nouveau « 1 joueur en ligne »', tabText(a, 'footer'));

  // ═════ 3. /hud ═════
  let info = await r.cmd('leqg info');
  check(/Tableau : 1 joueur le voit, 0 l'a masqué/.test(info), 'leqg info : le tableau est affiché', (info.match(/Tableau :[^\n]*/) || [''])[0]);
  let t = Date.now();
  a.chat('/hud');
  await sleep(1200);
  check(has(a, /Tableau masqué\. Retape \/hud pour le revoir\./, t), '/hud : « Tableau masqué. »', lines(a, t).join(' | '));
  info = await r.cmd('leqg info');
  check(/Tableau : 0 joueur le voit, 1 l'a masqué/.test(info), 'leqg info : masqué', (info.match(/Tableau :[^\n]*/) || [''])[0]);
  await r.cmd('leqg save');
  await sleep(1500);
  const data = fs.readFileSync(path.join(serverDir, 'plugins/LEQG/data.yml'), 'utf8');
  check(/tableau-masque:\s*\n\s*- [0-9a-f-]{36}/.test(data), 'data.yml garde le choix (modules.survie.tableau-masque)', (data.match(/survie:[\s\S]{0,120}/) || [''])[0]);
  a.quit();
  await sleep(4500); // limite de reconnexion du serveur
  t = Date.now();
  const a2 = await L.makeBot(port, NEW);
  await sleep(5000);
  check(has(a2, new RegExp(`Bon retour au QG, ${NEW} !`), t) && !has(a2, /Bienvenue au QG/, t), 'reconnexion : « Bon retour au QG », sans le premier accueil',
    lines(a2, t).join(' | '));
  check(has(a2, new RegExp(`${NEW} rejoint le QG\\.`), t), 'reconnexion : message d\'arrivée « rejoint le QG »');
  info = await r.cmd('leqg info');
  check(/Tableau : 0 joueur le voit, 1 l'a masqué/.test(info), 'après reconnexion : toujours masqué', (info.match(/Tableau :[^\n]*/) || [''])[0]);
  t = Date.now();
  a2.chat('/hud');
  await sleep(1200);
  check(has(a2, /Tableau affiché\. \(\/hud pour le masquer\)/, t), '/hud : « Tableau affiché. »', lines(a2, t).join(' | '));
  info = await r.cmd('leqg info');
  check(/Tableau : 1 joueur le voit, 0 l'a masqué/.test(info), 'leqg info : de nouveau affiché', (info.match(/Tableau :[^\n]*/) || [''])[0]);
  t = Date.now();
  a2.chat('/hud bof');
  await sleep(800);
  check(has(a2, /Usage : \/hud/, t), '/hud avec un mot inconnu : l\'usage');

  // ═════ 4. Sommeil et diagnostic ═════
  for (const w of ['minecraft:overworld', 'minecraft:the_nether', 'minecraft:the_end']) {
    const g = await r.cmd(`execute in ${w} run gamerule players_sleeping_percentage`);
    check(/\b100\b/.test(g), `gamerule players_sleeping_percentage = 100 (${w})`, g.trim());
  }
  const diag = await r.cmd('leqg diag survie');
  check(/Tout est en ordre/.test(diag) && /Sommeil : 100 %/.test(diag), 'leqg diag survie : tout est en ordre', diag.trim().split('\n').slice(-3).join(' | '));

  a2.quit();
  await sleep(500);
  r.close();
  process.exit(L.summary() ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); L.summary(); process.exit(4); }, 120000);
