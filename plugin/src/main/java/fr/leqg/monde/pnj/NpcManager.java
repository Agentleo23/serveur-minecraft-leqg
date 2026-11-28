package fr.leqg.monde.pnj;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.monde.Items;
import fr.leqg.monde.MondeModule;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.profile.PlayerTextures;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Les Gardiens du Sanctuaire en tant qu'entités : apparition aux ancres du Sanctuaire, entretien
 * périodique (remise en place, apparence après /leqg reload), suppression des doublons (au chargement
 * des chunks et au démarrage), protection totale et clic droit → dialogue.
 *
 * <p>Les entités sont PERSISTANTES (sauvegardées avec le chunk). On mémorise l'UUID de chaque Gardien
 * dans data.yml ; toute autre entité portant le rôle {@code pnj:<id>} est un doublon et est retirée.
 * On ne fait jamais apparaître un Gardien tant que les entités de son chunk ne sont pas chargées
 * (sinon on créerait un doublon de celui qui dort encore sur le disque).</p>
 */
public final class NpcManager implements Listener {

    public static final String ROLE_PREFIX = "pnj:";
    /** Au-delà de cette distance (au carré) de son ancre, un Gardien est remis à sa place. */
    private static final double DRIFT_SQ = 0.35 * 0.35;

    private final LeqgPlugin plugin;
    private final MondeModule module;
    private NpcConfig config;
    private final Map<String, UUID> tracked = new HashMap<>();
    private final Map<UUID, Integer> appliedVersion = new HashMap<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final Map<UUID, Long> lastHit = new HashMap<>();
    /** Tick serveur du dernier clic droit de chaque joueur sur un Gardien (tous les Gardiens, Orvin compris). */
    private final Map<UUID, Integer> npcClickTick = new HashMap<>();
    private int appearanceVersion = 1;

    public NpcManager(LeqgPlugin plugin, MondeModule module, NpcConfig config) {
        this.plugin = plugin;
        this.module = module;
        this.config = config;
    }

    public void setConfig(NpcConfig config) {
        this.config = config;
        appearanceVersion++; // l'apparence sera ré-appliquée au prochain entretien
    }

    // ════════════════════════════════════════════════════════════
    //  Persistance
    // ════════════════════════════════════════════════════════════

    public void load(ConfigurationSection s) {
        tracked.clear();
        if (s == null) {
            return;
        }
        for (String id : s.getKeys(false)) {
            String v = s.getString(id);
            if (v == null) {
                continue;
            }
            try {
                tracked.put(id, UUID.fromString(v));
            } catch (IllegalArgumentException ignored) {
                // UUID corrompu : le Gardien sera recréé
            }
        }
    }

