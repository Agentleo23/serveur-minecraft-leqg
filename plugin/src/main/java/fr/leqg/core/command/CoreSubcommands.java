package fr.leqg.core.command;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.PackInfo;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Sous-commandes /leqg du noyau : info, save, reload, bypass, cout, lueurs, reset. */
public final class CoreSubcommands {

    private CoreSubcommands() {
    }

    public static void registerAll(LeqgPlugin plugin, AdminCommand admin) {
        admin.register(new Subcommand("info", "", "État de la partie et des modules") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                var st = plugin.state();
                plugin.msg().send(sender, "<gold><bold>État de la partie</bold>");
                if (st.isLoadFailed()) {
                    // data.yml illisible : rien n'a été lu, les chiffres ci-dessous sont ceux d'une partie vide
                    plugin.msg().raw(sender, " <red>Mode sécurité : data.yml n'a pas été lu</red> <gray>(valeurs par défaut"
                            + " ci-dessous, détail dans <white>leqg diag partie</white>).");
                } else if (st.isResetPending()) {
                    // « leqg reset confirmer » : chapitre, Lueurs, chunks et victoire sont déjà ceux de la nouvelle partie
                    plugin.msg().raw(sender, RESET_INFO_NOTE);
                }
                plugin.msg().raw(sender, " <gray>Chapitre :</gray> <white><c></white> <dark_gray>|</dark_gray> "
                                + "<gray>Lueurs :</gray> <yellow><l></yellow> <dark_gray>(<t>)</dark_gray>",
                        Msg.p("c", st.getChapter()), Msg.p("l", st.getLueurs()), Msg.p("t", st.getLueursEarnedTotal()
                                + (st.getLueursEarnedTotal() >= 2 ? " gagnées" : " gagnée")));
                plugin.msg().raw(sender, " <gray>Brume :</gray> <white><b></white> <dark_gray>|</dark_gray> "
                                + "<gray>Chunks libérés :</gray> <white><n></white> <dark_gray>|</dark_gray> <gray>Victoire :</gray> <white><v></white>",
                        Msg.p("b", DiagSubcommands.brumeState(st.isLoadFailed(), plugin.brume().isEnabled(),
                                st.isResetPending(), true)),
                        Msg.p("n", plugin.brume().unlockedCount()), Msg.p("v", st.isVictory() ? "oui" : "non"));
                plugin.msg().raw(sender, " <gray>Sanctuaire :</gray> <white><s></white>",
                        Msg.p("s", st.isLoadFailed() ? DiagSubcommands.SANCTUARY_UNKNOWN // debout, mais data.yml non lu
                                : plugin.sanctuary().isStanding()
                                ? plugin.sanctuary().world().getName() + " " + plugin.sanctuary().centerX() + " "
                                + plugin.sanctuary().floorY() + " " + plugin.sanctuary().centerZ()
                                + (plugin.sanctuary().isBuilt() ? "" : " (reconstruit à sa place au redémarrage)")
                                : "non construit"));
                plugin.msg().raw(sender, " <gray>Coûts :</gray> <white>×<m></white> <dark_gray>(manuel ×<mm>, joueurs actifs : <a>)</dark_gray>",
                        Msg.p("m", String.format(Locale.ROOT, "%.2f", st.effectiveCostMultiplier())),
                        Msg.p("mm", String.format(Locale.ROOT, "%.2f", st.getManualCostMultiplier())),
                        Msg.p("a", st.activePlayerCount(plugin.getConfig().getInt("couts.fenetre-jours", 7))));
                StringBuilder mods = new StringBuilder();
                for (Map.Entry<String, Boolean> e : plugin.moduleStatus().entrySet()) {
                    mods.append(e.getValue() ? "<green>" : "<red>").append(e.getKey()).append(e.getValue() ? " ✔" : " ✘")
                            .append("</").append(e.getValue() ? "green" : "red").append("> ");
                }
                plugin.msg().raw(sender, " <gray>Modules :</gray> " + mods);
                plugin.msg().raw(sender, " <gray>Pack serveur :</gray> <white><p></white>", Msg.p("p", PackInfo.describe(plugin)));
            }
        });

        admin.register(new Subcommand("save", "", "Sauvegarde immédiate de la partie") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (plugin.state().isLoadFailed()) {
                    refuseInSafeMode(plugin, sender, false);
                    return;
                }
                plugin.state().save(false);
                plugin.msg().send(sender, "<green>Partie sauvegardée.");
            }
        });

        admin.register(new Subcommand("reload", "", "Recharge les fichiers de configuration") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                long autosaveBefore = plugin.autosaveSeconds();
                plugin.reloadAll();
                plugin.msg().send(sender, "<green>Configuration rechargée.");
                if (plugin.autosaveSeconds() != autosaveBefore) {
                    plugin.msg().raw(sender, "<gray>Sauvegarde automatique : désormais toutes les <white><s> s</white>.",
                            Msg.p("s", plugin.autosaveSeconds()));
                }
            }
        });

        admin.register(new Subcommand("bypass", "[joueur]",
                "Ignorer la Brume et la protection du Sanctuaire (toi, ou le joueur indiqué ; jusqu'à sa déconnexion)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                Player target;
                if (args.length >= 1) {
                    target = Bukkit.getPlayerExact(args[0]);
                    if (target == null) {
                        target = Bukkit.getPlayer(args[0]);
                    }
                    if (target == null) {
                        plugin.msg().send(sender, "<red>Joueur introuvable : <white><j></white> (il doit être connecté).",
                                Msg.p("j", args[0]));
                        return;
                    }
                } else if (sender instanceof Player p) {
                    target = p;
                } else {
                    plugin.msg().send(sender, "<gray>Depuis la console : <white>leqg bypass \\<joueur></white>"
                            + " (le joueur doit être connecté ; le bypass s'arrête à sa déconnexion).");
                    return;
                }
                boolean on = plugin.bypass().toggle(target.getUniqueId());
                if (target.equals(sender)) {
                    plugin.msg().send(target, on ? "<yellow>Bypass activé : la Brume ne t'arrête plus."
                            : "<green>Bypass désactivé : tu joues comme les autres.");
                    return;
                }
                plugin.msg().send(target, on ? "<yellow>Un admin t'a donné le bypass : la Brume ne t'arrête plus."
                        : "<green>Bypass retiré par un admin : tu joues comme les autres.");
                plugin.msg().send(sender, on ? "<yellow>Bypass activé pour <white><j></white> : la Brume ne l'arrête plus"
                                + " (jusqu'à sa déconnexion)."
                                : "<green>Bypass désactivé pour <white><j></white> : il joue comme les autres.",
                        Msg.p("j", target.getName()));
                plugin.getLogger().info("Bypass " + (on ? "activé" : "désactivé") + " pour " + target.getName()
                        + " par " + sender.getName() + ".");
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                if (args.length > 1) {
                    return List.of();
                }
                return LeqgCommand.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args);
            }
        });

        admin.register(new Subcommand("cout", "[multiplicateur]", "Voir / régler le multiplicateur des offrandes") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (args.length >= 1) {
                    if (refuseChange(plugin, sender)) {
                        return;
                    }
                    try {
                        double v = Double.parseDouble(args[0].replace(',', '.'));
                        plugin.state().setManualCostMultiplier(v);
                    } catch (NumberFormatException e) {
                        plugin.msg().send(sender, "<red>Nombre invalide : <white><v>", Msg.p("v", args[0]));
                        return;
                    }
                }
                plugin.msg().send(sender, costAnswer(plugin.state().isLoadFailed()),
                        Msg.p("m", String.format(Locale.ROOT, "%.2f", plugin.state().getManualCostMultiplier())),
                        Msg.p("e", String.format(Locale.ROOT, "%.2f", plugin.state().effectiveCostMultiplier())));
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return LeqgCommand.filter(List.of("0.5", "0.75", "1", "1.25", "1.5"), args);
            }
        });

        admin.register(new Subcommand("lueurs", "<donner|retirer|definir> <n>", "Gérer les Lueurs de l'équipe") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (args.length < 2) {
                    plugin.msg().send(sender, lueursAnswer(plugin.state().isLoadFailed(), plugin.state().isResetPending()),
                            Msg.p("n", plugin.state().getLueurs()));
                    return;
                }
                if (refuseChange(plugin, sender)) {
                    return;
                }
                int n;
                try {
                    n = Integer.parseInt(args[1]);
                } catch (NumberFormatException e) {
                    plugin.msg().send(sender, "<red>Nombre invalide.");
                    return;
                }
                switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "donner", "give", "add" -> plugin.state().addLueurs(n);
                    case "retirer", "take" -> plugin.state().addLueurs(-n);
                    case "definir", "set" -> plugin.state().setLueurs(n);
                    default -> {
                        plugin.msg().send(sender, "<red>Action inconnue (donner, retirer, definir).");
                        return;
                    }
                }
                plugin.msg().send(sender, "<green>Lueurs de l'équipe : <yellow><n>", Msg.p("n", plugin.state().getLueurs()));
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return args.length <= 1 ? LeqgCommand.filter(List.of("donner", "retirer", "definir"), args) : List.of();
            }
        });

        admin.register(new Subcommand("reset", "confirmer", "⚠ Remet la partie à zéro (pas le monde)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (plugin.state().isLoadFailed()) {
                    refuseInSafeMode(plugin, sender, true); // rien ne serait écrit : la partie abîmée reviendrait
                    return;
                }
                if (args.length == 0 || !args[0].equalsIgnoreCase("confirmer")) {
                    plugin.msg().send(sender, "<red>⚠ Ceci efface la progression (chapitre, Lueurs, chunks libérés, quêtes)."
                            + " Le monde n'est pas régénéré. Tape <white>/leqg reset confirmer</white> puis redémarre le serveur.");
                    return;
                }
                if (plugin.state().isResetPending()) {
                    plugin.msg().send(sender, "<yellow>La partie est déjà remise à zéro : <white>redémarre le serveur</white>.");
                    return;
                }
                plugin.state().resetAll();
                plugin.state().save(true);
                plugin.getLogger().warning("Partie remise à zéro par " + sender.getName() + " : redémarrer le serveur.");
                plugin.msg().broadcast("<gold>La partie vient d'être remise à zéro par l'admin.</gold> <gray>Le serveur va"
                        + " redémarrer : une toute nouvelle aventure commence bientôt !");
                plugin.msg().send(sender, "<yellow>Partie remise à zéro. <white>Redémarre le serveur maintenant</white> :"
                        + " le Sanctuaire sera reconstruit à sa place (Sceau refermé, Cœur neuf) et chaque module repartira de zéro."
                        + " En attendant, la Brume est suspendue, le Nether est scellé et la progression est figée."
                        + " <gray>(Pour un monde tout neuf, voir docs/ADMIN.md.)");
                plugin.msg().raw(sender, "<gray>Restent dans le monde : les constructions, les Coffres de Brume déjà posés,"
                        + " les portails du Nether déjà allumés, la bordure du Nether, les objets des joueurs (talkies,"
                        + " Pages d'Aldric, butin) et leur inventaire. Les mutes sont gardés. Voir docs/ADMIN.md.");
            }
        });
    }

    /**
     * {@code leqg lueurs} et {@code leqg cout} avec une valeur : entre « leqg reset confirmer » et le redémarrage,
     * {@link fr.leqg.core.GameState} ignorerait le changement (partie figée), et en mode sécurité rien n'est
     * sauvegardé : il serait perdu sans le dire. On refuse en l'expliquant (sans valeur, la commande affiche toujours).
     *
     * @return true si la commande a été refusée
     */
    private static boolean refuseChange(LeqgPlugin plugin, CommandSender sender) {
        String refusal = changeRefusal(plugin.state().isLoadFailed(), plugin.state().isResetPending());
        if (refusal == null) {
            return false;
        }
        plugin.msg().send(sender, refusal);
        return true;
    }

    /** Réponse d'un changement refusé (null = accepté) : mode sécurité, ou remise à zéro en attente du redémarrage. */
    static String changeRefusal(boolean safeMode, boolean resetPending) {
        if (safeMode) {
            return SAFE_MODE_NO_CHANGE;
        }
        return resetPending ? Msg.RESET_REFUSED : null;
    }

    /**
     * Ligne de {@code leqg info} entre « leqg reset confirmer » et le redémarrage (comme celle du mode sécurité) : les
     * valeurs affichées sont déjà celles de la nouvelle partie, encore à zéro, alors que l'ancien monde est toujours là.
     */
    static final String RESET_INFO_NOTE = " <yellow>Partie remise à zéro :</yellow> <gray>chapitre, Lueurs, chunks"
            + " libérés et victoire ci-dessous sont déjà ceux de la nouvelle partie, qui commence au redémarrage du serveur.";

    /**
     * Précision d'une valeur affichée en mode sécurité ({@code leqg lueurs}, {@code leqg cout}) : ce n'est pas celle de
     * la partie, qui n'a pas été lue (comme la ligne « Mode sécurité » de {@code leqg info}).
     */
    static String safeModeDefault(boolean several) {
        return "<red>(mode sécurité : " + (several ? "valeurs" : "valeur") + " par défaut, data.yml n'a pas été lu — voir"
                + " <white>leqg diag partie</white>)</red>";
    }

    /**
     * {@code leqg lueurs} sans valeur ({@code <n>} = les Lueurs) : en mode sécurité, une valeur par défaut ; pendant une
     * remise à zéro en attente, celle de la nouvelle partie. L'un et l'autre sont dits, pour qu'on ne croie pas les
     * Lueurs de la partie perdues.
     */
    static String lueursAnswer(boolean safeMode, boolean resetPending) {
        String note = safeMode ? " " + safeModeDefault(false)
                : resetPending ? " <yellow>(partie remise à zéro : valeur de la nouvelle partie, qui commence au"
                + " redémarrage du serveur)</yellow>" : "";
        return "<gray>Lueurs : <yellow><n></yellow>" + note + "<gray>. Usage : <white>/leqg lueurs"
                + " \\<donner|retirer|definir> \\<nombre>";
    }

    /**
     * Affichage de {@code leqg cout} ({@code <m>} manuel, {@code <e>} effectif). En mode sécurité, le multiplicateur
     * réglé en jeu et les joueurs actifs (dans data.yml) n'ont pas été lus : on le dit. (Une remise à zéro, elle, les
     * garde tels quels pour la nouvelle partie : rien à préciser.)
     */
    static String costAnswer(boolean safeMode) {
        return "<gray>Multiplicateur manuel : <white>×<m></white> — effectif : <yellow>×<e></yellow> "
                + (safeMode ? safeModeDefault(true) : "<dark_gray>(s'applique aux prochaines offrandes)");
    }

    /** Mode sécurité : data.yml n'a pas été lu et rien n'est sauvegardé, un changement serait perdu au redémarrage. */
    static final String SAFE_MODE_NO_CHANGE = "<red>Mode sécurité : rien n'a été changé.</red> <gray>data.yml n'a pas"
            + " été lu et rien n'est sauvegardé : répare-le puis redémarre le serveur (voir <white>leqg diag partie</white>).";

    private static void refuseInSafeMode(LeqgPlugin plugin, CommandSender sender, boolean reset) {
        List<String> lines = safeModeRefusal(reset);
        plugin.msg().send(sender, lines.getFirst());
        for (String line : lines.subList(1, lines.size())) {
            plugin.msg().raw(sender, line);
        }
    }

    /**
     * Réponse de {@code save} et {@code reset} en mode sécurité (data.yml et sa copie de secours illisibles) :
     * {@link fr.leqg.core.GameState#save} n'écrit alors rien, pour ne pas écraser ce qui peut encore être réparé.
     */
    static List<String> safeModeRefusal(boolean reset) {
        return List.of(
                (reset ? "<red>Mode sécurité : remise à zéro impossible.</red>" : "<red>Mode sécurité : partie non sauvegardée.</red>")
                        + " <gray>data.yml est illisible et aucune copie de secours n'est utilisable : LEQG n'écrit rien,"
                        + " pour ne pas écraser ce qui peut encore être réparé.",
                // (jamais de « § » dans un texte : MiniMessage le refuse et la console le prend pour une couleur)
                // sans data.yml, l'emplacement du Sanctuaire est perdu : la nouvelle partie en bâtit un autre
                "<gray>Pour réparer : <white>docs/ADMIN.md</white>, partie 6, puis redémarre. Pour repartir de zéro :"
                        + " arrête le serveur, renomme <white>data.yml</white> et <white>data.yml.bak</white>, puis redémarre"
                        + " (nouvelle partie, avec un nouveau Sanctuaire).");
    }
}
