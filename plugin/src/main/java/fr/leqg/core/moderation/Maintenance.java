package fr.leqg.core.moderation;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Le mode maintenance : le serveur reste allumé, mais seuls les admins (ops) et les joueurs autorisés peuvent y entrer.
 * Les autres voient un bel écran « Le QG est en maintenance » (raison, retour prévu), et la liste des serveurs
 * l'annonce. L'état est gardé sur le disque ({@link EtatMaintenance}) : une maintenance reste active après un
 * redémarrage, et se termine toute seule à l'heure prévue (annonce, la liste des serveurs redevient normale).
 *
 * <p><b>API</b> (aussi pour {@code leqg maintenance} et le choix « maintenance » à la fin de {@code leqg redemarrer}) :
 * {@code LeqgPlugin.get().moderation().maintenance()} puis</p>
 * <ul>
 *   <li>{@link #activer(long, String, String)} : annonce à tous, court compte à rebours (moderation.yml), joueurs des
 *       mini-jeux rendus en survie, partie de Loup-Garou mise en pause, puis départ des non-autorisés ;</li>
 *   <li>{@link #activerSansDepart(long, String, String)} : seulement l'état (sur le disque), la porte d'entrée et la
 *       liste des serveurs, sans annonce ni départ : pour un compte à rebours qui fait partir tout le monde lui-même
 *       (il peut leur montrer {@link #ecran()}) ;</li>
 *   <li>{@link #desactiver(String)}, {@link #active()}, {@link #finMillis()}.</li>
 * </ul>
 * <p>Durée en secondes, 0 = indéterminée. Thread principal (sauf {@link #autoriseA}, lu à la connexion).</p>
 */
public final class Maintenance {

    private static final Sound SON_ANNONCE = Sound.sound(Key.key("minecraft:block.note_block.bell"), Sound.Source.MASTER,
            0.8f, 0.8f);
    private static final Sound SON_TIC = Sound.sound(Key.key("minecraft:block.note_block.hat"), Sound.Source.MASTER,
            0.9f, 1.2f);

    private final LeqgPlugin plugin;
    private final Moderation moderation;
    private final EtatMaintenance etat;
    private BukkitTask surveillance;
    private BukkitTask compte;
    private BossBar barre;
    private long departMillis;
    private long compteTotal;
    /** Après {@link #activerSansDepart} : la ronde ne fait partir personne avant cette heure (ms). */
    private long sansDepartJusqua;
    private static final long SANS_DEPART_MS = 60_000;

    Maintenance(LeqgPlugin plugin, Moderation moderation) {
        this.plugin = plugin;
        this.moderation = moderation;
        this.etat = new EtatMaintenance(plugin.getDataFolder(), w -> plugin.getLogger().warning("⚠ " + w));
    }

    /** Démarrage : relit l'état du disque (une maintenance en cours le reste) et surveille l'heure de fin. */
    void demarrer() {
        etat.charger();
        if (etat.active()) {
            if (etat.expiree(System.currentTimeMillis())) {
                plugin.getLogger().info("La maintenance devait finir pendant que le serveur était arrêté : elle est levée.");
                etat.desactiver();
            } else {
                plugin.getLogger().warning("⚒ Le serveur est EN MAINTENANCE (" + descriptionCourte() + ") : seuls les ops"
                        + " et les joueurs autorisés peuvent entrer. Pour rouvrir : maintenance off");
            }
        }
        surveillance = Bukkit.getScheduler().runTaskTimer(plugin, this::surveiller, 20L, 20L);
    }

    /** Arrêt du plugin : minuteurs et barre retirés (l'état reste sur le disque). */
    void arreter() {
        arreterCompte();
        if (surveillance != null) {
            surveillance.cancel();
            surveillance = null;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  API
    // ════════════════════════════════════════════════════════════

    public boolean active() {
        return etat.active();
    }

    /** Fin prévue (ms), 0 = durée indéterminée. */
    public long finMillis() {
        return etat.fin();
    }

    public String raison() {
        return etat.raison();
    }

    public String par() {
        return etat.par();
    }

    /** Le compte à rebours avant le départ des joueurs est en cours. */
    public boolean departEnCours() {
        return compte != null;
    }

    /**
     * Active la maintenance (ou la met à jour si elle l'est déjà) : état écrit sur le disque, annonce à tous, compte à
     * rebours de moderation.yml (« maintenance.compte-a-rebours »), puis les joueurs non autorisés partent avec l'écran
     * de maintenance (ceux des mini-jeux rentrent d'abord en survie, avec leurs affaires).
     *
     * @param dureeSecondes durée, 0 = indéterminée
     */
    public void activer(long dureeSecondes, String raison, String auteur) {
        activer(dureeSecondes, raison, auteur, false);
    }

    /**
     * Comme {@link #activer(long, String, String)}, mais sans le court compte à rebours de moderation.yml : les joueurs
     * non autorisés partent tout de suite. Pour la fin d'un compte à rebours qui les a déjà prévenus
     * ({@code leqg redemarrer … maintenance}, « Rester allumé » après un compte à rebours).
     */
    public void activerMaintenant(long dureeSecondes, String raison, String auteur) {
        activer(dureeSecondes, raison, auteur, true);
    }

    private void activer(long dureeSecondes, String raison, String auteur, boolean maintenant) {
        boolean deja = etat.active();
        etat.activer(System.currentTimeMillis(), dureeSecondes, Moderation.nettoyer(raison), auteur);
        sansDepartJusqua = 0;
        plugin.getLogger().info("Maintenance " + (deja ? "mise à jour" : "activée") + " par " + auteur + " : "
                + descriptionCourte() + ".");
        signalerDebut(auteur, deja);
        if (deja) {
            plugin.msg().broadcast("<gold>⚒ Maintenance mise à jour :</gold> <gray><d>.", Msg.p("d", descriptionCourte()));
            if (compte == null) {
                faireSortir(); // (personne d'autre n'est censé être là, mais au cas où)
            }
            return;
        }
        int secondes = maintenant ? 0 : moderation.reglages().compteARebours();
        pauseLoupGarou();
        if (secondes <= 0) {
            plugin.msg().broadcast("<gold>⚒ Le serveur passe en maintenance.</gold> <gray><d>.",
                    Msg.p("d", majuscule(descriptionCourte())));
            faireSortir();
            return;
        }
        plugin.msg().broadcast("<gold>⚒ Le serveur passe en maintenance dans <white><t></white>.</gold> <gray><d>."
                        + " Pense à te mettre à l'abri !", Msg.p("t", TextUtil.count(secondes, "seconde", "secondes")),
                Msg.p("d", majuscule(descriptionCourte())));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(SON_ANNONCE, Sound.Emitter.self());
        }
        lancerCompte(secondes);
    }

    /**
     * Active la maintenance sans annonce, sans compte à rebours et sans faire partir personne : l'état est écrit sur
     * le disque, la connexion est fermée aux non-autorisés et la liste des serveurs l'annonce. Pour un compte à
     * rebours qui fait déjà partir tout le monde (fin de {@code leqg redemarrer}) : il peut leur montrer {@link #ecran()}.
     */
    public void activerSansDepart(long dureeSecondes, String raison, String auteur) {
        etat.activer(System.currentTimeMillis(), dureeSecondes, Moderation.nettoyer(raison), auteur);
        // le compte à rebours qui a appelé fait partir les joueurs lui-même : la ronde de surveiller() attend un peu
        sansDepartJusqua = System.currentTimeMillis() + SANS_DEPART_MS;
        plugin.getLogger().info("Maintenance activée par " + auteur + " : " + descriptionCourte() + ".");
        signalerDebut(auteur, false);
    }

    /** Événement « maintenance » du journal (module Discord) : fin prévue (ms, 0 = indéterminée), raison, auteur. */
    private void signalerDebut(String auteur, boolean miseAJour) {
        fr.leqg.core.event.EvenementsServeur.signaler("maintenance", "fin", etat.fin(), "raison", etat.raison(),
                "par", auteur, "miseAJour", miseAJour ? Boolean.TRUE : null);
    }

    /** Lève la maintenance (annonce à tous). @return false si elle n'était pas active */
    public boolean desactiver(String auteur) {
        arreterCompte();
        if (!etat.desactiver()) {
            return false;
        }
        plugin.getLogger().info("Maintenance levée par " + auteur + " : tout le monde peut de nouveau entrer.");
        fr.leqg.core.event.EvenementsServeur.signaler("maintenance-fin", "par", auteur);
        plugin.msg().broadcast("<green>✔ La maintenance est terminée : le QG est rouvert à tout le monde !");
        return true;
    }

    /** L'écran de maintenance tel qu'il est montré maintenant (durée restante ou indéterminée). */
    public Component ecran() {
        long now = System.currentTimeMillis();
        long fin = etat.fin();
        if (fin > 0) {
            return moderation.ecran("maintenance", Map.of("raison", etat.raison(), "reste", Temps.restant(fin, now),
                    "fin", Temps.date(Instant.ofEpochMilli(fin), Instant.ofEpochMilli(now))));
        }
        return moderation.ecran("maintenance-sans-fin", Map.of("raison", etat.raison()));
    }

    /** « durée indéterminée » / « retour dans 25 minutes » (+ raison) : pour les annonces et la console. */
    public String descriptionCourte() {
        String d = etat.fin() > 0 ? "retour prévu dans " + Temps.restant(etat.fin(), System.currentTimeMillis())
                + " (" + Temps.date(Instant.ofEpochMilli(etat.fin()), Instant.now()) + ")" : "durée indéterminée";
        return d + (etat.raison().isEmpty() ? "" : ", raison : " + etat.raison());
    }

    static String majuscule(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** « retour dans 25 minutes » / « durée indéterminée » (balise <temps> de la liste des serveurs). */
    String tempsMotd() {
        return etat.fin() > 0 ? "retour dans " + Temps.restant(etat.fin(), System.currentTimeMillis()) : "durée indéterminée";
    }

    // ════════════════════════════════════════════════════════════
    //  Qui peut entrer
    // ════════════════════════════════════════════════════════════

    /** Pseudos autorisés en plus des ops : ceux de moderation.yml et ceux de /maintenance autoriser. */
    public List<String> autorises() {
        List<String> l = new ArrayList<>(moderation.reglages().autorises());
        for (String s : etat.autorises()) {
            if (!EtatMaintenance.contient(l, s)) {
                l.add(s);
            }
        }
        return l;
    }

    /** Ajoute un autorisé (/maintenance autoriser). */
    public boolean autoriser(String pseudo) {
        return etat.autoriser(pseudo);
    }

    /** Retire un autorisé ajouté par /maintenance autoriser. */
    public boolean retirer(String pseudo) {
        return etat.retirer(pseudo);
    }

    /** Ce joueur en ligne peut rester pendant la maintenance (op, admin, ou autorisé). */
    public boolean autorise(Player p) {
        return p.isOp() || p.hasPermission("leqg.admin") || EtatMaintenance.contient(autorises(), p.getName());
    }

    /** À la connexion (thread de Paper) : op, ou pseudo autorisé. */
    boolean autoriseA(UUID id, String pseudo) {
        for (OfflinePlayer op : Bukkit.getOperators()) {
            if (op.getUniqueId().equals(id)) {
                return true;
            }
        }
        return EtatMaintenance.contient(autorises(), pseudo);
    }

    /** La maintenance ferme la porte en ce moment (active, et pas encore finie). */
    boolean fermee() {
        return etat.active() && !etat.expiree(System.currentTimeMillis());
    }

    // ════════════════════════════════════════════════════════════
    //  Compte à rebours, départ, fin automatique
    // ════════════════════════════════════════════════════════════

    private void lancerCompte(int secondes) {
        arreterCompte();
        compteTotal = secondes;
        departMillis = System.currentTimeMillis() + secondes * 1000L;
        barre = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(barre);
        }
        compte = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            long dernier = -1;

            @Override
            public void run() {
                long reste = (departMillis - System.currentTimeMillis() + 999) / 1000;
                if (reste <= 0) {
                    arreterCompte();
                    faireSortir();
                    return;
                }
                if (reste == dernier) {
                    return;
                }
                dernier = reste;
                if (barre != null) {
                    barre.name(Msg.mm("<gold>⚒ Maintenance dans <white><t>", Msg.p("t", reste + " s")));
                    barre.progress(Math.max(0f, Math.min(1f, (float) reste / compteTotal)));
                }
                Title titre = Title.title(Msg.mm("<gold><bold><t>", Msg.p("t", String.valueOf(reste))),
                        Msg.mm("<gold>⚒ Maintenance"),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(1300), Duration.ofMillis(200)));
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (!autorise(p)) {
                        p.showTitle(titre);
                        p.playSound(SON_TIC, Sound.Emitter.self());
                    }
                }
            }
        }, 0L, 5L);
    }

    private void arreterCompte() {
        if (compte != null) {
            compte.cancel();
            compte = null;
        }
        if (barre != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(barre);
            }
            barre = null;
        }
    }

    /** Un joueur qui arrive pendant le compte à rebours (admin) voit la barre. */
    void connexion(Player p) {
        if (barre != null) {
            p.showBossBar(barre);
        }
        if (fermee() && autorise(p)) {
            plugin.msg().send(p, "<gold>⚒ Le serveur est en maintenance</gold> <gray>(<d>). Tu peux entrer : tu es"
                    + " admin ou autorisé. <white>/maintenance off</white> pour rouvrir.", Msg.p("d", descriptionCourte()));
        }
    }

    /**
     * Les joueurs non autorisés partent avec l'écran de maintenance : ceux des mini-jeux rentrent d'abord en survie avec
     * leurs affaires (comme à la fin de {@code leqg redemarrer}).
     */
    private void faireSortir() {
        if (!etat.active()) {
            return;
        }
        List<Player> partants = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!autorise(p)) {
                partants.add(p);
            }
        }
        if (partants.isEmpty()) {
            return;
        }
        try {
            int n = plugin.espaces() == null ? 0 : plugin.espaces().passage().ramener(partants, "maintenance");
            if (n > 0) {
                plugin.getLogger().info(TextUtil.count(n, "joueur ramené", "joueurs ramenés") + " des mini-jeux en survie"
                        + " avant la maintenance.");
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Retour des joueurs des mini-jeux avant la maintenance (ils le"
                    + " retrouveront à leur prochaine connexion)", t);
        }
        Component ecran = ecran();
        for (Player p : partants) {
            try {
                if (p.isOnline()) {
                    p.kick(ecran);
                }
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Départ impossible pour " + p.getName(), t);
            }
        }
        plugin.getLogger().info("Maintenance : " + TextUtil.count(partants.size(), "joueur déconnecté", "joueurs déconnectés")
                + " (les ops et les autorisés restent).");
    }

    /** Partie de Loup-Garou en cours : mise en pause proprement plutôt que cassée. */
    private void pauseLoupGarou() {
        try {
            if (plugin.isModuleActive("loupgarou") && plugin.loupGarou().pausePourMaintenance()) {
                plugin.getLogger().info("Partie de Loup-Garou mise en pause pour la maintenance (/lg reprendre ensuite).");
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Pause du Loup-Garou avant la maintenance", t);
        }
    }

    /**
     * Chaque seconde : la fin prévue est-elle passée ? Sinon, une ronde : un joueur qui n'a plus le droit d'être là
     * (op retiré, « /maintenance retirer » pendant qu'il joue) part avec l'écran de maintenance, comme les autres.
     */
    private void surveiller() {
        long now = System.currentTimeMillis();
        if (etat.expiree(now)) {
            arreterCompte();
            etat.desactiver();
            plugin.getLogger().info("Fin prévue de la maintenance atteinte : le serveur est rouvert.");
            fr.leqg.core.event.EvenementsServeur.signaler("maintenance-fin", "prevue", Boolean.TRUE);
            plugin.msg().broadcast("<green>✔ Fin de la maintenance : le QG est rouvert à tout le monde !");
            return;
        }
        if (etat.active() && compte == null && now >= sansDepartJusqua) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!autorise(p)) {
                    plugin.getLogger().info(p.getName() + " n'est plus autorisé pendant la maintenance (plus op ?) : il part.");
                    faireSortir();
                    return;
                }
            }
        }
    }

    EtatMaintenance etat() {
        return etat;
    }
}
