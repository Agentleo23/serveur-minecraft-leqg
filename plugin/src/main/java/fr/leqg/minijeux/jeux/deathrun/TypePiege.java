package fr.leqg.minijeux.jeux.deathrun;

/**
 * Les sortes de pièges du Death Run (logique pure, testée) : comment ils agissent, combien de temps, leur recharge, et
 * s'ils ne servent qu'une fois par manche. Chaque piège se voit (couleur du voyant) et se remet tout seul. Aucun n'est
 * impossible : il agit peu de temps, puis se recharge assez longtemps pour qu'un coureur attentif passe.
 */
public enum TypePiege {

    /** Le plancher s'ouvre (trappes ouvertes) au-dessus de la fosse. */
    TRAPPES(Mecanisme.OUVERTURE, 2_500, 9_000, false, 5, "Trappes", "Le plancher s'ouvre sous leurs pieds"),
    /** Une dalle sur deux (celles qui sont fêlées) disparaît. */
    DALLES(Mecanisme.OUVERTURE, 3_000, 9_000, false, 6, "Dalles piégées", "Les dalles fêlées disparaissent"),
    /** Tout le sol s'effondre dans la lave. */
    EFFONDREMENT(Mecanisme.OUVERTURE, 2_500, 10_000, false, 5, "Sol qui s'effondre", "Le sol tombe dans la fosse"),
    /** Des volées de flèches depuis le mur. */
    FLECHES(Mecanisme.PROJECTILES, 1_800, 7_000, false, 6, "Flèches", "Des volées de flèches depuis le mur"),
    /** Les pistons du mur poussent vers le vide. */
    PISTONS(Mecanisme.POUSSEE, 900, 7_000, false, 5, "Pistons", "Les pistons poussent dans le vide"),
    /** Des jets de vapeur qui soufflent vers le vide. */
    VAPEUR(Mecanisme.POUSSEE, 1_500, 8_000, false, 5, "Jets de vapeur", "La vapeur souffle dans le vide"),
    /** Une bourrasque glacée qui souffle vers le vide. */
    BOURRASQUE(Mecanisme.POUSSEE, 1_500, 8_000, false, 5, "Bourrasque", "Le vent glacé souffle dans le vide"),
    /** Le sol prend feu. */
    FEU(Mecanisme.REMPLISSAGE, 3_000, 9_000, false, 6, "Flammes", "Le sol prend feu"),
    /** Des toiles d'araignée collent les coureurs. */
    TOILES(Mecanisme.REMPLISSAGE, 4_000, 10_000, false, 6, "Toiles d'araignée", "Des toiles collent les coureurs"),
    /** De la neige poudreuse qui ralentit. */
    CONGERE(Mecanisme.REMPLISSAGE, 4_000, 10_000, false, 6, "Congère", "La neige poudreuse ralentit"),
    /** Le sol devient de la glace qui glisse vers le vide. */
    GLACE(Mecanisme.GLISSADE, 4_000, 9_000, false, 8, "Sol de glace", "Le sol gèle et glisse vers le vide"),
    /** Des enclumes tombent du plafond (une fois par manche). */
    ENCLUMES(Mecanisme.CHUTE, 2_500, 0, true, 6, "Enclumes", "Des enclumes tombent du plafond"),
    /** Du sable tombe du plafond (une fois par manche). */
    EBOULEMENT(Mecanisme.CHUTE, 2_500, 0, true, 6, "Éboulement", "Le sable tombe du plafond"),
    /** Des glaçons tombent de la voûte (une fois par manche). */
    STALACTITES(Mecanisme.CHUTE, 2_500, 0, true, 6, "Stalactites", "Les glaçons tombent de la voûte"),
    /** Les murs se referment (on est écrasé si on reste au milieu). */
    MURS(Mecanisme.ECRASEMENT, 2_400, 10_000, false, 4, "Murs qui se referment", "Les murs se referment"),
    /** La presse descend du plafond (on est écrasé si on reste dessous). */
    PRESSE(Mecanisme.ECRASEMENT, 2_000, 8_000, false, 3, "Presse", "La presse descend du plafond"),
    /** Des pendules qui balaient le pont. */
    PENDULE(Mecanisme.PENDULE, 6_000, 8_000, false, 8, "Pendules", "Des pendules balaient le pont");

    /** Comment un piège agit dans le monde. */
    public enum Mecanisme {
        /** Des blocs du sol disparaissent (ou s'ouvrent) un moment. */
        OUVERTURE,
        /** Des projectiles traversent la zone. */
        PROJECTILES,
        /** Les coureurs de la zone sont poussés vers le vide. */
        POUSSEE,
        /** La zone se remplit (feu, toiles, neige) un moment. */
        REMPLISSAGE,
        /** Le sol gèle et pousse doucement vers le vide. */
        GLISSADE,
        /** Des blocs tombent du plafond. */
        CHUTE,
        /** Des blocs se referment sur la zone, par étapes. */
        ECRASEMENT,
        /** Des pendules balaient la zone. */
        PENDULE
    }

    private final Mecanisme mecanisme;
    private final long actifMs;
    private final long rechargeMs;
    private final boolean unique;
    private final int longueur;
    private final String nom;
    private final String effet;

    TypePiege(Mecanisme mecanisme, long actifMs, long rechargeMs, boolean unique, int longueur, String nom,
              String effet) {
        this.mecanisme = mecanisme;
        this.actifMs = actifMs;
        this.rechargeMs = rechargeMs;
        this.unique = unique;
        this.longueur = longueur;
        this.nom = nom;
        this.effet = effet;
    }

    public Mecanisme mecanisme() {
        return mecanisme;
    }

    /** Combien de temps le piège agit. */
    public long actifMs() {
        return actifMs;
    }

    /** La recharge, après l'action (0 pour un piège qui ne sert qu'une fois par manche). */
    public long rechargeMs() {
        return rechargeMs;
    }

    /** Une seule fois par manche ? */
    public boolean unique() {
        return unique;
    }

    /** Longueur de la zone du piège (blocs, le long du parcours). */
    public int longueur() {
        return longueur;
    }

    /** Le nom par défaut (« Trappes »). */
    public String nom() {
        return nom;
    }

    /** Ce qu'il fait, pour le piégeur (« Le plancher s'ouvre sous leurs pieds »). */
    public String effet() {
        return effet;
    }

    /** Le piège pousse-t-il vers le vide du côté de la cabine (les coureurs n'ont alors que le côté gauche) ? */
    public boolean bordDuVide() {
        return mecanisme == Mecanisme.POUSSEE || mecanisme == Mecanisme.GLISSADE || this == FLECHES;
    }

    /** Pour l'écrasement : délai avant que la zone soit entièrement fermée (on est écrasé à ce moment-là). */
    public long ecraseApresMs() {
        return switch (this) {
            case MURS -> 1_200;
            case PRESSE -> 900;
            default -> 0;
        };
    }
}
