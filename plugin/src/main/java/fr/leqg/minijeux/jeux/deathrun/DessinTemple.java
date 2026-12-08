package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * Le Temple du QG (logique pure) : un long couloir de grès et d'or au cœur de la jungle, à midi. Trappes, flèches des
 * gardiens, dalles maudites, lames, braseros, nid d'araignées, éboulement, murs qui cognent ou se referment ; des
 * marches, des sauts, des pierres sur le vide et une corniche. Trois salles : les colonnes (grès et vases), la crypte
 * (pierre moussue, lanternes des âmes, toiles), le jardin (mousse, azalées). Autour : collines de jungle, grands
 * arbres à lianes (jamais collés au couloir), ruines, une pyramide derrière le départ, un bassin.
 */
final class DessinTemple {

    static final Theme THEME = new Theme(
            List.of("sandstone", "smooth_sandstone", "sandstone", "cut_sandstone"),
            "chiseled_sandstone", "jungle_trapdoor", "smooth_sandstone", "cracked_stone_bricks",
            "cracked_deepslate_bricks", "lava", "sandstone", "cut_sandstone", "sandstone", "chiseled_sandstone",
            "cut_sandstone_slab[type=bottom,waterlogged=false]", "smooth_sandstone", "glass_pane",
            "cut_sandstone", "jungle_planks", "chiseled_sandstone", "polished_blackstone_button", "shroomlight",
            Etats.torcheMurale("wall_torch", "south"), "cut_sandstone", "chiseled_stone_bricks",
            "chiseled_sandstone", "chiseled_stone_bricks", "sandstone_stairs", "iron_bars", "anvil[facing=north]",
            "chiseled_red_sandstone", "", "netherrack");

    private DessinTemple() {
    }

    static Circuit dessiner(long graine) {
        Parcours pc = new Parcours(THEME, graine);
        pc.depart().plat(2).sauts(2)
                .piegeFacile(TypePiege.TRAPPES, "Les trappes du hall")
                .monter(2)
                .piege(TypePiege.FLECHES, "Les flèches des gardiens")
                .sauts(3)
                .piege(TypePiege.DALLES, "Les dalles maudites")
                .piege(TypePiege.PENDULE, "Les lames du temple")
                .pierres(4)
                .piege(TypePiege.FEU, "Les braseros")
                .descendre(2)
                .piege(TypePiege.TOILES, "Le nid d'araignées")
                .piege(TypePiege.EBOULEMENT, "L'éboulement")
                .corniche(6)
                .piege(TypePiege.PISTONS, "Les murs qui cognent")
                .piege(TypePiege.EFFONDREMENT, "Le sol qui croule")
                .monter(1)
                .piege(TypePiege.MURS, "Les murs qui se referment")
                .zigzag(2)
                .piege(TypePiege.FLECHES, "Les sarbacanes")
                .piege(TypePiege.PRESSE, "La pierre qui écrase")
                .pont(5)
                .piege(TypePiege.TRAPPES, "Le puits caché")
                .piege(TypePiege.PENDULE, "Les haches de bronze")
                .monter(1)
                .piege(TypePiege.FEU, "Le dernier brasier")
                .arrivee();
        int decor = (pc.xArrivee() + Parcours.HALL_ARRIVEE - Parcours.HALL_X1) / 2 + 40;
        Circuit c = pc.terminer(CarteDeathRun.TEMPLE, 6000L, decor);
        decorer(pc);
        c.maquette().relier();
        return c;
    }

