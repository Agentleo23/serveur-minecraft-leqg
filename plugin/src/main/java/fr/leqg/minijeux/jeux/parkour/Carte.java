package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.List;

/** Une carte dessinée du Parkour et Dropper (logique pure) : un parcours, ou une suite de puits. */
public sealed interface Carte permits Parcours, Chute {

    CarteParkour carte();

    Maquette maquette();

    /** Où arrivent les joueurs au compte à rebours (le départ). */
    List<PlanArene.Point> apparitions();

    /** Où arrivent les spectateurs (une vue d'ensemble). */
    PlanArene.Point spectateurs();

    /** L'heure de Minecraft. */
    long heure();

    double centreX();

    double centreZ();

    /** Taille de la bordure (et de la zone des spectateurs). */
    double bordure();

    /** Sous cette hauteur, le cadre compte une chute dans le vide (le jeu la rattrape toujours). */
    int yElimination();

    int rayonChunks();

    /** Combien d'étapes (sections du parcours, ou niveaux des puits). */
    int etapes();
}
