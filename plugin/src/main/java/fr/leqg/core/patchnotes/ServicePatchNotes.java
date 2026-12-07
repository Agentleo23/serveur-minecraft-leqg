package fr.leqg.core.patchnotes;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.ResourcePackSettings;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.event.EvenementsServeur;
import fr.leqg.loupgarou.LoupGarouModule;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Les notes de mise à jour (« patch notes ») en marche :
 * <ul>
 *   <li><b>Discord</b> : au démarrage d'une version jamais annoncée, un événement {@code patchnote} par version
 *   manquée (au plus 3) dans le journal du module Discord ({@link EvenementsServeur}) ; le bot le poste dans
 *   #serveur-minecraft. Module Discord éteint : rien n'est écrit, la version reste « à annoncer » (vérifié toutes les
 *   30 s, donc aussi quand il est allumé par {@code leqg reload}).</li>
 *   <li><b>En jeu</b> : à la connexion d'un joueur qui n'a pas vu la version en place, un écran (dialogue Paper) avec
 *   les notes et un bouton « OK ». Jamais pendant un mini-jeu ou une partie de Loup-Garou (plus tard, de retour en
 *   survie), ni pendant la question du pack de ressources. Un tout nouveau joueur ne le voit pas (il a la bienvenue).
 *   {@code /nouveautes} pour le revoir.</li>
 * </ul>
 * Thread principal.
 */
public final class ServicePatchNotes implements Listener {

    /** Attente après la connexion, sans pack de ressources proposé. */
    private static final long DELAI_SIMPLE_MS = 3_000;
    /** Attente au plus longue de la réponse au pack de ressources. */
    private static final long DELAI_PACK_MAX_MS = 90_000;
    /** Après la réponse au pack (ou une étape du téléchargement). */
    private static final long DELAI_APRES_PACK_MS = 2_000;
    private static final long DELAI_TELECHARGEMENT_MS = 60_000;

    private final LeqgPlugin plugin;
    private final String courante;
    private final List<PatchNotes.Notes> catalogue;
    private final MemoirePatchNotes memoire;
    /** Joueurs à qui montrer l'écran, et quand au plus tôt (ms). */
    private final Map<UUID, Long> enAttente = new HashMap<>();
    /** Joueurs qui ont l'écran ouvert. */
    private final Map<UUID, Boolean> ouverts = new HashMap<>();
    private final List<BukkitTask> taches = new ArrayList<>();
    private int tours;

    public ServicePatchNotes(LeqgPlugin plugin) {
        this.plugin = plugin;
        this.courante = plugin.getPluginMeta().getVersion();
        List<String> problemes = new ArrayList<>();
        this.catalogue = PatchNotes.lire(lireRessource(), problemes);
        problemes.forEach(p -> plugin.getLogger().warning("⚠ " + p));
        if (PatchNotes.de(catalogue, courante) == null) {
            plugin.getLogger().warning("⚠ patchnotes.yml n'a pas d'entrée pour la " + courante
                    + " : pas de nouveautés à montrer pour cette version");
        }
        this.memoire = new MemoirePatchNotes(plugin.getDataFolder().toPath().resolve("patchnotes"),
                w -> plugin.getLogger().warning("⚠ " + w));
    }

