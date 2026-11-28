package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.ConfigFiles;
import fr.leqg.core.Msg;
import fr.leqg.core.event.ChapterChangeEvent;
import fr.leqg.core.event.RequestCompleteEvent;
import fr.leqg.core.event.VictoryEvent;
import fr.leqg.monde.util.Narration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.generator.structure.Structure;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.StructureSearchResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

/**
 * Les Terres Brûlées (Nether) :
 * <ul>
 *   <li>avant le chapitre d'ouverture (4), aucun portail ne peut s'allumer ;</li>
 *   <li>à l'ouverture, une bordure carrée centrée en (0, 0) englobe au moins la forteresse la plus proche ;</li>
 *   <li>chaque offrande remplie à partir du chapitre 4 agrandit cette bordure (plafonnée) ;</li>
 *   <li>Brume dissipée (victoire, /leqg brume off) : plus de verrou ni de bordure ;</li>
 *   <li>partie remise à zéro (en attendant le redémarrage) : tout est figé, Nether scellé et bordure gardée.</li>
 * </ul>
 * L'ouverture est annoncée à la fin du récit du chapitre (titre, intro, offrande), pas avant.
 * Côté Overworld, un portail ne peut pas naître dans la Brume (le voyageur est alors dévié vers le Sanctuaire).
 */
final class NetherGate implements Listener {

    /** Pause (ticks) entre la fin du récit du chapitre (annonce de l'offrande) et l'annonce de l'ouverture. */
    static final long OPEN_ANNOUNCE_PAUSE = 20;

    private final BrumeModule module;
    private final LeqgPlugin plugin;

    /** true dès que la bordure a été posée une première fois. */
    private boolean opened;
    /** Taille mémorisée de la bordure (blocs de côté). */
    private double size;
    /** Forteresse trouvée à l'ouverture {x, z}, ou null. */
    private int[] fortress;
    /** true si la bordure actuelle du Nether a été posée par nous (pour savoir quoi retirer). */
    private boolean borderApplied;
    /** Aucune donnée du Nether au chargement : partie neuve (premier démarrage, ou nouvelle partie après « leqg reset »). */
    private boolean freshData = true;
    /** Taille de la bordure de Minecraft (« pas de bordure »). */
    static final double VANILLA_BORDER = 59_999_968;

    /** chapitres.yml (lu pour information : c'est le fichier du module progression), pour caler l'annonce. */
    private ConfigurationSection chapitres = new MemoryConfiguration();
    /** Annonce de l'ouverture qui attend la fin du récit du chapitre, ou null. */
    private BukkitTask pendingOpenAnnounce;
    /** Change à chaque changement de chapitre : une annonce prévue pour un état dépassé est abandonnée. */
    private int chapterStage;
    /** Tick du dernier rite accompli : le chapitre suivant s'ouvre dans ce tick et sa mise en scène attend 3 s. */
    private int lastRiteTick = Integer.MIN_VALUE;
    /** Remise à zéro en attente déjà signalée dans la console. */
    private boolean frozenLogged;

    NetherGate(BrumeModule module) {
        this.module = module;
        this.plugin = module.plugin();
    }

    // ════════════════════════════════════════════════════════════
    //  Données persistantes
    // ════════════════════════════════════════════════════════════

    void load(ConfigurationSection data) {
        ConfigurationSection n = data.getConfigurationSection("nether");
        if (n == null) {
            return;
        }
        freshData = false;
        opened = n.getBoolean("ouvert", false);
        size = Math.max(0, n.getDouble("taille", 0));
        borderApplied = n.getBoolean("bordure-posee", opened);
        if (n.contains("forteresse.x") && n.contains("forteresse.z")) {
            fortress = new int[]{n.getInt("forteresse.x"), n.getInt("forteresse.z")};
        }
    }

