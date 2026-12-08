package fr.leqg.minijeux.jeux.deathrun;

import java.util.List;

/**
 * Un piège d'une carte du Death Run (logique pure) : où il agit, son bouton dans la cabine du piégeur, ses voyants et
 * les blocs qu'il touche.
 *
 * @param numero  son rang le long du parcours (1, 2…)
 * @param type    la sorte de piège
 * @param nom     son nom sur cette carte (« Trappes du sanctuaire »)
 * @param x1      début de la zone (le long du parcours, inclus)
 * @param x2      fin de la zone (incluse)
 * @param z1      bord gauche de la zone (inclus)
 * @param z2      bord droit de la zone (inclus)
 * @param sol     hauteur du bloc du sol dans la zone (les pieds sont à {@code sol + 1})
 * @param bouton  le bouton de la cabine (et le pupitre dessous, un bloc plus bas)
 * @param voyants les blocs qui prennent la couleur du piège (prêt, en marche, en recharge, épuisé)
 * @param blocs   les blocs que le piège change (sol qui s'ouvre, feu, toiles, murs, presse…) avec l'état qu'ils
 *                prennent quand il agit (pour l'écrasement : par étapes, voir {@link #etape})
 * @param sources d'où partent les flèches, les pistons, la vapeur, les pendules (avec leur état de repos)
 */
public record Piege(int numero, TypePiege type, String nom, int x1, int x2, int z1, int z2, int sol, Bloc bouton,
                    List<Bloc> voyants, List<Bloc> blocs, List<Bloc> sources) {

    public Piege {
        voyants = List.copyOf(voyants);
        blocs = List.copyOf(blocs);
        sources = List.copyOf(sources);
    }

    /** Le pupitre sous le bouton (cliquable aussi). */
    public Bloc pupitre() {
        return new Bloc(bouton.x(), bouton.y() - 1, bouton.z(), "");
    }

    /** Le milieu de la zone, le long du parcours. */
    public double milieu() {
        return (x1 + x2 + 1) / 2.0;
    }

    public int longueur() {
        return x2 - x1 + 1;
    }

    /** Une position (pieds) est-elle dans la zone du piège (de toute sa hauteur, fosse comprise) ? */
    public boolean dedans(double x, double y, double z) {
        return x >= x1 && x < x2 + 1 && z >= z1 - 0.3 && z < z2 + 1.3 && y >= sol - 8 && y < sol + 8;
    }

    /** L'étape d'écrasement d'un bloc (0 : le premier posé ; la dernière étape écrase). Codée dans son y relatif. */
    public int etape(Bloc b) {
        if (type == TypePiege.PRESSE) {
            return (sol + 5) - b.y();
        }
        return 3 - Math.abs(b.z());
    }

    /** Le nombre d'étapes de l'écrasement (la dernière écrase). */
    public int etapes() {
        return type == TypePiege.PRESSE ? 5 : 4;
    }
}
