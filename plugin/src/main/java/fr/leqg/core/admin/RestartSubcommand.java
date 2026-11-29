package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * {@code leqg redemarrer} : état du compte à rebours ; {@code leqg redemarrer <durée> [raison]} : le lancer (ou le
 * remplacer) ; {@code leqg redemarrer annuler}. Marche dans la console (sans « / ») et en jeu pour les ops.
 */
final class RestartSubcommand extends Subcommand {

    /** Le plus long texte de raison gardé (il s'affiche dans le chat de tout le monde). */
    static final int MAX_REASON = 100;

    private final LeqgPlugin plugin;
    private final RestartCountdown countdown;

    RestartSubcommand(LeqgPlugin plugin, RestartCountdown countdown) {
        super("redemarrer", "[durée|annuler] [raison]", "Redémarrage programmé, annoncé aux joueurs (ex. 10m, 30s, 1h)");
        this.plugin = plugin;
        this.countdown = countdown;
    }

    /** Qui a demandé : le pseudo de l'admin, ou « la console ». */
    static String who(CommandSender sender) {
        return sender instanceof Player p ? p.getName() : "la console";
    }

    /**
     * Qui reçoit « ✔ Compte à rebours annulé. » : tout le monde sauf la vraie console du serveur, qui lit déjà
     * l'annonce à tous dans son journal. Un admin en jeu ou par RCON (rcon-cli sur Jelastic) a sa réponse.
     */
    static boolean repliesToCancel(CommandSender sender) {
        return !(sender instanceof ConsoleCommandSender);
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String first = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (first) {
            case "", "etat", "état", "info", "?" -> state(sender);
            case "annuler", "annule", "stop", "off", "non", "cancel" -> {
                if (!countdown.cancel(who(sender))) {
                    plugin.msg().send(sender, "<gray>Aucun compte à rebours à annuler.");
                } else if (repliesToCancel(sender)) {
                    plugin.msg().send(sender, "<green>✔ Compte à rebours annulé.");
                }
            }
            default -> launch(sender, args);
        }
    }

    private void launch(CommandSender sender, String[] args) {
        int reasonFrom = 1;
        String duration = args[0];
        if (args.length >= 2 && RestartTime.isUnitWord(args[1])) {
            duration = args[0] + args[1]; // « 10 minutes »
            reasonFrom = 2;
        }
        long seconds = RestartTime.parseSeconds(duration);
        if (seconds == RestartTime.INVALID) {
            plugin.msg().send(sender, "<red>Durée non comprise : <white><d></white>.</red> <gray>Exemples : <white>30s</white>,"
                    + " <white>10m</white> (ou <white>10</white>), <white>1h</white>, <white>1h30</white>. Annuler :"
                    + " <white>leqg redemarrer annuler</white>.", Msg.p("d", args[0]));
            return;
        }
        if (seconds < 1) {
            plugin.msg().send(sender, "<red>La durée doit être d'au moins 1 seconde.</red> <gray>Exemple : <white>leqg"
                    + " redemarrer 10s</white>.");
            return;
        }
        if (seconds > RestartTime.MAX_SECONDS) {
            plugin.msg().send(sender, "<red>24 heures au plus.</red> <gray>Exemple : <white>leqg redemarrer 1h</white>.");
            return;
        }
        String reason = String.join(" ", Arrays.copyOfRange(args, reasonFrom, args.length)).strip();
        if (reason.length() > MAX_REASON) {
            reason = reason.substring(0, MAX_REASON);
        }
        long previous = countdown.start(seconds, reason, who(sender));
        plugin.msg().send(sender, "<green>✔ Compte à rebours lancé : <white><etat></white>.</green> <gray>Annuler : <white>"
                + (sender instanceof Player ? "/" : "") + "leqg redemarrer annuler</white>.", Msg.p("etat", countdown.describe()));
        if (previous >= 0) {
            plugin.msg().raw(sender, "<gray>Il remplace le précédent, qui finissait dans <white><reste></white>.",
                    Msg.p("reste", RestartTime.format(previous)));
        }
        if (sender instanceof Player) {
            plugin.msg().raw(sender, endNote(countdown.end()));
        }
    }

    private void state(CommandSender sender) {
        String slash = sender instanceof Player ? "/" : "";
        if (!countdown.isActive()) {
            plugin.msg().send(sender, "<gray>Aucun compte à rebours en cours.</gray> <dark_gray>Lancer : <white>" + slash
                    + "leqg redemarrer 10m [raison]</white> (30s, 5m, 1h, 1h30…) ; annuler : <white>" + slash
                    + "leqg redemarrer annuler</white>.");
        } else {
            plugin.msg().send(sender, "<gold>Compte à rebours en cours : <white><etat></white>.</gold> <gray>Demandé par"
                            + " <white><par></white><raison>.</gray> <dark_gray>Annuler : " + slash + "leqg redemarrer annuler",
                    Msg.p("etat", countdown.describe()), Msg.p("par", countdown.requestedBy()),
                    Msg.p("raison", countdown.reason().isEmpty() ? "" : ", raison : " + countdown.reason()));
        }
        plugin.msg().raw(sender, endNote(countdown.end()));
    }

    /** Ce qui se passe à la fin, selon config.yml (« redemarrage.fin »). */
    static String endNote(RestartCountdown.End end) {
        return end == RestartCountdown.End.ARRET
                ? "<gray>À la fin : sauvegarde, départ des joueurs, puis le serveur <white>s'arrête</white>. Relance-le avec"
                + " le bouton <white>« Démarrer »</white> du panneau (Minestrator ne le relance pas tout seul)."
                : "<gray>À la fin : sauvegarde, départ des joueurs, puis le serveur s'arrête et ton hébergeur le"
                + " <white>relance tout seul</white> (redemarrage.fin: redemarrage dans config.yml).";
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return LeqgCommand.filter(List.of("annuler", "30s", "1m", "5m", "10m", "15m"), args);
        }
        return List.of();
    }
}
