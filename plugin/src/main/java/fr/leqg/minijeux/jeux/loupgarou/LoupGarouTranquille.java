package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.monde.maquette.GenerateurMaquette;
import org.bukkit.GameMode;
import org.bukkit.Material;

/**
 * Le Loup-Garou « tranquille » des mini-jeux : le jeu classique, assis en rond autour d'un feu de camp au milieu d'un
 * petit village du QG, avec un meneur automatique ({@link Meneur}) qui annonce la nuit et le jour. Chacun reste à sa
 * place et agit dans son menu. Rien à voir avec le Loup-Garou en temps réel de la survie ({@code fr.leqg.loupgarou}) :
 * il en reprend les rôles et les règles (le cœur {@code fr.leqg.loupgarou.coeur}), sans jamais toucher à sa partie.
 */
public final class LoupGarouTranquille implements TypeDeJeu {

    public static final String ID = "loupgarou";

    private final ReglagesLoupGarou reglages;

    public LoupGarouTranquille(ReglagesLoupGarou reglages) {
        this.reglages = reglages;
    }

    public ReglagesLoupGarou reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Loup-Garou";
    }

    @Override
    public String description() {
        return "Assis en rond autour du feu, un meneur automatique : démasque les loups avant qu'ils ne dévorent le"
                + " village !";
    }

    @Override
    public Material icone() {
        return Material.CAMPFIRE;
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
        return new Regles(false, false, false, false, false, false, false, GameMode.ADVENTURE, dureeMax(reglages), true);
    }

    /**
     * Un filet de sécurité très large : une nuit (tous les rôles) et un jour (décisions, élection, débat, vote, second
     * tour) par jour possible. Une vraie partie dure de 10 à 20 minutes.
     */
    static int dureeMax(ReglagesLoupGarou r) {
        int nuit = 4 + 3 * r.roleSec() + r.loupsSec() + 9;
        int jour = 7 + 3 * r.decisionSec() + r.debatSec() + r.voteSec() + r.secondTourSec() + 14;
        int total = r.choixModeSec() + 12 + r.electionSec() + r.joursMax() * (nuit + jour) + 60;
        return Math.min(3 * 3600, total);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        return plan(CarteVillage.pour(graine, joueurs));
    }

    @Override
    public boolean dessinLong() {
        return true;
    }

    @Override
    public Object dessin(long graine, int joueurs) {
        return CarteVillage.pour(graine, joueurs);
    }

    @Override
    public PlanArene plan(long graine, int joueurs, Object dessin) {
        if (dessin instanceof CarteVillage.Carte c) {
            return plan(c);
        }
        return plan(graine, joueurs);
    }

    static PlanArene plan(CarteVillage.Carte c) {
        return new PlanArene(new GenerateurMaquette(c.maquette(), c), c.places(), c.spectateurs(), 0.5, 0.5, c.bordure(),
                c.yElimination(), c.rayonChunks());
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieLoupGarou(partie, reglages);
    }
}
