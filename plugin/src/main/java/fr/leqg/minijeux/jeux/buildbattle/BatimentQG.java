package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.QG_DEMI;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.QG_DEVANT;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.QG_FOND;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.SOL;

/**
 * Le QG des potes (logique pure) : une maison à colombages de deux étages, murs de calcite, poteaux de chêne noir,
 * toit lilas à deux pans. Au-dessus de l'entrée, un pignon en avancée (une lucarne au toit lilas et son œil-de-bœuf
 * bleu ciel) et un petit balcon fleuri qui abrite la porte. La cheminée est sur le pan arrière, assez basse pour rester
 * cachée derrière le faîtage quand on regarde l'enseigne depuis la place : rien ne passe devant les lettres.
 */
final class BatimentQG {

    /** Le faîtage de la lucarne (au milieu de la façade). */
    static final int LUCARNE_FAITE = SOL + 13;
    /** La cheminée : sur le pan arrière, son haut (un muret de briques) ne dépasse pas cette hauteur. */
    static final int CHEMINEE_X = 4;
    static final int CHEMINEE_Z = -16;
    static final int CHEMINEE_HAUT = SOL + 17;

    private final Maquette m;
    private final Pinceau p;
    private final Bruit b;
    private final List<CarteQG.Banniere> bannieres;

    BatimentQG(Maquette m, Pinceau p, Bruit b, List<CarteQG.Banniere> bannieres) {
        this.m = m;
        this.p = p;
        this.b = b;
        this.bannieres = bannieres;
    }

