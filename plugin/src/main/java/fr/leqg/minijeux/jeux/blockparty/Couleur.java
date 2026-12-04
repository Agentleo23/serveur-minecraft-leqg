package fr.leqg.minijeux.jeux.blockparty;

import java.util.List;

/**
 * Les seize couleurs de la piste du Block Party (logique pure) : la teinte de Minecraft (« red »), le nom affiché
 * (« Rouge »), le nom avec son article (« le rouge », « l'orange ») et la couleur des textes. Rangées des plus faciles à
 * reconnaître aux plus trompeuses : les premières manches ne tirent que dans le début de la liste ; ensuite arrivent le
 * bleu clair à côté du cyan, le vert à côté du vert clair, le gris clair à côté du gris…
 */
public enum Couleur {

    ROUGE("red", "Rouge", "le rouge", "#e0453c", "#a02722", false),
    BLEU("blue", "Bleu", "le bleu", "#5559e0", "#2d2f8f", false),
    JAUNE("yellow", "Jaune", "le jaune", "#f1af15", "#f1af15", false),
    VERT_CLAIR("lime", "Vert clair", "le vert clair", "#76c925", "#5ea918", false),
    BLANC("white", "Blanc", "le blanc", "#eef1f2", "#cfd5d6", false),
    NOIR("black", "Noir", "le noir", "#ffffff", "#080a0f", true),
    ORANGE("orange", "Orange", "l'orange", "#f07a1a", "#e06100", false),
    VIOLET("purple", "Violet", "le violet", "#9a45d8", "#64209c", false),
    ROSE("pink", "Rose", "le rose", "#e886ab", "#d5658f", false),
    CYAN("cyan", "Cyan", "le cyan", "#1fa3b8", "#157788", false),
    MARRON("brown", "Marron", "le marron", "#ffffff", "#603c20", true),
    BLEU_CLAIR("light_blue", "Bleu clair", "le bleu clair", "#3aa6e8", "#2389c6", false),
    MAGENTA("magenta", "Magenta", "le magenta", "#d04bc4", "#a9309f", false),
    VERT("green", "Vert", "le vert", "#6f8a35", "#495b24", false),
    GRIS("gray", "Gris", "le gris (foncé)", "#ffffff", "#36393d", true),
    GRIS_CLAIR("light_gray", "Gris clair", "le gris clair (pâle)", "#a3a39a", "#7d7d73", false);

    /** Les couleurs bien distinctes (pas de paire trompeuse), pour les premières manches. */
    public static final int FACILES = 10;

    /** Les couleurs vives des lumières de la fête (jamais de gris, de noir ni de marron). */
    public static final List<Couleur> LUMIERES = List.of(MAGENTA, BLEU_CLAIR, JAUNE, VERT_CLAIR, ORANGE, ROSE, CYAN,
            VIOLET, ROUGE, BLEU, BLANC, VERT);

    private final String teinte;
    private final String nom;
    private final String avecArticle;
    private final String texte;
    private final String vraie;
    private final boolean sombre;

    Couleur(String teinte, String nom, String avecArticle, String texte, String vraie, boolean sombre) {
        this.teinte = teinte;
        this.nom = nom;
        this.avecArticle = avecArticle;
        this.texte = texte;
        this.vraie = vraie;
        this.sombre = sombre;
    }

    /** La teinte de Minecraft (« light_blue ») : « light_blue_concrete », « light_blue_wool »… */
    public String teinte() {
        return teinte;
    }

    /** « Bleu clair ». */
    public String nom() {
        return nom;
    }

    /** « le bleu clair », « l'orange », « le gris (foncé) » (pour départager les couleurs proches). */
    public String avecArticle() {
        return avecArticle;
    }

    /**
     * La couleur du mot (#rrggbb) : la vraie teinte du béton, éclaircie juste ce qu'il faut pour se lire sur un fond
     * sombre ; blanc pour le noir, le gris et le marron (illisibles), dont seuls les ■ gardent la vraie teinte.
     */
    public String texte() {
        return texte;
    }

    /** La vraie teinte du béton de cette couleur (#rrggbb) : celle des ■ à côté du mot. */
    public String vraie() {
        return vraie;
    }

    /** Une couleur trop sombre pour son mot (écrit en blanc) : noir, gris, marron. */
    public boolean sombre() {
        return sombre;
    }

    /** Le nom en capitales dans sa couleur, pour un titre (« <#a02722>ROUGE »), sans les ■. */
    public String titre() {
        return "<" + texte + "><b>" + nom.toUpperCase(java.util.Locale.ROOT) + "</b></" + texte + ">";
    }

    /** « ■ » dans la vraie teinte du béton. */
    public String carre() {
        return "<" + vraie + ">■</" + vraie + ">";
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
