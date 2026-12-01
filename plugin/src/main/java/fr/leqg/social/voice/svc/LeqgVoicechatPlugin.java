package fr.leqg.social.voice.svc;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.CreateGroupEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.JoinGroupEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

/**
 * Extension Simple Voice Chat « leqg » : simple aiguillage des événements SVC vers {@link SvcVoiceBackend}.
 * Les événements micro arrivent sur le thread réseau de SVC.
 */
public final class LeqgVoicechatPlugin implements VoicechatPlugin {

    public static final String ID = "leqg";

    private final SvcVoiceBackend backend;

    LeqgVoicechatPlugin(SvcVoiceBackend backend) {
        this.backend = backend;
    }

    @Override
    public String getPluginId() {
        return ID;
    }

    @Override
    public void initialize(VoicechatApi api) {
        backend.onInitialize(api);
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, backend::onServerStarted);
        registration.registerEvent(VoicechatServerStoppedEvent.class, backend::onServerStopped);
        registration.registerEvent(MicrophonePacketEvent.class, backend::onMicrophone);
        registration.registerEvent(PlayerDisconnectedEvent.class, backend::onPlayerDisconnected);
        // Loup-Garou : pas de groupe du vocal pour un participant (§ 7.4)
        registration.registerEvent(JoinGroupEvent.class, backend::onGroup);
        registration.registerEvent(CreateGroupEvent.class, backend::onGroup);
    }
}
