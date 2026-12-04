package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.meurtre.Ornement;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.List;

/**
 * Une carte du Cache-cache dessinée (logique pure, testée) : tous ses blocs, où l'on démarre, la salle d'attente des
 * chercheurs, d'où ils partent, les déguisements de la carte (des blocs qu'on y trouve partout), et l'heure.
 *
 * @param carte       laquelle
 * @param maquette    tous les blocs (murs invisibles compris)
 * @param departs     un point de départ par joueur (au moins 16), dispersés dans la carte
 * @param salle       la salle d'attente des chercheurs (fermée), pendant qu'on se cache
 * @param sorties     d'où partent les chercheurs à la fin du temps pour se cacher (et où revient un cacheur trouvé)
 * @param spectateurs au-dessus de la carte
 * @param heure       heure de Minecraft (ticks : 6000 midi, 18000 minuit)
 * @param jeu         le pavé où l'on joue (dans les murs invisibles) : {minX, minY, minZ, maxX, maxY, maxZ}
 * @param deguisements les déguisements proposés, dans l'ordre du menu
 * @param ornements   texte des pancartes, tableaux, cadres (posés par la partie)
 * @param zones       les coins de la carte, avec leur nom (« le marché ») : pour dire où chaque déguisement se cache bien
 */
public record PlanCache(CarteCacheCache carte, Maquette maquette, List<PlanArene.Point> departs, PlanArene.Point salle,
                        List<PlanArene.Point> sorties, PlanArene.Point spectateurs, long heure, int[] jeu,
                        List<Deguisement> deguisements, List<Ornement> ornements, List<Zone> zones) {

    /** Un coin de la carte (« le marché »), de {@code x1..x2 × z1..z2}, entre les hauteurs {@code y1..y2}. */
    public record Zone(String nom, int x1, int z1, int x2, int z2, int y1, int y2) {
        /** Un coin à toutes les hauteurs. */
        public Zone(String nom, int x1, int z1, int x2, int z2) {
            this(nom, x1, z1, x2, z2, Integer.MIN_VALUE, Integer.MAX_VALUE);
        }

        public boolean contient(int x, int z) {
            return x >= Math.min(x1, x2) && x <= Math.max(x1, x2) && z >= Math.min(z1, z2) && z <= Math.max(z1, z2);
        }

        public boolean contient(int x, int y, int z) {
            return contient(x, z) && y >= y1 && y <= y2;
        }
    }

    public PlanCache {
        if (departs.isEmpty() || sorties.isEmpty() || deguisements.isEmpty()) {
            throw new IllegalArgumentException("au moins un départ, une sortie et un déguisement");
        }
        departs = List.copyOf(departs);
        sorties = List.copyOf(sorties);
        deguisements = List.copyOf(deguisements);
        ornements = List.copyOf(ornements);
        zones = List.copyOf(zones);
    }

    /** Le plus loin du centre où il y a du décor (blocs). */
    public int decor() {
        return Math.max(Math.max(Math.abs(maquette.minX()), Math.abs(maquette.maxX())),
                Math.max(Math.abs(maquette.minZ()), Math.abs(maquette.maxZ())));
    }

    /** Taille de la bordure du monde (loin du décor). */
    public double bordure() {
        return 2.0 * (decor() + 64);
    }

    public int rayonChunks() {
        return (decor() >> 4) + 1;
    }

    /** Sous cette hauteur, un joueur est tombé hors de la carte. */
    public int yElimination() {
        return maquette.minY() - 6;
    }

    /** Ce point (pieds) est-il dans le pavé du jeu ? */
    public boolean dansLeJeu(double x, double y, double z) {
        return x >= jeu[0] && x < jeu[3] + 1 && y >= jeu[1] && y < jeu[4] + 1 && z >= jeu[2] && z < jeu[5] + 1;
    }

    /**
     * Combien d'objets pareils à chaque déguisement la carte contient (dans le jeu), et les coins où il y en a le plus
     * (deux au plus, au moins trois objets chacun) : « bonnes cachettes : le marché, la cave ».
     */
    public java.util.Map<String, Cachettes> cachettes() {
        java.util.Map<String, Deguisement> parEtat = new java.util.HashMap<>();
        for (Deguisement d : deguisements) {
            parEtat.put(d.etat(), d);
        }
        java.util.Map<String, int[]> total = new java.util.HashMap<>();
        java.util.Map<String, java.util.Map<String, Integer>> parZone = new java.util.HashMap<>();
        maquette.pourChaque((x, y, z, etat) -> {
            Deguisement d = parEtat.get(etat);
            if (d == null || !dansLeJeu(x + 0.5, y, z + 0.5)) {
                return;
            }
            total.computeIfAbsent(d.id(), k -> new int[1])[0]++;
            for (Zone zo : zones) {
                if (zo.contient(x, y, z)) {
                    parZone.computeIfAbsent(d.id(), k -> new java.util.LinkedHashMap<>()).merge(zo.nom(), 1,
                            Integer::sum);
                    break;
                }
            }
        });
        java.util.Map<String, Cachettes> out = new java.util.LinkedHashMap<>();
        for (Deguisement d : deguisements) {
            java.util.Map<String, Integer> z = parZone.getOrDefault(d.id(), java.util.Map.of());
            List<String> meilleurs = z.entrySet().stream().filter(e -> e.getValue() >= 3)
                    .sorted(java.util.Map.Entry.<String, Integer>comparingByValue().reversed()).limit(2)
                    .map(java.util.Map.Entry::getKey).toList();
            out.put(d.id(), new Cachettes(total.getOrDefault(d.id(), new int[1])[0], meilleurs));
        }
        return out;
    }

    /** Combien d'objets pareils dans la carte, et les meilleurs coins pour s'y cacher. */
    public record Cachettes(int nombre, List<String> coins) {
    }

    /** Le déguisement de cet identifiant (« tonneau »), ou null. */
    public @org.jetbrains.annotations.Nullable Deguisement deguisement(String id) {
        for (Deguisement d : deguisements) {
            if (d.id().equals(id)) {
                return d;
            }
        }
        return null;
    }
}
