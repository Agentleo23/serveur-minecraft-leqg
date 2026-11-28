package fr.leqg.monde.pnj;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.monde.MondeModule;
import fr.leqg.monde.Texts;
import fr.leqg.monde.util.ChapterLines;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Les conversations avec les Gardiens, dans le chat : répliques espacées d'un petit délai, options
 * cliquables ({@link ClickEvent#callback}) « Parler », « Quête », « Histoire »… et réactions des
 * Gardiens aux grands moments (nouveau chapitre, victoire).
 */
public final class DialogueService {

    private final LeqgPlugin plugin;
    private final MondeModule module;
    private NpcConfig config;
    private Texts texts;
    private final Random rnd = new Random();

    /** Conversation en cours par joueur (une nouvelle conversation remplace l'ancienne). */
    private final Map<UUID, BukkitTask> running = new HashMap<>();
    /** Dernière conversation tirée (par joueur et par « joueur:pnj:rubrique »), pour éviter les répétitions. */
    private final Map<String, Integer> lastPick = new HashMap<>();
    /** Avancement de l'« Histoire » de chaque Gardien, par joueur. */
    private final Map<String, Integer> storyPos = new HashMap<>();
    /** Grand moment en cours (chapitre, victoire) : les réactions d'un moment dépassé se taisent. */
    private int moment;

    public DialogueService(LeqgPlugin plugin, MondeModule module, NpcConfig config, Texts texts) {
        this.plugin = plugin;
        this.module = module;
        this.config = config;
        this.texts = texts;
    }

    public void setConfig(NpcConfig config, Texts texts) {
        this.config = config;
        this.texts = texts;
    }

    // ════════════════════════════════════════════════════════════
    //  Entrée : clic droit sur un Gardien
    // ════════════════════════════════════════════════════════════

    public void onClick(Player p, String id, boolean sneaking) {
        if (NpcConfig.MARCHAND.equals(id)) {
            // Orvin : la boutique s'ouvre tout de suite, la conversation attend dans le chat
            module.merchant().openShop(p);
            greet(p, id);
            return;
        }
        if (sneaking && module.quests().hasDelivery(id)) {
            module.quests().deliver(p, id); // raccourci : accroupi + clic droit = remettre les objets
            return;
        }
        greet(p, id);
    }

    /** Salutation + options. */
    public void greet(Player p, String id) {
        cancel(p.getUniqueId());
        NpcConfig.NpcDef def = config.npc(id);
        String text = pickLine(p, id, "salut", def == null ? ChapterLines.EMPTY : def.greetings(),
                "Bonjour, <joueur>.");
        p.sendMessage(line(id, text, resolvers(p)));
        playVoice(p, id);
        sendOptions(p, id);
    }

    /** Ligne d'options cliquables adaptées au Gardien. */
    public void sendOptions(Player p, String id) {
        List<Component> opts = new ArrayList<>();
        if (NpcConfig.MARCHAND.equals(id)) {
            opts.add(option("echanger", NamedTextColor.GREEN, pl -> module.merchant().openShop(pl)));
        }
        opts.add(option("parler", NamedTextColor.AQUA, pl -> talk(pl, id)));
        if (module.quests().isGiver(id)) {
            opts.add(option("quete", NamedTextColor.GOLD, pl -> module.quests().present(pl, id)));
        }
        opts.add(option("histoire", NamedTextColor.LIGHT_PURPLE, pl -> story(pl, id)));
        if (NpcConfig.ORACLE.equals(id)) {
            opts.add(option("indice", NamedTextColor.YELLOW, pl -> hint(pl, id)));
            opts.add(option("pages", NamedTextColor.WHITE, pl -> module.chests().openPagesBook(pl, id)));
        }
        Component line = Component.text("  ➥ ", NamedTextColor.DARK_GRAY);
        for (int i = 0; i < opts.size(); i++) {
            if (i > 0) {
                line = line.append(Component.text(" "));
            }
            line = line.append(opts.get(i));
        }
        p.sendMessage(line);
    }

    /** Un bouton cliquable « [Libellé] ». */
    public Component option(String key, TextColor color, Consumer<Player> action) {
        String label = texts.get("reglages.options." + key, key);
        String hover = texts.get("reglages.options-survol." + key, "");
        Component c = Component.text("[" + label + "]", color, TextDecoration.BOLD)
                .clickEvent(callback(action));
        if (!hover.isBlank()) {
            c = c.hoverEvent(HoverEvent.showText(Msg.mm(hover)));
        }
        return c;
    }

    /** Clic de chat → action (une fois le joueur revérifié). Valable quelques minutes. */
    public ClickEvent<?> callback(Consumer<Player> action) {
        return ClickEvent.callback(aud -> {
            if (aud instanceof Player pl && pl.isOnline()) {
                try {
                    action.accept(pl);
                } catch (RuntimeException ex) {
                    plugin.debug().problem("monde", "Option de dialogue en échec : " + ex);
                }
            }
        }, b -> b.uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofMinutes(config.optionMinutes())));
    }

    // ════════════════════════════════════════════════════════════
    //  Rubriques
    // ════════════════════════════════════════════════════════════

    public void talk(Player p, String id) {
        NpcConfig.NpcDef def = config.npc(id);
        List<String> conv = pickConversation(p, id, "parler", def == null ? ChapterLines.EMPTY : def.talk());
        if (conv.isEmpty()) {
            conv = List.of(texts.get("textes.rien-a-dire", "…"));
        }
        say(p, id, conv, () -> sendOptions(p, id));
    }

    public void story(Player p, String id) {
        NpcConfig.NpcDef def = config.npc(id);
        if (def == null) {
            return;
        }
        int chapter = plugin.state().getChapter();
        boolean victory = plugin.state().isVictory();
        // Elya raconte le chapitre en cours (après la victoire : la fin de l'histoire) ; les autres racontent leur
        // propre histoire, partie par partie
        List<List<String>> parts = NpcConfig.ORACLE.equals(id) ? def.story().chapterOnly(chapter, victory)
                : def.story().pool(chapter, victory);
        if (parts.isEmpty()) {
            parts = def.story().pool(chapter, victory);
        }
        if (parts.isEmpty()) {
            say(p, id, List.of(texts.get("textes.rien-a-dire", "…")), () -> sendOptions(p, id));
            return;
        }
        String key = p.getUniqueId() + ":" + id + ":" + (victory ? "victoire" : NpcConfig.ORACLE.equals(id) ? chapter : 0);
        int pos = storyPos.getOrDefault(key, 0);
        if (pos >= parts.size()) {
            pos = 0;
        }
        storyPos.put(key, pos + 1);
        List<String> lines = new ArrayList<>(parts.get(pos));
        boolean more = pos + 1 < parts.size();
        say(p, id, lines, () -> {
            if (more) {
                p.sendMessage(Msg.mm(texts.get("textes.histoire-suite", "<dark_gray><italic>(À suivre… clique encore sur « Histoire ».)")));
            }
            sendOptions(p, id);
        });
    }

    public void hint(Player p, String id) {
        NpcConfig.NpcDef def = config.npc(id);
        List<String> conv = pickConversation(p, id, "indice", def == null ? ChapterLines.EMPTY : def.hints());
        if (conv.isEmpty()) {
            conv = List.of(texts.get("textes.pas-d-indice", "Je n'ai rien de plus à te souffler pour l'instant."));
        }
        say(p, id, conv, () -> sendOptions(p, id));
    }

    /** Le Gardien est frappé : il réagit (avec humour). */
    public void onHit(Player p, String id) {
        NpcConfig.NpcDef def = config.npc(id);
        if (def == null) {
            return;
        }
        String text = pickLine(p, id, "coup", def.hitLines(), null);
        if (text != null) {
            p.sendMessage(line(id, text, resolvers(p)));
        }
    }

    /** Réplique « pas de quête pour l'instant » du Gardien. */
    public void noQuest(Player p, String id) {
        NpcConfig.NpcDef def = config.npc(id);
        String text = pickLine(p, id, "sans-quete", def == null ? ChapterLines.EMPTY : def.noQuest(),
                texts.get("textes.sans-quete", "Je n'ai rien à te demander pour le moment."));
        say(p, id, List.of(text), () -> sendOptions(p, id));
    }

    // ════════════════════════════════════════════════════════════
    //  Répliques
    // ════════════════════════════════════════════════════════════

    /** Envoie des répliques une à une (petit délai), puis exécute {@code after}. Remplace la conversation en cours. */
    public void say(Player p, String id, List<String> lines, @Nullable Runnable after) {
        UUID u = p.getUniqueId();
        cancel(u);
        if (lines.isEmpty()) {
            if (after != null) {
                after.run();
            }
            return;
        }
        TagResolver r = resolvers(p);
        List<String> copy = List.copyOf(lines);
        boolean resetAtStart = plugin.state().isResetPending();
        boolean victoryAtStart = plugin.state().isVictory();
        BukkitRunnable runnable = new BukkitRunnable() {
            private int i;

            @Override
            public void run() {
                Player pl = Bukkit.getPlayer(u);
                // « leqg reset confirmer » ou la victoire pendant la conversation : la suite parlerait de l'ancienne
                // partie (ou d'une Brume qui n'est plus là) ; elle s'arrête là, sans les options
                if (pl == null || !conversationGoesOn(resetAtStart, plugin.state().isResetPending(), victoryAtStart,
                        plugin.state().isVictory())) {
                    cancel();
                    running.remove(u);
                    return;
                }
                if (i < copy.size()) {
                    pl.sendMessage(line(id, copy.get(i), r));
                    if (i == 0) {
                        playVoice(pl, id);
                    }
                    i++;
                    return;
                }
                cancel();
                running.remove(u);
                if (after != null) {
                    after.run();
                }
            }
        };
        running.put(u, runnable.runTaskTimer(plugin, 0L, config.lineDelayTicks()));
    }

    /**
     * Une conversation commencée avec un Gardien continue-t-elle ? Oui, sauf si « leqg reset confirmer » ou la
     * victoire est arrivé depuis son début (SPEC §3). Une conversation commencée pendant la remise à zéro, ou après
     * la victoire, va au bout. Logique pure, testée.
     */
    public static boolean conversationGoesOn(boolean resetAtStart, boolean resetNow, boolean victoryAtStart,
                                             boolean victoryNow) {
        return (resetAtStart || !resetNow) && (victoryAtStart || !victoryNow);
    }

    /** Réplique formatée : « Nom » + texte (couleur du Gardien). */
    public Component line(@Nullable String id, String text, TagResolver resolver) {
        if (id == null) {
            return Msg.mm(text, resolver);
        }
        NpcConfig.NpcDef def = config.npc(id);
        TextColor tc = def == null ? null : TextColor.fromHexString(def.textColor());
        Component body = Msg.mm(text, resolver).colorIfAbsent(tc == null ? NamedTextColor.WHITE : tc);
        return Component.empty()
                .append(module.npcs().nameComponent(id).decorate(TextDecoration.BOLD))
                .append(Component.text(" » ", NamedTextColor.DARK_GRAY))
                .append(body);
    }

    /** Réplique diffusée à tout le serveur (et à la console). */
    public void broadcastLine(@Nullable String id, String text, TagResolver... extra) {
        TagResolver r = TagResolver.resolver(resolvers(null), TagResolver.resolver(extra));
        Bukkit.getServer().sendMessage(line(id, text, r));
    }

    /** Remplacements disponibles dans toutes les répliques. */
    public TagResolver resolvers(@Nullable Player p) {
        int ch = plugin.state().getChapter();
        String chapterName = plugin.progression() != null ? plugin.progression().chapterName(ch) : "Chapitre " + ch;
        return TagResolver.resolver(
                Msg.p("joueur", p == null ? texts.get("textes.les-eveilles", "les Éveillés") : p.getName()),
                Msg.p("chapitre", chapterName),
                Msg.p("numero-chapitre", ch),
                Msg.p("lueurs", plugin.state().getLueurs()),
                Msg.p("pages", module.chests() == null ? 0 : module.chests().pagesFound()),
                Msg.p("pages-total", module.chests() == null ? 10 : module.chests().pagesTotal()));
    }

    private void playVoice(Player p, String id) {
        NpcConfig.NpcDef def = config.npc(id);
        if (def == null || def.sound() == null || def.sound().isBlank()) {
            return;
        }
        try {
            p.playSound(Sound.sound(Key.key(def.sound().trim()), Sound.Source.NEUTRAL, 0.6f, 1f));
        } catch (InvalidKeyException ex) {
            plugin.debug().problem("monde", "pnj.yml (" + id + ") : son invalide « " + def.sound() + " »");
        }
    }

    /** Une réplique seule (au hasard, sans répéter la précédente). */
    private @Nullable String pickLine(Player p, String id, String rubric, ChapterLines lines, @Nullable String fallback) {
        List<String> conv = pickConversation(p, id, rubric, lines);
        return conv.isEmpty() ? fallback : conv.get(0);
    }

    /** Une conversation au hasard dans le chapitre courant, différente de la dernière tirée pour ce joueur. */
    private List<String> pickConversation(Player p, String id, String rubric, ChapterLines lines) {
        // après la victoire, les répliques « victoire » de la rubrique (la Brume n'est plus là)
        List<List<String>> pool = lines.pool(plugin.state().getChapter(), plugin.state().isVictory());
        if (pool.isEmpty()) {
            return List.of();
        }
        String key = p.getUniqueId() + ":" + id + ":" + rubric;
        int last = lastPick.getOrDefault(key, -1);
        int idx = rnd.nextInt(pool.size());
        if (pool.size() > 1 && idx == last) {
            idx = (idx + 1 + rnd.nextInt(pool.size() - 1)) % pool.size();
        }
        lastPick.put(key, idx);
        return pool.get(idx);
    }

    // ════════════════════════════════════════════════════════════
    //  Réactions aux grands moments
    // ════════════════════════════════════════════════════════════

    /**
     * Nouveau grand moment (chapitre, victoire) : les réactions encore prévues pour le précédent sont abandonnées.
     *
     * @return le numéro du moment, à tester avec {@link #isMoment(int)} avant chaque réplique différée
     */
    public int beginMoment() {
        return ++moment;
    }

    /** true si aucun autre grand moment n'a commencé depuis {@code id}. */
    public boolean isMoment(int id) {
        return moment == id;
    }

    /** Intervalle entre deux réactions de Gardiens (ticks). */
    public long reactionStep() {
        return Math.max(20, config.lineDelayTicks() * 2L);
    }

    /**
     * Programme des réactions diffusées à tous, une toutes les {@link #reactionStep()} ticks à partir de
     * {@code start}. Chaque réplique n'est dite que si {@code still} est encore vrai à ce moment-là.
     *
     * @return le moment (ticks depuis maintenant) où la suite peut parler
     */
    public long scheduleReactions(List<NpcConfig.Reaction> reactions, long start, BooleanSupplier still) {
        long delay = Math.max(1, start);
        for (NpcConfig.Reaction r : reactions) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (still.getAsBoolean()) {
                    broadcastLine(r.npc(), r.text());
                }
            }, delay);
            delay += reactionStep();
        }
        return delay;
    }

    // ════════════════════════════════════════════════════════════
    //  Nettoyage
    // ════════════════════════════════════════════════════════════

    public void cancel(UUID player) {
        BukkitTask t = running.remove(player);
        if (t != null) {
            t.cancel();
        }
    }

    public void forget(UUID player) {
        cancel(player);
        String prefix = player + ":";
        lastPick.keySet().removeIf(k -> k.startsWith(prefix));
        storyPos.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public void cancelAll() {
        for (BukkitTask t : running.values()) {
            t.cancel();
        }
        running.clear();
    }
}
