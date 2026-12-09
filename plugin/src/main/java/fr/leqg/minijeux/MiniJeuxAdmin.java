package fr.leqg.minijeux;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.command.Subcommand;
import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.event.EspaceChangeEvent;
import fr.leqg.minijeux.jeu.FileAttente;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code /leqg minijeux info|jeux|lancer <jeu> [graine]|arreter <partie|tout>|envoyer <joueur>|renvoyer
 * <joueur|tous>|ouvrir|fermer|salon regenerer}.
 */
final class MiniJeuxAdmin extends Subcommand {

    private final LeqgPlugin plugin;
    private final MiniJeuxModule m;

    MiniJeuxAdmin(LeqgPlugin plugin, MiniJeuxModule m) {
        super("minijeux", "<info|jeux|lancer|arreter|envoyer|renvoyer|ouvrir|fermer|salon|records>",
                "Mini-jeux : parties, envoyer ou renvoyer un joueur, ouvrir ou fermer");
        this.plugin = plugin;
        this.m = m;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> info(sender);
            case "jeux" -> {
                for (TypeDeJeu t : m.types()) {
                    FileAttente f = m.file(t.id());
                    plugin.msg().raw(sender, " <yellow><i></yellow> <white><n></white> <gray>— <j>, <v> — file : <f></gray>",
                            Msg.p("i", t.id()), Msg.p("n", t.nom()), Msg.p("j", t.minJoueurs() + " à " + t.maxJoueurs()
                                    + " joueurs"), Msg.p("v", t.visible() ? "proposé aux joueurs" : "caché (admins)"),
                            Msg.p("f", f == null ? "?" : String.valueOf(f.taille())));
                }
            }
            case "lancer" -> lancer(sender, args);
            case "arreter", "arrêter" -> arreter(sender, args);
            case "envoyer" -> envoyer(sender, args);
            case "renvoyer" -> renvoyer(sender, args);
            case "ouvrir" -> {
                m.setFermeParAdmin(false);
                plugin.msg().send(sender, m.settings().ouvert() ? "<green>Mini-jeux ouverts.</green>"
                        : "<yellow>C'est noté, mais minijeux.yml dit <white>ouvert: false</white> : les mini-jeux restent"
                        + " fermés tant que tu ne l'as pas remis à true (puis /leqg reload).</yellow>");
            }
            case "fermer" -> {
                m.setFermeParAdmin(true);
                plugin.msg().send(sender, "<yellow>Mini-jeux fermés</yellow> <gray>: plus aucun départ. Ceux qui y sont"
                        + " peuvent toujours rentrer (<white>/survie</white>) ; pour les ramener tous : <white>/leqg minijeux"
                        + " renvoyer tous</white>. Rouvrir : <white>/leqg minijeux ouvrir</white>.</gray>");
            }
            case "records" -> records(sender, args);
            case "salon" -> {
                if (args.length < 2 || !args[1].equalsIgnoreCase("regenerer")) {
                    plugin.msg().send(sender, "<gray>Usage : <white>/leqg minijeux salon regenerer</white> (redessine la"
                            + " plateforme par défaut du salon).</gray>");
                    return;
                }
                World w = m.salonWorld();
                if (w == null) {
                    plugin.msg().send(sender, "<red>Le salon n'est pas chargé.</red>");
                    return;
                }
                m.salonObj().dessiner(w);
                for (Player p : w.getPlayers()) {
                    m.versArrivee(p);
                }
                plugin.msg().send(sender, "<green>Plateforme du salon redessinée.</green>");
            }
            default -> plugin.msg().send(sender, "<gray>Usage : <white>/leqg minijeux info|jeux|lancer \\<jeu>|arreter"
                    + " \\<partie|tout>|envoyer \\<joueur>|renvoyer \\<joueur|tous>|ouvrir|fermer|salon regenerer|records effacer \\<carte></white></gray>");
        }
    }

    private void info(CommandSender sender) {
        int survie = 0;
        int mj = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Espaces.of(p) == Espace.MINIJEUX) {
                mj++;
            } else {
                survie++;
            }
        }
        String state = !m.settings().ouvert() ? "fermés (minijeux.yml)" : m.fermeParAdmin() ? "fermés (/leqg minijeux fermer)"
                : "ouverts";
        plugin.msg().send(sender, "<gold>Mini-jeux</gold> <gray>: <white><e></white> — <white><s></white> en survie,"
                + " <white><m></white> aux mini-jeux.</gray>", Msg.p("e", state), Msg.p("s", survie), Msg.p("m", mj));
        List<Partie> parties = m.parties();
        if (parties.isEmpty()) {
            plugin.msg().raw(sender, " <gray>Aucune partie en cours.</gray>");
        }
        for (Partie p : parties) {
            plugin.msg().raw(sender, " <dark_gray>•</dark_gray> <white><r></white>", Msg.p("r", p.resume()));
        }
        for (TypeDeJeu t : m.types()) {
            FileAttente f = m.file(t.id());
            if (f != null && f.taille() > 0) {
                List<String> names = new ArrayList<>();
                for (UUID id : f.joueurs()) {
                    Player p = Bukkit.getPlayer(id);
                    names.add(p == null ? "?" : p.getName());
                }
                plugin.msg().raw(sender, " <gray>File <white><n></white> : <l></gray>", Msg.p("n", t.nom()),
                        Msg.p("l", String.join(", ", names)));
            }
        }
    }

    private void lancer(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.msg().send(sender, "<gray>Usage : <white>/leqg minijeux lancer \\<jeu> [graine] [carte]</white> : lance"
                    + " tout de suite une partie avec les joueurs de sa file (même s'il en manque) ; pour le BedWars, la"
                    + " carte peut être imposée (qg, camping ou grande).</gray>");
            return;
        }
        TypeDeJeu t = m.typeDeJeu(args[1]);
        if (t == null) {
            plugin.msg().send(sender, "<red>Jeu inconnu : <white><j></white>.</red>", Msg.p("j", args[1]));
            return;
        }
        long seed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
        if (args.length >= 3) {
            try {
                seed = Long.parseLong(args[2]);
            } catch (NumberFormatException e) {
                seed = args[2].hashCode();
            }
        }
        String carte = null;
        if (args.length >= 4) {
            if (!(t instanceof fr.leqg.minijeux.jeu.AvecCartes ac) || ac.carte(args[3]) == null) {
                plugin.msg().send(sender, "<red>Carte inconnue : <white><c></white>.</red>", Msg.p("c", args[3]));
                return;
            }
            carte = ac.carte(args[3]).id();
        }
        FileAttente f = m.file(t.id());
        List<Player> players = new ArrayList<>();
        if (f != null) {
            for (UUID id : f.joueurs()) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && players.size() < t.maxJoueurs()) {
                    players.add(p);
                }
            }
        }
        String refus = refusLancer(t.id(), t.nom(), players.size());
        if (refus != null) {
            plugin.msg().send(sender, refus);
            return;
        }
        if (m.complet(t)) {
            plugin.msg().send(sender, "<red>Une partie " + MiniJeuxModule.deJeu(Msg.mini().escapeTags(t.nom()))
                    + " est déjà en cours</red> <gray>(" + TextUtil.count(t.partiesMax(), "partie", "parties")
                    + " à la fois au plus : réglage <white>parties-max</white>).</gray>");
            return;
        }
        if (t.dessinLong()) {
            plugin.msg().send(sender, "<gray>Carte de <white><j></white> en cours de dessin (en arrière-plan)…</gray>",
                    Msg.p("j", t.nom()));
        }
        m.lancer(t, players, seed, carte, p -> plugin.msg().send(sender, p == null
                        ? "<red>La partie n'a pas pu être lancée (voir la console).</red>"
                        : "<green>Partie <white><id></white> lancée</green> <gray>avec <n>.</gray>",
                Msg.p("id", p == null ? "" : p.id()), Msg.p("n", TextUtil.count(players.size(), "joueur", "joueurs"))));
    }

    /**
     * Le refus de {@code /leqg minijeux lancer} quand personne n'attend dans la file (null : on lance) : sinon une
     * arène serait créée pour rien, puis fermée aussitôt (la grande carte du BedWars fait même saccader le serveur
     * un instant). Seul le jeu d'essai, réservé aux tests, se lance sans joueur (logique pure, testée).
     */
    static @org.jetbrains.annotations.Nullable String refusLancer(String id, String nom, int joueurs) {
        if (joueurs > 0 || id.equals("essai")) {
            return null;
        }
        return "<red>Personne n'attend dans la file " + MiniJeuxModule.deJeu(Msg.mini().escapeTags(nom)) + " : rien à"
                + " lancer.</red> <gray>Les joueurs la rejoignent avec la boussole du salon (pour envoyer quelqu'un au"
                + " salon : <white>/leqg minijeux envoyer \\<joueur></white>).</gray>";
    }

    private void arreter(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.msg().send(sender, "<gray>Usage : <white>/leqg minijeux arreter \\<partie|tout></white> (parties :"
                    + " <white>/leqg minijeux info</white>).</gray>");
            return;
        }
        int n = 0;
        for (Partie p : m.parties()) {
            if (args[1].equalsIgnoreCase("tout") || args[1].equalsIgnoreCase(p.id())) {
                p.arreter(false);
                n++;
            }
        }
        plugin.msg().send(sender, n == 0 ? "<gray>Aucune partie arrêtée.</gray>"
                : "<green><n> : retour au salon dans quelques secondes.</green>", Msg.p("n",
                TextUtil.count(n, "partie arrêtée", "parties arrêtées")));
    }

    private void envoyer(CommandSender sender, String[] args) {
        Player p = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
        if (p == null) {
            plugin.msg().send(sender, "<gray>Usage : <white>/leqg minijeux envoyer \\<joueur connecté></white>.</gray>");
            return;
        }
        String refus = null;
        if (EspaceService.marque(p)) {
            refus = "il est déjà aux mini-jeux";
        }
        if (refus != null) {
            plugin.msg().send(sender, "<yellow><j> : <r>.</yellow>", Msg.p("j", p.getName()), Msg.p("r", refus));
            return;
        }
        boolean ok = plugin.espaces().passage().partir(p, "ADMIN");
        plugin.msg().send(sender, ok ? "<green><j> est au salon des mini-jeux</green> <gray>(ses affaires de survie sont dans"
                + " son coffre).</gray>" : "<yellow><j> n'a pas pu partir</yellow> <gray>(il a reçu la raison).</gray>",
                Msg.p("j", p.getName()));
    }

    private void renvoyer(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.msg().send(sender, "<gray>Usage : <white>/leqg minijeux renvoyer \\<joueur|tous></white>.</gray>");
            return;
        }
        List<Player> targets = new ArrayList<>();
        if (args[1].equalsIgnoreCase("tous")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (EspaceService.marque(p) && !EspaceService.enQuarantaine(p)) {
                    targets.add(p);
                }
            }
        } else {
            Player p = Bukkit.getPlayerExact(args[1]);
            if (p == null) {
                plugin.msg().send(sender, "<red>Joueur non connecté : <white><j></white>.</red>", Msg.p("j", args[1]));
                return;
            }
            targets.add(p);
        }
        int n = 0;
        for (Player p : targets) {
            if (plugin.espaces().passage().revenir(p, EspaceChangeEvent.Cause.RETOUR, false)) {
                n++;
            }
        }
        plugin.msg().send(sender, "<green><n> en survie.</green>", Msg.p("n", TextUtil.count(n, "joueur renvoyé",
                "joueurs renvoyés")));
    }

    /** {@code records effacer <carte|tout>} : remet à zéro les records du Parkour et Dropper d'une carte. */
    private void records(CommandSender sender, String[] args) {
        if (args.length < 3 || !args[1].equalsIgnoreCase("effacer")) {
            plugin.msg().send(sender, "<gray>Usage : <white>/leqg minijeux records effacer \\<carte|tout></white>"
                    + " (efface les records du Parkour et Dropper de cette carte, pour tout le monde).</gray>");
            return;
        }
        int n = fr.leqg.minijeux.jeux.parkour.Records.effacer(args[2]);
        if (n < 0) {
            plugin.msg().send(sender, "<red>Carte inconnue :</red> <white>" + Msg.mini().escapeTags(args[2])
                    + "</white> <gray>(toits, jungle, volcan, tour, mine, ciel ou tout).</gray>");
            return;
        }
        if (n > 0 && plugin.stats() != null) {
            plugin.stats().sauverBientot(); // sur le disque tout de suite (un plantage ne les ramène pas)
        }
        plugin.msg().send(sender, n == 0 ? "<gray>Aucun record à effacer.</gray>"
                : "<green>" + majusculeCompte(TextUtil.count(n, "record effacé", "records effacés")) + ".</green>");
    }

    private static String majusculeCompte(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.FRANCE) + s.substring(1);
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length <= 1) {
            return LeqgCommand.filter(List.of("info", "jeux", "lancer", "arreter", "envoyer", "renvoyer", "ouvrir", "fermer",
                    "salon", "records"), args);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (sub) {
                case "lancer" -> LeqgCommand.filter(m.types().stream().map(TypeDeJeu::id).toList(), args);
                case "arreter" -> {
                    List<String> opts = new ArrayList<>(List.of("tout"));
                    m.parties().forEach(p -> opts.add(p.id()));
                    yield LeqgCommand.filter(opts, args);
                }
                case "envoyer" -> LeqgCommand.filter(Bukkit.getOnlinePlayers().stream()
                        .filter(p -> !EspaceService.marque(p)).map(Player::getName).toList(), args);
                case "renvoyer" -> {
                    List<String> opts = new ArrayList<>(List.of("tous"));
                    Bukkit.getOnlinePlayers().stream().filter(EspaceService::marque).forEach(p -> opts.add(p.getName()));
                    yield LeqgCommand.filter(opts, args);
                }
                case "salon" -> LeqgCommand.filter(List.of("regenerer"), args);
                case "records" -> LeqgCommand.filter(List.of("effacer"), args);
                default -> List.of();
            };
        }
        if (args.length == 3 && sub.equals("records")) {
            List<String> opts = new ArrayList<>(List.of("tout"));
            fr.leqg.minijeux.jeux.parkour.CarteParkour.du(null).forEach(c -> opts.add(c.id()));
            return LeqgCommand.filter(opts, args);
        }
        if (args.length == 4 && sub.equals("lancer")
                && m.typeDeJeu(args[1]) instanceof fr.leqg.minijeux.jeu.AvecCartes ac) {
            return LeqgCommand.filter(ac.cartes().stream().map(fr.leqg.minijeux.jeu.AvecCartes.Choix::id).toList(), args);
        }
        return List.of();
    }
}
