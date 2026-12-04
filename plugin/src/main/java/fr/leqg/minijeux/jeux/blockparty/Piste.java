package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que les trois cartes du Block Party ont en commun (logique pure, testée) : la hauteur de la piste, sa taille selon
 * le nombre de joueurs, et la colonne de jeu. Chaque carte dessine d'abord son décor (en laissant libre la zone de la
 * piste, {@link #ZONE}), puis {@link #poser} y pose la piste de la première manche, vide la fosse dessous (on y tombe :
 * éliminé), entoure la piste d'un mur invisible (barrière) et l'éclaire de lumières invisibles.
 */
public final class Piste {

    /** Hauteur des blocs de la piste. */
    public static final int SOL = 80;
    /** Demi-côté de la zone gardée libre par le décor autour du centre (la plus grande piste et son bord). */
    public static final int ZONE = 19;
    /** Le mur invisible monte jusqu'à ce nombre de blocs au-dessus de la piste (hors de portée d'un double saut). */
    public static final int MUR = 10;
    /** La fosse sous la piste : vide sur cette profondeur (on est éliminé bien avant d'en toucher le fond). */
    public static final int FOSSE = 6;
    /** Écart entre deux lumières invisibles au-dessus de la piste. */
    static final int LUMIERE_PAS = 3;
    /** Hauteur des lumières invisibles au-dessus de la piste. */
    static final int LUMIERE_HAUT = 2;

    private Piste() {
    }

    /** Côté de la piste : plus de place quand on est plus nombreux. */
    public static int cote(int joueurs) {
        if (joueurs <= 4) {
            return 24;
        }
        if (joueurs <= 8) {
            return 28;
        }
        return 32;
    }

    /** Un bloc du mur invisible (autour de la piste de ce côté) ? */
    public static boolean mur(int cote, int x, int z) {
        int a = -cote / 2 - 1;
        int b = cote / 2;
        boolean dansX = x >= a && x <= b;
        boolean dansZ = z >= a && z <= b;
        return (dansX && (z == a || z == b)) || (dansZ && (x == a || x == b));
    }

    /** Dans la piste (colonne) ? */
    public static boolean dedans(int cote, int x, int z) {
        int a = -cote / 2;
        return x >= a && x < a + cote && z >= a && z < a + cote;
    }

    /** Dans la zone gardée libre (piste et son bord) ? */
    public static boolean zone(int x, int z) {
        return x >= -ZONE && x < ZONE && z >= -ZONE && z < ZONE;
    }

    /**
     * Pose la piste de la première manche, vide la colonne de jeu et la fosse, pose le mur invisible et les lumières
     * invisibles. Les blocs du bord (dans la zone, hors de la piste, à la hauteur du sol) déjà dessinés par la carte
     * sont gardés ; les autres reçoivent {@code bord}.
     */
    public static void poser(Maquette m, int cote, Danse.Manche premiere, String bord) {
        int a = -cote / 2;
        for (int x = -ZONE; x < ZONE; x++) {
            for (int z = -ZONE; z < ZONE; z++) {
                boolean in = dedans(cote, x, z);
                for (int y = SOL + 1; y <= SOL + MUR; y++) {
                    m.effacer(x, y, z);
                }
                if (in) {
                    for (int y = SOL - FOSSE; y < SOL; y++) {
                        m.effacer(x, y, z);
                    }
                    m.poser(x, SOL, z, premiere.a(x - a, z - a).bloc(premiere.matiere()));
                } else if (m.vide(x, SOL, z)) {
                    m.poser(x, SOL, z, bord);
                }
                if (mur(cote, x, z)) {
                    for (int y = SOL - FOSSE; y <= SOL + MUR; y++) {
                        if (y != SOL) {
                            m.poser(x, y, z, "barrier");
                        }
                    }
                }
            }
        }
        for (int x = a + 1; x < a + cote; x += LUMIERE_PAS) {
            for (int z = a + 1; z < a + cote; z += LUMIERE_PAS) {
                m.poser(x, SOL + LUMIERE_HAUT, z, "light[level=15,waterlogged=false]");
            }
        }
    }

    /** Les points de départ : en rond sur la piste, face au centre. */
    public static List<PlanArene.Point> apparitions(int cote, int joueurs) {
        int n = Math.max(1, Math.min(ReglagesBlockParty.JOUEURS_MAX, joueurs));
        double r = (cote / 2.0 - 3) * 0.8;
        List<PlanArene.Point> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double ang = 2 * Math.PI * i / n + Math.PI / 4;
            double x = Math.floor(Math.cos(ang) * r) + 0.5;
            double z = Math.floor(Math.sin(ang) * r) + 0.5;
            float yaw = (float) Math.toDegrees(Math.atan2(x, -z));
            out.add(new PlanArene.Point(x, SOL + 1, z, yaw, 5f));
        }
        return out;
    }

    /** La moitié de la largeur d'un joueur (sa boîte fait 0,6 bloc de côté). */
    static final double DEMI_LARGEUR = 0.3;
    /**
     * Pieds sous cette hauteur et rien sous lui : le joueur ne saute pas (un saut l'emmène plus haut dès le premier
     * tick), il tombe dans le trou ou flotte au ras du sol (client trafiqué, ou serveur qui rame).
     */
    static final double RAS_DU_SOL = SOL + 1.25;
    /** Pieds sous cette hauteur : il est déjà dans l'épaisseur de la piste (le sol revenu l'enfermerait). */
    static final double DANS_LE_SOL = SOL + 0.9;

    /** Un bloc de la piste est-il là (x, z : ses coordonnées dans le monde) ? */
    @FunctionalInterface
    public interface Plein {
        boolean a(int x, int z);
    }

    /** Au moins un carré de la piste sous la boîte d'un joueur dont les pieds sont en (x, z) ? */
    public static boolean porte(double x, double z, Plein plein) {
        double e = DEMI_LARGEUR - 1e-3; // une boîte qui touche seulement le bord d'un carré n'est pas portée par lui
        for (double dx : new double[]{-e, e}) {
            for (double dz : new double[]{-e, e}) {
                if (plein.a((int) Math.floor(x + dx), (int) Math.floor(z + dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Sans appui et les pieds à cette hauteur : il ne saute pas, il tombe (ou flotte au ras du sol). */
    public static boolean auRasDuSol(double y) {
        return y < RAS_DU_SOL;
    }

    /** Les pieds dans l'épaisseur de la piste (sous son dessus). */
    public static boolean dansLeSol(double y) {
        return y < DANS_LE_SOL;
    }

    /** Le regard de (x, z) vers (tx, tz) : l'angle de Minecraft (0 : vers le sud, 90 : vers l'ouest). */
    public static float regard(double x, double z, double tx, double tz) {
        return (float) Math.toDegrees(Math.atan2(-(tx - x), tz - z));
    }
}
