// Banc LG5 du Loup-Garou (2.4.0, docs/dev/LOUP-GAROU.md § 5.5, § 5.6 et § 14) : le vote à la mairie.
// Vote refusé hors de la mairie, élection du Maire, seuls les présents à la clôture comptent (un votant parti ne compte
// pas), voix du Maire ×2, Idiot du Village gracié (il ne vote plus), égalité avec le Bouc Émissaire en vie (il meurt,
// puis choisit qui votera le lendemain ; les autres sont refusés), égalité sans Bouc : le Maire ne tranche pas →
// second tour (30 s de jeu) → l'égalité reste ; puis le Maire tranche dans son menu → le loup est éliminé.
// Usage (serveur neuf, aucun bot op) : PORT=25691 RCON=25791 node lg5-votes.js <dossier-serveur>
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const DIR = process.argv[2];
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan', 'LgEli', 'LgFlo'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40], LgEli: [40, 40], LgFlo: [-40, -40] };
const bot = (n) => G.bots[n];

async function voter (n, c) {
  const b = bot(n);
  if (!b.currentWindow) { b.chat('/lg vote'); await waitFor(() => b.currentWindow, 2500) }
  const ok = await G.cliquer(b, c);
  if (!ok && b.currentWindow) b.closeWindow(b.currentWindow);
  return ok;
}

async function fermerFenetres () { for (const n of NOMS) { if (bot(n).currentWindow) bot(n).closeWindow(bot(n).currentWindow) } await sleep(300) }

/** Une journée : tous les vivants (sauf exceptions) à la mairie, la nuit passe sans victime. */
async function nuitCalme () {
  await G.temps(13001, 1500); await G.temps(23001, 1500); await G.temps(0, 3000);
}

