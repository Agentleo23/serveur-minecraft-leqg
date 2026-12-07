package fr.leqg.core.command;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.ConfigFiles;
import fr.leqg.core.ConfigUpdates;
import fr.leqg.core.Debug;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.PackInfo;
import fr.leqg.core.Profiler;
import fr.leqg.core.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * Outils de diagnostic pour l'admin :
 * <ul>
 *   <li>{@code /leqg diag [module|fichier]} — bilan de santé complet (serveur, plugins, mondes, partie,
 *       sauvegarde, chaque module) ; {@code fichier} l'écrit aussi dans plugins/LEQG/diagnostics/.</li>
 *   <li>{@code /leqg debug [module|all] [on|off]} — journal détaillé d'un module (console + toi en jeu).</li>
 * </ul>
 */
public final class DiagSubcommands {

    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    /** « leqg diag perf dernier » : relire le dernier profil (depuis RCON, qui ne voit pas la console). */
    private static final java.util.Set<String> LAST_PERF_WORDS = java.util.Set.of("dernier", "resultat", "résultat", "last");
    /** Sections de « leqg diag » en plus des modules (« file » = ancien nom de « fichier »). */
    static final List<String> SECTIONS = List.of("serveur", "partie", "coffres", "config", "fichier", "perf");
    /**
     * Fichiers de configuration de l'ancienne édition « La Brume » : s'ils traînent encore dans plugins/LEQG (mise à
     * jour d'un serveur existant), ils ne sont plus lus ; {@code leqg diag config} le dit, sans les toucher.
     */
    static final List<String> LEGACY_FILES = List.of("brume.yml", "chapitres.yml", "coffres.yml", "evenements.yml",
            "marchand.yml", "pnj.yml", "quetes.yml");
    /** Dernier profil terminé (thread principal), null avant le premier. */
    private static volatile List<String> lastPerf;
    private static volatile String lastPerfAt = "";

    private DiagSubcommands() {
    }

