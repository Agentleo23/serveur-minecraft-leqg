package fr.leqg.minijeux.jeux.dessine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Le dessin du tableau (logique pure, testée) : une grille de {@code largeur} × {@code hauteur} cases (u de gauche à
 * droite, v de bas en haut), chacune d'une des 16 couleurs. Le pinceau pose un rond de 1, 3 ou 5 cases ; un trait relie
 * deux points visés sans trou (les points intermédiaires sont ajoutés) ; le pot de peinture remplit une zone d'une même
 * couleur ; « Annuler » défait le dernier geste (trait, remplissage ou tout effacer). Chaque geste rend les cases qui
 * ont changé, que la partie pose dans le monde.
 */
public final class Planche {

    /** Gestes gardés pour « Annuler ». */
    public static final int ANNULATIONS = 40;

    /** Une case changée : sa place et sa nouvelle couleur. */
    public record Case(int u, int v, Couleur couleur) {
    }

    private final int largeur;
    private final int hauteur;
    private final Couleur[] cases;
    /** Les gestes passés : pour chacun, la couleur d'avant de chaque case touchée. */
    private final Deque<Map<Integer, Couleur>> historique = new ArrayDeque<>();
    /** Le geste en cours (un trait tant que le pinceau reste appuyé), ou null. */
    private Map<Integer, Couleur> geste;

    public Planche(int largeur, int hauteur) {
        if (largeur < 1 || hauteur < 1) {
            throw new IllegalArgumentException("tableau vide");
        }
        this.largeur = largeur;
        this.hauteur = hauteur;
        this.cases = new Couleur[largeur * hauteur];
        java.util.Arrays.fill(cases, Couleur.FOND);
    }

    public int largeur() {
        return largeur;
    }

    public int hauteur() {
        return hauteur;
    }

    public boolean dedans(int u, int v) {
        return u >= 0 && v >= 0 && u < largeur && v < hauteur;
    }

    public Couleur couleur(int u, int v) {
        return dedans(u, v) ? cases[v * largeur + u] : Couleur.FOND;
    }

    /** Cases d'une autre couleur que le fond. */
    public int peintes() {
        int n = 0;
        for (Couleur c : cases) {
            if (c != Couleur.FOND) {
                n++;
            }
        }
        return n;
    }

    // ════════════════════════════════════════════════════════════
    //  Gestes
    // ════════════════════════════════════════════════════════════

    /** Un nouveau geste commence (le précédent est rangé dans l'historique s'il a changé quelque chose). */
    public void commencer() {
        finir();
        geste = new LinkedHashMap<>();
    }

    /** Le geste en cours est fini (pinceau relâché). */
    public void finir() {
        if (geste != null && !geste.isEmpty()) {
            historique.push(geste);
            while (historique.size() > ANNULATIONS) {
                historique.removeLast();
            }
        }
        geste = null;
    }

    public boolean enGeste() {
        return geste != null;
    }

    private void changer(int u, int v, Couleur c, List<Case> out) {
        if (!dedans(u, v)) {
            return;
        }
        int i = v * largeur + u;
        Couleur avant = cases[i];
        if (avant == c) {
            return;
        }
        if (geste == null) {
            geste = new LinkedHashMap<>();
        }
        geste.putIfAbsent(i, avant);
        cases[i] = c;
        out.add(new Case(u, v, c));
    }

    /** Un rond de pinceau de cette taille (1, 3 ou 5) centré sur la case (u, v). */
    public List<Case> tampon(int u, int v, int taille, Couleur c) {
        List<Case> out = new ArrayList<>();
        tampon(u, v, taille, c, out);
        return out;
    }

    private void tampon(int u, int v, int taille, Couleur c, List<Case> out) {
        int t = Math.max(1, taille);
        if (t == 1) {
            changer(u, v, c, out);
            return;
        }
        double r = t / 2.0;
        int ri = (int) Math.floor(r);
        for (int du = -ri; du <= ri; du++) {
            for (int dv = -ri; dv <= ri; dv++) {
                if (du * du + dv * dv <= r * r) {
                    changer(u + du, v + dv, c, out);
                }
            }
        }
    }

