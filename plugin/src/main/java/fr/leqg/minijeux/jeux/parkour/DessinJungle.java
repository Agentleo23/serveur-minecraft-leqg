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

    static final Atelier.Style STYLE = new Atelier.Style(
            "mossy_stone_bricks", "chiseled_stone_bricks", "shroomlight", "lime", "gold_block",
            List.of("jungle_log", "mossy_cobblestone", "stripped_jungle_log", "mossy_stone_bricks", "jungle_log"),
            List.of("jungle_log", "mossy_cobblestone", "jungle_log", "mossy_stone_bricks", "jungle_log"),
            List.of("jungle_slab", "mossy_cobblestone_slab", "jungle_slab", "mossy_stone_brick_slab", "jungle_slab"),
            List.of("jungle_fence", "jungle_fence", "bamboo_fence", "jungle_fence", "bamboo_fence"),
            List.of("mossy_cobblestone_wall", "mossy_stone_brick_wall", "mossy_cobblestone_wall",
                    "mossy_stone_brick_wall", "cobblestone_wall"),
            "jungle_trapdoor", "stripped_jungle_log", "jungle_planks");

    private static final int SOL = 50;

    private DessinJungle() {
    }

    static Traceur tracer(Atelier at) {
        Traceur t = new Traceur(at, (m, p, n) -> { });
        t.lianes();
        t.depart(-2, 40, 2, 44, 62);
        // 1. les grosses souches : larges, tout près
        t.saut(Sens.NORD, 1, 0, 1, 3, 2, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 0, 3, 2, Forme.BLOC);
        t.saut(Sens.NORD, 1, 1, 1, 2, 2, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, -1, 3, 2, Forme.DALLE);
        t.saut(Sens.NORD, 1, 0, 0, 3, 2, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 1, 2, 3, Forme.BLOC);
        t.point(Sens.NORD, 1, 1, -1, 3, 3);
        // 2. les troncs : un bloc, des bonds en biais
        t.saut(Sens.OUEST, 2, 0, 1);
        t.saut(Sens.OUEST, 2, 0, -1);
        t.saut(Sens.OUEST, 2, 1, 1);
        t.saut(Sens.OUEST, 3, -1, 0);
        t.saut(Sens.OUEST, 2, 0, -1, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 1, 1);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 3. les lianes et les bambous
        t.saut(Sens.NORD, 1, 0, 1);
        t.echelle(Sens.NORD, 5, 1);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, 1, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.EST, 2, 0, 0);
        t.saut(Sens.EST, 2, 1, -1);
        t.point(Sens.EST, 2, 0, -1, 3, 3);
        // 4. les champignons et les branches suspendues
        t.saut(Sens.EST, 2, 0, 1, Forme.TRAPPE);
        t.saut(Sens.EST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.EST, 3, 0, 1, Forme.BLOC);
        t.saut(Sens.EST, 2, 1, 0, Forme.BLOC);
        t.saut(Sens.NORD, 3, 0, 0, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, -1, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 5. les ruines du temple : murets, lianes, le sommet
        t.saut(Sens.OUEST, 2, 0, 1, Forme.MURET);
        t.saut(Sens.OUEST, 2, 0, 0, Forme.MURET);
        t.saut(Sens.OUEST, 1, 0, 0, Forme.BLOC);
        t.echelle(Sens.OUEST, 6, 1);
        t.saut(Sens.OUEST, 3, 0, 1);
        t.saut(Sens.OUEST, 2, 1, -1);
        t.saut(Sens.NORD, 3, 0, 0);
        t.saut(Sens.NORD, 2, 0, 1, Forme.BARRIERE);
        t.point(Sens.NORD, 2, 0, -2, 5, 5);
        return t;
    }

    static Parcours dessiner(long graine) {
        Maquette m = new Maquette();
        Atelier at = new Atelier(m);
        Traceur t = tracer(at);
        Bruit b = new Bruit(graine);
        Parcours brouillon = parcours(m, t, 0, 0, 0);
        int[] bornes = Paysage.bornes(brouillon, 24);
        jungle(m, b, brouillon, bornes);
        at.habiller(brouillon, STYLE, 40);
        double cx = (bornes[0] + bornes[2]) / 2.0;
        double cz = (bornes[1] + bornes[3]) / 2.0;
        int decor = Math.max(bornes[2] - bornes[0], bornes[3] - bornes[1]) / 2 + 4;
        return parcours(m, t, cx, cz, decor);
    }

    private static Parcours parcours(Maquette m, Traceur t, double cx, double cz, int decor) {
        Plateforme d = t.appuis().getFirst();
        Plateforme a = t.appuis().getLast();
        PlanArene.Point spect = new PlanArene.Point(a.milieuX() + 8, a.dessus() + 14, a.milieuZ() - 6, 60, 35);
        return new Parcours(CarteParkour.JUNGLE, m, t.appuis(), t.points(), t.retours(),
                Atelier.apparitions(d, 180), spect, 6_000, cx, cz, decor);
    }

    private static void jungle(Maquette m, Bruit b, Parcours pc, int[] bo) {
        Pinceau p = new Pinceau(m);
        int cxr = (bo[0] + bo[2]) / 2;
        for (int x = bo[0]; x <= bo[2]; x++) {
            for (int z = bo[1]; z <= bo[3]; z++) {
                // la rivière serpente du nord au sud
                double riv = Math.abs(x - cxr - 14 * Math.sin(z / 17.0) - 6 * b.lisse(x, z, 30));
                int h = SOL + (int) Math.round(3 * b.fractal(x, z, 24, 3));
                if (riv < 4) {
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
                p.colonne(x, z, SOL - 8, h - 1, "dirt");
                double r = b.hasard(x * 7, z * 3);
                m.poser(x, h, z, r < 0.15 ? "moss_block" : r < 0.2 ? "podzol" : "grass_block");
                double f = b.hasard(x, z);
                if (f < 0.18) {
                    m.poser(x, h + 1, z, "fern");
                } else if (f < 0.24) {
                    Decor.fleurHaute(m, x, h + 1, z, "large_fern");
                } else if (f < 0.27) {
                    m.poser(x, h + 1, z, b.hasard(z, x) < 0.5 ? "blue_orchid" : "short_grass");
                } else if (f < 0.4) {
                    m.poser(x, h + 1, z, "short_grass");
                }
            }
        }
        // les grands arbres (loin du parcours : on les dégagerait)
        for (int i = 0; i < 70; i++) {
            int x = bo[0] + 3 + (int) (b.hasard(i, 11) * (bo[2] - bo[0] - 6));
            int z = bo[1] + 3 + (int) (b.hasard(i, 23) * (bo[3] - bo[1] - 6));
            if (Paysage.distance(pc, x, z) < 9 || m.est(x, SOL - 1, z, "minecraft:water")) {
                continue;
            }
            arbre(m, b, x, sol(m, x, z), z, 12 + (int) (b.hasard(i, 5) * 14));
        }
        // des ruines moussues
        for (int i = 0; i < 10; i++) {
            int x = bo[0] + 6 + (int) (b.hasard(i, 71) * (bo[2] - bo[0] - 12));
            int z = bo[1] + 6 + (int) (b.hasard(i, 73) * (bo[3] - bo[1] - 12));
            if (Paysage.distance(pc, x, z) < 7) {
                continue;
            }
            int y = sol(m, x, z);
            int hh = 2 + (int) (b.hasard(i, 9) * 5);
            for (int k = 0; k < 4; k++) {
                int dx = k % 2 == 0 ? 0 : 3;
                int dz = k < 2 ? 0 : 3;
                p.colonne(x + dx, z + dz, y, y + hh - k, b.hasard(i, k) < 0.5 ? "mossy_stone_bricks"
                        : "cracked_stone_bricks");
            }
            m.poser(x, y + hh + 1, z, Etats.lanterne("lantern", false));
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
