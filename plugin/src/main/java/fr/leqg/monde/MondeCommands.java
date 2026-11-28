package fr.leqg.monde;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.quete.QuestDef;
import fr.leqg.monde.quete.QuestManager;
import fr.leqg.monde.quete.QuestState;
import fr.leqg.monde.util.DayPhase;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Commandes du module : /quetes (joueurs) et /leqg pnj|quete|coffre|marchand|evenement (admin). */
final class MondeCommands {

    /** Comme les commandes des modules progression et brume entre « /leqg reset confirmer » et le redémarrage. */
    static final String RESET_REFUSED = "<red>Partie remise à zéro : redémarre d'abord le serveur.</red> "
            + "<gray>(Rien n'a été changé : la nouvelle partie commencera au redémarrage.)";

    private MondeCommands() {
    }

    /**
     * Sous-commandes admin qui changeraient la partie (Gardiens, quêtes, Coffres de Brume, Orvin, Nuit de Brume) :
     * refusées entre « /leqg reset confirmer » et le redémarrage, comme celles de la Brume. Les consultations
     * ({@code liste}, {@code info}, {@code coffre pages} sans nombre, {@code coffre page <n>}) restent permises.
     *
     * @param sub  la sous-commande ({@code pnj}, {@code quete}, {@code coffre}, {@code marchand}, {@code evenement})
     * @param args ses arguments
     */
    static boolean changesState(String sub, String[] args) {
        String a = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "pnj" -> a.equals("respawn") || a.equals("recreer") || a.equals("recréer");
            case "quete" -> args.length >= 2 && switch (args[1].toLowerCase(Locale.ROOT)) {
                case "passer", "skip", "terminer", "finir", "definir", "set" -> true;
                default -> false;
            };
            case "coffre" -> switch (a) {
                case "", "liste", "page" -> false;
                case "pages" -> args.length >= 2;
                default -> true; // « ici » ou des coordonnées : un coffre posé
            };
            case "marchand" -> a.equals("venir") || a.equals("arriver") || a.equals("partir");
            case "evenement" -> a.equals("nuit") || a.equals("stop") || a.equals("fin");
            default -> false;
        };
    }

    /** true (et la réponse est envoyée) si la sous-commande est refusée parce qu'une remise à zéro attend. */
    private static boolean refused(LeqgPlugin plugin, CommandSender sender, String sub, String[] args) {
        if (plugin.state().isResetPending() && changesState(sub, args)) {
            plugin.msg().send(sender, RESET_REFUSED); // tout est figé jusqu'au redémarrage
            return true;
        }
        return false;
    }

    /** « leqg quete » et « leqg quete <pnj> info » entre « leqg reset confirmer » et le redémarrage. */
    static final String QUESTS_FROZEN = "<gray>Partie remise à zéro : quêtes figées jusqu'au redémarrage"
            + " (la nouvelle partie en tirera d'autres).";

    private static void frozenNote(LeqgPlugin plugin, CommandSender sender) {
        if (plugin.state().isResetPending()) {
            plugin.msg().raw(sender, " " + QUESTS_FROZEN);
        }
    }

    /**
     * Marque d'une quête dans « leqg quete liste », avec la règle du tirage ({@code QuestManager.roll} et
     * {@code QuestRoller.roll}) : ✔ si elle peut être proposée maintenant (chapitre, victoire, poids non nul). Une
     * fois la partie gagnée, une quête « apres-victoire: false » est marquée « avant la victoire seulement ».
     * Logique pure, testée.
     */
    static String availability(QuestDef d, int chapter, boolean victory) {
        if (victory && !d.afterVictory()) {
            return " <dark_gray>(avant la victoire seulement)";
        }
        if (d.weight() <= 0) {
            return " <dark_gray>(poids 0 : jamais tirée au sort)";
        }
        return d.availableAt(chapter, victory) ? " <green>✔" : "";
    }

    static void register(LeqgPlugin plugin, MondeModule module) {
        plugin.registerCommand("quetes", "Quêtes des Gardiens du Sanctuaire (progression commune)",
                List.of("quete", "quests"), new LeqgCommand() {
                    @Override
                    public void execute(CommandSender sender, String[] args) {
                        module.quests().sendOverview(sender);
                    }
                });

        var admin = plugin.adminCommand();

        admin.register(new Subcommand("pnj", "<liste|respawn>", "Gardiens du Sanctuaire (PNJ)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (refused(plugin, sender, "pnj", args)) {
                    return;
                }
                String a = args.length == 0 ? "liste" : args[0].toLowerCase(Locale.ROOT);
                switch (a) {
                    case "respawn", "recreer", "recréer" -> {
                        if (!plugin.sanctuary().isBuilt()) {
                            plugin.msg().send(sender, "<red>Le Sanctuaire n'est pas construit : les Gardiens n'ont nulle part où aller.");
                            return;
                        }
                        int n = module.npcs().respawnAll();
                        plugin.msg().send(sender, "<green>Gardiens recréés <gray>(anciennes entités retirées : <n>). "
                                + "Ceux dont le chunk n'est pas chargé apparaîtront à la prochaine visite.", Msg.p("n", n));
                        module.npcs().describe().forEach(s -> plugin.msg().raw(sender, " <gray>• <white><s>", Msg.p("s", s)));
                    }
                    default -> {
                        plugin.msg().send(sender, "<gold><bold>Gardiens du Sanctuaire</bold>");
                        module.npcs().describe().forEach(s -> plugin.msg().raw(sender, " <gray>• <white><s>", Msg.p("s", s)));
                    }
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return args.length <= 1 ? LeqgCommand.filter(List.of("liste", "respawn"), args) : List.of();
            }
        });

        admin.register(new Subcommand("quete", "<pnj> <info|passer|terminer|definir <id>> | liste [pnj]",
                "Quêtes des Gardiens (Sila, Bram, Elya)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (refused(plugin, sender, "quete", args)) {
                    return;
                }
                QuestManager q = module.quests();
                if (args.length == 0) {
                    plugin.msg().send(sender, "<gold><bold>Quêtes actives</bold> <gray>— /leqg quete <pnj> <info|passer|terminer|definir <id>>");
                    q.diagnostics().forEach(s -> plugin.msg().raw(sender, " <gray>• <white><s>", Msg.p("s", s)));
                    frozenNote(plugin, sender);
                    return;
                }
                if (args[0].equalsIgnoreCase("liste")) {
                    String filter = args.length >= 2 ? NpcConfig.resolveId(args[1]) : null;
                    int ch = plugin.state().getChapter();
                    boolean victory = plugin.state().isVictory();
                    for (QuestDef d : q.config().quests().values()) {
                        if (filter != null && !filter.equals(d.giver())) {
                            continue;
                        }
                        boolean bad = q.invalidQuests().contains(d.id());
                        plugin.msg().raw(sender, " <white><id></white> <dark_gray>(<g>, <t>, ch. <min>–<max>)</dark_gray><bad>",
                                Msg.p("id", d.id()), Msg.p("g", module.npcs().displayName(d.giver())), Msg.p("t", d.type().key()),
                                Msg.p("min", d.chapterMin()), Msg.p("max", d.chapterMax() >= 99 ? "fin" : d.chapterMax()),
                                Msg.c("bad", bad ? Msg.mm(" <red>✘ invalide") : Msg.mm(availability(d, ch, victory))));
                    }
                    return;
                }
                String giver = NpcConfig.resolveId(args[0]);
                if (giver == null || !QuestManager.GIVERS.contains(giver)) {
                    plugin.msg().send(sender, "<red>Gardien inconnu : <white><g></white> (sila, bram, elya).", Msg.p("g", args[0]));
                    return;
                }
                String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "info";
                switch (action) {
                    case "passer", "skip" -> {
                        QuestDef d = q.skip(giver);
                        plugin.msg().send(sender, d == null ? "<yellow>Quête abandonnée ; aucune autre quête n'est possible pour l'instant."
                                : "<green>Nouvelle quête pour <g> : <gold><t>", Msg.c("g", module.npcs().nameComponent(giver)),
                                Msg.c("t", d == null ? Component.empty() : Msg.mm(d.title())));
                    }
                    case "terminer", "finir" -> {
                        if (q.active(giver) == null) {
                            plugin.msg().send(sender, "<red>Aucune quête active pour <g>.", Msg.c("g", module.npcs().nameComponent(giver)));
                            return;
                        }
                        q.complete(giver, sender instanceof Player p ? p : null);
                        plugin.msg().send(sender, "<green>Quête terminée pour <g> (récompenses données).", Msg.c("g", module.npcs().nameComponent(giver)));
                    }
                    case "definir", "set" -> {
                        if (args.length < 3) {
                            plugin.msg().send(sender, "<red>Usage : /leqg quete <pnj> definir <id> <gray>(voir /leqg quete liste)");
                            return;
                        }
                        QuestDef d = q.config().get(args[2]);
                        if (d == null || !d.giver().equals(giver)) {
                            plugin.msg().send(sender, "<red>Quête inconnue pour ce Gardien : <white><id>", Msg.p("id", args[2]));
                            return;
                        }
                        if (q.invalidQuests().contains(d.id())) {
                            plugin.msg().send(sender, "<red>Cette quête est invalide (voir /leqg diag monde).");
                            return;
                        }
                        q.forceStart(giver, d);
                        plugin.msg().send(sender, "<green>Nouvelle quête pour <g> : <gold><t>", Msg.c("g", module.npcs().nameComponent(giver)), Msg.c("t", Msg.mm(d.title())));
                    }
                    default -> {
                        QuestState st = q.active(giver);
                        if (st == null) {
                            plugin.msg().send(sender, "<gray>Aucune quête active pour <g>.", Msg.c("g", module.npcs().nameComponent(giver)));
                            return;
                        }
                        plugin.msg().send(sender, "<gray>Quête <white><id></white> (début : <d>)", Msg.p("id", st.questId()),
                                Msg.p("d", new java.text.SimpleDateFormat("dd/MM HH:mm").format(new java.util.Date(st.startedAt()))));
                        for (Component c : q.describe(giver)) {
                            sender.sendMessage(c);
                        }
                        frozenNote(plugin, sender);
                    }
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                if (args.length <= 1) {
                    return LeqgCommand.filter(List.of("sila", "bram", "elya", "liste"), args);
                }
                if (args.length == 2) {
                    return args[0].equalsIgnoreCase("liste") ? LeqgCommand.filter(List.of("sila", "bram", "elya"), args)
                            : LeqgCommand.filter(List.of("info", "passer", "terminer", "definir"), args);
                }
                if (args.length == 3 && args[1].equalsIgnoreCase("definir")) {
                    String giver = NpcConfig.resolveId(args[0]);
                    List<String> ids = new ArrayList<>();
                    for (QuestDef d : module.quests().config().quests().values()) {
                        if (d.giver().equals(giver)) {
                            ids.add(d.id());
                        }
                    }
                    return LeqgCommand.filter(ids, args);
                }
                return List.of();
            }
        });

        admin.register(new Subcommand("coffre", "<ici|<x> <y> <z> [monde]|liste|pages [n]|page <n>>",
                "Coffres de Brume et Pages d'Aldric") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (refused(plugin, sender, "coffre", args)) {
                    return;
                }
                String a = args.length == 0 ? "liste" : args[0].toLowerCase(Locale.ROOT);
                switch (a) {
                    case "ici" -> {
                        if (!(sender instanceof Player p)) {
                            plugin.msg().send(sender, "<red>Depuis la console : /leqg coffre <x> <y> <z> [monde]");
                            return;
                        }
                        Block b = p.getLocation().getBlock();
                        if (!(b.getType().isAir() || b.isReplaceable())) {
                            b = b.getRelative(BlockFace.UP);
                        }
                        spawnAt(sender, b);
                    }
                    case "liste" -> module.chests().describe().forEach(s -> plugin.msg().raw(sender, " <gray>• <white><s>", Msg.p("s", s)));
                    case "pages" -> {
                        if (args.length >= 2) {
                            try {
                                module.chests().setPagesFound(Integer.parseInt(args[1]));
                            } catch (NumberFormatException e) {
                                plugin.msg().send(sender, "<red>Nombre invalide.");
                                return;
                            }
                        }
                        plugin.msg().send(sender, "<gray>Pages d'Aldric trouvées : <yellow><n></yellow>/<t>",
                                Msg.p("n", module.chests().pagesFound()), Msg.p("t", module.chests().pagesTotal()));
                    }
                    case "page" -> {
                        if (!(sender instanceof Player p) || args.length < 2) {
                            plugin.msg().send(sender, "<red>Usage (en jeu) : /leqg coffre page <n>");
                            return;
                        }
                        try {
                            int n = Integer.parseInt(args[1]);
                            if (n < 1 || n > module.chests().pagesTotal()) {
                                throw new NumberFormatException();
                            }
                            ItemStack page = module.chests().createPage(n);
                            Items.give(p, List.of(page));
                            plugin.msg().send(sender, "<green>Page <n> donnée.", Msg.p("n", n));
                        } catch (NumberFormatException e) {
                            plugin.msg().send(sender, "<red>Numéro de page invalide (1 à <t>).", Msg.p("t", module.chests().pagesTotal()));
                        }
                    }
                    default -> {
                        if (args.length < 3) {
                            plugin.msg().send(sender, "<red>Usage : /leqg coffre <ici|<x> <y> <z> [monde]|liste|pages [n]|page <n>>");
                            return;
                        }
                        try {
                            int x = Integer.parseInt(args[0]);
                            int y = Integer.parseInt(args[1]);
                            int z = Integer.parseInt(args[2]);
                            World w = args.length >= 4 ? Bukkit.getWorld(args[3]) : plugin.brume().overworld();
                            if (w == null) {
                                plugin.msg().send(sender, "<red>Monde inconnu.");
                                return;
                            }
                            spawnAt(sender, w.getBlockAt(x, y, z));
                        } catch (NumberFormatException e) {
                            plugin.msg().send(sender, "<red>Coordonnées invalides.");
                        }
                    }
                }
            }

            private void spawnAt(CommandSender sender, Block b) {
                if (module.spawnBrumeChest(b)) {
                    plugin.msg().send(sender, "<green>Coffre de Brume posé en <white><x> <y> <z></white> (butin du chapitre <c>).",
                            Msg.p("x", b.getX()), Msg.p("y", b.getY()), Msg.p("z", b.getZ()), Msg.p("c", plugin.state().getChapter()));
                } else {
                    plugin.msg().send(sender, "<red>Impossible de poser un coffre ici (un autre coffre est collé ?).");
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return args.length <= 1 ? LeqgCommand.filter(List.of("ici", "liste", "pages", "page"), args) : List.of();
            }
        });

        admin.register(new Subcommand("marchand", "<venir|partir|info>", "Orvin le marchand ambulant") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (refused(plugin, sender, "marchand", args)) {
                    return;
                }
                String a = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
                switch (a) {
                    case "venir", "arriver" -> {
                        if (module.merchant().isPresent()) {
                            plugin.msg().send(sender, "<yellow>Orvin est déjà au Sanctuaire.");
                        } else if (!plugin.sanctuary().isBuilt()) {
                            plugin.msg().send(sender, "<red>Le Sanctuaire n'est pas construit : Orvin ne sait pas où aller.");
                        } else if (module.merchant().arrive(true)) {
                            plugin.msg().send(sender, "<green>Orvin arrive au Sanctuaire.");
                        } else {
                            plugin.msg().send(sender, "<red>Orvin n'a rien à vendre à ce chapitre (voir marchand.yml).");
                        }
                    }
                    case "partir" -> {
                        if (!module.merchant().isPresent()) {
                            plugin.msg().send(sender, "<yellow>Orvin n'est pas là.");
                        } else {
                            module.merchant().depart(true);
                            plugin.msg().send(sender, "<green>Orvin est reparti.");
                        }
                    }
                    default -> module.merchant().describe().forEach(s -> plugin.msg().raw(sender, " <gray>• <white><s>", Msg.p("s", s)));
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return args.length <= 1 ? LeqgCommand.filter(List.of("venir", "partir", "info"), args) : List.of();
            }
        });

        admin.register(new Subcommand("evenement", "<nuit|stop|info>", "Nuit de Brume") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (refused(plugin, sender, "evenement", args)) {
                    return;
                }
                String a = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
                switch (a) {
                    case "nuit" -> {
                        if (plugin.state().isVictory()) {
                            plugin.msg().send(sender, "<yellow>La Brume est vaincue depuis la victoire : plus de Nuit de Brume.");
                            return;
                        }
                        if (module.night().isActive()) {
                            plugin.msg().send(sender, "<yellow>Une Nuit de Brume est déjà en cours.");
                            return;
                        }
                        World w = plugin.brume().overworld();
                        if (DayPhase.of(w.getTime()) != DayPhase.NIGHT) {
                            w.setTime(DayPhase.NIGHT_START + 10); // on passe à la nuit
                        }
                        module.night().start(true);
                        plugin.msg().send(sender, "<green>Nuit de Brume déclenchée (objectif : <n> créatures).", Msg.p("n", module.night().goal()));
                    }
                    case "stop", "fin" -> {
                        if (!module.night().isActive()) {
                            plugin.msg().send(sender, "<yellow>Aucune Nuit de Brume en cours.");
                            return;
                        }
                        module.night().end(true);
                        plugin.msg().send(sender, "<green>Nuit de Brume terminée (bilan fait).");
                    }
                    default -> module.night().describe().forEach(s -> plugin.msg().raw(sender, " <gray>• <white><s>", Msg.p("s", s)));
                }
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return args.length <= 1 ? LeqgCommand.filter(List.of("nuit", "stop", "info"), args) : List.of();
            }
        });
    }
}
