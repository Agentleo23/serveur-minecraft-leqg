package fr.leqg.social.voice;

import java.util.UUID;

/**
 * Pont vers le serveur vocal. Interface SANS aucun type de l'API Simple Voice Chat : le module peut
 * ainsi se charger même si le plugin « voicechat » est absent ({@link #NONE}).
 * L'implémentation réelle vit dans {@code fr.leqg.social.voice.svc}, chargée seulement si SVC est là.
 */
public interface VoiceBackend {

    /**
     * État du joueur côté vocal.
     *
     * @param known     SVC connaît ce joueur
     * @param installed le mod est installé (et compatible)
     * @param connected la connexion vocale (UDP) est établie
     * @param disabled  le joueur a coupé le vocal dans son mod
     * @param group     nom du groupe vocal, ou null
     */
    record LinkInfo(boolean known, boolean installed, boolean connected, boolean disabled, String group) {
        public static final LinkInfo UNKNOWN = new LinkInfo(false, false, false, false, null);
    }

    /** Plugin voicechat présent et notre extension enregistrée auprès de lui. */
    boolean isRegistered();

    /** SVC a initialisé notre extension (sinon : rechargement à chaud ?). */
    boolean isInitialized();

    /** Le serveur vocal (UDP) tourne et l'API serveur est disponible. */
    boolean isServerRunning();

    /** Version du plugin SVC (ou "absent"). */
    String svcVersion();

    /** Distance vocale SVC (blocs), -1 si inconnue. */
    double voiceDistance();

    /** Distance de chuchotement SVC (blocs), -1 si inconnue. */
    double whisperDistance();

    /** État vocal d'un joueur (thread principal). */
    LinkInfo linkInfo(UUID player);

    /** Tâche périodique du thread principal : fin des transmissions, nettoyage des codecs. */
    void tick(long nowMillis);

    /** Le joueur a quitté le serveur (thread principal). */
    void playerQuit(UUID player);

    /** /leqg reload : la config (effet radio...) a changé. */
    void configChanged();

    /** Nombre de codecs radio (décodeur + effet + encodeur) en mémoire. */
    int activeCodecs();

    /** Arrêt du module : plus rien ne doit passer, tout est libéré. */
    void shutdown();

    /**
     * /leqg voix test : envoie au joueur, par le vocal, le son de début ({@code opening}) ou de fin d'une transmission,
     * tel que voix.yml le règle (thread principal). @return true si c'est parti (vocal actif, son réglé, joueur
     * connecté)
     */
    default boolean testCue(UUID player, boolean opening) {
        return false;
    }

    /** Repli quand Simple Voice Chat est absent : rien ne transmet. */
    VoiceBackend NONE = new VoiceBackend() {
        @Override
        public boolean isRegistered() {
            return false;
        }

        @Override
        public boolean isInitialized() {
            return false;
        }

        @Override
        public boolean isServerRunning() {
            return false;
        }

        @Override
        public String svcVersion() {
            return "absent";
        }

        @Override
        public double voiceDistance() {
            return -1;
        }

        @Override
        public double whisperDistance() {
            return -1;
        }

        @Override
        public LinkInfo linkInfo(UUID player) {
            return LinkInfo.UNKNOWN;
        }

        @Override
        public void tick(long nowMillis) {
        }

        @Override
        public void playerQuit(UUID player) {
        }

        @Override
        public void configChanged() {
        }

        @Override
        public int activeCodecs() {
            return 0;
        }

        @Override
        public void shutdown() {
        }
    };
}
