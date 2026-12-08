package fr.leqg.minijeux.jeux.defense;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Les objets de la Défense du QG : les armes et l'armure de chacun (d'après son équipement), la boutique (une
 * émeraude), le bouton « Prêt ! » du répit, les pommes, les potions et les flèches achetées. Tous marqués comme
 * objets du jeu (ils ne sortent jamais de l'arène) ; armes et armures incassables.
 */
final class ObjetsDefense {

    static final String CLE = "defense_objet";
    static final int CASE_EPEE = 0;
    static final int CASE_HACHE = 1;
    static final int CASE_ARC = 2;
    static final int CASE_PRET = 7;
    static final int CASE_BOUTIQUE = 8;
    /** Le bleu du QG (armure de cuir du départ). */
    static final Color BLEU_QG = Color.fromRGB(0x2f6fd6);

    private ObjetsDefense() {
    }

    static @Nullable String role(@Nullable ItemStack it) {
        if (it == null || it.isEmpty() || !it.hasItemMeta()) {
            return null;
        }
        return it.getItemMeta().getPersistentDataContainer().get(Keys.of(CLE), PersistentDataType.STRING);
    }

    static ItemStack marquer(ItemStack it, String role) {
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.of(CLE), PersistentDataType.STRING, role));
        Keys.markCustom(it);
        return it;
    }

    private static ItemStack incassable(ItemStack it) {
        it.setData(DataComponentTypes.UNBREAKABLE);
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.UNBREAKABLE).build());
        return it;
    }

    static void nom(ItemStack it, String mm) {
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(mm));
    }

    static void lore(ItemStack it, List<String> lignes) {
        List<Component> l = new ArrayList<>();
        for (String s : lignes) {
            l.add(Msg.mm("<!i><gray>" + s));
        }
        it.setData(DataComponentTypes.LORE, ItemLore.lore(l));
    }

    /** Un bouton de menu (nom et lignes en MiniMessage). */
    static ItemStack bouton(Material m, String nom, List<String> lignes) {
        ItemStack it = ItemStack.of(m);
        nom(it, nom);
        List<Component> l = new ArrayList<>();
        for (String s : lignes) {
            l.add(Msg.mm("<!i>" + s));
        }
        it.setData(DataComponentTypes.LORE, ItemLore.lore(l));
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.POTION_CONTENTS)
                .build());
        return it;
    }

    static Material epee(int niveau) {
        return switch (niveau) {
            case 3 -> Material.DIAMOND_SWORD;
            case 2 -> Material.IRON_SWORD;
            default -> Material.STONE_SWORD;
        };
    }

    private static ItemStack arme(Material m, String role, int tranchant) {
        ItemStack it = incassable(marquer(ItemStack.of(m), role));
        if (tranchant > 0) {
            it.addUnsafeEnchantment(Enchantment.SHARPNESS, tranchant);
        }
        return it;
    }

    private static ItemStack piece(int armure, String piece, int protection) {
        String matiere = switch (armure) {
            case 4 -> "DIAMOND";
            case 3 -> "IRON";
            case 2 -> "CHAINMAIL";
            default -> "LEATHER";
        };
        ItemStack it = incassable(marquer(ItemStack.of(Material.valueOf(matiere + "_" + piece)), "armure"));
        if (armure <= 1) {
            it.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(BLEU_QG));
        }
        if (protection > 0) {
            it.addUnsafeEnchantment(Enchantment.PROTECTION, protection);
        }
        return it;
    }

    /**
     * Donne au joueur ses armes et son armure d'après son équipement (le reste de l'inventaire, flèches, pommes et
     * potions, ne bouge pas), la boutique et le bouton « Prêt ! ».
     */
    static void equiper(PlayerInventory inv, Boutique.Equipement e) {
        inv.setItem(CASE_EPEE, arme(epee(e.epee()), "epee", e.tranchant()));
        inv.setItem(CASE_HACHE, e.hache() ? arme(Material.IRON_AXE, "hache", e.tranchant()) : null);
        if (e.arc()) {
            ItemStack arc = arme(Material.BOW, "arc", 0);
            if (e.puissance()) {
                arc.addUnsafeEnchantment(Enchantment.POWER, 2);
            }
            inv.setItem(CASE_ARC, arc);
        } else {
            inv.setItem(CASE_ARC, null);
        }
        inv.setHelmet(piece(e.armure(), "HELMET", e.protection()));
        inv.setChestplate(piece(e.armure(), "CHESTPLATE", e.protection()));
        inv.setLeggings(piece(e.armure(), "LEGGINGS", e.protection()));
        inv.setBoots(piece(e.armure(), "BOOTS", e.protection()));
        inv.setItem(CASE_BOUTIQUE, boutique());
    }

    static ItemStack boutique() {
        ItemStack it = marquer(ItemStack.of(Material.EMERALD), "boutique");
        nom(it, "<green><bold>La boutique</bold></green> <gray>(clic droit)");
        lore(it, List.of("Armes, armures, soins, améliorations…", "Aussi chez le marchand du QG."));
        return it;
    }

    static ItemStack pret(boolean pret) {
        ItemStack it = marquer(ItemStack.of(pret ? Material.LIME_DYE : Material.CLOCK), "pret");
        nom(it, pret ? "<green><bold>Prêt !</bold></green> <gray>(on attend les autres)"
                : "<yellow><bold>Lancer la vague</bold></yellow> <gray>(clic droit)");
        lore(it, List.of("Quand tout le monde est prêt,", "la vague arrive tout de suite."));
        return it;
    }

    static ItemStack fleches(int n) {
        return marquer(ItemStack.of(Material.ARROW, n), "fleches");
    }

    static ItemStack pomme() {
        return marquer(ItemStack.of(Material.GOLDEN_APPLE), "pomme");
    }

    static ItemStack potionSoin() {
        ItemStack it = marquer(ItemStack.of(Material.SPLASH_POTION), "soin");
        it.editMeta(PotionMeta.class, m -> m.setBasePotionType(PotionType.STRONG_HEALING));
        nom(it, "<light_purple>Potion de soin <gray>(à lancer)");
        return it;
    }

    static ItemStack regeneration() {
        ItemStack it = marquer(ItemStack.of(Material.POTION), "regeneration");
        it.editMeta(PotionMeta.class, m -> {
            m.setColor(Color.fromRGB(0xcd5cab));
            m.addCustomEffect(new PotionEffect(PotionEffectType.REGENERATION, 30 * 20, 1), true);
        });
        nom(it, "<light_purple>Potion de régénération");
        return it;
    }
}
