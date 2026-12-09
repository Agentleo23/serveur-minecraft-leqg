package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.parkour.Plateforme.Forme;
import fr.leqg.minijeux.jeux.parkour.Traceur.Sens;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * Les Toits du QG (logique pure) : une course au coucher du soleil sur les toits de la ville du QG, de cheminée en
 * cheminée, par les antennes, les toits en pente et les échelles, jusqu'au sommet de la grande tour. En bas : rues,
 * immeubles de briques, de pierre et de crépi, fenêtres éclairées, châteaux d'eau, lampadaires.
 */
final class DessinToits {

    static final Atelier.Style STYLE = new Atelier.Style(
            "polished_andesite", "chiseled_stone_bricks", "sea_lantern", "lime", "gold_block",
            List.of("smooth_stone", "bricks", "polished_granite", "stone_bricks", "polished_deepslate"),
            List.of("stone_bricks", "bricks", "granite", "stone_bricks", "deepslate_bricks"),
            List.of("smooth_stone_slab", "brick_slab", "spruce_slab", "dark_oak_slab", "deepslate_tile_slab"),
            List.of("spruce_fence", "spruce_fence", "dark_oak_fence", "nether_brick_fence", "dark_oak_fence"),
            List.of("andesite_wall", "brick_wall", "granite_wall", "stone_brick_wall", "deepslate_brick_wall"),
            "spruce_trapdoor", "stripped_dark_oak_log", "dark_oak_planks");

    private DessinToits() {
    }

