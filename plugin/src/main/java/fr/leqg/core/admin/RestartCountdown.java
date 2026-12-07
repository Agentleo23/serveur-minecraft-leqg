package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.JarEnMemoire;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.moderation.Maintenance;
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
        ARRET("Arrêt"), REDEMARRAGE("Redémarrage"),
        /** Le serveur reste allumé et passe en maintenance (choix de {@code leqg redemarrer … maintenance}). */
        MAINTENANCE("Maintenance");

        private final String word;

        End(String word) {
            this.word = word;
        }

        /** « Arrêt » / « Redémarrage » / « Maintenance ». */
        public String word() {
            return word;
        }
    }

    /**
     * Ce qui se passe à la fin d'un compte à rebours : {@code end} (redémarrage, arrêt, ou maintenance serveur allumé)
     * et la durée de la maintenance posée juste avant les départs ({@link #SANS_MAINTENANCE} = aucune, 0 = durée
     * indéterminée). La maintenance est écrite sur le disque avant que le serveur s'arrête : elle tient au démarrage
     * suivant (même après un plantage), jusqu'à son heure de fin.
     */
    public record Plan(End end, long maintenance) {
        public static final long SANS_MAINTENANCE = -1;

        public Plan {
            if (end == null) {
                end = End.REDEMARRAGE;
            }
            if (end == End.MAINTENANCE && maintenance < 0) {
                maintenance = 0;
            }
            maintenance = Math.max(SANS_MAINTENANCE, maintenance);
        }

        /** Sans maintenance. */
        public static Plan simple(End end) {
            return new Plan(end, SANS_MAINTENANCE);
        }

        public boolean avecMaintenance() {
            return maintenance >= 0;
        }

        /** Le serveur s'arrête à la fin (redémarrage ou arrêt), sinon il reste allumé en maintenance. */
        public boolean arreteLeServeur() {
            return end != End.MAINTENANCE;
        }

        /** Balise {@code <quoi>} : « Redémarrage », « Arrêt », « Maintenance », « Maintenance et redémarrage »… */
        public String quoi() {
            if (end == End.MAINTENANCE || !avecMaintenance()) {
                return end.word();
            }
            return "Maintenance et " + end.word().toLowerCase(Locale.ROOT);
        }

        /** Balise {@code <annule>}, accordée avec {@link #quoi()} : « annulé », « annulée », « annulés ». */
        public String annule() {
            if (end == End.MAINTENANCE) {
                return "annulée";
            }
            return avecMaintenance() ? "annulés" : "annulé";
        }

        /** « 1 heure », « durée indéterminée » (rien sans maintenance). */
        public String dureeMaintenance() {
            if (!avecMaintenance()) {
                return "";
            }
            return maintenance == 0 ? "durée indéterminée" : fr.leqg.core.moderation.Temps.enLettres(maintenance);
        }

        /**
         * Pour la console et l'état : « redémarrage », « maintenance (1 heure), le serveur reste allumé », « arrêt en
         * maintenance (…) ».
         */
        public String decrire() {
            String w = end.word().toLowerCase(Locale.ROOT);
            if (end == End.MAINTENANCE) {
                return "maintenance (" + dureeMaintenance() + "), le serveur reste allumé";
            }
            return avecMaintenance() ? w + " en maintenance (" + dureeMaintenance() + ")" : w;
        }
    }

    // textes par défaut (config.yml, « redemarrage.textes »), aussi utilisés si une clé est vide ou n'est pas un texte
    static final String DEF_ANNONCE = "<gold>⚠ <quoi> du serveur dans <white><temps></white>.</gold><raison>";
    static final String DEF_CHANGEMENT = "<gold>⚠ Changement : <quoi> du serveur dans <white><temps></white>.</gold><raison>";
    static final String DEF_ANNULE = "<green>✔ <quoi> du serveur <annule> : on continue de jouer !";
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
    /** Ce que fera la fin du compte à rebours en cours. */
    private Plan plan = Plan.simple(End.REDEMARRAGE);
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

    /** Ce que fera la fin du compte à rebours en cours (sinon : celle par défaut, de config.yml). */
    public Plan plan() {
        return isActive() ? plan : Plan.simple(end());
    }

    /** La fin par défaut, d'après config.yml (« redemarrage » par défaut) : arrêt ou redémarrage. */
    public End end() {
        return endOf(section());
    }

    public static End endOf(@Nullable ConfigurationSection cfg) {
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
        return start(seconds, reasonText, by, null);
    }

    /**
     * Comme {@link #start(long, String, String)}, avec la fin choisie ({@code null} = celle de config.yml).
     *
     * @return le temps qui restait à l'ancien compte à rebours, ou -1 s'il n'y en avait pas
     */
    public long start(long seconds, String reasonText, String by, @Nullable Plan choisi) {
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
        plan = choisi != null ? choisi : Plan.simple(end());
        finishing = false;

        End end = plan.end();
        bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(bar);
        }
        plugin.getLogger().info("Compte à rebours lancé par " + requestedBy + " : " + plan.decrire()
                + ", dans " + RestartTime.format(totalSeconds) + (reason.isEmpty() ? "" : " (raison : " + reason + ")")
                + (previous >= 0 ? " — remplace le précédent (il restait " + RestartTime.format(previous) + ")" : "") + ".");
        if (end == End.MAINTENANCE) {
            plugin.getLogger().info("À la fin, le serveur reste allumé et passe en maintenance (" + plan.dureeMaintenance()
                    + ") : seuls les ops et les joueurs autorisés restent.");
        } else if (end == End.ARRET) {
            plugin.getLogger().info("À la fin, le serveur s'arrêtera. Si ton hébergeur ne le relance pas tout seul :"
                    + " bouton « Démarrer » du panneau.");
        } else {
            plugin.getLogger().info("À la fin, le serveur s'arrêtera et Minestrator le relancera tout seul (une nouvelle"
                    + " version de LEQG posée d'ici là sera alors active).");
        }
        if (end != End.MAINTENANCE && plan.avecMaintenance()) {
            plugin.getLogger().info("La maintenance (" + plan.dureeMaintenance() + ") sera posée juste avant les départs :"
                    + " au démarrage suivant, le serveur sera encore en maintenance jusqu'à sa fin.");
        }
        announce(previous >= 0 ? text("changement", DEF_CHANGEMENT) : text("annonce", DEF_ANNONCE), totalSeconds);
        fr.leqg.core.event.EvenementsServeur.signaler("arret-prevu", "secondes", totalSeconds, "fin", endMillis,
                "action", motAction(plan.end()), "maintenance", plan.avecMaintenance() ? plan.maintenance() : null,
                "raison", reason, "par", requestedBy, "remplace", previous >= 0 ? Boolean.TRUE : null);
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
        Plan annule = plan;
        stopTimer();
        plugin.getLogger().info("Compte à rebours annulé par " + by + " (il restait " + RestartTime.format(left) + ").");
        plugin.msg().broadcast(text("annule", DEF_ANNULE), Msg.p("quoi", annule.quoi()), Msg.p("annule", annule.annule()));
        fr.leqg.core.event.EvenementsServeur.signaler("arret-annule", "action", motAction(annule.end()), "par", by);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.clearTitle();
        }
        return true;
    }

    /**
     * Retire le compte à rebours en cours sans annoncer « … annulé : on continue de jouer ! » (il est remplacé par autre
     * chose qui s'annonce lui-même, comme une maintenance qui commence tout de suite). @return false s'il n'y en avait pas
     */
    public boolean remplacerSansAnnonce(String by, String par) {
        if (!isActive()) {
            return false;
        }
        long left = remainingSeconds();
        stopTimer();
        plugin.getLogger().info("Compte à rebours retiré par " + by + " (il restait " + RestartTime.format(left) + ") : "
                + par + ".");
        fr.leqg.core.event.EvenementsServeur.signaler("arret-annule", "action", motAction(plan.end()), "par", by,
                "remplacePar", par);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.clearTitle();
        }
        return true;
    }

    /** Mot stable pour le journal des événements (module Discord) : « redemarrage », « arret », « maintenance ». */
    public static String motAction(End end) {
        return switch (end) {
            case ARRET -> "arret";
            case MAINTENANCE -> "maintenance";
            default -> "redemarrage";
        };
    }

    /**
     * Le compte à rebours est arrivé au bout et arrête le serveur : la fin choisie (pour l'événement « arret » du
     * journal), sinon null (arrêt depuis la console, le panneau, ou rien en cours).
     */
    public @Nullable Plan arretEnCours() {
        return finishing ? plan : null;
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
        String quoi = plan.quoi();
        if (bar != null) {
            bar.name(Msg.mm(text("barre", DEF_BARRE), Msg.p("quoi", quoi), Msg.p("temps", RestartTime.clock(rem))));
            bar.progress(Math.max(0f, Math.min(1f, (float) rem / (float) totalSeconds)));
            bar.color(rem <= 60 ? BossBar.Color.RED : BossBar.Color.YELLOW);
        }
        if (rem <= RestartTime.TITLE_SECONDS) {
            Title title = Title.title(
                    Msg.mm(text("titre", DEF_TITRE), Msg.p("temps", rem), Msg.p("quoi", quoi)),
                    Msg.mm(text("sous-titre", DEF_SOUS_TITRE), Msg.p("temps", rem), Msg.p("quoi", quoi)),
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
        plugin.msg().broadcast(template, Msg.p("quoi", plan.quoi()), Msg.p("temps", RestartTime.format(rem)),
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
        if (!plan.arreteLeServeur()) {
            return true; // le serveur reste allumé : LEQG.jar n'est pas relu
        }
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
        End end = plan.end();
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
     * Fin : sauvegarde de LEQG, maintenance posée sur le disque si elle est choisie, départ de tous les joueurs (message
     * en français, ou l'écran de maintenance), puis, une seconde plus tard (le temps que Paper enregistre leurs
     * départs), sauvegarde du monde et arrêt du serveur. Avec la fin « maintenance », le serveur reste allumé : seuls
     * les joueurs non autorisés partent ({@link Maintenance#activerMaintenant}).
     */
    private void finish() {
        Plan p = plan;
        End end = p.end();
        stopTimer();
        if (!p.arreteLeServeur()) {
            finirEnMaintenance(p);
            return;
        }
        finishing = true;
        plugin.getLogger().info("Compte à rebours terminé : sauvegarde de LEQG, " + (p.avecMaintenance()
                ? "maintenance (" + p.dureeMaintenance() + "), " : "") + "départ des joueurs, sauvegarde du monde, puis "
                + (end == End.ARRET ? "arrêt" : "redémarrage") + " du serveur.");
        try {
            plugin.state().save(true);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Sauvegarde de LEQG avant l'arrêt", t);
        }
        Maintenance mt = null;
        if (p.avecMaintenance()) {
            // d'abord sur le disque : même si l'arrêt plante, le serveur repart en maintenance
            try {
                mt = maintenance();
                if (mt == null) {
                    plugin.getLogger().warning("⚠ Maintenance demandée, mais la modération n'a pas démarré : le serveur"
                            + " repartira ouvert à tout le monde.");
                } else {
                    mt.activerSansDepart(p.maintenance(), reason, requestedBy);
                }
            } catch (Throwable t) {
                mt = null;
                plugin.getLogger().log(Level.WARNING, "Maintenance avant l'arrêt", t);
            }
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
        Component ecran = null;
        try {
            ecran = mt != null && mt.active() ? mt.ecran() : null;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Écran de maintenance", t);
        }
        for (Player pl : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            try {
                // en maintenance : l'écran de maintenance (raison, retour prévu) ; les ops et autorisés, l'au revoir
                pl.kick(ecran != null && !mt.autorise(pl) ? ecran : bye);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Départ impossible pour " + pl.getName(), t);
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
                plugin.getLogger().warning("Le serveur s'arrête. S'il ne repart pas tout seul : bouton « Démarrer » du"
                        + " panneau.");
            } else {
                plugin.getLogger().info("Le serveur s'arrête pour redémarrer : Minestrator le relance tout seul dans"
                        + " un instant (pour un vrai arrêt : bouton « Arrêter » du panneau).");
            }
            if (p.avecMaintenance()) {
                plugin.getLogger().info("Au démarrage, le serveur sera encore en maintenance (" + p.dureeMaintenance()
                        + ") : « maintenance off » pour rouvrir plus tôt.");
            }
            Bukkit.shutdown();
        }, 20L);
    }

    /** Fin « maintenance » : le serveur reste allumé ; annonce, puis les joueurs non autorisés partent. */
    private void finirEnMaintenance(Plan p) {
        Maintenance mt = maintenance();
        if (mt == null) {
            plugin.getLogger().warning("⚠ Fin du compte à rebours : maintenance impossible, la modération n'a pas"
                    + " démarré (voir leqg diag).");
            return;
        }
        plugin.getLogger().info("Compte à rebours terminé : le serveur passe en maintenance (" + p.dureeMaintenance()
                + ") et reste allumé.");
        try {
            plugin.state().save(true);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Sauvegarde de LEQG avant la maintenance", t);
        }
        mt.activerMaintenant(p.maintenance(), reason, requestedBy);
    }

    private @Nullable Maintenance maintenance() {
        return plugin.moderation() == null ? null : plugin.moderation().maintenance();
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
        plugin.msg().send(p, text("annonce", DEF_ANNONCE), Msg.p("quoi", plan.quoi()),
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
        return plan().quoi().toLowerCase(Locale.ROOT) + " du serveur dans " + RestartTime.format(remainingSeconds());
    }

}
