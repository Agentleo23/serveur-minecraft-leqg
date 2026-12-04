package fr.leqg.minijeux.jeux.meurtre;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * L'état d'une partie de Meurtre au QG (logique pure, testée) : qui a quel rôle, qui est en vie, qui tient un arc,
 * l'or de chacun, qui a tué qui, et quand la partie est finie. Les règles sont celles du « Murder Mystery » classique :
 * <ul>
 *   <li>le meurtrier tue d'un coup d'épée (au corps à corps ou en la lançant) ;</li>
 *   <li>une flèche tue d'un coup ; qui tue le meurtrier est le héros ; un innocent qui tue un innocent meurt aussi ;</li>
 *   <li>quand celui qui tient l'arc du détective meurt, l'arc tombe au sol : un innocent peut le ramasser ;</li>
 *   <li>un innocent qui ramasse assez d'or gagne un arc (qui disparaît s'il meurt) ;</li>
 *   <li>les innocents gagnent si tous les meurtriers sont morts (ou partis), ou si le temps est écoulé ; le meurtrier
 *       gagne quand il ne reste plus d'innocent.</li>
 * </ul>
 */
public final class Enquete {

    /** L'arc que tient un joueur. */
    public enum Arc {
        /** L'arc du détective : il tombe au sol quand celui qui le tient meurt. */
        DETECTIVE,
        /** Un arc gagné avec l'or : il disparaît avec celui qui le tient. */
        OR
    }

    /** Une arme qui tue. */
    public enum Arme {
        EPEE("d'un coup d'épée"), EPEE_LANCEE("d'une épée lancée"), ARC("d'une flèche");

        private final String texte;

        Arme(String texte) {
            this.texte = texte;
        }

        /** « d'un coup d'épée ». */
        public String texte() {
            return texte;
        }
    }

    /** Qui a tué qui (pour le dénouement). {@code bavure} : un innocent tué par un innocent, ou le tireur qui en meurt. */
    public record Meurtre(UUID tueur, UUID victime, Arme arme, boolean bavure, long quand) {
    }

    /**
     * Ce qu'a donné un coup.
     *
     * @param morts     ceux qui meurent (la victime, et le tireur après une bavure)
     * @param arcTombe  celui dont l'arc du détective tombe au sol (à l'endroit où il est mort), ou null
     * @param heros     le héros qui vient de tuer un meurtrier, ou null
     * @param bavure    un innocent a tué un innocent
     */
    public record Coup(List<UUID> morts, @Nullable UUID arcTombe, @Nullable UUID heros, boolean bavure) {

        public static final Coup RIEN = new Coup(List.of(), null, null, false);

        public boolean rien() {
            return morts.isEmpty();
        }
    }

    /** Ce qu'a donné un lingot ramassé : l'or de ce joueur ensuite, et s'il vient de gagner un arc. */
    public record Lingot(int or, boolean arcGagne) {
    }

    /** Qui gagne. */
    public enum Victoire { AUCUNE, INNOCENTS, MEURTRIER }

    /** Pourquoi la partie finit. */
    public enum Raison {
        /** Pas finie. */
        AUCUNE,
        /** Tous les meurtriers ont été tués. */
        MEURTRIER_TUE,
        /** Le dernier meurtrier est parti. */
        MEURTRIER_PARTI,
        /** Plus un seul innocent en vie. */
        PLUS_D_INNOCENT,
        /** Le temps est écoulé : les innocents ont tenu. */
        TEMPS,
        /** Entraînement seul : fini au temps. */
        ENTRAINEMENT
    }

