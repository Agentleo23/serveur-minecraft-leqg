// Ce qu'un op voit en jeu pendant une sauvegarde (variable BROADCAST_RCON_TO_OPS de server/leqg.env).
// Un bot op est connecté, puis le VRAI server/pack/leqg-sauvegarde.sh tourne contre le serveur du banc
// (LEQG_DATA = dossier du serveur ; son « rcon-cli » est remplacé par tools/dev/rcon.py sur le port RCON du banc).
// Le bot doit recevoir l'annonce grise « Sauvegarde du monde terminée ✔ ». Les lignes « [Rcon: …] »
// (chat.type.admin : retours de save-off, save-all et save-on) dépendent de server.properties :
//   broadcast-rcon-to-ops=false (comme en production) → aucune, ni en jeu ni dans la console ;
//   true ou absent (défaut de Minecraft, contre-épreuve) → au moins une, en jeu et dans la console.
// Dans les deux cas, RCON reçoit la réponse de ses propres commandes (ex. « op », comme rcon-cli dans le Web SSH).
// Usage : node outils-annonces-ops.js <port-jeu> <port-rcon> <dossier-serveur> [pseudo]
//   Serveur lancé par tools/dev/start-test-server.sh … --prod ; pour changer de mode : arrêter le serveur, changer
//   broadcast-rcon-to-ops dans <dossier-serveur>/server.properties, relancer. La sauvegarde est écrite dans
//   <dossier-serveur>/sauvegardes/.
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const mineflayer = require('mineflayer');
const { rcon } = require('./rcon-client');

const PORT = parseInt(process.argv[2] || '25565');
const RCON_PORT = parseInt(process.argv[3] || '25575');
const DIR = process.argv[4];
const NAME = process.argv[5] || 'OpSauvegarde';
const REPO = path.resolve(__dirname, '..', '..', '..');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
function check (ok, label, detail = '') {
  results.push(ok);
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${label}${detail ? ' — ' + detail : ''}`);
}

async function main () {
  if (!DIR || !fs.existsSync(path.join(DIR, 'server.properties'))) throw new Error('dossier du serveur manquant');
  const silent = /^broadcast-rcon-to-ops=false\s*$/m.test(fs.readFileSync(path.join(DIR, 'server.properties'), 'utf8'));
  console.log(`server.properties : broadcast-rcon-to-ops=${silent ? 'false (comme en production)' : 'true (contre-épreuve)'}`);
  const r = await rcon(RCON_PORT, 'test');
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: NAME, version: '1.20.4', auth: 'offline' });
  const msgs = [];
  bot.on('message', (m) => msgs.push(m));
  await new Promise((resolve, reject) => { bot.once('spawn', resolve); bot.once('kicked', reject); bot.once('error', reject); });
  const opAnswer = (await r.cmd(`op ${NAME}`)).trim();
  check(/server operator|already is an operator/.test(opAnswer), 'RCON reçoit la réponse de sa commande (op)', opAnswer);
  await sleep(2000);

  // le vrai script de sauvegarde, avec un « rcon-cli » de banc
  const bin = path.join(DIR, '.rcon-cli-banc');
  fs.mkdirSync(bin, { recursive: true });
  fs.writeFileSync(path.join(bin, 'rcon-cli'),
    `#!/bin/sh\nexec python3 "${path.join(REPO, 'tools', 'dev', 'rcon.py')}" --port ${RCON_PORT} "$@"\n`, { mode: 0o755 });
  const logFile = path.join(DIR, 'server.log');
  const logStart = fs.statSync(logFile).size;
  const mark = msgs.length;
  let out = '';
  try {
    out = execFileSync('bash', [path.join(REPO, 'server', 'pack', 'leqg-sauvegarde.sh')], {
      env: { ...process.env, LEQG_DATA: DIR, PATH: `${bin}:${process.env.PATH}` }, encoding: 'utf8', timeout: 120000,
    });
  } catch (e) {
    out = `${e.stdout || ''}${e.stderr || ''}`;
  }
  fs.rmSync(bin, { recursive: true, force: true });
  await sleep(2000);
  check(/✔ Sauvegarde : /.test(out), 'leqg-sauvegarde.sh a fait sa sauvegarde', out.split('\n').find((l) => l.includes('Sauvegarde')) || out.trim());

  const received = msgs.slice(mark);
  console.log('Reçu par le bot pendant la sauvegarde :');
  for (const m of received) console.log(`   ${JSON.stringify(m.toString())}  ${JSON.stringify(m.json)}`);
  const done = received.find((m) => m.toString().includes('Sauvegarde du monde terminée ✔'));
  check(!!done && done.color === 'gray', 'annonce grise « Sauvegarde du monde terminée ✔ » reçue', done ? `couleur ${done.color}` : 'absente');
  const admin = received.filter((m) => m.translate === 'chat.type.admin' || /\[Rcon/.test(m.toString()));
  const fd = fs.openSync(logFile, 'r');
  const tail = Buffer.alloc(fs.statSync(logFile).size - logStart);
  fs.readSync(fd, tail, 0, tail.length, logStart);
  fs.closeSync(fd);
  const consoleLines = tail.toString('utf8').split('\n').filter((l) => l.includes('[Rcon'));
  if (silent) {
    check(admin.length === 0, 'aucune ligne « [Rcon: …] » en jeu chez l\'op', admin.map((m) => m.toString()).join(' | '));
    check(consoleLines.length === 0, 'aucune ligne « [Rcon: …] » dans la console', consoleLines.join(' | '));
  } else {
    check(admin.length >= 1, 'contre-épreuve : l\'op voit les lignes « [Rcon: …] »', admin.map((m) => m.toString()).join(' | '));
    const n = consoleLines.length;
    check(n >= 1, 'contre-épreuve : la console les écrit aussi', `${n} ligne${n > 1 ? 's' : ''} « [Rcon »`);
  }
  await r.cmd(`deop ${NAME}`);
  bot.quit();
  r.close();
  await sleep(500);
  const failed = results.filter((ok) => !ok).length;
  console.log(`RÉSULTAT : ${results.length - failed}/${results.length} réussis`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.log('ERREUR', e && e.message ? e.message : e); process.exit(3); });
setTimeout(() => { console.log('TIMEOUT'); process.exit(4); }, 180000);
