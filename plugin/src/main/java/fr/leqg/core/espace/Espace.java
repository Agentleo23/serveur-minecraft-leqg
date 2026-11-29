package fr.leqg.core.espace;

/**
 * Les deux « espaces » du serveur : la survie (le monde principal, son Nether, son End, et tout monde inconnu) et les
 * mini-jeux (le salon et les arènes, mondes de clé {@code leqg:…}). Rien ne passe d'un espace à l'autre sans le coffre
 * de survie ({@link Passage}).
 */
public enum Espace {
    SURVIE("la survie", "de la survie"),
    MINIJEUX("les mini-jeux", "des mini-jeux");

    private final String texte;
    private final String texteDe;

    Espace(String texte, String texteDe) {
        this.texte = texte;
        this.texteDe = texteDe;
    }

    /** « la survie », « les mini-jeux » (pour les messages). */
    public String texte() {
        return texte;
    }

    /** Après « de » : « de la survie », « des mini-jeux » (jamais « de les mini-jeux »). */
    public String texteDe() {
        return texteDe;
    }
}
