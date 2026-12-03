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
            assertTrue(y > a.haut().y() + 5, quoi(a));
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
        assertEquals(List.of("lilas", "bleu ciel"), deux.etages().stream().map(Etage::nom).toList());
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
}
