package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce qui est commun aux cartes du Sky Wars (logique pure) : la place des îles en cercle, les cages, les coffres
 * notés au passage, et quelques pièces de décor (arbres, lampadaires, rochers flottants).
 */
final class Assemblage {

    final Maquette m = new Maquette();
    final Pinceau p = new Pinceau(m);
    final Bruit b;
    final List<PlanSkyWars.IleDepart> iles = new ArrayList<>();
    final List<PlanSkyWars.Coffre> coffres = new ArrayList<>();
    final List<PlanSkyWars.Peinture> peintures = new ArrayList<>();

    Assemblage(long graine) {
        this.b = new Bruit(graine);
    }

    /** Le centre de l'île n° i sur n, en cercle de rayon r (la première au sud), décalée de {@code decalage} radians. */
    static double[] place(int i, int n, double r, double decalage) {
        double a = Math.PI / 2 + 2 * Math.PI * i / n + decalage;
        return new double[]{Math.round(Math.cos(a) * r), Math.round(Math.sin(a) * r), a};
    }

    /** Le lacet de Minecraft d'un regard de (x, z) vers (versX, versZ). */
    static float lacet(double x, double z, double versX, double versZ) {
        return (float) Math.toDegrees(Math.atan2(-(versX - x), versZ - z));
    }

    /** Un repère posé au milieu de l'île (x, sol, z), l'avant tourné vers le centre de la carte. */
    Rep repere(int x, int sol, int z) {
        return new Rep(m, x, sol, z, Rep.vers(-x, -z));
    }

    /** Pose un coffre et le note. */
    void coffre(int x, int y, int z, String face, Butin.Sorte sorte, int ile) {
        m.poser(x, y, z, Socle.coffre(face));
        coffres.add(new PlanSkyWars.Coffre(x, y, z, sorte, ile));
    }

    /** Un coffre posé dans un repère, tourné vers {@code dir} (0 avant, 1 droite, 2 arrière, 3 gauche). */
    void coffre(Rep r, int u, int y, int v, int dir, Butin.Sorte sorte, int ile) {
        int[] w = r.monde(u, y, v);
        coffre(w[0], w[1], w[2], r.cardinal(dir), sorte, ile);
    }

    /**
     * Note une île de départ : ses deux places de cage au-dessus du milieu (la deuxième à 3 blocs sur la droite),
     * tournées vers le centre.
     */
    PlanSkyWars.IleDepart depart(int numero, Rep r) {
        List<PlanArene.Point> cages = new ArrayList<>();
        float yaw = lacet(r.ox() + 0.5, r.oz() + 0.5, 0.5, 0.5);
        for (int u : new int[]{0, 3}) {
            int[] w = r.monde(u, 1 + PlanSkyWars.HAUTEUR_CAGE, 0);
            cages.add(new PlanArene.Point(w[0] + 0.5, w[1], w[2] + 0.5, yaw, 0f));
        }
        PlanSkyWars.IleDepart ile = new PlanSkyWars.IleDepart(numero, r.ox() + 0.5, r.oz() + 0.5, cages);
        iles.add(ile);
        return ile;
    }

    /**
     * Un bloc de l'île de départ n° {@code ile} repeint à la couleur du groupe qui l'occupe : dessiné ici avec la
     * couleur {@code defaut} (pour une île vide), noté pour la partie.
     *
     * @param modele l'état, avec {@code {c}} pour la couleur et les repères du {@link Rep} ({@code {avant}}…)
     */
    void peindre(Rep r, int ile, int u, int y, int v, String modele, String defaut) {
        String e = r.etat(modele);
        r.poser(u, y, v, e.replace("{c}", defaut));
        int[] w = r.monde(u, y, v);
        peintures.add(new PlanSkyWars.Peinture(ile, w[0], w[1], w[2], e));
    }

