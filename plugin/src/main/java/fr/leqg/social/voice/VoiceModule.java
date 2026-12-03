package fr.leqg.social.voice;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Keys;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.MuteService;
import fr.leqg.core.TextUtil;
import fr.leqg.social.voice.Frequencies.FrequencySet;
import fr.leqg.social.voice.VoiceSnapshot.PlayerVoiceState;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

/**
 * Module "voice" : intégration Simple Voice Chat — talkie-walkie, écoute admin, mute vocal.
 *
 * <p>IMPORTANT : cette classe ne référence AUCUNE classe de l'API Simple Voice Chat (de.maxhenkel.*) dans
 * ses champs/signatures : elle est chargée même si le plugin "voicechat" est absent. Le code SVC vit dans
 * {@code fr.leqg.social.voice.svc}, chargé seulement si SVC est présent (via {@link VoiceBackend}).</p>
 *
 * <p>Fils d'exécution :</p>
 * <ul>
 *   <li>thread principal : instantané des joueurs (tous les 4 ticks), objets, menus, commandes, bips ;</li>
 *   <li>thread réseau de SVC : chaque paquet micro (routage, effet radio, envois) — il ne lit que
 *       l'instantané immuable et des structures thread-safe ({@link VoiceContext}).</li>
 * </ul>
 * Voir docs/dev/SPEC.md §9.
 */
public final class VoiceModule implements Module {

    /** Fenêtre de {@link #currentSpeakers()}. */
    private static final long SPEAKER_WINDOW_MS = 500;
    /** Anti-rebond des clics droits (un clic peut produire deux événements). */
    private static final long DEBOUNCE_MS = 250;
    /** Retour d'une action radio (allumé, canal...) : la barre d'action reste réservée 2,5 s face à l'indicateur d'écoute. */
    private static final long RADIO_HOLD_MS = 2500;

    /** Son vanilla joué en allumant / éteignant le poste. */
    private static final Key TOGGLE_SOUND = Key.key("minecraft:block.lever.click");
    private static final Key MENU_SOUND = Key.key("minecraft:ui.button.click");

    private final LeqgPlugin plugin;
    private final VoiceContext ctx;
    private RadioItems items;
    /** Le pack de ressources LEQG (talkie-walkie en 3D) proposé à la connexion : config.yml, pack-de-ressources. */
    private ResourcePackOffer packOffer;
    private volatile VoiceBackend backend = VoiceBackend.NONE;
    private RadioListener listener;
    private BukkitTask pump;
    private long pumpRuns;
    private NamespacedKey recipeKey;
    private boolean recipeRegistered;
    /** Ce dont dépend la recette posée par ce module (null : aucune posée encore). Voir {@link RecipeSpec}. */
    private RecipeSpec appliedRecipe;
    /**
     * La recette vraiment posée, en français (celle de voix.yml, ou celle par défaut si un ingrédient y est inconnu) :
     * « un bâton au-dessus d'une planche de n'importe quel bois » ; "" si aucune n'est posée. Voir {@link RecipeText}.
     */
    private String recipeText = "";
    /** La recette posée tient dans la grille 2 × 2 de l'inventaire (sinon : établi seulement). */
    private boolean recipeInInventory;
    private List<String> configWarnings = List.of();
    private Material radioMaterial = Material.ECHO_SHARD;

    private List<Cue> openCues = List.of();
    private List<Cue> closeCues = List.of();
    private List<Cue> senderCues = List.of();
    private List<Cue> senderEndCues = List.of();

    /** Heure de connexion (lue par {@link #hasVoiceMod}, qui peut être appelé hors du thread principal). */
    private final Map<UUID, Long> joinedAt = new ConcurrentHashMap<>();
    // thread principal uniquement
    private final Map<UUID, Long> modCheckDue = new HashMap<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();

    /** Un son prêt à jouer. */
    private record Cue(Sound sound, int delayTicks) {
    }

    public VoiceModule(LeqgPlugin plugin) {
        this.plugin = plugin;
        this.ctx = new VoiceContext(plugin);
    }

    @Override
    public String id() {
        return "voice";
    }

    // ════════════════════════════════════════════════════════════
    //  Cycle de vie
    // ════════════════════════════════════════════════════════════

    @Override
    public void enable() {
        items = new RadioItems();
        packOffer = new ResourcePackOffer(this);
        packOffer.reload();
        recipeKey = Keys.of("talkie_walkie");
        loadConfig();
        ctx.setActive(true);

        listener = new RadioListener(this);
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        applyRecipe();
        plugin.registerCommand("radio", "Talkie-walkie : allumer, éteindre, changer de fréquence",
                List.of("talkie"), new RadioCommand(this));
        plugin.adminCommand().register(new VoiceAdminCommand(this));

        hookVoiceChat();
        rebuildSnapshot();
        pump = Bukkit.getScheduler().runTaskTimer(plugin, this::pump, 2L, 2L);
        for (Player p : Bukkit.getOnlinePlayers()) {
            onJoin(p); // cas d'un rechargement à chaud
        }
    }

    /** Branche l'extension Simple Voice Chat si le plugin est là (sinon : tout reste muet, sans erreur). */
    private void hookVoiceChat() {
        Plugin vc = Bukkit.getPluginManager().getPlugin("voicechat");
        if (vc == null || !vc.isEnabled()) {
            plugin.getLogger().info("Simple Voice Chat absent : radio et écoute vocale désactivées"
                    + " (le talkie-walkie existe quand même, mais il reste muet).");
            backend = VoiceBackend.NONE;
            return;
        }
        String version = vc.getPluginMeta().getVersion();
        try {
            // Seul point de contact avec le code SVC : la classe n'est chargée qu'ici.
            backend = fr.leqg.social.voice.svc.SvcBridge.register(ctx, version);
            plugin.getLogger().info("Extension vocale LEQG enregistrée auprès de Simple Voice Chat " + version
                    + " (talkie-walkie, écoute admin, mute vocal).");
        } catch (Throwable t) { // LinkageError si l'API SVC a changé, IllegalStateException si service absent
            backend = VoiceBackend.NONE;
            plugin.getLogger().log(Level.WARNING, "Impossible de brancher l'extension vocale sur Simple Voice Chat "
                    + version + " : radio et écoute vocale désactivées", t);
            plugin.debug().problem("voice", "Extension vocale non enregistrée : " + t.getClass().getSimpleName()
                    + ": " + t.getMessage());
        }
    }

