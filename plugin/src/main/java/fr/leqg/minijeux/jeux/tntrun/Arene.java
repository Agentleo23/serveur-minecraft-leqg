package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Une carte du TNT Run dessinée (logique pure, testée) : la maquette (étages, TNT, murs invisibles et décor autour),
 * ses étages du bas vers le haut, les points de départ sur l'étage du haut, le point des spectateurs et l'heure.
 *
 * @param carte       laquelle des cartes
 * @param maquette    tous les blocs
 * @param etages      du bas (0) vers le haut
 * @param apparitions un point de départ par joueur, sur l'étage du haut, face au centre
 * @param spectateurs au-dessus de l'arène
 * @param rayon       rayon des étages (selon le nombre de joueurs)
 * @param decor       rayon de tout le décor (chunks à charger)
 * @param heure       heure de Minecraft dans l'arène (ticks : 6000 midi, 12600 coucher du soleil)
 * @param limite      où les spectateurs peuvent aller (null : partout dans la bordure) ; au-delà, ils reviennent au
 *                    point des spectateurs (dans la Mine, on ne traverse pas la paroi)
 */
public record Arene(CarteTntRun carte, Maquette maquette, List<Etage> etages, List<PlanArene.Point> apparitions,
                    PlanArene.Point spectateurs, int rayon, int decor, long heure, @Nullable Limite limite) {

    /** Un ellipsoïde : le centre, le demi-axe horizontal et le demi-axe vertical. */
    public record Limite(double x, double y, double z, double horizontal, double vertical) {

        public boolean dedans(double px, double py, double pz) {
            double dx = (px - x) / horizontal;
            double dy = (py - y) / vertical;
            double dz = (pz - z) / horizontal;
            return dx * dx + dy * dy + dz * dz <= 1.0;
        }
    }

    public Arene {
        if (etages.isEmpty() || apparitions.isEmpty()) {
            throw new IllegalArgumentException("au moins un étage et un point de départ");
        }
        etages = List.copyOf(etages);
        apparitions = List.copyOf(apparitions);
    }

    public Arene(CarteTntRun carte, Maquette maquette, List<Etage> etages, List<PlanArene.Point> apparitions,
                 PlanArene.Point spectateurs, int rayon, int decor, long heure) {
        this(carte, maquette, etages, apparitions, spectateurs, rayon, decor, heure, null);
    }

    /** Un spectateur à cet endroit est-il sorti de là où il peut aller ? */
    public boolean horsLimite(double x, double y, double z) {
        return limite != null && !limite.dedans(x, y, z);
    }

    /** Sous cette hauteur (les pieds), un joueur est tombé sous le dernier étage : éliminé. */
    public int yElimination() {
        return etages.getFirst().y() - Plateaux.SOUS_LE_BAS;
    }

    /**
     * Plus haut que ça au-dessus du sol de l'étage du haut (les pieds), le double saut ne part plus : sinon, en
     * enchaînant les doubles sauts en l'air (jusqu'à cinq dans les réglages), on passait par-dessus le mur invisible
     * ({@link Plateaux#MUR_AU_DESSUS}) pour aller se poser sur le décor, où le sol ne tombe jamais.
     */
    public static final double SAUT_PLAFOND = 2.0;

    /** Le double saut peut-il partir d'ici (pieds à cette hauteur) ? Jamais au-dessus de l'étage du haut + 2 blocs. */
    public boolean sautPermis(double piedsY) {
        return piedsY <= haut().y() + 1 + SAUT_PLAFOND;
    }

    public Etage haut() {
        return etages.getLast();
    }

    /** L'étage dont le dessus est à cette hauteur, ou null. */
    public @Nullable Etage etageA(int y) {
        for (Etage e : etages) {
            if (e.y() == y) {
                return e;
            }
        }
        return null;
    }

    /** Un bloc du dessus d'un étage (celui qui tombe quand on passe dessus, avec la TNT dessous). */
    public boolean sol(int x, int y, int z) {
        Etage e = etageA(y);
        return e != null && e.contient(x, z);
    }

    /**
     * L'étage où se trouve un joueur dont les pieds sont à cette hauteur : le plus haut dont le dessus est sous ses
     * pieds (null : sous l'étage du bas).
     */
    public @Nullable Etage etageDe(double piedsY) {
        Etage best = null;
        for (Etage e : etages) {
            if (e.y() + 1 <= piedsY + 0.01) {
                best = e;
            }
        }
        return best;
    }

    /** Taille de la bordure du monde (loin du décor : on n'en voit jamais les rayures). */
    public double bordure() {
        return 2.0 * (decor + 160);
    }

    /** Chunks à charger autour du centre avant d'y mettre les joueurs. */
    public int rayonChunks() {
        return (decor >> 4) + 1;
    }
}
