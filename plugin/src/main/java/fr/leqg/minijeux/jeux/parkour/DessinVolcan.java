package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.parkour.Plateforme.Forme;
import fr.leqg.minijeux.jeux.parkour.Traceur.Sens;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.List;

/**
 * Le Volcan (logique pure) : une course au crépuscule au-dessus d'un lac de lave, sur des orgues de basalte, des
 * pierres noires, des plateformes pendues à des chaînes, jusqu'au bord du cratère. Loin dessous : la lave, des coulées,
 * des îlots de basalte et de pierre noire, des feux de signal ; derrière, le cône du volcan qui fume.
 */
final class DessinVolcan {

    /** Section par section : orgues, pierres noires, dalles pendues, colonnes, murets, la poutre basse, le cratère. */
    static final Atelier.Style STYLE = new Atelier.Style(
            "polished_blackstone_bricks", "chiseled_polished_blackstone", "shroomlight", "waxed_copper_block",
            "gold_block",
            List.of("polished_basalt", "blackstone", "polished_blackstone", "basalt", "polished_blackstone_bricks",
                    "polished_basalt", "gilded_blackstone"),
            List.of("basalt", "blackstone", "basalt", "basalt", "polished_blackstone", "basalt", "blackstone"),
            List.of("blackstone_slab", "polished_blackstone_slab", "polished_blackstone_brick_slab",
                    "blackstone_slab", "polished_blackstone_slab", "blackstone_slab", "polished_blackstone_slab"),
            List.of("nether_brick_fence", "nether_brick_fence", "nether_brick_fence", "nether_brick_fence",
                    "nether_brick_fence", "nether_brick_fence", "nether_brick_fence"),
            List.of("blackstone_wall", "polished_blackstone_wall", "blackstone_wall", "polished_blackstone_brick_wall",
                    "blackstone_wall", "polished_blackstone_wall", "polished_blackstone_brick_wall"),
            "crimson_trapdoor", "polished_basalt", "polished_blackstone_bricks", "orange_candle", "gold_block",
            "gilded_blackstone");

    private static final int LAVE = 40;
    /** Le centre du cratère, et son bord. */
    private static final int CX = 2;
    private static final int CZ = -6;
    private static final double RAYON_CRATERE = 7;

    private DessinVolcan() {
    }