    public static void registerAll(LeqgPlugin plugin, AdminCommand admin) {
        admin.register(new Subcommand("diag", "[module|serveur|partie|coffres|config|fichier|perf [secondes|dernier]]",
                "Bilan de santé complet du serveur et des modules (perf : qui occupe le serveur ?)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                String only = args.length >= 1 ? args[0].toLowerCase(Locale.ROOT) : null;
                if ("perf".equals(only)) {
                    profile(plugin, sender, args);
                    return;
                }
                List<String> moduleIds = plugin.modules().stream().map(Module::id).toList();
                if (!isKnownSection(only, moduleIds)) {
                    // une faute de frappe ne doit pas afficher « Tout est en ordre » sans rien avoir vérifié
                    plugin.msg().send(sender, unknownSection(moduleIds), Msg.p("s", args[0]));
                    return;
                }
                boolean toFile = "fichier".equals(only) || "file".equals(only);
                if (toFile) {
                    only = null;
                }
                List<Diagnostics.Line> report = buildReport(plugin, only);
                for (Diagnostics.Line line : report) {
                    Msg.deliver(sender, Msg.mm(format(line), Msg.p("t", line.text())));
                }
                long warns = report.stream().filter(l -> l.level() == Diagnostics.Level.WARN).count();
                long errors = report.stream().filter(l -> l.level() == Diagnostics.Level.ERROR).count();
                plugin.msg().send(sender, errors > 0
                                ? "<red><e></red>, <yellow><w></yellow>."
                                : warns > 0 ? "<yellow><w></yellow>, aucune erreur."
                                : "<green>Tout est en ordre ✔</green>",
                        Msg.p("e", count(errors, "erreur")), Msg.p("w", count(warns, "avertissement")));
                if (toFile) {
                    File out = writeReport(plugin, report);
                    if (out != null) {
                        plugin.msg().send(sender, "<gray>Rapport écrit dans <white>plugins/<f></white> (à envoyer pour obtenir de l'aide).",
                                Msg.p("f", plugin.getDataFolder().getName() + "/diagnostics/" + out.getName()));
                    } else {
                        plugin.msg().send(sender, "<red>Impossible d'écrire le rapport (voir la console).");
                    }
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                if (args.length == 2 && args[0].equalsIgnoreCase("perf")) {
                    return LeqgCommand.filter(List.of("10", "30", "dernier"), args);
                }
                if (args.length > 1) {
                    return List.of();
                }
                List<String> opts = new ArrayList<>(SECTIONS);
                plugin.modules().forEach(m -> opts.add(m.id()));
                return LeqgCommand.filter(opts, args);
            }
        });

        admin.register(new Subcommand("debug", "[module|all] [on|off]", "Journal détaillé d'un module (console + en jeu)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                Debug debug = plugin.debug();
                if (args.length == 0) {
                    plugin.msg().send(sender, "<gray>Débogage actif : <white><m></white>. Usage : <yellow>/leqg debug \\<module|all> \\<on|off></yellow>"
                                    + " <dark_gray>(modules : <l>)",
                            Msg.p("m", debug.enabledModules().isEmpty() ? "aucun" : String.join(", ", debug.enabledModules())),
                            Msg.p("l", plugin.modules().stream().map(Module::id).collect(Collectors.joining(", "))));
                    return;
                }
                String module = args[0].toLowerCase(Locale.ROOT);
                if (!module.equals("all") && plugin.modules().stream().noneMatch(m -> m.id().equals(module))) {
                    plugin.msg().send(sender, "<red>Module inconnu : <white><m>", Msg.p("m", module));
                    return;
                }
                boolean on = args.length < 2 ? !debug.isEnabled(module) : args[1].equalsIgnoreCase("on");
                debug.setEnabled(module, on);
                if (sender instanceof Player p) {
                    // on suit le débogage en jeu tant qu'au moins un module est actif
                    debug.setWatching(p.getUniqueId(), !debug.enabledModules().isEmpty());
                }
                plugin.msg().send(sender, on
                                ? "<yellow>Débogage <white><m></white> activé</yellow> <dark_gray>(messages dans la console"
                                + (sender instanceof Player ? " et ici" : "") + ")"
                                : "<green>Débogage <white><m></white> désactivé.",
                        Msg.p("m", module));
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                if (args.length <= 1) {
                    List<String> opts = new ArrayList<>(List.of("all"));
                    plugin.modules().forEach(m -> opts.add(m.id()));
                    return LeqgCommand.filter(opts, args);
                }
                return args.length == 2 ? LeqgCommand.filter(List.of("on", "off"), args) : List.of();
            }
        });
    }

    /** /leqg diag perf [secondes] : échantillonne le thread principal et dit quelle part revient à LEQG (et à quoi). */
    private static void profile(LeqgPlugin plugin, CommandSender sender, String[] args) {
        int seconds = 10;
        if (args.length >= 2 && LAST_PERF_WORDS.contains(args[1].toLowerCase(Locale.ROOT))) {
            List<String> last = lastPerf;
            long left = Profiler.remainingMillis(System.currentTimeMillis());
            if (left >= 0) {
                plugin.msg().send(sender, "<yellow>Un profil est en cours : son résultat sera prêt dans <white><s> s</white>.</yellow>"
                        + " <gray>Retape alors <white>leqg diag perf dernier</white>.", Msg.p("s", Profiler.waitSeconds(left)));
                if (last == null) {
                    return;
                }
                plugin.msg().send(sender, "<gray>En attendant, voici le profil précédent (<white><h></white>) :",
                        Msg.p("h", lastPerfAt));
            } else if (last == null) {
                plugin.msg().send(sender, "<gray>Aucun profil depuis le démarrage : lance <white>leqg diag perf 10</white>"
                        + " puis relis-le avec <white>leqg diag perf dernier</white>.");
                return;
            } else {
                plugin.msg().send(sender, "<gray>Dernier profil (<white><h></white>) :", Msg.p("h", lastPerfAt));
            }
            for (String l : last) {
                plugin.msg().raw(sender, "<gray><t>", Msg.p("t", l));
            }
            return;
        }
        if (args.length >= 2) {
            try {
                seconds = Math.max(3, Math.min(60, Integer.parseInt(args[1])));
            } catch (NumberFormatException e) {
                plugin.msg().send(sender, "<red>Durée invalide : <white><v></white> (en secondes, 3 à 60 ; ou <white>dernier</white>"
                        + " pour relire le dernier profil).", Msg.p("v", args[1]));
                return;
            }
        }
        java.util.UUID player = sender instanceof Player p ? p.getUniqueId() : null;
        boolean started = Profiler.start(Thread.currentThread(), seconds, report -> {
            if (!plugin.isEnabled()) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                List<String> lines = new ArrayList<>();
                double[] tps = Bukkit.getTPS();
                lines.add(String.format(Locale.ROOT, "Profil du thread principal : %s — occupé %.0f %% du temps,"
                                + " dont LEQG %.1f %% (TPS %.1f, %.1f ms/tick)", count(report.samples(), "relevé"), report.busyPercent(),
                        report.leqgPercent(), tps.length > 0 ? Math.min(20, tps[0]) : 20, Bukkit.getAverageTickTime()));
                if (report.leqg() > 0) {
                    lines.add("Points d'entrée LEQG (écouteur, tâche...) :");
                    report.entries().forEach(e -> lines.add("  " + Profiler.line(e, report.samples())));
                    lines.add("Méthodes LEQG où le temps passe :");
                    report.inner().forEach(e -> lines.add("  " + Profiler.line(e, report.samples())));
                }
                lines.add(report.leqgPercent() < 5 ? "→ LEQG pèse peu : si ça rame, chercher ailleurs (mondes, entités, CPU)."
                        : "→ LEQG pèse lourd : envoyer ce rapport (console) aux développeurs.");
                for (String l : lines) {
                    plugin.getLogger().info("[perf] " + l);
                }
                lastPerf = List.copyOf(lines);
                lastPerfAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                Player p = player == null ? null : Bukkit.getPlayer(player);
                if (p != null) {
                    for (String l : lines) {
                        p.sendMessage(Msg.mm("<gray><t>", Msg.p("t", l)));
                    }
                }
            });
        });
        if (!started) {
            plugin.msg().send(sender, "<yellow>Un profil est déjà en cours : son résultat sera prêt dans <white><s> s</white>"
                            + " <gray>(<white>leqg diag perf dernier</white> pour le lire).",
                    Msg.p("s", Profiler.waitSeconds(Profiler.remainingMillis(System.currentTimeMillis()))));
            return;
        }
        if (player != null) {
            plugin.msg().send(sender, "<gray>Profil du thread principal pendant <white><s> s</white>… Le résultat arrivera"
                    + " ici et dans la console.", Msg.p("s", seconds));
        } else {
            // RCON (rcon-cli) ne reçoit que la réponse immédiate : le résultat se relit ensuite
            plugin.msg().send(sender, "<gray>Profil du thread principal pendant <white><s> s</white>… Le résultat sera écrit"
                    + " dans la console du serveur ; dans <white><s> s</white>, tape <white>leqg diag perf dernier</white>"
                    + " pour le lire ici.", Msg.p("s", seconds));
        }
    }

    /** Une ligne de diagnostic en MiniMessage (balise <t> = le texte). */
    public static String format(Diagnostics.Line line) {
        return switch (line.level()) {
            case OK -> " <green>✔</green> <white><t>";
            case INFO -> line.text().startsWith("══") ? "<gold><bold><t>" : " <gray>ℹ <t>";
            case WARN -> " <yellow>⚠ <t>";
            case ERROR -> " <red>✘ <t>";
        };
    }

    /** Construit le rapport (thread principal). {@code only} = section/module à afficher seul, null = tout. */
    static List<Diagnostics.Line> buildReport(LeqgPlugin plugin, String only) {
        Diagnostics d = new Diagnostics();
        if (only == null || only.equals("serveur")) {
            server(plugin, d);
        }
        if (only == null || only.equals("partie")) {
            game(plugin, d);
        }
        if ((only == null || only.equals("coffres")) && plugin.espaces() != null) {
            try {
                plugin.espaces().diagnose(d); // même en mode sécurité : les coffres de survie des mini-jeux
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Diagnostic des coffres de survie", t);
                d.error("Le diagnostic des coffres a planté : " + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
        if (only == null || only.equals("config")) {
            config(plugin, d);
        }
        for (Module module : plugin.modules()) {
            if (only != null && !only.equals(module.id())) {
                continue;
            }
            d.info("══ Module " + module.id() + " ══");
            if (!plugin.isModuleActive(module.id())) {
                String err = plugin.moduleError(module.id());
                d.error("Module NON démarré" + (err != null ? " : " + err : "") + " (voir la console au démarrage)");
            } else {
                d.ok("Module démarré");
                try {
                    module.diagnose(d);
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "diagnose() du module " + module.id() + " a échoué", t);
                    d.error("Le diagnostic a planté : " + t.getClass().getSimpleName() + ": " + t.getMessage());
                }
            }
            for (Debug.Problem p : plugin.debug().problems(module.id())) {
                d.warn("[" + p.time() + "] " + p.text());
            }
        }
        if (only == null && !plugin.debug().enabledModules().isEmpty()) {
            d.info("Débogage actif : " + String.join(", ", plugin.debug().enabledModules()));
        }
        return d.lines();
    }

    private static void server(LeqgPlugin plugin, Diagnostics d) {
        d.info("══ Serveur ══");
        d.info("Minecraft " + Bukkit.getMinecraftVersion() + " — " + Bukkit.getName() + " " + Bukkit.getVersion());
        d.info("Java " + System.getProperty("java.version") + " — plugin LEQG " + plugin.getPluginMeta().getVersion()
                + " (" + CoreSubcommands.EDITION + ")");
        d.info("Pack serveur : " + PackInfo.describe(plugin));
        if (!fr.leqg.core.JarEnMemoire.charge()) {
            d.warn("LEQG.jar n'a pas été lu en entier au démarrage (voir la console) : ne le remplace que serveur arrêté");
        }
        for (String nouveauJar : plugin.lignesNouveauJar()) {
            d.info(nouveauJar);
        }
        if (plugin.majAuto() != null) {
            try {
                Diagnostics.Line l = plugin.majAuto().ligneDiag();
                switch (l.level()) {
                    case OK -> d.ok(l.text());
                    case INFO -> d.info(l.text());
                    case WARN -> d.warn(l.text());
                    case ERROR -> d.error(l.text());
                }
            } catch (Throwable t) {
                d.error("Mise à jour automatique : le diagnostic a planté : " + t.getClass().getSimpleName());
            }
        }
        if (plugin.discord() != null) {
            try {
                Diagnostics.Line l = plugin.discord().resume();
                switch (l.level()) {
                    case OK -> d.ok(l.text());
                    case INFO -> d.info(l.text());
                    case WARN -> d.warn(l.text());
                    case ERROR -> d.error(l.text());
                }
            } catch (Throwable t) {
                d.error("Discord : le diagnostic a planté : " + t.getClass().getSimpleName());
            }
        }
        if (plugin.countdown() != null && plugin.countdown().end() == fr.leqg.core.admin.RestartCountdown.End.ARRET) {
            d.info("Fin de leqg redemarrer : arrêt (config.yml, redemarrage.fin: arret). Minestrator relance tout seul"
                    + " un serveur arrêté par le plugin : mets fin: redemarrage pour que les annonces disent"
                    + " « Redémarrage » (puis leqg reload).");
        }
        double[] tps = Bukkit.getTPS();
        double tps1 = tps.length > 0 ? Math.min(20.0, tps[0]) : 20.0;
        double tps5 = tps.length > 1 ? Math.min(20.0, tps[1]) : tps1;
        double tps15 = tps.length > 2 ? Math.min(20.0, tps[2]) : tps5;
        double mspt = Bukkit.getAverageTickTime();
        long[] ticks = Bukkit.getTickTimes();
        long maxNs = 0;
        int over50 = 0;
        for (long t : ticks) {
            maxNs = Math.max(maxNs, t);
            if (t > 50_000_000L) {
                over50++;
            }
        }
        String perf = String.format(Locale.ROOT, "TPS %.1f (1 min) / %.1f (5 min) / %.1f (15 min) — %.1f ms/tick en moyenne,"
                + " pire tick récent %.0f ms (%s > 50 ms sur les %d derniers)", tps1, tps5, tps15, mspt,
                maxNs / 1e6, count(over50, "tick"), ticks.length);
        if (tps1 >= 18.5) {
            d.ok(perf);
        } else if (tps1 >= 15) {
            d.warn(perf + " — le serveur rame un peu (manque de CPU ?)");
        } else {
            d.error(perf + " — le serveur rame fortement");
        }
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long max = rt.maxMemory() / (1024 * 1024);
        long gcCount = 0;
        long gcMs = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            gcCount += Math.max(0, gc.getCollectionCount());
            gcMs += Math.max(0, gc.getCollectionTime());
        }
        String mem = "Mémoire " + used + " / " + max + " Mo (ramasse-miettes : " + count(gcCount, "passage") + ", " + gcMs
                + " ms au total)";
        if (used > max * 0.9) {
            d.warn(mem + " — presque pleine (augmenter MEMORY / les cloudlets)");
        } else {
            d.ok(mem);
        }
        long uptimeMin = ManagementFactory.getRuntimeMXBean().getUptime() / 60000;
        d.info("Allumé depuis " + (uptimeMin / 60) + " h " + (uptimeMin % 60) + " min — joueurs en ligne : "
                + Bukkit.getOnlinePlayers().size() + "/" + Bukkit.getMaxPlayers());

        if (plugin.moderation() != null) {
            plugin.moderation().diagnose(d);
        }

        Plugin voice = Bukkit.getPluginManager().getPlugin("voicechat");
        if (voice == null) {
            d.error("Plugin Simple Voice Chat (voicechat) ABSENT : pas de vocal ni de radio");
        } else if (!voice.isEnabled()) {
            d.error("Plugin Simple Voice Chat présent mais désactivé (erreur au démarrage ?)");
        } else {
            d.ok("Simple Voice Chat " + voice.getPluginMeta().getVersion() + " actif");
        }
        Plugin graves = Bukkit.getPluginManager().getPlugin("GravesX");
        if (graves == null) {
            d.warn("Plugin GravesX absent : pas de tombes à la mort (le stuff tombe au sol)");
        } else {
            d.check(graves.isEnabled(), "GravesX " + graves.getPluginMeta().getVersion() + " actif (tombes)",
                    "GravesX présent mais désactivé");
        }
        List<String> others = Arrays.stream(Bukkit.getPluginManager().getPlugins())
                .map(p -> p.getName() + (p.isEnabled() ? "" : " (désactivé)"))
                .filter(n -> !n.startsWith("LEQG") && !n.startsWith("voicechat") && !n.startsWith("GravesX"))
                .sorted().collect(Collectors.toList());
        if (!others.isEmpty()) {
            d.info("Autres plugins : " + String.join(", ", others));
        }
        for (World w : Bukkit.getWorlds()) {
            String border = w.getWorldBorder().getSize() < 59_000_000
                    ? String.format(Locale.ROOT, ", bordure %.0f blocs", w.getWorldBorder().getSize()) : "";
            int chunks = w.getChunkCount();
            int tiles = w.getTileEntityCount();
            d.info("Monde " + w.getName() + " (" + w.getEnvironment().name().toLowerCase(Locale.ROOT) + ") : "
                    + TextUtil.count(chunks, "chunk chargé", "chunks chargés") + ", "
                    + count(w.getEntityCount(), "entité") + ", " + TextUtil.count(tiles, "bloc-entité", "blocs-entités")
                    + ", " + count(w.getPlayerCount(), "joueur") + border);
        }
    }

    private static void game(LeqgPlugin plugin, Diagnostics d) {
        var st = plugin.state();
        d.info("══ Partie ══");
        d.info(playersLine(st.isLoadFailed(), st.knownPlayerCount(), plugin.mutes().all().size(),
                Bukkit.getOnlinePlayers().size()));
        if (st.isLoadFailed()) {
            d.error("MODE SÉCURITÉ : " + st.loadNotice() + ". Modules arrêtés, rien n'est sauvegardé, seuls les opérateurs"
                    + " peuvent entrer. Répare data.yml (ou restaure une sauvegarde) puis redémarre.");
        } else if (st.loadNotice() != null) {
            d.warn("Au démarrage : " + st.loadNotice());
        }
        if (st.legacyCopy() != null) {
            d.info("data.yml venait de « La Brume » : son ancienne version est gardée dans " + st.legacyCopy()
                    + " (chapitre, Lueurs et chunks ne servent plus)");
        }
        File f = st.file();
        long ago = st.getLastSaveAt() == 0 ? -1 : (System.currentTimeMillis() - st.getLastSaveAt()) / 1000;
        long every = plugin.autosaveSeconds(); // période du minuteur en place (replanifié par /leqg reload)
        if (st.getLastSaveError() != null) {
            d.error("Dernière sauvegarde de data.yml en ÉCHEC : " + st.getLastSaveError() + " (disque plein ? droits ?)");
        } else if (st.isLoadFailed()) {
            d.error("data.yml (" + size(f.length()) + ") n'est ni lu ni réécrit tant que le mode sécurité dure");
        } else if (f.exists()) {
            d.ok("data.yml : " + size(f.length()) + (ago >= 0 ? ", sauvegardé il y a " + ago + " s" : "")
                    + (st.isDirty() ? " (modifications en attente)" : "") + " — sauvegarde auto toutes les " + every + " s"
                    + (ago >= 0 ? String.format(Locale.ROOT, " (préparation %.1f ms)", st.lastSavePrepareMicros() / 1000.0) : ""));
        } else {
            d.info("data.yml pas encore écrit (première sauvegarde automatique à venir)");
        }
        File bak = st.backupFile();
        if (bak.exists()) {
            long bakAgo = (System.currentTimeMillis() - bak.lastModified()) / 1000;
            Diagnostics.Line line = backupLine(bak.getName(), size(bak.length()), bakAgo, st.isLoadFailed(),
                    st.isBackupUnreadable());
            switch (line.level()) {
                case ERROR -> d.error(line.text());
                case WARN -> d.warn(line.text());
                case OK -> d.ok(line.text());
                case INFO -> d.info(line.text());
            }
        }
    }

    /**
     * Ligne « Copie de secours » de {@code leqg diag partie}. En mode sécurité, la copie n'a pas pu servir : ne pas
     * promettre qu'elle sera « utilisée automatiquement ».
     *
     * @param unreadable la copie existait au démarrage mais était illisible elle aussi
     */
    static Diagnostics.Line backupLine(String name, String size, long ageSeconds, boolean safeMode, boolean unreadable) {
        String base = "Copie de secours " + name + " : " + size + ", version d'il y a " + ageSeconds + " s";
        if (!safeMode) {
            return new Diagnostics.Line(Diagnostics.Level.INFO, base + " (utilisée automatiquement si data.yml devient illisible)");
        }
        if (unreadable) {
            return new Diagnostics.Line(Diagnostics.Level.ERROR, base + " — illisible elle aussi au démarrage :"
                    + " LEQG n'a rien pu restaurer (réparer data.yml ou restaurer une sauvegarde : docs/ADMIN.md, partie « Sauvegardes »)");
        }
        // apparue après le démarrage (l'admin répare) : elle sera essayée au prochain démarrage
        return new Diagnostics.Line(Diagnostics.Level.WARN, base + " — pas encore essayée : au prochain démarrage, LEQG"
                + " la reprendra si elle est lisible");
    }

    /**
     * Première ligne de {@code leqg diag partie} : joueurs déjà venus, muets et en ligne. En mode sécurité, data.yml
     * n'a pas été lu : ces nombres sont ceux d'un serveur vide, on le dit.
     */
    static String playersLine(boolean safeMode, int known, int muted, int online) {
        return (safeMode ? "État non lu (mode sécurité), valeurs par défaut : " : "")
                + TextUtil.count(known, "joueur déjà venu", "joueurs déjà venus") + " — "
                + TextUtil.count(muted, "muet", "muets") + " — " + online + " en ligne";
    }

    /** « 1 erreur », « 3 avertissements » (« 0 erreur » au singulier, comme en français). */
    static String count(long n, String word) {
        return n + " " + word + (n >= 2 ? "s" : "");
    }

    /** true si {@code only} (en minuscules) est absent, une section de {@code leqg diag} ou l'id d'un module. */
    static boolean isKnownSection(String only, List<String> moduleIds) {
        return only == null || SECTIONS.contains(only) || "file".equals(only) || moduleIds.contains(only);
    }

    /** Réponse à une section inconnue ({@code <s>} = ce qui a été tapé) : les sections et les modules valides. */
    static String unknownSection(List<String> moduleIds) {
        return "<red>Section inconnue : <white><s></white>.</red> <gray>Au choix : <white>" + String.join(", ", SECTIONS)
                + "</white>, ou un module : <white>" + String.join(", ", moduleIds) + "</white>.";
    }

    private static String size(long bytes) {
        return bytes < 1024 ? count(bytes, "octet") : String.format(Locale.ROOT, "%.1f Ko", bytes / 1024.0);
    }

    private static void config(LeqgPlugin plugin, Diagnostics d) {
        d.info("══ Fichiers de configuration ══");
        ConfigFiles cf = plugin.configFiles();
        if (cf == null) {
            return;
        }
        String trackingProblem = cf.trackingProblem();
        if (trackingProblem != null) {
            d.warn(ConfigUpdates.recordProblemText(trackingProblem));
        }
        for (ConfigFiles.Status st : cf.statuses()) {
            switch (st.kind()) {
                case OK -> d.ok(st.file() + " lu sans erreur de syntaxe (" + st.time() + ")");
                case RECREATED -> d.info(st.file() + " était absent : recréé avec les valeurs par défaut (" + st.time() + ")");
                case NOT_UTF8 -> d.warn(st.file() + " n'est pas en UTF-8 : lu en Windows-1252 (accents gardés) ; à ré-enregistrer"
                        + " en UTF-8");
                case SYNTAX_ERROR -> d.error(st.file() + " : erreur de syntaxe YAML, " + st.detail()
                        + " → fichier ignoré, valeurs par défaut utilisées (corrige puis /leqg reload)");
                case READ_ERROR -> d.error(st.file() + " illisible (" + st.detail() + ") → valeurs par défaut utilisées");
            }
            Diagnostics.Line update = updateLine(cf.update(st.file()));
            if (update != null) {
                if (update.level() == Diagnostics.Level.WARN) {
                    d.warn(update.text());
                } else {
                    d.info(update.text());
                }
            }
            for (String w : cf.valueWarnings(st.file())) {
                d.warn(w);
            }
        }
        String legacy = legacyFilesLine(presentLegacyFiles(plugin.getDataFolder()));
        if (legacy != null) {
            d.info(legacy);
        }
    }

    /** Fichiers de « La Brume » encore présents dans plugins/LEQG (jamais lus, jamais touchés). */
    static List<String> presentLegacyFiles(File folder) {
        List<String> out = new ArrayList<>();
        for (String name : LEGACY_FILES) {
            if (new File(folder, name).isFile()) {
                out.add(name);
            }
        }
        return out;
    }

    /** Ligne ℹ de {@code leqg diag config} pour les fichiers de « La Brume » restés là, null s'il n'y en a aucun. */
    static @Nullable String legacyFilesLine(List<String> present) {
        if (present.isEmpty()) {
            return null;
        }
        return present.size() >= 2
                ? String.join(", ", present) + " : fichiers de l'ancienne édition « La Brume », plus utilisés par LEQG"
                + " (gardés tels quels ; tu peux les supprimer)"
                : present.getFirst() + " : fichier de l'ancienne édition « La Brume », plus utilisé par LEQG (gardé tel"
                + " quel ; tu peux le supprimer)";
    }

    /**
     * Ligne « mise à jour » d'un fichier dans {@code leqg diag config} : ⚠ quand le plugin apporte une version plus
     * récente d'un fichier modifié (ou d'un fichier sans suivi), ou qu'elle n'a pas pu être installée ; ℹ pour un
     * fichier mis à jour au démarrage ou modifié par l'admin ; rien pour un fichier à jour.
     */
    static Diagnostics.@Nullable Line updateLine(ConfigUpdates.@Nullable Result r) {
        String text = r == null ? null : ConfigUpdates.describe(r);
        if (text == null) {
            return null;
        }
        Diagnostics.Level level = switch (r.state()) {
            case EDITED_NEWER, UNTRACKED, UPDATE_FAILED -> Diagnostics.Level.WARN;
            default -> Diagnostics.Level.INFO;
        };
        return new Diagnostics.Line(level, text);
    }

    private static File writeReport(LeqgPlugin plugin, List<Diagnostics.Line> report) {
        File dir = new File(plugin.getDataFolder(), "diagnostics");
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        File out = new File(dir, "diag-" + LocalDateTime.now().format(FILE_TS) + ".txt");
        StringBuilder sb = new StringBuilder("Diagnostic LEQG — ").append(LocalDateTime.now()).append('\n');
        for (Diagnostics.Line l : report) {
            String mark = switch (l.level()) {
                case OK -> "[OK]   ";
                case INFO -> "[INFO] ";
                case WARN -> "[ATTN] ";
                case ERROR -> "[ERR]  ";
            };
            sb.append(mark).append(l.text()).append('\n');
        }
        try {
            Files.writeString(out.toPath(), sb.toString(), StandardCharsets.UTF_8);
            return out;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Écriture du rapport de diagnostic impossible", e);
            return null;
        }
    }
}
