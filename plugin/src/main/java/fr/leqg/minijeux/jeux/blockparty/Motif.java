package fr.leqg.minijeux.jeux.blockparty;

/**
 * Les dessins de la piste (logique pure) : un nouveau à chaque manche, jamais deux fois le même de suite. Le nom est
 * affiché pendant la danse (« ♪ Manche 4 · La spirale ♪ »).
 */
public enum Motif {

    /** Des carrés de couleur au hasard (3 × 3 au début, de plus en plus petits). */
    CASES("Les carrés", false),
    /** Des bandes droites. */
    RAYURES("Les rayures", false),
    /** Des bandes en biais. */
    DIAGONALES("Les diagonales", false),
    /** Un damier aux couleurs qui tournent. */
    DAMIER("Le damier", false),
    /** Des anneaux autour du centre. */
    CERCLES("La cible", false),
    /** Des bras qui tournent autour du centre. */
    SPIRALE("La spirale", false),
    /** Des losanges l'un dans l'autre. */
    LOSANGES("Les losanges", false),
    /** Des parts de gâteau autour du centre. */
    SOLEIL("Le soleil", false),
    /** Des vagues. */
    VAGUES("Les vagues", false),
    /** Des taches de toutes les tailles (une mosaïque). */
    MOSAIQUE("La mosaïque", false),
    /** Un grand cœur en pixels. */
    COEUR("Le cœur", true),
    /** Une grande étoile en pixels. */
    ETOILE("L'étoile", true),
    /** Une note de musique en pixels. */
    NOTE("La note de musique", true),
    /** Un grand sourire en pixels. */
    SOURIRE("Le sourire", true),
    /** « QG » ou « LEQG » écrit en grand. */
    LOGO("Le logo du QG", true);

    private final String nom;
    private final boolean dessin;

    Motif(String nom, boolean dessin) {
        this.nom = nom;
        this.dessin = dessin;
    }

    /** « La spirale ». */
    public String nom() {
        return nom;
    }

    /** Un dessin en pixels sur un fond de carrés (cœur, étoile…). */
    public boolean dessin() {
        return dessin;
    }
}