    /** Le tracé (toujours le même : les records d'une carte se comparent). */
    static Traceur tracer(Atelier at) {
        Traceur t = new Traceur(at, (m, p, n) -> { });
        t.depart(-56, -2, -52, 2, 76);
        // 1. les climatiseurs : de grands appuis, des sauts courts
        t.saut(Sens.EST, 1, 0, 1, 3, 2, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, 3, 2, Forme.BLOC);
        t.saut(Sens.EST, 1, 1, 0, 3, 2, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 1, 2, 2, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, -1, 3, 2, Forme.BLOC);
        t.saut(Sens.EST, 1, 1, 0, 2, 2, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, 2, 3, Forme.BLOC);
        t.point(Sens.EST, 1, 1, -1, 3, 3);
        // 2. les cheminées : un bloc, en biais, plus haut, plus bas
        t.saut(Sens.EST, 2, 0, 1);
        t.saut(Sens.EST, 2, 0, 1);
        t.saut(Sens.EST, 2, 1, 0);
        t.saut(Sens.EST, 2, 0, -1, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 3, -1, 0);
        t.saut(Sens.NORD, 2, 0, -1);
        t.saut(Sens.NORD, 2, 1, 0);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 3. les antennes et l'échelle du château d'eau
        t.saut(Sens.NORD, 2, 0, 1, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, 1, Forme.BARRIERE);
        t.saut(Sens.NORD, 1, 0, 0, Forme.BLOC);
        t.echelle(Sens.NORD, 5, 1);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 0, 1, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 0);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 4. les toits en pente : dalles, trappes, de grands sauts
        t.saut(Sens.EST, 2, 0, 1, Forme.DALLE);
        t.saut(Sens.EST, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.EST, 2, 0, 0, Forme.BLOC);
        t.saut(Sens.EST, 3, 0, 0, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 1, Forme.TRAPPE);
        t.saut(Sens.EST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.EST, 3, 0, -1, Forme.BLOC);
        t.point(Sens.EST, 2, 0, -1, 3, 3);
        // 5. la grande tour : murets, échelle, sauts en biais, l'arrivée
        t.saut(Sens.NORD, 2, 0, 1, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 0, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 1, Forme.BARRIERE);
        t.saut(Sens.NORD, 1, 0, 0, Forme.BLOC);
        t.echelle(Sens.NORD, 6, 1);
        t.saut(Sens.NORD, 3, 0, 0);
        t.saut(Sens.NORD, 2, 1, 1);
        t.saut(Sens.NORD, 3, 0, -1);
        t.point(Sens.NORD, 2, 0, -2, 5, 5);
        return t;
    }

    static Parcours dessiner(long graine) {
        Maquette m = new Maquette();
        Atelier at = new Atelier(m);
        Traceur t = tracer(at);
        Bruit b = new Bruit(graine);
        Parcours brouillon = parcours(m, t, 0, 0, 0);
        int[] bornes = Paysage.bornes(brouillon, 26);
        ville(m, b, brouillon, bornes);
        at.habiller(brouillon, STYLE, 40);
        double cx = (bornes[0] + bornes[2]) / 2.0;
        double cz = (bornes[1] + bornes[3]) / 2.0;
        int decor = Math.max(bornes[2] - bornes[0], bornes[3] - bornes[1]) / 2 + 4;
        return parcours(m, t, cx, cz, decor);
    }

    private static Parcours parcours(Maquette m, Traceur t, double cx, double cz, int decor) {
        Plateforme d = t.appuis().getFirst();
        Plateforme a = t.appuis().getLast();
        PlanArene.Point spect = new PlanArene.Point(a.milieuX() + 6, a.dessus() + 14, a.milieuZ() + 10, 150, 35);
        return new Parcours(CarteParkour.TOITS, m, t.appuis(), t.points(), t.retours(),
                Atelier.apparitions(d, -90), spect, 12_300, cx, cz, decor);
    }

    // ════════════════════════════════════════════════════════════
    //  La ville
    // ════════════════════════════════════════════════════════════

    private static final int SOL = 40;
    private static final String[] MURS = {"bricks", "stone_bricks", "white_terracotta", "light_gray_concrete",
            "mud_bricks", "terracotta", "polished_andesite", "deepslate_bricks"};
    private static final String[] TOITS = {"smooth_stone", "polished_andesite", "gray_concrete", "stone_bricks"};

    private static void ville(Maquette m, Bruit b, Parcours pc, int[] bornes) {
        Pinceau p = new Pinceau(m);
        // le sol : rues de pierre, trottoirs
        p.boite(bornes[0], SOL - 3, bornes[1], bornes[2], SOL - 1, bornes[3], "stone");
        p.boite(bornes[0], SOL, bornes[1], bornes[2], SOL, bornes[3], "gray_concrete_powder");
        int pas = 12;
        int x0 = Math.floorDiv(bornes[0], pas) * pas;
        int z0 = Math.floorDiv(bornes[1], pas) * pas;
        for (int x = x0; x + pas <= bornes[2] + pas; x += pas) {
            for (int z = z0; z + pas <= bornes[3] + pas; z += pas) {
                int ax = x + 2;
                int az = z + 2;
                int bx = x + pas - 2;
                int bz = z + pas - 2;
                if (ax < bornes[0] || az < bornes[1] || bx > bornes[2] || bz > bornes[3]) {
                    continue;
                }
                // trottoir
                p.boite(ax - 1, SOL, az - 1, bx + 1, SOL, bz + 1, "smooth_stone");
                double h = b.hasard(x, z);
                int toit = SOL + 10 + (int) (h * 22);
                double plafond = Paysage.plafond(pc, ax, az, bx, bz, 6);
                toit = (int) Math.min(toit, Math.floor(plafond) - 7);
                if (toit < SOL + 5) {
                    continue; // une petite place
                }
                immeuble(m, b, ax, az, bx, bz, toit, MURS[(int) (b.hasard(x + 7, z + 3) * MURS.length)],
                        TOITS[(int) (b.hasard(x + 1, z + 9) * TOITS.length)],
                        plafond - toit > 14 && b.hasard(x - 5, z + 11) < 0.3);
            }
        }
        // lampadaires dans les rues
        for (int x = x0; x <= bornes[2]; x += pas) {
            for (int z = z0; z <= bornes[3]; z += pas) {
                if (x > bornes[0] + 1 && z > bornes[1] + 1 && x < bornes[2] - 1 && z < bornes[3] - 1) {
                    p.colonne(x, z, SOL + 1, SOL + 4, "dark_oak_fence");
                    m.poser(x, SOL + 5, z, "lantern");
                    m.poser(x, SOL + 4, z, "dark_oak_fence");
                }
            }
        }
    }

    private static void immeuble(Maquette m, Bruit b, int ax, int az, int bx, int bz, int toit, String mur,
                                 String dessus, boolean chateauDEau) {
        Pinceau p = new Pinceau(m);
        p.boite(ax, SOL + 1, az, bx, toit, bz, mur);
        // fenêtres : une sur deux, éclairées ou non
        for (int y = SOL + 2; y < toit - 1; y += 3) {
            for (int x = ax + 1; x < bx; x += 2) {
                fenetre(m, b, x, y, az, x, y, bz);
            }
            for (int z = az + 1; z < bz; z += 2) {
                fenetre(m, b, ax, y, z, bx, y, z);
            }
        }
        // le toit plat, son rebord
        p.boite(ax, toit, az, bx, toit, bz, dessus);
        p.cadre(ax, az, bx, bz, toit + 1, "stone_brick_wall");
        // une porte
        m.poser((ax + bx) / 2, SOL + 1, az, "dark_oak_door[half=lower,facing=north]");
        m.poser((ax + bx) / 2, SOL + 2, az, "dark_oak_door[half=upper,facing=north]");
        if (chateauDEau) {
            int cx = (ax + bx) / 2;
            int cz = (az + bz) / 2;
            for (int y = toit + 1; y <= toit + 3; y++) {
                m.poser(cx - 1, y, cz - 1, "spruce_fence");
                m.poser(cx + 1, y, cz + 1, "spruce_fence");
                m.poser(cx - 1, y, cz + 1, "spruce_fence");
                m.poser(cx + 1, y, cz - 1, "spruce_fence");
            }
            p.cylindre(cx, cz, toit + 4, toit + 7, 2.2, "spruce_planks");
            p.disque(cx, cz, toit + 8, 1.5, "dark_oak_slab[type=bottom]");
        } else if (b.hasard(ax, bz) < 0.5) {
            // une antenne au milieu
            p.colonne((ax + bx) / 2, (az + bz) / 2, toit + 1, toit + 5, "iron_bars");
            m.poser((ax + bx) / 2, toit + 6, (az + bz) / 2, "redstone_lamp[lit=true]");
        }
    }

    private static void fenetre(Maquette m, Bruit b, int x1, int y, int z1, int x2, int y2, int z2) {
        String verre = b.hasard(x1 * 3 + z1, y) < 0.35 ? "yellow_stained_glass" : "light_blue_stained_glass_pane";
        if (verre.equals("yellow_stained_glass")) {
            m.poser(x1, y, z1, "glowstone");
            m.poser(x2, y2, z2, "glowstone");
            m.poser(x1, y + 1, z1, verre);
            m.poser(x2, y2 + 1, z2, verre);
        } else {
            m.poser(x1, y, z1, "glass");
            m.poser(x2, y2, z2, "glass");
            m.poser(x1, y + 1, z1, "glass");
            m.poser(x2, y2 + 1, z2, "glass");
        }
    }
}
