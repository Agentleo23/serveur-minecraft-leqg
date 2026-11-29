package fr.leqg.minijeux.jeu;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * La file d'attente d'un jeu, au salon (logique pure, testée avec une horloge factice) : dès que le minimum de
 * joueurs est atteint, un compte à rebours démarre ({@code delaiMs}, 30 s par défaut) ; quand la file est pleine, il
 * est raccourci ({@code delaiCompletMs}, 10 s) ; s'il ne reste plus assez de joueurs, il s'arrête. À zéro, la partie
 * est lancée avec les premiers arrivés (au plus le maximum), les autres attendent la suivante.
 */
public final class FileAttente {

    /** Ce qui vient de se passer (à annoncer aux joueurs de la file). */
    public sealed interface Evenement permits Debut, Raccourci, Annule, Lancement {
    }

    /** Le compte à rebours démarre. */
    public record Debut(long secondes) implements Evenement {
    }

    /** La file est pleine : le compte à rebours est raccourci. */
    public record Raccourci(long secondes) implements Evenement {
    }

    /** Plus assez de joueurs : compte à rebours arrêté. */
    public record Annule(int manque) implements Evenement {
    }

    /** C'est parti : ces joueurs quittent la file pour la partie. */
    public record Lancement(List<UUID> joueurs) implements Evenement {
    }

    private final int min;
    private final int max;
    private final long delaiMs;
    private final long delaiCompletMs;
    private final Set<UUID> joueurs = new LinkedHashSet<>();
    /** Fin du compte à rebours (ms), -1 sans compte à rebours. */
    private long fin = -1;
    private boolean raccourci;

    public FileAttente(int min, int max, long delaiMs, long delaiCompletMs) {
        if (min < 1 || max < min) {
            throw new IllegalArgumentException("min " + min + ", max " + max);
        }
        this.min = min;
        this.max = max;
        this.delaiMs = delaiMs;
        this.delaiCompletMs = delaiCompletMs;
    }

    public boolean ajouter(UUID id) {
        return joueurs.add(id);
    }

    public boolean retirer(UUID id) {
        return joueurs.remove(id);
    }

    public boolean contient(UUID id) {
        return joueurs.contains(id);
    }

    public int taille() {
        return joueurs.size();
    }

    public List<UUID> joueurs() {
        return List.copyOf(joueurs);
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public boolean enDecompte() {
        return fin >= 0;
    }

    /** Secondes avant le lancement (arrondies au-dessus), -1 sans compte à rebours. */
    public long secondes(long now) {
        return fin < 0 ? -1 : Math.max(0, (fin - now + 999) / 1000);
    }

    /** Fait avancer la file ; au plus un événement par appel. */
    public @Nullable Evenement tick(long now) {
        int n = joueurs.size();
        if (fin < 0) {
            if (n >= min) {
                raccourci = false;
                fin = now + (n >= max ? delaiCompletMs : delaiMs);
                raccourci = n >= max;
                return new Debut(secondes(now));
            }
            return null;
        }
        if (n < min) {
            fin = -1;
            raccourci = false;
            return new Annule(min - n);
        }
        if (n >= max && !raccourci) {
            raccourci = true;
            if (fin - now > delaiCompletMs) {
                fin = now + delaiCompletMs;
                return new Raccourci(secondes(now));
            }
        }
        if (now >= fin) {
            List<UUID> out = new ArrayList<>();
            for (UUID id : joueurs) {
                if (out.size() >= max) {
                    break;
                }
                out.add(id);
            }
            out.forEach(joueurs::remove);
            fin = -1;
            raccourci = false;
            return new Lancement(List.copyOf(out));
        }
        return null;
    }

    /** Arrête le compte à rebours et vide la file (jeu fermé, module arrêté). */
    public List<UUID> vider() {
        List<UUID> out = List.copyOf(joueurs);
        joueurs.clear();
        fin = -1;
        raccourci = false;
        return out;
    }
}
