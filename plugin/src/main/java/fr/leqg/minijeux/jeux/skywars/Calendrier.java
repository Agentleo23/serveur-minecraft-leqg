package fr.leqg.minijeux.jeux.skywars;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Le calendrier d'une partie de Sky Wars (logique pure, testée) : les coffres se remplissent une fois, puis la bordure
 * rétrécit jusqu'autour de l'île du centre (pour qu'une partie ne traîne jamais), puis la partie finit au temps. Les
 * temps sont comptés depuis l'ouverture des cages (ms).
 */
public final class Calendrier {

    /** Ce qui arrive pendant la partie. */
    public enum Sorte {
        REMPLISSAGE("Remplissage des coffres", "Remplissage dans"),
        BORDURE("La bordure rétrécit", "Bordure dans"),
        FIN("Fin de la partie", "Fin dans");

        private final String nom;
        private final String court;

        Sorte(String nom, String court) {
            this.nom = nom;
            this.court = court;
        }

        /** « Remplissage des coffres ». */
        public String nom() {
            return nom;
        }

        /** Pour le tableau (« Remplissage dans »). */
        public String court() {
            return court;
        }
    }

    /** Un événement et son heure (ms depuis le départ). */
    public record Etape(Sorte sorte, long aMs) {
    }

    private final long remplissageMs;
    private final long bordureMs;
    private final long bordureFinMs;
    private final long dureeMs;
    private final List<Etape> etapes;

    /**
     * @param remplissageMs quand les coffres se remplissent (0 : jamais)
     * @param bordureMs     quand la bordure commence à rétrécir (0 : jamais)
     * @param bordureDureeMs le temps qu'elle met à rétrécir
     * @param dureeMs       durée de la partie (au moins une minute)
     */
    public Calendrier(long remplissageMs, long bordureMs, long bordureDureeMs, long dureeMs) {
        this.dureeMs = Math.max(60_000, dureeMs);
        this.remplissageMs = remplissageMs > 0 && remplissageMs < this.dureeMs ? remplissageMs : 0;
        this.bordureMs = bordureMs > 0 && bordureMs < this.dureeMs ? bordureMs : 0;
        // elle a toujours fini de rétrécir avant la fin (au moins 30 s autour du centre si possible)
        long fin = this.bordureMs + Math.max(10_000, bordureDureeMs);
        this.bordureFinMs = this.bordureMs == 0 ? 0 : Math.min(fin, Math.max(this.bordureMs + 10_000, this.dureeMs - 30_000));
        List<Etape> e = new ArrayList<>();
        if (this.remplissageMs > 0) {
            e.add(new Etape(Sorte.REMPLISSAGE, this.remplissageMs));
        }
        if (this.bordureMs > 0) {
            e.add(new Etape(Sorte.BORDURE, this.bordureMs));
        }
        e.add(new Etape(Sorte.FIN, this.dureeMs));
        e.sort(java.util.Comparator.comparingLong(Etape::aMs));
        this.etapes = List.copyOf(e);
    }

    /** Le même calendrier sans la bordure (un entraînement : seul, on n'a pas à rejoindre le centre). */
    public Calendrier sansBordure() {
        return new Calendrier(remplissageMs, 0, 0, dureeMs);
    }

    public List<Etape> etapes() {
        return etapes;
    }

    public long dureeMs() {
        return dureeMs;
    }

    public long remplissageMs() {
        return remplissageMs;
    }

    public long bordureMs() {
        return bordureMs;
    }

    public long bordureFinMs() {
        return bordureFinMs;
    }

    /** Le prochain événement après {@code joueMs} (null : plus rien, la partie se termine). */
    public @Nullable Etape prochaine(long joueMs) {
        for (Etape e : etapes) {
            if (e.aMs() > joueMs) {
                return e;
            }
        }
        return null;
    }

    /** L'événement d'avant (ou au moment de) {@code joueMs} (null : aucun encore). */
    public @Nullable Etape precedente(long joueMs) {
        Etape out = null;
        for (Etape e : etapes) {
            if (e.aMs() <= joueMs) {
                out = e;
            }
        }
        return out;
    }

    /** La bordure rétrécit-elle en ce moment ? */
    public boolean bordureEnMouvement(long joueMs) {
        return bordureMs > 0 && joueMs >= bordureMs && joueMs < bordureFinMs;
    }

    /**
     * La taille de la bordure (côté du carré) à ce moment : {@code depart} avant qu'elle bouge, {@code arrivee} une fois
     * arrivée, entre les deux pendant qu'elle rétrécit (en ligne droite).
     */
    public double tailleBordure(long joueMs, double depart, double arrivee) {
        if (bordureMs == 0 || joueMs <= bordureMs) {
            return depart;
        }
        if (joueMs >= bordureFinMs) {
            return arrivee;
        }
        double t = (double) (joueMs - bordureMs) / (bordureFinMs - bordureMs);
        return depart + (arrivee - depart) * t;
    }

    /** « 1:05 ». */
    public static String minutes(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}
