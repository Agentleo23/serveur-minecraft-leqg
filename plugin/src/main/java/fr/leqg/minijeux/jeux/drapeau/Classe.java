package fr.leqg.minijeux.jeux.drapeau;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Les classes de la Capture du drapeau (logique pure) : chacune a son équipement, donné au départ et à chaque
 * réapparition ({@link Objets#equiper}). On en change au menu (l'étoile de la barre d'objets) ; le changement compte à la
 * prochaine réapparition, ou tout de suite si on est dans sa zone de départ.
 */
public enum Classe {

    GUERRIER("guerrier", "Guerrier", Material.IRON_SWORD, "<white>", List.of("Épée en fer, casque et jambières en fer,",
            "plastron renforcé (Protection II).",
            "Solide au corps à corps : il défend la base", "et escorte le porteur.")),
    ARCHER("archer", "Archer", Material.BOW, "<yellow>", List.of("Arc, 24 flèches, épée en pierre.",
            "Il arrête le porteur ennemi de loin.")),
    ECLAIREUR("eclaireur", "Éclaireur", Material.FEATHER, "<aqua>", List.of("Rapide (Vitesse I), épée en pierre,",
            "peu d'armure : il court voler le drapeau.")),
    CONSTRUCTEUR("constructeur", "Constructeur", Material.WHITE_WOOL, "<gold>", List.of("48 blocs de laine, une hache en pierre,",
            "des cisailles : il bouche les passages", "et bâtit des murs."));

    private final String id;
    private final String nom;
    private final Material icone;
    private final String couleur;
    private final List<String> description;

    Classe(String id, String nom, Material icone, String couleur, List<String> description) {
        this.id = id;
        this.nom = nom;
        this.icone = icone;
        this.couleur = couleur;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public Material icone() {
        return icone;
    }

    /** La couleur MiniMessage du nom (« <aqua> »). */
    public String couleur() {
        return couleur;
    }

    public List<String> description() {
        return description;
    }

    /** « archer », « Éclaireur », « eclaireur »… → la classe, ou null. */
    public static @Nullable Classe lire(@Nullable String s) {
        if (s == null) {
            return null;
        }
        String n = s.strip().toLowerCase(Locale.ROOT).replace('é', 'e').replace('É', 'e');
        for (Classe c : values()) {
            if (c.id.equals(n)) {
                return c;
            }
        }
        return null;
    }
}
