package fr.leqg.minijeux.jeux.dessine;

import org.bukkit.Material;

/**
 * Les 16 couleurs de la palette du Dessine et devine (le béton de Minecraft : des couleurs franches, sans texture qui
 * brouille le dessin). La première, le blanc, est le fond du tableau : la gomme peint en blanc.
 */
public enum Couleur {

    BLANC("Blanc", "white", "white"),
    GRIS_CLAIR("Gris clair", "light_gray", "gray"),
    GRIS("Gris", "gray", "dark_gray"),
    NOIR("Noir", "black", "black"),
    MARRON("Marron", "brown", "#8b5a2b"),
    ROUGE("Rouge", "red", "red"),
    ORANGE("Orange", "orange", "gold"),
    JAUNE("Jaune", "yellow", "yellow"),
    VERT_CLAIR("Vert clair", "lime", "green"),
    VERT("Vert", "green", "dark_green"),
    CYAN("Cyan", "cyan", "dark_aqua"),
    BLEU_CLAIR("Bleu clair", "light_blue", "aqua"),
    BLEU("Bleu", "blue", "blue"),
    VIOLET("Violet", "purple", "dark_purple"),
    MAGENTA("Magenta", "magenta", "light_purple"),
    ROSE("Rose", "pink", "#ff9ecb");

    /** Le fond du tableau (et la couleur de la gomme). */
    public static final Couleur FOND = BLANC;

    private final String nom;
    private final String mc;
    private final String balise;

    Couleur(String nom, String mc, String balise) {
        this.nom = nom;
        this.mc = mc;
        this.balise = balise;
    }

    /** « Rouge ». */
    public String nom() {
        return nom;
    }

    /** La couleur de Minecraft (« light_blue »). */
    public String mc() {
        return mc;
    }

    /** La balise MiniMessage pour écrire le nom dans sa couleur (« red », « #8b5a2b »). */
    public String balise() {
        return balise;
    }

    /** « Rouge » écrit en rouge (MiniMessage). */
    public String enCouleur() {
        // le carré à la couleur, le nom lisible sur tous les fonds (« Noir » en noir ne se lisait pas)
        String carre = this == NOIR ? "dark_gray" : balise;
        return "<" + carre + ">■</" + carre + "> <white>" + nom + "</white>";
    }

    /** Le bloc du tableau (« minecraft:red_concrete »). */
    public String bloc() {
        return "minecraft:" + mc + "_concrete";
    }

    public Material materiau() {
        return Material.valueOf(mc.toUpperCase(java.util.Locale.ROOT) + "_CONCRETE");
    }

    /** La teinture de cette couleur (le pinceau dans la main). */
    public Material teinture() {
        return Material.valueOf(mc.toUpperCase(java.util.Locale.ROOT) + "_DYE");
    }

    /** La laine de cette couleur (la palette). */
    public Material laine() {
        return Material.valueOf(mc.toUpperCase(java.util.Locale.ROOT) + "_WOOL");
    }

    /** La couleur suivante (ou précédente, {@code pas} négatif), en boucle. */
    public Couleur suivante(int pas) {
        Couleur[] v = values();
        return v[Math.floorMod(ordinal() + pas, v.length)];
    }

    /** La couleur de ce numéro (0 à 15), le fond sinon. */
    public static Couleur de(int i) {
        Couleur[] v = values();
        return i >= 0 && i < v.length ? v[i] : FOND;
    }
}
