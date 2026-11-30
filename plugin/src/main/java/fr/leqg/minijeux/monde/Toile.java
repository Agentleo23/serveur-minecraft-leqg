package fr.leqg.minijeux.monde;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Une carte détaillée dessinée par le code (logique pure, testée) : chaque bloc avec son état complet
 * (« dark_oak_stairs[facing=north,half=top] »), rangé par chunk pour que le générateur ({@link Generateur}) remplisse un
 * chunk d'un coup. Sert aux cartes qui ont de l'architecture (escaliers orientés, lanternes suspendues, lits…), là où
 * un {@link Dessin} ne donne qu'une matière par bloc.
 */
public final class Toile implements Dessin {

    /** Ce que fait le générateur pour chaque bloc d'un chunk. */
    @FunctionalInterface
    public interface Visiteur {
        void bloc(int x, int y, int z, String etat);
    }

    private final int yBas;
    private final int hauteur;
    /** Chunk (x, z) → index dans la palette de chaque bloc (0 = rien), [((y - yBas) * 16 + dz) * 16 + dx]. */
    private final Map<Long, short[]> chunks = new HashMap<>();
    private final List<String> palette = new ArrayList<>(List.of(""));
    private final Map<String, Short> index = new HashMap<>();
    private final Map<String, Material> matieres = new HashMap<>();
    private int minX = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int minY = Integer.MAX_VALUE;
    private int maxY = Integer.MIN_VALUE;
    private int minZ = Integer.MAX_VALUE;
    private int maxZ = Integer.MIN_VALUE;
    private int nombre;

    /**
     * @param yBas    plus basse hauteur dessinable
     * @param hauteur nombre de hauteurs dessinables au-dessus de {@code yBas}
     */
    public Toile(int yBas, int hauteur) {
        if (hauteur < 1 || hauteur > 384) {
            throw new IllegalArgumentException("hauteur " + hauteur);
        }
        this.yBas = yBas;
        this.hauteur = hauteur;
    }

    /** « minecraft:oak_stairs[…] » → « oak_stairs[…] ». */
    static String normaliser(String etat) {
        String s = etat.strip().toLowerCase(Locale.ROOT);
        return s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
    }

    /** L'identifiant du bloc d'un état (« oak_stairs »). */
    public static String id(String etat) {
        int i = etat.indexOf('[');
        return i < 0 ? etat : etat.substring(0, i);
    }

