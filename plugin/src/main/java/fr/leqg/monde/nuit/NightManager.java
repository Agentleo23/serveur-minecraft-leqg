package fr.leqg.monde.nuit;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.monde.MondeModule;
import fr.leqg.monde.Texts;
import fr.leqg.monde.pnj.NpcConfig;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Boss;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * La Nuit de Brume : certaines nuits (à partir du chapitre 2, jamais deux de suite), la Brume s'épaissit.
 * Les monstres qui apparaissent sont plus coriaces (+50 % de vie), leur butin et leur XP sont doublés,
 * et à l'aube l'équipe est récompensée si elle en a abattu assez.
 */
public final class NightManager implements Listener {

    private final LeqgPlugin plugin;
    private final MondeModule module;
    private final NamespacedKey healthModifierKey;
    private final NamespacedKey mobKey;
    private final Random rnd = new Random();
    private NightConfig config;
    private Texts texts;

    private boolean active;
    private int kills;
    private int goal;
    private boolean previousWasBrume;

    public NightManager(LeqgPlugin plugin, MondeModule module, NightConfig config, Texts texts) {
        this.plugin = plugin;
        this.module = module;
        this.config = config;
        this.texts = texts;
        this.healthModifierKey = Keys.of("nuit_de_brume_vie");
        this.mobKey = Keys.of("nuit_de_brume");
    }

    public void setConfig(NightConfig config, Texts texts) {
        this.config = config;
        this.texts = texts;
    }

    public void load(@Nullable ConfigurationSection s) {
        if (s == null) {
            return;
        }
        active = s.getBoolean("active", false);
        kills = Math.max(0, s.getInt("tues", 0));
        goal = Math.max(1, s.getInt("objectif", config.killGoal()));
        previousWasBrume = s.getBoolean("precedente", false);
    }

    public void save(ConfigurationSection s) {
        s.set("active", active);
        s.set("tues", kills);
        s.set("objectif", goal);
        s.set("precedente", previousWasBrume);
    }

    public boolean isActive() {
        return active;
    }

    public int kills() {
        return kills;
    }

    public int goal() {
        return goal;
    }

    // ════════════════════════════════════════════════════════════
    //  Début / fin
    // ════════════════════════════════════════════════════════════

    /** La nuit tombe : Nuit de Brume ou nuit ordinaire ? */
    public void onNightfall(World w) {
        if (active) {
            return;
        }
        boolean start = NightRules.shouldStart(config.enabled(), plugin.state().getChapter(), config.minChapter(),
                previousWasBrume, config.probability(), rnd.nextDouble());
        plugin.debug().log("monde", () -> "Tombée de la nuit : Nuit de Brume " + (start ? "OUI" : "non")
                + (previousWasBrume ? " (la précédente en était une)" : ""));
        if (start) {
            start(true);
        } else if (previousWasBrume) {
            previousWasBrume = false;
            plugin.state().markDirty();
        }
    }

    /** L'aube se lève : fin de la Nuit de Brume (bilan). */
    public void onDawn(World w) {
        if (active) {
            end(true);
        }
    }

    /** Déclenche une Nuit de Brume maintenant. */
    public void start(boolean announce) {
        active = true;
        kills = 0;
        goal = NightRules.killGoal(config.killGoal(), plugin.state().effectiveCostMultiplier(), config.adaptGoal());
        previousWasBrume = true;
        plugin.state().markDirty();
        // les monstres déjà présents s'épaississent aussi
        World w = plugin.brume().overworld();
        int buffed = 0;
        for (LivingEntity le : w.getLivingEntities()) {
            if (isEligibleMonster(le) && buff(le)) {
                buffed++;
            }
        }
        int b = buffed;
        plugin.debug().log("monde", () -> "Nuit de Brume : objectif " + goal + " monstres, " + b + " monstre(s) déjà présents renforcés");
        if (announce) {
            plugin.msg().titleAll(texts.get("nuit-de-brume.textes.titre", "<#b8c6db>🌫 Nuit de Brume"),
                    texts.get("nuit-de-brume.textes.sous-titre", "<gray>Les créatures sont plus coriaces… et leur butin double !"),
                    20, 80, 30);
            plugin.msg().broadcast(texts.get("nuit-de-brume.textes.debut",
                            "<#b8c6db>La Brume s'épaissit et rampe jusqu'aux portes du Sanctuaire… <gray>Abattez <white><objectif></white> créatures avant l'aube pour une récompense !"),
                    Msg.p("objectif", goal));
            module.dialogues().broadcastLine(NpcConfig.ORACLE, texts.get("nuit-de-brume.textes.elya",
                    "Restez groupés, Éveillés. Cette nuit, la Brume a des dents."));
            playToOverworld(texts.get("nuit-de-brume.son-debut", "minecraft:ambient.cave"), 0.7f);
        }
    }

