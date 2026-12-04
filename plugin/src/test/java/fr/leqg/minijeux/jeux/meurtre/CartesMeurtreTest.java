package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les cartes du Meurtre au QG : jouables d'un bout à l'autre, fermées, sans piège, riches. */
class CartesMeurtreTest {

    static final List<CarteDessinee> TOUTES = new ArrayList<>();

    static {
        for (CarteMeurtre c : CarteMeurtre.values()) {
            TOUTES.add(c.dessiner(7));
        }
    }

    private static int[] pieds(PlanArene.Point p) {
        return new int[]{(int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())};
    }

    private static String xyz(int[] p) {
        return p[0] + " " + p[1] + " " + p[2];
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (CarteDessinee d : TOUTES) {
            for (String etat : d.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, d.carte().nom() + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("{"), etat);
            }
        }
    }

    @Test
    void assezDeDepartsBienEspaces() {
        for (CarteDessinee d : TOUTES) {
            assertTrue(d.departs().size() >= 16, d.carte().nom() + " : " + d.departs().size() + " départs");
            for (int i = 0; i < d.departs().size(); i++) {
                for (int j = i + 1; j < d.departs().size(); j++) {
                    PlanArene.Point a = d.departs().get(i);
                    PlanArene.Point b = d.departs().get(j);
                    double dist = Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.z() - b.z(), 2));
                    // d'un étage à l'autre, un plancher les sépare : on ne se voit pas
                    assertTrue(dist >= 6 || Math.abs(a.y() - b.y()) >= 4, d.carte().nom() + " : départs trop proches " + xyz(pieds(a)) + " et "
                            + xyz(pieds(b)));
                }
            }
            assertTrue(d.or().size() >= 30, d.carte().nom() + " : " + d.or().size() + " points d'or");
        }
    }

    /** Personne ne démarre le nez dans un mur : au moins 4 blocs dégagés devant les yeux, dans la direction du regard. */
    @Test
    void chaqueDepartRegardeLaPiece() {
        List<String> pb = new ArrayList<>();
        for (CarteMeurtre c : CarteMeurtre.values()) {
            for (long graine : new long[]{5, 7, 123, 99_999}) {
                CarteDessinee d = c.dessiner(graine);
                for (PlanArene.Point p : d.departs()) {
                    int[] q = pieds(p);
                    double a = Math.toRadians(p.yaw());
                    int dx = (int) Math.round(-Math.sin(a));
                    int dz = (int) Math.round(Math.cos(a));
                    int vue = Bati.vue(d.maquette(), q[0], q[1] + 1, q[2], dx, dz, 8);
                    if (vue < 4) {
                        pb.add(c.nom() + " (graine " + graine + ") : départ " + xyz(q) + " regarde un mur à " + vue
                                + " bloc(s), vers " + dx + "," + dz);
                    }
                }
            }
        }
        assertTrue(pb.isEmpty(), String.join("\n", pb));
    }

    /** Ce qu'il y a autour d'un point (pieds en y) : pour comprendre un échec. */
    static String autour(Maquette m, int x, int y, int z) {
        return "[sol " + m.id(x, y - 1, z) + ", pieds " + m.id(x, y, z) + ", tête " + m.id(x, y + 1, z) + "]";
    }

    @Test
    void toutSeRejointSansSortirNiSeCoincer() {
        List<String> pb = new ArrayList<>();
        for (CarteDessinee d : TOUTES) {
            String n = d.carte().nom() + " : ";
            Maquette m = d.maquette();
            Parcours pa = new Parcours(m, d.jeu());
            int[] s = pieds(d.departs().getFirst());
            assertTrue(pa.debout(s[0], s[1], s[2]), n + "premier départ inutilisable " + xyz(s) + autour(m, s[0], s[1], s[2]));
            Set<Long> vu = pa.atteint(s[0], s[1], s[2]);
            for (PlanArene.Point p : d.departs()) {
                int[] q = pieds(p);
                if (!pa.debout(q[0], q[1], q[2])) {
                    pb.add(n + "départ où l'on ne tient pas " + xyz(q) + autour(m, q[0], q[1], q[2]));
                } else if (!vu.contains(Parcours.cle(q[0], q[1], q[2]))) {
                    pb.add(n + "départ injoignable " + xyz(q));
                }
            }
            Set<String> memes = new HashSet<>();
            for (int[] o : d.or()) {
                if (!memes.add(xyz(o))) {
                    pb.add(n + "point d'or en double " + xyz(o));
                }
                if (!pa.debout(o[0], o[1], o[2])) {
                    pb.add(n + "or où l'on ne tient pas " + xyz(o) + autour(m, o[0], o[1], o[2]));
                } else if (!vu.contains(Parcours.cle(o[0], o[1], o[2]))) {
                    pb.add(n + "or injoignable " + xyz(o));
                }
            }
            // personne ne sort du pavé du jeu
            List<String> dehors = new ArrayList<>();
            for (long k : vu) {
                int[] p = Parcours.pos(k);
                if (!d.dansLeJeu(p[0] + 0.5, p[1], p[2] + 0.5)) {
                    dehors.add(xyz(p));
                }
            }
            if (!dehors.isEmpty()) {
                pb.add(n + "on sort de la carte par " + dehors.stream().limit(8).toList());
            }
            // de partout, on revient au départ
            Set<Long> pieges = pa.pieges(vu, Parcours.cle(s[0], s[1], s[2]));
            if (!pieges.isEmpty()) {
                pb.add(n + pieges.size() + " cases d'où l'on ne revient pas, par exemple "
                        + pieges.stream().limit(10).map(k -> xyz(Parcours.pos(k))).toList());
            }
            // une vraie carte : beaucoup de place pour courir
            if (vu.size() < 2500) {
                pb.add(n + "seulement " + vu.size() + " cases");
            }
        }
        assertTrue(pb.isEmpty(), String.join("\n", pb));
    }

    @Test
    void leDecorEstRicheEtVarie() {
        for (CarteDessinee d : TOUTES) {
            Map<String, Integer> compte = d.maquette().compte();
            assertTrue(compte.size() >= 80, d.carte().nom() + " : " + compte.size() + " sortes de blocs");
            assertTrue(d.maquette().blocs() > 40_000, d.carte().nom() + " : " + d.maquette().blocs() + " blocs");
            // de la lumière partout (lanternes, bougies, lampes…)
            int lumieres = 0;
            for (Map.Entry<String, Integer> e : compte.entrySet()) {
                String n = e.getKey();
                if (n.contains("lantern") || n.contains("candle") || n.contains("torch") || n.contains("lamp")
                        || n.contains("froglight") || n.contains("bulb") || n.contains("end_rod")
                        || n.contains("glowstone") || n.contains("campfire")) {
                    lumieres += e.getValue();
                }
            }
            assertTrue(lumieres >= 60, d.carte().nom() + " : " + lumieres + " lumières");
        }
    }

    @Test
    void chaqueCarteASonCaractere() {
        Map<CarteMeurtre, Map<String, Integer>> c = new HashMap<>();
        for (CarteDessinee d : TOUTES) {
            c.put(d.carte(), d.maquette().compte());
        }
        assertTrue(c.get(CarteMeurtre.MANOIR).getOrDefault("minecraft:bookshelf", 0) > 60, "la bibliothèque");
        assertTrue(c.get(CarteMeurtre.MANOIR).getOrDefault("minecraft:deepslate_tile_stairs", 0) > 500, "le toit");
        assertEquals(3, TOUTES.stream().map(CarteDessinee::carte).distinct().count());
    }

    @Test
    void lesCartesSeDessinentVite() {
        for (CarteMeurtre c : CarteMeurtre.values()) {
            long t = System.nanoTime();
            c.dessiner(123);
            long ms = (System.nanoTime() - t) / 1_000_000;
            assertTrue(ms < 3000, c.nom() + " : " + ms + " ms");
        }
    }
}
