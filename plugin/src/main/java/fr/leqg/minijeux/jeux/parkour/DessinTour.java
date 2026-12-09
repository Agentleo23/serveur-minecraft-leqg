package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.parkour.Chutes.Sorte;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.List;

/**
 * La Tour du QG (logique pure) : cinq tours blanches aux bandes vertes, alignées le long d'une avenue du QG, avec leur
 * hall vitré, leur enseigne « QG », leur toit-terrasse à rambarde et des passerelles de verre entre elles. On saute du
 * toit de chacune dans son puits clair, entre des obstacles de bois sombre, de terre cuite verte et des bibliothèques,
 * jusqu'au bassin du fond.
 */
final class DessinTour {

    static final Puits.Allure ALLURE = new Puits.Allure("smooth_quartz", "lime_concrete", "sea_lantern",
            "polished_andesite", "prismarine_bricks", "smooth_quartz");
    static final Chutes.Obstacles OBSTACLES = new Chutes.Obstacles("dark_oak_planks", "green_terracotta",
            "stripped_dark_oak_log", "ochre_froglight", "dark_oak_log");
    static final List<Sorte> SORTES = List.of(Sorte.PLANCHER, Sorte.CROIX, Sorte.ESCALIER, Sorte.GRILLE,
            Sorte.ANNEAU, Sorte.ENTONNOIR);
    static final String[] NOMS = {"Le Hall", "La Bibliothèque", "Les Bureaux", "Les Archives", "Le Grenier"};
    /** La graine des tracés (fixe : la carte a toujours les mêmes puits). */
    static final long RECETTE = 1101;

    /** La demi-largeur d'une tour (de la façade au centre du puits). */
    static final int TOUR = Puits.R + 4;

    private DessinTour() {
    }

