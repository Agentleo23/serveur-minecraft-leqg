package fr.leqg.core.espace;

import fr.leqg.core.Keys;
import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

/**
 * Les marqueurs gardés dans les données du joueur (son fichier .dat, écrit d'un seul coup avec son inventaire et
 * tout le reste) : ainsi l'état enregistré du joueur et son coffre ne peuvent jamais se contredire.
 * <ul>
 *   <li>{@code leqg:minijeux_session} : la session dont le coffre tient son état de survie (il est aux
 *       mini-jeux) ;</li>
 *   <li>{@code leqg:minijeux_rendu} : la dernière session rendue ;</li>
 *   <li>{@code leqg:minijeux_quarantaine} : son coffre est introuvable ou illisible, un admin doit trancher.</li>
 * </ul>
 */
final class Marqueurs {

    private static NamespacedKey session;
    private static NamespacedKey rendu;
    private static NamespacedKey quarantaine;

    private Marqueurs() {
    }

    private static void init() {
        if (session == null) {
            session = Keys.of("minijeux_session");
            rendu = Keys.of("minijeux_rendu");
            quarantaine = Keys.of("minijeux_quarantaine");
        }
    }

    static @Nullable String session(PersistentDataContainerView pdc) {
        init();
        return pdc.get(session, PersistentDataType.STRING);
    }

    static @Nullable String rendu(PersistentDataContainerView pdc) {
        init();
        return pdc.get(rendu, PersistentDataType.STRING);
    }

    static boolean quarantaine(PersistentDataContainerView pdc) {
        init();
        return pdc.has(quarantaine);
    }

    static @Nullable String session(Player p) {
        return session(p.getPersistentDataContainer());
    }

    static @Nullable String rendu(Player p) {
        return rendu(p.getPersistentDataContainer());
    }

    static boolean quarantaine(Player p) {
        return quarantaine(p.getPersistentDataContainer());
    }

    static void poserSession(Player p, String s) {
        init();
        p.getPersistentDataContainer().set(session, PersistentDataType.STRING, s);
    }

    /** Retire le marqueur de session et note la session rendue (et lève la quarantaine). */
    static void rendre(Player p, String s) {
        init();
        p.getPersistentDataContainer().remove(session);
        p.getPersistentDataContainer().remove(quarantaine);
        p.getPersistentDataContainer().set(rendu, PersistentDataType.STRING, s);
    }

    /** Retire le marqueur de session sans rien noter (départ annulé, l'état n'a jamais quitté le joueur). */
    static void annuler(Player p) {
        init();
        p.getPersistentDataContainer().remove(session);
    }

    static void poserQuarantaine(Player p) {
        init();
        p.getPersistentDataContainer().set(quarantaine, PersistentDataType.BYTE, (byte) 1);
    }

    static void leverQuarantaine(Player p) {
        init();
        p.getPersistentDataContainer().remove(quarantaine);
    }
}
