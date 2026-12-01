// Mise à jour 2.4.0 → 2.4.1 rejouée à la lettre selon docs/DEPLOIEMENT-MINESTRATOR.md § 14 (« Installer la 2.4.1 »),
// sur un serveur 2.4.0 avec un monde et des joueurs (survie remplie, un joueur au salon des mini-jeux, un admin op).
//   update     : serveur ALLUMÉ, le nouveau LEQG.jar posé dans plugins/update/LEQG.jar, leqg-pack.txt remplacé,
//                « leqg redemarrer 15m mise à jour » (la 2.4.0 annonce « Arrêt »), raccourci ensuite à 20 s ; le serveur
//                s'arrête et il est relancé comme Minestrator (plugins/LEQG.jar toujours celui de la 2.4.0 : c'est Paper
//                qui met le nouveau en place) ;
//   classique  : arrêt complet, plugins/LEQG.jar et leqg-pack.txt remplacés, démarrage.
// Puis : les lignes de la console annoncées par le guide, config.yml et minijeux.yml remplacés (anciens/), moderation.yml
// créé, survie.yml, chat.yml, voix.yml et loupgarou.yml inchangés (octet pour octet), plugins/update/ vidé,
// « ✔ Maintenance : désactivée » et « Tout est en ordre ✔ » dans leqg diag ; chacun retrouve sa survie à l'identique
// (copie NBT, relevé de MiniJeuxTest, progrès), le joueur du salon compris ; enfin un essai de la 2.4.1
// (« leqg maintenance 5m redemarrer 10s » : relancé, toujours en maintenance, puis rouvert).
// Usage : LEQG_TEST_CACHE=<cache> PORT=… RCON=… node maj-guide-241.js <dossier> <LEQG-2.4.0.jar> <LEQG-2.4.1.jar>
//         <leqg-pack.txt 2.4.0> <leqg-pack.txt 2.4.1> <MiniJeuxTest.jar> update|classique
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync, spawnSync } = require('child_process');

