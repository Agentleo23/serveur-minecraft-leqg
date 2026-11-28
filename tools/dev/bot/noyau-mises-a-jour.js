// Mise à jour d'un serveur « La Brume » (plugin 1.0.0) vers « LEQG — Survie » (2.0.x) : fichiers plugins/LEQG/*.yml
// (suivi-des-modeles.txt, anciens/, modeles/), fichiers de La Brume restés là, et data.yml.
// Usage : PORT=<jeu> RCON=<rcon> SERVER_DIR=<dossier du serveur> STATE=<fichier> [BOT=<pseudo>]
//         node noyau-mises-a-jour.js <phase>
// Déroulé complet (chaque démarrage avec tools/dev/start-test-server.sh … --prod, SANS --fresh après le premier) :
//   1. monde neuf avec l'ANCIEN plugin (le LEQG.jar de « La Brume » : celui de dist/leqg-server-pack.zip au commit
//      7af751c), puis « ancien » (serveur allumé) : un bot passe (joueur connu), un joueur hors ligne est rendu muet,
//      leqg save ; arrêt ;
//   2. « modifier » (serveur arrêté) : un commentaire ajouté à voix.yml (fichier suivi : désormais modifié par l'admin) ;
//   3. démarrage avec le NOUVEAU plugin, « apres » : config.yml et chat.yml (jamais modifiés) à la version du plugin,
//      anciennes copies dans anciens/ ; survie.yml créé et suivi ; voix.yml intact, ⚠ « version plus récente » et son
//      modèle dans modeles/ ; brume.yml, chapitres.yml… intacts, jamais supprimés, une ligne ℹ dans leqg diag config ;
//      data.yml réécrit au format 2 (joueurs et mute repris), l'ancien copié une fois dans data.yml.la-brume-<date>
//      (ℹ dans leqg diag partie) ; un seul avertissement dans leqg diag ; le bot revient : « Bon retour au QG » ;
//   4. redémarrage, « redemarrage » : plus rien ne change (fichiers, anciens/, suivi, pas de seconde copie de data.yml) ;
//   5. « adopter » (serveur allumé) : voix.yml supprimé + leqg reload → recréé, plus aucun avertissement ; puis voix.yml
//      modifié de nouveau + leqg reload → « modifié par toi », toujours sans avertissement ;
//   6. « jar <plugin.jar> <sortie.jar> » : fabrique un plugin dont chat.yml et survie.yml sont différents ;
//      « modifier2 » (serveur arrêté) : un commentaire ajouté à survie.yml (fichier suivi, désormais modifié) ;
//   7. démarrage avec ce plugin, « nouvelle » : chat.yml (suivi, jamais modifié) mis à jour, survie.yml intact avec
//      ⚠ « version plus récente » et son modèle, voix.yml toujours « modifié par toi » sans avertissement.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync } = require('child_process');
const { rcon, check, summary, createBot, waitSpawn, sleep } = require('./bot-lib');

const PHASE = process.argv[2];
const DIR = process.env.SERVER_DIR;
const STATE = process.env.STATE;
const NAME = process.env.BOT || 'Maj1';
const MUET = 'Fantome';
const FILES = ['chat.yml', 'config.yml', 'survie.yml', 'voix.yml'];
const LEGACY = ['brume.yml', 'chapitres.yml', 'coffres.yml', 'evenements.yml', 'marchand.yml', 'pnj.yml', 'quetes.yml'];
const MARK = '# réglage fait à la main sur le banc';