    void dessiner() {
        int xa = -QG_DEMI;
        int xb = QG_DEMI;
        int zf = QG_DEVANT;
        int zb = QG_FOND;
        String poteau = Etats.axe("stripped_dark_oak_log", 'y');
        String mur = "calcite";
        // sol et plafond
        p.boite(xa, SOL, zb, xb, SOL, zf, "spruce_planks");
        p.boite(xa, SOL + 5, zb, xb, SOL + 5, zf, "spruce_planks");
        // socle en pierre
        for (int x = xa; x <= xb; x++) {
            for (int z = zb; z <= zf; z++) {
                if (x == xa || x == xb || z == zb || z == zf) {
                    m.poser(x, SOL + 1, z, b.hasard(x, 3, z) < 0.3 ? "mossy_stone_bricks" : "stone_bricks");
                }
            }
        }
        // murs des deux étages
        p.murs(xa, SOL + 2, zb, xb, SOL + 4, zf, mur);
        p.murs(xa, SOL + 6, zb, xb, SOL + 8, zf, mur);
        // poutres : plancher de l'étage et haut des murs
        for (int y : new int[]{SOL + 5, SOL + 9}) {
            for (int x = xa; x <= xb; x++) {
                m.poser(x, y, zf, Etats.axe("stripped_dark_oak_log", 'x'));
                m.poser(x, y, zb, Etats.axe("stripped_dark_oak_log", 'x'));
            }
            for (int z = zb; z <= zf; z++) {
                m.poser(xa, y, z, Etats.axe("stripped_dark_oak_log", 'z'));
                m.poser(xb, y, z, Etats.axe("stripped_dark_oak_log", 'z'));
            }
        }
        // poteaux
        for (int x : new int[]{xa, -4, 4, xb}) {
            p.colonne(x, zf, SOL + 1, SOL + 8, poteau);
            p.colonne(x, zb, SOL + 1, SOL + 8, poteau);
        }
        for (int z : new int[]{zf, -12, zb}) {
            p.colonne(xa, z, SOL + 1, SOL + 8, poteau);
            p.colonne(xb, z, SOL + 1, SOL + 8, poteau);
        }
        // fenêtres (vitres bleu ciel reliées plus tard)
        String vitre = "light_blue_stained_glass_pane";
        for (int y : new int[]{SOL + 2, SOL + 6}) {
            for (int x : new int[]{-6, -5, -2, -1, 1, 2, 5, 6}) {
                if (y == SOL + 2 && Math.abs(x) <= 2) {
                    continue; // l'entrée, en bas
                }
                p.colonne(x, zf, y, y + 1, vitre);
            }
            for (int x : new int[]{-6, -5, -2, -1, 0, 1, 2, 5, 6}) {
                p.colonne(x, zb, y, y + 1, vitre);
            }
            for (int z : new int[]{-10, -9, -15, -14}) {
                p.colonne(xa, z, y, y + 1, vitre);
                p.colonne(xb, z, y, y + 1, vitre);
            }
        }
        // entrée : porte double, vitres au-dessus
        m.poser(-1, SOL + 1, zf, Etats.porte("dark_oak_door", "north", false, false, false));
        m.poser(-1, SOL + 2, zf, Etats.porte("dark_oak_door", "north", true, false, false));
        m.poser(0, SOL + 1, zf, Etats.porte("dark_oak_door", "north", false, true, false));
        m.poser(0, SOL + 2, zf, Etats.porte("dark_oak_door", "north", true, true, false));
        m.poser(1, SOL + 1, zf, poteau);
        m.poser(1, SOL + 2, zf, poteau);
        m.poser(-2, SOL + 1, zf, poteau);
        m.poser(-2, SOL + 2, zf, poteau);
        p.boite(-2, SOL + 3, zf, 1, SOL + 3, zf, Etats.axe("stripped_dark_oak_log", 'x'));
        p.boite(-2, SOL + 4, zf, 1, SOL + 4, zf, vitre);
        balcon(zf);
        // jardinières sous les fenêtres de devant, aux deux étages
        for (int x : new int[]{-6, -5, 5, 6}) {
            m.poser(x, SOL + 1, zf + 1, Etats.trappe("spruce_trapdoor", "south", true, false));
            m.poser(x, SOL + 2, zf + 1, (x % 2 == 0) ? "potted_blue_orchid" : "potted_allium");
            m.poser(x, SOL + 5, zf + 1, Etats.trappe("spruce_trapdoor", "south", true, false));
            m.poser(x, SOL + 6, zf + 1, (x % 2 == 0) ? "potted_allium" : "potted_azure_bluet");
        }
        // des lanternes sous les débords du toit, aux quatre coins
        for (int x : new int[]{xa - 1, xb + 1}) {
            m.poser(x, SOL + 8, zf + 1, Etats.lanterne("lantern", true));
            m.poser(x, SOL + 8, zb - 1, Etats.lanterne("lantern", true));
        }
        // bannières de la façade, de part et d'autre du balcon (motifs posés une fois l'arène chargée)
        for (int x : new int[]{-3, 3}) {
            m.poser(x, SOL + 7, zf + 1, Etats.banniereMurale("light_blue", "south"));
            bannieres.add(new CarteQG.Banniere(x, SOL + 7, zf + 1, CarteQG.motifsQG()));
        }
        toit(xa, xb, zf, zb);
        lucarne(zf);
        cheminee();
        interieur(xa, xb, zf, zb);
    }

    /**
     * Un petit balcon à l'étage, au-dessus de la porte : plancher de dalles de chêne noir (qui abrite l'entrée),
     * garde-corps en barrières, deux pots de fleurs, deux poteaux qui encadrent la porte et deux lanternes dessous.
     */
    private void balcon(int zf) {
        for (int x = -2; x <= 2; x++) {
            for (int z = zf + 1; z <= zf + 2; z++) {
                m.poser(x, SOL + 5, z, Etats.dalle("dark_oak_slab", "top"));
            }
            m.poser(x, SOL + 6, zf + 2, "dark_oak_fence");
        }
        m.poser(-2, SOL + 6, zf + 1, "dark_oak_fence");
        m.poser(2, SOL + 6, zf + 1, "dark_oak_fence");
        for (int x : new int[]{-2, 2}) {
            p.colonne(x, zf + 2, SOL + 1, SOL + 4, "dark_oak_fence");
        }
        m.poser(-1, SOL + 6, zf + 1, "potted_blue_orchid");
        m.poser(1, SOL + 6, zf + 1, "potted_allium");
        m.poser(-1, SOL + 4, zf + 1, Etats.lanterne("lantern", true));
        m.poser(0, SOL + 4, zf + 1, Etats.lanterne("lantern", true));
    }

