package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.JarEnMemoire;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

/**
 * Redémarrage programmé ({@code leqg redemarrer <durée>}, boutons du menu admin) : compte à rebours annoncé à tout le
 * monde (chat, barre en haut de l'écran, titre des 10 dernières secondes, petit son, console), puis sauvegarde de
 * LEQG, départ des joueurs avec un message en français, sauvegarde du monde et arrêt du serveur.
 *
 * <p>Le serveur ne peut pas se relancer lui-même : c'est l'hébergeur qui le démarre. Minestrator relance tout seul un
 * serveur que le plugin arrête (il croit à un plantage ; un vrai arrêt passe par le bouton « Arrêter » du panneau) :
 * par défaut ({@code redemarrage.fin: redemarrage}) les annonces parlent donc d'un <b>redémarrage</b> ; avec
 * {@code fin: arret} (hébergeur qui ne relance pas tout seul), d'un arrêt. C'est aussi comme ça qu'une nouvelle
 * version de LEQG posée serveur allumé ({@link fr.leqg.core.JarEnMemoire}) se met en place. La commande /restart de Spigot (spigot.yml, restart-script) n'est pas utilisée :
 * sans script de démarrage sur le serveur, elle ne fait que l'arrêter, et sur un hébergeur à panneau c'est le
 * panneau qui démarre le serveur.</p>
 *
 * <p>Thread principal uniquement (sauf {@link #onPreLogin}, qui ne lit qu'un drapeau).</p>
 */
public final class RestartCountdown implements Listener {

    /** Ce qui se passe à la fin (config.yml, « redemarrage.fin »). */
    public enum End {
        ARRET("Arrêt"), REDEMARRAGE("Redémarrage");

        private final String word;

        End(String word) {
            this.word = word;
        }

        /** « Arrêt » / « Redémarrage » (balise {@code <quoi>} des textes). */
        public String word() {
            return word;
        }
    }

    // textes par défaut (config.yml, « redemarrage.textes »), aussi utilisés si une clé est vide ou n'est pas un texte
    static final String DEF_ANNONCE = "<gold>⚠ <quoi> du serveur dans <white><temps></white>.</gold><raison>";
    static final String DEF_CHANGEMENT = "<gold>⚠ Changement : <quoi> du serveur dans <white><temps></white>.</gold><raison>";
    static final String DEF_ANNULE = "<green>✔ <quoi> du serveur annulé : on continue de jouer !";
    static final String DEF_BARRE = "<quoi> du serveur dans <temps>";
    static final String DEF_TITRE = "<red><bold><temps>";
    static final String DEF_SOUS_TITRE = "<gold><quoi> du serveur";
    static final String DEF_DEPART_ARRET = "<gold>Le serveur s'arrête pour un moment.</gold><newline><gray>Tu pourras"
            + " revenir dès que l'admin l'aura relancé. À bientôt !";
    static final String DEF_DEPART_REDEMARRAGE = "<gold>Le serveur redémarre, reviens dans une minute !";

    private static final Sound ANNOUNCE_SOUND = Sound.sound(Key.key("minecraft:block.note_block.bell"),
            Sound.Source.MASTER, 0.8f, 1.0f);
    private static final Sound TICK_SOUND = Sound.sound(Key.key("minecraft:block.note_block.hat"),
            Sound.Source.MASTER, 0.9f, 1.2f);

    private final LeqgPlugin plugin;

    private BukkitTask task;
    private BossBar bar;
    private long totalSeconds;
    private long endMillis;
    private long lastShown = -1;
    private String reason = "";
    private String requestedBy = "";
    /** Annonces restantes (temps restant, de la plus lointaine à la plus proche). */
    private final List<Long> pending = new ArrayList<>();
    /** Secondes déjà ajoutées à la fin parce que LEQG.jar ne se lisait pas (copie en cours ?). */
    private long postponedSeconds;
    /** La fin a commencé (joueurs expulsés, arrêt dans un instant) : plus personne n'entre. */
    private volatile boolean finishing;

