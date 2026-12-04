package fr.leqg.minijeux.jeux.blockparty;

import java.util.List;

/**
 * Les seize couleurs de la piste du Block Party (logique pure) : la teinte de Minecraft (« red »), le nom affiché
 * (« Rouge »), le nom avec son article (« le rouge », « l'orange ») et la couleur des textes. Rangées des plus faciles à
 * reconnaître aux plus trompeuses : les premières manches ne tirent que dans le début de la liste ; ensuite arrivent le
 * bleu clair à côté du cyan, le vert à côté du vert clair, le gris clair à côté du gris…
 */
public enum Couleur {

    ROUGE("red", "Rouge", "le rouge", "#ff4b3e"),
    BLEU("blue", "Bleu", "le bleu", "#5b7cff"),
    JAUNE("yellow", "Jaune", "le jaune", "#ffd83d"),
    VERT_CLAIR("lime", "Vert clair", "le vert clair", "#8fe03a"),
    BLANC("white", "Blanc", "le blanc", "#ffffff"),
    NOIR("black", "Noir", "le noir", "#6e6e6e"),
    ORANGE("orange", "Orange", "l'orange", "#ff9a2e"),
    VIOLET("purple", "Violet", "le violet", "#b260f0"),
    ROSE("pink", "Rose", "le rose", "#ff9cc2"),
    CYAN("cyan", "Cyan", "le cyan", "#25c4c4"),
    MARRON("brown", "Marron", "le marron", "#b87a48"),
    BLEU_CLAIR("light_blue", "Bleu clair", "le bleu clair", "#6fd3ff"),
    MAGENTA("magenta", "Magenta", "le magenta", "#e260d6"),
    VERT("green", "Vert", "le vert", "#5fa52a"),
    GRIS("gray", "Gris", "le gris", "#9a9a9a"),
    GRIS_CLAIR("light_gray", "Gris clair", "le gris clair", "#d2d2d2");

    /** Les couleurs bien distinctes (pas de paire trompeuse), pour les premières manches. */
    public static final int FACILES = 10;

    /** Les couleurs vives des lumières de la fête (jamais de gris, de noir ni de marron). */
    public static final List<Couleur> LUMIERES = List.of(MAGENTA, BLEU_CLAIR, JAUNE, VERT_CLAIR, ORANGE, ROSE, CYAN,
            VIOLET, ROUGE, BLEU, BLANC, VERT);

    private final String teinte;
    private final String nom;
    private final String avecArticle;
    private final String texte;

    Couleur(String teinte, String nom, String avecArticle, String texte) {
        this.teinte = teinte;
        this.nom = nom;
        this.avecArticle = avecArticle;
        this.texte = texte;
    }

    /** La teinte de Minecraft (« light_blue ») : « light_blue_concrete », « light_blue_wool »… */
    public String teinte() {
        return teinte;
    }

    /** « Bleu clair ». */
    public String nom() {
        return nom;
    }

    /** « le bleu clair », « l'orange ». */
    public String avecArticle() {
        return avecArticle;
    }

    /** La couleur des textes (#rrggbb), lisible sur un fond sombre. */
    public String texte() {
        return texte;
    }

    /** Le bloc de cette couleur dans cette matière (« red_concrete »). */
    public String bloc(Matiere m) {
        return teinte + "_" + m.suffixe();
    }

    /** La couleur d'un bloc de piste (« minecraft:red_wool » → ROUGE), ou null. */
    public static Couleur deBloc(String id) {
        String s = id.startsWith("minecraft:") ? id.substring(10) : id;
        for (Matiere m : Matiere.values()) {
            if (s.endsWith("_" + m.suffixe())) {
                String t = s.substring(0, s.length() - m.suffixe().length() - 1);
                for (Couleur c : values()) {
                    if (c.teinte.equals(t)) {
                        return c;
                    }
                }
            }
        }
        return null;
    }
}
