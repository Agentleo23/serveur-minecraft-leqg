package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * Le Château de glace (logique pure) : les remparts d'un château gelé, au coucher du soleil. Sol de glace,
 * stalactites, congères, bourrasques, trappes, glace qui craque, pendules de glace, murs qui se referment ; des
 * marches, des sauts et un pont sur le vide. Le sol normal est de neige et de pierre (il ne glisse pas) ; trois
 * parties : la grotte de glace, le hall gelé (quartz, lanternes des âmes), le pont (bannières). Autour : la neige, des
 * sapins, des pics de glace, des tours à créneaux et un lac gelé.
 */
final class DessinGlace {

    /**
     * Le sol normal ne glisse pas (neige, calcite, quartz) : seule la glace des pièges glisse, et les dalles fragiles
     * (glace translucide, verre bleu) se voient sur le sol blanc.
     */
    static final Theme THEME = new Theme(
            List.of("snow_block", "calcite", "snow_block", "smooth_quartz"),
            "polished_andesite", "spruce_trapdoor", "light_gray_concrete", "ice",
            "light_blue_stained_glass", "powder_snow", "packed_ice", "polished_diorite", "snow_block",
            "quartz_pillar[axis=y]", "diorite_slab[type=bottom,waterlogged=false]", "polished_andesite", "glass_pane",
            "polished_diorite", "spruce_planks", "light_blue_concrete", "birch_button", "sea_lantern",
            Etats.torcheMurale("soul_wall_torch", "south"), "packed_ice", "polished_blackstone", "packed_ice",
            "blue_ice", "polished_diorite_stairs", "iron_bars", "ice", "polished_blackstone_bricks", "", "");

    private DessinGlace() {
    }

    static Circuit dessiner(long graine) {
        Parcours pc = new Parcours(THEME, graine);
        pc.depart().plat(2).sauts(2)
                .piegeFacile(TypePiege.GLACE, "Le sol de glace")
                .piege(TypePiege.STALACTITES, "Les stalactites")
                .monter(2)
                .piege(TypePiege.CONGERE, "La congère")
                .sauts(3)
                .piege(TypePiege.BOURRASQUE, "La bourrasque")
                .piege(TypePiege.TRAPPES, "Les trappes du rempart")
                .pont(5)
                .piege(TypePiege.DALLES, "La glace fine")
                .piege(TypePiege.PENDULE, "Les pendules de glace")
                .descendre(2)
                .piege(TypePiege.FLECHES, "Les arbalètes du château")
                .pierres(4)
                .piege(TypePiege.EFFONDREMENT, "La glace qui craque")
                .monter(1)
                .piege(TypePiege.MURS, "Les murs de glace")
                .corniche(6)
                .piege(TypePiege.GLACE, "La patinoire")
                .piege(TypePiege.STALACTITES, "Les glaçons géants")
                .zigzag(2)
                .piege(TypePiege.PRESSE, "Le bloc de glace")
                .piege(TypePiege.BOURRASQUE, "Le souffle du nord")
                .monter(1)
                .piege(TypePiege.CONGERE, "La dernière congère")
                .arrivee();
        int decor = (pc.xArrivee() + Parcours.HALL_ARRIVEE - Parcours.HALL_X1) / 2 + 40;
        Circuit c = pc.terminer(CarteDeathRun.GLACE, 12300L, decor);
        decorer(pc);
        c.maquette().relier();
        return c;
    }

    private static void decorer(Parcours pc) {
        Maquette m = pc.maquette();
        Pinceau p = pc.pinceau();
        Bruit b = pc.bruit();
        Paysage.Relief r = Paysage.terrain(pc, 34, 18, "packed_ice", (x, z, y) -> {
            double h = b.hasard(x, y, z);
            return h < 0.1 ? "powder_snow" : h < 0.16 ? "packed_ice" : "snow_block";
        });
        int x1 = Parcours.HALL_X1 - 34;
        int x2 = pc.xArrivee() + Parcours.HALL_ARRIVEE + 34;
        // les tours à créneaux le long du rempart de gauche
        for (int x = 4; x < pc.xArrivee(); x += 30) {
            tour(p, r, x, -12);
        }
        tour(p, r, Parcours.HALL_X1 - 6, -14);
        tour(p, r, Parcours.HALL_X1 - 6, 12);
        tour(p, r, pc.xArrivee() + Parcours.HALL_ARRIVEE + 6, -14);
        tour(p, r, pc.xArrivee() + Parcours.HALL_ARRIVEE + 6, 14);
        parties(pc);
        // créneaux sur le mur de gauche
        for (int x = 0; x < pc.xArrivee(); x++) {
            if (Math.floorMod(x, 2) == 0 && m.vide(x, pc.haut(x) + 7, Parcours.MUR_G)
                    && m.est(x, pc.haut(x) + 6, Parcours.MUR_G, "diorite_slab")) {
                m.poser(x, pc.haut(x) + 7, Parcours.MUR_G, "polished_diorite");
            }
        }
        // le lac gelé à droite
        int lx = pc.xArrivee() / 3;
        for (int x = lx - 14; x <= lx + 14; x++) {
            for (int z = 13; z <= 30; z++) {
                double d = Math.pow((x - lx) / 14.0, 2) + Math.pow((z - 22) / 8.0, 2);
                int g = r.hauteur(x, z);
                if (d <= 1 && g != Integer.MIN_VALUE) {
                    for (int y = g; y <= g + 18; y++) {
                        m.poser(x, y, z, null);
                    }
                    m.poser(x, g - 1, z, b.hasard(x, z) < 0.15 ? "packed_ice" : "ice");
                }
            }
        }
        // sapins enneigés et pics de glace
        for (int x = x1 + 2; x <= x2 - 2; x++) {
            for (int z = -42; z <= 42; z++) {
                int g = r.hauteur(x, z);
                if (g == Integer.MIN_VALUE || Paysage.ecart(pc, x, z) < 5 || !m.est(x, g, z, "minecraft:snow_block")) {
                    continue;
                }
                double h = b.hasard(x * 7, z * 3);
                if (h < 0.016) {
                    Paysage.sapin(p, x, g, z, 7 + (int) (b.hasard(z, x) * 6), true);
                } else if (h < 0.02) {
                    pic(p, b, x, g, z);
                } else if (h < 0.2 && m.vide(x, g + 1, z)) {
                    m.poser(x, g + 1, z, "snow[layers=" + (1 + (int) (h * 10)) + "]");
                }
            }
        }
        Paysage.fete(pc, new String[]{"light_blue", "white", "cyan", "blue"}, "sea_lantern", "polished_blackstone");
    }

