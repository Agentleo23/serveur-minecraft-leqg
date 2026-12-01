package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * /mute &lt;joueur&gt; [durée] [raison] (permission leqg.moderation) : chat ET vocal (via MuteService).
 * Durée : « 10 » (minutes), « 30m », « 2h », « 1j », « 1h30 » ; sans durée = permanent.
 */
final class MuteCommand extends LeqgCommand {

    private final LeqgPlugin plugin;
    private final ChatModule module;

    MuteCommand(LeqgPlugin plugin, ChatModule module) {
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
            plugin.msg().send(sender, "<gray>Usage : <white>/mute \\<joueur> [durée] [raison]</white> — durée : <white>10</white>"
                    + " (minutes), <white>30m</white>, <white>2h</white>, <white>1j</white> ; sans durée : permanent. "
                    + "<dark_gray>(/unmute \\<joueur> pour annuler)");
            return;
        }
        OfflinePlayer target = resolve(args[0]);
        if (target == null) {
            plugin.msg().send(sender, "<red>Joueur inconnu : <white><n></white> (il doit s’être déjà connecté au serveur).",
                    Msg.p("n", args[0]));
            return;
        }
        String name = target.getName() != null ? target.getName() : args[0];
        if (sender instanceof Player p && p.getUniqueId().equals(target.getUniqueId())) {
            plugin.msg().send(sender, "<gray>Tu ne peux pas te rendre muet toi-même 😉");
            return;
        }
        long minutes = 0;
        int reasonFrom = 1;
        if (args.length >= 2) {
            long m = Durations.parseMinutes(args[1]);
            if (m != Durations.INVALID) {
                minutes = m;
                reasonFrom = 2;
            }
        }
        String reason = String.join(" ", Arrays.copyOfRange(args, reasonFrom, args.length)).strip();
        if (reason.length() > 200) {
            reason = reason.substring(0, 200);
        }
        boolean already = plugin.mutes().isMuted(target.getUniqueId());
        String by = ChatModule.senderLabel(sender);
        plugin.mutes().mute(target.getUniqueId(), minutes, reason, by);
        module.onMuted(target, minutes, reason, by);
        if (plugin.moderation() != null) { // l'historique des sanctions (/sanctions)
            plugin.moderation().journal().noter(target.getUniqueId(), name, fr.leqg.core.moderation.Journal.Type.MUTE, by,
                    reason, minutes > 0 ? System.currentTimeMillis() + minutes * 60_000L : 0, true);
        }

        String duree = minutes <= 0 ? "jusqu’à nouvel ordre" : "pour " + Durations.formatMinutes(minutes);
        String line = "<yellow>🔇 <white><pseudo></white> est muet (chat et vocal) <duree>.</yellow><raison><gray><suite>";
        TagResolver[] resolvers = {
                Msg.p("pseudo", name), Msg.p("duree", duree), Msg.c("raison", module.reasonPart(reason)),
                Msg.p("suite", (already ? " (mute mis à jour)" : "")
                        + (target.isOnline() ? "" : " — hors ligne : effet dès sa prochaine connexion")),
                Msg.p("par", by)};
        plugin.msg().send(sender, line, resolvers);
        module.notifyModerators(sender, "<gray><par> → </gray>" + line, resolvers);
        plugin.getLogger().info("[Mute] " + by + " a rendu " + name + " muet " + duree + (reason.isEmpty() ? "" : " : " + reason));
    }

    /** Joueur en ligne (pseudo exact), sinon joueur déjà venu (cache du serveur). */
    static OfflinePlayer resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null && (cached.isOnline() || cached.hasPlayedBefore())) {
            return cached;
        }
        return null;
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length <= 1) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                names.add(p.getName());
            }
            return filter(names, args);
        }
        if (args.length == 2) {
            return filter(List.of("5", "10", "30", "1h", "2h", "1j"), args);
        }
        return List.of();
    }
}
