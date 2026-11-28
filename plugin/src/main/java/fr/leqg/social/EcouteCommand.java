package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.SpyService;
import fr.leqg.core.command.LeqgCommand;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /ecoute — mode écoute des admins (permission leqg.ecoute), pour la modération :
 * <ul>
 *   <li>{@code /ecoute} : bascule « tout le serveur » ↔ désactivé ;</li>
 *   <li>{@code /ecoute <joueur>} : n'écouter que ce joueur (chat ET vocal, où qu'il soit) ;</li>
 *   <li>{@code /ecoute tout} / {@code /ecoute off} / {@code /ecoute info}.</li>
 * </ul>
 * Le vocal est lu par le module voice depuis {@code plugin.spy()} ; ici : l'état, l'indicateur et le chat.
 */
final class EcouteCommand extends LeqgCommand {

    private final LeqgPlugin plugin;
    private final ChatModule module;

    EcouteCommand(LeqgPlugin plugin, ChatModule module) {
        this.plugin = plugin;
        this.module = module;
    }

    @Override
    public @Nullable String requiredPermission() {
        return ChatModule.PERM_ECOUTE;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player admin)) {
            plugin.msg().send(sender, "<gray>La console lit déjà tout le chat. <white>/ecoute</white> est réservée aux admins en jeu.");
            return;
        }
        SpyService spy = plugin.spy();
        String arg = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (arg) {
            case "" -> {
                if (spy.isSpying(admin.getUniqueId())) {
                    off(admin);
                } else {
                    all(admin);
                }
            }
            case "tout", "all", "on", "serveur" -> all(admin);
            case "off", "stop", "non", "aucun" -> off(admin);
            case "info", "etat", "état", "?" -> plugin.msg().send(admin, "<gray>Écoute : <white><e></white>. "
                            + "<dark_gray>(/ecoute, /ecoute \\<joueur>, /ecoute off)",
                    Msg.p("e", module.describeSpy(admin.getUniqueId())));
            default -> {
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) {
                    target = Bukkit.getPlayer(args[0]); // début de pseudo
                }
                if (target == null) {
                    plugin.msg().send(admin, "<red>Joueur introuvable (il doit être connecté) : <white><n>", Msg.p("n", args[0]));
                    return;
                }
                if (target.equals(admin)) {
                    plugin.msg().send(admin, "<gray>Tu t’entends déjà très bien toi-même 😄 <dark_gray>(/ecoute pour tout le serveur)");
                    return;
                }
                spy.listenTarget(admin.getUniqueId(), target.getUniqueId());
                plugin.msg().send(admin, "<aqua>🎧 Écoute ciblée : <white><n></white>.</aqua> <gray>Tu lis ses messages et tu "
                                + "entends sa voix, où qu’il soit." + voiceNote() + "</gray> <dark_gray>/ecoute off pour arrêter.",
                        Msg.p("n", target.getName()));
                plugin.getLogger().info("[Écoute] " + admin.getName() + " écoute " + target.getName() + ".");
                module.refreshIndicatorNow(admin);
            }
        }
    }

    private void all(Player admin) {
        plugin.spy().listenAll(admin.getUniqueId());
        plugin.msg().send(admin, "<aqua>🎧 Écoute activée : tout le serveur.</aqua> <gray>Tu lis tout le chat (hors de portée :"
                + " <dark_aqua>👂 [Écoute]</dark_aqua>, messages privés compris) et tu entends tout le vocal."
                + voiceNote() + "</gray> <dark_gray>/ecoute pour revenir à la proximité.");
        plugin.getLogger().info("[Écoute] " + admin.getName() + " écoute tout le serveur.");
        module.refreshIndicatorNow(admin);
    }

    private void off(Player admin) {
        boolean was = plugin.spy().isSpying(admin.getUniqueId());
        plugin.spy().off(admin.getUniqueId());
        plugin.msg().send(admin, was ? "<green>🎧 Écoute désactivée : retour à la proximité normale."
                : "<gray>L’écoute n’était pas active. <white>/ecoute</white> pour écouter tout le serveur.");
        if (was) {
            plugin.getLogger().info("[Écoute] " + admin.getName() + " a arrêté l'écoute.");
        }
        module.refreshIndicatorNow(admin);
    }

    private String voiceNote() {
        return module.voiceAvailable() ? "" : " <dark_gray>(Vocal indisponible pour l’instant : seul le chat écrit est concerné.)</dark_gray>";
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length > 1) {
            return List.of();
        }
        List<String> opts = new ArrayList<>(List.of("tout", "off", "info"));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.equals(sender)) {
                opts.add(p.getName());
            }
        }
        return filter(opts, args);
    }
}
