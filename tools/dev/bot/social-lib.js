// Outils communs des tests « social » (chat + vocal intégrés) : bots mineflayer qui notent tout ce qu'ils
// reçoivent (chat, barre d'action, sons), vérifications PASS/FAIL, lecture/écriture de trames Opus.
const mineflayer = require('mineflayer');
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const results = [];
/** check(condition, nom, détail) */
function check(cond, name, detail = '') {
  results.push({ name, ok: !!cond, detail });
  console.log(`${cond ? 'PASS' : 'FAIL'}  ${name}${detail ? '  — ' + detail : ''}`);
  return !!cond;
}
function summary() {
  const failed = results.filter((x) => !x.ok);
  console.log(`\nRÉSULTAT : ${results.length - failed.length}/${results.length} réussis`);
  for (const f of failed) console.log(`  ÉCHEC : ${f.name}${f.detail ? ' — ' + f.detail : ''}`);
  return failed.length;
}

// NBT (1.20.3+) → objet JSON de composant texte
function simplifyNbt(n) {
  if (n == null || typeof n !== 'object') return n;
  if ('type' in n && 'value' in n) {
    switch (n.type) {
      case 'compound': { const o = {}; for (const k of Object.keys(n.value)) o[k] = simplifyNbt(n.value[k]); return o; }
      case 'list': return (n.value.value || []).map((v) => simplifyNbt({ type: n.value.type, value: v }));
      default: return n.value;
    }
  }
  if (Array.isArray(n)) return n.map(simplifyNbt);
  const o = {}; for (const k of Object.keys(n)) o[k] = simplifyNbt(n[k]); return o;
}

// Les émojis hors du plan de base arrivent abîmés chez mineflayer (UTF-8 « modifié » de Java) :
// on les remplace par ◆ des deux côtés de la comparaison.
const E = (s) => String(s).replace(/[\u{10000}-\u{10FFFF}]/gu, '◆').replace(/�+/g, '◆');

function makeBot(port, name) {
  return new Promise((resolve, reject) => {
    const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.4', auth: 'offline' });
    bot.log = []; // { t, kind: chat|system|actionbar, text }
    bot.soundsHeard = [];
    bot.commands = []; // commandes de rappel (ClickEvent.callback → /vv_…)
    const rec = (kind, text) => {
      bot.log.push({ t: Date.now(), kind, text });
      if (process.env.VERBOSE) console.log(`   [${name}|${kind}] ${text}`);
    };
    bot.on('message', (msg, position) => {
      const text = (msg.unsigned || msg).toString();
      rec(position === 'game_info' ? 'actionbar' : position, text);
    });
    bot._client.on('action_bar', (data) => {
      try {
        const ChatMessage = require('prismarine-chat')(bot.registry);
        const raw = data.text;
        const m = typeof raw === 'string' ? ChatMessage.fromNotch(raw) : ChatMessage.fromNotch(JSON.stringify(simplifyNbt(raw)));
        rec('actionbar', m.toString());
      } catch (e) { rec('actionbar', JSON.stringify(data.text)); }
    });
    bot._client.on('packet', (data, meta) => {
      if (meta.name === 'entity_sound_effect' || meta.name === 'sound_effect') {
        bot.soundsHeard.push({ id: data.soundId, pitch: Math.round(data.pitch * 100) / 100, volume: data.volume, at: Date.now() });
      }
    });
    bot.on('kicked', (k) => console.log('KICKED', name, JSON.stringify(k)));
    bot.on('error', (e) => console.log('ERROR', name, e.message));
    const t = setTimeout(() => reject(new Error('spawn timeout ' + name)), 40000);
    bot.once('spawn', () => { clearTimeout(t); resolve(bot); });
  });
}

/** Le bot a-t-il reçu (depuis {@code since}) une ligne qui correspond ? kind : 'actionbar' | 'chat-like' (tout sauf barre). */
function has(bot, pattern, since = 0, kind) {
  return bot.log.some((e) => e.t >= since && (kind === undefined ? e.kind !== 'actionbar' : (kind === '*' || e.kind === kind))
    && (pattern instanceof RegExp ? pattern.test(E(e.text)) : E(e.text).includes(E(pattern))));
}
function count(bot, pattern, since = 0, kind) {
  return bot.log.filter((e) => e.t >= since && (kind === undefined ? e.kind !== 'actionbar' : (kind === '*' || e.kind === kind))
    && (pattern instanceof RegExp ? pattern.test(E(e.text)) : E(e.text).includes(E(pattern)))).length;
}
function lines(bot, since = 0, kind) {
  return bot.log.filter((e) => e.t >= since && (kind === undefined ? e.kind !== 'actionbar' : e.kind === kind)).map((e) => e.text);
}
async function waitFor(pred, timeout = 5000, step = 100) {
  const t0 = Date.now();
  while (Date.now() - t0 < timeout) {
    if (await pred()) return true;
    await sleep(step);
  }
  return false;
}

function readFrames(file) {
  const b = fs.readFileSync(file);
  const n = b.readInt32BE(0);
  const frames = [];
  let o = 4;
  for (let i = 0; i < n; i++) { const len = b.readInt32BE(o); o += 4; frames.push(b.subarray(o, o + len)); o += len; }
  return frames;
}
function writeFrames(file, frames) {
  const parts = [Buffer.alloc(4)];
  parts[0].writeInt32BE(frames.length);
  for (const f of frames) { const l = Buffer.alloc(4); l.writeInt32BE(f.length); parts.push(l, f); }
  fs.writeFileSync(file, Buffer.concat(parts));
}
function analyze(work, opusCp, frames, name) {
  const file = path.join(work, name + '.opus');
  writeFrames(file, frames);
  const out = execFileSync('/opt/jdk25/bin/java', ['-cp', opusCp, 'OpusTool', 'analyze', file], { encoding: 'utf8' })
    .split('\n').filter((l) => l.startsWith('TRAMES')).join('');
  const db = {};
  for (const m of out.matchAll(/(\d+)Hz=(-?[\d.]+)dBFS/g)) db[m[1]] = parseFloat(m[2]);
  return { out, db };
}

/** Un faux client vocal « parle » : trames à 20 ms d'intervalle. */
async function speak(svc, frames, firstSeq, { endWithEmpty = false } = {}) {
  for (let i = 0; i < frames.length; i++) {
    svc.sendMic(frames[i], firstSeq + i);
    await sleep(20);
  }
  if (endWithEmpty) svc.sendMic(Buffer.alloc(0), firstSeq + frames.length);
  return firstSeq + frames.length + 1;
}

module.exports = { sleep, check, summary, makeBot, has, count, lines, waitFor, readFrames, writeFrames, analyze, speak, E, results };
