package fr.leqg.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Maison;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Point;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.AreaEffectCloud;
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
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Les gardes de la partie (docs/dev/LOUP-GAROU.md, § 0 ter point 2, § 8 et § 9) : rien de la partie n'abîme la survie,
 * et rien de la survie ne casse la partie.
 *
 * <ul>
 *   <li>Dégâts annulés entre un participant et un autre joueur (mêlée, flèches, tridents, feux d'artifice, potions
 *   jetées et persistantes, TNT allumée, animaux apprivoisés, pêche) ; les objets du jeu ne blessent rien.</li>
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
        if (!(event.getEntity() instanceof Player cible)) {
            return;
        }
        if (protege(auteur(event.getDamager()), cible.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFeu(EntityCombustByEntityEvent event) {
        if (event.getEntity() instanceof Player cible && protege(auteur(event.getCombuster()), cible.getUniqueId())) {
            event.setCancelled(true);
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
     * La maison d'un autre participant (encore en jeu) où se trouve ce bloc, pour ce joueur en jeu ; null si rien
     * n'est protégé ici pour lui.
     */
    private @Nullable UUID chezUnAutre(Player p, Location l) {
        PartieLG partie = partieLancee();
        if (partie == null || !m.enJeu(p.getUniqueId()) || p.hasPermission("leqg.admin.lg.passe")) {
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
        Point centre = zoneCentre(event.getPlayer(), to.getWorld());
        if (centre == null) {
            return;
        }
        int rayon = partieLancee().options().zoneRayon();
        double dTo = Math.hypot(to.getX() - centre.x(), to.getZ() - centre.z());
        Player p = event.getPlayer();
        if (dTo <= rayon) {
            if (dTo > rayon - 24) {
                alerte(p, "<gold>⚠ Tu approches de la limite de la partie</gold> <gray>(" + Math.round(rayon - dTo)
                        + " blocs).");
            }
            return;
        }
        Location from = event.getFrom();
        double dFrom = Math.hypot(from.getX() - centre.x(), from.getZ() - centre.z());
        if (dTo > dFrom) {
            // on ne va pas plus loin : retenu sur place, doucement (jamais coincé : revenir vers la mairie reste permis)
            // seulement à plat : la hauteur suit son cours (un saut retombe ; sinon le serveur croirait qu'il vole)
            Location r = to.clone();
            r.setX(from.getX());
            r.setZ(from.getZ());
            event.setTo(r);
            derniereAlerte.remove(p.getUniqueId()); // la limite passe avant l'avertissement « tu approches »
            alerte(p, "<red>⛔ Limite de la partie</red> <gray>: on joue à " + rayon + " blocs au plus de la mairie.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleporte(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                && event.getCause() != PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT) {
            return;
        }
        Location to = event.getTo();
        Point centre = zoneCentre(event.getPlayer(), to.getWorld());
        if (centre != null && Math.hypot(to.getX() - centre.x(), to.getZ() - centre.z()) > partieLancee().options().zoneRayon()) {
            event.setCancelled(true);
            alerte(event.getPlayer(), "<red>⛔ Limite de la partie</red> <gray>: pas de téléportation au-delà.");
        }
    }

    /** Le centre de la zone si ce joueur (vivant de la partie) y est soumis dans ce monde, sinon null. */
    private @Nullable Point zoneCentre(Player p, @Nullable World w) {
        PartieLG partie = partieLancee();
        Point mairie = m.mairie();
        if (partie == null || mairie == null || w == null || !w.getName().equals(mairie.monde())) {
            return null;
        }
        Habitant h = partie.habitant(p.getUniqueId());
        if (h == null || !h.vivant() || h.parti()) {
            return null; // les morts du jeu sont libres
        }
        return mairie;
    }

    /** Chaque seconde : un vivant hors de la zone sur une monture ou un bateau en descend et est poussé vers la mairie. */
    void controleZone() {
        PartieLG partie = partieLancee();
        Point mairie = m.mairie();
        if (partie == null || mairie == null) {
            return;
        }
        for (Habitant h : partie.vivants()) {
            Player p = plugin.getServer().getPlayer(h.id());
            if (p == null || h.parti() || zoneCentre(p, p.getWorld()) == null) {
                continue;
            }
            Location l = p.getLocation();
            double d = Math.hypot(l.getX() - mairie.x(), l.getZ() - mairie.z());
            if (d > partie.options().zoneRayon() + 3 && p.isInsideVehicle()) {
                p.leaveVehicle();
                Vector v = new Vector(mairie.x() - l.getX(), 0, mairie.z() - l.getZ()).normalize().multiply(0.6).setY(0.3);
                p.setVelocity(v);
                alerte(p, "<red>⛔ Limite de la partie</red> <gray>: on joue à " + partie.options().zoneRayon()
                        + " blocs au plus de la mairie.");
            }
        }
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
     * du jeu est refusé ; et rien n'est gagné pendant qu'il se sert d'un objet du jeu (longue-vue, bouclier levé).
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onProgres(com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent event) {
        Player p = event.getPlayer();
        if (jeu(p.getActiveItem())) {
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
