package fr.leqg.minijeux.jeux.defense;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * La boutique de la Défense du QG (logique pure, testée) : les articles, leurs prix, ce qu'il faut pour les acheter (une
 * salle ouverte, ne pas l'avoir déjà) et l'équipement que chacun garde d'une vague à l'autre.
 */
public final class Boutique {

    private Boutique() {
    }

    /** Ce qu'apporte une salle ouverte. */
    public enum Bonus {
        AUCUN("", "", ""),
        ARMURERIE("l'Armurerie", "les armes et l'armure en diamant, Tranchant III", "Armes et armure en diamant"),
        INFIRMERIE("l'Infirmerie", "un coin qui soigne, la trousse de secours et la régénération",
                "Soins, trousse, régénération"),
        RESERVE("la Réserve", "un ravitaillement à chaque répit et des planches reclouées deux fois plus vite",
                "Ravitaillement, clous deux fois plus vite");

        private final String nom;
        private final String apporte;
        private final String court;

        Bonus(String nom, String apporte, String court) {
            this.nom = nom;
            this.apporte = apporte;
            this.court = court;
        }

        /** Ce que la salle apporte, en quelques mots (le panneau de la porte). */
        public String court() {
            return court;
        }

        /** « l'Armurerie ». */
        public String nom() {
            return nom;
        }

        /** Ce que la salle apporte, pour la porte (« les armes et l'armure en diamant… »). */
        public String apporte() {
            return apporte;
        }
    }

    public enum Rayon {
        ARMES("Armes", Material.IRON_SWORD),
        ARMURES("Armures", Material.IRON_CHESTPLATE),
        SOINS("Soins", Material.GOLDEN_APPLE),
        AMELIORATIONS("Améliorations", Material.ENCHANTED_BOOK),
        QG("Pour le QG", Material.BEACON);

        private final String nom;
        private final Material icone;

        Rayon(String nom, Material icone) {
            this.nom = nom;
            this.icone = icone;
        }

        public String nom() {
            return nom;
        }

        public Material icone() {
            return icone;
        }
    }

    /** Un article : son rayon, son nom, son prix, ce qu'il demande. */
    public enum Article {
        EPEE_FER(Rayon.ARMES, "Épée en fer", 200, Material.IRON_SWORD, Bonus.AUCUN, "Plus de dégâts que l'épée en pierre."),
        EPEE_DIAMANT(Rayon.ARMES, "Épée en diamant", 600, Material.DIAMOND_SWORD, Bonus.ARMURERIE, "La meilleure épée."),
        HACHE(Rayon.ARMES, "Hache en fer", 300, Material.IRON_AXE, Bonus.AUCUN, "Lente, mais elle cogne fort."),
        ARC(Rayon.ARMES, "Arc", 150, Material.BOW, Bonus.AUCUN, "Avec 16 flèches. Tire par les fenêtres !"),
        FLECHES(Rayon.ARMES, "16 flèches", 40, Material.ARROW, Bonus.AUCUN, "Pour ton arc."),

        ARMURE_MAILLE(Rayon.ARMURES, "Armure de mailles", 200, Material.CHAINMAIL_CHESTPLATE, Bonus.AUCUN,
                "Les quatre pièces."),
        ARMURE_FER(Rayon.ARMURES, "Armure de fer", 450, Material.IRON_CHESTPLATE, Bonus.AUCUN, "Les quatre pièces."),
        ARMURE_DIAMANT(Rayon.ARMURES, "Armure de diamant", 1000, Material.DIAMOND_CHESTPLATE, Bonus.ARMURERIE,
                "Les quatre pièces."),

        POMME(Rayon.SOINS, "Pomme dorée", 100, Material.GOLDEN_APPLE, Bonus.AUCUN, "Soigne vite et protège un peu."),
        POTION_SOIN(Rayon.SOINS, "Potion de soin", 75, Material.SPLASH_POTION, Bonus.AUCUN,
                "À lancer : soigne aussi les copains autour."),
        REGENERATION(Rayon.SOINS, "Potion de régénération", 120, Material.POTION, Bonus.INFIRMERIE,
                "Te soigne pendant 30 secondes."),
        TROUSSE(Rayon.SOINS, "Trousse de secours", 350, Material.TOTEM_OF_UNDYING, Bonus.INFIRMERIE,
                "À terre, tu te relèves tout seul au bout de 3 secondes. Une seule à la fois."),

