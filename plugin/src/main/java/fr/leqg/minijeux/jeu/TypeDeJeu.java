package fr.leqg.minijeux.jeu;

import org.bukkit.Material;

/**
 * Un mini-jeu proposé au salon : son nom et sa description en français, combien de joueurs, ses règles, sa carte
 * (générée par le code) et sa logique. Chaque jeu est un paquet de {@code fr.leqg.minijeux.jeux}, enregistré dans
 * {@link RegistreJeux}.
 */
public interface TypeDeJeu {

    /** Identifiant court et stable (« spleef »), aussi dans la clé du monde de l'arène. */
    String id();

    /** Nom affiché (« Spleef »). */
    String nom();

    /** Une phrase pour le menu (« Casse la neige sous les pieds des autres ! »). */
    String description();

    Material icone();

    int minJoueurs();

    int maxJoueurs();

    Regles regles();

    /** La carte de cette partie (une nouvelle à chaque fois, d'après la graine). */
    PlanArene plan(long graine, int joueurs);

    /** La logique d'une partie de ce jeu. */
    Jeu nouveau(Partie partie);

    /** Proposé aux joueurs dans le menu (un jeu d'essai peut être réservé aux admins). */
    default boolean visible() {
        return true;
    }
}
