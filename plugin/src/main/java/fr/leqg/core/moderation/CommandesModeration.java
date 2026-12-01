package fr.leqg.core.moderation;

import com.destroystokyo.paper.profile.PlayerProfile;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.MuteService;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import io.papermc.paper.ban.BanListType;
import org.bukkit.BanEntry;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Les commandes de la modération : /maintenance, /kick, /ban, /unban (/pardon), /warn, /sanctions, /warns. /kick, /ban
 * et /pardon remplacent ceux de Minecraft (en jeu comme dans la console) ; ceux de Minecraft restent sous
 * /minecraft:kick, /minecraft:ban…, et leurs écrans sont eux aussi traduits ({@link Moderation#onKick}).
 */
final class CommandesModeration {

    private CommandesModeration() {
    }

    static void enregistrer(LeqgPlugin plugin, Moderation m) {
        plugin.registerCommand("maintenance", "Mode maintenance : seuls les admins entrent", List.of(),
                new MaintenanceCommande(plugin, m));
        plugin.registerCommand("kick", "Expulser un joueur (écran aux couleurs du QG)", List.of("expulser"),
                new Kick(plugin, m));
        plugin.registerCommand("ban", "Bannir un joueur, pour un temps ou définitivement", List.of("bannir"),
                new Ban(plugin, m));
        plugin.registerCommand("unban", "Lever le ban d'un joueur", List.of("pardon", "deban", "debannir"),
                new Unban(plugin, m));
        plugin.registerCommand("warn", "Avertir un joueur", List.of("avertir"), new Warn(plugin, m));
        plugin.registerCommand("sanctions", "Historique des sanctions d'un joueur", List.of("historique"),
                new Sanctions(plugin, m));
        plugin.registerCommand("warns", "Avertissements d'un joueur (et les retirer)", List.of("avertissements"),
                new Warns(plugin, m));
    }

    /** La raison : les arguments à partir de {@code from}, nettoyée ({@link Moderation#nettoyer}). */
    static String raison(String[] args, int from) {
        if (from >= args.length) {
            return "";
        }
        return Moderation.nettoyer(String.join(" ", Arrays.copyOfRange(args, from, args.length)));
    }

    /**
     * Une durée au début de {@code args[from…]} : « 30m », « 1h30 », mais aussi en deux mots, « 3 jours », « 2 h »
     * (sinon « /ban Bob 3 jours triche » bannirait 3 minutes avec la raison « jours triche »).
     *
     * @return {secondes, indice du premier argument de la raison}, ou null s'il n'y a pas de durée
     */
    static long @Nullable [] duree(String[] args, int from) {
        if (from >= args.length) {
            return null;
        }
        if (from + 1 < args.length && args[from].chars().allMatch(Character::isDigit)
                && args[from + 1].chars().allMatch(Character::isLetter)) {
            long d2 = Temps.parseSecondes(args[from] + " " + args[from + 1]);
            if (d2 != Temps.INVALIDE) {
                return new long[]{d2, from + 2};
            }
        }
        long d = Temps.parseSecondes(args[from]);
        return d == Temps.INVALIDE ? null : new long[]{d, from + 1};
    }

    /** Un sélecteur (@a, @p, @s…) au lieu d'un pseudo : refusé (personne ne sanctionne tout le monde, ni soi-même, par erreur). */
    static boolean selecteur(LeqgPlugin plugin, CommandSender s, String arg) {
        if (arg.startsWith("@")) {
            plugin.msg().send(s, "<red>Donne un pseudo précis</red> <gray>: les sélecteurs comme <white>@a</white> ou"
                    + " <white>@p</white> ne marchent pas ici, pour ne sanctionner personne par erreur (toi compris).");
            return true;
        }
        return false;
    }

    /** Joueur en ligne (pseudo exact, sans tenir compte des majuscules), sinon déjà venu. */
    static @Nullable OfflinePlayer joueur(String pseudo) {
        Player p = Bukkit.getPlayerExact(pseudo);
        if (p != null) {
            return p;
        }
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(pseudo);
        return o != null && (o.isOnline() || o.hasPlayedBefore()) ? o : null;
    }

    static List<String> enLigne(String[] args) {
        List<String> n = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            n.add(p.getName());
        }
        return LeqgCommand.filter(n, args);
    }

    private abstract static class Base extends LeqgCommand {
        final LeqgPlugin plugin;
        final Moderation m;

        Base(LeqgPlugin plugin, Moderation m) {
            this.plugin = plugin;
            this.m = m;
        }

        @Override
        public @Nullable String requiredPermission() {
            return Moderation.PERM_MODERATION;
        }

        void inconnu(CommandSender s, String pseudo) {
            plugin.msg().send(s, "<red>Joueur inconnu : <white><n></white></red> <gray>(il doit être déjà venu sur le"
                    + " serveur).", Msg.p("n", pseudo));
        }

        boolean refuse(CommandSender s, OfflinePlayer cible) {
            String r = m.refus(s, cible);
            if (r != null) {
                plugin.msg().send(s, r, Msg.p("n", cible.getName() == null ? "?" : cible.getName()));
                return true;
            }
            return false;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  /maintenance
    // ════════════════════════════════════════════════════════════

    static final class MaintenanceCommande extends Base {
        MaintenanceCommande(LeqgPlugin plugin, Moderation m) {
            super(plugin, m);
        }

        @Override
        public @Nullable String requiredPermission() {
            return Moderation.PERM_ADMIN;
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            Maintenance mt = m.maintenance();
            String a0 = args.length == 0 ? "etat" : args[0].toLowerCase(Locale.ROOT).replace('é', 'e');
            switch (a0) {
                case "etat", "état", "info", "statut" -> etat(s, mt);
                case "off", "fin", "stop", "arreter", "desactiver", "ouvrir" -> {
                    if (!mt.desactiver(Moderation.nom(s))) { // (l'annonce de la fin arrive aussi dans la console)
                        plugin.msg().send(s, "<gray>Le serveur n'est pas en maintenance.");
                    }
                    rappelCompteARebours(s);
                }
                case "autoriser", "ajouter" -> {
                    if (args.length < 2) {
                        plugin.msg().send(s, "<gray>Usage : <white>/maintenance autoriser \\<pseudo></white>");
                        return;
                    }
                    boolean ok = mt.autoriser(args[1]);
                    plugin.msg().send(s, ok ? "<green>✔ <white><n></white> pourra entrer pendant la maintenance."
                            : "<gray><white><n></white> était déjà autorisé.", Msg.p("n", args[1]));
                }
                case "retirer", "enlever", "interdire" -> {
                    if (args.length < 2) {
                        plugin.msg().send(s, "<gray>Usage : <white>/maintenance retirer \\<pseudo></white>");
                        return;
                    }
                    boolean ok = mt.retirer(args[1]);
                    plugin.msg().send(s, ok ? "<green>✔ <white><n></white> n'est plus autorisé pendant la maintenance."
                            : "<gray><white><n></white> n'était pas dans la liste de /maintenance autoriser"
                            + " (ceux de moderation.yml se retirent dans le fichier).", Msg.p("n", args[1]));
                }
                case "aide", "help", "?" -> aide(s);
                default -> activer(s, mt, args);
            }
        }

        private void activer(CommandSender s, Maintenance mt, String[] args) {
            if (choixApresDuree(args)) {
                // « /maintenance 1h redemarrer … » : c'est « leqg maintenance » (rester, redémarrer ou arrêter), pas
                // une maintenance immédiate avec « redemarrer » pour raison
                // (appel direct : Bukkit.dispatchCommand avec l'expéditeur de la console de LEQG plante par RCON)
                var sub = plugin.adminCommand() == null ? null : plugin.adminCommand().subcommands().get("maintenance");
                if (sub != null) {
                    sub.execute(s, args);
                    return;
                }
            }
            long secondes = Temps.SANS_FIN;
            int from = 0;
            String a0 = args[0].toLowerCase(Locale.ROOT);
            if (a0.equals("on")) {
                from = 1;
            }
            long[] d = duree(args, from);
            if (d != null) {
                secondes = d[0];
                from = (int) d[1];
            }
            String raison = raison(args, from);
            boolean deja = mt.active();
            mt.activer(secondes, raison, Moderation.nom(s));
            plugin.msg().send(s, (deja ? "<green>✔ Maintenance mise à jour" : "<green>✔ Maintenance activée")
                    + "</green> <gray>(<d>). Seuls les ops<a> entrent ; <white>/maintenance off</white> pour rouvrir.",
                    Msg.p("d", mt.descriptionCourte()), Msg.p("a", mt.autorises().isEmpty() ? ""
                            : " et " + TextUtil.count(mt.autorises().size(), "joueur autorisé", "joueurs autorisés")));
        }

        /**
         * Après {@code maintenance off} : un compte à rebours en cours remettra la maintenance à sa fin
         * ({@code leqg maintenance … redemarrer}, {@code leqg redemarrer … maintenance}) ; l'admin le sait.
         */
        private void rappelCompteARebours(CommandSender s) {
            try {
                var c = plugin.countdown();
                if (c != null && c.isActive() && c.plan().avecMaintenance()) {
                    plugin.msg().send(s, "<gold>⚠ Un compte à rebours est encore en cours : <white><etat></white>.</gold>"
                                    + " <gray>À sa fin, la maintenance reviendra. Pour l'éviter : <white>leqg redemarrer"
                                    + " annuler</white>.", Msg.p("etat", c.describe()));
                }
            } catch (Throwable ignored) {
                // (rien d'important : un simple rappel)
            }
        }

        /**
         * Le mot qui suit la durée (ou le premier, sans durée) est un choix de {@code leqg maintenance} (rester,
         * redemarrer, arreter…) : la commande lui est passée.
         */
        static boolean choixApresDuree(String[] args) {
            int from = args.length > 0 && args[0].equalsIgnoreCase("on") ? 1 : 0;
            long[] d = duree(args, from);
            int i = d == null ? from : (int) d[1];
            return i < args.length && fr.leqg.core.admin.ChoixFin.action(args[i]) != null;
        }

        private void etat(CommandSender s, Maintenance mt) {
            if (!mt.active()) {
                plugin.msg().send(s, "<green>Le serveur n'est pas en maintenance.</green> <gray>Pour l'activer :"
                        + " <white>/maintenance [durée] [raison]</white> (ex. <white>/maintenance 30m mise à jour</white>,"
                        + " ou <white>/maintenance indeterminee</white>).");
            } else {
                plugin.msg().send(s, "<gold>⚒ Maintenance active</gold> <gray>depuis <white><depuis></white>, par"
                        + " <white><par></white> : <d>.", Msg.p("depuis", Temps.dateCourte(mt.etat().debut())),
                        Msg.p("par", mt.par()), Msg.p("d", mt.descriptionCourte()));
                plugin.msg().send(s, "<gray>Entrent : les ops<a>. <white>/maintenance off</white> pour rouvrir.",
                        Msg.p("a", mt.autorises().isEmpty() ? "" : ", et " + String.join(", ", mt.autorises())));
            }
        }

        private void aide(CommandSender s) {
            plugin.msg().send(s, "<gray>Maintenance : <white>/maintenance [durée|indeterminee] [raison]</white> (ex."
                    + " <white>/maintenance 1h mise à jour</white>), <white>/maintenance off</white>,"
                    + " <white>/maintenance etat</white>, <white>/maintenance autoriser|retirer \\<pseudo></white>.");
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            if (args.length <= 1) {
                return filter(List.of("off", "etat", "autoriser", "retirer", "15m", "30m", "1h", "2h", "indeterminee"), args);
            }
            String a0 = args[0].toLowerCase(Locale.ROOT);
            if (args.length == 2 && a0.equals("autoriser")) {
                return enLigne(args);
            }
            if (args.length == 2 && a0.equals("retirer")) {
                return filter(m.maintenance().autorises(), args);
            }
            return List.of();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  /kick, /ban, /unban, /warn
    // ════════════════════════════════════════════════════════════

    static final class Kick extends Base {
        Kick(LeqgPlugin plugin, Moderation m) {
            super(plugin, m);
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (args.length == 0) {
                plugin.msg().send(s, "<gray>Usage : <white>/kick \\<joueur> [raison]</white> — il est déconnecté et peut"
                        + " revenir tout de suite.");
                return;
            }
            if (selecteur(plugin, s, args[0])) {
                return;
            }
            Player p = Bukkit.getPlayerExact(args[0]);
            if (p == null) {
                plugin.msg().send(s, "<red><white><n></white> n'est pas connecté.", Msg.p("n", args[0]));
                return;
            }
            if (refuse(s, p)) {
                return;
            }
            String r = raison(args, 1);
            m.expulser(s, p, r);
            plugin.msg().send(s, "<green>✔ <white><n></white> est expulsé<r>.", Msg.p("n", p.getName()),
                    Msg.p("r", r.isEmpty() ? "" : " (raison : " + r + ")"));
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            if (args.length <= 1) {
                return enLigne(args);
            }
            return args.length == 2 ? filter(m.reglages().raisons(), args) : List.of();
        }
    }

    static final class Ban extends Base {
        Ban(LeqgPlugin plugin, Moderation m) {
            super(plugin, m);
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (args.length == 0) {
                plugin.msg().send(s, "<gray>Usage : <white>/ban \\<joueur> [durée|definitif] [raison]</white> — durée :"
                        + " <white>30m</white>, <white>2h</white>, <white>3j</white>… ; sans durée : définitif."
                        + " <dark_gray>(/unban \\<joueur> pour lever)");
                return;
            }
            if (selecteur(plugin, s, args[0])) {
                return;
            }
            OfflinePlayer cible = joueur(args[0]);
            if (cible == null) {
                inconnu(s, args[0]);
                return;
            }
            if (refuse(s, cible)) {
                return;
            }
            long secondes = Temps.SANS_FIN;
            int from = 1;
            long[] d = duree(args, 1);
            if (d != null) {
                secondes = d[0];
                from = (int) d[1];
            }
            String r = raison(args, from);
            String nom = cible.getName() == null ? args[0] : cible.getName();
            BanEntry<?> avant = Bukkit.getBanList(BanListType.PROFILE).getBanEntry(cible.getPlayerProfile());
            m.bannir(s, cible, secondes, r);
            plugin.msg().send(s, "<green>✔ <white><n></white> est banni <d><r>.</green><gray><suite>",
                    Msg.p("n", nom), Msg.p("d", secondes > 0 ? "pour " + Temps.enLettres(secondes) : "définitivement"),
                    Msg.p("r", r.isEmpty() ? "" : " (raison : " + r + ")"),
                    Msg.p("suite", (avant != null ? " Il l'était déjà : le nouveau ban remplace l'ancien." : "")
                            + (cible.isOnline() ? "" : " (Hors ligne : il verra l'écran du ban en essayant d'entrer.)")
                            + " Pour lever : /unban " + nom));
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            if (args.length <= 1) {
                return enLigne(args);
            }
            if (args.length == 2) {
                return filter(List.of("30m", "1h", "1j", "3j", "7j", "definitif"), args);
            }
            return args.length == 3 ? filter(m.reglages().raisons(), args) : List.of();
        }
    }

    static final class Unban extends Base {
        Unban(LeqgPlugin plugin, Moderation m) {
            super(plugin, m);
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (args.length == 0) {
                plugin.msg().send(s, "<gray>Usage : <white>/unban \\<joueur></white> — lève son ban (il peut revenir).");
                return;
            }
            String nom = m.debannir(s, args[0]);
            if (nom == null) {
                plugin.msg().send(s, "<gray><white><n></white> n'est pas banni.", Msg.p("n", args[0]));
            } else {
                plugin.msg().send(s, "<green>✔ Le ban de <white><n></white> est levé : il peut revenir.", Msg.p("n", nom));
            }
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            if (args.length > 1) {
                return List.of();
            }
            List<String> n = new ArrayList<>();
            for (BanEntry<?> e : Bukkit.getBanList(BanListType.PROFILE).getEntries()) {
                if (e.getBanTarget() instanceof PlayerProfile pr && pr.getName() != null) {
                    n.add(pr.getName());
                }
            }
            return filter(n, args);
        }
    }

    static final class Warn extends Base {
        Warn(LeqgPlugin plugin, Moderation m) {
            super(plugin, m);
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (args.length < 2) {
                plugin.msg().send(s, "<gray>Usage : <white>/warn \\<joueur> \\<raison></white> — un avertissement (titre,"
                        + " message et son ; s'il est hors ligne, à sa prochaine connexion).");
                return;
            }
            if (selecteur(plugin, s, args[0])) {
                return;
            }
            OfflinePlayer cible = joueur(args[0]);
            if (cible == null) {
                inconnu(s, args[0]);
                return;
            }
            if (refuse(s, cible)) {
                return;
            }
            String r = raison(args, 1);
            int n = m.avertir(s, cible, r);
            String nom = cible.getName() == null ? args[0] : cible.getName();
            plugin.msg().send(s, "<green>✔ <white><n></white> est averti</green> <gray>(<c> en tout<h>).",
                    Msg.p("n", nom), Msg.p("c", TextUtil.count(n, "avertissement", "avertissements")),
                    Msg.p("h", cible.isOnline() ? "" : " ; hors ligne : il le verra à sa prochaine connexion"));
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            if (args.length <= 1) {
                return enLigne(args);
            }
            return args.length == 2 ? filter(m.reglages().raisons(), args) : List.of();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  /sanctions, /warns
    // ════════════════════════════════════════════════════════════

    static final class Sanctions extends Base {
        Sanctions(LeqgPlugin plugin, Moderation m) {
            super(plugin, m);
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (args.length == 0) {
                plugin.msg().send(s, "<gray>Usage : <white>/sanctions \\<joueur></white> — avertissements, expulsions,"
                        + " bans et mutes.");
                return;
            }
            OfflinePlayer o = joueur(args[0]);
            java.util.UUID id = o != null ? o.getUniqueId() : m.journal().parPseudo(args[0]);
            if (id == null) {
                inconnu(s, args[0]);
                return;
            }
            OfflinePlayer cible = o != null ? o : Bukkit.getOfflinePlayer(id);
            String nom = cible.getName() != null ? cible.getName() : m.journal().pseudo(id);
            List<Journal.Sanction> toutes = m.journal().de(id);
            int avert = m.journal().avertissements(id).size();
            plugin.msg().send(s, "<gold>Sanctions de <white><n></white></gold> <gray>(<a>)",
                    Msg.p("n", nom == null ? args[0] : nom),
                    Msg.p("a", TextUtil.count(avert, "avertissement valable", "avertissements valables")));
            BanEntry<?> ban = Bukkit.getBanList(BanListType.PROFILE).getBanEntry(cible.getPlayerProfile());
            if (ban != null) {
                String fin = ban.getExpiration() == null ? "définitivement" : "encore " + Temps.restant(
                        ban.getExpiration().getTime(), System.currentTimeMillis()) + " (fin "
                        + Temps.date(ban.getExpiration().toInstant(), Instant.now()) + ")";
                plugin.msg().raw(s, " <red>⛔ Banni <f></red>", Msg.p("f", fin));
            }
            MuteService.Mute mute = plugin.mutes() == null ? null : plugin.mutes().get(id).orElse(null);
            if (mute != null) {
                plugin.msg().raw(s, " <yellow>🔇 Muet <f></yellow>", Msg.p("f", mute.until() <= 0 ? "jusqu'à nouvel ordre"
                        : "encore " + Temps.restant(mute.until(), System.currentTimeMillis())));
            }
            if (toutes.isEmpty()) {
                plugin.msg().raw(s, " <gray>Aucune sanction notée.");
                return;
            }
            int debut = Math.max(0, toutes.size() - 15);
            if (debut > 0) {
                plugin.msg().raw(s, " <dark_gray>… <n> plus anciennes (voir plugins/LEQG/sanctions.yml)",
                        Msg.p("n", TextUtil.count(debut, "sanction", "sanctions")));
            }
            for (int i = debut; i < toutes.size(); i++) {
                plugin.msg().raw(s, " <gray>• <l>", Msg.p("l", Journal.ligne(toutes.get(i))));
            }
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            return args.length <= 1 ? enLigne(args) : List.of();
        }
    }

    static final class Warns extends Base {
        Warns(LeqgPlugin plugin, Moderation m) {
            super(plugin, m);
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (args.length == 0) {
                plugin.msg().send(s, "<gray>Usage : <white>/warns \\<joueur></white> (ses avertissements),"
                        + " <white>/warns retirer \\<joueur> [tout]</white> (retire le dernier, ou tous).");
                return;
            }
            boolean retirer = args[0].equalsIgnoreCase("retirer") || args[0].equalsIgnoreCase("enlever");
            String pseudo = retirer ? (args.length >= 2 ? args[1] : null) : args[0];
            if (pseudo == null) {
                plugin.msg().send(s, "<gray>Usage : <white>/warns retirer \\<joueur> [tout]</white>");
                return;
            }
            OfflinePlayer o = joueur(pseudo);
            java.util.UUID id = o != null ? o.getUniqueId() : m.journal().parPseudo(pseudo);
            if (id == null) {
                inconnu(s, pseudo);
                return;
            }
            String nom = o != null && o.getName() != null ? o.getName() : m.journal().pseudo(id);
            if (retirer) {
                boolean tous = args.length >= 3 && (args[2].equalsIgnoreCase("tout") || args[2].equalsIgnoreCase("tous"));
                int n = m.journal().retirerAvertissements(id, tous);
                plugin.getLogger().info("[Modération] " + Moderation.nom(s) + " a retiré "
                        + TextUtil.count(n, "avertissement", "avertissements") + " de " + nom + ".");
                plugin.msg().send(s, n == 0 ? "<gray><white><n></white> n'a aucun avertissement à retirer."
                                : "<green>✔ <c> de <white><n></white>.</green> <gray>Il en reste <r>.",
                        Msg.p("n", nom), Msg.p("c", TextUtil.count(n, "avertissement retiré", "avertissements retirés")),
                        Msg.p("r", String.valueOf(m.journal().avertissements(id).size())));
                return;
            }
            List<Journal.Sanction> l = m.journal().avertissements(id);
            plugin.msg().send(s, "<gold>Avertissements de <white><n></white></gold> <gray>: <c>", Msg.p("n", nom),
                    Msg.p("c", String.valueOf(l.size())));
            for (Journal.Sanction x : l) {
                plugin.msg().raw(s, " <gray>• <l>", Msg.p("l", Journal.ligne(x)));
            }
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            if (args.length <= 1) {
                List<String> o = new ArrayList<>(enLigne(args));
                if ("retirer".startsWith(args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT))) {
                    o.add("retirer");
                }
                return o;
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("retirer")) {
                return enLigne(new String[]{args[1]});
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("retirer")) {
                return filter(List.of("tout"), args);
            }
            return List.of();
        }
    }
}
