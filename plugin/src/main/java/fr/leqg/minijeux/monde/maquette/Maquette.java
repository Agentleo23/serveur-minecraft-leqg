package fr.leqg.minijeux.monde.maquette;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Une carte dessinée par le code avec de vrais états de blocs (« minecraft:spruce_stairs[facing=north,half=bottom] » :
 * escaliers tournés, lanternes suspendues, barrières reliées…). Logique pure, testée : les blocs sont rangés par
 * sections de 16 × 16 × 16 (un numéro de palette par position), ce que {@link GenerateurMaquette} pose dans les chunks
 * du monde de l'arène. Les dessins passent par {@link Pinceau} ; {@link #relier()} relie à la fin barrières, vitres,
 * barreaux et murets à leurs voisins (le générateur ne le fait pas).
 */
public final class Maquette {

    /** Hauteurs permises (celles d'un monde normal). */
    public static final int Y_MIN = -64;
    public static final int Y_MAX = 319;
    private static final int SECTIONS = (Y_MAX - Y_MIN + 1) >> 4;

    private final List<String> palette = new ArrayList<>(List.of("minecraft:air"));
    private final Map<String, Integer> indices = new HashMap<>(Map.of("minecraft:air", 0));
    /** Clé de la colonne de chunk → ses sections (null si vide), du bas vers le haut. */
    private final Map<Long, short[][]> colonnes = new HashMap<>();
    private int minX = Integer.MAX_VALUE;
    private int minY = Integer.MAX_VALUE;
    private int minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int maxY = Integer.MIN_VALUE;
    private int maxZ = Integer.MIN_VALUE;

    /** « oak_planks » → « minecraft:oak_planks » ; un état déjà complet reste tel quel. */
    public static String norme(String etat) {
        String s = etat.strip().toLowerCase(Locale.ROOT);
        return s.contains(":") ? s : "minecraft:" + s;
    }

    /** L'identifiant sans les propriétés : « minecraft:spruce_stairs[facing=north] » → « minecraft:spruce_stairs ». */
    public static String id(String etat) {
        int i = etat.indexOf('[');
        return i < 0 ? etat : etat.substring(0, i);
    }

    static long cle(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }

    private static int indexDans(int x, int y, int z) {
        return ((y & 15) << 8) | ((z & 15) << 4) | (x & 15);
    }

    // ════════════════════════════════════════════════════════════
    //  Poser, lire
    // ════════════════════════════════════════════════════════════

