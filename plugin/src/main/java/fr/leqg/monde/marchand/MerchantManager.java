package fr.leqg.monde.marchand;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.ChunkKey;
import fr.leqg.core.Msg;
import fr.leqg.monde.Items;
import fr.leqg.monde.MondeModule;
import fr.leqg.monde.Texts;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.util.DayPhase;
import fr.leqg.monde.util.ItemDef;
import io.papermc.paper.event.player.PlayerPurchaseEvent;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.view.MerchantView;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Orvin le marchand ambulant : visites (à l'aube, à partir du chapitre 2, jusqu'au crépuscule),
 * marchandises tirées au hasard selon le chapitre et ce qui manque dans la zone libérée, stock commun
 * à l'équipe pour la durée de la visite.
 *
 * <p>Chaque joueur reçoit sa propre fenêtre d'échange ({@code Bukkit.createMerchant()}), construite à partir
 * du stock commun ; chaque achat est vérifié et décompté ({@link PlayerPurchaseEvent}).</p>
 */
public final class MerchantManager implements Listener {

    /** Une fenêtre d'échange ouverte : le marchand virtuel et l'offre de chaque ligne. */
    private record Session(Merchant merchant, List<String> offerIds) {
    }

    private final LeqgPlugin plugin;
    private final MondeModule module;
    private final Random rnd = new Random();
    private MerchantConfig config;
    private Texts texts;

    private boolean present;
    private long arrivalDay = -1;
    private long lastVisitDay = Long.MIN_VALUE;
    private boolean firstVisitDue;
    /** Offres de la visite en cours (dans l'ordre d'affichage) → nombre d'échanges déjà faits. */
    private final LinkedHashMap<String, Integer> stockUsed = new LinkedHashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();

    public MerchantManager(LeqgPlugin plugin, MondeModule module, MerchantConfig config, Texts texts) {
        this.plugin = plugin;
        this.module = module;
        this.config = config;
        this.texts = texts;
    }

    public void setConfig(MerchantConfig config, Texts texts) {
        this.config = config;
        this.texts = texts;
    }

    // ════════════════════════════════════════════════════════════
    //  Persistance
    // ════════════════════════════════════════════════════════════

    public void load(@Nullable ConfigurationSection s) {
        stockUsed.clear();
        if (s == null) {
            return;
        }
        present = s.getBoolean("present", false);
        arrivalDay = s.getLong("jour-arrivee", -1);
        lastVisitDay = s.contains("derniere-visite") ? s.getLong("derniere-visite") : Long.MIN_VALUE;
        firstVisitDue = s.getBoolean("premiere-visite-due", false);
        ConfigurationSection st = s.getConfigurationSection("stock");
        if (st != null) {
            for (String id : st.getKeys(false)) {
                stockUsed.put(id, Math.max(0, st.getInt(id)));
            }
        }
        if (present && stockUsed.isEmpty()) {
            present = false; // visite corrompue : Orvin repartira proprement
        }
    }

