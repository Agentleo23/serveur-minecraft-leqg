package fr.leqg.minijeux.jeux.defense;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les pièces et les exploits de chaque joueur (logique pure, testée) : ce qu'il gagne (coups, monstres abattus,
 * planches reclouées, copains relevés, fin de vague), ce qu'il dépense, et de quoi faire le bilan de la partie.
 */
public final class Bourse {

    /** Pièces par coup porté à un monstre. */
    public static final int PAR_COUP = 5;
    /** Pièces par planche reclouée. */
    public static final int PAR_PLANCHE = 10;
    /** Pièces pour avoir relevé un copain. */
    public static final int PAR_RELEVE = 75;
    /** Pièces pour chacun des autres quand un boss tombe. */
    public static final int BOSS_AUX_AUTRES = 75;

    /** Ce qu'un joueur a fait. */
    public static final class Fiche {
        int argent;
        int gagne;
        int depense;
        int tues;
        int boss;
        int coups;
        int planches;
        int releves;
        int aTerre;
        int horsJeu;

        public int argent() {
            return argent;
        }

        public int gagne() {
            return gagne;
        }

        public int depense() {
            return depense;
        }

        public int tues() {
            return tues;
        }

        public int boss() {
            return boss;
        }

        public int coups() {
            return coups;
        }

        public int planches() {
            return planches;
        }

        public int releves() {
            return releves;
        }

        public int aTerre() {
            return aTerre;
        }

        public int horsJeu() {
            return horsJeu;
        }
    }

    private final int depart;
    private final Map<UUID, Fiche> fiches = new HashMap<>();

    public Bourse(int depart) {
        this.depart = Math.max(0, depart);
    }

    public Fiche fiche(UUID id) {
        return fiches.computeIfAbsent(id, k -> {
            Fiche f = new Fiche();
            f.argent = depart;
            return f;
        });
    }

    public Map<UUID, Fiche> fiches() {
        return fiches;
    }

    public int argent(UUID id) {
        return fiche(id).argent;
    }

    public void gagner(UUID id, int n) {
        if (n > 0) {
            Fiche f = fiche(id);
            f.argent += n;
            f.gagne += n;
        }
    }

    /** Paie {@code prix} s'il a de quoi (true), sinon rien ne change (false). */
    public boolean payer(UUID id, int prix) {
        Fiche f = fiche(id);
        if (prix < 0 || f.argent < prix) {
            return false;
        }
        f.argent -= prix;
        f.depense += prix;
        return true;
    }

    public void coup(UUID id) {
        fiche(id).coups++;
        gagner(id, PAR_COUP);
    }

    public void tue(UUID id, Monstre m) {
        Fiche f = fiche(id);
        f.tues++;
        if (m.boss()) {
            f.boss++;
        }
        gagner(id, m.prime());
    }

    public void planche(UUID id) {
        fiche(id).planches++;
        gagner(id, PAR_PLANCHE);
    }

    public void releve(UUID id) {
        fiche(id).releves++;
        gagner(id, PAR_RELEVE);
    }

    public void aTerre(UUID id) {
        fiche(id).aTerre++;
    }

    public void horsJeu(UUID id) {
        fiche(id).horsJeu++;
    }

    /** La valeur d'un exploit (« tues », « planches », « releves »). */
    static int valeur(Fiche f, String quoi) {
        return switch (quoi) {
            case "tues" -> f.tues;
            case "planches" -> f.planches;
            case "releves" -> f.releves;
            case "boss" -> f.boss;
            default -> 0;
        };
    }

    /** Les meilleurs pour un exploit (ex æquo compris ; vide si personne ne l'a fait). */
    public List<UUID> meilleurs(String quoi) {
        int max = 0;
        for (Fiche f : fiches.values()) {
            max = Math.max(max, valeur(f, quoi));
        }
        List<UUID> out = new ArrayList<>();
        if (max == 0) {
            return out;
        }
        for (Map.Entry<UUID, Fiche> e : fiches.entrySet()) {
            if (valeur(e.getValue(), quoi) == max) {
                out.add(e.getKey());
            }
        }
        out.sort(Comparator.comparing(UUID::toString));
        return out;
    }
}