    /**
     * Partie neuve qui trouve déjà dans le Nether une bordure comme les nôtres : c'est celle de la partie précédente,
     * qu'une remise à zéro laisse dans le monde (voir docs/ADMIN.md, partie 6). La nouvelle partie la prend à son
     * compte, sans y toucher : retirée si la Brume se dissipe (« leqg brume off », victoire) avant le chapitre 4,
     * recalculée quand le chapitre 4 rouvre le Nether. Appelé au démarrage du module, après {@link #load}.
     */
    void adoptLeftoverBorder() {
        World n = nether();
        if (n == null || !freshData || borderApplied || plugin.state().isResetPending()) {
            return;
        }
        WorldBorder wb = n.getWorldBorder();
        if (!isLeftoverBorder(wb.getSize(), wb.getCenter().getX(), wb.getCenter().getZ())) {
            return;
        }
        borderApplied = true;
        plugin.state().markDirty();
        plugin.getLogger().info(String.format(Locale.ROOT, "[brume] Bordure du Nether d'une partie précédente (%.0f blocs) :"
                + " reprise par la nouvelle partie (recalculée au chapitre %d, retirée si la Brume se dissipe).",
                wb.getSize(), module.cfg().netherChapter));
    }

    /** Une bordure posée par LEQG : plus petite que celle de Minecraft, et centrée en (0, 0) comme les nôtres. */
    static boolean isLeftoverBorder(double size, double centerX, double centerZ) {
        return size < VANILLA_BORDER - 1 && centerX == 0 && centerZ == 0;
    }

    /** Relit chapitres.yml (nombre de lignes d'intro de chaque chapitre), au démarrage et à chaque /leqg reload. */
    void reloadNarration() {
        ConfigFiles cf = plugin.configFiles();
        chapitres = cf == null ? new MemoryConfiguration() : cf.peek("chapitres.yml");
    }

    void save(ConfigurationSection data) {
        ConfigurationSection n = data.createSection("nether");
        n.set("ouvert", opened);
        n.set("taille", size);
        n.set("bordure-posee", borderApplied);
        if (fortress != null) {
            n.set("forteresse.x", fortress[0]);
            n.set("forteresse.z", fortress[1]);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  État
    // ════════════════════════════════════════════════════════════

    /** true tant que le Nether est scellé (Brume active et chapitre trop bas, ou remise à zéro en attente). */
    boolean isLocked() {
        return locked(plugin.state().isResetPending(), plugin.brume().isEnabled(), plugin.state().getChapter(),
                module.cfg().netherChapter);
    }

    /**
     * Nether scellé ? Partie remise à zéro (jusqu'au redémarrage) : oui, comme dans la nouvelle partie qui commencera
     * au chapitre 1. Brume dissipée : non. Sinon : tant que le chapitre d'ouverture n'est pas atteint.
     */
    static boolean locked(boolean resetPending, boolean brumeEnabled, int chapter, int openingChapter) {
        return resetPending || (brumeEnabled && chapter < openingChapter);
    }

    double size() {
        return size;
    }

    @Nullable int[] fortress() {
        return fortress;
    }

    boolean isOpened() {
        return opened;
    }

    static @Nullable World nether() {
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.NETHER) {
                return w;
            }
        }
        return null;
    }

    /**
     * Met la bordure du Nether en accord avec l'état de la partie (au démarrage, au changement de chapitre,
     * quand la Brume se dissipe ou revient…). Partie remise à zéro : rien ne bouge jusqu'au redémarrage.
     *
     * @param announceAfterTicks si l'ouverture a lieu maintenant, l'annoncer dans ce nombre de ticks (0 = tout de
     *                           suite) ; -1 = sans annonce
     */
    void sync(long announceAfterTicks) {
        World n = nether();
        if (n == null) {
            return;
        }
        if (plugin.state().isResetPending()) {
            // la bordure reste telle quelle (le chapitre 4 de la nouvelle partie la recalculera) et isLocked() scelle
            if (!frozenLogged) {
                frozenLogged = true;
                plugin.getLogger().info("[brume] Brume suspendue (remise à zéro en attente) : "
                        + (borderApplied ? String.format(Locale.ROOT, "la bordure du Nether reste à %.0f blocs et ",
                        n.getWorldBorder().getSize()) : "") + "les portails du Nether sont scellés jusqu'au redémarrage.");
            }
            return;
        }
        if (!plugin.brume().isEnabled()) {
            if (borderApplied) {
                double before = n.getWorldBorder().getSize();
                n.getWorldBorder().reset();
                borderApplied = false;
                plugin.state().markDirty();
                plugin.getLogger().info("[brume] Brume dissipée : bordure du Nether retirée.");
                module.debug(() -> String.format(Locale.ROOT, "Bordure du Nether : %.0f → %.0f blocs (retirée, Brume dissipée)",
                        before, n.getWorldBorder().getSize()));
            }
            return;
        }
        if (plugin.state().getChapter() < module.cfg().netherChapter) {
            return; // portails scellés : la bordure n'a pas d'importance tant qu'on ne peut pas y aller
        }
        boolean first = !opened || size <= 0;
        if (first) {
            computeInitialSize(n);
            opened = true;
            plugin.state().markDirty();
        }
        apply(n, size, 0);
        if (first && announceAfterTicks >= 0 && module.cfg().netherAnnounce) {
            announceOpening(announceAfterTicks);
        }
    }

