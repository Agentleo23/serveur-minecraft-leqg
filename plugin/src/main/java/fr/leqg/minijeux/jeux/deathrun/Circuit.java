package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Une carte du Death Run dessinée (logique pure, testée) : la maquette, la hauteur du sol tout le long du parcours, les
 * pièges, la cabine du piégeur, les herses (au départ, et entre l'arrivée et la cabine), les zones permises et les
 * points.
 *
 * @param carte        laquelle des cartes
 * @param maquette     tous les blocs
 * @param xMin         première colonne connue du parcours ({@code sol[0]})
 * @param sol          hauteur du bloc du sol, colonne par colonne depuis {@code xMin} (les pieds sont un bloc plus
 *                     haut) ; sous {@code sol - 1}, on est tombé dans une fosse
 * @param xDepart      la herse du départ (les coureurs partent à x plus grand)
 * @param xArrivee     la ligne d'arrivée (un coureur qui la passe est arrivé)
 * @param pieges       les pièges, dans l'ordre du parcours
 * @param herseDepart  les blocs de la herse du départ (fermée), retirés au départ
 * @param herseCabine  les blocs de la grille entre la salle d'arrivée et la cabine (fermée)
 * @param coureurs     là où un coureur a le droit d'être (couloir, salle de départ, salle d'arrivée)
 * @param cabine       là où le piégeur a le droit d'être
 * @param accesCabine  les marches entre la salle d'arrivée et la cabine (pour les coureurs arrivés, quand la grille
 *                     est ouverte)
 * @param apparitions  un point par coureur dans la salle de départ
 * @param piegeur      où arrive le piégeur (au début de la cabine), et le second
 * @param arrivee      où un coureur arrivé est remis s'il sort de la salle d'arrivée
 * @param spectateurs  au-dessus du parcours
 * @param heure        heure de Minecraft
 * @param decor        demi-longueur de tout le décor (chunks à charger, bordure)
 */
public record Circuit(CarteDeathRun carte, Maquette maquette, int xMin, int[] sol, int xDepart, int xArrivee,
                      List<Piege> pieges, List<Bloc> herseDepart, List<Bloc> herseCabine, List<Boite> coureurs,
                      List<Boite> cabine, List<Boite> accesCabine, List<PlanArene.Point> apparitions,
                      List<PlanArene.Point> piegeur, PlanArene.Point arrivee, PlanArene.Point spectateurs, long heure,
                      int decor) {

    public Circuit {
        if (apparitions.isEmpty() || piegeur.isEmpty() || pieges.isEmpty()) {
            throw new IllegalArgumentException("carte incomplète");
        }
        pieges = List.copyOf(pieges);
        herseDepart = List.copyOf(herseDepart);
        herseCabine = List.copyOf(herseCabine);
        coureurs = List.copyOf(coureurs);
        cabine = List.copyOf(cabine);
        accesCabine = List.copyOf(accesCabine);
        apparitions = List.copyOf(apparitions);
        piegeur = List.copyOf(piegeur);
    }

    /** La hauteur du bloc du sol à cette colonne (hors du parcours : la plus proche). */
    public int solA(double x) {
        int i = (int) Math.floor(x) - xMin;
        if (i < 0) {
            i = 0;
        }
        if (i >= sol.length) {
            i = sol.length - 1;
        }
        return sol[i];
    }

    public int xMax() {
        return xMin + sol.length - 1;
    }

    /** Pieds à cette hauteur : tombé dans une fosse (deux blocs sous le sol) ? */
    public boolean dansLaFosse(double x, double piedsY) {
        return x >= xDepart && x <= xArrivee && piedsY < solA(x) - 1;
    }

    /** Un coureur est-il arrivé (passé la ligne d'arrivée, dans la salle d'arrivée) ? */
    public boolean arrive(double x) {
        return x >= xArrivee;
    }

    /** Un coureur est-il là où il a le droit d'être (avec l'accès à la cabine, s'il est ouvert pour lui) ? */
    public boolean permisCoureur(double x, double y, double z, boolean cabineOuverte) {
        for (Boite b : coureurs) {
            if (b.dedans(x, y, z)) {
                return true;
            }
        }
        if (cabineOuverte) {
            for (Boite b : accesCabine) {
                if (b.dedans(x, y, z)) {
                    return true;
                }
            }
            return dansLaCabine(x, y, z);
        }
        return false;
    }

    /**
     * Un coureur arrivé peut-il être à cette place ? Dans la salle d'arrivée, ou dans la cabine quand sa grille est
     * ouverte (la chasse) ; jamais de retour dans le couloir (ses pièges, sa fosse).
     */
    public boolean permisArrive(double x, double y, double z, boolean cabineOuverte) {
        return x >= xArrivee - 0.5 || (cabineOuverte && dansLaCabine(x, y, z));
    }

    public boolean dansLaCabine(double x, double y, double z) {
        for (Boite b : cabine) {
            if (b.dedans(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** Le piège dont le bouton (ou le pupitre) est à cette place, ou null. */
    public @Nullable Piege pieceDuBouton(int x, int y, int z) {
        for (Piege p : pieges) {
            if (p.bouton().meme(x, y, z) || p.pupitre().meme(x, y, z)) {
                return p;
            }
        }
        return null;
    }

    /** Le piège dont la zone contient ces pieds, ou null. */
    public @Nullable Piege piegeA(double x, double y, double z) {
        for (Piege p : pieges) {
            if (p.dedans(x, y, z)) {
                return p;
            }
        }
        return null;
    }

    /** Le piège le plus proche (le long du parcours) d'un piégeur à cette place, s'il est à 5 blocs au plus. */
    public @Nullable Piege piegeEnFace(double x) {
        Piege best = null;
        double d = 5.01;
        for (Piege p : pieges) {
            double e = Math.abs(p.bouton().x() + 0.5 - x);
            if (e < d) {
                d = e;
                best = p;
            }
        }
        return best;
    }

    /** Le plus bas des sols (sous la fosse : éliminé pour le cadre, au cas où). */
    public int yElimination() {
        int min = Integer.MAX_VALUE;
        for (int s : sol) {
            min = Math.min(min, s);
        }
        return min - 14;
    }

    public double centreX() {
        return (xMin + xMax()) / 2.0;
    }

    public double bordure() {
        return 2.0 * (decor + 80);
    }

    public int rayonChunks() {
        return (decor >> 4) + 1;
    }
}
