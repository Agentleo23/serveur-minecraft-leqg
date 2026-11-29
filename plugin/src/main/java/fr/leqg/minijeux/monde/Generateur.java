package fr.leqg.minijeux.monde;

import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Random;

/**
 * Le générateur des mondes des mini-jeux : du vide, et le {@link Dessin} de la carte. Aucun relief, aucune grotte,
 * aucune structure, aucun animal : rien de la génération de Minecraft (ni des datapacks de la survie) n'y entre.
 */
public final class Generateur extends ChunkGenerator {

    private final Dessin dessin;

    public Generateur(Dessin dessin) {
        this.dessin = dessin;
    }

    /** La carte dessinée (un jeu s'en sert pour remettre son arène à neuf entre deux manches). */
    public Dessin dessin() {
        return dessin;
    }

    @Override
    public void generateSurface(@NotNull WorldInfo info, @NotNull Random random, int chunkX, int chunkZ,
                                @NotNull ChunkData data) {
        int x0 = chunkX << 4;
        int z0 = chunkZ << 4;
        if (dessin instanceof Toile toile) {
            // une carte détaillée : chaque bloc avec son état (escaliers orientés, lanternes suspendues…)
            int lo = data.getMinHeight();
            int hi = data.getMaxHeight();
            toile.parcourirChunk(chunkX, chunkZ, (x, y, z, etat) -> {
                if (y >= lo && y < hi) {
                    data.setBlock(x & 15, y, z & 15, donnee(etat));
                }
            });
            return;
        }
        if (x0 + 15 < dessin.minX() || x0 > dessin.maxX() || z0 + 15 < dessin.minZ() || z0 > dessin.maxZ()) {
            return; // rien dans ce chunk
        }
        int yMin = Math.max(dessin.minY(), data.getMinHeight());
        int yMax = Math.min(dessin.maxY(), data.getMaxHeight() - 1);
        for (int dx = 0; dx < 16; dx++) {
            int x = x0 + dx;
            if (x < dessin.minX() || x > dessin.maxX()) {
                continue;
            }
            for (int dz = 0; dz < 16; dz++) {
                int z = z0 + dz;
                if (z < dessin.minZ() || z > dessin.maxZ()) {
                    continue;
                }
                for (int y = yMin; y <= yMax; y++) {
                    Material m = dessin.bloc(x, y, z);
                    if (m != null) {
                        data.setBlock(dx, y, dz, m);
                    }
                }
            }
        }
    }

    /** Les états de blocs déjà lus (les chunks peuvent être générés sur plusieurs fils). */
    private final java.util.concurrent.ConcurrentHashMap<String, org.bukkit.block.data.BlockData> donnees =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** L'état d'un bloc d'une carte détaillée ; un état illisible donne le bloc dans son état par défaut. */
    private org.bukkit.block.data.BlockData donnee(String etat) {
        return donnees.computeIfAbsent(etat, s -> {
            try {
                return org.bukkit.Bukkit.createBlockData("minecraft:" + s);
            } catch (IllegalArgumentException e) {
                Material m = Material.matchMaterial(Toile.id(s));
                return (m != null && m.isBlock() ? m : Material.STONE).createBlockData();
            }
        });
    }

    /** Lit d'avance tous les états d'une carte détaillée (thread principal, avant la génération). */
    public void prechauffer() {
        if (dessin instanceof Toile toile) {
            for (String s : toile.etats()) {
                donnee(s);
            }
        }
    }

    @Override
    public boolean shouldGenerateNoise() {
        return false;
    }

    @Override
    public boolean shouldGenerateSurface() {
        return false;
    }

    @Override
    public boolean shouldGenerateCaves() {
        return false;
    }

    @Override
    public boolean shouldGenerateDecorations() {
        return false;
    }

    @Override
    public boolean shouldGenerateMobs() {
        return false;
    }

    @Override
    public boolean shouldGenerateStructures() {
        return false;
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(@NotNull WorldInfo worldInfo) {
        return new UnBiome();
    }

    /** Un seul biome partout (plaines : ciel bleu, herbe verte, pas de pluie forcée). */
    public static final class UnBiome extends BiomeProvider {
        @Override
        public @NotNull Biome getBiome(@NotNull WorldInfo worldInfo, int x, int y, int z) {
            return Biome.PLAINS;
        }

        @Override
        public @NotNull List<Biome> getBiomes(@NotNull WorldInfo worldInfo) {
            return List.of(Biome.PLAINS);
        }
    }
}
