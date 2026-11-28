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
            int firstOfferingsWithoutBiome,
            boolean hudBar, boolean hudSidebar, boolean hudTab, String sidebarTitle,
            boolean welcome,
            String victoryTitle, String victorySubtitle, List<String> victoryMessages,
            List<String> victoryMessagesNoHero, int fireworks) {

        /**
         * Le récit de la victoire. Sans aucun nom gravé au Hall des héros (victoire simulée sans offrande ni joueur en
         * jeu), « messages-sans-heros », qui ne parle pas des noms gravés ; s'il est absent ou vide (fichier modifié
         * avant son ajout), « messages ».
         */
        public List<String> victoryStory(boolean noHero) {
            return noHero && !victoryMessagesNoHero.isEmpty() ? victoryMessagesNoHero : victoryMessages;
        }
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

    /**
     * Les rites déjà accomplis quand la partie en est au chapitre {@code chapter} : ceux des chapitres précédents
     * (après la victoire : tous). Seuls comptent les rites qui ouvrent vraiment le chapitre suivant
     * ({@link ChapterDef#hasRite()}). Sert à donner leur part à un joueur qui arrive en cours de partie.
     */
    public List<RiteDef> ritesBefore(int chapter, boolean victory) {
        int last = victory ? GameState.MAX_CHAPTER : GameState.clampChapter(chapter) - 1;
        List<RiteDef> out = new ArrayList<>();
        for (int n = GameState.MIN_CHAPTER; n <= last; n++) {
            ChapterDef ch = chapter(n);
            if (ch.hasRite()) {
                out.add(ch.rite());
            }
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Chargement
    // ════════════════════════════════════════════════════════════

    /** Comme {@link #load(ConfigurationSection, java.util.function.Consumer, java.util.function.Predicate)}, avertissements dans {@code log}. */
    public static ChaptersConfig load(ConfigurationSection root, Logger log, java.util.function.Predicate<String> specValidator) {
        return load(root, log::warning, specValidator);
    }

    /** Biomes de départ par défaut : uniquement des biomes BOISÉS (même liste que chapitres.yml). */
    static final List<String> DEFAULT_START_BIOMES = List.of("forest", "flower_forest", "birch_forest",
            "old_growth_birch_forest", "dappled_forest", "cherry_grove", "taiga", "old_growth_pine_taiga",
            "old_growth_spruce_taiga", "savanna", "dark_forest");

    /** Biomes presque sans arbres : un départ y serait injouable (pas d'établi). */
    static final Set<String> TREELESS_BIOMES = Set.of("plains", "sunflower_plains", "meadow", "snowy_plains", "desert",
            "badlands", "beach", "stony_shore", "ice_spikes", "mushroom_fields", "river", "ocean");

    /**
     * Lit la configuration. {@code specValidator} renvoie true si une description d'objet est valide
     * (vérifiée par le module via ItemSpec) : les entrées invalides sont ignorées. Chaque valeur de mauvais type
     * ou hors limites est signalée à {@code warn} (en français, en nommant la clé), puis remplacée.
     */
    public static ChaptersConfig load(ConfigurationSection root, java.util.function.Consumer<String> warn,
                                      java.util.function.Predicate<String> specValidator) {
        return load(root, warn, specValidator, m -> m.isItem() && !m.isAir());
    }

    /** Idem, avec la vérification des icônes fournie (tests unitaires : pas de registre du serveur). */
    static ChaptersConfig load(ConfigurationSection root, java.util.function.Consumer<String> warn,
                               java.util.function.Predicate<String> specValidator,
                               java.util.function.Predicate<Material> iconValidator) {
        Reader rd = new Reader(warn, iconValidator);
        ConfigurationSection r = section(root, "reglages", rd);
        ConfigurationSection s = section(r, "sanctuaire", rd);
        ConfigurationSection o = section(r, "offrandes", rd);
        ConfigurationSection h = section(r, "hud", rd);
        ConfigurationSection a = section(r, "accueil", rd);
        ConfigurationSection v = section(r, "victoire", rd);

        Set<String> biomes = new LinkedHashSet<>();
        for (String b : rd.strings(s, "biomes-depart")) {
            String id = b.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
            if (TREELESS_BIOMES.contains(id)) {
                warn.accept("[chapitres.yml] reglages.sanctuaire.biomes-depart : « " + id + " » n'a presque pas d'arbres "
                        + "(départ sans bois = pas d'établi) : biome ignoré.");
                continue;
            }
            biomes.add(id);
        }
        if (biomes.isEmpty()) {
            warn.accept("[chapitres.yml] reglages.sanctuaire.biomes-depart est vide : liste par défaut utilisée (biomes boisés).");
            biomes.addAll(DEFAULT_START_BIOMES);
        }

        Settings settings = new Settings(
                rd.integer(s, "rayon-recherche", 1500, 64, 20000),
                Collections.unmodifiableSet(biomes),
                rd.decimal(s, "note-acceptee", 4, 0, 1000),
                rd.integer(s, "candidats-max", 24, 1, 500),
                rd.integer(s, "largeur-raccord", 5, 0, 12),
                rd.integer(s, "hauteur-degagee", 12, 4, 40),
                rd.bool(s, "abattre-arbres", true),
                rd.integer(s, "rayon-depart", 1, 0, 4),
                rd.integer(s, "pourcentage-sommeil", 33, 0, 101),
                rd.integer(o, "relances-par-offrande", 2, 0, 50),
                rd.decimal(o, "distance-depot", 6, 2, 64),
                rd.integer(o, "quantite-max", 192, 1, 2304),
                rd.decimal(o, "variation", 0.15, 0, 0.9),
                rd.bool(o, "annoncer-depots", true),
                rd.integer(o, "premieres-sans-biome", 2, 0, 1000),
                rd.bool(h, "barre-de-boss", true),
                rd.bool(h, "tableau-lateral", true),
                rd.bool(h, "liste-des-joueurs", true),
                rd.string(h, "titre-tableau", "<gradient:#8ec5fc:#e0c3fc><bold>✦ La Brume ✦</bold></gradient>"),
                rd.bool(a, "actif", true),
                rd.string(v, "titre", "<gold><bold>Valbrume est libérée !</bold></gold>"),
                rd.string(v, "sous-titre", "<gray>L'Ombre Ailée est tombée.</gray>"),
                List.copyOf(rd.strings(v, "messages")),
                List.copyOf(rd.strings(v, "messages-sans-heros")),
                rd.integer(v, "feux-artifice", 40, 0, 200));

        Map<Integer, ChapterDef> chapters = new java.util.HashMap<>();
        ConfigurationSection cs = section(root, "chapitres", rd);
        for (int n = GameState.MIN_CHAPTER; n <= GameState.MAX_CHAPTER; n++) {
            ConfigurationSection c = cs.getConfigurationSection(String.valueOf(n));
            if (c == null) {
                warn.accept("[chapitres.yml] chapitre " + n + " absent : chapitre minimal utilisé.");
                c = new org.bukkit.configuration.MemoryConfiguration();
            }
            chapters.put(n, readChapter(n, c, rd, specValidator));
        }
        return new ChaptersConfig(settings, Collections.unmodifiableMap(chapters));
    }

    private static ChapterDef readChapter(int n, ConfigurationSection c, Reader rd,
                                          java.util.function.Predicate<String> specValidator) {
        java.util.function.Consumer<String> warn = rd.warn;
        String ctx = "chapitres.yml, chapitre " + n;
        String name = rd.string(c, "nom", "Chapitre " + n);
        String iconName = rd.string(c, "icone", "BOOK");
        Material icon = Material.matchMaterial(iconName);
        if (icon == null || !rd.iconValidator.test(icon)) {
            warn.accept("[" + ctx + "] icone : objet inconnu « " + iconName + " » (livre utilisé).");
            icon = Material.BOOK;
        }
        BossBar.Color barColor;
        String barName = rd.string(c, "couleur-barre", "white");
        try {
            barColor = BossBar.Color.valueOf(barName.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            warn.accept("[" + ctx + "] couleur-barre : « " + barName + " » inconnue (pink, blue, red, green, yellow, purple, white) : white utilisé.");
            barColor = BossBar.Color.WHITE;
        }
        String color = rd.string(c, "couleur", "#e0c3fc");
        if (!color.matches("#[0-9a-fA-F]{6}") && !color.matches("[a-z_]+")) {
            warn.accept("[" + ctx + "] couleur : « " + color + " » invalide (ex. \"#9be7a6\" ou light_purple) : #e0c3fc utilisé.");
            color = "#e0c3fc";
        }

        List<PoolEntry> pool = readEntries(c.getMapList("pool"), ctx + ", pool", warn, specValidator, false);
        if (pool.isEmpty()) {
            warn.accept("[" + ctx + "] pool vide ou invalide : pool de secours (bûches, pierre).");
            pool = List.of(new PoolEntry("#logs|Bûches (toutes essences)", 32, 1, 1, 0, null, false),
                    new PoolEntry("COBBLESTONE", 64, 1, 1, 0, null, false));
        }
        int min = rd.integer(c, "objets-par-offrande.min", 2, 1, 9);
        int max = rd.integer(c, "objets-par-offrande.max", 3, 1, 9);
        if (max < min) {
            warn.accept("[" + ctx + "] objets-par-offrande : max (" + max + ") plus petit que min (" + min + ") : max = " + min + " utilisé.");
            max = min;
        }

        RiteDef rite = null;
        ConfigurationSection rs = c.getConfigurationSection("rite");
        if (rs != null) {
            List<PoolEntry> items = readEntries(rs.getMapList("objets"), ctx + ", rite", warn, specValidator, true);
            if (items.isEmpty()) {
                warn.accept("[" + ctx + "] rite sans objet valide : ignoré (le chapitre passera directement au suivant).");
            } else {
                List<String> rewards = new ArrayList<>();
                for (String rw : rd.strings(rs, "recompense.objets")) {
                    try {
                        RewardSpec.parse(rw);
                        rewards.add(rw);
                    } catch (IllegalArgumentException e) {
                        warn.accept("[" + ctx + ", récompense] " + e.getMessage());
                    }
                }
                rite = new RiteDef(rd.string(rs, "nom", "Le Rite"), List.copyOf(rd.strings(rs, "annonce")),
                        List.copyOf(items), rd.integer(rs, "recompense.lueurs", 0, 0, 1000), List.copyOf(rewards));
            }
        }
        int quota = rd.integer(c, "offrandes", n >= GameState.MAX_CHAPTER ? 0 : 8, 0, 1000);
        if (n >= GameState.MAX_CHAPTER && rite != null) {
            warn.accept("[" + ctx + "] le dernier chapitre n'a pas de rite (victoire = Dragon vaincu) : rite ignoré.");
            rite = null;
        }
        String objective = c.isSet("objectif") ? rd.string(c, "objectif", "") : null;
        return new ChapterDef(n, name, rd.string(c, "sous-titre", ""), icon, color, barColor,
                rd.string(c, "titre", "<gold><bold>Chapitre " + n + " — " + name + "</bold></gold>"),
                rd.string(c, "titre-sous", ""), objective,
                List.copyOf(rd.strings(c, "intro")), List.copyOf(rd.strings(c, "journal")),
                quota, rd.integer(c, "lueurs-par-offrande", n, 0, 1000), min, max, List.copyOf(pool), rite);
    }

    private static List<PoolEntry> readEntries(List<Map<?, ?>> maps, String ctx, java.util.function.Consumer<String> warn,
                                               java.util.function.Predicate<String> specValidator, boolean rite) {
        List<PoolEntry> out = new ArrayList<>();
        int i = 0;
        for (Map<?, ?> m : maps) {
            i++;
            Object spec = m.get("objet");
            if (!(spec instanceof String str) || str.isBlank()) {
                warn.accept("[" + ctx + " #" + i + "] « objet » manquant : entrée ignorée.");
                continue;
            }
            if (!specValidator.test(str)) {
                continue; // déjà journalisé par le validateur
            }
            String where = "[" + ctx + " #" + i + ", « " + str + " »] ";
            int base = intOf(m.get("quantite"), -1);
            if (base < 1) {
                warn.accept(where + "quantite : « " + m.get("quantite") + " » invalide (nombre entier ≥ 1) : 1 utilisé.");
                base = 1;
            }
            int weight = entryInt(m, "poids", 1, where, warn);
            int points = entryInt(m, "points", 1, where, warn);
            int cap = entryInt(m, "max", 0, where, warn);
            Object fixe = m.get("fixe");
            if (fixe != null && !(fixe instanceof Boolean)) {
                warn.accept(where + "fixe : « " + fixe + " » doit valoir true ou false : false utilisé.");
            }
            boolean biome = entryYesNo(m, "selon-biome", where, warn);
            if (biome && rite) {
                warn.accept(where + "selon-biome : sans effet dans un rite (un rite ne doit demander que des objets "
                        + "toujours obtenables, il ne se relance pas).");
                biome = false;
            }
            try {
                out.add(new PoolEntry(str, base, weight, points, cap,
                        m.get("groupe") == null ? null : String.valueOf(m.get("groupe")),
                        rite && Boolean.TRUE.equals(fixe), biome));
            } catch (IllegalArgumentException e) {
                warn.accept(where + e.getMessage());
            }
        }
        return out;
    }

    /**
     * Oui/non d'une entrée de pool (absent = non) : true/false, oui/non, vrai/faux ; toute autre valeur est
     * signalée et vaut non.
     */
    static boolean entryYesNo(Map<?, ?> m, String key, String where, java.util.function.Consumer<String> warn) {
        Object raw = m.get(key);
        if (raw == null) {
            return false;
        }
        if (raw instanceof Boolean b) {
            return b;
        }
        String t = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
        if (t.equals("oui") || t.equals("vrai") || t.equals("true")) {
            return true;
        }
        if (t.equals("non") || t.equals("faux") || t.equals("false")) {
            return false;
        }
        warn.accept(where + key + " : « " + raw + " » doit valoir oui ou non : non utilisé.");
        return false;
    }

    /** Valeur entière d'une entrée de pool (≥ 0), avec avertissement si elle est invalide. */
    private static int entryInt(Map<?, ?> m, String key, int def, String where, java.util.function.Consumer<String> warn) {
        Object raw = m.get(key);
        if (raw == null) {
            return def;
        }
        int v = intOf(raw, Integer.MIN_VALUE);
        if (v == Integer.MIN_VALUE) {
            warn.accept(where + key + " : « " + raw + " » n'est pas un nombre entier : " + def + " utilisé.");
            return def;
        }
        if (v < 0) {
            warn.accept(where + key + " = " + v + " est négatif : 0 utilisé.");
            return 0;
        }
        return v;
    }

    /**
     * Lecture typée des réglages : une valeur de mauvais type ou hors limites est signalée (clé complète,
     * valeur lue, valeur utilisée) au lieu d'être corrigée en silence. Une clé absente prend sa valeur par défaut.
     */
    static final class Reader {
        final java.util.function.Consumer<String> warn;
        final java.util.function.Predicate<Material> iconValidator;

        Reader(java.util.function.Consumer<String> warn, java.util.function.Predicate<Material> iconValidator) {
            this.warn = warn;
            this.iconValidator = iconValidator;
        }

        static String path(ConfigurationSection s, String key) {
            String base = s.getCurrentPath();
            return base == null || base.isEmpty() ? key : base + "." + key;
        }

        private void bad(ConfigurationSection s, String key, String problem, Object used) {
            warn.accept("[chapitres.yml] " + path(s, key) + " : " + problem + " : " + used + " utilisé.");
        }

        int integer(ConfigurationSection s, String key, int def, int lo, int hi) {
            if (!s.isSet(key)) {
                return def;
            }
            Object raw = s.get(key);
            int v;
            if (raw instanceof Number num) {
                double d = num.doubleValue();
                v = (int) Math.round(d);
                if (d != Math.rint(d)) {
                    bad(s, key, "« " + raw + " » n'est pas un nombre entier", v);
                }
            } else {
                int parsed = intOf(raw, Integer.MIN_VALUE);
                if (parsed == Integer.MIN_VALUE) {
                    bad(s, key, "« " + raw + " » n'est pas un nombre entier", def + " (valeur par défaut)");
                    return def;
                }
                v = parsed;
            }
            if (v < lo || v > hi) {
                int c = clamp(v, lo, hi);
                bad(s, key, v + " est hors limites (" + lo + " à " + hi + ")", c);
                return c;
            }
            return v;
        }

        double decimal(ConfigurationSection s, String key, double def, double lo, double hi) {
            if (!s.isSet(key)) {
                return def;
            }
            Object raw = s.get(key);
            double v;
            if (raw instanceof Number num) {
                v = num.doubleValue();
            } else {
                try {
                    v = Double.parseDouble(String.valueOf(raw).trim().replace(',', '.'));
                } catch (NumberFormatException e) {
                    bad(s, key, "« " + raw + " » n'est pas un nombre", fmt(def) + " (valeur par défaut)");
                    return def;
                }
            }
            if (Double.isNaN(v) || v < lo || v > hi) {
                double c = Double.isNaN(v) ? def : Math.max(lo, Math.min(hi, v));
                bad(s, key, raw + " est hors limites (" + fmt(lo) + " à " + fmt(hi) + ")", fmt(c));
                return c;
            }
            return v;
        }

        boolean bool(ConfigurationSection s, String key, boolean def) {
            if (!s.isSet(key)) {
                return def;
            }
            Object raw = s.get(key);
            if (raw instanceof Boolean b) {
                return b;
            }
            String t = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
            if (t.equals("oui") || t.equals("vrai")) {
                return true;
            }
            if (t.equals("non") || t.equals("faux")) {
                return false;
            }
            bad(s, key, "« " + raw + " » doit valoir true ou false", def);
            return def;
        }

        String string(ConfigurationSection s, String key, String def) {
            if (!s.isSet(key)) {
                return def;
            }
            Object raw = s.get(key);
            if (raw instanceof String str) {
                return str;
            }
            if (raw instanceof Number || raw instanceof Boolean) {
                return String.valueOf(raw);
            }
            bad(s, key, "un texte est attendu (entre guillemets), pas une liste ni une section", "« " + def + " »");
            return def;
        }

        List<String> strings(ConfigurationSection s, String key) {
            if (!s.isSet(key)) {
                return List.of();
            }
            if (!s.isList(key)) {
                // pas bad() : « … utilisé » ne s'accorde pas avec une liste
                Object raw = s.get(key);
                String problem = "[chapitres.yml] " + path(s, key) + " : une liste est attendue (lignes commençant par « - »)";
                if (raw instanceof String str && !str.isBlank()) {
                    warn.accept(problem + " : ce texte est gardé comme une seule ligne.");
                    return List.of(str);
                }
                warn.accept(problem + " : valeur ignorée.");
                return List.of();
            }
            return s.getStringList(key);
        }

        static String fmt(double d) {
            return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
        }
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

    private static ConfigurationSection section(ConfigurationSection parent, String key, Reader rd) {
        ConfigurationSection s = parent.getConfigurationSection(key);
        if (s == null && parent.isSet(key)) {
            rd.warn.accept("[chapitres.yml] " + Reader.path(parent, key) + " : une section est attendue (clés indentées "
                    + "en dessous) : valeurs par défaut utilisées.");
        }
        return s != null ? s : parent.createSection(key);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
