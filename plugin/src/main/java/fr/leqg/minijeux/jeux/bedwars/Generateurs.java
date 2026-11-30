package fr.leqg.minijeux.jeux.bedwars;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Le rythme des générateurs (logique pure, testée avec une horloge factice) : fer et or à la forge de chaque base
 * (plus vite avec l'amélioration « Forge »), diamants sur les îles d'à côté, émeraudes au QG du centre. Les diamants et
 * les émeraudes passent au niveau II puis III au fil de la partie (le calendrier), et les lits sont détruits à la fin
 * du calendrier, pour que la partie se termine.
 */
public final class Generateurs {

    /** Fer à la forge : un lingot toutes les 1,5 s (sans amélioration). */
    static final long FER_MS = 1_500;
    /** Or à la forge : un lingot toutes les 6 s. */
    static final long OR_MS = 6_000;
    /** Émeraudes à la forge (Forge niveau 3 et plus) : une toutes les 40 s. */
    static final long EMERAUDE_FORGE_MS = 40_000;
    /** Diamants des îles : niveaux I, II, III. */
    static final long[] DIAMANT_MS = {30_000, 22_000, 15_000};
    /** Émeraudes du centre : niveaux I, II, III. */
    static final long[] EMERAUDE_MS = {60_000, 45_000, 30_000};

    /** Une étape du calendrier de la partie. */
    public record Etape(long aMs, String nom) {
    }

    private Generateurs() {
    }

    /** Intervalle entre deux objets d'un générateur de base selon le niveau de la forge. */
    public static long base(Ressource r, int forge) {
        double v = Ameliorations.vitesseForge(forge);
        return switch (r) {
            case FER -> Math.round(FER_MS / v);
            case OR -> Math.round(OR_MS / v);
            case EMERAUDE -> EMERAUDE_FORGE_MS;
            case DIAMANT -> throw new IllegalArgumentException("pas de diamants à la forge");
        };
    }

    /** Niveau (1 à 3) des diamants ou des émeraudes après ce temps de jeu. */
    public static int niveau(Ressource r, long tempsDeJeuMs) {
        long[] paliers = r == Ressource.DIAMANT ? new long[]{6 * 60_000L, 12 * 60_000L}
                : new long[]{9 * 60_000L, 15 * 60_000L};
        int n = 1;
        for (long p : paliers) {
            if (tempsDeJeuMs >= p) {
                n++;
            }
        }
        return n;
    }

    /** Intervalle d'un générateur de diamants ou d'émeraudes de ce niveau. */
    public static long ile(Ressource r, int niveau) {
        long[] t = switch (r) {
            case DIAMANT -> DIAMANT_MS;
            case EMERAUDE -> EMERAUDE_MS;
            default -> throw new IllegalArgumentException("pas de générateur de " + r + " sur les îles");
        };
        return t[Math.max(0, Math.min(t.length, niveau) - 1)];
    }

    /** Combien d'objets peuvent attendre au sol à un générateur (au-delà, il s'arrête jusqu'à ce qu'on ramasse). */
    public static int plafond(Ressource r) {
        return switch (r) {
            case FER -> 48;
            case OR -> 12;
            case DIAMANT -> 4;
            case EMERAUDE -> 2;
        };
    }

    /**
     * Le calendrier : diamants II à 6 min, émeraudes II à 9 min, diamants III à 12 min, émeraudes III à 15 min, puis
     * les lits détruits (si {@code litsMin} > 0).
     */
    public static List<Etape> calendrier(int litsMin) {
        List<Etape> out = new ArrayList<>(List.of(
                new Etape(6 * 60_000L, "Diamants II"),
                new Etape(9 * 60_000L, "Émeraudes II"),
                new Etape(12 * 60_000L, "Diamants III"),
                new Etape(15 * 60_000L, "Émeraudes III")));
        if (litsMin > 0) {
            out.removeIf(e -> e.aMs() >= litsMin * 60_000L);
            out.add(new Etape(litsMin * 60_000L, "Lits détruits"));
        }
        return List.copyOf(out);
    }

    /** La prochaine étape du calendrier après ce temps de jeu, ou null. */
    public static @Nullable Etape prochaine(List<Etape> calendrier, long tempsDeJeuMs) {
        for (Etape e : calendrier) {
            if (e.aMs() > tempsDeJeuMs) {
                return e;
            }
        }
        return null;
    }

    /** Le compte à rebours d'un générateur : quand le prochain objet tombe. */
    public static final class Minuterie {
        private long intervalle;
        private long prochain;

        public Minuterie(long now, long intervalle) {
            this.intervalle = Math.max(50, intervalle);
            this.prochain = now + this.intervalle;
        }

        /**
         * Combien d'objets doivent tomber maintenant (0 ou plus ; au plus 3 d'un coup, si le serveur a pris du retard).
         */
        public int tick(long now) {
            int n = 0;
            while (now >= prochain && n < 3) {
                n++;
                prochain += intervalle;
            }
            if (now >= prochain) {
                prochain = now + intervalle; // trop de retard : on repart de maintenant
            }
            return n;
        }

        /** Nouveau rythme (amélioration, niveau suivant) : le prochain objet n'arrive pas plus tard qu'avant. */
        public void changer(long now, long nouvel) {
            nouvel = Math.max(50, nouvel);
            if (nouvel == intervalle) {
                return;
            }
            intervalle = nouvel;
            prochain = Math.min(prochain, now + nouvel);
        }

        /** Secondes avant le prochain objet (arrondies au-dessus). */
        public long secondes(long now) {
            return Math.max(0, (prochain - now + 999) / 1000);
        }

        public long intervalle() {
            return intervalle;
        }
    }
}
