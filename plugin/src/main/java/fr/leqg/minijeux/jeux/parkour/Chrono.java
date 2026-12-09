package fr.leqg.minijeux.jeux.parkour;

/** Les temps du Parkour et Dropper, au centième (logique pure, testée). */
public final class Chrono {

    private Chrono() {
    }

    /** « 0:07.25 », « 1:23.40 » (minutes, secondes, centièmes). */
    public static String texte(long ms) {
        long m = Math.max(0, ms);
        long cs = (m / 10) % 100;
        long s = (m / 1000) % 60;
        long min = m / 60_000;
        return min + ":" + String.format("%02d", s) + "." + String.format("%02d", cs);
    }

    /** « 1:05 » (minutes et secondes, pour un temps restant). */
    public static String court(long secondes) {
        long s = Math.max(0, secondes);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    /** « 1er », « 2e », « 3e »… */
    public static String rang(int r) {
        return r == 1 ? "1er" : r + "e";
    }

    /** L'écart avec un autre temps : « +1.20 s », « -0.35 s ». */
    public static String ecart(long ms) {
        String s = String.format(java.util.Locale.ROOT, "%.2f", Math.abs(ms) / 1000.0);
        return (ms < 0 ? "-" : "+") + s + " s";
    }
}
