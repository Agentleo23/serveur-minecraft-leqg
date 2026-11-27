package fr.leqg.monde.marchand;

import fr.leqg.monde.util.ItemDef;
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
                    offers.add(parseOffer(id, Yaml.map(os.get(id))));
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
        return new MerchantConfig(Yaml.bool(v, "actif", true),
                Math.max(1, Yaml.integer(v, "chapitre-min", 2)), p,
                Yaml.integer(v, "garantie-apres-jours", 3),
                Yaml.bool(v, "premiere-visite-garantie", true),
                Math.max(1, Yaml.integer(v, "nombre-offres", 7)),
                Math.max(0, Yaml.dbl(v, "bonus-biome-manquant", 2.5)),
                Math.max(0, Yaml.dbl(v, "malus-biome-present", 0.35)),
                List.copyOf(offers));
    }

    static OfferDef parseOffer(String id, Map<String, Object> m) {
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
        int min = Math.max(1, Yaml.integer(m, "chapitre-min", 2));
        int max = Yaml.integer(m, "chapitre-max", 99);
        if (max < min) {
            throw new IllegalArgumentException("chapitre-max < chapitre-min");
        }
        return new OfferDef(id, min, max, Math.max(0, Yaml.dbl(m, "poids", 10)),
                Math.max(1, Yaml.integer(m, "stock", 4)), result, price, Yaml.strList(m, "biomes-origine"),
                Yaml.bool(m, "toujours", false));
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
