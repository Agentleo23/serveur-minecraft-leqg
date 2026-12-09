package fr.leqg.minijeux.jeux.lemur;

import java.util.ArrayList;
import java.util.List;

/**
 * La forme d'un trou du mur (logique pure, testée) : un petit dessin en cases, la ligne du haut d'abord, la dernière
 * posée au ras du sol (« o » vide, « b » demi-dalle en bas, « t » demi-dalle en haut, « # » plein). Les places d'une
 * forme se trouvent toutes seules : une colonne où l'on tient debout (deux cases vides en bas), accroupi (vide en bas,
 * demi-dalle en haut au-dessus) ou en sautant (demi-dalle en bas, deux cases vides au-dessus).
 *
 * @param id       identifiant court (« etoile »), dans la console et les bancs
 * @param nom      nom affiché (« l'étoile »)
 * @param lignes   le dessin, ligne du haut d'abord (toutes de la même longueur, 6 lignes au plus)
 * @param vagueMin la forme n'apparaît pas avant cette vague (les débutants commencent debout)
 * @param poids    ses chances d'être tirée (les formes rigolotes plus souvent)
 */
public record Forme(String id, String nom, List<String> lignes, int vagueMin, int poids) {

    /** Hauteur du mur (cases). */
    public static final int RANGS = 6;

    public Forme {
        if (lignes.isEmpty() || lignes.size() > RANGS) {
            throw new IllegalArgumentException(id + " : de 1 à " + RANGS + " lignes");
        }
        int w = lignes.getFirst().length();
        for (String l : lignes) {
            if (l.length() != w || w == 0) {
                throw new IllegalArgumentException(id + " : lignes de longueurs différentes");
            }
        }
        lignes = List.copyOf(lignes);
    }

    public int largeur() {
        return lignes.getFirst().length();
    }

    public int hauteur() {
        return lignes.size();
    }

    /** La case de cette colonne et de ce rang (0 : au ras du sol) ; au-dessus du dessin : pleine. */
    public Cellule cellule(int colonne, int rang) {
        if (colonne < 0 || colonne >= largeur() || rang < 0 || rang >= lignes.size()) {
            return Cellule.PLEIN;
        }
        return Cellule.lire(lignes.get(lignes.size() - 1 - rang).charAt(colonne));
    }

    /** Une place dans la forme : sa colonne (depuis la gauche du dessin) et comment y passer. */
    public record Place(int colonne, Posture posture) {
    }

    /** Les places de la forme, de gauche à droite. */
    public List<Place> places() {
        List<Place> out = new ArrayList<>();
        for (int c = 0; c < largeur(); c++) {
            Posture p = posture(cellule(c, 0), cellule(c, 1), cellule(c, 2));
            if (p != null) {
                out.add(new Place(c, p));
            }
        }
        return out;
    }

    /** Comment on passe dans une colonne de ces trois cases (du sol vers le haut), ou null si on ne peut pas. */
    static Posture posture(Cellule r0, Cellule r1, Cellule r2) {
        if (r0 == Cellule.VIDE && r1 == Cellule.VIDE) {
            return Posture.DEBOUT;
        }
        if (r0 == Cellule.VIDE && r1 == Cellule.HAUT) {
            return Posture.ACCROUPI;
        }
        if (r0 == Cellule.BAS && r1 == Cellule.VIDE && r2 == Cellule.VIDE) {
            return Posture.SAUT;
        }
        return null;
    }

    /** Combien de joueurs y passent (une place par colonne). */
    public int capacite() {
        return places().size();
    }

    /** Le nom est-il féminin (« la porte », « l'étoile ») ? Pour accorder « passée ». */
    public boolean feminin() {
        return nom.startsWith("la ") || FEMININS_ELIDES.contains(id);
    }

    /** Les formes féminines dont le nom commence par « l' » (on ne peut pas le deviner de l'article). */
    private static final java.util.Set<String> FEMININS_ELIDES = java.util.Set.of("etoile");

    /** Les postures demandées par cette forme. */
    public List<Posture> postures() {
        return places().stream().map(Place::posture).distinct().toList();
    }

