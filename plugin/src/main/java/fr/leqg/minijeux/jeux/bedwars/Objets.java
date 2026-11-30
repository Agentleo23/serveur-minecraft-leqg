package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.PotionContents;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Les objets du BedWars : donnés par le jeu ou achetés à la boutique, marqués comme objets du jeu (ils ne sortent
 * jamais de l'arène : l'inventaire est vidé au retour au salon, et la survie a son coffre à part). Armes, outils et
 * armures sont incassables.
 */
final class Objets {

    static final String CLE = "bedwars_objet";

    private Objets() {
    }

    /** Le rôle d'un objet du jeu (« epee », « oeuf_pont »…), ou null. */
    static @Nullable String role(@Nullable ItemStack it) {
        if (it == null || it.isEmpty() || !it.hasItemMeta()) {
            return null;
        }
        return it.getItemMeta().getPersistentDataContainer().get(Keys.of(CLE), PersistentDataType.STRING);
    }

    private static ItemStack marquer(ItemStack it, String role) {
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

    private static void nom(ItemStack it, String mm) {
        it.setData(DataComponentTypes.ITEM_NAME, Msg.mm(mm));
    }

    private static void lore(ItemStack it, String... lignes) {
        List<net.kyori.adventure.text.Component> l = new ArrayList<>();
        for (String s : lignes) {
            l.add(Msg.mm("<!i><gray>" + s));
        }
        it.setData(DataComponentTypes.LORE, ItemLore.lore(l));
    }

    // ════════════════════════════════════════════════════════════
    //  Armes, armure, outils
    // ════════════════════════════════════════════════════════════

    static final Material[] EPEES = {Material.WOODEN_SWORD, Material.STONE_SWORD, Material.IRON_SWORD, Material.DIAMOND_SWORD};
    static final Material[] PIOCHES = {Material.WOODEN_PICKAXE, Material.WOODEN_PICKAXE, Material.IRON_PICKAXE,
            Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE};
    static final Material[] HACHES = {Material.WOODEN_AXE, Material.WOODEN_AXE, Material.STONE_AXE, Material.IRON_AXE,
            Material.DIAMOND_AXE};

    static ItemStack epee(int niveau, int tranchant) {
        ItemStack it = incassable(ItemStack.of(EPEES[Math.max(0, Math.min(3, niveau))]));
        if (tranchant > 0) {
            it.addUnsafeEnchantment(Enchantment.SHARPNESS, tranchant);
        }
        return marquer(it, "epee");
    }

    static ItemStack pioche(int niveau) {
        ItemStack it = incassable(ItemStack.of(PIOCHES[Math.max(1, Math.min(4, niveau))]));
        it.addUnsafeEnchantment(Enchantment.EFFICIENCY, switch (niveau) {
            case 1 -> 1;
            case 2 -> 2;
            default -> 3;
        });
        return marquer(it, "pioche");
    }

    static ItemStack hache(int niveau, int tranchant) {
        ItemStack it = incassable(ItemStack.of(HACHES[Math.max(1, Math.min(4, niveau))]));
        it.addUnsafeEnchantment(Enchantment.EFFICIENCY, switch (niveau) {
            case 1, 2 -> 1;
            case 3 -> 2;
            default -> 3;
        });
        if (tranchant > 0) {
            it.addUnsafeEnchantment(Enchantment.SHARPNESS, tranchant);
        }
        return marquer(it, "hache");
    }

    static ItemStack cisailles() {
        return marquer(incassable(ItemStack.of(Material.SHEARS)), "cisailles");
    }

    /** Une pièce d'armure : cuir à la couleur de l'équipe (niveau 0), mailles, fer ou diamant. */
    static ItemStack armure(EquipmentSlot slot, int niveau, Equipe e, int protection) {
        String matiere = switch (niveau) {
            case 1 -> "CHAINMAIL";
            case 2 -> "IRON";
            case 3 -> "DIAMOND";
            default -> "LEATHER";
        };
        String piece = switch (slot) {
            case HEAD -> "HELMET";
            case CHEST -> "CHESTPLATE";
            case LEGS -> "LEGGINGS";
            default -> "BOOTS";
        };
        ItemStack it = incassable(ItemStack.of(Material.valueOf(matiere + "_" + piece)));
        if (niveau == 0) {
            it.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(e.cuir()));
        }
        if (protection > 0) {
            it.addUnsafeEnchantment(Enchantment.PROTECTION, protection);
        }
        return marquer(it, "armure");
    }

