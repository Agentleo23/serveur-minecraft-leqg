package fr.leqg.brume;

import fr.leqg.core.ChunkKey;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Géométrie pure de la frontière de la Brume (aucune dépendance à Bukkit : testée par JUnit).
 *
 * <p>Repère Minecraft : X croît vers l'est, Z croît vers le sud. Un chunk (cx, cz) couvre
 * les blocs x ∈ [cx·16, cx·16+16[ et z ∈ [cz·16, cz·16+16[.</p>
 */
public final class BorderMath {

    /** Taille d'un chunk en blocs. */
    public static final double CHUNK = 16.0;

    private BorderMath() {
    }

    /** Coordonnée de chunk d'une coordonnée de bloc (double, gère les négatifs). */
    public static int cell(double coord) {
        return ChunkKey.blockToChunk(coord);
    }

    // ════════════════════════════════════════════════════════════
    //  Parcours d'un segment chunk par chunk (DDA d'Amanatides & Woo)
    // ════════════════════════════════════════════════════════════

    /**
     * Chunks traversés par le segment (x0,z0) → (x1,z1), dans l'ordre, sous forme de clés {@link ChunkKey}.
     * Deux chunks consécutifs sont toujours voisins par un côté (jamais en diagonale) : quand le segment
     * passe pile par un coin, le chunk « d'angle » côté X est inclus (on ne se faufile pas par un coin).
     *
     * @param maxCells nombre maximal de chunks renvoyés (sécurité)
     */
    public static long[] pathCells(double x0, double z0, double x1, double z1, int maxCells) {
        int cx = cell(x0);
        int cz = cell(z0);
        int ex = cell(x1);
        int ez = cell(z1);
        long[] out = new long[Math.max(4, Math.min(maxCells, 16))];
        int n = 0;
        out[n++] = ChunkKey.of(cx, cz);
        if (cx == ex && cz == ez) {
            return Arrays.copyOf(out, n);
        }
        double dx = x1 - x0;
        double dz = z1 - z0;
        int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
        int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);
        double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY
                : ((stepX > 0 ? (cx + 1) * CHUNK : cx * CHUNK) - x0) / dx;
        double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY
                : ((stepZ > 0 ? (cz + 1) * CHUNK : cz * CHUNK) - z0) / dz;
        double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : CHUNK / Math.abs(dx);
        double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : CHUNK / Math.abs(dz);
        while ((cx != ex || cz != ez) && n < maxCells) {
            if (Math.min(tMaxX, tMaxZ) > 1.0 + 1e-9) {
                break; // erreur d'arrondi : on a dépassé la fin du segment
            }
            if (tMaxX <= tMaxZ) {
                cx += stepX;
                tMaxX += tDeltaX;
            } else {
                cz += stepZ;
                tMaxZ += tDeltaZ;
            }
            if (n == out.length) {
                out = Arrays.copyOf(out, out.length * 2);
            }
            out[n++] = ChunkKey.of(cx, cz);
        }
        return Arrays.copyOf(out, n);
    }

    /** true si tout le segment reste dans des chunks libres. */
    public static boolean pathFree(double x0, double z0, double x1, double z1, ChunkView view) {
        for (long c : pathCells(x0, z0, x1, z1, 64)) {
            if (view.isLocked(ChunkKey.x(c), ChunkKey.z(c))) {
                return false;
            }
        }
        return true;
    }

    // ════════════════════════════════════════════════════════════
    //  Repousser un déplacement qui entre dans la Brume
    // ════════════════════════════════════════════════════════════

    /**
     * Résultat d'un déplacement refusé : position (x, z) sûre où replacer le joueur, normale du mur
     * de Brume touché (pointe vers la zone libre, une seule composante non nulle), et {@code rescue}
     * si le joueur était DÉJÀ dans la Brume (il faut alors le ramener ailleurs).
     */
    public record Resolution(double x, double z, int normalX, int normalZ, boolean rescue, boolean slid) {
    }

    /**
     * Calcule où replacer un joueur qui va de (fx, fz) à (tx, tz).
     *
     * <p>On essaie, dans l'ordre : 1) de le laisser « glisser » le long du mur (seul l'axe qui traverse
     * la frontière est bloqué, à {@code margin} blocs du bord) ; 2) de le bloquer sur les deux axes
     * dans le dernier chunk libre ; 3) de le laisser à sa position de départ.
     * On ne le fait jamais reculer au-delà de son point de départ.</p>
     *
     * @return null si le trajet ne touche pas la Brume (rien à faire)
     */
    public static Resolution resolve(double fx, double fz, double tx, double tz, double margin, ChunkView view) {
        long[] cells = pathCells(fx, fz, tx, tz, 64);
        int firstLocked = -1;
        for (int i = 0; i < cells.length; i++) {
            if (view.isLocked(ChunkKey.x(cells[i]), ChunkKey.z(cells[i]))) {
                firstLocked = i;
                break;
            }
        }
        if (firstLocked < 0) {
            return null;
        }
        if (firstLocked == 0) {
            return new Resolution(fx, fz, 0, 0, true, false);
        }
        long last = cells[firstLocked - 1];
        long hit = cells[firstLocked];
        int px = ChunkKey.x(last);
        int pz = ChunkKey.z(last);
        int nx = Integer.signum(px - ChunkKey.x(hit));
        int nz = Integer.signum(pz - ChunkKey.z(hit));
        double m = Math.max(0.001, Math.min(4.0, margin));

        // 1) glisser : seul l'axe qui traverse la frontière est retenu
        double ax = nx != 0 ? clampAxis(fx, tx, px, m) : tx;
        double az = nz != 0 ? clampAxis(fz, tz, pz, m) : tz;
        if (view.isFree(cell(ax), cell(az)) && pathFree(fx, fz, ax, az, view)) {
            return new Resolution(ax, az, nx, nz, false, true);
        }
        // 2) bloquer sur les deux axes dans le dernier chunk libre
        double bx = clampAxis(fx, tx, px, m);
        double bz = clampAxis(fz, tz, pz, m);
        if (view.isFree(cell(bx), cell(bz)) && pathFree(fx, fz, bx, bz, view)) {
            return new Resolution(bx, bz, nx, nz, false, false);
        }
        // 3) rester sur place
        return new Resolution(fx, fz, nx, nz, false, false);
    }

    /**
     * Ramène la coordonnée cible {@code t} dans le chunk {@code p} (avec une marge), sans jamais reculer
     * au-delà de la coordonnée de départ {@code f} : si le joueur était déjà dans la bande de marge,
     * il y reste.
     */
    static double clampAxis(double f, double t, int p, double margin) {
        double lo = p * CHUNK + margin;
        double hi = p * CHUNK + CHUNK - margin;
        if (t > hi) {
            return Math.max(hi, Math.min(f, t));
        }
        if (t < lo) {
            return Math.min(lo, Math.max(f, t));
        }
        return t;
    }

    // ════════════════════════════════════════════════════════════
    //  Segments de frontière (pour le mur de particules)
    // ════════════════════════════════════════════════════════════

    /**
     * Segment de frontière (horizontal, aligné sur X ou Z) entre un chunk libre et un chunk de Brume.
     * La normale (nx, nz) pointe de la Brume vers la zone libre.
     */
    public record Edge(double x1, double z1, double x2, double z2, int normalX, int normalZ) {

        public double length() {
            return Math.abs(x2 - x1) + Math.abs(z2 - z1); // segment aligné sur un axe
        }

        /** true si le segment est le long de l'axe X (z constant). */
        public boolean alongX() {
            return z1 == z2;
        }

        /** Distance horizontale d'un point au segment. */
        public double distanceTo(double px, double pz) {
            double cx = clamp(px, Math.min(x1, x2), Math.max(x1, x2));
            double cz = clamp(pz, Math.min(z1, z2), Math.max(z1, z2));
            double ddx = px - cx;
            double ddz = pz - cz;
            return Math.sqrt(ddx * ddx + ddz * ddz);
        }
    }

    /**
     * Segments de frontière dans le carré [px±radius] × [pz±radius], découpés à ce carré.
     * Chaque segment n'apparaît qu'une fois (il est vu depuis son chunk libre).
     */
    public static List<Edge> edgesNear(double px, double pz, double radius, ChunkView view) {
        List<Edge> out = new ArrayList<>();
        double minX = px - radius;
        double maxX = px + radius;
        double minZ = pz - radius;
        double maxZ = pz + radius;
        int minCx = cell(minX);
        int maxCx = cell(maxX);
        int minCz = cell(minZ);
        int maxCz = cell(maxZ);
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!view.isFree(cx, cz)) {
                    continue;
                }
                double x0 = cx * CHUNK;
                double z0 = cz * CHUNK;
                double x1 = x0 + CHUNK;
                double z1 = z0 + CHUNK;
                if (view.isLocked(cx, cz - 1)) { // bord nord
                    addClipped(out, x0, z0, x1, z0, 0, 1, minX, maxX, minZ, maxZ);
                }
                if (view.isLocked(cx, cz + 1)) { // bord sud
                    addClipped(out, x0, z1, x1, z1, 0, -1, minX, maxX, minZ, maxZ);
                }
                if (view.isLocked(cx - 1, cz)) { // bord ouest
                    addClipped(out, x0, z0, x0, z1, 1, 0, minX, maxX, minZ, maxZ);
                }
                if (view.isLocked(cx + 1, cz)) { // bord est
                    addClipped(out, x1, z0, x1, z1, -1, 0, minX, maxX, minZ, maxZ);
                }
            }
        }
        return out;
    }

    private static void addClipped(List<Edge> out, double ax, double az, double bx, double bz, int nx, int nz,
                                   double minX, double maxX, double minZ, double maxZ) {
        if (az == bz) { // le long de X
            if (az < minZ || az > maxZ) {
                return;
            }
            double s = Math.max(Math.min(ax, bx), minX);
            double e = Math.min(Math.max(ax, bx), maxX);
            if (e - s > 1e-6) {
                out.add(new Edge(s, az, e, bz, nx, nz));
            }
        } else { // le long de Z
            if (ax < minX || ax > maxX) {
                return;
            }
            double s = Math.max(Math.min(az, bz), minZ);
            double e = Math.min(Math.max(az, bz), maxZ);
            if (e - s > 1e-6) {
                out.add(new Edge(ax, s, bx, e, nx, nz));
            }
        }
    }

    /** Distance horizontale au segment de frontière le plus proche (+∞ s'il n'y en a pas). */
    public static double distanceToNearest(double px, double pz, List<Edge> edges) {
        double best = Double.POSITIVE_INFINITY;
        for (Edge e : edges) {
            best = Math.min(best, e.distanceTo(px, pz));
        }
        return best;
    }

    // ════════════════════════════════════════════════════════════
    //  /lueur : chunk de Brume visé
    // ════════════════════════════════════════════════════════════

    /**
     * Premier chunk de Brume rencontré en partant de (px, pz) dans la direction du regard
     * (yaw Minecraft : 0 = sud, 90 = ouest, 180 = nord, -90 = est), jusqu'à {@code maxChunks} chunks.
     *
     * @return {cx, cz} du chunk visé s'il est libérable (frontière), sinon null
     */
    public static int[] aimedFrontier(double px, double pz, float yaw, int maxChunks, ChunkView view) {
        double rad = Math.toRadians(yaw);
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        double len = Math.max(1, maxChunks) * CHUNK;
        long[] cells = pathCells(px, pz, px + dx * len, pz + dz * len, maxChunks * 2 + 4);
        for (long c : cells) {
            int cx = ChunkKey.x(c);
            int cz = ChunkKey.z(c);
            if (view.isLocked(cx, cz)) {
                return view.isFrontier(cx, cz) ? new int[]{cx, cz} : null;
            }
        }
        return null;
    }

    /** Distance horizontale d'un point au chunk (0 si le point est dedans). */
    public static double distanceToChunk(double px, double pz, int cx, int cz) {
        double ddx = px - clamp(px, cx * CHUNK, cx * CHUNK + CHUNK);
        double ddz = pz - clamp(pz, cz * CHUNK, cz * CHUNK + CHUNK);
        return Math.sqrt(ddx * ddx + ddz * ddz);
    }

    static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
