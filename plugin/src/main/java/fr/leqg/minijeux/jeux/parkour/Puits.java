package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

/**
 * Un puits du Dropper (logique pure) : l'intérieur (carré de {@code 2R+1} blocs), les parois, le rebord tout autour du
 * haut (le départ est au milieu du côté sud, face au puits), l'eau au fond, et des obstacles dedans. Les coordonnées
 * des obstacles se donnent par rapport au centre ({@code u} vers l'est, {@code v} vers le sud, de {@code -R} à
 * {@code R}) et à la profondeur sous le rebord ({@code 1} : le bloc juste sous les pieds du rebord).
 */
final class Puits {

    /** La demi-largeur de l'intérieur. */
    static final int R = 5;
    /** La hauteur des pieds sur le rebord. */
    static final int HAUT = 200;
    /** La profondeur du puits (du rebord à la surface de l'eau). */
    static final int PROFONDEUR = 126;
    /** Les obstacles commencent à cette profondeur au plus tôt : le temps de regarder et de se placer. */
    static final int PREMIER = 12;

    /**
     * Les blocs d'un puits.
     *
     * @param murs     les parois (null : pas de parois, le puits est dans le ciel)
     * @param murs2    les bandes et les coins des parois
     * @param lumiere  les lumières des parois et du fond
     * @param rebord   le rebord d'où l'on saute
     * @param fond     sous l'eau
     * @param bordEau  le fond hors du bassin (quand le bassin ne prend pas tout le fond)
     */
    record Allure(String murs, String murs2, String lumiere, String rebord, String fond, String bordEau) {
    }

    final Maquette m;
    final int cx;
    final int cz;
    final Allure a;

    Puits(Maquette m, int cx, int cz, Allure a) {
        this.m = m;
        this.cx = cx;
        this.cz = cz;
        this.a = a;
    }

    /** Surface de l'eau (dernier bloc d'eau). */
    static int eauY() {
        return HAUT - PROFONDEUR - 1;
    }

    /** Le fond (sous l'eau). */
    static int fondY() {
        return eauY() - 3;
    }

    int x(int u) {
        return cx + u;
    }

    int z(int v) {
        return cz + v;
    }

    /** La hauteur d'une profondeur (1 : le bloc juste sous les pieds du rebord). */
    static int y(int profondeur) {
        return HAUT - profondeur;
    }

    /** Pose un bloc (relatif). */
    void bloc(int u, int profondeur, int v, String etat) {
        m.poser(x(u), y(profondeur), z(v), etat);
    }

    /**
     * Le temps (en ticks) pour tomber de {@code profondeur} blocs depuis le rebord, sans élan (comme Minecraft : gravité
     * 0,08, traînée 0,98).
     */
    static int ticks(double profondeur) {
        double y = 0;
        double vy = 0;
        int t = 0;
        while (y > -profondeur && t < 2000) {
            vy = (vy - Physique.GRAVITE) * Physique.TRAINEE;
            y += vy;
            t++;
        }
        return t;
    }

    /** Vide le puits de tout ce que le paysage a pu y poser (roche, île) : à faire avant les obstacles. */
    void creuser() {
        for (int x = cx - R; x <= cx + R; x++) {
            for (int z = cz - R; z <= cz + R; z++) {
                for (int y = fondY() - 1; y <= HAUT + 3; y++) {
                    m.effacer(x, y, z);
                }
            }
        }
    }

    /**
     * Le puits lui-même : parois (lumières tous les 6 blocs), rebord tout autour, fond plein, et l'eau (dans un
     * rectangle relatif {@code eau} ; null : tout le fond).
     */
    Niveau construire(int numero, String nom, int[] eau) {
        int fond = fondY();
        int x1 = cx - R;
        int x2 = cx + R;
        int z1 = cz - R;
        int z2 = cz + R;
        if (a.murs() != null) {
            for (int y = fond - 1; y < HAUT; y++) {
                for (int x = x1 - 1; x <= x2 + 1; x++) {
                    for (int z = z1 - 1; z <= z2 + 1; z++) {
                        if (x != x1 - 1 && x != x2 + 1 && z != z1 - 1 && z != z2 + 1) {
                            continue;
                        }
                        boolean coin = (x == x1 - 1 || x == x2 + 1) && (z == z1 - 1 || z == z2 + 1);
                        boolean bande = Math.floorMod(y - fond, 12) == 0;
                        boolean lampe = !coin && Math.floorMod(y - fond, 6) == 3 && Math.floorMod(x + z, 3) == 0;
                        m.poser(x, y, z, lampe ? a.lumiere() : bande || coin ? a.murs2() : a.murs());
                    }
                }
            }
        }
        // le rebord : un anneau de 3 blocs tout autour du haut
        for (int x = x1 - 3; x <= x2 + 3; x++) {
            for (int z = z1 - 3; z <= z2 + 3; z++) {
                if (x >= x1 && x <= x2 && z >= z1 && z <= z2) {
                    continue;
                }
                m.poser(x, HAUT - 1, z, a.rebord());
            }
        }
        // le bord intérieur du rebord : une bande lumineuse, qu'on voie bien où commence le vide
        for (int k = -R - 1; k <= R + 1; k++) {
            m.poser(cx + k, HAUT - 1, z1 - 1, a.lumiere());
            m.poser(cx + k, HAUT - 1, z2 + 1, a.lumiere());
            m.poser(x1 - 1, HAUT - 1, cz + k, a.lumiere());
            m.poser(x2 + 1, HAUT - 1, cz + k, a.lumiere());
        }
        // le fond, l'eau
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                m.poser(x, fond - 1, z, a.fond());
                m.poser(x, fond, z, a.lumiere());
                for (int y = fond + 1; y <= eauY(); y++) {
                    m.poser(x, y, z, a.bordEau());
                }
            }
        }
        int eu1 = eau == null ? -R : eau[0];
        int ev1 = eau == null ? -R : eau[1];
        int eu2 = eau == null ? R : eau[2];
        int ev2 = eau == null ? R : eau[3];
        for (int u = eu1; u <= eu2; u++) {
            for (int v = ev1; v <= ev2; v++) {
                for (int y = fond + 1; y <= eauY(); y++) {
                    m.poser(x(u), y, z(v), "water");
                }
                // un fond de lanternes de la mer : l'eau brille vue d'en haut
                m.poser(x(u), fond, z(v), "sea_lantern");
            }
        }
        Zone zeau = new Zone(x(eu1), fond + 1, z(ev1), x(eu2) + 1, eauY() + 1, z(ev2) + 1);
        Zone puits = new Zone(x1, fond - 1, z1, x2 + 1, HAUT + 2, z2 + 1);
        Zone plongeoir = new Zone(x1 - 3, HAUT - 0.5, z1 - 3, x2 + 4, HAUT + 3, z2 + 4);
        // le départ : sur le rebord, au milieu du côté sud, face au puits
        PlanArene.Point depart = new PlanArene.Point(cx + 0.5, HAUT, z2 + 2.5, 180, 40);
        return new Niveau(numero, nom, depart, plongeoir, puits, zeau, HAUT);
    }

    /** Une chaîne qui pend de {@code de} à {@code a} (profondeurs), une lanterne au bout. */
    void lustre(int u, int v, int de, int a, String lampe) {
        for (int d = de; d < a; d++) {
            bloc(u, d, v, Etats.chaine("iron_chain", 'y'));
        }
        bloc(u, a, v, lampe);
    }
}
