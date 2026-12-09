package fr.leqg.minijeux.jeux.manhunt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/** Qui court, qui chasse (logique pure, testée). */
public final class Roles {

    private Roles() {
    }

    /**
     * Les coureurs : d'abord des volontaires (tirés au sort entre eux s'ils sont trop nombreux), puis, s'il en manque,
     * des joueurs tirés au sort. Jamais deux fois le même, jamais plus que demandé.
     *
     * @param joueurs     les joueurs de la partie, dans l'ordre
     * @param volontaires ceux qui veulent courir (les autres noms sont ignorés)
     * @param nombre      combien de coureurs
     */
    public static Set<UUID> coureurs(List<UUID> joueurs, Collection<UUID> volontaires, int nombre, long graine) {
        SplittableRandom r = new SplittableRandom(graine ^ 0xC0FFEE1234L);
        int n = Math.max(0, Math.min(nombre, joueurs.size()));
        List<UUID> v = new ArrayList<>();
        for (UUID id : joueurs) {
            if (volontaires.contains(id)) {
                v.add(id);
            }
        }
        melanger(v, r);
        Set<UUID> out = new LinkedHashSet<>();
        for (UUID id : v) {
            if (out.size() >= n) {
                break;
            }
            out.add(id);
        }
        List<UUID> autres = new ArrayList<>();
        for (UUID id : joueurs) {
            if (!out.contains(id)) {
                autres.add(id);
            }
        }
        melanger(autres, r);
        for (UUID id : autres) {
            if (out.size() >= n) {
                break;
            }
            out.add(id);
        }
        return out;
    }

    private static <T> void melanger(List<T> l, SplittableRandom r) {
        for (int i = l.size() - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            T t = l.get(i);
            l.set(i, l.get(j));
            l.set(j, t);
        }
    }
}
