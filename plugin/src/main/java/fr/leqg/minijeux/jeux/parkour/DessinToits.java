package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.parkour.Plateforme.Forme;
import fr.leqg.minijeux.jeux.parkour.Traceur.Sens;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Police;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * Les Toits du QG (logique pure) : une course au coucher du soleil sur les toits de la ville du QG, de cheminée en
 * cheminée, par les antennes, les toits en pente et les échelles, jusqu'au sommet de la grande tour. En bas : rues,
 * immeubles de briques, de pierre et de crépi, fenêtres éclairées, châteaux d'eau, lampadaires.
 */
final class DessinToits {

    /** Section par section : toits plats, cheminées, échafaudage, toits en pente, antennes, la grue, la tour. */
    static final Atelier.Style STYLE = new Atelier.Style(
            "polished_andesite", "chiseled_stone_bricks", "sea_lantern", "waxed_cut_copper", "gold_block",
            List.of("smooth_stone", "bricks", "spruce_planks", "dark_oak_planks", "polished_deepslate",
                    "yellow_terracotta", "polished_andesite"),
            List.of("stone_bricks", "bricks", "stripped_spruce_log", "bricks", "deepslate_bricks", "yellow_concrete",
                    "stone_bricks"),
            List.of("smooth_stone_slab", "brick_slab", "spruce_slab", "dark_oak_slab", "deepslate_tile_slab",
                    "smooth_stone_slab", "polished_andesite_slab"),
            List.of("iron_bars", "spruce_fence", "spruce_fence", "dark_oak_fence", "iron_bars", "iron_bars",
                    "dark_oak_fence"),
            List.of("andesite_wall", "brick_wall", "granite_wall", "stone_brick_wall", "deepslate_brick_wall",
                    "andesite_wall", "stone_brick_wall"),
            "spruce_trapdoor", "stripped_dark_oak_log", "dark_oak_planks", "orange_candle", "gold_block",
            "iron_block");

    private DessinToits() {
    }

