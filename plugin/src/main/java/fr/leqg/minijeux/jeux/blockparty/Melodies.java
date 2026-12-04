package fr.leqg.minijeux.jeux.blockparty;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Les airs de la danse, joués aux blocs musicaux (logique pure, testée) : une mélodie, une basse et une batterie, sur
 * une grille de croches. Des airs du domaine public (l'Hymne à la joie, Frère Jacques, Korobeïniki, « Ah ! vous
 * dirai-je, maman ») et un air à nous, le Boogie du QG. La musique reprend là où elle s'était arrêtée à la manche
 * d'avant ; l'air change toutes les trois manches.
 *
 * <p>Notation : « C4 », « F#4 », « A#3 »… (de F#3 à F#5, les deux octaves d'un bloc musical), « - » un silence,
 * « _ » la note d'avant qui continue. Batterie : « K » grosse caisse, « S » caisse claire, « H » charleston, « . » rien.
 */
public final class Melodies {

    /** Hauteur la plus basse d'un bloc musical (F#3), en demi-tons depuis C0. */
    static final int FA_DIESE_3 = 3 * 12 + 6;
    /** Un silence. */
    public static final int SILENCE = -1;
    /** La note d'avant continue. */
    public static final int TENUE = -2;

    /** Les instruments des blocs musicaux utilisés. */
    public enum Instrument {
        PIANO, CLOCHE, PLING, XYLOPHONE, GUITARE, FLUTE, BANJO, BIT
    }

    /**
     * Un air.
     *
     * @param nom        « L'Hymne à la joie »
     * @param pas        ticks par croche
     * @param instrument l'instrument de la mélodie
     * @param notes      la mélodie (hauteurs de bloc musical 0 à 24, {@link #SILENCE}, {@link #TENUE})
     * @param basse      la basse, sur la même grille (jouée à la contrebasse, deux octaves plus bas)
     * @param batterie   la batterie, qui tourne en boucle
     */
    public record Melodie(String nom, int pas, Instrument instrument, int[] notes, int[] basse, String batterie) {

        /** Nombre de croches de l'air. */
        public int longueur() {
            return notes.length;
        }
    }

