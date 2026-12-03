package fr.leqg.loupgarou;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.loupgarou.coeur.ObjetJeu;
import fr.leqg.social.voice.RadioItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.inventory.InventoryType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Les objets du jeu en objets Minecraft (§ 0 ter, points 2 et 8). Chacun porte {@code leqg:lg_objet} (sa clé),
 * {@code leqg:lg_partie} (l'identifiant de la partie) et le marqueur des objets spéciaux LEQG ({@link Keys#CUSTOM_ITEM},
 * lu par les mini-jeux ; dans la survie, c'est {@link GardeLG} qui refuse tout résultat d'artisanat où entre un objet du
 * jeu). Incassables, sans dégâts ni enchantement, non empilables, ils ne se mangent ni ne
 * se boivent. Les radios du jeu ne sont pas des talkie-walkies ordinaires (pas de marqueur {@code leqg:radio}) : le
 * talkie normal ne les reconnaît pas.
 *
 * <p>Ils ne valent que pour leur partie : à la fin, à {@code /lg quitter}, et à la connexion de qui n'est plus dans
 * la partie, ils sont retirés partout (inventaire, armure, main secondaire, curseur, coffre de l'Ender). Thread
 * principal uniquement.</p>
 */
public final class ObjetsLG {

    private final NamespacedKey cleObjet = Keys.of("lg_objet");
    private final NamespacedKey clePartie = Keys.of("lg_partie");

    /** Fabrique un objet du jeu pour cette partie. */
    public ItemStack creer(ObjetJeu o, String partie) {
        ItemStack item = ItemStack.of(materiau(o));
        item.editPersistentDataContainer(pdc -> {
            pdc.set(cleObjet, PersistentDataType.STRING, o.cle());
            pdc.set(clePartie, PersistentDataType.STRING, partie);
        });
        Keys.markCustom(item);
        item.editMeta(meta -> {
            meta.itemName(nom(o));
            meta.lore(description(o));
            meta.setMaxStackSize(1);
            meta.setUnbreakable(true);
            meta.setEnchantmentGlintOverride(false);
            CustomModelDataComponent model = meta.getCustomModelDataComponent();
            model.setStrings(List.of(modele(o)));
            meta.setCustomModelDataComponent(model);
            if (meta instanceof PotionMeta pm) {
                pm.setColor(o == ObjetJeu.POTION_VIE ? Color.fromRGB(0xE8, 0x3A, 0x5A) : Color.fromRGB(0x2B, 0x40, 0x1E));
            }
        });
        // ni dégâts d'arme, ni potion à boire : l'objet ne sert qu'au jeu
        item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes().build());
        item.unsetData(DataComponentTypes.CONSUMABLE);
        return item;
    }

    static Material materiau(ObjetJeu o) {
        return switch (o) {
            case GRIFFES -> Material.IRON_SWORD;
            case LONGUE_VUE -> Material.SPYGLASS;
            case BOUCLIER -> Material.SHIELD;
            case POTION_VIE, POTION_MORT -> Material.POTION;
            case ARC -> Material.BOW;
            case COEUR -> Material.HEART_OF_THE_SEA;
            case RADIO_VILLAGE -> Material.ECHO_SHARD;
            // rouge, avec ou sans le pack de ressources (2.5.3, demande du propriétaire)
            case RADIO_LOUPS -> Material.RED_DYE;
        };
    }

    /**
     * Texte {@code custom_model_data} : les radios prennent le modèle 3D du talkie-walkie du pack LEQG (celle de la
     * meute, le talkie rouge), éteintes à la création.
     */
    static String modele(ObjetJeu o) {
        return modele(o, false);
    }

    /** Pareil, radio allumée ou éteinte (allumée = son canal marche pour celui qui la porte : {@link CalqueLG#canal}). */
    static String modele(ObjetJeu o, boolean allumee) {
        return switch (o) {
            case RADIO_VILLAGE -> allumee ? RadioItems.MODEL_ON : RadioItems.MODEL_OFF;
            case RADIO_LOUPS -> allumee ? RadioItems.MODEL_MEUTE_ON : RadioItems.MODEL_MEUTE_OFF;
            default -> "leqg:lg_" + o.cle();
        };
    }

    /** true pour le matériau d'une radio du jeu (éclat d'écho ou colorant rouge). */
    static boolean materiauRadio(@Nullable Material m) {
        return m == Material.ECHO_SHARD || m == Material.RED_DYE;
    }

    /**
     * Allume ou éteint l'apparence d'une radio du jeu (le voyant et l'écran du modèle 3D). Ne touche l'objet que s'il
     * change. Thread principal.
     *
     * @return true si l'objet a été changé
     */
    public boolean apparence(@Nullable ItemStack item, boolean allumee) {
        ObjetJeu o = objet(item);
        if (o != ObjetJeu.RADIO_VILLAGE && o != ObjetJeu.RADIO_LOUPS) {
            return false;
        }
        String voulu = modele(o, allumee);
        var meta = item.getItemMeta();
        if (meta != null && meta.hasCustomModelDataComponent()
                && List.of(voulu).equals(meta.getCustomModelDataComponent().getStrings())) {
            return false;
        }
        item.editMeta(m -> {
            CustomModelDataComponent model = m.getCustomModelDataComponent();
            model.setStrings(List.of(voulu));
            m.setCustomModelDataComponent(model);
        });
        return true;
    }

    static Component nom(ObjetJeu o) {
        return switch (o) {
            case GRIFFES -> Msg.mm("<!i><dark_red>🐺 Griffes du loup");
            case LONGUE_VUE -> Msg.mm("<!i><light_purple>🔭 Longue-vue de la Voyante");
            case BOUCLIER -> Msg.mm("<!i><aqua>🛡 Bouclier du Salvateur");
            case POTION_VIE -> Msg.mm("<!i><red>⚗ Potion de vie");
            case POTION_MORT -> Msg.mm("<!i><dark_green>☠ Potion de mort");
            case ARC -> Msg.mm("<!i><gold>🏹 Arc du Chasseur");
            case COEUR -> Msg.mm("<!i><light_purple>♥ Cœur de Cupidon");
            case RADIO_VILLAGE -> Msg.mm("<!i><green>📻 Radio du village");
            case RADIO_LOUPS -> Msg.mm("<!i><dark_red>📻 Radio des loups");
        };
    }

    static List<Component> description(ObjetJeu o) {
        List<String> l = new ArrayList<>();
        switch (o) {
            case GRIFFES -> {
                l.add("<gray>La nuit, frappe ta proie avec :");
                l.add("<gray>le coup ne fait aucun mal, mais elle est griffée.");
                l.add("<dark_red>Cache-les : qui te voit avec, sait.");
            }
            case LONGUE_VUE -> {
                l.add("<gray>La nuit, regarde un joueur dedans");
                l.add("<gray>quelques secondes pour savoir qui il est.");
            }
            case BOUCLIER -> {
                l.add("<gray>La nuit, lève-le devant l'entrée d'une maison");
                l.add("<gray>pour protéger son habitant des loups.");
            }
            case POTION_VIE -> {
                l.add("<gray>Une seule fois : sauve la victime des loups.");
                l.add("<gray>Elle ne se boit pas.");
            }
            case POTION_MORT -> {
                l.add("<gray>Une seule fois : tue quelqu'un pendant la nuit.");
                l.add("<gray>Elle ne se boit pas.");
            }
            case ARC -> {
                l.add("<gray>À ta mort, il te laisse un dernier tir.");
            }
            case COEUR -> {
                l.add("<gray>Le premier jour, touche deux joueurs avec :");
                l.add("<gray>ils tombent amoureux.");
            }
            case RADIO_VILLAGE -> {
                l.add("<gray>Les vivants de la partie, le jour seulement.");
                l.add("<gray>En main, tu parles ; ailleurs, tu écoutes.");
            }
            case RADIO_LOUPS -> {
                l.add("<gray>Seuls les loups l'entendent, jour et nuit.");
                l.add("<dark_red>La tenir en main te trahit.");
            }
        }
        l.add("");
        l.add("<dark_gray>Objet du Loup-Garou : il disparaît à la fin de la partie.");
        List<Component> out = new ArrayList<>();
        for (String s : l) {
            out.add(s.isEmpty() ? Component.empty() : Msg.mm("<!i>" + s));
        }
        return out;
    }

    /** true pour un objet du jeu (de n'importe quelle partie). */
    public boolean estObjetJeu(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && item.getPersistentDataContainer().has(cleObjet);
    }

    /** L'objet du jeu de cet objet Minecraft, ou null. */
    public @Nullable ObjetJeu objet(@Nullable ItemStack item) {
        if (!estObjetJeu(item)) {
            return null;
        }
        return ObjetJeu.parCle(item.getPersistentDataContainer().get(cleObjet, PersistentDataType.STRING));
    }

    /** La partie de cet objet du jeu, ou null. */
    public @Nullable String partie(@Nullable ItemStack item) {
        if (!estObjetJeu(item)) {
            return null;
        }
        return item.getPersistentDataContainer().get(clePartie, PersistentDataType.STRING);
    }

    /**
     * Donne ces objets au joueur, dans les cases libres de son inventaire.
     *
     * @return ceux qui n'ont pas trouvé de place (à redonner plus tard)
     */
    public List<ObjetJeu> donner(Player p, List<ObjetJeu> objets, String partie) {
        List<ObjetJeu> restent = new ArrayList<>();
        for (ObjetJeu o : objets) {
            if (p.getInventory().firstEmpty() < 0 || !p.getInventory().addItem(creer(o, partie)).isEmpty()) {
                restent.add(o);
            }
        }
        return restent;
    }

    /** Les objets du jeu que le joueur a sur lui (inventaire et coffre de l'Ender), pour cette partie. */
    public List<ObjetJeu> surLui(Player p, String partie) {
        List<ObjetJeu> out = new ArrayList<>();
        for (ItemStack i : p.getInventory().getContents()) {
            if (partie.equals(partie(i))) {
                out.add(objet(i));
            }
        }
        return out;
    }

    /** Combien de chaque objet du jeu de cette partie le joueur a sur lui (inventaire complet et curseur). */
    public java.util.Map<ObjetJeu, Integer> compter(Player p, String partie) {
        java.util.Map<ObjetJeu, Integer> out = new java.util.EnumMap<>(ObjetJeu.class);
        for (ItemStack i : p.getInventory().getContents()) {
            if (partie.equals(partie(i)) && objet(i) != null) {
                out.merge(objet(i), 1, Integer::sum);
            }
        }
        ItemStack c = p.getItemOnCursor();
        if (partie.equals(partie(c)) && objet(c) != null) {
            out.merge(objet(c), 1, Integer::sum);
        }
        return out;
    }

    /** Retire au plus {@code n} exemplaires de cet objet du jeu (inventaire d'abord, puis curseur). */
    public int retirerN(Player p, ObjetJeu o, String partie, int n) {
        int fait = 0;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length && fait < n; i++) {
            if (partie.equals(partie(c[i])) && objet(c[i]) == o) {
                p.getInventory().setItem(i, null);
                fait++;
            }
        }
        ItemStack cur = p.getItemOnCursor();
        if (fait < n && partie.equals(partie(cur)) && objet(cur) == o) {
            p.setItemOnCursor(null);
            fait++;
        }
        if (fait > 0) {
            p.updateInventory();
        }
        return fait;
    }

    /**
     * Retire du joueur tous les objets du jeu dont la partie vérifie {@code aRetirer} : inventaire (armure et main
     * secondaire comprises), objet tenu au curseur, grille d'artisanat, coffre de l'Ender.
     *
     * @return le nombre d'objets retirés
     */
    public int retirer(Player p, Predicate<String> aRetirer) {
        int n = vider(p.getInventory(), aRetirer);
        n += vider(p.getEnderChest(), aRetirer);
        ItemStack curseur = p.getItemOnCursor();
        if (estObjetJeu(curseur) && aRetirer.test(String.valueOf(partie(curseur)))) {
            p.setItemOnCursor(null);
            n++;
        }
        InventoryView vue = p.getOpenInventory();
        Inventory haut = vue.getTopInventory();
        if (haut.getType() == InventoryType.CRAFTING || haut.getType() == InventoryType.WORKBENCH) {
            n += vider(haut, aRetirer);
        }
        if (n > 0) {
            p.updateInventory();
        }
        return n;
    }

    private int vider(Inventory inv, Predicate<String> aRetirer) {
        int n = 0;
        ItemStack[] c = inv.getContents();
        for (int i = 0; i < c.length; i++) {
            if (estObjetJeu(c[i]) && aRetirer.test(String.valueOf(partie(c[i])))) {
                inv.setItem(i, null);
                n++;
            }
        }
        return n;
    }
}
