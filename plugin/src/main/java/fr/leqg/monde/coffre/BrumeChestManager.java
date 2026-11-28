package fr.leqg.monde.coffre;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.core.event.ChunkUnlockEvent;
import fr.leqg.monde.Items;
import fr.leqg.monde.MondeModule;
import fr.leqg.monde.Sounds;
import fr.leqg.monde.Texts;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.util.ItemDef;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.data.Directional;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Coffres de Brume et Pages perdues d'Aldric.
 *
 * <ul>
 *   <li>À chaque chunk libéré avec une Lueur, une chance qu'un coffre apparaisse à sa surface
 *       (chargement du chunk asynchrone, pas de saccade), rempli selon le chapitre.</li>
 *   <li>Des étincelles blanches (END_ROD) montent du coffre tant qu'il n'a pas été ouvert.</li>
 *   <li>Première ouverture : annonce, quêtes « coffres », Lueur bonus éventuelle, et peut-être la page
 *       suivante du journal d'Aldric (1 → 10, dans l'ordre de découverte).</li>
 *   <li>Un coffre jamais ouvert ne se casse pas, ne se vide pas par une trémie et résiste aux explosions.</li>
 *   <li>Entre « leqg reset confirmer » et le redémarrage, l'ouvrir en fait aussitôt un coffre ordinaire (sans rien
 *       raconter), et un coffre prévu juste avant la remise à zéro n'est ni posé ni annoncé.</li>
 * </ul>
 */
public final class BrumeChestManager implements Listener {

    private static final BlockFace[] FACES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    /** « leqg coffre liste » et « leqg diag monde » entre « leqg reset confirmer » et le redémarrage. */
    static final String RESET_NOTE = "Partie remise à zéro : ces compteurs sont ceux de l'ancienne partie et repartent"
            + " de zéro au redémarrage ; un coffre ouvert d'ici là devient un coffre ordinaire";

    /** Un coffre pas encore ouvert. */
    private record Pending(String world, int x, int y, int z, int chapter) {
        String key() {
            return keyOf(world, x, y, z);
        }

        String serialize() {
            return world + ";" + x + ";" + y + ";" + z + ";" + chapter;
        }

