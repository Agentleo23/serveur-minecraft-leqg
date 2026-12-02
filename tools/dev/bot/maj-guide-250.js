// Mise à jour 2.4.1 → 2.5.0 rejouée à la lettre selon docs/DEPLOIEMENT-MINESTRATOR.md § 14 (« La façon simple, sans
// couper le jeu » puis « Passer de la 2.4.1 à la 2.5.0 »), sur un serveur 2.4.1 avec un monde et des joueurs.
//   1. serveur ALLUMÉ, plugins/LEQG.jar remplacé par la 2.5.0, leqg-pack.txt remplacé ; leqg diag : « Nouvelle version de
//      LEQG posée (2.5.0) » ; « leqg redemarrer 15m mise à jour » (raccourci ensuite à 20 s) ; le serveur s'arrête et il est
//      relancé comme Minestrator ; la console (discord.yml recréé, « modules actifs : … discord ») ; leqg diag : « Discord :
//      module désactivé » et « Tout est en ordre ✔ » ; aucun port de l'API ouvert ;
//   3. discord.yml : actif: true, port → leqg reload : « Nouveau mot de passe … » et « API ouverte sur le port … » ;
//   4. leqg discord secret : où, 4 premiers caractères, jamais le secret ;
//   6. le client du vrai bot (api.js) passe : leqg discord diag « Dernière requête du bot », leqg diag « Discord : relié »,
//      toujours « Tout est en ordre ✔ » ;
//   et chacun retrouve sa survie à l'identique (copie NBT, relevé MiniJeuxTest, progrès).
// Usage : LEQG_TEST_CACHE=<cache> PORT=… RCON=… API=… node maj-guide-250.js <dossier> <LEQG-2.4.1.jar> <LEQG-2.5.0.jar>
//         <leqg-pack.txt 2.4.1> <MiniJeuxTest.jar> <api.js du bot>
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync, spawnSync } = require('child_process');

const [DIR, J241, J250, PACK241, MJT, APIJS] = process.argv.slice(2);
if (!APIJS) { console.error('usage : maj-guide-250.js <dossier> <2.4.1.jar> <2.5.0.jar> <pack241.txt> <MiniJeuxTest.jar> <api.js du bot>'); process.exit(2) }
const PORT = process.env.PORT; const RCONP = process.env.RCON; const API = Number(process.env.API);
const L = require('./bot-lib');
const { sleep } = L;
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);
const TOOLS = path.join(__dirname, '..');
const OUT = path.join(DIR + '-releves'); fs.mkdirSync(OUT, { recursive: true });
const rcon = (...c) => { try { return L.rcon(...c); } catch (e) { return String(e.stdout || e.message); } };
const logText = () => { try { return fs.readFileSync(path.join(DIR, 'server.log'), 'utf8'); } catch (e) { return ''; } };
const LEQG = path.join(DIR, 'plugins/LEQG');
const sha = (f) => fs.existsSync(f) ? crypto.createHash('sha1').update(fs.readFileSync(f)).digest('hex') : null;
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
/** Les ports TCP en écoute du processus Java du serveur (sockets de /proc/<pid>/fd croisés avec /proc/net/tcp*). */
function portsJava () {
  const kids = spawnSync('pgrep', ['-P', pid()], { encoding: 'utf8' }).stdout.trim().split(/\s+/).filter(Boolean);
  const inodes = new Set();
  for (const k of kids) {
    let fds = []; try { fds = fs.readdirSync(`/proc/${k}/fd`); } catch (e) { continue; }
    for (const f of fds) { try { const m = fs.readlinkSync(`/proc/${k}/fd/${f}`).match(/^socket:\[(\d+)\]$/); if (m) inodes.add(m[1]); } catch (e) { /* fermé */ } }
  }
  const ports = new Set();
  for (const t of ['/proc/net/tcp', '/proc/net/tcp6']) {
    let lignes = []; try { lignes = fs.readFileSync(t, 'utf8').trim().split('\n').slice(1); } catch (e) { continue; }
    for (const l of lignes) {
      const c = l.trim().split(/\s+/);
      if (c[3] === '0A' && inodes.has(c[9])) ports.add(parseInt(c[1].split(':')[1], 16));
    }
  }
  return [...ports].sort((x, y) => x - y);
}
async function join (name) { const b = L.createBot(name); await L.waitSpawn(b, 60000); await sleep(1500); return b; }
async function quit (b) { try { b.quit(); } catch (e) { /* déjà parti */ } await sleep(1200); }
const FICHIERS = ['config.yml', 'minijeux.yml', 'survie.yml', 'chat.yml', 'voix.yml', 'loupgarou.yml', 'moderation.yml'];
const diagOk = (diag) => {
  // (MiniJeuxTest, le plugin des relevés du banc, ajoute un seul ⚠ « Crochets de test » : il n'existe pas en vrai)
  const alertes = diag.split('\n').filter((l) => /⚠|✘/.test(l) && !/Crochets de test des passages/.test(l));
  return { ok: /Tout est en ordre ✔/.test(diag) || (alertes.length === 0 && /Crochets de test des passages/.test(diag)), alertes };
};

