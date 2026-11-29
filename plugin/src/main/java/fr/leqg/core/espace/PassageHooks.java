package fr.leqg.core.espace;

import org.bukkit.entity.Player;

/**
 * Crochets appelés à chaque étape d'un passage (aucun par défaut). Seul le banc de test en installe un, par le
 * ServicesManager de Bukkit, pour arrêter brutalement le serveur à une étape précise et vérifier que rien ne se perd
 * ni ne se dédouble (scénarios B8 de docs/dev/TESTING.md).
 */
public interface PassageHooks {

    /** Les étapes d'un passage, dans l'ordre. */
    enum Etape {
        /** Départ : coffre écrit (et sa seconde copie), marqueur pas encore posé. */
        DEPART_COFFRE_ECRIT,
        /** Départ : marqueur posé, état de survie encore là. */
        DEPART_MARQUEUR,
        /** Départ : état de survie vidé, joueur encore en survie. */
        DEPART_VIDE,
        /** Départ : joueur arrivé au salon. */
        DEPART_TELEPORTE,
        /** Retour : état des mini-jeux vidé, joueur encore aux mini-jeux. */
        RETOUR_VIDE,
        /** Retour : joueur arrivé en survie, rien de remis encore. */
        RETOUR_TELEPORTE,
        /** Retour : état de survie remis, marqueur encore là, rien d'enregistré. */
        RETOUR_REMIS,
        /** Retour : marqueur retiré et joueur enregistré (.dat), coffre pas encore archivé. */
        RETOUR_SAUVE,
        /** Retour : coffre archivé. */
        RETOUR_ARCHIVE
    }

    void etape(Player player, Etape etape);
}
