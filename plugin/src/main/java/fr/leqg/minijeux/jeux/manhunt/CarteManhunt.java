package fr.leqg.minijeux.jeux.manhunt;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Les cartes du Manhunt : chaque partie a son monde entier, neuf (monde normal, Nether et End, générés comme en survie
 * avec une graine tirée au sort) ; la carte choisit le paysage du départ (le biome où le code cherche une place) et le
 * style du Camp du QG qu'il y construit : planches, rondins, pierre, lumières et décor. Rien n'est copié d'ailleurs :
 * le monde vient de la graine, le camp du code.
 */
public enum CarteManhunt {

    PLAINES("plaines", "Les Plaines du QG", "Départ dans les plaines fleuries : on voit loin, mais on est vu de loin.",
            Material.SUNFLOWER,
            Set.of("plains", "sunflower_plains", "meadow"),
            new Style(Material.OAK_PLANKS, Material.STRIPPED_OAK_LOG, Material.OAK_LOG, Material.OAK_FENCE,
                    Material.OAK_STAIRS, Material.OAK_SLAB, Material.COBBLESTONE, Material.LANTERN, Material.HAY_BLOCK,
                    Material.POTTED_POPPY, Material.WHITE_WOOL)),
    FORET("foret", "La Forêt du QG", "Départ sous les grands arbres : du bois partout, des cachettes aussi.",
            Material.OAK_SAPLING,
            Set.of("forest", "flower_forest", "birch_forest", "old_growth_birch_forest", "dark_forest", "taiga",
                    "old_growth_pine_taiga", "old_growth_spruce_taiga", "cherry_grove"),
            new Style(Material.SPRUCE_PLANKS, Material.STRIPPED_SPRUCE_LOG, Material.SPRUCE_LOG,
                    Material.SPRUCE_FENCE, Material.SPRUCE_STAIRS, Material.SPRUCE_SLAB, Material.MOSSY_COBBLESTONE,
                    Material.LANTERN, Material.BARREL, Material.POTTED_FERN, Material.GREEN_WOOL)),
    MONTAGNES("montagnes", "Les Montagnes du QG", "Départ en altitude : la vue est belle, la descente aussi.",
            Material.STONE,
            Set.of("windswept_hills", "windswept_forest", "windswept_gravelly_hills", "grove", "snowy_slopes",
                    "stony_peaks", "jagged_peaks", "frozen_peaks"),
            new Style(Material.STONE_BRICKS, Material.STRIPPED_SPRUCE_LOG, Material.SPRUCE_LOG, Material.SPRUCE_FENCE,
                    Material.STONE_BRICK_STAIRS, Material.STONE_BRICK_SLAB, Material.COBBLESTONE, Material.LANTERN,
                    Material.BARREL, Material.POTTED_SPRUCE_SAPLING, Material.GRAY_WOOL)),
    NORD("nord", "Le Grand Nord", "Départ dans la neige : il fait froid, et les traces se voient.",
            Material.SNOWBALL,
            Set.of("snowy_plains", "ice_spikes", "snowy_taiga", "snowy_beach"),
            new Style(Material.SPRUCE_PLANKS, Material.STRIPPED_SPRUCE_LOG, Material.SPRUCE_LOG, Material.SPRUCE_FENCE,
                    Material.SPRUCE_STAIRS, Material.SPRUCE_SLAB, Material.PACKED_ICE, Material.SOUL_LANTERN,
                    Material.SNOW_BLOCK, Material.POTTED_SPRUCE_SAPLING, Material.LIGHT_BLUE_WOOL)),
    DESERT("desert", "Les Terres brûlées", "Départ au soleil, dans le désert ou les falaises rouges.",
            Material.DEAD_BUSH,
            Set.of("desert", "badlands", "eroded_badlands", "wooded_badlands"),
            new Style(Material.SMOOTH_SANDSTONE, Material.STRIPPED_ACACIA_LOG, Material.ACACIA_LOG,
                    Material.ACACIA_FENCE, Material.SANDSTONE_STAIRS, Material.SANDSTONE_SLAB, Material.TERRACOTTA,
                    Material.LANTERN, Material.ORANGE_TERRACOTTA, Material.POTTED_DEAD_BUSH, Material.ORANGE_WOOL));

