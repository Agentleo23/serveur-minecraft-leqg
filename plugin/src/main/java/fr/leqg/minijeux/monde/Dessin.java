package fr.leqg.minijeux.monde;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

/**
 * Une carte dessinée par le code (logique pure, testée) : le bloc de chaque position dans une boîte, du vide
 * ailleurs. Sert au générateur des chunks ({@link Generateur}) et à la reconstruction du salon.
 */
public interface Dessin {

    /** Boîte où il y a quelque chose (bornes incluses). */
    int minX();

    int maxX();

    int minY();

    int maxY();

    int minZ();

    int maxZ();

    /** Le bloc à cette position (dans la boîte), null pour du vide. */
    @Nullable Material bloc(int x, int y, int z);

    /**
     * L'état complet du bloc à cette position (« oak_stairs[facing=north] »), si le dessin en a un ; sinon null (le
     * bloc de {@link #bloc} dans son état par défaut).
     */
    default @Nullable String etat(int x, int y, int z) {
        return null;
    }

    default boolean contient(int x, int y, int z) {
        return x >= minX() && x <= maxX() && y >= minY() && y <= maxY() && z >= minZ() && z <= maxZ();
    }
}
