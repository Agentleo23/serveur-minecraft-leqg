package fr.leqg.core.command;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Debug;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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

    private DiagSubcommands() {
    }

    public static void registerAll(LeqgPlugin plugin, AdminCommand admin) {
        admin.register(new Subcommand("diag", "[module|fichier]", "Bilan de santé complet du serveur et des modules") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                String only = args.length >= 1 ? args[0].toLowerCase(Locale.ROOT) : null;
                boolean toFile = "fichier".equals(only) || "file".equals(only);
                if (toFile) {
                    only = null;
                }
                List<Diagnostics.Line> report = buildReport(plugin, only);
                for (Diagnostics.Line line : report) {
                    sender.sendMessage(Msg.mm(format(line), Msg.p("t", line.text())));
                }
                long warns = report.stream().filter(l -> l.level() == Diagnostics.Level.WARN).count();
                long errors = report.stream().filter(l -> l.level() == Diagnostics.Level.ERROR).count();
                plugin.msg().send(sender, errors > 0
                                ? "<red><e> erreur(s)</red>, <yellow><w> avertissement(s)</yellow>."
                                : warns > 0 ? "<yellow><w> avertissement(s)</yellow>, aucune erreur."
                                : "<green>Tout est en ordre ✔</green>",
                        Msg.p("e", errors), Msg.p("w", warns));
                if (toFile) {
                    File out = writeReport(plugin, report);
                    if (out != null) {
                        plugin.msg().send(sender, "<gray>Rapport écrit dans <white><f></white> (à envoyer pour obtenir de l'aide).",
                                Msg.p("f", plugin.getDataFolder().getName() + "/diagnostics/" + out.getName()));
                    } else {
                        plugin.msg().send(sender, "<red>Impossible d'écrire le rapport (voir la console).");
                    }
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                List<String> opts = new ArrayList<>(List.of("fichier", "serveur", "partie"));
                plugin.modules().forEach(m -> opts.add(m.id()));
                return LeqgCommand.filter(opts, args);
            }
        });

        admin.register(new Subcommand("debug", "[module|all] [on|off]", "Journal détaillé d'un module (console + en jeu)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                Debug debug = plugin.debug();
                if (args.length == 0) {
                    plugin.msg().send(sender, "<gray>Débogage actif : <white><m></white>. Usage : <yellow>/leqg debug <module|all> <on|off></yellow>"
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

    private static String format(Diagnostics.Line line) {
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
        d.info("Java " + System.getProperty("java.version") + " — LEQG " + plugin.getPluginMeta().getVersion());
        double[] tps = Bukkit.getTPS();
        double tps1 = tps.length > 0 ? Math.min(20.0, tps[0]) : 20.0;
        double mspt = Bukkit.getAverageTickTime();
        String perf = String.format(Locale.ROOT, "TPS %.1f (1 min) — %.1f ms/tick", tps1, mspt);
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
        String mem = "Mémoire " + used + " / " + max + " Mo";
        if (used > max * 0.9) {
            d.warn(mem + " — presque pleine (augmenter MEMORY / les cloudlets)");
        } else {
            d.ok(mem);
        }
        long uptimeMin = ManagementFactory.getRuntimeMXBean().getUptime() / 60000;
        d.info("Allumé depuis " + (uptimeMin / 60) + " h " + (uptimeMin % 60) + " min — "
                + Bukkit.getOnlinePlayers().size() + "/" + Bukkit.getMaxPlayers() + " joueur(s) en ligne");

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
            String border = w.getEnvironment() == World.Environment.NETHER
                    ? String.format(Locale.ROOT, ", bordure %.0f blocs", w.getWorldBorder().getSize()) : "";
            d.info("Monde " + w.getName() + " (" + w.getEnvironment().name().toLowerCase(Locale.ROOT) + ") : "
                    + w.getChunkCount() + " chunks chargés, " + w.getEntityCount() + " entités, "
                    + w.getPlayerCount() + " joueur(s)" + border);
        }
    }

    private static void game(LeqgPlugin plugin, Diagnostics d) {
        var st = plugin.state();
        d.info("══ Partie ══");
        d.info("Chapitre " + st.getChapter() + " — " + st.getLueurs() + " Lueur(s) (" + st.getLueursEarnedTotal()
                + " gagnées au total) — " + plugin.brume().unlockedCount() + " chunk(s) libérés");
        d.info("Brume : " + (plugin.brume().isEnabled() ? "active" : "dissipée") + " — victoire : "
                + (st.isVictory() ? "oui" : "non") + String.format(Locale.ROOT, " — coûts ×%.2f", st.effectiveCostMultiplier()));
        if (plugin.sanctuary().isBuilt()) {
            d.ok("Sanctuaire en " + plugin.sanctuary().world().getName() + " " + plugin.sanctuary().centerX() + " "
                    + plugin.sanctuary().floorY() + " " + plugin.sanctuary().centerZ());
            boolean spawnUnlocked = plugin.brume().isUnlocked(plugin.sanctuary().centerChunkX(), plugin.sanctuary().centerChunkZ());
            d.check(spawnUnlocked || !plugin.brume().isEnabled(), "Le chunk du Sanctuaire est libre",
                    "Le chunk du Sanctuaire est dans la Brume ! (/leqg brume liberer depuis le Sanctuaire)");
        } else {
            d.warn("Sanctuaire pas encore construit");
        }
        File f = st.file();
        long ago = st.getLastSaveAt() == 0 ? -1 : (System.currentTimeMillis() - st.getLastSaveAt()) / 1000;
        if (st.getLastSaveError() != null) {
            d.error("Dernière sauvegarde de data.yml en ÉCHEC : " + st.getLastSaveError());
        } else if (f.exists()) {
            d.ok("data.yml : " + (f.length() / 1024) + " Ko" + (ago >= 0 ? ", sauvegardé il y a " + ago + " s" : "")
                    + (st.isDirty() ? " (modifications en attente)" : ""));
        } else {
            d.info("data.yml pas encore écrit (première sauvegarde automatique à venir)");
        }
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
