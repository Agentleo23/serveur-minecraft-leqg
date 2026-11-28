package fr.leqg.monde.quete;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.ChunkKey;
import fr.leqg.core.ItemSpec;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.monde.Items;
import fr.leqg.monde.MondeModule;
import fr.leqg.monde.Sounds;
import fr.leqg.monde.Texts;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.util.BiomeWorlds;
import fr.leqg.monde.util.Compass;
import fr.leqg.monde.util.ItemDef;
import fr.leqg.monde.util.PlacedBlocks;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.PistonMoveReaction;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.StructureSearchResult;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BiomeSearchResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Quêtes des Gardiens : une quête active par PNJ donneur, tirée de son pool selon le chapitre,
 * progression COMMUNE à l'équipe (persistante), récompenses, annonces et commande /quetes.
 */
public final class QuestManager implements Listener {

    /** Les PNJ qui donnent des quêtes. */
    public static final List<String> GIVERS = List.of(NpcConfig.ECLAIREUSE, NpcConfig.FORGERON, NpcConfig.ORACLE);

    /** Texte d'origine de « textes.remise-a-zero » (quetes.yml) : entre « leqg reset confirmer » et le redémarrage. */
    public static final String RESET_TEXT =
            "<gray>La partie vient d'être remise à zéro : les quêtes reprendront après le redémarrage du serveur.";

    /** Cibles résolues d'un objectif (côté Bukkit). */
    private record Matcher(Set<EntityType> entities, boolean anyMonster, Set<Material> blocks, List<ItemSpec> items,
                           Set<NamespacedKey> biomes, Component name) {
        boolean matchesEntity(Entity e) {
            return entities.contains(e.getType()) || (anyMonster && e instanceof Enemy);
        }

        boolean matchesItem(ItemStack it) {
            if (items.isEmpty()) {
                return true;
            }
            for (ItemSpec s : items) {
                if (s.matches(it)) {
                    return true;
                }
            }
            return false;
        }
    }

    private final LeqgPlugin plugin;
    private final MondeModule module;
    private final NamespacedKey placedKey;
    private final Random rnd = new Random();
    private QuestConfig config;
    private Texts texts;

    private final Map<String, QuestState> active = new LinkedHashMap<>();
    private final Map<String, List<String>> history = new HashMap<>();
    private final Map<String, List<Matcher>> resolved = new HashMap<>();
    private final Set<String> invalid = new HashSet<>();
    private final Set<String> pendingRoll = new HashSet<>();
    /** « necessite » résolus : biomes et structures à trouver près de la zone libérée, par quête. */
    private final Map<String, Set<NamespacedKey>> needBiomes = new HashMap<>();
    private final Map<String, List<Structure>> needStructures = new HashMap<>();
    /** Blocs dont la pose est mémorisée (union des cibles de toutes les quêtes « miner »). */
    private Set<Material> trackedPlacements = EnumSet.noneOf(Material.class);
    private Set<CreatureSpawnEvent.SpawnReason> ignoredReasons = EnumSet.noneOf(CreatureSpawnEvent.SpawnReason.class);
    /** Indice calculé pendant le test de faisabilité de la dernière quête tirée. */
    private String lastHint;

    /** Résultat mémorisé d'une recherche de biome (coûteuse) : valable tant que la zone libérée ne change pas. */
    private record Feasibility(int unlocked, boolean brumeOn, boolean ok, String hint, long at) {
    }

    private final Map<String, Feasibility> feasibilityCache = new HashMap<>();
    private static final long FEASIBILITY_TTL_MS = 30 * 60 * 1000L;

    /**
     * Résultat brut d'une recherche (biome ou structure la plus proche du Sanctuaire dans un rayon) : il ne dépend
     * pas de la zone libérée (seule son interprétation en dépend), donc on ne refait jamais deux fois la même.
     * Une structure trouvée le reste quand le rayon grandit ; « rien trouvé » n'est refait que si le rayon grandit.
     */
    private record SearchFind(int radius, @Nullable Location found) {
    }

    private final Map<String, SearchFind> biomeFinds = new HashMap<>();
    private final Map<Structure, SearchFind> structureFinds = new HashMap<>();
    /** Au plus UNE recherche coûteuse par tick : les suivantes passent au tick d'après (une par tick). */
    private int lastSearchTick = Integer.MIN_VALUE;
    private final java.util.ArrayDeque<Runnable> deferredSearches = new java.util.ArrayDeque<>();
    private boolean deferredScheduled;
    /** Une recherche du test de faisabilité en cours a été remise à plus tard : résultat provisoire, non mémorisé. */
    private boolean searchDeferred;

    public QuestManager(LeqgPlugin plugin, MondeModule module, QuestConfig config, Texts texts) {
        this.plugin = plugin;
        this.module = module;
        this.placedKey = Keys.of("blocs_poses");
        setConfig(config, texts);
    }

    // ════════════════════════════════════════════════════════════
    //  Configuration
    // ════════════════════════════════════════════════════════════

