package fr.leqg.minijeux.jeux.buildbattle;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Les thèmes du Build Battle (logique pure, testée) : on en tire trois au hasard (en évitant ceux des dernières
 * parties), chacun vote pour son préféré, celui qui a le plus de voix l'emporte (à égalité : au hasard entre eux).
 */
public final class Themes {

    /** Nombre de thèmes proposés au vote. */
    public static final int PROPOSES = 3;
    /** Longueur maximale d'un thème (il tient dans le tableau et les titres). */
    public static final int LONGUEUR_MAX = 28;

    /** Les thèmes livrés (aussi dans minijeux.yml) : des idées qu'on construit en cinq minutes, entre potes. */
    public static final List<String> DEFAUT = List.of(
            "Château", "Dragon", "Fusée", "Pizza", "Phare", "Bateau pirate", "Cabane dans les arbres", "Volcan",
            "Robot", "Licorne", "Montgolfière", "Train à vapeur", "Igloo", "Pyramide", "Moulin à vent", "Fontaine",
            "Arbre géant", "Gâteau d'anniversaire", "Hamburger", "Glace à l'italienne", "Champignon géant",
            "Sous-marin", "Avion", "Voiture de course", "Sorcière", "Maison hantée", "Citrouille",
            "Bonhomme de neige", "Sapin de Noël", "Fête foraine", "Ferme", "Aquarium", "Jardin japonais", "Temple",
            "Tour Eiffel", "Radio", "Talkie-walkie", "Le QG", "Boulangerie", "Bibliothèque", "Manette de jeu",
            "Guitare", "Piano", "Île déserte", "Cascade", "Arc-en-ciel", "Planète", "Soucoupe volante",
            "Astronaute", "Dinosaure", "Chat", "Panda", "Pieuvre", "Tortue", "Abeille", "Papillon", "Escargot",
            "Cactus", "Feu de camp", "Horloge", "Trône", "Coffre au trésor", "Portail magique", "Château de sable",
            "Sushi", "Croissant", "Donut", "Montagnes russes", "Stade", "Labyrinthe", "Hélicoptère", "Phénix");

    private Themes() {
    }

    /**
     * Les thèmes lus dans minijeux.yml : du texte seulement, sans espaces autour, pas vides, pas trop longs, sans
     * doublon (sans tenir compte des majuscules). Moins de {@link #PROPOSES} thèmes valables : ceux livrés.
     */
    public static List<String> lire(Object brut, Consumer<String> warn) {
        if (brut == null) {
            return DEFAUT;
        }
        if (!(brut instanceof List<?> liste)) {
            warn.accept("minijeux.yml : jeux.buildbattle.themes doit être une liste de thèmes : thèmes livrés utilisés");
            return DEFAUT;
        }
        Set<String> vus = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        int ignores = 0;
        for (Object o : liste) {
            String s = o == null ? "" : String.valueOf(o).strip().replaceAll("\\s+", " ");
            if (s.isEmpty() || s.length() > LONGUEUR_MAX || s.contains("<") || s.contains(">")) {
                ignores++;
                continue;
            }
            if (vus.add(s.toLowerCase(Locale.ROOT))) {
                out.add(s);
            }
        }
        if (ignores > 0) {
            warn.accept("minijeux.yml : jeux.buildbattle.themes : " + ignores + (ignores > 1 ? " thèmes ignorés" : " thème ignoré")
                    + " (vide, plus de " + LONGUEUR_MAX + " caractères, ou avec < >)");
        }
        if (out.size() < PROPOSES) {
            warn.accept("minijeux.yml : jeux.buildbattle.themes : il faut au moins " + PROPOSES + " thèmes : thèmes livrés"
                    + " utilisés");
            return DEFAUT;
        }
        return List.copyOf(out);
    }

    /**
     * Tire {@code n} thèmes différents, en évitant si possible ceux des dernières parties ({@code recents}).
     */
    public static List<String> tirer(List<String> tous, Collection<String> recents, SplittableRandom rng, int n) {
        List<String> frais = new ArrayList<>();
        List<String> vus = new ArrayList<>();
        for (String t : tous) {
            (recents.contains(t) ? vus : frais).add(t);
        }
        List<String> out = new ArrayList<>();
        piocher(frais, rng, n, out);
        piocher(vus, rng, n, out);
        return List.copyOf(out);
    }

    private static void piocher(List<String> sac, SplittableRandom rng, int n, List<String> out) {
        List<String> s = new ArrayList<>(sac);
        while (out.size() < n && !s.isEmpty()) {
            out.add(s.remove(rng.nextInt(s.size())));
        }
    }

    /**
     * Le thème choisi : celui qui a le plus de voix ; à égalité (ou sans aucune voix), au hasard entre les premiers.
     *
     * @param choix votant → numéro du thème choisi (dans {@code proposes})
     */
    public static String choisir(List<String> proposes, Map<UUID, Integer> choix, SplittableRandom rng) {
        if (proposes.isEmpty()) {
            throw new IllegalArgumentException("aucun thème proposé");
        }
        int[] voix = voix(proposes.size(), choix);
        int max = 0;
        for (int v : voix) {
            max = Math.max(max, v);
        }
        List<Integer> premiers = new ArrayList<>();
        for (int i = 0; i < voix.length; i++) {
            if (voix[i] == max) {
                premiers.add(i);
            }
        }
        return proposes.get(premiers.get(rng.nextInt(premiers.size())));
    }

    /** Les voix de chaque thème proposé. */
    public static int[] voix(int proposes, Map<UUID, Integer> choix) {
        int[] voix = new int[proposes];
        for (int c : choix.values()) {
            if (c >= 0 && c < proposes) {
                voix[c]++;
            }
        }
        return voix;
    }

    /** Les derniers thèmes joués (gardés en mémoire, les plus récents à la fin). */
    public static final class Recents {
        private final int taille;
        private final List<String> liste = new ArrayList<>();

        public Recents(int taille) {
            this.taille = taille;
        }

        public synchronized void ajouter(String theme) {
            liste.remove(theme);
            liste.add(theme);
            while (liste.size() > taille) {
                liste.removeFirst();
            }
        }

        public synchronized List<String> liste() {
            return List.copyOf(liste);
        }
    }

    /** Compte les voix par thème pour l'affichage : « Château » → 2. */
    public static Map<String, Integer> voixParTheme(List<String> proposes, Map<UUID, Integer> choix) {
        int[] v = voix(proposes.size(), choix);
        Map<String, Integer> out = new HashMap<>();
        for (int i = 0; i < proposes.size(); i++) {
            out.put(proposes.get(i), v[i]);
        }
        return out;
    }
}
