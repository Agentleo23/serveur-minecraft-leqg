package fr.leqg.minijeux.jeux.bedwars;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les cartes du BedWars (logique pure, testée) : leur nom, combien de bases elles peuvent avoir, et le choix de la
 * carte d'une partie. En automatique, la grande carte dès qu'il y a du monde (7 joueurs et plus par défaut), sinon le
 * QG ou le Camping tiré au sort ; un vote au salon passe devant le tirage ; l'admin peut aussi imposer une carte.
 */
public enum CarteBedWars {

    QG("qg", "Le QG", "Des îles en fleurs autour de la grande tour « QG » des LEQG.", Material.CHERRY_SAPLING, 6),
    CAMPING("camping", "Le Camping", "Caravanes, feux de camp et lac : les vacances entre potes (2 à 4 bases).",
            Material.CAMPFIRE, 4),
    GRANDE("grande", "Le Festival", "La grande carte : huit bases autour de la scène du festival LEQG.",
            Material.JUKEBOX, 8);

    private final String id;
    private final String nom;
    private final String description;
    private final Material icone;
    private final int basesMax;

    CarteBedWars(String id, String nom, String description, Material icone, int basesMax) {
        this.id = id;
        this.nom = nom;
        this.description = description;
        this.icone = icone;
        this.basesMax = basesMax;
    }

    /** L'identifiant des réglages (« qg », « camping », « grande »). */
    public String id() {
        return id;
    }

    /** Le nom affiché (« Le Camping »). */
    public String nom() {
        return nom;
    }

    public String description() {
        return description;
    }

    public Material icone() {
        return icone;
    }

    /** Bases au plus sur cette carte. */
    public int basesMax() {
        return basesMax;
    }

    /** La carte dessinée pour {@code equipes} équipes (1 à {@link #basesMax()}). */
    public CarteQG dessiner(int equipes, long graine) {
        return switch (this) {
            case QG -> CarteQG.dessiner(equipes, graine);
            case CAMPING -> CarteCamping.dessiner(equipes, graine);
            case GRANDE -> CarteFestival.dessiner(equipes, graine);
        };
    }

    /** « qg », « Camping », « le festival », « grande »… → la carte, ou null. */
    public static @Nullable CarteBedWars lire(String s) {
        String n = s.strip().toLowerCase(Locale.ROOT).replace('é', 'e');
        if (n.startsWith("le ")) {
            n = n.substring(3);
        }
        for (CarteBedWars c : values()) {
            if (c.id.equals(n) || c.nom.toLowerCase(Locale.ROOT).replace('é', 'e').equals("le " + n)) {
                return c;
            }
        }
        return n.equals("festival") ? GRANDE : null;
    }

    /**
     * La carte d'une partie.
     *
     * @param reglage    la carte des réglages (null : automatique)
     * @param voulue     la carte d'un vote ou d'un admin pour cette partie (null : aucune)
     * @param joueurs    joueurs de la partie
     * @param equipes    équipes qu'il faudrait sans limite de bases (le Camping n'est tiré que s'il en a assez)
     * @param grandeDes  en automatique, la grande carte à partir de ce nombre de joueurs
     * @param graine     la graine de la partie (le tirage au sort en dépend : même graine, même carte)
     */
    public static CarteBedWars choisir(@Nullable CarteBedWars reglage, @Nullable CarteBedWars voulue, int joueurs,
                                       int equipes, int grandeDes, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        if (joueurs >= grandeDes) {
            return GRANDE;
        }
        if (equipes > CAMPING.basesMax) {
            return QG;
        }
        return new SplittableRandom(graine ^ 0x6C8E9CF570932BD5L).nextBoolean() ? QG : CAMPING;
    }

    /**
     * Le résultat d'un vote : la carte la plus demandée (à égalité, tirée au sort parmi les premières, d'après la
     * graine) ; null sans aucun vote (« au hasard » ne compte pas).
     */
    public static @Nullable CarteBedWars depouiller(Map<?, CarteBedWars> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteBedWars c : votes.values()) {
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
        List<CarteBedWars> premieres = new ArrayList<>();
        for (CarteBedWars c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }
}
