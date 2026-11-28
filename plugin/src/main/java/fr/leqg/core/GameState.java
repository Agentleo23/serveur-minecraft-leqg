package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

/**
 * État persistant PARTAGÉ du serveur (fichier plugins/LEQG/data.yml) : les joueurs connus (pseudo, dernière venue),
 * les mutes et la section « modules.&lt;id&gt; » de chaque module ({@link Module#load}/{@link Module#save} : réglages
 * des joueurs du module survie, par exemple).
 *
 * <p>Tout est lu/écrit sur le thread principal du serveur. Toute modification appelle {@link #markDirty()} :
 * l'autosave écrit alors le fichier.</p>
 *
 * <p>Robustesse : écriture atomique (fichier temporaire puis renommage), copie de secours de la version
 * précédente ({@code data.yml.bak}), écritures asynchrones jamais réordonnées (une vieille sauvegarde
 * n'écrase jamais une plus récente). Si data.yml est illisible au démarrage, la copie de secours est
 * utilisée ; si elle l'est aussi, LEQG passe en <b>mode sécurité</b> ({@link #isLoadFailed()}) :
 * rien n'est écrit (les fichiers abîmés restent intacts pour être réparés) et les modules ne démarrent pas.</p>
 *
 * <p>Un data.yml de l'ancienne édition « La Brume » (chapitre, Lueurs, chunks, Sanctuaire…) se lit normalement :
 * seuls les joueurs, les mutes et les sections des modules qui existent encore sont repris. Avant la première
 * sauvegarde qui le réécrit, il est copié une fois pour toutes dans {@value #LEGACY_COPY_PREFIX}&lt;date&gt;.</p>
 */
public final class GameState {

    /** Format de data.yml (1 = « La Brume », 2 = « LEQG — Survie »). */
    public static final int FORMAT_VERSION = 2;
    /** Copie gardée d'un data.yml de « La Brume » avant qu'il soit réécrit (jamais supprimée par le plugin). */
    static final String LEGACY_COPY_PREFIX = "data.yml.la-brume-";
    /** Clés de premier niveau propres à « La Brume » : leur présence signale un ancien data.yml. */
    static final List<String> LEGACY_KEYS = List.of("chapitre", "lueurs", "lueurs-gagnees-total", "victoire", "heros",
            "brume", "sanctuaire", "cout-multiplicateur");

    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final LeqgPlugin plugin;
    private final File file;
    /** Écrit depuis le thread principal ET depuis l'écriture asynchrone (échec → à refaire). */
    private volatile boolean dirty;
    /** Numéro de la dernière sauvegarde préparée (thread principal). */
    private final AtomicLong saveSeq = new AtomicLong();
    /** Numéro de la dernière sauvegarde écrite sur le disque (sous le verrou de {@link #writeAtomically}). */
    private long writtenSeq;
    /** data.yml ET sa copie de secours illisibles : rien n'est écrit, les modules ne démarrent pas. */
    private boolean loadFailed;
    /** Mode sécurité avec un data.yml.bak présent mais illisible lui aussi au démarrage (pour /leqg diag). */
    private boolean backupUnreadable;
    /** Explication du chargement pour /leqg diag (restauration depuis la copie de secours...), null si normal. */
    private String loadNotice;
    private volatile long lastSavePrepareMicros;
    /** false si data.yml était illisible au chargement : il ne doit alors PAS remplacer la bonne copie de secours. */
    private volatile boolean fileTrusted = true;
    /** data.yml lu au démarrage venait de « La Brume » : à copier avant d'être réécrit. */
    private boolean legacyToKeep;
    /** Copie de l'ancien data.yml de « La Brume » (pour /leqg diag), null s'il n'y en a pas eu à ce démarrage. */
    private String legacyCopy;

    // ── Joueurs ──
    private final Map<UUID, String> names = new HashMap<>();
    private final Map<UUID, Long> lastSeen = new HashMap<>();

    // ── Divers ──
    private ConfigurationSection mutesSection = new MemoryConfiguration();
    /** Sections brutes "modules.<id>" lues au chargement (réutilisées si un module est en erreur). */
    private final Map<String, ConfigurationSection> moduleSections = new LinkedHashMap<>();

    public GameState(LeqgPlugin plugin, File file) {
        this.plugin = plugin;
        this.file = file;
    }

    // ════════════════════════════════════════════════════════════
    //  Chargement / sauvegarde
    // ════════════════════════════════════════════════════════════

