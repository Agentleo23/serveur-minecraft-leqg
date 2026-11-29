package fr.leqg.minijeux.monde.maquette;

import fr.leqg.minijeux.monde.Generateur;
import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Le générateur des chunks d'une arène dessinée dans une {@link Maquette} : du vide partout, et les blocs de la
 * maquette avec leurs vrais états. Les états sont lus une fois, à la création (thread principal) ; un état que
 * Minecraft ne connaît pas est remplacé par son bloc de base (ou de l'air) et noté dans {@link #invalides()} (le banc
 * vérifie qu'il n'y en a aucun). Comme pour {@link Generateur} : aucun relief, aucune grotte, aucune structure,
 * aucun animal.
 */
public final class GenerateurMaquette extends ChunkGenerator {

    private final Maquette maquette;
    private final @Nullable Object carte;
    private final BlockData[] etats;
    private final List<String> invalides = new ArrayList<>();

    /**
     * À créer sur le thread principal (les états de blocs sont lus par le serveur).
     *
     * @param carte ce que le jeu veut retrouver de sa carte (parcelles, points…), ou null
     */
    public GenerateurMaquette(Maquette maquette, @Nullable Object carte) {
        this.maquette = maquette;
        this.carte = carte;
        List<String> palette = maquette.palette();
        this.etats = new BlockData[palette.size()];
        for (int i = 1; i < palette.size(); i++) {
            String s = palette.get(i);
            BlockData d;
            try {
                d = Bukkit.createBlockData(s);
            } catch (IllegalArgumentException e) {
                invalides.add(s);
                try {
                    d = Bukkit.createBlockData(Maquette.id(s));
                } catch (IllegalArgumentException e2) {
                    d = null;
                }
            }
            etats[i] = d;
        }
    }

    public Maquette maquette() {
        return maquette;
    }

    /** Ce que le jeu a joint à sa carte (voir le constructeur), ou null. */
    public @Nullable Object carte() {
        return carte;
    }

    /** Les états de la maquette que le serveur n'a pas reconnus (vide si tout va bien). */
    public List<String> invalides() {
        return List.copyOf(invalides);
    }

    @Override
    public void generateSurface(@NotNull WorldInfo info, @NotNull Random random, int chunkX, int chunkZ,
                                @NotNull ChunkData data) {
        short[][] col = maquette.colonne(chunkX, chunkZ);
        if (col == null) {
            return;
        }
        int hMin = data.getMinHeight();
        int hMax = data.getMaxHeight();
        for (int s = 0; s < col.length; s++) {
            short[] sec = col[s];
            if (sec == null) {
                continue;
            }
            int y0 = Maquette.Y_MIN + (s << 4);
            for (int i = 0; i < 4096; i++) {
                int idx = sec[i];
                if (idx == 0) {
                    continue;
                }
                BlockData d = etats[idx];
                int y = y0 + (i >> 8);
                if (d != null && y >= hMin && y < hMax) {
                    data.setBlock(i & 15, y, (i >> 4) & 15, d);
                }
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
        return new Generateur.UnBiome();
    }
}
