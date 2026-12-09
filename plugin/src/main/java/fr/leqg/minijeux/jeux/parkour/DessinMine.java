package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * Le Puits de la mine (logique pure) : trois puits creusés dans la colline de la mine du QG, chacun sous son
 * chevalement de bois ; on y tombe entre les planchers d'étai, les poutres et les lanternes, le long de parois de
 * pierre et d'ardoise semées de minerais, jusqu'à l'eau éclairée du fond.
 */
final class DessinMine {

    static final Puits.Allure ALLURE = new Puits.Allure("stone", "deepslate_bricks", "glowstone",
            "spruce_planks", "deepslate", "cobblestone");
    static final Chutes.Obstacles OBSTACLES = new Chutes.Obstacles("spruce_planks", "stripped_spruce_log[axis=x]",
            "stripped_spruce_log[axis=z]", "lantern", "barrel[facing=up]");
    private static final String[] MINERAIS = {"coal_ore", "iron_ore", "copper_ore", "gold_ore", "redstone_ore",
            "lapis_ore", "diamond_ore", "emerald_ore"};

    private DessinMine() {
    }

    static Chute dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine);
        Pinceau p = new Pinceau(m);
        int[] centres = {-28, 0, 28};
        int fond = Puits.eauY() - 6;
        // la colline : de la roche jusqu'au rebord, de l'herbe dessus
        for (int x = -50; x <= 50; x++) {
            for (int z = -18; z <= 18; z++) {
                if (Math.abs(z) <= Puits.R && Math.abs(Math.floorMod(x + 14, 28) - 14) <= Puits.R) {
                    continue; // l'intérieur d'un puits
                }
                double bord = Math.max(Math.abs(x) / 50.0, Math.abs(z) / 18.0);
                int haut = Puits.HAUT - 2 - (int) Math.max(0, (bord - 0.75) * 40 * (0.7 + 0.6 * b.lisse(x, z, 12)));
                for (int y = fond; y <= haut; y++) {
                    double h = b.hasard(x, y, z);
                    String roche = y < fond + 20 ? "deepslate" : h < 0.15 ? "andesite" : h < 0.25 ? "tuff" : "stone";
                    m.poser(x, y, z, roche);
                }
                m.poser(x, haut + 1, z, "grass_block");
                // pas d'herbe sur le rebord des puits, là où l'on attend et d'où l'on saute
                double f = Math.abs(z) <= Puits.R + 3 ? 1 : b.hasard(z, x);
                if (f < 0.12) {
                    m.poser(x, haut + 2, z, "short_grass");
                } else if (f < 0.14) {
                    m.poser(x, haut + 2, z, "poppy");
                }
            }
        }
        Niveau n1 = Chutes.facile(new Puits(m, centres[0], 0, 1, true, ALLURE), OBSTACLES, "La Galerie");
        Niveau n2 = Chutes.moyen(new Puits(m, centres[1], 0, 3, false, ALLURE), OBSTACLES, "Le Filon");
        Niveau n3 = Chutes.dur(new Puits(m, centres[2], 0, 1, false, ALLURE), OBSTACLES, "Le Fond de la mine");
        for (int c : centres) {
            // des minerais dans les parois
            for (int y = fond; y < Puits.HAUT - 2; y++) {
                for (int k = -Puits.R; k <= Puits.R; k++) {
                    for (int[] w : new int[][]{{c + k, -Puits.R - 1}, {c + k, Puits.R + 1},
                            {c - Puits.R - 1, k}, {c + Puits.R + 1, k}}) {
                        if (m.est(w[0], y, w[1], "minecraft:stone") && b.hasard(w[0], y, w[1]) < 0.12) {
                            String mi = MINERAIS[(int) (b.hasard(w[1], y, w[0]) * MINERAIS.length)];
                            m.poser(w[0], y, w[1], y < fond + 20 ? "deepslate_" + mi : mi);
                        }
                    }
                }
            }
            chevalement(m, c);
        }
        // des wagons de minerai et des rails entre les puits
        for (int x = -42; x <= 42; x++) {
            if (Math.floorMod(x, 28) >= 8 && Math.floorMod(x, 28) <= 20) {
                m.poser(x, Puits.HAUT, Puits.R + 5, "rail[shape=east_west]");
            }
        }
        PlanArene.Point spect = new PlanArene.Point(0.5, Puits.HAUT + 14, 30, 180, 30);
        return new Chute(CarteParkour.MINE, m, List.of(n1, n2, n3), spect, 13_500, 0, 0, 56);
    }

    /** Le chevalement de bois au-dessus du puits (haut : on ne s'y cogne pas en sautant). */
    private static void chevalement(Maquette m, int c) {
        Pinceau p = new Pinceau(m);
        int y0 = Puits.HAUT;
        int y1 = Puits.HAUT + 9;
        int d = Puits.R + 2;
        for (int[] k : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            p.colonne(c + k[0] * d, k[1] * d, y0, y1, "stripped_spruce_log");
        }
        for (int i = -d; i <= d; i++) {
            m.poser(c + i, y1 + 1, -d, "spruce_planks");
            m.poser(c + i, y1 + 1, d, "spruce_planks");
            m.poser(c - d, y1 + 1, i, "spruce_planks");
            m.poser(c + d, y1 + 1, i, "spruce_planks");
        }
        p.ligne(c - d, y1 + 1, 0, c + d, y1 + 1, 0, "stripped_spruce_log[axis=x]");
        // la poulie et le câble
        m.poser(c, y1 + 2, 0, "chiseled_tuff");
        for (int y = y1; y > y0 + 4; y--) {
            m.poser(c, y, 0, Etats.chaine("iron_chain", 'y'));
        }
        m.poser(c, y0 + 4, 0, "lantern[hanging=true]");
        for (int[] k : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            m.poser(c + k[0] * d, y1 + 2, k[1] * d, "lantern");
        }
    }
}
