package fr.leqg.core.stats;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.TreeMap;

/**
 * Séparer les stats de SURVIE de celles faites aux mini-jeux (docs/dev/DISCORD.md § 5.1 et § 14.9) — logique pure,
 * testée.
 *
 * <p>Les statistiques de Minecraft sont par joueur, pas par monde. Deux sortes, traitées différemment :</p>
 * <ul>
 *   <li><b>Sans sous-type</b> ({@code custom/…} : morts, sauts, distances, temps de jeu…) : le coffre de survie les
 *       photographie au départ et les <b>remet à leur valeur de départ</b> au retour (core.espace.Capture). Après un
 *       retour, elles ne contiennent donc que la survie : on ne les corrige jamais ; pendant un séjour aux mini-jeux,
 *       la survie est la photo du départ.</li>
 *   <li><b>À sous-type</b> (blocs cassés, objets utilisés, créatures tuées… : {@code mined/…}, {@code used/…}) : elles
 *       ne sont pas remises ; ce qui a été fait aux mini-jeux y reste, et on le retire : survie = Minecraft −
 *       {@code horsSurvie}.</li>
 * </ul>
 *
 * <p>Ce qui a été fait aux mini-jeux est relevé par tranches : de la photo du départ (ou du dernier relevé) jusqu'à
 * la déconnexion aux mini-jeux, ou jusqu'au retour (juste AVANT la remise de la survie). Une différence négative
 * (après un plantage, Minecraft relit des stats plus anciennes) compte pour 0 : on perd au pire quelques minutes de
 * mini-jeux, jamais de la survie. Les stats qui ne s'additionnent pas ({@link StatsVanilla#NON_CUMULEES}) restent
 * celles de Minecraft.</p>
 *
 * @param depart     photo des stats au départ vers les mini-jeux (null : le joueur est en survie)
 * @param releve     dernier relevé pendant le séjour (départ, puis déconnexion…) ; null hors séjour
 * @param horsSurvie tout ce qui a été fait aux mini-jeux (tranches closes), depuis la 2.5.1
 */
public record Isolation(@Nullable Map<String, Long> depart, @Nullable Map<String, Long> releve,
                        Map<String, Long> horsSurvie) {

    public Isolation {
        depart = depart == null ? null : Map.copyOf(depart);
        releve = releve == null ? null : Map.copyOf(releve);
        horsSurvie = Map.copyOf(horsSurvie);
    }

    public static Isolation vide() {
        return new Isolation(null, null, Map.of());
    }

    /** Une stat à sous-type (blocs, objets, créatures) : jamais remise par le coffre de survie. */
    static boolean aSousType(String cle) {
        return !cle.startsWith("custom/");
    }

    public boolean enSejour() {
        return depart != null;
    }

    /** Le joueur part aux mini-jeux : photo (un séjour resté ouvert est d'abord fermé). */
    public Isolation partir(Map<String, Long> photo) {
        Isolation base = enSejour() ? relever(photo).revenir(photo) : this; // (cas anormal : séjour resté ouvert)
        Map<String, Long> p = StatsVanilla.cumulees(photo);
        return new Isolation(p, p, base.horsSurvie);
    }

    /**
     * Relevé pendant le séjour (déconnexion aux mini-jeux, ou juste avant la remise de la survie au retour) : ce qui
     * a changé depuis le relevé précédent va aux mini-jeux.
     */
    public Isolation relever(Map<String, Long> maintenant) {
        if (!enSejour()) {
            return this;
        }
        Map<String, Long> m = StatsVanilla.cumulees(maintenant);
        Map<String, Long> base = releve != null ? releve : depart;
        return new Isolation(depart, m, StatsVanilla.plus(horsSurvie, StatsVanilla.moins(m, base)));
    }

    /**
     * Le joueur est revenu en survie (après la remise du coffre) : dernière tranche, puis fin du séjour. Les stats
     * sans sous-type viennent d'être remises à leur valeur de départ : leur différence est nulle.
     */
    public Isolation revenir(Map<String, Long> maintenant) {
        if (!enSejour()) {
            return this;
        }
        // seulement les stats à sous-type : les autres viennent d'être remises (leur « différence » n'en est pas une)
        Map<String, Long> m = new TreeMap<>();
        StatsVanilla.cumulees(maintenant).forEach((k, v) -> {
            if (aSousType(k)) {
                m.put(k, v);
            }
        });
        Map<String, Long> base = releve != null ? releve : depart;
        return new Isolation(null, null, StatsVanilla.plus(horsSurvie, StatsVanilla.moins(m, base)));
    }

    /** La tranche en cours (pendant un séjour) : ce qui a changé depuis le dernier relevé. */
    private Map<String, Long> tranche(Map<String, Long> vanilla) {
        if (!enSejour()) {
            return Map.of();
        }
        return StatsVanilla.moins(StatsVanilla.cumulees(vanilla), releve != null ? releve : depart);
    }

    /** Stats de survie, d'après les stats de Minecraft du moment. */
    public Map<String, Long> survie(Map<String, Long> vanilla) {
        Map<String, Long> out = new TreeMap<>();
        Map<String, Long> cumul = StatsVanilla.cumulees(vanilla);
        Map<String, Long> enCours = tranche(vanilla);
        for (Map.Entry<String, Long> e : cumul.entrySet()) {
            String k = e.getKey();
            if (aSousType(k)) {
                long v = e.getValue() - horsSurvie.getOrDefault(k, 0L) - enCours.getOrDefault(k, 0L);
                if (v > 0) {
                    out.put(k, v);
                }
            } else if (!enSejour()) {
                out.put(k, e.getValue()); // remise par le coffre au retour : que de la survie
            }
        }
        if (enSejour()) {
            depart.forEach((k, v) -> {
                if (!aSousType(k) && v > 0) {
                    out.put(k, v); // pendant le séjour : la survie est la photo du départ
                }
            });
        }
        for (String k : StatsVanilla.NON_CUMULEES) {
            Long v = vanilla.get(k);
            if (v != null && v > 0) {
                out.put(k, v);
            }
        }
        return out;
    }

    /** Stats faites aux mini-jeux, d'après les stats de Minecraft du moment. */
    public Map<String, Long> miniJeux(Map<String, Long> vanilla) {
        return enSejour() ? StatsVanilla.plus(horsSurvie, tranche(vanilla)) : new TreeMap<>(horsSurvie);
    }
}
