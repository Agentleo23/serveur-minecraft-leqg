package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Module;

/**
 * Module "chat" : chat écrit de proximité, chat global, filtre, /ecoute, /mute (STUB).
 * Voir docs/dev/SPEC.md §Chat.
 */
public final class ChatModule implements Module {

    private final LeqgPlugin plugin;

    public ChatModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "chat";
    }

    @Override
    public void enable() {
        // TODO
    }
}
