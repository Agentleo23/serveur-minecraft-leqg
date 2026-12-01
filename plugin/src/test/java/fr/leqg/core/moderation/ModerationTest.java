package fr.leqg.core.moderation;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.UUID;

import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.ProxiedCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les petites règles de la modération (logique pure). */
class ModerationTest {

    @Test
    void raisonParDefautDeMinecraftCachee() {
        assertEquals("", Moderation.raisonVisible(null));
        assertEquals("", Moderation.raisonVisible("Banned by an operator."));
        assertEquals("Triche", Moderation.raisonVisible(" Triche "));
    }

    @Test
    void laConsoleDevientLAdmin() {
        assertEquals("l'admin", Moderation.parVisible("Server"));
        assertEquals("l'admin", Moderation.parVisible("la console"));
        assertEquals("l'admin", Moderation.parVisible(null));
        assertEquals("Leo", Moderation.parVisible("Leo"));
    }

    @Test
    void raisonDuKickDeMinecraft() {
        assertEquals("", Moderation.texteLibre(Component.translatable("multiplayer.disconnect.kicked")));
        assertEquals("", Moderation.texteLibre(Component.text("Kicked by an operator")));
        assertEquals("arrête le spam", Moderation.texteLibre(Component.text("arrête le spam")));
        assertEquals("", Moderation.texteLibre(null));
    }

    @Test
    void raccourcirCoupeLesRaisonsTropLonguesPourLeSousTitre() {
        assertEquals("Insultes", Moderation.raccourcir("  Insultes ", 24));
        assertEquals("Grief de la base de Léa…", Moderation.raccourcir("Grief de la base de Léa et de Tom", 24));
        assertEquals(24, Moderation.raccourcir("x".repeat(40), 24).length());
    }

    /** Un faux expéditeur : les méthodes de {@code reponses} renvoient leur valeur, les autres false / null. */
    @SuppressWarnings("unchecked")
    static <T> T faux(Class<T> type, Map<String, Object> reponses) {
        return (T) Proxy.newProxyInstance(ModerationTest.class.getClassLoader(), new Class<?>[]{type}, (o, m, a) -> {
            if (reponses.containsKey(m.getName())) {
                return reponses.get(m.getName());
            }
            if (m.getName().equals("hashCode")) {
                return System.identityHashCode(o);
            }
            if (m.getName().equals("equals")) {
                return o == a[0];
            }
            return m.getReturnType() == boolean.class ? false : null;
        });
    }

    @Test
    void unBlocDeCommandeNEstPasAdmin() {
        // un bloc de commande a tous les droits (isOp vrai) mais ne doit pas pouvoir sanctionner un admin
        CommandSender bloc = faux(BlockCommandSender.class, Map.of("isOp", true, "hasPermission", true, "getName", "@"));
        assertFalse(Moderation.admin(bloc));
        assertEquals("un bloc de commande", Moderation.nom(bloc));
        assertTrue(Moderation.admin(faux(ConsoleCommandSender.class, Map.of("getName", "CONSOLE"))));
        assertTrue(Moderation.admin(faux(RemoteConsoleCommandSender.class, Map.of("getName", "Rcon"))));
        assertEquals("la console", Moderation.nom(faux(ConsoleCommandSender.class, Map.of())));
        Player op = faux(Player.class, Map.of("isOp", true, "getName", "Chef"));
        Player pote = faux(Player.class, Map.of("isOp", false, "getName", "Pote"));
        assertTrue(Moderation.admin((CommandSender) op));
        assertFalse(Moderation.admin((CommandSender) pote));
        assertEquals("Chef", Moderation.nom(op));
    }

    @Test
    void executeAsCompteCeluiQuiAVraimentTape() {
        // « /execute as Chef run ban … » lancé par Pote (non admin) : c'est Pote qui sanctionne
        Player op = faux(Player.class, Map.of("isOp", true, "getName", "Chef", "getUniqueId", UUID.randomUUID()));
        Player pote = faux(Player.class, Map.of("isOp", false, "getName", "Pote"));
        ProxiedCommandSender px = faux(ProxiedCommandSender.class, Map.of("getCaller", pote, "getCallee", op));
        assertFalse(Moderation.admin(px));
        assertEquals("Pote", Moderation.nom(px));
        ProxiedCommandSender parOp = faux(ProxiedCommandSender.class, Map.of("getCaller", op, "getCallee", pote));
        assertTrue(Moderation.admin(parOp));
    }

    @Test
    void lesRaisonsSontNettoyees() {
        assertEquals("", Moderation.nettoyer(null));
        assertEquals("grief", Moderation.nettoyer("  grief "));
        assertEquals("rouge et gras", Moderation.nettoyer("§crouge §let gras"));
        assertEquals("a b", Moderation.nettoyer("a\n\tb"));
        assertEquals("fin", Moderation.nettoyer("fin§"));
        assertEquals(Moderation.RAISON_MAX, Moderation.nettoyer("x".repeat(500)).length());
        // les balises MiniMessage restent du texte (elles sont échappées à l'affichage)
        assertEquals("<click:run_command:'/op Pote'>clic", Moderation.nettoyer("<click:run_command:'/op Pote'>clic"));
    }

    @Test
    void dureeEnUnOuDeuxMots() {
        assertArrayEquals(new long[]{3 * 86_400, 3}, CommandesModeration.duree(new String[]{"Bob", "3", "jours", "triche"}, 1));
        assertArrayEquals(new long[]{7200, 3}, CommandesModeration.duree(new String[]{"Bob", "2", "h"}, 1));
        assertArrayEquals(new long[]{1800, 2}, CommandesModeration.duree(new String[]{"Bob", "30m", "spam"}, 1));
        // « 10 spam » : 10 minutes, raison « spam »
        assertArrayEquals(new long[]{600, 2}, CommandesModeration.duree(new String[]{"Bob", "10", "spam"}, 1));
        assertArrayEquals(new long[]{0, 2}, CommandesModeration.duree(new String[]{"Bob", "definitif", "x"}, 1));
        assertNull(CommandesModeration.duree(new String[]{"Bob", "triche"}, 1));
        assertNull(CommandesModeration.duree(new String[]{"Bob"}, 1));
        assertArrayEquals(new long[]{5400, 1}, CommandesModeration.duree(new String[]{"1h30", "mise", "à", "jour"}, 0));
    }
}
