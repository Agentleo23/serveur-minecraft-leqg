package fr.leqg.minijeux.jeux.blockparty;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Qui gagne, et dans quel ordre (logique pure, testée). On juge à la fin de chaque chute du sol : le dernier debout
 * gagne ; si les derniers tombent tous à la même manche, ils gagnent ensemble ; après la dernière manche, tous ceux
 * encore debout gagnent ensemble. Le classement final suit l'ordre d'élimination (ceux tombés au même tick sont ex
 * aequo).
 */
public final class Podium {

    /**
     * Un joueur de la partie.
     *
     * @param tombe la manche où il est tombé (0 : encore debout)
     * @param tick  le tick de sa chute (départage dans une même manche)
     * @param parti il a quitté la partie (jamais classé)
     */
    public record Danseur(UUID id, String nom, int tombe, long tick, boolean parti) {

        public boolean debout() {
            return !parti && tombe == 0;
        }
    }

    /**
     * Le verdict.
     *
     * @param gagnants les pseudos des gagnants (vide : personne)
     * @param ensemble plusieurs gagnants à égalité
     * @param phrase   la phrase de fin (« Alice gagne ! », « Alice et Bob gagnent ensemble ! »)
     */
    public record Verdict(List<String> gagnants, boolean ensemble, String phrase) {
    }

    /** Une place du classement : son rang (ex aequo possibles) et ses joueurs. */
    public record Place(int rang, List<Danseur> joueurs) {
    }

    private Podium() {
    }

    /**
     * Le verdict après la chute du sol de la manche {@code manche}, ou null si la partie continue.
     *
     * @param solo entraînement : on joue jusqu'à tomber (ou jusqu'à la dernière manche)
     */
    public static @Nullable Verdict juger(List<Danseur> tous, int manche, int manches, boolean solo) {
        List<Danseur> la = tous.stream().filter(d -> !d.parti()).toList();
        List<Danseur> debout = la.stream().filter(Danseur::debout).toList();
        if (la.isEmpty()) {
            return new Verdict(List.of(), false, "Personne ne gagne cette fois.");
        }
        if (solo) {
            if (debout.isEmpty() || manche >= manches) {
                return new Verdict(List.of(), false, "Entraînement terminé");
            }
            return null;
        }
        if (debout.size() >= 2 && manche < manches) {
            return null;
        }
        if (debout.size() == 1) {
            return seul(debout.getFirst().nom());
        }
        if (debout.size() >= 2) {
            return ensemble(debout.stream().map(Danseur::nom).toList(), "Après " + manches + " manches, ");
        }
        // plus personne debout : ceux tombés à la dernière manche jouée gagnent ensemble
        int derniere = la.stream().mapToInt(Danseur::tombe).max().orElse(0);
        List<String> noms = la.stream().filter(d -> d.tombe() == derniere).map(Danseur::nom).toList();
        if (noms.size() == 1) {
            return seul(noms.getFirst());
        }
        return ensemble(noms, "Tout le monde est tombé à la manche " + derniere + " : ");
    }

    private static Verdict seul(String nom) {
        return new Verdict(List.of(nom), false, nom + " gagne !");
    }

    private static Verdict ensemble(List<String> noms, String debut) {
        return new Verdict(noms, true, debut + fr.leqg.minijeux.jeu.Classement.liste(noms) + " gagnent ensemble !");
    }

    /**
     * Le classement : ceux encore debout d'abord (ex aequo), puis du dernier tombé au premier ; tombés à la même
     * manche et au même tick : ex aequo. Ceux partis n'y sont pas.
     */
    public static List<Place> classement(List<Danseur> tous) {
        List<Danseur> la = new ArrayList<>(tous.stream().filter(d -> !d.parti()).toList());
        Comparator<Danseur> ordre = Comparator.comparing((Danseur d) -> d.debout() ? 0 : 1)
                .thenComparing(Comparator.comparingInt(Danseur::tombe).reversed())
                .thenComparing(Comparator.comparingLong(Danseur::tick).reversed());
        la.sort(ordre);
        List<Place> out = new ArrayList<>();
        int i = 0;
        while (i < la.size()) {
            Danseur d = la.get(i);
            List<Danseur> groupe = new ArrayList<>();
            int j = i;
            while (j < la.size() && ordre.compare(la.get(j), d) == 0) {
                groupe.add(la.get(j));
                j++;
            }
            out.add(new Place(i + 1, groupe));
            i = j;
        }
        return out;
    }

    /** « 1. Alice · 2. Bob (manche 12) · 3. Chloé et Dan (manche 9) » (sans balises). */
    public static String texte(List<Place> places) {
        List<String> parts = new ArrayList<>();
        for (Place p : places) {
            String noms = fr.leqg.minijeux.jeu.Classement.liste(p.joueurs().stream().map(Danseur::nom).toList());
            int t = p.joueurs().getFirst().tombe();
            parts.add(p.rang() + ". " + noms + (t > 0 ? " (manche " + t + ")" : ""));
        }
        return String.join(" · ", parts);
    }
}
