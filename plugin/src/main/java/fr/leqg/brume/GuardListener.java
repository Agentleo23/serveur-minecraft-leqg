package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.leqg.brume.BorderMath.cell;

/**
 * L'étanchéité de la Brume : aucun joueur en survie (hors bypass) ne doit pouvoir se retrouver dans un
 * chunk verrouillé, quel que soit le moyen (marche, saut, chute, élytres, eau, poussée, véhicule, perle,
 * chorus, portail, commande, connexion, réapparition…).
 *
 * <p>Principe : on refuse le déplacement au moment où il se produit (en laissant le joueur glisser le long
 * du mur quand c'est possible, pour éviter l'effet « élastique »), puis une vérification périodique ramène
 * en lieu sûr quiconque serait passé entre les mailles.</p>
 */
final class GuardListener implements Listener {

    private static final double MAX_LAST_SAFE_DISTANCE_SQ = 128 * 128;

    private final BrumeModule module;
    private final LeqgPlugin plugin;
    private final Territory t;
    /** Dernière position au sol connue dans un chunk libre (pour ramener le joueur tout près). */
    private final Map<UUID, Location> lastSafe = new HashMap<>();
    /** Joueurs en cours de téléportation de secours (évite les doublons ; complété hors tick possible). */
    private final Set<UUID> rescuing = ConcurrentHashMap.newKeySet();

    GuardListener(BrumeModule module) {
        this.module = module;
        this.plugin = module.plugin();
        this.t = module.territory();
    }

