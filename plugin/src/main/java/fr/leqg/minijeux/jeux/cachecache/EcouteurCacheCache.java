package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Ce que le Cache-cache écoute en plus du cadre (thread principal) : le geste du bras d'un chercheur (un coup sur un
 * faux bloc n'est pas un coup sur une entité : le jeu cherche lui-même ce qu'il touche), l'objet en main d'un cacheur
 * (à recacher aux autres), le vol refusé (on peut rester debout sur un faux bloc sans être renvoyé du serveur), et les
 * petits verrous (autre main, objets au sol, décor). La survie, le salon et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurCacheCache implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurCacheCache(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private boolean dansUnCacheCache(Player p) {
        if (!Espaces.isMiniJeux(p.getWorld())) {
            return false;
        }
        Partie partie = parties.apply(p.getWorld());
        return partie != null && partie.jeu() instanceof PartieCacheCache;
    }

    private @Nullable PartieCacheCache jeu(Player p) {
        if (!Espaces.isMiniJeux(p.getWorld())) {
            return null;
        }
        Partie partie = parties.apply(p.getWorld());
        return partie != null && partie.jeu() instanceof PartieCacheCache j ? j : null;
    }

    /** Le bras d'un chercheur : un coup peut-être sur un cacheur figé (un faux bloc pour le serveur, c'est de l'air). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onGeste(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) {
            return;
        }
        PartieCacheCache j = jeu(event.getPlayer());
        if (j != null) {
            j.geste(event.getPlayer());
        }
    }

    /** Un cacheur change d'objet en main : les autres ne doivent toujours rien voir dans sa main invisible. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onObjetEnMain(PlayerItemHeldEvent event) {
        PartieCacheCache j = jeu(event.getPlayer());
        if (j != null) {
            j.masquerBientot(event.getPlayer());
        }
    }

    /** Le vol est permis (pour tenir debout sur un faux bloc) mais jamais utilisé : on le refuse dès qu'il commence. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVol(PlayerToggleFlightEvent event) {
        Player p = event.getPlayer();
        if (event.isFlying() && p.getGameMode() != GameMode.SPECTATOR && p.getGameMode() != GameMode.CREATIVE
                && jeu(p) != null) {
            event.setCancelled(true);
        }
    }

    private boolean arene(World w) {
        if (!Espaces.isMiniJeux(w)) {
            return false;
        }
        Partie partie = parties.apply(w);
        return partie != null && partie.jeu() instanceof PartieCacheCache;
    }

    /** Les tableaux et cadres du décor ne tombent jamais (flèche, épée, explosion…). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDecroche(HangingBreakEvent event) {
        if (arene(event.getEntity().getWorld())) {
            event.setCancelled(true);
        }
    }

    /** Les mannequins du décor ne se déshabillent pas. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMannequin(PlayerArmorStandManipulateEvent event) {
        if (arene(event.getRightClicked().getWorld())) {
            event.setCancelled(true);
        }
    }

    /** Les ornements (tableaux, cadres, mannequins) ne prennent aucun coup. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCoupOrnement(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if ((e instanceof Hanging || e instanceof ArmorStand) && arene(e.getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEchange(PlayerSwapHandItemsEvent event) {
        if (dansUnCacheCache(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFleche(PlayerPickupArrowEvent event) {
        if (dansUnCacheCache(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRamasser(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && dansUnCacheCache(p)) {
            event.setCancelled(true);
        }
    }
}
