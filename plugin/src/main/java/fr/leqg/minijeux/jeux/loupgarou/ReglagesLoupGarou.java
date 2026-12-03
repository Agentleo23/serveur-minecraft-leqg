package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.loupgarou.coeur.Mode;
import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Loup-Garou « en rond » (minijeux.yml, {@code jeux.loupgarou}).
 *
 * @param visible        proposé dans le menu des jeux
 * @param joueursMin     joueurs pour lancer une partie (5 à 15)
 * @param joueursMax     joueurs au plus (15 au plus : une place chacun autour du feu)
 * @param mode           la composition (Simple, Normal, Max), ou null : les joueurs la votent au début de la partie
 * @param choixModeSec   durée du vote du mode
 * @param roleSec        temps de chaque rôle de nuit (Voyante, Salvateur, Sorcière, Cupidon)
 * @param loupsSec       temps des loups pour choisir leur victime
 * @param decisionSec    temps d'une décision après une mort (tir du Chasseur, successeur du Maire…)
 * @param electionSec    durée de l'élection du Maire (le premier jour)
 * @param debatSec       durée du débat avant le vote (le minuteur du jour)
 * @param voteSec        durée du vote du village
 * @param joursMax       au-delà de ce jour, le village est maudit (égalité)
 */
public record ReglagesLoupGarou(boolean visible, int joueursMin, int joueursMax, @Nullable Mode mode, int choixModeSec,
                                int roleSec, int loupsSec, int decisionSec, int electionSec, int debatSec, int voteSec,
                                int joursMax) {

    public static ReglagesLoupGarou defaut() {
        return new ReglagesLoupGarou(true, 5, 15, null, 20, 25, 45, 25, 45, 120, 45, 12);
    }

    /** Durée du second tour entre les ex aequo (sans débat). */
    public int secondTourSec() {
        return Math.min(30, voteSec);
    }

    /** « vote », « simple », « normal » ou « max » (pour l'aide et le diagnostic). */
    public String modeTexte() {
        return mode == null ? "vote" : mode.cle();
    }
}
