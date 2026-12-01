package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Le vote du village (§ 5.6) et l'élection du Maire (§ 5.5). Logique pure.
 *
 * <p>Ne votent que les vivants présents à la mairie quand le vote se clôt, qui ont encore le droit de vote (l'Idiot
 * gracié ne l'a plus) et, le lendemain de la mort du Bouc Émissaire, seulement ceux qu'il a choisis. La voix du Maire
 * compte double. Le blanc est permis : s'il arrive en tête (même à égalité), personne n'est éliminé.</p>
 */
public final class Vote {

    /** Le vote blanc. */
    public static final UUID BLANC = new UUID(0L, 0L);

    private Vote() {
    }

    public enum Issue {
        /** Un joueur a le plus de voix. */
        ELIMINE,
        /** Personne : aucun vote, ou le blanc en tête. */
        PERSONNE,
        /** Plusieurs joueurs à égalité en tête. */
        EGALITE
    }

    /**
     * @param elimine le joueur en tête (ELIMINE)
     * @param exaequo les joueurs à égalité (EGALITE)
     * @param voix    les voix de chaque joueur désigné (poids compris)
     * @param blancs  les voix blanches (poids compris)
     */
    public record Resultat(Issue issue, @Nullable UUID elimine, List<UUID> exaequo, Map<UUID, Integer> voix,
                           int blancs) {
    }

    /** Ce qui suit une égalité. */
    public enum Suite {
        /** Le Bouc Émissaire meurt à la place. */
        BOUC,
        /** Le Maire tranche (décision {@link Attente.Type#TRANCHE}). */
        MAIRE,
        /** Second tour de 30 s entre les ex aequo. */
        SECOND_TOUR,
        /** L'égalité reste : personne n'est éliminé. */
        PERSONNE
    }

    /** Ce votant peut-il voter maintenant ? */
    public static boolean peutVoter(PartieLG p, UUID votant, Collection<UUID> presents) {
        Habitant h = p.habitant(votant);
        if (h == null || !h.peutVoter() || !presents.contains(votant)) {
            return false;
        }
        Set<UUID> autorises = p.votantsAutorises();
        return autorises == null || autorises.contains(votant);
    }

    /** Poids d'une voix : 2 pour le Maire (si la partie a un Maire), sinon 1. */
    public static int poids(PartieLG p, UUID votant) {
        return p.options().maire() && votant.equals(p.maire()) ? 2 : 1;
    }

    /**
     * Compte les voix.
     *
     * @param votes     votant → cible ({@link #BLANC} pour un blanc)
     * @param presents  les joueurs dans la zone de la mairie à la clôture
     * @param candidats si non null, seules ces cibles comptent (second tour entre les ex aequo)
     */
    public static Resultat compter(PartieLG p, Map<UUID, UUID> votes, Collection<UUID> presents,
                                   @Nullable Collection<UUID> candidats) {
        Map<UUID, Integer> voix = new LinkedHashMap<>();
        int blancs = 0;
        for (Map.Entry<UUID, UUID> v : votes.entrySet()) {
            if (!peutVoter(p, v.getKey(), presents) || v.getValue() == null) {
                continue;
            }
            int w = poids(p, v.getKey());
            UUID cible = v.getValue();
            if (BLANC.equals(cible)) {
                blancs += w;
            } else if (p.vivant(cible) && (candidats == null || candidats.contains(cible))) {
                voix.merge(cible, w, Integer::sum);
            }
        }
        int max = 0;
        for (int n : voix.values()) {
            max = Math.max(max, n);
        }
        if (max == 0 || blancs >= max) {
            return new Resultat(Issue.PERSONNE, null, List.of(), voix, blancs);
        }
        List<UUID> tete = new ArrayList<>();
        for (Map.Entry<UUID, Integer> e : voix.entrySet()) {
            if (e.getValue() == max) {
                tete.add(e.getKey());
            }
        }
        return tete.size() == 1 ? new Resultat(Issue.ELIMINE, tete.getFirst(), List.of(), voix, blancs)
                : new Resultat(Issue.EGALITE, null, List.copyOf(tete), voix, blancs);
    }

    /**
     * Ce qui suit une égalité, dans l'ordre du § 5.6 : le Bouc Émissaire vivant meurt ; sinon le Maire vivant
     * tranche ; sinon second tour ; après un second tour (ou un Maire qui n'a pas tranché), personne.
     */
    public static Suite apresEgalite(PartieLG p, boolean secondTourFait, boolean maireAPasse) {
        if (!p.avecRole(Role.BOUC_EMISSAIRE).stream().filter(Habitant::vivant).toList().isEmpty()) {
            return Suite.BOUC;
        }
        if (!secondTourFait && !maireAPasse && p.options().maire() && p.vivant(p.maire())) {
            return Suite.MAIRE;
        }
        return secondTourFait ? Suite.PERSONNE : Suite.SECOND_TOUR;
    }

    /** Le Bouc Émissaire vivant meurt à la place des ex aequo. */
    public static List<Mort> sacrifierBouc(PartieLG p, int jour) {
        for (Habitant h : p.avecRole(Role.BOUC_EMISSAIRE)) {
            if (h.vivant()) {
                return Morts.tuer(p, List.of(new Mort(h.id(), Cause.BOUC)), jour);
            }
        }
        return List.of();
    }

    /**
     * @param gracie l'Idiot du Village a été gracié (carte retournée, il ne vote plus, personne ne meurt)
     * @param morts  les morts (le condamné et sa chaîne)
     */
    public record Elimination(boolean gracie, List<Mort> morts) {
    }

    /** Élimine le condamné : l'Idiot du Village (avec son pouvoir) est gracié une fois, les autres meurent. */
    public static Elimination eliminer(PartieLG p, UUID condamne, int jour) {
        Habitant h = p.habitant(condamne);
        if (h == null || !h.vivant()) {
            return new Elimination(false, List.of());
        }
        if (h.role() == Role.IDIOT && !h.gracie() && p.aSonPouvoir(condamne)) {
            h.gracier();
            if (condamne.equals(p.maire())) {
                p.maire(null); // il perd sa fonction de Maire : il désigne son successeur
                List<UUID> vivants = new ArrayList<>();
                for (Habitant v : p.vivants()) {
                    if (!v.id().equals(condamne)) {
                        vivants.add(v.id());
                    }
                }
                if (!vivants.isEmpty()) {
                    p.ajouterAttente(Attente.Type.SUCCESSEUR, condamne, vivants);
                }
            }
            return new Elimination(true, List.of());
        }
        return new Elimination(false, Morts.tuer(p, List.of(new Mort(condamne, Cause.VOTE)), jour));
    }

    /**
     * Élection du Maire (jour 1) : majorité relative des vivants présents, blancs ignorés, égalité tirée au sort ;
     * sans aucune voix, tirage au sort parmi les présents vivants (ou tous les vivants). Le Maire est enregistré.
     */
    public static @Nullable UUID elireMaire(PartieLG p, Map<UUID, UUID> votes, Collection<UUID> presents,
                                            Random hasard) {
        Map<UUID, Integer> voix = new LinkedHashMap<>();
        for (Map.Entry<UUID, UUID> v : votes.entrySet()) {
            Habitant h = p.habitant(v.getKey());
            if (h == null || !h.peutVoter() || !presents.contains(v.getKey()) || v.getValue() == null
                    || BLANC.equals(v.getValue()) || !p.vivant(v.getValue())) {
                continue;
            }
            voix.merge(v.getValue(), 1, Integer::sum);
        }
        List<UUID> tete = new ArrayList<>();
        int max = 0;
        for (Map.Entry<UUID, Integer> e : voix.entrySet()) {
            if (e.getValue() > max) {
                max = e.getValue();
                tete.clear();
            }
            if (e.getValue() == max) {
                tete.add(e.getKey());
            }
        }
        if (tete.isEmpty()) {
            for (UUID id : presents) {
                if (p.vivant(id)) {
                    tete.add(id);
                }
            }
        }
        if (tete.isEmpty()) {
            for (Habitant h : p.vivants()) {
                tete.add(h.id());
            }
        }
        UUID maire = tete.isEmpty() ? null : tete.get(hasard.nextInt(tete.size()));
        p.maire(maire);
        return maire;
    }
}
