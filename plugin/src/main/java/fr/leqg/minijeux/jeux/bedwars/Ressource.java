package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.core.TextUtil;
import org.bukkit.Material;

/** Les ressources du BedWars, ramassées aux générateurs : la monnaie de la boutique et des améliorations. */
public enum Ressource {
    FER(Material.IRON_INGOT, "fer", "fer", "white"),
    OR(Material.GOLD_INGOT, "or", "or", "gold"),
    DIAMANT(Material.DIAMOND, "diamant", "diamants", "aqua"),
    EMERAUDE(Material.EMERALD, "émeraude", "émeraudes", "green");

    private final Material objet;
    private final String un;
    private final String plusieurs;
    private final String balise;

    Ressource(Material objet, String un, String plusieurs, String balise) {
        this.objet = objet;
        this.un = un;
        this.plusieurs = plusieurs;
        this.balise = balise;
    }

    public Material objet() {
        return objet;
    }

    /** « 4 fer », « 1 diamant », « 2 émeraudes ». */
    public String texte(int n) {
        return TextUtil.count(n, un, plusieurs);
    }

    /** « <gold>3 or</gold> ». */
    public String texteEnCouleur(int n) {
        return "<" + balise + ">" + texte(n) + "</" + balise + ">";
    }

    /** « Diamants », « Fer » (au pluriel, pour les titres). */
    public String titre() {
        return Character.toUpperCase(plusieurs.charAt(0)) + plusieurs.substring(1);
    }

    public String balise() {
        return balise;
    }

    /** La ressource d'un objet, ou null. */
    public static Ressource de(Material m) {
        for (Ressource r : values()) {
            if (r.objet == m) {
                return r;
            }
        }
        return null;
    }
}
