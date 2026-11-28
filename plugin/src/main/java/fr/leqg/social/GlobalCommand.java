package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /g &lt;message&gt; (alias /global, /crier) : message lu par tout le serveur. */
final class GlobalCommand extends LeqgCommand {

    private final LeqgPlugin plugin;
    private final ChatModule module;

    GlobalCommand(LeqgPlugin plugin, ChatModule module) {
        this.plugin = plugin;
        this.module = module;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.msg().send(sender, "<red>Commande réservée aux joueurs.</red> <gray>Depuis la console : <white>say \\<message></white>.");
            return;
        }
        String text = String.join(" ", args).strip();
        if (text.isEmpty()) {
            ChatSettings s = module.settings();
            String prefix = s == null ? "" : s.proximity().globalPrefix();
            plugin.msg().send(player, "<gray>Utilise <white>/g \\<message></white> pour parler à tout le serveur"
                            + (prefix.isEmpty() ? "." : ", ou commence simplement ton message par <white><p></white>."),
                    Msg.p("p", prefix));
            return;
        }
        module.sendGlobal(player, text);
    }
}
