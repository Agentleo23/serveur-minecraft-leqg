export const meta = {
  name: 'minijeu-complet',
  description: 'Un nouveau mini-jeu LEQG complet : construire, directeur artistique au vrai client, embellir, contre-vérifier',
  phases: [
    { title: 'Construire' },
    { title: 'Directeur artistique' },
    { title: 'Embellir' },
    { title: 'Contre-vérifier' },
  ],
}

const A = args
const P = A.ports
const COMMUN = `PROJET LEQG : un serveur Minecraft Paper 26.3 avec notre plugin LEQG. Lis le CLAUDE.md du dépôt serveur (/home/user/serveur-minecraft-leqg) : règles, pièges (§ 6) et journal (§ 8), en particulier la « règle d'or du code de jeu » du 29/11.
À lire aussi :
- docs/dev/minijeux/workflow-jeu.md (marche à suivre et ordre des 12 jeux) ;
- docs/dev/minijeux/propositions-2026-12.md (fiche du jeu) ;
- docs/dev/MINIJEUX.md et docs/dev/TESTING.md.

Le propriétaire n'est pas développeur. Il a accepté 12 nouveaux mini-jeux et demande : « prends vraiment ton temps pour créer un vrai truc qui fonctionne », « développe tes maps, des maps bien correctement ».
Prends exemple sur les jeux existants les plus aboutis :
- BedWars (cartes, vote de carte, équipes) ;
- Build Battle (boîte à outils « maquette », carte « le QG dans les nuages ») ;
- Loup-Garou en rond (fr.leqg.minijeux.jeux.loupgarou).

JEU DE CE TOUR : ${A.nom}
- clé : ${A.cle} ;
- version du plugin : ${A.version} ;
- branche locale : ${A.branche} ;
- worktree : ${A.worktree}, qui part du dernier commit publié.

Ce qu'on veut :
${A.spec}

RÈGLES STRICTES :
- Travaille uniquement dans ${A.worktree} et commite sur ${A.branche}. Ne pousse rien et ne publie rien : pas de build-pack, pas de commit du zip serveur.
- Pas de npm install (node_modules est un lien symbolique).
- Ports de test : ${P}00 à ${P}99 seulement. Le vocal se règle par LEQG_VOICE_PORT dans cette plage.
- Écran virtuel Xvfb : :${P} seulement.
- Cache du banc : /tmp/claude-0/-home-user-serveur-minecraft-leqg/25227c42-db1f-55fd-8b6c-55ee2d524dee/scratchpad/cache. JAVA_HOME=/opt/jdk25.
- La survie ne doit JAMAIS être touchée (coffre de survie, Presence, dansLArene, quitterLesParties).
- Textes en français naturel, tutoiement, accords corrects (TextUtil.count/plural, jamais « (s) »).
- Aucun nom de modèle d'IA dans le code, les docs ou les commits. Commits en français, terminés par :
Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_01FpWEmtYThBqVEco1Eo3d4D
- Aucune carte copiée d'internet : nos cartes sont générées par le code.
- À la fin, arrête tous tes serveurs, Xvfb, clients et bots.
- Rapport final en français : commits, ce qui a été fait, bancs (tableau), captures (chemins absolus), ce qui n'est pas testé, et ce qu'il faut dire au propriétaire.`

phase('Construire')
const construit = await agent(`${COMMUN}

TA TÂCHE : CONSTRUIRE le jeu complet. Prends ton temps.${A.repriseConstruire ? '\nREPRISE : ' + A.repriseConstruire : ''}
1. Lis le cadre des mini-jeux et un ou deux jeux existants, puis écris le jeu :
   - accessible depuis /minijeux et /qg rejoindre ${A.cle} ;
   - règles complètes, manches et fin de partie, spectateurs ;
   - tableau à droite, titres et bossbar ;
   - stats mj.${A.cle}.* ;
   - réglages dans minijeux.yml (jeux.${A.cle}), via ConfigUpdates/PublishedConfigs avec l'empreinte de la version précédente.
2. Cartes : au moins ${A.cartes} belles cartes différentes sur le thème du QG, générées par le code, avec un vote de carte comme au BedWars. Soigne-les : relief, décor, éclairage, matériaux variés, lisibilité du jeu, vue d'ensemble. Ne fais pas de « boîtes » plates.
3. pom.xml à la version ${A.version}, et son entrée EN HAUT de plugin/src/main/resources/patchnotes.yml (version, date AAAA-MM-JJ, titre court, nouveautes, corrections, autres ; français simple pour des joueurs, tutoiement, pas de jargon ; docs/dev/DISCORD.md § 15) : PatchNotesTest échoue sans elle.
4. Docs :
   - GUIDE-JOUEUR (règles du jeu, simples) ;
   - ADMIN ;
   - guide Minestrator § 14, nouvelle section « Passer de la ${A.precedente} à la ${A.version} », sur le modèle des précédentes ;
   - TESTING ;
   - journal de CLAUDE.md.
5. Tests :
   - JUnit pour la logique pure ;
   - un nouveau banc de bots mineflayer, tools/dev/bot/${A.cle}-banc.js : une partie complète avec au moins 4 bots, chaque fin de partie, déconnexion en pleine partie avec retour en survie intact, kill -9 en pleine partie (save-all avant), survie comparée avant/après ;
   - B1-B12 (minijeux-banc.js tout) toujours au vert ;
   - la mise à jour ${A.precedente} → ${A.version} rejouée selon le guide § 14 (« Tout est en ordre ✔ »).
6. Un premier coup d'œil au vrai client (portablemc + Xvfb, voir TESTING.md) : prends une capture de chaque carte (vue d'ensemble et vue du joueur) dans /tmp/claude-0/-home-user/25227c42-db1f-55fd-8b6c-55ee2d524dee/scratchpad/${A.cle}/, et regarde-les toi-même avec l'outil de lecture d'images.`, { label: `construire ${A.cle}`, phase: 'Construire' })

