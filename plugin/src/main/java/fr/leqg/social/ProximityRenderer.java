package fr.leqg.social;

import io.papermc.paper.chat.ChatRenderer;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Rendu d'un message pour CHAQUE lecteur : « [Proche] », « [Global] », « 👂 [Écoute] (123 m) » ou ligne console.
 *
 * <p>Appelé par Paper sur le thread du chat asynchrone : n'utilise que le routage pré-calculé
 * (à partir de l'instantané) et {@link Player#getUniqueId()}, sûr depuis n'importe quel thread.</p>
 */
final class ProximityRenderer implements ChatRenderer {

    private final ChatSettings settings;
    private final ProximityRouter.Routing routing;
    private final String senderName;

    ProximityRenderer(ChatSettings settings, ProximityRouter.Routing routing, String senderName) {
        this.settings = settings;
        this.routing = routing;
        this.senderName = senderName;
    }

    @Override
    public @NotNull Component render(@NotNull Player source, @NotNull Component sourceDisplayName,
                                     @NotNull Component message, @NotNull Audience viewer) {
        Component name = ChatFormats.playerName(senderName, sourceDisplayName);
        if (viewer instanceof Player player) {
            ProximityRouter.Delivery d = routing.get(player.getUniqueId());
            if (d != null && d.kind() == ProximityRouter.Kind.AU_DELA) {
                return ChatFormats.auDela(name, message);
            }
            if (routing.global()) {
                return ChatFormats.global(settings, name, message);
            }
            if (d != null && d.kind() == ProximityRouter.Kind.ECOUTE) {
                return routing.auDela()
                        ? ChatFormats.ecoute(settings, name, ChatFormats.auDelaMessage(message), ProximityRouter.describeDistance(d))
                        : ChatFormats.ecoute(settings, name, message, ProximityRouter.describeDistance(d));
            }
            if (routing.auDela() && (d == null || d.kind() != ProximityRouter.Kind.PROCHE)) {
                return ChatFormats.auDela(name, message);
            }
            return ChatFormats.proche(settings, name, message);
        }
        // console (et autres destinataires non-joueurs)
        if (routing.auDela()) {
            return ChatFormats.consoleAuDela(name, message, routing.hearers());
        }
        return routing.global()
                ? ChatFormats.consoleGlobal(settings, name, message)
                : ChatFormats.consoleProche(settings, name, message, routing.hearers(), routing.spies());
    }
}
