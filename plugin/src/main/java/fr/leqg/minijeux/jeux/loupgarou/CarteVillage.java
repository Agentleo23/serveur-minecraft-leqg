package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;

/**
 * La carte du Loup-Garou « en rond », « le feu de camp du QG » (logique pure, testée) : une île ronde, au milieu une
 * clairière de terre battue et le feu de camp entouré de galets ; autour du feu, une souche par joueur (sa place,
 * tournée vers le feu), des lanternes derrière. Plus loin, le village décoratif : des maisons à colombages aux toits
 * des couleurs du QG, la mairie et sa cloche, le puits, le mât de la radio du QG rayé rouge et blanc, des cerisiers,
 * des fleurs et des chemins qui mènent au feu.
 */
public final class CarteVillage {

    /** Hauteur du sol de l'île. */
    public static final int SOL = 100;
    /** Rayon de l'île. */
    static final int RAYON_ILE = 38;
    /** Rayon de l'anneau des maisons. */
    static final int RAYON_VILLAGE = 25;
    static final int MAISONS = 7;

    /**
     * La carte d'une partie.
     *
     * @param places      une place par joueur (debout sur sa souche, tourné vers le feu)
     * @param rayon       rayon du cercle des places
     * @param spectateurs au-dessus du cercle, pour les morts et ceux qui regardent
     */
    public record Carte(Maquette maquette, List<PlanArene.Point> places, double rayon, PlanArene.Point spectateurs,
                        double bordure, int rayonChunks, int yElimination) {
    }

    private final Maquette m = new Maquette();
    private final Pinceau p = new Pinceau(m);
    private final Bruit b;

    private CarteVillage(long graine) {
        this.b = new Bruit(graine);
    }

    /** La carte pour {@code joueurs} joueurs (la même graine donne la même carte). */
    public static Carte pour(long graine, int joueurs) {
        return new CarteVillage(graine).dessiner(Math.max(1, Math.min(CompositionsRond.MAX, joueurs)));
    }

    /** Rayon du cercle des places : assez large pour qu'aucune souche ne touche sa voisine. */
    static double rayon(int places) {
        return places <= 6 ? 4.5 : places <= 10 ? 5.5 : 7;
    }

    /** Le point de la place {@code i} sur {@code n} (debout sur la souche, tourné vers le feu). */
    static PlanArene.Point place(int i, int n) {
        double r = rayon(n);
        double a = 2 * Math.PI * i / n - Math.PI / 2;
        int bx = (int) Math.floor(0.5 + r * Math.cos(a));
        int bz = (int) Math.floor(0.5 + r * Math.sin(a));
        double x = bx + 0.5;
        double z = bz + 0.5;
        float yaw = (float) Math.toDegrees(Math.atan2(-(0.5 - x), 0.5 - z));
        return new PlanArene.Point(x, SOL + 2, z, yaw, 12f);
    }

    private Carte dessiner(int joueurs) {
        double r = rayon(joueurs);
        // l'île et sa clairière
        Ile.Forme forme = Ile.ronde(b, 0.5, 0.5, RAYON_ILE, 2.5);
        int e = RAYON_ILE + 4;
        clairiere(r);
        chemins(r);
        Ile.dessiner(m, b, forme, -e, -e, e, e, SOL, 30, 1.1, true);
        // le feu, les places
        feu();
        List<PlanArene.Point> places = new ArrayList<>();
        for (int i = 0; i < joueurs; i++) {
            PlanArene.Point pt = place(i, joueurs);
            places.add(pt);
            siege(pt, i, joueurs, r);
        }
        // le village
        String[] toits = {"cherry", "dark_oak", "spruce", "cherry", "mangrove", "dark_oak", "spruce"};
        for (int i = 0; i < MAISONS; i++) {
            double a = 2 * Math.PI * (i + 0.5) / MAISONS - Math.PI / 2;
            int cx = (int) Math.round(RAYON_VILLAGE * Math.cos(a));
            int cz = (int) Math.round(RAYON_VILLAGE * Math.sin(a));
            maison(cx, cz, i == 0, toits[i % toits.length]);
        }
        puits(-11, 13);
        mat(14, 15);
        arbres();
        fleurs(r);
        m.relier();
        PlanArene.Point spect = new PlanArene.Point(0.5, SOL + 15, 17.5, 180f, 40f);
        return new Carte(m, List.copyOf(places), r, spect, 600, (e >> 4) + 2, SOL - 30);
    }

