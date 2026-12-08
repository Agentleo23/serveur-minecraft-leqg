package fr.leqg.minijeux.jeux.defense;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * L'atelier des cartes de la Défense du QG (logique pure) : les salles (sol, murs, plafond, lumières), les portes à
 * acheter entre deux salles, les entrées des monstres (une ouverture barricadée de planches, le chemin des monstres
 * jusqu'à leur antre), la nature autour (arbres, rochers, fleurs, collines au loin), et la fin du dessin (mur
 * invisible, liaisons, le plan). Toutes les cartes ont leur sol à {@link #SOL} (on marche en {@code SOL + 1}).
 */
final class Atelier {

    static final int SOL = 64;
    /** Hauteur d'une ouverture barricadée (de quoi laisser passer un zombie costaud) et sa largeur. */
    static final int OUV_H = 3;
    static final int OUV_L = 2;

    /** Le style d'une carte : ses matériaux. */
    record Style(String sol, String sol2, String mur, String mur2, String bas, String pilier, String plafond,
                 String planche, String planche2, String cadre, String porte, String porteHaut, String chemin,
                 String chemin2, String lumiere) {
    }

    /** Une salle en construction. */
    static final class Chantier {
        final String nom;
        final int prix;
        final Boutique.Bonus bonus;
        final int x1;
        final int z1;
        final int x2;
        final int z2;
        final int h;
        final List<PlanDefense.Boite> interieur = new ArrayList<>();
        final List<int[]> porte = new ArrayList<>();
        PlanArene.Point panneau;
        PlanArene.@Nullable Point coin;

        Chantier(String nom, int prix, Boutique.Bonus bonus, int x1, int z1, int x2, int z2, int h) {
            this.nom = nom;
            this.prix = prix;
            this.bonus = bonus;
            this.x1 = x1;
            this.z1 = z1;
            this.x2 = x2;
            this.z2 = z2;
            this.h = h;
            interieur.add(new PlanDefense.Boite(x1, SOL + 1, z1, x2, SOL + h, z2));
        }

        boolean contient(int x, int z) {
            return x >= x1 && x <= x2 && z >= z1 && z <= z2;
        }
    }

    /** Une entrée en construction. */
    record Ouverture(int salle, String nom, String face, List<int[]> planches, PlanArene.Point apparition,
                     PlanArene.Point dehors, PlanArene.Point dedans, PlanDefense.Boite trou) {
    }

    Maquette m = new Maquette();
    final Bruit b;
    final Style s;
    final List<Chantier> salles = new ArrayList<>();
    final List<Ouverture> ouvertures = new ArrayList<>();
    final List<PlanDefense.Enseigne> enseignes = new ArrayList<>();
    /** Les colonnes où ne pousse aucun décor (bâtiments, chemins). */
    private final Set<Long> reserve = new HashSet<>();
    /** Les colonnes des chemins des monstres (rien n'y dépasse jusqu'à 4 blocs de haut). */
    private final Set<Long> chemins = new HashSet<>();

    Atelier(long graine, Style s) {
        this.b = new Bruit(graine);
        this.s = s;
    }

    static long cle(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    boolean reserve(int x, int z) {
        return reserve.contains(cle(x, z));
    }

    boolean chemin(int x, int z) {
        return chemins.contains(cle(x, z));
    }

    void reserver(int x1, int z1, int x2, int z2) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                reserve.add(cle(x, z));
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le terrain
    // ════════════════════════════════════════════════════════════

    /** Un sol plat de {@code x1..x2 × z1..z2} : {@code dessus} choisi par le peintre, terre, pierre. */
    void solPlat(int x1, int z1, int x2, int z2, java.util.function.BiFunction<Integer, Integer, String> dessus,
                 String sous) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                m.poser(x, SOL, z, dessus.apply(x, z));
                m.poser(x, SOL - 1, z, sous);
                m.poser(x, SOL - 2, z, sous);
                for (int y = SOL - 6; y <= SOL - 3; y++) {
                    m.poser(x, y, z, "stone");
                }
            }
        }
    }

    /**
     * Les collines au loin, hors de la zone de jeu (de {@code limite} à {@code limite + large}) : elles montent vers
     * l'extérieur ; {@code dessus} pour le haut des colonnes, {@code roche} pour leurs flancs.
     */
    void collines(PlanDefense.Boite l, int large, double raideur, String dessus, String roche, String sous) {
        for (int x = l.x1() - large; x <= l.x2() + large; x++) {
            for (int z = l.z1() - large; z <= l.z2() + large; z++) {
                int dx = Math.max(0, Math.max(l.x1() - x, x - l.x2()));
                int dz = Math.max(0, Math.max(l.z1() - z, z - l.z2()));
                int d = Math.max(dx, dz);
                if (d == 0) {
                    continue;
                }
                double n = b.fractal(x, z, 14, 3);
                int top = SOL + (int) Math.round(Math.pow(d, 1.15) * raideur * (0.6 + n * 0.8) + (n - 0.5) * 3);
                top = Math.max(SOL, top);
                for (int y = SOL - 6; y <= top; y++) {
                    String e = y == top ? dessus : y >= top - 2 ? sous : roche;
                    m.poser(x, y, z, e);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les salles
    // ════════════════════════════════════════════════════════════

    /**
     * Une salle : intérieur {@code x1..x2 × z1..z2}, de {@code SOL + 1} à {@code SOL + h} ; murs tout autour (un bloc),
     * plafond en {@code SOL + h + 1}, sol à damier, poteaux aux coins, lanternes au plafond.
     *
     * @return son numéro (0 : la salle du départ)
     */
    int salle(String nom, int prix, Boutique.Bonus bonus, int x1, int z1, int x2, int z2, int h) {
        Chantier c = new Chantier(nom, prix, bonus, x1, z1, x2, z2, h);
        int top = SOL + h + 1;
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                boolean mur = x == x1 - 1 || x == x2 + 1 || z == z1 - 1 || z == z2 + 1;
                boolean coin = (x == x1 - 1 || x == x2 + 1) && (z == z1 - 1 || z == z2 + 1);
                for (int y = SOL - 3; y <= SOL; y++) {
                    m.poser(x, y, z, y == SOL ? (mur ? s.bas : ((x + z) & 1) == 0 ? s.sol : s.sol2) : "stone");
                }
                for (int y = SOL + 1; y < top; y++) {
                    if (!mur) {
                        m.effacer(x, y, z);
                    } else if (coin) {
                        m.poser(x, y, z, s.pilier);
                    } else if (!salleVoisine(x, z)) {
                        double r = b.hasard(x, y, z);
                        m.poser(x, y, z, y == SOL + 1 ? s.bas : r < 0.22 ? s.mur2 : s.mur);
                    }
                }
                m.poser(x, top, z, mur ? s.bas : s.plafond);
            }
        }
        // les lanternes du plafond
        for (int x = x1 + 2; x <= x2 - 1; x += 4) {
            for (int z = z1 + 2; z <= z2 - 1; z += 4) {
                m.poser(x, top - 1, z, s.lumiere);
            }
        }
        reserver(x1 - 2, z1 - 2, x2 + 2, z2 + 2);
        salles.add(c);
        return salles.size() - 1;
    }

    /** Ce point du mur appartient-il déjà à une salle (intérieur) ? On ne remure pas une salle voisine. */
    private boolean salleVoisine(int x, int z) {
        for (Chantier c : salles) {
            if (c.contient(x, z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * La porte (à acheter) de la salle {@code salle}, dans le mur commun avec une salle déjà construite : 3 de large
     * et 3 de haut, à partir de ({@code x}, {@code z}) le long du mur ({@code axe} : 'x' si le mur va le long des x).
     * Le panneau du prix flotte du côté de {@code depuis}.
     */
    void porte(int salle, int depuis, int x, int z, char axe) {
        Chantier c = salles.get(salle);
        Chantier d = salles.get(depuis);
        for (int i = 0; i < 3; i++) {
            int px = axe == 'x' ? x + i : x;
            int pz = axe == 'x' ? z : z + i;
            for (int y = SOL + 1; y <= SOL + 3; y++) {
                m.poser(px, y, pz, y == SOL + 3 ? s.porteHaut : s.porte);
                c.porte.add(new int[]{px, y, pz});
            }
            m.poser(px, SOL, pz, s.bas);
            m.poser(px, SOL + 4, pz, s.cadre);
        }
        // l'embrasure, en pierre
        for (int y = SOL + 1; y <= SOL + 4; y++) {
            if (axe == 'x') {
                m.poser(x - 1, y, z, s.cadre);
                m.poser(x + 3, y, z, s.cadre);
            } else {
                m.poser(x, y, z - 1, s.cadre);
                m.poser(x, y, z + 3, s.cadre);
            }
        }
        // le côté de la salle déjà ouverte
        double cx = axe == 'x' ? x + 1.5 : x + 0.5;
        double cz = axe == 'x' ? z + 0.5 : z + 1.5;
        int sens;
        if (axe == 'x') {
            sens = d.contient(x + 1, z - 1) ? -1 : 1;
            c.panneau = new PlanArene.Point(cx, SOL + 2.2, cz + sens * 0.6, 0f, 0f);
        } else {
            sens = d.contient(x - 1, z + 1) ? -1 : 1;
            c.panneau = new PlanArene.Point(cx + sens * 0.6, SOL + 2.2, cz, 0f, 0f);
        }
    }

    /**
     * Une entrée des monstres dans le mur {@code face} (« north », « south », « east », « west ») de la salle, à
     * partir de {@code a} le long du mur (2 de large) ; les monstres sortent de leur antre en ({@code ax}, {@code az})
     * et suivent un chemin jusqu'à la barricade.
     */
    void entree(int salle, String nom, String face, int a, int ax, int az) {
        Chantier c = salles.get(salle);
        int dx = Etats.dx(face);
        int dz = Etats.dz(face);
        boolean leLongDesX = dz != 0;
        int fixe = switch (face) {
            case "north" -> c.z1 - 1;
            case "south" -> c.z2 + 1;
            case "west" -> c.x1 - 1;
            default -> c.x2 + 1;
        };
        List<int[]> planches = new ArrayList<>();
        // de bas en haut (on recloue d'abord le bas)
        for (int y = SOL + 1; y <= SOL + OUV_H; y++) {
            for (int i = 0; i < OUV_L; i++) {
                int px = leLongDesX ? a + i : fixe;
                int pz = leLongDesX ? fixe : a + i;
                m.poser(px, y, pz, ((y + i) & 1) == 0 ? s.planche : s.planche2);
                planches.add(new int[]{px, y, pz});
            }
        }
        // le cadre (linteau et montants)
        for (int i = -1; i <= OUV_L; i++) {
            int px = leLongDesX ? a + i : fixe;
            int pz = leLongDesX ? fixe : a + i;
            m.poser(px, SOL + OUV_H + 1, pz, s.cadre);
            m.poser(px, SOL, pz, s.cadre);
            if (i == -1 || i == OUV_L) {
                for (int y = SOL + 1; y <= SOL + OUV_H; y++) {
                    m.poser(px, y, pz, s.cadre);
                }
            }
        }
        double mx = leLongDesX ? a + OUV_L / 2.0 : fixe + 0.5;
        double mz = leLongDesX ? fixe + 0.5 : a + OUV_L / 2.0;
        float yawDedans = yaw(-dx, -dz);
        float yawDehors = yaw(dx, dz);
        PlanArene.Point dehors = new PlanArene.Point(mx + dx * 2.0, SOL + 1, mz + dz * 2.0, yawDedans, 0f);
        PlanArene.Point dedans = new PlanArene.Point(mx - dx * 2.0, SOL + 1, mz - dz * 2.0, yawDehors, 0f);
        PlanDefense.Boite trou = leLongDesX
                ? new PlanDefense.Boite(a, SOL + 1, fixe, a + OUV_L - 1, SOL + OUV_H, fixe)
                : new PlanDefense.Boite(fixe, SOL + 1, a, fixe, SOL + OUV_H, a + OUV_L - 1);
        PlanArene.Point app = new PlanArene.Point(ax + 0.5, SOL + 1, az + 0.5,
                yaw((int) Math.signum(mx - ax), (int) Math.signum(mz - az)), 0f);
        // le perron devant l'ouverture (dalles), et le chemin jusqu'à l'antre
        chemin((int) Math.floor(mx + dx * 2.0), (int) Math.floor(mz + dz * 2.0), ax, az);
        for (int i = -1; i <= OUV_L; i++) {
            for (int k = 1; k <= 2; k++) {
                int px = leLongDesX ? a + i : fixe + dx * k;
                int pz = leLongDesX ? fixe + dz * k : a + i;
                m.poser(px, SOL, pz, s.chemin2);
                chemins.add(cle(px, pz));
                reserve.add(cle(px, pz));
                for (int y = SOL + 1; y <= SOL + 4; y++) {
                    m.effacer(px, y, pz);
                }
            }
        }
        // deux torches de part et d'autre, dehors (on voit d'où ils arrivent)
        int t1x = leLongDesX ? a - 2 : fixe + dx;
        int t1z = leLongDesX ? fixe + dz : a - 2;
        int t2x = leLongDesX ? a + OUV_L + 1 : fixe + dx;
        int t2z = leLongDesX ? fixe + dz : a + OUV_L + 1;
        if (!salleVoisine(t1x, t1z)) {
            m.poser(t1x - dx, SOL + 3, t1z - dz, s.cadre);
            m.poser(t1x, SOL + 3, t1z, Etats.torcheMurale("wall_torch", face));
        }
        if (!salleVoisine(t2x, t2z)) {
            m.poser(t2x - dx, SOL + 3, t2z - dz, s.cadre);
            m.poser(t2x, SOL + 3, t2z, Etats.torcheMurale("wall_torch", face));
        }
        ouvertures.add(new Ouverture(salle, nom, face, planches, app, dehors, dedans, trou));
    }

    /** Le regard (yaw) d'un joueur tourné vers (dx, dz). */
    static float yaw(int dx, int dz) {
        if (dx == 0 && dz == 0) {
            return 0f;
        }
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /**
     * Le chemin des monstres, de ({@code x1}, {@code z1}) à ({@code x2}, {@code z2}), trois blocs de large : d'abord
     * le long des x puis le long des z, en tournant en douceur ; dégagé jusqu'à 4 blocs de haut.
     */
    void chemin(int x1, int z1, int x2, int z2) {
        List<int[]> pts = new ArrayList<>();
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : (double) i / n;
            pts.add(new int[]{(int) Math.round(x1 + (x2 - x1) * t), (int) Math.round(z1 + (z2 - z1) * t)});
        }
        for (int[] p : pts) {
            for (int ex = -1; ex <= 1; ex++) {
                for (int ez = -1; ez <= 1; ez++) {
                    int x = p[0] + ex;
                    int z = p[1] + ez;
                    if (salleVoisine(x, z) || murDeSalle(x, z)) {
                        continue;
                    }
                    double r = b.hasard(x, 77, z);
                    m.poser(x, SOL, z, r < 0.6 ? s.chemin : s.chemin2);
                    for (int y = SOL + 1; y <= SOL + 4; y++) {
                        m.effacer(x, y, z);
                    }
                    chemins.add(cle(x, z));
                    reserve.add(cle(x, z));
                }
            }
            // un peu de marge sans décor
            for (int ex = -2; ex <= 2; ex++) {
                for (int ez = -2; ez <= 2; ez++) {
                    reserve.add(cle(p[0] + ex, p[1] + ez));
                }
            }
        }
    }

    private boolean murDeSalle(int x, int z) {
        for (Chantier c : salles) {
            if (x >= c.x1 - 1 && x <= c.x2 + 1 && z >= c.z1 - 1 && z <= c.z2 + 1) {
                return true;
            }
        }
        return false;
    }

    /**
     * L'antre d'où sortent les monstres : une arche sombre de 5 de large et 5 de haut, adossée vers l'extérieur
     * ({@code face} : le côté d'où les monstres viennent), avec des toiles d'araignée dans les coins et deux lanternes
     * des âmes.
     */
    void antre(int x, int z, String face, String pierre, String pierre2, String fond) {
        int dx = Etats.dx(face);
        int dz = Etats.dz(face);
        boolean leLongDesX = dz != 0;
        // l'arche est un bloc derrière le point d'apparition
        int bx = x + dx * 2;
        int bz = z + dz * 2;
        for (int i = -3; i <= 3; i++) {
            for (int y = SOL; y <= SOL + 6; y++) {
                int px = leLongDesX ? bx + i : bx;
                int pz = leLongDesX ? bz : bz + i;
                boolean bord = Math.abs(i) == 3 || y == SOL + 6 || (Math.abs(i) == 2 && y == SOL + 5);
                if (bord) {
                    m.poser(px, y, pz, b.hasard(px, y, pz) < 0.35 ? pierre2 : pierre);
                } else {
                    m.effacer(px, y, pz);
                    // le fond : un mur noir juste derrière (l'arche donne sur l'ombre)
                    m.poser(px + dx, y, pz + dz, y == SOL ? pierre : fond);
                }
                // l'épaisseur de l'arche, derrière
                m.poser(px + dx * 2, y, pz + dz * 2, b.hasard(px, y + 5, pz) < 0.4 ? pierre2 : pierre);
            }
            int px = leLongDesX ? bx + i : bx;
            int pz = leLongDesX ? bz : bz + i;
            m.poser(px, SOL, pz, s.chemin2);
            reserve.add(cle(px, pz));
            reserve.add(cle(px + dx, pz + dz));
            reserve.add(cle(px + 2 * dx, pz + 2 * dz));
        }
        // toiles dans les coins du haut (au-dessus des têtes), lanternes des âmes de chaque côté
        int c1x = leLongDesX ? bx - 2 : bx;
        int c1z = leLongDesX ? bz : bz - 2;
        int c2x = leLongDesX ? bx + 2 : bx;
        int c2z = leLongDesX ? bz : bz + 2;
        m.poser(c1x, SOL + 4, c1z, "cobweb");
        m.poser(c2x, SOL + 4, c2z, "cobweb");
        int l1x = leLongDesX ? bx - 4 : bx;
        int l1z = leLongDesX ? bz : bz - 4;
        int l2x = leLongDesX ? bx + 4 : bx;
        int l2z = leLongDesX ? bz : bz + 4;
        for (int[] l : new int[][]{{l1x, l1z}, {l2x, l2z}}) {
            m.poser(l[0], SOL + 1, l[1], pierre);
            m.poser(l[0], SOL + 2, l[1], pierre2);
            m.poser(l[0], SOL + 3, l[1], Etats.lanterne("soul_lantern", false));
            reserve.add(cle(l[0], l[1]));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le cœur, le marchand
    // ════════════════════════════════════════════════════════════

    /**
     * Le cœur du QG : une balise posée sur un bloc de fer (dans le sol), entourée d'un anneau de dalles ; une verrière
     * au-dessus pour que le faisceau monte au ciel.
     */
    PlanDefense.Bloc coeur(int x, int z, int hautPlafond) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                m.poser(x + dx, SOL, z + dz, "iron_block");
                m.poser(x + dx, SOL - 1, z + dz, "iron_block");
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
                    m.poser(x + dx, SOL, z + dz, "polished_blackstone_bricks");
                }
            }
        }
        m.poser(x, SOL + 1, z, "beacon");
        for (int y = SOL + 2; y <= hautPlafond; y++) {
            m.effacer(x, y, z);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                m.poser(x + dx, hautPlafond, z + dz, "glass");
            }
        }
        return new PlanDefense.Bloc(x, SOL + 1, z);
    }

    // ════════════════════════════════════════════════════════════
    //  La nature
    // ════════════════════════════════════════════════════════════

    void chene(int x, int y, int z, int h, String tronc, String feuilles) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, Etats.axe(tronc, 'y'));
        }
        couronne(x, y + h, z, 2.4 + b.hasard(x, 7, z) * 0.8, 2.0, feuilles);
    }

    void sapin(int x, int y, int z, int h, boolean neige) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, Etats.axe("spruce_log", 'y'));
        }
        String f = Etats.feuilles("spruce_leaves");
        for (int yy = y + 3; yy <= y + h + 1; yy++) {
            int k = y + h + 1 - yy;
            double r = Math.min(3.2, (k % 2 == 0 ? 1.2 : 2.2) + k * 0.18);
            if (yy == y + h + 1) {
                r = 0.5;
            }
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    if (dx * dx + dz * dz <= r * r + 0.3 && (dx != 0 || dz != 0 || yy > y + h)) {
                        m.poserSiVide(x + dx, yy, z + dz, f);
                        if (neige && m.vide(x + dx, yy + 1, z + dz) && b.hasard(x + dx, yy, z + dz) < 0.6) {
                            m.poser(x + dx, yy + 1, z + dz, "snow[layers=1]");
                        }
                    }
                }
            }
        }
        m.poserSiVide(x, y + h + 2, z, f);
    }

    void couronne(int x, int y, int z, double r, double ry, String feuilles) {
        String f = Etats.feuilles(feuilles);
        int ri = (int) Math.ceil(r);
        int ryi = (int) Math.ceil(ry);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -ryi; dy <= ryi; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = (dx * dx + dz * dz) / (r * r) + (dy * dy) / (ry * ry);
                    if (d <= 0.75 + b.hasard(x + dx, y + dy, z + dz) * 0.4) {
                        m.poserSiVide(x + dx, y + dy, z + dz, f);
                    }
                }
            }
        }
    }

    void rocher(int x, int y, int z, double r, String... pierres) {
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -1; dy <= ri; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = (dx * dx + dz * dz) / (r * r) + (dy * dy) / (r * r * 0.55);
                    if (d <= 0.8 + b.hasard(x + dx, y + dy, z + dz) * 0.35) {
                        m.poser(x + dx, y + dy, z + dz, pierres[(int) (b.hasard(z + dz, y + dy, x + dx) * pierres.length)]);
                    }
                }
            }
        }
    }

    /** Une place libre pour un décor de rayon {@code r} (aucune colonne réservée autour, sol au niveau). */
    boolean libre(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (reserve(x + dx, z + dz) || !m.vide(x + dx, SOL + 1, z + dz) || m.vide(x + dx, SOL, z + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Réserve la place d'un décor. */
    void occuper(int x, int z, int r) {
        reserver(x - r, z - r, x + r, z + r);
    }

    /** Un lampadaire : poteau, lanterne au bout. */
    void lampadaire(int x, int y, int z, int h, String poteau, String lanterne) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, poteau);
        }
        m.poser(x, y + h + 1, z, Etats.lanterne(lanterne, false));
        reserve.add(cle(x, z));
    }

    /**
     * Des meubles le long des murs de la salle (un tous les {@code pas} blocs, au sol), loin des portes et des
     * ouvertures (3 blocs) ; {@code meuble} reçoit (x, z, rang) et rend l'état à poser, ou null.
     */
    void contreMur(int salle, int pas, MeubleA meuble) {
        Chantier c = salles.get(salle);
        int rang = 0;
        for (int x = c.x1; x <= c.x2; x++) {
            for (int z = c.z1; z <= c.z2; z++) {
                boolean bord = x == c.x1 || x == c.x2 || z == c.z1 || z == c.z2;
                if (!bord || !m.vide(x, SOL + 1, z) || presDUnPassage(x, z, 3)) {
                    continue;
                }
                if (Math.floorMod(x * 7 + z * 13, pas) != 0) {
                    continue;
                }
                String e = meuble.meuble(x, z, rang++);
                if (e != null) {
                    m.poser(x, SOL + 1, z, e);
                }
            }
        }
    }

    interface MeubleA {
        @Nullable String meuble(int x, int z, int rang);
    }

    /** Ce point est-il à moins de {@code d} blocs (à plat) d'une porte, d'une ouverture ou du cœur ? */
    boolean presDUnPassage(int x, int z, int d) {
        for (Chantier c : salles) {
            for (int[] p : c.porte) {
                if (Math.abs(p[0] - x) < d && Math.abs(p[2] - z) < d) {
                    return true;
                }
            }
        }
        for (Ouverture o : ouvertures) {
            for (int[] p : o.planches()) {
                if (Math.abs(p[0] - x) < d && Math.abs(p[2] - z) < d) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Le mur de la salle {@code salle} du côté de ({@code x}, {@code z}) (pour orienter un meuble vers la salle). */
    String versLInterieur(int salle, int x, int z) {
        Chantier c = salles.get(salle);
        if (x == c.x1) {
            return "east";
        }
        if (x == c.x2) {
            return "west";
        }
        if (z == c.z1) {
            return "south";
        }
        return "north";
    }

    /** Des créneaux sur le dessus des murs d'une salle (un bloc sur deux). */
    void creneaux(int salle, String pierre) {
        Chantier c = salles.get(salle);
        int y = SOL + c.h + 2;
        for (int x = c.x1 - 1; x <= c.x2 + 1; x++) {
            for (int z = c.z1 - 1; z <= c.z2 + 1; z++) {
                boolean mur = x == c.x1 - 1 || x == c.x2 + 1 || z == c.z1 - 1 || z == c.z2 + 1;
                if (mur && ((x + z) & 1) == 0 && m.vide(x, y, z)) {
                    m.poser(x, y, z, pierre);
                }
            }
        }
    }

    /**
     * Un toit à deux pans sur une salle (au-dessus de son plafond) : des escaliers qui montent vers le faîte (le long
     * de son côté le plus long), les pignons remplis de {@code pignon}, de la neige dessus si demandé.
     */
    void toitDeuxPans(int salle, String escalier, String plein, String pignon, boolean neige) {
        Chantier c = salles.get(salle);
        int base = SOL + c.h + 1;
        boolean faiteX = (c.x2 - c.x1) >= (c.z2 - c.z1);
        int a1 = (faiteX ? c.z1 : c.x1) - 2;
        int a2 = (faiteX ? c.z2 : c.x2) + 2;
        int l1 = (faiteX ? c.x1 : c.z1) - 2;
        int l2 = (faiteX ? c.x2 : c.z2) + 2;
        for (int k = 0; a1 + k <= a2 - k; k++) {
            int y = base + k;
            int ga = a1 + k;
            int gb = a2 - k;
            for (int l = l1; l <= l2; l++) {
                if (ga == gb) {
                    poserToit(faiteX, l, y, ga, Etats.dalle(plein.replace("_planks", "_slab"), "bottom"), neige);
                    continue;
                }
                poserToit(faiteX, l, y, ga, Etats.escalier(escalier, faiteX ? "south" : "east", false), neige);
                poserToit(faiteX, l, y, gb, Etats.escalier(escalier, faiteX ? "north" : "west", false), neige);
            }
            // les pignons
            for (int g = ga + 1; g < gb; g++) {
                for (int l : new int[]{l1 + 1, l2 - 1}) {
                    int x = faiteX ? l : g;
                    int z = faiteX ? g : l;
                    if (y > base) {
                        m.poser(x, y, z, pignon);
                    }
                }
            }
        }
    }

    private void poserToit(boolean faiteX, int l, int y, int g, String etat, boolean neige) {
        int x = faiteX ? l : g;
        int z = faiteX ? g : l;
        m.poser(x, y, z, etat);
        if (neige && m.vide(x, y + 1, z) && b.hasard(x, y, z) < 0.7) {
            m.poser(x, y + 1, z, "snow[layers=1]");
        }
    }

    /** Des fenêtres (vitres) sur les murs extérieurs d'une salle, loin des ouvertures et des portes. */
    void fenetres(int salle, String vitre, int pas) {
        Chantier c = salles.get(salle);
        for (int x = c.x1 - 1; x <= c.x2 + 1; x++) {
            for (int z = c.z1 - 1; z <= c.z2 + 1; z++) {
                boolean mur = x == c.x1 - 1 || x == c.x2 + 1 || z == c.z1 - 1 || z == c.z2 + 1;
                boolean coin = (x == c.x1 - 1 || x == c.x2 + 1) && (z == c.z1 - 1 || z == c.z2 + 1);
                if (!mur || coin || Math.floorMod(x + z, pas) != 0 || presDUnPassage(x, z, 3) || salleVoisine(x, z)
                        || exterieurDUneAutre(salle, x, z)) {
                    continue;
                }
                m.poser(x, SOL + 2, z, vitre);
                m.poser(x, SOL + 3, z, vitre);
            }
        }
    }

    /** Ce bloc de mur est-il commun à une autre salle (mur mitoyen) ? */
    private boolean exterieurDUneAutre(int salle, int x, int z) {
        for (int i = 0; i < salles.size(); i++) {
            Chantier c = salles.get(i);
            if (i != salle && x >= c.x1 - 1 && x <= c.x2 + 1 && z >= c.z1 - 1 && z <= c.z2 + 1) {
                return true;
            }
        }
        return false;
    }

    // ════════════════════════════════════════════════════════════
    //  Fin
    // ════════════════════════════════════════════════════════════

    /** Le mur invisible autour de la zone de jeu, de {@code SOL - 4} à {@code haut}. */
    void murInvisible(PlanDefense.Boite l, int haut) {
        for (int y = SOL + 1; y <= haut; y++) {
            for (int x = l.x1() - 1; x <= l.x2() + 1; x++) {
                m.poser(x, y, l.z1() - 1, "barrier");
                m.poser(x, y, l.z2() + 1, "barrier");
            }
            for (int z = l.z1() - 1; z <= l.z2() + 1; z++) {
                m.poser(l.x1() - 1, y, z, "barrier");
                m.poser(l.x2() + 1, y, z, "barrier");
            }
        }
    }

    /**
     * Finit la carte : liaisons des barrières et vitres, puis le plan (les états des planches et des portes sont lus
     * dans la maquette finie).
     */
    PlanDefense plan(CarteDefense carte, PlanDefense.Bloc coeur, PlanArene.Point marchand,
                     List<PlanArene.Point> apparitions, PlanArene.Point spectateurs, PlanArene.Point boss, long heure,
                     PlanDefense.Boite limite) {
        Maquette propre = new Maquette();
        m.pourChaque(propre::poser);
        propre.relier();
        m = propre;
        List<PlanDefense.Salle> ss = new ArrayList<>();
        for (Chantier c : salles) {
            List<PlanDefense.Pose> porte = new ArrayList<>();
            for (int[] p : c.porte) {
                porte.add(new PlanDefense.Pose(p[0], p[1], p[2], m.etat(p[0], p[1], p[2])));
            }
            PlanArene.Point pan = c.panneau != null ? c.panneau
                    : new PlanArene.Point((c.x1 + c.x2 + 1) / 2.0, SOL + 3, (c.z1 + c.z2 + 1) / 2.0, 0f, 0f);
            ss.add(new PlanDefense.Salle(c.nom, c.prix, c.bonus, c.interieur, porte, pan, c.coin));
        }
        List<PlanDefense.Entree> es = new ArrayList<>();
        for (Ouverture o : ouvertures) {
            List<PlanDefense.Pose> pl = new ArrayList<>();
            for (int[] p : o.planches()) {
                pl.add(new PlanDefense.Pose(p[0], p[1], p[2], m.etat(p[0], p[1], p[2])));
            }
            es.add(new PlanDefense.Entree(o.salle(), o.nom(), pl, o.apparition(), o.dehors(), o.dedans(), o.trou()));
        }
        return new PlanDefense(carte, m, ss, es, coeur, marchand, apparitions, spectateurs, boss, heure, limite,
                SOL - 12, enseignes);
    }
}
