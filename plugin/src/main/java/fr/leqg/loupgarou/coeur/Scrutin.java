package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Un vote ouvert à la mairie (§ 5.5 et § 5.6) : l'élection du Maire (jour 1), le vote du village, ou le second tour
 * entre les ex aequo. Les voix sont gardées sur disque avec la partie : un redémarrage pendant le vote ne perd rien.
 * Logique pure.
 */
public final class Scrutin {

    public enum Type {
        /** Jour 1 : élection du Maire. */
        MAIRE("l'élection du Maire"),
        /** Le vote du village (élimination). */
        VILLAGE("le vote du village"),
        /** Second tour entre les ex aequo, 30 s, sans débat. */
        SECOND_TOUR("le second tour");

        private final String nom;

        Type(String nom) {
            this.nom = nom;
        }

        public String nom() {
            return nom;
        }
    }

    private final Type type;
    /** Votant → cible ({@link Vote#BLANC} pour un blanc), dans l'ordre des votes. */
    private final Map<UUID, UUID> votes = new LinkedHashMap<>();
    /** Second tour : seules ces cibles comptent. */
    private final List<UUID> candidats;
    /** Heure de l'horloge du jeu où le scrutin se clôt (second tour), 0 = au verdict. */
    private final long fin;
    /** Le Maire a laissé passer son droit de trancher (on va au second tour). */
    private final boolean maireAPasse;

    public Scrutin(Type type, List<UUID> candidats, long fin, boolean maireAPasse) {
        this.type = type;
        this.candidats = List.copyOf(candidats);
        this.fin = fin;
        this.maireAPasse = maireAPasse;
    }

    public Type type() {
        return type;
    }

    public Map<UUID, UUID> votes() {
        return Collections.unmodifiableMap(votes);
    }

    /** Les cibles permises (second tour), vide = tous les vivants. */
    public List<UUID> candidats() {
        return candidats;
    }

    public long fin() {
        return fin;
    }

    public boolean maireAPasse() {
        return maireAPasse;
    }

    /**
     * Enregistre (ou change) un vote. Le Maire ne se vote pas blanc à son élection ; au second tour, seules les
     * cibles ex aequo (ou le blanc) sont permises.
     *
     * @return null si le vote est pris, sinon pourquoi il est refusé (texte en français)
     */
    public @Nullable String voter(PartieLG p, UUID votant, UUID cible) {
        Habitant h = p.habitant(votant);
        if (h == null || !h.vivant()) {
            return "Seuls les vivants de la partie votent.";
        }
        if (!h.peutVoter()) {
            return "Tu n'as plus le droit de vote.";
        }
        if (type != Type.MAIRE && p.votantsAutorises() != null && !p.votantsAutorises().contains(votant)) {
            return "Le Bouc Émissaire ne t'a pas choisi : tu ne votes pas aujourd'hui.";
        }
        if (Vote.BLANC.equals(cible)) {
            if (type == Type.MAIRE) {
                return "Pour le Maire, choisis quelqu'un.";
            }
        } else if (!p.vivant(cible)) {
            return "On ne vote que pour un vivant.";
        } else if (!candidats.isEmpty() && !candidats.contains(cible)) {
            return "Au second tour, on vote seulement pour les ex aequo.";
        }
        votes.put(votant, cible);
        return null;
    }

    public void retirer(UUID votant) {
        votes.remove(votant);
    }

    Map<String, Object> versMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type.name());
        Map<String, Object> v = new LinkedHashMap<>();
        votes.forEach((a, b) -> v.put(a.toString(), b.toString()));
        m.put("votes", v);
        m.put("candidats", Lecture.uuidsTexte(candidats));
        m.put("fin", fin);
        m.put("maire-a-passe", maireAPasse);
        return m;
    }

    static @Nullable Scrutin depuisMap(@Nullable Map<?, ?> m) {
        if (m == null) {
            return null;
        }
        Type t = Lecture.enumeration(Type.class, m.get("type"), null);
        if (t == null) {
            return null;
        }
        Scrutin s = new Scrutin(t, Lecture.uuids(m.get("candidats")), Lecture.nombre(m.get("fin"), 0),
                Lecture.bool(m.get("maire-a-passe"), false));
        if (m.get("votes") instanceof Map<?, ?> vm) {
            for (Map.Entry<?, ?> e : vm.entrySet()) {
                UUID a = Lecture.uuid(e.getKey());
                UUID b = Lecture.uuid(e.getValue());
                if (a != null && b != null) {
                    s.votes.put(a, b);
                }
            }
        }
        return s;
    }

    /** Les lignes « Léo → Max » du verdict (noms des joueurs, « blanc »), dans l'ordre des votes. */
    public List<String> lignes(PartieLG p) {
        List<String> out = new ArrayList<>();
        votes.forEach((a, b) -> out.add(p.nom(a) + " → " + (Vote.BLANC.equals(b) ? "blanc" : p.nom(b))));
        return out;
    }
}
