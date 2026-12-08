package fr.leqg.minijeux.jeux.deathrun;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Le choix du piégeur (logique pure, testée) : au hasard, mais en évitant d'abord ceux qui l'ont déjà été dans cette
 * partie (chacun son tour), puis ceux qui l'étaient à la partie d'avant. Il reste toujours au moins un coureur.
 */
public final class Roles {

    private Roles() {
    }

    /**
     * Les piégeurs de la manche.
     *
     * @param candidats   les joueurs encore là, dans l'ordre d'arrivée
     * @param dejaPieges  ceux qui ont déjà été piégeurs dans cette partie
     * @param avant       les piégeurs de la partie d'avant (à éviter si possible)
     * @param combien     piégeurs voulus (1 ou 2)
     * @param graine      tirage (même graine, même choix)
     */
    public static List<UUID> choisir(List<UUID> candidats, Collection<UUID> dejaPieges, Collection<UUID> avant,
                                     int combien, long graine) {
        int n = Math.min(combien, candidats.size() - 1);
        if (n <= 0) {
            return List.of();
        }
        SplittableRandom r = new SplittableRandom(graine ^ 0x9E3779B97F4A7C15L);
        List<UUID> pool = new ArrayList<>(candidats);
        List<UUID> out = new ArrayList<>();
        while (out.size() < n && !pool.isEmpty()) {
            List<UUID> meilleurs = meilleurs(pool, Set.copyOf(dejaPieges), Set.copyOf(avant));
            UUID u = meilleurs.get(r.nextInt(meilleurs.size()));
            out.add(u);
            pool.remove(u);
        }
        return out;
    }

    /** Ceux qui ne l'ont pas encore été, sinon ceux qui ne l'étaient pas avant, sinon tout le monde. */
    private static List<UUID> meilleurs(List<UUID> pool, Set<UUID> deja, Set<UUID> avant) {
        List<UUID> a = pool.stream().filter(u -> !deja.contains(u) && !avant.contains(u)).toList();
        if (!a.isEmpty()) {
            return a;
        }
        List<UUID> b = pool.stream().filter(u -> !deja.contains(u)).toList();
        if (!b.isEmpty()) {
            return b;
        }
        return pool;
    }
}