    /**
     * Délai (ticks après le changement de chapitre) de l'annonce d'ouverture : juste après le récit du chapitre
     * (titre, lignes d'intro de chapitres.yml, annonce de l'offrande), avant les réactions des Gardiens.
     *
     * @param afterRite le chapitre s'ouvre parce qu'un rite vient d'être accompli (mise en scène retardée de 3 s)
     */
    static long openAnnounceDelay(int introLines, boolean afterRite) {
        return Narration.chapterNarrationEnd(introLines, afterRite) + OPEN_ANNOUNCE_PAUSE;
    }

    /** Annonce l'ouverture maintenant, ou plus tard si la partie n'a pas changé d'ici là (sinon : abandonnée). */
    private void announceOpening(long ticks) {
        cancelPending();
        if (ticks <= 0) {
            broadcast("nether-ouvert");
            return;
        }
        int stage = chapterStage;
        int chapter = plugin.state().getChapter();
        module.debug(() -> String.format(Locale.ROOT, "Ouverture du Nether annoncée dans %.1f s, après le récit du chapitre %d",
                ticks / 20.0, chapter));
        pendingOpenAnnounce = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pendingOpenAnnounce = null;
            // remise à zéro, victoire, Brume dissipée, autre changement de chapitre : l'annonce n'a plus de sens
            if (stage != chapterStage || plugin.state().getChapter() != chapter || !plugin.brume().isEnabled() || isLocked()) {
                module.debug(() -> "Annonce de l'ouverture du Nether abandonnée : la partie a changé pendant le récit");
                return;
            }
            broadcast("nether-ouvert");
        }, ticks);
    }

    /** Oublie une annonce d'ouverture encore à venir (arrêt du module). */
    void cancelPending() {
        if (pendingOpenAnnounce != null) {
            pendingOpenAnnounce.cancel();
            pendingOpenAnnounce = null;
        }
    }

    /** Recherche la forteresse la plus proche de (0, 0) et calcule la taille de départ. */
    void computeInitialSize(World n) {
        BrumeConfig cfg = module.cfg();
        fortress = null;
        try {
            StructureSearchResult r = n.locateNearestStructure(new Location(n, 0, 64, 0), Structure.FORTRESS,
                    cfg.netherSearchRadius, false);
            if (r != null && r.getLocation() != null) {
                fortress = new int[]{r.getLocation().getBlockX(), r.getLocation().getBlockZ()};
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "[brume] Recherche de forteresse du Nether impossible", t);
        }
        size = NetherMath.initialSize(cfg.netherMin, fortress, cfg.netherMargin, cfg.netherMax);
        plugin.getLogger().info("[brume] Bordure du Nether : " + (int) size + " blocs de côté"
                + (fortress != null ? " (forteresse la plus proche en " + fortress[0] + ", " + fortress[1] + ")"
                : " (aucune forteresse trouvée dans un rayon de " + cfg.netherSearchRadius + " chunks)") + ".");
        plugin.state().markDirty();
    }

    private void apply(World n, double newSize, long ticks) {
        WorldBorder wb = n.getWorldBorder();
        double before = wb.getSize();
        if (Math.abs(before - newSize) > 0.5 || wb.getCenter().getX() != 0 || wb.getCenter().getZ() != 0) {
            module.debug(() -> String.format(Locale.ROOT, "Bordure du Nether : %.0f → %.0f blocs, centre 0, 0%s",
                    before, newSize, ticks > 0 ? " (en " + ticks / 20 + " s)" : ""));
        }
        wb.setCenter(0, 0);
        if (ticks > 0) {
            wb.changeSize(newSize, ticks);
        } else {
            wb.setSize(newSize);
        }
        if (!borderApplied) {
            borderApplied = true;
            plugin.state().markDirty();
        }
    }

    /** Agrandit la bordure (offrande remplie au chapitre 4+). @return true si elle a grandi */
    boolean grow(double step, boolean announce) {
        World n = nether();
        if (n == null || !opened || !plugin.brume().isEnabled()) {
            return false;
        }
        BrumeConfig cfg = module.cfg();
        double next = NetherMath.grow(size, step, cfg.netherMax);
        if (next <= size) {
            return false;
        }
        size = next;
        plugin.state().markDirty();
        apply(n, size, cfg.netherGrowSeconds * 20L);
        // pendant le récit d'ouverture, l'annonce d'ouverture (à venir) donnera déjà la nouvelle taille
        if (announce && cfg.netherAnnounce && pendingOpenAnnounce == null) {
            broadcast("nether-agrandi");
        }
        return true;
    }

    /** Admin : recalcule la taille de départ (forteresse) et l'applique. */
    void recompute() {
        World n = nether();
        if (n == null) {
            return;
        }
        computeInitialSize(n);
        opened = true;
        if (plugin.brume().isEnabled() && plugin.state().getChapter() >= module.cfg().netherChapter) {
            apply(n, size, 0);
        }
    }

    private void broadcast(String key) {
        String text = module.cfg().message(key);
        if (!text.isEmpty()) {
            plugin.msg().broadcast(text, module.common(Msg.p("taille", (int) size)));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Événements
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChapter(ChapterChangeEvent e) {
        chapterStage++; // une annonce prévue pour le chapitre précédent n'a plus lieu d'être
        int open = module.cfg().netherChapter;
        boolean opening = e.getOldChapter() < open && e.getNewChapter() >= open;
        long announce = -1;
        if (opening && !e.isSilent()) {
            // le verrou et la bordure changent tout de suite ; seule l'annonce attend la fin du récit
            boolean afterRite = lastRiteTick == Bukkit.getCurrentTick();
            announce = openAnnounceDelay(Narration.introLines(chapitres, e.getNewChapter()), afterRite);
        }
        sync(announce);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRequestComplete(RequestCompleteEvent e) {
        if (e.isRite()) {
            lastRiteTick = Bukkit.getCurrentTick();
        }
        if (e.getChapter() >= module.cfg().netherChapter) {
            if (!opened) {
                sync(-1);
            }
            grow(module.cfg().netherGrow, true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVictory(VictoryEvent e) {
        sync(-1); // la Brume est dissipée : on retire la bordure
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortalCreate(PortalCreateEvent e) {
        Entity ent = e.getEntity();
        Player p = ent instanceof Player pl ? pl : null;
        if (p != null && module.bypass(p)) {
            return;
        }
        if (e.getReason() == PortalCreateEvent.CreateReason.FIRE && isLocked()
                && e.getWorld().getEnvironment() != World.Environment.THE_END) {
            e.setCancelled(true);
            module.debug(() -> "Portail du Nether éteint en " + module.at(firstLocation(e))
                    + (p != null ? " (allumé par " + p.getName() + ")" : " (feu sans joueur)")
                    + " : Nether scellé jusqu'au chapitre " + module.cfg().netherChapter);
            smoke(e);
            if (p != null) {
                module.chatThrottled(p, "nether-ferme", 3000);
                module.play(p, "minecraft:block.fire.extinguish", 0.8f, 0.8f);
            } else {
                for (Player near : e.getWorld().getNearbyPlayers(firstLocation(e), 8)) {
                    module.chatThrottled(near, "nether-ferme", 3000);
                }
            }
            return;
        }
        if (e.getReason() == PortalCreateEvent.CreateReason.NETHER_PAIR) {
            if (e.getWorld().getEnvironment() == World.Environment.NETHER && isLocked()) {
                e.setCancelled(true); // personne n'est censé aller dans le Nether avant le chapitre 4
                module.debug(() -> "Création d'un portail dans le Nether refusée en " + module.at(firstLocation(e))
                        + " : Nether scellé");
                return;
            }
            Territory t = module.territory();
            if (t.isOverworld(e.getWorld()) && t.active()) {
                for (BlockState s : e.getBlocks()) {
                    if (t.lockedChunk(e.getWorld(), s.getX() >> 4, s.getZ() >> 4)) {
                        e.setCancelled(true);
                        List<Player> travellers = travellers(ent);
                        module.debug(() -> "Portail de sortie que Minecraft voulait créer en " + module.at(firstLocation(e))
                                + " refusé : il toucherait la Brume (bloc " + s.getX() + ", " + s.getY() + ", " + s.getZ()
                                + ")" + (travellers.isEmpty() ? "" : " ; " + travellers.stream().map(Player::getName).toList()
                                + (travellers.size() >= 2 ? " déviés" : " dévié") + " vers le Sanctuaire"));
                        // pas de portail dans la Brume : les voyageurs sont déviés vers le Sanctuaire
                        for (Player traveller : travellers) {
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                if (traveller.isOnline() && !module.territory().isOverworld(traveller.getWorld())) {
                                    if (traveller.isInsideVehicle()) {
                                        traveller.leaveVehicle();
                                    }
                                    traveller.teleportAsync(module.safeSpots().sanctuaryReturn());
                                    module.chatThrottled(traveller, "portail-devie", 3000);
                                }
                            });
                        }
                        return;
                    }
                }
            }
        }
    }

    /** Joueurs qui voyagent : l'entité elle-même, ou les joueurs à bord d'un véhicule qui passe le portail. */
    private List<Player> travellers(@Nullable Entity ent) {
        List<Player> out = new ArrayList<>();
        if (ent instanceof Player pl) {
            out.add(pl);
        } else if (ent != null) {
            for (Entity passenger : ent.getPassengers()) {
                if (passenger instanceof Player pl && !module.bypass(pl)) {
                    out.add(pl);
                }
            }
        }
        return out;
    }

    private static Location firstLocation(PortalCreateEvent e) {
        return e.getBlocks().isEmpty() ? e.getWorld().getSpawnLocation() : e.getBlocks().getFirst().getLocation();
    }

    private static void smoke(PortalCreateEvent e) {
        int n = 0;
        for (BlockState s : e.getBlocks()) {
            if (n++ % 2 == 0) {
                e.getWorld().spawnParticle(Particle.LARGE_SMOKE, s.getX() + 0.5, s.getY() + 0.5, s.getZ() + 0.5,
                        2, 0.2, 0.2, 0.2, 0.01);
            }
        }
    }

    String describe() {
        World n = nether();
        if (n == null) {
            return "pas de monde du Nether (allow-nether=false ?)";
        }
        String state = plugin.state().isResetPending() ? "scellé jusqu'au redémarrage (partie remise à zéro)"
                : isLocked() ? "scellé (chapitre < " + module.cfg().netherChapter + ")" : "ouvert";
        String border = !borderApplied ? "pas de bordure LEQG"
                : !opened ? String.format(Locale.ROOT, "bordure de la partie précédente reprise (%.0f blocs), recalculée"
                + " au chapitre %d", n.getWorldBorder().getSize(), module.cfg().netherChapter)
                : String.format(Locale.ROOT, "bordure %.0f blocs (actuelle %.0f)", size, n.getWorldBorder().getSize());
        String fort = fortress == null ? "forteresse inconnue" : "forteresse en " + fortress[0] + ", " + fortress[1];
        return state + " — " + border + " — " + fort;
    }
}