    public RestartCountdown(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    /** Un compte à rebours est en cours. */
    public boolean isActive() {
        return task != null;
    }

    /** Secondes restantes (0 si aucun compte à rebours). */
    public long remainingSeconds() {
        return isActive() ? RestartTime.remaining(endMillis, System.currentTimeMillis()) : 0;
    }

    public String reason() {
        return reason;
    }

    public String requestedBy() {
        return requestedBy;
    }

    /** Ce que fera la fin du compte à rebours, d'après config.yml (« redemarrage » par défaut). */
    public End end() {
        return endOf(section());
    }

    static End endOf(@Nullable ConfigurationSection cfg) {
        Object v = cfg == null ? null : cfg.get("fin");
        if (v instanceof String s) {
            String t = s.strip().toLowerCase(Locale.ROOT).replace("é", "e").replace("ê", "e");
            if (t.equals("arret") || t.equals("arreter") || t.equals("stop")) {
                return End.ARRET;
            }
        }
        return End.REDEMARRAGE; // valeur absente ou inconnue : comme le fichier livré
    }

    /**
     * Lance un compte à rebours de {@code seconds} secondes, ou remplace celui en cours.
     *
     * @return le temps qui restait à l'ancien compte à rebours, ou -1 s'il n'y en avait pas
     */
    public long start(long seconds, String reasonText, String by) {
        long previous = isActive() ? remainingSeconds() : -1;
        stopTimer();
        totalSeconds = Math.max(1, Math.min(RestartTime.MAX_SECONDS, seconds));
        endMillis = System.currentTimeMillis() + totalSeconds * 1000;
        reason = reasonText == null ? "" : reasonText.strip();
        requestedBy = by == null ? "" : by;
        lastShown = -1;
        postponedSeconds = 0;
        pending.clear();
        pending.addAll(RestartTime.schedule(totalSeconds, steps()));

        End end = end();
        bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(bar);
        }
        plugin.getLogger().info("Compte à rebours lancé par " + requestedBy + " : " + end.word().toLowerCase(Locale.ROOT)
                + " du serveur dans " + RestartTime.format(totalSeconds) + (reason.isEmpty() ? "" : " (raison : " + reason + ")")
                + (previous >= 0 ? " — remplace le précédent (il restait " + RestartTime.format(previous) + ")" : "") + ".");
        if (end == End.ARRET) {
            plugin.getLogger().info("À la fin, le serveur s'arrêtera (redemarrage.fin: arret). Si ton hébergeur ne le"
                    + " relance pas tout seul : bouton « Démarrer » du panneau.");
        } else {
            plugin.getLogger().info("À la fin, le serveur s'arrêtera et Minestrator le relancera tout seul (une nouvelle"
                    + " version de LEQG posée d'ici là sera alors active).");
        }
        announce(previous >= 0 ? text("changement", DEF_CHANGEMENT) : text("annonce", DEF_ANNONCE), totalSeconds);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
        update(totalSeconds);
        return previous;
    }

