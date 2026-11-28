package fr.leqg.monde.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Moments de la journée Minecraft (temps relatif 0–23999 du monde) et détection des transitions.
 *
 * <pre>
 *   0      ─ JOUR ─  12000 ─ CRÉPUSCULE ─ 13000 ─ NUIT ─ 23000 ─ AUBE ─ 24000
 * </pre>
 *
 * <p>Le suivi ({@link Tracker}) raisonne par changement de phase, pas par franchissement exact
 * d'une heure : un saut de temps (lit, /time set) produit bien l'événement attendu. Il reçoit le temps
 * ABSOLU du monde : le numéro du jour lui montre aussi une nuit sautée sans avoir été vue (lit dès le
 * crépuscule, ou en plein jour sous l'orage).</p>
 */
public enum DayPhase {
    DAY, DUSK, NIGHT, DAWN;

    public static final long DUSK_START = 12000;
    public static final long NIGHT_START = 13000;
    public static final long DAWN_START = 23000;
    public static final long DAY_LENGTH = 24000;

    /** Numéro du jour d'un temps absolu (0 pour 0–23999, gère les négatifs). */
    public static long dayOf(long fullTime) {
        return Math.floorDiv(fullTime, DAY_LENGTH);
    }

    /** Nom français de la phase (diagnostics). */
    public String label() {
        return switch (this) {
            case DAY -> "jour";
            case DUSK -> "crépuscule";
            case NIGHT -> "nuit";
            case DAWN -> "aube";
        };
    }

    public static DayPhase of(long time) {
        long t = Math.floorMod(time, DAY_LENGTH);
        if (t < DUSK_START) {
            return DAY;
        }
        if (t < NIGHT_START) {
            return DUSK;
        }
        if (t < DAWN_START) {
            return NIGHT;
        }
        return DAWN;
    }

    /** Événements de la journée qui intéressent le module. */
    public enum Transition {
        /** Le soleil se couche (le marchand repart). */
        DUSK,
        /** La nuit tombe (une Nuit de Brume peut commencer). */
        NIGHTFALL,
        /** La nuit se termine (fin de la Nuit de Brume, le marchand peut arriver). */
        DAWN
    }

    /** Transitions produites par le passage de {@code from} à {@code to} (dans l'ordre chronologique). */
    public static List<Transition> transitions(DayPhase from, DayPhase to) {
        List<Transition> out = new ArrayList<>(2);
        if (from == null || to == null || from == to) {
            return out;
        }
        if (from == NIGHT) {
            // toute sortie de la nuit est une aube (y compris un saut direct au jour en dormant)
            out.add(Transition.DAWN);
            if (to == DUSK) {
                out.add(Transition.DUSK); // saut improbable nuit → crépuscule (/time set 12500)
            }
            return out;
        }
        boolean wasDaylight = from == DAY || from == DAWN;
        if (wasDaylight && (to == DUSK || to == NIGHT)) {
            out.add(Transition.DUSK);
        }
        if (to == NIGHT) {
            out.add(Transition.NIGHTFALL);
        }
        if (to == DAWN && (from == DAY || from == DUSK)) {
            // saut par-dessus la nuit dans la même journée (/time add, /time set) : la nuit n'a pas été vue, mais
            // l'aube est bien là (pas de tombée de la nuit : comme une nuit sautée au lit)
            if (from == DAY) {
                out.add(Transition.DUSK);
            }
            out.add(Transition.DAWN);
        }
        return out;
    }

    /** Suivi de la phase d'un monde, alimenté périodiquement par le temps ABSOLU ({@code World#getFullTime}). */
    public static final class Tracker {
        private DayPhase last;
        private long lastDay;

        /**
         * @param fullTime temps absolu du monde (le numéro du jour compte, pas seulement l'heure)
         * @return les transitions depuis le dernier appel (aucune au tout premier appel)
         */
        public List<Transition> update(long fullTime) {
            DayPhase now = of(fullTime);
            long day = dayOf(fullTime);
            List<Transition> out;
            if (last == null) {
                out = List.of();
            } else if (day > lastDay && (last == DAY || last == DUSK)) {
                // nuit sautée sans avoir été vue (lit dès le crépuscule, ou de jour sous l'orage) : le marchand
                // repart s'il était encore là, puis l'aube se lève quand même
                out = new ArrayList<>(3);
                if (last == DAY) {
                    out.add(Transition.DUSK);
                }
                out.add(Transition.DAWN);
                out.addAll(transitions(DAY, now));
            } else {
                // NUIT → JOUR est déjà une aube ; AUBE → JOUR (minuit passé normalement) n'en donne pas une deuxième
                out = transitions(last, now);
            }
            last = now;
            lastDay = day;
            return out;
        }

        public DayPhase last() {
            return last;
        }

        public void reset() {
            last = null;
        }
    }
}
