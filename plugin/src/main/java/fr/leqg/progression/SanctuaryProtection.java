package fr.leqg.progression;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Sanctuary;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.EndPortalFrame;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protection du Sanctuaire ({@link Sanctuary#isInside}) pour qui ne contourne pas les règles
 * (créatif, spectateur ou /leqg bypass) : casser/poser, seaux, explosions, feu, pistons, endermen,
 * piétinement, liquides et arbres qui débordent, outils qui transforment les blocs…
 *
 * <p>Exceptions voulues : poser des yeux de l'Ender dans les cadres du Sceau (sauf entre « leqg reset confirmer »
 * et le redémarrage) et entrer dans le portail. Le bloc du Cœur est indestructible, même en créatif. La protection
 * reste active pendant une remise à zéro en attente : l'ancien Sanctuaire est encore debout jusqu'au redémarrage.</p>
 */
final class SanctuaryProtection implements Listener {

    /** Objets dont l'usage sur un bloc le transforme (écorcer, labourer, chemin, cire, feu...). */
    private static final Set<Material> BLOCK_CHANGING_ITEMS = Set.of(Material.BONE_MEAL, Material.HONEYCOMB,
            Material.BRUSH, Material.FLINT_AND_STEEL, Material.FIRE_CHARGE, Material.SHEARS, Material.POTION,
            Material.SPLASH_POTION, Material.GLASS_BOTTLE);

    private final LeqgPlugin plugin;
    private final Map<UUID, Long> lastWarn = new ConcurrentHashMap<>();

    SanctuaryProtection(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    // ── utilitaires ──

    /**
     * Bloc dans la zone protégée. Aussi entre « leqg reset confirmer » et le redémarrage : l'ancien Sanctuaire est
     * encore debout (voir {@link Sanctuary#isStanding()}), personne ne doit pouvoir l'abîmer avant sa reconstruction.
     */
    private boolean inside(Block b) {
        Sanctuary s = plugin.sanctuary();
        if (b == null || !s.isStanding() || !b.getWorld().equals(s.world())) {
            return false;
        }
        int r = Sanctuary.HALF_SIZE + Sanctuary.PROTECTION_MARGIN;
        int dy = b.getY() - s.floorY();
        return Math.abs(b.getX() - s.centerX()) <= r && Math.abs(b.getZ() - s.centerZ()) <= r
                && dy >= -Sanctuary.PROTECTION_BELOW && dy <= Sanctuary.PROTECTION_ABOVE;
    }

    private boolean bypass(Player p) {
        return plugin.bypass().isBypassing(p);
    }

    private void warn(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastWarn.get(p.getUniqueId());
        if (last == null || now - last > 1500) {
            lastWarn.put(p.getUniqueId(), now);
            plugin.msg().actionBar(p, "<#c9b6ff>✦ Les Gardiens protègent le Sanctuaire.</#c9b6ff>");
        }
    }

    /** Message (dans le chat) d'un œil refusé par le Sceau de l'ancienne partie. */
    static final String SEAL_FROZEN = "<gray>La partie vient d'être remise à zéro : le Sceau ne se remplit plus."
            + " <white>Garde ton œil</white> pour la nouvelle aventure, au redémarrage du serveur.";

    /**
     * Entre « leqg reset confirmer » et le redémarrage, le Sceau de l'ancienne partie ne prend plus d'œil : la
     * reconstruction le referme (l'œil serait perdu) et le portail ne doit pas s'allumer pendant que tout est figé.
     */
    private boolean sealFrozen(Block b) {
        return plugin.state().isResetPending() && inside(b);
    }

    private void notice(Player p, String text) {
        long now = System.currentTimeMillis();
        Long last = lastWarn.get(p.getUniqueId());
        if (last == null || now - last > 1500) {
            lastWarn.put(p.getUniqueId(), now);
            plugin.msg().send(p, text);
        }
    }

    /** Cadre de portail dans lequel on vient de poser un œil (exception explicite). */
    private static boolean isEyeInsertion(Block b, org.bukkit.block.data.BlockData to) {
        return b.getType() == Material.END_PORTAL_FRAME && to instanceof EndPortalFrame f && f.hasEye();
    }

    // ── casser / poser ──

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (plugin.sanctuary().isCoeur(e.getBlock())) {
            e.setCancelled(true); // indestructible, même en créatif
            if (!bypass(e.getPlayer())) {
                warn(e.getPlayer());
            }
            return;
        }
        if (inside(e.getBlock()) && !bypass(e.getPlayer())) {
            e.setCancelled(true);
            warn(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        // Exception : poser un œil de l'Ender dans un cadre (Bukkit le signale comme une « pose » de bloc,
        // y compris l'allumage du portail qui suit, en pose multiple).
        Material placed = e.getBlockPlaced().getType();
        if (e.getItemInHand().getType() == Material.ENDER_EYE
                && (placed == Material.END_PORTAL_FRAME || placed == Material.END_PORTAL)) {
            if (sealFrozen(e.getBlockPlaced()) && !bypass(e.getPlayer())) {
                e.setCancelled(true);
                notice(e.getPlayer(), SEAL_FROZEN);
            }
            return;
        }
        if (inside(e.getBlockPlaced()) && !bypass(e.getPlayer())) {
            e.setCancelled(true);
            warn(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if ((inside(e.getBlock()) || inside(e.getBlockClicked())) && !bypass(e.getPlayer())) {
            e.setCancelled(true);
            warn(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if ((inside(e.getBlock()) || inside(e.getBlockClicked())) && !bypass(e.getPlayer())) {
            e.setCancelled(true);
            warn(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (inside(e.getBlock().getRelative(e.getBlockFace())) && (e.getPlayer() == null || !bypass(e.getPlayer()))) {
            e.setCancelled(true);
            if (e.getPlayer() != null) {
                warn(e.getPlayer());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        if (inside(e.getEntity().getLocation().getBlock())
                && !(e.getRemover() instanceof Player p && bypass(p))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent e) {
        if (e.getEntity() instanceof ArmorStand && inside(e.getBlock().getRelative(BlockFace.UP))
                && (e.getPlayer() == null || !bypass(e.getPlayer()))) {
            e.setCancelled(true);
            if (e.getPlayer() != null) {
                warn(e.getPlayer());
            }
        }
    }

    // ── interactions qui transforment un bloc, piétinement ──

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || !inside(b) || bypass(e.getPlayer())) {
            return;
        }
        if (e.getAction() == Action.PHYSICAL) {
            if (b.getType() == Material.FARMLAND || b.getType() == Material.TURTLE_EGG || b.getType() == Material.SNIFFER_EGG) {
                e.setCancelled(true);
            }
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack hand = e.getItem();
        if (hand == null) {
            if (Tag.FLOWER_POTS.isTagged(b.getType()) || Tag.CANDLES.isTagged(b.getType())
                    || Tag.CANDLE_CAKES.isTagged(b.getType())) {
                e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            }
            return;
        }
        Material m = hand.getType();
        if (BLOCK_CHANGING_ITEMS.contains(m) || Tag.ITEMS_AXES.isTagged(m) || Tag.ITEMS_SHOVELS.isTagged(m)
                || Tag.ITEMS_HOES.isTagged(m)) {
            e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            warn(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityInteract(EntityInteractEvent e) {
        Material t = e.getBlock().getType();
        if ((t == Material.FARMLAND || t == Material.TURTLE_EGG || t == Material.SNIFFER_EGG) && inside(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (!inside(e.getBlock())) {
            return;
        }
        if (isEyeInsertion(e.getBlock(), e.getBlockData())) {
            // Paper 26.3 signale ici l'œil posé par un joueur (EnderEyeItem → EntityChangeBlockEvent)
            if (!sealFrozen(e.getBlock())) {
                return; // exception : yeux de l'Ender dans les cadres du Sceau
            }
            if (e.getEntity() instanceof Player p && !bypass(p)) {
                e.setCancelled(true);
                notice(p, SEAL_FROZEN);
                return;
            }
        }
        if (e.getEntity() instanceof Player p && bypass(p)) {
            return;
        }
        e.setCancelled(true); // endermen, ravageurs, wither, moutons, outils...
    }

    // ── explosions ──

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(this::inside);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(this::inside);
    }

    // ── feu ──

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (inside(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (inside(e.getBlock()) && !(e.getPlayer() != null && bypass(e.getPlayer()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (inside(e.getBlock()) && (e.getSource().getType() == Material.FIRE || e.getNewState().getType() == Material.FIRE
                || e.getSource().getType() == Material.SOUL_FIRE)) {
            e.setCancelled(true);
        }
    }

    // ── pistons ──

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (affects(e.getBlocks(), e.getDirection()) || inside(e.getBlock().getRelative(e.getDirection()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (affects(e.getBlocks(), e.getDirection())) {
            e.setCancelled(true);
        }
    }

    private boolean affects(List<Block> moved, BlockFace dir) {
        for (Block b : moved) {
            if (inside(b) || inside(b.getRelative(dir))) {
                return true;
            }
        }
        return false;
    }

    // ── nature qui déborde dans le Sanctuaire ──

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (inside(e.getToBlock()) && !inside(e.getBlock())) {
            e.setCancelled(true); // eau / lave versées juste à côté
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (e.getBlock().getBlockData() instanceof Directional d && inside(e.getBlock().getRelative(d.getFacing()))
                && !inside(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent e) {
        e.getBlocks().removeIf(s -> inside(s.getBlock()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent e) {
        e.getBlocks().removeIf(s -> inside(s.getBlock()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onForm(BlockFormEvent e) {
        // neige/glace naturelles, obsidienne… (EntityBlockFormEvent : bonhomme de neige, semelles givrantes)
        if (inside(e.getBlock())) {
            BlockState ns = e.getNewState();
            if (e instanceof EntityBlockFormEvent || ns.getType() == Material.SNOW || ns.getType() == Material.ICE
                    || ns.getType() == Material.FROSTED_ICE || ns.getType() == Material.OBSIDIAN
                    || ns.getType() == Material.COBBLESTONE || ns.getType() == Material.STONE) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        // le corail, la glace ou la terre labourée ne « s'effacent » pas dans le Sanctuaire
        if (inside(e.getBlock()) && e.getBlock().getType() != Material.FIRE && e.getBlock().getType() != Material.SNOW) {
            e.setCancelled(true);
        }
    }

    // ── le Sanctuaire est un refuge : on y réapparaît, les monstres n'y chassent pas ──

    /**
     * Un monstre ne prend pas pour cible un joueur qui se tient dans le Sanctuaire (sauf si ce joueur
     * vient de l'attaquer). Sans cela, la nuit, un Éveillé qui réapparaît les mains vides au Sanctuaire
     * pouvait être tué aussitôt par les zombies venus de la Brume.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent e) {
        if (e.getEntity() instanceof Enemy && e.getTarget() instanceof Player p
                && e.getReason() != EntityTargetEvent.TargetReason.TARGET_ATTACKED_ENTITY
                && plugin.sanctuary().isInside(p.getLocation())) {
            e.setCancelled(true);
        }
    }

    /** Appelé toutes les 2 s : les monstres qui poursuivaient un joueur jusque dans le Sanctuaire renoncent. */
    void calmMonsters() {
        Sanctuary s = plugin.sanctuary();
        if (!s.isStanding()) {
            return;
        }
        Location c = s.at(0.5, 1, 0.5);
        World w = c.getWorld();
        if (w == null || !w.isChunkLoaded(c.getBlockX() >> 4, c.getBlockZ() >> 4)) {
            return;
        }
        for (Mob m : w.getNearbyEntitiesByType(Mob.class, c, 32)) {
            if (m instanceof Enemy && m.getTarget() instanceof Player p && s.isInside(p.getLocation())) {
                m.setTarget(null);
            }
        }
    }
}
