package fr.leqg.minijeux.jeux.loupgarou;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.Participant;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Chacun reste assis à sa place autour du feu pendant une partie de Loup-Garou en rond (thread principal) : on peut
 * tourner la tête, pas se déplacer ni sauter. Les morts (spectateurs) volent librement. Ne concerne que les arènes du
 * Loup-Garou : la survie, le salon et les autres jeux ne passent jamais par ici.
 */
public final class EcouteurLoupGarou implements Listener {

    private final Function<World, @Nullable Partie> parties;

    public EcouteurLoupGarou(Function<World, @Nullable Partie> parties) {
        this.parties = parties;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        World w = p.getWorld();
        if (!Espaces.isMiniJeux(w) || p.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        Partie partie = parties.apply(w);
        if (partie == null || !(partie.jeu() instanceof PartieLoupGarou lg) || partie.etat() != Cycle.Etat.EN_COURS
                || !partie.dansLArene(p)) {
            return;
        }
        Participant part = partie.participant(p.getUniqueId());
        if (part == null || !part.enVie()) {
            return;
        }
        Location place = lg.place(p);
        if (place == null) {
            return;
        }
        Location to = event.getTo();
        if (Math.abs(to.getX() - place.getX()) > 0.15 || Math.abs(to.getZ() - place.getZ()) > 0.15
                || to.getY() > place.getY() + 0.3 || to.getY() < place.getY() - 1.5) {
            Location back = place.clone();
            back.setYaw(to.getYaw());
            back.setPitch(to.getPitch());
            event.setTo(back);
        }
    }
}
