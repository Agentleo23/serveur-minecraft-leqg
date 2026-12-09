package fr.leqg.minijeux.jeux.manhunt;

import fr.leqg.core.espace.MondesLies;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.World;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Ce que le Manhunt écoute dans ses mondes (thread principal) : les coups reçus (pour dire de quoi on meurt), les
 * portails pris (pour la boussole), l'arrivée dans l'End, la mort du dragon, et les chasseurs qui sortiraient de leur
 * cage avant l'heure. Ne concerne que les mondes d'une partie de Manhunt.
 */
public final class EcouteurManhunt implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurManhunt(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private @Nullable PartieManhunt jeu(@Nullable World w) {
        if (w == null || MondesLies.de(w) == null) {
            return null;
        }
        Partie p = parties.apply(w);
        return p != null && p.jeu() instanceof PartieManhunt j ? j : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCoup(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) {
            return;
        }
        PartieManhunt j = jeu(p.getWorld());
        if (j != null && j.laPartie().participant(p.getUniqueId()) != null && j.laPartie().dansLArene(p)) {
            j.coup(p, event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDragon(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof EnderDragon d)) {
            return;
        }
        PartieManhunt j = jeu(d.getWorld());
        if (j != null) {
            j.dragonTue(d.getKiller());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPortail(PlayerPortalEvent event) {
        Player p = event.getPlayer();
        PartieManhunt j = jeu(event.getFrom().getWorld());
        if (j != null && j.laPartie().participant(p.getUniqueId()) != null && j.laPartie().dansLArene(p)) {
            j.portail(p, event.getFrom(), event.getTo());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMonde(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        // la barre « Ender Dragon » de l'End de la partie : retirée dès qu'on en sort (le jeu ne la retire qu'au
        // tick suivant du combat, et l'End est supprimé juste après la fin de la partie : sans ça, elle restait
        // affichée au salon puis en survie)
        World depuis = event.getFrom();
        if (depuis.getEnvironment() == World.Environment.THE_END && jeu(depuis) != null) {
            PartieManhunt.retirerDeLaBarreDuDragon(depuis, p);
        }
        PartieManhunt j = jeu(p.getWorld());
        if (j != null && j.laPartie().participant(p.getUniqueId()) != null && j.laPartie().dansLArene(p)
                && j.laPartie().contientMonde(event.getFrom())) {
            j.changeMonde(p);
        }
    }

    /** La balise du camp et son fer ne sautent jamais (TNT, creepers, boules de feu…). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplosion(org.bukkit.event.entity.EntityExplodeEvent event) {
        PartieManhunt j = jeu(event.getEntity().getWorld());
        if (j != null) {
            event.blockList().removeIf(j::protege);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplosionBloc(org.bukkit.event.block.BlockExplodeEvent event) {
        PartieManhunt j = jeu(event.getBlock().getWorld());
        if (j != null) {
            event.blockList().removeIf(j::protege);
        }
    }

    /** … et aucun piston ne pousse ni ne tire son fer. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPiston(org.bukkit.event.block.BlockPistonExtendEvent event) {
        PartieManhunt j = jeu(event.getBlock().getWorld());
        if (j != null && event.getBlocks().stream().anyMatch(j::protege)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetour(org.bukkit.event.block.BlockPistonRetractEvent event) {
        PartieManhunt j = jeu(event.getBlock().getWorld());
        if (j != null && event.getBlocks().stream().anyMatch(j::protege)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBouge(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        if (!event.hasChangedPosition()) {
            return;
        }
        PartieManhunt j = jeu(p.getWorld());
        if (j != null && !j.cageOuverte() && j.laPartie().participant(p.getUniqueId()) != null) {
            j.bouge(p, event);
        }
    }
}
