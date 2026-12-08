package fr.leqg.minijeux.jeux.defense;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Les vagues de la Défense du QG (logique pure, testée) : combien de monstres, lesquels, et combien ils sont solides,
 * selon le numéro de la vague, le nombre de joueurs et la difficulté. Les premières vagues n'ont que des zombies ; les
 * squelettes arrivent à la 3e, les araignées à la 4e, les creepers à la 6e, les zombies costauds à la 7e. Toutes les
 * cinq vagues, un boss (la Brute, puis le Bourreau) ; à la dernière, le Roi Squelette.
 */
public final class Vagues {

    /** Les monstres en même temps au plus, quel que soit le réglage (le serveur doit tenir). */
    public static final int EN_MEME_TEMPS_MAX = 80;

    private Vagues() {
    }

    /** Le facteur du nombre de joueurs : 1 seul → 1, 2 → 1,3, 4 → 1,9, 8 → 3,1. */
    static double facteurJoueurs(int joueurs) {
        return 0.7 + 0.3 * Math.max(1, joueurs);
    }

    /** Le nombre de monstres ordinaires de la vague {@code n} (sans le boss). */
    public static int nombre(int n, int joueurs, ReglagesDefense.Difficulte d) {
        double base = 1 + 2.2 * Math.max(1, n);
        return Math.max(2, (int) Math.round(base * facteurJoueurs(joueurs) * d.nombre()));
    }

    /**
     * Le boss de la vague {@code n} (null s'il n'y en a pas) : le Roi Squelette à la dernière vague (ou toutes les 15
     * vagues, sans fin), sinon la Brute ou le Bourreau toutes les cinq vagues. Il sort d'un antre dix secondes après le
     * début de la vague ({@link Siege#BOSS_APRES_MS}), annoncé.
     *
     * @param derniere la dernière vague (0 : sans fin)
     */
    public static @Nullable Monstre boss(int n, int derniere) {
        if (n <= 0) {
            return null;
        }
        if (derniere > 0 ? n == derniere : n % 15 == 0) {
            return Monstre.ROI;
        }
        if (n % 5 == 0) {
            return (n / 5) % 2 == 1 ? Monstre.BRUTE : Monstre.BOURREAU;
        }
        return null;
    }

    /** La part de chaque monstre ordinaire dans la vague {@code n}. */
    static Map<Monstre, Double> parts(int n) {
        Map<Monstre, Double> p = new EnumMap<>(Monstre.class);
        if (n >= 3) {
            p.put(Monstre.SQUELETTE, n >= 8 ? 0.20 : 0.15);
        }
        if (n >= 4) {
            p.put(Monstre.ARAIGNEE, 0.12);
        }
        if (n >= 6) {
            p.put(Monstre.CREEPER, n >= 11 ? 0.12 : 0.08);
        }
        if (n >= 7) {
            p.put(Monstre.COSTAUD, n >= 12 ? 0.18 : 0.10);
        }
        return p;
    }

    /**
     * Les monstres ordinaires de la vague, dans l'ordre où ils arrivent (mélangés d'après la graine : la même partie
     * donne toujours les mêmes vagues). Le boss n'y est pas : il tombe du ciel au début de la vague.
     */
    public static List<Monstre> composer(int n, int joueurs, ReglagesDefense.Difficulte d, long graine) {
        int total = nombre(n, joueurs, d);
        List<Monstre> out = new ArrayList<>();
        for (Map.Entry<Monstre, Double> e : parts(n).entrySet()) {
            int k = Math.max(1, (int) Math.floor(total * e.getValue()));
            for (int i = 0; i < k && out.size() < total - 1; i++) {
                out.add(e.getKey());
            }
        }
        while (out.size() < total) {
            out.add(Monstre.ZOMBIE);
        }
        Collections.shuffle(out, new Random(graine * 31 + n));
        // les plus durs jamais tout au début : la vague commence par des zombies
        for (int i = 0; i < Math.min(2, out.size()); i++) {
            if (out.get(i) != Monstre.ZOMBIE) {
                for (int j = i + 1; j < out.size(); j++) {
                    if (out.get(j) == Monstre.ZOMBIE) {
                        Collections.swap(out, i, j);
                        break;
                    }
                }
            }
        }
        return out;
    }

    /** Les points de vie d'un monstre à la vague {@code n} (les boss : plus solides quand on est nombreux). */
    public static double vie(Monstre m, int n, int joueurs, ReglagesDefense.Difficulte d) {
        double v = m.vie() * (1 + (m.boss() ? 0.03 : 0.07) * (Math.max(1, n) - 1)) * d.force();
        if (m.boss()) {
            v *= 0.6 + 0.4 * Math.max(1, joueurs);
        } else if (joueurs > 2) {
            v *= 1 + 0.04 * (joueurs - 2);
        }
        return Math.max(1, Math.round(v));
    }

    /** Les dégâts d'un coup à la vague {@code n} (demi-cœurs). */
    public static double degats(Monstre m, int n, ReglagesDefense.Difficulte d) {
        return Math.round(m.degats() * (1 + 0.05 * (Math.max(1, n) - 1)) * d.force() * 10) / 10.0;
    }

    /** La vitesse d'un monstre à la vague {@code n} (un peu plus vite à partir de la 9e). */
    public static double vitesse(Monstre m, int n) {
        return m.boss() ? m.vitesse() : m.vitesse() * (n >= 9 ? 1.08 : 1.0) * (n >= 14 ? 1.05 : 1.0);
    }

    /** Monstres en même temps au plus : un peu plus quand on est nombreux, jamais plus que le réglage. */
    public static int enMemeTemps(int joueurs, int reglage) {
        int voulu = 10 + 6 * Math.max(1, joueurs);
        return Math.max(4, Math.min(Math.min(EN_MEME_TEMPS_MAX, reglage), voulu));
    }

    /**
     * Le temps entre deux apparitions (ms) : plus serré au fil des vagues et quand on est nombreux ; aux deux premières
     * vagues, les monstres arrivent un par un (on a le temps de comprendre).
     */
    public static long intervalleMs(int n, int joueurs) {
        double ms = 2200 - 70.0 * Math.max(1, n) - 120.0 * (Math.max(1, joueurs) - 1) + (n <= 2 ? 1800 : 0);
        return (long) Math.max(400, ms);
    }

    /**
     * Le temps pour arracher une planche à la vague {@code n} (ms) : 3 s aux deux premières vagues, puis de moins en
     * moins (200 ms de moins par vague), jamais moins que le monstre ({@link Monstre#casseMs}). Les boss : le leur.
     */
    public static long casseMs(Monstre m, int n) {
        if (m.boss()) {
            return m.casseMs();
        }
        long ms = n <= 2 ? 3000 : 3000 - 200L * (n - 2);
        return Math.max(m.casseMs(), ms);
    }

    /**
     * Par combien d'entrées viennent les monstres de la vague {@code n} : une seule à la première, deux à la deuxième,
     * puis toutes celles des salles ouvertes ({@code actives}).
     */
    public static int entrees(int n, int actives) {
        int voulu = n <= 1 ? 1 : n == 2 ? 2 : Integer.MAX_VALUE;
        return Math.max(Math.min(1, actives), Math.min(actives, voulu));
    }

    /** Les pièces données à chacun à la fin de la vague {@code n}. */
    public static int primeDeVague(int n) {
        return 25 + 5 * Math.max(1, n);
    }
}
