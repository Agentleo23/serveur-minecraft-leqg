package fr.leqg.survie;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Les tableaux latéraux des joueurs : un tableau de scores À PART par joueur (chacun voit sa position), avec un seul
 * objectif affiché à droite, sans les nombres rouges.
 *
 * <p>Les équipes du tableau principal (« /team ») sont recopiées dans chaque tableau de joueur, pour que les couleurs
 * et les règles des équipes restent visibles comme sans LEQG. Le serveur, lui, applique toujours les équipes du tableau
 * principal (« /teammsg », tir allié…). Ce que le tableau principal affiche dans la liste des joueurs et sous les
 * pseudos (« /scoreboard objectives setdisplay list|below_name ») est recopié aussi ({@link #MIRRORED_SLOTS}) ; à
 * droite de l'écran, c'est le tableau LEQG.</p>
 *
 * <p>Un joueur dont un autre plugin a changé le tableau (un futur mini-jeu…) n'est jamais forcé : son tableau LEQG est
 * oublié, et revient quand il retrouve le tableau principal dans un monde de survie. Thread principal uniquement.</p>
 */
final class Sidebars {

    static final String OBJECTIVE = "leqg_survie";

    /**
     * Emplacements du tableau principal recopiés dans le tableau de chaque joueur : la liste des joueurs (touche Tab) et
     * le dessous des pseudos. Sans cela, un compteur de morts ou la vie qu'on y affiche avec /scoreboard disparaîtrait
     * pour tous ceux qui voient le tableau LEQG.
     */
    static final List<DisplaySlot> MIRRORED_SLOTS = List.of(DisplaySlot.PLAYER_LIST, DisplaySlot.BELOW_NAME);

    /** Le tableau d'un joueur et ce qui y est affiché. */
    static final class Board {
        final Scoreboard scoreboard;
        final Objective objective;
        Component title;
        SidebarView.Snapshot last;
        List<Component> lines = List.of();

        Board(Scoreboard scoreboard, Objective objective, Component title) {
            this.scoreboard = scoreboard;
            this.objective = objective;
            this.title = title;
        }
    }

    private final Map<UUID, Board> boards = new HashMap<>();

    /** Nombre de tableaux affichés. */
    int size() {
        return boards.size();
    }

    boolean has(UUID id) {
        return boards.containsKey(id);
    }

    /**
     * Donne au joueur son tableau (créé au besoin), sauf si un autre plugin lui a mis le sien : null alors.
     */
    Board show(Player p, Component title) {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Board b = boards.get(p.getUniqueId());
        Scoreboard current = p.getScoreboard();
        if (b != null && current == b.scoreboard) {
            if (!b.title.equals(title)) {
                b.objective.displayName(title);
                b.title = title;
            }
            return b;
        }
        if (current != main) {
            // tableau d'un autre plugin (ou le nôtre remplacé) : on ne force rien
            boards.remove(p.getUniqueId());
            return null;
        }
        if (b == null) {
            Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = sb.registerNewObjective(OBJECTIVE, Criteria.DUMMY, title);
            o.numberFormat(NumberFormat.blank());
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            b = new Board(sb, o, title);
            boards.put(p.getUniqueId(), b);
            mirrorTeams(b, main);
            mirrorDisplays(sb, main, onlineNames(), Criteria.DUMMY); // les scores de la liste dès l'arrivée
        }
        p.setScoreboard(b.scoreboard);
        return b;
    }

    /** Retire le tableau du joueur (il retrouve le tableau principal si c'était le nôtre). */
    void hide(Player p) {
        Board b = boards.remove(p.getUniqueId());
        if (b != null && p.getScoreboard() == b.scoreboard) {
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
    }

    /** Oublie le tableau d'un joueur qui se déconnecte. */
    void forget(UUID id) {
        boards.remove(id);
    }

    /** Retire tous les tableaux (arrêt du module, tableau désactivé). */
    void hideAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            hide(p);
        }
        boards.clear();
    }

    /** Oublie ce qui a été envoyé : tout sera renvoyé à la prochaine mise à jour (rechargement des réglages). */
    void invalidate() {
        for (Board b : boards.values()) {
            b.last = null;
        }
    }

    /**
     * Met à jour le tableau : rien n'est envoyé si rien n'a changé, sinon seulement les lignes qui ont changé.
     *
     * @return true si quelque chose a été envoyé au joueur
     */
    static boolean render(Board b, SidebarView.Snapshot snap, List<String> templates) {
        if (snap.equals(b.last)) {
            return false;
        }
        b.last = snap;
        List<Component> lines = SidebarView.lines(templates, snap);
        int n = lines.size();
        boolean sameCount = n == b.lines.size();
        for (int i = 0; i < n; i++) {
            if (sameCount && lines.get(i).equals(b.lines.get(i))) {
                continue; // ligne inchangée
            }
            var score = b.objective.getScore(entry(i));
            score.setScore(n - i);
            score.customName(lines.get(i));
        }
        for (int i = n; i < b.lines.size(); i++) {
            b.scoreboard.resetScores(entry(i));
        }
        b.lines = lines;
        return true;
    }

    /**
     * Recopie dans le tableau de chaque joueur ce que le tableau principal affiche dans la liste des joueurs et sous les
     * pseudos (ne change que ce qui diffère).
     */
    void mirrorDisplays() {
        if (boards.isEmpty()) {
            return;
        }
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Set<String> names = onlineNames();
        for (Board b : boards.values()) {
            mirrorDisplays(b.scoreboard, main, names, Criteria.DUMMY);
        }
    }

    /**
     * Recopie les emplacements {@link #MIRRORED_SLOTS} du tableau principal dans {@code board} : titre, rendu (nombres
     * ou cœurs), format des nombres et scores des joueurs connectés ({@code names}). Les objectifs recopiés ont le
     * critère {@code dummy} ({@link Criteria#DUMMY}) : leurs scores ne viennent que du tableau principal.
     */
    static void mirrorDisplays(Scoreboard board, Scoreboard main, Set<String> names, Criteria dummy) {
        for (DisplaySlot slot : MIRRORED_SLOTS) {
            mirrorDisplay(board, slot, main.getObjective(slot), names, dummy);
        }
    }

    /** Recopie un emplacement ; {@code from} = l'objectif qu'y affiche le tableau principal (null : rien). */
    static void mirrorDisplay(Scoreboard board, DisplaySlot slot, @Nullable Objective from, Set<String> names,
                              Criteria dummy) {
        String name = mirrorName(slot);
        Objective to = board.getObjective(name);
        if (from == null) {
            if (to != null) {
                to.unregister(); // le tableau principal n'affiche plus rien là
            }
            return;
        }
        Component title = from.displayName();
        RenderType render = from.getRenderType();
        if (to == null) {
            to = board.registerNewObjective(name, dummy, title, render);
        } else {
            if (!title.equals(to.displayName())) {
                to.displayName(title);
            }
            if (render != to.getRenderType()) {
                to.setRenderType(render);
            }
        }
        NumberFormat format = from.numberFormat();
        if (!Objects.equals(format, to.numberFormat())) {
            to.numberFormat(format);
        }
        if (to.getDisplaySlot() != slot) {
            to.setDisplaySlot(slot);
        }
        for (String entry : names) {
            copyScore(from.getScore(entry), to.getScore(entry));
        }
        for (String entry : board.getEntries()) {
            if (!names.contains(entry)) {
                Score gone = to.getScore(entry);
                if (gone.isScoreSet()) {
                    gone.resetScore(); // joueur parti
                }
            }
        }
    }

    private static void copyScore(Score from, Score to) {
        if (!from.isScoreSet()) {
            if (to.isScoreSet()) {
                to.resetScore();
            }
            return;
        }
        int value = from.getScore();
        if (!to.isScoreSet() || to.getScore() != value) {
            to.setScore(value);
        }
        NumberFormat format = from.numberFormat();
        if (!Objects.equals(format, to.numberFormat())) {
            to.numberFormat(format);
        }
    }

    /** Nom, dans le tableau d'un joueur, de l'objectif qui recopie un emplacement du tableau principal. */
    static String mirrorName(DisplaySlot slot) {
        return slot == DisplaySlot.PLAYER_LIST ? "leqg_liste" : "leqg_sous_pseudo";
    }

    private static Set<String> onlineNames() {
        Set<String> names = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        return names;
    }

    /** Recopie les équipes du tableau principal dans le tableau de chaque joueur (ne change que ce qui diffère). */
    void mirrorTeams() {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Board b : boards.values()) {
            mirrorTeams(b, main);
        }
    }

    static void mirrorTeams(Board b, Scoreboard main) {
        Set<String> names = new HashSet<>();
        for (Team t : main.getTeams()) {
            names.add(t.getName());
            Team d = b.scoreboard.getTeam(t.getName());
            if (d == null) {
                d = b.scoreboard.registerNewTeam(t.getName());
            }
            copy(t, d);
        }
        for (Team d : new ArrayList<>(b.scoreboard.getTeams())) {
            if (!names.contains(d.getName())) {
                d.unregister();
            }
        }
    }

    private static void copy(Team from, Team to) {
        if (!Objects.equals(from.displayName(), to.displayName())) {
            to.displayName(from.displayName());
        }
        if (!Objects.equals(from.prefix(), to.prefix())) {
            to.prefix(from.prefix());
        }
        if (!Objects.equals(from.suffix(), to.suffix())) {
            to.suffix(from.suffix());
        }
        if (from.hasColor()) {
            if (!to.hasColor() || !Objects.equals(from.color(), to.color())) {
                if (from.color() instanceof net.kyori.adventure.text.format.NamedTextColor named) {
                    to.color(named);
                }
            }
        } else if (to.hasColor()) {
            to.color(null);
        }
        if (from.allowFriendlyFire() != to.allowFriendlyFire()) {
            to.setAllowFriendlyFire(from.allowFriendlyFire());
        }
        if (from.canSeeFriendlyInvisibles() != to.canSeeFriendlyInvisibles()) {
            to.setCanSeeFriendlyInvisibles(from.canSeeFriendlyInvisibles());
        }
        for (Team.Option o : Team.Option.values()) {
            if (from.getOption(o) != to.getOption(o)) {
                to.setOption(o, from.getOption(o));
            }
        }
        Set<String> wanted = from.getEntries();
        Set<String> have = to.getEntries();
        for (String e : wanted) {
            if (!have.contains(e)) {
                to.addEntry(e);
            }
        }
        for (String e : new ArrayList<>(have)) {
            if (!wanted.contains(e)) {
                to.removeEntry(e);
            }
        }
    }

    private static String entry(int i) {
        return "leqg_l" + i;
    }
}
