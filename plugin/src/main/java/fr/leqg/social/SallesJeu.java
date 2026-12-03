package fr.leqg.social;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Les salons des mini-jeux (Loup-Garou en rond, 2.6.0) pour le chat et le vocal : un joueur dans un salon ne parle et
 * n'écrit qu'aux joueurs du même salon (les loups la nuit, les morts), et personne d'autre ne l'entend ni ne le lit. Un
 * salon ne vaut que dans le monde où il a été posé (l'arène) : un joueur qui en sort (retour en survie, déconnexion)
 * retrouve aussitôt le chat et le vocal normaux, même si le jeu n'a pas encore fait le ménage.
 *
 * <p>Écrit par le jeu sur le thread principal ; lu par le chat (thread asynchrone) et par le vocal (instantané fait sur
 * le thread principal) : tout est dans une table concurrente.</p>
 */
public final class SallesJeu {

    /** Un salon : le monde où il vaut, son nom (unique sur le serveur), et ce qu'on montre devant les messages. */
    public record Salle(String monde, String nom, String etiquette) {
    }

    private final Map<UUID, Salle> salles = new ConcurrentHashMap<>();
    private volatile BiConsumer<Player, String> ecrivain;

    /** Le salon de ce joueur s'il est dans le monde {@code monde}, sinon null. */
    public @Nullable Salle salle(UUID id, @Nullable String monde) {
        Salle s = salles.get(id);
        return s != null && s.monde().equals(monde) ? s : null;
    }

    /** Pose (ou retire, avec null) le salon de ce joueur. */
    public void poser(UUID id, @Nullable Salle s) {
        if (s == null) {
            salles.remove(id);
        } else {
            salles.put(id, s);
        }
    }

    /** Retire les salons qui répondent à ce critère (ceux d'une partie finie). */
    public void retirerSi(Predicate<Salle> critere) {
        salles.values().removeIf(critere);
    }

    public int taille() {
        return salles.size();
    }

    /** Qui écrit dans un salon : le jeu reçoit le message (thread principal) et le distribue. */
    public void ecrivain(@Nullable BiConsumer<Player, String> e) {
        this.ecrivain = e;
    }

    /** Envoie ce message au salon de ce joueur ; false si personne ne s'en occupe. Thread principal. */
    public boolean ecrire(Player p, String texte) {
        BiConsumer<Player, String> e = ecrivain;
        if (e == null) {
            return false;
        }
        e.accept(p, texte);
        return true;
    }
}
