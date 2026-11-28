package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.BrumeService;
import fr.leqg.core.ChunkKey;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La carte de la Brume (/brume, ou depuis le menu du Cœur) : grille 9×5 de chunks centrée sur le joueur
 * (ou sur le Sanctuaire hors de l'Overworld), nord en haut. Un clic sur un chunk de frontière dépense une
 * Lueur (avec confirmation par second clic si configuré). Aucun objet ne peut être pris dans ce menu.
 */
final class BrumeMap implements Listener {

    /** État d'une carte ouverte (un par joueur). */
    static final class Holder implements InventoryHolder {
        final UUID viewer;
        int centerX;
        int centerZ;
        long confirmKey;
        long confirmUntil;
        Inventory inventory;

        Holder(UUID viewer, int centerX, int centerZ) {
            this.viewer = viewer;
            this.centerX = centerX;
            this.centerZ = centerZ;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    private final BrumeModule module;
    private final LeqgPlugin plugin;
    private final Map<UUID, Holder> open = new HashMap<>();

    BrumeMap(BrumeModule module) {
        this.module = module;
        this.plugin = module.plugin();
    }

    // ════════════════════════════════════════════════════════════
    //  Ouverture / rendu
    // ════════════════════════════════════════════════════════════

    void open(Player p) {
        int[] c = defaultCenter(p);
        Holder h = new Holder(p.getUniqueId(), c[0], c[1]);
        h.inventory = Bukkit.createInventory(h, MapLayout.SIZE, Msg.mm("<#5B6070>🌫 Carte de la Brume"));
        render(p, h);
        p.openInventory(h.inventory);
        open.put(p.getUniqueId(), h);
        module.play(p, "minecraft:item.book.page_turn", 0.8f, 1.0f);
    }

    /** Chunk du joueur dans l'Overworld, sinon le Sanctuaire. */
    private int[] defaultCenter(Player p) {
        Location l = p.getLocation();
        if (module.territory().isOverworld(l.getWorld())) {
            return new int[]{l.getBlockX() >> 4, l.getBlockZ() >> 4};
        }
        return module.sanctuaryChunk();
    }

    /**
     * Redessine toutes les cartes ouvertes (libération d'un chunk, Lueurs qui changent…). Partie remise à zéro : elles
     * se ferment (la carte de l'ancienne partie n'a plus de sens ; /brume répond alors que la Brume est suspendue).
     */
    void refreshAll() {
        if (open.isEmpty()) {
            return;
        }
        if (plugin.state().isResetPending()) {
            closeAll();
            return;
        }
        for (Holder h : new ArrayList<>(open.values())) {
            Player p = Bukkit.getPlayer(h.viewer);
            if (p == null || !(p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder cur) || cur != h) {
                open.remove(h.viewer);
                continue;
            }
            render(p, h);
        }
    }

    void closeAll() {
        for (Holder h : new ArrayList<>(open.values())) {
            Player p = Bukkit.getPlayer(h.viewer);
            if (p != null && p.getOpenInventory().getTopInventory().getHolder(false) == h) {
                p.closeInventory();
            }
        }
        open.clear();
    }

    void forget(UUID id) {
        open.remove(id);
    }

    private void render(Player viewer, Holder h) {
        Inventory inv = h.inventory;
        BrumeService brume = plugin.brume();
        boolean enabled = brume.isEnabled();
        int lueurs = plugin.state().getLueurs();
        int[] sanct = module.sanctuaryChunk();
        Location vl = viewer.getLocation();
        boolean viewerInOverworld = module.territory().isOverworld(vl.getWorld());
        long viewerChunk = viewerInOverworld ? ChunkKey.of(vl.getBlockX() >> 4, vl.getBlockZ() >> 4) : Long.MIN_VALUE;
        Map<Long, List<String>> playersByChunk = playersByChunk(viewer);
        long now = System.currentTimeMillis();

        for (int slot = 0; slot < MapLayout.GRID_SLOTS; slot++) {
            int cx = h.centerX + MapLayout.dx(slot);
            int cz = h.centerZ + MapLayout.dz(slot);
            long key = ChunkKey.of(cx, cz);
            inv.setItem(slot, cell(viewer, cx, cz, enabled, lueurs, sanct, key == viewerChunk,
                    playersByChunk.getOrDefault(key, List.of()), h.confirmKey == key && now < h.confirmUntil));
        }
        renderBottom(inv, h, lueurs, brume.unlockedCount(), viewerInOverworld);
    }

    private Map<Long, List<String>> playersByChunk(Player viewer) {
        Map<Long, List<String>> out = new HashMap<>();
        World w = module.territory().overworld();
        if (w == null) {
            return out;
        }
        for (Player p : w.getPlayers()) {
            if (p.equals(viewer) || !viewer.canSee(p)) {
                continue;
            }
            Location l = p.getLocation();
            out.computeIfAbsent(ChunkKey.of(l.getBlockX() >> 4, l.getBlockZ() >> 4), k -> new ArrayList<>()).add(p.getName());
        }
        return out;
    }

    private ItemStack cell(Player viewer, int cx, int cz, boolean enabled, int lueurs, int[] sanct, boolean here,
                           List<String> others, boolean confirming) {
        BrumeService brume = plugin.brume();
        boolean free = !enabled || brume.isUnlocked(cx, cz);
        boolean isSanct = cx == sanct[0] && cz == sanct[1] && plugin.sanctuary().isBuilt();
        boolean frontier = enabled && !free && brume.isFrontier(cx, cz);

        List<Component> lore = new ArrayList<>();
        lore.add(line("<dark_gray>Chunk <x>, <z> · blocs <bx1> → <bx2>, <bz1> → <bz2>",
                Msg.p("x", cx), Msg.p("z", cz), Msg.p("bx1", cx * 16), Msg.p("bx2", cx * 16 + 15),
                Msg.p("bz1", cz * 16), Msg.p("bz2", cz * 16 + 15)));
        String where = Compass.locative(cx - sanct[0], cz - sanct[1]);
        if (where != null) {
            int dist = Math.max(Math.abs(cx - sanct[0]), Math.abs(cz - sanct[1]));
            lore.add(line("<gray><w> du Sanctuaire, à <d> chunk<s>", Msg.p("w", capitalize(where)),
                    Msg.p("d", dist), Msg.p("s", dist > 1 ? "s" : "")));
        }
        if (free || frontier) {
            lore.add(line("<gray>Biome : <white><b>", Msg.c("b", module.biomeName(cx, cz))));
        }
        if (!others.isEmpty()) {
            lore.add(line("<aqua>Ici : <white><n>", Msg.p("n", String.join(", ", others))));
        }

        if (here) {
            List<Component> l2 = new ArrayList<>();
            l2.add(line(free ? "<green>Terre libérée" : "<gray>Dans la Brume <dark_gray>(bypass)"));
            l2.addAll(lore);
            if (isSanct) {
                l2.add(line("<light_purple>Le Sanctuaire est ici."));
            }
            ItemStack head = icon(Material.PLAYER_HEAD, "<gold><bold>Tu es ici", l2, false);
            head.editMeta(SkullMeta.class, m -> m.setPlayerProfile(viewer.getPlayerProfile()));
            return head;
        }
        if (isSanct) {
            List<Component> l2 = new ArrayList<>();
            l2.add(line("<gray>Le refuge des Gardiens, où bat le Cœur."));
            l2.addAll(lore);
            return icon(Material.BEACON, "<light_purple><bold>Le Sanctuaire", l2, false);
        }
        if (free) {
            return icon(Material.LIME_STAINED_GLASS_PANE, enabled ? "<green>Terre libérée" : "<green>Terre libre", lore, false);
        }
        if (frontier) {
            if (confirming) {
                lore.add(Component.empty());
                lore.add(line("<green><bold>Clique encore pour confirmer"));
                lore.add(line("<gray>Coût : <yellow>1 Lueur</yellow> <dark_gray>(vous en avez <l>)", Msg.p("l", lueurs)));
                return icon(Material.LIME_DYE, "<green><bold>✔ Repousser la Brume ici ?", lore, true);
            }
            lore.add(Component.empty());
            if (lueurs >= BrumeService.LUEUR_COST_PER_CHUNK) {
                lore.add(line("<yellow>▶ Clic : dépenser 1 Lueur <dark_gray>(<l> disponible<s>)",
                        Msg.p("l", lueurs), Msg.p("s", lueurs > 1 ? "s" : "")));
            } else {
                lore.add(line("<red>Il vous faut 1 Lueur <dark_gray>— faites une offrande au Cœur"));
            }
            return icon(Material.YELLOW_STAINED_GLASS_PANE, "<yellow>Brume — libérable", lore, lueurs > 0);
        }
        List<Component> l2 = new ArrayList<>(lore);
        l2.add(line("<dark_gray>La Brume est trop épaisse : libère d'abord un chunk voisin."));
        return icon(Material.GRAY_STAINED_GLASS_PANE, "<gray>Brume épaisse", l2, false);
    }

    private void renderBottom(Inventory inv, Holder h, int lueurs, int unlocked, boolean viewerInOverworld) {
        // Brume dissipée (victoire, ou « leqg brume off ») : toute la carte est libre, les Lueurs ne servent plus ici
        ItemStack lu = icon(Material.GLOWSTONE_DUST, "<yellow><bold>✦ Lueurs de l'équipe : <n>", plugin.brume().isEnabled()
                ? List.of(line("<gray>1 Lueur = 1 chunk repris à la Brume."),
                line("<gray>Les offrandes au Cœur en rapportent."),
                line("<dark_gray>Chunks libérés : <c>", Msg.p("c", unlocked)))
                : List.of(line("<gray>La Brume s'est dissipée :"), line("<gray>tout Valbrume est libre."),
                line("<dark_gray>Chunks libérés : <c>", Msg.p("c", unlocked))), lueurs > 0, Msg.p("n", lueurs));
        lu.setAmount(Math.max(1, Math.min(64, lueurs)));
        inv.setItem(MapLayout.SLOT_LUEURS, lu);
        inv.setItem(MapLayout.SLOT_FILLER, filler());
        int step = module.cfg().mapStep;
        List<Component> navLore = List.of(line("<gray>Clic : <white><s> chunks</white> · Maj+clic : une page",
                Msg.p("s", step)));
        inv.setItem(MapLayout.SLOT_WEST, icon(Material.ARROW, "<white>◀ Ouest", navLore, false));
        inv.setItem(MapLayout.SLOT_NORTH, icon(Material.ARROW, "<white>▲ Nord", navLore, false));
        inv.setItem(MapLayout.SLOT_SOUTH, icon(Material.ARROW, "<white>▼ Sud", navLore, false));
        inv.setItem(MapLayout.SLOT_EAST, icon(Material.ARROW, "<white>▶ Est", navLore, false));
        inv.setItem(MapLayout.SLOT_CENTER, icon(Material.COMPASS,
                viewerInOverworld ? "<aqua>⌖ Recentrer sur toi" : "<aqua>⌖ Recentrer sur le Sanctuaire",
                List.of(line("<dark_gray>Centre actuel : chunk <x>, <z>", Msg.p("x", h.centerX), Msg.p("z", h.centerZ))),
                false));
        inv.setItem(MapLayout.SLOT_LEGEND, icon(Material.BOOK, "<gold>Légende", plugin.brume().isEnabled() ? List.of(
                line("<green>■ <gray>Terre libérée"),
                line("<yellow>■ <gray>Brume libérable <dark_gray>(1 Lueur)"),
                line("<dark_gray>■ <gray>Brume épaisse <dark_gray>(trop loin)"),
                line("<gold>☺ <gray>Toi · <light_purple>✧ <gray>le Sanctuaire"),
                line("<gray>Le nord est en haut, l'est à droite."))
                : List.of(
                line("<green>■ <gray>Terre libre <dark_gray>(la Brume s'est dissipée)"),
                line("<gold>☺ <gray>Toi · <light_purple>✧ <gray>le Sanctuaire"),
                line("<gray>Le nord est en haut, l'est à droite.")), false));
        inv.setItem(MapLayout.SLOT_CLOSE, icon(Material.BARRIER, "<red>✖ Fermer", List.of(), false));
    }

    // ════════════════════════════════════════════════════════════
    //  Clics
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) {
            return;
        }
        e.setCancelled(true); // rien ne sort, rien n'entre
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) {
            return;
        }
        int slot = e.getRawSlot();
        int step = e.isShiftClick() ? -1 : module.cfg().mapStep;
        switch (slot) {
            case MapLayout.SLOT_WEST -> move(p, h, step < 0 ? -MapLayout.COLS : -step, 0);
            case MapLayout.SLOT_EAST -> move(p, h, step < 0 ? MapLayout.COLS : step, 0);
            case MapLayout.SLOT_NORTH -> move(p, h, 0, step < 0 ? -MapLayout.ROWS : -step);
            case MapLayout.SLOT_SOUTH -> move(p, h, 0, step < 0 ? MapLayout.ROWS : step);
            case MapLayout.SLOT_CENTER -> {
                int[] c = defaultCenter(p);
                h.centerX = c[0];
                h.centerZ = c[1];
                click(p);
                render(p, h);
            }
            case MapLayout.SLOT_CLOSE -> p.closeInventory();
            default -> {
                if (MapLayout.isGrid(slot)) {
                    clickCell(p, h, h.centerX + MapLayout.dx(slot), h.centerZ + MapLayout.dz(slot));
                }
            }
        }
    }

    private void move(Player p, Holder h, int dx, int dz) {
        h.centerX += dx;
        h.centerZ += dz;
        click(p);
        render(p, h);
    }

    private void click(Player p) {
        module.play(p, "minecraft:ui.button.click", 0.5f, 1.2f);
    }

    private void clickCell(Player p, Holder h, int cx, int cz) {
        BrumeService brume = plugin.brume();
        if (plugin.state().isResetPending()) {
            plugin.msg().send(p, BrumeModule.SUSPENDED); // (la carte se ferme au prochain rafraîchissement)
            return;
        }
        if (!brume.isEnabled() || brume.isUnlocked(cx, cz)) {
            module.debug(() -> p.getName() + " (carte) : clic sur le chunk " + cx + ", " + cz + " ignoré ("
                    + (brume.isEnabled() ? "déjà libre" : "Brume dissipée") + ")");
            return;
        }
        if (!brume.isFrontier(cx, cz)) {
            module.debug(() -> p.getName() + " (carte) : chunk " + cx + ", " + cz
                    + " pas libérable (Brume épaisse : il ne touche aucun chunk libéré)");
            module.play(p, "minecraft:entity.villager.no", 0.5f, 1.0f);
            return;
        }
        long key = ChunkKey.of(cx, cz);
        long now = System.currentTimeMillis();
        BrumeConfig cfg = module.cfg();
        if (cfg.mapConfirm && (h.confirmKey != key || now >= h.confirmUntil)) {
            h.confirmKey = key;
            h.confirmUntil = now + cfg.mapConfirmMs;
            module.debug(() -> p.getName() + " (carte) : 1er clic sur le chunk " + cx + ", " + cz
                    + ", confirmation demandée (" + cfg.mapConfirmMs / 1000 + " s)");
            module.play(p, "minecraft:block.note_block.pling", 0.6f, 1.6f);
            render(p, h);
            return;
        }
        h.confirmKey = 0;
        h.confirmUntil = 0;
        BrumeService.UnlockResult result = brume.tryUnlockWithLueur(p, cx, cz);
        module.sendUnlockResult(p, cx, cz, "carte", result);
        render(p, h);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder(false) instanceof Holder h) {
            open.remove(h.viewer, h);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Icônes
    // ════════════════════════════════════════════════════════════

    private static Component line(String mm, TagResolver... r) {
        return Msg.mm(mm, r).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static ItemStack icon(Material m, String name, List<Component> lore, boolean glint, TagResolver... r) {
        ItemStack it = ItemStack.of(m);
        Component title = Msg.mm(name, r).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        it.editMeta(meta -> {
            meta.displayName(title);
            if (!lore.isEmpty()) {
                meta.lore(lore);
            }
            if (glint) {
                meta.setEnchantmentGlintOverride(true);
            }
        });
        Keys.markCustom(it);
        return it;
    }

    private static ItemStack filler() {
        ItemStack it = ItemStack.of(Material.BLACK_STAINED_GLASS_PANE);
        it.editMeta(meta -> meta.setHideTooltip(true));
        Keys.markCustom(it);
        return it;
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
