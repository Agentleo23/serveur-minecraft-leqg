package fr.leqg.minijeux.jeux.defense;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La boutique du QG (l'émeraude, ou le marchand) : une rangée par rayon (armes, armures, soins, améliorations, pour le
 * QG), le nom du rayon à gauche ; ce qu'on peut acheter brille, un prix trop cher est en rouge, un article d'une salle
 * pas encore ouverte est un colorant gris (« 🔒 Avec l'Armurerie ») ; tes pièces en bas. Un clic achète, la boutique se
 * redessine.
 */
final class MenuBoutique implements MenuDeJeu {

    static final int CASE_PIECES = 49;
    static final int CASE_FERMER = 53;

    private final PartieDefense jeu;
    private final Inventory inventory;
    private final Map<Integer, Boutique.Article> articles = new HashMap<>();

    MenuBoutique(PartieDefense jeu, Player p) {
        this.jeu = jeu;
        this.inventory = Bukkit.createInventory(this, 54, Msg.mm("<dark_gray>Boutique du QG"));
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
        if (slot == CASE_FERMER) {
            p.closeInventory();
            return;
        }
        Boutique.Article a = articles.get(slot);
        if (a == null) {
            return;
        }
        jeu.acheter(p, a);
        if (p.getOpenInventory().getTopInventory().getHolder(false) == this) {
            dessiner(p);
        }
    }

    /** Pourquoi on ne peut pas l'acheter (texte simple, sans balise de couleur au début). */
    static String raison(Boutique.Verdict v, Boutique.Article a, int argent) {
        return switch (v) {
            case OK -> "Clic : acheter";
            case PAS_ASSEZ -> "Il te manque " + manque(a.prix() - argent) + ".";
            case DEJA -> "Tu l'as déjà.";
            case FERME -> "Ouvre d'abord " + a.besoin().nom() + ".";
            case UN_SEUL -> "Un seul à la fois.";
            case INUTILE -> switch (a) {
                case FLECHES, PUISSANCE -> "Il te faut d'abord un arc.";
                case COEUR -> "Le cœur du QG a toute sa vie.";
                case BARRICADES -> "Toutes les barricades sont entières.";
                default -> "Inutile pour l'instant.";
            };
        };
    }

    /** « 1 pièce », « 40 pièces » (ce qui manque pour un achat). */
    static String manque(int n) {
        return fr.leqg.core.TextUtil.count(Math.max(1, n), "pièce", "pièces");
    }

    void dessiner(Player p) {
        inventory.clear();
        articles.clear();
        ItemStack vide = ObjetsDefense.bouton(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        vide.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, vide);
        }
        int argent = jeu.argent(p);
        // la dernière rangée : un bandeau sombre, tes pièces au milieu, « Fermer » à droite
        ItemStack bandeau = ObjetsDefense.bouton(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        bandeau.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, bandeau);
        }
        Boutique.Rayon[] rayons = Boutique.Rayon.values();
        for (int r = 0; r < rayons.length && r < 5; r++) {
            Boutique.Rayon ray = rayons[r];
            // la colonne des rayons, à gauche
            inventory.setItem(r * 9, ObjetsDefense.bouton(ray.icone(), "<yellow><bold>" + ray.nom(), List.of()));
            List<Boutique.Article> liste = Boutique.rayon(ray);
            for (int k = 0; k < liste.size() && k < 8; k++) {
                Boutique.Article a = liste.get(k);
                Boutique.Verdict v = jeu.verdict(p, a);
                List<String> lore = new ArrayList<>();
                lore.add("<gray>" + a.description());
                lore.add("");
                ItemStack it;
                if (v == Boutique.Verdict.FERME) {
                    // pas encore dans la boutique : un colorant gris, la salle à ouvrir
                    lore.add("<dark_gray>" + a.prix() + " pièces");
                    lore.add("<gray>🔒 Avec " + a.besoin().nom() + " (achète sa porte)");
                    it = ObjetsDefense.bouton(Material.GRAY_DYE, "<dark_gray>" + a.nom() + " <gray>🔒", lore);
                } else {
                    String prix = v == Boutique.Verdict.PAS_ASSEZ ? "<red>" : "<gold>";
                    lore.add(prix + a.prix() + " pièces");
                    lore.add((v == Boutique.Verdict.OK ? "<green>" : v == Boutique.Verdict.DEJA ? "<gray>✔ " : "<red>")
                            + raison(v, a, argent));
                    String couleur = v == Boutique.Verdict.OK ? "<green>" : v == Boutique.Verdict.DEJA ? "<gray>"
                            : v == Boutique.Verdict.PAS_ASSEZ ? "<red>" : "<white>";
                    it = ObjetsDefense.bouton(a.icone(), couleur + a.nom(), lore);
                    // un reflet seulement sur ce que tu peux acheter tout de suite
                    it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, v == Boutique.Verdict.OK);
                }
                int slot = r * 9 + 1 + k;
                inventory.setItem(slot, it);
                articles.put(slot, a);
            }
        }
        inventory.setItem(CASE_PIECES, ObjetsDefense.bouton(Material.GOLD_INGOT, "<gold><bold>Tes pièces : <yellow>"
                + argent, List.of("<gray>Coups, monstres abattus, planches", "<gray>reclouées, copains relevés, vagues"
                + " tenues…")));
        inventory.setItem(CASE_FERMER, ObjetsDefense.bouton(Material.BARRIER, "<red>Fermer", List.of()));
    }
}
