package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * « La Base secrète » (logique pure) : le QG caché sous la montagne. Deux niveaux taillés dans la roche, sur une grille
 * de couloirs ; au milieu, l'<b>atrium du réacteur</b>, sur deux hauteurs, avec sa passerelle en anneau et ses deux
 * ponts jusqu'au cœur.
 * <ul>
 *   <li>en <b>bas</b> : salle de contrôle, entrepôt, laboratoire, hangar (sur deux hauteurs, avec son véhicule), salle
 *       des serveurs, dortoir, infirmerie, cantine, et le couloir de ronde tout autour ;</li>
 *   <li>en <b>haut</b> : bureau du directeur, coffre-fort, salle de réunion, galerie du hangar, salle des cartes, salle
 *       de sport, serre hydroponique, salle radio ;</li>
 *   <li>on passe d'un niveau à l'autre par deux escaliers dans les couloirs, l'escalier de l'atrium, l'escalier et
 *       l'échelle du hangar, et l'échelle de la salle des serveurs.</li>
 * </ul>
 * Pas de ciel : la roche tout autour (et des murs invisibles par-dessus).
 */
final class DessinBase {

    static final int Y_BAS = 56;
    static final int Y_HAUT = 62;
    static final int H = 4;              // hauteur libre d'un niveau
    static final int Y_PLAFOND = 67;     // le plafond du haut
    // la roche
    static final int RX = 47;
    static final int RZ = 37;

    // les cellules (intérieurs) de la grille
    static final int[] CX = {-39, -17, -11, 11, 17, 39};   // A, B, C : [CX0, CX1], [CX2, CX3], [CX4, CX5]
    static final int[] CZ = {-29, -17, -11, 11, 17, 29};   // N, M, S

    private static final String ROCHE = "deepslate";
    private static final String PAROI = "polished_tuff";
    private static final String PANNEAU = "light_gray_concrete";
    private static final String BANDE = "cyan_terracotta";
    private static final String SOL = "polished_deepslate";
    private static final String DALLE_COULOIR = "polished_andesite";
    private static final String PLAFOND = "smooth_stone";

    /** Un espace creusé : intérieur [x1..x2] × [z1..z2], sol en {@code y}, {@code h} blocs libres. */
    private record Espace(int x1, int z1, int x2, int z2, int y, int h, String mur, String sol, String plafond) {
    }

    private final Bati b = new Bati();
    private final SplittableRandom r;
    private final List<Espace> espaces = new ArrayList<>();

    private DessinBase(long graine) {
        this.r = new SplittableRandom(graine ^ 0x42415345L);
    }

    static CarteDessinee dessiner(long graine) {
        DessinBase d = new DessinBase(graine);
        d.roche();
        d.plan();
        d.creuser();
        d.portes();
        d.atrium();
        d.hangar();
        d.salles();
        d.liaisons();
        d.lumieres();
        d.points();
        d.b.enclos(-RX, Y_BAS + 1, -RZ, RX, Y_PLAFOND + 3, RZ);
        d.b.m.relier();
        // les spectateurs : sur la passerelle de l'atrium, face au réacteur
        PlanArene.Point spect = new PlanArene.Point(0.5, 64, 9.5, 180f, 20f);
        return new CarteDessinee(CarteMeurtre.BASE, d.b.m, d.b.departs, d.b.or, spect, 18000,
                new int[]{-RX + 1, Y_BAS + 1, -RZ + 1, RX - 1, Y_PLAFOND + 2, RZ - 1});
    }

    static int ax(int i) {
        return CX[2 * i];
    }

    static int bx(int i) {
        return CX[2 * i + 1];
    }

    static int az(int j) {
        return CZ[2 * j];
    }

    static int bz(int j) {
        return CZ[2 * j + 1];
    }

    // ════════════════════════════════════════════════════════════
    //  La roche et le plan
    // ════════════════════════════════════════════════════════════

    private void roche() {
        for (int x = -RX - 8; x <= RX + 8; x++) {
            for (int z = -RZ - 8; z <= RZ + 8; z++) {
                for (int y = Y_BAS - 3; y <= Y_PLAFOND + 4; y++) {
                    int k = r.nextInt(14);
                    b.bloc(x, y, z, k == 0 ? "tuff" : k == 1 ? "cobbled_deepslate" : k == 2 ? "smooth_basalt" : ROCHE);
                }
            }
        }
    }

