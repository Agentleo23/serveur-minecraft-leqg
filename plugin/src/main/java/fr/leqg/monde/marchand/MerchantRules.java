package fr.leqg.monde.marchand;

import fr.leqg.monde.util.Weighted;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Règles des visites d'Orvin et du choix de ses marchandises (logique pure, testée). */
public final class MerchantRules {

    private MerchantRules() {
    }

    /**
     * Orvin vient-il ce matin ?
     *
     * @param chapter           chapitre courant
     * @param minChapter        chapitre à partir duquel il passe
     * @param firstVisitDue     première visite promise (juste après l'ouverture du chapitre 2)
     * @param daysSinceLast     jours écoulés depuis sa dernière visite (très grand si jamais venu)
     * @param guaranteeAfter    au-delà de ce nombre de jours sans visite, il vient forcément (≤ 0 = jamais)
     * @param probability       probabilité normale (0–1)
     * @param roll              tirage uniforme dans [0, 1)
     */
    public static boolean shouldVisit(int chapter, int minChapter, boolean firstVisitDue, long daysSinceLast,
                                      int guaranteeAfter, double probability, double roll) {
        if (chapter < minChapter) {
            return false;
        }
        if (firstVisitDue) {
            return true;
        }
        if (guaranteeAfter > 0 && daysSinceLast >= guaranteeAfter) {
            return true;
        }
        return roll < probability;
    }

    /**
     * Poids effectif d'une offre : ×{@code missingFactor} si aucun de ses biomes d'origine n'est dans la zone
     * libérée, ×{@code presentFactor} si l'un d'eux y est déjà (inutile de vendre du sable au désert).
     */
    public static double effectiveWeight(OfferDef offer, Set<String> presentBiomes, double missingFactor,
                                         double presentFactor) {
        if (offer.sourceBiomes().isEmpty()) {
            return offer.weight();
        }
        for (String b : offer.sourceBiomes()) {
            if (presentBiomes.contains(normalizeBiome(b))) {
                return offer.weight() * presentFactor;
            }
        }
        return offer.weight() * missingFactor;
    }

    /**
     * Choisit les marchandises d'une visite : toutes les offres « toujours » du chapitre, puis un tirage
     * pondéré sans remise jusqu'à {@code count} offres au total.
     */
    public static List<OfferDef> drawOffers(List<OfferDef> pool, int chapter, int count, Set<String> presentBiomes,
                                            double missingFactor, double presentFactor, RandomGenerator rnd) {
        List<OfferDef> out = new ArrayList<>();
        List<OfferDef> candidates = new ArrayList<>();
        for (OfferDef o : pool) {
            if (!o.availableAt(chapter)) {
                continue;
            }
            if (o.always()) {
                out.add(o);
            } else {
                candidates.add(o);
            }
        }
        int remaining = Math.max(0, count - out.size());
        out.addAll(Weighted.pickDistinct(candidates,
                o -> effectiveWeight(o, presentBiomes, missingFactor, presentFactor), remaining, rnd));
        return out;
    }

    /** « minecraft:jungle » / « JUNGLE » → « jungle ». */
    public static String normalizeBiome(String key) {
        String k = key.trim().toLowerCase(java.util.Locale.ROOT);
        int colon = k.indexOf(':');
        return colon >= 0 ? k.substring(colon + 1) : k;
    }
}
