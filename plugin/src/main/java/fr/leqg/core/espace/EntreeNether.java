package fr.leqg.core.espace;

import fr.leqg.core.Keys;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Le point où le joueur est entré dans le Nether (Minecraft s'en sert pour le progrès « Bulle subspatiale » : 7 km
 * parcourus dans la surface grâce au Nether). Paper n'a pas d'API pour lui : Minecraft le remplace par la position de
 * départ dès qu'on entre dans le Nether depuis un monde de type surface (l'arène, le salon) et l'efface dès qu'on le
 * quitte pour autre chose que la surface. Un joueur parti du Nether revenait donc avec des coordonnées de l'arène.
 * <p>
 * Au départ, la valeur est notée dans les données du joueur ({@code leqg:minijeux_entree_nether}, enregistrée avec son
 * marqueur) ; à la remise, elle est reposée s'il est au Nether, et la note retirée. Le champ de Minecraft est lu par
 * réflexion (noms de Mojang, ceux de Paper 26.3) ; si un jour il change de nom, rien ne casse : on le note une fois
 * dans le journal et le reste du passage continue.
 */
final class EntreeNether {

    private static final String CHAMP = "enteredNetherPosition";
    private static @Nullable NamespacedKey cle;
    private static volatile boolean signale;

    private EntreeNether() {
    }

    private static NamespacedKey cle() {
        if (cle == null) {
            cle = Keys.of("minijeux_entree_nether");
        }
        return cle;
    }

    /** « x;y;z » (logique pure, testée). */
    static String ecrire(double[] v) {
        return String.format(Locale.ROOT, "%s;%s;%s", v[0], v[1], v[2]);
    }

    /** L'inverse de {@link #ecrire}, null si le texte est abîmé (logique pure, testée). */
    static double @Nullable [] lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String[] parts = s.split(";", -1);
        if (parts.length != 3) {
            return null;
        }
        double[] v = new double[3];
        try {
            for (int i = 0; i < 3; i++) {
                v[i] = Double.parseDouble(parts[i]);
                if (!Double.isFinite(v[i])) {
                    return null;
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return v;
    }

    /** Au départ (avant la téléportation) : note le point d'entrée au Nether du joueur, s'il en a un. */
    static void garder(Player p, Logger log) {
        p.getPersistentDataContainer().remove(cle());
        try {
            double[] v = valeur(p);
            if (v != null) {
                p.getPersistentDataContainer().set(cle(), PersistentDataType.STRING, ecrire(v));
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            signaler(log, e);
        }
    }

    /**
     * À la remise (le joueur est déjà dans son monde de survie) : au Nether, le point noté au départ (ou aucun) ; la
     * note est retirée. Ailleurs, aucun point (comme Minecraft hors du Nether) : d'habitude il l'a déjà effacé en
     * quittant l'arène, mais pas toujours (joueur revenu après un plantage alors qu'il était dans le Nether d'une
     * partie de Manhunt : son monde n'existe plus, il réapparaît à la surface sans changer de dimension).
     */
    static void rendre(Player p, Logger log) {
        String note = p.getPersistentDataContainer().get(cle(), PersistentDataType.STRING);
        p.getPersistentDataContainer().remove(cle());
        boolean nether = p.getWorld().getEnvironment() == World.Environment.NETHER;
        try {
            if (!nether) {
                if (valeur(p) != null) {
                    poser(p, null);
                }
                return;
            }
            poser(p, lire(note));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            signaler(log, e);
        }
    }

    private static void signaler(Logger log, Throwable e) {
        if (!signale) {
            signale = true;
            log.log(Level.WARNING, "Point d'entrée au Nether des joueurs non géré par cette version de Paper (" + e
                    + ") : sans conséquence, sauf pour le progrès « Bulle subspatiale » d'un joueur parti du Nether.");
        }
    }

    private static Object handle(Player p) throws ReflectiveOperationException {
        return p.getClass().getMethod("getHandle").invoke(p);
    }

    private static Field champ(Object handle) throws NoSuchFieldException {
        for (Class<?> c = handle.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(CHAMP);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // la classe mère
            }
        }
        throw new NoSuchFieldException(CHAMP);
    }

    private static double @Nullable [] valeur(Player p) throws ReflectiveOperationException {
        Object h = handle(p);
        Object vec = champ(h).get(h);
        if (vec == null) {
            return null;
        }
        Class<?> t = vec.getClass();
        return new double[]{t.getField("x").getDouble(vec), t.getField("y").getDouble(vec), t.getField("z").getDouble(vec)};
    }

    private static void poser(Player p, double @Nullable [] v) throws ReflectiveOperationException {
        Object h = handle(p);
        Field f = champ(h);
        if (v == null) {
            f.set(h, null);
            return;
        }
        Constructor<?> k = f.getType().getConstructor(double.class, double.class, double.class);
        f.set(h, k.newInstance(v[0], v[1], v[2]));
    }
}
