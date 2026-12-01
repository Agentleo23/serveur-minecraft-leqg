package fr.leqg.loupgarou;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import fr.leqg.loupgarou.coeur.Compositions;
import fr.leqg.loupgarou.coeur.Habitant;
import fr.leqg.loupgarou.coeur.Horloge;
import fr.leqg.loupgarou.coeur.Maison;
import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.PartieLG;
import fr.leqg.loupgarou.coeur.Role;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Les commandes du Loup-Garou : {@code /lg} (préparer, rejoindre, son rôle, les règles…), {@code /maison},
 * {@code /entree}, {@code /mairie}, et {@code /leqg lg} pour l'admin. Aucune commande ne sert à agir dans le jeu : on
 * agit sur place, avec les objets du jeu (§ 0 ter).
 */
final class CommandesLG {

    private CommandesLG() {
    }

    static void enregistrer(LeqgPlugin plugin, LoupGarouModule m) {
        plugin.registerCommand("lg", "Loup-Garou en temps réel dans la survie", List.of("loupgarou", "loup-garou"),
                new Lg(plugin, m));
        plugin.registerCommand("maison", "Déclarer ta maison pour le Loup-Garou (debout chez toi)", List.of("setmaison"),
                new MaisonCmd(plugin, m));
        plugin.registerCommand("entree", "Déclarer l'entrée de ta maison (devant ta porte)", List.of("entrée"),
                new EntreeCmd(plugin, m));
        plugin.registerCommand("mairie", "Poser la mairie du Loup-Garou (là où l'on vote)", List.of("setmairie"),
                new MairieCmd(plugin, m));
        plugin.adminCommand().register(new Admin(plugin, m));
    }

    static final String JOUER = "leqg.loupgarou.jouer";
    static final String ORGANISER = "leqg.loupgarou.organiser";

    // ════════════════════════════════════════════════════════════
    //  /lg
    // ════════════════════════════════════════════════════════════

    static final class Lg extends LeqgCommand {

        private final LeqgPlugin plugin;
        private final LoupGarouModule m;

        Lg(LeqgPlugin plugin, LoupGarouModule m) {
            this.plugin = plugin;
            this.m = m;
        }

        @Override
        public @Nullable String requiredPermission() {
            return JOUER;
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            String sous = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            switch (sous) {
                case "", "aide", "help", "?" -> aide(s);
                case "regles", "règles" -> {
                    for (String l : TextesLG.regles(m.partie() == null ? m.reglages().zoneRayon()
                            : m.partie().options().zoneRayon())) {
                        plugin.msg().raw(s, l);
                    }
                }
                case "creer", "créer" -> {
                    Player p = joueur(s);
                    if (p == null) {
                        return;
                    }
                    if (!p.hasPermission(ORGANISER)) {
                        plugin.msg().send(p, "<red>Tu n'as pas le droit d'organiser une partie.");
                        return;
                    }
                    Mode mode = null;
                    if (args.length > 1) {
                        mode = Mode.parCle(args[1]);
                        if (mode == null) {
                            plugin.msg().send(p, "<red>Mode inconnu : <white><x></white>. Modes : simple, normal, max, perso.",
                                    Msg.p("x", args[1]));
                            return;
                        }
                    }
                    m.creer(p, mode);
                }
                case "menu", "reglages", "réglages" -> {
                    Player p = joueur(s);
                    if (p != null) {
                        m.ouvrirMenu(p);
                    }
                }
                case "rejoindre", "join" -> {
                    Player p = joueur(s);
                    if (p != null) {
                        m.rejoindre(p);
                    }
                }
                case "quitter", "leave" -> {
                    Player p = joueur(s);
                    if (p != null) {
                        m.quitter(p);
                    }
                }
                case "lancer", "start" -> m.lancer(s);
                case "annuler" -> m.annuler(s);
                case "arreter", "arrêter", "stop" -> m.arreter(s);
                case "pause" -> m.pause(s);
                case "reprendre", "reprise" -> m.reprendre(s);
                case "meute" -> {
                    Player p = joueur(s);
                    if (p != null) {
                        m.meute(p, reste(args).strip());
                    }
                }
                case "role", "rôle" -> role(s);
                case "vote", "voter" -> {
                    Player p = joueur(s);
                    if (p != null) {
                        m.jeu().ouvrirVote(p);
                    }
                }
                case "choix", "decision", "décision" -> {
                    Player p = joueur(s);
                    if (p != null) {
                        m.rouvrirDecision(p);
                    }
                }
                case "maisons" -> maisons(s);
                case "etat", "état" -> etat(s);
                case "compo", "composition" -> compo(s, args);
                case "maison" -> plugin.getServer().dispatchCommand(s, "maison" + reste(args));
                case "entree", "entrée" -> plugin.getServer().dispatchCommand(s, "entree" + reste(args));
                case "mairie" -> plugin.getServer().dispatchCommand(s, "mairie" + reste(args));
                default -> plugin.msg().send(s, "<red>Commande inconnue. <white>/lg aide</white> pour la liste.");
            }
        }

