package fr.leqg.minijeux.jeux.parkour;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du Parkour et Dropper (logique pure, testée) : trois parcours et trois suites de cinq puits. Le mode de la
 * partie suit la carte choisie. En automatique, la carte la plus votée par la file, sinon une au hasard parmi celles
 * du mode réglé ; l'admin peut aussi en imposer une (réglages, ou au lancement).
 */
public enum CarteParkour {

    TOITS("toits", Mode.PARKOUR, "Les Toits du QG", "Parkour : cheminées, antennes et tours, au-dessus de la ville du QG.",
            Material.BRICKS),
    JUNGLE("jungle", Mode.PARKOUR, "La Jungle", "Parkour : troncs, champignons géants et lianes, au-dessus de la rivière.",
            Material.JUNGLE_LOG),
    VOLCAN("volcan", Mode.PARKOUR, "Le Volcan", "Parkour : colonnes de basalte et chaînes, jusqu'au cratère.",
            Material.MAGMA_BLOCK),
    TOUR("tour", Mode.DROPPER, "La Tour du QG", "Dropper : cinq puits dans les tours du QG, jusqu'à la fontaine.",
            Material.WATER_BUCKET),
    MINE("mine", Mode.DROPPER, "Le Puits de la mine",
            "Dropper : cinq puits de poutres, de rails et de lanternes, au fond de la mine.",
            Material.RAIL),
    CIEL("ciel", Mode.DROPPER, "La Chute dans le ciel",
            "Dropper : cinq chutes à travers les nuages et les îles, jusqu'au lac.",
            Material.FEATHER);

    private final String id;
    private final Mode mode;
    private final String nom;
    private final String description;
    private final Material icone;

    CarteParkour(String id, Mode mode, String nom, String description, Material icone) {
        this.id = id;
        this.mode = mode;
        this.nom = nom;
        this.description = description;
        this.icone = icone;
    }

    public String id() {
        return id;
    }

    public Mode mode() {
        return mode;
    }

    public String nom() {
        return nom;
    }

    public String description() {
        return description;
    }

    public Material icone() {
        return icone;
    }

    /** La carte dessinée (logique pure : hors du thread principal). */
    public Carte dessiner(long graine) {
        return switch (this) {
            case TOITS -> DessinToits.dessiner(graine);
            case JUNGLE -> DessinJungle.dessiner(graine);
            case VOLCAN -> DessinVolcan.dessiner(graine);
            case TOUR -> DessinTour.dessiner(graine);
            case MINE -> DessinMine.dessiner(graine);
            case CIEL -> DessinCiel.dessiner(graine);
        };
    }

    /** Les cartes d'un mode (null : toutes). */
    public static List<CarteParkour> du(@Nullable Mode mode) {
        List<CarteParkour> out = new ArrayList<>();
        for (CarteParkour c : values()) {
            if (mode == null || c.mode == mode) {
                out.add(c);
            }
        }
        return out;
    }

    /** « toits », « Les Toits du QG », « la tour », « puits de la mine », « dans le ciel »… → la carte, ou null. */
    public static @Nullable CarteParkour lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT).replace('’', '\'');
        for (CarteParkour c : values()) {
            if (c.id.equals(n) || c.nom.toLowerCase(Locale.ROOT).equals(n)) {
                return c;
            }
        }
        for (String art : new String[]{"les ", "le ", "la ", "l'"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        if (n.endsWith(" du qg")) {
            n = n.substring(0, n.length() - 6).strip();
        }
        for (CarteParkour c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        return switch (n) {
            case "toit", "ville" -> TOITS;
            case "jungles" -> JUNGLE;
            case "volcans", "cratère", "cratere" -> VOLCAN;
            case "tours" -> TOUR;
            case "puits", "puits de la mine", "mines" -> MINE;
            case "chute dans le ciel", "chute", "nuages", "cieux" -> CIEL;
            default -> null;
        };
    }

    /**
     * La carte d'une partie.
     *
     * @param reglage la carte des réglages (null : automatique)
     * @param mode    le mode réglé pour le hasard (null : les deux)
     * @param voulue  la carte d'un vote ou d'un admin pour cette partie (null : aucune)
     * @param graine  la graine de la partie (même graine, même tirage)
     */
    public static CarteParkour choisir(@Nullable CarteParkour reglage, @Nullable Mode mode,
                                       @Nullable CarteParkour voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        List<CarteParkour> l = du(mode);
        return l.get(new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(l.size()));
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteParkour depouiller(Map<?, CarteParkour> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteParkour c : votes.values()) {
            if (c != null) {
                voix[c.ordinal()]++;
            }
        }
        int max = 0;
        for (int v : voix) {
            max = Math.max(max, v);
        }
        if (max == 0) {
            return null;
        }
        List<CarteParkour> premieres = new ArrayList<>();
        for (CarteParkour c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