    private final Map<UUID, String> noms = new LinkedHashMap<>();
    private final Map<UUID, Role> roles = new LinkedHashMap<>();
    private final Set<UUID> vivants = new HashSet<>();
    private final Set<UUID> partis = new HashSet<>();
    private final Map<UUID, Arc> arcs = new HashMap<>();
    private final Map<UUID, Integer> or = new HashMap<>();
    private final Map<UUID, Integer> orTotal = new HashMap<>();
    private final List<Meurtre> journal = new ArrayList<>();
    private final List<UUID> heros = new ArrayList<>();
    private final int orPourArc;
    private final boolean solo;
    /** L'arc du détective est au sol (personne ne le tient). */
    private boolean arcAuSol;
    /** Les armes ont été distribuées. */
    private boolean armee;
    private Raison raison = Raison.AUCUNE;

    /**
     * Distribue les rôles (d'après la graine : même graine, mêmes rôles).
     *
     * @param joueurs        les joueurs qui partent (identifiant → pseudo), dans l'ordre
     * @param deuxMeurtriers deux meurtriers (s'il y a au moins 4 joueurs)
     * @param orPourArc      lingots pour un arc
     */
    public Enquete(Map<UUID, String> joueurs, long graine, boolean deuxMeurtriers, int orPourArc) {
        this.orPourArc = Math.max(1, orPourArc);
        noms.putAll(joueurs);
        List<UUID> ordre = new ArrayList<>(joueurs.keySet());
        Collections.shuffle(ordre, new java.util.Random(new SplittableRandom(graine ^ 0x4D55524445524CL).nextLong()));
        this.solo = ordre.size() == 1;
        for (int i = 0; i < ordre.size(); i++) {
            UUID id = ordre.get(i);
            Role r;
            if (solo) {
                r = Role.DETECTIVE; // entraînement : on court, on ramasse l'or, on tire
            } else if (i == 0 || (i == 2 && deuxMeurtriers && ordre.size() >= 4)) {
                r = Role.MEURTRIER;
            } else if (i == 1) {
                r = Role.DETECTIVE;
            } else {
                r = Role.INNOCENT;
            }
            roles.put(id, r);
            vivants.add(id);
            or.put(id, 0);
            orTotal.put(id, 0);
        }
        // l'ordre d'affichage reste celui des joueurs (pas celui du tirage, qui trahirait les rôles)
        Map<UUID, Role> ranges = new LinkedHashMap<>();
        for (UUID id : joueurs.keySet()) {
            ranges.put(id, roles.get(id));
        }
        roles.clear();
        roles.putAll(ranges);
    }

    // ════════════════════════════════════════════════════════════
    //  Lire
    // ════════════════════════════════════════════════════════════

    public boolean solo() {
        return solo;
    }

    public @Nullable Role role(UUID id) {
        return roles.get(id);
    }

    public String nom(UUID id) {
        return noms.getOrDefault(id, "?");
    }

    public Map<UUID, Role> roles() {
        return Collections.unmodifiableMap(roles);
    }

    public boolean vivant(UUID id) {
        return vivants.contains(id);
    }

    public boolean parti(UUID id) {
        return partis.contains(id);
    }

    public boolean meurtrier(UUID id) {
        return roles.get(id) == Role.MEURTRIER;
    }

    public List<UUID> meurtriers() {
        return roles.entrySet().stream().filter(e -> e.getValue() == Role.MEURTRIER).map(Map.Entry::getKey).toList();
    }

    public int meurtriersVivants() {
        return (int) vivants.stream().filter(this::meurtrier).count();
    }

    /** Innocents en vie (détective compris). */
    public int innocentsVivants() {
        return (int) vivants.stream().filter(id -> !meurtrier(id)).count();
    }

    public List<UUID> innocentsEnVie() {
        return roles.keySet().stream().filter(id -> vivants.contains(id) && !meurtrier(id)).toList();
    }

    public @Nullable Arc arc(UUID id) {
        return vivants.contains(id) ? arcs.get(id) : null;
    }

    /** Celui qui tient l'arc du détective, ou null (au sol, ou disparu). */
    public @Nullable UUID porteurArcDetective() {
        for (Map.Entry<UUID, Arc> e : arcs.entrySet()) {
            if (e.getValue() == Arc.DETECTIVE && vivants.contains(e.getKey())) {
                return e.getKey();
            }
        }
        return null;
    }

