package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import fr.leqg.progression.TextUtil;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * État persistant PARTAGÉ de la partie (fichier plugins/LEQG/data.yml).
 *
 * <p>Tout est lu/écrit sur le thread principal du serveur. Chaque module garde en plus
 * ses propres données dans la section "modules.&lt;id&gt;" via {@link Module#load}/{@link Module#save}.</p>
 *
 * <p>Toute modification appelle {@link #markDirty()} : l'autosave écrit alors le fichier.</p>
 *
 * <p>Robustesse : écriture atomique (fichier temporaire puis renommage), copie de secours de la version
 * précédente ({@code data.yml.bak}), écritures asynchrones jamais réordonnées (une vieille sauvegarde
 * n'écrase jamais une plus récente). Si data.yml est illisible au démarrage, la copie de secours est
 * utilisée ; si elle l'est aussi, la partie passe en <b>mode sécurité</b> ({@link #isLoadFailed()}) :
 * rien n'est écrit (les fichiers abîmés restent intacts pour être réparés) et les modules ne démarrent pas.</p>
 */
public final class GameState {

    public static final int MIN_CHAPTER = 1;
    public static final int MAX_CHAPTER = 5;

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
    /** Modifications refusées pendant la remise à zéro (une seule ligne de journal par type). */
    private final Set<String> frozenLogged = ConcurrentHashMap.newKeySet();
    private volatile long lastSavePrepareMicros;
    /** false si data.yml était illisible au chargement : il ne doit alors PAS remplacer la bonne copie de secours. */
    private volatile boolean fileTrusted = true;

    // ── Progression globale ──
    private int chapter = MIN_CHAPTER;
    private int lueurs;
    private long lueursEarnedTotal;
    private boolean victory;
    private long victoryAt;
    private final List<String> heroes = new ArrayList<>();

    // ── Brume ──
    private boolean brumeEnabled = true;
    /** Chunks libérés dans l'Overworld (clé = {@link ChunkKey#of(int, int)}). */
    private final Set<Long> unlockedChunks = new HashSet<>();

    // ── Sanctuaire ──
    private boolean sanctuaryBuilt;
    /**
     * Vrai après {@code /leqg reset confirmer} : jusqu'au redémarrage, les modules n'écrivent plus leur état
     * (sinon leur mémoire ressusciterait l'ancienne partie) et la Brume ne bloque personne.
     */
    private volatile boolean resetPending;
    private String sanctuaryWorld;
    private int sanctuaryX;
    private int sanctuaryY;
    private int sanctuaryZ;

    // ── Joueurs ──
    private final Map<UUID, Integer> contributions = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Map<UUID, Long> lastSeen = new HashMap<>();

    // ── Divers ──
    private double manualCostMultiplier = Double.NaN; // NaN = valeur de config.yml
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
                plugin.getLogger().warning("data.yml absent mais " + bak.getName() + " existe : une NOUVELLE partie commence."
                        + " Pour reprendre l'ancienne : arrête le serveur, renomme " + bak.getName() + " en data.yml, redémarre.");
                loadNotice = "data.yml était absent au démarrage : nouvelle partie (l'ancienne copie de secours "
                        + bak.getName() + " existe encore)";
            }
            plugin.getLogger().info("Aucune partie existante : une nouvelle partie va commencer.");
            return;
        }
        YamlConfiguration yml = tryLoad(file);
        if (yml == null && file.length() == 0 && !bak.exists()) {
            // fichier vide et aucune copie de secours : rien à protéger, nouvelle partie
            plugin.getLogger().warning("data.yml est vide (aucune copie de secours) : une nouvelle partie va commencer.");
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
                plugin.getLogger().severe("ou restaure une sauvegarde (bash /data/leqg-restauration.sh), puis redémarre.");
                plugin.getLogger().severe("════════════════════════════════════════════════════════════════");
                return;
            }
            yml = fromBackup;
            dirty = true; // réécrire tout de suite un data.yml sain (la copie de secours, elle, n'est pas touchée)
            loadNotice = "data.yml était illisible : partie restaurée depuis " + bak.getName() + " (sauvegarde précédente)."
                    + " Le fichier abîmé est conservé sous " + broken.getName();
            plugin.getLogger().severe("data.yml illisible : la partie est restaurée depuis " + bak.getName()
                    + " (sauvegarde précédente : au plus une sauvegarde automatique de jeu perdue)."
                    + " Le fichier abîmé est conservé sous " + broken.getName() + ".");
        }
        chapter = clampChapter(yml.getInt("chapitre", MIN_CHAPTER));
        lueurs = Math.max(0, yml.getInt("lueurs", 0));
        lueursEarnedTotal = Math.max(0, yml.getLong("lueurs-gagnees-total", 0));
        victory = yml.getBoolean("victoire", false);
        victoryAt = yml.getLong("victoire-date", 0);
        heroes.clear();
        heroes.addAll(yml.getStringList("heros"));

        brumeEnabled = yml.getBoolean("brume.active", true);
        unlockedChunks.clear();
        for (Object o : yml.getList("brume.chunks", List.of())) {
            if (o instanceof Number n) {
                unlockedChunks.add(n.longValue());
            } else if (o instanceof String s) {
                Long key = ChunkKey.parse(s);
                if (key != null) {
                    unlockedChunks.add(key);
                }
            }
        }

        sanctuaryBuilt = yml.getBoolean("sanctuaire.construit", false);
        sanctuaryWorld = yml.getString("sanctuaire.monde");
        sanctuaryX = yml.getInt("sanctuaire.x");
        sanctuaryY = yml.getInt("sanctuaire.y");
        sanctuaryZ = yml.getInt("sanctuaire.z");

        contributions.clear();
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
                    contributions.put(id, p.getInt("contribution", 0));
                    lastSeen.put(id, p.getLong("vu", 0));
                } catch (IllegalArgumentException ignored) {
                    // clé invalide : ignorée
                }
            }
        }

        manualCostMultiplier = yml.contains("cout-multiplicateur") ? yml.getDouble("cout-multiplicateur") : Double.NaN;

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
        int chunks = unlockedChunks.size();
        plugin.getLogger().info("Partie chargée : chapitre " + chapter + ", " + chunks + " "
                + TextUtil.plural(chunks, "chunk libéré", "chunks libérés") + ", " + lueurs + " "
                + TextUtil.plural(lueurs, "Lueur", "Lueurs") + ".");
    }

    /** Lit un fichier d'état, ou null s'il est illisible (erreur journalisée en français, sans pile d'appels). */
    private YamlConfiguration tryLoad(File f) {
        YamlConfiguration yml = new YamlConfiguration();
        try {
            yml.load(f);
            if (yml.getKeys(false).isEmpty()) {
                // vide (0 octet après une coupure de courant) ou sans aucune donnée (rempli de zéros...) : illisible.
                // LEQG n'écrit jamais de fichier vide, donc ce n'est jamais une « vraie » partie.
                long size = f.length();
                plugin.getLogger().severe(f.getName() + " ne contient aucune donnée de partie (" + size + " "
                        + TextUtil.plural((int) Math.min(size, Integer.MAX_VALUE), "octet", "octets") + ").");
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
        long t0 = System.nanoTime();
        YamlConfiguration yml = new YamlConfiguration();
        yml.options().setHeader(List.of(
                "État de la partie LEQG — généré automatiquement.",
                "Ne pas modifier pendant que le serveur tourne (utiliser les commandes /leqg)."));
        yml.set("version", 1);
        yml.set("chapitre", chapter);
        yml.set("lueurs", lueurs);
        yml.set("lueurs-gagnees-total", lueursEarnedTotal);
        yml.set("victoire", victory);
        yml.set("victoire-date", victoryAt);
        yml.set("heros", new ArrayList<>(heroes));
        yml.set("brume.active", brumeEnabled);
        yml.set("brume.chunks", unlockedChunks.stream().map(ChunkKey::format).sorted().collect(Collectors.toList()));
        yml.set("sanctuaire.construit", sanctuaryBuilt);
        yml.set("sanctuaire.monde", sanctuaryWorld);
        yml.set("sanctuaire.x", sanctuaryX);
        yml.set("sanctuaire.y", sanctuaryY);
        yml.set("sanctuaire.z", sanctuaryZ);
        if (!Double.isNaN(manualCostMultiplier)) {
            yml.set("cout-multiplicateur", manualCostMultiplier);
        }
        for (Map.Entry<UUID, String> e : names.entrySet()) {
            String base = "joueurs." + e.getKey();
            yml.set(base + ".nom", e.getValue());
            yml.set(base + ".contribution", contributions.getOrDefault(e.getKey(), 0));
            yml.set(base + ".vu", lastSeen.getOrDefault(e.getKey(), 0L));
        }
        plugin.mutes().saveInto(yml.createSection("mutes"));

        for (Module module : plugin.modules()) {
            ConfigurationSection target = yml.createSection("modules." + module.id());
            if (resetPending) {
                // partie remise à zéro : sections vides, chaque module repartira de rien au redémarrage
                moduleSections.put(module.id(), target);
                continue;
            }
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

    /** Remet la partie à zéro (chapitre 1, 0 Lueur, Brume pleine, Sanctuaire à reconstruire). */
    public void resetAll() {
        chapter = MIN_CHAPTER;
        lueurs = 0;
        lueursEarnedTotal = 0;
        victory = false;
        victoryAt = 0;
        heroes.clear();
        brumeEnabled = true;
        unlockedChunks.clear();
        sanctuaryBuilt = false;
        contributions.clear();
        moduleSections.clear();
        resetPending = true;
        markDirty();
    }

    /** Vrai entre {@code /leqg reset confirmer} et le redémarrage du serveur. */
    public boolean isResetPending() {
        return resetPending;
    }

    /**
     * Après {@code /leqg reset confirmer} et jusqu'au redémarrage, l'état de la NOUVELLE partie est figé : ce qui
     * se passe encore dans l'ancienne (offrande remplie, quête rendue, Lueurs, chapitre...) ne doit pas la polluer.
     *
     * @return true si la modification doit être ignorée
     */
    boolean frozen(String what) {
        if (!resetPending) {
            return false;
        }
        if (frozenLogged.add(what)) {
            plugin.getLogger().info("Partie remise à zéro, en attente du redémarrage : modification ignorée (" + what + ").");
        }
        return true;
    }

    // ════════════════════════════════════════════════════════════
    //  Chapitre / victoire
    // ════════════════════════════════════════════════════════════

    public int getChapter() {
        return chapter;
    }

    /**
     * Change le chapitre SANS effet de jeu. Pour une vraie transition (titres, événement
     * {@link fr.leqg.core.event.ChapterChangeEvent}), passer par le module progression.
     */
    public void setChapterRaw(int chapter) {
        if (frozen("chapitre")) {
            return;
        }
        this.chapter = clampChapter(chapter);
        markDirty();
    }

    public static int clampChapter(int c) {
        return Math.max(MIN_CHAPTER, Math.min(MAX_CHAPTER, c));
    }

    public boolean isVictory() {
        return victory;
    }

    public long getVictoryAt() {
        return victoryAt;
    }

    public void setVictory(boolean victory) {
        if (frozen("victoire")) {
            return;
        }
        this.victory = victory;
        this.victoryAt = victory ? System.currentTimeMillis() : 0;
        markDirty();
    }

    public List<String> getHeroes() {
        return Collections.unmodifiableList(heroes);
    }

    public void setHeroes(List<String> list) {
        if (frozen("héros")) {
            return;
        }
        heroes.clear();
        heroes.addAll(list);
        markDirty();
    }

    // ════════════════════════════════════════════════════════════
    //  Lueurs (monnaie d'équipe partagée : 1 Lueur = 1 chunk libéré)
    // ════════════════════════════════════════════════════════════

    public int getLueurs() {
        return lueurs;
    }

    /** Ajoute (ou retire si négatif) des Lueurs. Les gains positifs comptent dans le total gagné. */
    public void addLueurs(int amount) {
        if (frozen("Lueurs")) {
            return;
        }
        if (amount > 0) {
            lueursEarnedTotal += amount;
        }
        lueurs = Math.max(0, lueurs + amount);
        markDirty();
    }

    public void setLueurs(int amount) {
        if (frozen("Lueurs")) {
            return;
        }
        lueurs = Math.max(0, amount);
        markDirty();
    }

    /** Retire des Lueurs si possible. @return true si le solde était suffisant. */
    public boolean spendLueurs(int amount) {
        if (frozen("Lueurs")) {
            return false;
        }
        if (amount < 0 || lueurs < amount) {
            return false;
        }
        lueurs -= amount;
        markDirty();
        return true;
    }

    public long getLueursEarnedTotal() {
        return lueursEarnedTotal;
    }

    // ════════════════════════════════════════════════════════════
    //  Brume (stockage brut ; la logique est dans BrumeService)
    // ════════════════════════════════════════════════════════════

    public boolean isBrumeEnabled() {
        return brumeEnabled;
    }

    void setBrumeEnabledRaw(boolean enabled) {
        if (frozen("Brume active/inactive")) {
            return;
        }
        this.brumeEnabled = enabled;
        markDirty();
    }

    Set<Long> unlockedChunksMutable() {
        return unlockedChunks;
    }

    // ════════════════════════════════════════════════════════════
    //  Sanctuaire
    // ════════════════════════════════════════════════════════════

    public boolean isSanctuaryBuilt() {
        return sanctuaryBuilt;
    }

    public String getSanctuaryWorld() {
        return sanctuaryWorld;
    }

    public int getSanctuaryX() {
        return sanctuaryX;
    }

    public int getSanctuaryY() {
        return sanctuaryY;
    }

    public int getSanctuaryZ() {
        return sanctuaryZ;
    }

    /**
     * Enregistre le centre du Sanctuaire : (x, z) = bloc central de la plateforme,
     * y = niveau des blocs du sol de la plateforme (les joueurs se tiennent à y+1).
     */
    public void setSanctuary(String world, int x, int y, int z) {
        if (frozen("emplacement du Sanctuaire")) {
            return;
        }
        this.sanctuaryWorld = world;
        this.sanctuaryX = x;
        this.sanctuaryY = y;
        this.sanctuaryZ = z;
        this.sanctuaryBuilt = true;
        markDirty();
    }

    public void clearSanctuary() {
        if (frozen("emplacement du Sanctuaire")) {
            return;
        }
        this.sanctuaryBuilt = false;
        markDirty();
    }

    // ════════════════════════════════════════════════════════════
    //  Joueurs, contributions, joueurs actifs
    // ════════════════════════════════════════════════════════════

    public void touchPlayer(UUID id, String name) {
        names.put(id, name);
        lastSeen.put(id, System.currentTimeMillis());
        markDirty();
    }

    public void addContribution(UUID id, String name, int points) {
        if (frozen("contributions")) {
            return;
        }
        if (points <= 0) {
            return;
        }
        names.put(id, name);
        contributions.merge(id, points, Integer::sum);
        markDirty();
    }

    public int getContribution(UUID id) {
        return contributions.getOrDefault(id, 0);
    }

    /** Contributions triées par ordre décroissant (nom -> points). */
    public List<Map.Entry<String, Integer>> leaderboard() {
        return contributions.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
                .map(e -> Map.entry(names.getOrDefault(e.getKey(), "?"), e.getValue()))
                .collect(Collectors.toList());
    }

    public Map<UUID, Integer> contributionsView() {
        return Collections.unmodifiableMap(contributions);
    }

    public String nameOf(UUID id) {
        return names.getOrDefault(id, "?");
    }

    /** Nombre de joueurs vus pendant les {@code days} derniers jours (au moins 1). */
    public int activePlayerCount(int days) {
        long limit = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(Math.max(1, days));
        int count = (int) lastSeen.values().stream().filter(t -> t >= limit).count();
        return Math.max(1, Math.max(count, Bukkit.getOnlinePlayers().size()));
    }

    // ════════════════════════════════════════════════════════════
    //  Coûts
    // ════════════════════════════════════════════════════════════

    public double getManualCostMultiplier() {
        return Double.isNaN(manualCostMultiplier)
                ? clampMultiplier(plugin.getConfig().getDouble("couts.multiplicateur", 1.0))
                : manualCostMultiplier;
    }

    public void setManualCostMultiplier(double value) {
        if (frozen("multiplicateur des coûts")) {
            return;
        }
        this.manualCostMultiplier = clampMultiplier(value);
        markDirty();
    }

    /** Multiplicateur raisonnable : entre ×0,05 et ×10 (NaN / infini → ×1). */
    public static double clampMultiplier(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 1.0;
        }
        return Math.max(0.05, Math.min(10.0, value));
    }

    /** Multiplicateur appliqué aux quantités demandées (manuel × auto selon joueurs actifs). */
    public double effectiveCostMultiplier() {
        double m = getManualCostMultiplier();
        if (plugin.getConfig().getBoolean("couts.auto-joueurs-actifs", true)) {
            int active = activePlayerCount(plugin.getConfig().getInt("couts.fenetre-jours", 7));
            m *= autoMultiplierFor(active);
        }
        return m;
    }

    public double autoMultiplierFor(int activePlayers) {
        ConfigurationSection table = plugin.getConfig().getConfigurationSection("couts.table");
        if (table == null) {
            return 1.0;
        }
        double best = 1.0;
        int bestKey = Integer.MIN_VALUE;
        for (String k : table.getKeys(false)) {
            try {
                int n = Integer.parseInt(k.trim());
                if (n <= activePlayers && n > bestKey) {
                    bestKey = n;
                    best = table.getDouble(k, 1.0);
                }
            } catch (NumberFormatException ignored) {
                // clé non numérique
            }
        }
        if (bestKey == Integer.MIN_VALUE) {
            // moins de joueurs que la plus petite entrée : on prend la plus petite
            int min = Integer.MAX_VALUE;
            for (String k : table.getKeys(false)) {
                try {
                    int n = Integer.parseInt(k.trim());
                    if (n < min) {
                        min = n;
                        best = table.getDouble(k, 1.0);
                    }
                } catch (NumberFormatException ignored) {
                    // clé non numérique
                }
            }
        }
        return clampMultiplier(best); // une valeur absurde de couts.table (0, négative...) ne casse pas les offrandes
    }

    // ════════════════════════════════════════════════════════════
    //  Mutes (stockés ici, gérés par MuteService)
    // ════════════════════════════════════════════════════════════

    ConfigurationSection mutesSection() {
        return mutesSection;
    }
}