        TRANCHANT_1(Rayon.AMELIORATIONS, "Tranchant I", 150, Material.ENCHANTED_BOOK, Bonus.AUCUN, "Sur tes armes."),
        TRANCHANT_2(Rayon.AMELIORATIONS, "Tranchant II", 300, Material.ENCHANTED_BOOK, Bonus.AUCUN, "Sur tes armes."),
        TRANCHANT_3(Rayon.AMELIORATIONS, "Tranchant III", 500, Material.ENCHANTED_BOOK, Bonus.ARMURERIE, "Sur tes armes."),
        PROTECTION_1(Rayon.AMELIORATIONS, "Protection I", 250, Material.ENCHANTED_BOOK, Bonus.AUCUN, "Sur ton armure."),
        PROTECTION_2(Rayon.AMELIORATIONS, "Protection II", 500, Material.ENCHANTED_BOOK, Bonus.AUCUN, "Sur ton armure."),
        PUISSANCE(Rayon.AMELIORATIONS, "Puissance II", 250, Material.ENCHANTED_BOOK, Bonus.AUCUN, "Sur ton arc."),

        BARRICADES(Rayon.QG, "Reclouer toutes les barricades", 200, Material.OAK_PLANKS, Bonus.AUCUN,
                "Toutes les planches du QG reviennent d'un coup."),
        COEUR(Rayon.QG, "Soigner le cœur du QG", 250, Material.BEACON, Bonus.AUCUN, "Rend 25 points de vie au cœur."),
        GOLEM(Rayon.QG, "Golem du QG", 600, Material.IRON_BLOCK, Bonus.AUCUN,
                "Un golem de fer se bat avec vous jusqu'à la fin de la vague suivante. Un seul à la fois.");

        private final Rayon rayon;
        private final String nom;
        private final int prix;
        private final Material icone;
        private final Bonus besoin;
        private final String description;

        Article(Rayon rayon, String nom, int prix, Material icone, Bonus besoin, String description) {
            this.rayon = rayon;
            this.nom = nom;
            this.prix = prix;
            this.icone = icone;
            this.besoin = besoin;
            this.description = description;
        }

        public Rayon rayon() {
            return rayon;
        }

        public String nom() {
            return nom;
        }

        public int prix() {
            return prix;
        }

        public Material icone() {
            return icone;
        }

        /** La salle qu'il faut avoir ouverte pour l'acheter (AUCUN : rien). */
        public Bonus besoin() {
            return besoin;
        }

        public String description() {
            return description;
        }
    }

    /** Les articles d'un rayon, dans l'ordre. */
    public static List<Article> rayon(Rayon r) {
        List<Article> out = new ArrayList<>();
        for (Article a : Article.values()) {
            if (a.rayon() == r) {
                out.add(a);
            }
        }
        return out;
    }

    public enum Verdict { OK, PAS_ASSEZ, DEJA, FERME, UN_SEUL, INUTILE }

    /**
     * L'équipement qu'un joueur garde toute la partie (il le retrouve après avoir été hors jeu) : épée 1 (pierre), 2
     * (fer), 3 (diamant) ; armure 1 (cuir), 2 (mailles), 3 (fer), 4 (diamant) ; enchantements ; trousse.
     */
    public static final class Equipement {
        int epee = 1;
        boolean hache;
        boolean arc;
        int armure = 1;
        int tranchant;
        int protection;
        boolean puissance;
        boolean trousse;

        public int epee() {
            return epee;
        }

        public boolean hache() {
            return hache;
        }

        public boolean arc() {
            return arc;
        }

        public int armure() {
            return armure;
        }

