package fr.leqg.minijeux.jeux.defense;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Une carte de la Défense du QG dessinée (logique pure, testée) : tous ses blocs, les salles (la première est celle
 * du départ, les autres s'ouvrent avec des pièces), les entrées des monstres (une barricade chacune, avec l'endroit d'où
 * sortent les monstres, devant et derrière la barricade), le cœur du QG, le marchand, les points d'apparition des
 * joueurs, le point des spectateurs, celui où tombent les boss, l'heure et la limite de la carte.
 *
 * @param carte       laquelle
 * @param maquette    tous les blocs (barricades clouées, portes fermées)
 * @param salles      la salle du départ, puis celles qui s'achètent
 * @param entrees     les entrées des monstres
 * @param coeur       le bloc du cœur du QG (une balise)
 * @param marchand    où se tient le marchand
 * @param apparitions où arrivent les joueurs (autour du cœur)
 * @param spectateurs au-dessus du QG
 * @param boss        où tombent les boss (dans la salle du départ, à quelques pas du cœur)
 * @param heure       heure de Minecraft (ticks : 6000 midi, 18000 minuit)
 * @param limite      tout ce qui peut servir (un monstre hors de là est ramené)
 * @param yVide       sous cette hauteur, on est tombé de la carte
 * @param enseignes   les panneaux de la carte (noms des entrées…)
 * @param wagonnets   des wagonnets posés en décor (galeries de mine)
 */
public record PlanDefense(CarteDefense carte, Maquette maquette, List<Salle> salles, List<Entree> entrees,
                          Bloc coeur, PlanArene.Point marchand, List<PlanArene.Point> apparitions,
                          PlanArene.Point spectateurs, PlanArene.Point boss, long heure, Boite limite, int yVide,
                          List<Enseigne> enseignes, List<PlanArene.Point> wagonnets) {

    public PlanDefense {
        if (salles.isEmpty() || salles.getFirst().prix() != 0) {
            throw new IllegalArgumentException("la première salle est celle du départ (gratuite)");
        }
        if (entrees.isEmpty() || apparitions.isEmpty()) {
            throw new IllegalArgumentException("des entrées et des points d'apparition");
        }
        for (Entree e : entrees) {
            if (e.salle() < 0 || e.salle() >= salles.size()) {
                throw new IllegalArgumentException("entrée sans salle : " + e.nom());
            }
        }
        salles = List.copyOf(salles);
        entrees = List.copyOf(entrees);
        apparitions = List.copyOf(apparitions);
        enseignes = List.copyOf(enseignes);
        wagonnets = List.copyOf(wagonnets);
    }

    /** Un bloc. */
    public record Bloc(int x, int y, int z) {
    }

    /** Un bloc avec son état (planche d'une barricade, bloc d'une porte). */
    public record Pose(int x, int y, int z, String etat) {
    }

    /** Une boîte (bornes incluses). */
    public record Boite(int x1, int y1, int z1, int x2, int y2, int z2) {
        public Boite {
            int a = Math.min(x1, x2);
            int b = Math.max(x1, x2);
            x1 = a;
            x2 = b;
            a = Math.min(y1, y2);
            b = Math.max(y1, y2);
            y1 = a;
            y2 = b;
            a = Math.min(z1, z2);
            b = Math.max(z1, z2);
            z1 = a;
            z2 = b;
        }

        public boolean contient(int x, int y, int z) {
            return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
        }

        public boolean contient(double x, double y, double z) {
            return contient((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        }
    }

    /**
     * Un panneau : un texte (MiniMessage) posé à plat, à la taille {@code taille}. {@code yaw} : le côté vers lequel le
     * texte est tourné, comme le regard d'un joueur (0 : vers le sud, 90 : vers l'ouest, -90 : vers l'est, 180 : nord).
     */
    public record Enseigne(double x, double y, double z, float yaw, String texte, float taille) {
    }

    /**
     * Une salle.
     *
     * @param nom       « le Hall », « l'Armurerie »
     * @param prix      le prix de sa porte (0 : la salle du départ)
     * @param bonus     ce qu'elle apporte une fois ouverte
     * @param interieur là où l'on peut se tenir (des boîtes)
     * @param porte     les blocs de sa porte (retirés quand on l'ouvre)
     * @param panneau   où flotte le prix, devant la porte (côté salle déjà ouverte)
     * @param coin      le coin qui soigne (Infirmerie), ou la caisse du ravitaillement (Réserve), ou null
     */
    public record Salle(String nom, int prix, Boutique.Bonus bonus, List<Boite> interieur, List<Pose> porte,
                        PlanArene.Point panneau, PlanArene.@Nullable Point coin) {
        public Salle {
            interieur = List.copyOf(interieur);
            porte = List.copyOf(porte);
        }

        public boolean contient(double x, double y, double z) {
            for (Boite b : interieur) {
                if (b.contient(x, y, z)) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Une entrée des monstres.
     *
     * @param salle      la salle qu'elle ouvre (ses monstres ne viennent qu'une fois la salle ouverte)
     * @param nom        « la Porte du Nord »
     * @param planches   les planches de la barricade, de la plus basse (reclouée la première) à la plus haute
     * @param apparition où sortent ses monstres
     * @param dehors     devant la barricade, côté monstres
     * @param dedans     derrière la barricade, dans la salle
     * @param ouverture  le trou de la barricade (les joueurs peuvent s'y tenir, pas aller au-delà)
     */
    public record Entree(int salle, String nom, List<Pose> planches, PlanArene.Point apparition, PlanArene.Point dehors,
                         PlanArene.Point dedans, Boite ouverture) {
        public Entree {
            planches = List.copyOf(planches);
        }
    }

    /** La salle où se trouve ce point (sa première boîte qui le contient), ou -1. */
    public int salleDe(double x, double y, double z) {
        for (int i = 0; i < salles.size(); i++) {
            if (salles.get(i).contient(x, y, z)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Un joueur peut-il se tenir là : dans une salle ouverte, ou dans le trou d'une barricade d'une salle ouverte ?
     */
    public boolean permisAuJoueur(double x, double y, double z, Set<Integer> ouvertes) {
        int s = salleDe(x, y, z);
        if (s >= 0) {
            return ouvertes.contains(s);
        }
        for (Entree e : entrees) {
            if (ouvertes.contains(e.salle()) && e.ouverture().contient(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** Les entrées d'où viennent les monstres quand ces salles sont ouvertes. */
    public List<Integer> entreesActives(Set<Integer> ouvertes) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entrees.size(); i++) {
            if (ouvertes.contains(entrees.get(i).salle())) {
                out.add(i);
            }
        }
        return out;
    }

    /** Côté de la bordure du monde (un peu au-delà de la limite). */
    public double bordure() {
        return 2.0 * (Math.max(Math.max(Math.abs(limite.x1()), Math.abs(limite.x2())),
                Math.max(Math.abs(limite.z1()), Math.abs(limite.z2()))) + 16);
    }

    public int rayonChunks() {
        int d = Math.max(Math.max(Math.abs(maquette.minX()), Math.abs(maquette.maxX())),
                Math.max(Math.abs(maquette.minZ()), Math.abs(maquette.maxZ())));
        return (d >> 4) + 1;
    }
}
