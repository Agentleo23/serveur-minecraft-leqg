package fr.leqg.core.espace;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.CoffreCodec.EtatCoffre;
import fr.leqg.core.event.EspaceChangeEvent;
import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent;
import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Le service « espaces » du noyau : toujours actif, même en mode sécurité ou quand le module mini-jeux ne démarre
 * pas. Il garde les coffres ({@link CoffreStore}), fait les passages ({@link Passage}), pose les gardes
 * ({@link GardeEspaces}), rend les coffres à la connexion et contrôle chaque seconde que tout est cohérent
 * ({@link Decision}). Le module mini-jeux s'y branche par {@link MiniJeuxPorte}.
 */
public final class EspaceService implements Listener {

    private final LeqgPlugin plugin;
    private final CoffreStore store;
    private final Passage passage;
    private final GardeEspaces garde;
    private volatile @Nullable MiniJeuxPorte porte;
    /** Mondes de survie chargés (UUID → monde), lus par l'événement de connexion asynchrone. */
    private final Map<UUID, World> mondesSurvie = new ConcurrentHashMap<>();
    private BukkitTask controle;
    private final List<String> notesDemarrage = new ArrayList<>();
    private int archivesNettoyees;

    public EspaceService(LeqgPlugin plugin) {
        this.plugin = plugin;
        Path base = plugin.getDataFolder().toPath().resolve("minijeux").resolve("coffres");
        this.store = new CoffreStore(base, new CoffreStore.DisqueReel(), System::currentTimeMillis);
        this.passage = new Passage(plugin, store, () -> porte);
        this.garde = new GardeEspaces(plugin, this);
    }

