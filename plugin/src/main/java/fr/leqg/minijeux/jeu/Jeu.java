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

    /** Un événement de jeu (bloc cassé, projectile…) d'un joueur de cette partie : le jeu peut l'annuler ou agir. */
    public void evenement(Player p, Event e) {
    }
}
