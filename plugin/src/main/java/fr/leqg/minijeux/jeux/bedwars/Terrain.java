package fr.leqg.minijeux.jeux.bedwars;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ce qu'on peut poser et casser sur la carte du BedWars (logique pure, testée) : seuls les blocs posés par les joueurs
 * se cassent (la carte, jamais ; les lits, à part) ; on ne pose ni trop haut, ni trop bas, ni sur les points
 * d'apparition, les générateurs et les marchands (zones protégées), ni contre la bordure du monde.
 */
public final class Terrain {

    /** Une zone protégée : un cylindre vertical. */
    public record Zone(double x, double z, double rayon, int yMin, int yMax) {
        boolean contient(int bx, int by, int bz) {
            double dx = bx + 0.5 - x;
            double dz = bz + 0.5 - z;
            return by >= yMin && by <= yMax && dx * dx + dz * dz <= rayon * rayon;
        }
    }

    /** La réponse à « puis-je poser un bloc ici ? ». */
    public enum Pose { OK, TROP_HAUT, TROP_BAS, PROTEGE, BORD }

    private final int yMin;
    private final int yMax;
    private final double centreX;
    private final double centreZ;
    private final double demiCote;
    private final List<Zone> zones;
    private final Set<Long> poses = new HashSet<>();

    /**
     * @param yMin     plus bas bloc posable
     * @param yMax     plus haut bloc posable
     * @param demiCote on ne pose pas à moins de 2 blocs de la bordure (demi-côté autour du centre)
     */
    public Terrain(int yMin, int yMax, double centreX, double centreZ, double demiCote, List<Zone> zones) {
        this.yMin = yMin;
        this.yMax = yMax;
        this.centreX = centreX;
        this.centreZ = centreZ;
        this.demiCote = demiCote;
        this.zones = List.copyOf(zones);
    }

    public Pose peutPoser(int x, int y, int z) {
        if (y > yMax) {
            return Pose.TROP_HAUT;
        }
        if (y < yMin) {
            return Pose.TROP_BAS;
        }
        if (Math.abs(x + 0.5 - centreX) > demiCote - 2 || Math.abs(z + 0.5 - centreZ) > demiCote - 2) {
            return Pose.BORD;
        }
        for (Zone zone : zones) {
            if (zone.contient(x, y, z)) {
                return Pose.PROTEGE;
            }
        }
        return Pose.OK;
    }

    /** Un joueur a posé un bloc ici. */
    public void pose(int x, int y, int z) {
        poses.add(cle(x, y, z));
    }

    /** Le bloc d'ici a été cassé (ou a explosé) : true si c'était un bloc posé. */
    public boolean retire(int x, int y, int z) {
        return poses.remove(cle(x, y, z));
    }

    /** Un bloc posé par un joueur (le seul genre de bloc qui se casse, avec les lits). */
    public boolean posee(int x, int y, int z) {
        return poses.contains(cle(x, y, z));
    }

    public int nombre() {
        return poses.size();
    }

    public int yMin() {
        return yMin;
    }

    public int yMax() {
        return yMax;
    }

    public List<Zone> zones() {
        return zones;
    }

    /** Une position en un seul nombre (x et z sur 26 bits, y sur 12). */
    public static long cle(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }
}