        public int tranchant() {
            return tranchant;
        }

        public int protection() {
            return protection;
        }

        public boolean puissance() {
            return puissance;
        }

        public boolean trousse() {
            return trousse;
        }

        /** La trousse a servi. */
        public void utiliserTrousse() {
            trousse = false;
        }

        /** Ce que l'achat change à l'équipement (les objets à donner sont l'affaire du jeu). */
        void appliquer(Article a) {
            switch (a) {
                case EPEE_FER -> epee = Math.max(epee, 2);
                case EPEE_DIAMANT -> epee = 3;
                case HACHE -> hache = true;
                case ARC -> arc = true;
                case ARMURE_MAILLE -> armure = Math.max(armure, 2);
                case ARMURE_FER -> armure = Math.max(armure, 3);
                case ARMURE_DIAMANT -> armure = 4;
                case TRANCHANT_1 -> tranchant = Math.max(tranchant, 1);
                case TRANCHANT_2 -> tranchant = Math.max(tranchant, 2);
                case TRANCHANT_3 -> tranchant = 3;
                case PROTECTION_1 -> protection = Math.max(protection, 1);
                case PROTECTION_2 -> protection = 2;
                case PUISSANCE -> puissance = true;
                case TROUSSE -> trousse = true;
                default -> {
                }
            }
        }
    }

    /**
     * Peut-il acheter cet article ?
     *
     * @param ouverts      les bonus des salles ouvertes
     * @param golemEnVie   un golem du QG se bat déjà
     * @param coeurPlein   le cœur du QG a toute sa vie
     * @param barricadesOk toutes les barricades sont entières
     */
    public static Verdict verdict(Article a, Equipement e, int argent, Set<Bonus> ouverts, boolean golemEnVie,
                                  boolean coeurPlein, boolean barricadesOk) {
        if (a.besoin() != Bonus.AUCUN && !ouverts.contains(a.besoin())) {
            return Verdict.FERME;
        }
        boolean deja = switch (a) {
            case EPEE_FER -> e.epee >= 2;
            case EPEE_DIAMANT -> e.epee >= 3;
            case HACHE -> e.hache;
            case ARC -> e.arc;
            case ARMURE_MAILLE -> e.armure >= 2;
            case ARMURE_FER -> e.armure >= 3;
            case ARMURE_DIAMANT -> e.armure >= 4;
            case TRANCHANT_1 -> e.tranchant >= 1;
            case TRANCHANT_2 -> e.tranchant >= 2;
            case TRANCHANT_3 -> e.tranchant >= 3;
            case PROTECTION_1 -> e.protection >= 1;
            case PROTECTION_2 -> e.protection >= 2;
            case PUISSANCE -> e.puissance;
            default -> false;
        };
        if (deja) {
            return Verdict.DEJA;
        }
        if ((a == Article.PUISSANCE || a == Article.FLECHES) && !e.arc) {
            return Verdict.INUTILE;
        }
        if ((a == Article.TROUSSE && e.trousse) || (a == Article.GOLEM && golemEnVie)) {
            return Verdict.UN_SEUL;
        }
        if ((a == Article.COEUR && coeurPlein) || (a == Article.BARRICADES && barricadesOk)) {
            return Verdict.INUTILE;
        }
        if (argent < a.prix()) {
            return Verdict.PAS_ASSEZ;
        }
        return Verdict.OK;
    }

    /** Achète (si le verdict est OK, l'équipement change) ; rend le verdict. */
    public static Verdict acheter(Article a, Equipement e, Bourse bourse, java.util.UUID id, Set<Bonus> ouverts,
                                  boolean golemEnVie, boolean coeurPlein, boolean barricadesOk) {
        Verdict v = verdict(a, e, bourse.argent(id), ouverts, golemEnVie, coeurPlein, barricadesOk);
        if (v != Verdict.OK || !bourse.payer(id, a.prix())) {
            return v == Verdict.OK ? Verdict.PAS_ASSEZ : v;
        }
        e.appliquer(a);
        return Verdict.OK;
    }
}
