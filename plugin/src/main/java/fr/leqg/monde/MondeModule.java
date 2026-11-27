package fr.leqg.monde;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Module;

/**
 * Module "monde" : PNJ Gardiens, quêtes, marchand ambulant, coffres de Brume, Nuits de Brume (STUB).
 * Voir docs/dev/SPEC.md §Monde.
 */
public final class MondeModule implements Module {

    private final LeqgPlugin plugin;

    public MondeModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "monde";
    }

    @Override
    public void enable() {
        // TODO
    }

    /** true pendant une Nuit de Brume. */
    public boolean isNuitDeBrume() {
        return false;
    }
}
