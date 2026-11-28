// Progrès (advancements) des joueurs gardés à l'arrêt du serveur et aux rechargements (LEQG et GravesX).
//
// Le défaut corrigé : dans Paper 26.3, ajouter ou retirer une recette fait relire DEPUIS LE DISQUE les progrès de chaque
// joueur connecté. LEQG (recette du talkie-walkie) et GravesX (recette du « Grave Token ») le faisaient à l'arrêt et à
// chaque rechargement : les progrès gagnés depuis la dernière sauvegarde des joueurs (≈ 5 min) étaient perdus, puis
// annoncés de nouveau à la connexion suivante.
//
// Usage : node arret-progres.js <port-jeu> <port-rcon> <dossier-serveur> <phase>
//   (serveur lancé par tools/dev/start-test-server.sh <dossier> <port> <rcon> <jar> --fresh --prod : GravesX et
//    Simple Voice Chat avec les réglages du pack, ViaVersion pour les bots ; mot de passe RCON « test »)
// Phases :
//   arret   : le bot Progres1 (et Progres2 avec DEUX=1) gagne « Diamants ! » (diamant donné par RCON ; Progres2 gagne
//             aussi « Le fer, c'est le pied » avec un lingot de fer), puis « stop » par RCON 3 s plus tard : chaque bot
//             reçoit l'au revoir de LEQG en français (événement « kicked »), et une fois le serveur arrêté, son fichier
//             world/players/advancements/<uuid>.json contient ces progrès. Le journal (<dossier>/server.log) montre
//             l'ordre de l'arrêt (déconnexion traitée après « Saving players »).
//   → relancer le serveur sur le même dossier (start-test-server.sh … sans --fresh), puis :
//   retour  : les mêmes bots se reconnectent : progrès toujours acquis (RCON) et rien d'annoncé de nouveau (chat du bot
//             et nouveau server.log).
//   reload  : Progres1 gagne « Diamants ! », puis « leqg reload » avec voix.yml inchangé, puis avec la recette du
//             talkie changée (P: "#minecraft:planks" → P: OAK_PLANKS dans <dossier>/plugins/LEQG/voix.yml : la planche
//             de chêne seulement), puis voix.yml remis d'origine : le progrès tient après chaque rechargement, et le
//             talkie se fabrique à l'établi avec la recette en place (un bâton au-dessus d'une planche de sapin avec
//             le tag, de chêne seulement avec OAK_PLANKS).
//   graves  : Progres1 gagne « Diamants ! », puis « graves reload » (rechargement de GravesX) : le progrès tient ; et
//             aucune recette de jeton de tombe (8 lingots d'or + 1 émeraude ne donnent rien).
// Dernière ligne : « VERDICT : OK (n/n) » ou « VERDICT : ÉCHEC (k/n) » (code de sortie 0 / 1).
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const mineflayer = require('mineflayer');
const { rcon } = require('./rcon-client');

