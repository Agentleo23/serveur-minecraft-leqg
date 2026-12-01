package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** /unmute &lt;joueur&gt; (permission leqg.moderation) : rend la parole (chat et vocal). */
final class UnmuteCommand extends LeqgCommand {

    private final LeqgPlugin plugin;
    private final ChatModule module;

    UnmuteCommand(LeqgPlugin plugin, ChatModule module) {
        this.plugin = plugin;
        this.module = module;
    }

    @Override
    public @Nullable String requiredPermission() {
        return ChatModule.PERM_MODERATION;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (args.length == 0) {
            plugin.msg().send(sender, "<gray>Usage : <white>/unmute \\<joueur></white>");
            return;
        }
        OfflinePlayer target = MuteCommand.resolve(args[0]);
        if (target == null) {
            // joueur muet hors ligne dont le pseudo n'est plus dans le cache du serveur : on cherche dans les mutes
            for (UUID id : plugin.mutes().all().keySet()) {
                if (module.nameOf(id).equalsIgnoreCase(args[0])) {
                    target = Bukkit.getOfflinePlayer(id);
                    break;
                }
            }
        }
        if (target == null) {
            plugin.msg().send(sender, "<red>Joueur inconnu : <white><n></white>.", Msg.p("n", args[0]));
            return;
        }
        String name = target.getName() != null ? target.getName() : module.nameOf(target.getUniqueId());
        if (!plugin.mutes().unmute(target.getUniqueId())) {
            plugin.msg().send(sender, "<gray><white><n></white> n’était pas muet.", Msg.p("n", name));
            return;
        }
        module.onUnmuted(target);
        String by = ChatModule.senderLabel(sender);
        plugin.msg().send(sender, "<green>🔊 <white><pseudo></white> peut de nouveau parler (chat et vocal).",
                Msg.p("pseudo", name));
        module.notifyModerators(sender, "<gray><par> → </gray><green>🔊 <white><pseudo></white> peut de nouveau parler.",
                Msg.p("par", by), Msg.p("pseudo", name));
        plugin.getLogger().info("[Mute] " + by + " a rendu la parole à " + name + ".");
        if (plugin.moderation() != null) { // l'historique des sanctions (/sanctions)
            plugin.moderation().journal().noter(target.getUniqueId(), name, fr.leqg.core.moderation.Journal.Type.DEMUTE,
                    by, "", 0, true);
        }
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length > 1) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (UUID id : plugin.mutes().all().keySet()) { // hors ligne compris
            names.add(module.nameOf(id));
        }
        return filter(names, args);
    }
}
