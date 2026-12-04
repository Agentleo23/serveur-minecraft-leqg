package fr.leqg.minijeux.jeux.cachecache;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du Cache-cache déguisé (logique pure, testée) : leur nom, leur icône, et le choix de la carte d'une
 * partie. En automatique, la carte la plus votée par la file, sinon une au hasard (d'après la graine) ; l'admin peut
 * aussi en imposer une (réglages, ou au lancement).
 */
public enum CarteCacheCache {

    VILLAGE("village", "Le Village du QG", "Un village en fête : marché plein de tonneaux, ferme et sa grange à foin,"
            + " forge, auberge à étage et moulin.", Material.HAY_BLOCK),
    MANOIR("manoir", "Le Manoir hanté", "Un manoir à citrouilles une nuit d'Halloween : bibliothèque sur deux étages,"
            + " cuisine, cave, grenier et jardin.", Material.JACK_O_LANTERN),
    ENTREPOT("entrepot", "L'Entrepôt du QG", "Un immense entrepôt : rayonnages de caisses, mezzanines, bureaux,"
            + " quai de chargement et ateliers.", Material.BARREL);

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;

    CarteCacheCache(String id, String nom, String description, Material icone) {
        this.id = id;
        this.nom = nom;
        this.description = description;
        this.icone = icone;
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

    /** La carte dessinée (logique pure : hors du thread principal). */
    public PlanCache dessiner(long graine) {
        return switch (this) {
            case VILLAGE -> DessinVillage.dessiner(graine);
            case MANOIR -> DessinManoirHante.dessiner(graine);
            case ENTREPOT -> DessinEntrepot.dessiner(graine);
        };
    }

    /** « village », « Le Manoir hanté », « l'entrepôt »… → la carte, ou null. */
    public static @Nullable CarteCacheCache lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT).replace('ô', 'o');
        for (String art : new String[]{"le ", "la ", "l'", "l’"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteCacheCache c : values()) {
            if (c.id.equals(n) || c.nom.toLowerCase(Locale.ROOT).equals(s.strip().toLowerCase(Locale.ROOT))) {
                return c;
            }
        }
        if (n.startsWith("village")) {
            return VILLAGE;
        }
        if (n.startsWith("manoir")) {
            return MANOIR;
        }
        if (n.startsWith("entrepot")) {
            return ENTREPOT;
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
    public static CarteCacheCache choisir(@Nullable CarteCacheCache reglage, @Nullable CarteCacheCache voulue,
                                          long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        CarteCacheCache[] all = values();
        return all[new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(all.length)];
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteCacheCache depouiller(Map<?, CarteCacheCache> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteCacheCache c : votes.values()) {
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
        List<CarteCacheCache> premieres = new ArrayList<>();
        for (CarteCacheCache c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
