package fr.leqg.social.voice;

import com.destroystokyo.paper.event.inventory.PrepareResultEvent;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.Crafter;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.EnumSet;
import java.util.Set;

/**
 * Écouteurs du talkie-walkie : clic droit (allumer / menu), menu de fréquence, et blocage de toute
 * utilisation de la radio comme ingrédient vanilla (établi, crafteur, enclume, forge, meule, four...).
 */
final class RadioListener implements Listener {

    /** Blocs « utilisables » sans entité de bloc : un clic droit dessus doit garder son effet vanilla. */
    private static final Set<Material> INTERACTIVE = EnumSet.of(
            Material.CRAFTING_TABLE, Material.STONECUTTER, Material.GRINDSTONE, Material.LOOM,
            Material.CARTOGRAPHY_TABLE, Material.SMITHING_TABLE, Material.LEVER, Material.NOTE_BLOCK,
            Material.REPEATER, Material.COMPARATOR, Material.DAYLIGHT_DETECTOR, Material.RESPAWN_ANCHOR,
            Material.COMPOSTER, Material.CAKE, Material.DRAGON_EGG, Material.TARGET);

    private final VoiceModule module;

    RadioListener(VoiceModule module) {
        this.module = module;
    }

    // ════════════════════════════════════════════════════════════
    //  Clic droit avec la radio
    // ════════════════════════════════════════════════════════════

    // Pas de ignoreCancelled : Bukkit marque « annulés » les clics dans le vide (RIGHT_CLICK_AIR).
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        EquipmentSlot hand = event.getHand();
        ItemStack item = event.getItem();
        if (hand == null || !module.items().isRadio(item)) {
            return;
        }
        Player player = event.getPlayer();
        module.context().debug(() -> "Clic droit radio de " + player.getName() + " : " + action + ", main " + hand
                + ", accroupi " + player.isSneaking() + ", objet " + event.useItemInHand() + ", bloc " + event.useInteractedBlock()
                + (event.getClickedBlock() == null ? "" : " (" + event.getClickedBlock().getType() + ")"));
        if (hand == EquipmentSlot.OFF_HAND && module.items().isRadio(player.getInventory().getItemInMainHand())) {
            event.setUseItemInHand(Event.Result.DENY); // la main principale a déjà réagi
            return;
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            // une autre règle (un autre plugin, une protection...) a interdit l'utilisation de l'objet ici : le
            // talkie ne doit pas s'allumer ou s'éteindre en même temps que cette autre action
            return;
        }
        boolean sneaking = player.isSneaking();
        // Un clic dans le vide peut arriver en RIGHT_CLICK_BLOCK avec le bloc déjà refusé (lancer de rayon du
        // serveur) : le bloc ne réagira pas, donc la radio doit réagir.
        if (action == Action.RIGHT_CLICK_BLOCK && !sneaking && event.useInteractedBlock() != Event.Result.DENY
                && isInteractive(event.getClickedBlock())) {
            return; // porte, coffre, établi... : on laisse le bloc réagir normalement
        }
        event.setUseItemInHand(Event.Result.DENY);
        if (action == Action.RIGHT_CLICK_BLOCK) {
            event.setUseInteractedBlock(Event.Result.DENY);
        }
        if (!module.debounce(player)) {
            return; // double événement d'un même clic
        }
        if (sneaking) {
            module.openMenu(player, hand);
        } else {
            module.toggle(player, hand);
        }
        if (module.plugin().calqueJeu().joue(player.getUniqueId())) {
            // Loup-Garou (§ 7.4) : le talkie normal ne marche pas pendant la partie ; on le dit après son propre message
            module.plugin().getServer().getScheduler().runTaskLater(module.plugin(), () -> module.msg().actionBar(player,
                    4000, "<red>📻 Talkie-walkie coupé pendant la partie de Loup-Garou</red> <gray>: utilise la radio du"
                            + " jeu."), 25L);
        }
    }

    private boolean isInteractive(Block block) {
        if (block == null) {
            return false;
        }
        Material m = block.getType();
        if (INTERACTIVE.contains(m) || Tag.DOORS.isTagged(m) || Tag.TRAPDOORS.isTagged(m) || Tag.FENCE_GATES.isTagged(m)
                || Tag.BUTTONS.isTagged(m) || Tag.BEDS.isTagged(m) || Tag.ANVIL.isTagged(m) || Tag.CAULDRONS.isTagged(m)
                || Tag.CANDLE_CAKES.isTagged(m) || Tag.FLOWER_POTS.isTagged(m) || Tag.SHULKER_BOXES.isTagged(m)) {
            return true;
        }
        // coffres, fours, tonneaux, panneaux, pupitres, jukebox, balises, alambics, cloches...
        return block.getState(false) instanceof TileState;
    }

    // ════════════════════════════════════════════════════════════
    //  Menu de fréquence
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH)
    public void onMenuClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder(false);
        if (!(holder instanceof RadioMenu menu)) {
            return;
        }
        event.setCancelled(true); // rien ne sort, rien ne rentre
        if (!(event.getWhoClicked() instanceof Player player) || !player.getUniqueId().equals(menu.viewer())) {
            return;
        }
        int raw = event.getRawSlot();
        if (raw >= 0 && raw < RadioMenu.SIZE) {
            menu.click(player, raw);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof RadioMenu) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Jamais un ingrédient vanilla
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        for (ItemStack it : event.getInventory().getMatrix()) {
            if (module.items().isRadio(it)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState(false) instanceof Crafter crafter && containsRadio(crafter.getInventory())) {
            event.setCancelled(true);
        }
    }

    /** Enclume, table de forgeron, meule, métier à tisser, table de cartographie, tailleur de pierre. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareResult(PrepareResultEvent event) {
        if (containsRadio(event.getInventory())) {
            event.setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFuel(FurnaceBurnEvent event) {
        if (module.items().isRadio(event.getFuel())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCook(BlockCookEvent event) {
        if (module.items().isRadio(event.getSource())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        if (containsRadio(event.getContents())) {
            event.setCancelled(true);
        }
    }

    private boolean containsRadio(Inventory inventory) {
        for (ItemStack it : inventory.getContents()) {
            if (module.items().isRadio(it)) {
                return true;
            }
        }
        return false;
    }

    // ════════════════════════════════════════════════════════════
    //  Connexion / déconnexion
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        module.onJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        module.onQuit(event.getPlayer());
    }

    // ════════════════════════════════════════════════════════════
    //  Pack de ressources et apparence (modèle 3D, lueur)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        module.packOffer().onStatus(event);
    }

    /** Un talkie-walkie ramassé par terre prend l'apparence voulue chez son nouveau porteur. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && module.items().isRadio(event.getItem().getItemStack())) {
            org.bukkit.Bukkit.getScheduler().runTask(module.plugin(), () -> module.refreshRadios(player));
        }
    }

    /** Un talkie-walkie sorti d'un coffre (ou d'un autre inventaire) : apparence mise à jour à la fermeture. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player && !(event.getInventory().getHolder(false) instanceof RadioMenu)) {
            module.refreshRadios(player);
        }
    }
}