        static @Nullable Pending parse(String s) {
            String[] p = s.split(";");
            if (p.length < 4) {
                return null;
            }
            try {
                return new Pending(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                        p.length >= 5 ? Integer.parseInt(p[4]) : 1);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private final LeqgPlugin plugin;
    private final MondeModule module;
    private final NamespacedKey chestKey;
    private final NamespacedKey pageKey;
    private final Random rnd = new Random();
    private ChestConfig config;
    private Texts texts;

    private final Map<String, Pending> unopened = new LinkedHashMap<>();
    private int spawnedTotal;
    private int openedTotal;
    private int pagesFound;
    private int chestsWithoutPage;
    private final List<String> pageFinders = new ArrayList<>();
    private boolean finalRewardGiven;

    public BrumeChestManager(LeqgPlugin plugin, MondeModule module, ChestConfig config, Texts texts) {
        this.plugin = plugin;
        this.module = module;
        this.config = config;
        this.texts = texts;
        this.chestKey = Keys.of("coffre_brume");
        this.pageKey = Keys.of("page_aldric");
    }

    public void setConfig(ChestConfig config, Texts texts) {
        this.config = config;
        this.texts = texts;
    }

    static String keyOf(String world, int x, int y, int z) {
        return world + ";" + x + ";" + y + ";" + z;
    }

    private static String keyOf(Block b) {
        return keyOf(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    // ════════════════════════════════════════════════════════════
    //  Persistance
    // ════════════════════════════════════════════════════════════

    public void load(@Nullable ConfigurationSection s) {
        unopened.clear();
        pageFinders.clear();
        if (s == null) {
            return;
        }
        for (String line : s.getStringList("fermes")) {
            Pending p = Pending.parse(line);
            if (p != null) {
                unopened.put(p.key(), p);
            }
        }
        spawnedTotal = s.getInt("apparus", 0);
        openedTotal = s.getInt("ouverts", 0);
        pagesFound = Math.max(0, s.getInt("pages", 0));
        chestsWithoutPage = Math.max(0, s.getInt("sans-page", 0));
        pageFinders.addAll(s.getStringList("trouveurs"));
        finalRewardGiven = s.getBoolean("recompense-finale", false);
    }

    public void save(ConfigurationSection s) {
        List<String> list = new ArrayList<>();
        for (Pending p : unopened.values()) {
            list.add(p.serialize());
        }
        s.set("fermes", list);
        s.set("apparus", spawnedTotal);
        s.set("ouverts", openedTotal);
        s.set("pages", pagesFound);
        s.set("sans-page", chestsWithoutPage);
        s.set("trouveurs", new ArrayList<>(pageFinders));
        s.set("recompense-finale", finalRewardGiven);
    }

    private void dirty() {
        plugin.state().markDirty();
    }

    // ════════════════════════════════════════════════════════════
    //  Apparition
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnlock(ChunkUnlockEvent event) {
        if (!config.causes().contains(event.getCause().name())) {
            return;
        }
        if (unopened.size() >= Math.max(1, texts.config().getInt("apparition.max-non-ouverts", 40))) {
            return; // trop de coffres en attente : on n'en rajoute pas
        }
        if (rnd.nextDouble() >= config.spawnChance()) {
            return;
        }
        World w = event.getWorld();
        int cx = event.getChunkX();
        int cz = event.getChunkZ();
        String who = event.getPlayer() == null ? null : event.getPlayer().getName();
        boolean victoryAtUnlock = plugin.state().isVictory();
        // chargement asynchrone : la carte de la Brume peut libérer un chunk lointain ; le coffre apparaît un
        // court instant après l'annonce de la libération (envoyée au tick suivant par le module Brume)
        w.getChunkAtAsync(cx, cz, true).thenAccept(chunk -> runLater(() -> {
            // la partie a pu changer pendant l'attente (SPEC §3) : après « leqg reset confirmer », le coffre serait
            // posé avec le butin du chapitre 1 et annoncé après la remise à zéro ; après la victoire, plus de coffres
            if (!spawnStillWanted(plugin.state().isResetPending(), victoryAtUnlock, plugin.state().isVictory())) {
                plugin.debug().log("monde", () -> "Coffre de Brume abandonné dans le chunk " + cx + "," + cz + " : "
                        + (plugin.state().isResetPending() ? "partie remise à zéro" : "victoire") + " pendant l'attente");
                return;
            }
            Block spot = findSpot(w, cx, cz);
            if (spot == null) {
                plugin.debug().log("monde", () -> "Pas de place pour un Coffre de Brume dans le chunk " + cx + "," + cz);
                return;
            }
            if (place(spot, plugin.state().getChapter())) {
                announceSpawn(spot, who);
            }
        })).exceptionally(t -> {
            plugin.debug().problem("monde", "Chargement du chunk " + cx + "," + cz + " impossible pour un coffre : " + t);
            return null;
        });
    }

    /**
     * Le coffre prévu à la libération d'un chunk doit-il encore être posé (et annoncé) au moment de la pose ? Jamais
     * pendant une remise à zéro, ni si la victoire est arrivée pendant l'attente (la Brume vaincue n'abandonne plus de
     * coffre). Logique pure, testée.
     *
     * @param resetPending    « leqg reset confirmer » attend le redémarrage
     * @param victoryAtUnlock la partie était déjà gagnée à la libération du chunk
     * @param victoryNow      la partie est gagnée maintenant
     */
    public static boolean spawnStillWanted(boolean resetPending, boolean victoryAtUnlock, boolean victoryNow) {
        return !resetPending && (victoryAtUnlock || !victoryNow);
    }

    /** Exécute sur le thread principal, une demi-seconde plus tard (quel que soit le thread appelant). */
    private void runLater(Runnable r) {
        if (!plugin.isEnabled()) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            try {
                r.run();
            } catch (RuntimeException ex) {
                plugin.debug().problem("monde", "Apparition d'un Coffre de Brume en échec : " + ex);
            }
        }, 10L);
    }

    /** Un emplacement en surface du chunk : sol solide, place pour ouvrir le couvercle, pas d'autre coffre collé. */
    private @Nullable Block findSpot(World w, int cx, int cz) {
        for (int attempt = 0; attempt < 24; attempt++) {
            int x = (cx << 4) + 2 + rnd.nextInt(12);
            int z = (cz << 4) + 2 + rnd.nextInt(12);
            Block ground = w.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (ground.getType() == Material.SNOW) {
                ground = ground.getRelative(BlockFace.DOWN); // couche de neige : on pose le coffre à sa place
            }
            if (ground.getY() <= w.getMinHeight() + 1 || ground.getY() >= w.getMaxHeight() - 3) {
                continue;
            }
            Material g = ground.getType();
            if (ground.isLiquid() || !g.isSolid() || Tag.LEAVES.isTagged(g) || g == Material.CHEST
                    || g == Material.TRAPPED_CHEST) {
                continue;
            }
            Block spot = ground.getRelative(BlockFace.UP);
            if (!(spot.getType().isAir() || spot.isReplaceable()) || spot.isLiquid()) {
                continue;
            }
            if (spot.getRelative(BlockFace.UP).getType().isSolid()) {
                continue;
            }
            if (hasChestNeighbour(spot) || plugin.sanctuary().isInside(spot.getLocation())) {
                continue;
            }
            return spot;
        }
        return null;
    }

    private static boolean hasChestNeighbour(Block b) {
        for (BlockFace f : FACES) {
            Material m = b.getRelative(f).getType();
            if (m == Material.CHEST || m == Material.TRAPPED_CHEST) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pose et remplit un Coffre de Brume (sans annonce).
     *
     * @return false si impossible
     */
    public boolean place(Block spot, int chapter) {
        if (!(spot.getType().isAir() || spot.isReplaceable()) || spot.isLiquid()) {
            return false; // jamais à la place d'un bloc existant (ni d'un coffre de joueur)
        }
        if (hasChestNeighbour(spot)) {
            return false; // éviterait un coffre double
        }
        spot.setType(Material.CHEST, false);
        if (spot.getBlockData() instanceof Directional d) {
            d.setFacing(FACES[rnd.nextInt(FACES.length)]);
            spot.setBlockData(d, false);
        }
        if (!(spot.getState() instanceof Chest chest)) {
            return false;
        }
        // titre de la fenêtre du coffre : sombre, lisible sur le gris clair des fenêtres (comme les titres vanilla)
        chest.customName(Msg.mm(texts.get("apparition.nom", "<#3a4a66>Coffre de Brume")));
        chest.getPersistentDataContainer().set(chestKey, PersistentDataType.INTEGER, chapter);
        fill(chest.getSnapshotInventory(), chapter);
        chest.update(true, false);
        Pending p = new Pending(spot.getWorld().getName(), spot.getX(), spot.getY(), spot.getZ(), chapter);
        unopened.put(p.key(), p);
        spawnedTotal++;
        dirty();
        plugin.debug().log("monde", () -> "Coffre de Brume posé en " + p.key() + " (chapitre " + chapter + ")");
        return true;
    }

    /** Répartit le butin au hasard dans le coffre, en gardant au moins une case libre (pour une page). */
    private void fill(Inventory inv, int chapter) {
        LootTable table = config.lootFor(chapter);
        if (table == null) {
            return;
        }
        Consumer<String> warn = msg -> plugin.debug().problem("monde", "coffres.yml (butin) : " + msg);
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) {
            free.add(i);
        }
        java.util.Collections.shuffle(free, rnd);
        int keepFree = 1;
        for (ItemDef d : table.roll(rnd)) {
            ItemStack it = Items.create(d, warn);
            if (it == null) {
                continue;
            }
            for (ItemStack part : Items.split(it)) {
                if (free.size() <= keepFree) {
                    return;
                }
                inv.setItem(free.remove(free.size() - 1), part);
            }
        }
    }

    private void announceSpawn(Block spot, @Nullable String who) {
        plugin.msg().broadcast(who == null
                        ? texts.get("textes.apparition", "<gray>La Brume, en reculant, a abandonné un <#b8c6db>Coffre de Brume</#b8c6db> vers <white><x>, <z></white>. Suivez les étincelles blanches !")
                        : texts.get("textes.apparition-joueur", "<gray>En repoussant la Brume, <white><joueur></white> a fait apparaître un <#b8c6db>Coffre de Brume</#b8c6db> vers <white><x>, <z></white> ! Suivez les étincelles blanches."),
                Msg.p("joueur", who == null ? "" : who), Msg.p("x", spot.getX()), Msg.p("z", spot.getZ()));
        Location l = spot.getLocation().add(0.5, 0.5, 0.5);
        Sounds.playAt(l, "minecraft:block.amethyst_block.resonate", Sound.Source.BLOCK, 1.5f, 0.8f);
    }

    /** Étincelles d'appel au-dessus des coffres jamais ouverts (appelé chaque seconde). */
    public void particles() {
        if (unopened.isEmpty()) {
            return;
        }
        int range = config.particleRange();
        List<String> gone = new ArrayList<>();
        for (Pending p : unopened.values()) {
            World w = Bukkit.getWorld(p.world());
            if (w == null || !w.isChunkLoaded(p.x() >> 4, p.z() >> 4)) {
                continue;
            }
            Block b = w.getBlockAt(p.x(), p.y(), p.z());
            if (b.getType() != Material.CHEST) {
                gone.add(p.key()); // coffre détruit par un admin, la commande /fill…
                continue;
            }
            Location base = b.getLocation().add(0.5, 1.1, 0.5);
            if (base.getNearbyPlayers(range).isEmpty()) {
                continue;
            }
            for (int k = 0; k < 7; k++) {
                w.spawnParticle(Particle.END_ROD, base.clone().add(0, k * 1.5, 0), 2, 0.1, 0.4, 0.1, 0.01, null, true);
            }
        }
        if (!gone.isEmpty()) {
            gone.forEach(unopened::remove);
            dirty();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Ouverture
    // ════════════════════════════════════════════════════════════

    /** Ce que fait l'ouverture d'un Coffre de Brume encore fermé. */
    public enum Opening {
        /** un spectateur jette un œil : le coffre reste à découvrir (page, Lueur et quête restent à trouver) */
        NONE,
        /**
         * partie remise à zéro : il devient tout de suite un coffre ordinaire (plus d'étincelles, il se casse, une
         * trémie le vide, une explosion l'emporte), sans annonce, page, Lueur ni quête
         */
        ORDINARY,
        /** première ouverture : annonce, quêtes « coffres », Lueur bonus éventuelle, Page d'Aldric éventuelle */
        FIRST
    }

    /** Logique pure, testée : voir {@link Opening}. */
    public static Opening opening(boolean spectator, boolean resetPending) {
        if (spectator) {
            return Opening.NONE;
        }
        return resetPending ? Opening.ORDINARY : Opening.FIRST;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player p) || unopened.isEmpty()) {
            return;
        }
        Opening kind = opening(p.getGameMode() == GameMode.SPECTATOR, plugin.state().isResetPending());
        if (kind == Opening.NONE) {
            return;
        }
        InventoryHolder h = event.getInventory().getHolder(false);
        List<Block> blocks = new ArrayList<>(2);
        if (h instanceof Chest c) {
            blocks.add(c.getBlock());
        } else if (h instanceof DoubleChest dc) {
            if (dc.getLeftSide(false) instanceof Chest l) {
                blocks.add(l.getBlock());
            }
            if (dc.getRightSide(false) instanceof Chest r) {
                blocks.add(r.getBlock());
            }
        }
        for (Block b : blocks) {
            Pending pending = unopened.remove(keyOf(b));
            if (pending == null) {
                continue;
            }
            if (kind == Opening.ORDINARY) {
                // (rien à sauvegarder : pendant une remise à zéro, la section du module reste vide)
                plugin.debug().log("monde", () -> "Coffre de Brume " + pending.key() + " ouvert par " + p.getName()
                        + " pendant la remise à zéro : désormais un coffre ordinaire");
                continue;
            }
            firstOpen(p, b, event.getInventory());
        }
    }

    private void firstOpen(Player p, Block b, Inventory inv) {
        openedTotal++;
        dirty();
        plugin.msg().broadcast(texts.get("textes.ouverture", "<gray><white><joueur></white> a ouvert un <#b8c6db>Coffre de Brume</#b8c6db>."),
                Msg.p("joueur", p.getName()));
        Location l = b.getLocation().add(0.5, 1.0, 0.5);
        b.getWorld().spawnParticle(Particle.END_ROD, l, 40, 0.3, 0.4, 0.3, 0.12);
        Sounds.playAt(l, "minecraft:block.amethyst_block.chime", Sound.Source.BLOCK, 1.2f, 1.2f);
        module.quests().onBrumeChestOpened(p);

        // une Lueur cachée dans le coffre ? (pas après la victoire : les Lueurs ne servent plus à rien ; pas pendant
        // une remise à zéro : elles ne seraient pas comptées)
        if (config.lueurAmount() > 0 && !plugin.state().isVictory() && !plugin.state().isResetPending()
                && rnd.nextDouble() < config.lueurChance()) {
            plugin.state().addLueurs(config.lueurAmount());
            plugin.msg().broadcast(texts.get("textes.lueur-bonus",
                            "<yellow>✦ Une Lueur s'échappe du coffre et file rejoindre le Cœur ! <gray>(+<n> Lueur<s>)"),
                    Msg.p("n", config.lueurAmount()), Msg.p("s", config.lueurAmount() > 1 ? "s" : ""));
            if (plugin.progression() != null) {
                plugin.progression().refreshHud();
            }
        }

        // une Page perdue d'Aldric ?
        int next = PageRules.nextPage(pagesFound, plugin.state().getChapter(), config.pageMinChapters());
        if (next <= 0) {
            return;
        }
        if (!PageRules.rollPage(config.pageChance(), chestsWithoutPage, config.pity(), rnd)) {
            chestsWithoutPage++;
            return;
        }
        ItemStack page = createPage(next);
        Map<Integer, ItemStack> left = inv.addItem(page);
        for (ItemStack it : left.values()) {
            b.getWorld().dropItemNaturally(l, it);
        }
        pagesFound = next;
        chestsWithoutPage = 0;
        pageFinders.add(p.getName());
        dirty();
        ChestConfig.PageDef def = config.page(next);
        plugin.msg().broadcast(texts.get("textes.page-trouvee",
                        "<gold>📜 <white><joueur></white> a trouvé la Page perdue d'Aldric n°<n> : <yellow>« <titre> »</yellow> <dark_gray>(<n>/<total>)"),
                Msg.p("joueur", p.getName()), Msg.p("n", next), Msg.p("total", pagesTotal()),
                Msg.p("titre", def == null ? "?" : def.title()));
        Sounds.play(p, "minecraft:item.book.page_turn", Sound.Source.PLAYER, 1f, 0.9f);
        if (pagesFound >= pagesTotal()) {
            allPagesFound(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        if (b.getType() != Material.CHEST || !unopened.containsKey(keyOf(b))) {
            return;
        }
        if (plugin.bypass().isBypassing(event.getPlayer())) {
            unopened.remove(keyOf(b));
            dirty();
            return;
        }
        event.setCancelled(true);
        // après la victoire, la Brume n'est plus là ; pendant une remise à zéro, elle est suspendue
        plugin.msg().actionBar(event.getPlayer(), plugin.state().isVictory() || plugin.state().isResetPending()
                ? texts.get("textes.casser-interdit-victoire", "<gray>Ce coffre garde encore son secret… <white>ouvre-le d'abord</white> !")
                : texts.get("textes.casser-interdit", "<gray>La Brume retient ce coffre… <white>ouvre-le d'abord</white> !"));
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!unopened.isEmpty()) {
            event.blockList().removeIf(b -> b.getType() == Material.CHEST && unopened.containsKey(keyOf(b)));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!unopened.isEmpty()) {
            event.blockList().removeIf(b -> b.getType() == Material.CHEST && unopened.containsKey(keyOf(b)));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryMoveItemEvent event) {
        if (unopened.isEmpty()) {
            return;
        }
        Location l = event.getSource().getLocation();
        if (l != null && l.getWorld() != null && unopened.containsKey(keyOf(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ()))) {
            event.setCancelled(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Pages d'Aldric
    // ════════════════════════════════════════════════════════════

    public int pagesFound() {
        return pagesFound;
    }

    public int pagesTotal() {
        return config.pages().size();
    }

    /** Admin : fixe le nombre de pages trouvées. */
    public void setPagesFound(int n) {
        pagesFound = Math.max(0, Math.min(pagesTotal(), n));
        chestsWithoutPage = 0;
        if (pagesFound < pagesTotal()) {
            finalRewardGiven = false; // le journal n'est plus complet : il pourra de nouveau être récompensé
        }
        dirty();
    }

    /** Le livre-objet d'une page (spécial LEQG : jamais accepté en offrande). */
    public ItemStack createPage(int n) {
        ChestConfig.PageDef def = config.page(n);
        ItemStack book = ItemStack.of(Material.WRITTEN_BOOK);
        String title = def == null ? "?" : def.title();
        book.editMeta(BookMeta.class, m -> {
            m.title(Component.text(clip("Page d'Aldric n°" + n, 32)));
            m.author(Component.text("Aldric"));
            m.setGeneration(BookMeta.Generation.TATTERED);
            List<Component> pages = new ArrayList<>();
            if (def != null) {
                for (String s : def.bookPages()) {
                    pages.add(Msg.mm(s));
                }
            }
            m.pages(pages);
            m.customName(Msg.mm(texts.get("pages.nom-objet", "<gold>Page perdue d'Aldric <gray>(<n>/<total>)"),
                    Msg.p("n", n), Msg.p("total", pagesTotal())).decoration(TextDecoration.ITALIC, false));
            m.lore(List.of(
                    Msg.mm("<yellow>« <t> »", Msg.p("t", title)).decoration(TextDecoration.ITALIC, false),
                    Msg.mm(texts.get("pages.lore", "<dark_gray>Elya peut te relire toutes les pages trouvées."))
                            .decoration(TextDecoration.ITALIC, false)));
        });
        Keys.markCustom(book);
        book.editPersistentDataContainer(pdc -> pdc.set(pageKey, PersistentDataType.INTEGER, n));
        return book;
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** Le carnet complet des pages trouvées (livre virtuel, ouvert sans objet). */
    public Book pagesBook() {
        List<Component> pages = new ArrayList<>();
        pages.add(Msg.mm(texts.get("pages.couverture",
                        "<dark_purple><bold>Le journal d'Aldric</bold></dark_purple>\n\n<black>Pages retrouvées : <n> sur <total>.\n\n<dark_gray><italic>« Gardez votre nom. Dites-le à voix haute. »"),
                Msg.p("n", pagesFound), Msg.p("total", pagesTotal())));
        for (int i = 1; i <= pagesFound; i++) {
            ChestConfig.PageDef def = config.page(i);
            if (def == null) {
                continue;
            }
            boolean first = true;
            for (String s : def.bookPages()) {
                Component c = Msg.mm(s);
                if (first) {
                    c = Msg.mm("<dark_red><bold><n>. <t></bold></dark_red>\n", Msg.p("n", i), Msg.p("t", def.title())).append(c);
                    first = false;
                }
                pages.add(c);
            }
        }
        return Book.book(Component.text("Journal d'Aldric"), Component.text("Aldric"), pages);
    }

    /** Option « Pages d'Aldric » d'Elya : ouvre le carnet (ou explique qu'il est vide). */
    public void openPagesBook(Player p, String npcId) {
        if (pagesFound <= 0) {
            module.dialogues().say(p, npcId, List.of(texts.get("textes.aucune-page",
                    "Nous n'avons encore aucune page d'Aldric. Elles dorment dans les Coffres de Brume… Ouvre-les, et apporte-moi ses mots.")),
                    () -> module.dialogues().sendOptions(p, npcId));
            return;
        }
        module.dialogues().say(p, npcId, List.of(texts.get("textes.lire-pages",
                "Voici ce que la Brume nous a rendu de lui. Pages retrouvées : <pages> sur <pages-total>. Lis doucement.")), null);
        p.openBook(pagesBook());
    }

    /** Les 10 pages sont réunies : récompense et annonce. {@code finder} peut être null (révélation à la victoire). */
    private void allPagesFound(@Nullable Player finder) {
        if (finalRewardGiven) {
            return;
        }
        finalRewardGiven = true;
        dirty();
        boolean victoryReveal = finder == null; // la Brume est dissipée : des Lueurs ne serviraient plus à rien
        if (config.finalLueurs() > 0 && !victoryReveal) {
            plugin.state().addLueurs(config.finalLueurs());
        }
        ItemStack carnet = carnetItem();
        Collection<? extends Player> receivers = finder != null ? List.of(finder) : Bukkit.getOnlinePlayers();
        Consumer<String> warn = msg -> plugin.debug().problem("monde", "coffres.yml (récompense finale) : " + msg);
        for (Player r : receivers) {
            List<ItemStack> gifts = new ArrayList<>();
            gifts.add(carnet.clone());
            for (ItemDef d : config.finalItems()) {
                ItemStack it = Items.create(d, warn);
                if (it != null) {
                    gifts.add(it);
                }
            }
            Items.give(r, gifts);
            if (config.finalXp() > 0) {
                r.giveExp(config.finalXp());
            }
        }
        if (victoryReveal) {
            plugin.msg().broadcast(texts.get("textes.toutes-pages-victoire",
                    "<gold><bold>📖 Le journal d'Aldric est complet !</bold></gold> <gray>Chaque Éveillé reçoit le Carnet d'Aldric."));
        } else {
            plugin.msg().broadcast(texts.get("textes.toutes-pages",
                            "<gold><bold>📖 Le journal d'Aldric est complet !</bold></gold> <gray>Les dix pages sont réunies. Le Cœur s'illumine : <yellow>+<n> Lueurs ✦</yellow>"),
                    Msg.p("n", config.finalLueurs()));
        }
        if (!victoryReveal) {
            // à la victoire, Elya a déjà parlé (une seule fois) : le journal complet se suffit à lui-même
            module.dialogues().broadcastLine(NpcConfig.ORACLE, texts.get("textes.toutes-pages-elya",
                    "Aldric… Te voilà entier, enfin. Merci, Éveillés : grâce à vous, la Brume n'aura pas eu son nom."));
        }
        Sounds.playAll("minecraft:ui.toast.challenge_complete", Sound.Source.MASTER, 0.8f, 0.9f);
        if (plugin.progression() != null) {
            plugin.progression().refreshHud();
        }
    }

    /** « Le Carnet d'Aldric » : toutes les pages reliées (objet spécial). */
    private ItemStack carnetItem() {
        Book b = pagesBook();
        ItemStack book = ItemStack.of(Material.WRITTEN_BOOK);
        book.editMeta(BookMeta.class, m -> {
            m.title(Component.text("Carnet d'Aldric"));
            m.author(Component.text("Aldric"));
            m.setGeneration(BookMeta.Generation.ORIGINAL);
            m.pages(b.pages());
            m.customName(Msg.mm("<gold><bold>Carnet d'Aldric").decoration(TextDecoration.ITALIC, false));
            m.lore(List.of(Msg.mm("<gray>Les dix pages, enfin réunies.").decoration(TextDecoration.ITALIC, false)));
            m.setEnchantmentGlintOverride(true);
        });
        Keys.markCustom(book);
        return book;
    }

    /** Pause entre « la Brume rend les derniers mots d'Aldric » et le journal complet (ticks). */
    private static final long REVEAL_PAUSE = 80L;

    /**
     * Durée (ticks) de la révélation des pages à la victoire, jusqu'à la réplique suivante ({@code step} après
     * le journal complet) ; 0 s'il ne manque aucune page.
     */
    public long victoryRevealTicks(long step) {
        return pagesFound >= pagesTotal() || pagesTotal() == 0 ? 0 : REVEAL_PAUSE + step;
    }

    /** Victoire : en se dissipant, la Brume rend les pages qui manquaient encore (une fois la révélation commencée, elle va au bout). */
    public void onVictory(BooleanSupplier still) {
        if (pagesFound >= pagesTotal() || pagesTotal() == 0 || !still.getAsBoolean()) {
            return;
        }
        int missing = pagesTotal() - pagesFound;
        pagesFound = pagesTotal();
        dirty();
        plugin.msg().broadcast(texts.get("textes.revelation",
                        "<gray><italic>En se dissipant, la Brume rend les derniers mots d'Aldric… (<pages>)"),
                Msg.p("n", missing), Msg.p("pages", missing == 1 ? "1 page retrouvée" : missing + " pages retrouvées"));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // « leqg victoire annuler » ne l'arrête pas (les pages sont rendues) ; une remise à zéro, si
            if (!plugin.state().isResetPending()) {
                allPagesFound(null);
            }
        }, REVEAL_PAUSE);
    }

    // ════════════════════════════════════════════════════════════
    //  Infos
    // ════════════════════════════════════════════════════════════

    public List<String> describe() {
        List<String> out = new ArrayList<>();
        out.add("Coffres de Brume : apparus " + spawnedTotal + ", ouverts " + openedTotal + ", en attente " + unopened.size()
                + " — Pages d'Aldric : " + pagesFound + "/" + pagesTotal()
                + (chestsWithoutPage > 0 ? " (coffres sans page : " + chestsWithoutPage + ")" : ""));
        if (plugin.state().isResetPending()) {
            out.add(RESET_NOTE);
        }
        int n = 0;
        for (Pending p : unopened.values()) {
            if (n++ >= 8) {
                out.add("  …");
                break;
            }
            out.add("  fermé : " + p.world() + " " + p.x() + " " + p.y() + " " + p.z() + " (chapitre " + p.chapter() + ")");
        }
        return out;
    }

    public int unopenedCount() {
        return unopened.size();
    }

    public ChestConfig config() {
        return config;
    }

}