    // ════════════════════════════════════════════════════════════
    //  Le catalogue (dans l'ordre de l'entraînement : des plus simples aux plus dures)
    // ════════════════════════════════════════════════════════════

    public static final Forme BONHOMME = new Forme("bonhomme", "le bonhomme", List.of(
            "#o#",
            "ooo",
            "#o#"), 1, 6);
    public static final Forme PORTE = new Forme("porte", "la porte", List.of(
            "oo",
            "oo",
            "oo"), 1, 3);
    public static final Forme T = new Forme("t", "le T", List.of(
            "ooo",
            "#o#",
            "#o#",
            "#o#"), 1, 3);
    public static final Forme COEUR = new Forme("coeur", "le cœur", List.of(
            "#o#o#",
            "ooooo",
            "ooooo",
            "#ooo#",
            "##o##"), 1, 5);
    public static final Forme ETOILE = new Forme("etoile", "l'étoile", List.of(
            "##o##",
            "ooooo",
            "#ooo#",
            "#ooo#",
            "#o#o#"), 1, 5);
    public static final Forme U = new Forme("u", "le U", List.of(
            "o#o",
            "o#o",
            "o#o",
            "ooo"), 2, 3);
    public static final Forme H = new Forme("h", "le H", List.of(
            "o#o",
            "ooo",
            "o#o",
            "o#o"), 2, 3);
    public static final Forme L = new Forme("l", "le L", List.of(
            "o##",
            "o##",
            "o##",
            "ooo"), 2, 2);
    public static final Forme Y = new Forme("y", "le Y", List.of(
            "o#o",
            "#o#",
            "#o#",
            "#o#"), 2, 2);
    public static final Forme ECLAIR = new Forme("eclair", "l'éclair", List.of(
            "##oo",
            "#oo#",
            "#o##",
            "oo##",
            "#o##"), 2, 4);
    public static final Forme NICHE = new Forme("niche", "la niche", List.of(
            "t",
            "o"), 3, 3);
    public static final Forme TUNNEL = new Forme("tunnel", "le tunnel", List.of(
            "ttt",
            "ooo"), 3, 2);
    public static final Forme CHAT = new Forme("chat", "le chat", List.of(
            "o#o",
            "ttt",
            "ooo"), 3, 4);
    public static final Forme SAUTE_MOUTON = new Forme("saute-mouton", "le saute-mouton", List.of(
            "o",
            "o",
            "b"), 4, 3);
    public static final Forme HAIE = new Forme("haie", "la haie", List.of(
            "oo",
            "oo",
            "bb"), 4, 2);
    public static final Forme GRENOUILLE = new Forme("grenouille", "la grenouille", List.of(
            "o#o",
            "ooo",
            "ooo",
            "bbb"), 4, 3);
    public static final Forme QG = new Forme("qg", "le logo du QG", List.of(
            "#oo##ooo",
            "o##o#o##",
            "o##o#o#o",
            "o#oo#o#o",
            "#ooo#ooo"), 3, 4);

    /** Toutes les formes, dans l'ordre de l'entraînement. */
    public static final List<Forme> CATALOGUE = List.of(BONHOMME, PORTE, T, COEUR, ETOILE, U, H, L, Y, ECLAIR, NICHE,
            TUNNEL, CHAT, QG, SAUTE_MOUTON, HAIE, GRENOUILLE);

    /** La forme de cet identifiant, ou null. */
    public static Forme lire(String id) {
        for (Forme f : CATALOGUE) {
            if (f.id.equals(id)) {
                return f;
            }
        }
        return null;
    }

    /**
     * Une grande ouverture de {@code n} colonnes (deux cases de haut, une troisième au milieu) : pour donner beaucoup
     * de places d'un coup quand on est nombreux.
     */
    public static Forme ouverture(int n) {
        if (n < 1) {
            throw new IllegalArgumentException("au moins une colonne");
        }
        String haut = n >= 3 ? "#" + "o".repeat(n - 2) + "#" : "o".repeat(n);
        return new Forme("ouverture-" + n, n == 1 ? "la fente" : "la grande porte", List.of(haut, "o".repeat(n),
                "o".repeat(n)), 1, 0);
    }
}
