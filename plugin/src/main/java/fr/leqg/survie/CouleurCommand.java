package fr.leqg.survie;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.command.LeqgCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * /couleur : la couleur de chacun sur la barre de repérage (qui est qui) ; /couleur &lt;couleur&gt; : changer la sienne,
 * si personne d'autre ne l'a.
 */
final class CouleurCommand extends LeqgCommand {

    private final LeqgPlugin plugin;
    private final SurvieModule module;

    CouleurCommand(LeqgPlugin plugin, SurvieModule module) {
        this.plugin = plugin;
        this.module = module;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (args.length == 0) {
            plugin.msg().send(sender, module.legendeCouleurs(sender instanceof Player p ? p : null));
            return;
        }
        if (!(sender instanceof Player player)) {
            plugin.msg().send(sender, "<red>Chacun choisit sa propre couleur, en jeu :</red> <white>/couleur <couleur>");
            return;
        }
        plugin.msg().send(player, module.changerCouleur(player, String.join(" ", args)));
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String n : CouleursRepere.noms()) {
            out.add(java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                    .replace(' ', '-'));
        }
        return filter(out, args);
    }
}
