package fr.leqg.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Maison;
import fr.leqg.loupgarou.coeur.Pieges;
import fr.leqg.loupgarou.coeur.Zone;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Point;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityKnockbackByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.ClockTimeSkipEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les gardes de la partie (docs/dev/LOUP-GAROU.md, § 0 ter point 2, § 8 et § 9) : rien de la partie n'abîme la survie,
 * et rien de la survie ne casse la partie.
 *
 * <ul>
 *   <li>Dégâts annulés entre un participant et un autre joueur (mêlée, flèches, tridents, feux d'artifice, potions
 *   jetées et persistantes, TNT allumée, animaux apprivoisés, pêche, cristal de l'End, et tout coup dont Minecraft
 *   connaît l'auteur) ; les objets du jeu ne blessent rien. Les dégâts « sans auteur » sont rendus à leur auteur par
 *   la mémoire des pièges ({@link Pieges}) : lave au seau, feu au briquet, lit ou ancre qui explose, chute après un
 *   recul ; et le recul d'une charge de vent ou d'un coup est annulé (sceptique 2.4.0, point 1).</li>
 *   <li>Les objets du jeu ne sont jamais des ingrédients (grille 2×2 ou établi : aucun résultat).</li>
 *   <li>La nuit ne passe pas en dormant pendant la partie ({@link ClockTimeSkipEvent}, raison {@code NIGHT_SKIP}).</li>
 *   <li>Chez un autre participant : ni casser, ni poser, ni ouvrir un conteneur (portes permises).</li>
 *   <li>Zone limite autour de la mairie pour les vivants.</li>
 *   <li>Objets du jeu : jamais jetés, rangés (coffres, cadres, supports, pots, étagères, sacs), ni perdus à une vraie
 *   mort (gardés à la réapparition, jamais dans la tombe GravesX) ; aucun objet du jeu n'apparaît jamais par terre.</li>
 *   <li>Tombes du jeu d'une partie finie retirées au chargement de leur tronçon.</li>
 * </ul>
 */
final class GardeLG implements Listener {

    private final LeqgPlugin plugin;
    private final LoupGarouModule m;
    /** Dernier message « limite de la zone » par joueur (pas plus d'un toutes les 2 s). */
    private final Map<UUID, Long> derniereAlerte = new HashMap<>();
    /** Pièges posés et joueurs bousculés (dégâts sans auteur, sceptique 2.4.0 point 1). */
    private final Pieges pieges = new Pieges();
    /** Cristal de l'End → le joueur qui l'a frappé (son explosion est la sienne). */
    private final Map<UUID, UUID> cristaux = new HashMap<>();
    /** Joueurs pris dans l'explosion d'une charge de vent d'un autre (jusqu'à cet instant, ms) : pas de recul. */
    private final Map<UUID, Long> ventSurEux = new HashMap<>();
    /** Les dégâts « sans auteur » que la mémoire des pièges rend à leur auteur. */
    private static final Set<EntityDamageEvent.DamageCause> PIEGES = EnumSet.of(EntityDamageEvent.DamageCause.LAVA,
            EntityDamageEvent.DamageCause.FIRE, EntityDamageEvent.DamageCause.FIRE_TICK,
            EntityDamageEvent.DamageCause.BLOCK_EXPLOSION, EntityDamageEvent.DamageCause.HOT_FLOOR,
            EntityDamageEvent.DamageCause.CAMPFIRE);

    GardeLG(LeqgPlugin plugin, LoupGarouModule m) {
        this.plugin = plugin;
        this.m = m;
    }

    private @Nullable PartieLG partieLancee() {
        PartieLG p = m.partie();
        return p != null && p.lancee() ? p : null;
    }

    // ════════════════════════════════════════════════════════════
    //  Dégâts
    // ════════════════════════════════════════════════════════════

    /** L'UUID du joueur responsable de ce coup (lui-même, son projectile, sa TNT, son animal), ou null. */
    static @Nullable UUID auteur(@Nullable Entity e) {
        if (e instanceof Player p) {
            return p.getUniqueId();
        }
        if (e instanceof Projectile pr && pr.getShooter() instanceof Player p) {
            return p.getUniqueId();
        }
        if (e instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) {
            return p.getUniqueId();
        }
        if (e instanceof AreaEffectCloud c && c.getSource() instanceof Player p) {
            return p.getUniqueId();
        }
        if (e instanceof Tameable t && t.isTamed() && t.getOwnerUniqueId() != null) {
            return t.getOwnerUniqueId();
        }
        return null;
    }

    /**
     * L'auteur d'un coup, en allant plus loin que {@link #auteur(Entity)} : le joueur qui a frappé ce cristal de l'End,
     * ou celui que Minecraft désigne comme cause des dégâts (explosion d'un cristal, charge de vent…).
     */
    private @Nullable UUID auteurDe(@Nullable Entity e, @Nullable DamageSource ds) {
        UUID a = auteur(e);
        if (a == null && e instanceof EnderCrystal c) {
            a = cristaux.get(c.getUniqueId());
        }
        if (a == null && ds != null) {
            a = auteur(ds.getCausingEntity());
            if (a == null) {
                a = auteur(ds.getDirectEntity());
            }
        }
        return a;
    }

    /** Un coup entre ces deux joueurs est-il annulé ? (l'un des deux joue, ce ne sont pas les mêmes) */
    private boolean protege(@Nullable UUID a, UUID cible) {
        return a != null && !a.equals(cible) && (m.enJeu(a) || m.enJeu(cible));
    }

    /**
     * Un coup porté avec un objet du jeu (les Griffes du loup) : il ne fait jamais de dégât, à personne ; sur un joueur,
     * c'est une action du jeu. Avant toute vérification de Minecraft (même sans PvP, le coup est vu).
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onAttaque(io.papermc.paper.event.player.PrePlayerAttackEntityEvent event) {
        Player att = event.getPlayer();
        if (!m.objets().estObjetJeu(att.getInventory().getItemInMainHand())) {
            return;
        }
        event.setCancelled(true);
        if (event.getAttacked() instanceof Player cible) {
            m.jeu().coup(att, cible);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDegats(EntityDamageByEntityEvent event) {
        // les objets du jeu ne blessent rien (ni joueur, ni monstre)
        if (event.getDamager() instanceof Player att && m.objets().estObjetJeu(att.getInventory().getItemInMainHand())) {
            event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof EnderCrystal c) {
            // le cristal frappé explose : son explosion sera celle de ce joueur
            UUID a = auteurDe(event.getDamager(), event.getDamageSource());
            if (a != null) {
                cristaux.put(c.getUniqueId(), a);
                if (cristaux.size() > 64) {
                    cristaux.clear();
                    cristaux.put(c.getUniqueId(), a);
                }
            }
            return;
        }
        if (!(event.getEntity() instanceof Player cible)) {
            return;
        }
        if (protege(auteurDe(event.getDamager(), event.getDamageSource()), cible.getUniqueId())) {
            event.setCancelled(true);
            pieges.bousculer(cible.getUniqueId(), System.currentTimeMillis());
        }
    }

    /**
     * Les dégâts que Minecraft donne sans auteur (lave, feu, explosion d'un lit ou d'une ancre, chute) : rendus à leur
     * auteur par la mémoire des pièges. Entre participants (ou un participant et un autre joueur), annulés.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDegatsSansAuteur(EntityDamageEvent event) {
        if (event instanceof org.bukkit.event.entity.EntityDamageByEntityEvent || !(event.getEntity() instanceof Player cible)
                || partieLancee() == null) {
            return;
        }
        UUID id = cible.getUniqueId();
        long now = System.currentTimeMillis();
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.FALL || cause == EntityDamageEvent.DamageCause.FIRE_TICK) {
            if (pieges.bouscule(id, now)) {
                event.setCancelled(true); // la chute (ou le feu) vient d'un coup ou d'un piège d'un autre joueur
                if (cause == EntityDamageEvent.DamageCause.FIRE_TICK) {
                    cible.setFireTicks(0);
                }
                return;
            }
        }
        UUID a = auteurDe(null, event.getDamageSource());
        if (a == null && PIEGES.contains(cause)) {
            a = piegeur(cible);
        }
        if (protege(a, id)) {
            event.setCancelled(true);
            pieges.bousculer(id, now);
            if (cause == EntityDamageEvent.DamageCause.FIRE || cause == EntityDamageEvent.DamageCause.FIRE_TICK
                    || cause == EntityDamageEvent.DamageCause.LAVA) {
                cible.setFireTicks(0);
            }
        }
    }

    /** Le premier poseur de piège près de ce joueur contre qui il est protégé, ou null. */
    private @Nullable UUID piegeur(Player cible) {
        Location l = cible.getLocation();
        List<UUID> auteurs = pieges.auteursPres(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(),
                System.currentTimeMillis());
        return Pieges.premier(auteurs, a -> protege(a, cible.getUniqueId()));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFeu(EntityCombustByEntityEvent event) {
        if (event.getEntity() instanceof Player cible && protege(auteurDe(event.getCombuster(), null), cible.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Pris feu dans la lave ou le feu posés par un autre joueur : pas de feu. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFeuDeBloc(EntityCombustByBlockEvent event) {
        if (event.getEntity() instanceof Player cible && partieLancee() != null && piegeur(cible) != null) {
            event.setCancelled(true);
            pieges.bousculer(cible.getUniqueId(), System.currentTimeMillis());
        }
    }

    // ── la mémoire des pièges ──

    private void poserPiege(Player p, Location l) {
        if (partieLancee() != null && l.getWorld() != null) {
            pieges.poser(l.getWorld().getName(), l.getX() + 0.5, l.getY() + 0.5, l.getZ() + 0.5, p.getUniqueId(),
                    System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLave(PlayerBucketEmptyEvent event) {
        if (event.getBucket() == Material.LAVA_BUCKET) {
            poserPiege(event.getPlayer(), event.getBlock().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAllume(BlockIgniteEvent event) {
        if (event.getPlayer() != null) {
            poserPiege(event.getPlayer(), event.getBlock().getLocation());
        }
    }

    /** Un lit hors de la surface, une ancre de réapparition : l'explosion sera celle de ce joueur. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onExplosif(PlayerInteractEvent event) {
        Block b = event.getClickedBlock();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && b != null
                && (b.getType() == Material.RESPAWN_ANCHOR || Tag.BEDS.isTagged(b.getType()))) {
            poserPiege(event.getPlayer(), b.getLocation());
        }
    }

    /** La charge de vent d'un joueur éclate : ceux qu'elle ne doit pas bousculer sont notés (recul annulé). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onCharge(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractWindCharge charge) || partieLancee() == null) {
            return;
        }
        UUID a = auteur(charge);
        if (a == null) {
            return;
        }
        long fin = System.currentTimeMillis() + 1000;
        for (Entity e : charge.getNearbyEntities(6, 6, 6)) {
            if (e instanceof Player p && protege(a, p.getUniqueId())) {
                ventSurEux.put(p.getUniqueId(), fin);
            }
        }
    }

    private boolean ventSurLui(UUID id) {
        Long fin = ventSurEux.get(id);
        if (fin == null) {
            return false;
        }
        if (fin < System.currentTimeMillis()) {
            ventSurEux.remove(id);
            return false;
        }
        return true;
    }

    /** Recul d'un coup ou d'une explosion causés par un autre joueur : annulé (pas de chute mortelle). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onRecul(io.papermc.paper.event.entity.EntityKnockbackEvent event) {
        if (!(event.getEntity() instanceof Player cible) || partieLancee() == null) {
            return;
        }
        UUID a = event instanceof io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent pe ? auteurDe(pe.getPushedBy(), null) : null;
        if (protege(a, cible.getUniqueId())
                || (event.getCause() == io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.EXPLOSION && ventSurLui(cible.getUniqueId()))) {
            event.setCancelled(true);
            pieges.bousculer(cible.getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onReculBukkit(org.bukkit.event.entity.EntityKnockbackEvent event) {
        if (!(event.getEntity() instanceof Player cible) || partieLancee() == null) {
            return;
        }
        UUID a = event instanceof EntityKnockbackByEntityEvent be ? auteurDe(be.getSourceEntity(), null) : null;
        if (protege(a, cible.getUniqueId())
                || (event.getCause() == org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause.EXPLOSION && ventSurLui(cible.getUniqueId()))) {
            event.setCancelled(true);
            pieges.bousculer(cible.getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPotion(PotionSplashEvent event) {
        UUID a = auteur(event.getPotion());
        for (LivingEntity e : event.getAffectedEntities()) {
            if (e instanceof Player p && protege(a, p.getUniqueId())) {
                event.setIntensity(e, 0);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onNuage(AreaEffectCloudApplyEvent event) {
        UUID a = auteur(event.getEntity());
        event.getAffectedEntities().removeIf(e -> e instanceof Player p && protege(a, p.getUniqueId()));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPeche(PlayerFishEvent event) {
        if (event.getCaught() instanceof Player p && protege(event.getPlayer().getUniqueId(), p.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** L'arc du Chasseur ne tire pas de vraies flèches (son tir se fait en visant, à sa mort). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onArc(EntityShootBowEvent event) {
        if (m.objets().estObjetJeu(event.getBow())) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La nuit ne passe pas en dormant
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSautDeNuit(ClockTimeSkipEvent event) {
        if (event.getSkipReason() != ClockTimeSkipEvent.SkipReason.NIGHT_SKIP || partieLancee() == null) {
            return;
        }
        event.setCancelled(true);
        m.jeu().nuitRefusee();
    }

    // ════════════════════════════════════════════════════════════
    //  Les maisons des autres
    // ════════════════════════════════════════════════════════════

    /**
     * La maison d'un autre participant (encore en jeu) où se trouve ce bloc, pour ce joueur de la partie (même parti :
     * invisible pour les vivants, il ne doit pas fouiller chez eux, sceptique 2.4.0 point 5) ; null si rien n'est
     * protégé ici pour lui.
     */
    private @Nullable UUID chezUnAutre(Player p, Location l) {
        PartieLG partie = partieLancee();
        if (partie == null || !partie.participe(p.getUniqueId()) || p.hasPermission("leqg.admin.lg.passe")) {
            return null;
        }
        Point ici = LoupGarouModule.point(l);
        for (Map.Entry<UUID, Maison> e : m.maisons().entrySet()) {
            UUID proprio = e.getKey();
            if (proprio.equals(p.getUniqueId()) || !m.enJeu(proprio)) {
                continue;
            }
            if (m.reglages().lieux().dansMaison(e.getValue(), ici)) {
                return proprio;
            }
        }
        return null;
    }

    private void refusChez(Player p, UUID proprio, String quoi) {
        plugin.msg().actionBar(p, "<red>🏠 Chez " + m.nom(proprio) + ", pendant la partie : " + quoi + ".");
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCasse(BlockBreakEvent event) {
        UUID chez = chezUnAutre(event.getPlayer(), event.getBlock().getLocation());
        if (chez != null) {
            event.setCancelled(true);
            refusChez(event.getPlayer(), chez, "on ne casse rien");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPose(BlockPlaceEvent event) {
        UUID chez = chezUnAutre(event.getPlayer(), event.getBlock().getLocation());
        if (chez != null) {
            event.setCancelled(true);
            refusChez(event.getPlayer(), chez, "on ne pose rien");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSeauVide(PlayerBucketEmptyEvent event) {
        UUID chez = chezUnAutre(event.getPlayer(), event.getBlock().getLocation());
        if (chez != null) {
            event.setCancelled(true);
            refusChez(event.getPlayer(), chez, "on ne pose rien");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSeauPlein(PlayerBucketFillEvent event) {
        UUID chez = chezUnAutre(event.getPlayer(), event.getBlock().getLocation());
        if (chez != null) {
            event.setCancelled(true);
            refusChez(event.getPlayer(), chez, "on ne prend rien");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDecroche(HangingBreakByEntityEvent event) {
        if (event.getRemover() instanceof Player p) {
            UUID chez = chezUnAutre(p, event.getEntity().getLocation());
            if (chez != null) {
                event.setCancelled(true);
                refusChez(p, chez, "on ne décroche rien");
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onOuvre(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player p)) {
            return;
        }
        InventoryHolder h = event.getInventory().getHolder(false);
        Location l = h instanceof BlockState bs ? bs.getLocation()
                : h instanceof org.bukkit.block.DoubleChest dc ? dc.getLocation() : null;
        if (l == null) {
            return;
        }
        UUID chez = chezUnAutre(p, l);
        if (chez != null) {
            event.setCancelled(true);
            refusChez(p, chez, "on n'ouvre aucun coffre");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Zone limite
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBouge(PlayerMoveEvent event) {
        if (!event.hasChangedPosition()) {
            return;
        }
        Location to = event.getTo();
        Zone.Cercle zone = zone(event.getPlayer(), to.getWorld());
        if (zone == null) {
            return;
        }
        double rayon = zone.rayon();
        double dTo = zone.distance(to.getX(), to.getZ());
        Player p = event.getPlayer();
        if (dTo <= rayon) {
            if (dTo > rayon - Math.min(24, rayon / 4)) {
                alerte(p, "<gold>⚠ Tu approches de la limite de la partie</gold> <gray>(" + Math.round(rayon - dTo)
                        + " blocs).");
            }
            return;
        }
        Location from = event.getFrom();
        double dFrom = zone.distance(from.getX(), from.getZ());
        if (dTo > dFrom) {
            // on ne va pas plus loin : retenu sur place, doucement (jamais coincé : revenir vers la mairie reste permis)
            // seulement à plat : la hauteur suit son cours (un saut retombe ; sinon le serveur croirait qu'il vole)
            Location r = to.clone();
            r.setX(from.getX());
            r.setZ(from.getZ());
            event.setTo(r);
            derniereAlerte.remove(p.getUniqueId()); // la limite passe avant l'avertissement « tu approches »
            alerte(p, "<red>⛔ Limite de la partie</red> <gray>: " + limite(zone, to.getWorld()));
        }
    }

    private String limite(Zone.Cercle zone, World w) {
        PartieLG partie = partieLancee();
        int rayon = partie == null ? (int) zone.rayon() : partie.options().zoneRayon();
        return w.getEnvironment() == World.Environment.NETHER
                ? "au Nether, on reste à " + Math.round(zone.rayon()) + " blocs au plus sous la mairie."
                : "on joue à " + rayon + " blocs au plus de la mairie.";
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleporte(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                && event.getCause() != PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT) {
            return;
        }
        Location to = event.getTo();
        Zone.Cercle zone = zone(event.getPlayer(), to.getWorld());
        if (zone != null && zone.dehors(to.getX(), to.getZ(), 0)) {
            event.setCancelled(true);
            alerte(event.getPlayer(), "<red>⛔ Limite de la partie</red> <gray>: pas de téléportation au-delà.");
        }
    }

    /**
     * La zone de ce joueur (vivant de la partie) dans ce monde : autour de la mairie dans son monde, et à l'échelle du
     * Nether (÷ 8) au Nether ; null s'il n'y est pas soumis ici (les morts du jeu sont libres, l'End aussi).
     */
    private Zone.@Nullable Cercle zone(Player p, @Nullable World w) {
        PartieLG partie = partieLancee();
        Point mairie = m.mairie();
        if (partie == null || mairie == null || w == null) {
            return null;
        }
        Habitant h = partie.habitant(p.getUniqueId());
        if (h == null || !h.vivant() || h.parti()) {
            return null; // les morts du jeu sont libres
        }
        World mw = plugin.getServer().getWorld(mairie.monde());
        boolean surface = mw != null && mw.getEnvironment() == World.Environment.NORMAL;
        return Zone.cercle(mairie, partie.options().zoneRayon(), w.getName(), w.getEnvironment() == World.Environment.NETHER,
                surface);
    }

    /**
     * Chaque seconde, pour les vivants : hors de la zone sur une monture ou un bateau, il en descend et est poussé vers
     * la mairie ; loin dehors dans le monde de la mairie (retour du Nether ou de l'End par un portail, réapparition à
     * un lit lointain, téléportation…), il est ramené devant chez lui (sceptique 2.4.0, point 4).
     */
    void controleZone() {
        PartieLG partie = partieLancee();
        Point mairie = m.mairie();
        if (partie == null || mairie == null) {
            return;
        }
        for (Habitant h : partie.vivants()) {
            Player p = plugin.getServer().getPlayer(h.id());
            if (p == null || h.parti() || p.isDead()) {
                continue;
            }
            Zone.Cercle zone = zone(p, p.getWorld());
            if (zone == null) {
                continue;
            }
            Location l = p.getLocation();
            if (zone.dehors(l.getX(), l.getZ(), 3) && p.isInsideVehicle()) {
                p.leaveVehicle();
                Vector v = new Vector(zone.x() - l.getX(), 0, zone.z() - l.getZ()).normalize().multiply(0.6).setY(0.3);
                p.setVelocity(v);
                alerte(p, "<red>⛔ Limite de la partie</red> <gray>: " + limite(zone, p.getWorld()));
            } else if (p.getWorld().getName().equals(mairie.monde()) && zone.dehors(l.getX(), l.getZ(), Zone.MARGE_RETOUR)) {
                Location chez = chezSoi(h.id(), mairie);
                if (chez != null && zone.dehors(chez.getX(), chez.getZ(), 0)) {
                    // sa maison est elle-même hors de la zone (zone choisie plus petite) : à la mairie
                    World mw = plugin.getServer().getWorld(mairie.monde());
                    chez = mw == null ? null : new Location(mw, Math.floor(mairie.x()) + 0.5, Math.floor(mairie.y()),
                            Math.floor(mairie.z()) + 0.5);
                }
                if (chez != null) {
                    p.teleport(chez, PlayerTeleportEvent.TeleportCause.PLUGIN);
                    derniereAlerte.remove(p.getUniqueId());
                    alerte(p, "<red>⛔ Hors de la zone de la partie</red> <gray>: te voilà ramené dans la zone.");
                    plugin.msg().send(p, "<gold>⛔ Tu étais loin hors de la zone de la partie</gold> <gray>(à "
                            + Math.round(zone.distance(l.getX(), l.getZ())) + " blocs de la mairie) : te voilà ramené"
                            + " dans la zone.");
                }
            }
        }
    }

    /** Devant chez lui (son entrée), sinon le centre de sa maison, sinon la mairie ; dans le monde de la mairie. */
    private @Nullable Location chezSoi(UUID id, Point mairie) {
        Maison ma = m.maisons().get(id);
        Point pt = ma != null && ma.entree() != null && ma.entree().monde().equals(mairie.monde()) ? ma.entree()
                : ma != null && ma.centre() != null && ma.centre().monde().equals(mairie.monde()) ? ma.centre() : mairie;
        World w = plugin.getServer().getWorld(pt.monde());
        if (w == null) {
            return null;
        }
        return new Location(w, Math.floor(pt.x()) + 0.5, Math.floor(pt.y()), Math.floor(pt.z()) + 0.5);
    }

    private void alerte(Player p, String texte) {
        long now = System.currentTimeMillis();
        Long avant = derniereAlerte.get(p.getUniqueId());
        if (avant != null && now - avant < 2000) {
            return;
        }
        derniereAlerte.put(p.getUniqueId(), now);
        plugin.msg().actionBar(p, texte);
    }

    // ════════════════════════════════════════════════════════════
    //  Les objets du jeu ne quittent jamais leur joueur
    // ════════════════════════════════════════════════════════════

    private boolean jeu(@Nullable ItemStack i) {
        return m.objets().estObjetJeu(i);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJette(PlayerDropItemEvent event) {
        if (jeu(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            plugin.msg().actionBar(event.getPlayer(), "<red>Les objets du Loup-Garou ne se jettent pas.");
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClic(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p) || event.getView().getTopInventory().getHolder() instanceof MenuLG) {
            return;
        }
        ItemStack courant = event.getCurrentItem();
        ItemStack curseur = event.getCursor();
        ItemStack touche = event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0
                ? p.getInventory().getItem(event.getHotbarButton()) : null;
        ItemStack mainSecondaire = event.getClick() == ClickType.SWAP_OFFHAND ? p.getInventory().getItemInOffHand() : null;
        boolean objet = jeu(courant) || jeu(curseur) || jeu(touche) || jeu(mainSecondaire);
        if (!objet) {
            return;
        }
        InventoryType haut = event.getView().getTopInventory().getType();
        boolean conteneur = haut != InventoryType.CRAFTING && haut != InventoryType.CREATIVE;
        boolean jete = event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP
                || event.getSlotType() == InventoryType.SlotType.OUTSIDE;
        boolean sac = (jeu(curseur) && estSac(courant)) || (jeu(courant) && estSac(curseur));
        if (conteneur || jete || sac) {
            event.setCancelled(true);
            plugin.msg().actionBar(p, "<red>Les objets du Loup-Garou restent sur toi : on ne les range nulle part.");
        }
    }

    private static boolean estSac(@Nullable ItemStack i) {
        return i != null && i.getType().name().endsWith("BUNDLE");
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onGlisse(InventoryDragEvent event) {
        if (!jeu(event.getOldCursor()) || event.getView().getTopInventory().getHolder() instanceof MenuLG) {
            return;
        }
        InventoryType haut = event.getView().getTopInventory().getType();
        if (haut == InventoryType.CRAFTING || haut == InventoryType.CREATIVE) {
            return;
        }
        int taille = event.getView().getTopInventory().getSize();
        for (int slot : event.getRawSlots()) {
            if (slot < taille) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntite(PlayerInteractEntityEvent event) {
        ItemStack i = event.getHand() == EquipmentSlot.OFF_HAND ? event.getPlayer().getInventory().getItemInOffHand()
                : event.getPlayer().getInventory().getItemInMainHand();
        if (!jeu(i)) {
            return;
        }
        if (event.getRightClicked() instanceof Player cible) {
            if (event.getHand() == EquipmentSlot.HAND) {
                m.jeu().utiliserSur(event.getPlayer(), cible, i);
            }
            event.setCancelled(true);
            return;
        }
        event.setCancelled(true); // cadres, supports, allays, montures… : rien ne prend un objet du jeu
    }

    /**
     * Un objet du jeu n'est jamais un ingrédient (sceptique 2.4.0, point 2) : posé dans la grille 2×2 ou sur un établi,
     * il ne donne aucun résultat (sinon : Griffes + Griffes = une épée en fer de survie, une épée réparée, une
     * bannière consommée…). Il peut rester dans la grille : il revient à la fermeture comme un objet ordinaire.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareArtisanat(PrepareItemCraftEvent event) {
        if (contientObjetJeu(event.getInventory().getMatrix())) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onArtisanat(CraftItemEvent event) {
        if (contientObjetJeu(event.getInventory().getMatrix())) {
            event.setCancelled(true);
            event.getInventory().setResult(null);
            if (event.getWhoClicked() instanceof Player p) {
                plugin.msg().actionBar(p, "<red>Les objets du Loup-Garou ne servent à rien fabriquer.");
            }
        }
    }

    private boolean contientObjetJeu(@Nullable ItemStack[] grille) {
        if (grille == null) {
            return false;
        }
        for (ItemStack i : grille) {
            if (jeu(i)) {
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSupport(PlayerArmorStandManipulateEvent event) {
        if (jeu(event.getPlayerItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteragit(PlayerInteractEvent event) {
        ItemStack i = event.getItem();
        if (!jeu(i)) {
            return;
        }
        Block b = event.getClickedBlock();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && b != null && rangeUnObjet(b.getType())) {
            event.setUseInteractedBlock(Event.Result.DENY);
        }
        if (event.getHand() == EquipmentSlot.HAND || event.getHand() == EquipmentSlot.OFF_HAND) {
            m.jeu().utiliser(event, i);
        }
    }

    /** Les blocs où un clic droit pose l'objet tenu (pot décoré, étagères, présentoirs…). */
    static boolean rangeUnObjet(Material t) {
        String n = t.name();
        return t == Material.DECORATED_POT || n.endsWith("_SHELF") || t == Material.CHISELED_BOOKSHELF
                || t == Material.JUKEBOX || t == Material.LECTERN || t == Material.FLOWER_POT || t == Material.CAMPFIRE
                || t == Material.SOUL_CAMPFIRE || t == Material.COMPOSTER || t == Material.VAULT
                || t == Material.CRAFTER || t == Material.BREWING_STAND;
    }

    /** Filet de sécurité : un objet du jeu n'apparaît jamais par terre (il reste attendu et sera redonné). */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onApparait(ItemSpawnEvent event) {
        if (jeu(event.getEntity().getItemStack())) {
            event.setCancelled(true);
        }
    }

    /**
     * Une vraie mort (monstre, chute, lave) : les objets du jeu ne tombent pas et ne vont jamais dans la tombe GravesX
     * (retirés du butin avant elle) ; ils sont gardés pour la réapparition. Rien d'autre ne change : c'est une mort de
     * survie normale, qui ne compte pas dans le jeu.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onMort(PlayerDeathEvent event) {
        if (event.getKeepInventory()) {
            return;
        }
        Iterator<ItemStack> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemStack i = it.next();
            if (jeu(i)) {
                it.remove();
                event.getItemsToKeep().add(i);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les objets du jeu ne font gagner ni progrès ni recette
    // ════════════════════════════════════════════════════════════

    /**
     * Recevoir un objet du jeu (écho, longue-vue, bouclier…) ne doit débloquer aucune recette ni aucun progrès de la
     * survie : un critère « has_&lt;objet&gt; » (recettes, inventaire) gagné alors que le joueur n'a cet objet qu'en objet
     * du jeu est refusé ; et les progrès de la longue-vue et du bouclier ne se gagnent pas avec ceux du jeu (les autres
     * critères gagnés en tenant un objet du jeu ne sont pas retardés).
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onProgres(com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent event) {
        Player p = event.getPlayer();
        if (jeu(p.getActiveItem()) && progresDObjet(event.getAdvancement().getKey().getKey())) {
            event.setCancelled(true);
            return;
        }
        String c = event.getCriterion();
        if (!c.startsWith("has_")) {
            return;
        }
        Material mat = Material.matchMaterial(c.substring(4));
        if (mat != null && aSeulementEnObjetDuJeu(p, mat)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onRecette(org.bukkit.event.player.PlayerRecipeDiscoverEvent event) {
        if (jeu(event.getPlayer().getActiveItem())) {
            event.setCancelled(true);
        }
    }

    /** Les progrès gagnés en se servant d'une longue-vue ou d'un bouclier (adventure/spyglass_at_*, deflect_arrow…). */
    static boolean progresDObjet(String chemin) {
        return chemin.contains("spyglass") || chemin.contains("deflect");
    }

    private boolean aSeulementEnObjetDuJeu(Player p, Material mat) {
        boolean jeu = false;
        for (ItemStack i : p.getInventory().getContents()) {
            if (i != null && i.getType() == mat) {
                if (!jeu(i)) {
                    return false;
                }
                jeu = true;
            }
        }
        ItemStack c = p.getItemOnCursor();
        if (c.getType() == mat) {
            if (!jeu(c)) {
                return false;
            }
            jeu = true;
        }
        return jeu;
    }

    // ════════════════════════════════════════════════════════════
    //  Tombes oubliées
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntites(EntitiesLoadEvent event) {
        PartieLG p = m.partie();
        String encours = p != null && p.lancee() ? p.id() : null;
        Tombes.retirer(event.getEntities().toArray(new Entity[0]), id -> !id.equals(encours));
    }
}