    /** Annule le compte à rebours en cours. @return false s'il n'y en avait pas */
    public boolean cancel(String by) {
        if (!isActive()) {
            return false;
        }
        long left = remainingSeconds();
        End end = end();
        stopTimer();
        plugin.getLogger().info("Compte à rebours annulé par " + by + " (il restait " + RestartTime.format(left) + ").");
        plugin.msg().broadcast(text("annule", DEF_ANNULE), Msg.p("quoi", end.word()));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.clearTitle();
        }
        return true;
    }

    /** Arrêt du plugin (pas du compte à rebours lui-même) : minuteur et barre retirés. */
    public void shutdown() {
        stopTimer();
    }

    private void stopTimer() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (bar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(bar);
            }
            bar = null;
        }
        pending.clear();
    }

    private void tick() {
        long rem = remainingSeconds();
        if (rem <= 0) {
            if (jarReady()) {
                finish();
            }
            return;
        }
        if (rem == lastShown) {
            return;
        }
        // une étape franchie (même si le serveur a ramé et sauté une seconde) : on annonce le vrai temps restant
        boolean crossed = false;
        while (!pending.isEmpty() && pending.getFirst() >= rem) {
            pending.removeFirst();
            crossed = true;
        }
        if (crossed) {
            announce(text("annonce", DEF_ANNONCE), rem);
        }
        update(rem);
    }

    /** Barre en haut de l'écran, titre des dernières secondes et son. */
    private void update(long rem) {
        lastShown = rem;
        End end = end();
        if (bar != null) {
            bar.name(Msg.mm(text("barre", DEF_BARRE), Msg.p("quoi", end.word()), Msg.p("temps", RestartTime.clock(rem))));
            bar.progress(Math.max(0f, Math.min(1f, (float) rem / (float) totalSeconds)));
            bar.color(rem <= 60 ? BossBar.Color.RED : BossBar.Color.YELLOW);
        }
        if (rem <= RestartTime.TITLE_SECONDS) {
            Title title = Title.title(
                    Msg.mm(text("titre", DEF_TITRE), Msg.p("temps", rem), Msg.p("quoi", end.word())),
                    Msg.mm(text("sous-titre", DEF_SOUS_TITRE), Msg.p("temps", rem), Msg.p("quoi", end.word())),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(250)));
            boolean sound = soundOn();
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.showTitle(title);
                if (sound) {
                    p.playSound(TICK_SOUND, Sound.Emitter.self());
                }
            }
        }
    }

    /** Annonce dans le chat de tout le monde (et la console), avec un petit son (sauf pendant les titres). */
    private void announce(String template, long rem) {
        End end = end();
        plugin.msg().broadcast(template, Msg.p("quoi", end.word()), Msg.p("temps", RestartTime.format(rem)),
                Msg.c("raison", reasonPart()));
        if (soundOn() && rem > RestartTime.TITLE_SECONDS) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playSound(ANNOUNCE_SOUND, Sound.Emitter.self());
            }
        }
    }

    /** « Raison : … » (balise {@code <raison>}), vide sans raison. */
    private Component reasonPart() {
        return reason.isEmpty() ? Component.empty()
                : Component.text(" Raison : ", NamedTextColor.GRAY).append(Component.text(reason, NamedTextColor.WHITE));
    }

    /** Ce que fait la fin du compte à rebours selon l'état de LEQG.jar. */
    enum JarCheck { FINIR, REPOUSSER, ANNULER }

    /** Attente ajoutée à chaque fois que LEQG.jar ne se lit pas, et attente totale avant d'abandonner. */
    static final long POSTPONE_SECONDS = 15;
    static final long POSTPONE_MAX_SECONDS = 120;

    /**
     * Logique pure (testée) : LEQG.jar sain → on finit ; sinon on repousse de {@link #POSTPONE_SECONDS} (une copie en
     * cours se termine), jusqu'à {@link #POSTPONE_MAX_SECONDS} en tout, puis on annule (redémarrer avec un LEQG.jar
     * absent ou abîmé, ce serait un serveur sans LEQG : plus de mini-jeux, de chat de proximité ni de radio).
     */
    static JarCheck decideJar(@Nullable String problem, long alreadyPostponed) {
        if (problem == null) {
            return JarCheck.FINIR;
        }
        return alreadyPostponed + POSTPONE_SECONDS <= POSTPONE_MAX_SECONDS ? JarCheck.REPOUSSER : JarCheck.ANNULER;
    }

    /** Vérifie LEQG.jar (et plugins/update/LEQG.jar) juste avant la fin ; false si la fin est repoussée ou annulée. */
    private boolean jarReady() {
        String problem;
        try {
            File jar = plugin.jarFile();
            File updateDir = Bukkit.getUpdateFolderFile();
            File update = updateDir == null ? null : new File(updateDir, jar.getName());
            problem = JarEnMemoire.problemeAvantRedemarrage(JarEnMemoire.surDisque(jar),
                    update == null ? null : JarEnMemoire.surDisque(update));
        } catch (Throwable t) {
            problem = null; // on ne bloque jamais un redémarrage sur une vérification qui plante
        }
        JarCheck c = decideJar(problem, postponedSeconds);
        if (c == JarCheck.FINIR) {
            return true;
        }
        End end = end();
        if (c == JarCheck.REPOUSSER) {
            postponedSeconds += POSTPONE_SECONDS;
            endMillis = System.currentTimeMillis() + POSTPONE_SECONDS * 1000;
            totalSeconds = Math.max(totalSeconds, POSTPONE_SECONDS);
            lastShown = -1;
            String t = "⚠ " + problem + " : " + end.word().toLowerCase(Locale.ROOT) + " repoussé de "
                    + RestartTime.format(POSTPONE_SECONDS) + " (sinon LEQG ne démarrerait pas). Attends la fin de la"
                    + " copie, ou repose le fichier.";
            plugin.getLogger().warning(t);
            toAdmins("<gold><t>", t);
            return false;
        }
        String t = "⚠ " + end.word() + " annulé : " + problem + " depuis " + RestartTime.format(postponedSeconds)
                + ". Repose LEQG.jar (vérifie-le avec leqg diag), puis relance leqg redemarrer.";
        plugin.getLogger().warning(t);
        cancel("LEQG (LEQG.jar absent ou illisible)");
        toAdmins("<red><t>", t);
        return false;
    }

    private void toAdmins(String template, String t) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("leqg.admin")) {
                plugin.msg().send(p, template, Msg.p("t", t));
            }
        }
    }

    /**
     * Fin : sauvegarde de LEQG, départ de tous les joueurs (message en français), puis, une seconde plus tard (le
     * temps que Paper enregistre leurs départs), sauvegarde du monde et arrêt du serveur.
     */
    private void finish() {
        End end = end();
        stopTimer();
        finishing = true;
        plugin.getLogger().info("Compte à rebours terminé : sauvegarde de LEQG, départ des joueurs, sauvegarde du monde,"
                + " puis " + (end == End.ARRET ? "arrêt" : "redémarrage") + " du serveur.");
        try {
            plugin.state().save(true);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Sauvegarde de LEQG avant l'arrêt", t);
        }
        try {
            // les joueurs des mini-jeux rentrent d'abord en survie, avec toutes leurs affaires
            int n = plugin.espaces() == null ? 0 : plugin.espaces().passage().toutRamener("fin du compte à rebours");
            if (n > 0) {
                plugin.getLogger().info(TextUtil.count(n, "joueur ramené", "joueurs ramenés") + " des mini-jeux en survie"
                        + " avec " + TextUtil.plural(n, "ses", "leurs") + " affaires avant l'arrêt.");
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Retour des joueurs des mini-jeux avant l'arrêt (ils le retrouveront à"
                    + " leur prochaine connexion)", t);
        }
        Component bye = departMessage(end);
        for (Player p : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            try {
                p.kick(bye);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Départ impossible pour " + p.getName(), t);
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (World w : Bukkit.getWorlds()) {
                try {
                    w.save();
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "Sauvegarde du monde " + w.getName(), t);
                }
            }
            plugin.getLogger().info("Monde sauvegardé.");
            if (end == End.ARRET) {
                plugin.getLogger().warning("Le serveur s'arrête (redemarrage.fin: arret dans config.yml). S'il ne"
                        + " repart pas tout seul : bouton « Démarrer » du panneau.");
            } else {
                plugin.getLogger().info("Le serveur s'arrête pour redémarrer : Minestrator le relance tout seul dans"
                        + " un instant (pour un vrai arrêt : bouton « Arrêter » du panneau).");
            }
            Bukkit.shutdown();
        }, 20L);
    }

    private Component departMessage(End end) {
        Component base = Msg.mm(end == End.ARRET ? text("depart-arret", DEF_DEPART_ARRET)
                : text("depart-redemarrage", DEF_DEPART_REDEMARRAGE));
        return reason.isEmpty() ? base : base.append(Component.newline())
                .append(Component.text("Raison : ", NamedTextColor.GRAY)).append(Component.text(reason, NamedTextColor.WHITE));
    }

    /** Un joueur qui arrive pendant le compte à rebours voit la barre et le temps restant. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!isActive()) {
            return;
        }
        Player p = event.getPlayer();
        if (bar != null) {
            p.showBossBar(bar);
        }
        plugin.msg().send(p, text("annonce", DEF_ANNONCE), Msg.p("quoi", end().word()),
                Msg.p("temps", RestartTime.format(remainingSeconds())), Msg.c("raison", reasonPart()));
    }

    /** Pendant la dernière seconde (joueurs déjà partis, arrêt imminent), plus personne n'entre. */
    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (finishing) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                    Msg.mm("<gold>Le serveur s'arrête dans un instant.</gold><newline><gray>Réessaie dans quelques minutes !"));
        }
    }

    // ── réglages (config.yml, section « redemarrage ») ──

    private @Nullable ConfigurationSection section() {
        return plugin.getConfig().getConfigurationSection("redemarrage");
    }

    private List<Long> steps() {
        ConfigurationSection s = section();
        List<?> raw = s == null || !s.isList("annonces") ? null : s.getList("annonces");
        return RestartTime.parseSteps(raw, w -> plugin.getLogger().warning("⚠ " + w));
    }

    private boolean soundOn() {
        ConfigurationSection s = section();
        Object v = s == null ? null : s.get("son");
        return !(v instanceof Boolean b) || b;
    }

    /** Un texte de « redemarrage.textes » (MiniMessage) : celui par défaut si la clé manque, est vide ou n'est pas un texte. */
    String text(String key, String def) {
        ConfigurationSection s = section();
        return textOf(s == null ? null : s.getConfigurationSection("textes"), key, def);
    }

    static String textOf(@Nullable ConfigurationSection textes, String key, String def) {
        Object v = textes == null ? null : textes.get(key);
        return v instanceof String str && !str.isBlank() ? str : def;
    }

    /** Pour {@code leqg info} et le menu : « arrêt du serveur dans 4 minutes et 12 secondes ». */
    public String describe() {
        return end().word().toLowerCase(Locale.ROOT) + " du serveur dans " + RestartTime.format(remainingSeconds());
    }

}
