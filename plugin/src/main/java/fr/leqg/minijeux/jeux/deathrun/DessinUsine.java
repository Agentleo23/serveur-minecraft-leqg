package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * L'Usine du QG (logique pure) : une chaîne de fabrication de briques et de fer, au matin. Presses, jets de vapeur,
 * pistons, rivets, flaque d'huile, caisses (tonneaux) qui tombent, four, crochets de la grue ; passerelles et tapis
 * au-dessus du vide. Trois ateliers : la chaîne de montage, la chaufferie, l'entrepôt ; la cabine a ses écrans, ses
 * tuyaux et ses leviers. Autour : la cour bétonnée, cheminées qui fument, cuves, entrepôts, tuyaux de cuivre.
 */
final class DessinUsine {

    static final Theme THEME = new Theme(
            List.of("polished_andesite", "polished_andesite", "andesite", "stone"),
            "yellow_concrete", "iron_trapdoor", "polished_andesite", "cracked_deepslate_tiles",
            "waxed_oxidized_cut_copper", "magma_block", "deepslate_bricks", "polished_deepslate", "bricks",
            "waxed_copper_block", "stone_brick_slab[type=bottom,waterlogged=false]", "light_gray_concrete",
            "glass_pane", "gray_concrete", "smooth_stone", "black_concrete", "stone_button",
            "sea_lantern", Etats.torcheMurale("wall_torch", "south"), "iron_block",
            "waxed_copper_bulb[lit=true,powered=false]", "iron_block", "anvil", "polished_andesite_stairs",
            "iron_bars", "barrel[facing=down,open=false]", "orange_concrete", "black_carpet",
            "waxed_copper_grate[waterlogged=false]");

    private DessinUsine() {
    }

    static Circuit dessiner(long graine) {
        Parcours pc = new Parcours(THEME, graine);
        pc.depart().plat(2).sauts(2)
                .piegeFacile(TypePiege.TRAPPES, "La trappe du quai")
                .piege(TypePiege.PRESSE, "La grande presse")
                .monter(2)
                .piege(TypePiege.VAPEUR, "Les jets de vapeur")
                .pont(6)
                .piege(TypePiege.PISTONS, "Les pistons")
                .piege(TypePiege.GLACE, "La flaque d'huile")
                .sauts(3)
                .piege(TypePiege.FLECHES, "Les rivets")
                .piege(TypePiege.ENCLUMES, "Les caisses qui tombent")
                .descendre(1)
                .piege(TypePiege.MURS, "Les tôles qui se referment")
                .pierres(4)
                .piege(TypePiege.EFFONDREMENT, "Le plancher pourri")
                .piege(TypePiege.DALLES, "Les dalles électriques")
                .monter(2)
                .piege(TypePiege.PRESSE, "Le marteau-pilon")
                .corniche(6)
                .piege(TypePiege.FEU, "Le four")
                .piege(TypePiege.PENDULE, "Les crochets de la grue")
                .zigzag(2)
                .piege(TypePiege.VAPEUR, "La chaudière")
                .piege(TypePiege.PISTONS, "Le dernier poinçon")
                .arrivee();
        int decor = (pc.xArrivee() + Parcours.HALL_ARRIVEE - Parcours.HALL_X1) / 2 + 40;
        Circuit c = pc.terminer(CarteDeathRun.USINE, 1500L, decor);
        decorer(pc);
        c.maquette().relier();
        return c;
    }

