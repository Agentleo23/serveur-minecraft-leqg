package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import static fr.leqg.minijeux.jeux.cachecache.Atelier.ALGUES;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.CIBLE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.COMPOSTEUR;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.ENCLUME;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.ETABLI;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.FOIN;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.FORGERON;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.FUMOIR;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.LANTERNE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.MELON;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.METIER;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.TONNEAU;

/**
 * « L'Entrepôt du QG » (logique pure) : un grand entrepôt de briques en plein jour.
 * <ul>
 *   <li>le <b>grand hall</b> au nord : quatre rangées de rayonnages sur trois étages (on y grimpe par des échelles),
 *       pleins de tonneaux, de bottes de foin, de ballots d'algues, de sacs de grain et de caisses de melons ;</li>
 *   <li>la <b>zone d'expédition</b> au milieu : des conteneurs ouverts, des palettes entassées ;</li>
 *   <li>l'<b>atelier</b> (sud-ouest) : établis, enclumes, tables de forgeron ;</li>
 *   <li>la <b>couture</b> (sud-ouest) : des métiers à tisser et des ballots de laine ;</li>
 *   <li>la <b>salle de pause</b> sous la <b>mezzanine des bureaux</b> (sud-est), et le <b>stand de tir</b> et ses
 *       cibles ;</li>
 *   <li>la <b>cour de chargement</b> au sud : deux camions ouverts, des palettes, la guérite du gardien.</li>
 * </ul>
 * La salle d'attente des chercheurs est sous l'entrepôt. Murs invisibles tout autour.
 */
final class DessinEntrepot {

    static final int Y = 64;
    static final int G = 44;
    static final int Y_PLAFOND = Y + 20;
    static final int COLLINES = 70;

    static final int X1 = -38;
    static final int X2 = 38;
    static final int Z1 = -32;
    static final int Z2 = 24;
    /** Le haut des murs (le toit est juste au-dessus). */
    static final int H = 15;
    /** Le plancher de la mezzanine. */
    static final int MEZ = Y + 5;

    /** Aucune case où l'on marche à l'abri n'est plus sombre que ça (des lanternes sont accrochées sinon). */
    static final int ECLAIRAGE = 7;

    private final Atelier a;

    private DessinEntrepot(long graine) {
        this.a = new Atelier(graine ^ 0x454E5452L);
    }

    static PlanCache dessiner(long graine) {
        DessinEntrepot d = new DessinEntrepot(graine);
        d.deguisements();
        d.terrain();
        d.batiment();
        d.rayonnages();
        d.expedition();
        d.atelier();
        d.couture();
        d.mezzanine();
        d.stand();
        d.cour();
        d.dehors();
        d.zones();
        d.departs();
        d.a.salleAttente(0, Y - 20, 0, "polished_andesite", "smooth_stone", "bureau");
        d.a.sortie(0, Y, -2, 180f);
        d.a.sortie(-20, Y, -2, 180f);
        d.a.sortie(20, Y, -2, 180f);
        d.a.sortie(0, Y, 30, 180f);
        d.a.eclairerLeNoir(new int[]{-G + 1, Y + 1, -G + 1, G - 1, Y_PLAFOND - 1, G - 1}, true, ECLAIRAGE, "lantern");
        d.a.degagerDeparts();
        d.a.b.enclos(-G, Y + 1, -G, G, Y_PLAFOND, G);
        d.a.m.relier();
        d.a.b.orienter(0, 0);
        PlanArene.Point spect = new PlanArene.Point(0.5, Y + 32, 60.5, 180f, 30f);
        return new PlanCache(CarteCacheCache.ENTREPOT, d.a.m, d.a.b.departs, d.a.salle, d.a.sorties, spect, 6000,
                new int[]{-G + 1, Y + 1, -G + 1, G - 1, Y_PLAFOND - 1, G - 1},
                java.util.List.copyOf(d.a.deguisements.values()), d.a.b.ornements, d.a.zones);
    }

    private void deguisements() {
        a.deguisement("tonneau", "un tonneau", TONNEAU);
        a.deguisement("foin", "une botte de foin", FOIN);
        a.deguisement("algues", "un ballot d'algues", ALGUES);
        a.deguisement("composteur", "un sac de grain", COMPOSTEUR);
        a.deguisement("melon", "une caisse de melons", MELON);
        a.deguisement("etabli", "un établi", ETABLI);
        a.deguisement("enclume", "une enclume", ENCLUME);
        a.deguisement("forgeron", "une table de forgeron", FORGERON);
        a.deguisement("metier", "un métier à tisser", METIER);
        a.deguisement("fumoir", "un fumoir", FUMOIR);
        a.deguisement("cible", "une cible", CIBLE);
        a.deguisement("lanterne", "une lanterne", LANTERNE);
    }

    // ════════════════════════════════════════════════════════════
    //  Le terrain : une zone industrielle, des collines au loin
    // ════════════════════════════════════════════════════════════

