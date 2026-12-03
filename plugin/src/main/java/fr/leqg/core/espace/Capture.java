package fr.leqg.core.espace;

import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.logging.Logger;

/**
 * Prise et remise de l'état de survie d'un joueur (thread principal). La remise écrase chaque case et chaque valeur,
 * elle n'ajoute jamais rien : la refaire une deuxième fois donne exactement le même résultat (aucun doublon possible
 * après un plantage).
 */
final class Capture {

    /** Longueurs attendues des tableaux d'objets d'un joueur. */
    static final int RANGEMENT = 36;
    static final int ARMURE = 4;
    static final int ENDER = 27;

    private Capture() {
    }

    // ════════════════════════════════════════════════════════════
    //  Photo
    // ════════════════════════════════════════════════════════════

    static CoffreSurvie prendre(Player p, String session, String raison, String versionPlugin, long now) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] storage = inv.getStorageContents();
        ItemStack[] armor = inv.getArmorContents();
        ItemStack[] extra = inv.getExtraContents();
        ItemStack[] ender = p.getEnderChest().getContents();
        CoffreSurvie.Objets objets = new CoffreSurvie.Objets(items(storage), items(armor), items(extra),
                inv.getHeldItemSlot(), inv.getContents().length, items(ender),
                count(storage) + count(armor) + count(extra), count(ender));
        CoffreSurvie.Meta meta = new CoffreSurvie.Meta(session, p.getUniqueId(), p.getName(), now, raison, versionPlugin,
                Bukkit.getVersion(), dataVersion());
        Vector v = p.getVelocity();
        CoffreSurvie.Corps corps = new CoffreSurvie.Corps(
                p.getLevel(), p.getExp(), p.getTotalExperience(), p.getExpCooldown(),
                p.getHealth(), p.getAbsorptionAmount(), p.getFoodLevel(), p.getSaturation(), p.getExhaustion(),
                p.getStarvationRate(), p.getSaturatedRegenRate(), p.getUnsaturatedRegenRate(),
                p.getRemainingAir(), p.getMaximumAir(), p.getFireTicks(), p.getVisualFire().name(), p.getFreezeTicks(),
                p.getFallDistance(), finite(v.getX()), finite(v.getY()), finite(v.getZ()),
                p.getArrowsInBody(), p.getBeeStingersInBody(), p.getNoDamageTicks(), p.getPortalCooldown(),
                p.getGameMode().name(), p.getAllowFlight(), p.isFlying(), p.getFlySpeed(), p.getWalkSpeed(),
                p.hasFlyingFallDamage().name(),
                p.getWardenWarningLevel(), p.getWardenWarningCooldown(), p.getWardenTimeSinceLastWarning(),
                p.getEnchantmentSeed(),
                p.isGlowing(), p.isInvisible(), p.isMarkedInvulnerable(), p.isSilent(), p.hasGravity(), p.isCollidable());
        Map<String, Double> attributs = new TreeMap<>();
        List<String> modifs = new ArrayList<>();
        for (Attribute a : Registry.ATTRIBUTE) {
            AttributeInstance ai = p.getAttribute(a);
            if (ai == null) {
                continue;
            }
            String key = a.getKey().asString();
            attributs.put(key, ai.getBaseValue());
            for (AttributeModifier m : ai.getModifiers()) {
                modifs.add(key + " " + m.getKey().asString());
            }
        }
        modifs.sort(null);
        List<CoffreSurvie.Effet> effets = new ArrayList<>();
        for (PotionEffect e : p.getActivePotionEffects()) {
            effets.add(effet(e, 0));
        }
        effets.sort((a, b) -> a.type().compareTo(b.type()));
        Map<String, Integer> stats = new TreeMap<>();
        for (Statistic s : statistiquesSansType()) {
            stats.put(s.getKey().asString(), p.getStatistic(s));
        }
        List<String> tags = new ArrayList<>(p.getScoreboardTags());
        tags.sort(null);
        Location death = p.getLastDeathLocation();
        Location respawn = null;
        try {
            respawn = p.getRespawnLocation(false); // sans charger ni vérifier (pour le diagnostic seulement)
        } catch (RuntimeException ignored) {
            // pas grave : seulement pour le diagnostic
        }
        return new CoffreSurvie(meta, lieu(p.getLocation()), objets, corps, attributs, modifs, effets, stats,
                death == null ? null : lieu(death), respawn == null ? null : lieu(respawn), tags);
    }

    /** Les statistiques sans type (temps de jeu, distances, temps depuis le dernier sommeil…). */
    static List<Statistic> statistiquesSansType() {
        List<Statistic> out = new ArrayList<>();
        for (Statistic s : Statistic.values()) {
            if (s.getType() == Statistic.Type.UNTYPED) {
                out.add(s);
            }
        }
        return out;
    }

    private static CoffreSurvie.Effet effet(PotionEffect e, int depth) {
        PotionEffect hidden = depth < 16 ? e.getHiddenPotionEffect() : null;
        return new CoffreSurvie.Effet(e.getType().getKey().asString(), e.getDuration(), e.getAmplifier(), e.isAmbient(),
                e.hasParticles(), e.hasIcon(), hidden == null ? null : effet(hidden, depth + 1));
    }

    static CoffreSurvie.Lieu lieu(Location l) {
        World w = l.getWorld();
        String key = w == null ? "minecraft:overworld" : w.getKey().asString();
        String name = w == null ? "" : w.getName();
        String uid = w == null ? null : w.getUID().toString();
        return new CoffreSurvie.Lieu(key, name, uid, l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    private static double finite(double d) {
        return Double.isFinite(d) ? d : 0;
    }

    @SuppressWarnings("deprecation") // la seule façon de lire la version des données de Minecraft
    private static int dataVersion() {
        try {
            return Bukkit.getUnsafe().getDataVersion();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    static String items(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            copy[i] = items[i] == null ? ItemStack.empty() : items[i];
        }
        return Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(copy));
    }

    /** Les objets tels qu'ils ont été gardés, sans vérifier leur nombre (main secondaire : cases « extra » du joueur). */
    static ItemStack[] items(String base64) {
        return ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(base64));
    }

    static ItemStack[] items(String base64, int expected) {
        ItemStack[] out = items(base64);
        if (out.length != expected) {
            throw new IllegalStateException("coffre : " + out.length + " cases au lieu de " + expected);
        }
        return out;
    }

    private static int count(ItemStack[] items) {
        int n = 0;
        for (ItemStack i : items) {
            if (i != null && !i.isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /** Le monde d'un lieu du coffre : d'après son UUID, sinon sa clé, sinon son nom ; null s'il n'est pas chargé. */
    static @Nullable World monde(CoffreSurvie.Lieu l) {
        World w = null;
        if (l.uid() != null) {
            try {
                w = Bukkit.getWorld(java.util.UUID.fromString(l.uid()));
            } catch (IllegalArgumentException ignored) {
                // UUID abîmé
            }
        }
        if (w == null) {
            NamespacedKey key = NamespacedKey.fromString(l.monde());
            if (key != null) {
                w = Bukkit.getWorld(key);
            }
        }
        if (w == null && !l.nomMonde().isEmpty()) {
            w = Bukkit.getWorld(l.nomMonde());
        }
        return w;
    }

    static @Nullable Location location(CoffreSurvie.Lieu l) {
        World w = monde(l);
        return w == null ? null : new Location(w, l.x(), l.y(), l.z(), l.yaw(), l.pitch());
    }

    // ════════════════════════════════════════════════════════════
    //  Vidage (départ)
    // ════════════════════════════════════════════════════════════

    /** Vide l'état de survie (le joueur part aux mini-jeux les mains vides, en pleine forme, en aventure). */
    static void vider(Player p) {
        p.getInventory().clear();
        p.setItemOnCursor(null);
        p.getEnderChest().clear();
        p.clearActivePotionEffects();
        p.setExp(0);
        p.setLevel(0);
        p.setTotalExperience(0);
        p.setFireTicks(0);
        p.setVisualFire(TriState.NOT_SET);
        p.setFreezeTicks(0);
        p.setFallDistance(0);
        p.setVelocity(new Vector());
        p.setArrowsInBody(0, false);
        p.setBeeStingersInBody(0);
        p.setAbsorptionAmount(0);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : Math.max(1, max.getValue()));
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExhaustion(0);
        p.setRemainingAir(p.getMaximumAir());
        p.setGameMode(GameMode.ADVENTURE);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setWalkSpeed(0.2f);
        p.setFlySpeed(0.1f);
        p.setGlowing(false);
    }

    // ════════════════════════════════════════════════════════════
    //  Remise (retour)
    // ════════════════════════════════════════════════════════════

    /**
     * Remet tout l'état de survie, dans l'ordre (le joueur est déjà dans son monde de survie). Le temps, la météo et
     * la bordure propres au joueur sont remis à ceux du monde.
     */
    static void remettre(Player p, CoffreSurvie c, Logger log) {
        CoffreSurvie.Corps k = c.corps();
        // 1. mode de jeu
        p.setGameMode(gameMode(k.modeDeJeu()));
        // 2. attributs : valeurs de base, et plus aucun modificateur posé par LEQG
        for (Attribute a : Registry.ATTRIBUTE) {
            AttributeInstance ai = p.getAttribute(a);
            if (ai == null) {
                continue;
            }
            Double base = c.attributs().get(a.getKey().asString());
            if (base != null && ai.getBaseValue() != base) {
                ai.setBaseValue(base);
            }
            for (AttributeModifier m : new ArrayList<>(ai.getModifiers())) {
                if ("leqg".equals(m.getKey().getNamespace())) {
                    ai.removeModifier(m);
                }
            }
        }
        // 3. inventaire (chaque case est écrasée)
        PlayerInventory inv = p.getInventory();
        inv.setStorageContents(items(c.objets().rangement(), RANGEMENT));
        inv.setArmorContents(items(c.objets().armure(), ARMURE));
        ItemStack[] extra = items(c.objets().mainSecondaire(), inv.getExtraContents().length);
        inv.setExtraContents(extra);
        inv.setHeldItemSlot(Math.max(0, Math.min(8, c.objets().tenu())));
        p.setItemOnCursor(null);
        // 4. coffre de l'Ender
        p.getEnderChest().setContents(items(c.objets().coffreEnder(), ENDER));
        // 5. effets : pour un effet qui en cache un autre (une potion forte et courte par-dessus une plus faible et plus
        // longue), le plus caché d'abord, puis les plus forts par-dessus : Minecraft refait alors lui-même la chaîne
        p.clearActivePotionEffects();
        for (CoffreSurvie.Effet e : c.effets()) {
            List<CoffreSurvie.Effet> chain = new ArrayList<>();
            for (CoffreSurvie.Effet x = e; x != null && chain.size() < 17; x = x.cache()) {
                chain.addFirst(x);
            }
            for (CoffreSurvie.Effet x : chain) {
                PotionEffect pe = potion(x, log);
                if (pe != null) {
                    p.addPotionEffect(pe);
                }
            }
        }
        // 6. vie et absorption (bornées au maximum actuel ; reposées au tick suivant par le passage)
        appliquerVie(p, c);
        // 7. faim
        p.setFoodLevel(k.faim());
        p.setSaturation(k.saturation());
        p.setExhaustion(k.epuisement());
        p.setStarvationRate(k.vitesseFaim());
        p.setSaturatedRegenRate(k.regenRassasie());
        p.setUnsaturatedRegenRate(k.regenNonRassasie());
        // 8. expérience
        p.setExp(0);
        p.setLevel(0);
        p.setTotalExperience(k.experienceTotale());
        p.setLevel(k.niveau());
        p.setExp(Math.max(0f, Math.min(1f, k.progression())));
        p.setExpCooldown(k.delaiExperience());
        // 9. corps
        p.setRemainingAir(Math.min(k.air(), p.getMaximumAir()));
        p.setFireTicks(k.feu());
        p.setVisualFire(triState(k.feuVisuel()));
        p.setFreezeTicks(k.gel());
        p.setFallDistance(k.chute());
        p.setVelocity(new Vector(k.vx(), k.vy(), k.vz()));
        p.setArrowsInBody(k.fleches(), false);
        p.setBeeStingersInBody(k.dards());
        p.setNoDamageTicks(k.sansDegats());
        p.setPortalCooldown(k.delaiPortail());
        // 10. vol et vitesses
        p.setAllowFlight(k.volAutorise());
        if (k.volAutorise()) {
            p.setFlying(k.enVol());
        }
        p.setFlySpeed(clampSpeed(k.vitesseVol()));
        p.setWalkSpeed(clampSpeed(k.vitesseMarche()));
        p.setFlyingFallDamage(triState(k.degatsChuteEnVol()));
        // 11. Warden, graine d'enchantement, dernier lieu de mort
        p.setWardenWarningLevel(k.avertissementWarden());
        p.setWardenWarningCooldown(k.delaiWarden());
        p.setWardenTimeSinceLastWarning(k.depuisWarden());
        p.setEnchantmentSeed(k.graineEnchantement());
        p.setLastDeathLocation(c.derniereMort() == null ? null : location(c.derniereMort()));
        // 12. statistiques sans type (écrites directement, sans événement)
        for (Statistic s : statistiquesSansType()) {
            Integer v = c.statistiques().get(s.getKey().asString());
            if (v != null && p.getStatistic(s) != v) {
                p.setStatistic(s, v);
            }
        }
        // 13. drapeaux et étiquettes
        p.setGlowing(k.brille());
        p.setInvisible(k.invisible());
        p.setInvulnerable(k.invulnerable());
        p.setSilent(k.silencieux());
        p.setGravity(k.gravite());
        p.setCollidable(k.collision());
        Set<String> wanted = new HashSet<>(c.etiquettes());
        for (String t : new ArrayList<>(p.getScoreboardTags())) {
            if (!wanted.contains(t)) {
                p.removeScoreboardTag(t);
            }
        }
        for (String t : wanted) {
            p.addScoreboardTag(t);
        }
        // 14. temps, météo et bordure du monde
        p.resetPlayerTime();
        p.resetPlayerWeather();
        p.setWorldBorder(null);
        // le tableau principal (le module survie y remet le sien juste après)
        org.bukkit.scoreboard.Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        if (p.getScoreboard() != main) {
            p.setScoreboard(main);
        }
        // 15. le point d'entrée au Nether (la téléportation depuis l'arène l'a remplacé)
        EntreeNether.rendre(p, log);
    }

    /** Vie et absorption du coffre, bornées au maximum actuel (l'armure ne compte qu'au tick suivant). */
    static void appliquerVie(Player p, CoffreSurvie c) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double cap = max == null ? 20 : max.getValue();
        double health = Math.max(0.5, Math.min(cap, c.corps().vie()));
        p.setHealth(health);
        p.setAbsorptionAmount(Math.max(0, c.corps().absorption()));
    }

    /** Un effet seul (sans l'effet qu'il cache : la remise les pose l'un après l'autre). */
    private static @Nullable PotionEffect potion(CoffreSurvie.Effet e, Logger log) {
        NamespacedKey key = NamespacedKey.fromString(e.type());
        PotionEffectType type = key == null ? null : Registry.MOB_EFFECT.get(key);
        if (type == null) {
            log.warning("Coffre : effet « " + e.type() + " » inconnu de ce serveur, pas remis.");
            return null;
        }
        return new PotionEffect(type, e.duree(), e.amplificateur(), e.ambiant(), e.particules(), e.icone());
    }

    private static GameMode gameMode(String name) {
        try {
            return GameMode.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return GameMode.SURVIVAL;
        }
    }

    private static TriState triState(String name) {
        try {
            return TriState.valueOf(name);
        } catch (IllegalArgumentException e) {
            return TriState.NOT_SET;
        }
    }

    private static float clampSpeed(float v) {
        return Float.isFinite(v) ? Math.max(-1f, Math.min(1f, v)) : 0.2f;
    }

    private static boolean memesObjets(String a, String b) {
        if (a.equals(b)) {
            return true;
        }
        ItemStack[] x = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(a));
        ItemStack[] y = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(b));
        return java.util.Arrays.equals(x, y);
    }

    /**
     * Ce qui diffère entre deux photos du même joueur (contrôle après une remise), hors champs qui changent forcément
     * (session, date, vitesse, temps sans dégâts). Vide si tout est identique.
     */
    static List<String> differences(CoffreSurvie attendu, CoffreSurvie reel) {
        List<String> out = new ArrayList<>();
        CoffreSurvie.Lieu a = attendu.lieu();
        CoffreSurvie.Lieu b = reel.lieu();
        if (!Objects.equals(a.monde(), b.monde())) {
            out.add("monde " + a.monde() + " → " + b.monde());
        }
        // les objets sont comparés pour ce qu'ils sont (l'ordre des composants dans les octets peut changer)
        if (!memesObjets(attendu.objets().rangement(), reel.objets().rangement())) {
            out.add("inventaire");
        }
        if (!memesObjets(attendu.objets().armure(), reel.objets().armure())) {
            out.add("armure");
        }
        if (!memesObjets(attendu.objets().mainSecondaire(), reel.objets().mainSecondaire())) {
            out.add("main secondaire");
        }
        if (!memesObjets(attendu.objets().coffreEnder(), reel.objets().coffreEnder())) {
            out.add("coffre de l'Ender");
        }
        CoffreSurvie.Corps x = attendu.corps();
        CoffreSurvie.Corps y = reel.corps();
        if (x.niveau() != y.niveau() || x.progression() != y.progression() || x.experienceTotale() != y.experienceTotale()) {
            out.add("expérience");
        }
        if (x.faim() != y.faim() || x.saturation() != y.saturation()) {
            out.add("faim");
        }
        if (!x.modeDeJeu().equals(y.modeDeJeu())) {
            out.add("mode de jeu");
        }
        if (!attendu.effets().equals(reel.effets())) {
            out.add("effets");
        }
        if (!attendu.statistiques().equals(reel.statistiques())) {
            List<String> diff = new ArrayList<>();
            for (Map.Entry<String, Integer> e : attendu.statistiques().entrySet()) {
                if (!Objects.equals(e.getValue(), reel.statistiques().get(e.getKey()))) {
                    diff.add(e.getKey());
                }
            }
            if (!diff.isEmpty()) {
                out.add("statistiques " + diff);
            }
        }
        if (!attendu.attributs().equals(reel.attributs())) {
            out.add("attributs");
        }
        if (!attendu.etiquettes().equals(reel.etiquettes())) {
            out.add("étiquettes");
        }
        return out;
    }
}