    public void save(ConfigurationSection s) {
        s.set("present", present);
        s.set("jour-arrivee", arrivalDay);
        if (lastVisitDay != Long.MIN_VALUE) {
            s.set("derniere-visite", lastVisitDay);
        }
        s.set("premiere-visite-due", firstVisitDue);
        ConfigurationSection st = s.createSection("stock");
        for (Map.Entry<String, Integer> e : stockUsed.entrySet()) {
            st.set(e.getKey(), e.getValue());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Visites
    // ════════════════════════════════════════════════════════════

    public boolean isPresent() {
        return present;
    }

    private static long dayOf(World w) {
        return Math.floorDiv(w.getFullTime(), DayPhase.DAY_LENGTH);
    }

    /** L'aube se lève : Orvin vient-il ? */
    public void onDawn(World w) {
        if (!config.enabled() || present || !plugin.sanctuary().isBuilt()) {
            return;
        }
        long day = dayOf(w);
        long since = lastVisitDay == Long.MIN_VALUE ? Long.MAX_VALUE / 2 : day - lastVisitDay;
        boolean visit = MerchantRules.shouldVisit(plugin.state().getChapter(), config.minChapter(),
                firstVisitDue && config.firstVisitGuaranteed(), since, config.guaranteeAfterDays(),
                config.probability(), rnd.nextDouble());
        plugin.debug().log("monde", () -> "Aube : visite d'Orvin " + (visit ? "OUI" : "non") + " (jours sans visite : "
                + (since > 100000 ? "jamais venu" : since) + ")");
        if (visit) {
            arrive(true);
        }
    }

    /**
     * Le soleil se couche : Orvin s'en va. Partie remise à zéro (en attendant le redémarrage) : il part sans un mot,
     * son « au revoir » parlerait de la Brume de l'ancienne partie après l'annonce de la remise à zéro.
     */
    public void onDusk(World w) {
        if (present) {
            depart(!plugin.state().isResetPending());
        }
    }

    /** Le chapitre change : la première visite est promise dès l'ouverture du chapitre d'Orvin. */
    public void onChapterChange(int oldChapter, int newChapter) {
        if (oldChapter < config.minChapter() && newChapter >= config.minChapter() && lastVisitDay == Long.MIN_VALUE) {
            firstVisitDue = true;
            plugin.state().markDirty();
        }
    }

    /**
     * Orvin arrive au Sanctuaire avec de nouvelles marchandises.
     *
     * @return false si impossible (Sanctuaire pas construit, rien à vendre, déjà là)
     */
    public boolean arrive(boolean announce) {
        if (present || !plugin.sanctuary().isBuilt()) {
            return false;
        }
        int chapter = plugin.state().getChapter();
        List<OfferDef> drawn = MerchantRules.drawOffers(config.offers(), chapter, config.offerCount(),
                territoryBiomes(), config.missingBiomeFactor(), config.presentBiomeFactor(), rnd);
        if (drawn.isEmpty()) {
            plugin.debug().problem("monde", "marchand.yml : aucune offre disponible au chapitre " + chapter);
            return false;
        }
        stockUsed.clear();
        for (OfferDef o : drawn) {
            stockUsed.put(o.id(), 0);
        }
        present = true;
        firstVisitDue = false;
        arrivalDay = dayOf(plugin.brume().overworld());
        plugin.state().markDirty();
        module.npcs().maintain(NpcConfig.MARCHAND);
        if (announce) {
            plugin.msg().broadcast(texts.pick("textes.arrivee",
                    "<gold>🛒 Orvin le marchand ambulant</gold> <yellow>est arrivé au Sanctuaire !</yellow> <gray>Il repartira au crépuscule.", rnd));
            playToAll(texts.get("sons.arrivee", "minecraft:entity.wandering_trader.yes"), 1f);
        }
        plugin.debug().log("monde", () -> "Orvin arrive avec : " + String.join(", ", stockUsed.keySet()));
        return true;
    }

    /** Orvin repart (fenêtres d'échange fermées, PNJ retiré). */
    public void depart(boolean announce) {
        if (!present) {
            return;
        }
        for (Map.Entry<UUID, Session> e : new ArrayList<>(sessions.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && p.getOpenInventory().getTopInventory() instanceof MerchantInventory mi
                    && mi.getMerchant() == e.getValue().merchant()) {
                p.closeInventory();
            }
        }
        sessions.clear();
        present = false;
        lastVisitDay = dayOf(plugin.brume().overworld());
        stockUsed.clear();
        plugin.state().markDirty();
        module.npcs().despawn(NpcConfig.MARCHAND);
        if (announce) {
            // après la victoire, la Brume n'est plus là : Orvin reprend simplement la route
            boolean victory = plugin.state().isVictory();
            String farewell = victory
                    ? texts.pick("textes.apres-victoire.au-revoir",
                    "Bon ! La journée s'achève et la route m'attend. À la prochaine, les Éveillés !", rnd)
                    : texts.pick("textes.au-revoir",
                    "Bon ! La journée s'achève et la Brume m'appelle. À la prochaine, les Éveillés !", rnd);
            module.dialogues().broadcastLine(NpcConfig.MARCHAND, farewell);
            plugin.msg().broadcast(victory
                    ? texts.get("textes.apres-victoire.depart", "<gray>Orvin remballe son bric-à-brac et reprend la route…")
                    : texts.get("textes.depart", "<gray>Orvin remballe son bric-à-brac et disparaît dans la Brume…"));
        }
    }

    /** Biomes présents dans la zone libérée (échantillon au centre de chaque chunk libéré). */
    private Set<String> territoryBiomes() {
        Set<String> out = new HashSet<>();
        World w = plugin.brume().overworld();
        int n = 0;
        for (long key : plugin.brume().unlockedView()) {
            int x = (ChunkKey.x(key) << 4) + 8;
            int z = (ChunkKey.z(key) << 4) + 8;
            out.add(MerchantRules.normalizeBiome(w.getComputedBiome(x, 70, z).getKey().getKey()));
            out.add(MerchantRules.normalizeBiome(w.getComputedBiome(x, 20, z).getKey().getKey()));
            if (++n >= 2000) {
                break; // largement assez pour se faire une idée
            }
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Boutique
    // ════════════════════════════════════════════════════════════

    /** Ouvre la fenêtre d'échange d'Orvin pour ce joueur. */
    public void openShop(Player p) {
        if (!present) {
            plugin.msg().send(p, texts.get("textes.absent", "<gray>Orvin n'est pas au Sanctuaire en ce moment. Il passe certains matins, à l'aube."));
            return;
        }
        // l'option « Échanger » du chat reste cliquable quelques minutes : on n'achète pas à distance
        Entity orvin = module.npcs().entity(NpcConfig.MARCHAND);
        double max = Math.max(4, module.npcConfig().giveDistance());
        if (orvin == null || !orvin.getWorld().equals(p.getWorld())
                || orvin.getLocation().distanceSquared(p.getLocation()) > max * max) {
            plugin.msg().send(p, texts.get("textes.trop-loin",
                    "<gray>Approche-toi d'Orvin pour voir ses marchandises : il est au Sanctuaire jusqu'au crépuscule."));
            return;
        }
        Consumer<String> warn = msg -> plugin.debug().problem("monde", "marchand.yml : " + msg);
        List<MerchantRecipe> recipes = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Map.Entry<String, Integer> e : stockUsed.entrySet()) {
            OfferDef def = config.offer(e.getKey());
            if (def == null) {
                continue; // offre retirée de la config pendant la visite
            }
            ItemStack result = Items.create(def.result(), warn);
            if (result == null) {
                continue;
            }
            List<ItemStack> ingredients = new ArrayList<>();
            for (ItemDef d : def.price()) {
                ItemStack it = Items.create(d, warn);
                if (it != null) {
                    ingredients.add(it);
                }
            }
            if (ingredients.isEmpty()) {
                continue;
            }
            MerchantRecipe r = new MerchantRecipe(result, Math.min(e.getValue(), def.stock()), def.stock(), false, 0, 0f);
            r.setIngredients(ingredients);
            r.setIgnoreDiscounts(true);
            recipes.add(r);
            ids.add(def.id());
        }
        if (recipes.isEmpty()) {
            plugin.msg().send(p, texts.get("textes.rien-a-vendre", "<gray>Orvin fouille son sac… « Tout est parti, l'ami ! Repasse à ma prochaine visite. »"));
            return;
        }
        Merchant merchant = Bukkit.createMerchant();
        merchant.setRecipes(recipes);
        MerchantView view = MenuType.MERCHANT.builder()
                .merchant(merchant)
                .title(Msg.mm(texts.get("textes.titre-menu", "<#1e5a28>Le bric-à-brac d'Orvin")))
                .checkReachable(false)
                .build(p);
        p.openInventory(view);
        sessions.put(p.getUniqueId(), new Session(merchant, ids));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPurchase(PlayerPurchaseEvent event) {
        Session s = sessions.get(event.getPlayer().getUniqueId());
        if (s == null || event.getMerchant() != s.merchant()) {
            return;
        }
        int idx = indexOf(s.merchant(), event.getTrade());
        if (idx < 0 || idx >= s.offerIds().size()) {
            return;
        }
        String id = s.offerIds().get(idx);
        OfferDef def = config.offer(id);
        if (def == null || !present) {
            event.setCancelled(true);
            return;
        }
        int used = stockUsed.getOrDefault(id, def.stock());
        if (used >= def.stock()) {
            event.setCancelled(true); // un autre Éveillé a pris le dernier exemplaire entre-temps
            plugin.msg().send(event.getPlayer(), texts.get("textes.rupture",
                    "<gray>« Ah ! Ton ami a pris le dernier, l'ami. La vie est cruelle. » <dark_gray>(rupture de stock)"));
            return;
        }
        stockUsed.put(id, used + 1);
        plugin.state().markDirty();
        plugin.debug().log("monde", () -> event.getPlayer().getName() + " achète « " + id + " » à Orvin (" + (used + 1)
                + "/" + def.stock() + ")");
    }

    private static int indexOf(Merchant merchant, MerchantRecipe trade) {
        List<MerchantRecipe> recipes = merchant.getRecipes();
        for (int i = 0; i < recipes.size(); i++) {
            if (recipes.get(i) == trade) {
                return i;
            }
        }
        for (int i = 0; i < recipes.size(); i++) {
            MerchantRecipe r = recipes.get(i);
            if (r.getResult().equals(trade.getResult()) && r.getIngredients().equals(trade.getIngredients())) {
                return i;
            }
        }
        return -1;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Session s = sessions.get(event.getPlayer().getUniqueId());
        if (s != null && event.getInventory() instanceof MerchantInventory mi && mi.getMerchant() == s.merchant()) {
            sessions.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }

    /** Ferme toutes les fenêtres d'Orvin (arrêt du module). */
    public void closeAll() {
        for (UUID u : new ArrayList<>(sessions.keySet())) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.getOpenInventory().getTopInventory() instanceof MerchantInventory) {
                p.closeInventory();
            }
        }
        sessions.clear();
    }

    private void playToAll(String key, float pitch) {
        try {
            Sound s = Sound.sound(Key.key(key), Sound.Source.NEUTRAL, 1f, pitch);
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playSound(s);
            }
        } catch (InvalidKeyException ex) {
            plugin.debug().problem("monde", "marchand.yml : son invalide « " + key + " »");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Infos
    // ════════════════════════════════════════════════════════════

    public List<String> describe() {
        List<String> out = new ArrayList<>();
        out.add(summary(present, arrivalDay, firstVisitDue, lastVisitDay, plugin.state().isResetPending()));
        if (present) {
            for (Map.Entry<String, Integer> e : stockUsed.entrySet()) {
                OfferDef def = config.offer(e.getKey());
                out.add("  " + e.getKey() + " : " + e.getValue() + "/" + (def == null ? "?" : def.stock()) + " échangés");
            }
        }
        return out;
    }

    /**
     * Première ligne de « leqg marchand info » (logique pure, testée). Partie remise à zéro : plus aucune visite avant
     * le redémarrage (le Sanctuaire sera reconstruit), Orvin présent repart sans un mot au crépuscule, et ce qui
     * était promis ou daté dans l'ancienne partie est oublié par la nouvelle.
     *
     * @param lastVisitDay jour de la visite précédente, {@link Long#MIN_VALUE} s'il n'est jamais venu
     */
    public static String summary(boolean present, long arrivalDay, boolean firstVisitDue, long lastVisitDay,
                                 boolean resetPending) {
        if (resetPending) {
            return "Orvin : " + (present ? "au Sanctuaire jusqu'au crépuscule ou au redémarrage (arrivé le jour "
                    + arrivalDay + ")" : "en voyage") + " — partie remise à zéro : plus de visite avant le redémarrage";
        }
        return "Orvin : " + (present ? "au Sanctuaire (arrivé le jour " + arrivalDay + ")" : "en voyage")
                + (firstVisitDue ? " — première visite promise" : "")
                + (lastVisitDay == Long.MIN_VALUE ? (present ? " — sa première visite" : " — jamais venu")
                : " — visite précédente : jour " + lastVisitDay);
    }

    public MerchantConfig config() {
        return config;
    }
}
