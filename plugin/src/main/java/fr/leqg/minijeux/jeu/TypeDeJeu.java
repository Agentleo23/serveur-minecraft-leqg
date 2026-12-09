package fr.leqg.minijeux.jeu;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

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

    /**
     * Ce jeu a-t-il un long dessin à faire avant de créer l'arène ({@link #dessin}) ? Il est alors fait hors du thread
     * principal, pour que le serveur ne saccade pas au lancement d'une partie.
     */
    default boolean dessinLong() {
        return false;
    }

    /**
     * Le long dessin de la carte, fait HORS du thread principal : logique pure, aucun appel à Bukkit. Null si ce jeu
     * n'en a pas. {@link #plan(long, int, Object)} le reçoit ensuite, sur le thread principal.
     */
    default @Nullable Object dessin(long graine, int joueurs) {
        return null;
    }

    /**
     * Pareil, pour la carte choisie au vote ou par l'admin ({@code carte} : identifiant rendu par
     * {@link AvecCartes#preparerCarte}, null : celle des réglages). Par défaut, le choix est ignoré.
     */
    default @Nullable Object dessin(long graine, int joueurs, @Nullable String carte) {
        return dessin(graine, joueurs);
    }

    /** La carte d'après le dessin fait en arrière-plan ({@link #dessin}, ou null), sur le thread principal. */
    default PlanArene plan(long graine, int joueurs, @Nullable Object dessin) {
        return plan(graine, joueurs);
    }

    /** La logique d'une partie de ce jeu. */
    Jeu nouveau(Partie partie);

    /** Proposé aux joueurs dans le menu (un jeu d'essai peut être réservé aux admins). */
    /**
     * Quelques lignes de plus dans l'infobulle du menu des jeux, sous le nombre de joueurs (durée, conseils…), en
     * MiniMessage sans couleur (écrites en gris). Par défaut : aucune.
     */
    default java.util.List<String> infos() {
        return java.util.List.of();
    }

    default boolean visible() {
        return true;
    }

    /**
     * Le jeu se joue-t-il dans un monde complet (monde normal, Nether et End jetables, liés entre eux : le Manhunt) au
     * lieu d'une arène dessinée ? Par défaut : non.
     */
    default boolean mondeComplet() {
        return false;
    }

    /**
     * La préparation la plus longue permise (ms) : 30 s par défaut ; plus pour un monde complet à chercher et charger.
     */
    default long preparationMaxMs() {
        return 30_000;
    }

    /** Combien de parties de ce jeu peuvent tourner en même temps (0 : sans limite, par défaut). */
    default int partiesMax() {
        return 0;
    }

    /** La difficulté d'un monde complet (normale par défaut). */
    default org.bukkit.Difficulty difficulteMonde() {
        return org.bukkit.Difficulty.NORMAL;
    }
}
