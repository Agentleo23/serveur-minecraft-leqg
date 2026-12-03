package fr.leqg.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.JarEnMemoire;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.admin.RestartCountdown;
import fr.leqg.core.command.DiagSubcommands;
import fr.leqg.core.command.Subcommand;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.event.EvenementsServeur;
import fr.leqg.core.moderation.Maintenance;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.logging.Level;

/**
 * Le module {@code discord} (2.5.0, livraison L1 de docs/dev/DISCORD.md) : une petite API chiffrée que le bot
 * Discord « le QG » interroge pour poster les événements du serveur dans le salon des logs.
 *
 * <ul>
 *   <li>Désactivé par défaut (discord.yml, {@code actif: false}) : rien n'est ouvert ni noté.</li>
 *   <li>Démarre même en mode sécurité (data.yml illisible) : il ne fait que lire, et annonce le mode sécurité.</li>
 *   <li>Journal d'événements {@link JournalEvenements} : démarrage (et après un arrêt brutal), arrêt, arrêt prévu et
 *       annulé, maintenance et sa fin, mise à jour, nouvelle version posée, sanctions (pour le salon de modération
 *       de l'équipe), mode sécurité. Aucune commande n'est journalisée.</li>
 *   <li>Preuve de plantage après coup : {@code discord/battement} réécrit toutes les 30 s, {@code discord/arret-propre}
 *       écrit à l'arrêt ; au démarrage, un battement sans marqueur = arrêt brutal.</li>
 *   <li>{@code leqg reload} : port changé ou module allumé/éteint → l'API est fermée puis rouverte (et le dit).</li>
 * </ul>
 */
public final class DiscordModule implements Module {

    private static final String DOSSIER = "discord";
    private static final String BATTEMENT = "battement";
    private static final String ARRET_PROPRE = "arret-propre";
    private static final String ETAT = "etat.yml";

    private final LeqgPlugin plugin;
    private ReglagesDiscord reglages = ReglagesDiscord.defauts();
    private final List<String> avertissements = new ArrayList<>();

    /** Démarré (module actif) : journal ouvert, tâches en route. */
    private boolean demarre;
    private @Nullable JournalEvenements journal;
    private volatile @Nullable ApiDiscord api;
    private final AntiForceBrute antiForceBrute = new AntiForceBrute();
    private @Nullable Enveloppe.Cles cles;
    private @Nullable String debutSecret;
    private @Nullable String problemeSecret;
    private @Nullable String problemeApi;
    private long debut;
    private final List<BukkitTask> taches = new ArrayList<>();
    private final BiConsumer<String, Map<String, Object>> recepteur = this::noter;
    /** Livraison L2 (2.5.1) : liaison des comptes et stats. */
    private @Nullable DiscordL2 l2;

    /** L'état publié chaque seconde par le thread principal, lu par les fils de l'API (jamais modifié ensuite). */
    private volatile JsonObject etatPublie = new JsonObject();
    /** Nouveau jar posé (vu par la tâche des 5 minutes) : version et endroit, null sinon. */
    private volatile @Nullable String[] jarEnAttente;
    private volatile String dernierJarAnnonce = "";
    /** Dernier « depuis » demandé par le bot (-1 = jamais). */
    private volatile long dernierDepuis = -1;
    /** Constat du démarrage : null (rien), sinon la dernière activité avant un arrêt brutal (ms, 0 = inconnue). */
    private @Nullable Long arretBrutal;

