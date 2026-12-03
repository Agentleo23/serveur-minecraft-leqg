// Outils communs des bancs du Loup-Garou (LG2 à LG5) : connexion des bots, maisons et mairie autour du point
// d'apparition, lancement d'une partie (composition imposée en mode Perso), lecture des cartes, temps du monde,
// clics dans les menus (têtes des joueurs).
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');

const bots = {};
const MAISONS = {};
let MAIRIE = [0, 0];
let SOL = 64;

const depuis = (b, n) => b.inbox.slice(n).join(' | ');
async function cmd (b, c, ms = 900) { const n = b.inbox.length; b.chat(c); await sleep(ms); return depuis(b, n); }
const objets = (b) => b.inventory.items().map((i) => i.name).sort();
// la radio de la meute est un colorant rouge depuis la 2.5.3 (talkie rouge avec le pack de ressources)
const OBJETS_JEU = ['echo_shard', 'red_dye', 'iron_sword', 'spyglass', 'bow', 'potion', 'shield', 'heart_of_the_sea'];
const objetsJeu = (b) => objets(b).filter((x) => OBJETS_JEU.includes(x));

async function connecter (nom) {
  const b = L.createBot(nom);
  b.titres = [];
  b._client.on('set_title_subtitle', (d) => b.titres.push(JSON.stringify(d.text)));
  b._client.on('set_title_text', (d) => b.titres.push(JSON.stringify(d.text)));
  b.barres = {};
  b._client.on('boss_bar', (d) => { if (d.title) b.barres[d.entityUUID] = JSON.stringify(d.title) });
  await L.waitSpawn(b);
  bots[nom] = b;
  return b;
}

async function aller (b, x, z, yaw = 0) {
  for (let essai = 0; essai < 3; essai++) {
    await L.tpGround(b, x, z, yaw);
    const p = L.serverPos(b.username);
    if (p && Math.abs(p.x - x) < 2 && Math.abs(p.z - z) < 2) return p;
    await sleep(1000);
  }
  console.log(`   (téléportation de ${b.username} vers ${x} ${z} incertaine)`);
  return L.serverPos(b.username);
}

