package fr.leqg.core.espace;

import org.jetbrains.annotations.Nullable;

/**
 * La seule règle qui décide quoi faire du coffre d'un joueur, à sa connexion et au contrôle de chaque seconde
 * (logique pure, testée case par case).
 *
 * <p>Le marqueur de session est dans les données du joueur (son fichier .dat, écrit d'un seul coup avec tout son
 * état) : il dit toujours si l'état enregistré du joueur est son état de survie (pas de marqueur) ou un état des
 * mini-jeux (marqueur = la session dont le coffre tient l'état de survie). D'où :</p>
 * <ul>
 *   <li>marqueur M et coffre M lisible (en cours, archivé ou orphelin) → {@link Action#RENDRE} (sans risque de
 *       doublon : la remise écrase chaque case, elle n'ajoute jamais) ;</li>
 *   <li>marqueur M, coffre M absent ou illisible → {@link Action#QUARANTAINE} (rien n'est supprimé, l'admin
 *       tranche avec {@code /leqg coffre}) ;</li>
 *   <li>pas de marqueur, coffre en cours de la session déjà rendue → {@link Action#ARCHIVER} (plantage juste après
 *       la sauvegarde du retour) ;</li>
 *   <li>pas de marqueur, coffre en cours d'une autre session → {@link Action#ORPHELIN} : le départ n'a jamais atteint
 *       la sauvegarde du joueur (plantage avant), son état enregistré est celui de la survie telle que le monde l'a
 *       gardée ; on le garde, et le coffre va aux orphelins (l'admin peut le voir et le rendre) ;</li>
 *   <li>pas de marqueur, pas de coffre, mais aux mini-jeux → {@link Action#ANOMALIE} (renvoyé au point d'apparition
 *       de la survie, inventaire gardé : une fuite fait moins de mal qu'une perte).</li>
 * </ul>
 */
public final class Decision {

    /** Quand la décision est prise. */
    public enum Moment {
        /** À la connexion du joueur : un joueur marqué revient toujours en survie. */
        CONNEXION,
        /** Contrôle régulier (chaque seconde) et changement de monde : rien ne bouge tant que tout est normal. */
        CONTROLE
    }

    /** Ce que l'on sait du coffre désigné par le marqueur. */
    public enum Lecture { LISIBLE, ILLISIBLE, ABSENT }

    public enum Action {
        /** Tout est normal. */
        RIEN,
        /** Remettre au joueur le coffre de son marqueur, en survie. */
        RENDRE,
        /** Coffre introuvable ou illisible : joueur mis à l'abri (spectateur), fichiers gardés, admins prévenus. */
        QUARANTAINE,
        /** Ranger dans les archives le coffre en cours (déjà rendu). */
        ARCHIVER,
        /** Ranger le coffre en cours aux orphelins, garder l'état du joueur. */
        ORPHELIN,
        /** Joueur aux mini-jeux sans marqueur ni coffre : le renvoyer en survie tel quel. */
        ANOMALIE
    }

    /**
     * Ce que l'on sait du joueur.
     *
     * @param marqueur       session du marqueur (données du joueur), null s'il n'en a pas
     * @param rendu          dernière session rendue (marqueur « rendu » des données du joueur), null sinon
     * @param quarantaine    le joueur est en quarantaine (marqueur des données du joueur)
     * @param enAttente      session du coffre en cours (fichier), null s'il n'y en a pas
     * @param coffreMarqueur ce que l'on sait du coffre de la session {@code marqueur} (ignoré sans marqueur)
     * @param espace         l'espace où se trouve le joueur
     * @param moment         connexion ou contrôle
     * @param enTransfert    un passage est en train de se faire pour ce joueur
     */
    public record Entree(@Nullable String marqueur, @Nullable String rendu, boolean quarantaine,
                         @Nullable String enAttente, Lecture coffreMarqueur, Espace espace, Moment moment,
                         boolean enTransfert) {
    }

    /**
     * La décision.
     *
     * @param action              ce qu'il faut faire
     * @param orphelinerEnAttente ranger aussi le coffre en cours aux orphelins (il n'est pas celui du marqueur)
     * @param leverQuarantaine    retirer le marqueur de quarantaine (coffre redevenu lisible, ou marqueur périmé)
     * @param renvoyerEnSurvie    le joueur est aux mini-jeux sans raison d'y être : le renvoyer en survie tel quel
     */
    public record Sortie(Action action, boolean orphelinerEnAttente, boolean leverQuarantaine, boolean renvoyerEnSurvie) {

        static Sortie of(Action a) {
            return new Sortie(a, false, false, false);
        }
    }

    private Decision() {
    }

    /** Décide (logique pure). */
    public static Sortie decide(Entree e) {
        if (e.enTransfert()) {
            return Sortie.of(Action.RIEN); // le passage en cours s'en occupe (et se termine toujours)
        }
        if (e.marqueur() != null) {
            if (e.moment() == Moment.CONTROLE && e.espace() == Espace.MINIJEUX) {
                return Sortie.of(Action.RIEN); // aux mini-jeux avec son coffre : la situation normale
            }
            if (e.moment() == Moment.CONTROLE && e.quarantaine()) {
                return Sortie.of(Action.RIEN); // en attente de l'admin (on réessaie seulement à la connexion)
            }
            if (e.coffreMarqueur() == Lecture.LISIBLE) {
                boolean other = e.enAttente() != null && !e.enAttente().equals(e.marqueur());
                return new Sortie(Action.RENDRE, other, e.quarantaine(), false);
            }
            return Sortie.of(Action.QUARANTAINE);
        }
        boolean stale = e.quarantaine();
        boolean inGames = e.espace() == Espace.MINIJEUX;
        if (e.enAttente() != null) {
            if (e.enAttente().equals(e.rendu())) {
                return new Sortie(Action.ARCHIVER, false, stale, inGames);
            }
            return new Sortie(Action.ORPHELIN, false, stale, inGames);
        }
        if (inGames) {
            return new Sortie(Action.ANOMALIE, false, stale, true);
        }
        return new Sortie(Action.RIEN, false, stale, false);
    }
}
