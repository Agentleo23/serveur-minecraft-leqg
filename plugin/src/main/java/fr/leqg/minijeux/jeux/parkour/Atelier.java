package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Les outils communs des parcours (logique pure) : poser les blocs du parcours (retenus, jamais effacés), les piliers
 * qui portent les appuis, les points de sauvegarde, les arches du départ et de l'arrivée, puis dégager tout le décor
 * trop près du parcours (pas de raccourci, pas de tête qui cogne, pas de mur invisible : on ne pose aucune barrière).
 */
final class Atelier {

    /** Le décor plus près que ça (horizontalement) d'un appui, et au-dessus du seuil de sa section, est retiré. */
    static final double DEGAGEMENT = 5.0;

    private final Maquette m;
    private final Set<Long> parcours = new HashSet<>();

    Atelier(Maquette m) {
        this.m = m;
    }

    Maquette maquette() {
        return m;
    }

    static long cle(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** Un bloc du parcours (jamais dégagé). */
    void poser(int x, int y, int z, String etat) {
        m.poser(x, y, z, etat);
        parcours.add(cle(x, y, z));
    }

    boolean duParcours(int x, int y, int z) {
        return parcours.contains(cle(x, y, z));
    }

    /** Les blocs de l'appui, d'un même état. */
    void appui(Plateforme p, String etat) {
        for (int x = p.x1(); x <= p.x2(); x++) {
            for (int z = p.z1(); z <= p.z2(); z++) {
                poser(x, p.y(), z, etat);
            }
        }
    }

    /**
     * Un pilier sous l'appui, jusqu'au premier bloc rencontré (ou {@code profondeur} blocs plus bas) : pas un appui qui
     * flotte, sauf les plateformes suspendues.
     */
    void pilier(Plateforme p, String etat, int profondeur) {
        for (int x = p.x1(); x <= p.x2(); x++) {
            for (int z = p.z1(); z <= p.z2(); z++) {
                for (int y = p.y() - 1; y >= p.y() - profondeur && y > Maquette.Y_MIN; y--) {
                    if (!m.vide(x, y, z)) {
                        break;
                    }
                    poser(x, y, z, etat);
                }
            }
        }
    }

    /** Une chaîne qui pend du ciel au-dessus d'un petit appui (plateformes suspendues) : seulement au-dessus du saut. */
    void chaine(Plateforme p, int longueur) {
        int x = p.x1();
        int z = p.z1();
        for (int y = (int) Math.ceil(p.dessus()) + 4; y < p.dessus() + 4 + longueur; y++) {
            poser(x, y, z, Etats.chaine("iron_chain", 'y'));
        }
    }

    /**
     * Un point de sauvegarde : l'appui ({@code bloc}), une lumière au milieu ({@code lumiere}), une plaque d'or dessus
     * (on ne s'y cogne pas), et deux bannières aux coins.
     */
    void point(Plateforme p, String bloc, String lumiere, String couleur) {
        appui(p, bloc);
        int cx = (p.x1() + p.x2()) / 2;
        int cz = (p.z1() + p.z2()) / 2;
        poser(cx, p.y(), cz, lumiere);
        poser(cx, p.y() + 1, cz, "light_weighted_pressure_plate");
        if (p.largeur() >= 2 && p.profondeur() >= 2) {
            poser(p.x1(), p.y() + 1, p.z1(), Etats.banniere(couleur, 6));
            poser(p.x2(), p.y() + 1, p.z2(), Etats.banniere(couleur, 14));
        }
    }

    /**
     * Une arche au-dessus d'un appui (départ, arrivée) : deux poteaux juste à côté (hors de l'appui), un linteau haut
     * (5 blocs au-dessus), une bannière qui pend.
     *
     * @param nordSud l'arche enjambe l'appui du nord au sud (on la passe en allant vers l'est ou l'ouest)
     * @param x       la colonne (x si nordSud, z sinon) où elle se dresse
     */
    void arche(Plateforme p, boolean nordSud, int x, String poteau, String linteau, String couleur) {
        int y0 = p.y() + 1;
        int haut = y0 + 5;
        if (nordSud) {
            int za = p.z1() - 2;
            int zb = p.z2() + 2;
            for (int y = p.y() - 2; y < haut; y++) {
                poser(x, y, za, poteau);
                poser(x, y, zb, poteau);
            }
            for (int z = za; z <= zb; z++) {
                poser(x, haut, z, linteau);
            }
            poser(x, haut - 1, (za + zb) / 2, Etats.lanterne("lantern", true));
            poser(x - 1, haut, (za + zb) / 2, Etats.banniereMurale(couleur, "west"));
            poser(x + 1, haut, (za + zb) / 2, Etats.banniereMurale(couleur, "east"));
        } else {
            int xa = p.x1() - 2;
            int xb = p.x2() + 2;
            for (int y = p.y() - 2; y < haut; y++) {
                poser(xa, y, x, poteau);
                poser(xb, y, x, poteau);
            }
            for (int xx = xa; xx <= xb; xx++) {
                poser(xx, haut, x, linteau);
            }
            poser((xa + xb) / 2, haut - 1, x, Etats.lanterne("lantern", true));
            poser((xa + xb) / 2, haut, x - 1, Etats.banniereMurale(couleur, "north"));
            poser((xa + xb) / 2, haut, x + 1, Etats.banniereMurale(couleur, "south"));
        }
    }

    /**
     * Retire le décor trop près du parcours : à moins de {@link #DEGAGEMENT} blocs d'un appui (horizontalement), du
     * seuil de chute de sa section jusqu'à 5 blocs au-dessus de lui. Seuls les blocs du parcours restent.
     */
    void degager(Parcours pc) {
        int r = (int) Math.ceil(DEGAGEMENT);
        for (int k = 0; k < pc.etapes(); k++) {
            int bas = (int) Math.floor(pc.seuil(k));
            for (Plateforme p : pc.section(k)) {
                int haut = (int) Math.ceil(p.dessus()) + 5;
                for (int x = p.x1() - r; x <= p.x2() + r; x++) {
                    for (int z = p.z1() - r; z <= p.z2() + r; z++) {
                        if (p.distance(x + 0.5, z + 0.5) >= DEGAGEMENT) {
                            continue;
                        }
                        for (int y = bas; y <= haut; y++) {
                            if (!duParcours(x, y, z) && !m.vide(x, y, z)) {
                                m.effacer(x, y, z);
                            }
                        }
                    }
                }
            }
        }
    }

    /** Les places de départ (jusqu'à 15 joueurs) sur l'appui du départ, regard vers {@code lacet}. */
    static List<PlanArene.Point> apparitions(Plateforme d, float lacet) {
        List<PlanArene.Point> out = new ArrayList<>();
        for (int x = d.x1(); x <= d.x2(); x++) {
            for (int z = d.z1(); z <= d.z2(); z++) {
                out.add(new PlanArene.Point(x + 0.5, d.dessus(), z + 0.5, lacet, 0));
            }
        }
        // le milieu d'abord
        out.sort((a, b) -> Double.compare(Math.hypot(a.x() - d.milieuX(), a.z() - d.milieuZ()),
                Math.hypot(b.x() - d.milieuX(), b.z() - d.milieuZ())));
        return out;
    }

    /**
     * L'allure d'un parcours : les blocs de chaque section (on tourne dans les tableaux), ceux des points.
     *
     * @param trappe une trappe (sans « [ ») : posée en haut, fermée
     */
    record Style(String depart, String point, String lumiere, String banniere, String arrivee, List<String> blocs,
                 List<String> piliers, List<String> dalles, List<String> barrieres, List<String> murets,
                 String trappe, String poteau, String linteau) {

        static <T> T de(List<T> l, int section) {
            return l.get(Math.floorMod(section, l.size()));
        }
    }

    /**
     * Peint tout le parcours : les appuis, les points de sauvegarde, les arches du départ et de l'arrivée ; puis
     * dégage le décor trop près ; puis les piliers sous les appuis (jusqu'au décor, au plus {@code profondeur} blocs).
     */
    void habiller(Parcours pc, Style st, int profondeur) {
        List<Plateforme> ap = pc.appuis();
        Plateforme d = ap.getFirst();
        Plateforme a = ap.getLast();
        for (int i = 0; i < ap.size(); i++) {
            Plateforme p = ap.get(i);
            int s = p.section();
            if (i == 0) {
                appui(p, st.depart());
                int cx = (p.x1() + p.x2()) / 2;
                int cz = (p.z1() + p.z2()) / 2;
                poser(cx, p.y(), cz, st.lumiere());
            } else if (i == ap.size() - 1) {
                point(p, st.arrivee(), st.lumiere(), "yellow");
            } else if (p.point()) {
                point(p, st.point(), st.lumiere(), st.banniere());
            } else {
                switch (p.forme()) {
                    case BLOC -> appui(p, Style.de(st.blocs(), s));
                    case DALLE -> appui(p, Style.de(st.dalles(), s) + "[type=bottom]");
                    case TRAPPE -> appui(p, st.trappe() + "[half=top,facing=north,open=false]");
                    case BARRIERE -> appui(p, Style.de(st.barrieres(), s));
                    case MURET -> appui(p, Style.de(st.murets(), s));
                }
            }
        }
        // les arches : au départ, côté du premier saut ; à l'arrivée, côté du dernier
        archeVers(d, ap.get(1), st);
        archeVers(a, ap.get(ap.size() - 2), st);
        degager(pc);
        for (int i = 0; i < ap.size(); i++) {
            Plateforme p = ap.get(i);
            int s = p.section();
            if (p.forme() == Plateforme.Forme.TRAPPE) {
                chaine(p, 12);
                continue;
            }
            String pil = switch (p.forme()) {
                case BARRIERE -> Style.de(st.barrieres(), s);
                case MURET -> Style.de(st.murets(), s);
                default -> i == 0 ? st.depart() : p.point() ? st.point() : Style.de(st.piliers(), s);
            };
            pilier(p, pil, profondeur);
        }
    }

    /** L'arche d'un appui large, au bord tourné vers l'appui {@code vers}. */
    private void archeVers(Plateforme p, Plateforme vers, Style st) {
        double dx = vers.milieuX() - p.milieuX();
        double dz = vers.milieuZ() - p.milieuZ();
        if (Math.abs(dx) >= Math.abs(dz)) {
            arche(p, true, dx > 0 ? p.x2() : p.x1(), st.poteau(), st.linteau(), st.banniere());
        } else {
            arche(p, false, dz > 0 ? p.z2() : p.z1(), st.poteau(), st.linteau(), st.banniere());
        }
    }
}
