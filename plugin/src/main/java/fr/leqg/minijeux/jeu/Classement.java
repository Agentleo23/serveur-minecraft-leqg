package fr.leqg.minijeux.jeu;

import fr.leqg.core.TextUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Qui a gagné (logique pure, testée) : le dernier debout, ou le meilleur score, égalités comprises. */
public final class Classement {

    /**
     * Le ou les gagnants (plusieurs en cas d'égalité ; aucun si personne n'a joué).
     *
     * @param texte  une phrase propre au jeu quand il n'y a pas de gagnant (« Entraînement terminé »), sinon null
     * @param equipe la phrase d'une victoire d'équipe (« L'équipe Bleue gagne ! », « Égalité entre les équipes Rouge
     *               et Bleue ! ») ; les gagnants sont alors les joueurs de l'équipe (ou des équipes) ; sinon null
     */
    public record Resultat(List<String> gagnants, boolean egalite, @Nullable String texte, @Nullable String equipe) {

        public Resultat {
            gagnants = List.copyOf(gagnants);
        }

        public Resultat(List<String> gagnants, boolean egalite, @Nullable String texte) {
            this(gagnants, egalite, texte, null);
        }

        public Resultat(List<String> gagnants, boolean egalite) {
            this(gagnants, egalite, null, null);
        }

        public static Resultat aucun() {
            return new Resultat(List.of(), false);
        }

        /** Pas de gagnant, mais une phrase du jeu (une partie d'entraînement en solo…). */
        public static Resultat sansGagnant(String texte) {
            return new Resultat(List.of(), false, texte);
        }

        /**
         * Une victoire d'équipe (ou une égalité entre équipes) : ses joueurs, et la phrase qui la dit (« L'équipe Bleue
         * gagne ! »). Sans aucun joueur : personne ne gagne.
         */
        public static Resultat equipe(List<String> joueurs, boolean egalite, String phrase) {
            return joueurs.isEmpty() ? aucun() : new Resultat(joueurs, egalite, null, phrase);
        }

        /**
         * « Alice gagne ! », « Égalité entre Alice et Bob ! », « Personne ne gagne. » (ou la phrase du jeu, ou celle de
         * l'équipe gagnante).
         */
        public String phrase() {
            if (!gagnants.isEmpty() && equipe != null) {
                return equipe;
            }
            if (gagnants.isEmpty() && texte != null) {
                return texte;
            }
            if (gagnants.isEmpty()) {
                return "Personne ne gagne cette fois.";
            }
            if (gagnants.size() == 1) {
                return gagnants.getFirst() + " gagne !";
            }
            return "Égalité entre " + liste(gagnants) + " !";
        }
    }

    private Classement() {
    }

    /**
     * Dernier debout : null tant que plus d'un joueur est en vie (la partie continue). Si le dernier s'élimine en même
     * temps que l'avant-dernier (personne en vie), ceux éliminés en dernier gagnent ensemble.
     */
    public static @Nullable Resultat dernierDebout(Collection<Participant> all) {
        List<Participant> alive = all.stream().filter(Participant::enVie).toList();
        if (alive.size() > 1) {
            return null;
        }
        if (alive.size() == 1) {
            return new Resultat(List.of(alive.getFirst().nom()), false);
        }
        int last = all.stream().filter(p -> p.statut() != Participant.Statut.PARTI)
                .mapToInt(Participant::rangElimination).max().orElse(0);
        if (last == 0) {
            return Resultat.aucun();
        }
        List<String> names = all.stream().filter(p -> p.statut() != Participant.Statut.PARTI
                && p.rangElimination() == last).map(Participant::nom).toList();
        return new Resultat(names, names.size() > 1);
    }

    /** Meilleur score parmi ceux qui ne sont pas partis (égalité possible ; aucun gagnant si tous à 0 et partis). */
    public static Resultat meilleurScore(Collection<Participant> all) {
        List<Participant> in = all.stream().filter(p -> p.statut() != Participant.Statut.PARTI).toList();
        if (in.isEmpty()) {
            return Resultat.aucun();
        }
        int best = in.stream().mapToInt(Participant::score).max().orElse(0);
        List<String> names = in.stream().filter(p -> p.score() == best).map(Participant::nom).toList();
        return new Resultat(names, names.size() > 1);
    }

    /** « Alice », « Alice et Bob », « Alice, Bob et Chloé ». */
    public static String liste(List<String> names) {
        if (names.isEmpty()) {
            return "";
        }
        if (names.size() == 1) {
            return names.getFirst();
        }
        List<String> head = new ArrayList<>(names.subList(0, names.size() - 1));
        return String.join(", ", head) + " et " + names.getLast();
    }

    /** « 3 joueurs en vie », « 1 joueur en vie ». */
    public static String enVie(int n) {
        return TextUtil.count(n, "joueur en vie", "joueurs en vie");
    }
}
