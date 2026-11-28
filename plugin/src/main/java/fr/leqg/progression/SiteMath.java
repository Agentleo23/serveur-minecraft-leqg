package fr.leqg.progression;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Calculs purs utilisés pour choisir et façonner l'emplacement du Sanctuaire
 * (spirale de recherche, note de planéité, raccord du terrain). Testés unitairement.
 */
public final class SiteMath {

    private SiteMath() {
    }

    /**
     * Décalages de chunks en spirale carrée autour de (0,0), anneau par anneau :
     * (0,0), puis l'anneau 1 (8 chunks), l'anneau 2 (16 chunks)... jusqu'à {@code maxRing} inclus.
     * Chaque élément est {dx, dz}.
     */
    public static List<int[]> spiral(int maxRing) {
        int rings = Math.max(0, maxRing);
        List<int[]> out = new ArrayList<>((2 * rings + 1) * (2 * rings + 1));
        out.add(new int[]{0, 0});
        for (int r = 1; r <= rings; r++) {
            // côté nord (z = -r), d'ouest en est
            for (int x = -r; x <= r; x++) {
                out.add(new int[]{x, -r});
            }
            // côté est (x = +r), du nord au sud (sans les coins déjà faits)
            for (int z = -r + 1; z <= r; z++) {
                out.add(new int[]{r, z});
            }
            // côté sud (z = +r), d'est en ouest
            for (int x = r - 1; x >= -r; x--) {
                out.add(new int[]{x, r});
            }
            // côté ouest (x = -r), du sud au nord
            for (int z = r - 1; z >= -r + 1; z--) {
                out.add(new int[]{-r, z});
            }
        }
        return out;
    }

    /** Médiane (arrondie vers le bas pour un nombre pair d'éléments). */
    public static int median(int[] values) {
        if (values.length == 0) {
            throw new IllegalArgumentException("aucune valeur");
        }
        int[] copy = values.clone();
        Arrays.sort(copy);
        return copy[(copy.length - 1) / 2];
    }