    /** La liste des espaces à creuser : couloirs, salles, les deux grands volumes. */
    private void plan() {
        // les couloirs du bas : la croix intérieure et la ronde
        for (int[] c : new int[][]{{-15, -13}, {13, 15}}) {
            couloir(c[0], -33, c[1], 33, Y_BAS);
            couloir(-43, c[0], 43, c[1], Y_BAS);
        }
        couloir(-43, -33, -41, 33, Y_BAS);
        couloir(41, -33, 43, 33, Y_BAS);
        couloir(-43, -33, 43, -31, Y_BAS);
        couloir(-43, 31, 43, 33, Y_BAS);
        // les couloirs du haut : la croix seulement
        for (int[] c : new int[][]{{-15, -13}, {13, 15}}) {
            couloir(c[0], -29, c[1], 29, Y_HAUT);
            couloir(-39, c[0], 39, c[1], Y_HAUT);
        }
        // les salles
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (j == 1 && i < 2) {
                    // le hangar (A, M) et l'atrium (B, M) : deux hauteurs
                    espaces.add(new Espace(ax(i), az(j), bx(i), bz(j), Y_BAS, 2 * H + 2,
                            i == 0 ? "polished_blackstone_bricks" : PANNEAU, i == 0 ? "smooth_stone" : SOL, PLAFOND));
                    continue;
                }
                espaces.add(new Espace(ax(i), az(j), bx(i), bz(j), Y_BAS, H, PANNEAU, SOL, PLAFOND));
                espaces.add(new Espace(ax(i), az(j), bx(i), bz(j), Y_HAUT, H, PANNEAU, SOL, PLAFOND));
            }
        }
    }

    private void couloir(int x1, int z1, int x2, int z2, int y) {
        espaces.add(new Espace(x1, z1, x2, z2, y, H - 1, PAROI, DALLE_COULOIR, "waxed_copper_grate"));
    }

    /** Toutes les parois d'abord, puis tous les intérieurs (les croisements restent ouverts). */
    private void creuser() {
        for (Espace e : espaces) {
            b.boite(e.x1 - 1, e.y, e.z1 - 1, e.x2 + 1, e.y + e.h + 1, e.z2 + 1, e.mur);
            if (e.mur.equals(PANNEAU)) {
                // une bande de couleur à hauteur d'œil
                for (int x = e.x1 - 1; x <= e.x2 + 1; x++) {
                    b.bloc(x, e.y + 2, e.z1 - 1, BANDE);
                    b.bloc(x, e.y + 2, e.z2 + 1, BANDE);
                }
                for (int z = e.z1 - 1; z <= e.z2 + 1; z++) {
                    b.bloc(e.x1 - 1, e.y + 2, z, BANDE);
                    b.bloc(e.x2 + 1, e.y + 2, z, BANDE);
                }
            }
        }
        for (Espace e : espaces) {
            b.sol(e.x1, e.z1, e.x2, e.z2, e.y, e.sol);
            b.sol(e.x1, e.z1, e.x2, e.z2, e.y + e.h + 1, e.plafond);
        }
        for (Espace e : espaces) {
            b.vider(e.x1, e.y + 1, e.z1, e.x2, e.y + e.h, e.z2);
        }
        // le sol des couloirs : une ligne jaune au milieu
        for (int y : new int[]{Y_BAS, Y_HAUT}) {
            for (int x = -43; x <= 43; x++) {
                for (int z : new int[]{-14, 14}) {
                    if (b.m.est(x, y, z, "polished_andesite") && b.m.vide(x, y + 1, z)) {
                        b.bloc(x, y, z, "yellow_concrete");
                    }
                }
            }
        }
    }

    /** Les portes des salles vers les couloirs, aux deux niveaux. */
    private void portes() {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                int mx = (ax(i) + bx(i)) / 2;
                int mz = (az(j) + bz(j)) / 2;
                for (int y : new int[]{Y_BAS, Y_HAUT}) {
                    if (j == 1 && i < 2 && y == Y_HAUT && i == 1) {
                        continue; // l'atrium : ouvert plus bas
                    }
                    // vers les couloirs nord-sud (x) et est-ouest (z)
                    if (i > 0) {
                        porteCuivre(ax(i) - 1, y + 1, mz + (j == 1 ? 6 : 0), "west");
                    }
                    if (i < 2) {
                        porteCuivre(bx(i) + 1, y + 1, mz - (j == 1 ? 6 : 0), "east");
                    }
                    if (j > 0) {
                        b.passage(mx - 1, az(j) - 1, mx, az(j) - 1, y + 1, 2);
                    }
                    if (j < 2) {
                        b.passage(mx + 3, bz(j) + 1, mx + 4, bz(j) + 1, y + 1, 2);
                    }
                    // vers la ronde (en bas seulement)
                    if (y == Y_BAS && i == 0) {
                        b.passage(ax(i) - 1, mz - 1, ax(i) - 1, mz, y + 1, 2);
                    }
                    if (y == Y_BAS && i == 2) {
                        b.passage(bx(i) + 1, mz, bx(i) + 1, mz + 1, y + 1, 2);
                    }
                    if (y == Y_BAS && j == 0) {
                        b.passage(mx + 2, az(j) - 1, mx + 3, az(j) - 1, y + 1, 2);
                    }
                    if (y == Y_BAS && j == 2) {
                        b.passage(mx - 3, bz(j) + 1, mx - 2, bz(j) + 1, y + 1, 2);
                    }
                }
            }
        }
    }

    /** Une porte de cuivre (elle s'ouvre à la main) dans un mur selon x, tournée vers {@code face}. */
    private void porteCuivre(int x, int y, int z, String face) {
        b.bloc(x, y, z, Etats.porte("waxed_copper_door", face, false, false, false));
        b.bloc(x, y + 1, z, Etats.porte("waxed_copper_door", face, true, false, false));
        b.bloc(x, y + 2, z, "waxed_cut_copper");
    }

    // ════════════════════════════════════════════════════════════
    //  L'atrium du réacteur
    // ════════════════════════════════════════════════════════════

    private void atrium() {
        int x1 = ax(1);
        int x2 = bx(1);
        int z1 = az(1);
        int z2 = bz(1);
        // un dôme de verre dans la roche au-dessus
        b.p.disque(0, 0, Y_PLAFOND, 7.5, "tinted_glass");
        b.p.disque(0, 0, Y_PLAFOND, 5.5, "glass");
        b.p.disque(0, 0, Y_PLAFOND + 1, 5.5, "sea_lantern");
        // une couronne de lumières au plafond, au-dessus de la passerelle
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8;
            b.bloc((int) Math.floor(Math.cos(a) * 9.5), Y_PLAFOND, (int) Math.floor(Math.sin(a) * 9.5), "sea_lantern");
        }
        // le sol du bas : des dalles en cercles
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double d = Math.sqrt(x * x + z * z);
                b.bloc(x, Y_BAS, z, d < 5 ? "waxed_oxidized_cut_copper" : ((int) d) % 3 == 0 ? "cyan_terracotta" : SOL);
            }
        }
        // la passerelle en anneau à l'étage (le carré moins un disque) avec sa rambarde
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double d = Math.sqrt((x + 0.5) * (x + 0.5) + (z + 0.5) * (z + 0.5));
                if (d >= 8.5) {
                    b.bloc(x, Y_HAUT, z, "waxed_cut_copper");
                    if (d < 9.5) {
                        b.bloc(x, Y_HAUT + 1, z, "iron_bars");
                    }
                }
            }
        }
        // les deux ponts jusqu'au cœur (selon x)
        for (int x = x1; x <= x2; x++) {
            for (int z = -1; z <= 1; z++) {
                double d = Math.abs(x + 0.5);
                if (d >= 3.5) {
                    b.bloc(x, Y_HAUT, z, "waxed_cut_copper");
                    b.vider(x, Y_HAUT + 1, z, x, Y_HAUT + 1, z);
                }
            }
            if (Math.abs(x + 0.5) >= 3.5 && Math.abs(x + 0.5) < 9) {
                b.bloc(x, Y_HAUT + 1, -2, "iron_bars");
                b.bloc(x, Y_HAUT + 1, 2, "iron_bars");
            }
        }
        // le réacteur : un socle de cuivre, une colonne de verre et de lumière, un anneau en haut
        b.p.cylindre(0, 0, Y_BAS + 1, Y_BAS + 2, 3.2, "waxed_oxidized_copper");
        b.p.cylindre(0, 0, Y_BAS + 3, Y_PLAFOND - 1, 2.6, "light_blue_stained_glass");
        b.p.cylindre(0, 0, Y_BAS + 3, Y_PLAFOND - 1, 1.2, "sea_lantern");
        b.p.cylindre(0, 0, Y_HAUT, Y_HAUT, 3.6, "waxed_oxidized_cut_copper");
        b.p.cylindre(0, 0, Y_PLAFOND - 1, Y_PLAFOND - 1, 3.4, "waxed_oxidized_copper");
        // autour du socle, des pupitres en bas
        for (int[] p : new int[][]{{-6, 0, 0}, {6, 0, 0}, {0, -6, 1}, {0, 6, 1}}) {
            b.bloc(p[0], Y_BAS + 1, p[1], "polished_blackstone");
            b.bloc(p[0], Y_BAS + 2, p[1], Etats.dalle("polished_blackstone_slab", "bottom"));
            b.bloc(p[0] + (p[2] == 0 ? 0 : 1), Y_BAS + 1, p[1] + (p[2] == 0 ? 1 : 0), "lever[face=floor,facing=north,powered=true]");
        }
        // les quatre piliers de soutien aux coins
        for (int[] c : new int[][]{{x1, z1}, {x2, z1}, {x1, z2}, {x2, z2}}) {
            b.p.colonne(c[0], c[1], Y_BAS + 1, Y_PLAFOND - 1, "polished_blackstone_bricks");
        }
        // l'escalier de l'atrium, contre le mur ouest, du bas à la passerelle
        b.escalier(x1, 7, Y_BAS, "north", 2, Y_HAUT - Y_BAS, "polished_andesite_stairs", "polished_andesite");
        // la passerelle ouvre sur les couloirs du haut par les quatre côtés
        for (int[] o : new int[][]{{x1 - 1, -1, x1 - 1, 0}, {x2 + 1, 0, x2 + 1, 1}, {-1, z1 - 1, 0, z1 - 1},
                {0, z2 + 1, 1, z2 + 1}}) {
            b.passage(o[0], o[1], o[2], o[3], Y_HAUT + 1, 2);
        }
        // l'atrium ouvre en bas aussi sur les quatre côtés (larges passages)
        for (int[] o : new int[][]{{x1 - 1, 4, x1 - 1, 5}, {x2 + 1, -5, x2 + 1, -4}, {4, z1 - 1, 5, z1 - 1},
                {-5, z2 + 1, -4, z2 + 1}}) {
            b.passage(o[0], o[1], o[2], o[3], Y_BAS + 1, 3);
        }
        // des plantes et des bancs autour
        b.planteHaute(x1 + 1, Y_BAS, z1 + 1);
        b.planteHaute(x2 - 1, Y_BAS, z2 - 1);
        b.planteHaute(x2 - 1, Y_BAS, z1 + 1);
        fr.leqg.minijeux.monde.maquette.Decor.banc(b.m, -9, Y_BAS, -8, "south", "warped");
        fr.leqg.minijeux.monde.maquette.Decor.banc(b.m, 7, Y_BAS, 8, "north", "warped");
    }

    // ════════════════════════════════════════════════════════════
    //  Le hangar
    // ════════════════════════════════════════════════════════════

    private void hangar() {
        int x1 = ax(0);
        int x2 = bx(0);
        int z1 = az(1);
        int z2 = bz(1);
        // le sol : des marquages
        for (int x = x1; x <= x2; x++) {
            b.bloc(x, Y_BAS, -4, "yellow_concrete");
            b.bloc(x, Y_BAS, 4, "yellow_concrete");
        }
        // la galerie à l'étage, tout autour (2 blocs), avec sa rambarde
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean bord = x <= x1 + 1 || x >= x2 - 1 || z <= z1 + 1 || z >= z2 - 1;
                if (bord) {
                    b.bloc(x, Y_HAUT, z, "waxed_copper_grate");
                }
                boolean rampe = (x == x1 + 2 || x == x2 - 2) && z >= z1 + 2 && z <= z2 - 2
                        || (z == z1 + 2 || z == z2 - 2) && x >= x1 + 2 && x <= x2 - 2;
                if (rampe) {
                    b.bloc(x, Y_HAUT + 1, z, "iron_bars");
                }
            }
        }
        // l'escalier du hangar (contre le mur est), du sol à la galerie
        b.escalier(x2 - 1, z2 - 2, Y_BAS, "north", 2, Y_HAUT - Y_BAS, "polished_blackstone_brick_stairs",
                "polished_blackstone_bricks");
        b.vider(x2 - 2, Y_HAUT + 1, z2 - 8, x2 - 2, Y_HAUT + 1, z2 - 2);
        // la galerie ouvre sur les couloirs du haut
        b.passage(x2 + 1, -1, x2 + 1, 0, Y_HAUT + 1, 2);
        b.passage(-28, z1 - 1, -27, z1 - 1, Y_HAUT + 1, 2);
        b.passage(-28, z2 + 1, -27, z2 + 1, Y_HAUT + 1, 2);
        // le véhicule : un gros engin à chenilles
        b.boite(-33, Y_BAS + 1, -3, -22, Y_BAS + 1, -3, "black_concrete");
        b.boite(-33, Y_BAS + 1, 3, -22, Y_BAS + 1, 3, "black_concrete");
        b.boite(-32, Y_BAS + 2, -2, -23, Y_BAS + 3, 2, "white_concrete");
        b.boite(-32, Y_BAS + 2, -3, -23, Y_BAS + 2, -3, "gray_concrete");
        b.boite(-32, Y_BAS + 2, 3, -23, Y_BAS + 2, 3, "gray_concrete");
        b.boite(-24, Y_BAS + 4, -2, -23, Y_BAS + 5, 2, "light_blue_stained_glass");
        b.boite(-32, Y_BAS + 4, -1, -26, Y_BAS + 4, 1, "white_concrete");
        b.bloc(-29, Y_BAS + 5, 0, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        b.bloc(-22, Y_BAS + 3, -2, "redstone_lamp[lit=true]");
        b.bloc(-22, Y_BAS + 3, 2, "redstone_lamp[lit=true]");
        // des caisses, des fûts, un établi
        for (int[] c : new int[][]{{-38, -10}, {-37, -10}, {-38, -9}, {-38, 9}, {-37, 10}, {-38, 10}}) {
            b.bloc(c[0], Y_BAS + 1, c[1], "barrel[facing=up,open=false]");
        }
        b.boite(-20, Y_BAS + 1, -10, -18, Y_BAS + 2, -9, "spruce_planks");
        b.bloc(-19, Y_BAS + 3, -10, "spruce_planks");
        b.bloc(-38, Y_BAS + 1, 0, "smithing_table");
        b.bloc(-38, Y_BAS + 1, 1, "anvil[facing=east]");
        b.bloc(-38, Y_BAS + 1, -1, "grindstone[face=floor,facing=east]");
        // le grand portail fermé au bout (décor)
        b.boite(x1 - 1, Y_BAS + 1, -4, x1 - 1, Y_BAS + 7, 4, "iron_block");
        for (int z = -4; z <= 4; z += 2) {
            b.bloc(x1 - 1, Y_BAS + 4, z, "yellow_concrete");
        }
        // l'échelle de secours du hangar (contre le mur nord) jusqu'à la galerie
        b.echelle(-20, z1, Y_BAS + 1, Y_HAUT, "south");
        b.vider(-20, Y_HAUT, z1, -20, Y_HAUT, z1);
    }

    // ════════════════════════════════════════════════════════════
    //  Les salles
    // ════════════════════════════════════════════════════════════

    private void salles() {
        controle(ax(0), az(0), bx(0), bz(0), Y_BAS);
        bureau(ax(0), az(0), bx(0), bz(0), Y_HAUT);
        entrepot(ax(1), az(0), bx(1), bz(0), Y_BAS);
        coffre(ax(1), az(0), bx(1), bz(0), Y_HAUT);
        labo(ax(2), az(0), bx(2), bz(0), Y_BAS);
        reunion(ax(2), az(0), bx(2), bz(0), Y_HAUT);
        serveurs(ax(2), az(1), bx(2), bz(1), Y_BAS);
        cartes(ax(2), az(1), bx(2), bz(1), Y_HAUT);
        dortoir(ax(0), az(2), bx(0), bz(2), Y_BAS);
        sport(ax(0), az(2), bx(0), bz(2), Y_HAUT);
        infirmerie(ax(1), az(2), bx(1), bz(2), Y_BAS);
        serre(ax(1), az(2), bx(1), bz(2), Y_HAUT);
        cantine(ax(2), az(2), bx(2), bz(2), Y_BAS);
        radio(ax(2), az(2), bx(2), bz(2), Y_HAUT);
    }

    /** Un pupitre : un bloc sombre, un écran (lampe ou verre teinté) au-dessus. */
    private void pupitre(int x, int y, int z, String ecran) {
        b.bloc(x, y + 1, z, "polished_blackstone");
        b.bloc(x, y + 2, z, ecran);
    }

    private void controle(int x1, int z1, int x2, int z2, int y) {
        // le grand mur d'écrans au nord
        for (int x = x1 + 1; x <= x2 - 1; x++) {
            b.bloc(x, y + 2, z1, x % 3 == 0 ? "redstone_lamp[lit=true]" : "black_stained_glass");
            b.bloc(x, y + 3, z1, x % 4 == 0 ? "sea_lantern" : "cyan_stained_glass");
        }
        // trois rangées de pupitres en gradins
        for (int rang = 0; rang < 3; rang++) {
            int z = z1 + 3 + rang * 3;
            for (int x = x1 + 3; x <= x2 - 3; x++) {
                if (x == x1 + 11 || x == x1 + 12) {
                    continue; // l'allée
                }
                pupitre(x, y, z, x % 2 == 0 ? "light_blue_stained_glass" : "polished_blackstone_pressure_plate");
                if (x % 3 == 0) {
                    b.chaise(x, y, z + 1, "dark_oak", "north");
                }
            }
        }
        b.bloc(x1 + 1, y + 1, z2, "potted_bamboo");
        b.bloc(x2, y + 1, z2, "potted_bamboo");
    }

    private void bureau(int x1, int z1, int x2, int z2, int y) {
        b.tapis(x1 + 4, z1 + 3, x1 + 14, z2 - 3, y, "red", "black");
        // le bureau du directeur et son fauteuil
        b.boite(x1 + 7, y + 1, z1 + 4, x1 + 11, y + 1, z1 + 4, "stripped_dark_oak_wood[axis=x]");
        b.bloc(x1 + 9, y + 2, z1 + 4, "lectern[facing=south,has_book=true,powered=false]");
        b.bloc(x1 + 8, y + 2, z1 + 4, Etats.lanterne("lantern", false));
        b.fauteuil(x1 + 9, y, z1 + 2, "crimson", "south", "crimson");
        b.bibliotheque(x1, z1, x1 + 6, z1, y, 3, "south");
        b.bibliotheque(x2 - 6, z1, x2, z1, y, 3, "south");
        // le coin salon
        b.fauteuil(x2 - 4, y, z2 - 2, "dark_oak", "north", "dark_oak");
        b.fauteuil(x2 - 8, y, z2 - 2, "dark_oak", "north", "dark_oak");
        b.table(x2 - 6, y, z2 - 4, "dark_oak");
        b.planteHaute(x1, y, z2);
        b.bloc(x1 + 1, y + 1, z2, "cartography_table");
        // un aquarium dans le mur
        b.boite(x2 - 1, y + 1, z1 + 4, x2, y + 3, z1 + 8, "glass");
        b.boite(x2, y + 1, z1 + 5, x2, y + 2, z1 + 7, "water[level=0]");
        b.bloc(x2, y + 1, z1 + 6, "sea_pickle[pickles=3,waterlogged=true]");
    }

    private void entrepot(int x1, int z1, int x2, int z2, int y) {
        // des allées de rayonnages
        for (int z = z1 + 2; z <= z2 - 2; z += 4) {
            for (int x = x1 + 2; x <= x2 - 2; x++) {
                if (x == 0 || x == 1) {
                    continue;
                }
                b.bloc(x, y + 1, z, x % 2 == 0 ? "barrel[facing=up,open=false]" : "spruce_planks");
                b.bloc(x, y + 2, z, Etats.trappe("iron_trapdoor", "north", false, false));
                b.bloc(x, y + 3, z, x % 3 == 0 ? "hay_block[axis=y]" : "barrel[facing=north,open=false]");
            }
        }
        b.bloc(x1 + 1, y + 1, z2, "chest[facing=north,type=single,waterlogged=false]");
        b.bloc(x2, y + 1, z1, "crafting_table");
    }

    private void coffre(int x1, int z1, int x2, int z2, int y) {
        // la salle forte : des lingots en piles derrière des barreaux, une grosse porte ronde
        b.damier(x1, z1, x2, z2, y, "polished_blackstone_bricks", "polished_blackstone");
        for (int x = x1 + 2; x <= x2 - 2; x++) {
            b.bloc(x, y + 1, z1 + 4, "iron_bars");
            b.bloc(x, y + 2, z1 + 4, "iron_bars");
            b.bloc(x, y + 3, z1 + 4, "iron_bars");
        }
        b.vider(-1, y + 1, z1 + 4, 0, y + 2, z1 + 4);
        b.bloc(-1, y + 1, z1 + 4, Etats.porte("iron_door", "south", false, false, true));
        b.bloc(-1, y + 2, z1 + 4, Etats.porte("iron_door", "south", true, false, true));
        for (int x = x1 + 2; x <= x2 - 2; x += 3) {
            b.bloc(x, y + 1, z1, "gold_block");
            b.bloc(x + 1, y + 1, z1, "raw_gold_block");
            b.bloc(x, y + 2, z1, "gold_block");
        }
        b.bloc(x1, y + 1, z2, "diamond_block");
        b.bloc(x2, y + 1, z2, "emerald_block");
        b.bloc(x2, y + 2, z2, Etats.lanterne("soul_lantern", false));
        b.bloc(x1, y + 2, z2, Etats.lanterne("soul_lantern", false));
    }

    private void labo(int x1, int z1, int x2, int z2, int y) {
        b.damier(x1, z1, x2, z2, y, "white_concrete", "light_gray_concrete");
        // les paillasses
        for (int z = z1 + 3; z <= z2 - 3; z += 4) {
            for (int x = x1 + 3; x <= x2 - 3; x++) {
                if (x == x1 + 11) {
                    continue;
                }
                b.bloc(x, y + 1, z, "white_concrete");
                b.bloc(x, y + 2, z, switch (Math.floorMod(x, 5)) {
                    case 0 -> "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=true]";
                    case 1 -> "flower_pot";
                    case 2 -> Etats.bougies("lime_candle", 2, true);
                    default -> Etats.dalle("smooth_quartz_slab", "bottom");
                });
            }
        }
        // les cuves vertes au fond
        for (int x = x1 + 1; x <= x2 - 1; x += 4) {
            b.boite(x, y + 1, z2, x, y + 3, z2, "lime_stained_glass");
            b.bloc(x, y + 4, z2, "verdant_froglight[axis=y]");
        }
        b.bloc(x1, y + 1, z1, "enchanting_table");
        b.bloc(x2, y + 1, z1, "water_cauldron[level=3]");
    }

    private void reunion(int x1, int z1, int x2, int z2, int y) {
        b.tapis(x1 + 3, z1 + 3, x2 - 3, z2 - 3, y, "blue", "light_blue");
        b.longueTable(x1 + 6, z1 + 5, x2 - 6, z1 + 7, y, "smooth_quartz_slab");
        for (int x = x1 + 6; x <= x2 - 6; x += 2) {
            b.chaise(x, y, z1 + 4, "birch", "south");
            b.chaise(x, y, z1 + 8, "birch", "north");
        }
        b.boite(x1 + 6, y + 2, z2, x2 - 6, y + 3, z2, "white_concrete");
        b.bloc(x1 + 8, y + 2, z1 + 6, Etats.bougies("white_candle", 3, true));
        b.bloc(x2 - 8, y + 2, z1 + 6, Etats.bougies("white_candle", 3, true));
    }

    private void serveurs(int x1, int z1, int x2, int z2, int y) {
        b.sol(x1, z1, x2, z2, y, "waxed_copper_grate");
        // des rangées de baies de serveurs, des diodes
        for (int x = x1 + 2; x <= x2 - 4; x += 3) {
            for (int z = z1 + 1; z <= z2 - 1; z++) {
                if (z >= -1 && z <= 1 || z == z1 + 6 || z == z2 - 6) {
                    continue; // les allées
                }
                b.boite(x, y + 1, z, x, y + 3, z, "black_concrete");
                b.bloc(x, y + 1 + Math.floorMod(z * 7 + x, 3), z, Math.floorMod(z + x, 4) == 0 ? "redstone_lamp[lit=true]"
                        : "observer[facing=north,powered=false]");
            }
        }
        // l'échelle vers la salle des cartes, au bout
        b.echelle(x2, 4, y + 1, Y_HAUT, "west");
        b.vider(x2, Y_HAUT, 4, x2, Y_HAUT, 4);
    }

    private void cartes(int x1, int z1, int x2, int z2, int y) {
        // la grande table des cartes au milieu, lumineuse
        b.boite(x1 + 7, y + 1, z1 + 7, x2 - 7, y + 1, z2 - 7, "cyan_terracotta");
        b.boite(x1 + 8, y + 1, z1 + 8, x2 - 8, y + 1, z2 - 8, "light_blue_stained_glass");
        b.boite(x1 + 8, y, z1 + 8, x2 - 8, y, z2 - 8, "sea_lantern");
        b.bloc((x1 + x2) / 2, y + 2, (z1 + z2) / 2, "end_rod[facing=up]");
        // les cartes au mur (des bannières et des tables de cartographie)
        for (int z = z1 + 2; z <= z2 - 2; z += 4) {
            b.bloc(x1, y + 1, z, "cartography_table");
            b.bloc(x1, y + 2, z, Etats.dalle("spruce_slab", "bottom"));
        }
        // une rambarde autour du trou de l'échelle
        b.bloc(x2 - 1, y + 1, 3, "iron_bars");
        b.bloc(x2 - 1, y + 1, 5, "iron_bars");
    }

    private void dortoir(int x1, int z1, int x2, int z2, int y) {
        b.sol(x1, z1, x2, z2, y, "gray_wool");
        // des lits superposés le long des murs, avec un casier entre deux
        String[] draps = {"blue", "red", "green", "yellow", "purple", "orange"};
        int k = 0;
        for (int x = x1 + 1; x <= x2 - 1; x += 4) {
            b.lit(x, y, z1, draps[k % draps.length], "north");
            b.lit(x, y, z2 - 1, draps[(k + 3) % draps.length], "south");
            b.bloc(x + 1, y + 1, z1, "barrel[facing=south,open=false]");
            b.bloc(x + 1, y + 1, z2, "barrel[facing=north,open=false]");
            b.bloc(x + 1, y + 2, z1, Etats.lanterne("lantern", false));
            k++;
        }
        b.tapis(x1 + 3, z1 + 4, x2 - 3, z2 - 4, y, "light_gray", "gray");
        b.table((x1 + x2) / 2, y, (z1 + z2) / 2, "spruce");
        b.chaise((x1 + x2) / 2 - 1, y, (z1 + z2) / 2, "spruce", "east");
    }

    private void sport(int x1, int z1, int x2, int z2, int y) {
        b.sol(x1, z1, x2, z2, y, "green_terracotta");
        for (int x = x1 + 2; x <= x2 - 2; x++) {
            b.bloc(x, y, (z1 + z2) / 2, "white_terracotta");
        }
        // le panier de basket et des tapis de sol
        b.boite(x1, y + 1, (z1 + z2) / 2, x1, y + 3, (z1 + z2) / 2, "andesite_wall");
        b.bloc(x1 + 1, y + 3, (z1 + z2) / 2, "orange_stained_glass_pane");
        b.boite(x2 - 4, y + 1, z1 + 2, x2 - 2, y + 1, z1 + 2, "blue_wool");
        b.boite(x2 - 4, y + 1, z2 - 2, x2 - 2, y + 1, z2 - 2, "red_wool");
        b.bloc(x2, y + 1, z1, "target");
        b.bloc(x2, y + 1, z2, "target");
    }

    private void infirmerie(int x1, int z1, int x2, int z2, int y) {
        b.sol(x1, z1, x2, z2, y, "white_concrete");
        for (int x = x1 + 2; x <= x2 - 2; x += 4) {
            b.lit(x, y, z1, "white", "north");
            b.bloc(x + 1, y + 1, z1, "white_concrete");
            b.bloc(x + 1, y + 2, z1, "brewing_stand[has_bottle_0=true,has_bottle_1=false,has_bottle_2=false]");
            b.bloc(x, y + 3, z1, "white_stained_glass_pane");
        }
        // un rideau (bannières) et le bureau du médecin
        b.boite(x2 - 4, y + 1, z2, x2, y + 1, z2, "quartz_block");
        b.bloc(x2 - 2, y + 2, z2, Etats.bougies("red_candle", 1, true));
        b.bloc(x1, y + 1, z2, "water_cauldron[level=2]");
        b.bloc(x1 + 1, y + 1, z2, "potted_white_tulip");
    }

    private void serre(int x1, int z1, int x2, int z2, int y) {
        // des bacs de culture sous des lampes violettes
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            for (int x = x1 + 2; x <= x2 - 2; x++) {
                if (x == 0 || x == 1) {
                    continue;
                }
                b.bloc(x, y, z, "farmland[moisture=7]");
                b.bloc(x, y + 1, z, switch (Math.floorMod(x, 4)) {
                    case 0 -> "wheat[age=7]";
                    case 1 -> "carrots[age=7]";
                    case 2 -> "potatoes[age=7]";
                    default -> "beetroots[age=3]";
                });
            }
        }
        for (int x = x1 + 2; x <= x2 - 2; x += 4) {
            for (int z = z1 + 2; z <= z2 - 2; z += 6) {
                b.bloc(x, y + H + 1, z, "pearlescent_froglight[axis=y]");
            }
        }
        b.bloc(x1, y + 1, z1, "composter[level=4]");
        b.bloc(x2, y + 1, z2, "water_cauldron[level=3]");
        b.planteHaute(x2, y, z1);
    }

    private void cantine(int x1, int z1, int x2, int z2, int y) {
        b.damier(x1, z1, x2, z2, y, "white_terracotta", "cyan_terracotta");
        // les longues tables
        for (int z = z1 + 3; z <= z2 - 3; z += 5) {
            b.longueTable(x1 + 4, z, x2 - 6, z, y, "smooth_quartz_slab");
            for (int x = x1 + 4; x <= x2 - 6; x += 2) {
                b.chaise(x, y, z - 1, "birch", "south");
                b.chaise(x, y, z + 1, "birch", "north");
            }
        }
        // le comptoir et la cuisine
        b.boite(x2 - 2, y + 1, z1 + 1, x2 - 2, y + 1, z2 - 1, "stripped_birch_wood[axis=z]");
        b.vider(x2 - 2, y + 1, (z1 + z2) / 2, x2 - 2, y + 1, (z1 + z2) / 2);
        b.bloc(x2, y + 1, z1 + 2, "smoker[facing=west,lit=true]");
        b.bloc(x2, y + 1, z1 + 4, "furnace[facing=west,lit=true]");
        b.bloc(x2, y + 1, z2 - 2, "water_cauldron[level=3]");
        b.bloc(x2 - 2, y + 2, z1 + 3, "cake[bites=0]");
    }

    private void radio(int x1, int z1, int x2, int z2, int y) {
        // les postes radio, les antennes et un grand plan des ondes
        for (int x = x1 + 2; x <= x2 - 2; x += 3) {
            pupitre(x, y, z2, "note_block[instrument=bit,note=12,powered=false]");
            b.chaise(x, y, z2 - 1, "warped", "south");
        }
        b.boite(x1, y + 1, z1, x1, y + 3, z1, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        b.bloc(x2, y + 1, z1, "jukebox[has_record=false]");
        b.bloc(x2 - 1, y + 1, z1, "observer[facing=south,powered=false]");
        b.bloc(x2 - 1, y + 2, z1, "redstone_lamp[lit=true]");
    }

    // ════════════════════════════════════════════════════════════
    //  Les escaliers entre les niveaux
    // ════════════════════════════════════════════════════════════

    private void liaisons() {
        // couloir nord-sud ouest : descend vers le sud ; couloir nord-sud est : vers le nord
        b.escalier(-15, 19, Y_BAS, "south", 3, Y_HAUT - Y_BAS, "polished_andesite_stairs", "polished_andesite");
        b.escalier(15, -19, Y_BAS, "north", 3, Y_HAUT - Y_BAS, "polished_andesite_stairs", "polished_andesite");
        // les trémies sont bordées d'une rambarde du côté où l'on n'arrive pas
        for (int x = -15; x <= -13; x++) {
            b.bloc(x, Y_HAUT + 1, 18, "iron_bars");
        }
        for (int x = 13; x <= 15; x++) {
            b.bloc(x, Y_HAUT + 1, -18, "iron_bars");
        }
    }

    private void lumieres() {
        for (Espace e : espaces) {
            int pas = e.mur.equals(PAROI) ? 4 : 3; // assez de lumière pour voir qui approche
            for (int x = e.x1 + 2; x <= e.x2 - 1; x += pas) {
                for (int z = e.z1 + 2; z <= e.z2 - 1; z += pas) {
                    int y = e.y + e.h + 1;
                    if (b.m.est(x, y, z, e.plafond) && b.m.vide(x, y - 1, z)) {
                        b.bloc(x, y, z, e.mur.equals(PAROI) ? "waxed_copper_bulb[lit=true,powered=false]"
                                : "sea_lantern");
                    }
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les points
    // ════════════════════════════════════════════════════════════

    private void points() {
        // un départ par salle (en bas et en haut), dans l'atrium, le hangar et les couloirs
        int[][] cellules = {{0, 0}, {1, 0}, {2, 0}, {2, 1}, {0, 2}, {1, 2}, {2, 2}};
        for (int[] c : cellules) {
            int mx = (ax(c[0]) + bx(c[0])) / 2;
            int mz = (az(c[1]) + bz(c[1])) / 2;
            b.departLibre(mx + 2, Y_BAS, mz + (c[1] == 0 ? 3 : -2), 0);
            b.departLibre(mx - 3, Y_HAUT, mz + 1, 180);
        }
        b.departLibre(-7, Y_BAS, 3, 90);
        b.departLibre(9, Y_HAUT, -10, -90);
        b.departLibre(-30, Y_BAS, 7, 90);
        b.departLibre(-42, Y_BAS, 22, 0);
        b.departLibre(42, Y_BAS, -22, 180);
        b.departLibre(0, Y_BAS, -32, 0);
        // l'or : dans chaque salle, en haut et en bas, plus les couloirs et l'atrium
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (j == 1 && i < 2) {
                    continue;
                }
                int x1 = ax(i);
                int x2 = bx(i);
                int z1 = az(j);
                int z2 = bz(j);
                b.orLibre(x1 + 1, Y_BAS, z1 + 1 + (j == 0 ? 1 : 0));
                b.orLibre(x2 - 1, Y_BAS, z2 - 1);
                b.orLibre(x1 + 1, Y_HAUT, z2 - 1);
                b.orLibre(x2 - 1, Y_HAUT, z1 + 1 + (i == 0 && j == 0 ? 1 : 0));
            }
        }
        int[][] couloirs = {{-42, -30}, {42, 30}, {-42, 30}, {42, -30}, {-14, 0}, {14, 8}, {-28, -14}, {28, 14},
                {0, 32}, {-25, -32}, {25, 32}};
        for (int[] o : couloirs) {
            b.orLibre(o[0], Y_BAS, o[1]);
        }
        int[][] haut = {{-14, -25}, {14, 25}, {-30, 14}, {30, -14}, {0, 10}, {-10, -10}, {10, 10}};
        for (int[] o : haut) {
            b.orLibre(o[0], Y_HAUT, o[1]);
        }
        b.orLibre(-3, Y_BAS, 8);
        b.orLibre(8, Y_BAS, -3);
        b.orLibre(-38, Y_BAS, -6);
        b.orLibre(-20, Y_BAS, 8);
        b.orLibre(-38, Y_HAUT, 0);
    }
}
