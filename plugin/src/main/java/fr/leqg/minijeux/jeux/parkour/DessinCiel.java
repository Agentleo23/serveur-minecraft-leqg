package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.parkour.Chutes.Sorte;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * La Chute dans le ciel (logique pure) : au coucher du soleil, cinq chutes sans parois, chacune sous une couronne de
 * nuages bien blancs, à travers des anneaux et des planchers roses et jaunes, des îlots fleuris, jusqu'aux lacs des
 * îles volantes. Sortir de la colonne compte comme une touche.
 */
final class DessinCiel {

    static final Puits.Allure ALLURE = new Puits.Allure(null, null, "sea_lantern", "white_concrete", "dirt",
            "moss_block");
    static final Chutes.Obstacles OBSTACLES = new Chutes.Obstacles("pink_concrete", "yellow_concrete",
            "stripped_cherry_log", "pearlescent_froglight", "pink_terracotta");
    static final List<Sorte> SORTES = List.of(Sorte.ANNEAU, Sorte.ENTONNOIR, Sorte.PLANCHER, Sorte.CROIX,
            Sorte.CHICANE);
    static final String[] NOMS = {"Les Nuages", "Le Verger", "Les Anneaux", "La Tempête", "L'Arc-en-ciel"};
    static final long RECETTE = 3301;

    private DessinCiel() {
    }

    static Chute dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine);
        int lac = Puits.eauY();
        // les îles volantes sous chaque lac
        for (int c : Chutes.CENTRES) {
            Ile.dessiner(m, b, Ile.ronde(b, c, 0, 11, 2), c - 14, -14, c + 14, 14, lac, 16, 1.2, true);
            // des cerisiers sur les îles, autour du lac (le puits est creusé ensuite : rien n'y dépasse)
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + 0.6;
                int x = c + (int) Math.round(Math.cos(a) * 9);
                int z = (int) Math.round(Math.sin(a) * 9);
                Decor.cerisier(m, b, x, sommet(m, x, z, lac), z, 5);
            }
        }
        List<Niveau> niveaux = Chutes.serie(m, ALLURE, OBSTACLES, Chutes::ilot, SORTES, RECETTE, NOMS);
        Pinceau p = new Pinceau(m);
        for (int c : Chutes.CENTRES) {
            // la couronne de nuages autour du rebord : blanche, épaisse, elle borde le plongeoir
            int d = Puits.R + 4;
            for (int x = c - d - 3; x <= c + d + 3; x++) {
                for (int z = -d - 3; z <= d + 3; z++) {
                    double e = Math.max(Math.abs(x - c), Math.abs(z));
                    if (e < d) {
                        continue;
                    }
                    double bosse = b.lisse(x * 1.7, z * 1.7, 3.0);
                    if (e > d + 1 + bosse * 2.5) {
                        continue;
                    }
                    int haut = Puits.HAUT + (e <= d + 1 ? 1 : 0) + (int) Math.round(bosse * 2);
                    for (int y = Puits.HAUT - 3 + (int) Math.round((e - d) * 0.6); y <= haut; y++) {
                        m.poser(x, y, z, b.hasard(x, y, z) < 0.35 ? "white_concrete_powder" : "white_wool");
                    }
                }
            }
            // sous le rebord, une barbe de nuage qui s'effiloche
            for (int k = 0; k < 6; k++) {
                int x = c + (int) ((b.hasard(c, k) - 0.5) * 2 * (d + 2));
                int z = (b.hasard(k, c) < 0.5 ? -1 : 1) * (d + 1);
                p.boule(x, Puits.HAUT - 5, z, 2.5, 1.5, 2.0, "white_wool", true);
            }
        }
        // un arc-en-ciel derrière, des nuages autour
        String[] couleurs = {"red", "orange", "yellow", "lime", "light_blue", "blue", "purple"};
        for (int k = 0; k < couleurs.length; k++) {
            double r = 70 - k;
            for (int t = 0; t <= 360; t++) {
                double a = Math.toRadians(t / 2.0);
                int x = (int) Math.round(Math.cos(a) * r);
                int y = lac - 10 + (int) Math.round(Math.sin(a) * r * 0.9);
                m.poser(x, y, -48, couleurs[k] + "_concrete");
            }
        }
        for (int i = 0; i < 26; i++) {
            int x = -96 + (int) (b.hasard(i, 1) * 192);
            int z = (b.hasard(i, 2) < 0.5 ? -1 : 1) * (24 + (int) (b.hasard(i, 3) * 26));
            int y = lac - 20 + (int) (b.hasard(i, 4) * 130);
            double r = 4 + b.hasard(i, 5) * 5;
            p.boule(x, y, z, r, r * 0.45, r * 0.7, "white_wool", true);
            p.boule(x + (int) r, y + 1, z, r * 0.7, r * 0.4, r * 0.6, "white_wool", true);
        }
        PlanArene.Point spect = new PlanArene.Point(0.5, Puits.HAUT + 10, 46, 180, 25);
        return new Chute(CarteParkour.CIEL, m, niveaux, spect, 12_500, 0, 0, 104);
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
