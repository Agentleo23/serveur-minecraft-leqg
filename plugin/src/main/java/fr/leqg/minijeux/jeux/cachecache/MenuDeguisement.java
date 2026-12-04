package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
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

    /** Les choix par rangée (centrés), et quelle case montre quel déguisement. */
    static final int PAR_RANGEE = 7;
    private final int[] cases;

    MenuDeguisement(PartieCacheCache jeu, Player p) {
        this.jeu = jeu;
        this.deguisements = jeu.carte().deguisements();
        int rangees = Math.min(4, (deguisements.size() + PAR_RANGEE - 1) / PAR_RANGEE);
        this.cases = cases(deguisements.size(), rangees);
        this.inventory = Bukkit.createInventory(this, (rangees + 2) * 9, Msg.mm("<dark_gray>Choisis ton déguisement"));
        dessiner(p);
    }

    /** Les cases des {@code n} choix : {@code rangees} rangées de 7 au plus, centrées, sous la rangée du haut. */
    static int[] cases(int n, int rangees) {
        int[] out = new int[Math.min(n, rangees * PAR_RANGEE)];
        int i = 0;
        for (int r = 0; r < rangees && i < out.length; r++) {
            int k = Math.min(PAR_RANGEE, out.length - i);
            // une rangée paire est décalée d'une demi-case vers la gauche : on garde la case du milieu vide
            int debut = 9 * (r + 1) + (9 - k) / 2;
            for (int j = 0; j < k; j++) {
                int c = debut + j;
                if (k % 2 == 0 && j >= k / 2) {
                    c++;
                }
                out[i++] = c;
            }
        }
        return out;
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
        int i = -1;
        for (int k = 0; k < cases.length; k++) {
            if (cases[k] == slot) {
                i = k;
            }
        }
        if (i < 0) {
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
        ItemStack fond = ItemStack.of(Material.BLACK_STAINED_GLASS_PANE);
        fond.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        int taille = inventory.getSize();
        for (int i = 0; i < 9; i++) {
            inventory.setItem(i, vide);
            inventory.setItem(taille - 9 + i, vide);
        }
        for (int i = 9; i < taille - 9; i++) {
            inventory.setItem(i, fond);
        }
        ItemStack aide = ItemStack.of(Material.SPYGLASS);
        aide.setData(DataComponentTypes.ITEM_NAME, Msg.mm("<green>Comment se cacher"));
        aide.setData(DataComponentTypes.LORE, lore(List.of("<gray>Choisis un objet qu'on voit", "<gray>beaucoup dans la"
                + " carte, va te", "<gray>mettre parmi eux et ne bouge", "<gray>plus : tu deviens un vrai bloc.")));
        inventory.setItem(4, aide);
        Deguisement actuel = jeu.deguisementDe(p.getUniqueId());
        for (int i = 0; i < cases.length; i++) {
            Deguisement d = deguisements.get(i);
            int n = jeu.exemplaires(d);
            boolean lui = d.equals(actuel);
            ItemStack it = ItemStack.of(PartieCacheCache.icone(d));
            it.setData(DataComponentTypes.ITEM_NAME, Msg.mm((lui ? "<green>✔ " : "<white>") + d.titre()));
            List<String> l = new ArrayList<>();
            l.add("<gray>" + TextUtil.count(n, "exemplaire", "exemplaires") + " dans la carte");
            List<String> coins = jeu.coins(d);
            if (!coins.isEmpty()) {
                l.add("<gray>Bonnes cachettes : <white>" + String.join("<gray>,</gray> ", coins));
            }
            l.add("");
            l.add(lui ? "<green>Ton déguisement actuel" : "<yellow>Clic : te déguiser");
            it.setData(DataComponentTypes.LORE, lore(l));
            if (lui) {
                it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(cases[i], it);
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