    /**
     * Un trait du point (u0, v0) au point (u1, v1) (coordonnées sur le tableau, en cases, à virgule : le centre de la
     * case 3 est 3,5) : un tampon tous les demi-pas, pour qu'il n'y ait jamais de trou.
     */
    public List<Case> trait(double u0, double v0, double u1, double v1, int taille, Couleur c) {
        List<Case> out = new ArrayList<>();
        double du = u1 - u0;
        double dv = v1 - v0;
        double l = Math.sqrt(du * du + dv * dv);
        int pas = Math.max(1, (int) Math.ceil(l / 0.4));
        int dernierU = Integer.MIN_VALUE;
        int dernierV = Integer.MIN_VALUE;
        for (int i = 0; i <= pas; i++) {
            double t = (double) i / pas;
            int u = (int) Math.floor(u0 + du * t);
            int v = (int) Math.floor(v0 + dv * t);
            if (u == dernierU && v == dernierV) {
                continue;
            }
            dernierU = u;
            dernierV = v;
            tampon(u, v, taille, c, out);
        }
        return out;
    }

    /**
     * Le pot de peinture : toute la zone de la même couleur que la case (u, v), reliée par les côtés, prend la couleur
     * {@code c}. Un geste à lui seul.
     */
    public List<Case> remplir(int u, int v, Couleur c) {
        List<Case> out = new ArrayList<>();
        if (!dedans(u, v) || couleur(u, v) == c) {
            return out;
        }
        commencer();
        Couleur cible = couleur(u, v);
        Deque<int[]> file = new ArrayDeque<>();
        file.add(new int[]{u, v});
        boolean[] vu = new boolean[cases.length];
        vu[v * largeur + u] = true;
        while (!file.isEmpty()) {
            int[] p = file.poll();
            changer(p[0], p[1], c, out);
            int[][] voisins = {{p[0] + 1, p[1]}, {p[0] - 1, p[1]}, {p[0], p[1] + 1}, {p[0], p[1] - 1}};
            for (int[] n : voisins) {
                if (dedans(n[0], n[1]) && !vu[n[1] * largeur + n[0]] && couleur(n[0], n[1]) == cible) {
                    vu[n[1] * largeur + n[0]] = true;
                    file.add(n);
                }
            }
        }
        finir();
        return out;
    }

    /** Tout effacer (un geste : « Annuler » rend le dessin). */
    public List<Case> effacerTout() {
        List<Case> out = new ArrayList<>();
        commencer();
        for (int v = 0; v < hauteur; v++) {
            for (int u = 0; u < largeur; u++) {
                changer(u, v, Couleur.FOND, out);
            }
        }
        finir();
        return out;
    }

    /** Remet le tableau à neuf, sans historique (nouveau tour). */
    public List<Case> neuf() {
        List<Case> out = new ArrayList<>();
        geste = null;
        for (int v = 0; v < hauteur; v++) {
            for (int u = 0; u < largeur; u++) {
                changer(u, v, Couleur.FOND, out);
            }
        }
        geste = null;
        historique.clear();
        return out;
    }

    /** Défait le dernier geste ; rien (liste vide) s'il n'y en a plus. */
    public List<Case> annuler() {
        finir();
        List<Case> out = new ArrayList<>();
        Map<Integer, Couleur> g = historique.poll();
        if (g == null) {
            return out;
        }
        for (Map.Entry<Integer, Couleur> e : g.entrySet()) {
            int i = e.getKey();
            cases[i] = e.getValue();
            out.add(new Case(i % largeur, i / largeur, e.getValue()));
        }
        return out;
    }

    /** Gestes que l'on peut encore annuler. */
    public int annulables() {
        return historique.size() + (geste != null && !geste.isEmpty() ? 1 : 0);
    }

    /** Pose une image toute faite (le trophée de la fin…) : chaque case non nulle, sans historique. */
    public List<Case> image(Couleur[][] lignesDuHautVersLeBas, int u0, int v0) {
        List<Case> out = new ArrayList<>();
        Map<Integer, Couleur> avant = geste;
        geste = new LinkedHashMap<>();
        int h = lignesDuHautVersLeBas.length;
        for (int y = 0; y < h; y++) {
            Couleur[] ligne = lignesDuHautVersLeBas[y];
            for (int x = 0; x < ligne.length; x++) {
                if (ligne[x] != null) {
                    changer(u0 + x, v0 + h - 1 - y, ligne[x], out);
                }
            }
        }
        geste = avant;
        return out;
    }
}
