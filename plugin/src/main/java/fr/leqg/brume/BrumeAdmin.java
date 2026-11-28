package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.BrumeService;
import fr.leqg.core.ChunkKey;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import fr.leqg.core.event.ChunkUnlockEvent;
import org.bukkit.Location;
import org.bukkit.block.Biome;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * /leqg brume &lt;info|on|off|liberer [rayon]|liberer &lt;cx&gt; &lt;cz&gt; [rayon]|verrouiller [cx cz]|frontiere|nether …&gt;
 * — toutes les réponses sont lisibles depuis la console / RCON.
 */
final class BrumeAdmin {

    private static final int MAX_RADIUS = 16;
    /** Entre « /leqg reset confirmer » et le redémarrage : le texte commun du noyau, comme les autres modules. */
    private static final String RESET_REFUSED = fr.leqg.core.Msg.RESET_REFUSED;

    /**
     * Ligne de {@code leqg brume info} entre « leqg reset confirmer » et le redémarrage (comme celle de {@code leqg info}) :
     * chunks libérés, frontière et Lueurs sont déjà ceux de la nouvelle partie, à zéro, alors que l'ancien monde est
     * toujours là.
     */
    static final String RESET_INFO_NOTE = " <yellow>Partie remise à zéro :</yellow> <gray>chunks libérés, frontière et"
            + " Lueurs ci-dessous sont déjà ceux de la nouvelle partie, qui commence au redémarrage du serveur.";

    /** « Ton chunk » pendant une remise à zéro en attente : rien n'est encore libéré, et la Brume est suspendue partout. */
    static final String RESET_HERE = "Brume suspendue jusqu'au redémarrage";

    private BrumeAdmin() {
    }

    static void register(BrumeModule module) {
        LeqgPlugin plugin = module.plugin();
        plugin.adminCommand().register(new Subcommand("brume",
                "<info|on|off|liberer [rayon]|liberer <cx> <cz> [rayon]|verrouiller [cx cz]|frontiere|nether [info|recalculer|agrandir <blocs>]>",
                "Gérer la Brume (chunks libérés, frontière, Nether)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
                String[] rest = args.length <= 1 ? new String[0] : Arrays.copyOfRange(args, 1, args.length);
                if (plugin.state().isResetPending() && changesState(sub, rest)) {
                    plugin.msg().send(sender, RESET_REFUSED); // tout est figé : la Brume reste suspendue, le Nether scellé
                    return;
                }
                switch (sub) {
                    case "info" -> info(module, sender);
                    case "on", "activer" -> setEnabled(module, sender, true);
                    case "off", "desactiver", "dissiper" -> setEnabled(module, sender, false);
                    case "liberer", "unlock" -> unlock(module, sender, rest);
                    case "verrouiller", "lock" -> lock(module, sender, rest);
                    case "frontiere" -> frontier(module, sender);
                    case "nether" -> nether(module, sender, rest);
                    default -> plugin.msg().send(sender, "<red>Usage : <white>/leqg brume <u>", Msg.p("u", usage()));
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                if (args.length <= 1) {
                    return LeqgCommand.filter(List.of("info", "on", "off", "liberer", "verrouiller", "frontiere", "nether"), args);
                }
                if (args.length == 2 && args[0].equalsIgnoreCase("nether")) {
                    return LeqgCommand.filter(List.of("info", "recalculer", "agrandir"), args);
                }
                if (args.length == 2 && args[0].equalsIgnoreCase("liberer")) {
                    return LeqgCommand.filter(List.of("0", "1", "2", "3"), args);
                }
                return List.of();
            }
        });
    }

    /** Sous-commandes qui changeraient la partie (refusées entre « /leqg reset confirmer » et le redémarrage). */
    static boolean changesState(String sub, String[] rest) {
        return switch (sub) {
            case "on", "activer", "off", "desactiver", "dissiper", "liberer", "unlock", "verrouiller", "lock" -> true;
            case "nether" -> rest.length > 0 && (rest[0].equalsIgnoreCase("recalculer") || rest[0].equalsIgnoreCase("agrandir"));
            default -> false;
        };
    }

    // ── info ──

