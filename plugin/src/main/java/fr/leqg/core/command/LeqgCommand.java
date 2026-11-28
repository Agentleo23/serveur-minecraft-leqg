package fr.leqg.core.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Base simple pour les commandes LEQG (API Paper {@link BasicCommand}).
 *
 * <p>Enregistrement, dans {@code enable()} d'un module :
 * {@code plugin.registerCommand("radio", "Talkie-walkie", List.of("talkie"), new RadioCommand(...));}</p>
 */
public abstract class LeqgCommand implements BasicCommand {

    /** Exécution (thread principal). {@code args} = arguments après le nom de la commande. */
    public abstract void execute(CommandSender sender, String[] args);

    /** Suggestions de complétion (facultatif). */
    public List<String> complete(CommandSender sender, String[] args) {
        return List.of();
    }

    /** Permission requise (null = tout le monde). */
    public @Nullable String requiredPermission() {
        return null;
    }

    @Override
    public final void execute(CommandSourceStack source, String[] args) {
        // console / RCON : réponses en texte brut (voir PlainConsole), joueurs : inchangé
        execute(PlainConsole.wrap(source.getSender()), args);
    }

    @Override
    public final Collection<String> suggest(CommandSourceStack source, String[] args) {
        return complete(source.getSender(), args);
    }

    @Override
    public final @Nullable String permission() {
        return requiredPermission();
    }

    /** Filtre les suggestions qui commencent par le dernier argument tapé. */
    public static List<String> filter(Collection<String> options, String[] args) {
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).sorted()
                .collect(Collectors.toList());
    }
}
