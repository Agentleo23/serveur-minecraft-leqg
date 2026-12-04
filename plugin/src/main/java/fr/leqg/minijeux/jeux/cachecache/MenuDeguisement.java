package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.core.Msg;
import fr.leqg.minijeux.jeu.MenuDeJeu;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Le menu des déguisements (clic droit sur le bloc en main, ou à l'arrivée) : les objets de la carte, avec combien il
 * y en a dans le décor (plus il y en a, plus on se fond dedans).
 */
final class MenuDeguisement implements MenuDeJeu {

    private final PartieCacheCache jeu;
    private final Inventory inventory;
    private final List<Deguisement> deguisements;

    MenuDeguisement(PartieCacheCache jeu, Player p) {
        this.jeu = jeu;
        this.deguisements = jeu.carte().deguisements();
        int lignes = Math.min(6, (deguisements.size() + 9) / 9 + 1);
        this.inventory = Bukkit.createInventory(this, lignes * 9, Msg.mm("<dark_gray>Choisis ton déguisement"));
        dessiner(p);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public void clic(Player p, int slot, boolean droit, boolean maj) {
        if (p.getOpenInventory().getTopInventory().getHolder(false) != this) {
            return;
        }
        int i = slot - 9;
        if (slot < 9 || i < 0 || i >= deguisements.size()) {
            return;
        }
        if (!jeu.peutChanger(p, true)) {
            p.closeInventory();
            return;
        }
        jeu.deguiser(p, deguisements.get(i), true);
        p.closeInventory();
    }

    void dessiner(Player p) {
        inventory.clear();
        ItemStack vide = ItemStack.of(Material.GREEN_STAINED_GLASS_PANE);
        vide.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 0; i < 9; i++) {
            inventory.setItem(i, vide);
        }
        ItemStack aide = ItemStack.of(Material.SPYGLASS);
        aide.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<green>Comment se cacher"));
        aide.setData(DataComponentTypes.LORE, lore(List.of("<gray>Choisis un objet qu'on voit", "<gray>beaucoup dans la"
                + " carte, va te", "<gray>mettre parmi eux et ne bouge", "<gray>plus : tu deviens un vrai bloc.")));
        inventory.setItem(4, aide);
        Deguisement actuel = jeu.deguisementDe(p.getUniqueId());
        for (int i = 0; i < deguisements.size() && 9 + i < inventory.getSize(); i++) {
            Deguisement d = deguisements.get(i);
            int n = jeu.exemplaires(d);
            boolean lui = d.equals(actuel);
            ItemStack it = ItemStack.of(PartieCacheCache.icone(d));
            it.setData(DataComponentTypes.ITEM_NAME, Msg.mm((lui ? "<green>✔ " : "<white>") + d.titre()));
            it.setData(DataComponentTypes.LORE, lore(List.of("<gray>Il y en a <white>" + n + "</white> dans la carte", lui ? "<green>Ton déguisement actuel" : "<yellow>Clic : te déguiser")));
            if (lui) {
                it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(9 + i, it);
        }
    }

    private static ItemLore lore(List<String> lignes) {
        List<net.kyori.adventure.text.Component> l = new ArrayList<>();
        for (String s : lignes) {
            l.add(Msg.mm("<!i>" + s));
        }
        return ItemLore.lore(l);
    }
}
