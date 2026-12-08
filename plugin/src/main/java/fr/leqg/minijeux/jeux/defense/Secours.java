package fr.leqg.minijeux.jeux.defense;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les joueurs à terre (logique pure, testée) : un joueur à 0 point de vie ne meurt pas tout de suite, il tombe « à
 * terre ». Un copain debout qui reste à côté de lui assez longtemps le relève. Personne ne vient à temps : il est hors
 * jeu (spectateur) jusqu'à la fin de la vague.
 */
public final class Secours {

    public enum Etat { DEBOUT, A_TERRE, HORS_JEU }

    private static final class Fiche {
        Etat etat = Etat.DEBOUT;
        long depuis;
        long aide;
    }

    private final long aTerreMs;
    private final long releveMs;
    private final Map<UUID, Fiche> fiches = new HashMap<>();

    public Secours(long aTerreMs, long releveMs) {
        this.aTerreMs = Math.max(1000, aTerreMs);
        this.releveMs = Math.max(250, releveMs);
    }

    private Fiche fiche(UUID id) {
        return fiches.computeIfAbsent(id, k -> new Fiche());
    }

    public Etat etat(UUID id) {
        Fiche f = fiches.get(id);
        return f == null ? Etat.DEBOUT : f.etat;
    }

    public boolean debout(UUID id) {
        return etat(id) == Etat.DEBOUT;
    }

    public boolean aTerre(UUID id) {
        return etat(id) == Etat.A_TERRE;
    }

    /** Il tombe à terre (s'il était debout). */
    public boolean tomber(UUID id, long now) {
        Fiche f = fiche(id);
        if (f.etat != Etat.DEBOUT) {
            return false;
        }
        f.etat = Etat.A_TERRE;
        f.depuis = now;
        f.aide = 0;
        return true;
    }

    /** Millisecondes avant qu'il soit hors jeu (s'il est à terre). */
    public long resteMs(UUID id, long now) {
        Fiche f = fiches.get(id);
        return f == null || f.etat != Etat.A_TERRE ? 0 : Math.max(0, f.depuis + aTerreMs - now);
    }

    /** L'avancée du relevage, de 0 à 1. */
    public float progres(UUID id) {
        Fiche f = fiches.get(id);
        return f == null || f.etat != Etat.A_TERRE ? 0f : Math.min(1f, (float) f.aide / releveMs);
    }

    /**
     * Un instant passe pour un joueur à terre : un copain est à côté (le relevage avance) ou non (il retombe à zéro).
     *
     * @return true s'il vient d'être relevé
     */
    public boolean aider(UUID id, boolean copainACote, long dtMs) {
        Fiche f = fiches.get(id);
        if (f == null || f.etat != Etat.A_TERRE) {
            return false;
        }
        if (!copainACote) {
            f.aide = 0;
            return false;
        }
        f.aide += Math.max(0, dtMs);
        if (f.aide >= releveMs) {
            f.etat = Etat.DEBOUT;
            f.aide = 0;
            return true;
        }
        return false;
    }

    /** Ceux qui viennent de passer hors jeu (personne ne les a relevés à temps). */
    public List<UUID> horsJeu(long now) {
        return horsJeu(now, id -> false);
    }

    /**
     * Comme {@link #horsJeu(long)}, mais ceux pour qui {@code seRelevent} est vrai (une trousse ou le relevé tout seul
     * va les remettre debout) attendent : ils ne sortent pas avant.
     */
    public List<UUID> horsJeu(long now, java.util.function.Predicate<UUID> seRelevent) {
        List<UUID> out = new ArrayList<>();
        for (Map.Entry<UUID, Fiche> e : fiches.entrySet()) {
            Fiche f = e.getValue();
            if (f.etat == Etat.A_TERRE && now >= f.depuis + aTerreMs && !seRelevent.test(e.getKey())) {
                f.etat = Etat.HORS_JEU;
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** Debout tout de suite (trousse de secours, fin de la vague, retour d'un hors-jeu). */
    public void relever(UUID id) {
        Fiche f = fiches.get(id);
        if (f != null) {
            f.etat = Etat.DEBOUT;
            f.aide = 0;
        }
    }

    /** Hors jeu tout de suite. */
    public void sortir(UUID id) {
        fiche(id).etat = Etat.HORS_JEU;
    }

    public void oublier(UUID id) {
        fiches.remove(id);
    }

    /** Ceux qui ne sont pas debout (à terre ou hors jeu). */
    public List<UUID> pasDebout() {
        List<UUID> out = new ArrayList<>();
        for (Map.Entry<UUID, Fiche> e : fiches.entrySet()) {
            if (e.getValue().etat != Etat.DEBOUT) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** Combien de ces joueurs sont debout. */
    public int debout(Collection<UUID> presents) {
        int n = 0;
        for (UUID id : presents) {
            if (debout(id)) {
                n++;
            }
        }
        return n;
    }
}