    /** Les trois parties : la grotte de glace, le hall gelé, le pont du rempart. */
    private static void parties(Parcours pc) {
        Maquette m = pc.maquette();
        int a = pc.xArrivee() / 3;
        int c = 2 * pc.xArrivee() / 3;
        Paysage.repeindre(pc, 1, a, new Paysage.Section("packed_ice", "snow_block", "blue_ice",
                List.of("snow_block", "snow_block", "calcite", "polished_diorite")));
        Paysage.repeindre(pc, a, c, new Paysage.Section("smooth_quartz", "quartz_bricks", "quartz_pillar[axis=y]",
                List.of("smooth_quartz", "white_concrete", "calcite", "smooth_quartz")));
        String[] bannieres = {"light_blue", "white", "blue"};
        for (int x = 1; x < pc.xArrivee(); x++) {
            int h = pc.haut(x);
            if (x < a) {
                if (Math.floorMod(x, 5) == 2) {
                    Paysage.surLeMur(pc, x, "ice");
                }
            } else if (x < c) {
                if (Math.floorMod(x, 6) == 0) {
                    Paysage.surLeMur(pc, x, Etats.lanterne("soul_lantern", false));
                }
            } else if (Math.floorMod(x, 6) == 0 && m.vide(x, h + 4, -Parcours.LARGE)
                    && !m.vide(x, h + 4, Parcours.MUR_G)) {
                m.poser(x, h + 4, -Parcours.LARGE, Etats.banniereMurale(bannieres[Math.floorMod(x / 6, 3)], "south"));
            }
        }
    }

    private static void tour(Pinceau p, Paysage.Relief r, int x, int z) {
        int g = r.hauteur(x, z);
        if (g == Integer.MIN_VALUE) {
            g = r.hauteur(x, z - 6);
        }
        if (g == Integer.MIN_VALUE) {
            return;
        }
        p.cylindre(x, z, g - 2, g + 22, 4.0, "polished_diorite");
        p.cylindre(x, z, g + 1, g + 22, 2.8, "air");
        p.disque(x, z, g + 22, 4.6, "packed_ice");
        for (int a = 0; a < 16; a += 2) {
            double an = a * Math.PI / 8;
            p.bloc(x + (int) Math.round(Math.cos(an) * 4.3), g + 23, z + (int) Math.round(Math.sin(an) * 4.3), "polished_diorite");
        }
        p.cylindre(x, z, g + 23, g + 23, 2.5, "air");
        for (int k = 0; k < 7; k++) {
            p.disque(x, z, g + 24 + k, 3.4 - k * 0.5, k < 6 ? "blue_ice" : "sea_lantern");
        }
        for (int y = g + 6; y <= g + 18; y += 6) {
            p.bloc(x + 4, y, z, "light_blue_stained_glass");
            p.bloc(x - 4, y, z, "light_blue_stained_glass");
            p.bloc(x, y, z + 4, "light_blue_stained_glass");
            p.bloc(x, y, z - 4, "light_blue_stained_glass");
        }
        p.maquette().poser(x, g + 21, z, Etats.lanterne("soul_lantern", true));
        p.maquette().poser(x, g + 22, z, "iron_chain[axis=y,waterlogged=false]");
    }

    private static void pic(Pinceau p, Bruit b, int x, int g, int z) {
        int h = 4 + (int) (b.hasard(x, z, 3) * 9);
        for (int y = 1; y <= h; y++) {
            double rr = Math.max(0.4, 1.6 * (1 - (double) y / h));
            p.disque(x, z, g + y, rr, "packed_ice");
        }
    }
}