const PORT = parseInt(process.argv[2] || '25690');
const RCON_PORT = parseInt(process.argv[3] || '25790');
const DIR = process.argv[4];
const PHASE = process.argv[5] || 'arret';
const DEUX = process.env.DEUX === '1';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const results = [];
function check(ok, label, detail = '') {
  results.push({ ok, label });
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${label}${detail ? ' — ' + detail : ''}`);
  return ok;
}
function verdict() {
  const failed = results.filter((r) => !r.ok).length;
  console.log(`VERDICT : ${failed ? 'ÉCHEC' : 'OK'} (${results.length - failed}/${results.length})`);
  process.exit(failed ? 1 : 0);
}

const DIAMANT = 'minecraft:story/mine_diamond';
const FER = 'minecraft:story/smelt_iron';
const BOTS = DEUX ? [{ name: 'Progres1', gains: [DIAMANT] }, { name: 'Progres2', gains: [DIAMANT, FER] }]
  : [{ name: 'Progres1', gains: [DIAMANT] }];
const GIVE = { [DIAMANT]: 'minecraft:diamond', [FER]: 'minecraft:iron_ingot' };

/** UUID d'un joueur hors ligne (comme le serveur : UUID v3 de « OfflinePlayer:<pseudo> »). */
function offlineUuid(name) {
  const b = crypto.createHash('md5').update('OfflinePlayer:' + name, 'utf8').digest();
  b[6] = (b[6] & 0x0f) | 0x30;
  b[8] = (b[8] & 0x3f) | 0x80;
  const h = b.toString('hex');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

function advancementsFile(name) {
  for (const sub of ['world/players/advancements', 'world/advancements']) {
    const f = path.join(DIR, sub, offlineUuid(name) + '.json');
    if (fs.existsSync(f)) return f;
  }
  return null;
}

/** Texte d'un composant de chat reçu par mineflayer (chaîne JSON, objet ou NBT simplifié). */
function flat(v) {
  if (v == null) return '';
  if (typeof v === 'string') {
    try { const j = JSON.parse(v); if (j && typeof j === 'object') return flat(j); } catch (e) { /* texte brut */ }
    return v;
  }
  if (Array.isArray(v)) return v.map(flat).join('');
  if (typeof v === 'object') {
    if ('type' in v && 'value' in v) return flat(v.value);
    let s = '';
    for (const k of ['', 'text', 'translate']) if (k in v) s += flat(v[k]);
    if (v.extra) s += flat(v.extra);
    return s;
  }
  return String(v);
}

function connect(name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: '1.20.4', auth: 'offline' });
  bot.inbox = [];
  bot.kickReason = null;
  bot.on('messagestr', (m) => { bot.inbox.push(m); if (process.env.VERBOSE) console.log(`   [${name}] ${m}`); });
  bot.on('kicked', (r) => { bot.kickReason = flat(r); console.log(`KICKED ${name} : ${JSON.stringify(bot.kickReason)}`); });
  bot.on('error', (e) => console.log(`ERROR ${name} : ${e.message}`));
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => reject(new Error(`${name} : pas de spawn`)), 30000);
    bot.once('spawn', () => { clearTimeout(t); resolve(bot); });
    bot.once('kicked', () => { clearTimeout(t); reject(new Error(`${name} refusé : ${bot.kickReason}`)); });
  });
}

async function hasAdvancement(r, name, adv) {
  const out = await r.cmd(`execute if entity @a[name=${name},advancements={${adv}=true}]`);
  return /Test passed/.test(out);
}

/**
 * Fait gagner les progrès [[pseudo, progrès]…] en partant de progrès NON acquis, sur le disque aussi (relance du test
 * sur le même monde) : retrait de chacun, UN « save-all » (qui sauvegarde aussi les joueurs), puis les objets qui les
 * déclenchent, en attendant que le serveur note chacun (jusqu'à 5 s). Les progrès n'existent alors qu'en mémoire, comme
 * juste après les avoir gagnés en jouant. Rend la liste des progrès réellement gagnés (true/false, dans l'ordre).
 */
async function earn(r, pairs) {
  for (const [name, adv] of pairs) await r.cmd(`advancement revoke ${name} only ${adv}`);
  await r.cmd('save-all');
  await sleep(2500);
  const out = [];
  for (const [name, adv] of pairs) {
    await r.cmd(`give ${name} ${GIVE[adv]} 1`);
    let ok = false;
    for (let i = 0; i < 25 && !ok; i++) {
      ok = await hasAdvancement(r, name, adv);
      if (!ok) await sleep(200);
    }
    out.push(ok);
  }
  return out;
}

const ANNONCE = (name) => new RegExp(`${name} (has made the advancement|a réalisé le progrès|has completed the challenge)`);

// ── fabrication à l'établi (comme voice-radio.js) ──
function slotOf(win, itemName) {
  for (let i = win.inventoryStart; i < win.slots.length; i++) if (win.slots[i] && win.slots[i].name === itemName) return i;
  return -1;
}

/** Pose une grille (9 noms ou null, cases 1 à 9) dans un établi à côté du bot, lit le résultat puis referme. */
async function craftResult(bot, r, grid) {
  const p = bot.entity.position.floored();
  await r.cmd(`setblock ${p.x + 1} ${p.y} ${p.z} minecraft:crafting_table`);
  await sleep(800);
  const table = bot.blockAt(p.offset(1, 0, 0));
  if (!table || table.name !== 'crafting_table') return { error: 'établi non posé' };
  const opened = new Promise((res) => bot.once('windowOpen', res));
  await bot.lookAt(table.position.offset(0.5, 0.5, 0.5));
  await sleep(300);
  bot.activateBlock(table).catch(() => {});
  const win = await Promise.race([opened, sleep(4000).then(() => null)]);
  if (!win) return { error: 'établi pas ouvert' };
  await sleep(400);
  try {
    for (let i = 0; i < 9; i++) {
      if (!grid[i]) continue;
      const src = slotOf(win, grid[i]);
      if (src < 0) return { error: 'objet manquant : ' + grid[i] };
      await bot.clickWindow(src, 0, 0); // prendre la pile
      await bot.clickWindow(i + 1, 1, 0); // en poser un
      await bot.clickWindow(src, 0, 0); // reposer le reste
      await sleep(120);
    }
    await sleep(900);
    const res = win.slots[0];
    return { result: res ? res.name : null };
  } finally {
    bot.closeWindow(win); // la grille revient dans l'inventaire
    await sleep(800);
    await r.cmd(`setblock ${p.x + 1} ${p.y} ${p.z} minecraft:air`);
  }
}

// le talkie-walkie : un bâton (case 2) au-dessus d'une planche (case 5)
const TALKIE = (planche) => [null, 'stick', null, null, planche, null, null, null, null];
const JETON = ['gold_ingot', 'gold_ingot', 'gold_ingot', 'gold_ingot', 'emerald', 'gold_ingot', 'gold_ingot', 'gold_ingot', 'gold_ingot'];

async function giveTalkieParts(r, name) {
  for (const it of ['stick 2', 'spruce_planks 2', 'oak_planks 2']) {
    await r.cmd(`give ${name} minecraft:${it}`);
  }
  await sleep(600);
}

async function waitStopped(timeoutMs) {
  const pidFile = path.join(DIR, 'server.pid');
  const pid = fs.existsSync(pidFile) ? parseInt(fs.readFileSync(pidFile, 'utf8')) : null;
  const end = Date.now() + timeoutMs;
  while (Date.now() < end) {
    let alive = false;
    if (pid) { try { process.kill(pid, 0); alive = true; } catch (e) { alive = false; } }
    if (!alive) return true;
    await sleep(500);
  }
  return false;
}

function logLines() {
  const f = path.join(DIR, 'server.log');
  return fs.existsSync(f) ? fs.readFileSync(f, 'utf8').split('\n') : [];
}

// ════════════════════════════════════════════════════════════

async function phaseArret() {
  const r = await rcon(RCON_PORT, 'test');
  const bots = [];
  for (const b of BOTS) {
    bots.push(await connect(b.name));
    await sleep(1500);
  }
  await sleep(4000); // l'arrivée (messages de LEQG) se termine
  const pairs = [];
  for (const b of BOTS) {
    await r.cmd(`clear ${b.name}`);
    for (const adv of b.gains) pairs.push([b.name, adv]);
  }
  const won = await earn(r, pairs);
  pairs.forEach(([name, adv], i) => check(won[i], `${name} gagne ${adv} (RCON : Test passed)`));
  await sleep(3000); // « 3 s avant l'arrêt »
  console.log('→ stop (RCON)');
  r.cmd('stop').catch(() => {});
  await sleep(1500);
  r.close();
  check(await waitStopped(90000), 'serveur arrêté (processus terminé)');
  await sleep(500);
  for (let i = 0; i < BOTS.length; i++) {
    const reason = bots[i].kickReason || '';
    check(/Le serveur s'arrête pour le moment/.test(reason) && /Tu pourras revenir/.test(reason),
      `${BOTS[i].name} : au revoir de LEQG en français`, JSON.stringify(reason || '(aucun « kicked »)'));
    check(!/Server closed/.test(reason), `${BOTS[i].name} : pas de « Server closed » en anglais`, JSON.stringify(reason));
    const f = advancementsFile(BOTS[i].name);
    let json = null;
    try { json = f ? JSON.parse(fs.readFileSync(f, 'utf8')) : null; } catch (e) { /* illisible */ }
    for (const adv of BOTS[i].gains) {
      check(!!(json && json[adv] && json[adv].done === true), `${BOTS[i].name} : ${adv} enregistré à l'arrêt`,
        f ? `${path.relative(DIR, f)} (${fs.statSync(f).size} octets)` : 'fichier de progrès introuvable');
    }
  }
  // ordre de l'arrêt dans le journal (pour le rapport)
  const pat = /Stopping server|Disabling (GravesX|LEQG)|Unloading RecipeManager|Saving players|lost connection|has made the advancement|manual \(plugin-induced\) save/;
  console.log('JOURNAL (arrêt) :');
  for (const l of logLines().filter((x) => pat.test(x)).slice(-20)) console.log('   ' + l);
}

