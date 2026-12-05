package fr.leqg.minijeux.jeux.drapeau;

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

/**
 * Le choix de la classe (l'étoile, clic droit) : Guerrier, Archer, Éclaireur, Constructeur. Dans sa zone de départ, le
 * nouvel équipement est donné tout de suite ; ailleurs, à la prochaine réapparition.
 */
final class MenuClasse implements MenuDeJeu {

    static final int[] CASES = {10, 12, 14, 16};

    private final PartieDrapeau jeu;
    private final Inventory inventory;

    MenuClasse(PartieDrapeau jeu, Player p) {
        this.jeu = jeu;
        this.inventory = Bukkit.createInventory(this, 27, Msg.mm("<dark_gray>Choisis ta classe"));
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
        Classe[] cl = Classe.values();
        for (int i = 0; i < CASES.length && i < cl.length; i++) {
            if (CASES[i] == slot) {
                jeu.choisir(p, cl[i]);
                p.closeInventory();
                return;
            }
        }
    }

    /** L'icône d'une classe ; celle du Constructeur est la laine de son équipe (ses blocs). */
    private Material icone(Classe c, Player p) {
        if (c == Classe.CONSTRUCTEUR) {
            Arbitre a = jeu.arbitre();
            fr.leqg.minijeux.jeux.bedwars.Equipe e = a == null ? null : a.equipe(p.getUniqueId());
            return e == null ? Material.WHITE_WOOL : e.laine();
        }
        return c.icone();
    }

    void dessiner(Player p) {
        inventory.clear();
        ItemStack vide = Objets.bouton(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        vide.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, vide);
        }
        Classe a = jeu.classe(p);
        Classe[] cl = Classe.values();
        for (int i = 0; i < CASES.length && i < cl.length; i++) {
            Classe c = cl[i];
            List<String> lore = new ArrayList<>();
            for (String l : c.description()) {
                lore.add("<gray>" + l);
            }
            lore.add("");
            lore.add(c == a ? "<green>C'est ta classe." : "<yellow>Clic : choisir cette classe");
            ItemStack it = Objets.bouton(icone(c, p), c.couleur() + "<bold>" + c.nom(), lore);
            if (c == a) {
                it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(CASES[i], it);
        }
        inventory.setItem(22, Objets.bouton(Material.WHITE_BANNER, "<white>Dans ta base : tout de suite",
                List.of("<gray>Ailleurs, ta nouvelle classe compte", "<gray>à ta prochaine réapparition.")));
    }
}