/** Place les maisons (décalages autour de la mairie, au point d'apparition), déclare maisons, entrées, mairie. */
async function preparerLieux (noms, decalages) {
  const sp = L.serverPos(noms[0]);
  MAIRIE = [Math.floor(sp.x) + 0.5, Math.floor(sp.z) + 0.5];
  SOL = Math.floor(sp.y);
  for (const n of noms) MAISONS[n] = [MAIRIE[0] + decalages[n][0], MAIRIE[1] + decalages[n][1]];
  await aller(bots[noms[0]], MAIRIE[0], MAIRIE[1]);
  await cmd(bots[noms[0]], '/mairie');
  for (const n of noms) {
    await chezSoi(n);
    let r = await cmd(bots[n], '/maison', 600);
    if (!/Ta maison est ici/.test(r)) { await chezSoi(n); r = await cmd(bots[n], '/maison', 800) }
    if (!/Ta maison est ici/.test(r)) console.log(`   (maison de ${n} refusée) ${r}`);
    // l'entrée : 6 blocs vers la mairie ; si le terrain est trop haut ou trop bas, plus près de la maison
    let ok = false;
    for (const k of [1, 0.5, 0.25]) {
      const [x, z] = MAISONS[n]; const [ex, ez] = pointEntree(n);
      await aller(bots[n], x + (ex - x) * k, z + (ez - z) * k);
      r = await cmd(bots[n], '/entree', 600);
      if (/L'entrée de ta maison est ici/.test(r)) { ok = true; ENTREES[n] = [x + (ex - x) * k, z + (ez - z) * k]; break }
    }
    if (!ok) console.log(`   (entrée de ${n} refusée) ${r}`);
  }
}
const ENTREES = {};

/** L'entrée d'une maison : 6 blocs vers la mairie (ou plus près, si le terrain l'a demandé). */
function pointEntree (n) {
  if (ENTREES[n]) return ENTREES[n];
  const [x, z] = MAISONS[n];
  const dx = Math.sign(MAIRIE[0] - x) * (Math.abs(MAIRIE[0] - x) > 1 ? 6 : 0);
  const dz = Math.sign(MAIRIE[1] - z) * (Math.abs(MAIRIE[1] - z) > 1 ? 6 : 0);
  return [x + dx, z + dz];
}

async function chezSoi (nom, dx = 0, dz = 0) { const [x, z] = MAISONS[nom]; return aller(bots[nom], x + dx, z + dz) }
async function entree (nom) { const [x, z] = pointEntree(nom); return aller(bots[nom], x, z) }
async function aLaMairie (nom, dx = 0, dz = 0) { return aller(bots[nom], MAIRIE[0] + dx, MAIRIE[1] + dz) }

const CARTES = /Tu es (un Loup-Garou|la Voyante|le Salvateur|la Sorcière|le Chasseur|Cupidon|la Petite Fille|l'Ancien|l'Idiot du Village|le Bouc Émissaire|un Villageois|le Villageois-Villageois)\./;

/**
 * Crée une partie Perso avec cette composition (clés de loupgarou.yml), inscrit tous les bots, lance, et rend
 * nom → rôle (texte de la carte).
 */
async function lancer (hote, noms, compo, { options = [] } = {}) {
  const H = bots[hote];
  await cmd(H, '/lg creer perso', 1200);
  if (H.currentWindow) H.closeWindow(H.currentWindow);
  await cmd(H, '/lg compo vider', 500);
  for (const r of compo) await cmd(H, '/lg compo + ' + r, 300);
  for (const n of noms) if (n !== hote) await cmd(bots[n], '/lg rejoindre', 400);
  for (const o of options) await o(H);
  const avant = Object.fromEntries(noms.map((n) => [n, bots[n].inbox.length]));
  const r = await cmd(H, '/lg lancer', 2500);
  const roles = {};
  for (const n of noms) {
    const m = depuis(bots[n], avant[n]).match(CARTES);
    roles[n] = m ? m[1] : null;
  }
  if (!Object.values(roles).some((x) => x)) console.log('   (lancement refusé) ' + r);
  return { roles, reponse: r };
}

const qui = (roles, re) => Object.keys(roles).filter((n) => re.test(roles[n] || ''));

function heure () {
  const m = L.rcon('time query minecraft:day').match(/is at (\d+)/);
  return m ? parseInt(m[1]) : -1;
}

/** Met le monde à cette heure (le jeu rattrape les étapes dans l'ordre) puis attend que le contrôle passe. */
async function temps (t, ms = 2500) {
  L.rcon(`time set ${t}`);
  await sleep(ms);
}

/** Le slot d'un objet de menu dont le nom contient ce texte (têtes des joueurs, boutons). */
function slotDe (b, texte) {
  const w = b.currentWindow;
  if (!w) return -1;
  for (let i = 0; i < w.inventoryStart; i++) {
    const it = w.slots[i];
    if (!it) continue;
    const nom = JSON.stringify(it.nbt || '') + ' ' + (it.customName || '') + ' ' + JSON.stringify(it.components || '');
    if (nom.includes(texte)) return i;
  }
  return -1;
}

async function cliquer (b, texte, attente = 3000) {
  await waitFor(() => b.currentWindow && slotDe(b, texte) >= 0, attente);
  const s = slotDe(b, texte);
  if (s < 0) return false;
  await b.clickWindow(s, 0, 0);
  await sleep(700);
  return true;
}

/** Tient l'objet de ce type dans la main (barre d'action). */
async function tenir (b, nom) {
  const it = b.inventory.items().find((i) => i.name === nom);
  if (!it) return false;
  await b.equip(it, 'hand');
  await sleep(300);
  return true;
}

function entite (b, nom) { return b.players[nom] && b.players[nom].entity }

const log = (dir) => fs.readFileSync(path.join(dir, 'server.log'), 'utf8');
/** Les erreurs du journal depuis le démarrage du module (sans les bibliothèques que GravesX télécharge au démarrage). */
function erreurs (dir) {
  const apres = log(dir).split("Module 'loupgarou' activé")[1] || '';
  // GravesX télécharge ses bibliothèques au démarrage : sans réseau, il échoue tout seul (sans rapport avec LEQG)
  return apres.split('\n').filter((l) => /Exception|SEVERE/.test(l) && !/GravesX|ranull|graves/i.test(l));
}
const partieYml = (dir) => { try { return fs.readFileSync(path.join(dir, 'plugins/LEQG/loupgarou/partie.yml'), 'utf8') } catch (e) { return '' } };

function sante (nom) {
  const m = L.rcon(`data get entity ${nom} Health`).match(/([\d.]+)f/);
  return m ? parseFloat(m[1]) : -1;
}

module.exports = {
  bots, MAISONS, mairie: () => MAIRIE, sol: () => SOL, depuis, cmd, objets, objetsJeu, connecter, aller, preparerLieux,
  pointEntree, chezSoi, entree, aLaMairie, lancer, qui, heure, temps, slotDe, cliquer, tenir, entite, log, erreurs, partieYml, sante
};