    private static void info(BrumeModule module, CommandSender sender) {
        LeqgPlugin plugin = module.plugin();
        BrumeService brume = plugin.brume();
        String state;
        if (plugin.state().isResetPending()) {
            state = "suspendue (remise à zéro en attente)";
        } else if (!brume.isEnabled()) {
            state = plugin.state().isVictory() ? "dissipée (victoire)" : "dissipée (désactivée)";
        } else if (brume.unlockedCount() == 0) {
            state = "active mais NON appliquée (aucun chunk libéré)";
        } else {
            state = "active";
        }
        plugin.msg().send(sender, "<gold><bold>La Brume</bold>");
        if (plugin.state().isResetPending()) {
            plugin.msg().raw(sender, RESET_INFO_NOTE); // les chiffres ci-dessous sont déjà à zéro : le dire
        }
        plugin.msg().raw(sender, " <gray>État :</gray> <white><s></white> <dark_gray>|</dark_gray> <gray>Chunks libérés :</gray> "
                        + "<white><n></white> <dark_gray>|</dark_gray> <gray>Frontière :</gray> <yellow><f></yellow> "
                        + "<dark_gray>|</dark_gray> <gray>Lueurs :</gray> <yellow><l></yellow>",
                Msg.p("s", state), Msg.p("n", brume.unlockedCount()), Msg.p("f", frontierCount(brume)),
                Msg.p("l", plugin.state().getLueurs()));
        plugin.msg().raw(sender, " <gray>Nether :</gray> <white><d></white>", Msg.p("d", module.nether().describe()));
        plugin.msg().raw(sender, " <gray>Particules :</gray> <white><p></white> <dark_gray>(rayon <r>, max <m>/joueur)",
                Msg.p("p", module.cfg().particles ? "oui" : "non"), Msg.p("r", (int) module.cfg().particleRadius),
                Msg.p("m", module.cfg().particleMax));
        if (sender instanceof Player p && module.territory().isOverworld(p.getWorld())) {
            Location l = p.getLocation();
            int cx = l.getBlockX() >> 4;
            int cz = l.getBlockZ() >> 4;
            String here = plugin.state().isResetPending() ? RESET_HERE
                    : brume.isUnlocked(cx, cz) ? "libéré" : (brume.isFrontier(cx, cz) ? "Brume (frontière)" : "Brume");
            plugin.msg().raw(sender, " <gray>Ton chunk :</gray> <white><x>, <z></white> <dark_gray>—</dark_gray> <white><h></white> "
                            + "<dark_gray>(<b>)</dark_gray>",
                    Msg.p("x", cx), Msg.p("z", cz), Msg.p("h", here), Msg.c("b", module.biomeName(cx, cz)));
        }
    }

    static int frontierCount(BrumeService brume) {
        return frontierSet(brume).size();
    }

    /** Chunks verrouillés voisins (N/S/E/O) d'au moins un chunk libéré. */
    static Set<Long> frontierSet(BrumeService brume) {
        Set<Long> seen = new HashSet<>();
        for (long k : brume.unlockedView()) {
            int x = ChunkKey.x(k);
            int z = ChunkKey.z(k);
            int[][] nb = {{x + 1, z}, {x - 1, z}, {x, z + 1}, {x, z - 1}};
            for (int[] c : nb) {
                if (!brume.isUnlocked(c[0], c[1])) {
                    seen.add(ChunkKey.of(c[0], c[1]));
                }
            }
        }
        return seen;
    }

    // ── on / off ──

    private static void setEnabled(BrumeModule module, CommandSender sender, boolean on) {
        LeqgPlugin plugin = module.plugin();
        if (plugin.state().isVictory() && on) {
            plugin.msg().send(sender, "<yellow>La partie est gagnée : la Brume reste dissipée (victoire enregistrée).");
            return;
        }
        plugin.brume().setEnabled(on);
        module.onBrumeStateChanged();
        plugin.msg().send(sender, on
                ? "<yellow>La Brume est de retour : seuls les chunks libérés sont accessibles."
                : "<green>La Brume est dissipée : tout le monde est libre (plus de frontière, Nether sans bordure).");
        plugin.getLogger().info("[brume] " + sender.getName() + " a " + (on ? "activé" : "désactivé") + " la Brume.");
    }

    // ── liberer / verrouiller ──

    private static void unlock(BrumeModule module, CommandSender sender, String[] args) {
        LeqgPlugin plugin = module.plugin();
        int cx;
        int cz;
        int radius = 0;
        try {
            if (args.length >= 2) {
                cx = Integer.parseInt(args[0]);
                cz = Integer.parseInt(args[1]);
                if (args.length >= 3) {
                    radius = Integer.parseInt(args[2]);
                }
            } else if (sender instanceof Player p) {
                if (!module.territory().isOverworld(p.getWorld())) {
                    plugin.msg().send(sender, "<red>La Brume ne couvre que l'Overworld.");
                    return;
                }
                cx = p.getLocation().getBlockX() >> 4;
                cz = p.getLocation().getBlockZ() >> 4;
                if (args.length == 1) {
                    radius = Integer.parseInt(args[0]);
                }
            } else {
                plugin.msg().send(sender, "<red>Depuis la console : <white>/leqg brume liberer <cx> <cz> [rayon]</white> "
                        + "(coordonnées de chunk = coordonnées de bloc ÷ 16).");
                return;
            }
        } catch (NumberFormatException e) {
            plugin.msg().send(sender, "<red>Nombre invalide.");
            return;
        }
        if (radius < 0 || radius > MAX_RADIUS) {
            plugin.msg().send(sender, "<red>Rayon entre 0 et " + MAX_RADIUS + ".");
            return;
        }
        Player by = sender instanceof Player p ? p : null;
        int n = plugin.brume().unlockSquare(cx, cz, radius, by, ChunkUnlockEvent.Cause.ADMIN);
        plugin.msg().send(sender, "<green>Chunks libérés autour du chunk <x>, <z> : <n> <dark_gray>(rayon <r>, "
                        + "<t> au total)",
                Msg.p("n", n), Msg.p("x", cx), Msg.p("z", cz), Msg.p("r", radius), Msg.p("t", plugin.brume().unlockedCount()));
    }

