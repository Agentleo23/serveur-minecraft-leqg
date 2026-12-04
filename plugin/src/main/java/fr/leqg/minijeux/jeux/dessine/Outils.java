package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.core.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Les outils du dessinateur, dans sa barre d'objets : le pinceau (la teinture de sa couleur), la taille du pinceau, le
 * pot de peinture, la gomme, la palette, annuler, tout effacer, les réactions et son mot. Chaque outil porte une marque
 * (jamais un objet de survie) ; on ne peut ni les jeter ni les déplacer.
 */
final class Outils {

    enum Outil {
        PINCEAU(0), TAILLE(1), POT(2), GOMME(3), PALETTE(4), ANNULER(5), EFFACER(6), REACTIONS(7), MOT(8);

        final int slot;

        Outil(int slot) {
            this.slot = slot;
        }
    }

    static final NamespacedKey CLE = new NamespacedKey("leqg", "dessine_outil");
    static final int[] TAILLES = {1, 3, 5};

    private Outils() {
    }

    static @Nullable Outil de(@Nullable ItemStack it) {
        if (it == null || it.isEmpty() || !it.hasItemMeta()) {
            return null;
        }
        String s = it.getItemMeta().getPersistentDataContainer().get(CLE, PersistentDataType.STRING);
        if (s == null) {
            return null;
        }
        try {
            return Outil.valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static int tailleSuivante(int t) {
        for (int i = 0; i < TAILLES.length; i++) {
            if (TAILLES[i] == t) {
                return TAILLES[(i + 1) % TAILLES.length];
            }
        }
        return TAILLES[0];
    }

    static ItemStack objet(Material m, Outil o, String nom, List<String> lignes, int nombre) {
        ItemStack it = ItemStack.of(m, Math.max(1, Math.min(64, nombre)));
        it.editMeta(meta -> meta.getPersistentDataContainer().set(CLE, PersistentDataType.STRING, o.name()));
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(nom));
        if (!lignes.isEmpty()) {
            List<Component> l = new ArrayList<>();
            for (String s : lignes) {
                l.add(Msg.mm("<!i>" + s));
            }
            it.setData(DataComponentTypes.LORE, ItemLore.lore(l));
        }
        return it;
    }

    /** La barre d'objets du dessinateur ({@code mot} : null pendant un entraînement). */
    static void donner(Player p, Couleur couleur, int taille, @Nullable String mot) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(Outil.PINCEAU.slot, pinceau(couleur, taille));
        inv.setItem(Outil.TAILLE.slot, taille(taille));
        inv.setItem(Outil.POT.slot, objet(Material.BUCKET, Outil.POT, "<gold>Pot de peinture",
                List.of("<gray>Clic droit : remplit une zone", "<gray>de ta couleur."), 1));
        inv.setItem(Outil.GOMME.slot, objet(Material.SPONGE, Outil.GOMME, "<yellow>Gomme",
                List.of("<gray>Garde le clic droit : efface", "<gray>(à la taille du pinceau)."), 1));
        inv.setItem(Outil.PALETTE.slot, objet(Material.PAINTING, Outil.PALETTE, "<light_purple>Palette",
                List.of("<gray>Clic droit : choisir une couleur.", "<gray>Ou accroupis-toi et tourne", "<gray>la molette avec le pinceau."), 1));
        inv.setItem(Outil.ANNULER.slot, objet(Material.ARROW, Outil.ANNULER, "<aqua>Annuler",
                List.of("<gray>Clic droit : défait le dernier trait."), 1));
        inv.setItem(Outil.EFFACER.slot, objet(Material.BARRIER, Outil.EFFACER, "<red>Tout effacer",
                List.of("<gray>Clic droit deux fois :", "<gray>le tableau redevient blanc."), 1));
        inv.setItem(Outil.REACTIONS.slot, objet(Material.BOOK, Outil.REACTIONS, "<green>Réactions",
                List.of("<gray>Clic droit : dire « Presque ! »,", "<gray>« Oui ! », « Tu chauffes ! »…"), 1));
        if (mot != null) {
            inv.setItem(Outil.MOT.slot, objet(Material.NAME_TAG, Outil.MOT, "<gold>Ton mot : <white>"
                    + Msg.mini().escapeTags(mot), List.of("<gray>Ne l'écris pas : dessine-le !"), 1));
        }
        inv.setHeldItemSlot(Outil.PINCEAU.slot);
    }

    static ItemStack pinceau(Couleur c, int taille) {
        return objet(c.teinture(), Outil.PINCEAU, "<white>Pinceau · " + c.enCouleur(),
                List.of("<gray>Garde le clic droit en visant", "<gray>le tableau pour peindre.",
                        "<gray>Accroupi + molette : couleur."), taille);
    }

    static ItemStack taille(int taille) {
        return objet(Material.SLIME_BALL, Outil.TAILLE, "<green>Taille du pinceau : <white>" + taille,
                List.of("<gray>Clic droit : 1, 3 ou 5 cases."), taille);
    }
}
