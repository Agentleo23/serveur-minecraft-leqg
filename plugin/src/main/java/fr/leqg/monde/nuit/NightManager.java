package fr.leqg.monde.nuit;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Keys;
import fr.leqg.core.Msg;
import fr.leqg.monde.MondeModule;
import fr.leqg.monde.Texts;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.util.DayPhase;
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
import org.bukkit.event.world.EntitiesLoadEvent;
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
    /** Jour (temps absolu / 24000) du dernier tirage : un seul tirage par soir, au coucher ou à la tombée de la nuit. */
    private long rolledDay = Long.MIN_VALUE;
    /** Jour où la Nuit de Brume en cours a commencé (elle finit à l'aube de ce jour-là). */
    private long startDay = Long.MIN_VALUE;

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
        rolledDay = s.contains("tirage-jour") ? s.getLong("tirage-jour") : Long.MIN_VALUE;
        startDay = s.contains("debut-jour") ? s.getLong("debut-jour") : Long.MIN_VALUE;
    }

    public void save(ConfigurationSection s) {
        s.set("active", active);
        s.set("tues", kills);
        s.set("objectif", goal);
        s.set("precedente", previousWasBrume);
        if (rolledDay != Long.MIN_VALUE) {
            s.set("tirage-jour", rolledDay);
        }
        if (startDay != Long.MIN_VALUE) {
            s.set("debut-jour", startDay);
        }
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

    /** La nuit tombe : Nuit de Brume ou nuit ordinaire ? (sauf si le tirage de ce soir a déjà eu lieu au coucher) */
    public void onNightfall(World w) {
        if (active) {
            return;
        }
        long day = DayPhase.dayOf(w.getFullTime());
        if (rolledDay == day) {
            plugin.debug().log("monde", () -> "Tombée de la nuit : Nuit de Brume déjà tirée ce soir (au coucher), pas de second tirage");
            return;
        }
        roll(day, "Tombée de la nuit");
    }

    /** Le tirage de ce soir (une seule fois par jour) : Nuit de Brume ou nuit ordinaire. */
    private void roll(long day, String when) {
        rolledDay = day;
        plugin.state().markDirty();
        boolean victory = plugin.state().isVictory();
        boolean reset = plugin.state().isResetPending();
        boolean was = previousWasBrume;
        boolean start = NightRules.shouldStart(config.enabled(), plugin.state().getChapter(), config.minChapter(),
                previousWasBrume, victory, reset, config.probability(), rnd.nextDouble());
        plugin.debug().log("monde", () -> when + " : Nuit de Brume " + (start ? "OUI" : "non") + " (jour " + day + ")"
                + (was ? " (la précédente en était une)" : "") + (victory ? " (la Brume est vaincue)" : "")
                + (reset ? " (partie remise à zéro)" : ""));
        if (start) {
            start(true);
        } else if (previousWasBrume) {
            previousWasBrume = false;
            plugin.state().markDirty();
        }
    }

    /** L'aube se lève : fin de la Nuit de Brume (bilan), si c'est bien l'aube de SA nuit. */
    public void onDawn(World w) {
        if (!active || stoppedByReset()) {
            return;
        }
        if (isOver(w.getFullTime())) {
            end(true);
        } else {
            // aube d'une nuit déjà passée, vue après un saut de temps (/time) qui mène au crépuscule suivant
            plugin.debug().log("monde", () -> "Aube d'une nuit précédente (saut de temps) : la Nuit de Brume de ce soir continue");
        }
    }

    /** true si la Nuit de Brume en cours aurait dû finir (aube passée pendant un arrêt du serveur). */
    public boolean isOver(long fullTime) {
        if (startDay == Long.MIN_VALUE) {
            return DayPhase.of(fullTime) != DayPhase.NIGHT; // ancienne sauvegarde : seule la nuit compte
        }
        return NightRules.isOver(fullTime, startDay);
    }

    /** Déclenche une Nuit de Brume maintenant. */
    public void start(boolean announce) {
        active = true;
        kills = 0;
        goal = NightRules.killGoal(config.killGoal(), plugin.state().effectiveCostMultiplier(), config.adaptGoal());
        previousWasBrume = true;
        long today = DayPhase.dayOf(plugin.brume().overworld().getFullTime());
        startDay = today;
        rolledDay = today; // le sort de ce soir est joué : pas d'autre tirage avant demain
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
        plugin.debug().log("monde", () -> "Nuit de Brume : objectif " + goal + " monstres — monstres déjà présents renforcés : " + b);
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

    /**
     * Victoire : la Brume est vaincue, une Nuit de Brume en cours s'arrête sans bilan ni message (le récit de la
     * victoire a la parole) et les monstres renforcés redeviennent normaux.
     */
    public void endAtVictory() {
        if (!active) {
            return;
        }
        active = false;
        plugin.state().markDirty();
        int n = unbuffLoaded();
        plugin.debug().log("monde", () -> "Victoire : Nuit de Brume arrêtée sans bilan — monstres renforcés rendus normaux : " + n);
    }

    /**
     * Partie remise à zéro (« leqg reset confirmer », en attendant le redémarrage) : une Nuit de Brume en cours
     * s'arrête comme à la victoire, sans bilan ni message (sa récompense ne serait pas comptée, et la Brume est
     * suspendue), et les monstres renforcés redeviennent normaux.
     *
     * @return true si la Nuit vient d'être arrêtée (ou n'a plus lieu d'être)
     */
    private boolean stoppedByReset() {
        if (!plugin.state().isResetPending()) {
            return false;
        }
        if (active) {
            active = false;
            int n = unbuffLoaded();
            plugin.debug().log("monde", () -> "Partie remise à zéro : Nuit de Brume arrêtée sans bilan — monstres renforcés"
                    + " rendus normaux : " + n);
        }
        return true;
    }

    /** Termine la Nuit de Brume ; si {@code evaluate}, fait le bilan et récompense l'équipe. */
    public void end(boolean evaluate) {
        if (!active) {
            return;
        }
        active = false;
        plugin.state().markDirty();
        // les monstres qui ont survécu (ou sont persistants) perdent leur renfort ; ceux des chunks non chargés
        // le perdront au chargement (onEntitiesLoad)
        int n = unbuffLoaded();
        plugin.debug().log("monde", () -> "Fin de la Nuit de Brume — monstres renforcés rendus normaux : " + n);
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

    /** Retire le renfort d'une Nuit de Brume passée (vie supplémentaire et marque). @return true s'il y en avait un */
    private boolean unbuff(LivingEntity le) {
        boolean had = false;
        AttributeInstance a = le.getAttribute(Attribute.MAX_HEALTH);
        if (a != null && a.getModifier(healthModifierKey) != null) {
            a.removeModifier(healthModifierKey);
            double max = a.getValue();
            if (le.getHealth() > max) {
                le.setHealth(max);
            }
            had = true;
        }
        if (le.getPersistentDataContainer().has(mobKey)) {
            le.getPersistentDataContainer().remove(mobKey);
            had = true;
        }
        return had;
    }

    /** Tous les monstres chargés de l'Overworld perdent leur renfort. @return combien en avaient un */
    private int unbuffLoaded() {
        int n = 0;
        for (LivingEntity le : plugin.brume().overworld().getLivingEntities()) {
            if (unbuff(le)) {
                n++;
            }
        }
        return n;
    }

    /** Un monstre sauvegardé pendant une Nuit de Brume (chunk déchargé avant l'aube) perd son renfort au retour. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (active || !plugin.brume().isOverworld(event.getWorld())) {
            return;
        }
        int n = 0;
        for (Entity e : event.getEntities()) {
            if (e instanceof LivingEntity le && unbuff(le)) {
                n++;
            }
        }
        if (n > 0) {
            int count = n;
            plugin.debug().log("monde", () -> "Chunk " + event.getChunk().getX() + "," + event.getChunk().getZ()
                    + " rechargé — monstres d'une Nuit de Brume passée rendus normaux : " + count);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!active || stoppedByReset() || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM) {
            return;
        }
        LivingEntity le = event.getEntity();
        if (isEligibleMonster(le)) {
            buff(le);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!active || stoppedByReset()) {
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
                + " abattu par " + killer.getName() + " — butin " + dropsBefore + " → " + dropsAfter + ", XP "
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

    /**
     * Un Éveillé se couche. Les lits marchent dès ~12540 par temps clair (en plein jour sous l'orage), donc AVANT le
     * tirage de la tombée de la nuit (13000) : sans tirage ici, un groupe qui dort au plus tôt n'aurait jamais de
     * Nuit de Brume. Le tirage de ce soir a donc lieu au premier coucher, une seule fois par jour ; si la Nuit de
     * Brume commence, la règle « pas de sommeil » refuse ce lit comme les suivants.
     */
    @EventHandler(ignoreCancelled = true)
    public void onBed(PlayerBedEnterEvent event) {
        Player p = event.getPlayer();
        if (event.getBedEnterResult() != PlayerBedEnterEvent.BedEnterResult.OK || !plugin.brume().isOverworld(p.getWorld())) {
            return;
        }
        stoppedByReset(); // partie remise à zéro : plus de Nuit de Brume, le lit marche
        if (!active) {
            World w = p.getWorld();
            long day = DayPhase.dayOf(w.getFullTime());
            if (NightRules.rollAtBedtime(day, rolledDay, DayPhase.of(w.getTime()) == DayPhase.DAWN)) {
                roll(day, "Coucher de " + p.getName() + " (temps " + w.getTime() + ")");
            }
        }
        if (active && config.preventSleep()) {
            event.setCancelled(true);
            plugin.msg().send(p, texts.get("nuit-de-brume.textes.sommeil",
                    "<gray>Impossible de fermer l'œil : la Brume gratte aux volets… Tiens bon jusqu'à l'aube !"));
        }
    }

    /** Ambiance : quelques volutes de cendre blanche autour de chaque Éveillé (appelé toutes les 2 s). */
    public void ambient() {
        if (!active || stoppedByReset() || !config.ambient()) {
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
                + outlook(plugin.state().isVictory(), plugin.state().isResetPending(), config.probability(), config.minChapter())
                + (rolledDay == Long.MIN_VALUE ? "" : " — dernier tirage : jour " + rolledDay));
        return out;
    }

    /** Ce qui attend les prochaines nuits, pour « leqg evenement info » (logique pure, testée). */
    public static String outlook(boolean victory, boolean resetPending, double probability, int minChapter) {
        if (victory) {
            return " — plus aucune depuis la victoire (la Brume est vaincue)";
        }
        if (resetPending) {
            return " — aucune avant le redémarrage (partie remise à zéro)";
        }
        return " — probabilité " + Math.round(probability * 100) + " % dès le chapitre " + minChapter;
    }

    public NightConfig config() {
        return config;
    }
}
