package fr.leqg.minijeux.jeux.deathrun;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du Death Run (logique pure, testée) : leur nom, leur icône, et le choix de la carte d'une partie. En
 * automatique, la carte la plus votée par la file, sinon une au hasard (d'après la graine) ; l'admin peut aussi en
 * imposer une (réglages, ou au lancement).
 */
public enum CarteDeathRun {

    TEMPLE("temple", "Le Temple du QG", "Couloirs de grès et d'or, torches et pièges anciens, au cœur de la jungle.",
            Material.CHISELED_SANDSTONE),
    USINE("usine", "L'Usine du QG", "Tapis, presses, pistons et vapeur, sous les lumières de l'atelier.",
            Material.PISTON),
    GLACE("glace", "Le Château de glace", "Remparts gelés, glace qui glisse et stalactites, au coucher du soleil.",
            Material.PACKED_ICE);

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;

    CarteDeathRun(String id, String nom, String description, Material icone) {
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
    public Circuit dessiner(long graine) {
        return switch (this) {
            case TEMPLE -> DessinTemple.dessiner(graine);
            case USINE -> DessinUsine.dessiner(graine);
            case GLACE -> DessinGlace.dessiner(graine);
        };
    }

    /** « temple », « Le Temple du QG », « l'usine », « château »… → la carte, ou null. */
    public static @Nullable CarteDeathRun lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT);
        for (String art : new String[]{"le ", "la ", "les ", "l'", "l’"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteDeathRun c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        if (n.endsWith(" du qg")) {
            n = n.substring(0, n.length() - 6).strip();
        }
        for (CarteDeathRun c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        return switch (n) {
            case "château de glace", "chateau de glace", "château", "chateau", "glaces" -> GLACE;
            case "temples" -> TEMPLE;
            case "usines" -> USINE;
            default -> null;
        };
    }

    /**
     * La carte d'une partie.
     *
     * @param reglage la carte des réglages (null : automatique)
     * @param voulue  la carte d'un vote ou d'un admin pour cette partie (null : aucune)
     * @param graine  la graine de la partie (même graine, même tirage)
     */
    public static CarteDeathRun choisir(@Nullable CarteDeathRun reglage, @Nullable CarteDeathRun voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        CarteDeathRun[] all = values();
        return all[new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(all.length)];
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteDeathRun depouiller(Map<?, CarteDeathRun> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteDeathRun c : votes.values()) {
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
        List<CarteDeathRun> premieres = new ArrayList<>();
        for (CarteDeathRun c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
