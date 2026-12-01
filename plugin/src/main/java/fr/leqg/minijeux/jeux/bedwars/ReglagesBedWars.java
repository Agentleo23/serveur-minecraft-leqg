package fr.leqg.minijeux.jeux.bedwars;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Les réglages du BedWars (minijeux.yml, {@code jeux.bedwars}).
 *
 * @param visible            proposé dans le menu des jeux
 * @param joueursMin         joueurs pour lancer une partie
 * @param joueursMax         joueurs au plus
 * @param joueursParEquipe   1 : chacun pour soi ; 2 : par deux (les équipes se forment dans l'ordre de la file)
 * @param equipes            0 : autant d'équipes que nécessaire ; 2 à 8 : toujours ce nombre de bases (au plus ce que
 *                           la carte en a)
 * @param dureeMaxMin        durée maximale d'une partie (minutes)
 * @param litsDetruitsMin    tous les lits sont détruits au bout de ces minutes (0 : jamais)
 * @param reapparitionSec    secondes avant de réapparaître (tant que le lit tient)
 * @param ambiance           l'heure du jour dans l'arène
 * @param carte              la carte imposée (null : automatique, selon le nombre de joueurs et le vote)
 * @param grandeDes          en automatique, la grande carte à partir de ce nombre de joueurs
 * @param vote               les joueurs de la file peuvent voter pour la carte (en automatique seulement)
 */
public record ReglagesBedWars(boolean visible, int joueursMin, int joueursMax, int joueursParEquipe, int equipes,
                              int dureeMaxMin, int litsDetruitsMin, int reapparitionSec, Ambiance ambiance,
                              @Nullable CarteBedWars carte, int grandeDes, boolean vote) {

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

    /** Les anciens réglages (avant le choix de la carte) : automatique, grande carte dès 7 joueurs, vote ouvert. */
    public ReglagesBedWars(boolean visible, int joueursMin, int joueursMax, int joueursParEquipe, int equipes,
                           int dureeMaxMin, int litsDetruitsMin, int reapparitionSec, Ambiance ambiance) {
        this(visible, joueursMin, joueursMax, joueursParEquipe, equipes, dureeMaxMin, litsDetruitsMin, reapparitionSec,
                ambiance, null, 7, true);
    }

    public static ReglagesBedWars defaut() {
        return new ReglagesBedWars(true, 2, 16, 1, 0, 30, 20, 5, Ambiance.CREPUSCULE, null, 7, true);
    }

    /** Nombre d'équipes (de bases) d'une partie de {@code joueurs} joueurs, sur une carte de toutes les bases. */
    public int nombreEquipes(int joueurs) {
        return nombreEquipes(joueurs, Equipe.MAX);
    }

    /** Nombre d'équipes (de bases) d'une partie de {@code joueurs} joueurs sur une carte d'au plus {@code bases} bases. */
    public int nombreEquipes(int joueurs, int bases) {
        if (equipes >= 2) {
            return Math.min(Math.min(Equipe.MAX, bases), equipes);
        }
        return Repartition.nombreEquipes(joueurs, joueursParEquipe, bases);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** La carte d'une partie de {@code joueurs} joueurs (voulue : un vote ou un admin ; null : aucun). */
    public CarteBedWars carte(int joueurs, @Nullable CarteBedWars voulue, long graine) {
        return CarteBedWars.choisir(carte, voulue, joueurs, nombreEquipes(joueurs), grandeDes, graine);
    }
}
