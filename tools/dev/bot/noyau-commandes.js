// /leqg et /lq tapés par un joueur. Sans permission : « Tu n'as pas la permission. » et ses commandes de joueur
// (pas d'en-tête « Commandes d'administration » vide). Op : l'aide d'administration. Puis « leqg diag xyz » (faute de
// frappe) : « Section inconnue », jamais « Tout est en ordre », en jeu comme par RCON.
// Usage : PORT=<jeu> RCON=<rcon> node noyau-commandes.js   (BOT=<pseudo>, défaut Joueur1)
const { rcon, check, summary, createBot, waitSpawn, sleep } = require('./brume-lib');

const NAME = process.env.BOT || 'Joueur1';

(async () => {
  rcon(`deop ${NAME}`);
  const bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(3000); // messages de bienvenue
  const ask = async (cmd, ms = 1500) => {
    bot.inbox.length = 0;
    bot.chat(cmd);
    await sleep(ms);
    return bot.inbox.join(' ⏎ ');
  };

  let out = await ask('/lq');
  check('/lq (non op) : « Tu n\'as pas la permission. »', /Tu n'as pas la permission\./.test(out), out);
  check('/lq (non op) : ses commandes de joueur', /Tes commandes : \/coeur, \/brume, \/quetes, \/journal, \/radio\./.test(out), out);
  check('/lq (non op) : pas d\'en-tête d\'administration vide', !/Commandes d'administration/.test(out), out);
  out = await ask('/leqg aide');
  check('/leqg aide (non op) : même réponse', /Tu n'as pas la permission\..*\/coeur/.test(out), out);
  out = await ask('/leqg info');
  check('/leqg info (non op) : refusé', /Tu n'as pas la permission\./.test(out) && !/État de la partie/.test(out), out);

  rcon(`op ${NAME}`);
  await sleep(1000);
  out = await ask('/lq', 2500);
  check('/lq (op) : l\'aide d\'administration', /Commandes d'administration/.test(out) && /\/leqg diag/.test(out)
    && !/Tu n'as pas la permission/.test(out), out.slice(0, 160));
  out = await ask('/leqg diag xyz');
  check('/leqg diag xyz (op) : « Section inconnue », sans « Tout est en ordre »', /Section inconnue : xyz\./.test(out)
    && /progression, brume, monde, chat, voice/.test(out) && !/Tout est en ordre/.test(out), out);
  rcon(`deop ${NAME}`);

  const r = rcon('leqg diag xyz');
  check('RCON « leqg diag xyz » : « Section inconnue »', /Section inconnue : xyz\./.test(r) && !/Tout est en ordre/.test(r), r.trim());
  const ok = rcon('leqg diag brume');
  check('RCON « leqg diag brume » : un module reste reconnu', /Module brume/.test(ok) && !/Section inconnue/.test(ok), ok.trim().split('\n').pop());

  bot.quit();
  await sleep(500);
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2) });