(async () => {
  L.rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful', 'gamerule spawn_monsters false');
  for (const n of NOMS) await G.connecter(n);
  await sleep(1500);
  await G.preparerLieux(NOMS, DEC);
  const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'idiot', 'bouc', 'villageois', 'villageois', 'villageois']);
  const [loup] = G.qui(roles, /Loup/); const [idiot] = G.qui(roles, /Idiot/); const [bouc] = G.qui(roles, /Bouc/);
  const [v1, v2, v3] = G.qui(roles, /^un Villageois$/);
  check(loup && idiot && bouc && v1 && v2 && v3, 'LG5-1 partie lancée (Loup, Idiot, Bouc, 3 Villageois ; Maire)', JSON.stringify(roles));
  // jour 1 : élection du Maire ; hors de la mairie, le vote est refusé
  for (const n of NOMS) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  await fermerFenetres();
  await G.chezSoi(idiot);
  let r = await G.cmd(bot(idiot), '/lg vote');
  check(/On vote à la mairie, et nulle part ailleurs/.test(r) && !bot(idiot).currentWindow, 'LG5-2 /lg vote hors de la mairie : refusé (avec la direction)', r);
  await G.aLaMairie(idiot, 4, 6);
  for (const n of NOMS) await voter(n, v1);
  let n0 = bot(v2).inbox.length;
  await G.temps(10801, 3000);
  check(new RegExp(v1 + ' est élu Maire').test(G.depuis(bot(v2), n0)), 'LG5-3 élection du Maire à la mairie', G.depuis(bot(v2), n0));
  await nuitCalme();
  // jour 2 : le Maire compte double ; un votant qui quitte la mairie avant la clôture ne compte pas ; l'Idiot est gracié
  for (const n of NOMS) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  await fermerFenetres();
  await voter(bouc, idiot); await voter(v1, idiot); await voter(v2, idiot);
  await voter(idiot, v2); await voter(loup, v2); await voter(v3, v2); await voter(v3, v2);
  await G.chezSoi(v3);
  n0 = bot(v2).inbox.length;
  await G.temps(10801, 3000);
  let t = G.depuis(bot(v2), n0);
  check(new RegExp(idiot + ' est l\'Idiot du Village').test(t), 'LG5-4 le Maire compte double, le parti ne compte pas : l\'Idiot est désigné, puis gracié', t.slice(0, 400));
  check(!new RegExp(v3 + ' →').test(t) && new RegExp(v1 + ' → ' + idiot).test(t), 'LG5-5 les votes montrés sont ceux des présents (le parti n\'y est pas)', t.slice(0, 300));
  check(/vivant: true/.test(G.partieYml(DIR)) && /gracie: true/.test(G.partieYml(DIR)), 'LG5-6 l\'Idiot reste vivant, carte retournée');
  await nuitCalme();
  // jour 3 : l'Idiot ne vote plus ; égalité avec le Bouc en vie → le Bouc meurt, puis choisit qui votera demain
  for (const n of NOMS) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  await fermerFenetres();
  bot(idiot).chat('/lg vote'); await waitFor(() => bot(idiot).currentWindow, 2500);
  const nI = bot(idiot).inbox.length;
  await G.cliquer(bot(idiot), loup);
  check(/Tu n'as plus le droit de vote/.test(G.depuis(bot(idiot), nI)), 'LG5-7 l\'Idiot gracié ne vote plus', G.depuis(bot(idiot), nI));
  await fermerFenetres();
  await voter(v1, v3); await voter(bouc, v2); await voter(loup, v2);
  n0 = bot(v2).inbox.length;
  await G.temps(10801, 3500);
  t = G.depuis(bot(v2), n0);
  check(/Égalité/.test(t) && /Le Bouc Émissaire paie/.test(t) && new RegExp(bouc + ' est mort \\(sacrifié comme bouc émissaire\\)').test(t),
    'LG5-8 égalité (2 voix du Maire contre 2) : le Bouc Émissaire meurt à la place', t.slice(0, 400));
  await waitFor(() => bot(bouc).currentWindow, 4000);
  check(bot(bouc).currentWindow, 'LG5-9 le Bouc reçoit son menu (qui votera demain)');
  await G.cliquer(bot(bouc), v1); await G.cliquer(bot(bouc), v2);
  n0 = bot(v2).inbox.length;
  await G.cliquer(bot(bouc), 'Valider');
  await sleep(1000);
  check(new RegExp('seuls ' + v1 + ', ' + v2 + ' voteront demain|seuls ' + v2 + ', ' + v1 + ' voteront demain').test(G.depuis(bot(v2), n0)),
    'LG5-10 le Bouc a choisi : seuls deux joueurs voteront demain', G.depuis(bot(v2), n0));
  await nuitCalme();
  // jour 4 : seuls les choisis votent
  for (const n of NOMS.filter((x) => x !== bouc)) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  await fermerFenetres();
  bot(loup).chat('/lg vote'); await waitFor(() => bot(loup).currentWindow, 2500);
  const nL = bot(loup).inbox.length;
  await G.cliquer(bot(loup), v2);
  check(/Le Bouc Émissaire ne t'a pas choisi/.test(G.depuis(bot(loup), nL)), 'LG5-11 un joueur que le Bouc n\'a pas choisi ne vote pas', G.depuis(bot(loup), nL));
  await fermerFenetres();
  await voter(v1, v3); await voter(v2, v3);
  n0 = bot(v2).inbox.length;
  await G.temps(10801, 3000);
  check(new RegExp(v3 + ' est éliminé par le village').test(G.depuis(bot(v2), n0)), 'LG5-12 les choisis du Bouc votent : élimination', G.depuis(bot(v2), n0).slice(0, 300));
  await nuitCalme();
  // jour 5 : égalité sans Bouc ; le Maire ne tranche pas (20 s) → second tour → l'égalité reste
  for (const n of [loup, idiot, v1, v2]) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  await fermerFenetres();
  await voter(loup, v2); await voter(v2, loup);
  n0 = bot(v2).inbox.length;
  await G.temps(10801, 3000);
  check(new RegExp('Le Maire ' + v1 + ' tranche').test(G.depuis(bot(v2), n0)) && bot(v1).currentWindow, 'LG5-13 égalité sans Bouc : le Maire doit trancher (menu, 20 s)', G.depuis(bot(v2), n0));
  await sleep(22000);
  t = G.depuis(bot(v2), n0);
  check(/Le Maire n'a pas tranché/.test(t) && /Second tour/.test(t), 'LG5-14 sans réponse du Maire : second tour entre les ex aequo', t.slice(-300));
  await fermerFenetres();
  r = await (async () => { bot(v2).chat('/lg vote'); await waitFor(() => bot(v2).currentWindow, 2500); return G.slotDe(bot(v2), v1) })();
  check(r < 0 && G.slotDe(bot(v2), loup) >= 0, 'LG5-15 au second tour, seuls les ex aequo sont proposés');
  await fermerFenetres();
  await voter(loup, v2); await voter(v2, loup);
  n0 = bot(v2).inbox.length;
  await G.temps(11450, 3000);
  check(/L'égalité reste : personne n'est éliminé/.test(G.depuis(bot(v2), n0)), 'LG5-16 second tour (30 s de jeu) encore à égalité : personne n\'est éliminé', G.depuis(bot(v2), n0));
  await nuitCalme();
  // jour 6 : égalité, le Maire tranche → le loup est éliminé, le village gagne
  for (const n of [loup, idiot, v1, v2]) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  await fermerFenetres();
  await voter(loup, v2); await voter(v2, loup);
  n0 = bot(v2).inbox.length;
  await G.temps(10801, 3000);
  await waitFor(() => bot(v1).currentWindow, 3000);
  await G.cliquer(bot(v1), loup);
  await sleep(2000);
  t = G.depuis(bot(v2), n0);
  check(new RegExp('Le Maire tranche : ' + loup + ' est éliminé').test(t) && /Le village a gagné/.test(t), 'LG5-17 le Maire tranche : le loup est éliminé, le village gagne', t.slice(0, 400));
  check(NOMS.every((n) => G.objetsJeu(bot(n)).length === 0), 'LG5-18 fin : plus aucun objet du jeu');
  check(!/Exception|SEVERE/.test(G.log(DIR).split('Module \'loupgarou\' activé')[1] || ''), 'LG5-19 aucune erreur dans le journal');
  for (const n of NOMS) bot(n).quit();
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
