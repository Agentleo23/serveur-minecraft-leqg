package fr.leqg.minijeux.jeux.buildbattle;

import java.util.List;

/**
 * Les réglages du Build Battle (minijeux.yml, {@code jeux.buildbattle}).
 *
 * @param visible          proposé dans le menu des jeux
 * @param joueursMin       joueurs pour lancer une partie (1 = on peut s'entraîner seul)
 * @param joueursMax       joueurs au plus (une parcelle chacun ; 8 au plus)
 * @param constructionSec  temps de construction
 * @param voteTheme        on vote pour le thème parmi trois (sinon : tiré au sort)
 * @param voteThemeSec     durée du vote du thème
 * @param voteSec          temps pour noter chaque construction
 * @param entitesMax       créatures, supports d'armure, cadres… au plus sur une parcelle
 * @param themes           les thèmes possibles
 */
public record ReglagesBuildBattle(boolean visible, int joueursMin, int joueursMax, int constructionSec, boolean voteTheme,
                                  int voteThemeSec, int voteSec, int entitesMax, List<String> themes) {

    public ReglagesBuildBattle {
        themes = List.copyOf(themes);
    }

    public static ReglagesBuildBattle defaut() {
        return new ReglagesBuildBattle(true, 2, 6, 300, true, 12, 20, 20, Themes.DEFAUT);
    }
}
