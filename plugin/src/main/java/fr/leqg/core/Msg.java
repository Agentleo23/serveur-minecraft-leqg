package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * Messages en MiniMessage (https://docs.advntr.dev/minimessage/format).
 *
 * <p>Exemple : {@code msg.send(player, "Tu as <gold><n></gold> Lueurs", Msg.p("n", 3))}.
 * Toujours passer les textes venant des joueurs via {@link #p(String, Object)} (échappé, jamais interprété).</p>
 */
public final class Msg {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final LeqgPlugin plugin;
    private Component prefix = Component.empty();

    public Msg(LeqgPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        prefix = MM.deserialize(plugin.getConfig().getString("prefix", "<gold>LEQG</gold> » "));
    }

    public static MiniMessage mini() {
        return MM;
    }

    /** Placeholder texte non interprété (sûr pour les noms/messages de joueurs). */
    public static TagResolver p(String key, Object value) {
        return Placeholder.unparsed(key, String.valueOf(value));
    }

    /** Placeholder composant. */
    public static TagResolver c(String key, Component value) {
        return Placeholder.component(key, value);
    }

    /** Désérialise un texte MiniMessage. */
    public static Component mm(String text, TagResolver... resolvers) {
        return MM.deserialize(text == null ? "" : text, resolvers);
    }

    public Component prefix() {
        return prefix;
    }

    /** Message avec préfixe LEQG. */
    public void send(Audience to, String text, TagResolver... resolvers) {
        to.sendMessage(prefix.append(mm(text, resolvers)));
    }

    /** Message sans préfixe. */
    public void raw(Audience to, String text, TagResolver... resolvers) {
        to.sendMessage(mm(text, resolvers));
    }

    /** Message avec préfixe à tous les joueurs + console. */
    public void broadcast(String text, TagResolver... resolvers) {
        Component c = prefix.append(mm(text, resolvers));
        Bukkit.getServer().sendMessage(c);
    }

    public void actionBar(Player player, String text, TagResolver... resolvers) {
        player.sendActionBar(mm(text, resolvers));
    }

    public void title(Audience to, String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks,
                      TagResolver... resolvers) {
        to.showTitle(Title.title(mm(title, resolvers), mm(subtitle, resolvers), Title.Times.times(
                Duration.ofMillis(fadeInTicks * 50L), Duration.ofMillis(stayTicks * 50L),
                Duration.ofMillis(fadeOutTicks * 50L))));
    }

    /** Titre à tous les joueurs en ligne. */
    public void titleAll(String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks,
                         TagResolver... resolvers) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            title(p, title, subtitle, fadeInTicks, stayTicks, fadeOutTicks, resolvers);
        }
    }
}
