// Banc LG3 du Loup-Garou (2.4.0, docs/dev/LOUP-GAROU.md § 8, § 9 et § 14) : ce que la partie cache (pseudos, barre de
// repérage, « ● Pseudo » dans la liste, squaremap) et sa remise en état ; les gardes : coups annulés entre un
// participant et un autre joueur (mêlée, flèche, loup apprivoisé, TNT, potion jetée) mais pas les monstres ; saut de
// nuit refusé pendant la partie (et permis après) ; maisons des autres (casser, poser, coffre ; portes permises) ;
// /minijeux refusé ; zone limite ; objets du jeu jamais jetés, rangés, mis dans un cadre ni perdus à une vraie mort.
// Usage (serveur neuf avec squaremap, aucun bot op) : PORT=25691 RCON=25791 node lg3-protections.js <dossier-serveur>
const L = require('./bot-lib');
const G = require('./lg-lib');
const { sleep, waitFor } = L;
const fs = require('fs');
const path = require('path');
const DIR = process.argv[2];
const check = (cond, name, detail = '') => L.check(name, !!cond, detail);

const JOUEURS = ['LgAlex', 'LgBea', 'LgCam', 'LgDan'];
const DEHORS = ['LgEli', 'LgFlo'];
const DEC = { LgAlex: [40, 0], LgBea: [0, 40], LgCam: [-40, 0], LgDan: [0, -40] };
const uuidInts = (n) => (L.rcon(`data get entity ${n} UUID`).match(/\[I; ?(-?\d+), ?(-?\d+), ?(-?\d+), ?(-?\d+)\]/) || []).slice(1).join(',');
const soigner = () => { L.rcon('effect give @a minecraft:instant_health 1 10 true') };
const bloc = (x, y, z) => (L.rcon(`execute if block ${x} ${y} ${z} minecraft:air`).match(/passed/) ? 'air' : 'plein');
const nomListe = (b, n) => { const p = b.players[n]; return p && p.displayName ? p.displayName.toString() : '' };
function joueursCarte () {
  try { return require('child_process').execFileSync('curl', ['-s', 'http://127.0.0.1:8080/tiles/players.json'], { encoding: 'utf8' }) } catch (e) { return '' }
}