    public boolean arcAuSol() {
        return arcAuSol;
    }

    public int or(UUID id) {
        return or.getOrDefault(id, 0);
    }

    /** Or ramassé pendant toute la partie (stats). */
    public int orTotal(UUID id) {
        return orTotal.getOrDefault(id, 0);
    }

    public int orPourArc() {
        return orPourArc;
    }

    public List<Meurtre> journal() {
        return Collections.unmodifiableList(journal);
    }

    /** Ceux qui ont tué un meurtrier. */
    public List<UUID> heros() {
        return Collections.unmodifiableList(heros);
    }

    /** Meurtres d'un meurtrier (innocents tués). */
    public int meurtres(UUID id) {
        return (int) journal.stream().filter(m -> m.tueur().equals(id) && meurtrier(id)).count();
    }

    public Raison raison() {
        return raison;
    }

    // ════════════════════════════════════════════════════════════
    //  Les armes
    // ════════════════════════════════════════════════════════════

    /** Les armes sont distribuées : le détective prend son arc. */
    public void armer() {
        armee = true;
        for (Map.Entry<UUID, Role> e : roles.entrySet()) {
            if (e.getValue() == Role.DETECTIVE && vivants.contains(e.getKey()) && !arcs.containsKey(e.getKey())) {
                arcs.put(e.getKey(), Arc.DETECTIVE);
            }
        }
    }

    /**
     * Le meurtrier frappe (ou touche avec son épée lancée) : la cible meurt. Rien si le coup n'est pas permis (pas un
     * meurtrier, cible morte, un autre meurtrier, partie finie).
     */
    public Coup poignarder(UUID meurtrier, UUID cible, Arme arme, long quand) {
        if (finie() || !meurtrier(meurtrier) || !vivants.contains(meurtrier) || !vivants.contains(cible)
                || meurtrier(cible) || meurtrier.equals(cible)) {
            return Coup.RIEN;
        }
        journal.add(new Meurtre(meurtrier, cible, arme, false, quand));
        UUID tombe = mourir(cible);
        return new Coup(List.of(cible), tombe, null, false);
    }

    /**
     * Une flèche touche : la cible meurt. Si c'était un meurtrier, le tireur est un héros ; sinon c'est une bavure, et le
     * tireur (innocent) meurt aussi. Rien si le tir n'est pas permis (tireur sans arc, ou mort, cible morte).
     */
    public Coup tirer(UUID tireur, UUID cible, long quand) {
        if (finie() || !vivants.contains(tireur) || !vivants.contains(cible) || tireur.equals(cible)
                || !arcs.containsKey(tireur) || meurtrier(tireur)) {
            return Coup.RIEN;
        }
        if (meurtrier(cible)) {
            journal.add(new Meurtre(tireur, cible, Arme.ARC, false, quand));
            UUID tombe = mourir(cible);
            heros.add(tireur);
            return new Coup(List.of(cible), tombe, tireur, false);
        }
        journal.add(new Meurtre(tireur, cible, Arme.ARC, true, quand));
        UUID tombe1 = mourir(cible);
        UUID tombe2 = mourir(tireur);
        return new Coup(List.of(cible, tireur), tombe1 != null ? tombe1 : tombe2, null, true);
    }

    /**
     * Un joueur meurt autrement (sous la carte, /kill…) : comme tué, sans tueur.
     *
     * @return celui dont l'arc du détective tombe, ou null
     */
    public @Nullable UUID mortSansTueur(UUID id) {
        if (!vivants.contains(id)) {
            return null;
        }
        return mourir(id);
    }

