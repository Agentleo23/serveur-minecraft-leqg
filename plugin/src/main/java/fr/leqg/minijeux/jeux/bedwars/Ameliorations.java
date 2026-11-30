package fr.leqg.minijeux.jeux.bedwars;

import org.bukkit.Material;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Les améliorations d'une équipe, achetées en diamants à la table des améliorations (logique pure, testée). Elles
 * profitent à toute l'équipe et durent toute la partie.
 */
public final class Ameliorations {

    /** Une amélioration, ses niveaux et leur prix en diamants. */
    public enum Sorte {
        TRANCHANT("Épées aiguisées", Material.IRON_SWORD, List.of(4),
                "Tranchant I sur les épées et les haches de toute l'équipe."),
        PROTECTION("Armure renforcée", Material.IRON_CHESTPLATE, List.of(2, 4, 8, 16),
                "Protection sur l'armure de toute l'équipe (un niveau de plus à chaque achat)."),
        HATE("Mineur acharné", Material.GOLDEN_PICKAXE, List.of(2, 4),
                "Hâte pour toute l'équipe : on casse les blocs plus vite."),
        FORGE("Forge", Material.FURNACE, List.of(2, 4, 6, 8),
                "Le générateur de la base va plus vite (niveau 3 : il donne aussi des émeraudes)."),
        SOINS("Source de soins", Material.BEACON, List.of(1),
                "Régénération pour l'équipe tant qu'elle est sur son île.");

        private final String nom;
        private final Material icone;
        private final List<Integer> prix;
        private final String description;

        Sorte(String nom, Material icone, List<Integer> prix, String description) {
            this.nom = nom;
            this.icone = icone;
            this.prix = List.copyOf(prix);
            this.description = description;
        }

        public String nom() {
            return nom;
        }

        public Material icone() {
            return icone;
        }

        public String description() {
            return description;
        }

        public int niveauMax() {
            return prix.size();
        }

        /** Prix en diamants du niveau suivant {@code niveauActuel}, ou -1 s'il est déjà au plus haut. */
        public int prixSuivant(int niveauActuel) {
            return niveauActuel < 0 || niveauActuel >= prix.size() ? -1 : prix.get(niveauActuel);
        }
    }

    private final Map<Sorte, Integer> niveaux = new EnumMap<>(Sorte.class);

    public int niveau(Sorte s) {
        return niveaux.getOrDefault(s, 0);
    }

    /** Prix du prochain niveau, ou -1 au maximum. */
    public int prix(Sorte s) {
        return s.prixSuivant(niveau(s));
    }

    /**
     * Achète le niveau suivant si l'équipe le peut.
     *
     * @param diamants les diamants de l'acheteur
     * @return le nouveau niveau, 0 si c'est déjà le plus haut, -1 s'il manque des diamants
     */
    public int acheter(Sorte s, int diamants) {
        int p = prix(s);
        if (p < 0) {
            return 0;
        }
        if (diamants < p) {
            return -1;
        }
        int n = niveau(s) + 1;
        niveaux.put(s, n);
        return n;
    }

    /** Tranchant sur les épées et les haches (0 = aucun). */
    public int tranchant() {
        return niveau(Sorte.TRANCHANT);
    }

    /** Protection sur l'armure (0 = aucune). */
    public int protection() {
        return niveau(Sorte.PROTECTION);
    }

    /** Hâte (0 = aucune ; 1 = Hâte I…). */
    public int hate() {
        return niveau(Sorte.HATE);
    }

    public int forge() {
        return niveau(Sorte.FORGE);
    }

    public boolean soins() {
        return niveau(Sorte.SOINS) > 0;
    }

    /** Vitesse du générateur de la base selon la forge : ×1, ×1,5, ×2, ×2 (et des émeraudes), ×3. */
    public static double vitesseForge(int niveau) {
        return switch (niveau) {
            case 1 -> 1.5;
            case 2, 3 -> 2.0;
            case 4 -> 3.0;
            default -> 1.0;
        };
    }

    /** Le générateur de la base donne aussi des émeraudes (forge 3 et plus). */
    public static boolean emeraudesALaBase(int niveau) {
        return niveau >= 3;
    }
}
