package fr.leqg.progression;

import fr.leqg.core.GameState;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Contenu de chapitres.yml, lu une fois (et à chaque /leqg reload) puis immuable.
 * Toute valeur absente ou invalide est remplacée par une valeur par défaut, avec un WARNING en français.
 */
public final class ChaptersConfig {

    /** Réglages généraux du module (section « reglages »). */
    public record Settings(
            int searchRadius, Set<String> goodBiomes, double acceptedScore, int maxCandidates,
            int blendWidth, int clearHeight, boolean fellTrees, int startRadius, int sleepPercentage,
            int rerollsPerOffering, double depositDistance, int globalMax, double variation, boolean announceDeposits,
            boolean hudBar, boolean hudSidebar, boolean hudTab, String sidebarTitle,
            boolean welcome,
            String victoryTitle, String victorySubtitle, List<String> victoryMessages, int fireworks) {
    }

    /** Rite de fin de chapitre. */
    public record RiteDef(String name, List<String> announce, List<PoolEntry> items, int lueurs, List<String> rewards) {
    }

    /** Un chapitre. */
    public record ChapterDef(int number, String name, String subtitle, Material icon, String color,
                             BossBar.Color barColor, String title, String titleSub, @Nullable String objective,
                             List<String> intro, List<String> journal, int quota, int lueursPerOffering,
                             int minItems, int maxItems, List<PoolEntry> pool, @Nullable RiteDef rite) {

        /** true si le chapitre se termine par un rite après {@link #quota()} offrandes. */
        public boolean hasRite() {
            return rite != null && quota > 0;
        }
    }

    private final Settings settings;
    private final Map<Integer, ChapterDef> chapters;

    private ChaptersConfig(Settings settings, Map<Integer, ChapterDef> chapters) {
        this.settings = settings;
        this.chapters = chapters;
    }

    public Settings settings() {
        return settings;
    }

    /** Chapitre {@code n} (borné à 1..5, jamais null). */
    public ChapterDef chapter(int n) {
        return chapters.get(GameState.clampChapter(n));
    }

    // ════════════════════════════════════════════════════════════
    //  Chargement
    // ════════════════════════════════════════════════════════════

    /**
     * Lit la configuration. {@code specValidator} renvoie true si une description d'objet est valide
     * (vérifiée par le module via ItemSpec) : les entrées invalides sont ignorées.
     */
    public static ChaptersConfig load(ConfigurationSection root, Logger log, java.util.function.Predicate<String> specValidator) {
        ConfigurationSection r = section(root, "reglages");
        ConfigurationSection s = section(r, "sanctuaire");
        ConfigurationSection o = section(r, "offrandes");
        ConfigurationSection h = section(r, "hud");
        ConfigurationSection a = section(r, "accueil");
        ConfigurationSection v = section(r, "victoire");

        Set<String> biomes = new LinkedHashSet<>();
        for (String b : s.getStringList("biomes-depart")) {
            biomes.add(b.trim().toLowerCase(Locale.ROOT).replace("minecraft:", ""));
        }
        if (biomes.isEmpty()) {
            log.warning("[chapitres.yml] reglages.sanctuaire.biomes-depart est vide : liste par défaut utilisée.");
            biomes.addAll(List.of("plains", "sunflower_plains", "meadow", "forest", "flower_forest", "birch_forest",
                    "cherry_grove", "taiga", "savanna"));
        }

        Settings settings = new Settings(
                clamp(s.getInt("rayon-recherche", 1500), 64, 20000),
                Collections.unmodifiableSet(biomes),
                Math.max(0, s.getDouble("note-acceptee", 4)),
                clamp(s.getInt("candidats-max", 24), 1, 500),
                clamp(s.getInt("largeur-raccord", 5), 0, 12),
                clamp(s.getInt("hauteur-degagee", 12), 4, 40),
                s.getBoolean("abattre-arbres", true),
                clamp(s.getInt("rayon-depart", 1), 0, 4),
                clamp(s.getInt("pourcentage-sommeil", 34), 0, 101),
                clamp(o.getInt("relances-par-offrande", 2), 0, 50),
                Math.max(2, o.getDouble("distance-depot", 6)),
                clamp(o.getInt("quantite-max", 192), 1, 2304),
                Math.max(0, Math.min(0.9, o.getDouble("variation", 0.15))),
                o.getBoolean("annoncer-depots", true),
                h.getBoolean("barre-de-boss", true),
                h.getBoolean("tableau-lateral", true),
                h.getBoolean("liste-des-joueurs", true),
                h.getString("titre-tableau", "<gradient:#8ec5fc:#e0c3fc><bold>✦ La Brume ✦</bold></gradient>"),
                a.getBoolean("actif", true),
                v.getString("titre", "<gold><bold>Valbrume est libérée !</bold></gold>"),
                v.getString("sous-titre", "<gray>L'Ombre Ailée est tombée.</gray>"),
                List.copyOf(v.getStringList("messages")),
                clamp(v.getInt("feux-artifice", 40), 0, 200));

        Map<Integer, ChapterDef> chapters = new java.util.HashMap<>();
        ConfigurationSection cs = section(root, "chapitres");
        for (int n = GameState.MIN_CHAPTER; n <= GameState.MAX_CHAPTER; n++) {
            ConfigurationSection c = cs.getConfigurationSection(String.valueOf(n));
            if (c == null) {
                log.warning("[chapitres.yml] chapitre " + n + " absent : chapitre minimal utilisé.");
                c = new org.bukkit.configuration.MemoryConfiguration();
            }
            chapters.put(n, readChapter(n, c, log, specValidator));
        }
        return new ChaptersConfig(settings, Collections.unmodifiableMap(chapters));
    }

