package fr.leqg.minijeux.jeux.bedwars;

import java.util.Locale;

/**
 * Les réglages du BedWars (minijeux.yml, {@code jeux.bedwars}).
 *
 * @param visible            proposé dans le menu des jeux
 * @param joueursMin         joueurs pour lancer une partie
 * @param joueursMax         joueurs au plus
 * @param joueursParEquipe   1 : chacun pour soi ; 2 : par deux (les équipes se forment dans l'ordre de la file)
 * @param equipes            0 : autant d'équipes que nécessaire ; 2 à 6 : toujours ce nombre de bases
 * @param dureeMaxMin        durée maximale d'une partie (minutes)
 * @param litsDetruitsMin    tous les lits sont détruits au bout de ces minutes (0 : jamais)
 * @param reapparitionSec    secondes avant de réapparaître (tant que le lit tient)
 * @param ambiance           l'heure du jour dans l'arène
 */
public record ReglagesBedWars(boolean visible, int joueursMin, int joueursMax, int joueursParEquipe, int equipes,
                              int dureeMaxMin, int litsDetruitsMin, int reapparitionSec, Ambiance ambiance) {

    /** L'heure du jour dans l'arène (le temps y est arrêté). */
    public enum Ambiance {
        JOUR("jour", 6_000),
        CREPUSCULE("crepuscule", 12_600),
        NUIT("nuit", 18_000);

        private final String nom;
        private final long heure;

        Ambiance(String nom, long heure) {
            this.nom = nom;
            this.heure = heure;
        }

        public String nom() {
            return nom;
        }

        /** L'heure de Minecraft (ticks). */
        public long heure() {
            return heure;
        }

        /** « crepuscule », « crépuscule », « Jour »… → l'ambiance, ou null. */
        public static Ambiance lire(String s) {
            String n = s.strip().toLowerCase(Locale.ROOT).replace('é', 'e');
            for (Ambiance a : values()) {
                if (a.nom.equals(n)) {
                    return a;
                }
            }
            return null;
        }
    }

    public static ReglagesBedWars defaut() {
        return new ReglagesBedWars(true, 2, 6, 1, 0, 30, 20, 5, Ambiance.CREPUSCULE);
    }

    /** Nombre d'équipes (de bases) d'une partie de {@code joueurs} joueurs. */
    public int nombreEquipes(int joueurs) {
        if (equipes >= 2) {
            return Math.min(Equipe.MAX, equipes);
        }
        return Repartition.nombreEquipes(joueurs, joueursParEquipe);
    }
}
