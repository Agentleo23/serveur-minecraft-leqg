package fr.leqg.survie;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.command.LeqgCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** /hud [on|off] : affiche ou masque le tableau à droite de l'écran (réglage gardé d'une connexion à l'autre). */
final class HudCommand extends LeqgCommand {

    private final LeqgPlugin plugin;
    private final SurvieModule module;

    HudCommand(LeqgPlugin plugin, SurvieModule module) {
        this.plugin = plugin;
        this.module = module;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.msg().send(sender, "<red>Commande réservée aux joueurs</red> <gray>(chacun choisit d'afficher ou non son"
                    + " tableau).");
            return;
        }
        Boolean wanted = args.length == 0 ? null : parse(args[0]);
        if (args.length > 0 && wanted == null) {
            plugin.msg().send(player, "<gray>Usage : <white>/hud</white> (afficher ou masquer le tableau), ou"
                    + " <white>/hud on</white>, <white>/hud off</white>.");
            return;
        }
        boolean show = wanted != null ? wanted : module.isHidden(player.getUniqueId());
        module.setHidden(player, !show);
        plugin.msg().send(player, answer(show, module.settings().sidebar().enabled(), module.isSurvivalWorld(player)));
    }

    /** « on », « off », « afficher », « masquer »… ; null si le mot n'est pas reconnu. */
    static Boolean parse(String arg) {
        return switch (arg.toLowerCase(Locale.ROOT)) {
            case "on", "oui", "afficher", "affiche", "montrer", "show" -> Boolean.TRUE;
            case "off", "non", "masquer", "masque", "cacher", "hide" -> Boolean.FALSE;
            default -> null;
        };
    }

    /**
     * Réponse de /hud (logique pure, testée).
     *
     * @param show         le joueur veut voir le tableau
     * @param enabled      le tableau est activé sur le serveur (survie.yml)
     * @param survivalWorld le joueur est dans un monde de survie (ailleurs, le tableau n'apparaît pas)
     */
    static String answer(boolean show, boolean enabled, boolean survivalWorld) {
        if (!enabled) {
            return show ? "<gray>C'est noté, mais le tableau est désactivé sur ce serveur pour le moment.</gray>"
                    : "<gray>C'est noté : le tableau restera masqué (il est de toute façon désactivé pour le moment).";
        }
        if (!show) {
            return "<gray>Tableau masqué. Retape <white>/hud</white> pour le revoir.";
        }
        return survivalWorld ? "<green>Tableau affiché.</green> <gray>(<white>/hud</white> pour le masquer)"
                : "<green>C'est noté :</green> <gray>le tableau s'affichera dans les mondes de survie.";
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        return args.length <= 1 ? filter(List.of("on", "off"), args) : List.of();
    }
}
