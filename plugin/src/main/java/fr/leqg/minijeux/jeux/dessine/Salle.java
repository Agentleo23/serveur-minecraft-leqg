package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Le squelette commun des salles (logique pure) : la coque, le tableau et sa lumière, la scène du dessinateur, les
 * gradins (droits ou en arc de cercle), les places et les zones. Chaque carte habille ce squelette à sa façon.
 *
 * <p>Repères : le tableau est au nord, ses blocs en z = 0, de x = -16 à 15 et de y = 68 à 85 ; le sol de la salle est
 * en y = 64 (on marche en 65) ; la scène va de z = 1 à 13 ; une rambarde en z = 15 ; les gradins commencent en
 * z = 16 : six rangs de deux blocs de profondeur, chacun un bloc plus haut que le précédent, puis un couloir.</p>
 *
 * <p>Lumière du tableau : des blocs de lumière invisibles (niveau 15) juste devant toute la face peinte, et rien qui
 * dépasse devant le tableau à moins de deux blocs de son bord (l'occlusion ambiante de Minecraft ferait des ombres
 * sur les cases du bord).</p>
 */
final class Salle {

    static final int SOL = 64;
    static final int X0 = -16;
    static final int Y0 = 68;
    static final int Z = 0;
    static final int X1 = X0 + PlanDessine.LARGEUR - 1;
    static final int Y1 = Y0 + PlanDessine.HAUTEUR - 1;
    /** Premier rang des gradins, et nombre de rangs. */
    static final int Z_GRADINS = 16;
    static final int RANGS = 6;
    /** La rambarde entre la scène et les gradins. */
    static final int Z_RAMBARDE = 15;
    /** Le centre des arcs des gradins en arc de cercle (le pied du tableau). */
    static final double CX = 0.0;
    static final double CZ = 1.0;

    final Maquette m = new Maquette();
    final Pinceau p = new Pinceau(m);
    final Bruit b;
    /** L'intérieur de la salle (murs exclus). */
    final int xMin;
    final int xMax;
    final int zFond;
    final int plafond;
    final boolean courbe;
    final List<PlanArene.Point> places = new ArrayList<>();

    /**
     * @param demiLargeur l'intérieur va de x = -demiLargeur à demiLargeur - 1
     * @param zFond       le mur du fond (sud)
     * @param plafond     le y du plafond
     * @param courbe      gradins en arc de cercle (sinon droits)
     */
    Salle(long graine, int demiLargeur, int zFond, int plafond, boolean courbe) {
        this.b = new Bruit(graine);
        this.xMin = -demiLargeur;
        this.xMax = demiLargeur - 1;
        this.zFond = zFond;
        this.plafond = plafond;
        this.courbe = courbe;
    }

    static String lumiere(int niveau) {
        return "light[level=" + Math.max(0, Math.min(15, niveau)) + ",waterlogged=false]";
    }

    // ════════════════════════════════════════════════════════════
    //  Coque
    // ════════════════════════════════════════════════════════════

    /** Sol, murs et plafond (pleins) ; les cartes les habillent ensuite. */
    void coque(String sol, String mur, String plafondBloc) {
        p.boite(xMin - 1, SOL - 1, -1, xMax + 1, SOL, zFond, sol);
        p.boite(xMin - 1, SOL - 1, -2, xMax + 1, plafond, -1, mur);
        p.boite(xMin - 1, SOL - 1, zFond, xMax + 1, plafond, zFond, mur);
        p.boite(xMin - 1, SOL - 1, -2, xMin - 1, plafond, zFond, mur);
        p.boite(xMax + 1, SOL - 1, -2, xMax + 1, plafond, zFond, mur);
        p.boite(xMin - 1, plafond, -2, xMax + 1, plafond, zFond, plafondBloc);
    }

    /** Le tableau blanc et sa lumière (niveau 15 juste devant chaque case). */
    void tableau() {
        p.boite(X0, Y0, Z, X1, Y1, Z, Couleur.FOND.bloc());
        for (int x = X0; x <= X1; x++) {
            for (int y = Y0; y <= Y1; y++) {
                m.poser(x, y, Z + 1, lumiere(15));
            }
        }
    }

