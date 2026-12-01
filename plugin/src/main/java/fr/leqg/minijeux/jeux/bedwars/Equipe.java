package fr.leqg.minijeux.jeux.bedwars;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;

import java.util.List;
import java.util.Locale;

/**
 * Les équipes du BedWars, dans l'ordre où elles sont formées (deux équipes : Rouge contre Bleue). Leur nom s'accorde
 * avec « équipe » (« l'équipe Bleue », « l'équipe Blanche »), leur couleur se retrouve partout : laine, lit, bannières, armure, tableau.
 */
public enum Equipe {
    ROUGE("Rouge", "red", NamedTextColor.RED, "red", Color.fromRGB(0xB02E26)),
    BLEUE("Bleue", "blue", NamedTextColor.BLUE, "blue", Color.fromRGB(0x3C44AA)),
    VERTE("Verte", "green", NamedTextColor.GREEN, "lime", Color.fromRGB(0x5EA918)),
    JAUNE("Jaune", "yellow", NamedTextColor.YELLOW, "yellow", Color.fromRGB(0xFED83D)),
    VIOLETTE("Violette", "light_purple", NamedTextColor.LIGHT_PURPLE, "purple", Color.fromRGB(0x8932B8)),
    ORANGE("Orange", "gold", NamedTextColor.GOLD, "orange", Color.fromRGB(0xF9801D)),
    CYAN("Cyan", "dark_aqua", NamedTextColor.DARK_AQUA, "cyan", Color.fromRGB(0x169C9C)),
    BLANCHE("Blanche", "white", NamedTextColor.WHITE, "white", Color.fromRGB(0xF9FFFE));

    /** Huit équipes au plus (une base chacune sur la grande carte ; six sur le QG, quatre au camping). */
    public static final int MAX = values().length;

    private final String nom;
    private final String balise;
    private final NamedTextColor couleur;
    private final String teinte;
    private final Color cuir;

    Equipe(String nom, String balise, NamedTextColor couleur, String teinte, Color cuir) {
        this.nom = nom;
        this.balise = balise;
        this.couleur = couleur;
        this.teinte = teinte;
        this.cuir = cuir;
    }

    /** « Bleue » (accordé avec « équipe »). */
    public String nom() {
        return nom;
    }

    /** « l'équipe Bleue ». */
    public String deLEquipe() {
        return "l'équipe " + nom;
    }

    /** La couleur MiniMessage (« blue ») : {@code "<" + balise() + ">"}. */
    public String balise() {
        return balise;
    }

    /** « <blue>Bleue</blue> ». */
    public String nomEnCouleur() {
        return "<" + balise + ">" + nom + "</" + balise + ">";
    }

    /** La première lettre, en couleur, pour le tableau et les noms (« R », « B »…). */
    public String lettre() {
        return nom.substring(0, 1);
    }

    public NamedTextColor couleur() {
        return couleur;
    }

    /** La teinte des blocs de Minecraft (« red », « lime »…). */
    public String teinte() {
        return teinte;
    }

    /** Couleur de l'armure en cuir. */
    public Color cuir() {
        return cuir;
    }

    /** Un bloc coloré de l'équipe : {@code bloc("wool")} → laine rouge. */
    public Material bloc(String sorte) {
        return Material.valueOf((teinte + "_" + sorte).toUpperCase(Locale.ROOT));
    }

    public Material laine() {
        return bloc("wool");
    }

    public Material lit() {
        return bloc("bed");
    }

    public Material verre() {
        return bloc("stained_glass");
    }

    /** Les {@code n} premières équipes. */
    public static List<Equipe> premieres(int n) {
        Equipe[] all = values();
        return List.of(all).subList(0, Math.max(0, Math.min(n, all.length)));
    }
}
