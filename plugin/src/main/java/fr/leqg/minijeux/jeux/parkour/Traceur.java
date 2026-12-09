package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * Pour dessiner un parcours (logique pure) : on pose les appuis l'un après l'autre, chacun placé par rapport au
 * précédent (la direction du saut, le vide entre les deux, la hauteur, le décalage de côté) ; chaque appui est peint par
 * la carte ({@link Peintre}). Les sauts sont vérifiés par les tests ({@link Physique}).
 */
final class Traceur {

    /** Dans quel sens va le saut. */
    enum Sens { EST, OUEST, NORD, SUD }

    /** Peint un appui posé (ses blocs et son support). */
    @FunctionalInterface
    interface Peintre {
        void peindre(Maquette m, Plateforme p, int numero);
    }

    private final Maquette m;
    private final Atelier at;
    private final Peintre peintre;
    private final List<Plateforme> appuis = new ArrayList<>();
    private final List<Integer> points = new ArrayList<>();
    private final List<PlanArene.Point> retours = new ArrayList<>();
    private int section;
    private float cap = -90; // regard vers l'est
    private boolean prochainPoint;
    private @org.jetbrains.annotations.Nullable String liane;
    private final java.util.Map<Integer, Double> plafonds = new java.util.HashMap<>();
    private final java.util.Set<Integer> suspendus = new java.util.HashSet<>();

    Traceur(Atelier at, Peintre peintre) {
        this.at = at;
        this.m = at.maquette();
        this.peintre = peintre;
    }

    /** Grimper par des lianes plutôt que des échelles. */
    void lianes() {
        liane = "vine";
    }

    Maquette maquette() {
        return m;
    }

    List<Plateforme> appuis() {
        return appuis;
    }

    List<Integer> points() {
        return points;
    }

    List<PlanArene.Point> retours() {
        return retours;
    }

    java.util.Map<Integer, Double> plafonds() {
        return plafonds;
    }

    /** Les appuis pendus à des chaînes (pas de pilier dessous). */
    java.util.Set<Integer> suspendus() {
        return suspendus;
    }

    /** Le dernier appui posé pend à une chaîne (pas de pilier). */
    void suspendre() {
        suspendus.add(appuis.size() - 1);
    }