    /** Termine la Nuit de Brume ; si {@code evaluate}, fait le bilan et récompense l'équipe. */
    public void end(boolean evaluate) {
        if (!active) {
            return;
        }
        active = false;
        plugin.state().markDirty();
        if (!evaluate) {
            plugin.msg().broadcast(texts.get("nuit-de-brume.textes.stop", "<gray>La Brume se retire, sans un bruit."));
            return;
        }
        if (kills >= goal) {
            int reward = config.rewardAt(plugin.state().getChapter());
            if (reward > 0) {
                plugin.state().addLueurs(reward);
            }
            plugin.msg().broadcast(texts.get("nuit-de-brume.textes.succes",
                            "<gold>☀ L'aube chasse la Brume !</gold> <gray><white><n></white> créatures abattues cette nuit. Le Cœur vous remercie : <yellow>+<r> Lueur<s> ✦"),
                    Msg.p("n", kills), Msg.p("r", reward), Msg.p("s", reward > 1 ? "s" : ""));
            if (plugin.progression() != null) {
                plugin.progression().refreshHud();
            }
            playToOverworld("minecraft:ui.toast.challenge_complete", 1f);
        } else {
            plugin.msg().broadcast(texts.get("nuit-de-brume.textes.echec",
                            "<gray>L'aube chasse la Brume… <white><n></white>/<objectif> créatures abattues : pas de récompense cette fois. La prochaine sera la bonne !"),
                    Msg.p("n", kills), Msg.p("objectif", goal));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Monstres
    // ════════════════════════════════════════════════════════════

    private boolean isEligibleMonster(Entity e) {
        return e instanceof Enemy && e instanceof LivingEntity && !(e instanceof Boss) && !(e instanceof Warden)
                && !(e instanceof ElderGuardian) && !(e instanceof Player)
                && plugin.brume().isOverworld(e.getWorld());
    }

    /** +X % de vie maximale (une seule fois par monstre). */
    private boolean buff(LivingEntity le) {
        AttributeInstance a = le.getAttribute(Attribute.MAX_HEALTH);
        if (a == null || a.getModifier(healthModifierKey) != null || config.healthBonus() <= 0) {
            return false;
        }
        a.addModifier(new AttributeModifier(healthModifierKey, config.healthBonus(), AttributeModifier.Operation.ADD_SCALAR));
        le.setHealth(a.getValue());
        le.getPersistentDataContainer().set(mobKey, PersistentDataType.BYTE, (byte) 1);
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!active || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM) {
            return;
        }
        LivingEntity le = event.getEntity();
        if (isEligibleMonster(le)) {
            buff(le);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!active) {
            return;
        }
        LivingEntity dead = event.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || !isEligibleMonster(dead)) {
            return;
        }
        kills++;
        plugin.state().markDirty();
        // butin et XP multipliés (sans dupliquer l'équipement ramassé par le monstre)
        int xpBefore = event.getDroppedExp();
        int dropsBefore = event.getDrops().stream().mapToInt(ItemStack::getAmount).sum();
        event.setDroppedExp(NightRules.multiply(xpBefore, config.xpMultiplier()));
        double extra = config.lootMultiplier() - 1.0;
        if (extra > 0) {
            List<ItemStack> bonus = new ArrayList<>();
            for (ItemStack drop : event.getDrops()) {
                if (drop == null || drop.isEmpty() || drop.getMaxStackSize() <= 1 || Keys.isCustom(drop)
                        || isEquipment(dead, drop)) {
                    continue;
                }
                int n = NightRules.multiply(drop.getAmount(), extra);
                if (n > 0) {
                    ItemStack copy = drop.clone();
                    copy.setAmount(Math.min(n, drop.getMaxStackSize()));
                    bonus.add(copy);
                }
            }
            event.getDrops().addAll(bonus);
        }
        int dropsAfter = event.getDrops().stream().mapToInt(ItemStack::getAmount).sum();
        plugin.debug().log("monde", () -> "Nuit de Brume : " + dead.getType().name().toLowerCase(java.util.Locale.ROOT)
                + " abattu par " + killer.getName() + " — butin " + dropsBefore + " → " + dropsAfter + " objet(s), XP "
                + xpBefore + " → " + event.getDroppedExp() + " (" + kills + "/" + goal + ")");
        plugin.msg().actionBar(killer, texts.get("nuit-de-brume.textes.compteur",
                        "<#b8c6db>🌫 Nuit de Brume</#b8c6db> <dark_gray>·</dark_gray> <white><n></white><gray>/<objectif> créatures"),
                Msg.p("n", kills), Msg.p("objectif", goal));
        if (kills == goal) {
            plugin.msg().broadcast(texts.get("nuit-de-brume.textes.objectif-atteint",
                    "<gold>✦ Objectif de la Nuit de Brume atteint !</gold> <gray>La récompense vous attend à l'aube… si vous tenez jusque-là."));
        }
    }