    private void terrain() {
        for (int x = -COLLINES; x <= COLLINES; x++) {
            for (int z = -COLLINES; z <= COLLINES; z++) {
                int loin = Math.max(Math.abs(x), Math.abs(z));
                boolean dedans = loin <= G;
                int h = dedans ? 0 : (int) Math.round(1.3 * Math.sin(x * 0.15) + 1.1 * Math.cos(z * 0.19)
                        + Math.max(0, loin - G) / 3.0);
                int top = Y + Math.max(0, h);
                a.b.boite(x, Y - 4, z, x, top - 1, z, "dirt");
                a.bloc(x, Y - 5, z, "stone");
                if (dedans) {
                    double t = a.r.nextDouble();
                    a.bloc(x, top, z, t < 0.7 ? "gray_concrete_powder" : t < 0.9 ? "gravel" : "andesite");
                } else {
                    a.bloc(x, top, z, "grass_block[snowy=false]");
                    if (loin > G + 4 && a.r.nextDouble() < 0.025) {
                        a.arbre(x, top, z, 5 + a.r.nextInt(3), "birch_log", "birch_leaves");
                    } else if (a.r.nextDouble() < 0.07) {
                        a.siVide(x, top + 1, z, "short_grass");
                    }
                }
            }
        }
        // deux cheminées d'usine au loin
        for (int[] c : new int[][]{{-58, -52}, {54, -60}}) {
            a.b.p.cylindre(c[0], c[1], Y, Y + 30, 2.6, "bricks");
            a.b.p.cylindre(c[0], c[1], Y + 28, Y + 30, 1.6, "black_concrete");
            a.b.p.cylindre(c[0], c[1], Y + 24, Y + 24, 3.0, "red_terracotta");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le bâtiment
    // ════════════════════════════════════════════════════════════

    private void batiment() {
        a.b.boite(X1, Y - 1, Z1, X2, Y, Z2, "stone");
        a.coque(X1, Z1, X2, Z2, Y, H, "bricks", "polished_andesite", "polished_andesite");
        // un soubassement de pierre et des piliers de briques plus foncées
        for (int x = X1; x <= X2; x++) {
            for (int z : new int[]{Z1, Z2}) {
                a.bloc(x, Y + 1, z, "stone_bricks");
            }
        }
        for (int z = Z1; z <= Z2; z++) {
            for (int x : new int[]{X1, X2}) {
                a.bloc(x, Y + 1, z, "stone_bricks");
            }
        }
        for (int x = X1; x <= X2; x += 8) {
            a.b.p.colonne(x, Z1, Y + 1, Y + H, "mud_bricks");
            a.b.p.colonne(x, Z2, Y + 1, Y + H, "mud_bricks");
        }
        for (int z = Z1; z <= Z2; z += 8) {
            a.b.p.colonne(X1, z, Y + 1, Y + H, "mud_bricks");
            a.b.p.colonne(X2, z, Y + 1, Y + H, "mud_bricks");
        }
        // les hautes fenêtres
        a.fenetres(X1, Z1, X2, Z1, Y + 10, 4, "glass_pane");
        a.fenetres(X1, Z2, X2, Z2, Y + 10, 4, "glass_pane");
        a.fenetres(X1, Z1, X1, Z2, Y + 10, 4, "glass_pane");
        a.fenetres(X2, Z1, X2, Z2, Y + 10, 4, "glass_pane");
        // le toit : des tôles, des poutres, des verrières
        for (int x = X1; x <= X2; x++) {
            for (int z = Z1; z <= Z2; z++) {
                boolean verriere = Math.floorMod(x, 12) >= 4 && Math.floorMod(x, 12) <= 6 && z > Z1 + 2 && z < Z2 - 2;
                a.bloc(x, Y + H + 1, z, verriere ? "glass" : "smooth_stone");
            }
        }
        for (int x = X1 + 6; x <= X2 - 6; x += 12) {
            for (int z = Z1 + 1; z <= Z2 - 1; z++) {
                a.bloc(x, Y + H, z, "stripped_spruce_log[axis=z]");
            }
        }
        // les lumières du plafond (lanternes au bout de longues chaînes)
        for (int x = X1 + 6; x <= X2 - 6; x += 12) {
            for (int z = Z1 + 4; z <= Z2 - 4; z += 8) {
                a.b.suspension(x, Y + H, z, 4, "lantern");
            }
        }
        // le sol : des bandes jaunes le long des allées
        for (int x = X1 + 1; x <= X2 - 1; x++) {
            a.bloc(x, Y, -2, "yellow_concrete");
            a.bloc(x, Y, -1, "smooth_stone");
        }
        for (int z = Z1 + 1; z <= Z2 - 1; z++) {
            a.bloc(-1, Y, z, "yellow_concrete");
            a.bloc(1, Y, z, "yellow_concrete");
        }
        // les quatre grandes portes de quai (sud) et les deux petites portes
        for (int x : new int[]{-30, -12, 10, 26}) {
            a.b.passage(x, Z2, x + 3, Z2, Y + 1, 4);
            for (int xx = x - 1; xx <= x + 4; xx++) {
                a.bloc(xx, Y + 5, Z2, "iron_block");
                a.bloc(xx, Y + 6, Z2 + 1, Etats.dalle("smooth_stone_slab", "bottom"));
            }
            a.bloc(x - 1, Y + 4, Z2 + 1, LANTERNE);
        }
        a.b.passage(X1, 8, X1, 9, Y + 1, 3);
        a.b.passage(X2, -16, X2, -15, Y + 1, 3);
        a.b.pancarte(-1, Y + 3, Z2 + 1, "spruce", "south", "gold", "<bold>Entrepôt", "du QG",
                "Quais de", "chargement");
    }

    // ════════════════════════════════════════════════════════════
    //  Les rayonnages du grand hall
    // ════════════════════════════════════════════════════════════

    private void rayonnages() {
        String[] objets = {TONNEAU, TONNEAU, FOIN, ALGUES, COMPOSTEUR, MELON, LANTERNE};
        int[][] rangees = {{-36, -23}, {-21, -8}, {8, 21}, {23, 36}};
        for (int z = -29; z <= -11; z += 6) {
            for (int[] r : rangees) {
                a.rayonnage(r[0], z, r[1], z + 2, Y, 3, 4, "spruce_log[axis=y]", "spruce_planks", 0.45, objets);
                // une échelle au bout de chaque rayonnage, pour grimper aux étages
                boolean ouest = r[0] < 0;
                int ex = ouest ? r[0] - 1 : r[1] + 1;
                a.b.echelle(ex, z + 1, Y + 1, Y + 12, ouest ? "west" : "east");
                // une pancarte de rangée
                a.b.pancarte(ouest ? r[1] + 1 : r[0] - 1, Y + 3, z + 1, "spruce", ouest ? "east" : "west",
                        "black", "<bold>Allée " + (char) ('A' + (z + 29) / 6), "", "", "");
            }
        }
        // des palettes et des transpalettes dans l'allée du milieu
        for (int z = -29; z <= -9; z += 5) {
            a.bloc(-5, Y + 1, z, Etats.dalle("spruce_slab", "bottom"));
            a.bloc(5, Y + 1, z + 2, Etats.dalle("spruce_slab", "bottom"));
            a.siVide(-6, Y + 1, z + 1, a.r.nextBoolean() ? TONNEAU : FOIN);
            a.siVide(6, Y + 1, z + 3, a.r.nextBoolean() ? ALGUES : MELON);
        }
        // le chariot élévateur
        chariot(-3, -20, "south");
        chariot(3, -12, "north");
        // le long du mur nord : des tas de foin et d'algues
        a.tas(-36, Z1 + 1, -30, Z1 + 2, Y, 3, FOIN);
        a.tas(-27, Z1 + 1, -21, Z1 + 2, Y, 3, ALGUES);
        a.tas(21, Z1 + 1, 27, Z1 + 2, Y, 3, FOIN);
        a.tas(30, Z1 + 1, 36, Z1 + 2, Y, 3, ALGUES);
        for (int x = -19; x <= 19; x += 2) {
            if (Math.abs(x) <= 2) {
                continue;
            }
            a.siVide(x, Y + 1, Z1 + 1, x % 4 == 1 || x % 4 == -3 ? COMPOSTEUR : TONNEAU);
        }
    }

    /** Un chariot élévateur jaune (décor) tourné vers {@code face}. */
    private void chariot(int x, int z, String face) {
        int dx = Etats.dx(face);
        int dz = Etats.dz(face);
        a.bloc(x, Y + 1, z, "yellow_concrete");
        a.bloc(x - dx, Y + 1, z - dz, "yellow_concrete");
        a.bloc(x - dx, Y + 2, z - dz, Etats.escalier("smooth_sandstone_stairs", face, false));
        a.bloc(x, Y + 2, z, "iron_bars");
        a.bloc(x, Y + 3, z, "iron_bars");
        a.bloc(x + dx, Y + 1, z + dz, Etats.dalle("spruce_slab", "bottom"));
        a.bloc(x - 2 * dx, Y + 1, z - 2 * dz, "black_concrete");
    }

    // ════════════════════════════════════════════════════════════
    //  La zone d'expédition (au milieu, au sud du hall)
    // ════════════════════════════════════════════════════════════

    private void expedition() {
        conteneur(-17, 4, 7, "blue", "east", new String[]{TONNEAU, MELON, COMPOSTEUR});
        conteneur(-17, 14, 7, "red", "east", new String[]{FOIN, ALGUES, TONNEAU}, true);
        conteneur(11, 4, 7, "green", "west", new String[]{MELON, TONNEAU, ALGUES});
        conteneur(11, 14, 7, "orange", "west", new String[]{COMPOSTEUR, FOIN, LANTERNE});
        // des palettes entassées au milieu
        a.tas(-6, 3, -3, 6, Y, 3, FOIN);
        a.tas(3, 3, 6, 6, Y, 3, ALGUES);
        a.tas(-6, 13, -3, 16, Y, 2, TONNEAU);
        a.tas(3, 13, 6, 16, Y, 2, MELON);
        a.semer(-8, 8, 8, 11, Y, 0.06, TONNEAU, COMPOSTEUR, LANTERNE);
        for (int z = 1; z <= 22; z += 7) {
            a.siVide(-9, Y + 1, z, LANTERNE);
            a.siVide(9, Y + 1, z, LANTERNE);
        }
    }

    /**
     * Un conteneur de {@code longueur} blocs (selon x), 3 de large et 3 de haut à l'intérieur, en béton de couleur avec
     * des nervures, ouvert à un bout ({@code ouvert} : « east » ou « west ») ; des marchandises le long des parois.
     */
    private void conteneur(int x, int z, int longueur, String couleur, String ouvert, String[] objets) {
        conteneur(x, z, longueur, couleur, ouvert, objets, false);
    }

    /**
     * Le même, et {@code flanc} : grand ouvert aussi sur son long côté sud, plein de marchandises jusqu'en haut (on
     * le voit de loin : un bon coin pour se fondre dans le tas).
     */
    private void conteneur(int x, int z, int longueur, String couleur, String ouvert, String[] objets,
                           boolean flanc) {
        int x2 = x + longueur - 1;
        a.b.boite(x, Y + 1, z - 2, x2, Y + 4, z + 2, couleur + "_concrete");
        // des nervures sur toute la hauteur, une sur deux
        for (int xx = x; xx <= x2; xx += 2) {
            for (int zz : new int[]{z - 2, z + 2}) {
                a.b.p.colonne(xx, zz, Y + 1, Y + 4, couleur + "_terracotta");
            }
        }
        for (int zz = z - 2; zz <= z + 2; zz += 2) {
            a.b.p.colonne(x, zz, Y + 1, Y + 4, couleur + "_terracotta");
            a.b.p.colonne(x2, zz, Y + 1, Y + 4, couleur + "_terracotta");
        }
        // un rebord sur le toit
        for (int xx = x; xx <= x2; xx++) {
            a.bloc(xx, Y + 5, z - 2, Etats.dalle("smooth_stone_slab", "bottom"));
            a.bloc(xx, Y + 5, z + 2, Etats.dalle("smooth_stone_slab", "bottom"));
        }
        for (int zz = z - 1; zz <= z + 1; zz++) {
            a.bloc(x, Y + 5, zz, Etats.dalle("smooth_stone_slab", "bottom"));
            a.bloc(x2, Y + 5, zz, Etats.dalle("smooth_stone_slab", "bottom"));
        }
        int bout = "east".equals(ouvert) ? x2 : x;
        int ferme = "east".equals(ouvert) ? x : x2;
        int sens = "east".equals(ouvert) ? 1 : -1;
        a.b.vider(x + 1, Y + 1, z - 1, x2 - 1, Y + 3, z + 1);
        a.b.vider(bout, Y + 1, z - 1, bout, Y + 3, z + 1);
        // les deux battants grands ouverts
        for (int zz : new int[]{z - 2, z + 2}) {
            int dz = zz < z ? -1 : 1;
            for (int yy = Y + 1; yy <= Y + 4; yy++) {
                a.bloc(bout + sens, yy, zz + dz, couleur + "_terracotta");
            }
        }
        // les portes fermées de l'autre bout, avec leurs barres de verrouillage
        for (int zz : new int[]{z - 1, z + 1}) {
            for (int yy = Y + 1; yy <= Y + 3; yy++) {
                a.bloc(ferme - sens, yy, zz, "lightning_rod[facing=up,powered=false,waterlogged=false]");
            }
        }
        a.bloc(ferme - sens, Y + 2, z, "iron_bars");
        int fond = "east".equals(ouvert) ? x + 1 : x2 - 1;
        if (flanc) {
            a.b.vider(x + 1, Y + 1, z + 2, x2 - 1, Y + 3, z + 2);
            for (int xx = x + 1; xx <= x2 - 1; xx++) {
                a.pile(xx, Y, z - 1, objets[a.r.nextInt(objets.length)], 3);
                if ((xx & 1) == 0) {
                    a.pile(xx, Y, z, objets[a.r.nextInt(objets.length)], 1 + a.r.nextInt(2));
                }
            }
            return;
        }
        for (int i = 0; i < longueur - 3; i++) {
            int xx = fond + sens * i;
            if (i % 2 == 0) {
                a.bloc(xx, Y + 1, z - 1, objets[a.r.nextInt(objets.length)]);
            }
            if (i % 2 == 1 || i == 0) {
                a.bloc(xx, Y + 1, z + 1, objets[a.r.nextInt(objets.length)]);
            }
        }
        a.bloc(fond, Y + 2, z - 1, objets[0]);
    }

    // ════════════════════════════════════════════════════════════
    //  L'atelier et la couture (sud-ouest)
    // ════════════════════════════════════════════════════════════

    private void atelier() {
        int x1 = X1 + 1;
        int x2 = -22;
        int z1 = 1;
        int z2 = 11;
        a.b.mur(x2, z1, x2, z2, Y + 1, Y + 3, "spruce_planks");
        a.b.passage(x2, 5, x2, 7, Y + 1, 3);
        a.b.mur(x1, z2 + 1, x2, z2 + 1, Y + 1, Y + 3, "spruce_planks");
        a.b.passage(-30, z2 + 1, -28, z2 + 1, Y + 1, 3);
        a.b.parquet(x1, z1, x2 - 1, z2, Y, "spruce_planks", "stripped_spruce_log[axis=x]", true);
        a.b.pancarte(x2 + 1, Y + 3, 4, "spruce", "east", "gold", "<bold>Atelier", "", "Ici on répare", "tout");
        // le long des murs : établis, tables de forgeron, enclumes
        for (int x = x1 + 1; x <= x2 - 2; x++) {
            a.bloc(x, Y + 1, z1, switch (Math.floorMod(x, 4)) {
                case 0 -> ETABLI;
                case 1 -> FORGERON;
                case 2 -> ENCLUME;
                default -> ETABLI;
            });
        }
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            a.bloc(x1, Y + 1, z, Math.floorMod(z, 3) == 0 ? ENCLUME : Math.floorMod(z, 3) == 1 ? FORGERON : TONNEAU);
        }
        // deux îlots de travail
        for (int x : new int[]{-33, -27}) {
            a.bloc(x, Y + 1, 5, ETABLI);
            a.bloc(x + 1, Y + 1, 5, FORGERON);
            a.bloc(x, Y + 1, 8, ENCLUME);
            a.bloc(x + 1, Y + 1, 8, ETABLI);
        }
        a.bloc(-23, Y + 1, z2, ENCLUME);
        a.bloc(-24, Y + 1, z2, ENCLUME);
        a.bloc(-35, Y + 1, z2, ENCLUME);
        a.bloc(-33, Y + 1, z2, ENCLUME);
        a.bloc(-25, Y + 1, z2, FORGERON);
        // des enclumes neuves en attente de livraison, dans la cour
        for (int x = -16; x <= -10; x += 3) {
            a.bloc(x, Y + 1, 41, ENCLUME);
            a.bloc(x + 1, Y + 1, 39, FORGERON);
        }
        a.bloc(-37, Y + 1, z1, FORGERON);
        a.bloc(-21 - 1, Y + 1, z1 - 2, FORGERON);
        a.bloc(-23, Y + 1, z1, LANTERNE);
        a.bloc(x1, Y + 1, z2, LANTERNE);
        a.b.suspension(-30, Y + H, 6, 8, "lantern");
        // des outils au mur (cadres)
        a.b.cadre(-30, Y + 3, z1 - 1, "south", "iron_pickaxe");
        a.b.cadre(-26, Y + 3, z1 - 1, "south", "iron_axe");
    }

    private void couture() {
        int x1 = X1 + 1;
        int x2 = -22;
        int z1 = 13;
        int z2 = Z2 - 1;
        a.b.mur(x2, z1, x2, z2, Y + 1, Y + 3, "spruce_planks");
        a.b.passage(x2, 17, x2, 19, Y + 1, 3);
        a.b.tapis(x1 + 2, z1 + 2, x2 - 3, z2 - 2, Y, "light_blue", "blue");
        // des rangées de métiers à tisser, face au sud
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            for (int x = x1 + 2; x <= x2 - 3; x += 2) {
                a.bloc(x, Y + 1, z, METIER);
            }
        }
        // des ballots de laine et des sacs le long des murs
        for (int x = x1; x <= x2 - 1; x++) {
            String[] laines = {"white_wool", "light_blue_wool", "pink_wool", "yellow_wool"};
            if (Math.floorMod(x, 3) == 0) {
                a.pile(x, Y, z2, laines[Math.floorMod(x, 4)], 2);
            } else if (Math.floorMod(x, 3) == 1) {
                a.bloc(x, Y + 1, z2, COMPOSTEUR);
            }
        }
        for (int z = z1; z <= z2 - 1; z += 2) {
            a.bloc(x1, Y + 1, z, Math.floorMod(z, 4) == 1 ? TONNEAU : METIER);
        }
        a.b.mannequin(x2 - 2, Y, z1 + 1, 180f, "red");
        a.b.mannequin(x2 - 2, Y, z2 - 1, 0f, "blue");
        a.bloc(x2 - 1, Y + 1, z1, LANTERNE);
        a.b.suspension(-30, Y + H, 18, 8, "lantern");
        a.b.pancarte(x2 + 1, Y + 3, 16, "spruce", "east", "gold", "<bold>Couture", "", "Bâches et", "uniformes");
    }

