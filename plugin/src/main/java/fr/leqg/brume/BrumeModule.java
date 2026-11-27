package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Module;
import org.bukkit.entity.Player;

/**
 * Module "brume" : application de la Brume dans le monde (STUB — à implémenter).
 * Voir docs/dev/SPEC.md §Brume.
 */
public final class BrumeModule implements Module {

    private final LeqgPlugin plugin;

    public BrumeModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "brume";
    }

    @Override
    public void enable() {
        // TODO
    }

    /** Ouvre la carte de la Brume (menu) pour ce joueur. Appelé aussi depuis le menu du Cœur. */
    public void openMap(Player player) {
        // TODO
    }
}
