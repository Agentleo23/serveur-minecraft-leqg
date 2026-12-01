package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

/**
 * Les modes tout prêts (§ 6) : ils fixent la composition selon le nombre de joueurs et les options de départ. En
 * « Perso », l'organisateur choisit chaque rôle.
 */
public enum Mode {
    SIMPLE("simple", "Simple", "1re partie : peu de rôles, la Voyante voit le rôle, pas de Maire", false, true),
    NORMAL("normal", "Normal", "le mode conseillé : Maire, Voyante qui voit le camp", true, false),
    MAX("max", "Max", "tous les rôles du moment : pour joueurs rodés", true, false),
    PERSO("perso", "Perso", "tu choisis chaque rôle (parties sans simple villageois permises)", true, false);

    private final String cle;
    private final String nom;
    private final String description;
    private final boolean maire;
    private final boolean voyanteVoitRole;

    Mode(String cle, String nom, String description, boolean maire, boolean voyanteVoitRole) {
        this.cle = cle;
        this.nom = nom;
        this.description = description;
        this.maire = maire;
        this.voyanteVoitRole = voyanteVoitRole;
    }

    public String cle() {
        return cle;
    }

    public String nom() {
        return nom;
    }

    public String description() {
        return description;
    }

    /** Les options de départ de ce mode (réglables ensuite dans le menu de création). */
    public Options options(int zoneRayon) {
        return new Options(maire, voyanteVoitRole, false, true, zoneRayon);
    }

    public static @Nullable Mode parCle(@Nullable String texte) {
        if (texte == null) {
            return null;
        }
        String t = Role.simplifier(texte);
        for (Mode m : values()) {
            if (m.cle.equals(t)) {
                return m;
            }
        }
        return null;
    }

    /**
     * Les options d'une partie.
     *
     * @param maire           élection d'un Maire le jour 1 (voix double, tranche les égalités)
     * @param voyanteVoitRole la Voyante apprend le rôle (sinon seulement le camp)
     * @param victoireTotale  les loups gagnent seulement quand tous les autres sont morts (sinon : à égalité de nombre)
     * @param premiereNuit    les loups tuent dès la première nuit (règle officielle)
     * @param zoneRayon       rayon de la zone limite autour de la mairie (blocs)
     */
    public record Options(boolean maire, boolean voyanteVoitRole, boolean victoireTotale, boolean premiereNuit,
                          int zoneRayon) {
    }
}
