package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * La Chute dans le ciel (logique pure) : au coucher du soleil, trois chutes sans parois depuis des anneaux de nuages,
 * à travers des nuages troués, des branches de cerisier et des lanternes, jusqu'aux lacs des îles volantes. Sortir de la
 * colonne compte comme une touche.
 */
final class DessinCiel {

    static final Puits.Allure ALLURE = new Puits.Allure(null, null, "sea_lantern", "white_wool", "dirt",
            "moss_block");
    static final Chutes.Obstacles OBSTACLES = new Chutes.Obstacles("white_wool", "stripped_cherry_log[axis=x]",
            "stripped_cherry_log[axis=z]", "shroomlight", "pink_wool");

    private DessinCiel() {
    }

    static Chute dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine);
        int[] centres = {-28, 0, 28};
        int lac = Puits.eauY();
        // les îles volantes sous chaque lac
        for (int c : centres) {
            Ile.dessiner(m, b, Ile.ronde(b, c, 0, 11, 2), c - 14, -14, c + 14, 14, lac, 14, 1.2);
        }
        Niveau n1 = Chutes.facile(new Puits(m, centres[0], 0, 2, false, ALLURE), OBSTACLES, "Les Nuages");
        Niveau n2 = Chutes.moyen(new Puits(m, centres[1], 0, 0, true, ALLURE), OBSTACLES, "Le Verger");
        Niveau n3 = Chutes.dur(new Puits(m, centres[2], 0, 3, true, ALLURE), OBSTACLES, "L'Arc-en-ciel");
        // des cerisiers sur les îles, loin des lacs
        for (int c : centres) {
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + 0.6;
                int x = c + (int) Math.round(Math.cos(a) * 9);
                int z = (int) Math.round(Math.sin(a) * 9);
                Decor.cerisier(m, b, x, sommet(m, x, z, lac), z, 5);
            }
        }
        // un arc-en-ciel derrière, des nuages autour
        String[] couleurs = {"red", "orange", "yellow", "lime", "light_blue", "blue", "purple"};
        for (int k = 0; k < couleurs.length; k++) {
            double r = 46 - k;
            for (int t = 0; t <= 180; t++) {
                double a = Math.toRadians(t);
                int x = (int) Math.round(Math.cos(a) * r);
                int y = lac - 10 + (int) Math.round(Math.sin(a) * r * 0.9);
                m.poser(x, y, -36, couleurs[k] + "_concrete");
            }
        }
        Pinceau p = new Pinceau(m);
        for (int i = 0; i < 14; i++) {
            int x = -60 + (int) (b.hasard(i, 1) * 120);
            int z = (b.hasard(i, 2) < 0.5 ? -1 : 1) * (18 + (int) (b.hasard(i, 3) * 14));
            int y = lac + (int) (b.hasard(i, 4) * 60);
            double r = 4 + b.hasard(i, 5) * 4;
            p.boule(x, y, z, r, r * 0.45, r * 0.7, "white_wool", true);
            p.boule(x + (int) r, y + 1, z, r * 0.7, r * 0.4, r * 0.6, "white_wool", true);
        }
        PlanArene.Point spect = new PlanArene.Point(0.5, Puits.HAUT + 14, 30, 180, 30);
        return new Chute(CarteParkour.CIEL, m, List.of(n1, n2, n3), spect, 12_500, 0, 0, 64);
    }

    private static int sommet(Maquette m, int x, int z, int depuis) {
        for (int y = depuis + 4; y > depuis - 10; y--) {
            if (!m.vide(x, y, z)) {
                return y + 1;
            }
        }
        return depuis;
    }
}
