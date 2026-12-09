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

    static final Atelier.Style STYLE = new Atelier.Style(
            "polished_blackstone_bricks", "chiseled_polished_blackstone", "shroomlight", "orange", "gold_block",
            List.of("polished_basalt", "blackstone", "polished_basalt", "basalt", "polished_blackstone"),
            List.of("basalt", "blackstone", "basalt", "basalt", "polished_blackstone"),
            List.of("blackstone_slab", "polished_blackstone_slab", "blackstone_slab", "polished_blackstone_brick_slab",
                    "blackstone_slab"),
            List.of("nether_brick_fence", "nether_brick_fence", "nether_brick_fence", "nether_brick_fence",
                    "nether_brick_fence"),
            List.of("blackstone_wall", "polished_blackstone_wall", "blackstone_wall", "polished_blackstone_brick_wall",
                    "blackstone_wall"),
            "crimson_trapdoor", "polished_basalt", "polished_blackstone_bricks");

    private static final int LAVE = 40;

    private DessinVolcan() {
    }

    static Traceur tracer(Atelier at) {
        Traceur t = new Traceur(at, (m, p, n) -> { });
        t.depart(52, -2, 56, 2, 66);
        // 1. les grandes dalles de basalte
        t.saut(Sens.OUEST, 1, 0, 1, 3, 2, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 0, -1, 3, 2, Forme.BLOC);
        t.saut(Sens.OUEST, 1, 1, 1, 2, 2, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 0, 0, 2, 2, Forme.BLOC);
        t.saut(Sens.OUEST, 2, 0, -1, 3, 2, Forme.DALLE);
        t.saut(Sens.OUEST, 1, 0, 0, 3, 2, Forme.BLOC);
        t.point(Sens.OUEST, 1, 1, 0, 3, 3);
        // 2. les orgues : colonnes d'un bloc, de plus en plus hautes
        t.saut(Sens.SUD, 2, 0, 1);
        t.saut(Sens.SUD, 2, 1, 0);
        t.saut(Sens.SUD, 2, 0, 1);
        t.saut(Sens.SUD, 2, 1, -1);
        t.saut(Sens.OUEST, 3, -1, 0);
        t.saut(Sens.OUEST, 2, 0, 1);
        t.saut(Sens.OUEST, 2, 0, -1, Forme.DALLE);
        t.point(Sens.OUEST, 2, 0, -1, 3, 3);
        // 3. les plateformes pendues aux chaînes
        t.saut(Sens.OUEST, 2, 0, 1, Forme.TRAPPE);
        t.saut(Sens.OUEST, 2, 0, 0, Forme.TRAPPE);
        t.saut(Sens.OUEST, 2, 0, 1, Forme.TRAPPE);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BLOC);
        t.saut(Sens.NORD, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.NORD, 2, 0, -1, Forme.BARRIERE);
        t.saut(Sens.NORD, 1, 0, 0, Forme.BLOC);
        t.point(Sens.NORD, 2, 0, -1, 3, 3);
        // 4. les pierres noires : grands sauts, murets
        t.saut(Sens.NORD, 3, 0, 1);
        t.saut(Sens.NORD, 2, 1, 0);
        t.saut(Sens.NORD, 2, 0, 0, Forme.MURET);
        t.saut(Sens.NORD, 2, 0, 1, Forme.MURET);
        t.saut(Sens.NORD, 1, 0, 0, Forme.BLOC);
        t.echelle(Sens.NORD, 5, 1);
        t.saut(Sens.NORD, 3, 0, -1);
        t.point(Sens.EST, 2, 0, -1, 3, 3);
        // 5. le bord du cratère
        t.saut(Sens.EST, 3, 0, 1);
        t.saut(Sens.EST, 2, 1, 1);
        t.saut(Sens.EST, 3, 0, -1, Forme.BLOC);
        t.saut(Sens.EST, 2, 0, 0, Forme.BARRIERE);
        t.saut(Sens.EST, 2, 0, 0, Forme.MURET);
        t.saut(Sens.EST, 1, 0, 0, Forme.BLOC);
        t.echelle(Sens.EST, 6, 1);
        t.saut(Sens.EST, 3, 0, 0);
        t.point(Sens.EST, 2, 0, -2, 5, 5);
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
        at.habiller(brouillon, STYLE, 40);
        double cx = (bornes[0] + bornes[2]) / 2.0;
        double cz = (bornes[1] + bornes[3]) / 2.0;
        int decor = Math.max(bornes[2] - bornes[0], bornes[3] - bornes[1]) / 2 + 4;
        return parcours(m, t, cx, cz, decor);
    }

    private static Parcours parcours(Maquette m, Traceur t, double cx, double cz, int decor) {
        Plateforme d = t.appuis().getFirst();
        Plateforme a = t.appuis().getLast();
        PlanArene.Point spect = new PlanArene.Point(a.milieuX() - 8, a.dessus() + 14, a.milieuZ() + 8, -135, 35);
        return new Parcours(CarteParkour.VOLCAN, m, t.appuis(), t.points(), t.retours(),
                Atelier.apparitions(d, 90), spect, 13_000, cx, cz, decor);
    }

    private static void lac(Maquette m, Bruit b, Parcours pc, int[] bo) {
        Pinceau p = new Pinceau(m);
        // le cône du volcan, au nord-est, hors du parcours
        int vx = bo[2] - 14;
        int vz = bo[1] + 14;
        for (int x = bo[0]; x <= bo[2]; x++) {
            for (int z = bo[1]; z <= bo[3]; z++) {
                double n = b.fractal(x, z, 18, 3);
                int fond = LAVE - 4;
                p.colonne(x, z, LAVE - 8, fond, "blackstone");
                // îlots de basalte et de pierre noire
                int ilot = (int) Math.round((n - 0.62) * 14);
                double dv = Math.hypot(x - vx, z - vz);
                int cone = (int) (LAVE + 34 - dv * 1.6 + 2 * n);
                if (cone > LAVE && Paysage.distance(pc, x, z) > 8) {
                    int top = Math.min(cone, (int) Paysage.plafond(pc, x, z, x, z, 6) - 8);
                    p.colonne(x, z, fond + 1, top, dv < 5 ? "blackstone"
                            : (b.hasard(x, z) < 0.3 ? "basalt" : b.hasard(z, x) < 0.5 ? "blackstone" : "tuff"));
                    if (dv < 4) {
                        m.poser(x, top, z, "lava");
                    }
                    continue;
                }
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
        // de grandes orgues de basalte loin du parcours
        for (int i = 0; i < 40; i++) {
            int x = bo[0] + 2 + (int) (b.hasard(i, 31) * (bo[2] - bo[0] - 4));
            int z = bo[1] + 2 + (int) (b.hasard(i, 37) * (bo[3] - bo[1] - 4));
            if (Paysage.distance(pc, x, z) < 8) {
                continue;
            }
            int h = LAVE + 6 + (int) (b.hasard(i, 3) * 22);
            h = Math.min(h, (int) Paysage.plafond(pc, x, z, x, z, 8) - 8);
            p.colonne(x, z, LAVE - 3, h, "basalt[axis=y]");
            p.colonne(x + 1, z, LAVE - 3, h - 2, "basalt[axis=y]");
            p.colonne(x, z + 1, LAVE - 3, h - 4, "polished_basalt[axis=y]");
            m.poser(x, h + 1, z, b.hasard(i, 8) < 0.5 ? "soul_campfire[lit=true]" : "lantern");
        }
    }
}
