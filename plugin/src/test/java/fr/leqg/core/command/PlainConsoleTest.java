package fr.leqg.core.command;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Console / RCON : les réponses arrivent en texte brut, sans « § » ni couleurs, quel que soit l'envoi. */
class PlainConsoleTest {

    /** Faux expéditeur : enregistre ce qu'il reçoit. */
    @SuppressWarnings("unchecked")
    private static <T extends CommandSender> T fake(Class<T> type, List<Object> received) {
        return (T) Proxy.newProxyInstance(PlainConsoleTest.class.getClassLoader(), new Class<?>[]{type}, (proxy, m, args) -> {
            switch (m.getName()) {
                case "sendMessage" -> {
                    received.add(args[0]);
                    return null;
                }
                case "getName" -> {
                    return "Rcon";
                }
                case "hasPermission", "isOp" -> {
                    return true;
                }
                case "equals" -> {
                    return proxy == args[0];
                }
                case "hashCode" -> {
                    return 42;
                }
                case "toString" -> {
                    return "faux " + type.getSimpleName();
                }
                default -> {
                    return null;
                }
            }
        });
    }

    @Test
    void rconRecoitDuTexteBrut() {
        List<Object> got = new ArrayList<>();
        RemoteConsoleCommandSender real = fake(RemoteConsoleCommandSender.class, got);
        CommandSender s = PlainConsole.wrap(real);
        assertTrue(s instanceof RemoteConsoleCommandSender, "reste un expéditeur RCON (instanceof)");
        assertFalse(s instanceof Player);
        assertEquals("Rcon", s.getName());
        assertTrue(s.hasPermission("leqg.admin"));

        Component colored = Msg.mm("<gradient:#8ec5fc:#e0c3fc><bold>LEQG</bold></gradient> <dark_gray>»</dark_gray>"
                + " <red>Bonjour <white>à toi");
        s.sendMessage(colored);
        s.sendMessage((ComponentLike) Component.text("lien", NamedTextColor.AQUA));
        s.sendMessage("§x§8§e§c§5§f§cL§r§7 gris");
        s.sendMessage(new String[]{"§aun", "§bdeux"});
        s.sendRichMessage("<gold>riche <n>", Msg.p("n", 3));

        assertEquals(5, got.size(), got.toString());
        assertEquals(Component.text("LEQG » Bonjour à toi"), got.get(0));
        assertEquals(Style.empty(), ((Component) got.get(0)).style());
        assertEquals(Component.text("lien"), got.get(1));
        assertEquals("L gris", got.get(2));
        assertTrue(got.get(3) instanceof String[] arr && arr[0].equals("un") && arr[1].equals("deux"), got.get(3).toString());
        assertEquals(Component.text("riche 3"), got.get(4));
    }

    @Test
    void consoleEnveloppeeUneSeuleFois() {
        List<Object> got = new ArrayList<>();
        ConsoleCommandSender real = fake(ConsoleCommandSender.class, got);
        CommandSender once = PlainConsole.wrap(real);
        assertTrue(once instanceof ConsoleCommandSender);
        assertSame(once, PlainConsole.wrap(once), "pas de double enveloppe");
        assertTrue(once.equals(once));
        assertEquals(42, once.hashCode());
        assertEquals("faux ConsoleCommandSender", once.toString());
    }

    @Test
    void joueurInchange() {
        List<Object> got = new ArrayList<>();
        Player p = fake(Player.class, got);
        assertSame(p, PlainConsole.wrap(p));
    }

    @Test
    void msgTexteBrutPourLaConsoleSeulement() {
        List<Object> got = new ArrayList<>();
        RemoteConsoleCommandSender rcon = fake(RemoteConsoleCommandSender.class, got);
        Player player = fake(Player.class, got);
        Component c = Msg.mm("<yellow>⚠ <white>Attention");
        assertTrue(Msg.isConsole(rcon));
        assertFalse(Msg.isConsole(player));
        assertEquals(Component.text("⚠ Attention"), Msg.forAudience(rcon, c));
        assertSame(c, Msg.forAudience(player, c));
        assertEquals("", Msg.plain(null));
        Msg.deliver(rcon, c);
        assertEquals(Component.text("⚠ Attention"), got.getLast());
    }

    @Test
    void motEchappeResteLitteralMemeAvecUnPlaceholderDuMemeNom() {
        // le bug de « /leqg lueurs » : « <n> » de l'usage était remplacé par le nombre de Lueurs
        assertEquals("Lueurs : 0. Usage : /leqg lueurs <donner|retirer|definir> 0",
                Msg.plain(Msg.mm("Lueurs : <n>. Usage : /leqg lueurs <donner|retirer|definir> <n>", Msg.p("n", 0))));
        assertEquals("Lueurs : 0. Usage : /leqg lueurs <donner|retirer|definir> <nombre>",
                Msg.plain(Msg.mm("Lueurs : <n>. Usage : /leqg lueurs \\<donner|retirer|definir> \\<nombre>", Msg.p("n", 0))));
        assertEquals("/mute <joueur> et <n>", Msg.plain(Msg.mm("/mute \\<joueur> et \\<n>", Msg.p("n", 5))));
    }
}
