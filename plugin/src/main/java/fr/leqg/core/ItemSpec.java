package fr.leqg.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Set;

/**
 * Description d'un type d'objet demandé (offrandes, quêtes...), lue depuis les fichiers YAML.
 *
 * <p>Syntaxe (une chaîne) :</p>
 * <ul>
 *   <li>{@code "OAK_LOG"} — un matériau précis (nom de {@link Material}) ;</li>
 *   <li>{@code "#logs"} ou {@code "#minecraft:logs"} — un tag d'objets vanilla (toutes les bûches) ;</li>
 *   <li>{@code "@nourriture"} — n'importe quel aliment ;</li>
 * </ul>
 * <p>Optionnellement suivi de {@code "|Nom affiché"} pour forcer le nom (sinon : nom traduit par le
 * client pour un matériau, ou nom du tag). Ex. {@code "#logs|Bûches (toutes essences)"}.</p>
 *
 * <p>Les objets spéciaux LEQG ({@link Keys#isCustom}) ne correspondent JAMAIS.</p>
 */
public final class ItemSpec {

    public enum Kind { MATERIAL, TAG, FOOD }

    private final String raw;
    private final Kind kind;
    private final @Nullable Material material;
    private final @Nullable Tag<Material> tag;
    private final @Nullable String displayOverride;

    private ItemSpec(String raw, Kind kind, @Nullable Material material, @Nullable Tag<Material> tag,
                     @Nullable String displayOverride) {
        this.raw = raw;
        this.kind = kind;
        this.material = material;
        this.tag = tag;
        this.displayOverride = displayOverride;
    }

    /**
     * Analyse une description. @throws IllegalArgumentException si invalide (message en français).
     */
    public static ItemSpec parse(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("objet vide");
        }
        String spec = input.trim();
        String display = null;
        int bar = spec.indexOf('|');
        if (bar >= 0) {
            display = spec.substring(bar + 1).trim();
            spec = spec.substring(0, bar).trim();
            if (display.isEmpty()) {
                display = null;
            }
        }
        if (spec.startsWith("@")) {
            String special = spec.substring(1).toLowerCase(Locale.ROOT);
            if (special.equals("nourriture") || special.equals("food")) {
                return new ItemSpec(input, Kind.FOOD, null, null, display != null ? display : "Nourriture (au choix)");
            }
            throw new IllegalArgumentException("objet spécial inconnu : " + spec);
        }
        if (spec.startsWith("#")) {
            String keyStr = spec.substring(1).toLowerCase(Locale.ROOT);
            NamespacedKey key = keyStr.contains(":") ? NamespacedKey.fromString(keyStr) : NamespacedKey.minecraft(keyStr);
            if (key == null) {
                throw new IllegalArgumentException("tag invalide : " + spec);
            }
            Tag<Material> t = Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
            if (t == null) {
                throw new IllegalArgumentException("tag d'objets inconnu : " + spec);
            }
            return new ItemSpec(input, Kind.TAG, null, t, display != null ? display : prettyTag(key.getKey()));
        }
        Material m = Material.matchMaterial(spec);
        if (m == null || !m.isItem() || m.isAir()) {
            throw new IllegalArgumentException("objet inconnu : " + spec);
        }
        return new ItemSpec(input, Kind.MATERIAL, m, null, display);
    }

    /** Comme {@link #parse} mais renvoie null (et journalise) si invalide. */
    public static @Nullable ItemSpec tryParse(String input, java.util.logging.Logger log, String context) {
        try {
            return parse(input);
        } catch (IllegalArgumentException e) {
            log.warning("[" + context + "] " + e.getMessage() + " (« " + input + " » ignoré)");
            return null;
        }
    }

    private static String prettyTag(String key) {
        String s = key.replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public boolean matches(ItemStack item) {
        if (item == null || item.isEmpty() || Keys.isCustom(item) || isPersonal(item)) {
            return false;
        }
        Material type = item.getType();
        return switch (kind) {
            case MATERIAL -> type == material;
            case TAG -> tag != null && tag.isTagged(type);
            case FOOD -> type.isEdible();
        };
    }

    /**
     * Objet « personnel » : usé, enchanté ou renommé. Il n'est JAMAIS pris par une offrande : le bouton Déposer ne
     * doit pas avaler la pioche avec laquelle on mine (et un outil presque cassé ne vaut pas un neuf).
     */
    public static boolean isPersonal(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false; // objet « neuf » (aucune donnée en plus) : cas de presque tout ce qu'on dépose
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        if (meta.hasCustomName() || meta.hasEnchants()) {
            return true;
        }
        return meta instanceof Damageable d && d.hasDamage() && d.getDamage() > 0;
    }

    /** Nombre d'objets correspondants dans l'inventaire de stockage (36 cases, hors armure/main gauche). */
    public int count(PlayerInventory inv) {
        int n = 0;
        for (ItemStack it : inv.getStorageContents()) {
            if (matches(it)) {
                n += it.getAmount();
            }
        }
        return n;
    }

    /**
     * Retire jusqu'à {@code max} objets correspondants de l'inventaire de stockage.
     *
     * @return quantité réellement retirée
     */
    public int take(PlayerInventory inv, int max) {
        if (max <= 0) {
            return 0;
        }
        ItemStack[] contents = inv.getStorageContents();
        int taken = 0;
        for (int i = 0; i < contents.length && taken < max; i++) {
            ItemStack it = contents[i];
            if (!matches(it)) {
                continue;
            }
            int t = Math.min(it.getAmount(), max - taken);
            taken += t;
            if (t >= it.getAmount()) {
                contents[i] = null;
            } else {
                it.setAmount(it.getAmount() - t);
            }
        }
        inv.setStorageContents(contents);
        return taken;
    }

    /** Nom affichable (traduit côté client pour un matériau). */
    public Component displayName() {
        if (displayOverride != null) {
            return Component.text(displayOverride);
        }
        if (kind == Kind.MATERIAL && material != null) {
            return Component.translatable(material.translationKey());
        }
        return Component.text(raw);
    }

    /** Matériau représentatif (icône dans les menus). */
    public Material icon() {
        return switch (kind) {
            case MATERIAL -> material;
            case TAG -> {
                Set<Material> values = tag.getValues();
                yield values.stream().filter(Material::isItem).sorted().findFirst().orElse(Material.CHEST);
            }
            case FOOD -> Material.BREAD;
        };
    }

    public Kind kind() {
        return kind;
    }

    public @Nullable Material material() {
        return material;
    }

    /** Chaîne d'origine (à réécrire telle quelle dans les sauvegardes). */
    public String raw() {
        return raw;
    }

    @Override
    public String toString() {
        return raw;
    }
}
