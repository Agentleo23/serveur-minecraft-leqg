package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import io.papermc.paper.entity.TeleportFlag;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.PortalType;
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
import org.bukkit.event.player.PlayerChangedWorldEvent;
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
import java.util.Locale;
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
            module.debugThrottled(p.getUniqueId(), "deja-dedans", 2000, () -> p.getName()
                    + " se déplace DANS la Brume (chunk " + fcx + ", " + fcz + " → " + tcx + ", " + tcz + ", "
                    + BrumeModule.mode(p) + ") : ramené en " + module.at(target)
                    + " (" + targetKind(target) + ")");
            return;
        }
        BrumeConfig cfg = module.cfg();
        BorderMath.Resolution r = BorderMath.resolve(from.getX(), from.getZ(), to.getX(), to.getZ(), cfg.margin, t);
        if (r == null) {
            return;
        }
        Location dest = new Location(w, r.x(), to.getY(), r.z(), to.getYaw(), to.getPitch());
        boolean stay = r.rescue() || !t.isFree(cell(dest.getX()), cell(dest.getZ())) || !fits(p, dest);
        if (stay) {
            dest = new Location(w, from.getX(), from.getY(), from.getZ(), to.getYaw(), to.getPitch());
        }
        if (p.isInsideVehicle() && holdBackMount(p, to, dest)) {
            return;
        }
        e.setTo(dest);
        repel(p, from, to, r);
        if (module.debugging()) {
            Location d = dest;
            module.debugThrottled(p.getUniqueId(), "repousse", 1000, () -> String.format(Locale.ROOT,
                    "%s repoussé : allait du chunk %d, %d (libre) vers %d, %d (%s)%s, replacé en %.2f, %.2f (%s)",
                    p.getName(), fcx, fcz, tcx, tcz, t.isFree(tcx, tcz) ? "libre, mais le trajet coupe la Brume" : "Brume",
                    p.isGliding() ? " en vol plané" : (p.isSprinting() ? " en courant" : ""),
                    d.getX(), d.getZ(), stay ? "laissé sur place" : (r.slid() ? "glisse le long du mur" : "arrêté au bord")));
        }
    }

    /**
     * Monture pilotée par le joueur (cheval, cochon, chameau, bateau…) : Paper l'a déjà avancée quand cet événement
     * arrive, et {@code setTo} ferait descendre le cavalier en laissant la monture contre le mur. On recule donc la
     * monture avec son cavalier en selle, du même écart que le joueur.
     *
     * @return false si ce n'est pas possible (le joueur est alors replacé seul, comme à pied)
     */
    private boolean holdBackMount(Player p, Location to, Location dest) {
        Entity vehicle = p.getVehicle();
        if (vehicle == null || !canBringBack(vehicle)) {
            return false;
        }
        Location back = vehicle.getLocation().add(dest.getX() - to.getX(), 0, dest.getZ() - to.getZ());
        if (!t.isFree(cell(back.getX()), cell(back.getZ()))
                || !vehicle.teleport(back, TeleportCause.PLUGIN, TeleportFlag.EntityState.RETAIN_PASSENGERS)) {
            return false;
        }
        vehicle.setVelocity(new Vector());
        module.actionBar(p, "vehicule", 2000);
        if (module.cooldowns().ready(p.getUniqueId(), "push-fx", System.currentTimeMillis(), 900)) {
            module.play(p, module.cfg().pushSound);
        }
        module.debugThrottled(p.getUniqueId(), "monture", 1000, () -> String.format(Locale.ROOT,
                "%s à %s : arrêté au bord de la Brume (chunk %d, %d), monture reculée en %.2f, %.2f, cavalier en selle",
                p.getName(), vehicle.getType().name().toLowerCase(Locale.ROOT), cell(to.getX()), cell(to.getZ()),
                back.getX(), back.getZ()));
        return true;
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
                // destination FINALE d'un portail (portail existant trouvé dans la Brume, sortie de l'End…)
                Location dest = module.safeSpots().sanctuaryReturn();
                module.debug(() -> "Portail (" + cause.name().toLowerCase(Locale.ROOT) + ") : " + p.getName()
                        + " arriverait dans la Brume en " + module.at(to) + " → dévié vers le Sanctuaire " + module.at(dest));
                e.setTo(dest);
                deflected(p);
            }
            case DISMOUNT, EXIT_BED -> {
                Location from = e.getFrom();
                Location dest = !t.locked(from) ? from.clone() : rescueTarget(p);
                dest.setYaw(to.getYaw());
                dest.setPitch(to.getPitch());
                module.debug(() -> p.getName() + (cause == TeleportCause.DISMOUNT ? " descend de sa monture" : " sort du lit")
                        + " vers la Brume (" + module.at(to) + ") : replacé en " + module.at(dest));
                e.setTo(dest);
            }
            case ENDER_PEARL -> {
                e.setCancelled(true);
                module.debug(() -> "Perle de l'Ender de " + p.getName() + " : téléportation vers la Brume (" + module.at(to)
                        + ") annulée");
                pearlSwallowed(p, to);
            }
            case CONSUMABLE_EFFECT -> {
                e.setCancelled(true);
                module.debugThrottled(p.getUniqueId(), "chorus", 500, () -> "Fruit de chorus de " + p.getName()
                        + " : saut vers la Brume (" + module.at(to) + ") annulé");
                module.actionBar(p, "chorus", 1500);
            }
            default -> {
                e.setCancelled(true);
                module.debug(() -> "Téléportation de " + p.getName() + " (cause " + cause.name().toLowerCase(Locale.ROOT)
                        + ") vers la Brume (" + module.at(to) + ") annulée — admins : /leqg bypass ou mode spectateur");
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
        module.debug(() -> "Perle de l'Ender de " + p.getName() + " tombée dans la Brume en " + module.at(at) + " : engloutie");
        pearlSwallowed(p, at);
    }

    private void pearlSwallowed(Player p, Location at) {
        if (at.getWorld() != null) {
            at.getWorld().spawnParticle(Particle.REVERSE_PORTAL, at, 24, 0.3, 0.3, 0.3, 0.05);
        }
        module.actionBar(p, "perle", 1000);
        module.play(p, "minecraft:entity.enderman.teleport", 0.7f, 0.5f);
    }

    /**
     * Portail : Nether scellé avant le chapitre d'ouverture ; sortie de l'End dans la Brume → Sanctuaire.
     *
     * <p>Pour un portail du Nether, {@code getTo()} n'est que le CENTRE de la recherche (coordonnées du Nether
     * ×8) : le joueur arrivera au portail existant le plus proche dans le rayon de recherche (128 blocs côté
     * surface), qui peut très bien être dans un chunk libre alors que ce centre est dans la Brume. On laisse donc
     * Minecraft chercher, et on contrôle le résultat :</p>
     * <ul>
     *   <li>aucun portail à portée : Minecraft en crée un, refusé s'il touche la Brume ; le joueur est alors dévié
     *       vers le Sanctuaire ({@link NetherGate#onPortalCreate}) ;</li>
     *   <li>portail trouvé dans la Brume : la téléportation finale (cause NETHER_PORTAL) est déviée
     *       ({@link #onTeleport}), avec un dernier filet à l'arrivée ({@link #onWorldChange}).</li>
     * </ul>
     */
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
            module.debugThrottled(p.getUniqueId(), "nether-ferme", 3000, () -> p.getName()
                    + " : passage vers le Nether refusé (scellé jusqu'au chapitre " + module.cfg().netherChapter + ")");
            return;
        }
        if (!t.isOverworld(to.getWorld())) {
            return;
        }
        if (e.getCause() == TeleportCause.NETHER_PORTAL) {
            module.debug(() -> p.getName() + " prend un portail du Nether vers la surface : centre de recherche "
                    + module.at(to) + ", rayon " + e.getSearchRadius() + " blocs ; un portail existant sera utilisé, "
                    + (e.getCanCreatePortal() ? "sinon un nouveau sera créé (refusé s'il touche la Brume)" : "sans création"));
            return;
        }
        if (t.locked(to)) { // sortie de l'End : destination exacte (point de réapparition du joueur)
            e.setCancelled(true);
            module.debug(() -> "Portail (" + e.getCause().name().toLowerCase(Locale.ROOT) + ") de " + p.getName()
                    + " : sortie dans la Brume (" + module.at(to) + ") → Sanctuaire");
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) {
                    p.teleportAsync(module.safeSpots().sanctuaryReturn(), TeleportCause.PLUGIN);
                    deflected(p);
                }
            });
        }
    }

    /**
     * Dernier filet : un joueur qui arrive dans l'Overworld au milieu de la Brume (portail, monture qui passe un
     * portail…) est renvoyé au Sanctuaire sans attendre la vérification périodique.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (!t.isOverworld(p.getWorld()) || !t.locked(p.getLocation()) || module.bypass(p)) {
            return;
        }
        World origin = e.getFrom();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || !t.isOverworld(p.getWorld()) || !t.locked(p.getLocation()) || module.bypass(p)) {
                return;
            }
            Location dest = module.safeSpots().sanctuaryReturn();
            module.debug(() -> p.getName() + " arrive de " + origin.getName() + " au milieu de la Brume ("
                    + module.at(p.getLocation()) + ") → Sanctuaire " + module.at(dest));
            if (p.isInsideVehicle()) {
                p.leaveVehicle();
            }
            p.teleportAsync(dest, TeleportCause.PLUGIN);
            deflected(p);
        });
    }

    /**
     * Objets, créatures et véhicules qui passeraient un portail vers un Nether fermé, ou vers la Brume par la
     * sortie de l'End. Pour un portail du Nether, comme pour les joueurs ({@link #onPortal}), la destination
     * n'est que le centre de la recherche : on laisse Minecraft trouver le portail relié (la création d'un portail
     * dans la Brume reste refusée par {@link NetherGate#onPortalCreate}).
     */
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
        boolean netherClosed = to.getWorld().getEnvironment() == World.Environment.NETHER && module.nether().isLocked();
        boolean netherPortal = e.getPortalType() == PortalType.NETHER;
        if (netherClosed || (!netherPortal && t.locked(to))) {
            e.setCancelled(true);
            module.debugThrottled(null, "portail-entite:" + e.getEntity().getType(), 5000, () -> "Portail refusé à "
                    + e.getEntity().getType().name().toLowerCase(Locale.ROOT) + " (" + module.at(e.getFrom()) + ") : "
                    + (netherClosed ? "Nether scellé" : "sortie dans la Brume " + module.at(to)));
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
            // le véhicule était déjà dans la Brume : on récupère les joueurs (avec la monture si possible)
            for (Player r : riders) {
                rescue(r, "secours");
            }
            return;
        }
        module.debugThrottled(v.getUniqueId(), "vehicule", 1000, () -> v.getType().name().toLowerCase(Locale.ROOT)
                + " de " + riders.stream().map(Player::getName).toList() + " arrêté au bord de la Brume : chunk "
                + cell(from.getX()) + ", " + cell(from.getZ()) + " → " + cell(to.getX()) + ", " + cell(to.getZ()));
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
            module.debug(() -> p.getName() + " ne peut pas monter sur " + e.getMount().getType().name().toLowerCase(Locale.ROOT)
                    + " : la monture est dans la Brume (" + module.at(e.getMount().getLocation()) + ")");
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
        Location dest = module.safeSpots().sanctuaryReturn();
        module.debug(() -> "Connexion de " + p.getName() + " dans la Brume (" + module.at(p.getLocation()) + ") → Sanctuaire "
                + module.at(dest));
        p.teleport(dest, TeleportCause.PLUGIN);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                module.chat(p, "connexion");
            }
        }, 40L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        if (t.locked(e.getRespawnLocation()) && !module.bypass(e.getPlayer())) {
            Location planned = e.getRespawnLocation();
            module.debug(() -> "Réapparition de " + e.getPlayer().getName() + " prévue dans la Brume (" + module.at(planned)
                    + ") → Sanctuaire");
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

    /**
     * Ramène le joueur en lieu sûr (asynchrone : le chunk d'arrivée est chargé sans bloquer le serveur). Un joueur
     * à cheval, en bateau ou en wagonnet est ramené AVEC sa monture quand c'est possible, sinon il en descend.
     */
    void rescue(Player p, String messageKey) {
        UUID id = p.getUniqueId();
        if (!rescuing.add(id)) {
            return;
        }
        Location from = p.getLocation();
        Location target = rescueTarget(p);
        Entity vehicle = p.getVehicle();
        boolean withMount = vehicle != null && canBringBack(vehicle);
        module.debug(() -> p.getName() + " est dans la Brume (" + module.at(from) + ", " + BrumeModule.mode(p)
                + (vehicle != null ? ", à bord de " + vehicle.getType().name().toLowerCase(Locale.ROOT) : "")
                + ") → ramené en " + module.at(target) + " (" + targetKind(target) + ")"
                + (vehicle != null ? (withMount ? " avec sa monture" : " sans sa monture") : ""));
        if (withMount) {
            vehicle.teleportAsync(target, TeleportCause.PLUGIN, TeleportFlag.EntityState.RETAIN_PASSENGERS)
                    .whenComplete((ok, err) -> Bukkit.getScheduler().runTask(plugin, () -> {
                        rescuing.remove(id);
                        if (!Boolean.TRUE.equals(ok) && p.isOnline() && t.locked(p.getLocation()) && !module.bypass(p)) {
                            // la monture n'a pas pu suivre : le joueur passe seul
                            module.debug(() -> "La monture de " + p.getName() + " n'a pas pu être ramenée : il revient seul");
                            p.leaveVehicle();
                            p.teleportAsync(target, TeleportCause.PLUGIN);
                        }
                    }));
        } else {
            if (p.isInsideVehicle()) {
                p.leaveVehicle();
            }
            p.teleportAsync(target, TeleportCause.PLUGIN).whenComplete((ok, err) -> rescuing.remove(id));
        }
        module.chatThrottled(p, messageKey, 5000);
        module.play(p, module.cfg().pushSound);
    }

    /**
     * true si la monture du joueur peut être ramenée avec lui : elle n'est pas elle-même montée sur autre chose,
     * et elle ne porte pas d'admin en bypass.
     */
    private boolean canBringBack(Entity vehicle) {
        if (vehicle.isInsideVehicle() || !t.isOverworld(vehicle.getWorld())) {
            return false;
        }
        for (Entity passenger : vehicle.getPassengers()) {
            if (passenger instanceof Player pl && module.bypass(pl)) {
                return false;
            }
        }
        return true;
    }

    /** « Sanctuaire » ou « dernière position sûre » (pour le journal de débogage). */
    private String targetKind(Location target) {
        Location s = module.safeSpots().sanctuaryReturn();
        return s != null && s.getWorld() == target.getWorld() && s.distanceSquared(target) < 1
                ? "Sanctuaire" : "dernière position sûre";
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
