package fr.leqg.minijeux.jeux.dessine;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Les salles du Dessine et devine (logique pure, testée) : trois cartes dessinées par le code, chacune avec le même
 * grand tableau de 32 × 18 cases face aux gradins. Au vote : la plus demandée, sinon une au hasard.
 */
public enum CarteDessine {

    ATELIER("atelier", "L'Atelier du QG", "dans l'Atelier du QG", "Un atelier d'artiste sous une grande verrière :"
            + " chevalets, pots de peinture et gradins en bois autour de la toile géante.", Material.PAINTING),
    CINEMA("cinema", "Le Cinéma du QG", "au Cinéma du QG", "Fauteuils rouges en gradins, rideaux de velours : le"
            + " grand écran devient le tableau.", Material.RED_CARPET),
    CLASSE("classe", "La Salle de classe", "dans la Salle de classe", "Un amphi lumineux, des pupitres en gradins et"
            + " le grand tableau blanc du professeur.", Material.BOOK);

    private final String id;
    private final String nom;
    private final String lieu;
    private final String description;
    private final Material icone;

    CarteDessine(String id, String nom, String lieu, String description, Material icone) {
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

    /** « dans l'Atelier du QG ». */
    public String lieu() {
        return lieu;
    }

    public String description() {
        return description;
    }

    public Material icone() {
        return icone;
    }

    /** La salle dessinée (logique pure : hors du thread principal). */
    public PlanDessine dessiner(long graine) {
        return switch (this) {
            case ATELIER -> DessinAtelier.dessiner(graine);
            case CINEMA -> DessinCinema.dessiner(graine);
            case CLASSE -> DessinClasse.dessiner(graine);
        };
    }

    /** « atelier », « Le Cinéma », « classe »… → la carte, ou null. */
    public static @Nullable CarteDessine lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = Devinette.simple(s);
        for (String art : List.of("l ", "le ", "la ", "les ")) {
            if (n.startsWith(art)) {
                n = n.substring(art.length()).strip();
            }
        }
        for (CarteDessine c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        if (n.startsWith("atelier")) {
            return ATELIER;
        }
        if (n.startsWith("cinema")) {
            return CINEMA;
        }
        if (n.startsWith("classe") || n.startsWith("salle de classe") || n.startsWith("ecole")) {
            return CLASSE;
        }
        return null;
    }

    /** La carte d'une partie : celle voulue (vote ou admin), sinon celle des réglages, sinon au hasard. */
    public static CarteDessine choisir(@Nullable CarteDessine reglage, @Nullable CarteDessine voulue, long graine) {
        if (voulue != null) {
            return voulue;
        }
        if (reglage != null) {
            return reglage;
        }
        return values()[new SplittableRandom(graine ^ 0x5DEECE66DL).nextInt(values().length)];
    }

    /** Le résultat d'un vote : la plus demandée (à égalité, au hasard parmi les premières) ; null sans vote. */
    public static @Nullable CarteDessine depouiller(Map<?, CarteDessine> votes, long graine) {
        int[] voix = new int[values().length];
        for (CarteDessine c : votes.values()) {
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
        java.util.List<CarteDessine> premieres = new java.util.ArrayList<>();
        for (CarteDessine c : values()) {
            if (voix[c.ordinal()] == max) {
                premieres.add(c);
            }
        }
        return premieres.get(new SplittableRandom(graine ^ 0x2545F4914F6CDD1DL).nextInt(premieres.size()));
    }

    /** Le nom en minuscules pour une phrase (« l'atelier »). */
    public String court() {
        return nom.toLowerCase(Locale.ROOT);
    }
}