        private static String reste(String[] args) {
            StringBuilder b = new StringBuilder();
            for (int i = 1; i < args.length; i++) {
                b.append(' ').append(args[i]);
            }
            return b.toString();
        }

        private @Nullable Player joueur(CommandSender s) {
            if (s instanceof Player p) {
                return p;
            }
            plugin.msg().send(s, "<red>Cette commande se tape en jeu.");
            return null;
        }

        private void aide(CommandSender s) {
            plugin.msg().send(s, "<dark_red><bold>🐺 Loup-Garou</bold></dark_red> <gray>— " + m.etatCourt());
            String[] l = {
                    "<white>/maison</white> <gray>(dans ta maison) puis <white>/entree</white> (devant ta porte)",
                    "<white>/mairie</white> <gray>: poser la mairie, là où l'on vote",
                    "<white>/lg creer</white> <gray>[simple|normal|max|perso] : préparer une partie",
                    "<white>/lg rejoindre</white><gray>, <white>/lg quitter</white>",
                    "<white>/lg lancer</white><gray>, <white>/lg annuler</white>, <white>/lg arreter</white>,"
                            + " <white>/lg pause</white>, <white>/lg reprendre</white> (organisateur)",
                    "<white>/lg role</white><gray>, <white>/lg etat</white>, <white>/lg maisons</white>,"
                            + " <white>/lg regles</white>",
                    "<white>/lg vote</white> <gray>(à la mairie, pendant le vote), <white>/lg choix</white> (rouvrir ta"
                            + " décision : tir du Chasseur, successeur…)",
                    "<white>#message</white> <gray>dans le chat : écrire aux autres loups (loups vivants ; aussi"
                            + " <white>/lg meute</white>, mais une commande s'affiche dans la console)",
                    "<gray>Les pouvoirs s'utilisent avec tes objets du jeu, sur place : jamais par une commande."};
            for (String x : l) {
                plugin.msg().raw(s, "<dark_gray> • </dark_gray>" + x);
            }
        }

        private void role(CommandSender s) {
            Player p = joueur(s);
            if (p == null) {
                return;
            }
            PartieLG partie = m.partie();
            Habitant h = partie == null ? null : partie.habitant(p.getUniqueId());
            if (h == null) {
                plugin.msg().send(p, "<gray>Tu ne participes à aucune partie.");
                return;
            }
            m.annoncerRole(p, h, false);
        }

        private void maisons(CommandSender s) {
            Player ici = s instanceof Player p ? p : null;
            PartieLG partie = m.partie();
            List<UUID> qui = new ArrayList<>();
            if (partie != null) {
                qui.addAll(partie.ids());
            } else {
                qui.addAll(m.maisons().keySet());
            }
            if (qui.isEmpty()) {
                plugin.msg().send(s, "<gray>Aucune maison déclarée pour l'instant. <white>/maison</white> chez toi !");
                return;
            }
            plugin.msg().send(s, "<gold>🏠 Les maisons du village");
            for (UUID id : qui) {
                Maison ma = m.maisons().get(id);
                String n = m.nom(id);
                if (ma == null) {
                    plugin.msg().raw(s, "<dark_gray> • </dark_gray><white><n></white> <red>: pas de maison", Msg.p("n", n));
                    continue;
                }
                plugin.msg().raw(s, "<dark_gray> • </dark_gray><white><n></white> <gray>: <o><e>", Msg.p("n", n),
                        Msg.p("o", LoupGarouModule.ouEst(ici, ma.centre())),
                        Msg.p("e", ma.complete() ? "" : " (entrée pas encore déclarée)"));
            }
            if (m.mairie() != null) {
                plugin.msg().raw(s, "<dark_gray> • </dark_gray><gold>🔔 Mairie</gold> <gray>: <o>",
                        Msg.p("o", LoupGarouModule.ouEst(ici, m.mairie())));
            }
        }

