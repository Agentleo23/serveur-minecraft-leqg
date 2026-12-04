package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * La lumière d'une carte, calculée à peu près comme Minecraft (logique pure, testée) : chaque source éclaire à son
 * niveau, qui baisse d'un cran par case ; les blocs pleins l'arrêtent, les petites choses (lanternes, barrières,
 * vitres, marches, dalles, tapis, lits…) la laissent passer. Prudente : un bloc qu'elle ne connaît pas arrête la
 * lumière. Avec {@code ciel}, la lumière du jour (15 en plein air) s'y ajoute et entre par les portes et les fenêtres.
 *
 * <p>Sert à vérifier qu'aucune cachette n'est dans le noir (un faux bloc dans le noir serait introuvable : injuste pour
 * les chercheurs), et à accrocher des lanternes là où il fait trop sombre ({@link Atelier#eclairerLeNoir}).
 */
final class Eclairage {

    private static final int[][] DIRS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private final Maquette m;
    private final int x0;
    private final int y0;
    private final int z0;
    private final int dx;
    private final int dy;
    private final int dz;
    private final byte[] bloc;
    private final byte[] ciel;
    private final Map<String, Boolean> passe = new HashMap<>();

    /** {@code boite} : {minX, minY, minZ, maxX, maxY, maxZ} où l'on veut connaître la lumière. */
    Eclairage(Maquette m, int[] boite, boolean avecCiel) {
        this.m = m;
        x0 = boite[0] - 15;
        y0 = boite[1] - 2;
        z0 = boite[2] - 15;
        dx = boite[3] + 15 - x0 + 1;
        dy = Math.max(boite[4], m.maxY()) + 1 - y0 + 1;
        dz = boite[5] + 15 - z0 + 1;
        bloc = new byte[dx * dy * dz];
        ciel = new byte[dx * dy * dz];
        ArrayDeque<int[]> file = new ArrayDeque<>();
        for (int x = x0; x < x0 + dx; x++) {
            for (int z = z0; z < z0 + dz; z++) {
                for (int y = y0; y < y0 + dy; y++) {
                    int l = source(m.etat(x, y, z));
                    if (l > 0) {
                        bloc[i(x, y, z)] = (byte) l;
                        file.add(new int[]{x, y, z});
                    }
                }
            }
        }
        repandre(file, bloc);
        if (avecCiel) {
            ArrayDeque<int[]> f = new ArrayDeque<>();
            for (int x = x0; x < x0 + dx; x++) {
                for (int z = z0; z < z0 + dz; z++) {
                    for (int y = y0 + dy - 1; y >= y0; y--) {
                        if (!laissePasser(m.id(x, y, z))) {
                            break;
                        }
                        ciel[i(x, y, z)] = 15;
                        f.add(new int[]{x, y, z});
                    }
                }
            }
            repandre(f, ciel);
        }
    }

    private int i(int x, int y, int z) {
        return ((x - x0) * dy + (y - y0)) * dz + (z - z0);
    }

    private boolean dedans(int x, int y, int z) {
        return x >= x0 && x < x0 + dx && y >= y0 && y < y0 + dy && z >= z0 && z < z0 + dz;
    }

    private void repandre(ArrayDeque<int[]> file, byte[] t) {
        while (!file.isEmpty()) {
            int[] c = file.poll();
            int l = t[i(c[0], c[1], c[2])];
            if (l <= 1) {
                continue;
            }
            for (int[] d : DIRS) {
                int x = c[0] + d[0];
                int y = c[1] + d[1];
                int z = c[2] + d[2];
                if (!dedans(x, y, z) || !laissePasser(m.id(x, y, z))) {
                    continue;
                }
                int k = i(x, y, z);
                if (t[k] < l - 1) {
                    t[k] = (byte) (l - 1);
                    file.add(new int[]{x, y, z});
                }
            }
        }
    }

    /** Une nouvelle source (une lanterne qu'on vient d'accrocher) : la lumière autour monte. */
    void ajouter(int x, int y, int z, int niveau) {
        if (!dedans(x, y, z) || bloc[i(x, y, z)] >= niveau) {
            return;
        }
        bloc[i(x, y, z)] = (byte) niveau;
        ArrayDeque<int[]> f = new ArrayDeque<>();
        f.add(new int[]{x, y, z});
        repandre(f, bloc);
    }

    /** La lumière des blocs (lanternes, torches…) dans cette case. */
    int lampes(int x, int y, int z) {
        return dedans(x, y, z) ? bloc[i(x, y, z)] : 0;
    }

    /** La lumière dans cette case : celle des blocs, ou celle du jour si plus forte (avec le ciel). */
    int niveau(int x, int y, int z) {
        return dedans(x, y, z) ? Math.max(bloc[i(x, y, z)], ciel[i(x, y, z)]) : 0;
    }

    /** Ce qu'un joueur debout ici voit : la lumière à ses pieds ou à sa tête. */
    int vue(int x, int y, int z) {
        return Math.max(niveau(x, y, z), niveau(x, y + 1, z));
    }

    /**
     * Un toit pas trop haut au-dessus de la tête : on est dans une pièce ou sous un auvent. (Sous un grand avant-toit à
     * dix blocs de haut, la nuit tombe comme dehors : ça ne compte pas.)
     */
    boolean couvert(int x, int y, int z) {
        for (int yy = y + 2; yy <= Math.min(m.maxY(), y + 9); yy++) {
            String id = m.id(x, yy, z);
            // (les branches d'un arbre ne font pas un toit : dessous, il fait aussi clair que dehors)
            if (id != null && !id.endsWith("barrier") && !id.endsWith("_log") && !id.endsWith("_wood")
                    && !laissePasser(id)) {
                return true;
            }
        }
        return false;
    }

    /** Une case où l'on se tient : pieds et tête libres (un tapis au sol compte comme libre), un appui dessous. */
    boolean place(int x, int y, int z) {
        String pieds = m.id(x, y, z);
        boolean piedsLibres = pieds == null || pieds.endsWith("_carpet");
        return piedsLibres && m.vide(x, y + 1, z) && !m.vide(x, y - 1, z) && (pieds != null
                || !laissePasser(m.id(x, y - 1, z)) || String.valueOf(m.id(x, y - 1, z)).endsWith("_slab")
                || String.valueOf(m.id(x, y - 1, z)).endsWith("_stairs"));
    }

    private boolean laissePasser(String id) {
        if (id == null) {
            return true;
        }
        return passe.computeIfAbsent(id, Eclairage::petit);
    }

    /** La lumière passe-t-elle à travers ce bloc ? */
    static boolean petit(String id) {
        String n = id.substring(id.indexOf(':') + 1);
        return n.equals("air") || n.endsWith("_carpet") || n.endsWith("torch") || n.endsWith("lantern")
                || n.endsWith("chain") || n.endsWith("_button") || n.equals("lever") || n.endsWith("candle")
                || n.endsWith("rail") || n.endsWith("pressure_plate") || n.equals("vine") || n.equals("ladder")
                || n.endsWith("_sign") || n.equals("light") || n.equals("glow_lichen") || n.endsWith("_fence")
                || n.endsWith("_bars") || n.startsWith("potted_") || n.equals("flower_pot") || n.endsWith("glass")
                || n.endsWith("_pane") || n.endsWith("_stairs") || n.endsWith("_slab") || n.endsWith("_door")
                || n.endsWith("_trapdoor") || n.endsWith("_bed") || n.endsWith("_wall") || n.endsWith("fence_gate")
                || n.endsWith("_banner") || n.equals("cobweb") || n.equals("short_grass") || n.equals("fern")
                || n.equals("dead_bush") || n.equals("barrier") || n.equals("cauldron") || n.equals("anvil")
                || n.endsWith("campfire") || n.equals("end_rod") || n.equals("lectern") || n.equals("chest")
                || n.endsWith("_head") || n.endsWith("_skull") || n.endsWith("_leaves") || n.equals("water")
                || n.endsWith("_tulip") || n.equals("cactus") || n.equals("scaffolding") || n.equals("brewing_stand")
                || n.equals("grindstone") || n.equals("bell") || n.equals("snow") || n.equals("tall_grass")
                || n.equals("iron_chain") || n.equals("pale_hanging_moss") || n.equals("tripwire")
                || n.equals("lightning_rod") || n.equals("hopper") || n.equals("composter")
                || n.equals("stonecutter") || n.equals("enchanting_table") || n.equals("daylight_detector");
    }

    /** Le niveau de lumière qu'un bloc donne (0 : aucun). */
    static int source(String etat) {
        if (etat == null) {
            return 0;
        }
        String n = Maquette.id(etat);
        n = n.substring(n.indexOf(':') + 1);
        boolean eteint = etat.contains("lit=false");
        return switch (n) {
            case "lantern", "jack_o_lantern", "glowstone", "sea_lantern", "shroomlight", "ochre_froglight",
                 "pearlescent_froglight", "verdant_froglight", "beacon", "lava", "fire" -> 15;
            case "torch", "wall_torch", "end_rod" -> 14;
            case "campfire" -> eteint ? 0 : 15;
            case "soul_campfire" -> eteint ? 0 : 10;
            case "furnace", "smoker", "blast_furnace" -> etat.contains("lit=true") ? 13 : 0;
            case "redstone_lamp" -> etat.contains("lit=true") ? 15 : 0;
            case "soul_lantern", "soul_torch", "soul_wall_torch", "crying_obsidian" -> 10;
            case "glow_lichen" -> 7;
            default -> n.endsWith("candle") && etat.contains("lit=true") ? 3 * bougies(etat) : 0;
        };
    }

    private static int bougies(String etat) {
        int k = etat.indexOf("candles=");
        return k < 0 ? 1 : etat.charAt(k + 8) - '0';
    }
}
