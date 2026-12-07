package fr.leqg.core.maj;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.JarEnMemoire;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.admin.RestartCountdown;
import fr.leqg.core.admin.RestartTime;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Mise à jour automatique de LEQG (2.13.2) : au démarrage puis toutes les quelques heures, LEQG lit le manifeste publié
 * avec le pack ({@code dist/maj/derniere.json}) ; s'il y a une version plus récente qui peut s'installer toute seule,
 * il télécharge son jar, le vérifie et le pose dans {@code plugins/update/} (Paper le met en place au redémarrage
 * suivant). Le serveur redémarre alors tout seul dès que plus personne ne joue (Minestrator le relance) ; s'il y a du
 * monde, les admins sont prévenus et on attend que tout le monde soit parti. Jamais pendant une maintenance, un compte
 * à rebours déjà lancé ou une partie.
 *
 * <p>Retour en arrière : le jar en place est gardé dans {@code plugins/LEQG/maj/precedente/}. Si la nouvelle version
 * démarre mal (LEQG plante à son démarrage, ou un module qui marchait avant ne démarre plus), elle se remplace
 * toute seule par la précédente et ne sera plus jamais réinstallée toute seule. Une version qui n'a pas pris (Paper
 * ne l'a pas mise en place, ou l'admin est revenu à la main) est notée et ignorée : jamais de boucle.</p>
 *
 * <p>Thread principal, sauf la vérification elle-même ({@link Verification}, hors du thread principal).</p>
 */
public final class MajAuto implements Listener {

    /** Qui lance le compte à rebours du redémarrage automatique (affiché dans la console et le journal Discord). */
    public static final String PAR = "LEQG (mise à jour automatique)";
    static final String ETAT = "etat.properties";
    /** Le compte à rebours du redémarrage automatique (serveur vide). */
    static final long COMPTE_A_VIDE_SECONDES = 10;
    /** Le compte à rebours de leqg maj installer quand des joueurs sont là (sauf durée donnée). */
    static final long COMPTE_AVEC_JOUEURS_SECONDES = 300;
    /** Trop d'échecs réseau d'affilée sans aucune réussite depuis ce temps : un avertissement dans leqg diag. */
    static final long ALERTE_SANS_SUCCES_MS = 2L * 24 * 3600 * 1000;
    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private final LeqgPlugin plugin;
    private final Path dossier;
    private ReglagesMaj reglages;
    private EtatMaj etat;
    private @Nullable BukkitTask tache;
    private long prochaineVerification;
    private boolean verificationEnCours;
    /** Depuis quand le serveur est vide (ms), -1 s'il y a du monde. */
    private long videDepuis = -1;
    private DecisionRedemarrage.Action derniereAction = DecisionRedemarrage.Action.RIEN;

    public MajAuto(LeqgPlugin plugin) {
        this.plugin = plugin;
        this.dossier = new File(plugin.getDataFolder(), "maj").toPath();
        this.reglages = lireReglages();
        this.etat = EtatMaj.lire(dossier.resolve(ETAT));
    }

    private ReglagesMaj lireReglages() {
        return ReglagesMaj.lire(plugin.getConfig().getConfigurationSection("maj"), w -> { });
    }

    public ReglagesMaj reglages() {
        return reglages;
    }

    private String version() {
        return plugin.getPluginMeta().getVersion();
    }

    private File jarEnPlace() {
        return plugin.jarFile();
    }

    private @Nullable File fichierUpdate() {
        File d = Bukkit.getUpdateFolderFile();
        return d == null ? null : new File(d, jarEnPlace().getName());
    }

