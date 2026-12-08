package fr.leqg.minijeux.jeux.deathrun;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Death Run (minijeux.yml, {@code jeux.deathrun}).
 *
 * @param visible             proposé dans le menu des jeux
 * @param joueursMin          joueurs pour lancer une partie (1 = on peut visiter le parcours seul)
 * @param joueursMax          joueurs au plus
 * @param manches             manches par partie (un nouveau piégeur à chaque manche)
 * @param chacunSonTourJusqua jusqu'à ce nombre de joueurs, chacun est piégeur une fois (autant de manches que de
 *                            joueurs) ; 0 : jamais
 * @param dureeMancheSec      durée d'une manche ; ensuite, le piégeur gagne la manche
 * @param deuxPiegeursDes     à partir de ce nombre de joueurs, deux piégeurs (0 : toujours un seul)
 * @param rechargePourcent    la recharge des pièges, en pour cent de la normale (de 50 à 300)
 * @param chasse              les coureurs arrivés peuvent monter dans la cabine attraper le piégeur
 * @param piegesSeul          seul (ou quand le piégeur est parti), les pièges se déclenchent tout seuls, au hasard
 * @param carte               la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote                les joueurs de la file votent pour la carte (en automatique seulement)
 * @param avertissementMs     le petit délai entre l'appui du piégeur et l'action du piège (cliquetis, fumée, voyant
 *                            orange) : le coureur attentif a le temps de réagir ; 0 : les pièges partent tout de suite
 * @param chasseFinSec        quand plus aucun coureur n'est en course, le temps laissé aux arrivés pour attraper le
 *                            piégeur (0 : la manche finit tout de suite)
 */
public record ReglagesDeathRun(boolean visible, int joueursMin, int joueursMax, int manches, int chacunSonTourJusqua,
                               int dureeMancheSec, int deuxPiegeursDes, int rechargePourcent, boolean chasse,
                               boolean piegesSeul, @Nullable CarteDeathRun carte, boolean vote, int avertissementMs,
                               int chasseFinSec) {

    public static final int JOUEURS_MAX = 12;
    public static final int MANCHES_MAX = 12;

    public static ReglagesDeathRun defaut() {
        return new ReglagesDeathRun(true, 2, 12, 1, 4, 300, 10, 100, true, true, null, true, 400, 20);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Combien de manches pour une partie de {@code joueurs} joueurs (seul : une visite). */
    public int manchesPour(int joueurs) {
        if (joueurs <= 1) {
            return 1;
        }
        if (chacunSonTourJusqua > 0 && joueurs <= chacunSonTourJusqua) {
            return Math.max(manches, joueurs);
        }
        return manches;
    }

    /**
     * Le nombre de manches après la manche {@code finie}, quand des joueurs sont partis : en « chacun son tour », il ne
     * reste qu'une manche par joueur encore là qui n'a pas été piégeur (jamais moins que le réglage {@code manches},
     * jamais plus que prévu).
     */
    public int manchesApresDeparts(int prevues, int finie, int restentAPieger) {
        return Math.min(prevues, Math.max(Math.max(manches, finie), finie + Math.max(0, restentAPieger)));
    }

    /** Combien de piégeurs pour {@code joueurs} joueurs (jamais plus que la moitié, et toujours un coureur). */
    public int piegeursPour(int joueurs) {
        if (joueurs <= 1) {
            return 0;
        }
        return deuxPiegeursDes > 0 && joueurs >= Math.max(4, deuxPiegeursDes) ? 2 : 1;
    }

    /** Durée maximale de toute la partie (un filet de sécurité : chaque manche a la sienne). */
    public int dureeMaxSec() {
        return MANCHES_MAX * (dureeMancheSec + 30) + 60;
    }
}