(async () => {
  // zone limite courte pour le banc (100 blocs, le minimum)
  const yml = path.join(DIR, 'plugins/LEQG/loupgarou.yml');
  fs.writeFileSync(yml, fs.readFileSync(yml, 'utf8').replace('rayon-par-defaut: 500', 'rayon-par-defaut: 100'));
  L.rcon('leqg reload', 'gamerule advance_time false', 'time set 1000', 'difficulty easy', 'gamerule spawn_monsters false');
  for (const n of [...JOUEURS, ...DEHORS]) await G.connecter(n);
  await sleep(1500);
  await G.preparerLieux(JOUEURS, DEC);
  const bx = Math.floor(G.MAISONS.LgBea[0]); const bz = Math.floor(G.MAISONS.LgBea[1]);
  const y = Math.floor(L.serverPos('LgBea').y);
  // chez Bea : un coffre (avec de la terre), un coffre de l'Ender, une porte, un bloc de pierre
  L.rcon(`setblock ${bx + 2} ${y} ${bz + 2} minecraft:chest`, `item replace block ${bx + 2} ${y} ${bz + 2} container.0 with minecraft:dirt 3`,
    `setblock ${bx - 2} ${y} ${bz + 2} minecraft:ender_chest`, `fill ${bx + 2} ${y - 1} ${bz - 3} ${bx + 4} ${y - 1} ${bz - 1} minecraft:stone`, `fill ${bx + 2} ${y} ${bz - 3} ${bx + 4} ${y + 2} ${bz - 1} minecraft:air`,
    `setblock ${bx + 3} ${y} ${bz - 2} minecraft:oak_door[half=lower,facing=north]`,
    `setblock ${bx + 3} ${y + 1} ${bz - 2} minecraft:oak_door[half=upper,facing=north]`, `setblock ${bx - 3} ${y} ${bz - 3} minecraft:stone`);
  const carteAvant = joueursCarte();
  const { roles } = await G.lancer('LgAlex', JOUEURS, ['loup-garou', 'voyante', 'salvateur', 'villageois']);
  check(JOUEURS.every((n) => roles[n]), 'LG3-0 partie lancée (4 joueurs, rôles distribués)', JSON.stringify(roles));
  const loup = G.qui(roles, /Loup/)[0];
  const A = G.bots.LgAlex; const B = G.bots.LgBea; const C = G.bots.LgCam; const D = G.bots.LgDan; const E = G.bots.LgEli;
  await sleep(1500);

  // ── 1. Ce qui est caché ──
  let r = L.rcon('team list leqg_lg');
  check(/has 4 member/.test(r) && JOUEURS.every((n) => r.includes(n)), 'LG3-1 les 4 participants dans l\'équipe leqg_lg', r.trim());
  r = L.rcon('attribute LgBea minecraft:waypoint_transmit_range get', 'attribute LgBea minecraft:waypoint_receive_range get', 'attribute LgEli minecraft:waypoint_transmit_range get');
  const vals = (r.match(/is (-?[\d.E]+)/g) || []).map((x) => parseFloat(x.slice(3)));
  check(vals[0] === 0 && vals[1] === 0 && vals[2] > 0, 'LG3-2 portée de repérage à 0 pour un participant (émission et réception), normale pour les autres', vals.join(' / '));
  await waitFor(() => !nomListe(E, 'LgBea').includes('●'), 4000);
  check(!nomListe(E, 'LgBea').includes('●') && nomListe(E, 'LgFlo').includes('●'), 'LG3-3 liste (Tab) : plus de « ● » devant un participant, toujours devant les autres',
    `${nomListe(E, 'LgBea')} / ${nomListe(E, 'LgFlo')}`);
  await sleep(3000);
  const carte = joueursCarte();
  check(carte && JOUEURS.every((n) => !carte.includes(n)) && DEHORS.every((n) => carte.includes(n)), 'LG3-4 squaremap : les participants ne sont plus sur la carte web, les autres oui',
    carte.slice(0, 200) + ' (avant : ' + carteAvant.slice(0, 80) + ')');

  // ── 2. Coups annulés entre un participant et un autre joueur ──
  soigner(); await sleep(1500);
  const coup = async (cible, ...cmds) => { const a = G.sante(cible); L.rcon(...cmds); await sleep(700); const b = G.sante(cible); soigner(); await sleep(900); return [a, b] };
  let s = await coup('LgBea', 'damage LgBea 4 minecraft:player_attack by LgAlex');
  check(s[0] === s[1], 'LG3-5 mêlée entre participants : aucun dégât', s.join('→'));
  s = await coup('LgEli', 'damage LgEli 4 minecraft:player_attack by LgAlex');
  check(s[0] === s[1], 'LG3-6 un participant frappe un autre joueur : aucun dégât', s.join('→'));
  s = await coup('LgAlex', 'damage LgAlex 4 minecraft:player_attack by LgEli');
  check(s[0] === s[1], 'LG3-7 un autre joueur frappe un participant : aucun dégât', s.join('→'));
  s = await coup('LgFlo', 'damage LgFlo 4 minecraft:player_attack by LgEli');
  check(s[1] < s[0], 'LG3-8 témoin : entre deux joueurs hors partie, le coup porte', s.join('→'));
  const bp = L.serverPos('LgBea');
  L.rcon(`summon minecraft:zombie ${bp.x + 3} ${bp.y} ${bp.z} {NoAI:1b,Tags:["lg3"],PersistenceRequired:1b}`);
  s = await coup('LgBea', 'damage LgBea 3 minecraft:mob_attack by @e[type=zombie,tag=lg3,limit=1]');
  check(s[1] < s[0], 'LG3-9 un monstre blesse un participant (les monstres restent réels)', s.join('→'));
  L.rcon('kill @e[type=zombie,tag=lg3]');
  const alex = uuidInts('LgAlex');
  L.rcon(`summon minecraft:arrow ${bp.x} ${bp.y + 5} ${bp.z} {Tags:["lg3"],Owner:[I;${alex}],NoGravity:1b}`);
  s = await coup('LgBea', 'damage LgBea 4 minecraft:arrow by @e[type=arrow,tag=lg3,limit=1] from LgAlex');
  check(s[0] === s[1], 'LG3-10 flèche d\'un participant : aucun dégât', s.join('→'));
  L.rcon('kill @e[type=arrow,tag=lg3]');
  L.rcon(`summon minecraft:wolf ${bp.x + 2} ${bp.y} ${bp.z} {Tags:["lg3"],Owner:[I;${alex}],NoAI:1b}`);
  s = await coup('LgBea', 'damage LgBea 4 minecraft:mob_attack by @e[type=wolf,tag=lg3,limit=1]');
  check(s[0] === s[1], 'LG3-11 loup apprivoisé d\'un participant : aucun dégât', s.join('→'));
  L.rcon('kill @e[type=wolf,tag=lg3]');
  s = await coup('LgBea', `summon minecraft:splash_potion ${bp.x} ${bp.y + 2.5} ${bp.z} {Item:{id:"minecraft:splash_potion",count:1,components:{"minecraft:potion_contents":{potion:"minecraft:harming"}}},Owner:[I;${alex}],Motion:[0.0,-0.6,0.0]}`);
  await sleep(500);
  check(s[0] === s[1], 'LG3-12 potion de dégâts jetée par un participant : aucun effet', s.join('→'));
  s = await coup('LgBea', `summon minecraft:tnt ${bp.x + 1} ${bp.y} ${bp.z} {fuse:2s,owner:[I;${alex}]}`);
  await sleep(500);
  check(s[0] === s[1], 'LG3-13 TNT allumée par un participant : aucun dégât', s.join('→'));
  // les griffes, le jour : aucun dégât, et pas de griffe
  await G.tenir(G.bots[loup], 'iron_sword');
  const vise = JOUEURS.find((n) => n !== loup);
  await G.aller(G.bots[vise], G.MAISONS[vise][0] + 2, G.MAISONS[vise][1] + 2);
  await G.aller(G.bots[loup], G.MAISONS[vise][0] + 3, G.MAISONS[vise][1] + 2);
  await sleep(800);
  const avant = G.sante(vise); const nL = G.bots[loup].actionBars.length;
  const ev = G.entite(G.bots[loup], vise);
  if (ev) { await G.bots[loup].lookAt(ev.position.offset(0, 1.4, 0), true); G.bots[loup].attack(ev) }
  await sleep(1200);
  check(ev && G.sante(vise) === avant && /ne servent que la nuit/.test(G.bots[loup].actionBars.slice(nL).join(' ')), 'LG3-14 les Griffes le jour : aucun dégât, « les griffes ne servent que la nuit »',
    G.bots[loup].actionBars.slice(nL).join(' | '));
  check(!/proie: /.test(G.partieYml(DIR)), 'LG3-15 pas de griffe enregistrée le jour');

  // ── 3. Les maisons des autres ──
  await G.aller(C, bx - 2, bz - 3);
  await sleep(500);
  const pierre = C.blockAt(new L.Vec3(bx - 3, y, bz - 3));
  let nC = C.actionBars.length;
  try { await C.dig(pierre, true) } catch (e) { }
  await sleep(800);
  check(bloc(bx - 3, y, bz - 3) === 'plein' && /Chez LgBea/.test(C.actionBars.slice(nC).join(' ')), 'LG3-16 chez un autre participant : casser est refusé', C.actionBars.slice(nC).join(' | '));
  L.rcon(`give LgCam minecraft:cobblestone 4`); await sleep(500);
  await G.tenir(C, 'cobblestone');
  try { await C.placeBlock(C.blockAt(new L.Vec3(bx - 3, y, bz - 3)), new L.Vec3(0, 1, 0)) } catch (e) { }
  await sleep(800);
  check(bloc(bx - 3, y + 1, bz - 3) === 'air', 'LG3-17 chez un autre participant : poser est refusé');
  await G.aller(C, bx + 2, bz + 1);
  let w = null;
  try { w = await Promise.race([C.openContainer(C.blockAt(new L.Vec3(bx + 2, y, bz + 2))), sleep(2500).then(() => null)]) } catch (e) { }
  check(!w && !C.currentWindow, 'LG3-18 chez un autre participant : ouvrir un coffre est refusé');
  if (C.currentWindow) C.closeWindow(C.currentWindow);
  // la porte est posée maintenant (la TNT du contrôle des dégâts a pu abîmer le terrain)
  L.rcon(`fill ${bx + 2} ${y - 1} ${bz - 3} ${bx + 4} ${y - 1} ${bz - 1} minecraft:stone`, `fill ${bx + 2} ${y} ${bz - 3} ${bx + 4} ${y + 2} ${bz - 1} minecraft:air`,
    `setblock ${bx + 3} ${y} ${bz - 2} minecraft:oak_door[half=lower,facing=north]`, `setblock ${bx + 3} ${y + 1} ${bz - 2} minecraft:oak_door[half=upper,facing=north]`);
  await sleep(500);
  const porte = C.blockAt(new L.Vec3(bx + 3, y, bz - 2));
  await G.aller(C, bx + 3, bz - 3);
  await C.activateBlock(porte); await sleep(800);
  check(/passed/.test(L.rcon(`execute if block ${bx + 3} ${y} ${bz - 2} minecraft:oak_door[open=true]`)), 'LG3-19 les portes restent utilisables chez les autres');
  await G.aller(E, bx + 2, bz + 1);
  try { w = await Promise.race([E.openContainer(E.blockAt(new L.Vec3(bx + 2, y, bz + 2))), sleep(2500).then(() => null)]) } catch (e) { w = null }
  check(w, 'LG3-20 un joueur hors partie n\'est pas concerné (il ouvre le coffre)');
  if (E.currentWindow) E.closeWindow(E.currentWindow);
  await G.aller(E, 0, 0); await G.aller(E, G.mairie()[0] + 3, G.mairie()[1] + 3);

  // ── 4. Objets du jeu : jamais jetés, rangés, encadrés, perdus ──
  await G.aller(B, bx + 2, bz + 1);
  await G.tenir(B, 'echo_shard');
  const radio = B.inventory.items().find((i) => i.name === 'echo_shard');
  try { await B.tossStack(radio) } catch (e) { }
  await sleep(1000);
  check(G.objetsJeu(B).includes('echo_shard') && !/passed/.test(L.rcon('execute if entity @e[type=item,nbt={Item:{id:"minecraft:echo_shard"}}]')),
    'LG3-21 jeter un objet du jeu : refusé, rien par terre', G.objetsJeu(B).join(','));
  try {
    w = await B.openContainer(B.blockAt(new L.Vec3(bx + 2, y, bz + 2)));
    const it = B.inventory.items().find((i) => i.name === 'echo_shard');
    try { await w.deposit(it.type, null, 1) } catch (e) { }
    await sleep(600);
    B.closeWindow(w);
  } catch (e) { console.log('   coffre de Bea :', e.message) }
  await sleep(600);
  r = L.rcon(`data get block ${bx + 2} ${y} ${bz + 2} Items`);
  check(!/echo_shard/.test(r) && G.objetsJeu(B).includes('echo_shard'), 'LG3-22 ranger un objet du jeu dans son propre coffre : refusé', r.trim().slice(0, 160));
  try {
    w = await B.openContainer(B.blockAt(new L.Vec3(bx - 2, y, bz + 2)));
    const it = B.inventory.items().find((i) => i.name === 'echo_shard');
    try { await w.deposit(it.type, null, 1) } catch (e) { }
    await sleep(600);
    B.closeWindow(w);
  } catch (e) { console.log('   coffre de l\'Ender :', e.message) }
  await sleep(600);
  r = L.rcon('data get entity LgBea EnderItems');
  check(!/echo_shard/.test(r) && G.objetsJeu(B).includes('echo_shard'), 'LG3-23 coffre de l\'Ender : refusé', r.trim().slice(0, 160));
  const bpos = L.serverPos('LgBea');
  L.rcon(`setblock ${Math.floor(bpos.x) + 2} ${Math.floor(bpos.y) + 1} ${Math.floor(bpos.z)} minecraft:stone`,
    `summon minecraft:item_frame ${Math.floor(bpos.x) + 1} ${Math.floor(bpos.y) + 1} ${Math.floor(bpos.z)} {Facing:4b,Tags:["lg3"]}`);
  await sleep(800);
  const cadre = Object.values(B.entities).find((e) => e.name === 'item_frame' || e.displayName === 'Item Frame');
  if (cadre) { await G.tenir(B, 'echo_shard'); await B.lookAt(cadre.position, true); try { await B.activateEntityAt(cadre, cadre.position) } catch (e) { } }
  await sleep(800);
  r = L.rcon('data get entity @e[type=item_frame,tag=lg3,limit=1] Item');
  // témoin : une vraie pomme, elle, entre dans le cadre (le clic est bien arrivé)
  L.rcon('give LgBea minecraft:apple 1'); await sleep(500);
  if (cadre) { await G.tenir(B, 'apple'); await B.lookAt(cadre.position, true); try { await B.activateEntityAt(cadre, cadre.position) } catch (e) { } }
  await sleep(800);
  const temoin = L.rcon('data get entity @e[type=item_frame,tag=lg3,limit=1] Item');
  check(cadre && !/echo_shard/.test(r) && /apple/.test(temoin), 'LG3-24 poser un objet du jeu dans un cadre : refusé', r.trim().slice(0, 120));
  L.rcon('kill @e[type=item_frame,tag=lg3]', 'kill @e[type=item]');
  // vraie mort : les objets du jeu ne tombent pas et ne vont pas dans la tombe ; ils sont là à la réapparition
  L.rcon('give LgDan minecraft:dirt 5');
  await sleep(500);
  const avantMort = G.objetsJeu(D).length;
  L.rcon('kill LgDan');
  await sleep(1500);
  try { D.respawn && D.respawn() } catch (e) { }
  await waitFor(() => D.health > 0 && G.objetsJeu(D).length > 0, 8000);
  await sleep(1000);
  r = L.rcon('execute if entity @e[type=item,nbt={Item:{id:"minecraft:echo_shard"}}]');
  check(G.objetsJeu(D).length === avantMort && !G.objets(D).includes('dirt') && !/passed/.test(r),
    'LG3-25 vraie mort : objets du jeu gardés à la réapparition (ni par terre, ni dans la tombe), le reste suit la survie',
    `${G.objets(D).join(',')} (avant : ${avantMort})`);
  check(!/vivant: false/.test(G.partieYml(DIR)), 'LG3-26 une vraie mort ne tue personne dans le jeu');

  // ── 5. /minijeux refusé ; zone limite ──
  r = await G.cmd(D, '/minijeux', 1500);
  check(/Tu joues au Loup-Garou/.test(r) && L.serverDim('LgDan') === 'minecraft:overworld', 'LG3-27 /minijeux refusé pendant la partie', r);
  const [mx, mz] = G.mairie();
  await G.aller(D, mx + 60, mz); await G.aller(D, mx + 98.5, mz, -90);
  const nD = D.actionBars.length;
  const res = await L.walkTowards(D, new L.Vec3(mx + 140, L.serverPos('LgDan').y + 1.6, mz), 5000, { sprint: true, jump: true });
  const fin = L.serverPos('LgDan');
  check(fin.x - mx <= 101.5 && /Limite de la partie/.test(D.actionBars.slice(nD).join(' ')), 'LG3-28 zone limite (100 blocs) : on ne va pas au-delà, avec un avertissement',
    `x-mairie=${(fin.x - mx).toFixed(1)} max=${(res.maxX - mx).toFixed(1)} ${D.actionBars.slice(nD).slice(-1)}`);
  const retour = await L.walkTowards(D, new L.Vec3(mx, fin.y + 1.6, mz), 1500);
  check(retour.minX - mx < fin.x - mx - 1, 'LG3-29 revenir vers la mairie reste permis', `min=${(retour.minX - mx).toFixed(1)}`);
  await G.aller(D, mx + 60, mz); await G.chezSoi('LgDan');

  // ── 6. Saut de nuit refusé pendant la partie ──
  await G.temps(13500, 2500);
  L.rcon('gamerule advance_time true'); // le saut de nuit n'existe que si le temps avance
  const dormir = async () => {
    const tous = [...JOUEURS, ...DEHORS];
    const [mx0, mz0] = G.mairie();
    for (let i = 0; i < tous.length; i++) {
      const b = G.bots[tous[i]];
      const p = await G.aller(b, Math.floor(mx0) + 4 * i - 10 + 0.5, Math.floor(mz0) + 12.5);
      const bx2 = Math.floor(p.x) + 1; const by = Math.floor(p.y); const bz2 = Math.floor(p.z);
      L.rcon(`setblock ${bx2} ${by} ${bz2} minecraft:red_bed[facing=south,part=foot]`, `setblock ${bx2} ${by} ${bz2 + 1} minecraft:red_bed[facing=south,part=head]`);
      await sleep(600);
      for (let k = 0; k < 3 && !b.isSleeping; k++) {
        try { await b.sleep(b.blockAt(new L.Vec3(bx2, by, bz2))) } catch (e) { console.log('   ' + tous[i] + ' ne dort pas : ' + e.message); await sleep(800) }
      }
    }
  };
  await dormir();
  await sleep(1500);
  const dodo = [...JOUEURS, ...DEHORS].filter((n) => G.bots[n].isSleeping).length;
  await sleep(6000);
  const h = G.heure();
  check(dodo >= 5 && h >= 13500 && h < 23000, 'LG3-30 tout le monde dort : la nuit ne passe pas pendant la partie', `endormis=${dodo} heure=${h}`);
  check([...JOUEURS, ...DEHORS].some((n) => /dormir ne fait pas passer la nuit/.test(G.bots[n].actionBars.join(' '))), 'LG3-31 message « dormir ne fait pas passer la nuit »');
  for (const n of [...JOUEURS, ...DEHORS]) { try { await G.bots[n].wake() } catch (e) { } }
  L.rcon('gamerule advance_time false');
  await sleep(1500);

  // ── 7. Fin de partie : tout est rendu (un participant hors ligne compris) ──
  await G.temps(1000, 2000); // le jour revient (la nuit 1 se résout)
  C.quit(); await sleep(1500);
  L.rcon('leqg lg arreter');
  await sleep(2500);
  r = L.rcon('team list leqg_lg');
  check(!/has \d+ member/.test(r) || /has 0 member/.test(r), 'LG3-32 fin : équipe leqg_lg retirée (hors ligne compris)', r.trim());
  r = L.rcon('attribute LgBea minecraft:waypoint_transmit_range get', 'attribute LgBea minecraft:waypoint_receive_range get');
  const v2 = (r.match(/is (-?[\d.E]+)/g) || []).map((x) => parseFloat(x.slice(3)));
  check(v2.length === 2 && v2[0] > 0 && v2[1] > 0 , 'LG3-33 fin : barre de repérage rendue', v2.join(' / '));
  await waitFor(() => nomListe(E, 'LgBea').includes('●'), 4000);
  check(nomListe(E, 'LgBea').includes('●'), 'LG3-34 fin : « ● Pseudo » revient dans la liste', nomListe(E, 'LgBea'));
  await sleep(3000);
  const carte2 = joueursCarte();
  check(['LgAlex', 'LgBea', 'LgDan'].every((n) => carte2.includes(n)), 'LG3-35 fin : les participants reviennent sur squaremap', carte2.slice(0, 200));
  check(JOUEURS.filter((n) => n !== 'LgCam').every((n) => G.objetsJeu(G.bots[n]).length === 0), 'LG3-36 fin : plus aucun objet du jeu');
  await G.connecter('LgCam');
  await sleep(2500);
  r = L.rcon('attribute LgCam minecraft:waypoint_transmit_range get');
  check(G.objetsJeu(G.bots.LgCam).length === 0 && !/is 0\.0/.test(r), 'LG3-37 hors ligne à la fin : objets retirés et repérage normal à la reconnexion', r.trim());
  // le saut de nuit revient après la partie
  await G.temps(13500, 1500);
  L.rcon('gamerule advance_time true');
  await dormir();
  await waitFor(() => { const t = G.heure(); return t >= 0 && t < 12000 }, 12000, 500);
  const h2 = G.heure();
  check(h2 < 12000, 'LG3-38 après la partie : tout le monde dort, la nuit passe (comme avant)', `heure=${h2}`);
  check(G.erreurs(DIR).length === 0, 'LG3-39 aucune erreur dans le journal', G.erreurs(DIR).slice(0, 2).join(' | '));
  for (const n of Object.keys(G.bots)) G.bots[n].quit();
  await sleep(500);
  process.exit(L.summary() ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
