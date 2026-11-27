package fr.leqg.progression;

import org.bukkit.Material;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ce que le Cœur ne prend JAMAIS dans l'inventaire d'un joueur (logique pure, testée) :
 * <ul>
 *   <li>un objet enchanté ou renommé à l'enclume (un outil chéri, une épée nommée…) ;</li>
 *   <li>un objet précieux (pommes dorées, carottes dorées, totem…) pour une ligne « au choix »
 *       (tag ou nourriture) : il n'est offert que si l'offrande le réclame nommément.</li>
 * </ul>
 * Sans ces règles, le bouton « Déposer » d'une offrande « Nourriture (au choix) » avalait par
 * exemple les carottes dorées que le Rite de la Forge venait d'offrir.
 */
final class DepositRules {

    /** Objets précieux qu'une ligne générique (tag, « @nourriture ») ne prend pas. */
    static final Set<Material> PRECIOUS = EnumSet.of(Material.ENCHANTED_GOLDEN_APPLE, Material.GOLDEN_APPLE,
            Material.GOLDEN_CARROT, Material.TOTEM_OF_UNDYING, Material.NETHER_STAR, Material.DRAGON_EGG,
            Material.ELYTRA, Material.HEART_OF_THE_SEA, Material.ENCHANTED_BOOK);

    private DepositRules() {
    }

    /**
     * @param genericLine true si la ligne accepte plusieurs objets (tag, nourriture au choix),
     *                    false si elle réclame exactement ce matériau
     * @return true si l'objet doit rester dans l'inventaire
     */
    static boolean keeps(Material type, boolean enchanted, boolean renamed, boolean genericLine) {
        if (enchanted || renamed) {
            return true;
        }
        return genericLine && PRECIOUS.contains(type);
    }
}
