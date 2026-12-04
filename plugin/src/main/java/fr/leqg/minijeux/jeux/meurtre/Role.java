package fr.leqg.minijeux.jeux.meurtre;

/** Les rôles du Meurtre au QG (secrets jusqu'à la fin de la partie). */
public enum Role {

    MEURTRIER("meurtrier", "Meurtrier", "le meurtrier", "red"),
    DETECTIVE("detective", "Détective", "le détective", "aqua"),
    INNOCENT("innocent", "Innocent", "innocent", "green");

    private final String cle;
    private final String nom;
    private final String article;
    private final String couleur;

    Role(String cle, String nom, String article, String couleur) {
        this.cle = cle;
        this.nom = nom;
        this.article = article;
        this.couleur = couleur;
    }

    /** La clé des stats ({@code mj.meurtre.role.<clé>}). */
    public String cle() {
        return cle;
    }

    /** « Meurtrier ». */
    public String nom() {
        return nom;
    }

    /** « le meurtrier », « innocent » (après « Tu étais »). */
    public String article() {
        return article;
    }

    /** La couleur MiniMessage du rôle. */
    public String couleur() {
        return couleur;
    }

    /** Du côté des innocents (détective compris). */
    public boolean innocent() {
        return this != MEURTRIER;
    }
}
