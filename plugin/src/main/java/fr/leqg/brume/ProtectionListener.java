package fr.leqg.brume;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Interactions à travers la frontière : rien ne se casse, se pose, se vide, s'allume, ne coule, ne pousse ni
 * n'explose dans un chunk verrouillé depuis la zone libre. Ce qui se passe naturellement À L'INTÉRIEUR de la
 * Brume (eau, feu de foudre, créatures…) n'est pas touché.
 */
final class ProtectionListener implements Listener {

    /**
     * Objets qu'on peut utiliser « en l'air » même en visant un bloc de la Brume (arc, nourriture, potions…) :
     * leur usage ne modifie pas le bloc visé.
     */
    private static final Set<Material> HARMLESS_IN_HAND = EnumSet.of(
            Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.SHIELD, Material.FISHING_ROD,
            Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION, Material.EXPERIENCE_BOTTLE,
            Material.SNOWBALL, Material.EGG, Material.ENDER_PEARL, Material.WIND_CHARGE, Material.SPYGLASS,
            Material.GOAT_HORN, Material.MILK_BUCKET, Material.TOTEM_OF_UNDYING, Material.WRITABLE_BOOK,
            Material.WRITTEN_BOOK, Material.KNOWLEDGE_BOOK, Material.FIREWORK_ROCKET, Material.ELYTRA,
            Material.BUCKET, Material.WATER_BUCKET, Material.LAVA_BUCKET, Material.POWDER_SNOW_BUCKET,
            Material.COD_BUCKET, Material.SALMON_BUCKET, Material.PUFFERFISH_BUCKET, Material.TROPICAL_FISH_BUCKET,
            Material.AXOLOTL_BUCKET, Material.TADPOLE_BUCKET, Material.MAP, Material.FILLED_MAP, Material.CLOCK
    );

    private final BrumeModule module;
    private final Territory t;

    ProtectionListener(BrumeModule module) {
        this.module = module;
        this.t = module.territory();
    }

    /**
     * true si le joueur ne doit pas toucher ce bloc (chunk verrouillé, pas de bypass). Affiche le message
     * (avec délai anti-spam). Un joueur null = cause naturelle → seulement le test du chunk.
     */
    private boolean denied(@Nullable Player p, Block b) {
        if (!t.locked(b)) {
            return false;
        }
        if (p != null) {
            if (module.bypass(p)) {
                return false;
            }
            module.actionBar(p, "bloc-protege", module.cfg().messageCooldownMs);
        }
        return true;
    }

    private boolean denied(@Nullable Player p, Entity target) {
        return denied(p, target.getLocation().getBlock());
    }

