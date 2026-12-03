// Banc LG4 du Loup-Garou (2.4.0, docs/dev/LOUP-GAROU.md § 4, § 5 et § 14) : deux parties complètes jouées avec les
// objets du jeu, sur place, jamais par une commande.
//  1. Composition du propriétaire à 6 (Loup, Voyante, Salvateur, Sorcière, Chasseur, Villageois) : élection du Maire,
//     longue-vue de la Voyante, bouclier du Salvateur devant une entrée (griffe protégée : nuit calme), pas deux nuits
//     de suite, potion de vie de la Sorcière chez elle (griffe sauvée, potion retirée), griffe réussie sur le Chasseur
//     (tombe décor devant son entrée, mort caché aux vivants, son arc : dernier tir sur le loup) → le village gagne.
//  2. Loup, Cupidon, Sorcière, Villageois : Cupidon touche deux amoureux avec son cœur, potion de mort, griffe,
//     chagrin → les loups gagnent. Tombes retirées à la fin, objets retirés, rien dans le journal avant la fin.
// Usage (serveur neuf, aucun bot op) : PORT=25691 RCON=25791 node lg4-partie.js <dossier-serveur>
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const DIR = process.argv[2];
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan', 'LgEli', 'LgFlo'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40], LgEli: [40, 40], LgFlo: [-40, -40] };
const tombes = () => { const m = L.rcon('execute store result score #n leqg_t if entity @e[type=minecraft:text_display,tag=leqg_lg_tombe]', 'scoreboard players get #n leqg_t').match(/has (\d+)/); return m ? parseInt(m[1]) : -1 };
const texteTombe = () => L.rcon('data get entity @e[type=minecraft:text_display,tag=leqg_lg_tombe,limit=1] text');

/** Bouclier levé (ou longue-vue regardée) pendant ms millisecondes. */
async function lever (b, nom, ms) {
  await G.tenir(b, nom);
  b.activateItem();
  await sleep(ms);
  b.deactivateItem();
  await sleep(300);
}

/** Va jusqu'à la cible et la frappe avec l'objet tenu. */
async function frapper (b, cible) {
  const p = L.serverPos(cible);
  await G.aller(b, Math.floor(p.x) + 2.5, Math.floor(p.z) + 0.5);
  await sleep(700);
  const e = G.entite(b, cible);
  if (!e) return false;
  await b.lookAt(e.position.offset(0, 1.4, 0), true);
  b.attack(e);
  await sleep(1000);
  return true;
}

async function voterTous (votes) {
  for (const [n, c] of Object.entries(votes)) {
    const b = G.bots[n];
    if (!b.currentWindow) { b.chat('/lg vote'); await waitFor(() => b.currentWindow, 2500) }
    const ok = await G.cliquer(b, c);
    if (!ok) console.log(`   ${n} n'a pas pu voter pour ${c}`);
  }
}

