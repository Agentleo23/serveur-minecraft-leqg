package fr.leqg.minijeux.jeu;

import fr.leqg.core.Msg;
import fr.leqg.minijeux.monde.Arenes;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** Ce que le module offre aux parties (le salon, les arènes, les réglages, les tableaux). */
public interface Cadre {

    org.bukkit.plugin.Plugin plugin();

    Msg msg();

    /** Le point d'arrivée du salon. */
    @Nullable Location salon();

    /** Remet le joueur au salon (téléporté, en aventure, objets du salon, tableau du salon). */
    void auSalon(Player p);

    Arenes arenes();

    Tableau tableau();

    /** Compte à rebours dans l'arène avant le départ (ms). */
    long attenteMs();

    /** Durée de l'écran de fin (ms). */
    long finMs();

    /** Le temps du monde peut être posé (sinon : temps propre à chaque joueur). */
    boolean tempsDuMonde();

    /** Une partie est finie (statistiques des mini-jeux, jamais rien vers la survie). */
    void partieFinie(Partie p, Classement.Resultat r);

    /** Une partie est nettoyée : la retirer des parties en cours. */
    void partieNettoyee(Partie p);

    /**
     * Les joueurs de la file de ce jeu qui se sont portés volontaires (au Manhunt : pour être coureur), lus quand la
     * partie choisit ses rôles. Par défaut : personne.
     */
    default java.util.Set<java.util.UUID> volontaires(String jeu) {
        return java.util.Set.of();
    }
}
