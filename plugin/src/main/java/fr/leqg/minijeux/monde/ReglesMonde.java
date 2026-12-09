package fr.leqg.minijeux.monde;

import fr.leqg.core.espace.Espaces;
import fr.leqg.minijeux.jeu.Regles;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.World;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Les réglages des mondes des mini-jeux (salon et arènes), posés à chaque création ou démarrage. Tous sont propres à
 * leur monde dans Paper 26.3 : la survie n'est jamais touchée. Par sécurité, rien n'est jamais posé sur un monde qui
 * n'est pas aux mini-jeux.
 */
public final class ReglesMonde {

    private ReglesMonde() {
    }

    /** Réglages du salon : rien ne pousse, rien n'apparaît, rien ne fait mal, le temps s'arrête à midi. */
    static Map<GameRule<?>, Object> salon() {
        Map<GameRule<?>, Object> m = new LinkedHashMap<>();
        m.put(GameRules.ADVANCE_TIME, false);
        m.put(GameRules.ADVANCE_WEATHER, false);
        m.put(GameRules.SPAWN_MOBS, false);
        m.put(GameRules.SPAWN_MONSTERS, false);
        m.put(GameRules.SPAWN_PHANTOMS, false);
        m.put(GameRules.SPAWN_PATROLS, false);
        m.put(GameRules.SPAWN_WANDERING_TRADERS, false);
        m.put(GameRules.SPAWN_WARDENS, false);
        m.put(GameRules.RAIDS, false);
        m.put(GameRules.KEEP_INVENTORY, true);
        m.put(GameRules.IMMEDIATE_RESPAWN, true);
        m.put(GameRules.SHOW_DEATH_MESSAGES, false);
        m.put(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        m.put(GameRules.PVP, false);
        m.put(GameRules.FALL_DAMAGE, false);
        m.put(GameRules.FIRE_DAMAGE, false);
        m.put(GameRules.DROWNING_DAMAGE, false);
        m.put(GameRules.FREEZE_DAMAGE, false);
        m.put(GameRules.MOB_GRIEFING, false);
        m.put(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        m.put(GameRules.RANDOM_TICK_SPEED, 0);
        m.put(GameRules.BLOCK_DROPS, false);
        m.put(GameRules.ENTITY_DROPS, false);
        m.put(GameRules.MOB_DROPS, false);
        m.put(GameRules.TNT_EXPLODES, false);
        m.put(GameRules.ALLOW_ENTERING_NETHER_USING_PORTALS, false);
        m.put(GameRules.COMMAND_BLOCKS_WORK, false);
        m.put(GameRules.SPAWNER_BLOCKS_WORK, false);
        m.put(GameRules.SPECTATORS_GENERATE_CHUNKS, false);
        m.put(GameRules.RESPAWN_RADIUS, 0);
        m.put(GameRules.NATURAL_HEALTH_REGENERATION, true);
        m.put(GameRules.LOCATOR_BAR, true);
        return m;
    }

    /** Réglages d'une arène : ceux du salon, puis les règles du jeu (combat, chute…). */
    static Map<GameRule<?>, Object> arene(Regles r) {
        Map<GameRule<?>, Object> m = salon();
        m.put(GameRules.PVP, r.pvp());
        m.put(GameRules.FALL_DAMAGE, r.chute());
        if (r.explosions()) {
            // la TNT explose, et les boules de feu lancées aussi (elles suivent mobGriefing) ; le jeu choisit les blocs
            // cassés (Jeu#explosion), et rien ne pousse ni n'apparaît de toute façon dans une arène
            m.put(GameRules.TNT_EXPLODES, true);
            m.put(GameRules.MOB_GRIEFING, true);
        }
        return m;
    }

    /**
     * Réglages d'un monde complet (le Manhunt) : la survie comme en vrai (monstres, animaux, faim, chute, temps et
     * météo qui passent, butin), sauf les messages de mort et de progrès, les Phantoms, la barre de repérage (elle
     * montrerait où sont les coureurs), les blocs de commande et les raids.
     */
    static Map<GameRule<?>, Object> trio(Regles r) {
        Map<GameRule<?>, Object> m = new LinkedHashMap<>();
        m.put(GameRules.ADVANCE_TIME, true);
        m.put(GameRules.ADVANCE_WEATHER, true);
        m.put(GameRules.SPAWN_MOBS, true);
        m.put(GameRules.SPAWN_MONSTERS, true);
        m.put(GameRules.SPAWN_PHANTOMS, false);
        m.put(GameRules.SPAWN_PATROLS, true);
        m.put(GameRules.SPAWN_WANDERING_TRADERS, false);
        m.put(GameRules.SPAWN_WARDENS, true);
        m.put(GameRules.RAIDS, false);
        m.put(GameRules.KEEP_INVENTORY, true);
        m.put(GameRules.IMMEDIATE_RESPAWN, true);
        m.put(GameRules.SHOW_DEATH_MESSAGES, false);
        m.put(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        m.put(GameRules.PVP, r.pvp());
        m.put(GameRules.FALL_DAMAGE, true);
        m.put(GameRules.FIRE_DAMAGE, true);
        m.put(GameRules.DROWNING_DAMAGE, true);
        m.put(GameRules.FREEZE_DAMAGE, true);
        m.put(GameRules.MOB_GRIEFING, true);
        m.put(GameRules.RANDOM_TICK_SPEED, 3);
        m.put(GameRules.BLOCK_DROPS, true);
        m.put(GameRules.ENTITY_DROPS, true);
        m.put(GameRules.MOB_DROPS, true);
        m.put(GameRules.TNT_EXPLODES, true);
        m.put(GameRules.ALLOW_ENTERING_NETHER_USING_PORTALS, true);
        m.put(GameRules.COMMAND_BLOCKS_WORK, false);
        m.put(GameRules.SPAWNER_BLOCKS_WORK, true);
        m.put(GameRules.SPECTATORS_GENERATE_CHUNKS, false);
        m.put(GameRules.RESPAWN_RADIUS, 0);
        m.put(GameRules.NATURAL_HEALTH_REGENERATION, true);
        m.put(GameRules.LOCATOR_BAR, false);
        return m;
    }

    /** Pose les réglages d'un monde complet (le Manhunt) : jour qui se lève, beau temps au départ. */
    public static void appliquerTrio(World w, Regles r, boolean tempsDuMonde, Difficulty difficulte) {
        if (!Espaces.isMiniJeux(w)) {
            throw new IllegalStateException("refus de toucher aux réglages du monde " + w.getName() + " (pas aux mini-jeux)");
        }
        poser(w, trio(r));
        if (w.getDifficulty() != difficulte) {
            w.setDifficulty(difficulte);
        }
        w.setStorm(false);
        w.setThundering(false);
        w.setClearWeatherDuration(20 * 60 * 15);
        if (tempsDuMonde && w.getEnvironment() == World.Environment.NORMAL) {
            try {
                w.setTime(0);
            } catch (IllegalArgumentException sansHorloge) {
                // Paper 26.3 : le Nether et l'End n'ont pas d'horloge (« world without world clock »)
            }
        }
        w.setViewDistance(6);
        w.setSimulationDistance(4);
    }

    @SuppressWarnings("unchecked")
    private static void poser(World w, Map<GameRule<?>, Object> rules) {
        for (Map.Entry<GameRule<?>, Object> e : rules.entrySet()) {
            GameRule<Object> rule = (GameRule<Object>) e.getKey();
            Object now = w.getGameRuleValue(rule);
            if (!e.getValue().equals(now)) {
                w.setGameRule(rule, e.getValue());
            }
        }
    }

    /**
     * Pose les réglages du salon.
     *
     * @param tempsDuMonde false si paper-global.yml fait avancer le temps de tous les mondes ensemble
     *                     (time.affects-all-worlds) : on ne touche alors jamais au temps du monde
     */
    public static void appliquerSalon(World w, boolean tempsDuMonde) {
        appliquer(w, salon(), Difficulty.PEACEFUL, tempsDuMonde);
    }

    public static void appliquerArene(World w, Regles r, boolean tempsDuMonde) {
        appliquer(w, arene(r), Difficulty.NORMAL, tempsDuMonde);
    }

    private static void appliquer(World w, Map<GameRule<?>, Object> rules, Difficulty difficulty, boolean tempsDuMonde) {
        if (!Espaces.isMiniJeux(w)) {
            throw new IllegalStateException("refus de toucher aux réglages du monde " + w.getName() + " (pas aux mini-jeux)");
        }
        poser(w, rules);
        if (w.getDifficulty() != difficulty) {
            w.setDifficulty(difficulty);
        }
        w.setStorm(false);
        w.setThundering(false);
        w.setClearWeatherDuration(Integer.MAX_VALUE / 2);
        if (tempsDuMonde) {
            w.setTime(6000);
        }
        w.setViewDistance(6);
        w.setSimulationDistance(4);
    }
}
