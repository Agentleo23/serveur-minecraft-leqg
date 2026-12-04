package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Ce que le Sky Wars écoute en plus du cadre (thread principal) : les seaux (l'eau et la lave posées comptent comme
 * des blocs posés ; la lave du volcan ne se ramasse pas), l'eau et la lave qui coulent (jamais jusqu'au fond du vide),
 * la pierre née de leur rencontre, le feu (rien ne brûle, rien ne s'allume) et les perles de l'Ender ou le chorus
 * (jamais hors de l'arène, jamais pour un joueur qui n'est plus en jeu). La survie, le salon et les autres jeux ne
 * passent jamais par ici.
 */
public final class EcouteurSkyWars implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurSkyWars(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private @Nullable PartieSkyWars jeu(@Nullable World w) {
        if (w == null || !Espaces.isMiniJeux(w)) {
            return null;
        }
        Partie partie = parties.apply(w);
        return partie != null && partie.jeu() instanceof PartieSkyWars j ? j : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSeauVide(PlayerBucketEmptyEvent event) {
        PartieSkyWars j = jeu(event.getBlock().getWorld());
        if (j != null) {
            j.vider(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSeauRempli(PlayerBucketFillEvent event) {
        PartieSkyWars j = jeu(event.getBlock().getWorld());
        if (j != null) {
            j.remplir(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCoule(BlockFromToEvent event) {
        PartieSkyWars j = jeu(event.getBlock().getWorld());
        if (j != null) {
            j.couler(event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForme(BlockFormEvent event) {
        PartieSkyWars j = jeu(event.getBlock().getWorld());
        if (j != null) {
            j.former(event);
        }
    }

    /**
     * Des dégâts reçus par un joueur d'une arène du Sky Wars : la cause est retenue avant que le cadre annule un coup
     * mortel (« s'est écrasé », « a fini dans la lave »).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDegats(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.getEntity() instanceof org.bukkit.entity.Player p) {
            PartieSkyWars j = jeu(p.getWorld());
            if (j != null) {
                j.degats(p, event.getCause());
            }
        }
    }

    /** Rien ne s'allume (la lave à côté du bois, une flèche…) et rien ne brûle dans une arène du Sky Wars. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAllume(BlockIgniteEvent event) {
        if (jeu(event.getBlock().getWorld()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBrule(BlockBurnEvent event) {
        if (jeu(event.getBlock().getWorld()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPropage(BlockSpreadEvent event) {
        if (jeu(event.getBlock().getWorld()) != null && event.getNewState().getType() == org.bukkit.Material.FIRE) {
            event.setCancelled(true);
        }
    }

    /** Perle de l'Ender ou chorus : seulement pour un joueur en jeu, et seulement dans son arène. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        PlayerTeleportEvent.TeleportCause c = event.getCause();
        if (c != PlayerTeleportEvent.TeleportCause.ENDER_PEARL && c != PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT
                && c != PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT) {
            return;
        }
        PartieSkyWars j = jeu(event.getFrom().getWorld());
        if (j != null && !j.teleportationPermise(event.getPlayer(), event.getTo())) {
            event.setCancelled(true);
        }
    }
}
