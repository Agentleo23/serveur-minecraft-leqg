package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * La garde des parcelles du Build Battle (thread principal), en plus des règles communes des arènes
 * ({@code EcouteurJeux}) : chacun reste sur sa parcelle et n'agit que dessus ; rien ne déborde (eau, lave, pistons,
 * pousses, éponges) ; rien n'explose, ne brûle, ne tombe ni ne fond ; aucun projectile ni objet au sol ; pas de
 * monstre ; des créatures en nombre limité ; les objets interdits du mode créatif sont refusés. Ne concerne que les
 * arènes du Build Battle : la survie, le salon et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurBuildBattle implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurBuildBattle(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    /** Le Build Battle de ce monde, null pour tout autre monde (survie, salon, autre jeu). */
    private @Nullable PartieBuildBattle jeu(@Nullable World w) {
        if (w == null || !Espaces.isMiniJeux(w)) {
            return null;
        }
        Partie p = parties.apply(w);
        return p != null && p.jeu() instanceof PartieBuildBattle bb ? bb : null;
    }

    private static boolean participant(PartieBuildBattle bb, Player p) {
        Participant part = bb.partie().participant(p.getUniqueId());
        return part != null && part.statut() != Participant.Statut.PARTI;
    }

    // ════════════════════════════════════════════════════════════
    //  Rester sur sa parcelle
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        PartieBuildBattle bb = jeu(p.getWorld());
        if (bb == null || !bb.partie().dansLArene(p)) {
            return;
        }
        PartieBuildBattle.Zone z = bb.zone(p);
        if (z == null) {
            return;
        }
        Location to = event.getTo();
        if (z.parcelle().dansLaZone(to.getX(), to.getY(), to.getZ(), z.marge())) {
            return;
        }
        Location from = event.getFrom();
        double[] r = z.parcelle().ramener(to.getX(), to.getY(), to.getZ(), z.marge());
        if (!z.parcelle().dansLaZone(from.getX(), from.getY(), from.getZ(), z.marge() + 1)) {
            // bien loin de sa zone (ne devrait pas arriver) : on l'y ramène d'un coup
            r = z.parcelle().ramener(from.getX(), from.getY(), from.getZ(), z.marge());
        }
        Location back = new Location(to.getWorld(), r[0], r[1], r[2], to.getYaw(), to.getPitch());
        event.setTo(back);
        if (bb.phase() == PartieBuildBattle.Phase.CONSTRUCTION || bb.phase() == PartieBuildBattle.Phase.THEME) {
            bb.rappeler(p, "<yellow>Reste sur ta parcelle</yellow> <gray>(tu construis dans son cadre)");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        PartieBuildBattle bb = jeu(p.getWorld());
        if (bb == null || !participant(bb, p)) {
            return;
        }
        switch (event.getCause()) {
            case ENDER_PEARL, CONSUMABLE_EFFECT, SPECTATE -> event.setCancelled(true); // perle, chorus, menu spectateur
            default -> {
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Objets : créatif, objets du jeu, menu
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreative(InventoryCreativeEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) {
            return;
        }
        PartieBuildBattle bb = jeu(p.getWorld());
        if (bb == null) {
            return;
        }
        ItemStack it = event.getCursor();
        if (!bb.enConstruction() || !participant(bb, p)) {
            // le créatif ne sert qu'aux bâtisseurs, pendant la construction
            event.setCancelled(true);
            return;
        }
        if (Interdits.objet(it.getType())) {
            event.setCancelled(true);
            event.setCursor(ItemStack.empty());
            bb.rappeler(p, "<red>Pas de « " + it.getType().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ')
                    + " » au Build Battle</red> <gray>(explosif, téléportation ou outil d'admin)");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        PartieBuildBattle bb = jeu(p.getWorld());
        if (bb == null) {
            return;
        }
        String role = PartieBuildBattle.role(event.getItem());
        if (role != null) {
            event.setCancelled(true);
            if (event.getAction() != Action.PHYSICAL) {
                bb.utiliser(p, role);
            }
            return;
        }
        if (!participant(bb, p)) {
            return;
        }
        Block b = event.getClickedBlock();
        if (event.getAction() == Action.PHYSICAL) {
            // plaques de pression, terre labourée : seulement chez soi, pendant la construction
            if (b != null && !bb.peutConstruire(p, b.getX(), b.getY(), b.getZ())) {
                event.setCancelled(true);
            }
            return;
        }
        if (b != null && event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            Block cible = b.getRelative(event.getBlockFace());
            boolean chezSoi = bb.peutConstruire(p, b.getX(), b.getY(), b.getZ())
                    || bb.peutConstruire(p, cible.getX(), cible.getY(), cible.getZ());
            if (!chezSoi) {
                event.setCancelled(true);
                bb.horsParcelle(p);
                return;
            }
        }
        ItemStack it = event.getItem();
        if (it != null && it.getType().name().endsWith("_SPAWN_EGG") && Interdits.oeufHostile(it.getType())) {
            event.setCancelled(true);
            bb.rappeler(p, "<red>Pas de monstres au Build Battle</red> <gray>(les animaux, oui)");
        } else if (it != null && it.getType().name().endsWith("_SPAWN_EGG") && b != null
                && !bb.placePourUneEntite(b.getRelative(event.getBlockFace()).getLocation())) {
            event.setCancelled(true);
            bb.rappeler(p, "<yellow>Ta parcelle a déjà " + bb.entitesMax() + " créatures et objets posés</yellow>"
                    + " <gray>(c'est le maximum)");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        PartieBuildBattle bb = jeu(event.getPlayer().getWorld());
        if (bb != null && !bb.enConstruction()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuClick(InventoryClickEvent event) {
        InventoryHolder h = event.getView().getTopInventory().getHolder(false);
        if (!(h instanceof MenuParcelle menu)) {
            return;
        }
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player p && event.getClickedInventory() == event.getView().getTopInventory()
                && (event.getClick().isLeftClick() || event.getClick().isRightClick())) {
            int slot = event.getRawSlot();
            Bukkit.getScheduler().runTask(menu.plugin(), () -> menu.clic(p, slot));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof MenuParcelle) {
            event.setCancelled(true);
        }
    }

    /** Hors de la construction, on n'ouvre pas les coffres, fours… des constructions (on regarde seulement). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player p)) {
            return;
        }
        PartieBuildBattle bb = jeu(p.getWorld());
        if (bb == null || event.getInventory().getHolder(false) instanceof MenuParcelle) {
            return;
        }
        if (!bb.enConstruction() && event.getInventory().getType() != org.bukkit.event.inventory.InventoryType.PLAYER
                && event.getInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Rien ne déborde de sa parcelle
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        Block from = event.getBlock();
        PartieBuildBattle bb = jeu(from.getWorld());
        if (bb == null) {
            return;
        }
        Block to = event.getToBlock();
        int a = bb.parcelleA(from.getX(), from.getY(), from.getZ());
        int b = bb.parcelleA(to.getX(), to.getY(), to.getZ());
        if (a < 0 || a != b) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent event) {
        pistonDansSaParcelle(event, event.getBlock(), event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPiston(BlockPistonRetractEvent event) {
        pistonDansSaParcelle(event, event.getBlock(), event.getBlocks(), event.getDirection());
    }

    private void pistonDansSaParcelle(Cancellable event, Block piston, java.util.List<Block> blocs, BlockFace sens) {
        PartieBuildBattle bb = jeu(piston.getWorld());
        if (bb == null) {
            return;
        }
        int a = bb.parcelleA(piston.getX(), piston.getY(), piston.getZ());
        Block tete = piston.getRelative(sens);
        if (a < 0 || bb.parcelleA(tete.getX(), tete.getY(), tete.getZ()) != a) {
            event.setCancelled(true);
            return;
        }
        for (Block b : blocs) {
            Block dest = b.getRelative(sens);
            if (bb.parcelleA(b.getX(), b.getY(), b.getZ()) != a || bb.parcelleA(dest.getX(), dest.getY(), dest.getZ()) != a) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent event) {
        seau(event, event.getPlayer(), event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketFillEvent event) {
        seau(event, event.getPlayer(), event.getBlock());
    }

    private void seau(Cancellable event, Player p, Block b) {
        PartieBuildBattle bb = jeu(p.getWorld());
        if (bb != null && !bb.peutConstruire(p, b.getX(), b.getY(), b.getZ())) {
            event.setCancelled(true);
            bb.horsParcelle(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEntity(PlayerBucketEntityEvent event) {
        PartieBuildBattle bb = jeu(event.getPlayer().getWorld());
        if (bb != null) {
            Location l = event.getEntity().getLocation();
            if (!bb.peutConstruire(event.getPlayer(), l.getBlockX(), l.getBlockY(), l.getBlockZ())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent event) {
        PartieBuildBattle bb = jeu(event.getBlock().getWorld());
        if (bb == null) {
            return;
        }
        Player p = event.getPlayer();
        if (p == null || !bb.peutConstruire(p, event.getBlock().getX(), event.getBlock().getY(), event.getBlock().getZ())) {
            event.setCancelled(true);
            return;
        }
        int a = bb.parcelleA(event.getBlock().getX(), event.getBlock().getY(), event.getBlock().getZ());
        event.getBlocks().removeIf(s -> bb.parcelleA(s.getX(), s.getY(), s.getZ()) != a);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        PartieBuildBattle bb = jeu(event.getWorld());
        if (bb == null) {
            return;
        }
        Location l = event.getLocation();
        int a = bb.parcelleA(l.getBlockX(), l.getBlockY(), l.getBlockZ());
        if (a < 0 || !bb.enConstruction()) {
            event.setCancelled(true);
            return;
        }
        event.getBlocks().removeIf(s -> bb.parcelleA(s.getX(), s.getY(), s.getZ()) != a);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSponge(SpongeAbsorbEvent event) {
        PartieBuildBattle bb = jeu(event.getBlock().getWorld());
        if (bb == null) {
            return;
        }
        Block b = event.getBlock();
        int a = bb.parcelleA(b.getX(), b.getY(), b.getZ());
        event.getBlocks().removeIf(s -> bb.parcelleA(s.getX(), s.getY(), s.getZ()) != a);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        Block b = event.getBlock();
        PartieBuildBattle bb = jeu(b.getWorld());
        if (bb != null && bb.parcelleA(b.getX(), b.getY(), b.getZ()) < 0) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    // ════════════════════════════════════════════════════════════
    //  Rien n'explose, ne brûle, ne tombe, ne fond ni ne pousse
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        if (jeu(event.getBlock().getWorld()) != null) {
            event.blockList().clear();
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (jeu(event.getEntity().getWorld()) != null) {
            event.blockList().clear();
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPrime(TNTPrimeEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        Block b = event.getBlock();
        PartieBuildBattle bb = jeu(b.getWorld());
        if (bb == null) {
            return;
        }
        Player p = event.getPlayer();
        boolean parLeBatisseur = p != null && event.getCause() == BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL
                && bb.peutConstruire(p, b.getX(), b.getY(), b.getZ());
        if (!parLeBatisseur) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGrow(BlockGrowEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    /** Le sable, le gravier… ne tombent pas (pratique pour construire) ; aucune créature ne change un bloc. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChangeBlock(EntityChangeBlockEvent event) {
        annulerDansLArene(event, event.getBlock().getWorld());
    }

    private void annulerDansLArene(Cancellable event, World w) {
        if (jeu(w) != null) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Entités : apparitions, limite, on ne touche qu'aux siennes
    // ════════════════════════════════════════════════════════════

    /**
     * Toute apparition dans l'arène : ni objet au sol, ni projectile (sauf les feux d'artifice), ni orbe d'expérience ;
     * le reste (créatures déjà acceptées, supports d'armure, cadres, véhicules) seulement pendant la construction, dans
     * une parcelle, sans dépasser la limite. Les étiquettes du jeu passent toujours.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent event) {
        Entity e = event.getEntity();
        PartieBuildBattle bb = jeu(e.getWorld());
        if (bb == null || e instanceof Player || e instanceof Display || bb.apparitionDuJeu()) {
            return;
        }
        if (e instanceof Item || e instanceof ExperienceOrb || e instanceof FallingBlock) {
            event.setCancelled(true);
            return;
        }
        if (e instanceof Projectile) {
            if (!(e instanceof Firework) || bb.phase() != PartieBuildBattle.Phase.RESULTATS) {
                event.setCancelled(true);
            }
            return;
        }
        if (e instanceof LivingEntity) {
            return; // déjà décidé par le jeu (accepteCreature, avec la limite)
        }
        if (!bb.placePourUneEntite(event.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(EntityPlaceEvent event) {
        PartieBuildBattle bb = jeu(event.getBlock().getWorld());
        if (bb == null) {
            return;
        }
        Player p = event.getPlayer();
        Location l = event.getEntity().getLocation();
        if (p == null || event.getEntity().getType() == org.bukkit.entity.EntityType.END_CRYSTAL
                || !bb.peutConstruire(p, l.getBlockX(), l.getBlockY(), l.getBlockZ()) || !bb.placePourUneEntite(l)) {
            event.setCancelled(true);
            if (p != null) {
                bb.horsParcelle(p);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHang(HangingPlaceEvent event) {
        PartieBuildBattle bb = jeu(event.getBlock().getWorld());
        if (bb == null) {
            return;
        }
        Player p = event.getPlayer();
        Block b = event.getBlock().getRelative(event.getBlockFace());
        if (p == null || !bb.peutConstruire(p, b.getX(), b.getY(), b.getZ()) || !bb.placePourUneEntite(b.getLocation())) {
            event.setCancelled(true);
            if (p != null) {
                bb.horsParcelle(p);
            }
        }
    }

    /** Les cadres, tableaux, supports d'armure, animaux : on ne touche qu'à ceux de sa parcelle, en construisant. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        siPasChezSoi(event, event.getPlayer(), event.getRightClicked());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        siPasChezSoi(event, event.getPlayer(), event.getRightClicked());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        PartieBuildBattle bb = jeu(event.getEntity().getWorld());
        if (bb == null) {
            return;
        }
        if (event.getRemover() instanceof Player p) {
            siPasChezSoi(event, p, event.getEntity());
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent event) {
        PartieBuildBattle bb = jeu(event.getVehicle().getWorld());
        if (bb == null) {
            return;
        }
        if (event.getAttacker() instanceof Player p) {
            siPasChezSoi(event, p, event.getVehicle());
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        annulerDansLArene(event, event.getVehicle().getWorld());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMount(org.bukkit.event.entity.EntityMountEvent event) {
        annulerDansLArene(event, event.getEntity().getWorld());
    }

    private void siPasChezSoi(Cancellable event, Player p, Entity e) {
        PartieBuildBattle bb = jeu(p.getWorld());
        if (bb == null) {
            return;
        }
        Location l = e.getLocation();
        if (!bb.peutConstruire(p, l.getBlockX(), l.getBlockY(), l.getBlockZ())) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Dégâts : jamais (ni joueurs, ni décor des autres)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity e = event.getEntity();
        PartieBuildBattle bb = jeu(e.getWorld());
        if (bb == null) {
            return;
        }
        if (e instanceof Player) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                e.teleport(bb.partie().pointSpectateurs());
            }
            return;
        }
        // une entité de décor : seul son bâtisseur peut la frapper (pour l'enlever), pendant la construction
        if (event instanceof EntityDamageByEntityEvent ee && ee.getDamager() instanceof Player p) {
            siPasChezSoi(event, p, e);
        } else {
            event.setCancelled(true);
        }
    }

    /** Pour retrouver l'état d'un bloc remplacé (BlockMultiPlaceEvent) : position seulement. */
    static boolean dansLaParcelle(Parcelle pc, BlockState s) {
        return pc.contient(s.getX(), s.getY(), s.getZ());
    }

    /** Un joueur en spectateur n'est pas retenu (venu regarder depuis le salon). */
    static boolean libre(Player p) {
        return p.getGameMode() == GameMode.SPECTATOR;
    }
}
