// Récit des grands moments (module « monde » + chapitres.yml) : capture horodatée de tout le chat
// reçu par un bot pendant les changements de chapitre et la victoire.
// Usage : node monde-narration.js <port-jeu> <port-rcon> <fichier-sortie> [étapes...]
//   étapes (défaut : 2 3 4 5 victoire annuler) : un numéro = « /leqg chapitre <n> »,
//   « victoire » = « /leqg victoire », « annuler » = « /leqg victoire annuler »,
//   « rite » = « /leqg requete rite » puis « /leqg requete passer » (rite accompli → chapitre suivant),
//   « !commande » = commande console brute (ex. « !leqg chapitre 1 silencieux » pour repartir du chapitre 1).
// Chaque ligne : « +12.3s [Nom couleur] texte » ; les couleurs des segments sont notées {#rrggbb} (et « b » = gras),
// pour vérifier d'un coup d'œil qu'un Gardien a toujours le même nom et la même couleur.
const fs = require('fs');
const mineflayer = require('mineflayer');
const { rcon } = require('./rcon-client');

const port = parseInt(process.argv[2] || '25565');
const rconPort = parseInt(process.argv[3] || '25575');
const outFile = process.argv[4] || 'narration.txt';
const steps = process.argv.length > 5 ? process.argv.slice(5) : ['2', '3', '4', '5', 'victoire', 'annuler'];
const WAIT = { chapitre: 45000, victoire: 60000, annuler: 8000, rite: 50000 };
fs.writeFileSync(outFile, '');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let t0 = Date.now();
function out (s) { fs.appendFileSync(outFile, s + '\n'); }
function stamp () { return '+' + ((Date.now() - t0) / 1000).toFixed(1).padStart(5) + 's'; }

// texte annoté : {#rrggbb[,b]} au début de chaque segment coloré
function styled (node, inherited = {}) {
  if (node == null) return '';
  if (typeof node === 'string') return node;
  if (Array.isArray(node)) return node.map((n) => styled(n, inherited)).join('');
  const st = { color: node.color || inherited.color, bold: node.bold !== undefined ? node.bold : inherited.bold };
  let s = '';
  // (1.20.3+ : un texte sans style arrive parfois sous la clé vide « '' »)
  const txt = node.text || node[''] || (node.translate ? '{' + node.translate + '}' : '');
  if (txt) {
    const mark = st.color ? '{' + String(st.color).toLowerCase() + (st.bold ? ',b' : '') + '}' : '';
    s += mark + txt;
  }
  if (node.extra) s += styled(node.extra, st);
  if (node.with) s += styled(node.with, st);
  return s;
}

const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: 'Narrateur', version: '1.20.4', auth: 'offline' });
bot.on('message', (json, pos) => {
  if (pos === 'game_info') return;
  out(stamp() + ' ' + styled(json.json || json));
});
bot._client.on('set_title_text', (d) => {
  try {
    const ChatMessage = require('prismarine-chat')(bot.registry);
    out(stamp() + ' [TITRE] ' + ChatMessage.fromNotch(d.text).toString());
  } catch (e) { out(stamp() + ' [TITRE?] ' + JSON.stringify(d.text)); }
});
bot.on('kicked', (r) => out('[KICK] ' + JSON.stringify(r)));
bot.on('error', (e) => out('[ERREUR] ' + e.message));

bot.once('spawn', async () => {
  const r = await rcon(rconPort, 'test');
  await sleep(4000); // messages de bienvenue
  for (const step of steps) {
    let cmds; let wait;
    if (step.startsWith('!')) { cmds = [step.slice(1)]; wait = 3000; } else if (/^\d$/.test(step)) { cmds = ['leqg chapitre ' + step]; wait = WAIT.chapitre; } else if (step === 'victoire') { cmds = ['leqg victoire']; wait = WAIT.victoire; } else if (step === 'annuler') { cmds = ['leqg victoire annuler']; wait = WAIT.annuler; } else if (step === 'rite') { cmds = ['leqg requete rite', 'leqg requete passer']; wait = WAIT.rite; } else { cmds = [step]; wait = 10000; }
    out('');
    out('════ ' + cmds.map((c) => '/' + c).join(' puis /') + ' ════');
    t0 = Date.now();
    for (const c of cmds) {
      const res = await r.cmd(c);
      out(stamp() + ' (RCON) ' + res.replace(/\n/g, ' | ').trim());
      await sleep(cmds.length > 1 ? 12000 : 0);
    }
    await sleep(wait);
  }
  r.close();
  out('');
  out('[FIN]');
  bot.quit();
  setTimeout(() => process.exit(0), 500);
});
