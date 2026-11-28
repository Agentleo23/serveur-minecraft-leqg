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
     * (avec délai anti-spam) et note le refus dans le journal de débogage. Un joueur null = cause naturelle →
     * seulement le test du chunk.
     *
     * @param what l'action refusée, pour le journal (« casser un bloc »…)
     */
    private boolean denied(@Nullable Player p, Block b, String what) {
        if (!t.locked(b)) {
            return false;
        }
        if (p != null) {
            if (module.bypass(p)) {
                return false;
            }
            module.actionBar(p, "bloc-protege", module.cfg().messageCooldownMs);
            refused(p, what, b);
        }
        return true;
    }

    private boolean denied(@Nullable Player p, Entity target, String what) {
        return denied(p, target.getLocation().getBlock(), what);
    }

    /** Journal de débogage : action d'un joueur refusée dans la Brume (une ligne par seconde et par action). */
    private void refused(Player p, String what, Block b) {
        module.debugThrottled(p.getUniqueId(), "bloc:" + what, 1000, () -> p.getName() + " : « " + what + " » refusé en "
                + b.getX() + ", " + b.getY() + ", " + b.getZ() + " (chunk " + (b.getX() >> 4) + ", " + (b.getZ() >> 4)
                + ", Brume) — libérer ce chunk d'abord");
    }

    /** Journal de débogage : le monde aurait débordé dans la Brume (une ligne toutes les 5 s par sorte). */
    private void natural(String kind, Block at, String detail) {
        module.debugThrottled(null, "nature:" + kind, 5000, () -> kind + " en " + at.getX() + ", " + at.getY() + ", "
                + at.getZ() + " (bord de la Brume)" + (detail.isEmpty() ? "" : " : " + detail));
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
        if (denied(e.getPlayer(), e.getBlock(), "casser un bloc")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (denied(e.getPlayer(), e.getBlockPlaced(), "poser un bloc")) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof BlockMultiPlaceEvent multi) { // lit, porte, plante haute… qui déborderait dans la Brume
            for (BlockState s : multi.getReplacedBlockStates()) {
                if (denied(e.getPlayer(), s.getBlock(), "poser un bloc qui déborde dans la Brume")) {
                    e.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (denied(e.getPlayer(), e.getBlock(), "vider un seau")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (denied(e.getPlayer(), e.getBlock(), "remplir un seau") || denied(e.getPlayer(), e.getBlockClicked(), "remplir un seau")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEntity(PlayerBucketEntityEvent e) {
        if (denied(e.getPlayer(), e.getEntity(), "capturer une créature dans un seau")) {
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
                refused(p, "frapper un bloc", b);
            }
            case PHYSICAL -> {
                e.setCancelled(true);
                refused(p, "marcher sur une plaque ou piétiner", b);
            }
            case RIGHT_CLICK_BLOCK -> {
                // le bloc visé ne réagit pas (coffre, porte, levier, lit…)
                e.setUseInteractedBlock(Event.Result.DENY);
                ItemStack item = e.getItem();
                if (item != null && !item.isEmpty() && !harmlessInHand(item.getType())) {
                    e.setUseItemInHand(Event.Result.DENY); // poudre d'os, houe, briquet, œuf d'apparition…
                }
                if (e.getHand() == EquipmentSlot.HAND) {
                    module.actionBar(p, "bloc-protege", module.cfg().messageCooldownMs);
                    refused(p, "utiliser un bloc (clic droit" + (item != null && !item.isEmpty()
                            ? ", " + item.getType().name().toLowerCase(java.util.Locale.ROOT) + " en main" : "") + ")", b);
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
        if (denied(e.getPlayer(), e.getBlock(), "poser une entité (bateau, wagonnet, support…)")
                || denied(e.getPlayer(), e.getEntity(), "poser une entité (bateau, wagonnet, support…)")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) { // tableaux, cadres
        if (denied(e.getPlayer(), e.getEntity(), "accrocher un tableau ou un cadre")
                || (e.getBlock() != null && denied(e.getPlayer(), e.getBlock(), "accrocher un tableau ou un cadre"))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Player p = playerBehind(e.getRemover());
        if (p != null && denied(p, e.getEntity(), "décrocher un tableau ou un cadre")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity target = e.getRightClicked();
        // les créatures vivantes restent libres (on peut nourrir un mouton à travers la frontière),
        // mais pas les objets posés ni les véhicules (cadres, supports d'armure, wagonnets à coffre…)
        if ((target instanceof Hanging || target instanceof ArmorStand || target instanceof Vehicle
                || !(target instanceof LivingEntity)) && denied(e.getPlayer(), target, "utiliser une entité posée")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (denied(e.getPlayer(), e.getRightClicked(), "manipuler un support d'armure")) {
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
        if (p != null && denied(p, victim, "frapper un objet posé")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent e) {
        Player p = playerBehind(e.getAttacker());
        if (p != null && denied(p, e.getVehicle(), "abîmer un véhicule")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleDestroy(VehicleDestroyEvent e) {
        Player p = playerBehind(e.getAttacker());
        if (p != null && denied(p, e.getVehicle(), "détruire un véhicule")) {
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
            natural("Écoulement (" + from.getType().name().toLowerCase(java.util.Locale.ROOT) + ") vers la Brume bloqué", to, "");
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
            natural("Piston : poussée vers la Brume bloquée", piston, "");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (!t.locked(e.getBlock()) && touchesBrume(e.getBlocks(), e.getDirection())) {
            e.setCancelled(true); // un piston collant ne vole pas de blocs à la Brume
            natural("Piston collant : bloc de la Brume non tiré", e.getBlock(), "");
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
            int before = e.blockList().size();
            if (e.blockList().removeIf(t::locked)) {
                int kept = before - e.blockList().size();
                natural("Explosion (" + e.getEntityType().name().toLowerCase(java.util.Locale.ROOT) + ")",
                        e.getLocation().getBlock(), fr.leqg.progression.TextUtil.count(kept, "bloc de la Brume épargné", "blocs de la Brume épargnés"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (t.isOverworld(e.getBlock().getWorld()) && t.active()) {
            int before = e.blockList().size();
            if (e.blockList().removeIf(t::locked)) {
                int kept = before - e.blockList().size();
                natural("Explosion de bloc", e.getBlock(), fr.leqg.progression.TextUtil.count(kept, "bloc de la Brume épargné", "blocs de la Brume épargnés"));
            }
        }
    }

    /** Un arbre planté au bord ne pousse pas ses branches dans la Brume. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGrow(org.bukkit.event.world.StructureGrowEvent e) {
        World w = e.getWorld();
        if (!t.isOverworld(w) || !t.active() || t.locked(e.getLocation())) {
            return;
        }
        if (e.getBlocks().removeIf(s -> t.lockedChunk(w, s.getX() >> 4, s.getZ() >> 4))) {
            natural("Croissance (" + e.getSpecies().name().toLowerCase(java.util.Locale.ROOT) + ")", e.getLocation().getBlock(),
                    "les blocs qui dépassaient dans la Brume sont retirés");
        }
    }

    /** Poudre d'os qui ferait pousser de l'herbe / des fleurs / de la mousse de l'autre côté. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent e) {
        Block b = e.getBlock();
        if (!t.isOverworld(b.getWorld()) || !t.active() || t.locked(b)) {
            return;
        }
        if (e.getBlocks().removeIf(s -> t.lockedChunk(b.getWorld(), s.getX() >> 4, s.getZ() >> 4))) {
            natural("Poudre d'os", b, "rien ne pousse de l'autre côté");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSponge(SpongeAbsorbEvent e) {
        Block b = e.getBlock();
        if (!t.isOverworld(b.getWorld()) || !t.active() || t.locked(b)) {
            return;
        }
        if (e.getBlocks().removeIf(s -> t.lockedChunk(b.getWorld(), s.getX() >> 4, s.getZ() >> 4))) {
            natural("Éponge", b, "l'eau de la Brume n'est pas absorbée");
        }
    }

    /** Feu, herbe, champignons, lianes… qui se propageraient de la zone libre vers la Brume. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        Block to = e.getBlock();
        Block src = e.getSource();
        if (!sameChunk(src, to) && t.locked(to) && !t.locked(src)) {
            e.setCancelled(true);
            natural("Propagation (" + src.getType().name().toLowerCase(java.util.Locale.ROOT) + ") vers la Brume bloquée", to, "");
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
                refused(p, "allumer un feu", b);
            }
            return;
        }
        Block src = e.getIgnitingBlock();
        if (src != null && !t.locked(src)) {
            e.setCancelled(true); // feu ou lave de la zone libre, briquet d'un distributeur…
            natural("Feu venu de la zone libre : bloqué", b, "");
            return;
        }
        Player shooter = playerBehind(e.getIgnitingEntity());
        if (shooter != null && !module.bypass(shooter)) {
            e.setCancelled(true); // flèche enflammée, boule de feu…
            refused(shooter, "mettre le feu à distance", b);
        }
        // foudre et feux nés dans la Brume : laissés à la nature
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        Block src = e.getIgnitingBlock();
        if (src != null && t.locked(e.getBlock()) && !t.locked(src)) {
            e.setCancelled(true);
            natural("Combustion vers la Brume bloquée", e.getBlock(), "");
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
            natural("Distributeur tourné vers la Brume : bloqué", d, "");
        }
    }
}
