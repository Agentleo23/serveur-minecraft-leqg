package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import org.bukkit.GameMode;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/**
 * Le Build Battle : un thème (voté parmi trois), cinq minutes pour construire en créatif sur sa parcelle, puis chacun
 * note les constructions des autres, de « Bof » à « Légendaire » ; la plus appréciée gagne. Les parcelles sont des îles
 * flottantes autour du QG (la carte {@link CarteQG}). Seul, c'est un entraînement : on note sa propre construction.
 * Rien du mode créatif ne quitte l'arène : l'inventaire est vidé à chaque étape, l'arène est supprimée à la fin, et le
 * coffre de survie rend la survie telle qu'elle était.
 */
public final class BuildBattle implements TypeDeJeu {

    public static final String ID = "buildbattle";
    /** Les thèmes des dernières parties (on évite de les reproposer tout de suite). */
    static final Themes.Recents RECENTS = new Themes.Recents(12);
    /** Durée de l'écran des résultats (podium, feux d'artifice). */
    static final int RESULTATS_SEC = 9;

    private final ReglagesBuildBattle reglages;

    public BuildBattle(ReglagesBuildBattle reglages) {
        this.reglages = reglages;
    }

    public ReglagesBuildBattle reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Build Battle";
    }

    @Override
    public String description() {
        return "Un thème, " + PartieBuildBattle.minutesTexte(reglages.constructionSec()) + " en créatif sur ton île, puis"
                + " tout le monde note : la plus belle construction gagne !";
    }

    @Override
    public Material icone() {
        return Material.BRICKS;
    }

    @Override
    public int minJoueurs() {
        return reglages.joueursMin();
    }

    @Override
    public int maxJoueurs() {
        return reglages.joueursMax();
    }

    @Override
    public boolean visible() {
        return reglages.visible();
    }

    @Override
    public Regles regles() {
        return new Regles(false, true, true, false, false, false, false, GameMode.ADVENTURE, dureeMax(reglages), true);
    }

    /** Un filet de sécurité : thème, construction, une note par parcelle, résultats, et de la marge. */
    static int dureeMax(ReglagesBuildBattle r) {
        int theme = r.voteTheme() ? r.voteThemeSec() + 3 : 0;
        return theme + r.constructionSec() + r.joueursMax() * (r.voteSec() + 4) + RESULTATS_SEC + 90;
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        CarteQG.Carte c = CarteQG.pour(graine, joueurs);
        return plan(c, new GenerateurMaquette(c.maquette(), c));
    }

    /** La carte (une maquette de 200 000 blocs et plus) se dessine hors du thread principal. */
    @Override
    public boolean dessinLong() {
        return true;
    }

    @Override
    public Object dessin(long graine, int joueurs) {
        return CarteQG.pour(graine, joueurs);
    }

    /** Le plan d'après la carte déjà dessinée (les états de blocs sont lus ici, sur le thread principal). */
    @Override
    public PlanArene plan(long graine, int joueurs, Object dessin) {
        if (dessin instanceof CarteQG.Carte c) {
            return plan(c, new GenerateurMaquette(c.maquette(), c));
        }
        return plan(graine, joueurs);
    }

    /** Le plan d'une carte : chaque joueur arrive au milieu de sa parcelle. */
    static PlanArene plan(CarteQG.Carte c, org.bukkit.generator.ChunkGenerator generateur) {
        List<PlanArene.Point> spawns = new ArrayList<>();
        for (Parcelle pc : c.parcelles()) {
            spawns.add(pc.arrivee());
        }
        return new PlanArene(generateur, spawns, c.spectateurs(), 0.5, 0.5, c.bordure(), c.yElimination(),
                c.rayonChunks());
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieBuildBattle(partie, reglages);
    }
}
