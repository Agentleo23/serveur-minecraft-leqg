package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.core.Msg;
import fr.leqg.minijeux.jeu.MenuDeJeu;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/** La table des améliorations (clic droit sur l'intendant) : des améliorations pour toute l'équipe, en diamants. */
final class MenuAmeliorations implements MenuDeJeu {

    static final int[] CASES = {11, 12, 13, 14, 15};

    private final PartieBedWars jeu;
    private final Inventory inventory;

    MenuAmeliorations(PartieBedWars jeu, Player p) {
        this.jeu = jeu;
        this.inventory = Bukkit.createInventory(this, 27, Msg.mm("<dark_gray>Améliorations de l'équipe"));
        dessiner(p);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public void clic(Player p, int slot, boolean droit, boolean maj) {
        if (!jeu.peutAcheter(p) || p.getOpenInventory().getTopInventory().getHolder(false) != this) {
            return;
        }
        Ameliorations.Sorte[] sortes = Ameliorations.Sorte.values();
        for (int i = 0; i < CASES.length && i < sortes.length; i++) {
            if (CASES[i] == slot) {
                Ameliorations a = jeu.ameliorations(p);
                int prix = a == null ? -1 : a.prix(sortes[i]);
                int n = jeu.ameliorer(p, sortes[i]);
                if (n == 0) {
                    jeu.partie().cadre().msg().actionBar(p, "<gray>Déjà au niveau le plus haut.");
                } else if (n < 0 && prix > 0) {
                    jeu.partie().cadre().msg().actionBar(p, "<red>Il te manque " + Ressource.DIAMANT.texte(prix
                            - PartieBedWars.combien(p, Ressource.DIAMANT)) + ".");
                }
                dessiner(p);
                return;
            }
        }
    }

    void dessiner(Player p) {
        inventory.clear();
        ItemStack vide = MenuBoutique.bouton(Material.LIGHT_BLUE_STAINED_GLASS_PANE, " ", List.of());
        vide.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, vide);
        }
        Ameliorations a = jeu.ameliorations(p);
        if (a == null) {
            return;
        }
        int diamants = PartieBedWars.combien(p, Ressource.DIAMANT);
        Ameliorations.Sorte[] sortes = Ameliorations.Sorte.values();
        for (int i = 0; i < CASES.length && i < sortes.length; i++) {
            inventory.setItem(CASES[i], vitrine(sortes[i], a.niveau(sortes[i]), diamants));
        }
        inventory.setItem(22, MenuBoutique.bouton(Material.DIAMOND, "<aqua>Tes diamants : <white>" + diamants,
                List.of("<gray>Les améliorations profitent", "<gray>à toute ton équipe.")));
    }

    static ItemStack vitrine(Ameliorations.Sorte s, int niveau, int diamants) {
        int prix = s.prixSuivant(niveau);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>" + s.description());
        lore.add("");
        if (s.niveauMax() > 1) {
            lore.add("<gray>Niveau : <white>" + niveau + " sur " + s.niveauMax());
        }
        String nom;
        if (prix < 0) {
            lore.add("<green>Au niveau le plus haut !");
            nom = "<green>" + s.nom();
        } else {
            lore.add("<gray>Prix : <aqua>" + Ressource.DIAMANT.texte(prix));
            lore.add("");
            lore.add(diamants >= prix ? "<green>Clic : acheter pour l'équipe"
                    : "<red>Il te manque " + Ressource.DIAMANT.texte(prix - diamants));
            nom = (diamants >= prix ? "<yellow>" : "<red>") + s.nom()
                    + (s.niveauMax() > 1 ? " " + PartieBedWars.roman(niveau + 1) : "");
        }
        ItemStack it = MenuBoutique.bouton(s.icone(), nom, lore);
        if (niveau > 0) {
            it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().addHiddenComponents(
                DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        return it;
    }
}
