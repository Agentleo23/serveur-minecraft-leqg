package fr.leqg.minijeux.jeux.skywars;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Sky Wars (minijeux.yml, {@code jeux.skywars}).
 *
 * @param visible          proposé dans le menu des jeux
 * @param joueursMin       joueurs pour lancer une partie (1 = on peut visiter la carte seul)
 * @param joueursMax       joueurs au plus dans une partie (12 îles au plus : 12 en solo, 24 par deux)
 * @param joueursParEquipe 1 : chacun pour soi ; 2 : par deux (les équipes se forment dans l'ordre de la file)
 * @param dureeMaxMin      durée maximale d'une partie (minutes) : à la fin, les survivants sont à égalité
 * @param remplissageSec   les coffres se remplissent une fois, à ce moment de la partie (secondes ; 0 : jamais)
 * @param bordureSec       la bordure commence à rétrécir à ce moment (secondes ; 0 : jamais)
 * @param bordureDureeSec  le temps qu'elle met pour arriver autour de l'île du centre (secondes)
 * @param carte            la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote             les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesSkyWars(boolean visible, int joueursMin, int joueursMax, int joueursParEquipe, int dureeMaxMin,
                              int remplissageSec, int bordureSec, int bordureDureeSec, @Nullable CarteSkyWars carte,
                              boolean vote) {

    /** Îles de départ de la plus grande carte. */
    public static final int ILES_MAX = 12;
    /** Joueurs au plus que les réglages acceptent (par deux sur la grande carte). */
    public static final int JOUEURS_MAX = 2 * ILES_MAX;

    public ReglagesSkyWars {
        joueursParEquipe = joueursParEquipe >= 2 ? 2 : 1;
    }

    public static ReglagesSkyWars defaut() {
        return new ReglagesSkyWars(true, 2, 12, 1, 10, 210, 360, 150, null, true);
    }

    /** Par deux (équipes de deux joueurs) ? */
    public boolean parDeux() {
        return joueursParEquipe == 2;
    }

    /** Joueurs au plus, en tenant compte des îles (12 îles : 12 joueurs seuls, 24 par deux). */
    public int joueursMaxEffectif() {
        return Math.max(1, Math.min(joueursMax, ILES_MAX * joueursParEquipe));
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Le calendrier des événements d'une partie avec ces réglages. */
    public Calendrier calendrier() {
        return new Calendrier(remplissageSec * 1000L, bordureSec * 1000L, bordureDureeSec * 1000L, dureeMaxMin * 60_000L);
    }
}