    private static void decorer(Parcours pc) {
        Maquette m = pc.maquette();
        Pinceau p = pc.pinceau();
        Bruit b = pc.bruit();
        Paysage.Relief r = Paysage.terrain(pc, 34, 16, "dirt", (x, z, y) -> {
            double h = b.hasard(x, y, z);
            return h < 0.12 ? "coarse_dirt" : h < 0.2 ? "podzol" : h < 0.24 ? "moss_block" : "grass_block[snowy=false]";
        });
        int x1 = Parcours.HALL_X1 - 34;
        int x2 = pc.xArrivee() + Parcours.HALL_ARRIVEE + 34;
        salles(pc);
        // la pyramide derrière le départ
        int px = Parcours.HALL_X1 - 18;
        for (int k = 0; k < 12; k++) {
            p.boite(px - 12 + k, Parcours.BASE - 1 + k, -14 + k, px + 12 - k, Parcours.BASE - 1 + k, 14 - k,
                    k % 3 == 2 ? "chiseled_sandstone" : "smooth_sandstone");
        }
        p.boite(px - 1, Parcours.BASE + 11, -2, px + 1, Parcours.BASE + 13, 2, "gold_block");
        m.poser(px, Parcours.BASE + 14, 0, "beacon");
        // des ruines, des arbres, des fleurs, des buissons
        for (int x = x1 + 2; x <= x2 - 2; x++) {
            for (int z = -42; z <= 42; z++) {
                int g = r.hauteur(x, z);
                if (g == Integer.MIN_VALUE || Paysage.ecart(pc, x, z) < 3) {
                    continue;
                }
                double h = b.hasard(x * 3, z * 5);
                if (h < 0.012 && Paysage.ecart(pc, x, z) > 11) {
                    Paysage.arbre(p, b, x, g, z, 9 + (int) (b.hasard(z, x) * 7), "jungle_log", "jungle_leaves",
                            3.5 + b.hasard(x, z) * 1.5, true);
                } else if (h < 0.018) {
                    Decor.buisson(m, b, x, g + 1, z, 1.6);
                } else if (h < 0.022 && Paysage.ecart(pc, x, z) > 6) {
                    ruine(p, b, x, g, z);
                } else if (h < 0.12 && m.vide(x, g + 1, z)) {
                    m.poser(x, g + 1, z, h < 0.06 ? "short_grass" : h < 0.08 ? "fern" : h < 0.1 ? "large_fern[half=lower]"
                            : Decor.FLEURS.get((int) (h * 1000) % Decor.FLEURS.size()));
                    if (h >= 0.08 && h < 0.1) {
                        m.poser(x, g + 2, z, "large_fern[half=upper]");
                    }
                }
            }
        }
        // le bassin, à droite après la moitié du parcours
        int bx = pc.xArrivee() / 2;
        for (int x = bx - 9; x <= bx + 9; x++) {
            for (int z = 14; z <= 26; z++) {
                double d = Math.pow((x - bx) / 9.0, 2) + Math.pow((z - 20) / 6.0, 2);
                int g = r.hauteur(x, z);
                if (d <= 1 && g != Integer.MIN_VALUE) {
                    for (int y = g - 2; y <= g + 6; y++) {
                        m.poser(x, y, z, null);
                    }
                    m.poser(x, g - 3, z, "sand");
                    m.poser(x, g - 2, z, "water[level=0]");
                    m.poser(x, g - 1, z, "water[level=0]");
                    if (d < 0.5 && b.hasard(x, z) < 0.06) {
                        m.poser(x, g, z, "lily_pad");
                    }
                }
            }
        }
        // l'or du QG sur les piliers du mur de gauche, et des têtes de gardiens
        for (int x = 6; x < pc.xArrivee() / 3; x += 12) {
            int h = pc.haut(x);
            if (Paysage.surLeMur(pc, x, "gold_block")) {
                m.poser(x, h + 7, Parcours.MUR_G, "carved_pumpkin[facing=south]");
            }
        }
        Paysage.fete(pc, new String[]{"yellow", "orange", "lime", "green", "red"}, "shroomlight", "polished_blackstone");
    }

    /** Les trois salles : les colonnes (le grès d'origine, des vases), la crypte, le jardin. */
    private static void salles(Parcours pc) {
        Maquette m = pc.maquette();
        int a = pc.xArrivee() / 3;
        int c = 2 * pc.xArrivee() / 3;
        Paysage.repeindre(pc, a, c, new Paysage.Section("stone_bricks", "mossy_stone_bricks",
                "chiseled_stone_bricks", List.of("stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks",
                "stone_bricks")));
        Paysage.repeindre(pc, c, pc.xArrivee(), new Paysage.Section("mossy_stone_bricks", "moss_block",
                "chiseled_sandstone", List.of("sandstone", "moss_block", "smooth_sandstone", "sandstone")));
        for (int x = 1; x < pc.xArrivee(); x++) {
            int h = pc.haut(x);
            if (x < a) {
                if (Math.floorMod(x, 6) == 3) {
                    Paysage.surLeMur(pc, x, "decorated_pot[cracked=false,facing=south,waterlogged=false]");
                }
            } else if (x < c) {
                if (Math.floorMod(x, 6) == 0) {
                    Paysage.surLeMur(pc, x, Etats.lanterne("soul_lantern", false));
                } else if (Math.floorMod(x, 9) == 4 && m.vide(x, h + 5, -Parcours.LARGE)) {
                    m.poser(x, h + 5, -Parcours.LARGE, "cobweb");
                }
            } else if (Math.floorMod(x, 4) == 1) {
                Paysage.surLeMur(pc, x, Math.floorMod(x, 8) == 1 ? "flowering_azalea" : "azalea");
            } else if (Math.floorMod(x, 4) == 3) {
                Paysage.surLeMur(pc, x, Etats.feuilles("azalea_leaves"));
            }
        }
    }

    private static void ruine(Pinceau p, Bruit b, int x, int g, int z) {
        int h = 2 + (int) (b.hasard(x, z, 7) * 4);
        for (int y = g + 1; y <= g + h; y++) {
            p.bloc(x, y, z, b.hasard(x, y, z) < 0.3 ? "mossy_stone_bricks" : "cracked_stone_bricks");
        }
        p.bloc(x, g + h + 1, z, "chiseled_sandstone");
        p.maquette().poserSiVide(x + 1, g + 1, z, "mossy_cobblestone_slab[type=bottom,waterlogged=false]");
    }
}
