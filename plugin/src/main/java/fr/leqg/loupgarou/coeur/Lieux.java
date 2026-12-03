package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les lieux du jeu (§ 2, § 0 bis et § 0 ter) : maisons (un cylindre autour du point déclaré), entrées, mairie, zone
 * limite, voisins, et les refus de déclaration. Logique pure.
 *
 * @param rayonMaison     rayon de la zone d'une maison (blocs)
 * @param hauteurMaison   hauteur de la zone d'une maison, vers le haut et vers le bas
 * @param ecartMin        écart minimal entre deux maisons (centres)
 * @param entreeMax       distance maximale (à plat) entre le centre de la maison et son entrée
 * @param rayonMairie     rayon de la zone de la mairie (là où l'on vote)
 * @param distanceAvertir au-delà, le lancement prévient que la maison est loin de la mairie
 * @param distanceMax     au-delà, le lancement refuse
 */
public record Lieux(int rayonMaison, int hauteurMaison, int ecartMin, int entreeMax, int rayonMairie,
                    int distanceAvertir, int distanceMax) {

    public static final Lieux DEFAUT = new Lieux(10, 6, 16, 16, 20, 300, 600);

    /** Hauteur de la zone de la mairie, vers le haut et vers le bas. */
    public static final int HAUTEUR_MAIRIE = 12;

    public static boolean dansCylindre(Point centre, Point p, double rayon, double hauteur) {
        return centre.distance2D(p) <= rayon && Math.abs(p.y() - centre.y()) <= hauteur;
    }

    /** Ce point est-il dans la zone de cette maison ? */
    public boolean dansMaison(Maison m, Point p) {
        return dansCylindre(m.centre(), p, rayonMaison, hauteurMaison);
    }

    /**
     * La maison où se trouve ce point (la plus proche si deux zones se touchent), ou null.
     */
    public @Nullable UUID maisonOu(Map<UUID, Maison> maisons, Point p) {
        UUID meilleur = null;
        double d = Double.POSITIVE_INFINITY;
        for (Map.Entry<UUID, Maison> e : maisons.entrySet()) {
            if (dansMaison(e.getValue(), p)) {
                double dd = e.getValue().centre().distance2D(p);
                if (dd < d) {
                    d = dd;
                    meilleur = e.getKey();
                }
            }
        }
        return meilleur;
    }

    public boolean dansMairie(Point mairie, Point p) {
        return dansCylindre(mairie, p, rayonMairie, HAUTEUR_MAIRIE);
    }

    /** Dans la zone limite de la partie (un disque autour de la mairie, toute hauteur). */
    public static boolean dansZone(Point mairie, Point p, int rayon) {
        return mairie.distance2D(p) <= rayon;
    }

    /**
     * Pourquoi on ne peut pas déclarer sa maison ici (MiniMessage simple, en français), ou null si c'est possible.
     *
     * @param autres les maisons des autres joueurs (pseudo pour le message)
     */
    public @Nullable String refusMaison(Point ici, Map<String, Maison> autres, @Nullable Point mairie) {
        for (Map.Entry<String, Maison> e : autres.entrySet()) {
            double d = e.getValue().centre().distance2D(ici);
            if (d < ecartMin) {
                return "Trop près de la maison de " + e.getKey() + " (" + Math.round(d) + " blocs) : il faut au moins "
                        + ecartMin + " blocs entre deux maisons.";
            }
        }
        if (mairie != null && mairie.distance2D(ici) <= rayonMairie) {
            return "Tu es dans la zone de la mairie : ta maison doit être ailleurs (à plus de " + rayonMairie
                    + " blocs de la mairie).";
        }
        return null;
    }

    /** Pourquoi l'entrée ne peut pas être ici, ou null. */
    public @Nullable String refusEntree(Maison m, Point ici) {
        double d = m.centre().distance2D(ici);
        if (Double.isInfinite(d)) {
            return "L'entrée doit être dans le même monde que ta maison.";
        }
        if (d > entreeMax) {
            return "Trop loin de ta maison (" + Math.round(d) + " blocs) : l'entrée se déclare devant ta porte, à "
                    + entreeMax + " blocs au plus du point de ta maison.";
        }
        long ecart = Math.round(Math.abs(ici.y() - m.centre().y()));
        if (ecart > hauteurMaison + 4) {
            // pas « trop loin (6 blocs) » quand c'est la hauteur qui ne va pas (sceptique 2.5.3)
            return "Trop " + (ici.y() > m.centre().y() ? "haut" : "bas") + " par rapport à ta maison (" + ecart
                    + " blocs d'écart) : l'entrée se déclare devant ta porte, à peu près au même niveau.";
        }
        return null;
    }

    /** Pourquoi la mairie ne peut pas être ici, ou null. */
    public @Nullable String refusMairie(Point ici, Map<String, Maison> maisons) {
        for (Map.Entry<String, Maison> e : maisons.entrySet()) {
            double d = e.getValue().centre().distance2D(ici);
            if (d <= rayonMairie) {
                return "La maison de " + e.getKey() + " est dans la zone (" + Math.round(d)
                        + " blocs) : la mairie doit être à plus de " + rayonMairie + " blocs de chaque maison.";
            }
        }
        return null;
    }

    /**
     * Les voisins d'un joueur (§ 2.3) : les 2 maisons de joueurs vivants les plus proches de la sienne.
     */
    public static List<UUID> voisins(UUID qui, Map<UUID, Maison> maisons, Collection<UUID> vivants) {
        Maison m = maisons.get(qui);
        if (m == null) {
            return List.of();
        }
        List<UUID> autres = new ArrayList<>();
        for (UUID v : vivants) {
            if (!v.equals(qui) && maisons.containsKey(v)
                    && !Double.isInfinite(maisons.get(v).centre().distance2D(m.centre()))) {
                autres.add(v);
            }
        }
        autres.sort(Comparator.comparingDouble((UUID v) -> maisons.get(v).centre().distance2D(m.centre()))
                .thenComparing(UUID::toString));
        return List.copyOf(autres.subList(0, Math.min(2, autres.size())));
    }

    /** « au nord », « à l'est », « au sud-ouest »… pour aller de {@code de} vers {@code vers}. */
    public static String direction(Point de, Point vers) {
        double dx = vers.x() - de.x();
        double dz = vers.z() - de.z();
        if (Math.abs(dx) < 0.5 && Math.abs(dz) < 0.5) {
            return "ici même";
        }
        double angle = Math.toDegrees(Math.atan2(dx, -dz)); // 0 = nord (-z), 90 = est (+x)
        int i = (int) Math.floorMod(Math.round(angle / 45.0), 8);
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
}
