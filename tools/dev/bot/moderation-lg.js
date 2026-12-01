// Banc M12 de la modération (2.4.1) : une partie de Loup-Garou en cours quand l'admin lance la maintenance est mise
// en pause proprement (pas cassée), les joueurs partent avec l'écran de maintenance, et la partie se reprend ensuite.
// Usage (serveur neuf, aucun bot op) : PORT=… RCON=… node moderation-lg.js <dossier-serveur>
// MAINT_CMD (facultatif) : la commande qui lance la maintenance, par exemple
// « leqg redemarrer 5s maintenance 15m test » (2.4.1 : fin du compte à rebours en maintenance, serveur allumé).
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');
const DIR = process.argv[2];
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const NOMS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40] };
const logText = () => fs.readFileSync(path.join(DIR, 'logs', 'latest.log'), 'utf8');

(async () => {
  try {
    L.rcon('maintenance off', 'gamerule advance_time false', 'time set 1000', 'difficulty easy', 'gamerule spawn_monsters false');
    for (const n of NOMS) await G.connecter(n);
    await sleep(1500);
    await G.preparerLieux(NOMS, DEC);
    const { roles } = await G.lancer('LgAlex', NOMS, ['loup-garou', 'voyante', 'salvateur', 'villageois']);
    check(NOMS.every((n) => roles[n]), 'M12 partie de Loup-Garou lancée (4 joueurs)', JSON.stringify(roles));
    const kicks = {};
    for (const n of NOMS) G.bots[n].once('kicked', (r) => { kicks[n] = JSON.stringify(r) });
    const avant = logText().length;
    L.rcon(process.env.MAINT_CMD || 'maintenance 15m test du Loup-Garou');
    await waitFor(() => NOMS.every((n) => kicks[n]), 25000, 250);
    const log = logText().slice(avant);
    check(/Partie mise en pause pour la maintenance du serveur/.test(log), 'M12 la partie est mise en pause (console)',
      log.split('\n').filter((l) => /loupgarou|Loup/.test(l)).join(' / '));
    check(NOMS.every((n) => kicks[n] && /maintenance/.test(kicks[n])), 'M12 les joueurs partent avec l\'écran de maintenance',
      Object.keys(kicks).join(','));
    const yml = fs.readFileSync(path.join(DIR, 'plugins/LEQG/loupgarou/partie.yml'), 'utf8');
    check(/pause: true/.test(yml) && /etat: EN_COURS|EN_COURS/.test(yml), 'M12 partie.yml : en cours, en pause (rien de cassé)', yml.slice(0, 300));
    L.rcon('maintenance off');
    await sleep(1000);
    const A = await G.connecter('LgAlex');
    await sleep(2500);
    check(A.inbox.some((m) => /La partie est mise en pause/.test(m)), 'M12 à son retour, l\'organisateur lit que la partie est en pause', A.inbox.join(' | '));
    const r = await G.cmd(A, '/lg etat', 1200);
    check(/pause/i.test(r), 'M12 /lg etat : en pause', r);
    L.rcon('leqg lg arreter');
  } catch (e) {
    check(false, 'M12 a planté', e.stack);
  }
  process.exit(L.summary() ? 1 : 0);
})();
