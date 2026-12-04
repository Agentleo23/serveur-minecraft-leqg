package fr.leqg.minijeux.jeux.dessine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Consumer;

/**
 * Les mots à dessiner (logique pure, testée), rangés par difficulté. Le dessinateur en choisit un parmi trois : un
 * facile, un moyen, un difficile (plus de points). Les listes livrées sont aussi dans minijeux.yml
 * ({@code jeux.dessine.mots}), où l'admin peut en ajouter ou en retirer.
 */
public final class Mots {

    /** La difficulté d'un mot. */
    public enum Difficulte {
        FACILE("facile", "Facile", "green", 0),
        MOYEN("moyen", "Moyen", "yellow", 2),
        DIFFICILE("difficile", "Difficile", "red", 4);

        private final String cle;
        private final String nom;
        private final String balise;
        private final int bonus;

        Difficulte(String cle, String nom, String balise, int bonus) {
            this.cle = cle;
            this.nom = nom;
            this.balise = balise;
            this.bonus = bonus;
        }

        /** « facile » (la clé dans minijeux.yml). */
        public String cle() {
            return cle;
        }

        public String nom() {
            return nom;
        }

        public String balise() {
            return balise;
        }

        /** Points en plus pour chaque joueur qui trouve, et pour le dessinateur s'il est deviné. */
        public int bonus() {
            return bonus;
        }
    }

    /** Un mot et sa difficulté. */
    public record Mot(String texte, Difficulte difficulte) {
    }

    /** Longueur maximale d'un mot (il tient dans la barre de boss et les titres). */
    public static final int LONGUEUR_MAX = 28;
    /** Mots au moins par difficulté (sinon la liste livrée). */
    public static final int MINIMUM = 6;

    public static final List<String> FACILES = List.of(
            "chat", "chien", "maison", "soleil", "lune", "étoile", "arbre", "fleur", "voiture", "vélo", "bateau",
            "avion", "train", "pomme", "banane", "poisson", "oiseau", "cœur", "gâteau", "pizza", "glace", "nuage",
            "pluie", "arc-en-ciel", "montagne", "plage", "livre", "crayon", "chapeau", "lunettes", "chaussure", "clé",
            "porte", "fenêtre", "lit", "chaise", "table", "téléphone", "ballon", "épée", "pioche", "hache", "pelle",
            "diamant", "creeper", "zombie", "cochon", "vache", "mouton", "poule", "cheval", "lapin", "serpent",
            "araignée", "escargot", "papillon", "abeille", "tortue", "canard", "souris", "éléphant", "girafe", "lion",
            "singe", "ours", "panda", "pingouin", "requin", "baleine", "crabe", "pieuvre", "citrouille", "champignon",
            "cactus", "carotte", "fraise", "cerise", "raisin", "citron", "œuf", "fromage", "pain", "croissant",
            "frites", "hamburger", "bonbon", "sucette", "cadeau", "bougie", "horloge", "lampe", "parapluie", "sapin",
            "bonhomme de neige", "fantôme", "robot", "fusée", "couronne", "château", "tente", "feu", "volcan", "île",
            "pont", "coffre", "torche", "seau", "flèche", "arc", "bouclier", "potion", "guitare", "piano", "tambour",
            "micro", "radio", "cloche", "ancre", "drapeau", "cookie", "pastèque", "escalier", "dent", "main", "pied",
            "œil", "nez", "oreille", "bouche", "chaussette", "pantalon", "robe", "écharpe", "gant", "parasol",
            "lettre", "enveloppe", "trophée", "médaille", "sac", "bol", "verre", "bouteille", "dinosaure");

