package fr.leqg.minijeux.jeux.blockparty;

/**
 * La matière des carrés de la piste pour une manche (logique pure) : du béton (lisse et franc), de la laine (douce, un
 * peu plus terne) ou, plus tard dans la partie, de la terre cuite (des couleurs passées, plus difficiles à reconnaître).
 */
public enum Matiere {

    BETON("concrete", "béton"),
    LAINE("wool", "laine"),
    TERRE_CUITE("terracotta", "terre cuite");

    private final String suffixe;
    private final String nom;

    Matiere(String suffixe, String nom) {
        this.suffixe = suffixe;
        this.nom = nom;
    }

    /** « concrete » : la fin de l'identifiant des blocs (« red_concrete »). */
    public String suffixe() {
        return suffixe;
    }

    /** « terre cuite ». */
    public String nom() {
        return nom;
    }
}
