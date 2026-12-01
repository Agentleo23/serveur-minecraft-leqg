package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

/**
 * Les objets du jeu (§ 0 ter, points 2 et 8) : donnés au lancement, marqués, jamais perdus, retirés partout à la fin.
 * Logique pure : leur fabrication en objets Minecraft est dans {@code fr.leqg.loupgarou.ObjetsLG}.
 */
public enum ObjetJeu {
    GRIFFES("griffes", "Griffes du loup"),
    LONGUE_VUE("longue-vue", "Longue-vue de la Voyante"),
    BOUCLIER("bouclier", "Bouclier du Salvateur"),
    POTION_VIE("potion-vie", "Potion de vie"),
    POTION_MORT("potion-mort", "Potion de mort"),
    ARC("arc", "Arc du Chasseur"),
    COEUR("coeur", "Cœur de Cupidon"),
    RADIO_VILLAGE("radio-village", "Radio du village"),
    RADIO_LOUPS("radio-loups", "Radio des loups");

    private final String cle;
    private final String nom;

    ObjetJeu(String cle, String nom) {
        this.cle = cle;
        this.nom = nom;
    }

    public String cle() {
        return cle;
    }

    public String nom() {
        return nom;
    }

    public static @Nullable ObjetJeu parCle(@Nullable String cle) {
        for (ObjetJeu o : values()) {
            if (o.cle.equals(cle)) {
                return o;
            }
        }
        return null;
    }
}
