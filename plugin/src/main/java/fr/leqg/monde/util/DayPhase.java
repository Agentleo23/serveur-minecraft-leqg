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
 * d'une heure : un saut de temps (lit, /time set) produit bien l'événement attendu.</p>
 */
public enum DayPhase {
    DAY, DUSK, NIGHT, DAWN;

    public static final long DUSK_START = 12000;
    public static final long NIGHT_START = 13000;
    public static final long DAWN_START = 23000;
    public static final long DAY_LENGTH = 24000;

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
        return out;
    }

    /** Suivi de la phase d'un monde, alimenté périodiquement par le temps relatif. */
    public static final class Tracker {
        private DayPhase last;

        /** @return les transitions depuis le dernier appel (aucune au tout premier appel) */
        public List<Transition> update(long time) {
            DayPhase now = of(time);
            List<Transition> out = last == null ? List.of() : transitions(last, now);
            last = now;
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