    public DiscordModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "discord";
    }

    @Override
    public boolean demarreEnModeSecurite() {
        return true; // il ne fait que lire, et annonce le mode sécurité au bot
    }

    @Override
    public void enable() {
        lireReglages();
        l2 = new DiscordL2(plugin, dossier(), reglages.dureeCodeMs());
        l2.l4(new DiscordL4(plugin, l2, () -> reglages.carteLien()));
        l2.enregistrerCommande();
        plugin.adminCommand().register(new Commande());
        if (reglages.actif()) {
            demarrer(true);
        }
    }

    @Override
    public void disable() {
        if (demarre) {
            arreter(true);
        }
        if (l2 != null) {
            l2.fermer();
        }
    }

    @Override
    public void reload() {
        ReglagesDiscord avant = reglages;
        lireReglages();
        ReglagesDiscord apres = reglages;
        if (!avant.actif() && apres.actif()) {
            plugin.getLogger().info("[Discord] Module activé (discord.yml).");
            demarrer(false);
        } else if (avant.actif() && !apres.actif()) {
            arreter(false);
            plugin.getLogger().info("[Discord] Module désactivé (discord.yml) : l'API est fermée.");
        } else if (apres.actif() && demarre) {
            ApiDiscord a = api;
            if (avant.port() != apres.port() || a == null) {
                fermerApi();
                ouvrirApi();
                if (avant.port() != apres.port()) {
                    plugin.getLogger().info("[Discord] Port changé (" + avant.port() + " → " + apres.port() + ") : "
                            + (api != null ? "API rouverte sur le port " + apres.port() + "." : "API fermée."));
                }
            } else {
                a.adresses(apres.adresses());
            }
        }
    }

    private void lireReglages() {
        avertissements.clear();
        try {
            reglages = ReglagesDiscord.lire(plugin.loadModuleConfig("discord.yml"), avertissements::add);
        } catch (RuntimeException e) {
            avertissements.add("discord.yml illisible (" + e.getMessage() + ") : module désactivé");
            reglages = ReglagesDiscord.defauts();
        }
        for (String w : avertissements) {
            plugin.getLogger().warning("⚠ " + w);
        }
        plugin.configFiles().setValueWarnings("discord.yml", List.copyOf(avertissements));
        // les stats tournent même module éteint : leurs réglages s'appliquent toujours
        fr.leqg.core.stats.Compteurs.compterInsultes(reglages.compterInsultes());
        if (plugin.stats() != null) {
            plugin.stats().reglages(reglages.instantanesJours());
        }
        if (l2 != null) {
            l2.dureeCode(reglages.dureeCodeMs());
        }
    }

    private Path dossier() {
        return plugin.getDataFolder().toPath().resolve(DOSSIER);
    }

    // ════════════════════════════════════════════════════════════
    //  Démarrage / arrêt
    // ════════════════════════════════════════════════════════════

    /** @param auDemarrage le serveur (ou le plugin) démarre : constat de plantage et événement « demarrage » */
    private void demarrer(boolean auDemarrage) {
        demarre = true;
        debut = System.currentTimeMillis();
        try {
            Files.createDirectories(dossier());
        } catch (IOException e) {
            plugin.getLogger().warning("⚠ [Discord] Dossier plugins/LEQG/discord impossible à créer : " + e.getMessage());
        }
        chargerSecret();
        if (journal == null) {
            journal = new JournalEvenements(dossier(), w -> plugin.getLogger().warning("⚠ [Discord] " + w),
                    System::currentTimeMillis);
        }
        journal.ouvrir();
        EvenementsServeur.brancher(recepteur);
        if (l2 != null) {
            l2.demarrer();
        }

        arretBrutal = constaterArret();
        ecrireBattement();
        publierEtat();
        taches.add(Bukkit.getScheduler().runTaskTimer(plugin, this::publierEtat, 20L, 20L));
        taches.add(Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::ecrireBattement, 600L, 600L));
        taches.add(Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::verifierJar, 200L, 6000L));
        ouvrirApi();

        String version = plugin.getPluginMeta().getVersion();
        String precedente = lireDerniereVersion();
        ecrireDerniereVersion(version);
        if (auDemarrage) {
            Long brutal = arretBrutal;
            boolean securite = plugin.state() != null && plugin.state().isLoadFailed();
            // au premier tick : le serveur a fini de démarrer (« Done »)
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (brutal != null) {
                    EvenementsServeur.signaler("demarrage-apres-plantage", "derniereActivite", brutal > 0 ? brutal : null);
                }
                Maintenance mt = plugin.moderation() == null ? null : plugin.moderation().maintenance();
                long jvm = ManagementFactory.getRuntimeMXBean().getStartTime();
                EvenementsServeur.signaler("demarrage", "version", version, "minecraft", Bukkit.getMinecraftVersion(),
                        "serveur", Bukkit.getName() + " " + Bukkit.getVersion(),
                        "duree", Math.max(0, System.currentTimeMillis() - jvm),
                        "apresPlantage", brutal != null ? Boolean.TRUE : null,
                        "maintenance", mt != null && mt.active() ? Boolean.TRUE : null);
                if (precedente != null && !precedente.equals(version)) {
                    EvenementsServeur.signaler("mise-a-jour", "de", precedente, "vers", version);
                }
                if (securite) {
                    EvenementsServeur.signaler("mode-securite", "detail", plugin.state().loadNotice());
                }
            });
        } else if (precedente != null && !precedente.equals(version)) {
            EvenementsServeur.signaler("mise-a-jour", "de", precedente, "vers", version);
        }
    }

    /** @param finDuPlugin arrêt du plugin (serveur qui s'arrête) : événement « arret » */
    private void arreter(boolean finDuPlugin) {
        for (BukkitTask t : taches) {
            t.cancel();
        }
        taches.clear();
        fermerApi();
        if (finDuPlugin) {
            RestartCountdown cd = plugin.countdown();
            RestartCountdown.Plan plan = cd == null ? null : cd.arretEnCours();
            EvenementsServeur.signaler("arret", "prevu", plan != null,
                    "action", plan == null ? null : RestartCountdown.motAction(plan.end()),
                    "maintenance", plan != null && plan.avecMaintenance() ? Boolean.TRUE : null,
                    "serveur", Bukkit.isStopping());
        }
        EvenementsServeur.debrancher(recepteur);
        if (l2 != null) {
            l2.arreter();
        }
        if (journal != null) {
            journal.fermer();
        }
        try {
            Files.writeString(dossier().resolve(ARRET_PROPRE), System.currentTimeMillis() + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().warning("⚠ [Discord] Marqueur d'arrêt propre non écrit : " + e.getMessage());
        }
        demarre = false;
    }

    private void ouvrirApi() {
        problemeApi = null;
        if (reglages.port() <= 0) {
            problemeApi = "port pas réglé (discord.yml : api.port)";
            plugin.getLogger().warning("⚠ [Discord] Module actif mais api.port vaut 0 dans discord.yml : règle le 3e port"
                    + " dédié (onglet Accès de Minestrator), puis leqg reload.");
            return;
        }
        if (reglages.port() == Bukkit.getPort()) {
            problemeApi = "api.port est le port du jeu (" + reglages.port() + ") : il faut un AUTRE port dédié";
            plugin.getLogger().warning("⚠ [Discord] " + problemeApi);
            return;
        }
        if (cles == null) {
            problemeApi = "pas de mot de passe utilisable (" + problemeSecret + ")";
            plugin.getLogger().warning("⚠ [Discord] API fermée : " + problemeApi);
            return;
        }
        JournalEvenements j = journal;
        OperationsDiscord ops = new OperationsDiscord(() -> etatPublie, j, d -> dernierDepuis = d, l2);
        // les nonces déjà vus sont perdus quand l'API est rouverte (port changé par leqg reload) : on refuse alors
        // toute requête datée d'avant la réouverture, pour qu'aucune ne puisse être rejouée
        ApiDiscord a = new ApiDiscord(reglages.port(), cles, reglages.adresses(), ops, antiForceBrute,
                Math.max(debut, System.currentTimeMillis()), System::currentTimeMillis, l -> plugin.getLogger().warning(l));
        try {
            a.ouvrir();
            api = a;
            plugin.getLogger().info("[Discord] API ouverte sur le port " + reglages.port() + " (adresses autorisées : "
                    + reglages.adressesTexte() + ").");
        } catch (IOException | RuntimeException e) {
            problemeApi = "le port " + reglages.port() + " ne s'ouvre pas (" + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " : " + e.getMessage()) + ") : déjà pris par autre chose ?";
            plugin.getLogger().warning("⚠ [Discord] " + problemeApi + " Le reste de LEQG marche normalement.");
        }
    }

    private void fermerApi() {
        ApiDiscord a = api;
        api = null;
        if (a != null) {
            a.fermer();
        }
    }

    private void chargerSecret() {
        Path f = dossier().resolve(Secret.FICHIER);
        try {
            boolean existait = Files.exists(f);
            byte[] s = Secret.lireOuCreer(f);
            cles = Enveloppe.deriver(s);
            debutSecret = Secret.debut(s);
            problemeSecret = null;
            if (!existait) {
                plugin.getLogger().info("[Discord] Nouveau mot de passe pour le bot créé dans plugins/LEQG/discord/"
                        + Secret.FICHIER + " (il n'est jamais affiché : « leqg discord secret » dit comment le copier).");
            }
        } catch (IOException | RuntimeException e) {
            cles = null;
            debutSecret = null;
            problemeSecret = "plugins/LEQG/discord/" + Secret.FICHIER + " abîmé (" + e.getMessage()
                    + ") : « leqg discord secret nouveau » en crée un autre";
            plugin.getLogger().warning("⚠ [Discord] " + problemeSecret);
        }
    }

    // ── battement et arrêt propre (plantage constaté après coup) ──

    /** @return null = arrêt propre (ou première fois) ; sinon la dernière activité connue avant un arrêt brutal */
    private @Nullable Long constaterArret() {
        Path marqueur = dossier().resolve(ARRET_PROPRE);
        Path battement = dossier().resolve(BATTEMENT);
        boolean propre = Files.exists(marqueur);
        try {
            Files.deleteIfExists(marqueur); // sinon un plantage suivant passerait pour un arrêt propre
        } catch (IOException e) {
            plugin.getLogger().warning("⚠ [Discord] Marqueur d'arrêt propre impossible à effacer : " + e.getMessage());
        }
        if (propre || !Files.exists(battement)) {
            return null; // arrêt propre, ou première fois
        }
        try {
            long t = Long.parseLong(Files.readString(battement, StandardCharsets.UTF_8).strip());
            plugin.getLogger().warning("⚠ [Discord] Le serveur a été arrêté brutalement la dernière fois (plantage ou arrêt"
                    + " forcé ; dernière activité à " + heure(t) + ").");
            return t;
        } catch (IOException | RuntimeException e) {
            return 0L;
        }
    }

    private void ecrireBattement() {
        try {
            Path f = dossier().resolve(BATTEMENT);
            Path tmp = dossier().resolve(BATTEMENT + ".tmp");
            Files.writeString(tmp, System.currentTimeMillis() + "\n", StandardCharsets.UTF_8);
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            // au prochain battement
        }
    }

    // ── version mémorisée (événement « mise-a-jour ») ──

    private @Nullable String lireDerniereVersion() {
        File f = dossier().resolve(ETAT).toFile();
        if (!f.isFile()) {
            return null;
        }
        String v = YamlConfiguration.loadConfiguration(f).getString("derniere-version");
        return v == null || v.isBlank() ? null : v;
    }

    private void ecrireDerniereVersion(String version) {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Mémoire du module Discord de LEQG (ne pas modifier)."));
        y.set("derniere-version", version);
        try {
            y.save(dossier().resolve(ETAT).toFile());
        } catch (IOException e) {
            plugin.getLogger().warning("⚠ [Discord] discord/" + ETAT + " non écrit : " + e.getMessage());
        }
    }

    // ── événements ──

    /** Récepteur des événements du noyau (n'importe quel thread). */
    private void noter(String type, Map<String, Object> donnees) {
        JournalEvenements j = journal;
        if (j != null) {
            j.ajouter(type, donnees);
        }
    }

    /** Toutes les 5 min (hors du thread principal) : une nouvelle version de LEQG est-elle posée ? */
    private void verifierJar() {
        try {
            String v = plugin.getPluginMeta().getVersion();
            String[] trouve = null;
            File jar = plugin.jarFile();
            File dossierMaj = Bukkit.getUpdateFolderFile();
            JarEnMemoire.SurDisque up = dossierMaj == null ? null : JarEnMemoire.surDisque(new File(dossierMaj, jar.getName()));
            JarEnMemoire.SurDisque ici = JarEnMemoire.surDisque(jar);
            if (up != null && up.etat() == JarEnMemoire.Etat.NOUVEAU && up.version() != null) {
                trouve = new String[]{up.version(), "update"};
            } else if (ici.etat() == JarEnMemoire.Etat.NOUVEAU && ici.version() != null) {
                trouve = new String[]{ici.version(), "plugins"};
            }
            jarEnAttente = trouve;
            String cle = trouve == null ? "" : trouve[0] + "|" + trouve[1];
            if (trouve != null && !cle.equals(dernierJarAnnonce)) {
                EvenementsServeur.signaler("jar-en-attente", "version", trouve[0], "actuelle", v, "ou", trouve[1],
                        "plusAncienne", JarEnMemoire.comparerVersions(trouve[0], v) < 0 ? Boolean.TRUE : null);
            }
            dernierJarAnnonce = cle;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.FINE, "[Discord] vérification du jar", t);
        }
    }

    /** Chaque seconde, sur le thread principal : la copie de l'état que lit l'op « etat ». */
    private void publierEtat() {
        try {
            JsonObject o = new JsonObject();
            long maintenant = System.currentTimeMillis();
            o.addProperty("version", plugin.getPluginMeta().getVersion());
            o.addProperty("minecraft", Bukkit.getMinecraftVersion());
            o.addProperty("demarreA", ManagementFactory.getRuntimeMXBean().getStartTime());
            o.addProperty("dernierTick", maintenant);
            double tps = Bukkit.getTPS()[0];
            o.addProperty("tps", Math.round(Math.min(20.0, tps) * 100) / 100.0);
            o.addProperty("maxJoueurs", Bukkit.getMaxPlayers());
            JsonArray joueurs = new JsonArray();
            for (Player p : Bukkit.getOnlinePlayers()) {
                JsonObject j = new JsonObject();
                j.addProperty("pseudo", p.getName());
                j.addProperty("uuid", p.getUniqueId().toString());
                j.addProperty("espace", espace(p));
                joueurs.add(j);
            }
            o.add("joueurs", joueurs);
            Maintenance mt = plugin.moderation() == null ? null : plugin.moderation().maintenance();
            JsonObject m = new JsonObject();
            m.addProperty("active", mt != null && mt.active());
            if (mt != null && mt.active()) {
                m.addProperty("fin", mt.finMillis());
                m.addProperty("raison", mt.raison());
                m.addProperty("par", mt.par());
            }
            o.add("maintenance", m);
            RestartCountdown cd = plugin.countdown();
            if (cd != null && cd.isActive()) {
                JsonObject c = new JsonObject();
                c.addProperty("reste", cd.remainingSeconds());
                c.addProperty("fin", maintenant + cd.remainingSeconds() * 1000);
                c.addProperty("action", RestartCountdown.motAction(cd.plan().end()));
                c.addProperty("raison", cd.reason());
                c.addProperty("par", cd.requestedBy());
                o.add("compteARebours", c);
            }
            String[] jar = jarEnAttente;
            if (jar != null) {
                JsonObject jj = new JsonObject();
                jj.addProperty("version", jar[0]);
                jj.addProperty("ou", jar[1]);
                o.add("jarEnAttente", jj);
            }
            o.addProperty("carte", reglages.carteLien());
            o.addProperty("modeSecurite", plugin.state() != null && plugin.state().isLoadFailed());
            JournalEvenements j = journal;
            if (j != null) {
                o.addProperty("journal", j.id());
                o.addProperty("dernierEvenement", j.dernier());
            }
            etatPublie = o;
            if (l2 != null) {
                l2.publier();
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.FINE, "[Discord] publication de l'état", t);
        }
    }

    private String espace(Player p) {
        try {
            if (EspaceService.marque(p)) {
                return "minijeux";
            }
            if (plugin.isModuleActive("loupgarou") && plugin.loupGarou() != null && plugin.loupGarou().partie() != null
                    && plugin.loupGarou().partie().participe(p.getUniqueId())) {
                return "loupgarou";
            }
        } catch (Throwable t) {
            // survie par défaut
        }
        return "survie";
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    /** La ligne « Discord : … » de la partie Serveur de {@code leqg diag}. */
    public Diagnostics.Line resume() {
        if (!reglages.actif()) {
            return new Diagnostics.Line(Diagnostics.Level.INFO, "Discord : module désactivé (discord.yml : actif: false)");
        }
        ApiDiscord a = api;
        if (a == null) {
            return new Diagnostics.Line(Diagnostics.Level.ERROR, "Discord : API fermée — " + (problemeApi == null
                    ? "voir leqg discord diag" : problemeApi));
        }
        long dr = a.derniereRequete();
        if (dr == 0) {
            return new Diagnostics.Line(Diagnostics.Level.WARN, "Discord : API ouverte sur le port " + a.port()
                    + ", le bot n'est pas encore passé depuis le démarrage (voir leqg discord diag)");
        }
        long il = (System.currentTimeMillis() - dr) / 1000;
        if (il > 120) {
            return new Diagnostics.Line(Diagnostics.Level.WARN, "Discord : le bot n'est plus passé depuis "
                    + duree(il) + " (bot éteint ? voir leqg discord diag)");
        }
        return new Diagnostics.Line(Diagnostics.Level.OK, "Discord : relié, le bot est passé il y a " + duree(il));
    }

    @Override
    public void diagnose(Diagnostics d) {
        for (Diagnostics.Line l : lignesDiag()) {
            switch (l.level()) {
                case OK -> d.ok(l.text());
                case INFO -> d.info(l.text());
                case WARN -> d.warn(l.text());
                case ERROR -> d.error(l.text());
            }
        }
    }

    List<Diagnostics.Line> lignesDiag() {
        Diagnostics d = new Diagnostics();
        for (String w : avertissements) {
            d.warn(w);
        }
        if (!reglages.actif()) {
            d.info("Désactivé (discord.yml : actif: false) : rien n'est ouvert, rien n'est noté. Pour l'allumer : actif: true,"
                    + " api.port = le 3e port dédié, puis leqg reload.");
            return d.lines();
        }
        if (problemeSecret != null) {
            d.error(problemeSecret);
        } else {
            d.ok("Mot de passe du bot : plugins/LEQG/discord/" + Secret.FICHIER + " (commence par « " + debutSecret
                    + " »), à recopier dans le .env du bot (MC_SECRET)");
        }
        ApiDiscord a = api;
        if (a == null) {
            d.error("API fermée : " + (problemeApi == null ? "?" : problemeApi));
        } else {
            d.ok("API ouverte sur le port " + a.port() + " — adresses autorisées : " + reglages.adressesTexte());
            long dr = a.derniereRequete();
            long maintenant = System.currentTimeMillis();
            if (dr == 0) {
                d.warn("Le bot n'est pas encore passé depuis le démarrage (bot éteint, MC_API_PORT ou MC_HOST faux, port"
                        + " pas réservé dans l'onglet Accès ?)");
            } else {
                long il = (maintenant - dr) / 1000;
                String ligne = "Dernière requête du bot il y a " + duree(il) + " (" + a.dernierOp() + ", IP vue : "
                        + a.derniereIp() + ", " + TextUtil.count(a.requetes(), "requête", "requêtes") + " depuis le"
                        + " démarrage) — horloge du VPS : " + ecart(a.ecartHorloge());
                if (il > 120) {
                    d.warn(ligne + " : le bot ne passe plus");
                } else {
                    d.ok(ligne);
                }
            }
            if (a.dernierRefusHorloge() > 0 && maintenant - a.dernierRefusHorloge() < 10 * 60_000) {
                d.warn("L'horloge du VPS a " + ecart(a.dernierEcartRefuse()) + " d'écart avec celle du serveur : requêtes"
                        + " refusées (plus de 60 s). Remets le VPS à l'heure (NTP).");
            }
            Map<String, Long> r = a.refus();
            if (r.isEmpty()) {
                d.info("Aucune requête refusée.");
            } else {
                List<String> parts = new ArrayList<>();
                r.forEach((k, v) -> parts.add(nomRefus(k) + " " + v));
                String l = "Requêtes refusées : " + String.join(", ", parts);
                if (r.getOrDefault("secret", 0L) > 0) {
                    d.warn(l + " — « mauvais mot de passe » : vérifie que MC_SECRET du bot est bien le contenu de"
                            + " discord/secret.txt");
                } else {
                    d.info(l);
                }
            }
            List<Map.Entry<String, Long>> bloquees = a.antiForceBrute().bloquees(maintenant);
            for (Map.Entry<String, Long> b : bloquees.subList(0, Math.min(10, bloquees.size()))) {
                d.warn("Adresse " + b.getKey() + " ignorée jusqu'à " + heure(b.getValue()) + " (trop d'échecs ;"
                        + " leqg discord debloquer)");
            }
            if (bloquees.size() > 10) {
                d.warn("… et " + TextUtil.count(bloquees.size() - 10, "autre adresse ignorée", "autres adresses ignorées")
                        + " (leqg discord debloquer)");
            }
        }
        JournalEvenements j = journal;
        if (j != null) {
            long dernier = j.dernier();
            String attente = dernierDepuis < 0 ? "le bot ne les a pas encore demandés"
                    : TextUtil.count(Math.max(0, dernier - dernierDepuis), "événement en attente du bot",
                    "événements en attente du bot");
            d.info("Journal : " + TextUtil.count(j.taille(), "événement gardé", "événements gardés") + ", dernier n° "
                    + dernier + " — " + attente);
            if (j.problemeEcriture() != null) {
                d.error(j.problemeEcriture());
            }
        }
        if (arretBrutal != null) {
            d.warn("Au démarrage : arrêt brutal constaté (dernière activité à " + (arretBrutal > 0 ? heure(arretBrutal)
                    : "?") + "), signalé au bot.");
        }
        if (l2 != null) {
            for (String[] l : l2.lignesDiag()) {
                if (l[0].equals("warn")) {
                    d.warn(l[1]);
                } else {
                    d.info(l[1]);
                }
            }
        }
        fr.leqg.core.stats.StatsService st = plugin.stats();
        if (st != null) {
            long di = st.dernierInstantane();
            d.info("Stats : " + TextUtil.count(st.compteurs().joueurs().size(), "joueur compté", "joueurs comptés")
                    + ", instantanés gardés : " + st.instantanes().dates().size()
                    + (di > 0 ? " (dernier à " + heure(di) + ")" : "")
                    + (st.dureeDernierePhotoMicros() > 0 ? ", dernière photo des stats en "
                    + String.format(Locale.FRANCE, "%.1f ms", st.dureeDernierePhotoMicros() / 1000.0) : ""));
            for (String w : st.avertissements()) {
                d.warn("Stats : " + w);
            }
        }
        String[] jar = jarEnAttente;
        if (jar != null) {
            d.info("Nouvelle version posée (" + jar[0] + ", " + ("update".equals(jar[1]) ? "plugins/update" : "plugins")
                    + "), signalée au bot.");
        }
        return d.lines();
    }

    private static String nomRefus(String cle) {
        return switch (cle) {
            case "secret" -> "mauvais mot de passe";
            case "forme" -> "message abîmé";
            case "horloge" -> "horloge";
            case "rejeu" -> "rejouées";
            case "inconnue" -> "op inconnue";
            case "adresse" -> "adresse non autorisée";
            case "bloquee" -> "adresse ignorée";
            case "trop" -> "trop de connexions";
            case "delai" -> "trop lentes";
            case "http" -> "pas pour nous (404)";
            case "occupe" -> "occupé";
            default -> cle;
        };
    }

    private static String duree(long s) {
        if (s < 60) {
            return s + " s";
        }
        if (s < 3600) {
            return (s / 60) + " min " + (s % 60) + " s";
        }
        return (s / 3600) + " h " + ((s % 3600) / 60) + " min";
    }

    private static String ecart(long ms) {
        double s = Math.abs(ms) / 1000.0;
        return String.format(Locale.FRANCE, "%.1f s", s) + (Math.abs(ms) < 1000 ? "" : ms > 0 ? " d'avance" : " de retard");
    }

    private static String heure(long ms) {
        return java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm:ss")
                .format(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.of("Europe/Paris")));
    }

    // ════════════════════════════════════════════════════════════
    //  leqg discord …
    // ════════════════════════════════════════════════════════════

    private final class Commande extends Subcommand {
        Commande() {
            super("discord", "<diag|secret [nouveau]|debloquer|liens|delier <pseudo>>",
                    "Lien avec le bot Discord : état, mot de passe du bot, comptes liés");
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            String sous = args.length == 0 ? "diag" : args[0].toLowerCase(Locale.ROOT);
            switch (sous) {
                case "diag", "info", "etat" -> {
                    plugin.msg().send(sender, "<gold><bold>Discord</bold></gold> <gray>(lien avec le bot « le QG »)");
                    for (Diagnostics.Line l : lignesDiag()) {
                        Msg.deliver(sender, Msg.mm(DiagSubcommands.format(l), Msg.p("t", l.text())));
                    }
                }
                case "secret" -> secret(sender, args.length > 1 && args[1].equalsIgnoreCase("nouveau"));
                case "liens" -> {
                    if (l2 != null) {
                        l2.commandeLiens(sender);
                    }
                }
                case "delier", "délier" -> {
                    if (args.length < 2) {
                        plugin.msg().send(sender, "<gray>Usage : <white>leqg discord delier <pseudo></white>");
                    } else if (l2 != null) {
                        l2.commandeDelier(sender, args[1]);
                    }
                }
                case "debloquer", "débloquer" -> {
                    if (l2 != null && l2.codes().bloqueJusqua() > 0) {
                        plugin.msg().send(sender, "<green>✔ Liaisons des comptes rouvertes.");
                    }
                    if (l2 != null) {
                        l2.codes().debloquer();
                    }
                    int n = antiForceBrute.toutDebloquer(System.currentTimeMillis());
                    plugin.msg().send(sender, n == 0 ? "<gray>Aucune adresse n'était ignorée."
                            : "<green>✔ <n> de nouveau écoutée.", Msg.p("n", TextUtil.count(n, "adresse", "adresses")));
                }
                default -> plugin.msg().send(sender, "<gray>Usage : <white>leqg discord <diag|secret [nouveau]|debloquer|liens"
                        + "|delier <pseudo>>");
            }
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            if (args.length == 1) {
                return List.of("diag", "secret", "debloquer", "liens", "delier");
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("secret")) {
                return List.of("nouveau");
            }
            return List.of();
        }
    }

    /** Dit où est le secret et ses 4 premiers caractères (jamais le secret entier) ; en crée un nouveau sur demande. */
    private void secret(CommandSender sender, boolean nouveau) {
        Path f = dossier().resolve(Secret.FICHIER);
        try {
            byte[] s;
            if (nouveau) {
                s = Secret.nouveau(f);
                plugin.getLogger().info("[Discord] Nouveau mot de passe du bot créé par " + sender.getName()
                        + " (l'ancien ne marche plus).");
            } else {
                s = Secret.lireOuCreer(f);
            }
            cles = Enveloppe.deriver(s);
            debutSecret = Secret.debut(s);
            problemeSecret = null;
            ApiDiscord a = api;
            if (a != null) {
                a.cles(cles);
            } else if (demarre && reglages.actif()) {
                ouvrirApi(); // il manquait peut-être seulement un secret lisible
            }
        } catch (IOException | RuntimeException e) {
            plugin.msg().send(sender, "<red>✘ Mot de passe du bot illisible : <e>. Tape <white>leqg discord secret"
                    + " nouveau</white> pour en créer un autre.", Msg.p("e", e.getMessage() == null ? "?" : e.getMessage()));
            return;
        }
        if (nouveau) {
            plugin.msg().send(sender, "<green>✔ Nouveau mot de passe du bot créé.</green> <yellow>L'ancien ne marche plus :"
                    + " recopie le nouveau dans le .env du bot, sinon il ne pourra plus rien lire.");
        }
        plugin.msg().send(sender, "<gray>Le mot de passe du bot est dans <white>plugins/LEQG/discord/<f></white>"
                + " (il commence par <white><d></white>). Il n'est jamais affiché ici : ouvre ce fichier dans l'onglet"
                + " Fichiers du panneau et copie toute la ligne dans le .env du bot, après <white>MC_SECRET=</white>.",
                Msg.p("f", Secret.FICHIER), Msg.p("d", debutSecret));
        if (!reglages.actif()) {
            plugin.msg().send(sender, "<yellow>⚠ Le module est désactivé : discord.yml, <white>actif: true</white> et"
                    + " <white>api.port</white>, puis <white>leqg reload</white>.");
        }
    }

    /** Pour les tests du banc : le module est-il démarré ? */
    public boolean demarre() {
        return demarre;
    }
}
