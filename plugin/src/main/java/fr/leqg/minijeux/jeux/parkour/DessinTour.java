package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * La Tour du QG (logique pure) : trois tours blanches aux bandes vertes, côte à côte dans le jardin du QG ; on saute du
 * toit de chacune dans son puits, entre les planchers troués, les poutres et les lustres, jusqu'au bassin du fond.
 */
final class DessinTour {

    static final Puits.Allure ALLURE = new Puits.Allure("smooth_quartz", "lime_concrete", "sea_lantern",
            "polished_andesite", "prismarine_bricks", "smooth_quartz");
    static final Chutes.Obstacles OBSTACLES = new Chutes.Obstacles("white_concrete", "stripped_birch_log[axis=x]",
            "stripped_birch_log[axis=z]", "sea_lantern", "bookshelf");

    private DessinTour() {
    }

    static Chute dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine);
        int[] centres = {-28, 0, 28};
        // le jardin
        Pinceau p = new Pinceau(m);
        int sol = Puits.eauY() - 4;
        for (int x = -58; x <= 58; x++) {
            for (int z = -26; z <= 26; z++) {
                p.colonne(x, z, sol - 4, sol - 1, "dirt");
                boolean allee = Math.abs(z) <= 1 || Math.floorMod(x, 28) <= 1;
                m.poser(x, sol, z, allee ? "gravel" : "grass_block");
                if (!allee) {
                    double f = b.hasard(x, z);
                    if (f < 0.05) {
                        m.poser(x, sol + 1, z, Decor.FLEURS.get((int) (b.hasard(z, x) * Decor.FLEURS.size())));
                    } else if (f < 0.2) {
                        m.poser(x, sol + 1, z, "short_grass");
                    }
                }
            }
        }
        for (int i = 0; i < 16; i++) {
            int x = -54 + (int) (b.hasard(i, 3) * 108);
            int z = (b.hasard(i, 5) < 0.5 ? -1 : 1) * (14 + (int) (b.hasard(i, 7) * 10));
            Decor.cerisier(m, b, x, sol + 1, z, 5 + (int) (b.hasard(i, 9) * 3));
        }
        Niveau n1 = Chutes.facile(new Puits(m, centres[0], 0, 0, false, ALLURE), OBSTACLES, "La Bibliothèque");
        Niveau n2 = Chutes.moyen(new Puits(m, centres[1], 0, 1, false, ALLURE), OBSTACLES, "Les Planchers");
        Niveau n3 = Chutes.dur(new Puits(m, centres[2], 0, 2, true, ALLURE), OBSTACLES, "Le Grenier");
        // les murs des tours : des bibliothèques et des fenêtres vues de dehors, un toit de quartz au-dessus du rebord
        for (int c : centres) {
            for (int y = sol + 1; y < Puits.HAUT - 1; y += 6) {
                m.poser(c, y + 2, -Puits.R - 1, "light_blue_stained_glass");
                m.poser(c, y + 2, Puits.R + 1, "light_blue_stained_glass");
            }
            for (int[] k : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
                int x = c + k[0] * (Puits.R + 3);
                int z = k[1] * (Puits.R + 3);
                p.colonne(x, z, sol + 1, Puits.HAUT - 2, "quartz_pillar");
                m.poser(x, Puits.HAUT - 1, z, "chiseled_quartz_block");
                m.poser(x, Puits.HAUT, z, Etats.banniere("lime", 0));
            }
        }
        PlanArene.Point spect = new PlanArene.Point(0.5, Puits.HAUT + 14, 30, 180, 30);
        return new Chute(CarteParkour.TOUR, m, List.of(n1, n2, n3), spect, 6_000, 0, 0, 64);
    }
}
