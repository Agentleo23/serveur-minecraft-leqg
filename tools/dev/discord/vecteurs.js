// Fabrique (ou vérifie) les vecteurs de test communs du protocole Discord de LEQG : vecteurs-discord-v1.json.
// Tout est fixe (secret de TEST, heures, nonces) : relancer donne le même fichier, octet pour octet.
// Le fichier est joué par JUnit (plugin/src/test/resources/vecteurs-discord-v1.json, EnveloppeTest) et par
// `node --test tools/dev/discord/client.test.js` ; la copie tools/dev/discord/vecteurs-discord-v1.json est celle à mettre dans le bot.
//
//   node tools/dev/discord/vecteurs.js            → écrit les deux copies
//   node tools/dev/discord/vecteurs.js --verifier → vérifie qu'elles sont à jour (code de sortie 1 sinon)
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const c = require('./client.js');

const ICI = __dirname;
const RACINE = path.resolve(ICI, '../../..');
const COPIES = [
  path.join(ICI, 'vecteurs-discord-v1.json'),
  path.join(RACINE, 'plugin/src/test/resources/vecteurs-discord-v1.json'),
];

const octets = (debut, n) => Buffer.from(Array.from({ length: n }, (_, i) => (debut + i) & 0xff));

function fabriquer() {
  const secret = c.b64(octets(0x10, 32)); // SECRET DE TEST : jamais utilisé ailleurs
  const k = c.cles(secret);
  const requetes = [
    { t: 1764612345678, nonce: octets(0xa0, 12), clair: '{"op":"etat","args":{}}' },
    { t: 1764612355678, nonce: octets(0xb0, 12), clair: '{"op":"evenements","args":{"depuis":41}}' },
    { t: 1764612365678, nonce: octets(0xc0, 12),
      clair: '{"op":"etat","args":{},"par":{"discord":"123456789012345678","nom":"léo_été ⚒ 🎮","admin":true}}' },
  ].map((r) => {
    const env = c.scellerRequete(k, r.t, r.nonce, r.clair);
    return { t: r.t, nonce: c.b64(r.nonce), clair: r.clair, aad: c.aadRequete(r.t, c.b64(r.nonce)), enveloppe: env };
  });
  const reponses = [
    { tRequete: requetes[0].t, nRequete: requetes[0].nonce, t: 1764612345700, nonce: octets(0x40, 12),
      clair: '{"version":"2.5.0","joueurs":[{"pseudo":"Adou_","uuid":"0b0f4b0e-0000-4000-8000-000000000001","espace":"survie"}],"maintenant":1764612345700}' },
    { tRequete: requetes[1].t, nRequete: requetes[1].nonce, t: 1764612355701, nonce: octets(0x50, 12),
      clair: '{"journal":"aB3dE6gH9jK1","dernier":42,"evenements":[{"n":42,"t":1764612300000,"type":"maintenance","donnees":{"raison":"nouvelle carte « Festival »","par":"Léo"}}]}' },
  ].map((r) => {
    const env = c.scellerReponse(k, r.tRequete, r.nRequete, r.t, r.nonce, r.clair);
    return { tRequete: r.tRequete, nRequete: r.nRequete, t: r.t, nonce: c.b64(r.nonce), clair: r.clair,
      aad: c.aadReponse(r.tRequete, r.nRequete), enveloppe: env };
  });
  // enveloppes refusées (côté plugin, ouvrirRequete)
  const e0 = JSON.parse(requetes[0].enveloppe);
  const tag = c.deb64(e0.c);
  tag[tag.length - 1] ^= 0x01;
  const debut = c.deb64(e0.c);
  debut[0] ^= 0x80;
  const autre = c.cles(c.b64(octets(0x11, 32)));
  const refusees = [
    { note: 'dernier octet du tag modifié', raison: 'SECRET', enveloppe: JSON.stringify({ ...e0, c: c.b64(tag) }) },
    { note: 'premier octet du texte chiffré modifié', raison: 'SECRET', enveloppe: JSON.stringify({ ...e0, c: c.b64(debut) }) },
    { note: 'heure modifiée (données associées)', raison: 'SECRET', enveloppe: JSON.stringify({ ...e0, t: e0.t + 1 }) },
    { note: 'nonce d\'une autre requête', raison: 'SECRET', enveloppe: JSON.stringify({ ...e0, n: requetes[1].nonce }) },
    { note: 'autre secret', raison: 'SECRET', enveloppe: c.scellerRequete(autre, requetes[0].t, octets(0xa0, 12), requetes[0].clair) },
    { note: 'réponse présentée comme une requête (autre clé)', raison: 'SECRET', enveloppe: reponses[0].enveloppe },
    { note: 'version 2', raison: 'FORME', enveloppe: JSON.stringify({ ...e0, v: 2 }) },
    { note: 'nonce de 11 octets', raison: 'FORME', enveloppe: JSON.stringify({ ...e0, n: c.b64(octets(0xa0, 11)) }) },
    { note: 'texte chiffré trop court', raison: 'FORME', enveloppe: JSON.stringify({ ...e0, c: c.b64(octets(1, 15)) }) },
    { note: 'heure en texte', raison: 'FORME', enveloppe: JSON.stringify({ ...e0, t: String(e0.t) }) },
    { note: 'base64 invalide', raison: 'FORME', enveloppe: JSON.stringify({ ...e0, c: '***' }) },
    { note: 'pas du JSON', raison: 'FORME', enveloppe: 'GET / HTTP/1.1' },
    { note: 'tableau JSON', raison: 'FORME', enveloppe: '[1,2,3]' },
  ];
  return {
    description: 'Vecteurs communs du protocole LEQG ↔ bot Discord v1 (docs/dev/DISCORD.md § 2.3). SECRET DE TEST'
      + ' uniquement. Produits par tools/dev/discord/vecteurs.js ; joués par JUnit (EnveloppeTest) et node --test.',
    secret: secret,
    infoRequete: c.INFO_REQUETE,
    infoReponse: c.INFO_REPONSE,
    cleRequete: k.requete.toString('hex'),
    cleReponse: k.reponse.toString('hex'),
    requetes,
    reponses,
    refusees,
  };
}

if (require.main === module) {
  const texte = JSON.stringify(fabriquer(), null, 2) + '\n';
  if (process.argv.includes('--verifier')) {
    let ok = true;
    for (const f of COPIES) {
      const pareil = fs.existsSync(f) && fs.readFileSync(f, 'utf8') === texte;
      console.log(`${pareil ? '✔' : '✘'} ${path.relative(RACINE, f)}`);
      ok = ok && pareil;
    }
    process.exit(ok ? 0 : 1);
  }
  for (const f of COPIES) {
    fs.writeFileSync(f, texte);
    console.log(`écrit : ${path.relative(RACINE, f)}`);
  }
}

module.exports = { fabriquer };
