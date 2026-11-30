package fr.leqg.minijeux.jeux.buildbattle;

import org.bukkit.Material;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * Ce que le mode créatif du Build Battle ne donne pas (logique pure, testée) : ce qui explose, ce qui téléporte, ce
 * qui exécute des commandes, les outils des admins, et les œufs des monstres hostiles. Les créatures (animaux des
 * œufs, supports d'armure…) restent sages : jamais un monstre, jamais un boss.
 */
public final class Interdits {

    /** Les objets refusés dans l'inventaire créatif. */
    static final Set<Material> OBJETS = EnumSet.of(
            // explosifs
            Material.TNT, Material.TNT_MINECART, Material.END_CRYSTAL,
            // téléportation (on ne quitte pas sa parcelle)
            Material.ENDER_PEARL, Material.ENDER_EYE, Material.CHORUS_FRUIT, Material.DRAGON_EGG,
            // commandes et outils des admins
            Material.COMMAND_BLOCK, Material.CHAIN_COMMAND_BLOCK, Material.REPEATING_COMMAND_BLOCK,
            Material.COMMAND_BLOCK_MINECART, Material.STRUCTURE_BLOCK, Material.STRUCTURE_VOID, Material.JIGSAW,
            Material.DEBUG_STICK, Material.KNOWLEDGE_BOOK, Material.TEST_BLOCK, Material.TEST_INSTANCE_BLOCK);
    // (arcs, œufs, potions jetables… restent permis comme décor : aucun projectile ne part en Build Battle)

    private Interdits() {
    }

    /** Cet objet est-il refusé en créatif ? */
    public static boolean objet(@Nullable Material m) {
        return m != null && (OBJETS.contains(m) || oeufHostile(m));
    }

    /** Un œuf d'apparition de monstre (ou d'une créature inconnue) ? */
    public static boolean oeufHostile(Material m) {
        String n = m.name();
        if (!n.endsWith("_SPAWN_EGG")) {
            return false;
        }
        EntityType t = typeDeLOeuf(m);
        return t == null || creature(t);
    }

    /** La créature d'un œuf d'apparition (« COW_SPAWN_EGG » → vache), null si inconnue. */
    static @Nullable EntityType typeDeLOeuf(Material m) {
        String n = m.name();
        if (!n.endsWith("_SPAWN_EGG")) {
            return null;
        }
        String id = n.substring(0, n.length() - "_SPAWN_EGG".length()).toLowerCase(Locale.ROOT);
        try {
            return EntityType.valueOf(id.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Cette créature est-elle refusée (monstre, boss, ou inconnue) ? */
    public static boolean creature(@Nullable EntityType t) {
        if (t == null || t == EntityType.UNKNOWN) {
            return true;
        }
        Class<? extends Entity> c = t.getEntityClass();
        return c == null || Enemy.class.isAssignableFrom(c) || Boss.class.isAssignableFrom(c)
                || t == EntityType.WARDEN || t == EntityType.WITHER || t == EntityType.ENDER_DRAGON;
    }
}
