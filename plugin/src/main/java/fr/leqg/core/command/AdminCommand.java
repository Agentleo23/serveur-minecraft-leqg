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

    /**
     * Les sous-commandes que les modules enregistrent dans leur {@code enable()}, avec leur module. Quand ce module n'a
     * pas démarré (mode sécurité, erreur au démarrage), {@code /leqg <nom>} le dit au lieu de répondre « Sous-commande
     * inconnue ». À tenir à jour avec chaque {@code adminCommand().register(...)} d'un module :
     * {@code SousCommandesDesModulesTest} échoue sinon.
     */
    static final Map<String, String> MODULE_SUBCOMMANDS = Map.ofEntries(
            Map.entry("chapitre", "progression"), Map.entry("requete", "progression"),
            Map.entry("sanctuaire", "progression"), Map.entry("victoire", "progression"),
            Map.entry("brume", "brume"),
            Map.entry("pnj", "monde"), Map.entry("quete", "monde"), Map.entry("coffre", "monde"),
            Map.entry("marchand", "monde"), Map.entry("evenement", "monde"),
            Map.entry("chat", "chat"),
            Map.entry("voix", "voice"));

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
            String module = MODULE_SUBCOMMANDS.get(args[0].toLowerCase(Locale.ROOT));
            if (module != null && !plugin.isModuleActive(module)) {
                // commande d'un module arrêté : ce n'est pas une faute de frappe, le dire clairement
                plugin.msg().send(sender, !sender.hasPermission("leqg.admin") && !sender.hasPermission("leqg.moderation")
                                ? "<red>Tu n'as pas la permission." : stoppedModule(plugin.state().isLoadFailed()),
                        Msg.p("m", module));
                return;
            }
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
            plugin.msg().raw(sender, helpLine(sub.usage()),
                    Msg.p("n", sub.name()), Msg.p("u", sub.usage()), Msg.p("d", sub.description()));
        }
        List<String> stopped = stoppedSubcommands(plugin::isModuleActive, subs.keySet());
        if (!stopped.isEmpty()) {
            plugin.msg().raw(sender, plugin.state().isLoadFailed()
                            ? "<gray>Arrêtées par le mode sécurité : <white><l></white> (voir <white>/leqg diag partie</white>)."
                            : "<gray>Indisponibles (module non démarré) : <white><l></white> (voir <white>/leqg diag</white>).",
                    Msg.p("l", String.join(", ", stopped)));
        }
    }

    /**
     * Ligne de {@code /leqg aide} pour une sous-commande ({@code <n>} nom, {@code <u>} arguments, {@code <d>}
     * description) : sans arguments, pas de partie « arguments » ni de double espace avant le tiret.
     */
    static String helpLine(@Nullable String usage) {
        return usage == null || usage.isBlank()
                ? " <yellow>/leqg <n></yellow> <dark_gray>—</dark_gray> <white><d>"
                : " <yellow>/leqg <n></yellow> <gray><u></gray> <dark_gray>—</dark_gray> <white><d>";
    }

    /**
     * Réponse à la sous-commande d'un module qui n'a pas démarré ({@code <m>} = le module) : en mode sécurité, toute
     * cette partie de LEQG est arrêtée tant que data.yml n'est pas réparé.
     */
    static String stoppedModule(boolean safeMode) {
        return safeMode
                ? "<red>Mode sécurité : cette partie de LEQG est arrêtée</red> <gray>(module <white><m></white>). Répare"
                + " data.yml puis redémarre le serveur : voir <white>/leqg diag partie</white>."
                : "<red>Le module <white><m></white> n'a pas démarré :</red> <gray>cette commande est indisponible. Voir"
                + " <white>/leqg diag <m></white> et la console du démarrage.";
    }

    /** Sous-commandes de modules arrêtés (non enregistrées), triées : pour l'aide en mode sécurité. */
    static List<String> stoppedSubcommands(Predicate<String> moduleActive, java.util.Set<String> registered) {
        return MODULE_SUBCOMMANDS.entrySet().stream()
                .filter(e -> !moduleActive.test(e.getValue()) && !registered.contains(e.getKey()))
                .map(Map.Entry::getKey).sorted().toList();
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
