package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TntRunTest {

    // ════════════════════════════════════════════════════════════
    //  Le sol qui s'effondre
    // ════════════════════════════════════════════════════════════

    @Test
    void unBlocTombeApresLeDelaiUneSeuleFois() {
        Effondrement e = new Effondrement(500);
        Effondrement.Bloc b = new Effondrement.Bloc(1, 100, 2);
        assertTrue(e.marcher(1000, b));
        assertFalse(e.marcher(1100, b), "déjà prévu : l'heure de chute ne bouge pas");
        assertTrue(e.tomber(1499).isEmpty());
        assertEquals(List.of(b), e.tomber(1500));
        assertTrue(e.tomber(9999).isEmpty(), "une seule fois");
        assertFalse(e.marcher(2000, b), "déjà tombé : rester dessus (en l'air) ne le refait pas tomber");
        assertTrue(e.tombe(b));
        assertEquals(1, e.tombes());
        e.vider();
        assertFalse(e.tombe(b));
        assertTrue(e.marcher(3000, b), "nouvelle manche : il peut retomber");
    }

    @Test
    void lesBlocsTombentDansLOrdre() {
        Effondrement e = new Effondrement(400);
        Effondrement.Bloc a = new Effondrement.Bloc(0, 100, 0);
        Effondrement.Bloc b = new Effondrement.Bloc(1, 100, 0);
        Effondrement.Bloc c = new Effondrement.Bloc(2, 100, 0);
        e.marcher(0, a);
        e.marcher(100, b);
        e.marcher(200, c);
        assertEquals(3, e.enAttente());
        assertEquals(List.of(a, b), e.tomber(500));
        assertEquals(1, e.enAttente());
        assertTrue(e.prevu(c));
        assertEquals(List.of(c), e.tomber(600));
    }

    @Test
    void sousLesPiedsToutLeBlocOuSesVoisinsAuBord() {
        // au milieu d'un bloc : un seul bloc, juste sous les pieds
        assertEquals(List.of(new Effondrement.Bloc(3, 100, -4)), Effondrement.sousLesPieds(3.5, 101.0, -3.5));
        // au bord, entre quatre blocs : les quatre portent le joueur, les quatre tombent
        assertEquals(4, Effondrement.sousLesPieds(4.0, 101.0, 4.0).size());
        // sur un bord seulement : deux
        assertEquals(2, Effondrement.sousLesPieds(4.0, 101.0, 4.5).size());
        // un pied qui dépasse à peine (0,001) ne compte pas
        assertEquals(1, Effondrement.sousLesPieds(4.7, 101.0, 4.5).size());
        // au milieu d'un saut, la couche sous les pieds n'est pas un étage (l'appelant l'ignore)
        assertEquals(102, Effondrement.sousLesPieds(4.5, 102.2, 4.5).getFirst().y());
    }

    @Test
    void accroupiAuBordDUnTrouLeBlocQuiLePorteTombeQuandMeme() {
        // contre-vérification : le bloc (3, 100, 0) est tombé ; le joueur, accroupi, tient sur le bord de (2, 100, 0)
        // qu'il ne touche que de 0,0005 bloc (pieds en x = 3,2995). Avant, seul (3, 100, 0) était sous ses pieds
        // (déjà tombé) : (2, 100, 0) ne tombait jamais et il pouvait attendre là toute la manche.
        Effondrement e = new Effondrement(500);
        Effondrement.Bloc trou = new Effondrement.Bloc(3, 100, 0);
        Effondrement.Bloc bord = new Effondrement.Bloc(2, 100, 0);
        e.marcher(0, trou);
        e.tomber(500);
        java.util.function.Predicate<Effondrement.Bloc> sol = b -> b.y() == 100;
        assertEquals(List.of(trou), Effondrement.sousLesPieds(3.2995, 101.0, 0.5), "la boîte un peu étroite ne voit que le trou");
        List<Effondrement.Bloc> porteurs = e.porteurs(3.2995, 101.0, 0.5, true, sol);
        assertEquals(List.of(bord), porteurs, "au sol au bord du trou : le bloc qui le porte");
        assertTrue(e.marcher(600, porteurs.getFirst()));
        assertEquals(List.of(bord), e.tomber(1100), "et il tombe");
        // en l'air au-dessus du trou : rien (on ne fait pas tomber le voisin d'un joueur qui saute)
        assertTrue(new Effondrement(500).porteurs(3.2995, 101.0, 0.5, false, sol).contains(trou));
        Effondrement e2 = new Effondrement(500);
        e2.marcher(0, trou);
        e2.tomber(500);
        assertTrue(e2.porteurs(3.2995, 101.0, 0.5, false, sol).stream().noneMatch(bord::equals), "en l'air : pas le voisin");
        // un pied qui dépasse à peine sur un bloc encore là : seul le bloc sous lui compte, comme avant
        assertEquals(List.of(new Effondrement.Bloc(4, 100, 4)),
                new Effondrement(500).porteurs(4.7, 101.0, 4.5, true, sol));
    }

    @Test
    void unClientQuiSeDitEnLAirAuBordDUnTrouFaitQuandMemeTomberSonBloc() {
        // contre-vérification : « au sol » venait seulement du client ; un client trafiqué (toujours « en l'air »)
        // gardait son bloc au bord d'un trou, accroupi. Des pieds pile sur le dessus d'un bloc comptent comme posés.
        assertTrue(Effondrement.pose(false, 101.0));
        assertTrue(Effondrement.pose(false, 101.0004));
        assertTrue(Effondrement.pose(true, 101.42));
        assertFalse(Effondrement.pose(false, 101.42), "en plein saut : pas posé");
        assertFalse(Effondrement.pose(false, 100.998), "juste sous le dessus : pas posé");
        Effondrement e = new Effondrement(500);
        Effondrement.Bloc trou = new Effondrement.Bloc(3, 100, 0);
        e.marcher(0, trou);
        e.tomber(500);
        assertEquals(List.of(new Effondrement.Bloc(2, 100, 0)),
                e.porteurs(3.2995, 101.0, 0.5, Effondrement.pose(false, 101.0), b -> b.y() == 100));
    }

    @Test
    void lesPointsRestentCourtsAQuinze() {
        // contre-vérification (15 joueurs) : « Points : Max4 1, Max1 0, Max3 0, … » remplissait trois lignes du chat
        java.util.function.IntFunction<List<java.util.Map.Entry<String, Integer>>> joueurs = n -> {
            List<java.util.Map.Entry<String, Integer>> l = new java.util.ArrayList<>();
            for (int i = 1; i <= n; i++) {
                l.add(java.util.Map.entry("J" + i, i == 1 ? 2 : i == 2 ? 1 : 0));
            }
            return l;
        };
        assertEquals("J1 2, J2 1, J3 0, J4 0", PartieTntRun.textePoints(joueurs.apply(4)), "à quatre : tout le monde");
        assertEquals("J1 2, J2 1, J3 0, J4 0, J5 0, J6 0", PartieTntRun.textePoints(joueurs.apply(6)));
        assertEquals("J1 2, J2 1, les autres 0", PartieTntRun.textePoints(joueurs.apply(15)));
        List<java.util.Map.Entry<String, Integer>> sept = new java.util.ArrayList<>(joueurs.apply(7));
        sept.replaceAll(e -> e.getKey().equals("J2") ? java.util.Map.entry("J2", 0) : e);
        assertEquals("J1 2, les autres 0", PartieTntRun.textePoints(sept));
        List<java.util.Map.Entry<String, Integer>> rien = new java.util.ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            rien.add(java.util.Map.entry("J" + i, 0));
        }
        assertEquals("0 pour tout le monde", PartieTntRun.textePoints(rien));
        List<java.util.Map.Entry<String, Integer>> unSeul = new java.util.ArrayList<>(rien);
        for (int i = 0; i < 7; i++) {
            unSeul.set(i, java.util.Map.entry("J" + (i + 1), 1));
        }
        assertEquals("J1 1, J2 1, J3 1, J4 1, J5 1, J6 1, J7 1, l'autre 0", PartieTntRun.textePoints(unSeul));
    }

    @Test
    void leDoubleSautNeFaitPasPasserParDessusLeMurInvisible() {
        // contre-vérification : en enchaînant les doubles sauts en l'air (jusqu'à cinq dans les réglages), on passait
        // par-dessus le mur invisible pour se poser sur le décor, où le sol ne tombe jamais
        for (Arene a : TOUTES) {
            int haut = a.haut().y();
            assertTrue(a.sautPermis(haut + 1), quoi(a) + " : debout sur l'étage du haut");
            assertTrue(a.sautPermis(haut + 1 + 1.25), quoi(a) + " : au sommet d'un saut normal");
            assertTrue(a.sautPermis(a.etages().getFirst().y() - 3), quoi(a) + " : en tombant sous l'étage du bas");
            assertFalse(a.sautPermis(haut + 1 + Arene.SAUT_PLAFOND + 0.5), quoi(a) + " : déjà haut : refusé");
            // un double saut monte de 4,7 blocs : depuis le plafond, on reste bien sous le haut du mur
            assertTrue(haut + 1 + Arene.SAUT_PLAFOND + 4.8 < haut + Plateaux.MUR_AU_DESSUS + 1, quoi(a));
        }
    }

    @Test
    void rienNeTombeAvecUnDelaiNul() {
        Effondrement e = new Effondrement(-5);
        Effondrement.Bloc b = new Effondrement.Bloc(0, 0, 0);
        e.marcher(10, b);
        assertEquals(List.of(b), e.tomber(10), "un délai négatif vaut 0 : tout de suite");
    }

    // ════════════════════════════════════════════════════════════
    //  Les cartes
    // ════════════════════════════════════════════════════════════

    @Test
    void lireUneCarte() {
        assertSame(CarteTntRun.QG, CarteTntRun.lire("qg"));
        assertSame(CarteTntRun.QG, CarteTntRun.lire("Le QG"));
        assertSame(CarteTntRun.MINE, CarteTntRun.lire("la mine"));
        assertSame(CarteTntRun.NUAGES, CarteTntRun.lire("Les Nuages"));
        assertSame(CarteTntRun.NUAGES, CarteTntRun.lire("nuage"));
        assertNull(CarteTntRun.lire("volcan"));
        assertNull(CarteTntRun.lire(null));
    }

    @Test
    void choisirEtDepouillerLeVote() {
        assertSame(CarteTntRun.MINE, CarteTntRun.choisir(CarteTntRun.QG, CarteTntRun.MINE, 1), "le vote d'abord");
        assertSame(CarteTntRun.QG, CarteTntRun.choisir(CarteTntRun.QG, null, 1), "puis les réglages");
        Set<CarteTntRun> vues = new HashSet<>();
        for (long g = 0; g < 60; g++) {
            CarteTntRun c = CarteTntRun.choisir(null, null, g);
            assertSame(c, CarteTntRun.choisir(null, null, g), "même graine, même carte");
            vues.add(c);
        }
        assertEquals(3, vues.size(), "au hasard, les trois cartes sortent");
        assertNull(CarteTntRun.depouiller(Map.of(), 1));
        Map<String, CarteTntRun> votes = new HashMap<>();
        votes.put("a", CarteTntRun.NUAGES);
        votes.put("b", CarteTntRun.NUAGES);
        votes.put("c", CarteTntRun.QG);
        assertSame(CarteTntRun.NUAGES, CarteTntRun.depouiller(votes, 7));
        votes.put("d", CarteTntRun.QG);
        Set<CarteTntRun> egal = new HashSet<>();
        for (long g = 0; g < 40; g++) {
            egal.add(CarteTntRun.depouiller(votes, g));
        }
        assertEquals(Set.of(CarteTntRun.NUAGES, CarteTntRun.QG), egal, "à égalité : l'une des premières");
    }

    @Test
    void lesReglagesParDefaut() {
        ReglagesTntRun r = ReglagesTntRun.defaut();
        assertTrue(r.voteOuvert());
        assertTrue(r.dureeMaxSec() > r.manches() * r.dureeMancheSec(), "la durée de la partie couvre toutes les manches");
        assertEquals(4, r.etages());
        assertEquals(2, r.doublesSauts());
    }

    @Test
    void leRayonGranditAvecLesJoueurs() {
        assertEquals(11, Plateaux.rayon(1));
        assertTrue(Plateaux.rayon(8) > Plateaux.rayon(2));
        assertEquals(20, Plateaux.rayon(16));
        assertEquals(20, Plateaux.rayon(40));
    }

    /** Chaque carte, avec peu et beaucoup de joueurs, et chaque nombre d'étages. */
    private static List<Arene> toutes() {
        java.util.ArrayList<Arene> out = new java.util.ArrayList<>();
        for (CarteTntRun c : CarteTntRun.values()) {
            out.add(c.dessiner(1, 4, 11));
            out.add(c.dessiner(6, 4, 22));
            out.add(c.dessiner(16, 4, 33));
            out.add(c.dessiner(4, 2, 44));
            out.add(c.dessiner(9, 3, 55));
        }
        return out;
    }

    private static final List<Arene> TOUTES = toutes();

    /** L'état d'un bloc de la maquette, sans « minecraft: » (null : rien). */
    private static String etat(Maquette m, int x, int y, int z) {
        String s = m.etat(x, y, z);
        return s == null ? null : s.replace("minecraft:", "");
    }

    private static String quoi(Arene a) {
        return a.carte().nom() + " (" + a.etages().size() + " étages, rayon " + a.rayon() + ")";
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (Arene a : TOUTES) {
            for (String etat : a.maquette().palette()) {
                if (etat == null || etat.isEmpty()) {
                    continue;
                }
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, quoi(a) + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("{"), etat);
            }
        }
    }

    @Test
    void lesEtagesSontDansLOrdreEtDUnSeulTenant() {
        for (Arene a : TOUTES) {
            List<Etage> e = a.etages();
            for (int i = 0; i < e.size(); i++) {
                assertEquals(i, e.get(i).numero(), quoi(a));
                assertEquals(Plateaux.hauteur(i), e.get(i).y(), quoi(a));
                Masque m = e.get(i).masque();
                assertEquals(m.nombre(), m.seulTenant().nombre(), quoi(a) + " : pas d'îlot détaché, étage " + i);
                assertTrue(m.nombre() > 250, quoi(a) + " : assez de sol, étage " + i + " : " + m.nombre());
                assertTrue(m.contient(0, 0), quoi(a) + " : le milieu est plein, étage " + i);
                assertTrue(e.get(i).couleur().matches("#[0-9a-f]{6}"), e.get(i).couleur());
            }
            assertTrue(a.yElimination() < e.getFirst().y(), quoi(a));
            assertEquals(e.getLast(), a.haut());
        }
    }

    /**
     * La colonne de jeu ne contient que les étages (leur dessus et la TNT dessous), le mur invisible et des lumières
     * invisibles : aucune cachette, rien d'autre sur quoi se poser.
     */
    @Test
    void laColonneDeJeuNeContientQueLesEtages() {
        for (Arene a : TOUTES) {
            Masque union = Plateaux.union(a.etages());
            int b = union.borne() + 3;
            int yb = Plateaux.bas(a.etages());
            int yh = Plateaux.haut(a.etages());
            Maquette m = a.maquette();
            for (int x = -b; x <= b; x++) {
                for (int z = -b; z <= b; z++) {
                    if (!Plateaux.pres(union, x, z, 2)) {
                        continue;
                    }
                    for (int y = yb; y <= yh; y++) {
                        String s = etat(m, x, y, z);
                        String ou = quoi(a) + " en " + x + "," + y + "," + z + " : " + s;
                        if (a.sol(x, y, z)) {
                            assertNotNull(s, ou);
                            assertFalse(s.startsWith("tnt") || s.startsWith("barrier") || s.startsWith("light["), ou);
                        } else if (a.sol(x, y + 1, z)) {
                            assertEquals("tnt[unstable=false]", s, ou);
                        } else {
                            assertTrue(s == null || s.equals("barrier") || s.startsWith("light["), ou);
                        }
                    }
                }
            }
        }
    }

    @Test
    void leMurInvisibleEntoureChaqueEtage() {
        for (Arene a : TOUTES) {
            Masque union = Plateaux.union(a.etages());
            Masque mur = Plateaux.mur(union);
            for (Etage e : a.etages()) {
                e.masque().pourChaque((x, z) -> {
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int nx = x + d[0];
                        int nz = z + d[1];
                        if (!union.contient(nx, nz)) {
                            assertTrue(mur.contient(nx, nz), quoi(a));
                            assertEquals("barrier", etat(a.maquette(), nx, e.y() + 1, nz), quoi(a) + " : mur au bord");
                            assertEquals("barrier", etat(a.maquette(), nx, e.y() + 2, nz), quoi(a) + " : mur au bord");
                        }
                    }
                });
            }
            // le mur monte plus haut qu'un double saut depuis l'étage du haut
            assertTrue(Plateaux.MUR_AU_DESSUS >= 7);
        }
    }

    @Test
    void chacunPartDeLEtageDuHaut() {
        for (Arene a : TOUTES) {
            Etage haut = a.haut();
            Set<Long> vus = new HashSet<>();
            for (PlanArene.Point p : a.apparitions()) {
                int x = (int) Math.floor(p.x());
                int z = (int) Math.floor(p.z());
                assertEquals(haut.y() + 1, (int) p.y(), quoi(a));
                assertTrue(a.sol(x, haut.y(), z), quoi(a) + " : debout sur l'étage du haut " + p);
                assertNull(etat(a.maquette(), x, haut.y() + 1, z), quoi(a) + " : place pour les pieds");
                assertNull(etat(a.maquette(), x, haut.y() + 2, z), quoi(a) + " : place pour la tête");
                vus.add(((long) x << 32) ^ (z & 0xffffffffL));
            }
            assertEquals(a.apparitions().size(), vus.size(), quoi(a) + " : chacun sa place");
        }
    }

    @Test
    void lesApparitionsSontUnParJoueur() {
        Arene a = CarteTntRun.QG.dessiner(13, 4, 5);
        assertEquals(13, a.apparitions().size());
        assertEquals(1, CarteTntRun.MINE.dessiner(1, 3, 5).apparitions().size());
    }

    @Test
    void lesSpectateursSontDansLAir() {
        for (Arene a : TOUTES) {
            PlanArene.Point s = a.spectateurs();
            int x = (int) Math.floor(s.x());
            int y = (int) Math.floor(s.y());
            int z = (int) Math.floor(s.z());
            assertNull(etat(a.maquette(), x, y, z), quoi(a));
            assertNull(etat(a.maquette(), x, y + 1, z), quoi(a));
            if (a.carte() == CarteTntRun.MINE) {
                // la Mine : de côté, à hauteur des étages, devant la fenêtre de l'échafaudage, dans la caverne
                assertTrue(y > a.etages().getFirst().y() && z > a.rayon() + 10, quoi(a));
                assertFalse(a.horsLimite(s.x(), s.y(), s.z()), quoi(a) + " : le point des spectateurs dans la limite");
            } else {
                assertTrue(y > a.haut().y() + 5, quoi(a));
                assertFalse(a.horsLimite(s.x(), s.y(), s.z()), quoi(a));
            }
        }
    }

    @Test
    void leDecorEstRiche() {
        for (Arene a : TOUTES) {
            Set<String> ids = new HashSet<>();
            int[] n = {0};
            a.maquette().pourChaque((x, y, z, s) -> {
                ids.add(Maquette.id(s));
                n[0]++;
            });
            assertTrue(ids.size() >= 30, quoi(a) + " : des matériaux variés (" + ids.size() + ")");
            assertTrue(n[0] > 20_000, quoi(a) + " : un vrai décor (" + n[0] + " blocs)");
            assertTrue(a.decor() > a.rayon() + 40, quoi(a));
            assertTrue(a.bordure() > 2 * a.decor(), quoi(a));
        }
    }

    @Test
    void chaqueCarteASonCaractere() {
        Arene qg = CarteTntRun.QG.dessiner(6, 4, 1);
        Arene mine = CarteTntRun.MINE.dessiner(6, 4, 1);
        Arene nuages = CarteTntRun.NUAGES.dessiner(6, 4, 1);
        assertEquals("bleu ciel", qg.haut().nom());
        assertEquals("violet", qg.etages().getFirst().nom());
        assertEquals("sable", mine.haut().nom());
        assertEquals("blanc", nuages.haut().nom());
        // chaque étage a sa couleur
        for (Arene a : List.of(qg, mine, nuages)) {
            Set<String> noms = new HashSet<>();
            a.etages().forEach(e -> noms.add(e.nom()));
            assertEquals(4, noms.size(), quoi(a));
        }
        // la Mine est fermée : de la roche au-dessus de l'étage du haut, au milieu
        boolean roche = false;
        for (int y = mine.haut().y() + 12; y < mine.haut().y() + 60; y++) {
            String s = etat(mine.maquette(), 0, y, 0);
            roche |= s != null && !s.startsWith("light[");
        }
        assertTrue(roche, "un plafond de roche au-dessus de la Mine");
        // 2 étages : on garde les étages du haut (le bleu ciel du QG reste en haut)
        Arene deux = CarteTntRun.QG.dessiner(3, 2, 1);
        assertEquals(List.of("jaune", "bleu ciel"), deux.etages().stream().map(Etage::nom).toList());
        // le QG écrit « QG » en blanc sur l'étage du haut
        int[] blanc = {0};
        qg.haut().masque().pourChaque((x, z) -> {
            if ("white_concrete_powder".equals(etat(qg.maquette(), x, qg.haut().y(), z))) {
                blanc[0]++;
            }
        });
        assertTrue(blanc[0] > 20, "QG écrit en blanc : " + blanc[0]);
    }

    @Test
    void lesCartesSeDessinentVite() {
        for (CarteTntRun c : CarteTntRun.values()) {
            long t = System.nanoTime();
            c.dessiner(16, 4, 99);
            long ms = (System.nanoTime() - t) / 1_000_000;
            assertTrue(ms < 8_000, c + " : " + ms + " ms");
        }
    }

    @Test
    void laPlumeEtLeBilanNeDependentQueDuJeu() {
        assertEquals("1:05", PartieTntRun.minutes(65));
        assertEquals("0:00", PartieTntRun.minutes(-3));
        assertEquals("2 min", PartieTntRun.minutesTexte(120));
        assertEquals("45 s", PartieTntRun.minutesTexte(45));
        assertEquals("1 min 30 s", PartieTntRun.minutesTexte(90));
    }

    // ════════════════════════════════════════════════════════════
    //  Qui gagne une manche (départage au tick près)
    // ════════════════════════════════════════════════════════════

    private static final java.util.UUID A = new java.util.UUID(0, 1);
    private static final java.util.UUID B = new java.util.UUID(0, 2);
    private static final java.util.UUID C = new java.util.UUID(0, 3);

    private static IssueManche.Coureur debout(java.util.UUID id, int blocs) {
        return new IssueManche.Coureur(id, true, 0, blocs);
    }

    private static IssueManche.Coureur tombe(java.util.UUID id, long tick, int blocs) {
        return new IssueManche.Coureur(id, false, tick, blocs);
    }

    @Test
    void leDernierDeboutGagne() {
        IssueManche.Issue i = IssueManche.juger(List.of(tombe(A, 100, 8), debout(B, 12), tombe(C, 140, 9)));
        assertEquals(List.of(B), i.gagnants());
        assertFalse(i.nulle());
        assertEquals(List.of(A, C), i.ordre());
    }

    @Test
    void ceuxTombesEnDernierGagnentAuTickPres() {
        // plus personne debout : le dernier tombé gagne, même un tick plus tard
        IssueManche.Issue i = IssueManche.juger(List.of(tombe(A, 100, 8), tombe(B, 141, 12), tombe(C, 140, 9)));
        assertEquals(List.of(B), i.gagnants());
        // au même tick : égalité entre ces deux-là seulement
        i = IssueManche.juger(List.of(tombe(A, 100, 8), tombe(B, 140, 12), tombe(C, 140, 9)));
        assertEquals(Set.of(B, C), Set.copyOf(i.gagnants()));
        assertFalse(i.nulle());
    }

    @Test
    void toutLeMondeTombeEnsembleMancheNulle() {
        // des joueurs qui n'ont pas bougé traversent les étages au même rythme : personne ne marque
        IssueManche.Issue i = IssueManche.juger(List.of(tombe(A, 200, 8), tombe(B, 200, 8), tombe(C, 200, 8)));
        assertTrue(i.gagnants().isEmpty());
        assertTrue(i.nulle());
    }

    @Test
    void sansBlocTombeOnNeMarqueJamais() {
        IssueManche.Issue i = IssueManche.juger(List.of(tombe(A, 100, 8), debout(B, 0)));
        assertTrue(i.gagnants().isEmpty());
        assertTrue(i.nulle());
        i = IssueManche.juger(List.of(tombe(A, 100, 8), tombe(B, 120, 0), tombe(C, 120, 3)));
        assertEquals(List.of(C), i.gagnants());
        // au temps, ceux encore debout gagnent ensemble
        i = IssueManche.juger(List.of(debout(A, 30), debout(B, 31), tombe(C, 50, 2)));
        assertEquals(Set.of(A, B), Set.copyOf(i.gagnants()));
        assertTrue(IssueManche.juger(List.of()).gagnants().isEmpty());
    }

    // ════════════════════════════════════════════════════════════
    //  Les retouches des cartes
    // ════════════════════════════════════════════════════════════

    @Test
    void lesEtagesDuQGOntQuatreCouleursFranches() {
        Arene qg = CarteTntRun.QG.dessiner(6, 4, 1);
        assertEquals(List.of("violet", "rose", "jaune", "bleu ciel"), qg.etages().stream().map(Etage::nom).toList());
        assertEquals(4, qg.etages().stream().map(Etage::couleur).distinct().count());
        // aucun étage ne porte la couleur d'un autre étage (le cœur du lilas était rose)
        for (Etage e : qg.etages()) {
            String propre = DessinQG.couleurDe(e);
            Set<String> autres = new HashSet<>();
            qg.etages().stream().filter(o -> o != e).forEach(o -> autres.add(DessinQG.couleurDe(o)));
            e.masque().pourChaque((x, z) -> {
                String s = etat(qg.maquette(), x, e.y(), z);
                for (String a : autres) {
                    assertFalse(s.startsWith(a + "_concrete"), e.nom() + " : " + s + " en " + x + "," + z);
                }
                assertTrue(s.startsWith(propre + "_") || s.startsWith("white_"), e.nom() + " : " + s);
            });
            // une bande de la couleur de l'étage autour des tours, à sa hauteur
            int[] bande = {0};
            for (int x = -qg.decor(); x <= qg.decor(); x++) {
                for (int z = -qg.decor(); z <= qg.decor(); z++) {
                    if ((propre + "_concrete").equals(etat(qg.maquette(), x, e.y(), z)) && !e.contient(x, z)) {
                        bande[0]++;
                    }
                }
            }
            assertTrue(bande[0] >= 4 * 12, e.nom() + " : bandes des tours " + bande[0]);
        }
    }

    @Test
    void laMineEstEclaireeEtOuverteAuSud() {
        Arene mine = CarteTntRun.MINE.dessiner(6, 4, 1);
        Map<String, Integer> n = new HashMap<>();
        mine.maquette().pourChaque((x, y, z, s) -> n.merge(Maquette.id(s).replace("minecraft:", ""), 1, Integer::sum));
        assertTrue(n.getOrDefault("glow_lichen", 0) > 400, "du lichen luisant : " + n.get("glow_lichen"));
        assertTrue(n.getOrDefault("rail", 0) > 150, "la voie de wagonnets : " + n.get("rail"));
        assertTrue(n.getOrDefault("amethyst_cluster", 0) > 10, "des cristaux : " + n.get("amethyst_cluster"));
        assertTrue(n.getOrDefault("sea_pickle", 0) > 5, "des cornichons de mer : " + n.get("sea_pickle"));
        assertTrue(n.getOrDefault("shroomlight", 0) + n.getOrDefault("ochre_froglight", 0) > 100,
                "des fissures de lumière et l'enseigne");
        assertEquals(0, n.getOrDefault("sea_lantern", 0), "plus de blocs pâles sous l'eau");
        // six poteaux, aucun dans le lac (ils sont posés sur des socles de roche)
        int rs = mine.rayon() + 7;
        int[][] pts = DessinMine.poteaux(rs);
        assertEquals(6, pts.length);
        for (int[] p : pts) {
            assertFalse("water[level=0]".equals(etat(mine.maquette(), p[0], DessinMine.LAC, p[1])));
        }
        // la fenêtre du sud : rien entre les poteaux du sud, du bas au haut de l'échafaudage, sur 10 blocs
        int top = mine.haut().y();
        for (int x = -5; x <= 4; x++) {
            for (int y = mine.etages().getFirst().y() - 2; y <= top + 6; y++) {
                for (int z = mine.rayon() + 3; z <= rs + 2; z++) {
                    String s = etat(mine.maquette(), x, y, z);
                    assertTrue(s == null || s.startsWith("barrier") || s.startsWith("light["),
                            "fenêtre du sud en " + x + "," + y + "," + z + " : " + s);
                }
            }
        }
        // la voie : chaque rail a deux voisins (un cercle continu)
        List<int[]> voie = DessinMine.cercle(30.4);
        for (int i = 0; i < voie.size(); i++) {
            int[] a = voie.get(i);
            int[] b = voie.get((i + 1) % voie.size());
            assertEquals(1, Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]), "voie continue en " + i);
        }
        assertEquals(voie.size(), voie.stream().map(v -> v[0] + "," + v[1]).distinct().count());
        // l'enseigne : lettres de lumière dorée sur pierre noire
        assertTrue(n.getOrDefault("polished_blackstone", 0) > 300);
    }

    @Test
    void lesSpectateursDeLaMineNeTraversentPasLaParoi() {
        for (int j : new int[]{1, 6, 16}) {
            Arene mine = CarteTntRun.MINE.dessiner(j, 4, 7);
            assertNotNull(mine.limite());
            // tout point dans la limite est dans la caverne (pas dans la roche, pas derrière la paroi)
            Arene.Limite l = mine.limite();
            for (int k = 0; k < 400; k++) {
                double a = k * 0.7;
                double b = (k % 20) / 20.0 * Math.PI - Math.PI / 2;
                double x = l.x() + Math.cos(a) * Math.cos(b) * l.horizontal() * 0.99;
                double z = l.z() + Math.sin(a) * Math.cos(b) * l.horizontal() * 0.99;
                double y = l.y() + Math.sin(b) * l.vertical() * 0.99;
                String s = etat(mine.maquette(), (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
                assertTrue(s == null || !s.matches(".*(stone|deepslate|tuff|andesite|calcite|amethyst_block|_ore).*")
                        || s.contains("brick") || s.contains("cobble") || s.contains("blackstone"),
                        "dans la roche : " + s); // seulement l'enseigne, les socles et la corniche, faits de main d'homme
            }
            assertTrue(mine.horsLimite(0.5, mine.limite().y(), mine.limite().horizontal() + 5));
        }
        assertNull(CarteTntRun.QG.dessiner(4, 4, 1).limite());
    }

    @Test
    void lesNuagesOntUneMerBasseEtGrandeSansGris() {
        Arene a = CarteTntRun.NUAGES.dessiner(6, 4, 3);
        int[] hautMer = {Integer.MIN_VALUE};
        int[] loin = {0};
        Map<String, Integer> n = new HashMap<>();
        a.maquette().pourChaque((x, y, z, s) -> {
            String id = Maquette.id(s).replace("minecraft:", "");
            n.merge(id, 1, Integer::sum);
            if ((id.equals("snow_block") || id.equals("white_concrete")) && Math.hypot(x, z) < 40
                    && y < Plateaux.Y_BAS - 15) {
                hautMer[0] = Math.max(hautMer[0], y);
            }
            if (Math.hypot(x, z) > 100 && (id.equals("snow_block") || id.equals("pink_wool"))) {
                loin[0]++;
            }
        });
        assertTrue(hautMer[0] <= 84, "la mer de nuages bien sous l'étage du bas : " + hautMer[0]);
        assertTrue(loin[0] > 200, "des bancs de nuages au loin : " + loin[0]);
        assertEquals(0, n.getOrDefault("light_gray_wool", 0), "plus de dessous gris");
        assertTrue(n.getOrDefault("pink_wool", 0) > 200, "le côté du soleil rosé");
        // l'étage du haut : bord bleu ciel et étoiles dorées
        Etage haut = a.haut();
        int[] bleu = {0};
        int[] or = {0};
        haut.masque().pourChaque((x, z) -> {
            String s = etat(a.maquette(), x, haut.y(), z);
            bleu[0] += "light_blue_concrete".equals(s) ? 1 : 0;
            or[0] += "yellow_concrete_powder".equals(s) ? 1 : 0;
            assertFalse(s.startsWith("light_gray"), s);
        });
        assertTrue(bleu[0] > 40 && or[0] > 20, bleu[0] + " " + or[0]);
    }

    @Test
    void leQGAUnDecorLointainEtUnPanneauAuSud() {
        Arene a = CarteTntRun.QG.dessiner(6, 4, 2);
        Map<String, Integer> n = new HashMap<>();
        int[] loin = {0};
        a.maquette().pourChaque((x, y, z, s) -> {
            n.merge(Maquette.id(s).replace("minecraft:", ""), 1, Integer::sum);
            if (Math.hypot(x, z) > a.rayon() + 50) {
                loin[0]++;
            }
        });
        assertTrue(loin[0] > 3000, "des îles au loin : " + loin[0]);
        assertTrue(n.getOrDefault("spruce_door", 0) >= 4, "deux maisons");
        assertTrue(n.getOrDefault("rail", 0) == 0);
        // le panneau « QG » du sud se voit depuis les étages, sans cacher les étages aux spectateurs
        int z = a.rayon() + 24;
        int lettres = 0;
        for (int x = -30; x <= 30; x++) {
            for (int y = Plateaux.Y_BAS; y < Plateaux.Y_BAS + 30; y++) {
                if ("white_concrete".equals(etat(a.maquette(), x, y, z))) {
                    lettres++;
                }
                if (y > Plateaux.Y_BAS + 23) {
                    String s = etat(a.maquette(), x, y, z + 1);
                    assertTrue(s == null || !s.equals("blue_concrete"), "panneau trop haut en " + x + "," + y);
                }
            }
        }
        assertTrue(lettres > 30, "le Q en blanc : " + lettres);
    }
}
