package fr.leqg.progression;

import org.bukkit.Material;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ce que le Cœur ne prend JAMAIS dans l'inventaire d'un joueur (logique pure, testée) :
 * <ul>
 *   <li>un objet usé, enchanté ou renommé à l'enclume (la pioche avec laquelle on mine, une épée nommée…) :
 *       règle du noyau ({@code ItemSpec.isPersonal}), rappelée ici pour expliquer au joueur pourquoi ;</li>
 *   <li>un objet spécial LEQG (talkie-walkie, page d'Aldric, récompense nommée…) ;</li>
 *   <li>un objet précieux (pommes dorées, carottes dorées, totem…) pour une ligne « au choix »
 *       (tag ou nourriture) : il n'est offert que si l'offrande le réclame nommément ;</li>
 *   <li>avec le bouton « Déposer », l'équipement tenu en main secondaire (bouclier, totem, boussole…) : seul un clic
 *       sur sa ligne l'offre ({@link #depositAllTakesOffHand}).</li>
 * </ul>
 * Sans ces règles, le bouton « Déposer » d'une offrande « Nourriture (au choix) » avalait par
 * exemple les carottes dorées que le Rite de la Forge venait d'offrir.
 */
final class DepositRules {

    /** Ce que le Cœur fait d'un objet qui correspond (par son type) à une ligne de l'offrande. */
    enum Verdict {
        /** pris */
        TAKE("pris", "pris"),
        /** spécial LEQG : jamais offert */
        SPECIAL("spécial LEQG", "spéciaux LEQG"),
        /** renommé à l'enclume */
        RENAMED("renommé", "renommés"),
        /** enchanté */
        ENCHANTED("enchanté", "enchantés"),
        /** usé (durabilité entamée) */
        WORN("usé", "usés"),
        /** précieux, sur une ligne « au choix » */
        PRECIOUS("précieux", "précieux"),
        /** refusé par une autre règle du noyau */
        OTHER("refusé", "refusés");

        private final String one;
        private final String many;

        Verdict(String one, String many) {
            this.one = one;
            this.many = many;
        }

        /** « 1 usé », « 3 enchantés »… */
        String label(int n) {
            return n + " " + (n >= 2 ? many : one);
        }
    }

    /** Objets précieux qu'une ligne générique (tag, « @nourriture ») ne prend pas. */
    static final Set<Material> PRECIOUS = EnumSet.of(Material.ENCHANTED_GOLDEN_APPLE, Material.GOLDEN_APPLE,
            Material.GOLDEN_CARROT, Material.TOTEM_OF_UNDYING, Material.NETHER_STAR, Material.DRAGON_EGG,
            Material.ELYTRA, Material.HEART_OF_THE_SEA, Material.ENCHANTED_BOOK);

    /**
     * Objets qu'on n'obtient jamais neufs en survie (toujours usés : le trident lâché par un noyé) : une ligne
     * qui les réclame nommément serait impossible à remplir, puisque le Cœur ne prend pas les objets usés.
     */
    static final Set<Material> NEVER_FRESH = EnumSet.of(Material.TRIDENT);

    /**
     * Objets qui s'empilent mais qu'on tient en main secondaire pour s'en servir (boussole, horloge, carte) : comme
     * un bouclier, un totem ou un outil, c'est de l'équipement, que le bouton « Déposer » laisse dans cette main.
     */
    static final Set<Material> HELD_INSTRUMENTS = EnumSet.of(Material.COMPASS, Material.RECOVERY_COMPASS,
            Material.CLOCK, Material.MAP, Material.FILLED_MAP);

    private DepositRules() {
    }

    /**
     * @param special     objet spécial LEQG
     * @param damaged     durabilité entamée
     * @param genericLine true si la ligne accepte plusieurs objets (tag, nourriture au choix),
     *                    false si elle réclame exactement ce matériau
     */
    static Verdict verdict(Material type, boolean special, boolean damaged, boolean enchanted, boolean renamed,
                           boolean genericLine) {
        if (special) {
            return Verdict.SPECIAL;
        }
        if (renamed) {
            return Verdict.RENAMED;
        }
        if (enchanted) {
            return Verdict.ENCHANTED;
        }
        if (damaged) {
            return Verdict.WORN;
        }
        return genericLine && PRECIOUS.contains(type) ? Verdict.PRECIOUS : Verdict.TAKE;
    }

    /**
     * true si le bouton « Déposer » (toute l'offrande d'un coup) peut prendre ce que le joueur tient en main
     * secondaire : seulement une pile de choses qu'on use (torches, nourriture, flèches…), jamais l'équipement qu'il
     * y tient pour s'en servir (bouclier, totem, outil, boussole, carte, talkie…). Un clic sur la ligne de l'objet
     * dans le menu, lui, le prend aussi dans la main secondaire.
     *
     * @param maxStackSize taille maximale d'une pile de cet objet (1 = il ne s'empile pas)
     */
    static boolean depositAllTakesOffHand(Material type, int maxStackSize) {
        return maxStackSize > 1 && !HELD_INSTRUMENTS.contains(type);
    }

    /**
     * @param genericLine true si la ligne accepte plusieurs objets (tag, nourriture au choix),
     *                    false si elle réclame exactement ce matériau
     * @return true si l'objet doit rester dans l'inventaire
     */
    static boolean keeps(Material type, boolean enchanted, boolean renamed, boolean genericLine) {
        return verdict(type, false, false, enchanted, renamed, genericLine) != Verdict.TAKE;
    }

    /**
     * Pourquoi une ligne d'offrande ne pourrait jamais être remplie avec des objets ordinaires, ou null si elle
     * le peut. {@code members} = les objets acceptés par la ligne (le matériau lui-même, ou les objets du tag).
     */
    static String impossibleReason(List<Material> members, boolean genericLine) {
        if (members.isEmpty()) {
            return "aucun objet ne correspond";
        }
        boolean anyFresh = false;
        for (Material m : members) {
            if (!NEVER_FRESH.contains(m) && verdict(m, false, false, false, false, genericLine) == Verdict.TAKE) {
                anyFresh = true;
                break;
            }
        }
        if (anyFresh) {
            return null;
        }
        if (genericLine) {
            return "tous ses objets sont des trésors que le Cœur garde aux joueurs sur une ligne « au choix » "
                    + "(demande-les nommément)";
        }
        return "on ne trouve jamais cet objet neuf en survie, et le Cœur ne prend pas les objets usés";
    }

    /** Compteur des objets gardés, par raison. */
    static final class Tally {
        private final Map<Verdict, Integer> counts = new EnumMap<>(Verdict.class);

        void add(Verdict v, int n) {
            if (v != Verdict.TAKE && n > 0) {
                counts.merge(v, n, Integer::sum);
            }
        }

        void addAll(Tally other) {
            other.counts.forEach(this::add);
        }

        int total() {
            int t = 0;
            for (int n : counts.values()) {
                t += n;
            }
            return t;
        }

        boolean isEmpty() {
            return counts.isEmpty();
        }

        /** « 2 usés, 1 enchanté » (vide si rien n'a été gardé). */
        String describe() {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Verdict, Integer> e : counts.entrySet()) {
                if (!sb.isEmpty()) {
                    sb.append(", ");
                }
                sb.append(e.getKey().label(e.getValue()));
            }
            return sb.toString();
        }
    }
}
