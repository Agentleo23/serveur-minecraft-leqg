package fr.leqg.core.command;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Collectors;

/** /leqg &lt;sous-commande&gt; ... — routeur des sous-commandes d'administration. */
public final class AdminCommand extends LeqgCommand {

    private final LeqgPlugin plugin;
    private final Map<String, Subcommand> subs = new TreeMap<>();

    public AdminCommand(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    public void register(Subcommand sub) {
        subs.put(sub.name().toLowerCase(Locale.ROOT), sub);
    }

    public Map<String, Subcommand> subcommands() {
        return subs;
    }

    @Override
    public @Nullable String requiredPermission() {
        return null; // vérifiée par sous-commande
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("aide") || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return;
        }
        Subcommand sub = subs.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null) {
            plugin.msg().send(sender, "<red>Sous-commande inconnue : <white><s></white>. Tape <yellow>/leqg aide</yellow>.",
                    Msg.p("s", args[0]));
            return;
        }
        if (!sender.hasPermission(sub.permission())) {
            plugin.msg().send(sender, "<red>Tu n'as pas la permission.");
            return;
        }
        try {
            sub.execute(sender, Arrays.copyOfRange(args, 1, args.length));
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Erreur dans /leqg " + sub.name(), t);
            plugin.msg().send(sender, "<red>Erreur interne : <white><e></white> (voir la console)",
                    Msg.p("e", t.getClass().getSimpleName() + ": " + t.getMessage()));
        }
    }

    private void sendHelp(CommandSender sender) {
        List<Subcommand> allowed = subs.values().stream().filter(s -> sender.hasPermission(s.permission())).toList();
        if (allowed.isEmpty()) {
            // un joueur (non op) qui tape /leqg ou /lq : pas d'en-tête vide, mais ses propres commandes
            List<String> mine = playerCommands(plugin::isModuleActive);
            plugin.msg().send(sender, mine.isEmpty() ? "<red>Tu n'as pas la permission."
                            : "<red>Tu n'as pas la permission.</red> <gray>Tes commandes : <c>.",
                    Msg.c("c", Component.join(JoinConfiguration.separator(Component.text(", ", NamedTextColor.GRAY)),
                            mine.stream().map(c -> Component.text(c, NamedTextColor.YELLOW)).toList())));
            return;
        }
        plugin.msg().send(sender, "<gold><bold>Commandes d'administration</bold>");
        for (Subcommand sub : allowed) {
            plugin.msg().raw(sender, " <yellow>/leqg <n></yellow> <gray><u></gray> <dark_gray>—</dark_gray> <white><d>",
                    Msg.p("n", sub.name()), Msg.p("u", sub.usage()), Msg.p("d", sub.description()));
        }
    }

    /**
     * Commandes des joueurs qui existent en ce moment (celles des modules démarrés), pour orienter un joueur qui tape
     * /leqg : /coeur, /brume, /quetes, /journal, /radio.
     */
    static List<String> playerCommands(Predicate<String> moduleActive) {
        List<String> out = new ArrayList<>();
        if (moduleActive.test("progression")) {
            out.add("/coeur");
        }
        if (moduleActive.test("brume")) {
            out.add("/brume");
        }
        if (moduleActive.test("monde")) {
            out.add("/quetes");
        }
        if (moduleActive.test("progression")) {
            out.add("/journal");
        }
        if (moduleActive.test("voice")) {
            out.add("/radio");
        }
        return out;
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length <= 1) {
            return filter(subs.values().stream().filter(s -> sender.hasPermission(s.permission()))
                    .map(Subcommand::name).collect(Collectors.toList()), args);
        }
        Subcommand sub = subs.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null || !sender.hasPermission(sub.permission())) {
            return List.of();
        }
        return sub.complete(sender, Arrays.copyOfRange(args, 1, args.length));
    }
}
