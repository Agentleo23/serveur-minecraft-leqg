package fr.leqg.minijeux.jeux.bedwars;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Qui joue encore au BedWars (logique pure, testée avec une horloge factice) : chaque joueur est en jeu, en attente de
 * réapparition (quelques secondes, tant que le lit de son équipe tient) ou éliminé (mort sans lit : élimination
 * finale, ou parti). Une équipe est en vie tant qu'un de ses joueurs n'est pas éliminé ; la dernière en vie gagne.
 */
public final class Vies {

    public enum Etat { EN_JEU, EN_ATTENTE, ELIMINE }

    /** Ce qui arrive à un joueur qui meurt. */
    public sealed interface Issue permits Reapparition, Finale, Rien {
    }

    /** Il réapparaîtra à ce moment (ms). */
    public record Reapparition(long a) implements Issue {
    }

    /** Plus de lit : éliminé pour de bon. */
    public record Finale() implements Issue {
    }

    /** Il n'était pas en jeu (déjà en attente ou éliminé) : rien. */
    public record Rien() implements Issue {
    }

    private static final class Joueur {
        final Equipe equipe;
        Etat etat = Etat.EN_JEU;
        long reapparition;
        int morts;
        int tues;
        int finales;
        int lits;

        Joueur(Equipe equipe) {
            this.equipe = equipe;
        }
    }

    private final Map<UUID, Joueur> joueurs = new LinkedHashMap<>();
    private final Set<Equipe> equipes = EnumSet.noneOf(Equipe.class);
    private final Map<Equipe, Boolean> lits = new EnumMap<>(Equipe.class);

    /** Les équipes de la partie (même vides : une équipe sans joueur est éliminée d'office). */
    public Vies(List<Equipe> equipes) {
        this.equipes.addAll(equipes);
        for (Equipe e : equipes) {
            lits.put(e, true);
        }
    }

    public void inscrire(UUID id, Equipe e) {
        if (!equipes.contains(e)) {
            throw new IllegalArgumentException("équipe hors de la partie : " + e);
        }
        joueurs.put(id, new Joueur(e));
    }

    public @Nullable Equipe equipe(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? null : j.equipe;
    }

    public @Nullable Etat etat(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? null : j.etat;
    }

    public boolean litIntact(Equipe e) {
        return lits.getOrDefault(e, false);
    }

    /**
     * Le lit de cette équipe est détruit.
     *
     * @return false s'il l'était déjà
     */
    public boolean detruireLit(Equipe e, @Nullable UUID parQui) {
        if (!litIntact(e)) {
            return false;
        }
        lits.put(e, false);
        Joueur j = parQui == null ? null : joueurs.get(parQui);
        if (j != null) {
            j.lits++;
        }
        return true;
    }

    /**
     * Un joueur meurt (coup mortel, vide). Avec un lit : il réapparaît dans {@code delaiMs} ; sans lit : éliminé.
     *
     * @param tueur celui qui l'a tué (compté), ou null
     */
    public Issue mourir(UUID id, @Nullable UUID tueur, long now, long delaiMs) {
        Joueur j = joueurs.get(id);
        if (j == null || j.etat != Etat.EN_JEU) {
            return new Rien();
        }
        j.morts++;
        Joueur k = tueur == null || tueur.equals(id) ? null : joueurs.get(tueur);
        if (k != null) {
            k.tues++;
        }
        if (litIntact(j.equipe)) {
            j.etat = Etat.EN_ATTENTE;
            j.reapparition = now + delaiMs;
            return new Reapparition(j.reapparition);
        }
        j.etat = Etat.ELIMINE;
        if (k != null) {
            k.finales++;
        }
        return new Finale();
    }

    /** Les joueurs dont l'attente est finie : ils repassent en jeu (à l'appelant de les remettre sur leur île). */
    public List<UUID> aReapparaitre(long now) {
        List<UUID> out = new ArrayList<>();
        for (Map.Entry<UUID, Joueur> e : joueurs.entrySet()) {
            Joueur j = e.getValue();
            if (j.etat == Etat.EN_ATTENTE && now >= j.reapparition) {
                j.etat = Etat.EN_JEU;
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** Secondes avant sa réapparition (arrondies au-dessus), -1 s'il n'attend pas. */
    public long secondesAvantReapparition(UUID id, long now) {
        Joueur j = joueurs.get(id);
        if (j == null || j.etat != Etat.EN_ATTENTE) {
            return -1;
        }
        return Math.max(0, (j.reapparition - now + 999) / 1000);
    }

    /** Le joueur part (abandon) : éliminé, sans compter de mort. */
    public void partir(UUID id) {
        Joueur j = joueurs.get(id);
        if (j != null) {
            j.etat = Etat.ELIMINE;
        }
    }

    /** Joueurs de l'équipe pas encore éliminés (en jeu ou en attente). */
    public int restants(Equipe e) {
        int n = 0;
        for (Joueur j : joueurs.values()) {
            if (j.equipe == e && j.etat != Etat.ELIMINE) {
                n++;
            }
        }
        return n;
    }

    public List<UUID> membres(Equipe e) {
        List<UUID> out = new ArrayList<>();
        joueurs.forEach((id, j) -> {
            if (j.equipe == e) {
                out.add(id);
            }
        });
        return out;
    }

    /** L'équipe joue encore : au moins un de ses joueurs n'est pas éliminé. */
    public boolean enVie(Equipe e) {
        return restants(e) > 0;
    }

    /** Les équipes encore en vie, dans l'ordre. */
    public List<Equipe> equipesEnVie() {
        List<Equipe> out = new ArrayList<>();
        for (Equipe e : Equipe.values()) {
            if (equipes.contains(e) && enVie(e)) {
                out.add(e);
            }
        }
        return out;
    }

    public List<Equipe> equipes() {
        List<Equipe> out = new ArrayList<>();
        for (Equipe e : Equipe.values()) {
            if (equipes.contains(e)) {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * La partie est-elle jouée ? Avec plusieurs équipes : quand il en reste une (ou aucune). Une partie à une seule
     * équipe (entraînement) ne se gagne pas : elle dure jusqu'au temps ou au départ du joueur.
     */
    public boolean jouee() {
        return equipes.size() > 1 && equipesEnVie().size() <= 1;
    }

    /** La dernière équipe en vie, ou null. */
    public @Nullable Equipe gagnante() {
        List<Equipe> alive = equipesEnVie();
        return equipes.size() > 1 && alive.size() == 1 ? alive.getFirst() : null;
    }

    /** Tous les lits sont détruits (mort subite, fin du calendrier) ; les équipes concernées. */
    public List<Equipe> detruireTousLesLits() {
        List<Equipe> out = new ArrayList<>();
        for (Equipe e : equipes()) {
            if (detruireLit(e, null)) {
                out.add(e);
            }
        }
        return out;
    }

    public int morts(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? 0 : j.morts;
    }

    public int tues(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? 0 : j.tues;
    }

    public int finales(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? 0 : j.finales;
    }

    public int litsCasses(UUID id) {
        Joueur j = joueurs.get(id);
        return j == null ? 0 : j.lits;
    }
}
