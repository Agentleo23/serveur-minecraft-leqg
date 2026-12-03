package fr.leqg.minijeux.jeux.tntrun;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Le sol qui s'effondre du TNT Run (logique pure, testée avec une horloge factice) : chaque bloc sur lequel un joueur
 * pose le pied tombe {@code delaiMs} plus tard, une seule fois. Rester immobile ne sauve pas : le bloc sous les pieds
 * tombe quand même (c'est ce qui empêche de camper). En l'air, au milieu d'un saut, rien n'est sous les pieds ; on
 * retombe forcément sur un autre bloc, qui tombera à son tour.
 */
final class Effondrement {

    /** Un bloc du sol (le dessus d'un étage). */
    record Bloc(int x, int y, int z) {
    }

    /** Demi-largeur de la boîte d'un joueur (0,3), un peu moins pour ne pas compter un bloc qu'il touche à peine. */
    static final double DEMI = 0.299;

    private final long delaiMs;
    /** Les blocs qui vont tomber, dans l'ordre où ils tomberont (même délai pour tous). */
    private final Map<Bloc, Long> prevus = new LinkedHashMap<>();
    /** Les blocs déjà tombés pendant cette manche. */
    private final Set<Bloc> tombes = new HashSet<>();

    Effondrement(long delaiMs) {
        this.delaiMs = Math.max(0, delaiMs);
    }

    /**
     * Les blocs qui portent un joueur dont les pieds sont en (x, y, z) : la couche juste sous ses pieds, sous toute la
     * largeur de sa boîte (un à quatre blocs : au bord d'un bloc, il est porté par ses voisins aussi). En l'air, ces
     * blocs ne sont pas le dessus d'un étage : l'appelant les ignore.
     */
    static List<Bloc> sousLesPieds(double x, double y, double z) {
        int by = (int) Math.floor(y - 0.05);
        int x0 = (int) Math.floor(x - DEMI);
        int x1 = (int) Math.floor(x + DEMI);
        int z0 = (int) Math.floor(z - DEMI);
        int z1 = (int) Math.floor(z + DEMI);
        List<Bloc> out = new ArrayList<>(4);
        for (int bx = x0; bx <= x1; bx++) {
            for (int bz = z0; bz <= z1; bz++) {
                out.add(new Bloc(bx, by, bz));
            }
        }
        return out;
    }

    /** Un joueur pose le pied sur ce bloc : il tombera dans {@code delaiMs} ; true si c'est la première fois. */
    boolean marcher(long now, Bloc b) {
        if (tombes.contains(b)) {
            return false;
        }
        return prevus.putIfAbsent(b, now + delaiMs) == null;
    }

    /** Les blocs dont le moment est venu (ils ne tombent qu'une fois). */
    List<Bloc> tomber(long now) {
        List<Bloc> out = new ArrayList<>();
        Iterator<Map.Entry<Bloc, Long>> it = prevus.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Bloc, Long> e = it.next();
            if (e.getValue() > now) {
                break; // dans l'ordre : les suivants tomberont plus tard
            }
            out.add(e.getKey());
            tombes.add(e.getKey());
            it.remove();
        }
        return out;
    }

    /** Nouvelle manche (ou fin) : plus rien ne tombe, tout est remis. */
    void vider() {
        prevus.clear();
        tombes.clear();
    }

    int enAttente() {
        return prevus.size();
    }

    int tombes() {
        return tombes.size();
    }

    boolean prevu(Bloc b) {
        return prevus.containsKey(b);
    }

    boolean tombe(Bloc b) {
        return tombes.contains(b);
    }
}
