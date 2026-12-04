package fr.leqg.minijeux.jeux.skywars;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du Sky Wars (logique pure, testée) : leur nom, leur nombre d'îles de départ, et le choix de la carte d'une
 * partie. En automatique : la carte la plus votée par la file, sinon une au hasard (d'après la graine) ; une carte qui
 * n'a pas assez d'îles pour tous les groupes est remplacée par la grande carte.
 */
public enum CarteSkyWars {

    ARCHIPEL("archipel", "L'Archipel du QG", "sur l'Archipel du QG", "La grande carte (12 îles) : prairies en fleurs,"
            + " maisonnettes du QG et, au centre, le petit QG fortifié.", Material.CHERRY_SAPLING, 12),
    VOLCANS("volcans", "Les Îles volcaniques", "sur les Îles volcaniques", "Basalte, magma et obsidienne dans la lumière"
            + " dorée du soir (8 îles) ; au centre, un volcan qui fume.", Material.MAGMA_BLOCK, 8),
    GLACES("glaces", "Le Royaume des glaces", "dans le Royaume des glaces", "Neige, sapins et igloos au crépuscule"
            + " (8 îles) ; au centre, le château de glace.", Material.BLUE_ICE, 8);

    private final String id;
    private final String nom;
    private final String lieu;
    private final String description;
    private final Material icone;
    private final int iles;

    CarteSkyWars(String id, String nom, String lieu, String description, Material icone, int iles) {
        this.id = id;
        this.nom = nom;
        this.lieu = lieu;
        this.description = description;
        this.icone = icone;
        this.iles = iles;
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    /** « sur l'Archipel du QG », « dans le Royaume des glaces ». */
    public String lieu() {
        return lieu;
    }

    public String description() {
        return description;
    }

    public Material icone() {
        return icone;
    }

    /** Îles de départ. */
    public int iles() {
        return iles;
    }

    /** La carte dessinée (logique pure : hors du thread principal). */
    public PlanSkyWars dessiner(long graine) {
        return switch (this) {
            case ARCHIPEL -> DessinArchipel.dessiner(graine);
            case VOLCANS -> DessinVolcans.dessiner(graine);
            case GLACES -> DessinGlaces.dessiner(graine);
        };
    }

    /** « archipel », « Les Îles volcaniques », « glace »… → la carte, ou null. */
    public static @Nullable CarteSkyWars lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT).replace('î', 'i').replace('é', 'e');
        for (String art : new String[]{"les ", "le ", "la ", "l'", "l’"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteSkyWars c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        if (n.startsWith("archipel")) {
            return ARCHIPEL;
        }
        if (n.startsWith("volcan") || n.startsWith("iles volcan")) {
            return VOLCANS;
        }
        if (n.startsWith("glace") || n.startsWith("royaume")) {
            return GLACES;
        }
        return null;
    }

    /**
     * La carte d'une partie.
     *
     * @param reglage la carte des réglages (null : automatique)
     * @param voulue  la carte d'un vote ou d'un admin pour cette partie (null : aucune)
     * @param groupes groupes de la partie (joueurs, ou équipes de deux) : une carte qui n'a pas assez d'îles est
     *                remplacée par la plus grande
     * @param graine  la graine de la partie (même graine, même tirage)
     */
    public static CarteSkyWars choisir(@Nullable CarteSkyWars reglage, @Nullable CarteSkyWars voulue, int groupes,
                                       long graine) {
        CarteSkyWars c = voulue != null ? voulue : reglage;
        if (c == null) {
            List<CarteSkyWars> assez = new ArrayList<>();
            for (CarteSkyWars x : values()) {
                if (x.iles >= groupes) {
                    assez.add(x);
                }
            }
            if (assez.isEmpty()) {
                return plusGrande();
            }
            return assez.get(new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(assez.size()));
        }
        return c.iles >= groupes ? c : plusGrande();
    }

    /** La carte qui a le plus d'îles. */
    public static CarteSkyWars plusGrande() {
        CarteSkyWars best = values()[0];
        for (CarteSkyWars c : values()) {
            if (c.iles > best.iles) {
                best = c;
            }
        }
        return best;
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteSkyWars depouiller(Map<?, CarteSkyWars> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteSkyWars c : votes.values()) {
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
        List<CarteSkyWars> premieres = new ArrayList<>();
        for (CarteSkyWars c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
