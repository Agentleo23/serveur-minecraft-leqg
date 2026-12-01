package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Les rôles du Loup-Garou livrés en 2.4.0 (docs/dev/LOUP-GAROU.md, § 5). Logique pure.
 *
 * <p>Chaque rôle a une clé stable (fichiers partie.yml et loupgarou.yml), son nom avec et sans article (« la Voyante »,
 * « Voyante »), son camp de départ, s'il peut apparaître plusieurs fois, et les objets du jeu qu'il reçoit au lancement
 * (§ 0 ter, point 2 : on agit avec l'objet, jamais par commande). Tous les participants reçoivent en plus la radio du
 * village, et les loups la radio des loups (§ 0 ter, point 8).</p>
 */
public enum Role {

    LOUP_GAROU("loup-garou", "Loup-Garou", "un Loup-Garou", "Loups-Garous", Camp.LOUPS, false,
            List.of(ObjetJeu.GRIFFES, ObjetJeu.RADIO_LOUPS),
            "La nuit, va jusqu'à ta proie et frappe-la avec tes Griffes du loup. Tu connais les autres loups et tu leur"
                    + " parles avec la radio des loups. Le jour, fais-toi passer pour un villageois."),
    VOYANTE("voyante", "Voyante", "la Voyante", "Voyantes", Camp.VILLAGE, true, List.of(ObjetJeu.LONGUE_VUE),
            "Chaque nuit, regarde un joueur dans ta longue-vue pendant quelques secondes : tu découvres qui il est."),
    SALVATEUR("salvateur", "Salvateur", "le Salvateur", "Salvateurs", Camp.VILLAGE, true, List.of(ObjetJeu.BOUCLIER),
            "Chaque nuit, protège quelqu'un des loups en levant ton bouclier devant l'entrée de sa maison (ou chez"
                    + " toi). Jamais la même personne deux nuits de suite."),
    SORCIERE("sorciere", "Sorcière", "la Sorcière", "Sorcières", Camp.VILLAGE, true,
            List.of(ObjetJeu.POTION_VIE, ObjetJeu.POTION_MORT),
            "Tu as une potion de vie (sauver la victime des loups) et une potion de mort (tuer quelqu'un), une seule"
                    + " fois chacune dans la partie, et une seule par nuit."),
    CHASSEUR("chasseur", "Chasseur", "le Chasseur", "Chasseurs", Camp.VILLAGE, true, List.of(ObjetJeu.ARC),
            "Si tu meurs, ton arc te laisse un dernier tir : tu emportes quelqu'un avec toi."),
    CUPIDON("cupidon", "Cupidon", "Cupidon", "Cupidons", Camp.VILLAGE, true, List.of(ObjetJeu.COEUR),
            "Le premier jour, touche deux joueurs avec ton cœur : ils tombent amoureux. Si l'un meurt, l'autre meurt"
                    + " de chagrin."),
    PETITE_FILLE("petite-fille", "Petite Fille", "la Petite Fille", "Petites Filles", Camp.VILLAGE, true, List.of(),
            "La nuit, dehors, accroupis-toi sans bouger pour tendre l'oreille : tu sens où rôdent les loups. Mais s'ils"
                    + " passent tout près, ils peuvent te repérer."),
    ANCIEN("ancien", "Ancien", "l'Ancien", "Anciens", Camp.VILLAGE, true, List.of(),
            "Tu survis à la première attaque des loups. Mais si le village te tue, tous les villageois perdent leurs"
                    + " pouvoirs."),
    IDIOT("idiot", "Idiot du Village", "l'Idiot du Village", "Idiots du Village", Camp.VILLAGE, true, List.of(),
            "Si le village vote contre toi, tu es gracié et ta carte est retournée, mais tu ne votes plus."),
    BOUC_EMISSAIRE("bouc", "Bouc Émissaire", "le Bouc Émissaire", "Boucs Émissaires", Camp.VILLAGE, true, List.of(),
            "En cas d'égalité au vote, c'est toi qui meurs. En mourant, tu choisis qui votera le lendemain."),
    SIMPLE_VILLAGEOIS("villageois", "Villageois", "un Villageois", "Villageois", Camp.VILLAGE, false, List.of(),
            "Tu n'as aucun pouvoir, seulement ton flair et ta voix : enquête, débats, et vote juste à la mairie."),
    VILLAGEOIS_VILLAGEOIS("villageois-villageois", "Villageois-Villageois", "le Villageois-Villageois",
            "Villageois-Villageois", Camp.VILLAGE, true, List.of(),
            "Tout le monde sait que tu es un vrai villageois : ton rôle est annoncé à tous. Tu ferais un bon Maire.");

    private final String cle;
    private final String nom;
    private final String article;
    private final String pluriel;
    private final Camp camp;
    private final boolean unique;
    private final List<ObjetJeu> objets;
    private final String description;

    Role(String cle, String nom, String article, String pluriel, Camp camp, boolean unique, List<ObjetJeu> objets,
         String description) {
        this.cle = cle;
        this.nom = nom;
        this.article = article;
        this.pluriel = pluriel;
        this.camp = camp;
        this.unique = unique;
        this.objets = objets;
        this.description = description;
    }

    /** Clé stable (« voyante », « loup-garou »…). */
    public String cle() {
        return cle;
    }

    /** « Voyante ». */
    public String nom() {
        return nom;
    }

    /** « la Voyante », « un Loup-Garou », « l'Ancien ». */
    public String article() {
        return article;
    }

    /** « Voyantes », « Loups-Garous ». */
    public String pluriel() {
        return pluriel;
    }

    /** « 1 Loup-Garou », « 2 Loups-Garous ». */
    public String compte(long n) {
        return n + " " + (Math.abs(n) >= 2 ? pluriel : nom);
    }

    public Camp camp() {
        return camp;
    }

    /** Au plus un exemplaire par partie (tous sauf les loups et les simples villageois). */
    public boolean unique() {
        return unique;
    }

    /** Les objets du jeu donnés au lancement (en plus de la radio du village, donnée à tous). */
    public List<ObjetJeu> objets() {
        return objets;
    }

    public String description() {
        return description;
    }

    /** Le rôle d'une clé, d'un nom ou d'un nom sans accents (« sorciere », « Sorcière », « loup »), sinon null. */
    public static @Nullable Role parCle(@Nullable String texte) {
        if (texte == null) {
            return null;
        }
        String t = simplifier(texte);
        for (Role r : values()) {
            if (simplifier(r.cle).equals(t) || simplifier(r.nom).equals(t) || simplifier(r.name()).equals(t)) {
                return r;
            }
        }
        return switch (t) {
            case "loup", "loups", "loupgarou", "lg" -> LOUP_GAROU;
            case "simple-villageois", "simplevillageois" -> SIMPLE_VILLAGEOIS;
            case "vv" -> VILLAGEOIS_VILLAGEOIS;
            case "bouc-emissaire", "boucemissaire" -> BOUC_EMISSAIRE;
            case "idiot-du-village", "idiotduvillage" -> IDIOT;
            default -> null;
        };
    }

    /** minuscules, sans accents, espaces et « _ » changés en « - ». */
    static String simplifier(String s) {
        return Normalizer.normalize(s.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-');
    }
}