    /** Le tracé (toujours le même : les records d'une carte se comparent). */
    static Traceur tracer(Atelier at) {
        Traceur t = new Traceur(at, (m, p, n) -> { });
        t.depart(-60, -2, -56, 2, 76);
        // 1. les toits plats : de grands toits, des ruelles à sauter, une gouttière
        t.saut(Sens.EST, 2, 0, -1, 7, 5, Forme.BLOC);
        t.saut(Sens.EST, 2, 1, 1, 5, 4, Forme.BLOC);
        t.saut(Sens.EST, 1, 0, 1, 3, 1, Forme.DALLE);
        t.saut(Sens.EST, 1, -1, 0, 3, 1, Forme.DALLE);
        t.saut(Sens.EST, 2, -1, -1, 5, 5, Forme.BLOC);
        t.saut(Sens.EST, 2, 1, 2, 1, 1, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, 1, 1, Forme.BLOC);
        t.saut(Sens.EST, 1, -1, -2, 5, 4, Forme.BLOC);
        t.point(Sens.EST, 2, 0, 1, 3, 3);
        // 2. les cheminées, puis le plongeon sur un toit plus bas
        t.saut(Sens.NORD, 2, 0, 1);
        t.saut(Sens.NORD, 2, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, -1, 4, 4, Forme.BLOC);
        t.saut(Sens.NORD, 3, -3, 0, 5, 5, Forme.BLOC);
        t.saut(Sens.NORD, 3, 0, 2);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 1, -1, 0);
        t.point(Sens.NORD, 3, 0, -1, 3, 3);
        // 3. l'échafaudage : planches, la poutre basse, l'échelle
        t.saut(Sens.EST, 2, 0, 0, 3, 4, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, 3, 4, Forme.BLOC);
        t.plafond("spruce_slab");
        t.saut(Sens.EST, 1, 1, 1, 1, 1, Forme.BLOC);
        t.echelle(Sens.EST, 4, 1);
        t.saut(Sens.EST, 2, 0, 0);
        t.saut(Sens.EST, 2, 0, 0, Forme.MURET);
        t.saut(Sens.EST, 2, 0, 0, Forme.MURET);
        t.saut(Sens.EST, 2, 0, 0);
        t.point(Sens.EST, 2, 0, -1, 3, 3);
        // 4. les toits en pente : trappes, faîtages, gouttières
        t.saut(Sens.NORD, 2, 0, 1, Forme.TRAPPE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.NORD, 2, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.NORD, 3, -1, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 5. les antennes
        t.saut(Sens.EST, 2, 0, 1, Forme.BARRIERE);
        t.saut(Sens.EST, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.EST, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.EST, 1, -1, 0);
        t.saut(Sens.EST, 2, 1, 0);
        t.saut(Sens.EST, 3, -1, 0);
        t.saut(Sens.EST, 2, 0, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.EST, 3, 0, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.EST, 2, 1, 0);
        t.point(Sens.EST, 2, 0, -1, 3, 3);
        // 6. la grue : le grand saut de quatre, la poutre basse
        t.saut(Sens.NORD, 2, 0, 1, 1, 4, Forme.BLOC);
        t.saut(Sens.NORD, 4, -1, 0, 1, 4, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 0, 1, 3, Forme.BLOC);
        t.plafond("dark_oak_slab");
        t.saut(Sens.NORD, 3, 0, 0);
        t.saut(Sens.NORD, 2, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 0, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 0);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 7. la grande tour : l'échelle de côté, le dernier grand saut, l'arrivée
        t.saut(Sens.EST, 2, 0, 1);
        t.saut(Sens.EST, 1, 0, 0);
        t.echelleDeCote(Sens.EST, 5);
        t.saut(Sens.EST, 2, 0, 0);
        t.saut(Sens.EST, 3, -1, 0);
        t.saut(Sens.EST, 2, 1, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.EST, 4, -1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 1, Forme.BARRIERE);
        t.saut(Sens.EST, 2, 0, 0);
        t.point(Sens.EST, 2, 1, -2, 5, 5);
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
        at.habiller(brouillon, STYLE, 48, t.suspendus());
        facades(m, at, b, brouillon);
        double cx = (bornes[0] + bornes[2]) / 2.0;
        double cz = (bornes[1] + bornes[3]) / 2.0;
        int decor = Math.max(bornes[2] - bornes[0], bornes[3] - bornes[1]) / 2 + 8;
        return parcours(m, t, cx, cz, decor);
    }

