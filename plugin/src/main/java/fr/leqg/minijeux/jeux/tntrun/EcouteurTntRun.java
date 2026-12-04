package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Le double saut du TNT Run (thread principal) : un joueur en jeu qui a encore des doubles sauts a le droit de « voler »
 * quand il est au sol ; quand il appuie deux fois sur Espace, le vol est annulé et devient un bond en avant. Ne concerne
 * que les arènes du TNT Run : la survie, le salon, les spectateurs et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurTntRun implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurTntRun(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVol(PlayerToggleFlightEvent event) {
        Player p = event.getPlayer();
        if (!event.isFlying() || !Espaces.isMiniJeux(p.getWorld()) || p.getGameMode() == GameMode.SPECTATOR
                || p.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        Partie partie = parties.apply(p.getWorld());
        if (partie == null || !(partie.jeu() instanceof PartieTntRun jeu) || partie.etat() != Cycle.Etat.EN_COURS
                || !partie.dansLArene(p)) {
            return;
        }
        event.setCancelled(true);
        jeu.doubleSaut(p);
    }
}
