package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.event.ChunkUnlockEvent;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Effets de libération d'un chunk (écoute {@link ChunkUnlockEvent}) : annonce à tous, sons, éclat de lumière et
 * brume qui se dissipe au centre du chunk pour les joueurs proches, rafraîchissement du HUD et des cartes.
 *
 * <p>Les libérations d'un même tick sont regroupées (ex. /leqg brume liberer 3 → une seule annonce). Si
 * « leqg reset confirmer » passe avant l'annonce (tick suivant), plus rien n'est raconté ni joué.</p>
 */
final class UnlockEffects implements Listener {

    /** Au-delà, on ne joue l'animation que sur les premiers chunks (sécurité). */
    private static final int MAX_ANIMATED = 9;

    private record Pending(int cx, int cz, @Nullable UUID player, String playerName, ChunkUnlockEvent.Cause cause) {
    }

    private final BrumeModule module;
    private final LeqgPlugin plugin;
    private final List<Pending> pending = new ArrayList<>();
    private BukkitTask flushTask;
    private final Set<BukkitTask> animations = new HashSet<>();

    UnlockEffects(BrumeModule module) {
        this.module = module;
        this.plugin = module.plugin();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnlock(ChunkUnlockEvent e) {
        Player p = e.getPlayer();
        pending.add(new Pending(e.getChunkX(), e.getChunkZ(), p == null ? null : p.getUniqueId(),
                p == null ? "" : p.getName(), e.getCause()));
        if (flushTask == null) {
            flushTask = Bukkit.getScheduler().runTask(plugin, this::flush);
        }
    }

    private void flush() {
        flushTask = null;
        if (pending.isEmpty()) {
            return;
        }
        List<Pending> batch = new ArrayList<>(pending);
        pending.clear();
        module.map().refreshAll();
        module.refreshHud();

        boolean reset = plugin.state().isResetPending();
        List<Pending> shown = batch.stream().filter(b -> staged(b.cause(), reset)).toList();
        if (shown.isEmpty()) {
            if (reset) {
                module.debug(() -> "Libération juste avant « leqg reset confirmer » (" + batch.size()
                        + (batch.size() >= 2 ? " chunks" : " chunk") + ") : ni annonce ni effet");
            }
            return; // zone de départ du Sanctuaire, ou partie remise à zéro entre-temps : pas de mise en scène
        }
        BrumeConfig cfg = module.cfg();
        if (cfg.announceUnlocks) {
            announce(shown);
        }
        // son doux pour tout le monde, plus marqué pour l'auteur
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.playSound(cfg.unlockGlobalSound.sound(Sound.Source.AMBIENT), Sound.Emitter.self());
        }
        World w = module.territory().overworld();
        if (w == null) {
            return;
        }
        int n = 0;
        for (Pending b : shown) {
            if (n++ >= MAX_ANIMATED) {
                break;
            }
            playBurst(w, b.cx(), b.cz());
        }
    }

    /**
     * Une libération est-elle mise en scène (annonce, sons, éclat de lumière) au tick suivant ? Pas la zone de départ
     * du Sanctuaire, et plus rien si « leqg reset confirmer » est passé entre-temps (SPEC §3) : l'annonce parlerait
     * de l'ancienne partie après celle de la remise à zéro. Logique pure, testée.
     */
    static boolean staged(ChunkUnlockEvent.Cause cause, boolean resetPending) {
        return cause != ChunkUnlockEvent.Cause.START && !resetPending;
    }

    private void announce(List<Pending> shown) {
        if (shown.size() == 1) {
            Pending b = shown.getFirst();
            TagResolver[] r = {
                    Msg.p("joueur", b.playerName()),
                    Msg.p("direction", module.directionFromSanctuary(b.cx(), b.cz())),
                    Msg.c("biome", module.biomeName(b.cx(), b.cz()).color(NamedTextColor.GRAY)),
                    Msg.p("x", b.cx()), Msg.p("z", b.cz())
            };
            broadcast(b.player() != null ? "liberation-joueur" : "liberation-anonyme", r);
            return;
        }
        UUID author = shown.getFirst().player();
        boolean sameAuthor = author != null && shown.stream().allMatch(b -> author.equals(b.player()));
        TagResolver[] r = {Msg.p("n", shown.size()), Msg.p("joueur", shown.getFirst().playerName())};
        broadcast(sameAuthor ? "liberation-plusieurs-joueur" : "liberation-plusieurs", r);
    }

