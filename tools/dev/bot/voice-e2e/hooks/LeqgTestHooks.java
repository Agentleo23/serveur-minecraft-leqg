package leqgtest;

import fr.leqg.LeqgPlugin;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Plugin de TEST uniquement (banc local, jamais en production) : pilote l'écoute admin et le mute du
 * noyau LEQG sans dépendre du module chat (dont /ecoute et /mute ne sont pas dans ce worktree).
 * <ul>
 *   <li>{@code testspy <admin> all|off|<cible>}</li>
 *   <li>{@code testmute <joueur> on|off}</li>
 * </ul>
 */
public final class LeqgTestHooks extends JavaPlugin {

    @Override
    public void onEnable() {
        registerCommand("testspy", (BasicCommand) this::spy);
        registerCommand("testmute", (BasicCommand) this::mute);
    }

    private void spy(CommandSourceStack src, String[] args) {
        Player admin = Bukkit.getPlayerExact(args[0]);
        if (admin == null) {
            src.getSender().sendMessage("introuvable");
            return;
        }
        var spy = LeqgPlugin.get().spy();
        switch (args[1]) {
            case "all" -> spy.listenAll(admin.getUniqueId());
            case "off" -> spy.off(admin.getUniqueId());
            default -> {
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target != null) {
                    spy.listenTarget(admin.getUniqueId(), target.getUniqueId());
                }
            }
        }
        src.getSender().sendMessage("spy " + admin.getName() + " = " + spy.get(admin.getUniqueId()));
    }

    private void mute(CommandSourceStack src, String[] args) {
        Player p = Bukkit.getPlayerExact(args[0]);
        if (p == null) {
            src.getSender().sendMessage("introuvable");
            return;
        }
        if (args[1].equals("on")) {
            LeqgPlugin.get().mutes().mute(p.getUniqueId(), 0, "test", "banc");
        } else {
            LeqgPlugin.get().mutes().unmute(p.getUniqueId());
        }
        src.getSender().sendMessage("mute " + p.getName() + " = " + LeqgPlugin.get().mutes().isMuted(p.getUniqueId()));
    }
}
