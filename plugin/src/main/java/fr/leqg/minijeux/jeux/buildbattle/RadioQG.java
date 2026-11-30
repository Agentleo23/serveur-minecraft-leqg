package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.MAT_HAUT;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.MAT_X;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.MAT_Z;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.SOL;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.TALKIE_X;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.TALKIE_Z;

/**
 * La radio du QG (logique pure) : le mât en treillis rayé rouge et blanc, sa parabole creuse et son feu au sommet, et le
 * talkie-walkie géant, le même que celui que les joueurs ont en main (le modèle du pack de ressources LEQG, dessiné par
 * {@code tools/ressources/dessiner_talkie.py}) : boîtier anthracite, flancs en caoutchouc noir, filet aux couleurs du
 * logo, grille du haut-parleur en métal, écran vert rétroéclairé qui affiche « QG », clavier, voyant vert, antenne et
 * molette.
 */
final class RadioQG {

    private final Maquette m;
    private final Pinceau p;

    RadioQG(Maquette m, Pinceau p) {
        this.m = m;
        this.p = p;
    }

    void dessiner() {
        mat();
        talkie();
    }

    // ════════════════════════════════════════════════════════════
    //  Le mât
    // ════════════════════════════════════════════════════════════

    /** Hauteur du centre de la parabole. */
    static final int PARABOLE_Y = SOL + 22;

    /** Un mât en treillis rayé rouge et blanc (comme les antennes de radio), une parabole, un feu au sommet. */
    private void mat() {
        int x0 = MAT_X;
        int z0 = MAT_Z;
        // socle
        p.boite(x0 - 2, SOL, z0 - 2, x0 + 2, SOL, z0 + 2, "polished_andesite");
        p.boite(x0 - 1, SOL + 1, z0 - 1, x0 + 1, SOL + 1, z0 + 1, "polished_andesite");
        int haut = MAT_HAUT - 8;
        for (int y = SOL + 2; y <= haut; y++) {
            boolean rouge = ((y - SOL - 2) / 4) % 2 == 0;
            String coin = rouge ? "red_nether_brick_wall" : "diorite_wall";
            for (int[] c : new int[][]{{-1, -1}, {-1, 1}, {1, -1}, {1, 1}}) {
                m.poser(x0 + c[0], y, z0 + c[1], coin);
            }
            // entretoises tous les 4 blocs
            if ((y - SOL - 2) % 4 == 3) {
                for (int[] c : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
                    m.poser(x0 + c[0], y, z0 + c[1], "iron_bars");
                }
            }
        }
        // plateforme, puis l'antenne (barres de l'End, lumineuses) et le feu
        p.boite(x0 - 1, haut + 1, z0 - 1, x0 + 1, haut + 1, z0 + 1, Etats.dalle("polished_andesite_slab", "bottom"));
        m.poser(x0, haut + 1, z0, "polished_andesite");
        for (int y = haut + 2; y <= MAT_HAUT - 2; y++) {
            m.poser(x0, y, z0, ((y - haut) % 3 == 0) ? "red_nether_brick_wall" : "diorite_wall");
        }
        m.poser(x0, MAT_HAUT - 1, z0, "redstone_lamp[lit=true]");
        m.poser(x0, MAT_HAUT, z0, Etats.tige("waxed_lightning_rod", "up"));
        for (String f : new String[]{"north", "south", "east", "west"}) {
            m.poser(x0 + Etats.dx(f), haut + 2, z0 + Etats.dz(f), Etats.tige("end_rod", f));
        }
        parabole(x0, z0);
    }