    private static void lock(BrumeModule module, CommandSender sender, String[] args) {
        LeqgPlugin plugin = module.plugin();
        int cx;
        int cz;
        try {
            if (args.length >= 2) {
                cx = Integer.parseInt(args[0]);
                cz = Integer.parseInt(args[1]);
            } else if (sender instanceof Player p && module.territory().isOverworld(p.getWorld())) {
                cx = p.getLocation().getBlockX() >> 4;
                cz = p.getLocation().getBlockZ() >> 4;
            } else {
                plugin.msg().send(sender, "<red>Usage : <white>/leqg brume verrouiller <cx> <cz>");
                return;
            }
        } catch (NumberFormatException e) {
            plugin.msg().send(sender, "<red>Nombre invalide.");
            return;
        }
        if (!plugin.brume().lock(cx, cz)) {
            plugin.msg().send(sender, "<yellow>Le chunk <x>, <z> était déjà dans la Brume.", Msg.p("x", cx), Msg.p("z", cz));
            return;
        }
        int[] s = module.sanctuaryChunk();
        String warn = (s[0] == cx && s[1] == cz) ? " <red>⚠ C'est le chunk du Sanctuaire !" : "";
        plugin.msg().send(sender, "<yellow>Le chunk <x>, <z> retourne dans la Brume." + warn
                + " <gray>(les joueurs présents seront ramenés en lieu sûr)", Msg.p("x", cx), Msg.p("z", cz));
        module.map().refreshAll();
        module.refreshHud();
    }

    // ── frontiere ──

    private static void frontier(BrumeModule module, CommandSender sender) {
        LeqgPlugin plugin = module.plugin();
        Set<Long> set = frontierSet(plugin.brume());
        int ox;
        int oz;
        if (sender instanceof Player p && module.territory().isOverworld(p.getWorld())) {
            ox = p.getLocation().getBlockX() >> 4;
            oz = p.getLocation().getBlockZ() >> 4;
        } else {
            int[] s = module.sanctuaryChunk();
            ox = s[0];
            oz = s[1];
        }
        List<Long> list = new ArrayList<>(set);
        list.sort(Comparator.comparingDouble(k -> Math.hypot(ChunkKey.x(k) - ox, ChunkKey.z(k) - oz)));
        plugin.msg().send(sender, "<gold>Chunks de frontière (libérables) : <n>.</gold> <gray>Les plus proches :",
                Msg.p("n", list.size()));
        int shown = 0;
        for (long k : list) {
            if (shown++ >= 10) {
                break;
            }
            int x = ChunkKey.x(k);
            int z = ChunkKey.z(k);
            Biome b = module.biomeOf(x, z);
            String dir = Compass.name(x - ox, z - oz);
            plugin.msg().raw(sender, " <dark_gray>•</dark_gray> <white><x>, <z></white> <gray><d></gray> <dark_gray>—</dark_gray> <b>",
                    Msg.p("x", x), Msg.p("z", z), Msg.p("d", dir == null ? "ici" : dir),
                    Msg.c("b", b == null ? net.kyori.adventure.text.Component.text("?") : BiomeLookup.name(b)));
        }
    }

    // ── nether ──

    private static void nether(BrumeModule module, CommandSender sender, String[] args) {
        LeqgPlugin plugin = module.plugin();
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        NetherGate gate = module.nether();
        if (NetherGate.nether() == null) {
            plugin.msg().send(sender, "<red>Ce serveur n'a pas de Nether (allow-nether=false ?).");
            return;
        }
        switch (sub) {
            case "recalculer" -> {
                gate.recompute();
                plugin.msg().send(sender, "<green>Bordure du Nether recalculée.");
            }
            case "agrandir" -> {
                double step = module.cfg().netherGrow;
                if (args.length >= 2) {
                    try {
                        step = Double.parseDouble(args[1].replace(',', '.'));
                    } catch (NumberFormatException e) {
                        plugin.msg().send(sender, "<red>Nombre invalide.");
                        return;
                    }
                }
                if (!gate.grow(step, false)) {
                    plugin.msg().send(sender, "<yellow>Impossible d'agrandir (Nether pas encore ouvert, Brume dissipée "
                            + "ou taille maximale atteinte).");
                    return;
                }
                plugin.msg().send(sender, "<green>Bordure du Nether agrandie.");
            }
            default -> {
                // info
            }
        }
        plugin.msg().send(sender, "<gray>Nether : <white><d>", Msg.p("d", gate.describe()));
    }
}
