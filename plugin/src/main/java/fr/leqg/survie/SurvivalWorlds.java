package fr.leqg.survie;

import org.bukkit.Bukkit;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Les mondes de survie : le tableau latéral et le réglage du sommeil ne concernent qu'eux. Un autre monde (un futur
 * monde de mini-jeux…) n'est jamais traité comme la survie.
 *
 * <p>Automatique (liste « mondes » de survie.yml vide) : le monde principal du serveur et ses deux autres dimensions.
 * Dans Paper 26.3, ce sont les mondes « world », « world_nether » et « world_the_end » (rangés sur le disque dans
 * world/ et world/dimensions/), de clés minecraft:overworld, minecraft:the_nether et minecraft:the_end ; un monde
 * créé par un plugin a une autre clé.</p>
 */
final class SurvivalWorlds {

    /** Clés des trois dimensions du monde principal. */
    static final Set<String> MAIN_KEYS = Set.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");

    /** Noms choisis dans survie.yml (en minuscules), vide = automatique. */
    private final List<String> configured;

    SurvivalWorlds(List<String> configured) {
        List<String> lower = new ArrayList<>();
        for (String c : configured) {
            lower.add(c.toLowerCase(Locale.ROOT));
        }
        this.configured = List.copyOf(lower);
    }

    boolean automatic() {
        return configured.isEmpty();
    }

    /** true si ce monde est un monde de survie. Ne lève jamais d'exception (monde null → false). */
    boolean contains(World world) {
        if (world == null) {
            return false;
        }
        if (!configured.isEmpty()) {
            return configured.contains(world.getName().toLowerCase(Locale.ROOT));
        }
        String key;
        try {
            key = world.getKey().asString();
        } catch (RuntimeException e) {
            key = "";
        }
        if (MAIN_KEYS.contains(key)) {
            return true; // le cas courant, sans parcourir la liste des mondes
        }
        List<World> all = Bukkit.getWorlds();
        return isAutomatic(key, world.getName(), all.isEmpty() ? null : all.getFirst().getName());
    }

    /**
     * Choix automatique (logique pure, testée) : une des trois dimensions du monde principal, d'après sa clé, ou à
     * défaut d'après son nom (« world », « world_nether », « world_the_end » pour un monde principal « world »).
     */
    static boolean isAutomatic(String key, String name, String mainName) {
        if (MAIN_KEYS.contains(key)) {
            return true;
        }
        return mainName != null && (name.equals(mainName) || name.equals(mainName + "_nether")
                || name.equals(mainName + "_the_end"));
    }

    /** Les mondes de survie chargés, dans l'ordre du serveur. */
    List<World> loaded() {
        List<World> out = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) {
            if (contains(w)) {
                out.add(w);
            }
        }
        return out;
    }

    /** Les noms de survie.yml qui ne correspondent à aucun monde chargé (fautes de frappe…). */
    List<String> missing() {
        List<String> out = new ArrayList<>();
        for (String c : configured) {
            if (Bukkit.getWorlds().stream().noneMatch(w -> w.getName().equalsIgnoreCase(c))) {
                out.add(c);
            }
        }
        return out;
    }

    /**
     * Le monde dont le tableau donne le numéro du jour : le premier monde de survie « normal » (la surface), sinon le
     * monde principal du serveur. Le Nether et l'End n'ont pas de jour à eux.
     */
    World dayWorld() {
        for (World w : loaded()) {
            if (w.getEnvironment() == World.Environment.NORMAL) {
                return w;
            }
        }
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst();
    }
}