    /** Joueur responsable d'un dégât (direct ou par projectile), ou null. */
    private static @Nullable Player playerBehind(@Nullable Entity e) {
        if (e instanceof Player p) {
            return p;
        }
        if (e instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    private static boolean sameChunk(Block a, Block b) {
        return (a.getX() >> 4) == (b.getX() >> 4) && (a.getZ() >> 4) == (b.getZ() >> 4);
    }

    // ════════════════════════════════════════════════════════════
    //  Actions directes des joueurs
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (denied(e.getPlayer(), e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (denied(e.getPlayer(), e.getBlockPlaced())) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof BlockMultiPlaceEvent multi) { // lit, porte, plante haute… qui déborderait dans la Brume
            for (BlockState s : multi.getReplacedBlockStates()) {
                if (denied(e.getPlayer(), s.getBlock())) {
                    e.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (denied(e.getPlayer(), e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (denied(e.getPlayer(), e.getBlock()) || denied(e.getPlayer(), e.getBlockClicked())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEntity(PlayerBucketEntityEvent e) {
        if (denied(e.getPlayer(), e.getEntity())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || !t.locked(b)) {
            return;
        }
        Player p = e.getPlayer();
        if (module.bypass(p)) {
            return;
        }
        switch (e.getAction()) {
            case LEFT_CLICK_BLOCK -> {
                e.setCancelled(true); // le bloc ne commence même pas à se casser
                module.actionBar(p, "bloc-protege", module.cfg().messageCooldownMs);
            }
            case PHYSICAL -> e.setCancelled(true);
            case RIGHT_CLICK_BLOCK -> {
                // le bloc visé ne réagit pas (coffre, porte, levier, lit…)
                e.setUseInteractedBlock(Event.Result.DENY);
                ItemStack item = e.getItem();
                if (item != null && !item.isEmpty() && !harmlessInHand(item.getType())) {
                    e.setUseItemInHand(Event.Result.DENY); // poudre d'os, houe, briquet, œuf d'apparition…
                }
                if (e.getHand() == EquipmentSlot.HAND) {
                    module.actionBar(p, "bloc-protege", module.cfg().messageCooldownMs);
                }
            }
            default -> {
                // clic dans le vide : rien à protéger
            }
        }
    }

    /** Blocs (la pose est vérifiée par BlockPlaceEvent), nourriture, armes à distance, potions… */
    private static boolean harmlessInHand(Material m) {
        return m.isBlock() || m.isEdible() || HARMLESS_IN_HAND.contains(m);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent e) { // bateaux, wagonnets, supports d'armure, cristaux…
        if (denied(e.getPlayer(), e.getBlock()) || denied(e.getPlayer(), e.getEntity())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) { // tableaux, cadres
        if (denied(e.getPlayer(), e.getEntity()) || (e.getBlock() != null && denied(e.getPlayer(), e.getBlock()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Player p = playerBehind(e.getRemover());
        if (p != null && denied(p, e.getEntity())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity target = e.getRightClicked();
        // les créatures vivantes restent libres (on peut nourrir un mouton à travers la frontière),
        // mais pas les objets posés ni les véhicules (cadres, supports d'armure, wagonnets à coffre…)
        if ((target instanceof Hanging || target instanceof ArmorStand || target instanceof Vehicle
                || !(target instanceof LivingEntity)) && denied(e.getPlayer(), target)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (denied(e.getPlayer(), e.getRightClicked())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageObject(EntityDamageByEntityEvent e) {
        Entity victim = e.getEntity();
        if (victim instanceof LivingEntity && !(victim instanceof ArmorStand)) {
            return; // on peut toujours se défendre contre un monstre venu de la Brume
        }
        Player p = playerBehind(e.getDamager());
        if (p != null && denied(p, victim)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent e) {
        Player p = playerBehind(e.getAttacker());
        if (p != null && denied(p, e.getVehicle())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleDestroy(VehicleDestroyEvent e) {
        Player p = playerBehind(e.getAttacker());
        if (p != null && denied(p, e.getVehicle())) {
            e.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le monde qui déborderait dans la Brume
    // ════════════════════════════════════════════════════════════

    /** Eau / lave qui coulerait de la zone libre vers la Brume. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        Block from = e.getBlock();
        Block to = e.getToBlock();
        if (!sameChunk(from, to) && t.locked(to) && !t.locked(from)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        Block piston = e.getBlock();
        if (t.locked(piston)) {
            return; // mécanisme situé dans la Brume : on n'y touche pas
        }
        BlockFace dir = e.getDirection();
        if (t.locked(piston.getRelative(dir)) || touchesBrume(e.getBlocks(), dir)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (!t.locked(e.getBlock()) && touchesBrume(e.getBlocks(), e.getDirection())) {
            e.setCancelled(true); // un piston collant ne vole pas de blocs à la Brume
        }
    }

    private boolean touchesBrume(List<Block> blocks, BlockFace dir) {
        for (Block b : blocks) {
            if (t.locked(b) || t.locked(b.getRelative(dir))) {
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (t.isOverworld(e.getLocation().getWorld()) && t.active()) {
            e.blockList().removeIf(t::locked);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (t.isOverworld(e.getBlock().getWorld()) && t.active()) {
            e.blockList().removeIf(t::locked);
        }
    }

    /** Un arbre planté au bord ne pousse pas ses branches dans la Brume. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGrow(org.bukkit.event.world.StructureGrowEvent e) {
        World w = e.getWorld();
        if (!t.isOverworld(w) || !t.active() || t.locked(e.getLocation())) {
            return;
        }
        e.getBlocks().removeIf(s -> t.lockedChunk(w, s.getX() >> 4, s.getZ() >> 4));
    }

    /** Poudre d'os qui ferait pousser de l'herbe / des fleurs / de la mousse de l'autre côté. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent e) {
        Block b = e.getBlock();
        if (!t.isOverworld(b.getWorld()) || !t.active() || t.locked(b)) {
            return;
        }
        e.getBlocks().removeIf(s -> t.lockedChunk(b.getWorld(), s.getX() >> 4, s.getZ() >> 4));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSponge(SpongeAbsorbEvent e) {
        Block b = e.getBlock();
        if (!t.isOverworld(b.getWorld()) || !t.active() || t.locked(b)) {
            return;
        }
        e.getBlocks().removeIf(s -> t.lockedChunk(b.getWorld(), s.getX() >> 4, s.getZ() >> 4));
    }

    /** Feu, herbe, champignons, lianes… qui se propageraient de la zone libre vers la Brume. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        Block to = e.getBlock();
        Block src = e.getSource();
        if (!sameChunk(src, to) && t.locked(to) && !t.locked(src)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        Block b = e.getBlock();
        if (!t.locked(b)) {
            return;
        }
        Player p = e.getPlayer();
        if (p != null) {
            if (!module.bypass(p)) {
                e.setCancelled(true);
                module.actionBar(p, "bloc-protege", module.cfg().messageCooldownMs);
            }
            return;
        }
        Block src = e.getIgnitingBlock();
        if (src != null && !t.locked(src)) {
            e.setCancelled(true); // feu ou lave de la zone libre, briquet d'un distributeur…
            return;
        }
        Player shooter = playerBehind(e.getIgnitingEntity());
        if (shooter != null && !module.bypass(shooter)) {
            e.setCancelled(true); // flèche enflammée, boule de feu…
        }
        // foudre et feux nés dans la Brume : laissés à la nature
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        Block src = e.getIgnitingBlock();
        if (src != null && t.locked(e.getBlock()) && !t.locked(src)) {
            e.setCancelled(true);
        }
    }

    /** Distributeur de la zone libre tourné vers la Brume (seau, briquet, bateau…) : il reste muet. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        Block d = e.getBlock();
        if (t.locked(d) || !(d.getBlockData() instanceof Directional dir)) {
            return;
        }
        if (t.locked(d.getRelative(dir.getFacing()))) {
            e.setCancelled(true);
        }
    }
}
