package fr.leqg.core.espace;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.espace.CoffreCodec.EtatCoffre;
import fr.leqg.core.event.EspaceChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Les passages entre la survie et les mini-jeux, dans un ordre strict (thread principal).
 *
 * <p><b>Départ</b> (même tick) : contrôles → objets libérés (inventaire ouvert fermé, objet du curseur rangé,
 * hameçon retiré, perroquets lâchés) → photo → écriture durable du coffre (et de sa seconde copie, relues) →
 * marqueur dans les données du joueur → vidage → téléportation au salon. Le joueur n'est pas enregistré au départ,
 * exprès : jusqu'à sa prochaine sauvegarde normale, son .dat garde l'état d'avant le départ, cohérent avec la
 * dernière sauvegarde du monde.</p>
 *
 * <p><b>Retour</b> : sortie de partie (abandon) → objets libérés, monture quittée, perles de l'Ender retirées →
 * coffre du marqueur relu → chunk d'arrivée chargé → (même tick) vidage de l'état des mini-jeux → téléportation au
 * point de départ (ou au plus près, s'il est devenu dangereux) → remise de tout l'état → marqueur retiré →
 * enregistrement du joueur → coffre archivé.</p>
 *
 * <p>Un passage à la fois par joueur ; pendant un passage, les gardes annulent dégâts, ramassages, clics… Le drapeau
 * « en passage » est toujours retiré (même après une erreur), quelques ticks plus tard.</p>
 */
public final class Passage {

    /** Ticks pendant lesquels un joueur reste « en passage » après la fin (critères de progrès d'inventaire…). */
    private static final long FIN_TRANSFERT_TICKS = 5;

    private final LeqgPlugin plugin;
    private final CoffreStore store;
    private final Supplier<@Nullable MiniJeuxPorte> porte;
    /** Joueurs dont la prochaine téléportation (la nôtre) peut changer d'espace. */
    private final Set<UUID> autorises = ConcurrentHashMap.newKeySet();
    /** Départs en préparation (le joueur ne doit pas bouger). */
    private final Map<UUID, Preparation> preparations = new ConcurrentHashMap<>();
    /** Derniers dégâts pris en survie (ms), pour la condition « pas en plein combat ». */
    private final Map<UUID, Long> derniersDegats = new ConcurrentHashMap<>();
    private long departs;
    private long retours;

    Passage(LeqgPlugin plugin, CoffreStore store, Supplier<@Nullable MiniJeuxPorte> porte) {
        this.plugin = plugin;
        this.store = store;
        this.porte = porte;
    }

    // ════════════════════════════════════════════════════════════
    //  Jetons de téléportation, état
    // ════════════════════════════════════════════════════════════

    /** true pendant NOTRE téléportation d'un espace à l'autre (lu par la garde des téléportations). */
    boolean autorise(UUID id) {
        return autorises.contains(id);
    }

    /** Téléporte en autorisant le changement d'espace (une seule fois). */
    boolean teleporter(Player p, Location to) {
        UUID id = p.getUniqueId();
        autorises.add(id);
        try {
            return p.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
        } finally {
            autorises.remove(id);
        }
    }

    boolean enPreparation(UUID id) {
        return preparations.containsKey(id);
    }

    void degats(UUID id) {
        derniersDegats.put(id, System.currentTimeMillis());
        Preparation prep = preparations.get(id);
        if (prep != null) {
            annulerPreparation(id, "<yellow>Départ annulé :</yellow> <gray>tu as pris des dégâts.</gray>");
        }
    }

    void oublier(UUID id) {
        derniersDegats.remove(id);
        Preparation prep = preparations.remove(id);
        if (prep != null) {
            prep.task.cancel();
        }
    }

    long departs() {
        return departs;
    }

    long retours() {
        return retours;
    }

    int preparationsEnCours() {
        return preparations.size();
    }

    private static PassageHooks.Etape last;

    /** Le crochet du banc de test (aucun en production). */
    private void etape(Player p, PassageHooks.Etape e) {
        last = e;
        PassageHooks hooks;
        try {
            hooks = Bukkit.getServicesManager().load(PassageHooks.class);
        } catch (RuntimeException | LinkageError ex) {
            return;
        }
        if (hooks != null) {
            hooks.etape(p, e);
        }
    }

    private void finTransfertBientot(UUID id) {
        if (!plugin.isEnabled()) {
            Espaces.finTransfert(id);
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> Espaces.finTransfert(id), FIN_TRANSFERT_TICKS);
    }

    static String nouvelleSession() {
        return CoffreStore.nouvelleSession();
    }

    // ════════════════════════════════════════════════════════════
    //  Départ
    // ════════════════════════════════════════════════════════════

    /** Pourquoi ce joueur ne peut pas partir maintenant (MiniMessage), null s'il le peut. */
    @Nullable String refusDepart(Player p) {
        MiniJeuxPorte door = porte.get();
        String closed = door == null
                ? (plugin.state().isLoadFailed()
                ? "<red>Les mini-jeux sont fermés pour maintenance</red> <gray>(le serveur est en mode sécurité).</gray>"
                : "<red>Les mini-jeux sont fermés pour le moment</red> <gray>(le module n'a pas démarré).</gray>")
                : door.fermeture(p);
        Location lobby = door == null ? null : door.arrivee();
        UUID id = p.getUniqueId();
        long since = derniersDegats.containsKey(id) ? System.currentTimeMillis() - derniersDegats.get(id) : Long.MAX_VALUE;
        int combat = door == null ? ConditionsDepart.COMBAT_SECONDES_DEFAUT : door.combatSecondes();
        GameMode gm = p.getGameMode();
        TridentsLances tridents = tridentsLances(p);
        return ConditionsDepart.refus(new ConditionsDepart.Etat(
                closed == null, closed, Espaces.of(p) == Espace.SURVIE, Marqueurs.session(p) != null,
                store.enAttente(id) != null || store.illisibles().containsKey(id), store.probleme(),
                lobby != null && lobby.getWorld() != null, p.isDead(), p.isSleeping(), auSol(p),
                gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR, p.isGliding(), p.isRiptiding(),
                p.isInsideVehicle(), !p.getPassengers().isEmpty(), tientEnLaisse(p), !p.getEnderPearls().isEmpty(),
                p.getFireTicks() > 0, since, combat * 1000L, dansUnPortail(p), Espaces.isInTransfer(id),
                Marqueurs.quarantaine(p), tridents.revient(), tridents.enVol()));
    }

    /** Les tridents lancés par un joueur qui ne sont pas encore revenus (Loyauté) ou retombés (sans Loyauté). */
    record TridentsLances(boolean revient, boolean enVol) {
    }

    /**
     * Les tridents que ce joueur a lancés, dans son monde : un trident lancé n'est plus dans l'inventaire, donc pas
     * dans le coffre. Avec Loyauté, il revient vers son lanceur, même parti dans un autre monde : il filerait à
     * travers la survie vers les coordonnées du salon et s'y perdrait. Sans Loyauté, il est refusé tant qu'il vole
     * (planté dans le sol, c'est un objet posé, comme un autre). Seuls ceux qui bougent encore (chunk actif) comptent :
     * un trident figé dans un chunk endormi ne reviendrait pas en attendant, le départ ne serait jamais possible.
     */
    static TridentsLances tridentsLances(Player p) {
        UUID id = p.getUniqueId();
        boolean revient = false;
        boolean enVol = false;
        for (Trident t : p.getWorld().getEntitiesByClass(Trident.class)) {
            if (!t.isValid() || !t.isTicking() || !id.equals(t.getOwnerUniqueId())) {
                continue;
            }
            if (t.getLoyaltyLevel() > 0) {
                revient = true;
            } else if (!t.isInBlock()) {
                enVol = true;
            }
        }
        return new TridentsLances(revient, enVol);
    }

    /** Les pieds sur un sol, vu par le serveur (pas l'avis du client) : à 5 centièmes de bloc près. */
    static boolean auSol(Player p) {
        Location l = p.getLocation();
        BoundingBox below = new BoundingBox(l.getX() - 0.3, l.getY() - 0.05, l.getZ() - 0.3, l.getX() + 0.3, l.getY(),
                l.getZ() + 0.3);
        return !p.getLocation().getBlock().isLiquid() && p.getWorld().hasCollisionsIn(below);
    }

    private static boolean tientEnLaisse(Player p) {
        for (Entity e : p.getNearbyEntities(12, 12, 12)) {
            if (e instanceof LivingEntity le && le.isLeashed()) {
                try {
                    if (p.equals(le.getLeashHolder())) {
                        return true;
                    }
                } catch (IllegalStateException ignored) {
                    // plus en laisse entre-temps
                }
            }
        }
        return false;
    }

    private static boolean dansUnPortail(Player p) {
        Block feet = p.getLocation().getBlock();
        Material m = feet.getType();
        Material head = feet.getRelative(0, 1, 0).getType();
        return m == Material.NETHER_PORTAL || m == Material.END_PORTAL || m == Material.END_GATEWAY
                || head == Material.NETHER_PORTAL;
    }

    /**
     * Demande de départ d'un joueur : refus expliqué, ou préparation de quelques secondes (sans bouger), puis départ.
     *
     * @param preparation false pour partir tout de suite (commande d'admin)
     */
    public void demanderDepart(Player p, String raison, boolean preparation) {
        String refus = refusDepart(p);
        if (refus != null) {
            plugin.msg().send(p, refus);
            return;
        }
        UUID id = p.getUniqueId();
        if (preparations.containsKey(id)) {
            plugin.msg().send(p, "<gray>Ton départ est déjà en préparation : ne bouge pas.</gray>");
            return;
        }
        MiniJeuxPorte door = porte.get();
        int seconds = door == null ? 0 : Math.max(0, door.preparationSecondes());
        if (!preparation || seconds == 0 || p.getGameMode() == GameMode.SPECTATOR) {
            partir(p, raison);
            return;
        }
        Preparation prep = new Preparation(p.getLocation().clone(), System.currentTimeMillis() + seconds * 1000L, raison);
        prep.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tickPreparation(id), 0L, 2L);
        preparations.put(id, prep);
        plugin.msg().send(p, "<aqua>Départ pour les mini-jeux dans <white><s> s</white>…</aqua> <gray>Ne bouge pas :"
                + " tes affaires de survie vont être mises de côté, elles t'attendront ici.</gray>", Msg.p("s", seconds));
    }

    private void tickPreparation(UUID id) {
        Preparation prep = preparations.get(id);
        if (prep == null) {
            return;
        }
        Player p = Bukkit.getPlayer(id);
        if (p == null) {
            oublier(id);
            return;
        }
        Location now = p.getLocation();
        if (now.getWorld() != prep.from.getWorld() || now.distanceSquared(prep.from) > 0.25) {
            annulerPreparation(id, "<yellow>Départ annulé :</yellow> <gray>tu as bougé. Retape <white>/minijeux</white>"
                    + " et reste immobile quelques secondes.</gray>");
            return;
        }
        long left = prep.at - System.currentTimeMillis();
        if (left <= 0) {
            preparations.remove(id);
            prep.task.cancel();
            if (!partir(p, prep.raison) && p.isOnline()) {
                // refusé à la fin (un trident ou une perle lancés pendant l'attente…) : plus de « ne bouge pas »
                p.sendActionBar(net.kyori.adventure.text.Component.empty());
            }
            return;
        }
        long s = (left + 999) / 1000;
        if (s != prep.shown) {
            prep.shown = s;
            plugin.msg().actionBar(p, 1500, "<aqua>Départ pour les mini-jeux dans <white><s> s</white>… <gray>ne bouge pas",
                    Msg.p("s", s));
        }
    }

    void annulerPreparation(UUID id, String message) {
        Preparation prep = preparations.remove(id);
        if (prep == null) {
            return;
        }
        prep.task.cancel();
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            plugin.msg().send(p, message);
            p.sendActionBar(net.kyori.adventure.text.Component.empty());
        }
    }

    /** Un départ en préparation. */
    private static final class Preparation {
        final Location from;
        final long at;
        final String raison;
        BukkitTask task;
        long shown = -1;

        Preparation(Location from, long at, String raison) {
            this.from = from;
            this.at = at;
            this.raison = raison;
        }
    }

    /**
     * Le départ lui-même, en un seul tick. Rien n'a changé pour le joueur tant que le coffre n'est pas écrit et
     * relu ; après, une erreur le remet aussitôt sur place.
     *
     * @return true si le joueur est arrivé au salon
     */
    public boolean partir(Player p, String raison) {
        String refus = refusDepart(p);
        if (refus != null) {
            plugin.msg().send(p, refus);
            return false;
        }
        MiniJeuxPorte door = porte.get();
        Location lobby = door == null ? null : door.arrivee();
        if (door == null || lobby == null) {
            plugin.msg().send(p, "<red>Le salon des mini-jeux n'est pas prêt.</red>");
            return false;
        }
        UUID id = p.getUniqueId();
        Espaces.marquerTransfert(id);
        CoffreSurvie coffre = null;
        boolean marked = false;
        try {
            // 3. ce que le joueur tient ou a ouvert revient dans son inventaire (ou on n'y va pas)
            String libere = liberer(p);
            if (libere != null) {
                plugin.msg().send(p, libere);
                return false;
            }
            // 4. photo, écriture durable, relecture
            String session = nouvelleSession();
            coffre = Capture.prendre(p, session, raison, plugin.getPluginMeta().getVersion(), System.currentTimeMillis());
            try {
                store.ecrire(coffre);
            } catch (CoffreStore.EchecCoffre e) {
                plugin.getLogger().log(Level.SEVERE, "Départ de " + p.getName() + " annulé : " + e.getMessage(), e);
                plugin.msg().send(p, "<red>Départ annulé :</red> <gray>tes affaires n'ont pas pu être mises de côté en"
                        + " sécurité (rien n'a bougé). Préviens un admin.</gray>");
                store.journal("ECHEC-DEPART " + p.getName() + " (" + id + ") : " + e.getMessage());
                return false;
            }
            etape(p, PassageHooks.Etape.DEPART_COFFRE_ECRIT);
            // 5. le marqueur, dans les données du joueur
            Marqueurs.poserSession(p, session);
            EntreeNether.garder(p, plugin.getLogger()); // (la téléportation vers le salon l'efface)
            marked = true;
            etape(p, PassageHooks.Etape.DEPART_MARQUEUR);
            // 6. vidage
            Capture.vider(p);
            etape(p, PassageHooks.Etape.DEPART_VIDE);
            // 7. au salon
            if (!teleporter(p, lobby)) {
                plugin.getLogger().warning("Départ de " + p.getName() + " : téléportation au salon refusée, état remis sur"
                        + " place.");
                remettreSurPlace(p, coffre);
                plugin.msg().send(p, "<red>Départ annulé :</red> <gray>la téléportation a été refusée. Tes affaires sont"
                        + " revenues.</gray>");
                return false;
            }
            etape(p, PassageHooks.Etape.DEPART_TELEPORTE);
            departs++;
            store.journal("DEPART " + p.getName() + " (" + id + ") session=" + session + " raison=" + raison + " — "
                    + CoffreCodec.resume(coffre));
            plugin.getLogger().info(p.getName() + " part aux mini-jeux (coffre " + session + " : "
                    + CoffreCodec.resume(coffre) + ").");
            try {
                door.arrive(p);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Accueil au salon de " + p.getName(), t);
            }
            Bukkit.getPluginManager().callEvent(new EspaceChangeEvent(p, Espace.SURVIE, Espace.MINIJEUX,
                    EspaceChangeEvent.Cause.DEPART));
            plugin.msg().send(p, "<green>Bienvenue aux mini-jeux !</green> <gray>Tes affaires de survie sont au chaud :"
                    + " tu les retrouveras en tapant <white>/survie</white> (ou avec le lit de ta barre).</gray>");
            return true;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Erreur pendant le départ de " + p.getName(), t);
            if (marked && coffre != null && Espaces.of(p) == Espace.SURVIE) {
                try {
                    remettreSurPlace(p, coffre);
                    plugin.msg().send(p, "<red>Départ annulé (erreur)</red> <gray>: tes affaires sont revenues.</gray>");
                } catch (Throwable t2) {
                    // le contrôle de chaque seconde le rendra (marqueur posé, coffre en cours)
                    plugin.getLogger().log(Level.SEVERE, "Remise sur place impossible pour " + p.getName()
                            + " : le contrôle des coffres réessaiera", t2);
                }
            } else {
                plugin.msg().send(p, "<red>Départ annulé (erreur).</red> <gray>Préviens un admin.</gray>");
            }
            return false;
        } finally {
            finTransfertBientot(id);
        }
    }

    /**
     * Ferme l'inventaire ouvert (l'objet du curseur et la grille d'artisanat reviennent dans l'inventaire), lâche ce
     * qui est en cours d'utilisation, retire l'hameçon et lâche les perroquets. null si tout est rangé, sinon le
     * message de refus (rien n'a été perdu ni jeté).
     */
    private static @Nullable String liberer(Player p) {
        int pending = 0;
        ItemStack cursor = p.getItemOnCursor();
        if (!cursor.isEmpty()) {
            pending++;
        }
        InventoryView view = p.getOpenInventory();
        if (RENDUS_A_LA_FERMETURE.contains(view.getTopInventory().getType())) {
            // grille d'artisanat, établi, enclume, meule… : leur contenu revient dans l'inventaire à la fermeture
            int first = view.getTopInventory().getType() == InventoryType.CRAFTING
                    || view.getTopInventory().getType() == InventoryType.WORKBENCH ? 1 : 0;
            for (int i = first; i < view.getTopInventory().getSize(); i++) {
                ItemStack it = view.getTopInventory().getItem(i);
                if (it != null && !it.isEmpty()) {
                    pending++;
                }
            }
        }
        if (pending > freeSlots(p)) {
            return "<yellow>Range d'abord ce que tu tiens à la souris</yellow> <gray>(ton inventaire est plein).</gray>";
        }
        p.closeInventory(InventoryCloseEvent.Reason.PLUGIN);
        if (!p.getItemOnCursor().isEmpty()) {
            return "<yellow>Range d'abord ce que tu tiens à la souris.</yellow>";
        }
        p.clearActiveItem();
        FishHook hook = p.getFishHook();
        if (hook != null) {
            hook.remove();
        }
        p.releaseLeftShoulderEntity();
        p.releaseRightShoulderEntity();
        return null;
    }

    /** Les inventaires dont le contenu revient au joueur quand il les ferme (sinon, il tomberait au sol en survie). */
    private static final Set<InventoryType> RENDUS_A_LA_FERMETURE = Set.of(InventoryType.CRAFTING,
            InventoryType.WORKBENCH, InventoryType.ANVIL, InventoryType.GRINDSTONE, InventoryType.SMITHING,
            InventoryType.STONECUTTER, InventoryType.LOOM, InventoryType.CARTOGRAPHY, InventoryType.ENCHANTING,
            InventoryType.MERCHANT);

    private static int freeSlots(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it == null || it.isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /** Départ raté après l'écriture du coffre : tout est remis, le marqueur retiré, le coffre rangé (abandonné). */
    private void remettreSurPlace(Player p, CoffreSurvie c) {
        Capture.remettre(p, c, plugin.getLogger());
        Marqueurs.annuler(p);
        try {
            store.ranger(p.getUniqueId(), c.session(), EtatCoffre.ABANDONNE);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Coffre abandonné de " + p.getName() + " non rangé (il deviendra"
                    + " orphelin, rien n'est perdu)", e);
        }
        store.journal("DEPART-ANNULE " + p.getName() + " (" + p.getUniqueId() + ") session=" + c.session());
        plusTard(() -> {
            if (p.isOnline()) {
                Capture.appliquerVie(p, c);
            }
        });
    }

    /** Au tick suivant ; tout de suite si le plugin s'arrête (plus de tâches possibles). */
    private void plusTard(Runnable r) {
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, r);
        } else {
            r.run();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Retour
    // ════════════════════════════════════════════════════════════

    /**
     * Ramène un joueur des mini-jeux en survie avec tout son état (commande, objet du salon, admin, arrêt…).
     *
     * @param sync true pendant l'arrêt du plugin (chunk chargé tout de suite, rien n'attend un tick suivant)
     * @return false si le retour n'a pas pu commencer (le joueur en est prévenu)
     */
    public boolean revenir(Player p, EspaceChangeEvent.Cause cause, boolean sync) {
        UUID id = p.getUniqueId();
        if (Espaces.isInTransfer(id)) {
            plugin.msg().send(p, "<yellow>Un passage est déjà en cours, patiente un instant.</yellow>");
            return false;
        }
        String session = Marqueurs.session(p);
        if (session == null) {
            if (Espaces.of(p) == Espace.MINIJEUX) {
                anomalie(p, "retour demandé sans marqueur");
                return true;
            }
            plugin.msg().send(p, "<gray>Tu es déjà en survie.</gray>");
            return false;
        }
        if (Marqueurs.quarantaine(p)) {
            plugin.msg().send(p, "<red>Ton coffre de survie attend un admin</red> <gray>: il a été prévenu.</gray>");
            return false;
        }
        Espaces.marquerTransfert(id);
        boolean handedOff = false;
        try {
            MiniJeuxPorte door = porte.get();
            if (door != null) {
                try {
                    door.quitte(p);
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "Sortie de partie de " + p.getName(), t);
                }
            }
            // 1. ce que le joueur tient, monte ou a lancé
            p.closeInventory(InventoryCloseEvent.Reason.PLUGIN);
            p.setItemOnCursor(null);
            p.clearActiveItem();
            p.leaveVehicle();
            p.eject();
            for (EnderPearl pearl : new ArrayList<>(p.getEnderPearls())) {
                pearl.remove();
            }
            FishHook hook = p.getFishHook();
            if (hook != null) {
                hook.remove();
            }
            // 2. le coffre du marqueur
            CoffreStore.Recherche r = store.chercher(id, session);
            if (!(r instanceof CoffreStore.Trouve found)) {
                quarantaine(p, session, r instanceof CoffreStore.Illisible i ? i.detail() : "coffre introuvable");
                return false;
            }
            for (String note : found.notes()) {
                plugin.getLogger().warning("Coffre de " + p.getName() + " : " + note);
                store.journal("REPARE " + p.getName() + " (" + id + ") session=" + session + " : " + note);
            }
            Location target = Capture.location(found.coffre().lieu());
            if (target == null) {
                World main = Bukkit.getWorlds().getFirst();
                plugin.getLogger().warning("Retour de " + p.getName() + " : le monde " + found.coffre().lieu().monde()
                        + " n'est pas chargé, retour au point d'apparition de " + main.getName() + ".");
                target = main.getSpawnLocation();
            }
            Location dest = target;
            if (sync) {
                dest.getChunk(); // charge le chunk tout de suite
                handedOff = true;
                finir(p, found, dest, cause);
            } else {
                handedOff = true;
                dest.getWorld().getChunkAtAsync(dest).whenComplete((chunk, err) -> {
                    Runnable go = () -> {
                        if (!p.isOnline()) {
                            // le marqueur reste : il sera rendu à sa prochaine connexion
                            finTransfertBientot(id);
                            return;
                        }
                        if (err != null) {
                            plugin.getLogger().log(Level.WARNING, "Chargement du point de retour de " + p.getName(), err);
                        }
                        finir(p, found, dest, cause);
                    };
                    if (Bukkit.isPrimaryThread()) {
                        go.run();
                    } else if (plugin.isEnabled()) {
                        Bukkit.getScheduler().runTask(plugin, go);
                    }
                });
            }
            return true;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Erreur au retour de " + p.getName() + " (le marqueur reste : nouvel essai"
                    + " à la prochaine connexion ou avec /survie)", t);
            plugin.msg().send(p, "<red>Retour en survie impossible pour le moment (erreur).</red> <gray>Réessaie avec"
                    + " <white>/survie</white> ; tes affaires sont toujours au chaud.</gray>");
            return false;
        } finally {
            if (!handedOff) {
                finTransfertBientot(id);
            }
        }
    }

    /** Fin du retour, en un seul tick : vidage, téléportation, remise, marqueur, enregistrement, archivage. */
    private void finir(Player p, CoffreStore.Trouve found, Location target, EspaceChangeEvent.Cause cause) {
        UUID id = p.getUniqueId();
        CoffreSurvie c = found.coffre();
        String session = c.session();
        Espace from = Espaces.of(p);
        try {
            // 2 bis. stats : ce qui a été fait aux mini-jeux, relevé avant que le coffre remette celles de la survie
            if (plugin.stats() != null) {
                plugin.stats().avantRemise(p);
            }
            // 3. plus rien des mini-jeux
            Capture.vider(p);
            etape(p, PassageHooks.Etape.RETOUR_VIDE);
            // 4. au point de départ, ou au plus près s'il est devenu dangereux
            Location safe = lieuSur(target, c);
            if (!teleporter(p, safe)) {
                plugin.getLogger().warning("Retour de " + p.getName() + " : téléportation refusée (marqueur gardé).");
                plugin.msg().send(p, "<red>Retour impossible pour le moment</red> <gray>(téléportation refusée) : réessaie"
                        + " avec <white>/survie</white>. Tes affaires sont toujours au chaud.</gray>");
                MiniJeuxPorte door = porte.get();
                if (door != null && Espaces.of(p) == Espace.MINIJEUX) {
                    door.arrive(p);
                }
                return;
            }
            etape(p, PassageHooks.Etape.RETOUR_TELEPORTE);
            // 5. tout l'état de survie
            Capture.remettre(p, c, plugin.getLogger());
            etape(p, PassageHooks.Etape.RETOUR_REMIS);
            // 6. marqueur retiré, joueur enregistré, coffre archivé
            Marqueurs.rendre(p, session);
            p.saveData();
            etape(p, PassageHooks.Etape.RETOUR_SAUVE);
            if (found.ou() == CoffreStore.Ou.EN_COURS || found.ou() == CoffreStore.Ou.SECOURS) {
                try {
                    store.ranger(id, session, EtatCoffre.RENDU);
                } catch (Exception e) {
                    // le prochain contrôle ou la prochaine connexion l'archiveront (session « rendue »)
                    plugin.getLogger().log(Level.WARNING, "Coffre de " + p.getName() + " rendu mais pas encore archivé", e);
                }
            }
            etape(p, PassageHooks.Etape.RETOUR_ARCHIVE);
            retours++;
            store.journal("RETOUR " + p.getName() + " (" + id + ") session=" + session + " cause=" + cause
                    + (found.ou() == CoffreStore.Ou.EN_COURS ? "" : " depuis=" + found.ou()));
            plugin.getLogger().info(p.getName() + " revient en survie (coffre " + session + " rendu"
                    + (cause == EspaceChangeEvent.Cause.CONNEXION ? " à la connexion" : "") + ").");
            // contrôle : une nouvelle photo doit redonner le coffre
            try {
                List<String> diffs = Capture.differences(c, Capture.prendre(p, session, "CONTROLE",
                        plugin.getPluginMeta().getVersion(), System.currentTimeMillis()));
                if (!diffs.isEmpty()) {
                    plugin.getLogger().warning("Retour de " + p.getName() + " : différences après la remise : "
                            + String.join(", ", diffs));
                    store.journal("DIFFERENCES " + p.getName() + " session=" + session + " : " + String.join(", ", diffs));
                }
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Contrôle après le retour de " + p.getName(), t);
            }
            plusTard(() -> {
                if (p.isOnline() && Marqueurs.session(p) == null) {
                    Capture.appliquerVie(p, c); // l'armure compte maintenant : la vie peut être remise en entier
                }
            });
            Bukkit.getPluginManager().callEvent(new EspaceChangeEvent(p, from, Espace.SURVIE, cause));
            if (cause == EspaceChangeEvent.Cause.CONNEXION) {
                plugin.msg().send(p, "<green>Te revoilà en survie</green> <gray>avec toutes tes affaires (tu étais aux"
                        + " mini-jeux à ta dernière visite).</gray>");
            } else {
                plugin.msg().send(p, "<green>Te revoilà en survie</green> <gray>avec toutes tes affaires. À bientôt aux"
                        + " mini-jeux (<white>/minijeux</white>) !</gray>");
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Erreur à la fin du retour de " + p.getName()
                    + " (marqueur gardé : le contrôle des coffres réessaiera)", t);
            plugin.msg().send(p, "<red>Retour interrompu par une erreur.</red> <gray>Tes affaires sont toujours au chaud :"
                    + " réessaie avec <white>/survie</white>.</gray>");
        } finally {
            finTransfertBientot(id);
        }
    }

    /** Le point de retour : l'endroit exact, sauf s'il est devenu bouché ou dangereux ({@link RetourSur}). */
    private Location lieuSur(Location target, CoffreSurvie c) {
        World w = target.getWorld();
        boolean flying = c.corps().volAutorise() && c.corps().enVol();
        boolean free = "CREATIVE".equals(c.corps().modeDeJeu()) || "SPECTATOR".equals(c.corps().modeDeJeu());
        if ("SPECTATOR".equals(c.corps().modeDeJeu())) {
            return target; // un spectateur passe à travers tout
        }
        Location spawn = w.getSpawnLocation();
        RetourSur.Choix choix = RetourSur.choisir(new MondeBukkit(w), target.getX(), target.getY(), target.getZ(),
                !flying && !free, spawn.getX(), spawn.getY(), spawn.getZ());
        if (choix.raison() != RetourSur.Raison.EXACT) {
            plugin.getLogger().info("Retour de " + c.meta().nom() + " : point de départ devenu dangereux ou bouché ("
                    + choix.raison() + "), retour au plus près.");
        }
        return new Location(w, choix.x(), choix.y(), choix.z(), target.getYaw(), target.getPitch());
    }

    /** Le vrai monde vu par {@link RetourSur}. */
    private record MondeBukkit(World w) implements RetourSur.Monde {

        @Override
        public int minY() {
            return w.getMinHeight();
        }

        @Override
        public int maxY() {
            return w.getMaxHeight();
        }

        @Override
        public RetourSur.Bloc bloc(int x, int y, int z) {
            if (y < w.getMinHeight() || y >= w.getMaxHeight()) {
                return RetourSur.Bloc.LIBRE;
            }
            Block b = w.getBlockAt(x, y, z);
            Material m = b.getType();
            if (dangereux(m)) {
                return RetourSur.Bloc.DANGER;
            }
            if (m == Material.WATER || m == Material.BUBBLE_COLUMN) {
                return RetourSur.Bloc.EAU;
            }
            return b.isPassable() ? RetourSur.Bloc.LIBRE : RetourSur.Bloc.SOLIDE;
        }

        @Override
        public int plusHaut(int x, int z) {
            return w.getHighestBlockYAt(x, z);
        }

        @Override
        public boolean exactSur(double x, double y, double z, boolean besoinDuSol) {
            if (y < w.getMinHeight() || y + 1.8 >= w.getMaxHeight()) {
                return false;
            }
            BoundingBox box = new BoundingBox(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
            if (w.hasCollisionsIn(box.clone().shift(0, 0.001, 0).expand(-0.001))) {
                return false; // bouché (quelqu'un a construit là)
            }
            for (int bx = (int) Math.floor(box.getMinX()); bx <= (int) Math.floor(box.getMaxX()); bx++) {
                for (int by = (int) Math.floor(box.getMinY() - 0.01); by <= (int) Math.floor(box.getMaxY()); by++) {
                    for (int bz = (int) Math.floor(box.getMinZ()); bz <= (int) Math.floor(box.getMaxZ()); bz++) {
                        if (by >= w.getMinHeight() && by < w.getMaxHeight() && dangereux(w.getBlockAt(bx, by, bz).getType())) {
                            return false;
                        }
                    }
                }
            }
            if (!besoinDuSol) {
                return true;
            }
            Block feet = w.getBlockAt((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
            if (feet.getType() == Material.WATER || feet.isLiquid()) {
                return true;
            }
            // un sol sous les pieds (à 0,1 bloc près : dalle, neige, chemin, terre labourée…)
            BoundingBox below = new BoundingBox(x - 0.3, y - 0.1, z - 0.3, x + 0.3, y, z + 0.3);
            return w.hasCollisionsIn(below);
        }

        static boolean dangereux(Material m) {
            return m == Material.LAVA || m == Material.FIRE || m == Material.SOUL_FIRE || m == Material.POWDER_SNOW
                    || m == Material.CACTUS || m == Material.MAGMA_BLOCK || m == Material.SWEET_BERRY_BUSH
                    || m == Material.WITHER_ROSE || m == Material.CAMPFIRE || m == Material.SOUL_CAMPFIRE
                    || m == Material.NETHER_PORTAL || m == Material.END_PORTAL || m == Material.END_GATEWAY
                    || Tag.FIRE.isTagged(m);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Cas particuliers
    // ════════════════════════════════════════════════════════════

    /**
     * Coffre introuvable ou illisible : le joueur est mis à l'abri en spectateur dans la survie (au point d'apparition
     * du monde), son inventaire n'est pas touché, les fichiers sont gardés, les admins prévenus.
     */
    void quarantaine(Player p, String session, String detail) {
        UUID id = p.getUniqueId();
        Espaces.marquerTransfert(id);
        try {
            boolean first = !Marqueurs.quarantaine(p);
            Marqueurs.poserQuarantaine(p);
            MiniJeuxPorte door = porte.get();
            if (door != null && Espaces.of(p) == Espace.MINIJEUX) {
                try {
                    door.quitte(p);
                } catch (Throwable ignored) {
                    // rien de grave
                }
            }
            if (Espaces.of(p) == Espace.MINIJEUX) {
                teleporter(p, Bukkit.getWorlds().getFirst().getSpawnLocation());
            }
            p.setGameMode(GameMode.SPECTATOR);
            plugin.msg().send(p, "<red>Ton coffre de survie n'a pas pu être relu.</red> <gray>Rien n'est perdu : les"
                    + " fichiers sont gardés et un admin est prévenu. En attendant, tu es spectateur.</gray>");
            if (first) {
                plugin.getLogger().severe("QUARANTAINE : le coffre " + session + " de " + p.getName() + " (" + id + ") est "
                        + detail + ". Fichiers gardés dans " + store.base() + ". À régler avec : leqg coffre " + p.getName());
                store.journal("QUARANTAINE " + p.getName() + " (" + id + ") session=" + session + " : " + detail);
                alerterAdmins("<red>⚠ Coffre de survie illisible pour <white><n></white></red> <gray>(il attend en"
                        + " spectateur). Voir <white>/leqg coffre <n></white>.</gray>", p.getName());
            }
            Bukkit.getPluginManager().callEvent(new EspaceChangeEvent(p, Espace.MINIJEUX, Espace.SURVIE,
                    EspaceChangeEvent.Cause.RETOUR));
        } finally {
            finTransfertBientot(id);
        }
    }

    /** Joueur aux mini-jeux sans marqueur : renvoyé au point d'apparition de la survie, inventaire gardé. */
    void anomalie(Player p, String why) {
        UUID id = p.getUniqueId();
        Espaces.marquerTransfert(id);
        try {
            MiniJeuxPorte door = porte.get();
            if (door != null) {
                try {
                    door.quitte(p);
                } catch (Throwable ignored) {
                    // rien de grave
                }
            }
            teleporter(p, Bukkit.getWorlds().getFirst().getSpawnLocation());
            if (p.getGameMode() == GameMode.ADVENTURE || p.getGameMode() == GameMode.SPECTATOR) {
                p.setGameMode(Bukkit.getDefaultGameMode());
            }
            plugin.getLogger().warning("Anomalie : " + p.getName() + " était aux mini-jeux sans coffre (" + why
                    + ") : renvoyé au point d'apparition de la survie, inventaire gardé.");
            store.journal("ANOMALIE " + p.getName() + " (" + id + ") : " + why);
            plugin.msg().send(p, "<yellow>Tu étais aux mini-jeux sans coffre de survie</yellow> <gray>: te voilà au point"
                    + " d'apparition. Un admin est prévenu.</gray>");
            alerterAdmins("<yellow>⚠ <white><n></white> était aux mini-jeux sans coffre : renvoyé au point d'apparition"
                    + " (voir la console).</yellow>", p.getName());
            Bukkit.getPluginManager().callEvent(new EspaceChangeEvent(p, Espace.MINIJEUX, Espace.SURVIE,
                    EspaceChangeEvent.Cause.RETOUR));
        } finally {
            finTransfertBientot(id);
        }
    }

    void alerterAdmins(String text, String name) {
        for (Player a : Bukkit.getOnlinePlayers()) {
            if (a.hasPermission("leqg.admin")) {
                plugin.msg().send(a, text, Msg.p("n", name));
            }
        }
    }

    /**
     * Ramène tout le monde en survie (arrêt du serveur, rechargement, fin d'un compte à rebours), tout de suite.
     * Un joueur dont le retour échoue garde son marqueur : il sera rendu à sa prochaine connexion.
     */
    public int toutRamener(String pourquoi) {
        int n = 0;
        for (UUID id : Set.copyOf(preparations.keySet())) {
            oublier(id);
        }
        for (Player p : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            try {
                if (Marqueurs.session(p) == null || Marqueurs.quarantaine(p)) {
                    continue;
                }
                Espaces.finTransfert(p.getUniqueId()); // un passage en attente (chunk) est remplacé par celui-ci
                if (revenir(p, EspaceChangeEvent.Cause.RETOUR, true)) {
                    n++;
                }
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Retour de " + p.getName() + " (" + pourquoi
                        + ") impossible : il sera rendu à sa prochaine connexion", t);
            }
        }
        return n;
    }

    /**
     * Ramène en survie, tout de suite, ceux de ces joueurs qui sont aux mini-jeux (maintenance : seuls les partants
     * rentrent, les admins qui restent ne sont pas touchés). Même règle que {@link #toutRamener} : un retour qui échoue
     * garde son marqueur et sera rendu à la prochaine connexion.
     */
    public int ramener(java.util.Collection<? extends Player> joueurs, String pourquoi) {
        int n = 0;
        for (Player p : new ArrayList<>(joueurs)) {
            try {
                oublier(p.getUniqueId()); // un départ vers les mini-jeux en préparation est annulé
                if (!p.isOnline() || Marqueurs.session(p) == null || Marqueurs.quarantaine(p)) {
                    continue;
                }
                Espaces.finTransfert(p.getUniqueId());
                if (revenir(p, EspaceChangeEvent.Cause.RETOUR, true)) {
                    n++;
                }
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Retour de " + p.getName() + " (" + pourquoi
                        + ") impossible : il sera rendu à sa prochaine connexion", t);
            }
        }
        return n;
    }

    /** Dernière étape franchie (diagnostic). */
    static @Nullable PassageHooks.Etape derniereEtape() {
        return last;
    }
}