    /** Le tracé : une spirale carrée qui monte autour du cône, de plus en plus près, jusqu'au bord du cratère. */
    static Traceur tracer(Atelier at) {
        Traceur t = new Traceur(at, (m, p, n) -> { });
        t.depart(30, 16, 34, 20, 64);
        // 1. les orgues de basalte, au pied du cône (vers le nord)
        t.saut(Sens.NORD, 2, 0, 1, 3, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, 1, 0, 3, 2, Forme.BLOC);
        t.saut(Sens.NORD, 1, 1, 0, 3, 2, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 1);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 1, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 0, 0);
        t.point(Sens.NORD, 1, 1, -1, 3, 3);
        // 2. les pierres noires, le premier tournant (vers l'ouest)
        t.saut(Sens.NORD, 2, 0, 1);
        t.saut(Sens.NORD, 2, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0, Forme.DALLE);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 0, 1);
        t.saut(Sens.OUEST, 2, 1, 0);
        t.saut(Sens.OUEST, 3, -1, 0);
        t.saut(Sens.OUEST, 2, 1, 0);
        t.point(Sens.OUEST, 2, 0, -1, 3, 3);
        // 3. les dalles pendues aux chaînes au-dessus de la lave
        t.saut(Sens.OUEST, 2, 0, 1, Forme.DALLE);
        t.suspendre();
        t.saut(Sens.OUEST, 2, 1, 0, Forme.DALLE);
        t.suspendre();
        t.saut(Sens.OUEST, 2, 0, 0, Forme.DALLE);
        t.suspendre();
        t.saut(Sens.OUEST, 2, 1, 0, Forme.DALLE);
        t.suspendre();
        t.saut(Sens.OUEST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.OUEST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.OUEST, 2, 0, 0);
        t.saut(Sens.OUEST, 2, 1, 0);
        t.saut(Sens.OUEST, 2, 0, 0);
        t.point(Sens.OUEST, 2, 1, -1, 3, 3);
        // 4. les colonnes du flanc ouest (vers le sud)
        t.saut(Sens.OUEST, 2, 0, 1);
        t.saut(Sens.OUEST, 2, 1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.SUD, 2, 0, 1);
        t.saut(Sens.SUD, 2, 1, 0);
        t.saut(Sens.SUD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.SUD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.SUD, 1, 0, 0);
        t.saut(Sens.SUD, 2, 1, 0);
        t.saut(Sens.SUD, 3, -1, 0);
        t.saut(Sens.SUD, 2, 1, 0);
        t.point(Sens.SUD, 2, 1, -1, 3, 3);
        // 5. les murets du flanc sud (vers l'est)
        t.saut(Sens.SUD, 2, 0, 1);
        t.saut(Sens.SUD, 2, 1, 0);
        t.saut(Sens.SUD, 2, 0, 0, Forme.MURET);
        t.saut(Sens.SUD, 2, 0, 0, Forme.MURET);
        t.saut(Sens.SUD, 2, 0, 0);
        t.saut(Sens.SUD, 2, 1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 1);
        t.saut(Sens.EST, 2, 1, 0);
        t.saut(Sens.EST, 3, -1, 0);
        t.saut(Sens.EST, 2, 1, 0);
        t.point(Sens.EST, 2, 1, -1, 3, 3);
        // 6. la poutre basse et le saut de quatre
        t.saut(Sens.EST, 2, 0, 1, 1, 3, Forme.BLOC);
        t.saut(Sens.EST, 4, -1, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, 1, 3, Forme.BLOC);
        t.plafond("polished_blackstone_brick_slab");
        t.saut(Sens.EST, 2, 1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 1);
        t.saut(Sens.NORD, 2, 1, 0);
        t.saut(Sens.NORD, 3, -1, 0);
        t.saut(Sens.NORD, 2, 1, 0);
        t.point(Sens.NORD, 2, 1, -1, 3, 3);
        // 7. le bord du cratère : l'échelle de côté, le dernier grand saut, l'arrivée au-dessus de la lave
        t.saut(Sens.NORD, 2, 0, 1);
        t.saut(Sens.NORD, 1, 0, 0);
        t.echelleDeCote(Sens.NORD, 5);
        t.saut(Sens.NORD, 2, 0, 0);
        t.saut(Sens.NORD, 2, 1, 0, 1, 3, Forme.BLOC);
        t.saut(Sens.NORD, 4, -1, -1, 3, 3, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 0, 1, Forme.BARRIERE);
        t.saut(Sens.OUEST, 2, 0, 0);
        t.saut(Sens.OUEST, 2, 1, 0);
        t.point(Sens.OUEST, 2, 1, -2, 5, 5);
        return t;
    }

    static Parcours dessiner(long graine) {
        Maquette m = new Maquette();
        Atelier at = new Atelier(m);
        Traceur t = tracer(at);
        Bruit b = new Bruit(graine);
        Parcours brouillon = parcours(m, t, 0, 0, 0);
        int[] bornes = Paysage.bornes(brouillon, 26);
        lac(m, b, brouillon, bornes);
        at.habiller(brouillon, STYLE, 48, t.suspendus());
        eclairer(m, at, brouillon, t);
        double cx = (bornes[0] + bornes[2]) / 2.0;
        double cz = (bornes[1] + bornes[3]) / 2.0;
        int decor = Math.max(bornes[2] - bornes[0], bornes[3] - bornes[1]) / 2 + 8;
        return parcours(m, t, cx, cz, decor);
    }

    private static Parcours parcours(Maquette m, Traceur t, double cx, double cz, int decor) {
        Plateforme d = t.appuis().getFirst();
        Plateforme a = t.appuis().getLast();
        PlanArene.Point spect = new PlanArene.Point(a.milieuX() - 8, a.dessus() + 14, a.milieuZ() + 8, -135, 35);
        return new Parcours(CarteParkour.VOLCAN, m, t.appuis(), t.points(), t.retours(),
                Atelier.apparitions(d, 180), spect, 12_000, cx, cz, decor, t.plafonds());
    }

    /**
     * Chaque appui posé sur un pilier a une lumière juste dessous (dans le pilier) : son dessus est éclairé, on voit
     * où l'on saute même à la tombée de la nuit.
     */
    private static void eclairer(Maquette m, Atelier at, Parcours pc, Traceur t) {
        List<Plateforme> ap = pc.appuis();
        for (int i = 0; i < ap.size(); i++) {
            Plateforme p = ap.get(i);
            if (p.forme() == Forme.TRAPPE || t.suspendus().contains(i) || p.point()) {
                continue;
            }
            for (int x = p.x1(); x <= p.x2(); x++) {
                for (int z = p.z1(); z <= p.z2(); z++) {
                    if (at.duParcours(x, p.y() - 1, z) && !m.vide(x, p.y() - 1, z)
                            && !m.est(x, p.y() - 1, z, "minecraft:ladder")) {
                        at.poser(x, p.y() - 1, z, "ochre_froglight");
                    }
                }
            }
        }
    }

    /** La hauteur du cône à {@code r} blocs du centre du cratère. */
    static double cone(double r, int bord) {
        return r <= RAYON_CRATERE ? bord : bord - (r - RAYON_CRATERE) * 1.5;
    }

    private static void lac(Maquette m, Bruit b, Parcours pc, int[] bo) {
        Pinceau p = new Pinceau(m);
        int bord = (int) Math.floor(pc.arrivee().dessus()) - 6;
        for (int x = bo[0] - 10; x <= bo[2] + 10; x++) {
            for (int z = bo[1] - 10; z <= bo[3] + 10; z++) {
                double n = b.fractal(x, z, 18, 3);
                double dv = Math.hypot(x - CX, z - CZ);
                // le bord du monde : une couronne de roche noire qui s'effrite (pas un carré coupé)
                double dehors = Math.max(Math.max(bo[0] - x, x - bo[2]), Math.max(bo[1] - z, z - bo[3]));
                if (dehors > 6 + 5 * b.lisse(x, z, 9)) {
                    continue;
                }
                int fond = LAVE - 4;
                p.colonne(x, z, LAVE - 10 - (int) (b.hasard(x, z) * 6), fond, "blackstone");
                // le cône, aplani là où le parcours passe tout près (il reste sous lui)
                int cone = (int) Math.round(cone(dv, bord) + 2 * n);
                double sous = Paysage.seuilPres(pc, x, z, x, z, 6) - 2;
                int top = (int) Math.min(cone, Math.floor(sous));
                if (dehors > 0) {
                    top = Math.min(top, LAVE + 2);
                }
                if (top > LAVE) {
                    String roche = b.hasard(x, z) < 0.3 ? "basalt" : b.hasard(z, x) < 0.55 ? "blackstone" : "tuff";
                    p.colonne(x, z, fond + 1, top, roche);
                    if (dv > RAYON_CRATERE + 2 && b.hasard(x * 5, z) < 0.03 && top < bord - 2) {
                        m.poser(x, top, z, "crying_obsidian");
                    }
                    if (dv < RAYON_CRATERE - 1) {
                        // le cratère : un creux plein de lave
                        int lave = bord - 3;
                        for (int y = lave + 1; y <= top; y++) {
                            m.effacer(x, y, z);
                        }
                        m.poser(x, lave, z, "lava");
                        m.poser(x, lave - 1, z, "lava");
                    }
                    continue;
                }
                int ilot = (int) Math.round((n - 0.62) * 14);
                if (ilot > 0) {
                    for (int y = fond + 1; y <= LAVE + ilot; y++) {
                        m.poser(x, y, z, b.hasard(x, y, z) < 0.6 ? "basalt" : "blackstone");
                    }
                    if (b.hasard(x * 3, z) < 0.04) {
                        m.poser(x, LAVE + ilot + 1, z, "campfire[lit=true]");
                    }
                } else {
                    for (int y = fond + 1; y <= LAVE; y++) {
                        m.poser(x, y, z, "lava");
                    }
                }
            }
        }
        // les fumées du cratère : des feux sur des bottes de foin (la fumée monte haut)
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + 0.4;
            int x = CX + (int) Math.round(Math.cos(a) * 3);
            int z = CZ + (int) Math.round(Math.sin(a) * 3);
            int y = bord - 3;
            m.poser(x, y, z, "hay_block[axis=y]");
            m.poser(x, y + 1, z, "campfire[lit=true,signal_fire=true]");
        }
        // de grandes orgues de basalte loin du parcours
        for (int i = 0; i < 50; i++) {
            int x = bo[0] + 2 + (int) (b.hasard(i, 31) * (bo[2] - bo[0] - 4));
            int z = bo[1] + 2 + (int) (b.hasard(i, 37) * (bo[3] - bo[1] - 4));
            if (Paysage.distance(pc, x, z) < 8) {
                continue;
            }
            int h = LAVE + 6 + (int) (b.hasard(i, 3) * 22);
            h = (int) Math.min(h, Math.floor(Paysage.seuilPres(pc, x - 2, z - 2, x + 2, z + 2, 6)) - 2);
            if (h < LAVE + 3) {
                continue;
            }
            p.colonne(x, z, LAVE - 3, h, "basalt[axis=y]");
            p.colonne(x + 1, z, LAVE - 3, h - 2, "basalt[axis=y]");
            p.colonne(x, z + 1, LAVE - 3, h - 4, "polished_basalt[axis=y]");
            m.poser(x, h + 1, z, b.hasard(i, 8) < 0.5 ? "soul_campfire[lit=true]" : "lantern");
        }
    }
}
