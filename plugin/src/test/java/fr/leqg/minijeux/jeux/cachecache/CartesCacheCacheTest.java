package fr.leqg.minijeux.jeux.cachecache;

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

/**
 * Les cartes du Cache-cache : jouables d'un bout à l'autre, fermées, sans piège, riches, et surtout pleines d'endroits
 * où se fondre dans le décor avec chaque déguisement.
 */
class CartesCacheCacheTest {

    static final List<PlanCache> TOUTES = new ArrayList<>();

    static {
        for (CarteCacheCache c : CarteCacheCache.values()) {
            TOUTES.add(c.dessiner(7));
        }
    }

    private static int[] pieds(PlanArene.Point p) {
        return new int[]{(int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())};
    }

    private static String xyz(int[] p) {
        return p[0] + " " + p[1] + " " + p[2];
    }

    static String autour(Maquette m, int x, int y, int z) {
        return "[sol " + m.id(x, y - 1, z) + ", pieds " + m.id(x, y, z) + ", tête " + m.id(x, y + 1, z) + "]";
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (PlanCache d : TOUTES) {
            for (String etat : d.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, d.carte().nom() + " : bloc inconnu : " + etat);
                // un état avec des propriétés sur un bloc qui n'en a aucune (« blackstone[type=bottom] ») : refusé par
                // le serveur au dessin
                assertFalse(etat.contains("[") && (m.data == org.bukkit.block.data.BlockData.class
                        || !org.bukkit.block.data.BlockData.class.isAssignableFrom(m.data)),
                        d.carte().nom() + " : propriétés sur un bloc qui n'en a pas : " + etat);
            }
            for (Deguisement g : d.deguisements()) {
                Material m = Material.matchMaterial(g.bloc());
                assertNotNull(m, g.etat());
            }
        }
    }

    @Test
    void desDepartsEtDesSorties() {
        for (PlanCache d : TOUTES) {
            assertTrue(d.departs().size() >= 16, d.carte().nom() + " : " + d.departs().size() + " départs");
            Set<String> vus = new HashSet<>();
            for (PlanArene.Point p : d.departs()) {
                assertTrue(vus.add(xyz(pieds(p))), d.carte().nom() + " : départ en double " + xyz(pieds(p)));
            }
            assertTrue(d.sorties().size() >= 2, d.carte().nom());
            assertTrue(d.deguisements().size() >= 10 && d.deguisements().size() <= 18, d.carte().nom() + " : "
                    + d.deguisements().size() + " déguisements");
        }
    }

    @Test
    void toutSeRejointSansSortirNiSeCoincer() {
        List<String> pb = new ArrayList<>();
        for (PlanCache d : TOUTES) {
            String n = d.carte().nom() + " : ";
            Maquette m = d.maquette();
            Parcours pa = new Parcours(m, d.jeu());
            int[] s = pieds(d.departs().getFirst());
            assertTrue(pa.debout(s[0], s[1], s[2]), n + "premier départ inutilisable " + xyz(s) + autour(m, s[0], s[1], s[2]));
            Set<Long> vu = pa.atteint(s[0], s[1], s[2]);
            List<PlanArene.Point> points = new ArrayList<>(d.departs());
            points.addAll(d.sorties());
            for (PlanArene.Point p : points) {
                int[] q = pieds(p);
                if (!pa.debout(q[0], q[1], q[2])) {
                    pb.add(n + "point où l'on ne tient pas " + xyz(q) + autour(m, q[0], q[1], q[2]));
                } else if (!vu.contains(Parcours.cle(q[0], q[1], q[2]))) {
                    pb.add(n + "point injoignable " + xyz(q));
                }
            }
            // la salle d'attente : on y tient, et on n'en sort pas à pied
            int[] sa = pieds(d.salle());
            if (!pa.debout(sa[0], sa[1], sa[2])) {
                pb.add(n + "salle d'attente où l'on ne tient pas " + xyz(sa));
            }
            Set<Long> salle = pa.atteint(sa[0], sa[1], sa[2]);
            if (salle.contains(Parcours.cle(s[0], s[1], s[2])) || salle.size() > 120) {
                pb.add(n + "on sort de la salle d'attente (" + salle.size() + " cases)");
            }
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
            Set<Long> pieges = pa.pieges(vu, Parcours.cle(s[0], s[1], s[2]));
            if (!pieges.isEmpty()) {
                pb.add(n + pieges.size() + " cases d'où l'on ne revient pas, par exemple "
                        + pieges.stream().limit(10).map(k -> xyz(Parcours.pos(k))).toList());
            }
            if (vu.size() < 3000) {
                pb.add(n + "seulement " + vu.size() + " cases");
            }
        }
        assertTrue(pb.isEmpty(), String.join("\n", pb));
    }

    /**
     * Le cœur du jeu : pour chaque déguisement, beaucoup d'objets pareils dans le décor, et beaucoup de places libres
     * (atteignables, sur un vrai sol) juste à côté d'un objet pareil, où un cacheur se fond dans le décor.
     */
    @Test
    void chaqueDeguisementADesCachettes() {
        List<String> pb = new ArrayList<>();
        for (PlanCache d : TOUTES) {
            Maquette m = d.maquette();
            Parcours pa = new Parcours(m, d.jeu());
            int[] s = pieds(d.departs().getFirst());
            Set<Long> vu = pa.atteint(s[0], s[1], s[2]);
            Map<String, Integer> exemplaires = new HashMap<>();
            m.pourChaque((x, y, z, etat) -> exemplaires.merge(etat, 1, Integer::sum));
            for (Deguisement g : d.deguisements()) {
                int n = exemplaires.getOrDefault(g.etat(), 0);
                if (n < 12) {
                    pb.add(d.carte().nom() + " : " + g.nom() + " (" + g.etat() + ") seulement " + n + " fois");
                }
                int cachettes = 0;
                for (long k : vu) {
                    int[] p = Parcours.pos(k);
                    if (pa.genre(p[0], p[1] - 1, p[2]) != Parcours.PLEIN || !m.vide(p[0], p[1], p[2])) {
                        continue;
                    }
                    for (int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        if (g.etat().equals(m.etat(p[0] + v[0], p[1], p[2] + v[1]))) {
                            cachettes++;
                            break;
                        }
                    }
                }
                if (cachettes < 8) {
                    pb.add(d.carte().nom() + " : " + g.nom() + " seulement " + cachettes + " cachettes");
                }
            }
        }
        assertTrue(pb.isEmpty(), String.join("\n", pb));
    }

    @Test
    void leDecorEstRicheEtVarie() {
        for (PlanCache d : TOUTES) {
            Map<String, Integer> compte = d.maquette().compte();
            assertTrue(compte.size() >= 70, d.carte().nom() + " : " + compte.size() + " sortes de blocs");
            assertTrue(d.maquette().blocs() > 40_000, d.carte().nom() + " : " + d.maquette().blocs() + " blocs");
            int lumieres = 0;
            for (Map.Entry<String, Integer> e : compte.entrySet()) {
                String n = e.getKey();
                if (n.contains("lantern") || n.contains("candle") || n.contains("torch") || n.contains("lamp")
                        || n.contains("froglight") || n.contains("glowstone") || n.contains("campfire")
                        || n.contains("jack_o") || n.contains("sea_lantern") || n.contains("shroomlight")) {
                    lumieres += e.getValue();
                }
            }
            assertTrue(lumieres >= 40, d.carte().nom() + " : " + lumieres + " lumières");
        }
    }

    @Test
    void chaqueCarteASonCaractere() {
        assertEquals(3, TOUTES.stream().map(PlanCache::carte).distinct().count());
        Set<String> a = new HashSet<>();
        for (PlanCache d : TOUTES) {
            List<String> ids = d.deguisements().stream().map(Deguisement::id).toList();
            assertFalse(a.containsAll(ids), d.carte().nom() + " : mêmes déguisements qu'une autre carte");
            a.addAll(ids);
            assertEquals(ids.size(), new HashSet<>(ids).size(), "déguisements en double");
        }
    }

    @Test
    void lesCartesSeDessinentVite() {
        for (CarteCacheCache c : CarteCacheCache.values()) {
            long t = System.nanoTime();
            c.dessiner(123);
            long ms = (System.nanoTime() - t) / 1_000_000;
            assertTrue(ms < 3000, c.nom() + " : " + ms + " ms");
        }
    }
}
