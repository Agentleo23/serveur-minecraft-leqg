package fr.leqg.minijeux.jeu;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * La logique propre d'une partie d'un jeu ; le cadre ({@link Partie}) s'occupe du reste : arène, compte à rebours,
 * élimination (dégâts mortels et vide interceptés : jamais de vraie mort), spectateurs, tableau, titres, fin et
 * retour au salon. Thread principal.
 */
public abstract class Jeu {

    protected final Partie partie;

    protected Jeu(Partie partie) {
        this.partie = partie;
    }

    /** Le départ est donné : objets, effets… (les joueurs sont à leur point d'apparition). */
    public void demarrer() {
    }

    /** Tous les 5 ticks pendant le jeu. */
    public void tick(long now) {
    }

    /** Un joueur vient d'être éliminé (déjà spectateur) ou est parti. */
    public void elimine(Participant p, @Nullable Player killer) {
    }

    /** null tant que la partie continue ; sinon le ou les gagnants. Par défaut : le dernier debout. */
    public Classement.@Nullable Resultat fin() {
        return Classement.dernierDebout(partie.participants());
    }

    /** Résultat à l'issue du temps imparti. Par défaut : les joueurs encore en vie, à égalité. */
    public Classement.Resultat finAuTemps() {
        List<String> alive = partie.participants().stream().filter(Participant::enVie).map(Participant::nom).toList();
        return new Classement.Resultat(alive, alive.size() > 1);
    }

    /** Lignes du tableau pendant le jeu (MiniMessage), sous le temps et les joueurs en vie. */
    public List<String> lignes(Player viewer) {
        return List.of();
    }

    /**
     * La ligne du temps au tableau pendant le jeu (MiniMessage), ou null pour celle du cadre (temps restant de la
     * partie). Un jeu en manches y met le temps de la manche.
     */
    public @Nullable String ligneTemps(long now) {
        return null;
    }

    /** Ce qu'on dit d'un joueur qui tombe sous la carte, après son pseudo (« est tombé dans le vide »). */
    public String chute() {
        return "est tombé dans le vide";
    }

    /** Une ligne de bilan pour ce joueur à la fin de la partie (MiniMessage : « Tu as cassé 87 blocs »), ou null. */
    public @Nullable String bilan(Player viewer) {
        return null;
    }

    /**
     * Un événement de jeu d'un joueur en vie de cette partie, pendant le jeu : bloc cassé ou posé
     * ({@code BlockBreakEvent}, {@code BlockPlaceEvent}), projectile qui touche ({@code ProjectileHitEvent}). Le jeu
     * peut l'annuler ou agir.
     */
    public void evenement(Player p, Event e) {
    }
}
