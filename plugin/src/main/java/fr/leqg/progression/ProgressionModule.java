package fr.leqg.progression;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Module;
import org.bukkit.entity.Player;

/**
 * Module "progression" : Sanctuaire, Cœur, offrandes, chapitres, HUD, victoire (STUB — à implémenter).
 * Voir docs/dev/SPEC.md §Progression.
 */
public final class ProgressionModule implements Module {

    private final LeqgPlugin plugin;

    public ProgressionModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "progression";
    }

    @Override
    public void enable() {
        // TODO
    }

    /** Ouvre le menu du Cœur (offrandes) pour ce joueur. */
    public void openCoeurMenu(Player player) {
        // TODO
    }

    /** Nom affiché d'un chapitre (ex. "L'Éveil"). */
    public String chapterName(int chapter) {
        return "Chapitre " + chapter;
    }

    /** Demande un rafraîchissement du HUD (barre de boss, tableau latéral, affichage du Cœur). */
    public void refreshHud() {
        // TODO
    }
}
