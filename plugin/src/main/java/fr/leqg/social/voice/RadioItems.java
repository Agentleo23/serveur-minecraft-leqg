package fr.leqg.social.voice;

import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * L'objet « Talkie-walkie » : création, lecture et affichage (nom, description, modèle 3D, lueur).
 *
 * <p>L'état vit dans le PersistentDataContainer de l'objet : {@code leqg:radio} (marqueur),
 * {@code leqg:radio_allumee} (0/1) et {@code leqg:radio_frequence} (1–99). L'objet porte aussi
 * {@link Keys#CUSTOM_ITEM} (objet spécial LEQG) et ne s'empile pas (une radio = un état).</p>
 *
 * <p>Apparence : le composant {@code custom_model_data} porte le texte {@value #MODEL_OFF} (éteint) ou
 * {@value #MODEL_ON} (allumé), que le pack de ressources LEQG (client/ressources/) transforme en vrai talkie-walkie
 * en 3D ; sans le pack, c'est un éclat d'écho. La lueur (reflet enchanté, qui colorerait tout le modèle 3D en
 * violet) n'est mise que pour un joueur qui n'a pas le pack ; le nom dit toujours « (allumé) » ou « (éteint) ».
 * Un talkie-walkie d'avant la 2.1.0 reçoit son composant au prochain rendu ({@link #needsRender}).</p>
 *
 * <p>Thread principal uniquement (API Bukkit).</p>
 */
public final class RadioItems {

    private final NamespacedKey keyRadio = Keys.of("radio");
    private final NamespacedKey keyOn = Keys.of("radio_allumee");
    private final NamespacedKey keyFrequency = Keys.of("radio_frequence");

    /** Textes {@code custom_model_data} lus par le pack de ressources (assets/minecraft/items/echo_shard.json). */
    public static final String MODEL_OFF = "leqg:talkie";
    public static final String MODEL_ON = "leqg:talkie_allume";
    /**
     * La radio de la meute du Loup-Garou (2.5.3) : un colorant rouge que le pack transforme en talkie-walkie rouge
     * (assets/minecraft/items/red_dye.json).
     */
    public static final String MODEL_MEUTE_OFF = "leqg:talkie_meute";
    public static final String MODEL_MEUTE_ON = "leqg:talkie_meute_allume";

    /** true si c'est un talkie-walkie LEQG (quel que soit son matériau). */
    public boolean isRadio(ItemStack item) {
        return item != null && !item.isEmpty() && item.getPersistentDataContainer().has(keyRadio);
    }

    /**
     * Comme {@link #read} mais réservé à la boucle de l'instantané (tous les 4 ticks, tout l'inventaire de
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

    /**
     * Fabrique un talkie-walkie neuf.
     *
     * @param packShown le joueur qui le reçoit a le pack de ressources LEQG (false si inconnu : résultat de recette)
     */
    public ItemStack create(VoiceConfig cfg, RadioState state, boolean packShown, Consumer<String> warn) {
        ItemStack item = ItemStack.of(material(cfg, warn));
        item.editPersistentDataContainer(pdc -> pdc.set(keyRadio, PersistentDataType.BYTE, (byte) 1));
        Keys.markCustom(item);
        write(item, state, cfg, packShown);
        return item;
    }

    /** Écrit l'état dans l'objet et met à jour son apparence. */
    public void write(ItemStack item, RadioState state, VoiceConfig cfg, boolean packShown) {
        item.editPersistentDataContainer(pdc -> {
            pdc.set(keyRadio, PersistentDataType.BYTE, (byte) 1);
            pdc.set(keyOn, PersistentDataType.BYTE, (byte) (state.on() ? 1 : 0));
            pdc.set(keyFrequency, PersistentDataType.INTEGER, state.frequency());
        });
        render(item, state, cfg, packShown);
    }

    /**
     * Met à jour nom, description, modèle 3D et lueur d'après l'état (après /leqg reload par exemple).
     *
     * @param packShown celui qui le porte a chargé le pack de ressources LEQG : pas de lueur
     */
    public void render(ItemStack item, RadioState state, VoiceConfig cfg, boolean packShown) {
        String preset = cfg.presetName(state.frequency());
        item.editMeta(meta -> {
            meta.itemName(name(state));
            meta.lore(lore(state, preset));
            meta.setMaxStackSize(1);
            CustomModelDataComponent model = meta.getCustomModelDataComponent();
            model.setStrings(List.of(model(state)));
            meta.setCustomModelDataComponent(model);
            meta.setEnchantmentGlintOverride(glint(cfg.glint(), state.on(), packShown));
        });
    }

    /**
     * true si l'objet n'a pas encore l'apparence voulue (talkie-walkie d'avant la 2.1.0 sans modèle 3D, lueur
     * d'un porteur qui n'a pas le même pack) : évite de renvoyer la case au joueur pour rien.
     */
    public boolean needsRender(ItemStack item, RadioState state, VoiceConfig cfg, boolean packShown) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasCustomModelDataComponent()
                || !List.of(model(state)).equals(meta.getCustomModelDataComponent().getStrings())) {
            return true;
        }
        return !Boolean.valueOf(glint(cfg.glint(), state.on(), packShown)).equals(meta.getEnchantmentGlintOverride());
    }

    /** Texte {@code custom_model_data} du modèle 3D : {@value #MODEL_ON} ou {@value #MODEL_OFF}. */
    public static String model(RadioState state) {
        return state.on() ? MODEL_ON : MODEL_OFF;
    }

    /** Lueur : jamais avec le pack de ressources (le modèle 3D montre l'état), sinon selon voix.yml. */
    public static boolean glint(VoiceConfig.Glint glint, boolean on, boolean packShown) {
        if (packShown) {
            return false;
        }
        return switch (glint) {
            case ALWAYS -> true;
            case NEVER -> false;
            case WHEN_ON -> on;
        };
    }

    /** Nom affiché (aussi dans la barre d'action quand on prend l'objet en main). */
    public static Component name(RadioState state) {
        return state.on()
                ? Msg.mm("<!i><aqua>📻 Talkie-walkie</aqua> <green>(allumé)</green> <dark_gray>·</dark_gray> <green>canal <f></green>",
                Msg.p("f", state.frequency()))
                : Msg.mm("<!i><gray>📻 Talkie-walkie</gray> <dark_gray>(éteint)</dark_gray>");
    }

    /** Description de l'objet. */
    public static List<Component> lore(RadioState state, String presetName) {
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.mm("<dark_purple><i>« Une voix qui porte loin. »"));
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