    public static final List<Melodie> TOUTES = List.of(
            new Melodie("l'Hymne à la joie", 3, Instrument.CLOCHE,
                    notes("E4 _ E4 _ F4 _ G4 _ | G4 _ F4 _ E4 _ D4 _ | C4 _ C4 _ D4 _ E4 _ | E4 _ _ D4 D4 _ _ _ |"
                            + " E4 _ E4 _ F4 _ G4 _ | G4 _ F4 _ E4 _ D4 _ | C4 _ C4 _ D4 _ E4 _ | D4 _ _ C4 C4 _ _ _"),
                    notes("C4 - - - C4 - - - | G3 - - - G3 - - - | C4 - - - C4 - - - | G3 - - - G3 - - - |"
                            + " C4 - - - C4 - - - | G3 - - - G3 - - - | C4 - - - G3 - - - | C4 - - - C4 - - -"),
                    "K.H.S.H."),
            new Melodie("Frère Jacques", 3, Instrument.PLING,
                    notes("C4 _ D4 _ E4 _ C4 _ | C4 _ D4 _ E4 _ C4 _ | E4 _ F4 _ G4 _ _ _ | E4 _ F4 _ G4 _ _ _ |"
                            + " G4 A4 G4 F4 E4 _ C4 _ | G4 A4 G4 F4 E4 _ C4 _ | C4 _ G3 _ C4 _ _ _ | C4 _ G3 _ C4 _ _ _"),
                    notes("C4 - G3 - C4 - G3 - | C4 - G3 - C4 - G3 - | C4 - G3 - C4 - G3 - | C4 - G3 - C4 - G3 - |"
                            + " C4 - G3 - C4 - G3 - | C4 - G3 - C4 - G3 - | C4 - G3 - C4 - - - | C4 - G3 - C4 - - -"),
                    "K.HSK.HS"),
            new Melodie("Korobeïniki", 3, Instrument.XYLOPHONE,
                    notes("B4 _ F#4 G4 A4 _ G4 F#4 | E4 _ E4 G4 B4 _ A4 G4 | F#4 _ _ G4 A4 _ B4 _ | G4 _ E4 _ E4 _ - - |"
                            + " - A4 _ C5 E5 _ D5 C5 | B4 _ _ G4 B4 _ A4 G4 | F#4 _ F#4 G4 A4 _ B4 _ | G4 _ E4 _ E4 _ - -"),
                    notes("E4 - B3 - E4 - B3 - | E4 - B3 - E4 - B3 - | B3 - F#3 - B3 - F#3 - | E4 - B3 - E4 - - - |"
                            + " A3 - E4 - A3 - E4 - | E4 - B3 - E4 - B3 - | B3 - F#3 - B3 - F#3 - | E4 - B3 - E4 - - -"),
                    "K.H.S.H."),
            new Melodie("« Ah ! vous dirai-je, maman »", 3, Instrument.PIANO,
                    notes("C4 _ C4 _ G4 _ G4 _ | A4 _ A4 _ G4 _ _ _ | F4 _ F4 _ E4 _ E4 _ | D4 _ D4 _ C4 _ _ _ |"
                            + " G4 _ G4 _ F4 _ F4 _ | E4 _ E4 _ D4 _ _ _ | G4 _ G4 _ F4 _ F4 _ | E4 _ E4 _ D4 _ _ _"),
                    notes("C4 - G3 - C4 - G3 - | F4 - C4 - C4 - G3 - | F4 - C4 - C4 - G3 - | G3 - D4 - C4 - G3 - |"
                            + " C4 - G3 - F4 - C4 - | C4 - G3 - G3 - D4 - | C4 - G3 - F4 - C4 - | C4 - G3 - G3 - D4 -"),
                    "K.H.SKH."),
            new Melodie("le Boogie du QG", 3, Instrument.GUITARE,
                    notes("C5 _ A4 C5 _ D5 C5 A4 | G4 _ E4 G4 _ A4 G4 E4 | F4 _ A4 C5 _ D5 C5 A4 | G4 _ A4 G4 E4 _ D4 _ |"
                            + " C5 _ A4 C5 _ D5 C5 A4 | G4 _ E4 G4 _ A4 G4 E4 | F4 _ F4 A4 G4 _ E4 G4 | C4 _ _ _ C5 _ - -"),
                    notes("C4 - E4 - G4 - A4 - | C4 - E4 - G4 - A4 - | F4 - A4 - C5 - D5 - | G4 - B4 - D5 - E5 - |"
                            + " C4 - E4 - G4 - A4 - | C4 - E4 - G4 - A4 - | F4 - A4 - G4 - B4 - | C4 - - - C4 - - -"),
                    "K.HSK.HS"));

    private Melodies() {
    }

    /** « C4 _ D#4 - | E4 » → hauteurs de bloc musical (les « | » ne servent qu'à lire les mesures). */
    static int[] notes(String s) {
        List<Integer> out = new ArrayList<>();
        for (String t : s.trim().split("\\s+")) {
            if (t.equals("|") || t.isEmpty()) {
                continue;
            }
            out.add(switch (t) {
                case "-" -> SILENCE;
                case "_" -> TENUE;
                default -> hauteur(t);
            });
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    /** « F#4 » → 12 (0 = F#3, 24 = F#5). */
    static int hauteur(String note) {
        String n = note.toUpperCase(Locale.ROOT);
        int i = 1;
        int demi = switch (n.charAt(0)) {
            case 'C' -> 0;
            case 'D' -> 2;
            case 'E' -> 4;
            case 'F' -> 5;
            case 'G' -> 7;
            case 'A' -> 9;
            case 'B' -> 11;
            default -> throw new IllegalArgumentException("note « " + note + " »");
        };
        if (n.length() > 1 && n.charAt(1) == '#') {
            demi++;
            i++;
        }
        int octave = Integer.parseInt(n.substring(i));
        int h = octave * 12 + demi - FA_DIESE_3;
        if (h < 0 || h > 24) {
            throw new IllegalArgumentException("note hors des deux octaves d'un bloc musical : " + note);
        }
        return h;
    }

    /** La hauteur du son pour une note de bloc musical (0,5 à 2). */
    public static float pitch(int note) {
        return (float) Math.pow(2.0, (note - 12) / 12.0);
    }

    /** L'air de la manche {@code m} (il change toutes les trois manches, en commençant au hasard). */
    public static int air(int m, long graine) {
        int debut = (int) Math.floorMod(graine, TOUTES.size());
        return (debut + (Math.max(1, m) - 1) / 3) % TOUTES.size();
    }
}
