package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Outils de débogage pour les admins.
 *
 * <ul>
 *   <li><b>Journal détaillé par module</b> : {@code plugin.debug().log("survie", () -> "texte")} n'écrit rien
 *       tant que l'admin n'a pas fait {@code /leqg debug survie on}. Alors le message part dans la console
 *       ET chez les admins qui suivent le débogage (ceux qui ont lancé la commande).</li>
 *   <li><b>Problèmes</b> : {@code plugin.debug().problem("monde", "quete X : objet inconnu")} mémorise les
 *       dernières anomalies (config invalide, entité manquante...) affichées par {@code /leqg diag}, et les
 *       journalise en WARNING.</li>
 * </ul>
 *
 * <p>THREAD-SAFE : utilisable depuis le chat asynchrone ou le thread du vocal (l'envoi aux joueurs est
 * replanifié sur le thread principal).</p>
 */
public final class Debug {

    private static final int MAX_PROBLEMS_PER_MODULE = 20;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** Problème mémorisé. */
    public record Problem(String time, String text) {
    }

    private final LeqgPlugin plugin;
    private final Set<String> enabledModules = ConcurrentHashMap.newKeySet();
    private final Set<UUID> watchers = ConcurrentHashMap.newKeySet();
    private final Map<String, Deque<Problem>> problems = new ConcurrentHashMap<>();

    public Debug(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled(String module) {
        return enabledModules.contains(module) || enabledModules.contains("all");
    }

    public void setEnabled(String module, boolean enabled) {
        if (enabled) {
            enabledModules.add(module);
        } else {
            enabledModules.remove(module);
        }
    }

    public Set<String> enabledModules() {
        return Set.copyOf(enabledModules);
    }

    /** L'admin reçoit (ou non) les messages de débogage en jeu. */
    public void setWatching(UUID admin, boolean watching) {
        if (watching) {
            watchers.add(admin);
        } else {
            watchers.remove(admin);
        }
    }

    /** Message détaillé (construit seulement si le débogage du module est actif). */
    public void log(String module, Supplier<String> message) {
        if (!isEnabled(module)) {
            return;
        }
        String text = message.get();
        plugin.getLogger().info("[debug:" + module + "] " + text);
        if (watchers.isEmpty()) {
            return;
        }
        Runnable send = () -> {
            for (UUID id : watchers) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    p.sendMessage(Msg.mm("<dark_gray>[<gray>debug</gray>:<aqua><m></aqua>]</dark_gray> <gray><t>",
                            Msg.p("m", module), Msg.p("t", text)));
                }
            }
        };
        if (Bukkit.isPrimaryThread()) {
            send.run();
        } else if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, send);
        }
    }

    /** Signale une anomalie (WARNING dans la console + mémorisée pour /leqg diag). */
    public void problem(String module, String text) {
        plugin.getLogger().log(Level.WARNING, "[" + module + "] " + text);
        remember(module, text);
    }

    /** Signale une erreur inattendue : trace complète dans la console, résumé mémorisé pour /leqg diag. */
    public void problem(String module, String text, Throwable error) {
        plugin.getLogger().log(Level.WARNING, "[" + module + "] " + text, error);
        String detail = error.getClass().getSimpleName() + (error.getMessage() == null ? "" : " : " + error.getMessage());
        remember(module, text + " (" + detail + ")");
    }

    private void remember(String module, String text) {
        Deque<Problem> q = problems.computeIfAbsent(module, k -> new ArrayDeque<>());
        synchronized (q) {
            q.addLast(new Problem(LocalTime.now().format(TIME), text));
            while (q.size() > MAX_PROBLEMS_PER_MODULE) {
                q.removeFirst();
            }
        }
    }

    public List<Problem> problems(String module) {
        Deque<Problem> q = problems.get(module);
        if (q == null) {
            return List.of();
        }
        synchronized (q) {
            return new ArrayList<>(q);
        }
    }

    public void clearProblems() {
        problems.clear();
    }
}
