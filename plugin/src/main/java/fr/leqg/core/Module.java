package fr.leqg.core;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Un module de gameplay LEQG. Chaque module reçoit le plugin dans son constructeur
 * (qui ne doit RIEN faire d'autre que stocker des références) ; tout le travail
 * se fait dans {@link #enable()}.
 *
 * <p>Cycle de vie : {@code load(section)} → {@code enable()} → … {@code reload()} … → {@code disable()}.
 * {@code save(section)} est appelé à chaque sauvegarde de l'état (autosave, /leqg save, arrêt).</p>
 */
public interface Module {

    /** Identifiant court et stable ("survie", "chat", "voice"). */
    String id();

    /**
     * Charge l'état persistant propre au module (section "modules.&lt;id&gt;" de data.yml).
     * Appelé une fois avant {@link #enable()}. La section n'est jamais null (vide au premier démarrage).
     */
    default void load(ConfigurationSection data) {
    }

    /**
     * Le module démarre-t-il aussi en mode sécurité (data.yml illisible) ? Seulement un module qui ne touche ni à
     * data.yml ni aux joueurs (le module Discord, qui ne fait que lire et annoncer). Par défaut : non.
     */
    default boolean demarreEnModeSecurite() {
        return false;
    }

    /** Active le module : listeners, tâches planifiées, commandes, sous-commandes /leqg. */
    void enable() throws Exception;

    /** Arrête le module (tâches, entités temporaires...). L'état est sauvegardé juste après. */
    default void disable() {
    }

    /** Recharge les fichiers de configuration du module (/leqg reload). */
    default void reload() {
    }

    /**
     * Écrit l'état persistant du module dans la section fournie (qui a été vidée au préalable).
     * Appelé sur le thread principal.
     */
    default void save(ConfigurationSection data) {
    }

    /**
     * Bilan de santé du module pour /leqg diag (thread principal) : vérifier ce qui doit exister
     * (entités, blocs, tâches, config chargée, intégrations...) et le signaler en OK / WARN / ERROR.
     */
    default void diagnose(Diagnostics d) {
    }
}
