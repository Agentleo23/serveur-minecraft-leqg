// Outils communs aux scénarios du module progression (pas un scénario) : lire par RCON le texte d'un affichage du
// Sanctuaire. Variables d'environnement : celles de brume-lib.js (RCON).
const { rcon } = require('./brume-lib');

/** Sélecteur de l'affichage de LEQG qui porte ce rôle (« affichage:hall », « affichage:coeur »). */
const display = (role) => `@e[type=minecraft:text_display,limit=1,nbt={BukkitValues:{"leqg:role":"${role}"}}]`;

/** Une chaîne SNBT (« "…" » ou « '…' ») en texte. */
function snbtString (s) {
  if (s.startsWith("'")) return s.slice(1, -1).replace(/\\'/g, "'").replace(/\\\\/g, '\\');
  try { return JSON.parse(s); } catch (e) { return s.slice(1, -1); }
}

/**
 * Texte d'un affichage (TextDisplay) du Sanctuaire, lu morceau par morceau (« data get » tronque une longue réponse).
 * Un morceau dégradé (titre de la victoire) n'est rendu qu'en partie : ne vérifier que les phrases et les noms.
 * @return le texte, ou null si l'affichage est introuvable (chunk non chargé)
 */
function displayText (role) {
  const sel = display(role);
  const cmds = [];
  for (let i = 0; i < 60; i++) cmds.push(`data get entity ${sel} text.extra[${i}]`);
  const out = rcon(...cmds);
  if (!/entity data: /.test(out)) {
    const whole = rcon(`data get entity ${sel} text`);
    const m = whole.match(/entity data: ("(?:[^"\\]|\\.)*")/);
    return m ? snbtString(m[1]) : null;
  }
  let text = '';
  for (const line of out.split('\n')) {
    const m = line.match(/entity data: (.*)$/);
    if (!m) continue;
    const v = m[1].trim();
    if (v.startsWith('"') || v.startsWith("'")) {
      text += snbtString(v);
    } else {
      const t = v.match(/text: ("(?:[^"\\]|\\.)*"|'(?:[^'\\]|\\.)*')/);
      if (t) text += snbtString(t[1]);
    }
  }
  return text;
}

module.exports = { displayText, display };