    public static final List<String> MOYENS = List.of(
            "talkie-walkie", "casque audio", "manette", "ordinateur", "clavier", "télévision", "appareil photo",
            "montgolfière", "sous-marin", "hélicoptère", "camion de pompiers", "ambulance", "tracteur", "moto",
            "skateboard", "trottinette", "parachute", "phare", "moulin à vent", "pyramide", "tour Eiffel", "igloo",
            "cabane", "fontaine", "puits", "épouvantail", "sorcière", "pirate", "chevalier", "princesse", "dragon",
            "licorne", "sirène", "vampire", "momie", "astronaute", "cuisinier", "pompier", "policier", "docteur",
            "boulanger", "jardinier", "peintre", "plongeur", "footballeur", "magicien", "clown", "facteur",
            "enderman", "squelette", "villageois", "golem de fer", "slime", "ghast", "blaze", "wither", "axolotl",
            "renard", "loup", "perroquet", "dauphin", "chauve-souris", "hibou", "flamant rose", "kangourou",
            "crocodile", "hérisson", "écureuil", "coccinelle", "méduse", "homard", "établi", "four", "enclume",
            "chaudron", "boussole", "carte au trésor", "canne à pêche", "trident", "portail du Nether", "lanterne",
            "bibliothèque", "ascenseur", "toboggan", "balançoire", "grande roue", "chapiteau", "aquarium", "piscine",
            "baignoire", "douche", "brosse à dents", "peigne", "ciseaux", "marteau", "tournevis", "scie", "échelle",
            "brouette", "arrosoir", "aspirateur", "réfrigérateur", "micro-ondes", "grille-pain", "casserole",
            "fourchette", "cuillère", "tasse", "théière", "biberon", "poussette", "sac à dos", "valise", "cartable",
            "calculatrice", "globe", "télescope", "microscope", "aimant", "ampoule", "prise électrique",
            "feu de camp", "barbecue", "pique-nique", "cerf-volant", "château de sable", "bouée", "palmier",
            "coquillage", "étoile de mer", "cascade", "désert", "grotte", "forêt", "fusil à eau", "pharaon",
            "sushi", "donut", "hot-dog", "spaghettis", "crêpe", "popcorn", "sandwich", "cupcake");

    public static final List<String> DIFFICILES = List.of(
            "danser", "nager", "dormir", "courir", "sauter", "pleurer", "rire", "éternuer", "ronfler", "chanter",
            "cuisiner", "bronzer", "skier", "pêcher", "jongler", "applaudir", "bâiller", "anniversaire", "mariage",
            "embouteillage", "tempête", "éclipse", "tremblement de terre", "Halloween", "Noël", "vacances", "rentrée",
            "cauchemar", "gravité", "écho", "dragon de l'Ender", "élytres", "balise", "table d'enchantement",
            "redstone", "piston", "wagonnet", "rails", "obsidienne", "lave", "totem d'immortalité", "pomme d'or",
            "mode créatif", "le QG", "loup-garou", "BedWars", "Build Battle", "Sky Wars", "TNT Run", "mini-jeux",
            "meurtrier", "détective", "tombe", "skin", "lag", "chat de proximité", "vocal", "radar", "déménagement",
            "panne de courant", "selfie", "zombie qui danse", "pluie de météorites", "fête foraine",
            "course poursuite", "camping", "tour de magie", "concert", "match de foot", "baguette magique",
            "machine à remonter le temps", "trou noir", "extraterrestre", "soucoupe volante", "chevalier de l'Ender",
            "pirate des Caraïbes", "momie qui danse", "dessin animé", "jeu vidéo", "réveil-matin", "marchand ambulant",
            "épée en diamant", "potion d'invisibilité", "village de PNJ");

    /** Les listes livrées, par difficulté. */
    public static Map<Difficulte, List<String>> livres() {
        Map<Difficulte, List<String>> m = new EnumMap<>(Difficulte.class);
        m.put(Difficulte.FACILE, FACILES);
        m.put(Difficulte.MOYEN, MOYENS);
        m.put(Difficulte.DIFFICILE, DIFFICILES);
        return m;
    }

    private final Map<Difficulte, List<String>> listes;

    public Mots(Map<Difficulte, List<String>> listes) {
        Map<Difficulte, List<String>> m = new EnumMap<>(Difficulte.class);
        for (Difficulte d : Difficulte.values()) {
            m.put(d, List.copyOf(listes.getOrDefault(d, List.of())));
        }
        this.listes = m;
    }

