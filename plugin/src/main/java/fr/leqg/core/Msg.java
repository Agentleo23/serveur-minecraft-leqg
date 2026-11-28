package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * Messages en MiniMessage (https://docs.advntr.dev/minimessage/format).
 *
 * <p>Exemple : {@code msg.send(player, "Tu as <gold><n></gold> Lueurs", Msg.p("n", 3))}.
 * Toujours passer les textes venant des joueurs via {@link #p(String, Object)} (échappé, jamais interprété).
 * Pour écrire un {@code <mot>} littéral dans un texte (aide, usage), l'échapper : {@code "\\<joueur>"}
 * (sinon un placeholder ou une balise du même nom le remplace).</p>
 *
 * <p>Console, RCON (rcon-cli) et blocs de commande reçoivent du <b>texte brut</b> ({@link #forAudience}) :
 * rcon-cli transforme les codes « § » en couleurs ANSI, le dégradé du préfixe y devenait « §xL§xE§xQ§xG » et le
 * gris foncé du noir sur fond noir.</p>
 */
public final class Msg {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    /**
     * Réponse commune des commandes qui changeraient la partie entre « /leqg reset confirmer » et le redémarrage :
     * {@link GameState} ignorerait le changement (la nouvelle partie est figée), on le dit plutôt que de répondre
     * comme si cela avait marché. Le même texte partout (noyau, progression, brume, monde).
     */
    public static final String RESET_REFUSED = "<red>Partie remise à zéro : redémarre d'abord le serveur.</red> "
            + "<gray>(Rien n'a été changé : la nouvelle partie commencera au redémarrage.)";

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

    /**
     * Texte brut d'un composant (ni couleurs, ni styles, ni codes « § »). Sur le serveur, les noms traduisibles
     * (objets, biomes...) sont rendus dans la langue du serveur, comme dans la console.
     */
    public static String plain(Component component) {
        return component == null ? "" : PlainTextComponentSerializer.plainText().serialize(component);
    }

    /** true pour la console, RCON, un bloc de commande… : tout expéditeur de commande qui n'est pas un joueur. */
    public static boolean isConsole(Audience to) {
        return to instanceof CommandSender && !(to instanceof Player);
    }

    /** Le message tel qu'il doit arriver chez {@code to} : en couleurs pour un joueur, en texte brut pour la console. */
    public static Component forAudience(Audience to, Component component) {
        return isConsole(to) ? Component.text(plain(component)) : component;
    }

    /** Envoie un composant déjà construit (texte brut pour la console / RCON). */
    public static void deliver(Audience to, Component component) {
        to.sendMessage(forAudience(to, component));
    }

    public Component prefix() {
        return prefix;
    }

    /** Message avec préfixe LEQG. */
    public void send(Audience to, String text, TagResolver... resolvers) {
        deliver(to, prefix.append(mm(text, resolvers)));
    }

    /** Message sans préfixe. */
    public void raw(Audience to, String text, TagResolver... resolvers) {
        deliver(to, mm(text, resolvers));
    }

    /** Message avec préfixe à tous les joueurs + console (en texte brut pour la console). */
    public void broadcast(String text, TagResolver... resolvers) {
        Component c = prefix.append(mm(text, resolvers));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(c);
        }
        deliver(Bukkit.getConsoleSender(), c);
    }

    /**
     * Barre d'action ponctuelle : elle « réserve » la barre de ce joueur {@link ActionBars#DEFAULT_HOLD_MS} pour que
     * l'indicateur permanent de /ecoute ne l'écrase pas aussitôt (avertissement de la Brume, quête, protection...).
     */
    public void actionBar(Player player, String text, TagResolver... resolvers) {
        actionBar(player, ActionBars.DEFAULT_HOLD_MS, text, resolvers);
    }

    /** Barre d'action réservée {@code holdMillis} (0 = aucune réservation, max. {@link ActionBars#MAX_HOLD_MS}). */
    public void actionBar(Player player, long holdMillis, String text, TagResolver... resolvers) {
        player.sendActionBar(mm(text, resolvers));
        ActionBars.shared().hold(player.getUniqueId(), System.currentTimeMillis(), holdMillis);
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
