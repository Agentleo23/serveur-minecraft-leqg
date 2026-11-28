// Mode sécurité (data.yml ET data.yml.bak illisibles) : un joueur non op est refusé avec le message de maintenance, un
// op entre avec l'avertissement « MODE SÉCURITÉ » ; leqg info, leqg save, leqg diag partie et les sous-commandes des
// modules arrêtés le disent ; rien n'est réécrit (les deux fichiers gardent leur empreinte jusqu'à l'arrêt).
// Prérequis : serveur arrêté, data.yml et data.yml.bak abîmés (par exemple « joueurs: [ : abîmé »), puis démarré.
// Usage : PORT=<jeu> RCON=<rcon> SERVER_DIR=<dossier du serveur> node noyau-securite.js
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { rcon, check, summary, createBot, sleep } = require('./bot-lib');

const DIR = process.env.SERVER_DIR;
const LEQG = path.join(DIR, 'plugins', 'LEQG');
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(path.join(LEQG, f))).digest('hex');

function join (name) {
  return new Promise((resolve) => {
    const bot = createBot(name);
    const t = setTimeout(() => resolve({ bot, kicked: null }), 15000);
    bot.once('kicked', (r) => { clearTimeout(t); resolve({ bot, kicked: typeof r === 'string' ? r : JSON.stringify(r) }); });
    bot.once('spawn', async () => { await sleep(3000); clearTimeout(t); resolve({ bot, kicked: null }); });
  });
}

(async () => {
  const before = { data: sha('data.yml'), bak: sha('data.yml.bak') };
  const log = fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
  check('console : « LEQG prêt, en MODE SÉCURITÉ »', /LEQG prêt, en MODE SÉCURITÉ : data\.yml n'a pas été lu/.test(log));
  check('console : modules non démarrés', !/Module 'survie' activé/.test(log));

  rcon('deop Visiteur');
  const v = await join('Visiteur');
  check('joueur non op : refusé, message de maintenance', !!v.kicked && /maintenance/.test(v.kicked), v.kicked || 'entré !');
  await sleep(4500);
  rcon('op Admin1');
  const a = await join('Admin1');
  check('op : il entre', !a.kicked, a.kicked || '');
  check('op : averti du mode sécurité', a.bot.inbox.some((m) => /MODE SÉCURITÉ/.test(m)), a.bot.inbox.join(' | ').slice(0, 300));
  check('op : ni accueil ni tableau (module survie arrêté)', !a.bot.inbox.some((m) => /Bienvenue au QG|Bon retour au QG/.test(m)));

  const info = rcon('leqg info');
  check('leqg info : « Mode sécurité : data.yml n\'a pas été lu »', /Mode sécurité : data\.yml n'a pas été lu/.test(info), info.trim());
  check('leqg info : modules ✘', /survie ✘/.test(info) && /chat ✘/.test(info) && /voice ✘/.test(info));
  const save = rcon('leqg save');
  check('leqg save : refusé', /Mode sécurité : rien n'a été sauvegardé/.test(save), save.trim());
  const chat = rcon('leqg chat');
  check('leqg chat : « cette partie de LEQG est arrêtée »', /Mode sécurité : cette partie de LEQG est arrêtée \(module chat\)/.test(chat), chat.trim());
  const aide = rcon('leqg aide');
  check('leqg aide : sous-commandes arrêtées listées à part', /Arrêtées par le mode sécurité : chat, voix/.test(aide), aide.trim().split('\n').pop());
  const diag = rcon('leqg diag partie');
  check('leqg diag partie : ✘ MODE SÉCURITÉ', /✘ MODE SÉCURITÉ/.test(diag) && /État non lu \(mode sécurité\)/.test(diag), diag.trim());
  rcon('leqg reload');
  await sleep(2000);
  a.bot.quit();
  await sleep(1500);
  check('data.yml jamais réécrit', sha('data.yml') === before.data);
  check('data.yml.bak jamais réécrit', sha('data.yml.bak') === before.bak);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2) });
setTimeout(() => { console.log('TIMEOUT'); summary(); process.exit(4); }, 90000);