    private static ChapterDef readChapter(int n, ConfigurationSection c, Logger log,
                                          java.util.function.Predicate<String> specValidator) {
        String ctx = "chapitres.yml, chapitre " + n;
        String name = c.getString("nom", "Chapitre " + n);
        Material icon = Material.matchMaterial(c.getString("icone", "BOOK"));
        if (icon == null || !icon.isItem() || icon.isAir()) {
            log.warning("[" + ctx + "] icône inconnue : « " + c.getString("icone") + " » (livre utilisé).");
            icon = Material.BOOK;
        }
        BossBar.Color barColor;
        try {
            barColor = BossBar.Color.valueOf(c.getString("couleur-barre", "white").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warning("[" + ctx + "] couleur-barre inconnue (pink, blue, red, green, yellow, purple, white).");
            barColor = BossBar.Color.WHITE;
        }
        String color = c.getString("couleur", "#e0c3fc");
        if (!color.matches("#[0-9a-fA-F]{6}") && !color.matches("[a-z_]+")) {
            log.warning("[" + ctx + "] couleur invalide : « " + color + " ».");
            color = "#e0c3fc";
        }

        List<PoolEntry> pool = readEntries(c.getMapList("pool"), ctx + ", pool", log, specValidator, false);
        if (pool.isEmpty()) {
            log.warning("[" + ctx + "] pool vide ou invalide : pool de secours (bûches, pierre).");
            pool = List.of(new PoolEntry("#logs|Bûches (toutes essences)", 32, 1, 1, 0, null, false),
                    new PoolEntry("COBBLESTONE", 64, 1, 1, 0, null, false));
        }
        int min = clamp(c.getInt("objets-par-offrande.min", 2), 1, 9);
        int max = clamp(c.getInt("objets-par-offrande.max", 3), min, 9);

        RiteDef rite = null;
        ConfigurationSection rs = c.getConfigurationSection("rite");
        if (rs != null) {
            List<PoolEntry> items = readEntries(rs.getMapList("objets"), ctx + ", rite", log, specValidator, true);
            if (items.isEmpty()) {
                log.warning("[" + ctx + "] rite sans objet valide : ignoré (le chapitre passera directement au suivant).");
            } else {
                List<String> rewards = new ArrayList<>();
                for (String rw : rs.getStringList("recompense.objets")) {
                    try {
                        RewardSpec.parse(rw);
                        rewards.add(rw);
                    } catch (IllegalArgumentException e) {
                        log.warning("[" + ctx + ", récompense] " + e.getMessage());
                    }
                }
                rite = new RiteDef(rs.getString("nom", "Le Rite"), List.copyOf(rs.getStringList("annonce")),
                        List.copyOf(items), Math.max(0, rs.getInt("recompense.lueurs", 0)), List.copyOf(rewards));
            }
        }
        int quota = Math.max(0, c.getInt("offrandes", n >= GameState.MAX_CHAPTER ? 0 : 8));
        if (n >= GameState.MAX_CHAPTER && rite != null) {
            log.warning("[" + ctx + "] le dernier chapitre n'a pas de rite (victoire = Dragon vaincu) : rite ignoré.");
            rite = null;
        }
        return new ChapterDef(n, name, c.getString("sous-titre", ""), icon, color, barColor,
                c.getString("titre", "<gold><bold>Chapitre " + n + " — " + name + "</bold></gold>"),
                c.getString("titre-sous", ""), c.getString("objectif"),
                List.copyOf(c.getStringList("intro")), List.copyOf(c.getStringList("journal")),
                quota, clamp(c.getInt("lueurs-par-offrande", n), 0, 1000), min, max, List.copyOf(pool), rite);
    }

    private static List<PoolEntry> readEntries(List<Map<?, ?>> maps, String ctx, Logger log,
                                               java.util.function.Predicate<String> specValidator, boolean rite) {
        List<PoolEntry> out = new ArrayList<>();
        int i = 0;
        for (Map<?, ?> m : maps) {
            i++;
            Object spec = m.get("objet");
            if (!(spec instanceof String str) || str.isBlank()) {
                log.warning("[" + ctx + " #" + i + "] « objet » manquant : entrée ignorée.");
                continue;
            }
            if (!specValidator.test(str)) {
                continue; // déjà journalisé par le validateur
            }
            int base = intOf(m.get("quantite"), -1);
            if (base < 1) {
                log.warning("[" + ctx + " #" + i + "] quantité invalide pour « " + str + " » : 1 utilisé.");
                base = 1;
            }
            try {
                out.add(new PoolEntry(str, base, intOf(m.get("poids"), 1), intOf(m.get("points"), 1),
                        intOf(m.get("max"), 0), m.get("groupe") == null ? null : String.valueOf(m.get("groupe")),
                        rite && Boolean.TRUE.equals(m.get("fixe"))));
            } catch (IllegalArgumentException e) {
                log.warning("[" + ctx + " #" + i + "] " + e.getMessage());
            }
        }
        return out;
    }

    private static int intOf(Object o, int def) {
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    private static ConfigurationSection section(ConfigurationSection parent, String key) {
        ConfigurationSection s = parent.getConfigurationSection(key);
        return s != null ? s : parent.createSection(key);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
