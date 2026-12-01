package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.command.AdminCommand;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Outils de l'admin du noyau : {@code leqg redemarrer} (redémarrage programmé), {@code leqg maintenance} (durée, puis
 * rester allumé, redémarrer ou arrêter) et {@code leqg menu} (menu admin en jeu, aussi {@code /admin}).
 */
public final class AdminTools {

    private AdminTools() {
    }

    public static void registerAll(LeqgPlugin plugin, AdminCommand admin, RestartCountdown countdown, AdminMenus menus) {
        admin.register(new RestartSubcommand(plugin, countdown, menus));
        admin.register(new MaintenanceSubcommand(plugin, countdown, menus));
        admin.register(new Subcommand("menu", "[joueurs|serveur|monde|liste|maintenance|pseudo]", "Menu administrateur en jeu (aussi /admin)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                openMenu(plugin, menus, sender, args);
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return completeMenu(args);
            }
        });
    }

    /** La commande /admin : le même menu que {@code /leqg menu}, réservé aux ops. */
    public static LeqgCommand adminCommand(LeqgPlugin plugin, AdminMenus menus) {
        return new LeqgCommand() {
            @Override
            public void execute(CommandSender sender, String[] args) {
                openMenu(plugin, menus, sender, args);
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return completeMenu(args);
            }

            @Override
            public @Nullable String requiredPermission() {
                return AdminMenus.PERM;
            }
        };
    }

    static void openMenu(LeqgPlugin plugin, AdminMenus menus, CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.msg().send(sender, "<gray>Le menu admin s'ouvre en jeu : <white>/leqg menu</white> (ou <white>/admin</white>)."
                    + " Ici, dans la console : <white>leqg redemarrer</white>, <white>leqg info</white>, <white>leqg diag</white>…");
            return;
        }
        if (!p.hasPermission(AdminMenus.PERM)) {
            plugin.msg().send(p, "<red>Tu n'as pas la permission.");
            return;
        }
        String section = args.length == 0 ? "" : args[0];
        if (!menus.open(p, section)) {
            plugin.msg().send(p, "<red>Section inconnue : <white><s></white>.</red> <gray>Choix : <white>joueurs</white>,"
                    + " <white>serveur</white>, <white>monde</white>, <white>liste</white> (liste blanche),"
                    + " <white>maintenance</white>, ou le pseudo"
                    + " d'un joueur connecté.", Msg.p("s", section));
        }
    }

    static List<String> completeMenu(String[] args) {
        if (args.length > 1) {
            return List.of();
        }
        List<String> options = new ArrayList<>(AdminMenus.SECTIONS);
        for (Player p : Bukkit.getOnlinePlayers()) {
            options.add(p.getName());
        }
        return LeqgCommand.filter(options, args);
    }
}
