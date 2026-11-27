package fr.leqg.social;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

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
        String text = original;
        boolean global = !s.proximity().enabled();
        String prefix = s.proximity().globalPrefix();
        if (!prefix.isEmpty() && text.startsWith(prefix)) {
            String rest = text.substring(prefix.length()).strip();
            if (!rest.isEmpty()) { // « ! » tout seul reste un message normal
                global = true;
                text = rest;
            }
        }

        // 3) filtre d'insultes
        String filtered = module.applyFilter(id, name, text, global ? "global" : "proche");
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
        try {
            event.viewers().removeIf(a -> a instanceof Player p && !routing.receives(p.getUniqueId()));
            event.renderer(renderer);
        } catch (UnsupportedOperationException e) {
            // Ensemble de destinataires non modifiable (autre plugin) : on envoie nous-mêmes.
            deliverManually(event, sender, renderer, routing);
        }

        if (!global && routing.hearers() == 0) {
            module.nobodyHears(id);
        }
        final boolean g = global;
        plugin.debug().log("chat", () -> name + (g ? " [global]" : " [proche]") + " → " + routing.hearers()
                + " lecteur(s), " + routing.spies() + " en écoute");
    }

    /** Repli : annule l'événement et envoie le rendu à chaque destinataire (envoi de messages = thread-safe). */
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
        if (s == null || plugin.spy().spies().isEmpty()) {
            return;
        }
        PrivateCommand pc = PrivateCommand.parse(event.getMessage(), s.commands().direct(), s.commands().team(),
                s.commands().pub());
        if (pc != null) {
            module.copyPrivateToSpies(event.getPlayer(), pc);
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
