package fr.leqg.core.espace;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Le coffre de survie d'un joueur : la photo complète de son état de survie, prise juste avant son départ aux
 * mini-jeux, et remise à l'identique à son retour. Logique pure (aucun objet Bukkit) : les objets sont gardés en
 * base64 de {@code ItemStack.serializeItemsAsBytes} (versionnés, convertis par Minecraft d'une version à l'autre).
 *
 * <p>Écrit et lu par {@link CoffreCodec}, rangé sur le disque par {@link CoffreStore}, pris et remis par
 * {@link Capture}.</p>
 *
 * @param attributs     valeur de base de chaque attribut du joueur (clé « minecraft:max_health »…)
 * @param modificateurs clés des modificateurs d'attributs présents (pour le diagnostic seulement)
 * @param statistiques  toutes les statistiques sans type (clé « minecraft:play_time »… : temps depuis le dernier
 *                      sommeil pour les Phantoms, temps de jeu…)
 * @param derniereMort  dernier lieu de mort (boussole de récupération), null si aucun
 * @param reapparition  point de réapparition (lit, ancre) au départ, pour le diagnostic seulement : il n'est jamais
 *                      changé pendant les mini-jeux, donc jamais remis
 * @param etiquettes    étiquettes de tableau (/tag) du joueur
 */
public record CoffreSurvie(Meta meta, Lieu lieu, Objets objets, Corps corps, Map<String, Double> attributs,
                           List<String> modificateurs, List<Effet> effets, Map<String, Integer> statistiques,
                           @Nullable Lieu derniereMort, @Nullable Lieu reapparition, List<String> etiquettes) {

    public CoffreSurvie {
        attributs = Map.copyOf(attributs);
        modificateurs = List.copyOf(modificateurs);
        effets = List.copyOf(effets);
        statistiques = Map.copyOf(statistiques);
        etiquettes = List.copyOf(etiquettes);
    }

    /**
     * Qui, quand, pourquoi.
     *
     * @param session        identifiant de la session (« 20261129-103000-a1b2c3 »), aussi écrit dans le marqueur du
     *                       joueur
     * @param creeLe         instant de la photo (ms depuis 1970)
     * @param raison         « COMMANDE » (le joueur) ou « ADMIN » (/leqg minijeux envoyer)
     * @param donneesMc      version des données de Minecraft (DataVersion) au moment de la photo
     */
    public record Meta(String session, UUID joueur, String nom, long creeLe, String raison, String versionPlugin,
                       String versionServeur, int donneesMc) {
    }

    /** Un lieu : clé du monde (« minecraft:overworld »), son nom Bukkit et son UUID (s'il est connu). */
    public record Lieu(String monde, String nomMonde, @Nullable String uid, double x, double y, double z, float yaw,
                       float pitch) {
    }

    /**
     * Les objets, chaque tableau en base64 de {@code ItemStack.serializeItemsAsBytes} (cases vides comprises).
     *
     * @param rangement      les 36 cases (barre d'objets comprise)
     * @param armure         les 4 pièces d'armure
     * @param mainSecondaire la main secondaire
     * @param tenu           case tenue en main (0 à 8)
     * @param taille         nombre total de cases de l'inventaire (contrôle)
     * @param coffreEnder    les 27 cases du coffre de l'Ender
     * @param nbObjets       cases occupées (inventaire, armure, main secondaire), pour le résumé
     * @param nbEnder        cases occupées du coffre de l'Ender, pour le résumé
     */
    public record Objets(String rangement, String armure, String mainSecondaire, int tenu, int taille,
                         String coffreEnder, int nbObjets, int nbEnder) {
    }

    /** Tout le reste de l'état du joueur (expérience, vie, faim, corps, capacités, drapeaux). */
    public record Corps(
            int niveau, float progression, int experienceTotale, int delaiExperience,
            double vie, double absorption, int faim, float saturation, float epuisement,
            int vitesseFaim, int regenRassasie, int regenNonRassasie,
            int air, int airMax, int feu, String feuVisuel, int gel, float chute,
            double vx, double vy, double vz, int fleches, int dards, int sansDegats, int delaiPortail,
            String modeDeJeu, boolean volAutorise, boolean enVol, float vitesseVol, float vitesseMarche,
            String degatsChuteEnVol,
            int avertissementWarden, int delaiWarden, int depuisWarden, int graineEnchantement,
            boolean brille, boolean invisible, boolean invulnerable, boolean silencieux, boolean gravite,
            boolean collision) {

        /** Valeurs d'un joueur neuf (champ absent d'un ancien coffre). */
        public static Corps neuf() {
            return new Corps(0, 0f, 0, 0, 20.0, 0.0, 20, 5.0f, 0f, 80, 10, 80, 300, 300, 0, "NOT_SET", 0, 0f,
                    0, 0, 0, 0, 0, 0, 0, "SURVIVAL", false, false, 0.1f, 0.2f, "NOT_SET", 0, 0, 0, 0,
                    false, false, false, false, true, true);
        }
    }

    /**
     * Un effet de potion, avec l'effet « caché » qu'il recouvre (un effet plus faible et plus long qui reprend
     * à la fin du plus fort), récursivement.
     *
     * @param duree durée en ticks ({@code -1} = infinie)
     */
    public record Effet(String type, int duree, int amplificateur, boolean ambiant, boolean particules, boolean icone,
                        @Nullable Effet cache) {
    }

    public UUID joueur() {
        return meta.joueur();
    }

    public String session() {
        return meta.session();
    }
}
