package fr.leqg.minijeux.jeux.parkour;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

/**
 * Les records d'une carte (logique pure, testée) : le meilleur temps de chacun ({@code mj.parkour.meilleur-temps-<carte>}
 * dans ses compteurs) et le record du QG (le meilleur de tous).
 */
public final class Records {

    private Records() {
    }

    /** La clé du meilleur temps d'une carte dans les compteurs d'un joueur. */
    public static String cle(CarteParkour c) {
        return "mj." + Parkour.ID + ".meilleur-temps-" + c.id();
    }

    /**
     * Efface les records d'une carte (« toits », « tour »…) ou de toutes (« tout ») chez tous les joueurs.
     * @return le nombre de records effacés, ou -1 si la carte n'existe pas
     */
    public static int effacer(String carte) {
        if (carte.equalsIgnoreCase("tout") || carte.equalsIgnoreCase("toutes")) {
            int n = 0;
            for (CarteParkour c : CarteParkour.values()) {
                n += fr.leqg.core.stats.Compteurs.effacerPourTous(cle(c));
            }
            return n;
        }
        CarteParkour c = CarteParkour.lire(carte);
        return c == null ? -1 : fr.leqg.core.stats.Compteurs.effacerPourTous(cle(c));
    }

    /** Le record du QG : à qui il est, et son temps (ms). */
    public record Record(UUID qui, long temps) {
    }

    /** Le meilleur des temps (à égalité, le premier rencontré dans l'ordre des identifiants) ; null s'il n'y en a pas. */
    public static @Nullable Record meilleur(Map<UUID, Long> temps) {
        Record r = null;
        for (Map.Entry<UUID, Long> e : new java.util.TreeMap<>(temps).entrySet()) {
            Long t = e.getValue();
            if (t != null && t > 0 && (r == null || t < r.temps())) {
                r = new Record(e.getKey(), t);
            }
        }
        return r;
    }

    /** Ce temps bat-il ce record (aucun record : oui) ? */
    public static boolean bat(long temps, @Nullable Long record) {
        return temps > 0 && (record == null || record <= 0 || temps < record);
    }
}