async function phaseRetour() {
  const r = await rcon(RCON_PORT, 'test');
  const bots = [];
  for (const b of BOTS) { bots.push(await connect(b.name)); await sleep(1500); }
  await sleep(7000); // l'inventaire est envoyé, les déclencheurs « inventaire changé » passent
  for (let i = 0; i < BOTS.length; i++) {
    for (const adv of BOTS[i].gains) {
      check(await hasAdvancement(r, BOTS[i].name, adv), `${BOTS[i].name} : ${adv} toujours acquis`);
    }
    const again = bots[i].inbox.filter((m) => ANNONCE(BOTS[i].name).test(m));
    check(again.length === 0, `${BOTS[i].name} : aucun progrès annoncé de nouveau (chat)`, again.join(' || ') || 'rien');
    const inLog = logLines().filter((l) => ANNONCE(BOTS[i].name).test(l));
    check(inLog.length === 0, `${BOTS[i].name} : aucun progrès annoncé de nouveau (server.log)`, inLog.join(' || ') || 'rien');
  }
  for (const b of bots) b.quit();
  r.close();
}

async function phaseReload() {
  const voix = path.join(DIR, 'plugins/LEQG/voix.yml');
  const original = fs.readFileSync(voix, 'utf8');
  const r = await rcon(RCON_PORT, 'test');
  const name = 'Progres1';
  const bot = await connect(name);
  try {
    await sleep(5000);
    await r.cmd(`gamemode survival ${name}`);
    await r.cmd(`clear ${name}`);
    check((await earn(r, [[name, DIAMANT]]))[0], `${name} gagne ${DIAMANT}`);
    await giveTalkieParts(r, name);

    // 1) voix.yml inchangé
    console.log('→ leqg reload (voix.yml inchangé)');
    await r.cmd('leqg reload');
    await sleep(1500);
    check(await hasAdvancement(r, name, DIAMANT), `après « leqg reload » (voix.yml inchangé) : ${DIAMANT} toujours acquis`);
    let c = await craftResult(bot, r, TALKIE('spruce_planks'));
    check(c.result === 'echo_shard', 'le talkie se fabrique (recette d\'origine : bâton sur planche de sapin)', JSON.stringify(c));

    // 2) recette changée : toutes les planches → planche de chêne seulement
    const TAG_LINE = /^(\s*P:\s*)"#minecraft:planks"/m;
    if (!TAG_LINE.test(original)) {
      check(false, 'voix.yml : ligne « P: "#minecraft:planks" » trouvée');
    } else {
      fs.writeFileSync(voix, original.replace(TAG_LINE, '$1OAK_PLANKS'));
      console.log('→ leqg reload (recette changée : P = OAK_PLANKS)');
      await r.cmd('leqg reload');
      await sleep(1500);
      check(await hasAdvancement(r, name, DIAMANT), `après « leqg reload » (recette changée) : ${DIAMANT} toujours acquis`);
      c = await craftResult(bot, r, TALKIE('oak_planks'));
      check(c.result === 'echo_shard', 'nouvelle recette (chêne) : le talkie se fabrique', JSON.stringify(c));
      c = await craftResult(bot, r, TALKIE('spruce_planks'));
      check(c.result !== 'echo_shard' && !c.error, 'nouvelle recette : plus de talkie avec du sapin', JSON.stringify(c));
    }
  } finally {
    // 3) voix.yml d'origine
    fs.writeFileSync(voix, original);
  }
  console.log('→ leqg reload (voix.yml d\'origine)');
  await r.cmd('leqg reload');
  await sleep(1500);
  check(await hasAdvancement(r, name, DIAMANT), `après « leqg reload » (voix.yml d'origine) : ${DIAMANT} toujours acquis`);
  const c = await craftResult(bot, r, TALKIE('spruce_planks'));
  check(c.result === 'echo_shard', 'recette d\'origine revenue (sapin de nouveau accepté)', JSON.stringify(c));
  const diag = await r.cmd('leqg diag voice');
  check(/Recette du talkie-walkie enregistrée/.test(diag), '« leqg diag voice » : recette enregistrée', diag.split('\n').filter((l) => /Recette/.test(l)).join(' ') || diag.slice(0, 200));
  console.log('JOURNAL (rechargements) :');
  for (const l of logLines().filter((x) => /Recette du talkie|manual \(plugin-induced\)|\[voix\.yml\]|has made the advancement/.test(x)).slice(-12)) console.log('   ' + l);
  bot.quit();
  r.close();
}

