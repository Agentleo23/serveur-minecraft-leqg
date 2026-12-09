package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.parkour.Plateforme.Forme;
import fr.leqg.minijeux.jeux.parkour.Traceur.Sens;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * La Jungle (logique pure) : une course en plein midi au-dessus d'une jungle, de tronc en tronc, sur des champignons
 * géants, des branches, des pieux de ruines moussues, en grimpant aux lianes ; en bas, une rivière, des fougères, de
 * grands arbres, des ruines du QG envahies par la mousse.
 */
final class DessinJungle {

    /** Section par section : champignons, troncs couchés, lianes, canopée, ruines, la branche basse, le temple. */
    static final Atelier.Style STYLE = new Atelier.Style(
            "mossy_stone_bricks", "chiseled_stone_bricks", "shroomlight", "waxed_oxidized_cut_copper", "gold_block",
            List.of("red_mushroom_block", "jungle_log[axis=x]", "jungle_log", "moss_block", "mossy_stone_bricks",
                    "jungle_log[axis=x]", "mossy_stone_bricks"),
            List.of("mushroom_stem", "jungle_log", "jungle_log", "jungle_log", "mossy_stone_bricks", "jungle_log",
                    "mossy_cobblestone"),
            List.of("jungle_slab", "jungle_slab", "jungle_slab", "jungle_slab", "mossy_stone_brick_slab",
                    "jungle_slab", "mossy_cobblestone_slab"),
            List.of("bamboo_fence", "jungle_fence", "bamboo_fence", "jungle_fence", "jungle_fence", "bamboo_fence",
                    "jungle_fence"),
            List.of("mossy_cobblestone_wall", "mossy_stone_brick_wall", "mossy_cobblestone_wall",
                    "mossy_stone_brick_wall", "mossy_stone_brick_wall", "cobblestone_wall", "mossy_stone_brick_wall"),
            "jungle_trapdoor", "stripped_jungle_log", "jungle_planks", "lime_candle", "gold_block",
            "mossy_stone_bricks");

    private static final int SOL = 50;

    private DessinJungle() {
    }

