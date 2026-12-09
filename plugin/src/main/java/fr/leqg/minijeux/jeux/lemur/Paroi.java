package fr.leqg.minijeux.jeux.lemur;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Un mur tout dessiné (logique pure, testée) : ses cases (colonnes de gauche à droite pour qui le voit arriver, rangs
 * du sol vers le haut), ses trous et leurs places. Les deux colonnes du bord dépassent du plateau : jamais de trou
 * dedans, on ne peut pas contourner le mur.
 */
public final class Paroi {

    /** Un trou : sa forme et sa première colonne dans le mur. */
    public record Trou(Forme forme, int colonne) {
    }

    /** Une place du mur : sa colonne et comment y passer. */
    public record Place(int colonne, Posture posture) {
    }

    private final int largeur;
    private final Cellule[][] cases;
    private final List<Trou> trous;
    private final List<Place> places;

    Paroi(int largeur, List<Trou> trous) {
        this.largeur = largeur;
        this.cases = new Cellule[largeur][Forme.RANGS];
        for (Cellule[] col : cases) {
            java.util.Arrays.fill(col, Cellule.PLEIN);
        }
        this.trous = List.copyOf(trous);
        List<Place> pl = new ArrayList<>();
        for (Trou t : trous) {
            Forme f = t.forme();
            if (t.colonne() < 1 || t.colonne() + f.largeur() > largeur - 1) {
                throw new IllegalArgumentException("trou hors du plateau : " + f.id() + " en " + t.colonne());
            }
            for (int c = 0; c < f.largeur(); c++) {
                for (int r = 0; r < Forme.RANGS; r++) {
                    cases[t.colonne() + c][r] = f.cellule(c, r);
                }
            }
            for (Forme.Place p : f.places()) {
                pl.add(new Place(t.colonne() + p.colonne(), p.posture()));
            }
        }
        pl.sort(java.util.Comparator.comparingInt(Place::colonne));
        this.places = List.copyOf(pl);
    }

    public int largeur() {
        return largeur;
    }

    /** La case de cette colonne et de ce rang (0 : au ras du sol) ; hors du mur : rien (vide). */
    public Cellule cellule(int colonne, int rang) {
        if (colonne < 0 || colonne >= largeur || rang < 0 || rang >= Forme.RANGS) {
            return Cellule.VIDE;
        }
        return cases[colonne][rang];
    }

    public List<Trou> trous() {
        return trous;
    }

    public List<Place> places() {
        return places;
    }

    /** Cette case est-elle du cadre du mur (les deux colonnes du bord, la rangée du haut) ? */
    public boolean cadre(int colonne, int rang) {
        return colonne == 0 || colonne == largeur - 1 || rang == Forme.RANGS - 1;
    }

    /** Le trou qui occupe cette colonne, ou null. */
    public @org.jetbrains.annotations.Nullable Trou trouEn(int colonne) {
        for (Trou t : trous) {
            if (colonne >= t.colonne() && colonne < t.colonne() + t.forme().largeur()) {
                return t;
            }
        }
        return null;
    }

    /**
     * Le tour d'un trou : une case pleine (hors du cadre) qui touche, même en biais, une case du trou est peinte de la
     * couleur de sa posture (vert debout, jaune accroupi, bleu en sautant), pour qu'on lise la forme de loin. null :
     * une case du mur ordinaire.
     */
    public @org.jetbrains.annotations.Nullable Posture lisere(int colonne, int rang) {
        if (cellule(colonne, rang) != Cellule.PLEIN || cadre(colonne, rang)) {
            return null;
        }
        for (int dc = -1; dc <= 1; dc++) {
            for (int dr = -1; dr <= 1; dr++) {
                int c = colonne + dc;
                int r = rang + dr;
                if ((dc == 0 && dr == 0) || c < 0 || c >= largeur || r < 0 || r >= Forme.RANGS
                        || cellule(c, r) == Cellule.PLEIN) {
                    continue;
                }
                for (Place p : places) {
                    if (p.colonne() == c) {
                        return p.posture();
                    }
                }
                Trou t = trouEn(c);
                if (t != null && !t.forme().postures().isEmpty()) {
                    return t.forme().postures().getFirst();
                }
            }
        }
        return null;
    }

    /** Les noms des formes, sans doublon, en capitales (« LE CŒUR · L'ÉTOILE ») : écrits en haut du mur. */
    public String enseigne() {
        List<String> n = new ArrayList<>();
        for (Trou t : trous) {
            String s = t.forme().nom().toUpperCase(java.util.Locale.FRENCH);
            if (!n.contains(s)) {
                n.add(s);
            }
        }
        return String.join(" · ", n);
    }

    /** Le mur demande-t-il de sauter quelque part (il va alors moins vite) ? */
    public boolean aSauter() {
        return places.stream().anyMatch(p -> p.posture() == Posture.SAUT);
    }