    static ItemStack arc(int niveau) {
        ItemStack it = incassable(ItemStack.of(Material.BOW));
        if (niveau >= 2) {
            it.addUnsafeEnchantment(Enchantment.POWER, 1);
        }
        return marquer(it, "arc");
    }

    static ItemStack baton() {
        ItemStack it = ItemStack.of(Material.STICK);
        nom(it, "<yellow>Bâton de recul");
        it.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
        return marquer(it, "baton");
    }

    // ════════════════════════════════════════════════════════════
    //  Consommables et blocs
    // ════════════════════════════════════════════════════════════

    static ItemStack potion(Boutique.Sorte s) {
        ItemStack it = ItemStack.of(Material.POTION);
        PotionEffect effet;
        Color couleur;
        String nom;
        switch (s) {
            case POTION_VITESSE -> {
                effet = new PotionEffect(PotionEffectType.SPEED, 45 * 20, 1);
                couleur = Color.fromRGB(0x7CAFC6);
                nom = "<aqua>Potion de vitesse";
            }
            case POTION_SAUT -> {
                effet = new PotionEffect(PotionEffectType.JUMP_BOOST, 45 * 20, 3);
                couleur = Color.fromRGB(0x22FF4C);
                nom = "<green>Potion de saut";
            }
            default -> {
                effet = new PotionEffect(PotionEffectType.INVISIBILITY, 30 * 20, 0);
                couleur = Color.fromRGB(0xF6F6F6);
                nom = "<white>Potion d'invisibilité";
            }
        }
        it.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents().customColor(couleur)
                .addCustomEffect(effet).build());
        nom(it, nom);
        return marquer(it, "potion");
    }

    static ItemStack bouleDeFeu(int n) {
        ItemStack it = ItemStack.of(Material.FIRE_CHARGE, n);
        nom(it, "<gold>Boule de feu");
        lore(it, "Clic droit : lance-la !");
        return marquer(it, "boule_de_feu");
    }

    static ItemStack oeufPont(int n) {
        ItemStack it = ItemStack.of(Material.EGG, n);
        nom(it, "<yellow>Œuf-pont");
        lore(it, "Lance-le : il pose un pont de laine.");
        return marquer(it, "oeuf_pont");
    }

    static ItemStack tnt(int n) {
        ItemStack it = ItemStack.of(Material.TNT, n);
        lore(it, "S'allume toute seule une fois posée.");
        return marquer(it, "tnt");
    }

    /** Ce que donne un achat (l'épée, l'armure et les outils sont posés à leur place par le jeu). */
    static ItemStack article(Boutique.Article a, Equipe e) {
        return switch (a.sorte()) {
            case LAINE -> marquer(ItemStack.of(e.laine(), a.quantite()), "bloc");
            case VERRE -> marquer(ItemStack.of(e.verre(), a.quantite()), "bloc");
            case BLOC, ECHELLE -> marquer(ItemStack.of(a.icone(), a.quantite()), "bloc");
            case FLECHES -> marquer(ItemStack.of(Material.ARROW, a.quantite()), "fleches");
            case POMME -> marquer(ItemStack.of(Material.GOLDEN_APPLE, a.quantite()), "pomme");
            case PERLE -> marquer(ItemStack.of(Material.ENDER_PEARL, a.quantite()), "perle");
            case TNT -> tnt(a.quantite());
            case BOULE_DE_FEU -> bouleDeFeu(a.quantite());
            case OEUF_PONT -> oeufPont(a.quantite());
            case BATON_RECUL -> baton();
            case ARC -> arc(a.niveau());
            case CISAILLES -> cisailles();
            case POTION_VITESSE, POTION_SAUT, POTION_INVISIBILITE -> potion(a.sorte());
            default -> ItemStack.of(a.icone(), a.quantite());
        };
    }
}
