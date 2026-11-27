package fr.leqg.mtest;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.event.ChapterChangeEvent;
import fr.leqg.core.event.ChunkUnlockEvent;
import fr.leqg.core.event.VictoryEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Plugin de TEST uniquement (banc local) : simule les événements des modules encore « stub ». */
public final class MondeTestPlugin extends JavaPlugin {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        LeqgPlugin leqg = LeqgPlugin.get();
        if (args.length == 0) {
            sender.sendMessage("mtest chapitre <n> | liberer <cx> <cz> [joueur] | victoire | compter");
            return true;
        }
        switch (args[0]) {
            case "chapitre" -> {
                int n = Integer.parseInt(args[1]);
                int old = leqg.state().getChapter();
                leqg.state().setChapterRaw(n);
                Bukkit.getPluginManager().callEvent(new ChapterChangeEvent(old, n, args.length >= 3 && args[2].equals("silencieux")));
                sender.sendMessage("chapitre " + old + " -> " + n);
            }
            case "liberer" -> {
                int cx = Integer.parseInt(args[1]);
                int cz = Integer.parseInt(args[2]);
                Player p = args.length >= 4 ? Bukkit.getPlayer(args[3]) : null;
                boolean ok = leqg.brume().unlock(cx, cz, p, ChunkUnlockEvent.Cause.LUEUR);
                sender.sendMessage("liberer " + cx + "," + cz + " -> " + ok);
            }
            case "victoire" -> {
                leqg.state().setVictory(true);
                leqg.brume().setEnabled(false);
                Bukkit.getPluginManager().callEvent(new VictoryEvent(List.of("TestBot")));
                sender.sendMessage("victoire simulée");
            }
            case "sanctuaire" -> {
                leqg.state().setSanctuary("world", Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]));
                sender.sendMessage("sanctuaire déclaré construit");
            }
            case "sanssanctuaire" -> {
                leqg.state().clearSanctuary();
                sender.sendMessage("sanctuaire effacé");
            }
            case "compter" -> {
                Map<String, Integer> counts = new TreeMap<>();
                for (World w : Bukkit.getWorlds()) {
                    for (Entity e : w.getEntities()) {
                        String role = e.getPersistentDataContainer().get(Keys.ENTITY_ROLE, PersistentDataType.STRING);
                        if (role != null) {
                            counts.merge(role + "(" + e.getType().name().toLowerCase() + ")", 1, Integer::sum);
                        }
                    }
                }
                sender.sendMessage("roles: " + counts);
            }
            default -> sender.sendMessage("?");
        }
        return true;
    }
}
