package fr.leqg.minijeux;

import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.event.EspaceChangeEvent;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.MenuDeJeu;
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

    /**
     * Un monde complet (le Manhunt : monde normal, Nether et End liés) vit comme en survie : créatures, butin, dégâts
     * des animaux et des monstres, explosions. Jamais une arène ordinaire, ni le salon, ni la survie.
     */
    private static boolean vivant(@Nullable World w) {
        return w != null && fr.leqg.core.espace.MondesLies.de(w) != null;
    }

    private static boolean admin(Player p) {
        return p.hasPermission("leqg.admin") && p.getGameMode() == GameMode.CREATIVE;
    }

    // ════════════════════════════════════════════════════════════
    //  Dégâts : jamais de vraie mort aux mini-jeux
    // ════════════════════════════════════════════════════════════

    /**
     * La partie où ce joueur est en jeu en ce moment (en vie, dans l'arène, pendant le jeu, hors entracte), ou null :
     * seuls ses gestes à lui sont passés au jeu.
     */
    private @Nullable Partie enJeu(Player p) {
        if (!Espaces.isMiniJeux(p)) {
            return null;
        }
        Partie partie = m.partieDuMonde(p.getWorld());
        Participant part = partie == null ? null : partie.participant(p.getUniqueId());
        if (partie == null || part == null || !part.enVie() || partie.etat() != Cycle.Etat.EN_COURS
                || partie.enEntracte() || !partie.dansLArene(p)) {
            return null;
        }
        return partie;
    }

    /** Passe un événement au jeu (une erreur du jeu ne casse jamais le reste). */
    private void auJeu(Partie partie, Player p, org.bukkit.event.Event e) {
        try {
            partie.jeu().evenement(p, e);
        } catch (Throwable t) {
            m.plugin().getLogger().log(java.util.logging.Level.WARNING, "Jeu " + partie.type().id() + " : "
                    + e.getEventName(), t);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !Espaces.isMiniJeux(victim)) {
            return;
        }
        Player attacker = attaquant(event.getDamager());
        Partie p = m.partieDuMonde(victim.getWorld());
        if (attacker != null && (p == null || !p.type().regles().pvp())) {
            event.setCancelled(true);
            return;
        }
        // un coup entre joueurs : le jeu décide (pas de coups entre coéquipiers, qui a frappé en dernier…)
        Partie dela = attacker == null ? null : enJeu(attacker);
        if (dela != null && dela == p && dela.participant(victim.getUniqueId()) != null) {
            auJeu(dela, attacker, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            entiteTouchee(event);
            return;
        }
        if (!Espaces.isMiniJeux(victim)) {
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
            if (lethal && p.jeu().totemPossible(victim, cause)) {
                // un totem d'immortalité en main (Manhunt) : Minecraft le déclenche, comme en survie (sceptique
                // 2.18.0 : le cadre éliminait avant que le totem puisse agir)
                return;
            }
            event.setCancelled(true);
            Player killer = event instanceof EntityDamageByEntityEvent ee ? attaquant(ee.getDamager()) : null;
            String why = cause == EntityDamageEvent.DamageCause.VOID ? "est tombé dans le vide"
                    : killer != null ? "a été éliminé" : "est éliminé";
            p.mortelle(victim, why, killer);
        }
    }

    /**
     * Une entité qui n'est pas un joueur est touchée dans une arène : les personnages du jeu (marchands…) et les objets
     * au sol ne prennent jamais de dégâts ; le jeu est prévenu pendant la partie.
     */
    private void entiteTouchee(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if (!Espaces.isMiniJeux(e) || salon(e.getWorld())) {
            return;
        }
        if (!vivant(e.getWorld()) && (e instanceof org.bukkit.entity.LivingEntity || e instanceof org.bukkit.entity.Item)) {
            event.setCancelled(true);
        }
        Partie p = m.partieDuMonde(e.getWorld());
        if (p != null && p.etat() == Cycle.Etat.EN_COURS) {
            try {
                p.jeu().evenementArene(event);
            } catch (Throwable t) {
                m.plugin().getLogger().log(java.util.logging.Level.WARNING, "Jeu " + p.type().id() + " : entité touchée", t);
            }
        }
    }

    static @Nullable Player attaquant(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
            return p;
        }
        if (damager instanceof org.bukkit.entity.TNTPrimed tnt && tnt.getSource() instanceof Player p) {
            return p; // la TNT allumée par un joueur
        }
        return null;
    }

    // ════════════════════════════════════════════════════════════
    //  Explosions (TNT, boules de feu) : le jeu choisit les blocs cassés
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(org.bukkit.event.entity.EntityExplodeEvent event) {
        filtrerExplosion(event.getEntity().getWorld(), event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(org.bukkit.event.block.BlockExplodeEvent event) {
        filtrerExplosion(event.getBlock().getWorld(), event.blockList());
    }

    private void filtrerExplosion(World w, java.util.List<org.bukkit.block.Block> blocs) {
        if (!Espaces.isMiniJeux(w) || vivant(w)) {
            return; // un monde complet : les explosions cassent comme en survie
        }
        Partie p = salon(w) ? null : m.partieDuMonde(w);
        if (p == null || p.etat() != Cycle.Etat.EN_COURS || p.enEntracte() || blocs.isEmpty()) {
            blocs.clear();
            return;
        }
        java.util.List<org.bukkit.block.Block> ok;
        try {
            ok = p.jeu().explosion(java.util.List.copyOf(blocs));
        } catch (Throwable t) {
            m.plugin().getLogger().log(java.util.logging.Level.WARNING, "Jeu " + p.type().id() + " : explosion", t);
            ok = java.util.List.of();
        }
        java.util.Set<org.bukkit.block.Block> keep = new java.util.HashSet<>(ok);
        blocs.removeIf(b -> !keep.contains(b));
    }

    /**
     * Le menu des spectateurs (touches 1 à 9) téléporte vers n'importe quel joueur, même dans un autre monde : un
     * spectateur d'une arène irait ainsi dans une autre partie ou au salon en mode spectateur. Jamais hors de son arène.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpectate(org.bukkit.event.player.PlayerTeleportEvent event) {
        if (event.getCause() != org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.SPECTATE) {
            return;
        }
        World from = event.getFrom().getWorld();
        World to = event.getTo().getWorld();
        if (from != null && Espaces.isMiniJeux(from) && (to == null || !to.getUID().equals(from.getUID()))) {
            // dans un monde complet, on suit un joueur de la même partie au Nether ou dans l'End
            Partie p = m.partieDuMonde(from);
            if (p == null || to == null || !p.contientMonde(to)) {
                event.setCancelled(true);
            }
        }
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
        if (!vivant(p.getWorld())) {
            event.setDropItems(false);
        }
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
            return;
        }
        Partie dela = enJeu(p);
        if (dela != null) {
            auJeu(dela, p, event);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Gestes des joueurs en jeu, passés au jeu
    // ════════════════════════════════════════════════════════════

    /** Clic droit d'un joueur en jeu (hors objets du salon, gérés plus bas) : au jeu (boule de feu, TNT…). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractJeu(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (ObjetsSalon.role(event.getItem()) != null) {
            return;
        }
        Partie partie = enJeu(p);
        if (partie != null) {
            auJeu(partie, p, event);
        }
    }

    /** Clic sur une entité dans une arène : passé au jeu si le joueur est en jeu, refusé sinon (marchands…). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(org.bukkit.event.player.PlayerInteractEntityEvent event) {
        Player p = event.getPlayer();
        if (!Espaces.isMiniJeux(p) || salon(p.getWorld())) {
            return;
        }
        Partie partie = enJeu(p);
        if (partie == null) {
            if (!(event.getRightClicked() instanceof Player)) {
                event.setCancelled(true);
            }
            return;
        }
        auJeu(partie, p, event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(org.bukkit.event.entity.ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Player p) {
            Partie partie = enJeu(p);
            if (partie != null && partie.contientMonde(event.getEntity().getWorld())) {
                auJeu(partie, p, event);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(org.bukkit.event.player.PlayerItemConsumeEvent event) {
        Partie partie = enJeu(event.getPlayer());
        if (partie != null) {
            auJeu(partie, event.getPlayer(), event);
        }
    }

    /** Clic dans l'inventaire d'un joueur en jeu (pas dans un menu) : au jeu (l'armure ne s'enlève pas…). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClicJeu(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p) || event.getView().getTopInventory().getHolder(false) instanceof MenuDeJeu
                || event.getView().getTopInventory().getHolder(false) instanceof MenuJeux) {
            return;
        }
        Partie partie = enJeu(p);
        if (partie != null) {
            auJeu(partie, p, event);
        }
    }

    /** Les menus des jeux : rien n'en sort, un clic gauche ou droit est passé au jeu au tick suivant. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuDeJeuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof MenuDeJeu menu)) {
            return;
        }
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player p && event.getClickedInventory() == event.getView().getTopInventory()
                && (event.getClick().isLeftClick() || event.getClick().isRightClick())) {
            int slot = event.getRawSlot();
            boolean droit = event.getClick().isRightClick();
            boolean maj = event.getClick().isShiftClick();
            org.bukkit.Bukkit.getScheduler().runTask(m.plugin(), () -> {
                try {
                    menu.clic(p, slot, droit, maj);
                } catch (Throwable t) {
                    m.plugin().getLogger().log(java.util.logging.Level.WARNING, "Menu d'un jeu", t);
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuDeJeuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof MenuDeJeu) {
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
        if (vivant(w)) {
            return; // un monde complet : les créatures apparaissent comme en survie (et le dragon dans l'End)
        }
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