    /** Écart entre la plus haute et la plus basse valeur. */
    public static int range(int[] values) {
        if (values.length == 0) {
            return 0;
        }
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int v : values) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        return max - min;
    }

    /**
     * Note d'un emplacement (plus bas = mieux) : relief + arbres (un arbre coûte un demi-bloc de relief).
     */
    public static double score(int heightRange, int treeSamples) {
        return heightRange + 0.5 * treeSamples;
    }

    /** Part minimale de la couronne (autour de la plateforme) couverte d'arbres pour un départ jouable. */
    public static final double MIN_WOOD_RATIO = 0.08;
    /** Au-dessous de cette part, le bois est jugé maigre (petite pénalité). */
    public static final double GOOD_WOOD_RATIO = 0.15;
    /** Au-dessus de cette part, la canopée est trop fermée (sombre : monstres en plein jour). */
    public static final double DENSE_WOOD_RATIO = 0.70;
    /** Pénalité d'un départ sans arbres autour : il ne gagne que si rien d'autre n'a été trouvé. */
    public static final double BARE_PENALTY = 40;
    /** Pénalité par point de forêt noire (sur les 9 chunks de départ) : elle ne gagne qu'à défaut de mieux. */
    public static final double DARK_FOREST_PENALTY = 3;

    /**
     * true si la couronne autour de la plateforme (les 8 chunks voisins, hors chantier) porte assez d'arbres :
     * sans bois dans les 3×3 chunks de départ, pas d'établi, pas d'outils, pas de première offrande.
     *
     * @param woodSamples points de la couronne dont la surface est une bûche ou des feuilles
     * @param ringSamples points examinés dans la couronne
     */
    public static boolean isWooded(int woodSamples, int ringSamples) {
        return ringSamples > 0 && woodSamples >= Math.max(3, (int) Math.ceil(MIN_WOOD_RATIO * ringSamples));
    }

    /**
     * Note complète d'un emplacement (plus bas = mieux) : {@link #score relief + arbres à abattre}, puis
     * <ul>
     *   <li>+{@value #BARE_PENALTY} si la couronne n'a presque pas d'arbres (départ injouable) ;</li>
     *   <li>une petite pénalité si le bois est maigre, ou si la canopée est trop fermée ;</li>
     *   <li>+{@value #DARK_FOREST_PENALTY} par chunk de forêt noire parmi les 9 chunks de départ.</li>
     * </ul>
     * Un départ « clairière au milieu des bois » obtient donc la meilleure note.
     */
    public static double siteScore(int heightRange, int centerTrees, int woodSamples, int ringSamples, int darkForestChunks) {
        double s = score(heightRange, centerTrees);
        double ratio = ringSamples <= 0 ? 0 : woodSamples / (double) ringSamples;
        if (!isWooded(woodSamples, ringSamples)) {
            s += BARE_PENALTY;
        } else if (ratio < GOOD_WOOD_RATIO) {
            s += (GOOD_WOOD_RATIO - ratio) * 60;
        }
        if (ratio > DENSE_WOOD_RATIO) {
            s += (ratio - DENSE_WOOD_RATIO) * 20;
        }
        return s + DARK_FOREST_PENALTY * Math.max(0, darkForestChunks);
    }

    /**
     * Distance d'une colonne (dx, dz) au carré de la plateforme de demi-côté {@code half} :
     * 0 sur la plateforme, sinon distance euclidienne au bord (coins arrondis).
     */
    public static double distanceOutside(int dx, int dz, int half) {
        double ox = Math.max(0, Math.abs(dx) - half);
        double oz = Math.max(0, Math.abs(dz) - half);
        return Math.sqrt(ox * ox + oz * oz);
    }

    /**
     * Hauteur maximale du sol autorisée dans l'anneau de raccord, à la distance {@code e} (> 0)
     * du bord de la plateforme : à fleur de plateforme au bord, puis pente douce (1 bloc par bloc).
     */
    public static int maxTop(int floorY, double e) {
        return floorY + (int) Math.floor(Math.max(0, e - 1e-9));
    }

    /**
     * Hauteur minimale du sol autorisée dans l'anneau de raccord : un bloc sous la plateforme
     * au bord (la bordure dépasse d'un bloc), puis talus à 45°.
     */
    public static int minTop(int floorY, double e) {
        return floorY - Math.max(1, (int) Math.ceil(e - 1e-9));
    }

    /**
     * Nouvelle hauteur du sol d'une colonne de l'anneau de raccord : on rabote si le terrain dépasse
     * {@link #maxTop}, on remblaie s'il est sous {@link #minTop}, sinon on ne touche à rien.
     */
    public static int blendedTop(int floorY, double e, int ground) {
        int hi = maxTop(floorY, e);
        int lo = minTop(floorY, e);
        if (ground > hi) {
            return hi;
        }
        if (ground < lo) {
            return lo;
        }
        return ground;
    }

    /**
     * Bûches du chunk le moins boisé AUTOUR du Sanctuaire : {@code logs[i][j]} = bûches du chunk (i, j) d'une grille
     * carrée centrée sur le chunk du Sanctuaire. Le chunk central est exclu : la plateforme et les arbres abattus
     * le vident toujours. -1 s'il n'y a pas de chunk voisin (rayon 0).
     */
    public static int poorestNeighbourLogs(int[][] logs) {
        int c = logs.length / 2;
        int poorest = Integer.MAX_VALUE;
        for (int i = 0; i < logs.length; i++) {
            for (int j = 0; j < logs[i].length; j++) {
                if (i != c || j != c) {
                    poorest = Math.min(poorest, logs[i][j]);
                }
            }
        }
        return poorest == Integer.MAX_VALUE ? -1 : poorest;
    }

    /**
     * « Bois dans les 9 chunks de départ : 292 bûches (le moins boisé des 8 chunks autour du Sanctuaire : 12),
     * 1504 blocs de feuilles » (console et diagnostic du Sanctuaire).
     */
    public static String startWoodText(int chunks, int logs, int poorestNeighbour, int leaves) {
        String poorest = poorestNeighbour < 0 ? ""
                : " (le moins boisé des " + (chunks - 1) + " chunks autour du Sanctuaire : " + poorestNeighbour + ")";
        return (chunks >= 2 ? "Bois dans les " + chunks + " chunks de départ : " : "Bois dans le chunk de départ : ")
                + logs + " bûche" + (logs >= 2 ? "s" : "") + poorest + ", " + leaves + " bloc" + (leaves >= 2 ? "s" : "")
                + " de feuilles";
    }

    /** Petit bruit déterministe dans [0, 1) pour varier les matériaux d'une case (x, z, sel). */
    public static double noise(int x, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