    @Override
    public void disable() {
        ctx.setActive(false);
        if (pump != null) {
            pump.cancel();
            pump = null;
        }
        try {
            backend.shutdown();
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Arrêt de l'extension vocale", t);
        }
        backend = VoiceBackend.NONE;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof RadioMenu) {
                p.closeInventory();
            }
        }
        // À l'arrêt du serveur, la recette reste : elle n'est pas sauvegardée (rien à nettoyer), et la retirer ferait
        // relire à Paper, depuis le disque, les progrès des joueurs encore connectés juste avant qu'il ne les
        // sauvegarde (voir RecipeSpec) : ceux gagnés depuis la dernière sauvegarde automatique seraient perdus.
        if (!Bukkit.isStopping()) {
            unregisterRecipe(); // plugin arrêté à chaud (/reload…) ou démarrage raté
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        ctx.clearEvents();
        ctx.transmissions().clear();
        ctx.speakers().clear();
        ctx.setSnapshot(VoiceSnapshot.EMPTY);
        joinedAt.clear();
        modCheckDue.clear();
        lastClick.clear();
    }

    @Override
    public void reload() {
        packOffer.reload(); // config.yml (pack-de-ressources) : pour les prochaines connexions
        loadConfig();
        applyRecipe(); // seulement si la recette a changé dans voix.yml
        backend.configChanged();
        // les radios déjà distribuées adoptent la nouvelle apparence (préréglages, lueur...)
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean pack = packShown(p);
            PlayerInventory inv = p.getInventory();
            ItemStack[] contents = inv.getContents();
            for (int i = 0; i < contents.length; i++) {
                RadioState st = items.read(contents[i]);
                if (st != null) {
                    items.render(contents[i], st, config(), pack);
                    inv.setItem(i, contents[i]);
                }
            }
        }
    }

    /**
     * Met à jour l'apparence des talkie-walkies d'un joueur s'il le faut : modèle 3D d'un poste d'avant la 2.1.0,
     * lueur d'après son pack de ressources. Appelé à la connexion, à la réponse au pack, après un ramassage et à la
     * fermeture d'un coffre (un poste qui en sort). Ne renvoie que les cases qui changent.
     */
    void refreshRadios(Player p) {
        if (items == null || !p.isOnline()) {
            return;
        }
        boolean pack = packShown(p);
        VoiceConfig cfg = config();
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            RadioState st = items.read(contents[i]);
            if (st != null && items.needsRender(contents[i], st, cfg, pack)) {
                items.render(contents[i], st, cfg, pack);
                inv.setItem(i, contents[i]);
            }
        }
    }

    /** true si ce joueur a chargé le pack de ressources LEQG (talkie-walkie en 3D, sans lueur). */
    boolean packShown(Player p) {
        return packShown(p.getUniqueId());
    }

    boolean packShown(UUID player) {
        return packOffer != null && packOffer.isLoaded(player);
    }

    ResourcePackOffer packOffer() {
        return packOffer;
    }

    private void loadConfig() {
        List<String> warnings = new ArrayList<>();
        VoiceConfig cfg;
        try {
            YamlConfiguration yml = plugin.loadModuleConfig("voix.yml");
            cfg = VoiceConfig.load(yml, warnings::add);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "voix.yml illisible : valeurs par défaut utilisées", t);
            warnings.add("voix.yml illisible (" + t.getClass().getSimpleName() + ") : valeurs par défaut");
            cfg = VoiceConfig.defaults();
        }
        // matériaux vérifiés ici (Bukkit)
        radioMaterial = items.material(cfg, warnings::add);
        for (VoiceConfig.Preset p : cfg.presets()) {
            Material icon = Material.matchMaterial(p.icon());
            if (icon == null || !icon.isItem() || icon.isAir()) {
                warnings.add("radio.prereglages : icône « " + p.icon() + " » inconnue pour le canal " + p.frequency() + " → PAPER");
            }
        }
        if (cfg.recipeEnabled()) {
            String unknown = unknownIngredient(cfg.recipeShape(), cfg.recipeIngredients());
            if (unknown != null) {
                warnings.add(unknownIngredientText(unknown));
            }
        }
        for (String w : warnings) {
            plugin.getLogger().warning("[voix.yml] " + w);
        }
        configWarnings = List.copyOf(warnings);
        openCues = cues(cfg.openBeep());
        closeCues = cues(cfg.closeBeep());
        senderCues = cues(cfg.senderBeep());
        senderEndCues = cues(cfg.senderEndBeep());
        // les sons du talkie-walkie (sons/*.wav du jar), lus une fois : un fichier illisible est signalé ici
        if (cfg.radioClips().enabled()) {
            for (String problem : RadioClips.Library.shared().problems()) {
                plugin.getLogger().warning("Son de la radio " + problem + " : le grésillement calculé le remplace");
            }
        }
        ctx.setConfig(cfg);
    }

    private List<Cue> cues(List<SoundCue> list) {
        List<Cue> out = new ArrayList<>();
        for (SoundCue c : list) {
            try {
                out.add(new Cue(Sound.sound(Key.key(c.namespacedKey()), Sound.Source.PLAYER, c.volume(), c.pitch()),
                        c.delayTicks()));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[voix.yml] son invalide « " + c.key() + " » ignoré");
            }
        }
        return List.copyOf(out);
    }

    // ════════════════════════════════════════════════════════════
    //  Recette
    // ════════════════════════════════════════════════════════════

    /**
     * Pose la recette de voix.yml (au démarrage), ou la remplace au rechargement, mais SEULEMENT si ce dont elle dépend
     * a changé ({@link RecipeSpec}) ou si elle manque : chaque ajout ou retrait de recette relit les progrès des
     * joueurs connectés depuis le disque. Quand il faut vraiment la changer avec des joueurs connectés, ils sont
     * sauvegardés d'abord ({@link #savePlayersBeforeRecipeChange}).
     */
    private void applyRecipe() {
        VoiceConfig cfg = config();
        RecipeSpec wanted = RecipeSpec.of(cfg);
        boolean present = Bukkit.getRecipe(recipeKey) != null;
        if (wanted.equals(appliedRecipe) && present == wanted.enabled()) {
            recipeRegistered = present; // rien n'a changé : on ne touche pas aux recettes du serveur
            return;
        }
        if (present || wanted.enabled()) {
            savePlayersBeforeRecipeChange(); // une fois, pour le retrait et l'ajout qui suivent
        }
        removeRecipe();
        appliedRecipe = wanted;
        if (!cfg.recipeEnabled()) {
            resendRecipes();
            return;
        }
        List<String> shape = cfg.recipeShape();
        Map<Character, String> ingredients = cfg.recipeIngredients();
        if (unknownIngredient(shape, ingredients) != null) { // signalé par loadConfig (console et /leqg diag)
            shape = VoiceConfig.DEFAULT_SHAPE;
            ingredients = VoiceConfig.DEFAULT_INGREDIENTS;
        }
        ShapedRecipe recipe = buildRecipe(cfg, shape, ingredients);
        try {
            recipeRegistered = recipe != null && Bukkit.addRecipe(recipe);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Recette du talkie-walkie refusée par le serveur", e);
            recipeRegistered = false;
        }
        if (recipeRegistered) {
            recipeText = RecipeText.describe(shape, ingredients);
            recipeInInventory = RecipeText.fitsInventory(shape);
        }
        resendRecipes();
        if (recipeRegistered) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.discoverRecipe(recipeKey);
            }
        } else {
            plugin.debug().problem("voice", "La recette du talkie-walkie n'a pas pu être enregistrée");
        }
    }

    private @Nullable ShapedRecipe buildRecipe(VoiceConfig cfg, List<String> shape, Map<Character, String> ingredients) {
        ItemStack result = items.create(cfg, RadioState.off(cfg.defaultFrequency()), false, w -> {
        });
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, result);
        recipe.shape(shape.toArray(String[]::new));
        for (String row : shape) {
            for (char c : row.toCharArray()) {
                if (c == ' ') {
                    continue;
                }
                RecipeChoice choice = choice(ingredients.getOrDefault(c, ""));
                if (choice == null) {
                    return null;
                }
                recipe.setIngredient(c, choice);
            }
        }
        recipe.setCategory(CraftingBookCategory.EQUIPMENT);
        return recipe;
    }

    /**
     * Ingrédient d'une case : un objet ({@code STICK}), ou n'importe quel objet d'un tag ({@code #minecraft:planks} :
     * toutes les planches, lues dans les tags d'objets du serveur au moment de poser la recette) ; null si inconnu.
     */
    private static @Nullable RecipeChoice choice(String name) {
        if (VoiceConfig.isTag(name)) {
            List<Material> items = tagItems(name);
            return items.isEmpty() ? null : new RecipeChoice.MaterialChoice(items);
        }
        Material m = Material.matchMaterial(name);
        return m == null || !m.isItem() || m.isAir() ? null : new RecipeChoice.MaterialChoice(m);
    }

    /** Objets d'un tag d'objets ({@code #minecraft:planks}), dans un ordre fixe ; vide si le tag est inconnu ou vide. */
    private static List<Material> tagItems(String tag) {
        if (!VoiceConfig.isValidTag(tag)) {
            return List.of();
        }
        NamespacedKey key = NamespacedKey.fromString(tag.substring(1));
        Tag<Material> items = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
        if (items == null) {
            return List.of();
        }
        return items.getValues().stream().filter(m -> m.isItem() && !m.isAir()).sorted().toList();
    }

    /** Premier ingrédient de la forme qui n'est ni un objet Minecraft ni un tag d'objets connu (null si tous le sont). */
    private static @Nullable String unknownIngredient(List<String> shape, Map<Character, String> ingredients) {
        for (String row : shape) {
            for (char c : row.toCharArray()) {
                if (c == ' ') {
                    continue;
                }
                String name = ingredients.getOrDefault(c, "");
                if (choice(name) == null) {
                    return name;
                }
            }
        }
        return null;
    }

    /** Avertissement (console et /leqg diag) pour un ingrédient inconnu de voix.yml. */
    static String unknownIngredientText(String name) {
        if (VoiceConfig.isTag(name)) {
            return "radio.recette : tag d'objets inconnu « " + name + " » → recette par défaut (exemples de tags :"
                    + " \"#minecraft:planks\" pour toutes les planches, \"#minecraft:logs\" pour toutes les bûches)";
        }
        return "radio.recette : ingrédient inconnu « " + name + " » → recette par défaut (il faut le nom anglais d'un"
                + " objet, par exemple STICK ou IRON_INGOT, ou un tag d'objets comme \"#minecraft:planks\")";
    }

    /** Plugin arrêté à chaud (/reload…) ou démarrage raté : retire la recette, joueurs connectés sauvegardés d'abord. */
    private void unregisterRecipe() {
        if (recipeKey != null && Bukkit.getRecipe(recipeKey) != null) {
            savePlayersBeforeRecipeChange();
        }
        removeRecipe();
    }

    /** Retire la recette si elle est là (sans sauvegarde : c'est à l'appelant de la faire avant). */
    private void removeRecipe() {
        if (recipeKey != null && Bukkit.getRecipe(recipeKey) != null) {
            Bukkit.removeRecipe(recipeKey);
        }
        recipeRegistered = false;
        appliedRecipe = null;
        recipeText = "";
        recipeInInventory = false;
    }

    /**
     * Juste avant d'ajouter ou de retirer la recette avec des joueurs connectés : Paper va relire leurs progrès depuis
     * le disque (voir {@link RecipeSpec}). {@code Bukkit.savePlayers()} (→ {@code PlayerList.saveAll()}, vérifié dans
     * Paper 26.3) écrit d'abord le fichier de chaque joueur, ses statistiques ET ses progrès : rien n'est perdu.
     * Paper peut alors noter une fois dans la console « A manual (plugin-induced) save has been detected… » : c'est
     * cette sauvegarde-ci, sans conséquence.
     */
    private void savePlayersBeforeRecipeChange() {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }
        plugin.getLogger().info("Recette du talkie-walkie modifiée : sauvegarde des joueurs connectés d'abord"
                + " (leurs progrès récents restent acquis).");
        Bukkit.savePlayers();
    }

    /** Renvoie le livre de recettes aux joueurs connectés (inutile au démarrage : personne n'est là). */
    private void resendRecipes() {
        if (!Bukkit.getOnlinePlayers().isEmpty()) {
            Bukkit.updateRecipes();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Tâche du thread principal (tous les 2 ticks)
    // ════════════════════════════════════════════════════════════

    private void pump() {
        if (!ctx.isActive()) {
            return;
        }
        long now = System.currentTimeMillis();
        pumpRuns++;
        try {
            if ((pumpRuns & 1) == 0) {
                rebuildSnapshot(); // tous les 4 ticks
            }
            backend.tick(now); // fins de transmission (silence), nettoyage des codecs
            drainEvents(now);
            if (pumpRuns % 10 == 0) { // ~1 s
                processModChecks(now);
                ctx.speakers().prune(now, 10_000);
                lastClick.values().removeIf(t -> now - t > 10_000);
            }
        } catch (Throwable t) {
            ctx.problem("pump", "Tâche du module vocal en erreur : " + t);
            plugin.getLogger().log(Level.WARNING, "Tâche du module vocal en erreur", t);
        }
    }

    /**
     * Construit l'instantané lu par le thread du vocal : position + radios de chaque joueur.
     * Coût : ~45 cases d'inventaire par joueur, sans allocation lourde.
     */
    private void rebuildSnapshot() {
        VoiceConfig cfg = config();
        Material radioType = radioMaterial;
        fr.leqg.social.CalqueJeu calque = plugin.calqueJeu();
        List<PlayerVoiceState> states = new ArrayList<>();
        Location loc = new Location(null, 0, 0, 0);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getLocation(loc);
            if (loc.getWorld() == null) {
                continue;
            }
            // aux mini-jeux, la radio ne marche pas (ni pour parler, ni pour écouter) : la survie et les mini-jeux ne
            // se mélangent pas, même avec radio.inter-dimension
            boolean spectator = p.getGameMode() == GameMode.SPECTATOR || fr.leqg.core.espace.Espaces.isMiniJeux(loc.getWorld());
            int transmit = 0;
            FrequencySet listening = FrequencySet.EMPTY;
            // Loup-Garou (§ 7) : le talkie normal est fermé aux participants ; seules comptent les radios du jeu
            fr.leqg.social.CalqueJeu.Statut jeu = calque.statut(p.getUniqueId());
            if (jeu != fr.leqg.social.CalqueJeu.Statut.AUCUN) {
                if (!spectator && jeu == fr.leqg.social.CalqueJeu.Statut.VIVANT) {
                    fr.leqg.social.CalqueJeu.Radios r = calque.radios(p);
                    transmit = r.emet();
                    listening = r.ecoute();
                }
            } else if (!spectator) {
                PlayerInventory inv = p.getInventory();
                int held = inv.getHeldItemSlot();
                ItemStack[] storage = inv.getStorageContents();
                for (int i = 0; i < storage.length; i++) {
                    RadioState st = items.readFast(storage[i], radioType);
                    if (st != null && st.on()) {
                        listening = listening.with(st.frequency());
                        if (i == held) {
                            transmit = st.frequency();
                        }
                    }
                }
                RadioState off = items.readFast(inv.getItemInOffHand(), radioType);
                if (off != null && off.on()) {
                    listening = listening.with(off.frequency());
                    if (transmit == 0 && cfg.offHandTransmits()) {
                        transmit = off.frequency();
                    }
                }
                for (ItemStack armor : inv.getArmorContents()) {
                    RadioState st = items.readFast(armor, radioType);
                    if (st != null && st.on()) {
                        listening = listening.with(st.frequency());
                    }
                }
            }
            // mini-jeu (Loup-Garou en rond) : son salon, seulement tant qu'il est dans le monde où il a été posé
            fr.leqg.social.SallesJeu.Salle salle = plugin.sallesJeu().salle(p.getUniqueId(), loc.getWorld().getName());
            states.add(new PlayerVoiceState(p.getUniqueId(), p.getName(), loc.getWorld().getUID(), loc.getX(), loc.getY(),
                    loc.getZ(), !spectator, transmit, listening, jeu != fr.leqg.social.CalqueJeu.Statut.AUCUN,
                    jeu.fantome(), jeu == fr.leqg.social.CalqueJeu.Statut.PARTI, salle == null ? null : salle.nom()));
        }
        ctx.setSnapshot(VoiceSnapshot.of(System.currentTimeMillis(), states));
    }

    private void drainEvents(long now) {
        VoiceConfig cfg = config();
        for (int i = 0; i < 512; i++) {
            VoiceContext.Event e = ctx.poll();
            if (e == null) {
                return;
            }
            switch (e) {
                case VoiceContext.OpenBeep open -> {
                    if (cfg.beepsEnabled()) {
                        for (UUID r : open.receivers()) {
                            play(r, openCues);
                        }
                    }
                    if (open.senderClick()) {
                        play(open.sender(), senderCues); // le clic du bouton « parler » (radio.clic-emetteur)
                    }
                }
                case VoiceContext.CloseBeep close -> {
                    if (close.senderClick()) {
                        play(close.sender(), senderEndCues); // le clic du bouton relâché (radio.clic-emetteur-fin)
                    }
                    if (cfg.beepsEnabled()) {
                        VoiceSnapshot snap = ctx.snapshot();
                        for (UUID r : close.receivers()) {
                            PlayerVoiceState s = snap.get(r);
                            if (s != null && s.listening().contains(close.frequency())) {
                                play(r, closeCues); // seulement s'il écoute encore ce canal
                            }
                        }
                    }
                }
                case VoiceContext.MutedNotice muted -> mutedReminder(muted.player());
                case VoiceContext.GroupRefused g -> {
                    Player p = Bukkit.getPlayer(g.player());
                    if (p != null && ctx.rateLimit("groupe:" + g.player(), now, 3_000)) {
                        actionBar(p, 4000, "<red>🐺 Pas de groupe du vocal pendant la partie de Loup-Garou</red> <gray>: on"
                                + " se parle de près, ou avec la radio du jeu.");
                        msg().send(p, "<gray>Tu joues au Loup-Garou : les groupes du vocal sont fermés jusqu'à la fin de"
                                + " la partie.");
                    }
                }
            }
        }
    }

    private void play(UUID playerId, List<Cue> cues) {
        Player p = Bukkit.getPlayer(playerId);
        if (p == null) {
            return;
        }
        for (Cue c : cues) {
            if (c.delayTicks() <= 0) {
                p.playSound(c.sound(), Sound.Emitter.self());
            } else {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    Player q = Bukkit.getPlayer(playerId);
                    if (q != null) {
                        q.playSound(c.sound(), Sound.Emitter.self());
                    }
                }, c.delayTicks());
            }
        }
    }

    private void mutedReminder(UUID playerId) {
        if (!config().mutedReminder()) {
            return;
        }
        Player p = Bukkit.getPlayer(playerId);
        if (p == null) {
            return;
        }
        MuteService.Mute mute = plugin.mutes().get(playerId).orElse(null);
        if (mute == null) {
            return;
        }
        String rest = "";
        if (mute.until() > 0) {
            long minutes = Math.max(1, (mute.until() - System.currentTimeMillis() + 59_999) / 60_000);
            rest = minutes >= 60 ? " (encore " + (minutes / 60) + " h " + (minutes % 60) + " min)" : " (encore " + minutes + " min)";
        }
        actionBar(p, 3000, "<red>🔇 Tu es réduit au silence par la modération : personne ne t'entend.</red><gray><r>",
                Msg.p("r", rest));
    }

    /**
     * Barre d'action d'un message ponctuel du vocal : elle est « réservée » {@code holdMs} pour que l'indicateur
     * permanent de /ecoute ne l'écrase pas aussitôt (voir {@link fr.leqg.core.ActionBars}).
     */
    private void actionBar(Player p, long holdMs, String text, TagResolver... resolvers) {
        msg().actionBar(p, holdMs, text, resolvers);
    }

    // ════════════════════════════════════════════════════════════
    //  Joueurs : arrivée, départ, détection du mod
    // ════════════════════════════════════════════════════════════

    void onJoin(Player player) {
        long now = System.currentTimeMillis();
        UUID id = player.getUniqueId();
        joinedAt.put(id, now);
        if (config().modCheckEnabled()) {
            modCheckDue.put(id, now + config().modCheckDelaySeconds() * 1000L);
        }
        if (recipeRegistered) {
            player.discoverRecipe(recipeKey);
        }
        packOffer.offer(player);
        refreshRadios(player); // un poste d'avant la 2.1.0 reçoit son modèle 3D
    }

    void onQuit(Player player) {
        UUID id = player.getUniqueId();
        joinedAt.remove(id);
        packOffer.forget(id);
        modCheckDue.remove(id);
        lastClick.remove(id);
        fr.leqg.core.ActionBars.shared().forget(id);
        ctx.speakers().stopped(id);
        ctx.forget(id);
        try {
            backend.playerQuit(id);
        } catch (Throwable t) {
            ctx.problem("quit", "Nettoyage vocal de " + player.getName() + " en erreur : " + t);
        }
    }

    private void processModChecks(long now) {
        if (modCheckDue.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Long>> it = modCheckDue.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> e = it.next();
            if (e.getValue() > now) {
                continue;
            }
            it.remove();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !backend.isServerRunning() || !config().modCheckEnabled()) {
                continue; // sans serveur vocal, inutile d'embêter le joueur
            }
            VoiceBackend.LinkInfo li = backend.linkInfo(p.getUniqueId());
            if (!li.known()) {
                continue;
            }
            if (!li.installed()) {
                msg().raw(p, config().modMissingMessage(), Msg.c("lien", guideButton()));
                ctx.debug(() -> p.getName() + " n'a pas le mod vocal : message envoyé");
            } else if (!li.connected()) {
                msg().raw(p, config().modDisconnectedMessage(), Msg.c("lien", guideButton()));
                ctx.debug(() -> p.getName() + " : mod installé mais pas connecté au vocal");
            }
        }
    }

    private Component guideButton() {
        String link = config().guideLink();
        if (link == null || link.isBlank()) {
            link = plugin.getConfig().getString("lien-guide", "");
        }
        if (link == null || link.isBlank()) {
            return Component.empty();
        }
        return Msg.mm("<aqua><u>[Guide d'installation]</u></aqua>")
                .clickEvent(ClickEvent.openUrl(link))
                .hoverEvent(HoverEvent.showText(Msg.mm("<gray>Ouvrir le guide du joueur (installer le mod en 5 minutes)")));
    }

    // ════════════════════════════════════════════════════════════
    //  Le poste : allumer, fréquence, menu (thread principal)
    // ════════════════════════════════════════════════════════════

    /** Où se trouve une radio dans l'inventaire : une main, ou une case (index). */
    record RadioRef(@Nullable EquipmentSlot hand, int slot, ItemStack item, RadioState state) {
    }

    /** Radio tenue en main (principale d'abord), ou null. */
    @Nullable RadioRef heldRadio(Player p) {
        PlayerInventory inv = p.getInventory();
        for (EquipmentSlot hand : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
            ItemStack it = inv.getItem(hand);
            RadioState st = items.read(it);
            if (st != null) {
                return new RadioRef(hand, -1, it, st);
            }
        }
        return null;
    }

    /** Radio en main, sinon la première du sac, ou null. */
    @Nullable RadioRef anyRadio(Player p) {
        RadioRef held = heldRadio(p);
        if (held != null) {
            return held;
        }
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            RadioState st = items.read(contents[i]);
            if (st != null) {
                return new RadioRef(null, i, contents[i], st);
            }
        }
        return null;
    }

    private void store(Player p, RadioRef ref, RadioState state) {
        items.write(ref.item(), state, config(), packShown(p));
        if (ref.hand() != null) {
            p.getInventory().setItem(ref.hand(), ref.item());
        } else {
            p.getInventory().setItem(ref.slot(), ref.item());
        }
    }

    /** true si ce clic n'est pas le doublon d'un clic tout juste traité. */
    boolean debounce(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastClick.get(p.getUniqueId());
        if (last != null && now - last < DEBOUNCE_MS) {
            return false;
        }
        lastClick.put(p.getUniqueId(), now);
        return true;
    }

    /** Clic droit : allume / éteint la radio de cette main. */
    void toggle(Player p, EquipmentSlot hand) {
        ItemStack it = p.getInventory().getItem(hand);
        RadioState st = items.read(it);
        if (st == null) {
            return;
        }
        RadioState now = st.toggled();
        store(p, new RadioRef(hand, -1, it, st), now);
        ctx.debug(() -> p.getName() + " " + (now.on() ? "allume" : "éteint") + " sa radio (canal " + now.frequency() + ")");
        feedbackOnOff(p, now);
    }

    private void feedbackOnOff(Player p, RadioState st) {
        p.playSound(Sound.sound(TOGGLE_SOUND, Sound.Source.PLAYER, 0.6f, st.on() ? 1.3f : 0.8f), Sound.Emitter.self());
        if (st.on()) {
            String preset = config().presetName(st.frequency());
            actionBar(p, RADIO_HOLD_MS, "<aqua>📻</aqua> <green>Talkie-walkie allumé</green> <gray>— canal <white><f></white><n>",
                    Msg.p("f", st.frequency()), Msg.p("n", preset == null ? "" : " (" + preset + ")"));
            warnIfMuteRadio(p);
        } else {
            actionBar(p, RADIO_HOLD_MS, "<aqua>📻</aqua> <gray>Talkie-walkie éteint.");
        }
    }

    /** Petit conseil si la radio ne pourra rien transmettre pour ce joueur. */
    private void warnIfMuteRadio(Player p) {
        if (!config().radioEnabled()) {
            msg().send(p, "<gray>Les ondes sont coupées sur ce serveur pour le moment : le poste reste silencieux.");
        } else if (!backend.isServerRunning()) {
            msg().send(p, "<gray>Le vocal n'est pas actif sur le serveur : ton poste grésille dans le vide…");
        } else if (Boolean.FALSE.equals(hasVoiceMod(p))) {
            msg().send(p, "<yellow>Il te faut le mod <white>Simple Voice Chat</white> pour entendre et parler à la radio.</yellow> <l>",
                    Msg.c("l", guideButton()));
        }
    }

    /** Accroupi + clic droit : menu de fréquence de la radio de cette main. */
    void openMenu(Player p, EquipmentSlot hand) {
        RadioState st = items.read(p.getInventory().getItem(hand));
        if (st == null) {
            return;
        }
        new RadioMenu(this, p, hand).open(p, st);
        p.playSound(Sound.sound(MENU_SOUND, Sound.Source.PLAYER, 0.5f, 1.4f), Sound.Emitter.self());
    }

    /** Un bouton du menu a été cliqué. */
    void menuChange(Player p, RadioMenu menu, UnaryOperator<RadioState> change) {
        ItemStack it = p.getInventory().getItem(menu.hand());
        RadioState st = items.read(it);
        if (st == null) {
            p.closeInventory();
            msg().send(p, "<red>Le talkie-walkie n'est plus dans ta main.");
            return;
        }
        RadioState now = change.apply(st);
        if (now.equals(st)) {
            return;
        }
        store(p, new RadioRef(menu.hand(), -1, it, st), now);
        menu.render(now);
        if (now.on() != st.on()) {
            feedbackOnOff(p, now);
        } else {
            p.playSound(Sound.sound(MENU_SOUND, Sound.Source.PLAYER, 0.5f, 1.0f + now.frequency() / 99f),
                    Sound.Emitter.self());
            String preset = config().presetName(now.frequency());
            actionBar(p, RADIO_HOLD_MS, "<aqua>📻</aqua> <gray>Canal <white><f></white><n>", Msg.p("f", now.frequency()),
                    Msg.p("n", preset == null ? "" : " — " + preset));
        }
    }

    void commandSetOn(Player p, boolean on) {
        RadioRef ref = anyRadio(p);
        if (ref == null) {
            noRadio(p);
            return;
        }
        if (ref.state().on() == on) {
            msg().send(p, on ? "<gray>Ton talkie-walkie est déjà allumé (canal <white><f></white>)."
                    : "<gray>Ton talkie-walkie est déjà éteint.", Msg.p("f", ref.state().frequency()));
            return;
        }
        RadioState now = ref.state().withOn(on);
        store(p, ref, now);
        feedbackOnOff(p, now);
    }

    void commandSetFrequency(Player p, int frequency) {
        RadioRef ref = anyRadio(p);
        if (ref == null) {
            noRadio(p);
            return;
        }
        RadioState now = ref.state().withFrequency(frequency);
        store(p, ref, now);
        String preset = config().presetName(now.frequency());
        p.playSound(Sound.sound(MENU_SOUND, Sound.Source.PLAYER, 0.5f, 1.2f), Sound.Emitter.self());
        msg().send(p, "<aqua>📻</aqua> <gray>Talkie-walkie réglé sur le canal <white><f></white><n>.<o>",
                Msg.p("f", now.frequency()), Msg.p("n", preset == null ? "" : " (" + preset + ")"),
                Msg.c("o", now.on() ? Component.empty() : Msg.mm(" <dark_gray>(il est éteint : <white>/radio on</white>)")));
    }

    void commandOpenMenu(Player p) {
        RadioRef ref = heldRadio(p);
        if (ref == null) {
            msg().send(p, "<gray>Prends ton talkie-walkie <white>en main</white> pour régler sa fréquence.");
            return;
        }
        openMenu(p, ref.hand());
    }

    private void noRadio(Player p) {
        if (recipeRegistered && !recipeText.isEmpty()) {
            msg().send(p, "<gray>Tu n'as pas de talkie-walkie sur toi. Fabrique-le <w> : <white><r></white>"
                            + " <dark_gray>(voir le livre de recettes)</dark_gray>.",
                    Msg.p("w", recipePlace(true)), Msg.p("r", recipeText));
        } else {
            msg().send(p, "<gray>Tu n'as pas de talkie-walkie sur toi, et il ne se fabrique pas sur ce serveur :"
                    + " demande à un admin de t'en donner un.");
        }
    }

    /**
     * La recette posée, en français (« un bâton au-dessus d'une planche de n'importe quel bois »), ou "" si aucune
     * recette n'est posée (désactivée dans voix.yml, ou refusée par le serveur).
     */
    String recipeText() {
        return recipeRegistered ? recipeText : "";
    }

    /** Où fabriquer le talkie-walkie : « dans ton inventaire ou à l'établi » (tutoiement) ou « dans l'inventaire… ». */
    String recipePlace(boolean tutoiement) {
        if (!recipeInInventory) {
            return "à l'établi";
        }
        return tutoiement ? "dans ton inventaire ou à l'établi" : "dans l'inventaire ou à l'établi";
    }

    /** true si la recette du talkie-walkie est posée sur le serveur. */
    boolean isRecipeRegistered() {
        return recipeRegistered;
    }

    /** /radio info : radios du joueur et état de son vocal. */
    void sendRadioInfo(Player p) {
        List<RadioState> radios = new ArrayList<>();
        for (ItemStack it : p.getInventory().getContents()) {
            RadioState st = items.read(it);
            if (st != null) {
                radios.add(st);
            }
        }
        RadioRef held = heldRadio(p);
        if (radios.isEmpty()) {
            noRadio(p);
        } else {
            for (RadioState st : radios) {
                String preset = config().presetName(st.frequency());
                msg().raw(p, " <aqua>📻</aqua> <gray>Canal <white><f></white><n> —</gray> <s>",
                        Msg.p("f", st.frequency()), Msg.p("n", preset == null ? "" : " (" + preset + ")"),
                        Msg.c("s", Msg.mm(st.on() ? "<green>● allumé" : "<red>○ éteint")));
            }
            if (held != null && held.state().on()) {
                msg().raw(p, " <gray>En main : tu <white>émets</white> sur le canal <white><f></white> quand tu parles.",
                        Msg.p("f", held.state().frequency()));
            } else {
                msg().raw(p, " <dark_gray>Prends un poste allumé en main pour parler à la radio.");
            }
        }
        if (!backend.isServerRunning()) {
            msg().raw(p, " <yellow>⚠ Le vocal n'est pas actif sur le serveur : la radio reste muette.");
            return;
        }
        Boolean mod = hasVoiceMod(p);
        if (Boolean.FALSE.equals(mod)) {
            msg().raw(p, " <yellow>⚠ Tu n'as pas le mod Simple Voice Chat.</yellow> <l>", Msg.c("l", guideButton()));
        } else if (Boolean.TRUE.equals(mod)) {
            VoiceBackend.LinkInfo li = backend.linkInfo(p.getUniqueId());
            msg().raw(p, li.connected() ? " <green>✔ Vocal connecté." : " <yellow>⚠ Mod installé mais vocal pas connecté (touche V).");
        }
    }

    /** Donne un talkie-walkie (éteint) au joueur ; ce qui ne rentre pas tombe à ses pieds. */
    void giveRadio(Player target, int frequency) {
        ItemStack radio = createRadio(frequency);
        items.render(radio, RadioState.off(frequency), config(), packShown(target));
        for (ItemStack left : target.getInventory().addItem(radio).values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), left);
        }
        msg().send(target, "<aqua>📻</aqua> <green>Tu reçois un talkie-walkie</green> <gray>(canal <white><f></white>)."
                + " Clic droit pour l'allumer !", Msg.p("f", frequency));
    }

    /**
     * /leqg voix test : les sons de la radio, pour les vérifier sans second joueur : le clic de l'émetteur et le son
     * de début (par Simple Voice Chat) puis, une seconde plus tard, le son de fin et le clic du bouton relâché, et les
     * anciens bips s'ils sont remis. @return true si les sons de début et de fin partent par le vocal
     */
    boolean testBeeps(Player p) {
        UUID id = p.getUniqueId();
        play(id, senderCues);
        boolean beeps = config().beepsEnabled();
        if (beeps) {
            play(id, openCues);
        }
        boolean start = backend.testCue(id, true);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            play(id, senderEndCues);
            if (beeps) {
                play(id, closeCues);
            }
            backend.testCue(id, false);
        }, 20L);
        // vrai si au moins un des deux sons part par le vocal (le début peut être réglé sur « aucun »)
        return start || backend.isServerRunning() && backend.linkInfo(id).connected()
                && !RadioClips.closing(config()).isEmpty();
    }

    // ════════════════════════════════════════════════════════════
    //  Accès internes (listener, menu, commandes, extension SVC)
    // ════════════════════════════════════════════════════════════

    LeqgPlugin plugin() {
        return plugin;
    }

    Msg msg() {
        return plugin.msg();
    }

    RadioItems items() {
        return items;
    }

    VoiceConfig config() {
        return ctx.config();
    }

    VoiceContext context() {
        return ctx;
    }

    VoiceSnapshot snapshot() {
        return ctx.snapshot();
    }

    VoiceBackend backend() {
        return backend;
    }

    // ════════════════════════════════════════════════════════════
    //  API publique (contrat avec les autres modules)
    // ════════════════════════════════════════════════════════════

    /** true si Simple Voice Chat est présent, notre extension enregistrée ET le serveur vocal démarré. */
    public boolean isAvailable() {
        return ctx.isActive() && backend.isRegistered() && backend.isServerRunning();
    }

    /** Joueurs qui parlent en ce moment (micro actif dans les ~500 dernières ms). Thread-safe. */
    public Set<UUID> currentSpeakers() {
        return ctx.speakers().current(System.currentTimeMillis(), SPEAKER_WINDOW_MS);
    }

    /**
     * true / false si on sait si le joueur a le mod vocal installé, null si inconnu
     * (vocal absent, ou joueur connecté depuis trop peu de temps pour que son mod se soit présenté).
     */
    public Boolean hasVoiceMod(Player player) {
        if (player == null || !backend.isServerRunning()) {
            return null;
        }
        VoiceBackend.LinkInfo li = backend.linkInfo(player.getUniqueId());
        if (!li.known()) {
            return null;
        }
        if (li.installed()) {
            return Boolean.TRUE;
        }
        Long joined = joinedAt.get(player.getUniqueId());
        long grace = config().modCheckDelaySeconds() * 1000L;
        return joined != null && System.currentTimeMillis() - joined < grace ? null : Boolean.FALSE;
    }

    /** true si les admins en /ecoute entendent aussi le vocal (voix.yml : ecoute.active). */
    public boolean isSpyVoiceEnabled() {
        return config().spyEnabled();
    }

    /**
     * true si le joueur entend le vocal (mod installé ET connexion vocale établie), false si on sait que non
     * (pas de mod, ou mod qui n'arrive pas à se connecter), null si inconnu (vocal absent, ou joueur connecté
     * depuis trop peu de temps). Thread principal.
     */
    public Boolean isVoiceConnected(Player player) {
        Boolean mod = hasVoiceMod(player);
        if (!Boolean.TRUE.equals(mod)) {
            return mod;
        }
        if (backend.linkInfo(player.getUniqueId()).connected()) {
            return Boolean.TRUE;
        }
        Long joined = joinedAt.get(player.getUniqueId());
        long grace = config().modCheckDelaySeconds() * 1000L;
        return joined != null && System.currentTimeMillis() - joined < grace ? null : Boolean.FALSE;
    }

    /** Fabrique un talkie-walkie éteint réglé sur {@code frequency} (récompense de quête, marchand...). */
    public ItemStack createRadio(int frequency) {
        if (items == null) {
            throw new IllegalStateException("module vocal pas encore démarré");
        }
        return items.create(config(), RadioState.off(frequency), false, w -> plugin.getLogger().warning("[voix.yml] " + w));
    }

    /** true si l'objet est un talkie-walkie LEQG. */
    public boolean isRadio(ItemStack item) {
        return items != null && items.isRadio(item);
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    @Override
    public void diagnose(Diagnostics d) {
        VoiceConfig cfg = config();
        Plugin vc = Bukkit.getPluginManager().getPlugin("voicechat");
        if (vc == null || !vc.isEnabled()) {
            d.warn("Simple Voice Chat absent : radio et écoute vocale inactives (le talkie-walkie reste muet)");
        } else {
            d.check(backend.isRegistered(), "Extension LEQG enregistrée auprès de Simple Voice Chat " + backend.svcVersion(),
                    "Extension LEQG NON enregistrée auprès de Simple Voice Chat (voir la console au démarrage)");
            if (backend.isRegistered()) {
                d.check(backend.isInitialized(), "Extension initialisée par Simple Voice Chat",
                        "Extension pas initialisée par SVC : redémarre complètement le serveur (pas de /reload)");
                if (backend.isServerRunning()) {
                    d.ok(String.format(java.util.Locale.ROOT, "Serveur vocal démarré — voix %.0f blocs, chuchotement %.0f blocs",
                            backend.voiceDistance(), backend.whisperDistance()));
                } else {
                    d.warn("Serveur vocal pas démarré (port UDP occupé ? voir la console de Simple Voice Chat)");
                }
            }
            int connected = 0;
            List<String> noMod = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                VoiceBackend.LinkInfo li = backend.linkInfo(p.getUniqueId());
                if (li.connected()) {
                    connected++;
                } else if (li.known() && !li.installed()) {
                    noMod.add(p.getName());
                }
            }
            d.info(TextUtil.count(connected, "joueur connecté", "joueurs connectés") + " au vocal" + (noMod.isEmpty() ? "" : " — sans le mod : " + String.join(", ", noMod)));
        }
        d.check(recipeRegistered || !cfg.recipeEnabled(), cfg.recipeEnabled()
                        ? "Recette du talkie-walkie enregistrée : " + recipeText + " (" + recipePlace(false) + ")"
                        : "Recette du talkie-walkie désactivée (voix.yml)",
                "Recette du talkie-walkie absente (voir la console au démarrage)");
        d.check(pump != null, "Tâche vocale active (instantané tous les 4 ticks)", "Tâche vocale arrêtée");
        packOffer.diagnose(d);
        d.info("Sons de la radio : " + RadioClips.describe(cfg) + (cfg.beepsEnabled() ? " (et les anciens bips)" : ""));
        if (cfg.radioClips().enabled()) {
            for (String problem : RadioClips.Library.shared().problems()) {
                d.warn("Son de la radio " + problem + " : le grésillement calculé le remplace");
            }
        }
        int radios = 0;
        for (PlayerVoiceState s : ctx.snapshot().all()) {
            if (!s.listening().isEmpty()) {
                radios++;
            }
        }
        d.info(TextUtil.count(radios, "joueur", "joueurs") + " avec une radio allumée, "
                + TextUtil.count(ctx.transmissions().activeFrequencies().size(), "transmission", "transmissions")
                + " en cours, " + TextUtil.count(backend.activeCodecs(), "codec", "codecs"));
        VoiceStats st = ctx.stats();
        if (st.errors.sum() > 0) {
            d.warn(TextUtil.count(st.errors.sum(), "erreur", "erreurs") + " de traitement vocal — dernière : " + st.lastError());
        }
        for (String w : configWarnings) {
            d.warn("voix.yml : " + w);
        }
    }
}
