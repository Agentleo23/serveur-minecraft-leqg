package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Une carte du Block Party dessinée (logique pure, testée) : la maquette (la piste de la première manche, le mur
 * invisible autour, le décor), le côté de la piste, les lumières qui changent de couleur, les points de départ, le
 * point des spectateurs et l'heure.
 *
 * @param carte       laquelle des cartes
 * @param maquette    tous les blocs
 * @param cote        côté de la piste (blocs), centrée sur (0, 0)
 * @param lumieres    les blocs de couleur du décor qui suivent la musique
 * @param apparitions un point de départ par joueur, sur la piste, face au centre
 * @param spectateurs d'où l'on regarde
 * @param dj          où se tient le DJ (null : pas de DJ)
 * @param podium      où montent les gagnants à la fin (sur la scène)
 * @param foule       des personnages du décor (public, serveurs…), immobiles
 * @param feux        d'où partent les feux d'artifice de la victoire
 * @param decor       rayon de tout le décor (chunks à charger)
 * @param heure       heure de Minecraft dans l'arène
 * @param limite      où les spectateurs peuvent aller (null : partout dans la bordure)
 * @param effets      les effets lumineux joués par la partie (projecteurs, boule à facettes, phare)
 */
public record Arene(CarteBlockParty carte, Maquette maquette, int cote, List<Lumiere> lumieres,
                    List<PlanArene.Point> apparitions, PlanArene.Point spectateurs, PlanArene.@Nullable Point dj,
                    PlanArene.Point podium, List<PlanArene.Point> foule, List<PlanArene.Point> feux, int decor,
                    long heure, @Nullable Boite limite, Effets effets) {

    /**
     * Une lumière du décor : un bloc de verre teinté, de béton ou de laine qui change de couleur ; ou bien (ampoule)
     * un petit bloc affiché qui brille toujours (pas un vrai bloc : la maquette n'y a rien, ou une chaîne).
     *
     * @param ampoule taille de l'ampoule (0 : un vrai bloc)
     */
    public record Lumiere(int x, int y, int z, String famille, int groupe, float ampoule) {

        public Lumiere(int x, int y, int z, String famille, int groupe) {
            this(x, y, z, famille, groupe, 0f);
        }

        /** Le bloc de cette lumière dans cette couleur (« magenta_stained_glass »). */
        public String bloc(Couleur c) {
            return c.teinte() + "_" + famille;
        }

        /** Une ampoule affichée (et pas un bloc de la carte). */
        public boolean estAmpoule() {
            return ampoule > 0;
        }
    }

    /**
     * Les effets joués par la partie.
     *
     * @param projecteurs des lumières d'où partent des faisceaux de leur couleur vers la piste, pendant la danse
     * @param boule       le centre de la boule à facettes (des reflets scintillent autour), ou null
     * @param phare       la lanterne d'un phare (un faisceau tourne), ou null
     */
    public record Effets(List<Lumiere> projecteurs, PlanArene.@Nullable Point boule, PlanArene.@Nullable Point phare) {

        public static final Effets AUCUN = new Effets(List.of(), null, null);

        public Effets {
            projecteurs = List.copyOf(projecteurs);
        }
    }

    /** Un pavé (bornes incluses). */
    public record Boite(double x1, double y1, double z1, double x2, double y2, double z2) {

        public boolean dedans(double x, double y, double z) {
            return x >= Math.min(x1, x2) && x <= Math.max(x1, x2) && y >= Math.min(y1, y2) && y <= Math.max(y1, y2)
                    && z >= Math.min(z1, z2) && z <= Math.max(z1, z2);
        }
    }

    public Arene {
        if (apparitions.isEmpty()) {
            throw new IllegalArgumentException("au moins un point de départ");
        }
        lumieres = List.copyOf(lumieres);
        apparitions = List.copyOf(apparitions);
        foule = List.copyOf(foule);
        feux = List.copyOf(feux);
    }

    /** La hauteur des blocs de la piste. */
    public int sol() {
        return Piste.SOL;
    }

    /** Le premier bloc de la piste (le coin nord-ouest), en x comme en z. */
    public int debut() {
        return -cote / 2;
    }

    /** Un bloc de la piste ? */
    public boolean piste(int x, int y, int z) {
        return y == Piste.SOL && x >= debut() && x < debut() + cote && z >= debut() && z < debut() + cote;
    }

    /** Sous cette hauteur (les pieds), un joueur est tombé : éliminé. */
    public double yChute() {
        return Piste.SOL - 1.0;
    }

    /** La hauteur d'élimination du cadre (filet de sécurité, sous {@link #yChute()}). */
    public int yElimination() {
        return Piste.SOL - 3;
    }

    /** Un spectateur à cet endroit est-il sorti de là où il peut aller ? */
    public boolean horsLimite(double x, double y, double z) {
        return limite != null && !limite.dedans(x, y, z);
    }

    /** Taille de la bordure du monde (loin du décor). */
    public double bordure() {
        return 2.0 * (decor + 160);
    }

    /** Chunks à charger autour du centre avant d'y mettre les joueurs. */
    public int rayonChunks() {
        return Math.min(12, (decor >> 4) + 1);
    }
}
