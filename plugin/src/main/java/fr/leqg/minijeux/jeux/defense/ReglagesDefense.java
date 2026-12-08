package fr.leqg.minijeux.jeux.defense;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Les réglages de la Défense du QG (minijeux.yml, {@code jeux.defense}).
 *
 * @param visible        proposé dans le menu des jeux
 * @param joueursMin     joueurs pour lancer une partie (1 : on peut défendre le QG seul)
 * @param joueursMax     joueurs au plus
 * @param vagues         la dernière vague (le boss final) ; 0 : sans fin (on vise le record)
 * @param preparationSec le temps avant la première vague (pour faire le tour et acheter)
 * @param repitSec       le répit entre deux vagues
 * @param coeurVie       la vie du cœur du QG
 * @param aTerreSec      le temps qu'un joueur à terre attend qu'on le relève (après : spectateur jusqu'à la fin de la
 *                       vague)
 * @param releveSec      le temps qu'il faut rester à côté d'un copain à terre pour le relever
 * @param argentDepart   les pièces de chacun au départ
 * @param monstresMax    monstres en même temps au plus (pour que le serveur tienne)
 * @param difficulte     facile, normale ou difficile
 * @param prixPortes     le prix des portes, en pourcentage du prix de la carte (100 : normal)
 * @param carte          la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote           les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesDefense(boolean visible, int joueursMin, int joueursMax, int vagues, int preparationSec,
                              int repitSec, int coeurVie, int aTerreSec, int releveSec, int argentDepart,
                              int monstresMax, Difficulte difficulte, int prixPortes, @Nullable CarteDefense carte,
                              boolean vote) {

    /** Joueurs au plus que les réglages acceptent. */
    public static final int JOUEURS_MAX = 8;
    /** Vagues au plus (au-delà, les monstres deviennent impossibles). */
    public static final int VAGUES_MAX = 50;

    /** La difficulté : combien de monstres, et combien ils sont solides. */
    public enum Difficulte {
        FACILE("facile", 0.75, 0.8),
        NORMALE("normale", 1.0, 1.0),
        DIFFICILE("difficile", 1.3, 1.25);

        private final String id;
        private final double nombre;
        private final double force;

        Difficulte(String id, double nombre, double force) {
            this.id = id;
            this.nombre = nombre;
            this.force = force;
        }

        public String id() {
            return id;
        }

        /** Multiplie le nombre de monstres de chaque vague. */
        public double nombre() {
            return nombre;
        }

        /** Multiplie la vie et les dégâts des monstres. */
        public double force() {
            return force;
        }

        /** « facile », « Normale », « difficile »… → la difficulté, ou null. */
        public static @Nullable Difficulte lire(@Nullable String s) {
            if (s == null) {
                return null;
            }
            String n = java.text.Normalizer.normalize(s.strip().toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                    .replaceAll("\\p{M}", "");
            for (Difficulte d : values()) {
                if (d.id.equals(n)) {
                    return d;
                }
            }
            return switch (n) {
                case "normal", "moyen", "moyenne" -> NORMALE;
                case "dur", "dure", "difficle" -> DIFFICILE;
                case "simple" -> FACILE;
                default -> null;
            };
        }
    }

    public static ReglagesDefense defaut() {
        return new ReglagesDefense(true, 1, 8, 15, 25, 20, 100, 30, 3, 50, 40, Difficulte.NORMALE, 100, null, true);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Sans fin : pas de dernière vague, on vise le record. */
    public boolean sansFin() {
        return vagues <= 0;
    }

    /**
     * Durée maximale d'une partie pour le cadre : large (une vague dure rarement plus de quatre minutes), et deux heures
     * en mode sans fin. Au-delà, la partie s'arrête (le QG a tenu jusque-là).
     */
    public int dureeMaxSec() {
        if (sansFin()) {
            return 2 * 3600;
        }
        return Math.min(3 * 3600, preparationSec + vagues * (repitSec + 300) + 120);
    }

    /** Le prix d'une porte après le réglage {@link #prixPortes} (arrondi à 10 pièces, 10 au moins). */
    public int prixPorte(int prixDeLaCarte) {
        long p = Math.round(prixDeLaCarte * prixPortes / 1000.0) * 10;
        return (int) Math.max(10, Math.min(100_000, p));
    }
}
