package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Le Parkour et Dropper ne blesse jamais personne (thread principal) : ni chute, ni noyade, ni feu d'artifice, ni
 * étouffement contre une paroi. On revient à son point, c'est tout. Ne concerne que les arènes de ce jeu.
 */
public final class EcouteurParkour implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurParkour(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDegats(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        World w = event.getEntity().getWorld();
        if (!Espaces.isMiniJeux(w)) {
            return;
        }
        Partie p = parties.apply(w);
        if (p != null && p.jeu() instanceof PartieParkour) {
            event.setCancelled(true);
        }
    }
}
