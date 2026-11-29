package fr.leqg.core.espace;

import org.jetbrains.annotations.Nullable;

/**
 * Peut-on partir aux mini-jeux maintenant ? (logique pure, testée). Chaque refus a sa phrase, en français, pour que
 * le joueur sache quoi faire. Les conditions évitent tout ce qui pourrait se perdre ou se dédoubler pendant le
 * passage : une chute, un vol en élytres, une monture, un animal en laisse, une perle de l'Ender en l'air, un
 * trident lancé (hors de l'inventaire, donc hors du coffre), le feu, un combat…
 */
public final class ConditionsDepart {

    /** Secondes sans dégâts avant de pouvoir partir (pas de fuite en plein combat). */
    public static final int COMBAT_SECONDES_DEFAUT = 10;

    /**
     * L'état du joueur au moment de la demande.
     *
     * @param ouvert          les mini-jeux sont ouverts (module démarré, réglage « ouvert »)
     * @param fermeture       pourquoi c'est fermé (texte MiniMessage), si {@code ouvert} est faux
     * @param enSurvie        le joueur est dans l'espace de la survie
     * @param marqueur        il a déjà un marqueur de session (il est censé être aux mini-jeux)
     * @param coffreEnCours   un coffre en cours existe déjà pour lui (sur le disque)
     * @param stockage        null si les coffres peuvent être écrits, sinon le problème
     * @param salonPret       le salon des mini-jeux est chargé
     * @param mort            il est mort (écran de mort)
     * @param dort            il est dans un lit
     * @param auSol           il a les pieds sur un sol
     * @param modeLibre       il est en créatif ou en spectateur (pas besoin d'être au sol)
     * @param plane           il vole en élytres
     * @param trident         il est propulsé par un trident (impulsion)
     * @param monture         il est sur une monture ou dans un véhicule (cheval, bateau, wagonnet…)
     * @param passagers       quelque chose est assis sur lui
     * @param laisse          il tient un animal en laisse
     * @param perles          une de ses perles de l'Ender est encore en l'air
     * @param brule           il est en feu
     * @param depuisDegatsMs  temps depuis ses derniers dégâts (ms), {@code Long.MAX_VALUE} s'il n'en a pas pris
     * @param combatMs        temps sans dégâts exigé (ms)
     * @param portail         il est dans un portail
     * @param enTransfert     un passage est déjà en cours pour lui
     * @param quarantaine     il est en quarantaine (son coffre attend l'admin)
     * @param tridentRevient  un trident qu'il a lancé, avec Loyauté, est en l'air ou revient vers lui : parti, il
     *                        filerait à travers la survie vers les coordonnées du salon et serait perdu
     * @param tridentEnVol    un trident qu'il a lancé, sans Loyauté, est encore en l'air (il retomberait loin de lui)
     */
    public record Etat(boolean ouvert, @Nullable String fermeture, boolean enSurvie, boolean marqueur,
                       boolean coffreEnCours, @Nullable String stockage, boolean salonPret, boolean mort, boolean dort,
                       boolean auSol, boolean modeLibre, boolean plane, boolean trident, boolean monture,
                       boolean passagers, boolean laisse, boolean perles, boolean brule, long depuisDegatsMs,
                       long combatMs, boolean portail, boolean enTransfert, boolean quarantaine,
                       boolean tridentRevient, boolean tridentEnVol) {
    }

    private ConditionsDepart() {
    }

    /** null si le départ est possible, sinon la raison du refus (MiniMessage, tutoiement). */
    public static @Nullable String refus(Etat e) {
        if (!e.ouvert()) {
            return e.fermeture() != null ? e.fermeture() : "<red>Les mini-jeux sont fermés pour le moment.</red>";
        }
        if (e.enTransfert()) {
            return "<yellow>Un passage est déjà en cours, patiente un instant.</yellow>";
        }
        if (e.quarantaine()) {
            return "<red>Ton coffre de survie attend un admin</red> <gray>: tu ne peux pas partir aux mini-jeux tant"
                    + " qu'il ne l'a pas réglé.</gray>";
        }
        if (!e.enSurvie() || e.marqueur()) {
            return "<yellow>Tu es déjà aux mini-jeux.</yellow> <gray>Pour rentrer : <white>/survie</white>.</gray>";
        }
        if (e.coffreEnCours()) {
            return "<red>Un ancien coffre de survie t'attend encore</red> <gray>: un admin doit le régler avant ton"
                    + " départ (<white>/leqg coffre</white>).</gray>";
        }
        if (e.stockage() != null) {
            return "<red>Les mini-jeux sont fermés pour le moment</red> <gray>: tes affaires ne pourraient pas être"
                    + " mises de côté en sécurité. Préviens un admin.</gray>";
        }
        if (!e.salonPret()) {
            return "<red>Le salon des mini-jeux n'est pas prêt.</red> <gray>Réessaie dans un instant.</gray>";
        }
        if (e.mort()) {
            return "<yellow>Réapparais d'abord !</yellow>";
        }
        if (e.dort()) {
            return "<yellow>Sors d'abord de ton lit.</yellow>";
        }
        if (e.plane()) {
            return "<yellow>Atterris d'abord</yellow> <gray>: impossible de partir en plein vol en élytres.</gray>";
        }
        if (e.trident()) {
            return "<yellow>Attends d'avoir atterri.</yellow>";
        }
        if (e.monture()) {
            return "<yellow>Descends d'abord</yellow> <gray>de ta monture ou de ton véhicule.</gray>";
        }
        if (e.passagers()) {
            return "<yellow>Fais d'abord descendre ce qui est sur toi.</yellow>";
        }
        if (e.laisse()) {
            return "<yellow>Attache ou lâche d'abord l'animal que tu tiens en laisse.</yellow>";
        }
        if (e.perles()) {
            return "<yellow>Attends que ta perle de l'Ender soit retombée.</yellow>";
        }
        if (e.tridentRevient()) {
            return "<yellow>Attends que ton trident soit revenu.</yellow>";
        }
        if (e.tridentEnVol()) {
            return "<yellow>Attends que ton trident soit retombé</yellow> <gray>et ramasse-le avant de partir.</gray>";
        }
        if (e.brule()) {
            return "<yellow>Éteins-toi d'abord</yellow> <gray>: tu es en feu !</gray>";
        }
        if (!e.auSol() && !e.modeLibre()) {
            return "<yellow>Pose-toi d'abord sur la terre ferme</yellow> <gray>(pas en l'air ni dans l'eau).</gray>";
        }
        if (e.depuisDegatsMs() < e.combatMs()) {
            long left = Math.max(1, (e.combatMs() - e.depuisDegatsMs() + 999) / 1000);
            return "<yellow>Tu viens de prendre des dégâts</yellow> <gray>: attends encore <white>" + left + " s</white>"
                    + " avant de partir.</gray>";
        }
        if (e.portail()) {
            return "<yellow>Sors d'abord du portail.</yellow>";
        }
        return null;
    }
}
