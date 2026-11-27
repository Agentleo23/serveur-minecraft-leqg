package fr.leqg.monde;

import fr.leqg.core.Msg;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.util.ItemDef;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.potion.PotionType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Fabrication d'objets à partir des descriptions YAML (thread principal). */
public final class Items {

    private Items() {
    }

    /** Matériau d'objet valide, ou null. */
    public static @Nullable Material material(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Material m = Material.matchMaterial(name.trim());
        return m != null && m.isItem() && !m.isAir() ? m : null;
    }

    /**
     * Crée l'objet décrit (enchantements, potion, nom). Les quantités au-delà de la taille de pile sont
     * conservées dans {@link #split} au moment de donner l'objet.
     *
     * @return l'objet, ou null (problème signalé via {@code warn}) si le matériau est inconnu
     */
    public static @Nullable ItemStack create(ItemDef def, Consumer<String> warn) {
        Material mat = material(def.material());
        if (mat == null) {
            warn.accept("objet inconnu « " + def.material() + " »");
            return null;
        }
        // 99 = taille de pile maximale autorisée par le jeu ; give() redécoupe en piles valides
        ItemStack item = ItemStack.of(mat, Math.max(1, Math.min(99, def.amount())));
        if (!def.enchants().isEmpty()) {
            var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
            for (Map.Entry<String, Integer> e : def.enchants().entrySet()) {
                NamespacedKey key = NamespacedKey.fromString(e.getKey().toLowerCase(Locale.ROOT));
                Enchantment ench = key == null ? null : registry.get(key);
                if (ench == null) {
                    warn.accept("enchantement inconnu « " + e.getKey() + " »");
                    continue;
                }
                int lvl = e.getValue();
                if (mat == Material.ENCHANTED_BOOK) {
                    item.editMeta(EnchantmentStorageMeta.class, m -> m.addStoredEnchant(ench, lvl, true));
                } else {
                    item.addUnsafeEnchantment(ench, lvl);
                }
            }
        }
        if (def.potion() != null && !def.potion().isBlank()) {
            NamespacedKey key = NamespacedKey.fromString(def.potion().trim().toLowerCase(Locale.ROOT));
            PotionType type = key == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.POTION).get(key);
            if (type == null) {
                warn.accept("potion inconnue « " + def.potion() + " »");
            } else if (!item.editMeta(PotionMeta.class, m -> m.setBasePotionType(type))) {
                warn.accept("« " + def.material() + " » ne peut pas contenir de potion");
            }
        }
        if (def.name() != null && !def.name().isBlank()) {
            item.editMeta(m -> m.customName(Msg.mm(def.name()).decoration(TextDecoration.ITALIC, false)));
        }
        return item;
    }

    /** Objet porté par un PNJ (cuir teint, garniture d'armure, reflet enchanté). */
    public static @Nullable ItemStack worn(NpcConfig.Worn w, Consumer<String> warn) {
        Material mat = material(w.material());
        if (mat == null) {
            warn.accept("équipement inconnu « " + w.material() + " »");
            return null;
        }
        ItemStack item = ItemStack.of(mat);
        if (w.color() != null && !w.color().isBlank()) {
            Color c = parseColor(w.color());
            if (c == null) {
                warn.accept("couleur invalide « " + w.color() + " » (format #RRGGBB)");
            } else {
                item.editMeta(LeatherArmorMeta.class, m -> m.setColor(c));
            }
        }
        if (w.trimPattern() != null && w.trimMaterial() != null) {
            NamespacedKey pk = NamespacedKey.fromString(w.trimPattern().toLowerCase(Locale.ROOT));
            NamespacedKey mk = NamespacedKey.fromString(w.trimMaterial().toLowerCase(Locale.ROOT));
            TrimPattern pattern = pk == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN).get(pk);
            TrimMaterial material = mk == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL).get(mk);
            if (pattern == null || material == null) {
                warn.accept("garniture inconnue « " + w.trimPattern() + " / " + w.trimMaterial() + " »");
            } else {
                item.editMeta(ArmorMeta.class, m -> m.setTrim(new ArmorTrim(material, pattern)));
            }
        }
        if (w.glint()) {
            item.editMeta(m -> m.setEnchantmentGlintOverride(true));
        }
        return item;
    }

    /** « #RRGGBB » → couleur, ou null. */
    public static @Nullable Color parseColor(String s) {
        String t = s.trim();
        if (t.startsWith("#")) {
            t = t.substring(1);
        }
        if (t.length() != 6) {
            return null;
        }
        try {
            return Color.fromRGB(Integer.parseInt(t, 16));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Découpe un objet en piles valides (une quantité de 100 devient 64 + 36). */
    public static List<ItemStack> split(ItemStack item) {
        List<ItemStack> out = new ArrayList<>();
        int max = Math.max(1, item.getMaxStackSize());
        int left = item.getAmount();
        while (left > 0) {
            ItemStack part = item.clone();
            part.setAmount(Math.min(max, left));
            out.add(part);
            left -= part.getAmount();
        }
        return out;
    }

    /** Donne des objets à un joueur ; ce qui ne rentre pas tombe à ses pieds. */
    public static void give(Player player, Collection<ItemStack> items) {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack it : items) {
            if (it != null && !it.isEmpty()) {
                stacks.addAll(split(it));
            }
        }
        if (!stacks.isEmpty()) {
            player.give(stacks, true);
        }
    }

    /** Nom affichable d'un objet : nom personnalisé, sinon nom traduit par le client. */
    public static Component displayName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasCustomName()) {
            Component c = item.getItemMeta().customName();
            if (c != null) {
                return c;
            }
        }
        return Component.translatable(item.getType().translationKey());
    }

    /** « 3 × Pain, 1 × Selle » (noms traduits par le client). */
    public static Component describe(Collection<ItemStack> items) {
        Component out = Component.empty();
        boolean first = true;
        for (ItemStack it : items) {
            if (it == null || it.isEmpty()) {
                continue;
            }
            if (!first) {
                out = out.append(Component.text(", "));
            }
            out = out.append(Component.text(it.getAmount() + " × ")).append(displayName(it));
            first = false;
        }
        return out;
    }
}
