package fr.leqg.social.voice.svc;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import fr.leqg.social.voice.VoiceRouter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Faits du serveur vocal pour UN paquet (connexions, groupes), avec cache : chaque connexion n'est
 * demandée qu'une fois par paquet. Objet jetable, utilisé par un seul thread.
 */
final class SvcLinks implements VoiceRouter.Links {

    private final VoicechatServerApi api;
    private final Map<UUID, VoicechatConnection> connections = new HashMap<>(8);
    private final Map<UUID, VoiceRouter.GroupKind> kinds = new HashMap<>(2);

    SvcLinks(VoicechatServerApi api, UUID sender, VoicechatConnection senderConnection) {
        this.api = api;
        connections.put(sender, senderConnection);
    }

    VoicechatConnection connection(UUID player) {
        if (connections.containsKey(player)) {
            return connections.get(player);
        }
        VoicechatConnection c = api.getConnectionOf(player);
        connections.put(player, c);
        return c;
    }

    @Override
    public boolean canReceive(UUID player) {
        VoicechatConnection c = connection(player);
        return c != null && c.isInstalled() && c.isConnected() && !c.isDisabled();
    }

    @Override
    public UUID groupOf(UUID player) {
        VoicechatConnection c = connection(player);
        if (c == null) {
            return null;
        }
        Group g = c.getGroup();
        return g == null ? null : g.getId();
    }

    @Override
    public VoiceRouter.GroupKind groupKind(UUID group) {
        if (kinds.containsKey(group)) {
            return kinds.get(group);
        }
        Group g = api.getGroup(group);
        VoiceRouter.GroupKind kind = g == null ? null : kindOf(g.getType());
        kinds.put(group, kind);
        return kind;
    }

    static VoiceRouter.GroupKind kindOf(Group.Type type) {
        if (type == Group.Type.OPEN) {
            return VoiceRouter.GroupKind.OPEN;
        }
        if (type == Group.Type.ISOLATED) {
            return VoiceRouter.GroupKind.ISOLATED;
        }
        return VoiceRouter.GroupKind.NORMAL;
    }
}
