package fr.leqg.minijeux.jeux.dessine;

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

import java.util.List;

/** Les menus du dessinateur : le choix du mot, la palette, les réactions. */
final class MenuDessine implements MenuDeJeu {

    enum Sorte { MOTS, PALETTE, REACTIONS }

    /** Les petites phrases que le dessinateur peut dire (il ne peut rien écrire d'autre). */
    static final List<String> REACTIONS = List.of("Oui !", "Non…", "Presque !", "Tu chauffes !", "Tu refroidis…",
            "C'est un objet", "C'est un animal", "C'est une action", "C'est un lieu", "C'est dans Minecraft",
            "Plusieurs mots", "Bravo !", "Patience…", "Regarde ici !");
    static final int[] CASES_MOTS = {11, 13, 15};
    static final int[] CASES_REACTIONS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};

    private final PartieDessine jeu;
    private final Sorte sorte;
    private final Inventory inventory;
    private final List<Mots.Mot> mots;

    MenuDessine(PartieDessine jeu, Sorte sorte, List<Mots.Mot> mots) {
        this.jeu = jeu;
        this.sorte = sorte;
        this.mots = List.copyOf(mots);
        String titre = switch (sorte) {
            case MOTS -> "<dark_gray>Choisis ton mot";
            case PALETTE -> "<dark_gray>Palette";
            case REACTIONS -> "<dark_gray>Réactions";
        };
        this.inventory = Bukkit.createInventory(this, sorte == Sorte.PALETTE ? 27 : 36, Msg.mm(titre));
        dessiner();
    }

    Sorte sorte() {
        return sorte;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    private static ItemStack bouton(Material m, String nom, List<String> lignes) {
        ItemStack it = ItemStack.of(m);
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
        if (!lignes.isEmpty()) {
            java.util.List<net.kyori.adventure.text.Component> l = new java.util.ArrayList<>();
            for (String s : lignes) {
                l.add(Msg.mm("<!i>" + s));
            }
            it.setData(DataComponentTypes.LORE, io.papermc.paper.datacomponent.item.ItemLore.lore(l));
        }
        return it;
    }

    private void dessiner() {
        ItemStack vide = ItemStack.of(sorte == Sorte.MOTS ? Material.GRAY_STAINED_GLASS_PANE
                : Material.WHITE_STAINED_GLASS_PANE);
        vide.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, vide);
        }
        switch (sorte) {
            case MOTS -> {
                for (int i = 0; i < mots.size() && i < CASES_MOTS.length; i++) {
                    Mots.Mot m = mots.get(i);
                    Material mat = switch (m.difficulte()) {
                        case FACILE -> Material.LIME_CONCRETE;
                        case MOYEN -> Material.YELLOW_CONCRETE;
                        case DIFFICILE -> Material.RED_CONCRETE;
                    };
                    int premier = Points.premier(m.difficulte());
                    inventory.setItem(CASES_MOTS[i], bouton(mat, "<" + m.difficulte().balise() + ">"
                            + Msg.mini().escapeTags(m.texte()), List.of(
                            "<gray>" + m.difficulte().nom() + " · " + Devinette.longueur(m.texte()),
                            "<gray>Jusqu'à <white>" + premier + " points</white> pour le premier qui trouve",
                            m.difficulte().bonus() > 0 ? "<gray>et <white>+" + m.difficulte().bonus()
                                    + "</white> pour toi s'il est trouvé" : "<gray>Facile à faire deviner",
                            "", "<yellow>Clic : je dessine ce mot")));
                }
                inventory.setItem(31, bouton(Material.CLOCK, "<gray>Sans choix, ce sera le mot moyen", List.of()));
            }
            case PALETTE -> {
                Couleur[] cs = Couleur.values();
                for (int i = 0; i < cs.length; i++) {
                    int slot = i < 8 ? 1 + i : 10 + (i - 8);
                    inventory.setItem(slot, bouton(cs[i].laine(), cs[i].enCouleur(),
                            List.of(cs[i] == jeu.couleurDe() ? "<green>✔ ta couleur" : "<yellow>Clic : prendre")));
                }
                inventory.setItem(22, bouton(Material.SPONGE, "<yellow>Gomme", List.of("<gray>Peindre en blanc")));
            }
            case REACTIONS -> {
                for (int i = 0; i < REACTIONS.size() && i < CASES_REACTIONS.length; i++) {
                    inventory.setItem(CASES_REACTIONS[i], bouton(Material.PAPER, "<white>" + REACTIONS.get(i),
                            List.of("<yellow>Clic : le dire à tout le monde")));
                }
            }
        }
    }

    @Override
    public void clic(Player p, int slot, boolean droit, boolean maj) {
        if (p.getOpenInventory().getTopInventory().getHolder(false) != this) {
            return;
        }
        switch (sorte) {
            case MOTS -> {
                for (int i = 0; i < mots.size() && i < CASES_MOTS.length; i++) {
                    if (CASES_MOTS[i] == slot) {
                        jeu.choisir(p, mots.get(i));
                        return;
                    }
                }
            }
            case PALETTE -> {
                Couleur[] cs = Couleur.values();
                for (int i = 0; i < cs.length; i++) {
                    int s = i < 8 ? 1 + i : 10 + (i - 8);
                    if (s == slot) {
                        jeu.prendreCouleur(p, cs[i]);
                        p.closeInventory();
                        return;
                    }
                }
                if (slot == 22) {
                    jeu.prendreCouleur(p, Couleur.FOND);
                    p.closeInventory();
                }
            }
            case REACTIONS -> {
                for (int i = 0; i < REACTIONS.size() && i < CASES_REACTIONS.length; i++) {
                    if (CASES_REACTIONS[i] == slot) {
                        jeu.reagir(p, REACTIONS.get(i));
                        p.closeInventory();
                        return;
                    }
                }
            }
        }
    }
}
