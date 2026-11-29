package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.core.Msg;
import fr.leqg.minijeux.jeu.MenuDeJeu;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La boutique (clic droit sur le marchand) : les rayons en haut, leurs articles au milieu, ce qu'on a en bas. Un clic
 * achète (si on a de quoi payer) ; rien ne sort du menu.
 */
final class MenuBoutique implements MenuDeJeu {

    /** Cases des rayons (ligne du haut) et des articles. */
    static final int[] RAYONS = {1, 2, 3, 4, 5, 6, 7};
    static final int[] ARTICLES = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    static final int BOURSE = 49;

    private final PartieBedWars jeu;
    private final Inventory inventory;
    private final Map<Integer, Boutique.Article> articles = new HashMap<>();
    private Boutique.Rayon rayon = Boutique.Rayon.BLOCS;

    MenuBoutique(PartieBedWars jeu, Player p) {
        this.jeu = jeu;
        this.inventory = Bukkit.createInventory(this, 54, Msg.mm("<dark_gray>Boutique — BedWars"));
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
        for (int i = 0; i < RAYONS.length; i++) {
            if (RAYONS[i] == slot) {
                rayon = Boutique.Rayon.values()[i];
                dessiner(p);
                p.playSound(p.getLocation(), org.bukkit.Sound.UI_BUTTON_CLICK, 0.4f, 1.4f);
                return;
            }
        }
        Boutique.Article a = articles.get(slot);
        if (a == null) {
            return;
        }
        Boutique.Verdict v = jeu.acheter(p, a);
        if (v != Boutique.Verdict.OK) {
            jeu.partie().cadre().msg().actionBar(p, switch (v) {
                case PAS_ASSEZ -> "<red>Il te manque " + a.ressource().texte(a.prix() - PartieBedWars.combien(p, a.ressource()))
                        + ".";
                case MAX -> "<gray>Tu as déjà le meilleur.";
                default -> "<gray>Tu l'as déjà (ou mieux).";
            });
        }
        dessiner(p);
    }

    void dessiner(Player p) {
        articles.clear();
        inventory.clear();
        ItemStack vide = bouton(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        vide.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, vide);
        }
        Boutique.Rayon[] rs = Boutique.Rayon.values();
        for (int i = 0; i < RAYONS.length && i < rs.length; i++) {
            boolean actif = rs[i] == rayon;
            ItemStack it = bouton(rs[i].icone(), (actif ? "<green><bold>" : "<yellow>") + rs[i].nom(),
                    List.of(actif ? "<gray>Tu regardes ce rayon." : "<gray>Clic : voir ce rayon."));
            // l'icône d'un rayon n'est qu'une image : sans « points d'attaque » ni effets de potion dans l'infobulle
            it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().addHiddenComponents(
                    DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.POTION_CONTENTS).build());
            if (actif) {
                it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(RAYONS[i], it);
            ItemStack sous = bouton(actif ? Material.LIME_STAINED_GLASS_PANE : Material.BLACK_STAINED_GLASS_PANE, " ",
                    List.of());
            sous.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
            inventory.setItem(RAYONS[i] + 9, sous);
        }
        Boutique.Possessions pos = jeu.possessions(p);
        Equipe e = jeu.equipe(p);
        List<Boutique.Article> liste = new ArrayList<>();
        for (Boutique.Article a : Boutique.rayon(rayon)) {
            if (a.sorte() == Boutique.Sorte.PIOCHE || a.sorte() == Boutique.Sorte.HACHE) {
                int now = a.sorte() == Boutique.Sorte.PIOCHE ? pos.pioche() : pos.hache();
                Boutique.Article suivant = Boutique.suivant(a.sorte(), now);
                boolean montrer = suivant != null ? a == suivant : a.niveau() == Boutique.niveauMax(a.sorte());
                if (!montrer) {
                    continue;
                }
            }
            liste.add(a);
        }
        for (int i = 0; i < liste.size() && i < ARTICLES.length; i++) {
            Boutique.Article a = liste.get(i);
            articles.put(ARTICLES[i], a);
            inventory.setItem(ARTICLES[i], vitrine(a, pos, e, PartieBedWars.combien(p, a.ressource())));
        }
        List<String> bourse = new ArrayList<>();
        for (Ressource r : Ressource.values()) {
            bourse.add("<" + r.balise() + ">" + r.titre() + " : <white>" + PartieBedWars.combien(p, r));
        }
        inventory.setItem(BOURSE, bouton(Material.GOLD_NUGGET, "<gold>Ce que tu as", bourse));
    }

    /** L'article tel qu'il se montre : prix en couleur, et ce qui empêche de l'acheter. */
    static ItemStack vitrine(Boutique.Article a, Boutique.Possessions pos, Equipe e, int aDeLaRessource) {
        Boutique.Verdict v = Boutique.verdict(a, pos, aDeLaRessource);
        Material m = a.sorte() == Boutique.Sorte.LAINE ? e.laine()
                : a.sorte() == Boutique.Sorte.VERRE ? e.verre() : a.icone();
        List<String> lore = new ArrayList<>();
        for (String d : a.description()) {
            lore.add("<gray>" + d);
        }
        lore.add("");
        lore.add("<gray>Prix : <" + a.ressource().balise() + ">" + a.prixTexte());
        lore.add("");
        lore.add(switch (v) {
            case OK -> "<green>Clic : acheter";
            case PAS_ASSEZ -> "<red>Il te manque " + a.ressource().texte(a.prix() - aDeLaRessource);
            case MAX -> "<gray>Tu as déjà le meilleur";
            case DEJA -> "<gray>Tu l'as déjà (ou mieux)";
        });
        String nom = (v == Boutique.Verdict.OK ? "<green>" : v == Boutique.Verdict.PAS_ASSEZ ? "<red>" : "<gray>") + a.nom()
                + (a.quantite() > 1 ? " <gray>× " + a.quantite() : "");
        ItemStack it = bouton(m, nom, lore);
        it.setAmount(Math.max(1, Math.min(64, a.quantite())));
        if (a.sorte() == Boutique.Sorte.POTION_VITESSE || a.sorte() == Boutique.Sorte.POTION_SAUT
                || a.sorte() == Boutique.Sorte.POTION_INVISIBILITE) {
            it = Objets.potion(a.sorte()); // la vraie couleur de la potion
            it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
            it.setData(DataComponentTypes.LORE, lore(lore));
        }
        if (a.sorte() == Boutique.Sorte.ARC && a.niveau() >= 2) {
            it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().addHiddenComponents(
                DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.POTION_CONTENTS,
                DataComponentTypes.ENCHANTMENTS).build());
        return it;
    }

    static ItemStack bouton(Material m, String nom, List<String> lignes) {
        ItemStack it = ItemStack.of(m);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
        if (!lignes.isEmpty()) {
            it.setData(DataComponentTypes.LORE, lore(lignes));
        }
        return it;
    }

    private static ItemLore lore(List<String> lignes) {
        List<Component> l = new ArrayList<>();
        for (String s : lignes) {
            l.add(Msg.mm("<!i>" + s));
        }
        return ItemLore.lore(l);
    }

    Boutique.Rayon rayon() {
        return rayon;
    }
}