    // ════════════════════════════════════════════════════════════
    //  La mezzanine des bureaux et la salle de pause (sud-est)
    // ════════════════════════════════════════════════════════════

    private void mezzanine() {
        int x1 = 21;
        int x2 = X2 - 1;
        int z1 = 2;
        int z2 = 17;
        // la salle de pause, dessous
        a.b.damier(x1 + 2, z1, x2, z2 - 1, Y, "white_concrete", "light_gray_concrete");
        for (int x = x1 + 2; x <= x2; x += 2) {
            a.bloc(x, Y + 1, z1 + 1, Math.floorMod(x, 6) == 5 ? TONNEAU : FUMOIR);
        }
        a.bloc(x2, Y + 1, z1 + 3, FUMOIR);
        a.bloc(x2, Y + 1, z1 + 4, FUMOIR);
        a.bloc(x2, Y + 1, z1 + 5, MELON);
        a.bloc(x2, Y + 1, z1 + 6, MELON);
        a.bloc(x2, Y + 1, z1 + 8, FUMOIR);
        for (int[] t : new int[][]{{26, 7}, {31, 7}, {26, 12}, {31, 12}}) {
            a.b.table(t[0], Y, t[1], "birch");
            a.b.chaise(t[0] - 1, Y, t[1], "birch", "east");
            a.b.chaise(t[0] + 1, Y, t[1], "birch", "west");
        }
        a.bloc(x1 + 2, Y + 1, z2 - 1, MELON);
        for (int x = x1 + 4; x <= x1 + 8; x += 2) {
            a.bloc(x, Y + 1, z2 - 1, FUMOIR);
        }
        a.bloc(x2, Y + 1, z2 - 1, FUMOIR);
        a.bloc(x2 - 1, Y + 1, z2 - 1, LANTERNE);
        a.b.pancarte(x1 + 1, Y + 3, z1 + 3, "birch", "west", "gold", "<bold>Pause", "", "Café et", "melons");
        // la mezzanine : un plancher sur des piliers, une rambarde, l'escalier
        a.b.sol(x1, z1, x2, z2, MEZ, "spruce_planks");
        for (int x = x1; x <= x2; x += 4) {
            a.b.p.colonne(x, z1, Y + 1, MEZ - 1, "spruce_log[axis=y]");
            a.b.p.colonne(x, z2, Y + 1, MEZ - 1, "spruce_log[axis=y]");
        }
        for (int z = z1; z <= z2; z += 5) {
            a.b.p.colonne(x1, z, Y + 1, MEZ - 1, "spruce_log[axis=y]");
        }
        a.b.escalier(21, 22, Y, "north", 2, 5, "spruce_stairs", "spruce_planks");
        for (int x = x1; x <= x2; x++) {
            a.siVide(x, MEZ + 1, z1, "iron_bars");
            if (x > 22) {
                a.siVide(x, MEZ + 1, z2, "iron_bars");
            }
        }
        for (int z = z1; z <= z2 - 1; z++) {
            a.siVide(x1, MEZ + 1, z, "iron_bars");
        }
        a.b.vider(x1, MEZ + 1, z2, 22, MEZ + 1, z2);
        a.bloc(23, MEZ + 1, z2, "iron_bars");
        // les bureaux, dessus : cloisons vitrées, établis (bureaux), tonneaux (classeurs)
        a.b.mur(29, z1 + 1, 29, z2 - 1, MEZ + 1, MEZ + 3, "white_stained_glass_pane");
        a.b.passage(29, 9, 29, 10, MEZ + 1, 2);
        for (int z = z1 + 2; z <= z2 - 2; z += 4) {
            a.bloc(24, MEZ + 1, z, ETABLI);
            a.b.chaise(25, MEZ, z, "spruce", "west");
            a.bloc(32, MEZ + 1, z, ETABLI);
            a.b.chaise(33, MEZ, z, "spruce", "west");
            a.bloc(x2, MEZ + 1, z, TONNEAU);
            a.bloc(x2, MEZ + 1, z + 1, TONNEAU);
        }
        a.bloc(22, MEZ + 1, z1 + 2, LANTERNE);
        a.bloc(28, MEZ + 1, z1 + 1, LANTERNE);
        a.bloc(28, MEZ + 1, z2 - 1, FUMOIR);
        a.bloc(30, MEZ + 1, z2 - 1, METIER);
        a.bloc(36, MEZ + 1, z2 - 1, LANTERNE);
        a.b.planteHaute(30, MEZ, z1 + 1);
        a.b.pancarte(28, MEZ + 3, z1, "spruce", "south", "gold", "<bold>Bureaux", "", "Direction", "du QG");
    }

