package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.loupgarou.coeur.Camp;
import fr.leqg.loupgarou.coeur.Compositions;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.Role;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Les compositions du Loup-Garou « en rond » (logique pure, testée) : celles du mode en temps réel de 4 à 12 joueurs
 * ({@link Compositions#defaut()}, mêmes modes Simple, Normal et Max), prolongées jusqu'à 15 joueurs (au-delà de 12 :
 * des villageois en plus, et un quatrième loup à 15).
 */
public final class CompositionsRond {

    public static final int MIN = 4;
    public static final int MAX = 15;

    private CompositionsRond() {
    }

    /** La composition de ce mode pour {@code n} joueurs (liste vide hors de 4 à 15, ou en mode Perso). */
    public static List<Role> pour(Mode mode, int n) {
        if (mode == Mode.PERSO || n < MIN || n > MAX) {
            return List.of();
        }
        if (n <= Compositions.MAX) {
            return Compositions.defaut().pour(mode, n);
        }
        List<Role> out = new ArrayList<>(Compositions.defaut().pour(mode, Compositions.MAX));
        int plus = n - Compositions.MAX;
        if (mode == Mode.MAX) {
            out.add(Role.VILLAGEOIS_VILLAGEOIS);
            plus--;
        }
        if (n == MAX) {
            out.add(Role.LOUP_GAROU);
            plus--;
        }
        for (int i = 0; i < plus; i++) {
            out.add(Role.SIMPLE_VILLAGEOIS);
        }
        out.sort(null);
        return List.copyOf(out);
    }

    /** Pourquoi cette composition ne se joue pas à {@code n} joueurs (vide : elle se joue). */
    public static List<String> erreurs(List<Role> compo, int n) {
        List<String> out = new ArrayList<>();
        if (compo.size() != n) {
            out.add(compo.size() + " cartes pour " + n + " joueurs");
        }
        long loups = compo.stream().filter(r -> r.camp() == Camp.LOUPS).count();
        long autres = compo.size() - loups;
        if (loups == 0) {
            out.add("aucun loup");
        } else if (loups >= autres) {
            out.add("trop de loups");
        }
        for (Map.Entry<Role, Integer> e : Compositions.compte(compo).entrySet()) {
            if (e.getKey().unique() && e.getValue() > 1) {
                out.add(e.getKey().nom() + " en double");
            }
        }
        return out;
    }
}
