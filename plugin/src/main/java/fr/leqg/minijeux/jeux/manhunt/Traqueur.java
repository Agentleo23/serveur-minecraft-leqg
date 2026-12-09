package fr.leqg.minijeux.jeux.manhunt;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La boussole des chasseurs (logique pure, testée) : vers le coureur le plus proche (ou celui choisi) dans la même
 * dimension ; s'il est dans une autre, vers le dernier portail qu'il a pris depuis la dimension du chasseur ; sinon,
 * rien (et on dit pourquoi).
 */
public final class Traqueur {

    /** Les trois dimensions d'une partie. */
    public enum Dim {
        SURFACE("la Surface", "à la Surface"),
        NETHER("le Nether", "dans le Nether"),
        END("l'End", "dans l'End");

        private final String nom;
        private final String dans;

        Dim(String nom, String dans) {
            this.nom = nom;
            this.dans = dans;
        }

        public String nom() {
            return nom;
        }

        /** « dans le Nether », « à la Surface ». */
        public String dans() {
            return dans;
        }

        /** « La Surface », « Le Nether », « L'End » (en début de phrase). */
        public String nomMaj() {
            return nom.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + nom.substring(1);
        }

        /** « Nether », pour le tableau. */
        public String court() {
            return switch (this) {
                case SURFACE -> "Surface";
                case NETHER -> "Nether";
                case END -> "End";
            };
        }
    }

    /** Une position dans une dimension. */
    public record Pos(Dim dim, double x, double y, double z) {

        double distance2(Pos o) {
            double dx = x - o.x;
            double dy = y - o.y;
            double dz = z - o.z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    /**
     * Un coureur vu par la boussole.
     *
     * @param enCourse encore en course (pas éliminé, pas parti)
     * @param absent   déconnecté, sa place gardée : {@code pos} est l'endroit où il était
     */
    public record Coureur(UUID id, String nom, Pos pos, boolean enCourse, boolean absent) {
    }

    /** Ce que montre la boussole. */
    public sealed interface Visee permits Cible, Rien {
    }

    /**
     * La boussole montre {@code vers} : le coureur lui-même, ou ({@code portail}) le portail qu'il a pris.
     *
     * @param ou         la dimension où est le coureur
     * @param distance   distance au point montré (blocs)
     */
    public record Cible(UUID id, String nom, Pos vers, boolean portail, Dim ou, boolean absent, int distance)
            implements Visee {
    }

    /** La boussole ne peut rien montrer : pourquoi (une phrase). */
    public record Rien(String raison) implements Visee {
    }

    private Traqueur() {
    }

    /**
     * @param chasseur  où est le chasseur
     * @param coureurs  les coureurs de la partie
     * @param choisi    le coureur choisi par le chasseur (null : le plus proche)
     * @param portails  pour chaque coureur, le dernier portail pris depuis chaque dimension (là où il l'a pris)
     */
    public static Visee viser(Pos chasseur, List<Coureur> coureurs, @Nullable UUID choisi,
                              Map<UUID, Map<Dim, Pos>> portails) {
        Coureur voulu = null;
        if (choisi != null) {
            for (Coureur c : coureurs) {
                if (c.id().equals(choisi) && c.enCourse()) {
                    voulu = c;
                }
            }
        }
        List<Coureur> candidats = voulu != null ? List.of(voulu)
                : coureurs.stream().filter(Coureur::enCourse).toList();
        if (candidats.isEmpty()) {
            return new Rien("Plus aucun coureur en course.");
        }
        Cible direct = null;
        Cible parPortail = null;
        for (Coureur c : candidats) {
            if (c.pos().dim() == chasseur.dim()) {
                Cible x = cible(c, c.pos(), false, chasseur);
                if (direct == null || x.distance() < direct.distance()) {
                    direct = x;
                }
                continue;
            }
            Map<Dim, Pos> p = portails.get(c.id());
            Pos porte = p == null ? null : p.get(chasseur.dim());
            if (porte != null) {
                Cible x = cible(c, porte, true, chasseur);
                if (parPortail == null || x.distance() < parPortail.distance()) {
                    parPortail = x;
                }
            }
        }
        if (direct != null) {
            return direct;
        }
        if (parPortail != null) {
            return parPortail;
        }
        if (candidats.size() == 1) {
            Coureur c = candidats.getFirst();
            return new Rien(c.nom() + " est " + c.pos().dim().dans() + ", et on ne sait pas par où " + "il est passé.");
        }
        return new Rien("Aucun coureur " + chasseur.dim().dans() + ", et on ne sait pas par où ils sont passés.");
    }

    private static Cible cible(Coureur c, Pos vers, boolean portail, Pos chasseur) {
        int d = (int) Math.round(Math.sqrt(vers.distance2(chasseur)));
        return new Cible(c.id(), c.nom(), vers, portail, c.pos().dim(), c.absent(), d);
    }

    /**
     * La direction de {@code vers} vue de {@code de}, en mots : « au nord-est » (huit directions ; le nord est vers les z
     * négatifs, comme dans Minecraft), « juste ici » tout près ; et la hauteur si l'écart est net : « au-dessus »,
     * « en dessous » (plus de 8 blocs), sinon rien.
     */
    public static String direction(Pos de, Pos vers) {
        double dx = vers.x() - de.x();
        double dz = vers.z() - de.z();
        if (dx * dx + dz * dz < 4 * 4) {
            return "juste ici";
        }
        // angle depuis le nord (z négatif), dans le sens des aiguilles d'une montre (vers l'est : x positif)
        double a = Math.toDegrees(Math.atan2(dx, -dz));
        int i = Math.floorMod((int) Math.round(a / 45.0), 8);
        return switch (i) {
            case 0 -> "au nord";
            case 1 -> "au nord-est";
            case 2 -> "à l'est";
            case 3 -> "au sud-est";
            case 4 -> "au sud";
            case 5 -> "au sud-ouest";
            case 6 -> "à l'ouest";
            default -> "au nord-ouest";
        };
    }

    /** « au-dessus », « en dessous » (écart de plus de 8 blocs), sinon null. */
    public static @Nullable String hauteur(Pos de, Pos vers) {
        double dy = vers.y() - de.y();
        if (dy > 8) {
            return "au-dessus";
        }
        if (dy < -8) {
            return "en dessous";
        }
        return null;
    }

    /**
     * Ce que dit la boussole d'une cible dans la même dimension : « au nord-est, à environ 150 blocs, en dessous » ;
     * « tout près » (et la hauteur) sous 15 blocs.
     */
    public static String ou(Pos de, Pos vers, int blocs) {
        String h = hauteur(de, vers);
        String d = blocs < 15 ? distance(blocs) : direction(de, vers) + ", " + distance(blocs);
        return h == null ? d : d + ", " + h;
    }

    /** « environ 350 blocs » (arrondi à 50 au-delà de 100, à 10 en dessous ; « tout près » sous 15). */
    public static String distance(int blocs) {
        if (blocs < 15) {
            return "tout près";
        }
        int arrondi = blocs < 100 ? (int) (Math.round(blocs / 10.0) * 10) : (int) (Math.round(blocs / 50.0) * 50);
        return "à environ " + arrondi + " blocs";
    }
}
