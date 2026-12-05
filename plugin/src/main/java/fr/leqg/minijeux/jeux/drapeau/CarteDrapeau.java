package fr.leqg.minijeux.jeux.drapeau;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes de la Capture du drapeau (logique pure, testée) : leur nom et le choix de la carte d'une partie. En
 * automatique : la carte la plus votée par la file, sinon une au hasard (d'après la graine). Toutes les cartes sont
 * parfaitement symétriques (la moitié bleue est la moitié rouge tournée d'un demi-tour) : aucune équipe n'est avantagée.
 */
public enum CarteDrapeau {

    FORTS("forts", "Les Deux Forts", "aux Deux Forts", "Deux châteaux face à face, une rivière, trois ponts et la forêt"
            + " au milieu.", Material.STONE_BRICKS),
    VILLE("ville", "La Ville du QG", "dans la Ville du QG", "Avenue, ruelles, toits reliés et métro : la ville"
            + " des LEQG au coucher du soleil.", Material.BRICKS),
    CANYON("canyon", "Le Canyon", "dans le Canyon", "Mesas rouges, ponts de corde au-dessus du ravin"
            + " et rivière tout au fond. Gare aux chutes : seule l'eau les amortit !",
            Material.RED_SANDSTONE);

    private final String id;
    private final String nom;
    private final String lieu;
    private final String description;
    private final Material icone;

    CarteDrapeau(String id, String nom, String lieu, String description, Material icone) {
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

    /** « aux Deux Forts », « dans le Canyon ». */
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
    public PlanDrapeau dessiner(long graine) {
        return switch (this) {
            case FORTS -> DessinForts.dessiner(graine);
            case VILLE -> DessinVille.dessiner(graine);
            case CANYON -> DessinCanyon.dessiner(graine);
        };
    }

    /** « forts », « Les Deux Forts », « la ville », « canyon »… → la carte, ou null. */
    public static @Nullable CarteDrapeau lire(@Nullable String s) {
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
        for (CarteDrapeau c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        if (n.startsWith("deux forts") || n.startsWith("fort") || n.startsWith("chateau")) {
            return FORTS;
        }
        if (n.startsWith("ville")) {
            return VILLE;
        }
        if (n.startsWith("canyon") || n.startsWith("mesa")) {
            return CANYON;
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
    public static CarteDrapeau choisir(@Nullable CarteDrapeau reglage, @Nullable CarteDrapeau voulue, long graine) {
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
    public static @Nullable CarteDrapeau depouiller(Map<?, CarteDrapeau> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteDrapeau c : votes.values()) {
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
        List<CarteDrapeau> premieres = new ArrayList<>();
        for (CarteDrapeau c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
