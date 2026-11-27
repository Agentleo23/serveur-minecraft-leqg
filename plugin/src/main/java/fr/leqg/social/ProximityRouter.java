package fr.leqg.social;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Qui reçoit un message du chat, et sous quelle forme (logique pure, thread-safe, sans Bukkit).
 *
 * <ul>
 *   <li>{@link Kind#SELF} : l'auteur lui-même ;</li>
 *   <li>{@link Kind#PROCHE} : même monde et à ≤ rayon blocs ;</li>
 *   <li>{@link Kind#GLOBAL} : message global, lu par tous ;</li>
 *   <li>{@link Kind#ECOUTE} : hors de portée, mais admin en mode écoute (copie préfixée « 👂 [Écoute] »).</li>
 * </ul>
 */
public final class ProximityRouter {

    public enum Kind { SELF, PROCHE, GLOBAL, ECOUTE }

    /**
     * @param distance distance en blocs à l'auteur, ou -1 s'il est dans un autre monde / inconnu
     * @param where    monde de l'auteur, en clair (pour l'écoute hors du monde)
     */
    public record Delivery(Kind kind, double distance, String where) {
    }

    /**
     * @param deliveries joueur → forme du message (absent = ne reçoit rien)
     * @param hearers    nombre de joueurs qui lisent normalement le message (hors auteur et hors écoute)
     * @param spies      nombre d'admins qui le lisent en écoute
     */
    public record Routing(Map<UUID, Delivery> deliveries, int hearers, int spies, boolean global) {

        public boolean receives(UUID id) {
            return deliveries.containsKey(id);
        }

        public Delivery get(UUID id) {
            return deliveries.get(id);
        }
    }

    private ProximityRouter() {
    }

    /**
     * @param spyHears (admin, auteur) → l'admin écoute-t-il cet auteur ? (ex. {@code SpyService::shouldHear})
     */
    public static Routing route(ChatSnapshot snapshot, UUID sender, double radius, boolean global,
                                BiPredicate<UUID, UUID> spyHears) {
        Map<UUID, Delivery> out = new HashMap<>();
        ChatSnapshot.PlayerSnap from = snapshot.get(sender);
        String where = from != null ? from.worldLabel() : "?";
        out.put(sender, new Delivery(global ? Kind.GLOBAL : Kind.SELF, 0, where));
        int hearers = 0;
        int spies = 0;
        double r2 = radius * radius;
        for (ChatSnapshot.PlayerSnap p : snapshot.players().values()) {
            if (p.id().equals(sender)) {
                continue;
            }
            if (global) {
                out.put(p.id(), new Delivery(Kind.GLOBAL, distance(from, p), where));
                hearers++;
                continue;
            }
            if (from != null && from.sameWorld(p) && from.distanceSquared(p) <= r2) {
                out.put(p.id(), new Delivery(Kind.PROCHE, Math.sqrt(from.distanceSquared(p)), where));
                hearers++;
            } else if (p.canSpy() && spyHears.test(p.id(), sender)) {
                out.put(p.id(), new Delivery(Kind.ECOUTE, distance(from, p), where));
                spies++;
            }
        }
        return new Routing(Collections.unmodifiableMap(out), hearers, spies, global);
    }

    private static double distance(ChatSnapshot.PlayerSnap from, ChatSnapshot.PlayerSnap to) {
        if (from == null || !from.sameWorld(to)) {
            return -1;
        }
        return Math.sqrt(from.distanceSquared(to));
    }

    /** « 123 m », « 1,2 km » ou le monde de l'auteur s'il est ailleurs. */
    public static String describeDistance(Delivery d) {
        if (d.distance() < 0) {
            return d.where();
        }
        long m = Math.round(d.distance());
        if (m < 1000) {
            return m + " m";
        }
        return String.format(java.util.Locale.FRANCE, "%.1f km", m / 1000.0);
    }
}
