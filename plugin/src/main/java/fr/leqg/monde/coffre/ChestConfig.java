package fr.leqg.monde.coffre;

import fr.leqg.monde.util.ItemDef;
import fr.leqg.monde.util.Checked;
import fr.leqg.monde.util.Yaml;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Contenu de coffres.yml : apparition des Coffres de Brume, butin par chapitre, Pages perdues d'Aldric. */
public final class ChestConfig {

    /** Une Page perdue : chapitre minimal, titre, et pages du livre (MiniMessage). */
    public record PageDef(int number, int chapterMin, String title, List<String> bookPages) {
        public PageDef {
            bookPages = List.copyOf(bookPages);
        }
    }

    private final double spawnChance;
    private final Set<String> causes;
    private final double lueurChance;
    private final int lueurAmount;
    private final double pageChance;
    private final int pity;
    private final List<PageDef> pages;
    private final int finalLueurs;
    private final int finalXp;
    private final List<ItemDef> finalItems;
    private final TreeMap<Integer, LootTable> loot;
    private final int particleRange;

    private ChestConfig(double spawnChance, Set<String> causes, double lueurChance, int lueurAmount,
                        double pageChance, int pity, List<PageDef> pages, int finalLueurs, int finalXp,
                        List<ItemDef> finalItems, TreeMap<Integer, LootTable> loot, int particleRange) {
        this.spawnChance = spawnChance;
        this.causes = causes;
        this.lueurChance = lueurChance;
        this.lueurAmount = lueurAmount;
        this.pageChance = pageChance;
        this.pity = pity;
        this.pages = pages;
        this.finalLueurs = finalLueurs;
        this.finalXp = finalXp;
        this.finalItems = finalItems;
        this.loot = loot;
        this.particleRange = particleRange;
    }

    public static ChestConfig parse(ConfigurationSection root, Consumer<String> warn) {
        return parse(root, null, warn);
    }

    /**
     * Lit coffres.yml. Si les Pages d'Aldric ou le butin du fichier sont inutilisables (section cassée, aucune
     * page avec du texte, aucune table de butin), ceux de {@code defaults} (le fichier d'origine du plugin) sont
     * utilisés à la place, avec un avertissement : une faute de frappe ne doit pas vider les coffres.
     */
    public static ChestConfig parse(ConfigurationSection root, @Nullable ConfigurationSection defaults,
                                    Consumer<String> warn) {
        ChestConfig cfg = parseRaw(root, warn);
        if (defaults == null || defaults == root || (cfg.hasReadablePages() && !cfg.loot.isEmpty())) {
            return cfg;
        }
        ChestConfig def = parseRaw(defaults, x -> { });
        List<PageDef> pages = cfg.pages;
        TreeMap<Integer, LootTable> loot = cfg.loot;
        if (!cfg.hasReadablePages() && def.hasReadablePages()) {
            warn.accept("coffres.yml : Pages d'Aldric illisibles : pages d'origine utilisées (corrige « pages.liste » puis /leqg reload)");
            pages = def.pages;
        }
        if (cfg.loot.isEmpty() && !def.loot.isEmpty()) {
            warn.accept("coffres.yml : aucune table de butin utilisable : butin d'origine utilisé (corrige « butin » puis /leqg reload)");
            loot = def.loot;
        }
        return new ChestConfig(cfg.spawnChance, cfg.causes, cfg.lueurChance, cfg.lueurAmount, cfg.pageChance, cfg.pity,
                pages, cfg.finalLueurs, cfg.finalXp, cfg.finalItems, loot, cfg.particleRange);
    }

    /** Au moins une page porte un vrai texte (pas seulement « page trop abîmée »). */
    private boolean hasReadablePages() {
        for (PageDef p : pages) {
            if (!p.bookPages().isEmpty() && !p.bookPages().get(0).equals(DAMAGED_PAGE)) {
                return true;
            }
        }
        return false;
    }

    private static final String DAMAGED_PAGE = "<gray><italic>(La page est trop abîmée pour être lue.)";

