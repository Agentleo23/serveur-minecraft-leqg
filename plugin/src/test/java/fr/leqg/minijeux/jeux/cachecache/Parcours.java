package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Un marcheur simplifié pour vérifier une carte (tests) : où peut-on se tenir (pieds dans un bloc libre, tête libre, un
 * appui dessous), et où va-t-on en marchant, en sautant d'un bloc, en tombant (jusqu'à 5 blocs) ou par une échelle.
 * Les marches et les demi-dalles comptent comme des blocs pleins (on y saute) ; les barrières, murets, vitres et
 * barreaux ne se franchissent pas ; les portes s'ouvrent.
 */
final class Parcours {

    private final Maquette m;
    private final int[] jeu;
    private final Map<String, Integer> genres = new HashMap<>();

    static final int LIBRE = 0;
    static final int PLEIN = 1;
    static final int HAUT = 2;     // barrière, muret, vitre : ne se franchit pas, on ne s'y pose pas
    static final int ECHELLE = 3;

    Parcours(Maquette m, int[] jeu) {
        this.m = m;
        this.jeu = jeu;
    }

    int genre(int x, int y, int z) {
        String id = m.id(x, y, z);
        if (id == null) {
            return LIBRE;
        }
        return genres.computeIfAbsent(id, Parcours::classer);
    }

    static int classer(String id) {
        String n = id.substring(id.indexOf(':') + 1);
        if (n.equals("ladder") || n.equals("vine") || n.equals("scaffolding")) {
            return ECHELLE;
        }
        if (n.endsWith("_carpet") || n.endsWith("torch") || n.contains("pressure_plate") || n.endsWith("_button")
                || n.endsWith("_door") || n.equals("water") || n.equals("short_grass") || n.equals("fern")
                || n.equals("tall_grass") || n.endsWith("_tulip") || n.equals("allium") || n.equals("cornflower")
                || n.equals("azure_bluet") || n.equals("blue_orchid") || n.equals("lily_of_the_valley")
                || n.equals("dandelion") || n.equals("poppy") || n.equals("oxeye_daisy") || n.equals("sea_pickle")
                || n.equals("rail") || n.equals("powered_rail") || n.equals("snow") || n.endsWith("_sapling")
                || n.equals("redstone_wire") || n.equals("light") || n.equals("dead_bush") || n.equals("bush")
                || n.equals("pink_petals") || n.equals("leaf_litter") || n.equals("wildflowers")
                || n.equals("lever") || n.equals("tripwire") || n.equals("glow_lichen") || n.equals("sculk_vein")
                || n.equals("moss_carpet") || n.endsWith("_sign") || n.equals("cobweb") || n.equals("sugar_cane")) {
            return LIBRE;
        }
        if (n.endsWith("_fence") || n.endsWith("_wall") || n.endsWith("_pane") || n.equals("iron_bars")
                || n.endsWith("_bars") || n.endsWith("fence_gate") || n.equals("barrier") || n.equals("iron_chain")
                || n.endsWith("_wall_banner") || n.endsWith("_banner")) {
            return n.endsWith("_wall_banner") ? LIBRE : HAUT;
        }
        return PLEIN;
    }

    boolean libre(int x, int y, int z) {
        int g = genre(x, y, z);
        return g == LIBRE || g == ECHELLE;
    }

    /** Peut-on se tenir là (pieds en y) ? */
    boolean debout(int x, int y, int z) {
        if (!libre(x, y, z) || !libre(x, y + 1, z)) {
            return false;
        }
        if (genre(x, y, z) == ECHELLE || genre(x, y + 1, z) == ECHELLE) {
            return true;
        }
        int g = genre(x, y - 1, z);
        return g == PLEIN || g == ECHELLE;
    }

    static long cle(int x, int y, int z) {
        return ((long) (x + 2048) << 40) | ((long) (y + 2048) << 20) | (z + 2048);
    }

    static int[] pos(long k) {
        return new int[]{(int) (k >> 40) - 2048, (int) ((k >> 20) & 0xFFFFF) - 2048, (int) (k & 0xFFFFF) - 2048};
    }

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Les cases où l'on va d'un pas depuis celle-ci (pieds). */
    void voisins(int x, int y, int z, java.util.function.LongConsumer out) {
        boolean echelle = genre(x, y, z) == ECHELLE || genre(x, y + 1, z) == ECHELLE;
        if (echelle && libre(x, y + 2, z) && debout(x, y + 1, z)) {
            out.accept(cle(x, y + 1, z));
        }
        // descendre une échelle (ou s'y laisser glisser depuis le trou au-dessus)
        if ((echelle || genre(x, y - 1, z) == ECHELLE) && debout(x, y - 1, z)) {
            out.accept(cle(x, y - 1, z));
        }
        for (int[] d : DIRS) {
            int nx = x + d[0];
            int nz = z + d[1];
            if (debout(nx, y, nz)) {
                out.accept(cle(nx, y, nz));
                continue;
            }
            // sauter d'un bloc
            if (libre(x, y + 2, z) && genre(nx, y, nz) == PLEIN && debout(nx, y + 1, nz)) {
                out.accept(cle(nx, y + 1, nz));
                continue;
            }
            // tomber
            if (libre(nx, y, nz) && libre(nx, y + 1, nz)) {
                for (int dy = 1; dy <= 6; dy++) {
                    if (!libre(nx, y - dy + 1, nz)) {
                        break;
                    }
                    if (debout(nx, y - dy, nz)) {
                        out.accept(cle(nx, y - dy, nz));
                        break;
                    }
                }
            }
        }
    }

    /** Toutes les cases atteintes depuis ce point (pieds), sans sortir de {@code borne} blocs autour du jeu. */
    Set<Long> atteint(int x, int y, int z) {
        Set<Long> vu = new HashSet<>();
        ArrayDeque<Long> file = new ArrayDeque<>();
        long d = cle(x, y, z);
        vu.add(d);
        file.add(d);
        while (!file.isEmpty()) {
            int[] p = pos(file.poll());
            if (p[0] < jeu[0] - 3 || p[0] > jeu[3] + 3 || p[2] < jeu[2] - 3 || p[2] > jeu[5] + 3 || p[1] < jeu[1] - 8
                    || p[1] > jeu[4] + 3) {
                continue; // sorti : le test le verra
            }
            voisins(p[0], p[1], p[2], k -> {
                if (vu.add(k)) {
                    file.add(k);
                }
            });
        }
        return vu;
    }

    /** Parmi ces cases atteintes, celles d'où l'on ne peut plus revenir au départ (pièges). */
    Set<Long> pieges(Set<Long> atteintes, long depart) {
        // le graphe à l'envers : qui mène à qui
        Map<Long, java.util.List<Long>> envers = new HashMap<>();
        for (long k : atteintes) {
            int[] p = pos(k);
            voisins(p[0], p[1], p[2], n -> envers.computeIfAbsent(n, x -> new java.util.ArrayList<>()).add(k));
        }
        Set<Long> retour = new HashSet<>();
        ArrayDeque<Long> file = new ArrayDeque<>();
        retour.add(depart);
        file.add(depart);
        while (!file.isEmpty()) {
            long k = file.poll();
            for (long a : envers.getOrDefault(k, java.util.List.of())) {
                if (atteintes.contains(a) && retour.add(a)) {
                    file.add(a);
                }
            }
        }
        Set<Long> out = new HashSet<>(atteintes);
        out.removeAll(retour);
        return out;
    }
}
