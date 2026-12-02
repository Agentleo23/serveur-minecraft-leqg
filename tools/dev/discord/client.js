// Client de référence de l'API Discord de LEQG (docs/dev/DISCORD.md § 2.3), sans dépendance (node:crypto, node:http).
// C'est ce fichier que le bot « le QG » reprend (src/features/minecraft/api.js) : il chiffre une requête, l'envoie en
// POST /leqg/v1 et déchiffre la réponse. Le faux bot du banc (faux-bot.js) et les vecteurs communs l'utilisent.
//
//   const { cles, appeler } = require('./client.js');
//   const k = cles(process.env.MC_SECRET);
//   const r = await appeler({ hote: 'localhost', port: 26310, cles: k, op: 'etat' });
//   // r.statut = 200 et r.reponse = { version, joueurs, … } ; ou r.statut = 404 (mauvais secret, rejeu…) ;
//   // ou r.erreur = 'ECONNREFUSED' (serveur éteint)
'use strict';
const crypto = require('node:crypto');
const http = require('node:http');

const VERSION = 1;
const INFO_REQUETE = 'leqg-discord-v1 requete';
const INFO_REPONSE = 'leqg-discord-v1 reponse';
const CHEMIN = '/leqg/v1';

const b64 = (buf) => Buffer.from(buf).toString('base64url');
const deb64 = (s) => Buffer.from(s, 'base64url');

/** Les deux clés (requête, réponse) tirées du secret (base64url de 32 octets) par HKDF-SHA256 sans sel. */
function cles(secretB64) {
  const secret = deb64(String(secretB64).trim());
  if (secret.length !== 32) throw new Error(`le secret doit faire 32 octets (trouvé : ${secret.length})`);
  const deriver = (info) => Buffer.from(crypto.hkdfSync('sha256', secret, Buffer.alloc(0), Buffer.from(info, 'utf8'), 32));
  return { requete: deriver(INFO_REQUETE), reponse: deriver(INFO_REPONSE) };
}

const aadRequete = (t, n) => `leqg1|${t}|${n}`;
const aadReponse = (tReq, nReq) => `leqg1|rep|${tReq}|${nReq}`;

function sceller(cle, t, nonce, aad, clair) {
  if (nonce.length !== 12) throw new Error('nonce de 12 octets attendu');
  const c = crypto.createCipheriv('aes-256-gcm', cle, nonce, { authTagLength: 16 });
  c.setAAD(Buffer.from(aad, 'utf8'));
  const chiffre = Buffer.concat([c.update(Buffer.from(clair, 'utf8')), c.final(), c.getAuthTag()]);
  return JSON.stringify({ v: VERSION, t, n: b64(nonce), c: b64(chiffre) });
}

/** Ouvre une enveloppe (texte JSON) ; lève une erreur { raison: 'FORME' | 'SECRET' } si elle est refusée. */
function ouvrir(cle, json, aadDe) {
  let o;
  try { o = JSON.parse(json); } catch { throw Object.assign(new Error('JSON illisible'), { raison: 'FORME' }); }
  if (!o || typeof o !== 'object' || o.v !== VERSION || !Number.isInteger(o.t) || typeof o.n !== 'string'
      || typeof o.c !== 'string') throw Object.assign(new Error('pas une enveloppe v1'), { raison: 'FORME' });
  const nonce = deb64(o.n);
  const tout = deb64(o.c);
  if (nonce.length !== 12 || tout.length < 16) throw Object.assign(new Error('tailles'), { raison: 'FORME' });
  const d = crypto.createDecipheriv('aes-256-gcm', cle, nonce, { authTagLength: 16 });
  d.setAAD(Buffer.from(aadDe(o.t, o.n), 'utf8'));
  d.setAuthTag(tout.subarray(tout.length - 16));
  try {
    const clair = Buffer.concat([d.update(tout.subarray(0, tout.length - 16)), d.final()]).toString('utf8');
    return { t: o.t, n: o.n, clair };
  } catch {
    throw Object.assign(new Error('tag invalide (mauvais secret ou message modifié)'), { raison: 'SECRET' });
  }
}

const scellerRequete = (k, t, nonce, clair) => sceller(k.requete, t, nonce, aadRequete(t, b64(nonce)), clair);
const scellerReponse = (k, tReq, nReq, t, nonce, clair) => sceller(k.reponse, t, nonce, aadReponse(tReq, nReq), clair);
const ouvrirRequete = (k, json) => ouvrir(k.requete, json, aadRequete);
const ouvrirReponse = (k, json, tReq, nReq) => ouvrir(k.reponse, json, () => aadReponse(tReq, nReq));

/** POST brut (corps en texte ou Buffer). Résout { statut, corps } ou { erreur } (jamais d'exception). */
function poster({ hote = '127.0.0.1', port, chemin = CHEMIN, methode = 'POST', corps = '', localAddress, delaiMs = 8000,
  entetes = {} }) {
  return new Promise((resolve) => {
    const data = Buffer.isBuffer(corps) ? corps : Buffer.from(corps, 'utf8');
    const req = http.request({ host: hote, port, path: chemin, method: methode, localAddress, agent: false,
      headers: { 'Content-Type': 'application/json', 'Content-Length': data.length, ...entetes } }, (res) => {
      const morceaux = [];
      res.on('data', (m) => morceaux.push(m));
      res.on('end', () => resolve({ statut: res.statusCode, corps: Buffer.concat(morceaux).toString('utf8'),
        entetes: res.headers }));
      res.on('error', (e) => resolve({ erreur: e.code || e.message }));
    });
    req.setTimeout(delaiMs, () => req.destroy(Object.assign(new Error('délai'), { code: 'DELAI' })));
    req.on('error', (e) => resolve({ erreur: e.code || e.message }));
    req.end(data);
  });
}

/**
 * Appelle une op : { statut: 200, reponse: {…} } ; { statut: 404 } (refus muet) ; { erreur: 'ECONNREFUSED' }.
 * Options de test : t (heure de la requête), nonce (Buffer), par, corpsBrut (envoie tel quel), localAddress.
 */
async function appeler({ hote, port, cles: k, op, args = {}, par, t = Date.now(), nonce = crypto.randomBytes(12),
  localAddress, corpsBrut }) {
  const clair = JSON.stringify(par ? { op, args, par } : { op, args });
  const corps = corpsBrut ?? scellerRequete(k, t, nonce, clair);
  const r = await poster({ hote, port, corps, localAddress });
  if (r.erreur || r.statut !== 200) return { ...r, corpsEnvoye: corps };
  try {
    const o = ouvrirReponse(k, r.corps, t, b64(nonce));
    return { statut: 200, reponse: JSON.parse(o.clair), tReponse: o.t, corpsEnvoye: corps };
  } catch (e) {
    return { statut: 200, erreurReponse: e.message, corpsEnvoye: corps };
  }
}

module.exports = { VERSION, INFO_REQUETE, INFO_REPONSE, CHEMIN, b64, deb64, cles, aadRequete, aadReponse,
  scellerRequete, scellerReponse, ouvrirRequete, ouvrirReponse, poster, appeler };
