package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que les trois cartes du TNT Run ont en commun (logique pure, testée) : la hauteur des étages, leur taille selon le
 * nombre de joueurs, et la colonne de jeu. Chaque carte dessine d'abord son décor, puis {@link #poser} vide la colonne
 * de jeu (les étages et deux blocs autour, sur toute la hauteur du jeu) et y pose les étages, leur TNT, des lumières
 * invisibles entre deux étages et un mur invisible (barrière) tout autour : on ne peut rien atteindre d'autre que le
 * sable, et rien d'autre ne peut servir de cachette.
 */
public final class Plateaux {

    /** Hauteur du dessus de l'étage du bas. */
    public static final int Y_BAS = 100;
    /** Blocs entre deux étages (on tombe de sept blocs ; pas de dégâts de chute aux mini-jeux). */
    public static final int ECART = 8;
    /** Éliminé quand les pieds passent sous le dessus de l'étage du bas moins ce nombre. */
    public static final int SOUS_LE_BAS = 5;
    /** Le mur invisible monte jusqu'à ce nombre de blocs au-dessus de l'étage du haut (hors de portée d'un double saut). */
    public static final int MUR_AU_DESSUS = 11;
    /** Écart entre deux lumières invisibles. */
    static final int LUMIERE_PAS = 5;
    /** Le mur invisible part d'ici sous l'étage du bas. */
    static final int MUR_SOUS = 7;

    /** Le dessus de chaque colonne d'un étage (motif, nuances…). */
    @FunctionalInterface
    public interface Motif {
        String dessus(int x, int z);
    }

    private Plateaux() {
    }

    /** Rayon des étages : plus de place quand on est plus nombreux (le sol disparaît vite). */
    public static int rayon(int joueurs) {
        int j = Math.max(1, joueurs);
        return Math.max(11, Math.min(20, 10 + (int) Math.round(j * 0.7)));
    }

    /** Hauteur du dessus de l'étage {@code i} (0 = celui du bas). */
    public static int hauteur(int i) {
        return Y_BAS + i * ECART;
    }

    /** Les colonnes de tous les étages réunis. */
    public static Masque union(List<Etage> etages) {
        int b = 0;
        for (Etage e : etages) {
            b = Math.max(b, e.masque().borne());
        }
        Masque u = new Masque(b);
        for (Etage e : etages) {
            e.masque().pourChaque((x, z) -> u.mettre(x, z, true));
        }
        return u;
    }

    /** Les colonnes du mur invisible : hors des étages, collées à une colonne d'un étage (en diagonale aussi). */
    public static Masque mur(Masque union) {
        Masque m = new Masque(union.borne() + 1);
        for (int x = -union.borne() - 1; x <= union.borne() + 1; x++) {
            for (int z = -union.borne() - 1; z <= union.borne() + 1; z++) {
                if (union.contient(x, z)) {
                    continue;
                }
                boolean colle = false;
                for (int dx = -1; dx <= 1 && !colle; dx++) {
                    for (int dz = -1; dz <= 1 && !colle; dz++) {
                        colle = union.contient(x + dx, z + dz);
                    }
                }
                if (colle) {
                    m.mettre(x, z, true);
                }
            }
        }
        return m;
    }

    /** Une colonne est-elle dans la colonne de jeu ou à moins de {@code marge} blocs (le décor n'y va pas) ? */
    public static boolean pres(Masque union, int x, int z, int marge) {
        for (int dx = -marge; dx <= marge; dx++) {
            for (int dz = -marge; dz <= marge; dz++) {
                if (union.contient(x + dx, z + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Bas et haut (inclus) de la colonne de jeu, vidée de tout décor. */
    public static int bas(List<Etage> etages) {
        return etages.getFirst().y() - MUR_SOUS;
    }

    public static int haut(List<Etage> etages) {
        return etages.getLast().y() + MUR_AU_DESSUS;
    }

    /**
     * Vide la colonne de jeu (étages et deux blocs autour) puis y pose les étages et leur TNT, le mur invisible et des
     * lumières invisibles entre deux étages (et au-dessus de l'étage du haut si {@code lumiereEnHaut} : sous terre).
     *
     * @param motifs le dessus de chaque étage, du bas vers le haut
     */
    public static void poser(Maquette m, List<Etage> etages, List<Motif> motifs, boolean lumiereEnHaut) {
        Masque union = union(etages);
        Masque mur = mur(union);
        int yb = bas(etages);
        int yh = haut(etages);
        int b = union.borne() + 3;
        for (int x = -b; x <= b; x++) {
            for (int z = -b; z <= b; z++) {
                if (pres(union, x, z, 2)) {
                    for (int y = yb; y <= yh; y++) {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        for (int i = 0; i < etages.size(); i++) {
            Etage e = etages.get(i);
            Motif motif = motifs.get(i);
            e.masque().pourChaque((x, z) -> {
                m.poser(x, e.y(), z, motif.dessus(x, z));
                m.poser(x, e.y() - 1, z, "tnt[unstable=false]");
            });
        }
        mur.pourChaque((x, z) -> {
            for (int y = yb; y <= yh; y++) {
                m.poser(x, y, z, "barrier");
            }
        });
        // des lumières invisibles à mi-hauteur entre deux étages : le dessous de chaque étage n'est jamais noir
        List<Integer> hauteurs = new ArrayList<>();
        for (int i = 0; i + 1 < etages.size(); i++) {
            hauteurs.add(etages.get(i).y() + ECART / 2);
        }
        if (lumiereEnHaut) {
            hauteurs.add(etages.getLast().y() + 4);
        }
        hauteurs.add(etages.getFirst().y() - 3);
        for (int y : hauteurs) {
            union.pourChaque((x, z) -> {
                if (Math.floorMod(x, LUMIERE_PAS) == 0 && Math.floorMod(z, LUMIERE_PAS) == 0 && m.vide(x, y, z)) {
                    m.poser(x, y, z, "light[level=15]");
                }
            });
        }
    }

    /**
     * Les points de départ sur l'étage du haut : en cercle, face au centre, toujours sur une colonne de l'étage (le
     * cercle se resserre là où l'étage est plus étroit).
     */
    public static List<PlanArene.Point> apparitions(Etage haut, int joueurs, int rayon) {
        int n = Math.max(1, joueurs);
        List<PlanArene.Point> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n + 0.3;
            int px = 0;
            int pz = 0;
            for (double r = rayon * 0.6; r >= 0; r -= 0.5) {
                int x = (int) Math.floor(Math.cos(a) * r);
                int z = (int) Math.floor(Math.sin(a) * r);
                if (haut.contient(x, z) && haut.contient(x + 1, z) && haut.contient(x - 1, z)
                        && haut.contient(x, z + 1) && haut.contient(x, z - 1)) {
                    px = x;
                    pz = z;
                    break;
                }
            }
            double x = px + 0.5;
            double z = pz + 0.5;
            float yaw = (float) Math.toDegrees(Math.atan2(-(0.5 - x), 0.5 - z)); // face au centre
            out.add(new PlanArene.Point(x, haut.y() + 1, z, yaw, 15f));
        }
        return out;
    }
}
