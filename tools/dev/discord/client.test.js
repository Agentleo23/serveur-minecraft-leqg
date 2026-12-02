// node --test tools/dev/discord/client.test.js : le client de référence rejoue les vecteurs communs (les mêmes que JUnit).
'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const c = require('./client.js');
const { fabriquer } = require('./vecteurs.js');

const V = JSON.parse(fs.readFileSync(path.join(__dirname, 'vecteurs-discord-v1.json'), 'utf8'));

test('le fichier des vecteurs est à jour (vecteurs.js) et identique dans le plugin', () => {
  assert.deepEqual(V, fabriquer());
  const plugin = path.resolve(__dirname, '../../../plugin/src/test/resources/vecteurs-discord-v1.json');
  assert.equal(fs.readFileSync(plugin, 'utf8'), fs.readFileSync(path.join(__dirname, 'vecteurs-discord-v1.json'), 'utf8'));
});

test('clés HKDF', () => {
  const k = c.cles(V.secret);
  assert.equal(k.requete.toString('hex'), V.cleRequete);
  assert.equal(k.reponse.toString('hex'), V.cleReponse);
  assert.notEqual(V.cleRequete, V.cleReponse);
});

test('requêtes : chiffrer donne l\'enveloppe attendue, l\'ouvrir rend le texte clair', () => {
  const k = c.cles(V.secret);
  for (const r of V.requetes) {
    assert.equal(c.scellerRequete(k, r.t, c.deb64(r.nonce), r.clair), r.enveloppe);
    const o = c.ouvrirRequete(k, r.enveloppe);
    assert.equal(o.clair, r.clair);
    assert.equal(o.t, r.t);
  }
});

test('réponses : liées à leur requête', () => {
  const k = c.cles(V.secret);
  for (const r of V.reponses) {
    assert.equal(c.scellerReponse(k, r.tRequete, r.nRequete, r.t, c.deb64(r.nonce), r.clair), r.enveloppe);
    assert.equal(c.ouvrirReponse(k, r.enveloppe, r.tRequete, r.nRequete).clair, r.clair);
    assert.throws(() => c.ouvrirReponse(k, r.enveloppe, r.tRequete + 1, r.nRequete), { raison: 'SECRET' });
  }
});

test('enveloppes refusées, avec la bonne raison', () => {
  const k = c.cles(V.secret);
  for (const r of V.refusees) {
    assert.throws(() => c.ouvrirRequete(k, r.enveloppe), (e) => e.raison === r.raison, r.note);
  }
});

test('un secret de mauvaise taille est refusé', () => {
  assert.throws(() => c.cles(c.b64(Buffer.alloc(31))));
});
