package fr.leqg.social.voice;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Menu de fréquence du talkie-walkie (4 rangées) :
 * <pre>
 *  . . . . [radio] . . . .
 *  . [−10] [−1] . [canal] . [+1] [+10] .
 *  . [préréglages × 7 ...............] .
 *  . . . [on/off] [aide] [fermer] . . .
 * </pre>
 * Il modifie la radio tenue dans la main {@link #hand} au moment de l'ouverture. Aucun objet ne peut
 * en être retiré (tous les clics sont annulés par {@link RadioListener}).
 */
public final class RadioMenu implements InventoryHolder {

    public static final int SIZE = 36;
    static final int SLOT_PREVIEW = 4;
    static final int SLOT_MINUS_10 = 10;
    static final int SLOT_MINUS_1 = 11;
    static final int SLOT_DIAL = 13;
    static final int SLOT_PLUS_1 = 15;
    static final int SLOT_PLUS_10 = 16;
    static final int PRESET_FIRST = 19;
    static final int SLOT_TOGGLE = 30;
    static final int SLOT_HELP = 31;
    static final int SLOT_CLOSE = 32;

    private final VoiceModule module;
    private final UUID viewer;
    private final EquipmentSlot hand;
    private final List<VoiceConfig.Preset> presets;
    private final Inventory inventory;

    RadioMenu(VoiceModule module, Player player, EquipmentSlot hand) {
        this.module = module;
        this.viewer = player.getUniqueId();
        this.hand = hand;
        this.presets = module.config().presets();
        this.inventory = Bukkit.createInventory(this, SIZE,
                Msg.mm("<dark_aqua>📻 Talkie-walkie</dark_aqua> <dark_gray>— fréquence"));
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public UUID viewer() {
        return viewer;
    }

    public EquipmentSlot hand() {
        return hand;
    }

    /** Ouvre le menu (thread principal). */
    void open(Player player, RadioState state) {
        render(state);
        player.openInventory(inventory);
    }

    /** Redessine tout le menu pour cet état. */
    void render(RadioState state) {
        ItemStack filler = button(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        filler.editMeta(m -> m.setHideTooltip(true));
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        VoiceConfig cfg = module.config();
        // simple image de la radio (SANS le marqueur PDC : ce n'est pas une vraie radio, rien à voler)
        ItemStack preview = ItemStack.of(module.items().material(cfg, w -> {
        }));
        module.items().render(preview, state, cfg, module.packShown(viewer));
        inventory.setItem(SLOT_PREVIEW, preview);

        inventory.setItem(SLOT_MINUS_10, button(Material.RED_STAINED_GLASS_PANE, "<red><b>− 10",
                List.of("<gray>Canal " + Frequencies.step(state.frequency(), -10))));
        inventory.setItem(SLOT_MINUS_1, button(Material.PINK_STAINED_GLASS_PANE, "<light_purple><b>− 1",
                List.of("<gray>Canal " + Frequencies.step(state.frequency(), -1))));
        inventory.setItem(SLOT_PLUS_1, button(Material.LIME_STAINED_GLASS_PANE, "<green><b>+ 1",
                List.of("<gray>Canal " + Frequencies.step(state.frequency(), 1))));
        inventory.setItem(SLOT_PLUS_10, button(Material.GREEN_STAINED_GLASS_PANE, "<dark_green><b>+ 10",
                List.of("<gray>Canal " + Frequencies.step(state.frequency(), 10))));

        // la molette : la quantité affiche le numéro du canal (1 à 99)
        String preset = cfg.presetName(state.frequency());
        List<String> dialLore = new ArrayList<>();
        if (preset != null) {
            dialLore.add("<gray>« " + escape(preset) + " »");
        }
        dialLore.add("<dark_gray>La molette fait le tour : 99 → 1");
        ItemStack dial = button(Material.CLOCK, "<white>Canal <aqua><b>" + state.frequency(), dialLore);
        dial.editMeta(m -> m.setMaxStackSize(99));
        dial.setAmount(state.frequency());
        inventory.setItem(SLOT_DIAL, dial);

        for (int i = 0; i < presets.size() && i < VoiceConfig.MAX_PRESETS; i++) {
            VoiceConfig.Preset p = presets.get(i);
            Material icon = Material.matchMaterial(p.icon());
            if (icon == null || !icon.isItem() || icon.isAir()) {
                icon = Material.PAPER;
            }
            boolean current = p.frequency() == state.frequency();
            String name = (current ? "<green>▶ " : "<yellow>") + "Canal " + p.frequency()
                    + (p.name().isBlank() ? "" : " <gray>— <white>" + escape(p.name()));
            ItemStack b = button(icon, name, List.of(current ? "<green>Canal actuel" : "<gray>Clic : régler sur " + p.frequency()));
            if (current) {
                b.editMeta(m -> m.setEnchantmentGlintOverride(true));
            }
            inventory.setItem(PRESET_FIRST + i, b);
        }

        inventory.setItem(SLOT_TOGGLE, state.on()
                ? button(Material.LIME_DYE, "<green><b>● Allumé", List.of("<gray>Clic : éteindre le poste"))
                : button(Material.GRAY_DYE, "<red><b>○ Éteint", List.of("<gray>Clic : allumer le poste")));
        inventory.setItem(SLOT_HELP, button(Material.BOOK, "<gold>Comment ça marche ?", List.of(
                "<gray>Tiens le talkie-walkie <white>en main</white> et parle :",
                "<gray>tous ceux qui ont un poste <white>allumé</white> sur le",
                "<gray>même canal t'entendent, de très loin.",
                "",
                "<gray>Dans ton inventaire, il reste à l'écoute.",
                "<dark_gray>Le mod Simple Voice Chat est nécessaire.")));
        inventory.setItem(SLOT_CLOSE, button(Material.BARRIER, "<red>Fermer", List.of()));
    }

    /** Clic dans le menu (déjà annulé). */
    void click(Player player, int slot) {
        switch (slot) {
            case SLOT_MINUS_10 -> module.menuChange(player, this, st -> st.withFrequency(Frequencies.step(st.frequency(), -10)));
            case SLOT_MINUS_1 -> module.menuChange(player, this, st -> st.withFrequency(Frequencies.step(st.frequency(), -1)));
            case SLOT_PLUS_1 -> module.menuChange(player, this, st -> st.withFrequency(Frequencies.step(st.frequency(), 1)));
            case SLOT_PLUS_10 -> module.menuChange(player, this, st -> st.withFrequency(Frequencies.step(st.frequency(), 10)));
            case SLOT_TOGGLE -> module.menuChange(player, this, RadioState::toggled);
            case SLOT_CLOSE -> player.closeInventory();
            default -> {
                int index = slot - PRESET_FIRST;
                if (index >= 0 && index < presets.size() && index < VoiceConfig.MAX_PRESETS) {
                    int f = presets.get(index).frequency();
                    module.menuChange(player, this, st -> st.withFrequency(f));
                }
            }
        }
    }

    private static ItemStack button(Material material, String nameMiniMessage, List<String> loreMiniMessage) {
        ItemStack item = ItemStack.of(material);
        item.editMeta(meta -> {
            meta.itemName(Msg.mm("<!i>" + nameMiniMessage));
            List<Component> lore = new ArrayList<>();
            for (String line : loreMiniMessage) {
                lore.add(line.isEmpty() ? Component.empty() : Msg.mm("<!i>" + line));
            }
            meta.lore(lore);
        });
        return item;
    }

    /** Les noms de préréglages viennent de la config : on neutralise les balises MiniMessage. */
    private static String escape(String text) {
        return Msg.mini().escapeTags(text);
    }
}
