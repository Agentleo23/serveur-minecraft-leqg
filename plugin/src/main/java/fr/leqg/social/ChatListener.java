package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Écouteurs du module chat. */
final class ChatListener implements Listener {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final LeqgPlugin plugin;
    private final ChatModule module;

    ChatListener(LeqgPlugin plugin, ChatModule module) {
        this.plugin = plugin;
        this.module = module;
    }

    // ════════════════════════════════════════════════════════════
    //  Chat (thread asynchrone : AUCUNE API Bukkit non thread-safe ici)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        ChatSettings s = module.settings();
        if (s == null) {
            return;
        }
        Player sender = event.getPlayer();
        UUID id = sender.getUniqueId();
        String name = sender.getName();

        // 1) joueur muet : rien ne part
        if (plugin.mutes().isMuted(id)) {
            event.setCancelled(true);
            module.runSync(() -> module.tellMuted(id));
            return;
        }

        // 2) global (« !message ») ou proximité
        String original = PLAIN.serialize(event.message());
        ChatInput input = ChatInput.parse(original, s.proximity().globalPrefix(), s.proximity().enabled());
        boolean global = input.global();
        ChatSnapshot.PlayerSnap me = module.snapshot().get(id);
        // mini-jeu (Loup-Garou en rond) : dans un salon (les loups la nuit, les morts…), on n'écrit qu'à son salon
        if (me != null && plugin.sallesJeu().salle(id, me.world()) != null) {
            event.setCancelled(true);
            module.runSync(() -> {
                if (!plugin.sallesJeu().ecrire(sender, original)) {
                    plugin.msg().send(sender, "<gray>Tu ne peux pas écrire en ce moment.");
                }
            });
            return;
        }
        if (me != null && me.meute() && original.startsWith(CalqueJeu.PREFIXE_MEUTE)
                && original.length() > CalqueJeu.PREFIXE_MEUTE.length()) {
            // Loup-Garou : « #message » d'un loup vivant ne va qu'à la meute (ni proximité, ni journal avant la fin)
            event.setCancelled(true);
            String texte = original.substring(CalqueJeu.PREFIXE_MEUTE.length());
            module.runSync(() -> plugin.calqueJeu().ecrireMeute(sender, texte));
            return;
        }
        if (global && me != null && me.joue() && !me.parti()) {
            // Loup-Garou (§ 7.4) : pas de message à tout le serveur pendant la partie (un parti a retrouvé sa survie :
            // son message global va à tous, sauf aux vivants de la partie)
            event.setCancelled(true);
            String prefix = s.proximity().globalPrefix();
            module.runSync(() -> module.refusJeu(sender, prefix.isEmpty() ? "message à tout le serveur" : "« " + prefix + " »"));
            return;
        }

        // 3) filtre d'insultes
        String filtered = module.applyFilter(id, name, input.text(), global ? "global" : "proche");
        if (filtered == null) {
            event.setCancelled(true);
            return;
        }
        if (!filtered.equals(original)) {
            event.message(Component.text(filtered));
        }

        // 4) destinataires d'après l'instantané des positions
        ProximityRouter.Routing routing = ProximityRouter.route(module.snapshot(), id, s.proximity().radius(), global,
                plugin.spy()::shouldHear);
        ProximityRenderer renderer = new ProximityRenderer(s, routing, name);
        // 5) envoi. Chat signé (production : online-mode + enforce-secure-profile) : Paper envoie à chaque lecteur
        // le message SIGNÉ d'origine, notre ligne n'en étant que l'habillage. Si le texte livré diffère de ce que
        // le joueur a tapé (censure, « ! » retiré), le jeu montrerait l'original (marque « Message modifié par le
        // serveur », option « Tchat sécurisé ») : on envoie alors nous-mêmes la ligne finale, en messages du serveur.
        boolean serverLine = !ChatInput.canStaySigned(event.signedMessage().message(), filtered);
        if (serverLine) {
            deliverManually(event, sender, renderer, routing);
        } else {
            try {
                event.viewers().removeIf(a -> a instanceof Player p && !routing.receives(p.getUniqueId()));
                event.renderer(renderer);
            } catch (UnsupportedOperationException e) {
                // Ensemble de destinataires non modifiable (autre plugin) : on envoie nous-mêmes.
                deliverManually(event, sender, renderer, routing);
            }
        }

