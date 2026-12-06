package fr.leqg.minijeux.jeux.tntrun;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du TNT Run (logique pure, testée) : leur nom, leur icône, et le choix de la carte d'une partie. En
 * automatique, la carte la plus votée par la file, sinon une au hasard (d'après la graine) ; l'admin peut aussi en
 * imposer une (réglages, ou au lancement).
 */
public enum CarteTntRun {

    QG("qg", "Le QG", "Des étages aux couleurs du QG, au-dessus du jardin et de l'enseigne LEQG.",
            Material.LIGHT_BLUE_CONCRETE_POWDER),
    MINE("mine", "La Mine", "Sable, gravier et TNT au fond d'une immense caverne éclairée.", Material.LANTERN),
    NUAGES("nuages", "Les Nuages", "Des étages en nuages au coucher du soleil, entre les montgolfières.",
            Material.WHITE_WOOL);

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;

    CarteTntRun(String id, String nom, String description, Material icone) {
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
    public Arene dessiner(int joueurs, int etages, long graine) {
        return switch (this) {
            case QG -> DessinQG.dessiner(joueurs, etages, graine);
            case MINE -> DessinMine.dessiner(joueurs, etages, graine);
            case NUAGES -> DessinNuages.dessiner(joueurs, etages, graine);
        };
    }

    /** Le décor seul, sans les étages ni le mur invisible (pour les tests). */
    Arene decorSeul(int joueurs, int etages, long graine) {
        return switch (this) {
            case QG -> DessinQG.dessiner(joueurs, etages, graine, false);
            case MINE -> DessinMine.dessiner(joueurs, etages, graine, false);
            case NUAGES -> DessinNuages.dessiner(joueurs, etages, graine, false);
        };
    }

    /** « qg », « La Mine », « les nuages », « nuage »… → la carte, ou null. */
    public static @Nullable CarteTntRun lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT);
        for (String art : new String[]{"le ", "la ", "les "}) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteTntRun c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        return n.equals("nuage") ? NUAGES : null;
    }

    /**
     * La carte d'une partie.
     *
     * @param reglage la carte des réglages (null : automatique)
     * @param voulue  la carte d'un vote ou d'un admin pour cette partie (null : aucune)
     * @param graine  la graine de la partie (même graine, même tirage)
     */
    public static CarteTntRun choisir(@Nullable CarteTntRun reglage, @Nullable CarteTntRun voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        CarteTntRun[] all = values();
        return all[new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(all.length)];
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote.
     */
    public static @Nullable CarteTntRun depouiller(Map<?, CarteTntRun> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteTntRun c : votes.values()) {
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
        List<CarteTntRun> premieres = new ArrayList<>();
        for (CarteTntRun c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