    /** Pose un bloc (null ou de l'air : enlève ce qu'il y avait). Hors des hauteurs permises : ignoré. */
    public void poser(int x, int y, int z, @Nullable String etat) {
        if (y < Y_MIN || y > Y_MAX) {
            return;
        }
        String e = etat == null ? null : norme(etat);
        int idx = e == null || e.equals("minecraft:air") ? 0 : indices.computeIfAbsent(e, k -> {
            palette.add(k);
            if (palette.size() > Short.MAX_VALUE) {
                throw new IllegalStateException("palette trop grande");
            }
            return palette.size() - 1;
        });
        long k = cle(x >> 4, z >> 4);
        short[][] col = colonnes.get(k);
        if (col == null) {
            if (idx == 0) {
                return;
            }
            col = new short[SECTIONS][];
            colonnes.put(k, col);
        }
        int s = (y - Y_MIN) >> 4;
        if (col[s] == null) {
            if (idx == 0) {
                return;
            }
            col[s] = new short[4096];
        }
        col[s][indexDans(x, y, z)] = (short) idx;
        if (idx != 0) {
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
    }

    /** Pose seulement là où il n'y a rien. */
    public void poserSiVide(int x, int y, int z, String etat) {
        if (vide(x, y, z)) {
            poser(x, y, z, etat);
        }
    }

    public void effacer(int x, int y, int z) {
        poser(x, y, z, null);
    }

    private int index(int x, int y, int z) {
        if (y < Y_MIN || y > Y_MAX) {
            return 0;
        }
        short[][] col = colonnes.get(cle(x >> 4, z >> 4));
        if (col == null) {
            return 0;
        }
        short[] sec = col[(y - Y_MIN) >> 4];
        return sec == null ? 0 : sec[indexDans(x, y, z)];
    }

    /** L'état complet du bloc à cette position, null pour de l'air. */
    public @Nullable String etat(int x, int y, int z) {
        int i = index(x, y, z);
        return i == 0 ? null : palette.get(i);
    }

    /** L'identifiant du bloc (« minecraft:stone »), null pour de l'air. */
    public @Nullable String id(int x, int y, int z) {
        String e = etat(x, y, z);
        return e == null ? null : id(e);
    }

    public boolean vide(int x, int y, int z) {
        return index(x, y, z) == 0;
    }

    /** Le bloc est-il de ce type (« stone » ou « minecraft:stone ») ? */
    public boolean est(int x, int y, int z, String id) {
        String i = id(x, y, z);
        return i != null && i.equals(norme(id));
    }

    // ════════════════════════════════════════════════════════════
    //  Pour le générateur
    // ════════════════════════════════════════════════════════════

    /** Les états de la palette (le n° 0 est l'air). */
    public List<String> palette() {
        return Collections.unmodifiableList(palette);
    }

    /**
     * Les sections d'une colonne de chunk (du bas, {@link #Y_MIN}, vers le haut), chacune null ou 4096 numéros de
     * palette rangés par {@code (y & 15) << 8 | (z & 15) << 4 | (x & 15)} ; null si la colonne est vide.
     */
    public short[] @Nullable [] colonne(int cx, int cz) {
        return colonnes.get(cle(cx, cz));
    }

    /** Nombre de blocs (hors air). */
    public int blocs() {
        int n = 0;
        for (short[][] col : colonnes.values()) {
            for (short[] sec : col) {
                if (sec != null) {
                    for (short v : sec) {
                        if (v != 0) {
                            n++;
                        }
                    }
                }
            }
        }
        return n;
    }

    /** Nombre de blocs de chaque identifiant (pour les tests et le diagnostic). */
    public Map<String, Integer> compte() {
        int[] parIndex = new int[palette.size()];
        for (short[][] col : colonnes.values()) {
            for (short[] sec : col) {
                if (sec != null) {
                    for (short v : sec) {
                        parIndex[v]++;
                    }
                }
            }
        }
        Map<String, Integer> out = new HashMap<>();
        for (int i = 1; i < parIndex.length; i++) {
            if (parIndex[i] > 0) {
                out.merge(id(palette.get(i)), parIndex[i], Integer::sum);
            }
        }
        return out;
    }

    /** Parcourt chaque bloc posé (x, y, z, état). */
    public void pourChaque(Visiteur v) {
        for (Map.Entry<Long, short[][]> e : colonnes.entrySet()) {
            int cx = (int) (e.getKey() >> 32);
            int cz = (int) (long) e.getKey();
            short[][] col = e.getValue();
            for (int s = 0; s < col.length; s++) {
                short[] sec = col[s];
                if (sec == null) {
                    continue;
                }
                for (int i = 0; i < 4096; i++) {
                    if (sec[i] != 0) {
                        int x = (cx << 4) | (i & 15);
                        int z = (cz << 4) | ((i >> 4) & 15);
                        int y = Y_MIN + (s << 4) + (i >> 8);
                        v.bloc(x, y, z, palette.get(sec[i]));
                    }
                }
            }
        }
    }

    /** Ce que reçoit {@link #pourChaque}. */
    @FunctionalInterface
    public interface Visiteur {
        void bloc(int x, int y, int z, String etat);
    }

    public int minX() {
        return minX;
    }

    public int minY() {
        return minY;
    }

    public int minZ() {
        return minZ;
    }

    public int maxX() {
        return maxX;
    }

    public int maxY() {
        return maxY;
    }

    public int maxZ() {
        return maxZ;
    }

    // ════════════════════════════════════════════════════════════
    //  Barrières, vitres, barreaux et murets reliés à leurs voisins
    // ════════════════════════════════════════════════════════════

    /**
     * Relie barrières, vitres, barreaux et murets à leurs voisins (le générateur des chunks pose les blocs tels quels,
     * sans les mises à jour qu'un joueur déclencherait). À appeler une fois, à la fin du dessin.
     */
    public void relier() {
        List<int[]> todo = new ArrayList<>();
        pourChaque((x, y, z, e) -> {
            if (Connexions.famille(id(e)) != Connexions.Famille.AUCUNE) {
                todo.add(new int[]{x, y, z});
            }
        });
        Map<Long, String> nouveaux = new HashMap<>();
        for (int[] p : todo) {
            String e = etat(p[0], p[1], p[2]);
            if (e != null) {
                nouveaux.put(pos(p[0], p[1], p[2]), Connexions.relier(this, p[0], p[1], p[2], id(e)));
            }
        }
        for (int[] p : todo) {
            String n = nouveaux.get(pos(p[0], p[1], p[2]));
            if (n != null) {
                poser(p[0], p[1], p[2], n);
            }
        }
    }

    private static long pos(int x, int y, int z) {
        return ((long) (x & 0x3ffffff) << 38) | ((long) (z & 0x3ffffff) << 12) | (y & 0xfff);
    }
}