    /** Les propriétés d'un état (« facing » → « north »). */
    public static Map<String, String> proprietes(String etat) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        int i = etat.indexOf('[');
        if (i < 0 || !etat.endsWith("]")) {
            return out;
        }
        for (String kv : etat.substring(i + 1, etat.length() - 1).split(",")) {
            int eq = kv.indexOf('=');
            if (eq > 0) {
                out.put(kv.substring(0, eq).strip(), kv.substring(eq + 1).strip());
            }
        }
        return out;
    }

    /** Un état à partir d'un identifiant et de propriétés. */
    public static String etat(String id, Map<String, String> props) {
        if (props.isEmpty()) {
            return id;
        }
        StringBuilder sb = new StringBuilder(id).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : props.entrySet()) {
            sb.append(first ? "" : ",").append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        return sb.append(']').toString();
    }

    private static long cle(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    /** Pose un bloc (null ou « air » : l'efface). Hors des hauteurs dessinables : ignoré. */
    public void poser(int x, int y, int z, @Nullable String etat) {
        if (y < yBas || y >= yBas + hauteur) {
            return;
        }
        String s = etat == null ? "" : normaliser(etat);
        if (s.equals("air")) {
            s = "";
        }
        short idx;
        if (s.isEmpty()) {
            idx = 0;
        } else {
            Short known = index.get(s);
            if (known == null) {
                if (palette.size() >= Short.MAX_VALUE) {
                    throw new IllegalStateException("trop d'états différents");
                }
                known = (short) palette.size();
                palette.add(s);
                index.put(s, known);
            }
            idx = known;
        }
        long k = cle(x >> 4, z >> 4);
        short[] c = chunks.get(k);
        if (c == null) {
            if (idx == 0) {
                return;
            }
            c = new short[16 * 16 * hauteur];
            chunks.put(k, c);
        }
        int i = ((y - yBas) * 16 + (z & 15)) * 16 + (x & 15);
        if (c[i] == 0 && idx != 0) {
            nombre++;
        } else if (c[i] != 0 && idx == 0) {
            nombre--;
        }
        c[i] = idx;
        if (idx != 0) {
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
    }

    /** Pose un bloc seulement là où il n'y a rien. */
    public void poserSiVide(int x, int y, int z, String etat) {
        if (vide(x, y, z)) {
            poser(x, y, z, etat);
        }
    }

    /** Remplit une boîte (bornes incluses, dans n'importe quel ordre). */
    public void remplir(int x1, int y1, int z1, int x2, int y2, int z2, @Nullable String etat) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    poser(x, y, z, etat);
                }
            }
        }
    }

    /** L'état du bloc à cette position, ou null s'il n'y a rien. */
    @Override
    public @Nullable String etat(int x, int y, int z) {
        if (y < yBas || y >= yBas + hauteur) {
            return null;
        }
        short[] c = chunks.get(cle(x >> 4, z >> 4));
        if (c == null) {
            return null;
        }
        short idx = c[((y - yBas) * 16 + (z & 15)) * 16 + (x & 15)];
        return idx == 0 ? null : palette.get(idx);
    }

    public boolean vide(int x, int y, int z) {
        return etat(x, y, z) == null;
    }

    @Override
    public @Nullable Material bloc(int x, int y, int z) {
        String s = etat(x, y, z);
        if (s == null) {
            return null;
        }
        return matieres.computeIfAbsent(s, e -> {
            Material m = Material.matchMaterial(id(e));
            return m == null ? Material.STONE : m;
        });
    }

    /** Parcourt les blocs d'un chunk (pour le générateur). */
    public void parcourirChunk(int cx, int cz, Visiteur v) {
        short[] c = chunks.get(cle(cx, cz));
        if (c == null) {
            return;
        }
        for (int i = 0; i < c.length; i++) {
            if (c[i] != 0) {
                int dx = i & 15;
                int dz = (i >> 4) & 15;
                int y = (i >> 8) + yBas;
                v.bloc((cx << 4) + dx, y, (cz << 4) + dz, palette.get(c[i]));
            }
        }
    }

    /** Parcourt tous les blocs dessinés. */
    public void parcourir(Visiteur v) {
        for (Long k : List.copyOf(chunks.keySet())) {
            parcourirChunk((int) (k >> 32), (int) (long) k, v);
        }
    }

    /** Les états différents de la carte. */
    public Collection<String> etats() {
        return List.copyOf(palette.subList(1, palette.size()));
    }

    /** Nombre de blocs dessinés. */
    public int nombre() {
        return nombre;
    }

    public int chunksOccupes() {
        return chunks.size();
    }

    // ════════════════════════════════════════════════════════════
    //  Clôtures, vitres et barreaux : leurs liaisons
    // ════════════════════════════════════════════════════════════

    /** Des blocs pleins dont le nom contient un morceau de nom de bloc fin (« sea_lantern », « bookshelf »…). */
    private static final Set<String> PLEINS_MALGRE_LE_NOM = Set.of("sea_lantern", "bookshelf", "chiseled_bookshelf",
            "crafting_table", "smithing_table", "fletching_table", "cartography_table", "redstone_lamp", "grass_block",
            "snow_block", "moss_block", "dripstone_block", "budding_amethyst", "amethyst_block", "mushroom_stem",
            "brown_mushroom_block", "red_mushroom_block", "bedrock", "beacon", "nether_wart_block", "warped_wart_block",
            "dried_kelp_block", "bamboo_block", "stripped_bamboo_block", "bamboo_planks", "bamboo_mosaic");

    /** Des blocs fins qu'un morceau de nom ne trouverait pas. */
    private static final Set<String> FINS_EXACTS = Set.of("light", "snow", "air", "water", "lava", "bamboo", "cactus");

    /**
     * Des morceaux de noms de blocs fins, ajourés ou plus petits qu'un cube, et des blocs auxquels Minecraft ne relie
     * jamais une clôture (feuilles, citrouilles, pastèques, boîtes de Shulker, barrière).
     */
    private static final List<String> FINS = List.of("slab", "stairs", "fence", "pane", "bars", "lantern", "chain",
            "carpet", "torch", "_rod", "candle", "banner", "_bed", "button", "pressure_plate", "sign", "door", "_wall",
            "leaves", "grass", "fern", "flower", "petals", "tulip", "orchid", "allium", "bluet", "daisy", "poppy",
            "dandelion", "cornflower", "lily_", "rose", "lilac", "peony", "eyeblossom", "pitcher", "azalea", "bush",
            "vine", "roots", "lichen", "cluster", "_bud", "sapling", "barrier", "campfire", "potted_", "anvil", "lectern",
            "chest", "enchanting_table", "brewing_stand", "bell", "head", "skull", "ladder", "scaffolding", "dripleaf",
            "dripstone", "spore_blossom", "hanging_moss", "litter", "shelf", "frame", "portal", "rail", "cobweb",
            "cauldron", "hopper", "dirt_path", "farmland", "seagrass", "kelp", "coral", "pickle", "grindstone",
            "stonecutter", "conduit", "daylight", "comparator", "repeater", "redstone_wire", "tripwire", "lever", "cake",
            "egg", "decorated_pot", "pumpkin", "melon", "shulker", "mushroom", "fungus", "sprouts", "wart", "sugar_cane",
            "berry", "cocoa", "structure_void");

    /**
     * Un bloc plein auquel une clôture ou une vitre se lie (approché par le nom, comme Minecraft quand on pose une
     * clôture : jamais aux herbes, aux fleurs, aux feuilles, aux lanternes ou aux autres blocs fins).
     */
    static boolean plein(@Nullable String etat) {
        if (etat == null) {
            return false;
        }
        String id = id(etat);
        if (PLEINS_MALGRE_LE_NOM.contains(id) || id.endsWith("_froglight") || id.endsWith("_coral_block")) {
            return true;
        }
        if (FINS_EXACTS.contains(id)) {
            return false;
        }
        for (String n : FINS) {
            if (id.contains(n)) {
                return false;
            }
        }
        return true;
    }

    private static int famille(@Nullable String etat) {
        if (etat == null) {
            return 0;
        }
        String id = id(etat);
        if (id.endsWith("_fence") || id.endsWith("_fence_gate")) {
            return id.startsWith("nether_brick") ? 3 : 1;
        }
        if (id.endsWith("glass_pane") || id.endsWith("_bars") || id.endsWith("stained_glass") || id.equals("glass")
                || id.equals("tinted_glass")) {
            return 2;
        }
        if (id.endsWith("_wall")) {
            return 4; // les murets (« red_wall_banner », « oak_wall_sign »… ne finissent pas par « _wall »)
        }
        return 0;
    }

    /**
     * Donne aux clôtures, vitres, barreaux et murets leurs liaisons avec leurs voisins, comme Minecraft quand un joueur
     * les pose (une clôture aux clôtures, aux portillons et aux blocs pleins ; une vitre aux vitres, aux murets et aux
     * blocs pleins ; un muret aux murets, aux vitres, aux portillons et aux blocs pleins, avec un poteau aux bouts, aux
     * coins et sous un bloc), sauf s'ils en ont déjà. À appeler une fois la carte finie.
     */
    public void relier() {
        List<int[]> todo = new ArrayList<>();
        parcourir((x, y, z, s) -> {
            String id = id(s);
            boolean f = id.endsWith("_fence") || id.endsWith("glass_pane") || id.endsWith("_bars") || id.endsWith("_wall");
            if (f && !proprietes(s).containsKey("north")) {
                todo.add(new int[]{x, y, z});
            }
        });
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        String[] noms = {"north", "east", "south", "west"};
        for (int[] p : todo) {
            String s = etat(p[0], p[1], p[2]);
            int fam = famille(s);
            Map<String, String> props = proprietes(s);
            boolean[] lie = new boolean[4];
            for (int d = 0; d < 4; d++) {
                String n = etat(p[0] + dirs[d][0], p[1], p[2] + dirs[d][1]);
                int fn = famille(n);
                boolean portillon = n != null && id(n).endsWith("_fence_gate");
                lie[d] = n != null && switch (fam) {
                    case 2 -> fn == 2 || fn == 4 || plein(n);
                    case 4 -> fn == 4 || fn == 2 || portillon || plein(n);
                    default -> fn == fam || plein(n);
                };
            }
            if (fam == 4) {
                String dessus = etat(p[0], p[1] + 1, p[2]);
                boolean sousUnBloc = dessus != null && !id(dessus).endsWith("_carpet");
                int liens = (lie[0] ? 1 : 0) + (lie[1] ? 1 : 0) + (lie[2] ? 1 : 0) + (lie[3] ? 1 : 0);
                boolean droit = liens == 2 && ((lie[0] && lie[2]) || (lie[1] && lie[3]));
                for (int d = 0; d < 4; d++) {
                    props.put(noms[d], !lie[d] ? "none" : sousUnBloc && plein(dessus) ? "tall" : "low");
                }
                props.put("up", Boolean.toString(!droit || sousUnBloc));
            } else {
                for (int d = 0; d < 4; d++) {
                    props.put(noms[d], Boolean.toString(lie[d]));
                }
            }
            poser(p[0], p[1], p[2], etat(id(s), props));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Dessin (la boîte de tout ce qui a été dessiné ; elle ne rétrécit pas quand on efface)
    // ════════════════════════════════════════════════════════════

    @Override
    public int minX() {
        return nombre == 0 ? 0 : minX;
    }

    @Override
    public int maxX() {
        return nombre == 0 ? 0 : maxX;
    }

    @Override
    public int minY() {
        return nombre == 0 ? yBas : minY;
    }

    @Override
    public int maxY() {
        return nombre == 0 ? yBas : maxY;
    }

    @Override
    public int minZ() {
        return nombre == 0 ? 0 : minZ;
    }

    @Override
    public int maxZ() {
        return nombre == 0 ? 0 : maxZ;
    }
}