(async () => {
  L.rcon('gamerule advance_time false', 'time set 1000', 'difficulty peaceful', 'gamerule spawn_monsters false',
    'scoreboard objectives add leqg_t dummy');
  for (const n of NOMS) await G.connecter(n);
  await sleep(1500);
  await G.preparerLieux(NOMS, DEC);

  // ════════ Partie 1 ════════
  const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'voyante', 'salvateur', 'sorciere', 'chasseur', 'villageois']);
  const [loup] = G.qui(roles, /Loup/); const [voy] = G.qui(roles, /Voyante/); const [salva] = G.qui(roles, /Salvateur/);
  const [sorc] = G.qui(roles, /Sorcière/); const [chass] = G.qui(roles, /Chasseur/); const [vil] = G.qui(roles, /Villageois/);
  check(loup && voy && salva && sorc && chass && vil, 'LG4-1 partie 1 lancée : les six rôles du propriétaire', JSON.stringify(roles));
  const bot = (n) => G.bots[n];
  // jour 1 : élection du Maire à la mairie
  for (const n of NOMS) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(6001, 2500);
  check(NOMS.every((n) => /Rendez-vous à la mairie/.test(bot(n).titres.join(' '))), 'LG4-2 6 000 : la cloche sonne (titre « Rendez-vous à la mairie »)');
  await G.temps(9601, 3000);
  check(NOMS.every((n) => bot(n).currentWindow), 'LG4-3 9 600 : le menu de vote s\'ouvre à ceux qui sont à la mairie');
  await voterTous(Object.fromEntries(NOMS.map((n) => [n, salva])));
  let n0 = bot(vil).inbox.length;
  await G.temps(10801, 3000);
  check(new RegExp(salva + ' est élu Maire').test(G.depuis(bot(vil), n0)), 'LG4-4 verdict : le Maire est élu, les votes sont montrés à tous', G.depuis(bot(vil), n0));
  check(Object.values(bot(vil).barres).some((t) => /Jour 1/.test(t)), 'LG4-5 barre de boss « Jour 1 · … »', JSON.stringify(Object.values(bot(vil).barres)).slice(0, 160));
  // chacun rentre chez soi ; nuit 1
  for (const n of NOMS) await G.chezSoi(n);
  n0 = bot(vil).inbox.length;
  await G.temps(13001, 2500);
  check(/Le village s'endort|Rentre chez toi|Dors bien/.test(bot(vil).titres.join(' ')), 'LG4-6 13 000 : « le village s\'endort »');
  check(/La chasse est ouverte/.test(bot(loup).inbox.join(' ')), 'LG4-7 le loup apprend que la chasse est ouverte');
  check(/night_vision/.test(L.rcon(`data get entity ${loup} active_effects`)), 'LG4-8 le loup a la vision de nuit (sans icône)');
  // le Salvateur protège le villageois devant son entrée
  const [ex, ez] = G.pointEntree(vil);
  await G.aller(bot(salva), ex, ez);
  await lever(bot(salva), 'shield', 6500);
  check(/Tu protèges la maison de/.test(bot(salva).inbox.join(' ')), 'LG4-9 bouclier levé 5 s devant une entrée : maison protégée', G.depuis(bot(salva), bot(salva).inbox.length - 2));
  // la Voyante regarde le loup dans sa longue-vue
  await G.tenir(bot(loup), 'iron_sword');
  await G.aller(bot(voy), G.MAISONS[loup][0] + 6, G.MAISONS[loup][1]);
  await sleep(800);
  const el = G.entite(bot(voy), loup);
  if (el) await bot(voy).lookAt(el.position.offset(0, 1.3, 0), true);
  await lever(bot(voy), 'spyglass', 6500);
  check(/Dans ta longue-vue : .* est du camp des loups/.test(bot(voy).inbox.join(' ').replace(new RegExp(loup), loup)) && new RegExp(loup).test(G.depuis(bot(voy), bot(voy).inbox.length - 2)),
    'LG4-10 longue-vue 5 s sur le loup : « du camp des loups » (Normal : le camp)', G.depuis(bot(voy), bot(voy).inbox.length - 2));
  await G.chezSoi(voy);
  // le loup griffe le villageois chez lui (protégé)
  await frapper(bot(loup), vil);
  check(/a griffé/.test(G.depuis(bot(loup), bot(loup).inbox.length - 2)), 'LG4-11 griffes la nuit : la victime est griffée (sans dégât)', G.depuis(bot(loup), bot(loup).inbox.length - 2));
  check(!/griff/.test(bot(vil).inbox.join(' ')), 'LG4-12 la victime n\'en sait rien');
  await G.chezSoi(loup);
  const nS = bot(sorc).inbox.length;
  await G.temps(21501, 2500);
  check(new RegExp('les loups ont griffé ' + vil).test(G.depuis(bot(sorc), nS)), 'LG4-13 21 500 : la Sorcière apprend qui est griffé', G.depuis(bot(sorc), nS));
  n0 = bot(vil).inbox.length;
  await G.temps(23001, 1500);
  await G.temps(0, 3500);
  check(/Personne n'est mort cette nuit/.test(G.depuis(bot(vil), n0)), 'LG4-14 aube : griffe protégée par le Salvateur → nuit calme', G.depuis(bot(vil), n0));
  check(!/night_vision/.test(L.rcon(`data get entity ${loup} active_effects`)), 'LG4-15 la vision de nuit du loup a disparu à l\'aube');
  // jour 2 : vote blanc à la mairie
  for (const n of NOMS) await G.aLaMairie(n, NOMS.indexOf(n) * 2 - 5, 3);
  await G.temps(9601, 3000);
  await voterTous(Object.fromEntries(NOMS.map((n) => [n, 'Voter blanc'])));
  n0 = bot(vil).inbox.length;
  await G.temps(10801, 2500);
  check(/n'élimine personne/.test(G.depuis(bot(vil), n0)), 'LG4-16 jour 2 : blanc en tête, personne n\'est éliminé', G.depuis(bot(vil), n0));
  // nuit 2 : le Salvateur ne peut pas protéger le même ; la Sorcière sauve la victime
  for (const n of NOMS) await G.chezSoi(n);
  await G.temps(13001, 2500);
  await G.aller(bot(salva), ex, ez);
  const nAb = bot(salva).actionBars.length;
  await lever(bot(salva), 'shield', 6000);
  check(/Pas la même personne deux nuits de suite/.test(bot(salva).actionBars.slice(nAb).join(' ')) && !/Tu protèges/.test(G.depuis(bot(salva), bot(salva).inbox.length - 1)),
    'LG4-17 le Salvateur ne protège pas la même maison deux nuits de suite', bot(salva).actionBars.slice(nAb).slice(-1).join(''));
  await G.chezSoi(salva);
  await frapper(bot(loup), vil);
  await G.chezSoi(loup);
  await G.temps(21501, 2500);
  await G.chezSoi(sorc);
  const potionsAvant = G.objets(bot(sorc)).filter((x) => x === 'potion').length;
  await G.tenir(bot(sorc), 'potion');
  // la potion de vie est la première potion donnée ; on cherche celle qui sauve
  let sauve = false;
  for (const it of bot(sorc).inventory.items().filter((i) => i.name === 'potion')) {
    await bot(sorc).equip(it, 'hand'); await sleep(300);
    bot(sorc).activateItem(); await sleep(800); bot(sorc).deactivateItem();
    if (/potion de vie/.test(G.depuis(bot(sorc), bot(sorc).inbox.length - 1))) { sauve = true; break }
  }
  check(sauve, 'LG4-18 potion de vie chez elle, à l\'heure de la Sorcière : la victime sera sauvée', G.depuis(bot(sorc), bot(sorc).inbox.length - 1));
  n0 = bot(vil).inbox.length;
  await G.temps(23001, 1500);
  await G.temps(0, 3500);
  check(/Personne n'est mort cette nuit/.test(G.depuis(bot(vil), n0)), 'LG4-19 aube : sauvé par la Sorcière', G.depuis(bot(vil), n0));
  check(G.objets(bot(sorc)).filter((x) => x === 'potion').length === potionsAvant - 1, 'LG4-20 la potion de vie bue disparaît de l\'inventaire', G.objets(bot(sorc)).join(','));
  // nuit 3 : le Chasseur est griffé ; à l'aube il meurt, tire sur le loup → le village gagne
  await G.temps(13001, 2500);
  await G.chezSoi(chass);
  await frapper(bot(loup), chass);
  await G.chezSoi(loup);
  await G.temps(23001, 1500);
  n0 = bot(vil).inbox.length;
  await G.temps(0, 3500);
  check(new RegExp(chass + ' est mort \\(dévoré par les loups\\)\\. C\'était le Chasseur').test(G.depuis(bot(vil), n0)), 'LG4-21 aube : le Chasseur est mort, sa carte est retournée', G.depuis(bot(vil), n0));
  const nomTombe = L.rcon('data get entity @e[type=minecraft:text_display,tag=leqg_lg_tombe,limit=1] text.extra[2]');
  check(tombes() >= 1 && /Ici repose/.test(texteTombe()) && new RegExp(chass).test(nomTombe), 'LG4-22 tombe décor (entités d\'affichage) avec l\'épitaphe', nomTombe.slice(0, 200));
  const [cx, cz] = G.pointEntree(chass);
  check(/passed/.test(L.rcon(`execute if entity @e[type=minecraft:block_display,tag=leqg_lg_tombe,x=${cx - 3},y=-64,z=${cz - 3},dx=6,dy=400,dz=6]`)), 'LG4-23 la tombe est devant son entrée', '');
  await sleep(1000);
  check(!G.entite(bot(vil), chass) || !bot(vil).players[chass], 'LG4-24 le mort est caché aux vivants de la partie', '');
  check(/dernier tir/.test(G.depuis(bot(vil), n0)) && bot(chass).currentWindow, 'LG4-25 le Chasseur a un dernier tir (menu ouvert, arc gardé)', G.objetsJeu(bot(chass)).join(','));
  check(JSON.stringify(G.objetsJeu(bot(chass))) === JSON.stringify(['bow']), 'LG4-26 le mort ne garde que son arc le temps de tirer', G.objetsJeu(bot(chass)).join(','));
  n0 = bot(vil).inbox.length;
  const ok = await G.cliquer(bot(chass), loup);
  await sleep(2500);
  const fin = G.depuis(bot(vil), n0);
  check(ok && new RegExp('Le Chasseur ' + chass + ' tire sur ' + loup).test(fin), 'LG4-27 le Chasseur tire sur le loup', fin.slice(0, 300));
  check(/Le village a gagné/.test(fin), 'LG4-28 le dernier loup est mort : le village gagne', fin.slice(0, 400));
  await sleep(1500);
  check(tombes() === 0, 'LG4-29 fin : les tombes décor sont retirées', String(tombes()));
  check(NOMS.every((n) => G.objetsJeu(bot(n)).length === 0), 'LG4-30 fin : plus aucun objet du jeu');
  check(bot(vil).players[chass] && bot(vil).players[chass].entity, 'LG4-31 fin : le mort redevient visible');
  check(/Rôles : /.test(G.log(DIR)) && !/Rôles : /.test(G.log(DIR).split('Partie lancée')[1].split('Fin de la partie')[0]), 'LG4-32 les rôles n\'entrent dans le journal qu\'à la fin');

  // ════════ Partie 2 : amoureux, potion de mort, chagrin, victoire des loups ════════
  const Q = ['LgAlex', 'LgBea', 'LgCam', 'LgDan'];
  for (const n of ['LgEli', 'LgFlo']) { bot(n).quit() }
  await sleep(1000);
  await G.temps(1000, 1500);
  const r2 = (await G.lancer('LgAlex', Q, ['loup-garou', 'cupidon', 'sorciere', 'villageois'])).roles;
  const [l2] = G.qui(r2, /Loup/); const [cup] = G.qui(r2, /Cupidon/); const [s2] = G.qui(r2, /Sorcière/); const [v2] = G.qui(r2, /Villageois/);
  check(l2 && cup && s2 && v2, 'LG4-33 partie 2 lancée (Loup, Cupidon, Sorcière, Villageois)', JSON.stringify(r2));
  check(G.objetsJeu(bot(cup)).includes('heart_of_the_sea'), 'LG4-34 Cupidon reçoit son cœur');
  await G.tenir(bot(cup), 'heart_of_the_sea');
  for (const amoureux of [s2, v2]) {
    await G.aller(bot(amoureux), G.mairie()[0] + 5, G.mairie()[1] + 5);
    await G.aller(bot(cup), G.mairie()[0] + 6.5, G.mairie()[1] + 5.5);
    await sleep(700);
    const e = G.entite(bot(cup), amoureux);
    if (e) { await bot(cup).lookAt(e.position.offset(0, 1.2, 0), true); try { await bot(cup).activateEntityAt(e, e.position.offset(0, 1, 0)) } catch (x) { } }
    await sleep(1000);
    await G.chezSoi(amoureux);
  }
  check(/sont amoureux/.test(bot(cup).inbox.join(' ')), 'LG4-35 Cupidon touche deux joueurs avec son cœur : ils sont amoureux', G.depuis(bot(cup), bot(cup).inbox.length - 2));
  check(new RegExp('Tu es amoureux de ' + v2).test(bot(s2).inbox.join(' ')) && new RegExp('Tu es amoureux de ' + s2).test(bot(v2).inbox.join(' ')), 'LG4-36 chaque amoureux apprend en secret le nom de l\'autre');
  await sleep(1500);
  check(!G.objetsJeu(bot(cup)).includes('heart_of_the_sea'), 'LG4-37 le cœur de Cupidon disparaît une fois les amoureux liés', G.objetsJeu(bot(cup)).join(','));
  await G.temps(9601, 1500); await G.temps(10801, 1500); // pas de vote pour le Maire : personne à la mairie
  await G.temps(13001, 2500);
  // la Sorcière lance sa potion de mort sur Cupidon (visé à moins de 8 blocs)
  await G.aller(bot(cup), G.MAISONS[cup][0] + 1, G.MAISONS[cup][1]);
  await G.aller(bot(s2), G.MAISONS[cup][0] + 5, G.MAISONS[cup][1]);
  await sleep(800);
  const ec = G.entite(bot(s2), cup);
  if (ec) await bot(s2).lookAt(ec.position.offset(0, 1.2, 0), true);
  let poison = false;
  for (const it of bot(s2).inventory.items().filter((i) => i.name === 'potion')) {
    await bot(s2).equip(it, 'hand'); await sleep(300);
    if (ec) await bot(s2).lookAt(ec.position.offset(0, 1.2, 0), true);
    bot(s2).activateItem(); await sleep(800); bot(s2).deactivateItem();
    if (/potion de mort atteint/.test(G.depuis(bot(s2), bot(s2).inbox.length - 1))) { poison = true; break }
  }
  check(poison, 'LG4-38 potion de mort lancée sur un joueur visé', G.depuis(bot(s2), bot(s2).inbox.length - 1));
  await G.chezSoi(s2); await G.chezSoi(cup);
  await G.tenir(bot(l2), 'iron_sword');
  await frapper(bot(l2), v2);
  await G.chezSoi(l2);
  await G.temps(23001, 1500);
  n0 = bot(l2).inbox.length;
  await G.temps(0, 4000);
  // un Maire mort désigne son successeur (30 s) avant que la victoire ne soit vérifiée
  await waitFor(() => /Fin de la partie/.test(G.depuis(bot(l2), n0)), 40000, 500);
  const aube = G.depuis(bot(l2), n0);
  check(new RegExp(v2 + ' est mort \\(dévoré par les loups\\)').test(aube) && new RegExp(s2 + ' est mort \\(mort de chagrin\\)').test(aube)
    && new RegExp(cup + ' est mort \\(empoisonné par la Sorcière\\)').test(aube), 'LG4-39 aube : griffe, chagrin de l\'amoureuse, potion de mort', aube.slice(0, 400));
  check(/Les loups ont gagné/.test(aube), 'LG4-40 il ne reste qu\'un loup : les loups gagnent', aube.slice(-200));
  await sleep(1500);
  check(tombes() === 0 && Q.every((n) => G.objetsJeu(bot(n)).length === 0), 'LG4-41 fin : tombes et objets retirés');
  // compteurs du QG pour le récap du dimanche (2.5.3) : dévorations de la meute, dévoré dès la première nuit
  const cpt = (n) => { try { return JSON.parse(require('fs').readFileSync(require('path').join(DIR, 'plugins/LEQG/stats/compteurs', bot(n).player.uuid + '.json'), 'utf8')) } catch (e) { return {} } };
  const tout = (o) => JSON.stringify(o);
  await waitFor(() => /lg\.devorations/.test(tout(cpt(l2))), 75000, 2000); // fichiers écrits chaque minute
  check(/"lg\.devorations":\s*\d/.test(tout(cpt(l2))) && /"lg\.premiere-nuit":\s*1/.test(tout(cpt(v2)))
    && !/"lg\.premiere-nuit"/.test(tout(cpt(cup))) && !/"lg\.devorations"/.test(tout(cpt(v2))),
  'LG4-41b compteurs : lg.devorations pour le loup, lg.premiere-nuit pour le dévoré de la 1re nuit (pas pour l\'empoisonné)',
  `${l2}: ${tout(cpt(l2)).slice(0, 200)} / ${v2}: ${tout(cpt(v2)).slice(0, 200)}`);

  // ════════ Partie 3 : la Petite Fille tend l'oreille ════════
  await G.temps(1000, 1500);
  const r3 = (await G.lancer('LgAlex', Q, ['loup-garou', 'petite-fille', 'villageois', 'villageois'])).roles;
  const [l3] = G.qui(r3, /Loup/); const [pf] = G.qui(r3, /Petite Fille/);
  check(l3 && pf, 'LG4-42 partie 3 lancée (Loup, Petite Fille, 2 Villageois)', JSON.stringify(r3));
  for (const n of Q) await G.chezSoi(n);
  await G.temps(13001, 2500);
  // dehors, accroupie et immobile 10 s, un loup à une vingtaine de blocs
  const [px, pz] = G.MAISONS[pf];
  await G.aller(bot(pf), px + 14, pz + 14);
  await G.aller(bot(l3), px + 14, pz + 34);
  bot(pf).setControlState('sneak', true);
  await sleep(11500);
  check(/Tu entends un loup/.test(bot(pf).inbox.join(' ')) && /au sud|au nord|à l'est|à l'ouest/.test(G.depuis(bot(pf), bot(pf).inbox.length - 1)),
    'LG4-43 Petite Fille : accroupie 10 s dehors, elle entend un loup (direction et distance)', G.depuis(bot(pf), bot(pf).inbox.length - 1));
  bot(pf).setControlState('sneak', false);
  await sleep(500);
  check(!/espionne/.test(bot(l3).inbox.join(' ')), 'LG4-44 le loup, loin, ne l\'a pas repérée');
  await G.temps(23001, 1500); await G.temps(0, 3000);
  // nuit suivante : le loup passe tout près pendant qu'elle écoute → la meute est prévenue
  await G.temps(13001, 2500);
  await G.aller(bot(pf), px + 14, pz + 14);
  await G.aller(bot(l3), px + 14, pz + 19);
  bot(pf).setControlState('sneak', true);
  await sleep(3000);
  bot(pf).setControlState('sneak', false);
  check(/Quelqu'un vous espionne/.test(bot(l3).inbox.join(' ')), 'LG4-45 un loup à moins de 8 blocs : « Quelqu\'un vous espionne »', G.depuis(bot(l3), bot(l3).inbox.length - 1));
  L.rcon('leqg lg arreter');
  await sleep(2000);
  check(Q.every((n) => G.objetsJeu(bot(n)).length === 0), 'LG4-46 fin de la partie 3 : objets retirés');
  check(G.erreurs(DIR).length === 0, 'LG4-47 aucune erreur dans le journal', G.erreurs(DIR).slice(0, 2).join(' | '));
  for (const n of Q) bot(n).quit();
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