const [DIR, J240, J241, PACK240, PACK241, MJT, MODE] = process.argv.slice(2);
if (!MODE) { console.error('usage : maj-guide-241.js <dossier> <2.4.0.jar> <2.4.1.jar> <pack240.txt> <pack241.txt> <MiniJeuxTest.jar> update|classique'); process.exit(2) }
const PORT = process.env.PORT; const RCONP = process.env.RCON;
const L = require('./bot-lib');
const { sleep, waitFor } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR + '-releves'); fs.mkdirSync(OUT, { recursive: true });
const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const logText = () => { try { return fs.readFileSync(path.join(DIR, 'server.log'), 'utf8'); } catch (e) { return ''; } };
const LEQG = path.join(DIR, 'plugins/LEQG');
const sha = (f) => fs.existsSync(f) ? crypto.createHash('sha1').update(fs.readFileSync(f)).digest('hex') : null;
const dim = (n) => { const m = rcon(`data get entity ${n} Dimension`).match(/"([a-z0-9_:]+)"/); return m ? m[1] : null; };
const uuidOf = (name) => { const m = rcon(`data get entity ${name} UUID`).match(/\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]/); if (!m) return null; const h = (n) => (Number(n) >>> 0).toString(16).padStart(8, '0'); const s = h(m[1]) + h(m[2]) + h(m[3]) + h(m[4]); return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`; };
const nbt = (n, tag) => { const f = path.join(OUT, `${tag}.json`); execFileSync('python3', [path.join(TOOLS, 'minijeux-nbt.py'), 'dump', '--port', RCONP, '--dir', DIR, n, f]); return f; };
const nbtDiff = (a, b) => {
  const r = spawnSync('python3', [path.join(TOOLS, 'minijeux-nbt.py'), 'diff', a, b, '--ignore-defaut', '--tolerance', '1e-6', '--marge', '6000'], { encoding: 'utf8' });
  return r.stdout.trim().split('\n').filter((l) => l && !/différence/.test(l));
};
async function progres (id) {
  rcon('save-all flush'); await sleep(2500);
  const f = path.join(DIR, 'world/players/advancements', `${id}.json`);
  if (!fs.existsSync(f)) return {};
  const o = JSON.parse(fs.readFileSync(f, 'utf8')); delete o.DataVersion; return o;
}
const releve = (n, tag) => { rcon(`mjtest etat ${n} ${tag}`); return tag; };
function start (jar) {
  const r = spawnSync(path.join(TOOLS, 'start-test-server.sh'), [DIR, PORT, RCONP, jar, '--prod'], { encoding: 'utf8', env: process.env });
  if (!/READY/.test(r.stdout)) { console.log(r.stdout, r.stderr); throw new Error('serveur non démarré'); }
}
function pid () { return fs.readFileSync(path.join(DIR, 'server.pid'), 'utf8').trim(); }
async function waitDead (ms = 120000) {
  const p = pid(); const kids = spawnSync('pgrep', ['-P', p], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  for (let i = 0; i < ms / 200; i++) { if (![p, ...kids].some((x) => spawnSync('kill', ['-0', x]).status === 0)) return true; await sleep(200); }
  return false;
}
async function join (name) { const b = L.createBot(name); await L.waitSpawn(b, 60000); await sleep(1500); return b; }
async function quit (b) { try { b.quit(); } catch (e) { /* déjà parti */ } await sleep(1200); }
const FICHIERS = ['config.yml', 'minijeux.yml', 'survie.yml', 'chat.yml', 'voix.yml', 'loupgarou.yml', 'moderation.yml'];

(async () => {
  try {
    // ── un serveur 2.4.0 (pack publié), avec un monde et des joueurs ──
    fs.rmSync(DIR, { recursive: true, force: true });
    fs.mkdirSync(path.join(DIR, 'plugins'), { recursive: true });
    fs.copyFileSync(MJT, path.join(DIR, 'plugins/MiniJeuxTest.jar'));
    fs.copyFileSync(PACK240, path.join(DIR, 'leqg-pack.txt'));
    start(J240);
    check(/Enabling LEQG v2\.4\.0/.test(logText()), 'avant : LEQG 2.4.0 démarré');
    rcon('time set day', 'weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
      'execute in minecraft:overworld run forceload add 296 296 324 324');
    await sleep(3000);
    rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
      'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air');
    const admin = await join('AdminMaj'); rcon('op AdminMaj');
    const a = await join('AmiMaj1'); const b = await join('AmiMaj2');
    const avant = {};
    let i = 0;
    for (const n of ['AmiMaj1', 'AmiMaj2']) {
      rcon(`effect clear ${n}`, `gamemode survival ${n}`, `execute in minecraft:overworld run tp ${n} ${301.5 + 2 * i++} 121 301.5 0 0`);
      await sleep(1500);
      rcon(`mjtest remplir ${n}`, `advancement grant ${n} only minecraft:story/mine_stone`);
      await sleep(1500);
      const id = uuidOf(n);
      avant[n] = { id, n: nbt(n, `${MODE}-${n}-avant`), e: releve(n, `${MODE}-${n}-avant`), adv: await progres(id) };
    }
    b.chat('/minijeux');
    await waitFor(() => dim('AmiMaj2') === 'leqg:minijeux', 8000, 250);
    check(dim('AmiMaj2') === 'leqg:minijeux', 'avant : AmiMaj2 au salon des mini-jeux');
    const h0 = {}; for (const f of FICHIERS) h0[f] = sha(path.join(LEQG, f));
    check(h0['moderation.yml'] === null, 'avant : pas de moderation.yml (2.4.0)');

    // ── le guide ──
    const kicks = {};
    for (const [n, bot] of [['AdminMaj', admin], ['AmiMaj1', a], ['AmiMaj2', b]]) bot.on('kicked', (r) => { kicks[n] = JSON.stringify(r) });
    if (MODE === 'update') {
      // serveur allumé : plugins/update/LEQG.jar (sans toucher à plugins/LEQG.jar), leqg-pack.txt à la racine
      fs.mkdirSync(path.join(DIR, 'plugins/update'), { recursive: true });
      fs.copyFileSync(J241, path.join(DIR, 'plugins/update/LEQG.jar'));
      fs.copyFileSync(PACK241, path.join(DIR, 'leqg-pack.txt'));
      const r = rcon('leqg redemarrer 15m mise à jour');
      check(/Compte à rebours lancé|lancé/.test(r), 'guide : « leqg redemarrer 15m mise à jour » accepté (2.4.0)', r.slice(0, 200));
      await sleep(1500);
      check(a.inbox.some((m) => /Arrêt du serveur dans 15 minutes/.test(m)), 'guide : la 2.4.0 annonce « Arrêt du serveur » (normal, dit le guide)',
        a.inbox.slice(-3).join(' | '));
      check(/Compte à rebours en cours/.test(rcon('leqg redemarrer')), 'guide : leqg redemarrer (état) marche encore en 2.4.0');
      rcon('leqg redemarrer 20s mise à jour'); // (le banc raccourcit les 15 minutes)
      check(await waitDead(), 'guide : la 2.4.0 arrête le serveur à la fin du compte à rebours');
      start(J240); // Minestrator le relance : plugins/LEQG.jar est encore celui de la 2.4.0
    } else {
      spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' });
      check(await waitDead(), 'guide : serveur complètement arrêté');
      fs.copyFileSync(PACK241, path.join(DIR, 'leqg-pack.txt'));
      start(J241); // plugins/LEQG.jar remplacé (start-test-server.sh copie le jar donné), puis Démarrer
    }
    await sleep(2000);

    // ── après : la console, les fichiers, leqg diag ──
    const log = logText();
    check(/Enabling LEQG v2\.4\.1\b/.test(log), 'après : « Enabling LEQG v2.4.1 »');
    if (MODE === 'update') {
      const u = path.join(DIR, 'plugins/update');
      check(!fs.existsSync(path.join(u, 'LEQG.jar')), 'après : plugins/update/ vidé par Paper', fs.existsSync(u) ? fs.readdirSync(u).join(',') : '(absent)');
      check(sha(path.join(DIR, 'plugins/LEQG.jar')) === sha(J241), 'après : plugins/LEQG.jar = la 2.4.1');
    }
    for (const [re, nom] of [
      [/\[LEQG\] config\.yml mis à jour avec la nouvelle version du plugin \(tu ne l'avais pas modifié\) ; l'ancienne version\s+est gardée dans plugins\/LEQG\/anciens\/config-/, 'config.yml mis à jour'],
      [/\[LEQG\] minijeux\.yml mis à jour avec la nouvelle version du plugin \(tu ne l'avais pas modifié\)/, 'minijeux.yml mis à jour'],
      [/\[LEQG\] moderation\.yml absent : fichier par défaut \(commenté\) recréé dans plugins\/LEQG\//, 'moderation.yml absent : recréé'],
      [/\[LEQG\] LEQG 2\.4\.1 prêt \(édition Survie\) — modules actifs : survie, chat, voice, minijeux, loupgarou\./, 'LEQG 2.4.1 prêt']]) {
      check(re.test(log), `console (guide) : « ${nom} »`, (log.split('\n').filter((l) => /\[LEQG\]/.test(l)).slice(0, 14).join(' / ')).slice(0, 900));
    }
    check(!/\bException\b|NoClassDefFound/.test(log), 'après : démarrage sans exception',
      log.split('\n').filter((l) => /Exception|NoClassDefFound/.test(l)).slice(0, 3).join(' / '));
    const h1 = {}; for (const f of FICHIERS) h1[f] = sha(path.join(LEQG, f));
    for (const f of ['survie.yml', 'chat.yml', 'voix.yml', 'loupgarou.yml']) check(h0[f] && h0[f] === h1[f], `après : ${f} inchangé (octet pour octet)`);
    check(h0['config.yml'] !== h1['config.yml'] && /\n  fin: redemarrage\n/.test(fs.readFileSync(path.join(LEQG, 'config.yml'), 'utf8')),
      'après : config.yml remplacé (fin: redemarrage)');
    check(h0['minijeux.yml'] !== h1['minijeux.yml'] && /carte: auto/.test(fs.readFileSync(path.join(LEQG, 'minijeux.yml'), 'utf8')),
      'après : minijeux.yml remplacé (carte: auto)');
    check(h1['moderation.yml'] !== null, 'après : moderation.yml créé');
    const anc = fs.existsSync(path.join(LEQG, 'anciens')) ? fs.readdirSync(path.join(LEQG, 'anciens')) : [];
    check(anc.some((f) => /^config-.*\.yml$/.test(f)) && anc.some((f) => /^minijeux-.*\.yml$/.test(f)), 'après : anciens/ garde config et minijeux', anc.join(','));
    const diag = rcon('leqg diag');
    check(/✔ Maintenance : désactivée \(tout le monde peut entrer\)/.test(diag), 'leqg diag : « ✔ Maintenance : désactivée (tout le monde peut entrer) »');
    // (MiniJeuxTest, le plugin des relevés du banc, ajoute un seul ⚠ « Crochets de test » : il n'existe pas en vrai)
    const alertes = diag.split('\n').filter((l) => /⚠|✘/.test(l) && !/Crochets de test des passages/.test(l));
    check(/Tout est en ordre ✔/.test(diag) || (alertes.length === 0 && /Crochets de test des passages/.test(diag)),
      'leqg diag : « Tout est en ordre ✔ » (hors le ⚠ du plugin de test du banc)', alertes.join(' / ').slice(0, 600));
    check(/2\.4\.1/.test(rcon('leqg info')), 'leqg info : 2.4.1');

    // ── la survie de chacun ──
    for (const n of ['AmiMaj1', 'AmiMaj2']) {
      const x = await join(n);
      await sleep(2000);
      check(dim(n) === 'minecraft:overworld', `${n} : en survie`, dim(n));
      const d = nbtDiff(avant[n].n, nbt(n, `${MODE}-${n}-apres`));
      check(d.length === 0, `${n} : copie NBT identique`, d.join(' | ').slice(0, 600));
      const c = rcon(`mjtest etat ${n} ${MODE}-${n}-apres`, `mjtest comparer ${n} ${avant[n].e} ${MODE}-${n}-apres`);
      check(/objets identiques/.test(c), `${n} : inventaire et coffre de l'Ender identiques (MiniJeuxTest)`, c.trim().split('\n').pop());
      const p1 = await progres(avant[n].id);
      const g = Object.keys(p1).filter((k) => JSON.stringify(avant[n].adv[k]) !== JSON.stringify(p1[k]));
      check(g.length === 0, `${n} : progrès identiques`, g.join(' | '));
      await quit(x);
    }

    // ── la 2.4.1 en marche : maintenance puis redémarrage, toujours en maintenance au retour ──
    const r2 = rcon('leqg maintenance 5m redemarrer 10s essai apres mise a jour');
    check(/Compte à rebours lancé/.test(r2), '2.4.1 : leqg maintenance 5m redemarrer 10s', r2.slice(0, 200));
    check(await waitDead(), '2.4.1 : le serveur redémarre');
    start(J241);
    check(/Maintenance ACTIVE/.test(rcon('leqg diag serveur')), '2.4.1 : relancé, toujours en maintenance');
    rcon('maintenance off');
    check(/Maintenance : désactivée/.test(rcon('leqg diag serveur')), '2.4.1 : maintenance off');
  } catch (e) {
    check(false, 'le banc a planté', e.stack);
  }
  try { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }); } catch (e) { /* déjà arrêté */ }
  process.exit(L.summary() ? 1 : 0);
})();