    /**
     * Rien de plus haut qu'un demi-bloc (herbes, fleurs, champignons, racines) autour des deux cages, à 3 blocs près, ni
     * dans le couloir qui part vers le centre : la vue reste dégagée au départ.
     */
    void degager(Rep r) {
        for (int u = -4; u <= 7; u++) {
            for (int v = -4; v <= 16; v++) {
                boolean couloir = v > 4 && (u < -2 || u > 5);
                if (couloir) {
                    continue;
                }
                for (int y = 1; y <= 3; y++) {
                    String id = r.lire(u, y, v);
                    // la neige en couches reste (pas plus haute qu'un demi-bloc) : seules les plantes partent
                    if (id != null && Socle.plante(id) && !id.endsWith(":snow") && !id.equals("snow")) {
                        r.poser(u, y, v, null);
                    }
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Pièces de décor
    // ════════════════════════════════════════════════════════════

    /** Un petit chêne (tronc et boule de feuilles), posé sur le sol en (x, y, z). */
    void chene(int x, int y, int z, int h, String bois, String feuilles) {
        p.colonne(x, z, y + 1, y + h, Etats.axe(bois + "_log", 'y'));
        p.boule(x, y + h + 1, z, 2.4, 1.8, 2.4, Etats.feuilles(feuilles), true);
        p.boule(x, y + h - 1, z, 2.0, 1.0, 2.0, Etats.feuilles(feuilles), true);
        // un peu de feuilles qui pendent
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (m.est(x + dx, y + h - 1, z + dz, feuilles) && m.vide(x + dx, y + h - 2, z + dz)
                        && b.hasard(x + dx, y, z + dz) < 0.3) {
                    m.poser(x + dx, y + h - 2, z + dz, Etats.feuilles(feuilles));
                }
            }
        }
    }

    /** Un sapin (cônes de feuilles), enneigé ou non. */
    void sapin(int x, int y, int z, int h, boolean neige) {
        p.colonne(x, z, y + 1, y + h, Etats.axe("spruce_log", 'y'));
        String f = Etats.feuilles("spruce_leaves");
        for (int k = 2; k <= h + 1; k++) {
            int yy = y + k;
            double r = Math.max(0.6, (h + 1 - k) * 0.45 + ((k % 2 == 0) ? 0.6 : 0));
            int ir = (int) Math.ceil(r);
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    if (dx * dx + dz * dz <= r * r + 0.3) {
                        m.poserSiVide(x + dx, yy, z + dz, f);
                    }
                }
            }
        }
        m.poserSiVide(x, y + h + 2, z, f);
        if (neige) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    for (int yy = y + h + 2; yy >= y + 2; yy--) {
                        if (m.est(x + dx, yy, z + dz, "spruce_leaves")) {
                            if (m.vide(x + dx, yy + 1, z + dz) && b.hasard(x + dx, yy, z + dz) < 0.7) {
                                m.poser(x + dx, yy + 1, z + dz, "snow[layers=1]");
                            }
                            break;
                        }
                    }
                }
            }
        }
    }

    /** Un lampadaire (poteau de barrière et lanterne). */
    void lampadaire(int x, int y, int z, int h, String bois) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, bois + "_fence");
        }
        m.poser(x, y + h + 1, z, Etats.lanterne("lantern", false));
    }

    /** Un rocher flottant de décor (petite île sans rien dessus). */
    void rocher(Socle.Theme t, double x, double z, int y, double rayon) {
        Socle.ile(m, b, t, x, z, rayon, 0.8, y, 0, 1.2, 9, 1.6);
    }

    /** Des fleurs et des herbes sur l'herbe d'une zone (x1..x2, z1..z2), au-dessus de {@code y}. */
    void fleurir(int x1, int z1, int x2, int z2, int yBas, int yHaut, double fleurs, double herbes) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                int y = Socle.dessus(m, x, z, yBas, yHaut);
                if (y >= yBas) {
                    fr.leqg.minijeux.monde.maquette.Decor.fleurir(m, b, x, y, z, fleurs, herbes);
                }
            }
        }
    }

    /** La carte finie. */
    PlanSkyWars fin(CarteSkyWars carte, int sol, long heure, int centre, double rayonDeparts) {
        m.relier();
        double ry = rayonDeparts + 12;
        PlanArene.Point spect = new PlanArene.Point(0.5, sol + 34, ry + 0.5, 180f, 38f);
        return new PlanSkyWars(carte, m, iles, coffres, spect, sol, heure, centre, peintures);
    }
}
