package fr.leqg.core.espace;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.command.AdminCommand;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.event.EspaceChangeEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Les commandes des joueurs pour passer d'un espace à l'autre, enregistrées par le noyau (elles répondent même quand
 * le module mini-jeux ne tourne pas) :
 * <ul>
 *   <li>{@code /minijeux} : aller au salon des mini-jeux (ou, déjà là-bas, ouvrir le menu des jeux) ;</li>
 *   <li>{@code /survie} : rentrer en survie avec toutes ses affaires ;</li>
 *   <li>{@code /qg [minijeux|survie|jeux|rejoindre <jeu>|quitter|regarder]} : les mêmes, et celles du salon.</li>
 * </ul>
 */
public final class EspaceCommandes {

    private EspaceCommandes() {
    }

    public static void registerAll(LeqgPlugin plugin, EspaceService service, AdminCommand admin) {
        CoffreCommand coffre = new CoffreCommand(plugin, service);
        admin.register(coffre);
        plugin.getServer().getPluginManager().registerEvents(coffre, plugin);
        plugin.registerCommand("minijeux", "Aller aux mini-jeux (tes affaires de survie restent au chaud)",
                List.of("mj"), new MiniJeux(plugin, service));
        plugin.registerCommand("survie", "Rentrer en survie avec toutes tes affaires", List.of(), new Survie(plugin, service));
        plugin.registerCommand("qg", "Mini-jeux et survie du QG : /qg minijeux, /qg survie, /qg jeux", List.of(),
                new Qg(plugin, service));
    }

    private static boolean joueur(LeqgPlugin plugin, CommandSender sender) {
        if (sender instanceof Player) {
            return true;
        }
        plugin.msg().send(sender, "<red>Commande réservée aux joueurs</red> <gray>(admin : <white>leqg minijeux envoyer|renvoyer"
                + " \\<joueur></white>).</gray>");
        return false;
    }

    /** /minijeux : départ, ou menu si l'on y est déjà. */
    static void minijeux(LeqgPlugin plugin, EspaceService service, Player p, String label, String[] args) {
        if (Espaces.of(p) == Espace.MINIJEUX && EspaceService.marque(p)) {
            MiniJeuxPorte door = service.porte();
            if (door != null) {
                door.commande(p, label, args.length == 0 ? new String[]{"jeux"} : args);
            } else {
                plugin.msg().send(p, "<gray>Tu es aux mini-jeux. Pour rentrer : <white>/survie</white>.</gray>");
            }
            return;
        }
        service.passage().demanderDepart(p, "COMMANDE", true);
    }

    static void survie(LeqgPlugin plugin, EspaceService service, Player p) {
        service.passage().revenir(p, EspaceChangeEvent.Cause.RETOUR, false);
    }

    private static final class MiniJeux extends LeqgCommand {
        private final LeqgPlugin plugin;
        private final EspaceService service;

        MiniJeux(LeqgPlugin plugin, EspaceService service) {
            this.plugin = plugin;
            this.service = service;
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            if (joueur(plugin, sender)) {
                minijeux(plugin, service, (Player) sender, "minijeux", args);
            }
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            MiniJeuxPorte door = service.porte();
            return door == null || !(sender instanceof Player p) || Espaces.of(p) != Espace.MINIJEUX ? List.of()
                    : door.completer(sender, args);
        }
    }

    private static final class Survie extends LeqgCommand {
        private final LeqgPlugin plugin;
        private final EspaceService service;

        Survie(LeqgPlugin plugin, EspaceService service) {
            this.plugin = plugin;
            this.service = service;
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            if (joueur(plugin, sender)) {
                survie(plugin, service, (Player) sender);
            }
        }
    }

    /** /qg &lt;minijeux|survie|…&gt;. */
    private static final class Qg extends LeqgCommand {
        private final LeqgPlugin plugin;
        private final EspaceService service;

        Qg(LeqgPlugin plugin, EspaceService service) {
            this.plugin = plugin;
            this.service = service;
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            if (!joueur(plugin, sender)) {
                return;
            }
            Player p = (Player) sender;
            String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "minijeux", "mini-jeux", "mj" -> minijeux(plugin, service, p, "qg", Arrays.copyOfRange(args, 1, args.length));
                case "survie" -> survie(plugin, service, p);
                case "" -> plugin.msg().send(p, "<gold>Le QG</gold> <gray>: <white>/qg minijeux</white> (ou <white>/minijeux"
                        + "</white>) pour les mini-jeux, <white>/qg survie</white> (ou <white>/survie</white>) pour"
                        + " rentrer.</gray>");
                default -> {
                    MiniJeuxPorte door = service.porte();
                    if (door != null && Espaces.of(p) == Espace.MINIJEUX) {
                        door.commande(p, "qg", args);
                    } else {
                        plugin.msg().send(p, "<gray>Usage : <white>/qg minijeux</white> ou <white>/qg survie</white>.</gray>");
                    }
                }
            }
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            List<String> opts = new ArrayList<>(List.of("minijeux", "survie"));
            MiniJeuxPorte door = service.porte();
            if (args.length <= 1) {
                if (door != null && sender instanceof Player p && Espaces.of(p) == Espace.MINIJEUX) {
                    opts.addAll(List.of("jeux", "rejoindre", "quitter", "regarder"));
                }
                return filter(opts, args);
            }
            return door == null ? List.of() : door.completer(sender, args);
        }
    }
}