        // stats du QG : le nombre de messages, jamais leur contenu
        fr.leqg.core.stats.Compteurs.ajouter(id, global ? "chat.global" : "chat.messages", 1);
        if (!global && routing.hearers() == 0) {
            module.nobodyHears(id);
        }
        plugin.debug().log("chat", () -> name + (global ? " [global]" : " [proche]") + " → "
                + TextUtil.count(routing.hearers(), "lecteur", "lecteurs") + ", " + routing.spies() + " en écoute" + (serverLine ? " (ligne du serveur)" : ""));
    }

    /**
     * Annule l'événement (le message signé ne part pas) et envoie à chaque destinataire sa ligne rendue, en
     * message du serveur : joueurs à portée, admins en écoute (« 👂 [Écoute] ») et console (journal du serveur).
     * Thread du chat : seulement l'envoi de messages (thread-safe sur Paper), ni monde ni entité.
     */
    private void deliverManually(AsyncChatEvent event, Player sender, ProximityRenderer renderer,
                                 ProximityRouter.Routing routing) {
        List<Audience> targets = new ArrayList<>();
        for (Audience a : event.viewers()) {
            if (!(a instanceof Player p) || routing.receives(p.getUniqueId())) {
                targets.add(a);
            }
        }
        Component display = Component.text(sender.getName());
        Component message = event.message();
        event.setCancelled(true);
        for (Audience a : targets) {
            a.sendMessage(renderer.render(sender, display, message, a));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Messages privés vanilla (/msg, /tell, /w, /teammsg, /me)
    // ════════════════════════════════════════════════════════════

    /** Muet → bloqué ; filtre → censure (ou blocage). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPrivateCommand(PlayerCommandPreprocessEvent event) {
        ChatSettings s = module.settings();
        if (s == null) {
            return;
        }
        PrivateCommand pc = PrivateCommand.parse(event.getMessage(), s.commands().direct(), s.commands().team(),
                s.commands().pub());
        if (pc == null) {
            return;
        }
        Player p = event.getPlayer();
        if (plugin.mutes().isMuted(p.getUniqueId())) {
            event.setCancelled(true);
            module.tellMuted(p.getUniqueId());
            return;
        }
        // Loup-Garou en rond (mini-jeu) : pas de message privé depuis la partie, ni vers un joueur de la partie
        SallesJeu sallesJeu = plugin.sallesJeu();
        Player viseJeu = pc.target() == null || pc.target().startsWith("@") ? null
                : org.bukkit.Bukkit.getPlayerExact(pc.target());
        SallesJeu.Salle salleVisee = viseJeu == null ? null
                : sallesJeu.salle(viseJeu.getUniqueId(), viseJeu.getWorld().getName());
        if (pc.target() != null && pc.target().startsWith("@")) {
            // un sélecteur (/msg @a…, réservé aux ops) : refusé dès qu'il peut toucher un joueur de la partie
            for (Player o : org.bukkit.Bukkit.getOnlinePlayers()) {
                SallesJeu.Salle so = sallesJeu.salle(o.getUniqueId(), o.getWorld().getName());
                if (so != null) {
                    salleVisee = so;
                    break;
                }
            }
        }
        SallesJeu.Salle maSalle = sallesJeu.salle(p.getUniqueId(), p.getWorld().getName());
        if (maSalle != null || salleVisee != null) {
            event.setCancelled(true);
            module.refusSalle(p, "/" + pc.label(), (maSalle != null ? maSalle : salleVisee).nom());
            return;
        }
        // Loup-Garou (§ 7.4) : pas de message à distance pour un participant, ni vers lui
        // (un parti, qui a retrouvé sa survie, écrit à ceux qui ne jouent pas : CalqueJeu.messagePrivePermis)
        CalqueJeu calque = plugin.calqueJeu();
        CalqueJeu.Statut moi = calque.statut(p.getUniqueId());
        if (!moi.libre() || (moi != CalqueJeu.Statut.AUCUN && pc.type() != PrivateCommand.Type.DIRECT)) {
            event.setCancelled(true);
            module.refusJeu(p, "/" + pc.label());
            return;
        }
        if (pc.type() == PrivateCommand.Type.DIRECT && pc.target() != null) {
            Player cible = pc.target().startsWith("@") ? null : org.bukkit.Bukkit.getPlayerExact(pc.target());
            boolean refus = cible != null && !CalqueJeu.messagePrivePermis(moi, calque.statut(cible.getUniqueId()));
            if (pc.target().startsWith("@")) {
                for (Player o : org.bukkit.Bukkit.getOnlinePlayers()) {
                    if (!CalqueJeu.messagePrivePermis(moi, calque.statut(o.getUniqueId()))) {
                        refus = true;
                        break;
                    }
                }
            }
            if (refus) {
                event.setCancelled(true);
                module.refusMessageVivant(p, cible == null ? "Un joueur visé" : cible.getName());
                return;
            }
        }
        if (s.filter().privateMessages()) {
            String filtered = module.applyFilter(p.getUniqueId(), p.getName(), pc.message(), "/" + pc.label());
            if (filtered == null) {
                event.setCancelled(true);
            } else if (!filtered.equals(pc.message())) {
                // Sans risque pour la signature du chat : Paper collecte les arguments signés de la commande
                // d'origine avant de relire la commande modifiée (le message part alors non signé).
                event.setMessage(pc.withMessage(event.getMessage(), filtered));
            }
        }
    }

    /** Copie aux admins en écoute — lecture seule, après tous les autres plugins. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrivateCommandMonitor(PlayerCommandPreprocessEvent event) {
        ChatSettings s = module.settings();
        if (s == null) {
            return;
        }
        PrivateCommand pc = PrivateCommand.parse(event.getMessage(), s.commands().direct(), s.commands().team(),
                s.commands().pub());
        if (pc != null) {
            // stats du QG : le nombre de messages privés envoyés, jamais leur contenu ni leur destinataire
            // (/me est public : ce n'est pas un message privé)
            if (pc.type() != PrivateCommand.Type.PUBLIC) {
                fr.leqg.core.stats.Compteurs.ajouter(event.getPlayer().getUniqueId(), "chat.prives", 1);
            }
            if (!plugin.spy().spies().isEmpty()) {
                module.copyPrivateToSpies(event.getPlayer(), pc);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Textes écrits hors du chat : panneaux, enclume, livres (censurés, jamais bloqués)
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSign(SignChangeEvent event) {
        List<Component> lines = event.lines();
        for (int i = 0; i < lines.size(); i++) {
            String plain = PLAIN.serialize(lines.get(i));
            String censored = module.censorWritten(event.getPlayer(), plain, "panneau", true);
            if (censored != null && !censored.equals(plain)) {
                event.line(i, Component.text(censored));
            }
        }
    }

    /** Renommage à l'enclume : l'aperçu du résultat porte déjà le nom censuré. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent event) {
        ItemStack result = event.getResult();
        String rename = event.getView().getRenameText();
        if (result == null || result.isEmpty() || rename == null || rename.isBlank()
                || !(event.getView().getPlayer() instanceof Player p)) {
            return;
        }
        String censored = module.censorWritten(p, rename, "enclume", false);
        if (censored != null && !censored.equals(rename)) {
            ItemStack fixed = result.clone();
            fixed.editMeta(m -> m.customName(Component.text(censored)));
            event.setResult(fixed);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBook(PlayerEditBookEvent event) {
        BookMeta meta = event.getNewBookMeta();
        boolean changed = false;
        if (meta.hasTitle() && meta.title() != null) {
            String title = PLAIN.serialize(meta.title());
            String censored = module.censorWritten(event.getPlayer(), title, "titre de livre", true);
            if (censored != null && !censored.equals(title)) {
                meta.title(Component.text(censored));
                changed = true;
            }
        }
        List<Component> pages = new ArrayList<>(meta.pages());
        for (int i = 0; i < pages.size(); i++) {
            String plain = PLAIN.serialize(pages.get(i));
            String censored = module.censorWritten(event.getPlayer(), plain, "livre", !changed);
            if (censored != null && !censored.equals(plain)) {
                pages.set(i, Component.text(censored));
                changed = true;
            }
        }
        if (changed) {
            meta.pages(pages);
            event.setNewBookMeta(meta);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Connexion / déconnexion
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        module.refreshSnapshot(null); // pour qu'il lise le chat dès son premier tick
        ChatSettings s = module.settings();
        if (s == null) {
            return;
        }
        if (s.join().enabled()) {
            String template = p.hasPlayedBefore() ? s.join().join() : s.join().firstJoin();
            if (template == null || template.isBlank()) {
                template = s.join().join();
            }
            event.joinMessage(template == null || template.isBlank() ? null
                    : Msg.mm(template, Msg.p("joueur", p.getName())));
        }
        module.scheduleTransparency(p);
        if (plugin.mutes().isMuted(p.getUniqueId())) {
            module.runLater(() -> module.tellMuted(p.getUniqueId()), Math.max(2, s.transparency().delayTicks() + 1));
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        ChatSettings s = module.settings();
        if (s != null && s.join().enabled()) {
            String template = s.join().quit();
            event.quitMessage(template == null || template.isBlank() ? null
                    : Msg.mm(template, Msg.p("joueur", p.getName())));
        }
        module.onQuit(p);
    }
}
