package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * La symétrie des cartes de la Capture du drapeau (logique pure, testée) : on dessine la moitié rouge (x &lt; 0), puis la
 * moitié bleue est la moitié rouge tournée d'un demi-tour autour du centre : le bloc (x, y, z) devient le bloc
 * (-1 - x, y, -1 - z), et son état est tourné lui aussi (un escalier tourné vers le nord regarde le sud, une bannière
 * tourne de 8 crans…). Un demi-tour garde la main (une porte à charnière gauche reste à gauche, un escalier en coin
 * intérieur gauche aussi) : les deux bases sont exactement les mêmes, aucune équipe n'est avantagée.
 */
public final class Symetrie {

    private Symetrie() {
    }

    /** La position x tournée. */
    public static int x(int x) {
        return -1 - x;
    }

    /** La position z tournée. */
    public static int z(int z) {
        return -1 - z;
    }

    /** Un point (au milieu des blocs) tourné : x → -x, z → -z. */
    public static double x(double x) {
        return -x;
    }

    public static double z(double z) {
        return -z;
    }

    /** Un angle de vue (yaw, en degrés) tourné d'un demi-tour. */
    public static float yaw(float yaw) {
        float y = yaw + 180f;
        while (y > 180f) {
            y -= 360f;
        }
        return y;
    }

    private static String face(String f) {
        return switch (f) {
            case "north" -> "south";
            case "south" -> "north";
            case "east" -> "west";
            case "west" -> "east";
            default -> f;
        };
    }

    /** Une forme de rail (« north_south », « ascending_east », « south_west »…) tournée. */
    private static String forme(String s) {
        String[] parts = s.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!sb.isEmpty()) {
                sb.append('_');
            }
            sb.append(face(p));
        }
        return sb.toString();
    }

    /**
     * L'état d'un bloc tourné d'un demi-tour (« minecraft:oak_stairs[facing=north,half=bottom] » →
     * « minecraft:oak_stairs[facing=south,half=bottom] »).
     */
    public static String tourner(String etat) {
        int i = etat.indexOf('[');
        if (i < 0 || !etat.endsWith("]")) {
            return etat;
        }
        String id = etat.substring(0, i);
        Map<String, String> props = new LinkedHashMap<>();
        for (String kv : etat.substring(i + 1, etat.length() - 1).split(",")) {
            int eq = kv.indexOf('=');
            if (eq > 0) {
                props.put(kv.substring(0, eq), kv.substring(eq + 1));
            }
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : props.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            switch (k) {
                case "north", "south", "east", "west" -> k = face(k);
                case "facing", "horizontal_facing" -> v = face(v);
                case "rotation" -> v = Integer.toString(Math.floorMod(Integer.parseInt(v) + 8, 16));
                case "shape" -> {
                    if (id.contains("rail")) {
                        v = forme(v);
                    }
                }
                default -> {
                }
            }
            out.put(k, v);
        }
        StringBuilder sb = new StringBuilder(id).append('[');
        boolean premier = true;
        // dans l'ordre d'origine des clés (les côtés échangés gardent leur place)
        List<String> ordre = new ArrayList<>();
        for (String k : props.keySet()) {
            ordre.add(switch (k) {
                case "north", "south", "east", "west" -> face(k);
                default -> k;
            });
        }
        for (String k : ordre) {
            sb.append(premier ? "" : ",").append(k).append('=').append(out.get(k));
            premier = false;
        }
        return sb.append(']').toString();
    }

    /**
     * Complète la carte : tout ce qui est en x ≥ 0 est effacé, puis la moitié x &lt; 0 y est recopiée tournée d'un
     * demi-tour.
     */
    public static void completer(Maquette m) {
        List<int[]> pos = new ArrayList<>();
        List<String> etats = new ArrayList<>();
        m.pourChaque((x, y, z, e) -> {
            pos.add(new int[]{x, y, z});
            etats.add(e);
        });
        for (int[] p : pos) {
            if (p[0] >= 0) {
                m.effacer(p[0], p[1], p[2]);
            }
        }
        for (int i = 0; i < pos.size(); i++) {
            int[] p = pos.get(i);
            if (p[0] < 0) {
                m.poser(x(p[0]), p[1], z(p[2]), tourner(etats.get(i)));
            }
        }
    }
}
