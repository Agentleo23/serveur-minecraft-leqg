package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Les chaînes de morts (§ 4.2, point 7) : chagrin des amoureux tout de suite, puis les décisions qui suivent une mort
 * (tir du Chasseur, successeur du Maire, choix du Bouc Émissaire), à prendre par les joueurs ({@link Attente}).
 * Logique pure.
 */
public final class Morts {

    private Morts() {
    }

    /**
     * Tue ces joueurs dans l'ordre et déroule le chagrin des amoureux. Les décisions qui en découlent sont ajoutées à
     * la partie, avec pour choix les vivants une fois toute la chaîne passée. Un joueur déjà mort est ignoré.
     *
     * @return les morts réellement appliquées, dans l'ordre (chagrin compris)
     */
    public static List<Mort> tuer(PartieLG p, List<Mort> morts, int jour) {
        Deque<Mort> file = new ArrayDeque<>(morts);
        List<Mort> faites = new ArrayList<>();
        List<Object[]> decisions = new ArrayList<>();
        while (!file.isEmpty()) {
            Mort m = file.poll();
            Habitant h = p.habitant(m.id());
            if (h == null || !h.vivant()) {
                continue;
            }
            boolean pouvoir = p.aSonPouvoir(h.id());
            h.mourir(m.cause(), jour);
            faites.add(m);
            boolean abandon = m.cause() == Cause.ABANDON;
            // l'Ancien tué par le village : les villageois perdent leurs pouvoirs
            if (h.role() == Role.ANCIEN && (m.cause() == Cause.VOTE || m.cause() == Cause.POISON
                    || m.cause() == Cause.TIR_CHASSEUR || m.cause() == Cause.BOUC)) {
                p.pouvoirsPerdus(true);
            }
            UUID aime = p.amoureuxDe(h.id());
            if (!abandon && aime != null && p.vivant(aime)) {
                file.add(new Mort(aime, Cause.CHAGRIN));
            }
            if (!abandon && pouvoir && h.role() == Role.CHASSEUR) {
                decisions.add(new Object[]{Attente.Type.CHASSEUR, h.id()});
            }
            if (!abandon && pouvoir && h.role() == Role.BOUC_EMISSAIRE) {
                decisions.add(new Object[]{Attente.Type.BOUC, h.id()});
            }
            if (h.id().equals(p.maire())) {
                p.maire(null);
                decisions.add(new Object[]{Attente.Type.SUCCESSEUR, h.id()});
            }
        }
        List<UUID> vivants = new ArrayList<>();
        for (Habitant v : p.vivants()) {
            vivants.add(v.id());
        }
        for (Object[] d : decisions) {
            if (!vivants.isEmpty()) {
                p.ajouterAttente((Attente.Type) d[0], (UUID) d[1], vivants);
            }
        }
        return faites;
    }

    /**
     * Applique la réponse d'un joueur à une décision (Chasseur ou successeur du Maire). Un choix qui n'est pas permis
     * ou plus vivant vaut « pas de réponse » ({@link #expirer}).
     *
     * @return les morts qui en découlent (tir du Chasseur et sa chaîne)
     */
    public static List<Mort> decider(PartieLG p, Attente a, @Nullable UUID choix, Random hasard, int jour) {
        if (!p.retirerAttente(a)) {
            return List.of();
        }
        boolean valable = choix != null && a.choix().contains(choix) && p.vivant(choix);
        return switch (a.type()) {
            case CHASSEUR -> valable ? tuer(p, List.of(new Mort(choix, Cause.TIR_CHASSEUR)), jour) : List.of();
            case SUCCESSEUR -> {
                p.maire(valable ? choix : auHasard(p, hasard));
                yield List.of();
            }
            case BOUC -> {
                p.votantsAutorises(valable ? Set.of(choix) : null);
                yield List.of();
            }
            case TRANCHE -> valable ? Vote.eliminer(p, choix, jour).morts() : List.of();
        };
    }

    /** Le Bouc Émissaire désigne ceux qui voteront le lendemain (vide = personne ne choisit, tout le monde vote). */
    public static void deciderBouc(PartieLG p, Attente a, Set<UUID> votants) {
        if (a.type() != Attente.Type.BOUC || !p.retirerAttente(a)) {
            return;
        }
        Set<UUID> ok = new java.util.LinkedHashSet<>();
        for (UUID id : votants) {
            if (a.choix().contains(id) && p.vivant(id)) {
                ok.add(id);
            }
        }
        p.votantsAutorises(ok.isEmpty() ? null : ok);
    }

    /**
     * Pas de réponse à temps : le Chasseur ne tire pas (plus juste qu'un tir au hasard), le successeur du Maire est
     * tiré au sort, le Bouc ne restreint pas le vote, l'égalité tranchée par le Maire passe au second tour (le
     * moteur le lance).
     */
    public static void expirer(PartieLG p, Attente a, Random hasard) {
        if (!p.retirerAttente(a)) {
            return;
        }
        if (a.type() == Attente.Type.SUCCESSEUR) {
            p.maire(auHasard(p, hasard));
        }
    }

    private static @Nullable UUID auHasard(PartieLG p, Random hasard) {
        List<Habitant> v = p.vivants();
        return v.isEmpty() ? null : v.get(hasard.nextInt(v.size())).id();
    }
}
