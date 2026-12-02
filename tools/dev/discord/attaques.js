#!/usr/bin/env node
// Contre-vérification sceptique de l'API Discord (attaques en plus de D10 de faux-bot.js), contre un serveur préparé par
// « faux-bot.js preparer » (module actif) et allumé :
//   API=26303 RCON=26302 [BOT_API=<bot-leqg>/src/features/minecraft/api.js] \
//     node tools/dev/discord/attaques.js <dossier-serveur> tools/dev/discord/client.js [A1,A2,…]
// A1 horloge ±, A2 JSON piégés sans secret, A3 méthodes/chemins/HTTP bizarres/pipelining, A4 envoi lent soutenu depuis
// une adresse pendant que le bot interroge, A5 flot de mauvais secrets depuis 800 adresses (jeu, console), A6 flot de
// requêtes valides, A7 2 000 connexions vides, A8 rejeu après réouverture de l'API (leqg reload, port changé),
// A10 le client du vrai bot (si BOT_API), A9 journaux (secret, piles d'exception).
'use strict';
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const net = require('node:net');
const path = require('node:path');
const crypto = require('node:crypto');
const [DIR, CLIENT, QUOI = 'tout'] = process.argv.slice(2);
const c = require(path.resolve(CLIENT));
const API = Number(process.env.API || 26303);
const RCON = Number(process.env.RCON || 26302);
const OUTILS = path.resolve(path.dirname(CLIENT), '..');
const SECRET = path.join(DIR, 'plugins/LEQG/discord/secret.txt');
let ok = 0, ko = 0; const rates = [];
const dormir = (ms) => new Promise((r) => setTimeout(r, ms));
function verifier(nom, cond, detail = '') {
  if (cond) { ok++; console.log(`  ✔ ${nom}${detail ? ' — ' + detail : ''}`); } else { ko++; rates.push(nom); console.log(`  ✘ ${nom}${detail ? ' — ' + detail : ''}`); }
}
function rcon(cmd) { return execFileSync('python3', [path.join(OUTILS, 'rcon.py'), '--port', String(RCON), '--password', 'test', cmd], { encoding: 'utf8', timeout: 30000 }); }
const k = () => c.cles(fs.readFileSync(SECRET, 'utf8'));
const api = (op, args = {}, extra = {}) => c.appeler({ port: API, cles: k(), op, args, ...extra });
const log = () => fs.readFileSync(path.join(DIR, 'logs/latest.log'), 'utf8');

/** Envoie des octets bruts, rend { donnees, ms, ferme } */
function brut(octets, { attendreMs = 7000, localAddress } = {}) {
  return new Promise((resolve) => {
    const t0 = Date.now();
    const bufs = [];
    const s = net.connect({ port: API, host: '127.0.0.1', localAddress }, () => { if (octets) s.write(octets); });
    s.on('data', (d) => bufs.push(d));
    s.on('error', () => {});
    const fin = () => resolve({ donnees: Buffer.concat(bufs).toString('latin1'), ms: Date.now() - t0 });
    s.on('close', fin);
    setTimeout(() => { s.destroy(); }, attendreMs);
  });
}
const est404 = (r) => /^HTTP\/1\.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n$/.test(r.donnees);
const muet = (r) => r.donnees === '' || est404(r);

async function mspt() {
  const s = rcon('mspt');
  return s.replace(/§./g, '').trim().split('\n').slice(0, 3).join(' | ');
}
async function tpsCourt(ms) {
  // échantillonne le dernier tick publié chaque seconde ; rend le pire écart vu (le thread principal publie chaque 1 s)
  const fin = Date.now() + ms; let pire = 0; let vus = 0;
  while (Date.now() < fin) {
    const r = await api('etat');
    if (r.statut === 200) { vus++; pire = Math.max(pire, r.reponse.maintenant - r.reponse.dernierTick); }
    await dormir(1000);
  }
  return { pire, vus };
}

