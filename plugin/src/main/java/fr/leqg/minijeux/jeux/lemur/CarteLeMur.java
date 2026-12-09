package fr.leqg.minijeux.jeux.lemur;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du Mur (logique pure, testée) : leur nom, leur icône, de quoi sont faits leurs murs, ce qu'on dit d'un
 * joueur qui tombe, le nom de leurs quatre portes, et le choix de la carte d'une partie (vote, réglages ou hasard).
 */
public enum CarteLeMur {

    STUDIO("studio", "Le Plateau télé", "Le studio de l'émission du QG : gradins, public, projecteurs, et la piscine"
            + " en dessous.", Material.LIGHT_BLUE_CONCRETE, "est tombé dans la piscine",
            List.of("pink_concrete", "orange_concrete", "magenta_concrete", "red_concrete", "purple_concrete",
                    "blue_concrete"),
            List.of("magenta_concrete", "red_concrete", "purple_concrete", "orange_concrete", "magenta_concrete",
                    "purple_concrete"), "white_concrete",
            new String[]{"par la porte violette", "par la porte bleue", "par la porte rouge", "par la porte verte"}),
    DOCKS("docks", "Le Quai des Docks", "Un ponton au-dessus de la mer, entre les grues et les conteneurs, au coucher"
            + " du soleil.", Material.SPRUCE_PLANKS, "est tombé à l'eau",
            List.of("dark_oak_planks", "spruce_planks", "dark_oak_planks", "spruce_planks"),
            List.of("spruce_planks", "dark_oak_planks", "stripped_spruce_wood", "stripped_dark_oak_wood"),
            "red_concrete",
            new String[]{"par le conteneur rouge", "par le conteneur bleu", "par le conteneur vert",
                    "par le conteneur orange"}),
    TEMPLE("temple", "Le Temple dans les nuages", "Un temple de quartz et d'or qui flotte au-dessus des nuages.",
            Material.QUARTZ_BLOCK, "est tombé dans les nuages",
            List.of("red_terracotta", "purpur_block", "dark_prismarine", "orange_terracotta"),
            List.of("terracotta", "magenta_terracotta", "prismarine_bricks", "red_terracotta"), "gold_block",
            new String[]{"par la porte du soleil", "par la porte du ciel", "par la porte de l'aube",
                    "par la porte de la mer"});

    /**
     * Les murs ne prennent jamais ces couleurs : ce sont celles de l'aperçu au sol et du tour des trous (vert debout,
     * jaune accroupi, bleu en sautant), qu'il faut voir d'un coup d'œil.
     */
    static final List<String> COULEURS_INTERDITES = List.of("lime", "green", "yellow", "light_blue", "cyan");

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;
    private final String chute;
    private final List<String> murs;
    private final List<String> motifs;
    private final String bord;
    private final String[] portes;

    CarteLeMur(String id, String nom, String description, Material icone, String chute, List<String> murs,
               List<String> motifs, String bord, String[] portes) {
        this.id = id;
        this.nom = nom;
        this.description = description;
        this.icone = icone;
        this.chute = chute;
        this.murs = List.copyOf(murs);
        this.motifs = List.copyOf(motifs);
        this.bord = bord;
        this.portes = portes;
    }

    public String id() {
        return id;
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

    /** « est tombé à l'eau ». */
    public String chute() {
        return chute;
    }

    /** Le bloc des murs de cette vague (ils changent de couleur d'une vague à l'autre). */
    public String mur(int vague) {
        return murs.get(Math.floorMod(vague - 1, murs.size()));
    }

    /** Le bloc des bandes en biais du mur de cette vague (un motif, pour que le mur ne soit pas tout uni). */
    public String motif(int vague) {
        return motifs.get(Math.floorMod(vague - 1, motifs.size()));
    }

    /** Le bloc du cadre du mur (les deux colonnes du bord et la rangée du haut). */
    public String bord() {
        return bord;
    }

    /** « par la porte rouge » : d'où vient un mur de ce côté. */
    public String porte(Sens s) {
        return portes[s.ordinal()];
    }

    /** La carte dessinée (logique pure : hors du thread principal). */
    public Arene dessiner(int joueurs, long graine) {
        return switch (this) {
            case STUDIO -> DessinStudio.dessiner(joueurs, graine);
            case DOCKS -> DessinDocks.dessiner(joueurs, graine);
            case TEMPLE -> DessinTemple.dessiner(joueurs, graine);
        };
    }

    private static final Map<String, CarteLeMur> AUTRES_NOMS = Map.of(
            "plateau", STUDIO, "plateau tele", STUDIO, "plateau télé", STUDIO, "tele", STUDIO, "télé", STUDIO,
            "quai", DOCKS, "quai des docks", DOCKS, "dock", DOCKS,
            "temple dans les nuages", TEMPLE, "nuages", TEMPLE);

    /** « studio », « Le Quai des Docks », « le temple »… → la carte, ou null. */
    public static @Nullable CarteLeMur lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT);
        for (String art : new String[]{"le ", "la ", "les ", "l'"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteLeMur c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        return AUTRES_NOMS.get(n);
    }

    /** La carte d'une partie : celle voulue (vote, admin), sinon celle des réglages, sinon au hasard (graine). */
    public static CarteLeMur choisir(@Nullable CarteLeMur reglage, @Nullable CarteLeMur voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        CarteLeMur[] all = values();
        return all[new SplittableRandom(graine ^ 0x4C454D55L).nextInt(all.length)];
    }

    /** La carte la plus votée (à égalité, tirée au sort d'après la graine) ; null sans vote. */
    public static @Nullable CarteLeMur depouiller(Map<?, CarteLeMur> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteLeMur c : votes.values()) {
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
        List<CarteLeMur> premieres = new ArrayList<>();
        for (CarteLeMur c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
