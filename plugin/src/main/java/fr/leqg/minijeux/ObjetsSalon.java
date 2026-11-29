package fr.leqg.minijeux;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Les objets du salon : la boussole (choisir un jeu) et le lit (retour en survie). Ils ne valent rien ailleurs. */
final class ObjetsSalon {

    static final String MENU = "menu";
    static final String RETOUR = "retour";
    static final String QUITTER = "quitter";
    static final int CASE_MENU = 0;
    static final int CASE_RETOUR = 8;

    private ObjetsSalon() {
    }

    private static NamespacedKey key() {
        return Keys.of("minijeux_objet");
    }

    static ItemStack menu() {
        return objet(Material.COMPASS, "<aqua>🧭 Choisir un jeu</aqua> <gray>(clic droit)", MENU,
                "<gray>Ouvre la liste des mini-jeux.", "<dark_gray>/qg jeux");
    }

    static ItemStack retour() {
        return objet(Material.RED_BED, "<green>🛏 Retour en survie</green> <gray>(clic droit)", RETOUR,
                "<gray>Tu retrouves toutes tes affaires", "<gray>de survie, là où tu étais.", "<dark_gray>/survie");
    }

    static ItemStack quitter() {
        return objet(Material.OAK_DOOR, "<yellow>Retour au salon</yellow> <gray>(clic droit)", QUITTER,
                "<gray>Tu quittes la partie.", "<dark_gray>/qg quitter");
    }

    private static ItemStack objet(Material m, String name, String role, String... lore) {
        ItemStack it = ItemStack.of(m);
        it.editMeta(meta -> {
            meta.itemName(Msg.mm("<!i>" + name));
            List<net.kyori.adventure.text.Component> l = new ArrayList<>();
            for (String s : lore) {
                l.add(Msg.mm("<!i>" + s));
            }
            meta.lore(l);
            meta.getPersistentDataContainer().set(key(), PersistentDataType.STRING, role);
        });
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().build());
        Keys.markCustom(it);
        return it;
    }

    /** Le rôle d'un objet du salon, null pour tout autre objet. */
    static @Nullable String role(@Nullable ItemStack it) {
        if (it == null || it.isEmpty() || !it.hasItemMeta()) {
            return null;
        }
        return it.getPersistentDataContainer().get(key(), PersistentDataType.STRING);
    }

    /** Donne les objets du salon (inventaire vidé avant). */
    static void donner(Player p) {
        p.getInventory().clear();
        p.getInventory().setItem(CASE_MENU, menu());
        p.getInventory().setItem(CASE_RETOUR, retour());
        p.getInventory().setHeldItemSlot(CASE_MENU);
    }
}
