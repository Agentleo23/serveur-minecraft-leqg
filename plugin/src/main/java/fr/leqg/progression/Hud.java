package fr.leqg.progression;

import fr.leqg.core.Msg;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Affichage tête haute : barre de boss (chapitre + offrande), tableau latéral (Lueurs, chapitre,
 * offrande, chunks, joueurs en ligne) et en-tête/pied de la liste des joueurs.
 *
 * <p>Le tableau latéral est un objectif du tableau de scores PRINCIPAL (les équipes vanilla restent
 * intactes pour tout le monde). Un joueur qui le masque (/hud) reçoit un tableau vide à part.</p>
 */
final class Hud {

    /** Ce qu'il faut afficher (calculé par le module). */
    record Model(Component barName, float barProgress, BossBar.Color barColor, Component sidebarTitle,
                 List<Component> sidebarLines, Component tabHeader, Component tabFooter) {
    }

    static final String OBJECTIVE = "leqg_hud";
    private static final int MAX_LINES = 12;

    private final Logger log;
    private final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    private final Set<UUID> hiddenBar = new HashSet<>();
    private final Set<UUID> hiddenBoard = new HashSet<>();
    private Objective objective;
    private Scoreboard blank;
    private boolean barEnabled = true;
    private boolean boardEnabled = true;
    private boolean tabEnabled = true;
    private int lastLineCount;

    Hud(Logger log) {
        this.log = log;
    }

    void configure(boolean barEnabled, boolean boardEnabled, boolean tabEnabled) {
        this.barEnabled = barEnabled;
        this.boardEnabled = boardEnabled;
        this.tabEnabled = tabEnabled;
    }

    void start() {
        try {
            Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
            Objective old = main.getObjective(OBJECTIVE);
            if (old != null) {
                old.unregister(); // reste d'un arrêt brutal : on repart de zéro
            }
            objective = main.registerNewObjective(OBJECTIVE, Criteria.DUMMY, Component.text("LEQG"));
            objective.numberFormat(NumberFormat.blank());
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            blank = Bukkit.getScoreboardManager().getNewScoreboard();
        } catch (RuntimeException e) {
            log.log(Level.WARNING, "Tableau latéral indisponible", e);
            objective = null;
        }
        lastLineCount = 0;
        invalidate(null);
    }

    void stop() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.hideBossBar(bar);
            if (blank != null && p.getScoreboard() == blank) {
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
            if (tabEnabled) {
                p.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
            }
        }
        if (objective != null) {
            try {
                objective.unregister();
            } catch (IllegalStateException ignored) {
                // déjà retiré
            }
            objective = null;
        }
    }

    // ── préférences des joueurs (/hud) ──

    Set<UUID> hiddenBar() {
        return hiddenBar;
    }

    Set<UUID> hiddenBoard() {
        return hiddenBoard;
    }

    boolean showsBar(Player p) {
        return barEnabled && !hiddenBar.contains(p.getUniqueId());
    }

    boolean showsBoard(Player p) {
        return boardEnabled && !hiddenBoard.contains(p.getUniqueId());
    }

    /** Applique l'état d'affichage à un joueur (connexion, /hud, rechargement). */
    void attach(Player p) {
        if (showsBar(p)) {
            p.showBossBar(bar);
        } else {
            p.hideBossBar(bar);
        }
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        if (showsBoard(p) || blank == null) {
            if (p.getScoreboard() == blank) {
                p.setScoreboard(main);
            }
        } else if (p.getScoreboard() == main) {
            p.setScoreboard(blank);
        }
        if (!tabEnabled) {
            p.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        }
        invalidate(p); // il recevra la liste des joueurs au prochain rafraîchissement
    }

    void detach(Player p) {
        p.hideBossBar(bar);
        invalidate(p);
    }

    /**
     * Met à jour tous les affichages. Le tableau latéral et la liste des joueurs ne sont renvoyés que
     * s'ils ont changé (ou pour un joueur qui vient d'arriver).
     */
    void apply(Model m, Collection<? extends Player> online) {
        bar.name(m.barName());
        bar.progress(Math.max(0f, Math.min(1f, m.barProgress())));
        bar.color(m.barColor());
        if (objective != null && boardEnabled && !m.equals(lastModelForBoard)) {
            try {
                objective.displayName(m.sidebarTitle());
                List<Component> lines = m.sidebarLines();
                int n = Math.min(MAX_LINES, lines.size());
                for (int i = 0; i < n; i++) {
                    if (i < lastLines.size() && lastLines.get(i).equals(lines.get(i)) && n == lastLineCount) {
                        continue; // ligne inchangée
                    }
                    var score = objective.getScore(entry(i));
                    score.setScore(n - i);
                    score.customName(lines.get(i));
                }
                for (int i = n; i < lastLineCount; i++) {
                    objective.getScoreboard().resetScores(entry(i));
                }
                lastLineCount = n;
                lastLines = List.copyOf(lines.subList(0, n));
                lastModelForBoard = m;
            } catch (IllegalStateException e) {
                // objectif retiré par une commande /scoreboard : on le recrée
                start();
            }
        }
        if (tabEnabled) {
            boolean changed = !m.tabHeader().equals(lastHeader) || !m.tabFooter().equals(lastFooter);
            for (Player p : online) {
                if (changed || tabSent.add(p.getUniqueId())) {
                    p.sendPlayerListHeaderAndFooter(m.tabHeader(), m.tabFooter());
                }
            }
            if (changed) {
                tabSent.clear();
                for (Player p : online) {
                    tabSent.add(p.getUniqueId());
                }
            }
            lastHeader = m.tabHeader();
            lastFooter = m.tabFooter();
        }
    }

    // ── cache de ce qui a déjà été envoyé ──
    private Model lastModelForBoard;
    private List<Component> lastLines = List.of();
    private Component lastHeader;
    private Component lastFooter;
    private final Set<UUID> tabSent = new HashSet<>();

    /** Oublie le cache (nouveau joueur, rechargement). */
    void invalidate(@org.jetbrains.annotations.Nullable Player p) {
        if (p != null) {
            tabSent.remove(p.getUniqueId());
        } else {
            tabSent.clear();
            lastModelForBoard = null;
            lastLines = List.of();
        }
    }

    private static String entry(int i) {
        return "leqg_l" + i;
    }

    /** Petit utilitaire : ligne MiniMessage. */
    static Component line(String mini, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... r) {
        return Msg.mm(mini, r);
    }
}
