// /leqg et /lq tapés par un joueur. Sans permission : « Tu n'as pas la permission. » et ses commandes de joueur
// (pas d'en-tête « Commandes d'administration » vide). Op : l'aide d'administration. Puis « leqg diag xyz » (faute de
// frappe) : « Section inconnue », jamais « Tout est en ordre », en jeu comme par RCON ; un ancien module de « La
// Brume » (« leqg diag brume ») est une section inconnue comme une autre, et ses sous-commandes (« leqg reset »,
// « leqg lueurs »…) n'existent plus.
// Usage : PORT=<jeu> RCON=<rcon> node noyau-commandes.js   (BOT=<pseudo>, défaut Joueur1)
const { rcon, check, summary, createBot, waitSpawn, sleep } = require('./bot-lib');

const NAME = process.env.BOT || 'Joueur1';

(async () => {
  rcon(`deop ${NAME}`);
  const bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(5000); // messages de bienvenue (transparence, accueil)
  const ask = async (cmd, ms = 1500) => {
    bot.inbox.length = 0;
    bot.chat(cmd);
    await sleep(ms);
    return bot.inbox.join(' ⏎ ');
  };

  let out = await ask('/lq');
  check('/lq (non op) : « Tu n\'as pas la permission. »', /Tu n'as pas la permission\./.test(out), out);
  check('/lq (non op) : ses commandes de joueur', /Tes commandes : \/hud, \/g, \/radio\./.test(out), out);
  check('/lq (non op) : pas d\'en-tête d\'administration vide', !/Commandes d'administration/.test(out), out);
  out = await ask('/leqg aide');
  check('/leqg aide (non op) : même réponse', /Tu n'as pas la permission\..*\/hud/.test(out), out);
  out = await ask('/leqg info');
  check('/leqg info (non op) : refusé', /Tu n'as pas la permission\./.test(out) && !/État du serveur/.test(out), out);

  rcon(`op ${NAME}`);
  await sleep(1000);
  out = await ask('/lq', 2500);
  check('/lq (op) : l\'aide d\'administration', /Commandes d'administration/.test(out) && /\/leqg diag/.test(out)
    && !/Tu n'as pas la permission/.test(out), out.slice(0, 160));
  check('/lq (op) : plus de sous-commandes de « La Brume »', !/\/leqg (reset|lueurs|cout|bypass|chapitre|sanctuaire|brume|quete|pnj)\b/.test(out), out);
  out = await ask('/leqg diag xyz');
  check('/leqg diag xyz (op) : « Section inconnue », sans « Tout est en ordre »', /Section inconnue : xyz\./.test(out)
    && /survie, chat, voice/.test(out) && !/Tout est en ordre/.test(out), out);
  out = await ask('/leqg reset confirmer');
  check('/leqg reset (op) : sous-commande inconnue', /Sous-commande inconnue : reset\./.test(out), out);
  out = await ask('/leqg info', 2500);
  check('/leqg info (op) : édition Survie 2.0.0, sans chapitre ni Lueurs', /Édition : LEQG — Survie \(plugin 2\.0\.0\)/.test(out)
    && !/Chapitre|Lueurs|Sanctuaire|Brume/.test(out), out);
  rcon(`deop ${NAME}`);

  const r = rcon('leqg diag xyz');
  check('RCON « leqg diag xyz » : « Section inconnue »', /Section inconnue : xyz\./.test(r) && !/Tout est en ordre/.test(r), r.trim());
  const ok = rcon('leqg diag survie');
  check('RCON « leqg diag survie » : le module est reconnu', /Module survie/.test(ok) && !/Section inconnue/.test(ok), ok.trim().split('\n').pop());
  const old = rcon('leqg diag brume');
  check('RCON « leqg diag brume » : section inconnue (le module n\'existe plus)', /Section inconnue : brume\./.test(old), old.trim());

  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2) });
