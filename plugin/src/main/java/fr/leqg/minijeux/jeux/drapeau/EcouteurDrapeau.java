package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Ce que la Capture du drapeau écoute en plus du cadre (thread principal) : l'étoile des classes pendant le compte à
 * rebours (pendant la partie, c'est le jeu qui s'en occupe), les soins du porteur (il se soigne peu), le feu (rien ne
 * brûle, rien ne s'allume), les feux d'artifice (sans dégâts) et les perles de l'Ender (personne n'en a : on les refuse
 * quand même). La survie, le salon et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurDrapeau implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurDrapeau(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private @Nullable PartieDrapeau jeu(@Nullable World w) {
        if (w == null || !Espaces.isMiniJeux(w)) {
            return null;
        }
        Partie partie = parties.apply(w);
        return partie != null && partie.jeu() instanceof PartieDrapeau j ? j : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSoin(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof Player p) {
            PartieDrapeau j = jeu(p.getWorld());
            if (j != null) {
                j.soin(p, event);
            }
        }
    }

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

    /**
     * Les feux d'artifice des captures (et de la fin) sont un décor : ils ne blessent personne (une fusée qui éclatait sur
     * les joueurs autour du socle leur enlevait jusqu'à quatre cœurs, et pouvait même tuer le porteur suivant).
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onFusee(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof org.bukkit.entity.Firework && jeu(event.getEntity().getWorld()) != null) {
            event.setCancelled(true);
        }
    }

    /** Pas de perle de l'Ender ni de chorus à la Capture du drapeau (on ne se téléporte pas avec le drapeau). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        PlayerTeleportEvent.TeleportCause c = event.getCause();
        if (c != PlayerTeleportEvent.TeleportCause.ENDER_PEARL && c != PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT
                && c != PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT) {
            return;
        }
        if (jeu(event.getFrom().getWorld()) != null) {
            event.setCancelled(true);
        }
    }

    /** L'étoile des classes pendant le compte à rebours (le cadre ne passe les gestes au jeu qu'une fois parti). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onEtoile(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (!event.getAction().isRightClick() || !"classes".equals(Objets.role(event.getItem()))) {
            return;
        }
        PartieDrapeau j = jeu(p.getWorld());
        if (j == null || j.partie().etat() != Cycle.Etat.ATTENTE) {
            return;
        }
        event.setCancelled(true);
        j.ouvrirMenu(p);
    }
}
