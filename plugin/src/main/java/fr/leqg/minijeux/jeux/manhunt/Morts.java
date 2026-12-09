package fr.leqg.minijeux.jeux.manhunt;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;

/**
 * Les phrases de mort du Manhunt, en français (logique pure, testée) : les messages de mort de Minecraft sont coupés
 * aux mini-jeux, on dit nous-mêmes ce qui s'est passé, après le pseudo (« est tombé de trop haut »).
 */
public final class Morts {

    private static final Map<String, String> CREATURES = Map.ofEntries(
            Map.entry("zombie", "un zombie"), Map.entry("husk", "un zombie du désert"),
            Map.entry("drowned", "un noyé"), Map.entry("zombie_villager", "un zombie villageois"),
            Map.entry("skeleton", "un squelette"), Map.entry("stray", "un vagabond"),
            Map.entry("bogged", "un squelette des marais"), Map.entry("wither_skeleton", "un squelette wither"),
            Map.entry("creeper", "un creeper"), Map.entry("spider", "une araignée"),
            Map.entry("cave_spider", "une araignée venimeuse"), Map.entry("enderman", "un enderman"),
            Map.entry("blaze", "un blaze"), Map.entry("ghast", "un ghast"), Map.entry("piglin", "un piglin"),
            Map.entry("piglin_brute", "un piglin costaud"), Map.entry("zombified_piglin", "un piglin zombie"),
            Map.entry("hoglin", "un hoglin"), Map.entry("zoglin", "un zoglin"), Map.entry("magma_cube", "un cube de magma"),
            Map.entry("slime", "un slime"), Map.entry("ender_dragon", "le dragon"), Map.entry("wither", "le Wither"),
            Map.entry("witch", "une sorcière"), Map.entry("pillager", "un pillard"),
            Map.entry("vindicator", "un vindicateur"), Map.entry("evoker", "un évocateur"),
            Map.entry("ravager", "un ravageur"), Map.entry("iron_golem", "un golem de fer"),
            Map.entry("wolf", "un loup"), Map.entry("bee", "une abeille"), Map.entry("polar_bear", "un ours polaire"),
            Map.entry("warden", "le Warden"), Map.entry("guardian", "un gardien"),
            Map.entry("elder_guardian", "un grand gardien"), Map.entry("shulker", "un shulker"),
            Map.entry("phantom", "un phantom"), Map.entry("silverfish", "un poisson d'argent"),
            Map.entry("endermite", "une endermite"), Map.entry("breeze", "une bourrasque"),
            Map.entry("llama", "un lama"), Map.entry("trader_llama", "un lama"), Map.entry("goat", "une chèvre"),
            Map.entry("dolphin", "un dauphin"), Map.entry("panda", "un panda"), Map.entry("pufferfish", "un poisson-globe"),
            Map.entry("vex", "un vex"), Map.entry("creaking", "un grinceur"));

    private Morts() {
    }

    /**
     * Un coup mortel : un totem d'immortalité en main sauve-t-il le joueur, comme en survie ? Jamais contre le vide,
     * la bordure ni /kill (Minecraft ne le déclenche pas contre le vide ni /kill ; la bordure élimine toujours).
     * {@code cause} : le nom de la cause de dégâts de Bukkit (FALL, ENTITY_ATTACK…).
     */
    static boolean totemSauve(String cause, boolean totemEnMain) {
        return totemEnMain && !cause.equals("VOID") && !cause.equals("WORLD_BORDER") && !cause.equals("KILL");
    }

    /** « un zombie », « le dragon »… ; « une créature » si on ne la connaît pas. */
    public static String creature(@Nullable String type) {
        if (type == null) {
            return "une créature";
        }
        String t = type.toLowerCase(Locale.ROOT);
        int i = t.indexOf(':');
        if (i >= 0) {
            t = t.substring(i + 1);
        }
        return CREATURES.getOrDefault(t, "une créature");
    }

    /**
     * Ce qu'on dit après le pseudo.
     *
     * @param cause    la cause des dégâts (nom de {@code EntityDamageEvent.DamageCause}), null si inconnue
     * @param joueur   le joueur qui a frappé (ou tiré), s'il y en a un
     * @param creature la créature qui a frappé (ou tiré), s'il y en a une (type : « zombie »)
     */
    public static String phrase(@Nullable String cause, @Nullable String joueur, @Nullable String creature) {
        String c = cause == null ? "" : cause.toUpperCase(Locale.ROOT);
        if (joueur != null) {
            return switch (c) {
                case "PROJECTILE" -> "a été abattu par " + joueur;
                case "ENTITY_EXPLOSION", "BLOCK_EXPLOSION" -> "a sauté avec l'aide de " + joueur;
                case "FALL" -> "est tombé de trop haut (poussé par " + joueur + ")";
                case "VOID" -> "est tombé dans le vide (poussé par " + joueur + ")";
                case "LAVA" -> "a fini dans la lave (poussé par " + joueur + ")";
                default -> "a été tué par " + joueur;
            };
        }
        if (creature != null) {
            String qui = creature(creature);
            return switch (c) {
                case "PROJECTILE" -> "a été abattu par " + qui;
                case "ENTITY_EXPLOSION" -> "a explosé à cause d'" + (qui.startsWith("un ") || qui.startsWith("une ")
                        ? qui : "un monstre");
                case "DRAGON_BREATH" -> "a respiré le souffle du dragon";
                case "SONIC_BOOM" -> "a été pulvérisé par le Warden";
                default -> "a été tué par " + qui;
            };
        }
        return switch (c) {
            case "FALL" -> "est tombé de trop haut";
            case "VOID" -> "est tombé dans le vide";
            case "LAVA" -> "a fini dans la lave";
            case "FIRE", "FIRE_TICK", "CAMPFIRE" -> "a brûlé";
            case "HOT_FLOOR" -> "a marché trop longtemps sur du magma";
            case "DROWNING" -> "s'est noyé";
            case "SUFFOCATION" -> "a étouffé dans un mur";
            case "STARVATION" -> "est mort de faim";
            case "FREEZE" -> "est mort de froid";
            case "POISON", "MAGIC" -> "a succombé à la magie";
            case "WITHER" -> "s'est desséché";
            case "LIGHTNING" -> "a été foudroyé";
            case "CONTACT" -> "s'est piqué à mort";
            case "FALLING_BLOCK" -> "a été écrasé";
            case "BLOCK_EXPLOSION", "ENTITY_EXPLOSION" -> "a explosé";
            case "FLY_INTO_WALL" -> "s'est écrasé contre un mur";
            case "DRAGON_BREATH" -> "a respiré le souffle du dragon";
            case "CRAMMING" -> "a été écrasé dans la foule";
            default -> "est mort";
        };
    }
}