    /** Démarrage (avant les modules, même en mode sécurité). Ne lève jamais d'exception. */
    public void enable() {
        try {
            store.charger();
            for (String note : store.notesChargement()) {
                plugin.getLogger().warning("Coffre de survie de " + note);
                store.journal("REPARE " + note);
                notesDemarrage.add("coffre de " + note);
            }
            for (Map.Entry<UUID, String> e : store.illisibles().entrySet()) {
                plugin.getLogger().severe("Coffre de survie en cours ILLISIBLE pour " + e.getKey() + " : " + e.getValue()
                        + " (fichiers gardés ; à sa connexion, le joueur sera mis à l'abri : leqg coffre <joueur>).");
            }
            for (World w : Bukkit.getWorlds()) {
                if (Espaces.of(w) == Espace.SURVIE) {
                    mondesSurvie.put(w.getUID(), w);
                }
            }
            trierAuDemarrage();
            archivesNettoyees = store.nettoyer(sessionsGardees());
            if (archivesNettoyees > 0) {
                plugin.getLogger().info("Coffres de survie : " + TextUtil.count(archivesNettoyees, "ancienne archive supprimée",
                        "anciennes archives supprimées") + " (plus de 30 jours).");
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Coffres de survie : démarrage incomplet", t);
            notesDemarrage.add("démarrage incomplet : " + t);
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getPluginManager().registerEvents(garde, plugin);
        garde.brancherGravesX();
        controle = Bukkit.getScheduler().runTaskTimer(plugin, this::controlerTous, 40L, 20L);
        int pending = store.enAttente().size();
        if (pending > 0) {
            plugin.getLogger().info("Coffres de survie : " + TextUtil.count(pending, "joueur était", "joueurs étaient")
                    + " aux mini-jeux : " + TextUtil.plural(pending, "il retrouvera", "ils retrouveront")
                    + " sa survie à la prochaine connexion.");
        }
    }

    /** Arrêt du plugin : tout le monde revient d'abord en survie (avant l'au revoir et l'arrêt des modules). */
    public void disable() {
        try {
            int n = passage.toutRamener("arrêt du plugin");
            if (n > 0) {
                plugin.getLogger().info("Arrêt : " + TextUtil.count(n, "joueur ramené", "joueurs ramenés")
                        + " des mini-jeux en survie avec " + TextUtil.plural(n, "ses", "leurs") + " affaires.");
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Retour des joueurs des mini-jeux à l'arrêt", t);
        }
        if (controle != null) {
            controle.cancel();
        }
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(garde);
        Espaces.oublierTout();
        MondesLies.oublierTout();
    }

    public CoffreStore store() {
        return store;
    }

    public Passage passage() {
        return passage;
    }

    /**
     * La survie d'un joueur gardée dans son coffre, en lecture seule (fiche et inventaire des admins, Discord L4).
     *
     * @param armure      dans l'ordre de Bukkit : pieds, jambes, torse, tête
     * @param secondaire  la main secondaire (vide possible)
     */
    public record SurvieGardee(CoffreSurvie coffre, ItemStack[] rangement, ItemStack[] armure,
                               ItemStack secondaire, ItemStack[] ender) {
    }

    /** Pourquoi la survie gardée n'a pas pu être lue. */
    public static final class CoffreIllisible extends Exception {
        public CoffreIllisible(String message) {
            super(message);
        }
    }

    /**
     * La survie gardée de ce joueur s'il est aux mini-jeux (en ligne : marqueur posé ; hors ligne : coffre en cours
     * dont la session est celle du marqueur de son fichier), sinon null (sa survie est sur lui). Thread principal.
     * Ne change rien : ni le joueur, ni le coffre (au plus la copie principale réécrite depuis la seconde, comme à
     * toute lecture).
     *
     * @throws CoffreIllisible le joueur est aux mini-jeux mais son coffre ne se lit pas (jamais l'inventaire du jeu)
     */
    public @Nullable SurvieGardee survieGardee(UUID id) throws CoffreIllisible {
        Player p = Bukkit.getPlayer(id);
        String session;
        if (p != null) {
            session = Marqueurs.session(p);
            if (session == null) {
                if (Espaces.isMiniJeux(p) || Marqueurs.quarantaine(p)) {
                    throw new CoffreIllisible("aux mini-jeux sans coffre de survie");
                }
                return null;
            }
        } else {
            CoffreStore.EnAttente attente = store.enAttente(id);
            if (attente == null) {
                return null;
            }
            try {
                session = Marqueurs.session(Bukkit.getOfflinePlayer(id).getPersistentDataContainer());
            } catch (RuntimeException e) {
                throw new CoffreIllisible("données du joueur illisibles");
            }
            if (!attente.session().equals(session)) {
                return null; // coffre déjà rendu (ou orphelin) : la survie est dans son fichier
            }
        }
        CoffreStore.Recherche r = store.lireEnCours(id);
        if (!(r instanceof CoffreStore.Trouve t) || !session.equals(t.coffre().session())) {
            throw new CoffreIllisible(r instanceof CoffreStore.Illisible i ? i.detail() : "coffre introuvable");
        }
        CoffreSurvie c = t.coffre();
        try {
            // les cases « extra » de l'inventaire (la main secondaire d'abord ; leur nombre dépend de la version)
            ItemStack[] sec = Capture.items(c.objets().mainSecondaire());
            return new SurvieGardee(c, Capture.items(c.objets().rangement(), Capture.RANGEMENT),
                    Capture.items(c.objets().armure(), Capture.ARMURE), sec.length > 0 ? sec[0] : ItemStack.empty(),
                    Capture.items(c.objets().coffreEnder(), Capture.ENDER));
        } catch (RuntimeException e) {
            throw new CoffreIllisible("objets du coffre illisibles (" + e.getMessage() + ")");
        }
    }

    GardeEspaces garde() {
        return garde;
    }

    /** Le module mini-jeux se branche (enable) ou se débranche (disable, null). */
    public void setPorte(@Nullable MiniJeuxPorte porte) {
        this.porte = porte;
    }

    public @Nullable MiniJeuxPorte porte() {
        return porte;
    }

    /** Le joueur est-il marqué (aux mini-jeux, son coffre tient sa survie) ? */
    public static boolean marque(Player p) {
        return Marqueurs.session(p) != null;
    }

    public static boolean enQuarantaine(Player p) {
        return Marqueurs.quarantaine(p);
    }

    // ════════════════════════════════════════════════════════════
    //  Démarrage : coffres restés en cours
    // ════════════════════════════════════════════════════════════

    /**
     * Les coffres en cours de joueurs hors ligne, d'après le marqueur de leur fichier .dat : marqueur présent →
     * rendu à la connexion ; session déjà rendue → archivé ; sinon → orphelin (le départ n'avait pas atteint la
     * sauvegarde du joueur).
     */
    private void trierAuDemarrage() {
        for (Map.Entry<UUID, CoffreStore.EnAttente> e : Map.copyOf(store.enAttente()).entrySet()) {
            UUID id = e.getKey();
            if (Bukkit.getPlayer(id) != null) {
                continue;
            }
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            PersistentDataContainerView pdc;
            try {
                pdc = op.getPersistentDataContainer();
            } catch (RuntimeException ex) {
                notesDemarrage.add("données de " + e.getValue().nom() + " illisibles : coffre gardé en cours");
                continue;
            }
            String m = Marqueurs.session(pdc);
            String r = Marqueurs.rendu(pdc);
            if (e.getValue().session().equals(m)) {
                continue; // rendu à sa connexion
            }
            Decision.Sortie s = Decision.decide(new Decision.Entree(m, r, Marqueurs.quarantaine(pdc),
                    e.getValue().session(), Decision.Lecture.ABSENT, Espace.SURVIE, Decision.Moment.CONTROLE, false));
            if (s.action() == Decision.Action.ARCHIVER || s.action() == Decision.Action.ORPHELIN) {
                appliquerRangement(e.getValue().nom(), id, e.getValue().session(), s.action());
            }
        }
    }

    private void appliquerRangement(String name, UUID id, String session, Decision.Action action) {
        EtatCoffre etat = action == Decision.Action.ARCHIVER ? EtatCoffre.RENDU : EtatCoffre.ORPHELIN;
        try {
            if (store.ranger(id, session, etat)) {
                if (etat == EtatCoffre.ORPHELIN) {
                    plugin.getLogger().warning("Coffre " + session + " de " + name + " rangé aux orphelins : son départ"
                            + " aux mini-jeux n'avait pas été enregistré avant un arrêt brutal du serveur. " + name
                            + " garde son état de survie (celui de la dernière sauvegarde du monde) ; le coffre est gardé"
                            + " (leqg coffre " + name + ").");
                    store.journal("ORPHELIN " + name + " (" + id + ") session=" + session);
                    notesDemarrage.add("coffre de " + name + " rangé aux orphelins (arrêt brutal juste après son départ)");
                } else {
                    store.journal("ARCHIVE " + name + " (" + id + ") session=" + session + " (déjà rendu)");
                }
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Rangement du coffre " + session + " de " + name, ex);
        }
    }

    /** Sessions à ne jamais supprimer des archives : celles des marqueurs des joueurs connus. */
    private Set<String> sessionsGardees() {
        Set<String> out = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String m = Marqueurs.session(p);
            if (m != null) {
                out.add(m);
            }
        }
        store.enAttente().values().forEach(e -> out.add(e.session()));
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Connexion
    // ════════════════════════════════════════════════════════════

    /** Avant même l'entrée dans le monde : un joueur qui revient des mini-jeux apparaît directement en survie. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawnLocation(AsyncPlayerSpawnLocationEvent event) {
        try {
            UUID id = event.getConnection().getProfile().getId();
            if (id == null) {
                return;
            }
            CoffreStore.EnAttente pending = store.enAttente(id);
            Location l = event.getSpawnLocation();
            if (pending == null || (l != null && l.getWorld() != null && Espaces.of(l) == Espace.SURVIE)) {
                return;
            }
            World w = null;
            if (pending.lieu().uid() != null) {
                try {
                    w = mondesSurvie.get(UUID.fromString(pending.lieu().uid()));
                } catch (IllegalArgumentException ignored) {
                    // UUID abîmé
                }
            }
            if (w == null) {
                for (World x : mondesSurvie.values()) {
                    if (x.getKey().asString().equals(pending.lieu().monde())) {
                        w = x;
                    }
                }
            }
            if (w != null) {
                CoffreSurvie.Lieu v = pending.lieu();
                event.setSpawnLocation(new Location(w, v.x(), v.y(), v.z(), v.yaw(), v.pitch()));
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Point d'apparition d'un joueur qui revient des mini-jeux", t);
        }
    }

    /** Après le contrôle du mode sécurité (LOWEST) : la décision, à la connexion. */
    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (plugin.state().isLoadFailed() && !p.isOp()) {
            return; // expulsé (mode sécurité) : son coffre attend, intact
        }
        try {
            decider(p, Decision.Moment.CONNEXION);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Coffre de survie de " + p.getName() + " à la connexion", t);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        passage.oublier(event.getPlayer().getUniqueId());
        // rien d'autre : son .dat est enregistré avec son marqueur, il retrouvera sa survie à sa prochaine connexion
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                decider(p, Decision.Moment.CONTROLE);
            }
        });
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        if (Espaces.of(event.getWorld()) == Espace.SURVIE) {
            mondesSurvie.put(event.getWorld().getUID(), event.getWorld());
        }
    }

    @EventHandler
    public void onWorldUnload(WorldUnloadEvent event) {
        mondesSurvie.remove(event.getWorld().getUID());
    }

    // ════════════════════════════════════════════════════════════
    //  Décision et contrôle
    // ════════════════════════════════════════════════════════════

    private void controlerTous() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            try {
                if (!passage.enPreparation(p.getUniqueId())) {
                    decider(p, Decision.Moment.CONTROLE);
                }
            } catch (Throwable t) {
                plugin.debug().problem("minijeux", "Contrôle du coffre de " + p.getName() + " en erreur", t);
            }
        }
    }

    /** Applique la décision pour ce joueur. */
    void decider(Player p, Decision.Moment moment) {
        UUID id = p.getUniqueId();
        if (!p.isOnline()) {
            return;
        }
        String m = Marqueurs.session(p);
        String r = Marqueurs.rendu(p);
        boolean q = Marqueurs.quarantaine(p);
        CoffreStore.EnAttente pending = store.enAttente(id);
        Espace espace = Espaces.of(p);
        boolean transfer = Espaces.isInTransfer(id);
        // lecture du coffre du marqueur seulement si elle peut servir (rare)
        Decision.Lecture lecture = Decision.Lecture.ABSENT;
        Decision.Entree draft = new Decision.Entree(m, r, q, pending == null ? null : pending.session(),
                Decision.Lecture.LISIBLE, espace, moment, transfer);
        Decision.Sortie guess = Decision.decide(draft);
        if (m != null && guess.action() == Decision.Action.RENDRE) {
            if (pending != null && pending.session().equals(m)) {
                lecture = Decision.Lecture.LISIBLE; // le passage relira le fichier (et le réparera au besoin)
            } else {
                CoffreStore.Recherche found = store.chercher(id, m);
                lecture = found instanceof CoffreStore.Trouve ? Decision.Lecture.LISIBLE
                        : found instanceof CoffreStore.Illisible ? Decision.Lecture.ILLISIBLE : Decision.Lecture.ABSENT;
            }
        }
        Decision.Sortie s = guess.action() == Decision.Action.RENDRE ? Decision.decide(new Decision.Entree(m, r, q,
                pending == null ? null : pending.session(), lecture, espace, moment, transfer)) : guess;
        if (s.leverQuarantaine() && s.action() != Decision.Action.RENDRE) {
            Marqueurs.leverQuarantaine(p);
        }
        if (s.orphelinerEnAttente() && pending != null) {
            appliquerRangement(p.getName(), id, pending.session(), Decision.Action.ORPHELIN);
        }
        switch (s.action()) {
            case RIEN -> {
            }
            case RENDRE -> {
                if (q) {
                    Marqueurs.leverQuarantaine(p);
                }
                if (moment == Decision.Moment.CONTROLE) {
                    plugin.getLogger().warning(p.getName() + " est en survie avec un marqueur de mini-jeux (passage"
                            + " interrompu ?) : son coffre lui est rendu.");
                    store.journal("AUTO-REPARATION " + p.getName() + " (" + id + ") session=" + m);
                }
                passage.revenir(p, moment == Decision.Moment.CONNEXION ? EspaceChangeEvent.Cause.CONNEXION
                        : EspaceChangeEvent.Cause.RETOUR, false);
            }
            case QUARANTAINE -> passage.quarantaine(p, m, lecture == Decision.Lecture.ILLISIBLE
                    ? "illisible (les deux copies)" : "introuvable");
            case ARCHIVER -> appliquerRangement(p.getName(), id, pending.session(), Decision.Action.ARCHIVER);
            case ORPHELIN -> {
                appliquerRangement(p.getName(), id, pending.session(), Decision.Action.ORPHELIN);
                passage.alerterAdmins("<yellow>⚠ Coffre de <white><n></white> rangé aux orphelins</yellow> <gray>(arrêt"
                        + " brutal juste après son départ : il a gardé son état de survie). Voir <white>/leqg coffre"
                        + " <n></white>.</gray>", p.getName());
            }
            case ANOMALIE -> passage.anomalie(p, moment == Decision.Moment.CONNEXION ? "à la connexion" : "au contrôle");
        }
        if (s.renvoyerEnSurvie() && s.action() != Decision.Action.ANOMALIE && Espaces.of(p) == Espace.MINIJEUX) {
            passage.anomalie(p, "coffre " + s.action().name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Admin : libérer un joueur en quarantaine, lui rendre un coffre choisi
    // ════════════════════════════════════════════════════════════

    /**
     * Rend à un joueur connecté le coffre d'une session choisie par l'admin (en cours, archivé ou orphelin). S'il est
     * en survie sans marqueur, son état actuel est d'abord mis de côté dans les archives (rien n'est perdu).
     *
     * @return null si c'est fait, sinon pourquoi pas (MiniMessage)
     */
    @Nullable String rendreChoisi(Player p, CoffreStore.Trouve t, String admin) {
        UUID id = p.getUniqueId();
        if (Espaces.isInTransfer(id)) {
            return "<yellow>Un passage est en cours pour ce joueur : réessaie dans un instant.</yellow>";
        }
        String m = Marqueurs.session(p);
        if (m != null && !Marqueurs.quarantaine(p)) {
            return "<yellow>Ce joueur est aux mini-jeux avec son coffre</yellow> <gray>: renvoie-le d'abord en survie"
                    + " (<white>/leqg minijeux renvoyer " + p.getName() + "</white>).</gray>";
        }
        Espaces.marquerTransfert(id);
        try {
            if (m == null) {
                // son état actuel est gardé avant d'être remplacé
                String keep = Passage.nouvelleSession();
                CoffreSurvie now = Capture.prendre(p, keep, "ADMIN", plugin.getPluginMeta().getVersion(),
                        System.currentTimeMillis());
                try {
                    store.ecrire(now);
                    store.ranger(id, keep, EtatCoffre.ABANDONNE);
                } catch (Exception e) {
                    return "<red>L'état actuel du joueur n'a pas pu être mis de côté : rien n'a changé.</red> <gray>("
                            + e.getMessage() + ")</gray>";
                }
                store.journal("REMPLACE " + p.getName() + " (" + id + ") : état actuel gardé dans l'archive " + keep
                        + " par " + admin);
            }
            if (m != null) {
                mettreDeCote(p, admin); // le coffre illisible de la quarantaine ne bloque plus le joueur (gardé à part)
            }
            CoffreSurvie c = t.coffre();
            Location target = Capture.location(c.lieu());
            if (target == null) {
                target = Bukkit.getWorlds().getFirst().getSpawnLocation();
            }
            target.getChunk();
            if (plugin.stats() != null) {
                plugin.stats().avantRemise(p); // stats des mini-jeux relevées avant la remise de la survie
            }
            Capture.vider(p);
            passage.teleporter(p, target);
            Capture.remettre(p, c, plugin.getLogger());
            Marqueurs.rendre(p, c.session());
            p.saveData();
            if (t.ou() == CoffreStore.Ou.EN_COURS || t.ou() == CoffreStore.Ou.SECOURS) {
                try {
                    store.ranger(id, c.session(), EtatCoffre.RENDU);
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Archivage du coffre rendu par l'admin", e);
                }
            }
            store.journal("RENDU-ADMIN " + p.getName() + " (" + id + ") session=" + c.session() + " depuis=" + t.ou()
                    + " par " + admin);
            Bukkit.getPluginManager().callEvent(new EspaceChangeEvent(p, Espace.MINIJEUX, Espace.SURVIE,
                    EspaceChangeEvent.Cause.RETOUR));
            plugin.msg().send(p, "<green>Un admin t'a rendu tes affaires de survie.</green>");
            return null;
        } finally {
            Bukkit.getScheduler().runTaskLater(plugin, () -> Espaces.finTransfert(id), 5L);
        }
    }

    /** Lève la quarantaine sans rien rendre (le joueur garde son état actuel), fichiers gardés. */
    @Nullable String liberer(Player p, String admin) {
        if (!Marqueurs.quarantaine(p) && Marqueurs.session(p) == null) {
            if (store.illisibles().containsKey(p.getUniqueId())) {
                // un ancien coffre illisible bloquait ses départs : rangé à part, il garde son état actuel
                mettreDeCote(p, admin);
                return null;
            }
            return "<gray>Ce joueur n'est ni en quarantaine ni aux mini-jeux : rien à libérer.</gray>";
        }
        if (Marqueurs.session(p) != null && !Marqueurs.quarantaine(p)) {
            return "<yellow>Ce joueur est aux mini-jeux avec un coffre lisible</yellow> <gray>: renvoie-le plutôt en survie"
                    + " (<white>/leqg minijeux renvoyer " + p.getName() + "</white>).</gray>";
        }
        String m = Marqueurs.session(p);
        mettreDeCote(p, admin);
        Marqueurs.annuler(p);
        Marqueurs.leverQuarantaine(p);
        if (Espaces.of(p) == Espace.MINIJEUX) {
            passage.teleporter(p, Bukkit.getWorlds().getFirst().getSpawnLocation());
        }
        if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.ADVENTURE) {
            p.setGameMode(Bukkit.getDefaultGameMode());
        }
        p.saveData();
        store.journal("LIBERE " + p.getName() + " (" + p.getUniqueId() + ") session=" + m + " par " + admin);
        plugin.msg().send(p, "<yellow>Un admin t'a libéré</yellow> <gray>: tu repars avec ton état actuel.</gray>");
        return null;
    }

    /** Range à part (dans abimes/) le coffre en cours illisible d'un joueur, s'il en a un. */
    private void mettreDeCote(Player p, String admin) {
        try {
            if (store.mettreDeCoteIllisible(p.getUniqueId())) {
                store.journal("MIS-DE-COTE " + p.getName() + " (" + p.getUniqueId() + ") : coffre illisible rangé dans"
                        + " abimes/ par " + admin);
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Coffre illisible de " + p.getName() + " non rangé à part", e);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    /** Lignes de {@code leqg diag coffres} (aussi en mode sécurité). */
    public void diagnose(Diagnostics d) {
        d.info("══ Coffres de survie (mini-jeux) ══");
        String problem = store.probleme();
        long free = store.espaceLibre();
        if (problem != null) {
            d.error("Coffres : " + problem + " → plus aucun départ aux mini-jeux");
        } else {
            d.ok("Coffres : dossier plugins/LEQG/minijeux/coffres accessible"
                    + (free >= 0 ? ", " + (free / (1024 * 1024)) + " Mo libres" : "")
                    + (store.derniereEcritureMicros() > 0 ? String.format(java.util.Locale.ROOT,
                    " (dernière écriture %.1f ms)", store.derniereEcritureMicros() / 1000.0) : ""));
        }
        if (store.derniereErreur() != null) {
            d.warn("Coffres : dernière erreur : " + store.derniereErreur());
        }
        int inGames = 0;
        int quarantined = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Marqueurs.quarantaine(p)) {
                quarantined++;
            } else if (Marqueurs.session(p) != null) {
                inGames++;
            }
        }
        int online = Bukkit.getOnlinePlayers().size();
        d.info("Joueurs : " + (online - inGames - quarantined) + " en survie, " + inGames + " aux mini-jeux"
                + (quarantined > 0 ? ", " + quarantined + " en quarantaine" : ""));
        int pending = store.enAttente().size();
        int offline = 0;
        for (UUID id : store.enAttente().keySet()) {
            if (Bukkit.getPlayer(id) == null) {
                offline++;
            }
        }
        d.info("Coffres en cours : " + pending + (offline > 0 ? " (dont " + offline + " de "
                + TextUtil.plural(offline, "joueur hors ligne", "joueurs hors ligne") + " : rendus à la connexion)" : ""));
        for (Map.Entry<UUID, String> e : store.illisibles().entrySet()) {
            d.error("Coffre en cours illisible pour " + nom(e.getKey()) + " : " + e.getValue() + " (leqg coffre "
                    + nom(e.getKey()) + ")");
        }
        if (quarantined > 0) {
            d.error(TextUtil.count(quarantined, "joueur", "joueurs") + " en quarantaine (coffre illisible) : leqg coffre"
                    + " <joueur> pour régler");
        }
        List<UUID> orphans = store.joueursAvecOrphelins();
        if (!orphans.isEmpty()) {
            d.warn("Coffres orphelins (jamais appliqués, gardés) pour : " + String.join(", ", orphans.stream().map(this::nom)
                    .toList()) + " — leqg coffre <joueur> pour les voir");
        }
        d.info("Passages depuis le démarrage : " + TextUtil.count(passage.departs(), "départ", "départs") + ", "
                + TextUtil.count(passage.retours(), "retour", "retours") + (archivesNettoyees > 0 ? " — "
                + TextUtil.count(archivesNettoyees, "archive nettoyée", "archives nettoyées") + " au démarrage" : ""));
        for (String n : notesDemarrage) {
            d.warn("Au démarrage : " + n);
        }
        garde.diagnose(d);
        if (Bukkit.getServicesManager().load(PassageHooks.class) != null) {
            d.warn("Crochets de test des passages installés (banc de test seulement)");
        }
    }

    private String nom(UUID id) {
        CoffreStore.EnAttente e = store.enAttente(id);
        if (e != null) {
            return e.nom();
        }
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        return op.getName() != null ? op.getName() : id.toString();
    }
}
