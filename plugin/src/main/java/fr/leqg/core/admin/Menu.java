package fr.leqg.core.admin;

import fr.leqg.core.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Un menu coffre du menu admin. Reconnu par son « propriétaire » d'inventaire ({@link InventoryHolder}) : tous les
 * clics et glissés y sont annulés ({@link AdminMenus}), rien ne peut en sortir. Chaque case a son action ; le
 * contenu est redessiné par {@link #render()} (après une action, pour montrer le nouvel état).
 */
final class Menu implements InventoryHolder {

    /** Action d'une case (thread principal, au tick qui suit le clic). */
    interface Action {
        void run(Player admin, ClickType click);
    }

    private final String id;
    private final @Nullable UUID target;
    private final Inventory inventory;
    private final Consumer<Menu> renderer;
    private final Map<Integer, Action> actions = new HashMap<>();
    /** L'admin qui a ouvert ce menu (chaque ouverture crée son menu). */
    private @Nullable UUID viewer;

    Menu(String id, int rows, String titleMiniMessage, @Nullable UUID target, Consumer<Menu> renderer) {
        this.id = id;
        this.target = target;
        this.renderer = renderer;
        this.inventory = Bukkit.createInventory(this, rows * 9, Msg.mm(titleMiniMessage));
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    /** Nom du menu (« principal », « joueurs », « joueur »…), pour les journaux et les tests. */
    String id() {
        return id;
    }

    /** Le joueur concerné (menus d'un joueur), sinon null. */
    @Nullable UUID target() {
        return target;
    }

    int size() {
        return inventory.getSize();
    }

    /** Vide puis redessine le menu. */
    void render() {
        actions.clear();
        // vitres noires : on ne les confond pas avec une case vide (vues d'inventaire)
        ItemStack filler = button(Material.BLACK_STAINED_GLASS_PANE, " ");
        filler.editMeta(m -> m.setHideTooltip(true));
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }
        renderer.accept(this);
    }

    /** L'admin qui a ouvert ce menu, ou null avant l'ouverture. */
    @Nullable UUID viewer() {
        return viewer;
    }

    /** Ouvre le menu (dessiné à neuf pour cet admin). */
    void open(Player admin) {
        viewer = admin.getUniqueId();
        render();
        admin.openInventory(inventory);
    }

    void set(int slot, ItemStack item, @Nullable Action action) {
        inventory.setItem(slot, item);
        if (action == null) {
            actions.remove(slot);
        } else {
            actions.put(slot, action);
        }
    }

    void set(int slot, ItemStack item) {
        set(slot, item, null);
    }

    /**
     * Les clics qui déclenchent un bouton : clic gauche ou droit, avec ou sans Maj. Une touche (chiffre de la barre
     * d'objets, Q pour jeter, F pour la main secondaire) ou un double-clic sur un bouton ne fait rien : l'admin
     * qui tape une touche au-dessus de « Mode Créatif » ou de « Soigner » ne lance pas l'action sans le vouloir.
     */
    static boolean pressesButton(ClickType click) {
        return click == ClickType.LEFT || click == ClickType.RIGHT
                || click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT;
    }

    /** Clic dans le menu (déjà annulé). */
    void click(Player admin, int slot, ClickType click) {
        Action a = actions.get(slot);
        if (a != null) {
            a.run(admin, click);
        }
    }

    boolean hasAction(int slot) {
        return actions.containsKey(slot);
    }

    // ── objets du menu ──

    /** Un bouton : nom et lignes en MiniMessage (sans italique). */
    static ItemStack button(Material material, String nameMiniMessage, String... loreMiniMessage) {
        return button(ItemStack.of(material), nameMiniMessage, List.of(loreMiniMessage));
    }

    static ItemStack button(ItemStack item, String nameMiniMessage, List<String> loreMiniMessage) {
        item.editMeta(meta -> {
            meta.itemName(Msg.mm("<!i>" + nameMiniMessage));
            List<Component> lore = new ArrayList<>();
            for (String line : loreMiniMessage) {
                lore.add(line.isEmpty() ? Component.empty() : Msg.mm("<!i>" + line));
            }
            meta.lore(lore);
        });
        // une épée ou une pioche (difficulté, mode de jeu, Chunky) n'affiche pas « Dans la main principale : … »
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY,
                TooltipDisplay.tooltipDisplay().addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        return item;
    }

    /** Le bouton brille (option choisie, état actif). */
    static ItemStack glow(ItemStack item) {
        item.editMeta(m -> m.setEnchantmentGlintOverride(true));
        return item;
    }

    /** Un texte venu d'un joueur ou d'un fichier, sans balises MiniMessage. */
    static String esc(String text) {
        return Msg.mini().escapeTags(text == null ? "" : text);
    }
}