    public void load() {
        File bak = backupFile();
        if (!file.exists()) {
            if (bak.exists()) {
                plugin.getLogger().warning("data.yml absent mais " + bak.getName() + " existe : LEQG repart de zéro (mutes"
                        + " et réglages des joueurs). Pour reprendre l'ancien état : arrête le serveur, renomme "
                        + bak.getName() + " en data.yml, redémarre.");
                loadNotice = "data.yml était absent au démarrage : nouvel état (l'ancienne copie de secours "
                        + bak.getName() + " existe encore)";
            }
            plugin.getLogger().info("Aucun data.yml : premier démarrage de LEQG sur ce serveur.");
            return;
        }
        YamlConfiguration yml = tryLoad(file);
        if (yml == null && file.length() == 0 && !bak.exists()) {
            // fichier vide et aucune copie de secours : rien à protéger, on repart de zéro
            plugin.getLogger().warning("data.yml est vide (aucune copie de secours) : LEQG repart de zéro.");
            return;
        }
        if (yml == null) {
            fileTrusted = false;
            File broken = new File(file.getParentFile(), "data.yml.illisible-" + LocalDateTime.now().format(FILE_TS));
            try {
                Files.copy(file.toPath(), broken.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                plugin.getLogger().warning("Copie de data.yml illisible impossible : " + e.getMessage());
            }
            YamlConfiguration fromBackup = bak.exists() ? tryLoad(bak) : null;
            if (fromBackup == null) {
                loadFailed = true;
                backupUnreadable = bak.exists();
                loadNotice = "data.yml illisible (copie : " + broken.getName() + ") et aucune copie de secours utilisable";
                plugin.getLogger().severe("════════════════════════════════════════════════════════════════");
                plugin.getLogger().severe("data.yml est illisible et aucune copie de secours n'est utilisable.");
                plugin.getLogger().severe("LEQG passe en MODE SÉCURITÉ : modules arrêtés, rien n'est écrit, seuls les");
                plugin.getLogger().severe("opérateurs peuvent se connecter. Répare data.yml (copie : " + broken.getName() + ")");
                plugin.getLogger().severe("ou restaure une sauvegarde, puis redémarre.");
                plugin.getLogger().severe("════════════════════════════════════════════════════════════════");
                return;
            }
            yml = fromBackup;
            dirty = true; // réécrire tout de suite un data.yml sain (la copie de secours, elle, n'est pas touchée)
            loadNotice = "data.yml était illisible : état restauré depuis " + bak.getName() + " (sauvegarde précédente)."
                    + " Le fichier abîmé est conservé sous " + broken.getName();
            plugin.getLogger().severe("data.yml illisible : l'état est restauré depuis " + bak.getName()
                    + " (sauvegarde précédente : au plus une sauvegarde automatique perdue)."
                    + " Le fichier abîmé est conservé sous " + broken.getName() + ".");
        }
        if (isLegacy(yml) && fileTrusted) {
            // ancienne partie de « La Brume » : sa progression n'est plus lue, mais on la garde de côté avant de
            // réécrire data.yml (ce qui en est lu ici : joueurs, mutes, sections des modules qui existent encore)
            legacyToKeep = true;
            plugin.getLogger().info("data.yml vient de l'ancienne édition « La Brume » : chapitre, Lueurs, chunks et"
                    + " Sanctuaire ne servent plus (joueurs et mutes sont repris). Une copie sera gardée dans "
                    + LEGACY_COPY_PREFIX + "<date> avant la première sauvegarde.");
        }

        names.clear();
        lastSeen.clear();
        ConfigurationSection players = yml.getConfigurationSection("joueurs");
        if (players != null) {
            for (String key : players.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    ConfigurationSection p = players.getConfigurationSection(key);
                    if (p == null) {
                        continue;
                    }
                    names.put(id, p.getString("nom", "?"));
                    lastSeen.put(id, p.getLong("vu", 0));
                } catch (IllegalArgumentException ignored) {
                    // clé invalide : ignorée
                }
            }
        }

        ConfigurationSection mutes = yml.getConfigurationSection("mutes");
        mutesSection = mutes != null ? mutes : new MemoryConfiguration();

        moduleSections.clear();
        ConfigurationSection mods = yml.getConfigurationSection("modules");
        if (mods != null) {
            for (String id : mods.getKeys(false)) {
                ConfigurationSection s = mods.getConfigurationSection(id);
                if (s != null) {
                    moduleSections.put(id, s);
                }
            }
        }
        plugin.getLogger().info("Partie chargée : " + TextUtil.count(names.size(), "joueur connu", "joueurs connus")
                + ", " + TextUtil.count(mutesSection.getKeys(false).size(), "joueur muet", "joueurs muets") + ".");
    }

    /** true si ce data.yml vient de « La Brume » (format 1 avec une de ses clés de progression). */
    static boolean isLegacy(ConfigurationSection yml) {
        if (yml.getInt("version", 0) >= FORMAT_VERSION) {
            return false;
        }
        for (String k : LEGACY_KEYS) {
            if (yml.contains(k, true)) {
                return true;
            }
        }
        return false;
    }

