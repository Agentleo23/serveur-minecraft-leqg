package fr.leqg.minijeux.jeux.spleef;

import fr.leqg.minijeux.monde.Dessin;
import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.SplittableRandom;

/**
 * L'arène du Spleef (logique pure, testée) : une tour ronde aux murs de verre, avec un ou plusieurs étages de neige
 * l'un au-dessus de l'autre ({@link #ECART} blocs entre deux étages) et, tout en bas, un filet de verre qui rattrape
 * ceux qui tombent (ni vide ni lave : on est éliminé en y arrivant, sans se faire mal). Des blocs de lumière
 * invisibles éclairent le dessous des étages. Seuls les blocs de neige des étages se cassent.
 */
public final class DessinSpleef implements Dessin {

    /** Hauteur de l'étage du bas. */
    static final int SOL_BAS = 64;
    /** Blocs entre deux étages (on tombe de 7 blocs : pas de dégâts de chute aux mini-jeux). */
    static final int ECART = 8;
    /** Le filet du fond, sous l'étage du bas. */
    static final int FILET = SOL_BAS - 8;
    /** Hauteur des murs au-dessus de l'étage du haut (on ne peut pas sauter par-dessus). */
    static final int MUR_AU_DESSUS = 5;
    /** Écart entre deux blocs de lumière. */
    static final int LUMIERE_PAS = 5;
    /** Les couleurs possibles des murs (une par partie, d'après la graine). */
    static final List<Material> MURS = List.of(Material.LIGHT_BLUE_STAINED_GLASS, Material.CYAN_STAINED_GLASS,
            Material.WHITE_STAINED_GLASS, Material.PURPLE_STAINED_GLASS);

    private final int rayon;
    private final int etages;
    private final Material mur;

    /**
     * @param rayon  rayon des étages (blocs)
     * @param etages nombre d'étages de neige (1 à 4)
     * @param mur    le verre des murs
     */
    public DessinSpleef(int rayon, int etages, Material mur) {
        if (rayon < 3 || etages < 1 || etages > 4) {
            throw new IllegalArgumentException("rayon " + rayon + ", étages " + etages);
        }
        this.rayon = rayon;
        this.etages = etages;
        this.mur = mur;
    }

    /** L'arène d'une partie : taille selon le nombre de joueurs, couleur des murs selon la graine. */
    public static DessinSpleef pour(long graine, int joueurs, int etages) {
        Material mur = MURS.get(new SplittableRandom(graine).nextInt(MURS.size()));
        return new DessinSpleef(rayonPour(joueurs), etages, mur);
    }

    /** Rayon des étages : plus de place quand on est plus nombreux. */
    static int rayonPour(int joueurs) {
        if (joueurs <= 2) {
            return 9;
        }
        if (joueurs <= 4) {
            return 11;
        }
        if (joueurs <= 6) {
            return 13;
        }
        return 15;
    }

    public int rayon() {
        return rayon;
    }

    public int etages() {
        return etages;
    }

    public Material mur() {
        return mur;
    }

    /** Hauteur de l'étage {@code i} (0 = celui du bas). */
    public int hauteurEtage(int i) {
        return SOL_BAS + i * ECART;
    }

    /** Hauteur de l'étage du haut (là où commence chaque manche). */
    public int etageDuHaut() {
        return hauteurEtage(etages - 1);
    }

    /** Numéro de l'étage à cette hauteur (0 = celui du bas), -1 s'il n'y en a pas. */
    public int etage(int y) {
        int d = y - SOL_BAS;
        if (d < 0 || d % ECART != 0 || d / ECART >= etages) {
            return -1;
        }
        return d / ECART;
    }

    /** Sous cette hauteur, un joueur est tombé tout en bas : éliminé (au-dessus du filet). */
    public int hauteurElimination() {
        return SOL_BAS - 4;
    }

    private boolean dansLeRond(int x, int z) {
        return x * x + z * z <= rayon * rayon;
    }

    private boolean dansLeMur(int x, int z) {
        double d = Math.sqrt((double) x * x + (double) z * z);
        return d > rayon && d <= rayon + 1.5;
    }

    /** Un bloc de neige d'un étage (le seul bloc qui se casse, et celui qu'on remet à neuf entre deux manches). */
    public boolean neige(int x, int y, int z) {
        return etage(y) >= 0 && dansLeRond(x, z);
    }

    /** Nombre de blocs de neige d'un étage. */
    public int blocsParEtage() {
        int n = 0;
        for (int x = -rayon; x <= rayon; x++) {
            for (int z = -rayon; z <= rayon; z++) {
                if (dansLeRond(x, z)) {
                    n++;
                }
            }
        }
        return n;
    }

    @Override
    public int minX() {
        return -rayon - 2;
    }

    @Override
    public int maxX() {
        return rayon + 2;
    }

    @Override
    public int minY() {
        return FILET;
    }

    @Override
    public int maxY() {
        return etageDuHaut() + MUR_AU_DESSUS;
    }

    @Override
    public int minZ() {
        return -rayon - 2;
    }

    @Override
    public int maxZ() {
        return rayon + 2;
    }

    @Override
    public @Nullable Material bloc(int x, int y, int z) {
        if (!contient(x, y, z)) {
            return null;
        }
        if (dansLeMur(x, z)) {
            return mur;
        }
        if (!dansLeRond(x, z)) {
            return null;
        }
        if (etage(y) >= 0) {
            return Material.SNOW_BLOCK;
        }
        if (y == FILET) {
            return Material.LIGHT_BLUE_STAINED_GLASS;
        }
        // une lumière invisible à mi-hauteur sous chaque étage (le dessus de l'étage du haut est à ciel ouvert)
        boolean milieu = etage(y + ECART / 2) >= 0;
        if (milieu && Math.floorMod(x, LUMIERE_PAS) == 0 && Math.floorMod(z, LUMIERE_PAS) == 0) {
            return Material.LIGHT;
        }
        return null;
    }
}
