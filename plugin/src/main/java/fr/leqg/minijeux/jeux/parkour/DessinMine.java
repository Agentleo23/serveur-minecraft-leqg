package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.parkour.Chutes.Sorte;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * Le Puits de la mine (logique pure) : cinq puits creusés au sommet de la montagne de la mine du QG, chacun sous son
 * chevalement de bois et entouré d'une barrière ; la montagne descend en pentes rocheuses jusqu'à une vallée de sapins.
 * On tombe entre les planchers d'étai, les grilles de poutres et les chicanes, le long de parois de pierre semées de
 * minerais et éclairées tous les six blocs, jusqu'à l'eau éclairée du fond.
 */
final class DessinMine {

    static final Puits.Allure ALLURE = new Puits.Allure("stone", "deepslate_bricks", "glowstone",
            "spruce_planks", "deepslate", "cobblestone");
    static final Chutes.Obstacles OBSTACLES = new Chutes.Obstacles("spruce_planks", "oak_planks",
            "stripped_spruce_log", "shroomlight", "oak_planks");
    static final List<Sorte> SORTES = List.of(Sorte.PLANCHER, Sorte.GRILLE, Sorte.CHICANE, Sorte.CROIX,
            Sorte.ESCALIER);
    static final String[] NOMS = {"La Galerie", "Le Filon", "La Salle des étais", "Les Rails", "Le Fond de la mine"};
    static final long RECETTE = 2207;
    private static final String[] MINERAIS = {"coal_ore", "iron_ore", "copper_ore", "gold_ore", "redstone_ore",
            "lapis_ore", "diamond_ore", "emerald_ore"};

    /** Le plateau du sommet (demi-tailles), et la vallée. */
    private static final int PLATEAU_X = 70;
    private static final int PLATEAU_Z = 16;
    private static final int VALLEE = 104;

    private DessinMine() {
    }

    /** La hauteur du sol de la montagne en (x, z) (le dessus), ou {@link #VALLEE} dans la vallée. */
    static int hauteur(Bruit b, int x, int z) {
        double ox = Math.max(0, Math.abs(x) - PLATEAU_X);
        double oz = Math.max(0, Math.abs(z) - PLATEAU_Z);
        double d = Math.hypot(ox, oz);
        if (d <= 0) {
            return Puits.HAUT - 1;
        }
        double pente = 1.7 + 0.9 * b.lisse(x, z, 14);
        int h = (int) Math.round(Puits.HAUT - 1 - d * pente - 4 * b.fractal(x, z, 9, 2));
        return Math.max(VALLEE, h);
    }