    /** Lit un fichier d'état, ou null s'il est illisible (erreur journalisée en français, sans pile d'appels). */
    private YamlConfiguration tryLoad(File f) {
        YamlConfiguration yml = new YamlConfiguration();
        try {
            yml.load(f);
            if (yml.getKeys(false).isEmpty()) {
                // vide (0 octet après une coupure de courant) ou sans aucune donnée (rempli de zéros...) : illisible.
                // LEQG n'écrit jamais de fichier vide, donc ce n'est jamais un « vrai » état.
                plugin.getLogger().severe(f.getName() + " ne contient aucune donnée ("
                        + TextUtil.count(f.length(), "octet", "octets") + ").");
                return null;
            }
            return yml;
        } catch (InvalidConfigurationException e) {
            plugin.getLogger().severe(f.getName() + " illisible (YAML invalide) : " + ConfigFiles.describe(e));
        } catch (IOException e) {
            plugin.getLogger().severe(f.getName() + " illisible : " + e.getClass().getSimpleName() + " " + e.getMessage());
        } catch (RuntimeException e) {
            plugin.getLogger().severe(f.getName() + " illisible : " + e);
        }
        return null;
    }

    /** Copie de secours : la version précédente de data.yml (remplacée à chaque sauvegarde réussie). */
    public File backupFile() {
        return new File(file.getParentFile(), file.getName() + ".bak");
    }

    /** true si data.yml et sa copie de secours étaient illisibles : mode sécurité, rien n'est écrit. */
    public boolean isLoadFailed() {
        return loadFailed;
    }

    /** Mode sécurité : true si data.yml.bak existait au démarrage mais était illisible lui aussi. */
    public boolean isBackupUnreadable() {
        return backupUnreadable;
    }

    /** Remarque sur le chargement pour /leqg diag (restauration, mode sécurité...), null si tout était normal. */
    public String loadNotice() {
        return loadNotice;
    }

    /** Nom de la copie de l'ancien data.yml de « La Brume » faite à ce démarrage, null s'il n'y en a pas eu. */
    public String legacyCopy() {
        return legacyCopy;
    }

    /** Durée (µs) de la préparation de la dernière sauvegarde sur le thread principal. */
    public long lastSavePrepareMicros() {
        return lastSavePrepareMicros;
    }

    /** Section de données d'un module, telle que chargée (jamais null). */
    public ConfigurationSection moduleSection(String id) {
        return moduleSections.computeIfAbsent(id, k -> new MemoryConfiguration());
    }

    /**
     * Sauvegarde l'état. Doit être appelé sur le thread principal (sérialisation),
     * l'écriture disque se fait en asynchrone sauf si {@code sync}.
     */
    public void save(boolean sync) {
        if (loadFailed) {
            dirty = false; // mode sécurité : on ne touche pas aux fichiers abîmés
            return;
        }
        if (legacyToKeep) {
            keepLegacyCopy();
        }
        long t0 = System.nanoTime();
        YamlConfiguration yml = new YamlConfiguration();
        yml.options().setHeader(List.of(
                "État du serveur LEQG — généré automatiquement.",
                "Ne pas modifier pendant que le serveur tourne (utiliser les commandes /leqg)."));
        yml.set("version", FORMAT_VERSION);
        for (Map.Entry<UUID, String> e : names.entrySet()) {
            String base = "joueurs." + e.getKey();
            yml.set(base + ".nom", e.getValue());
            yml.set(base + ".vu", lastSeen.getOrDefault(e.getKey(), 0L));
        }
        plugin.mutes().saveInto(yml.createSection("mutes"));

        for (Module module : plugin.modules()) {
            ConfigurationSection target = yml.createSection("modules." + module.id());
            if (plugin.isModuleActive(module.id())) {
                try {
                    module.save(target);
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "Sauvegarde du module '" + module.id() + "' en échec", t);
                    copyInto(moduleSection(module.id()), target);
                }
            } else {
                // module en erreur : on conserve ses anciennes données telles quelles
                copyInto(moduleSection(module.id()), target);
            }
            moduleSections.put(module.id(), target);
        }

