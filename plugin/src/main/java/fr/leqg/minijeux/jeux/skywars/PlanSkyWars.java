package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * Une carte du Sky Wars dessinée (logique pure, testée) : tous ses blocs, ses îles de départ (avec la place des
 * cages), ses coffres (et leur sorte), le point des spectateurs, l'heure et la bordure.
 *
 * @param carte       laquelle
 * @param maquette    tous les blocs
 * @param iles        les îles de départ, en cercle (dans l'ordre du tour)
 * @param coffres     tous les coffres à remplir
 * @param spectateurs au-dessus de la carte, tourné vers le centre
 * @param sol         la hauteur du dessus des îles de départ (on y marche à {@code sol + 1})
 * @param heure       heure de Minecraft (ticks : 6000 midi)
 * @param centre      rayon de l'île du centre (la bordure finit un peu au-delà)
 * @param peintures   les blocs d'une île de départ repeints à la couleur du groupe qui l'occupe (bannières, tapis…)
 */
public record PlanSkyWars(CarteSkyWars carte, Maquette maquette, List<IleDepart> iles, List<Coffre> coffres,
                          PlanArene.Point spectateurs, int sol, long heure, int centre, List<Peinture> peintures) {

    /** Côté de la bordure avant l'événement : très loin, on ne la voit pas (elle se pose au bord au moment voulu). */
    public static final double BORDURE_INVISIBLE = 1000;

    /**
     * Un bloc d'une île de départ à la couleur de son groupe.
     *
     * @param modele l'état du bloc, où {@code {c}} est la couleur (« {c}_carpet », « {c}_wall_banner[facing=north] »)
     */
    public record Peinture(int ile, int x, int y, int z, String modele) {

        /** L'état du bloc pour cette couleur (« red »). */
        public String etat(String couleur) {
            return modele.replace("{c}", couleur);
        }
    }

    /** Hauteur des pieds dans une cage, au-dessus du sol de l'île (chute de 3 blocs : aucun dégât). */
    public static final int HAUTEUR_CAGE = 3;

    /**
     * Une île de départ.
     *
     * @param cages les deux places de cage (pieds), la deuxième pour le coéquipier par deux
     */
    public record IleDepart(int numero, double x, double z, List<PlanArene.Point> cages) {
        public IleDepart {
            cages = List.copyOf(cages);
        }
    }

    /** Un coffre de la carte : où, sa sorte, et l'île de départ à laquelle il appartient (-1 : aucune). */
    public record Coffre(int x, int y, int z, Butin.Sorte sorte, int ile) {
    }

    public PlanSkyWars {
        if (iles.isEmpty()) {
            throw new IllegalArgumentException("au moins une île de départ");
        }
        iles = List.copyOf(iles);
        coffres = List.copyOf(coffres);
        peintures = List.copyOf(peintures);
    }

    /** Les blocs à peindre d'une île de départ. */
    public List<Peinture> peinturesDeLIle(int ile) {
        List<Peinture> out = new ArrayList<>();
        for (Peinture p : peintures) {
            if (p.ile() == ile) {
                out.add(p);
            }
        }
        return out;
    }

    /** Le plus loin du centre où il y a du décor (blocs). */
    public int decor() {
        return Math.max(Math.max(Math.abs(maquette.minX()), Math.abs(maquette.maxX())),
                Math.max(Math.abs(maquette.minZ()), Math.abs(maquette.maxZ())));
    }

    /** Côté de la bordure au départ (toutes les îles dedans, avec de la marge). */
    public double bordureDepart() {
        return 2.0 * (decor() + 10);
    }

    /** Côté de la bordure une fois rétrécie (autour de l'île du centre). */
    public double bordureFin() {
        return 2.0 * (centre + 4);
    }

    public int rayonChunks() {
        return (decor() >> 4) + 1;
    }

    /** Sous cette hauteur, un joueur est tombé dans le vide. */
    public int yElimination() {
        return Math.min(maquette.minY(), sol - 30) - 4;
    }

    /** Plus bas et plus haut blocs qu'un joueur peut poser. */
    public int yPoseMin() {
        return sol - 24;
    }

    public int yPoseMax() {
        return sol + 30;
    }

    /** Les coffres d'une sorte. */
    public List<Coffre> coffres(Butin.Sorte s) {
        List<Coffre> out = new ArrayList<>();
        for (Coffre c : coffres) {
            if (c.sorte() == s) {
                out.add(c);
            }
        }
        return out;
    }

    /** Les coffres d'une île de départ. */
    public List<Coffre> coffresDeLIle(int ile) {
        List<Coffre> out = new ArrayList<>();
        for (Coffre c : coffres) {
            if (c.ile() == ile) {
                out.add(c);
            }
        }
        return out;
    }

    /**
     * Les points d'apparition (dans les cages) de {@code joueurs} joueurs, dans l'ordre de leur numéro : chaque groupe
     * sur son île ({@link Groupes#ile}), le coéquipier dans la deuxième cage.
     */
    public List<PlanArene.Point> apparitions(int joueurs, int parEquipe) {
        int n = Math.max(1, joueurs);
        int groupes = Math.min(iles.size(), Groupes.nombre(n, parEquipe));
        List<PlanArene.Point> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int g = Groupes.groupe(i, parEquipe);
            IleDepart ile = iles.get(Groupes.ile(g, groupes, iles.size()));
            out.add(ile.cages().get(Math.floorMod(i % Math.max(1, parEquipe), ile.cages().size())));
        }
        return out;
    }
}
