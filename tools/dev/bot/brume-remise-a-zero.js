// Remise à zéro et Nether (module brume) : entre « leqg reset confirmer » et le redémarrage, rien ne bouge.
//   node brume-remise-a-zero.js avant : chapitre 4 (bordure posée) et un portail allumé, « leqg reset confirmer », puis :
//        bordure du Nether inchangée, Nether scellé (le portail allumé ne mène nulle part, le briquet n'en crée pas),
//        « suspendue (remise à zéro en attente) » partout (leqg brume info, diag, console, /lueur, /brume, carte), les
//        chiffres de « leqg brume info » dits déjà ceux de la nouvelle partie, les sous-commandes « leqg brume » qui
//        changeraient la partie refusées.
//   (redémarrer le serveur)
//   node brume-remise-a-zero.js apres : chapitre 1, Nether scellé, ancienne bordure toujours là et reprise par la
//        nouvelle partie (« leqg brume nether » : « bordure de la partie précédente reprise »), « leqg brume off » la
//        retire (Brume dissipée avant le chapitre 4), « leqg brume on » ne la remet pas, puis
//        « leqg chapitre 4 silencieux » : bordure recalculée et posée, portails de nouveau possibles, sans annonce.
// Variables : PORT, RCON (voir brume-lib.js), SERVER_LOG=<dossier>/server.log (console), STATE (fichier d'état).
const fs = require('fs');
const path = require('path');
const L = require('./brume-lib');
const { rcon, check, summary, serverDim, createBot, waitSpawn, waitFor, sleep, Vec3 } = L;

const NAME = process.env.BOT || 'BotRaz';
const phase = process.argv[2] || 'avant';
const STATE = process.env.STATE || path.join(process.env.TMPDIR || '/tmp', 'brume-remise-a-zero-etat.json');
const MAX = 59999968; // bordure vanilla : « pas de bordure »
let bot;
const saw = (re) => bot.inbox.some((m) => re.test(m));
const clearMsgs = () => { bot.inbox.length = 0; bot.actionBars.length = 0 };
const last = (n = 3) => bot.inbox.slice(-n).join(' | ');

function border () {
  const out = rcon('execute in minecraft:the_nether run worldborder get');
  const m = out.match(/currently (\d+) block/);
  return m ? parseInt(m[1]) : null;
}

/** Portail de surface dans un chunk libre voisin du Sanctuaire (comme brume-portails.js). */
function geometry () {
  const info = rcon('leqg sanctuaire info');
  const m = info.match(/centre (-?\d+) (-?\d+) (-?\d+)/);
  if (!m) throw new Error('Sanctuaire introuvable : ' + info);
  const [cx, cy, cz] = m.slice(1).map(Number);
  return { px: cx + 14, pz: cz - 16, y: cy + 1 };
}

function frame (G) {
  rcon(`fill ${G.px - 4} ${G.y - 1} ${G.pz - 4} ${G.px + 5} ${G.y - 1} ${G.pz + 4} minecraft:obsidian`,
    `fill ${G.px - 4} ${G.y} ${G.pz - 4} ${G.px + 5} ${G.y + 6} ${G.pz + 4} minecraft:air`,
    `fill ${G.px - 1} ${G.y} ${G.pz} ${G.px + 2} ${G.y + 4} ${G.pz} minecraft:obsidian`,
    `fill ${G.px} ${G.y + 1} ${G.pz} ${G.px + 1} ${G.y + 3} ${G.pz} minecraft:air`);
}

const portalLit = (G) => /passed/i.test(rcon(`execute if block ${G.px} ${G.y + 1} ${G.pz} minecraft:nether_portal`));
const emptyFrame = (G) => rcon(`fill ${G.px} ${G.y + 1} ${G.pz} ${G.px + 1} ${G.y + 3} ${G.pz} minecraft:air`);