    private static void decorer(Parcours pc) {
        Maquette m = pc.maquette();
        Pinceau p = pc.pinceau();
        Bruit b = pc.bruit();
        Paysage.Relief r = Paysage.terrain(pc, 34, 5, "stone", (x, z, y) -> {
            if (Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0) {
                return "gray_concrete";
            }
            double h = b.hasard(x, y, z);
            return h < 0.15 ? "cracked_stone_bricks" : h < 0.3 ? "andesite" : "light_gray_concrete";
        });
        int xa = pc.xArrivee();
        ateliers(pc);
        // les cheminées à gauche, les entrepôts à droite, des cuves entre les deux
        for (int x = 0; x < xa; x += 36) {
            cheminee(p, r, x + 10, -22);
        }
        for (int x = -10; x < xa + 10; x += 32) {
            entrepot(p, r, b, x + 4, 14, x + 22, 28);
        }
        for (int x = 20; x < xa; x += 36) {
            cuve(p, r, x, -32);
        }
        // un tuyau de cuivre qui longe le parcours derrière le mur de gauche
        for (int x = -6; x < xa; x++) {
            int y = pc.haut(x) + 3;
            m.poser(x, y, Parcours.MUR_G - 2, "waxed_cut_copper");
            if (Math.floorMod(x, 10) == 0) {
                for (int yy = pc.sol(x); yy < y; yy++) {
                    m.poser(x, yy, Parcours.MUR_G - 2, "iron_bars");
                }
                m.poser(x, y, Parcours.MUR_G - 1, "waxed_copper_bulb[lit=true,powered=false]");
            }
        }
        // les bandes jaunes et noires au bord des fosses
        for (int x = 0; x < xa; x++) {
            int s = pc.sol(x);
            for (int z = -Parcours.LARGE; z <= Parcours.LARGE; z++) {
                if (pc.cel(x, z) == Parcours.Cel.SOL && !pc.marche(x)
                        && (pc.cel(x + 1, z) == Parcours.Cel.VIDE || pc.cel(x - 1, z) == Parcours.Cel.VIDE)
                        && m.est(x, s, z, "minecraft:polished_andesite")) {
                    m.poser(x, s, z, Math.floorMod(z, 2) == 0 ? "yellow_concrete" : "black_concrete");
                }
            }
        }
        Paysage.fete(pc, new String[]{"yellow", "black", "orange", "light_gray"}, "ochre_froglight", "black_concrete");
    }

    /** Les trois ateliers (chaîne de montage, chaufferie, entrepôt) et la cabine du contremaître. */
    private static void ateliers(Parcours pc) {
        Maquette m = pc.maquette();
        int a = pc.xArrivee() / 3;
        int c = 2 * pc.xArrivee() / 3;
        Paysage.repeindre(pc, a, c, new Paysage.Section("nether_bricks", "polished_blackstone_bricks",
                "red_nether_bricks", List.of("polished_blackstone", "blackstone", "polished_blackstone",
                "polished_basalt[axis=y]")));
        Paysage.repeindre(pc, c, pc.xArrivee(), new Paysage.Section("spruce_planks", "stripped_spruce_log[axis=x]",
                "spruce_log[axis=y]", List.of("smooth_stone", "spruce_planks", "smooth_stone", "stone")));
        for (int x = 1; x < pc.xArrivee(); x++) {
            if (x < a) {
                if (Math.floorMod(x, 8) == 4) {
                    Paysage.surLeMur(pc, x, "waxed_copper_bulb[lit=true,powered=false]");
                }
            } else if (x < c) {
                if (Math.floorMod(x, 9) == 2) {
                    Paysage.surLeMur(pc, x, Etats.feuDeCamp(true, "south"));
                } else if (Math.floorMod(x, 9) == 6) {
                    Paysage.surLeMur(pc, x, "blast_furnace[facing=south,lit=true]");
                }
            } else if (Math.floorMod(x, 3) == 1) {
                Paysage.surLeMur(pc, x, "barrel[facing=up,open=false]");
            }
        }
        // la cabine : des écrans allumés, un tuyau de cuivre, des leviers (pour le décor) au mur du fond
        for (int x = Parcours.CAB_X1; x < pc.xArrivee() + Parcours.GRILLE; x++) {
            int h = x < 0 ? Parcours.BASE : x >= pc.xArrivee() ? pc.sArrivee() : pc.haut(x);
            if (pc.marche(x)) {
                continue;
            }
            int z = Parcours.CAB_MUR;
            if (Math.floorMod(x, 4) == 3) {
                m.poser(x, h + 7, z, "redstone_lamp[lit=true]");
            } else if (Math.floorMod(x, 4) == 1) {
                continue; // la fenêtre du fond
            }
            if (m.vide(x, h + 7, z - 1)) {
                m.poser(x, h + 7, z - 1, "waxed_cut_copper_slab[type=top,waterlogged=false]");
            }
            if (Math.floorMod(x, 8) == 6 && m.vide(x, h + 6, z - 1)) {
                m.poser(x, h + 6, z - 1, "lever[face=wall,facing=north,powered=" + (Math.floorMod(x, 16) == 6) + "]");
            }
        }
    }