    /** Les postures demandées, dans l'ordre debout, accroupi, en sautant. */
    public List<Posture> postures() {
        return places.stream().map(Place::posture).distinct().sorted().toList();
    }

    /** « l'étoile, le bonhomme ». */
    public String noms() {
        List<String> n = new ArrayList<>();
        for (Trou t : trous) {
            n.add(t.forme().nom());
        }
        return String.join(", ", n);
    }

    // ════════════════════════════════════════════════════════════
    //  Le tirage d'un mur
    // ════════════════════════════════════════════════════════════

    /**
     * Un mur au hasard avec exactement {@code voulues} places (ou toute la largeur du plateau si on en demande plus),
     * en formes permises à cette vague. Les formes sont séparées d'au moins une colonne pleine.
     *
     * @param largeur largeur du mur (plateau + une colonne de chaque côté)
     */
    public static Paroi tirer(SplittableRandom rng, int largeur, int voulues, int vague) {
        int utile = largeur - 2;
        int cible = Math.max(1, Math.min(voulues, utile));
        for (int essai = 0; essai < 30; essai++) {
            List<Forme> choix = choisir(rng, utile, cible, vague);
            if (choix != null) {
                return poser(rng, largeur, choix);
            }
        }
        // repli sûr : une seule grande ouverture
        return poser(rng, largeur, List.of(Forme.ouverture(cible)));
    }

    /** Le mur d'une seule forme, au milieu (entraînement : on visite les formes une à une). */
    public static Paroi seule(int largeur, Forme f) {
        int col = Math.max(1, (largeur - f.largeur()) / 2);
        return new Paroi(largeur, List.of(new Trou(f, col)));
    }

    /** Des formes qui font juste {@code cible} places et tiennent dans {@code utile} colonnes (null si raté). */
    private static List<Forme> choisir(SplittableRandom rng, int utile, int cible, int vague) {
        List<Forme> out = new ArrayList<>();
        int reste = cible;
        int largeurPrise = -1; // une colonne pleine entre deux formes
        boolean saut = false;
        while (reste > 0) {
            List<Forme> ok = new ArrayList<>();
            int total = 0;
            for (Forme f : Forme.CATALOGUE) {
                if (f.vagueMin() > vague || f.capacite() > reste || largeurPrise + 1 + f.largeur() > utile) {
                    continue;
                }
                if (saut && f.postures().contains(Posture.SAUT)) {
                    continue; // une seule forme à sauter par mur
                }
                if (out.contains(f) && rng.nextInt(3) != 0) {
                    continue; // on évite de répéter la même forme
                }
                ok.add(f);
                total += f.poids();
            }
            // nombreux : une grande ouverture de temps en temps (pas besoin de remplir avec des petits trous)
            int place = utile - (largeurPrise + 1);
            if (reste >= 3 && place >= Math.min(reste, 6) && (ok.isEmpty() || rng.nextInt(4) == 0)) {
                int n = Math.min(reste, Math.min(6, place));
                if (n >= 2) {
                    Forme o = Forme.ouverture(n);
                    out.add(o);
                    largeurPrise += 1 + o.largeur();
                    reste -= n;
                    continue;
                }
            }
            if (ok.isEmpty()) {
                // plus de forme qui tient : une ouverture pour finir, si elle tient
                if (place >= reste) {
                    Forme o = Forme.ouverture(reste);
                    out.add(o);
                    return out;
                }
                return null;
            }
            int t = rng.nextInt(total);
            Forme pick = ok.getLast();
            for (Forme f : ok) {
                t -= f.poids();
                if (t < 0) {
                    pick = f;
                    break;
                }
            }
            out.add(pick);
            saut |= pick.postures().contains(Posture.SAUT);
            largeurPrise += 1 + pick.largeur();
            reste -= pick.capacite();
        }
        Collections.shuffle(out, new java.util.Random(rng.nextLong()));
        return out;
    }

    /** Pose les formes de gauche à droite, avec les colonnes en trop réparties au hasard entre elles. */
    private static Paroi poser(SplittableRandom rng, int largeur, List<Forme> formes) {
        int utile = largeur - 2;
        int prise = formes.size() - 1;
        for (Forme f : formes) {
            prise += f.largeur();
        }
        int libre = Math.max(0, utile - prise);
        int[] ecarts = new int[formes.size() + 1];
        for (int i = 0; i < libre; i++) {
            ecarts[rng.nextInt(ecarts.length)]++;
        }
        List<Trou> trous = new ArrayList<>();
        int col = 1 + ecarts[0];
        for (int i = 0; i < formes.size(); i++) {
            Forme f = formes.get(i);
            trous.add(new Trou(f, col));
            col += f.largeur() + 1 + ecarts[i + 1];
        }
        return new Paroi(largeur, trous);
    }
}
