package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.MuteService;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * /leqg chat [info | filtre &lt;texte&gt;] — état du module et test du filtre (lisible depuis la console / RCON).
 */
final class ChatAdminSubcommand extends Subcommand {

    private final LeqgPlugin plugin;
    private final ChatModule module;

    ChatAdminSubcommand(LeqgPlugin plugin, ChatModule module) {
        super("chat", "[info|filtre <texte>]", "Chat : état (proximité, écoute, muets) et test du filtre");
        this.plugin = plugin;
        this.module = module;
    }

    @Override
    public String permission() {
        return ChatModule.PERM_MODERATION;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "filtre", "filter", "test" -> testFilter(sender, Arrays.copyOfRange(args, 1, args.length));
            case "info" -> info(sender);
            default -> plugin.msg().send(sender, "<gray>Usage : <white>/leqg chat [info|filtre <texte>]");
        }
    }

    private void info(CommandSender sender) {
        ChatSettings s = module.settings();
        if (s == null) {
            plugin.msg().send(sender, "<red>Module chat non chargé.");
            return;
        }
        plugin.msg().send(sender, "<gold><bold>Chat</bold>");
        plugin.msg().raw(sender, " <gray>Proximité :</gray> <white><p></white> <dark_gray>|</dark_gray> <gray>préfixe global :</gray> <white><g></white>",
                Msg.p("p", s.proximity().enabled() ? ChatFormats.radiusText(s) + " blocs" : "désactivée (chat classique)"),
                Msg.p("g", s.proximity().globalPrefix().isEmpty() ? "aucun (/g seulement)" : s.proximity().globalPrefix()));
        InsultFilter f = module.filter();
        plugin.msg().raw(sender, " <gray>Filtre :</gray> <white><f></white>",
                Msg.p("f", s.filter().enabled()
                        ? f.size() + " mot(s)/expression(s), action « " + s.filter().action().name().toLowerCase(Locale.ROOT)
                        + " », messages privés " + (s.filter().privateMessages() ? "inclus" : "exclus")
                        : "désactivé"));
        List<String> spies = new ArrayList<>();
        for (UUID id : plugin.spy().spies()) {
            Player p = Bukkit.getPlayer(id);
            spies.add((p != null ? p.getName() : plugin.state().nameOf(id) + " (hors ligne)") + " : " + module.describeSpy(id));
        }
        plugin.msg().raw(sender, " <gray>En écoute :</gray> <white><e></white>",
                Msg.p("e", spies.isEmpty() ? "personne" : String.join(", ", spies)));
        List<String> muted = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Optional<MuteService.Mute> m = plugin.mutes().get(p.getUniqueId());
            m.ifPresent(mute -> muted.add(p.getName() + " (" + Durations.formatRemaining(mute.until(), now)
                    + (mute.reason().isBlank() ? "" : ", « " + mute.reason() + " »") + ")"));
        }
        plugin.msg().raw(sender, " <gray>Muets en ligne :</gray> <white><m></white>",
                Msg.p("m", muted.isEmpty() ? "aucun" : String.join(", ", muted)));
        ChatSnapshot snap = module.snapshot();
        plugin.msg().raw(sender, " <gray>Instantané :</gray> <white><n> joueur(s)</white> <dark_gray>(il y a <a> ms)</dark_gray>"
                        + " <dark_gray>| vocal : <v></dark_gray>",
                Msg.p("n", snap.size()), Msg.p("a", now - snap.takenAt()),
                Msg.p("v", module.voiceAvailable() ? "disponible" : "indisponible"));
    }

    private void testFilter(CommandSender sender, String[] words) {
        String text = String.join(" ", words).strip();
        if (text.isEmpty()) {
            plugin.msg().send(sender, "<gray>Usage : <white>/leqg chat filtre <texte></white> <dark_gray>(n’envoie rien, n’alerte personne)");
            return;
        }
        ChatSettings s = module.settings();
        InsultFilter.Result r = module.filter().check(text);
        plugin.msg().send(sender, "<gray>Texte :</gray> <white><t>", Msg.p("t", text));
        plugin.msg().raw(sender, " <gray>Normalisé :</gray> <white><n></white>",
                Msg.p("n", InsultFilter.normalizePlain(text, false)));
        if (!r.found()) {
            plugin.msg().raw(sender, " <green>✔ Rien à signaler.</green>");
        } else {
            plugin.msg().raw(sender, " <red>✘ Trouvé :</red> <white><m></white>", Msg.p("m", String.join(", ", r.entries())));
            plugin.msg().raw(sender, " <gray>Résultat (<a>) :</gray> <white><c></white>",
                    Msg.p("a", s == null ? "censurer" : s.filter().action().name().toLowerCase(Locale.ROOT)),
                    Msg.p("c", s != null && s.filter().action() == ChatSettings.FilterAction.BLOQUER
                            ? "message bloqué" : r.censor(s == null ? "***" : s.filter().replacement())));
        }
        if (s != null && !s.filter().enabled()) {
            plugin.msg().raw(sender, " <yellow>⚠ Le filtre est désactivé (filtre.actif: false) : rien n’est censuré en jeu.");
        }
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        return args.length <= 1 ? LeqgCommand.filter(List.of("info", "filtre"), args) : List.of();
    }
}
