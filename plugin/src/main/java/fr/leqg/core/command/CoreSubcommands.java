package fr.leqg.core.command;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.PackInfo;
import fr.leqg.core.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Map;

/** Sous-commandes /leqg du noyau : info, save, reload (diag et debug : {@link DiagSubcommands}). */
public final class CoreSubcommands {

    /** Nom de l'édition, affiché par {@code leqg info} et {@code leqg diag}. */
    public static final String EDITION = "LEQG — Survie";

    private CoreSubcommands() {
    }

    public static void registerAll(LeqgPlugin plugin, AdminCommand admin) {
        admin.register(new Subcommand("info", "", "État du serveur et des modules") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                var st = plugin.state();
                plugin.msg().send(sender, "<gold><bold>État du serveur</bold>");
                if (st.isLoadFailed()) {
                    // data.yml illisible : rien n'a été lu, les chiffres ci-dessous sont ceux d'un serveur vide
                    plugin.msg().raw(sender, SAFE_MODE_INFO_NOTE);
                }
                plugin.msg().raw(sender, " <gray>Édition :</gray> <white><e></white> <dark_gray>(plugin <v>)</dark_gray>",
                        Msg.p("e", EDITION), Msg.p("v", plugin.getPluginMeta().getVersion()));
                if (plugin.isModuleActive("survie")) {
                    for (net.kyori.adventure.text.Component line : plugin.survie().infoLines()) {
                        Msg.deliver(sender, line);
                    }
                }
                plugin.msg().raw(sender, " <gray>Joueurs :</gray> <white><o></white> <dark_gray>|</dark_gray> <white><k></white>"
                                + " <dark_gray>|</dark_gray> <white><m></white>",
                        Msg.p("o", onlineText(Bukkit.getOnlinePlayers().size(), Bukkit.getMaxPlayers())),
                        Msg.p("k", TextUtil.count(st.knownPlayerCount(), "déjà venu", "déjà venus")),
                        Msg.p("m", TextUtil.count(plugin.mutes().all().size(), "muet", "muets")));
                StringBuilder mods = new StringBuilder();
                for (Map.Entry<String, Boolean> e : plugin.moduleStatus().entrySet()) {
                    mods.append(e.getValue() ? "<green>" : "<red>").append(e.getKey()).append(e.getValue() ? " ✔" : " ✘")
                            .append("</").append(e.getValue() ? "green" : "red").append("> ");
                }
                plugin.msg().raw(sender, " <gray>Modules :</gray> " + mods);
                plugin.msg().raw(sender, " <gray>Pack serveur :</gray> <white><p></white>", Msg.p("p", PackInfo.describe(plugin)));
                if (plugin.countdown() != null && plugin.countdown().isActive()) {
                    plugin.msg().raw(sender, " <gold>Compte à rebours :</gold> <white><etat></white> <dark_gray>(leqg redemarrer)",
                            Msg.p("etat", plugin.countdown().describe()));
                }
                if (plugin.moderation() != null && plugin.moderation().maintenance().active()) {
                    plugin.msg().raw(sender, " <gold>⚒ Maintenance :</gold> <white><etat></white> <dark_gray>(maintenance off pour"
                            + " rouvrir)", Msg.p("etat", plugin.moderation().maintenance().descriptionCourte()));
                }
            }
        });

        admin.register(new Subcommand("save", "", "Sauvegarde immédiate de l'état du serveur (data.yml)") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                if (plugin.state().isLoadFailed()) {
                    List<String> lines = safeModeRefusal();
                    plugin.msg().send(sender, lines.getFirst());
                    for (String line : lines.subList(1, lines.size())) {
                        plugin.msg().raw(sender, line);
                    }
                    return;
                }
                plugin.state().save(false);
                plugin.msg().send(sender, "<green>État du serveur sauvegardé.</green> <gray>(Le monde, lui, est sauvegardé"
                        + " par Minecraft : <white>save-all</white>.)");
            }
        });

        admin.register(new Subcommand("reload", "", "Recharge les fichiers de configuration") {
            @Override
            public void execute(CommandSender sender, String[] args) {
                long autosaveBefore = plugin.autosaveSeconds();
                plugin.reloadAll();
                fr.leqg.core.ConfigFiles cf = plugin.configFiles();
                List<String> problemes = cf == null ? List.of() : reloadProblemLines(cf.statuses());
                if (problemes.isEmpty()) {
                    plugin.msg().send(sender, "<green>Configuration rechargée.");
                } else {
                    plugin.msg().send(sender, "<gold>Configuration rechargée, mais <n> :</gold>", Msg.p("n",
                            TextUtil.plural(problemes.size(), "un fichier a un problème", problemes.size()
                                    + " fichiers ont un problème")));
                    for (String line : problemes) {
                        plugin.msg().raw(sender, line);
                    }
                    plugin.msg().raw(sender, "<gray>Détail : <white>/leqg diag config</white>.</gray>");
                }
                if (plugin.autosaveSeconds() != autosaveBefore) {
                    plugin.msg().raw(sender, "<gray>Sauvegarde automatique : désormais toutes les <white><s> s</white>.",
                            Msg.p("s", plugin.autosaveSeconds()));
                }
            }
        });
    }

    /**
     * Les fichiers de réglages en erreur après un {@code /leqg reload} (une ligne par fichier, vide si tout va bien),
     * pour que l'admin le voie tout de suite et pas seulement dans la console (logique pure, testée).
     */
    static List<String> reloadProblemLines(List<fr.leqg.core.ConfigFiles.Status> statuses) {
        List<String> out = new java.util.ArrayList<>();
        for (fr.leqg.core.ConfigFiles.Status st : statuses) {
            String f = "<white>" + Msg.mini().escapeTags(st.file()) + "</white>";
            String d = Msg.mini().escapeTags(st.detail());
            switch (st.kind()) {
                case SYNTAX_ERROR -> out.add(" <red>⚠ " + f + " : erreur de syntaxe YAML (" + d + ") : fichier ignoré,"
                        + " valeurs par défaut utilisées. Corrige-le puis refais <white>/leqg reload</white>.</red>");
                case READ_ERROR -> out.add(" <red>⚠ " + f + " illisible (" + d + ") : valeurs par défaut utilisées.</red>");
                case NOT_UTF8 -> out.add(" <yellow>⚠ " + f + " n'est pas en UTF-8 (lu en Windows-1252) : ré-enregistre-le en"
                        + " UTF-8.</yellow>");
                default -> {
                }
            }
        }
        return out;
    }

    /** « 2 en ligne / 20 », « 0 en ligne / 20 » (logique pure, testée). */
    static String onlineText(int online, int max) {
        return online + " en ligne / " + max;
    }

    /**
     * Ligne de {@code leqg info} en mode sécurité : data.yml n'a pas été lu, les nombres affichés sont ceux d'un
     * serveur vide (joueurs déjà venus, muets) et les modules sont arrêtés.
     */
    static final String SAFE_MODE_INFO_NOTE = " <red>Mode sécurité : data.yml n'a pas été lu</red> <gray>(valeurs par défaut"
            + " ci-dessous, modules arrêtés, détail dans <white>leqg diag partie</white>).";

    /**
     * Réponse de {@code save} en mode sécurité (data.yml et sa copie de secours illisibles) :
     * {@link fr.leqg.core.GameState#save} n'écrit alors rien, pour ne pas écraser ce qui peut encore être réparé.
     */
    static List<String> safeModeRefusal() {
        return List.of(
                "<red>Mode sécurité : rien n'a été sauvegardé.</red> <gray>data.yml est illisible et aucune copie de secours"
                        + " n'est utilisable : LEQG n'écrit rien, pour ne pas écraser ce qui peut encore être réparé.",
                // (jamais de « § » dans un texte : MiniMessage le refuse et la console le prend pour une couleur)
                "<gray>Pour réparer : <white>docs/ADMIN.md</white> (partie « Sauvegardes »), puis redémarre. Pour repartir"
                        + " de zéro : arrête le serveur, renomme <white>data.yml</white> et <white>data.yml.bak</white>, puis"
                        + " redémarre (les mutes et les réglages des joueurs sont alors perdus ; le monde n'est pas touché).");
    }
}
