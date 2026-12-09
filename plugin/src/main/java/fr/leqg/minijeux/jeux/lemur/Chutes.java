package fr.leqg.minijeux.jeux.lemur;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Qui gagne une manche du Mur (logique pure, testée). On ne juge qu'une fois que le mur a fini de pousser (voir
 * {@code PartieLeMur.enSuspens}) : un joueur que le mur est en train de pousser dans le vide n'est jamais déclaré
 * gagnant.
 * <ul>
 *   <li>encore debout (dernier debout, ou toutes les vagues passées) : ceux-là gagnent ;</li>
 *   <li>plus personne debout : ceux qu'a poussés le même dernier mur gagnent ensemble (ils ont passé autant de murs) ;
 *   tombés sans mur (poussés par un joueur, ou partis tout seuls dans le vide), seulement ceux tombés au même tick.</li>
 * </ul>
 */
public final class Chutes {

    /**
     * Un joueur de la manche (les joueurs partis n'en font pas partie).
     *
     * @param id     le joueur
     * @param debout encore debout à la fin de la manche
     * @param tick   tick de sa chute (ignoré s'il est debout)
     * @param mur    le numéro du mur qui l'a poussé (0 : aucun)
     * @param vague  la vague de sa chute
     */
    public record Chute(UUID id, boolean debout, long tick, int mur, int vague) {
    }

    private Chutes() {
    }

    /** Les gagnants de la manche (vide : personne). */
    public static List<UUID> gagnants(List<Chute> chutes) {
        List<UUID> debout = chutes.stream().filter(Chute::debout).map(Chute::id).toList();
        if (!debout.isEmpty() || chutes.isEmpty()) {
            return debout;
        }
        Chute dernier = chutes.stream().max(Comparator.comparingLong(Chute::tick)).orElseThrow();
        if (dernier.mur() > 0) {
            return chutes.stream().filter(c -> c.mur() == dernier.mur()).map(Chute::id).toList();
        }
        return chutes.stream().filter(c -> c.tick() == dernier.tick()).map(Chute::id).toList();
    }

    /** Les joueurs tombés, du premier au dernier. */
    public static List<Chute> ordre(List<Chute> chutes) {
        List<Chute> out = new ArrayList<>(chutes.stream().filter(c -> !c.debout()).toList());
        out.sort(Comparator.comparingLong(Chute::tick));
        return out;
    }
}