    /**
     * La parabole, tournée vers la place : un bol rond de 7 de large, creusé en trois gradins (le fond, un anneau un bloc
     * plus en avant, le bord deux blocs plus en avant), plein derrière ; sa source au milieu, un paratonnerre tenu par
     * deux barreaux depuis le bord ; le tout au bout d'un court bras de pierre polie fixé au mât.
     */
    private void parabole(int x0, int z0) {
        int py = PARABOLE_Y;
        int pz = z0 + 4; // le fond du bol
        // le bras
        for (int z = z0 + 2; z < pz - 1; z++) {
            m.poser(x0, py, z, "polished_andesite");
        }
        m.poser(x0, py, pz - 1, "andesite_wall");
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                int g = gradin(dx, dy);
                if (g < 0) {
                    continue;
                }
                // le gradin, et derrière lui, plein jusqu'au fond
                for (int k = 0; k <= g; k++) {
                    m.poser(x0 + dx, py + dy, pz + k, "smooth_quartz");
                }
            }
        }
        // la source au milieu, tenue par deux barreaux depuis le bord
        m.poser(x0, py, pz + 2, Etats.tige("waxed_lightning_rod", "south"));
        m.poser(x0, py + 1, pz + 2, "iron_bars");
        m.poser(x0, py + 2, pz + 2, "iron_bars");
        m.poser(x0, py - 1, pz + 2, "iron_bars");
        m.poser(x0, py - 2, pz + 2, "iron_bars");
    }

    /** Le gradin de la parabole à (dx, dy) du centre : 0 le fond, 1 l'anneau, 2 le bord ; -1 hors du bol. */
    static int gradin(int dx, int dy) {
        double d = Math.sqrt(dx * dx + dy * dy);
        if (d <= 1.5) {
            return 0;
        }
        if (d <= 2.3) {
            return 1;
        }
        if (d <= 3.25) {
            return 2;
        }
        return -1;
    }

    // ════════════════════════════════════════════════════════════
    //  Le talkie-walkie géant
    // ════════════════════════════════════════════════════════════

    /** Le bas et le haut du boîtier. */
    static final int TALKIE_BAS = SOL + 2;
    static final int TALKIE_HAUT = SOL + 17;

    /**
     * « QG » en 3 × 6 pixels par lettre (et la queue du Q), sur l'écran (7 × 7) ; « X » = un pixel allumé. Les pixels
     * allumés dessinent les lettres : de loin, c'est ce qui se lit.
     */
    static final String[] ECRAN = {
        "XXX XXX",
        "X X X  ",
        "X X X  ",
        "X X X X",
        "X X X X",
        "XXX XXX",
        "  XX   "};

    /**
     * Le talkie-walkie des joueurs, en géant (9 de large, 16 de haut, 3 d'épaisseur), debout sur son socle de
     * recharge, face à la place. De haut en bas, sur la façade : le filet LEQG (verre bleu ciel → lilas devant des
     * lanternes de mer, comme les lettres de l'enseigne), la grille du haut-parleur (barreaux de fer sur fond noir),
     * l'écran vert qui affiche « QG » en pixels allumés (verre vert clair devant des grenouillères vertes, sur un fond
     * vert sombre), le clavier. Dessus : la molette, le voyant vert allumé, l'antenne. Sur le flanc gauche, le bouton
     * pour parler ; derrière, la batterie et le clip.
     */
    private void talkie() {
        int x0 = TALKIE_X;
        int z0 = TALKIE_Z;
        int zf = z0 + 1; // la façade
        int yb = TALKIE_BAS;
        int yh = TALKIE_HAUT;
        // le socle de recharge
        p.boite(x0 - 6, SOL, z0 - 3, x0 + 6, SOL, z0 + 3, "polished_andesite");
        p.boite(x0 - 5, SOL + 1, z0 - 2, x0 + 5, SOL + 1, z0 + 2, "polished_deepslate");
        for (int x = x0 - 5; x <= x0 + 5; x++) {
            m.poser(x, SOL + 1, z0 + 3, Etats.dalle("polished_deepslate_slab", "bottom"));
        }
        // le boîtier : plastique anthracite, flancs en caoutchouc noir (seule la façade est en plastique)
        p.boite(x0 - 4, yb, z0 - 1, x0 + 4, yh, z0 + 1, "polished_deepslate");
        for (int y = yb; y <= yh; y++) {
            for (int z = z0 - 1; z <= z0; z++) {
                m.poser(x0 - 4, y, z, "polished_blackstone");
                m.poser(x0 + 4, y, z, "polished_blackstone");
            }
            m.poser(x0 - 4, y, zf, "deepslate_tiles");
            m.poser(x0 + 4, y, zf, "deepslate_tiles");
        }
        // le haut aux coins arrondis
        for (int z = z0 - 1; z <= zf; z++) {
            m.poser(x0 - 4, yh, z, Etats.escalier("polished_blackstone_stairs", "east", false));
            m.poser(x0 + 4, yh, z, Etats.escalier("polished_blackstone_stairs", "west", false));
        }
        // le filet LEQG
        for (int dx = -3; dx <= 3; dx++) {
            m.poser(x0 + dx, yh, zf, EnseigneQG.degrade(dx + 3, 7, yh));
            m.poser(x0 + dx, yh, z0, "sea_lantern");
        }
        // la grille du haut-parleur : 5 × 3, barreaux de fer devant un fond noir
        for (int dx = -2; dx <= 2; dx++) {
            for (int y = yh - 4; y <= yh - 2; y++) {
                m.poser(x0 + dx, y, zf, "iron_bars");
                m.poser(x0 + dx, y, z0, "black_concrete");
            }
        }
        // l'écran : « QG » en verre vert clair devant des grenouillères vertes, sur un fond vert sombre
        for (int r = 0; r < ECRAN.length; r++) {
            int y = yh - 6 - r;
            for (int c = 0; c < 7; c++) {
                int x = x0 - 3 + c;
                boolean allume = ECRAN[r].charAt(c) == 'X';
                m.poser(x, y, z0, allume ? Etats.axe("verdant_froglight", 'y') : "polished_deepslate");
                m.poser(x, y, zf, allume ? "lime_stained_glass" : "green_concrete");
            }
        }
        // le clavier : deux rangées de trois touches
        for (int y : new int[]{yb, yb + 1}) {
            for (int dx : new int[]{-2, 0, 2}) {
                m.poser(x0 + dx, y, zf + 1, "stone_button[face=wall,facing=south,powered=false]");
            }
        }
        // dessus : la molette (à gauche), le voyant vert (au milieu), l'antenne (à droite)
        m.poser(x0 - 2, yh + 1, z0, "polished_blackstone_wall");
        m.poser(x0 - 2, yh + 2, z0, Etats.dalle("polished_blackstone_slab", "bottom"));
        m.poser(x0, yh + 1, z0, Etats.axe("verdant_froglight", 'y'));
        m.poser(x0 + 2, yh + 1, z0, "polished_blackstone");
        p.colonne(x0 + 2, z0, yh + 2, yh + 8, "polished_blackstone_wall");
        m.poser(x0 + 2, yh + 9, z0, "polished_blackstone");
        m.poser(x0 + 2, yh + 10, z0, Etats.tige("end_rod", "up"));
        // le flanc gauche : le bouton pour parler et deux petites touches
        p.colonne(x0 - 5, z0, yh - 8, yh - 4, "polished_blackstone");
        m.poser(x0 - 5, yh - 10, z0, "polished_blackstone_button[face=wall,facing=west,powered=false]");
        m.poser(x0 - 5, yh - 11, z0, "polished_blackstone_button[face=wall,facing=west,powered=false]");
        // le flanc droit : le cache de la prise
        m.poser(x0 + 5, yh - 5, z0, Etats.trappe("iron_trapdoor", "east", false, true));
        // derrière : la batterie (et son étiquette) et le clip de ceinture
        p.boite(x0 - 3, yb + 1, z0 - 2, x0 + 3, yh - 6, z0 - 2, "deepslate_tiles");
        p.boite(x0 - 1, yb + 3, z0 - 2, x0 + 1, yb + 4, z0 - 2, "light_gray_concrete");
        p.boite(x0 - 1, yh - 5, z0 - 2, x0 + 1, yh - 2, z0 - 2, "polished_blackstone");
        // une lumière douce devant l'écran la nuit
        m.poserSiVide(x0, yb + 4, z0 + 4, "light[level=10,waterlogged=false]");
    }
}
