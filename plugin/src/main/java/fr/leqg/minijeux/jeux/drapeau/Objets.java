package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Les objets de la Capture du drapeau : l'équipement de chaque classe, la boussole, l'étoile des classes et la bannière
 * du porteur. Tous marqués comme objets du jeu (ils ne sortent jamais de l'arène : l'inventaire est vidé au retour au
 * salon, et la survie a son coffre à part) ; armes, outils et armures sont incassables.
 */
final class Objets {

    static final String CLE = "drapeau_objet";
    /** La case de la boussole et celle de l'étoile des classes. */
    static final int CASE_BOUSSOLE = 8;
    static final int CASE_CLASSES = 7;

    private Objets() {
    }

    /** Le rôle d'un objet du jeu (« epee », « boussole », « classes », « banniere »…), ou null. */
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
                .addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        return it;
    }

    private static ItemStack arme(Material m, String role) {
        return marquer(incassable(ItemStack.of(m)), role);
    }

    /** Une pièce d'armure : {@code matiere} « LEATHER » (teint à la couleur de l'équipe), « CHAINMAIL », « IRON ». */
    static ItemStack armure(String matiere, String piece, Equipe e) {
        ItemStack it = incassable(ItemStack.of(Material.valueOf(matiere + "_" + piece)));
        if (matiere.equals("LEATHER")) {
            it.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(e.cuir()));
        }
        return marquer(it, "armure");
    }

    /** Le casque de la classe (remis quand le porteur rend la bannière). */
    static ItemStack casque(Classe c, Equipe e) {
        return c == Classe.GUERRIER ? garni(armure("IRON", "HELMET", e), e) : armure("LEATHER", "HELMET", e);
    }

    /**
     * Une garniture à la couleur de l'équipe sur une pièce de fer ou de mailles (redstone pour les Rouges, lapis pour
     * les Bleus) : on reconnaît son équipe même de loin.
     */
    static ItemStack garni(ItemStack it, Equipe e) {
        try {
            it.editMeta(org.bukkit.inventory.meta.ArmorMeta.class, am -> am.setTrim(new org.bukkit.inventory.meta.trim
                    .ArmorTrim(e == Equipe.ROUGE ? org.bukkit.inventory.meta.trim.TrimMaterial.REDSTONE
                    : org.bukkit.inventory.meta.trim.TrimMaterial.LAPIS,
                    org.bukkit.inventory.meta.trim.TrimPattern.SENTRY)));
        } catch (Throwable ignore) {
            // sans garniture : le plastron en cuir teint suffit à reconnaître l'équipe
        }
        return it;
    }

    /** Le plastron de toutes les classes : en cuir à la couleur de l'équipe (on se reconnaît dans la mêlée). */
    private static ItemStack plastron(Equipe e, boolean protection) {
        ItemStack it = armure("LEATHER", "CHESTPLATE", e);
        if (protection) {
            it.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.PROTECTION, 2);
            it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, false); // pas de reflet : la couleur se voit
        }
        return it;
    }

    /**
     * Équipe le joueur de sa classe : armes et armure, la boussole (case 8), l'étoile des classes (case 7, si l'on peut
     * choisir sa classe). L'effet de vitesse de l'Éclaireur est posé par la partie.
     */
    static void equiper(PlayerInventory inv, Classe c, Equipe e, boolean classes) {
        inv.clear();
        inv.setHelmet(casque(c, e));
        switch (c) {
            case GUERRIER -> {
                // le cuir teint (et enchanté) au plastron, le fer au casque et aux jambières : aussi solide qu'avant
                inv.setChestplate(plastron(e, true));
                inv.setLeggings(garni(armure("IRON", "LEGGINGS", e), e));
                inv.setBoots(armure("LEATHER", "BOOTS", e));
                inv.setItem(0, arme(Material.IRON_SWORD, "epee"));
            }
            case ARCHER -> {
                inv.setChestplate(plastron(e, false));
                inv.setLeggings(garni(armure("CHAINMAIL", "LEGGINGS", e), e));
                inv.setBoots(armure("LEATHER", "BOOTS", e));
                inv.setItem(0, arme(Material.STONE_SWORD, "epee"));
                inv.setItem(1, arme(Material.BOW, "arc"));
                inv.setItem(2, marquer(ItemStack.of(Material.ARROW, 24), "fleches"));
            }
            case ECLAIREUR -> {
                inv.setChestplate(armure("LEATHER", "CHESTPLATE", e));
                inv.setLeggings(armure("LEATHER", "LEGGINGS", e));
                inv.setBoots(armure("LEATHER", "BOOTS", e));
                inv.setItem(0, arme(Material.STONE_SWORD, "epee"));
            }
            case CONSTRUCTEUR -> {
                inv.setChestplate(plastron(e, false));
                inv.setLeggings(garni(armure("CHAINMAIL", "LEGGINGS", e), e));
                inv.setBoots(armure("LEATHER", "BOOTS", e));
                inv.setItem(0, arme(Material.STONE_AXE, "hache"));
                inv.setItem(1, marquer(ItemStack.of(e.laine(), 48), "bloc"));
                inv.setItem(2, arme(Material.SHEARS, "cisailles"));
            }
        }
        if (classes) {
            inv.setItem(CASE_CLASSES, etoile(c));
        }
        inv.setItem(CASE_BOUSSOLE, boussole());
        inv.setHeldItemSlot(0);
    }

    static ItemStack etoile(Classe c) {
        ItemStack it = ItemStack.of(Material.NETHER_STAR);
        nom(it, "<yellow>Changer de classe <gray>(clic droit)");
        lore(it, List.of("Ta classe : " + c.couleur() + c.nom(),
                "Le changement compte tout de suite dans ta base,",
                "sinon à ta prochaine réapparition."));
        return marquer(it, "classes");
    }

    static ItemStack boussole() {
        ItemStack it = ItemStack.of(Material.COMPASS);
        nomFixe(it, "<white>Boussole du drapeau");
        lore(it, List.of("Montre le drapeau ennemi,", "ou le tien s'il a été volé ou s'il est tombé."));
        return marquer(it, "boussole");
    }

    /**
     * Un nom qui reste même quand Minecraft en donne un autre à l'objet (une boussole qui pointe un lieu s'appelle
     * sinon « Boussole magnétisée »).
     */
    static void nomFixe(ItemStack it, String mm) {
        it.setData(DataComponentTypes.CUSTOM_NAME, Msg.mm("<!i>" + mm));
    }

    /** La bannière d'une équipe (sur la tête du porteur, ou au sol). */
    static ItemStack banniere(Equipe e) {
        ItemStack it = ItemStack.of(e == Equipe.ROUGE ? Material.RED_BANNER : Material.BLUE_BANNER);
        nom(it, "<" + e.balise() + ">Drapeau " + PartieDrapeau.masculin(e));
        return marquer(it, "banniere");
    }

    static Material banniereBloc(Equipe e) {
        return e == Equipe.ROUGE ? Material.RED_BANNER : Material.BLUE_BANNER;
    }
}
