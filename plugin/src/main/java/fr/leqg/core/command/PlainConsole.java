package fr.leqg.core.command;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.regex.Pattern;

/**
 * Console et RCON : toutes les réponses des commandes LEQG en <b>texte brut</b>, quel que soit le module qui
 * répond (même par un {@code sender.sendMessage(composant)} direct).
 *
 * <p>Pourquoi : rcon-cli (l'outil de l'admin dans la console Jelastic) transforme les codes « § » en couleurs ANSI ;
 * le dégradé du préfixe y devenait « §xL§xE§xQ§xG » et le gris foncé du noir sur fond noir.</p>
 *
 * <p>Comment : {@link LeqgCommand} remplace l'expéditeur console / RCON par un mandataire qui implémente la même
 * interface ({@code instanceof ConsoleCommandSender} ou {@code RemoteConsoleCommandSender} reste vrai, jamais
 * {@code Player}) et délègue tout au vrai expéditeur, sauf les envois de messages, convertis en texte brut.
 * Joueurs, blocs de commande et entités : inchangés (et {@link Msg} envoie déjà du texte brut à tout non-joueur).</p>
 */
public final class PlainConsole {

    private static final Pattern LEGACY = Pattern.compile("(?s)§.");

    private PlainConsole() {
    }

    /** L'expéditeur à passer aux commandes : mandataire « texte brut » pour la console / RCON, sinon le même. */
    public static CommandSender wrap(CommandSender sender) {
        Class<?> type;
        if (sender instanceof RemoteConsoleCommandSender) {
            type = RemoteConsoleCommandSender.class;
        } else if (sender instanceof ConsoleCommandSender) {
            type = ConsoleCommandSender.class;
        } else {
            return sender;
        }
        if (Proxy.isProxyClass(sender.getClass()) && Proxy.getInvocationHandler(sender) instanceof Handler) {
            return sender; // déjà enveloppé
        }
        try {
            return (CommandSender) Proxy.newProxyInstance(PlainConsole.class.getClassLoader(), new Class<?>[]{type},
                    new Handler(sender));
        } catch (RuntimeException | LinkageError e) {
            return sender; // au pire : réponses en couleurs, jamais de commande cassée
        }
    }

    /** Codes de couleur « § » retirés (anciens textes en chaîne). */
    static String stripLegacy(String s) {
        return s == null ? null : LEGACY.matcher(s).replaceAll("");
    }

    /** Un argument d'envoi de message, converti en texte brut. */
    static Object plainArg(Object arg) {
        if (arg instanceof ComponentLike c) {
            return Component.text(Msg.plain(c.asComponent()));
        }
        if (arg instanceof String s) {
            return stripLegacy(s);
        }
        if (arg instanceof String[] arr) {
            String[] out = new String[arr.length];
            for (int i = 0; i < arr.length; i++) {
                out[i] = stripLegacy(arr[i]);
            }
            return out;
        }
        return arg;
    }

    private record Handler(CommandSender real) implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            int n = args == null ? 0 : args.length;
            switch (name) {
                case "equals" -> {
                    if (n == 1) {
                        return args[0] == proxy || real.equals(args[0]);
                    }
                }
                case "hashCode" -> {
                    if (n == 0) {
                        return real.hashCode();
                    }
                }
                case "toString" -> {
                    if (n == 0) {
                        return real.toString();
                    }
                }
                case "sendRichMessage" -> {
                    if (n >= 1 && args[0] instanceof String text) {
                        TagResolver[] resolvers = n >= 2 && args[1] instanceof TagResolver[] r ? r : new TagResolver[0];
                        real.sendMessage(Component.text(Msg.plain(Msg.mm(text, resolvers))));
                        return null;
                    }
                }
                case "sendMessage", "sendPlainMessage", "sendRawMessage", "sendActionBar" -> {
                    if (n > 0) {
                        Object[] plain = args.clone();
                        for (int i = 0; i < plain.length; i++) {
                            plain[i] = plainArg(plain[i]);
                        }
                        args = plain;
                    }
                }
                default -> {
                }
            }
            try {
                return method.invoke(real, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }
}