async function phaseGraves() {
  const r = await rcon(RCON_PORT, 'test');
  const name = 'Progres1';
  const bot = await connect(name);
  await sleep(5000);
  await r.cmd(`gamemode survival ${name}`);
  await r.cmd(`clear ${name}`);
  check((await earn(r, [[name, DIAMANT]]))[0], `${name} gagne ${DIAMANT}`);
  console.log('→ graves reload');
  const out = await r.cmd('graves reload');
  console.log('   ' + out.trim().split('\n').join(' / '));
  await sleep(4000); // GravesX recharge en arrière-plan
  check(await hasAdvancement(r, name, DIAMANT), `après « graves reload » : ${DIAMANT} toujours acquis`);
  await r.cmd(`give ${name} minecraft:gold_ingot 8`);
  await r.cmd(`give ${name} minecraft:emerald 1`);
  await sleep(600);
  const c = await craftResult(bot, r, JETON);
  check(!c.error && c.result !== 'sunflower', 'pas de recette de jeton de tombe (8 or + 1 émeraude ne donnent rien)', JSON.stringify(c));
  check(await hasAdvancement(r, name, DIAMANT), `en fin de test : ${DIAMANT} toujours acquis`);
  bot.quit();
  r.close();
}

async function main() {
  if (!DIR || !fs.existsSync(DIR)) throw new Error('dossier du serveur introuvable : ' + DIR);
  if (PHASE === 'arret') await phaseArret();
  else if (PHASE === 'retour') await phaseRetour();
  else if (PHASE === 'reload') await phaseReload();
  else if (PHASE === 'graves') await phaseGraves();
  else throw new Error('phase inconnue : ' + PHASE + ' (arret, retour, reload, graves)');
  await sleep(1000);
  verdict();
}

main().catch((e) => { console.log('ERREUR', e.message); check(false, 'déroulé du test', e.message); verdict(); });
setTimeout(() => { console.log('TIMEOUT global'); check(false, 'durée du test'); verdict(); }, 240000);
