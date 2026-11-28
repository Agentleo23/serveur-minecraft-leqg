package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.BrumeService;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * /lueur : vise le chunk de Brume droit devant soi (direction du regard), affiche son biome et ses coordonnées,
 * l'entoure de lumière quelques secondes et propose « [Libérer pour 1 Lueur] » (cliquable) ou /lueur confirmer.
 */
final class LueurCommand extends LeqgCommand {

    private record Target(int cx, int cz, long until) {
    }

    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(0xFFD45A), 1.6f);
    private static final Particle.DustOptions PALE = new Particle.DustOptions(Color.fromRGB(0xFFF2B0), 1.1f);

    private final BrumeModule module;
    private final LeqgPlugin plugin;
    private final Map<UUID, Target> pending = new HashMap<>();
    private final Map<UUID, BukkitTask> highlights = new HashMap<>();

    LueurCommand(BrumeModule module) {
        this.module = module;
        this.plugin = module.plugin();
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.msg().send(sender, "<red>Commande réservée aux joueurs (les admins ont /leqg brume liberer).");
            return;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "confirmer", "oui", "ok" -> confirm(p);
            case "carte" -> module.openMap(p);
            case "aide", "help" -> {
                plugin.msg().send(p, "<gold><bold>Les Lueurs</bold> <gray>— 1 Lueur = 1 chunk repris à la Brume");
                plugin.msg().raw(p, " <yellow>/lueur</yellow> <gray>— regarde vers la Brume et tape la commande");
                plugin.msg().raw(p, " <yellow>/lueur confirmer</yellow> <gray>— libère le chunk visé");
                plugin.msg().raw(p, " <yellow>/brume</yellow> <gray>— la carte, pour choisir case par case");
            }
            default -> aim(p);
        }
    }

    private void aim(Player p) {
        BrumeService brume = plugin.brume();
        if (plugin.state().isResetPending()) {
            plugin.msg().send(p, BrumeModule.SUSPENDED);
            return;
        }
        if (!brume.isEnabled()) {
            module.chat(p, "resultat-brume-dissipee");
            return;
        }
        if (!module.territory().isOverworld(p.getWorld())) {
            module.chat(p, "resultat-mauvais-monde");
            return;
        }
        BrumeConfig cfg = module.cfg();
        Location l = p.getLocation();
        int[] c = BorderMath.aimedFrontier(l.getX(), l.getZ(), l.getYaw(), cfg.lueurRange, module.territory());
        if (c == null) {
            module.debug(() -> p.getName() + " (/lueur) : aucune Brume libérable droit devant (regard "
                    + Math.round(l.getYaw()) + "°, portée " + cfg.lueurRange + " chunks, depuis " + module.at(l)
                    + ") : soit tout est libre devant, soit la première Brume rencontrée ne touche pas vos terres");
            plugin.msg().send(p, "<gray>🌫 Aucune Brume libérable droit devant toi <dark_gray>(portée : <r> chunks)</dark_gray>. "
                            + "Tourne-toi vers la frontière, ou ouvre la <carte>.",
                    Msg.p("r", cfg.lueurRange), Msg.c("carte", mapButton()));
            return;
        }
        int cx = c[0];
        int cz = c[1];
        pending.put(p.getUniqueId(), new Target(cx, cz, System.currentTimeMillis() + cfg.lueurValidityMs));
        double dist = BorderMath.distanceToChunk(l.getX(), l.getZ(), cx, cz);
        module.debug(() -> p.getName() + " (/lueur) : vise le chunk " + cx + ", " + cz + " (à ~" + blocks(dist)
                + ", " + fr.leqg.progression.TextUtil.count(plugin.state().getLueurs(), "Lueur", "Lueurs") + " en réserve)");
        String dir = Compass.withArticle(cx * 16 + 8 - l.getX(), cz * 16 + 8 - l.getZ());
        plugin.msg().send(p, "<#B8BCC8>🌫 Vers <aqua><dir></aqua>, à <white>~<d></white>, la Brume recouvre : "
                        + "<white><biome></white> <dark_gray>(chunk <x>, <z>)",
                Msg.p("dir", dir == null ? "toi" : dir), Msg.p("d", blocks(dist)),
                Msg.c("biome", module.biomeName(cx, cz)), Msg.p("x", cx), Msg.p("z", cz));
        int lueurs = plugin.state().getLueurs();
        if (lueurs < BrumeService.LUEUR_COST_PER_CHUNK) {
            plugin.msg().raw(p, " <red>Il vous faut 1 Lueur</red> <gray>— faites une offrande au Cœur pour en gagner. <carte>",
                    Msg.c("carte", mapButton()));
        } else {
            plugin.msg().raw(p, " <gold>✦ <l></gold> <gray>en réserve.</gray> <bouton> <carte>",
                    Msg.p("l", lueurs + (lueurs > 1 ? " Lueurs" : " Lueur")), Msg.c("bouton", unlockButton(p, cx, cz, cfg)),
                    Msg.c("carte", mapButton()));
        }
        highlight(p, cx, cz, cfg.highlightSeconds);
        module.play(p, "minecraft:item.lodestone_compass.lock", 0.7f, 1.3f);
    }

    /** Distance arrondie au bloc, accordée sur le nombre AFFICHÉ : « 1 bloc », « 2 blocs » (1,6 → « 2 blocs »). */
    static String blocks(double dist) {
        long d = Math.round(dist);
        return d + (d >= 2 ? " blocs" : " bloc");
    }

    private Component unlockButton(Player p, int cx, int cz, BrumeConfig cfg) {
        UUID id = p.getUniqueId();
        return Component.text("[Libérer pour 1 Lueur]", NamedTextColor.GREEN)
                .hoverEvent(HoverEvent.showText(Msg.mm("<gray>Repousser la Brume du chunk <white><x>, <z></white>"
                        + "<newline><dark_gray>(ou tape /lueur confirmer)", Msg.p("x", cx), Msg.p("z", cz))))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player clicker && clicker.getUniqueId().equals(id)) {
                        unlock(clicker, cx, cz);
                    }
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMillis(cfg.lueurValidityMs)).build()));
    }

    private static Component mapButton() {
        return Component.text("[Carte]", NamedTextColor.AQUA)
                .hoverEvent(HoverEvent.showText(Component.text("Ouvrir la carte de la Brume", NamedTextColor.GRAY)))
                .clickEvent(ClickEvent.runCommand("/brume"));
    }

    private void confirm(Player p) {
        Target target = pending.get(p.getUniqueId());
        if (target == null || System.currentTimeMillis() > target.until()) {
            module.debug(() -> p.getName() + " (/lueur confirmer) : " + (target == null ? "aucun chunk visé"
                    : "visée du chunk " + target.cx() + ", " + target.cz() + " expirée"));
            pending.remove(p.getUniqueId());
            plugin.msg().send(p, "<gray>Aucun chunk visé. Regarde vers la Brume et tape <yellow>/lueur</yellow> d'abord.");
            return;
        }
        unlock(p, target.cx(), target.cz());
    }

    private void unlock(Player p, int cx, int cz) {
        pending.remove(p.getUniqueId());
        BrumeService.UnlockResult r = plugin.brume().tryUnlockWithLueur(p, cx, cz);
        module.sendUnlockResult(p, cx, cz, "/lueur", r);
        if (r == BrumeService.UnlockResult.OK) {
            stopHighlight(p.getUniqueId());
        }
    }

    // ── contour lumineux du chunk visé (visible du seul joueur) ──

    private void highlight(Player p, int cx, int cz, int seconds) {
        stopHighlight(p.getUniqueId());
        if (seconds <= 0) {
            return;
        }
        int pulses = Math.max(1, seconds * 2);
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int n;

            @Override
            public void run() {
                // (partie remise à zéro entre-temps : plus rien à libérer, le contour s'éteint)
                if (n++ >= pulses || !p.isOnline() || !module.territory().isOverworld(p.getWorld())
                        || plugin.state().isResetPending()) {
                    stopHighlight(p.getUniqueId());
                    return;
                }
                drawOutline(p, cx, cz);
            }
        }, 0L, 10L);
        highlights.put(p.getUniqueId(), task);
    }

    private void drawOutline(Player p, int cx, int cz) {
        Location l = p.getLocation();
        double y = l.getY() + 0.3;
        double x0 = cx * 16.0;
        double z0 = cz * 16.0;
        int budget = 96;
        for (int i = 0; i <= 16 && budget > 0; i++) {
            double[][] pts = {{x0 + i, z0}, {x0 + i, z0 + 16}, {x0, z0 + i}, {x0 + 16, z0 + i}};
            for (double[] pt : pts) {
                double dx = pt[0] - l.getX();
                double dz = pt[1] - l.getZ();
                if (dx * dx + dz * dz > 32 * 32) {
                    continue;
                }
                p.spawnParticle(Particle.DUST, pt[0], y, pt[1], 1, 0, 0, 0, 0, GOLD);
                p.spawnParticle(Particle.DUST, pt[0], y + 1.2, pt[1], 1, 0, 0.2, 0, 0, PALE);
                budget -= 2;
            }
        }
    }

    private void stopHighlight(UUID id) {
        BukkitTask t = highlights.remove(id);
        if (t != null) {
            t.cancel();
        }
    }

    void forget(UUID id) {
        pending.remove(id);
        stopHighlight(id);
    }

    void clearAll() {
        pending.clear();
        for (BukkitTask t : highlights.values()) {
            t.cancel();
        }
        highlights.clear();
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        return args.length <= 1 ? filter(List.of("confirmer", "carte", "aide"), args) : List.of();
    }
}
