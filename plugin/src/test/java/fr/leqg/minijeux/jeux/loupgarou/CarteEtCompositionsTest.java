package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.loupgarou.coeur.Camp;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.Role;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les compositions de 4 à 15 joueurs et la carte du village autour du feu. */
class CarteEtCompositionsTest {

    @Test
    void compositionsDeQuatreAQuinze() {
        for (Mode mode : List.of(Mode.SIMPLE, Mode.NORMAL, Mode.MAX)) {
            for (int n = CompositionsRond.MIN; n <= CompositionsRond.MAX; n++) {
                List<Role> c = CompositionsRond.pour(mode, n);
                assertEquals(List.of(), CompositionsRond.erreurs(c, n), mode + " " + n + " : " + c);
            }
            assertEquals(List.of(), CompositionsRond.pour(mode, 3));
            assertEquals(List.of(), CompositionsRond.pour(mode, 16));
        }
        assertEquals(List.of(), CompositionsRond.pour(Mode.PERSO, 8), "pas de mode Perso en rond");
        long loups15 = CompositionsRond.pour(Mode.NORMAL, 15).stream().filter(r -> r.camp() == Camp.LOUPS).count();
        long loups12 = CompositionsRond.pour(Mode.NORMAL, 12).stream().filter(r -> r.camp() == Camp.LOUPS).count();
        assertEquals(loups12 + 1, loups15, "un loup de plus à 15");
        assertTrue(CompositionsRond.pour(Mode.MAX, 13).contains(Role.VILLAGEOIS_VILLAGEOIS));
        assertFalse(CompositionsRond.erreurs(List.of(Role.LOUP_GAROU, Role.LOUP_GAROU, Role.SIMPLE_VILLAGEOIS,
                Role.SIMPLE_VILLAGEOIS), 4).isEmpty(), "autant de loups que de villageois : refusé");
    }

    @Test
    void chaquePlaceEstSurUneSoucheTourneeVersLeFeu() {
        for (int n : new int[]{4, 5, 6, 8, 10, 12, 15}) {
            CarteVillage.Carte c = CarteVillage.pour(42L + n, n);
            Maquette m = c.maquette();
            assertEquals(n, c.places().size());
            Set<String> blocs = new HashSet<>();
            for (PlanArene.Point p : c.places()) {
                int x = (int) Math.floor(p.x());
                int z = (int) Math.floor(p.z());
                int y = (int) Math.floor(p.y());
                assertTrue(blocs.add(x + "," + z), "deux places au même endroit (" + n + ")");
                assertFalse(m.vide(x, y - 1, z), "une souche sous chaque place");
                assertTrue(m.vide(x, y, z) && m.vide(x, y + 1, z), "rien à hauteur de tête (" + m.id(x, y, z) + ")");
                // tourné vers le feu (au centre) : direction du regard de Minecraft (-sin yaw, cos yaw)
                double yaw = Math.toRadians(p.yaw());
                double dx = -Math.sin(yaw);
                double dz = Math.cos(yaw);
                double vx = 0.5 - p.x();
                double vz = 0.5 - p.z();
                double l = Math.hypot(vx, vz);
                assertTrue((dx * vx + dz * vz) / l > 0.97, "regarde le feu");
                assertTrue(l < CarteVillage.RAYON_VILLAGE, "dans le cercle du village");
                // aucune autre place collée à celle-ci
                for (PlanArene.Point q : c.places()) {
                    if (q != p) {
                        assertTrue(Math.hypot(q.x() - p.x(), q.z() - p.z()) >= 2, "places trop serrées (" + n + ")");
                    }
                }
            }
            // le feu au centre, les spectateurs au-dessus du cercle
            assertEquals("minecraft:campfire", m.id(0, CarteVillage.SOL + 1, 0));
            assertTrue(c.spectateurs().y() > CarteVillage.SOL + 5);
            assertTrue(c.yElimination() < CarteVillage.SOL);
        }
    }

    @Test
    void laMemeGraineDonneLaMemeCarte() {
        CarteVillage.Carte a = CarteVillage.pour(7, 9);
        CarteVillage.Carte b = CarteVillage.pour(7, 9);
        assertEquals(a.places(), b.places());
        assertEquals(a.maquette().palette(), b.maquette().palette());
        assertTrue(a.maquette().palette().contains("minecraft:bell[attachment=floor,facing=north,powered=false]")
                || a.maquette().palette().stream().anyMatch(s -> s.startsWith("minecraft:bell")), "la cloche de la mairie");
    }

    @Test
    void dureeMaxLarge() {
        int d = LoupGarouTranquille.dureeMax(ReglagesLoupGarou.defaut());
        assertTrue(d >= 40 * 60, "un filet très large : " + d);
        assertTrue(d <= 3 * 3600);
    }
}
