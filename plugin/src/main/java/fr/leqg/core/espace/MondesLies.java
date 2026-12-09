package fr.leqg.core.espace;

import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les mondes liés des mini-jeux : un trio « monde normal + Nether + End » jetable, propre à une partie (le Manhunt),
 * où les portails marchent comme en survie, mais toujours d'un monde du trio à un autre du même trio. Partout
 * ailleurs aux mini-jeux, les portails restent coupés ({@link GardeEspaces}). Un trio n'est fait que de mondes des
 * mini-jeux : jamais un monde de la survie.
 *
 * <p>Le module des mini-jeux lie le trio à sa création et le délie avant de le supprimer ; le noyau (les gardes) s'en
 * sert pour rediriger chaque portail : c'est le noyau, et lui seul, qui choisit la destination, et il refuse tout ce
 * qui sortirait du trio.</p>
 */
public final class MondesLies {

    /** Le rôle d'un monde dans son trio. */
    public enum Role { SURFACE, NETHER, END }

    /** Le genre de portail. */
    public enum Portail { NETHER, END }

    /** Un trio de mondes (par leur UUID). */
    public record Trio(UUID surface, UUID nether, UUID end) {

        public @Nullable Role role(UUID monde) {
            if (surface.equals(monde)) {
                return Role.SURFACE;
            }
            if (nether.equals(monde)) {
                return Role.NETHER;
            }
            if (end.equals(monde)) {
                return Role.END;
            }
            return null;
        }

        public UUID monde(Role r) {
            return switch (r) {
                case SURFACE -> surface;
                case NETHER -> nether;
                case END -> end;
            };
        }
    }

    /** Le point d'arrivée dans l'End, comme en survie (la plateforme d'obsidienne). */
    public static final int END_X = 100;
    public static final int END_Y = 49;
    public static final int END_Z = 0;

    private static final Map<UUID, Trio> PAR_MONDE = new ConcurrentHashMap<>();

    private MondesLies() {
    }

    /**
     * Où mène un portail pris depuis un monde du trio (logique pure, testée) : le portail du Nether va du monde normal
     * au Nether et retour ; celui de l'End, du monde normal à l'End et (la sortie, après le dragon) de l'End au monde
     * normal. Rien d'autre : null (le portail ne mène nulle part).
     */
    public static @Nullable Role destination(Role depuis, Portail portail) {
        return switch (portail) {
            case NETHER -> switch (depuis) {
                case SURFACE -> Role.NETHER;
                case NETHER -> Role.SURFACE;
                case END -> null;
            };
            case END -> switch (depuis) {
                case SURFACE -> Role.END;
                case END -> Role.SURFACE;
                case NETHER -> null;
            };
        };
    }

    /**
     * Lie trois mondes des mini-jeux (jamais un monde de la survie).
     *
     * @throws IllegalStateException si l'un d'eux n'est pas aux mini-jeux, ou est déjà lié
     */
    public static Trio lier(World surface, World nether, World end) {
        for (World w : new World[]{surface, nether, end}) {
            if (!Espaces.isMiniJeux(w)) {
                throw new IllegalStateException("refus de lier le monde " + w.getName() + " (pas aux mini-jeux)");
            }
            if (PAR_MONDE.containsKey(w.getUID())) {
                throw new IllegalStateException("monde " + w.getName() + " déjà lié");
            }
        }
        Trio t = new Trio(surface.getUID(), nether.getUID(), end.getUID());
        PAR_MONDE.put(t.surface(), t);
        PAR_MONDE.put(t.nether(), t);
        PAR_MONDE.put(t.end(), t);
        return t;
    }

    /** Délie le trio de ce monde (avant sa suppression). */
    public static void delier(@Nullable World w) {
        if (w == null) {
            return;
        }
        Trio t = PAR_MONDE.get(w.getUID());
        if (t != null) {
            PAR_MONDE.remove(t.surface());
            PAR_MONDE.remove(t.nether());
            PAR_MONDE.remove(t.end());
        }
    }

    /** Le trio de ce monde, ou null (un monde de la survie ou une arène ordinaire n'en a jamais). */
    public static @Nullable Trio de(@Nullable World w) {
        if (w == null || !Espaces.isMiniJeux(w)) {
            return null;
        }
        return PAR_MONDE.get(w.getUID());
    }

    /** Les deux mondes sont-ils du même trio ? */
    public static boolean memeTrio(@Nullable World a, @Nullable World b) {
        Trio ta = de(a);
        return ta != null && b != null && ta.role(b.getUID()) != null;
    }

    /** Pour le diagnostic : combien de mondes sont liés. */
    public static int mondesLies() {
        return PAR_MONDE.size();
    }

    /** Arrêt du noyau : plus rien n'est lié. */
    static void oublierTout() {
        PAR_MONDE.clear();
    }

    /**
     * Une coordonnée (x ou z) ramenée à l'intérieur d'une bordure de monde (centre, taille = côté), à {@code marge}
     * blocs du bord au moins : l'arrivée d'un portail ne tombe jamais dehors (sceptique 2.18.0 : la bordure du
     * Nether × 8 dépasse celle de la surface, et la bordure élimine).
     */
    public static double dansLaBordure(double v, double centre, double taille, double marge) {
        double demi = Math.max(0, taille / 2 - marge);
        return Math.max(centre - demi, Math.min(centre + demi, v));
    }

    /** Le point d'arrivée dans l'End d'un trio (centre du bloc). */
    static Location arriveeEnd(World end) {
        return new Location(end, END_X + 0.5, END_Y, END_Z + 0.5, 90f, 0f);
    }
}
