package fr.leqg.monde.marchand;

import fr.leqg.monde.util.ItemDef;
import fr.leqg.monde.util.Checked;
import fr.leqg.monde.util.Yaml;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Contenu de marchand.yml : règles des visites d'Orvin et ses marchandises. */
public final class MerchantConfig {

    private final boolean enabled;
    private final int minChapter;
    private final double probability;
    private final int guaranteeAfterDays;
    private final boolean firstVisitGuaranteed;
    private final int offerCount;
    private final double missingBiomeFactor;
    private final double presentBiomeFactor;
    private final List<OfferDef> offers;

    private MerchantConfig(boolean enabled, int minChapter, double probability, int guaranteeAfterDays,
                           boolean firstVisitGuaranteed, int offerCount, double missingBiomeFactor,
                           double presentBiomeFactor, List<OfferDef> offers) {
        this.enabled = enabled;
        this.minChapter = minChapter;
        this.probability = probability;
        this.guaranteeAfterDays = guaranteeAfterDays;
        this.firstVisitGuaranteed = firstVisitGuaranteed;
        this.offerCount = offerCount;
        this.missingBiomeFactor = missingBiomeFactor;
        this.presentBiomeFactor = presentBiomeFactor;
        this.offers = offers;
    }

    public static MerchantConfig parse(ConfigurationSection root, Consumer<String> warn) {
        Map<String, Object> v = Yaml.map(root.getConfigurationSection("visites"));
        List<OfferDef> offers = new ArrayList<>();
        ConfigurationSection os = root.getConfigurationSection("offres");
        if (os == null) {
            warn.accept("marchand.yml : section « offres » absente : Orvin n'aura rien à vendre");
        } else {
            for (String id : os.getKeys(false)) {
                try {
                    offers.add(parseOffer(id, Yaml.map(os.get(id)), new Checked("marchand.yml", warn)));
                } catch (IllegalArgumentException e) {
                    warn.accept("marchand.yml, offre « " + id + " » ignorée : " + e.getMessage());
                }
            }
        }
        double p = Yaml.dbl(v, "probabilite", 0.5);
        if (p < 0 || p > 1) {
            warn.accept("marchand.yml : probabilite doit être entre 0 et 1 (" + p + ") — 0.5 utilisé");
            p = 0.5;
        }
        Checked c = new Checked("marchand.yml", warn);
        return new MerchantConfig(c.bool(v, "visites.actif", true),
                c.integer(v, "visites.chapitre-min", 2, 1, 99), p,
                c.integer(v, "visites.garantie-apres-jours", 3, 0, 10_000),
                c.bool(v, "visites.premiere-visite-garantie", true),
                c.integer(v, "visites.nombre-offres", 7, 1, 1000),
                c.number(v, "visites.bonus-biome-manquant", 2.5, 0, 1000),
                c.number(v, "visites.malus-biome-present", 0.35, 0, 1000),
                List.copyOf(offers));
    }

    static OfferDef parseOffer(String id, Map<String, Object> m) {
        return parseOffer(id, m, new Checked("marchand.yml", w -> { }));
    }

    static OfferDef parseOffer(String id, Map<String, Object> m, Checked c) {
        if (m.isEmpty()) {
            throw new IllegalArgumentException("définition vide");
        }
        Object give = m.get("donne");
        if (give == null) {
            throw new IllegalArgumentException("« donne » manquant");
        }
        ItemDef result = ItemDef.parse(give);
        List<String> problems = new ArrayList<>();
        List<ItemDef> price = ItemDef.parseList(Yaml.list(m, "prix"), problems::add, "prix");
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ; ", problems));
        }
        if (price.isEmpty() || price.size() > 2) {
            throw new IllegalArgumentException("« prix » doit contenir 1 ou 2 lots");
        }
        for (ItemDef d : price) {
            if (!d.enchants().isEmpty() || d.potion() != null) {
                throw new IllegalArgumentException("un prix ne peut pas être enchanté ni une potion");
            }
            if (d.amount() > 64) {
                throw new IllegalArgumentException("un lot du prix dépasse 64 objets");
            }
        }
        String o = "offres." + id + ".";
        int min = c.integer(m, o + "chapitre-min", 2, 1, 99);
        int max = c.integer(m, o + "chapitre-max", 99, Integer.MIN_VALUE, Integer.MAX_VALUE);
        if (max < min) {
            throw new IllegalArgumentException("chapitre-max < chapitre-min");
        }
        return new OfferDef(id, min, max, c.number(m, o + "poids", 10, 0, 1_000_000),
                c.integer(m, o + "stock", 4, 1, 10_000), result, price, Yaml.strList(m, "biomes-origine"),
                c.bool(m, o + "toujours", false));
    }

    public boolean enabled() {
        return enabled;
    }

    public int minChapter() {
        return minChapter;
    }

    public double probability() {
        return probability;
    }

    public int guaranteeAfterDays() {
        return guaranteeAfterDays;
    }

    public boolean firstVisitGuaranteed() {
        return firstVisitGuaranteed;
    }

    public int offerCount() {
        return offerCount;
    }

    public double missingBiomeFactor() {
        return missingBiomeFactor;
    }

    public double presentBiomeFactor() {
        return presentBiomeFactor;
    }

    public List<OfferDef> offers() {
        return offers;
    }

    public OfferDef offer(String id) {
        for (OfferDef o : offers) {
            if (o.id().equals(id)) {
                return o;
            }
        }
        return null;
    }
}