    /** Le stand de tir (sud-est, sous la verrière) : des cibles contre le mur, des bottes de foin derrière. */
    private void stand() {
        int x1 = 24;
        int x2 = X2 - 1;
        int z1 = 19;
        int z2 = Z2 - 1;
        // les cibles au fond (est), sur deux hauteurs, avec du foin entre
        for (int z = z1; z <= z2; z++) {
            a.bloc(x2, Y + 1, z, z % 2 == 0 ? CIBLE : FOIN);
            a.bloc(x2, Y + 2, z, z % 2 == 0 ? FOIN : CIBLE);
        }
        // des cibles posées dans le stand, à différentes distances
        for (int x = 28; x <= 34; x += 3) {
            for (int z = z1; z <= z2; z += 2) {
                a.bloc(x, Y + 1, z + (x == 31 && z < z2 ? 1 : 0), CIBLE);
            }
        }
        // le comptoir de tir (des dalles), avec deux passages
        for (int z = z1; z <= z2; z++) {
            if (z != 21) {
                a.bloc(x1 + 1, Y + 1, z, Etats.dalle("spruce_slab", "top"));
            }
        }
        a.bloc(x1, Y + 1, z2, TONNEAU);
        a.bloc(x1, Y + 1, z1, CIBLE);
        a.bloc(x1 + 3, Y + 1, z2, LANTERNE);
        a.b.pancarte(x1 - 1, Y + 3, 20, "spruce", "west", "red", "<bold>Stand de tir", "", "Pas devant", "les cibles !");
        a.b.suspension(31, Y + H, 21, 9, "lantern");
    }