const A = {};
A.A1 = async () => {
  console.log('▶ A1 horloge -2 min, +61 s, -61 s, +59 s');
  let r = await api('etat', {}, { t: Date.now() - 120000 });
  verifier('A1-1 -2 min : « horloge » chiffré', r.statut === 200 && r.reponse.erreur === 'horloge', JSON.stringify(r.reponse));
  r = await api('etat', {}, { t: Date.now() + 61500 });
  verifier('A1-2 +61,5 s : refusé', r.reponse?.erreur === 'horloge');
  r = await api('etat', {}, { t: Date.now() + 55000 });
  verifier('A1-3 +55 s : accepté', r.statut === 200 && !r.reponse.erreur);
};
A.A2 = async () => {
  console.log('▶ A2 JSON piégés sans secret');
  const corps = [
    ['imbrication 60 000', '['.repeat(60000)],
    ['objets imbriqués', '{"a":'.repeat(10000) + '1' + '}'.repeat(10000)],
    ['nombre géant', '{"v":1,"t":1e999999999,"n":"AAAAAAAAAAAAAAAA","c":"AAAAAAAAAAAAAAAAAAAAAA"}'],
    ['nombre minuscule', '{"v":1,"t":1e-999999999,"n":"AAAAAAAAAAAAAAAA","c":"AAAAAAAAAAAAAAAAAAAAAA"}'],
    ['v géant', '{"v":99999999999999999999999999999,"t":1,"n":"x","c":"y"}'],
    ['binaire', crypto.randomBytes(5000)],
    ['UTF-8 invalide', Buffer.from([0xff, 0xfe, 0x7b, 0x22, 0xc3])],
    ['base64 invalide', '{"v":1,"t":' + Date.now() + ',"n":"!!!!","c":"@@@@"}'],
    ['nonce 11 octets', '{"v":1,"t":' + Date.now() + ',"n":"' + c.b64(crypto.randomBytes(11)) + '","c":"' + c.b64(crypto.randomBytes(40)) + '"}'],
    ['vide', ''],
    ['null', 'null'],
    ['clés en double', '{"v":1,"v":1,"t":1,"n":"x","c":"y"}'],
  ];
  for (const [nom, b] of corps) {
    const r = await c.poster({ port: API, corps: b });
    verifier('A2 ' + nom + ' : 404 vide', r.statut === 404 && r.corps === '', `${r.statut} ${r.erreur ?? ''}`);
  }
  verifier('A2 l\'API répond toujours', (await api('etat')).statut === 200);
};
A.A3 = async () => {
  console.log('▶ A3 méthodes, chemins, versions HTTP');
  const essais = [
    'HEAD /leqg/v1 HTTP/1.1\r\nHost: x\r\n\r\n',
    'PUT /leqg/v1 HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}',
    'OPTIONS * HTTP/1.1\r\n\r\n',
    'DELETE /leqg/v1 HTTP/1.1\r\n\r\n',
    'CONNECT 127.0.0.1:22 HTTP/1.1\r\n\r\n',
    'GET /leqg/v1 HTTP/1.1\r\n\r\n',
    'POST /leqg/v1/ HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}',
    'POST /LEQG/v1 HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}',
    'POST /leqg/v1?x=1 HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}',
    'POST //leqg/v1 HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}',
    'POST http://a/leqg/v1 HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}',
    'POST /leqg/v1 HTTP/2.0\r\nContent-Length: 2\r\n\r\n{}',
    'PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n',
    'POST  /leqg/v1 HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}',
    'POST /leqg/v1 HTTP/1.1\r\nContent-Length: -1\r\n\r\n',
    'POST /leqg/v1 HTTP/1.1\r\nContent-Length: 99999999999\r\n\r\n',
    'POST /leqg/v1 HTTP/1.1\r\nContent-Length: 2\r\nContent-Length: 3\r\n\r\n{}',
    'POST /leqg/v1 HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n2\r\n{}\r\n0\r\n\r\n',
    'POST /leqg/v1 HTTP/1.1\r\nX: ' + 'a'.repeat(9000) + '\r\n\r\n',
    '\r\n\r\n',
    'SSH-2.0-OpenSSH_9.0\r\n',
    '\x16\x03\x01\x02\x00\x01\x00\x01\xfc\x03\x03' + 'x'.repeat(40), // début de TLS ClientHello
  ];
  for (const e of essais) {
    const r = await brut(Buffer.from(e, 'latin1'), { attendreMs: 7000 });
    verifier('A3 ' + JSON.stringify(e.slice(0, 40)) + ' : 404 vide ou fermé', muet(r) && !/leqg|json|java|paper/i.test(r.donnees), `${r.ms} ms ${JSON.stringify(r.donnees.slice(0, 60))}`);
  }
  // pipelining : deux requêtes dans une connexion → une seule réponse
  const k1 = k();
  const req = (op) => { const b = Buffer.from(c.scellerRequete(k1, Date.now(), crypto.randomBytes(12), JSON.stringify({ op, args: {} }))); return Buffer.concat([Buffer.from(`POST /leqg/v1 HTTP/1.1\r\nContent-Length: ${b.length}\r\n\r\n`), b]); };
  const r = await brut(Buffer.concat([req('etat'), req('etat')]));
  verifier('A3 pipelining : une seule réponse', (r.donnees.match(/HTTP\/1\.1 /g) || []).length === 1, `${(r.donnees.match(/HTTP\/1\.1 /g) || []).length}`);
  verifier('A3 l\'API répond toujours', (await api('etat')).statut === 200);
};
A.A4 = async () => {
  console.log('▶ A4 slowloris soutenu depuis 127.0.0.3 (30 s) pendant que le bot interroge chaque seconde');
  let fini = false; let ouvertes = 0;
  const lent = async () => {
    while (!fini) {
      await new Promise((resolve) => {
        const s = net.connect({ port: API, host: '127.0.0.1', localAddress: '127.0.0.3' }, () => { ouvertes++; s.write('POST /leqg/v1 HTTP/1.1\r\n'); });
        s.on('error', () => {}); s.on('close', resolve);
        const iv = setInterval(() => { if (fini) { s.destroy(); } else s.write('X'); }, 1000);
        s.on('close', () => clearInterval(iv));
      });
    }
  };
  const boucles = []; for (let i = 0; i < 40; i++) boucles.push(lent());
  await dormir(1500);
  let reussis = 0, rates = 0;
  const fin = Date.now() + 30000;
  while (Date.now() < fin) { const r = await api('etat'); if (r.statut === 200) reussis++; else rates++; await dormir(1000); }
  fini = true; await Promise.all(boucles);
  verifier('A4 le bot passe au moins 1 fois sur 2 pendant le slowloris', reussis >= rates, `${reussis} réussies, ${rates} ratées, ${ouvertes} connexions lentes`);
  await dormir(6000);
  rcon('leqg discord debloquer');
};
A.A5 = async () => {
  console.log('▶ A5 flot de requêtes à mauvais secret depuis 200 adresses (30 s), mesure du jeu');
  const avantLignes = (log().match(/\[Discord\] L'adresse/g) || []).length;
  const faux = c.cles(c.b64(crypto.randomBytes(32)));
  let fini = false; let n = 0;
  const boucle = async (i) => { while (!fini) { await c.appeler({ port: API, cles: faux, op: 'etat', localAddress: `127.0.${1 + (i % 4)}.${10 + ((n++) % 200)}` }); } };
  const m0 = await mspt();
  const bs = []; for (let i = 0; i < 16; i++) bs.push(boucle(i));
  const t = await tpsCourt(25000);
  const m1 = await mspt();
  fini = true; await Promise.all(bs);
  const lignes = (log().match(/\[Discord\] L'adresse/g) || []).length - avantLignes;
  verifier('A5 le jeu tick toujours (pire écart du dernier tick < 2 s)', t.pire < 2000 && t.vus > 10, `pire ${t.pire} ms, ${t.vus} lectures, ${n} requêtes`);
  console.log(`    mspt avant : ${m0}\n    mspt pendant : ${m1}\n    lignes « L'adresse … a raté » : ${lignes}`);
  rcon('leqg discord debloquer');
};
A.A6 = async () => {
  console.log('▶ A6 flot de requêtes VALIDES (16 en parallèle, 25 s), mesure du jeu');
  let fini = false; let n = 0, okn = 0;
  const boucle = async () => { while (!fini) { const r = await api(n % 2 ? 'etat' : 'evenements', { depuis: 0 }); n++; if (r.statut === 200) okn++; } };
  const bs = []; for (let i = 0; i < 16; i++) bs.push(boucle());
  await dormir(3000);
  const m1 = await mspt();
  await dormir(20000);
  fini = true; await Promise.all(bs);
  console.log(`    ${n} requêtes, ${okn} OK ; mspt pendant : ${m1}`);
  verifier('A6 le serveur suit', okn > 100, `${okn}`);
};
A.A7 = async () => {
  console.log('▶ A7 2 000 connexions ouvertes-fermées sans rien envoyer');
  const ps = [];
  for (let i = 0; i < 2000; i++) { ps.push(new Promise((r) => { const s = net.connect(API, '127.0.0.1', () => s.destroy()); s.on('error', () => r()); s.on('close', () => r()); })); if (i % 100 === 99) await Promise.all(ps.splice(0)); }
  await Promise.all(ps);
  verifier('A7 l\'API répond toujours', (await api('etat')).statut === 200);
};
A.A9 = async () => {
  console.log('▶ A9 journaux : pas de secret, pas de pile d\'exception');
  const s = fs.readFileSync(SECRET, 'utf8').trim();
  const l = log();
  verifier('A9-1 secret absent de latest.log', !l.includes(s) && !l.includes(s.slice(0, 12)));
  const pile = l.split('\n').filter((x) => /Exception|Error|at fr\.leqg\.discord|StackOverflow/.test(x) && /discord|LEQG-discord/i.test(x));
  verifier('A9-2 aucune exception du module dans latest.log', pile.length === 0, pile.slice(0, 3).join(' / '));
  const autres = fs.readdirSync(path.join(DIR, 'logs')).filter((f) => f.endsWith('.log') || f.endsWith('.txt'));
  let trouve = false;
  for (const f of autres) if (fs.readFileSync(path.join(DIR, 'logs', f), 'latin1').includes(s)) trouve = true;
  verifier('A9-3 secret absent de tous les journaux', !trouve);
  const cons = fs.readFileSync(path.join(DIR, 'server.log'), 'utf8');
  verifier('A9-4 secret absent de la sortie console (server.log)', !cons.includes(s));
  const pileC = cons.split('\n').filter((x) => /StackOverflow|Exception in thread|LEQG-discord/.test(x));
  verifier('A9-5 aucune pile d\'exception dans la console', pileC.length === 0, pileC.slice(0, 3).join(' / '));
};

A.A8 = async () => {
  console.log('▶ A8 requête captée avant un leqg reload qui change le port, rejouée après (nonce oublié)');
  const yml = path.join(DIR, 'plugins/LEQG/discord.yml');
  const avant = fs.readFileSync(yml, 'utf8');
  const kk = k(); const t = Date.now(); const nonce = crypto.randomBytes(12);
  const corps = c.scellerRequete(kk, t, nonce, '{"op":"etat","args":{}}');
  let r = await c.poster({ port: API, corps });
  verifier('A8-1 la requête passe une fois', r.statut === 200);
  fs.writeFileSync(yml, avant.replace(/^ {2}port: \d+$/m, `  port: ${API + 10}`));
  rcon('leqg reload');
  await dormir(1500);
  r = await c.poster({ port: API + 10, corps });
  let ouverte = null; try { ouverte = c.ouvrirReponse(kk, r.corps, t, c.b64(nonce)); } catch {}
  verifier('A8-2 rejouée après réouverture : refusée (404 ou « horloge »)', r.statut === 404 || (ouverte && JSON.parse(ouverte.clair).erreur === 'horloge'), `${r.statut} ${ouverte ? ouverte.clair.slice(0, 80) : ''}`);
  const r2 = await c.appeler({ port: API + 10, cles: kk, op: 'etat' });
  verifier('A8-3 une requête neuve passe sur le nouveau port', r2.statut === 200 && !r2.reponse.erreur);
  fs.writeFileSync(yml, avant);
  rcon('leqg reload');
  await dormir(1500);
  verifier('A8-4 retour au port d\'origine', (await api('etat')).statut === 200);
};
A.A10 = async () => {
  console.log('▶ A10 le client du vrai bot (api.js) contre le vrai plugin');
  if (!process.env.BOT_API) { console.log('  (BOT_API absent : sauté)'); return; }
  const bot = await import(path.resolve(process.env.BOT_API));
  const cl = bot.creerClient({ hote: '127.0.0.1', port: API, secret: fs.readFileSync(SECRET, 'utf8').trim() });
  const e = await cl.appeler('etat');
  verifier('A10-1 etat', e.statut === 200 && typeof e.reponse.version === 'string', JSON.stringify(e).slice(0, 120));
  const ev = await cl.appeler('evenements', { depuis: 0 });
  verifier('A10-2 evenements', ev.statut === 200 && Array.isArray(ev.reponse.evenements), `${ev.reponse?.evenements?.length} événements`);
};

(async () => {
  const liste = QUOI === 'tout' ? ['A1', 'A2', 'A3', 'A4', 'A5', 'A6', 'A7', 'A8', 'A10', 'A9'] : QUOI.split(',');
  for (const q of liste) await A[q]();
  console.log(`\nRésultat : ${ok}/${ok + ko}${rates.length ? ' — ratés : ' + rates.join(', ') : ''}`);
  process.exit(ko ? 1 : 0);
})();
