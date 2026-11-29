package fr.leqg.minijeux.jeu;

import java.util.UUID;

/** Un joueur d'une partie. Thread principal. */
public final class Participant {

    public enum Statut {
        /** Encore en jeu. */
        EN_VIE,
        /** Éliminé : il regarde la fin en spectateur (ou attend sa réapparition, selon le jeu). */
        ELIMINE,
        /** Parti (déconnexion, /survie, /qg quitter) : compte comme un abandon. */
        PARTI
    }

    private final UUID id;
    private final String nom;
    private final int numero;
    private Statut statut = Statut.EN_VIE;
    private int score;
    private int eliminations;
    /** Ordre d'élimination (1 = le premier éliminé), 0 tant qu'il est en vie. */
    private int rangElimination;

    public Participant(UUID id, String nom, int numero) {
        this.id = id;
        this.nom = nom;
        this.numero = numero;
    }

    public UUID id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    /** Numéro d'arrivée dans la partie (point d'apparition). */
    public int numero() {
        return numero;
    }

    public Statut statut() {
        return statut;
    }

    public boolean enVie() {
        return statut == Statut.EN_VIE;
    }

    public int score() {
        return score;
    }

    public void ajouterScore(int n) {
        score += n;
    }

    public int eliminations() {
        return eliminations;
    }

    public void ajouterElimination() {
        eliminations++;
    }

    public int rangElimination() {
        return rangElimination;
    }

    void eliminer(int rang) {
        if (statut == Statut.EN_VIE) {
            statut = Statut.ELIMINE;
            rangElimination = rang;
        }
    }

    /** Nouvelle manche : un joueur éliminé revient en jeu (un joueur parti, jamais). */
    void ranimer() {
        if (statut == Statut.ELIMINE) {
            statut = Statut.EN_VIE;
        }
        if (statut == Statut.EN_VIE) {
            rangElimination = 0;
        }
    }

    void partir(int rang) {
        if (statut == Statut.EN_VIE) {
            rangElimination = rang;
        }
        statut = Statut.PARTI;
    }
}