    // ── la clairière et le feu ──

    private void clairiere(double r) {
        double rc = r + 2.5;
        int n = (int) Math.ceil(rc) + 1;
        for (int x = -n; x <= n + 1; x++) {
            for (int z = -n; z <= n + 1; z++) {
                double d = Math.hypot(x + 0.5 - 0.5, z + 0.5 - 0.5);
                if (d > rc + b.hasard(x, 2, z) * 0.8) {
                    continue;
                }
                double h = b.hasard(x, 5, z);
                m.poser(x, SOL, z, h < 0.45 ? "coarse_dirt" : h < 0.75 ? "podzol[snowy=false]" : h < 0.9
                        ? "rooted_dirt" : "packed_mud");
            }
        }
    }

    private void chemins(double r) {
        for (int i = 0; i < MAISONS; i++) {
            double a = 2 * Math.PI * (i + 0.5) / MAISONS - Math.PI / 2;
            for (double d = r + 2; d <= RAYON_VILLAGE - 4; d += 0.5) {
                int x = (int) Math.floor(0.5 + d * Math.cos(a));
                int z = (int) Math.floor(0.5 + d * Math.sin(a));
                m.poser(x, SOL, z, "dirt_path");
                if (b.hasard(x, 9, z) < 0.5) {
                    m.poser(x + (Math.abs(Math.cos(a)) > 0.7 ? 0 : 1), SOL, z + (Math.abs(Math.cos(a)) > 0.7 ? 1 : 0),
                            "dirt_path");
                }
            }
        }
    }