    /**
     * Un joueur quitte la partie (déconnexion, /survie…) : il compte comme mort.
     *
     * @return celui dont l'arc du détective tombe (lui), ou null
     */
    public @Nullable UUID partir(UUID id) {
        if (!roles.containsKey(id) || partis.contains(id)) {
            return null;
        }
        partis.add(id);
        if (!vivants.contains(id)) {
            return null;
        }
        // la fin (et sa raison) est décidée par juger : avec deux meurtriers, si l'un a été abattu par un héros et que
        // l'autre part, ce n'est pas « les meurtriers ont quitté la partie », c'est le héros qu'on annonce
        return mourir(id);
    }

    private @Nullable UUID mourir(UUID id) {
        vivants.remove(id);
        Arc a = arcs.remove(id);
        if (a == Arc.DETECTIVE || (!armee && roles.get(id) == Role.DETECTIVE && !solo)) {
            // l'arc du détective tombe là où il est mort ; s'il meurt (ou part) avant d'avoir reçu son arc, l'arc tombe
            // quand même : sans lui, la partie n'aurait plus d'arc du détective
            arcAuSol = true;
            return id;
        }
        return null;
    }

    /** Un joueur ramasse l'arc du détective tombé au sol : seulement un innocent en vie qui n'a pas déjà d'arc. */
    public boolean peutRamasserArc(UUID id) {
        return arcAuSol && !finie() && vivants.contains(id) && !meurtrier(id) && !arcs.containsKey(id);
    }

    public boolean ramasserArc(UUID id) {
        if (!peutRamasserArc(id)) {
            return false;
        }
        arcAuSol = false;
        arcs.put(id, Arc.DETECTIVE);
        return true;
    }

    /**
     * Un joueur en vie ramasse un lingot. Un innocent sans arc en gagne un dès qu'il a assez d'or (l'or est dépensé).
     * Le meurtrier en ramasse aussi (pour faire comme les autres), sans rien gagner.
     */
    public Lingot ramasserOr(UUID id) {
        if (!vivants.contains(id) || finie()) {
            return new Lingot(or(id), false);
        }
        int n = or(id) + 1;
        orTotal.merge(id, 1, Integer::sum);
        boolean arc = false;
        if (!meurtrier(id) && !arcs.containsKey(id) && n >= orPourArc) {
            n -= orPourArc;
            arcs.put(id, Arc.OR);
            arc = true;
        }
        or.put(id, n);
        return new Lingot(n, arc);
    }

    // ════════════════════════════════════════════════════════════
    //  La fin
    // ════════════════════════════════════════════════════════════

    public boolean finie() {
        return raison != Raison.AUCUNE;
    }

    /**
     * Regarde si la partie est finie (et pourquoi), et le retient.
     *
     * @param tempsEcoule la minuterie est arrivée à zéro
     */
    public Victoire juger(boolean tempsEcoule) {
        if (raison == Raison.AUCUNE) {
            if (solo) {
                if (tempsEcoule || vivants.isEmpty()) {
                    raison = Raison.ENTRAINEMENT;
                }
            } else if (meurtriersVivants() == 0) {
                raison = meurtriers().stream().allMatch(partis::contains) && heros.isEmpty()
                        ? Raison.MEURTRIER_PARTI : Raison.MEURTRIER_TUE;
            } else if (innocentsVivants() == 0) {
                raison = Raison.PLUS_D_INNOCENT;
            } else if (tempsEcoule) {
                raison = Raison.TEMPS;
            }
        }
        return victoire();
    }

    public Victoire victoire() {
        return switch (raison) {
            case AUCUNE, ENTRAINEMENT -> Victoire.AUCUNE;
            case MEURTRIER_TUE, MEURTRIER_PARTI, TEMPS -> Victoire.INNOCENTS;
            case PLUS_D_INNOCENT -> Victoire.MEURTRIER;
        };
    }

