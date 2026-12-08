package fr.leqg.minijeux.jeux.defense;

/**
 * Les monstres de la Défense du QG (logique pure) : leur nom, leur prime (les pièces gagnées par celui qui l'abat),
 * leurs points de vie, leurs dégâts, leur vitesse, le temps qu'il leur faut pour arracher une planche, leur taille.
 * Les boss sortent d'un antre comme les autres (annoncés dix secondes avant) et marchent jusqu'au QG : ils restent
 * assez petits pour passer une barricade ouverte (3 de haut) et une porte.
 *
 * @see Vagues
 */
public enum Monstre {

    ZOMBIE("zombie", "Zombie", "Zombies", 30, 20, 3, 0.23, 1600, 1.0, false),
    SQUELETTE("squelette", "Squelette", "Squelettes", 35, 20, 2, 0.25, 1800, 1.0, false),
    ARAIGNEE("araignee", "Araignée", "Araignées", 30, 16, 2, 0.30, 1400, 1.0, false),
    CREEPER("creeper", "Creeper", "Creepers", 40, 20, 0, 0.25, 2200, 1.0, false),
    COSTAUD("costaud", "Zombie costaud", "Zombies costauds", 60, 40, 5, 0.21, 900, 1.2, false),
    BRUTE("brute", "La Brute", "Brutes", 250, 160, 8, 0.24, 1500, 1.4, true),
    BOURREAU("bourreau", "Le Bourreau", "Bourreaux", 300, 200, 9, 0.30, 1500, 1.15, true),
    ROI("roi", "Le Roi Squelette", "Rois Squelettes", 500, 420, 11, 0.27, 1500, 1.4, true);

    private final String id;
    private final String nom;
    private final String pluriel;
    private final int prime;
    private final int vie;
    private final int degats;
    private final double vitesse;
    private final long casseMs;
    private final double taille;
    private final boolean boss;

    Monstre(String id, String nom, String pluriel, int prime, int vie, int degats, double vitesse, long casseMs,
            double taille, boolean boss) {
        this.id = id;
        this.nom = nom;
        this.pluriel = pluriel;
        this.prime = prime;
        this.vie = vie;
        this.degats = degats;
        this.vitesse = vitesse;
        this.casseMs = casseMs;
        this.taille = taille;
        this.boss = boss;
    }

    public String id() {
        return id;
    }

    /** « Zombie », « La Brute ». */
    public String nom() {
        return nom;
    }

    /** « Zombies ». */
    public String pluriel() {
        return pluriel;
    }

    /** Les pièces de celui qui l'abat. */
    public int prime() {
        return prime;
    }

    /** Points de vie à la première vague (avant la difficulté). */
    public int vie() {
        return vie;
    }

    /** Dégâts d'un coup (demi-cœurs) à la première vague ; 0 pour le creeper (il explose). */
    public int degats() {
        return degats;
    }

    public double vitesse() {
        return vitesse;
    }

    /** Le temps qu'il lui faut, au plus tôt, pour arracher une planche d'une barricade (ms ; voir {@link Vagues#casseMs}). */
    public long casseMs() {
        return casseMs;
    }

    /** Sa taille (1 : normale). */
    public double taille() {
        return taille;
    }

    public boolean boss() {
        return boss;
    }

    /** « La Brute » est au féminin (accords : « vaincue », « Elle arrive »). */
    public boolean feminin() {
        return this == BRUTE || this == ARAIGNEE;
    }

    /** Son nom au milieu d'une phrase : « la Brute », « le Roi Squelette », « Zombie ». */
    public String nomDansLaPhrase() {
        if (nom.startsWith("La ") || nom.startsWith("Le ")) {
            return Character.toLowerCase(nom.charAt(0)) + nom.substring(1);
        }
        return nom;
    }

    /** « La Brute est vaincue ! », « Le Bourreau est vaincu ! ». */
    public String vaincu() {
        return nom + " est " + (feminin() ? "vaincue" : "vaincu") + " !";
    }

    /** « Il » ou « Elle » (le boss qui arrive). */
    public String pronom() {
        return feminin() ? "Elle" : "Il";
    }

    /** Le temps entre deux coups au cœur du QG (ms) : un monstre ne le frappe pas plus souvent. */
    public static final long COUP_AU_COEUR_MS = 2000;

    /**
     * Les dégâts qu'il fait au cœur du QG à chaque coup (toutes les {@link #COUP_AU_COEUR_MS} ms) à la vague
     * {@code n} : 1 pour les monstres de base jusqu'à la 5e vague (2 ensuite), 3 pour un zombie costaud ou un boss
     * (au plus) : le cœur tient, le temps de revenir le défendre.
     */
    public int degatsAuCoeur(int n) {
        return switch (this) {
            case ZOMBIE, ARAIGNEE, SQUELETTE -> n <= 5 ? 1 : 2;
            case CREEPER -> 1;
            case COSTAUD, BRUTE, BOURREAU, ROI -> 3;
        };
    }

    /** La couleur de son nom (MiniMessage), lisible sur un fond sombre. */
    public String couleur() {
        return switch (this) {
            case BRUTE -> "<#ff5555>";
            case BOURREAU -> "<#d58bff>";
            case ROI -> "<gold>";
            default -> "<white>";
        };
    }
}
