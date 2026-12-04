package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Les petits verrous du Meurtre au QG (thread principal) : dans ses arènes, on ne passe rien dans l'autre main (l'épée
 * ou l'arc y deviendraient inutilisables) et on ne ramasse ni flèche ni objet par terre (l'or et l'arc du détective se
 * prennent en marchant dessus, par le jeu lui-même). La survie, le salon et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurMeurtre implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurMeurtre(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private boolean dansUnMeurtre(Player p) {
        if (!Espaces.isMiniJeux(p.getWorld())) {
            return false;
        }
        Partie partie = parties.apply(p.getWorld());
        return partie != null && partie.jeu() instanceof PartieMeurtre;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEchange(PlayerSwapHandItemsEvent event) {
        if (dansUnMeurtre(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFleche(PlayerPickupArrowEvent event) {
        if (dansUnMeurtre(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRamasser(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && dansUnMeurtre(p)) {
            event.setCancelled(true);
        }
    }
}