phase('Directeur artistique')
const da = await agent(`${COMMUN}

TA TÂCHE : DIRECTEUR ARTISTIQUE et testeur de jeu. Ne modifie pas le code.
1. Lance le jeu sur un serveur de test avec le jar construit (mvn -q -o package dans ${A.worktree}/plugin).
2. Avec le vrai client (portablemc + Xvfb), visite chaque carte et prends beaucoup de captures : vue d'ensemble, vue du joueur au départ, zones clés, de jour et sous plusieurs angles. Mets-les dans /tmp/claude-0/-home-user/25227c42-db1f-55fd-8b6c-55ee2d524dee/scratchpad/${A.cle}/da/ et regarde-les toutes toi-même.
3. Joue une partie (avec des bots si besoin) et note tout ce qui est confus, moche, pas lisible, injuste ou pas drôle.
4. Rends une liste PRÉCISE et classée de retouches. Pour chacune : la carte, l'endroit, le problème vu sur telle capture, et la correction concrète (blocs, formes, éclairage, décor, repères, équilibrage, textes, sons).
Vise un rendu dont un joueur dirait « c'est un vrai serveur de mini-jeux ».

Rapport du constructeur :
${construit}`, { label: `DA ${A.cle}`, phase: 'Directeur artistique' })

phase('Embellir')
const beau = await agent(`${COMMUN}

TA TÂCHE : appliquer TOUTES les retouches du directeur artistique (ou expliquer pourquoi l'une d'elles est mauvaise).${A.repriseEmbellir ? '\nREPRISE : ' + A.repriseEmbellir : ''}
Ensuite, vérifie au vrai client avec de nouvelles captures avant/après, que tu regardes toi-même. Relance le banc ${A.cle}-banc.js et les JUnit.
Commite sur ${A.branche}.

Rapport du constructeur :
${construit}

Retouches du directeur artistique :
${da}`, { label: `embellir ${A.cle}`, phase: 'Embellir' })

phase('Contre-vérifier')
const sc = await agent(`${COMMUN}

TA TÂCHE : contre-vérification SCEPTIQUE avant publication.${A.reprise ? '\nATTENTION : ' + A.reprise : ''} Pars du principe qu'il y a des bugs et cherche-les vraiment :
- relis tout le code du jeu ;
- attaque : déconnexions à chaque étape, kill -9, deux parties en même temps, joueur qui rejoint ou part pendant le compte à rebours ou les résultats, /survie en pleine partie, objets ou blocs qui fuient vers la survie, tricherie (sortir de l'arène, vol, commandes), lag, un seul joueur, le maximum de joueurs, réglages abîmés dans minijeux.yml, reload ;
- vérifie les textes et les accords.
Répare ce que tu trouves, avec un test pour chaque réparation. Relance :
- tous les JUnit, les tests Python et check-config ;
- ${A.cle}-banc.js, B1-B12 et LG1 ;
- la mise à jour ${A.precedente} → ${A.version} selon le guide § 14.
Commite sur ${A.branche}. Termine par un verdict clair : PRÊT À PUBLIER, ou NON avec la raison.

Rapports :
--- constructeur ---
${construit}
--- embellissement ---
${beau}`, { label: `sceptique ${A.cle}`, phase: 'Contre-vérifier' })

return { construit, da, beau, sc }