package fr.leqg.core.espace;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le contrat « Espaces » pour tous les modules : dans quel espace est un monde, un joueur, et un joueur est-il en plein
 * passage d'un espace à l'autre. Les modules utilisent ceci, jamais des noms de mondes.
 *
 * <p>Règle : un monde dont la clé est dans l'espace de noms {@value #NAMESPACE} (réservé aux mini-jeux :
 * {@code leqg:minijeux}, {@code leqg:partie_…}) est aux mini-jeux ; tout autre monde est de la survie (un monde
 * inconnu compte comme la survie, pour que ses règles ne soient jamais affaiblies).</p>
 */
public final class Espaces {

    /** Espace de noms des clés des mondes des mini-jeux. */
    public static final String NAMESPACE = "leqg";

    /** Joueurs en plein passage (départ ou retour) : lus par les gardes et les autres modules. */
    private static final Set<UUID> EN_TRANSFERT = ConcurrentHashMap.newKeySet();

    private Espaces() {
    }

    /** Espace d'une clé de monde (« minecraft:overworld », « leqg:minijeux ») : logique pure, testée. */
    public static Espace ofKey(@Nullable String key) {
        if (key == null) {
            return Espace.SURVIE;
        }
        int colon = key.indexOf(':');
        String ns = colon < 0 ? "minecraft" : key.substring(0, colon);
        return NAMESPACE.equals(ns) ? Espace.MINIJEUX : Espace.SURVIE;
    }

    /** Espace d'un monde (null : la survie). Ne lève jamais d'exception. */
    public static Espace of(@Nullable World world) {
        if (world == null) {
            return Espace.SURVIE;
        }
        try {
            return NAMESPACE.equals(world.getKey().getNamespace()) ? Espace.MINIJEUX : Espace.SURVIE;
        } catch (RuntimeException e) {
            return Espace.SURVIE;
        }
    }

    public static Espace of(@Nullable Location location) {
        return of(location == null ? null : location.getWorld());
    }

    /** Espace d'une entité (d'un joueur), d'après le monde où elle se trouve. */
    public static Espace of(@Nullable Entity entity) {
        return entity == null ? Espace.SURVIE : of(entity.getWorld());
    }

    public static boolean isMiniJeux(@Nullable World world) {
        return of(world) == Espace.MINIJEUX;
    }

    public static boolean isMiniJeux(@Nullable Entity entity) {
        return of(entity) == Espace.MINIJEUX;
    }

    /** true pendant le départ ou le retour du joueur (quelques ticks) : rien ne doit le toucher. */
    public static boolean isInTransfer(UUID id) {
        return EN_TRANSFERT.contains(id);
    }

    static void marquerTransfert(UUID id) {
        EN_TRANSFERT.add(id);
    }

    static void finTransfert(UUID id) {
        EN_TRANSFERT.remove(id);
    }

    static Set<UUID> enTransfert() {
        return Set.copyOf(EN_TRANSFERT);
    }

    static void oublierTout() {
        EN_TRANSFERT.clear();
    }
}
