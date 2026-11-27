package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Clés de PersistentDataContainer partagées. Les modules créent leurs propres clés avec {@link #of(String)}.
 *
 * <p>Règle : TOUT objet spécial créé par LEQG (radio, journal, page perdue, récompense...) porte
 * {@link #CUSTOM_ITEM} = 1, pour qu'il ne soit jamais accepté comme offrande ou ingrédient.</p>
 */
public final class Keys {

    /** Marqueur d'objet spécial LEQG (byte 1). */
    public static final NamespacedKey CUSTOM_ITEM = of("custom");
    /** Marqueur d'entité gérée par LEQG (string = rôle, ex. "pnj:oracle", "affichage:coeur"). */
    public static final NamespacedKey ENTITY_ROLE = of("role");

    private Keys() {
    }

    public static NamespacedKey of(String key) {
        return new NamespacedKey(LeqgPlugin.get() != null ? LeqgPlugin.get() : fallbackPlugin(), key);
    }

    private static LeqgPlugin fallbackPlugin() {
        throw new IllegalStateException("LEQG n'est pas chargé");
    }

    /** Marque un objet comme spécial LEQG. */
    public static void markCustom(ItemStack item) {
        item.editPersistentDataContainer(pdc -> pdc.set(CUSTOM_ITEM, PersistentDataType.BYTE, (byte) 1));
    }

    public static boolean isCustom(ItemStack item) {
        return item != null && !item.isEmpty() && item.getPersistentDataContainer().has(CUSTOM_ITEM);
    }
}
