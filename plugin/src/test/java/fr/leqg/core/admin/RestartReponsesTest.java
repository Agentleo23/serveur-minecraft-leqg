package fr.leqg.core.admin;

import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** « leqg redemarrer annuler » : réponse en jeu et par RCON (rcon-cli), pas en double dans la vraie console. */
class RestartReponsesTest {

    @SuppressWarnings("unchecked")
    private static <T extends CommandSender> T fake(Class<T> type) {
        return (T) Proxy.newProxyInstance(RestartReponsesTest.class.getClassLoader(), new Class<?>[]{type},
                (proxy, m, args) -> switch (m.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> 7;
                    case "toString" -> "faux " + type.getSimpleName();
                    default -> null;
                });
    }

    @Test
    void annulerRepondAuJoueurEtARcon() {
        assertTrue(RestartSubcommand.repliesToCancel(fake(Player.class)));
        assertTrue(RestartSubcommand.repliesToCancel(fake(RemoteConsoleCommandSender.class)),
                "par RCON, sans réponse, l'admin ne saurait pas si c'est annulé");
        assertFalse(RestartSubcommand.repliesToCancel(fake(ConsoleCommandSender.class)),
                "la console lit déjà « Arrêt du serveur annulé » dans son journal");
    }
}