    private static void cheminee(Pinceau p, Paysage.Relief r, int x, int z) {
        int g = r.hauteur(x, z);
        if (g == Integer.MIN_VALUE) {
            return;
        }
        p.cylindre(x, z, g + 1, g + 30, 2.6, "bricks");
        p.cylindre(x, z, g + 1, g + 30, 1.4, "air");
        for (int y = g + 8; y <= g + 30; y += 8) {
            p.disque(x, z, y, 3.0, "deepslate_bricks");
        }
        p.maquette().poser(x, g + 1, z, "campfire[facing=north,lit=true,signal_fire=true,waterlogged=false]");
        p.maquette().poser(x, g, z, "hay_block[axis=y]");
    }

    private static void entrepot(Pinceau p, Paysage.Relief r, Bruit b, int x1, int z1, int x2, int z2) {
        int g = Integer.MAX_VALUE;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                int h = r.hauteur(x, z);
                if (h == Integer.MIN_VALUE) {
                    return;
                }
                g = Math.min(g, h);
            }
        }
        p.boite(x1, g - 3, z1, x2, g, z2, "stone");
        p.murs(x1, g + 1, z1, x2, g + 9, z2, "bricks");
        for (int x = x1 + 2; x < x2; x += 3) {
            p.boite(x, g + 5, z1, x + 1, g + 7, z1, "light_blue_stained_glass");
        }
        for (int x = x1; x <= x2; x++) {
            int bosse = (int) Math.round(2 * Math.sin((x - x1) * Math.PI / (x2 - x1)));
            p.boite(x, g + 10 + bosse, z1, x, g + 10 + bosse, z2, Math.floorMod(x, 4) == 0 ? "glass" : "waxed_cut_copper");
            p.boite(x, g + 10, z1, x, g + 9 + bosse, z1, "bricks");
            p.boite(x, g + 10, z2, x, g + 9 + bosse, z2, "bricks");
        }
        // de grandes portes et des caisses dans la cour
        p.boite((x1 + x2) / 2 - 2, g + 1, z1, (x1 + x2) / 2 + 2, g + 5, z1, "iron_trapdoor[facing=north,half=bottom,open=true,powered=false,waterlogged=false]");
        for (int k = 0; k < 5; k++) {
            int cx = x1 + 1 + (int) (b.hasard(x1, k) * (x2 - x1 - 2));
            p.boite(cx, g + 1, z1 - 3, cx + 1, g + 1 + (k % 2), z1 - 2, k % 2 == 0 ? "barrel[facing=up,open=false]" : "spruce_planks");
        }
    }

    private static void cuve(Pinceau p, Paysage.Relief r, int x, int z) {
        int g = r.hauteur(x, z);
        if (g == Integer.MIN_VALUE) {
            return;
        }
        p.cylindre(x, z, g + 1, g + 3, 4.5, "iron_block");
        p.cylindre(x, z, g + 4, g + 12, 4.5, "light_gray_concrete");
        p.disque(x, z, g + 13, 4.5, "iron_block");
        p.disque(x, z, g + 8, 4.6, "orange_concrete");
        p.ligne(x + 5, g + 1, z, x + 5, g + 13, z, "ladder[facing=east,waterlogged=false]");
    }
}
