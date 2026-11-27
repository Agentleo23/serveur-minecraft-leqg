package fr.leqg.brume;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Le mur de Brume : des particules grises et blanches le long des frontières, envoyées à chaque joueur
 * SEUL et uniquement près de lui (rayon configurable, autour de sa hauteur), avec un plafond par joueur.
 * Affiche aussi le message d'approche quand on arrive à quelques blocs du bord.
 */
final class MistRenderer implements Runnable {

    private final BrumeModule module;
    private final Territory t;
    private final SplittableRandom rnd = new SplittableRandom();
    /** Joueurs actuellement à moins de « approche.distance » blocs du bord. */
    private final Set<UUID> nearBorder = new HashSet<>();

    /** Palette précalculée (couleur × taille) pour éviter d'allouer à chaque particule. */
    private List<Particle.DustOptions> palette = List.of();
    private BrumeConfig paletteFor;

    MistRenderer(BrumeModule module) {
        this.module = module;
        this.t = module.territory();
    }

    @Override
    public void run() {
        BrumeConfig cfg = module.cfg();
        World w = t.overworld();
        if (w == null || !t.active() || (!cfg.particles && cfg.approachDistance <= 0)) {
            return;
        }
        if (paletteFor != cfg) {
            palette = buildPalette(cfg);
            paletteFor = cfg;
        }
        double radius = Math.max(cfg.particleRadius, cfg.approachDistance + 1);
        for (Player p : w.getPlayers()) {
            boolean bypass = module.bypass(p);
            Location l = p.getLocation();
            List<BorderMath.Edge> edges = BorderMath.edgesNear(l.getX(), l.getZ(), radius, t);
            if (edges.isEmpty()) {
                nearBorder.remove(p.getUniqueId());
                continue;
            }
            if (cfg.particles && (!bypass || cfg.particlesInBypass) && p.getGameMode() != GameMode.SPECTATOR) {
                draw(p, l, edges, cfg);
            }
            boolean near = !bypass && cfg.approachDistance > 0
                    && BorderMath.distanceToNearest(l.getX(), l.getZ(), edges) < cfg.approachDistance;
            if (near) {
                // en arrivant près du bord : tout de suite ; si l'on y reste (on construit ?) : simple rappel espacé
                boolean arriving = nearBorder.add(p.getUniqueId());
                module.actionBar(p, "approche", arriving ? cfg.approachCooldownMs : cfg.approachRepeatMs);
            } else {
                nearBorder.remove(p.getUniqueId());
            }
        }
    }

    void forget(UUID id) {
        nearBorder.remove(id);
    }

    private void draw(Player p, Location l, List<BorderMath.Edge> edges, BrumeConfig cfg) {
        double r = cfg.particleRadius;
        double r2 = r * r;
        double px = l.getX();
        double py = l.getY();
        double pz = l.getZ();
        double total = 0;
        for (BorderMath.Edge e : edges) {
            total += e.length();
        }
        if (total <= 0) {
            return;
        }
        int budget = (int) Math.min(cfg.particleMax, Math.ceil(total * cfg.particleDensity));
        int sent = 0;
        int attempts = 0;
        double height = cfg.particleBelow + cfg.particleAbove;
        while (sent < budget && attempts < budget * 3) {
            attempts++;
            BorderMath.Edge e = pick(edges, rnd.nextDouble() * total);
            double s = rnd.nextDouble();
            double x = e.x1() + (e.x2() - e.x1()) * s;
            double z = e.z1() + (e.z2() - e.z1()) * s;
            double dx = x - px;
            double dz = z - pz;
            double d2 = dx * dx + dz * dz;
            if (d2 > r2) {
                continue;
            }
            // plus dense près du joueur, plus clairsemé au loin
            double d = Math.sqrt(d2);
            if (rnd.nextDouble() > 0.3 + 0.7 * (1 - d / r)) {
                continue;
            }
            // léger flottement autour du mur, surtout du côté de la Brume
            double off = rnd.nextDouble() * 0.7 - 0.2;
            x -= e.normalX() * off;
            z -= e.normalZ() * off;
            double y = py - cfg.particleBelow + rnd.nextDouble() * height;
            double roll = rnd.nextDouble();
            if (roll < cfg.ashShare) {
                p.spawnParticle(Particle.WHITE_ASH, x, y, z, 1, 0.2, 0.3, 0.2, 0);
            } else if (roll < cfg.ashShare + cfg.smokeShare) {
                p.spawnParticle(Particle.WHITE_SMOKE, x, y, z, 1, 0.05, 0.1, 0.05, 0.005);
            } else {
                Particle.DustOptions dust = palette.get(rnd.nextInt(palette.size()));
                p.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
            }
            sent++;
        }
    }

    private static BorderMath.Edge pick(List<BorderMath.Edge> edges, double at) {
        double acc = 0;
        for (BorderMath.Edge e : edges) {
            acc += e.length();
            if (at <= acc) {
                return e;
            }
        }
        return edges.getLast();
    }

    private static List<Particle.DustOptions> buildPalette(BrumeConfig cfg) {
        List<Particle.DustOptions> out = new ArrayList<>();
        int steps = 4;
        for (Color c : cfg.particleColors) {
            for (int i = 0; i < steps; i++) {
                float size = cfg.particleSizeMin + (cfg.particleSizeMax - cfg.particleSizeMin) * i / (steps - 1);
                out.add(new Particle.DustOptions(c, size));
            }
        }
        return List.copyOf(out);
    }
}
