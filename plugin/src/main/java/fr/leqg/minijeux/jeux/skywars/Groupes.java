package fr.leqg.minijeux.jeux.skywars;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les groupes du Sky Wars (logique pure, testée) : seul, chaque joueur est son propre groupe ; par deux, les joueurs
 * vont deux par deux dans l'ordre de la file. Chaque groupe a son île de départ, et les îles occupées sont réparties
 * le plus loin possible les unes des autres (4 joueurs sur 8 îles : une île sur deux).
 */
public final class Groupes {

    /** Couleurs des équipes par deux (nom affiché, balise MiniMessage, verre de la cage). */
    public enum Couleur {
        BLEUE("Bleue", "aqua", "light_blue"),
        ROUGE("Rouge", "red", "red"),
        VERTE("Verte", "green", "lime"),
        JAUNE("Jaune", "yellow", "yellow"),
        VIOLETTE("Violette", "light_purple", "magenta"),
        ORANGE("Orange", "gold", "orange"),
        ROSE("Rose", "#ff8fc7", "pink"),
        GRISE("Grise", "gray", "light_gray"),
        BLANCHE("Blanche", "white", "white"),
        CYAN("Cyan", "dark_aqua", "cyan"),
        MARRON("Marron", "#a0703c", "brown"),
        NOIRE("Noire", "dark_gray", "black");

        private final String nom;
        private final String balise;
        private final String verre;

        Couleur(String nom, String balise, String verre) {
            this.nom = nom;
            this.balise = balise;
            this.verre = verre;
        }

        public String nom() {
            return nom;
        }

        /** La balise MiniMessage (« aqua », « #ff8fc7 »). */
        public String balise() {
            return balise;
        }

        /** La couleur du verre teinté de sa cage (« light_blue »). */
        public String verre() {
            return verre;
        }

        /** « <aqua>Bleue</aqua> ». */
        public String enCouleur() {
            return "<" + balise + ">" + nom + "</" + balise + ">";
        }

        public static Couleur de(int groupe) {
            return values()[Math.floorMod(groupe, values().length)];
        }
    }

    private Groupes() {
    }

    /** Nombre de groupes pour {@code joueurs} joueurs (au moins 1). */
    public static int nombre(int joueurs, int parEquipe) {
        int p = Math.max(1, parEquipe);
        return Math.max(1, (joueurs + p - 1) / p);
    }

    /** Le groupe du joueur numéro {@code numero} (son rang dans la file, à partir de 0). */
    public static int groupe(int numero, int parEquipe) {
        return Math.max(0, numero) / Math.max(1, parEquipe);
    }

    /**
     * L'île de départ d'un groupe : les groupes sont répartis à intervalles réguliers autour du cercle des îles.
     *
     * @param groupes nombre de groupes (au plus {@code iles})
     */
    public static int ile(int groupe, int groupes, int iles) {
        if (iles < 1) {
            throw new IllegalArgumentException("au moins une île");
        }
        int g = Math.max(1, Math.min(groupes, iles));
        return Math.floorMod((int) Math.floor((double) Math.floorMod(groupe, g) * iles / g), iles);
    }

    /**
     * Les groupes encore en vie, d'après le groupe de chaque joueur encore en vie.
     *
     * @param groupeDe groupe de chaque joueur (clé quelconque : identifiant)
     * @param vivants  les joueurs encore en vie
     */
    public static <K> Set<Integer> enVie(Map<K, Integer> groupeDe, Collection<K> vivants) {
        Set<Integer> out = new LinkedHashSet<>();
        for (K k : vivants) {
            Integer g = groupeDe.get(k);
            if (g != null) {
                out.add(g);
            }
        }
        return out;
    }

    /**
     * Plus personne n'est debout (les derniers sont tombés ensemble, au même passage de la boucle) : les groupes des
     * derniers éliminés, qui gagnent ensemble. Aucun si le dernier à sortir est parti (un abandon ne fait gagner
     * personne derrière lui) ou si personne n'a été éliminé.
     *
     * @param groupeDe groupe de chaque joueur
     * @param rangs    rang d'élimination de chaque joueur (0 : jamais éliminé) ; un départ a aussi son rang
     * @param partis   les joueurs partis (ils ne gagnent jamais)
     */
    public static <K> Set<Integer> derniersTombes(Map<K, Integer> groupeDe, Map<K, Integer> rangs, Set<K> partis) {
        int max = 0;
        for (int r : rangs.values()) {
            max = Math.max(max, r);
        }
        Set<Integer> out = new LinkedHashSet<>();
        if (max == 0) {
            return out;
        }
        for (Map.Entry<K, Integer> e : rangs.entrySet()) {
            Integer g = groupeDe.get(e.getKey());
            if (e.getValue() == max && !partis.contains(e.getKey()) && g != null) {
                out.add(g);
            }
        }
        return out;
    }

    /** Les membres d'un groupe, dans l'ordre. */
    public static <K> List<K> membres(Map<K, Integer> groupeDe, int groupe) {
        List<K> out = new ArrayList<>();
        groupeDe.forEach((k, g) -> {
            if (g == groupe) {
                out.add(k);
            }
        });
        return out;
    }
}
