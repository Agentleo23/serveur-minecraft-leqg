package fr.leqg.progression;

/**
 * Une entrée de pool d'offrande (ou une ligne de rite), telle que lue dans chapitres.yml.
 *
 * <p>Logique pure (aucune dépendance au serveur) : la chaîne {@code spec} est un
 * {@link fr.leqg.core.ItemSpec} brut, interprété plus tard par le module.</p>
 *
 * @param spec      description d'objet (ex. "#logs|Bûches (toutes essences)")
 * @param base      quantité de base (pour ~5 joueurs actifs, multiplicateur 1.0)
 * @param weight    poids de tirage (0 = jamais tiré)
 * @param points    points de contribution par objet déposé
 * @param max       plafond de quantité propre à l'entrée (0 = plafond global)
 * @param group     groupe d'exclusion : deux entrées du même groupe ne sont jamais tirées ensemble (null = aucun)
 * @param fixed     quantité fixe, jamais multipliée (rites : briquet, obsidienne du portail...)
 * @param biomeDependent l'objet dépend d'un biome, d'une structure ou d'Orvin (« selon-biome: oui ») : jamais
 *                  demandé dans les premières offrandes du chapitre 1
 */
public record PoolEntry(String spec, int base, int weight, int points, int max, String group, boolean fixed,
                        boolean biomeDependent) {

    public PoolEntry {
        if (spec == null || spec.isBlank()) {
            throw new IllegalArgumentException("objet manquant");
        }
        base = Math.max(1, base);
        weight = Math.max(0, weight);
        points = Math.max(0, points);
        max = Math.max(0, max);
        group = group == null || group.isBlank() ? null : group.trim();
    }

    /** Entrée qui ne dépend d'aucun biome. */
    public PoolEntry(String spec, int base, int weight, int points, int max, String group, boolean fixed) {
        this(spec, base, weight, points, max, group, fixed, false);
    }

    /** Entrée simple (poids 1, 1 point, pas de plafond ni de groupe). */
    public static PoolEntry of(String spec, int base) {
        return new PoolEntry(spec, base, 1, 1, 0, null, false);
    }
}
