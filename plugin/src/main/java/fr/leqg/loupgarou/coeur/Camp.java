package fr.leqg.loupgarou.coeur;

/** Le camp d'un habitant (le camp « effectif » peut changer en cours de partie dès la 2.4.1 : infection…). */
public enum Camp {
    VILLAGE("le village"),
    LOUPS("les loups");

    private final String nom;

    Camp(String nom) {
        this.nom = nom;
    }

    /** « le village », « les loups ». */
    public String nom() {
        return nom;
    }
}
