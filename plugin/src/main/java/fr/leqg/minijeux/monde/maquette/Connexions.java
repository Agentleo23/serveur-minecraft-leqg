package fr.leqg.minijeux.monde.maquette;

import java.util.List;

/**
 * Comment barrières, vitres, barreaux et murets se relient à leurs voisins (logique pure, testée), comme le ferait
 * Minecraft quand un joueur les pose : une barrière en bois se relie aux barrières en bois, aux portillons et aux blocs
 * pleins ; une vitre ou des barreaux aux vitres, barreaux, murets et blocs pleins ; un muret aux murets, portillons,
 * vitres et blocs pleins (avec un poteau aux bouts, aux coins et sous un bloc).
 */
final class Connexions {

    enum Famille { AUCUNE, BARRIERE_BOIS, BARRIERE_NETHER, VITRE, MURET }

    /** Les quatre côtés : nom de la propriété, décalage x, décalage z. */
    private static final List<Object[]> COTES = List.of(
            new Object[]{"north", 0, -1}, new Object[]{"east", 1, 0},
            new Object[]{"south", 0, 1}, new Object[]{"west", -1, 0});

    private Connexions() {
    }

    static Famille famille(String id) {
        String n = id.substring(id.indexOf(':') + 1);
        if (n.endsWith("_fence_gate")) {
            return Famille.AUCUNE;
        }
        if (n.equals("nether_brick_fence")) {
            return Famille.BARRIERE_NETHER;
        }
        if (n.endsWith("_fence")) {
            return Famille.BARRIERE_BOIS;
        }
        if (n.endsWith("glass_pane") || n.equals("iron_bars") || n.endsWith("copper_bars")) {
            return Famille.VITRE;
        }
        if (n.endsWith("_wall") && !n.endsWith("_wall_sign") && !n.endsWith("wall_hanging_sign")
                && !n.endsWith("_wall_banner") && !n.endsWith("_wall_head") && !n.endsWith("_wall_skull")
                && !n.endsWith("wall_torch") && !n.endsWith("_wall_fan")) {
            return Famille.MURET;
        }
        return Famille.AUCUNE;
    }

    /**
     * Un bloc plein et solide sur ses côtés (une barrière ou une vitre s'y accroche). Approché par le nom : tout sauf
     * l'air, les liquides et les blocs fins ou ajourés.
     */
    static boolean plein(String id) {
        String n = id.substring(id.indexOf(':') + 1);
        if (PLEINS_MALGRE_LE_NOM.contains(n) || n.endsWith("_coral_block")) {
            return true;
        }
        if (n.equals("air") || n.equals("water") || n.equals("lava") || n.equals("light") || n.equals("snow")
                || n.endsWith("_bed") || n.equals("lantern") || n.equals("soul_lantern") || n.endsWith("copper_lantern")) {
            return false;
        }
        for (String part : FINS) {
            if (n.contains(part)) {
                return false;
            }
        }
        return true;
    }

    /** Des blocs pleins dont le nom ressemble à celui d'un bloc fin. */
    private static final java.util.Set<String> PLEINS_MALGRE_LE_NOM = java.util.Set.of("sea_lantern", "jack_o_lantern",
            "budding_amethyst", "bedrock", "flowering_azalea_leaves", "redstone_lamp", "chiseled_bookshelf");

    /** Des morceaux de noms de blocs fins, ajourés ou plus petits qu'un cube. */
    private static final List<String> FINS = List.of("stairs", "slab", "fence", "_wall", "pane", "bars", "door", "button",
            "pressure_plate", "carpet", "torch", "chain", "candle", "sign", "banner", "head", "skull", "sapling",
            "petals", "tulip", "orchid", "allium", "bluet", "daisy", "poppy", "dandelion", "cornflower", "lily_",
            "rose", "lilac", "peony", "fern", "short_grass", "tall_grass", "bush", "vine", "lichen", "roots", "_rod",
            "rail", "ladder", "scaffolding", "cobweb", "potted_", "flower_pot", "campfire", "anvil", "bell", "chest",
            "lectern", "cauldron", "hopper", "dirt_path", "farmland", "amethyst_cluster", "_bud", "dripleaf",
            "spore_blossom", "hanging_moss", "leaf_litter", "seagrass", "kelp", "coral", "pickle", "grindstone",
            "stonecutter", "conduit", "enchanting_table", "brewing_stand", "daylight", "comparator", "repeater",
            "redstone_wire", "tripwire", "lever", "end_portal_frame", "shelf", "cake", "turtle_egg", "sniffer_egg",
            "decorated_pot", "pointed_dripstone", "sunflower", "torchflower", "pitcher", "wildflowers", "cactus_flower");

    /** L'état d'un bloc de cette famille, relié à ses voisins de la maquette. */
    static String relier(Maquette m, int x, int y, int z, String id) {
        Famille f = famille(id);
        StringBuilder sb = new StringBuilder(id).append('[');
        boolean first = true;
        int liens = 0;
        boolean[] lie = new boolean[4];
        for (int i = 0; i < 4; i++) {
            Object[] c = COTES.get(i);
            String voisin = m.id(x + (int) c[1], y, z + (int) c[2]);
            lie[i] = voisin != null && seRelie(f, voisin);
            if (lie[i]) {
                liens++;
            }
        }
        if (f == Famille.MURET) {
            String dessus = m.id(x, y + 1, z);
            boolean sousUnBloc = dessus != null && !dessus.endsWith("_carpet");
            boolean droit = liens == 2 && ((lie[0] && lie[2]) || (lie[1] && lie[3]));
            for (int i = 0; i < 4; i++) {
                String haut = lie[i] && sousUnBloc && plein(dessus) ? "tall" : lie[i] ? "low" : "none";
                sb.append(first ? "" : ",").append(COTES.get(i)[0]).append('=').append(haut);
                first = false;
            }
            sb.append(",up=").append(!droit || sousUnBloc);
        } else {
            for (int i = 0; i < 4; i++) {
                sb.append(first ? "" : ",").append(COTES.get(i)[0]).append('=').append(lie[i]);
                first = false;
            }
        }
        if (f != Famille.MURET && f != Famille.AUCUNE) {
            sb.append(",waterlogged=false");
        }
        return sb.append(']').toString();
    }

    private static boolean seRelie(Famille f, String voisin) {
        Famille v = famille(voisin);
        boolean portillon = voisin.endsWith("_fence_gate");
        return switch (f) {
            case BARRIERE_BOIS -> v == Famille.BARRIERE_BOIS || portillon || (v == Famille.AUCUNE && plein(voisin));
            case BARRIERE_NETHER -> v == Famille.BARRIERE_NETHER || portillon || (v == Famille.AUCUNE && plein(voisin));
            case VITRE -> v == Famille.VITRE || v == Famille.MURET || (v == Famille.AUCUNE && plein(voisin));
            case MURET -> v == Famille.MURET || v == Famille.VITRE || portillon || (v == Famille.AUCUNE && plein(voisin));
            case AUCUNE -> false;
        };
    }
}
