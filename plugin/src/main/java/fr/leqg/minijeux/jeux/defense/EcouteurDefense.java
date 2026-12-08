package fr.leqg.minijeux.jeux.defense;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.World;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Ce que la Défense du QG écoute en plus du cadre (thread principal) : la mort des monstres (rien ne tombe, la prime au
 * tueur), leurs cibles (un joueur debout ou le golem, jamais à travers le mur), le feu (personne ne brûle, au soleil non
 * plus), les explosions des creepers (contre le cœur), les joueurs à terre (plus aucun coup) et les feux d'artifice
 * (sans dégâts). La survie, le salon et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurDefense implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurDefense(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private @Nullable PartieDefense jeu(@Nullable World w) {
        if (w == null || !Espaces.isMiniJeux(w)) {
            return null;
        }
        Partie partie = parties.apply(w);
        return partie != null && partie.jeu() instanceof PartieDefense j ? j : null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMort(EntityDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e instanceof Player) {
            return;
        }
        PartieDefense j = jeu(e.getWorld());
        if (j == null) {
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        j.mortMonstre(e, e.getKiller());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBrule(EntityCombustEvent event) {
        if (jeu(event.getEntity().getWorld()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCible(EntityTargetEvent event) {
        PartieDefense j = jeu(event.getEntity().getWorld());
        if (j != null) {
            j.cible(event);
        }
    }

    /** Un joueur à terre ne prend plus de coups (il attend qu'on le relève). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCoup(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p) {
            PartieDefense j = jeu(p.getWorld());
            if (j != null && j.protege(p)) {
                event.setCancelled(true);
            }
        }
    }

    /** Les feux d'artifice de la fin sont un décor : ils ne blessent personne. */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onFusee(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof org.bukkit.entity.Firework && jeu(event.getEntity().getWorld()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent event) {
        Entity e = event.getEntity();
        if (!(e instanceof Creeper)) {
            return;
        }
        PartieDefense j = jeu(e.getWorld());
        if (j != null) {
            j.explose(e);
        }
    }

    /** Un monstre ne se change jamais en un autre (noyé, foudroyé…) : il resterait hors du compte. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTransforme(EntityTransformEvent event) {
        PartieDefense j = jeu(event.getEntity().getWorld());
        if (j != null && j.estMonstre(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAllume(BlockIgniteEvent event) {
        if (jeu(event.getBlock().getWorld()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBruleBloc(BlockBurnEvent event) {
        if (jeu(event.getBlock().getWorld()) != null) {
            event.setCancelled(true);
        }
    }
}