    // ════════════════════════════════════════════════════════════
    //  Déplacements (marche, sprint, saut, chute, nage, élytres, poussées…)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedPosition()) {
            return;
        }
        Location to = e.getTo();
        World w = to.getWorld();
        if (!t.isOverworld(w)) {
            return;
        }
        Location from = e.getFrom();
        int tcx = cell(to.getX());
        int tcz = cell(to.getZ());
        int fcx = cell(from.getX());
        int fcz = cell(from.getZ());
        boolean toFree = t.isFree(tcx, tcz);
        if (toFree) {
            boolean sameChunk = tcx == fcx && tcz == fcz;
            boolean sideStep = Math.abs(tcx - fcx) + Math.abs(tcz - fcz) == 1;
            // Chemin direct d'un chunk libre à lui-même ou à un voisin libre : cas de 99,9 % des événements.
            // Sortir de la Brume (départ verrouillé, arrivée libre) est toujours permis.
            if (sameChunk || sideStep || !t.isFree(fcx, fcz)) {
                return;
            }
        }
        if (!t.active()) {
            return;
        }
        Player p = e.getPlayer();
        if (module.bypass(p)) {
            return;
        }
        if (!t.isFree(fcx, fcz)) {
            // déjà dans la Brume et s'y enfonce : on le ramène en lieu sûr
            Location target = rescueTarget(p);
            e.setTo(target);
            module.chatThrottled(p, "secours", 5000);
            return;
        }
        BrumeConfig cfg = module.cfg();
        BorderMath.Resolution r = BorderMath.resolve(from.getX(), from.getZ(), to.getX(), to.getZ(), cfg.margin, t);
        if (r == null) {
            return;
        }
        Location dest = new Location(w, r.x(), to.getY(), r.z(), to.getYaw(), to.getPitch());
        if (r.rescue() || !t.isFree(cell(dest.getX()), cell(dest.getZ())) || !fits(p, dest)) {
            dest = new Location(w, from.getX(), from.getY(), from.getZ(), to.getYaw(), to.getPitch());
        }
        e.setTo(dest);
        repel(p, from, to, r);
    }

    /** true si la boîte de collision du joueur tient à cet endroit (pas de bloc solide). */
    private static boolean fits(Player p, Location dest) {
        BoundingBox box = p.getBoundingBox();
        double hw = Math.max(0.1, box.getWidthX() / 2 - 0.02);
        double h = Math.max(0.4, box.getHeight() - 0.05);
        BoundingBox at = new BoundingBox(dest.getX() - hw, dest.getY() + 0.02, dest.getZ() - hw,
                dest.getX() + hw, dest.getY() + h, dest.getZ() + hw);
        return !dest.getWorld().hasCollisionsIn(at);
    }

    /** Poussée douce loin du mur + son + bouffée de brume + message (avec délais anti-spam). */
    private void repel(Player p, Location from, Location to, BorderMath.Resolution r) {
        BrumeConfig cfg = module.cfg();
        long now = System.currentTimeMillis();
        UUID id = p.getUniqueId();
        double mx = to.getX() - from.getX();
        double mz = to.getZ() - from.getZ();
        // composante du mouvement vers le mur / le long du mur
        double into = Math.abs(r.normalX() * mx + r.normalZ() * mz);
        double along = Math.abs(r.normalZ() * mx + r.normalX() * mz);
        boolean headOn = into >= along * 0.75;
        if ((cfg.pushHorizontal > 0 || cfg.pushVertical > 0) && (headOn || p.isGliding())
                && module.cooldowns().ready(id, "push", now, cfg.pushCooldownTicks * 50L)) {
            Vector v;
            if (p.isGliding()) {
                // en vol plané : on « rebondit » sur la Brume au lieu de s'y écraser
                double vx = mx;
                double vz = mz;
                if (r.normalX() != 0) {
                    vx = r.normalX() * Math.max(cfg.pushHorizontal, Math.abs(mx) * 0.6);
                }
                if (r.normalZ() != 0) {
                    vz = r.normalZ() * Math.max(cfg.pushHorizontal, Math.abs(mz) * 0.6);
                }
                v = new Vector(vx, to.getY() - from.getY(), vz);
            } else {
                v = new Vector(r.normalX() * cfg.pushHorizontal, cfg.pushVertical, r.normalZ() * cfg.pushHorizontal);
            }
            // appliquée au tick suivant : la correction de position (setTo) remet sinon la vitesse à zéro
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && !module.bypass(p)) {
                    p.setVelocity(v);
                }
            });
        }
        if (module.cooldowns().ready(id, "push-fx", now, 900)) {
            module.play(p, cfg.pushSound);
            double wx = r.x() - r.normalX() * cfg.margin;
            double wz = r.z() - r.normalZ() * cfg.margin;
            p.spawnParticle(Particle.CLOUD, wx, to.getY() + 1.0, wz, 6,
                    r.normalX() != 0 ? 0.05 : 0.35, 0.45, r.normalZ() != 0 ? 0.05 : 0.35, 0.01);
        }
        module.actionBar(p, "repousse", cfg.messageCooldownMs);
        module.cooldowns().ready(id, "ab:approche", now, 0); // le message d'approche attend son tour
    }

    // ════════════════════════════════════════════════════════════
    //  Téléportations (perle, chorus, commande, portails, lit, descente de monture…)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Location to = e.getTo();
        if (to == null || !t.locked(to)) {
            return;
        }
        Player p = e.getPlayer();
        if (module.bypass(p)) {
            return;
        }
        TeleportCause cause = e.getCause();
        switch (cause) {
            case NETHER_PORTAL, END_PORTAL, END_GATEWAY -> {
                e.setTo(module.safeSpots().sanctuaryReturn());
                deflected(p);
            }
            case DISMOUNT, EXIT_BED -> {
                Location from = e.getFrom();
                Location dest = !t.locked(from) ? from.clone() : rescueTarget(p);
                dest.setYaw(to.getYaw());
                dest.setPitch(to.getPitch());
                e.setTo(dest);
            }
            case ENDER_PEARL -> {
                e.setCancelled(true);
                pearlSwallowed(p, to);
            }
            case CONSUMABLE_EFFECT -> {
                e.setCancelled(true);
                module.actionBar(p, "chorus", 1500);
            }
            default -> {
                e.setCancelled(true);
                if (cause.name().startsWith("CHORUS")) {
                    module.actionBar(p, "chorus", 1500);
                } else {
                    module.chatThrottled(p, "teleportation", 2000);
                }
            }
        }
    }

    /** Perle de l'Ender qui atterrit dans la Brume : elle disparaît avant de téléporter qui que ce soit. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof EnderPearl pearl) || !(pearl.getShooter() instanceof Player p)) {
            return;
        }
        Location at = pearl.getLocation();
        if (!t.locked(at) || module.bypass(p)) {
            return;
        }
        e.setCancelled(true);
        pearl.remove();
        pearlSwallowed(p, at);
    }

    private void pearlSwallowed(Player p, Location at) {
        if (at.getWorld() != null) {
            at.getWorld().spawnParticle(Particle.REVERSE_PORTAL, at, 24, 0.3, 0.3, 0.3, 0.05);
        }
        module.actionBar(p, "perle", 1000);
        module.play(p, "minecraft:entity.enderman.teleport", 0.7f, 0.5f);
    }

    /** Portail (Nether ou End) dont la sortie tomberait dans la Brume : déviation vers le Sanctuaire. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        Player p = e.getPlayer();
        if (module.bypass(p)) {
            return;
        }
        Location to = e.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        if (to.getWorld().getEnvironment() == World.Environment.NETHER && module.nether().isLocked()) {
            e.setCancelled(true);
            module.chatThrottled(p, "nether-ferme", 5000);
            return;
        }
        if (t.locked(to)) {
            e.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) {
                    p.teleportAsync(module.safeSpots().sanctuaryReturn(), TeleportCause.PLUGIN);
                    deflected(p);
                }
            });
        }
    }

    /** Objets, créatures et véhicules qui passeraient un portail vers la Brume (ou vers un Nether fermé). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent e) {
        Location to = e.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        for (Entity passenger : e.getEntity().getPassengers()) {
            if (passenger instanceof Player p && module.bypass(p)) {
                return;
            }
        }
        if ((to.getWorld().getEnvironment() == World.Environment.NETHER && module.nether().isLocked()) || t.locked(to)) {
            e.setCancelled(true);
        }
    }

    private void deflected(Player p) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                module.chatThrottled(p, "portail-devie", 3000);
                module.play(p, "minecraft:entity.illusioner.mirror_move", 0.9f, 0.8f);
            }
        }, 10L);
    }

    // ════════════════════════════════════════════════════════════
    //  Véhicules (bateaux, wagonnets, chevaux, cochons, arpenteurs…)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH)
    public void onVehicleMove(VehicleMoveEvent e) {
        Location to = e.getTo();
        if (!t.isOverworld(to.getWorld()) || t.isFree(cell(to.getX()), cell(to.getZ())) || !t.active()) {
            return;
        }
        Vehicle v = e.getVehicle();
        Location from = e.getFrom();
        List<Player> riders = new ArrayList<>();
        boolean bypassRider = false;
        for (Entity passenger : v.getPassengers()) {
            if (passenger instanceof Player pl) {
                if (module.bypass(pl)) {
                    bypassRider = true;
                } else {
                    riders.add(pl);
                }
            }
        }
        if (bypassRider && riders.isEmpty()) {
            return; // un admin en créatif pilote : rien à faire
        }
        if (!t.isFree(cell(from.getX()), cell(from.getZ()))) {
            // le véhicule était déjà dans la Brume : on récupère seulement les joueurs
            for (Player r : riders) {
                rescue(r, "secours");
            }
            return;
        }
        if (v instanceof LivingEntity) {
            // monture vivante : elle se promène où elle veut tant que personne ne la monte
            if (riders.isEmpty()) {
                return;
            }
            dismountAndStop(v, from, riders);
        } else if (v instanceof Minecart) {
            // wagonnet : arrêté net au bord de la Brume, passagers à bord, et renvoyé doucement en arrière
            Vector back = from.toVector().subtract(to.toVector()).setY(0);
            v.teleport(from); // depuis 1.21.10, les passagers restent à bord lors d'une téléportation
            v.setVelocity(back.lengthSquared() > 1e-8 ? back.normalize().multiply(0.2) : new Vector());
        } else {
            // bateau & co : on descend les joueurs et on arrête l'embarcation pour ne pas la perdre dans la Brume
            dismountAndStop(v, from, riders);
        }
        for (Player r : riders) {
            module.actionBar(r, "vehicule", 2000);
            if (module.cooldowns().ready(r.getUniqueId(), "push-fx", System.currentTimeMillis(), 900)) {
                module.play(r, module.cfg().pushSound);
            }
        }
    }

    private void dismountAndStop(Vehicle v, Location from, List<Player> riders) {
        for (Player r : riders) {
            v.removePassenger(r);
        }
        v.setVelocity(new Vector());
        v.teleport(from);
        for (Player r : riders) {
            Location dest = from.clone();
            dest.setYaw(r.getLocation().getYaw());
            dest.setPitch(r.getLocation().getPitch());
            r.teleport(dest, TeleportCause.PLUGIN);
        }
    }

    /** On ne monte pas sur une monture / dans un véhicule situé dans la Brume. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMount(EntityMountEvent e) {
        if (!(e.getEntity() instanceof Player p) || module.bypass(p)) {
            return;
        }
        if (t.locked(e.getMount().getLocation())) {
            e.setCancelled(true);
            module.actionBar(p, "vehicule-brume", 2000);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Connexion, réapparition, changement de mode de jeu
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (module.bypass(p) || !t.locked(p.getLocation())) {
            return;
        }
        if (p.isInsideVehicle()) {
            p.leaveVehicle();
        }
        p.teleport(module.safeSpots().sanctuaryReturn(), TeleportCause.PLUGIN);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                module.chat(p, "connexion");
            }
        }, 40L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        if (t.locked(e.getRespawnLocation()) && !module.bypass(e.getPlayer())) {
            e.setRespawnLocation(module.safeSpots().sanctuaryReturn());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent e) {
        Player p = e.getPlayer();
        // le nouveau mode n'est appliqué qu'après l'événement : on vérifie au tick suivant
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) {
                checkPlayer(p);
            }
        });
    }

    // ════════════════════════════════════════════════════════════
    //  Vérification périodique de sécurité & secours
    // ════════════════════════════════════════════════════════════

    /** Appelée toutes les {@code frontiere.verification-ticks} ticks par le module. */
    void periodicCheck() {
        if (!t.active() || t.overworld() == null) {
            return;
        }
        for (Player p : t.overworld().getPlayers()) {
            checkPlayer(p);
        }
    }

    /** Mémorise la dernière position sûre, ou ramène le joueur s'il est dans la Brume. */
    void checkPlayer(Player p) {
        if (!t.isOverworld(p.getWorld())) {
            return;
        }
        Location l = p.getLocation();
        if (!t.locked(l)) {
            if (!p.isInsideVehicle() && !p.isGliding() && standsOnSomething(l)) {
                lastSafe.put(p.getUniqueId(), l);
            }
            return;
        }
        if (!module.bypass(p)) {
            rescue(p, "secours");
        }
    }

    private static boolean standsOnSomething(Location l) {
        Block below = l.getBlock().getRelative(BlockFace.DOWN);
        return below.isSolid() || l.getBlock().isSolid() || l.getBlock().isLiquid();
    }

    /** Ramène le joueur en lieu sûr (asynchrone : le chunk d'arrivée est chargé sans bloquer le serveur). */
    void rescue(Player p, String messageKey) {
        UUID id = p.getUniqueId();
        if (!rescuing.add(id)) {
            return;
        }
        if (p.isInsideVehicle()) {
            p.leaveVehicle();
        }
        Location target = rescueTarget(p);
        p.teleportAsync(target, TeleportCause.PLUGIN).whenComplete((ok, err) -> rescuing.remove(id));
        module.chatThrottled(p, messageKey, 5000);
        module.play(p, module.cfg().pushSound);
    }

    /** Dernière position sûre si elle est proche, sinon le Sanctuaire. */
    Location rescueTarget(Player p) {
        Location cur = p.getLocation();
        Location ls = lastSafe.get(p.getUniqueId());
        if (ls != null && ls.getWorld() == cur.getWorld() && !t.locked(ls)
                && ls.distanceSquared(cur) <= MAX_LAST_SAFE_DISTANCE_SQ) {
            Location c = ls.clone();
            c.setYaw(cur.getYaw());
            c.setPitch(cur.getPitch());
            return c;
        }
        return module.safeSpots().sanctuaryReturn();
    }

    void forget(UUID id) {
        lastSafe.remove(id);
        rescuing.remove(id);
    }
}