(async () => {
  try {
    // ── un serveur 2.4.1 (pack publié), avec un monde et des joueurs ──
    fs.rmSync(DIR, { recursive: true, force: true });
    fs.mkdirSync(path.join(DIR, 'plugins'), { recursive: true });
    fs.copyFileSync(MJT, path.join(DIR, 'plugins/MiniJeuxTest.jar'));
    fs.copyFileSync(PACK241, path.join(DIR, 'leqg-pack.txt'));
    start(J241);
    check(/Enabling LEQG v2\.4\.1/.test(logText()), 'avant : LEQG 2.4.1 démarré');
    rcon('time set day', 'weather clear', 'gamerule spawn_monsters false', 'gamerule advance_time false',
      'execute in minecraft:overworld run forceload add 296 296 324 324');
    await sleep(3000);
    rcon('execute in minecraft:overworld run fill 298 120 298 322 120 322 minecraft:smooth_stone',
      'execute in minecraft:overworld run fill 298 121 298 322 126 322 minecraft:air');
    const admin = await join('AdminMaj'); rcon('op AdminMaj');
    const a = await join('AmiMaj1');
    const avant = {};
    let i = 0;
    for (const n of ['AdminMaj', 'AmiMaj1']) {
      rcon(`effect clear ${n}`, `gamemode survival ${n}`, `execute in minecraft:overworld run tp ${n} ${301.5 + 2 * i++} 121 301.5 0 0`);
      await sleep(1500);
      rcon(`mjtest remplir ${n}`, `advancement grant ${n} only minecraft:story/mine_stone`);
      await sleep(1500);
      const id = uuidOf(n);
      avant[n] = { id, n: nbt(n, `${n}-avant`), e: releve(n, `${n}-avant`), adv: await progres(id) };
    }
    const h0 = {}; for (const f of FICHIERS) h0[f] = sha(path.join(LEQG, f));
    check(!fs.existsSync(path.join(LEQG, 'discord.yml')), 'avant : pas de discord.yml (2.4.1)');
    const portsAvant = portsJava();

    // ── § 14, façon simple : serveur allumé, LEQG.jar remplacé, leqg-pack.txt remplacé ──
    fs.copyFileSync(J250, path.join(DIR, 'plugins/LEQG.jar'));
    const pack = fs.readFileSync(PACK241, 'utf8').replace(/version 2\.4\.1/, 'version 2.5.0');
    fs.writeFileSync(path.join(DIR, 'leqg-pack.txt'), pack);
    await sleep(1000);
    const d0 = rcon('leqg diag');
    check(/Nouvelle version de LEQG posée \(2\.5\.0\)/.test(d0), 'guide 3 : leqg diag « Nouvelle version de LEQG posée (2.5.0) »',
      d0.split('\n').filter((l) => /LEQG\.jar|version/i.test(l)).join(' / ').slice(0, 300));
    check(/2\.4\.1/.test(rcon('leqg info')), 'guide 2 : la 2.4.1 tourne toujours (rien ne change en jeu)');
    const r = rcon('leqg redemarrer 15m mise à jour');
    check(/lancé|Compte à rebours/.test(r), 'guide 4 : « leqg redemarrer 15m mise à jour » accepté', r.slice(0, 200));
    rcon('leqg redemarrer 20s mise à jour'); // (le banc raccourcit les 15 minutes)
    check(await waitDead(), 'guide 4 : le serveur s\'arrête à la fin du compte à rebours');
    start(J250); // Minestrator le relance (plugins/LEQG.jar est déjà la 2.5.0)
    await sleep(2000);

    // ── après : la console, leqg diag, aucun port de plus ──
    const log = logText();
    check(/Enabling LEQG v2\.5\.0\b/.test(log), 'après : « Enabling LEQG v2.5.0 »');
    for (const [re, nom] of [
      [/\[LEQG\] discord\.yml absent : fichier par défaut \(commenté\) recréé dans plugins\/LEQG\//, 'discord.yml absent : fichier par défaut (commenté) recréé'],
      [/\[LEQG\] LEQG 2\.5\.0 prêt \(édition Survie\) — modules actifs : survie, chat, voice, minijeux, loupgarou, discord\./, 'LEQG 2.5.0 prêt … discord']]) {
      check(re.test(log), `guide 1 (console) : « ${nom} »`, (log.split('\n').filter((l) => /\[LEQG\]/.test(l)).slice(0, 16).join(' / ')).slice(0, 900));
    }
    check(!/\bException\b|NoClassDefFound/.test(log), 'après : démarrage sans exception',
      log.split('\n').filter((l) => /Exception|NoClassDefFound/.test(l)).slice(0, 3).join(' / '));
    const h1 = {}; for (const f of FICHIERS) h1[f] = sha(path.join(LEQG, f));
    for (const f of FICHIERS) check(h0[f] === h1[f], `après : ${f} inchangé`);
    const yml = fs.readFileSync(path.join(LEQG, 'discord.yml'), 'utf8');
    check(/^actif: false$/m.test(yml) && /^ {2}port: 0$/m.test(yml), 'après : discord.yml créé, désactivé, port 0');
    check(!fs.existsSync(path.join(LEQG, 'discord/secret.txt')), 'après : pas de secret tant que le module est éteint');
    const portsApres = portsJava();
    check(JSON.stringify(portsAvant) === JSON.stringify(portsApres), 'après : aucun port TCP de plus (module éteint)',
      `${portsAvant} → ${portsApres}`);
    let d1 = rcon('leqg diag');
    check(/ℹ Discord : module désactivé \(discord\.yml : actif: false\)/.test(d1), 'guide 1 : « ℹ Discord : module désactivé (discord.yml : actif: false) »',
      d1.split('\n').filter((l) => /Discord/.test(l)).join(' / '));
    let o = diagOk(d1);
    check(o.ok, 'guide 1 : leqg diag « Tout est en ordre ✔ »', o.alertes.join(' / ').slice(0, 600));
    check(!/Nouvelle version de LEQG posée/.test(d1), 'guide 5 : plus de « Nouvelle version de LEQG posée »');

    // ── 3. allumer le lien ──
    fs.writeFileSync(path.join(LEQG, 'discord.yml'), yml.replace(/^actif: false$/m, 'actif: true').replace(/^ {2}port: 0$/m, `  port: ${API}`));
    const rl = rcon('leqg reload');
    await sleep(1000);
    const log2 = logText();
    check(/\[LEQG\] \[Discord\] Nouveau mot de passe pour le bot créé dans plugins\/LEQG\/discord\/secret\.txt/.test(log2),
      'guide 3 : « Nouveau mot de passe pour le bot créé dans plugins/LEQG/discord/secret.txt … »', rl.slice(0, 200));
    check(new RegExp(`\\[LEQG\\] \\[Discord\\] API ouverte sur le port ${API} \\(adresses autorisées : toutes\\)\\.`).test(log2),
      `guide 3 : « API ouverte sur le port ${API} (adresses autorisées : toutes). »`);
    check(portsJava().includes(API), 'guide 3 : le port de l\'API est ouvert');

    // ── 4. le mot de passe ──
    const secret = fs.readFileSync(path.join(LEQG, 'discord/secret.txt'), 'utf8').trim();
    const ds = rcon('leqg discord secret');
    check(ds.includes('plugins/LEQG/discord/secret.txt') && ds.includes(secret.slice(0, 4)) && !ds.includes(secret.slice(0, 8)),
      'guide 4 : leqg discord secret dit où, 4 premiers caractères seulement', ds.slice(0, 300));
    const mode = (fs.statSync(path.join(LEQG, 'discord/secret.txt')).mode & 0o777).toString(8);
    check(mode === '600', 'guide 4 : secret.txt en 600', mode);

    // ── 6. le bot (son vrai client) passe ──
    const bot = await import(APIJS);
    const cl = bot.creerClient({ hote: '127.0.0.1', port: API, secret });
    const e = await cl.appeler('etat');
    check(e.statut === 200 && e.reponse.version === '2.5.0', 'guide 6 : le client du bot lit l\'état', JSON.stringify(e).slice(0, 200));
    const ev = await cl.appeler('evenements', { depuis: 0 });
    const types = (ev.reponse?.evenements || []).map((x) => x.type);
    // module allumé par leqg reload (pas au démarrage) et jamais allumé avant : pas de « demarrage » ni de « mise-a-jour »
    // (rien d'ancien à annoncer ; la prochaine mise à jour, elle, sera annoncée)
    check(ev.statut === 200 && types.length === 0 && ev.reponse.dernier === 0, 'événements : journal neuf et vide à l\'activation', types.join(','));
    check(fs.readFileSync(path.join(LEQG, 'discord/etat.yml'), 'utf8').includes('2.5.0'), 'discord/etat.yml retient la 2.5.0 (pour annoncer la suivante)');
    check(!types.some((t) => /commande|chat/.test(t)), 'aucune commande ni chat dans les événements', types.join(','));
    const dd = rcon('leqg discord diag');
    check(/✔ Dernière requête du bot il y a \d+ s \(evenements|etat/.test(dd), 'guide 6 : « ✔ Dernière requête du bot il y a … »',
      dd.split('\n').filter((l) => /Dernière|bot/.test(l)).join(' / ').slice(0, 300));
    d1 = rcon('leqg diag');
    check(/✔ Discord : relié, le bot est passé il y a \d+ s/.test(d1), 'guide 6 : « ✔ Discord : relié, le bot est passé il y a … »',
      d1.split('\n').filter((l) => /Discord/.test(l)).join(' / '));
    o = diagOk(d1);
    check(o.ok, 'guide 6 : leqg diag toujours « Tout est en ordre ✔ »', o.alertes.join(' / ').slice(0, 600));
    const lg = logText() + fs.readFileSync(path.join(DIR, 'logs/latest.log'), 'utf8');
    check(!lg.includes(secret) && !lg.includes(secret.slice(0, 10)), 'le secret n\'est dans aucun journal');

    // ── la survie de chacun ──
    for (const n of ['AdminMaj', 'AmiMaj1']) {
      const x = await join(n);
      await sleep(2000);
      const d = nbtDiff(avant[n].n, nbt(n, `${n}-apres`));
      check(d.length === 0, `${n} : copie NBT identique`, d.join(' | ').slice(0, 600));
      const c = rcon(`mjtest etat ${n} ${n}-apres`, `mjtest comparer ${n} ${avant[n].e} ${n}-apres`);
      check(/objets identiques/.test(c), `${n} : inventaire et coffre de l'Ender identiques (MiniJeuxTest)`, c.trim().split('\n').pop());
      const p1 = await progres(avant[n].id);
      const g = Object.keys(p1).filter((k) => JSON.stringify(avant[n].adv[k]) !== JSON.stringify(p1[k]));
      check(g.length === 0, `${n} : progrès identiques`, g.join(' | '));
      await quit(x);
    }
    void admin; void a;
  } catch (e) {
    check(false, 'le banc a planté', e.stack);
  }
  try { spawnSync(path.join(TOOLS, 'stop-test-server.sh'), [DIR, RCONP], { stdio: 'inherit' }); } catch (e) { /* déjà arrêté */ }
  process.exit(L.summary() ? 1 : 0);
})();
