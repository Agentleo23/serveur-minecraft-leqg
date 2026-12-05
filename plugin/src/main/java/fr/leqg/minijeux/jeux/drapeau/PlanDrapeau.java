package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * Une carte de la Capture du drapeau dessinée (logique pure, testée) : tous ses blocs, les deux bases (socle du
 * drapeau, points de réapparition, point d'attente des morts, zone de départ), le terrain où l'on peut construire, le
 * point des spectateurs et l'heure. La base bleue est la base rouge tournée d'un demi-tour ({@link Symetrie}).
 *
 * @param carte       laquelle
 * @param maquette    tous les blocs
 * @param bases       la base rouge puis la base bleue
 * @param spectateurs au-dessus du milieu de la carte
 * @param heure       heure de Minecraft (ticks : 6000 midi)
 * @param limite      la zone de jeu (on ne pose rien au-delà ; un mur invisible l'entoure)
 * @param yPoseMin    plus bas bloc qu'un joueur peut poser
 * @param yPoseMax    plus haut bloc qu'un joueur peut poser
 * @param yVide       sous cette hauteur, un joueur est tombé de la carte
 * @param chemins     les points de passage d'une base à l'autre (pour les tests : on peut aller d'un socle à l'autre)
 * @param enseignes   les panneaux de la carte (textes posés à plat contre un mur : « Métro »…), des deux côtés
 */
public record PlanDrapeau(CarteDrapeau carte, Maquette maquette, List<Base> bases, PlanArene.Point spectateurs,
                          long heure, Zone limite, int yPoseMin, int yPoseMax, int yVide, List<Bloc> chemins,
                          List<Enseigne> enseignes) {

    /** Une carte sans panneaux. */
    public PlanDrapeau(CarteDrapeau carte, Maquette maquette, List<Base> bases, PlanArene.Point spectateurs, long heure,
                       Zone limite, int yPoseMin, int yPoseMax, int yVide, List<Bloc> chemins) {
        this(carte, maquette, bases, spectateurs, heure, limite, yPoseMin, yPoseMax, yVide, chemins, List.of());
    }

    /**
     * Un panneau : un texte (MiniMessage) posé à plat, à la taille {@code taille}. {@code yaw} : le côté vers lequel le
     * texte est tourné, comme le regard d'un joueur (0 : vers le sud, 90 : vers l'ouest, -90 : vers l'est).
     */
    public record Enseigne(double x, double y, double z, float yaw, String texte, float taille) {
        /** Le même panneau de l'autre côté (demi-tour). */
        public Enseigne tourne() {
            return new Enseigne(Symetrie.x(x), y, Symetrie.z(z), Symetrie.yaw(yaw), texte, taille);
        }
    }

    /** Ces panneaux (côté rouge) et leurs jumeaux du côté bleu. */
    public static List<Enseigne> desDeuxCotes(List<Enseigne> rouges) {
        List<Enseigne> out = new ArrayList<>(rouges);
        for (Enseigne e : rouges) {
            out.add(e.tourne());
        }
        return out;
    }

    /** Un bloc. */
    public record Bloc(int x, int y, int z) {
        public Bloc tourne() {
            return new Bloc(Symetrie.x(x), y, Symetrie.z(z));
        }
    }

    /** Une boîte (bornes incluses). */
    public record Zone(int x1, int y1, int z1, int x2, int y2, int z2) {
        public Zone {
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

        public Zone tourne() {
            return new Zone(Symetrie.x(x1), y1, Symetrie.z(z1), Symetrie.x(x2), y2, Symetrie.z(z2));
        }
    }

    /**
     * Une base.
     *
     * @param socle       où se tient le drapeau (la bannière), au-dessus de la balise
     * @param apparitions où l'on réapparaît (tournés vers l'ennemi)
     * @param attente     où l'on attend sa réapparition (en spectateur, au-dessus de la base)
     * @param depart      la zone de départ : on n'y construit pas, on y change de classe tout de suite, les ennemis
     *                    n'y font pas de mal aux joueurs protégés
     * @param balise      la balise sous le socle (son faisceau à la couleur de l'équipe)
     */
    public record Base(Equipe equipe, Bloc socle, List<PlanArene.Point> apparitions, PlanArene.Point attente,
                       Zone depart, Bloc balise) {
        public Base {
            apparitions = List.copyOf(apparitions);
        }

        /** La même base, tournée d'un demi-tour, pour l'autre équipe. */
        public Base tournee(Equipe autre) {
            List<PlanArene.Point> a = new ArrayList<>();
            for (PlanArene.Point p : apparitions) {
                a.add(tourne(p));
            }
            return new Base(autre, socle.tourne(), a, tourne(attente), depart.tourne(), balise.tourne());
        }
    }

    /** Un point (milieu de bloc compris) tourné d'un demi-tour. */
    public static PlanArene.Point tourne(PlanArene.Point p) {
        return new PlanArene.Point(Symetrie.x(p.x()), p.y(), Symetrie.z(p.z()), Symetrie.yaw(p.yaw()), p.pitch());
    }

    public PlanDrapeau {
        if (bases.size() != 2) {
            throw new IllegalArgumentException("deux bases");
        }
        bases = List.copyOf(bases);
        chemins = List.copyOf(chemins);
        enseignes = List.copyOf(enseignes);
    }

    public Base base(Equipe e) {
        return bases.get(0).equipe() == e ? bases.get(0) : bases.get(1);
    }

    /** Côté de la bordure du monde (un peu au-delà de la zone de jeu). */
    public double bordure() {
        return 2.0 * (Math.max(Math.max(Math.abs(limite.x1()), Math.abs(limite.x2())),
                Math.max(Math.abs(limite.z1()), Math.abs(limite.z2()))) + 24);
    }

    public int rayonChunks() {
        int d = Math.max(Math.max(Math.abs(maquette.minX()), Math.abs(maquette.maxX())),
                Math.max(Math.abs(maquette.minZ()), Math.abs(maquette.maxZ())));
        return (d >> 4) + 1;
    }

    /**
     * Les points d'apparition des joueurs au départ, dans l'ordre de leur numéro (dans la file) : chacun dans la base
     * de son équipe ({@link Repartir#equipe}).
     */
    public List<PlanArene.Point> apparitions(int joueurs) {
        int n = Math.max(1, joueurs);
        List<PlanArene.Point> out = new ArrayList<>();
        int[] compte = new int[2];
        for (int i = 0; i < n; i++) {
            int e = Repartir.equipe(i, n);
            List<PlanArene.Point> pts = bases.get(e).apparitions();
            out.add(pts.get(compte[e]++ % pts.size()));
        }
        return out;
    }
}
