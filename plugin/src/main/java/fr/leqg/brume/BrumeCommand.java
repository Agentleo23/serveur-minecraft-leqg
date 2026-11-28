package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.BrumeService;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * /brume (alias /carte) : ouvre la carte de la Brume. /brume info : où en est la Brume (lisible en console).
 */
final class BrumeCommand extends LeqgCommand {

    private final BrumeModule module;

    BrumeCommand(BrumeModule module) {
        this.module = module;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("info") || !(sender instanceof Player)) {
            info(sender);
            return;
        }
        if (sub.equals("aide") || sub.equals("help")) {
            LeqgPlugin plugin = module.plugin();
            plugin.msg().send(sender, "<gold><bold>La Brume</bold>");
            plugin.msg().raw(sender, " <yellow>/brume</yellow> <gray>— ouvre la carte de la Brume (cliquer une case jaune = 1 Lueur)");
            plugin.msg().raw(sender, " <yellow>/brume info</yellow> <gray>— où en est la Brume");
            plugin.msg().raw(sender, " <yellow>/lueur</yellow> <gray>— repousser la Brume droit devant toi");
            return;
        }
        module.openMap((Player) sender);
    }

    private void info(CommandSender sender) {
        LeqgPlugin plugin = module.plugin();
        BrumeService brume = plugin.brume();
        if (plugin.state().isResetPending()) {
            plugin.msg().send(sender, BrumeModule.SUSPENDED);
            return;
        }
        if (!brume.isEnabled()) {
            plugin.msg().send(sender, "<green>La Brume s'est dissipée : tout Valbrume est libre !");
            return;
        }
        int frontier = BrumeAdmin.frontierCount(brume);
        int unlocked = brume.unlockedCount();
        int lueurs = plugin.state().getLueurs();
        plugin.msg().send(sender, "<#B8BCC8>🌫 <white><n></white> repris à la Brume · <yellow><f></yellow> "
                        + "· <gold>✦ <l></gold> en réserve",
                Msg.p("n", unlocked + (unlocked > 1 ? " chunks" : " chunk")),
                Msg.p("f", frontier + (frontier > 1 ? " libérables" : " libérable")),
                Msg.p("l", lueurs + (lueurs > 1 ? " Lueurs" : " Lueur")));
        if (sender instanceof Player p && module.territory().isOverworld(p.getWorld())) {
            Location l = p.getLocation();
            int cx = l.getBlockX() >> 4;
            int cz = l.getBlockZ() >> 4;
            plugin.msg().raw(sender, " <gray>Tu es dans le chunk <white><x>, <z></white> <dark_gray>(<b>)</dark_gray>",
                    Msg.p("x", cx), Msg.p("z", cz), Msg.c("b", module.biomeName(cx, cz)));
        }
        plugin.msg().raw(sender, " <gray>Les Terres Brûlées (Nether) : <s>",
                Msg.p("s", module.isNetherOpen() ? "ouvertes" : "scellées jusqu'au chapitre " + module.cfg().netherChapter));
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        return args.length <= 1 ? filter(List.of("info", "aide"), args) : List.of();
    }
}
