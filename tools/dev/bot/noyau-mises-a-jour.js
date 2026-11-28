// Mise à jour des fichiers plugins/LEQG/*.yml par un nouveau plugin (suivi-des-modeles.txt, anciens/, modeles/).
// Usage : PORT=<jeu> RCON=<rcon> SERVER_DIR=<dossier du serveur> STATE=<fichier> [BOT=<pseudo>]
//         node noyau-mises-a-jour.js <phase>
// Déroulé complet (chaque démarrage avec tools/dev/start-test-server.sh … --prod, SANS --fresh après le premier) :
//   1. monde neuf avec l'ANCIEN plugin (celui de « git show 8185b7a:dist/leqg-server-pack.zip », sans suivi), arrêt ;
//   2. « modifier » (serveur arrêté) : un commentaire ajouté à voix.yml, comme un admin ;
//   3. démarrage avec le NOUVEAU plugin, « apres » : chaque fichier jamais modifié est à la version du plugin
//      (chat.yml : nouvelle transparence, reçue par un bot ; ancienne copie dans anciens/), voix.yml intact, sa
//      version du plugin dans modeles/, ⚠ dans leqg diag config, lignes de la console (SERVER_DIR/server.log) ;
//   4. redémarrage, « redemarrage » : plus rien ne change (fichiers, anciens/, suivi) ;
//   5. « adopter » (serveur allumé) : voix.yml supprimé + leqg reload → recréé, diag config sans avertissement ;
//      puis voix.yml modifié de nouveau + leqg reload → « modifié par toi », toujours sans avertissement ;
//   6. « jar <plugin.jar> <sortie.jar> » : fabrique un plugin dont chat.yml et pnj.yml sont différents ;
//      « modifier2 » (serveur arrêté) : un commentaire ajouté à pnj.yml (fichier suivi, désormais modifié) ;
//   7. démarrage avec ce plugin, « nouvelle » : chat.yml (suivi, jamais modifié) mis à jour, pnj.yml intact avec
//      ⚠ « version plus récente » et son modèle, voix.yml toujours « modifié par toi » sans avertissement.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync } = require('child_process');
const { rcon, check, summary, createBot, waitSpawn, sleep } = require('./brume-lib');

const PHASE = process.argv[2];
const DIR = process.env.SERVER_DIR;
const STATE = process.env.STATE;
const NAME = process.env.BOT || 'Maj1';
const FILES = ['brume.yml', 'chapitres.yml', 'chat.yml', 'coffres.yml', 'config.yml', 'evenements.yml', 'marchand.yml',
  'pnj.yml', 'quetes.yml', 'voix.yml'];
const MARK = '# réglage fait à la main sur le banc';
const OLD_TEXT = 'Rien n’est enregistré';
const NEW_TEXT = 'Le vocal n’est jamais enregistré';

if (!PHASE || (!DIR && PHASE !== 'jar')) {
  console.error('Usage : PORT=… RCON=… SERVER_DIR=<dossier> STATE=<fichier> node noyau-mises-a-jour.js'
    + ' <modifier|apres|redemarrage|adopter|modifier2|nouvelle|jar <source.jar> <sortie.jar>>');
  process.exit(2);
}
const LEQG = DIR ? path.join(DIR, 'plugins', 'LEQG') : '';
const JAR = DIR ? path.join(DIR, 'plugins', 'LEQG.jar') : '';
const file = (f) => path.join(LEQG, f);
const sha = (buf) => crypto.createHash('sha256').update(buf).digest('hex');
const read = (f) => fs.readFileSync(file(f));
const exists = (f) => fs.existsSync(file(f));
const list = (d) => (exists(d) ? fs.readdirSync(file(d)).sort() : []);
const log = () => fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');

/** Un fichier embarqué dans le jar du plugin (lu avec Python : pas de bibliothèque zip ici). */
function fromJar (jar, name) {
  return execFileSync('python3', ['-I', '-c',
    'import sys, zipfile; sys.stdout.buffer.write(zipfile.ZipFile(sys.argv[1]).read(sys.argv[2]))', jar, name]);
}

function snapshot () {
  const s = { hashes: {}, anciens: list('anciens'), modeles: list('modeles'), suivi: exists('suivi-des-modeles.txt')
    ? read('suivi-des-modeles.txt').toString('utf8') : null };
  for (const f of FILES) s.hashes[f] = exists(f) ? sha(read(f)) : null;
  return s;
}
const save = (s) => fs.writeFileSync(STATE, JSON.stringify(s, null, 1));
const load = () => JSON.parse(fs.readFileSync(STATE, 'utf8'));

function recorded () {
  const out = {};
  if (!exists('suivi-des-modeles.txt')) return out;
  for (const l of read('suivi-des-modeles.txt').toString('utf8').split('\n')) {
    const m = l.match(/^([a-z.]+\.yml): ([0-9a-f]{64})$/);
    if (m) out[m[1]] = m[2];
  }
  return out;
}

