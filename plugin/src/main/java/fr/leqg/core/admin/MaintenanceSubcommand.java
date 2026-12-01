package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * {@code leqg maintenance} : en jeu sans argument, le menu (durée, puis : rester allumé, redémarrer ou arrêter) ; en
 * texte, {@code leqg maintenance <durée|indeterminee> [rester|redemarrer|arreter [compte à rebours]] [raison]}
 * ({@link ChoixFin#lireMaintenance}). {@code off}, {@code etat}, {@code autoriser}, {@code retirer} : comme
 * /maintenance, qui continue de marcher.
 */
final class MaintenanceSubcommand extends Subcommand {

    private final LeqgPlugin plugin;
    private final RestartCountdown countdown;
    private final AdminMenus menus;

    MaintenanceSubcommand(LeqgPlugin plugin, RestartCountdown countdown, AdminMenus menus) {
        super("maintenance", "[durée|indeterminee] [rester|redemarrer|arreter] [raison] | off | etat",
                "Maintenance : seuls les admins entrent ; le serveur reste allumé, redémarre ou s'arrête");
        this.plugin = plugin;
        this.countdown = countdown;
        this.menus = menus;
    }

    @Override
    public void execute(CommandSender s, String[] args) {
        if (plugin.moderation() == null) {
            plugin.msg().send(s, "<red>La modération n'a pas démarré : maintenance impossible</red> <gray>(voir"
                    + " <white>leqg diag</white>).");
            return;
        }
        String a0 = args.length == 0 ? "" : ChoixFin.mot(args[0]);
        switch (a0) {
            case "", "menu" -> {
                if (s instanceof Player p) {
                    menus.open(p, "maintenance");
                } else {
                    plugin.moderation().commandeMaintenance().execute(s, new String[]{"etat"});
                    aide(s);
                }
            }
            case "off", "fin", "lever", "desactiver", "ouvrir", "rouvrir", "etat", "info", "statut", "autoriser",
                 "ajouter", "retirer", "enlever", "interdire" -> plugin.moderation().commandeMaintenance().execute(s, args);
            case "aide", "help", "?" -> aide(s);
            default -> {
                ChoixFin.Maintenance m;
                try {
                    m = ChoixFin.lireMaintenance(args);
                } catch (ChoixFin.Refus r) {
                    plugin.msg().send(s, r.getMessage());
                    return;
                }
                LancerFin.maintenance(plugin, countdown, s, m);
            }
        }
    }

    private void aide(CommandSender s) {
        String sl = LancerFin.slash(s);
        plugin.msg().raw(s, "<gold>Maintenance</gold> <gray>— seuls les ops et les joueurs autorisés entrent :");
        plugin.msg().raw(s, " <white>" + sl + "leqg maintenance 1h</white> <gray>: tout de suite, le serveur reste allumé"
                + " (comme <white>rester</white>)");
        plugin.msg().raw(s, " <white>" + sl + "leqg maintenance 1h redemarrer mise à jour</white> <gray>: compte à rebours"
                + " d'1 minute, puis redémarrage ; au démarrage, toujours en maintenance jusqu'à la fin");
        plugin.msg().raw(s, " <white>" + sl + "leqg maintenance indeterminee arreter 5m</white> <gray>: compte à rebours de"
                + " 5 minutes, puis arrêt ; jusqu'à <white>maintenance off</white>");
        plugin.msg().raw(s, " <gray>Durées : <white>30m</white>, <white>1h</white>, <white>2h</white>, <white>1h30</white>,"
                + " <white>indeterminee</white>. Puis : <white>rester</white>, <white>redemarrer</white> ou"
                + " <white>arreter</white> (compte à rebours facultatif juste après : <white>30s</white>, <white>5m</white>)."
                + " Le reste est la raison.");
        plugin.msg().raw(s, " <white>" + sl + "leqg maintenance off</white> <gray>(rouvrir), <white>etat</white>,"
                + " <white>autoriser|retirer \\<pseudo></white>" + (s instanceof Player ? ", et sans rien : le menu." : "."));
    }

    @Override
    public List<String> complete(CommandSender s, String[] args) {
        if (args.length <= 1) {
            return LeqgCommand.filter(List.of("15m", "30m", "1h", "2h", "indeterminee", "off", "etat", "autoriser",
                    "retirer", "aide"), args);
        }
        String a0 = ChoixFin.mot(args[0]);
        if (a0.equals("autoriser") || a0.equals("retirer")) {
            return plugin.moderation() == null ? List.of()
                    : plugin.moderation().commandeMaintenance().complete(s, args);
        }
        if (args.length == 2 && ChoixFin.duree(args, 0) != null) {
            return LeqgCommand.filter(List.of("rester", "redemarrer", "arreter"), args);
        }
        if (args.length == 3 && ChoixFin.duree(args, 0) != null) {
            ChoixFin.Action a = ChoixFin.action(args[1]);
            if (a == ChoixFin.Action.REDEMARRER || a == ChoixFin.Action.ARRETER) {
                return LeqgCommand.filter(List.of("30s", "1m", "5m", "10m"), args);
            }
        }
        return List.of();
    }
}
