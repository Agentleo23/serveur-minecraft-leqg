package fr.leqg.minijeux.jeux.manhunt;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Cherche le départ d'une partie de Manhunt dans son monde neuf, sans geler le serveur : les biomes sont lus en
 * arrière-plan (le fournisseur de biomes de Minecraft, sans charger de chunk), du centre vers l'extérieur ; puis, pour
 * les meilleures places, les chunks sont chargés en arrière-plan et le terrain vérifié sur le thread principal (pas
 * d'eau, pas de lave, pas trop en pente). La première qui convient est gardée.
 */
final class RechercheDepart {

    /** Écart entre deux points lus (blocs). */
    static final int PAS = 48;
    /** Jusqu'où chercher (blocs de chaque côté de 0, 0). */
    static final int RAYON = 3000;
    /** Places du bon paysage essayées au plus (chunks chargés pour chacune). */
    static final int ESSAIS = 8;
    /** Pente au plus sur le plancher du camp (blocs entre le plus haut et le plus bas). */
    static final int PENTE_MAX = 7;

    /** Le départ trouvé : le centre du plancher du camp (le bloc du plancher est à {@code y}). */
    record Depart(int x, int y, int z, String biome, boolean bonPaysage) {
    }

    private final Plugin plugin;
    private final World world;
    private final CarteManhunt carte;

    RechercheDepart(Plugin plugin, World world, CarteManhunt carte) {
        this.plugin = plugin;
        this.world = world;
        this.carte = carte;
    }

    CompletableFuture<Depart> chercher() {
        CompletableFuture<List<int[]>> places = new CompletableFuture<>();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                places.complete(lirePaysages());
            } catch (Throwable t) {
                places.completeExceptionally(t);
            }
        });
        return places.thenCompose(l -> essayer(l, 0)).thenCompose(this::chargerAutour);
    }

    /**
     * Charge (en arrière-plan) tous les chunks que le camp et son talus touchent : la construction, sur le thread
     * principal, n'en génère jamais un d'un coup.
     */
    private CompletableFuture<Depart> chargerAutour(Depart d) {
        int r = (PartieManhunt.TALUS >> 4) + 1;
        int cx = d.x() >> 4;
        int cz = d.z() >> 4;
        List<CompletableFuture<?>> charges = new ArrayList<>();
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                charges.add(world.getChunkAtAsync(x, z, true));
            }
        }
        return CompletableFuture.allOf(charges.toArray(new CompletableFuture[0])).thenApply(v -> d);
    }

    /**
     * Les places à essayer (hors du thread principal) : d'abord celles du paysage de la carte (au plus {@link #ESSAIS}),
     * puis quelques places sur la terre ferme, au cas où ; {x, z, bonPaysage}.
     */
    private List<int[]> lirePaysages() {
        BiomeProvider bp = world.vanillaBiomeProvider();
        List<int[]> bons = new ArrayList<>();
        List<int[]> presque = new ArrayList<>();
        List<int[]> terre = new ArrayList<>();
        for (int[] pt : Spirale.points(PAS, RAYON)) {
            if (bons.size() >= ESSAIS) {
                break;
            }
            String b = biome(bp, pt[0], pt[1]);
            if (CarteManhunt.interdit(b)) {
                continue;
            }
            if (carte.accepte(b) && voisinsPareils(bp, pt[0], pt[1])) {
                bons.add(new int[]{pt[0], pt[1], 1});
            } else if (carte.secours(b) && presque.size() < ESSAIS) {
                presque.add(new int[]{pt[0], pt[1], 1});
            } else if (terre.size() < ESSAIS) {
                terre.add(new int[]{pt[0], pt[1], 0});
            }
        }
        List<int[]> out = new ArrayList<>(bons);
        out.addAll(presque);
        out.addAll(terre);
        if (out.isEmpty()) {
            out.add(new int[]{0, 0, 0});
        }
        return out;
    }

    /** Les quatre voisins (à 24 blocs) sont-ils du même paysage (on ne part pas au bord d'un biome) ? */
    private boolean voisinsPareils(BiomeProvider bp, int x, int z) {
        int[][] v = {{24, 0}, {-24, 0}, {0, 24}, {0, -24}};
        for (int[] d : v) {
            if (!carte.accepte(biome(bp, x + d[0], z + d[1]))) {
                return false;
            }
        }
        return true;
    }

    private String biome(BiomeProvider bp, int x, int z) {
        // à 120 de haut : au-dessus des plaines, au niveau des pentes (jamais une grotte)
        Biome b = bp.getBiome(world, x, 120, z);
        return b.getKey().getKey();
    }

    /** Essaie la place {@code i} (chunks chargés en arrière-plan), sinon la suivante. */
    private CompletableFuture<Depart> essayer(List<int[]> places, int i) {
        if (i >= places.size()) {
            // rien ne convient : le centre du monde, tel quel
            return surLeFil(() -> new Depart(0, sol(0, 0), 0, "?", false));
        }
        int[] pt = places.get(i);
        int cx = pt[0] >> 4;
        int cz = pt[1] >> 4;
        List<CompletableFuture<?>> charges = new ArrayList<>();
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int z = cz - 1; z <= cz + 1; z++) {
                charges.add(world.getChunkAtAsync(x, z, true));
            }
        }
        return CompletableFuture.allOf(charges.toArray(new CompletableFuture[0]))
                .thenCompose(v -> surLeFil(() -> verifier(pt[0], pt[1], pt[2] == 1, i == places.size() - 1)))
                .thenCompose(d -> d != null ? CompletableFuture.completedFuture(d) : essayer(places, i + 1));
    }

    /** Le terrain convient-il (thread principal, chunks chargés) ? Le dernier essai est toujours gardé. */
    private @Nullable Depart verifier(int x, int z, boolean bonPaysage, boolean dernier) {
        int y = sol(x, z);
        Block b = world.getBlockAt(x, y, z);
        boolean mouille = b.isLiquid() || b.getType() == Material.ICE || b.getType() == Material.PACKED_ICE
                || b.getType() == Material.BLUE_ICE || b.getType() == Material.POWDER_SNOW
                || b.getRelative(0, 1, 0).isLiquid();
        int min = y;
        int max = y;
        for (int[] d : new int[][]{{8, 0}, {-8, 0}, {0, 8}, {0, -8}, {6, 6}, {-6, 6}, {6, -6}, {-6, -6}}) {
            int h = sol(x + d[0], z + d[1]);
            min = Math.min(min, h);
            max = Math.max(max, h);
            if (world.getBlockAt(x + d[0], h, z + d[1]).isLiquid()) {
                mouille = true;
            }
        }
        if (!dernier && (mouille || max - min > PENTE_MAX || y < world.getSeaLevel() - 2)) {
            return null;
        }
        String biome = world.getBiome(x, y + 1, z).getKey().getKey();
        return new Depart(x, y, z, biome, bonPaysage);
    }

    /** Le sol à cette colonne : le plus haut bloc qui n'est ni feuille, ni tronc, ni plante, ni neige posée. */
    int sol(int x, int z) {
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        int bas = Math.max(world.getMinHeight(), y - 40);
        while (y > bas) {
            Block b = world.getBlockAt(x, y, z);
            Material m = b.getType();
            if (m.isAir() || Tag.LOGS.isTagged(m) || Tag.LEAVES.isTagged(m) || !m.isSolid()
                    || m == Material.SNOW || Tag.FLOWERS.isTagged(m) || m == Material.BAMBOO
                    || m == Material.MUSHROOM_STEM || m == Material.BROWN_MUSHROOM_BLOCK
                    || m == Material.RED_MUSHROOM_BLOCK || m == Material.CACTUS || m == Material.PUMPKIN
                    || m == Material.MELON || m == Material.BEE_NEST) {
                if (b.isLiquid()) {
                    return y; // de l'eau : c'est là (refusé ensuite)
                }
                y--;
                continue;
            }
            return y;
        }
        return y;
    }

    /** Fait {@code f} sur le thread principal. */
    private <T> CompletableFuture<T> surLeFil(Supplier<T> f) {
        CompletableFuture<T> out = new CompletableFuture<>();
        Runnable r = () -> {
            try {
                out.complete(f.get());
            } catch (Throwable t) {
                out.completeExceptionally(t);
            }
        };
        if (Bukkit.isPrimaryThread()) {
            r.run();
        } else if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, r);
        } else {
            out.completeExceptionally(new IllegalStateException("plugin arrêté"));
        }
        return out;
    }
}
