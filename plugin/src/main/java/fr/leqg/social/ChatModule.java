package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.ActionBars;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.MuteService;
import fr.leqg.core.SpyService;
import fr.leqg.core.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Module "chat" : chat écrit de proximité, chat global, mode écoute des admins (/ecoute),
 * filtre d'insultes, /mute /unmute, message de transparence et messages de connexion.
 * Voir docs/dev/SPEC.md §8.
 *
 * <p>Threads : le chat ({@code AsyncChatEvent}) est traité hors du thread principal. Il ne lit que
 * des objets immuables publiés par des champs {@code volatile} : réglages ({@link ChatSettings}),
 * filtre ({@link InsultFilter}) et instantané des positions ({@link ChatSnapshot}, reconstruit toutes
 * les 5 ticks sur le thread principal), plus les services thread-safe du noyau (mutes, écoute).
 * Tout envoi « annexe » (rappel, alerte…) est replanifié sur le thread principal.</p>
 */
public final class ChatModule implements Module {

    public static final String PERM_ECOUTE = "leqg.ecoute";
    public static final String PERM_MODERATION = "leqg.moderation";

    /** Période de l'instantané des positions (ticks). */
    static final long SNAPSHOT_PERIOD = 5L;

    private final LeqgPlugin plugin;

    private volatile ChatSettings settings;
    private volatile InsultFilter filter = InsultFilter.empty();
    private volatile ChatSnapshot snapshot = ChatSnapshot.EMPTY;

    private ChatListener listener;
    private BukkitTask task;
    private int lastMuteCheckTick;
    /** Dernier indicateur d'écoute envoyé à chaque admin (thread principal). */
    private final Map<UUID, IndicatorSent> indicatorSent = new HashMap<>();
    /** Lu depuis le thread du chat (replanification de tâches). */
    private volatile boolean enabled;
    /** Avertissements du dernier chargement de chat.yml (pour /leqg diag chat). */
    private volatile List<String> configWarnings = List.of();

    /** Délai minimal entre deux alertes du filtre pour un même joueur (la console, elle, note tout). */
    static final long ALERT_COOLDOWN_MS = 3000;

    /** Dernier rappel « Personne ne t'entend » par joueur (ms) — écrit depuis le thread du chat. */
    private final Map<UUID, Long> lastNobodyHint = new ConcurrentHashMap<>();
    /** Dernière alerte du filtre par joueur (ms) — écrit depuis le thread du chat. */
    private final Map<UUID, Long> lastAlert = new ConcurrentHashMap<>();
    /** Joueurs en ligne connus comme muets (thread principal) : pour annoncer la fin d'un mute. */
    private final Set<UUID> knownMuted = new HashSet<>();

