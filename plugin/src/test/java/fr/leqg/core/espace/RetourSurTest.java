package fr.leqg.core.espace;

import fr.leqg.core.espace.RetourSur.Bloc;
import fr.leqg.core.espace.RetourSur.Raison;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Le point de retour sur de faux mondes : exact, ou au plus près s'il est devenu dangereux ou bouché. */
class RetourSurTest {

    /** Un faux monde : de l'air partout, un sol de pierre à y = 63, et les blocs posés à la main. */
    private static final class Grille implements RetourSur.Monde {
        final Map<String, Bloc> blocs = new HashMap<>();
        int sol = 63;

        Grille set(int x, int y, int z, Bloc b) {
            blocs.put(x + "," + y + "," + z, b);
            return this;
        }

        @Override
        public int minY() {
            return -64;
        }

        @Override
        public int maxY() {
            return 320;
        }

        @Override
        public Bloc bloc(int x, int y, int z) {
            Bloc b = blocs.get(x + "," + y + "," + z);
            if (b != null) {
                return b;
            }
            return y <= sol ? Bloc.SOLIDE : Bloc.LIBRE;
        }

        @Override
        public int plusHaut(int x, int z) {
            for (int y = maxY() - 1; y >= minY(); y--) {
                if (bloc(x, y, z) == Bloc.SOLIDE) {
                    return y;
                }
            }
            return minY() - 1;
        }
    }

    private static RetourSur.Choix choisir(Grille g, double y, boolean sol) {
        return RetourSur.choisir(g, 10.5, y, -3.5, sol, 0.5, 70, 0.5);
    }

    @Test
    void lEndroitExact() {
        RetourSur.Choix c = choisir(new Grille(), 64, true);
        assertEquals(Raison.EXACT, c.raison());
        assertEquals(10.5, c.x());
        assertEquals(64, c.y());
        assertEquals(-3.5, c.z());
    }

    @Test
    void quelquUnAConstruitLaOnSeMetACote() {
        Grille g = new Grille().set(10, 64, -4, Bloc.SOLIDE).set(10, 65, -4, Bloc.SOLIDE);
        RetourSur.Choix c = choisir(g, 64, true);
        assertEquals(Raison.PROCHE, c.raison());
        assertEquals(64, c.y(), "à la même hauteur");
        assertEquals(1, Math.max(Math.abs(c.x() - 10.5), Math.abs(c.z() + 3.5)), "juste à côté");
    }

    @Test
    void laveOuFeuAuxPiedsOnSeMetACote() {
        for (int y : new int[]{64, 65}) {
            Grille g = new Grille().set(10, y, -4, Bloc.DANGER);
            RetourSur.Choix c = choisir(g, 64, true);
            assertEquals(Raison.PROCHE, c.raison(), "danger à y=" + y);
            assertEquals(64, c.y());
        }
    }

    @Test
    void enfermeDansUnCubeOnMonteSurLeToit() {
        // un cube plein de 9 × 9 × 9 autour du point de départ (plus de 4 blocs de chaque côté)
        Grille g = new Grille();
        for (int x = 5; x <= 15; x++) {
            for (int z = -9; z <= 1; z++) {
                for (int y = 64; y <= 74; y++) {
                    g.set(x, y, z, Bloc.SOLIDE);
                }
            }
        }
        RetourSur.Choix c = choisir(g, 64, true);
        assertEquals(Raison.AU_DESSUS, c.raison());
        assertEquals(75, c.y());
    }

    @Test
    void solCreuseOnDescendJusquAuSol() {
        // le sol sous ses pieds a été creusé sur 3 blocs
        Grille g = new Grille().set(10, 63, -4, Bloc.LIBRE).set(10, 62, -4, Bloc.LIBRE).set(10, 61, -4, Bloc.LIBRE);
        RetourSur.Choix c = choisir(g, 64, true);
        assertEquals(Raison.EN_DESSOUS, c.raison());
        assertEquals(61, c.y());
        // en volant (créatif), il reste exactement en l'air
        assertEquals(Raison.EXACT, choisir(g, 64, false).raison());
    }

    @Test
    void lEauPorte() {
        Grille g = new Grille().set(10, 64, -4, Bloc.EAU);
        assertEquals(Raison.EXACT, choisir(g, 64, true).raison());
    }

    @Test
    void puitsDeLaveSousLeVideOnPrendLeSommet() {
        // plus aucun sol en dessous ni au-dessus, mais un bloc tout en haut de la colonne
        Grille g = new Grille();
        g.sol = -100;
        g.set(10, 200, -4, Bloc.SOLIDE);
        RetourSur.Choix c = choisir(g, 64, true);
        assertEquals(Raison.AU_DESSUS, c.raison());
        assertEquals(201, c.y());
        assertEquals(10.5, c.x());
    }

    @Test
    void rienDeSurLePointDApparition() {
        Grille g = new Grille();
        g.sol = -100; // du vide partout
        RetourSur.Choix c = choisir(g, 64, true);
        assertEquals(Raison.APPARITION, c.raison());
        assertEquals(0.5, c.x());
        assertEquals(70, c.y());
    }

    @Test
    void horsDuMonde() {
        assertEquals(Raison.AU_DESSUS, choisir(new Grille(), -200, true).raison());
    }
}
