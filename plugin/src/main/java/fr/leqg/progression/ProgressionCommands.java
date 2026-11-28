package fr.leqg.progression;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.GameState;
import fr.leqg.core.Msg;
import fr.leqg.core.Sanctuary;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** Commandes joueurs (/hud, /journal, /classement, /coeur) et sous-commandes admin du module. */
final class ProgressionCommands {

    private ProgressionCommands() {
    }

    static void register(LeqgPlugin plugin, ProgressionModule module) {
        plugin.registerCommand("hud", "Masquer / afficher la barre et le tableau de LEQG", List.of(), new HudCommand(plugin, module));
        plugin.registerCommand("journal", "Relire l'histoire de Valbrume", List.of(), new LeqgCommand() {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (sender instanceof Player p) {
                    module.openJournal(p);
                } else {
                    plugin.msg().send(sender, "<red>Commande réservée aux joueurs.");
                }
            }
        });
        plugin.registerCommand("classement", "Classement des contributions au Cœur", List.of("top"), new LeqgCommand() {
            @Override
            public void execute(CommandSender sender, String[] args) {
                module.sendLeaderboard(sender);
            }
        });
        plugin.registerCommand("coeur", "Voir l'offrande en cours du Cœur", List.of("offrande"), new LeqgCommand() {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (sender instanceof Player p) {
                    module.openCoeurMenu(p);
                } else {
                    sendOfferingInfo(plugin, module, sender);
                }
            }
        });

        var admin = plugin.adminCommand();
        admin.register(new ChapterSub(plugin, module));
        admin.register(new RequestSub(plugin, module));
        admin.register(new SanctuarySub(plugin, module));
        admin.register(new Subcommand("victoire", "[annuler]", "Simuler la victoire (Dragon vaincu) ou l'annuler") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (plugin.state().isResetPending()) {
                    plugin.msg().send(sender, ProgressionModule.RESET_REFUSED);
                    return;
                }
                if (args.length >= 1 && args[0].equalsIgnoreCase("annuler")) {
                    plugin.msg().send(sender, module.cancelVictory()
                            ? "<yellow>Victoire annulée : la Brume revient. <gray>(Les effets déjà appliqués par les autres modules ne sont pas défaits.)"
                            : "<gray>Il n'y a pas de victoire à annuler.");
                    return;
                }
                if (!module.triggerVictory(true)) {
                    plugin.msg().send(sender, "<gray>La victoire a déjà eu lieu. <dark_gray>(/leqg victoire annuler pour revenir en arrière)");
                    return;
                }
                List<String> heroes = plugin.state().getHeroes();
                plugin.msg().send(sender, heroes.isEmpty()
                                ? "<green>Victoire déclenchée : la Brume se dissipe.</green> <gray>Aucun nom gravé au Hall des"
                                + " héros : personne n'a fait d'offrande et personne n'est connecté."
                                : "<green>Victoire déclenchée : la Brume se dissipe.</green> <gray><g> au Hall des héros :"
                                + " <white><names>",
                        Msg.p("g", heroes.size() >= 2 ? "Gravés" : "Gravé"), Msg.p("names", String.join(", ", heroes)));
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return LeqgCommand.filter(List.of("annuler"), args);
            }
        });
    }

    /** Détail de l'offrande (console, RCON, /leqg requete info). */
    static void sendOfferingInfo(LeqgPlugin plugin, ProgressionModule module, CommandSender to) {
        GameState st = plugin.state();
        int chapter = st.getChapter();
        ChaptersConfig.ChapterDef ch = module.config().chapter(chapter);
        Offering off = module.current();
        plugin.msg().send(to, "<light_purple><bold>Le Cœur</bold></light_purple> <gray>— Chapitre <white><r> · <n></white> — <s>",
                Msg.p("r", ProgressionModule.roman(chapter)), Msg.p("n", ch.name()), Msg.p("s", module.stepLabel()));
        if (st.isResetPending()) {
            // l'offrande en mémoire est celle de l'ancienne partie : on ne la détaille plus
            plugin.msg().raw(to, ProgressionModule.RESET_OFFERING_INFO);
            return;
        }
        if (st.isVictory()) {
            plugin.msg().raw(to, " <gold>Valbrume est libérée : plus d'offrande.");
            return;
        }
        if (off == null) {
            plugin.msg().raw(to, " <gray>Aucune offrande en cours.");
            return;
        }
        for (Offering.Line l : off.lines()) {
            plugin.msg().raw(to, " <dark_gray>•</dark_gray> <item> <white><d></white><gray>/</gray><white><q></white> <dark_gray>[<spec>]</dark_gray>"
                            + (l.complete() ? " <green>✔" : ""),
                    Msg.c("item", l.item().displayName()), Msg.p("d", l.deposited()), Msg.p("q", l.required()),
                    Msg.p("spec", l.spec()));
        }
        int lueurs = off.isRite() && ch.rite() != null ? ch.rite().lueurs() : ch.lueursPerOffering();
        // « relances faites : 0 (2 restantes) » ; le Rite ne se relance pas (seul l'admin peut en tirer un neuf)
        plugin.msg().raw(to, " <gray>Progression : <white><p> %</white> · récompense : <yellow><l> <lw></yellow><rr>"
                        + " · offrandes remplies ce chapitre : <white><c></white><gray><quota>",
                Msg.p("p", TextUtil.percent(off.progress())), Msg.p("l", lueurs),
                Msg.p("lw", TextUtil.plural(lueurs, "Lueur", "Lueurs")),
                Msg.p("rr", off.isRite() ? "" : " · " + TextUtil.rerolls(off.rerolls(), module.config().settings().rerollsPerOffering())),
                Msg.p("c", module.offeringsCompletedInChapter()), Msg.p("quota", ch.quota() > 0 ? "/" + ch.quota() : " (bonus)"));
    }

    // ════════════════════════════════════════════════════════════

    private static final class HudCommand extends LeqgCommand {
        private final LeqgPlugin plugin;
        private final ProgressionModule module;

        HudCommand(LeqgPlugin plugin, ProgressionModule module) {
            this.plugin = plugin;
            this.module = module;
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            if (!(sender instanceof Player p)) {
                plugin.msg().send(sender, "<red>Commande réservée aux joueurs.");
                return;
            }
            Hud hud = module.hud();
            var id = p.getUniqueId();
            String what = args.length == 0 ? "tout" : args[0].toLowerCase(Locale.ROOT);
            switch (what) {
                case "barre" -> toggle(hud.hiddenBar(), id);
                case "tableau" -> toggle(hud.hiddenBoard(), id);
                case "on", "afficher" -> {
                    hud.hiddenBar().remove(id);
                    hud.hiddenBoard().remove(id);
                }
                case "off", "masquer" -> {
                    hud.hiddenBar().add(id);
                    hud.hiddenBoard().add(id);
                }
                default -> {
                    boolean anyShown = !hud.hiddenBar().contains(id) || !hud.hiddenBoard().contains(id);
                    if (anyShown) {
                        hud.hiddenBar().add(id);
                        hud.hiddenBoard().add(id);
                    } else {
                        hud.hiddenBar().remove(id);
                        hud.hiddenBoard().remove(id);
                    }
                }
            }
            hud.attach(p);
            plugin.state().markDirty();
            module.refreshHud();
            plugin.msg().send(p, "<gray>Barre du chapitre : <b></gray> <dark_gray>·</dark_gray> <gray>Tableau latéral : <t></gray> "
                            + "<dark_gray>(/hud barre · /hud tableau · /hud)",
                    Msg.c("b", state(!hud.hiddenBar().contains(id), "e")), Msg.c("t", state(!hud.hiddenBoard().contains(id), "")));
        }

        private static void toggle(java.util.Set<java.util.UUID> set, java.util.UUID id) {
            if (!set.remove(id)) {
                set.add(id);
            }
        }

        /** « affichée » / « masqué »… accordé avec le nom ({@code e} = féminin). */
        private static net.kyori.adventure.text.Component state(boolean shown, String e) {
            return Msg.mm(shown ? "<green>affiché" + e + "</green>" : "<red>masqué" + e + "</red>");
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            return filter(List.of("barre", "tableau", "on", "off"), args);
        }
    }

    // ════════════════════════════════════════════════════════════

    private static final class ChapterSub extends Subcommand {
        private final LeqgPlugin plugin;
        private final ProgressionModule module;

        ChapterSub(LeqgPlugin plugin, ProgressionModule module) {
            super("chapitre", "[<1-5>|suivant] [silencieux]", "Voir / changer le chapitre (avec mise en scène, sauf « silencieux »)");
            this.plugin = plugin;
            this.module = module;
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            int cur = plugin.state().getChapter();
            if (args.length == 0) {
                plugin.msg().send(sender, "<gray>Chapitre actuel : <white><r> — <n></white> <dark_gray>(<s>)</dark_gray>. "
                                + "Usage : <white>/leqg chapitre <1-5>|suivant [silencieux]",
                        Msg.p("r", ProgressionModule.roman(cur)), Msg.p("n", module.chapterName(cur)), Msg.p("s", module.stepLabel()));
                return;
            }
            int target;
            if (args[0].equalsIgnoreCase("suivant")) {
                target = cur + 1;
            } else {
                try {
                    target = Integer.parseInt(args[0]);
                } catch (NumberFormatException e) {
                    plugin.msg().send(sender, "<red>Chapitre invalide : <white><a>", Msg.p("a", args[0]));
                    return;
                }
            }
            if (target < GameState.MIN_CHAPTER || target > GameState.MAX_CHAPTER) {
                plugin.msg().send(sender, "<red>Le chapitre doit être entre 1 et 5.");
                return;
            }
            if (plugin.state().isResetPending()) {
                plugin.msg().send(sender, ProgressionModule.RESET_REFUSED);
                return;
            }
            boolean silent = args.length >= 2 && args[1].toLowerCase(Locale.ROOT).startsWith("silen");
            if (!module.setChapter(target, silent)) {
                plugin.msg().send(sender, "<gray>C'est déjà le chapitre <white><n></white>.", Msg.p("n", target));
                return;
            }
            plugin.msg().send(sender, "<green>Chapitre <white><r> — <n></white> commencé<s>.",
                    Msg.p("r", ProgressionModule.roman(target)), Msg.p("n", module.chapterName(target)),
                    Msg.p("s", silent ? " (sans mise en scène)" : ""));
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            if (args.length <= 1) {
                return LeqgCommand.filter(List.of("1", "2", "3", "4", "5", "suivant"), args);
            }
            return args.length == 2 ? LeqgCommand.filter(List.of("silencieux"), args) : List.of();
        }
    }

    // ════════════════════════════════════════════════════════════

    private static final class RequestSub extends Subcommand {
        private final LeqgPlugin plugin;
        private final ProgressionModule module;

        RequestSub(LeqgPlugin plugin, ProgressionModule module) {
            super("requete", "<info|skip [sans-lueurs]|reroll|rite>", "Offrande du Cœur : détail, passer, relancer, aller au rite");
            this.plugin = plugin;
            this.module = module;
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            String a = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
            if (plugin.state().isResetPending() && !a.equals("info")) {
                plugin.msg().send(sender, ProgressionModule.RESET_REFUSED);
                return;
            }
            switch (a) {
                case "info" -> sendOfferingInfo(plugin, module, sender);
                case "skip", "passer" -> {
                    if (plugin.state().isVictory()) {
                        plugin.msg().send(sender, "<gray>Valbrume est libérée : plus d'offrande à passer.");
                        return;
                    }
                    boolean grant = !(args.length >= 2 && args[1].toLowerCase(Locale.ROOT).startsWith("sans"));
                    Offering off = module.current();
                    if (off != null) {
                        off.fillAll();
                    }
                    module.completeCurrent(sender instanceof Player p ? p : null, grant);
                    module.refreshMenus();
                    plugin.msg().send(sender, grant ? "<green>Offrande validée (avec ses Lueurs)." : "<green>Offrande passée sans récompense.");
                }
                case "reroll", "relancer" -> {
                    module.reroll(null, true);
                    plugin.msg().send(sender, "<green>Nouvelle offrande tirée.");
                    sendOfferingInfo(plugin, module, sender);
                }
                case "rite" -> {
                    if (module.jumpToRite()) {
                        plugin.msg().send(sender, "<green>Le rite du chapitre commence.");
                    } else {
                        plugin.msg().send(sender, "<gray>Ce chapitre n'a pas de rite.");
                    }
                }
                default -> plugin.msg().send(sender, "<red>Usage : <white>/leqg requete <info|skip [sans-lueurs]|reroll|rite>");
            }
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            if (args.length <= 1) {
                return LeqgCommand.filter(List.of("info", "skip", "reroll", "rite"), args);
            }
            return args.length == 2 && args[0].equalsIgnoreCase("skip") ? LeqgCommand.filter(List.of("sans-lueurs"), args) : List.of();
        }
    }

    // ════════════════════════════════════════════════════════════

    private static final class SanctuarySub extends Subcommand {
        private final LeqgPlugin plugin;
        private final ProgressionModule module;

        SanctuarySub(LeqgPlugin plugin, ProgressionModule module) {
            super("sanctuaire", "<info|tp [joueur]|rebuild|ici|sceau <ouvrir|fermer>|affichages|diagnostic>",
                    "Le Sanctuaire : infos, téléportation, reconstruction, déplacement, Sceau");
            this.plugin = plugin;
            this.module = module;
        }

        @Override
        public void execute(CommandSender sender, String[] args) {
            Sanctuary s = plugin.sanctuary();
            String a = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
            if (plugin.state().isResetPending()) {
                plugin.msg().send(sender, ProgressionModule.RESET_REFUSED
                        + " <gray>Au redémarrage, le Sanctuaire sera reconstruit à sa place, Sceau fermé.");
                return;
            }
            if (!s.isBuilt() && !a.equals("ici")) {
                plugin.msg().send(sender, "<red>Le Sanctuaire n'est pas construit. <gray>(/leqg sanctuaire ici pour le bâtir là où tu es)");
                return;
            }
            switch (a) {
                case "info" -> {
                    Location sp = s.spawn();
                    plugin.msg().send(sender, "<light_purple><bold>Sanctuaire</bold></light_purple> <gray>monde <white><w></white>, centre "
                                    + "<white><x> <y> <z></white> (chunk <white><cx>, <cz></white>), spawn <white><sx> <sy> <sz></white>",
                            Msg.p("w", s.world().getName()), Msg.p("x", s.centerX()), Msg.p("y", s.floorY()), Msg.p("z", s.centerZ()),
                            Msg.p("cx", s.centerChunkX()), Msg.p("cz", s.centerChunkZ()),
                            Msg.p("sx", sp.getBlockX()), Msg.p("sy", sp.getBlockY()), Msg.p("sz", sp.getBlockZ()));
                    plugin.msg().raw(sender, " <gray>Biome : <white><b></white> · Sceau : <white><seal></white> · Cœur : <white><c></white>",
                            Msg.p("b", s.world().getComputedBiome(s.centerX(), s.floorY(), s.centerZ()).key().value()),
                            Msg.p("seal", module.isSealOpen()
                                    ? "ouvert (" + module.builder().eyeCount(s.world(), s.centerX(), s.floorY(), s.centerZ()) + "/12 yeux)"
                                    : "fermé"),
                            Msg.p("c", s.coeurBlock().getType().name().toLowerCase(Locale.ROOT)));
                }
                case "tp" -> {
                    Player target;
                    if (args.length >= 2) {
                        target = Bukkit.getPlayerExact(args[1]);
                        if (target == null) {
                            plugin.msg().send(sender, "<red>Joueur introuvable : <white><j></white> <gray>(il doit être connecté).",
                                    Msg.p("j", args[1]));
                            return;
                        }
                    } else if (sender instanceof Player p) {
                        target = p;
                    } else {
                        plugin.msg().send(sender, "<gray>Depuis la console : <white>leqg sanctuaire tp \\<joueur>");
                        return;
                    }
                    if (target.isInsideVehicle()) {
                        target.leaveVehicle();
                    }
                    target.teleport(s.spawn());
                    plugin.msg().send(target, "<gray>Bienvenue au Sanctuaire.");
                    if (target != sender) {
                        plugin.msg().send(sender, "<green><j> est de retour au Sanctuaire.", Msg.p("j", target.getName()));
                        plugin.getLogger().info("Retour au Sanctuaire de " + target.getName() + ", à la demande de "
                                + sender.getName() + ".");
                    }
                }
                case "rebuild", "reconstruire" -> {
                    String summary = module.rebuildSanctuary();
                    plugin.msg().send(sender, "<green>Sanctuaire reconstruit sur place. <dark_gray>(<s>)", Msg.p("s", summary));
                }
                case "ici" -> {
                    if (!(sender instanceof Player p)) {
                        plugin.msg().send(sender, "<red>Commande réservée aux joueurs (le Sanctuaire est bâti sous tes pieds).");
                        return;
                    }
                    if (!p.getWorld().equals(plugin.brume().overworld())) {
                        plugin.msg().send(p, "<red>Le Sanctuaire doit être dans le monde principal.");
                        return;
                    }
                    if (args.length < 2 || !args[1].equalsIgnoreCase("confirmer")) {
                        plugin.msg().send(p, "<yellow>⚠ Ceci bâtit un nouveau Sanctuaire sous tes pieds (terrain remodelé autour) et y déplace le spawn."
                                + " L'ancien reste en place, à démolir à la main. Tape <white>/leqg sanctuaire ici confirmer</white>.");
                        return;
                    }
                    String summary = module.moveSanctuary(p.getLocation());
                    p.teleport(plugin.sanctuary().spawn());
                    plugin.msg().send(p, "<green>Nouveau Sanctuaire bâti ici, spawn déplacé. <dark_gray>(<s>)", Msg.p("s", summary));
                }
                case "sceau" -> {
                    String what = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
                    if (what.equals("ouvrir")) {
                        module.ensureSealOpen();
                        plugin.msg().send(sender, "<green>Sceau ouvert : 12 cadres de portail de l'End en place.");
                    } else if (what.equals("fermer")) {
                        module.closeSeal();
                        plugin.msg().send(sender, "<green>Sceau refermé (dalles décoratives).");
                    } else {
                        plugin.msg().send(sender, "<red>Usage : <white>/leqg sanctuaire sceau <ouvrir|fermer>");
                    }
                }
                case "affichages" -> {
                    module.displays().removeAll();
                    module.refreshHud();
                    plugin.msg().send(sender, "<green>Affichages du Cœur et du Hall recréés.");
                }
                case "diagnostic" -> {
                    for (String line : module.builder().diagnose(s.world(), s.centerX(), s.floorY(), s.centerZ())) {
                        sender.sendMessage(net.kyori.adventure.text.Component.text(line));
                    }
                }
                default -> plugin.msg().send(sender, "<red>Usage : <white>/leqg sanctuaire " + usage());
            }
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            if (args.length <= 1) {
                return LeqgCommand.filter(List.of("info", "tp", "rebuild", "ici", "sceau", "affichages", "diagnostic"), args);
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("sceau")) {
                return LeqgCommand.filter(List.of("ouvrir", "fermer"), args);
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("ici")) {
                return LeqgCommand.filter(List.of("confirmer"), args);
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("tp")) {
                return LeqgCommand.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args);
            }
            return List.of();
        }
    }
}
