package fr.leqg.minijeux.jeux.spleef;

import fr.leqg.minijeux.jeu.Jeu;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeu.Regles;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.monde.Generateur;
import org.bukkit.GameMode;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/**
 * Le Spleef : des étages de neige au-dessus d'un filet ; chacun a une pelle qui casse la neige d'un coup (et gagne des
 * boules de neige qui la cassent de loin) ; on creuse sous les pieds des autres, et qui tombe tout en bas est éliminé
 * de la manche. Le dernier debout gagne la manche ; celui qui gagne le plus de manches gagne la partie. Aucun coup :
 * on ne se tape pas dessus. Seul, c'est un entraînement (une manche, jusqu'à ce qu'on tombe tout en bas).
 */
public final class Spleef implements TypeDeJeu {

    public static final String ID = "spleef";

    private final ReglagesSpleef reglages;

    public Spleef(ReglagesSpleef reglages) {
        this.reglages = reglages;
    }

    public ReglagesSpleef reglages() {
        return reglages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nom() {
        return "Spleef";
    }

    @Override
    public String description() {
        return "Casse la neige sous les pieds des autres : le dernier debout gagne la manche !";
    }

    @Override
    public Material icone() {
        return Material.DIAMOND_SHOVEL;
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
        // la durée de toute la partie n'est qu'un filet de sécurité : chaque manche a la sienne
        int max = reglages.manches() * (reglages.dureeMancheSec() + 15) + 30;
        return new Regles(false, true, false, false, false, false, false, GameMode.ADVENTURE, max, true);
    }

    @Override
    public PlanArene plan(long graine, int joueurs) {
        DessinSpleef d = DessinSpleef.pour(graine, joueurs, reglages.etages());
        return plan(d, joueurs);
    }

    /** Le plan d'une arène dessinée : un point de départ par joueur sur l'étage du haut, en cercle, face au centre. */
    static PlanArene plan(DessinSpleef d, int joueurs) {
        int n = Math.max(1, joueurs);
        double r = d.rayon() * 0.55;
        List<PlanArene.Point> spawns = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            double x = Math.floor(Math.cos(a) * r) + 0.5;
            double z = Math.floor(Math.sin(a) * r) + 0.5;
            float yaw = (float) Math.toDegrees(Math.atan2(-(0.5 - x), 0.5 - z)); // face au centre
            spawns.add(new PlanArene.Point(x, d.etageDuHaut() + 1, z, yaw, 20f));
        }
        PlanArene.Point spectateurs = new PlanArene.Point(0.5, d.etageDuHaut() + 14, 0.5, 0f, 75f);
        double bordure = 2.0 * (d.rayon() + 2) + 8;
        int rayonChunks = ((d.rayon() + 2) >> 4) + 1;
        return new PlanArene(new Generateur(d), spawns, spectateurs, 0.5, 0.5, bordure, d.hauteurElimination(),
                rayonChunks);
    }

    @Override
    public Jeu nouveau(Partie partie) {
        return new PartieSpleef(partie, reglages);
    }
}