    /**
     * Un plafond au-dessus du dernier saut (une branche, une poutre) : une rangée de dalles du haut posée sur tout le
     * vide entre les deux appuis et un bloc au-dessus du bord de chacun, dont le dessous est 2,5 blocs au-dessus des
     * pieds. On saute plus bas : le saut se prend avec de l'élan. Les deux appuis doivent être des blocs pleins à la
     * même hauteur.
     */
    void plafond(String dalle) {
        Plateforme b = dernier();
        Plateforme a = appuis.get(appuis.size() - 2);
        if (a.y() != b.y() || a.forme() != Plateforme.Forme.BLOC || b.forme() != Plateforme.Forme.BLOC) {
            throw new IllegalStateException("plafond : deux blocs pleins à la même hauteur");
        }
        int y = a.y() + 3;
        boolean selonX = Math.abs(b.milieuX() - a.milieuX()) >= Math.abs(b.milieuZ() - a.milieuZ());
        int x1 = selonX ? Math.min(a.x2(), b.x2()) : Math.max(a.x1(), b.x1());
        int x2 = selonX ? Math.max(a.x1(), b.x1()) : Math.min(a.x2(), b.x2());
        int z1 = selonX ? Math.max(a.z1(), b.z1()) : Math.min(a.z2(), b.z2());
        int z2 = selonX ? Math.min(a.z2(), b.z2()) : Math.max(a.z1(), b.z1());
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                at.poser(x, y, z, dalle + "[type=top]");
            }
        }
        plafonds.put(appuis.size() - 1, y + 0.5);
    }

    Plateforme dernier() {
        return appuis.getLast();
    }

    int section() {
        return section;
    }

    /** Le départ (premier point de sauvegarde), sans le peindre (la carte dessine son départ). */
    Plateforme depart(int x1, int z1, int x2, int z2, int y) {
        Plateforme p = new Plateforme(x1, z1, x2, z2, y, Plateforme.Forme.BLOC, 0, true, false);
        appuis.add(p);
        points.add(0);
        retours.add(retour(p));
        return p;
    }

    /**
     * Le prochain appui.
     *
     * @param sens    la direction du saut
     * @param vide    les blocs vides entre les deux appuis, dans le sens du saut (0 : collés)
     * @param dy      la hauteur de l'appui (en blocs) par rapport au précédent
     * @param cote    le décalage de côté (en blocs) du bord gauche du nouvel appui par rapport à celui du précédent
     * @param largeur la taille de l'appui en travers du saut
     * @param longueur la taille de l'appui dans le sens du saut
     * @param forme   bloc, dalle, barrière…
     */
    Plateforme saut(Sens sens, int vide, int dy, int cote, int largeur, int longueur, Plateforme.Forme forme) {
        Plateforme a = dernier();
        int x1;
        int z1;
        switch (sens) {
            case EST -> {
                x1 = a.x2() + vide + 1;
                z1 = a.z1() + cote;
                return poser(x1, z1, x1 + longueur - 1, z1 + largeur - 1, a.y() + dy, forme, false, false, sens);
            }
            case OUEST -> {
                int x2 = a.x1() - vide - 1;
                z1 = a.z1() + cote;
                return poser(x2 - longueur + 1, z1, x2, z1 + largeur - 1, a.y() + dy, forme, false, false, sens);
            }
            case SUD -> {
                z1 = a.z2() + vide + 1;
                x1 = a.x1() + cote;
                return poser(x1, z1, x1 + largeur - 1, z1 + longueur - 1, a.y() + dy, forme, false, false, sens);
            }
            default -> {
                int z2 = a.z1() - vide - 1;
                x1 = a.x1() + cote;
                return poser(x1, z2 - longueur + 1, x1 + largeur - 1, z2, a.y() + dy, forme, false, false, sens);
            }
        }
    }

    /** Un appui d'un bloc. */
    Plateforme saut(Sens sens, int vide, int dy, int cote, Plateforme.Forme forme) {
        return saut(sens, vide, dy, cote, 1, 1, forme);
    }

    Plateforme saut(Sens sens, int vide, int dy, int cote) {
        return saut(sens, vide, dy, cote, 1, 1, Plateforme.Forme.BLOC);
    }

    /**
     * Une montée à l'échelle : un pilier collé à l'appui précédent (dans le sens donné), haut de {@code hauteur} blocs
     * au-dessus de lui ; on grimpe l'échelle (ou les lianes) accrochée à sa face, puis on se hisse sur son sommet.
     *
     * @return le sommet du pilier (le nouvel appui)
     */
    Plateforme echelle(Sens sens, int hauteur, int largeur) {
        Plateforme a = dernier();
        int x1;
        int z1;
        int x2;
        int z2;
        switch (sens) {
            case EST -> {
                x1 = a.x2() + 1;
                x2 = x1 + 1;
                z1 = a.z1();
                z2 = z1 + largeur - 1;
            }
            case OUEST -> {
                x2 = a.x1() - 1;
                x1 = x2 - 1;
                z1 = a.z1();
                z2 = z1 + largeur - 1;
            }
            case SUD -> {
                z1 = a.z2() + 1;
                z2 = z1 + 1;
                x1 = a.x1();
                x2 = x1 + largeur - 1;
            }
            default -> {
                z2 = a.z1() - 1;
                z1 = z2 - 1;
                x1 = a.x1();
                x2 = x1 + largeur - 1;
            }
        }
        return poser(x1, z1, x2, z2, a.y() + hauteur, Plateforme.Forme.BLOC, false, true, sens);
    }

    /**
     * Une échelle à contourner : le pilier est décalé d'un bloc sur la droite (dans le sens de la marche) et l'échelle
     * est accrochée à sa face de côté, juste devant l'appui précédent. On s'avance dans le vide pour l'attraper, on
     * grimpe, puis on passe sur le côté pour monter sur le pilier.
     */
    Plateforme echelleDeCote(Sens sens, int hauteur) {
        Plateforme a = dernier();
        int lx;
        int lz;
        int px;
        int pz;
        String face;
        switch (sens) {
            case NORD -> {
                lx = a.x1();
                lz = a.z1() - 1;
                px = lx + 1;
                pz = lz;
                face = "west";
            }
            case SUD -> {
                lx = a.x1();
                lz = a.z2() + 1;
                px = lx - 1;
                pz = lz;
                face = "east";
            }
            case EST -> {
                lx = a.x2() + 1;
                lz = a.z1();
                px = lx;
                pz = lz + 1;
                face = "north";
            }
            default -> {
                lx = a.x1() - 1;
                lz = a.z1();
                px = lx;
                pz = lz - 1;
                face = "south";
            }
        }
        // le pilier fait deux blocs dans le sens de la marche
        int x1 = px;
        int x2 = px;
        int z1 = pz;
        int z2 = pz;
        switch (sens) {
            case NORD -> z1 = pz - 1;
            case SUD -> z2 = pz + 1;
            case EST -> x2 = px + 1;
            default -> x1 = px - 1;
        }
        Plateforme p = new Plateforme(x1, z1, x2, z2, a.y() + hauteur, Plateforme.Forme.BLOC, section, false, true);
        appuis.add(p);
        for (int y = a.y() + 1; y <= p.y(); y++) {
            at.poser(lx, y, lz, liane != null
                    ? "minecraft:vine[" + fr.leqg.minijeux.monde.maquette.Etats.oppose(face) + "=true]"
                    : "minecraft:ladder[facing=" + face + "]");
        }
        peintre.peindre(m, p, appuis.size() - 1);
        return p;
    }

    /** Le point de sauvegarde qui finit la section : un appui large, et la section suivante commence. */
    Plateforme point(Sens sens, int vide, int dy, int cote, int largeur, int longueur) {
        prochainPoint = true;
        Plateforme q = saut(sens, vide, dy, cote, largeur, longueur, Plateforme.Forme.BLOC);
        section++;
        points.add(appuis.size() - 1);
        cap = switch (sens) {
            case EST -> -90;
            case OUEST -> 90;
            case SUD -> 0;
            case NORD -> 180;
        };
        retours.add(retour(q));
        return q;
    }

    /** Le cap (lacet) du regard au départ de la section suivante : la carte peut l'imposer (vers le prochain appui). */
    void cap(float lacet) {
        cap = lacet;
        retours.set(retours.size() - 1, retour(appuis.get(points.getLast())));
    }

    private PlanArene.Point retour(Plateforme p) {
        return new PlanArene.Point(p.milieuX(), p.dessus(), p.milieuZ(), cap, 10);
    }

    private Plateforme poser(int x1, int z1, int x2, int z2, int y, Plateforme.Forme forme, boolean point,
                             boolean echelle, Sens sens) {
        Plateforme a = dernier();
        boolean pt = point || prochainPoint;
        prochainPoint = false;
        // un point de sauvegarde ouvre la section suivante
        Plateforme p = new Plateforme(x1, z1, x2, z2, y, forme, pt ? section + 1 : section, pt, echelle);
        appuis.add(p);
        if (echelle) {
            echelleEntre(a, p, sens);
        }
        peintre.peindre(m, p, appuis.size() - 1);
        return p;
    }

    /** L'échelle, accrochée à la face du pilier tournée vers l'appui d'avant, de lui jusqu'au sommet. */
    private void echelleEntre(Plateforme a, Plateforme p, Sens sens) {
        String face = switch (sens) {
            case EST -> "west";
            case OUEST -> "east";
            case SUD -> "north";
            case NORD -> "south";
        };
        int ex;
        int ez;
        switch (sens) {
            case EST -> {
                ex = a.x2();
                ez = p.z1();
            }
            case OUEST -> {
                ex = a.x1();
                ez = p.z1();
            }
            case SUD -> {
                ex = p.x1();
                ez = a.z2();
            }
            default -> {
                ex = p.x1();
                ez = a.z1();
            }
        }
        for (int y = a.y() + 1; y <= p.y(); y++) {
            if (liane != null) {
                at.poser(ex, y, ez, "minecraft:vine[" + fr.leqg.minijeux.monde.maquette.Etats.oppose(face) + "=true]");
            } else {
                at.poser(ex, y, ez, "minecraft:ladder[facing=" + face + "]");
            }
        }
    }
}
