// Envoie un extrait JavaScript au banc parcours-bot.js et affiche la réponse.
// Usage : node parcours-ctl.js <port-ctrl> "<extrait>"
//         node parcours-ctl.js <port-ctrl> -f <fichier.js> ["<extrait placé avant le fichier>"]
const fs = require('fs');
const net = require('net');
const args = process.argv.slice(2);
const port = args.shift();
let code;
if (args[0] === '-f') {
  const file = args[1];
  code = (args.slice(2).join(' ') + '\n' + fs.readFileSync(file, 'utf8'));
} else {
  code = args.join(' ');
}
const sock = net.connect(parseInt(port), '127.0.0.1', () => { sock.end(code); });
let out = '';
sock.on('data', (d) => { out += d.toString(); });
sock.on('end', () => { process.stdout.write(out, () => process.exit(0)); });
sock.on('error', (e) => { console.log('ERR', e.message); process.exit(1); });
setTimeout(() => { console.log('CTL TIMEOUT'); process.exit(2); }, 170000);