    /** Ce bloc devant le tableau ferait-il une ombre sur une case (moins de deux blocs du bord, juste devant) ? */
    static boolean ombreSurLeTableau(int x, int y, int z) {
        return z == Z + 1 && x >= X0 - 1 && x <= X1 + 1 && y >= Y0 - 1 && y <= Y1 + 1;
    }

    /** Des lumières invisibles régulières dans l'air de la salle (là où il n'y a rien). */
    void lumiereAmbiante(int niveau, int pas, int y) {
        for (int x = xMin + 2; x <= xMax - 2; x += pas) {
            for (int z = 3; z < zFond - 1; z += pas) {
                if (m.vide(x, y, z)) {
                    m.poser(x, y, z, lumiere(niveau));
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Gradins
    // ════════════════════════════════════════════════════════════

    /** Ce qu'une carte pose sur les gradins. */
    interface Habillage {
        /** La marche (bloc plein) du rang {@code rang} en (x, y, z). */
        String marche(int x, int y, int z, int rang);

        /** La contremarche, sous la marche (bloc plein, vu de face). */
        String contremarche(int x, int y, int z, int rang);

        /** Le siège (moitié arrière du rang), un escalier dos au fond ; null : rien (passage). */
        String siege(int x, int z, int rang);

        /** Ce qu'on pose sur la moitié avant (tapis, pupitre…) ; null : rien. */
        String avant(int x, int z, int rang);

        /** Une allée (pas de siège, des demi-marches pour monter sans sauter) ? */
        boolean allee(int x, int z);

        /** La demi-marche des allées (une dalle du bas). */
        String dalleAllee(int rang);

        /** Les places des joueurs sont-elles sur les sièges (moitié arrière) plutôt que devant ? */
        default boolean placeSurSiege() {
            return false;
        }
    }

    /** Le rang des gradins à cette place (0 à {@link #RANGS} - 1, ou RANGS pour le couloir du haut ; -1 : pas de gradin). */
    int rang(int x, int z) {
        if (z < Z_GRADINS || z >= zFond || x < xMin || x > xMax) {
            return -1;
        }
        double d = courbe ? Math.hypot(x + 0.5 - CX, z + 0.5 - CZ) - (Z_GRADINS - CZ) : z - Z_GRADINS;
        if (d < 0) {
            return -1;
        }
        int r = (int) Math.floor(d / 2);
        return Math.min(r, RANGS);
    }

    /** La moitié arrière du rang (le siège) ? */
    boolean arriere(int x, int z) {
        double d = courbe ? Math.hypot(x + 0.5 - CX, z + 0.5 - CZ) - (Z_GRADINS - CZ) : z - Z_GRADINS;
        return Math.floorMod((int) Math.floor(d), 2) == 1;
    }

    /** Le y de la marche du rang (on s'y tient en y + 1). */
    static int yMarche(int rang) {
        return SOL + 1 + rang;
    }

    void gradins(Habillage h) {
        for (int x = xMin; x <= xMax; x++) {
            for (int z = Z_GRADINS - 1; z < zFond; z++) {
                int r = rang(x, z);
                if (r < 0) {
                    continue;
                }
                int y = yMarche(r);
                for (int yy = SOL + 1; yy < y; yy++) {
                    m.poser(x, yy, z, h.contremarche(x, yy, z, r));
                }
                m.poser(x, y, z, h.marche(x, y, z, r));
                if (r >= RANGS) {
                    continue; // le couloir du haut
                }
                boolean arr = arriere(x, z);
                if (h.allee(x, z)) {
                    if (arr) {
                        m.poser(x, y + 1, z, h.dalleAllee(r));
                    }
                    continue;
                }
                String s = arr ? h.siege(x, z, r) : h.avant(x, z, r);
                if (s != null) {
                    m.poser(x, y + 1, z, s);
                }
            }
        }
    }

    /** La rambarde entre la scène et les gradins (un muret ou une barrière), et des barrières invisibles au-dessus. */
    void rambarde(String bloc) {
        for (int x = xMin; x <= xMax; x++) {
            m.poser(x, SOL + 1, Z_RAMBARDE, bloc);
            for (int y = SOL + 2; y <= SOL + 4; y++) {
                m.poser(x, y, Z_RAMBARDE, "barrier");
            }
        }
    }

    /**
     * Les places des joueurs : sur la moitié avant de chaque rang, tournées vers le centre du tableau, à deux blocs
     * l'une de l'autre ; les meilleures (rangs 3 et 4, au centre) d'abord.
     */
    void places(Habillage h) {
        List<double[]> c = new ArrayList<>();
        for (int x = xMin + 2; x <= xMax - 2; x += 2) {
            for (int z = Z_GRADINS; z < zFond; z++) {
                int r = rang(x, z);
                boolean surSiege = h.placeSurSiege();
                if (r < 0 || r >= RANGS || arriere(x, z) != surSiege || h.allee(x, z) || h.allee(x + 1, z)
                        || h.allee(x - 1, z)) {
                    continue;
                }
                // une seule place par rang et par colonne
                if (rang(x, z - 1) == r && arriere(x, z - 1) == surSiege) {
                    continue;
                }
                if (Math.abs(x) > 18) {
                    continue;
                }
                // les rangs 3 et 4 d'abord : de là, le tableau tient dans l'écran sans passer sous le tableau de droite
                double score = Math.abs(x + 0.5) * 0.7 + Math.abs(r - 3.5) * 3;
                c.add(new double[]{x, z, r, score});
            }
        }
        c.sort(Comparator.comparingDouble(a -> a[3]));
        for (double[] a : c) {
            int x = (int) a[0];
            int z = (int) a[1];
            int r = (int) a[2];
            double px = x + 0.5;
            double pz = z + 0.5;
            double y = yMarche(r) + (h.placeSurSiege() ? 1.5 : 1);
            places.add(new PlanArene.Point(px, y, pz, yaw(px, pz), pitch(px, y + 1.62, pz)));
        }
    }

    /** Le regard vers le centre du tableau depuis ce point. */
    static float yaw(double x, double z) {
        double cx = (X0 + X1 + 1) / 2.0;
        return (float) Math.toDegrees(Math.atan2(-(cx - x), Z + 1 - z));
    }

    static float pitch(double x, double yEye, double z) {
        double cx = (X0 + X1 + 1) / 2.0;
        double cy = (Y0 + Y1 + 1) / 2.0;
        double dh = Math.hypot(cx - x, Z + 1 - z);
        return (float) -Math.toDegrees(Math.atan2(cy - yEye, dh));
    }

    // ════════════════════════════════════════════════════════════
    //  Le plan
    // ════════════════════════════════════════════════════════════

    PlanDessine plan(CarteDessine carte, long heure, PlanArene.Point spectateurs) {
        m.relier();
        PlanArene.Point dessinateur = new PlanArene.Point(0.5, SOL + 1, 13.5, 180f, -25f);
        PlanDessine.Boite scene = new PlanDessine.Boite(X0 + 1, SOL + 1, 4, X1 - 1, SOL + 6, Z_RAMBARDE - 1);
        PlanDessine.Boite gradins = new PlanDessine.Boite(xMin, SOL + 1, Z_GRADINS, xMax, plafond - 1, zFond - 1);
        PlanDessine.Boite salle = new PlanDessine.Boite(xMin, SOL + 1, 1, xMax, plafond - 1, zFond - 1);
        List<PlanArene.Point> podium = List.of(
                new PlanArene.Point(0.5, SOL + 4, 8.5, 0f, 10f),
                new PlanArene.Point(-3.5, SOL + 3, 8.5, 0f, 10f),
                new PlanArene.Point(4.5, SOL + 2, 8.5, 0f, 10f));
        return new PlanDessine(carte, m, X0, Y0, Z, dessinateur, scene, places, gradins, spectateurs, salle, heure,
                podium);
    }
}
