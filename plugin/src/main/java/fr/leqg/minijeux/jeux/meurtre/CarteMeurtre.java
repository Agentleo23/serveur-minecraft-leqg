package fr.leqg.minijeux.jeux.meurtre;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du Meurtre au QG (logique pure, testée) : leur nom, leur icône, et le choix de la carte d'une partie. En
 * automatique, la carte la plus votée par la file, sinon une au hasard (d'après la graine) ; l'admin peut aussi en
 * imposer une (réglages, ou au lancement).
 */
public enum CarteMeurtre {

    MANOIR("manoir", "Le Manoir du QG", "Un grand manoir la nuit : bibliothèque, salle de bal, cuisine, cave, grenier"
            + " et jardin.", Material.DARK_OAK_DOOR),
    TRAIN("train", "Le Train de nuit", "Un train arrêté dans une gare sous la neige : voitures-lits, voiture-restaurant,"
            + " toit et quai.", Material.MINECART),
    BASE("base", "La Base secrète", "Un labo caché sous la montagne : salle de contrôle, réacteur, passerelles et"
            + " couloirs de métal.", Material.SCULK_SENSOR);

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;

    CarteMeurtre(String id, String nom, String description, Material icone) {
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
    public CarteDessinee dessiner(long graine) {
        return switch (this) {
            case MANOIR -> DessinManoir.dessiner(graine);
            case TRAIN -> DessinTrain.dessiner(graine);
            case BASE -> DessinBase.dessiner(graine);
        };
    }

    /** « manoir », « Le Manoir du QG », « le train », « base secrète »… → la carte, ou null. */
    public static @Nullable CarteMeurtre lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT);
        for (String art : new String[]{"le ", "la ", "l'"}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteMeurtre c : values()) {
            if (c.id.equals(n) || c.nom.toLowerCase(Locale.ROOT).equals(s.strip().toLowerCase(Locale.ROOT))) {
                return c;
            }
        }
        if (n.startsWith("manoir")) {
            return MANOIR;
        }
        if (n.startsWith("train")) {
            return TRAIN;
        }
        if (n.startsWith("base")) {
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
    public static CarteMeurtre choisir(@Nullable CarteMeurtre reglage, @Nullable CarteMeurtre voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        CarteMeurtre[] all = values();
        return all[new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(all.length)];
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteMeurtre depouiller(Map<?, CarteMeurtre> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteMeurtre c : votes.values()) {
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
        List<CarteMeurtre> premieres = new ArrayList<>();
        for (CarteMeurtre c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
