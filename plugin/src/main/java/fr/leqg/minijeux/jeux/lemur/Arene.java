package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Une carte du Mur dessinée (logique pure, testée) : la maquette (le plateau carré au milieu, quatre couloirs dégagés
 * par où arrivent les murs, et le décor dans les coins), la taille du plateau, les points de départ, le point des
 * spectateurs, l'heure et les personnages du décor.
 *
 * @param carte       laquelle des cartes
 * @param maquette    tous les blocs
 * @param h           le plateau va de -h à h en x et en z (2h + 1 blocs de côté)
 * @param apparitions un point de départ par joueur, sur le plateau, face au premier mur
 * @param spectateurs au-dessus d'un coin
 * @param decor       rayon de tout le décor (chunks à charger)
 * @param heure       heure de Minecraft dans l'arène
 * @param figurants   les personnages immobiles du décor (le public, le présentateur…)
 * @param limite      où les spectateurs peuvent aller (null : partout dans la bordure)
 */
public record Arene(CarteLeMur carte, Maquette maquette, int h, List<PlanArene.Point> apparitions,
                    PlanArene.Point spectateurs, int decor, long heure, List<Figurant> figurants,
                    @Nullable Limite limite) {

    /** Un personnage du décor, tourné vers {@code lacet} ; {@code role} : « public », « presentateur »… */
    public record Figurant(double x, double y, double z, float lacet, String role) {
    }

    /** Un pavé où les spectateurs peuvent aller (au-delà, ils reviennent au point des spectateurs). */
    public record Limite(double x1, double y1, double z1, double x2, double y2, double z2) {

        public boolean dedans(double x, double y, double z) {
            return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
        }
    }

    public Arene {
        if (apparitions.isEmpty()) {
            throw new IllegalArgumentException("au moins un point de départ");
        }
        apparitions = List.copyOf(apparitions);
        figurants = List.copyOf(figurants);
    }

    /** La hauteur du bloc du sol du plateau. */
    public int sol() {
        return Plateau.SOL;
    }

    /** Le dessus du plateau (là où sont les pieds). */
    public int dessus() {
        return Plateau.SOL + 1;
    }

    /** Largeur du mur (le plateau et une colonne de chaque côté). */
    public int largeurMur() {
        return 2 * h + 3;
    }

    /** Un joueur dont les pieds sont sous cette hauteur est tombé du plateau. */
    public double yChute() {
        return dessus() - 1.5;
    }

    /** Sous cette hauteur, le cadre l'élimine de toute façon. */
    public int yElimination() {
        return Plateau.SOL - 10;
    }

    /** Ce bloc est-il un bloc du sol du plateau ? */
    public boolean plateau(int x, int y, int z) {
        return y == Plateau.SOL && Math.abs(x) <= h && Math.abs(z) <= h;
    }

    public boolean horsLimite(double x, double y, double z) {
        return limite != null && !limite.dedans(x, y, z);
    }

    public double bordure() {
        return 2.0 * (decor + 96);
    }

    public int rayonChunks() {
        return (decor >> 4) + 1;
    }
}
