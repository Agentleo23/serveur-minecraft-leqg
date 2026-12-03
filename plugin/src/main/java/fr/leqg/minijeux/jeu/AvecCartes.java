package fr.leqg.minijeux.jeu;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.Map;

/**
 * Un jeu qui a plusieurs cartes ({@link TypeDeJeu}) : les joueurs de sa file peuvent voter pour la carte au salon (dans
 * le menu des jeux), et un admin peut en imposer une au lancement ({@code /leqg minijeux lancer <jeu> <graine>
 * <carte>}).
 */
public interface AvecCartes {

    /** Une carte proposée. */
    record Choix(String id, String nom, String description, Material icone) {
    }

    /** Les cartes, dans l'ordre du menu. */
    List<Choix> cartes();

    /** Le vote est-il ouvert (sinon, le menu n'en parle pas : la carte est imposée par les réglages) ? */
    boolean voteOuvert();

    /** La carte de cet identifiant (« camping »), ou null. */
    @Nullable Choix carte(String id);

    /**
     * La carte de la partie qui va être lancée avec cette graine : le résultat du vote de ses joueurs (seulement ceux
     * qui partent), ou le choix d'un admin. Appelé sur le thread principal, juste avant le lancement. Rien n'est retenu
     * ici : l'identifiant de la carte retenue est ensuite passé à {@link TypeDeJeu#dessin(long, int, String)}.
     *
     * @param votes la carte voulue par chaque joueur qui part (identifiants de {@link #cartes()})
     * @param impose la carte imposée par un admin (null : le vote, ou les réglages)
     * @return la carte retenue par le vote ou l'admin (null : aucune, la carte des réglages)
     */
    @Nullable Choix preparerCarte(long graine, Map<UUID, String> votes, @Nullable String impose);

    /**
     * Ce que veut dire « Pas de préférence » pour ce jeu (menu de vote et chat), en lignes courtes pour le menu. Par
     * défaut (BedWars) : la carte dépend du nombre de joueurs.
     */
    default List<String> textePasDePreference() {
        return List.of("La carte dépend du nombre de joueurs :", "la grande carte quand on est nombreux.");
    }

    /** La même chose dans le chat, après « Pas de préférence : » (« la carte sera choisie selon le nombre de joueurs. »). */
    default String phrasePasDePreference() {
        return "la carte sera choisie selon le nombre de joueurs.";
    }
}
