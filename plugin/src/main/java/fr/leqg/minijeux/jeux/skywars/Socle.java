package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;

/**
 * Une île flottante du Sky Wars (logique pure) : un dessus avec un peu de relief (un plateau plat au milieu, pour la
 * cage et les coffres, et de petites collines vers le bord), et un dessous en roche pendante qui s'enfonce en pointe
 * irrégulière, avec ce qui pend dessous (lianes, stalactites, glaçons…). Les matières viennent du {@link Theme} de la
 * carte : prairie, volcan ou glace.
 */
final class Socle {

    /** Les matières et les détails d'une carte. */
    interface Theme {
        /** Le bloc du dessus (d : blocs à l'intérieur du bord). */
        String dessus(Bruit b, int x, int y, int z, double d);

        /** Juste sous le dessus (k : profondeur, 1 ou 2). */
        String sousDessus(Bruit b, int x, int y, int z, int k);

        /** Plus bas : la roche (k : profondeur, prof : profondeur de la colonne, d : à l'intérieur du bord). */
        String roche(Bruit b, int x, int y, int z, int k, int prof, double d);

        /** Ce qui pend sous la pointe d'une colonne (y : le premier bloc vide sous elle). */
        void pendant(Maquette m, Bruit b, int x, int y, int z, double d);
    }

    private Socle() {
    }

    /**
     * Dessine une île ronde au bord irrégulier.
     *
     * @param rayon      rayon du dessus
     * @param bosses     irrégularité du bord (blocs)
     * @param sol        hauteur du plateau
     * @param plat       rayon du plateau plat au milieu
     * @param relief     hauteur des collines au plus (blocs)
     * @param profondeur profondeur maximale de la pointe
     * @param pente      blocs de profondeur gagnés par bloc vers l'intérieur
     */
    static void ile(Maquette m, Bruit b, Theme t, double cx, double cz, double rayon, double bosses, int sol, double plat,
                    double relief, int profondeur, double pente) {
        ile(m, b, t, Ile.ronde(b, cx, cz, rayon, bosses), cx, cz, rayon + bosses + 2, sol, plat, relief, profondeur, pente);
    }

    /** Pareil, avec une forme quelconque (d'étendue {@code portee} autour de cx, cz). */
    static void ile(Maquette m, Bruit b, Theme t, Ile.Forme forme, double cx, double cz, double portee, int sol,
                    double plat, double relief, int profondeur, double pente) {
        int x1 = (int) Math.floor(cx - portee);
        int x2 = (int) Math.ceil(cx + portee);
        int z1 = (int) Math.floor(cz - portee);
        int z2 = (int) Math.ceil(cz + portee);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double d = forme.dedans(x, z);
                if (d < 0) {
                    continue;
                }
                double r = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
                double loin = Math.max(0, Math.min(1, (r - plat) / 3.0));
                double bord = Math.max(0, Math.min(1, (d - 1) / 3.0));
                int haut = sol + (int) Math.round(relief * loin * bord * b.fractal(x + 31, z - 17, 9.0, 2) * 1.6);
                for (int y = sol; y <= haut; y++) {
                    m.poser(x, y, z, y == haut ? t.dessus(b, x, y, z, d) : t.sousDessus(b, x, y, z, 1));
                }
                double n = b.lisse(x, z, 5.0);
                int prof = (int) Math.min(profondeur, 2 + d * pente + n * 4 + b.hasard(x, 7, z) * 1.5);
                for (int k = 1; k <= prof; k++) {
                    int y = sol - k;
                    m.poser(x, y, z, k <= 2 ? t.sousDessus(b, x, y, z, k) : t.roche(b, x, y, z, k, prof, d));
                }
                t.pendant(m, b, x, sol - prof - 1, z, d);
            }
        }
    }

    /** La hauteur du plus haut bloc plein de la colonne (entre yBas et yHaut), ou yBas - 1 s'il n'y en a pas. */
    static int dessus(Maquette m, int x, int z, int yBas, int yHaut) {
        for (int y = yHaut; y >= yBas; y--) {
            String id = m.id(x, y, z);
            if (id != null && plein(id)) {
                return y;
            }
        }
        return yBas - 1;
    }

    /** Un bloc sur lequel on marche (pas une plante, pas de la neige en couche…). */
    static boolean plein(String id) {
        String n = id.startsWith("minecraft:") ? id.substring(10) : id;
        return !(n.contains("grass") && !n.equals("grass_block")) && !n.contains("flower") && !n.contains("petals")
                && !n.contains("fern") && !n.equals("snow") && !n.contains("carpet") && !n.contains("tulip")
                && !n.contains("orchid") && !n.contains("allium") && !n.contains("bluet") && !n.contains("daisy")
                && !n.contains("lily") && !n.contains("bush") && !n.contains("roots") && !n.contains("vine")
                && !n.contains("torch") && !n.contains("lantern") && !n.contains("dripstone") && !n.contains("button")
                && !n.contains("sapling") && !n.contains("cornflower") && !n.contains("poppy") && !n.contains("dandelion");
    }

    /**
     * Une petite plante qui pousse sur le sol (herbe, fleur, fougère, buisson, champignon, racines, couche de neige) :
     * elle se casse d'un coup, sans rien donner, même si personne ne l'a posée.
     */
    static boolean plante(String id) {
        String n = id.startsWith("minecraft:") ? id.substring(10) : id;
        int i = n.indexOf('[');
        if (i >= 0) {
            n = n.substring(0, i);
        }
        return switch (n) {
            case "short_grass", "tall_grass", "fern", "large_fern", "dead_bush", "bush", "firefly_bush",
                 "short_dry_grass", "tall_dry_grass", "brown_mushroom", "red_mushroom", "crimson_fungus", "warped_fungus",
                 "crimson_roots", "warped_roots", "nether_sprouts", "snow", "pink_petals", "wildflowers", "leaf_litter",
                 "sunflower", "lilac", "rose_bush", "peony", "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet",
                 "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower",
                 "lily_of_the_valley", "torchflower", "closed_eyeblossom", "open_eyeblossom", "sweet_berry_bush" -> true;
            default -> false;
        };
    }

    /** Un coffre simple tourné vers {@code face}. */
    static String coffre(String face) {
        return "chest[facing=" + face + ",type=single,waterlogged=false]";
    }

    /** La face (north/east/south/west) qui regarde le plus vers (vx, vz). */
    static String face(double vx, double vz) {
        if (Math.abs(vx) > Math.abs(vz)) {
            return vx > 0 ? "east" : "west";
        }
        return vz > 0 ? "south" : "north";
    }

    /** Un point du cercle de rayon {@code r} à l'angle {@code a} (radians), arrondi au bloc. */
    static int[] cercle(double a, double r) {
        return new int[]{(int) Math.round(Math.cos(a) * r), (int) Math.round(Math.sin(a) * r)};
    }
}