    /** Toit à deux pans, en purpur (lilas), pignons en bois sombre avec un œil-de-bœuf bleu ciel. */
    private void toit(int xa, int xb, int zf, int zb) {
        int y0 = SOL + 10;
        int etages = (zf - zb) / 2 + 1; // 6
        for (int i = 0; i < etages; i++) {
            for (int x = xa - 1; x <= xb + 1; x++) {
                m.poser(x, y0 + i, zf + 1 - i, Etats.escalier("purpur_stairs", "north", false));
                m.poser(x, y0 + i, zb - 1 + i, Etats.escalier("purpur_stairs", "south", false));
            }
        }
        int zr = (zf + zb) / 2;
        for (int x = xa - 1; x <= xb + 1; x++) {
            m.poser(x, y0 + etages - 1, zr, "purpur_block");
            m.poser(x, y0 + etages, zr, Etats.dalle("purpur_slab", "bottom"));
        }
        // sous-faces des débords : des escaliers renversés en bois sombre
        for (int x = xa - 1; x <= xb + 1; x++) {
            m.poserSiVide(x, y0 - 1, zf + 1, Etats.escalier("dark_oak_stairs", "south", true));
            m.poserSiVide(x, y0 - 1, zb - 1, Etats.escalier("dark_oak_stairs", "north", true));
        }
        // pignons
        for (int i = 0; i < etages; i++) {
            int y = y0 + i;
            for (int z = zb + i; z <= zf - i; z++) {
                for (int x : new int[]{xa, xb}) {
                    m.poser(x, y, z, "dark_oak_planks");
                }
            }
        }
        for (int x : new int[]{xa, xb}) {
            for (int[] q : new int[][]{{zr, y0 + 2}, {zr - 1, y0 + 2}, {zr + 1, y0 + 2}, {zr, y0 + 1}, {zr, y0 + 3}}) {
                m.poser(x, q[1], q[0], "light_blue_stained_glass");
            }
        }
        // l'intérieur du toit (combles) : vide, sauf une lumière
        m.poser(0, y0 + 2, zr, "light[level=12,waterlogged=false]");
    }

    /**
     * Le pignon en avancée au-dessus de l'entrée : un petit toit lilas perpendiculaire au grand (faîtage à
     * {@link #LUCARNE_FAITE}) qui rejoint le pan avant en noue, une face en planches de chêne noir dans le plan de la
     * façade, et son œil-de-bœuf bleu ciel (une croix de verre, allumée le soir). La façade gagne de la profondeur et
     * la porte un point de mire.
     */
    private void lucarne(int zf) {
        int eave = SOL + 10; // le bas du grand toit, au bord de la façade (rang z = zf + 1)
        for (int z = zf + 1; z >= zf - 3; z--) {
            int toitIci = eave + (zf + 1 - z); // hauteur du grand pan avant dans ce rang
            for (int x = -3; x <= 3; x++) {
                int g = LUCARNE_FAITE - Math.abs(x);
                if (g <= toitIci) {
                    continue; // le grand toit passe au-dessus : la noue
                }
                if (x == 0) {
                    // pas de dalle sur ce faîtage : vu de la place, il dépasserait sur le bas de l'enseigne
                    m.poser(0, g, z, "purpur_block");
                } else {
                    m.poser(x, g, z, Etats.escalier("purpur_stairs", x < 0 ? "east" : "west", false));
                }
            }
        }
        // sous l'avancée (au bord du toit), rien : le bas du grand toit s'arrête de part et d'autre
        for (int x = -2; x <= 2; x++) {
            m.effacer(x, eave, zf + 1);
        }
        // la face du pignon, dans le plan de la façade, et son œil-de-bœuf
        for (int x = -2; x <= 2; x++) {
            int g = LUCARNE_FAITE - Math.abs(x);
            for (int y = eave; y < g; y++) {
                m.poser(x, y, zf, "dark_oak_planks");
            }
        }
        for (int[] q : new int[][]{{0, eave}, {-1, eave + 1}, {0, eave + 1}, {1, eave + 1}, {0, eave + 2}}) {
            m.poser(q[0], q[1], zf, "light_blue_stained_glass");
        }
        // une lumière derrière l'œil-de-bœuf
        m.poser(0, eave + 1, zf - 1, "light[level=13,waterlogged=false]");
        // les rives du pignon : des escaliers renversés sous le bord, en bois sombre
        for (int x = -3; x <= 3; x++) {
            int g = LUCARNE_FAITE - Math.abs(x);
            if (Math.abs(x) >= 1) {
                m.poserSiVide(x, g - 1, zf + 1, Etats.escalier("dark_oak_stairs", x < 0 ? "west" : "east", true));
            }
        }
    }