    public void setConfig(QuestConfig config, Texts texts) {
        this.config = config;
        this.texts = texts;
        resolved.clear();
        invalid.clear();
        feasibilityCache.clear();
        biomeFinds.clear(); // le rayon de recherche a pu changer
        structureFinds.clear();
        Set<Material> placements = EnumSet.noneOf(Material.class);
        for (QuestDef def : config.quests().values()) {
            if (!GIVERS.contains(def.giver())) {
                problem("quête « " + def.id() + " » : pnj « " + def.giver() + " » ne donne pas de quêtes ("
                        + String.join(", ", GIVERS) + ")");
                invalid.add(def.id());
                continue;
            }
            List<Matcher> ms = new ArrayList<>();
            boolean ok = true;
            for (QuestDef.Objective o : def.objectives()) {
                Matcher m = resolve(def, o);
                if (m == null) {
                    ok = false;
                    break;
                }
                ms.add(m);
                if (def.type() == QuestType.MINER) {
                    placements.addAll(m.blocks());
                }
            }
            if (ok) {
                ok = resolveNeeds(def);
            }
            if (ok) {
                resolved.put(def.id(), ms);
            } else {
                invalid.add(def.id());
            }
        }
        trackedPlacements = placements;
        Set<CreatureSpawnEvent.SpawnReason> reasons = EnumSet.noneOf(CreatureSpawnEvent.SpawnReason.class);
        for (String r : config.ignoredSpawnReasons()) {
            try {
                reasons.add(CreatureSpawnEvent.SpawnReason.valueOf(r.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                problem("raison d'apparition inconnue « " + r + " » (ignorer-raisons-apparition)");
            }
        }
        ignoredReasons = reasons;
        dropUnknownActive();
    }

    /** Une quête active dont la définition a disparu ou est invalide est remplacée. */
    private void dropUnknownActive() {
        for (String giver : new ArrayList<>(active.keySet())) {
            QuestState st = active.get(giver);
            if (config.get(st.questId()) == null || invalid.contains(st.questId())) {
                problem("la quête active de " + giver + " (« " + st.questId() + " ») n'existe plus : nouvelle quête tirée");
                active.remove(giver);
            }
        }
    }

    private void problem(String text) {
        plugin.debug().problem("monde", "quetes.yml : " + text);
    }

    /** « Les quêtes reprendront après le redémarrage du serveur » (quetes.yml). */
    private String resetText() {
        return texts.get("textes.remise-a-zero", RESET_TEXT);
    }

    /** Résout « necessite » (biomes / structures à trouver près de la zone libérée). @return false si inutilisable */
    private boolean resolveNeeds(QuestDef def) {
        needBiomes.remove(def.id());
        needStructures.remove(def.id());
        String ctx = "quête « " + def.id() + " » (necessite)";
        if (!def.needBiomes().isEmpty()) {
            var reg = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME);
            Set<NamespacedKey> keys = new HashSet<>();
            for (String s : def.needBiomes()) {
                NamespacedKey key = NamespacedKey.fromString(s);
                if (key == null || reg.get(key) == null) {
                    problem(ctx + " : biome inconnu « " + s + " »");
                    return false;
                }
                keys.add(key);
            }
            needBiomes.put(def.id(), keys);
        }
        if (!def.needStructures().isEmpty()) {
            var reg = RegistryAccess.registryAccess().getRegistry(RegistryKey.STRUCTURE);
            List<Structure> list = new ArrayList<>();
            for (String s : def.needStructures()) {
                NamespacedKey key = NamespacedKey.fromString(s);
                Structure st = key == null ? null : reg.get(key);
                if (st == null) {
                    problem(ctx + " : structure inconnue « " + s + " » (ex. mineshaft, fortress, swamp_hut)");
                    return false;
                }
                list.add(st);
            }
            needStructures.put(def.id(), list);
        }
        return true;
    }

    /** Résout les cibles d'un objectif ; null (et problème signalé) si inutilisable. */
    private @Nullable Matcher resolve(QuestDef def, QuestDef.Objective o) {
        String ctx = "quête « " + def.id() + " »";
        Set<EntityType> entities = EnumSet.noneOf(EntityType.class);
        boolean anyMonster = false;
        Set<Material> blocks = EnumSet.noneOf(Material.class);
        List<ItemSpec> items = new ArrayList<>();
        Set<NamespacedKey> biomes = new HashSet<>();
        Component autoName = null;
        switch (def.type()) {
            case LIVRER -> {
                ItemSpec spec = ItemSpec.tryParse(o.targets().get(0), plugin.getLogger(), "monde/" + def.id());
                if (spec == null) {
                    problem(ctx + " : objet inconnu « " + o.targets().get(0) + " »");
                    return null;
                }
                items.add(spec);
                autoName = spec.displayName();
            }
            case CHASSER -> {
                for (String t : o.targets()) {
                    String s = t.trim();
                    if (s.equalsIgnoreCase("@monstre") || s.equalsIgnoreCase("@monstres") || s.equalsIgnoreCase("@hostile")) {
                        anyMonster = true;
                        if (autoName == null) {
                            autoName = Component.text("Monstres");
                        }
                    } else if (s.startsWith("#")) {
                        NamespacedKey key = tagKey(s);
                        Tag<EntityType> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ENTITY_TYPES, key, EntityType.class);
                        if (tag == null) {
                            problem(ctx + " : tag de créatures inconnu « " + s + " »");
                            return null;
                        }
                        entities.addAll(tag.getValues());
                    } else {
                        EntityType type = entityType(s);
                        if (type == null) {
                            problem(ctx + " : créature inconnue « " + s + " »");
                            return null;
                        }
                        entities.add(type);
                        if (autoName == null) {
                            autoName = Component.translatable(type.translationKey());
                        }
                    }
                }
            }
            case MINER -> {
                for (String t : o.targets()) {
                    String s = t.trim();
                    if (s.startsWith("#")) {
                        NamespacedKey key = tagKey(s);
                        Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class);
                        if (tag == null) {
                            problem(ctx + " : tag de blocs inconnu « " + s + " »");
                            return null;
                        }
                        blocks.addAll(tag.getValues());
                    } else {
                        Material m = Material.matchMaterial(s);
                        if (m == null || !m.isBlock()) {
                            problem(ctx + " : bloc inconnu « " + s + " »");
                            return null;
                        }
                        blocks.add(m);
                        if (autoName == null) {
                            autoName = Component.translatable(m.translationKey());
                        }
                    }
                }
            }
            case EXPLORER -> {
                var reg = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME);
                for (String t : o.targets()) {
                    NamespacedKey key = NamespacedKey.fromString(t.trim().toLowerCase(Locale.ROOT));
                    Biome b = key == null ? null : reg.get(key);
                    if (b == null) {
                        problem(ctx + " : biome inconnu « " + t + " »");
                        return null;
                    }
                    biomes.add(key);
                    if (autoName == null) {
                        autoName = Component.translatable(b.translationKey());
                    }
                }
            }
            case COFFRES -> autoName = Component.text("Coffres de Brume");
            case PECHER -> {
                for (String t : o.targets()) {
                    ItemSpec spec = ItemSpec.tryParse(t, plugin.getLogger(), "monde/" + def.id());
                    if (spec == null) {
                        problem(ctx + " : objet de pêche inconnu « " + t + " »");
                        return null;
                    }
                    items.add(spec);
                }
                autoName = Component.text("Prises");
            }
        }
        Component name = o.name() != null && !o.name().isBlank() ? Msg.mm(o.name())
                : autoName != null ? autoName : Component.text(o.targets().isEmpty() ? "?" : o.targets().get(0));
        return new Matcher(entities, anyMonster, blocks, items, biomes, name);
    }

    private static @Nullable NamespacedKey tagKey(String s) {
        String k = s.substring(1).trim().toLowerCase(Locale.ROOT);
        return k.contains(":") ? NamespacedKey.fromString(k) : NamespacedKey.minecraft(k);
    }

    private static @Nullable EntityType entityType(String s) {
        NamespacedKey key = NamespacedKey.fromString(s.trim().toLowerCase(Locale.ROOT));
        if (key == null) {
            return null;
        }
        EntityType t = Registry.ENTITY_TYPE.get(key);
        return t == null || t == EntityType.UNKNOWN ? null : t;
    }

    // ════════════════════════════════════════════════════════════
    //  Persistance
    // ════════════════════════════════════════════════════════════

    public void load(@Nullable ConfigurationSection s) {
        active.clear();
        history.clear();
        if (s == null) {
            return;
        }
        ConfigurationSection a = s.getConfigurationSection("actives");
        if (a != null) {
            for (String giver : a.getKeys(false)) {
                QuestState st = QuestState.fromMap(a.get(giver));
                if (st != null) {
                    active.put(giver, st);
                }
            }
        }
        ConfigurationSection h = s.getConfigurationSection("historique");
        if (h != null) {
            for (String giver : h.getKeys(false)) {
                history.put(giver, new ArrayList<>(h.getStringList(giver)));
            }
        }
        // revalide après chargement (définitions disparues…), sans re-signaler les problèmes de quetes.yml
        dropUnknownActive();
    }

    public void save(ConfigurationSection s) {
        ConfigurationSection a = s.createSection("actives");
        for (Map.Entry<String, QuestState> e : active.entrySet()) {
            a.createSection(e.getKey(), e.getValue().toMap());
        }
        ConfigurationSection h = s.createSection("historique");
        for (Map.Entry<String, List<String>> e : history.entrySet()) {
            h.set(e.getKey(), new ArrayList<>(e.getValue()));
        }
    }

    private void dirty() {
        plugin.state().markDirty();
    }

    // ════════════════════════════════════════════════════════════
    //  Tirage des quêtes
    // ════════════════════════════════════════════════════════════

    /** Le PNJ donne-t-il des quêtes (et est-il arrivé au Sanctuaire, selon le chapitre) ? */
    public boolean isGiver(String id) {
        if (!GIVERS.contains(id)) {
            return false;
        }
        NpcConfig.NpcDef def = module.npcConfig().npc(id);
        return def != null && plugin.state().getChapter() >= def.chapterMin() && !config.forGiver(id).isEmpty();
    }

    /** Donne une quête à chaque PNJ disponible qui n'en a pas (sans annonce). */
    public void ensureQuests() {
        for (String giver : GIVERS) {
            if (isGiver(giver) && !active.containsKey(giver) && !pendingRoll.contains(giver)) {
                roll(giver, null, false);
            }
        }
    }

    /**
     * Tire une nouvelle quête pour le PNJ.
     *
     * @param exclude quête à ne surtout pas reproposer (celle qu'on passe), ou null
     * @param announce annoncer la nouvelle quête à tous
     * @return la quête tirée, ou null
     */
    public @Nullable QuestDef roll(String giver, @Nullable String exclude, boolean announce) {
        int chapter = plugin.state().getChapter();
        boolean victory = plugin.state().isVictory();
        List<QuestDef> pool = new ArrayList<>();
        for (QuestDef q : config.forGiver(giver)) {
            // après la victoire : plus de préparatifs du combat final ni de Coffres de Brume (« apres-victoire: false »)
            if (!invalid.contains(q.id()) && q.availableAt(chapter, victory)) {
                pool.add(q);
            }
        }
        QuestDef def = QuestRoller.roll(pool, chapter, history.getOrDefault(giver, List.of()), config.repeatMemory(),
                exclude, this::feasible, rnd);
        if (def == null) {
            plugin.debug().log("monde", () -> "Aucune quête possible pour " + giver + " au chapitre " + chapter);
            return null;
        }
        start(giver, def, lastHint, announce);
        return def;
    }

    /** Démarre une quête précise pour le PNJ (admin ou tirage). */
    public void start(String giver, QuestDef def, @Nullable String hint, boolean announce) {
        int[] targets = QuestRoller.targetsFor(def, plugin.state().effectiveCostMultiplier(), config.adaptAmounts());
        QuestState st = new QuestState(def.id(), targets, System.currentTimeMillis());
        st.setHint(hint);
        active.put(giver, st);
        dirty();
        plugin.debug().log("monde", () -> "Nouvelle quête pour " + giver + " : " + def.id());
        if (announce) {
            plugin.msg().broadcast(texts.get("textes.nouvelle-quete",
                            "<gray><pnj> propose une nouvelle quête : <gold>« <titre> »</gold> <dark_gray>(/quetes)"),
                    Msg.c("pnj", module.npcs().nameComponent(giver)), Msg.c("titre", Msg.mm(def.title())));
        }
    }

    /** Admin : impose une quête (l'indice de direction est calculé si le biome / la structure est trouvable). */
    public void forceStart(String giver, QuestDef def) {
        String hint = def.needsLocation() && feasible(def) ? lastHint : null;
        start(giver, def, hint, false);
    }

    /**
     * Test de faisabilité (et calcul de l'indice) : un biome à explorer doit être atteignable, et ce que la quête
     * « necessite » (biome, structure) doit exister dans la zone libérée ou à portée de la Brume.
     */
    private boolean feasible(QuestDef def) {
        lastHint = null;
        if (invalid.contains(def.id())) {
            return false;
        }
        if (!def.needsLocation()) {
            return true;
        }
        List<Matcher> ms = resolved.get(def.id());
        if (ms == null) {
            return false;
        }
        int unlocked = plugin.brume().unlockedCount();
        boolean brumeOn = plugin.brume().isEnabled();
        long now = System.currentTimeMillis();
        Feasibility cached = feasibilityCache.get(def.id());
        if (cached != null && cached.unlocked() == unlocked && cached.brumeOn() == brumeOn
                && now - cached.at() < FEASIBILITY_TTL_MS) {
            lastHint = cached.hint();
            return cached.ok();
        }
        long t0 = System.nanoTime();
        searchDeferred = false;
        List<String> hints = new ArrayList<>();
        boolean ok = true;
        Set<NamespacedKey> biomesNeeded = needBiomes.get(def.id());
        if (biomesNeeded != null && !biomesNeeded.isEmpty() && locate(biomesNeeded, true) == null) {
            ok = false; // ex. aucun chêne (donc aucune pomme) dans la zone libérée ni à portée
        }
        List<Structure> structuresNeeded = needStructures.get(def.id());
        if (ok && structuresNeeded != null && !structuresNeeded.isEmpty()) {
            String h = locateStructure(structuresNeeded);
            if (h == null) {
                ok = false; // ex. aucune mine abandonnée près de la zone libérée : pas d'araignées venimeuses
            } else if (!h.isEmpty()) {
                hints.add(h);
            }
        }
        if (ok && def.type() == QuestType.EXPLORER) {
            for (Matcher m : ms) {
                String h = locate(m.biomes(), def.insideTerritory());
                if (h == null) {
                    ok = false;
                    break;
                }
                if (!h.isEmpty()) {
                    hints.add(h);
                }
            }
        }
        String hint = ok && !hints.isEmpty() ? String.join(" ; ", hints) : null;
        boolean deferred = searchDeferred && !ok;
        if (!deferred) {
            feasibilityCache.put(def.id(), new Feasibility(unlocked, brumeOn, ok, hint, now));
        }
        boolean result = ok;
        long elapsed = (System.nanoTime() - t0) / 1_000_000;
        plugin.debug().log("monde", () -> "Recherche (biome/structure) pour " + def.id() + " : "
                + (result ? "atteignable" : deferred ? "pas encore connue (recherche au tick suivant)"
                : "écartée (introuvable ou trop loin dans la Brume)") + " en " + elapsed + " ms");
        lastHint = hint;
        return ok;
    }

    /**
     * Cherche le biome le plus proche. @return un indice (« vers le nord-est, à ~300 blocs du Sanctuaire »),
     * "" si atteignable sans indice, ou null si introuvable / hors de portée de la Brume.
     */
    private @Nullable String locate(Set<NamespacedKey> keys, boolean insideTerritoryOk) {
        BiomeWorlds.Dimension dim = BiomeWorlds.dimensionOf(keys.iterator().next().getKey());
        var reg = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME);
        List<Biome> biomes = new ArrayList<>();
        for (NamespacedKey k : keys) {
            Biome b = reg.get(k);
            if (b != null) {
                biomes.add(b);
            }
        }
        if (biomes.isEmpty()) {
            return null;
        }
        Biome[] arr = biomes.toArray(new Biome[0]);
        switch (dim) {
            case END -> {
                return ""; // l'île de l'End n'a pas besoin d'indice : le portail est au Sanctuaire
            }
            case NETHER -> {
                World nether = null;
                for (World w : Bukkit.getWorlds()) {
                    if (w.getEnvironment() == World.Environment.NETHER) {
                        nether = w;
                        break;
                    }
                }
                if (nether == null) {
                    return null;
                }
                Location c = nether.getWorldBorder().getCenter();
                Location center = new Location(nether, c.getX(), 64, c.getZ());
                int radius = (int) Math.max(128, Math.min(config.explorerSearchRadius(), nether.getWorldBorder().getSize() / 2));
                SearchFind f = findBiome(nether, center, radius, arr);
                if (f == null || f.found() == null) {
                    return null; // introuvable (ou recherche remise au tick suivant)
                }
                return texts.get("textes.indice-nether", "quelque part dans les Terres Brûlées");
            }
            default -> {
                World w = plugin.brume().overworld();
                Location origin = plugin.sanctuary().isBuilt() ? plugin.sanctuary().spawn() : w.getSpawnLocation();
                SearchFind f = findBiome(w, origin, config.explorerSearchRadius(), arr);
                if (f == null || f.found() == null) {
                    return null; // introuvable (ou recherche remise au tick suivant)
                }
                Location found = f.found();
                int cx = ChunkKey.blockToChunk(found.getBlockX());
                int cz = ChunkKey.blockToChunk(found.getBlockZ());
                if (plugin.brume().isEnabled()) {
                    if (plugin.brume().isUnlocked(cx, cz)) {
                        if (!insideTerritoryOk) {
                            return null; // déjà dans la zone libérée : trop facile
                        }
                    } else if (distanceToTerritory(cx, cz) > config.explorerMaxChunks()) {
                        return null; // trop loin dans la Brume : la quête coûterait plus qu'elle ne rapporte
                    }
                }
                double dx = found.getX() - origin.getX();
                double dz = found.getZ() - origin.getZ();
                return texts.get("textes.indice-direction", "<direction>, à environ <distance> blocs du Sanctuaire")
                        .replace("<direction>", Compass.towards(dx, dz))
                        .replace("<distance>", String.valueOf(Compass.roundedDistance(dx, dz)));
            }
        }
    }

    /**
     * Cherche la structure la plus proche du Sanctuaire (Overworld). @return un indice de direction, "" si elle est
     * dans la zone libérée, ou null si introuvable / trop loin dans la Brume.
     */
    private @Nullable String locateStructure(List<Structure> structures) {
        World w = plugin.brume().overworld();
        Location origin = plugin.sanctuary().isBuilt() ? plugin.sanctuary().spawn() : w.getSpawnLocation();
        int radiusChunks = Math.max(4, config.explorerSearchRadius() >> 4);
        if (plugin.brume().isEnabled()) {
            // inutile de chercher plus loin que la zone libérée + la portée admise : recherche bien plus rapide
            int ocx = ChunkKey.blockToChunk(origin.getBlockX());
            int ocz = ChunkKey.blockToChunk(origin.getBlockZ());
            int extent = 0;
            for (long key : plugin.brume().unlockedView()) {
                extent = Math.max(extent, Math.max(Math.abs(ChunkKey.x(key) - ocx), Math.abs(ChunkKey.z(key) - ocz)));
            }
            radiusChunks = Math.min(radiusChunks, extent + config.explorerMaxChunks() + 1);
        }
        Location best = null;
        for (Structure s : structures) {
            SearchFind f = findStructure(w, origin, s, radiusChunks);
            if (f == null || f.found() == null) {
                continue; // aucune à portée (ou recherche remise au tick suivant)
            }
            Location l = f.found();
            if (best == null || l.distanceSquared(origin) < best.distanceSquared(origin)) {
                best = l;
            }
        }
        if (best == null) {
            return null;
        }
        int cx = ChunkKey.blockToChunk(best.getBlockX());
        int cz = ChunkKey.blockToChunk(best.getBlockZ());
        if (plugin.brume().isEnabled() && !plugin.brume().isUnlocked(cx, cz)
                && distanceToTerritory(cx, cz) > config.explorerMaxChunks()) {
            return null; // trop loin dans la Brume
        }
        // même dans la zone libérée, l'indice aide : une mine abandonnée se cache sous terre
        double dx = best.getX() - origin.getX();
        double dz = best.getZ() - origin.getZ();
        return texts.get("textes.indice-structure", "<direction>, à environ <distance> blocs du Sanctuaire")
                .replace("<direction>", Compass.towards(dx, dz))
                .replace("<distance>", String.valueOf(Compass.roundedDistance(dx, dz)));
    }

    // ── recherches coûteuses : mémorisées, et au plus une par tick ──

    /** Biome le plus proche de {@code origin} (mémorisé) ; null si la recherche est remise au tick suivant. */
    private @Nullable SearchFind findBiome(World w, Location origin, int radius, Biome[] biomes) {
        List<String> names = new ArrayList<>();
        for (Biome b : biomes) {
            names.add(b.getKey().getKey());
        }
        names.sort(null);
        String key = w.getName() + "|" + origin.getBlockX() + "," + origin.getBlockZ() + "|" + radius + "|" + String.join(",", names);
        SearchFind f = biomeFinds.get(key);
        if (f != null) {
            return f;
        }
        if (Bukkit.getCurrentTick() == lastSearchTick) {
            deferSearch(() -> {
                if (!biomeFinds.containsKey(key)) {
                    biomeFinds.put(key, searchBiome(w, origin, radius, biomes, names));
                }
            });
            return null;
        }
        f = searchBiome(w, origin, radius, biomes, names);
        biomeFinds.put(key, f);
        return f;
    }

    private SearchFind searchBiome(World w, Location origin, int radius, Biome[] biomes, List<String> names) {
        lastSearchTick = Bukkit.getCurrentTick();
        long t0 = System.nanoTime();
        Location found = null;
        try {
            BiomeSearchResult r = w.locateNearestBiome(origin, radius, biomes);
            found = r == null ? null : r.getLocation();
        } catch (RuntimeException ex) {
            problem("recherche de biome impossible : " + ex);
        }
        logSearch("biome " + String.join("/", names), radius + " blocs", found, t0);
        return new SearchFind(radius, found);
    }

    /** Structure la plus proche de {@code origin} (mémorisée) ; null si la recherche est remise au tick suivant. */
    private @Nullable SearchFind findStructure(World w, Location origin, Structure s, int radiusChunks) {
        SearchFind f = structureFinds.get(s);
        // trouvée : elle reste la plus proche ; rien trouvé : seulement si le rayon n'a pas grandi depuis
        if (f != null && (f.found() != null || f.radius() >= radiusChunks)) {
            return f;
        }
        if (Bukkit.getCurrentTick() == lastSearchTick) {
            deferSearch(() -> {
                SearchFind g = structureFinds.get(s);
                if (g == null || (g.found() == null && g.radius() < radiusChunks)) {
                    structureFinds.put(s, searchStructure(w, origin, s, radiusChunks));
                }
            });
            return null;
        }
        f = searchStructure(w, origin, s, radiusChunks);
        structureFinds.put(s, f);
        return f;
    }

    private SearchFind searchStructure(World w, Location origin, Structure s, int radiusChunks) {
        lastSearchTick = Bukkit.getCurrentTick();
        long t0 = System.nanoTime();
        Location found = null;
        try {
            StructureSearchResult r = w.locateNearestStructure(origin, s, radiusChunks, false);
            found = r == null ? null : r.getLocation();
        } catch (RuntimeException ex) {
            problem("recherche de structure impossible : " + ex);
        }
        NamespacedKey key = RegistryAccess.registryAccess().getRegistry(RegistryKey.STRUCTURE).getKey(s);
        logSearch("structure " + (key == null ? "?" : key.getKey()), radiusChunks + " chunks", found, t0);
        return new SearchFind(radiusChunks, found);
    }

    private void logSearch(String what, String radius, @Nullable Location found, long t0) {
        long ms = (System.nanoTime() - t0) / 1_000_000;
        plugin.debug().log("monde", () -> "Recherche de " + what + " (rayon " + radius + ") : "
                + (found == null ? "aucune" : "trouvée en " + found.getBlockX() + " " + found.getBlockZ()) + " en " + ms + " ms");
    }

    /** Une recherche a déjà eu lieu pendant ce tick : celle-ci passera à l'un des ticks suivants (une par tick). */
    private void deferSearch(Runnable search) {
        searchDeferred = true;
        if (deferredSearches.size() < 64) {
            deferredSearches.add(search);
        }
        if (!deferredScheduled) {
            deferredScheduled = true;
            Bukkit.getScheduler().runTaskLater(plugin, this::runDeferredSearch, 1L);
        }
    }

    private void runDeferredSearch() {
        deferredScheduled = false;
        if (Bukkit.getCurrentTick() != lastSearchTick) {
            Runnable r = deferredSearches.poll();
            if (r != null) {
                try {
                    r.run();
                } catch (RuntimeException ex) {
                    problem("recherche différée en échec : " + ex);
                }
            }
        }
        if (!deferredSearches.isEmpty()) {
            deferredScheduled = true;
            Bukkit.getScheduler().runTaskLater(plugin, this::runDeferredSearch, 1L);
        }
    }

    /** Distance (en chunks, Manhattan) entre un chunk et le chunk libéré le plus proche. */
    private int distanceToTerritory(int cx, int cz) {
        int best = Integer.MAX_VALUE;
        for (long key : plugin.brume().unlockedView()) {
            int d = Math.abs(ChunkKey.x(key) - cx) + Math.abs(ChunkKey.z(key) - cz);
            if (d < best) {
                best = d;
            }
        }
        return best;
    }

    // ════════════════════════════════════════════════════════════
    //  Accès
    // ════════════════════════════════════════════════════════════

    public @Nullable QuestState active(String giver) {
        return active.get(giver);
    }

    public @Nullable QuestDef activeDef(String giver) {
        QuestState st = active.get(giver);
        return st == null ? null : config.get(st.questId());
    }

    public QuestConfig config() {
        return config;
    }

    public Set<String> invalidQuests() {
        return Set.copyOf(invalid);
    }

    /** Le PNJ attend-il des objets (quête « livrer » en cours) ? */
    public boolean hasDelivery(String giver) {
        QuestDef def = activeDef(giver);
        return def != null && def.type() == QuestType.LIVRER;
    }

    // ════════════════════════════════════════════════════════════
    //  Progression
    // ════════════════════════════════════════════════════════════

    /** Seuls les joueurs en survie / aventure font avancer les quêtes (pas de triche en créatif). */
    private static boolean counts(@Nullable Player p) {
        return p != null && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
    }

    /** Avance l'objectif i de la quête du PNJ ; gère retour visuel, contribution et achèvement. */
    private void advance(String giver, QuestState st, QuestDef def, int i, int amount, @Nullable Player who) {
        if (plugin.state().isResetPending()) {
            return; // partie remise à zéro : les quêtes sont figées jusqu'au redémarrage (tout repart de zéro)
        }
        int added = st.add(i, amount, who == null ? null : who.getUniqueId());
        if (added <= 0) {
            return;
        }
        dirty();
        if (who != null) {
            int pts = added * config.contributionPerUnit();
            if (pts > 0) {
                plugin.state().addContribution(who.getUniqueId(), who.getName(), pts);
            }
            List<Matcher> ms = resolved.get(def.id());
            Component name = ms != null && i < ms.size() ? ms.get(i).name() : Component.text("?");
            plugin.msg().actionBar(who, texts.get("textes.progression",
                            "<gold><icone></gold> <pnj> <dark_gray>·</dark_gray> <white><objectif></white> <gray>: <yellow><n></yellow>/<t>"),
                    Msg.p("icone", def.type().icon()), Msg.c("pnj", module.npcs().nameComponent(giver)),
                    Msg.c("objectif", name), Msg.p("n", st.progress(i)), Msg.p("t", st.target(i)));
        }
        if (st.isComplete()) {
            complete(giver, who);
        }
    }

    /** Applique un événement à toutes les quêtes actives d'un type. */
    private void forEachObjective(QuestType type, Player who, java.util.function.BiPredicate<Matcher, Integer> test, int amount) {
        for (Map.Entry<String, QuestState> e : new ArrayList<>(active.entrySet())) {
            QuestState st = e.getValue();
            QuestDef def = config.get(st.questId());
            if (def == null || def.type() != type) {
                continue;
            }
            List<Matcher> ms = resolved.get(def.id());
            if (ms == null) {
                continue;
            }
            for (int i = 0; i < ms.size() && i < st.objectives(); i++) {
                if (!st.objectiveDone(i) && test.test(ms.get(i), i)) {
                    advance(e.getKey(), st, def, i, amount, who);
                    if (!active.containsKey(e.getKey())) {
                        break; // quête terminée
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        Player killer = dead.getKiller();
        if (!counts(killer) || dead instanceof Player) {
            return;
        }
        CreatureSpawnEvent.SpawnReason reason = dead.getEntitySpawnReason();
        if (reason != null && ignoredReasons.contains(reason)) {
            return;
        }
        forEachObjective(QuestType.CHASSER, killer, (m, i) -> m.matchesEntity(dead), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block b = event.getBlockPlaced();
        if (!trackedPlacements.contains(b.getType())) {
            return;
        }
        PersistentDataContainer pdc = b.getChunk().getPersistentDataContainer();
        int[] arr = pdc.get(placedKey, PersistentDataType.INTEGER_ARRAY);
        pdc.set(placedKey, PersistentDataType.INTEGER_ARRAY,
                PlacedBlocks.add(arr, PlacedBlocks.pack(b.getX(), b.getY(), b.getZ()), PlacedBlocks.MAX_PER_CHUNK));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        Material type = b.getType();
        if (trackedPlacements.contains(type)) {
            PersistentDataContainer pdc = b.getChunk().getPersistentDataContainer();
            int[] arr = pdc.get(placedKey, PersistentDataType.INTEGER_ARRAY);
            int packed = PlacedBlocks.pack(b.getX(), b.getY(), b.getZ());
            if (PlacedBlocks.contains(arr, packed)) {
                int[] next = PlacedBlocks.remove(arr, packed);
                if (next.length == 0) {
                    pdc.remove(placedKey);
                } else {
                    pdc.set(placedKey, PersistentDataType.INTEGER_ARRAY, next);
                }
                return; // bloc posé par un joueur : ne compte pas
            }
        }
        Player p = event.getPlayer();
        if (!counts(p)) {
            return;
        }
        forEachObjective(QuestType.MINER, p, (m, i) -> m.blocks().contains(type), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        movePlaced(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        movePlaced(event.getBlocks(), event.getDirection());
    }

    /**
     * Un piston pousse ou tire des blocs (positions d'avant le mouvement ; {@code dir} = sens du mouvement) : un
     * minerai posé par un joueur reste « posé » à sa nouvelle place (sinon : toucher de soie + piston = quête
     * « miner » sans fin avec un seul minerai).
     */
    private void movePlaced(List<Block> blocks, BlockFace dir) {
        if (trackedPlacements.isEmpty() || blocks.isEmpty()) {
            return;
        }
        World w = blocks.get(0).getWorld();
        List<int[]> moved = new ArrayList<>();
        List<int[]> broken = new ArrayList<>();
        for (Block b : blocks) {
            if (!trackedPlacements.contains(b.getType())) {
                continue;
            }
            int[] arr = b.getChunk().getPersistentDataContainer().get(placedKey, PersistentDataType.INTEGER_ARRAY);
            if (PlacedBlocks.contains(arr, PlacedBlocks.pack(b.getX(), b.getY(), b.getZ()))) {
                (b.getPistonMoveReaction() == PistonMoveReaction.BREAK ? broken : moved).add(new int[]{b.getX(), b.getY(), b.getZ()});
            }
        }
        if (moved.isEmpty() && broken.isEmpty()) {
            return;
        }
        Map<Long, int[]> changed = PlacedBlocks.shift(key -> placedIn(w, key), moved, broken,
                dir.getModX(), dir.getModY(), dir.getModZ(), PlacedBlocks.MAX_PER_CHUNK);
        for (Map.Entry<Long, int[]> e : changed.entrySet()) {
            int cx = ChunkKey.x(e.getKey());
            int cz = ChunkKey.z(e.getKey());
            if (!w.isChunkLoaded(cx, cz)) {
                continue; // un piston ne pousse pas dans un chunk non chargé
            }
            PersistentDataContainer pdc = w.getChunkAt(cx, cz).getPersistentDataContainer();
            if (e.getValue().length == 0) {
                pdc.remove(placedKey);
            } else {
                pdc.set(placedKey, PersistentDataType.INTEGER_ARRAY, e.getValue());
            }
        }
        plugin.debug().log("monde", () -> "Piston (" + dir + ") : suivi des blocs posés mis à jour (déplacés : "
                + moved.size() + ", cassés : " + broken.size() + ")");
    }

    /** Positions mémorisées d'un chunk chargé (null si aucune ou chunk non chargé). */
    private @Nullable int[] placedIn(World w, long chunkKey) {
        int cx = ChunkKey.x(chunkKey);
        int cz = ChunkKey.z(chunkKey);
        if (!w.isChunkLoaded(cx, cz)) {
            return null;
        }
        return w.getChunkAt(cx, cz).getPersistentDataContainer().get(placedKey, PersistentDataType.INTEGER_ARRAY);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH || !counts(event.getPlayer())) {
            return;
        }
        ItemStack caught = event.getCaught() instanceof Item it ? it.getItemStack() : null;
        forEachObjective(QuestType.PECHER, event.getPlayer(), (m, i) -> caught == null || m.matchesItem(caught), 1);
    }

    /** Vérification périodique des quêtes « explorer » (biome où se trouve chaque Éveillé). */
    public void checkExploration() {
        boolean any = false;
        for (QuestState st : active.values()) {
            QuestDef def = config.get(st.questId());
            if (def != null && def.type() == QuestType.EXPLORER) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!counts(p)) {
                continue;
            }
            Location l = p.getLocation();
            NamespacedKey biome = p.getWorld().getBiome(l.getBlockX(), l.getBlockY(), l.getBlockZ()).getKey();
            forEachObjective(QuestType.EXPLORER, p, (m, i) -> m.biomes().contains(biome), 1);
        }
    }

    /** Un Coffre de Brume vient d'être ouvert pour la première fois. */
    public void onBrumeChestOpened(Player p) {
        if (counts(p)) {
            forEachObjective(QuestType.COFFRES, p, (m, i) -> true, 1);
        }
    }

    /**
     * Remise des objets d'une quête « livrer » au PNJ (il faut être près de lui).
     *
     * @return nombre d'objets remis
     */
    public int deliver(Player p, String giver) {
        QuestState st = active.get(giver);
        QuestDef def = st == null ? null : config.get(st.questId());
        if (def == null || def.type() != QuestType.LIVRER) {
            module.dialogues().noQuest(p, giver);
            return 0;
        }
        if (plugin.state().isResetPending()) {
            // partie remise à zéro : rien n'est pris (la quête disparaîtra au redémarrage)
            plugin.msg().send(p, resetText());
            return 0;
        }
        Entity npc = module.npcs().entity(giver);
        double max = module.npcConfig().giveDistance();
        if (npc == null || !npc.getWorld().equals(p.getWorld()) || npc.getLocation().distanceSquared(p.getLocation()) > max * max) {
            plugin.msg().send(p, texts.get("textes.trop-loin", "<gray><pnj> est trop loin : approche-toi pour lui remettre les objets."),
                    Msg.c("pnj", module.npcs().nameComponent(giver)));
            return 0;
        }
        if (!counts(p)) {
            plugin.msg().send(p, texts.get("textes.mode-jeu", "<gray>Les quêtes se font en survie."));
            return 0;
        }
        List<Matcher> ms = resolved.get(def.id());
        if (ms == null) {
            return 0;
        }
        int total = 0;
        Component summary = Component.empty();
        for (int i = 0; i < ms.size() && i < st.objectives(); i++) {
            if (st.objectiveDone(i)) {
                continue;
            }
            int taken = ms.get(i).items().get(0).take(p.getInventory(), st.remaining(i));
            if (taken <= 0) {
                continue;
            }
            if (total > 0) {
                summary = summary.append(Component.text(", "));
            }
            summary = summary.append(Component.text(taken + " × ")).append(ms.get(i).name());
            total += taken;
            advanceQuiet(st, i, taken, p);
        }
        if (total == 0) {
            module.dialogues().say(p, giver, List.of(texts.pick("textes.rien-a-livrer",
                    "Tu n'as rien de ce qu'il me faut. Regarde la liste : /quetes", rnd)), null);
            return 0;
        }
        Sounds.play(p, "minecraft:entity.item.pickup", Sound.Source.PLAYER, 0.8f, 1.2f);
        plugin.msg().send(p, texts.get("textes.livraison", "<green>Tu remets à <pnj> : <white><objets></white>."),
                Msg.c("pnj", module.npcs().nameComponent(giver)), Msg.c("objets", summary));
        if (st.isComplete()) {
            complete(giver, p);
        } else {
            module.dialogues().say(p, giver, List.of(texts.pick("textes.merci-livraison",
                    "Merci ! Il m'en manque encore un peu.", rnd)), () -> showDetails(p, giver));
        }
        return total;
    }

    /** Avancement sans message d'action (livraisons : un récapitulatif est affiché à la place). */
    private void advanceQuiet(QuestState st, int i, int amount, Player who) {
        int added = st.add(i, amount, who.getUniqueId());
        if (added > 0) {
            dirty();
            int pts = added * config.contributionPerUnit();
            if (pts > 0) {
                plugin.state().addContribution(who.getUniqueId(), who.getName(), pts);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Achèvement et récompenses
    // ════════════════════════════════════════════════════════════

    /** Termine la quête du PNJ : récompenses, annonces, nouvelle quête après un court délai. */
    public void complete(String giver, @Nullable Player finisher) {
        QuestState st = active.remove(giver);
        if (st == null) {
            return;
        }
        QuestDef def = config.get(st.questId());
        dirty();
        if (def == null) {
            return;
        }
        int chapter = plugin.state().getChapter();
        int lueurs = lueursFor(def, chapter);
        if (lueurs > 0) {
            plugin.state().addLueurs(lueurs);
        }
        // participants en ligne (le finisseur au moins)
        List<Player> online = new ArrayList<>();
        for (UUID u : st.contributors().keySet()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) {
                online.add(p);
            }
        }
        if (online.isEmpty() && finisher != null) {
            online.add(finisher);
        }
        List<ItemStack> items = new ArrayList<>();
        Consumer<String> warn = msg -> problem("récompense de « " + def.id() + " » : " + msg);
        for (ItemDef d : def.reward().items()) {
            ItemStack it = Items.create(d, warn);
            if (it != null) {
                items.add(it);
            }
        }
        List<Player> itemReceivers = new ArrayList<>(online);
        if (config.itemRewardMode() == QuestConfig.ItemRewardMode.MEILLEUR && !online.isEmpty()) {
            UUID top = st.topContributor();
            Player best = top == null ? null : Bukkit.getPlayer(top);
            itemReceivers = List.of(best != null ? best : online.get(0));
        }
        for (Player p : online) {
            if (def.reward().xp() > 0) {
                p.giveExp(def.reward().xp());
            }
        }
        if (!items.isEmpty()) {
            for (Player p : itemReceivers) {
                Items.give(p, items.stream().map(ItemStack::clone).toList());
            }
        }
        if (def.reward().contribution() > 0) {
            for (UUID u : st.contributors().keySet()) {
                plugin.state().addContribution(u, plugin.state().nameOf(u), def.reward().contribution());
            }
        }
        QuestRoller.remember(history.computeIfAbsent(giver, k -> new ArrayList<>()), def.id(),
                Math.max(config.repeatMemory(), 1) * 3);

        // annonces
        TagResolver r = TagResolver.resolver(Msg.c("pnj", module.npcs().nameComponent(giver)),
                Msg.c("titre", Msg.mm(def.title())), Msg.c("recompense", rewardComponent(def, lueurs, items)),
                Msg.p("participants", participants(st)));
        plugin.msg().broadcast(texts.get("textes.quete-accomplie",
                "<gold><bold>✦ Quête accomplie !</bold></gold> <white>« <titre> »</white> <gray>pour <pnj>"), r);
        if (def.completion() != null && !def.completion().isBlank()) {
            module.dialogues().broadcastLine(giver, def.completion());
        }
        plugin.msg().broadcast(texts.get("textes.quete-recompense",
                "<gray>Récompense : <recompense> <dark_gray>— merci à <white><participants></white>"), r);
        Sounds.playAll("minecraft:ui.toast.challenge_complete", Sound.Source.MASTER, 0.6f, 1.1f);
        if (plugin.progression() != null) {
            plugin.progression().refreshHud();
        }

        // nouvelle quête après un petit délai
        pendingRoll.add(giver);
        String done = def.id();
        boolean victoryAtCompletion = plugin.state().isVictory();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pendingRoll.remove(giver);
            if (!active.containsKey(giver) && isGiver(giver)) {
                roll(giver, done, announceNextQuest(plugin.state().isResetPending(), victoryAtCompletion,
                        plugin.state().isVictory()));
            }
        }, Math.max(1, config.newQuestDelaySeconds()) * 20L);
    }

    /**
     * La quête suivante, tirée quelques secondes après l'achèvement, est-elle annoncée à tous ? Non si la partie a été
     * remise à zéro entre-temps (tout repart au redémarrage), ni si la victoire est arrivée pendant l'attente (son
     * récit a la parole ; la nouvelle quête est dans /quetes). Logique pure, testée.
     */
    public static boolean announceNextQuest(boolean resetPending, boolean victoryAtCompletion, boolean victoryNow) {
        return !resetPending && (victoryAtCompletion || !victoryNow);
    }

    /**
     * Victoire : une quête en cours qui n'a plus de sens une fois la Brume vaincue (« apres-victoire: false » :
     * préparatifs du combat final, Coffres de Brume qui n'apparaissent plus) laisse la place à une autre, sans
     * annonce (le récit de la victoire a la parole ; la nouvelle quête est dans /quetes).
     */
    public void onVictory() {
        for (String giver : GIVERS) {
            QuestState st = active.get(giver);
            QuestDef def = st == null ? null : config.get(st.questId());
            if (def == null || def.afterVictory()) {
                continue;
            }
            active.remove(giver);
            dirty();
            QuestRoller.remember(history.computeIfAbsent(giver, k -> new ArrayList<>()), def.id(),
                    Math.max(config.repeatMemory(), 1) * 3);
            QuestDef next = isGiver(giver) && !pendingRoll.contains(giver) ? roll(giver, def.id(), false) : null;
            plugin.debug().log("monde", () -> "Victoire : quête « " + def.id() + " » de " + giver + " remplacée par "
                    + (next == null ? "aucune" : "« " + next.id() + " »"));
        }
    }

    /** Admin : abandonne la quête du PNJ et en tire une autre. */
    public @Nullable QuestDef skip(String giver) {
        QuestState st = active.remove(giver);
        dirty();
        String exclude = st == null ? null : st.questId();
        if (exclude != null) {
            QuestRoller.remember(history.computeIfAbsent(giver, k -> new ArrayList<>()), exclude,
                    Math.max(config.repeatMemory(), 1) * 3);
        }
        return roll(giver, exclude, true);
    }

    private String participants(QuestState st) {
        List<String> names = new ArrayList<>();
        st.contributors().entrySet().stream()
                .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
                .limit(5)
                .forEach(e -> names.add(plugin.state().nameOf(e.getKey())));
        if (names.isEmpty()) {
            return texts.get("textes.les-eveilles", "les Éveillés");
        }
        int more = st.contributors().size() - names.size();
        return String.join(", ", names) + (more > 0 ? " +" + more : "");
    }

    /** Lueurs que rapporte la quête maintenant (voir {@link #lueursReward}). */
    private int lueursFor(QuestDef def, int chapter) {
        return lueursReward(def.lueursAt(chapter, config.bonusLueursPerChapter()), plugin.state().isVictory(),
                plugin.state().isResetPending());
    }

    /**
     * Lueurs d'une récompense de quête : aucune après la victoire (la Brume est vaincue, elles ne libèrent plus rien :
     * la récompense ne les annonce donc plus) ni pendant une remise à zéro (elles ne seraient pas comptées).
     */
    public static int lueursReward(int lueurs, boolean victory, boolean resetPending) {
        return victory || resetPending ? 0 : Math.max(0, lueurs);
    }

    private Component rewardComponent(QuestDef def, int lueurs, List<ItemStack> items) {
        List<Component> parts = new ArrayList<>();
        if (lueurs > 0) {
            parts.add(Msg.mm(texts.get("textes.recompense-lueurs", "<yellow><n> Lueur<s> ✦</yellow>"),
                    Msg.p("n", lueurs), Msg.p("s", lueurs > 1 ? "s" : "")));
        }
        if (def.reward().xp() > 0) {
            parts.add(Msg.mm(texts.get("textes.recompense-xp", "<green><n> XP</green>"), Msg.p("n", def.reward().xp())));
        }
        if (!items.isEmpty()) {
            parts.add(Items.describe(items).colorIfAbsent(NamedTextColor.AQUA));
        }
        if (parts.isEmpty()) {
            return Component.text("la gratitude des Gardiens", NamedTextColor.GRAY);
        }
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                out = out.append(Component.text(", ", NamedTextColor.GRAY));
            }
            out = out.append(parts.get(i));
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Affichage
    // ════════════════════════════════════════════════════════════

    /** Option « Quête » d'un dialogue : le PNJ présente sa quête, puis le détail s'affiche. */
    public void present(Player p, String giver) {
        if (frozenFor(p, giver)) {
            return;
        }
        QuestDef def = activeDef(giver);
        if (def == null) {
            module.dialogues().noQuest(p, giver);
            return;
        }
        List<String> lines = def.intro() == null || def.intro().isBlank() ? List.of() : List.of(def.intro());
        module.dialogues().say(p, giver, lines, () -> showDetails(p, giver));
    }

    /**
     * Partie remise à zéro (jusqu'au redémarrage) : les quêtes sont figées, leur avancement ne bougera plus ; on le
     * dit (« …reprendront après le redémarrage du serveur ») au lieu de montrer la quête, puis les options.
     *
     * @return true si c'est le cas (rien d'autre à montrer)
     */
    private boolean frozenFor(Player p, String giver) {
        if (!plugin.state().isResetPending()) {
            return false;
        }
        plugin.msg().send(p, resetText());
        module.dialogues().sendOptions(p, giver);
        return true;
    }

    /** Détail de la quête (objectifs, récompense), bouton « Donner » pour une livraison, puis les options. */
    private void showDetails(Player p, String giver) {
        if (frozenFor(p, giver)) {
            return;
        }
        QuestDef def = activeDef(giver);
        if (def == null) {
            module.dialogues().sendOptions(p, giver);
            return;
        }
        for (Component c : describe(giver)) {
            p.sendMessage(c);
        }
        if (def.type() == QuestType.LIVRER) {
            Component give = module.dialogues().option("donner", NamedTextColor.GREEN, pl -> deliver(pl, giver));
            p.sendMessage(Component.text("  ➥ ", NamedTextColor.DARK_GRAY).append(give)
                    .append(Msg.mm(texts.get("textes.astuce-livraison",
                                    " <dark_gray>(ou accroupi + clic droit sur <pnj>)"),
                            Msg.c("pnj", module.npcs().nameComponent(giver)))));
        }
        module.dialogues().sendOptions(p, giver);
    }

    /** Lignes décrivant la quête active du PNJ (titre, objectifs, récompense, indice). */
    public List<Component> describe(String giver) {
        List<Component> out = new ArrayList<>();
        QuestState st = active.get(giver);
        QuestDef def = st == null ? null : config.get(st.questId());
        if (def == null) {
            return out;
        }
        int chapter = plugin.state().getChapter();
        List<Matcher> ms = resolved.getOrDefault(def.id(), List.of());
        out.add(Msg.mm(texts.get("textes.quete-titre", "<gold><icone></gold> <pnj> <dark_gray>—</dark_gray> <gold><bold><titre></bold></gold>"),
                Msg.p("icone", def.type().icon()), Msg.c("pnj", module.npcs().nameComponent(giver)),
                Msg.c("titre", Msg.mm(def.title()))));
        if (def.description() != null && !def.description().isBlank()) {
            out.add(Msg.mm("  <gray><d>", Msg.c("d", Msg.mm(def.description()))));
        }
        for (int i = 0; i < st.objectives(); i++) {
            Component name = i < ms.size() ? ms.get(i).name() : Component.text("?");
            boolean done = st.objectiveDone(i);
            out.add(Msg.mm(texts.get("textes.quete-objectif", "  <marque> <white><objectif></white> <gray>: <n>/<t></gray> <barre>"),
                    Msg.c("marque", done ? Component.text("✔", NamedTextColor.GREEN) : Component.text("•", NamedTextColor.GRAY)),
                    Msg.c("objectif", name), Msg.p("n", st.progress(i)), Msg.p("t", st.target(i)),
                    Msg.c("barre", bar((double) st.progress(i) / st.target(i)))));
        }
        List<ItemStack> items = new ArrayList<>();
        for (ItemDef d : def.reward().items()) {
            ItemStack it = Items.create(d, x -> { });
            if (it != null) {
                items.add(it);
            }
        }
        out.add(Msg.mm(texts.get("textes.quete-recompense-prevue", "  <gray>Récompense : <recompense>"),
                Msg.c("recompense", rewardComponent(def, lueursFor(def, chapter), items))));
        if (st.hint() != null && !st.hint().isBlank()) {
            out.add(Msg.mm(texts.get("textes.quete-indice", "  <dark_aqua>🧭 Indice : <aqua><indice>"),
                    Msg.p("indice", st.hint())));
        }
        return out;
    }

    private static Component bar(double fraction) {
        int total = 10;
        int full = (int) Math.round(Math.max(0, Math.min(1, fraction)) * total);
        return Component.text("▰".repeat(full), NamedTextColor.GOLD)
                .append(Component.text("▱".repeat(total - full), NamedTextColor.DARK_GRAY));
    }

    /** /quetes : toutes les quêtes en cours. */
    public void sendOverview(CommandSender to) {
        plugin.msg().send(to, texts.get("textes.liste-titre", "<gold><bold>Quêtes des Gardiens</bold></gold> <dark_gray>(progression commune)"));
        if (plugin.state().isResetPending()) {
            // partie remise à zéro : les quêtes de l'ancienne partie sont figées, puis oubliées au redémarrage
            plugin.msg().raw(to, " " + resetText());
            return;
        }
        boolean any = false;
        for (String giver : GIVERS) {
            if (!isGiver(giver) || !active.containsKey(giver)) {
                continue;
            }
            any = true;
            for (Component c : describe(giver)) {
                to.sendMessage(c);
            }
        }
        if (!any) {
            plugin.msg().raw(to, texts.get("textes.liste-vide", " <gray>Aucune quête pour le moment. Les Gardiens réfléchissent…"));
        } else {
            plugin.msg().raw(to, texts.get("textes.liste-astuce",
                    " <dark_gray>Parle aux Gardiens du Sanctuaire (clic droit) pour en savoir plus."));
        }
    }

    /** Lignes de diagnostic. */
    public List<String> diagnostics() {
        List<String> out = new ArrayList<>();
        for (String giver : GIVERS) {
            QuestState st = active.get(giver);
            String name = module.npcs().displayName(giver);
            if (st == null) {
                out.add(name + " : aucune quête" + (isGiver(giver) ? "" : " (pas encore au Sanctuaire)"));
            } else {
                int n = st.contributors().size();
                out.add(name + " : « " + st.questId() + " » " + Math.round(st.fraction() * 100) + " %"
                        + " (" + (n == 0 ? "aucun participant" : n + " participant" + (n > 1 ? "s" : "")) + ")");
            }
        }
        return out;
    }
}
