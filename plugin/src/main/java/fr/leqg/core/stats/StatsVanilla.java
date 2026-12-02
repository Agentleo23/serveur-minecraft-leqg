package fr.leqg.core.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Les statistiques de Minecraft (« vanilla »), sous une forme commune au fichier du jeu et à l'API de Paper : une
 * table « catégorie/clé » → nombre, par exemple {@code custom/deaths}, {@code mined/diamond_ore},
 * {@code killed_by/creeper} (le préfixe {@code minecraft:} est retiré ; une autre espace de noms est gardée). Ce sont
 * exactement les catégories du fichier {@code world/players/stats/<uuid>.json} : {@code custom}, {@code mined},
 * {@code used}, {@code broken}, {@code crafted}, {@code picked_up}, {@code dropped}, {@code killed},
 * {@code killed_by}. Seules les valeurs non nulles sont gardées (comme le fichier).
 *
 * <p>Deux lectures : le fichier (joueur hors ligne ; à lire HORS du thread principal) et l'API (joueur en ligne :
 * {@link #photo(Player)}, thread principal, quelques milliers d'appels très courts).</p>
 */
public final class StatsVanilla {

    /** Les stats qui ne s'additionnent pas (« depuis la dernière mort ») : jamais soustraites ni séparées. */
    public static final List<String> NON_CUMULEES = List.of("custom/time_since_death", "custom/time_since_rest");

    /** Nom Bukkit → identifiant de Minecraft, quand il n'est pas le nom en minuscules (relevé dans CraftStatistic). */
    private static final Map<Statistic, String> EXCEPTIONS = new EnumMap<>(Statistic.class);
    /** Catégorie du fichier des stats à sous-type. */
    private static final Map<Statistic, String> CATEGORIES = new EnumMap<>(Statistic.class);

    static {
        EXCEPTIONS.put(Statistic.ARMOR_CLEANED, "clean_armor");
        EXCEPTIONS.put(Statistic.BANNER_CLEANED, "clean_banner");
        EXCEPTIONS.put(Statistic.DROP_COUNT, "drop");
        EXCEPTIONS.put(Statistic.CAKE_SLICES_EATEN, "eat_cake_slice");
        EXCEPTIONS.put(Statistic.ITEM_ENCHANTED, "enchant_item");
        EXCEPTIONS.put(Statistic.CAULDRON_FILLED, "fill_cauldron");
        EXCEPTIONS.put(Statistic.DISPENSER_INSPECTED, "inspect_dispenser");
        EXCEPTIONS.put(Statistic.DROPPER_INSPECTED, "inspect_dropper");
        EXCEPTIONS.put(Statistic.HOPPER_INSPECTED, "inspect_hopper");
        EXCEPTIONS.put(Statistic.BEACON_INTERACTION, "interact_with_beacon");
        EXCEPTIONS.put(Statistic.BREWINGSTAND_INTERACTION, "interact_with_brewingstand");
        EXCEPTIONS.put(Statistic.CRAFTING_TABLE_INTERACTION, "interact_with_crafting_table");
        EXCEPTIONS.put(Statistic.FURNACE_INTERACTION, "interact_with_furnace");
        EXCEPTIONS.put(Statistic.CHEST_OPENED, "open_chest");
        EXCEPTIONS.put(Statistic.ENDERCHEST_OPENED, "open_enderchest");
        EXCEPTIONS.put(Statistic.SHULKER_BOX_OPENED, "open_shulker_box");
        EXCEPTIONS.put(Statistic.NOTEBLOCK_PLAYED, "play_noteblock");
        EXCEPTIONS.put(Statistic.RECORD_PLAYED, "play_record");
        EXCEPTIONS.put(Statistic.PLAY_ONE_MINUTE, "play_time");
        EXCEPTIONS.put(Statistic.FLOWER_POTTED, "pot_flower");
        EXCEPTIONS.put(Statistic.TRAPPED_CHEST_TRIGGERED, "trigger_trapped_chest");
        EXCEPTIONS.put(Statistic.NOTEBLOCK_TUNED, "tune_noteblock");
        EXCEPTIONS.put(Statistic.CAULDRON_USED, "use_cauldron");

        CATEGORIES.put(Statistic.MINE_BLOCK, "mined");
        CATEGORIES.put(Statistic.USE_ITEM, "used");
        CATEGORIES.put(Statistic.BREAK_ITEM, "broken");
        CATEGORIES.put(Statistic.CRAFT_ITEM, "crafted");
        CATEGORIES.put(Statistic.PICKUP, "picked_up");
        CATEGORIES.put(Statistic.DROP, "dropped");
        CATEGORIES.put(Statistic.KILL_ENTITY, "killed");
        CATEGORIES.put(Statistic.ENTITY_KILLED_BY, "killed_by");
    }

    private StatsVanilla() {
    }

    /** {@code custom/deaths} pour une stat sans sous-type ; la catégorie seule ({@code mined}) pour une stat à sous-type. */
    public static String cle(Statistic s) {
        String cat = CATEGORIES.get(s);
        if (cat != null) {
            return cat;
        }
        return "custom/" + EXCEPTIONS.getOrDefault(s, s.name().toLowerCase(Locale.ROOT));
    }

    /** Catégorie du fichier d'une stat à sous-type ({@code mined}…), null pour une stat sans sous-type. */
    public static @Nullable String categorie(Statistic s) {
        return CATEGORIES.get(s);
    }

    /** « minecraft:diamond_ore » → « diamond_ore » ; une autre espace de noms est gardée. */
    static String court(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    // ════════════════════════════════════════════════════════════
    //  Fichier de Minecraft
    // ════════════════════════════════════════════════════════════

    /**
     * Le contenu d'un fichier de stats ({@code {"stats": {"minecraft:custom": {"minecraft:deaths": 3}, …}}}) mis à
     * plat. Tolérant : une valeur qui n'est pas un nombre entier positif est ignorée ; un texte illisible lève
     * {@link IllegalArgumentException}.
     */
    public static Map<String, Long> lireJson(String json) {
        JsonElement racine;
        try {
            racine = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("JSON illisible", e);
        }
        if (!(racine instanceof JsonObject o)) {
            throw new IllegalArgumentException("pas un objet JSON");
        }
        Map<String, Long> out = new TreeMap<>();
        if (!(o.get("stats") instanceof JsonObject stats)) {
            return out;
        }
        for (Map.Entry<String, JsonElement> cat : stats.entrySet()) {
            if (!(cat.getValue() instanceof JsonObject valeurs)) {
                continue;
            }
            String c = court(cat.getKey());
            for (Map.Entry<String, JsonElement> v : valeurs.entrySet()) {
                try {
                    long n = v.getValue().getAsLong();
                    if (n > 0) {
                        out.put(c + "/" + court(v.getKey()), n);
                    }
                } catch (RuntimeException e) {
                    // valeur abîmée : ignorée
                }
            }
        }
        return out;
    }

    /** Lit le fichier de stats d'un joueur (hors du thread principal) ; table vide s'il n'existe pas. */
    public static Map<String, Long> lireFichier(Path fichier) throws IOException {
        if (!Files.isRegularFile(fichier)) {
            return new TreeMap<>();
        }
        return lireJson(Files.readString(fichier, StandardCharsets.UTF_8));
    }

    // ════════════════════════════════════════════════════════════
    //  API de Paper (joueur en ligne, thread principal)
    // ════════════════════════════════════════════════════════════

    /** Une stat à sous-type et son sous-type, avec sa clé. */
    private record Paire(Statistic stat, @Nullable Material materiau, @Nullable EntityType entite, String cle) {
    }

    /** Les paires utilisables, calculées une fois ; une paire refusée par Paper en est retirée pour toujours. */
    private static volatile @Nullable List<Paire> paires;

    private static List<Paire> paires() {
        List<Paire> p = paires;
        if (p != null) {
            return p;
        }
        List<Paire> l = new ArrayList<>();
        for (Statistic s : Statistic.values()) {
            String cat = CATEGORIES.get(s);
            if (cat == null) {
                continue;
            }
            if (s.getType() == Statistic.Type.ENTITY) {
                for (EntityType t : EntityType.values()) {
                    if (t == EntityType.UNKNOWN || !t.isAlive()) {
                        continue;
                    }
                    try {
                        l.add(new Paire(s, null, t, cat + "/" + court(t.getKey().toString())));
                    } catch (RuntimeException e) {
                        // pas de clé : ignorée
                    }
                }
            } else {
                boolean bloc = s.getType() == Statistic.Type.BLOCK;
                for (Material m : Material.values()) {
                    if (m.isLegacy() || m.isAir() || (bloc ? !m.isBlock() : !m.isItem())) {
                        continue;
                    }
                    l.add(new Paire(s, m, null, cat + "/" + court(m.getKey().toString())));
                }
            }
        }
        p = new CopyOnWriteArrayList<>(l);
        paires = p;
        return p;
    }

    /** Nombre de valeurs lues par une photo (pour le diagnostic). */
    public static int taillePhoto() {
        return paires().size() + Statistic.values().length - CATEGORIES.size();
    }

    /**
     * Toutes les stats d'un joueur en ligne, lues par l'API (THREAD PRINCIPAL). Mêmes clés que le fichier, valeurs
     * non nulles seulement.
     */
    public static Map<String, Long> photo(Player p) {
        Map<String, Long> out = new TreeMap<>();
        for (Statistic s : Statistic.values()) {
            if (s.getType() != Statistic.Type.UNTYPED) {
                continue;
            }
            try {
                int v = p.getStatistic(s);
                if (v > 0) {
                    out.put(cle(s), (long) v);
                }
            } catch (RuntimeException e) {
                // stat inconnue de cette version
            }
        }
        List<Paire> l = paires();
        List<Paire> refusees = null;
        for (Paire x : l) {
            try {
                int v = x.entite() != null ? p.getStatistic(x.stat(), x.entite()) : p.getStatistic(x.stat(), x.materiau());
                if (v > 0) {
                    out.put(x.cle(), (long) v);
                }
            } catch (RuntimeException e) {
                if (refusees == null) {
                    refusees = new ArrayList<>();
                }
                refusees.add(x);
            }
        }
        if (refusees != null) {
            l.removeAll(refusees);
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Calculs (logique pure, testée)
    // ════════════════════════════════════════════════════════════

    /** a − b, clé par clé, jamais négatif (les zéros sont retirés). */
    public static Map<String, Long> moins(Map<String, Long> a, Map<String, Long> b) {
        Map<String, Long> out = new TreeMap<>();
        for (Map.Entry<String, Long> e : a.entrySet()) {
            long v = e.getValue() - b.getOrDefault(e.getKey(), 0L);
            if (v > 0) {
                out.put(e.getKey(), v);
            }
        }
        return out;
    }

    /** a + b, clé par clé (les zéros sont retirés). */
    public static Map<String, Long> plus(Map<String, Long> a, Map<String, Long> b) {
        Map<String, Long> out = new TreeMap<>(a);
        for (Map.Entry<String, Long> e : b.entrySet()) {
            out.merge(e.getKey(), e.getValue(), Long::sum);
        }
        out.values().removeIf(v -> v == 0);
        return out;
    }

    /** Une copie sans les stats qui ne s'additionnent pas. */
    public static Map<String, Long> cumulees(Map<String, Long> m) {
        Map<String, Long> out = new TreeMap<>(m);
        NON_CUMULEES.forEach(out::remove);
        return out;
    }
}