    public ChatModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "chat";
    }

    @Override
    public void enable() {
        try {
            loadSettings();
            enabled = true;
            listener = new ChatListener(plugin, this);
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
            refreshSnapshot(null);
            lastMuteCheckTick = Bukkit.getCurrentTick();
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, SNAPSHOT_PERIOD, SNAPSHOT_PERIOD);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (plugin.mutes().isMuted(p.getUniqueId())) {
                    knownMuted.add(p.getUniqueId());
                }
            }

            plugin.registerCommand("g", "Parler à tout le serveur", List.of("global", "crier"), new GlobalCommand(plugin, this));
            plugin.registerCommand("ecoute", "Mode écoute (modération) : lire et entendre tout le serveur",
                    List.of(), new EcouteCommand(plugin, this));
            plugin.registerCommand("mute", "Rendre un joueur muet (chat et vocal)", List.of("muet"),
                    new MuteCommand(plugin, this));
            plugin.registerCommand("unmute", "Rendre la parole à un joueur", List.of("demute"),
                    new UnmuteCommand(plugin, this));
            plugin.adminCommand().register(new ChatAdminSubcommand(plugin, this));
        } catch (RuntimeException | Error e) {
            disable(); // pas d'écouteur ni de tâche orphelins si le démarrage échoue à mi-chemin
            throw e;
        }
    }

    @Override
    public void disable() {
        enabled = false;
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        snapshot = ChatSnapshot.EMPTY;
        lastNobodyHint.clear();
        lastAlert.clear();
        knownMuted.clear();
        indicatorSent.clear();
    }

    @Override
    public void reload() {
        loadSettings();
    }

    /** (Re)lit chat.yml et reconstruit le filtre. Une erreur garde des valeurs par défaut jouables. */
    private void loadSettings() {
        ChatSettings s;
        // avertissements de chat.yml : console + /leqg diag chat, remplacés à chaque rechargement (un fichier
        // corrigé puis « leqg reload » ne laisse plus d'avertissement périmé dans le diagnostic)
        List<String> warnings = new ArrayList<>();
        try {
            s = ChatSettings.from(plugin.loadModuleConfig("chat.yml"), warnings::add);
        } catch (RuntimeException e) {
            warnings.add("chat.yml illisible (" + e.getMessage() + ") : réglages par défaut");
            s = ChatSettings.from(new org.bukkit.configuration.MemoryConfiguration(), w -> { });
        }
        InsultFilter f = InsultFilter.of(s.filter().words(), s.filter().allowed());
        for (String bad : f.invalidEntries()) {
            warnings.add("chat.yml : entrée du filtre ignorée (vide une fois normalisée) : « " + bad + " »");
        }
        for (String w : warnings) {
            plugin.getLogger().warning("[chat] " + w);
        }
        this.configWarnings = List.copyOf(warnings);
        this.filter = f;
        this.settings = s;
        plugin.getLogger().info("Chat : proximité " + (s.proximity().enabled() ? ChatFormats.radiusText(s) + " blocs" : "désactivée")
                + ", préfixe global « " + s.proximity().globalPrefix() + " », filtre "
                + (s.filter().enabled() ? TextUtil.count(f.size(), "entrée", "entrées") + " (" + s.filter().action().name().toLowerCase(Locale.ROOT) + ")"
                : "désactivé") + ".");
    }

    // ════════════════════════════════════════════════════════════
    //  Accès (thread-safe)
    // ════════════════════════════════════════════════════════════

    public ChatSettings settings() {
        return settings;
    }

    InsultFilter filter() {
        return filter;
    }

    ChatSnapshot snapshot() {
        return snapshot;
    }

    /** Distance de lecture du chat de proximité, en blocs. */
    public double radius() {
        ChatSettings s = settings;
        return s == null ? ChatSettings.DEFAULT_RADIUS : s.proximity().radius();
    }

    /** true si le chat de proximité est actif (sinon chat classique). */
    public boolean isProximityEnabled() {
        ChatSettings s = settings;
        return s != null && s.proximity().enabled();
    }

    /**
     * Applique le filtre d'insultes à un texte quelconque (panneaux, noms…) : texte censuré, ou inchangé
     * si le filtre est désactivé. THREAD-SAFE. Ne prévient personne.
     */
    public String censor(String text) {
        ChatSettings s = settings;
        if (s == null || !s.filter().enabled() || text == null) {
            return text;
        }
        return filter.check(text).censor(s.filter().replacement());
    }

    /** true si le texte contient un mot du filtre (filtre actif). THREAD-SAFE. */
    public boolean containsInsult(String text) {
        ChatSettings s = settings;
        return s != null && s.filter().enabled() && filter.check(text).found();
    }

    // ════════════════════════════════════════════════════════════
    //  Tâche périodique (thread principal) : instantané, indicateur d'écoute, fin des mutes
    // ════════════════════════════════════════════════════════════

    private void tick() {
        refreshSnapshot(null);
        int now = Bukkit.getCurrentTick();
        // tous les 5 ticks : un orateur qui commence / arrête de parler s'affiche aussitôt ; sinon, simple
        // rafraîchissement (periode-ticks), et jamais par-dessus un message plus important (core ActionBars :
        // tout plugin.msg().actionBar(...) réserve la barre ~3 s)
        updateSpyIndicators();
        if (now - lastMuteCheckTick >= 20) {
            lastMuteCheckTick = now;
            checkMuteExpiry();
        }
    }

    /** Reconstruit l'instantané des positions (thread principal). {@code leaving} = joueur à exclure (déconnexion). */
    void refreshSnapshot(UUID leaving) {
        List<ChatSnapshot.PlayerSnap> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getUniqueId().equals(leaving)) {
                continue;
            }
            Location l = p.getLocation();
            World w = l.getWorld();
            if (w == null) {
                continue;
            }
            CalqueJeu.Statut jeu = plugin.calqueJeu().statut(p.getUniqueId());
            // un participant du Loup-Garou n'écoute pas (§ 7.6), même s'il en a la permission
            list.add(new ChatSnapshot.PlayerSnap(p.getUniqueId(), p.getName(), w.getName(), worldLabel(w),
                    l.getX(), l.getY(), l.getZ(), p.hasPermission(PERM_ECOUTE) && jeu == CalqueJeu.Statut.AUCUN,
                    p.hasPermission(PERM_MODERATION), jeu, jeu == CalqueJeu.Statut.VIVANT && plugin.calqueJeu().meute(p.getUniqueId())));
        }
        snapshot = ChatSnapshot.of(list, System.currentTimeMillis());
    }

    /** Nom lisible d'un monde (pour « 👂 [Écoute] (Nether) »). */
    static String worldLabel(World w) {
        if (fr.leqg.core.espace.Espaces.isMiniJeux(w)) {
            return "Mini-jeux";
        }
        return switch (w.getEnvironment()) {
            case NETHER -> "Nether";
            case THE_END -> "End";
            default -> w.equals(Bukkit.getWorlds().getFirst()) ? "Surface" : w.getName();
        };
    }

    private void checkMuteExpiry() {
        ChatSettings s = settings;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (plugin.mutes().isMuted(id)) {
                knownMuted.add(id);
            } else if (knownMuted.remove(id) && s != null) {
                p.sendMessage(Msg.mm(s.messages().muteEnded()));
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Écoute (/ecoute)
    // ════════════════════════════════════════════════════════════

    /** Met à jour l'indicateur (barre d'action) des admins en écoute (thread principal, tous les 5 ticks). */
    void updateSpyIndicators() {
        List<UUID> spies = plugin.spy().spies();
        if (spies.isEmpty()) {
            if (!indicatorSent.isEmpty()) {
                indicatorSent.clear();
            }
            return;
        }
        ChatSettings s = settings;
        Set<UUID> speakers = currentSpeakers();
        long now = System.currentTimeMillis();
        indicatorSent.keySet().retainAll(spies);
        for (UUID id : spies) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) {
                continue;
            }
            if (!p.hasPermission(PERM_ECOUTE)) {
                plugin.spy().off(id);
                indicatorSent.remove(id);
                p.sendActionBar(Component.empty());
                plugin.msg().send(p, "<yellow>Ton mode écoute a été coupé : tu n’as plus la permission.");
                plugin.getLogger().info("[Écoute] " + p.getName() + " : écoute coupée (permission retirée).");
                continue;
            }
            if (s == null || !s.spy().indicator()) {
                continue;
            }
            if (ActionBars.shared().isHeld(id, now)) {
                // un message plus important occupe la barre : l'indicateur reviendra dès qu'elle sera libre
                indicatorSent.remove(id);
                continue;
            }
            Indicator ind = indicatorFor(p, plugin.spy().get(id), speakers, s);
            IndicatorSent last = indicatorSent.get(id);
            if (ActionBars.shouldSendIndicator(last == null ? null : last.key(), last == null ? 0 : last.at(), ind.key(), now,
                    false, s.spy().indicatorTicks() * 50L)) {
                p.sendActionBar(ind.text());
                indicatorSent.put(id, new IndicatorSent(ind.key(), now));
            }
        }
    }

    /** Indicateur d'écoute : texte, et une clé qui ne change que si le contenu change. */
    record Indicator(String key, Component text) {
    }

    /** Dernier indicateur envoyé à un admin (thread principal). */
    private record IndicatorSent(String key, long at) {
    }

    /** Texte de l'indicateur d'écoute pour un admin. */
    Indicator indicatorFor(Player admin, SpyService.SpyState state, Set<UUID> speakers, ChatSettings s) {
        Component base;
        String baseKey;
        List<String> talking = new ArrayList<>();
        if (state.mode() == SpyService.Mode.TARGET && state.target() != null) {
            Player target = Bukkit.getPlayer(state.target());
            String name = target != null ? target.getName() : plugin.state().nameOf(state.target()) + " (hors ligne)";
            base = Msg.mm(s.spy().indicatorTarget(), Msg.p("cible", name));
            baseKey = "cible:" + name;
            if (target != null && speakers.contains(target.getUniqueId())) {
                talking.add(target.getName());
            }
        } else {
            base = Msg.mm(s.spy().indicatorAll());
            baseKey = "tout";
            for (UUID id : speakers) {
                if (id.equals(admin.getUniqueId())) {
                    continue;
                }
                Player sp = Bukkit.getPlayer(id);
                if (sp != null) {
                    talking.add(sp.getName());
                }
            }
            talking.sort(String.CASE_INSENSITIVE_ORDER);
        }
        if (talking.isEmpty()) {
            return new Indicator(baseKey, base);
        }
        String names = talking.size() <= 5 ? String.join(", ", talking)
                : String.join(", ", talking.subList(0, 5)) + " +" + (talking.size() - 5);
        return new Indicator(baseKey + "|" + names, base.append(Msg.mm(s.spy().indicatorVoice(), Msg.p("noms", names))));
    }

    /**
     * Réserve la barre d'action d'un joueur pendant {@code millis} (max. 10 s) : l'indicateur de /ecoute ne
     * l'écrasera pas. Inutile pour un message envoyé par {@code plugin.msg().actionBar(...)} (réservé
     * automatiquement ~3 s par le noyau) ; seulement pour un envoi direct {@code player.sendActionBar}. THREAD-SAFE.
     */
    public void reserveActionBar(UUID player, long millis) {
        ActionBars.shared().hold(player, System.currentTimeMillis(), millis);
    }

    /** Joueurs qui parlent au micro (module voice), vide si le vocal est indisponible. */
    Set<UUID> currentSpeakers() {
        try {
            if (plugin.isModuleActive("voice") && plugin.voice() != null) {
                Set<UUID> s = plugin.voice().currentSpeakers();
                return s == null ? Set.of() : s;
            }
        } catch (Throwable t) {
            plugin.debug().log("chat", () -> "currentSpeakers() a échoué : " + t);
        }
        return Set.of();
    }

    /** true si le vocal (Simple Voice Chat + module voice) est disponible pour l'écoute. */
    boolean voiceAvailable() {
        try {
            return plugin.isModuleActive("voice") && plugin.voice() != null && plugin.voice().isAvailable();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Ce qu'un admin en écoute entend du vocal. */
    enum SpyVoice {
        /** il entend le vocal (ou on ne le sait pas encore : arrivé depuis moins de ~15 s) */
        OK,
        /** vocal indisponible sur le serveur, ou écoute du vocal coupée dans voix.yml */
        SERVER_OFF,
        /** il n'a pas le mod Simple Voice Chat */
        NO_MOD,
        /** il a le mod, mais sa connexion vocale n'est pas établie */
        NOT_CONNECTED
    }

    /** Ce que l'admin entendra du vocal pendant l'écoute (thread principal). */
    SpyVoice spyVoice(Player admin) {
        if (!voiceAvailable()) {
            return SpyVoice.SERVER_OFF;
        }
        try {
            if (!plugin.voice().isSpyVoiceEnabled()) {
                return SpyVoice.SERVER_OFF;
            }
            Boolean connected = plugin.voice().isVoiceConnected(admin);
            if (Boolean.FALSE.equals(connected)) {
                return Boolean.FALSE.equals(plugin.voice().hasVoiceMod(admin)) ? SpyVoice.NO_MOD : SpyVoice.NOT_CONNECTED;
            }
        } catch (Throwable t) {
            plugin.debug().log("chat", () -> "état vocal de " + admin.getName() + " illisible : " + t);
        }
        return SpyVoice.OK;
    }

    /** Copie d'un /msg, /tell, /w ou /teammsg aux admins en écoute (thread principal, lecture seule). */
    void copyPrivateToSpies(Player sender, PrivateCommand pc) {
        List<UUID> spies = plugin.spy().spies();
        if (spies.isEmpty() || pc.type() == PrivateCommand.Type.PUBLIC) {
            return;
        }
        ChatSettings s = settings;
        Player recipient = pc.type() == PrivateCommand.Type.DIRECT ? Bukkit.getPlayerExact(pc.target()) : null;
        UUID recipientId = recipient != null ? recipient.getUniqueId() : null;
        // les équipes du tableau PRINCIPAL, celles que le jeu utilise pour /teammsg (le joueur peut afficher un autre
        // tableau, celui de son tableau latéral par exemple)
        Team team = pc.type() == PrivateCommand.Type.TEAM
                ? Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(sender.getName()) : null;
        if (pc.type() == PrivateCommand.Type.DIRECT && recipient == null && !pc.target().startsWith("@")) {
            return; // destinataire introuvable : le jeu refusera le message, rien à copier
        }
        if (pc.type() == PrivateCommand.Type.TEAM && team == null) {
            return; // pas d'équipe : le jeu refusera le message
        }
        Component copy = pc.type() == PrivateCommand.Type.DIRECT
                ? Msg.mm(s.spy().privateCopy(), Msg.p("de", sender.getName()),
                Msg.p("a", recipient != null ? recipient.getName() : pc.target()), Msg.p("message", pc.message()))
                : Msg.mm(s.spy().teamCopy(), Msg.p("de", sender.getName()), Msg.p("message", pc.message()));
        for (UUID id : spies) {
            if (id.equals(sender.getUniqueId()) || id.equals(recipientId)) {
                continue; // il le lit déjà
            }
            Player spy = Bukkit.getPlayer(id);
            if (spy == null || !spy.hasPermission(PERM_ECOUTE)) {
                continue;
            }
            if (team != null && team.hasEntry(spy.getName())) {
                continue; // même équipe : il le reçoit déjà
            }
            boolean hears = plugin.spy().shouldHear(id, sender.getUniqueId())
                    || (recipientId != null && plugin.spy().shouldHear(id, recipientId));
            if (hears) {
                spy.sendMessage(copy);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Filtre, mutes, rappels (appelables depuis n'importe quel thread)
    // ════════════════════════════════════════════════════════════

    /**
     * Pour les autres modules (chat de la meute du Loup-Garou) : le filtre d'insultes et le mute, comme pour le chat.
     *
     * @return le texte à envoyer, ou null s'il ne part pas (joueur muet, prévenu ; ou message bloqué par le filtre)
     */
    public @org.jetbrains.annotations.Nullable String filtrer(Player p, String texte, String contexte) {
        if (plugin.mutes().isMuted(p.getUniqueId())) {
            tellMuted(p.getUniqueId());
            return null;
        }
        return applyFilter(p.getUniqueId(), p.getName(), texte, contexte);
    }

    /**
     * Passe un message au filtre : alerte/journal si besoin.
     *
     * @param context « proche », « global », « /msg »… (pour le journal)
     * @return le texte à envoyer (censuré si besoin), ou {@code null} si le message doit être bloqué
     */
    String applyFilter(UUID senderId, String senderName, String text, String context) {
        ChatSettings s = settings;
        InsultFilter f = filter;
        if (s == null || !s.filter().enabled() || f.isEmpty()) {
            return text;
        }
        InsultFilter.Result r = f.check(text);
        if (!r.found()) {
            return text;
        }
        List<String> entries = r.entries();
        if (fr.leqg.core.stats.Compteurs.compterInsultes()) {
            fr.leqg.core.stats.Compteurs.ajouter(senderId, "chat.censures", r.matches().size());
        }
        boolean block = s.filter().action() == ChatSettings.FilterAction.BLOQUER;
        report(s, senderId, senderName, text, entries, context, block ? "bloqué" : "censuré", true);
        if (block) {
            runSync(() -> {
                Player p = Bukkit.getPlayer(senderId);
                if (p != null) {
                    p.sendMessage(Msg.mm(s.filter().blocked()));
                }
            });
            return null;
        }
        return r.censor(s.filter().replacement());
    }

    /** Journal console + alerte aux modérateurs (au plus une toutes les 3 s par joueur). Tout thread. */
    private void report(ChatSettings s, UUID senderId, String senderName, String text, List<String> entries,
                        String context, String verdict, boolean alert) {
        plugin.getLogger().info("[Filtre] " + senderName + " (" + context + ", " + verdict + ") : "
                + text + "  →  " + String.join(", ", entries));
        if (alert && s.filter().alertModerators()) {
            long now = System.currentTimeMillis();
            Long last = lastAlert.get(senderId);
            if (last == null || now - last >= ALERT_COOLDOWN_MS) { // pas d'avalanche d'alertes si quelqu'un insiste
                lastAlert.put(senderId, now);
                String shown = context.startsWith("/") || context.equals("proche") || context.equals("global")
                        ? text : "[" + context + "] " + text;
                runSync(() -> alertModerators(senderId, senderName, shown, entries));
            }
        }
    }

    /**
     * Textes écrits HORS du chat (panneaux, renommages à l'enclume, livres) : toujours CENSURÉS, jamais bloqués
     * (on ne détruit pas le reste du texte du joueur), avec journal et alerte comme pour le chat. Thread principal.
     *
     * @param alert false pour l'enclume (l'aperçu est recalculé à chaque lettre tapée : pas d'alerte en rafale)
     * @return le texte censuré, ou le texte d'origine (même objet) s'il n'y a rien à censurer
     */
    String censorWritten(Player author, String text, String context, boolean alert) {
        ChatSettings s = settings;
        InsultFilter f = filter;
        if (s == null || !s.filter().enabled() || f.isEmpty() || text == null || text.isBlank()) {
            return text;
        }
        InsultFilter.Result r = f.check(text);
        if (!r.found()) {
            return text;
        }
        report(s, author.getUniqueId(), author.getName(), text, r.entries(), context, "censuré", alert);
        return r.censor(s.filter().replacement());
    }

    /** Alerte du filtre aux modérateurs en ligne (thread principal). */
    private void alertModerators(UUID senderId, String senderName, String original, List<String> entries) {
        ChatSettings s = settings;
        if (s == null) {
            return;
        }
        Component alert = Msg.mm(s.filter().alert(), Msg.p("joueur", senderName), Msg.p("original", original),
                        Msg.p("mots", String.join(", ", entries)))
                .append(Component.space())
                .append(Msg.mm("<dark_gray>[<yellow>muet 10 min</yellow>]</dark_gray>")
                        .hoverEvent(HoverEvent.showText(Msg.mm("<gray>Préparer <white>/mute <n> 10 Langage</white>",
                                Msg.p("n", senderName))))
                        .clickEvent(ClickEvent.suggestCommand("/mute " + senderName + " 10 Langage")));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getUniqueId().equals(senderId) && p.hasPermission(PERM_MODERATION)) {
                p.sendMessage(alert);
            }
        }
    }

    /** Message « Tu es muet… » (thread principal). */
    void tellMuted(UUID id) {
        Player p = Bukkit.getPlayer(id);
        Optional<MuteService.Mute> m = plugin.mutes().get(id);
        ChatSettings s = settings;
        if (p == null || m.isEmpty() || s == null) {
            return;
        }
        String duree = m.get().until() <= 0 ? "jusqu’à nouvel ordre"
                : "encore " + Durations.formatRemaining(m.get().until(), System.currentTimeMillis());
        p.sendMessage(Msg.mm(s.messages().muted(), Msg.p("duree", duree), Msg.c("raison", reasonPart(m.get().reason()))));
    }

    Component reasonPart(String reason) {
        ChatSettings s = settings;
        if (reason == null || reason.isBlank() || s == null || s.messages().reason().isBlank()) {
            return Component.empty();
        }
        return Msg.mm(s.messages().reason(), Msg.p("texte", reason));
    }

    /** Rappel « Personne ne t'entend… » avec délai minimal entre deux rappels (thread-safe). */
    void nobodyHears(UUID id) {
        ChatSettings s = settings;
        if (s == null || s.messages().nobody().isBlank()) {
            return;
        }
        long now = System.currentTimeMillis();
        long cooldown = s.proximity().nobodyHintSeconds() * 1000L;
        Long last = lastNobodyHint.get(id);
        if (last != null && now - last < cooldown) {
            return;
        }
        lastNobodyHint.put(id, now);
        // 1 tick plus tard : le rappel arrive après le message lui-même
        runLater(() -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.sendMessage(Msg.mm(s.messages().nobody(), Msg.p("rayon", ChatFormats.radiusText(s))));
            }
        }, 1L);
    }

    /** Annonce d'un mute au joueur concerné + suivi de la fin du mute (thread principal). */
    void onMuted(OfflinePlayer target, long minutes, String reason, String by) {
        Player p = target.getPlayer();
        ChatSettings s = settings;
        if (p == null || s == null) {
            return;
        }
        knownMuted.add(p.getUniqueId());
        String duree = minutes <= 0 ? "jusqu’à nouvel ordre" : "pour " + Durations.formatMinutes(minutes);
        p.sendMessage(Msg.mm(s.messages().muteReceived(), Msg.p("par", by), Msg.p("duree", duree),
                Msg.c("raison", reasonPart(reason))));
    }

    /** Annonce de la fin d'un mute au joueur concerné (thread principal). */
    void onUnmuted(OfflinePlayer target) {
        Player p = target.getPlayer();
        ChatSettings s = settings;
        if (p == null || s == null) {
            return;
        }
        knownMuted.remove(p.getUniqueId());
        p.sendMessage(Msg.mm(s.messages().muteEnded()));
    }

    /** Message à tous les modérateurs en ligne (sauf {@code except}) + console. */
    void notifyModerators(CommandSender except, String text, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... resolvers) {
        Component c = plugin.msg().prefix().append(Msg.mm(text, resolvers));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p != except && p.hasPermission(PERM_MODERATION)) {
                p.sendMessage(c);
            }
        }
        if (!(except instanceof ConsoleCommandSender)) {
            Bukkit.getConsoleSender().sendMessage(c);
        }
    }

    /** Nom affichable d'un expéditeur de commande (« La console » pour la console / RCON). */
    static String senderLabel(CommandSender sender) {
        if (sender instanceof ConsoleCommandSender || sender instanceof RemoteConsoleCommandSender) {
            return "La console";
        }
        return sender.getName();
    }

    // ════════════════════════════════════════════════════════════
    //  Chat global (/g) — thread principal
    // ════════════════════════════════════════════════════════════

    /** Envoie un message global de la part de {@code sender} (mute et filtre compris). */
    void sendGlobal(Player sender, String text) {
        ChatSettings s = settings;
        if (s == null) {
            return;
        }
        if (plugin.mutes().isMuted(sender.getUniqueId())) {
            tellMuted(sender.getUniqueId());
            return;
        }
        // mini-jeu (Loup-Garou en rond, morts du Meurtre au QG) : dans un salon, /g ne va qu'au salon, comme le chat
        if (plugin.sallesJeu().salle(sender.getUniqueId(), sender.getWorld().getName()) != null) {
            if (!plugin.sallesJeu().ecrire(sender, text)) {
                plugin.msg().send(sender, "<gray>Tu ne peux pas écrire en ce moment.");
            }
            return;
        }
        CalqueJeu calque = plugin.calqueJeu();
        CalqueJeu.Statut moi = calque.statut(sender.getUniqueId());
        if (!moi.libre()) {
            refusJeu(sender, "/g");
            return;
        }
        String filtered = applyFilter(sender.getUniqueId(), sender.getName(), text, "/g");
        if (filtered == null) {
            return;
        }
        fr.leqg.core.stats.Compteurs.ajouter(sender.getUniqueId(), "chat.global", 1);
        Component name = ChatFormats.playerName(sender.getName(), sender.displayName());
        Component message = Component.text(filtered);
        Component line = ChatFormats.global(s, name, message);
        for (Player p : Bukkit.getOnlinePlayers()) {
            // un parti du Loup-Garou : jamais aux vivants de la partie
            if (moi == CalqueJeu.Statut.AUCUN || calque.statut(p.getUniqueId()) != CalqueJeu.Statut.VIVANT) {
                p.sendMessage(line);
            }
        }
        Bukkit.getConsoleSender().sendMessage(ChatFormats.consoleGlobal(s, name, message));
    }

    /**
     * Loup-Garou (§ 7.4) : les messages à distance sont fermés aux participants pendant toute la partie. Thread
     * principal ou thread du chat (l'envoi d'un message est sûr sur Paper).
     */
    void refusJeu(Player p, String quoi) {
        plugin.msg().send(p, "<red>🐺 Pas de <q> pendant la partie de Loup-Garou</red> <gray>: on se parle de près"
                + " (chat et vocal de proximité) ou avec la radio du jeu.", Msg.p("q", quoi));
    }

    /** Message privé dans une partie d'un mini-jeu à salons (Loup-Garou en rond, Meurtre au QG) : refusé. */
    void refusSalle(Player p, String quoi, @org.jetbrains.annotations.Nullable String salle) {
        plugin.msg().send(p, texteRefusSalle(salle), Msg.p("q", quoi));
    }

    /**
     * Le refus d'un message privé, d'après le salon en cause (son nom : « lg:… » pour le Loup-Garou en rond, « mm:… »
     * pour les morts du Meurtre au QG) ; {@code <q>} : la commande.
     */
    static String texteRefusSalle(@org.jetbrains.annotations.Nullable String salle) {
        if (salle != null && salle.startsWith("mm:")) {
            return "<red>☠ Pas de <q> pendant une partie de Meurtre au QG</red> <gray>: les morts ne parlent qu'entre"
                    + " eux jusqu'à la fin, et personne n'écrit aux morts.";
        }
        return "<red>🐺 Pas de <q> pendant une partie de Loup-Garou</red> <gray>: tout se dit autour"
                + " du feu, dans le chat et le vocal de la partie.";
    }

    /** Message privé vers (ou depuis) un participant du Loup-Garou : refusé (§ 7.4). */
    void refusMessageVivant(Player p, String cible) {
        plugin.msg().send(p, "<red>🐺 <white><n></white> joue au Loup-Garou</red> <gray>: pas de message privé avec"
                + " un joueur de la partie jusqu'à la fin.", Msg.p("n", cible));
    }

    // ════════════════════════════════════════════════════════════
    //  Connexion : transparence
    // ════════════════════════════════════════════════════════════

    /** Envoie le message de transparence (obligatoire) au joueur, après le délai configuré. */
    void scheduleTransparency(Player player) {
        ChatSettings s = settings;
        if (s == null) {
            return;
        }
        UUID id = player.getUniqueId();
        runLater(() -> {
            Player p = Bukkit.getPlayer(id);
            ChatSettings cur = settings;
            if (p == null || cur == null) {
                return;
            }
            for (Component line : transparencyLines(cur)) {
                p.sendMessage(line);
            }
        }, Math.max(1, s.transparency().delayTicks()));
    }

    List<Component> transparencyLines(ChatSettings s) {
        Component guide = link(plugin.getConfig().getString("lien-guide", ""), "[Guide du joueur]",
                "Ouvrir le guide du joueur (installer le mod vocal, commandes…)");
        Component discord = link(plugin.getConfig().getString("discord", ""), "[Discord LEQG]",
                "Rejoindre le Discord LEQG");
        String prefix = s.proximity().globalPrefix().isEmpty() ? "/g" : s.proximity().globalPrefix();
        List<Component> out = new ArrayList<>();
        for (String line : s.transparency().lines()) {
            out.add(Msg.mm(line, Msg.c("guide", guide), Msg.c("discord", discord),
                    Msg.p("rayon", ChatFormats.radiusText(s)), Msg.p("prefixe", prefix)));
        }
        return out;
    }

    private static Component link(String url, String label, String hover) {
        if (url == null || url.isBlank()) {
            return Component.empty();
        }
        return Msg.mm("<aqua><u><l></u></aqua>", Msg.p("l", label))
                .hoverEvent(HoverEvent.showText(Msg.mm("<gray><h>", Msg.p("h", hover))))
                .clickEvent(ClickEvent.openUrl(url.strip()));
    }

    /** Fin de session d'un joueur : écoute, rappels, suivi des mutes (thread principal). */
    void onQuit(Player player) {
        UUID id = player.getUniqueId();
        ChatSettings s = settings;
        if (plugin.spy().isSpying(id) && (s == null || !s.spy().keepOnReconnect())) {
            plugin.spy().off(id);
            plugin.getLogger().info("[Écoute] " + player.getName() + " s'est déconnecté : écoute arrêtée.");
        }
        lastNobodyHint.remove(id);
        lastAlert.remove(id);
        knownMuted.remove(id);
        indicatorSent.remove(id);
        ActionBars.shared().forget(id);
        refreshSnapshot(id);
    }

    // ════════════════════════════════════════════════════════════
    //  Outils
    // ════════════════════════════════════════════════════════════

    /** Exécute sur le thread principal (tout de suite si on y est déjà). */
    void runSync(Runnable r) {
        if (Bukkit.isPrimaryThread()) {
            r.run();
        } else if (plugin.isEnabled() && enabled) {
            Bukkit.getScheduler().runTask(plugin, r);
        }
    }

    void runLater(Runnable r, long ticks) {
        if (plugin.isEnabled() && enabled) {
            Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
        }
    }

    /** Pseudo d'un joueur, même hors ligne (en ligne → état du jeu → cache du serveur), thread principal. */
    String nameOf(UUID id) {
        Player online = Bukkit.getPlayer(id);
        if (online != null) {
            return online.getName();
        }
        String known = plugin.state().nameOf(id);
        if (known != null && !known.isBlank() && !"?".equals(known)) {
            return known;
        }
        String cached = Bukkit.getOfflinePlayer(id).getName();
        return cached != null ? cached : id.toString().substring(0, 8);
    }

    /** Description lisible de l'état d'écoute d'un admin. */
    String describeSpy(UUID admin) {
        SpyService.SpyState st = plugin.spy().get(admin);
        return switch (st.mode()) {
            case OFF -> "désactivée";
            case ALL -> "tout le serveur";
            case TARGET -> {
                Player t = st.target() == null ? null : Bukkit.getPlayer(st.target());
                yield "→ " + (t != null ? t.getName() : plugin.state().nameOf(st.target()) + " (hors ligne)");
            }
        };
    }

    /** Envoie tout de suite l'indicateur à un admin (après /ecoute), ou l'efface. */
    void refreshIndicatorNow(Player admin) {
        ChatSettings s = settings;
        if (s == null) {
            return;
        }
        UUID id = admin.getUniqueId();
        ActionBars.shared().release(id); // il vient de taper /ecoute : son état passe avant le reste
        if (!plugin.spy().isSpying(id)) {
            indicatorSent.remove(id);
            admin.sendActionBar(Component.empty());
        } else if (s.spy().indicator()) {
            Indicator ind = indicatorFor(admin, plugin.spy().get(id), currentSpeakers(), s);
            admin.sendActionBar(ind.text());
            indicatorSent.put(id, new IndicatorSent(ind.key(), System.currentTimeMillis()));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    @Override
    public void diagnose(Diagnostics d) {
        ChatSettings s = settings;
        if (s == null) {
            d.error("chat.yml non chargé");
            return;
        }
        d.ok("chat.yml chargé — proximité " + (s.proximity().enabled() ? ChatFormats.radiusText(s) + " blocs" : "DÉSACTIVÉE (chat classique)")
                + ", préfixe global « " + s.proximity().globalPrefix() + " »");
        InsultFilter f = filter;
        if (!s.filter().enabled()) {
            d.warn("Filtre d'insultes désactivé (filtre.actif: false)");
        } else if (f.isEmpty()) {
            d.warn("Filtre d'insultes actif mais liste vide");
        } else {
            d.ok("Filtre : " + TextUtil.count(f.size(), "mot ou expression", "mots ou expressions") + ", action « " + s.filter().action().name().toLowerCase(Locale.ROOT)
                    + " », messages privés " + (s.filter().privateMessages() ? "inclus" : "exclus"));
        }
        for (String w : configWarnings) {
            d.warn(w); // valeurs invalides de chat.yml (dont les entrées du filtre ignorées)
        }
        boolean running = task != null && !task.isCancelled();
        d.check(running, "Tâche de l'instantané des positions active", "Tâche de l'instantané ARRÊTÉE : le chat de proximité ne suit plus les joueurs");
        ChatSnapshot snap = snapshot;
        long age = System.currentTimeMillis() - snap.takenAt();
        int online = Bukkit.getOnlinePlayers().size();
        if (online > 0) {
            d.check(age < 2000 && snap.size() == online,
                    "Instantané à jour (" + TextUtil.count(snap.size(), "joueur", "joueurs") + ", il y a " + age + " ms)",
                    "Instantané figé ou incomplet (" + snap.size() + "/" + TextUtil.count(online, "joueur", "joueurs") + ", il y a " + age + " ms)");
        }
        d.ok("Message de transparence : " + TextUtil.count(s.transparency().lines().size(), "ligne", "lignes") + " à chaque connexion");
        List<String> spies = plugin.spy().spies().stream()
                .map(id -> {
                    Player p = Bukkit.getPlayer(id);
                    return (p != null ? p.getName() : plugin.state().nameOf(id) + " (hors ligne)") + " : " + describeSpy(id);
                })
                .collect(Collectors.toList());
        d.info("Admins en écoute : " + (spies.isEmpty() ? "aucun" : String.join(", ", spies)));
        if (voiceAvailable()) {
            d.ok("Vocal disponible : /ecoute couvre aussi le vocal (indicateur 🎙 actif)");
        } else {
            d.info("Vocal indisponible (module voice / Simple Voice Chat) : /ecoute ne couvre que le chat écrit");
        }
        Map<UUID, MuteService.Mute> mutes = plugin.mutes().all();
        long offline = mutes.keySet().stream().filter(id -> Bukkit.getPlayer(id) == null).count();
        d.info("Joueurs muets : " + mutes.size() + (offline > 0 ? " (dont " + offline + " hors ligne)" : "")
                + (mutes.isEmpty() ? "" : " — " + mutes.keySet().stream().map(this::nameOf).sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "))));
    }
}
