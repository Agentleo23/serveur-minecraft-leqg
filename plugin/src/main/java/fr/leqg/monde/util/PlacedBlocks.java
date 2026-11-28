package fr.leqg.monde.util;

import fr.leqg.core.ChunkKey;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Mémoire compacte des blocs posés par des joueurs dans un chunk (pour que les quêtes « miner »
 * ne comptent pas un minerai posé puis recassé). Chaque position est codée dans un int :
 * x et z relatifs au chunk (4 bits chacun) + y décalé de 2048 (12 bits). Logique pure.
 */
public final class PlacedBlocks {

    /** Nombre maximal de positions retenues par chunk (les plus anciennes sont oubliées). */
    public static final int MAX_PER_CHUNK = 512;

    private PlacedBlocks() {
    }

    public static int pack(int x, int y, int z) {
        return (x & 15) | ((z & 15) << 4) | (((y + 2048) & 0xFFF) << 8);
    }

    public static int unpackX(int packed) {
        return packed & 15;
    }

    public static int unpackZ(int packed) {
        return (packed >> 4) & 15;
    }

    public static int unpackY(int packed) {
        return ((packed >> 8) & 0xFFF) - 2048;
    }

    public static boolean contains(int[] values, int packed) {
        if (values == null) {
            return false;
        }
        for (int v : values) {
            if (v == packed) {
                return true;
            }
        }
        return false;
    }

    /** Ajoute (sans doublon) ; au-delà de {@code max}, oublie les plus anciens. Renvoie le nouveau tableau. */
    public static int[] add(int[] values, int packed, int max) {
        int[] base = values == null ? new int[0] : values;
        if (contains(base, packed)) {
            return base;
        }
        int[] out;
        if (base.length >= max) {
            int keep = Math.max(0, max - 1);
            out = new int[keep + 1];
            System.arraycopy(base, base.length - keep, out, 0, keep);
        } else {
            out = Arrays.copyOf(base, base.length + 1);
        }
        out[out.length - 1] = packed;
        return out;
    }

    /** Retire la position si présente. Renvoie le même tableau si absente. */
    public static int[] remove(int[] values, int packed) {
        if (values == null) {
            return new int[0];
        }
        for (int i = 0; i < values.length; i++) {
            if (values[i] == packed) {
                int[] out = new int[values.length - 1];
                System.arraycopy(values, 0, out, 0, i);
                System.arraycopy(values, i + 1, out, i, values.length - i - 1);
                return out;
            }
        }
        return values;
    }

    /** Clé du chunk qui contient le bloc (x, z) (voir {@link ChunkKey}). */
    public static long chunkOf(int x, int z) {
        return ChunkKey.of(x >> 4, z >> 4);
    }

    /**
     * Un piston déplace d'un cran des blocs posés par des joueurs : nouvelles listes des chunks touchés. Toutes les
     * anciennes positions sont retirées d'abord, puis les nouvelles ajoutées (un bloc peut prendre la place d'un
     * autre bloc suivi, ou passer dans le chunk voisin). Sans cela, un minerai posé puis poussé redevenait
     * « naturel » et comptait à nouveau pour les quêtes « miner ».
     *
     * @param lists  liste actuelle d'un chunk (par clé {@link #chunkOf}) ; null = rien. Jamais modifiée.
     * @param moved  positions monde {x, y, z} des blocs suivis déplacés par le piston
     * @param broken positions monde des blocs suivis que le piston casse (ils tombent : simplement oubliés)
     * @param dx     déplacement (un cran dans la direction du mouvement)
     * @return les nouvelles listes des chunks modifiés (tableau vide = plus rien à retenir dans ce chunk)
     */
    public static Map<Long, int[]> shift(Function<Long, int[]> lists, List<int[]> moved, List<int[]> broken,
                                         int dx, int dy, int dz, int max) {
        Map<Long, int[]> out = new LinkedHashMap<>();
        Function<Long, int[]> current = k -> out.containsKey(k) ? out.get(k) : lists.apply(k);
        for (List<int[]> l : List.of(moved, broken)) {
            for (int[] p : l) {
                long k = chunkOf(p[0], p[2]);
                out.put(k, remove(current.apply(k), pack(p[0], p[1], p[2])));
            }
        }
        for (int[] p : moved) {
            int x = p[0] + dx;
            int y = p[1] + dy;
            int z = p[2] + dz;
            long k = chunkOf(x, z);
            out.put(k, add(current.apply(k), pack(x, y, z), max));
        }
        return out;
    }
}