    static Chute dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine);
        Pinceau p = new Pinceau(m);
        int sol = Puits.fondY() - 3;
        // le quartier : une île aux bords arrondis, une avenue devant les tours, des jardins derrière
        Ile.dessiner(m, b, Ile.carree(b, -96, -36, 96, 44, 9, 4), -116, -56, 116, 64, sol, 26, 0.9, true);
        for (int x = -112; x <= 112; x++) {
            for (int z = -50; z <= 62; z++) {
                if (!m.est(x, sol, z, "minecraft:grass_block")) {
                    continue;
                }
                if (z >= TOUR + 3 && z <= TOUR + 9) {
                    // l'avenue : de l'asphalte, une ligne jaune, des trottoirs
                    boolean trottoir = z == TOUR + 3 || z == TOUR + 9;
                    m.poser(x, sol, z, trottoir ? "smooth_stone" : z == TOUR + 6 && Math.floorMod(x, 6) < 3
                            ? "yellow_concrete" : "gray_concrete");
                    if (trottoir && Math.floorMod(x, 13) == 0) {
                        Decor.lampadaire(m, x, sol + 1, z, 4, "dark_oak");
                    }
                    continue;
                }
                double f = b.hasard(x, z);
                if (f < 0.05) {
                    m.poser(x, sol + 1, z, Decor.FLEURS.get((int) (b.hasard(z, x) * Decor.FLEURS.size())));
                } else if (f < 0.18) {
                    m.poser(x, sol + 1, z, "short_grass");
                }
            }
        }
        List<Niveau> niveaux = Chutes.serie(m, ALLURE, OBSTACLES, Chutes::bibliotheque, SORTES, RECETTE, NOMS);
        for (int c : Chutes.CENTRES) {
            tour(m, p, c, sol);
        }
        // les passerelles de verre entre les tours (bien sous les toits : on ne peut pas y marcher depuis le rebord)
        for (int i = 0; i + 1 < Chutes.CENTRES.length; i++) {
            int x1 = Chutes.CENTRES[i] + TOUR + 1;
            int x2 = Chutes.CENTRES[i + 1] - TOUR - 1;
            int y = sol + 34 + 14 * (i % 2);
            p.boite(x1, y, -1, x2, y, 1, "white_concrete");
            for (int x = x1; x <= x2; x++) {
                for (int z : new int[]{-2, 2}) {
                    m.poser(x, y + 1, z, "light_blue_stained_glass_pane");
                    m.poser(x, y + 2, z, "light_blue_stained_glass_pane");
                }
                m.poser(x, y + 3, -1, "smooth_quartz_slab[type=bottom]");
                m.poser(x, y + 3, 0, "smooth_quartz_slab[type=bottom]");
                m.poser(x, y + 3, 1, "smooth_quartz_slab[type=bottom]");
            }
        }
        // des cerisiers et des buissons dans les jardins, derrière les tours
        for (int i = 0; i < 22; i++) {
            int x = -104 + (int) (b.hasard(i, 3) * 208);
            int z = -(TOUR + 6 + (int) (b.hasard(i, 7) * 26));
            if (m.est(x, sol, z, "minecraft:grass_block")) {
                Decor.cerisier(m, b, x, sol + 1, z, 5 + (int) (b.hasard(i, 9) * 3));
            }
        }
        for (int i = 0; i < 12; i++) {
            int x = -104 + (int) (b.hasard(i, 13) * 208);
            int z = TOUR + 13 + (int) (b.hasard(i, 17) * 30);
            if (m.est(x, sol, z, "minecraft:grass_block")) {
                Decor.cerisier(m, b, x, sol + 1, z, 5 + (int) (b.hasard(i, 19) * 2));
            }
        }
        PlanArene.Point spect = new PlanArene.Point(0.5, Puits.HAUT + 10, 50, 180, 25);
        return new Chute(CarteParkour.TOUR, m, niveaux, spect, 6_000, 0, 0, 124);
    }

    /** Une tour autour d'un puits : façades blanches à bandes vertes, fenêtres, hall vitré, enseigne, rambarde. */
    private static void tour(Maquette m, Pinceau p, int c, int sol) {
        int x1 = c - TOUR;
        int x2 = c + TOUR;
        int z1 = -TOUR;
        int z2 = TOUR;
        p.boite(x1, sol, z1, x2, sol, z2, "polished_andesite");
        for (int y = sol + 1; y < Puits.HAUT - 1; y++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    if (x != x1 && x != x2 && z != z1 && z != z2) {
                        continue;
                    }
                    boolean coin = (x == x1 || x == x2) && (z == z1 || z == z2);
                    int k = x == x1 || x == x2 ? z : x - c;
                    String etat;
                    if (coin) {
                        etat = "quartz_pillar";
                    } else if (y <= sol + 5) {
                        // le hall : vitré, une porte au milieu de chaque façade
                        etat = Math.abs(k) <= 0 && y <= sol + 2 ? null : y == sol + 5 ? "lime_concrete" : "glass";
                    } else if (Math.floorMod(y - sol, 12) == 0) {
                        etat = "lime_concrete";
                    } else if (Math.floorMod(y - sol, 4) != 0 && Math.abs(k) % 3 != 0 && y < Puits.HAUT - 4) {
                        etat = "light_blue_stained_glass";
                    } else {
                        etat = "white_concrete";
                    }
                    if (etat != null) {
                        m.poser(x, y, z, etat);
                    }
                }
            }
        }
        // les portes du hall
        for (int[] d : new int[][]{{c, z2, 0}, {c, z1, 0}, {x1, 0, 1}, {x2, 0, 1}}) {
            String face = d[2] == 0 ? (d[1] > 0 ? "south" : "north") : (d[0] > c ? "east" : "west");
            m.poser(d[0], sol + 1, d[1], Etats.porte("dark_oak_door", face, false, false, false));
            m.poser(d[0], sol + 2, d[1], Etats.porte("dark_oak_door", face, true, false, false));
        }
        // le toit-terrasse : le rebord prolongé jusqu'à la façade, une rambarde de verre tout autour
        p.cadre(x1, z1, x2, z2, Puits.HAUT - 1, "polished_andesite");
        for (int x = x1; x <= x2; x++) {
            m.poser(x, Puits.HAUT, z1, "white_stained_glass_pane");
            m.poser(x, Puits.HAUT, z2, "white_stained_glass_pane");
        }
        for (int z = z1; z <= z2; z++) {
            m.poser(x1, Puits.HAUT, z, "white_stained_glass_pane");
            m.poser(x2, Puits.HAUT, z, "white_stained_glass_pane");
        }
        for (int[] k : new int[][]{{x1, z1}, {x2, z1}, {x1, z2}, {x2, z2}}) {
            m.poser(k[0], Puits.HAUT, k[1], "chiseled_quartz_block");
            m.poser(k[0], Puits.HAUT + 1, k[1], "lantern");
        }
        // l'enseigne « QG » sur la façade sud, sous le toit (en relief d'un bloc)
        int large = Police.largeur("QG");
        int haut = Puits.HAUT - 6;
        Police.pourChaqueBloc("QG", (col, ligne, i) -> m.poser(c - large / 2 + col, haut - ligne, z2 + 1,
                "lime_concrete"));
    }
}
