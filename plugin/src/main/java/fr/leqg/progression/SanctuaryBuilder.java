package fr.leqg.progression;

import fr.leqg.core.Sanctuary;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.EndPortalFrame;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Choix de l'emplacement et construction du Sanctuaire, ouverture/fermeture du Sceau.
 *
 * <p>Respecte la géométrie de {@link Sanctuary} : plateforme 17×17 (x,z ∈ [-8, 8]) au niveau floorY,
 * Sceau 5×5 au centre, Cœur en (0, +2, -6) sur son socle (0, +1, -6), piliers aux coins (±7, ±7) avec
 * lanterne, spawn (0, +1, +5) et ancres des PNJ dégagées, Hall des héros au sud.</p>
 *
 * <p>Toutes les poses de blocs se font sans physique (pas d'eau qui coule, de sable qui tombe…).
 * Thread principal uniquement ; les chunks concernés sont chargés (générés) de façon synchrone :
 * à n'utiliser qu'au démarrage ou sur commande admin.</p>
 */
final class SanctuaryBuilder {

    /**
     * Emplacement retenu.
     *
     * @param woodPercent part de la couronne (autour de la plateforme) couverte d'arbres
     * @param darkChunks  chunks de forêt noire parmi les 9 de départ
     * @param wooded      false si aucun emplacement assez boisé n'a été trouvé (meilleur choix par défaut)
     * @param millis      durée de la recherche
     */
    record Site(int x, int z, String biome, double score, int evaluated, int woodPercent, int darkChunks,
                boolean wooded, long millis) {
    }

    /** Options de construction. */
    record Options(int blendWidth, int clearHeight, boolean shapeTerrain, boolean fellTrees) {
    }

    private static final int H = Sanctuary.HALF_SIZE;
    private static final int SEAL = Sanctuary.SEAL_HALF;

    /** Blocs « morceaux d'arbre » abattus avec l'arbre. */
    private static final Set<Material> TREE_EXTRAS = EnumSet.of(Material.MUSHROOM_STEM, Material.RED_MUSHROOM_BLOCK,
            Material.BROWN_MUSHROOM_BLOCK, Material.BEE_NEST, Material.COCOA, Material.MANGROVE_ROOTS);

    /** Petites plantes posées au sol (retirées si elles flottent). */
    private static final Set<Material> GROUND_PLANTS = EnumSet.of(Material.SHORT_GRASS, Material.TALL_GRASS,
            Material.FERN, Material.LARGE_FERN, Material.DEAD_BUSH, Material.BUSH, Material.FIREFLY_BUSH,
            Material.SHORT_DRY_GRASS, Material.TALL_DRY_GRASS, Material.LEAF_LITTER, Material.PINK_PETALS,
            Material.WILDFLOWERS, Material.SWEET_BERRY_BUSH, Material.BROWN_MUSHROOM, Material.RED_MUSHROOM,
            Material.MOSS_CARPET, Material.SNOW, Material.SUNFLOWER, Material.LILAC, Material.ROSE_BUSH,
            Material.PEONY, Material.SUGAR_CANE, Material.PUMPKIN, Material.MELON);

    private final Logger log;

    SanctuaryBuilder(Logger log) {
        this.log = log;
    }

    // ════════════════════════════════════════════════════════════
    //  Choix de l'emplacement
    // ════════════════════════════════════════════════════════════

    /** Un emplacement examiné (centre de chunk) et ce qui fait sa note. */
    record Candidate(int x, int z, String biome, int relief, int centerTrees, int wood, int ring, int darkChunks,
                     double score) {
        boolean wooded() {
            return SiteMath.isWooded(wood, ring);
        }

        int woodPercent() {
            return ring == 0 ? 0 : Math.round(100f * wood / ring);
        }

        String describe() {
            return String.format(Locale.ROOT, "(%d, %d) %s : note %.1f = relief %d, %s sur la plateforme, "
                            + "arbres autour %d %% (%d/%d)%s%s", x, z, biome, score, relief,
                    TextUtil.count(centerTrees, "point d'arbre", "points d'arbre"), woodPercent(), wood, ring,
                    darkChunks > 0 ? ", " + TextUtil.count(darkChunks, "chunk de forêt noire", "chunks de forêt noire") : "",
                    wooded() ? "" : " — TROP PEU DE BOIS");
        }
    }

    /** Points d'arbres comptés autour de la plateforme : couronne entre le chantier et le bord des 3×3 chunks. */
    private static final int RING_INNER = 14;
    private static final int RING_STEP = 3;
    /** Voisins (parmi 8) dont le biome calculé doit être boisé pour qu'un candidat soit examiné en priorité. */
    private static final int MIN_WOODED_NEIGHBOURS = 4;
    /** Au-delà, on s'arrête au meilleur emplacement trouvé (premier démarrage : ne pas attendre des minutes). */
    private static final long SEARCH_BUDGET_MS = 40_000;

    /**
     * Cherche l'emplacement du Sanctuaire en spirale autour du spawn du monde : chunk de biome boisé (liste
     * de chapitres.yml) entouré de chunks boisés, surface sans eau, relief faible, et SURTOUT des arbres dans
     * les 8 chunks voisins (hors chantier) : sans bois dans la zone de départ, pas d'établi ni de première
     * offrande. Une clairière au milieu des bois est idéale ; la forêt noire (monstres sous la canopée en plein
     * jour) ne gagne qu'à défaut de mieux.
     *
     * @param debug reçoit le détail de chaque candidat (journal de débogage du module)
     */
    Site findSite(World world, ChaptersConfig.Settings s, java.util.function.Consumer<String> debug) {
        long t0 = System.currentTimeMillis();
        Location spawn = world.getSpawnLocation();
        int scx = spawn.getBlockX() >> 4;
        int scz = spawn.getBlockZ() >> 4;
        int maxRing = Math.max(1, s.searchRadius() / 16);
        java.util.Map<Long, String> biomes = new java.util.HashMap<>();
        List<int[]> secondChoice = new ArrayList<>();
        Candidate best = null;
        int evaluated = 0;
        int water = 0;
        String stop = "spirale entière parcourue";
        for (int[] off : SiteMath.spiral(maxRing)) {
            int ccx = scx + off[0];
            int ccz = scz + off[1];
            String biome = biomeOf(world, ccx, ccz, biomes);
            if (!s.goodBiomes().contains(biome)) {
                continue;
            }
            int woodedAround = 0;
            int dark = isDarkForest(biome) ? 1 : 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if ((dx | dz) == 0) {
                        continue;
                    }
                    String b = biomeOf(world, ccx + dx, ccz + dz, biomes);
                    if (s.goodBiomes().contains(b)) {
                        woodedAround++;
                    }
                    if (isDarkForest(b)) {
                        dark++;
                    }
                }
            }
            if (woodedAround < MIN_WOODED_NEIGHBOURS) {
                if (secondChoice.size() < s.maxCandidates()) {
                    secondChoice.add(new int[]{ccx, ccz, dark});
                }
                continue;
            }
            evaluated++;
            Candidate c = evaluate(world, ccx, ccz, biome, dark);
            if (c == null) {
                water++;
                final int fx = ccx;
                final int fz = ccz;
                debug.accept("candidat chunk " + fx + ", " + fz + " (" + biome + ") : eau en surface, écarté");
            } else {
                debug.accept("candidat " + c.describe());
                if (best == null || c.score() < best.score()) {
                    best = c;
                }
                if (c.wooded() && c.score() <= s.acceptedScore()) {
                    stop = "note acceptée (≤ " + s.acceptedScore() + ")";
                    break;
                }
            }
            long elapsed = System.currentTimeMillis() - t0;
            if (evaluated >= s.maxCandidates() && best != null && best.wooded()) {
                stop = TextUtil.count(s.maxCandidates(), "candidat examiné", "candidats examinés");
                break;
            }
            if (evaluated >= s.maxCandidates() * 4 || (elapsed > SEARCH_BUDGET_MS && best != null)) {
                stop = "limite de recherche atteinte (" + TextUtil.count(evaluated, "candidat", "candidats") + ", " + elapsed + " ms)";
                break;
            }
        }
        if (best == null || !best.wooded()) {
            // biomes boisés isolés (voisins peu boisés) : seulement si rien de mieux
            for (int[] sc : secondChoice) {
                if (System.currentTimeMillis() - t0 > SEARCH_BUDGET_MS * 3 / 2 && best != null) {
                    break;
                }
                evaluated++;
                Candidate c = evaluate(world, sc[0], sc[1], biomeOf(world, sc[0], sc[1], biomes), sc[2]);
                if (c == null) {
                    water++;
                    continue;
                }
                debug.accept("candidat (2e choix) " + c.describe());
                if (best == null || c.score() < best.score()) {
                    best = c;
                }
            }
            stop += ", puis " + TextUtil.count(secondChoice.size(), "candidat", "candidats") + " de second choix";
        }
        long ms = System.currentTimeMillis() - t0;
        if (best != null) {
            log.info("Recherche de l'emplacement : " + TextUtil.count(evaluated, "candidat examiné", "candidats examinés")
                    + " (" + water + " sur l'eau), " + ms + " ms, arrêt : " + stop + ".");
            log.info("Meilleur emplacement : " + best.describe());
            if (!best.wooded()) {
                log.warning("Aucun emplacement boisé trouvé autour du spawn : le Sanctuaire sera bâti au meilleur endroit "
                        + "trouvé, mais il y aura peu d'arbres au départ. Pour une autre carte : nouvelle graine (level-seed).");
            }
            return new Site(best.x(), best.z(), best.biome(), best.score(), evaluated, best.woodPercent(),
                    best.darkChunks(), best.wooded(), ms);
        }
        log.warning("Aucun biome de départ convenable trouvé dans un rayon de " + s.searchRadius()
                + " blocs : le Sanctuaire sera construit au spawn du monde.");
        int x = (scx << 4) + 8;
        int z = (scz << 4) + 8;
        return new Site(x, z, world.getComputedBiome(x, 64, z).key().value(), -1, evaluated, 0, 0, false, ms);
    }

    private static String biomeOf(World world, int ccx, int ccz, java.util.Map<Long, String> cache) {
        return cache.computeIfAbsent(((long) ccx << 32) ^ (ccz & 0xFFFFFFFFL),
                k -> world.getComputedBiome((ccx << 4) + 8, 64, (ccz << 4) + 8).key().value().toLowerCase(Locale.ROOT));
    }

    private static boolean isDarkForest(String biome) {
        return biome.equals("dark_forest") || biome.equals("pale_garden");
    }

    /**
     * Examine un candidat (centre du chunk {@code ccx, ccz}) : null si la surface est liquide. Sur la
     * plateforme : 5×5 points (relief, eau, arbres à abattre) ; autour : une couronne de points dans les
     * 8 chunks voisins (hors chantier) pour compter les arbres qui resteront aux joueurs.
     */
    private @org.jetbrains.annotations.Nullable Candidate evaluate(World world, int ccx, int ccz, String biome, int dark) {
        int x = (ccx << 4) + 8;
        int z = (ccz << 4) + 8;
        int[] offsets = {-7, -3, 0, 3, 7};
        int[] heights = new int[offsets.length * offsets.length];
        int trees = 0;
        int i = 0;
        for (int ox : offsets) {
            for (int oz : offsets) {
                Block top = world.getHighestBlockAt(x + ox, z + oz, HeightMap.WORLD_SURFACE);
                if (isLiquidSurface(top)) {
                    return null;
                }
                if (isWoodTop(top)) {
                    trees++;
                }
                heights[i++] = groundY(world, x + ox, z + oz);
            }
        }
        // couronne : de -23 à +22 autour du centre = les 3×3 chunks, sans le chantier (|d| ≤ 14)
        int wood = 0;
        int ring = 0;
        for (int dx = -23; dx <= 22; dx += RING_STEP) {
            for (int dz = -23; dz <= 22; dz += RING_STEP) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) <= RING_INNER) {
                    continue;
                }
                ring++;
                if (isWoodTop(world.getHighestBlockAt(x + dx, z + dz, HeightMap.WORLD_SURFACE))) {
                    wood++;
                }
            }
        }
        int relief = SiteMath.range(heights);
        return new Candidate(x, z, biome, relief, trees, wood, ring, dark, SiteMath.siteScore(relief, trees, wood, ring, dark));
    }

    /** Surface « arbre » : bûche ou feuilles (sous une couche de neige ou une liane éventuelle). */
    private static boolean isWoodTop(Block top) {
        Material t = top.getType();
        if (t == Material.SNOW || t == Material.VINE) {
            t = top.getRelative(BlockFace.DOWN).getType();
        }
        return Tag.LEAVES.isTagged(t) || Tag.LOGS.isTagged(t);
    }

    /**
     * Bois disponible au départ : bûches (et feuilles) dans les (2r+1)² chunks autour du chunk central.
     * {@code poorestNeighbourLogs} = bûches du chunk voisin le moins boisé (le chunk du Sanctuaire, vidé par la
     * plateforme, n'y compte pas ; -1 sans voisin).
     */
    record Wood(int logs, int leaves, int poorestNeighbourLogs, int chunks) {

        /** Ligne de console et de diagnostic. */
        String describe() {
            return SiteMath.startWoodText(chunks, logs, poorestNeighbourLogs, leaves);
        }
    }

    /** Compte les bûches naturelles des chunks de départ (chunks chargés au besoin ; quelques ms). */
    Wood countStartWood(World world, int centerCx, int centerCz, int radius) {
        int logs = 0;
        int leaves = 0;
        int chunks = 0;
        int[][] perChunk = new int[2 * radius + 1][2 * radius + 1];
        for (int ccx = centerCx - radius; ccx <= centerCx + radius; ccx++) {
            for (int ccz = centerCz - radius; ccz <= centerCz + radius; ccz++) {
                org.bukkit.ChunkSnapshot snap = world.getChunkAt(ccx, ccz).getChunkSnapshot(true, false, false);
                int inChunk = 0;
                for (int bx = 0; bx < 16; bx++) {
                    for (int bz = 0; bz < 16; bz++) {
                        int top = snap.getHighestBlockYAt(bx, bz);
                        int bottom = Math.max(world.getMinHeight(), top - 48);
                        for (int y = top; y >= bottom; y--) {
                            Material m = snap.getBlockType(bx, y, bz);
                            if (Tag.LOGS.isTagged(m)) {
                                inChunk++;
                            } else if (Tag.LEAVES.isTagged(m)) {
                                leaves++;
                            }
                        }
                    }
                }
                logs += inChunk;
                perChunk[ccx - centerCx + radius][ccz - centerCz + radius] = inChunk;
                chunks++;
            }
        }
        return new Wood(logs, leaves, SiteMath.poorestNeighbourLogs(perChunk), chunks);
    }

    private static boolean isLiquidSurface(Block top) {
        Material t = top.getType();
        if (top.isLiquid() || t == Material.ICE || t == Material.PACKED_ICE || t == Material.BLUE_ICE
                || t == Material.LILY_PAD || t == Material.KELP || t == Material.KELP_PLANT
                || t == Material.SEAGRASS || t == Material.TALL_SEAGRASS || t == Material.BUBBLE_COLUMN) {
            return true;
        }
        return top.getBlockData() instanceof Waterlogged w && w.isWaterlogged();
    }

    /** Hauteur du vrai sol (ignore arbres, champignons géants, plantes, eau). */
    static int groundY(World world, int x, int z) {
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        int min = world.getMinHeight();
        while (y > min) {
            if (isGround(world.getBlockAt(x, y, z).getType())) {
                return y;
            }
            y--;
        }
        return y;
    }

    static boolean isGround(Material m) {
        return m.isSolid() && !isTreePart(m) && m != Material.PUMPKIN && m != Material.MELON
                && m != Material.CACTUS && m != Material.BAMBOO;
    }

    static boolean isTreePart(Material m) {
        return Tag.LOGS.isTagged(m) || Tag.LEAVES.isTagged(m) || TREE_EXTRAS.contains(m);
    }

    private static boolean isLogLike(Material m) {
        return Tag.LOGS.isTagged(m) || TREE_EXTRAS.contains(m);
    }

    /** Niveau du sol de la plateforme : médiane du sol naturel sur la surface 17×17. */
    int computeFloorY(World world, int cx, int cz) {
        List<Integer> hs = new ArrayList<>();
        for (int dx = -H; dx <= H; dx += 2) {
            for (int dz = -H; dz <= H; dz += 2) {
                hs.add(groundY(world, cx + dx, cz + dz));
            }
        }
        int[] arr = hs.stream().mapToInt(Integer::intValue).toArray();
        int y = SiteMath.median(arr);
        return Math.max(world.getMinHeight() + 8, Math.min(world.getMaxHeight() - 40, y));
    }

    // ════════════════════════════════════════════════════════════
    //  Construction
    // ════════════════════════════════════════════════════════════

    /** Construit (ou reconstruit) le Sanctuaire centré en (cx, floorY, cz). @return résumé lisible */
    String build(World world, int cx, int floorY, int cz, Options opt, boolean sealOpen) {
        long start = System.nanoTime();
        int blend = opt.shapeTerrain() ? opt.blendWidth() : 0;
        int r = H + blend;
        int reach = r + (opt.fellTrees() ? 16 : 2);
        for (int ccx = (cx - reach) >> 4; ccx <= (cx + reach) >> 4; ccx++) {
            for (int ccz = (cz - reach) >> 4; ccz <= (cz + reach) >> 4; ccz++) {
                world.getChunkAt(ccx, ccz); // charge / génère
            }
        }
        int size = 2 * r + 1;
        int[][] ground = new int[size][size];
        Material[][] top = new Material[size][size];
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int g = groundY(world, cx + dx, cz + dz);
                ground[dx + r][dz + r] = g;
                top[dx + r][dz + r] = surfaceMaterial(world.getBlockAt(cx + dx, g, cz + dz).getType());
            }
        }

        Set<Long> seeds = new HashSet<>();
        List<int[]> reshaped = new ArrayList<>();
        int changed = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double e = SiteMath.distanceOutside(dx, dz, H);
                if (e > blend) {
                    continue;
                }
                int x = cx + dx;
                int z = cz + dz;
                int g = ground[dx + r][dz + r];
                int colTop = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
                if (e == 0) {
                    // plateforme : on dégage au-dessus, on fonde dessous
                    changed += clear(world, x, floorY + 1, Math.max(colTop, floorY + opt.clearHeight()), z, seeds, cx, cz, floorY);
                    boolean rim = Math.max(Math.abs(dx), Math.abs(dz)) == H;
                    for (int y = Math.min(g + 1, floorY); y < floorY; y++) {
                        Block b = world.getBlockAt(x, y, z);
                        track(b, seeds, cx, cz, floorY);
                        b.setType(rim ? foundationRim(x, y, z) : Material.COBBLESTONE, false);
                        changed++;
                    }
                } else {
                    int target = SiteMath.blendedTop(floorY, e, g);
                    if (target == g) {
                        continue; // terrain naturel conservé
                    }
                    changed += clear(world, x, target + 1, Math.max(colTop, target + 1), z, seeds, cx, cz, floorY);
                    Material surface = top[dx + r][dz + r];
                    for (int y = g + 1; y < target; y++) {
                        Block b = world.getBlockAt(x, y, z);
                        track(b, seeds, cx, cz, floorY);
                        b.setType(fillMaterial(surface), false);
                        changed++;
                    }
                    Block t = world.getBlockAt(x, target, z);
                    track(t, seeds, cx, cz, floorY);
                    t.setType(surface, false);
                    // sous un sol rabotté, un peu de terre plutôt que de la roche à nu juste sous l'herbe
                    if (target < g && surface == Material.GRASS_BLOCK) {
                        Block under = world.getBlockAt(x, target - 1, z);
                        if (under.getType() == Material.STONE || under.getType() == Material.DEEPSLATE) {
                            under.setType(Material.DIRT, false);
                        }
                    }
                    reshaped.add(new int[]{x, target, z});
                    changed++;
                }
            }
        }

        int felled = 0;
        if (opt.fellTrees() && !seeds.isEmpty()) {
            felled = fellTrees(world, cx, cz, floorY, seeds, r + 8);
        }
        // Sceau déjà ouvert (reconstruction au chapitre 5) : on garde cadres, yeux et portail tels quels
        boolean keepSeal = sealOpen && isSealOpen(world, cx, floorY, cz);
        placeStructure(world, cx, floorY, cz, keepSeal);
        if (sealOpen) {
            openSeal(world, cx, floorY, cz);
        }
        decorate(world, reshaped);
        int cleaned = cleanupFloating(world, cx, cz, floorY, r + 10);

        long ms = (System.nanoTime() - start) / 1_000_000;
        String summary = TextUtil.count(changed, "bloc remodelé", "blocs remodelés") + ", "
                + TextUtil.count(felled, "bloc d'arbre abattu", "blocs d'arbres abattus") + ", "
                + TextUtil.count(cleaned, "plante ou feuillage flottant retiré", "plantes ou feuillages flottants retirés")
                + ", " + ms + " ms";
        log.info("Sanctuaire construit en " + cx + " " + floorY + " " + cz + " : " + summary);
        return summary;
    }

    /** Matériau de surface à reproduire sur le terrain remodelé. */
    private static Material surfaceMaterial(Material m) {
        return switch (m) {
            case GRASS_BLOCK, PODZOL, COARSE_DIRT, DIRT, ROOTED_DIRT, MYCELIUM, MOSS_BLOCK, SAND, RED_SAND,
                 GRAVEL, SNOW_BLOCK, MUD, STONE, GRANITE, DIORITE, ANDESITE, TERRACOTTA, CLAY -> m;
            default -> Material.GRASS_BLOCK;
        };
    }

    private static Material fillMaterial(Material surface) {
        // sous le sable et le gravier (blocs qui tombent) : un support solide
        return switch (surface) {
            case SAND -> Material.SANDSTONE;
            case RED_SAND -> Material.RED_SANDSTONE;
            case GRAVEL -> Material.STONE;
            case STONE, GRANITE, DIORITE, ANDESITE, TERRACOTTA -> surface;
            default -> Material.DIRT;
        };
    }

    private static Material foundationRim(int x, int y, int z) {
        double n = SiteMath.noise(x, z * 31 + y, 11);
        return n < 0.6 ? Material.STONE_BRICKS : n < 0.85 ? Material.MOSSY_STONE_BRICKS : Material.COBBLESTONE;
    }

    /** Vide une colonne (y0..y1 inclus). Note les morceaux d'arbre retirés. */
    private int clear(World world, int x, int y0, int y1, int z, Set<Long> seeds, int cx, int cz, int floorY) {
        int n = 0;
        int max = Math.min(world.getMaxHeight() - 1, y1);
        for (int y = Math.max(world.getMinHeight(), y0); y <= max; y++) {
            Block b = world.getBlockAt(x, y, z);
            if (b.getType().isAir()) {
                continue;
            }
            track(b, seeds, cx, cz, floorY);
            b.setType(Material.AIR, false);
            n++;
        }
        return n;
    }

    private static void track(Block b, Set<Long> seeds, int cx, int cz, int floorY) {
        if (isTreePart(b.getType())) {
            seeds.add(pack(b.getX() - cx, b.getY() - floorY, b.getZ() - cz));
        }
    }

    // ── Positions relatives compactées (dx, dz ∈ [-512, 511], dy ∈ [-1024, 1023]) ──

    static long pack(int dx, int dy, int dz) {
        return ((long) (dx + 512) << 32) | ((long) (dz + 512) << 16) | (dy + 1024);
    }

    static int unpackX(long p) {
        return (int) (p >>> 32) - 512;
    }

    static int unpackZ(long p) {
        return (int) ((p >>> 16) & 0xFFFF) - 512;
    }

    static int unpackY(long p) {
        return (int) (p & 0xFFFF) - 1024;
    }

    private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /**
     * Abat entièrement les arbres entamés par le chantier (plus de troncs coupés ni de feuillages
     * qui flottent), puis fait « tomber » immédiatement les feuilles qui ne tiennent plus à aucun tronc
     * (même règle que Minecraft : feuille à plus de 6 blocs d'un tronc).
     *
     * @return nombre de blocs retirés
     */
    private int fellTrees(World world, int cx, int cz, int floorY, Set<Long> seeds, int box) {
        int yMin = -8;
        int yMax = Math.min(world.getMaxHeight() - 1 - floorY, 48);
        // a) troncs touchés directement, ou reliés (≤ 6 feuilles) à des feuillages coupés
        ArrayDeque<Long> logs = new ArrayDeque<>();
        Set<Long> visitedLeaves = new HashSet<>();
        for (long s : seeds) {
            ArrayDeque<long[]> q = new ArrayDeque<>();
            q.add(new long[]{s, 0});
            while (!q.isEmpty()) {
                long[] cur = q.poll();
                int x = unpackX(cur[0]);
                int y = unpackY(cur[0]);
                int z = unpackZ(cur[0]);
                for (int[] f : FACES) {
                    int nx = x + f[0];
                    int ny = y + f[1];
                    int nz = z + f[2];
                    if (Math.abs(nx) > box || Math.abs(nz) > box || ny < yMin || ny > yMax) {
                        continue;
                    }
                    long p = pack(nx, ny, nz);
                    Material m = world.getBlockAt(cx + nx, floorY + ny, cz + nz).getType();
                    if (isLogLike(m)) {
                        logs.add(p);
                    } else if (Tag.LEAVES.isTagged(m) && cur[1] < 6 && visitedLeaves.add(p)) {
                        q.add(new long[]{p, cur[1] + 1});
                    }
                }
            }
        }
        // b) on abat les troncs (voisinage 26 : branches en diagonale comprises)
        int removed = 0;
        Set<Long> done = new HashSet<>();
        while (!logs.isEmpty() && removed < 8000) {
            long p = logs.poll();
            if (!done.add(p)) {
                continue;
            }
            int x = unpackX(p);
            int y = unpackY(p);
            int z = unpackZ(p);
            Block b = world.getBlockAt(cx + x, floorY + y, cz + z);
            if (!isLogLike(b.getType())) {
                continue;
            }
            b.setType(Material.AIR, false);
            removed++;
            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        int nx = x + ox;
                        int ny = y + oy;
                        int nz = z + oz;
                        if ((ox | oy | oz) == 0 || Math.abs(nx) > box || Math.abs(nz) > box || ny < yMin || ny > yMax) {
                            continue;
                        }
                        long np = pack(nx, ny, nz);
                        if (!done.contains(np) && isLogLike(world.getBlockAt(cx + nx, floorY + ny, cz + nz).getType())) {
                            logs.add(np);
                        }
                    }
                }
            }
        }
        // c) chute immédiate des feuilles orphelines
        removed += decayOrphanLeaves(world, cx, cz, floorY, box + 2, yMin, yMax);
        return removed;
    }

    /** Retire les feuilles naturelles à plus de 6 blocs (à travers les feuilles) de tout tronc. */
    private int decayOrphanLeaves(World world, int cx, int cz, int floorY, int inner, int yMin, int yMax) {
        int outer = inner + 7;
        int side = 2 * outer + 1;
        int height = yMax - yMin + 1;
        byte[] dist = new byte[side * side * height]; // 0 = inconnu, 1..7 = distance+1
        boolean[] leaf = new boolean[dist.length];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int x = -outer; x <= outer; x++) {
            for (int z = -outer; z <= outer; z++) {
                for (int y = yMin; y <= yMax; y++) {
                    Material m = world.getBlockAt(cx + x, floorY + y, cz + z).getType();
                    int idx = ((x + outer) * side + (z + outer)) * height + (y - yMin);
                    if (Tag.LOGS.isTagged(m)) {
                        dist[idx] = 1;
                        q.add(idx);
                    } else if (Tag.LEAVES.isTagged(m)) {
                        leaf[idx] = true;
                    }
                }
            }
        }
        while (!q.isEmpty()) {
            int idx = q.poll();
            int d = dist[idx];
            if (d >= 7) {
                continue;
            }
            int y = idx % height;
            int rest = idx / height;
            int z = rest % side;
            int x = rest / side;
            for (int[] f : FACES) {
                int nx = x + f[0];
                int ny = y + f[1];
                int nz = z + f[2];
                if (nx < 0 || nx >= side || nz < 0 || nz >= side || ny < 0 || ny >= height) {
                    continue;
                }
                int nIdx = (nx * side + nz) * height + ny;
                if (leaf[nIdx] && dist[nIdx] == 0) {
                    dist[nIdx] = (byte) (d + 1);
                    q.add(nIdx);
                }
            }
        }
        int removed = 0;
        for (int x = -inner; x <= inner; x++) {
            for (int z = -inner; z <= inner; z++) {
                for (int y = yMin; y <= yMax; y++) {
                    int idx = ((x + outer) * side + (z + outer)) * height + (y - yMin);
                    if (!leaf[idx] || dist[idx] != 0) {
                        continue;
                    }
                    Block b = world.getBlockAt(cx + x, floorY + y, cz + z);
                    if (b.getBlockData() instanceof Leaves l && !l.isPersistent()) {
                        b.setType(Material.AIR, false);
                        removed++;
                    }
                }
            }
        }
        return removed;
    }

    /** Retire plantes flottantes, lianes sans support, moitiés de grandes plantes. */
    private int cleanupFloating(World world, int cx, int cz, int floorY, int box) {
        int removed = 0;
        int yMax = Math.min(world.getMaxHeight() - 2 - floorY, 48);
        for (int x = -box; x <= box; x++) {
            for (int z = -box; z <= box; z++) {
                for (int y = -8; y <= yMax; y++) {
                    Block b = world.getBlockAt(cx + x, floorY + y, cz + z);
                    Material m = b.getType();
                    if (m.isAir()) {
                        continue;
                    }
                    boolean remove = false;
                    if (m == Material.VINE) {
                        remove = !supportsVine(b.getRelative(BlockFace.UP)) && !supportsVine(b.getRelative(BlockFace.NORTH))
                                && !supportsVine(b.getRelative(BlockFace.SOUTH)) && !supportsVine(b.getRelative(BlockFace.EAST))
                                && !supportsVine(b.getRelative(BlockFace.WEST));
                    } else if (GROUND_PLANTS.contains(m) || Tag.SMALL_FLOWERS.isTagged(m) || Tag.SAPLINGS.isTagged(m)) {
                        Material below = b.getRelative(BlockFace.DOWN).getType();
                        if (b.getBlockData() instanceof Bisected bi) {
                            remove = bi.getHalf() == Bisected.Half.TOP
                                    ? below != m
                                    : b.getRelative(BlockFace.UP).getType() != m || below.isAir();
                        } else if (m == Material.SUGAR_CANE) {
                            remove = below.isAir();
                        } else {
                            remove = below.isAir() || (!below.isSolid() && below != Material.FARMLAND);
                        }
                    }
                    if (remove) {
                        b.setType(Material.AIR, false);
                        removed++;
                    }
                }
            }
        }
        return removed;
    }

    private static boolean supportsVine(Block b) {
        Material m = b.getType();
        return m == Material.VINE || m.isSolid() || Tag.LEAVES.isTagged(m);
    }

    /** Un peu d'herbe et de fleurs sur le terrain remodelé, pour un aspect naturel. */
    private void decorate(World world, List<int[]> reshaped) {
        Material[] flowers = {Material.DANDELION, Material.POPPY, Material.CORNFLOWER, Material.AZURE_BLUET,
                Material.OXEYE_DAISY};
        for (int[] c : reshaped) {
            Block ground = world.getBlockAt(c[0], c[1], c[2]);
            Block above = ground.getRelative(BlockFace.UP);
            if (ground.getType() != Material.GRASS_BLOCK || !above.getType().isAir()) {
                continue;
            }
            double n = SiteMath.noise(c[0], c[2], 5);
            if (n < 0.05) {
                above.setType(flowers[(int) (SiteMath.noise(c[0], c[2], 6) * flowers.length)], false);
            } else if (n < 0.30) {
                above.setType(Material.SHORT_GRASS, false);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La structure
    // ════════════════════════════════════════════════════════════

    private void placeStructure(World w, int cx, int fy, int cz, boolean keepSeal) {
        // 1) sol de la plateforme + air au-dessus des cases (au cas où)
        for (int dx = -H; dx <= H; dx++) {
            for (int dz = -H; dz <= H; dz++) {
                for (int dy = 1; dy <= 6; dy++) {
                    set(w, cx, fy, cz, dx, dy, dz, Material.AIR);
                }
                if (Math.max(Math.abs(dx), Math.abs(dz)) > SEAL) {
                    set(w, cx, fy, cz, dx, 0, dz, floorMaterial(cx + dx, cz + dz, dx, dz));
                }
            }
        }
        // 2) le Sceau (fermé), sauf s'il est déjà ouvert et doit être conservé
        if (!keepSeal) {
            closeSeal(w, cx, fy, cz);
        }

        // 3) le Cœur : socle, marches, Cœur
        set(w, cx, fy, cz, 0, 1, -6, Material.LODESTONE);
        set(w, cx, fy, cz, 0, 2, -6, Material.CRYING_OBSIDIAN);
        stairs(w, cx, fy, cz, 0, 1, -5, Material.STONE_BRICK_STAIRS, BlockFace.NORTH, false);
        stairs(w, cx, fy, cz, -1, 1, -6, Material.STONE_BRICK_STAIRS, BlockFace.EAST, false);
        stairs(w, cx, fy, cz, 1, 1, -6, Material.STONE_BRICK_STAIRS, BlockFace.WEST, false);
        stairs(w, cx, fy, cz, 0, 1, -7, Material.STONE_BRICK_STAIRS, BlockFace.SOUTH, false);
        for (int[] c : new int[][]{{-1, -5}, {1, -5}, {-1, -7}, {1, -7}}) {
            slab(w, cx, fy, cz, c[0], 1, c[1], Material.STONE_BRICK_SLAB);
        }

        // 4) l'arche derrière le Cœur (bord nord), avec une lanterne suspendue
        for (int sx : new int[]{-2, 2}) {
            set(w, cx, fy, cz, sx, 1, -8, Material.CHISELED_DEEPSLATE);
            set(w, cx, fy, cz, sx, 2, -8, Material.DEEPSLATE_BRICKS);
            set(w, cx, fy, cz, sx, 3, -8, Material.DEEPSLATE_BRICKS);
            set(w, cx, fy, cz, sx, 4, -8, Material.CHISELED_DEEPSLATE);
        }
        for (int lx = -1; lx <= 1; lx++) {
            set(w, cx, fy, cz, lx, 4, -8, Material.POLISHED_DEEPSLATE);
        }
        stairs(w, cx, fy, cz, -1, 3, -8, Material.DEEPSLATE_BRICK_STAIRS, BlockFace.WEST, true);
        stairs(w, cx, fy, cz, 1, 3, -8, Material.DEEPSLATE_BRICK_STAIRS, BlockFace.EAST, true);
        lantern(w, cx, fy, cz, 0, 3, -8, Material.LANTERN, true);
        set(w, cx, fy, cz, 0, 5, -8, Material.POLISHED_DEEPSLATE_SLAB);

        // 5) les quatre piliers des coins et leurs lanternes, entourés de buissons d'azalée
        for (int sx : new int[]{-7, 7}) {
            for (int sz : new int[]{-7, 7}) {
                set(w, cx, fy, cz, sx, 1, sz, Material.CHISELED_STONE_BRICKS);
                set(w, cx, fy, cz, sx, 2, sz, Material.STONE_BRICK_WALL);
                set(w, cx, fy, cz, sx, 3, sz, Material.STONE_BRICK_WALL);
                set(w, cx, fy, cz, sx, 4, sz, Material.CHISELED_STONE_BRICKS);
                lantern(w, cx, fy, cz, sx, 5, sz, Material.LANTERN, false);
                int ix = sx > 0 ? sx - 1 : sx + 1;
                int iz = sz > 0 ? sz - 1 : sz + 1;
                leaves(w, cx, fy, cz, ix, 1, sz, Material.FLOWERING_AZALEA_LEAVES);
                leaves(w, cx, fy, cz, sx, 1, iz, Material.AZALEA_LEAVES);
            }
        }

        // 6) bancs (est et ouest), tournés vers le centre
        for (int bz = 1; bz <= 2; bz++) {
            stairs(w, cx, fy, cz, -6, 1, bz, Material.SPRUCE_STAIRS, BlockFace.WEST, false);
            stairs(w, cx, fy, cz, 6, 1, bz, Material.SPRUCE_STAIRS, BlockFace.EAST, false);
        }

        // 7) le Hall des héros (bord sud) : socle gravé encadré de deux lanternes des âmes
        for (int hx = -1; hx <= 1; hx++) {
            set(w, cx, fy, cz, hx, 1, 8, Material.CHISELED_STONE_BRICKS);
        }
        for (int hx : new int[]{-2, 2}) {
            set(w, cx, fy, cz, hx, 1, 8, Material.STONE_BRICK_WALL);
            set(w, cx, fy, cz, hx, 2, 8, Material.STONE_BRICK_WALL);
            lantern(w, cx, fy, cz, hx, 3, 8, Material.SOUL_LANTERN, false);
        }

        // 8) tapis de mousse çà et là (jamais sur les chemins, ancres de PNJ, spawn)
        for (int dx = -H + 1; dx <= H - 1; dx++) {
            for (int dz = -H + 1; dz <= H - 1; dz++) {
                if (!isQuadrantTile(dx, dz) || reserved(dx, dz)) {
                    continue;
                }
                if (SiteMath.noise(cx + dx, cz + dz, 7) < 0.11
                        && w.getBlockAt(cx + dx, fy + 1, cz + dz).getType().isAir()) {
                    set(w, cx, fy, cz, dx, 1, dz, Material.MOSS_CARPET);
                }
            }
        }
    }

    /** Case « quart de plateforme » (ni bord, ni chemin, ni Sceau, ni anneau, ni dalle lumineuse). */
    private static boolean isQuadrantTile(int dx, int dz) {
        int d = Math.max(Math.abs(dx), Math.abs(dz));
        return d > 3 && d < H && Math.abs(dx) > 1 && Math.abs(dz) > 1 && !isLightTile(dx, dz);
    }

    private static boolean isLightTile(int dx, int dz) {
        return Math.abs(dx) == 5 && Math.abs(dz) == 5;
    }

    /** Cases à garder libres : ancres de PNJ (et leurs voisines), spawn, bancs, buissons. */
    private static boolean reserved(int dx, int dz) {
        for (double[] a : Sanctuary.NPC_ANCHORS.values()) {
            int ax = (int) Math.floor(a[0]);
            int az = (int) Math.floor(a[2]);
            if (Math.abs(dx - ax) <= 1 && Math.abs(dz - az) <= 1) {
                return true;
            }
        }
        if (Math.abs(dx) <= 1 && dz >= 4 && dz <= 6) {
            return true; // spawn
        }
        if (Math.abs(dx) == 6 && (dz == 1 || dz == 2)) {
            return true; // bancs
        }
        return Math.abs(dx) >= 6 && Math.abs(dz) >= 6; // coins (piliers, buissons)
    }

    /** Dallage du sol (hors Sceau). */
    private static Material floorMaterial(int x, int z, int dx, int dz) {
        int d = Math.max(Math.abs(dx), Math.abs(dz));
        if (d == H || d == SEAL + 1) {
            return Material.POLISHED_ANDESITE; // bordure et anneau autour du Sceau
        }
        if (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) {
            return Material.POLISHED_ANDESITE; // allées en croix
        }
        if (isLightTile(dx, dz)) {
            return Material.PEARLESCENT_FROGLIGHT; // dalles lumineuses (pas de monstres la nuit)
        }
        double n = SiteMath.noise(x, z, 3);
        return n < 0.62 ? Material.STONE_BRICKS : n < 0.84 ? Material.MOSSY_STONE_BRICKS : Material.CRACKED_STONE_BRICKS;
    }

    // ════════════════════════════════════════════════════════════
    //  Le Sceau
    // ════════════════════════════════════════════════════════════

    /** Sceau décoratif fermé (avant le chapitre 5). */
    void closeSeal(World w, int cx, int fy, int cz) {
        for (int dx = -SEAL; dx <= SEAL; dx++) {
            for (int dz = -SEAL; dz <= SEAL; dz++) {
                Material m;
                boolean corner = Math.abs(dx) == SEAL && Math.abs(dz) == SEAL;
                boolean edge = Math.max(Math.abs(dx), Math.abs(dz)) == SEAL;
                if (corner) {
                    m = Material.CHISELED_DEEPSLATE;
                } else if (edge) {
                    m = Material.POLISHED_DEEPSLATE;
                } else if (dx == 0 && dz == 0) {
                    m = Material.CRYING_OBSIDIAN;
                } else {
                    m = Material.OBSIDIAN;
                }
                set(w, cx, fy, cz, dx, 0, dz, m);
                if (!edge) {
                    set(w, cx, fy, cz, dx, -1, dz, Material.OBSIDIAN);
                }
                set(w, cx, fy, cz, dx, 1, dz, Material.AIR);
            }
        }
    }

    /**
     * Ouvre le Sceau : 12 cadres de portail de l'End tournés vers l'intérieur (sans œil) sur le pourtour
     * (sans les coins), intérieur 3×3 creusé au niveau du sol, fond en obsidienne.
     * Les cadres déjà présents (avec leurs yeux) et le portail déjà allumé sont conservés.
     *
     * @return nombre de cadres posés
     */
    int openSeal(World w, int cx, int fy, int cz) {
        int placed = 0;
        int eyes = 0;
        for (int[] f : frames()) {
            Block b = w.getBlockAt(cx + f[0], fy, cz + f[1]);
            BlockFace facing = BlockFace.values()[f[2]];
            if (b.getBlockData() instanceof EndPortalFrame frame) {
                if (frame.getFacing() != facing) {
                    frame.setFacing(facing);
                    b.setBlockData(frame, false);
                }
                if (frame.hasEye()) {
                    eyes++;
                }
                continue;
            }
            EndPortalFrame frame = (EndPortalFrame) Material.END_PORTAL_FRAME.createBlockData();
            frame.setFacing(facing);
            frame.setEye(false);
            b.setBlockData(frame, false);
            w.getBlockAt(cx + f[0], fy + 1, cz + f[1]).setType(Material.AIR, false);
            placed++;
        }
        boolean lit = eyes == 12;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block in = w.getBlockAt(cx + dx, fy, cz + dz);
                if (lit) {
                    if (in.getType() != Material.END_PORTAL) {
                        in.setType(Material.END_PORTAL, false);
                    }
                } else if (in.getType() != Material.END_PORTAL) {
                    in.setType(Material.AIR, false);
                }
                w.getBlockAt(cx + dx, fy + 1, cz + dz).setType(Material.AIR, false);
                Block below = w.getBlockAt(cx + dx, fy - 1, cz + dz);
                if (below.getType() != Material.OBSIDIAN) {
                    below.setType(Material.OBSIDIAN, false);
                }
            }
        }
        for (int[] c : new int[][]{{-2, -2}, {-2, 2}, {2, -2}, {2, 2}}) {
            w.getBlockAt(cx + c[0], fy, cz + c[1]).setType(Material.CHISELED_DEEPSLATE, false);
        }
        return placed;
    }

    /** Nombre de repères vérifiés par {@link #sanctuaryMarks}. */
    static final int MARKS = 6;

    /**
     * Repères d'un Sanctuaire déjà bâti à cet endroit : socle, Cœur, bases des 4 piliers.
     * 0 dans un monde régénéré ; 6 pour un Sanctuaire intact.
     */
    int sanctuaryMarks(World w, int cx, int fy, int cz) {
        if (fy <= w.getMinHeight() || fy + 2 >= w.getMaxHeight()) {
            return 0;
        }
        int n = 0;
        if (w.getBlockAt(cx, fy + 1, cz - 6).getType() == Material.LODESTONE) {
            n++;
        }
        if (w.getBlockAt(cx, fy + 2, cz - 6).getType() == Material.CRYING_OBSIDIAN) {
            n++;
        }
        for (int sx : new int[]{-7, 7}) {
            for (int sz : new int[]{-7, 7}) {
                if (w.getBlockAt(cx + sx, fy + 1, cz + sz).getType() == Material.CHISELED_STONE_BRICKS) {
                    n++;
                }
            }
        }
        return n;
    }

    /** true si les 12 cadres sont en place. */
    boolean isSealOpen(World w, int cx, int fy, int cz) {
        for (int[] f : frames()) {
            if (w.getBlockAt(cx + f[0], fy, cz + f[1]).getType() != Material.END_PORTAL_FRAME) {
                return false;
            }
        }
        return true;
    }

    /** Nombre d'yeux posés dans les cadres. */
    int eyeCount(World w, int cx, int fy, int cz) {
        int n = 0;
        for (int[] f : frames()) {
            if (w.getBlockAt(cx + f[0], fy, cz + f[1]).getBlockData() instanceof EndPortalFrame fr && fr.hasEye()) {
                n++;
            }
        }
        return n;
    }

    /** Les 12 cadres : {dx, dz, ordinal de la face vers l'intérieur}. */
    static List<int[]> frames() {
        List<int[]> out = new ArrayList<>(12);
        for (int i = -1; i <= 1; i++) {
            out.add(new int[]{i, -SEAL, BlockFace.SOUTH.ordinal()}); // côté nord, regarde le sud
            out.add(new int[]{i, SEAL, BlockFace.NORTH.ordinal()});  // côté sud, regarde le nord
            out.add(new int[]{-SEAL, i, BlockFace.EAST.ordinal()});  // côté ouest, regarde l'est
            out.add(new int[]{SEAL, i, BlockFace.WEST.ordinal()});   // côté est, regarde l'ouest
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic (admin) : vérifier qu'il n'y a ni trou ni arbre coupé
    // ════════════════════════════════════════════════════════════

    List<String> diagnose(World w, int cx, int fy, int cz) {
        List<String> out = new ArrayList<>();
        int r = 15;
        out.add("Relief autour du Sanctuaire (hauteur du sol − sol de la plateforme ; "
                + "'.'=0, chiffres=+, lettres a..i=−1..−9, T=arbre, ~=eau, #=plateforme) :");
        for (int dz = -r; dz <= r; dz++) {
            StringBuilder sb = new StringBuilder();
            for (int dx = -r; dx <= r; dx++) {
                int x = cx + dx;
                int z = cz + dz;
                if (Math.abs(dx) <= H && Math.abs(dz) <= H) {
                    sb.append('#');
                    continue;
                }
                Block topB = w.getHighestBlockAt(x, z, HeightMap.WORLD_SURFACE);
                if (topB.isLiquid()) {
                    sb.append('~');
                    continue;
                }
                if (isTreePart(topB.getType())) {
                    sb.append('T');
                    continue;
                }
                int d = groundY(w, x, z) - fy;
                if (d == 0) {
                    sb.append('.');
                } else if (d > 0) {
                    sb.append(d > 9 ? '+' : (char) ('0' + d));
                } else {
                    sb.append(d < -9 ? '-' : (char) ('a' - 1 - d));
                }
            }
            out.add(sb.toString());
        }
        // feuilles orphelines / plantes flottantes / lumière minimale
        int orphan = 0;
        int floating = 0;
        for (int dx = -22; dx <= 22; dx++) {
            for (int dz = -22; dz <= 22; dz++) {
                for (int dy = -6; dy <= 40; dy++) {
                    Block b = w.getBlockAt(cx + dx, fy + dy, cz + dz);
                    Material m = b.getType();
                    if (Tag.LEAVES.isTagged(m) && b.getBlockData() instanceof Leaves l && !l.isPersistent()
                            && nearestLog(w, b, 6) < 0) {
                        orphan++;
                    } else if ((GROUND_PLANTS.contains(m) || Tag.SMALL_FLOWERS.isTagged(m))
                            && b.getRelative(BlockFace.DOWN).getType().isAir()) {
                        floating++;
                    }
                }
            }
        }
        int minLight = 15;
        String minAt = "";
        for (int dx = -H; dx <= H; dx++) {
            for (int dz = -H; dz <= H; dz++) {
                Block b = w.getBlockAt(cx + dx, fy + 1, cz + dz);
                if (!b.getType().isAir() && b.getType() != Material.MOSS_CARPET) {
                    continue;
                }
                if (!w.getBlockAt(cx + dx, fy, cz + dz).getType().isSolid()) {
                    continue;
                }
                int light = b.getLightFromBlocks();
                if (light < minLight) {
                    minLight = light;
                    minAt = "(" + dx + ", " + dz + ")";
                }
            }
        }
        out.add("Feuilles orphelines (flotteraient) : " + orphan + " · plantes flottantes : " + floating
                + " · lumière minimale sur la plateforme : " + minLight + " " + minAt);
        out.add("Sceau : " + (isSealOpen(w, cx, fy, cz) ? "ouvert, " + eyeCount(w, cx, fy, cz) + "/12 yeux" : "fermé"));
        out.add(countStartWood(w, cx >> 4, cz >> 4, 1).describe());
        return out;
    }

    /** Distance (à travers les feuilles) jusqu'au tronc le plus proche, -1 si > max. */
    private static int nearestLog(World w, Block start, int max) {
        ArrayDeque<Block> q = new ArrayDeque<>();
        java.util.Map<Block, Integer> seen = new java.util.HashMap<>();
        q.add(start);
        seen.put(start, 0);
        while (!q.isEmpty()) {
            Block b = q.poll();
            int d = seen.get(b);
            for (BlockFace f : new BlockFace[]{BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH,
                    BlockFace.EAST, BlockFace.WEST}) {
                Block n = b.getRelative(f);
                Material m = n.getType();
                if (Tag.LOGS.isTagged(m)) {
                    return d + 1;
                }
                if (d + 1 < max && Tag.LEAVES.isTagged(m) && !seen.containsKey(n)) {
                    seen.put(n, d + 1);
                    q.add(n);
                }
            }
        }
        return -1;
    }

    // ════════════════════════════════════════════════════════════
    //  Petits utilitaires de pose
    // ════════════════════════════════════════════════════════════

    private static void set(World w, int cx, int fy, int cz, int dx, int dy, int dz, Material m) {
        w.getBlockAt(cx + dx, fy + dy, cz + dz).setType(m, false);
    }

    private static void stairs(World w, int cx, int fy, int cz, int dx, int dy, int dz, Material m, BlockFace facing,
                               boolean upsideDown) {
        BlockData data = m.createBlockData();
        if (data instanceof Stairs s) {
            s.setFacing(facing);
            s.setHalf(upsideDown ? Bisected.Half.TOP : Bisected.Half.BOTTOM);
            s.setShape(Stairs.Shape.STRAIGHT);
        }
        w.getBlockAt(cx + dx, fy + dy, cz + dz).setBlockData(data, false);
    }

    private static void slab(World w, int cx, int fy, int cz, int dx, int dy, int dz, Material m) {
        BlockData data = m.createBlockData();
        if (data instanceof Slab s) {
            s.setType(Slab.Type.BOTTOM);
        }
        w.getBlockAt(cx + dx, fy + dy, cz + dz).setBlockData(data, false);
    }

    private static void lantern(World w, int cx, int fy, int cz, int dx, int dy, int dz, Material m, boolean hanging) {
        BlockData data = m.createBlockData();
        if (data instanceof Lantern l) {
            l.setHanging(hanging);
        }
        w.getBlockAt(cx + dx, fy + dy, cz + dz).setBlockData(data, false);
    }

    private static void leaves(World w, int cx, int fy, int cz, int dx, int dy, int dz, Material m) {
        BlockData data = m.createBlockData();
        if (data instanceof Leaves l) {
            l.setPersistent(true);
        }
        w.getBlockAt(cx + dx, fy + dy, cz + dz).setBlockData(data, false);
    }
}