    public void save(ConfigurationSection s) {
        for (Map.Entry<String, UUID> e : tracked.entrySet()) {
            s.set(e.getKey(), e.getValue().toString());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Présence
    // ════════════════════════════════════════════════════════════

    /** Ce Gardien doit-il être au Sanctuaire en ce moment ? */
    public boolean shouldExist(String id) {
        if (!plugin.sanctuary().isBuilt()) {
            return false;
        }
        if (NpcConfig.MARCHAND.equals(id)) {
            return module.merchant() != null && module.merchant().isPresent();
        }
        NpcConfig.NpcDef def = config.npc(id);
        return def != null && plugin.state().getChapter() >= def.chapterMin();
    }

    /** Rôle PDC → identifiant du Gardien, ou null si l'entité n'est pas un Gardien. */
    public static @Nullable String npcId(@Nullable Entity e) {
        if (e == null) {
            return null;
        }
        String role = e.getPersistentDataContainer().get(Keys.ENTITY_ROLE, PersistentDataType.STRING);
        return role != null && role.startsWith(ROLE_PREFIX) ? role.substring(ROLE_PREFIX.length()) : null;
    }

    /** Entité chargée du Gardien, ou null (absent, chunk non chargé…). */
    public @Nullable Entity entity(String id) {
        UUID u = tracked.get(id);
        if (u == null) {
            return null;
        }
        Entity e = Bukkit.getEntity(u);
        return e != null && e.isValid() ? e : null;
    }

    /** Entretien de tous les Gardiens (appelé toutes les quelques secondes et après les grands événements). */
    public void maintainAll() {
        if (!plugin.sanctuary().isBuilt()) {
            return; // Sanctuaire pas encore construit : on attendra
        }
        for (String id : NpcConfig.IDS) {
            try {
                maintain(id);
            } catch (RuntimeException ex) {
                plugin.debug().problem("monde", "Entretien du PNJ " + id + " en échec : " + ex);
            }
        }
    }

    /** Entretien d'un Gardien : apparition, remise en place, retrait s'il ne doit plus être là. */
    public void maintain(String id) {
        if (!plugin.sanctuary().isBuilt()) {
            return;
        }
        Location anchor = plugin.sanctuary().npcAnchor(id);
        World w = anchor.getWorld();
        if (w == null) {
            return;
        }
        int cx = anchor.getBlockX() >> 4;
        int cz = anchor.getBlockZ() >> 4;
        if (!w.isChunkLoaded(cx, cz)) {
            return; // personne aux alentours : rien à faire (et on ne charge pas le chunk pour si peu)
        }
        Chunk chunk = w.getChunkAt(cx, cz);
        if (!chunk.isEntitiesLoaded()) {
            return; // les entités du chunk arrivent encore du disque : surtout ne pas créer de doublon
        }
        Entity e = locate(id, chunk);
        if (!shouldExist(id)) {
            if (e != null) {
                plugin.debug().log("monde", () -> "PNJ " + id + " retiré (ne doit pas être présent)");
                e.remove();
                forget(id);
            }
            return;
        }
        if (e == null) {
            spawn(id, anchor);
            return;
        }
        if (!e.getWorld().equals(w) || e.getLocation().distanceSquared(anchor) > DRIFT_SQ) {
            e.teleport(anchor);
        }
        if (appliedVersion.getOrDefault(e.getUniqueId(), 0) != appearanceVersion) {
            apply(id, e);
        }
    }

    /** Retire un Gardien (ex. départ d'Orvin) s'il est chargé ; sinon il sera retiré au chargement de son chunk. */
    public void despawn(String id) {
        Entity e = entity(id);
        if (e != null) {
            e.remove();
        }
        if (plugin.sanctuary().isBuilt()) {
            Location anchor = plugin.sanctuary().npcAnchor(id);
            World w = anchor.getWorld();
            if (w != null && w.isChunkLoaded(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4)) {
                for (Entity x : w.getChunkAt(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4).getEntities()) {
                    if (id.equals(npcId(x))) {
                        x.remove();
                    }
                }
            }
        }
        forget(id);
    }

    /** Admin : supprime tous les Gardiens chargés et les recrée à leurs ancres. @return nombre supprimé */
    public int respawnAll() {
        int removed = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (npcId(e) != null) {
                    e.remove();
                    removed++;
                }
            }
        }
        tracked.clear();
        appliedVersion.clear();
        plugin.state().markDirty();
        maintainAll();
        return removed;
    }