    /**
     * Les matériaux du Camp du QG pour une carte.
     *
     * @param sol        le plancher
     * @param bordure    le bord du plancher (rondins écorcés)
     * @param pilier     les poteaux
     * @param barriere   les garde-corps
     * @param marche     les marches de la descente
     * @param dalle      les dalles (bancs, toit de la cage)
     * @param fondation  sous le plancher, jusqu'au sol
     * @param lumiere    les lanternes
     * @param deco       un bloc de décor (bottes de foin, tonneaux…)
     * @param pot        un pot de fleur
     * @param tissu      la laine des fanions
     */
    public record Style(Material sol, Material bordure, Material pilier, Material barriere, Material marche,
                       Material dalle, Material fondation, Material lumiere, Material deco, Material pot,
                       Material tissu) {
    }

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;
    private final Set<String> biomes;
    private final Style style;

    CarteManhunt(String id, String nom, String description, Material icone, Set<String> biomes, Style style) {
        this.id = id;
        this.nom = nom;
        this.description = description;
        this.icone = icone;
        this.biomes = biomes;
        this.style = style;
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public String description() {
        return description;
    }

    public Material icone() {
        return icone;
    }

    /** Les biomes du départ (clés sans « minecraft: »). */
    public Set<String> biomes() {
        return biomes;
    }

    public Style style() {
        return style;
    }

    /** Ce biome (« minecraft:plains » ou « plains ») est-il un départ de cette carte ? */
    public boolean accepte(String biome) {
        return biomes.contains(sansEspace(biome));
    }

    /**
     * Un biome de secours, presque le bon paysage (la savane pour les Terres brûlées), pris seulement si le bon n'est
     * pas trouvé.
     */
    public boolean secours(String biome) {
        String b = sansEspace(biome);
        return this == DESERT && (b.equals("savanna") || b.equals("savanna_plateau"));
    }

    /** Un biome où l'on ne part jamais (l'eau, les grottes, le vide…). */
    public static boolean interdit(String biome) {
        String b = sansEspace(biome);
        return b.contains("ocean") || b.equals("river") || b.equals("frozen_river") || b.equals("beach")
                || b.equals("stony_shore") || b.equals("mushroom_fields") || b.contains("caves") || b.equals("deep_dark")
                || b.contains("swamp") || b.equals("the_void");
    }

    static String sansEspace(String biome) {
        String b = biome.toLowerCase(Locale.ROOT);
        int i = b.indexOf(':');
        return i < 0 ? b : b.substring(i + 1);
    }

    /** La carte de ce nom (« plaines », « Plaines »…), ou null. */
    public static @Nullable CarteManhunt lire(@Nullable String id) {
        if (id == null) {
            return null;
        }
        String s = java.text.Normalizer.normalize(id.strip().toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace(' ', '-').replace('\'', '-');
        for (String article : new String[]{"les-", "la-", "le-", "l-"}) {
            if (s.startsWith(article)) {
                s = s.substring(article.length());
            }
        }
        for (CarteManhunt c : values()) {
            if (c.id.equals(s)) {
                return c;
            }
        }
        return switch (s) {
            case "plaine" -> PLAINES;
            case "foret-du-qg", "forets", "bois" -> FORET;
            case "plaines-du-qg" -> PLAINES;
            case "montagnes-du-qg" -> MONTAGNES;
            case "montagne" -> MONTAGNES;
            case "grand-nord", "neige" -> NORD;
            case "terres-brulees", "brule", "desert-du-qg" -> DESERT;
            default -> null;
        };
    }

    /** La carte qui a le plus de voix (égalité : tirée au sort avec la graine), ou null sans aucune voix. */
    public static @Nullable CarteManhunt depouiller(Map<?, CarteManhunt> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteManhunt c : votes.values()) {
            if (c != null) {
                voix[c.ordinal()]++;
            }
        }
        int max = 0;
        for (int v : voix) {
            max = Math.max(max, v);
        }
        if (max == 0) {
            return null;
        }
        List<CarteManhunt> premieres = new ArrayList<>();
        for (CarteManhunt c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(premieres.size()));
    }

    /** La carte de la partie : celle imposée, sinon celle du vote, sinon tirée au sort avec la graine. */
    public static CarteManhunt choisir(@Nullable CarteManhunt reglage, @Nullable CarteManhunt voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        CarteManhunt[] v = values();
        return v[new SplittableRandom(graine ^ 0x9E3779B97F4A7C15L).nextInt(v.length)];
    }
}