        String data = yml.saveToString();
        dirty = false;
        long seq = saveSeq.incrementAndGet();
        lastSavePrepareMicros = (System.nanoTime() - t0) / 1000;
        Runnable write = () -> writeAtomically(data, seq);
        if (sync || !plugin.isEnabled()) {
            write.run();
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, write);
        }
    }

    /**
     * Avant de réécrire un data.yml de « La Brume » pour la première fois, le copie (une seule fois) : sa progression
     * n'est plus lue, mais elle n'est jamais perdue. Si la copie échoue, data.yml.bak garde encore l'ancienne version.
     */
    private void keepLegacyCopy() {
        legacyToKeep = false;
        File dir = file.getParentFile();
        File[] existing = dir == null ? null : dir.listFiles((d, n) -> n.startsWith(LEGACY_COPY_PREFIX));
        if (existing != null && existing.length > 0) {
            return; // déjà copié lors d'un démarrage précédent (data.yml n'avait pas encore été réécrit)
        }
        File out = new File(dir, LEGACY_COPY_PREFIX + LocalDateTime.now().format(FILE_TS));
        try {
            Files.copy(file.toPath(), out.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
            legacyCopy = out.getName();
            plugin.getLogger().info("Ancien data.yml de « La Brume » gardé dans " + out.getName() + ".");
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("Copie de l'ancien data.yml de « La Brume » impossible (" + e.getMessage()
                    + ") : la version précédente reste dans " + backupFile().getName() + ".");
        }
    }

    private static void copyInto(ConfigurationSection from, ConfigurationSection to) {
        for (Map.Entry<String, Object> e : from.getValues(true).entrySet()) {
            if (!(e.getValue() instanceof ConfigurationSection)) {
                to.set(e.getKey(), e.getValue());
            }
        }
    }

    /** Horodatage (ms) de la dernière écriture réussie de data.yml, 0 si jamais. */
    public long getLastSaveAt() {
        return lastSaveAt;
    }

    /** Dernière erreur d'écriture de data.yml (null si la dernière écriture a réussi). */
    public String getLastSaveError() {
        return lastSaveError;
    }

    public File file() {
        return file;
    }

    private volatile long lastSaveAt;
    private volatile String lastSaveError;

    /**
     * Écrit data.yml de façon atomique (fichier .tmp puis renommage) après avoir copié la version précédente en
     * data.yml.bak. Les écritures asynchrones peuvent se croiser : {@code seq} garantit qu'une sauvegarde plus
     * ancienne n'écrase jamais une plus récente (elle est alors simplement ignorée).
     */
    private synchronized void writeAtomically(String data, long seq) {
        if (seq <= writtenSeq) {
            return; // une sauvegarde plus récente est déjà sur le disque
        }
        try {
            File dir = file.getParentFile();
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("Impossible de créer " + dir);
            }
            File tmp = new File(dir, file.getName() + ".tmp");
            // écrit puis force l'écriture physique AVANT le renommage : après une coupure de courant (et pas
            // seulement un plantage du processus), data.yml n'est jamais un fichier vide ou à moitié écrit
            try (FileChannel ch = FileChannel.open(tmp.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buf = ByteBuffer.wrap(data.getBytes(StandardCharsets.UTF_8));
                while (buf.hasRemaining()) {
                    ch.write(buf);
                }
                ch.force(true);
            }
            if (file.exists() && fileTrusted) {
                File bakTmp = new File(dir, file.getName() + ".bak.tmp");
                Files.copy(file.toPath(), bakTmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                move(bakTmp, backupFile());
            }
            move(tmp, file);
            fileTrusted = true;
            writtenSeq = seq;
            lastSaveAt = System.currentTimeMillis();
            lastSaveError = null;
        } catch (IOException | RuntimeException e) {
            lastSaveError = e.getClass().getSimpleName() + ": " + e.getMessage();
            dirty = true; // la prochaine sauvegarde automatique réessaiera
            plugin.getLogger().log(Level.SEVERE, "Impossible d'écrire data.yml (nouvel essai à la prochaine sauvegarde)", e);
        }
    }

    private static void move(File from, File to) throws IOException {
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public void markDirty() {
        dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    // ════════════════════════════════════════════════════════════
    //  Joueurs
    // ════════════════════════════════════════════════════════════

    /** Note le pseudo et l'heure de passage d'un joueur (connexion, déconnexion). */
    public void touchPlayer(UUID id, String name) {
        names.put(id, name);
        lastSeen.put(id, System.currentTimeMillis());
        markDirty();
    }

    /** Pseudo connu d'un joueur (même hors ligne), « ? » s'il n'est jamais venu. */
    public String nameOf(UUID id) {
        return names.getOrDefault(id, "?");
    }

    /** Nombre de joueurs déjà venus sur le serveur (connus de data.yml). */
    public int knownPlayerCount() {
        return names.size();
    }

    // ════════════════════════════════════════════════════════════
    //  Mutes (stockés ici, gérés par MuteService)
    // ════════════════════════════════════════════════════════════

    ConfigurationSection mutesSection() {
        return mutesSection;
    }
}