/** Le joueur allume le cadre au briquet (2 blocs au sud, face au nord). @return {fire, portal} */
async function lightWithFlint (G) {
  rcon(`clear ${NAME} minecraft:flint_and_steel`, `give ${NAME} minecraft:flint_and_steel 1`, `give ${NAME} minecraft:torch 2`);
  await sleep(800);
  rcon(`tp ${NAME} ${G.px + 0.5} ${G.y} ${G.pz + 2.5} 180 30`);
  await sleep(1200);
  await bot.equip(bot.inventory.items().find((i) => i.name === 'torch'), 'hand');
  try { await bot.activateBlock(bot.blockAt(new Vec3(G.px - 2, G.y - 1, G.pz + 2)), new Vec3(0, 1, 0)) } catch (e) { /* échauffement */ }
  await sleep(600);
  await bot.equip(bot.inventory.items().find((i) => i.name === 'flint_and_steel'), 'hand');
  let fire = false;
  for (let attempt = 0; attempt < 5 && !fire; attempt++) {
    try { await bot.activateBlock(bot.blockAt(new Vec3(G.px, G.y, G.pz)), new Vec3(0, 1, 0)) } catch (e) { /* réessai */ }
    await sleep(1000);
    fire = /passed/i.test(rcon(`execute if block ${G.px} ${G.y + 1} ${G.pz} minecraft:fire`));
    if (portalLit(G)) return { fire: true, portal: true };
  }
  return { fire, portal: portalLit(G) };
}

async function commandAnswer (cmd, ms = 1500) {
  clearMsgs();
  bot.chat(cmd);
  await sleep(ms);
  return bot.inbox.join(' | ');
}

function logSinceReset () {
  const file = process.env.SERVER_LOG;
  if (!file || !fs.existsSync(file)) return null;
  const lines = fs.readFileSync(file, 'utf8').split('\n');
  let i = lines.length - 1;
  while (i >= 0 && !/Partie remise à zéro par/.test(lines[i])) i--;
  return i < 0 ? null : lines.slice(i);
}

