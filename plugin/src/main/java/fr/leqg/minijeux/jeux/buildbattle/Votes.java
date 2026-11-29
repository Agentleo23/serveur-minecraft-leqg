package fr.leqg.minijeux.jeux.buildbattle;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les votes du Build Battle (logique pure, testée). Chacun note la construction des autres, de « Bof » (1 point) à
 * « Légendaire » (6 points) ; on peut changer d'avis tant que la parcelle est notée. Pour que le compte soit juste :
 * <ul>
 *   <li>seuls comptent les votants encore là à la fin (les votes de celui qui est parti sont retirés partout) ;</li>
 *   <li>un votant qui n'a pas choisi donne « Bien » (3 points) : chaque parcelle reçoit autant de notes ;</li>
 *   <li>personne ne note sa propre construction, sauf seul (entraînement) ;</li>
 *   <li>à points égaux, même place (égalité) : 1, 1, 3…</li>
 * </ul>
 */
public final class Votes {

    /** Les six notes, de la moins bonne à la meilleure, avec la couleur de leur bloc. */
    public enum Note {
        BOF(1, "Bof", "red"),
        PAS_MAL(2, "Pas mal", "orange"),
        BIEN(3, "Bien", "yellow"),
        TRES_BIEN(4, "Très bien", "lime"),
        SUPERBE(5, "Superbe", "light_blue"),
        LEGENDAIRE(6, "Légendaire", "magenta");

        private final int points;
        private final String nom;
        private final String couleur;

        Note(int points, String nom, String couleur) {
            this.points = points;
            this.nom = nom;
            this.couleur = couleur;
        }

        public int points() {
            return points;
        }

        public String nom() {
            return nom;
        }

        /** La couleur (« red »…) du bloc de cette note dans la barre. */
        public String couleur() {
            return couleur;
        }
    }

    /** La note de celui qui n'a pas voté. */
    public static final Note PAR_DEFAUT = Note.BIEN;

    /** Une ligne du classement : une parcelle, son bâtisseur, ses points, sa place (égalités partagées). */
    public record Ligne(int parcelle, UUID batisseur, String nom, int points, int place, Map<Note, Integer> notes) {
    }

    private final Map<Integer, Map<UUID, Note>> votes = new HashMap<>();

    /** Un vote (ou un changement d'avis). */
    public void voter(int parcelle, UUID votant, Note note) {
        votes.computeIfAbsent(parcelle, k -> new HashMap<>()).put(votant, note);
    }

    public @Nullable Note vote(int parcelle, UUID votant) {
        Map<UUID, Note> v = votes.get(parcelle);
        return v == null ? null : v.get(votant);
    }

    /** Combien de ces votants ont déjà noté cette parcelle. */
    public int votants(int parcelle, Collection<UUID> parmi) {
        Map<UUID, Note> v = votes.get(parcelle);
        if (v == null) {
            return 0;
        }
        int n = 0;
        for (UUID id : parmi) {
            if (v.containsKey(id)) {
                n++;
            }
        }
        return n;
    }

    /**
     * Le classement.
     *
     * @param batisseurs parcelle → son bâtisseur, seulement pour les bâtisseurs encore là
     * @param noms       bâtisseur → pseudo
     * @param votants    ceux encore là à la fin (seuls leurs votes comptent)
     * @param seul       entraînement : le bâtisseur note sa propre parcelle
     * @return du premier au dernier ; à égalité de points, même place, puis par pseudo
     */
    public List<Ligne> classement(Map<Integer, UUID> batisseurs, Map<UUID, String> noms, Collection<UUID> votants,
                                  boolean seul) {
        List<Ligne> out = new ArrayList<>();
        for (Map.Entry<Integer, UUID> e : batisseurs.entrySet()) {
            int parcelle = e.getKey();
            UUID qui = e.getValue();
            int points = 0;
            Map<Note, Integer> detail = new EnumMap<>(Note.class);
            for (UUID v : votants) {
                if (v.equals(qui) && !seul) {
                    continue;
                }
                Note n = vote(parcelle, v);
                if (n == null) {
                    n = PAR_DEFAUT;
                } else {
                    detail.merge(n, 1, Integer::sum);
                }
                points += n.points();
            }
            out.add(new Ligne(parcelle, qui, noms.getOrDefault(qui, "?"), points, 0, Map.copyOf(detail)));
        }
        out.sort(Comparator.comparingInt(Ligne::points).reversed().thenComparing(Ligne::nom, String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(Ligne::parcelle));
        List<Ligne> rangs = new ArrayList<>();
        int place = 0;
        int dernierPoints = Integer.MIN_VALUE;
        for (int i = 0; i < out.size(); i++) {
            Ligne l = out.get(i);
            if (l.points() != dernierPoints) {
                place = i + 1;
                dernierPoints = l.points();
            }
            rangs.add(new Ligne(l.parcelle(), l.batisseur(), l.nom(), l.points(), place, l.notes()));
        }
        return rangs;
    }

    /** Les pseudos des premiers (plusieurs en cas d'égalité). */
    public static List<String> premiers(List<Ligne> classement) {
        return classement.stream().filter(l -> l.place() == 1).map(Ligne::nom).toList();
    }

    /** « 1re », « 2e », « 3e »… (place, au féminin). */
    public static String place(int n) {
        return n == 1 ? "1re" : n + "e";
    }
}
