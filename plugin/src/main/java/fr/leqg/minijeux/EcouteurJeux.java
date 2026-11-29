package fr.leqg.minijeux;

import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.event.EspaceChangeEvent;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.monde.DessinSalon;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Les règles du salon et des arènes (thread principal). La survie n'est jamais concernée. */
final class EcouteurJeux implements Listener {

    private final MiniJeuxModule m;

    EcouteurJeux(MiniJeuxModule m) {
        this.m = m;
    }

    private boolean salon(@Nullable World w) {
        return w != null && m.salonWorld() != null && w.getUID().equals(m.salonWorld().getUID());
    }

    private static boolean admin(Player p) {
        return p.hasPermission("leqg.admin") && p.getGameMode() == GameMode.CREATIVE;
    }

    // ════════════════════════════════════════════════════════════
    //  Dégâts : jamais de vraie mort aux mini-jeux
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !Espaces.isMiniJeux(victim)) {
            return;
        }
        Player attacker = attaquant(event.getDamager());
        Partie p = m.partieDuMonde(victim.getWorld());
        if (attacker != null && (p == null || !p.type().regles().pvp())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !Espaces.isMiniJeux(victim)) {
            return;
        }
        World w = victim.getWorld();
        if (salon(w)) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                m.versArrivee(victim);
            }
            return;
        }
        Partie p = m.partieDuMonde(w);
        Participant part = p == null ? null : p.participant(victim.getUniqueId());
        if (p == null || part == null || !part.enVie() || p.etat() != Cycle.Etat.EN_COURS || p.enEntracte()) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID && p != null) {
                victim.teleport(p.pointSpectateurs());
            }
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        boolean lethal = event.getFinalDamage() >= victim.getHealth() + victim.getAbsorptionAmount();
        if (lethal || cause == EntityDamageEvent.DamageCause.VOID || cause == EntityDamageEvent.DamageCause.WORLD_BORDER
                || cause == EntityDamageEvent.DamageCause.KILL) {
            event.setCancelled(true);
            Player killer = event instanceof EntityDamageByEntityEvent ee ? attaquant(ee.getDamager()) : null;
            String why = cause == EntityDamageEvent.DamageCause.VOID ? "est tombé dans le vide"
                    : killer != null ? "a été éliminé" : "est éliminé";
            p.eliminer(victim, why, killer);
        }
    }

    private static @Nullable Player attaquant(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player p) || !Espaces.isMiniJeux(p)) {
            return;
        }
        Partie partie = m.partieDuMonde(p.getWorld());
        if (partie == null || !partie.type().regles().faim()) {
            if (event.getFoodLevel() < p.getFoodLevel()) {
                event.setCancelled(true);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Mouvements : vide du salon, attente immobile
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        if (!Espaces.isMiniJeux(p)) {
            return;
        }
        Location to = event.getTo();
        if (salon(p.getWorld())) {
            if (to.getY() < DessinSalon.SOL - 24 && p.getGameMode() != GameMode.SPECTATOR) {
                m.versArrivee(p);
            }
            return;
        }
        Partie partie = m.partieDuMonde(p.getWorld());
        if (partie != null && partie.doitResterSurPlace(p.getUniqueId())) {
            Location start = partie.pointDeDepart(p.getUniqueId());
            if (start != null && (Math.abs(to.getX() - start.getX()) > 0.05 || Math.abs(to.getZ() - start.getZ()) > 0.05
                    || to.getY() > start.getY() + 0.6)) {
                Location back = start.clone();
                back.setYaw(to.getYaw());
                back.setPitch(to.getPitch());
                event.setTo(back);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Blocs, objets, artisanat
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player p = event.getPlayer();
        if (!Espaces.isMiniJeux(p)) {
            return;
        }
        if (salon(p.getWorld())) {
            if (!admin(p)) {
                event.setCancelled(true);
            }
            return;
        }
        Partie partie = m.partieDuMonde(p.getWorld());
        Participant part = partie == null ? null : partie.participant(p.getUniqueId());
        if (partie == null || part == null || !part.enVie() || partie.etat() != Cycle.Etat.EN_COURS
                || partie.enEntracte() || !partie.type().regles().casser() || !partie.dansLArene(p)) {
            event.setCancelled(true);
            return;
        }
        event.setDropItems(false);
        partie.jeu().evenement(p, event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player p = event.getPlayer();
        if (!Espaces.isMiniJeux(p)) {
            return;
        }
        if (salon(p.getWorld())) {
            if (!admin(p)) {
                event.setCancelled(true);
            }
            return;
        }
        Partie partie = m.partieDuMonde(p.getWorld());
        Participant part = partie == null ? null : partie.participant(p.getUniqueId());
        if (partie == null || part == null || !part.enVie() || partie.etat() != Cycle.Etat.EN_COURS
                || partie.enEntracte() || !partie.type().regles().poser() || !partie.dansLArene(p)) {
            event.setCancelled(true);
            return;
        }
        partie.jeu().evenement(p, event);
    }

    /** Un projectile lancé par un joueur en jeu touche un bloc ou une entité : au jeu de décider (boules de neige…). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile pr = event.getEntity();
        if (!(pr.getShooter() instanceof Player p) || !Espaces.isMiniJeux(pr.getWorld())
                || !pr.getWorld().getUID().equals(p.getWorld().getUID())) {
            return;
        }
        Partie partie = m.partieDuMonde(pr.getWorld());
        Participant part = partie == null ? null : partie.participant(p.getUniqueId());
        if (partie == null || part == null || !part.enVie() || partie.etat() != Cycle.Etat.EN_COURS
                || partie.enEntracte() || !partie.dansLArene(p)) {
            return;
        }
        partie.jeu().evenement(p, event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!Espaces.isMiniJeux(p)) {
            return;
        }
        if (ObjetsSalon.role(event.getItemDrop().getItemStack()) != null) {
            event.setCancelled(true);
            return;
        }
        Partie partie = m.partieDuMonde(p.getWorld());
        Regles r = partie == null ? null : partie.type().regles();
        if (r == null || !r.jeter()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(PrepareItemCraftEvent event) {
        if (!(event.getView().getPlayer() instanceof Player p) || !Espaces.isMiniJeux(p)) {
            return;
        }
        Partie partie = m.partieDuMonde(p.getWorld());
        if (partie == null || !partie.type().regles().artisanat()) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        World w = event.getLocation().getWorld();
        if (!Espaces.isMiniJeux(w) || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM
                || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.COMMAND) {
            return;
        }
        // une créature posée par un joueur pendant le jeu (Build Battle : un animal, un support d'armure) : au jeu
        // de décider ; tout le reste (apparitions naturelles, golems, Wither…) n'apparaît jamais
        Partie partie = salon(w) ? null : m.partieDuMonde(w);
        boolean ok = false;
        if (partie != null && partie.etat() == Cycle.Etat.EN_COURS && !partie.enEntracte()) {
            try {
                ok = partie.jeu().accepteCreature(event);
            } catch (Throwable t) {
                ok = false;
            }
        }
        if (!ok) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Objets du salon, menu
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (!Espaces.isMiniJeux(p) || Espaces.isInTransfer(p.getUniqueId())) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack it = event.getItem();
        String role = ObjetsSalon.role(it);
        if (role == null) {
            return;
        }
        event.setCancelled(true);
        switch (role) {
            case ObjetsSalon.MENU -> m.ouvrirMenu(p);
            case ObjetsSalon.RETOUR -> m.retourEnSurvie(p);
            case ObjetsSalon.QUITTER -> m.quitterPartie(p);
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof MenuJeux menu)) {
            return;
        }
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player p && event.getClickedInventory() == event.getView().getTopInventory()
                && (event.getClick().isLeftClick() || event.getClick().isRightClick())) {
            int slot = event.getRawSlot();
            org.bukkit.Bukkit.getScheduler().runTask(m.plugin(), () -> menu.clic(p, slot));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof MenuJeux) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Arrivées et départs
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        m.oublier(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        m.annonceConnexion(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEspace(EspaceChangeEvent event) {
        if (event.to() == Espace.SURVIE) {
            m.tableau().oublier(event.getPlayer().getUniqueId());
        }
    }
}