async function avant () {
  const G = geometry();
  const chapter = parseInt((rcon('leqg info').match(/Chapitre : (\d)/) || [])[1] || '1');
  if (chapter < 4) {
    rcon('leqg chapitre 4 silencieux');
    await sleep(1500);
  }
  const b0 = border();
  check('chapitre 4 : bordure du Nether posée', b0 !== null && b0 < MAX, `${b0} blocs`);
  frame(G);
  rcon(`setblock ${G.px} ${G.y + 1} ${G.pz} minecraft:fire`);
  await sleep(800);
  check('chapitre 4 (témoin) : un portail s\'allume', portalLit(G));

  const reset = rcon('leqg reset confirmer');
  check('réponse de la remise à zéro : le Nether est scellé, sa bordure reste', /le Nether est scellé/.test(reset)
    && /la bordure du Nether/.test(reset), reset.replace(/\n/g, ' | ').slice(0, 400));
  await sleep(3000); // la vérification périodique de la Brume voit le changement d'état
  const b1 = border();
  check('remise à zéro : bordure du Nether inchangée', b1 === b0, `${b0} → ${b1}`);
  const info = rcon('leqg brume info');
  const infoLine = (re) => (info.split('\n').find((l) => re.test(l)) || '').trim();
  check('leqg brume info : « suspendue (remise à zéro en attente) »', /État : suspendue \(remise à zéro en attente\)/.test(info), infoLine(/État :/));
  check('leqg brume info : chunks libérés, frontière et Lueurs dits « déjà ceux de la nouvelle partie »',
    /Partie remise à zéro : chunks libérés, frontière et Lueurs ci-dessous sont déjà ceux de la nouvelle partie, qui commence au redémarrage du serveur\./.test(info),
    infoLine(/Partie remise à zéro/));
  check('leqg brume info : Nether scellé jusqu\'au redémarrage', /Nether : scellé jusqu'au redémarrage/.test(info), infoLine(/Nether :/));
  check('leqg info : Brume « suspendue »', /Brume : suspendue/.test(rcon('leqg info')));
  const diag = rcon('leqg diag brume');
  check('leqg diag brume : Nether scellé, bordure gardée', /Nether scellé jusqu'au redémarrage/.test(diag) && /bordure gardée/.test(diag),
    (diag.split('\n').find((l) => /Nether/.test(l)) || '').trim());
  const log = logSinceReset();
  if (log) {
    check('console : « Brume suspendue (remise à zéro en attente) », bordure gardée', log.some((l) => /\[brume\] Brume suspendue \(remise à zéro en attente\) : la bordure du Nether reste à \d+ blocs/.test(l)),
      (log.find((l) => /\[brume\]/.test(l)) || '').trim());
    check('console : pas de « bordure du Nether retirée »', !log.some((l) => /bordure du Nether retirée/.test(l)));
  } else {
    console.log('(SERVER_LOG absent : console non vérifiée)');
  }

  // le portail déjà allumé ne mène plus au Nether
  clearMsgs();
  rcon(`tp ${NAME} ${G.px + 0.5} ${G.y + 1} ${G.pz + 0.5}`);
  const went = await waitFor(() => serverDim(NAME) === 'minecraft:the_nether', 9000, 500);
  check('le portail déjà allumé ne mène nulle part', !went, serverDim(NAME));
  check('message en entrant dans le portail', saw(/pas encore assez fort/), last());
  rcon(`tp ${NAME} ${G.px + 0.5} ${G.y} ${G.pz + 2.5}`);
  emptyFrame(G);
  await sleep(4000); // délai anti-spam du message
  clearMsgs();
  const lit = await lightWithFlint(G);
  check('briquet du joueur : pas de portail', lit.fire && !lit.portal, JSON.stringify(lit));
  check('message « Le Cœur n\'est pas encore assez fort »', saw(/pas encore assez fort/), last());
  emptyFrame(G);
  rcon(`setblock ${G.px} ${G.y + 1} ${G.pz} minecraft:fire`);
  await sleep(800);
  check('feu posé dans le cadre : pas de portail', !portalLit(G));
  emptyFrame(G);

  // ce que lisent les joueurs
  let out = await commandAnswer('/lueur');
  check('/lueur : « La Brume est suspendue »', /La Brume est suspendue/.test(out) && !/dissipée/.test(out), out);
  out = await commandAnswer('/brume', 2000);
  check('/brume : la carte ne s\'ouvre pas, « suspendue »', /La Brume est suspendue/.test(out) && !bot.currentWindow, out);
  if (bot.currentWindow) bot.closeWindow(bot.currentWindow);
  out = await commandAnswer('/brume info');
  check('/brume info : « suspendue », pas « dissipée »', /La Brume est suspendue/.test(out) && !/dissipée|libre !/.test(out), out);

  // commandes d'admin qui changeraient la partie
  for (const cmd of ['leqg brume off', 'leqg brume on', 'leqg brume liberer 0 0', 'leqg brume nether agrandir 64', 'leqg brume nether recalculer']) {
    const r = rcon(cmd);
    check(`refusé pendant la remise à zéro : ${cmd}`, /redémarre d'abord le serveur/.test(r), r.trim().slice(0, 140));
  }
  check('leqg brume nether (lecture) reste permis', /scellé jusqu'au redémarrage/.test(rcon('leqg brume nether')));
  const b2 = border();
  check('bordure toujours inchangée', b2 === b0, `${b0} → ${b2}`);
  fs.writeFileSync(STATE, JSON.stringify({ G, border: b0 }));
}

async function apres () {
  const { G, border: b0 } = JSON.parse(fs.readFileSync(STATE, 'utf8'));
  const info = rcon('leqg info');
  check('nouvelle partie : chapitre 1, Brume active', /Chapitre : 1/.test(info) && /Brume : active/.test(info), info.split('\n').slice(1, 3).join(' / '));
  const n = rcon('leqg brume nether');
  check('Nether scellé jusqu\'au chapitre 4, ancienne bordure reprise par la nouvelle partie',
    /scellé \(chapitre < 4\)/.test(n) && /bordure de la partie précédente reprise/.test(n), n.trim());
  const b1 = border();
  check('l\'ancienne bordure reste dans le monde (comme annoncé)', b1 === b0, `${b0} → ${b1}`);
  const log = process.env.SERVER_LOG && fs.existsSync(process.env.SERVER_LOG) ? fs.readFileSync(process.env.SERVER_LOG, 'utf8') : null;
  if (log) {
    check('console : « Bordure du Nether d\'une partie précédente … reprise par la nouvelle partie »',
      /Bordure du Nether d'une partie précédente \(\d+ blocs\) : reprise par la nouvelle partie/.test(log));
  }
  frame(G);
  await sleep(500);
  clearMsgs();
  const lit = await lightWithFlint(G);
  check('chapitre 1 : briquet du joueur → pas de portail', lit.fire && !lit.portal, JSON.stringify(lit));
  check('message « Le Cœur n\'est pas encore assez fort »', saw(/pas encore assez fort/), last());
  emptyFrame(G);

  // la nouvelle partie possède l'ancienne bordure : la Brume dissipée avant son chapitre 4 la retire
  rcon('leqg brume off');
  await sleep(1500);
  check('« leqg brume off » au chapitre 1 : l\'ancienne bordure est retirée', border() === MAX, `${b0} → ${border()}`);
  check('leqg brume nether : « pas de bordure LEQG »', /pas de bordure LEQG/.test(rcon('leqg brume nether')));
  rcon('leqg brume on');
  await sleep(1500);
  check('« leqg brume on » au chapitre 1 : pas de bordure remise (Nether scellé)', border() === MAX && /scellé \(chapitre < 4\)/.test(rcon('leqg brume nether')), `${border()}`);

  // une autre taille que celle que la nouvelle partie va calculer : prouve que le chapitre 4 repose SA bordure
  rcon(`execute in minecraft:the_nether run worldborder set ${b0 + 200}`);
  clearMsgs();
  rcon('leqg chapitre 4 silencieux');
  await sleep(2000);
  const n4 = rcon('leqg brume nether');
  const size = parseInt((n4.match(/bordure (\d+) blocs/) || [])[1] || '0');
  check('chapitre 4 (silencieux) : Nether ouvert, bordure recalculée', /ouvert/.test(n4) && size > 0, n4.trim());
  check('la bordure du Nether est posée par la nouvelle partie', border() === size && size !== b0 + 200, `${border()} / ${size}`);
  rcon(`setblock ${G.px} ${G.y + 1} ${G.pz} minecraft:fire`);
  await sleep(800);
  check('chapitre 4 : un portail s\'allume de nouveau', portalLit(G));
  await sleep(16000); // au-delà du récit d'un chapitre : aucune annonce pour un changement silencieux
  check('« silencieux » : pas d\'annonce d\'ouverture du Nether', !saw(/Terres Brûlées s'éveillent/), last());
  rcon(`fill ${G.px - 1} ${G.y} ${G.pz} ${G.px + 2} ${G.y + 4} ${G.pz} minecraft:air`);
}

(async () => {
  bot = createBot(NAME);
  await waitSpawn(bot);
  // pas de monstres pendant le test : la nuit, les flèches d'un squelette repoussaient le bot hors du portail avant
  // les 4 s du passage, et le message « pas encore assez fort » n'arrivait pas
  rcon('difficulty peaceful', `gamemode survival ${NAME}`, `effect give ${NAME} minecraft:resistance infinite 255 true`,
    `effect give ${NAME} minecraft:saturation infinite 255 true`, `effect give ${NAME} minecraft:fire_resistance infinite 255 true`,
    `clear ${NAME}`);
  await sleep(3000);
  if (phase === 'avant') await avant(); else await apres();
  rcon('difficulty normal');
  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2) });
