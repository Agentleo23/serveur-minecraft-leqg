package fr.leqg.core.command;

import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * Sous-commande de /leqg (administration). Les modules en enregistrent via
 * {@code plugin.adminCommand().register(new Subcommand(...) {...})}.
 */
public abstract class Subcommand {

    private final String name;
    private final String usage;
    private final String description;

    /**
     * @param name        nom (ex. "brume")
     * @param usage       arguments (ex. "&lt;on|off|unlock [rayon]&gt;")
     * @param description description courte en français
     */
    protected Subcommand(String name, String usage, String description) {
        this.name = name;
        this.usage = usage;
        this.description = description;
    }

    public String name() {
        return name;
    }

    public String usage() {
        return usage;
    }

    public String description() {
        return description;
    }

    /** Permission requise (par défaut leqg.admin). */
    public String permission() {
        return "leqg.admin";
    }

    /** @param args arguments APRÈS le nom de la sous-commande */
    public abstract void execute(CommandSender sender, String[] args);

    public List<String> complete(CommandSender sender, String[] args) {
        return List.of();
    }
}
