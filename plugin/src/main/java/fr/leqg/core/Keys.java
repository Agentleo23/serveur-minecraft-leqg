package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Clés de PersistentDataContainer partagées. Les modules créent leurs propres clés avec {@link #of(String)}.
 *
 * <p>Règle : TOUT objet spécial créé par LEQG (le talkie-walkie...) porte {@link #CUSTOM_ITEM} = 1, pour qu'il ne
 * soit jamais pris pour un objet ordinaire (ingrédient d'une recette vanilla...).</p>
 */
public final class Keys {

    /** Marqueur d'objet spécial LEQG (byte 1). */
    public static final NamespacedKey CUSTOM_ITEM = of("custom");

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
