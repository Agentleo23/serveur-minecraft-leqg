package fr.leqg.social.voice;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * L'objet « Talkie-walkie » : création, lecture et affichage (nom, description, lueur).
 *
 * <p>L'état vit dans le PersistentDataContainer de l'objet : {@code leqg:radio} (marqueur),
 * {@code leqg:radio_allumee} (0/1) et {@code leqg:radio_frequence} (1–99). L'objet porte aussi
 * {@link Keys#CUSTOM_ITEM} (jamais accepté en offrande) et ne s'empile pas (une radio = un état).</p>
 *
 * <p>Thread principal uniquement (API Bukkit).</p>
 */
public final class RadioItems {

    private final NamespacedKey keyRadio = Keys.of("radio");
    private final NamespacedKey keyOn = Keys.of("radio_allumee");
    private final NamespacedKey keyFrequency = Keys.of("radio_frequence");

    /** true si c'est un talkie-walkie LEQG (quel que soit son matériau). */
    public boolean isRadio(ItemStack item) {
        return item != null && !item.isEmpty() && item.getPersistentDataContainer().has(keyRadio);
    }

    /**
     * Comme {@link #read} mais réservé à la boucle de l'instantané (toutes les 4 ticks, tout l'inventaire de
     * chaque joueur) : on ne lit le PDC que des objets du bon matériau (le matériau configuré, ou l'éclat d'écho
     * par défaut pour les radios fabriquées avant un changement de config).
     */
    public RadioState readFast(ItemStack item, Material configured) {
        if (item == null) {
            return null;
        }
        Material type = item.getType();
        return type == configured || type == Material.ECHO_SHARD ? read(item) : null;
    }

    /** État d'un talkie-walkie, ou null si ce n'en est pas un. */
    public RadioState read(ItemStack item) {
        if (!isRadio(item)) {
            return null;
        }
        var pdc = item.getPersistentDataContainer();
        Byte on = pdc.get(keyOn, PersistentDataType.BYTE);
        Integer f = pdc.get(keyFrequency, PersistentDataType.INTEGER);
        return new RadioState(on != null && on != 0, f == null ? Frequencies.MIN : f);
    }

    /** Fabrique un talkie-walkie neuf. */
    public ItemStack create(VoiceConfig cfg, RadioState state, Consumer<String> warn) {
        ItemStack item = ItemStack.of(material(cfg, warn));
        item.editPersistentDataContainer(pdc -> pdc.set(keyRadio, PersistentDataType.BYTE, (byte) 1));
        Keys.markCustom(item);
        write(item, state, cfg);
        return item;
    }

    /** Écrit l'état dans l'objet et met à jour son apparence. */
    public void write(ItemStack item, RadioState state, VoiceConfig cfg) {
        item.editPersistentDataContainer(pdc -> {
            pdc.set(keyRadio, PersistentDataType.BYTE, (byte) 1);
            pdc.set(keyOn, PersistentDataType.BYTE, (byte) (state.on() ? 1 : 0));
            pdc.set(keyFrequency, PersistentDataType.INTEGER, state.frequency());
        });
        render(item, state, cfg);
    }

    /** Met à jour nom, description et lueur d'après l'état (après /leqg reload par exemple). */
    public void render(ItemStack item, RadioState state, VoiceConfig cfg) {
        String preset = cfg.presetName(state.frequency());
        item.editMeta(meta -> {
            meta.itemName(name(state));
            meta.lore(lore(state, preset));
            meta.setMaxStackSize(1);
            meta.setEnchantmentGlintOverride(switch (cfg.glint()) {
                case ALWAYS -> true;
                case NEVER -> false;
                case WHEN_ON -> state.on();
            });
        });
    }

    /** Nom affiché (aussi dans la barre d'action quand on prend l'objet en main). */
    public static Component name(RadioState state) {
        return state.on()
                ? Msg.mm("<!i><aqua>📻 Talkie-walkie</aqua> <dark_gray>·</dark_gray> <green>canal <f></green>",
                Msg.p("f", state.frequency()))
                : Msg.mm("<!i><gray>📻 Talkie-walkie</gray> <dark_gray>(éteint)</dark_gray>");
    }

    /** Description de l'objet. */
    public static List<Component> lore(RadioState state, String presetName) {
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.mm("<dark_purple><i>« Une voix qui traverse la Brume. »"));
        lore.add(Component.empty());
        lore.add(state.on()
                ? Msg.mm("<!i><gray>État :</gray> <green>● Allumé")
                : Msg.mm("<!i><gray>État :</gray> <red>○ Éteint"));
        if (presetName != null && !presetName.isBlank()) {
            lore.add(Msg.mm("<!i><gray>Fréquence :</gray> <white><f></white> <dark_gray>— <n>",
                    Msg.p("f", state.frequency()), Msg.p("n", presetName)));
        } else {
            lore.add(Msg.mm("<!i><gray>Fréquence :</gray> <white><f>", Msg.p("f", state.frequency())));
        }
        lore.add(Component.empty());
        lore.add(Msg.mm("<!i><yellow>Clic droit</yellow> <gray>: allumer / éteindre"));
        lore.add(Msg.mm("<!i><yellow>Accroupi + clic droit</yellow> <gray>: changer de fréquence"));
        lore.add(Msg.mm("<!i><dark_gray>En main, tu parles dans le poste ;"));
        lore.add(Msg.mm("<!i><dark_gray>dans ton inventaire, tu écoutes la fréquence."));
        return lore;
    }

    /** Matériau de base (voix.yml), ECHO_SHARD si invalide. */
    public Material material(VoiceConfig cfg, Consumer<String> warn) {
        Material m = Material.matchMaterial(cfg.itemMaterial());
        if (m == null || !m.isItem() || m.isAir()) {
            warn.accept("radio.objet.materiau : « " + cfg.itemMaterial() + " » n'est pas un objet → ECHO_SHARD");
            return Material.ECHO_SHARD;
        }
        return m;
    }
}