    static Traceur tracer(Atelier at) {
        Traceur t = new Traceur(at, (m, p, n) -> { });
        t.lianes();
        t.depart(-2, 40, 2, 44, 62);
        // 1. les champignons géants
        t.saut(Sens.NORD, 2, 0, 1, 3, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, 1, 0, 3, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 0, 3, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, -1, 1, 1, 1, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 1, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, -1, 0);
        t.point(Sens.NORD, 1, 1, -1, 3, 3);
        // 2. les troncs couchés au-dessus de la rivière
        t.saut(Sens.OUEST, 2, 0, 1, 1, 4, Forme.BLOC);
        t.saut(Sens.OUEST, 3, 0, 0, 1, 4, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 1, 0, 1, 4, Forme.BLOC);
        t.saut(Sens.OUEST, 3, -1, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 0, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 1, 0);
        t.saut(Sens.OUEST, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.OUEST, 2, 0, 0);
        t.point(Sens.OUEST, 2, 0, -1, 3, 3);
        // 3. les lianes et les bambous
        t.saut(Sens.NORD, 2, 0, 1);
        t.saut(Sens.NORD, 1, 0, 0);
        t.echelle(Sens.NORD, 5, 1);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 1, -1, 0);
        t.saut(Sens.NORD, 2, 1, 0);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 4. la canopée : des branches, des nids pendus aux lianes
        t.saut(Sens.EST, 2, 0, 1);
        t.saut(Sens.EST, 2, 1, 0);
        t.saut(Sens.EST, 2, 0, 0, 2, 2, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.EST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.EST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.EST, 2, 1, 0);
        t.saut(Sens.EST, 3, -1, 0);
        t.point(Sens.EST, 2, 1, -1, 3, 3);
        // 5. les ruines moussues
        t.saut(Sens.NORD, 2, 0, 1, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 0, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 3, -1, 0);
        t.point(Sens.NORD, 2, 1, -1, 3, 3);
        // 6. la branche basse et le grand saut
        t.saut(Sens.EST, 2, 0, 1, 1, 3, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, 1, 3, Forme.BLOC);
        t.plafond("jungle_slab");
        t.saut(Sens.EST, 4, -1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.EST, 2, 1, 1);
        t.saut(Sens.EST, 2, 0, 0);
        t.saut(Sens.EST, 2, 1, 0);
        t.saut(Sens.EST, 3, -1, 0);
        t.saut(Sens.EST, 2, 0, 0, Forme.BARRIERE);
        t.point(Sens.EST, 2, 0, -1, 3, 3);
        // 7. le temple : la liane de côté, le dernier grand saut, le sommet
        t.saut(Sens.NORD, 2, 0, 1);
        t.saut(Sens.NORD, 1, 0, 0);
        t.echelleDeCote(Sens.NORD, 6);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 1, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.NORD, 4, -1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 1, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 1, 0);
        t.point(Sens.NORD, 2, 1, -2, 5, 5);
        return t;
    }

    static Parcours dessiner(long graine) {
        Maquette m = new Maquette();
        Atelier at = new Atelier(m);
        Traceur t = tracer(at);
        Bruit b = new Bruit(graine);
        Parcours brouillon = parcours(m, t, 0, 0, 0);
        int[] bornes = Paysage.bornes(brouillon, 26);
        jungle(m, b, brouillon, bornes);
        at.habiller(brouillon, STYLE, 48, t.suspendus());
        champignons(m, at, brouillon);
        lianes(m, at, b, brouillon);
        double cx = (bornes[0] + bornes[2]) / 2.0;
        double cz = (bornes[1] + bornes[3]) / 2.0;
        int decor = Math.max(bornes[2] - bornes[0], bornes[3] - bornes[1]) / 2 + 8;
        return parcours(m, t, cx, cz, decor);
    }

    private static Parcours parcours(Maquette m, Traceur t, double cx, double cz, int decor) {
        Plateforme d = t.appuis().getFirst();
        Plateforme a = t.appuis().getLast();
        PlanArene.Point spect = new PlanArene.Point(a.milieuX() + 8, a.dessus() + 14, a.milieuZ() - 6, 60, 35);
        return new Parcours(CarteParkour.JUNGLE, m, t.appuis(), t.points(), t.retours(),
                Atelier.apparitions(d, 180), spect, 6_000, cx, cz, decor, t.plafonds());
    }

    /** Les chapeaux des champignons de la section 1 : un pied au milieu, le dessous du chapeau en anneau. */
    private static void champignons(Maquette m, Atelier at, Parcours pc) {
        for (Plateforme p : pc.section(0)) {
            if (p.point() || p.largeur() < 3 || p.profondeur() < 3) {
                continue;
            }
            int cx = (p.x1() + p.x2()) / 2;
            int cz = (p.z1() + p.z2()) / 2;
            for (int x = p.x1(); x <= p.x2(); x++) {
                for (int z = p.z1(); z <= p.z2(); z++) {
                    if (x == cx && z == cz) {
                        continue;
                    }
                    for (int y = p.y() - 1; y > p.y() - 60; y--) {
                        if (!m.est(x, y, z, "minecraft:mushroom_stem")) {
                            break;
                        }
                        m.effacer(x, y, z);
                    }
                }
            }
        }
    }

    /** Des lianes qui pendent le long des troncs et des piliers (sous les appuis : elles ne gênent aucun saut). */
    private static void lianes(Maquette m, Atelier at, Bruit b, Parcours pc) {
        for (Plateforme p : pc.appuis()) {
            if (p.point() || p.forme() == Forme.TRAPPE) {
                continue;
            }
            int[][] faces = {{p.x1() - 1, p.z1(), 'e'}, {p.x2() + 1, p.z2(), 'w'}, {p.x1(), p.z1() - 1, 's'},
                    {p.x2(), p.z2() + 1, 'n'}};
            for (int[] f : faces) {
                if (b.hasard(f[0], p.y(), f[1]) > 0.5) {
                    continue;
                }
                String cote = switch (f[2]) {
                    case 'e' -> "east";
                    case 'w' -> "west";
                    case 's' -> "south";
                    default -> "north";
                };
                int n = 3 + (int) (b.hasard(f[1], p.y(), f[0]) * 7);
                for (int y = p.y() - 1; y >= p.y() - n; y--) {
                    if (!m.vide(f[0], y, f[1])) {
                        break;
                    }
                    int ax = f[0] + (f[2] == 'e' ? 1 : f[2] == 'w' ? -1 : 0);
                    int az = f[1] + (f[2] == 's' ? 1 : f[2] == 'n' ? -1 : 0);
                    if (m.vide(ax, y, az)) {
                        break;
                    }
                    at.poser(f[0], y, f[1], "vine[" + cote + "=true]");
                }
            }
        }
    }

    private static void jungle(Maquette m, Bruit b, Parcours pc, int[] bo) {
        Pinceau p = new Pinceau(m);
        int cxr = (bo[0] + bo[2]) / 2;
        // le sol : une île aux bords de falaise couverts de lianes
        Ile.Forme forme = Ile.carree(b, bo[0], bo[1], bo[2], bo[3], 8, 5);
        for (int x = bo[0] - 12; x <= bo[2] + 12; x++) {
            for (int z = bo[1] - 12; z <= bo[3] + 12; z++) {
                double d = forme.dedans(x, z);
                if (d < 0) {
                    continue;
                }
                // la rivière serpente du nord au sud
                double riv = Math.abs(x - cxr - 14 * Math.sin(z / 17.0) - 6 * b.lisse(x, z, 30));
                int h = SOL + (int) Math.round(3 * b.fractal(x, z, 24, 3));
                if (riv < 4 && d > 2) {
                    int fond = SOL - 3;
                    p.colonne(x, z, SOL - 8, fond, "dirt");
                    m.poser(x, fond, z, riv < 2.5 ? "gravel" : "sand");
                    for (int y = fond + 1; y <= SOL - 1; y++) {
                        m.poser(x, y, z, "water");
                    }
                    if (riv > 3 && b.hasard(x, z) < 0.15) {
                        m.poser(x, SOL, z, "lily_pad");
                    }
                    continue;
                }
                double r = b.hasard(x * 7, z * 3);
                m.poser(x, h, z, r < 0.15 ? "moss_block" : r < 0.2 ? "podzol" : "grass_block");
                p.colonne(x, z, SOL - 8, h - 1, "dirt");
                double f = b.hasard(x, z);
                if (f < 0.22) {
                    m.poser(x, h + 1, z, "fern");
                } else if (f < 0.3) {
                    Decor.fleurHaute(m, x, h + 1, z, "large_fern");
                } else if (f < 0.33) {
                    m.poser(x, h + 1, z, b.hasard(z, x) < 0.5 ? "blue_orchid" : "short_grass");
                } else if (f < 0.46) {
                    m.poser(x, h + 1, z, "short_grass");
                } else if (f < 0.5) {
                    // des buissons : le sous-bois
                    p.boule(x, h + 1, z, 1.6, 1.2, 1.6, Etats.feuilles("jungle_leaves"), true);
                }
            }
        }
        Ile.dessiner(m, b, forme, bo[0] - 12, bo[1] - 12, bo[2] + 12, bo[3] + 12, SOL - 8, 26, 0.9, true);
        // les grands arbres : partout, la cime sous le parcours quand il passe au-dessus (on court dans la canopée)
        for (int i = 0; i < 260; i++) {
            int x = bo[0] + 3 + (int) (b.hasard(i, 11) * (bo[2] - bo[0] - 6));
            int z = bo[1] + 3 + (int) (b.hasard(i, 23) * (bo[3] - bo[1] - 6));
            if (forme.dedans(x, z) < 4 || m.est(x, SOL - 1, z, "minecraft:water")
                    || Paysage.distance(pc, x, z) < 2.5) {
                continue;
            }
            int y = sol(m, x, z);
            int h = 14 + (int) (b.hasard(i, 5) * 18);
            double plafond = Paysage.seuilPres(pc, x - 5, z - 5, x + 5, z + 5, 1);
            h = (int) Math.min(h, Math.floor(plafond) - 4 - y);
            if (h < 6) {
                continue;
            }
            arbre(m, b, x, y, z, h);
        }
        // la cascade : une falaise moussue à l'ouest, l'eau qui tombe dans la rivière
        int fx = bo[0] + 6;
        int fz = (bo[1] + bo[3]) / 2;
        if (Paysage.distance(pc, fx, fz) > 12) {
            for (int z = fz - 8; z <= fz + 8; z++) {
                int haut = SOL + 26 - Math.abs(z - fz);
                for (int x = fx - 6; x <= fx; x++) {
                    p.colonne(x, z, SOL - 2, haut - (fx - x) / 3, b.hasard(x, z) < 0.4 ? "mossy_cobblestone"
                            : b.hasard(z, x) < 0.5 ? "moss_block" : "stone");
                }
            }
            for (int z = fz - 1; z <= fz + 1; z++) {
                for (int y = SOL; y <= SOL + 25; y++) {
                    m.poser(fx + 1, y, z, "water");
                }
                for (int x = fx + 2; x <= fx + 5; x++) {
                    m.poser(x, SOL - 1, z, "water");
                    m.poser(x, SOL, z, "water");
                }
            }
        }
        // des ruines moussues et des piliers couverts de mousse
        for (int i = 0; i < 22; i++) {
            int x = bo[0] + 6 + (int) (b.hasard(i, 71) * (bo[2] - bo[0] - 12));
            int z = bo[1] + 6 + (int) (b.hasard(i, 73) * (bo[3] - bo[1] - 12));
            if (Paysage.distance(pc, x, z) < 7 || forme.dedans(x, z) < 5) {
                continue;
            }
            int y = sol(m, x, z);
            int hh = 3 + (int) (b.hasard(i, 9) * 9);
            hh = (int) Math.min(hh, Math.floor(Paysage.seuilPres(pc, x - 3, z - 3, x + 3, z + 3, 3)) - 2 - y);
            if (hh < 2) {
                continue;
            }
            for (int k = 0; k < 4; k++) {
                int dx = k % 2 == 0 ? 0 : 4;
                int dz = k < 2 ? 0 : 4;
                for (int yy = y; yy <= y + hh - k; yy++) {
                    m.poser(x + dx, yy, z + dz, b.hasard(i, k, yy) < 0.5 ? "mossy_stone_bricks"
                            : b.hasard(k, yy, i) < 0.5 ? "cracked_stone_bricks" : "chiseled_stone_bricks");
                }
                Ile.liane(m, x + dx + 1, y + hh - k, z + dz, 2 + k);
            }
            if (b.hasard(i, 2) < 0.5) {
                p.boite(x, y + hh - 3, z, x + 4, y + hh - 3, z, "mossy_stone_brick_slab[type=top]");
            }
            m.poser(x + 2, y, z + 2, Etats.lanterne("lantern", false));
        }
    }

    static int sol(Maquette m, int x, int z) {
        for (int y = SOL + 8; y > SOL - 9; y--) {
            if (!m.vide(x, y, z) && !Maquette.id(m.etat(x, y, z)).contains("grass")
                    && !Maquette.id(m.etat(x, y, z)).contains("fern") && !m.est(x, y, z, "minecraft:blue_orchid")) {
                return y + 1;
            }
        }
        return SOL + 1;
    }

    private static void arbre(Maquette m, Bruit b, int x, int y, int z, int h) {
        Pinceau p = new Pinceau(m);
        boolean gros = h > 18;
        for (int yy = y; yy < y + h; yy++) {
            m.poser(x, yy, z, "jungle_log");
            if (gros) {
                m.poser(x + 1, yy, z, "jungle_log");
                m.poser(x, yy, z + 1, "jungle_log");
                m.poser(x + 1, yy, z + 1, "jungle_log");
            }
        }
        p.boule(x, y + h, z, 4.5, 2.5, 4.5, Etats.feuilles("jungle_leaves"), true);
        p.boule(x, y + h - 4, z, 3.2, 1.6, 3.2, Etats.feuilles("jungle_leaves"), true);
        // des cacaos, des lianes qui pendent
        m.poser(x, y + 3, z - 1, "cocoa[age=2,facing=south]");
        Ile.liane(m, x - 3, y + h - 1, z, 4 + (int) (b.hasard(x, z) * 6));
        Ile.liane(m, x + 3, y + h - 1, z + 1, 3 + (int) (b.hasard(z, x) * 6));
    }
}