    private static Parcours parcours(Maquette m, Traceur t, double cx, double cz, int decor) {
        Plateforme d = t.appuis().getFirst();
        Plateforme a = t.appuis().getLast();
        PlanArene.Point spect = new PlanArene.Point(a.milieuX() + 6, a.dessus() + 14, a.milieuZ() + 10, 150, 35);
        return new Parcours(CarteParkour.TOITS, m, t.appuis(), t.points(), t.retours(),
                Atelier.apparitions(d, -90), spect, 12_300, cx, cz, decor, t.plafonds());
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
        // le sol : une île aux bords de falaise (pas un carré coupé net), des rues de pierre
        Ile.Forme forme = Ile.carree(b, bornes[0], bornes[1], bornes[2], bornes[3], 7, 4);
        Ile.dessiner(m, b, forme, bornes[0] - 12, bornes[1] - 12, bornes[2] + 12, bornes[3] + 12, SOL, 30, 0.9, true);
        for (int x = bornes[0] - 12; x <= bornes[2] + 12; x++) {
            for (int z = bornes[1] - 12; z <= bornes[3] + 12; z++) {
                double d = forme.dedans(x, z);
                if (d >= 3) {
                    m.poser(x, SOL, z, Math.floorMod(x, 12) < 2 || Math.floorMod(z, 12) < 2 ? "gray_concrete_powder"
                            : "smooth_stone");
                } else if (d >= 1 && b.hasard(x, 5, z) < 0.3) {
                    m.poser(x, SOL + 1, z, "short_grass");
                }
            }
        }
        int pas = 12;
        int x0 = Math.floorDiv(bornes[0], pas) * pas;
        int z0 = Math.floorDiv(bornes[1], pas) * pas;
        for (int x = x0; x <= bornes[2]; x += pas) {
            for (int z = z0; z <= bornes[3]; z += pas) {
                int ax = x + 2;
                int az = z + 2;
                int bx = x + pas - 1;
                int bz = z + pas - 1;
                if (forme.dedans(ax, az) < 4 || forme.dedans(bx, bz) < 4 || forme.dedans(ax, bz) < 4
                        || forme.dedans(bx, az) < 4) {
                    continue;
                }
                double h = b.hasard(x, z);
                int toit = SOL + 8 + (int) (h * 26);
                toit = (int) Math.min(toit, Math.floor(Paysage.seuilPres(pc, ax, az, bx, bz, 6)) - 3);
                if (toit < SOL + 5) {
                    continue; // une petite place
                }
                immeuble(m, b, ax, az, bx, bz, toit, MURS[(int) (b.hasard(x + 7, z + 3) * MURS.length)],
                        TOITS[(int) (b.hasard(x + 1, z + 9) * TOITS.length)], b.hasard(x - 5, z + 11) < 0.25);
            }
        }
        // sous chaque petit appui (cheminée, antenne, gouttière…) : l'immeuble qui le porte, son toit juste sous le
        // parcours ; la cheminée ne pend pas dans le vide
        List<Plateforme> ap = pc.appuis();
        for (int i = 1; i < ap.size() - 1; i++) {
            Plateforme a = ap.get(i);
            if (Paysage.grand(a) || a.forme() == Forme.TRAPPE) {
                continue;
            }
            int ax = a.x1() - 2;
            int az = a.z1() - 2;
            int bx = a.x2() + 2;
            int bz = a.z2() + 2;
            int toit = (int) Math.floor(Paysage.seuilPres(pc, ax, az, bx, bz, 6)) - 3;
            if (toit < SOL + 5 || occupe(m, ax, az, bx, bz, toit)) {
                continue;
            }
            immeuble(m, b, ax, az, bx, bz, toit, MURS[(int) (b.hasard(i, 3) * MURS.length)],
                    TOITS[(int) (b.hasard(i, 9) * TOITS.length)], false);
        }
        // lampadaires dans les rues
        for (int x = x0; x <= bornes[2]; x += pas) {
            for (int z = z0; z <= bornes[3]; z += pas) {
                if (forme.dedans(x, z) > 4 && m.vide(x, SOL + 1, z)) {
                    p.colonne(x, z, SOL + 1, SOL + 4, "dark_oak_fence");
                    m.poser(x, SOL + 5, z, "lantern");
                }
            }
        }
        // la grue, près de la section 6 : un mât jaune et une flèche loin au-dessus des poutres
        int s6 = pc.points().get(5);
        Plateforme g = ap.get(s6);
        int gx = g.x1() - 9;
        int gz = g.z1() - 6;
        int haut = (int) Math.ceil(g.dessus()) + 9;
        int sol = sol(m, gx, gz);
        for (int y = sol; y <= haut; y++) {
            for (int[] c : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}}) {
                m.poser(gx + c[0], y, gz + c[1], Math.floorMod(y, 4) == 0 ? "yellow_concrete" : "yellow_stained_glass");
            }
        }
        for (int x = gx - 6; x <= gx + 18; x++) {
            m.poser(x, haut + 1, gz, "yellow_concrete");
            if (Math.floorMod(x, 2) == 0) {
                m.poser(x, haut + 1, gz + 1, "yellow_concrete");
            }
        }
        p.boite(gx - 6, haut - 1, gz, gx - 4, haut, gz + 1, "gray_concrete");
        p.colonne(gx + 2, gz, haut + 2, haut + 3, "yellow_concrete");
        m.poser(gx + 2, haut + 4, gz, "redstone_lamp[lit=true]");
        for (int y = haut; y > haut - 5; y--) {
            m.poser(gx + 16, y, gz, Etats.chaine("iron_chain", 'y'));
        }
        m.poser(gx + 16, haut - 5, gz, "hay_block");
        // une enseigne du QG sur le toit d'un immeuble au bout de la section 5
        Plateforme e = ap.get(pc.points().get(4));
        enseigne(m, e.x1() - 2, (int) Math.floor(e.dessus()) + 7, e.z1() - 10);
    }

    /** Une enseigne lumineuse « QG » posée sur deux poteaux, face au sud. */
    private static void enseigne(Maquette m, int x, int y, int z) {
        Pinceau p = new Pinceau(m);
        p.colonne(x - 1, z, y - 6, y + 8, "iron_bars");
        p.colonne(x + 15, z, y - 6, y + 8, "iron_bars");
        p.boite(x - 1, y - 1, z, x + 15, y + 9, z, "black_concrete");
        Police.pourChaqueBloc("QG", (c, l, k) -> m.poser(x + 13 - c, y + 8 - l, z - 1,
                k == 0 ? "ochre_froglight" : "pearlescent_froglight"));
    }

    /** Un immeuble occupe-t-il déjà ce coin (au-dessus de la rue) ? */
    private static boolean occupe(Maquette m, int ax, int az, int bx, int bz, int toit) {
        for (int x = ax; x <= bx; x++) {
            for (int z = az; z <= bz; z++) {
                if (!m.vide(x, SOL + 3, z) && !m.est(x, SOL + 3, z, "minecraft:dark_oak_fence")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int sol(Maquette m, int x, int z) {
        for (int y = 200; y > SOL - 30; y--) {
            if (!m.vide(x, y, z)) {
                return y + 1;
            }
        }
        return SOL + 1;
    }

    /**
     * Les vrais toits : sous chaque grand appui, la pierre du pilier devient un immeuble jusqu'à la rue (fenêtres
     * éclairées ou non, une porte en bas). Seuls les blocs du parcours sous l'appui changent.
     */
    private static void facades(Maquette m, Atelier at, Bruit b, Parcours pc) {
        List<Plateforme> ap = pc.appuis();
        for (int i = 0; i < ap.size(); i++) {
            Plateforme a = ap.get(i);
            if (!Paysage.grand(a)) {
                continue;
            }
            String mur = MURS[(int) (b.hasard(i, 41) * MURS.length)];
            for (int x = a.x1(); x <= a.x2(); x++) {
                for (int z = a.z1(); z <= a.z2(); z++) {
                    boolean bord = x == a.x1() || x == a.x2() || z == a.z1() || z == a.z2();
                    for (int y = a.y() - 1; y > SOL; y--) {
                        if (!at.duParcours(x, y, z) || m.est(x, y, z, "minecraft:iron_block")
                                || m.est(x, y, z, "minecraft:beacon")) {
                            break;
                        }
                        int k = a.y() - y;
                        boolean coin = (x == a.x1() || x == a.x2()) && (z == a.z1() || z == a.z2());
                        String bloc = mur;
                        if (k == 1) {
                            bloc = "polished_andesite"; // la corniche
                        } else if (bord && !coin && Math.floorMod(k, 3) != 1 && Math.floorMod(x + z, 2) == 0) {
                            bloc = b.hasard(x * 3 + z, y) < 0.35 ? "yellow_stained_glass" : "light_blue_stained_glass";
                        } else if (bord && !coin && Math.floorMod(k, 3) == 1 && Math.floorMod(x + z, 2) == 0
                                && b.hasard(x, y * 7 + z) < 0.35) {
                            bloc = "glowstone";
                        }
                        at.poser(x, y, z, bloc);
                    }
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
