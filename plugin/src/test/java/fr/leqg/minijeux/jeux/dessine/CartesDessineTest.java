package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les salles du Dessine et devine : de vrais blocs, un tableau blanc de 32 × 18 éclairé partout pareil (rien qui fasse
 * d'ombre), des places où l'on tient debout et d'où l'on voit tout le tableau, par-dessus la tête du dessinateur.
 */
class CartesDessineTest {

    static final List<PlanDessine> TOUTES = new ArrayList<>();

    static {
        for (long g : new long[]{7, 42, -99, 20261206}) {
            for (CarteDessine c : CarteDessine.values()) {
                TOUTES.add(c.dessiner(g));
            }
        }
    }

    /** Peut-on être dans ce bloc (ou voir à travers) ? */
    static boolean libre(Maquette m, int x, int y, int z) {
        String id = m.id(x, y, z);
        return id == null || id.equals("minecraft:light") || id.endsWith("_carpet");
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (PlanDessine d : TOUTES) {
            for (String etat : d.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, d.carte().nom() + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("[") && (m.data == org.bukkit.block.data.BlockData.class
                                || !org.bukkit.block.data.BlockData.class.isAssignableFrom(m.data)),
                        d.carte().nom() + " : propriétés sur un bloc qui n'en a pas : " + etat);
                String id = Maquette.id(etat);
                assertFalse(id.equals("minecraft:water") || id.equals("minecraft:lava") || id.equals("minecraft:fire")
                        || id.equals("minecraft:sand") || id.equals("minecraft:gravel"), d.carte().nom() + " : " + etat);
            }
        }
    }

    @Test
    void leTableauEstBlancEtEclaireSansOmbre() {
        for (PlanDessine d : TOUTES) {
            Maquette m = d.maquette();
            for (int u = 0; u < PlanDessine.LARGEUR; u++) {
                for (int v = 0; v < PlanDessine.HAUTEUR; v++) {
                    int x = d.x0() + u;
                    int y = d.y0() + v;
                    assertTrue(m.est(x, y, d.zTableau(), Couleur.FOND.bloc()), d.carte().nom() + " case " + u + "," + v);
                    assertEquals("minecraft:light[level=15,waterlogged=false]", m.etat(x, y, d.zTableau() + 1),
                            d.carte().nom() + " lumière " + u + "," + v);
                }
            }
            // rien devant le tableau, à un bloc de ses bords (l'occlusion ambiante ferait des ombres sur les cases)
            for (int x = d.x0() - 1; x <= d.x0() + PlanDessine.LARGEUR; x++) {
                for (int y = d.y0() - 1; y <= d.y0() + PlanDessine.HAUTEUR; y++) {
                    String id = m.id(x, y, d.zTableau() + 1);
                    assertTrue(id == null || id.equals("minecraft:light"),
                            d.carte().nom() + " : " + id + " devant le tableau en " + x + "," + y);
                }
            }
            // le tableau est posé contre un mur (personne ne passe derrière)
            for (int x = d.x0(); x < d.x0() + PlanDessine.LARGEUR; x++) {
                for (int y = d.y0(); y < d.y0() + PlanDessine.HAUTEUR; y++) {
                    assertFalse(m.vide(x, y, d.zTableau() - 1), d.carte().nom() + " derrière " + x + "," + y);
                }
            }
        }
    }

    @Test
    void chaquePlaceTientDebout() {
        for (PlanDessine d : TOUTES) {
            Maquette m = d.maquette();
            assertTrue(d.places().size() >= ReglagesDessine.JOUEURS_MAX, d.carte().nom() + " : " + d.places().size());
            Set<String> vues = new HashSet<>();
            for (PlanArene.Point p : d.places()) {
                int x = (int) Math.floor(p.x());
                int z = (int) Math.floor(p.z());
                assertTrue(vues.add(x + "," + z), d.carte().nom() + " : deux places en " + x + "," + z);
                int pieds = (int) Math.floor(p.y() - 0.01);
                assertFalse(libre(m, x, pieds, z), d.carte().nom() + " : rien sous " + p);
                for (double h = 0.1; h < 1.8; h += 0.4) {
                    int y = (int) Math.floor(p.y() + h);
                    if (y == pieds) {
                        continue;
                    }
                    assertTrue(libre(m, x, y, z), d.carte().nom() + " : pas de place pour la tête en " + p + " (" + m.id(x, y, z) + ")");
                }
                assertTrue(d.gradins().contient(p.x(), p.y(), p.z()), d.carte().nom() + " : hors des gradins " + p);
            }
            PlanArene.Point des = d.dessinateur();
            assertTrue(d.scene().contient(des.x(), des.y(), des.z()), d.carte().nom());
            assertFalse(libre(m, (int) Math.floor(des.x()), (int) Math.floor(des.y()) - 1, (int) Math.floor(des.z())));
            assertTrue(libre(m, (int) Math.floor(des.x()), (int) Math.floor(des.y()), (int) Math.floor(des.z())));
            assertTrue(libre(m, (int) Math.floor(des.x()), (int) Math.floor(des.y()) + 1, (int) Math.floor(des.z())));
            PlanArene.Point sp = d.spectateurs();
            assertTrue(d.salle().contient(sp.x(), sp.y(), sp.z()), d.carte().nom() + " spectateurs");
            for (int k = 0; k <= 2; k++) {
                assertTrue(libre(m, (int) Math.floor(sp.x()), (int) Math.floor(sp.y()) + k, (int) Math.floor(sp.z())),
                        d.carte().nom() + " spectateurs dans un bloc");
            }
        }
    }

    @Test
    void deChaquePlaceOnVoitToutLeTableau() {
        for (PlanDessine d : TOUTES) {
            Maquette m = d.maquette();
            for (PlanArene.Point p : d.places()) {
                double ex = p.x();
                double ey = p.y() + 1.62;
                double ez = p.z();
                for (double[] c : coins(d)) {
                    String gene = gene(m, d, true, ex, ey, ez, c[0], c[1], c[2]);
                    assertNull(gene, d.carte().nom() + " : depuis " + p + " vers " + c[0] + "," + c[1] + " : " + gene);
                }
            }
        }
    }

    /** Les coins du tableau, le milieu des bords et le centre, sur sa face peinte. */
    static List<double[]> coins(PlanDessine d) {
        List<double[]> l = new ArrayList<>();
        double face = d.zTableau() + 1.0 + 0.02;
        for (double u : new double[]{0.5, PlanDessine.LARGEUR / 2.0, PlanDessine.LARGEUR - 0.5}) {
            for (double v : new double[]{0.5, PlanDessine.HAUTEUR / 2.0, PlanDessine.HAUTEUR - 0.5}) {
                l.add(new double[]{d.x0() + u, d.y0() + v, face});
            }
        }
        return l;
    }

    /** Le premier bloc (ou la tête du dessinateur) entre l'œil et ce point, ou null. */
    static String gene(Maquette m, PlanDessine d, boolean tete, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dist = Math.sqrt((tx - ex) * (tx - ex) + (ty - ey) * (ty - ey) + (tz - ez) * (tz - ez));
        PlanArene.Point des = d.dessinateur();
        for (double t = 0.3; t < dist; t += 0.05) {
            double x = ex + (tx - ex) * t / dist;
            double y = ey + (ty - ey) * t / dist;
            double z = ez + (tz - ez) * t / dist;
            int bx = (int) Math.floor(x);
            int by = (int) Math.floor(y);
            int bz = (int) Math.floor(z);
            if (!libre(m, bx, by, bz) && !m.est(bx, by, bz, "barrier")) { // une barrière ne se voit pas
                return m.etat(bx, by, bz) + " en " + bx + "," + by + "," + bz;
            }
            if (tete && Math.abs(x - des.x()) < 0.3 && Math.abs(z - des.z()) < 0.3 && y >= des.y() && y < des.y() + 1.85) {
                return "la tête du dessinateur";
            }
        }
        return null;
    }

    @Test
    void leDessinateurVoitEtVise() {
        for (PlanDessine d : TOUTES) {
            PlanArene.Point p = d.dessinateur();
            double ex = p.x();
            double ey = p.y() + 1.62;
            double ez = p.z();
            for (double[] c : coins(d)) {
                assertNull(gene(d.maquette(), d, false, ex, ey, ez, c[0], c[1], c[2]), d.carte().nom());
                double dx = c[0] - ex;
                double dy = c[1] - ey;
                double dz = c[2] - 0.02 - ez;
                double n = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double[] uv = d.vise(ex, ey, ez, dx / n, dy / n, dz / n);
                assertNotNull(uv);
                assertEquals(c[0] - d.x0(), uv[0], 1e-6);
                assertEquals(c[1] - d.y0(), uv[1], 1e-6);
            }
            assertNull(d.vise(ex, ey, ez, 0, 0, 1), "dos au tableau");
        }
    }

    @Test
    void lesTroisSallesSontDifferentes() {
        Set<Set<String>> palettes = new HashSet<>();
        for (CarteDessine c : CarteDessine.values()) {
            PlanDessine d = c.dessiner(42);
            assertEquals(c, d.carte());
            Set<String> ids = new HashSet<>();
            for (String e : d.maquette().palette()) {
                if (!e.isEmpty()) {
                    ids.add(Maquette.id(e));
                }
            }
            assertTrue(ids.size() >= 30, c.nom() + " : seulement " + ids.size() + " sortes de blocs");
            palettes.add(ids);
            assertTrue(d.bordure() > 60 && d.bordure() < 200, c.nom() + " " + d.bordure());
            assertTrue(d.podium().size() == 3);
            for (PlanArene.Point p : d.podium()) {
                assertTrue(d.scene().contient(p.x(), p.y() - 3, p.z()) || d.scene().contient(p.x(), p.y(), p.z()));
            }
        }
        assertEquals(3, palettes.size());
    }
}