    private void sauver() {
        if (!etat.ecrire(dossier.resolve(ETAT))) {
            plugin.getLogger().warning("⚠ Mise à jour automatique : impossible d'écrire plugins/LEQG/maj/" + ETAT);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Démarrage : la mise à jour précédente a-t-elle pris ?
    // ════════════════════════════════════════════════════════════

    /**
     * Fin du démarrage de LEQG : si une mise à jour attendait, a-t-elle pris ? Puis démarre les vérifications.
     *
     * @param modulesActifs modules démarrés sans erreur
     * @param modeSecurite  data.yml illisible : on ne revient pas en arrière (ce n'est pas la faute de la version)
     */
    public void demarrer(List<String> modulesActifs, boolean modeSecurite) {
        EtatMaj.Attente avant = etat.attente;
        try {
            bilanAuDemarrage(modulesActifs, modeSecurite);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Mise à jour automatique : bilan du démarrage", t);
        }
        try {
            // l'admin a remis une version plus ancienne à la main : celle qu'il a retirée ne revient pas toute seule
            String v = version();
            String retiree = revenueALaMain(etat.tourne, v, avant);
            if (retiree != null && !etat.echouees.contains(retiree) && etat.ecartees.add(retiree)) {
                plugin.getLogger().info("Mise à jour automatique : LEQG est revenu à la main de la " + retiree + " à la "
                        + v + " ; la " + retiree + " ne sera plus installée toute seule (leqg maj installer pour la"
                        + " reprendre ; les versions suivantes, oui).");
            }
            etat.tourne = v;
            sauver();
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Mise à jour automatique : version au démarrage", t);
        }
        long delai = Math.min(30, reglages.delaiSecondes());
        prochaineVerification = System.currentTimeMillis() + delai * 1000L;
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            videDepuis = System.currentTimeMillis();
        }
        tache = Bukkit.getScheduler().runTaskTimer(plugin, this::tic, 40L, 40L);
        plugin.getLogger().info(reglages.auto()
                ? "Mise à jour automatique : en marche (vérification dans " + delai + " s, puis toutes les "
                + TextUtil.count(reglages.heures(), "heure", "heures") + ")."
                : "Mise à jour automatique : coupée (" + (reglages.source().isEmpty() ? "config.yml, maj.auto: false"
                : reglages.source()) + ").");
    }

    private void bilanAuDemarrage(List<String> modulesActifs, boolean modeSecurite) {
        EtatMaj.Attente a = etat.attente;
        if (a == null) {
            return;
        }
        String v = version();
        if (v.equals(a.vers())) {
            if (a.retour()) {
                plugin.getLogger().warning("⚠ Mise à jour automatique : LEQG est revenu à la " + v + " (la " + a.de()
                        + " démarrait mal ; elle ne sera plus installée toute seule).");
                etat.attente = null;
                sauver();
                return;
            }
            List<String> manquants = new ArrayList<>();
            for (String m : a.modules()) {
                if (!modulesActifs.contains(m)) {
                    manquants.add(m);
                }
            }
            if (!manquants.isEmpty() && !modeSecurite) {
                String raison = TextUtil.plural(manquants.size(), "le module ", "les modules ") + String.join(", ", manquants)
                        + TextUtil.plural(manquants.size(), " ne démarre plus", " ne démarrent plus");
                if (revenir(plugin, etat, dossier, raison)) {
                    sauver();
                    return;
                }
            }
            plugin.getLogger().info("✔ Mise à jour automatique réussie : LEQG " + a.de() + " → " + v + ".");
            etat.precedente = a.de();
            etat.attente = null;
            etat.retourArriere = "";
            sauver();
            return;
        }
        // une autre version tourne : la mise à jour n'a pas pris (ou n'a pas encore eu de redémarrage)
        File up = fichierUpdate();
        if (up != null && up.isFile() && shaDe(up).equals(a.sha256())) {
            if (!paperNeLaPasMiseEnPlace(true, jvmDemarreeLe(), a.date())) {
                return; // pas encore de redémarrage (rechargement du plugin) : elle attend toujours
            }
            // le serveur a redémarré mais Paper n'a pas mis le fichier en place : sans ça, on redémarrerait en boucle
            try {
                Files.deleteIfExists(up.toPath());
            } catch (IOException | RuntimeException ignored) {
                // tant pis : sans attente, rien ne redémarre plus pour lui
            }
            if (a.retour()) {
                plugin.getLogger().severe("⚠ Mise à jour automatique : le retour à la " + a.vers() + " n'a pas pris au"
                        + " redémarrage (LEQG tourne toujours en " + v + ") : remets l'ancien LEQG.jar à la main (guide"
                        + " Minestrator, partie 14, « Revenir en arrière »).");
            } else {
                etat.echouees.add(a.vers());
                etat.retourArriere = a.vers() + " → " + v;
                plugin.getLogger().warning("⚠ Mise à jour automatique : la " + a.vers() + " n'a pas été mise en place au"
                        + " redémarrage (LEQG tourne toujours en " + v + ") ; elle ne sera plus installée toute seule"
                        + " (leqg maj installer pour réessayer).");
            }
            etat.attente = null;
            sauver();
            return;
        }
        if (!a.retour() && JarEnMemoire.comparerVersions(v, a.vers()) < 0) {
            etat.echouees.add(a.vers());
            etat.retourArriere = a.vers() + " → " + v;
            plugin.getLogger().warning("⚠ Mise à jour automatique : la " + a.vers() + " n'a pas pris (LEQG tourne en " + v
                    + ") ; elle ne sera plus installée toute seule (leqg maj installer pour réessayer).");
        }
        etat.attente = null;
        sauver();
    }

    /**
     * Logique pure (testée) : LEQG tournait en {@code tourne} au démarrage d'avant et tourne maintenant en une version
     * plus ancienne, sans retour en arrière automatique : l'admin a remis l'ancien jar à la main. @return la version
     * qu'il a retirée (à ne plus installer toute seule), sinon null
     */
    static @Nullable String revenueALaMain(@Nullable String tourne, String v, @Nullable EtatMaj.Attente attente) {
        if (tourne == null || JarEnMemoire.comparerVersions(v, tourne) >= 0) {
            return null;
        }
        if (attente != null && attente.retour()) {
            return null; // retour en arrière automatique : déjà noté « échouée »
        }
        return tourne;
    }

    /** L'hébergeur relance le serveur arrêté par LEQG (redemarrage.fin n'est pas « arret »). */
    private static boolean hebergeurRelance(LeqgPlugin plugin) {
        try {
            return hebergeurRelance(plugin.getConfig().getConfigurationSection("redemarrage"));
        } catch (Throwable ex) {
            return true; // comme le fichier livré
        }
    }

    /** Logique pure (testée) : avec « redemarrage.fin: arret », personne ne relancerait le serveur arrêté. */
    static boolean hebergeurRelance(@Nullable org.bukkit.configuration.ConfigurationSection redemarrage) {
        return RestartCountdown.endOf(redemarrage) != RestartCountdown.End.ARRET;
    }

    /**
     * Logique pure (testée) : la version tout juste téléchargée a été refusée (leqg maj annuler) ou notée échouée
     * pendant son téléchargement : on ne la garde pas (sauf leqg maj installer).
     */
    static boolean refuseePendantLeTelechargement(String version, boolean forcer, java.util.Set<String> ecartees,
                                                  java.util.Set<String> echouees) {
        return !forcer && (ecartees.contains(version) || echouees.contains(version));
    }

    /** Quand la machine Java (donc le serveur) a démarré, en ms. */
    private static long jvmDemarreeLe() {
        try {
            return java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime();
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Logique pure (testée) : notre fichier est encore dans plugins/update/ alors qu'une autre version tourne. Si le
     * serveur a redémarré depuis qu'il y a été posé, Paper ne l'a pas mis en place (il ne le fera pas mieux la fois
     * suivante) : on abandonne au lieu de redémarrer en boucle. Sinon c'est un simple rechargement du plugin.
     */
    static boolean paperNeLaPasMiseEnPlace(boolean notreFichierEncoreLa, long jvmDemarreeLe, long poseeLe) {
        return notreFichierEncoreLa && jvmDemarreeLe > 0 && poseeLe > 0 && jvmDemarreeLe > poseeLe;
    }

    /**
     * Remet la version précédente ({@code maj/precedente/LEQG.jar}) dans plugins/update/ : elle sera en place au
     * prochain redémarrage. La version qui tourne est notée « échouée ». @return false si c'est impossible
     */
    static boolean revenir(LeqgPlugin plugin, EtatMaj etat, Path dossier, String raison) {
        EtatMaj.Attente a = etat.attente;
        String v = plugin.getPluginMeta().getVersion();
        Logger log = plugin.getLogger();
        Path prec = dossier.resolve(Verification.PRECEDENTE).resolve("LEQG.jar");
        String pv = null;
        try {
            pv = Files.readString(dossier.resolve(Verification.PRECEDENTE).resolve("version.txt"), StandardCharsets.UTF_8).strip();
        } catch (IOException | RuntimeException ignored) {
            // pas de version précédente notée
        }
        File updateDir = Bukkit.getUpdateFolderFile();
        if (a == null || !Files.isRegularFile(prec) || pv == null || !pv.equals(a.de()) || updateDir == null) {
            log.severe("⚠ La " + v + " de LEQG démarre mal (" + raison + ") et l'ancienne version n'est pas disponible :"
                    + " pose à la main l'ancien LEQG.jar (guide Minestrator, partie 14, « Revenir en arrière »).");
            return false;
        }
        try {
            Files.createDirectories(updateDir.toPath());
            File cible = new File(updateDir, plugin.jarFile().getName());
            Path tmp = dossier.resolve("retour.tmp");
            Files.copy(prec, tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            EtatMaj.deplacer(tmp, cible.toPath());
            String sha = shaDe(cible);
            etat.echouees.add(v);
            etat.retourArriere = v + " → " + pv;
            etat.attente = new EtatMaj.Attente(v, pv, sha, a.modules(), System.currentTimeMillis(), true);
            log.severe("⚠ La " + v + " de LEQG démarre mal (" + raison + ") : l'ancienne version (" + pv + ") est remise"
                    + " en place, elle repartira au prochain redémarrage (tout seul dès que le serveur est vide). La " + v
                    + " ne sera plus installée toute seule.");
            return true;
        } catch (IOException | RuntimeException e) {
            log.log(Level.SEVERE, "Retour à la version précédente de LEQG impossible", e);
            return false;
        }
    }

    /**
     * LEQG a planté pendant son démarrage. Si c'est une version tout juste installée par la mise à jour automatique,
     * la précédente est remise en place et le serveur redémarre dès qu'il est vide (un fil à part : LEQG ne tourne
     * plus). Ne lève jamais d'exception.
     */
    public static void secours(LeqgPlugin plugin, Throwable cause) {
        try {
            Path dossier = new File(plugin.getDataFolder(), "maj").toPath();
            EtatMaj etat = EtatMaj.lire(dossier.resolve(ETAT));
            EtatMaj.Attente a = etat.attente;
            String v = plugin.getPluginMeta().getVersion();
            if (a == null || a.retour() || !v.equals(a.vers())) {
                return;
            }
            if (!revenir(plugin, etat, dossier, "plantage au démarrage : " + cause.getClass().getSimpleName())) {
                return;
            }
            etat.ecrire(dossier.resolve(ETAT));
            if (!hebergeurRelance(plugin)) {
                // redemarrage.fin: arret : l'hébergeur ne relancerait pas le serveur ; l'ancienne version sera en place
                // au prochain démarrage fait par l'admin
                plugin.getLogger().severe("⚠ redemarrage.fin: arret : le serveur ne s'arrête pas tout seul. Redémarre-le"
                        + " quand tu veux : l'ancienne version de LEQG sera alors en place.");
                return;
            }
            Thread t = new Thread(() -> {
                int vide = 0;
                while (vide < 2) {
                    try {
                        Thread.sleep(30_000L);
                    } catch (InterruptedException e) {
                        return;
                    }
                    vide = Bukkit.getOnlinePlayers().isEmpty() ? vide + 1 : 0;
                }
                plugin.getLogger().warning("Redémarrage pour remettre l'ancienne version de LEQG (le serveur est vide).");
                Bukkit.shutdown();
            }, "LEQG-retour-arriere");
            t.setDaemon(true);
            t.start();
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Retour en arrière après le plantage de LEQG impossible", t);
        }
    }

    /** {@code leqg reload} : relit les réglages. */
    public void recharger() {
        ReglagesMaj avant = reglages;
        reglages = lireReglages();
        if (!avant.auto() && reglages.auto()) {
            prochaineVerification = System.currentTimeMillis() + 5_000L;
        } else if (avant.heures() != reglages.heures() && etat.verifieLe > 0) {
            prochaineVerification = etat.verifieLe + reglages.heures() * 3_600_000L;
        }
    }

    public void arreter() {
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Toutes les 2 s : vérifier quand c'est l'heure, redémarrer quand le serveur est vide
    // ════════════════════════════════════════════════════════════

    private void tic() {
        long now = System.currentTimeMillis();
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            if (videDepuis < 0) {
                videDepuis = now;
            }
        } else {
            videDepuis = -1;
        }
        prochaineVerification = prochaineBornee(prochaineVerification, now, reglages.heures());
        if (reglages.auto() && !verificationEnCours && now >= prochaineVerification) {
            verifier(null, false, null);
        }
        EtatMaj.Attente a = etat.attente;
        if (a != null && !a.retour()) {
            File up = fichierUpdate();
            if (up == null || !up.isFile()) {
                // quelqu'un a retiré le fichier : on n'insiste pas
                plugin.getLogger().info("Mise à jour automatique : plugins/update/" + jarEnPlace().getName() + " a été retiré"
                        + " à la main ; la " + a.vers() + " ne sera pas installée (leqg maj installer pour la reprendre).");
                etat.ecartees.add(a.vers());
                etat.attente = null;
                sauver();
                return;
            }
        }
        if (!reglages.auto() && (a == null || !a.retour())) {
            return; // coupée : seul « leqg maj installer » redémarre (un retour en arrière, lui, se fait toujours)
        }
        DecisionRedemarrage.Action action = DecisionRedemarrage.decider(situation(now));
        derniereAction = action;
        if (action == DecisionRedemarrage.Action.REDEMARRER) {
            EtatMaj.Attente at = etat.attente;
            String vers = at == null ? "?" : at.vers();
            plugin.getLogger().info("Mise à jour automatique : le serveur est vide, redémarrage dans "
                    + RestartTime.format(COMPTE_A_VIDE_SECONDES) + " pour mettre en place LEQG " + vers + ".");
            plugin.countdown().start(COMPTE_A_VIDE_SECONDES, raison(at), PAR,
                    RestartCountdown.Plan.simple(RestartCountdown.End.REDEMARRAGE));
        }
    }

    /**
     * Logique pure (testée) : l'horloge de la machine a reculé (prochaine vérification plus loin que l'intervalle) :
     * on vérifie maintenant au lieu d'attendre des jours.
     */
    static long prochaineBornee(long prochaine, long now, int heures) {
        return prochaine - now > heures * 3_600_000L + 60_000L ? now : prochaine;
    }

    /** Une phrase des notes suivie de notre point : pas de « .. ». */
    static String sansPoint(String t) {
        return t.endsWith(".") && !t.endsWith("...") ? t.substring(0, t.length() - 1) : t;
    }

    private static String raison(@Nullable EtatMaj.Attente a) {
        if (a == null) {
            return "mise à jour de LEQG";
        }
        return a.retour() ? "retour à LEQG " + a.vers() : "mise à jour de LEQG (" + a.vers() + ")";
    }

    /** Une mise à jour vérifiée attend dans plugins/update/ (c'est bien le fichier que nous y avons posé). */
    public boolean prete() {
        EtatMaj.Attente a = etat.attente;
        File up = fichierUpdate();
        if (a == null || up == null) {
            return false;
        }
        JarEnMemoire.SurDisque d = JarEnMemoire.surDisque(up);
        return d.etat() == JarEnMemoire.Etat.NOUVEAU && a.vers().equals(d.version());
    }

    private DecisionRedemarrage.Situation situation(long now) {
        boolean maintenance = plugin.moderation() != null && plugin.moderation().maintenance().active();
        boolean partie = false;
        try {
            if (plugin.isModuleActive("minijeux") && plugin.miniJeux().partiesEnCours() > 0) {
                partie = true;
            }
            if (plugin.isModuleActive("loupgarou") && plugin.loupGarou().partie() != null
                    && plugin.loupGarou().partie().lancee() && !plugin.loupGarou().partie().pause()) {
                partie = true;
            }
        } catch (Throwable t) {
            partie = true; // dans le doute, on n'interrompt rien
        }
        RestartCountdown c = plugin.countdown();
        int heure = ZonedDateTime.now(PARIS).getHour();
        return new DecisionRedemarrage.Situation(prete(), Bukkit.getOnlinePlayers().size(), c != null && c.isActive(),
                maintenance, partie, c != null && c.end() == RestartCountdown.End.ARRET, reglages.mode(), heure,
                reglages.heureNuit(), videDepuis < 0 ? -1 : now - videDepuis, reglages.delaiSecondes() * 1000L);
    }

    /** Un joueur arrive pendant le compte à rebours du redémarrage automatique : on l'annule (on ne coupe jamais une partie). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        videDepuis = -1;
        RestartCountdown c = plugin.countdown();
        if (c != null && c.isActive() && PAR.equals(c.requestedBy()) && c.arretEnCours() == null) {
            c.remplacerSansAnnonce(PAR, "un joueur arrive (" + event.getPlayer().getName() + ")");
            plugin.getLogger().info("Mise à jour automatique : " + event.getPlayer().getName() + " arrive, le redémarrage"
                    + " attendra que le serveur soit de nouveau vide.");
            derniereAction = DecisionRedemarrage.Action.RIEN;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Vérification (hors du thread principal), puis son résultat
    // ════════════════════════════════════════════════════════════

    /**
     * Lance une vérification. {@code forcer} : leqg maj installer (passe outre « auto: false », les échecs et les
     * refus). {@code apres} : appelé sur le thread principal avec le résultat.
     */
    public void verifier(@Nullable CommandSender qui, boolean forcer, @Nullable Consumer<Verification.Resultat> apres) {
        if (verificationEnCours) {
            if (qui != null) {
                plugin.msg().send(qui, "<gray>Une vérification est déjà en cours, réessaie dans un instant.");
            }
            return;
        }
        File up = Bukkit.getUpdateFolderFile();
        if (up == null) {
            return;
        }
        verificationEnCours = true;
        EtatMaj.Attente a = etat.attente;
        Verification v = new Verification(reglages.url(), version(), jarEnPlace(), up, dossier.toFile(),
                a == null || a.retour() ? null : a.sha256(), java.util.Set.copyOf(etat.echouees),
                java.util.Set.copyOf(etat.ecartees), forcer,
                f -> JarEnMemoire.surDisque(f).etat() == JarEnMemoire.Etat.PAREIL, reglages.auto());
        // un retour en arrière en attente : on ne télécharge rien par-dessus
        if (a != null && a.retour()) {
            verificationEnCours = false;
            prochaineVerification = System.currentTimeMillis() + reglages.heures() * 3_600_000L;
            if (qui != null) {
                plugin.msg().send(qui, "<gold>Un retour à la " + a.vers() + " attend le redémarrage : rien d'autre ne sera"
                        + " téléchargé d'ici là.");
            }
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Verification.Resultat r = v.executer();
            Bukkit.getScheduler().runTask(plugin, () -> {
                verificationEnCours = false;
                try {
                    appliquer(r, qui, forcer);
                    if (apres != null) {
                        apres.accept(r);
                    }
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "Mise à jour automatique : résultat de la vérification", t);
                }
            });
        });
    }

    private void appliquer(Verification.Resultat r, @Nullable CommandSender qui, boolean forcer) {
        long now = System.currentTimeMillis();
        etat.verifieLe = now;
        etat.verifieResultat = r.type().name();
        prochaineVerification = now + reglages.heures() * 3_600_000L;
        Manifeste m = r.manifeste();
        if (m != null) {
            etat.vueVersion = m.version();
            etat.vueNotes = m.notes();
            etat.vueAuto = m.auto();
        }
        if (r.type() == Verification.Type.RESEAU) {
            etat.echecsReseau++;
        } else if (r.type() != Verification.Type.ERREUR) {
            etat.echecsReseau = 0;
            etat.dernierSucces = now;
        }
        Logger log = plugin.getLogger();
        switch (r.type()) {
            case TELECHARGEE -> {
                if (refuseePendantLeTelechargement(m.version(), forcer, etat.ecartees, etat.echouees)) {
                    // refusée (leqg maj annuler) pendant le téléchargement : on retire ce qui vient d'être posé
                    File up = fichierUpdate();
                    try {
                        if (up != null && up.isFile() && shaDe(up).equals(r.sha256())) {
                            Files.delete(up.toPath());
                        }
                    } catch (IOException | RuntimeException ignored) {
                        // tant pis : sans attente, rien ne redémarre pour elle
                    }
                    log.info("Mise à jour automatique : la " + m.version() + " a été refusée pendant son téléchargement :"
                            + " retirée de plugins/update/.");
                    sauver();
                    break;
                }
                etat.attente = new EtatMaj.Attente(version(), m.version(), r.sha256(), modulesActifs(), now, false);
                etat.ecartees.remove(m.version());
                etat.echouees.remove(m.version());
                etat.precedente = version();
                log.info("Mise à jour automatique : LEQG " + m.version() + " téléchargée et vérifiée (plugins/update/"
                        + jarEnPlace().getName() + ")" + (m.notes().isEmpty() ? "" : " — " + sansPoint(m.notes())) + ".");
                derniereAction = DecisionRedemarrage.Action.RIEN;
                sauver();
                annoncer();
            }
            case DEJA_PRETE, A_JOUR, ABSENT -> {
                if (r.type() == Verification.Type.A_JOUR) {
                    log.fine("Mise à jour automatique : à jour.");
                }
                sauver();
            }
            case MANUELLE -> {
                if (!m.version().equals(etat.annoncee)) {
                    log.info("Mise à jour automatique : la " + m.version() + " de LEQG est sortie mais demande une étape à"
                            + " la main (guide Minestrator, partie 14)" + (m.notes().isEmpty() ? "" : " : " + sansPoint(m.notes())) + ".");
                    annoncerAuxAdmins(ligneManuelle(m));
                    etat.annoncee = m.version();
                }
                sauver();
            }
            case DISPONIBLE -> {
                if (!m.version().equals(etat.annoncee)) {
                    log.info("Mise à jour automatique coupée : la " + m.version() + " de LEQG est sortie (leqg maj installer"
                            + " pour l'installer)" + (m.notes().isEmpty() ? "" : " : " + sansPoint(m.notes())) + ".");
                    etat.annoncee = m.version();
                }
                sauver();
            }
            case RESEAU, ERREUR, REFUSEE, BLOQUEE, IGNOREE -> {
                String t = "Mise à jour automatique : " + r.message() + ".";
                if (r.type() == Verification.Type.REFUSEE) {
                    log.warning("⚠ " + t);
                } else {
                    log.info(t);
                }
                sauver();
            }
        }
        if (qui != null) {
            plugin.msg().send(qui, "<gray>Vérification : <white><t></white>.", Msg.p("t", resumeResultat(r)));
        }
    }

    private List<String> modulesActifs() {
        List<String> l = new ArrayList<>();
        plugin.moduleStatus().forEach((id, ok) -> {
            if (ok) {
                l.add(id);
            }
        });
        return l;
    }

    static String resumeResultat(Verification.Resultat r) {
        return switch (r.type()) {
            case ABSENT -> "aucune version publiée pour l'instant";
            case A_JOUR -> "tu as déjà la dernière version";
            case TELECHARGEE -> "la " + r.manifeste().version() + " est téléchargée et prête";
            case DEJA_PRETE -> "la " + r.manifeste().version() + " est déjà prête";
            case RESEAU -> "site injoignable (" + r.message() + "), nouvel essai plus tard";
            case DISPONIBLE -> "la " + r.manifeste().version() + " est sortie ; la mise à jour automatique est coupée :"
                    + " leqg maj installer pour l'installer";
            default -> r.message();
        };
    }

    // ════════════════════════════════════════════════════════════
    //  Messages aux admins
    // ════════════════════════════════════════════════════════════

    private void annoncer() {
        List<String> l = lignesAdmin();
        if (l.isEmpty()) {
            return;
        }
        for (String s : l) {
            plugin.getLogger().info(s);
            annoncerAuxAdmins(s);
        }
    }

    private void annoncerAuxAdmins(String t) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("leqg.admin")) {
                plugin.msg().send(p, "<aqua>ℹ <white><t>", Msg.p("t", t));
            }
        }
    }

    private static String ligneManuelle(Manifeste m) {
        return "La " + m.version() + " de LEQG est sortie, mais elle demande une étape à la main : suis le guide"
                + " Minestrator, partie 14" + (m.notes().isEmpty() ? "." : " (" + m.notes() + ").");
    }

    /** Ce qu'un admin doit savoir en arrivant (et ce qui est annoncé quand ça change). Liste vide si rien. */
    public List<String> lignesAdmin() {
        List<String> l = new ArrayList<>();
        EtatMaj.Attente a = etat.attente;
        if (a != null && prete()) {
            String quand = switch (reglages.mode()) {
                case JAMAIS -> "au prochain redémarrage (leqg maj installer pour redémarrer maintenant)";
                case NUIT -> "dès que le serveur sera vide vers " + reglages.heureNuit() + " h (leqg maj installer pour"
                        + " le faire maintenant)";
                default -> "dès que plus personne ne joue (leqg maj installer pour le faire maintenant, leqg"
                        + " maj annuler pour la refuser)";
            };
            if (plugin.countdown() != null && plugin.countdown().end() == RestartCountdown.End.ARRET
                    && reglages.mode() != ReglagesMaj.Mode.JAMAIS) {
                quand = "au prochain redémarrage (redemarrage.fin: arret : LEQG ne redémarre pas tout seul ; leqg maj"
                        + " installer quand tu veux)";
            }
            if (!reglages.auto()) {
                quand = "au prochain redémarrage (leqg maj installer pour redémarrer maintenant)";
            }
            l.add(a.retour() ? "LEQG revient à la " + a.vers() + " (la " + a.de() + " démarrait mal) : l'ancienne version"
                    + " sera remise " + quand + "." : "La " + a.vers() + " de LEQG est prête : elle s'installera "
                    + (quand.startsWith("dès que plus personne") ? "toute seule " : "") + quand + ".");
        } else if (etat.vueVersion != null && !etat.vueAuto
                && JarEnMemoire.comparerVersions(etat.vueVersion, version()) > 0) {
            l.add("La " + etat.vueVersion + " de LEQG est sortie, mais elle demande une étape à la main : suis le guide"
                    + " Minestrator, partie 14" + (etat.vueNotes.isEmpty() ? "." : " (" + etat.vueNotes + ")."));
        }
        if (!etat.retourArriere.isEmpty() && dernierEchecActuel()) {
            l.add("⚠ Mise à jour automatique : retour en arrière (" + etat.retourArriere + ") ; la version qui démarrait mal"
                    + " ne sera plus installée toute seule.");
        }
        return l;
    }

    /** Le dernier échec concerne encore la dernière version publiée (sinon c'est de l'histoire ancienne). */
    private boolean dernierEchecActuel() {
        String v = etat.vueVersion;
        return v == null || etat.echouees.contains(v);
    }

    /** L'admin arrive : ce qu'il doit savoir de la mise à jour (3 s après, avec les autres messages). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoinAdmin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (!p.hasPermission("leqg.admin")) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                for (String s : lignesAdmin()) {
                    plugin.msg().send(p, "<aqua>ℹ <white><t>", Msg.p("t", s));
                }
            }
        }, 60L);
    }

    /** Le fichier de plugins/update/ est celui posé par la mise à jour automatique (leqg diag le dit à sa façon). */
    public boolean fichierUpdateEstLeNotre() {
        return etat.attente != null && prete();
    }

    // ════════════════════════════════════════════════════════════
    //  leqg diag
    // ════════════════════════════════════════════════════════════

    public Diagnostics.Line ligneDiag() {
        long now = System.currentTimeMillis();
        EtatMaj.Attente a = etat.attente;
        if (!etat.retourArriere.isEmpty() && dernierEchecActuel()) {
            return new Diagnostics.Line(Diagnostics.Level.WARN, "Mise à jour automatique : retour en arrière ("
                    + etat.retourArriere + ") — la version qui démarrait mal ne sera plus installée toute seule"
                    + " (leqg maj installer pour réessayer, voir la console)");
        }
        if (a != null && prete()) {
            return new Diagnostics.Line(Diagnostics.Level.INFO, lignesAdmin().getFirst());
        }
        if (!reglages.auto()) {
            String sortie = "DISPONIBLE".equals(etat.verifieResultat) && etat.vueVersion != null
                    && JarEnMemoire.comparerVersions(etat.vueVersion, version()) > 0
                    ? "la " + etat.vueVersion + " est sortie, leqg maj installer pour l'installer"
                    : "leqg maj verifier pour regarder s'il y a une nouvelle version";
            return new Diagnostics.Line(Diagnostics.Level.INFO, "Mise à jour automatique coupée ("
                    + (reglages.source().isEmpty() ? "config.yml, maj.auto: false" : reglages.source()) + ") : " + sortie);
        }
        String quand = etat.verifieLe <= 0 ? "" : " (vérifié il y a " + duree(now - etat.verifieLe) + ")";
        if (etat.verifieLe <= 0) {
            return new Diagnostics.Line(Diagnostics.Level.INFO, "Mise à jour automatique : première vérification dans un"
                    + " instant");
        }
        String r = etat.verifieResultat;
        if ("RESEAU".equals(r) || "ERREUR".equals(r)) {
            boolean alerte = etat.echecsReseau >= 3 && (etat.dernierSucces <= 0
                    ? false : now - etat.dernierSucces > ALERTE_SANS_SUCCES_MS);
            return new Diagnostics.Line(alerte ? Diagnostics.Level.WARN : Diagnostics.Level.INFO,
                    "Mise à jour automatique : dernière vérification impossible" + quand + ", nouvel essai dans "
                            + duree(Math.max(0, prochaineVerification - now)));
        }
        if ("ABSENT".equals(r)) {
            return new Diagnostics.Line(Diagnostics.Level.INFO, "Mise à jour automatique en marche : aucune version"
                    + " publiée pour l'instant" + quand);
        }
        if ("MANUELLE".equals(r) && etat.vueVersion != null) {
            return new Diagnostics.Line(Diagnostics.Level.INFO, "La " + etat.vueVersion + " de LEQG demande une étape à la"
                    + " main (guide Minestrator, partie 14)" + (etat.vueNotes.isEmpty() ? "" : " : " + etat.vueNotes));
        }
        if ("BLOQUEE".equals(r) || "IGNOREE".equals(r) || "REFUSEE".equals(r)) {
            return new Diagnostics.Line(Diagnostics.Level.INFO, "Mise à jour automatique : la " + etat.vueVersion
                    + " n'est pas installée" + quand + " (leqg maj pour savoir pourquoi)");
        }
        return new Diagnostics.Line(Diagnostics.Level.OK, "Mise à jour automatique en marche : LEQG " + version()
                + " est la dernière version" + quand);
    }

    /** « 5 minutes », « 2 heures et 10 minutes », « 3 jours ». */
    static String duree(long ms) {
        long min = Math.max(0, ms / 60_000L);
        if (min < 1) {
            return "moins d'une minute";
        }
        if (min < 60) {
            return TextUtil.count(min, "minute", "minutes");
        }
        long h = min / 60;
        if (h < 48) {
            long reste = min % 60;
            return TextUtil.count(h, "heure", "heures") + (reste == 0 ? "" : " et " + TextUtil.count(reste, "minute", "minutes"));
        }
        return TextUtil.count(h / 24, "jour", "jours");
    }

    // ════════════════════════════════════════════════════════════
    //  leqg maj [verifier|installer [durée]|annuler]
    // ════════════════════════════════════════════════════════════

    public Subcommand commande() {
        return new Subcommand("maj", "[verifier|installer [durée]|annuler]",
                "Mise à jour automatique de LEQG : état, vérifier maintenant, installer, refuser") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                String q = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT)
                        .replace("é", "e").replace("è", "e");
                switch (q) {
                    case "", "etat", "info" -> etat(sender);
                    case "verifier", "verif", "check" -> {
                        plugin.msg().send(sender, "<gray>Vérification en cours…");
                        verifier(sender, false, null);
                    }
                    case "installer", "install", "maintenant" -> installer(sender, args);
                    case "annuler", "refuser", "non" -> annuler(sender);
                    default -> plugin.msg().send(sender, "<red>Usage : <white>leqg maj [verifier|installer [durée]|annuler]");
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return args.length == 1 ? LeqgCommand.filter(List.of("verifier", "installer", "annuler"), args) : List.of();
            }
        };
    }

    private void etat(CommandSender s) {
        long now = System.currentTimeMillis();
        plugin.msg().send(s, "<gold><bold>Mise à jour automatique de LEQG</bold>");
        plugin.msg().raw(s, " <gray>En place :</gray> <white><v></white>", Msg.p("v", version()));
        plugin.msg().raw(s, " <gray>Réglage :</gray> <white><r></white>", Msg.p("r", !reglages.auto()
                ? "coupée (" + (reglages.source().isEmpty() ? "maj.auto: false" : reglages.source()) + ")"
                : switch (reglages.mode()) {
                    case JAMAIS -> "téléchargement tout seul, redémarrage à la main (maj.redemarrer: jamais)";
                    case NUIT -> "tout seul, redémarrage vers " + reglages.heureNuit() + " h si le serveur est vide";
                    default -> "tout seul, redémarrage dès que le serveur est vide";
                }));
        plugin.msg().raw(s, " <gray>Dernière version publiée :</gray> <white><v></white>", Msg.p("v",
                etat.vueVersion == null ? "pas encore vue" : etat.vueVersion + (etat.vueAuto ? "" : " (étape à la main)")
                        + (etat.vueNotes.isEmpty() ? "" : " — " + etat.vueNotes)));
        EtatMaj.Attente a = etat.attente;
        plugin.msg().raw(s, " <gray>Téléchargée :</gray> <white><v></white>", Msg.p("v", a == null ? "rien en attente"
                : (a.retour() ? "retour à la " + a.vers() : a.vers()) + (prete() ? ", prête dans plugins/update/" : ", fichier absent")));
        plugin.msg().raw(s, " <gray>Dernière vérification :</gray> <white><v></white>", Msg.p("v", etat.verifieLe <= 0
                ? "pas encore" : "il y a " + duree(now - etat.verifieLe) + " (" + libelle(etat.verifieResultat) + ")"));
        if (reglages.auto()) {
            plugin.msg().raw(s, " <gray>Prochaine vérification :</gray> <white><v></white>", Msg.p("v",
                    "dans " + duree(Math.max(0, prochaineVerification - now))));
        }
        if (!etat.echouees.isEmpty()) {
            plugin.msg().raw(s, " <gray>Versions qui ont échoué (plus installées toutes seules) :</gray> <white><v></white>",
                    Msg.p("v", String.join(", ", etat.echouees)));
        }
        if (!etat.ecartees.isEmpty()) {
            plugin.msg().raw(s, " <gray>Versions refusées :</gray> <white><v></white>", Msg.p("v", String.join(", ", etat.ecartees)));
        }
        if (Files.isRegularFile(dossier.resolve(Verification.PRECEDENTE).resolve("LEQG.jar"))) {
            plugin.msg().raw(s, " <gray>Version précédente gardée :</gray> <white><v></white> <dark_gray>(plugins/LEQG/maj/precedente/)",
                    Msg.p("v", etat.precedente == null ? "oui" : etat.precedente));
        }
    }

    private static String libelle(String type) {
        return switch (type) {
            case "A_JOUR" -> "à jour";
            case "ABSENT" -> "aucune version publiée";
            case "RESEAU" -> "site injoignable";
            case "ERREUR" -> "manifeste illisible ou adresse refusée";
            case "MANUELLE" -> "étape à la main";
            case "DISPONIBLE" -> "nouvelle version, pas téléchargée (coupée)";
            case "IGNOREE" -> "version ignorée";
            case "DEJA_PRETE" -> "déjà prête";
            case "BLOQUEE" -> "un autre LEQG.jar attend déjà";
            case "REFUSEE" -> "jar refusé (voir la console)";
            case "TELECHARGEE" -> "téléchargée";
            default -> type.toLowerCase(Locale.ROOT);
        };
    }

    private void installer(CommandSender s, String[] args) {
        RestartCountdown c = plugin.countdown();
        if (c.isActive()) {
            plugin.msg().send(s, "<gold>Un compte à rebours est déjà en cours (<white><t></white>) : la nouvelle version sera en"
                    + " place à sa fin si elle est prête. Sinon : <white>leqg redemarrer annuler</white> puis recommence.",
                    Msg.p("t", c.describe()));
            return;
        }
        long secondes;
        if (args.length >= 2) {
            secondes = RestartTime.parseSeconds(args[1]);
            if (secondes == RestartTime.INVALID || secondes < 1) {
                plugin.msg().send(s, "<red>Durée invalide : <white><d></white> (exemples : 30s, 5m, 1h).", Msg.p("d", args[1]));
                return;
            }
        } else {
            secondes = Bukkit.getOnlinePlayers().isEmpty() ? COMPTE_A_VIDE_SECONDES : COMPTE_AVEC_JOUEURS_SECONDES;
        }
        Runnable lancer = () -> {
            EtatMaj.Attente a = etat.attente;
            if (c.isActive()) {
                return;
            }
            c.start(secondes, raison(a), s instanceof Player p ? p.getName() : "la console");
            plugin.msg().send(s, "<green>✔ Redémarrage dans <white><t></white> pour mettre en place LEQG <white><v></white>.",
                    Msg.p("t", RestartTime.format(secondes)), Msg.p("v", a == null ? "?" : a.vers()));
        };
        if (prete()) {
            lancer.run();
            return;
        }
        plugin.msg().send(s, "<gray>Recherche de la dernière version…");
        verifier(s, true, r -> {
            if (r.type() == Verification.Type.TELECHARGEE || r.type() == Verification.Type.DEJA_PRETE) {
                lancer.run();
            } else if (r.type() == Verification.Type.A_JOUR) {
                plugin.msg().send(s, "<green>✔ LEQG <white><v></white> est déjà la dernière version : rien à installer.",
                        Msg.p("v", version()));
            } else {
                plugin.msg().send(s, "<red>Rien à installer : <white><t></white>.", Msg.p("t", resumeResultat(r)));
            }
        });
    }

    private void annuler(CommandSender s) {
        RestartCountdown c = plugin.countdown();
        boolean compte = false;
        if (c.isActive() && PAR.equals(c.requestedBy())) {
            compte = c.cancel(s instanceof Player p ? p.getName() : "la console");
        }
        EtatMaj.Attente a = etat.attente;
        if (a == null) {
            plugin.msg().send(s, compte ? "<green>✔ Redémarrage automatique annulé." : verificationEnCours
                    ? "<gold>Une vérification est en cours : refais <white>leqg maj annuler</white> dans un instant."
                    : "<gray>Aucune mise à jour en attente.");
            return;
        }
        File up = fichierUpdate();
        try {
            if (up != null && up.isFile() && shaDe(up).equals(a.sha256())) {
                Files.delete(up.toPath());
            }
        } catch (IOException | RuntimeException e) {
            plugin.msg().send(s, "<red>Impossible de retirer plugins/update/<f> : retire-le à la main.",
                    Msg.p("f", jarEnPlace().getName()));
            return;
        }
        etat.attente = null;
        if (!a.retour()) {
            etat.ecartees.add(a.vers());
        }
        sauver();
        derniereAction = DecisionRedemarrage.Action.RIEN;
        plugin.getLogger().info("Mise à jour automatique : la " + a.vers() + " est refusée par " + (s instanceof Player p
                ? p.getName() : "la console") + ".");
        plugin.msg().send(s, "<green>✔ La <white><v></white> ne s'installera pas. <gray>Elle reviendra avec <white>leqg maj"
                + " installer</white>, ou toute seule quand une version plus récente sortira.", Msg.p("v", a.vers()));
    }

    private static String shaDe(File f) {
        try {
            return JarLeqg.sha256(Files.readAllBytes(f.toPath()));
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }
}
