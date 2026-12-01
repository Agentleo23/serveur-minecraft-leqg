package fr.leqg.survie;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.event.EspaceChangeEvent;
import fr.leqg.social.ChatSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Module « survie » : ce qui habille la survie de LEQG sans rien changer aux règles de Minecraft. Tableau à droite de
 * l'écran (coordonnées, direction, biome, jour, joueurs en ligne ; {@code /hud} pour le masquer), en-tête et pied de la
 * liste des joueurs, accueil à la connexion, et pourcentage de dormeurs pour passer la nuit (survie.yml).
 *
 * <p>Tout ce qui dépend du monde (tableau, sommeil) ne concerne que les mondes de survie ({@link SurvivalWorlds}) :
 * un autre monde du serveur n'est jamais pris pour la survie. Thread principal uniquement.</p>
 */
public final class SurvieModule implements Module {

    /** Les équipes du tableau principal sont recopiées dans les tableaux des joueurs au plus une fois par seconde. */
    private static final long MIRROR_EVERY_MS = 1000;
    /** Un même problème n'est signalé qu'une fois par minute (console et /leqg diag). */
    private static final long PROBLEM_EVERY_MS = 60_000;

    private final LeqgPlugin plugin;
    private SurvieSettings settings = SurvieSettings.defaults();
    private SurvivalWorlds worlds = new SurvivalWorlds(List.of());
    private Component title = Component.empty();
    private List<String> configWarnings = List.of();
    private final Sidebars sidebars = new Sidebars();
    /** Joueurs qui ont masqué leur tableau (/hud) : gardé dans data.yml. */
    private final Set<UUID> hidden = new HashSet<>();
    /** La couleur de chacun sur la barre de repérage (et devant son nom dans Tab) : gardée dans data.yml. */
    private final CouleursRepere couleurs = new CouleursRepere();
    private final Map<String, Long> lastProblem = new HashMap<>();
    private Listener listener;
    private BukkitTask task;
    private int taskPeriod;
    private long lastMirror;
    private boolean enabled;
    /**
     * Crochet du Loup-Garou : pour un joueur de la partie, le nom à mettre dans la liste (Tab) à la place de
     * « ● Pseudo » (null = pas concerné, sa couleur s'applique).
     */
    private volatile java.util.function.@Nullable Function<Player, @Nullable Component> crochetNomListe;