    /**
     * Les gagnants (pseudos) : tout le camp gagnant, morts compris (ils ont joué pour leur camp), mais pas ceux qui sont
     * partis.
     */
    public List<String> gagnants() {
        Victoire v = victoire();
        if (v == Victoire.AUCUNE) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Map.Entry<UUID, Role> e : roles.entrySet()) {
            boolean camp = v == Victoire.MEURTRIER ? e.getValue() == Role.MEURTRIER : e.getValue().innocent();
            if (camp && !partis.contains(e.getKey())) {
                out.add(noms.get(e.getKey()));
            }
        }
        return out;
    }

    /** A-t-il gagné ? */
    public boolean gagne(UUID id) {
        Victoire v = victoire();
        Role r = roles.get(id);
        if (r == null || partis.contains(id) || v == Victoire.AUCUNE) {
            return false;
        }
        return v == Victoire.MEURTRIER ? r == Role.MEURTRIER : r.innocent();
    }

    /** « Le meurtrier », « Les meurtriers » (selon leur nombre). */
    public String leMeurtrier() {
        return meurtriers().size() > 1 ? "Les meurtriers" : "Le meurtrier";
    }

    /** La phrase de la victoire (titre de fin). */
    public String phraseVictoire() {
        return switch (raison) {
            case MEURTRIER_TUE -> "Les innocents gagnent !";
            case MEURTRIER_PARTI -> "Les innocents gagnent !";
            case TEMPS -> "Les innocents ont tenu !";
            case PLUS_D_INNOCENT -> meurtriers().size() > 1 ? "Les meurtriers gagnent !" : "Le meurtrier gagne !";
            case ENTRAINEMENT -> "Entraînement terminé";
            case AUCUNE -> "";
        };
    }

    /**
     * Le sous-titre du titre de fin (MiniMessage, court : il ne déborde pas sur le tableau) : le héros, ou « Ils ont tenu
     * jusqu'au bout », ou le nom du meurtrier qui gagne.
     */
    public String sousTitreFin() {
        String ms = fr.leqg.minijeux.jeu.Classement.liste(meurtriers().stream().map(this::nom).toList());
        return switch (raison) {
            case MEURTRIER_TUE -> {
                List<String> h = heros.stream().map(this::nom).distinct().toList();
                yield h.isEmpty() ? "<white>" + echapper(ms) + (meurtriers().size() > 1 ? " sont hors d'état de nuire"
                        : " est hors d'état de nuire")
                        : "<yellow>Héros : <white>"
                        + echapper(fr.leqg.minijeux.jeu.Classement.liste(h));
            }
            case MEURTRIER_PARTI -> "<white>" + echapper(ms) + (meurtriers().size() > 1 ? " ont quitté la partie"
                    : " a quitté la partie");
            case TEMPS -> "<white>Ils ont tenu jusqu'au bout";
            case PLUS_D_INNOCENT -> "<white>" + (meurtriers().size() > 1 ? "C'étaient " : "C'était ") + echapper(ms);
            case ENTRAINEMENT, AUCUNE -> "";
        };
    }

    private static String echapper(String s) {
        return s.replace("<", "\\<");
    }

    /** Une phrase qui explique la fin (sous-titre, chat). */
    public String explication() {
        return switch (raison) {
            case MEURTRIER_TUE -> {
                List<String> h = heros.stream().map(this::nom).distinct().toList();
                yield h.isEmpty() ? leMeurtrier() + " est hors d'état de nuire."
                        : (h.size() == 1 ? h.getFirst() + " est le héros" : fr.leqg.minijeux.jeu.Classement.liste(h)
                        + " sont les héros") + " : " + (meurtriers().size() > 1 ? "les meurtriers sont" : "le meurtrier est")
                        + " hors d'état de nuire.";
            }
            case MEURTRIER_PARTI -> leMeurtrier() + (meurtriers().size() > 1 ? " ont quitté" : " a quitté")
                    + " la partie.";
            case TEMPS -> "Le temps est écoulé : " + fr.leqg.core.TextUtil.count(innocentsVivants(),
                    "innocent a survécu", "innocents ont survécu") + ".";
            case PLUS_D_INNOCENT -> "Plus un seul innocent en vie.";
            case ENTRAINEMENT -> "Fin de l'entraînement.";
            case AUCUNE -> "";
        };
    }
}