    private void broadcast(String key, TagResolver[] resolvers) {
        String text = module.cfg().message(key);
        if (!text.isEmpty()) {
            plugin.msg().broadcast(text, module.common(resolvers));
        }
    }

    /**
     * Éclat de lumière au centre du chunk (colonne de lumière qui monte, anneau de brume qui s'écarte,
     * le mur du pourtour qui se dissipe), visible des joueurs proches seulement. Animation ~2 s.
     */
    private void playBurst(World w, int cx, int cz) {
        BrumeConfig cfg = module.cfg();
        double x = cx * 16 + 8.0;
        double z = cz * 16 + 8.0;
        double r2 = cfg.unlockEffectRadius * cfg.unlockEffectRadius;
        List<Player> viewers = new ArrayList<>();
        for (Player p : w.getPlayers()) {
            double dx = p.getLocation().getX() - x;
            double dz = p.getLocation().getZ() - z;
            if (dx * dx + dz * dz <= r2) {
                viewers.add(p);
            }
        }
        if (viewers.isEmpty()) {
            return;
        }
        double y = w.isChunkLoaded(cx, cz)
                ? w.getHighestBlockYAt((int) x, (int) z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1.2
                : viewers.getFirst().getLocation().getY() + 1;
        for (Player v : viewers) {
            v.playSound(cfg.unlockNearSound.sound(Sound.Source.AMBIENT), x, y, z);
        }
        BukkitRunnable anim = new BukkitRunnable() {
            private int step;

            @Override
            public void run() {
                if (step > 16 || plugin.state().isResetPending()) {
                    cancel(); // retirée de « animations » au prochain nettoyage (remise à zéro : l'éclat s'éteint)
                    return;
                }
                for (Player v : viewers) {
                    if (!v.isOnline() || v.getWorld() != w) {
                        continue;
                    }
                    // colonne de lumière
                    v.spawnParticle(Particle.END_ROD, x, y + step * 0.7, z, 3, 0.15, 0.3, 0.15, 0.01);
                    if (step % 2 == 0) {
                        v.spawnParticle(Particle.GLOW, x, y + step * 0.5, z, 4, 0.6, 0.6, 0.6, 0.0);
                    }
                    // anneau de brume qui s'écarte
                    double ring = 1.5 + step * 0.45;
                    for (int i = 0; i < 12; i++) {
                        double a = Math.PI * 2 * i / 12 + step * 0.2;
                        v.spawnParticle(Particle.CLOUD, x + Math.cos(a) * ring, y + 0.3, z + Math.sin(a) * ring,
                                1, 0.05, 0.05, 0.05, 0.01);
                    }
                    // le mur du pourtour se dissipe
                    if (step == 0 || step == 5) {
                        for (int i = 0; i <= 16; i += 2) {
                            spawnRising(v, cx * 16 + i, y, cz * 16.0);
                            spawnRising(v, cx * 16 + i, y, cz * 16 + 16.0);
                            spawnRising(v, cx * 16.0, y, cz * 16 + i);
                            spawnRising(v, cx * 16 + 16.0, y, cz * 16 + i);
                        }
                    }
                }
                step++;
            }
        };
        animations.removeIf(BukkitTask::isCancelled);
        animations.add(anim.runTaskTimer(plugin, 0L, 2L));
    }

    private static void spawnRising(Player v, double x, double y, double z) {
        v.spawnParticle(Particle.WHITE_ASH, x, y + 1, z, 2, 0.2, 0.6, 0.2, 0.0);
        v.spawnParticle(Particle.CLOUD, x, y + 0.5, z, 1, 0.1, 0.3, 0.1, 0.02);
    }

    /** Arrête les animations en cours (désactivation du module). */
    void stopAll() {
        if (flushTask != null) {
            flushTask.cancel();
            flushTask = null;
        }
        for (BukkitTask t : animations) {
            t.cancel();
        }
        animations.clear();
        pending.clear();
    }
}
