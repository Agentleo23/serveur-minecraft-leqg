package fr.leqg.minijeux.jeu;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Le tableau à droite des joueurs aux mini-jeux (salon et parties) : un tableau de scores à part par joueur, jamais
 * le tableau principal du serveur (celui de la survie n'est jamais touché). Seules les lignes qui changent sont
 * renvoyées. Thread principal.
 */
public final class Tableau {

    static final String OBJECTIF = "leqg_minijeux";

    private static final class Board {
        final Scoreboard scoreboard;
        final Objective objective;
        Component title;
        List<Component> lines = List.of();

        Board(Scoreboard scoreboard, Objective objective, Component title) {
            this.scoreboard = scoreboard;
            this.objective = objective;
            this.title = title;
        }
    }

    private final Map<UUID, Board> boards = new HashMap<>();

    /** Affiche (ou met à jour) le tableau du joueur. */
    public void afficher(Player p, Component title, List<Component> lines) {
        Board b = boards.get(p.getUniqueId());
        if (b == null) {
            Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = sb.registerNewObjective(OBJECTIF, Criteria.DUMMY, title);
            o.numberFormat(NumberFormat.blank());
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            b = new Board(sb, o, title);
            boards.put(p.getUniqueId(), b);
        }
        if (p.getScoreboard() != b.scoreboard) {
            p.setScoreboard(b.scoreboard);
        }
        if (!b.title.equals(title)) {
            b.objective.displayName(title);
            b.title = title;
        }
        int n = Math.min(15, lines.size());
        boolean same = n == b.lines.size();
        for (int i = 0; i < n; i++) {
            if (same && lines.get(i).equals(b.lines.get(i))) {
                continue;
            }
            var score = b.objective.getScore(entry(i));
            score.setScore(n - i);
            score.customName(lines.get(i));
        }
        for (int i = n; i < b.lines.size(); i++) {
            b.scoreboard.resetScores(entry(i));
        }
        b.lines = List.copyOf(lines.subList(0, n));
    }

    /** Retire le tableau (le joueur retrouve le tableau principal s'il avait le nôtre). */
    public void retirer(Player p) {
        Board b = boards.remove(p.getUniqueId());
        if (b != null && p.getScoreboard() == b.scoreboard) {
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
    }

    public void oublier(UUID id) {
        boards.remove(id);
    }

    /**
     * Le tableau de scores à part de ce joueur (déjà affiché au moins une fois), ou null : un jeu y range ses équipes
     * (couleur des pseudos) et les retire à la fin de la partie. Jamais le tableau principal du serveur.
     */
    public @Nullable Scoreboard scoreboard(UUID id) {
        Board b = boards.get(id);
        return b == null ? null : b.scoreboard;
    }

    public void retirerTous() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            retirer(p);
        }
        boards.clear();
    }

    public int taille() {
        return boards.size();
    }

    /** Entrée invisible et unique de la ligne {@code i} (le texte affiché est le nom personnalisé du score). */
    static String entry(int i) {
        return "leqg_mj" + i;
    }
}