    private void feu() {
        m.poser(0, SOL, 0, "magma_block");
        m.poser(0, SOL + 1, 0, Etats.feuDeCamp(true, "north"));
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                double d = Math.hypot(x, z);
                if (d >= 1.4 && d <= 2.3) {
                    m.poser(x, SOL, z, b.hasard(x, 1, z) < 0.5 ? "cobblestone" : "mossy_cobblestone");
                    if (b.hasard(x, 4, z) < 0.35) {
                        m.poser(x, SOL + 1, z, b.hasard(x, 6, z) < 0.5 ? "cobblestone_slab[type=bottom,waterlogged=false]"
                                : "mossy_cobblestone_slab[type=bottom,waterlogged=false]");
                    }
                }
            }
        }
    }

    /** Une souche pour la place {@code i}, une lanterne derrière une place sur deux. */
    private void siege(PlanArene.Point pt, int i, int n, double r) {
        int x = (int) Math.floor(pt.x());
        int z = (int) Math.floor(pt.z());
        m.poser(x, SOL, z, "coarse_dirt");
        m.poser(x, SOL + 1, z, Etats.axe(i % 2 == 0 ? "stripped_spruce_log" : "stripped_oak_log", 'y'));
        if (i % 2 == 0 || n <= 6) {
            double a = Math.atan2(z + 0.5 - 0.5, x + 0.5 - 0.5);
            int lx = (int) Math.floor(0.5 + (r + 1.8) * Math.cos(a));
            int lz = (int) Math.floor(0.5 + (r + 1.8) * Math.sin(a));
            if (m.vide(lx, SOL + 1, lz)) {
                Decor.lampadaire(m, lx, SOL, lz, 1, "spruce");
            }
        }
    }

    // ── le village ──

    /**
     * Une maison à colombages tournée vers le feu : murs de calcite, poteaux de chêne noir, toit à deux pans du bois
     * {@code toit}, une porte, des fenêtres, une lanterne. La mairie (plus haute) a une cloche devant sa porte.
     */
    private void maison(int cx, int cz, boolean mairie, String toit) {
        // F : vers le feu ; R : à droite quand on regarde la façade depuis le feu
        int fx;
        int fz;
        if (Math.abs(cx) >= Math.abs(cz)) {
            fx = cx > 0 ? -1 : 1;
            fz = 0;
        } else {
            fx = 0;
            fz = cz > 0 ? -1 : 1;
        }
        int rx = -fz;
        int rz = fx;
        int w = mairie ? 4 : 3; // demi-largeur
        int d = mairie ? 4 : 3; // demi-profondeur
        int h = mairie ? 5 : 4; // hauteur des murs
        String poteau = Etats.axe("stripped_dark_oak_log", 'y');
        for (int u = -w; u <= w; u++) {
            for (int v = -d; v <= d; v++) {
                int x = cx + u * rx - v * fx;
                int z = cz + u * rz - v * fz;
                m.poser(x, SOL, z, "spruce_planks");
                boolean bordU = Math.abs(u) == w;
                boolean bordV = Math.abs(v) == d;
                if (!bordU && !bordV) {
                    for (int y = SOL + 1; y <= SOL + h; y++) {
                        m.effacer(x, y, z);
                    }
                    continue;
                }
                for (int y = SOL + 1; y <= SOL + h; y++) {
                    String bloc = bordU && bordV ? poteau : y == SOL + 1 ? "stone_bricks" : "calcite";
                    if (y == SOL + h && !(bordU && bordV)) {
                        bloc = Etats.axe("stripped_dark_oak_log", bordU ? (rx != 0 ? 'z' : 'x') : (rx != 0 ? 'x' : 'z'));
                    }
                    m.poser(x, y, z, bloc);
                }
            }
        }
        // plafond
        for (int u = -w + 1; u <= w - 1; u++) {
            for (int v = -d + 1; v <= d - 1; v++) {
                m.poser(cx + u * rx - v * fx, SOL + h, cz + u * rz - v * fz, "spruce_planks");
            }
        }
        // toit à deux pans (pente sur u), qui déborde d'un bloc
        String faceG = Etats.face(rx, rz);
        String faceD = Etats.face(-rx, -rz);
        for (int k = 0; k <= w + 1; k++) {
            int y = SOL + h + 1 + k;
            for (int v = -d - 1; v <= d + 1; v++) {
                int ug = -(w + 1) + k;
                int ud = (w + 1) - k;
                if (ug < ud) {
                    m.poser(cx + ug * rx - v * fx, y - 1, cz + ug * rz - v * fz, Etats.escalier(toit + "_stairs", faceG, false));
                    m.poser(cx + ud * rx - v * fx, y - 1, cz + ud * rz - v * fz, Etats.escalier(toit + "_stairs", faceD, false));
                } else if (ug == ud) {
                    m.poser(cx + ug * rx - v * fx, y - 1, cz + ug * rz - v * fz, Etats.dalle(toit + "_slab", "bottom"));
                }
                // pignons pleins sous le toit
                if (Math.abs(v) == d) {
                    for (int u = ug + 1; u < ud; u++) {
                        m.poser(cx + u * rx - v * fx, y - 1, cz + u * rz - v * fz, toit + "_planks");
                    }
                }
            }
        }
        // porte au milieu de la façade (côté feu), fenêtres sur les côtés
        int px = cx + d * fx;
        int pz = cz + d * fz;
        String faceF = Etats.face(fx, fz);
        m.poser(px, SOL + 1, pz, Etats.porte("spruce_door", Etats.oppose(faceF), false, false, false));
        m.poser(px, SOL + 2, pz, Etats.porte("spruce_door", Etats.oppose(faceF), true, false, false));
        if (mairie) {
            m.poser(px, SOL + 3, pz, "calcite");
        }
        for (int s : new int[]{-1, 1}) {
            int u = s * (w - 1 > 1 ? 2 : 1);
            m.poser(cx + u * rx + d * fx, SOL + 2, cz + u * rz + d * fz, "glass_pane");
            m.poser(cx + s * w * rx, SOL + 2, cz + s * w * rz, "glass_pane");
            m.poser(cx + s * w * rx, SOL + 3, cz + s * w * rz, "glass_pane");
        }
        // une lanterne au mur, à côté de la porte
        int lx = cx + rx * 1 + (d + 1) * fx;
        int lz = cz + rz * 1 + (d + 1) * fz;
        m.poser(lx, SOL + 3, lz, Etats.lanterne("lantern", true));
        m.poser(lx - fx, SOL + 4, lz - fz, "spruce_fence");
        m.poser(lx, SOL + 4, lz, "spruce_fence");
        // un parterre de fleurs devant
        for (int u : new int[]{-w + 1, w - 1}) {
            int x = cx + u * rx + (d + 1) * fx;
            int z = cz + u * rz + (d + 1) * fz;
            m.poser(x, SOL, z, "grass_block[snowy=false]");
            m.poser(x, SOL + 1, z, Decor.FLEURS.get((int) (b.hasard(x, 7, z) * Decor.FLEURS.size())));
        }
        if (mairie) {
            // la cloche du village et la bannière du QG
            int bx = cx + (d + 2) * fx - 2 * rx;
            int bz = cz + (d + 2) * fz - 2 * rz;
            m.poser(bx, SOL + 1, bz, "spruce_fence");
            m.poser(bx, SOL + 2, bz, "spruce_fence");
            m.poser(bx, SOL + 3, bz, "bell[attachment=floor,facing=" + faceF + ",powered=false]");
            int nx = cx + (d + 2) * fx + 2 * rx;
            int nz = cz + (d + 2) * fz + 2 * rz;
            m.poser(nx, SOL + 1, nz, Etats.banniere("light_blue", rotation(fx, fz)));
        }
    }

    /** La rotation d'une bannière posée au sol qui regarde dans la direction (fx, fz). */
    static int rotation(int fx, int fz) {
        if (fz > 0) {
            return 0;
        }
        if (fx < 0) {
            return 4;
        }
        if (fz < 0) {
            return 8;
        }
        return 12;
    }

    private void puits(int cx, int cz) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) {
                    m.poser(cx, SOL, cz, "water[level=0]");
                    m.poser(cx, SOL - 1, cz, "water[level=0]");
                    m.poser(cx, SOL - 2, cz, "mossy_cobblestone");
                } else {
                    m.poser(cx + x, SOL, cz + z, "cobblestone");
                    m.poser(cx + x, SOL + 1, cz + z, Math.abs(x) + Math.abs(z) == 2 ? "cobblestone_wall"
                            : "mossy_cobblestone_wall");
                }
            }
        }
        for (int[] c : new int[][]{{-1, -1}, {1, 1}}) {
            m.poser(cx + c[0], SOL + 2, cz + c[1], "spruce_fence");
            m.poser(cx + c[0], SOL + 3, cz + c[1], "spruce_fence");
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                m.poser(cx + x, SOL + 4, cz + z, Etats.dalle("spruce_slab", "bottom"));
            }
        }
        m.poser(cx, SOL + 3, cz, Etats.chaine("iron_chain", 'y'));
    }

    /** Le mât de la radio du QG, rayé rouge et blanc, son feu en haut. */
    private void mat(int x, int z) {
        for (int y = SOL + 1; y <= SOL + 18; y++) {
            m.poser(x, y, z, (y - SOL) % 4 < 2 ? "red_concrete" : "white_concrete");
        }
        m.poser(x, SOL + 19, z, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        m.poser(x, SOL + 12, z + 1, "redstone_lamp[lit=true]");
        for (int[] c : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            m.poser(x + c[0], SOL + 1, z + c[1], "stone_brick_wall");
        }
    }

    private void arbres() {
        int n = 6;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n - Math.PI / 2 + 0.25;
            int r = 31 + (int) (b.hasard(i, 3, 3) * 3);
            int x = (int) Math.round(r * Math.cos(a));
            int z = (int) Math.round(r * Math.sin(a));
            if (m.est(x, SOL, z, "grass_block") || m.vide(x, SOL, z)) {
                m.poser(x, SOL, z, "grass_block[snowy=false]");
                Decor.cerisier(m, b, x, SOL, z, (int) (b.hasard(i, 5, 7) * 2));
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = 2 * Math.PI * i / 8 + 0.1;
            int x = (int) Math.round(17 * Math.cos(a));
            int z = (int) Math.round(17 * Math.sin(a));
            if (m.vide(x, SOL + 1, z) && !m.est(x, SOL, z, "dirt_path")) {
                Decor.buisson(m, b, x, SOL, z, 1.6);
            }
        }
    }

    private void fleurs(double r) {
        for (int x = -RAYON_ILE; x <= RAYON_ILE; x++) {
            for (int z = -RAYON_ILE; z <= RAYON_ILE; z++) {
                if (Math.hypot(x, z) > r + 4) {
                    Decor.fleurir(m, b, x, SOL, z, 0.07, 0.22);
                }
            }
        }
    }
}
