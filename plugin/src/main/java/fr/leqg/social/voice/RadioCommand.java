package fr.leqg.social.voice;

import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;

/**
 * /radio [on|off|freq &lt;n&gt;|menu|info] — et, pour les admins, /radio donner [joueur] [fréquence].
 * Sans argument : aide + état du poste.
 */
final class RadioCommand extends LeqgCommand {

    private final VoiceModule module;

    RadioCommand(VoiceModule module) {
        this.module = module;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "donner", "give" -> give(sender, args);
            case "", "aide", "help" -> {
                help(sender);
                if (sender instanceof Player p) {
                    module.sendRadioInfo(p);
                }
            }
            case "info", "etat", "état" -> {
                if (sender instanceof Player p) {
                    module.sendRadioInfo(p);
                } else {
                    module.msg().send(sender, "<red>Commande réservée aux joueurs (admins : <white>/leqg voix info</white>).");
                }
            }
            case "on", "allumer" -> withPlayer(sender, p -> module.commandSetOn(p, true));
            case "off", "eteindre", "éteindre" -> withPlayer(sender, p -> module.commandSetOn(p, false));
            case "menu" -> withPlayer(sender, module::commandOpenMenu);
            case "freq", "frequence", "fréquence", "canal" -> withPlayer(sender, p -> {
                if (args.length < 2) {
                    module.msg().send(p, "<gray>Usage : <white>/radio freq \\<1–99></white>");
                    return;
                }
                OptionalInt f = Frequencies.parse(args[1]);
                if (f.isEmpty()) {
                    module.msg().send(p, "<red>Fréquence invalide : <white><v></white> — choisis un canal de 1 à 99.",
                            Msg.p("v", args[1]));
                    return;
                }
                module.commandSetFrequency(p, f.getAsInt());
            });
            default -> {
                OptionalInt f = Frequencies.parse(sub);
                if (f.isPresent() && sender instanceof Player p) {
                    module.commandSetFrequency(p, f.getAsInt()); // raccourci : /radio 7
                } else {
                    module.msg().send(sender, "<red>Je ne connais pas « <white><s></white> ».", Msg.p("s", args[0]));
                    help(sender);
                }
            }
        }
    }

    private void help(CommandSender sender) {
        var msg = module.msg();
        msg.send(sender, "<aqua><b>📻 Talkie-walkie</b></aqua> <gray>— une voix qui porte loin");
        msg.raw(sender, " <yellow>Clic droit</yellow> <gray>avec le poste : allumer / éteindre");
        msg.raw(sender, " <yellow>Accroupi + clic droit</yellow> <gray>: menu de fréquence");
        msg.raw(sender, " <yellow>/radio on</yellow><gray>, </gray><yellow>/radio off</yellow><gray>, </gray><yellow>/radio freq 7</yellow><gray>, </gray><yellow>/radio menu</yellow>");
        msg.raw(sender, " <dark_gray>En main : tu parles dans le poste. Dans l'inventaire : tu écoutes la fréquence.");
        String recipe = module.recipeText();
        if (!recipe.isEmpty()) {
            msg.raw(sender, " <yellow>Fabrication</yellow> <gray>: <r>, <w>",
                    Msg.p("r", recipe), Msg.p("w", module.recipePlace(true)));
        }
        if (sender.hasPermission("leqg.admin")) {
            msg.raw(sender, " <gold>/radio donner [joueur] [fréquence]</gold> <gray>: offrir un talkie-walkie (admin)");
        }
    }

    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission("leqg.admin")) {
            String recipe = module.recipeText();
            if (recipe.isEmpty()) {
                module.msg().send(sender, "<red>Seuls les admins peuvent faire apparaître des talkie-walkies.");
            } else {
                module.msg().send(sender, "<red>Seuls les admins peuvent faire apparaître des talkie-walkies.</red>"
                        + " <gray>Fabrique le tien <w> : <white><r></white>.", Msg.p("w", module.recipePlace(true)),
                        Msg.p("r", recipe));
            }
            return;
        }
        Player target;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                module.msg().send(sender, "<red>Joueur introuvable : <white><n>", Msg.p("n", args[1]));
                return;
            }
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            module.msg().send(sender, "<gray>Usage (console) : <white>radio donner \\<joueur> [fréquence]");
            return;
        }
        if (fr.leqg.core.espace.Espaces.isMiniJeux(target)) {
            // rien de la survie n'entre aux mini-jeux (ni n'en sort) : le talkie-walkie se donne en survie
            module.msg().send(sender, "<yellow><n> est aux mini-jeux</yellow> <gray>: le talkie-walkie se donne en survie"
                    + " (il ne marche pas là-bas).</gray>", Msg.p("n", target.getName()));
            return;
        }
        int frequency = module.config().defaultFrequency();
        if (args.length >= 3) {
            OptionalInt f = Frequencies.parse(args[2]);
            if (f.isEmpty()) {
                module.msg().send(sender, "<red>Fréquence invalide : <white><v></white> (1 à 99).", Msg.p("v", args[2]));
                return;
            }
            frequency = f.getAsInt();
        }
        module.giveRadio(target, frequency);
        module.msg().send(sender, "<green>Talkie-walkie (canal <white><f></white>) donné à <white><n></white>.",
                Msg.p("f", frequency), Msg.p("n", target.getName()));
    }

    private void withPlayer(CommandSender sender, java.util.function.Consumer<Player> action) {
        if (sender instanceof Player p) {
            action.accept(p);
        } else {
            module.msg().send(sender, "<red>Commande réservée aux joueurs.");
        }
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length <= 1) {
            List<String> opts = new ArrayList<>(List.of("on", "off", "freq", "menu", "info"));
            if (sender.hasPermission("leqg.admin")) {
                opts.add("donner");
            }
            return filter(opts, args);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && (sub.equals("freq") || sub.equals("frequence") || sub.equals("fréquence") || sub.equals("canal"))) {
            List<String> opts = new ArrayList<>();
            module.config().presets().forEach(p -> opts.add(String.valueOf(p.frequency())));
            return filter(opts, args);
        }
        if (args.length == 2 && sub.equals("donner") && sender.hasPermission("leqg.admin")) {
            List<String> names = new ArrayList<>();
            Bukkit.getOnlinePlayers().forEach(p -> names.add(p.getName()));
            return filter(names, args);
        }
        return List.of();
    }
}