    /**
     * La cheminée, sur le pan arrière : quatre rangs de briques au-dessus du toit et un muret de briques pour
     * chapeau. Pas de feu ni de fumée : vue de la place, elle reste cachée derrière le faîtage, sous les lettres.
     */
    private void cheminee() {
        p.colonne(CHEMINEE_X, CHEMINEE_Z, SOL + 1, CHEMINEE_HAUT - 1, "bricks");
        m.poser(CHEMINEE_X, CHEMINEE_HAUT, CHEMINEE_Z, "brick_wall");
    }

    /** Un peu de vie derrière les fenêtres : lumières chaudes, bibliothèques, la table de la radio. */
    private void interieur(int xa, int xb, int zf, int zb) {
        for (int x = xa + 1; x <= xb - 1; x++) {
            for (int z = zb + 1; z <= zf - 1; z++) {
                if (b.hasard(x, 1, z) < 0.5 && Math.abs(x) < 5 && z > zb + 2 && z < zf - 2) {
                    m.poserSiVide(x, SOL + 1, z, "light_blue_carpet");
                }
            }
        }
        for (int x = xa + 1; x <= xb - 1; x++) {
            if (Math.abs(x) > 2) {
                m.poserSiVide(x, SOL + 1, zb + 1, "bookshelf");
                m.poserSiVide(x, SOL + 2, zb + 1, x % 2 == 0 ? "bookshelf" : "chiseled_bookshelf");
            }
        }
        // la table de la radio : tonneaux et un pupitre
        m.poser(-5, SOL + 1, -9, Etats.tourne("barrel", "up"));
        m.poser(-5, SOL + 1, -10, "note_block");
        m.poser(-5, SOL + 2, -9, "lantern[hanging=false,waterlogged=false]");
        m.poser(5, SOL + 1, -9, "crafting_table");
        m.poser(5, SOL + 1, -10, Etats.tourne("barrel", "up"));
        for (int[] q : new int[][]{{-3, -10}, {3, -10}, {-3, -14}, {3, -14}, {0, -12}}) {
            m.poser(q[0], SOL + 4, q[1], Etats.lanterne("lantern", true));
            m.poser(q[0], SOL + 8, q[1], Etats.lanterne("lantern", true));
        }
        // une lumière franche dans chaque pièce : les fenêtres s'allument au crépuscule
        for (int[] q : new int[][]{{-5, -9}, {5, -9}, {-5, -15}, {5, -15}, {0, -9}, {0, -15}}) {
            m.poserSiVide(q[0], SOL + 3, q[1], "light[level=15,waterlogged=false]");
            m.poserSiVide(q[0], SOL + 7, q[1], "light[level=15,waterlogged=false]");
        }
        // à l'étage : un lit, un bureau, des fleurs
        m.poser(-5, SOL + 6, -14, "light_blue_bed[facing=north,occupied=false,part=head]");
        m.poser(-5, SOL + 6, -13, "light_blue_bed[facing=north,occupied=false,part=foot]");
        m.poser(5, SOL + 6, -15, "bookshelf");
        m.poser(4, SOL + 6, -15, "bookshelf");
        m.poser(5, SOL + 6, -9, "potted_cherry_sapling");
    }
}