function diagConfig () {
  return rcon('leqg diag config');
}

async function joinAndReadTransparency () {
  const bot = createBot(NAME);
  await waitSpawn(bot);
  await sleep(7000); // transparence à 40 ticks, accueil à 70
  const text = bot.inbox.join(' ⏎ ');
  bot.quit();
  await sleep(500);
  return text;
}

(async () => {
  switch (PHASE) {
    case 'modifier': {
      check('ancien plugin : aucun suivi (fichiers créés avant le mécanisme)', !exists('suivi-des-modeles.txt'));
      check('ancien plugin : chat.yml a l\'ancienne transparence', read('chat.yml').toString('utf8').includes(OLD_TEXT));
      fs.appendFileSync(file('voix.yml'), `\n${MARK}\n`);
      save(snapshot());
      check('voix.yml modifié à la main', read('voix.yml').toString('utf8').includes(MARK));
      break;
    }
    case 'apres': {
      const before = load();
      const rec = recorded();
      for (const f of FILES.filter((x) => x !== 'voix.yml')) {
        const jar = fromJar(JAR, f);
        check(`${f} : à la version du plugin`, sha(read(f)) === sha(jar));
        check(`${f} : noté dans le suivi`, rec[f] === sha(jar), rec[f] || 'absent');
      }
      const chat = read('chat.yml').toString('utf8');
      check('chat.yml : nouvelle transparence, plus l\'ancienne', chat.includes(NEW_TEXT) && !chat.includes(OLD_TEXT));
      const oldChat = list('anciens').filter((n) => /^chat-\d{8}-\d{6}\.yml$/.test(n));
      check('anciens/ : une copie de l\'ancien chat.yml', oldChat.length === 1, list('anciens').join(', '));
      check('anciens/ : la copie a l\'ancienne transparence',
        oldChat.length === 1 && fs.readFileSync(file('anciens/' + oldChat[0]), 'utf8').includes(OLD_TEXT));
      check('voix.yml (modifié) : pas touché', sha(read('voix.yml')) === before.hashes['voix.yml']);
      check('voix.yml : pas dans le suivi (origine inconnue)', !rec['voix.yml']);
      check('modeles/voix.yml : la version du plugin', exists('modeles/voix.yml')
        && sha(read('modeles/voix.yml')) === sha(fromJar(JAR, 'voix.yml')));
      check('modeles/ : seulement voix.yml', list('modeles').join(',') === 'voix.yml', list('modeles').join(', '));
      const l = log();
      check('console : chat.yml mis à jour', l.includes('chat.yml mis à jour avec la nouvelle version du plugin (tu ne'
        + ' l\'avais pas modifié) ; l\'ancienne version est gardée dans plugins/LEQG/anciens/chat-'));
      check('console : une ligne pour voix.yml, avec le modèle et la marche à suivre',
        (l.match(/voix\.yml diffère de la version de ce plugin/g) || []).length === 1
        && /voix\.yml diffère[^\n]*modèle : plugins\/LEQG\/modeles\/voix\.yml[^\n]*supprime voix\.yml/.test(l));
      const d = diagConfig();
      check('leqg diag config : ⚠ voix.yml avec le chemin du modèle',
        /⚠ voix\.yml diffère de la version de ce plugin.*modèle : plugins\/LEQG\/modeles\/voix\.yml/.test(d), d.trim());
      check('leqg diag config : chat.yml mis à jour (ℹ)', /ℹ chat\.yml mis à jour avec la nouvelle version/.test(d));
      check('leqg diag config : un seul avertissement', /1 avertissement, aucune erreur\./.test(d));
      const t = await joinAndReadTransparency();
      check('bot : nouvelle transparence à la connexion', t.includes(NEW_TEXT) && !t.includes(OLD_TEXT), t.slice(0, 300));
      save(snapshot());
      break;
    }
    case 'redemarrage': {
      const before = load();
      const now = snapshot();
      for (const f of FILES) check(`${f} : inchangé`, now.hashes[f] === before.hashes[f]);
      check('anciens/ : inchangé', now.anciens.join(',') === before.anciens.join(','), now.anciens.join(', '));
      check('modeles/ : inchangé', now.modeles.join(',') === before.modeles.join(','));
      check('suivi : inchangé', now.suivi === before.suivi);
      const l = log();
      check('console : aucune mise à jour à ce démarrage', !l.includes('mis à jour avec la nouvelle version du plugin'));
      check('console : voix.yml toujours signalé (une ligne)', (l.match(/voix\.yml diffère de la version de ce plugin/g)
        || []).length === 1);
      const d = diagConfig();
      check('leqg diag config : voix.yml toujours en attente', /⚠ voix\.yml diffère/.test(d) && /1 avertissement/.test(d));
      break;
    }
    case 'adopter': {
      fs.unlinkSync(file('voix.yml'));
      rcon('leqg reload');
      await sleep(500);
      check('voix.yml recréé à la version du plugin', exists('voix.yml') && sha(read('voix.yml')) === sha(fromJar(JAR, 'voix.yml')));
      check('modeles/voix.yml retiré (il ne sert plus)', !exists('modeles/voix.yml'));
      check('voix.yml noté dans le suivi', recorded()['voix.yml'] === sha(fromJar(JAR, 'voix.yml')));
      let d = diagConfig();
      check('leqg diag config : plus aucun avertissement', /Tout est en ordre ✔/.test(d), d.trim().split('\n').pop());
      const reloadLog = log();
      check('leqg reload : rien d\'autre n\'a été mis à jour',
        (reloadLog.match(/mis à jour avec la nouvelle version du plugin/g) || []).length === 0);
      fs.appendFileSync(file('voix.yml'), `\n${MARK}\n`);
      rcon('leqg reload');
      await sleep(500);
      d = diagConfig();
      check('voix.yml modifié sur la version actuelle : « modifié par toi » (ℹ)',
        /ℹ voix\.yml modifié par toi : le plugin n'y touche jamais \(sa version d'origine, pour comparer :/.test(d), d.trim());
      check('… sans avertissement', /Tout est en ordre ✔/.test(d));
      check('voix.yml : toujours modifié, jamais remplacé', read('voix.yml').toString('utf8').includes(MARK));
      save(snapshot());
      break;
    }
    case 'jar': {
      const [src, out] = process.argv.slice(3);
      execFileSync('python3', ['-I', '-c', `
import sys, zipfile
src, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(src) as zin, zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as zout:
    for info in zin.infolist():
        data = zin.read(info.filename)
        if info.filename in ("chat.yml", "pnj.yml"):
            data += "\\n# Nouvelle version de test (banc : noyau-mises-a-jour.js)\\n".encode("utf-8")
        zout.writestr(info, data)
`, src, out]);
      check(`plugin « nouvelle version » écrit : ${out}`, fs.existsSync(out));
      break;
    }
    case 'modifier2': {
      check('pnj.yml suivi avant la modification', !!recorded()['pnj.yml']);
      fs.appendFileSync(file('pnj.yml'), `\n${MARK}\n`);
      save(snapshot());
      break;
    }
    case 'nouvelle': {
      const before = load();
      const chatJar = fromJar(JAR, 'chat.yml');
      check('chat.yml (suivi, jamais modifié) : mis à jour vers la nouvelle version', sha(read('chat.yml')) === sha(chatJar));
      check('chat.yml : noté à sa nouvelle version', recorded()['chat.yml'] === sha(chatJar));
      check('anciens/ : une copie de plus (chat.yml)', list('anciens').length === before.anciens.length + 1
        && list('anciens').filter((n) => n.startsWith('chat-')).length === 2, list('anciens').join(', '));
      check('pnj.yml (modifié) : pas touché', sha(read('pnj.yml')) === before.hashes['pnj.yml']);
      check('modeles/pnj.yml : la nouvelle version du plugin', exists('modeles/pnj.yml')
        && sha(read('modeles/pnj.yml')) === sha(fromJar(JAR, 'pnj.yml')));
      check('voix.yml (modifié, version du plugin inchangée) : pas touché', sha(read('voix.yml')) === before.hashes['voix.yml']);
      const l = log();
      check('console : ⚠ pnj.yml version plus récente',
        /⚠ pnj\.yml : tu l'as modifié, donc le plugin n'y touche pas, mais il en apporte une version plus récente \(modèle : plugins\/LEQG\/modeles\/pnj\.yml\)/.test(l));
      check('console : chat.yml mis à jour', l.includes('chat.yml mis à jour avec la nouvelle version du plugin'));
      check('console : rien sur voix.yml', !/voix\.yml (diffère|: tu l'as modifié|mis à jour)/.test(l));
      const d = diagConfig();
      check('leqg diag config : ⚠ pnj.yml « version plus récente » avec la marche à suivre',
        /⚠ pnj\.yml : tu l'as modifié.*plus récente \(modèle : plugins\/LEQG\/modeles\/pnj\.yml\)\. Pour l'adopter : supprime pnj\.yml/.test(d), d.trim());
      check('leqg diag config : voix.yml « modifié par toi » (ℹ)', /ℹ voix\.yml modifié par toi/.test(d));
      check('leqg diag config : un seul avertissement', /1 avertissement, aucune erreur\./.test(d));
      break;
    }
    default:
      console.error(`Phase inconnue : ${PHASE}`);
      process.exit(2);
  }
  process.exit(summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(2) });
