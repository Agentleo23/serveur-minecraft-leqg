package fr.leqg.loupgarou;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Un menu coffre du Loup-Garou (création de la partie). Tous les clics et glissés y sont annulés par le module : rien
 * n'en sort ni n'y entre ; un clic gauche ou droit sur un bouton lance son action au tick suivant, puis le menu est
 * redessiné.
 */
final class MenuLG implements InventoryHolder {

    /** Action d'un bouton (droit = clic droit). */
    interface Action {
        void run(Player p, boolean droit);
    }

    private final Inventory inventory;
    private final Consumer<MenuLG> dessin;
    private final Map<Integer, Action> actions = new HashMap<>();

    MenuLG(int lignes, String titre, Consumer<MenuLG> dessin) {
        this.inventory = Bukkit.createInventory(this, lignes * 9, Msg.mm(titre));
        this.dessin = dessin;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    void dessiner() {
        actions.clear();
        ItemStack vitre = bouton(Material.BLACK_STAINED_GLASS_PANE, " ");
        vitre.editMeta(m -> m.setHideTooltip(true));
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, vitre);
        }
        dessin.accept(this);
    }

    void ouvrir(Player p) {
        dessiner();
        p.openInventory(inventory);
    }

    void poser(int slot, ItemStack item, Action action) {
        inventory.setItem(slot, item);
        if (action != null) {
            actions.put(slot, action);
        }
    }

    void clic(Player p, int slot, boolean droit) {
        Action a = actions.get(slot);
        if (a != null) {
            a.run(p, droit);
        }
    }

    static ItemStack bouton(Material m, String nom, String... lignes) {
        ItemStack item = ItemStack.of(m);
        item.editMeta(meta -> {
            meta.itemName(Msg.mm("<!i>" + nom));
            List<Component> lore = new ArrayList<>();
            for (String l : lignes) {
                lore.add(Msg.mm("<!i>" + l));
            }
            meta.lore(lore);
        });
        return item;
    }
}