    /** Au démarrage : passe en revue les entités déjà chargées (doublons, Gardiens orphelins). */
    public void sweepLoaded() {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                inspect(e);
            }
        }
    }

    private void forget(String id) {
        UUID u = tracked.remove(id);
        if (u != null) {
            appliedVersion.remove(u);
            plugin.state().markDirty();
        }
    }

    /** Trouve le Gardien (UUID mémorisé, sinon dans le chunk de son ancre) et retire les doublons du chunk. */
    private @Nullable Entity locate(String id, Chunk chunk) {
        Entity e = entity(id);
        for (Entity x : chunk.getEntities()) {
            if (!id.equals(npcId(x)) || !x.isValid()) {
                continue;
            }
            if (e == null) {
                e = x;
                tracked.put(id, x.getUniqueId());
                plugin.state().markDirty();
            } else if (!x.getUniqueId().equals(e.getUniqueId())) {
                plugin.debug().log("monde", () -> "Doublon du PNJ " + id + " supprimé");
                x.remove();
            }
        }
        return e;
    }

    /** Une entité Gardien vient d'apparaître dans le monde chargé : la garder, l'adopter ou la retirer. */
    private void inspect(Entity x) {
        String id = npcId(x);
        if (id == null || !x.isValid()) {
            return;
        }
        if (!NpcConfig.IDS.contains(id)) {
            plugin.debug().log("monde", () -> "Entité de rôle inconnu pnj:" + id + " retirée");
            x.remove();
            return;
        }
        UUID known = tracked.get(id);
        if (known != null && known.equals(x.getUniqueId())) {
            return; // c'est bien lui (l'entretien vérifiera s'il doit rester)
        }
        Entity current = entity(id);
        if (current != null && !current.getUniqueId().equals(x.getUniqueId())) {
            plugin.debug().log("monde", () -> "Doublon du PNJ " + id + " supprimé au chargement du chunk");
            x.remove();
            return;
        }
        if (plugin.state().isResetPending()) {
            return; // partie remise à zéro : les Gardiens restent où ils sont, le redémarrage les remettra en place
        }
        if (shouldExist(id) && nearAnchor(x, id)) {
            tracked.put(id, x.getUniqueId()); // orphelin à sa place : on l'adopte
            plugin.state().markDirty();
        } else {
            plugin.debug().log("monde", () -> "Ancien PNJ " + id + " retiré (hors de sa place ou absent)");
            x.remove();
        }
    }

    private boolean nearAnchor(Entity e, String id) {
        if (!plugin.sanctuary().isBuilt()) {
            return false;
        }
        Location a = plugin.sanctuary().npcAnchor(id);
        return a.getWorld() != null && a.getWorld().equals(e.getWorld()) && e.getLocation().distanceSquared(a) < 9;
    }

    // ════════════════════════════════════════════════════════════
    //  Apparition et apparence
    // ════════════════════════════════════════════════════════════

    private void spawn(String id, Location anchor) {
        World w = anchor.getWorld();
        Entity e = null;
        if (!"villager".equals(config.entityType())) {
            try {
                e = w.spawn(anchor, Mannequin.class, CreatureSpawnEvent.SpawnReason.CUSTOM, m -> apply(id, m));
            } catch (Throwable t) {
                plugin.debug().problem("monde", "Mannequin impossible pour " + id + " (" + t.getClass().getSimpleName()
                        + ") : repli sur un villageois");
            }
        }
        if (e == null) {
            e = w.spawn(anchor, Villager.class, CreatureSpawnEvent.SpawnReason.CUSTOM, v -> apply(id, v));
        }
        tracked.put(id, e.getUniqueId());
        plugin.state().markDirty();
        Entity spawned = e;
        plugin.debug().log("monde", () -> "PNJ " + id + " apparu (" + spawned.getType().name().toLowerCase(Locale.ROOT)
                + ") en " + anchor.getBlockX() + " " + anchor.getBlockY() + " " + anchor.getBlockZ());
    }

    /** Applique rôle, protections, nom, apparence et équipement. Appelé avant l'ajout au monde puis à chaque reload. */
    private void apply(String id, Entity e) {
        NpcConfig.NpcDef def = config.npc(id);
        Consumer<String> warn = msg -> plugin.debug().problem("monde", "pnj.yml (" + id + ") : " + msg);
        e.getPersistentDataContainer().set(Keys.ENTITY_ROLE, PersistentDataType.STRING, ROLE_PREFIX + id);
        e.customName(nameComponent(id));
        e.setCustomNameVisible(true);
        e.setInvulnerable(true);
        e.setSilent(true);
        e.setPersistent(true);
        e.setGravity(false);
        e.setVisualFire(net.kyori.adventure.util.TriState.FALSE);
        if (e instanceof LivingEntity le) {
            le.setCanPickupItems(false);
            EntityEquipment eq = le.getEquipment();
            if (eq != null && def != null) {
                eq.clear();
                for (Map.Entry<String, NpcConfig.Worn> w : def.equipment().entrySet()) {
                    EquipmentSlot slot = slotOf(w.getKey());
                    if (slot == null) {
                        warn.accept("emplacement d'équipement inconnu « " + w.getKey() + " »");
                        continue;
                    }
                    ItemStack item = Items.worn(w.getValue(), warn);
                    if (item != null) {
                        eq.setItem(slot, item, true);
                        if (le instanceof Mob) {
                            eq.setDropChance(slot, 0f);
                        }
                    }
                }
            }
        }
        if (e instanceof Mob mob) {
            mob.setAI(false);
            mob.setPersistenceRequired(true);
        }
        if (e instanceof Mannequin m && def != null) {
            m.setImmovable(true);
            m.setDescription(def.title() == null || def.title().isBlank() ? null : Msg.mm(def.title()));
            ResolvableProfile profile = profile(def, warn);
            if (profile != null) {
                m.setProfile(profile);
            }
        }
        if (e instanceof Villager v && def != null) {
            applyVillager(v, def, warn);
        }
        appliedVersion.put(e.getUniqueId(), appearanceVersion);
    }

    private static void applyVillager(Villager v, NpcConfig.NpcDef def, Consumer<String> warn) {
        var profReg = io.papermc.paper.registry.RegistryAccess.registryAccess()
                .getRegistry(io.papermc.paper.registry.RegistryKey.VILLAGER_PROFESSION);
        var typeReg = io.papermc.paper.registry.RegistryAccess.registryAccess()
                .getRegistry(io.papermc.paper.registry.RegistryKey.VILLAGER_TYPE);
        NamespacedKey pk = NamespacedKey.fromString(def.villagerProfession().toLowerCase(Locale.ROOT));
        NamespacedKey tk = NamespacedKey.fromString(def.villagerType().toLowerCase(Locale.ROOT));
        Villager.Profession prof = pk == null ? null : profReg.get(pk);
        Villager.Type type = tk == null ? null : typeReg.get(tk);
        if (prof != null) {
            v.setProfession(prof);
            v.setVillagerLevel(5); // évite qu'il « oublie » son métier
        } else {
            warn.accept("profession de repli inconnue « " + def.villagerProfession() + " »");
        }
        if (type != null) {
            v.setVillagerType(type);
        }
        v.setRecipes(List.of());
    }

    private static @Nullable ResolvableProfile profile(NpcConfig.NpcDef def, Consumer<String> warn) {
        NpcConfig.Appearance app = def.appearance();
        String pseudo = app.playerName() == null ? "" : app.playerName().trim();
        if (!pseudo.isEmpty()) {
            if (!pseudo.matches("[A-Za-z0-9_]{1,16}")) {
                warn.accept("pseudo de skin invalide « " + pseudo + " »");
                return null;
            }
            // profil « dynamique » : la skin de ce compte est résolue par les clients
            return ResolvableProfile.resolvableProfile().name(pseudo).build();
        }
        String tex = app.texture() == null ? "" : app.texture().trim();
        if (tex.isEmpty()) {
            return null;
        }
        Key key;
        try {
            key = Key.key(tex);
        } catch (InvalidKeyException ex) {
            warn.accept("texture invalide « " + tex + " »");
            return null;
        }
        PlayerTextures.SkinModel model = "slim".equalsIgnoreCase(app.model()) || "fin".equalsIgnoreCase(app.model())
                ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC;
        return ResolvableProfile.resolvableProfile().skinPatch(p -> p.body(key).model(model)).build();
    }

    private static @Nullable EquipmentSlot slotOf(String key) {
        return switch (key) {
            case "main", "main-droite" -> EquipmentSlot.HAND;
            case "secondaire", "main-gauche" -> EquipmentSlot.OFF_HAND;
            case "tete", "tête", "casque" -> EquipmentSlot.HEAD;
            case "torse", "plastron" -> EquipmentSlot.CHEST;
            case "jambes", "jambieres", "jambières" -> EquipmentSlot.LEGS;
            case "pieds", "bottes" -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    /** Nom du Gardien en texte simple (« Elya », « Sila »…) pour les messages d'administration. */
    public String displayName(String id) {
        NpcConfig.NpcDef def = config.npc(id);
        return def == null || def.name() == null || def.name().isBlank() ? id : def.name();
    }

    /** Nom coloré du Gardien (au-dessus de sa tête et dans le chat). */
    public Component nameComponent(String id) {
        NpcConfig.NpcDef def = config.npc(id);
        String name = def == null ? id : def.name();
        TextColor color = def == null ? null : TextColor.fromHexString(def.color());
        return Component.text(name, color == null ? TextColor.color(0xFFFFFF) : color);
    }

    // ════════════════════════════════════════════════════════════
    //  Animation : les Gardiens suivent du regard les Éveillés proches
    // ════════════════════════════════════════════════════════════

    public void lookAround() {
        if (!config.lookAtPlayers() || !plugin.sanctuary().isBuilt()) {
            return;
        }
        double range = config.lookDistance();
        for (Map.Entry<String, UUID> t : new ArrayList<>(tracked.entrySet())) {
            Entity npc = Bukkit.getEntity(t.getValue());
            if (npc == null || !npc.isValid()) {
                continue;
            }
            Location eye = npc instanceof LivingEntity le ? le.getEyeLocation() : npc.getLocation();
            Player nearest = null;
            double best = range * range;
            for (Player p : npc.getLocation().getNearbyPlayers(range)) {
                if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
                    continue;
                }
                double d = p.getLocation().distanceSquared(npc.getLocation());
                if (d < best) {
                    best = d;
                    nearest = p;
                }
            }
            Location anchor = plugin.sanctuary().npcAnchor(t.getKey());
            float yaw;
            float pitch;
            if (nearest == null) {
                yaw = anchor.getYaw();
                pitch = 0f;
            } else {
                Location target = nearest.getEyeLocation();
                double dx = target.getX() - eye.getX();
                double dy = target.getY() - eye.getY();
                double dz = target.getZ() - eye.getZ();
                yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            }
            Location cur = npc.getLocation();
            if (Math.abs(wrap(cur.getYaw() - yaw)) > 2f || Math.abs(cur.getPitch() - pitch) > 2f) {
                npc.setRotation(yaw, pitch);
            }
        }
    }

    private static float wrap(float deg) {
        float d = deg % 360f;
        if (d >= 180f) {
            d -= 360f;
        }
        if (d < -180f) {
            d += 360f;
        }
        return d;
    }

    // ════════════════════════════════════════════════════════════
    //  Événements
    // ════════════════════════════════════════════════════════════

    /**
     * Clic droit sur un Gardien. En 26.3, Paper ne déclenche plus que {@link org.bukkit.event.player.PlayerInteractAtEntityEvent},
     * qui partage la liste d'écouteurs de {@link PlayerInteractEntityEvent} : ce gestionnaire reçoit donc les deux formes.
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEntityEvent event) {
        String id = npcId(event.getRightClicked());
        if (id == null) {
            return;
        }
        event.setCancelled(true);
        // le même clic arrive aussi, dans ce tick, comme un « utiliser l'objet en main » (voir onItemUseAfterNpcClick)
        npcClickTick.put(event.getPlayer().getUniqueId(), Bukkit.getCurrentTick());
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player p = event.getPlayer();
        long now = System.currentTimeMillis();
        Long last = lastClick.get(p.getUniqueId());
        if (last != null && now - last < 700) {
            return; // anti double-clic (le client envoie parfois deux paquets)
        }
        lastClick.put(p.getUniqueId(), now);
        plugin.debug().log("monde", () -> p.getName() + " parle à " + id + (p.isSneaking() ? " (accroupi)" : ""));
        module.dialogues().onClick(p, id, p.isSneaking());
    }

    /**
     * Le mannequin ne « consomme » pas le clic du côté du client : après l'interaction avec le Gardien, le client
     * envoie aussi « utiliser l'objet en main », que Paper transmet dans le même tick comme un clic droit dans le
     * vide (ou sur le bloc derrière le Gardien). Sans ce garde-fou, parler à Elya éteint le talkie-walkie, ouvre
     * le menu des fréquences par-dessus une livraison, lance un œil de l'Ender ou une perle, fait manger…
     * Seul l'objet de CE clic est bloqué (même tick ou le suivant) : le clic d'après marche normalement.
     * Pas de ignoreCancelled : Bukkit marque déjà « annulé » un clic dans le vide.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onItemUseAfterNpcClick(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Integer tick = npcClickTick.get(event.getPlayer().getUniqueId());
        if (tick == null || !sameClick(tick, Bukkit.getCurrentTick())) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        if (action == Action.RIGHT_CLICK_BLOCK) {
            event.setUseInteractedBlock(Event.Result.DENY);
        }
        plugin.debug().log("monde", () -> event.getPlayer().getName() + " : objet en main non utilisé (clic sur un Gardien, "
                + action + ", " + (event.getItem() == null ? "main vide" : event.getItem().getType().name().toLowerCase(Locale.ROOT)) + ")");
    }

    /** Le clic sur l'objet suit le clic sur le Gardien dans le même tick (ou le suivant, si les paquets se chevauchent). */
    public static boolean sameClick(int npcTick, int now) {
        return now >= npcTick && now - npcTick <= 1;
    }

    /**
     * Un coup porté à un Gardien : les entités invulnérables ne déclenchent pas d'EntityDamageEvent,
     * on intercepte donc la tentative d'attaque elle-même.
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onAttackAttempt(PrePlayerAttackEntityEvent event) {
        String id = npcId(event.getAttacked());
        if (id == null) {
            return;
        }
        event.setCancelled(true);
        Player attacker = event.getPlayer();
        plugin.debug().log("monde", () -> attacker.getName() + " frappe " + id);
        long now = System.currentTimeMillis();
        Long last = lastHit.get(attacker.getUniqueId());
        if (last == null || now - last > 3000) {
            lastHit.put(attacker.getUniqueId(), now);
            module.dialogues().onHit(attacker, id);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent event) {
        String id = npcId(event.getEntity());
        if (id == null) {
            return;
        }
        event.setCancelled(true);
        if (event.getEntity().getFireTicks() > 0) {
            event.getEntity().setFireTicks(0);
        }
        if (event instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Projectile pr
                && pr.getShooter() instanceof Player p) {
            long now = System.currentTimeMillis();
            Long last = lastHit.get(p.getUniqueId());
            if (last == null || now - last > 3000) {
                lastHit.put(p.getUniqueId(), now); // une flèche : le Gardien proteste aussi
                module.dialogues().onHit(p, id);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (npcId(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (event.getAction() != EntityPotionEffectEvent.Action.REMOVED && npcId(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (npcId(event.getEntity()) != null) {
            event.setCancelled(true); // un villageois de repli frappé par la foudre ne devient pas sorcière
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTargeted(EntityTargetEvent event) {
        if (npcId(event.getTarget()) != null) {
            event.setCancelled(true); // les zombies laissent les Gardiens tranquilles
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (npcId(e) != null) {
                // au tick suivant : on évite de retirer une entité pendant son propre chargement
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (e.isValid()) {
                        inspect(e);
                    }
                });
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastClick.remove(event.getPlayer().getUniqueId());
        lastHit.remove(event.getPlayer().getUniqueId());
        npcClickTick.remove(event.getPlayer().getUniqueId());
    }

    // ════════════════════════════════════════════════════════════
    //  Infos admin / diagnostic
    // ════════════════════════════════════════════════════════════

    /** Une ligne lisible par Gardien (pour /leqg pnj liste et /leqg diag). */
    public List<String> describe() {
        List<String> out = new ArrayList<>();
        boolean reset = plugin.state().isResetPending();
        for (String id : NpcConfig.IDS) {
            NpcConfig.NpcDef def = config.npc(id);
            String name = def == null ? id : def.name();
            Entity e = entity(id);
            String state;
            if (e != null) {
                Location l = e.getLocation();
                state = "présent (" + e.getType().name().toLowerCase(Locale.ROOT) + " #" + e.getEntityId() + ") en "
                        + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ();
            } else {
                state = unloadedState(reset, plugin.sanctuary().isBuilt(), shouldExist(id), tracked.containsKey(id),
                        NpcConfig.MARCHAND.equals(id), def == null ? null : def.chapterMin(), plugin.state().getChapter());
            }
            out.add(name + " [" + id + "] : " + state);
        }
        return out;
    }

    /**
     * État d'un Gardien dont l'entité n'est pas chargée, pour « leqg pnj liste » (logique pure, testée). Entre
     * « leqg reset confirmer » et le redémarrage, le Sanctuaire n'est plus « construit » mais l'ancien est toujours
     * debout : ses Gardiens y restent jusqu'au redémarrage (ils ne sont ni déplacés ni retirés d'ici là).
     *
     * @param resetPending remise à zéro en attente du redémarrage
     * @param built        Sanctuaire construit
     * @param shouldExist  le Gardien doit être au Sanctuaire en ce moment
     * @param tracked      son entité est connue (data.yml)
     * @param merchant     c'est Orvin (présent seulement pendant ses visites)
     * @param chapterMin   chapitre d'arrivée du Gardien (null : inconnu)
     * @param chapter      chapitre en cours
     */
    public static String unloadedState(boolean resetPending, boolean built, boolean shouldExist, boolean tracked,
                                       boolean merchant, @Nullable Integer chapterMin, int chapter) {
        if (resetPending && tracked) {
            return "à l'ancien Sanctuaire jusqu'au redémarrage (partie remise à zéro ; chunk non chargé)";
        }
        if (shouldExist) {
            return tracked ? "chunk non chargé (dort au Sanctuaire)" : "pas encore apparu";
        }
        if (!built && !resetPending) {
            return "absent (normal : Sanctuaire non construit)";
        }
        if (merchant) {
            return "absent (normal : pas de visite en cours)";
        }
        if (chapterMin != null && chapter >= chapterMin) {
            return "absent jusqu'au redémarrage (partie remise à zéro)"; // (seulement pendant une remise à zéro)
        }
        return "absent (normal : arrive au chapitre " + (chapterMin == null ? "?" : chapterMin) + ")";
    }

    /** true si le Gardien devrait être là et que son entité est chargée et à sa place. */
    public boolean isHealthy(String id) {
        Entity e = entity(id);
        return e != null && nearAnchor(e, id);
    }
}