    public SurvieModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "survie";
    }

    @Override
    public void load(ConfigurationSection data) {
        hidden.clear();
        for (String s : data.getStringList("tableau-masque")) {
            try {
                hidden.add(UUID.fromString(s.strip()));
            } catch (IllegalArgumentException ignored) {
                // identifiant abîmé : ignoré
            }
        }
        ConfigurationSection cs = data.getConfigurationSection("couleurs-repere");
        couleurs.lire(cs == null ? Map.of() : cs.getValues(false));
    }

    @Override
    public void save(ConfigurationSection data) {
        List<String> ids = new ArrayList<>();
        for (UUID id : hidden) {
            ids.add(id.toString());
        }
        ids.sort(null);
        data.set("tableau-masque", ids);
        data.set("couleurs-repere", null);
        data.createSection("couleurs-repere", couleurs.ecrire());
    }

    @Override
    public void enable() {
        try {
            loadSettings();
            enabled = true;
            listener = new SurvieListener();
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
            plugin.registerCommand("hud", "Afficher ou masquer le tableau à droite de l'écran", List.of(),
                    new HudCommand(plugin, this));
            plugin.registerCommand("couleur", "Qui est qui sur la barre de repérage (ou changer sa couleur)", List.of(),
                    new CouleurCommand(plugin, this));
            applySleep();
            startTask();
            refreshTabListSoon();
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    appliquerCouleur(p);
                }
            });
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
        try {
            sidebars.hideAll();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("[survie] Tableaux latéraux non retirés : " + e);
        }
        try {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playerListName(null);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().warning("[survie] Noms de la liste des joueurs non remis : " + e);
        }
    }

    @Override
    public void reload() {
        loadSettings();
        applySleep();
        if (!settings.sidebar().enabled()) {
            sidebars.hideAll();
        }
        sidebars.invalidate();
        startTask();
        refreshTabListSoon();
    }

    /** (Re)lit survie.yml. Un fichier abîmé garde des réglages jouables (ceux du plugin). */
    private void loadSettings() {
        List<String> warnings = new ArrayList<>();
        SurvieSettings s;
        try {
            s = SurvieSettings.from(plugin.loadModuleConfig("survie.yml"), warnings::add);
        } catch (RuntimeException e) {
            warnings.add("survie.yml illisible (" + e.getMessage() + ") : réglages par défaut");
            s = SurvieSettings.from(new MemoryConfiguration(), w -> { });
        }
        Component t;
        try {
            t = Msg.mm(s.sidebar().title());
        } catch (RuntimeException e) {
            warnings.add("survie.yml : tableau.titre illisible (" + e.getMessage() + ") : titre par défaut");
            t = Msg.mm(SurvieSettings.DEF_TITLE);
        }
        for (String w : warnings) {
            plugin.getLogger().warning("[survie] " + w);
        }
        this.configWarnings = List.copyOf(warnings);
        this.settings = s;
        this.worlds = new SurvivalWorlds(s.worlds());
        this.title = t;
    }

    /** Lance (ou relance, si la période a changé) la mise à jour des tableaux. */
    private void startTask() {
        int period = settings.sidebar().periodTicks();
        if (task != null && !task.isCancelled() && period == taskPeriod) {
            return;
        }
        if (task != null) {
            task.cancel();
        }
        taskPeriod = period;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, period);
    }

    // ════════════════════════════════════════════════════════════
    //  Tableau latéral
    // ════════════════════════════════════════════════════════════

    private void tick() {
        if (!settings.sidebar().enabled()) {
            return;
        }
        long day = currentDay();
        int online = Bukkit.getOnlinePlayers().size();
        for (Player p : Bukkit.getOnlinePlayers()) {
            updateBoard(p, day, online);
        }
        try {
            sidebars.mirrorDisplays(); // à chaque passage : la vie affichée dans la liste suit sans attendre
        } catch (RuntimeException e) {
            problem("affichages", "Scores de la liste des joueurs et du dessous des pseudos non recopiés", e);
        }
        long now = System.currentTimeMillis();
        if (now - lastMirror >= MIRROR_EVERY_MS) {
            lastMirror = now;
            try {
                sidebars.mirrorTeams();
            } catch (RuntimeException e) {
                problem("equipes", "Équipes non recopiées dans les tableaux des joueurs", e);
            }
        }
    }

    /** Numéro du jour du monde de survie principal (1 = le premier jour). */
    private long currentDay() {
        try {
            World w = worlds.dayWorld();
            return w == null ? 1 : SidebarView.dayNumber(w.getFullTime());
        } catch (RuntimeException e) {
            problem("jour", "Numéro du jour illisible", e);
            return 1;
        }
    }

    /** Met à jour (ou retire) le tableau d'un joueur. Ne lève jamais d'exception. */
    private void updateBoard(Player p, long day, int online) {
        try {
            if (!p.isOnline()) {
                return;
            }
            if (!wantsBoard(p)) {
                if (sidebars.has(p.getUniqueId())) {
                    sidebars.hide(p);
                }
                return;
            }
            Sidebars.Board b = sidebars.show(p, title);
            if (b == null) {
                return; // tableau d'un autre plugin : on ne le remplace pas
            }
            Location l = p.getLocation();
            World w = l.getWorld();
            if (w == null) {
                return;
            }
            int x = l.getBlockX();
            int y = l.getBlockY();
            int z = l.getBlockZ();
            int biomeY = Math.max(w.getMinHeight(), Math.min(w.getMaxHeight() - 1, y));
            String biome = biomeKey(w.getBiome(x, biomeY, z));
            Sidebars.render(b, new SidebarView.Snapshot(x, y, z, Directions.index(l.getYaw()), biome, day, online),
                    settings.sidebar().lines());
        } catch (RuntimeException e) {
            problem("tableau", "Tableau de " + p.getName() + " non mis à jour", e);
        }
    }

    private boolean wantsBoard(Player p) {
        return enabled && settings.sidebar().enabled() && !hidden.contains(p.getUniqueId()) && enSurvie(p)
                && worlds.contains(p.getWorld());
    }

    /**
     * Contrat « Espaces » : le tableau et la liste des joueurs de la survie ne sont que pour les joueurs en survie
     * (pas aux mini-jeux, pas en plein passage de l'un à l'autre).
     */
    private static boolean enSurvie(Player p) {
        return Espaces.of(p) == Espace.SURVIE && !Espaces.isInTransfer(p.getUniqueId());
    }

    /** Clé du biome (« minecraft:plains », « terralith:moonlight_grove »). */
    static String biomeKey(@Nullable Biome biome) {
        if (biome == null) {
            return "minecraft:inconnu";
        }
        return biome.key().asString();
    }

    // ════════════════════════════════════════════════════════════
    //  Liste des joueurs, accueil, sommeil
    // ════════════════════════════════════════════════════════════

    /** Envoie l'en-tête et le pied de la liste des joueurs à tous (ou les efface si la liste LEQG est désactivée). */
    void refreshTabList() {
        try {
            SurvieSettings.TabList t = settings.tabList();
            int online = Bukkit.getOnlinePlayers().size();
            String prefix = globalPrefix();
            Component header = t.enabled() ? tabText(t.header(), online, Bukkit.getMaxPlayers(), prefix) : Component.empty();
            Component footer = t.enabled() ? tabText(t.footer(), online, Bukkit.getMaxPlayers(), prefix) : Component.empty();
            if (t.enabled() && plugin.versionServeur() != null) {
                footer = plugin.versionServeur().sousLePied(footer); // « LEQG 2.3.1 · Minecraft 26.3 »
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (Espaces.of(p) == Espace.SURVIE) {
                    p.sendPlayerListHeaderAndFooter(header, footer); // aux mini-jeux, leur module écrit la sienne
                }
            }
        } catch (RuntimeException e) {
            problem("liste", "Liste des joueurs non mise à jour", e);
        }
    }

    /**
     * La liste des joueurs au tick suivant : au démarrage et à /leqg reload, le module chat (dont le pied montre le
     * préfixe global) n'est lancé ou relu qu'après le module survie.
     */
    private void refreshTabListSoon() {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (enabled) {
                refreshTabList();
            }
        });
    }

    /** Lignes de l'en-tête ou du pied, jointes par des retours à la ligne (logique pure, testée). */
    static Component tabText(List<String> lines, int online, int max, String prefix) {
        TagResolver r = TagResolver.resolver(Msg.p("en-ligne", online), Msg.p("max", max),
                Msg.p("joueurs", TextUtil.count(online, "joueur", "joueurs")), Msg.p("prefixe", prefix));
        List<Component> parts = new ArrayList<>();
        for (String l : lines) {
            parts.add(l == null || l.isBlank() ? Component.empty() : Msg.mm(l, r));
        }
        return Component.join(JoinConfiguration.newlines(), parts);
    }

    /** Accueil d'un joueur, quelques secondes après sa connexion (après le message de transparence du chat). */
    private void scheduleWelcome(Player p, boolean firstTime) {
        SurvieSettings.Welcome w = settings.welcome();
        if (!w.enabled()) {
            return;
        }
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player now = Bukkit.getPlayer(id);
            if (now == null || !enabled) {
                return;
            }
            SurvieSettings.Welcome cur = settings.welcome();
            if (!cur.enabled()) {
                return;
            }
            TagResolver r = welcomePlaceholders(now.getName());
            for (String line : firstTime ? cur.firstTime() : cur.back()) {
                if (line != null && !line.isBlank()) {
                    plugin.msg().raw(now, line, r);
                }
            }
        }, Math.max(1, w.delayTicks()));
    }

    /** Balises de l'accueil : le pseudo, le préfixe du chat global et la portée du chat de proximité. */
    private TagResolver welcomePlaceholders(String name) {
        ChatSettings cs = chatSettings();
        double radius = cs == null ? ChatSettings.DEFAULT_RADIUS : cs.proximity().radius();
        return TagResolver.resolver(Msg.p("joueur", name), Msg.p("prefixe", globalPrefix()), Msg.p("rayon", radiusText(radius)));
    }

    /** Réglages du chat en place, ou null si le module chat ne tourne pas. */
    private @Nullable ChatSettings chatSettings() {
        return plugin.isModuleActive("chat") ? plugin.chat().settings() : null;
    }

    /** Préfixe du chat global (chat.yml) tel qu'on le montre aux joueurs (balise {@code <prefixe>}). */
    private String globalPrefix() {
        ChatSettings cs = chatSettings();
        return cs == null ? "!" : prefixText(cs.proximity().globalPrefix());
    }

    /** « ! » reste « ! » ; sans préfixe global dans chat.yml, on parle à tous avec « /g » (logique pure, testée). */
    static String prefixText(@Nullable String prefix) {
        return prefix == null || prefix.isEmpty() ? "/g" : prefix;
    }

    /** « 48 », « 32,5 » (logique pure, testée). */
    static String radiusText(double radius) {
        return radius == Math.rint(radius) ? String.valueOf((long) radius)
                : String.format(Locale.FRANCE, "%.1f", radius);
    }

    /** Pose le pourcentage de dormeurs de survie.yml sur les mondes de survie (s'il a changé). */
    private void applySleep() {
        if (settings.sleepPercentage() < 0) {
            return; // « -1 » : on laisse la valeur du monde
        }
        for (World w : worlds.loaded()) {
            applySleep(w);
        }
    }

    private void applySleep(World w) {
        int wanted = settings.sleepPercentage();
        if (wanted < 0) {
            return;
        }
        try {
            Integer before = w.getGameRuleValue(GameRules.PLAYERS_SLEEPING_PERCENTAGE);
            if (before != null && before == wanted) {
                return;
            }
            w.setGameRule(GameRules.PLAYERS_SLEEPING_PERCENTAGE, wanted);
            plugin.getLogger().info(sleepRuleLine(w.getName(), before, wanted));
        } catch (RuntimeException e) {
            problem("sommeil:" + w.getName(), "Pourcentage de dormeurs non posé sur " + w.getName(), e);
        }
    }

    /** Ligne de la console quand le pourcentage de dormeurs d'un monde change (logique pure, testée). */
    static String sleepRuleLine(String world, @Nullable Integer before, int wanted) {
        return "Sommeil : " + wanted + " % des joueurs de " + world + " doivent dormir pour passer la nuit (gamerule"
                + " players_sleeping_percentage " + (before == null ? "" : before + " → ") + wanted
                + ", réglage sommeil.pourcentage de survie.yml).";
    }

    // ════════════════════════════════════════════════════════════
    //  /hud et accès pour les autres modules
    // ════════════════════════════════════════════════════════════

    public SurvieSettings settings() {
        return settings;
    }

    /** true si ce monde est un monde de survie (tableau, sommeil). */
    public boolean isSurvivalWorld(@Nullable World world) {
        return worlds.contains(world);
    }

    boolean isSurvivalWorld(Player p) {
        return worlds.contains(p.getWorld());
    }

    boolean isHidden(UUID id) {
        return hidden.contains(id);
    }

    /** /hud : le joueur masque (ou affiche) son tableau ; le choix est gardé dans data.yml. */
    void setHidden(Player p, boolean hide) {
        boolean changed = hide ? hidden.add(p.getUniqueId()) : hidden.remove(p.getUniqueId());
        if (changed) {
            plugin.state().markDirty();
        }
        updateBoard(p, currentDay(), Bukkit.getOnlinePlayers().size());
    }

    // ════════════════════════════════════════════════════════════
    //  Couleurs de la barre de repérage
    // ════════════════════════════════════════════════════════════

    /**
     * Donne au joueur sa couleur : son point sur la barre de repérage des autres ({@code /waypoint}, gardé par
     * Minecraft dans les données du joueur) et, en survie, « ● Pseudo » à cette couleur dans la liste (Tab). Aux
     * mini-jeux, son nom redevient normal dans la liste (les couleurs des équipes des jeux s'y affichent).
     */
    void appliquerCouleur(Player p) {
        if (!enabled || !p.isOnline()) {
            return;
        }
        try {
            java.util.function.Function<Player, Component> crochet = crochetNomListe;
            Component special = crochet == null || !enSurvie(p) ? null : crochet.apply(p);
            if (special != null) {
                // pendant une partie de Loup-Garou : pas de « ● Pseudo » (la couleur trahirait qui est qui)
                p.playerListName(special);
                return;
            }
            boolean nouvelle = !couleurs.connait(p.getUniqueId());
            CouleursRepere.Couleur c = couleurs.de(p.getUniqueId());
            if (nouvelle) {
                plugin.state().markDirty();
            }
            if (enSurvie(p)) {
                p.playerListName(CouleursRepere.nomDansLaListe(p.getName(), c));
            } else {
                p.playerListName(null);
            }
            // sans réponse dans la console à chaque connexion (« Waypoint color is now … ») ; false si refusée
            if (!Bukkit.dispatchCommand(Bukkit.createCommandSender(r -> { }), CouleursRepere.commande(p.getUniqueId(), c))) {
                problem("couleur", "Couleur de " + p.getName() + " sur la barre de repérage refusée par /waypoint", null);
            }
        } catch (RuntimeException e) {
            problem("couleur", "Couleur de " + p.getName() + " sur la barre de repérage non appliquée", e);
        }
    }

    /** Pose (ou retire, avec null) le crochet du Loup-Garou sur le nom dans la liste (Tab). */
    public void crochetNomListe(java.util.function.@Nullable Function<Player, @Nullable Component> crochet) {
        this.crochetNomListe = crochet;
    }

    /** Réapplique tout de suite le nom dans la liste et la couleur sur la barre de repérage d'un joueur. */
    public void rafraichirCouleur(Player p) {
        appliquerCouleur(p);
    }

    /**
     * Recopie tout de suite les équipes du tableau principal dans le tableau de chaque joueur (sans attendre le
     * passage régulier) : utilisé par le Loup-Garou pour cacher (puis rendre) les pseudos au-dessus des têtes.
     */
    public void recopierEquipesMaintenant() {
        if (!enabled) {
            return;
        }
        try {
            sidebars.mirrorTeams();
        } catch (RuntimeException e) {
            problem("equipes", "Équipes non recopiées dans les tableaux des joueurs", e);
        }
    }

    /** /couleur : qui a quelle couleur, parmi les joueurs connectés (texte MiniMessage). */
    String legendeCouleurs(@Nullable Player moi) {
        List<String> lignes = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            CouleursRepere.Couleur c = couleurs.de(p.getUniqueId());
            lignes.add(legendeLigne(p.getName(), c, moi != null && moi.getUniqueId().equals(p.getUniqueId())));
        }
        return legende(lignes);
    }

    /** « ● Pseudo — vert (toi) » (logique pure, testée). */
    static String legendeLigne(String pseudo, CouleursRepere.Couleur c, boolean toi) {
        String col = "#" + c.hex();
        return "<" + col + ">● " + Msg.mini().escapeTags(pseudo) + "</" + col + "> <gray>— " + c.nom() + (toi ? " (toi)" : "") + "</gray>";
    }

    /** L'en-tête et les lignes de /couleur (logique pure, testée). */
    static String legende(List<String> lignes) {
        StringBuilder sb = new StringBuilder("<gray>Les couleurs sur la barre de repérage (au-dessus de la barre"
                + " d'expérience) :</gray>");
        for (String l : lignes) {
            sb.append("\n ").append(l);
        }
        sb.append("\n<dark_gray>/couleur <couleur> pour changer la tienne : ").append(String.join(", ",
                CouleursRepere.noms())).append(".</dark_gray>");
        return sb.toString();
    }

    /** /couleur <couleur> : la réponse (texte MiniMessage). */
    String changerCouleur(Player p, String nom) {
        Integer i = CouleursRepere.index(nom);
        if (i == null) {
            return "<red>Couleur inconnue :</red> <white>" + Msg.mini().escapeTags(nom) + "</white><gray>. Au choix : "
                    + String.join(", ", CouleursRepere.noms()) + ".";
        }
        CouleursRepere.Couleur voulue = CouleursRepere.PALETTE.get(i);
        UUID autre = couleurs.proprietaire(voulue, p.getUniqueId());
        if (autre != null) {
            String qui = Bukkit.getOfflinePlayer(autre).getName();
            return "<red>Le " + voulue.nom() + " est déjà pris" + (qui == null ? "" : " par " + Msg.mini().escapeTags(qui))
                    + ".</red> <gray>/couleur pour voir les couleurs de chacun.";
        }
        couleurs.changer(p.getUniqueId(), voulue.nom());
        plugin.state().markDirty();
        appliquerCouleur(p);
        String col = "#" + voulue.hex();
        return "<green>✔ Ta couleur est maintenant le <" + col + ">● " + voulue.nom() + "</" + col + ">.</green>"
                + " <gray>Les autres te voient de cette couleur sur leur barre de repérage et dans la liste (Tab).";
    }

    /** Lignes de {@code leqg info} : mondes de survie, point d'apparition, sommeil, tableaux (texte MiniMessage). */
    public List<Component> infoLines() {
        List<Component> out = new ArrayList<>();
        List<String> names = worlds.loaded().stream().map(World::getName).toList();
        String spawn = "inconnu";
        if (!Bukkit.getWorlds().isEmpty()) {
            World main = Bukkit.getWorlds().getFirst();
            Location s = main.getSpawnLocation();
            spawn = main.getName() + " " + s.getBlockX() + " " + s.getBlockY() + " " + s.getBlockZ();
        }
        out.add(Msg.mm(" <gray>Mondes de survie :</gray> <white><m></white> <dark_gray>|</dark_gray> <gray>Spawn :</gray>"
                + " <white><s></white>", Msg.p("m", names.isEmpty() ? "aucun" : String.join(", ", names)), Msg.p("s", spawn)));
        int pct = settings.sleepPercentage();
        out.add(Msg.mm(" <gray>Sommeil :</gray> <white><p></white> <dark_gray>|</dark_gray> <gray>Tableau :</gray>"
                        + " <white><t></white>", Msg.p("p", pct < 0 ? "réglage du monde" : pct + " % des joueurs pour passer la nuit"),
                Msg.p("t", boardsText(settings.sidebar().enabled(), sidebars.size(), hidden.size()))));
        return out;
    }

    /** « 2 joueurs le voient, 1 l'a masqué » (logique pure, testée). */
    static String boardsText(boolean enabled, int shown, int hiddenCount) {
        if (!enabled) {
            return "désactivé (survie.yml)";
        }
        return (shown >= 2 ? shown + " joueurs le voient" : shown + " joueur le voit") + ", "
                + (hiddenCount >= 2 ? hiddenCount + " l'ont masqué" : hiddenCount + " l'a masqué");
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    @Override
    public void diagnose(Diagnostics d) {
        SurvieSettings s = settings;
        List<World> loaded = worlds.loaded();
        String names = String.join(", ", loaded.stream().map(World::getName).toList());
        if (loaded.isEmpty()) {
            d.error("Aucun monde de survie chargé" + (worlds.automatic() ? "" : " : vérifie « mondes » dans survie.yml")
                    + " (mondes du serveur : " + allWorldNames() + ")");
        } else {
            d.ok("Mondes de survie : " + names + (worlds.automatic()
                    ? " (automatique : le monde principal, son Nether et son End)" : " (survie.yml)"));
        }
        for (String m : worlds.missing()) {
            d.warn("Monde « " + m + " » de survie.yml introuvable (mondes du serveur : " + allWorldNames() + ")");
        }
        if (!s.sidebar().enabled()) {
            d.info("Tableau à droite désactivé (survie.yml, tableau.actif)");
        } else {
            d.check(task != null && !task.isCancelled(), sidebarDiagText(s.sidebar().periodTicks(),
                            s.sidebar().lines().size(), sidebars.size(), hidden.size()),
                    "La mise à jour du tableau à droite est arrêtée : redémarre le serveur");
            try {
                Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
                Set<String> right = new LinkedHashSet<>();
                for (DisplaySlot slot : DisplaySlot.values()) {
                    Objective o = main.getObjective(slot);
                    if (o != null && !Sidebars.MIRRORED_SLOTS.contains(slot)) {
                        right.add(o.getName()); // à droite de l'écran, pour tous ou pour une couleur d'équipe
                    }
                }
                displaysDiag(d, objectiveName(main, DisplaySlot.PLAYER_LIST), objectiveName(main, DisplaySlot.BELOW_NAME),
                        List.copyOf(right));
            } catch (RuntimeException e) {
                d.warn("Affichages du tableau principal (/scoreboard) illisibles : " + e.getMessage());
            }
        }
        if (s.tabList().enabled()) {
            d.ok("Liste des joueurs : en-tête et pied LEQG, mis à jour à chaque arrivée et départ");
        } else {
            d.info("Liste des joueurs : en-tête et pied désactivés (survie.yml)");
        }
        if (s.welcome().enabled()) {
            d.ok(welcomeDiagText(s.welcome().firstTime().size(), s.welcome().back().size(), s.welcome().delayTicks()));
        } else {
            d.info("Accueil désactivé (survie.yml)");
        }
        sleepDiag(d, s.sleepPercentage(), loaded);
        for (String w : configWarnings) {
            d.warn(w);
        }
    }

    private static void sleepDiag(Diagnostics d, int wanted, List<World> loaded) {
        if (wanted < 0) {
            d.info("Sommeil : réglage du monde gardé (sommeil.pourcentage = -1 dans survie.yml)");
            return;
        }
        List<String> values = new ArrayList<>();
        List<String> wrong = new ArrayList<>();
        for (World w : loaded) {
            Integer v = w.getGameRuleValue(GameRules.PLAYERS_SLEEPING_PERCENTAGE);
            values.add(w.getName() + " " + v);
            if (v == null || v != wanted) {
                wrong.add(w.getName() + " : " + v);
            }
        }
        if (wrong.isEmpty()) {
            d.ok("Sommeil : " + wanted + " % des joueurs pour passer la nuit (players_sleeping_percentage : "
                    + String.join(", ", values) + ")");
        } else {
            d.warn("Sommeil : players_sleeping_percentage vaut " + String.join(", ", wrong) + " au lieu de " + wanted
                    + " (changé par /gamerule ?) : /leqg reload le remet à " + wanted);
        }
    }

    /** « Tableau à droite : mis à jour tous les 5 ticks, 9 lignes — … (/hud) » (logique pure, testée). */
    static String sidebarDiagText(int periodTicks, int lines, int shown, int hiddenCount) {
        return "Tableau à droite : mis à jour tous les " + TextUtil.count(periodTicks, "tick", "ticks") + ", "
                + TextUtil.count(lines, "ligne", "lignes") + " — " + boardsText(true, shown, hiddenCount) + " (/hud)";
    }

    /** « Accueil : première venue (3 lignes) et retour (1 ligne), 70 ticks après la connexion » (logique pure, testée). */
    static String welcomeDiagText(int firstLines, int backLines, int delayTicks) {
        return "Accueil : première venue (" + TextUtil.count(firstLines, "ligne", "lignes") + ") et retour ("
                + TextUtil.count(backLines, "ligne", "lignes") + "), " + TextUtil.count(delayTicks, "tick", "ticks")
                + " après la connexion";
    }

    private static @Nullable String objectiveName(Scoreboard main, DisplaySlot slot) {
        Objective o = main.getObjective(slot);
        return o == null ? null : o.getName();
    }

    /**
     * Ce que le tableau principal affiche (/scoreboard … setdisplay) face aux tableaux LEQG : la liste des joueurs
     * ({@code list}) et le dessous des pseudos ({@code belowName}) sont recopiés ; à droite de l'écran ({@code right} :
     * objectifs de « sidebar » et de « sidebar.team.<couleur> »), le tableau LEQG passe devant (logique pure, testée).
     */
    static void displaysDiag(Diagnostics d, @Nullable String list, @Nullable String belowName, List<String> right) {
        List<String> copied = new ArrayList<>();
        if (list != null) {
            copied.add("liste des joueurs (« " + list + " »)");
        }
        if (belowName != null) {
            copied.add("sous les pseudos (« " + belowName + " »)");
        }
        if (!copied.isEmpty()) {
            d.ok("Affichages de /scoreboard recopiés dans les tableaux LEQG : " + String.join(" et ", copied));
        }
        if (!right.isEmpty()) {
            int n = right.size();
            d.info("Le tableau LEQG cache " + TextUtil.plural(n, "l'objectif", "les objectifs") + " "
                    + String.join(", ", right.stream().map(o -> "« " + o + " »").toList()) + " "
                    + TextUtil.plural(n, "affiché", "affichés") + " à droite par /scoreboard : un joueur "
                    + TextUtil.plural(n, "le", "les") + " revoit en masquant le tableau LEQG (/hud), tout le monde avec"
                    + " tableau.actif: false (survie.yml)");
        }
    }

    private static String allWorldNames() {
        return String.join(", ", Bukkit.getWorlds().stream().map(World::getName).toList());
    }

    /** Signale un problème au plus une fois par minute pour une même cause (console + /leqg diag survie). */
    private void problem(String key, String text, @Nullable RuntimeException e) {
        long now = System.currentTimeMillis();
        Long last = lastProblem.get(key);
        if (last != null && now - last < PROBLEM_EVERY_MS) {
            return;
        }
        lastProblem.put(key, now);
        if (e == null) {
            plugin.debug().problem(id(), text);
        } else {
            plugin.debug().problem(id(), text, e);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Événements
    // ════════════════════════════════════════════════════════════

    private final class SurvieListener implements Listener {

        @EventHandler(priority = EventPriority.MONITOR)
        public void onJoin(PlayerJoinEvent event) {
            Player p = event.getPlayer();
            boolean firstTime = !p.hasPlayedBefore();
            scheduleWelcome(p, firstTime);
            UUID id = p.getUniqueId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!enabled) {
                    return;
                }
                refreshTabList();
                Player now = Bukkit.getPlayer(id);
                if (now != null) {
                    appliquerCouleur(now);
                    updateBoard(now, currentDay(), Bukkit.getOnlinePlayers().size());
                }
            });
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onQuit(PlayerQuitEvent event) {
            sidebars.forget(event.getPlayer().getUniqueId());
            // au tick suivant, le joueur n'est plus compté parmi les connectés
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (enabled) {
                    refreshTabList();
                }
            });
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onWorldChange(PlayerChangedWorldEvent event) {
            UUID id = event.getPlayer().getUniqueId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player now = Bukkit.getPlayer(id);
                if (now != null && enabled) {
                    updateBoard(now, currentDay(), Bukkit.getOnlinePlayers().size());
                }
            });
        }

        /** Retour des mini-jeux : le tableau et la liste reviennent tout de suite ; départ : le tableau s'en va. */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onEspace(EspaceChangeEvent event) {
            Player p = event.getPlayer();
            if (event.to() == Espace.MINIJEUX) {
                if (sidebars.has(p.getUniqueId())) {
                    sidebars.hide(p);
                }
                p.playerListName(null); // aux mini-jeux : le nom normal (les couleurs des équipes des jeux)
                return;
            }
            UUID id = p.getUniqueId();
            // au tick suivant : le passage est fini (drapeau « en passage » retiré quelques ticks plus tard)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player now = Bukkit.getPlayer(id);
                if (now != null && enabled) {
                    refreshTabList();
                    appliquerCouleur(now);
                    updateBoard(now, currentDay(), Bukkit.getOnlinePlayers().size());
                }
            }, 6L);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onWorldLoad(WorldLoadEvent event) {
            if (worlds.contains(event.getWorld())) {
                applySleep(event.getWorld());
            }
        }
    }
}
