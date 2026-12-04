package fr.leqg.minijeux.jeux.blockparty;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Les bonus qui apparaissent parfois sur la piste pendant la danse (logique pure) : le premier qui marche dessus le
 * ramasse.
 */
public enum Bonus {

    /** Saut boosté pendant 10 secondes. */
    SAUT("saut", "Super saut", "tu sautes bien plus haut pendant 10 secondes", Material.RABBIT_FOOT, "#7cff7c"),
    /** Vitesse pendant 10 secondes. */
    VITESSE("vitesse", "Vitesse", "tu cours plus vite pendant 10 secondes", Material.SUGAR, "#ffffff"),
    /** Un double saut (appuie deux fois sur Espace), même en tombant. */
    DOUBLE_SAUT("double-saut", "Double saut", "appuie deux fois sur Espace pour bondir, même en tombant",
            Material.FEATHER, "#bfe8ff"),
    /** Les autres joueurs sont ralentis 4 secondes. */
    GEL("gel", "Gel", "les autres sont ralentis pendant 4 secondes", Material.BLUE_ICE, "#8fd8ff"),
    /** À la prochaine chute du sol, les carrés autour de toi disparaissent 2 secondes plus tard. */
    SURSIS("sursis", "Sursis", "à la prochaine chute, les carrés autour de toi tiennent 2 secondes de plus",
            Material.CLOCK, "#ffd36e");

    private final String id;
    private final String nom;
    private final String effet;
    private final Material icone;
    private final String teinte;

    Bonus(String id, String nom, String effet, Material icone, String teinte) {
        this.id = id;
        this.nom = nom;
        this.effet = effet;
        this.icone = icone;
        this.teinte = teinte;
    }

    public String id() {
        return id;
    }

    /** « Super saut ». */
    public String nom() {
        return nom;
    }

    /** Ce qu'il fait, après « Super saut : ». */
    public String effet() {
        return effet;
    }

    public Material icone() {
        return icone;
    }

    /** Couleur des textes (#rrggbb). */
    public String teinte() {
        return teinte;
    }

    public static @Nullable Bonus lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT).replace('_', '-').replace(' ', '-');
        for (Bonus b : values()) {
            if (b.id.equals(n)) {
                return b;
            }
        }
        return null;
    }
}
