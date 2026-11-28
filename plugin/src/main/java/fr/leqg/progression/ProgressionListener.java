package fr.leqg.progression;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

/** Événements du module progression (hors protection du Sanctuaire). */
final class ProgressionListener implements Listener {

    private final LeqgPlugin plugin;
    private final ProgressionModule module;

    ProgressionListener(LeqgPlugin plugin, ProgressionModule module) {
        this.plugin = plugin;
        this.module = module;
    }

    // ── le Cœur ──

    /**
     * Clic droit sur le Cœur : menu des offrandes. Si une règle passée avant a déjà refusé l'usage du bloc (ex. le
     * module monde, au plus bas niveau de priorité, pour le clic qui suit un clic sur un Gardien dans le même tick),
     * le menu ne s'ouvre pas ; l'événement reste annulé dans tous les cas (rien ne se pose contre le Cœur).
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block b = e.getClickedBlock();
        if (b == null || !plugin.sanctuary().isCoeur(b)) {
            return;
        }
        boolean refusedBefore = e.useInteractedBlock() == Event.Result.DENY;
        e.setCancelled(true); // pas de bloc posé contre le Cœur, pas d'usage d'objet
        if (e.getHand() == EquipmentSlot.HAND && !refusedBefore) {
            module.openCoeurMenu(e.getPlayer());
        }
    }

    // ── le menu ──

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof CoeurMenu menu)) {
            return;
        }
        e.setCancelled(true); // rien ne se prend ni ne se pose dans ce menu
        if (e.getClickedInventory() != null && e.getClickedInventory().equals(e.getView().getTopInventory())
                && e.getWhoClicked() instanceof Player p) {
            menu.click(p, e.getRawSlot(), e.getClick());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof CoeurMenu) {
            e.setCancelled(true);
        }
    }

    // ── joueurs ──

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        module.onJoin(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        module.onQuit(e.getPlayer());
        module.hud().detach(e.getPlayer());
        module.refreshHud();
    }

    /** Réapparition après l'écran de mort : les récompenses mises de côté qui attendaient ce moment (voir le module). */
    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent e) {
        module.onRespawn(e.getPlayer());
    }

    // ── affichages : supprimer les restes éventuels (crash, ancienne version...) ──

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        // (les affichages actuels sont recréés par la tâche périodique dès que leur chunk est chargé)
        for (Entity en : e.getEntities()) {
            if (Displays.roleOf(en) != null && !module.displays().isCurrent(en)) {
                en.remove();
            }
        }
    }

    // ── victoire ──

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDragonDeath(EntityDeathEvent e) {
        if (e.getEntity() instanceof EnderDragon && e.getEntity().getWorld().getEnvironment() == World.Environment.THE_END
                && !plugin.state().isVictory()) {
            plugin.getLogger().info("L'Ombre Ailée (Dragon de l'End) est morte : victoire !");
            module.triggerVictory(false);
        }
    }

    /** Les feux d'artifice de la victoire ne blessent personne. */
    @EventHandler(ignoreCancelled = true)
    public void onFireworkDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Firework fw && ProgressionModule.ROLE_FIREWORK.equals(
                fw.getPersistentDataContainer().get(Keys.ENTITY_ROLE, PersistentDataType.STRING))) {
            e.setCancelled(true);
        }
    }
}