    private String lireRessource() {
        try (InputStream in = plugin.getResource("patchnotes.yml")) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().warning("⚠ patchnotes.yml illisible dans LEQG.jar : " + e.getMessage());
            return "";
        }
    }

    public void enable() {
        memoire.charger();
        if (memoire.premiereFois()) {
            // toute première fois : seule la version en place est à annoncer (pas tout l'historique)
            memoire.noterAnnoncees(PatchNotes.dejaAnnonceesAuDepart(catalogue, courante));
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.registerCommand("nouveautes", "Revoir les nouveautés de la dernière mise à jour",
                List.of("nouveautés", "patchnote", "patchnotes"), new Commande());
        for (Player p : Bukkit.getOnlinePlayers()) { // plugin rechargé, joueurs déjà là
            preparer(p, false);
        }
        // au premier tick (après l'événement « demarrage » du module Discord), puis chaque seconde
        taches.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tic, 1L, 20L));
    }

    public void disable() {
        taches.forEach(BukkitTask::cancel);
        taches.clear();
        HandlerList.unregisterAll(this);
        enAttente.clear();
        ouverts.clear();
    }

    private void tic() {
        if (tours++ % 30 == 0) {
            annoncer();
        }
        long maintenant = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> e : new ArrayList<>(enAttente.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                enAttente.remove(e.getKey());
                continue;
            }
            if (maintenant >= e.getValue() && peutVoir(p)) {
                enAttente.remove(e.getKey());
                List<PatchNotes.Notes> l = PatchNotes.pourJoueur(catalogue, courante, memoire.dernierVu(p.getUniqueId()));
                if (!l.isEmpty()) {
                    montrer(p, l);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Discord
    // ════════════════════════════════════════════════════════════

    /** Envoie au journal du module Discord les versions pas encore annoncées (s'il est allumé). */
    void annoncer() {
        if (!EvenementsServeur.branche()) {
            return; // module Discord éteint : on garde tout « à annoncer »
        }
        List<PatchNotes.Notes> l = PatchNotes.aAnnoncer(catalogue, courante, memoire.annoncees());
        if (l.isEmpty()) {
            return;
        }
        List<String> versions = new ArrayList<>();
        for (PatchNotes.Notes n : l) {
            EvenementsServeur.signaler("patchnote", "version", n.version(), "date", n.date(), "titre", n.titre(),
                    "nouveautes", n.nouveautes(), "corrections", n.corrections(), "autres", n.autres());
            versions.add(n.version());
        }
        memoire.noterAnnoncees(versions);
        plugin.getLogger().info("Notes de mise à jour envoyées au Discord : " + String.join(", ", versions));
    }

    // ════════════════════════════════════════════════════════════
    //  En jeu
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        preparer(event.getPlayer(), true);
    }

    private void preparer(Player p, boolean connexion) {
        UUID id = p.getUniqueId();
        if (connexion && !p.hasPlayedBefore()) {
            memoire.noterVu(id, courante); // tout nouveau : il a le message de bienvenue, pas les nouveautés
            return;
        }
        if (PatchNotes.pourJoueur(catalogue, courante, memoire.dernierVu(id)).isEmpty()) {
            return;
        }
        enAttente.put(id, System.currentTimeMillis() + (connexion && packPropose() ? DELAI_PACK_MAX_MS : DELAI_SIMPLE_MS));
    }

    /** Un pack de ressources est-il proposé à la connexion (le nôtre ou celui de server.properties) ? */
    private boolean packPropose() {
        try {
            if (ResourcePackSettings.load(plugin.getConfig(), w -> {
            }).usable()) {
                return true;
            }
            return Bukkit.getServer().getServerResourcePack() != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPack(PlayerResourcePackStatusEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!enAttente.containsKey(id)) {
            return;
        }
        boolean fini = switch (event.getStatus()) {
            case ACCEPTED, DOWNLOADED -> false;
            default -> true;
        };
        enAttente.put(id, System.currentTimeMillis() + (fini ? DELAI_APRES_PACK_MS : DELAI_TELECHARGEMENT_MS));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        enAttente.remove(event.getPlayer().getUniqueId());
        ouverts.remove(event.getPlayer().getUniqueId());
    }

    /** En survie, pas en route vers les mini-jeux, pas dans une partie de Loup-Garou, vivant. */
    private boolean peutVoir(Player p) {
        if (p.isDead() || Espaces.of(p) != Espace.SURVIE || EspaceService.marque(p) || Espaces.isInTransfer(p.getUniqueId())) {
            return false;
        }
        LoupGarouModule lg = plugin.loupGarou();
        try {
            return lg == null || !plugin.isModuleActive("loupgarou") || !lg.enJeu(p.getUniqueId());
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Montre l'écran des notes (repli : le chat, avec un « OK » cliquable). */
    private void montrer(Player p, List<PatchNotes.Notes> notes) {
        try {
            p.showDialog(dialogue(notes));
            ouverts.put(p.getUniqueId(), Boolean.TRUE);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Écran des nouveautés impossible pour " + p.getName()
                    + " : envoyé dans le chat", t);
            dansLeChat(p, notes);
        }
    }

    /** Le joueur a cliqué « OK » (ou fermé l'écran). */
    private void vu(Player p) {
        ouverts.remove(p.getUniqueId());
        enAttente.remove(p.getUniqueId());
        memoire.noterVu(p.getUniqueId(), courante);
    }

    private Dialog dialogue(List<PatchNotes.Notes> notes) {
        List<DialogBody> corps = new ArrayList<>();
        if (notes.size() > 1) {
            corps.add(DialogBody.plainMessage(Component.text("Tu as manqué " + TextUtil.count(notes.size(),
                    "mise à jour", "mises à jour") + " : voici ce qui a changé.", NamedTextColor.GRAY), 360));
        }
        for (PatchNotes.Notes n : notes) {
            corps.add(DialogBody.plainMessage(bloc(n), 360));
        }
        Component titre = Component.text(notes.size() > 1 ? "Les nouveautés du QG" : "Nouveautés de la " + notes.getFirst().version(),
                NamedTextColor.GOLD, TextDecoration.BOLD);
        ActionButton ok = ActionButton.builder(Component.text("OK", NamedTextColor.GREEN, TextDecoration.BOLD))
                .tooltip(Component.text("Continuer à jouer"))
                .width(150)
                .action(DialogAction.customClick((vue, qui) -> surOk(qui),
                        ClickCallback.Options.builder().uses(1).lifetime(Duration.ofHours(6)).build()))
                .build();
        DialogBase base = DialogBase.builder(titre)
                .externalTitle(Component.text("Nouveautés"))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(corps)
                .build();
        return Dialog.create(b -> b.empty().base(base).type(DialogType.notice(ok)));
    }

    private void surOk(Audience qui) {
        if (!(qui instanceof Player p)) {
            return;
        }
        if (Bukkit.isPrimaryThread()) {
            vu(p);
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> vu(p));
        }
    }

    /** Le texte d'une version (pour l'écran et le chat). */
    static Component bloc(PatchNotes.Notes n) {
        Component c = Component.text()
                .append(Component.text("Mise à jour " + n.version(), NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text(n.date().isEmpty() ? "" : "  ·  " + PatchNotes.dateFr(n.date()), NamedTextColor.GRAY))
                .append(Component.newline())
                .append(Component.text(n.titre(), NamedTextColor.YELLOW))
                .build();
        c = section(c, "✦ Nouveautés", NamedTextColor.GREEN, n.nouveautes());
        c = section(c, "⚒ Corrections", NamedTextColor.AQUA, n.corrections());
        c = section(c, "✎ Autres", NamedTextColor.LIGHT_PURPLE, n.autres());
        return c;
    }

    private static Component section(Component c, String titre, NamedTextColor couleur, List<String> lignes) {
        if (lignes.isEmpty()) {
            return c;
        }
        Component r = c.append(Component.newline()).append(Component.newline())
                .append(Component.text(titre, couleur, TextDecoration.BOLD));
        for (String l : lignes) {
            r = r.append(Component.newline()).append(Component.text("• " + l, NamedTextColor.WHITE));
        }
        return r;
    }

    private void dansLeChat(Player p, List<PatchNotes.Notes> notes) {
        for (PatchNotes.Notes n : notes) {
            p.sendMessage(Component.empty());
            p.sendMessage(bloc(n));
        }
        p.sendMessage(Component.text()
                .append(Component.text("[ OK ]", NamedTextColor.GREEN, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.runCommand("/nouveautes ok"))
                        .hoverEvent(HoverEvent.showText(Component.text("Continuer à jouer"))))
                .append(Component.text("  clique pour continuer à jouer", NamedTextColor.GRAY))
                .build());
    }

    // ════════════════════════════════════════════════════════════
    //  /nouveautes
    // ════════════════════════════════════════════════════════════

    private final class Commande extends LeqgCommand {

        @Override
        public void execute(CommandSender sender, String[] args) {
            String sous = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            switch (sous) {
                case "etat", "état" -> etat(sender, args.length > 1 ? args[1] : null);
                case "ok" -> {
                    if (sender instanceof Player p) {
                        vu(p);
                        plugin.msg().send(p, "<green>C'est noté, bon jeu !</green> <gray>(/nouveautes pour les revoir)");
                    }
                }
                case "tout" -> revoir(sender, PatchNotes.dernieres(catalogue, courante, PatchNotes.MAX));
                default -> revoir(sender, PatchNotes.dernieres(catalogue, courante, 1));
            }
        }

        @Override
        public List<String> complete(CommandSender sender, String[] args) {
            if (args.length == 1) {
                List<String> l = new ArrayList<>(List.of("tout"));
                if (sender.hasPermission("leqg.admin")) {
                    l.add("etat");
                }
                return filter(l, args);
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("etat") && sender.hasPermission("leqg.admin")) {
                return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args);
            }
            return List.of();
        }
    }

    private void revoir(CommandSender sender, List<PatchNotes.Notes> notes) {
        if (notes.isEmpty()) {
            plugin.msg().send(sender, "<gray>Pas encore de nouveautés à montrer pour cette version.");
            return;
        }
        if (sender instanceof Player p) {
            montrer(p, notes);
        } else {
            for (PatchNotes.Notes n : notes) {
                sender.sendMessage(bloc(n));
            }
        }
    }

    /** {@code /nouveautes etat [joueur]} (admin, console, RCON) : ce qui est annoncé et vu. */
    private void etat(CommandSender sender, @Nullable String nom) {
        if (!sender.hasPermission("leqg.admin")) {
            plugin.msg().send(sender, "<red>Réservé aux admins.");
            return;
        }
        if (nom != null) {
            // jamais Bukkit.getOfflinePlayer(nom) : pour un pseudo inconnu, il interroge Mojang et fige le serveur
            Player en = Bukkit.getPlayerExact(nom);
            OfflinePlayer o = en != null ? en : Bukkit.getOfflinePlayerIfCached(nom);
            plugin.msg().send(sender, "<gray>Nouveautés de <white><n></white> : <e>", Msg.p("n", nom),
                    Msg.p("e", o == null ? "joueur inconnu" : etatJoueur(o.getUniqueId())));
            return;
        }
        boolean notes = PatchNotes.de(catalogue, courante) != null;
        List<PatchNotes.Notes> reste = PatchNotes.aAnnoncer(catalogue, courante, memoire.annoncees());
        plugin.msg().send(sender, "<gray>Version <white><v></white> : notes <n>. Discord : <d>. À annoncer : <r>.",
                Msg.p("v", courante), Msg.p("n", notes ? "présentes" : "ABSENTES de patchnotes.yml"),
                Msg.p("d", EvenementsServeur.branche() ? "allumé" : "éteint"),
                Msg.p("r", reste.isEmpty() ? "rien" : String.join(", ", reste.stream().map(PatchNotes.Notes::version).toList())));
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.msg().send(sender, "<gray>  <white><n></white> : <e>", Msg.p("n", p.getName()),
                    Msg.p("e", etatJoueur(p.getUniqueId())));
        }
    }

    private String etatJoueur(UUID id) {
        if (ouverts.containsKey(id)) {
            return "écran ouvert";
        }
        if (enAttente.containsKey(id)) {
            return "en attente";
        }
        String v = memoire.dernierVu(id);
        return v == null ? "rien vu" : "vu " + v;
    }
}
