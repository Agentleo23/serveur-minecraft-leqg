package fr.leqg.core.espace;

import com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent;
import com.destroystokyo.paper.event.player.PlayerSetSpawnEvent;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Keys;
import io.papermc.paper.event.entity.EntityPortalReadyEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRecipeDiscoverEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.PortalCreateEvent;
import com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Les gardes entre les deux espaces : rien ne passe de la survie aux mini-jeux (ni l'inverse) autrement que par le
 * coffre. Téléportations d'un espace à l'autre refusées (sauf les nôtres), portails coupés dans les mondes des
 * mini-jeux, coffre de l'Ender bloqué, point de réapparition intouchable, progrès, statistiques et recettes figés
 * (tant que le joueur porte l'état des mini-jeux, même en survie à sa reconnexion), morts sans perte ni tombe, et,
 * pendant un passage, plus aucun ramassage, clic ni dégât.
 */
final class GardeEspaces implements Listener {

    private final LeqgPlugin plugin;
    private final EspaceService service;
    /** Nombre de refus par garde (pour le diagnostic). */
    private final Map<String, Long> refus = new ConcurrentHashMap<>();
    private volatile String gravesX = "GravesX absent";
    private volatile boolean gravesXBranche;

    GardeEspaces(LeqgPlugin plugin, EspaceService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private void compter(String garde) {
        refus.merge(garde, 1L, Long::sum);
    }

    private static boolean enTransfert(Player p) {
        return Espaces.isInTransfer(p.getUniqueId());
    }

    private static boolean mj(@Nullable World w) {
        return Espaces.of(w) == Espace.MINIJEUX;
    }

    private static boolean mj(Entity e) {
        return Espaces.of(e) == Espace.MINIJEUX;
    }

    // ════════════════════════════════════════════════════════════
    //  Téléportations
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTeleportFirst(PlayerTeleportEvent event) {
        verifierTeleport(event);
    }

    /** Une seconde fois en dernier : un autre plugin a pu changer la destination entre-temps. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleportLast(PlayerTeleportEvent event) {
        verifierTeleport(event);
    }

    private void verifierTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        Espace from = Espaces.of(event.getFrom());
        Espace dest = Espaces.of(to);
        if (from == dest) {
            return;
        }
        Player p = event.getPlayer();
        if (service.passage().autorise(p.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        compter("téléportation");
        plugin.getLogger().warning("Téléportation de " + p.getName() + " refusée (" + event.getCause() + ", "
                + from.texteDe() + " vers " + dest.texte() + ") : elle passerait d'un espace à l'autre sans le coffre de survie.");
        plugin.msg().send(p, "<red>Téléportation refusée</red> <gray>: elle te ferait passer " + (dest == Espace.MINIJEUX
                ? "aux mini-jeux" : "en survie") + " sans tes affaires. Utilise <white>" + (dest == Espace.MINIJEUX
                ? "/minijeux" : "/survie") + "</white>.</gray>");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityTeleport(EntityTeleportEvent event) {
        Location to = event.getTo();
        if (to != null && to.getWorld() != null && Espaces.of(event.getFrom()) != Espaces.of(to)) {
            event.setCancelled(true);
            compter("téléportation d'entité");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Portails (coupés dans les mondes des mini-jeux)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerPortal(PlayerPortalEvent event) {
        if (!mj(event.getFrom().getWorld()) && (event.getTo() == null || !mj(event.getTo().getWorld()))) {
            return;
        }
        Location dest = dansLeTrio(event.getFrom(), event.getTo(), event.getCause() == PlayerTeleportEvent.TeleportCause.END_PORTAL
                ? MondesLies.Portail.END : event.getCause() == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
                ? MondesLies.Portail.NETHER : null);
        if (dest == null) {
            event.setCancelled(true);
            compter("portail");
            return;
        }
        event.setTo(dest);
    }

    /** Une seconde fois en dernier : un autre plugin ne nous fera jamais sortir du trio. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPortalLast(PlayerPortalEvent event) {
        verifierPortail(event.getFrom(), event.getTo(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent event) {
        if (!mj(event.getFrom().getWorld()) && (event.getTo() == null || !mj(event.getTo().getWorld()))) {
            return;
        }
        Location dest = dansLeTrio(event.getFrom(), event.getTo(), switch (event.getPortalType()) {
            case NETHER -> MondesLies.Portail.NETHER;
            case ENDER -> MondesLies.Portail.END;
            default -> null;
        });
        if (dest == null) {
            event.setCancelled(true);
            compter("portail");
            return;
        }
        event.setTo(dest);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPortalLast(EntityPortalEvent event) {
        verifierPortail(event.getFrom(), event.getTo(), event);
    }

    private void verifierPortail(Location from, @Nullable Location to, Cancellable event) {
        if (!mj(from.getWorld()) && (to == null || !mj(to.getWorld()))) {
            return;
        }
        if (to == null || to.getWorld() == null || !MondesLies.memeTrio(from.getWorld(), to.getWorld())
                || from.getWorld().equals(to.getWorld())) {
            event.setCancelled(true);
            compter("portail");
        }
    }

    /**
     * La destination d'un portail pris dans un monde des mini-jeux : seulement dans un trio de mondes liés (le
     * Manhunt), et toujours vers un autre monde du même trio ; null partout ailleurs (le portail ne mène nulle part).
     * Le jeu a déjà calculé la position (coordonnées du Nether divisées par 8…) ; on ne change que le monde.
     */
    private @Nullable Location dansLeTrio(Location from, @Nullable Location to, MondesLies.@Nullable Portail portail) {
        World w = from.getWorld();
        MondesLies.Trio trio = MondesLies.de(w);
        if (trio == null || portail == null || to == null) {
            return null;
        }
        MondesLies.Role depuis = trio.role(w.getUID());
        MondesLies.Role vers = depuis == null ? null : MondesLies.destination(depuis, portail);
        if (vers == null) {
            return null;
        }
        World cible = Bukkit.getWorld(trio.monde(vers));
        if (cible == null || !mj(cible)) {
            return null;
        }
        if (vers == MondesLies.Role.END) {
            return MondesLies.arriveeEnd(cible);
        }
        if (portail == MondesLies.Portail.END) {
            // sortie de l'End (après le dragon) : au point d'apparition du monde normal de la partie
            return cible.getSpawnLocation().toCenterLocation();
        }
        Location l = to.clone();
        l.setWorld(cible);
        org.bukkit.WorldBorder b = cible.getWorldBorder();
        l.setX(MondesLies.dansLaBordure(l.getX(), b.getCenter().getX(), b.getSize(), 16));
        l.setZ(MondesLies.dansLaBordure(l.getZ(), b.getCenter().getZ(), b.getSize(), 16));
        return l;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPortalReady(EntityPortalReadyEvent event) {
        if (mj(event.getEntity()) && MondesLies.de(event.getEntity().getWorld()) == null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onGateway(PlayerTeleportEndGatewayEvent event) {
        if (!mj(event.getPlayer())) {
            return;
        }
        // les passerelles de l'End d'un trio restent dans cet End (îles extérieures) ; ailleurs, coupées
        Location to = event.getTo();
        if (MondesLies.de(event.getPlayer().getWorld()) == null || to == null
                || !event.getPlayer().getWorld().equals(to.getWorld())) {
            event.setCancelled(true);
            compter("portail");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPortalCreate(PortalCreateEvent event) {
        if (mj(event.getWorld()) && MondesLies.de(event.getWorld()) == null) {
            event.setCancelled(true);
            compter("portail");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Coffre de l'Ender, lits, ancres, artisanat des objets LEQG
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player p && (mj(p) || enTransfert(p))
                && event.getInventory().getType() == InventoryType.ENDER_CHEST) {
            event.setCancelled(true);
            compter("coffre de l'Ender");
            plugin.msg().actionBar(p, "<red>Le coffre de l'Ender est fermé aux mini-jeux</red> <gray>(il garde tes affaires"
                    + " de survie).");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (enTransfert(p)) {
            event.setCancelled(true);
            return;
        }
        if (!mj(p) || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block b = event.getClickedBlock();
        if (b == null) {
            return;
        }
        Material m = b.getType();
        if (m != Material.ENDER_CHEST && MondesLies.de(b.getWorld()) != null) {
            // un monde complet (le Manhunt) : un lit ou une ancre servent comme en survie (et explosent au Nether ou
            // dans l'End) ; le point de réapparition, lui, ne change jamais (onSetSpawn), et on n'y dort pas (onBed)
            return;
        }
        if (m == Material.ENDER_CHEST || m == Material.RESPAWN_ANCHOR || org.bukkit.Tag.BEDS.isTagged(m)) {
            // le bloc ne sert pas (ni coffre, ni lit, ni ancre) ; l'objet en main, lui, sert encore : au BedWars, on
            // pose des blocs contre son lit pour le protéger
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            compter(m == Material.ENDER_CHEST ? "coffre de l'Ender" : "lit ou ancre");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBed(PlayerBedEnterEvent event) {
        if (mj(event.getPlayer())) {
            event.setCancelled(true);
            compter("lit ou ancre");
        }
    }

    /** Le point de réapparition (lit, ancre) ne change jamais pendant les mini-jeux. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSetSpawn(PlayerSetSpawnEvent event) {
        Player p = event.getPlayer();
        if (mj(p) || enTransfert(p) || Marqueurs.session(p) != null
                || (event.getLocation() != null && mj(event.getLocation().getWorld()))) {
            event.setCancelled(true);
            compter("point de réapparition");
        }
    }

    /** Un objet spécial LEQG (talkie-walkie…) ne se fabrique pas aux mini-jeux. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent event) {
        if (!(event.getView().getPlayer() instanceof Player p) || !mj(p)) {
            return;
        }
        ItemStack result = event.getInventory().getResult();
        if (result != null && Keys.isCustom(result)) {
            event.getInventory().setResult(null);
            compter("artisanat");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Progrès, statistiques, recettes
    // ════════════════════════════════════════════════════════════

    /**
     * Les progrès, statistiques et recettes de survie sont-ils figés pour ce joueur ? Oui aux mini-jeux et pendant un
     * passage, mais aussi tant qu'il porte l'état des mini-jeux : marqueur de session (son état de survie est dans le
     * coffre) ou quarantaine (son coffre attend un admin), même debout en survie. C'est le cas à la reconnexion :
     * le joueur apparaît directement en survie, et Minecraft passe en revue l'inventaire chargé (celui des mini-jeux :
     * boussole, boules de neige…) dès l'entrée dans le monde, avant que la connexion décide de lui rendre son coffre.
     * Logique pure, testée.
     */
    static boolean progresFiges(boolean auxMiniJeux, boolean enPassage, boolean marqueur, boolean quarantaine) {
        return auxMiniJeux || enPassage || marqueur || quarantaine;
    }

    private static boolean progresFiges(Player p) {
        return progresFiges(mj(p), enTransfert(p), Marqueurs.session(p) != null, Marqueurs.quarantaine(p));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAdvancement(PlayerAdvancementCriterionGrantEvent event) {
        if (progresFiges(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onStatistic(PlayerStatisticIncrementEvent event) {
        if (progresFiges(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onRecipe(PlayerRecipeDiscoverEvent event) {
        if (progresFiges(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Pendant un passage : rien ne bouge
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && enTransfert(p)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttemptPickup(PlayerAttemptPickupItemEvent event) {
        if (enTransfert(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (enTransfert(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player p && enTransfert(p)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player p && enTransfert(p)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (enTransfert(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (enTransfert(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        if (enTransfert(event.getPlayer()) || mj(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && enTransfert(p)) {
            event.setCancelled(true);
        }
    }

    /** Les dégâts pris en survie retardent le départ (pas de fuite en plein combat) et annulent la préparation. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageTaken(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && !mj(p) && event.getFinalDamage() > 0) {
            service.passage().degats(p.getUniqueId());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Morts aux mini-jeux (normalement interceptées avant : ceci est le filet de sécurité)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        if (!mj(p) && Marqueurs.session(p) == null) {
            return;
        }
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setKeepLevel(true);
        event.setShouldDropExperience(false);
        event.setDroppedExp(0);
        event.deathMessage(null);
        event.setShowDeathMessages(false);
        compter("mort aux mini-jeux");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        if (Marqueurs.session(p) == null && !mj(p)) {
            return;
        }
        MiniJeuxPorte door = service.porte();
        Location l = door == null ? null : door.reapparition(p);
        if (l != null && l.getWorld() != null) {
            event.setRespawnLocation(l);
        } else if (mj(event.getRespawnLocation().getWorld())) {
            event.setRespawnLocation(Bukkit.getWorlds().getFirst().getSpawnLocation());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  GravesX : aucune tombe dans les mondes des mini-jeux
    // ════════════════════════════════════════════════════════════

    /**
     * Si GravesX est là, annule son {@code GraveCreateEvent} dans les mondes des mini-jeux (troisième barrière, après
     * l'absence de vraie mort et keepInventory, que GravesX respecte).
     */
    void brancherGravesX() {
        Plugin graves = Bukkit.getPluginManager().getPlugin("GravesX");
        if (graves == null) {
            gravesX = "GravesX absent";
            return;
        }
        try {
            Class<?> raw = Class.forName("dev.cwhead.GravesX.event.GraveCreateEvent", true, graves.getClass().getClassLoader());
            Class<? extends Event> cls = raw.asSubclass(Event.class);
            Method getEntity = raw.getMethod("getEntity");
            Method getLocation = raw.getMethod("getLocationDeath");
            EventExecutor exec = (listener, e) -> {
                if (!cls.isInstance(e) || !(e instanceof Cancellable c)) {
                    return;
                }
                try {
                    Object ent = getEntity.invoke(e);
                    Object loc = getLocation.invoke(e);
                    boolean games = (ent instanceof Entity en && mj(en))
                            || (loc instanceof Location l && mj(l.getWorld()))
                            || (ent instanceof Player pl && Marqueurs.session(pl) != null);
                    if (games) {
                        c.setCancelled(true);
                        compter("tombe");
                    }
                } catch (ReflectiveOperationException ex) {
                    plugin.getLogger().log(Level.WARNING, "GravesX : lecture de GraveCreateEvent", ex);
                }
            };
            Bukkit.getPluginManager().registerEvent(cls, this, EventPriority.LOWEST, exec, plugin, false);
            gravesXBranche = true;
            gravesX = "GravesX " + graves.getPluginMeta().getVersion() + " : aucune tombe aux mini-jeux"
                    + " (GraveCreateEvent annulé, keepInventory en secours)";
        } catch (ClassNotFoundException | NoSuchMethodException | ClassCastException | LinkageError e) {
            gravesX = "GravesX " + graves.getPluginMeta().getVersion() + " : GraveCreateEvent introuvable (" + e.getMessage()
                    + ") ; les tombes restent bloquées par keepInventory et l'absence de vraie mort";
        }
    }

    void diagnose(Diagnostics d) {
        if (gravesXBranche) {
            d.ok(gravesX);
        } else if (gravesX.startsWith("GravesX absent")) {
            d.info("GravesX absent : rien à bloquer pour les tombes");
        } else {
            d.warn(gravesX);
        }
        if (!refus.isEmpty()) {
            StringBuilder sb = new StringBuilder("Gardes déclenchées depuis le démarrage : ");
            boolean first = true;
            for (Map.Entry<String, Long> e : new java.util.TreeMap<>(refus).entrySet()) {
                sb.append(first ? "" : ", ").append(e.getKey()).append(" ").append(e.getValue());
                first = false;
            }
            d.info(sb.toString());
        }
    }

    /** Pour les tests du banc : nombre de refus d'une garde. */
    long refus(String garde) {
        return refus.getOrDefault(garde, 0L);
    }
}
