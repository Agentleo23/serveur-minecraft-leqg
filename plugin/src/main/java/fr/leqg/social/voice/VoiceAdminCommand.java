package fr.leqg.social.voice;

import fr.leqg.core.Msg;
import fr.leqg.core.SpyService;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import fr.leqg.social.voice.VoiceSnapshot.PlayerVoiceState;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * /leqg voix [info|test] — état du vocal pour les admins (lisible aussi depuis la console / RCON).
 */
final class VoiceAdminCommand extends Subcommand {

    private final VoiceModule module;

    VoiceAdminCommand(VoiceModule module) {
        super("voix", "[info|test]", "Vocal : Simple Voice Chat, joueurs connectés, radios, codecs");
        this.module = module;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> info(sender);
            case "test", "bips" -> {
                if (sender instanceof Player p) {
                    boolean sounds = module.testBeeps(p);
                    module.msg().send(p, sounds
                            ? "<gray>Clic du bouton et son de début de la radio… puis, dans une seconde, le son de fin et"
                            + " le clic du bouton relâché. Tes amis entendent les sons de début et de fin ; toi, seulement"
                            + " les clics."
                            : "<gray>Clics du bouton" + (module.config().beepsEnabled() ? " et bips" : "")
                            + " (les sons de début et de fin passent par le vocal : il faut le mod Simple Voice Chat"
                            + " connecté, et les sons actifs dans voix.yml).");
                } else {
                    module.msg().send(sender, "<red>À lancer en jeu (les sons se jouent chez toi).");
                }
            }
            default -> module.msg().send(sender, "<gray>Usage : <white>/leqg voix [info|test]");
        }
    }

    private void info(CommandSender sender) {
        var msg = module.msg();
        VoiceBackend b = module.backend();
        VoiceConfig cfg = module.config();
        msg.send(sender, "<gold><b>Vocal (Simple Voice Chat)</b>");
        if (!b.isRegistered()) {
            msg.raw(sender, " <red>✘ Simple Voice Chat absent ou extension non enregistrée</red> <gray>: radio et écoute vocale"
                    + " inactives (le talkie-walkie existe mais reste muet).");
        } else {
            msg.raw(sender, " <gray>SVC <white><v></white> — extension LEQG :</gray> <e> <dark_gray>|</dark_gray> <gray>serveur vocal :</gray> <s>",
                    Msg.p("v", b.svcVersion()),
                    Msg.c("e", Msg.mm(b.isInitialized() ? "<green>initialisée ✔" : "<red>pas initialisée ✘")),
                    Msg.c("s", Msg.mm(b.isServerRunning() ? "<green>démarré ✔" : "<yellow>arrêté")));
            if (b.isServerRunning()) {
                msg.raw(sender, " <gray>Distance vocale <white><d></white> blocs, chuchotement <white><w></white> blocs.",
                        Msg.p("d", fmt(b.voiceDistance())), Msg.p("w", fmt(b.whisperDistance())));
            }
        }
        // la recette vraiment posée (celle par défaut si un ingrédient de voix.yml est inconnu)
        if (!cfg.recipeEnabled()) {
            msg.raw(sender, " <gray>Recette du talkie-walkie :</gray> <yellow>désactivée dans voix.yml</yellow>");
        } else if (module.isRecipeRegistered()) {
            msg.raw(sender, " <gray>Recette du talkie-walkie : <white><r></white> <dark_gray>(<w>)</dark_gray>",
                    Msg.p("r", module.recipeText()), Msg.p("w", module.recipePlace(false)));
        } else {
            msg.raw(sender, " <red>✘ Recette du talkie-walkie absente</red> <gray>(voir la console au démarrage)");
        }

        // joueurs et état de leur mod (noms et groupes passés en placeholders : jamais interprétés)
        List<Component> lines = new ArrayList<>();
        int connected = 0;
        int noMod = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            VoiceBackend.LinkInfo li = b.linkInfo(p.getUniqueId());
            String state;
            if (!li.known()) {
                state = "<dark_gray>? inconnu";
            } else if (!li.installed()) {
                state = "<red>✘ sans mod";
                noMod++;
            } else if (!li.connected()) {
                state = "<yellow>⚠ mod installé, non connecté";
            } else if (li.disabled()) {
                state = "<yellow>🔇 vocal coupé par le joueur";
                connected++;
            } else {
                state = "<green>✔ connecté";
                connected++;
            }
            boolean muted = module.plugin().mutes().isMuted(p.getUniqueId());
            lines.add(Msg.mm("  <white><n></white> <st><g><mu>", Msg.p("n", p.getName()), Msg.c("st", Msg.mm(state)),
                    Msg.c("g", li.group() == null ? Component.empty()
                            : Msg.mm(" <dark_gray>(groupe « <x> »)", Msg.p("x", li.group()))),
                    Msg.c("mu", muted ? Msg.mm(" <red>[muet]") : Component.empty())));
        }
        msg.raw(sender, " <gray>Joueurs : <white><n></white> en ligne — <green><c></green> <cw> au vocal, <red><m></red> sans le mod",
                Msg.p("n", Bukkit.getOnlinePlayers().size()), Msg.p("c", connected),
                Msg.p("cw", TextUtil.plural(connected, "connecté", "connectés")), Msg.p("m", noMod));
        lines.forEach(sender::sendMessage);

        // radios (d'après l'instantané)
        VoiceSnapshot snap = module.snapshot();
        List<Component> radios = new ArrayList<>();
        // un admin qui joue au Loup-Garou ne voit pas les radios du jeu (elles trahiraient les loups)
        boolean cacherJeu = sender instanceof Player joueur && module.plugin().calqueJeu().joue(joueur.getUniqueId());
        for (PlayerVoiceState s : snap.all()) {
            Frequencies.FrequencySet ecoute = cacherJeu ? s.listening().withoutReserved() : s.listening();
            int emet = cacherJeu && !Frequencies.isValid(s.transmitFrequency()) ? 0 : s.transmitFrequency();
            if (ecoute.isEmpty() && emet == 0) {
                continue;
            }
            List<String> l = new ArrayList<>();
            for (int f : ecoute.toList()) {
                l.add(Frequencies.label(f));
            }
            radios.add(Msg.mm("  <white><n></white> <gray>écoute <l></gray><t>", Msg.p("n", s.name()),
                    Msg.p("l", l.toString()),
                    Msg.c("t", emet != 0
                            ? Msg.mm(" — <aqua>en main : canal <f>", Msg.p("f", Frequencies.label(emet)))
                            : Component.empty())));
        }
        msg.raw(sender, " <gray>Radios allumées : <white><n></white>" + (cfg.radioEnabled() ? "" : " <red>(radio désactivée dans voix.yml)"),
                Msg.p("n", radios.size()));
        radios.forEach(sender::sendMessage);
        Map<UUID, Integer> tx = module.context().transmissions().activeFrequencies();
        if (!tx.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            tx.forEach((id, f) -> {
                if (cacherJeu && !Frequencies.isValid(f)) {
                    return;
                }
                PlayerVoiceState s = snap.get(id);
                sb.append(s == null ? id.toString().substring(0, 8) : s.name()).append(" → ").append(Frequencies.label(f))
                        .append(" (").append(TextUtil.count(module.context().transmissions().receiverCount(id), "auditeur", "auditeurs"))
                        .append(")  ");
            });
            msg.raw(sender, " <gray>Transmissions en cours : <aqua><t>", Msg.p("t", sb.toString().trim()));
        }
        var speakers = module.currentSpeakers();
        if (!speakers.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (UUID id : speakers) {
                PlayerVoiceState s = snap.get(id);
                names.add(s == null ? id.toString().substring(0, 8) : s.name());
            }
            msg.raw(sender, " <gray>Parlent en ce moment : <white><p>", Msg.p("p", String.join(", ", names)));
        }

        // écoute admin
        SpyService spy = module.plugin().spy();
        List<String> spies = new ArrayList<>();
        for (UUID admin : spy.spies()) {
            SpyService.SpyState st = spy.get(admin);
            Player p = Bukkit.getPlayer(admin);
            String who = p == null ? admin.toString().substring(0, 8) : p.getName();
            String what = st.mode() == SpyService.Mode.ALL ? "tout le serveur"
                    : "cible " + (st.target() == null ? "?" : nameOf(st.target()));
            spies.add(who + " (" + what + ")");
        }
        msg.raw(sender, " <gray>Écoute admin : <white><s></white>" + (cfg.spyEnabled() ? "" : " <red>(désactivée dans voix.yml)"),
                Msg.p("s", spies.isEmpty() ? "personne" : String.join(", ", spies)));

        // codecs et compteurs
        VoiceStats st = module.context().stats();
        msg.raw(sender, " <gray>Codecs radio : <white><c></white> — paquets micro <white><m></white>, radio envoyés <white><r></white>,"
                        + " écoute envoyés <white><s></white>, annulés (muets) <white><u></white>",
                Msg.p("c", b.activeCodecs()), Msg.p("m", st.micPackets.sum()), Msg.p("r", st.radioPacketsSent.sum()),
                Msg.p("s", st.spyPacketsSent.sum()), Msg.p("u", st.mutedPackets.sum()));
        msg.raw(sender, " <gray>Effet radio : <white><e></white> — <white><t></white> <tw>, trame moyenne <white><a> µs</white> (max <white><x> µs</white>), trames jetées <white><j></white>, erreurs <e2>",
                Msg.p("e", cfg.effectEnabled() ? "actif" : "désactivé"), Msg.p("t", st.transmissions.sum()),
                Msg.p("tw", st.transmissions.sum() >= 2 ? "transmissions" : "transmission"),
                Msg.p("a", String.format(Locale.ROOT, "%.0f", st.averageDspMicros())),
                Msg.p("x", String.format(Locale.ROOT, "%.0f", st.maxDspMicros())),
                Msg.p("j", st.radioDropped.sum()),
                Msg.c("e2", Msg.mm(st.errors.sum() == 0 ? "<green>0" : "<red>" + st.errors.sum())));
        msg.raw(sender, " <gray>Sons de la radio : <white><g></white> — trames envoyées <white><n></white>",
                Msg.p("g", RadioClips.describe(cfg)), Msg.p("n", st.staticPacketsSent.sum()));
        if (st.ghostPackets.sum() > 0 || st.groupsRefused.sum() > 0) {
            msg.raw(sender, " <gray>Loup-Garou : paquets de morts du jeu <white><g></white> (relayés aux morts <white><r></white>),"
                            + " groupes refusés <white><x></white>",
                    Msg.p("g", st.ghostPackets.sum()), Msg.p("r", st.ghostPacketsSent.sum()), Msg.p("x", st.groupsRefused.sum()));
        }
        if (st.lastError() != null) {
            msg.raw(sender, " <red>Dernière erreur :</red> <gray><e>", Msg.p("e", st.lastError()));
        }
    }

    private static String nameOf(UUID id) {
        Player p = Bukkit.getPlayer(id);
        return p != null ? p.getName() : id.toString().substring(0, 8);
    }

    private static String fmt(double d) {
        if (d < 0) {
            return "?";
        }
        return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.1f", d);
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        return args.length <= 1 ? LeqgCommand.filter(List.of("info", "test"), args) : List.of();
    }
}