    private static boolean isEquipment(LivingEntity e, ItemStack drop) {
        EntityEquipment eq = e.getEquipment();
        if (eq == null) {
            return false;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            try {
                ItemStack worn = eq.getItem(slot);
                if (worn != null && !worn.isEmpty() && worn.isSimilar(drop)) {
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
                // emplacement non géré par cette créature
            }
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBed(PlayerBedEnterEvent event) {
        if (active && config.preventSleep() && event.getBedEnterResult() == PlayerBedEnterEvent.BedEnterResult.OK
                && plugin.brume().isOverworld(event.getPlayer().getWorld())) {
            event.setCancelled(true);
            plugin.msg().send(event.getPlayer(), texts.get("nuit-de-brume.textes.sommeil",
                    "<gray>Impossible de fermer l'œil : la Brume gratte aux volets… Tiens bon jusqu'à l'aube !"));
        }
    }

    /** Ambiance : quelques volutes de cendre blanche autour de chaque Éveillé (appelé toutes les 2 s). */
    public void ambient() {
        if (!active || !config.ambient()) {
            return;
        }
        for (Player p : plugin.brume().overworld().getPlayers()) {
            p.spawnParticle(Particle.WHITE_ASH, p.getLocation().add(0, 1.5, 0), 40, 8, 3, 8, 0);
        }
    }

    private void playToOverworld(String key, float pitch) {
        try {
            Sound s = Sound.sound(Key.key(key), Sound.Source.AMBIENT, 1f, pitch);
            for (Player p : plugin.brume().overworld().getPlayers()) {
                p.playSound(s);
            }
        } catch (InvalidKeyException ex) {
            plugin.debug().problem("monde", "evenements.yml : son invalide « " + key + " »");
        }
    }

    public List<String> describe() {
        List<String> out = new ArrayList<>();
        out.add("Nuit de Brume : " + (active ? "EN COURS — " + kills + "/" + goal + " créatures abattues" : "non")
                + (previousWasBrume ? " (la dernière nuit en était une)" : "")
                + " — probabilité " + Math.round(config.probability() * 100) + " % dès le chapitre " + config.minChapter());
        return out;
    }

    public NightConfig config() {
        return config;
    }
}
