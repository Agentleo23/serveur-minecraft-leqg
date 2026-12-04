package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Ce que le Dessine et devine écoute en plus du cadre (thread principal) : la molette du dessinateur accroupi (elle
 * change la couleur du pinceau) et la touche « main secondaire » (les outils restent dans la barre). La survie, le
 * salon et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurDessine implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurDessine(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private @Nullable PartieDessine jeu(Player p) {
        World w = p.getWorld();
        if (!Espaces.isMiniJeux(w)) {
            return null;
        }
        Partie partie = parties.apply(w);
        return partie != null && partie.jeu() instanceof PartieDessine j && partie.dansLArene(p) ? j : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMolette(PlayerItemHeldEvent event) {
        PartieDessine j = jeu(event.getPlayer());
        if (j != null && j.molette(event.getPlayer(), event.getPreviousSlot(), event.getNewSlot())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMains(PlayerSwapHandItemsEvent event) {
        if (jeu(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }
}