if (!PHASE || (!DIR && PHASE !== 'jar')) {
  console.error('Usage : PORT=… RCON=… SERVER_DIR=<dossier> STATE=<fichier> node noyau-mises-a-jour.js'
    + ' <ancien|modifier|apres|redemarrage|adopter|modifier2|nouvelle|jar <source.jar> <sortie.jar>>');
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
const legacyCopies = () => fs.readdirSync(LEQG).filter((n) => n.startsWith('data.yml.la-brume-')).sort();

/** Un fichier embarqué dans le jar du plugin (lu avec Python : pas de bibliothèque zip ici). */
function fromJar (jar, name) {
  return execFileSync('python3', ['-I', '-c',
    'import sys, zipfile; sys.stdout.buffer.write(zipfile.ZipFile(sys.argv[1]).read(sys.argv[2]))', jar, name]);
}

function snapshot () {
  const s = { hashes: {}, anciens: list('anciens'), modeles: list('modeles'), suivi: exists('suivi-des-modeles.txt')
    ? read('suivi-des-modeles.txt').toString('utf8') : null, copies: exists('data.yml') ? legacyCopies() : [] };
  for (const f of [...FILES, ...LEGACY, 'data.yml']) s.hashes[f] = exists(f) ? sha(read(f)) : null;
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

const diagConfig = () => rcon('leqg diag config');

async function join () {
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
    case 'ancien': {
      check('ancien plugin : La Brume (1.0.0)', /LEQG 1\.0\.0/.test(rcon('leqg diag serveur')));
      await join(); // un joueur connu de data.yml
      // un joueur déjà venu, rendu muet pendant qu'il est hors ligne (le mute doit survivre à la mise à jour)
      const b = createBot(MUET);
      await waitSpawn(b);
      await sleep(1500);
      b.quit();
      await sleep(1500);
      rcon(`mute ${MUET} 7j test de la mise à jour`);
      rcon('leqg save');
      await sleep(1500);
      const data = read('data.yml').toString('utf8');
      check('data.yml de La Brume : chapitre, Lueurs, Sanctuaire', /chapitre: 1/.test(data) && /lueurs:/.test(data)
        && /sanctuaire:/.test(data));
      check('data.yml de La Brume : le joueur et le mute', data.includes(NAME) && data.includes(MUET) && /mutes:\s*\n\s+[0-9a-f-]{36}:/.test(data));
      check('suivi des fichiers présent (plugin 1.0.0)', exists('suivi-des-modeles.txt'));
      for (const f of LEGACY) check(`${f} présent (La Brume)`, exists(f));
      break;
    }
    case 'modifier': {
      check('voix.yml suivi avant la modification', !!recorded()['voix.yml']);
      fs.appendFileSync(file('voix.yml'), `\n${MARK}\n`);
      save(snapshot());
      check('voix.yml modifié à la main', read('voix.yml').toString('utf8').includes(MARK));
      break;
    }
    case 'apres': {
      const before = load();
      const rec = recorded();
      for (const f of ['config.yml', 'chat.yml', 'survie.yml']) {
        const jar = fromJar(JAR, f);
        check(`${f} : à la version du nouveau plugin`, sha(read(f)) === sha(jar));
        check(`${f} : noté dans le suivi`, rec[f] === sha(jar), rec[f] || 'absent');
      }
      const chat = read('chat.yml').toString('utf8');
      check('chat.yml : textes de la survie (« rejoint le QG »), plus la Brume', chat.includes('rejoint le QG')
        && !chat.includes('émerge de la Brume'));
      for (const f of ['config', 'chat']) {
        const old = list('anciens').filter((n) => new RegExp(`^${f}-\\d{8}-\\d{6}\\.yml$`).test(n));
        check(`anciens/ : une copie de l'ancien ${f}.yml`, old.length === 1, list('anciens').join(', '));
        check(`anciens/ : la copie est l'ancien ${f}.yml`, old.length === 1 && sha(fs.readFileSync(file('anciens/' + old[0])))
          === before.hashes[f + '.yml']);
      }
      check('voix.yml (modifié) : pas touché', sha(read('voix.yml')) === before.hashes['voix.yml']);
      check('modeles/voix.yml : la version du nouveau plugin', exists('modeles/voix.yml')
        && sha(read('modeles/voix.yml')) === sha(fromJar(JAR, 'voix.yml')));
      for (const f of LEGACY) {
        check(`${f} (La Brume) : gardé tel quel`, exists(f) && sha(read(f)) === before.hashes[f]);
      }
      check('modeles/ : seulement voix.yml', list('modeles').join(',') === 'voix.yml', list('modeles').join(', '));
      // data.yml : ancienne version copiée dès le démarrage, puis format 2 à la première sauvegarde (joueurs et mute repris)
      const copiesAtStart = legacyCopies();
      check('data.yml.la-brume-<date> : copié dès le démarrage, avant toute sauvegarde', copiesAtStart.length === 1
        && sha(read('data.yml')) === before.hashes['data.yml'], copiesAtStart.join(', '));
      rcon('leqg save');
      await sleep(1500);
      const data = read('data.yml').toString('utf8');
      check('data.yml : format 2, sans chapitre ni Lueurs', /^version: 2$/m.test(data) && !/chapitre:|lueurs:|sanctuaire:/.test(data),
        data.slice(0, 300));
      check('data.yml : les joueurs sont repris', data.includes(NAME) && data.includes(MUET));
      const copies = legacyCopies();
      check('data.yml.la-brume-<date> : une copie de l\'ancien data.yml', copies.length === 1 && sha(read(copies[0]))
        === before.hashes['data.yml'], copies.join(', '));
      const muted = rcon('leqg chat');
      check('le mute de La Brume tient toujours', new RegExp(`Muets \\(1\\)[\\s\\S]*${MUET}`).test(muted), muted.trim());
      const l = log();
      check('console : config.yml et chat.yml mis à jour', l.includes('config.yml mis à jour avec la nouvelle version du plugin')
        && l.includes('chat.yml mis à jour avec la nouvelle version du plugin'));
      check('console : ⚠ voix.yml version plus récente',
        /⚠ voix\.yml : tu l'as modifié, donc le plugin n'y touche pas, mais il en apporte une version plus récente/.test(l));
      check('console : data.yml de La Brume reconnu et copié', l.includes('data.yml vient de l\'ancienne édition « La Brume »')
        && l.includes('Ancien data.yml de « La Brume » gardé dans data.yml.la-brume-'));
      check('console : aucun avertissement pour brume.yml & co.', !/(brume|chapitres|coffres|evenements|marchand|pnj|quetes)\.yml (diffère|:|mis à jour|absent)/.test(l));
      const d = diagConfig();
      check('leqg diag config : ⚠ voix.yml « version plus récente » avec le modèle',
        /⚠ voix\.yml : tu l'as modifié.*plus récente \(modèle : plugins\/LEQG\/modeles\/voix\.yml\)/.test(d), d.trim());
      check('leqg diag config : ℹ fichiers de La Brume plus utilisés', d.includes('ℹ brume.yml, chapitres.yml, coffres.yml,'
        + ' evenements.yml, marchand.yml, pnj.yml, quetes.yml : fichiers de l\'ancienne édition « La Brume », plus utilisés par'
        + ' LEQG (gardés tels quels ; tu peux les supprimer)'), d.trim());
      const all = rcon('leqg diag');
      check('leqg diag : un seul avertissement (voix.yml)', /1 avertissement, aucune erreur\./.test(all), all.trim().split('\n').filter((x) => /⚠|✘/.test(x)).join(' | '));
      check('leqg diag partie : ℹ ancien data.yml gardé', /ℹ data\.yml venait de « La Brume » : son ancienne version est gardée dans data\.yml\.la-brume-/.test(all));
      const t = await join();
      check('le joueur revient : « Bon retour au QG », sans la Brume', /Bon retour au QG, Maj1 !/.test(t) && !/Brume|Sanctuaire|Éveillé/.test(t), t.slice(0, 400));
      save(snapshot());
      break;
    }
    case 'redemarrage': {
      const before = load();
      const now = snapshot();
      for (const f of [...FILES, ...LEGACY]) check(`${f} : inchangé`, now.hashes[f] === before.hashes[f]);
      check('anciens/ : inchangé', now.anciens.join(',') === before.anciens.join(','), now.anciens.join(', '));
      check('modeles/ : inchangé', now.modeles.join(',') === before.modeles.join(','));
      check('suivi : inchangé', now.suivi === before.suivi);
      check('pas de seconde copie de data.yml', now.copies.join(',') === before.copies.join(','), now.copies.join(', '));
      const l = log();
      check('console : aucune mise à jour à ce démarrage', !l.includes('mis à jour avec la nouvelle version du plugin'));
      check('console : data.yml n\'est plus « ancien »', !l.includes('ancienne édition « La Brume »'));
      const d = diagConfig();
      check('leqg diag config : voix.yml toujours en attente', /⚠ voix\.yml : tu l'as modifié/.test(d) && /1 avertissement/.test(d));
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
        if info.filename in ("chat.yml", "survie.yml"):
            data += "\\n# Nouvelle version de test (banc : noyau-mises-a-jour.js)\\n".encode("utf-8")
        zout.writestr(info, data)
`, src, out]);
      check(`plugin « nouvelle version » écrit : ${out}`, fs.existsSync(out));
      break;
    }
    case 'modifier2': {
      check('survie.yml suivi avant la modification', !!recorded()['survie.yml']);
      fs.appendFileSync(file('survie.yml'), `\n${MARK}\n`);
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
      check('survie.yml (modifié) : pas touché', sha(read('survie.yml')) === before.hashes['survie.yml']);
      check('modeles/survie.yml : la nouvelle version du plugin', exists('modeles/survie.yml')
        && sha(read('modeles/survie.yml')) === sha(fromJar(JAR, 'survie.yml')));
      check('voix.yml (modifié, version du plugin inchangée) : pas touché', sha(read('voix.yml')) === before.hashes['voix.yml']);
      const l = log();
      check('console : ⚠ survie.yml version plus récente',
        /⚠ survie\.yml : tu l'as modifié, donc le plugin n'y touche pas, mais il en apporte une version plus récente \(modèle : plugins\/LEQG\/modeles\/survie\.yml\)/.test(l));
      check('console : chat.yml mis à jour', l.includes('chat.yml mis à jour avec la nouvelle version du plugin'));
      check('console : rien sur voix.yml', !/voix\.yml (diffère|: tu l'as modifié|mis à jour)/.test(l));
      const d = diagConfig();
      check('leqg diag config : ⚠ survie.yml « version plus récente » avec la marche à suivre',
        /⚠ survie\.yml : tu l'as modifié.*plus récente \(modèle : plugins\/LEQG\/modeles\/survie\.yml\)\. Pour l'adopter : supprime survie\.yml/.test(d), d.trim());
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
