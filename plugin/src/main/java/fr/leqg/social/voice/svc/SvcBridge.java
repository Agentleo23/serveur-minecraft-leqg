package fr.leqg.social.voice.svc;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import fr.leqg.social.voice.VoiceBackend;
import fr.leqg.social.voice.VoiceContext;
import org.bukkit.Bukkit;

/**
 * Point d'entrée vers Simple Voice Chat. Cette classe (et tout le paquet {@code svc}) n'est chargée par
 * la JVM que lorsque {@code VoiceModule} l'appelle, c'est-à-dire seulement si le plugin « voicechat »
 * est présent et activé : sans lui, aucune classe de.maxhenkel.* n'est jamais résolue.
 */
public final class SvcBridge {

    private SvcBridge() {
    }

    /**
     * Enregistre l'extension « leqg » auprès de SVC (à appeler pendant onEnable : SVC initialise ses
     * extensions au premier tick du serveur).
     *
     * @throws IllegalStateException si le service SVC est introuvable
     */
    public static VoiceBackend register(VoiceContext ctx, String svcVersion) {
        BukkitVoicechatService service = Bukkit.getServicesManager().load(BukkitVoicechatService.class);
        if (service == null) {
            throw new IllegalStateException("service BukkitVoicechatService introuvable (Simple Voice Chat mal démarré ?)");
        }
        SvcVoiceBackend backend = new SvcVoiceBackend(ctx, svcVersion);
        service.registerPlugin(new LeqgVoicechatPlugin(backend));
        backend.markRegistered();
        return backend;
    }
}