    static Chute dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine);
        Pinceau p = new Pinceau(m);
        // la vallée : une grande île de prairie et de sapins, au bord en falaise
        Ile.dessiner(m, b, Ile.carree(b, -PLATEAU_X - 52, -PLATEAU_Z - 50, PLATEAU_X + 52, PLATEAU_Z + 50, 8, 4),
                -PLATEAU_X - 70, -PLATEAU_Z - 70, PLATEAU_X + 70, PLATEAU_Z + 70, VALLEE, 44, 0.9, true);
        // la montagne
        for (int x = -PLATEAU_X - 60; x <= PLATEAU_X + 60; x++) {
            for (int z = -PLATEAU_Z - 60; z <= PLATEAU_Z + 60; z++) {
                if (!m.est(x, VALLEE, z, "minecraft:grass_block")) {
                    continue;
                }
                if (dansUnPuits(x, z)) {
                    continue;
                }
                int h = hauteur(b, x, z);
                if (h <= VALLEE) {
                    double f = b.hasard(x, z);
                    if (f < 0.012) {
                        sapin(m, b, x, VALLEE + 1, z);
                    } else if (f < 0.12) {
                        m.poser(x, VALLEE + 1, z, f < 0.03 ? "fern" : "short_grass");
                    }
                    continue;
                }
                for (int y = VALLEE; y < h; y++) {
                    double r = b.hasard(x, y, z);
                    String roche = r < 0.12 ? "andesite" : r < 0.2 ? "tuff" : r < 0.24 ? "gravel" : "stone";
                    m.poser(x, y, z, roche);
                }
                // dessus : de l'herbe là où ça monte doucement, de la pierre nue sur les pentes raides
                int pente = Math.max(Math.abs(hauteur(b, x + 1, z) - h), Math.abs(hauteur(b, x, z + 1) - h));
                boolean plateau = h >= Puits.HAUT - 1;
                m.poser(x, h, z, plateau ? "grass_block" : pente <= 1 ? "grass_block" : pente <= 2 ? "coarse_dirt"
                        : "stone");
                if (plateau && loinDesPuits(x, z) && b.hasard(z, x) < 0.1) {
                    m.poser(x, h + 1, z, b.hasard(x, z) < 0.02 ? "poppy" : "short_grass");
                } else if (!plateau && pente <= 1 && b.hasard(z, x) < 0.025 && h < Puits.HAUT - 10) {
                    sapin(m, b, x, h + 1, z);
                }
            }
        }
        List<Niveau> niveaux = Chutes.serie(m, ALLURE, OBSTACLES, Chutes::galerie, SORTES, RECETTE, NOMS);
        int fond = Puits.fondY();
        for (int c : Chutes.CENTRES) {
            // des minerais dans les parois
            for (int y = fond; y < Puits.HAUT - 2; y++) {
                for (int k = -Puits.R; k <= Puits.R; k++) {
                    for (int[] w : new int[][]{{c + k, -Puits.R - 1}, {c + k, Puits.R + 1},
                            {c - Puits.R - 1, k}, {c + Puits.R + 1, k}}) {
                        if (m.est(w[0], y, w[1], "minecraft:stone") && b.hasard(w[0], y, w[1]) < 0.12) {
                            String mi = MINERAIS[(int) (b.hasard(w[1], y, w[0]) * MINERAIS.length)];
                            m.poser(w[0], y, w[1], y < fond + 30 ? "deepslate_" + mi : mi);
                        }
                    }
                }
            }
            chevalement(m, c);
            // une barrière autour du rebord (on ne s'en va pas par mégarde)
            int d = Puits.R + 4;
            for (int i = -d; i <= d; i++) {
                for (int[] k : new int[][]{{c + i, -d}, {c + i, d}, {c - d, i}, {c + d, i}}) {
                    m.poser(k[0], Puits.HAUT - 1, k[1], "spruce_planks");
                    m.poser(k[0], Puits.HAUT, k[1], "spruce_fence");
                }
            }
        }
        // des rails et des wagons de minerai entre les puits
        for (int x = -60; x <= 60; x++) {
            int r = Math.floorMod(x + 13, 26);
            if (r >= 10 && r <= 16) {
                m.poser(x, Puits.HAUT, Puits.R + 7, "rail[shape=east_west]");
            }
        }
        // le pied des chevalements : des lanternes plantées sur le plateau
        for (int x = -66; x <= 66; x += 13) {
            if (loinDesPuits(x, -Puits.R - 8)) {
                p.colonne(x, -Puits.R - 8, Puits.HAUT, Puits.HAUT + 2, "spruce_fence");
                m.poser(x, Puits.HAUT + 3, -Puits.R - 8, "lantern");
            }
        }
        PlanArene.Point spect = new PlanArene.Point(0.5, Puits.HAUT + 12, 48, 180, 25);
        return new Chute(CarteParkour.MINE, m, niveaux, spect, 13_000, 0, 0, 132);
    }

    static boolean dansUnPuits(int x, int z) {
        for (int c : Chutes.CENTRES) {
            if (Math.abs(x - c) <= Puits.R && Math.abs(z) <= Puits.R) {
                return true;
            }
        }
        return false;
    }

    static boolean loinDesPuits(int x, int z) {
        for (int c : Chutes.CENTRES) {
            if (Math.abs(x - c) <= Puits.R + 5 && Math.abs(z) <= Puits.R + 5) {
                return false;
            }
        }
        return true;
    }

    private static void sapin(Maquette m, Bruit b, int x, int y, int z) {
        Pinceau p = new Pinceau(m);
        int h = 7 + (int) (b.hasard(x, y, z) * 6);
        p.colonne(x, z, y, y + h - 1, "spruce_log");
        for (int k = 2; k < h; k++) {
            double r = Math.max(0.6, (h - k) * 0.45);
            if (k % 2 == 0) {
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        if ((dx != 0 || dz != 0) && Math.hypot(dx, dz) <= r) {
                            m.poserSiVide(x + dx, y + k, z + dz, Etats.feuilles("spruce_leaves"));
                        }
                    }
                }
            }
        }
        m.poserSiVide(x, y + h, z, Etats.feuilles("spruce_leaves"));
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
