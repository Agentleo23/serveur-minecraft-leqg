package fr.leqg.minijeux.jeux.defense;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes de la Défense du QG (logique pure, testée) : leur nom et le choix de la carte d'une partie. En
 * automatique : la carte la plus votée par la file, sinon une au hasard (d'après la graine).
 */
public enum CarteDefense {

    QG("qg", "Le QG assiégé", "au QG assiégé", "Le grand hall du QG, ses deux ailes et sa cour fermée par un"
            + " rempart : les morts sortent des portes et des cryptes.", Material.STONE_BRICKS),
    VILLAGE("village", "Le Village du QG", "au Village du QG", "La place du village, la nuit : les monstres arrivent par"
            + " les rues, les champs et le cimetière.", Material.LANTERN),
    BASE("base", "La Base enneigée", "à la Base enneigée", "Une base de recherche dans la montagne : les monstres"
            + " sortent des grottes de glace.", Material.SNOW_BLOCK);

    private final String id;
    private final String nom;
    private final String lieu;
    private final String description;
    private final Material icone;

    CarteDefense(String id, String nom, String lieu, String description, Material icone) {
        this.id = id;
        this.nom = nom;
        this.lieu = lieu;
        this.description = description;
        this.icone = icone;
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    /** « au QG assiégé », « à la Base enneigée ». */
    public String lieu() {
        return lieu;
    }

    public String description() {
        return description;
    }

    public Material icone() {
        return icone;
    }

    /** La carte dessinée (logique pure : hors du thread principal). */
    public PlanDefense dessiner(long graine) {
        return switch (this) {
            case QG -> DessinQG.dessiner(graine);
            case VILLAGE -> DessinVillage.dessiner(graine);
            case BASE -> DessinBase.dessiner(graine);
        };
    }

    /** « qg », « Le QG assiégé », « le village », « base »… → la carte, ou null. */
    public static @Nullable CarteDefense lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = java.text.Normalizer.normalize(s.strip().toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        for (String art : new String[]{"les ", "le ", "la ", "l'", "l’"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteDefense c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        if (n.startsWith("qg") || n.startsWith("siege") || n.startsWith("assiege") || n.startsWith("hall")) {
            return QG;
        }
        if (n.startsWith("village") || n.startsWith("nuit")) {
            return VILLAGE;
        }
        if (n.startsWith("base") || n.startsWith("neige") || n.startsWith("enneige") || n.startsWith("montagne")) {
            return BASE;
        }
        return null;
    }

    /**
     * La carte d'une partie.
     *
     * @param reglage la carte des réglages (null : automatique)
     * @param voulue  la carte d'un vote ou d'un admin pour cette partie (null : aucune)
     * @param graine  la graine de la partie (même graine, même tirage)
     */
    public static CarteDefense choisir(@Nullable CarteDefense reglage, @Nullable CarteDefense voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        return values()[new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(values().length)];
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteDefense depouiller(Map<?, CarteDefense> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteDefense c : votes.values()) {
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
        List<CarteDefense> premieres = new ArrayList<>();
        for (CarteDefense c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