        private void etat(CommandSender s) {
            PartieLG partie = m.partie();
            plugin.msg().send(s, "<dark_red>🐺</dark_red> <gray>Loup-Garou : <white><e>", Msg.p("e", m.etatCourt()));
            if (partie == null) {
                return;
            }
            plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Organisateur : <white><n></white> · mode <white><mo></white>",
                    Msg.p("n", m.nom(partie.hote())), Msg.p("mo", partie.mode().nom()));
            if (partie.etat() == PartieLG.Etat.INSCRIPTIONS) {
                List<String> n = new ArrayList<>();
                for (Habitant h : partie.habitants()) {
                    n.add(h.nom());
                }
                plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Inscrits : <white><l>", Msg.p("l",
                        n.isEmpty() ? "personne" : String.join(", ", n)));
                List<Role> compo = partie.composition(m.reglages().compositions());
                plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Composition : <white><c>", Msg.p("c",
                        compo.isEmpty() ? "aucune pour " + n.size() + " joueurs" : Compositions.decrire(compo)));
                return;
            }
            if (partie.etat() == PartieLG.Etat.EN_COURS) {
                List<String> v = new ArrayList<>();
                List<String> morts = new ArrayList<>();
                for (Habitant h : partie.habitants()) {
                    if (h.vivant()) {
                        v.add(h.nom());
                    } else {
                        morts.add(h.nom() + " (" + (h.role() == null ? "?" : h.role().nom()) + ")");
                    }
                }
                plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Vivants : <white><l>", Msg.p("l", String.join(", ", v)));
                if (!morts.isEmpty()) {
                    plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Morts : <white><l>", Msg.p("l", String.join(", ", morts)));
                }
                if (partie.maire() != null) {
                    plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Maire : <white><n>", Msg.p("n", partie.nom(partie.maire())));
                }
                long avant = m.horloge().avantProchain(partie.horloge(), Horloge.Moment.RASSEMBLEMENT);
                plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Prochaine cloche <d>", Msg.p("d", TextesLG.dans(avant)));
            }
            if (m.mairie() != null) {
                plugin.msg().raw(s, "<dark_gray> • </dark_gray><gray>Mairie : <o>", Msg.p("o",
                        LoupGarouModule.ouEst(s instanceof Player p ? p : null, m.mairie())));
            }
        }

        /** /lg compo [+|-] [rôle] : la composition du mode Perso (aussi dans le menu). */
        private void compo(CommandSender s, String[] args) {
            PartieLG partie = m.partie();
            if (partie == null || partie.lancee()) {
                plugin.msg().send(s, "<gray>Aucune partie en préparation.");
                return;
            }
            if (args.length >= 3) {
                if (!m.peutOrganiser(s)) {
                    plugin.msg().send(s, "<red>Seul l'organisateur de la partie peut changer la composition.");
                    return;
                }
                Role r = Role.parCle(String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)));
                if (r == null) {
                    plugin.msg().send(s, "<red>Rôle inconnu. Rôles : <white><l>", Msg.p("l", nomsRoles()));
                    return;
                }
                List<Role> l = new ArrayList<>(partie.perso());
                switch (args[1]) {
                    case "+", "ajouter" -> {
                        if (r.unique() && l.contains(r)) {
                            plugin.msg().send(s, "<red>" + r.nom() + " ne peut être qu'une fois dans la partie.");
                            return;
                        }
                        l.add(r);
                    }
                    case "-", "retirer" -> {
                        if (!l.remove(r)) {
                            plugin.msg().send(s, "<gray>Il n'y a pas de carte " + r.nom() + " dans la composition.");
                            return;
                        }
                    }
                    default -> {
                        plugin.msg().send(s, "<red>Utilise <white>/lg compo + <rôle></white> ou <white>/lg compo - <rôle></white>.");
                        return;
                    }
                }
                l.sort(null);
                partie.mode(Mode.PERSO);
                partie.perso(l);
                m.ecrire();
                m.rafraichirMenus();
            } else if (args.length == 2 && args[1].equalsIgnoreCase("vider") && m.peutOrganiser(s)) {
                partie.mode(Mode.PERSO);
                partie.perso(List.of());
                m.ecrire();
                m.rafraichirMenus();
            }
            List<Role> c = partie.composition(m.reglages().compositions());
            int n = partie.habitants().size();
            plugin.msg().send(s, "<gold>Composition (mode <mo>)</gold> <gray>: <white><c></white> <dark_gray>(<k> pour <j>)",
                    Msg.p("mo", partie.mode().nom()), Msg.p("c", Compositions.decrire(c)),
                    Msg.p("k", TextUtil.count(c.size(), "carte", "cartes")), Msg.p("j", TextUtil.count(n, "joueur", "joueurs")));
            for (String e : Compositions.erreurs(c, n)) {
                plugin.msg().raw(s, "<red> • </red><gray>" + e);
            }
            for (String e : Compositions.conseils(c, n)) {
                plugin.msg().raw(s, "<gold> • </gold><gray>" + e);
            }
        }

        private static String nomsRoles() {
            List<String> out = new ArrayList<>();
            for (Role r : Role.values()) {
                out.add(r.cle());
            }
            return String.join(", ", out);
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            if (args.length <= 1) {
                return filter(List.of("aide", "regles", "creer", "rejoindre", "quitter", "lancer", "annuler", "arreter",
                        "role", "maisons", "etat", "compo", "menu", "maison", "entree", "mairie", "vote", "choix", "pause",
                        "reprendre", "meute"), args);
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("creer")) {
                return filter(List.of("simple", "normal", "max", "perso"), args);
            }
            if (args[0].equalsIgnoreCase("compo")) {
                if (args.length == 2) {
                    return filter(List.of("+", "-", "vider"), args);
                }
                if (args.length == 3) {
                    List<String> out = new ArrayList<>();
                    for (Role r : Role.values()) {
                        out.add(r.cle());
                    }
                    return filter(out, args);
                }
            }
            return List.of();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  /maison, /entree, /mairie
    // ════════════════════════════════════════════════════════════

    static final class MaisonCmd extends LeqgCommand {

        private final LeqgPlugin plugin;
        private final LoupGarouModule m;

        MaisonCmd(LeqgPlugin plugin, LoupGarouModule m) {
            this.plugin = plugin;
            this.m = m;
        }

        @Override
        public @Nullable String requiredPermission() {
            return JOUER;
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (!(s instanceof Player p)) {
                plugin.msg().send(s, "<red>Chacun déclare sa maison en jeu, debout chez lui.");
                return;
            }
            String a = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            switch (a) {
                case "" -> plugin.msg().send(p, m.declarerMaison(p));
                case "voir" -> {
                    Maison ma = m.maisons().get(p.getUniqueId());
                    if (ma == null) {
                        plugin.msg().send(p, "<gray>Tu n'as pas encore de maison : entre chez toi et tape <white>/maison</white>.");
                    } else {
                        plugin.msg().send(p, "<gold>🏠 Ta maison</gold> <gray>: <o> <dark_gray>(<c>)</dark_gray><e>",
                                Msg.p("o", LoupGarouModule.ouEst(p, ma.centre())), Msg.p("c", ma.centre().texte()),
                                Msg.p("e", ma.complete() ? " · entrée : " + ma.entree().texte()
                                        : " · entrée pas encore déclarée (/entree)"));
                    }
                }
                case "retirer" -> plugin.msg().send(p, m.retirerMaison(p));
                default -> plugin.msg().send(p, "<gray><white>/maison</white> (dans ta maison), <white>/maison voir</white>,"
                        + " <white>/maison retirer</white>.");
            }
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            return args.length <= 1 ? filter(List.of("voir", "retirer"), args) : List.of();
        }
    }

    static final class EntreeCmd extends LeqgCommand {

        private final LeqgPlugin plugin;
        private final LoupGarouModule m;

        EntreeCmd(LeqgPlugin plugin, LoupGarouModule m) {
            this.plugin = plugin;
            this.m = m;
        }

        @Override
        public @Nullable String requiredPermission() {
            return JOUER;
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (!(s instanceof Player p)) {
                plugin.msg().send(s, "<red>Chacun déclare son entrée en jeu, devant sa porte.");
                return;
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("voir")) {
                Maison ma = m.maisons().get(p.getUniqueId());
                plugin.msg().send(p, ma == null || !ma.complete() ? "<gray>Pas encore d'entrée : devant ta porte, tape"
                        + " <white>/entree</white>." : "<gold>🚪 Ton entrée</gold> <gray>: " + LoupGarouModule.ouEst(p, ma.entree()));
                return;
            }
            plugin.msg().send(p, m.declarerEntree(p));
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            return args.length <= 1 ? filter(List.of("voir"), args) : List.of();
        }
    }

    static final class MairieCmd extends LeqgCommand {

        private final LeqgPlugin plugin;
        private final LoupGarouModule m;

        MairieCmd(LeqgPlugin plugin, LoupGarouModule m) {
            this.plugin = plugin;
            this.m = m;
        }

        @Override
        public @Nullable String requiredPermission() {
            return JOUER;
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            if (args.length > 0 && args[0].equalsIgnoreCase("voir")) {
                plugin.msg().send(s, m.mairie() == null ? "<gray>Pas encore de mairie : <white>/mairie</white> pour la poser."
                        : "<gold>🔔 La mairie</gold> <gray>: " + LoupGarouModule.ouEst(s instanceof Player p ? p : null, m.mairie()));
                return;
            }
            if (!(s instanceof Player p)) {
                plugin.msg().send(s, "<red>La mairie se pose en jeu, à l'endroit où l'on se tient.");
                return;
            }
            if (!p.hasPermission(ORGANISER)) {
                plugin.msg().send(p, "<red>Tu n'as pas le droit de poser la mairie.");
                return;
            }
            plugin.msg().send(p, m.declarerMairie(p));
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            return args.length <= 1 ? filter(List.of("voir"), args) : List.of();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  /leqg lg (admin)
    // ════════════════════════════════════════════════════════════

    static final class Admin extends Subcommand {

        private final LeqgPlugin plugin;
        private final LoupGarouModule m;

        Admin(LeqgPlugin plugin, LoupGarouModule m) {
            super("lg", "<etat|arreter|nettoyer>", "Loup-Garou : état de la partie, arrêt, nettoyage des objets du jeu");
            this.plugin = plugin;
            this.m = m;
        }

        @Override
        public void execute(CommandSender s, String[] args) {
            String a = args.length == 0 ? "etat" : args[0].toLowerCase(Locale.ROOT);
            PartieLG partie = m.partie();
            switch (a) {
                case "etat", "état" -> {
                    plugin.msg().send(s, "<gray>Loup-Garou : <white><e>", Msg.p("e", m.etatCourt()));
                    boolean joue = s instanceof Player p && partie != null && partie.participe(p.getUniqueId());
                    if (partie != null && partie.etat() == PartieLG.Etat.EN_COURS && !joue) {
                        for (Habitant h : partie.habitants()) {
                            plugin.msg().raw(s, "<dark_gray> • </dark_gray><white><n></white> <gray>: <r><v>",
                                    Msg.p("n", h.nom()), Msg.p("r", h.role() == null ? "?" : h.role().nom()),
                                    Msg.p("v", h.vivant() ? "" : " (mort)"));
                        }
                    } else if (joue) {
                        plugin.msg().raw(s, "<dark_gray>Tu joues : les rôles ne te sont pas montrés.");
                    }
                    if (partie != null) {
                        plugin.msg().raw(s, "<dark_gray> • Choses à défaire notées : " + partie.journal().size()
                                + " · objets en attente : " + partie.aDonner().size());
                    }
                }
                case "arreter", "arrêter" -> m.arreter(s);
                case "nettoyer" -> {
                    int n = 0;
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (!m.enJeu(p.getUniqueId())) {
                            n += m.objets().retirer(p, x -> true);
                            m.remettreEnOrdre(p);
                        }
                    }
                    int t = m.nettoyerTombes();
                    if (t > 0) {
                        plugin.msg().send(s, "<green>Tombes du jeu oubliées retirées : <n>.", Msg.p("n", String.valueOf(t)));
                    }
                    plugin.msg().send(s, "<green>Nettoyage : <n> aux joueurs hors partie.",
                            Msg.p("n", TextUtil.count(n, "objet du jeu retiré", "objets du jeu retirés")));
                }
                default -> plugin.msg().send(s, "<gray>/leqg lg <etat|arreter|nettoyer>");
            }
        }

        @Override
        public List<String> complete(CommandSender s, String[] args) {
            return args.length <= 1 ? LeqgCommand.filter(List.of("etat", "arreter", "nettoyer"), args) : List.of();
        }
    }
}
