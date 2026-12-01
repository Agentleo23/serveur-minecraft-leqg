package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * {@code leqg redemarrer} : état du compte à rebours (en jeu : le menu, pour choisir la durée et la fin) ;
 * {@code leqg redemarrer <durée> [redemarrer|arreter|maintenance [durée]] [raison]} : le lancer (ou le remplacer) ;
 * {@code leqg redemarrer annuler}. Sans choix, la fin est celle de config.yml (« redemarrage.fin »). Seul le premier
 * mot après la durée est lu comme le choix ({@link ChoixFin#lireFin}). Marche dans la console (sans « / ») et en jeu
 * pour les ops.
 */
final class RestartSubcommand extends Subcommand {

    /** Le plus long texte de raison gardé (il s'affiche dans le chat de tout le monde). */
    static final int MAX_REASON = 100;

    private final LeqgPlugin plugin;
    private final RestartCountdown countdown;
    private final AdminMenus menus;

    RestartSubcommand(LeqgPlugin plugin, RestartCountdown countdown, AdminMenus menus) {
        super("redemarrer", "[durée|annuler] [redemarrer|arreter|maintenance [durée]] [raison]",
                "Redémarrage, arrêt ou maintenance après un compte à rebours annoncé (ex. 10m, 30s, 1h)");
        this.plugin = plugin;
        this.countdown = countdown;
        this.menus = menus;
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
            case "" -> {
                if (sender instanceof Player p && p.hasPermission(AdminMenus.PERM)) {
                    menus.ouvrirRedemarrage(p);
                } else {
                    state(sender);
                }
            }
            case "etat", "état", "info", "?" -> state(sender);
            case "menu" -> {
                if (sender instanceof Player p) {
                    menus.ouvrirRedemarrage(p);
                } else {
                    state(sender);
                }
            }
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
        ChoixFin.FinRedemarrage fin = ChoixFin.lireFin(args, reasonFrom);
        RestartCountdown.Plan plan = fin.fin() == null ? null : new RestartCountdown.Plan(fin.fin(), fin.maintenance());
        LancerFin.lancer(plugin, countdown, sender, seconds, fin.raison(), plan == null ? RestartCountdown.Plan.simple(countdown.end()) : plan);
    }

    private void state(CommandSender sender) {
        String slash = sender instanceof Player ? "/" : "";
        if (!countdown.isActive()) {
            plugin.msg().send(sender, "<gray>Aucun compte à rebours en cours.</gray> <dark_gray>Lancer : <white>" + slash
                    + "leqg redemarrer 10m [raison]</white> (30s, 5m, 1h, 1h30…) ; pour choisir la fin : <white>" + slash
                    + "leqg redemarrer 10m arreter</white>, <white>" + slash + "leqg redemarrer 10m maintenance 1h</white>"
                    + (sender instanceof Player ? ", ou le menu <white>/leqg redemarrer</white>" : "") + ".");
        } else {
            plugin.msg().send(sender, "<gold>Compte à rebours en cours : <white><etat></white>.</gold> <gray>Demandé par"
                            + " <white><par></white><raison>.</gray> <dark_gray>Annuler : " + slash + "leqg redemarrer annuler",
                    Msg.p("etat", countdown.describe()), Msg.p("par", countdown.requestedBy()),
                    Msg.p("raison", countdown.reason().isEmpty() ? "" : ", raison : " + countdown.reason()));
        }
        plugin.msg().raw(sender, endNote(countdown.plan()));
    }

    /** Ce qui se passe à la fin (le choix du compte à rebours, sinon celui de config.yml). */
    static String endNote(RestartCountdown.Plan plan) {
        String m = plan.avecMaintenance() ? " La maintenance (<white>" + plan.dureeMaintenance() + "</white>) est posée"
                + " juste avant : au démarrage, le serveur est <white>encore en maintenance</white> jusqu'à sa fin"
                + " (<white>maintenance off</white> pour rouvrir plus tôt)." : "";
        return switch (plan.end()) {
            case MAINTENANCE -> "<gray>À la fin : sauvegarde, puis le serveur <white>reste allumé en maintenance</white> ("
                    + plan.dureeMaintenance() + ") : les joueurs partent avec l'écran de maintenance, seuls les ops et"
                    + " les autorisés restent. <white>maintenance off</white> pour rouvrir.";
            case ARRET -> "<gray>À la fin : sauvegarde, départ des joueurs, puis le serveur <white>s'arrête</white>. Si ton"
                    + " hébergeur ne le relance pas tout seul : bouton <white>« Démarrer »</white> du panneau (Minestrator,"
                    + " lui, relance tout seul un serveur arrêté par LEQG : pour qu'il reste éteint, bouton"
                    + " <white>« Arrêter »</white> du panneau)." + m;
            case REDEMARRAGE -> "<gray>À la fin : sauvegarde, départ des joueurs, puis le serveur s'arrête et ton hébergeur"
                    + " le <white>relance tout seul</white>." + m;
        };
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return LeqgCommand.filter(List.of("annuler", "etat", "30s", "1m", "5m", "10m", "15m"), args);
        }
        if (args.length == 2 && !args[0].isEmpty() && Character.isDigit(args[0].charAt(0))) {
            return LeqgCommand.filter(List.of("redemarrer", "arreter", "maintenance"), args);
        }
        if (args.length == 3 && ChoixFin.mot(args[1]).equals("maintenance")) {
            return LeqgCommand.filter(List.of("15m", "30m", "1h", "2h", "indeterminee"), args);
        }
        return List.of();
    }
}
