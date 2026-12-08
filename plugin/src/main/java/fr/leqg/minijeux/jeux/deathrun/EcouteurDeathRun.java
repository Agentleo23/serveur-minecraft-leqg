package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Les pièces des pièges du Death Run (thread principal) : les blocs qui tombent ne se posent jamais (ils se brisent en
 * touchant le sol), les flèches des pièges poussent les coureurs vers la fosse, les feux d'artifice ne blessent
 * personne. Ne concerne que les arènes du Death Run.
 */
public final class EcouteurDeathRun implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurDeathRun(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    private @Nullable PartieDeathRun jeu(World w) {
        if (!Espaces.isMiniJeux(w)) {
            return null;
        }
        Partie p = parties.apply(w);
        return p != null && p.jeu() instanceof PartieDeathRun j ? j : null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAtterrir(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof FallingBlock fb) || jeu(fb.getWorld()) == null) {
            return;
        }
        event.setCancelled(true);
        fb.getWorld().spawnParticle(Particle.BLOCK, fb.getLocation(), 16, 0.3, 0.2, 0.3, fb.getBlockData());
        fb.remove();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFleche(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow a)) {
            return;
        }
        PartieDeathRun j = jeu(a.getWorld());
        int i = Mecanique.piegeDe(a);
        if (j == null || i < 0) {
            return;
        }
        Partie p = parties.apply(a.getWorld());
        if (event.getHitEntity() instanceof Player pl && p != null && p.etat() == Cycle.Etat.EN_COURS
                && p.dansLArene(pl)) {
            j.flecheTouche(pl, i);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFeuDArtifice(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Firework && jeu(event.getEntity().getWorld()) != null) {
            event.setCancelled(true);
        }
    }
}