    // ════════════════════════════════════════════════════════════
    //  La cour de chargement (sud)
    // ════════════════════════════════════════════════════════════

    private void cour() {
        // l'asphalte et les places marquées
        for (int x = -G + 1; x < G; x++) {
            for (int z = Z2 + 1; z < G; z++) {
                boolean ligne = z == Z2 + 6 && Math.floorMod(x, 4) < 2;
                a.bloc(x, Y, z, ligne ? "white_concrete" : (x + z) % 7 == 0 ? "gray_concrete" : "black_concrete");
            }
        }
        camion(-24, 30);
        camion(14, 30);
        // des palettes et des tonneaux dans la cour
        a.tas(-8, 36, -4, 39, Y, 2, FOIN);
        a.tas(4, 36, 8, 39, Y, 2, ALGUES);
        a.semer(-40, 26, 40, 42, Y, 0.012, TONNEAU, COMPOSTEUR, MELON);
        for (int x = -40; x <= 40; x += 10) {
            a.b.p.colonne(x, 42, Y + 1, Y + 4, "iron_bars");
            a.bloc(x, Y + 5, 42, LANTERNE);
        }
        // la guérite du gardien
        int gx = 34;
        int gz = 36;
        a.coque(gx, gz, gx + 5, gz + 5, Y, 3, "white_concrete", "gray_concrete", "smooth_stone");
        a.b.sol(gx, gz, gx + 5, gz + 5, Y + 4, "gray_concrete");
        a.b.fenetre(gx, Y + 2, gz + 2, gx, Y + 2, gz + 3, "glass_pane");
        a.b.passage(gx + 2, gz, gx + 3, gz, Y + 1, 2);
        a.bloc(gx + 4, Y + 1, gz + 4, ETABLI);
        a.bloc(gx + 1, Y + 1, gz + 4, TONNEAU);
        a.bloc(gx + 4, Y + 1, gz + 1, LANTERNE);
        // la clôture du terrain (grillage)
        for (int i = -G; i <= G; i++) {
            a.b.p.colonne(i, G, Y + 1, Y + 3, "iron_bars");
            a.b.p.colonne(-G, i, Y + 1, Y + 3, "iron_bars");
            a.b.p.colonne(G, i, Y + 1, Y + 3, "iron_bars");
            a.b.p.colonne(i, -G, Y + 1, Y + 3, "iron_bars");
        }
        // le tour de l'entrepôt : des bennes et des tas
        for (int z = Z1 + 4; z <= Z2 - 4; z += 9) {
            a.siVide(X1 - 2, Y + 1, z, TONNEAU);
            a.siVide(X2 + 2, Y + 1, z, COMPOSTEUR);
            a.siVide(X1 - 3, Y + 1, z + 2, ALGUES);
            a.siVide(X2 + 3, Y + 1, z + 2, FOIN);
        }
        for (int x = X1 + 4; x <= X2 - 4; x += 9) {
            a.siVide(x, Y + 1, Z1 - 2, x % 2 == 0 ? TONNEAU : FOIN);
            a.siVide(x + 2, Y + 1, Z1 - 3, LANTERNE);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le dehors : quais, grandes lettres, toit, château d'eau, palettes, portail
    // ════════════════════════════════════════════════════════════

    /** Les lettres de 3 × 5 (de haut en bas, « # » : un bloc). */
    private static final java.util.Map<Character, String[]> LETTRES = java.util.Map.ofEntries(
            java.util.Map.entry('E', new String[]{"###", "#..", "##.", "#..", "###"}),
            java.util.Map.entry('N', new String[]{"#.#", "###", "###", "#.#", "#.#"}),
            java.util.Map.entry('T', new String[]{"###", ".#.", ".#.", ".#.", ".#."}),
            java.util.Map.entry('R', new String[]{"##.", "#.#", "##.", "#.#", "#.#"}),
            java.util.Map.entry('P', new String[]{"##.", "#.#", "##.", "#..", "#.."}),
            java.util.Map.entry('O', new String[]{"###", "#.#", "#.#", "#.#", "###"}),
            java.util.Map.entry('D', new String[]{"##.", "#.#", "#.#", "#.#", "##."}),
            java.util.Map.entry('U', new String[]{"#.#", "#.#", "#.#", "#.#", "###"}),
            java.util.Map.entry('Q', new String[]{"###", "#.#", "#.#", "#.#", "###"}),
            java.util.Map.entry('G', new String[]{"###", "#..", "#.#", "#.#", "###"}));

    /** La largeur en blocs d'un texte en grandes lettres (3 par lettre, 1 entre deux, 3 pour une espace). */
    static int largeur(String texte) {
        int l = 0;
        for (char c : texte.toCharArray()) {
            l += c == ' ' ? 3 : 4;
        }
        return l - 1;
    }

    /** Un texte en grandes lettres sur le mur sud ({@code z} constant), lu depuis le sud, le bas à {@code y}. */
    private void lettres(String texte, int y, int z, String bloc) {
        int x = -largeur(texte) / 2;
        for (char c : texte.toCharArray()) {
            if (c == ' ') {
                x += 3;
                continue;
            }
            boolean chapeau = c == 'Ô';
            String[] l = LETTRES.get(chapeau ? 'O' : c);
            for (int r = 0; r < 5; r++) {
                for (int k = 0; k < 3; k++) {
                    if (l[r].charAt(k) == '#') {
                        a.bloc(x + k, y + 4 - r, z, bloc);
                    }
                }
            }
            if (c == 'Q') {
                a.bloc(x + 3, y - 1, z, bloc); // la queue du Q (sinon on lit un 9)
            }
            if (chapeau) {
                a.bloc(x, y + 6, z, bloc);
                a.bloc(x + 1, y + 7, z, bloc);
                a.bloc(x + 2, y + 6, z, bloc);
            }
            x += 4;
        }
    }

    private void dehors() {
        // ── les quais : des rideaux de fer relevés, des bandes jaunes et noires, des butoirs ──
        for (int x : new int[]{-30, -12, 10, 26}) {
            for (int xx = x; xx <= x + 3; xx++) {
                a.bloc(xx, Y + 4, Z2, "iron_trapdoor[facing=south,half=top,open=false,powered=false,"
                        + "waterlogged=false]");
                a.bloc(xx, Y, Z2 + 1, (xx & 1) == 0 ? "yellow_concrete" : "black_concrete");
            }
            for (int xx : new int[]{x - 1, x + 4}) {
                for (int yy = Y + 1; yy <= Y + 4; yy++) {
                    a.bloc(xx, yy, Z2, (yy & 1) == 0 ? "yellow_concrete" : "black_concrete");
                }
                a.bloc(xx, Y + 1, Z2 + 1, "black_concrete");
            }
            a.bloc(x + 4, Y + 4, Z2 + 1, LANTERNE);
        }
        // ── « ENTREPÔT DU QG » en grandes lettres sur la façade (les fenêtres de ce côté laissent la place) ──
        for (int x = X1 + 1; x <= X2 - 1; x++) {
            for (int y = Y + 7; y <= Y + 14; y++) {
                if (!a.m.vide(x, y, Z2)) {
                    a.bloc(x, y, Z2, Math.floorMod(x - X1, 8) == 0 ? "mud_bricks" : "bricks");
                }
            }
        }
        lettres("ENTREPÔT DU QG", Y + 7, Z2, "white_concrete");
        // ── le toit : des aérateurs et des tuyaux ──
        for (int x = X1 + 3; x <= X2 - 3; x += 12) {
            for (int z : new int[]{Z1 + 3, Z2 - 3}) {
                a.bloc(x, Y + H + 2, z, "hopper[enabled=true,facing=down]");
                a.bloc(x, Y + H + 3, z, "iron_trapdoor[facing=north,half=bottom,open=false,powered=false,"
                        + "waterlogged=false]");
            }
        }
        for (int z = Z1 + 2; z <= Z2 - 2; z++) {
            a.bloc(X1 + 2, Y + H + 2, z, "lightning_rod[facing=north,powered=false,waterlogged=false]");
        }
        for (int z : new int[]{Z1 + 5, Z2 - 5}) {
            a.b.p.colonne(X1 - 1, z, Y + 1, Y + H + 1, "lightning_rod[facing=up,powered=false,waterlogged=false]");
            a.b.p.colonne(X2 + 1, z, Y + 1, Y + H + 1, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        }
        // ── le château d'eau (nord-est, derrière l'entrepôt) ──
        int cx = 32;
        int cz = -39;
        for (int[] p : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            a.b.p.colonne(cx + p[0], cz + p[1], Y + 1, Y + 7, "stripped_spruce_log[axis=y]");
        }
        for (int yy = Y + 8; yy <= Y + 12; yy++) {
            a.b.p.cylindre(cx, cz, yy, yy, 2.8, yy == Y + 8 || yy == Y + 11 ? "dark_oak_planks" : "spruce_planks");
        }
        a.toitPointu(cx - 2, cz - 2, cx + 2, cz + 2, Y + 13, "dark_oak_stairs", "dark_oak_planks");
        a.b.p.colonne(cx + 3, cz, Y + 1, Y + 7, "iron_bars");
        // ── des îlots de palettes, dans la cour et derrière l'entrepôt ──
        palettes(-36, 36, new String[]{TONNEAU, FOIN});
        palettes(-14, 38, new String[]{MELON, COMPOSTEUR});
        palettes(22, 38, new String[]{FOIN, ALGUES});
        palettes(-30, -38, new String[]{TONNEAU, COMPOSTEUR});
        palettes(-10, -39, new String[]{MELON, FOIN});
        palettes(10, -38, new String[]{ALGUES, TONNEAU});
        // ── un chariot élévateur dehors, prêt à charger ──
        chariot(30, 28, "north");
        // ── le portail d'entrée (fermé) dans le grillage du sud ──
        for (int x : new int[]{-4, 4}) {
            a.b.p.colonne(x, G, Y + 1, Y + 4, "stone_bricks");
            a.bloc(x, Y + 5, G, LANTERNE);
        }
        for (int x = -3; x <= 3; x++) {
            a.bloc(x, Y + 1, G, "spruce_fence_gate[facing=south,in_wall=false,open=false,powered=false]");
            a.bloc(x, Y + 2, G, "spruce_fence_gate[facing=south,in_wall=false,open=false,powered=false]");
            a.m.effacer(x, Y + 3, G);
        }
    }

    /** Un îlot de palettes (dalles d'épicéa) chargé de marchandises en piles. */
    private void palettes(int x, int z, String[] objets) {
        for (int xx = x; xx <= x + 4; xx++) {
            for (int zz = z; zz <= z + 2; zz++) {
                if (!a.m.vide(xx, Y + 1, zz) || !a.m.vide(xx, Y + 2, zz)) {
                    continue;
                }
                boolean charge = (xx + zz & 1) == 0 || a.r.nextDouble() < 0.3;
                if (charge) {
                    a.pile(xx, Y, zz, objets[a.r.nextInt(objets.length)], 1 + a.r.nextInt(2));
                } else {
                    a.bloc(xx, Y + 1, zz, Etats.dalle("spruce_slab", "bottom"));
                }
            }
        }
    }

    private void zones() {
        a.zone("la mezzanine", 21, 2, X2, 17, MEZ, Y + H);
        a.zone("les rayonnages", X1, Z1, X2, -8);
        a.zone("l'atelier", X1, 1, -22, 12);
        a.zone("la couture", X1, 13, -22, Z2);
        a.zone("la salle de pause", 21, 2, X2, 17);
        a.zone("le stand de tir", 23, 18, X2, Z2);
        a.zone("la zone d'expédition", -21, -7, 20, Z2);
        a.zone("le château d'eau", 26, -43, 38, -33);
        a.zone("la cour de chargement", -G, Z2 + 1, G, G);
        a.zone("derrière l'entrepôt", -G, -G, G, G);
    }

    /** Un camion (vers le sud) dont la caisse est ouverte côté entrepôt (nord), avec son chargement. */
    private void camion(int x, int z) {
        // la caisse : x..x+4, z..z+8, plancher à Y+1
        a.b.boite(x, Y + 1, z, x + 4, Y + 5, z + 8, "white_concrete");
        a.b.vider(x + 1, Y + 2, z, x + 3, Y + 4, z + 7);
        for (int xx = x; xx <= x + 4; xx++) {
            a.bloc(xx, Y + 5, z + 4, "light_gray_concrete");
        }
        a.bloc(x + 1, Y + 2, z + 7, TONNEAU);
        a.bloc(x + 2, Y + 2, z + 7, FOIN);
        a.bloc(x + 3, Y + 2, z + 7, TONNEAU);
        a.bloc(x + 1, Y + 2, z + 5, MELON);
        a.bloc(x + 3, Y + 2, z + 4, ALGUES);
        a.bloc(x + 1, Y + 2, z + 2, COMPOSTEUR);
        a.bloc(x + 3, Y + 3, z + 7, FOIN);
        // la cabine
        a.b.boite(x, Y + 1, z + 9, x + 4, Y + 4, z + 11, "red_concrete");
        a.b.fenetre(x + 1, Y + 3, z + 11, x + 3, Y + 3, z + 11, "black_stained_glass");
        a.bloc(x, Y + 3, z + 10, "black_stained_glass");
        a.bloc(x + 4, Y + 3, z + 10, "black_stained_glass");
        // les roues
        for (int zz : new int[]{z + 1, z + 6, z + 10}) {
            a.bloc(x - 1, Y + 1, zz, "black_concrete");
            a.bloc(x + 5, Y + 1, zz, "black_concrete");
        }
        a.bloc(x + 1, Y + 1, z + 12, "white_concrete");
        a.bloc(x + 3, Y + 1, z + 12, "white_concrete");
        a.bloc(x + 1, Y + 2, z + 12, "ochre_froglight[axis=y]");
        a.bloc(x + 3, Y + 2, z + 12, "ochre_froglight[axis=y]");
    }

    private void departs() {
        int[][] d = {{-12, 28}, {-6, 28}, {0, 28}, {6, 28}, {12, 28}, {-14, 33}, {-8, 33}, {8, 33}, {14, 33},
                {-2, 33}, {2, 33}, {-30, 40}, {30, 30}, {-36, 30}, {0, 40}, {-18, 40}, {20, 40}, {26, 34}};
        for (int[] p : d) {
            a.b.departLibre(p[0], Y, p[1], 180);
        }
    }
}