    private static ChestConfig parseRaw(ConfigurationSection root, Consumer<String> warn) {
        Map<String, Object> a = Yaml.map(root.getConfigurationSection("apparition"));
        Map<String, Object> o = Yaml.map(root.getConfigurationSection("ouverture"));
        Map<String, Object> bonus = Yaml.map(o.get("lueur-bonus"));
        Map<String, Object> p = Yaml.map(root.getConfigurationSection("pages"));
        Map<String, Object> fin = Yaml.map(p.get("recompense-finale"));

        Set<String> causes = new HashSet<>();
        for (String c : Yaml.strList(a, "causes")) {
            causes.add(c.trim().toUpperCase(Locale.ROOT));
        }
        if (causes.isEmpty()) {
            causes.add("LUEUR");
        }

        List<PageDef> pages = new ArrayList<>();
        int n = 0;
        for (Object node : Yaml.list(p, "liste")) {
            n++;
            Map<String, Object> m = Yaml.map(node);
            List<String> text = Yaml.strList(m, "texte");
            if (text.isEmpty()) {
                warn.accept("coffres.yml : la page d'Aldric n°" + n + " n'a pas de texte");
                text = List.of(DAMAGED_PAGE);
            }
            pages.add(new PageDef(n, Math.max(1, Yaml.integer(m, "chapitre-min", 1)),
                    Yaml.str(m, "titre", "Page " + n), text));
        }
        if (pages.isEmpty()) {
            warn.accept("coffres.yml : aucune Page perdue d'Aldric définie");
        }

        TreeMap<Integer, LootTable> loot = new TreeMap<>();
        Map<String, Object> b = Yaml.map(root.getConfigurationSection("butin"));
        for (Map.Entry<String, Object> e : b.entrySet()) {
            int chapter;
            try {
                chapter = Integer.parseInt(e.getKey().trim());
            } catch (NumberFormatException ex) {
                warn.accept("coffres.yml : butin « " + e.getKey() + " » ignoré (numéro de chapitre attendu)");
                continue;
            }
            Map<String, Object> t = Yaml.map(e.getValue());
            List<Object> rolls = Yaml.list(t, "tirages");
            int rMin = rolls.size() >= 1 && rolls.get(0) instanceof Number x ? x.intValue() : 4;
            int rMax = rolls.size() >= 2 && rolls.get(1) instanceof Number x ? x.intValue() : rMin;
            List<LootTable.Entry> entries = new ArrayList<>();
            for (Object it : Yaml.list(t, "objets")) {
                Map<String, Object> m = Yaml.map(it);
                try {
                    ItemDef item = ItemDef.parse(it);
                    entries.add(new LootTable.Entry(item, Yaml.integer(m, "min", item.amount()),
                            Yaml.integer(m, "max", Yaml.integer(m, "min", item.amount())),
                            Math.max(0, Yaml.dbl(m, "poids", 10))));
                } catch (IllegalArgumentException ex) {
                    warn.accept("coffres.yml, butin du chapitre " + chapter + " : " + ex.getMessage());
                }
            }
            if (entries.isEmpty()) {
                warn.accept("coffres.yml : butin du chapitre " + chapter + " vide");
                continue;
            }
            loot.put(chapter, new LootTable(rMin, rMax, entries));
        }
        if (loot.isEmpty()) {
            warn.accept("coffres.yml : aucune table de butin lisible");
        }

        List<String> problems = new ArrayList<>();
        List<ItemDef> finalItems = ItemDef.parseList(Yaml.list(fin, "objets"), problems::add, "récompense finale");
        problems.forEach(x -> warn.accept("coffres.yml : " + x));

        Checked c = new Checked("coffres.yml", warn);
        // lu par le gestionnaire des coffres (au moins 1) : vérifié ici pour signaler une mauvaise valeur
        c.integer(a, "apparition.max-non-ouverts", 40, 1, 100_000);
        return new ChestConfig(c.number(a, "apparition.chance", 0.25, 0, 1), Set.copyOf(causes),
                c.number(bonus, "ouverture.lueur-bonus.chance", 0.12, 0, 1),
                c.integer(bonus, "ouverture.lueur-bonus.quantite", 1, 0, 1000),
                c.number(p, "pages.chance", 0.35, 0, 1), c.integer(p, "pages.pitie", 4, Integer.MIN_VALUE, 1000), List.copyOf(pages),
                c.integer(fin, "pages.recompense-finale.lueurs", 5, 0, 10_000), c.integer(fin, "pages.recompense-finale.xp", 0, 0, 1_000_000),
                finalItems, loot, c.integer(a, "apparition.portee-particules", 96, 8, 512));
    }

    /** Table de butin du chapitre (celle du chapitre le plus proche en dessous), ou null. */
    public LootTable lootFor(int chapter) {
        Map.Entry<Integer, LootTable> e = loot.floorEntry(chapter);
        if (e == null) {
            e = loot.firstEntry();
        }
        return e == null ? null : e.getValue();
    }

    /** Chapitre minimal de chaque page, pour {@link PageRules}. */
    public int[] pageMinChapters() {
        int[] out = new int[pages.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = pages.get(i).chapterMin();
        }
        return out;
    }

    public double spawnChance() {
        return spawnChance;
    }

    public Set<String> causes() {
        return causes;
    }

    public double lueurChance() {
        return lueurChance;
    }

    public int lueurAmount() {
        return lueurAmount;
    }

    public double pageChance() {
        return pageChance;
    }

    public int pity() {
        return pity;
    }

    public List<PageDef> pages() {
        return pages;
    }

    public PageDef page(int number) {
        return number >= 1 && number <= pages.size() ? pages.get(number - 1) : null;
    }

    public int finalLueurs() {
        return finalLueurs;
    }

    public int finalXp() {
        return finalXp;
    }

    public List<ItemDef> finalItems() {
        return finalItems;
    }

    public Map<Integer, LootTable> loot() {
        return loot;
    }

    public int particleRange() {
        return particleRange;
    }
}