    public static Mots defaut() {
        return new Mots(livres());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Mots m && m.listes.equals(listes);
    }

    @Override
    public int hashCode() {
        return listes.hashCode();
    }

    public List<String> liste(Difficulte d) {
        return listes.get(d);
    }

    public int total() {
        int n = 0;
        for (List<String> l : listes.values()) {
            n += l.size();
        }
        return n;
    }

    /**
     * Les trois mots proposés au dessinateur : un par difficulté, jamais un mot déjà joué dans la partie (sauf s'il
     * n'en reste plus).
     */
    public List<Mot> proposer(SplittableRandom r, Collection<String> dejaJoues) {
        Set<String> joues = new HashSet<>();
        for (String s : dejaJoues) {
            joues.add(Devinette.forme(s));
        }
        List<Mot> out = new ArrayList<>();
        for (Difficulte d : Difficulte.values()) {
            List<String> l = listes.get(d);
            List<String> libres = new ArrayList<>();
            for (String s : l) {
                if (!joues.contains(Devinette.forme(s))) {
                    libres.add(s);
                }
            }
            List<String> pioche = libres.isEmpty() ? l : libres;
            out.add(new Mot(pioche.get(r.nextInt(pioche.size())), d));
        }
        return out;
    }

    /**
     * Les mots lus dans minijeux.yml ({@code jeux.dessine.mots} : trois listes, facile, moyen, difficile). Un mot vide,
     * trop long, avec &lt; &gt;, ou sans lettre est ignoré ; un doublon (même forme comparée, comme « Chat » et
     * « chats ») n'est gardé qu'une fois. Une liste absente ou trop courte : celle livrée.
     *
     * @param brut la section {@code mots} lue (une table difficulté → liste), ou null
     */
    public static Mots lire(Object brut, Consumer<String> warn) {
        Map<Difficulte, List<String>> m = new EnumMap<>(Difficulte.class);
        Map<?, ?> table = null;
        if (brut instanceof Map<?, ?> t) {
            table = t;
        } else if (brut instanceof org.bukkit.configuration.ConfigurationSection s) {
            table = s.getValues(false);
        } else if (brut != null) {
            warn.accept("minijeux.yml : jeux.dessine.mots doit contenir trois listes (facile, moyen, difficile) :"
                    + " mots livrés utilisés");
        }
        Set<String> vus = new HashSet<>();
        int ignores = 0;
        for (Difficulte d : Difficulte.values()) {
            Object o = table == null ? null : table.get(d.cle());
            List<String> lus = new ArrayList<>();
            if (o instanceof List<?> l) {
                for (Object x : l) {
                    String s = x == null ? "" : String.valueOf(x).strip().replaceAll("\\s+", " ");
                    String f = Devinette.forme(s);
                    if (s.isEmpty() || s.length() > LONGUEUR_MAX || s.contains("<") || s.contains(">")
                            || Devinette.lettres(s) == 0 || f.length() < 2) {
                        ignores++;
                        continue;
                    }
                    if (vus.add(f)) {
                        lus.add(s);
                    }
                }
            } else if (table != null) {
                warn.accept("minijeux.yml : jeux.dessine.mots." + d.cle() + " doit être une liste de mots : mots livrés"
                        + " utilisés");
            }
            if (table != null && o instanceof List<?> && lus.size() < MINIMUM) {
                warn.accept("minijeux.yml : jeux.dessine.mots." + d.cle() + " : il faut au moins " + MINIMUM
                        + " mots : mots livrés utilisés");
            }
            if (lus.size() < MINIMUM) {
                lus = livres().get(d);
            }
            m.put(d, lus);
        }
        if (ignores > 0) {
            warn.accept("minijeux.yml : jeux.dessine.mots : " + ignores + (ignores > 1 ? " mots ignorés" : " mot ignoré")
                    + " (vide, plus de " + LONGUEUR_MAX + " caractères, avec < >, ou sans lettre)");
        }
        return new Mots(m);
    }

    /** Toutes les listes (pour le test des doublons). */
    Map<Difficulte, List<String>> toutes() {
        return new LinkedHashMap<>(listes);
    }
}
