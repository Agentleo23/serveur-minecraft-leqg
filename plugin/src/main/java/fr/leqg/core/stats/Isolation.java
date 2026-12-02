package fr.leqg.core.stats;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.TreeMap;

/**
 * Séparer les stats de SURVIE de celles faites aux mini-jeux (docs/dev/DISCORD.md § 5.1) — logique pure, testée.
 *
 * <p>Les statistiques de Minecraft sont par joueur, pas par monde : une mort, un saut, un bloc cassé aux mini-jeux
 * comptent dans les mêmes nombres que la survie. On prend donc une <b>photo</b> des stats au départ vers les
 * mini-jeux, et on ajoute ce qui a changé depuis à {@code horsSurvie} au retour (ou à la déconnexion aux mini-jeux,
 * la photo étant alors refaite) :</p>
 * <ul>
 *   <li>stats de survie = vanilla − horsSurvie (pendant un séjour aux mini-jeux : photo − horsSurvie) ;</li>
 *   <li>stats des mini-jeux = horsSurvie (+ vanilla − photo pendant le séjour).</li>
 * </ul>
 * <p>Une différence négative (après un plantage, Minecraft relit des stats plus anciennes que la photo) compte pour
 * 0 : on perd au pire quelques minutes de mini-jeux, jamais de la survie. Les stats qui ne s'additionnent pas
 * ({@link StatsVanilla#NON_CUMULEES}) restent celles de Minecraft et ne vont pas aux mini-jeux.</p>
 *
 * @param depart     photo des stats prise au départ vers les mini-jeux (null : le joueur est en survie)
 * @param horsSurvie tout ce qui a été fait hors de la survie (mini-jeux), depuis la 2.5.1
 */
public record Isolation(@Nullable Map<String, Long> depart, Map<String, Long> horsSurvie) {

    public Isolation {
        depart = depart == null ? null : Map.copyOf(depart);
        horsSurvie = Map.copyOf(horsSurvie);
    }

    public static Isolation vide() {
        return new Isolation(null, Map.of());
    }

    /** Le joueur part aux mini-jeux : photo (une photo restée d'avant est d'abord close). */
    public Isolation partir(Map<String, Long> photo) {
        Isolation base = depart == null ? this : revenir(photo);
        return new Isolation(StatsVanilla.cumulees(photo), base.horsSurvie);
    }

    /** Le joueur revient en survie : ce qui a changé depuis la photo va aux mini-jeux, la photo est oubliée. */
    public Isolation revenir(Map<String, Long> maintenant) {
        if (depart == null) {
            return this;
        }
        return new Isolation(null, StatsVanilla.plus(horsSurvie, StatsVanilla.moins(StatsVanilla.cumulees(maintenant), depart)));
    }

    /**
     * Le joueur se déconnecte aux mini-jeux : la différence est close maintenant et la photo refaite (un joueur qui ne
     * revient pas de la semaine ne fausse pas le bilan ; au retour, seul ce qui suit est compté).
     */
    public Isolation cloturer(Map<String, Long> maintenant) {
        if (depart == null) {
            return this;
        }
        return revenir(maintenant).partir(maintenant);
    }

    /** Stats de survie, d'après les stats de Minecraft du moment. */
    public Map<String, Long> survie(Map<String, Long> vanilla) {
        Map<String, Long> out = StatsVanilla.moins(depart != null ? depart : StatsVanilla.cumulees(vanilla), horsSurvie);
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
        if (depart == null) {
            return new TreeMap<>(horsSurvie);
        }
        return StatsVanilla.plus(horsSurvie, StatsVanilla.moins(StatsVanilla.cumulees(vanilla), depart));
    }
}
