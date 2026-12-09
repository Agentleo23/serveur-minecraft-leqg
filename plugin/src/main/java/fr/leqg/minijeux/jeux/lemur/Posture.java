package fr.leqg.minijeux.jeux.lemur;

/**
 * Comment passer dans une place d'un trou : debout (rien à faire), accroupi (Maj enfoncée : le haut du trou est bas),
 * ou en sautant (une demi-dalle en bas du trou : il faut sauter quand le mur passe). La couleur de l'aperçu au sol.
 */
public enum Posture {

    DEBOUT("debout", "lime_concrete", "<green>", "Reste debout dans le trou"),
    ACCROUPI("accroupi", "yellow_concrete", "<yellow>", "Accroupis-toi (Maj) dans le trou"),
    SAUT("en sautant", "light_blue_concrete", "<aqua>", "Saute quand « Saute ! » s'affiche");

    private final String nom;
    private final String sol;
    private final String couleur;
    private final String conseil;

    Posture(String nom, String sol, String couleur, String conseil) {
        this.nom = nom;
        this.sol = sol;
        this.couleur = couleur;
        this.conseil = conseil;
    }

    /** « debout », « accroupi », « en sautant ». */
    public String nom() {
        return nom;
    }

    /** Le bloc de l'aperçu au sol (« lime_concrete »). */
    public String sol() {
        return sol;
    }

    /** La couleur MiniMessage (« &lt;green&gt; »). */
    public String couleur() {
        return couleur;
    }

    /** « Accroupis-toi (Maj) dans le trou ». */
    public String conseil() {
        return conseil;
    }
}
